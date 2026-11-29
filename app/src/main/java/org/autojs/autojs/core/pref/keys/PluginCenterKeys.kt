package org.autojs.autojs.core.pref.keys

import org.autojs.autojs.core.pref.KeyFamily
import org.autojs.autojs.core.pref.PrefKey
import org.autojs.autojs.core.pref.SettingCategory.Companion.PLUGIN_CENTER
import org.autojs.autojs.core.pref.SettingCategory.Companion.PLUGIN_ENABLE_STATE
import org.autojs.autojs.core.pref.SettingDefault
import org.autojs.autojs.core.pref.SettingKey
import org.autojs.autojs.core.pref.SettingType
import org.autojs.autojs.core.pref.SettingsDomain
import org.autojs.autojs.core.pref.SettingsJson
import org.autojs.autojs.core.pref.StateKey
import org.autojs.autojs.ui.widget.MultiColumnPolicy
import org.autojs.autojs.ui.widget.MultiColumnStore
import org.autojs.autojs6.R

/**
 * Plugin center (docs/settings/ROADMAP.md P2.6 / P3.1, appendix A.1 `plugin_center` and `plugin_enable_state`).
 *
 * - Settings page (P2.6): the online sources shown, the automatic update check and the prefetch of update packages
 *   (plugin-center P6.1), the column settings of the plugin lists for portrait and landscape (plugin-center P9.2).
 * - Named stores (P3.1, [NamedStores]): the filters, the sort memory of the three plugin lists (one file shared by
 *   `PluginSortStore`, `PluginSortStoreOfficial` and `PluginSortStoreThirdParty`), the hidden plugins and the launcher
 *   icon choices; the enable and suspension state per plugin is its own category `plugin_enable_state` (an import
 *   only writes it, the plugin center wakes and rebinds on its next refresh, appendix C Q11); the last install /
 *   uninstall times and the temporary pins are states.
 * - Default preferences (P3.1): the automatic mounts, the "check for updates" switch per plugin (a setting, appendix C
 *   Q13 c) and the variant priority per engine.
 *
 * Names are unchanged (R1). Keys named by a package name, an engine or a sort column are key families; their readers
 * keep their own fallbacks where the old code passed one (R2). Values the old code wrote as org.json text stay text
 * written by the same code ([PrefKey.storedText]).
 *
 * zh-CN: 插件中心 (ROADMAP P2.6 / P3.1, 附录 A.1 `plugin_center` 与 `plugin_enable_state`). 设置页 (P2.6): 显示的在线来源, 自动检查
 * 更新与预下载更新包 (plugin-center P6.1), 插件列表的竖屏 / 横屏列数 (plugin-center P9.2). 命名存储 (P3.1): 筛选, 三个插件列表的排序记忆 (三个类共用一个文件), 隐藏的插件, 启动图标; 每个插件的启用与挂起状态单独
 * 分类 `plugin_enable_state` (导入只写偏好, 唤醒 / 重绑由插件中心下次刷新处理, 附录 C Q11); 最近安装 / 卸载时间与临时置顶为状态.
 * 默认偏好 (P3.1): 自动挂载, 每个插件的 "检查更新" 开关 (设置, 附录 C Q13 c), 每个引擎的变体优先级. 名称不变 (R1); 以包名, 引擎或
 * 排序列命名的键为键族, 原先自带回退值的读取方保留其回退值 (R2); 原先以 org.json 文本写入的值仍由原代码读写文本.
 */
object PluginCenterKeys : SettingsDomain {

    // Ordinals of the plugin center's own enums, which live in the app flavor (inrt-slim P6.15, D35): `ALL` of every
    // `PluginFilterStore` filter, `PluginCenterFragment.Sort.defaultPrimarySort()` (STATUS) and the secondary sort of the
    // mechanism and source columns (LAST_UPDATE_DESC). PluginCenterKeysOrdinalsTest (testApp) keeps them equal.
    // zh-CN: 插件中心自身枚举的序号, 这些枚举在 app 风味中 (inrt-slim P6.15, D35): `PluginFilterStore` 各筛选的 `ALL`,
    // `PluginCenterFragment.Sort.defaultPrimarySort()` (STATUS) 以及机制列与来源列的次排序 (LAST_UPDATE_DESC).
    // PluginCenterKeysOrdinalsTest (testApp) 保证二者一致.
    internal const val FILTER_ALL_ORDINAL = 0
    internal const val SORT_DEFAULT_PRIMARY_ORDINAL = 10
    internal const val SORT_DEFAULT_SECONDARY_ORDINAL = 1

