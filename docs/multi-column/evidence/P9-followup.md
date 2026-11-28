# P9 证据: 收口后的修正 (2026-11-28, mc-followup)

条目: ROADMAP P9.1 - P9.3 (附录 A Q7 (a), Q8). 本批派生 T63 - T67, 没有新的待决事项 (T68 / T69 与 Q9 - Q19 未用). 提交见 ROADMAP P9 各条.

## 1. 构建与环境

- 构建: 隔离克隆 `E:/.cache/mc-followup-host`, 起点为共享工作区当时的 HEAD `bce8cbabf`, 加本批改动; 经构建闸门在工作机上运行 `:app:assembleAppDebug :app:assembleAppDebugAndroidTest` (构建 02, x86_64 包用于模拟器). P9.2 的修复前对照 (构建 03) 只把 `MainActivity.kt` 与 `PluginFragment.kt` 还原到起点, 其余同构建 02, 测试包沿用构建 02 的.
- 模拟器: 工作机上的 AVD_API_33 只读启动 (`avd.sh -avd AVD_API_33 -port 5788 -read-only -no-snapshot`), 宿主数据是新的 (欢迎提示未作答), 设备测试经 `tools/multi-column/device_matrix_check.py` 运行 (失败的类重跑一次), 用 `wm size` / `wm density` 设成附录 B 的三种尺寸: 手机 1096x2560 @ 420 (418 x 975dp), 平板 1800x2880 @ 340 (847 x 1356dp), 窄屏 720x1280 @ 320 (360 x 640dp).
- 真机: 没有使用 (XQ-AT72 保留着构建 09 供维护者手测, 本批没有在任何真机上安装宿主).

## 2. P9.1 snackbar 与多选工具栏 (Q7 (a), T63 - T65)

### 2.1 做法

- 锚点由页面提供 (T63): `ViewUtils.setSnackbarAnchor(owner) { 锚点 }` 登记, `ViewUtils.anchorSnackbar(bar, view)` 在 snackbar 显示前取锚点 (`ViewUtils.showSnack` 的四个重载, `ScriptOperations` 的 "已移入回收站" 撤销条都经它). 文件页的锚点是本栏或其他栏显示中的多选工具栏 (多栏时横跨整页), 插件中心的锚点是选择工具栏. 工具栏显示动画结束, 开始收起, 收起之后各调用一次 `ViewUtils.refreshSnackbarAnchors`.
- 主页级的 snackbar (T64): 新数据的欢迎提示, 权限提醒, 新版本提示 (`UpdateChecker`), `WizardUi.showSnack` (插件安装向导与权限向导的完成提示) 也经 `anchorSnackbar`, 取屏幕上显示中的页面给出的锚点; 有锚点时 `SnackbarUtils.coverNavigationBar` 不再留导航栏内边距.
- 收起 (T65): 工具栏收起动画期间 snackbar 原地不动, 收起后回到底部, 恢复原来的外边距与导航栏内边距.
- 没有多选工具栏时 snackbar 的位置与以前相同 (下面的用例逐一核对).

### 2.2 插件中心是否有同样的遮挡

- 插件中心页面自己的 snackbar 不会在选择期间出现: 批量操作开始时先退出选择 (插件中心路线图 T131 / Q223), 置灰的按钮不可点 (不会弹出原因说明), 对话框里的 snackbar 显示在对话框窗口内.
- 会盖住选择工具栏的是上面的主页级提示 (插件中心独立页与主页 "插件" 标签都会), 已由 T64 一并修复, 用例见 `PluginCenterMultiSelectDeviceTest.theSnackbarsOfTheScreenShowAboveTheSelectionToolbarWhichTakesTaps`.
- 手测清单 (`docs/multi-column/manual-test-checklist.md`) 没有提到这处遮挡 (第 4 项只涉及浮动条), 不需要同步.

## 3. P9.2 主页 "插件" 标签的崩溃 (Q8, T66, T67)

