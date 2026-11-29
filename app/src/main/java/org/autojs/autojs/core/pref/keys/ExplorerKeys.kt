package org.autojs.autojs.core.pref.keys

import org.autojs.autojs.core.pref.DeploymentKind
import org.autojs.autojs.core.pref.PrefKey
import org.autojs.autojs.core.pref.RegisteredName
import org.autojs.autojs.core.pref.SettingCategory.Companion.EXPLORER
import org.autojs.autojs.core.pref.SettingDefault
import org.autojs.autojs.core.pref.SettingKey
import org.autojs.autojs.core.pref.SettingType
import org.autojs.autojs.core.pref.SettingsDomain
import org.autojs.autojs.core.pref.SettingsJson
import org.autojs.autojs.model.explorer.ExplorerFavoriteList
import org.autojs.autojs.model.explorer.ExplorerRecentList
import org.autojs.autojs.model.explorer.ExplorerShortcutClickAction
import org.autojs.autojs.runtime.api.modules.files.BatchRenameJournalLimits
import org.autojs.autojs.ui.explorer.ExplorerMenuCustomization
import org.autojs.autojs.ui.widget.MultiColumnPolicy
import org.autojs.autojs.ui.widget.MultiColumnStore
import org.autojs.autojs.util.EnvironmentUtils
import org.autojs.autojs.util.WorkingDirectoryPathPolicy
import org.autojs.autojs6.R

/**
 * Settings > File manager (docs/settings/ROADMAP.md P2.2, appendix A.1 `explorer`): the working directory (an import
 * whose directory does not exist offers the "create working directory" deployment item, D20 / appendix C Q1), hidden
 * files, file extensions, the playback history switch, the default prefix of new files and the retention of batch
 * rename history (the readers of the former `BatchRenameHistoryPrefs`, T17). The favorites, the recent items and the
 * switch "Record recent items" of the path menu (docs/explorer/ROADMAP.md D4 / D9, T5 / T6) and the column settings
 * of the file list for portrait and landscape (D13 / T17) are settings of this category as well, so they are exported
 * with it.
 *
 * zh-CN: 设置 > 文件管理器 (ROADMAP P2.2, 附录 A.1 `explorer`): 工作目录 (导入时目录不存在则提出部署项 "创建工作目录", D20 / 附录 C
 * Q1), 隐藏文件, 文件扩展名, 回放历史开关, 新文件默认前缀, 批量重命名历史保留批数 (原 `BatchRenameHistoryPrefs` 的读取函数, T17).
 * 路径菜单的收藏, 最近访问与开关 "记录最近访问" (docs/explorer/ROADMAP.md D4 / D9, T5 / T6), 以及文件列表的竖屏 / 横屏列数设置
 * (D13 / T17) 也属于本分类, 随分类导出.
 */
object ExplorerKeys : SettingsDomain {

    private val HIDDEN_FILES_VALUES = intArrayOf(
        R.string.key_hidden_files_not_show,
        R.string.key_hidden_files_show,
    )

    private val FILE_EXTENSIONS_VALUES = intArrayOf(
        R.string.key_file_extensions_not_show,
        R.string.key_file_extensions_show_all,
        R.string.key_file_extensions_show_all_but_executable,
    )

    // The choices of the column settings by index: 0 = auto, then 1 to 16 columns (docs/explorer/ROADMAP.md D13; up to 16
    // since docs/multi-column/ROADMAP.md P1.2, the dialogs offer what the display holds, D1 / T1).
    // zh-CN: 列数设置的候选项, 下标即取值: 0 = 自动, 其后为 1 到 16 列 (docs/explorer/ROADMAP.md D13; docs/multi-column/ROADMAP.md
    // P1.2 起最多 16, 对话框只提供显示屏能容纳的列数, D1 / T1).
    private val EXPLORER_COLUMNS_VALUES = intArrayOf(
        R.string.key_explorer_columns_auto,
        R.string.key_explorer_columns_1,
        R.string.key_explorer_columns_2,
        R.string.key_explorer_columns_3,
        R.string.key_explorer_columns_4,
        R.string.key_explorer_columns_5,
        R.string.key_explorer_columns_6,
        R.string.key_explorer_columns_7,
        R.string.key_explorer_columns_8,
        R.string.key_explorer_columns_9,
        R.string.key_explorer_columns_10,
        R.string.key_explorer_columns_11,
        R.string.key_explorer_columns_12,
        R.string.key_explorer_columns_13,
        R.string.key_explorer_columns_14,
        R.string.key_explorer_columns_15,
        R.string.key_explorer_columns_16,
    )

    // The choices of the tap action of the favorites and the recent items in the order of ExplorerShortcutClickAction
    // (docs/explorer/ROADMAP.md D17 / T21).
    // zh-CN: 收藏夹与最近访问点按行为的候选项, 顺序与 ExplorerShortcutClickAction 一致 (docs/explorer/ROADMAP.md D17 / T21).
    private val EXPLORER_SHORTCUT_CLICK_ACTION_VALUES = intArrayOf(
        R.string.key_explorer_shortcut_click_action_ask,
        R.string.key_explorer_shortcut_click_action_default,
        R.string.key_explorer_shortcut_click_action_locate,
    )

