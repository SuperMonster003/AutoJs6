package org.autojs.autojs.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.os.Environment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.concurrentSnapshot
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioPluginHost
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioProgress
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioScriptArgs
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioScriptArgs.Answer
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioScriptArgs.Call
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioScriptArgs.Tail
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioScriptCapabilities
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioTaskListener
import org.autojs.autojs.core.record.AudioRecorder
import org.autojs.autojs.core.record.AudioRecordingResult
import org.autojs.autojs.core.record.MicrophonePermission
import org.autojs.autojs.core.record.RecordingAudioSource
import org.autojs.autojs.core.record.RecordingStates
import org.autojs.autojs.core.record.RecordingStopListener
import org.autojs.autojs.core.record.VideoEncoderCatalog
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordings
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioCalls
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioError
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioErrorMapper
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioRecordingOptions
import org.autojs.plugin.mediastudio.api.MediaStudioContract
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioResultKeys
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Host side of `video` / `audio` for the Node and Bun runtimes (3-Slate Studio roadmap P1.6, board Q22 (B)): the operations
 * of the clients are the Rhino method names (`video.trim`, `video.trimAsync`, `audio.record`, ...), their arguments are mapped
 * by [MediaStudioScriptArgs] with the Rhino rules, the plugin calls are those of Rhino ([MediaStudioPluginHost]) and every
 * failure rejects with a `MediaStudioError` code and the task id.
 *
 * - A processing operation resolves with the result of Rhino (`frame` with an image handle of this execution). With
 *   `options.onProgress` it emits `progress` events `{percent, stage, etaMillis, taskId}` before the result; a slow reader
 *   misses ticks, never the result. Cancelling the operation cancels the plugin task.
 * - `video.cancelAll` / `audio.cancelAll` cancel the unfinished calls of the module (they reject with TASK_CANCELLED and the
 *   task id), then the unfinished plugin tasks of this execution's host token they do not know; `tasks` reads that table.
 * - `video.record` / `audio.record` resolve with `{id, path}` once recording; `record.stop`, `record.cancel`,
 *   `record.status` and `record.capture` take that id. With `options.onStop` the record operation emits one `event` after
 *   it resolved, the argument of Rhino's `onStop`. `video.record` shares the one recording slot of the execution's capture
 *   session with `screen.record`, and the shared session's slot with other scripts and executions (docs/screen-capture/ROADMAP.md
 *   T7: LIMIT_EXCEEDED with the message of Rhino). The end of the execution stops and saves running recordings, as at Rhino's
 *   script exit.
 *
 * zh-CN: Node 与 Bun 运行时的 `video` / `audio` 宿主侧 (3-Slate Studio 路线图 P1.6, 看板 Q22 (B)): 客户端的操作名就是 Rhino 的方法名 (`video.trim`,
 * `video.trimAsync`, `audio.record` 等), 参数由 [MediaStudioScriptArgs] 按 Rhino 规则映射, 插件调用同 Rhino ([MediaStudioPluginHost]), 每个失败都以
 * `MediaStudioError` 的错误码与任务号拒绝.
 *
 * - 加工操作以 Rhino 的结果解析 (`frame` 为本次执行的图片句柄). 带 `options.onProgress` 时在结果之前发出 `progress` 事件 `{percent, stage, etaMillis,
 *   taskId}`; 读取慢时会丢失进度, 不会丢失结果. 取消操作即取消插件任务.
 * - `video.cancelAll` / `audio.cancelAll` 取消本模块未完成的调用 (以 TASK_CANCELLED 与任务号拒绝), 再取消本次执行宿主 token 下它不知道的未完成插件任务;
 *   `tasks` 读取该任务表.
 * - `video.record` / `audio.record` 开始录制后解析为 `{id, path}`; `record.stop`, `record.cancel`, `record.status` 与 `record.capture` 接受该 id.
 *   带 `options.onStop` 时录制操作在解析之后发出一个 `event`, 即 Rhino 的 `onStop` 参数. `video.record` 与 `screen.record` 共用本次执行截图会话的唯一
 *   录制槽位, 并与其他脚本和执行共用共享会话的槽位 (docs/screen-capture/ROADMAP.md T7: LIMIT_EXCEEDED, 消息同 Rhino). 执行结束时停止并保存进行中的录制,
 *   同 Rhino 的脚本退出.
 */
