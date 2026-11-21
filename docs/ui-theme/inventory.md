# 页面盘点与核心集清单 (ui-theme P0.4)

- 盘点: 2026-11-21, 子会话 ui-theme-p0-inventory (local_88eab795-a435-476d-9f38-a4e6d2110ef3); 只读代码, 没有构建.
- 基线: 宿主 `master@7214bacfb`, `VERSION_NAME=6.8.1`, `VERSION_BUILD=6642`; 源集布局是 inrt-slim P4.3 - P4.5 (2026-11-20) 之后的布局. inrt-slim 的 P6 还在搬文件, 路径以后会变, 以类名为准.
- 口径: 宿主 appRelease 的合并清单 (直接读 `app/src/main`, `app/src/app` 两份源清单; `app/src/target37` 没有 Activity), debug 专用的探针页单列.
- 路径缩写: 表格里的路径相对 `org/autojs/autojs/`, 源集一栏写 main (两个风味共用) / app (宿主专用) / appDebug / debug; `~.` = `org.autojs.autojs.`.
- 用途: Q17 (核心集清单) 的依据; P3 / P7 的分组与范围; P3 / P7 每条验收时逐项核对的操作清单 (第 4.3 节).

## 1. 结论

1. 合并清单里有 80 个 Activity (main 13, app 67) 与 3 个 activity-alias (两个启动器图标别名指向 `~.ui.splash.SplashActivity`, Tasker 的 `PluginActivity` 指向 `TaskPrefEditActivity`); debug 构建另有 12 个探针 / 冒烟页 (appDebug 2, debug 10), 不迁移.
2. 归类: 核心集 18 个 Activity, 加上主页的 4 个标签页与抽屉共 23 页; 后续批 36 个 Activity (P7.1 - P7.6); 不迁移 26 个 (透明跳板 16, 脚本界面 6, 打包应用 3, 编辑器 1).
3. 对话框构造 472 处, 分布在 172 个文件: `MaterialDialog.Builder(` 415 处 (与立项数字一致), 其子类的构造 57 处 (`NotAskAgainDialog.Builder` 15, `FileChooserDialogBuilder` 13, `InspectorDialogBuilder` 12, 其余 9 种 17). `ThemeColorMaterialDialogBuilder` 现在没有直接构造 (只剩类声明). 带自定义内容 (`customView`) 62 处. 另有 `AlertDialog` 6 处 (4 个文件, 都在 `engine/` 与 `inrt/`), BottomSheet 2 个文件, `PopupMenu` 16 处 (15 个文件), `PopupWindow` 1 处.
4. 472 处按文件分到互不重叠的组: 核心集 263 处 (P3.1 - P3.6 各自 231 处, 核心集共用的对话框件 P3.8 32 处), 后续批 143 处 (P7.1 - P7.8), 不迁移 66 处 (编辑器 63, 脚本对话框模块 2, 打包应用 1).
5. 核心集用到 11 份菜单 XML 与 13 处弹出菜单 (`PopupMenu` / `PopupWindow`); 引用核心集页面或其独占文件的设备测试 133 个文件.
6. 宿主自有的悬浮窗 (P7.7) 82 个文件, 对话框 21 处; 悬浮控制台可被脚本的 `console.setXxx` 系列方法改外观, 与 D10 有交叉, 登记 Q40. 编辑器里的 63 处对话框处在 D6 (对话框逐个改写) 与 D14 (编辑器外框跟随编辑器主题) 的交叉上, 登记 Q46.
7. 在途重叠: plugin-center 第三期已于 2026-11-21 全部完成, 宿主侧不再冲突; 冲突转到 inrt-slim 第二步: P6.15 把插件中心 (P3.6 的 165 个文件所在的 `core/plugin/center`) 从 main 搬到 app, P6.16 搬 `network` 更新检查 (P3.8), P6.14 搬文件管理 (P3.2), P6.17 搬历史 / 回收站界面, wdullaer 与导入 / 备份 (P7.2, P7.4, P3.4 的导入导出), P6.11 改 `ApkBuilder` (P7.3 的打包页是它的验收页). 各条的先后见第 9.3 节.

## 2. 口径与方法

- Activity: 解析源清单的 `<activity>` 与 `<activity-alias>`; 类所在文件按包名与类名在 `app/src/<源集>/java` 下查找, 一个文件声明多个 Activity 的 (例如 `engine/RuntimeAgentAccessActivity.kt`) 按声明所在文件.
- 对话框调用点: 源码 (去掉注释) 里 `MaterialDialog.Builder(` 与其子类构造表达式的个数, 不计类声明与 `super` 调用. 子类 (2026-11-21 用 grep 核对): `AppLevelThemeDialogBuilder`, `CircularMenuOperationDialogBuilder`, `JsDialogBuilder`, `BlockedMaterialDialog.Builder`, `InspectorDialogBuilder`, `WindowSwitchingDialog`, `NotAskAgainDialog.Builder`, `ThemeColorMaterialDialog.Builder`, `FragmentHostMaterialDialog.Builder`, `CommonMarkdownView.DialogBuilder`, `ClassSearchDialogBuilder`, `CodeEvaluateDialogBuilder`, `FindOrReplaceDialogBuilder`, `TextSizeSettingDialogBuilder`, `FileChooserDialogBuilder`, `ScheduledRestartSettingsDialogBuilder`, `WorkingDirectoryDialogBuilder`, `ThemeColorMaterialDialogBuilder`, 以及 `UpdateChecker` 里的 `Pending` / `Prompt` / `Update`. 包装类 (例如 `EditorThresholdDialogBuilder`, `RetentionLimitDialogBuilder`) 不是子类, 它们内部的 `MaterialDialog.Builder(` 计在包装类所在文件.
- 分组 (第 9 节): 每个源文件按路径规则归入唯一的组 (先匹配的优先), 所以各组文件互不重叠; 对话框数是组内文件的合计.
- 页面归属: 在组内按类名引用 (含布局 XML 与 preference XML 里写的类) 做多源最短路, 每个文件归最近的页面; 与两个以上页面等距的记为 "组内共用", 页面引用图到不了的 (经反射, 登记表或清单接入) 记为 "不可达". 页面一栏的对话框数只计归属本页的文件; 组的合计以第 9 节的表为准.
- 布局: 页面文件里的 `R.layout.*` 与 ViewBinding 类名对应的布局, 含 `<include>`; 自有控件是这些布局里 `org.autojs.*` 的控件 (不含 androidx 与 Material 控件).
- 设备测试: `app/src/androidTest` 与 `app/src/androidTestApp` 中引用该页类或其独占文件中的类 (全名, 或同包的简单类名) 的测试文件; 只表示 "改这一页时要跑", 不表示测试覆盖了该页的界面.
- 统计脚本只在会话的临时目录里运行过, 没有入库; 数字可以按上述口径用 grep 复核. 盘点的时间点之后新增的页面与对话框, 由 P3 / P7 各条开工时补进本文件.

## 3. 归类汇总

| 类别 | Activity 数 | 说明 |
|---|---|---|
| 核心集 (P3.1 - P3.6) | 18 (+ 主页子页 5) | 主页框架 1, 文档全屏页 1, 日志 1, 设置 9, 插件中心 6; 主页的 文件 / 文档 / 插件 / 任务 标签页与抽屉 |
| 后续批 (P7.1 - P7.6) | 36 | 主题色 9, 存储 5, 项目与打包 3, 定时任务 / 快捷方式 / 小组件 4, 错误与诊断 4, 零散 11 |
| 不迁移: 透明跳板 | 16 | 无界面或只弹对话框的中转页; 它们弹出的对话框随所在包的组迁移 (T20) |
| 不迁移: 脚本界面 | 6 | D10 |
| 不迁移: 打包应用 | 3 | D7 (`inrt/` 的启动页, 日志页, 设置页) |
| 不迁移: 编辑器 | 1 | Q15 (编辑器外框跟随编辑器主题) |
| 调试构建专用 | 12 | 探针与冒烟, 不进正式包 |
| 合计 | 80 (+ debug 12) | 另有 3 个 activity-alias 随目标页 |

## 4. 核心集 (Q17)

### 4.1 清单

按 D5 的口径 (主页: 文件, 任务, 文档外框, 抽屉; 设置一族; 日志; 插件中心一族; 以及它们用到的对话框与菜单):

- 主页 (P3.1 - P3.3, 5 页 + 1 个 Activity): `MainActivity` 外框 (顶栏, 标签页, 悬浮按钮), 抽屉, 文件标签页, 文档标签页, 任务标签页; 主页的 "插件" 标签页归 P3.6.
- 文档全屏页 (P3.3, 1 页): `DocumentationActivity` (只迁外框, 内容是网页).
- 设置一族 (P3.4, 9 页): 设置主页 `PreferencesActivity` 与从它直接进入的 8 个子页: 代码编辑器设置, 开发者选项, 回收站与版本历史设置, 文件菜单自定义, 关于, 发行历史, 生成代码模型, 设置导入导出. 二级页 (开发者选项 > 内存诊断 / 进程退出记录 / 无响应报告, 代码编辑器设置 > 符号栏) 与 "设置 > 主题色" 进入的主题色页面不在核心集 (P7.1, P7.5, P7.6).
- 日志 (P3.5, 1 页): `LogActivity`.
- 插件中心一族 (P3.6, 6 页 + 1 个标签页): 插件中心页, 插件中心设置, 插件通用设置页, 使用说明, 关于插件与开发者, 变体优先级; 主页 "插件" 标签页. 插件中心列表 (`PluginCenterFragment`) 由插件中心页与 "插件" 标签页共用.
- 对话框: P3.1 - P3.6 各组文件里的 231 处 + 核心集共用的对话框件 (P3.8) 32 处 = 263 处, 其中自定义内容 37 处 (逐文件清单见第 8 节).
- 菜单: 11 份菜单 XML (`menu_main`, `menu_dir_options`, `menu_script_options`, `menu_sort_options`, `menu_display_release_history`, `menu_codegen_models`, `menu_console`, `menu_console_multi_select`, `menu_embedded_console_more`, `menu_plugin_center`, `menu_plugin_instruction`) 与 13 处弹出菜单 (文件页 7, 设置 2, 日志 2, 插件中心 2).

合计 23 页 (18 个 Activity + 5 个主页子页), 比立项时 "约 30 页" 的估计少, 差别在于立项时把设置的二级页与主题色页也算了进去.

### 4.2 逐页

列的含义见第 2 节. "组内共用" 与 "不可达" 的文件及其对话框:

- P3.1: 组内被多页共用 12 个文件 (对话框 6), 页面引用图不可达 12 个文件 (对话框 1; 多为经反射, XML 或登记表接入的类)
- P3.2: 组内被多页共用 14 个文件 (对话框 0), 页面引用图不可达 5 个文件 (对话框 2; 多为经反射, XML 或登记表接入的类)
- P3.3: 组内被多页共用 3 个文件 (对话框 1), 页面引用图不可达 1 个文件 (对话框 1; 多为经反射, XML 或登记表接入的类)
- P3.4: 组内被多页共用 7 个文件 (对话框 4), 页面引用图不可达 20 个文件 (对话框 9; 多为经反射, XML 或登记表接入的类)
- P3.5: 组内被多页共用 0 个文件 (对话框 0), 页面引用图不可达 7 个文件 (对话框 0; 多为经反射, XML 或登记表接入的类)
- P3.6: 组内被多页共用 41 个文件 (对话框 16), 页面引用图不可达 8 个文件 (对话框 1; 多为经反射, XML 或登记表接入的类)

#### P3.1 主页框架, 抽屉与首次启动向导

| 类 (`~.` = `org.autojs.autojs.`) | 源集 | 逻辑所在文件 (本页独占的文件数与行数) | 主题 | 布局 (含本页独占文件用到的) | 对话框 (cv = customView) | 弹出菜单 | 菜单 XML | 自有控件 | 设备测试 |
|---|---|---|---|---|---|---|---|---|---|
| `~.ui.main.MainActivity` | app | `ui/main/MainActivity.kt` (4 个文件, 947 行) | AppTheme.FullScreen | activity_main, item_floating_action_menu | 0 | - | menu_main | FloatingActionMenu, PluginFloatingActionMenu, ScrollControllableViewPager, ThemeColorFloatingActionButton, ThemeColorToolbar | DebugAdapterToolDeviceTest, BatchRenameNewerHostPluginDeviceTest, PluginCenterMultiSelectDeviceTest 等 25 个 |
| `主页 > 抽屉 (DrawerFragment)` | app | `ui/main/drawer/DrawerFragment.kt` (49 个文件, 10108 行) | (主页标签页 / 抽屉, Fragment) | a11y_service_manager_entry_item, a11y_service_manager_switch_item, connection_manager_client_item, connection_manager_header_button 等 9 个 | 18 (cv 1) | - | - | PrefSwitch, ThemeColorScrollView | McpRemoteServerTest, DebugAdapterToolDeviceTest, DebugAdapterAndroidConformanceTest 等 6 个 |

#### P3.2 文件管理器

