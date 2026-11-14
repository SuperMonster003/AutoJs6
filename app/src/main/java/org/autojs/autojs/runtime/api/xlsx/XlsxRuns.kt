package org.autojs.autojs.runtime.api.xlsx

import android.os.Bundle
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.xlsx.PlainRowValues
import org.autojs.autojs.core.plugin.xlsx.RowChunk
import org.autojs.autojs.core.plugin.xlsx.RowChunkCarrier
import org.autojs.autojs.core.plugin.xlsx.RowChunker
import org.autojs.autojs.core.plugin.xlsx.XlsxError
import org.autojs.autojs.core.plugin.xlsx.XlsxIncomingChunk
import org.autojs.autojs.core.plugin.xlsx.XlsxPluginException
import org.autojs.autojs.core.plugin.xlsx.XlsxProgress
import org.autojs.autojs.core.plugin.xlsx.XlsxProgressSink
import org.autojs.autojs.core.plugin.xlsx.XlsxRowRelay
import org.autojs.autojs.core.plugin.xlsx.XlsxRowSink
import org.autojs.autojs.core.plugin.xlsx.XlsxWorkbookClient
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import java.io.InputStreamReader
import java.util.Date
import java.util.concurrent.atomic.AtomicLong

/** One piece of work of a script call: argument checks ran before, the plugin calls run inside. zh-CN: 一次脚本调用的工作: 参数检查已先行, 插件调用在其中进行. */
internal typealias XlsxWork = suspend () -> Any?

/**
 * Receives `{ opId, percent, stage, current, total }` on a Binder thread; the engine layer hands it to the script thread.
 * zh-CN: 在 Binder 线程上接收 `{ opId, percent, stage, current, total }`; 引擎层负责交给脚本线程.
 */
internal typealias XlsxProgressListener = (Map<String, Any?>) -> Unit

/** A started long operation and how to cancel it. zh-CN: 已启动的长操作及其取消方式. */
internal class XlsxStarted(val opId: Long, val cancel: () -> Unit)

/**
 * The coroutine plumbing shared by the convenience layer, the object layer and the Node / Bun bridge (3-Tally Sheet roadmap
 * P1.3, P1.4): every Binder call runs on the IO dispatcher, long operations end through their sink and are cancelled when the
 * caller is (D47: stopping the script cancels them), paged reads follow `nextRow`, streamed reads hand each chunk to the
 * caller before they acknowledge it. No timeout applies (appendix D Q6). No Rhino here.
 * zh-CN: 便捷层, 对象层与 Node / Bun 桥接共用的协程管道 (3-Tally Sheet 路线图 P1.3, P1.4): 每个 Binder 调用都在 IO 分发器上执行, 长操作经其 sink 结束,
 * 调用方被取消时一并取消 (D47: 停止脚本即取消), 分页读取沿 `nextRow` 前进, 流式读取先把每块交给调用方再确认. 不设超时 (附录 D Q6). 这里没有 Rhino.
 */
internal object XlsxRuns {

    suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    /**
     * Runs [block] on the IO dispatcher and answers its result even when the caller was cancelled meanwhile, so that a call
     * the plugin completed is never taken for one it did not (3-Tally Sheet roadmap Q104 (b): a row chunk the plugin accepted
     * is counted); the caller checks the cancellation afterwards. The switch to IO happens inside the NonCancellable context,
     * since a withContext that changes the dispatcher discards its result when the caller was cancelled meanwhile.
     * zh-CN: 在 IO 调度器上执行 [block], 即使调用方期间已被取消也返回其结果, 使插件已完成的调用不会被当作未完成 (3-Tally Sheet 路线图 Q104 (b): 插件已接收的行块
     * 一定计入); 由调用方在之后检查取消. 切换到 IO 发生在 NonCancellable 上下文之内, 因为切换调度器的 withContext 在调用方期间被取消时会丢弃结果.
     */
    suspend fun <T> settled(block: () -> T): T = withContext(NonCancellable) { withContext(Dispatchers.IO) { block() } }

    /** Runs [block] even when the caller is cancelled; failures are dropped. zh-CN: 即使调用方已取消也执行 [block]; 忽略失败. */
    suspend fun quietly(block: () -> Unit) {
        withContext(NonCancellable + Dispatchers.IO) { runCatching(block) }
    }

    fun progress(opId: Long, progress: XlsxProgress): Map<String, Any?> = linkedMapOf(
        "opId" to opId,
        "percent" to progress.percent,
        "stage" to progress.stage,
        "current" to progress.current,
        "total" to progress.total,
    )

