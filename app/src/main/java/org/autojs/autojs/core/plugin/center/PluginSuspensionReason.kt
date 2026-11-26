package org.autojs.autojs.core.plugin.center

import androidx.annotation.StringRes
import org.autojs.autojs6.R

/**
 * Why Plugin Center suspended a plugin ([PluginEnableSuspension]): the code and message of the failure that switched it
 * off, and whether the system refused the binding ([bindRefused], D29). Stored with the suspension
 * ([PluginEnableStore.suspend]), so that the row can say why the plugin is off until it is switched on again, also after
 * the host process was restarted (docs/issues/ROADMAP.md P25, D25). [code] and [message] are null for a suspension stored
 * without a reason (before P25, or a failure without a message).
 * zh-CN: 插件中心挂起插件的原因 ([PluginEnableSuspension]): 使插件被关闭的那次失败的错误码与消息, 以及系统是否拒绝了绑定 ([bindRefused], D29).
 * 与挂起一同存储 ([PluginEnableStore.suspend]), 使列表在插件重新打开之前一直能说明它为何关闭, 宿主进程重启后也是如此 (docs/issues/ROADMAP.md P25, D25).
 * 没有原因的挂起 (P25 之前存储的, 或失败没有消息) 的 [code] 与 [message] 为 null.
 */
data class PluginSuspensionReason(val code: PluginErrorCode?, val message: String?, val bindRefused: Boolean = false) {

    /**
     * The stored text: the code name on the first line, followed by ` refused` for a binding the system refused
     * ([bindRefused]), the message after it.
     * zh-CN: 存储的文本: 第一行为错误码名称, 系统拒绝了绑定时 ([bindRefused]) 其后接 ` refused`, 其后各行为消息.
     */
    fun encode(): String = (code?.name ?: "") + (if (bindRefused) " $REFUSED" else "") + "\n" + message.orEmpty()

    /**
     * Whether the system blocked the connection of a plugin whose signer resolved as [authorizedState]: a SecurityException
     * ([PluginErrorCode.BIND_SECURITY_EXCEPTION]) for any plugin, as before, and a refused binding for an official plugin
     * ([PluginBindBlockedHint], D29).
     * zh-CN: 签名解析为 [authorizedState] 的插件的连接是否被系统拦截: 任何插件的 SecurityException ([PluginErrorCode.BIND_SECURITY_EXCEPTION]),
     * 与此前一致, 以及官方插件被拒绝的绑定 ([PluginBindBlockedHint], D29).
     */
    fun isBlocked(authorizedState: PluginAuthorizedState?): Boolean =
        code == PluginErrorCode.BIND_SECURITY_EXCEPTION || PluginBindBlockedHint.applies(authorizedState, code, bindRefused)

    /**
     * The row line: a connection the system blocked ([isBlocked]) is named as such, any other reason says the plugin
     * could not be connected.
     * zh-CN: 列表上的一行: 被系统拦截的连接 ([isBlocked]) 如实说明, 其他原因说明无法连接.
     */
    @StringRes
    fun lineText(authorizedState: PluginAuthorizedState?): Int =
        if (isBlocked(authorizedState)) R.string.text_plugin_suspended_connection_blocked else R.string.text_plugin_suspended_unreachable

    companion object {

        /**
         * Longer messages are cut: the row shows one line of the reason and the details dialog the message, which a stack
         * of causes may make very long. zh-CN: 更长的消息会被截断: 列表只显示一行原因, 详情对话框显示消息, 而多层原因可能使消息很长.
         */
        const val MAX_MESSAGE_LENGTH = 2000

        /** The first-line flag of a refused binding. zh-CN: 被拒绝的绑定在第一行的标记. */
        private const val REFUSED = "refused"

        /** A suspension stored without a reason. zh-CN: 存储时没有原因的挂起. */
        @JvmField
        val UNKNOWN = PluginSuspensionReason(null, null)

        /** The reason of a suspension caused by [error]. zh-CN: 由 [error] 引起的挂起的原因. */
        fun of(error: PluginError?): PluginSuspensionReason? = error?.let {
            PluginSuspensionReason(it.code, it.message?.takeIf { message -> message.isNotBlank() }?.take(MAX_MESSAGE_LENGTH), it.bindRefused)
        }

        /**
         * Reads [encode]d text; an unknown code name (a later host wrote it) keeps the message, unknown flags after the
         * code name are ignored. Null for no text.
         * zh-CN: 读取 [encode] 写出的文本; 未知的错误码名称 (由更新的宿主写入) 仍保留消息, 错误码名称之后未知的标记被忽略. 没有文本时为 null.
         */
        fun decode(text: String?): PluginSuspensionReason? {
            if (text.isNullOrEmpty()) return null
            val newline = text.indexOf('\n')
            val firstLine = (if (newline < 0) text else text.substring(0, newline)).split(' ')
            val message = if (newline < 0) null else text.substring(newline + 1).takeIf { it.isNotBlank() }
            val code = PluginErrorCode.values().firstOrNull { it.name == firstLine.first() }
            return PluginSuspensionReason(code, message, bindRefused = REFUSED in firstLine.drop(1))
        }
    }
}