| 类 (`~.` = `org.autojs.autojs.`) | 源集 | 逻辑所在文件 (本页独占的文件数与行数) | 主题 | 布局 (含本页独占文件用到的) | 对话框 (cv = customView) | 弹出菜单 | 菜单 XML | 自有控件 | 设备测试 |
|---|---|---|---|---|---|---|---|---|---|
| `主页 > 文件 (ExplorerFragment)` | app | `ui/main/scripts/ExplorerFragment.kt` (85 个文件, 21599 行) | (主页标签页 / 抽屉, Fragment) | dialog_explorer_pdf_searchable, dialog_script_loop, explorer_category, explorer_directory 等 10 个 | 72 (cv 6) | 7 | menu_dir_options, menu_script_options, menu_sort_options | ExplorerPathBar, ExplorerProjectToolbar, ExplorerRowLayout, ExplorerView, FirstCharView 等 7 个 | ArchiveEntryMaterializerAndroidTest, ExplorerArchiveInputSessionInstrumentationTest, ExplorerArchiveVolumeSourceDeviceTest 等 20 个 |

#### P3.3 任务页与文档页

| 类 (`~.` = `org.autojs.autojs.`) | 源集 | 逻辑所在文件 (本页独占的文件数与行数) | 主题 | 布局 (含本页独占文件用到的) | 对话框 (cv = customView) | 弹出菜单 | 菜单 XML | 自有控件 | 设备测试 |
|---|---|---|---|---|---|---|---|---|---|
| `~.ui.doc.DocumentationActivity` | app | `ui/doc/DocumentationActivity.kt` (1 个文件, 119 行) | AppTheme.FullScreen | activity_documentation | 0 | - | - | EWebView, OfflineDocsUnavailableView | HostPagesSmokeDeviceTest, HostUiSmokeDeviceTest |
| `主页 > 文档 (DocumentationFragment)` | app | `ui/doc/DocumentationFragment.kt` (1 个文件, 161 行) | (主页标签页 / 抽屉, Fragment) | fragment_online_docs | 0 | - | - | EWebView, OfflineDocsUnavailableView | - |
| `主页 > 任务 (TaskManagerFragment)` | app | `ui/main/task/TaskManagerFragment.kt` (4 个文件, 1083 行) | (主页标签页 / 抽屉, Fragment) | dialog_code_generate_option_group, explorer_first_char_icon, fragment_task_manager, task_list_recycler_view_item | 0 | - | - | FirstCharView, TaskListRecyclerView, ThemeColorSwipeRefreshLayout | NodeMediaProjectInstrumentationTest, PathDisplayInstrumentationTest |

#### P3.4 设置一族

| 类 (`~.` = `org.autojs.autojs.`) | 源集 | 逻辑所在文件 (本页独占的文件数与行数) | 主题 | 布局 (含本页独占文件用到的) | 对话框 (cv = customView) | 弹出菜单 | 菜单 XML | 自有控件 | 设备测试 |
|---|---|---|---|---|---|---|---|---|---|
| `~.ui.settings.DisplayReleaseHistoryActivity` | app | `ui/settings/DisplayReleaseHistoryActivity.kt` (5 个文件, 1076 行) | AppTheme.Settings | activity_display_release_history, item_release_history | 3 | - | menu_display_release_history | ThemeColorToolbar | PluginSettingsBridgeDeviceTest, HostUiSmokeDeviceTest, PluginReleaseHistoryDeviceTest |
| `~.ui.settings.AboutActivity` | app | `ui/settings/AboutActivity.kt` (2 个文件, 255 行) | AppTheme.Settings | activity_about, activity_about_function_buttons | 2 | - | - | CopyrightTextView, ThemeColorToolbar | ComposeUiControlsTest, ComposeUiLoaderTest, EpubReaderRoundTripTest 等 7 个 |
| `~.ui.settings.PreferencesActivity` | app | `ui/settings/PreferencesActivity.kt` (30 个文件, 1808 行) | AppTheme.Settings | activity_preferences, dialog_scheduled_restart_settings, dialog_screen_capture_request_delay_settings, pref_working_directory 等 5 个 | 17 (cv 2) | - | - | ThemeColorRadioButton, ThemeColorSeekBar, ThemeColorSwitch, ThemeColorToolbar | LocalNetworkPermissionDeviceTest, HostPagesSmokeDeviceTest |
| `~.ui.settings.CodeEditorSettingsActivity` | app | `ui/settings/CodeEditorSettingsActivity.kt` (20 个文件, 1660 行) | AppTheme.Settings | dialog_editor_threshold_settings | 7 | - | - | ThemeColorSeekBar | AceEditorLanguageSettingsDeviceTest |
| `~.ui.settings.TrashAndVersionHistorySettingsActivity` | app | `ui/settings/TrashAndVersionHistorySettingsActivity.kt` (5 个文件, 274 行) | AppTheme.Settings | - | 0 | - | - | - | HostPagesSmokeDeviceTest |
| `~.ui.settings.ExplorerMenuCustomizationActivity` | app | `ui/settings/ExplorerMenuCustomizationActivity.kt` (2 个文件, 460 行) | AppTheme.Settings | fragment_explorer_menu_customization, item_explorer_menu_customization | 6 | 2 | menu_dir_options, menu_script_options | ThemeColorSwitch | - |
| `~.ui.settings.codegen.CodeGenModelsActivity` | app | `ui/settings/codegen/CodeGenModelsActivity.kt` (5 个文件, 1030 行) | AppTheme.Settings | activity_codegen_models | 0 (cv 2) | - | menu_codegen_models | ThemeColorToolbar | CodeGenModelsDeviceTest |
| `~.ui.settings.DeveloperOptionsActivity` | app | `ui/settings/DeveloperOptionsActivity.kt` (11 个文件, 982 行) | AppTheme.Settings | activity_developer_options | 6 | - | - | ThemeColorToolbar | - |
| `~.ui.settings.transfer.SettingsTransferActivity` | app | `ui/settings/transfer/SettingsTransferActivity.kt` (24 个文件, 4826 行) | 默认 (AppTheme) | activity_preferences, dialog_companion_export_form, dialog_companion_export_page, dialog_settings_category_picker 等 8 个 | 16 (cv 10) | - | - | ThemeColorCheckBox, ThemeColorTextInputLayout, ThemeColorToolbar | HostUiSmokeDeviceTest, CompanionPackDeviceTest, CompanionPackExportWizardDeviceTest |

#### P3.5 日志页

| 类 (`~.` = `org.autojs.autojs.`) | 源集 | 逻辑所在文件 (本页独占的文件数与行数) | 主题 | 布局 (含本页独占文件用到的) | 对话框 (cv = customView) | 弹出菜单 | 菜单 XML | 自有控件 | 设备测试 |
|---|---|---|---|---|---|---|---|---|---|
| `~.ui.log.LogActivity` | app | `ui/log/LogActivity.kt` (16 个文件, 3923 行) | AppTheme.FullScreen | activity_log, console_view, console_view_item, dialog_console_settings | 6 (cv 1) | 1 | menu_console, menu_console_multi_select, menu_embedded_console_more | ConsoleView, ThemeColorFloatingActionButton, ThemeColorSeekBar, ThemeColorSwitch, ThemeColorToolbar | ParcelPluginRoundTripDeviceTest, ConsoleViewLayoutDeviceTest, ConsoleViewStackFrameLinkDeviceTest 等 45 个 |

#### P3.6 插件中心一族

| 类 (`~.` = `org.autojs.autojs.`) | 源集 | 逻辑所在文件 (本页独占的文件数与行数) | 主题 | 布局 (含本页独占文件用到的) | 对话框 (cv = customView) | 弹出菜单 | 菜单 XML | 自有控件 | 设备测试 |
|---|---|---|---|---|---|---|---|---|---|
| `~.core.plugin.center.PluginCenterActivity` | app | `core/plugin/center/PluginCenterActivity.kt` (2 个文件, 334 行) | AppTheme.Settings | activity_plugin_center | 0 | - | menu_plugin_center | ThemeColorToolbar | PluginCenterActionPositionDeviceTest, PluginCenterCategoryDeviceTest, PluginCenterDeferredPageDeviceTest 等 19 个 |
| `~.core.plugin.center.PluginCenterSettingsActivity` | app | `core/plugin/center/PluginCenterSettingsActivity.kt` (6 个文件, 716 行) | AppTheme.Settings | activity_plugin_center_settings | 5 | - | - | ThemeColorToolbar | PluginCenterUpdateEntriesDeviceTest, PluginCenterColumnsDeviceTest, HostPagesSmokeDeviceTest |
| `~.core.plugin.center.PluginSettingsActivity` | app | `core/plugin/center/PluginSettingsActivity.kt` (3 个文件, 1893 行) | AppTheme.Settings | activity_plugin_settings, dialog_plugin_mount_input, preference_custom | 10 (cv 1) | - | - | ThemeColorToolbar | PluginCenterActionPositionDeviceTest, PluginSettingsPageDeviceTest, PluginSettingsBridgeDeviceTest |
| `~.core.plugin.center.PluginInstructionActivity` | app | `core/plugin/center/PluginInstructionActivity.kt` (4 个文件, 508 行) | AppTheme.Settings | activity_plugin_instruction, item_plugin_instruction_code_block | 1 | - | menu_plugin_instruction | CommonMarkdownView, ThemeColorCheckBox, ThemeColorToolbar | PluginSettingsBridgeDeviceTest, PopupOverlayDisabledItemsDeviceTest |
| `~.core.plugin.center.PluginAboutActivity` | app | `core/plugin/center/PluginAboutActivity.kt` (13 个文件, 2441 行) | AppTheme.Settings | activity_plugin_about, item_plugin_about_developer, item_plugin_about_function_button | 1 | - | - | PluginIconView, ThemeColorToolbar | OfficialCatalogPresentationDeviceTest, OfficialPluginCatalogDeviceTest, PluginCenterDeferredPageDeviceTest 等 10 个 |
| `~.core.plugin.center.PluginVariantPriorityActivity` | app | `core/plugin/center/PluginVariantPriorityActivity.kt` (4 个文件, 1065 行) | AppTheme.Settings | activity_plugin_variant_priority, plugin_variant_priority_item | 0 | - | - | ThemeColorToolbar | PluginAutoWakeDeviceTest, ThreeStoveAgentEntryDeviceTest, EpubPluginCenterEntryDeviceTest 等 5 个 |
| `主页 > 插件 (PluginFragment)` | app | `ui/main/plugin/PluginFragment.kt` (11 个文件, 1928 行) | (主页标签页 / 抽屉, Fragment) | dialog_wizard, fragment_plugin, item_floating_action_menu, plugin_install_wizard_header_item 等 5 个 | 2 (cv 1) | - | - | PluginIconView, ThemeColorCheckBox, ThemeColorFloatingActionButton, ThemeColorSwipeRefreshLayout, TopAlignedRowLayout | PluginCenterColumnsDeviceTest, PluginHostVersionPromptDeviceTest, PluginLauncherIconDeviceTest 等 7 个 |
| `插件中心列表 (PluginCenterFragment)` | main | `core/plugin/center/PluginCenterFragment.kt` (70 个文件, 9093 行) | (主页标签页 / 抽屉, Fragment) | dialog_plugin_update_all, fragment_plugin_center, plugin_center_recycler_view_item, plugin_center_selection_action 等 8 个 | 17 (cv 1) | 1 | - | PluginCenterUpdateLine, PluginIconView, ThemeColorCheckBox, ThemeColorHorizontalScrollView, ThemeColorSwipeRefreshLayout 等 7 个 | ThreeStoveAgentEntryDeviceTest, OfficialPluginCatalogDeviceTest, PluginCenterActionPositionDeviceTest 等 40 个 |

### 4.3 操作清单 (P3 各条验收时逐项核对)

每页列出界面上能做的操作; 菜单与设置项由 XML 抽取 (简体中文文案), 其余从代码归纳. P3 的验收要求每一项在经典与新风格下结果一致.

#### 主页框架 (`MainActivity`, P3.1)

- 顶栏: 标题随当前标签页变化; 左侧按钮开 / 关抽屉; 溢出菜单见下.
- 标签页: 文件 / 文档 / 插件 / 任务 四页 (ViewPager + TabLayout), 左右滑动与点按切换, 切换后各页的 onPageSelected / onPageSettled.
- 悬浮按钮: 文件页展开 `FloatingActionMenu` (新建文件 / 文件夹 / 导入 / 项目), 插件页为 `PluginFloatingActionMenu` (从文件安装等), 其余页隐藏; 列表多选时隐藏.
- 返回键: 抽屉打开时先关抽屉, 子页面可拦截 (例如文件页回到上级目录), 否则 "再按一次退出".
- 前台时保持亮屏 (设置项 `key_keep_screen_on_when_in_foreground`); 首次启动的设置向导与权限向导 (`ui/wizard/`) 从这里弹出.
- 菜单 `menu_main`: 日志 / 搜索 / 上一个 / 下一个

#### 抽屉 (`DrawerFragment`, P3.1)

