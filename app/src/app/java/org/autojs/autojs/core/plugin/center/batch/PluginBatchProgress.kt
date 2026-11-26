package org.autojs.autojs.core.plugin.center.batch

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallTarget
import org.autojs.autojs.util.DialogUtils.applyProgressThemeColorTintLists
import org.autojs.autojs.util.DialogUtils.setProgressNumberFormatByBytes
import org.autojs.autojs6.R
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

/**
 * The single progress dialog of a [PluginBatchInstaller] run: one line for the download, one for the installation (or
 * update, by [mode]) and, on the system installer path, a hint to confirm there. The bar follows the current download,
 * then the number of finished plugins once every download is done. Moved from the plugin install wizard (plugin-center T12).
 *
 * zh-CN: [PluginBatchInstaller] 一次运行的唯一进度对话框: 一行显示下载, 一行显示安装 (或按 [mode] 显示更新), 使用系统安装器时另有一行提示在安装器中确认.
 * 进度条跟随当前下载, 全部下载完成后显示已结束的插件数. 从插件安装向导移来 (plugin-center T12).
 */
internal class PluginBatchProgress(
    private val context: Context,
    private val mode: PluginBatchMode,
    private val total: Int,
    private var viaSystemInstaller: Boolean,
    /** Some packages come from a local source, so the end of fetching is not only about downloads. */
    private val hasLocalPackages: Boolean,
    onCancel: () -> Unit,
) {

    private var downloadLine = context.getString(R.string.text_plugin_install_wizard_waiting_for_download)
    private var retryLine: String? = null
    private var installLine: String? = null
    private var downloadsFinished = false
    private var installing = false

    private val dialog: MaterialDialog = MaterialDialog.Builder(context)
        .title(mode.progressTitleRes)
        .content(downloadLine)
        .progress(false, 100, true)
        .negativeText(mode.stopRes)
        .negativeColorRes(R.color.dialog_button_caution)
        .onNegative { d, _ ->
            onCancel()
            d.getActionButton(DialogAction.NEGATIVE).isEnabled = false
        }
        .cancelable(false)
        .autoDismiss(false)
        .show()
        .also { it.applyProgressThemeColorTintLists() }

    private var verifying = false

    /** "Downloading" or, for a local source, "Reading". zh-CN: "正在下载", 本地来源为 "正在读取". */
    private var fetchLabelRes = R.string.text_plugin_install_wizard_downloading_with_progress
    private var fetchIndex = -1

    fun onFetchStarted(index: Int, target: PluginInstallTarget) {
        fetchIndex = index
        fetchLabelRes = if (target.isLocal) R.string.text_plugin_install_wizard_reading_with_progress else R.string.text_plugin_install_wizard_downloading_with_progress
        downloadLine = "${context.getString(fetchLabelRes, index + 1, total)}: ${target.title}"
        retryLine = null
        verifying = false
        render()
        dialog.setProgressNumberFormat(context.getString(R.string.text_half_ellipsis))
        dialog.setProgress(0)
    }

    /**
     * Progress of a local provider, which may report from any thread: the latest value is posted to the main thread,
     * at most one post pending at a time.
     * zh-CN: 本地提供方的进度, 可能来自任意线程: 把最新值投递到主线程, 同一时间至多一个待处理的投递.
     */
    fun postingLocalProgress(index: Int, target: PluginInstallTarget): (Long, Long) -> Unit {
        val handler = Handler(Looper.getMainLooper())
        val done = AtomicLong()
        val size = AtomicLong(-1L)
        val pending = AtomicBoolean(false)
        return { bytes, all ->
            done.set(bytes)
            size.set(all)
            if (pending.compareAndSet(false, true)) {
                handler.post {
                    pending.set(false)
                    if (fetchIndex == index) onDownloadProgress(index, target, done.get(), size.get())
                }
            }
        }
    }

    /** A package found in the package store is being checked (D12). zh-CN: 正在检查安装包仓库中找到的安装包 (D12). */
    fun onVerifying(index: Int, target: PluginInstallTarget, checked: Long, size: Long) {
        if (downloadsFinished) return
        if (!verifying) {
            verifying = true
            downloadLine = "${context.getString(R.string.text_plugin_install_wizard_verifying_with_progress, index + 1, total)}: ${target.title}"
            render()
        }
        if (size > 0) {
            dialog.setProgressNumberFormatByBytes(checked, size, true)
            dialog.setProgress(((checked * 100f) / size).coerceIn(0f, 100f).roundToInt())
        }
    }

    /** Shown until the retried connection is established. zh-CN: 显示到重试的连接建立为止. */
    fun onDownloadRetry(text: String) {
        if (downloadsFinished || retryLine == text) return
        retryLine = text
        render()
        dialog.setProgress(0)
    }

    /** The first progress after a retry or a check starts at the bytes already on disk (T3). zh-CN: 重试或检查之后的第一次进度从磁盘上已有的字节数起步 (T3). */
    fun onDownloadProgress(index: Int, target: PluginInstallTarget, bytes: Long, size: Long) {
        if (downloadsFinished) return
        if (verifying) {
            verifying = false
            downloadLine = "${context.getString(fetchLabelRes, index + 1, total)}: ${target.title}"
            render()
        }
        if (retryLine != null) {
            retryLine = null
            render()
        }
        when {
            size > 0 -> {
                dialog.setProgressNumberFormatByBytes(bytes, size, true)
                dialog.setProgress(((bytes * 100f) / size).coerceIn(0f, 100f).roundToInt())
            }
            bytes == 0L -> dialog.setProgressNumberFormatByBytes(0, size, true)
            else -> dialog.setProgress((dialog.currentProgress + 1).coerceAtMost(99))
        }
    }

    fun onDownloadsFinished() {
        downloadsFinished = true
        retryLine = null
        downloadLine = context.getString(
            if (hasLocalPackages) R.string.text_plugin_install_wizard_packages_ready else R.string.text_plugin_install_wizard_downloads_finished,
        )
        render()
    }

    fun onInstallStarted(index: Int, target: PluginInstallTarget, usesSystemInstaller: Boolean) {
        viaSystemInstaller = usesSystemInstaller
        installing = true
        installLine = "${context.getString(mode.stepWithProgressRes, index + 1, total)}: ${target.title}"
        render()
    }

    fun onInstallFinished(finishedCount: Int) {
        installing = false
        render()
        if (downloadsFinished) {
            dialog.setProgressNumberFormat("$finishedCount/$total")
            dialog.setProgress(finishedCount * 100 / total.coerceAtLeast(1))
        }
    }

    private fun render() {
        val lines = listOfNotNull(
            downloadLine,
            retryLine,
            installLine,
            context.getString(mode.confirmInSystemInstallerRes).takeIf { viaSystemInstaller && installing },
        )
        dialog.setContent(lines.joinToString("\n"))
    }

    fun dismiss() {
        runCatching { dialog.dismiss() }
    }

}