    /**
     * The stored working directory: a path relative to the external storage or an encoded absolute path
     * (`WorkingDirectoryPathPolicy`); the default is the directory name of the current language. On first launch
     * `WorkingDirectoryUtils.determineIfNeeded` picks the newest non-empty default directory.
     * zh-CN: 存储的工作目录: 相对外部存储的路径或编码后的绝对路径; 默认值为当前语言的目录名. 首次启动时由
     * `WorkingDirectoryUtils.determineIfNeeded` 选择最近修改的非空默认目录.
     */
    @JvmField
    val WORKING_DIRECTORY = SettingKey.Str(
        R.string.key_working_directory, EXPLORER,
        stringResource(R.string.default_value_working_directory, "default_value_working_directory"),
        deployment = DeploymentKind.CREATE_DIRECTORY,
    )

    @JvmField
    val HIDDEN_FILES = SettingKey.Enum(
        R.string.key_hidden_files, EXPLORER, keyChoices(*HIDDEN_FILES_VALUES),
        keyResource(R.string.default_key_hidden_files, "default_key_hidden_files"),
    )

    @JvmField
    val FILE_EXTENSIONS = SettingKey.Enum(
        R.string.key_file_extensions, EXPLORER, keyChoices(*FILE_EXTENSIONS_VALUES),
        keyResource(R.string.default_key_file_extensions, "default_key_file_extensions"),
    )

    @JvmField
    val EXPLORER_PLAYBACK_HISTORY = SettingKey.Bool(
        R.string.key_explorer_playback_history, EXPLORER,
        boolResource(R.bool.pref_explorer_playback_history, "pref_explorer_playback_history"),
    )

    /** Index of the default prefix in the new file dialog (`ScriptOperations`). */
    @JvmField
    val EXPLORER_FILE_DEFAULT_PREFIX = SettingKey.Int(R.string.key_explorer_file_default_prefix, EXPLORER, SettingDefault.of(0))

    /** Batches of rename history kept for scripts and for each plugin, one of `BatchRenameJournalLimits.RETENTION_CHOICES`. */
    @JvmField
    val BATCH_RENAME_HISTORY_RETENTION = SettingKey.Int(R.string.key_batch_rename_history_retention, EXPLORER, SettingDefault.of(BatchRenameJournalLimits.MAX_BATCHES))

    // The sort order of the file manager, named by the class `ExplorerItemManager.SortConfig` (P4.2, appendix C Q18);
    // sort types are the `ExplorerItemManager.SORT_TYPE_*` values (0x10 = by name).
    // zh-CN: 文件管理器的排序方式, 以类 `ExplorerItemManager.SortConfig` 命名 (P4.2, 附录 C Q18); 排序类型为 `ExplorerItemManager.SORT_TYPE_*` 的值 (0x10 = 按名称).

    @JvmField
    val EXPLORER_FILE_SORT_TYPE = SettingKey.Int(name = "org.autojs.autojs.ui.viewmodel.ExplorerItemManager\$SortConfig.file_sort_type", category = EXPLORER, default = SettingDefault.of(0x10))

    @JvmField
    val EXPLORER_DIR_SORT_TYPE = SettingKey.Int(name = "org.autojs.autojs.ui.viewmodel.ExplorerItemManager\$SortConfig.dir_sort_type", category = EXPLORER, default = SettingDefault.of(0x10))

    @JvmField
    val EXPLORER_FILE_ASCENDING = SettingKey.Bool(name = "org.autojs.autojs.ui.viewmodel.ExplorerItemManager\$SortConfig.file_ascending", category = EXPLORER, default = SettingDefault.of(true))

    @JvmField
    val EXPLORER_DIR_ASCENDING = SettingKey.Bool(name = "org.autojs.autojs.ui.viewmodel.ExplorerItemManager\$SortConfig.dir_ascending", category = EXPLORER, default = SettingDefault.of(true))

    // The favorites and the recent items of the path menu (docs/explorer/ROADMAP.md P2.1, T5 / T6). The lists are read
    // and changed through favorites() / editFavorites() and recentItems() / editRecentItems() below.
    // zh-CN: 路径菜单的收藏与最近访问 (docs/explorer/ROADMAP.md P2.1, T5 / T6). 列表经下方的 favorites() / editFavorites() 与
    // recentItems() / editRecentItems() 读取与修改.

    /**
     * The favorites, a JSON array that [ExplorerFavoriteList.CODEC] reads and writes (at most 50, D4).
     * zh-CN: 收藏, 由 [ExplorerFavoriteList.CODEC] 读写的 JSON 数组 (最多 50 条, D4).
     */
    @JvmField
    val EXPLORER_FAVORITES = SettingKey.Json(
        R.string.key_explorer_favorites, EXPLORER, SettingType.Json(ExplorerFavoriteList.CODEC), SettingDefault.of(emptyList()),
    )

    /**
     * The recent directories and files, newest first, a JSON array that [ExplorerRecentList.CODEC] reads and writes
     * (at most 10 of each, D9).
     * zh-CN: 最近访问的目录与文件, 最新的在前, 由 [ExplorerRecentList.CODEC] 读写的 JSON 数组 (各最多 10 条, D9).
     */
    @JvmField
    val EXPLORER_RECENT_ITEMS = SettingKey.Json(
        R.string.key_explorer_recent_items, EXPLORER, SettingType.Json(ExplorerRecentList.CODEC), SettingDefault.of(emptyList()),
    )