- 现象: `IllegalStateException: Fragment PluginFragment{...} has not been attached yet`, 堆栈 `MainActivity` 的实例化回调 -> `PluginFragment.onPageShow` -> `findPluginCenterFragment` -> `getChildFragmentManager`.
- 触发条件: 主页的 ViewPager 在第一次布局 (第一次 populate) 之前就移到 "插件" 标签, 例如脚本在主页打开后立即切换标签 (`tools/plugin-center/p9_columns_check.py tab`). ViewPager 在实例化当前位置的页面时 (`instantiateItem`) 调用实例化回调, 新建的页面要到 `finishUpdate` 提交事务时才被添加, 回调里的 `onPageShow` 此时访问子 FragmentManager 即崩溃. 主页打开在 "文件" 标签 (默认) 时, "插件" 页面由 `onPageSelected` 显示, 那时它早已添加, 所以平常不会遇到; mc-closing 4 次遇到 1 次, 取决于脚本切换标签时主页是否已完成第一次布局. 宿主自己的代码不会在第一次布局前切换主页标签.
- 引入的提交: `5e7862701` (2026-10-16, "pin fresh installations once"), 它在 `PluginFragment.onPageShow` 里加了 `findPluginCenterFragment()?.onAttentionSessionStarted()`; 实例化回调来自 `08c1241aa` (2023), 此前的 `onPageShow` 不访问宿主. `5e7862701` 在 v6.8.0 之中 (`git tag --contains`), 所以 6.8.0 发布版已有这个崩溃, v6.8.1 changelog 写了一条 "修复".
- 修复 (T66): 本页尚未 attach 时 `findPluginCenterFragment` 返回 null, 通知跳过. 不丢东西: 插件中心的 "临时置顶" 会话初值就是开始状态, 本页 attach 之后 `onViewCreated` 照常创建插件中心.
- 同类调用排查: 文件, 文档, 任务三个标签页的 `onPageShow` 都不访问宿主或子 FragmentManager. 排查时另外发现 (T67): 实例化回调显示的页面从未被记为 "上一个页面", 第一次切换标签时收不到 `onPageHide`; 主页打开在 "插件" 标签时 (例如在该标签上切换夜间模式而重建, `uiMode` 不在 `configChanges` 中), 切到其他标签后长按浮动按钮仍打开插件中心. 这也是 6.8.0 已有的问题, 一并修复并写了 changelog.

## 4. 设备测试

各尺寸运行的类 (下称 "本批 16 类"): 本批新增或改动的 `ExplorerSnackbarAnchorDeviceTest` (新, 6 例), `MainActivityTabPagesDeviceTest` (新, 3 例), `PluginCenterMultiSelectDeviceTest` (新增 1 例, 共 11 例); 浮动条与 Fab 的避让 `MultiColumnBarDeviceTest`, `MultiColumnPinchDeviceTest`, `HomeWelcomeFramesDeviceTest` (欢迎提示与浮动按钮); 分栏 `ExplorerCrossPaneActionsDeviceTest`, `ExplorerCrossPaneTransferDeviceTest`, `ExplorerPanesDeviceTest`, `PluginCenterPanesDeviceTest`; 插件中心 "临时置顶" 与标签切换相关的 `PluginCenterCategoryDeviceTest`, `PluginCenterColumnsDeviceTest`, `PluginCenterRowPolishDeviceTest`, `PluginCenterUpdateEntriesDeviceTest`; 冒烟 `HostCenterSmokeDeviceTest`, `HostFilesSmokeDeviceTest`. 跳过的用例都是用例自己的前提 (例如只在传入截图目录时运行, 三栏用例在两栏宽度下跳过), 与 P8 证据相同.

手机与平板用构建 02 (起点 `bce8cbabf`), 窄屏与阿拉伯语用构建 05 (快进到 `cbbf81534` 之后重新构建, 其间只多出 changelog 与文档, 以及测试类说明与一个用例的改名).

