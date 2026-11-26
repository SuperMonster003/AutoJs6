package org.autojs.autojs.core.plugin.center

import android.content.Context
import org.autojs.autojs.core.pref.StateKey
import org.autojs.autojs.core.pref.keys.DialogStateKeys
import org.autojs.autojs.ui.common.NotAskAgainDialog
import org.autojs.autojs.util.AndroidUtils
import org.autojs.autojs.util.DialogUtils.buildAndShowAdaptiveOrNull
import org.autojs.autojs6.R

/**
 * Created by JetBrains AI Assistant (GPT-5.3-Codex (xhigh)) on Mar 27, 2026.
 */
object PluginAbiCompatibilityPrompt {

    /**
     * [onCancel] runs when the user cancels a prompt, so a batch can go on with the next plugin (plugin-center P25).
     * zh-CN: 用户取消提示时执行 [onCancel], 以便批量操作继续处理下一个插件 (plugin-center P25).
     */
    fun runBeforeDownload(
        context: Context,
        item: PluginCenterItem,
        onCancel: () -> Unit = {},
        onContinue: () -> Unit,
    ) {
        runBeforeAction(
            context = context,
            item = item,
            remindKey = DialogStateKeys.PLUGIN_ABI_MISMATCH_DOWNLOAD_PROMPT,
            contentRes = R.string.prompt_plugin_abi_mismatch_before_download,
            inProcessContentRes = R.string.prompt_plugin_abi_mismatch_in_process_before_download,
            onCancel = onCancel,
            onContinue = onContinue,
        )
    }

    fun runBeforeEnable(
        context: Context,
        item: PluginCenterItem,
        onCancel: () -> Unit = {},
        onContinue: () -> Unit,
    ) {
        PluginNativeAlignmentPrompt.runBeforeAction(context, item, download = false, onCancel = onCancel) {
            runBeforeAction(
                context = context,
                item = item,
                remindKey = DialogStateKeys.PLUGIN_ABI_MISMATCH_ENABLE_PROMPT,
                contentRes = R.string.prompt_plugin_abi_mismatch_before_enable,
                inProcessContentRes = R.string.prompt_plugin_abi_mismatch_in_process_before_enable,
                onCancel = onCancel,
                onContinue = onContinue,
            )
        }
    }

    private fun runBeforeAction(
        context: Context,
        item: PluginCenterItem,
        remindKey: StateKey<Boolean>,
        contentRes: Int,
        inProcessContentRes: Int,
        onCancel: () -> Unit,
        onContinue: () -> Unit,
    ) {
        val resolvedSupportedAbis = resolveSupportedAbisForPrompt(item)
        // A plugin loaded into the AutoJs6 process is judged by, and the prompt shows, the ABI of the AutoJs6 process
        // (docs/feedback-680/ROADMAP.md P31.4, Q177); an unknown process ABI falls back to the device ABIs.
        // zh-CN: 加载进 AutoJs6 进程的插件按 AutoJs6 进程的 ABI 判断, 提示中也显示它 (docs/feedback-680/ROADMAP.md P31.4, Q177);
        // 进程的 ABI 未知时回到设备 ABI.
        val processAbis = AndroidUtils.processAbiList
        val inProcess = PluginInProcessCatalog.isInProcess(item.packageName, item.source) && processAbis.isNotEmpty()
        if (!PluginAbiUtils.hasMismatchWithDevice(resolvedSupportedAbis, processAbis = processAbis, inProcess = inProcess)) {
            onContinue()
            return
        }
        val pluginAbiText = PluginAbiUtils.formatSupportedAbisForDisplay(
            resolvedSupportedAbis,
            context.getString(R.string.text_unknown),
            context.getString(R.string.text_all),
        )
        val ownAbiText = PluginAbiUtils.formatAbiListOrFallback(
            if (inProcess) processAbis else AndroidUtils.deviceFilteredAbiList,
            context.getString(R.string.text_none),
        )
        val content = context.getString(if (inProcess) inProcessContentRes else contentRes, pluginAbiText, ownAbiText)
        buildAndShowAdaptiveOrNull {
            NotAskAgainDialog.Builder(context, remindKey).apply {
                title(R.string.text_prompt)
                content(content)
                positiveText(R.string.dialog_button_continue)
                positiveColorRes(R.color.dialog_button_not_recommended)
                onPositive { _, _ -> onContinue() }
                negativeText(R.string.dialog_button_cancel)
                negativeColorRes(R.color.dialog_button_default)
                onNegative { _, _ -> onCancel() }
                cancelable(false)
            }.build()
        } ?: onContinue()
    }

    private fun resolveSupportedAbisForPrompt(item: PluginCenterItem): List<String>? {
        item.supportedAbis?.let { return it }
        val parsed = linkedSetOf<String>()
        listOfNotNull(item.updatableApkUrl, item.installableApkUrl).forEach { url ->
            val fromUrl = PluginAbiUtils.parseSupportedAbisFromText(url)
                .filterNot { it == PluginAbiUtils.ABI_UNIVERSAL }
            parsed += fromUrl
        }
        return parsed.takeIf { it.isNotEmpty() }?.let { PluginAbiUtils.normalizeAbiList(it) }
    }
}
