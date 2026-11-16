package org.autojs.autojs.ui.settings

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.view.View
import android.view.animation.AlphaAnimation
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.afollestad.materialdialogs.MaterialDialog
import com.jaredrummler.android.widget.AnimatedSvgView
import de.psdev.licensesdialog.LicenseResolver
import de.psdev.licensesdialog.LicensesDialog
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.network.UpdateChecker
import org.autojs.autojs.network.UpdateChecker.PromptMode
import org.autojs.autojs.network.update.AppUpdateState
import org.autojs.autojs.network.update.AppUpdateUi
import org.autojs.autojs.network.update.AppUpdates
import kotlinx.coroutines.launch
import org.autojs.autojs.ui.BaseActivity
import org.autojs.autojs.core.pref.keys.DialogStateKeys
import org.autojs.autojs.ui.common.NotAskAgainDialog
import org.autojs.autojs.util.ClipboardUtils
import org.autojs.autojs.util.DeviceUtils
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.BuildConfig
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.ActivityAboutBinding
import org.autojs.autojs6.databinding.ActivityAboutFunctionButtonsBinding

/**
 * Created by Stardust on Feb 2, 2017.
 * Modified by SuperMonster003 as of Dec 1, 2021.
 */
open class AboutActivity : BaseActivity() {

    override val handleContentViewFromHorizontalNavigationBarAutomatically = false

