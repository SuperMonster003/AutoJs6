package org.autojs.autojs.runtime.api.modules.ai

import com.google.gson.JsonObject
import org.autojs.autojs.runtime.api.ai.AiAgentCodedFailure
import org.autojs.autojs.runtime.api.ai.AiAgentContractValues
import org.autojs.autojs.util.RhinoUtils.js_json_parse
import org.mozilla.javascript.JavaScriptException
import org.mozilla.javascript.RhinoException
import java.util.concurrent.TimeoutException

/**
 * Native Rhino lambdas must explicitly turn Java failures into catchable script errors.
 *
 * The error of `ai.agent` is the plain object `{ code, message, hint? }`. Packaged apps keep this object
 * (docs/inrt-slim/ROADMAP.md P6.26, D55), so it takes the codes from [AiAgentContractValues] and the failures of the plugin
 * client as [AiAgentCodedFailure].
 *
 * zh-CN: `ai.agent` 的错误是普通对象 `{ code, message, hint? }`. 打包应用保留本对象 (docs/inrt-slim/ROADMAP.md P6.26, D55), 因此错误码取自
 * [AiAgentContractValues], 插件客户端的失败按 [AiAgentCodedFailure] 识别.
 */
internal object AiAgentJsErrors {
    inline fun <T> guard(action: () -> T): T = try { action() } catch (error: Exception) {
        when (error) {
            is RhinoException, is InterruptedException -> throw error
            else -> raise(error)
        }
    }
    fun raise(error: Exception): Nothing {
        val code = when (error) {
            is AiAgentCodedFailure -> error.code
            is TimeoutException -> "JOIN_TIMEOUT"
            else -> error.message?.takeIf { it in AiAgentContractValues.ERROR_CODES } ?: AiAgentContractValues.ERROR_INVALID_REQUEST
        }
        throw coded(code, error.message ?: code, (error as? AiAgentCodedFailure)?.hint)
    }

    /** The script error `{ code, message, hint? }`, thrown as a JavaScriptException. zh-CN: 以 JavaScriptException 抛出的脚本错误 `{ code, message, hint? }`. */
    fun coded(code: String, message: String, hint: String? = null): JavaScriptException =
        JavaScriptException(value(code, message, hint), "ai.agent", 0)

    /** The error object `{ code, message, hint? }` itself, e.g. for a rejected Promise. zh-CN: 错误对象 `{ code, message, hint? }` 本身, 例如用于被拒绝的 Promise. */
    fun value(code: String, message: String, hint: String? = null): Any? = js_json_parse(JsonObject().apply {
        addProperty("code", code); addProperty("message", message)
        hint?.let { addProperty("hint", it) }
    }.toString())
}