    /**
     * The switch "Record recent items" (on by default, D9); off stops recording and keeps the entries (T6).
     * zh-CN: 开关 "记录最近访问" (默认开, D9); 关闭后停止记录并保留已有条目 (T6).
     */
    @JvmField
    val EXPLORER_RECENT_HISTORY = SettingKey.Bool(
        R.string.key_explorer_recent_history, EXPLORER,
        boolResource(R.bool.pref_explorer_recent_history, "pref_explorer_recent_history"),
    )

    // The column settings of the main file page (docs/explorer/ROADMAP.md D13 / T17, P4.6), read and written through
    // columnsSetting() / setColumnsSetting() below; file choosers and the other hosts always use the automatic count.
    // zh-CN: 主界面文件页的列数设置 (docs/explorer/ROADMAP.md D13 / T17, P4.6), 经下方的 columnsSetting() / setColumnsSetting()
    // 读写; 文件选择对话框等其他宿主始终使用自动列数.

    /**
     * Columns of the file list in portrait: "auto" (the default) or 1 to 16, laid out up to what the list holds.
     * zh-CN: 竖屏时文件列表的列数: "自动" (默认) 或 1 到 16, 排版时不超过列表能容纳的列数.
     */
    @JvmField
    val EXPLORER_COLUMNS_PORTRAIT = SettingKey.Enum(
        R.string.key_explorer_columns_portrait, EXPLORER, keyChoices(*EXPLORER_COLUMNS_VALUES),
        keyResource(R.string.default_key_explorer_columns, "default_key_explorer_columns"),
    )

    /**
     * Columns of the file list in landscape (the list wider than high): "auto" (the default) or 1 to 16, laid out up to
     * what the list holds.
     * zh-CN: 横屏 (列表宽大于高) 时文件列表的列数: "自动" (默认) 或 1 到 16, 排版时不超过列表能容纳的列数.
     */
    @JvmField
    val EXPLORER_COLUMNS_LANDSCAPE = SettingKey.Enum(
        R.string.key_explorer_columns_landscape, EXPLORER, keyChoices(*EXPLORER_COLUMNS_VALUES),
        keyResource(R.string.default_key_explorer_columns, "default_key_explorer_columns"),
    )

    // The multi-column display of the main file page (docs/multi-column/ROADMAP.md T3, P2.1): the display mode and the
    // groups "Panes" and "Columns per pane" for portrait and landscape; "Columns" are the two keys above. They are read
    // and written through MULTI_COLUMN below; the existing column keys are not migrated.
    // zh-CN: 主界面文件页的多栏显示 (docs/multi-column/ROADMAP.md T3, P2.1): 显示模式, 以及竖屏 / 横屏的 "分栏数" 与 "每栏列数" 两组;
    // "列数" 即上方两个键. 经下方的 MULTI_COLUMN 读写; 现有的列数键不迁移.

    // The choices of the display mode in the order of MultiColumnMode (tiled, split, split + tiled).
    // zh-CN: 显示模式的候选项, 顺序与 MultiColumnMode 一致 (平铺, 分栏, 分栏 + 平铺).
    private val EXPLORER_DISPLAY_MODE_VALUES = intArrayOf(
        R.string.key_explorer_display_mode_tiled,
        R.string.key_explorer_display_mode_split,
        R.string.key_explorer_display_mode_split_tiled,
    )

    /**
     * The display mode of the file list: tiled (the default), split or split + tiled (D2). A host that cannot split
     * lays a stored split mode out as tiled without rewriting it (T18).
     * zh-CN: 文件列表的显示模式: 平铺 (默认), 分栏或分栏 + 平铺 (D2). 不支持分栏的宿主把存储的分栏模式按平铺排版, 不改写存储值 (T18).
     */
    @JvmField
    val EXPLORER_DISPLAY_MODE = SettingKey.Enum(
        R.string.key_explorer_display_mode, EXPLORER, keyChoices(*EXPLORER_DISPLAY_MODE_VALUES),
        keyResource(R.string.default_key_explorer_display_mode, "default_key_explorer_display_mode"),
    )

    /**
     * Panes of the split modes in portrait: 1 to 16 (2 by default), laid out up to what the list holds (T5).
     * zh-CN: 竖屏时分栏模式的分栏数: 1 到 16 (默认 2), 排版时不超过列表能容纳的栏数 (T5).
     */
    @JvmField
    val EXPLORER_PANES_PORTRAIT = SettingKey.Int(R.string.key_explorer_panes_portrait, EXPLORER, SettingDefault.of(MultiColumnPolicy.DEFAULT_PANES))

    /**
     * Panes of the split modes in landscape: 1 to 16 (2 by default), laid out up to what the list holds (T5).
     * zh-CN: 横屏时分栏模式的分栏数: 1 到 16 (默认 2), 排版时不超过列表能容纳的栏数 (T5).
     */
    @JvmField
    val EXPLORER_PANES_LANDSCAPE = SettingKey.Int(R.string.key_explorer_panes_landscape, EXPLORER, SettingDefault.of(MultiColumnPolicy.DEFAULT_PANES))

