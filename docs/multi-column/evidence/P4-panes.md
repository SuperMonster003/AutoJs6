# P4 证据: 插件中心分栏 (2026-11-27, mc-pc-panes)

条目: ROADMAP P4.1 - P4.3 (T5, T6, T8, T10, D3, 派生 T40 - T49). 提交: P4.1 `7607fbe8e`, P4.2 `a24648afe`, P4.3 见 ROADMAP (本文件随 P4.3 入库).

## 构建

- 隔离克隆 `E:/.cache/mc-pc-panes-host` (起点 `34a789bc4`, 随共享工作区依次后移到 `19cfdc2b5` (P5.1), `62124e899` (P5.2) 与 `f0326afee` (P5.4, P5.3)), 经构建闸门在工作机上运行 `:app:assembleAppDebug :app:assembleAppDebugAndroidTest` 与 `:app:testAppDebugUnitTest --tests ...` (分别排队). 提交时回到共享工作区, 按当时的 HEAD 只合入本条目的文件.
- debug 宿主 versionName 6.8.1, 设备测试用 x86_64 分包.

## P4.1 把列表状态抽成 "栏" (T10)

新类 `A/core/plugin/center/PluginCenterPane.kt` 持有一栏的列表状态与渲染管线, 布局 `AR/layout/plugin_center_pane.xml`; 平铺 = 只有第 0 栏, 沿用原有的视图 id 与存储键. 验收是现有的设备测试不变地通过.

| 测试类 | 手机 | 平板 | 窄屏 |
| --- | --- | --- | --- |
| `PluginCenterActionPositionDeviceTest` | 5 / 5 | 5 / 5 (见下) | 5 / 5 |
| `PluginCenterCategoryDeviceTest` | 8 / 9, 跳过 1 | 8 / 9, 跳过 1 | 8 / 9, 跳过 1 |
| `PluginCenterColumnsDeviceTest` | 7 / 7 | 7 / 7 | 7 / 7 |
| `PluginCenterDeferredPageDeviceTest` | 6 / 7, 跳过 1 | 6 / 7, 跳过 1 | 6 / 7, 跳过 1 |
| `PluginCenterMultiSelectDeviceTest` | 10 / 10 | 10 / 10 | 10 / 10 |
| `PluginCenterPresentationDeviceTest` | 6 / 6 | 6 / 6 | 6 / 6 |
| `PluginCenterRowPolishDeviceTest` | 7 / 8, 跳过 1 | 7 / 8, 跳过 1 | 7 / 8, 跳过 1 |
| `PluginCenterRowStateDeviceTest` | 6 / 6 | 6 / 6 | 6 / 6 |
| `PluginCenterUpdateAllDeviceTest` | 4 / 4 | 4 / 4 | 4 / 4 |
| `PluginCenterUpdateEntriesDeviceTest` | 4 / 5, 跳过 1 | 4 / 5, 跳过 1 | 4 / 5, 跳过 1 |
| `PopupOverlayDisabledItemsDeviceTest` | 5 / 5 | 5 / 5 | 5 / 5 |
| `PluginIconGestureDeviceTest` | 10 / 10 | 10 / 10 | 10 / 10 |
| `HostCenterSmokeDeviceTest` | 1 / 1 | 1 / 1 | 1 / 1 |
| `ColumnsDialogDeviceTest` | 10 / 10 | 10 / 10 | 10 / 10 |
| `MultiColumnBarDeviceTest` | 9 / 9 | 9 / 9 | 9 / 9 |
| `MultiColumnPinchDeviceTest` | 4 / 4 | 4 / 4 | 4 / 4 |

- 跳过的都是各测试原有的条件跳过 (例如需要真实索引或特定插件的用例), 与抽取前相同.
- 手机尺寸第一轮有 5 个类失败, 原因是测试经私有字段取列表适配器 (抽取后适配器在栏里); `PluginCenterColumnsDeviceTest` / `PluginCenterRowPolishDeviceTest` 改经测试钩子 `paneAdapterForTest()` 取第 0 栏的适配器, 其余 3 个类是同一轮里排在其后受影响的, 重跑全部通过.
- 平板尺寸的 `PluginCenterActionPositionDeviceTest` 第一轮 4 / 5: 两列时第二列的行在列表坐标里位于别处, 测试改为按行内坐标比较 "更多" 与主动作单元格 (`offsetDescendantRectToMyCoords`), 之后三种尺寸都是 5 / 5.
- `tools/plugin-center/p9_columns_check.py grid` 在三种尺寸与主页插件标签 PASS (主页标签刚打开时列表还没加载会 FAIL 一次, 等 8 秒后 PASS, 属脚本时序).

## P4.2 分栏与分栏 + 平铺 (D3, 派生 T40 - T49)

