package org.autojs.autojs.ui.accessibility

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import com.afollestad.materialdialogs.MaterialDialog
import io.reactivex.Single
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.Disposable
import io.reactivex.schedulers.Schedulers
import org.autojs.autojs.core.accessibility.AccessibilityTool
import org.autojs.autojs.AbstractAutoJs
import org.autojs.autojs.core.accessibility.control.RestrictedSettings
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.CheckResult
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.Probe
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.UnlockResult
import org.autojs.autojs.core.accessibility.control.RestrictedSettingsChannels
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
import org.autojs.autojs.util.RootUtils
import org.autojs.autojs6.R
import java.util.concurrent.TimeUnit
import java.lang.ref.WeakReference

/**
 * Automatically checks and lifts this app's confirmed restriction when its UI resumes. Repeated resumes with the
 * same installation and authorization state do not repeatedly request Root. The manager can always request a fresh
 * check. After a return from system settings, a confirmed restriction that could not be cleared can show manual
 * guidance once per installation period. Unknown state is not diagnosed from the installation source.
 * Automatic checks change only the app-op. The older explicit-probe dialog entry remains available to its callers.
 *
 * zh-CN: 页面恢复时自动检查并解除本应用已确认的限制. 安装与授权状态相同时不因页面切换反复请求 Root, 管理器仍可随时重新检查.
 * 从系统设置返回后, 仅对已确认且未能解除的限制显示手动引导, 每个安装期最多一次. 未知状态不按安装来源确诊.
 * 自动流程只修改受限设置; 原有明确传入探测结果的对话框入口仍保留供调用方使用.
 */
object A11yRestrictedSettingsGuide {

    private val TAG = A11yRestrictedSettingsGuide::class.java.simpleName

    // A resume sooner than this after arming did not come back from the settings page.
    // zh-CN: 布置后这么短时间内的恢复不是从设置页返回的.
    private const val MIN_AWAY_MILLIS = 1_000L

    private const val ARMED_TTL_MILLIS = 10 * 60_000L

    // Leaves time for the switch the user may have just turned on to reach the secure setting.
    // zh-CN: 给用户刚打开的开关写入安全设置留出时间.
    private const val SHOW_DELAY_MILLIS = 600L

    private const val DOCS_URL_SUFFIX = "automator.html#automator_restricted_settings"

    // A slower precise read returns unknown to its caller.
    // zh-CN: 精确读取超时后向调用方返回未知状态.
    private const val PROBE_TIMEOUT_MILLIS = 5_000L

    @Volatile
    private var armedAt = 0L

