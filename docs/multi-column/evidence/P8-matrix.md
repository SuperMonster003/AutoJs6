# P8 证据: 设备矩阵回归与验收收口 (2026-11-27 - 28, mc-closing)

条目: ROADMAP P8.1 - P8.3 (附录 B 设备矩阵). 本批派生 T60 - T62, 待决 Q7. 提交见 ROADMAP P8 各条.

## 1. 构建

- 最终构建 (下称 "构建 09"): 隔离克隆, 起点为共享工作区当时的 HEAD `c9a3a53fc` (含 P1 - P7 全部提交与 inrt-slim P6.26 等其他主题的提交), 加上本批的三处修复 (T60, T61, T62), 测试与脚本; 经构建闸门在工作机上运行 `:app:assembleAppDebug :app:assembleAppDebugAndroidTest`. 本批提交里的被测代码与这份构建一致 (测试另有 test10 / test11 的修正, 见下一条; 另加文档). 宿主 6.8.1, versionCode 6642; AVD API 24 用 x86 分包, 其余 AVD 用 x86_64 分包, XQ-AT72 用 arm64-v8a 分包.
- 测试包: 模拟器上手机尺寸的前 36 个类用构建 09 的测试包 (test09), 之后的运行都用 test10 (只多出 `MultiColumnBarDeviceTest` 拖动时的一处修正, 见第 6 节); XQ-AT72 的矩阵用 test09, 浮动条用例用 test10 复跑. 阿拉伯语一轮 (3.4) 用 test11 (再多出 `PluginCenterPanesDeviceTest` 与 `MultiColumnBarDeviceTest` 在从右到左时的测试修正, 见第 6 节), 并用 test11 在三种尺寸下复跑这两个类 (从左到右), 各 19 / 19.
- 单元测试: `:app:testAppDebugUnitTest --tests 'org.autojs.autojs.ui.explorer.*'` 37 个类 241 / 241 通过 (含 T62 新增的 `ExplorerNavigationLayoutTest` 用例).
- 提交前的复核 (2026-11-28): 共享工作区的 HEAD 又前进了 15 笔 (inrt-slim P6.20 等, 到 `6681649f9`; 其中 46 个搬迁都在 `core/debug/` 下, 与本批的文件不重叠). 本批改动快进到 `6681649f9` 之上后: 经构建闸门在工作机上重新编译 `:app:assembleAppDebug :app:assembleAppDebugAndroidTest` 成功 (第一次把编译与单测两条构建同时排在同一个镜像上, 工作机上的 Kotlin 守护进程连不上, 回退为进程内编译后 Gradle 堆不足, 由本会话结束; 改为一次一条, `-Pkotlin.compiler.execution.strategy=in-process` 与 12 GB 堆, 编译 8 分钟), 单元测试 `org.autojs.autojs.ui.explorer.*` 37 个类 241 / 241 通过; 用这份构建在平板尺寸复跑 `device_panel_check.py` 35 / 35 (第 5 节). 提交前 HEAD 又多了 4 笔只改文档的提交 (inrt-slim 与 feedback-680 的 roadmap, 到 `bbcc74f15`), 不涉及本批文件, 没有再构建; 在 `bbcc74f15` 上重跑了 changelog 检查, 设置清单 `--check`, 附录 C 的路径核对与 `inrt_gates.py source`, 都通过; changelog 重新生成与检查无变化, 设置清单重新生成后只有文件头的日期与基线变化 (未提交), 附录 C 的路径核对重做.
- 升级检查的旧版本是 `07465950a` (P1.1 之前的提交) 的 debug 构建, 在另一个隔离克隆里构建, 与最终构建同一签名.
- 此前的构建 05 (起点 `f2f6304a0`, 只有 T60) 上跑过一轮完整的手机与平板矩阵与升级检查 (手机 41 / 41, 平板 38 / 41, 升级 3 x 8 / 8); 平板的 3 个失败是测试设计问题 (第 6 节), 那一轮还发现了 T61 / T62. 下面只列构建 09 的结果.

## 2. 环境

