package org.autojs.autojs.network.update

import android.Manifest
import android.app.Dialog
import android.content.Context
import android.content.ContextWrapper
import android.content.DialogInterface
import android.os.Bundle
import android.text.format.Formatter
import androidx.core.app.ActivityCompat
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.launch
import org.autojs.autojs.util.ClipboardUtils
import org.autojs.autojs.util.DialogUtils.applyProgressThemeColorTintLists
import org.autojs.autojs.util.DialogUtils.setProgressNumberFormatByBytes
import org.autojs.autojs.util.IntentUtils
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.plugin.downloadkit.DownloadFailure
import org.autojs.plugin.downloadkit.DownloadFailureKind
import kotlin.math.roundToInt

/**
 * The screens of the app update download (plugin-center P11.3, D20, D21): the progress dialog that can be closed ("Background")
 * while the download goes on, the failure dialog of feedback-680 (retry resumes, download with the browser, "Save to Download"
 * when a finished package is there) and "Save to Download" itself (P11.4).
 *
 * zh-CN: 应用更新下载的界面 (plugin-center P11.3, D20, D21): 可以关闭 ("后台下载") 而下载继续的进度框, feedback-680 形式的失败框 (重试即续传, 用浏览器下载,
 * 有完整安装包时 "保存到 Download"), 以及 "保存到 Download" 本身 (P11.4).
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
object AppUpdateUi {

    private const val REQUEST_STORAGE = 0x6111

    /**
     * Starts (or joins) the download of [target] and shows the progress dialog over the activity of [context].
     * zh-CN: 开始 (或并入) [target] 的下载, 并在 [context] 所在的 Activity 上显示进度框.
     */
    @JvmStatic
    fun download(context: Context, target: AppUpdateTarget) {
        AppUpdates.start(context, target)
        showProgress(context)
    }

    /**
     * Installs a downloaded package: it is hashed again without a request and checked, then goes to the installer (D20).
     * zh-CN: 安装已下载的安装包: 不发请求地重算哈希并检查, 然后交给安装器 (D20).
     */
    @JvmStatic
    fun install(context: Context, downloaded: AppUpdateState.Downloaded) = download(context, downloaded.target)

    /** Shows the progress dialog unless it is already there. zh-CN: 显示进度框 (已显示时不重复). */
    @JvmStatic
    fun showProgress(context: Context) {
        val activity = context.findFragmentActivity() ?: return
        if (activity.isFinishing || activity.isDestroyed) return
        val manager = activity.supportFragmentManager
        if (manager.isStateSaved || manager.findFragmentByTag(ProgressDialogFragment.TAG) != null) return
        ProgressDialogFragment().show(manager, ProgressDialogFragment.TAG)
    }

    /** What the entries do with the current state: show the failure, or the progress. zh-CN: 各入口对当前状态的处理: 显示失败框或进度框. */
    @JvmStatic
    fun showState(context: Context, state: AppUpdateState) {
        when (state) {
            is AppUpdateState.Failed -> showFailure(context, state)
            is AppUpdateState.Downloaded -> install(context, state)
            is AppUpdateState.Downloading, is AppUpdateState.Verifying -> showProgress(context)
            AppUpdateState.Idle -> Unit
        }
    }

    /**
     * The failure dialog (feedback-680 T2): the reason with its details; the list offers the download link, the browser and,
     * when a finished package is there, "Save to Download"; "Retry" resumes the download.
     * zh-CN: 失败框 (feedback-680 T2): 原因及其详情; 列表提供下载链接, 浏览器, 以及有完整安装包时的 "保存到 Download"; "重试" 即续传.
     */
    @JvmStatic
    fun showFailure(context: Context, failed: AppUpdateState.Failed) {
        val activity = context.findFragmentActivity()
        if (activity != null && (activity.isFinishing || activity.isDestroyed)) return
        val target = failed.target
        val (title, message) = when (val failure = failed.failure) {
            is AppUpdateFailure.Fetch -> failureTitle(failure.failure) to describe(context, failure.failure)
            is AppUpdateFailure.Package -> R.string.text_plugin_package_check_failed to
                    describe(context, failure.problem) + "\n\n" + context.getString(R.string.text_plugin_package_check_install_not_started)
        }
        val items = buildList {
            add(Item.COPY_LINK)
            add(Item.BROWSER)
            if (failed.hasFile) add(Item.SAVE)
        }
        MaterialDialog.Builder(context)
            .title(title)
            .content(message)
            .items(items.map { context.getString(it.label) })
            .itemsCallback { d, _, which, _ ->
                when (items.getOrNull(which)) {
                    Item.COPY_LINK -> {
                        ClipboardUtils.setClip(context, target.url)
                        ViewUtils.showSnack(d.view, R.string.text_already_copied_to_clip, false)
                    }
                    Item.BROWSER -> {
                        d.dismiss()
                        AppUpdates.downloader(context).dismissFailure()
                        IntentUtils.browse(context, target.url)
                    }
                    Item.SAVE -> saveToDownload(context, target, target.key)
                    null -> Unit
                }
            }
            .neutralText(R.string.text_copy_all)
            .neutralColorRes(R.color.dialog_button_hint)
            .onNeutral { d, _ ->
                ClipboardUtils.setClip(context, "$message\n\n${target.url}")
                ViewUtils.showSnack(d.view, R.string.text_already_copied_to_clip, false)
            }
            .negativeText(R.string.dialog_button_abandon)
            .negativeColorRes(R.color.dialog_button_default)
            .onNegative { d, _ ->
                d.dismiss()
                AppUpdates.downloader(context).dismissFailure()
            }
            .positiveText(R.string.dialog_button_retry)
            .positiveColorRes(R.color.dialog_button_attraction)
            .onPositive { d, _ ->
                d.dismiss()
                download(context, target)
            }
            .cancelable(false)
            .autoDismiss(false)
            .show()
    }

    /**
     * "Save to Download" (D21, T23) with a toast of the result; before Android 10 without the storage permission it asks for it.
     * zh-CN: "保存到 Download" (D21, T23), 以 toast 显示结果; Android 10 之前没有存储权限时先申请.
     */
    @JvmStatic
    fun saveToDownload(context: Context, target: AppUpdateTarget, key: String) {
        val activity = context.findFragmentActivity()
        if (AppUpdateSaver.needsPermission(context)) {
            ViewUtils.showToast(context, R.string.error_no_storage_rw_permission, true)
            activity?.let { ActivityCompat.requestPermissions(it, arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), REQUEST_STORAGE) }
            return
        }
        val app = context.applicationContext
        val scope = activity?.lifecycleScope ?: return
        scope.launch {
            when (val result = AppUpdateSaver.save(app, key, target.assetName)) {
                is AppUpdateSaver.Result.Saved -> ViewUtils.showToast(app, app.getString(R.string.text_saved_to_download, result.displayName), true)
                AppUpdateSaver.Result.NeedsPermission -> ViewUtils.showToast(app, R.string.error_no_storage_rw_permission, true)
                is AppUpdateSaver.Result.Failed -> ViewUtils.showToast(app, app.getString(R.string.text_failed_to_save_to_download, result.message), true)
            }
        }
    }

    /** "Version: 6.8.1 (6641) [x86_64]". zh-CN: "版本: 6.8.1 (6641) [x86_64]". */
    @JvmStatic
    fun versionText(context: Context, target: AppUpdateTarget): String = buildString {
        append(context.getString(R.string.text_version)).append(": ").append(target.versionName)
        if (target.versionCode > 0) append(" (").append(target.versionCode).append(')')
        target.abi?.let { append(" [").append(it).append(']') }
    }

    /** A sentence for a failed package check. zh-CN: 安装包检查未通过的说明. */
    @JvmStatic
    fun describe(context: Context, problem: AppUpdatePackageProblem): String = when (problem) {
        AppUpdatePackageProblem.NotAnApk -> context.getString(R.string.text_plugin_package_problem_not_an_apk)
        is AppUpdatePackageProblem.PackageMismatch -> context.getString(R.string.text_app_update_problem_package_mismatch, problem.expected, problem.actual)
        AppUpdatePackageProblem.SignerMismatch -> context.getString(R.string.text_app_update_problem_signer_mismatch, context.getString(R.string.app_name))
        is AppUpdatePackageProblem.NotNewer -> context.getString(R.string.text_app_update_problem_not_newer, problem.archive, problem.installed)
    }

    /**
     * The failure text with the details of feedback-680 T2: host, HTTP status, bytes downloaded and automatic retries.
     * zh-CN: 带 feedback-680 T2 细节的失败说明: 域名, HTTP 状态码, 已下载字节与自动重试次数.
     */
    @JvmStatic
    fun describe(context: Context, failure: DownloadFailure): String {
        val message = when (failure.kind) {
            DownloadFailureKind.SIZE_MISMATCH -> context.getString(
                R.string.text_plugin_package_problem_size_mismatch,
                sizeText(context, failure.expectedSize ?: -1L), sizeText(context, failure.actualSize ?: -1L),
            )
            DownloadFailureKind.CHECKSUM_MISMATCH -> context.getString(
                R.string.text_sha256_mismatch_multiline_expected_actual, failure.expectedSha256, failure.actualSha256,
            )
            else -> failure.message
        }
        val facts = buildList {
            failure.host?.let { add(context.getString(R.string.text_download_failure_host, it)) }
            failure.httpStatus?.takeUnless { message.contains("HTTP $it") }?.let { add(context.getString(R.string.text_download_failure_http_status, it)) }
            if (failure.downloadedBytes > 0 || failure.totalBytes > 0) {
                val total = failure.totalBytes.takeIf { it > 0 }?.let { Formatter.formatFileSize(context, it) } ?: context.getString(R.string.text_unknown)
                add(context.getString(R.string.text_download_failure_downloaded, Formatter.formatFileSize(context, failure.downloadedBytes), total))
            }
            if (failure.retries > 0) add(context.getString(R.string.text_download_failure_retries, failure.retries))
        }
        return (listOf(message, "") + facts).joinToString("\n").trimEnd()
    }

    private fun failureTitle(failure: DownloadFailure): Int = when (failure.kind) {
        DownloadFailureKind.SIZE_MISMATCH, DownloadFailureKind.CHECKSUM_MISMATCH -> R.string.text_integrity_verification_failed
        else -> R.string.text_failed_to_download
    }

    private fun sizeText(context: Context, bytes: Long) = "${Formatter.formatFileSize(context, bytes)} ($bytes B)"

    private enum class Item(val label: Int) {
        COPY_LINK(R.string.text_copy_download_link),
        BROWSER(R.string.text_download_with_browser),
        SAVE(R.string.text_save_to_download),
    }

    internal tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
        is FragmentActivity -> this
        is ContextWrapper -> baseContext?.findFragmentActivity()
        else -> null
    }

    /**
     * The progress dialog (D20): "Background" or the back key closes it and the download goes on in this process; "Cancel"
     * stops it (the `.part` stays); "Browser" stops it and opens the asset in the browser. As a fragment it follows the
     * state again after the screen rotates (P11.3). It closes itself when the package is ready (the downloader installs it
     * while the app is in the foreground) and turns into the failure dialog when the download fails.
     *
     * zh-CN: 进度框 (D20): "后台下载" 或返回键关闭它, 下载在本进程内继续; "取消下载" 停止下载 (`.part` 保留); "浏览器下载" 停止下载并在浏览器中打开资产.
     * 作为 Fragment, 旋转屏幕后重新跟随状态 (P11.3). 安装包就绪时自行关闭 (应用在前台时由下载器交给安装器), 下载失败时换成失败框.
     */
    class ProgressDialogFragment : DialogFragment() {

        private var target: AppUpdateTarget? = null

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            val app = requireContext().applicationContext
            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.STARTED) {
                    AppUpdates.state(app).collect(::render)
                }
            }
        }

        override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
            val context = requireContext()
            return MaterialDialog.Builder(context)
                .title(R.string.text_downloading)
                .content(R.string.text_half_ellipsis)
                .progress(false, 100, true)
                .neutralText(R.string.dialog_button_download_with_browser)
                .neutralColorRes(R.color.dialog_button_hint)
                .onNeutral { _, _ -> confirmBrowser() }
                .negativeText(R.string.dialog_button_cancel_download)
                .negativeColorRes(R.color.dialog_button_caution)
                .onNegative { _, _ ->
                    AppUpdates.cancel(context)
                    dismissAllowingStateLoss()
                    ViewUtils.showToast(context.applicationContext, R.string.text_download_cancelled)
                }
                .positiveText(R.string.dialog_button_download_in_background)
                .positiveColorRes(R.color.dialog_button_attraction)
                .onPositive { _, _ -> toBackground() }
                .autoDismiss(false)
                .build()
                .applyProgressThemeColorTintLists()
                .also {
                    it.setCanceledOnTouchOutside(false)
                    it.setProgressNumberFormat(context.getString(R.string.text_half_ellipsis))
                }
        }

        override fun onCancel(dialog: DialogInterface) {
            super.onCancel(dialog)
            backgroundToast()
        }

        private fun toBackground() {
            dismissAllowingStateLoss()
            backgroundToast()
        }

        private fun backgroundToast() {
            val state = context?.let { AppUpdates.state(it).value } ?: return
            if (state.isActive) ViewUtils.showToast(requireContext().applicationContext, R.string.text_download_continues_in_background)
        }

        private fun confirmBrowser() {
            val context = context ?: return
            val url = target?.url ?: return
            MaterialDialog.Builder(context)
                .title(R.string.text_prompt)
                .content(R.string.text_download_interruption_warning)
                .negativeText(R.string.dialog_button_back)
                .negativeColorRes(R.color.dialog_button_hint)
                .positiveText(R.string.dialog_button_continue)
                .positiveColorRes(R.color.dialog_button_caution)
                .onPositive { _, _ ->
                    AppUpdates.cancel(context)
                    dismissAllowingStateLoss()
                    IntentUtils.browse(context, url)
                }
                .cancelable(false)
                .show()
        }

        private fun render(state: AppUpdateState) {
            val dialog = dialog as? MaterialDialog ?: return
            val context = dialog.context
            when (state) {
                is AppUpdateState.Downloading -> {
                    target = state.target
                    dialog.setTitle(R.string.text_downloading)
                    val retry = state.retry?.let {
                        "\n\n" + context.getString(R.string.text_download_retrying, (it.delayMillis / 1000L).toInt(), it.count, it.of) +
                                "\n" + describe(context, it.failure).substringBefore('\n')
                    }.orEmpty()
                    dialog.setContent(versionText(context, state.target) + retry)
                    showBytes(dialog, state.downloadedBytes, state.totalBytes)
                }
                is AppUpdateState.Verifying -> {
                    target = state.target
                    dialog.setTitle(R.string.text_verifying)
                    dialog.setContent(versionText(context, state.target))
                    showBytes(dialog, state.checkedBytes, state.totalBytes)
                }
                is AppUpdateState.Failed -> {
                    val host = activity
                    dismissAllowingStateLoss()
                    if (host != null) showFailure(host, state)
                }
                is AppUpdateState.Downloaded, AppUpdateState.Idle -> dismissAllowingStateLoss()
            }
        }

        private fun showBytes(dialog: MaterialDialog, done: Long, total: Long) {
            if (total > 0) {
                dialog.setProgressNumberFormatByBytes(done, total, true)
                dialog.setProgress(((done * 100f) / total).coerceIn(0f, 100f).roundToInt())
            } else {
                dialog.setProgressNumberFormatByBytes(done, total, true)
            }
        }

        companion object {
            const val TAG = "app_update_progress"
        }
    }
}
