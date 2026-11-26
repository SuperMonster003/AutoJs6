package org.autojs.autojs.core.plugin.center

import android.content.Context
import org.autojs.autojs.core.pref.keys.NamedStores
import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.autojs.autojs.core.pref.store.SettingsStores
import org.autojs.autojs.core.pref.store.set
import org.autojs.autojs6.R

/**
 * Enable and suspension state per plugin in the named store `plugin_center_enable_state`, the key families
 * [PluginCenterKeys.PLUGIN_ENABLED] and [PluginCenterKeys.PLUGIN_SUSPENDED] of the category `plugin_enable_state`
 * (docs/settings/ROADMAP.md P3.1, names unchanged), and the reason of a suspension in
 * [PluginCenterKeys.PLUGIN_SUSPENDED_REASON] (docs/issues/ROADMAP.md P25, D25); the store is opened by the settings
 * layer with the application context, as before.
 */
object PluginEnableStore {

    fun isEnabled(context: Context, packageName: String, defaultEnabled: Boolean = true): Boolean {
        val enabled = key(packageName).storedOrNull() ?: defaultEnabled
        if (enabled && !PluginLocalNetworkPermission.isGranted(context, packageName)) {
            setEnabled(context, packageName, false)
            return false
        }
        return enabled
    }

    /** The user's switch or a policy decision; it also clears a suspension. zh-CN: 用户开关或策略决定; 同时清除挂起. */
    fun setEnabled(context: Context, packageName: String, enabled: Boolean) {
        val key = key(packageName)
        val allowed = enabled && PluginLocalNetworkPermission.isGranted(context, packageName)
        val wasSuspended = suspendedKey(packageName).get()
        if (key.isStored() && key.get() == allowed && !wasSuspended) return
        write(packageName, PluginEnableSuspension.onDecision(allowed))
        PluginStateChangeRegistry.notifyChanged(packageName)
    }

    /**
     * Switches an enabled plugin off because it cannot be reached right now, remembering that the
     * user did not ask for it (see [PluginEnableSuspension]); a plugin that is already off is left alone.
     * [reason] is stored with the suspension for Plugin Center to show until the plugin is switched on again
     * ([suspensionReason], docs/issues/ROADMAP.md P25, D25).
     * zh-CN: 因插件当前无法连接而关闭已启用的插件, 并记住这不是用户的要求 (参见 [PluginEnableSuspension]); 已关闭的插件保持不变.
     * [reason] 与挂起一同存储, 供插件中心在插件重新打开之前显示 ([suspensionReason], docs/issues/ROADMAP.md P25, D25).
     */
    fun suspend(context: Context, packageName: String, defaultEnabled: Boolean, reason: PluginSuspensionReason? = null) {
        val current = PluginEnableSuspension.State(isEnabled(context, packageName, defaultEnabled), isSuspended(context, packageName))
        val next = PluginEnableSuspension.onUnreachable(current)
        if (next == current) return
        write(packageName, next, reason)
        PluginStateChangeRegistry.notifyChanged(packageName)
    }

    /**
     * Why Plugin Center suspended [packageName], while it is suspended: the stored reason, or
     * [PluginSuspensionReason.UNKNOWN] for a suspension stored without one. Null for a plugin that is not suspended,
     * which includes a plugin the user switched off (docs/issues/ROADMAP.md P25, D25).
     * zh-CN: [packageName] 处于挂起状态时插件中心挂起它的原因: 存储的原因, 没有存储原因的挂起为 [PluginSuspensionReason.UNKNOWN].
     * 未挂起的插件 (包括用户自己关闭的插件) 为 null (docs/issues/ROADMAP.md P25, D25).
     */
    fun suspensionReason(context: Context, packageName: String): PluginSuspensionReason? {
        val state = state(context, packageName) ?: return null
        if (state.enabled || !state.suspended) return null
        return PluginSuspensionReason.decode(reasonKey(packageName).storedOrNull()) ?: PluginSuspensionReason.UNKNOWN
    }

    /**
     * Switches a suspended plugin back on after a discovery reached it; true when it is enabled again.
     * The caller has already checked authorization and the host version.
     * zh-CN: 发现重新连上插件后恢复被挂起的插件; 重新启用时返回 true. 调用方已检查授权与宿主版本.
     */
    fun restoreIfSuspended(context: Context, packageName: String): Boolean {
        val current = PluginEnableSuspension.State(key(packageName).storedOrNull() ?: false, isSuspended(context, packageName))
        val next = PluginEnableSuspension.onReachable(current, usable = PluginLocalNetworkPermission.isGranted(context, packageName))
        if (next == current) return false
        write(packageName, next)
        PluginStateChangeRegistry.notifyChanged(packageName)
        return next.enabled
    }

