package org.autojs.autojs.core.plugin.center

import androidx.annotation.StringRes
import org.autojs.autojs6.R

/**
 * Why Plugin Center suspended a plugin ([PluginEnableSuspension]): the code and message of the failure that switched it
 * off. Stored with the suspension ([PluginEnableStore.suspend]), so that the row can say why the plugin is off until it is
 * switched on again, also after the host process was restarted (docs/issues/ROADMAP.md P25, D25). [code] and [message]
 * are null for a suspension stored without a reason (before P25, or a failure without a message).
 * zh-CN: 插件中心挂起插件的原因 ([PluginEnableSuspension]): 使插件被关闭的那次失败的错误码与消息. 与挂起一同存储 ([PluginEnableStore.suspend]),
 * 使列表在插件重新打开之前一直能说明它为何关闭, 宿主进程重启后也是如此 (docs/issues/ROADMAP.md P25, D25). 没有原因的挂起 (P25 之前存储的,
 * 或失败没有消息) 的 [code] 与 [message] 为 null.
 */
data class PluginSuspensionReason(val code: PluginErrorCode?, val message: String?) {

    /**
     * The stored text: the code name on the first line, the message after it.
     * zh-CN: 存储的文本: 第一行为错误码名称, 其后为消息.
     */
    fun encode(): String = (code?.name ?: "") + "\n" + message.orEmpty()

    /**
     * The row line: a connection the system blocked ([PluginErrorCode.BIND_SECURITY_EXCEPTION]) is named as such, any
     * other reason says the plugin could not be connected.
     * zh-CN: 列表上的一行: 被系统拦截的连接 ([PluginErrorCode.BIND_SECURITY_EXCEPTION]) 如实说明, 其他原因说明无法连接.
     */
    @get:StringRes
    val lineText: Int
        get() = if (code == PluginErrorCode.BIND_SECURITY_EXCEPTION) R.string.text_plugin_suspended_connection_blocked else R.string.text_plugin_suspended_unreachable

    companion object {

        /**
         * Longer messages are cut: the row shows one line of the reason and the details dialog the message, which a stack
         * of causes may make very long. zh-CN: 更长的消息会被截断: 列表只显示一行原因, 详情对话框显示消息, 而多层原因可能使消息很长.
         */
        const val MAX_MESSAGE_LENGTH = 2000

        /** A suspension stored without a reason. zh-CN: 存储时没有原因的挂起. */
        @JvmField
        val UNKNOWN = PluginSuspensionReason(null, null)

        /** The reason of a suspension caused by [error]. zh-CN: 由 [error] 引起的挂起的原因. */
        fun of(error: PluginError?): PluginSuspensionReason? = error?.let {
            PluginSuspensionReason(it.code, it.message?.takeIf { message -> message.isNotBlank() }?.take(MAX_MESSAGE_LENGTH))
        }

        /**
         * Reads [encode]d text; an unknown code name (a later host wrote it) keeps the message. Null for no text.
         * zh-CN: 读取 [encode] 写出的文本; 未知的错误码名称 (由更新的宿主写入) 仍保留消息. 没有文本时为 null.
         */
        fun decode(text: String?): PluginSuspensionReason? {
            if (text.isNullOrEmpty()) return null
            val newline = text.indexOf('\n')
            val codeName = if (newline < 0) text else text.substring(0, newline)
            val message = if (newline < 0) null else text.substring(newline + 1).takeIf { it.isNotBlank() }
            val code = PluginErrorCode.values().firstOrNull { it.name == codeName }
            return PluginSuspensionReason(code, message)
        }
    }
}
