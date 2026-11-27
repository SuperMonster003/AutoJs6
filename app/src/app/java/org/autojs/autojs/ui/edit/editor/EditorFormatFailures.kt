package org.autojs.autojs.ui.edit.editor

import android.content.Context
import android.util.Log
import androidx.annotation.VisibleForTesting
import org.autojs.autojs.AutoJs
import org.autojs.autojs.script.JsBeautifier.FormatException
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R

/**
 * Reports a failed "Format code" in either editor engine: a toast with a short reason, and the full error in the app
 * log (the "Log" page), instead of a bare "Failed to format" (feedback-680 P33.3).
 * zh-CN: 报告两种编辑器引擎的 "格式化代码" 失败: toast 显示简短原因, 完整错误写入应用日志 ("日志" 页面), 不再只显示 "格式化失败".
 */
object EditorFormatFailures {

    private const val TAG = "EditorFormatFailures"

    /**
     * Prefix of the error message that the Ace editor plugin sends when its formatter throws
     * (autojs6_ace_bridge.js beautify()). zh-CN: Ace 编辑器插件格式化抛出异常时发送的错误消息前缀.
     */
    const val ACE_BEAUTIFY_ERROR_PREFIX = "Beautify failed:"

    /**
     * The last toast text, for device tests. zh-CN: 最近一次 toast 文字, 供设备测试读取.
     */
    @VisibleForTesting
    @Volatile
    var lastReportedText: String? = null
        private set

    @VisibleForTesting
    fun resetLastReportedText() {
        lastReportedText = null
    }

    fun reasonOf(context: Context, e: Throwable): String = when (e) {
        is FormatException -> when (e.reason) {
            FormatException.Reason.OUTPUT_INVALID -> context.getString(R.string.text_format_failure_output_invalid, e.line)
            FormatException.Reason.OUT_OF_MEMORY -> context.getString(R.string.text_format_failure_out_of_memory)
            FormatException.Reason.NESTED_TOO_DEEP -> context.getString(R.string.text_format_failure_nested_too_deep)
            FormatException.Reason.ENGINE_ERROR -> context.getString(
                R.string.text_format_failure_engine_error,
                e.detail ?: e.cause?.javaClass?.simpleName ?: e.javaClass.simpleName,
            )
        }
        else -> e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
    }

    fun report(context: Context, e: Throwable) = report(context, reasonOf(context, e), Log.getStackTraceString(e))

    /**
     * Handles an error message from the Ace editor plugin. Returns false when it is not a formatting error.
     * zh-CN: 处理 Ace 编辑器插件的错误消息, 不是格式化错误时返回 false.
     */
    fun reportAceError(context: Context, message: String, detail: String?): Boolean {
        if (!message.startsWith(ACE_BEAUTIFY_ERROR_PREFIX)) {
            return false
        }
        val reason = message.removePrefix(ACE_BEAUTIFY_ERROR_PREFIX).trim().ifEmpty { message }
        report(context, reason.lineSequence().first().take(REASON_MAX_LENGTH), listOfNotNull(message, detail).joinToString("\n"))
        return true
    }

    private fun report(context: Context, reason: String, logDetail: String?) {
        val text = context.getString(R.string.text_failed_to_format_with_reason, reason)
        lastReportedText = text
        ViewUtils.showToast(context, text, true)
        val entry = if (logDetail.isNullOrBlank()) text else "$text\n$logDetail"
        runCatching { AutoJs.instance.globalConsole.error(entry) }.onFailure { Log.w(TAG, entry, it) }
    }

    private const val REASON_MAX_LENGTH = 200
}
