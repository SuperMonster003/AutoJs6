# P2 证据: 显示模式的设置, 对话框与入口 (2026-11-26, mc-mode-scale)

条目: ROADMAP P2.1 - P2.2 (T3 - T7, 派生 T18 - T20). 提交: P2.1 `ba95e665f`, P2.2 见 ROADMAP (本文件随 P2.2 入库).

## 构建

- 隔离克隆 (基于 `56a9ff0f9`, 加上 P2.1 与 P2.2 的文件), 经构建闸门在工作机上运行 `:app:testAppDebugUnitTest`, `:inrt:compileInrtDebugKotlin` 与 `:app:assembleAppDebug :app:assembleAppDebugAndroidTest` (三条命令分别排队). 共享工作区的 HEAD 此后被其他主题推进 (inrt-slim, feedback-680), 与本条目的代码文件不相交, 只有 11 个 `strings.xml` 有其他提交; 提交时按当时的 HEAD 合入本条目的字符串改动, 没有对新 HEAD 再做一次全量构建.
- debug 宿主 versionName 6.8.1, 设备测试用 x86_64 分包.

## 单元测试

`:app:testAppDebugUnitTest` 全量 8513 例, 失败 2 例, 跳过 30 例. 两例失败与本条目无关, 是基线 `56a9ff0f9` 上其他会话在途的相机改动留下的积压: `ScriptModuleArityTest.checksInTheSourceAgreeWithTheDeclaredCounts` (camera.* 的参数个数) 与 `PickResultTypeInitOrderTest`.

与本条目有关的类全部通过:

| 类 | 例数 | 覆盖 |
| --- | --- | --- |
| `MultiColumnPolicyTest` | 11 | 三种模式的生效值, 分栏数按 180dp 收紧, 每栏列数按栏宽收紧 (扣除分隔线), 横竖由整个容器判定后下发给每一栏 (T6), 不支持分栏的宿主按平铺布局且不改写存储 (T18), 三种副标题的数值 |
| `MultiColumnKeysTest` | 4 | 两个界面各 7 个键的默认值, 读写, 越界值, "使用默认值" 删除全部 7 个键 |
| `ExplorerKeysTest` | 12 | 列数候选键与新键 |
| `SettingsRegistryGuardTest` | 8 | 新键的登记 |
| `SettingsDomainsTest` | 3 | 设置分类 |
| `ColumnPolicyTest` | 11 | 列数规则 (回归) |
| `ExplorerColumnPolicyTest` | 11 | 文件列表上限 (回归) |
| `ExplorerPathMenuSectionsTest` | 9 | 路径菜单 "多栏显示" 行与副标题 |
| `ExplorerPathMenuPageTest`, `ExplorerPathMenuPlacementTest` | 5, 5 | 路径菜单 (回归) |
| `PluginCenterColumnsTest` | 4 | 插件列表列数 (回归) |

## 检查

| 检查 | 结果 |
| --- | --- |
| `py -3.12 -I .python/check_translations.py` | `CHANGELOG_TRANSLATIONS_OK languages=10` |
| `py -3.12 -I tools/plugin-center/ascii_punctuation_check.py` | PASS, 0 行含非 ASCII 标点 |
| `py -3.12 -I tools/size/inrt_move_list.py --gate` | 0 / 0 / 0 |
| `py -3.12 -I tools/size/inrt_res_owner.py --gate` | 0 / 0 |
| `py -3.12 -I tools/size/inrt_string_owner.py --check` | 0 / 0 |
| `py -3.12 -I tools/settings/inventory.py --check` (输出指到临时目录) | classification problems 0, default conflicts 0, settings without default source 0 |

## 设备测试

设备: 模拟器 AVD_API_33 (只读, emulator-5774, 在构建工作机上运行), 用 `wm size` / `wm density` 模拟三种屏幕 (同 P1):

| 尺寸 | wm | dp |
| --- | --- | --- |
| 手机 (等效 XQ-AT72) | 1096 x 2560 @ 420 | 418 x 975 |
| 平板 (等效小米平板 968e9f18) | 1800 x 2880 @ 340 | 847 x 1355 |
| 窄屏 (等效 G8441) | 720 x 1280 @ 320 | 360 x 640 |

`ColumnsDialogDeviceTest` (10 例) 与 `PluginCenterColumnsDeviceTest` (7 例), 每种尺寸 17 / 17 通过 (共 51 例次).

`ColumnsDialogDeviceTest` 中与 P2.2 验收对应的用例:

| 验收项 | 用例 |
| --- | --- |
| 三种模式下各组的可用状态与默认值, "使用默认值" | `eachModeShowsItsGroupsAndUseDefaultBringsThemBack`: 以支持分栏的测试规格 (内存存储) 依次点按三种模式, 每种模式只显示自己的组 (T19), 默认值为平铺 / 列数 "自动" / 分栏数 2 / 每栏列数 "自动"; "分栏数" 改变时 "每栏列数" 的灰显即时刷新 (T20); "使用默认值" 后模式与三组数字都回到默认值, 7 个键全部删除 |
| 不支持分栏的界面 | `aStoredSplitModeIsLaidOutTiledAndKeptWhereThePageHasNoPanes`: 两个真实界面 (`supportsSplit = false`) 不显示模式行与分栏的两组, 存储的分栏模式按平铺显示且不被改写 (T18) |
| 副标题三种写法, 11 种语言 | `theSummaryHasAFormForEachModeInEveryLanguage`: 平铺 "自动 (竖 2, 横 3)" / "竖 2, 横 4", 分栏 "分栏: 竖 2, 横 2", 分栏 + 平铺 "分栏 + 平铺: 竖 2 x 1, 横 2 x 2", 11 个语言目录逐一核对 |
| 11 种语言的排布 | `theChoicesFitA360dpScreenInEveryLanguage`, `arabicMirrorsTheRows` |
| 其余 (P1 已有, 随新对话框更新) | `bothRowsFollowTheLimitsOfTheDisplay`, `aDisabledNumberIgnoresATapAndAnEnabledOneIsStored`, `aStoredValueAboveTheLimitIsShownTightenedAndKept`, `everyEnabledChoiceCanBeScrolledToAndTapped`, `inLandscapeTheDialogOpensOnTheLandscapeGroups` |

`PluginCenterColumnsDeviceTest.thePageItsMenuItemAndTheSettingsPageShareTheColumnSettings` 核对插件中心菜单项与设置项改名为 "多栏显示" 后打开同一个对话框, 副标题跟随设置.

入口改名 (T7): 文件管理器路径菜单行与设置项, 插件中心菜单项与设置项, 主页插件标签 Fab "更多" 里的项, 都改为 "多栏显示" (`text_multi_column`, 删除 `text_explorer_columns`); 菜单项与设置项的 id 与键不变. 对话框新增模式行与四组数字的 id (`multi_column_mode`, `multi_column_panes_*`, `multi_column_pane_columns_*`, 在 `ids_explorer_path_menu.xml`). `tools/explorer/device_columns_check.py` 随之改为按新文字定位.