    /**
     * Columns per pane of "Split + tiled" in portrait: "auto" (the default) or 1 to 16, laid out up to what a pane holds.
     * zh-CN: 竖屏时 "分栏 + 平铺" 的每栏列数: "自动" (默认) 或 1 到 16, 排版时不超过每栏能容纳的列数.
     */
    @JvmField
    val EXPLORER_PANE_COLUMNS_PORTRAIT = SettingKey.Enum(
        R.string.key_explorer_pane_columns_portrait, EXPLORER, keyChoices(*EXPLORER_COLUMNS_VALUES),
        keyResource(R.string.default_key_explorer_columns, "default_key_explorer_columns"),
    )

    /**
     * Columns per pane of "Split + tiled" in landscape: "auto" (the default) or 1 to 16, laid out up to what a pane holds.
     * zh-CN: 横屏时 "分栏 + 平铺" 的每栏列数: "自动" (默认) 或 1 到 16, 排版时不超过每栏能容纳的列数.
     */
    @JvmField
    val EXPLORER_PANE_COLUMNS_LANDSCAPE = SettingKey.Enum(
        R.string.key_explorer_pane_columns_landscape, EXPLORER, keyChoices(*EXPLORER_COLUMNS_VALUES),
        keyResource(R.string.default_key_explorer_columns, "default_key_explorer_columns"),
    )

    // The choices of the direction of the pinch in the order of MultiColumnPinchDirection (enlarge items, more columns).
    // zh-CN: 双指缩放方向的候选项, 顺序与 MultiColumnPinchDirection 一致 (放大条目, 增加列数).
    private val MULTI_COLUMN_PINCH_DIRECTION_VALUES = intArrayOf(
        R.string.key_multi_column_pinch_direction_enlarge_items,
        R.string.key_multi_column_pinch_direction_more_columns,
    )

    /**
     * What spreading two fingers on a multi-column list does: enlarge the items, so fewer columns (the default, T8), or
     * add columns (docs/multi-column/ROADMAP.md P11.1). One setting for the file list and the plugin lists, kept in this
     * category as the choices both share are (T80).
     * zh-CN: 在多栏列表上双指张开的作用: 放大条目, 因此列数减少 (默认, T8), 或增加列数 (docs/multi-column/ROADMAP.md P11.1). 文件列表与
     * 插件列表共用这一个设置, 与两者共用的候选项一样归本分类 (T80).
     */
    @JvmField
    val MULTI_COLUMN_PINCH_DIRECTION = SettingKey.Enum(
        R.string.key_multi_column_pinch_direction, EXPLORER, keyChoices(*MULTI_COLUMN_PINCH_DIRECTION_VALUES),
        keyResource(R.string.default_key_multi_column_pinch_direction, "default_key_multi_column_pinch_direction"),
    )

    /**
     * The multi-column settings of the main file page (mode, columns, panes, columns per pane, and the shared direction
     * of the pinch), for the dialog "Multi-column" and the pinch gesture.
     * zh-CN: 主界面文件页的多栏显示设置 (模式, 列数, 分栏数, 每栏列数, 以及共用的双指缩放方向), 供对话框 "多栏显示" 与双指缩放使用.
     */
    internal val MULTI_COLUMN: MultiColumnStore = MultiColumnKeys(
        EXPLORER_DISPLAY_MODE, EXPLORER_DISPLAY_MODE_VALUES,
        EXPLORER_COLUMNS_PORTRAIT, EXPLORER_COLUMNS_LANDSCAPE,
        EXPLORER_PANES_PORTRAIT, EXPLORER_PANES_LANDSCAPE,
        EXPLORER_PANE_COLUMNS_PORTRAIT, EXPLORER_PANE_COLUMNS_LANDSCAPE,
        EXPLORER_COLUMNS_VALUES,
        MULTI_COLUMN_PINCH_DIRECTION,
    )

    // Where panes 2 and up of the main file page open after a cold start (docs/multi-column/ROADMAP.md P5.4, T11,
    // appendix A Q2), read through paneStartDirectory() / paneStartDirectories() below; the first pane always opens the
    // working directory, and a recreated page keeps the directories of its panes.
    // zh-CN: 主界面文件页冷启动后第 2 栏起各栏打开的目录 (docs/multi-column/ROADMAP.md P5.4, T11, 附录 A Q2), 经下方的
    // paneStartDirectory() / paneStartDirectories() 读取; 第 1 栏总是打开工作目录, 页面重建时各栏保留原来的目录.

    /**
     * Where panes 2 and up open after a cold start, in the order of the choices of [EXPLORER_PANE_START_DIRECTORY].
     * zh-CN: 冷启动后第 2 栏起各栏打开的位置, 顺序与 [EXPLORER_PANE_START_DIRECTORY] 的候选项一致.
     */
    enum class PaneStartDirectory {
        /** The working directory (the default). zh-CN: 工作目录 (默认). */
        WORKING,

        /** The directory each pane was in last. zh-CN: 各栏上次所在的目录. */
        LAST,

        /** A directory set for each pane ([EXPLORER_PANE_START_DIRECTORIES]). zh-CN: 为每栏设定的目录 ([EXPLORER_PANE_START_DIRECTORIES]). */
        CUSTOM,
    }

    private val EXPLORER_PANE_START_DIRECTORY_VALUES = intArrayOf(
        R.string.key_explorer_pane_start_directory_working,
        R.string.key_explorer_pane_start_directory_last,
        R.string.key_explorer_pane_start_directory_custom,
    )