    // Main-thread state: do not repeat a refused root request on every activity resume.
    private var automaticInFlight = false
    private var lastAutomaticKey: String? = null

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
        if (Build.VERSION.SDK_INT < RestrictedSettings.MIN_SDK) return
        if (!AbstractAutoJs.isInrt && activity is AppCompatActivity) {
            val owner = WeakReference(activity)
            activity.window.decorView.postDelayed({ owner.get()?.let(::checkAutomatically) }, SHOW_DELAY_MILLIS)
            // Shizuku may deliver its binder after the first resume; an unchanged key does no work.
            activity.window.decorView.postDelayed({ owner.get()?.let(::checkAutomatically) }, 2_500L)
        }
        val at = armedAt
        if (at == 0L) return
        val away = SystemClock.elapsedRealtime() - at
        if (away < MIN_AWAY_MILLIS) return
        armedAt = 0L
        if (away > ARMED_TTL_MILLIS || activity !is AppCompatActivity) return
        activity.window?.decorView?.postDelayed({ showIfNeeded(activity) }, SHOW_DELAY_MILLIS)
    }

    private fun showIfNeeded(activity: Activity) {
        if (!isUsable(activity)) return
        val period = RestrictedSettings.periodOf(activity) ?: return
        val key = MiscStateKeys.A11Y_RESTRICTED_SETTINGS_GUIDE_PERIOD
        if (AccessibilityTool(activity).hasService() || key.get() == period) return
        // Packaged apps keep their existing opt-in guide; automatic permission changes are host-only.
        if (AbstractAutoJs.isInrt) {
            probeAsync(activity) { probe ->
                if (!isUsable(activity)) return@probeAsync
                if (!RestrictedSettings.shouldGuide(
                        restricted = probe?.restricted ?: RestrictedSettings.assess(activity).mayBeRestricted,
                        serviceEnabled = AccessibilityTool(activity).hasService(), period = period,
                        shownForPeriod = key.get())) return@probeAsync
                key.set(period)
                show(activity, probe)
            }
            return
        }
        checkAndUnlockAsync(activity) { result ->
            if (!isUsable(activity)) return@checkAndUnlockAsync
            if (result.unlocked) {
                ViewUtils.showToast(activity, R.string.text_a11y_restricted_settings_auto_unlocked, true)
                return@checkAndUnlockAsync
            }
            val shouldGuide = RestrictedSettings.shouldGuide(
                restricted = result.probe?.restricted == true,
                serviceEnabled = AccessibilityTool(activity).hasService(),
                period = period,
                shownForPeriod = key.get(),
            )
            if (!shouldGuide) return@checkAndUnlockAsync
            key.set(period)
            show(activity)
        }
    }

    private fun checkAutomatically(activity: AppCompatActivity) {
        if (!isResumed(activity) || automaticInFlight) return
        val key = "${RestrictedSettings.periodOf(activity)}:${WrappedShizuku.isRunning()}:${WrappedShizuku.hasPermission()}:${RootUtils.getRootMode().key}"
        if (key == lastAutomaticKey) return
        lastAutomaticKey = key
        automaticInFlight = true
        val owner = WeakReference(activity)
        checkAndUnlockAsync(activity) { result ->
            automaticInFlight = false
            if (result.unlocked) owner.get()?.takeIf(::isResumed)?.let {
                ViewUtils.showToast(it, R.string.text_a11y_restricted_settings_auto_unlocked, true)
            }
        }
    }

    private fun isResumed(activity: AppCompatActivity) = isUsable(activity) &&
        activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

    /** A fresh permission check and verified app-op change; does not enable the accessibility service. */
    @JvmStatic
    fun checkAndUnlockAsync(context: Context, onResult: (CheckResult) -> Unit): Disposable {
        val app = context.applicationContext
        return Single.fromCallable { RestrictedSettingsChannels.checkAndUnlock(app) }
            .subscribeOn(Schedulers.io())
            .timeout(10_000L, TimeUnit.MILLISECONDS, Single.just(CheckResult(null)))
            .onErrorReturn { Log.w(TAG, "Unable to lift restricted settings", it); CheckResult(null) }
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe { onResult(it) }
    }

    /**
     * Reads the restriction through Shizuku / Root off the main thread and hands the result (null: no channel decided in
     * time) to [onResult] on the main thread.
     * zh-CN: 在主线程之外经 Shizuku / Root 读取受限状态, 并在主线程把结果交给 [onResult] (null: 没有通道及时给出判定).
     */
    @JvmStatic
    fun probeAsync(context: Context, onResult: (Probe?) -> Unit): Disposable {
        return Single.fromCallable { Probed(RestrictedSettingsChannels.probe(context)) }
            .subscribeOn(Schedulers.io())
            .timeout(PROBE_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS, Schedulers.computation(), Single.just(Probed(null)))
            .onErrorReturn { Log.w(TAG, "Unable to read restricted settings", it); Probed(null) }
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe { probed -> onResult(probed.probe) }
    }

    // RxJava 2 does not carry nulls. zh-CN: RxJava 2 不能传递 null.
    private class Probed(val probe: Probe?)

    /**
     * Shows the guide dialog unconditionally (also the target of the service manager row): with a [probe] that found the
     * switch restricted, the dialog offers to lift it through the same channel ([onUnlocked] runs once that is done);
     * with a [probe] that found it free, a short note; without one, manual alternatives without a diagnosis.
     * zh-CN: 无条件显示引导对话框 (也供服务管理器的状态行使用): [probe] 判定开关受限时, 对话框提供经同一通道解除的按钮 (解除后调用
     * [onUnlocked]); [probe] 判定未受限时显示简短说明; 没有 [probe] 时只提供手动方案, 不作诊断.
     */
    @JvmStatic
    @JvmOverloads
    fun show(context: Context, probe: Probe? = null, onUnlocked: () -> Unit = {}): MaterialDialog = when {
        probe == null -> showJudged(context)
        probe.restricted -> showVerified(context, probe, onUnlocked)
        else -> showCleared(context, probe)
    }

    private fun showJudged(context: Context): MaterialDialog = MaterialDialog.Builder(context)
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

    private fun showVerified(context: Context, probe: Probe, onUnlocked: () -> Unit): MaterialDialog = MaterialDialog.Builder(context)
        .title(R.string.text_a11y_restricted_settings_guide_title)
        .content(R.string.text_a11y_restricted_settings_guide_content_verified, probe.channel.kind.label)
        .neutralText(R.string.dialog_button_a11y_restricted_settings_docs)
        .neutralColorRes(R.color.dialog_button_hint)
        .onNeutral { _, _ -> openDocs(context) }
        .negativeText(R.string.dialog_button_a11y_restricted_settings_app_info)
        .negativeColorRes(R.color.dialog_button_default)
        .onNegative { _, _ -> openAppInfo(context) }
        .positiveText(context.getString(R.string.dialog_button_a11y_restricted_settings_unlock, probe.channel.kind.label))
        .positiveColorRes(R.color.dialog_button_attraction)
        .onPositive { _, _ -> unlock(context, probe, onUnlocked) }
        .widgetThemeColor()
        .showAdaptive()

    private fun showCleared(context: Context, probe: Probe): MaterialDialog = MaterialDialog.Builder(context)
        .title(R.string.text_restricted_settings)
        .content(R.string.text_a11y_restricted_settings_guide_content_cleared, probe.channel.kind.label)
        .neutralText(R.string.dialog_button_a11y_restricted_settings_docs)
        .neutralColorRes(R.color.dialog_button_hint)
        .onNeutral { _, _ -> openDocs(context) }
        .positiveText(R.string.dialog_button_dismiss)
        .positiveColorRes(R.color.dialog_button_default)
        .widgetThemeColor()
        .showAdaptive()

    private sealed class UnlockOutcome {
        class Done(val serviceStarted: Boolean) : UnlockOutcome()
        class Failed(val reason: String) : UnlockOutcome()
    }

    // Lifts the restriction through the channel that read it, then continues the enable flow right here: the service is
    // enabled through the same channel, so the user need not go back to the system page; if it does not start, the
    // system page (whose switch now works) is opened. On failure the reason is shown and the judged guide comes back.
    // zh-CN: 经读取时的通道解除限制, 然后就地继续启用流程: 经同一通道启用服务, 用户不必再回系统页; 服务未能启动时打开系统页
    // (其开关此时已可用). 失败时给出原因并回到推测引导.
    private fun unlock(context: Context, probe: Probe, onUnlocked: () -> Unit) {
        val label = probe.channel.kind.label
        val progress = MaterialDialog.Builder(context)
            .content(R.string.text_a11y_restricted_settings_unlocking, label)
            .progress(true, 0)
            .cancelable(false)
            .widgetThemeColor()
            .showAdaptive()
        Single.fromCallable<UnlockOutcome> {
            when (val result = RestrictedSettingsChannels.unlock(context, probe.channel)) {
                is UnlockResult.Unlocked -> UnlockOutcome.Done(RestrictedSettingsChannels.enableService(context, probe.channel))
                is UnlockResult.Failed -> UnlockOutcome.Failed(result.reason)
            }
        }
            .subscribeOn(Schedulers.io())
            .onErrorReturn { UnlockOutcome.Failed(it.message ?: it.toString()) }
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe { outcome ->
                progress.dismiss()
                when (outcome) {
                    is UnlockOutcome.Done -> {
                        if (outcome.serviceStarted) {
                            ViewUtils.showToast(context, R.string.text_a11y_restricted_settings_unlocked, true)
                        } else {
                            ViewUtils.showToast(context, R.string.text_a11y_restricted_settings_unlocked_not_started, true)
                            AccessibilityTool(context).launchSettings()
                        }
                        onUnlocked()
                    }
                    is UnlockOutcome.Failed -> {
                        Log.w(TAG, "Unable to lift restricted settings with $label: ${outcome.reason}")
                        ViewUtils.showToast(context, context.getString(R.string.text_a11y_restricted_settings_unlock_failed, label, outcome.reason), true)
                        if (isUsable(context)) showJudged(context)
                    }
                }
            }
    }

    private fun isUsable(context: Context) = (context as? Activity)?.let { !it.isFinishing && !it.isDestroyed } ?: true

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