- 服务: 无障碍服务 / 前台服务 (开关, 无障碍异常时的诊断对话框与受限设置引导).
- 工具: 悬浮按钮 / 指针位置 / 屏幕取色 / 终端 (开关或入口; 终端插件缺失或不兼容时提示).
- 远程连接: 客户端模式 (扫码或输入地址, `JsonSocketClientTool`) / 服务端模式 / MCP 服务 / 调试适配器 (开关与管理对话框).
- 权限: 分组标题右侧 "权限向导"; 通知 / 通知使用权 / 局域网 / 所有文件访问 / 使用情况访问 / 忽略电池优化 / 悬浮窗 / 小米与 vivo 后台弹出 / 修改系统设置 / 修改安全设置 / 媒体投影 / Shizuku (每项开关, 多数跳系统页面或经 ADB / Root / Shizuku 授权).
- 外观: 自动夜间模式 / 夜间模式 / 前台保持亮屏 / 主题色 (进 P7.1 的主题色页).
- 文件: 回收站 / 版本历史 (进 P7.2).
- 关于: 关于应用与开发者 (进 AboutActivity).

#### 文件页 (`ExplorerFragment` 与 `ui/explorer/`, P3.2)

- 路径栏: 逐级跳转, 路径菜单 (`ExplorerPathMenu`, PopupWindow), 返回上级.
- 列表: 分类标题 (目录 / 文件, 标题行的弹出菜单), 点按打开 (脚本进编辑器或运行, 其他文件按类型交给预览插件: 文档, 视频, 播放列表, PDF), 行内 "更多" 弹出菜单 (见下面两个菜单), 列数设置 (`ColumnsDialog`).
- 多选: 长按进入选择, 选择工具栏 (`ExplorerSelectionToolbarController`) 的批量操作 (删除, 移动, 复制, 压缩, 批量重命名等).
- 排序菜单; 下拉刷新; 快捷页 (`ExplorerShortcutPageView`); 压缩包内浏览与解压 (`ExplorerArchiveCoordinator`); 特权模式 (Shizuku / Root) 的操作与备份 (`PrivilegedExplorerOperationsController`, `PrivilegedBackupUi`); 目录访问授权 (`ExplorerDirectoryAccessUi`); PDF 可搜索化 (`ExplorerPdfSearchableUi`).
- `ScriptOperations` (21 处对话框): 新建文件 / 文件夹 / 项目, 导入, 重命名, 删除, 循环运行 (`ScriptLoopDialog`), 发送, 创建快捷方式等.
- 文件详情对话框 (`EditableFileInfoDialogManager`, 媒体 / 图片 / APK 信息) 及其进入的三个详情页 (P7.6).
- 菜单 `menu_dir_options`: 添加收藏 / 移动到 / 复制到 / 重命名 / 删除 / 复制路径 / 定时任务 / 使用 AutoJs4 运行 / 使用 AutoJs4 运行并对照 / 用作工作路径 / 打包应用 / 重置为初始内容 / 自定义菜单项
- 菜单 `menu_script_options`: 信息 / 添加收藏 / 移动到 / 复制到 / 重命名 / 删除 / 复制路径 / 版本历史 / 定时任务 / 创建快捷方式 / 打包应用 / 重置为初始内容 / 发送 / 用其他应用打开 / 使用其他应用编辑 / 循环运行 / 悬浮运行 / 调试运行 / 使用 AutoJs4 运行 / 使用 AutoJs4 运行并对照 / 自定义菜单项
- 菜单 `menu_sort_options`: 名称 / 日期 / 大小 / 类型

#### 文档页 (`DocumentationFragment` / `DocumentationActivity`, P3.3)

- 内容是 `EWebView` 里的网页 (不随风格变), 只迁外框: 顶栏, 返回, 加载进度.
- 离线文档不可用时的占位视图 (`OfflineDocsUnavailableView`): "去插件中心" / "切换到在线文档" (确认对话框).
- 全屏页: "再按一次退出" (从快捷方式进入时).

#### 任务页 (`TaskManagerFragment`, P3.3)

- 两组列表: 运行中的任务 / 定时任务 (`TaskGroup`), 下拉刷新.
- 运行中的任务: 行内 "停止" 按钮; 定时任务: 点按进入定时任务设置 (P7.4), 显示下次运行时间或触发条件 (例如收到邮件时运行).

#### 设置主页 (`PreferencesActivity`, P3.4)

- 由 preference XML 驱动; 行内打开对话框的设置项 (工作目录, 启动器图标, 重启策略, 定时重启, 截图请求延迟, 保留上限等) 各自带对话框, 计入本页的对话框数.
- 设置项 `fragment_preferences.xml` (53 项):
  - 外观: 语言 / 夜间模式 / 主题色 / 前台时保持屏幕常亮
  - 配置: 文档源 / 重启策略 / 启动器图标 / 启动器快捷方式 / 快捷方式备份 / 管理 AutoJs6 设置 / 设置向导
  - 文件管理器: 工作路径 / 隐藏文件和文件夹 / 文件扩展名 / 列数 / 自定义菜单项 / 记录媒体播放进度 / 清除媒体播放历史 / 记录最近访问 / 记录文件夹 / 清除最近访问 / 收藏夹与最近访问的点击行为
  - 回收站与版本历史: 保留策略 / 彻底删除时同时清除版本历史
  - 代码编辑器: 编辑器引擎 / 运行后自动显示底部日志面板 / 编辑器日志按钮行为 / 全部设置
  - 定时任务: 定时任务调度引擎
  - 无障碍服务: 使用 root 权限自动启用无障碍服务 / 使用修改安全设置权限自动启用无障碍服务 / 使用 Shizuku 自动启用无障碍服务 / 稳定模式 / 代码生成模型
  - 脚本运行: 使用 "音量加" 键控制脚本运行 / 保护模式 / Root 权限检查 / 屏幕捕获权限申请延迟 / 屏幕捕获范围 / 屏幕捕获会话共享 / 无响应时自动重启
  - 录制脚本: 使用 "音量减" 键控制录制 / 录制提示 / 录制生成文件类型
  - 扩展性: JavaScript 内置对象扩展 / Java 原始类型包装
  - 更新: 检查更新 / 自动检查更新 / 管理已忽略更新 / 发行历史
  - 开发者: 开发者选项
  - 关于: 使用技巧 / 关于应用与开发者

#### 代码编辑器设置 (`CodeEditorSettingsActivity`, P3.4)

- 设置项 `fragment_code_editor_settings.xml` (40 项):
  - 常规: 编辑器引擎
  - 外观: 编辑器主题使用方式 / 编辑器主题 / 编辑器字体 / 字体大小 / 全屏模式 / 字体连字 / 特殊字体样式 / 打印参考线 / 缩进参考线 / 缩进参考线高亮 / 自动换行 / 换行缩进 / 选区内显示空白符 / 编辑器滚动条 / 自动隐藏滚动条
  - 日志: 编辑器日志按钮行为 / 运行后自动显示底部日志面板
  - 辅助: 快捷符号设置 / LSP 智能补全 / 语言支持矩阵 / LSP 文件类型 / 各语言语义服务 / LSP 声明组
  - 智能提示: 自动补全 / 补全最少触发字符数 / 补全触发延迟 / 参数提示 / 方向键切换重载 / 同名符号高亮 / 补全内联预览
  - 操作手势: 手势缩放更改字体大小 / 拖拽放大镜
  - 边栏标记: 边栏宽度 / 断点标记 / 行号 / 代码折叠标记 / 矢量边栏图标
  - 性能: 代码高亮阈值 / 大文件模式阈值

#### 开发者选项 (`DeveloperOptionsActivity`, P3.4)

- P2.3 起在这里加 "界面风格" 的开发期切换入口 (开放之前唯一的入口).
- 设置项 `fragment_developer_options.xml` (16 项):
  - 脚本调试: 调试打印 / 打印的模块 / 允许 Node.js 脚本使用 Inspector
  - 内存诊断: 打开内存诊断 / 脚本结束后未回收时在控制台警告 / 允许脚本导出 hprof / LeakCanary
  - 诊断报告: 进程退出记录 / 无响应报告 / Node.js Doctor
  - JAR 编译: Raw JAR 编译器 provider / 显式 full-release R8 provider
  - 更新: 清除更新检查状态 / 检查更新 (忽略本地版本)
  - 缓存与重置: 清理插件中心缓存 / 重置欢迎提示

#### 回收站与版本历史设置 (`TrashAndVersionHistorySettingsActivity`, P3.4)

- 设置项 `fragment_trash_and_version_history_settings.xml` (9 项):
  - 版本历史: 版本历史保留天数 / 每个文件的最大版本数 / 每个文件的历史容量上限 / 版本历史总容量上限 / 纳管文件大小上限
  - 回收站: 回收站保留天数 / 回收站容量上限
  - 紧急草稿: 紧急草稿保留天数 / 紧急草稿容量上限

#### 文件菜单自定义 (`ExplorerMenuCustomizationActivity`, P3.4)

- 两份菜单 (目录 / 脚本) 的条目开关与拖动排序, 预览弹出菜单, 恢复默认 (确认对话框).
- 菜单 `menu_dir_options`: 添加收藏 / 移动到 / 复制到 / 重命名 / 删除 / 复制路径 / 定时任务 / 使用 AutoJs4 运行 / 使用 AutoJs4 运行并对照 / 用作工作路径 / 打包应用 / 重置为初始内容 / 自定义菜单项
- 菜单 `menu_script_options`: 信息 / 添加收藏 / 移动到 / 复制到 / 重命名 / 删除 / 复制路径 / 版本历史 / 定时任务 / 创建快捷方式 / 打包应用 / 重置为初始内容 / 发送 / 用其他应用打开 / 使用其他应用编辑 / 循环运行 / 悬浮运行 / 调试运行 / 使用 AutoJs4 运行 / 使用 AutoJs4 运行并对照 / 自定义菜单项

#### 关于 (`AboutActivity`, P3.4)

- 应用图标与版本, 四个功能按钮 (检查更新, 发行历史, 开源许可, 反馈), 开发者与原作者信息, 版权行; 检查更新的对话框在 P3.8 (`UpdateChecker`, `AppUpdateUi`).

#### 发行历史 (`DisplayReleaseHistoryActivity`, P3.4)

- 可折叠的版本列表 (经典页); 宿主与插件共用同一页 (插件的发行历史来源 `PluginReleaseHistorySources`). plugin-center 第三期已定: 经典风格用这一页, M3 等风格用 Compose 页.
- 菜单 `menu_display_release_history`: 展开全部 / 收起全部 / 类别筛选 / 流程日志

#### 生成代码模型 (`CodeGenModelsActivity`, P3.4)

- 已安装 / 可下载两组模型列表 (当前, 兼容, 需要更新宿主, 离线等状态), 导入, 删除 (含删除当前模型的确认), 加载与失败提示; 自定义内容对话框 2 处.
- 菜单 `menu_codegen_models`: 导入 / 检查更新

#### 设置导入导出 (`SettingsTransferActivity`, P3.4)

- 向导: 选择分类 (`SettingsCategoryPickerStep`), 密码, 导出 / 导入 / 部署进度 (`DeploymentProgressDialog`); 自动备份设置.
- 设置项 `fragment_settings_auto_backup.xml` (5 项):
  - 自动备份: 自动备份写入工作目录的 backups/settings, 每种保留最新的 7 份. 凭据不会被备份. / 周期备份 / 备份周期 / 变更后备份 / 操作后备份

#### 日志页 (`LogActivity`, P3.5)

- 控制台内容视图 `ConsoleView` (嵌入保留, 外框与工具栏用 Compose): 滚动, 跟随最新, 点按堆栈帧跳转源码 (`StackFrameTargetResolver`), 多选与多选菜单.
- 顶栏: 复制 / 发送 / 导出 / 清空 / 控制台设置 (`ConsoleSettingsDialog`) / 输入栏开关 / TypeScript 控制台.
- 悬浮按钮清空日志; 输入栏执行表达式 (`TypeScriptConsoleEvaluator`); 日志底部面板 (`LogBottomSheet`, BottomSheet 与弹出菜单).
- 菜单 `menu_console`: 复制 / 发送 / 导出 / 清空 / 设置 / 输入框 / TypeScript 控制台
- 菜单 `menu_console_multi_select`: 全选 / 复制 / 分享
- 菜单 `menu_embedded_console_more`: 输入框 / 清空 / 复制 / 设置

#### 插件中心列表 (`PluginCenterFragment`; 插件中心页与主页 "插件" 标签共用, P3.6)

