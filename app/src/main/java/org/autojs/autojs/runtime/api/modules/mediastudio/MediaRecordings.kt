package org.autojs.autojs.runtime.api.modules.mediastudio

import android.graphics.Bitmap
import android.media.MediaScannerConnection
import org.autojs.autojs.core.image.ImageWrapper
import org.autojs.autojs.core.plugin.concurrentSnapshot
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioErrorMapper
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioRecordingOptions
import org.autojs.autojs.core.record.AudioRecorder
import org.autojs.autojs.core.record.AudioRecordingResult
import org.autojs.autojs.core.record.MicrophonePermission
import org.autojs.autojs.core.record.RecordingAudioSource
import org.autojs.autojs.core.record.RecordingStopListener
import org.autojs.autojs.core.record.ScreenRecorder
import org.autojs.autojs.core.record.ScreenRecordingResult
import org.autojs.autojs.core.record.VideoEncoderCatalog
import org.autojs.autojs.engine.NodeAudioRecordingService
import org.autojs.autojs.runtime.api.modules.ScriptAsyncDispatcher
import org.autojs.autojs.runtime.api.modules.bootstrap.BootstrapCalls
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.autojs.autojs.runtime.resource.RuntimeResourceScope
import org.autojs.autojs.util.RhinoUtils
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.mozilla.javascript.Function
import org.mozilla.javascript.NativeObject
import org.mozilla.javascript.Scriptable
import java.io.File
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Supplier

/**
 * `video.record` and `audio.record` (3-Slate Studio roadmap P1.3, D6 / D8): host-side recordings on the shared kernel of
 * `core/record` (the one the Node bridge uses), no plugin involved. A recording starts before the method returns and
 * answers a handle `{id, path, stop(), cancel(), status()}` (`video.record` adds `capture()`); the file is written next to
 * the target under a temporary name and moved in when saved, so a cancelled or failed recording leaves no file (board Q21).
 * `options.onStop(info)` runs once on the script thread whichever way it ends (`info` is the result, or `{id, path, reason,
 * error}` when nothing was saved; a failure's reason is `recorder-error`, as in the Node recorder). The end of the script
 * stops and saves a running recording. `video.record` needs the screen capture session of `images.requestScreenCapture`
 * (board Q23) and takes the one recording slot of that session, which other scripts and executions may share
 * (docs/screen-capture/ROADMAP.md T7, D4: a second recorder gets LIMIT_EXCEEDED, no queue); while it runs,
 * `images.captureScreen` of every participant answers its current frame, since the session's surface feeds the encoder.
 * Without RECORD_AUDIO, `audio.record` and `video.record` with sound first ask for it when a request can be shown
 * ([MicrophonePermission], roadmap appendix D Q123 (b) / Q130 (a)).
 *
 * zh-CN: `video.record` 与 `audio.record` (3-Slate Studio 路线图 P1.3, D6 / D8): 宿主侧录制, 使用 `core/record` 的共用内核 (Node 桥接
 * 使用的同一个), 不经插件. 方法返回前录制已开始, 返回句柄 `{id, path, stop(), cancel(), status()}` (`video.record` 另有 `capture()`);
 * 文件先以临时名写在目标旁边, 保存时移入, 因此取消或失败的录制不留文件 (看板 Q21). `options.onStop(info)` 无论以何种方式结束都在
 * 脚本线程运行一次 (`info` 为结果, 未保存时为 `{id, path, reason, error}`; 失败的原因为 `recorder-error`, 与 Node 录音一致). 脚本结束时
 * 停止并保存正在进行的录制. `video.record` 需要 `images.requestScreenCapture` 的截图会话 (看板 Q23), 并占用该会话唯一的录制槽位, 该会话可能与其他脚本和执行共用
 * (docs/screen-capture/ROADMAP.md T7, D4: 第二个录制者得到 LIMIT_EXCEEDED, 不排队); 录制期间每个参与者的 `images.captureScreen` 返回它的当前画面,
 * 因为会话的画面正送往编码器. 缺少 RECORD_AUDIO 时, `audio.record` 与带声音的 `video.record` 在能展示请求时先申请
 * ([MicrophonePermission], 路线图附录 D Q123 (b) / Q130 (a)).
 */
