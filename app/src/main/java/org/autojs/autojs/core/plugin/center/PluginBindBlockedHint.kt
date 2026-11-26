package org.autojs.autojs.core.plugin.center

/**
 * The hint for an official plugin that Android would not let AutoJs6 bind (docs/issues/ROADMAP.md P25, D24).
 *
 * `bindService` throws a SecurityException when a system blocks one app from starting another (association start and
 * background restrictions, as vivo, ColorOS and Flyme do; an Intent Firewall rule on an emulator does the same). The
 * host wraps it with a generic text that asks the plugin to declare the plugin permission, which is wrong for an
 * official plugin: it has the host's certificate, so the signature permission is always granted. For an official plugin
 * the error therefore shows the system's own message and a localized hint that says what to allow, and the dialog opens
 * the plugin's app info page. A plugin of another signer keeps the generic text, since a missing permission is possible
 * there. "Official" is the signer check of [PluginDefaultEnabledPolicy] ([PluginAuthorizedState.OFFICIAL]).
 *
 * 系统拦截一个应用启动另一个应用 (关联启动与后台限制, 如 vivo, ColorOS, Flyme; 模拟器上的 Intent Firewall 规则同理) 时, `bindService` 抛出 SecurityException.
 * 宿主为它包上一段要求插件声明插件权限的通用文案, 这对官方插件是误导: 官方插件与宿主同证书, 签名级权限总是已授予. 因此对官方插件,
 * 错误显示系统自己的消息与说明需要允许什么的本地化提示, 对话框可打开插件的应用信息页. 其他签名者的插件保留通用文案, 因为它们确实可能缺少权限.
 * "官方" 沿用 [PluginDefaultEnabledPolicy] 的签名判断 ([PluginAuthorizedState.OFFICIAL]).
 */
object PluginBindBlockedHint {

    private const val MAX_CAUSE_DEPTH = 8

    /** The start of the generic text AidlPluginHost adds to the exception. zh-CN: AidlPluginHost 附加到异常上的通用文案的开头. */
    private const val GENERIC_PERMISSION_ADVICE = "Please make sure the plugin declares"

    /**
     * Whether [error] of a plugin whose signer resolved as [authorizedState] gets the localized hint.
     * zh-CN: 签名解析为 [authorizedState] 的插件的 [error] 是否使用本地化提示.
     */
    fun applies(authorizedState: PluginAuthorizedState?, error: PluginError?): Boolean = applies(authorizedState, error?.code)

    /**
     * Whether an error with [code] of a plugin whose signer resolved as [authorizedState] gets the localized hint.
     * zh-CN: 签名解析为 [authorizedState] 的插件的错误码为 [code] 的错误是否使用本地化提示.
     */
    fun applies(authorizedState: PluginAuthorizedState?, code: PluginErrorCode?): Boolean =
        authorizedState == PluginAuthorizedState.OFFICIAL && code == PluginErrorCode.BIND_SECURITY_EXCEPTION

    /**
     * The SecurityException the system threw, found in the cause chain of [error] as [PluginErrorMapper] does.
     * zh-CN: 系统抛出的 SecurityException, 与 [PluginErrorMapper] 一样在 [error] 的原因链中查找.
     */
    fun systemCause(error: Throwable?): SecurityException? =
        generateSequence(error) { it.cause }.take(MAX_CAUSE_DEPTH).filterIsInstance<SecurityException>().firstOrNull()

    /**
     * The message shown for [raw]: the system's SecurityException when there is one, else the message of [raw] without
     * the host's generic permission advice (an error that only carries the text, such as one passed on as a string).
     * zh-CN: 为 [raw] 显示的消息: 有系统的 SecurityException 时显示它, 否则为去掉宿主通用权限建议的 [raw] 的消息 (只带文本的错误, 例如以字符串转交的错误).
     */
    fun systemMessage(raw: Throwable): String {
        val cause = systemCause(raw) ?: return raw.message?.substringBefore(GENERIC_PERMISSION_ADVICE)?.trim() ?: raw.toString()
        return cause.message?.takeIf { it.isNotBlank() }?.let { "${cause.javaClass.name}: $it" } ?: cause.toString()
    }

    /**
     * [error] mapped from [raw] ([PluginErrorMapper.fromThrowable]) as shown for a plugin whose signer resolved as
     * [authorizedState]: for an official plugin blocked by the system, the system's message and [hint]; anything else unchanged.
     * zh-CN: 由 [raw] 映射出的 [error] ([PluginErrorMapper.fromThrowable]) 对签名解析为 [authorizedState] 的插件的显示形式:
     * 被系统拦截的官方插件使用系统的消息与 [hint]; 其他情况保持不变.
     */
    fun localize(error: PluginError, raw: Throwable?, authorizedState: PluginAuthorizedState?, hint: () -> String): PluginError {
        if (!applies(authorizedState, error)) return error
        return error.copy(message = raw?.let(::systemMessage) ?: error.message, recoverHint = hint())
    }
}
