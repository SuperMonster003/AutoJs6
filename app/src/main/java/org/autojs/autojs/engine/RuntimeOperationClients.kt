package org.autojs.autojs.engine

import android.util.Base64
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.util.UUID

/**
 * Execution-owned clients of a plugin family whose calls outlast one transport request (api-coverage P3.5 / P4.5: the gallery
 * and batch rename modules; the shape of [RuntimeEpubBridge]). Every transport request stays short: `open` makes a client,
 * `start` launches an operation in a cancellable coroutine, `poll` drains its events in fragments that fit the Node and Bun
 * JSON transports, `cancel` ends one operation and `close` ends the client. A family routed with [STAGED_METHODS] also takes
 * `stage`, which carries `start` arguments above one request in pieces (3-Tally Sheet Q41 (a)). [S] is what one client owns;
 * closing the client closes it.
 *
 * zh-CN: 调用会超过一次传输请求时长的插件族的执行级客户端 (api-coverage P3.5 / P4.5: gallery 与 batch_rename 模块, 形态同 [RuntimeEpubBridge]). 每个传输请求都很短: open 建客户端,
 * start 在可取消协程里启动操作, poll 按 Node 与 Bun JSON 传输能容纳的分片取事件, cancel 结束一个操作, close 结束客户端. 以 [STAGED_METHODS] 路由的插件族另接受
 * `stage`, 把超过单次请求的 `start` 参数分段送达 (3-Tally Sheet Q41 (a)). [S] 是一个客户端拥有的对象, 随客户端关闭.
 */
internal abstract class RuntimeOperationClients<S : Closeable>(private val module: String, private val errorPrefix: String) : Closeable {

    private val clients = LinkedHashMap<String, Client>()
    private var closed = false

    protected abstract val operations: Set<String>

    protected abstract fun newSession(): S

    /** The `{ code, message }` of a failure. zh-CN: 失败的 `{ code, message }`. */
    protected abstract fun errorOf(error: Throwable): Pair<String, String>

    protected abstract suspend fun invoke(client: Client, id: String, method: String, args: JSONArray): Any?

    /**
     * The value of the `reject` event of a failed operation; [errorOf] by default, a family may add fields (the task id of
     * `video` / `audio`, 3-Slate Studio roadmap P1.6).
     * zh-CN: 失败操作的 `reject` 事件值; 默认为 [errorOf], 插件族可以添加字段 (`video` / `audio` 的任务号, 3-Slate Studio 路线图 P1.6).
     */
    protected open fun rejectionOf(error: Throwable): Map<String, Any?> = errorOf(error).let { (code, message) -> mapOf("code" to code, "message" to message) }

    /** An operation was cancelled: release what it created. zh-CN: 操作被取消: 释放它创建的对象. */
    protected open fun onCancel(client: Client, id: String) = Unit

    /**
     * The failure of a `stage` above [maxStagedBytes]; a family may answer its own limit code.
     * zh-CN: `stage` 超过 [maxStagedBytes] 时的失败; 插件族可以返回自己的超限错误码.
     */
    protected open fun stagedLimitError(message: String): Throwable = IllegalStateException(message)

    /** The staged bytes one client keeps at most. zh-CN: 一个客户端最多暂存的字节数. */
    protected open val maxStagedBytes: Long get() = MAX_STAGED_BYTES

    fun dispatch(request: NodeBridgeRequest, reply: (NodeBridgeResponse) -> Unit) {
        try {
            val args = JSONArray(request.argsJson)
            val value: Any? = if (request.method == "open") {
                require(args.length() == 0) { "$module.open takes no arguments" }
                synchronized(clients) {
                    check(!closed) { "$module execution has ended" }
                    val id = UUID.randomUUID().toString()
                    clients[id] = Client()
                    mapOf("id" to id)
                }
            } else {
                val id = args.getString(0)
                if (request.method == "close") closeClient(id) else {
                    val client = synchronized(clients) { clients[id] } ?: throw IllegalStateException("$module client is closed or belongs to another execution")
                    when (request.method) {
                        "start" -> client.start(args.getString(1), client.argumentsOf(args.get(2)))
                        "stage" -> client.stage(if (args.isNull(1)) null else args.getString(1), args.getString(2))
                        "poll" -> client.poll(args.getJSONArray(1))
                        "cancel" -> client.cancel(args.getString(1))
                        else -> throw IllegalArgumentException("Unknown $module bridge method")
                    }
                }
            }
            reply(NodeBridgeResponse.success(request.id, NodeBridgeJson.valueToJson(JSONObject.wrap(value))))
        } catch (error: Throwable) {
            val (code, message) = errorOf(error)
            reply(NodeBridgeResponse.failure(request.id, NodeBridgeError(code = "ERR_AUTOJS6_${errorPrefix}_$code", message = message, module = module, method = request.method)))
        }
    }

    fun closeClient(id: String): Boolean {
        val client = synchronized(clients) { clients.remove(id) } ?: return false
        client.close()
        return true
    }

    override fun close() {
        val ids = synchronized(clients) { closed = true; clients.keys.toList() }
        ids.forEach(::closeClient)
    }

    private class Event(val id: String, val bytes: ByteArray, var offset: Int = 0)

