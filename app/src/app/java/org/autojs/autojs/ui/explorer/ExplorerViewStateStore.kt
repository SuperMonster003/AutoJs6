package org.autojs.autojs.ui.explorer

import org.autojs.autojs.core.pref.SettingsJson
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.core.pref.store.SettingsStores
import org.autojs.autojs.core.pref.store.set

/**
 * A page of the file manager: [scrollPosition] is the first visible row, [scrollOffset] its top from the top of the list in
 * pixels, negative when it is partly out of sight (docs/multi-column/ROADMAP.md P10.1).
 * zh-CN: 文件管理器的一个页面: [scrollPosition] 为首个可见行, [scrollOffset] 为其顶部距列表顶部的像素, 部分移出可见区域时为负值
 * (docs/multi-column/ROADMAP.md P10.1).
 */
internal data class ExplorerStoredPageState(
    val path: String,
    val scrollPosition: Int,
    val directoriesCollapsed: Boolean,
    val filesCollapsed: Boolean,
    val scrollOffset: Int = 0,
)

internal data class ExplorerStoredViewState(
    val currentPath: String?,
    val rootPath: String?,
    val history: List<ExplorerStoredPageState>,
)

/**
 * Typed persistence boundary for Explorer navigation and scroll state.
 * The keys are declared in [MiscStateKeys] (docs/settings/ROADMAP.md P4.2, names unchanged by R1).
 *
 * The functions take the index of a pane of the main file page (docs/multi-column/ROADMAP.md P5.1): pane 0 keeps the four
 * keys of before and the page it shows in [MiscStateKeys.EXPLORER_VIEW_PAGE] (P10.1), panes 1 and up share
 * [MiscStateKeys.EXPLORER_VIEW_PANES].
 * zh-CN: 各函数接受主界面文件页的栏序号 (docs/multi-column/ROADMAP.md P5.1): 第 0 栏沿用原来的 4 个键, 其当前页面存于
 * [MiscStateKeys.EXPLORER_VIEW_PAGE] (P10.1), 第 1 栏起共用 [MiscStateKeys.EXPLORER_VIEW_PANES].
 */
internal object ExplorerViewStateStore {

    /**
     * Stores the page a pane shows: where its list is and which categories are collapsed.
     * zh-CN: 存储一栏当前显示的页面: 列表所在的位置与收起的分类.
     */
    fun savePage(page: ExplorerStoredPageState, pane: Int = 0) {
        if (pane != 0) {
            updatePane(pane) { it[PANE_PAGE] = encodePageState(page) }
            return
        }
        SettingsStores.default.edit {
            this[MiscStateKeys.EXPLORER_VIEW_PAGE] = encodePageState(page)
            this[MiscStateKeys.EXPLORER_VIEW_PAGE_STATE] = page.scrollPosition
        }
    }

    /**
     * The page stored for the directory the pane was in, or null; for pane 0 also what a version before the page object
     * stored, the first row alone.
     * zh-CN: 该栏所在目录存储的页面, 没有时为 null; 第 0 栏也读取页面对象出现之前的版本所存的内容, 即只有首行.
     */
    fun restorePage(pane: Int = 0): ExplorerStoredPageState? {
        val current = restoreExplorer(pane).currentPath ?: return null
        val page = decodePageState(if (pane == 0) MiscStateKeys.EXPLORER_VIEW_PAGE.storedOrNull() else paneState(pane)?.get(PANE_PAGE))
        if (page != null && page.path == current) return page
        if (pane != 0) return null
        val scrollPosition = MiscStateKeys.EXPLORER_VIEW_PAGE_STATE.get().takeIf { it > 0 } ?: return null
        return ExplorerStoredPageState(current, scrollPosition, directoriesCollapsed = false, filesCollapsed = false)
    }

