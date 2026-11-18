package org.autojs.autojs.core.plugin.center

import androidx.annotation.StringRes
import org.autojs.autojs.core.plugin.center.PluginCenterRowDownloadPolicy.Button
import org.autojs.autojs6.R

/**
 * The entries of an update in a Plugin Center row (docs/plugin-center/ROADMAP.md appendix A Q92, T49): while an installed
 * plugin has an update, the "Update" button (when it fits on the line of the new version), the two version lines, the
 * "Updatable" badge at the top right (not in a narrow cell) and the "Update" item of "More" (after Settings, before
 * Details) all run the row callback of the button, which acts on the download state at tap time (D7). They follow the
 * state the button shows: "Update" (idle, paused or failed; a failure shows its details), "Cancel download" (queued,
 * checking or downloading), "Install" (downloaded), and "Installing" while the installation runs, when none of them can
 * be tapped. A downgrade says "Reinstall" instead of "Update" and "Install" (P3.5). A narrow cell also moves its main
 * action into "More" ([installLabelOf] for a plugin that is not installed).
 *
 * zh-CN: 插件中心列表行中更新的入口 (docs/plugin-center/ROADMAP.md 附录 A Q92, T49): 已安装插件有更新时, "更新" 按钮 (放得进新版本行时),
 * 新旧版本两行, 右上角的 "可更新" 提示 (窄单元格中没有) 与 "更多" 菜单中的 "更新" 项 (在 "设置" 之后, "详情" 之前) 都执行该按钮的行回调,
 * 按点按时的下载状态执行 (D7). 它们跟随按钮显示的状态: "更新" (空闲, 暂停或失败; 失败时显示详情), "取消下载" (排队, 校验或下载中), "安装"
 * (已下载), 安装进行中为 "安装中", 此时都不可点. 降级时 "更新" 与 "安装" 改为 "重新安装" (P3.5). 窄单元格还把主操作移入 "更多" (未安装插件的
 * 项见 [installLabelOf]).
 *
 * Created by Claude (Opus 5.5) on Nov 18, 2026.
 */
internal object PluginCenterRowUpdateEntries {

    /** Whether the row has the update entries. zh-CN: 行是否有更新入口. */
    fun applies(item: PluginCenterItem): Boolean = item.isInstalled && item.isUpdatable

    /** What the "Update" button says for [button]. zh-CN: "更新" 按钮在 [button] 状态下的文字. */
    @StringRes
    fun labelOf(item: PluginCenterItem, button: Button): Int = when (button) {
        Button.CANCEL -> R.string.dialog_button_cancel_download
        // A downloaded downgrade still uninstalls first (P3.5). zh-CN: 已下载的降级仍需先卸载 (P3.5).
        Button.INSTALL -> if (item.requiresDowngradeReinstall) R.string.text_reinstall else R.string.text_install
        Button.INSTALLING -> R.string.text_plugin_download_installing
        Button.DOWNLOAD, Button.FAILURE -> if (item.requiresDowngradeReinstall) R.string.text_reinstall else R.string.text_update
    }

    /**
     * What the "Update" item of "More" and the accessibility action of the other entries say: the button's text, but
     * "Cancel download" in full (the button says only "Cancel" in some languages).
     * zh-CN: "更多" 中的 "更新" 项与其他入口的无障碍操作名称: 同按钮文字, 但 "取消下载" 写完整 (部分语言的按钮只写 "取消").
     */
    @StringRes
    fun actionLabelOf(item: PluginCenterItem, button: Button): Int =
        if (button == Button.CANCEL) R.string.text_cancel_download else labelOf(item, button)

    /**
     * What the item of "More" that stands for the download button of a narrow cell (a plugin that is not installed) says.
     * zh-CN: 窄单元格中代替下载按钮的 "更多" 菜单项 (未安装插件) 的文字.
     */
    @StringRes
    fun installLabelOf(button: Button): Int = when (button) {
        Button.DOWNLOAD, Button.INSTALL -> R.string.text_install
        Button.CANCEL -> R.string.text_cancel_download
        Button.INSTALLING -> R.string.text_plugin_download_installing
        Button.FAILURE -> R.string.text_plugin_download_failed_show_reason
    }

    /** Whether a tap does something now. zh-CN: 当前点按是否有效. */
    fun enabled(button: Button): Boolean = button != Button.INSTALLING
}
