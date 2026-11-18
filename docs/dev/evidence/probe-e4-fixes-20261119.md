# 编辑器调试 E4 目检问题的修正 真机验收 (2026-11-19)

3-Probe Debugger ROADMAP P8.5 (E4 维护者目检) 发现的三个问题的修正与设备证据. 目检清单见 `probe-p8-panel-e4-checklist.md` (三个问题记在对应条目之后), 面板本身见 `probe-p8-panel-20261117.md`.

| 问题 | 修正提交 | 派生决策 |
| --- | --- | --- |
| 1. 在断点之前插入或删除行, 断点不随内容移动 (原生与 Ace) | a77f26ea7 | T284, T285, T286, T290 |
| 2. 未保存的内容不能调试 (调试跑的是磁盘上的文件) | a77f26ea7 | T287, T291 |
| 3. 面板的亮暗跟随应用而不是编辑器, 对话框按钮色与编辑器设置对话框不一致 | c15f63b2b | T288, T289 |

- 宿主: 隔离克隆构建 (共享 master 44fe4d565 加上表两笔), debug 6.8.1 (6641, 克隆内临时改版本号, 未提交), arm64-v8a, md5 15598447; 宿主测试包 md5 9e913398.
- 驱动: `tools/debug/editor_debug_panel_check.py <序列号> --tests e4[,panel,ui] [--shots <前缀> --out <目录>]`. 本次新增 `EditorE4FixesDeviceTest` (类键 `e4`, 7 项, Ace 的 3 项在未装 Ace Editor 插件时跳过), `--case` 可写 `e4#<方法名>`.
- JVM: `EditorBreakpointLineTrackerTest` (9: 插入一行后其后的行下移, 空行与行首回车, 拆分与合并跟随语句开头, 整行删除带走断点, 行内编辑与相距很远的两处编辑, 存储移动断点时保留属性, 往返移动与不保存离开时回退, 无源文档移动行号栏标记, 调试运行的行对应随编辑更新), 以及 `org.autojs.autojs.ui.edit.*`, `org.autojs.autojs.core.debug.*`, `org.autojs.autojs.core.pref.*` 共 700 个用例 0 失败.

## 用例

- `nativeBreakpointsFollowTheirLines` / `aceBreakpointsFollowTheirLines`: 20 行脚本, 第 10 行带条件, 第 11 行停用且带命中次数, 第 12 行是日志点. 在第 6 行插入一行后三处变为 11 / 12 / 13, 删除该行后回到 10 / 11 / 12, 撤销与重做各移动一次; 每一步都核对存储 (含条件, 命中次数, 日志消息与启用状态), 行号栏 (已启用的两处) 与 `files/editor-debug/state.json`. 再次插入并保存, 关闭后重新打开仍是 11 / 12 / 13; 第 1 行插入一行后不保存直接退出, 重新打开回到文件中的 11 / 12 / 13.
- `nativeDebugsUnsavedText` / `aceDebugsUnsavedText`: 从未保存的新文档写入 `let k = 3;` 与 `console.log(k);`, 第 2 行加断点, 长按运行后停在第 2 行, 监视 `k` 为 3, 停止后文件仍不存在; 已保存的两行脚本在编辑器里追加两行但不保存, 第 4 行加断点, 停在第 4 行且 `c` 为 3, 磁盘上的文件不变.
- `nativeEditsDuringTheRunKeepTheLines`: 停在第 3 行时在文件开头插入一行, 执行行与断点下移到 4 / 7; 在移动后的第 6 行加断点能停下 (`d` 为 6), 新插入的第 1 行上的断点在断点页写明 "下次调试时生效"; 继续后停在第 7 行.
- `nativeLookFollowsTheEditor` / `aceLookFollowsTheEditor`: 应用亮 / 暗与编辑器亮 / 暗的四种组合下, 停在函数内的第 4 行; 断言面板的 uiContext 夜间模式与背景亮度都跟随编辑器, 值对话框, 断点对话框的按钮色与编辑器设置对话框相同 (`EditorDebugDialogColors.button()`), 移除按钮保留警示色; 每种组合截取面板, 值对话框, 断点对话框与编辑器设置对话框.

## 结果

| 设备 | e4 | 回归 (e4 + panel + ui) | 说明 |
| --- | --- | --- | --- |
| Sony XQ-AT72 (QV710AF65F, Android 12, API 31, 英文, 竖屏, 未装 Ace) | 4 PASS, 3 跳过 (Ace) | 16 PASS, 4 跳过 (Ace 3, 截图用例 1) | 原生编辑器的全部用例 |
| Xiaomi Pad 23046RP50C (968e9f18, Android 15, API 35, HyperOS, 中文, Ace 2.0.4) | 7 PASS | 19 PASS, 1 跳过 (截图用例) | 原生与 Ace |

上表与截图来自变基前的构建 (起点 1b693bb17, 宿主 md5 29ca0f78, 测试包 100d0c79). 变基到 44fe4d565 后 (共享 master 多了 7 笔, 不涉及编辑器调试) 用上面重建的包在两台复跑 e4 + panel + ui: XQ-AT72 16 PASS, 0 失败, 4 跳过; 平板 19 PASS, 0 失败, 1 跳过, 与上表一致.

## 设备上发现的情况与处理

- 第一轮两台的 `*DebugsUnsavedText` 都在 "断点在第 2 行" 处失败: 用例等存储里出现断点, 但从未保存的新文档还没有文件, 存储以文件为键 (P8.4), 其断点只是行号栏标记, 调试开始时按行号栏下发 (T291). 用例改为等行号栏标记, 宿主代码未改, 之后两台三项都通过, 停在第 2 行且 `k` 为 3.
- 平板第一次完整回归时 P10.2e 的 `dataBreakpointConditionDisableAndGone` 偶发失败 1 次 (断言无消息), 单独重跑 3 / 3 通过, 按 e4 + panel 顺序与完整 e4 + panel + ui 各重跑一次均全部通过. 本次改动只在行号对应上碰到数据断点 (调试期间未编辑时是恒等映射), 判为偶发, 未改.
- 观察 (不在本次范围): 原生编辑器 Dark+ 主题 (`dark_plus.json`) 的调试行背景是浅蓝 `#40c4ff`, 行内的浅色文字对比度低 (截图 `*-native-panel.png` 第 2, 4 格). 这是主题自带的颜色, 本次未改.

## 截图

每张图是同一画面在四种组合下的拼图, 从左到右: 应用亮 / 编辑器亮, 应用亮 / 编辑器暗, 应用暗 / 编辑器亮, 应用暗 / 编辑器暗. 截自 `*LookFollowsTheEditor`, 每格宽 400 像素, 调色板 PNG. 第 2, 3 格应用与编辑器的亮暗相反, 面板与对话框都跟随编辑器.

| 设备与引擎 | 面板 | 值对话框 | 断点对话框 | 编辑器设置对话框 (按钮色参照) |
| --- | --- | --- | --- | --- |
| XQ-AT72, 原生 | `probe-e4-fixes-QV710AF65F-6641-20261119-native-panel.png` | `...-native-value-dialog.png` | `...-native-breakpoint-dialog.png` | `...-native-settings-dialog.png` |
| 平板, 原生 | `probe-e4-fixes-968e9f18-6641-20261119-native-panel.png` | `...-native-value-dialog.png` | `...-native-breakpoint-dialog.png` | `...-native-settings-dialog.png` |
| 平板, Ace | `probe-e4-fixes-968e9f18-6641-20261119-ace-panel.png` | `...-ace-value-dialog.png` | `...-ace-breakpoint-dialog.png` | `...-ace-settings-dialog.png` |