    /**
     * Starts one long operation through [start] and waits for its completion bundle; a cancelled caller cancels the operation.
     * zh-CN: 经 [start] 启动一个长操作并等待其完成 bundle; 调用方取消时取消该操作.
     */
    suspend fun awaitOperation(listener: XlsxProgressListener?, start: suspend (XlsxProgressSink) -> XlsxStarted): Bundle {
        val done = CompletableDeferred<Bundle>()
        val opId = AtomicLong(0L)
        val sink = object : XlsxProgressSink {
            override fun onProgress(progress: XlsxProgress) {
                listener?.let { runCatching { it(progress(opId.get(), progress)) } }
            }

            override fun onComplete(result: Bundle) {
                done.complete(result)
            }

            override fun onError(error: XlsxError) {
                done.completeExceptionally(XlsxPluginException(error))
            }
        }
        val started = withContext(NonCancellable + Dispatchers.IO) { start(sink) }
        opId.set(started.opId)
        return try {
            done.await()
        } catch (e: CancellationException) {
            quietly { started.cancel() }
            throw e
        }
    }

    /**
     * All rows of a `readRows` request, page by page: the following pages start at `nextRow`, carry the remaining `limit`
     * and, for object rows without `headerNames`, the names of the first page (with `header` still set the plugin skips the
     * header row of the range and keys the rows by these names). Values are plain ([PlainRowValues]).
     * zh-CN: `readRows` 请求的全部行, 逐页读取: 后续页从 `nextRow` 开始, 带剩余的 `limit`, 对象行且未给 `headerNames` 时带第一页的列名 (`header` 仍为
     * true, 插件跳过区域的表头行并以这些列名作键). 值为普通值 ([PlainRowValues]).
     */
    suspend fun readAll(client: XlsxWorkbookClient, request: XlsxRequest): List<Any?> {
        val all = ArrayList<Any?>()
        val limit = request[XlsxContract.KEY_LIMIT] as Int?
        var page = request
        while (true) {
            val bundle = page.toBundle()
            val answer = io { client.readRows(bundle, PlainRowValues) }
            all.addAll(answer.rows as List<*>)
            if (!answer.hasMore || answer.rowCount == 0) break
            if (limit != null && all.size >= limit) break
            val next = page.copy().put(XlsxContract.KEY_FROM, answer.nextRow)
            if (limit != null) next.put(XlsxContract.KEY_LIMIT, limit - all.size)
            if (page[XlsxContract.KEY_HEADER] == true && page[XlsxContract.KEY_HEADER_NAMES] == null) {
                (all.firstOrNull() as? Map<*, *>)?.let { first -> next.put(XlsxContract.KEY_HEADER_NAMES, first.keys.map { it.toString() }.toTypedArray()) }
            }
            page = next
        }
        return all
    }

    private class StreamEnd(val rowCount: Long)

    /**
     * Streams the rows of [request] chunk by chunk: [deliver] runs in the caller's context (the script thread of a synchronous
     * call) and returns false to stop early; the chunk is acknowledged after [deliver] returned. Returns the rows delivered.
     * zh-CN: 逐块流式读取 [request] 的行: [deliver] 在调用方上下文中运行 (同步调用即脚本线程), 返回 false 提前停止; [deliver] 返回后才确认该块.
     * 返回已交付的行数.
     */
    suspend fun stream(client: XlsxWorkbookClient, carrier: RowChunkCarrier, request: XlsxRequest, deliver: suspend (XlsxIncomingChunk) -> Boolean): Long {
        val channel = Channel<Any>(Channel.UNLIMITED)
        val sink = object : XlsxRowSink {
            override fun onRows(chunk: XlsxIncomingChunk) {
                if (channel.trySend(chunk).isFailure) chunk.close()
            }

            override fun onEnd(rowCount: Long) {
                channel.trySend(StreamEnd(rowCount))
                channel.close()
            }

            override fun onError(error: XlsxError) {
                channel.trySend(error)
                channel.close()
            }
        }
        val bundle = request.toBundle()
        val opId = withContext(NonCancellable + Dispatchers.IO) { client.streamRows(bundle, XlsxRowRelay(sink, carrier)) }
        var delivered = 0L
        var ended = false
        try {
            for (item in channel) {
                when (item) {
                    is XlsxIncomingChunk -> {
                        val more = item.use { deliver(it) }
                        delivered += item.rowCount
                        io { client.ackRows(opId, item.chunkIndex) }
                        if (!more) {
                            ended = true
                            quietly { client.cancel(opId) }
                            break
                        }
                    }
                    is StreamEnd -> {
                        ended = true
                        break
                    }
                    is XlsxError -> {
                        ended = true
                        throw XlsxPluginException(item)
                    }
                }
            }
            return delivered
        } catch (e: Throwable) {
            // Stopped, cancelled, or a callback that threw: the plugin stops reading. zh-CN: 停止, 取消或回调抛出: 插件停止读取.
            if (!ended) quietly { client.cancel(opId) }
            throw e
        } finally {
            channel.close()
            while (true) {
                val left = channel.tryReceive().getOrNull() ?: break
                (left as? XlsxIncomingChunk)?.close()
            }
        }
    }