    private lateinit var activityBinding: ActivityAboutBinding
    private lateinit var functionsButtonsBinding: ActivityAboutFunctionButtonsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activityBinding = ActivityAboutBinding.inflate(layoutInflater).also {
            setContentView(it.root)
            it.version.text = BuildConfig.VERSION_NAME
            it.since.text = BuildConfig.VERSION_DATE
            functionsButtonsBinding = it.activityAboutFunctionButtons
        }
        setToolbarAsBack(R.string.text_about)
        setupBindingListeners()
        followAppUpdate()
    }

    /**
     * The "Update" button follows the app update download (plugin-center P11.3, D20): it shows the progress while a download
     * goes on in the background, "Install update" when a package rests downloaded (installed without a request) and the
     * failure when one failed; otherwise it checks for updates as before.
     * zh-CN: "检查更新" 按钮跟随应用更新的下载 (plugin-center P11.3, D20): 后台下载时显示进度, 安装包已下载时显示 "安装更新" (安装时不发请求), 失败时显示失败;
     * 其余情况照旧检查更新.
     */
    private fun followAppUpdate() {
        AppUpdates.restoreInBackground(this)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                AppUpdates.state(this@AboutActivity).collect { state ->
                    functionsButtonsBinding.aboutFunctionsButtonUpdateText.text = when (state) {
                        is AppUpdateState.Downloading -> getString(
                            R.string.text_about_functions_update_downloading,
                            if (state.totalBytes > 0) (state.downloadedBytes * 100 / state.totalBytes).toInt().coerceIn(0, 100) else 0,
                        )
                        is AppUpdateState.Verifying -> getString(R.string.text_verifying)
                        is AppUpdateState.Downloaded -> getString(R.string.text_about_functions_update_install)
                        is AppUpdateState.Failed -> getString(R.string.text_about_functions_update_failed)
                        AppUpdateState.Idle -> getString(R.string.text_about_functions_update)
                    }
                }
            }
        }
    }

    private fun setupBindingListeners() {
        activityBinding.avatarOriginalDeveloper.setOnClickListener { toastForUnderDevelopment() }
        activityBinding.avatarDeveloper.setOnClickListener { toastForUnderDevelopment() }

        activityBinding.avatarOriginalDeveloperUserContents.setOnClickListener { toastForUnderDevelopment() }
        activityBinding.avatarDeveloperUserContents.setOnClickListener { toastForUnderDevelopment() }

        activityBinding.icon1stDeveloperIdentifier.setOnClickListener { toastForFirstDeveloperIdentifier() }
        activityBinding.icon2ndDeveloperIdentifier.setOnClickListener { toastForSecondDeveloperIdentifier() }

        activityBinding.iconAboutAppSvgView.setOnClickListener { showDeviceInfo() }
        activityBinding.iconAboutAppSvgView.setOnLongClickListener { true.also { launchDeveloperOptions() } }

        activityBinding.iconAboutApp.setOnClickListener { showDeviceInfo() }
        activityBinding.iconAboutApp.setOnLongClickListener { true.also { launchDeveloperOptions() } }

        functionsButtonsBinding.aboutFunctionsButtonLicenses.setOnClickListener { showLicensesDialog() }
        functionsButtonsBinding.aboutFunctionsButtonUpdate.setOnClickListener {
            when (val state = AppUpdates.state(this).value) {
                AppUpdateState.Idle -> checkForUpdates()
                else -> AppUpdateUi.showState(this, state)
            }
        }
        functionsButtonsBinding.aboutFunctionsButtonReleaseHistory.setOnClickListener { showReleaseHistory() }
        functionsButtonsBinding.aboutFunctionsButtonFeedback.setOnClickListener { startFeedbackActivity() }
    }

    override fun onResume() {
        super.onResume()

        val appIconView = activityBinding.iconAboutApp
        val animatedSvgView = activityBinding.iconAboutAppSvgView

        val animationDuration: Long = 500

        val onStateChangeListener: (state: Int) -> Unit = { state ->
            if (state == AnimatedSvgView.STATE_FINISHED) {
                AlphaAnimation(0f, 1f).also {
                    it.duration = animationDuration
                    appIconView.apply { visibility = View.VISIBLE }.startAnimation(it)
                }
                AlphaAnimation(1f, 0f).also {
                    it.duration = animationDuration
                    animatedSvgView.apply { visibility = View.INVISIBLE }.startAnimation(it)
                }
            }
        }

        Handler(mainLooper).postDelayed({
            animatedSvgView.run {
                setOnStateChangeListener(onStateChangeListener)
                start()
            }
        }, 100)
    }

    //    @Click(R.id.github_1)
    //    void openGitHub() {
    //        IntentUtils.browse(this, getString(R.string.my_github));
    //    }

    //    @Click(R.id.email_1)
    //    void openEmailToSendMe() {
    //        String email = getString(R.string.email);
    //        IntentUtils.sendMailTo(this, email);
    //    }

    //    @Click(R.id.share)
    //    void share() {
    //        IntentUtils.shareText(this, getString(R.string.share_app));
    //    }

    private fun toastForUnderDevelopment() {
        ViewUtils.showToast(this, R.string.text_developer_details_under_development)
    }

    private fun showDeviceInfo() {
        MaterialDialog.Builder(this)
            .title(R.string.text_app_and_device_info)
            .content(DeviceUtils.getDeviceSummaryWithSimpleAppInfo(this))
            .neutralText(R.string.dialog_button_copy)
            .onNeutral { d, _ ->
                ClipboardUtils.setClip(this, d.contentView?.text)
                ViewUtils.showToast(this, R.string.text_already_copied_to_clip)
            }
            .neutralColorRes(R.color.dialog_button_hint)
            .negativeText(R.string.dialog_button_dismiss)
            .build()
            .apply { window?.setBackgroundDrawableResource(R.color.about_app_dev_info_dialog_background) }
            .show()
    }

    private fun launchDeveloperOptions() {
        Intent(this, DeveloperOptionsActivity::class.java).startSafely(this)
    }

    private fun toastForFirstDeveloperIdentifier() {
        ViewUtils.showToast(this, R.string.text_original_developer)
    }

    private fun toastForSecondDeveloperIdentifier() {
        ViewUtils.showToast(this, R.string.text_tailor_made_developer)
    }

    private fun showLicensesDialog() {
        LicenseResolver.registerLicense(MozillaPublicLicense20.instance)
        LicensesDialog.Builder(this)
            .setTitle(R.string.text_licenses)
            .setCloseText(R.string.dialog_button_dismiss)
            .setNotices(R.raw.licenses)
            .setIncludeOwnLicense(true)
            .setEnableDarkMode(true)
            .setNoticesCssStyle(R.string.css_style_license_dialog_notices)
            .setDividerColor(getColor(R.color.day_night))
            .build()
            .show()
    }

    private fun checkForUpdates() {
        UpdateChecker.Builder(this)
            .setPromptMode(PromptMode.DIALOG)
            .setGitHubMainBranch("master")
            .build().checkNow()
    }

    private fun showReleaseHistory() {
        DisplayReleaseHistoryActivity.launch(this)
    }

    private fun startFeedbackActivity() {
        NotAskAgainDialog.Builder(this, DialogStateKeys.ABOUT_START_FEEDBACK_ACTIVITY)
            .title(R.string.text_prompt)
            .content(R.string.content_github_feedback)
            .widgetThemeColor()
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .onNegative { d, _ -> d.dismiss() }
            .positiveText(R.string.dialog_button_continue)
            .positiveColorRes(R.color.dialog_button_attraction)
            .onPositive { _, _ -> launchGithubIssuesPage() }
            .show() ?: launchGithubIssuesPage()
    }

    private fun launchGithubIssuesPage() {
        Intent(Intent.ACTION_VIEW)
            .setData(getString(R.string.url_github_autojs6_issues).toUri())
            .startSafely(this)
    }

    companion object {

        fun launch(context: Context) {
            Intent(context, AboutActivity::class.java)
                .startSafely(context)
        }
    }
}