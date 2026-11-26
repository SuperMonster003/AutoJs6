package org.autojs.autojs.core.plugin.center

import android.content.Context
import org.autojs.autojs6.R

/**
 * The localized hint for the plugin [title]: what to allow in the system settings, with the Flyme path (D30); with
 * [activateFirst], led by the suggestion to activate the plugin first (D29: a refused binding of a plugin that can be
 * activated, before an activation was tried).
 * zh-CN: 插件 [title] 的本地化提示: 需要在系统设置中允许什么, 含 Flyme 的路径 (D30); [activateFirst] 时前面加上先激活插件的建议
 * (D29: 可激活的插件绑定被拒绝, 且尚未尝试激活).
 */
fun PluginBindBlockedHint.hintText(context: Context, title: String, activateFirst: Boolean = false): String {
    val hint = context.getString(R.string.hint_plugin_bind_blocked_by_system, title)
    return if (activateFirst) context.getString(R.string.hint_plugin_bind_refused_activate_first, hint) else hint
}