    /**
     * The rows of a script value encoded into contract chunks up front (on the calling thread, so a Rhino array is read where
     * it lives); the first chunk of a non-empty write is never empty.
     * zh-CN: 预先把脚本值中的行编码为契约行块 (在调用线程上进行, 以便在 Rhino 数组所在线程读取); 非空写入的第一块不为空.
     */
    fun chunks(rows: Any?): List<RowChunk> = RowChunker(RowChunker.rowsOf(rows)).asSequence().toList()

    /**
     * The keys of the first row of [chunk] when it is an object row, else null (read with a streaming parser, the rest of the
     * chunk is not decoded).
     * zh-CN: [chunk] 首行为对象行时返回其键, 否则为 null (用流式解析器读取, 不解码行块其余部分).
     */
    fun objectKeys(chunk: RowChunk?): List<String>? {
        if (chunk == null || chunk.rowCount == 0) return null
        JsonReader(InputStreamReader(chunk.bytes.inputStream(), Charsets.UTF_8)).use { reader ->
            reader.beginArray()
            if (!reader.hasNext() || reader.peek() != JsonToken.BEGIN_OBJECT) return null
            reader.beginObject()
            val keys = ArrayList<String>()
            while (reader.hasNext()) {
                keys += reader.nextName()
                reader.skipValue()
            }
            return keys
        }
    }

    /**
     * A plugin JSON document with `{"$d": n}` values turned into dates (cell values of `getCell`).
     * zh-CN: 把 `{"$d": n}` 值转为日期的插件 JSON 文档 (`getCell` 的单元格值).
     */
    fun revive(value: Any?): Any? = when (value) {
        is Map<*, *> -> {
            val date = value[XlsxContract.FIELD_DATE]
            if (value.size == 1 && date is Number) Date(date.toLong()) else LinkedHashMap<String, Any?>().also { out -> value.forEach { (k, v) -> out[k.toString()] = revive(v) } }
        }
        is List<*> -> value.map { revive(it) }
        else -> value
    }

    /** A JSON document of [answer] under [key] as plain values. zh-CN: [answer] 中 [key] 下的 JSON 文档, 转为普通值. */
    fun document(answer: Bundle, key: String): Any? = XlsxValues.parse(answer.getString(key))

    /**
     * The script `SheetResult` of a completion: `path` first (when there is one), then the plugin's `result` document, then
     * `removed` of `dedupe`.
     * zh-CN: 完成通知对应的脚本 `SheetResult`: 先是 `path` (有时), 然后是插件的 `result` 文档, 最后是 `dedupe` 的 `removed`.
     */
    fun result(answer: Bundle, path: String?): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        if (path != null) out["path"] = path
        (document(answer, XlsxContract.KEY_RESULT) as? Map<*, *>)?.forEach { (key, value) -> if (key != "path") out[key.toString()] = value }
        if (answer.containsKey(XlsxContract.KEY_REMOVED)) out["removed"] = answer.getInt(XlsxContract.KEY_REMOVED)
        return out
    }

    /** The sheet names of an `info` document. zh-CN: `info` 文档中的工作表名称. */
    fun sheetNames(info: Any?): List<String> =
        ((info as? Map<*, *>)?.get("sheets") as? List<*>).orEmpty().mapNotNull { (it as? Map<*, *>)?.get("name")?.toString() }

    /** A count field of a `sheetInfo` document. zh-CN: `sheetInfo` 文档中的计数字段. */
    fun count(info: Any?, key: String): Int = ((info as? Map<*, *>)?.get(key) as? Number)?.toInt() ?: 0

    fun failure(code: String, message: String): XlsxPluginException = org.autojs.autojs.core.plugin.xlsx.XlsxErrorMapper.failure(code, message)

    fun unsupported(message: String): XlsxPluginException = failure(XlsxErrorCodes.UNSUPPORTED, message)
}
