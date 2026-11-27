package org.autojs.autojs.core.plugin.mediastudio

import android.os.Bundle
import android.os.ParcelFileDescriptor
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioErrorMapper
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioPluginException
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioLimits
import org.autojs.plugin.mediastudio.api.MediaStudioOps
import org.autojs.plugin.mediastudio.api.MediaStudioResultKeys
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader

/**
 * The cues file of `subtitlesParse` (contract version 2, 3-Slate Studio appendix D Q36 (b),
 * `docs/dev/media-studio-plugin-protocol.md` "Subtitles"): the plugin answers a read-only descriptor of a UTF-8 JSON array
 * `[{"start": ms, "end": ms, "text": "..."}]` under `cuesFile` instead of inline Bundles, so a parse is bound neither by
 * the 256 KiB event limit nor by a number of cues. The host takes the descriptor off the callback Bundle on the Binder
 * thread ([descriptorOf]), reads it on its IO dispatcher ([read], at most [MediaStudioLimits.MAX_CUES_FILE_BYTES]),
 * closes it in every case and hands the script `cues`; it never writes a file of its own.
 *
 * zh-CN: `subtitlesParse` 的 cue 文件 (契约版本 2, 3-Slate Studio 附录 D Q36 (b), 协议文档 "Subtitles" 一节): 插件在 `cuesFile` 下返回只读
 * 描述符, 内容是 UTF-8 JSON 数组 `[{"start": 毫秒, "end": 毫秒, "text": "..."}]`, 不再内联 Bundle, 因此解析既不受 256 KiB 事件上限限制,
 * 也没有条数上限. 宿主在 Binder 线程上从回调 Bundle 取出描述符 ([descriptorOf]), 在 IO 调度器上读取 ([read], 至多
 * [MediaStudioLimits.MAX_CUES_FILE_BYTES]), 任何情况下都会关闭它, 再把 `cues` 交给脚本; 宿主自己不写任何文件.
 */
internal object MediaStudioCueFiles {

    /**
     * The descriptor under `cuesFile` of a callback Bundle, or null. The caller owns it and must close it ([closeQuietly]).
     * zh-CN: 回调 Bundle 中 `cuesFile` 下的描述符, 没有时为 null. 调用方持有它并负责关闭 ([closeQuietly]).
     */
    fun descriptorOf(bundle: Bundle?): ParcelFileDescriptor? =
        bundle?.takeIf { it.containsKey(MediaStudioResultKeys.CUES_FILE) }?.let { @Suppress("DEPRECATION") it.get(MediaStudioResultKeys.CUES_FILE) as? ParcelFileDescriptor }

    fun closeQuietly(descriptor: ParcelFileDescriptor?) {
        try {
            descriptor?.close()
        } catch (_: IOException) {
            // Already closed or the plugin went away; nothing is left to release. zh-CN: 已关闭或插件已退出, 无需再释放.
        }
    }

    /**
     * The plain values of a completed task of [op] with `cues` read from [descriptor], which is closed. `subtitlesParse`
     * without a descriptor is `INTERNAL_ERROR` (a plugin of contract version 1 never gets this far); other operations
     * keep their values, a stray descriptor is closed.
     * zh-CN: [op] 已完成任务的普通值, 其中 `cues` 读自 [descriptor] (读后关闭). `subtitlesParse` 没有描述符时为 `INTERNAL_ERROR` (契约版本 1 的插件
     * 走不到这里); 其他操作保留原值, 多余的描述符被关闭.
     */
    fun resolve(op: String, values: Map<String, Any?>, descriptor: ParcelFileDescriptor?, taskId: Int?): Map<String, Any?> {
        if (op != MediaStudioOps.SUBTITLES_PARSE) {
            closeQuietly(descriptor)
            return values
        }
        if (descriptor == null) {
            throw MediaStudioErrorMapper.failure(
                MediaStudioErrorCodes.INTERNAL_ERROR,
                "$op answered no ${MediaStudioResultKeys.CUES_FILE} (media studio contract version 2)",
                taskId = taskId,
            )
        }
        val cues = read(descriptor, MediaStudioLimits.MAX_CUES_FILE_BYTES, op, taskId)
        return LinkedHashMap(values).apply {
            remove(MediaStudioResultKeys.CUES_FILE)
            put(MediaStudioResultKeys.CUES, cues)
        }
    }

