package org.autojs.autojs.ui.explorer

import org.autojs.autojs.core.plugin.explorer.ExplorerSurface
import org.autojs.autojs.core.plugin.explorer.ResolvedExplorerAction
import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerFileItem
import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerItem
import org.autojs.autojs.model.explorer.ExplorerItem
import org.autojs.autojs.model.explorer.PrivilegedExplorerItem
import org.autojs.plugin.explorer.api.ExplorerActionValues

/** Immutable presentation state for the action strip of one Explorer file row. */
internal data class ExplorerItemActionState(
    val primaryAction: ExplorerPrimaryAction?,
    val pluginPrimaryAction: ResolvedExplorerAction?,
    val editVisible: Boolean,
    val runVisible: Boolean,
    val runAsMedia: Boolean,
    val installVisible: Boolean,
    val infoVisible: Boolean,
)

/**
 * Resolves file capabilities into a row presentation without touching Android views.
 *
 * Plugin discovery stays outside this policy because it can perform IPC. Once discovery has
 * completed, all precedence and icon-density rules are decided in one deterministic place.
 */
internal object ExplorerItemActionPolicy {

    /**
     * Whether a click on [item] shows the host information instead of opening it: package files, images and audio / video
     * on the main file page. Their viewer or player stays on the row buttons ("View", "Play") and plugin actions stay in the
     * file menu (maintainer, 2026-11-19). Playlists and cue sheets are text the host edits, without an information row
     * button, and keep their click.
     * zh-CN: 单击 [item] 是否显示宿主的信息而不打开它: 主界面文件页中的软件包, 图片与音视频. 查看器或播放器留在行内按钮 ("查看",
     * "播放") 上, 插件动作留在文件菜单中 (维护者, 2026-11-19). 播放列表与 CUE 表单是宿主可编辑的文本, 行内没有 "信息" 按钮,
     * 单击行为不变.
     */
    fun opensInformationOnClick(item: ExplorerItem, surface: ExplorerSurface): Boolean =
        surface == ExplorerSurface.MAIN_FILES &&
            item !is PrivilegedExplorerItem &&
            item !is ArchiveExplorerItem &&
            (
                item.isInstallable ||
                    item.type.isImageFile() ||
                    ((item.isMediaMenu || item.isMediaPlayable) && !item.isTextEditable)
                )

    fun resolve(
        item: ExplorerItem,
        pluginPrimaryAction: ResolvedExplorerAction?,
    ): ExplorerItemActionState {
        if (item is PrivilegedExplorerItem) {
            return ExplorerItemActionState(null, null, false, false, false, false, false)
        }
        val primaryAction = when (item) {
            is ArchiveExplorerFileItem -> ExplorerPrimaryActionResolver
                .resolve(item.type)
                ?.takeIf { item.canOpenEntry }
            is ArchiveExplorerItem -> null
            else -> ExplorerPrimaryActionResolver.resolve(item.type)
        }
        // A plugin action fills the primary button only behind a host icon: the viewer, player or previewer the type
        // already shows, or the eye of an archive the host browses. Any other plugin action stays in the file menu, so
        // no row shows a generic plugin icon (maintainer, 2026-11-19).
        // zh-CN: 插件动作只在宿主图标背后占用主按钮: 该类型本就显示的查看 / 播放 / 预览按钮, 或宿主浏览压缩包的 "查看" 按钮.
        // 其他插件动作只留在文件菜单中, 任何文件行都不显示通用的插件图标 (维护者, 2026-11-19).
        val effectivePluginAction = pluginPrimaryAction
            ?.takeUnless { item is ArchiveExplorerItem }
            ?.takeIf { action ->
                if (action.descriptor.presentation == ExplorerActionValues.PRESENTATION_HOST_EXPLORER) {
                    !item.isInstallable && !ExplorerPrimaryActionResolver.usesPlaylistPlayButton(item.type)
                } else {
                    primaryAction != null
                }
            }
        val hasPrimaryAction = primaryAction != null || effectivePluginAction != null
        // An image shows "Edit" (with other apps) beside "View"; a click shows its information (maintainer, 2026-11-19).
        // zh-CN: 图片在 "查看" 旁显示 "编辑" (使用其他应用), 单击显示其信息 (维护者, 2026-11-19).
        val editVisible = item.isTextEditable || item.isExternalEditable
        val runAsMedia = !item.isExecutable && item.isMediaPlayable && primaryAction == null
        val runVisible = item.isExecutable || runAsMedia
        val installVisible = item.isInstallable
        val alreadyHasTwoImportantIcons = listOf(
            hasPrimaryAction,
            editVisible,
            runVisible,
            installVisible,
        ).count { it } >= 2
        val infoVisible = effectivePluginAction?.descriptor?.presentation ==
            ExplorerActionValues.PRESENTATION_HOST_EXPLORER || (item.type.isImageFile() && !editVisible) ||
            (!alreadyHasTwoImportantIcons && (item.isInstallable || item.isMediaMenu || item.isMediaPlayable))

        return ExplorerItemActionState(
            primaryAction = primaryAction,
            pluginPrimaryAction = effectivePluginAction,
            editVisible = editVisible,
            runVisible = runVisible,
            runAsMedia = runAsMedia,
            installVisible = installVisible,
            infoVisible = infoVisible,
        )
    }
}