internal class MediaRecordings(private val calls: MediaStudioCalls) {

    private val scriptRuntime get() = calls.scriptRuntime

    /** Running recordings by id: what ends them at the end of the script. zh-CN: 按 id 记录的进行中录制: 脚本结束时结束它们的对象. */
    private val running = ConcurrentHashMap<String, Running>()

    private class Running(val path: String, val screen: Boolean, val end: () -> Unit) {
        @Volatile var registration: RuntimeResourceScope.Registration? = null
    }

    /** `video.record([path], [options])`. zh-CN: `video.record([path], [options])`. */
    fun video(args: Array<out Any?>): Scriptable = calls.guarded {
        calls.refuseUiThread(METHOD_VIDEO)
        val tail = calls.tail(args, 0, METHOD_VIDEO)
        val onStop = calls.callbackOf(tail.holder, MediaStudioCalls.ON_STOP)
        if (running.values.concurrentSnapshot().any { it.screen }) {
            throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.LIMIT_EXCEEDED, "a screen recording of this script is already running")
        }
        val images = scriptRuntime.images
        val session = images.screenCaptureLease?.takeIf { it.isValid && images.hasActiveScreenCapturer() }?.session
        val capturer = session?.capturer?.takeUnless { it.isReleased }
            ?: throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.PERMISSION_DENIED, "video.record needs a screen capture session: call images.requestScreenCapture first")
        val size = capturer.captureDimensions
        val options = MediaStudioRecordingOptions.screen(tail.options, size.x, size.y, VideoEncoderCatalog)
        val output = tail.output ?: MediaStudioRecordingOptions.defaultOutput(calls.storageRoot, null, System.currentTimeMillis(), TimeZone.getDefault(), calls::isTaken)
        MediaStudioRecordingOptions.checkScreenOutput(output) { File(it).exists() || calls.isTaken(it) }
        if (options.audio.let { it != null && it.source != RecordingAudioSource.NONE }) ensureMicrophone()
        // The one recording slot of the shared session (docs/screen-capture/ROADMAP.md T7, D4): another script or execution recording
        // it gives LIMIT_EXCEEDED with the message of ScreenCaptureRecordingBusyException.
        // zh-CN: 共享会话唯一的录制槽位 (docs/screen-capture/ROADMAP.md T7, D4): 其他脚本或执行正在录制时得到 LIMIT_EXCEEDED, 消息为 ScreenCaptureRecordingBusyException 的消息.
        val slot = try {
            session.beginRecording(scriptRuntime.ownerId)
        } catch (t: Throwable) {
            throw MediaStudioRecordingOptions.errorOf(t)
        }
        val events = onStop?.let { ScriptAsyncDispatcher(scriptRuntime, keepAlive = true) }
        lateinit var recorder: ScreenRecorder
        val listener = RecordingStopListener<ScreenRecordingResult> { reason, result, error ->
            // The capture surface is back (the kernel restored it before calling this): free the slot first.
            // zh-CN: 截图 Surface 已恢复 (内核在调用这里之前已恢复): 先释放槽位.
            slot.close()
            finished(recorder.id, result?.path)
            val info = MediaStudioRecordingOptions.stopEvent(reasonOf(reason, error), result?.let(MediaStudioRecordingOptions::screenResult), error, output, recorder.id)
            deliverStop(events, onStop, info)
        }
        recorder = try {
            ScreenRecorder(calls.context, capturer, File(output), options, NodeAudioRecordingService.Lease, onNotificationStop = null, onStop = listener)
        } catch (t: Throwable) {
            slot.close()
            events?.let { runCatching { it.cancelSilently() } }
            throw MediaStudioRecordingOptions.errorOf(t)
        }
        val entry = begin(recorder.id, output, screen = true) { runCatching { recorder.stop() } }
        val status = try {
            recorder.start()
        } catch (t: Throwable) {
            slot.close()
            abandon(recorder.id, entry)
            events?.let { runCatching { it.cancelSilently() } }
            throw MediaStudioRecordingOptions.errorOf(t)
        }
        // While recording, captureScreen of every participant of the session reads this frame (the slot is closed when it ends, so a
        // frame source set after an automatic stop is never read).
        // zh-CN: 录制期间, 会话中每个参与者的 captureScreen 读取此画面 (录制结束时槽位已关闭, 因此自动停止之后才设置的画面来源不会被读取).
        if (status.state == RECORDING) slot.frames = Supplier<Bitmap> { recorder.capture() }
        handle(recorder.id, output,
            stop = { MediaStudioRecordingOptions.screenResult(recorder.stop()) },
            cancel = { recorder.cancel() },
            status = { MediaStudioRecordingOptions.screenStatus(recorder.status()) },
            capture = { recorder.capture() },
        )
    }

    /** `audio.record([path], [options])`. zh-CN: `audio.record([path], [options])`. */
    fun audio(args: Array<out Any?>): Scriptable = calls.guarded {
        calls.refuseUiThread(METHOD_AUDIO)
        val tail = calls.tail(args, 0, METHOD_AUDIO)
        val onStop = calls.callbackOf(tail.holder, MediaStudioCalls.ON_STOP)
        val options = MediaStudioRecordingOptions.audio(tail.options, tail.output)
        val output = tail.output ?: MediaStudioRecordingOptions.defaultOutput(calls.storageRoot, options.format, System.currentTimeMillis(), TimeZone.getDefault(), calls::isTaken)
        MediaStudioRecordingOptions.checkAudioOutput(output, options.overwrite, { File(it).exists() || calls.isTaken(it) }, { File(it).isDirectory })
        val capturer = if (options.track.source == RecordingAudioSource.MICROPHONE) null else {
            val images = scriptRuntime.images
            images.screenCapturer?.takeUnless { it.isReleased || !images.hasActiveScreenCapturer() }
                ?: throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.PERMISSION_DENIED, "audio.record of ${options.track.source.key} needs a screen capture session: call images.requestScreenCapture first")
        }
        ensureMicrophone()
        val events = onStop?.let { ScriptAsyncDispatcher(scriptRuntime, keepAlive = true) }
        lateinit var recorder: AudioRecorder
        val listener = RecordingStopListener<AudioRecordingResult> { reason, result, error ->
            finished(recorder.id, result?.path)
            val info = MediaStudioRecordingOptions.stopEvent(reasonOf(reason, error), result?.let(MediaStudioRecordingOptions::audioResult), error, output, recorder.id)
            deliverStop(events, onStop, info)
        }
        recorder = try {
            File(output).absoluteFile.parentFile?.mkdirs()
            AudioRecorder(calls.context, File(output), options, capturer, NodeAudioRecordingService.Lease, onStop = listener)
        } catch (t: Throwable) {
            events?.let { runCatching { it.cancelSilently() } }
            throw MediaStudioRecordingOptions.errorOf(t)
        }
        val entry = begin(recorder.id, output, screen = false) { runCatching { recorder.stop() } }
        try {
            recorder.start()
        } catch (t: Throwable) {
            abandon(recorder.id, entry)
            events?.let { runCatching { it.cancelSilently() } }
            throw MediaStudioRecordingOptions.errorOf(t)
        }
        handle(recorder.id, output,
            stop = { MediaStudioRecordingOptions.audioResult(recorder.stop()) },
            cancel = { recorder.cancel() },
            status = { MediaStudioRecordingOptions.audioStatus(recorder.status()) },
            capture = null,
        )
    }

    /**
     * Asks for RECORD_AUDIO when it is missing and a request can be shown (appendix D Q123 (b) / Q130 (a)), before anything
     * of the recording exists; a refusal is `PERMISSION_DENIED`, a script interrupt ends the wait.
     *
     * zh-CN: 缺少 RECORD_AUDIO 且能展示请求时先申请 (附录 D Q123 (b) / Q130 (a)), 此时录制的任何部分都尚未创建; 拒绝为 `PERMISSION_DENIED`,
     * 脚本中断会结束等待.
     */
    private fun ensureMicrophone() {
        try {
            MicrophonePermission.ensure(calls.context)
        } catch (t: SecurityException) {
            throw MediaStudioRecordingOptions.errorOf(t)
        }
    }

    private fun begin(id: String, path: String, screen: Boolean, end: () -> Unit): Running {
        val entry = Running(path, screen, end)
        running[id] = entry
        // A recording saves itself at the end of the script (Stage.MEDIA, before the screen capture session closes).
        // zh-CN: 脚本结束时录制自行保存 (Stage.MEDIA, 先于截图会话关闭).
        entry.registration = scriptRuntime.resourceScope.own(RuntimeResourceScope.Stage.MEDIA, "media.record:$id", Runnable { entry.end() })
        return entry
    }

    private fun abandon(id: String, entry: Running) {
        running.remove(id, entry)
        entry.registration?.disown()
    }

    private fun finished(id: String, savedPath: String?) {
        val entry = running.remove(id)
        entry?.registration?.disown()
        if (savedPath != null) {
            runCatching { MediaScannerConnection.scanFile(calls.context, arrayOf(savedPath), null, null) }
        }
    }

    private fun handle(
        id: String,
        path: String,
        stop: () -> Map<String, Any?>,
        cancel: () -> Boolean,
        status: () -> Map<String, Any?>,
        capture: (() -> Bitmap)?,
    ): NativeObject {
        val scope = scriptRuntime.topLevelScope
        val entries = mutableListOf<Pair<String, Any?>>(
            "id" to id,
            "path" to path,
            "stop" to BootstrapCalls.method(scope, "stop", 0) { _, _, _, _ -> calls.guarded { calls.js(recorded(stop)) } },
            "cancel" to BootstrapCalls.method(scope, "cancel", 0) { _, _, _, _ -> calls.guarded { recorded(cancel) } },
            "status" to BootstrapCalls.method(scope, "status", 0) { _, _, _, _ -> calls.guarded { calls.js(recorded(status)) } },
        )
        if (capture != null) {
            entries += "capture" to BootstrapCalls.method(scope, "capture", 0) { _, _, _, _ ->
                calls.guarded { ImageWrapper.ofBitmap(scriptRuntime, recorded(capture)) }
            }
        }
        return BootstrapCalls.literal(scope, *entries.toTypedArray())
    }

    private fun <T> recorded(block: () -> T): T = try {
        block()
    } catch (t: Throwable) {
        if (ScriptInterruptedException.causedByInterrupt(t)) throw t
        throw MediaStudioRecordingOptions.errorOf(t)
    }

    private fun deliverStop(events: ScriptAsyncDispatcher?, onStop: Function?, info: Map<String, Any?>) {
        if (events == null || onStop == null) return
        try {
            events.terminalValues(arrayOf(info)) { values ->
                RhinoUtils.withRhinoContext(scriptRuntime) { cx ->
                    val scope = scriptRuntime.topLevelScope
                    onStop.call(cx, scope, scope, values)
                }
            }
        } catch (_: Throwable) {
            // The script has ended: the recording was saved by the scope, nobody is left to tell.
            // zh-CN: 脚本已结束: 录制已由作用域保存, 没有可通知的对象.
            runCatching { events.cancelSilently() }
        }
    }

    /** The handles still running (for tests and diagnostics). zh-CN: 仍在进行的录制数 (供测试与诊断). */
    fun runningCount(): Int = running.size

    companion object {
        const val METHOD_VIDEO = "video.record"
        const val METHOD_AUDIO = "audio.record"
        const val RECORDER_ERROR = "recorder-error"
        private const val RECORDING = "recording"

        /** The stop reason the script sees: a failure is `recorder-error` (board Q21). zh-CN: 脚本看到的停止原因: 失败为 `recorder-error` (看板 Q21). */
        fun reasonOf(reason: String, error: Throwable?): String = if (error != null) RECORDER_ERROR else reason
    }
}