- 分类标签 (`category/`), 排序策略 (名称, 包名, 作者, 状态, 机制, 来源, 版本号, 发布时间, 首次安装 / 最后更新时间, 安装包大小), 多列布局 (插件中心设置的列数).
- 行: 图标, 标题, 版本与更新行 (`PluginCenterUpdateLine`), 下载 / 安装 / 暂停 / 重试 / 取消的圆环按钮与状态 (排队, 校验, 等待安装, 失败原因), 启用开关, 新安装 / 启用失败的临时置顶, "更多" 弹出菜单 (`PluginCenterRowMoreMenu`).
- 长按多选 (`selection/`): 全选 / 取消全选, 批量安装 / 更新 / 卸载 / 隐藏 (确认框带 "不再提示"), 批量结果汇总.
- "全部更新" 对话框 (`update/`), 批量安装与进度 (`batch/`), 下拉刷新, 暂缓的插件页 (`PluginDeferredPage`), 空列表与加载失败的提示, 授权与激活提示, 插件信息对话框 (`PluginInfoDialogManager`).
- 安装向导 (`wizard/`, 主页插件页的分步安装), 安装兼容性提示 (ABI, 16 KB 对齐, 宿主版本).
- 菜单 `menu_plugin_center`: 安装 / 插件安装向导 / 从 "官方插件库" 安装 / 从 "第三方插件库" 安装 / 从 "本地文件" 安装 / 从 "URL" 安装 / 搜索 / 全部更新 / 排序 / 筛选 / 列数 / 其他插件变体 / 暂缓的插件 / 流程日志 / 全局设置 / 从 6.7 升级到 6.8

#### 插件中心页 (`PluginCenterActivity`, P3.6)

- 顶栏与菜单 (条目见下), 内容是插件中心列表.
- 菜单 `menu_plugin_center`: 安装 / 插件安装向导 / 从 "官方插件库" 安装 / 从 "第三方插件库" 安装 / 从 "本地文件" 安装 / 从 "URL" 安装 / 搜索 / 全部更新 / 排序 / 筛选 / 列数 / 其他插件变体 / 暂缓的插件 / 流程日志 / 全局设置 / 从 6.7 升级到 6.8

#### 插件中心设置 (`PluginCenterSettingsActivity`, P3.6)

- 设置项 `fragment_plugin_center_preferences.xml` (10 项):
  - 在线插件来源: 显示官方可在线安装插件 / 显示第三方可在线安装插件 / GitHub Token
  - 更新: 自动检查插件更新 / 预下载更新包 / 安装包缓存
  - 显示: 管理隐藏插件 / 列数
  - 挂载: 管理自动挂载 / Agent 应用授权

#### 插件通用设置页 (`PluginSettingsActivity`, P3.6)

- 官方插件与第三方插件各一份 preference XML; 菜单 "打开插件设置页" (Q100 B); 挂载输入对话框 (`dialog_plugin_mount_input`); 进入使用说明 / 关于 / 变体优先级.
- 设置项 `fragment_plugin_settings_preferences_official.xml` (91 项):
  - 启动: 打开插件设置页 / 跳转到启动页
  - 显示: 显示启动器图标 / 显示插件
  - 变体优先级: 管理变体优先级顺序
  - Bun 能力桥: 宿主信息快照 / Toast 消息 / 设备信息 / 拼音 / Pinyin4j / OpenCC 转换 / 图像处理 / 图像文件访问 / 屏幕截图 / Bun 文字识别 (OCR) / Bun 条码与二维码识别 / Bun YOLO 目标检测 / 屏幕视频录制 / 录屏麦克风音频 / 录屏应用播放音频 / 屏幕坐标 / 应用操作 / 无障碍控制 / 无障碍手势 / Bun 无障碍服务控制 / 剪贴板访问 / 宿主文件访问 / 持久化存储 / 宿主数据库 / 宿主传感器 / 宿主 Shell / 宿主 Shell Root / 宿主 Shell Shizuku / 监听系统事件 / 监听通知 / 监听 Toast 消息 / 监听按键事件 / 监听触摸事件 / 拦截按键事件 / 发送通知 / 打开通知设置 / 设备控制 / 屏幕电源控制 / 设备音量控制 / Bun 设备标识符 / 对话框 / Android 对象辅助接口 / Bun Flow 工具与事件等待 / Bun 邮件账户与消息 / Agent 任务 / Bun AI 请求与会话 / Bun EPUB 书籍与阅读器 / Bun 主题色 / Bun 相册 / Bun 批量重命名 / Bun 相机 / Bun 视频与音频 / Bun PDF 文档与查看器 / Bun 表格与查看器 / Bun 语音识别与模型 / Bun 文字转语音 / Bun 媒体元数据 / Bun 音乐播放 / Bun 媒体库扫描 / Java/Android 对象互操作 / 日历和广播任务 / AutoJs6 信息 / AutoJs6 重启与 Root 模式 / AutoJs6 设置 / AutoJs6 设置修改 / 系统属性 / 内存诊断 / 堆转储 / 安装器查询 / 应用安装 / 脚本引擎 / 脚本执行 / 插件工具 / 控制台控制 / UI 布局 / Compose 界面 / Bun 终端会话 / Bun 悬浮窗 / Bun 原始悬浮窗 / Bun 触摸穿透悬浮窗
  - 安全: 高级保护 (Android 17+)
  - 更新: 自动检查插件更新 / 管理已忽略更新 / 发行历史
  - 关于: 插件使用说明 / 关于插件与开发者
- 设置项 `fragment_plugin_settings_preferences_third_party.xml` (13 项):
  - 启动: 打开插件设置页 / 跳转到启动页
  - 显示: 显示启动器图标 / 显示插件
  - 挂载: 自动挂载 / 挂载对象名称 / 挂载点
  - 安全: 高级保护 (Android 17+)
  - 更新: 自动检查插件更新 / 管理已忽略更新 / 发行历史
  - 关于: 插件使用说明 / 关于插件与开发者

#### 使用说明 (`PluginInstructionActivity`, P3.6)

- Markdown 渲染 (`CommonMarkdownView`), 代码块的复制菜单与复制对话框 (`PluginInstructionCopyCodeDialog`).
- 菜单 `menu_plugin_instruction`: 复制内容 / 复制 Markdown / 复制代码

#### 关于插件与开发者 (`PluginAboutActivity`, P3.6)

- 插件详情, 协作者, GitHub 项目页, 报告问题, 发行历史入口 (进经典发行历史页), 复制信息.

#### 变体优先级 (`PluginVariantPriorityActivity`, P3.6)

- 同一能力的多个插件变体拖动排序, 已关闭的变体标注.

#### 主页 "插件" 标签 (`PluginFragment`, P3.6)

- 内嵌插件中心列表, 下拉刷新, 悬浮按钮 (从文件安装, 安装向导), 夜间模式切换后的刷新; 进入插件中心设置.

## 5. 后续批 (P7, 6.9.0 之后逐版本推进)

#### P7.1 主题色页面

| 类 (`~.` = `org.autojs.autojs.`) | 源集 | 逻辑所在文件 (本页独占的文件数与行数) | 主题 | 布局 (含本页独占文件用到的) | 对话框 (cv = customView) | 弹出菜单 | 菜单 XML | 自有控件 | 设备测试 |
|---|---|---|---|---|---|---|---|---|---|
| `~.theme.app.ColorSearchHelpActivity` | app | `theme/app/ColorSearchHelpActivity.kt` (1 个文件, 49 行) | AppTheme.FullScreen | activity_color_search_help | 0 | - | - | CommonMarkdownView | - |
| `~.theme.app.ColorSelectActivity` | app | `theme/app/ColorSelectActivity.kt` (2 个文件, 298 行) | MtAppTheme.FullScreen | mt_activity_color_select, mt_color_setting_recycler_view_item | 0 | - | menu_color_select | AdaptiveTitleToolbar, ColorSettingRecyclerView | RoomDowngradePagesDeviceTest, HostPagesSmokeDeviceTest |
| `~.theme.app.ColorLibrariesActivity` | app | `theme/app/ColorLibrariesActivity.kt` (6 个文件, 828 行) | MtAppTheme.FullScreen | mt_activity_color_libraries, mt_color_libraries_recycler_view_item, mt_color_library_recycler_view_item | 1 | - | menu_color_libraries | AdaptiveTitleToolbar | RoomDowngradePagesDeviceTest, HostPagesSmokeDeviceTest |
| `~.theme.app.ColorItemsActivity` | app | `theme/app/ColorItemsActivity.kt` (2 个文件, 515 行) | MtAppTheme.FullScreen | mt_activity_color_items, mt_color_library_recycler_view_item | 1 | - | menu_color_items | AdaptiveTitleToolbar | - |
| `~.theme.app.UserColorLibraryActivity` | app | `theme/app/UserColorLibraryActivity.kt` (2 个文件, 424 行) | MtAppTheme.FullScreen | mt_activity_user_color_library, mt_color_library_recycler_view_item | 0 | - | menu_user_color_library | AdaptiveTitleToolbar | - |
| `~.theme.app.VirtualColorLibraryActivity` | app | `theme/app/VirtualColorLibraryActivity.kt` (1 个文件, 369 行) | MtAppTheme.FullScreen | mt_activity_user_color_library, mt_color_library_recycler_view_item | 1 | - | menu_virtual_color_library | AdaptiveTitleToolbar | - |
| `~.theme.app.IntelligentLibrariesActivity` | app | `theme/app/IntelligentLibrariesActivity.kt` (1 个文件, 140 行) | MtAppTheme.FullScreen | mt_activity_color_libraries | 0 | - | menu_intelligent_libraries | AdaptiveTitleToolbar | - |
| `~.theme.app.IntelligentLibraryActivity` | app | `theme/app/IntelligentLibraryActivity.kt` (1 个文件, 192 行) | MtAppTheme.FullScreen | mt_activity_intelligent_library | 0 | - | menu_intelligent_library | AdaptiveTitleToolbar | - |
| `~.theme.app.IntelligentLibraryEditorActivity` | app | `theme/app/IntelligentLibraryEditorActivity.kt` (2 个文件, 1373 行) | MtAppTheme.FullScreen | mt_activity_intelligent_library_editor, mt_color_library_recycler_view_item | 14 (cv 5) | - | menu_intelligent_library_editor | AdaptiveTitleToolbar, ThemeColorCheckBox, ThemeColorTextInputLayout | - |

#### P7.2 存储

| 类 (`~.` = `org.autojs.autojs.`) | 源集 | 逻辑所在文件 (本页独占的文件数与行数) | 主题 | 布局 (含本页独占文件用到的) | 对话框 (cv = customView) | 弹出菜单 | 菜单 XML | 自有控件 | 设备测试 |
|---|---|---|---|---|---|---|---|---|---|
| `~.ui.storage.TrashActivity` | app | `ui/storage/TrashActivity.kt` (13 个文件, 2146 行) | AppTheme.Settings | activity_trash, item_trash | 15 | - | menu_trash | ThemeColorSwipeRefreshLayout, ThemeColorToolbar | ArchiveManagerPluginIntegrationInstrumentationTest, ExplorerActionHostSessionInstrumentationTest, ExplorerActionRenameV25InstrumentationTest 等 7 个 |
| `~.ui.storage.BatchRenameHistoryActivity` | app | `ui/storage/BatchRenameHistoryActivity.kt` (2 个文件, 393 行) | AppTheme.Settings | activity_trash, item_trash | 4 | - | menu_batch_rename_history | ThemeColorSwipeRefreshLayout, ThemeColorToolbar | ExplorerRenameDialogMenuInstrumentationTest, BatchRenameHistoryActivityTest |
| `~.ui.storage.VersionHistoryActivity` | app | `ui/storage/VersionHistoryActivity.kt` (3 个文件, 478 行) | AppTheme.Settings | activity_version_history, item_version_history_file | 2 | - | menu_version_history | FirstCharView, ThemeColorSwipeRefreshLayout, ThemeColorToolbar | RoomDowngradePagesDeviceTest |
| `~.ui.storage.RevisionListActivity` | app | `ui/storage/RevisionListActivity.kt` (5 个文件, 618 行) | AppTheme.Settings | activity_revision_list, item_revision | 3 | - | menu_revision_list | ThemeColorSwipeRefreshLayout, ThemeColorToolbar | - |
| `~.ui.storage.DiffActivity` | app | `ui/storage/DiffActivity.kt` (4 个文件, 571 行) | AppTheme.Settings | activity_diff, item_diff_collapsed, item_diff_line | 0 | - | menu_diff | ThemeColorSwipeRefreshLayout, ThemeColorToolbar | - |

#### P7.3 项目与打包