    /**
     * "Start directory of panes 2 and up": the working directory (the default), the last directory of each pane or a
     * custom directory per pane ([PaneStartDirectory]); a pane without a usable directory opens the working directory.
     * zh-CN: "第 2 栏起的启动目录": 工作目录 (默认), 各栏上次的目录, 或每栏一个自定义目录 ([PaneStartDirectory]); 没有可用目录的栏
     * 打开工作目录.
     */
    @JvmField
    val EXPLORER_PANE_START_DIRECTORY = SettingKey.Enum(
        R.string.key_explorer_pane_start_directory, EXPLORER, keyChoices(*EXPLORER_PANE_START_DIRECTORY_VALUES),
        keyResource(R.string.default_key_explorer_pane_start_directory, "default_key_explorer_pane_start_directory"),
    )

    /**
     * The custom directories of "Start directory of panes 2 and up", a JSON array of strings whose item i belongs to pane
     * i + 2, stored as the working directory is (relative to the shared storage, or a `file:` URI outside it), "" for a
     * pane without one; read and written through [paneStartDirectories] / [setPaneStartDirectories].
     * zh-CN: "第 2 栏起的启动目录" 的自定义目录, 字符串组成的 JSON 数组, 第 i 项属于第 i + 2 栏, 存储方式与工作目录相同 (相对于共享
     * 存储, 存储之外为 `file:` URI), 没有设定的栏为 ""; 经 [paneStartDirectories] / [setPaneStartDirectories] 读写.
     */
    @JvmField
    val EXPLORER_PANE_START_DIRECTORIES = SettingKey.Json(
        R.string.key_explorer_pane_start_directories, EXPLORER, SettingType.Json(SettingsJson.STRING_LIST), SettingDefault.of(emptyList()),
    )

    // The second-level pages of the favorites and the recent items (docs/explorer/ROADMAP.md D17 / T21, P6.4), read
    // through shortcutClickAction() / setShortcutClickAction() and recordRecentItem() below.
    // zh-CN: 收藏夹与最近访问二级页的设置 (docs/explorer/ROADMAP.md D17 / T21, P6.4), 经下方的 shortcutClickAction() /
    // setShortcutClickAction() 与 recordRecentItem() 读取.

    /**
     * What tapping an entry of the favorites or the recent items does: ask (the default), the default action or go to
     * the file location ([ExplorerShortcutClickAction]).
     * zh-CN: 点按收藏夹或最近访问条目时的行为: 每次询问 (默认), 默认行为或跳转到文件位置 ([ExplorerShortcutClickAction]).
     */
    @JvmField
    val EXPLORER_SHORTCUT_CLICK_ACTION = SettingKey.Enum(
        R.string.key_explorer_shortcut_click_action, EXPLORER, keyChoices(*EXPLORER_SHORTCUT_CLICK_ACTION_VALUES),
        keyResource(R.string.default_key_explorer_shortcut_click_action, "default_key_explorer_shortcut_click_action"),
    )

    /**
     * The switch "Record folders" of the recent items (off by default, D17): off records files only and hides the
     * directory entries recorded before (as the switch "Record recent items" hides the whole list, appendix B Q7).
     * zh-CN: 最近访问的开关 "记录文件夹" (默认关, D17): 关闭时只记录文件, 并隐藏此前记录的目录条目 (与开关 "记录最近访问" 隐藏整个
     * 列表相同, 附录 B Q7).
     */
    @JvmField
    val EXPLORER_RECENT_RECORDS_DIRECTORIES = SettingKey.Bool(
        R.string.key_explorer_recent_records_directories, EXPLORER,
        boolResource(R.bool.pref_explorer_recent_records_directories, "pref_explorer_recent_records_directories"),
    )

    /**
     * The user's layout of the file and directory menus (docs/explorer/ROADMAP.md D20 / T23, P7.4): a JSON object that
     * [ExplorerMenuCustomization.CODEC] reads and writes, read through [menuCustomization]; the empty tree is the default
     * layout ("Restore default" removes the stored value).
     * zh-CN: 文件菜单与目录菜单的用户布局 (docs/explorer/ROADMAP.md D20 / T23, P7.4): 由 [ExplorerMenuCustomization.CODEC] 读写的 JSON
     * 对象, 经 [menuCustomization] 读取; 空树即默认布局 ("恢复默认" 删除存储值).
     */
    @JvmField
    val EXPLORER_MENU_CUSTOMIZATION = SettingKey.Json(
        R.string.key_explorer_menu_customization, EXPLORER, SettingType.Json(ExplorerMenuCustomization.CODEC),
        SettingDefault.of(ExplorerMenuCustomization.DEFAULT),
    )

