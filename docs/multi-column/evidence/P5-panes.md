# P5 证据: 文件页分栏与第 2 栏起的启动目录 (2026-11-27, mc-explorer-panes)

条目: ROADMAP P5.1 - P5.4 (T11, T12, 附录 A Q2, 派生 T28 - T38). 提交: P5.1 `19cfdc2b5`, P5.2 `62124e899`, P5.4 `dd290362d`, P5.3 见 ROADMAP (本文件随 P5.3 入库).

## 构建

- 隔离克隆 (起点 `fa8256ccf`, 之后依次加上 P5.1, P5.2, P5.4 的文件), 经构建闸门在工作机上运行 `:app:testAppDebugUnitTest --tests ...` 与 `:app:assembleAppDebug :app:assembleAppDebugAndroidTest` (分别排队). 每笔提交前回到共享工作区, 按当时的 HEAD 三方合并重做 (P5.1 在 `e91a55448` 之上, P5.2 在 `7607fbe8e` 之上, P5.4 在 `62124e899` 之上), 只暂存本条目的 hunk.
- 共享工作区的 `tools/settings/classification.json`, `docs/settings/inventory.md`, `docs/settings/defaults.md` 一直有 mc-pc-panes (插件中心 P4) 未提交的改动: P5.1 与 P5.4 的提交 = 当时的 HEAD + 本条目的 hunk, 工作区里的文件保留对方的改动并合入本条目的 hunk.
- 对照基线: 另建一份 `fa8256ccf` (改动前) 的克隆构建, 用来判定设备测试与设备脚本的失败项是否是改动前就有的.
- debug 宿主 versionName 6.8.1, 设备测试用 x86_64 分包.

## 单元测试

按类运行 (`--tests`), 全部通过:

| 条目 | 例数 | 类 (例数) |
| --- | --- | --- |
| P5.1 | 86 / 86 | `ExplorerKeysTest` 12, `MiscStateKeysTest` 10, `MultiColumnKeysTest` 4, `SettingsDomainsTest` 3, `SettingsRegistryGuardTest` 8, `ExplorerColumnPolicyTest` 11, `ExplorerPathMenuSectionsTest` 9, `ExplorerViewStateLifecyclePolicyTest` 6, `ExplorerViewStateStoreTest` 3, `ColumnPinchStepperTest` 9, `MultiColumnPolicyTest` 11 |
| P5.2 | 66 / 66 | `ExplorerKeysTest` 12, `MiscStateKeysTest` 10, `MultiColumnKeysTest` 4, `ExplorerColumnPolicyTest` 11, `ExplorerViewStateLifecyclePolicyTest` 6, `ExplorerViewStateStoreTest` 3, `ColumnPinchStepperTest` 9, `MultiColumnPolicyTest` 11 |
| P5.4 | 53 / 53 | `ExplorerKeysTest` 14, `MiscStateKeysTest` 10, `SettingsDomainsTest` 3, `ExplorerPaneStartDirectoryTest` 6, `ExplorerViewStateLifecyclePolicyTest` 6, `ExplorerViewStateStoreTest` 3, `SettingsRegistryGuardTest` 8, `ExplorerSettingsTransferTest` 3 |

P5.4 新增的用例:

| 类 | 用例 | 覆盖 |
| --- | --- | --- |
| `ExplorerPaneStartDirectoryTest` | 6 | 第 1 栏总是工作目录; 默认每栏工作目录; "上次的目录" 与没有记录的栏回落; 自定义目录与未设定, 已删除, 超出列表的栏回落; 目录可用 = 存在且可读; 按栏写入时补齐前面的栏并去掉末尾的空项 (T36) |
| `ExplorerKeysTest` | +2 | 默认 "工作目录", 未知的存储值按默认读取; 自定义目录的存储方式同工作目录 (存储根目录之下记相对路径, 根目录本身记 "/", 之外记 `file://` URI, T36) |
| `ExplorerSettingsTransferTest` | +1 | 选项与自定义目录随 "文件管理器" 分类导出与导入, 上次的目录 (状态键, 归 `other`) 不随该分类导出; 不是字符串列表的值被拒 |
| `MiscStateKeysTest`, `SettingsDomainsTest`, `SettingsRegistryGuardTest` | 改 | 新键的登记与所属分类 |