    @Suppress("UNUSED_PARAMETER")
    fun isSuspended(context: Context, packageName: String): Boolean = suspendedKey(packageName).get()

    /** The stored switch of [packageName], null without a record. zh-CN: [packageName] 存储的开关, 无记录时为 null. */
    @Suppress("UNUSED_PARAMETER")
    internal fun state(context: Context, packageName: String): PluginEnableSuspension.State? =
        key(packageName).storedOrNull()?.let { PluginEnableSuspension.State(enabled = it, suspended = suspendedKey(packageName).get()) }

    /**
     * Forgets the off an earlier installation left behind when Plugin Center observes a fresh installation that
     * [eligible] allows (see [PluginEnableSuspension.onFreshInstall]); true when a record was removed.
     * zh-CN: 插件中心观察到 [eligible] 允许的全新安装时, 忘掉早先安装留下的关闭 (参见 [PluginEnableSuspension.onFreshInstall]); 删除了记录时返回 true.
     */
    fun onFreshInstall(context: Context, packageName: String, eligible: Boolean): Boolean {
        val current = state(context, packageName) ?: return false
        if (PluginEnableSuspension.onFreshInstall(current, eligible) != null) return false
        // Written at once: the point is that a host stopped right after the installation already has the default.
        // zh-CN: 立即写入: 目的正是让安装后随即被结束的宿主已经得到默认值.
        SettingsStores[NamedStores.PLUGIN_CENTER_ENABLE_STATE].edit(commit = true) {
            remove(key(packageName).name)
            remove(suspendedKey(packageName).name)
            remove(reasonKey(packageName).name)
        }
        PluginStateChangeRegistry.notifyChanged(packageName)
        return true
    }

    /**
     * The message of a script call that found [packageName] switched off: a suspension (Plugin Center could not reach
     * the plugin) says so and how to get it back, the user's own off says the plugin "is switched off in Plugin Center"
     * (docs/feedback-680/ROADMAP.md P9.2, P9.4).
     * zh-CN: 脚本调用发现 [packageName] 已关闭时的消息: 挂起 (插件中心当时连不上插件) 时说明原因与恢复办法, 用户自己的关闭报 "已在插件中心关闭"
     * (docs/feedback-680/ROADMAP.md P9.2, P9.4).
     */
    fun notEnabledMessage(context: Context, packageName: String): String = context.getString(notEnabledMessageId(context, packageName), packageName)

    /** The string resource of [notEnabledMessage]. zh-CN: [notEnabledMessage] 使用的字符串资源. */
    internal fun notEnabledMessageId(context: Context, packageName: String): Int =
        if (isSuspended(context, packageName)) R.string.error_plugin_is_suspended_in_plugin_center else R.string.error_plugin_is_switched_off_in_plugin_center

    /**
     * One write of both keys, as the single SharedPreferences edit before. Written at once (commit): an asynchronous
     * apply() is lost when the host process ends within about 100 ms (a vendor system stopping the host in the background),
     * which left a plugin switched on in Plugin Center off, or suspended, after the restart (docs/feedback-680/ROADMAP.md P9.1 W5).
     * The reason of a suspension goes in the same edit and leaves with the suspension (docs/issues/ROADMAP.md P25, D25).
     * zh-CN: 一次写入两个键, 与之前的单次 SharedPreferences 编辑相同. 立即写入 (commit): 异步的 apply() 在宿主进程约 100 ms 内结束时会丢失
     * (厂商系统在后台结束宿主), 使在插件中心打开的插件在重启后仍为关闭或挂起 (docs/feedback-680/ROADMAP.md P9.1 W5).
     * 挂起的原因在同一次编辑中写入, 随挂起一同清除 (docs/issues/ROADMAP.md P25, D25).
     */
    private fun write(packageName: String, state: PluginEnableSuspension.State, reason: PluginSuspensionReason? = null) = SettingsStores[NamedStores.PLUGIN_CENTER_ENABLE_STATE].edit(commit = true) {
        this[key(packageName)] = state.enabled
        if (state.suspended) this[suspendedKey(packageName)] = true else remove(suspendedKey(packageName).name)
        if (state.suspended && reason != null) this[reasonKey(packageName)] = reason.encode() else remove(reasonKey(packageName).name)
    }

    /** `key_$_enabled_plugin_$_<package name>`. */
    private fun key(packageName: String) = PluginCenterKeys.PLUGIN_ENABLED.key(packageName)

    /** `key_$_suspended_plugin_$_<package name>`. */
    private fun suspendedKey(packageName: String) = PluginCenterKeys.PLUGIN_SUSPENDED.key(packageName)

    /** `key_$_suspended_plugin_reason_$_<package name>`. */
    private fun reasonKey(packageName: String) = PluginCenterKeys.PLUGIN_SUSPENDED_REASON.key(packageName)

}
