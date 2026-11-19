package org.autojs.autojs.core.plugin.center

import android.content.Context
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.plugin.nativealign.NativePageSize
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs6.R

object PluginNativeAlignmentPrompt {
    /**
     * [onCancel] runs when the user cancels the prompt, so a batch can go on with the next plugin (plugin-center P25).
     * zh-CN: 用户取消提示时执行 [onCancel], 以便批量操作继续处理下一个插件 (plugin-center P25).
     */
    fun runBeforeAction(context: Context, item: PluginCenterItem, download: Boolean, onCancel: () -> Unit = {}, onContinue: () -> Unit) {
        val alignment = if (download && item.isUpdatable) item.updatableNativePageAlignment else item.nativePageAlignment
        if (!PluginNativeAlignmentPolicy.needsWarning(alignment, NativePageSize.current())) {
            onContinue()
            return
        }
        MaterialDialog.Builder(context)
            .title(R.string.text_prompt)
            .content(context.getString(R.string.prompt_plugin_native_page_alignment, item.title))
            .negativeText(R.string.dialog_button_cancel)
            .positiveText(R.string.dialog_button_continue)
            .onPositive { _, _ -> onContinue() }
            .onNegative { _, _ -> onCancel() }
            .cancelListener { onCancel() }
            .showAdaptive()
    }
}