| 类 (`~.` = `org.autojs.autojs.`) | 源集 | 逻辑所在文件 (本页独占的文件数与行数) | 主题 | 布局 (含本页独占文件用到的) | 对话框 (cv = customView) | 弹出菜单 | 菜单 XML | 自有控件 | 设备测试 |
|---|---|---|---|---|---|---|---|---|---|
| `~.ui.project.BuildActivity` | app | `ui/project/BuildActivity.java` (5 个文件, 4677 行) | 默认 (AppTheme) | activity_build, dialog_build_progress, fragment_symbols_toolbar, simple_spinner_dropdown_item 等 5 个 | 17 (cv 2) | 1 | menu_build_profile_options | PackageNameEditTextView, ThemeColorCheckBox, ThemeColorFloatingActionButton, ThemeColorTextInputLayout, ThemeColorToolbar 等 7 个 | Issue594RequiredPermissionsDeviceTest, RemoteEmbeddedNodePackagingGateDeviceTest, HostPagesSmokeDeviceTest 等 6 个 |
| `~.ui.project.ProjectConfigActivity` | app | `ui/project/ProjectConfigActivity.kt` (2 个文件, 1011 行) | 默认 (AppTheme) | activity_project_config | 5 (cv 1) | - | menu_project_config | PackageNameEditTextView, ThemeColorCheckBox, ThemeColorFloatingActionButton, ThemeColorTextInputLayout, ThemeColorToolbar | Issue598ProjectConfigPageDeviceTest |
| `~.ui.keystore.ManageKeyStoreActivity` | app | `ui/keystore/ManageKeyStoreActivity.kt` (4 个文件, 750 行) | 默认 (AppTheme) | activity_manage_key_store, dialog_new_key_store, dialog_verify_key_store, item_key_store 等 6 个 | 2 | - | menu_manage_key_store | ThemeColorFloatingActionButton, ThemeColorRadioButton, ThemeColorSwipeRefreshLayout, ThemeColorTextInputLayout, ThemeColorToolbar | RoomDowngradePagesDeviceTest |

#### P7.4 定时任务, 快捷方式, 桌面小组件

| 类 (`~.` = `org.autojs.autojs.`) | 源集 | 逻辑所在文件 (本页独占的文件数与行数) | 主题 | 布局 (含本页独占文件用到的) | 对话框 (cv = customView) | 弹出菜单 | 菜单 XML | 自有控件 | 设备测试 |
|---|---|---|---|---|---|---|---|---|---|
| `~.external.widget.ScriptWidgetSettingsActivity` | app | `external/widget/ScriptWidgetSettingsActivity.java` (3 个文件, 213 行) | 默认 (AppTheme) | activity_script_widget_settings, widget_script_shortcut | 0 | - | script_widget_settings_menu | ExplorerView, ThemeColorToolbar | - |
| `~.ui.shortcut.AppsIconSelectActivity` | app | `ui/shortcut/AppsIconSelectActivity.java` (1 个文件, 178 行) | 默认 (AppTheme) | activity_apps_icon_select, app_icon_list_item | 0 | - | menu_icon_select | ThemeColorToolbar | - |
| `~.ui.shortcut.ShortcutBackupActivity` | app | `ui/shortcut/ShortcutBackupActivity.kt` (1 个文件, 449 行) | 默认 (AppTheme) | activity_preferences, preference_custom | 4 | - | - | ThemeColorToolbar | ShortcutBackupDeviceTest, ShortcutDefaultIconsDeviceTest, ShortcutLegacyBackupDeviceTest |
| `~.ui.timing.TimedTaskSettingActivity` | app | `ui/timing/TimedTaskSettingActivity.kt` (2 个文件, 959 行) | 默认 (AppTheme) | activity_timed_task_setting | 2 | - | menu_timed_task_setting | ThemeColorCheckBox, ThemeColorImageViewCompat, ThemeColorRadioButton, ThemeColorTextInputLayout, ThemeColorToolbar | - |

#### P7.5 错误与诊断

| 类 (`~.` = `org.autojs.autojs.`) | 源集 | 逻辑所在文件 (本页独占的文件数与行数) | 主题 | 布局 (含本页独占文件用到的) | 对话框 (cv = customView) | 弹出菜单 | 菜单 XML | 自有控件 | 设备测试 |
|---|---|---|---|---|---|---|---|---|---|
| `~.ui.error.CrashReportActivity` | main | `ui/error/CrashReportActivity.kt` (1 个文件, 84 行) | 默认 (AppTheme) | activity_error_report | 0 | - | - | SelectableTextView, ThemeColorToolbar | - |
| `~.ui.error.ProcessExitHistoryActivity` | app | `ui/error/ProcessExitHistoryActivity.kt` (1 个文件, 95 行) | 默认 (AppTheme) | activity_process_exit_history | 0 | - | - | SelectableTextView, ThemeColorToolbar | - |
| `~.ui.error.HangReportActivity` | app | `ui/error/HangReportActivity.kt` (2 个文件, 174 行) | 默认 (AppTheme) | activity_hang_report | 1 | - | - | SelectableTextView, ThemeColorToolbar | - |
| `~.ui.settings.memory.MemoryDiagnosticsActivity` | app | `ui/settings/memory/MemoryDiagnosticsActivity.kt` (3 个文件, 438 行) | AppTheme.Settings | activity_memory_diagnostics, preference_category_custom, preference_custom | 0 | - | - | ThemeColorToolbar | ConsoleViewMemoryDiagnosticsLinkDeviceTest, HostUiSmokeDeviceTest |

`CrashReportActivity` 在 main 源集 (打包应用也用): Compose 页面经 app 风味按 Activity 类登记 (T4, T5), 打包应用里没有登记, 恒为经典.

#### P7.6 零散页面

| 类 (`~.` = `org.autojs.autojs.`) | 源集 | 逻辑所在文件 (本页独占的文件数与行数) | 主题 | 布局 (含本页独占文件用到的) | 对话框 (cv = customView) | 弹出菜单 | 菜单 XML | 自有控件 | 设备测试 |
|---|---|---|---|---|---|---|---|---|---|
| `~.engine.RuntimeAgentAccessActivity` | app | `engine/RuntimeAgentAccessActivity.kt` (1 个文件, 70 行) | 默认 (AppTheme) | - | 0, AlertDialog 3 | - | - | - | - |
| `~.engine.RuntimeAgentAccessManagementActivity` | app | `engine/RuntimeAgentAccessActivity.kt` (1 个文件, 70 行) | 默认 (AppTheme) | - | 0, AlertDialog 3 | - | - | - | RuntimeAgentPackagedDeviceTest |
| `~.external.tasker.TaskerScriptEditActivity` | app | `external/tasker/TaskerScriptEditActivity.java` (1 个文件, 74 行) | 默认 (AppTheme) | activity_tasker_script_edit | 0 | - | - | EditorView | - |
| `~.external.tasker.TaskPrefEditActivity` | app | `external/tasker/TaskPrefEditActivity.kt` (1 个文件, 140 行) | 默认 (AppTheme) | activity_tasker_edit | 0 | - | tasker_script_edit_menu | ExplorerView, ThemeColorToolbar | - |
| `~.ui.main.scripts.DisplayManifestActivity` | app | `ui/main/scripts/DisplayManifestActivity.kt` (2 个文件, 206 行) | AppTheme.Settings | - | 0 | - | menu_display_manifest_fab, menu_display_permissions_fab | - | - |
| `~.ui.main.scripts.DisplayMediaInfoActivity` | app | `ui/main/scripts/DisplayMediaInfoActivity.kt` (1 个文件, 37 行) | AppTheme.Settings | - | 0 | - | menu_display_media_info_fab | - | MediaInfoDialogInstrumentationTest |
| `~.ui.main.scripts.DisplayExifInfoActivity` | app | `ui/main/scripts/DisplayExifInfoActivity.kt` (1 个文件, 33 行) | AppTheme.Settings | - | 0 | - | menu_display_media_info_fab | - | - |
| `~.ui.edit.keyboard.SymbolsSettingsActivity` | app | `ui/edit/keyboard/SymbolsSettingsActivity.kt` (1 个文件, 1513 行) | AppTheme.Settings | activity_symbols_settings, fragment_symbols_toolbar, item_symbol_config, simple_spinner_dropdown_item 等 5 个 | 9 | 1 | menu_symbols_config_settings_more, menu_symbols_options | ThemeColorCheckBox, ThemeColorToolbarEditor, ToolbarMenuItem | - |
| `~.ui.autojs4.AutoJs4ComparisonActivity` | app | `ui/autojs4/AutoJs4ComparisonActivity.kt` (3 个文件, 475 行) | 默认 (AppTheme) | activity_autojs4_comparison | 2 | - | - | SelectableTextView, ThemeColorToolbar | - |
| `~.ui.qrcode.QrCodeScanActivity` | app | `ui/qrcode/QrCodeScanActivity.kt` (1 个文件, 129 行) | AppTheme.Settings | activity_qr_code_scan | 0 | - | - | ThemeColorToolbar | - |
| `~.ui.companion.apply.CompanionPackApplyActivity` | app | `ui/companion/apply/CompanionPackApplyActivity.kt` (10 个文件, 2558 行) | 默认 (AppTheme) | activity_companion_pack_apply | 0 | - | - | ThemeColorToolbar | CompanionPackDeviceTest |

## 6. 不迁移

#### 透明跳板 (16)

| 类 (`~.` = `org.autojs.autojs.`) | 源集 | 逻辑所在文件 (本页独占的文件数与行数) | 主题 | 布局 (含本页独占文件用到的) | 对话框 (cv = customView) | 弹出菜单 | 菜单 XML | 自有控件 | 设备测试 |
|---|---|---|---|---|---|---|---|---|---|
| `~.ui.error.ErrorDialogActivity` | main | `ui/error/ErrorDialogActivity.java` (1 个文件, 84 行) | AppTheme.Transparent | - | 1 | - | - | - | - |
| `~.core.permission.PermissionRequestActivity` | main | `core/permission/PermissionRequestActivity.java` (1 个文件, 126 行) | ScriptTheme.Transparent | - | 0 | - | - | - | - |
| `~.core.activity.StartForResultActivity` | main | `core/activity/StartForResultActivity.kt` (1 个文件, 71 行) | ScriptTheme.Transparent | - | 0 | - | - | - | ForegroundServiceEntryPermissionDeviceTest |
| `~.ui.splash.SplashActivity` | app | `ui/splash/SplashActivity.kt` (1 个文件, 67 行) | AppTheme.Splash | activity_splash | 0 | - | - | - | - |
| `~.ui.companion.apply.CompanionPackOpenActivity` | app | `ui/companion/apply/CompanionPackOpenActivity.kt` (1 个文件, 81 行) | AppTheme.Transparent | - | 1 | - | - | - | - |
| `~.external.open.EditIntentActivity` | app | `external/open/EditIntentActivity.java` (1 个文件, 83 行) | 默认 (AppTheme) | - | 0 | - | - | - | - |
| `~.external.open.RunIntentActivity` | app | `external/open/RunIntentActivity.java` (1 个文件, 142 行) | AppTheme.Transparent | - | 0 | - | - | - | ComposeAccessibilityDeviceTest, ComposeDialogDeviceTest, ComposeExamplesDeviceTest 等 8 个 |
| `~.external.open.ImportIntentActivity` | app | `external/open/ImportIntentActivity.java` (1 个文件, 84 行) | AppTheme.Transparent | - | 0 | - | - | - | - |
| `~.external.open.RunProjectIntentActivity` | app | `external/open/RunProjectIntentActivity.kt` (1 个文件, 55 行) | AppTheme.Transparent | - | 0 | - | - | - | - |
| `~.external.open.ImportProjectIntentActivity` | app | `external/open/ImportProjectIntentActivity.kt` (1 个文件, 69 行) | AppTheme.Transparent | - | 1 | - | - | - | - |
| `~.external.open.CreateScriptActivity` | app | `external/open/CreateScriptActivity.kt` (2 个文件, 449 行) | AppTheme.Transparent | - | 0 | - | - | - | - |
| `~.external.shortcut.ShortcutActivity` | app | `external/shortcut/ShortcutActivity.java` (4 个文件, 251 行) | android:Theme.NoDisplay | - | 0 | - | - | - | ParcelCompatibilityDeviceTest, TypeScriptCompilerPluginClientDeviceTest, ShortcutBackupDeviceTest 等 4 个 |
| `~.core.plugin.explorer.output.ExplorerActionOutputProxyActivity` | app | `core/plugin/explorer/output/ExplorerActionOutputProxyActivity.kt` (18 个文件, 3148 行) | AppTheme.Transparent | - | 0 | - | - | - | ExplorerActionHostSessionInstrumentationTest |
| `~.ui.shortcut.ShortcutCreateActivity` | app | `ui/shortcut/ShortcutCreateActivity.java` (2 个文件, 288 行) | AppTheme.Transparent | shortcut_create_dialog | 2 (cv 1) | - | - | ThemeColorCheckBox, ThemeColorTextInputLayout | ShortcutBackupDeviceTest |
| `~.core.plugin.center.PluginSettingsBridgeActivity` | app | `core/plugin/center/PluginSettingsBridgeActivity.kt` (1 个文件, 95 行) | AppTheme.Transparent | - | 0 | - | - | - | PluginSettingsBridgeDeviceTest |
| `~.core.plugin.center.PluginStorageAccessActivity` | app | `core/plugin/center/PluginStorageAccessActivity.kt` (2 个文件, 100 行) | ScriptTheme.Transparent | - | 1 | - | - | - | - |

#### 脚本界面 (6, D10)