- 工作机上的模拟器: 预置 AVD 只读启动 (`-read-only`, 关闭后丢弃所有改动), 用 `wm size` / `wm density` 设成附录 B 的三种尺寸: 手机 1096x2560 @ 420 (418 x 975dp, 同 XQ-AT72), 平板 1800x2880 @ 340 (847 x 1356dp, 同小米平板), 窄屏 720x1280 @ 320 (360 x 640dp, 同 G8441). G8441 真机未单独运行, 由窄屏尺寸代替.
- 工作机同时开着其他会话的 4 - 5 台模拟器时, SystemUI 曾弹出 "无响应" 对话框抢走窗口焦点, 使构建 05 的第一次手机矩阵从中途起全部失败. 之后各次运行前, 矩阵脚本在只读 AVD 上设 `settings put global hide_error_dialogs 1` (运行结束后还原, 且随 AVD 关闭丢弃), 失败时写明前台窗口. 下面都是设置之后的运行.
- 2026-11-27 21:38 本机 adb 服务中断约 2 分钟 (同时有一台真机接入), 当时进行中的手机矩阵后 5 个类与 API 24 / 30 的升级检查因此失败; adb 恢复后这些都重跑了, 下表手机一栏合并了中断前通过的 36 个类与重跑的 6 个类 (含 `MultiColumnBarDeviceTest`, 中断前已通过, 用 test10 再跑一次).
- 设备矩阵: `tools/multi-column/device_matrix_check.py` (每个类 `am instrument -w -r` 一次, 失败时重跑一次, "运行次数" 为 2 的类第一次失败, 第二次通过). 分组: 文件页 20 个类 (`ui.explorer` 的 19 个类加上本批新增的 `ExplorerArchiveExtractionPaneRefreshDeviceTest`), 插件中心 14 个 (含 `HostCenterSmokeDeviceTest`), 控件 3 个, P7 1 个, 其他 3 个, 共 41 个.

## 3. 设备矩阵 (构建 09)

### 3.1 AVD_API_33 手机 (1096x2560 @ 420, 系统语言英语)

| 类 | 结果 | 通过 | 跳过 | 失败 | 运行次数 |
|---|---|---|---|---|---|
| ApkInspectorIntegrationTest | PASS | 0 | 2 | 0 | 1 |
| ExplorerAccessibilityInstrumentationTest | PASS | 2 | 0 | 0 | 1 |
| ExplorerAddFavoriteDeviceTest | PASS | 5 | 0 | 0 | 1 |
| ExplorerArchiveExtractionPaneRefreshDeviceTest | PASS | 1 | 0 | 0 | 1 |
| ExplorerArchiveFolderFailureDeviceTest | PASS | 1 | 0 | 0 | 1 |
| ExplorerArchiveUserMessageDeviceTest | PASS | 1 | 0 | 0 | 1 |
| ExplorerCrossPaneActionsDeviceTest | PASS | 5 | 1 | 0 | 1 |
| ExplorerCrossPaneTransferDeviceTest | PASS | 6 | 0 | 0 | 1 |
| ExplorerM3uPlaylistInstrumentationTest | PASS | 6 | 0 | 0 | 1 |
| ExplorerPanesDeviceTest | PASS | 11 | 0 | 0 | 1 |
| ExplorerPathMenuInstrumentationTest | PASS | 4 | 0 | 0 | 1 |
| ExplorerPdfPreviewerInstrumentationTest | PASS | 2 | 0 | 0 | 1 |
| ExplorerPdfSearchableFormTintDeviceTest | PASS | 1 | 0 | 0 | 1 |
| ExplorerProjectToolbarInstrumentationTest | PASS | 4 | 0 | 0 | 1 |
| ExplorerRenameDialogMenuInstrumentationTest | PASS | 3 | 0 | 0 | 1 |
| ExplorerSubmenuHeaderDeviceTest | PASS | 2 | 0 | 0 | 1 |
| ExplorerThemeColorCheckBoxDeviceTest | PASS | 3 | 0 | 0 | 1 |
| PrivilegedBackupUiDeviceTest | PASS | 0 | 5 | 0 | 1 |
| PrivilegedExplorerOperationsUiTest | PASS | 0 | 3 | 0 | 1 |
| PrivilegedExternalOpenUiDeviceTest | PASS | 9 | 0 | 0 | 1 |
| PluginCenterPanesDeviceTest | PASS | 10 | 0 | 0 | 1 |
| PluginCenterActionPositionDeviceTest | PASS | 5 | 0 | 0 | 2 |
| PluginCenterCategoryDeviceTest | PASS | 8 | 1 | 0 | 1 |
| PluginCenterColumnsDeviceTest | PASS | 7 | 0 | 0 | 1 |
| PluginCenterDeferredPageDeviceTest | PASS | 6 | 1 | 0 | 1 |
| PluginCenterMultiSelectDeviceTest | PASS | 10 | 0 | 0 | 1 |
| PluginCenterPresentationDeviceTest | PASS | 6 | 0 | 0 | 1 |
| PluginCenterRowPolishDeviceTest | PASS | 7 | 1 | 0 | 1 |
| PluginCenterRowStateDeviceTest | PASS | 6 | 0 | 0 | 1 |
| PluginCenterUpdateAllDeviceTest | PASS | 5 | 0 | 0 | 1 |
| PluginCenterUpdateEntriesDeviceTest | PASS | 4 | 1 | 0 | 1 |
| PopupOverlayDisabledItemsDeviceTest | PASS | 5 | 0 | 0 | 1 |
| PluginIconGestureDeviceTest | PASS | 10 | 0 | 0 | 1 |
| HostCenterSmokeDeviceTest | PASS | 1 | 0 | 0 | 1 |
| ColumnsDialogDeviceTest | PASS | 10 | 0 | 0 | 1 |
| MultiColumnBarDeviceTest | PASS | 9 | 0 | 0 | 1 |
| MultiColumnPinchDeviceTest | PASS | 4 | 0 | 0 | 1 |
| LogActionModeBarDeviceTest | PASS | 3 | 0 | 0 | 1 |
| HostFilesSmokeDeviceTest | PASS | 1 | 0 | 0 | 1 |
| EditorFileServiceDeviceTest | PASS | 12 | 0 | 0 | 1 |
| HomeWelcomeFramesDeviceTest | PASS | 1 | 0 | 0 | 1 |
| 合计 (41 / 41 类通过) | PASS | 196 | 15 | 0 | |