## 检查

| 检查 | 结果 |
| --- | --- |
| `py -3.12 .python/check_translations.py` | `CHANGELOG_TRANSLATIONS_OK languages=10` (`--record-sync` 记录基线后) |
| `py -3.12 .python/generate_markdown.py --check` | `MARKDOWN_OK languages=10 artifacts=22 mode=check` |
| `py -3.12 -I tools/plugin-center/ascii_punctuation_check.py --since 19cfdc2b5~1 <路径>` | P5.1 - P5.4 改动的 75 个文件中自 P5.1 之前新增的 3249 行, 0 处非 ASCII 标点 (PASS) |
| `py -3.12 -I tools/size/inrt_move_list.py --gate` | 每笔提交前 0 / 0 / 0 |
| `py -3.12 -I tools/size/inrt_res_owner.py --gate` | 每笔提交前 0 / 0 |
| `py -3.12 -I tools/size/inrt_string_owner.py --check` | 每笔提交前 0 / 0 |
| `py -3.12 -I tools/settings/inventory.py --check` (输出指到临时目录) | P5.1, P5.4: classification problems 0, default conflicts 0 |

## 设备测试

设备: 模拟器 AVD_API_33 (只读, 在构建工作机上运行, emulator-5662), 用 `wm size` / `wm density` 模拟三种屏幕 (同 P1 - P3):

| 尺寸 | wm | dp | 竖屏最多栏数 |
| --- | --- | --- | --- |
| 手机 (等效 XQ-AT72) | 1096 x 2560 @ 420 | 418 x 975 | 2 |
| 平板 (等效小米平板 968e9f18) | 1800 x 2880 @ 340 | 847 x 1355 | 4 |
| 窄屏 (等效 G8441) | 720 x 1280 @ 320 | 360 x 640 | 2 |

RTL 用 `cmd locale set-app-locales org.autojs.autojs6 --locales ar` 切到阿拉伯语 (手机尺寸), 测试参数 `expectRtl true`, 测完还原.

| 测试类 | 条目 | 手机 | 平板 | 窄屏 | 阿拉伯语 RTL |
| --- | --- | --- | --- | --- | --- |
| `ExplorerPanesDeviceTest` (P5.2 时 6 例) | P5.2 | 6 / 6 | 6 / 6 | 6 / 6 | 6 / 6 |
| `ExplorerPanesDeviceTest` (P5.4 后 10 例) | P5.2, P5.4 | 10 / 10 | 10 / 10 | 10 / 10 | 10 / 10 |
| `ColumnsDialogDeviceTest` | P5.2 (结构随 P4.2 调整) | 10 / 10 | 10 / 10 | 10 / 10 | - |
| 包 `ui.widget` | P5.1, P5.2 | 23 / 23 | 22 / 23 (见下) | 23 / 23 | - |

包 `ui.explorer` 在默认尺寸 (1080 x 2400 @ 420) 下: P5.1 时 53 例, P5.2 时 59 例, 均为 3 例失败, 与基线 `fa8256ccf` 相同 (见 "改动前就有的失败"); 其余未通过的是 assume 跳过 (需要 Shizuku, 3-Stack, APK Inspector).

平板上包 `ui.widget` 两轮 (P5.1) 与一轮 (P5.2) 各有 1 例 `MultiColumnBarDeviceTest` 拖动用例失败 (滑块落档差一档, 每轮是不同的用例), 单独重跑与整类重跑 (9 / 9) 均通过. 该测试只用 `MultiColumnBar` 与假宿主, 本主题的改动没有涉及, 判为拖动时序偶发.

### P5.1 栏容器