| 类 (`~.` = `org.autojs.autojs.`) | 源集 | 逻辑所在文件 (本页独占的文件数与行数) | 主题 | 布局 (含本页独占文件用到的) | 对话框 (cv = customView) | 弹出菜单 | 菜单 XML | 自有控件 | 设备测试 |
|---|---|---|---|---|---|---|---|---|---|
| `~.engine.RuntimeComposeActivity` | main | `engine/RuntimeComposeBridge.kt` (2 个文件, 772 行) | ScriptTheme | - | 0 | - | - | - | RuntimeUiComposeDeviceTest, RuntimeUiInteropDeviceTest, ComposeInteropDeviceTest 等 4 个 |
| `~.engine.RuntimeInteropActivity` | main | `engine/RuntimeUiInterop.kt` (55 个文件, 17280 行) | ScriptTheme | - | 0 | - | - | - | PdfPluginBindingDeviceTest, ArchivePluginToolRoundTripTest, ImageQuantPluginToolRoundTripTest 等 53 个 |
| `~.engine.RuntimeWebActionActivity` | main | `engine/RuntimeWebActionActivity.kt` (10 个文件, 1738 行) | ScriptTheme.Transparent | - | 0, AlertDialog 1 | - | - | - | RuntimeAgentDeviceTest, RuntimeAgentPackagedDeviceTest, RuntimeWebFilesDeviceTest 等 4 个 |
| `~.engine.NodeBridgeUiActivity` | main | `engine/NodeBridgeUiProvider.kt` (3 个文件, 1350 行) | AppTheme | simple_list_item_1 | 0 | - | - | - | NodeBridgePushInstrumentationTest, NodeUiBridgeInstrumentationTest |
| `~.engine.NodeDialogActivity` | main | `engine/NodeDialogs.kt` (1 个文件, 292 行) | android:Theme.Translucent.NoTitleBar | - | 0, AlertDialog 1 | - | - | - | RuntimeDeviceDialogsDeviceTest, RuntimeDeviceDialogsNativeTest, NodeAppDialogExpansionInstrumentationTest |
| `~.execution.ScriptExecuteActivity` | main | `execution/ScriptExecuteActivity.kt` (379 个文件, 66404 行) | ScriptTheme | date_picker_calendar, date_picker_spinner, js_actionmenuview, js_appbar 等 11 个 | 2 | - | - | JsActionMenuView, JsAppBarLayout, JsQuickContactBadge, JsTabLayout, JsTextClock 等 6 个 | TypeScriptApkBuildDeviceTest, ParcelPluginRoundTripDeviceTest, DebugBreakpointsDeviceTest 等 166 个 |

#### 打包应用 (3, D7)

| 类 (`~.` = `org.autojs.autojs.`) | 源集 | 逻辑所在文件 (本页独占的文件数与行数) | 主题 | 布局 (含本页独占文件用到的) | 对话框 (cv = customView) | 弹出菜单 | 菜单 XML | 自有控件 | 设备测试 |
|---|---|---|---|---|---|---|---|---|---|
| `~.inrt.SplashActivity` | main | `inrt/SplashActivity.kt` (1 个文件, 109 行) | AppTheme.Splash | activity_splash_inrt | 0 | - | - | - | ComposePackagedAppDeviceTest |
| `~.inrt.LogActivity` | main | `inrt/LogActivity.kt` (1 个文件, 58 行) | AppTheme.NoActionBarInrt | activity_main_inrt | 0 | - | menu_main_inrt | ConsoleView | - |
| `~.inrt.SettingsActivity` | main | `inrt/SettingsActivity.kt` (5 个文件, 220 行) | AppTheme.NoActionBarInrt | activity_settings_inrt | 0 | - | - | - | ForegroundServiceEntryPermissionDeviceTest, LocalNetworkPermissionDeviceTest |

#### 编辑器 (1, Q15)

| 类 (`~.` = `org.autojs.autojs.`) | 源集 | 逻辑所在文件 (本页独占的文件数与行数) | 主题 | 布局 (含本页独占文件用到的) | 对话框 (cv = customView) | 弹出菜单 | 菜单 XML | 自有控件 | 设备测试 |
|---|---|---|---|---|---|---|---|---|---|
| `~.ui.edit.EditActivity` | app | `ui/edit/EditActivity.kt` (111 个文件, 34860 行) | EditorTheme | activity_edit, code_editor, dialog_ace_editor_font_filter, dialog_ace_editor_font_item 等 22 个 | 63 (cv 4) | 1 | menu_editor | CodeCompletionBar, CodeEditText, EWebView, EditorDebugPanel, EditorView 等 13 个 | EditorPopupMenuThemeInstrumentationTest, ModelFontDownloadDeviceTest, PopupOverlayDisabledItemsDeviceTest 等 23 个 |

编辑器的二级设置页 `SymbolsSettingsActivity` 是普通设置页外观, 归 P7.6, 不随编辑器外框.

#### 调试构建专用 (12, 单列)

| 类 (`~.` = `org.autojs.autojs.`) | 源集 | 逻辑所在文件 (本页独占的文件数与行数) | 主题 | 布局 (含本页独占文件用到的) | 对话框 (cv = customView) | 弹出菜单 | 菜单 XML | 自有控件 | 设备测试 |
|---|---|---|---|---|---|---|---|---|---|
| `~.ui.explorer.ExplorerPathMenuProbeActivity` | appDebug | `ui/explorer/ExplorerPathMenuProbeActivity.kt` (1 个文件, 32 行) | AppTheme | - | 0 | - | - | - | ExplorerPathMenuInstrumentationTest, PrivilegedBackupUiDeviceTest, PrivilegedExplorerOperationsUiTest 等 4 个 |
| `~.ui.floating.codegen.CodeGenSmokeActivity` | appDebug | `ui/floating/codegen/CodeGenSmokeActivity.kt` (1 个文件, 89 行) | android:Theme.Material.Light.NoActionBar | - | 0 | - | - | - | CodeGenExecutionDeviceTest, CodeGenPreviewDeviceTest, CodeGenUiDeviceTest 等 4 个 |
| `~.ui.accessibility.RestrictedSettingsProbeActivity` | debug | `ui/accessibility/RestrictedSettingsProbeActivity.kt` (1 个文件, 13 行) | AppTheme | - | 0 | - | - | - | RestrictedSettingsAutomaticDeviceTest, RestrictedSettingsManagerDeviceTest |
| `~.inrt.InrtSplashThemeProbeActivity` | debug | `inrt/InrtSplashThemeProbeActivity.kt` (1 个文件, 13 行) | AppTheme.Splash | - | 0 | - | - | - | InrtStorageDialogDeviceTest |
| `~.engine.RuntimeCaptureFixtureActivity` | debug | `engine/RuntimeCaptureFixtureActivity.kt` (1 个文件, 17 行) | android:Theme.Material.Light.NoActionBar | - | 0 | - | - | - | PluginIconGestureDeviceTest, CaptureWorkerBridgeDeviceTest, RuntimeFlowDeviceTest |
| `~.core.plugin.compose.ComposeInsetsProbeActivity` | debug | `core/plugin/compose/ComposeInsetsProbeActivity.kt` (1 个文件, 21 行) | android:Theme.Material.Light.NoActionBar | - | 0 | - | - | - | ComposeUiControlsTest |
| `~.core.plugin.installer.InstallerProcessProbeActivity` | debug | `core/plugin/installer/InstallerProcessProbeActivity.kt` (2 个文件, 389 行) | android:Theme.Material.Light.NoActionBar | - | 0 | - | - | - | InstallerHostEntryDeviceTest |
| `~.compat.ActivityLaunchCompatibilityProbeActivity` | debug | `compat/ActivityLaunchCompatibilityProbe.kt` (1 个文件, 273 行) | android:Theme.Material.Light.NoActionBar | - | 0 | - | - | - | - |
| `~.compat.ActivityLaunchProbeLandingActivity` | debug | `compat/ActivityLaunchCompatibilityProbe.kt` (1 个文件, 273 行) | android:Theme.Material.Light.NoActionBar | - | 0 | - | - | - | - |
| `~.compat.AudioCompatibilityProbeActivity` | debug | `compat/AudioCompatibilityProbe.kt` (1 个文件, 177 行) | android:Theme.Material.Light.NoActionBar | - | 0 | - | - | - | - |
| `~.engine.NodeAccessibilitySmokeActivity` | debug | `engine/NodeAccessibilitySmokeActivity.kt` (1 个文件, 223 行) | android:Theme.Material.Light.NoActionBar | - | 0 | - | - | - | ThreeStoveAgentEntryDeviceTest, NodeAccessibilityRealDeviceSmokeInstrumentationTest, NodeBridgeCompactNodeRefTest 等 4 个 |
| `~.engine.AgentActionSmokeActivity` | debug | `engine/AgentActionSmokeActivity.kt` (1 个文件, 61 行) | android:Theme.Material.Light.NoActionBar | - | 0 | - | - | - | ThreeStoveAgentPluginRoundTripTest |

## 7. 宿主自有的悬浮窗 (P7.7 的范围清单, Q15)

都是独立的系统窗口, 背后是别的应用, 玻璃风格不依赖跨窗口模糊 (T10, 红线 7). 脚本创建的悬浮窗 (`floaty.window` / `floaty.rawWindow`, `core/floaty/`, `runtime/api/.../floaty`) 与脚本 Compose 悬浮窗不在此列 (D10).

| 悬浮窗 | 文件 | 对话框 | 说明 |
|---|---|---|---|
| 悬浮按钮 (圆形菜单) | `ui/floating/CircularMenu*.java`, `CircularAction*.java`, `ui/floating/gesture/` (app) | 5 (`CircularMenu`, 含 `CircularMenuOperationDialogBuilder` 2 处) | 展开菜单: 运行脚本 (脚本列表), 布局分析 (范围 / 层次), 停止全部脚本, 更多 (打开主界面, 指针位置, 最近的 Activity 与包名, 关闭悬浮按钮); 2 档折射只用于这类小元素 (T10) |
| 布局分析: 范围与层次 | `ui/floating/layoutinspector/` (main 20 个文件, 含 `search/`), `ui/floating/FullScreenFloatyWindow.java`, `LayoutFloatyWindow.kt`, `WindowSwitchingDialog.java` | 10 (`NodeInfoDialog` 3, `FilterProfileDialog` 5, `SearchResultsDialog` 1, `LayoutFloatyWindow` 1) + `InspectorDialogBuilder` 12 处构造 (分在各调用文件) | 节点信息, 搜索与过滤, 选择器片段, 窗口切换; 快速设置磁贴 `external/tile/LayoutBoundsTile`, `LayoutHierarchyTile`, `LayoutInspectTileService` (1 处对话框) |
| 生成代码 | `ui/floating/codegen/` (app 10 个文件) | 4 (`CodeGenerateDialog` 2, `ModelDuplicateDialog` 2) | 从布局范围窗口的节点菜单 "生成代码" 进入; 生成代码模型的管理页在 P3.4 |
| 悬浮控制条 | `ui/floating/controller/` (`FloatingControllerWindow`, `FloatingControllerManager`, `ScriptExecutionController`) | 0 | 脚本运行时的控制条, 可跳日志页 |
| 悬浮控制台 | `core/console/ConsoleFloaty.kt`, `FloatingConsoleView.kt`, `ConsoleWindowGeometry.kt` 与布局 `floating_console_expand.xml` 等 | 0 (设置对话框 `ConsoleSettingsDialog` 归 P3.5) | 由脚本的 `console.show()` 打开, 外观可被 `console.setBackgroundColor` / `setTitleBackground` / `setContentTextColors` 等方法改写 (文档站 `console.md` 列出约 28 个 `console.set*` 方法); 随风格的程度见 Q40 |
| 录制结束的处理对话框 | `core/record/GlobalActionRecorder.java` (app) | 1 | 设置 > 录制脚本 (音量减键控制录制) 的录制结果: 保存 / 复制等 |
| 窗口基础设施 | `ui/enhancedfloaty/` (main 12 个文件: `FloatyService`, `FloatyWindow`, `ResizableFloaty*`, `ResizableExpandableFloaty*`) | 0 | 宿主悬浮窗与脚本悬浮窗共用的外框; P7.7 只改宿主窗口用到的外框, 脚本窗口的外观不变 (红线 3) |

## 8. 对话框调用点 (逐文件, 按组)

"(组内共用)" 表示该文件归同组的多个页面共用. 不迁移的三组 (编辑器, 脚本, 打包应用) 列在最后, 供 P7.8 的终止条件核对.