### 3.2 AVD_API_33 平板 (1800x2880 @ 340)

| 类 | 结果 | 通过 | 跳过 | 失败 | 运行次数 |
|---|---|---|---|---|---|
| ApkInspectorIntegrationTest | PASS | 0 | 2 | 0 | 1 |
| ExplorerAccessibilityInstrumentationTest | PASS | 2 | 0 | 0 | 1 |
| ExplorerAddFavoriteDeviceTest | PASS | 4 | 1 | 0 | 1 |
| ExplorerArchiveExtractionPaneRefreshDeviceTest | PASS | 1 | 0 | 0 | 1 |
| ExplorerArchiveFolderFailureDeviceTest | PASS | 1 | 0 | 0 | 1 |
| ExplorerArchiveUserMessageDeviceTest | PASS | 1 | 0 | 0 | 1 |
| ExplorerCrossPaneActionsDeviceTest | PASS | 6 | 0 | 0 | 1 |
| ExplorerCrossPaneTransferDeviceTest | PASS | 6 | 0 | 0 | 1 |
| ExplorerM3uPlaylistInstrumentationTest | PASS | 6 | 0 | 0 | 1 |
| ExplorerPanesDeviceTest | PASS | 11 | 0 | 0 | 1 |
| ExplorerPathMenuInstrumentationTest | PASS | 4 | 0 | 0 | 1 |
| ExplorerPdfPreviewerInstrumentationTest | PASS | 2 | 0 | 0 | 1 |
| ExplorerPdfSearchableFormTintDeviceTest | PASS | 1 | 0 | 0 | 1 |
| ExplorerProjectToolbarInstrumentationTest | PASS | 4 | 0 | 0 | 1 |
| ExplorerRenameDialogMenuInstrumentationTest | PASS | 3 | 0 | 0 | 1 |
| ExplorerSubmenuHeaderDeviceTest | PASS | 0 | 2 | 0 | 1 |
| ExplorerThemeColorCheckBoxDeviceTest | PASS | 3 | 0 | 0 | 1 |
| PrivilegedBackupUiDeviceTest | PASS | 0 | 5 | 0 | 1 |
| PrivilegedExplorerOperationsUiTest | PASS | 0 | 3 | 0 | 1 |
| PrivilegedExternalOpenUiDeviceTest | PASS | 9 | 0 | 0 | 1 |
| PluginCenterPanesDeviceTest | PASS | 10 | 0 | 0 | 1 |
| PluginCenterActionPositionDeviceTest | PASS | 5 | 0 | 0 | 1 |
| PluginCenterCategoryDeviceTest | PASS | 8 | 1 | 0 | 1 |
| PluginCenterColumnsDeviceTest | PASS | 7 | 0 | 0 | 1 |
| PluginCenterDeferredPageDeviceTest | PASS | 6 | 1 | 0 | 1 |
| PluginCenterMultiSelectDeviceTest | PASS | 10 | 0 | 0 | 1 |
| PluginCenterPresentationDeviceTest | PASS | 6 | 0 | 0 | 1 |
| PluginCenterRowPolishDeviceTest | PASS | 7 | 1 | 0 | 1 |
| PluginCenterRowStateDeviceTest | PASS | 6 | 0 | 0 | 1 |
| PluginCenterUpdateAllDeviceTest | PASS | 5 | 0 | 0 | 1 |
| PluginCenterUpdateEntriesDeviceTest | PASS | 4 | 1 | 0 | 1 |
| PopupOverlayDisabledItemsDeviceTest | PASS | 5 | 0 | 0 | 1 |
| PluginIconGestureDeviceTest | PASS | 10 | 0 | 0 | 1 |
| HostCenterSmokeDeviceTest | PASS | 1 | 0 | 0 | 1 |
| ColumnsDialogDeviceTest | PASS | 10 | 0 | 0 | 1 |
| MultiColumnBarDeviceTest | PASS | 9 | 0 | 0 | 1 |
| MultiColumnPinchDeviceTest | PASS | 4 | 0 | 0 | 1 |
| LogActionModeBarDeviceTest | PASS | 3 | 0 | 0 | 1 |
| HostFilesSmokeDeviceTest | PASS | 1 | 0 | 0 | 1 |
| EditorFileServiceDeviceTest | PASS | 12 | 0 | 0 | 1 |
| HomeWelcomeFramesDeviceTest | PASS | 1 | 0 | 0 | 1 |
| 合计 (41 / 41 类通过) | PASS | 194 | 17 | 0 | |

