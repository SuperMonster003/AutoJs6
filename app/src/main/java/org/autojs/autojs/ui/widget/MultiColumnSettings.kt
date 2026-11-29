package org.autojs.autojs.ui.widget

/**
 * The display modes of a list that follows the multi-column settings (docs/multi-column/ROADMAP.md D2 / T3): one list
 * of columns ([TILED], the default), several panes of one column each ([SPLIT]) or several panes of columns
 * ([SPLIT_TILED]). The order is that of the stored choices and of the dialog.
 *
 * zh-CN: 跟随多栏显示设置的列表的显示模式 (docs/multi-column/ROADMAP.md D2 / T3): 一个多列列表 ([TILED], 默认), 若干单列的栏
 * ([SPLIT]), 或若干多列的栏 ([SPLIT_TILED]). 顺序与存储的候选项及对话框一致.
 */
internal enum class MultiColumnMode {

    TILED, SPLIT, SPLIT_TILED;

    /** The mode shows panes. zh-CN: 该模式分栏显示. */
    val isSplit: Boolean get() = this != TILED

    /**
     * The groups of numbers the mode reads (T4): "Columns" when tiled, "Panes" when split, "Panes" and "Columns per
     * pane" when split and tiled.
     *
     * zh-CN: 该模式读取的数字组 (T4): 平铺读 "列数", 分栏读 "分栏数", 分栏 + 平铺读 "分栏数" 与 "每栏列数".
     */
    val groups: List<MultiColumnGroup>
        get() = when (this) {
            TILED -> listOf(MultiColumnGroup.COLUMNS)
            SPLIT -> listOf(MultiColumnGroup.PANES)
            SPLIT_TILED -> listOf(MultiColumnGroup.PANES, MultiColumnGroup.PANE_COLUMNS)
        }

    /**
     * The group a pinch and the slider of the floating bar adjust (T8, appendix A Q1 (a)): "Columns" when tiled,
     * "Panes" when split, "Columns per pane" when split and tiled.
     *
     * zh-CN: 双指缩放与浮动条滑块调整的数字组 (T8, 附录 A Q1 (a)): 平铺调 "列数", 分栏调 "分栏数", 分栏 + 平铺调 "每栏列数".
     */
    val scaleGroup: MultiColumnGroup
        get() = when (this) {
            TILED -> MultiColumnGroup.COLUMNS
            SPLIT -> MultiColumnGroup.PANES
            SPLIT_TILED -> MultiColumnGroup.PANE_COLUMNS
        }

    companion object {

        /**
         * The modes a host offers: all three when it can show panes ([supportsSplit]), otherwise only [TILED], so no
         * choice without effect shows (T4).
         *
         * zh-CN: 宿主提供的模式: 能分栏显示 ([supportsSplit]) 时三种都有, 否则只有 [TILED], 不出现选了没反应的选项 (T4).
         */
        fun available(supportsSplit: Boolean): List<MultiColumnMode> = if (supportsSplit) entries else listOf(TILED)

        /**
         * The mode in effect: the stored [mode] when the host can show panes, otherwise [TILED]. A stored split mode of a
         * host without panes is read as tiled and not rewritten (docs/multi-column/ROADMAP.md T18).
         *
         * zh-CN: 生效的模式: 宿主能分栏显示时为存储的 [mode], 否则为 [TILED]. 不支持分栏的宿主遇到存储的分栏模式时按平铺读取, 不改写
         * 存储 (docs/multi-column/ROADMAP.md T18).
         */
        fun effective(mode: MultiColumnMode, supportsSplit: Boolean): MultiColumnMode = if (supportsSplit) mode else TILED
    }
}

/**
 * The three groups of numbers of the multi-column settings, each stored for portrait and for landscape (D2 / T3):
 * "Columns" of the tiled list and "Columns per pane", [ColumnPolicy.AUTO] or 1 to [ColumnPolicy.STORED_MAX] ("Auto" by
 * default), and "Panes", 1 to [ColumnPolicy.STORED_MAX] (2 by default, no "Auto").
 *
 * zh-CN: 多栏显示设置的三组数字, 各分竖屏与横屏保存 (D2 / T3): 平铺的 "列数" 与 "每栏列数" 为 [ColumnPolicy.AUTO] 或 1 到
 * [ColumnPolicy.STORED_MAX] (默认 "自动"); "分栏数" 为 1 到 [ColumnPolicy.STORED_MAX] (默认 2, 没有 "自动").
 */
internal enum class MultiColumnGroup(val allowsAuto: Boolean, val default: Int) {

    COLUMNS(allowsAuto = true, default = ColumnPolicy.AUTO),
    PANES(allowsAuto = false, default = MultiColumnPolicy.DEFAULT_PANES),
    PANE_COLUMNS(allowsAuto = true, default = ColumnPolicy.AUTO);