页面的各栏放在共用容器 `M/ui/widget/MultiColumnPanes` 里 (P5.1 提交): 第 0 栏是布局里原有的列表, 第 1 栏起由容器按宽度与设置新建, 经 `PluginCenterPane` 同样设置 (下拉刷新, 多选, 缩放, 多选工具栏的内边距). 每栏的排序与筛选经新类 `A/core/plugin/center/PluginCenterPaneMemory.kt` 读写: 第 0 栏沿用原有键, 第 1 栏起存于同一命名存储的两个 JSON 数组键 (T46). 活动栏 = 最后触碰的一栏, 多栏时显示主题色细条, 排序 / 筛选对话框, 工具栏搜索与搜索框作用于它 (T45, T47). 横幅, 暂缓说明, 下拉刷新, 多选在各栏共用 (T49). `PluginCenterColumns.SUPPORTS_SPLIT` 打开, 双指缩放按 T8.

### 变基到 P5.2

开发时的起点是 P5.1 (`19cfdc2b5`); 提交前共享工作区前进到 P5.2 (`62124e899`), 它改了共用容器的接口:

- `createPane` / `onPaneRemoved` 的 `initial: Boolean` 改为 `MultiColumnPanes.Change` (`INITIAL`, `RESIZE`, `SETTING`). 插件中心改为与文件页 T30 相同的增删规则, T43 据此改写: 因页面变窄 (`RESIZE`) 而离开的栏保留分类, 搜索词与滚动位置, 变宽后原样回来; 因设置 (`SETTING`) 而离开的栏只保留已存储的排序与筛选, 其搜索词, 滚动位置与分类连同其后各栏一并丢弃 (`PluginCenterCategoryController.forget`).
- 分隔线不再占宽度 (T33): 设备测试按 "栏数 = floor(宽度 / 180dp)" 核对, 360dp 的窄屏因此排得下两栏, 变基前在窄屏跳过的 8 个用例现在都实际运行.
- `ColumnsDialogDeviceTest` 按 P5.2 的版本重放 P4.2 的改动: 插件中心的对话框与文件页一样提供模式, 存储的 "分栏 + 平铺" 按原样选中且不改写.

### 设备测试 (AVD_API_33 只读, 工作机, emulator-5788)

新测试 `PluginCenterPanesDeviceTest` 10 例, 三种尺寸 (手机 1096x2560@420, 平板 1800x2880@340, 窄屏 720x1280@320) 都是 10 / 10:

| 用例 | 核对 |
| --- | --- |
| `twoPanesKeepTheirOwnCategoryFilterSortAndSearch` | 两栏各设不同的分类, 筛选, 排序与搜索词后互不影响 (D3) |
| `theToolbarSearchActsOnTheActivePaneAndShowsItsQuery` | 工具栏搜索只改活动栏; 换栏后搜索框显示该栏的搜索词 (T45); 收起搜索清除所有栏 (T44) |
| `thePanesKeepTheirStateThroughARecreationAndARotation` | 重建与旋转后各栏的分类, 筛选, 搜索词与活动栏保留 (T47) |
| `eachPaneKeepsItsScrollPositionThroughARecreation` | 各栏滚动位置在重建后恢复 (T48) |
| `theSelectionIsOneForAllPanes` | 选择集合跨栏一致 (T49) |
| `theHomeTabSplitsAsThePageDoes` | 主页插件标签与独立页同样分栏 |
| `thePanesMirrorInARightToLeftLayout` | RTL 栏序镜像 |
| `theNumberOfPanesTightensToKeepEachOne180dpWide` | 栏数收紧到每栏不窄于 180dp (T5, T33) |
| `aPaneTheNarrowerPageDropsComesBackAsItWas` | 页面变窄时离开的栏变宽后原样回来 (T43, `RESIZE`) |
| `aPinchInTheSplitModeChangesThePanesAndAPaneComingBackStartsWithoutAQuery` | "分栏" 模式下双指缩放改变栏数, 设置新增的栏不带搜索词 (T8, T43, T44) |

P4.1 的 16 个回归设备测试类 (同一构建, 同一 AVD):

| 测试类 | 手机 | 平板 | 窄屏 |
| --- | --- | --- | --- |
| `PluginCenterActionPositionDeviceTest` | 5 / 5 | 5 / 5 | 5 / 5 |
| `PluginCenterCategoryDeviceTest` | 8 / 9, 跳过 1 | 8 / 9, 跳过 1 | 8 / 9, 跳过 1 |
| `PluginCenterColumnsDeviceTest` | 7 / 7 | 7 / 7 | 7 / 7 |
| `PluginCenterDeferredPageDeviceTest` | 6 / 7, 跳过 1 | 6 / 7, 跳过 1 | 6 / 7, 跳过 1 |
| `PluginCenterMultiSelectDeviceTest` | 10 / 10 | 10 / 10 | 10 / 10 |
| `PluginCenterPresentationDeviceTest` | 6 / 6 | 6 / 6 | 6 / 6 |
| `PluginCenterRowPolishDeviceTest` | 7 / 8, 跳过 1 | 7 / 8, 跳过 1 | 7 / 8, 跳过 1 |
| `PluginCenterRowStateDeviceTest` | 6 / 6 | 6 / 6 | 6 / 6 |
| `PluginCenterUpdateAllDeviceTest` | 4 / 4 | 4 / 4 | 4 / 4 |
| `PluginCenterUpdateEntriesDeviceTest` | 4 / 5, 跳过 1 | 4 / 5, 跳过 1 | 4 / 5, 跳过 1 |
| `PopupOverlayDisabledItemsDeviceTest` | 5 / 5 | 5 / 5 | 5 / 5 |
| `PluginIconGestureDeviceTest` | 10 / 10 | 10 / 10 | 10 / 10 |
| `HostCenterSmokeDeviceTest` | 1 / 1 (首轮 0 / 1, 见下) | 1 / 1 | 1 / 1 |
| `ColumnsDialogDeviceTest` | 10 / 10 | 10 / 10 | 10 / 10 |
| `MultiColumnBarDeviceTest` | 9 / 9 | 9 / 9 | 9 / 9 |
| `MultiColumnPinchDeviceTest` | 4 / 4 | 4 / 4 | 4 / 4 |