### 3.3 AVD_API_33 窄屏 (720x1280 @ 320)

| 类 | 结果 | 通过 | 跳过 | 失败 | 运行次数 |
|---|---|---|---|---|---|
| ApkInspectorIntegrationTest | PASS | 0 | 2 | 0 | 1 |
| ExplorerAccessibilityInstrumentationTest | PASS | 2 | 0 | 0 | 1 |
| ExplorerAddFavoriteDeviceTest | PASS | 5 | 0 | 0 | 1 |
| ExplorerArchiveExtractionPaneRefreshDeviceTest | PASS | 1 | 0 | 0 | 1 |
| ExplorerArchiveFolderFailureDeviceTest | PASS | 1 | 0 | 0 | 1 |
| ExplorerArchiveUserMessageDeviceTest | PASS | 1 | 0 | 0 | 1 |
| ExplorerCrossPaneActionsDeviceTest | PASS | 5 | 1 | 0 | 1 |
| ExplorerCrossPaneTransferDeviceTest | PASS | 6 | 0 | 0 | 1 |
| ExplorerM3uPlaylistInstrumentationTest | PASS | 6 | 0 | 0 | 1 |
| ExplorerPanesDeviceTest | PASS | 11 | 0 | 0 | 1 |
| ExplorerPathMenuInstrumentationTest | PASS | 4 | 0 | 0 | 1 |
| ExplorerPdfPreviewerInstrumentationTest | PASS | 2 | 0 | 0 | 1 |
| ExplorerPdfSearchableFormTintDeviceTest | FAIL | 0 | 0 | 1 | 2 |
| ExplorerProjectToolbarInstrumentationTest | PASS | 4 | 0 | 0 | 1 |
| ExplorerRenameDialogMenuInstrumentationTest | PASS | 3 | 0 | 0 | 1 |
| ExplorerSubmenuHeaderDeviceTest | PASS | 2 | 0 | 0 | 1 |
| ExplorerThemeColorCheckBoxDeviceTest | PASS | 3 | 0 | 0 | 1 |
| PrivilegedBackupUiDeviceTest | PASS | 0 | 5 | 0 | 1 |
| PrivilegedExplorerOperationsUiTest | PASS | 0 | 3 | 0 | 1 |
| PrivilegedExternalOpenUiDeviceTest | PASS | 9 | 0 | 0 | 1 |
| PluginCenterPanesDeviceTest | PASS | 10 | 0 | 0 | 1 |
| PluginCenterActionPositionDeviceTest | PASS | 5 | 0 | 0 | 1 |
| PluginCenterCategoryDeviceTest | PASS | 8 | 1 | 0 | 1 |
| PluginCenterColumnsDeviceTest | PASS | 7 | 0 | 0 | 1 |
| PluginCenterDeferredPageDeviceTest | PASS | 6 | 1 | 0 | 1 |
| PluginCenterMultiSelectDeviceTest | PASS | 10 | 0 | 0 | 1 |
| PluginCenterPresentationDeviceTest | PASS | 6 | 0 | 0 | 1 |
| PluginCenterRowPolishDeviceTest | PASS | 7 | 1 | 0 | 1 |
| PluginCenterRowStateDeviceTest | PASS | 6 | 0 | 0 | 1 |
| PluginCenterUpdateAllDeviceTest | PASS | 5 | 0 | 0 | 1 |
| PluginCenterUpdateEntriesDeviceTest | PASS | 4 | 1 | 0 | 1 |
| PopupOverlayDisabledItemsDeviceTest | PASS | 5 | 0 | 0 | 1 |
| PluginIconGestureDeviceTest | PASS | 10 | 0 | 0 | 1 |
| HostCenterSmokeDeviceTest | PASS | 1 | 0 | 0 | 1 |
| ColumnsDialogDeviceTest | PASS | 10 | 0 | 0 | 1 |
| MultiColumnBarDeviceTest | PASS | 9 | 0 | 0 | 1 |
| MultiColumnPinchDeviceTest | PASS | 4 | 0 | 0 | 1 |
| LogActionModeBarDeviceTest | PASS | 3 | 0 | 0 | 1 |
| HostFilesSmokeDeviceTest | PASS | 1 | 0 | 0 | 1 |
| EditorFileServiceDeviceTest | PASS | 12 | 0 | 0 | 1 |
| HomeWelcomeFramesDeviceTest | PASS | 1 | 0 | 0 | 1 |
| 合计 (40 / 41 类通过) | FAIL | 195 | 15 | 1 | |