    /** Reads [descriptor] to its end and closes it. zh-CN: 把 [descriptor] 读到结尾并关闭. */
    fun read(descriptor: ParcelFileDescriptor, limitBytes: Long, op: String, taskId: Int?): List<Map<String, Any?>> {
        try {
            val statSize = descriptor.statSize
            if (statSize > limitBytes) throw tooLarge(op, statSize, limitBytes, taskId)
        } catch (e: MediaStudioPluginException) {
            closeQuietly(descriptor)
            throw e
        } catch (_: RuntimeException) {
            // statSize is -1 for a pipe or socket; the bounded reader below still applies. zh-CN: 管道或套接字的 statSize 为 -1, 下面的限长读取仍然生效.
        }
        return ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input -> parse(input, limitBytes, op, taskId) }
    }

    /**
     * Parses the JSON array of [input] (UTF-8), reading at most [limitBytes]: one ordered map `{start, end, text}` per cue
     * (`start` / `end` as Long). Unknown keys of a cue are skipped; anything else that is not such an array is
     * `INTERNAL_ERROR`, more than [limitBytes] is `LIMIT_EXCEEDED`, a read failure `IO_ERROR`.
     * zh-CN: 解析 [input] 中的 JSON 数组 (UTF-8), 至多读取 [limitBytes]: 每条 cue 一个有序 map `{start, end, text}` (`start` / `end` 为 Long).
     * cue 的未知键被跳过; 其他不符合该数组形式的内容为 `INTERNAL_ERROR`, 超过 [limitBytes] 为 `LIMIT_EXCEEDED`, 读取失败为 `IO_ERROR`.
     */
    fun parse(input: InputStream, limitBytes: Long, op: String = MediaStudioOps.SUBTITLES_PARSE, taskId: Int? = null): List<Map<String, Any?>> {
        val bounded = BoundedInputStream(input, limitBytes)
        val cues = ArrayList<Map<String, Any?>>()
        try {
            JsonReader(InputStreamReader(bounded, Charsets.UTF_8)).use { reader ->
                reader.beginArray()
                while (reader.hasNext()) {
                    cues += readCue(reader, cues.size)
                }
                reader.endArray()
                if (reader.peek() != JsonToken.END_DOCUMENT) throw malformed(op, "content after the array", taskId)
            }
        } catch (e: MediaStudioPluginException) {
            throw e
        } catch (e: LimitReached) {
            throw tooLarge(op, null, limitBytes, taskId, e)
        } catch (e: MalformedCue) {
            throw malformed(op, e.message.orEmpty(), taskId, e)
        } catch (e: IOException) {
            // Gson reports a syntax error as MalformedJsonException (an IOException) and an early end as EOFException.
            // zh-CN: Gson 以 MalformedJsonException (IOException 子类) 报告语法错误, 以 EOFException 报告提前结束.
            if (e is com.google.gson.stream.MalformedJsonException || e is java.io.EOFException) throw malformed(op, e.message.orEmpty(), taskId, e)
            throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.IO_ERROR, "cannot read the cues of $op: ${e.message ?: e.javaClass.simpleName}", e, taskId)
        } catch (e: IllegalStateException) {
            // JsonReader: a value of the wrong type (beginArray on an object, nextLong on a string that is no number, ...).
            // zh-CN: JsonReader: 值的类型不对 (对对象调用 beginArray, 对非数字字符串调用 nextLong 等).
            throw malformed(op, e.message.orEmpty(), taskId, e)
        } catch (e: NumberFormatException) {
            throw malformed(op, e.message.orEmpty(), taskId, e)
        }
        return cues
    }

    private fun readCue(reader: JsonReader, index: Int): Map<String, Any?> {
        var start: Long? = null
        var end: Long? = null
        var text: String? = null
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                MediaStudioResultKeys.CUE_START -> start = reader.nextLong()
                MediaStudioResultKeys.CUE_END -> end = reader.nextLong()
                MediaStudioResultKeys.CUE_TEXT -> text = reader.nextString()
                // Readers ignore keys they do not know (protocol "Common rules"). zh-CN: 读取方忽略未知键 (协议 "Common rules").
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        if (start == null || end == null || text == null) {
            val missing = listOfNotNull(
                MediaStudioResultKeys.CUE_START.takeIf { start == null },
                MediaStudioResultKeys.CUE_END.takeIf { end == null },
                MediaStudioResultKeys.CUE_TEXT.takeIf { text == null },
            )
            throw MalformedCue("cue $index lacks ${missing.joinToString(", ")}")
        }
        return linkedMapOf(
            MediaStudioResultKeys.CUE_START to start,
            MediaStudioResultKeys.CUE_END to end,
            MediaStudioResultKeys.CUE_TEXT to text,
        )
    }

    private fun malformed(op: String, detail: String, taskId: Int?, cause: Throwable? = null) = MediaStudioErrorMapper.failure(
        MediaStudioErrorCodes.INTERNAL_ERROR,
        "$op answered an unreadable ${MediaStudioResultKeys.CUES_FILE}" + detail.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty(),
        cause,
        taskId,
    )

    private fun tooLarge(op: String, size: Long?, limitBytes: Long, taskId: Int?, cause: Throwable? = null) = MediaStudioErrorMapper.failure(
        MediaStudioErrorCodes.LIMIT_EXCEEDED,
        "the cues of $op take " + (size?.let { "$it bytes" } ?: "more than $limitBytes bytes") + "; the host reads at most $limitBytes bytes",
        cause,
        taskId,
    )

    private class MalformedCue(message: String) : RuntimeException(message)

    private class LimitReached : IOException()

    /** Fails with [LimitReached] once more than [limit] bytes were read. zh-CN: 读取超过 [limit] 字节时以 [LimitReached] 失败. */
    private class BoundedInputStream(input: InputStream, private val limit: Long) : FilterInputStream(input) {

        private var count = 0L

        override fun read(): Int {
            val value = super.read()
            if (value >= 0) count(1)
            return value
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) count(n.toLong())
            return n
        }

        override fun skip(n: Long): Long = super.skip(n).also { if (it > 0) count(it) }

        private fun count(n: Long) {
            count += n
            if (count > limit) throw LimitReached()
        }
    }
}