    override val keys: List<PrefKey<*>> = listOf(
        WORKING_DIRECTORY, HIDDEN_FILES, FILE_EXTENSIONS, EXPLORER_PLAYBACK_HISTORY, EXPLORER_FILE_DEFAULT_PREFIX, BATCH_RENAME_HISTORY_RETENTION,
        EXPLORER_FILE_SORT_TYPE, EXPLORER_DIR_SORT_TYPE, EXPLORER_FILE_ASCENDING, EXPLORER_DIR_ASCENDING,
        EXPLORER_FAVORITES, EXPLORER_RECENT_ITEMS, EXPLORER_RECENT_HISTORY,
        EXPLORER_COLUMNS_PORTRAIT, EXPLORER_COLUMNS_LANDSCAPE,
        EXPLORER_DISPLAY_MODE, EXPLORER_PANES_PORTRAIT, EXPLORER_PANES_LANDSCAPE, EXPLORER_PANE_COLUMNS_PORTRAIT, EXPLORER_PANE_COLUMNS_LANDSCAPE,
        MULTI_COLUMN_PINCH_DIRECTION,
        EXPLORER_PANE_START_DIRECTORY, EXPLORER_PANE_START_DIRECTORIES,
        EXPLORER_SHORTCUT_CLICK_ACTION, EXPLORER_RECENT_RECORDS_DIRECTORIES,
        EXPLORER_MENU_CUSTOMIZATION,
    )

    override val names: List<RegisteredName> = valueConstants(
        *HIDDEN_FILES_VALUES, *FILE_EXTENSIONS_VALUES, *EXPLORER_COLUMNS_VALUES, *EXPLORER_SHORTCUT_CLICK_ACTION_VALUES,
        *EXPLORER_DISPLAY_MODE_VALUES, *EXPLORER_PANE_START_DIRECTORY_VALUES, *MULTI_COLUMN_PINCH_DIRECTION_VALUES,
    ) +
            // Entries of the page that hold no value.
            excludedNames(
                R.string.key_change_working_dir, R.string.key_clear_explorer_playback_history, R.string.key_clear_explorer_recent_history,
                R.string.key_explorer_menu_customization_settings,
            )

    // One read-modify-write of the favorites or the recent items at a time.
    // zh-CN: 收藏或最近访问的读改写每次只进行一个.
    private val listLock = Any()

    /** The former `Pref.isHiddenFilesShown`: only the "show" key shows hidden files (R2). */
    @JvmStatic
    val isHiddenFilesShown: Boolean
        get() = HIDDEN_FILES.storedKeyOrDefault() == keyOf(R.string.key_hidden_files_show)

    @JvmStatic
    val isFileExtensionsShownForAll: Boolean
        get() = FILE_EXTENSIONS.storedKeyOrDefault() == keyOf(R.string.key_file_extensions_show_all)

    @JvmStatic
    val isFileExtensionsShownForAllButExecutable: Boolean
        get() = FILE_EXTENSIONS.storedKeyOrDefault() == keyOf(R.string.key_file_extensions_show_all_but_executable)

    @JvmStatic
    val isFileExtensionsHidden: Boolean
        get() = FILE_EXTENSIONS.storedKeyOrDefault() == keyOf(R.string.key_file_extensions_not_show)

    /**
     * The batch rename retention, falling back to the default for a value that is no choice (as the former
     * `BatchRenameHistoryPrefs` did).
     * zh-CN: 批量重命名保留批数, 不在可选值中时回退为默认值.
     */
    @JvmStatic
    fun batchRenameHistoryRetention(): Int = BATCH_RENAME_HISTORY_RETENTION.get()
        .takeIf { it in BatchRenameJournalLimits.RETENTION_CHOICES } ?: BatchRenameJournalLimits.MAX_BATCHES

    @JvmStatic
    fun setBatchRenameHistoryRetention(value: Int) {
        require(value in BatchRenameJournalLimits.RETENTION_CHOICES) { "Unsupported retention $value" }
        BATCH_RENAME_HISTORY_RETENTION.set(value)
    }

    /**
     * The largest fixed column count that can be stored (D13, 16 since docs/multi-column/ROADMAP.md P1.2), the same as
     * `ColumnPolicy.STORED_MAX`; the dialogs offer at most what the display holds.
     * zh-CN: 可保存的固定列数上限 (D13, docs/multi-column/ROADMAP.md P1.2 起为 16), 与 `ColumnPolicy.STORED_MAX` 相同; 对话框只提供
     * 显示屏能容纳的列数.
     */
    const val EXPLORER_COLUMNS_MAX = 16

    /**
     * The column setting for [landscape] or portrait: 0 for "auto", else 1 to [EXPLORER_COLUMNS_MAX]. A stored key that
     * is no choice (an old or hand-written value) reads as "auto".
     * zh-CN: 横屏或竖屏的列数设置: "自动" 为 0, 否则为 1 到 [EXPLORER_COLUMNS_MAX]. 存储的键不在候选项中 (旧值或手工写入) 时读作
     * "自动".
     */
    @JvmStatic
    fun columnsSetting(landscape: Boolean): Int {
        val stored = try {
            columnsKey(landscape).storedKeyOrDefault()
        } catch (_: ClassCastException) {
            return 0
        }
        return EXPLORER_COLUMNS_VALUES.indexOfFirst { keyOf(it) == stored }.coerceAtLeast(0)
    }

    /**
     * Stores the column setting [columns] (0 for "auto", 1 to [EXPLORER_COLUMNS_MAX]) for [landscape] or portrait.
     * zh-CN: 为横屏或竖屏写入列数设置 [columns] ("自动" 为 0, 或 1 到 [EXPLORER_COLUMNS_MAX]).
     */
    @JvmStatic
    fun setColumnsSetting(landscape: Boolean, columns: Int) {
        require(columns in 0..EXPLORER_COLUMNS_MAX) { "Unsupported column setting $columns" }
        columnsKey(landscape).set(keyOf(EXPLORER_COLUMNS_VALUES[columns]))
    }