### 3.4 RTL: 应用语言阿拉伯语, `-e expectRtl true` (分栏 5 个类)

手机尺寸:

| 类 | 结果 | 通过 | 跳过 | 失败 | 运行次数 |
|---|---|---|---|---|---|
| ExplorerPanesDeviceTest | PASS | 11 | 0 | 0 | 1 |
| ExplorerCrossPaneActionsDeviceTest | PASS | 5 | 1 | 0 | 1 |
| ExplorerCrossPaneTransferDeviceTest | PASS | 6 | 0 | 0 | 1 |
| PluginCenterPanesDeviceTest | PASS | 10 | 0 | 0 | 1 |
| MultiColumnBarDeviceTest | PASS | 9 | 0 | 0 | 1 |
| 合计 (5 / 5 类通过) | PASS | 41 | 1 | 0 | |

平板尺寸 (三栏):

| 类 | 结果 | 通过 | 跳过 | 失败 | 运行次数 |
|---|---|---|---|---|---|
| ExplorerPanesDeviceTest | PASS | 11 | 0 | 0 | 1 |
| ExplorerCrossPaneActionsDeviceTest | PASS | 6 | 0 | 0 | 1 |
| ExplorerCrossPaneTransferDeviceTest | PASS | 6 | 0 | 0 | 1 |
| PluginCenterPanesDeviceTest | PASS | 10 | 0 | 0 | 1 |
| MultiColumnBarDeviceTest | PASS | 9 | 0 | 0 | 1 |
| 合计 (5 / 5 类通过) | PASS | 42 | 0 | 0 | |

### 3.5 XQ-AT72 真机 (QV710AF65F, Android 12, 1096x2560 @ 420, 维护者 2026-11-27 选定)

| 类 | 结果 | 通过 | 跳过 | 失败 | 运行次数 |
|---|---|---|---|---|---|
| ApkInspectorIntegrationTest | PASS | 0 | 2 | 0 | 1 |
| ExplorerAccessibilityInstrumentationTest | PASS | 2 | 0 | 0 | 1 |
| ExplorerAddFavoriteDeviceTest | PASS | 5 | 0 | 0 | 1 |
| ExplorerArchiveExtractionPaneRefreshDeviceTest | PASS | 1 | 0 | 0 | 1 |
| ExplorerArchiveFolderFailureDeviceTest | PASS | 1 | 0 | 0 | 1 |
| ExplorerArchiveUserMessageDeviceTest | PASS | 1 | 0 | 0 | 1 |
| ExplorerCrossPaneActionsDeviceTest | PASS | 5 | 1 | 0 | 2 |
| ExplorerCrossPaneTransferDeviceTest | PASS | 6 | 0 | 0 | 1 |
| ExplorerM3uPlaylistInstrumentationTest | PASS | 6 | 0 | 0 | 1 |
| ExplorerPanesDeviceTest | PASS | 11 | 0 | 0 | 1 |
| ExplorerPathMenuInstrumentationTest | PASS | 4 | 0 | 0 | 1 |
| ExplorerPdfPreviewerInstrumentationTest | PASS | 1 | 1 | 0 | 1 |
| ExplorerPdfSearchableFormTintDeviceTest | PASS | 1 | 0 | 0 | 1 |
| ExplorerProjectToolbarInstrumentationTest | PASS | 4 | 0 | 0 | 1 |
| ExplorerRenameDialogMenuInstrumentationTest | PASS | 3 | 0 | 0 | 1 |
| ExplorerSubmenuHeaderDeviceTest | PASS | 2 | 0 | 0 | 1 |
| ExplorerThemeColorCheckBoxDeviceTest | PASS | 3 | 0 | 0 | 1 |
| PrivilegedBackupUiDeviceTest | PASS | 0 | 5 | 0 | 1 |
| PrivilegedExplorerOperationsUiTest | PASS | 0 | 3 | 0 | 1 |
| PrivilegedExternalOpenUiDeviceTest | PASS | 9 | 0 | 0 | 1 |
| PluginCenterPanesDeviceTest | PASS | 10 | 0 | 0 | 1 |
| PluginCenterActionPositionDeviceTest | PASS | 5 | 0 | 0 | 1 |
| PluginCenterCategoryDeviceTest | PASS | 8 | 1 | 0 | 1 |
| PluginCenterColumnsDeviceTest | PASS | 7 | 0 | 0 | 1 |
| PluginCenterDeferredPageDeviceTest | FAIL | 4 | 1 | 2 | 2 |
| PluginCenterMultiSelectDeviceTest | PASS | 10 | 0 | 0 | 1 |
| PluginCenterPresentationDeviceTest | PASS | 6 | 0 | 0 | 1 |
| PluginCenterRowPolishDeviceTest | PASS | 7 | 1 | 0 | 1 |
| PluginCenterRowStateDeviceTest | PASS | 6 | 0 | 0 | 1 |
| PluginCenterUpdateAllDeviceTest | PASS | 5 | 0 | 0 | 1 |
| PluginCenterUpdateEntriesDeviceTest | PASS | 4 | 1 | 0 | 1 |
| PopupOverlayDisabledItemsDeviceTest | PASS | 5 | 0 | 0 | 1 |
| PluginIconGestureDeviceTest | PASS | 10 | 0 | 0 | 1 |
| HostCenterSmokeDeviceTest | PASS | 1 | 0 | 0 | 1 |
| ColumnsDialogDeviceTest | PASS | 10 | 0 | 0 | 1 |
| MultiColumnBarDeviceTest | FAIL | 8 | 0 | 1 | 2 |
| MultiColumnPinchDeviceTest | PASS | 4 | 0 | 0 | 1 |
| LogActionModeBarDeviceTest | PASS | 3 | 0 | 0 | 1 |
| HostFilesSmokeDeviceTest | PASS | 1 | 0 | 0 | 1 |
| EditorFileServiceDeviceTest | PASS | 12 | 0 | 0 | 1 |
| HomeWelcomeFramesDeviceTest | PASS | 1 | 0 | 0 | 1 |
| 合计 (39 / 41 类通过) | FAIL | 192 | 16 | 3 | |