    fun saveExplorer(
        currentPath: String,
        rootPath: String,
        history: List<ExplorerStoredPageState>,
        pane: Int = 0,
    ) {
        if (pane != 0) {
            updatePane(pane) {
                it[PANE_CURRENT] = currentPath
                it[PANE_ROOT] = rootPath
                it[PANE_HISTORY] = history.map(::encodePageState)
            }
            return
        }
        SettingsStores.default.edit {
            this[MiscStateKeys.EXPLORER_VIEW_CURRENT] = currentPath
            this[MiscStateKeys.EXPLORER_VIEW_ROOT] = rootPath
            this[MiscStateKeys.EXPLORER_VIEW_HISTORY] = history.map(::encodePageState)
        }
    }

    fun restoreExplorer(pane: Int = 0): ExplorerStoredViewState {
        if (pane != 0) {
            val state = paneState(pane)
            return ExplorerStoredViewState(
                currentPath = (state?.get(PANE_CURRENT) as? String)?.takeIf { it.isNotEmpty() },
                rootPath = (state?.get(PANE_ROOT) as? String)?.takeIf { it.isNotEmpty() },
                history = (state?.get(PANE_HISTORY) as? List<*>)?.mapNotNull(::decodePageState).orEmpty(),
            )
        }
        return ExplorerStoredViewState(
            currentPath = MiscStateKeys.EXPLORER_VIEW_CURRENT.storedOrNull(),
            rootPath = MiscStateKeys.EXPLORER_VIEW_ROOT.storedOrNull(),
            history = MiscStateKeys.EXPLORER_VIEW_HISTORY.get().mapNotNull(::decodePageState),
        )
    }

    /**
     * Whether pane [pane] (1 and up) has a stored directory, so that it opens there when the page is recreated.
     * zh-CN: 第 [pane] 栏 (1 起) 是否存有目录, 页面重建时据此回到该目录.
     */
    fun hasPaneState(pane: Int): Boolean = pane > 0 && !(paneState(pane)?.get(PANE_CURRENT) as? String).isNullOrEmpty()

    /**
     * Drops the state of pane [fromPane] and every later one (1 and up), when the page shows fewer panes (P5.1).
     * zh-CN: 删除第 [fromPane] 栏 (1 起) 及之后各栏的状态, 页面栏数减少时调用 (P5.1).
     */
    fun clearPanes(fromPane: Int) {
        val kept = fromPane.coerceAtLeast(1) - 1
        val panes = MiscStateKeys.EXPLORER_VIEW_PANES.get()
        if (panes.size <= kept) return
        if (kept == 0) SettingsStores.default.edit { remove(MiscStateKeys.EXPLORER_VIEW_PANES.name) }
        else MiscStateKeys.EXPLORER_VIEW_PANES.set(panes.take(kept))
    }

    /**
     * The last directory of each pane from pane 1 on (docs/multi-column/ROADMAP.md P5.4): item i belongs to pane i + 1,
     * "" for a pane without one. Unlike the state above, a cold start does not clear it ([clear]).
     * zh-CN: 第 1 栏起各栏上次的目录 (docs/multi-column/ROADMAP.md P5.4): 第 i 项属于第 i + 1 栏, 没有的栏为 "". 与上面的状态不同,
     * 冷启动不清除 ([clear]).
     */
    fun lastPaneDirectories(): List<String> = try {
        MiscStateKeys.EXPLORER_VIEW_PANE_LAST_DIRECTORIES.get()
    } catch (_: ClassCastException) {
        emptyList()
    }

    /**
     * Remembers [path] as the last directory of pane [pane] (1 and up; pane 0 opens the working directory anyway).
     * zh-CN: 把 [path] 记作第 [pane] 栏 (1 起; 第 0 栏总是打开工作目录) 上次的目录.
     */
    fun recordPaneDirectory(pane: Int, path: String) {
        if (pane < 1 || path.isEmpty()) return
        val directories = lastPaneDirectories()
        val updated = ExplorerPaneStartDirectory.withDirectory(directories, pane, path)
        if (updated != directories) MiscStateKeys.EXPLORER_VIEW_PANE_LAST_DIRECTORIES.set(updated)
    }