"Runs" 为 2 的类第一次有用例失败, 由 `device_matrix_check.py` 原样重跑一次后通过, 都是 `MultiColumnBarDeviceTest` 第一次 8 / 9, 拖动滑杆多走了一档, 每次是不同的用例: 平板 `theSliderLaysTheListOutAtEachStepAndStoresTheOrientationOnRelease` (`landscape: laid out at 2 expected:<(COLUMNS, 2)> but was:<(COLUMNS, 3)>`), 窄屏 `arabicMirrorsTheBar` (`expected:<(COLUMNS, 3)> but was:<(COLUMNS, 4)>`); 与 `P5-panes.md` 记录的拖动时序偶发相同 (该测试只用 `MultiColumnBar` 与假宿主), 本批没有改动滑杆; 第二次都是 9 / 9.

### 4.1 手机 1096x2560 @ 420, 本批新增与改动的 3 类 (构建 02)

| Class | Result | Passed | Skipped | Failed | Runs |
|---|---|---|---|---|---|
| ExplorerSnackbarAnchorDeviceTest | PASS | 6 | 0 | 0 | 1 |
| MainActivityTabPagesDeviceTest | PASS | 3 | 0 | 0 | 1 |
| PluginCenterMultiSelectDeviceTest | PASS | 11 | 0 | 0 | 1 |
| total | PASS | 20 | 0 | 0 | |

### 4.2 手机, 回归 13 类 (构建 02)

| Class | Result | Passed | Skipped | Failed | Runs |
|---|---|---|---|---|---|
| MultiColumnBarDeviceTest | PASS | 9 | 0 | 0 | 1 |
| MultiColumnPinchDeviceTest | PASS | 4 | 0 | 0 | 1 |
| ExplorerCrossPaneActionsDeviceTest | PASS | 5 | 1 | 0 | 1 |
| ExplorerCrossPaneTransferDeviceTest | PASS | 6 | 0 | 0 | 1 |
| ExplorerPanesDeviceTest | PASS | 11 | 0 | 0 | 1 |
| PluginCenterPanesDeviceTest | PASS | 10 | 0 | 0 | 1 |
| PluginCenterCategoryDeviceTest | PASS | 8 | 1 | 0 | 1 |
| PluginCenterColumnsDeviceTest | PASS | 7 | 0 | 0 | 1 |
| PluginCenterRowPolishDeviceTest | PASS | 7 | 1 | 0 | 1 |
| PluginCenterUpdateEntriesDeviceTest | PASS | 4 | 1 | 0 | 1 |
| HomeWelcomeFramesDeviceTest | PASS | 1 | 0 | 0 | 1 |
| HostCenterSmokeDeviceTest | PASS | 1 | 0 | 0 | 1 |
| HostFilesSmokeDeviceTest | PASS | 1 | 0 | 0 | 1 |
| total | PASS | 74 | 4 | 0 | |

### 4.3 平板 1800x2880 @ 340, 本批 16 类 (构建 02)

| Class | Result | Passed | Skipped | Failed | Runs |
|---|---|---|---|---|---|
| ExplorerSnackbarAnchorDeviceTest | PASS | 6 | 0 | 0 | 1 |
| MainActivityTabPagesDeviceTest | PASS | 3 | 0 | 0 | 1 |
| PluginCenterMultiSelectDeviceTest | PASS | 11 | 0 | 0 | 1 |
| MultiColumnBarDeviceTest | PASS | 9 | 0 | 0 | 2 |
| MultiColumnPinchDeviceTest | PASS | 4 | 0 | 0 | 1 |
| ExplorerCrossPaneActionsDeviceTest | PASS | 6 | 0 | 0 | 1 |
| ExplorerCrossPaneTransferDeviceTest | PASS | 6 | 0 | 0 | 1 |
| ExplorerPanesDeviceTest | PASS | 11 | 0 | 0 | 1 |
| PluginCenterPanesDeviceTest | PASS | 10 | 0 | 0 | 1 |
| PluginCenterCategoryDeviceTest | PASS | 8 | 1 | 0 | 1 |
| PluginCenterColumnsDeviceTest | PASS | 7 | 0 | 0 | 1 |
| PluginCenterRowPolishDeviceTest | PASS | 7 | 1 | 0 | 1 |
| PluginCenterUpdateEntriesDeviceTest | PASS | 4 | 1 | 0 | 1 |
| HomeWelcomeFramesDeviceTest | PASS | 1 | 0 | 0 | 1 |
| HostCenterSmokeDeviceTest | PASS | 1 | 0 | 0 | 1 |
| HostFilesSmokeDeviceTest | PASS | 1 | 0 | 0 | 1 |
| total | PASS | 95 | 3 | 0 | |

