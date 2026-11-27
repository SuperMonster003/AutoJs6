# P6 证据: 栏之间的复制与移动 (2026-11-27, mc-explorer-cross)

条目: ROADMAP P6.1 - P6.3 (D4, T12, T13, 附录 A Q3 已决 (a), 派生 T50 - T57). 提交: P6.1 `ca477e18e`, P6.2 `337027cfd` (合并时误删的一条插件中心字符串由 `bd76a9186` 原样补回), T54 补全 `90f6a1bb0`, P6.3 见 ROADMAP (本文件随 P6.3 入库). 顺带修复 (各自单独提交): `87ff25846`, `5e1208c35`, `2d67c13e7`, `51ddb2421`, `f53e7b143`.

## 构建

- 隔离克隆 (起点 `6c794207c`, 之后依次加上 P6.1, P6.2 与顺带修复的文件), 经构建闸门在工作机上运行 `:app:testAppDebugUnitTest --tests ...` 与 `:app:assembleAppDebug` / `:app:assembleAppDebugAndroidTest` (分别排队). 每笔提交前回到共享工作区, 按当时的 HEAD 三方合并重做, 只暂存自己的文件与 hunk: P6.1 在 `e093a9be5` 之上, P6.2 在 `bba46399e` 之上, `bd76a9186` 在 `bfba25375` 之上, 之后各笔同样按当时的 HEAD 重做 (其间穿插着 inrt-slim 与 feedback-680 的提交).
- P6.2 的合并基准取错 (用了克隆的起点而不是克隆里文件实际对应的版本), 把 feedback-680 P31.7 在此期间新加的 `text_plugin_update_all_abi_fallback_summary` (11 种语言) 当成本条目删除的内容一并删掉; 发现后由 `bd76a9186` 原样补回, 合并脚本改为从克隆读取基准. 只有 `337027cfd` 这一笔受影响, 其余提交前都核对过 "共享工作区的 HEAD 与本条目之外的文件逐个相同".
- debug 宿主 versionName 6.8.1, 设备测试用 x86_64 分包.

## 单元测试

按类运行 (`--tests`), 全部通过:

| 阶段 | 例数 | 类 (例数) |
| --- | --- | --- |
| P6.1 | 13 / 13 | `ExplorerCrossPaneTest` 13 |
| P6.2 | 51 / 51 | `ExplorerCrossPaneTest` 13, `ExplorerMenuLayoutTest` 9, `ExplorerMenuTreeEditorTest` 7, `ExplorerSelectionActionLayoutTest` 6, `ExplorerSelectionControllerTest` 3, `ExplorerHostEngineActionPolicyTest` 13 |
| P6.3 前的全量回归 | 498 / 498 | 77 个类: `ui.explorer.*`, `model.explorer.*`, `core.plugin.explorer.*`, `*MultiColumn*`, `*SettingsRegistryGuardTest`, `*ExplorerKeysTest` |
| T54 补全 | 240 / 240 | 包 `ui.explorer.*` 的 37 个类 (其中 `ExplorerCrossPaneTest` 14, `ExplorerActionFailureTextTest` 13) |

新增的用例:

| 类 | 用例 | 覆盖 |
| --- | --- | --- |
| `ExplorerCrossPaneTest` | 14 | 目标栏受限的各个原因 (仍在打开, 无法打开, 浏览压缩包, 示例目录, 普通访问下不可写入), 多个原因同时成立时取前者, 每个原因都有文字 (T50, T52); 以 Shizuku / Root 访问的栏不按可写性判断 (T53); 一栏没有跨栏动作, 两栏直达另一栏或说明原因, 三栏及以上由用户选择且受限的栏带原因列出 (D4, T50); 两侧都是普通访问时走普通路线, 任一侧特权时走特权路线并按目标栏的方式执行 (T53); 文件夹不能进入自身或子目录, 判断解析链接与 `..`, 不误判同名前缀与普通文件 (T51); 毫秒与特权引擎的整秒修改时间按秒比较 (T53); 解压的每种结束 (完成, 失败, 取消, 在询问中取消) 都发目录变化事件 (T54, 核对源码结构, 见 "覆盖限制") |
| `ExplorerMenuLayoutTest` | +1 | `theCrossPaneItemsFollowTheirCounterpartsInALayoutSavedBeforeThem`: P6.2 之前保存的自定义菜单布局, 新项放在对应项之后, 对应项在自建分组里时放在分组之后 (T57) |