- 跳过的都是各测试原有的条件跳过, 与 P4.1 相同.
- 手机尺寸的 `HostCenterSmokeDeviceTest` 首轮 0 / 1: 安装向导用例报 `NullPointerException: Current state was null unexpectedly. Last stage = STARTED`, 日志显示向导对话框从 `PluginCenterActivity.onCreate` 打开时模拟器很慢 (同一轮插件中心一项检查用了 14559 ms); 单独重跑两次都是 1 / 1, 平板与窄屏第一轮通过, 判为偶发.
- 设备测试的构建是 `62124e899` 之上加 P4.2 的改动. 提交前共享工作区前进到 `f0326afee` (P5.4 第 2 栏起的启动目录, P5.3 文档), 改动只在文件页, 设置清单与 changelog, 与插件中心的文件没有交集; 在其上重跑单测与设置清单, 设备测试没有重跑.

单测 (`:app:testAppDebugUnitTest`, 工作机): `PluginCenterPaneMemoryTest` 4 例 (新), `PluginCenterStoresTest` 7, `SettingsDomainsTest` 3, `MultiColumnPolicyTest` 11, `MultiColumnKeysTest` 4, `PluginCenterColumnsTest` 4, 共 33 / 33; 提交前在 `f0326afee` 之上连同 P5.4 改过的 `ExplorerKeysTest` (14) 重跑, 47 / 47. 设置清单 `tools/settings/inventory.py --check` 0 问题 (在 `f0326afee` 之上重新生成); inrt 三道门禁 (`inrt_move_list.py --gate`, `inrt_string_owner.py --check`, `inrt_res_owner.py --gate`) 都是 0.

### 截图核对

分栏模式在手机竖屏排出两栏, 活动栏顶部的主题色细条 (4px) 只出现在活动栏上, 触碰另一栏后移到那一栏; 一栏时不显示 (T47).

### 测试调整 (不是产品问题)

- `MultiColumnPinchDeviceTest`: 网格自己判断横竖时把多选工具栏的底部内边距算进高度, 360 x 640dp 的显示屏上多选期间会被判成横屏; 改为读取页面判定的横竖 (`MultiColumnPanes.landscape()`, T42).
- `ColumnsDialogDeviceTest`: 插件中心能分栏后, 它的对话框有模式一行 (默认 "平铺"), 见上一节.

## P4.3 changelog

- v6.8.1 "新功能" 第 60 条 (紧跟 P5.3 的 "文件页分栏" 一条, 即多栏显示各条之后) 新增 "插件中心分栏", 10 种语言同时写入. 术语沿用界面字符串与 P5.3 条目: 繁体香港 "分割窗格 / 分割窗格 + 平鋪", 繁体台湾 "分割窗格 / 分割窗格 + 並排", 日语 "分割 / 分割 + タイル", 韩语 "분할 / 분할 + 바둑판", 法语 "Scindé / Scindé + mosaïque", 西班牙语 "Dividido / Dividido + mosaico", 俄语 "Разделение / Разделение + плитка", 阿拉伯语 "مقسم / مقسم + متجانب"; 引号中的 "多栏显示", "每栏列数" 与 "暂缓的插件" 同样取自界面.
- `.python/check_translations.py --record-sync` 记录翻译基线, `.python/generate_markdown.py` 重新生成 `README.md`, `.readme/README-*.md` 与应用内 `CHANGELOG*.md` (22 个文件, 各多一行).
- 检查: `generate_markdown.py --check` 为 `MARKDOWN_OK languages=10 artifacts=22 mode=check`, `check_translations.py` 为 `CHANGELOG_TRANSLATIONS_OK languages=10`, `tools/plugin-center/ascii_punctuation_check.py` 新增 10 行 0 处非 ASCII 标点.
- 阿拉伯语初稿把 "最多 2 栏" 写成双数名词 (没有数字 2), `check_translations.py` 报 `numeric conditions differ from zh-Hans`; 按 P5.3 条目的写法改为 "مثلا 2 على الأكثر" 后通过.
- 未改 (属 P8.2): 同一版本中较早的两条 (第 3 条插件列表多列显示, 第 57 条文件管理器列数选项) 的入口仍写 "> 列数", 入口现名 "多栏显示", 留给 P8.2 合并同一功能的条目时改.
