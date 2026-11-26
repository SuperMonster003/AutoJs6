package org.autojs.autojs.core.plugin.center

import android.content.Context
import org.autojs.autojs6.R

/**
 * The hint for an official plugin that Android would not let AutoJs6 bind (docs/issues/ROADMAP.md P25, D24 / D29).
 *
 * A system that blocks one app from starting another (association start and background restrictions, as vivo, ColorOS
 * and Flyme do; an Intent Firewall rule on an emulator does the same) either makes `bindService` throw a
 * SecurityException or makes it return false ([PluginError.bindRefused]: Flyme, and ColorOS for a plugin that is not
 * running), the latter still after the rebind of [org.autojs.autojs.core.plugin.PluginAutoWake] for a plugin that can be
 * woken. For a SecurityException the host adds a generic text that asks the plugin to declare the plugin permission,
 * which is wrong for an official plugin: it has the host's certificate, so the signature permission is always granted.
 * For an official plugin both cases therefore count as blocked by the system (D29, as the drawer's MCP Server hint
 * counts them): the error shows the system's own message (for a refusal, the host's `bindService failed` line) and a
 * localized hint that says what to allow, and the dialogs open the plugin's background settings (D30). A plugin of
 * another signer keeps the generic text and its refusal stays a plain binding failure, since a missing permission or a
 * plugin fault is possible there. "Official" is the signer check of [PluginDefaultEnabledPolicy] ([PluginAuthorizedState.OFFICIAL]).
 *
 * zh-CN: 系统拦截一个应用启动另一个应用 (关联启动与后台限制, 如 vivo, ColorOS, Flyme; 模拟器上的 Intent Firewall 规则同理) 时, `bindService` 要么抛出
 * SecurityException, 要么返回 false ([PluginError.bindRefused]: Flyme, 以及 ColorOS 对未运行的插件), 后者对可唤醒的插件是在
 * [org.autojs.autojs.core.plugin.PluginAutoWake] 唤醒重绑之后仍被拒绝. 对 SecurityException, 宿主包上一段要求插件声明插件权限的通用文案, 这对官方插件是误导:
 * 官方插件与宿主同证书, 签名级权限总是已授予. 因此对官方插件, 两种情况都算被系统拦截 (D29, 与抽屉的 MCP Server 提示一致): 错误显示系统自己的消息
 * (被拒绝时为宿主的 `bindService failed` 一行) 与说明需要允许什么的本地化提示, 对话框打开插件的后台设置 (D30). 其他签名者的插件保留通用文案, 被拒绝仍按普通的绑定失败处理,
 * 因为它们确实可能缺少权限或插件本身有问题. "官方" 沿用 [PluginDefaultEnabledPolicy] 的签名判断 ([PluginAuthorizedState.OFFICIAL]).
 */
object PluginBindBlockedHint {

    private const val MAX_CAUSE_DEPTH = 8

    /** The start of the generic text AidlPluginHost adds to the exception. zh-CN: AidlPluginHost 附加到异常上的通用文案的开头. */
    private const val GENERIC_PERMISSION_ADVICE = "Please make sure the plugin declares"

    /**
     * Whether [error] of a plugin whose signer resolved as [authorizedState] gets the localized hint.
     * zh-CN: 签名解析为 [authorizedState] 的插件的 [error] 是否使用本地化提示.
     */
    fun applies(authorizedState: PluginAuthorizedState?, error: PluginError?): Boolean =
        applies(authorizedState, error?.code, error?.bindRefused == true)

    /**
     * Whether an error with [code] (and [bindRefused], a binding the system refused) of a plugin whose signer resolved as
     * [authorizedState] gets the localized hint. A refusal counts whatever the code: Plugin Center turns a refused
     * binding it recommends activating into [PluginErrorCode.ROM_FIRST_RUN_RESTRICTED_SUSPECTED].
     * zh-CN: 签名解析为 [authorizedState] 的插件的错误码为 [code] (以及 [bindRefused], 系统拒绝了绑定) 的错误是否使用本地化提示.
     * 被拒绝时不论错误码: 插件中心会把建议激活的被拒绑定改记为 [PluginErrorCode.ROM_FIRST_RUN_RESTRICTED_SUSPECTED].
     */
    fun applies(authorizedState: PluginAuthorizedState?, code: PluginErrorCode?, bindRefused: Boolean = false): Boolean =
        authorizedState == PluginAuthorizedState.OFFICIAL && (code == PluginErrorCode.BIND_SECURITY_EXCEPTION || bindRefused)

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
     * [authorizedState]: for an official plugin blocked by the system, the system's message and the text of [hint], which
     * is told whether the binding was refused (D29: the enable failure dialog then suggests activating first); anything
     * else unchanged. A refusal keeps its message, the host's `bindService failed` line.
     * zh-CN: 由 [raw] 映射出的 [error] ([PluginErrorMapper.fromThrowable]) 对签名解析为 [authorizedState] 的插件的显示形式:
     * 被系统拦截的官方插件使用系统的消息与 [hint] 的文本 ([hint] 得知绑定是否被拒绝, D29: 此时启用失败对话框建议先激活); 其他情况保持不变.
     * 被拒绝时保留原消息, 即宿主的 `bindService failed` 一行.
     */
    fun localize(error: PluginError, raw: Throwable?, authorizedState: PluginAuthorizedState?, hint: (refused: Boolean) -> String): PluginError {
        if (!applies(authorizedState, error)) return error
        val refused = error.code != PluginErrorCode.BIND_SECURITY_EXCEPTION
        val message = if (refused) error.message else raw?.let(::systemMessage) ?: error.message
        return error.copy(message = message, recoverHint = hint(refused))
    }

    /**
     * The localized hint for the plugin [title]: what to allow in the system settings, with the Flyme path (D30); with
     * [activateFirst], led by the suggestion to activate the plugin first (D29: a refused binding of a plugin that can be
     * activated, before an activation was tried).
     * zh-CN: 插件 [title] 的本地化提示: 需要在系统设置中允许什么, 含 Flyme 的路径 (D30); [activateFirst] 时前面加上先激活插件的建议
     * (D29: 可激活的插件绑定被拒绝, 且尚未尝试激活).
     */
    fun hintText(context: Context, title: String, activateFirst: Boolean = false): String {
        val hint = context.getString(R.string.hint_plugin_bind_blocked_by_system, title)
        return if (activateFirst) context.getString(R.string.hint_plugin_bind_refused_activate_first, hint) else hint
    }
}
