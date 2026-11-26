package org.autojs.autojs.ui.explorer

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.model.explorer.ExplorerPage
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.FavoriteAction
import org.autojs.autojs.ui.main.FloatingActionMenu
import org.autojs.autojs.util.WorkingDirectoryUtils
import org.autojs.autojs6.R

/**
 * "Add to favorites" for the current directory (docs/multi-column/ROADMAP.md D5, P7.1), shared by the button of the path
 * menu, the item of the floating action menu and the "More" menu of the favorites page: whether the page can be added or
 * removed (only a plain directory other than the working directory, which the favorites always show first; not a page
 * inside an archive, a privileged page or a page of a plugin), the icon and the texts for that, and the toggle itself.
 *
 * zh-CN: 当前目录的 "添加收藏" (docs/multi-column/ROADMAP.md D5, P7.1), 由路径菜单的按钮, 浮动按钮菜单的菜单项与收藏夹页的 "更多" 菜单
 * 共用: 页面能否加入或取消收藏 (只有工作目录以外的普通目录可以; 工作目录在收藏夹中始终显示在最前; 压缩包内的页面, 特权页面与插件
 * 页面都不可以), 对应的图标与文字, 以及切换操作本身.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
internal object ExplorerFavoriteToggle {

    /** What [page] allows now. zh-CN: [page] 当前可执行的操作. */
    fun actionFor(page: ExplorerPage?): FavoriteAction = ExplorerPathMenuSections.favoriteActionFor(
        pagePath = page?.path,
        plainDirectory = ExplorerRecentRecordPolicy.kindOf(page) == ExplorerRecentRecordPolicy.Kind.DIRECTORY,
        workingDirectory = WorkingDirectoryUtils.path,
        favorites = ExplorerKeys.favorites().entries,
    )

    /**
     * Adds [page] to the favorites or removes it, as [actionFor] allows, and tells the user (through [explorer]); false
     * when it is not available.
     * zh-CN: 按 [actionFor] 把 [page] 加入收藏或取消收藏, 并 (经 [explorer]) 提示用户; 不可用时返回 false.
     */
    fun toggle(explorer: ExplorerView, page: ExplorerPage?): Boolean {
        val path = page?.path ?: return false
        when (actionFor(page)) {
            FavoriteAction.ADD -> explorer.addFavorite(path, directory = true)
            FavoriteAction.REMOVE -> explorer.removeFavorite(path)
            FavoriteAction.UNAVAILABLE -> return false
        }
        return true
    }

    /**
     * Shows the "Add to favorites" item of the floating action menu for [page] (before the menu expands): "Remove from
     * favorites" once added, dimmed where [page] cannot be added.
     * zh-CN: 按 [page] 显示浮动按钮菜单的 "添加收藏" 项 (在菜单展开前): 已收藏时为 "取消收藏", [page] 不可收藏时变暗.
     */
    fun showOn(menu: FloatingActionMenu, page: ExplorerPage?) {
        val action = actionFor(page)
        menu.setItem(FloatingActionMenu.ITEM_FAVORITE, iconOf(action), labelOf(action), action != FavoriteAction.UNAVAILABLE)
    }

    /** An outlined star with a plus, or a filled one with a minus. zh-CN: 带加号的空心星, 或带减号的实心星. */
    @DrawableRes
    fun iconOf(action: FavoriteAction): Int =
        if (action == FavoriteAction.REMOVE) R.drawable.ic_explorer_favorite_remove else R.drawable.ic_explorer_favorite_add

    /** The visible text: "Add to favorites" or "Remove from favorites". zh-CN: 可见文字: "添加收藏" 或 "取消收藏". */
    @StringRes
    fun labelOf(action: FavoriteAction): Int =
        if (action == FavoriteAction.REMOVE) R.string.text_remove_from_favorites else R.string.text_add_to_favorites

    /**
     * The shorter text under the button of the path menu, at most two lines in about 70 dp in every language.
     * zh-CN: 路径菜单按钮下方较短的文字, 在每种语言中都能在约 70 dp 宽度内排成不超过两行.
     */
    @StringRes
    fun navigationLabelOf(action: FavoriteAction): Int =
        if (action == FavoriteAction.REMOVE) R.string.text_explorer_nav_remove_favorite else R.string.text_explorer_nav_add_favorite

    /**
     * The full name for TalkBack: "Add current directory to favorites" or "Remove current directory from favorites".
     * zh-CN: TalkBack 朗读的完整名称: "收藏当前目录" 或 "取消收藏当前目录".
     */
    @StringRes
    fun descriptionOf(action: FavoriteAction): Int =
        if (action == FavoriteAction.REMOVE) R.string.text_explorer_unfavorite_current else R.string.text_explorer_favorite_current
}