验收: 现有的文件管理器设备测试与设备脚本全部通过 (平铺 = 一栏, 行为与改动前一致). 结果与基线逐项对照:

| 项 | 结果 |
| --- | --- |
| 包 `ui.explorer` | 53 例, 3 例失败, 与基线相同 |
| 包 `ui.widget` | 手机 23 / 23, 窄屏 23 / 23, 平板 22 / 23 (偶发, 见上) |
| `ui.main.scripts` | 3 例均因缺插件或样本 assume 跳过; `HomeWelcomeFramesDeviceTest` 1 / 1 |
| `tools/explorer/device_columns_check.py` (手机) | 14 / 21, 与基线逐项相同 (同 7 项失败, 脚本按旧布局核对, 已过时) |
| `device_wide_layout_check.py` (平板) | 16 / 16 |
| `device_panel_check.py` (平板) | 35 / 35 |
| `device_explorer_check.py` | 7 / 7 |
| `device_menu_check.py` | 25 / 25 |
| `device_fresh_install_check.py` | 9 / 9 |
| `device_path_menu_check.py` | 基线与 P5.1 都在第 2 步失败并中止 (脚本过时: 记录文件夹默认已关, 读取的字符串已从 `app/src/main/res` 搬到 `app/src/app/res`) |
| `device_plugin_group_check.py`, `device_plugin_menu_check.py` | 需要先装插件, 未运行 |

### P5.2 分栏与分栏 + 平铺 (`ExplorerPanesDeviceTest`)

点按, 长按与返回键都是注入的真实事件 (`UiAutomation`), 双指缩放同 P3.2.

| 验收项 | 用例 |
| --- | --- |
| 两栏进入不同目录后互不影响, Fab 新建文件落在活动栏的目录, 返回键只后退活动栏, 重建后各栏目录保留 | `twoPanesKeepTheirOwnDirectoriesAndTheActivePaneTakesTheFabAndTheBackKey` (另核对并排的各栏宽度之和等于容器宽度, 分隔线不占宽度 (T33), 各栏独立滚动) |
| 一栏在压缩包或特权目录时另一栏照常 | `aPaneThatCannotOpenItsDirectoryLeavesTheOtherWorking` (活动栏无法列出目录时隐藏 Fab, 另一栏仍可导航, 成为活动栏后 Fab 回来) |
| 多选工具栏整页宽, 导航栏颜色正确恢复 | `oneSelectionAtATimeWithAToolbarAcrossThePage` (另一栏的列表底部留出工具栏高度; 在另一栏长按时多选移过去, 导航栏颜色全程不变; 返回键结束多选后恢复; 平铺时工具栏仍在栏底, T31) |
| 双指缩放按 T8 | `aPinchChangesThePanesWhenSplitAndTheColumnsPerPaneWhenSplitTiled` (分栏: 张开减一栏, 捏合加回, 只改当前方向; 分栏 + 平铺: 改每栏列数) |
| 栏数变化时的增删规则 | `panesRemovedByTheSettingsAreForgottenAndAddedOnesOpenTheActiveDirectory` (设置移除的栏连同状态丢弃, T30; 页面显示期间增加的栏打开活动栏的目录, T29) |
| RTL | `thePanesFollowTheLayoutDirection` (两个方向都镜像栏序) |

### P5.4 第 2 栏起的启动目录 (`ExplorerPanesDeviceTest`)