- P3.1 (25 处, 13 个文件): `app/tool/JsonSocketClientTool.kt` 8; `ui/main/drawer/DrawerMenuToggleableItem.kt` 4; `ui/wizard/WizardProfileController.kt` 2 (组内共用); `ui/wizard/permission/PermissionWizardDialog.kt` 2 (cv 1) (组内共用); `app/tool/DebugAdapterTool.kt` 1; `app/tool/McpServerTool.kt` 1; `pluginclient/JsonSocketClient.kt` 1; `ui/devplugin/ConnectionManagerDialog.kt` 1 (cv 1); `ui/devplugin/ServerModeManagerDialog.kt` 1; `ui/devplugin/ServerModeStartFailureDialog.kt` 1; `ui/main/drawer/CommandBasedPermissionItemHelper.kt` 1; `ui/wizard/SetupWizards.kt` 1 (组内共用); `ui/wizard/permission/PermissionWizardRunner.kt` 1 (组内共用)
- P3.2 (74 处, 15 个文件): `ui/common/ScriptOperations.java` 21; `ui/explorer/PrivilegedBackupUi.kt` 13 (cv 2); `ui/explorer/ExplorerArchiveCoordinator.kt` 11; `ui/explorer/PrivilegedExplorerOperationsController.kt` 10; `ui/explorer/ExplorerPdfSearchableUi.kt` 6 (cv 2); `ui/explorer/ExplorerShortcutPageView.kt` 3; `ui/explorer/ExplorerDirectoryAccessUi.kt` 2 (cv 1); `ui/common/ScriptLoopDialog.java` 1 (cv 1); `ui/explorer/ExplorerBatchRenamePluginUi.kt` 1; `ui/explorer/ExplorerDocumentPreviewerPluginUi.kt` 1; `ui/explorer/ExplorerM3uPlaylistPlayer.kt` 1; `ui/explorer/ExplorerPathMenu.kt` 1; `ui/explorer/ExplorerVideoPlayerPluginUi.kt` 1; `ui/explorer/ExplorerView.kt` 1; `ui/main/scripts/EditableFileInfoDialogManager.kt` 1
- P3.3 (2 处, 2 个文件): `ui/doc/DocumentationPageController.kt` 1 (组内共用); `ui/doc/ManualDialog.kt` 1 (cv 1)
- P3.4 (70 处, 38 个文件): `ui/settings/WorkingDirectoryPreference.kt` 8 (cv 1); `ui/companion/export/CompanionPackExportWizard.kt` 7 (cv 6); `ui/settings/ExplorerMenuCustomizationFragment.kt` 6; `ui/settings/transfer/SettingsCategoryPickerStep.kt` 5 (cv 2); `theme/preference/MaterialDialogPreference.kt` 3 (组内共用); `ui/settings/DisplayReleaseHistoryActivity.kt` 3; `ui/settings/LauncherIconPreference.kt` 3; `ui/settings/AboutActivity.kt` 2; `ui/settings/NodeDoctorReportPreference.kt` 2; `ui/settings/RestartStrategyPreference.kt` 2; `ui/settings/transfer/SettingsImportWizard.kt` 2; `theme/preference/MaterialListPreference.kt` 1 (组内共用); `ui/settings/AceEditorPluginUi.kt` 1; `ui/settings/AceLanguageSupportMatrixPreference.kt` 1; `ui/settings/AceLspDeclarationGroupsPreference.kt` 1; `ui/settings/AceLspFileTypesPreference.kt` 1; `ui/settings/AceSemanticLanguagesPreference.kt` 1; `ui/settings/ClearExplorerPlaybackHistoryPreference.kt` 1; `ui/settings/ClearExplorerRecentHistoryPreference.kt` 1; `ui/settings/ClearPluginCenterCachePreference.kt` 1; `ui/settings/CodeEditorSettingsDialog.kt` 1; `ui/settings/DexCompilerPreference.kt` 1; `ui/settings/EditorPinchToZoomPreference.kt` 1; `ui/settings/EditorTextSizePreference.kt` 1; `ui/settings/EditorThemePreference.kt` 1; `ui/settings/GitHubTokenPreference.kt` 1; `ui/settings/LauncherShortcutsPreference.kt` 1 (cv 1); `ui/settings/McpServerSettingsLauncher.kt` 1; `ui/settings/OfficialPluginSettingsLauncher.kt` 1; `ui/settings/R8CompilerPreference.kt` 1; `ui/settings/ScreenCaptureRequestDelayDialogBuilder.kt` 1; `ui/settings/ScriptModuleDebugPrintModulesPreference.kt` 1; `ui/settings/ThreeStoveAgentGuide.kt` 1; `ui/settings/ThreeStoveAgentLauncher.kt` 1; `ui/settings/transfer/DeploymentProgressDialog.kt` 1 (cv 1); `ui/settings/transfer/SettingsExportWizard.kt` 1 (cv 1); `ui/settings/transfer/SettingsOperationSteps.kt` 1; `ui/settings/transfer/SettingsWizardStep.kt` 1
- P3.5 (6 处, 2 个文件): `core/console/ConsoleImpl.kt` 3; `core/console/ConsoleSettingsDialog.kt` 3 (cv 1)
- P3.6 (54 处, 21 个文件): `core/plugin/center/PluginSettingsFragment.kt` 10 (cv 1); `core/plugin/center/PluginInstaller.kt` 7 (组内共用); `core/plugin/center/PluginCenterFragment.kt` 5; `core/plugin/center/PluginCenterSettingsFragment.kt` 5; `core/plugin/center/batch/PluginBatchInstaller.kt` 5; `core/plugin/center/PluginCenterDialogs.kt` 3 (cv 2) (组内共用); `core/plugin/center/PluginInfoDialogManager.kt` 3 (组内共用); `core/plugin/center/PluginInstallActions.kt` 2 (组内共用); `core/plugin/center/PluginInstallCompatibilityPrompt.kt` 2; `core/plugin/center/PluginAbiCompatibilityPrompt.kt` 1; `core/plugin/center/PluginAboutActivity.kt` 1; `core/plugin/center/PluginCenterItem.kt` 1 (组内共用); `core/plugin/center/PluginInstructionCopyCodeDialog.kt` 1; `core/plugin/center/PluginLocalNetworkPermission.kt` 1; `core/plugin/center/PluginNativeAlignmentPrompt.kt` 1; `core/plugin/center/PluginStorageAccessActivity.kt` 1; `core/plugin/center/batch/PluginBatchProgress.kt` 1; `core/plugin/center/update/PluginUpdateAllDialog.kt` 1 (cv 1); `core/plugin/center/wizard/PluginInstallWizardDialog.kt` 1 (cv 1); `core/plugin/guide/MissingPluginGuide.kt` 1; `ui/main/plugin/PluginFragment.kt` 1
- P3.8 (32 处, 15 个文件): `ui/accessibility/A11yRestrictedSettingsGuide.kt` 5; `util/UpdateUtils.kt` 5; `network/update/AppUpdateUi.kt` 3; `permission/LocalNetworkPermission.kt` 3; `ui/accessibility/A11yServiceManagerDialog.kt` 3 (cv 1); `ui/accessibility/RootManagerAppsDialog.kt` 2 (cv 2); `util/DialogUtils.kt` 2; `util/IntentUtils.kt` 2; `network/UpdateChecker.java` 1; `permission/PostNotificationsPermission.kt` 1; `ui/accessibility/A11yEventMonitorDialog.kt` 1 (cv 1); `ui/common/ManagerSettingsSection.kt` 1 (cv 1); `ui/common/RxDialogs.java` 1; `ui/dialog/InfoDialog.kt` 1 (cv 1); `ui/widget/ColumnsDialog.kt` 1 (cv 1)
- P7.1 (35 处, 11 个文件): `theme/app/ColorSelectBaseActivity.kt` 9 (cv 2) (组内共用); `theme/app/IntelligentConditionDialogs.kt` 8 (cv 3); `theme/app/IntelligentLibraryEditorActivity.kt` 6 (cv 2); `theme/app/ColorLibraryDialogs.kt` 5 (组内共用); `theme/app/ColorDerivationDialog.kt` 1 (cv 1) (组内共用); `theme/app/ColorInfoDialogManager.kt` 1 (组内共用); `theme/app/ColorItemsActivity.kt` 1; `theme/app/ColorLibraryExchange.kt` 1 (组内共用); `theme/app/DerivedColorsSetting.kt` 1; `theme/app/SeedLibraryWizard.kt` 1 (cv 1) (组内共用); `theme/app/VirtualColorLibraryActivity.kt` 1
- P7.2 (31 处, 8 个文件): `storage/history/TrashRestoreController.kt` 8; `storage/history/VersionHistoryController.kt` 6 (组内共用); `ui/storage/TrashActivity.kt` 5; `ui/storage/BatchRenameHistoryActivity.kt` 4; `ui/storage/RevisionListActivity.kt` 3; `storage/history/TrashPreviewController.kt` 2; `ui/storage/VersionHistoryActivity.kt` 2; `ui/storage/BaseSearchSortListActivity.kt` 1 (组内共用)
- P7.3 (24 处, 4 个文件): `ui/project/BuildActivity.java` 17 (cv 2); `ui/project/ProjectConfigFields.kt` 3; `ui/keystore/ManageKeyStoreActivity.kt` 2; `ui/project/ProjectConfigActivity.kt` 2 (cv 1)
- P7.4 (8 处, 5 个文件): `ui/shortcut/ShortcutBackupActivity.kt` 4; `timing/ExactAlarmPermissionHelper.kt` 1; `ui/shortcut/ShortcutCreateActivity.java` 1 (cv 1); `ui/timing/TimedTaskSettingActivity.kt` 1; `util/ShortcutUtils.kt` 1
- P7.5 (3 处, 3 个文件): `ui/error/ErrorDialogActivity.java` 1; `ui/error/HangNotice.kt` 1; `ui/error/HangReportActivity.kt` 1
- P7.6 (14 处, 6 个文件): `ui/edit/keyboard/SymbolsSettingsActivity.kt` 9; `core/plugin/autojs4/AutoJs4Comparison.kt` 1; `external/open/ImportProjectIntentActivity.kt` 1; `ui/autojs4/AutoJs4RuntimePluginUi.kt` 1; `ui/companion/apply/CompanionPackDiscovery.kt` 1; `ui/companion/apply/CompanionPackOpenActivity.kt` 1
- P7.7 (21 处, 9 个文件): `ui/floating/CircularMenu.java` 5 (cv 1); `ui/floating/layoutinspector/search/FilterProfileDialog.kt` 5 (cv 2); `ui/floating/layoutinspector/NodeInfoDialog.kt` 3 (cv 1); `ui/floating/codegen/CodeGenerateDialog.kt` 2; `ui/floating/codegen/ModelDuplicateDialog.kt` 2 (cv 1); `core/record/GlobalActionRecorder.java` 1; `external/tile/LayoutInspectTileService.java` 1; `ui/floating/LayoutFloatyWindow.kt` 1; `ui/floating/layoutinspector/search/SearchResultsDialog.kt` 1 (cv 1)
- P7.8 (7 处, 6 个文件): `core/plugin/python/PythonInteractiveInput.kt` 2; `core/debug/ui/DebugRun.kt` 1; `core/plugin/installer/InstallerPluginUi.kt` 1; `core/plugin/terminal/TerminalLauncher.kt` 1; `ui/jvm/JvmSourcePluginUi.kt` 1; `ui/python/PythonRuntimePluginUi.kt` 1
- N2 (2 处, 1 个文件): `runtime/api/Dialogs.java` 2
- N3 (1 处, 1 个文件): `inrt/launch/AssetsProjectLauncher.kt` 1 (组内共用)
- N4 (63 处, 12 个文件): `ui/edit/EditorView.kt` 24 (cv 1); `ui/edit/editor/ace/AceEditorFontDialog.kt` 8; `ui/edit/EditorMenu.java` 7; `ui/edit/debug/EditorDebugPanelController.kt` 5; `ui/edit/editor/service/EditorFileService.kt` 4; `ui/edit/keyboard/AceActionFavoritesDialog.kt` 4 (cv 1); `ui/edit/EditActivity.kt` 3; `ui/edit/debug/EditorBreakpointDialogs.kt` 3 (cv 2); `ui/edit/editor/service/EditorVersionHistoryService.kt` 2; `ui/edit/editor/CodeEditor.kt` 1; `ui/edit/editor/encoding/EditorEncodingDialog.kt` 1; `ui/edit/toolbar/DebugToolbarFragment.java` 1

## 9. P3 与 P7 的分组建议

### 9.1 分组 (各组文件互不重叠)