说明:

- 测试包为 test09. `MultiColumnBarDeviceTest` 的 1 处失败是滑块拖动越过目标一档 (触摸重采样, 见第 6 节); 改测试后用 test10 复跑该用例 3 / 3, 整个类 9 / 9.
- `PluginCenterDeferredPageDeviceTest` 的 2 处失败: 该机装着真实的 3-Chime Alarm, 3-Paper PDF, 3-Tally Sheet 等插件, 与用例夹具里的 "暂缓插件" 冲突 (详情页显示 "已安装 1.3.0"). 这个类属于 plugin-center P23, 本主题没有改动它, 三种尺寸的 AVD 上都通过, 列为后续.
- 其余 39 个类通过. 宿主是覆盖安装的 (维护者 2026-11-27 同意), 测试结束后保留在机上, 供手测清单使用.

## 4. 全新安装与升级 (构建 09, `tools/multi-column/device_upgrade_check.py` + `MultiColumnUpgradeDeviceTest`)

| AVD | 结果 | 说明 |
|---|---|---|
| AVD_API_24 (x86) | 8 / 8 | adb 中断后重跑的那一次 |
| AVD_API_30 (x86_64) | 8 / 8 | 同上 |
| AVD_API_35_16K (x86_64) | 8 / 8 | 第一次 7 / 8: 冷启动后第一个仪器测试 "Process crashed" (构建 05 的第一次也是如此); 开机后多等 3 分钟重跑通过, 那一次的 logcat 有 280 条 `lowmemorykiller` 记录 ("min watermark is breached"), 与记忆中这台 2 GB AVD 冷启动后内存紧张的情况一致 |

8 项依次是: 全新安装宿主与测试包; 全新安装时没有任何存储值, 一切读作默认; 启动后偏好文件里没有列数键; 安装旧版 (07465950a); 旧版写入并保留列数设置 (文件页 3 / 自动, 插件中心 1 / 4); 覆盖安装新版; 旧的列数读出不变, 新增设置为默认值; 新版启动后四个键的字符串不变.

## 5. 设备脚本 (构建 09, AVD_API_33, 依次运行)

各脚本先在默认尺寸 (1080x2400 @ 420, 脚本上次校准的尺寸) 依次运行, 再在平板尺寸运行 `tools/explorer/device_wide_layout_check.py` 等平板脚本, 最后运行全新安装脚本 (`run09b`); 之后为复核失败项又跑了两轮 (`run11`, `run12`). 下表 "最终" 一栏是判定所依据的那一次.