| 验收项 | 用例 |
| --- | --- |
| 三种取值冷启动后第 2 栏起各栏的目录 (三栏) | `afterAColdStartPanesTwoAndUpOpenTheDirectoryTheSettingNames`: 默认 "工作目录" 时三栏都是工作目录; "自定义目录" 时第 2, 3 栏各自的目录; 在第 2 栏真实点按进入子目录后, "上次的目录" 冷启动时第 2 栏回到该子目录, 第 3 栏回到它上次的目录, 第 1 栏仍是工作目录 |
| 只填第 2 栏时第 3 栏回落, 目录被删除后回落 | `aPaneWithoutAUsableDirectoryOpensTheWorkingDirectory`: 只设定第 2 栏时第 3 栏打开工作目录; 自定义目录被删除后该栏打开工作目录, 另一栏不受影响; 上次的目录被删除后同样回落 |
| 跨 Activity 重建不受设置影响 | `aRecreatedPageKeepsItsPanesWhateverTheSetting`: 改变自定义目录或改选 "工作目录" 后重建页面, 各栏仍在原来的目录 (T37) |
| 设置对话框 | `theStartDirectoryDialogShowsThePaneRowsForCustomAndStoresOnOkOnly`: 显示已存的选项; 只有选 "自定义目录" 时显示各栏的行, 从第 2 栏起每栏一行且不少于已存的目录数 (T35), 未设定的行显示 "未设置 (工作目录)" 且没有清除按钮; "取消" 不写入任何设置, "确定" 才写入 (T38) |
| 新键登记与导入导出 | 见上面的单元测试 (`ExplorerSettingsTransferTest` 等) 与 inventory 检查 |
| 11 种语言 | 字符串写全 11 个目录; ko / ru / ar 的栏号用数字, 与各栏的行标签 ("분할 창 2", "Панель 2", "الجزء 2") 一致 |

覆盖说明: 设备测试里的 "冷启动" 是没有保存状态的新 Activity 启动. 结束进程后重新打开与按返回键退出后重新打开都是这条路径 (T37), 测试没有在设备上真的结束进程.

### 改动前就有的失败 (基线 `fa8256ccf` 上同样失败)

- `ExplorerAccessibilityInstrumentationTest.compactExplorerRowsRetainActionLabels`: 测试期望 52dp, 布局自 `59d6dad3b` 起为 36dp.
- `ExplorerSubmenuHeaderDeviceTest` 2 例 (`y must be >= 0`): 基线上两次运行分别 2 / 2 与 1 / 2 失败, 第一种主题组合通过, 换主题色后失败.

### 覆盖限制

- 真实压缩包 (3-Stack 插件) 与 Shizuku 目录在 AVD 上无法运行; "受限的栏" 由加载 `/data` 失败覆盖, 与压缩包, 特权目录走同一个 `isDirectoryOperationsBlocked` 判断.
- 设备脚本 `device_columns_check.py` 与 `device_path_menu_check.py` 已过时 (见 P5.1 表), 结果只用于与基线对照.

### 调试中查明的几点 (测试写法, 不是产品问题)

- 缩放后要等浮动条淡出完 (90 ms) 再进行下一次缩放, 否则手指会落在正在淡出的浮动条上 (同 P3).
- 缩放时手指离列表底部 80dp; 120dp 在窄屏上两指间距不够.
- 窄屏上长按靠上的行: 横跨整页的多选工具栏会盖住靠下的行.
- 样本文件名用 `Locale.ROOT` 格式化: 阿拉伯语下 `String.format` 会产生阿拉伯-印度数字.
- 单选按钮自身没有点击监听器, `performClick()` 返回假; 测试改为核对点击后的界面变化.

## P5.3 changelog

v6.8.1 "新功能" 中紧跟双指缩放一条, 10 种语言同时写入. 内容: 两种分栏模式, 各栏独立的目录 / 路径栏 / 路径菜单 / 滚动 / 前进后退, 受限的栏不影响其他栏, 活动栏与其标记, 竖屏横屏分别设置栏数与每栏至少 180dp 的例子, 页面变窄时收起的栏变宽后恢复, 每栏列数, 一次只有一栏多选与整页宽的工具栏, 双指缩放, "第 2 栏起的启动目录" 设置与回落规则, 重建时保留, 显示设置对所有栏生效, 文件选择对话框与悬浮窗脚本列表不分栏, 入口. 运行 `check_translations.py --record-sync` 记录基线, `generate_markdown.py` 重新生成 `README.md`, `.readme/README-*.md` 与 `app/src/main/assets-app/doc/CHANGELOG*.md`.