    private fun columnsKey(landscape: Boolean) = if (landscape) EXPLORER_COLUMNS_LANDSCAPE else EXPLORER_COLUMNS_PORTRAIT

    /**
     * The tap action of the favorites and the recent items; a stored key that is no choice reads as
     * [ExplorerShortcutClickAction.ASK] (the default).
     * zh-CN: 收藏夹与最近访问的点按行为; 存储的键不在候选项中时读作 [ExplorerShortcutClickAction.ASK] (默认值).
     */
    @JvmStatic
    fun shortcutClickAction(): ExplorerShortcutClickAction {
        val stored = try {
            EXPLORER_SHORTCUT_CLICK_ACTION.storedKeyOrDefault()
        } catch (_: ClassCastException) {
            return ExplorerShortcutClickAction.ASK
        }
        val index = EXPLORER_SHORTCUT_CLICK_ACTION_VALUES.indexOfFirst { keyOf(it) == stored }
        return ExplorerShortcutClickAction.entries.getOrNull(index) ?: ExplorerShortcutClickAction.ASK
    }

    /** Stores the tap action [action] (for example after "Don't ask again"). zh-CN: 写入点按行为 [action] (例如勾选 "不再询问" 后). */
    @JvmStatic
    fun setShortcutClickAction(action: ExplorerShortcutClickAction) {
        EXPLORER_SHORTCUT_CLICK_ACTION.set(keyOf(EXPLORER_SHORTCUT_CLICK_ACTION_VALUES[action.ordinal]))
    }

    /**
     * Where panes 2 and up open after a cold start; a stored key that is no choice reads as
     * [PaneStartDirectory.WORKING] (the default).
     * zh-CN: 冷启动后第 2 栏起各栏打开的位置; 存储的键不在候选项中时读作 [PaneStartDirectory.WORKING] (默认值).
     */
    @JvmStatic
    fun paneStartDirectory(): PaneStartDirectory {
        val stored = try {
            EXPLORER_PANE_START_DIRECTORY.storedKeyOrDefault()
        } catch (_: ClassCastException) {
            return PaneStartDirectory.WORKING
        }
        val index = EXPLORER_PANE_START_DIRECTORY_VALUES.indexOfFirst { keyOf(it) == stored }
        return PaneStartDirectory.entries.getOrNull(index) ?: PaneStartDirectory.WORKING
    }

    /** Stores where panes 2 and up open after a cold start. zh-CN: 写入冷启动后第 2 栏起各栏打开的位置. */
    @JvmStatic
    fun setPaneStartDirectory(choice: PaneStartDirectory) {
        EXPLORER_PANE_START_DIRECTORY.set(keyOf(EXPLORER_PANE_START_DIRECTORY_VALUES[choice.ordinal]))
    }

    /**
     * The custom directories of panes 2 and up as absolute paths, item i for pane i + 2, "" for a pane without one;
     * empty when there are none or the stored value cannot be read.
     * zh-CN: 第 2 栏起各栏的自定义目录 (绝对路径), 第 i 项属于第 i + 2 栏, 没有设定的栏为 ""; 没有或存储值无法读取时为空.
     */
    @JvmStatic
    fun paneStartDirectories(): List<String> = decodePaneStartDirectories(readList(EXPLORER_PANE_START_DIRECTORIES), EnvironmentUtils.externalStoragePath)

    /**
     * Stores the custom directories [paths] of panes 2 and up (absolute paths, item i for pane i + 2, "" for a pane
     * without one); none at all removes the stored value.
     * zh-CN: 写入第 2 栏起各栏的自定义目录 [paths] (绝对路径, 第 i 项属于第 i + 2 栏, 没有设定的栏为 ""); 全部没有时删除存储值.
     */
    @JvmStatic
    fun setPaneStartDirectories(paths: List<String>) {
        val stored = encodePaneStartDirectories(paths, EnvironmentUtils.externalStoragePath)
        if (stored.isNotEmpty()) EXPLORER_PANE_START_DIRECTORIES.set(stored)
        else if (EXPLORER_PANE_START_DIRECTORIES.isStored()) EXPLORER_PANE_START_DIRECTORIES.remove()
    }

    /**
     * [paths] (absolute, "" for none) as [EXPLORER_PANE_START_DIRECTORIES] stores them under [storageRoot]: the storage
     * root itself is "/" so that it is not taken for "none", a value that is no absolute path counts as none, and the
     * trailing panes without one are left out.
     * zh-CN: 按 [EXPLORER_PANE_START_DIRECTORIES] 在 [storageRoot] 下的存储方式表示 [paths] (绝对路径, 没有为 ""): 存储根目录本身记为
     * "/", 以免被当成没有; 不是绝对路径的值视为没有; 末尾没有设定的栏省略.
     */
    internal fun encodePaneStartDirectories(paths: List<String>, storageRoot: String): List<String> = paths.map { path ->
        if (!path.startsWith('/') || NUL in path) "" else WorkingDirectoryPathPolicy.encodeAbsolute(path, storageRoot).ifEmpty { "/" }
    }.dropLastWhile { it.isEmpty() }