    // The choices of the column settings by index: 0 = auto, then 1 to 16 columns (the values of the file list; up to 16
    // since docs/multi-column/ROADMAP.md P1.2).
    // zh-CN: 列数设置的候选项, 下标即取值: 0 = 自动, 其后为 1 到 16 列 (与文件列表相同的值; docs/multi-column/ROADMAP.md P1.2 起最多
    // 16).
    private val COLUMNS_VALUES = intArrayOf(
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

    // ------------------------------------------------------------------------------------- settings page (P2.6)

    @JvmField
    val PLUGIN_CENTER_SHOW_OFFICIAL_PLUGINS = SettingKey.Bool(
        R.string.key_plugin_center_show_official_plugins, PLUGIN_CENTER,
        boolResource(R.bool.pref_plugin_center_show_official_plugins, "pref_plugin_center_show_official_plugins"),
    )

    @JvmField
    val PLUGIN_CENTER_SHOW_THIRD_PARTY_PLUGINS = SettingKey.Bool(
        R.string.key_plugin_center_show_third_party_plugins, PLUGIN_CENTER,
        boolResource(R.bool.pref_plugin_center_show_third_party_plugins, "pref_plugin_center_show_third_party_plugins"),
    )

    @JvmField
    val PLUGIN_CENTER_AUTO_CHECK_UPDATES = SettingKey.Bool(
        R.string.key_plugin_center_auto_check_updates, PLUGIN_CENTER,
        boolResource(R.bool.pref_plugin_center_auto_check_updates, "pref_plugin_center_auto_check_updates"),
    )

    /** Settings page > Updates > Prefetch update packages, off by default (docs/plugin-center/ROADMAP.md P6.1, D9). */
    @JvmField
    val PLUGIN_CENTER_PREFETCH_UPDATES = SettingKey.Bool(
        R.string.key_plugin_center_prefetch_updates, PLUGIN_CENTER,
        boolResource(R.bool.pref_plugin_center_prefetch_updates, "pref_plugin_center_prefetch_updates"),
    )

    // The column settings of the plugin lists (docs/plugin-center/ROADMAP.md D19 / D25, T28): the Plugin Center page,
    // the Plugins tab and the plugin install wizard share them; read and written through columnsSetting() /
    // setColumnsSetting() below. Choices and default are those of the file list (ExplorerKeys, which registers them).
    // zh-CN: 插件列表的列数设置 (docs/plugin-center/ROADMAP.md D19 / D25, T28): 插件中心独立页, 主页插件标签与插件安装向导共用,
    // 经下方的 columnsSetting() / setColumnsSetting() 读写. 候选项与默认值同文件列表 (由 ExplorerKeys 登记).

    /**
     * Columns of the plugin lists in portrait: "auto" (the default) or 1 to 16, laid out up to what the list holds.
     * zh-CN: 竖屏时插件列表的列数: "自动" (默认) 或 1 到 16, 排版时不超过列表能容纳的列数.
     */
    @JvmField
    val PLUGIN_CENTER_COLUMNS_PORTRAIT = SettingKey.Enum(
        R.string.key_plugin_center_columns_portrait, PLUGIN_CENTER, keyChoices(*COLUMNS_VALUES),
        keyResource(R.string.default_key_explorer_columns, "default_key_explorer_columns"),
    )

    /**
     * Columns of the plugin lists in landscape (the list wider than high): "auto" (the default) or 1 to 16, laid out up
     * to what the list holds.
     * zh-CN: 横屏 (列表宽大于高) 时插件列表的列数: "自动" (默认) 或 1 到 16, 排版时不超过列表能容纳的列数.
     */
    @JvmField
    val PLUGIN_CENTER_COLUMNS_LANDSCAPE = SettingKey.Enum(
        R.string.key_plugin_center_columns_landscape, PLUGIN_CENTER, keyChoices(*COLUMNS_VALUES),
        keyResource(R.string.default_key_explorer_columns, "default_key_explorer_columns"),
    )

    // The multi-column display of the plugin lists (docs/multi-column/ROADMAP.md T3, P2.1): the display mode and the
    // groups "Panes" and "Columns per pane" for portrait and landscape; "Columns" are the two keys above. They are read
    // and written through MULTI_COLUMN below. Choices and defaults are those of the file list (ExplorerKeys, which
    // registers them).
    // zh-CN: 插件列表的多栏显示 (docs/multi-column/ROADMAP.md T3, P2.1): 显示模式, 以及竖屏 / 横屏的 "分栏数" 与 "每栏列数" 两组;
    // "列数" 即上方两个键. 经下方的 MULTI_COLUMN 读写. 候选项与默认值同文件列表 (由 ExplorerKeys 登记).

    // The choices of the display mode in the order of MultiColumnMode (tiled, split, split + tiled).
    // zh-CN: 显示模式的候选项, 顺序与 MultiColumnMode 一致 (平铺, 分栏, 分栏 + 平铺).
    private val DISPLAY_MODE_VALUES = intArrayOf(
        R.string.key_explorer_display_mode_tiled,
        R.string.key_explorer_display_mode_split,
        R.string.key_explorer_display_mode_split_tiled,
    )

    /**
     * The display mode of the plugin lists: tiled (the default), split or split + tiled (D2). A host that cannot split
     * lays a stored split mode out as tiled without rewriting it (T18).
     * zh-CN: 插件列表的显示模式: 平铺 (默认), 分栏或分栏 + 平铺 (D2). 不支持分栏的宿主把存储的分栏模式按平铺排版, 不改写存储值 (T18).
     */
    @JvmField
    val PLUGIN_CENTER_DISPLAY_MODE = SettingKey.Enum(
        R.string.key_plugin_center_display_mode, PLUGIN_CENTER, keyChoices(*DISPLAY_MODE_VALUES),
        keyResource(R.string.default_key_explorer_display_mode, "default_key_explorer_display_mode"),
    )

    /**
     * Panes of the split modes in portrait: 1 to 16 (2 by default), laid out up to what the list holds (T5).
     * zh-CN: 竖屏时分栏模式的分栏数: 1 到 16 (默认 2), 排版时不超过列表能容纳的栏数 (T5).
     */
    @JvmField
    val PLUGIN_CENTER_PANES_PORTRAIT = SettingKey.Int(
        R.string.key_plugin_center_panes_portrait, PLUGIN_CENTER, SettingDefault.of(MultiColumnPolicy.DEFAULT_PANES),
    )

    /**
     * Panes of the split modes in landscape: 1 to 16 (2 by default), laid out up to what the list holds (T5).
     * zh-CN: 横屏时分栏模式的分栏数: 1 到 16 (默认 2), 排版时不超过列表能容纳的栏数 (T5).
     */
    @JvmField
    val PLUGIN_CENTER_PANES_LANDSCAPE = SettingKey.Int(
        R.string.key_plugin_center_panes_landscape, PLUGIN_CENTER, SettingDefault.of(MultiColumnPolicy.DEFAULT_PANES),
    )

    /**
     * Columns per pane of "Split + tiled" in portrait: "auto" (the default) or 1 to 16, laid out up to what a pane holds.
     * zh-CN: 竖屏时 "分栏 + 平铺" 的每栏列数: "自动" (默认) 或 1 到 16, 排版时不超过每栏能容纳的列数.
     */
    @JvmField
    val PLUGIN_CENTER_PANE_COLUMNS_PORTRAIT = SettingKey.Enum(
        R.string.key_plugin_center_pane_columns_portrait, PLUGIN_CENTER, keyChoices(*COLUMNS_VALUES),
        keyResource(R.string.default_key_explorer_columns, "default_key_explorer_columns"),
    )

    /**
     * Columns per pane of "Split + tiled" in landscape: "auto" (the default) or 1 to 16, laid out up to what a pane holds.
     * zh-CN: 横屏时 "分栏 + 平铺" 的每栏列数: "自动" (默认) 或 1 到 16, 排版时不超过每栏能容纳的列数.
     */
    @JvmField
    val PLUGIN_CENTER_PANE_COLUMNS_LANDSCAPE = SettingKey.Enum(
        R.string.key_plugin_center_pane_columns_landscape, PLUGIN_CENTER, keyChoices(*COLUMNS_VALUES),
        keyResource(R.string.default_key_explorer_columns, "default_key_explorer_columns"),
    )

    /**
     * The multi-column settings of the plugin lists (mode, columns, panes, columns per pane, and the direction of the
     * pinch shared with the file list), for the dialog "Multi-column" and the pinch gesture.
     * zh-CN: 插件列表的多栏显示设置 (模式, 列数, 分栏数, 每栏列数, 以及与文件列表共用的双指缩放方向), 供对话框 "多栏显示" 与双指缩放使用.
     */
    internal val MULTI_COLUMN: MultiColumnStore = MultiColumnKeys(
        PLUGIN_CENTER_DISPLAY_MODE, DISPLAY_MODE_VALUES,
        PLUGIN_CENTER_COLUMNS_PORTRAIT, PLUGIN_CENTER_COLUMNS_LANDSCAPE,
        PLUGIN_CENTER_PANES_PORTRAIT, PLUGIN_CENTER_PANES_LANDSCAPE,
        PLUGIN_CENTER_PANE_COLUMNS_PORTRAIT, PLUGIN_CENTER_PANE_COLUMNS_LANDSCAPE,
        COLUMNS_VALUES,
        ExplorerKeys.MULTI_COLUMN_PINCH_DIRECTION,
    )

    // --------------------------------------------------------------------- plugin_center_filter_state (P3.1)

    /** The single filter of old versions, read only while none of the filters below is stored (`PluginFilterStore`). */
    @JvmField
    val FILTER_LEGACY_ORDINAL = filterInt("key_\$_plugin_center_filter_state", SettingDefault.of(0))

    @JvmField
    val FILTER_INSTALL_STATE = filterInt(
        "key_\$_plugin_center_filter_install_state",
        SettingDefault.computed("InstallState.ALL.ordinal") { FILTER_ALL_ORDINAL },
    )

    @JvmField
    val FILTER_ENABLED_STATE = filterInt(
        "key_\$_plugin_center_filter_enabled_state",
        SettingDefault.computed("EnabledState.ALL.ordinal") { FILTER_ALL_ORDINAL },
    )

    @JvmField
    val FILTER_MECHANISM_STATE = filterInt(
        "key_\$_plugin_center_filter_mechanism_state",
        SettingDefault.computed("MechanismState.ALL.ordinal") { FILTER_ALL_ORDINAL },
    )

    @JvmField
    val FILTER_SOURCE_STATE = filterInt(
        "key_\$_plugin_center_filter_source_state",
        SettingDefault.computed("SourceState.ALL.ordinal") { FILTER_ALL_ORDINAL },
    )

    @JvmField
    val FILTER_UPDATABLE_ONLY = SettingKey.Bool(
        name = "key_\$_plugin_center_filter_updatable_only", category = PLUGIN_CENTER, default = SettingDefault.of(false),
        store = NamedStores.PLUGIN_CENTER_FILTER_STATE,
    )

    // ----------------------------------------------------------------------- plugin_center_sort_state (P3.1)

    /**
     * The sort memory of one plugin list in the shared file `plugin_center_sort_state`: the primary sort ordinal, the
     * direction per sort column, the secondary sort per primary one, and the secondary sorts of the mechanism and
     * source columns, which keep the names of older versions.
     * zh-CN: 共用文件 `plugin_center_sort_state` 中一个插件列表的排序记忆: 主排序序号, 各排序列的方向, 各主排序的次排序, 以及沿用旧版
     * 名称的机制列与来源列的次排序.
     */
    class PluginSortKeys internal constructor(
        sortName: String,
        ascendingPrefix: String,
        secondaryPrefix: String,
        mechanismSecondaryName: String,
        sourceSecondaryName: String,
    ) {

        /** Ordinal of the primary `PluginCenterFragment.Sort`; an unknown ordinal falls back to the default sort. */
        @JvmField
        val sort = SettingKey.Int(
            name = sortName, category = PLUGIN_CENTER, store = NamedStores.PLUGIN_CENTER_SORT_STATE,
            default = SettingDefault.computed("Sort.defaultPrimarySort().ordinal") { SORT_DEFAULT_PRIMARY_ORDINAL },
        )

        /** Ascending per sort column (`Sort.name`); a missing one is `Sort.defaultAscending` of its column. */
        @JvmField
        val ascending = KeyFamily(ascendingPrefix) { name ->
            SettingKey.Bool(name = name, category = PLUGIN_CENTER, default = SettingDefault.None, store = NamedStores.PLUGIN_CENTER_SORT_STATE)
        }

        /** Secondary sort ordinal per primary sort (`Sort.name`); a missing one is `defaultSecondarySort()` of the primary. */
        @JvmField
        val secondary = KeyFamily(secondaryPrefix) { name ->
            SettingKey.Int(name = name, category = PLUGIN_CENTER, default = SettingDefault.None, store = NamedStores.PLUGIN_CENTER_SORT_STATE)
        }

        @JvmField
        val mechanismSecondary = SettingKey.Int(
            name = mechanismSecondaryName, category = PLUGIN_CENTER, store = NamedStores.PLUGIN_CENTER_SORT_STATE,
            default = SettingDefault.computed("Sort.MECHANISM.defaultSecondarySort().ordinal") { SORT_DEFAULT_SECONDARY_ORDINAL },
        )

        @JvmField
        val sourceSecondary = SettingKey.Int(
            name = sourceSecondaryName, category = PLUGIN_CENTER, store = NamedStores.PLUGIN_CENTER_SORT_STATE,
            default = SettingDefault.computed("Sort.SOURCE.defaultSecondarySort().ordinal") { SORT_DEFAULT_SECONDARY_ORDINAL },
        )

        val keys: List<PrefKey<*>>
            get() = listOf(sort, mechanismSecondary, sourceSecondary)

        val families: List<KeyFamily<*, *>>
            get() = listOf(ascending, secondary)
    }

    /** The list of all plugins (`PluginSortStore`). */
    @JvmField
    val SORT_ALL = PluginSortKeys(
        "key_\$_plugin_center_sort_state",
        "key_\$_plugin_center_sort_state_ascending_",
        "key_\$_plugin_center_sort_state_secondary_",
        "key_\$_plugin_center_sort_state_mechanism_secondary",
        "key_\$_plugin_center_sort_state_source_secondary",
    )

    /** The list of official plugins (`PluginSortStoreOfficial`). */
    @JvmField
    val SORT_OFFICIAL = PluginSortKeys(
        "key_\$_plugin_center_sort_state_official",
        "key_\$_plugin_center_sort_state_official_ascending_",
        "key_\$_plugin_center_sort_state_official_secondary_",
        "key_\$_plugin_center_sort_state_official_mechanism_secondary",
        "key_\$_plugin_center_sort_state_official_source_secondary",
    )

    /** The list of third-party plugins (`PluginSortStoreThirdParty`). */
    @JvmField
    val SORT_THIRD_PARTY = PluginSortKeys(
        "key_\$_plugin_center_sort_state_third_party",
        "key_\$_plugin_center_sort_state_third_party_ascending_",
        "key_\$_plugin_center_sort_state_third_party_secondary_",
        "key_\$_plugin_center_sort_state_third_party_mechanism_secondary",
        "key_\$_plugin_center_sort_state_third_party_source_secondary",
    )

    // ----------------------------------------------------------------- plugin_center_visibility_state (P3.1)

    /** Package names of the hidden plugins (`PluginVisibilityStore`). */
    @JvmField
    val HIDDEN_PACKAGES = SettingKey.StrSet(
        name = "key_\$_plugin_center_hidden_packages", category = PLUGIN_CENTER, default = SettingDefault.of(emptySet()),
        store = NamedStores.PLUGIN_CENTER_VISIBILITY_STATE,
    )

    /** Title of a hidden plugin, per package name, shown by the hidden plugin management page. */
    @JvmField
    val HIDDEN_TITLE = KeyFamily("key_\$_plugin_center_hidden_title_") { name ->
        SettingKey.Str(name = name, category = PLUGIN_CENTER, default = SettingDefault.None, store = NamedStores.PLUGIN_CENTER_VISIBILITY_STATE)
    }

    /** Index source (`PluginIndexSource.name`) of a hidden plugin, per package name. */
    @JvmField
    val HIDDEN_SOURCE = KeyFamily("key_\$_plugin_center_hidden_source_") { name ->
        SettingKey.Str(name = name, category = PLUGIN_CENTER, default = SettingDefault.None, store = NamedStores.PLUGIN_CENTER_VISIBILITY_STATE)
    }

    // -------------------------------------------------------------------------- plugin_launcher_icons (P3.1)

    /**
     * The launcher icon choice per package name: a JSON object with "show", the component "states" and the install
     * identity ("uid", "firstInstallTime"), read and written as org.json text by `PluginLauncherIconController`.
     * zh-CN: 每个包名的启动图标选择: 含 "show", 组件 "states" 与安装身份的 JSON 对象, 由 `PluginLauncherIconController` 以 org.json
     * 文本读写.
     */
    @JvmField
    val LAUNCHER_ICON = KeyFamily.everyName { name ->
        SettingKey.Json(
            name = name, category = PLUGIN_CENTER, jsonType = SettingType.Json(SettingsJson.OBJECT), default = SettingDefault.None,
            store = NamedStores.PLUGIN_LAUNCHER_ICONS,
        )
    }

    // -------------------------------------------------------------------- jvm_source_provider_selection (P3.3)

    /** The exact JVM source provider component chosen for Java (`JvmSourceProviderSelection`; the original key is Java only). */
    @JvmField
    val JVM_SOURCE_EXACT_COMPONENT_JAVA = SettingKey.Str(
        name = "exact_component", category = PLUGIN_CENTER, default = SettingDefault.None, store = NamedStores.JVM_SOURCE_PROVIDER_SELECTION,
    )

    /** The exact JVM source provider component chosen for Kotlin, which never inherits the Java choice. */
    @JvmField
    val JVM_SOURCE_EXACT_COMPONENT_KOTLIN = SettingKey.Str(
        name = "exact_component_kotlin", category = PLUGIN_CENTER, default = SettingDefault.None, store = NamedStores.JVM_SOURCE_PROVIDER_SELECTION,
    )

    // ---------------------------------------------------------------------- default preferences (P3.1)

    /** Package names that have an automatic mount configuration (`PluginMountStore`). */
    @JvmField
    val MOUNT_PACKAGES = SettingKey.StrSet(name = "key_\$_plugin_mount_packages", category = PLUGIN_CENTER, default = SettingDefault.of(emptySet()))

    /** The automatic mount switch per package name. */
    @JvmField
    val MOUNT_ENABLED = KeyFamily("key_\$_plugin_mount_enabled_\$_") { name ->
        SettingKey.Bool(name = name, category = PLUGIN_CENTER, default = SettingDefault.of(false))
    }

    /** The global object name a plugin is mounted as, per package name; missing means the derived default. */
    @JvmField
    val MOUNT_OBJECT_NAME = KeyFamily("key_\$_plugin_mount_object_name_\$_") { name ->
        SettingKey.Str(name = name, category = PLUGIN_CENTER, default = SettingDefault.None)
    }

    /** The mount point per package name; missing means the global scope. */
    @JvmField
    val MOUNT_POINT = KeyFamily("key_\$_plugin_mount_point_\$_") { name ->
        SettingKey.Str(name = name, category = PLUGIN_CENTER, default = SettingDefault.None)
    }

    /** The "check for updates" switch per package name (`PluginUpdateCheckStore`, a setting, appendix C Q13 c). */
    @JvmField
    val UPDATE_CHECK = KeyFamily("key_\$_plugin_update_check_\$_") { name ->
        SettingKey.Bool(name = name, category = PLUGIN_CENTER, default = SettingDefault.of(true))
    }

    /**
     * The ABI chosen in "Choose ABI to download and install" per package name (`PluginAbiChoiceStore`, docs/feedback-680/ROADMAP.md
     * P31.3, Q176): an ABI name or `universal`; missing means automatic. Updates and prefetches install the package of this ABI.
     * zh-CN: 每个包名在 "选择 ABI 下载安装" 中所选的 ABI (`PluginAbiChoiceStore`, docs/feedback-680/ROADMAP.md P31.3, Q176): ABI 名称或
     * `universal`; 缺失表示自动. 更新与预取都安装该 ABI 的包.
     */
    @JvmField
    val ABI_CHOICE = KeyFamily("key_\$_plugin_abi_choice_\$_") { name ->
        SettingKey.Str(name = name, category = PLUGIN_CENTER, default = SettingDefault.None)
    }

    /**
     * The variant priority per normalized engine key: a JSON array of package names, read and written as org.json
     * text by `PluginVariantPriorityStore`.
     * zh-CN: 每个规范化引擎键的变体优先级: 包名组成的 JSON 数组, 由 `PluginVariantPriorityStore` 以 org.json 文本读写.
     */
    @JvmField
    val VARIANT_PRIORITY = KeyFamily("key_\$_plugin_variant_priority_\$_") { name ->
        SettingKey.Json(name = name, category = PLUGIN_CENTER, jsonType = SettingType.Json(SettingsJson.STRING_LIST), default = SettingDefault.of(emptyList()))
    }

    // ---------------------------------------------------- plugin_center_enable_state (P3.1, plugin_enable_state)

    /** Enabled per package name (`PluginEnableStore`); a missing one is the default the caller passes (true unless a policy says otherwise). */
    @JvmField
    val PLUGIN_ENABLED = KeyFamily("key_\$_enabled_plugin_\$_") { name ->
        SettingKey.Bool(name = name, category = PLUGIN_ENABLE_STATE, default = SettingDefault.of(true), store = NamedStores.PLUGIN_CENTER_ENABLE_STATE)
    }

    /** Switched off because the plugin could not be reached, not by the user (`PluginEnableSuspension`); removed otherwise. */
    @JvmField
    val PLUGIN_SUSPENDED = KeyFamily("key_\$_suspended_plugin_\$_") { name ->
        SettingKey.Bool(name = name, category = PLUGIN_ENABLE_STATE, default = SettingDefault.of(false), store = NamedStores.PLUGIN_CENTER_ENABLE_STATE)
    }

    /**
     * Why Plugin Center suspended the plugin (`PluginSuspensionReason.encode`: the error code name, a newline, the message),
     * kept and removed with [PLUGIN_SUSPENDED] (docs/issues/ROADMAP.md P25, D25).
     */
    @JvmField
    val PLUGIN_SUSPENDED_REASON = KeyFamily("key_\$_suspended_plugin_reason_\$_") { name ->
        SettingKey.Str(name = name, category = PLUGIN_ENABLE_STATE, default = SettingDefault.None, store = NamedStores.PLUGIN_CENTER_ENABLE_STATE)
    }

    // ------------------------------------------------------------------------------ states (P3.1, `other`)

    /** Last install time per package name (`PluginRecentStore`); 0 or missing means unknown. */
    @JvmField
    val LAST_INSTALL_TIME = KeyFamily("key_\$_last_install_time_\$_") { name ->
        StateKey.long(name = name, default = SettingDefault.of(0L), store = NamedStores.PLUGIN_CENTER_RECENT)
    }

    /** Last uninstall time per package name (`PluginRecentStore`); 0 or missing means unknown. */
    @JvmField
    val LAST_UNINSTALL_TIME = KeyFamily("key_\$_last_uninstall_time_\$_") { name ->
        StateKey.long(name = name, default = SettingDefault.of(0L), store = NamedStores.PLUGIN_CENTER_RECENT)
    }

    /** First install times of the packages seen, as an org.json object text (`PluginCenterAttentionStore`). */
    @JvmField
    val ATTENTION_KNOWN_FIRST_INSTALL_TIMES = StateKey.json(
        name = "known_first_install_times", type = SettingType.Json(SettingsJson.OBJECT), default = SettingDefault.None,
        store = NamedStores.PLUGIN_CENTER_ATTENTION,
    )

    /** Index sources already compared once (`PluginCenterAttentionStore`). */
    @JvmField
    val ATTENTION_INITIALIZED_SOURCES = StateKey.strSet(name = "initialized_sources", default = SettingDefault.None, store = NamedStores.PLUGIN_CENTER_ATTENTION)

    /** The current pins as an org.json array text (`PluginCenterAttentionStore`). */
    @JvmField
    val ATTENTION_PINS = StateKey.json(
        name = "pins", type = SettingType.Json(SettingsJson.ARRAY), default = SettingDefault.None, store = NamedStores.PLUGIN_CENTER_ATTENTION,
    )

    /**
     * The sort memory of the Plugin Center panes after the first one (docs/multi-column/ROADMAP.md P4.2), as an org.json
     * array whose element n - 1 is pane n (`PluginCenterPaneMemory`); pane 0 uses [SORT_ALL], [SORT_OFFICIAL] and
     * [SORT_THIRD_PARTY]. State of the page, not exported with the plugin_center category.
     */
    @JvmField
    val PANE_SORTS = StateKey.json(
        name = "key_\$_plugin_center_pane_sorts", type = SettingType.Json(SettingsJson.ARRAY), default = SettingDefault.of(emptyList()),
        store = NamedStores.PLUGIN_CENTER_SORT_STATE,
    )

    /**
     * The filters of the Plugin Center panes after the first one (docs/multi-column/ROADMAP.md P4.2), as an org.json array
     * whose element n - 1 is pane n (`PluginCenterPaneMemory`); pane 0 uses the filter keys above. State of the page, not
     * exported with the plugin_center category.
     */
    @JvmField
    val PANE_FILTERS = StateKey.json(
        name = "key_\$_plugin_center_pane_filters", type = SettingType.Json(SettingsJson.ARRAY), default = SettingDefault.of(emptyList()),
        store = NamedStores.PLUGIN_CENTER_FILTER_STATE,
    )

    override val keys: List<PrefKey<*>> = listOf(
        PLUGIN_CENTER_SHOW_OFFICIAL_PLUGINS, PLUGIN_CENTER_SHOW_THIRD_PARTY_PLUGINS, PLUGIN_CENTER_AUTO_CHECK_UPDATES, PLUGIN_CENTER_PREFETCH_UPDATES,
        PLUGIN_CENTER_COLUMNS_PORTRAIT, PLUGIN_CENTER_COLUMNS_LANDSCAPE,
        PLUGIN_CENTER_DISPLAY_MODE, PLUGIN_CENTER_PANES_PORTRAIT, PLUGIN_CENTER_PANES_LANDSCAPE,
        PLUGIN_CENTER_PANE_COLUMNS_PORTRAIT, PLUGIN_CENTER_PANE_COLUMNS_LANDSCAPE,
        FILTER_LEGACY_ORDINAL, FILTER_INSTALL_STATE, FILTER_ENABLED_STATE, FILTER_MECHANISM_STATE, FILTER_SOURCE_STATE, FILTER_UPDATABLE_ONLY,
    ) + SORT_ALL.keys + SORT_OFFICIAL.keys + SORT_THIRD_PARTY.keys + listOf(
        HIDDEN_PACKAGES, MOUNT_PACKAGES, JVM_SOURCE_EXACT_COMPONENT_JAVA, JVM_SOURCE_EXACT_COMPONENT_KOTLIN,
        ATTENTION_KNOWN_FIRST_INSTALL_TIMES, ATTENTION_INITIALIZED_SOURCES, ATTENTION_PINS, PANE_SORTS, PANE_FILTERS,
    )

    override val families: List<KeyFamily<*, *>> = SORT_ALL.families + SORT_OFFICIAL.families + SORT_THIRD_PARTY.families + listOf(
        HIDDEN_TITLE, HIDDEN_SOURCE, LAUNCHER_ICON,
        MOUNT_ENABLED, MOUNT_OBJECT_NAME, MOUNT_POINT, UPDATE_CHECK, ABI_CHOICE, VARIANT_PRIORITY,
        PLUGIN_ENABLED, PLUGIN_SUSPENDED, PLUGIN_SUSPENDED_REASON,
        LAST_INSTALL_TIME, LAST_UNINSTALL_TIME,
    )

    /**
     * The column setting of the plugin lists for [landscape] or portrait: 0 for "auto", else 1 to 16. A stored key that
     * is no choice (an old or hand-written value) reads as "auto". A value above what the display holds is kept and
     * tightened when laid out (docs/multi-column/ROADMAP.md D1).
     * zh-CN: 插件列表横屏或竖屏的列数设置: "自动" 为 0, 否则为 1 到 16. 存储的键不在候选项中 (旧值或手工写入) 时读作 "自动". 超过
     * 显示屏能容纳的值照样保留, 排版时收紧 (docs/multi-column/ROADMAP.md D1).
     */
    @JvmStatic
    fun columnsSetting(landscape: Boolean): Int {
        val stored = try {
            columnsKey(landscape).storedKeyOrDefault()
        } catch (_: ClassCastException) {
            return 0
        }
        return COLUMNS_VALUES.indexOfFirst { keyOf(it) == stored }.coerceAtLeast(0)
    }

    /**
     * Stores the column setting [columns] (0 for "auto", 1 to 16) of the plugin lists for [landscape] or portrait.
     * zh-CN: 为插件列表的横屏或竖屏写入列数设置 [columns] ("自动" 为 0, 或 1 到 16).
     */
    @JvmStatic
    fun setColumnsSetting(landscape: Boolean, columns: Int) {
        require(columns in COLUMNS_VALUES.indices) { "Unsupported column setting $columns" }
        columnsKey(landscape).set(keyOf(COLUMNS_VALUES[columns]))
    }

    private fun columnsKey(landscape: Boolean) = if (landscape) PLUGIN_CENTER_COLUMNS_LANDSCAPE else PLUGIN_CENTER_COLUMNS_PORTRAIT

    private fun filterInt(name: String, default: SettingDefault<Int>) =
        SettingKey.Int(name = name, category = PLUGIN_CENTER, default = default, store = NamedStores.PLUGIN_CENTER_FILTER_STATE)
}