### 4.4 窄屏 720x1280 @ 320, 本批 16 类 (构建 05)

| Class | Result | Passed | Skipped | Failed | Runs |
|---|---|---|---|---|---|
| ExplorerSnackbarAnchorDeviceTest | PASS | 6 | 0 | 0 | 1 |
| MainActivityTabPagesDeviceTest | PASS | 3 | 0 | 0 | 1 |
| PluginCenterMultiSelectDeviceTest | PASS | 11 | 0 | 0 | 1 |
| MultiColumnBarDeviceTest | PASS | 9 | 0 | 0 | 2 |
| MultiColumnPinchDeviceTest | PASS | 4 | 0 | 0 | 1 |
| ExplorerCrossPaneActionsDeviceTest | PASS | 5 | 1 | 0 | 1 |
| ExplorerCrossPaneTransferDeviceTest | PASS | 6 | 0 | 0 | 1 |
| ExplorerPanesDeviceTest | PASS | 11 | 0 | 0 | 1 |
| PluginCenterPanesDeviceTest | PASS | 10 | 0 | 0 | 1 |
| PluginCenterCategoryDeviceTest | PASS | 8 | 1 | 0 | 1 |
| PluginCenterColumnsDeviceTest | PASS | 7 | 0 | 0 | 1 |
| PluginCenterRowPolishDeviceTest | PASS | 7 | 1 | 0 | 1 |
| PluginCenterUpdateEntriesDeviceTest | PASS | 4 | 1 | 0 | 1 |
| HomeWelcomeFramesDeviceTest | PASS | 1 | 0 | 0 | 1 |
| HostCenterSmokeDeviceTest | PASS | 1 | 0 | 0 | 1 |
| HostFilesSmokeDeviceTest | PASS | 1 | 0 | 0 | 1 |
| total | PASS | 94 | 4 | 0 | |

### 4.5 手机, 应用语言阿拉伯语 (-e expectRtl true), 分栏组与插件中心多选 (构建 05)

| Class | Result | Passed | Skipped | Failed | Runs |
|---|---|---|---|---|---|
| ExplorerPanesDeviceTest | PASS | 11 | 0 | 0 | 1 |
| ExplorerCrossPaneActionsDeviceTest | PASS | 5 | 1 | 0 | 1 |
| ExplorerCrossPaneTransferDeviceTest | PASS | 6 | 0 | 0 | 1 |
| ExplorerSnackbarAnchorDeviceTest | PASS | 6 | 0 | 0 | 1 |
| PluginCenterPanesDeviceTest | PASS | 10 | 0 | 0 | 1 |
| MultiColumnBarDeviceTest | PASS | 9 | 0 | 0 | 1 |
| PluginCenterMultiSelectDeviceTest | PASS | 11 | 0 | 0 | 1 |
| total | PASS | 58 | 1 | 0 | |

### 4.6 P9.2 修复前的对照 (构建 03, 手机尺寸, 测试包同构建 02)

