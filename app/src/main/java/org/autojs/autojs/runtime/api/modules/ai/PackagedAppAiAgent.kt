package org.autojs.autojs.runtime.api.modules.ai

import com.google.gson.JsonObject
import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.AugmentMembers
import org.autojs.autojs.runtime.exception.PackagedAppUnavailable
import org.autojs.autojs.util.RhinoUtils
import org.autojs.autojs.util.RhinoUtils.js_json_parse
import org.mozilla.javascript.Callable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.ScriptRuntime as RhinoScriptRuntime

/**
 * The `ai.agent` members of a packaged app that need the 3-Stove Agent plugin (docs/inrt-slim/ROADMAP.md P6.26, D55, Q217):
 * the plugin client is in the app flavor only, and a packaged app cannot bind the plugin (its permission is a signature
 * permission). `run`, `create` and `get` throw the error object of `ai.agent`, `{ code, message }`, with the code
 * `PACKAGED_APP_UNAVAILABLE` and the text "only available in AutoJs6" (P6.10), whatever the arguments and whether or not
 * the plugin is installed; `list`, `catalog` and `presets` return a Promise rejected with it. `status()` answers, after the
 * argument check of AutoJs6, the snapshot of a link that is never made: `{ state: "detached", queuedCount: 0, errorCode:
 * "PACKAGED_APP_UNAVAILABLE", reason }`, with that text as `reason` (Q217). The Agent that Node.js and Bun delegate to
 * AutoJs6 does not go through it.
 *
 * zh-CN: 打包应用中需要 3-Stove Agent 插件的 `ai.agent` 成员 (docs/inrt-slim/ROADMAP.md P6.26, D55, Q217): 插件客户端只在 app 风味中,
 * 打包应用也绑定不了插件 (其权限是签名权限). `run`, `create` 与 `get` 抛出 `ai.agent` 的错误对象 `{ code, message }`, 错误码为
 * `PACKAGED_APP_UNAVAILABLE`, 文字为 "只在 AutoJs6 中可用" (P6.10), 与参数和插件是否安装无关; `list`, `catalog` 与 `presets` 返回以它拒绝的
 * Promise. `status()` 在与 AutoJs6 相同的参数检查之后应答一条永远不会建立的链路的快照: `{ state: "detached", queuedCount: 0, errorCode:
 * "PACKAGED_APP_UNAVAILABLE", reason }`, `reason` 为上述文字 (Q217). Node.js 与 Bun 委托给 AutoJs6 的 Agent 不经过它.
 */
internal class PackagedAppAiAgent(private val runtime: ScriptRuntime) : ArgumentGuards(), AiAgentBackend {

    override fun run(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any? = throw failure("run")

    override fun create(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any? = throw failure("create")

    override fun get(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any? = throw failure("get")

    override fun list(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any? = rejected("list")

    override fun catalog(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any? = rejected("catalog")

    override fun presets(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any? = rejected("presets")

    override fun status(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any? = AugmentMembers.asCurrent("aiAgent", "status") {
        ensureArgumentsLengthInRange(args, 0..0) { js_json_parse(status().toString()) }
    }

    override fun close() = Unit

    private fun failure(member: String) = AiAgentJsErrors.coded(PackagedAppUnavailable.CODE, message(member))

    /**
     * `Promise.reject(error)` with the global `Promise` of the script: the failure is known before any work starts, so
     * nothing waits on the script's looper (as the placeholder objects of P6.24 reject).
     *
     * zh-CN: 以脚本全局 `Promise` 调用 `Promise.reject(error)`: 失败在任何工作开始前就已确定, 所以不占用脚本 looper 的等待 (与 P6.24 的占位对象拒绝的方式相同).
     */
    private fun rejected(member: String): Any = RhinoUtils.withRhinoContext(runtime) { cx ->
        val scope = runtime.topLevelScope
        val promise = RhinoScriptRuntime.toObject(cx, scope, RhinoScriptRuntime.name(cx, scope, "Promise"))
        val error = AiAgentJsErrors.value(PackagedAppUnavailable.CODE, message(member))
        (ScriptableObject.getProperty(promise, "reject") as Callable).call(cx, scope, promise, arrayOf(error))
    }

    companion object {

        /**
         * The text of P6.10 for the member [member] of `ai.agent` (null for the object itself), e.g. `ai.agent.run: only
         * available in AutoJs6, not in packaged applications.`
         *
         * zh-CN: `ai.agent` 的成员 [member] (对象本身为 null) 的 P6.10 文字, 例如 `ai.agent.run: 只在 AutoJs6 中可用, 打包应用不支持.`
         */
        fun message(member: String?): String = PackagedAppUnavailable.message(if (member == null) OBJECT else "$OBJECT.$member")

        /** The answer of `status()` (Q217). zh-CN: `status()` 的应答 (Q217). */
        fun status(): JsonObject = JsonObject().apply {
            addProperty("state", "detached")
            addProperty("queuedCount", 0)
            addProperty("errorCode", PackagedAppUnavailable.CODE)
            addProperty("reason", message(null))
        }

        private const val OBJECT = "ai.agent"

    }

}
