package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import androidx.annotation.VisibleForTesting
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.autojs.autojs.util.AndroidUtils
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs6.R

/**
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 *
 * "Choose ABI to download and install" in the options of the plugin info dialog (docs/feedback-680/ROADMAP.md P31.2, Q175 /
 * Q176 / Q178): every choice of [PluginAbiChoicePolicy.entries] as a single-choice list, the ones that cannot be installed
 * greyed out with the reason on a second line. The positive button remembers the choice for the plugin ("Automatic"
 * clears it) and downloads and installs its package of [PluginCenterItem.abiChoiceRelease].
 *
 * zh-CN: 插件信息对话框选项中的 "选择 ABI 下载安装" (docs/feedback-680/ROADMAP.md P31.2, Q175 / Q176 / Q178): 以单选列表列出
 * [PluginAbiChoicePolicy.entries] 的每一项, 不能安装的项灰显并在第二行写明原因. 正按钮为该插件记住所选项 ("自动" 则清除),
 * 并下载安装 [PluginCenterItem.abiChoiceRelease] 中对应的安装包.
 */
object PluginAbiChooserDialog {

    /** Whether [item] offers the entry: an index release with at least one package. zh-CN: [item] 是否提供该入口: 有索引版本且至少有一个安装包. */
    fun isAvailable(item: PluginCenterItem): Boolean =
        item.abiChoiceRelease?.let { PluginAbiChoicePolicy.assetsOf(it).isNotEmpty() } == true

    /**
     * Shows the selector for [item]; [onStart] runs once a package is about to be downloaded. Returns null when [item]
     * offers nothing to choose ([isAvailable]).
     * zh-CN: 显示 [item] 的选择器; 即将下载安装包时执行 [onStart]. [item] 没有可选内容时 ([isAvailable]) 返回 null.
     */
    fun show(context: Context, item: PluginCenterItem, onStart: (() -> Unit)? = null): MaterialDialog? {
        if (!isAvailable(item)) return null
        val release = item.abiChoiceRelease ?: return null
        val deviceAbis = AndroidUtils.deviceFilteredAbiList
        val processAbis = AndroidUtils.processAbiList
        val inProcess = PluginInProcessCatalog.isInProcess(item.packageName, item.source)
        val entries = PluginAbiChoicePolicy.entries(release, processAbis, deviceAbis, inProcess)
        val current = PluginAbiChoicePolicy.effectiveChoice(PluginAbiChoiceStore.get(item.packageName, deviceAbis), processAbis, deviceAbis, inProcess)
        val selected = entries.indexOfFirst { it.choice == current && it.isEnabled }.takeIf { it >= 0 } ?: 0
        return MaterialDialog.Builder(context)
            .title(R.string.text_plugin_choose_abi_to_install)
            .items(*entries.map { textOf(context, it) }.toTypedArray())
            .itemsDisabledIndices(*entries.indices.filterNot { entries[it].isEnabled }.toTypedArray())
            .itemsCallbackSingleChoice(selected) { _, _, which, _ ->
                // Called by the positive button only. zh-CN: 只由正按钮调用.
                val entry = entries.getOrNull(which)?.takeIf { it.isEnabled } ?: return@itemsCallbackSingleChoice false
                val asset = entry.asset ?: return@itemsCallbackSingleChoice false
                PluginAbiChoiceStore.set(item.packageName, entry.choice)
                onStart?.invoke()
                install(context, item, asset)
                true
            }
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .positiveText(R.string.text_plugin_download_and_install)
            .positiveColorRes(R.color.dialog_button_attraction)
            .showAdaptive()
    }

    /**
     * The name of [choice] as the selector and the "Chosen ABI" row show it: the ABI, or "Universal package".
     * zh-CN: 选择器与 "所选 ABI" 一行中 [choice] 的名称: ABI 本身, 或 "通用包".
     */
    fun nameOf(context: Context, choice: String): String =
        if (choice == PluginAbiUtils.ABI_UNIVERSAL) context.getString(R.string.text_plugin_abi_universal) else choice

    /**
     * The "Chosen ABI" row of the plugin info dialog (P31.3): the ABI remembered for [item], with the fallback of Q176 when
     * [PluginCenterItem.abiChoiceRelease] has no package of it; null for "Automatic", which hides the row.
     * zh-CN: 插件信息对话框中的 "所选 ABI" 一行 (P31.3): 为 [item] 记住的 ABI; [PluginCenterItem.abiChoiceRelease] 没有其安装包时为 Q176 的回落说明;
     * "自动" 时为 null, 不显示该行.
     */
    fun chosenText(context: Context, item: PluginCenterItem): String? {
        val deviceAbis = AndroidUtils.deviceFilteredAbiList
        val processAbis = AndroidUtils.processAbiList
        val inProcess = PluginInProcessCatalog.isInProcess(item.packageName, item.source)
        val choice = PluginAbiChoicePolicy.effectiveChoice(PluginAbiChoiceStore.get(item.packageName, deviceAbis), processAbis, deviceAbis, inProcess)
            ?: return null
        return item.abiChoiceRelease?.let { fallbackNotice(context, it) } ?: nameOf(context, choice)
    }

