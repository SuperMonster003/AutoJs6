package org.autojs.autojs.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import org.autojs.autojs.core.plugin.mediastudio.MediaStudioTaskListener
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaRecordingScriptArgs
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioCalls
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioErrorMapper
import org.autojs.plugin.mediastudio.api.MediaStudioContract
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioResultKeys
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * The 3-Slate Studio plugin part of `video` / `audio` on the Node and Bun bridge in AutoJs6 (3-Slate Studio roadmap P1.6,
 * board Q22 (B); split from [RuntimeMediaStudioBridge] by docs/inrt-slim/ROADMAP.md P6.26, D55): the arguments are mapped by
 * [MediaStudioScriptArgs] with the Rhino rules and the plugin calls are those of Rhino ([MediaStudioPluginHost]).
 *
 * - A processing operation resolves with the result of Rhino (`frame` with an image handle of this execution). With
 *   `options.onProgress` it emits progress `{percent, stage, etaMillis, taskId}` before the result. Cancelling the
 *   operation cancels the plugin task.
 * - `video.cancelAll` / `audio.cancelAll` cancel the unfinished calls of the module (they reject with TASK_CANCELLED and the
 *   task id), then the unfinished plugin tasks of this execution's host token they do not know; `tasks` reads that table.
 *
 * zh-CN: AutoJs6 中 Node 与 Bun 桥接上 `video` / `audio` 的 3-Slate Studio 插件部分 (3-Slate Studio 路线图 P1.6, 看板 Q22 (B); 由
 * docs/inrt-slim/ROADMAP.md P6.26, D55 从 [RuntimeMediaStudioBridge] 拆出): 参数由 [MediaStudioScriptArgs] 按 Rhino 规则映射, 插件调用同 Rhino
 * ([MediaStudioPluginHost]).
 *
 * - 加工操作以 Rhino 的结果解析 (`frame` 为本次执行的图片句柄). 带 `options.onProgress` 时在结果之前发出进度 `{percent, stage, etaMillis, taskId}`.
 *   取消操作即取消插件任务.
 * - `video.cancelAll` / `audio.cancelAll` 取消本模块未完成的调用 (以 TASK_CANCELLED 与任务号拒绝), 再取消本次执行宿主 token 下它不知道的未完成插件任务;
 *   `tasks` 读取该任务表.
 */
internal class RuntimeMediaStudioPluginProcessing(
    private val context: Context,
    private val registerImage: (Bitmap, String) -> JSONObject,
) : RuntimeMediaStudioProcessing {

    private class Inflight(val module: String, val output: String?) {
        @Volatile var job: Job? = null
        @Volatile var taskId: Int? = null
        @Volatile var cancelled = false
    }

    private val inflight = ConcurrentHashMap<Long, Inflight>()
    private val sequence = AtomicLong()

    override fun isOutput(path: String): Boolean = inflight.values.any { it.output == path }

    override suspend fun invoke(method: String, args: JSONArray, env: MediaRecordingScriptArgs.Env, progress: (Any?) -> Unit): Any? =
        when (val call = MediaStudioScriptArgs.map(method, args, env)) {
            is Call.Host -> host(call, env.hostToken)
            is Call.Probe -> withContext(Dispatchers.IO) { MediaStudioPluginHost.probeMedia(context, call.path, call.op) }
            is Call.Task -> task(call, progress)
        }

    /** Ends the unfinished calls, which cancels their plugin tasks (the end of the execution). zh-CN: 结束未完成的调用, 即取消其插件任务 (执行结束). */
    override fun close() {
        inflight.values.concurrentSnapshot().forEach { entry -> entry.cancelled = true; entry.job?.cancel(CancellationException("execution ended")) }
    }

    private suspend fun host(call: Call.Host, hostToken: String): Any? = when (call.name) {
        "isAvailable" -> MediaStudioPluginHost.isAvailable(context)
        "version" -> MediaStudioCalls.versionOf(MediaStudioPluginHost.capabilities(context))
        "tasks" -> MediaStudioPluginHost.listTasks(context, hostToken)
        "cancelAll" -> cancelAll(call.module, hostToken).toDouble()
        else -> throw MediaRecordingScriptArgs.invalid("unknown media studio method ${call.module}.${call.name}")
    }

    private suspend fun task(call: Call.Task, emit: (Any?) -> Unit): Any? {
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
                                if (call.onProgress) emit(MediaStudioCalls.progressOf(progress))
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
    private suspend fun cancelAll(module: String, hostToken: String): Int {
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
}
