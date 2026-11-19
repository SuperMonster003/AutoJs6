package org.autojs.autojs.ui.companion.apply

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import org.autojs.autojs.core.accessibility.control.RestrictedSettings
import org.autojs.autojs.core.companion.CompanionApplyResult

/**
 * Plugins installed by an apply whose accessibility switch the system most likely holds behind "restricted settings"
 * (Android 13+, docs/companion/ROADMAP.md Q23 B, T40), for the permissions part of the result page. AutoJs6 cannot read
 * the restriction of another app ([RestrictedSettings]), so a plugin counts when it was installed or updated now, has
 * an accessibility service that is not enabled, and its install source is a local or downloaded file: every such install
 * restricts the switch again (seen with the HyperOS installer and 3-Setup Installer through Shizuku, while the ColorOS
 * installer records no source and does not restrict).
 *
 * zh-CN: 本次应用装上的插件中, 无障碍开关很可能被系统 "受限设置" 拦住的 (Android 13 起, ROADMAP Q23 B, T40), 供结果页的权限部分使用.
 * AutoJs6 读不到其他应用的受限状态 ([RestrictedSettings]), 因此按以下条件判断: 本次装上或更新, 有未启用的无障碍服务, 且安装来源为本地文件或下载文件
 * (每次这样安装都会重新受限; HyperOS 系统安装器与经 Shizuku 的 3-Setup Installer 实测如此, ColorOS 系统安装器不记来源, 也不受限).
 */
internal object CompanionRestrictedA11y {

    /** A plugin named on the result page, with its package for "Open app info". zh-CN: 结果页列出的插件, 带包名供 "去应用信息" 使用. */
    data class Plugin(val packageName: String, val title: String)

    fun isLikelyRestricted(sdkInt: Int, hasService: Boolean, serviceEnabled: Boolean, packageSource: Int?): Boolean =
        hasService && !serviceEnabled && RestrictedSettings.assess(sdkInt, packageSource) == RestrictedSettings.Verdict.LIKELY

    /**
     * Reads the package manager and the secure settings: call it off the main thread. Empty when nothing can be read.
     * zh-CN: 读取包管理器与安全设置, 须在主线程之外调用. 读取失败时为空.
     */
    fun find(context: Context, result: CompanionApplyResult): List<Plugin> {
        if (Build.VERSION.SDK_INT < RestrictedSettings.MIN_SDK) return emptyList()
        return runCatching { findOnApi33(context, result) }.getOrDefault(emptyList())
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun findOnApi33(context: Context, result: CompanionApplyResult): List<Plugin> {
        val pm = context.packageManager
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':').mapNotNull { ComponentName.unflattenFromString(it.trim())?.packageName }.toSet()
        return result.installedNow.distinctBy { it.step.packageName }.mapNotNull { p ->
            val pkg = p.step.packageName
            @Suppress("DEPRECATION")
            val hasService = runCatching { pm.queryIntentServices(Intent(AccessibilityService.SERVICE_INTERFACE).setPackage(pkg), 0).isNotEmpty() }.getOrDefault(false)
            val source = runCatching { pm.getInstallSourceInfo(pkg).packageSource }.getOrNull()
            Plugin(pkg, p.step.title).takeIf { isLikelyRestricted(Build.VERSION.SDK_INT, hasService, pkg in enabled, source) }
        }
    }
}