    fun clear() {
        SettingsStores.default.edit {
            remove(MiscStateKeys.EXPLORER_VIEW_PAGE_STATE.name)
            remove(MiscStateKeys.EXPLORER_VIEW_PAGE.name)
            remove(MiscStateKeys.EXPLORER_VIEW_CURRENT.name)
            remove(MiscStateKeys.EXPLORER_VIEW_ROOT.name)
            remove(MiscStateKeys.EXPLORER_VIEW_HISTORY.name)
            remove(MiscStateKeys.EXPLORER_VIEW_PANES.name)
        }
    }

    private fun paneState(pane: Int): Map<*, *>? = MiscStateKeys.EXPLORER_VIEW_PANES.get().getOrNull(pane - 1) as? Map<*, *>

    private fun updatePane(pane: Int, update: (MutableMap<String, Any?>) -> Unit) {
        val panes = MiscStateKeys.EXPLORER_VIEW_PANES.get().toMutableList()
        while (panes.size < pane) panes += emptyMap<String, Any?>()
        val state = LinkedHashMap<String, Any?>()
        (panes[pane - 1] as? Map<*, *>)?.forEach { (key, value) -> if (key is String) state[key] = value }
        update(state)
        panes[pane - 1] = state
        MiscStateKeys.EXPLORER_VIEW_PANES.set(panes)
    }

    fun prefKey(key: String): String = ExplorerView::class.java.simpleName + '.' + key

    /**
     * A page as a JSON object (docs/settings/ROADMAP.md appendix C Q40); [decodePageState] also reads the comma
     * separated text ("path,scroll,directories collapsed,files collapsed") that older versions wrote.
     * zh-CN: 以 JSON 对象表示的页面 (附录 C Q40); [decodePageState] 也读取旧版本写入的逗号拼接文本.
     */
    internal fun encodePageState(state: ExplorerStoredPageState): Map<String, Any?> = linkedMapOf<String, Any?>(
        "path" to state.path,
        "scrollPosition" to state.scrollPosition,
        "directoriesCollapsed" to state.directoriesCollapsed,
        "filesCollapsed" to state.filesCollapsed,
    ).also { if (state.scrollOffset != 0) it["scrollOffset"] = state.scrollOffset }

    internal fun decodePageState(value: Any?): ExplorerStoredPageState? = when (value) {
        is Map<*, *> -> {
            val path = value["path"] as? String
            val scrollPosition = SettingsJson.toInt(value["scrollPosition"])
            val directoriesCollapsed = value["directoriesCollapsed"] as? Boolean
            val filesCollapsed = value["filesCollapsed"] as? Boolean
            if (path.isNullOrEmpty() || scrollPosition == null || directoriesCollapsed == null || filesCollapsed == null) null
            else ExplorerStoredPageState(path, scrollPosition, directoriesCollapsed, filesCollapsed, SettingsJson.toInt(value["scrollOffset"]) ?: 0)
        }
        is String -> decodeLegacyPageState(value)
        else -> null
    }

    private fun decodeLegacyPageState(value: String): ExplorerStoredPageState? {
        val fields = value.split(',')
        if (fields.size < PAGE_STATE_FIELD_COUNT) return null
        val path = fields.dropLast(PAGE_STATE_FIELD_COUNT - 1).joinToString(",")
        val scrollPosition = fields[fields.lastIndex - 2].toIntOrNull() ?: return null
        val directoriesCollapsed = fields[fields.lastIndex - 1].toBooleanStrictOrNull() ?: return null
        val filesCollapsed = fields.last().toBooleanStrictOrNull() ?: return null
        if (path.isEmpty()) return null
        return ExplorerStoredPageState(path, scrollPosition, directoriesCollapsed, filesCollapsed)
    }

    private const val PAGE_STATE_FIELD_COUNT = 4

    private const val PANE_CURRENT = "current"
    private const val PANE_ROOT = "root"
    private const val PANE_HISTORY = "history"
    private const val PANE_PAGE = "page"
}
