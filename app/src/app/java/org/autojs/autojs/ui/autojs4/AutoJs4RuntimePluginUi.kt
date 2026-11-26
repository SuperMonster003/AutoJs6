package org.autojs.autojs.ui.autojs4

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.plugin.center.PluginCenterActivity
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.script.AutoJs4ScriptSource
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs6.R
import org.autojs.plugin.autojs4.runtime.api.AutoJs4PluginActions
import org.autojs.plugin.autojs4.runtime.api.AutoJs4RuntimeContract
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Foreground admission UI for the AutoJs4 Runtime plugin ("Run with AutoJs4" menu entry).
 * Availability is derived from the installed package only, so it is cheap enough to decide
 * which menu item to show; the engine performs the full contract validation when it binds.
 *
 * zh-CN: AutoJs4 Runtime 插件的前台准入界面 ("使用 AutoJs4 运行" 菜单项). 可用性只根据已安装包判断,
 * 开销足以用于决定显示哪个菜单项; 完整的契约校验在引擎绑定时进行.
 */
object AutoJs4RuntimePluginUi {

    const val DISPLAY_NAME = "AutoJs4 Runtime"
    const val OFFICIAL_PACKAGE = "io.github.supermonster003.autojs6.plugin.autojs4.runtime"

    enum class Availability {
        READY,
        MISSING,
        DISABLED,
        UNAUTHORIZED,
        INCOMPATIBLE,
    }

    private val dialogShowing = AtomicBoolean(false)

    @JvmStatic
    fun inspect(context: Context): Availability {
        val appContext = context.applicationContext
        val services = appContext.packageManager.queryIntentServices(
            Intent(AutoJs4PluginActions.RUNTIME).addCategory(AutoJs4PluginActions.CATEGORY),
            PackageManager.GET_META_DATA,
        )
        val service = services.firstOrNull()?.serviceInfo ?: return Availability.MISSING
        val androidEnabled = service.enabled && service.applicationInfo.enabled
        val logicallyEnabled = PluginEnableStore.isEnabled(appContext, service.packageName)
        if (!androidEnabled || !logicallyEnabled) return Availability.DISABLED
        // A package the Plugin Center has not authorized (an untrusted signer) is invisible to the engine's
        // discovery, which would otherwise report it as missing although it is installed (roadmap P4.4).
        // zh-CN: 插件中心未授权 (签名不受信任) 的包对引擎发现不可见, 否则会被报告为 "未安装" (roadmap P4.4).
        if (!PluginTrustManager.isAuthorized(appContext, service.packageName)) return Availability.UNAUTHORIZED
        val contractEligible = service.exported && service.permission == AutoJs4RuntimeContract.PLUGIN_PERMISSION
        return if (contractEligible) Availability.READY else Availability.INCOMPATIBLE
    }

    @JvmStatic
    fun isInstalled(context: Context): Boolean = inspect(context) != Availability.MISSING

    /**
     * The package of the installed plugin (enabled or not), or null while it is missing; the file menu names its
     * first-level menu "AutoJs4" after it (docs/explorer/ROADMAP.md D21 / T24).
     * zh-CN: 已安装插件的包名 (无论是否启用), 未安装时为 null; 文件菜单据此建立一级菜单 "AutoJs4" (docs/explorer/ROADMAP.md D21 / T24).
     */
    @JvmStatic
    fun installedPackage(context: Context): String? = context.applicationContext.packageManager.queryIntentServices(
        Intent(AutoJs4PluginActions.RUNTIME).addCategory(AutoJs4PluginActions.CATEGORY),
        PackageManager.GET_META_DATA,
    ).firstOrNull()?.serviceInfo?.packageName

    /** Returns true when the plugin can be used; otherwise shows the guidance dialog and returns false. */
    @JvmStatic
    fun ensureAvailableForInteractiveLaunch(context: Context): Boolean {
        val availability = inspect(context)
        if (availability == Availability.READY) return true
        showUnavailableDialog(context, availability)
        return false
    }

    /**
     * Explicit "Run with AutoJs4" entry: the file or project folder is executed by the AutoJs4
     * Runtime plugin through the `autojs4` engine. Never used by the default run paths.
     * Moved here from `Scripts` with the engine (docs/inrt-slim/ROADMAP.md P6.23): every caller is in the app flavor.
     *
     * zh-CN: 显式的 "使用 AutoJs4 运行" 入口: 文件或项目文件夹经 `autojs4` 引擎由 AutoJs4 Runtime 插件
     * 执行, 默认运行路径不会使用它. 随引擎从 `Scripts` 移到这里 (docs/inrt-slim/ROADMAP.md P6.23): 调用方都在 app 风味中.
     */
    @JvmStatic
    fun runWithAutoJs4(context: Context, target: File): ScriptExecution? {
        if (!ensureAvailableForInteractiveLaunch(context)) {
            return null
        }
        return try {
            val source = if (target.isDirectory) {
                AutoJs4ScriptSource.forProject(target)
                    ?: throw IllegalArgumentException(context.getString(R.string.error_autojs4_project_main_missing))
            } else {
                AutoJs4ScriptSource.forFile(target)
            }
            val config = ExecutionConfig(workingDirectory = source.workingDirectory)
            AutoJs.instance.scriptEngineService.execute(source, config)
        } catch (e: Exception) {
            e.printStackTrace()
            ViewUtils.showToast(context, e.message, true)
            null
        }
    }

    @JvmStatic
    fun openPluginCenter(context: Context) {
        PluginCenterActivity.launch(
            context = context,
            sourceScope = PluginIndexSource.OFFICIAL,
            initialQuery = OFFICIAL_PACKAGE,
        )
    }

    private fun showUnavailableDialog(context: Context, availability: Availability) {
        if (!dialogShowing.compareAndSet(false, true)) return
        val content = when (availability) {
            Availability.MISSING -> context.getString(R.string.error_plugin_not_found_in_installed_apps, DISPLAY_NAME)
            Availability.DISABLED -> context.getString(R.string.error_plugin_is_not_enabled_in_plugin_center, DISPLAY_NAME)
            Availability.UNAUTHORIZED -> context.getString(R.string.error_plugin_is_not_authorized_in_plugin_center, DISPLAY_NAME)
            Availability.INCOMPATIBLE -> context.getString(R.string.hint_plugin_upgrade_required_due_to_protocol_mismatch)
            Availability.READY -> {
                dialogShowing.set(false)
                return
            }
        }
        try {
            MaterialDialog.Builder(context)
                .title(R.string.text_plugin_center)
                .content(content)
                .negativeText(R.string.dialog_button_cancel)
                .negativeColorRes(R.color.dialog_button_default)
                .positiveText(R.string.text_plugin_center)
                .positiveColorRes(R.color.dialog_button_attraction)
                .widgetThemeColor()
                .onPositive { _, _ -> openPluginCenter(context) }
                .dismissListener { dialogShowing.set(false) }
                .show()
        } catch (error: RuntimeException) {
            dialogShowing.set(false)
            throw error
        }
    }
}