## 检查

| 检查 | 结果 |
| --- | --- |
| `py -3.12 .python/check_translations.py` | `CHANGELOG_TRANSLATIONS_OK languages=10` (`--record-sync` 记录基线后) |
| `py -3.12 .python/generate_markdown.py --check` | `MARKDOWN_OK languages=10 artifacts=22 mode=check` |
| `py -3.12 -I tools/plugin-center/ascii_punctuation_check.py --since e093a9be5 <路径>` | PASS: P6 的 83 个文件中自 `e093a9be5` 以来新增的 2640 行, 0 行含非 ASCII 标点 |
| `py -3.12 -I tools/size/inrt_move_list.py --gate` | 每笔提交前 0 / 0 / 0 |
| `py -3.12 -I tools/size/inrt_res_owner.py --gate` | 每笔提交前 0 / 0 |
| `py -3.12 -I tools/size/inrt_string_owner.py --check` | 每笔提交前 0 / 0 |
| `py -3.12 -I tools/settings/inventory.py --check` (输出指到临时目录) | classification problems 0, default conflicts 0, settings without default source 0 (本主题没有新增设置键) |

## 设备测试

设备: 模拟器 AVD_API_33 (只读, 在构建工作机上运行, emulator-5788), 用 `wm size` / `wm density` 模拟屏幕 (同 P1 - P5); 测试脚本 `tools/explorer/device_cross_pane_check.py` 授予所有文件访问权限并设置尺寸, 测完还原两者并删除样本目录.

| 尺寸 | wm | dp | 竖屏最多栏数 |
| --- | --- | --- | --- |
| 手机 (等效 XQ-AT72) | 1096 x 2560 @ 420 | 418 x 975 | 2 |
| 平板 (等效小米平板 968e9f18) | 1800 x 2880 @ 340 | 847 x 1355 | 4 |
| 窄屏 (等效 G8441) | 720 x 1280 @ 320 | 360 x 640 | 2 |

| 测试类 | 条目 | 手机 | 平板 | 窄屏 |
| --- | --- | --- | --- | --- |
| `ExplorerCrossPaneTransferDeviceTest` | P6.1 | 6 / 6 | 6 / 6 | 6 / 6 |
| `ExplorerCrossPaneActionsDeviceTest` | P6.2 | 4 / 4 (三栏用例按设计跳过) | 5 / 5 | 4 / 4 (三栏用例按设计跳过) |
| `ExplorerPanesDeviceTest` | P5 回归 | 10 / 10 | 10 / 10 | - |
| `ColumnsDialogDeviceTest` | P4 / P5 回归 | 10 / 10 | 10 / 10 | - |
| `MultiColumnBarDeviceTest`, `MultiColumnPinchDeviceTest` | P3 回归 | 9 / 9, 4 / 4 | - | - |

手机与平板两列是 P6.3 前最终 APK 的结果 (T54 补全之前构建, 与最终代码只差 `ExplorerArchiveCoordinator` 里发事件的位置, 这些用例都走不到解压结束); 窄屏一列与下面的设备脚本用含 T54 补全的 APK. 点按, 长按与返回键都是注入的真实事件 (`UiAutomation`).

### P6.1 不弹选择框的入口 (`ExplorerCrossPaneTransferDeviceTest`)

| 验收项 | 用例 |
| --- | --- |
| 普通目录 | `filesAndFoldersGoToTheDirectoryOfTheOtherPaneAndBothListsFollow`: 文件与文件夹 (含子目录的内容) 复制与移动到另一栏的目录, 核对两侧列表与文件内容, 移动后来源消失 |
| 同目录: 复制自动编号, 移动中止 | `inTheSameDirectoryACopyIsNumberedAndAMoveIsAborted` |
| 目标已存在: 确认覆盖并留版本快照 | `anExistingTargetIsOverwrittenAfterAConfirmationKeepingAVersionAndOneRow`: 确认对话框后覆盖, 版本历史里有旧内容的快照, 目标栏只有一行 (T55) |
| 中止 | `anAbortedTransferLeavesNoPartialFileAndKeepsTheSource`: 中止后目标没有残留的部分文件, 来源保留 |
| 目标栏受限 | `aRestrictedTargetPaneExplainsWhyAndTakesNothing`: 目标栏打开 `/data` 失败时说明原因, 不接收任何文件 (T50) |
| 文件夹不进入自身 | `aFolderNeverGoesIntoItself`: 目标栏在来源文件夹之内时提示并且什么也不做 (T51) |