| 脚本 | 尺寸 | 第一次 | 最终 | 说明 |
|---|---|---|---|---|
| `tools/explorer/device_columns_check.py` | 默认 | 20 / 23 | 24 / 24 | 见下面第 1 条 (欢迎条); 关掉欢迎条后复跑全部通过 |
| `tools/explorer/device_path_menu_check.py --wipe-working-dir` | 默认 | 16 / 16 | 16 / 16 | 11 种语言 |
| `tools/explorer/device_menu_check.py` | 默认 | 25 / 25 | 25 / 25 | |
| `tools/explorer/device_explorer_check.py` | 默认 | 7 / 7 | 7 / 7 | |
| `tools/explorer/device_cold_start_check.py` (本批新增) | 默认 / 平板, 浅色与深色 | 5 / 5 x 4 | 5 / 5 x 4 | 截图见第 7 节 |
| `tools/explorer/device_cross_pane_check.py --size phone` | 手机 | FAIL | PASS | 见下面第 2 条 (宿主 ANR); 复跑 `ExplorerCrossPaneTransferDeviceTest` 6 / 6, `ExplorerCrossPaneActionsDeviceTest` 6 / 6 (三栏用例按设计跳过) |
| `tools/plugin-center/p9_columns_check.py` open / grid / tab | 默认 | PASS | PASS | |
| `tools/plugin-center/p9_columns_check.py` grid (主页 "插件" 标签) | 默认 | 宿主崩溃 | 3 / 3 PASS | 见下面第 4 条 (本主题之前就有的崩溃) |
| `tools/explorer/device_wide_layout_check.py` | 平板 | 13 / 15 | 15 / 15 | 见下面第 2 条 (遗留的分栏模式) |
| `tools/explorer/device_panel_check.py` | 平板 | 25 / 35 | 35 / 35 | 见下面第 2, 3 条 |
| `tools/plugin-center/p9_columns_check.py` open / grid | 平板 | PASS / FAIL | PASS / PASS | 见下面第 5 条 (在线索引还在加载) |
| `tools/explorer/device_fresh_install_check.py --wipe-working-dir` | 默认 | 9 / 9 | 9 / 9 | |

失败项的判定 (都不是本主题的缺陷, 没有改被测代码):

1. 列数脚本横屏的 3 项 ("narrow rows: no file rows found" 两项, "file chooser: could not open"): 只读 AVD 上的宿主数据是新的, 主页底部一直显示设置向导的 "Welcome to AutoJs6" 欢迎条 (`MiscStateKeys.SETUP_WIZARD_WELCOME_DONE` 为 false); 横屏只有 411dp 高, 欢迎条占去约五分之一, 六个文件夹之后的文件行被挤到可见部分之下 (截图可见). 脚本假定欢迎条已经答过 (P6 最终回归时的模拟器如此). 用路径菜单脚本的 `dismiss_welcome` 关掉欢迎条后复跑 24 / 24. 属环境状态; 以后在新数据的模拟器上运行这个脚本, 先关掉欢迎条.
2. 跨栏脚本第一次运行时, `ExplorerCrossPaneActionsDeviceTest` 的第一个用例遇到宿主 "Input dispatching timed out" (等待焦点事件 5 秒, 当时工作机上同时有 4 - 5 台模拟器), 仪器测试进程被结束, 用例的 tearDown 没有运行, 文件页留在 "分栏" 两栏. 之后平板的宽布局脚本 (期望平铺单列, 截图显示两栏), 面板脚本 (多选工具栏是跨栏按钮) 因此失败; 面板脚本的收藏夹几项还因为收藏夹里多出 `d05`, `p3check` 两条, "记录文件夹" 是关着的而失败, 这也是此前某一步留下的状态 (来源没有查清, 复跑时已不在). 偏好恢复为默认后复跑, 宽布局 15 / 15; 跨栏脚本复跑通过.
3. 面板脚本在状态恢复之后的两次复跑 (33 / 35, 32 / 35) 中, 失败的是收藏夹页滑动固定 / 删除后点 "撤销" 的几项: 脚本找到 snackbar 时已过了 5 秒以上, snackbar 已消失 ("undo not tapped 5.2 s after the release"), 之后的几项跟着出错; 两次失败的项不同. 当时工作机正在运行本批的两条构建 (快进 15 笔后整体重编). 之后把在 `6681649f9` 上重新编译的构建装到重新启动的模拟器上 (工作机上已没有本批的构建) 再跑: 第一次是全新安装后冷开机的首次运行, setup 打不开测试目录 (2 / 11), 第二次 35 / 35, 与 P5 证据中平板的 35 / 35 一致. 属工作机负载下的时序问题.
4. 主页 "插件" 标签的网格检查第一次运行时宿主崩溃: `IllegalStateException: Fragment PluginFragment ... has not been attached yet`, 堆栈自下而上是 `MainActivity` 的 Fragment 实例化监听 (pos == currentItem 时调用), `PluginFragment.onPageShow`, `PluginFragment.findPluginCenterFragment`. 这条路径来自 `5c39949d6` / `5e7862701` (2026-07 / 10), 本主题改 `PluginFragment` 的 3 笔提交 (`a24648afe`, `72fa826f6`, `e40bd0f13`) 不涉及它; 之后连续 3 次 "tab + grid" 都没有复现. 列为后续 (不在本主题修).
5. 插件中心独立页的网格检查在平板上紧接 open 运行, 检查时列表还没有任何子视图 (在线插件索引仍在加载, 6 秒后的截图里只有已安装的 3-Stack Archive 一项). 多等几秒后复跑通过 (2 列, 11 行, 每行单元格顶部对齐). 属脚本的时序 (open 之后不等列表加载), 不是缺陷.

## 6. 发现与处理

本主题引入的缺陷 (各自单独提交并附测试):