| 组 | 范围 (相对 `org/autojs/autojs/`, 两个源集合计) | 文件 | 行数 | 对话框构造 | 其中 customView | 列表 / 输入 / 进度 | 弹出菜单 | AlertDialog | 布局 (只此组用 / 与他组共用) |
|---|---|---|---|---|---|---|---|---|---|
| P3.1 主页框架, 抽屉与首次启动向导 | `ui/main/MainActivity`, `ui/main/FloatingActionMenu`, `ui/main/ViewPagerFragment`, `ui/main/QueryEvent`, `ui/main/ViewStatesManageable`, `ui/main/drawer/*`, `ui/wizard/*`, `ui/devplugin/*`, `app/tool/*`, `pluginclient/*` | 77 | 13046 | 25 | 2 | 2 / 2 / 2 | 0 | 0 | 8 / 7 |
| P3.2 文件管理器 | `ui/explorer/*`, `ui/main/scripts/*`, `ui/common/ScriptOperations`, `ui/common/ScriptLoopDialog`, `core/plugin/explorer/*` | 122 | 30901 | 74 | 6 | 13 / 7 / 18 | 7 | 0 | 9 / 1 |
| P3.3 任务页与文档页 | `ui/main/task/*`, `ui/doc/*` | 10 | 1969 | 2 | 1 | 0 / 0 / 0 | 0 | 0 | 5 / 2 |
| P3.4 设置一族 | `ui/companion/export/*`, `ui/settings/*`, `theme/preference/*` | 131 | 14649 | 70 | 15 | 16 / 3 / 10 | 2 | 0 | 21 / 2 |
| P3.5 日志页 | `ui/log/*`, `core/console/*` | 23 | 5048 | 6 | 1 | 1 / 1 / 0 | 2 | 0 | 5 / 0 |
| P3.6 插件中心一族 | `core/plugin/center/*`, `ui/main/plugin/*`, `core/plugin/guide/*` | 165 | 26424 | 54 | 5 | 10 / 1 / 3 | 2 | 0 | 24 / 5 |
| P3.8 核心集共用的对话框件 | `util/DialogUtils`, `util/UpdateUtils`, `util/IntentUtils`, `ui/filechooser/*`, `ui/common/*`, `ui/dialog/*`, `ui/widget/ColumnsDialog`, `ui/accessibility/*`, `network/*`, `permission/*`, `app/AppLevelThemeDialogBuilder`, `theme/dialog/*` | 52 | 7272 | 32 | 7 | 4 / 0 / 3 | 0 | 0 | 7 / 4 |
| P7.1 主题色页面 | `theme/app/*` | 39 | 7135 | 35 | 9 | 12 / 3 / 0 | 0 | 0 | 12 / 0 |
| P7.2 存储: 回收站, 版本历史, 差异, 批量重命名历史 | `ui/storage/*`, `storage/history/*` | 51 | 6321 | 31 | 0 | 3 / 2 / 3 | 0 | 0 | 9 / 0 |
| P7.3 项目与打包 | `ui/project/*`, `ui/keystore/*` | 11 | 6438 | 24 | 3 | 4 / 4 / 0 | 1 | 0 | 7 / 3 |
| P7.4 定时任务, 快捷方式, 桌面小组件 | `ui/timing/*`, `ui/shortcut/*`, `external/widget/*`, `timing/ExactAlarmPermissionHelper`, `util/ShortcutUtils` | 10 | 2121 | 8 | 1 | 3 / 0 / 0 | 0 | 0 | 6 / 2 |
| P7.5 错误与诊断 | `ui/error/*`, `ui/settings/memory/*` | 11 | 977 | 3 | 0 | 1 / 0 / 0 | 0 | 0 | 5 / 1 |
| P7.6 零散页面 | `ui/edit/keyboard/SymbolsSettingsActivity`, `ui/main/scripts/DisplayManifestActivity`, `ui/main/scripts/DisplayMediaInfoActivity`, `ui/main/scripts/DisplayExifInfoActivity`, `ui/main/scripts/BaseDisplayContentActivity`, `ui/main/scripts/MarkupGrammarLocator`, `ui/main/scripts/MediaInfoGrammarLocator`, `external/tasker/*`, `external/open/*`, `external/shortcut/*`, `ui/companion/*`, `ui/qrcode/*`, `ui/autojs4/*`, `core/plugin/autojs4/AutoJs4Comparison`, `engine/RuntimeAgentAccessActivity` | 47 | 8201 | 14 | 0 | 5 / 3 / 1 | 1 | 3 | 8 / 3 |
| P7.7 宿主自有的悬浮窗 (Q15) | `ui/floating/*`, `ui/enhancedfloaty/*`, `core/console/ConsoleFloaty`, `external/tile/*`, `core/record/*` | 82 | 12508 | 21 | 7 | 3 / 1 / 1 | 1 | 0 | 17 / 1 |
| P7.8 其余对话框 (插件客户端, 运行时插件的宿主界面等) | 上面各组之外含对话框的文件 (`core/plugin/*` 的运行时插件界面, `core/debug/ui/`, `ui/jvm/`, `ui/python/`; 只计这些文件) | 6 | 979 | 7 | 0 | 1 / 2 / 2 | 0 | 0 | 2 / 1 |
| W 经典 View 公共控件 (Compose 页面不用; P4.3 token 化) | `ui/widget/*`, `theme/widget/*`, `ui/fragment/*`, `ui/pager/*`, `ui/viewmodel/*` | 58 | 4333 | 0 | 0 | 0 / 0 / 0 | 0 | 0 | 7 / 0 |
| N1 透明跳板与启动页 | `ui/splash/*` | 1 | 67 | 0 | 0 | 0 / 0 / 0 | 0 | 0 | 1 / 0 |
| N2 脚本界面与脚本对话框 (D10) | `core/ui/*`, `runtime/*`, `engine/*`, `execution/*`, `core/permission/*`, `core/activity/*` | 1081 | 184064 | 2 | 1 | 3 / 26 / 8 | 0 | 2 | 12 / 2 |
| N3 打包应用 | `inrt/*` | 19 | 1328 | 1 | 0 | 0 / 0 / 0 | 0 | 1 | 3 / 0 |
| N4 编辑器 (外框跟随编辑器主题, Q15) | `ui/edit/*` | 119 | 36961 | 63 | 4 | 8 / 5 / 0 | 1 | 0 | 26 / 1 |
| X 调试构建专用 (探针 / 冒烟) | `src/debug`, `src/appDebug` | 18 | 1683 | 0 | 0 | 0 / 0 / 1 | 0 | 0 | 0 / 0 |

- W 组是经典 View 的公共控件 (`ThemeColor*` 控件, 列表与分页控件等), Compose 页面不用它们, 只在 P4.3 token 化; P7.8 的 "文件" 一栏只计含对话框的文件; N2 (脚本运行时) 的文件数是整个运行时, 只有 2 处对话框在 `runtime/api/Dialogs.java`.
- 对话框改写的分工 (T19): 每个 P3.1 - P3.6 / P7.1 - P7.7 条目改写自己组内文件里的全部对话框调用点与弹出菜单, 所以 P3.8 只负责共用的对话框件 (第 8 节 P3.8 一行的 15 个文件) 并核对核心集 263 处全部改完; P7.8 负责 P7.8 组的 6 个文件并核对全宿主. P3.7 不再改页面文件, 改为 `UC/` 里 "菜单 XML -> Compose 菜单" 的适配 (同一份 `res/menu` 定义两套界面共用, 可见性与勾选状态沿用现有的 `onPrepareOptionsMenu` 逻辑) 与核心集 11 份菜单的走查.

### 9.2 建议的先后与并行

1. P3.4 设置一族先做: 由 preference XML 驱动的通用 Compose 渲染 (宿主 5 份 preference XML 共 123 项, 插件中心设置与插件通用设置页的 3 份共 114 项) 是 P3.6 插件设置页的前提; 文件 131 个 (含设置导入导出里的伴生包导出向导 `ui/companion/export/`), 对话框 70 处.
2. 与 P3.4 并行: P3.3 任务与文档 (10 个文件, 2 处对话框), P3.5 日志 (23 个文件, 6 处; 控制台内容视图嵌入保留), P3.2 文件管理器 (最大的一组: 122 个文件, 约 3.1 万行, 74 处对话框, 7 处弹出菜单; 排在 inrt-slim P6.14 之后).
3. P3.1 主页框架与抽屉: 外框可以先做, 未迁移的标签页内容在过渡期以嵌入 View 的方式放进 Compose 外框; 抽屉 49 个文件, 18 处对话框.
4. P3.6 插件中心一族 (165 个文件, 约 2.6 万行, 54 处对话框): 依赖 P3.4 的通用设置渲染, 并排在 inrt-slim P6.15 (插件中心 main -> app) 之后.
5. P3.7 菜单适配在 P3.1 - P3.6 开工前完成 (它们都要用); P3.8 共用对话框件与 P3.1 - P3.6 并行 (文件不重叠), P3.9 收口最后.
6. P7: P7.1 主题色 (39 个文件, 35 处) 与 P7.2 存储 (51 个文件, 31 处) 是从核心集一步可达的页面 (设置 / 抽屉 > 主题色, 抽屉 > 回收站 / 版本历史), 建议 6.9.0 之后的第一批; P7.3 - P7.6 互不依赖, 可并行; P7.7 悬浮窗单独一批 (要在不支持跨窗口模糊的 XQ-AT72 上验证底色).

### 9.3 与在途主题的重叠 (发卡前用 Grep 再看一次看板)

| 在途条目 | 动的文件 | 影响的 ui-theme 条目 | 建议 |
|---|---|---|---|
| plugin-center 第三期 | 2026-11-21 全部完成 (38 / 38); 剩下的 Q170 小卡只改插件仓库 | P3.6, P4.9 原写的 "在第三期收口之后" 已满足 | 改为跟 inrt-slim P6.15 错开 |
| inrt-slim P6.15 插件中心搬迁 (D35) | `core/plugin/center` 177 类 main -> app, 拆 `PluginCenterState.kt` / `PluginIndexEntry.kt`, 22 处切口 | P3.6 (165 个文件), P4.9 | P3.6 与 P4.9 在 P6.15 之后开工 |
| inrt-slim P6.16 `network` 与更新检查 | 29 类 -> app | P3.8 的 `network/UpdateChecker.java`, `network/update/AppUpdateUi.kt` | P3.8 改这两个文件排在 P6.16 之后 |
| inrt-slim P6.14 文件管理搬迁 (D36) | 160 类 + explorer 存根, 5 处切口 | P3.2, P4.4 | P6.14 的验收已写 "与 ui-theme 批次 2 错开"; P3.2 排在 P6.14 之后 |
| inrt-slim P6.17 小块合并 | 历史 / 回收站界面 17 类, wdullaer 与 `ThemeColorHelper` 两个重载, 导入 / 备份 19 类 | P7.2, P7.4 (`TimedTaskSettingActivity` 的日期时间选择), P3.4 的设置导入导出 | P6.17 先做; ui-theme 批次 2 的 P4 切片避开这些文件 |
| inrt-slim P6.11 `ApkBuilder` 门面 | 33 类, 宿主打包页是验收页 | P7.3 (`BuildActivity`) | P7.3 在 P6.11 之后 |
| inrt-slim P6.18 宿主残留 | 116 个文件逐个核对后搬 | 未逐个对照 | 各 P3 / P4 卡片开工前 Grep 该条的核对表 |
| inrt-slim P6.13 编译链 | 12 处切口, 含 `ScriptExecuteActivity` | 无 (脚本界面不迁移) | - |

## 10. 新登记的待决事项

编号 Q40 - Q46 (ROADMAP 附录 A 与看板待决区同步登记; 都不阻塞批次 1 与批次 2; Q17 的完整选项也在附录 A).

- Q40 悬浮控制台随风格的程度 (D10 与 Q15 的交叉; P7.7 开工前出题). 悬浮控制台由脚本的 `console.show()` 打开, 脚本可以用 `console.setBackgroundColor`, `setTitleBackground`, `setContentTextColors` 等方法 (文档站 `console.md` 约 28 个 `console.set*`) 改它的外观. 选项: (a) 推荐: 只换默认外观, 脚本没有设置的项按风格取值, 脚本设置过的项照旧生效 (既有脚本的观感不变, 与红线 3 一致); (b) 视为脚本悬浮窗, 不随风格; (c) 风格优先, 覆盖脚本的设置 (会改变既有脚本的外观). 影响: P7.7. 改选返工: (b) 从 P7.7 去掉一项, 小; (c) 要改 D10 与红线 3 的措辞.
- Q41 - Q45 是 Q19 B (D15: 玻璃的图片背景经契约 v2 以缩略图下发给插件) 派生的问题: 缩略图的尺寸与格式, 传输方式, 下发哪些来源, 隐私说明与开关, 第三方插件是否同样对待 (现状: 外观契约只对官方插件开放, 签名级权限 `org.autojs.permission.PLUGIN` 加官方校验). 选项见 ROADMAP 附录 A, P6.1 开工前出题.
- Q46 编辑器里的对话框 (63 处, N4 组) 在非经典风格下怎样显示 (D6 与 D14 的交叉). 选项: (a) 推荐 改写为 Compose 对话框, 形状随风格, 颜色取编辑器主题 (沿用 `EditorMaterialDialogThemeDelegate` 的取色); (b) 保持现有的编辑器主题 MaterialDialog, 不改写; (c) 改写并完全按应用风格显示. 影响: P7.8. P7.8 开工前出题.

## 11. 未核对与局限

- 页面归属按类名引用计算, 经反射, 登记表 (`FlavorRegistrations`, `HostUi`) 或清单接入的类归不到页面, 只计在组里 (第 4.2 节的 "不可达").
- 操作清单中 "从代码归纳" 的部分是按字符串资源与点击处理归纳的, 没有在设备上逐项点过; P3 各条开工时先在经典界面上对照一遍, 有遗漏就补进本文件.
- 设备测试一栏只按类名匹配, 没有区分 "按 View id 找控件" 的测试与只启动页面的测试 (research-04 的未确认项); T16 要求的 "按 View id 的设备测试只在经典下跑" 由 P2.6 统计.
- 透明跳板页没有逐个在设备上确认 "无可见界面"; 判断依据是主题 (`*.Transparent`, `Theme.NoDisplay`) 与代码 (`finish()` 在 `onCreate` 内).