    inner class Client : Closeable {
        val session: S = newSession()
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val lock = Any()
        private val jobs = LinkedHashMap<String, Job>()
        private val events = ArrayDeque<Event>()
        private val uploads = HashMap<String, ByteArrayOutputStream>()
        private var stagedBytes = 0L
        private var ended = false

        /**
         * Appends a piece of a `start` argument array to the upload [upload] (a new upload when `null`) and answers its id
         * (3-Tally Sheet Q41 (a): arguments above the transport's request size arrive in pieces; `start` then names the
         * upload instead of the array). [piece] is base64 of the UTF-8 JSON.
         * zh-CN: 把 `start` 参数数组的一段追加到上传 [upload] (为 `null` 时新建) 并返回其 id (3-Tally Sheet Q41 (a): 超过传输单次请求大小的参数分段送达; 随后
         * `start` 以上传 id 代替数组). [piece] 是 UTF-8 JSON 的 base64.
         */
        fun stage(upload: String?, piece: String): Map<String, String> {
            val bytes = Base64.decode(piece, Base64.NO_WRAP)
            synchronized(lock) {
                check(!ended) { "$module client has closed" }
                val id = upload ?: UUID.randomUUID().toString()
                val buffer = if (upload == null) ByteArrayOutputStream().also { uploads[id] = it }
                else uploads[upload] ?: throw IllegalArgumentException("Unknown $module upload: $upload")
                if (stagedBytes + bytes.size > maxStagedBytes) {
                    uploads.remove(id)?.let { stagedBytes -= it.size() }
                    throw stagedLimitError("$module staged arguments exceed $maxStagedBytes bytes")
                }
                buffer.write(bytes)
                stagedBytes += bytes.size
                return mapOf("id" to id)
            }
        }

        /** The argument array of a `start`: the array itself or a staged upload. zh-CN: `start` 的参数数组: 数组本身或已暂存的上传. */
        fun argumentsOf(value: Any): JSONArray = when (value) {
            is JSONArray -> value
            is String -> {
                val bytes = synchronized(lock) {
                    uploads.remove(value)?.also { stagedBytes -= it.size() }?.toByteArray()
                } ?: throw IllegalArgumentException("Unknown $module upload: $value")
                JSONArray(String(bytes, Charsets.UTF_8))
            }
            else -> throw IllegalArgumentException("$module.start takes an argument array or an upload id")
        }

        fun start(method: String, args: JSONArray): Map<String, String> {
            require(method in operations) { "Unknown $module operation: $method" }
            val id = UUID.randomUUID().toString()
            synchronized(lock) {
                check(!ended) { "$module client has closed" }
                val job = scope.launch(start = CoroutineStart.LAZY) {
                    try {
                        val result = invoke(this@Client, id, method, args)
                        currentCoroutineContext().ensureActive()
                        emit(id, "resolve", result)
                    } catch (error: Throwable) {
                        // A cancelled operation was settled by its caller; a plugin timeout is a failure of a live job.
                        if (currentCoroutineContext().isActive) {
                            emit(id, "reject", rejectionOf(error))
                        }
                    } finally {
                        synchronized(lock) { jobs.remove(id) }
                    }
                }
                jobs[id] = job
                job.invokeOnCompletion { synchronized(lock) { jobs.remove(id) } }
                job.start()
            }
            return mapOf("id" to id)
        }

        fun cancel(id: String): Boolean {
            val job = synchronized(lock) { jobs[id] }
            job?.cancel()
            onCancel(this, id)
            synchronized(lock) { events.removeAll { it.id == id } }
            return job != null
        }

        fun emit(id: String, type: String, value: Any?) {
            val bytes = NodeBridgeJson.valueToJson(JSONObject().put("type", type).put("value", JSONObject.wrap(value))).toByteArray(Charsets.UTF_8)
            synchronized(lock) {
                if (!ended) events.addLast(Event(id, bytes))
            }
        }

        /** The undrained events of [id]. zh-CN: [id] 未取走的事件数. */
        fun pending(id: String): Int = synchronized(lock) { events.count { it.id == id } }

        fun poll(selected: JSONArray): JSONArray = synchronized(lock) {
            check(!ended) { "$module client has closed" }
            val ids = (0 until selected.length()).map { selected.getString(it) }.toSet()
            val result = JSONArray()
            val iterator = events.iterator()
            while (iterator.hasNext() && result.length() < MAX_FRAGMENTS) {
                val event = iterator.next()
                if (event.id !in ids) continue
                while (event.offset < event.bytes.size && result.length() < MAX_FRAGMENTS) {
                    val size = minOf(FRAGMENT_BYTES, event.bytes.size - event.offset)
                    val data = Base64.encodeToString(event.bytes, event.offset, size, Base64.NO_WRAP)
                    event.offset += size
                    result.put(JSONObject().put("id", event.id).put("data", data).put("last", event.offset == event.bytes.size))
                }
                if (event.offset == event.bytes.size) iterator.remove()
            }
            result
        }

        override fun close() {
            synchronized(lock) {
                if (ended) return
                ended = true
                scope.cancel()
                jobs.clear()
                events.clear()
                uploads.clear()
                stagedBytes = 0
            }
            session.close()
        }
    }

    companion object {
        val METHODS = setOf("open", "start", "poll", "cancel", "close")

        /**
         * [METHODS] plus `stage`, for a family whose `start` arguments can outgrow one transport request (xlsx rows, Q41 (a)).
         * zh-CN: [METHODS] 加 `stage`, 用于 `start` 参数可能超过单次传输请求的插件族 (xlsx 的行, Q41 (a)).
         */
        val STAGED_METHODS = METHODS + "stage"

        /** One operation or session keeps at most this many undrained events. zh-CN: 一个操作或会话最多保留这么多未取走的事件. */
        const val MAX_PENDING_EVENTS = 1024

        /** One client keeps at most this many staged argument bytes. zh-CN: 一个客户端最多暂存这么多参数字节. */
        const val MAX_STAGED_BYTES = 64L * 1024 * 1024

        private const val MAX_FRAGMENTS = 3
        private const val FRAGMENT_BYTES = 12 * 1024

        fun JSONArray.json(index: Int): JsonElement? =
            if (isNull(index)) null else JsonParser.parseString(NodeBridgeJson.valueToJson(get(index)))
    }
}
