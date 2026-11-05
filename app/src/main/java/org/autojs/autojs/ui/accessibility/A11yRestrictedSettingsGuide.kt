package org.autojs.autojs.ui.accessibility

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.appcompat.app.AppCompatActivity
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.accessibility.AccessibilityTool
import org.autojs.autojs.core.accessibility.control.RestrictedSettings
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.permission.ShizukuPermission
import org.autojs.autojs.permission.WriteSecureSettingsPermission
import org.autojs.autojs.runtime.api.WrappedShizuku
import org.autojs.autojs.ui.doc.DocumentationActivity
import org.autojs.autojs.ui.main.drawer.IPermissionItem.Companion.ACTION
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.DocsUtils
import org.autojs.autojs.util.IntentUtils
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R

/**
 * Guide for an accessibility switch held behind "restricted settings" (docs/feedback-680/ROADMAP.md P8.2). Opening the
 * accessibility settings while the service is not enabled arms the guide ([arm]); when an activity of this app resumes
 * afterwards and the service is still not enabled, the guide dialog is shown if a restriction is possible
 * ([RestrictedSettings.assess]), at most once per restriction period ([MiscStateKeys.A11Y_RESTRICTED_SETTINGS_GUIDE_PERIOD]).
 * A normal app cannot read the restriction itself, so this is a weak judgment by design (p8-reproduce.md).
 *
 * zh-CN: 无障碍开关被 "受限设置" 拦住时的引导 (docs/feedback-680/ROADMAP.md P8.2). 在服务未启用时打开无障碍设置会布置引导 ([arm]);
 * 之后本应用的某个页面恢复到前台且服务仍未启用时, 若可能受限 ([RestrictedSettings.assess]) 则显示引导对话框,
 * 每个受限期最多一次 ([MiscStateKeys.A11Y_RESTRICTED_SETTINGS_GUIDE_PERIOD]). 普通应用读不到受限状态本身, 因此这是有意的弱判断 (p8-reproduce.md).
 */
object A11yRestrictedSettingsGuide {

    // A resume sooner than this after arming did not come back from the settings page.
    // zh-CN: 布置后这么短时间内的恢复不是从设置页返回的.
    private const val MIN_AWAY_MILLIS = 1_000L

    private const val ARMED_TTL_MILLIS = 10 * 60_000L

    // Leaves time for the switch the user may have just turned on to reach the secure setting.
    // zh-CN: 给用户刚打开的开关写入安全设置留出时间.
    private const val SHOW_DELAY_MILLIS = 600L

    private const val DOCS_URL_SUFFIX = "automator.html#automator_restricted_settings"

    @Volatile
    private var armedAt = 0L

    /**
     * Called whenever the accessibility settings page is opened for the user; [serviceEnabled] is whether the service was
     * already enabled (then the user went there to disable it, and the guide stays disarmed). Any thread.
     * zh-CN: 每次为用户打开无障碍设置页时调用; [serviceEnabled] 为服务当时是否已启用 (此时用户是去关闭服务的, 不布置引导). 可在任意线程调用.
     */
    @JvmStatic
    fun arm(serviceEnabled: Boolean) {
        armedAt = if (serviceEnabled || Build.VERSION.SDK_INT < RestrictedSettings.MIN_SDK) 0L else SystemClock.elapsedRealtime()
    }

    /** Called from the app-wide activity lifecycle callbacks on the main thread. zh-CN: 由应用级的页面生命周期回调在主线程调用. */
    @JvmStatic
    fun onActivityResumed(activity: Activity) {
        val at = armedAt
        if (at == 0L) return
        val away = SystemClock.elapsedRealtime() - at
        if (away < MIN_AWAY_MILLIS) return
        armedAt = 0L
        if (away > ARMED_TTL_MILLIS || activity !is AppCompatActivity) return
        activity.window?.decorView?.postDelayed({ showIfNeeded(activity) }, SHOW_DELAY_MILLIS)
    }

    private fun showIfNeeded(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        val period = RestrictedSettings.periodOf(activity) ?: return
        val key = MiscStateKeys.A11Y_RESTRICTED_SETTINGS_GUIDE_PERIOD
        val shouldGuide = RestrictedSettings.shouldGuide(
            verdict = RestrictedSettings.assess(activity),
            serviceEnabled = AccessibilityTool(activity).hasService(),
            period = period,
            shownForPeriod = key.get(),
        )
        if (!shouldGuide) return
        key.set(period)
        show(activity)
    }

    /** Shows the guide dialog unconditionally (also the target of the service manager row). zh-CN: 无条件显示引导对话框 (也供服务管理器的状态行使用). */
    @JvmStatic
    fun show(context: Context): MaterialDialog = MaterialDialog.Builder(context)
        .title(R.string.text_a11y_restricted_settings_guide_title)
        .content(R.string.text_a11y_restricted_settings_guide_content)
        .neutralText(R.string.dialog_button_a11y_restricted_settings_docs)
        .neutralColorRes(R.color.dialog_button_hint)
        .onNeutral { _, _ -> openDocs(context) }
        .negativeText(R.string.dialog_button_a11y_restricted_settings_alternatives)
        .negativeColorRes(R.color.dialog_button_default)
        .onNegative { _, _ -> showAlternatives(context) }
        .positiveText(R.string.dialog_button_a11y_restricted_settings_app_info)
        .positiveColorRes(R.color.dialog_button_attraction)
        .onPositive { _, _ -> openAppInfo(context) }
        .widgetThemeColor()
        .showAdaptive()

    private fun openAppInfo(context: Context) {
        if (IntentUtils.launchAppDetailsSettings(context)) {
            ViewUtils.showToast(context, R.string.text_a11y_restricted_settings_app_info_hint, true)
        }
    }

    private fun showAlternatives(context: Context) {
        MaterialDialog.Builder(context)
            .title(R.string.text_a11y_restricted_settings_alternatives_title)
            .items(
                context.getString(R.string.text_a11y_restricted_settings_item_adb),
                context.getString(R.string.text_a11y_restricted_settings_item_shizuku),
            )
            .itemsCallback { dialog, _, which, _ ->
                dialog.dismiss()
                when (which) {
                    0 -> WriteSecureSettingsPermission(context).adbDialog(ACTION.REQUEST).showAdaptive()
                    else -> requestShizuku(context)
                }
            }
            .negativeText(R.string.dialog_button_dismiss)
            .negativeColorRes(R.color.dialog_button_default)
            .widgetThemeColor()
            .showAdaptive()
    }

    // Same as the Shizuku row of the service manager. zh-CN: 与服务管理器的 Shizuku 行相同.
    private fun requestShizuku(context: Context) {
        if (WrappedShizuku.hasPermission() || !WrappedShizuku.isRunning()) {
            if (WrappedShizuku.isInstalled(context)) WrappedShizuku.configWithContext(context)
            else ViewUtils.showToast(context, R.string.error_shizuku_is_not_installed)
        } else ShizukuPermission(context).request()
    }

    private fun openDocs(context: Context) {
        Intent(context, DocumentationActivity::class.java)
            .putExtra(DocumentationActivity.EXTRA_URL, DocsUtils.getUrl(DOCS_URL_SUFFIX))
            .startSafely(context)
    }

}