| 用例 | 修复前 (构建 03) | 修复后 (构建 02 / 05) |
|---|---|---|
| `theHomePageOpensOnThePluginsTabBeforeItsFirstLayout` | 宿主崩溃: `IllegalStateException: Fragment PluginFragment{...} has not been attached yet` (与附录 A Q8 相同), 仪器测试随之中止; 单独运行 3 次 (`--retry 0`), 3 次都崩溃 | PASS (三种尺寸) |
| `theFirstChangeOfTabsHidesThePageTheHomePageOpenedOn` | FAIL: `Only PluginFragment is shown: ExplorerFragment=true, ..., PluginFragment=true` (主页打开时所在的文件页没有收到 `onPageHide`) | PASS (三种尺寸) |
| `afterARecreationOnThePluginsTabTheFirstChangeOfTabsHidesIt` | FAIL: 同上 (重建之前的第一次切换就已失败) | PASS (三种尺寸) |

## 5. P9.3 两个设备脚本

### 5.1 改动

- `tools/explorer/device_columns_check.py`: setup 在启动宿主之后读宿主的偏好 (run-as); 新数据的欢迎提示还没有作答时, 等它出现 (最多 60 秒, 它要等伴生包扫描结束) 并点它的 "关闭" (与人的操作相同, 记为已作答), 输出 `setup: welcome prompt` 一项 (已作答过 / 已关闭 / 60 秒内没有出现, 以及之后是否还在). 起因见 P8 证据第 5 节第 1 条: 只读 AVD 的宿主数据是新的, 横屏时欢迎提示盖住列表底部, 文件行被挤出可见部分.
- `tools/plugin-center/p9_columns_check.py grid`: 先等列表加载完再读网格: 页面的加载 (含插件索引, 读插件中心 Fragment 的 `latestIndexLoaded`) 已结束, 不在下拉刷新, 有行, 各行连续 1 秒不变, 最多等 30 秒; 输出 `list loaded: <是否> after <秒数> s (index loaded: <状态>)`, 30 秒内没有加载完时 FAIL 并写明. 起因见 P8 证据第 5 节第 5 条: 平板上紧接 open 运行时列表还没有子视图 (在线索引仍在加载).
- `tools/plugin-center/p9_columns_check.py tab`: 在 `start_host` 之后等主页成为前台活动 (最多 30 秒) 再发脚本, 等不到时以此为由失败. 起因见下面 5.2 (重跑时发现).
- `tools/multi-column/device_matrix_check.py`: 文件页组与分栏组加入 `ExplorerSnackbarAnchorDeviceTest`, 其他组加入 `MainActivityTabPagesDeviceTest`, 夹具目录加入 `mc-snack-test`.

### 5.2 重跑 (构建 05, 只读 AVD_API_33, `pm clear` 之后的新数据)

先清空宿主数据 (`pm clear`, 再授予所有文件访问与通知权限), 依次运行; 平板尺寸用 `p9_columns_check.py size 1800x2880 340`, 结束时 `size reset`.

| 脚本 | 尺寸 | 结果 | 说明 |
|---|---|---|---|
| `tools/explorer/device_columns_check.py` | 默认 1080x2400 @ 420 | 25 / 25 | `setup: welcome prompt (closed)`: 新数据的欢迎提示出现后由脚本点 "关闭", 横屏的文件行与文件选择器各项都通过 (P8 时第一次 20 / 23) |
| `p9_columns_check.py` tab / grid | 默认 | PASS / PASS (2 次) | 清空数据后的第一次 grid 等了 8.5 秒 (插件索引加载), 第二次 1.3 秒; 1 列 7 行 |
| `p9_columns_check.py` open / grid | 默认 | PASS / PASS (2 次) | 等了 4.2 / 7.0 秒 |
| `p9_columns_check.py` open / grid | 平板 1800x2880 @ 340 | PASS / PASS (3 次) | grid 紧接 open 运行, 等了 3.5 / 4.2 / 3.0 秒后读到 2 列 11 行, 每行单元格顶部对齐 (P8 时这里失败) |
| `p9_columns_check.py` tab / grid | 平板 | 修正前 3 次中 2 次 FAIL, 修正后 3 / 3 PASS | 见下文; 修正后 2 列 10 行, grid 等了 1.0 - 2.0 秒 |