### P6.2 入口 (`ExplorerCrossPaneActionsDeviceTest`)

| 验收项 | 用例 |
| --- | --- |
| 两栏: 多选工具栏复制与移动, 核对两侧列表与文件内容 | `theToolbarLeadsWithTheCrossPaneActionsAndBothListsFollow`: 按钮为 "复制到另一栏", "移动到另一栏", "删除", "复制到" / "移动到" 在 "更多" 的最前面 (T12); 复制后两侧都有, 移动后只在目标侧, 内容一致 |
| 文件与目录菜单 | `theMenusOfFilesAndFoldersHaveEachItemRightAfterItsCounterpart`: 新项紧跟对应项 (T56), 文件与文件夹各做一次传输 |
| 只有一栏时保持原样 | `aSinglePaneOffersNeitherTheButtonsNorTheMenuItems` |
| 目标受限 | `aRestrictedTargetDimsTheButtonsATapSaysWhyAndTheyLightUpAgain`: 按钮变暗, 点按说明原因, 另一栏换到可写目录后恢复 (T50) |
| 三栏: 选择目标栏后复制与移动 | `threePanesLetTheUserPickTheTarget` (平板尺寸): 列出其他各栏的目录, 选定后传输, 两侧列表与文件内容一致 |
| 自定义菜单项名单 | 单测 `ExplorerMenuLayoutTest` (见上); 设备脚本 `device_menu_check.py` (见下) |
| 11 种语言 | 字符串写全 11 个 values 目录: P6.1 新增 9 条 (`app/src/app/res`), 其中两条动作标题在 P6.2 随菜单移到 `app/src/main/res` |

### 文件管理器现有测试与设备脚本的回归

| 项 | 结果 |
| --- | --- |
| 包 `ui.explorer` 的 19 个类 (手机尺寸) | 74 例: 61 通过, 13 例按设计跳过 (需要 Shizuku, Root, 3-Stack, APK Inspector, 或三栏), 0 失败 |
| 另外 5 个类 (手机尺寸) | `ColumnsDialogDeviceTest` 10 / 10, `MultiColumnBarDeviceTest` 9 / 9, `MultiColumnPinchDeviceTest` 4 / 4, `HostFilesSmokeDeviceTest` 1 / 1, `EditorFileServiceDeviceTest` 12 / 12 |
| `tools/explorer/device_path_menu_check.py` (默认尺寸) | 15 / 15 (脚本已跟上路径菜单的二级页面, `51ddb2421`; P6.3 前的最终 APK) |
| `tools/explorer/device_columns_check.py` (默认尺寸 1080 x 2400 @ 420) | 24 / 24 (最终 APK, 含 `f53e7b143` 的两处脚本修复, 见下) |
| `tools/explorer/device_menu_check.py` | 25 / 25 (最终 APK) |
| `tools/explorer/device_explorer_check.py` | 7 / 7 (最终 APK) |

### 顺带修复: P5 证据中 "改动前就有的失败" 与过时的脚本现在都通过

| 项 | 原因 | 提交 | 现在 |
| --- | --- | --- | --- |
| `ExplorerAccessibilityInstrumentationTest.compactExplorerRowsRetainActionLabels` | 测试期望 52dp 的更多按钮, 布局自 `59d6dad3b` 起为 36dp | `87ff25846` | 2 / 2 |
| `ExplorerSubmenuHeaderDeviceTest` 2 例 (`y must be >= 0`) | 子菜单的进入动画结束前绘制标题, 标题可能在窗口之上; 弹窗退出动画期间按下的返回键传到页面并结束了它, 下一例找不到探针页面 | `5e1208c35` | 2 / 2 |
| `device_columns_check.py` (P5 时 14 / 21) | P6 时在 P6.2 的 APK 上为 23 / 24: 手机横屏时文件夹行占满列表, "窄行" 一步找不到脚本行; 脚本改为滚动到脚本行再滚回 | `2d67c13e7` | 24 / 24 (P6.2 的 APK) |
| `device_columns_check.py` (最终回归) | 最终 APK 上第一次为 23 / 25: 横屏 "自动" 一步滚到脚本行后, 被列表上下边缘截断的行也算进了每行格数 (dump 里缺少列表外的部分); 起始存储的栏数是此前一次中断的平板尺寸运行留下的 9 / 15, 手机尺寸的对话框没有可选的按钮, 结尾还原失败. 脚本改为只取完全在列表内的行, 超出当前尺寸范围的存储值直接写回偏好文件 (先停止应用, 只限 debug 构建) | `f53e7b143` | 24 / 24 (最终 APK) |
| `device_path_menu_check.py` (P5 时在第 2 步中止) | 脚本按 explorer P3 的面板核对: 收藏与最近访问现在是二级页面, "记录文件夹" 默认关闭, 字符串搬到了 `app/src/app/res` | `51ddb2421` | 15 / 15 |

