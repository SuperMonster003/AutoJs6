package org.autojs.autojs.engine

import android.content.Context
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonParser
import org.autojs.autojs.execution.AgentScriptExecutionState
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import org.autojs.autojs.runtime.api.ai.AiAgentCodedFailure
import org.autojs.autojs.runtime.api.ai.AiAgentContractValues

/**
 * The `ai.agent` bridge of Node / Bun. In AutoJs6 the clients own runs of the Agent registry ([RuntimeAgentHostRuns], made by
 * [hostRuns]; the plugin still owns execution); packaged apps give the calls to the installed AutoJs6 host
 * ([RuntimeAgentRemote]), which keeps working without the plugin part (docs/inrt-slim/ROADMAP.md P6.26, D55).
 *
 * zh-CN: Node / Bun 的 `ai.agent` 桥接. 在 AutoJs6 中客户端拥有 Agent 运行登记中的运行 ([RuntimeAgentHostRuns], 由 [hostRuns] 创建; 执行仍由插件负责);
 * 打包应用把调用交给已安装的 AutoJs6 宿主 ([RuntimeAgentRemote]), 不需要插件部分也照常可用 (docs/inrt-slim/ROADMAP.md P6.26, D55).
 */
internal class RuntimeAgentBridge(
    private val context: Context,
    workingDirectory: String,
    hostRuns: RuntimeAgentHostRuns.Factory,
    private val executionState: () -> AgentScriptExecutionState? = { null },
    private val access: RuntimeAgentAccess? = null,
) : Closeable {
    private val runs: RuntimeAgentHostRuns? = if (context.packageName == HOST) hostRuns.create(context, workingDirectory, access) else null
    private var closed = false
    private val remote by lazy { RuntimeAgentRemote(context) }
    private val actions = linkedMapOf<String, Closeable>()

    fun dispatch(request: NodeBridgeRequest, reply: (NodeBridgeResponse) -> Unit) {
        try {
            val args = JSONArray(request.argsJson)
            if (request.method == "requestAccess") {
                val owner = args.getString(0)
                if (context.packageName == HOST) { success(request, true, reply); return }
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    try {
                        synchronized(actions) {
                            check(!closed)
                            check(!actions.containsKey(owner)) { "Agent access request is already open" }
                            actions[owner] = RuntimeWebActionActivity.agentAccess(context) { granted ->
                                synchronized(actions) { actions.remove(owner) }
                                success(request, granted && remote.hasAccess(), reply)
                            }
                        }
                    } catch (error: Throwable) { reply(failed(request, error)) }
                }
                return
            }
            val value: Any? = when (request.method) {
                "close" -> { require(args.length() == 1); closeClient(args.getString(0)) }
                "context" -> { require(args.length() == 0); executionState()?.contextJson()?.let(::JSONObject) }
                "result" -> { require(args.length() == 1); executionState()?.reportResult(NodeBridgeJson.valueToJson(args.get(0))) ?: false }
                "hasAccess" -> { require(args.length() == 0); if (context.packageName == HOST) access?.allowed() ?: true else remote.hasAccess() }
                else -> {
                    if (context.packageName != HOST) { remote.dispatch(request, reply); return }
                    val runs = checkNotNull(runs)
                    when (request.method) {
                        "open" -> { require(args.length() == 0); mapOf("id" to runs.open()) }
                        else -> runs.call(request.method, args)
                    }
                }
            }
            success(request, value, reply)
        } catch (error: Throwable) { reply(failed(request, error)) }
    }

    fun closeClient(id: String): Boolean {
        synchronized(actions) { actions.remove(id)?.let { action -> android.os.Handler(android.os.Looper.getMainLooper()).post { action.close() } } }
        if (context.packageName != HOST) return remote.closeClient(id)
        return runs?.closeClient(id) ?: false
    }

    override fun close() {
        runs?.close()
        val pending = synchronized(actions) { closed = true; actions.values.toList().also { actions.clear() } }
        android.os.Handler(android.os.Looper.getMainLooper()).post { pending.forEach { it.close() } }
        if (context.packageName != HOST) remote.close()
    }

    companion object {
        const val HOST = "org.autojs.autojs6"
        val methods = setOf("open", "start", "poll", "ack", "cancel", "release", "close", "context", "result", "hasAccess", "requestAccess")
        val operations = setOf("run", "get", "list", "catalog", "presets", "status", "run.respond", "run.confirm", "run.cancel", "run.release")
        internal fun string(value: JsonElement): String { require(value.isJsonPrimitive && value.asJsonPrimitive.isString); return value.asString }
        internal fun jsonValue(value: Any?): JsonElement = when (value) {
            null -> JsonNull.INSTANCE
            is JsonElement -> value
            else -> JsonParser.parseString(NodeBridgeJson.valueToJson(JSONObject.wrap(value)))
        }
        private fun success(request: NodeBridgeRequest, value: Any?, reply: (NodeBridgeResponse) -> Unit) =
            reply(NodeBridgeResponse.success(request.id, jsonValue(value).toString()))
        internal fun errorValue(error: Throwable): Map<String, String> = buildMap {
            put("name", "AgentError")
            put("code", when (error) {
                is AiAgentCodedFailure -> error.code
                is SecurityException -> "PERMISSION_DENIED"
                else -> error.message?.takeIf { it in AiAgentContractValues.ERROR_CODES } ?: AiAgentContractValues.ERROR_INVALID_REQUEST
            })
            put("message", error.message ?: "Agent request failed")
            (error as? AiAgentCodedFailure)?.hint?.let { put("hint", it) }
        }
        private fun failed(request: NodeBridgeRequest, error: Throwable): NodeBridgeResponse {
            val value = errorValue(error)
            return NodeBridgeResponse.failure(request.id, NodeBridgeError(code = "ERR_AUTOJS6_AGENT_${value["code"]}", message = value.getValue("message"), module = "aiAgent", method = request.method))
        }
    }
}

/** A delegated application's consent and persistent run ownership are enforced by the host. */
internal interface RuntimeAgentAccess {
    fun allowed(): Boolean
    fun owns(id: String): Boolean
    fun created(id: String)
}