平板尺寸的 `tab` 修正前 3 次中失败 2 次 (输出 `home page on the "Plugins" tab: None`, 紧接的 grid 也报 `no plugin list shown`). 宿主没有崩溃 (崩溃日志里只有 4.6 节修复前宿主的 3 次 Q8 崩溃). 日志显示: `start_host` (`tools/feedback-680/p1_device_check.py`) 在 `am start` 之后固定等 4 秒, 平板尺寸下启动画面 (`AdaptiveIconAlias`) 要 4.1 秒才显示; 脚本的 `RunIntentActivity` 在启动画面打开 `MainActivity` 之前约 30 毫秒启动, 随即被 `MainActivity` 盖住, 没有被创建, 直到下一条命令再发 intent 时才运行 (那条命令自己的脚本因此没有运行). 属脚本时序, 不是宿主缺陷; P8 在平板上没有运行 `tab`, 所以当时没有遇到. 修正见 5.1; 共用的 `start_host` 没有改 (其他主题的脚本也用它). `open` (来自 `tools/plugin-center/p8_rows_check.py`) 用的是同一个 `start_host`, 理论上会遇到同样的时序, 本次 5 次都通过, 不属于本卡的两个脚本, 没有改.

## 6. 其他检查

- JVM 单测 (构建 04, 起点 `bce8cbabf` 加本批改动): `:app:testAppDebugUnitTest --tests 'org.autojs.autojs.core.plugin.center.*' --tests 'org.autojs.autojs.ui.explorer.*' --tests 'org.autojs.autojs.ui.widget.*' --tests 'org.autojs.autojs.memory.StaticReferenceGuardTest'` 813 个用例中 811 个通过, 失败的 2 个都在 `StaticReferenceGuardTest` (下面第 7 节, 起点就已失败, 与本批无关); 补上白名单后 (构建 07, 快进到 `cbbf81534` 之后) `StaticReferenceGuardTest` 与 `PluginCenterAttentionTest` 分别 9 / 9 与 12 / 12 通过.
- changelog: `.python/check_translations.py` 为 `CHANGELOG_TRANSLATIONS_OK languages=10`, `.python/generate_markdown.py --check` 为 `MARKDOWN_OK languages=10 artifacts=22 mode=check` (三笔提交各自生成时都核对过).
- ASCII 标点: `tools/plugin-center/ascii_punctuation_check.py` `--since cbbf81534` 对本批新增的 1456 行 (55 个文件: changelog 与生成文件, 源码, 资源, 测试, 白名单, 脚本, 本主题的 ROADMAP 与本证据) 0 处 (宿主没有 `ApplicationTextPunctuationTest`, 按 plugin-center 路线图第 105 行用这个脚本代替).
- inrt 门禁: `tools/size/inrt_gates.py source` 3 / 3 (move list, strings, resources); 设置清单 `tools/settings/inventory.py --check` 0 个问题 (它重新生成的 `docs/settings/inventory.md` / `defaults.md` 只有日期与行号变化, 未提交).

## 7. 发现与处理

- `StaticReferenceGuardTest` 自本主题 P5.2 (`62124e899`, 2026-11-27) 起就失败: `ExplorerSelectionToolbarController.navigationBarOwners` (Activity 到给它的导航栏着色的工具栏控制器集合的 WeakHashMap, T12) 不在 `app/src/test/resources/memory/static-reference-whitelist.txt` 中. P9 跑单测时发现, 单独一笔提交补上一行 (理由 weak, 说明里写明值不引用键: 值是建立在 WeakHashMap 之上的集合, 控制器被弱引用), 被测代码没有改.
- 本批没有新的待决事项; 派生 T63 - T67 都可推翻. 其他主题的积压 (3-Paper `ExplorerPdfSearchableFormTintDeviceTest` 窄屏失败, plugin-center `PluginCenterDeferredPageDeviceTest` 的夹具冲突, inrt-slim 搬入 `values-fr` 的 5 行 U+2019) 不在本批的运行范围内, 没有处理.