### 覆盖限制

- 特权访问路径 (Shizuku / Root): 模拟器上跑不了, 规则与路线由单测覆盖 (受限判断, 路线选择, 修改时间按秒比较, 自身 / 子目录与同一目录的本地化提示), 没有在真机上验证. 设备测试里以特权方式访问的用例 (`PrivilegedBackupUiDeviceTest`, `PrivilegedExplorerOperationsUiTest`) 同样按设计跳过.
- 真实压缩包 (3-Stack 插件): AVD 上没有安装, 所以 "解压完成, 失败, 取消后发目录变化事件" (T54) 只由单测核对源码结构 (事件在解压界面的统一结束处发出, 完成, 失败, 取消与拒绝询问都经过那里), 没有设备测试. "目标栏正在浏览压缩包" 这一受限原因同样只由单测覆盖; 设备上的受限用例用加载 `/data` 失败, 与压缩包走同一个受限判断.
- RTL: 跨栏的两个设备测试没有在阿拉伯语下运行; 栏序镜像由 P5 的 `thePanesFollowTheLayoutDirection` 覆盖, 跨栏动作不依赖栏的左右位置 (两栏时目标就是 "另一栏", 三栏时按栏号列出).

### 调试中查明的几点

- 页面的 snackbar ("操作完成", 按钮变暗的原因) 会短暂盖住各栏底部的多选工具栏, 原 "复制到" 按钮同样如此, 属原有行为; 测试改为等它消失后再点按. 是否让 snackbar 让开工具栏, 可在 P8 的界面细节中考虑.
- 列表最后一行的更多按钮在浮动按钮之下, 浮动按钮只在列表向末尾滚动时隐藏; 设备脚本先把列表往回再往前滚一点.
- 手势导航下从屏幕边缘约 24dp 以内开始的横滑是返回手势, 会关掉面板而不是移除行; 脚本的横滑离两边各留 12% 的列表宽度.
- 工作机繁忙时, 宿主首次启动偶尔无响应 (ANR) 或一次 dump 用去 1 - 3 秒; 属环境负载, 重跑通过, 不是本主题的回归. 最终回归的第一次运行 (2026-11-27 12:4x - 13:0x) 正赶上工作机上两条 12 GB 堆的宿主构建, 模拟器里宿主冷启动 17 - 25 秒并连续 ANR (Input dispatching timed out), `device_menu_check.py` 的拖动一步与 `device_explorer_check.py` 的 "刷新" 与 "冷启动" 两步因此失败; 13:20 工作机空闲后三个脚本在同一 APK 上全部通过 (上表), 代码没有改动.

## P6.3 changelog

v6.8.1 "新功能" 中紧跟 P5.3 的 "文件页分栏" 一条新增 "分栏时在栏之间直接复制与移动": 文件与目录菜单的 "复制到另一栏" / "移动到另一栏" (紧跟对应项), 多选工具栏以跨栏动作与删除为主要按钮, 不弹选择框而直接用另一栏当前的目录, 完成后两栏刷新, 三栏及以上先选目标栏, 目标栏受限时按钮变暗并说明原因, 同目录复制自动编号而移动不进行, 覆盖前确认并保存版本快照, Shizuku / Root 栏也可作来源或目标, 新菜单项只在分栏时显示, 可在 "自定义菜单项" 中排序与隐藏. "修复" 中紧跟 "文件编码" 对话框一条新增 "复制到" 把目录复制到自身或其子目录时不断嵌套复制的问题 (T51). 10 种语言同时写入 (术语沿用界面字符串与 P5.3 / P4.3 条目), 运行 `check_translations.py --record-sync` 记录基线, `generate_markdown.py` 重新生成 `README.md`, `.readme/README-*.md` 与 `app/src/main/assets-app/doc/CHANGELOG*.md`.