internal class RuntimeMediaStudioBridge(
    private val context: Context,
    private val resolve: (String) -> File?,
    engineName: String,
    private val screen: NodeScreenCaptureSession,
    private val registerImage: (Bitmap, String) -> JSONObject,
) : RuntimeOperationClients<Closeable>(MODULE, ERROR_PREFIX) {

    override val operations: Set<String> = MediaStudioScriptArgs.METHODS

    /** The host token of this execution, the same for `video` and `audio`. zh-CN: 本次执行的宿主 token, `video` 与 `audio` 相同. */
    val hostToken: String = "${engineName.ifBlank { "runtime" }.take(32)}:${UUID.randomUUID()}"

    @Suppress("DEPRECATION")
    private val storageRoot: String
        get() = Environment.getExternalStorageDirectory().absolutePath

    private class Inflight(val module: String, val output: String?) {
        @Volatile var job: Job? = null
        @Volatile var taskId: Int? = null
        @Volatile var cancelled = false
    }

    private val inflight = ConcurrentHashMap<Long, Inflight>()
    private val sequence = AtomicLong()

    /** A recording handle; [running] until its stop listener ran. zh-CN: 录制句柄; 其停止监听器运行之前为 [running]. */
    private class Recording(
        val id: String,
        val path: String,
        val screen: Boolean,
        val stop: () -> Map<String, Any?>,
        val cancel: () -> Boolean,
        val status: () -> Map<String, Any?>,
        val capture: (() -> Bitmap)?,
    ) {
        @Volatile var running = true
    }

    /** Recording handles by id, the ended ones kept for their stored result (at most [MAX_ENDED_RECORDINGS]). zh-CN: 按 id 记录的录制句柄, 已结束的保留其结果 (至多 [MAX_ENDED_RECORDINGS] 个). */
    private val recordings = LinkedHashMap<String, Recording>()

    @Volatile private var ended = false

    override fun newSession(): Closeable = Closeable { }

    override fun errorOf(error: Throwable): Pair<String, String> = mediaError(error).let { it.code to it.message }

    override fun rejectionOf(error: Throwable): Map<String, Any?> = mediaError(error).let { failure ->
        linkedMapOf<String, Any?>("code" to failure.code, "message" to failure.message).apply { failure.taskId?.let { put("taskId", it.toDouble()) } }
    }

    override suspend fun invoke(client: Client, id: String, method: String, args: JSONArray): Any? {
        check(!ended) { "media studio execution has ended" }
        return when (val call = MediaStudioScriptArgs.map(method, args, env())) {
            is Call.Host -> host(call)
            is Call.Probe -> withContext(Dispatchers.IO) { MediaStudioPluginHost.probeMedia(context, call.path, call.op) }
            is Call.Task -> task(client, id, call)
            is Call.Record -> withContext(Dispatchers.IO) {
                // A cancelled operation or the end of the execution ends a microphone permission wait. zh-CN: 操作被取消或执行结束会结束麦克风权限等待.
                val job = coroutineContext[Job]
                val cancelled = { ended || job?.isActive == false }
                if (call.audio) audioRecord(client, id, call.tail, cancelled) else videoRecord(client, id, call.tail, cancelled)
            }
            is Call.Control -> withContext(Dispatchers.IO) { control(call) }
        }
    }

    override fun close() {
        ended = true
        // Save running recordings first (Rhino's Stage.MEDIA), then end the clients, which cancels their plugin tasks.
        // zh-CN: 先保存进行中的录制 (同 Rhino 的 Stage.MEDIA), 再结束客户端, 后者会取消其插件任务.
        synchronized(recordings) { recordings.values.filter { it.running } }.forEach { recording -> runCatching { recording.stop() } }
        inflight.values.concurrentSnapshot().forEach { entry -> entry.cancelled = true; entry.job?.cancel(CancellationException("execution ended")) }
        super.close()
    }

    // ------------------------------------------------------------------ calls

    private fun env() = MediaStudioScriptArgs.Env(
        hostToken = hostToken,
        storageRoot = storageRoot,
        resolve = { path -> resolve(path)?.path ?: path },
        taken = ::isTaken,
    )

    /** Whether [path] exists or is the output of an unfinished call or recording of this execution. zh-CN: [path] 是否已存在, 或是本次执行未完成调用或录制的输出. */
    private fun isTaken(path: String): Boolean = File(path).exists() ||
        inflight.values.any { it.output == path } ||
        synchronized(recordings) { recordings.values.any { it.running && it.path == path } }

    private suspend fun host(call: Call.Host): Any? = when (call.name) {
        "isAvailable" -> MediaStudioPluginHost.isAvailable(context)
        "version" -> MediaStudioCalls.versionOf(MediaStudioPluginHost.capabilities(context))
        "tasks" -> MediaStudioPluginHost.listTasks(context, hostToken)
        "cancelAll" -> cancelAll(call.module).toDouble()
        else -> throw MediaStudioScriptArgs.invalid("unknown media studio method ${call.module}.${call.name}")
    }

    private suspend fun task(client: Client, id: String, call: Call.Task): Any? {
        val entry = Inflight(call.module, call.request.output)
        val key = sequence.incrementAndGet()
        inflight[key] = entry
        try {
            val result = try {
                coroutineScope {
                    val job = async(Dispatchers.IO) {
                        MediaStudioPluginHost.execute(context, call.request, object : MediaStudioTaskListener {
                            override fun onSubmitted(taskId: Int) {
                                entry.taskId = taskId
                            }

                            override fun onProgress(progress: MediaStudioProgress) {
                                if (call.onProgress && client.pending(id) < MAX_PENDING_PROGRESS) client.emit(id, "progress", MediaStudioCalls.progressOf(progress))
                            }
                        })
                    }
                    entry.job = job
                    // cancelAll may have run between the table entry and the job: honour it.
                    // zh-CN: cancelAll 可能在登记与创建 job 之间运行过: 照样执行.
                    if (entry.cancelled) job.cancel(CancellationException("cancelAll"))
                    job.await()
                }
            } catch (cancel: CancellationException) {
                // The operation itself was cancelled (its caller settles it); otherwise cancelAll ended this call.
                // zh-CN: 操作本身被取消 (由调用方落定); 否则是 cancelAll 结束了此调用.
                currentCoroutineContext().ensureActive()
                val taskId = entry.taskId
                val message = if (taskId != null) "task $taskId was cancelled" else "the call was cancelled before it reached the plugin"
                throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.TASK_CANCELLED, message, cancel, taskId)
            }
            val values = MediaStudioCalls.withTaskId(result.values, result.taskId)
            return when (call.answer) {
                Answer.VALUES -> values
                Answer.PATHS -> values[MediaStudioResultKeys.PATHS] ?: emptyList<String>()
                Answer.CUES -> values[MediaStudioResultKeys.CUES] ?: emptyList<Any?>()
                Answer.IMAGE -> frameImage(values, call.frame)
            }
        } finally {
            inflight.remove(key)
            if (call.answer == Answer.IMAGE) call.frame?.let { File(it).delete() }
        }
    }

    /** The image handle of a `frame` result; the plugin's file is deleted. zh-CN: `frame` 结果的图片句柄; 删除插件写出的文件. */
    private fun frameImage(values: Map<String, Any?>, temp: String?): JSONObject {
        val written = (values[MediaStudioResultKeys.PATH] as? String)?.let(::File) ?: File(checkNotNull(temp))
        try {
            val bitmap = BitmapFactory.decodeFile(written.path)
                ?: throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.IO_ERROR, "cannot decode the frame image ${written.name}")
            return registerImage(bitmap, "video.frame")
        } finally {
            written.delete()
        }
    }

    /** `cancelAll()` of [module]: as Rhino's, the count of what it cancelled. zh-CN: [module] 的 `cancelAll()`: 同 Rhino, 返回取消的数量. */
    private suspend fun cancelAll(module: String): Int {
        val local = inflight.values.concurrentSnapshot().filter { it.module == module }
        val known = local.mapNotNull { it.taskId }.toSet()
        var count = 0
        local.forEach { entry ->
            if (entry.cancelled) return@forEach
            val job = entry.job
            if (job == null || job.isActive) count++
            entry.cancelled = true
            job?.cancel(CancellationException("$module.cancelAll"))
        }
        val remote = try {
            MediaStudioPluginHost.listTasks(context, hostToken)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return count
        }
        remote.forEach { task ->
            val state = task[MediaStudioResultKeys.TASK_STATE]
            val taskId = (task[MediaStudioResultKeys.TASK_ID] as? Number)?.toInt() ?: return@forEach
            if (taskId in known || (state != MediaStudioContract.TASK_QUEUED && state != MediaStudioContract.TASK_RUNNING)) return@forEach
            val cancelled = try {
                MediaStudioPluginHost.cancel(context, taskId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (cancelled) count++
        }
        return count
    }

    // ------------------------------------------------------------------ recordings

    /** `video.record([path], [options])`. zh-CN: `video.record([path], [options])`. */
    private fun videoRecord(client: Client, operation: String, tail: Tail, cancelled: () -> Boolean): Map<String, Any?> = recording {
        if (synchronized(recordings) { recordings.values.any { it.screen && it.running } }) {
            throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.LIMIT_EXCEEDED, "a screen recording of this execution is already running")
        }
        val size = screen.activeCapturer()?.captureDimensions
            ?: throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.PERMISSION_DENIED, "video.record needs a screen capture session: call images.requestScreenCapture first")
        val options = MediaStudioRecordingOptions.screen(tail.options, size.x, size.y, VideoEncoderCatalog)
        val output = tail.output ?: MediaStudioRecordingOptions.defaultOutput(storageRoot, null, System.currentTimeMillis(), TimeZone.getDefault(), ::isTaken)
        MediaStudioRecordingOptions.checkScreenOutput(output) { isTaken(it) }
        // As Rhino (appendix D Q130 (a)): ask for the microphone first. zh-CN: 同 Rhino (附录 D Q130 (a)): 先申请麦克风权限.
        if (options.audio.let { it != null && it.source != RecordingAudioSource.NONE }) MicrophonePermission.ensure(context, cancelled)
        val recorder = screen.startStudioRecording(File(output), options) { id, reason, result, error ->
            finished(id, result?.path)
            if (tail.onStop) {
                val info = MediaStudioRecordingOptions.stopEvent(MediaRecordings.reasonOf(reason, error), result?.let(MediaStudioRecordingOptions::screenResult), error, output, id)
                client.emit(operation, "event", info)
            }
        } ?: throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.LIMIT_EXCEEDED, "a screen recording of this execution is already running (screen.record)")
        val handle = Recording(recorder.id, output, screen = true,
            stop = { MediaStudioRecordingOptions.screenResult(recorder.stop()) },
            cancel = { recorder.cancel() },
            status = { MediaStudioRecordingOptions.screenStatus(recorder.status()) },
            capture = { recorder.capture() },
        )
        remember(handle)
        // An automatic stop during start already ran the listener. zh-CN: start 期间的自动停止已运行过监听器.
        if (recorder.status().state != RecordingStates.RECORDING) handle.running = false
        linkedMapOf("id" to recorder.id, "path" to output)
    }

    /** `audio.record([path], [options])`. zh-CN: `audio.record([path], [options])`. */
    private fun audioRecord(client: Client, operation: String, tail: Tail, cancelled: () -> Boolean): Map<String, Any?> = recording {
        val options = MediaStudioRecordingOptions.audio(tail.options, tail.output)
        val output = tail.output ?: MediaStudioRecordingOptions.defaultOutput(storageRoot, options.format, System.currentTimeMillis(), TimeZone.getDefault(), ::isTaken)
        MediaStudioRecordingOptions.checkAudioOutput(output, options.overwrite, { isTaken(it) }, { File(it).isDirectory })
        val capturer = if (options.track.source == RecordingAudioSource.MICROPHONE) null else {
            screen.activeCapturer() ?: throw MediaStudioErrorMapper.failure(
                MediaStudioErrorCodes.PERMISSION_DENIED,
                "audio.record of ${options.track.source.key} needs a screen capture session: call images.requestScreenCapture first",
            )
        }
        // As Rhino (appendix D Q123 (b)): ask for the microphone first. zh-CN: 同 Rhino (附录 D Q123 (b)): 先申请麦克风权限.
        MicrophonePermission.ensure(context, cancelled)
        File(output).absoluteFile.parentFile?.mkdirs()
        lateinit var recorder: AudioRecorder
        val listener = RecordingStopListener<AudioRecordingResult> { reason, result, error ->
            finished(recorder.id, result?.path)
            if (tail.onStop) {
                val info = MediaStudioRecordingOptions.stopEvent(MediaRecordings.reasonOf(reason, error), result?.let(MediaStudioRecordingOptions::audioResult), error, output, recorder.id)
                client.emit(operation, "event", info)
            }
        }
        recorder = AudioRecorder(context, File(output), options, capturer, NodeAudioRecordingService.Lease, onStop = listener)
        val handle = Recording(recorder.id, output, screen = false,
            stop = { MediaStudioRecordingOptions.audioResult(recorder.stop()) },
            cancel = { recorder.cancel() },
            status = { MediaStudioRecordingOptions.audioStatus(recorder.status()) },
            capture = null,
        )
        remember(handle)
        try {
            recorder.start()
        } catch (error: Throwable) {
            handle.running = false
            throw error
        }
        linkedMapOf("id" to recorder.id, "path" to output)
    }

    /** A method of a recording handle. zh-CN: 录制句柄的方法. */
    private fun control(call: Call.Control): Any? = recording {
        val handle = synchronized(recordings) { recordings[call.id] }
            ?: throw MediaStudioScriptArgs.invalid("no recording ${call.id} in this execution")
        when (call.action) {
            MediaStudioScriptArgs.RECORD_STOP -> handle.stop()
            MediaStudioScriptArgs.RECORD_CANCEL -> handle.cancel()
            MediaStudioScriptArgs.RECORD_STATUS -> handle.status()
            MediaStudioScriptArgs.RECORD_CAPTURE -> {
                val capture = handle.capture ?: throw MediaStudioScriptArgs.invalid("an audio recording has no capture()")
                registerImage(capture(), "video.record")
            }
            else -> throw MediaStudioScriptArgs.invalid("unknown recording method ${call.action}")
        }
    }

    private fun remember(handle: Recording) = synchronized(recordings) {
        check(!ended) { "media studio execution has ended" }
        recordings[handle.id] = handle
        val endedIds = recordings.values.filter { !it.running }.map { it.id }
        endedIds.take((endedIds.size - MAX_ENDED_RECORDINGS).coerceAtLeast(0)).forEach(recordings::remove)
    }

    private fun finished(id: String, savedPath: String?) {
        synchronized(recordings) { recordings[id]?.running = false }
        if (savedPath != null) runCatching { MediaScannerConnection.scanFile(context, arrayOf(savedPath), null, null) }
    }

    /** Runs a recording step; kernel failures leave as Rhino's (`MediaStudioRecordingOptions.errorOf`). zh-CN: 运行录制步骤; 内核失败同 Rhino. */
    private inline fun <T> recording(block: () -> T): T = try {
        block()
    } catch (error: Throwable) {
        throw MediaStudioRecordingOptions.errorOf(error)
    }

    private fun mediaError(error: Throwable): MediaStudioError = MediaStudioErrorMapper.fromThrowable(error, MediaStudioErrorMapper.Phase.CALL)

    companion object {
        const val MODULE = "media_studio"
        const val ERROR_PREFIX = "MEDIA_STUDIO"

        /** Undrained progress events of one operation beyond which ticks are dropped. zh-CN: 一个操作未取走的进度事件超过此数时丢弃新的进度. */
        const val MAX_PENDING_PROGRESS = 16

        /** Ended recording handles kept for their stored result. zh-CN: 为其结果而保留的已结束录制句柄数. */
        const val MAX_ENDED_RECORDINGS = 32

        /**
         * The capabilities of a bridge call, those of Rhino's method ([MediaStudioScriptCapabilities]): `start` of
         * `video.record` needs `screen_capture` (and `media` + `media.recording` when its `audio` option records sound),
         * `audio.record` `media` + `media.recording`, processing, `tasks` and `cancelAll` `media`; `isAvailable`, `version`,
         * the `record.*` controls of a handle and the client methods `open` / `poll` / `cancel` / `close` none. A `start`
         * without a readable operation (the catalogue asks with `[]`) needs `media`.
         * zh-CN: 桥接调用需要的能力, 即 Rhino 方法的能力 ([MediaStudioScriptCapabilities]): `video.record` 的 `start` 需要 `screen_capture`
         * (其 `audio` 选项录制声音时另需 `media` + `media.recording`), `audio.record` 需要 `media` + `media.recording`, 加工, `tasks` 与 `cancelAll`
         * 需要 `media`; `isAvailable`, `version`, 句柄的 `record.*` 控制以及客户端方法 `open` / `poll` / `cancel` / `close` 不需要. 读不出操作的
         * `start` (能力目录以 `[]` 询问) 需要 `media`.
         */
        fun capabilities(method: String, argsJson: String): List<String> {
            if (method != "start") return emptyList()
            val request = runCatching { JSONArray(argsJson) }.getOrNull()
            val operation = request?.optString(1)?.takeIf { it in MediaStudioScriptArgs.METHODS }
                ?: return listOf(NodeBridgePermissionManifest.MEDIA)
            val name = MediaStudioScriptArgs.canonical(operation)
            return MediaStudioScriptCapabilities.requiredFor(name, MediaStudioScriptArgs.recordAudioOption(name, request.optJSONArray(2) ?: JSONArray()))
        }
    }
}