- T60: 解压结束时只对规范路径发目录变化事件, 以别名路径 (`/sdcard/...`, `/data/user/0/...`) 打开同一目录的另一栏不刷新. 由新增的真实压缩包设备测试发现.
- T61: 分栏后保留原页面的第 1 栏变窄, 路径行仍停在长路径的开头, 看不到所在目录. 由新增的冷启动目录脚本的截图发现.
- T62: 360dp 手机的路径菜单第二排, 日语 "作業ディレクトリに" 需要三行, 在第二行末尾被省略. 由窄屏矩阵的 `ExplorerAddFavoriteDeviceTest` 发现.

测试设计的修正 (被测代码没有问题):

- `ExplorerAddFavoriteDeviceTest` 的手机用例在平板竖屏上跳过 (平板竖屏也是宽布局); `ExplorerPathMenuInstrumentationTest` 在宽布局下核对 360dp 面板而不是全宽; `ExplorerSubmenuHeaderDeviceTest` 在最短边 >= 720dp 的屏幕上跳过 (平台的 `PopupMenu` 此时把子菜单级联在旁边, 没有标题), 并在较矮的屏幕上从适配器找到 "更多" 再滚动过去 (360 x 640dp 上它在可见部分之下).
- `MultiColumnBarDeviceTest` 的滑块拖动: 真机触摸屏按帧时间重采样移动事件并沿最后两次移动外推, XQ-AT72 上滑块时而越过目标一档 (两次运行分别在竖屏与横屏失败); 每档在一帧之后于同一点再移动一次. 修正后在 XQ-AT72 上该用例 3 / 3, 整个类 9 / 9.
- 阿拉伯语 (RTL) 运行中: `PluginCenterPanesDeviceTest.thePanesMirrorInARightToLeftLayout` 假定页面一开始是从左到右, 再由测试改为从右到左, 而宿主以阿拉伯语运行时页面一开始就已镜像 (第 0 栏在右, 正是期望的行为); `MultiColumnBarDeviceTest` 的方向键用例按 "右键增大" 写死, 从右到左的滑块是左键增大; 其阿拉伯语用例拿宿主当前语言的文字作 "不是阿拉伯语" 的对照, 宿主本身为阿拉伯语时两者相同. 三处都改为与方向和宿主语言无关的写法, 被测代码没有问题.
- `ExplorerArchiveExtractionPaneRefreshDeviceTest` (本批新增) 的长按在模拟器繁忙时会被当成点按, 改为最多三次长按, 每次之间核对页面状态.

其他主题的用例 (本主题的 32 笔提交没有改动相关文件, 不在本批修改, 列为后续):

- `ExplorerPdfSearchableFormTintDeviceTest` (3-Paper Q327): 构建 05 的窄屏运行中两次都失败 ("a long press on the output name selected nothing"), 手机与平板通过. 构建 09 的窄屏结果见 3.3.
- `PluginCenterDeferredPageDeviceTest` (plugin-center P23): XQ-AT72 上 2 处失败, 该机装着真实的 3-Chime Alarm, 3-Paper PDF, 3-Tally Sheet 等插件, 与用例夹具里的 "暂缓插件" 冲突 (详情页显示 "已安装 1.3.0"); 三种尺寸的 AVD 上通过.

- 主页 "插件" 标签的宿主崩溃 (`PluginFragment.onPageShow` 在 Fragment 还没有附加时被调用, 第 5 节第 4 条): 只出现过一次, 之后 3 次没有复现, 路径来自本主题之前的提交.

待决: Q7 (页面 snackbar 短暂盖住多选工具栏, 本主题之前就有), 见 ROADMAP 附录 A.

## 7. 截图核对

截图由会话自己查看 (不入库, 只记结论):

- 冷启动目录脚本 (`device_cold_start_check.py`), 手机与平板尺寸, 浅色与深色 (`cmd uimode night yes`) 各一轮, 每轮 3 张 (工作目录, 自定义目录, 上次的目录): 各栏路径行都停在当前目录一段 (T61 修复后; 修复前第 1 栏停在 "Internal Storage" 一侧, 看不到 "work"); 活动栏的路径行底色与底部主题色线在浅色与深色下都看得出; 栏间分隔线从路径行一直到列表底部, 深色下可见而不突兀.
- 宽布局脚本 (`device_wide_layout_check.py`) 第一次运行的竖屏截图显示页面处于 "分栏" 两栏, 由此查出前一步留下的分栏模式 (第 5 节).
- 列数脚本 (`device_columns_check.py`) 横屏截图显示底部的 "Welcome to AutoJs6" 欢迎条占去约五分之一的高度, 文件行被挤出可见部分, 由此查出横屏两项失败的原因 (第 5 节).
- 观感类 (动画, 闪烁, 双指缩放的手感, 厂商系统手势) 截图看不出, 留在手测清单.