    /**
     * The fallback of Q176 for [release]: the chosen ABI has no package in it, so the automatic one is installed this time;
     * null when nothing fell back.
     * zh-CN: [release] 的 Q176 回落说明: 所选 ABI 在该版本中没有安装包, 本次安装自动挑选的包; 没有回落时为 null.
     */
    fun fallbackNotice(context: Context, release: PluginIndexRelease): String? {
        val missing = release.abiChoiceMissing ?: return null
        val auto = release.packageAt(release.apkUrl)?.let { nameOf(context, PluginAbiChoicePolicy.choiceOf(it)) } ?: context.getString(R.string.text_unknown)
        return context.getString(R.string.text_plugin_abi_choice_fell_back, nameOf(context, missing), auto)
    }

    /**
     * [fallbackNotice] for the update of [item] (the update dialog and "Update all"), when [PluginCenterItem.abiChoiceRelease]
     * is that update. zh-CN: [item] 的更新 (更新对话框与 "全部更新") 的 [fallbackNotice], 仅当 [PluginCenterItem.abiChoiceRelease] 就是该更新时.
     */
    fun updateFallbackNotice(context: Context, item: PluginCenterItem): String? = item.abiChoiceRelease
        ?.takeIf { item.updatableVersionCode != null && it.versionCode == item.updatableVersionCode && it.apkUrl == item.updatableApkUrl }
        ?.let { fallbackNotice(context, it) }

    internal fun textOf(context: Context, entry: PluginAbiChoicePolicy.Entry): CharSequence {
        val name = when (val choice = entry.choice) {
            null -> context.getString(
                R.string.text_plugin_abi_choice_auto,
                entry.asset?.let { nameOf(context, PluginAbiChoicePolicy.choiceOf(it)) } ?: context.getString(R.string.text_unknown),
            )
            else -> entry.labels.fold(nameOf(context, choice)) { text, label -> context.getString(R.string.text_plugin_abi_labeled, text, labelOf(context, label)) }
        }
        val reason = entry.disabledReason?.let { reasonOf(context, it) } ?: return name
        return SpannableStringBuilder(name).append('\n').apply {
            val start = length
            append(reason)
            setSpan(RelativeSizeSpan(0.85F), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun labelOf(context: Context, label: PluginAbiChoicePolicy.Label): String = context.getString(
        when (label) {
            PluginAbiChoicePolicy.Label.RECOMMENDED -> R.string.text_recommended
            PluginAbiChoicePolicy.Label.PROCESS -> R.string.text_plugin_abi_label_process
            PluginAbiChoicePolicy.Label.DEVICE -> R.string.text_plugin_abi_label_device
        },
    )

    private fun reasonOf(context: Context, reason: PluginAbiChoicePolicy.DisabledReason): String = context.getString(
        when (reason) {
            PluginAbiChoicePolicy.DisabledReason.NOT_PROVIDED -> R.string.text_plugin_abi_reason_not_provided
            PluginAbiChoicePolicy.DisabledReason.UNSUPPORTED -> R.string.text_plugin_abi_reason_unsupported
            PluginAbiChoicePolicy.DisabledReason.IN_PROCESS_MISMATCH -> R.string.text_plugin_abi_reason_in_process
        },
    )

    /**
     * Downloads and installs [asset] through the usual checks before a download (a higher AutoJs6 version, page alignment),
     * judged by the chosen package: the selector has already ruled out the ABIs that cannot run, and the release is never a
     * matched lower version ([PluginAbiChoicePolicy.targetRelease]).
     * zh-CN: 经下载前的常规检查 (更高的 AutoJs6 版本, 页对齐) 下载安装 [asset], 按所选安装包判断: 选择器已排除不能运行的 ABI,
     * 且该版本不会是需先卸载的较低配套版本 ([PluginAbiChoicePolicy.targetRelease]).
     */
    private fun install(context: Context, item: PluginCenterItem, asset: PluginIndexReleaseAsset) {
        val checked = item.copy(
            requiresDowngradeReinstall = false,
            supportedAbis = if (asset.isUniversal) listOf(PluginAbiUtils.ABI_UNIVERSAL) else asset.abis,
        )
        PluginInstallCompatibilityPrompt.runBeforeDownload(context, checked, abiChosen = true) { startDownload(context, asset.url, asset.sha256) }
    }

    /**
     * Starts downloading and installing a chosen package; device tests replace it to see the download start without downloading.
     * zh-CN: 开始下载安装所选的安装包; 设备测试替换它, 以便确认下载开始而不真正下载.
     */
    @VisibleForTesting
    internal var startDownload: (context: Context, url: String, sha256: String?) -> Unit = { context, url, sha256 ->
        CoroutineScope(Dispatchers.Main).launch { PluginInstaller.installFromUrlWithPrompt(context, url, sha256) }
    }
}