    /**
     * [setting] when it is a value of the group, otherwise the value it is read as: [ColumnPolicy.AUTO] for the column
     * groups, [default] for "Panes". A value above the limit of the display stays here and is tightened when laid out.
     *
     * zh-CN: [setting] 属于该组的取值时原样返回, 否则返回读取时的值: 列数两组为 [ColumnPolicy.AUTO], "分栏数" 为 [default]. 超过
     * 显示屏上限的值在此保留, 排版时收紧.
     */
    fun normalize(setting: Int): Int = when {
        allowsAuto -> ColumnPolicy.normalize(setting)
        setting in 1..ColumnPolicy.STORED_MAX -> setting
        else -> default
    }
}

/**
 * What spreading two fingers on a multi-column list does (docs/multi-column/ROADMAP.md P11.1, appendix A Q21 / Q22):
 * [ENLARGE_ITEMS] (the default, T8) enlarges the items, so the number of the mode's scale group goes one step down;
 * [MORE_COLUMNS] binds the gesture to that number, so it goes one step up. Pinching the fingers together does the
 * opposite in both. One setting for all pages. The order is that of the stored choices and of the dialog.
 *
 * zh-CN: 在多栏列表上双指张开的作用 (docs/multi-column/ROADMAP.md P11.1, 附录 A Q21 / Q22): [ENLARGE_ITEMS] (默认, T8) 放大条目,
 * 因此当前模式缩放组的数字减少一档; [MORE_COLUMNS] 把手势绑定到数字本身, 因此增加一档. 两者的捏合效果都与张开相反. 各界面共用
 * 一个设置. 顺序与存储的候选项及对话框一致.
 */
internal enum class MultiColumnPinchDirection {

    ENLARGE_ITEMS, MORE_COLUMNS,
}

/**
 * The multi-column settings of one page as stored: the display mode and the three groups of numbers, with the direction
 * of the pinch, which all pages share. Implemented by the settings domains
 * ([org.autojs.autojs.core.pref.keys.ExplorerKeys], [org.autojs.autojs.core.pref.keys.PluginCenterKeys]) and read by the
 * dialog, the floating bar and the pinch of the page (docs/multi-column/ROADMAP.md T3 / T4 / T8 / T9, P11.1).
 *
 * zh-CN: 一个界面存储的多栏显示设置: 显示模式与三组数字, 以及各界面共用的双指缩放方向. 由各设置领域
 * ([org.autojs.autojs.core.pref.keys.ExplorerKeys], [org.autojs.autojs.core.pref.keys.PluginCenterKeys]) 实现, 由该界面的对话框,
 * 浮动条与双指缩放读写 (docs/multi-column/ROADMAP.md T3 / T4 / T8 / T9, P11.1).
 */
internal interface MultiColumnStore {

    /** The stored display mode, [MultiColumnMode.TILED] for none or an unknown value. zh-CN: 存储的显示模式, 未存储或未知值为平铺. */
    fun mode(): MultiColumnMode

    fun setMode(mode: MultiColumnMode)

    /** The stored value of [group] for [landscape] or portrait, normalized ([MultiColumnGroup.normalize]). zh-CN: 存储的该组该方向的值 (已规范化). */
    fun read(group: MultiColumnGroup, landscape: Boolean): Int

    /** Stores [value] (a value of [group]) for [landscape] or portrait. zh-CN: 为该组该方向写入 [value] (须为该组的取值). */
    fun write(group: MultiColumnGroup, landscape: Boolean, value: Int)

    /**
     * The stored direction of the pinch, shared by all pages; [MultiColumnPinchDirection.ENLARGE_ITEMS] for none or an
     * unknown value.
     *
     * zh-CN: 存储的双指缩放方向, 各界面共用; 未存储或未知值为 [MultiColumnPinchDirection.ENLARGE_ITEMS].
     */
    fun pinchDirection(): MultiColumnPinchDirection

    /** Stores the direction of the pinch for all pages. zh-CN: 写入各界面共用的双指缩放方向. */
    fun setPinchDirection(direction: MultiColumnPinchDirection)

    /**
     * "Use default": the mode and all three groups of the page (T4) and the shared direction of the pinch back to their
     * defaults (T81).
     *
     * zh-CN: "使用默认值": 本界面的模式与三组数字 (T4), 以及共用的双指缩放方向恢复默认 (T81).
     */
    fun restoreDefaults()

    /** All stored settings at once. zh-CN: 一次读出全部存储的设置. */
    fun settings(): MultiColumnPolicy.Settings = MultiColumnPolicy.Settings(
        mode = mode(),
        columns = ColumnPolicy.Settings(read(MultiColumnGroup.COLUMNS, false), read(MultiColumnGroup.COLUMNS, true)),
        panes = MultiColumnPolicy.Panes(read(MultiColumnGroup.PANES, false), read(MultiColumnGroup.PANES, true)),
        paneColumns = ColumnPolicy.Settings(read(MultiColumnGroup.PANE_COLUMNS, false), read(MultiColumnGroup.PANE_COLUMNS, true)),
    )
}
