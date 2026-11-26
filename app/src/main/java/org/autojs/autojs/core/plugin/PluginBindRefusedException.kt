package org.autojs.autojs.core.plugin

/**
 * `bindService` returned false for a plugin service: the system refused the binding. Some systems (ColorOS) refuse to
 * bind a plugin whose process is not running, so [PluginAutoWake] wakes the plugin and binds again. The message keeps
 * the "bindService failed" wording that [org.autojs.autojs.core.plugin.center.PluginErrorMapper] maps to BIND_FAILED.
 * zh-CN: 插件服务的 `bindService` 返回 false, 即系统拒绝了绑定. 部分系统 (ColorOS) 拒绝绑定进程未在运行的插件, 因此
 * [PluginAutoWake] 会唤醒插件并重新绑定. 消息保留 "bindService failed" 的措辞, 由 PluginErrorMapper 映射为 BIND_FAILED.
 */
class PluginBindRefusedException(val packageName: String, message: String) : IllegalStateException(message)

/**
 * `bindService` threw a [SecurityException] for a plugin service: an IntentFirewall rule, a system that blocks one app
 * from starting another, or a plugin that does not declare the permission its service requires. For an official plugin
 * [PluginAutoWake] wakes it and binds once more (docs/issues/ROADMAP.md D26); a third-party plugin fails at once. The
 * message keeps the "bindService SecurityException" wording and the cause, which
 * [org.autojs.autojs.core.plugin.center.PluginErrorMapper] maps to BIND_SECURITY_EXCEPTION.
 * zh-CN: 插件服务的 `bindService` 抛出 [SecurityException]: IntentFirewall 规则, 拦截一个应用启动另一个应用的系统, 或插件没有声明其服务
 * 所需的权限. 官方插件由 [PluginAutoWake] 唤醒后再绑定一次 (docs/issues/ROADMAP.md D26); 第三方插件立即失败. 消息保留
 * "bindService SecurityException" 的措辞与原因, 由 PluginErrorMapper 映射为 BIND_SECURITY_EXCEPTION.
 */
class PluginBindDeniedException(val packageName: String, message: String, cause: SecurityException) : IllegalStateException(message, cause)

/**
 * Whether this error, or one of its causes, is a refused plugin binding.
 * zh-CN: 该错误或其原因链中是否有被拒绝的插件绑定.
 */
fun Throwable.isPluginBindRefused(): Boolean = generateSequence(this) { it.cause }.take(8).any { it is PluginBindRefusedException }

/**
 * Whether this error, or one of its causes, is a plugin binding that threw a [SecurityException].
 * zh-CN: 该错误或其原因链中是否有抛出 [SecurityException] 的插件绑定.
 */
fun Throwable.isPluginBindDenied(): Boolean = generateSequence(this) { it.cause }.take(8).any { it is PluginBindDeniedException }