    /**
     * The absolute paths of the stored custom directories [stored] under [storageRoot] ("" stays "").
     * zh-CN: 存储的自定义目录 [stored] 在 [storageRoot] 下的绝对路径 ("" 保持为 "").
     */
    internal fun decodePaneStartDirectories(stored: List<String>, storageRoot: String): List<String> = stored.map { value ->
        if (value.isEmpty()) "" else WorkingDirectoryPathPolicy.resolveStored(value, storageRoot)
    }

    private const val NUL = 0.toChar()

    /**
     * The stored layout of the file and directory menus; the default layout when there is none or the stored value
     * cannot be read.
     * zh-CN: 存储的文件菜单与目录菜单布局; 没有或存储值无法读取时为默认布局.
     */
    @JvmStatic
    fun menuCustomization(): ExplorerMenuCustomization = try {
        EXPLORER_MENU_CUSTOMIZATION.get()
    } catch (_: ClassCastException) {
        ExplorerMenuCustomization.DEFAULT
    }

    /**
     * Stores [customization]; the default layout removes the stored value.
     * zh-CN: 写入 [customization]; 默认布局即删除存储值.
     */
    @JvmStatic
    fun setMenuCustomization(customization: ExplorerMenuCustomization) {
        if (customization.isDefault) EXPLORER_MENU_CUSTOMIZATION.remove() else EXPLORER_MENU_CUSTOMIZATION.set(customization)
    }

    /**
     * The stored favorites; empty when there are none or the stored value cannot be read.
     * zh-CN: 存储的收藏; 没有或存储值无法读取时为空.
     */
    @JvmStatic
    fun favorites(): ExplorerFavoriteList = ExplorerFavoriteList(readList(EXPLORER_FAVORITES))

    /**
     * Runs [block] on the stored favorites and stores them when it changed them (for example
     * `editFavorites { it.add(path, directory, workingDirectory) }`); the result of [block] comes back.
     * zh-CN: 对存储的收藏执行 [block], 有变化时写回 (例如 `editFavorites { it.add(path, directory, workingDirectory) }`); 返回 [block]
     * 的结果.
     */
    @JvmStatic
    fun <T> editFavorites(block: (ExplorerFavoriteList) -> T): T = synchronized(listLock) {
        val list = favorites()
        val before = list.entries
        block(list).also { if (list.entries != before) EXPLORER_FAVORITES.set(list.entries) }
    }

    /**
     * The stored recent items; empty when there are none or the stored value cannot be read.
     * zh-CN: 存储的最近访问; 没有或存储值无法读取时为空.
     */
    @JvmStatic
    fun recentItems(): ExplorerRecentList = ExplorerRecentList(readList(EXPLORER_RECENT_ITEMS))

    /**
     * Runs [block] on the stored recent items and stores them when it changed them (for example
     * `editRecentItems { it.prune(exists) }` on an IO thread); the result of [block] comes back.
     * zh-CN: 对存储的最近访问执行 [block], 有变化时写回 (例如在 IO 线程执行 `editRecentItems { it.prune(exists) }`); 返回 [block]
     * 的结果.
     */
    @JvmStatic
    fun <T> editRecentItems(block: (ExplorerRecentList) -> T): T = synchronized(listLock) {
        val list = recentItems()
        val before = list.entries
        block(list).also { if (list.entries != before) EXPLORER_RECENT_ITEMS.set(list.entries) }
    }

    /**
     * Records a visit of [path] when the switch "Record recent items" is on ([ExplorerRecentList.record]), a directory
     * only while "Record folders" is on as well (D17); false when nothing was written (switched off, an invalid path or
     * the same visit again).
     * zh-CN: 开关 "记录最近访问" 打开时记录 [path] 的一次访问, 目录还要求 "记录文件夹" 打开 (D17); 没有写入时 (开关关闭, 路径无效或
     * 重复同一次访问) 返回 false.
     */
    @JvmStatic
    @JvmOverloads
    fun recordRecentItem(path: String, directory: Boolean, at: Long = System.currentTimeMillis()): Boolean {
        val enabled = EXPLORER_RECENT_HISTORY.get() && (!directory || EXPLORER_RECENT_RECORDS_DIRECTORIES.get())
        if (!enabled) return false
        return editRecentItems { it.record(path, directory, enabled, at) }
    }

    /**
     * Removes the stored recent items (Settings > File manager > "Clear recent items"); the number of entries there
     * were. The switch stays as it is.
     * zh-CN: 删除存储的最近访问 (设置 > 文件管理器 > "清除最近访问"), 返回原有条目数. 开关保持不变.
     */
    @JvmStatic
    fun clearRecentItems(): Int = synchronized(listLock) {
        val count = recentItems().size
        if (EXPLORER_RECENT_ITEMS.isStored()) EXPLORER_RECENT_ITEMS.remove()
        count
    }

    // A value of another type (written by hand or by a broken import) reads as no list instead of throwing.
    // zh-CN: 其他类型的值 (手工写入或损坏的导入) 读作没有列表, 而不是抛出异常.
    private fun <E : Any> readList(key: SettingKey.Json<List<E>>): List<E> = try {
        key.get()
    } catch (_: ClassCastException) {
        emptyList()
    }
}
