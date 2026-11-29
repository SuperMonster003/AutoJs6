# P7 后续证据: 批次 1 发现但没处理的问题 (2026-11-26, mc-details)

P7.1 - P7.5 完成后, 维护者要求在同一会话修复当时发现但没处理的 6 个问题. 本文件与同名前缀的截图随证据提交入库.

| 问题 | 处理 | 提交 |
| --- | --- | --- |
| 1. 日志页多选栏的标题 (已选数量) 在手机上被省略号截断 | 操作按钮改为图标, `LogActionModeTitleFit` 在标题仍放不下时缩小字号 (最多到 0.7 倍) | `c4a539cc1` |
| 2. 页面内改主题色后, 状态栏图标保持深色 | `ThemeColorManager` 设置状态栏背景时同时按亮度设置图标深浅 | `8563ae20f` |
| 3. `PluginFloatingActionMenu` 收起动画竞态 (与 P7.1 修过的 `FloatingActionMenu` 相同) | 展开时先置 `mExpanded`, 收起动画结束时只在仍为收起状态时隐藏 | `a56279660`, changelog `e46ef69e7` |
| 4. 日志页选中行不是主题色 | 选中行为半透明主题色, 按窗口背景调整对比度, 跟随主题色变化 | `b528ac019` |
| 5. 对话框 "取消" / "确定" 按钮固定为蓝色 | 维护者决定保持现状: 全应用的对话框按钮用语义色 `dialog_button_*` (确定 / 取消 / 中性 / 警告等), 是设计约定, 不跟随主题色. 已被 2026-11-29 的 Q20 取代 (没有指定颜色的按钮跟随主题色, 多按钮对话框里 Negative 位置的 "取消" 与显式指定的颜色除外; ROADMAP.md 附录 A Q20, P12) | 无 |
| 6. `StaticReferenceGuardTest` 因 `XlsxOdsSupport.peers` 失败 | 白名单加一行并写明理由, `static_audit.py` 的生成说明改为同时扫描 `src/main/java` 与 `src/app/java` | `a582a3417` |

## 构建

隔离克隆 (基于当时的 HEAD 加本会话改动), 构建工作机: `:app:assembleAppDebug :app:assembleAppDebugAndroidTest`, debug 宿主 versionName 6.8.1, versionCode 6642. `testAppDebugUnitTest` 中 `StaticReferenceGuardTest` 9 例, 0 失败; `py -3.12 -I tools/memory/static_audit.py --guard --check` 为 current.

## 设备测试

设备: 模拟器 AVD_API_33 (只读, emulator-5772, 在构建工作机上运行), 默认密度 420 (411dp 宽), 另用 `wm density 480` (360dp 宽) 复核标题.

| 测试 | 结果 |
| --- | --- |
| `LogActionModeBarDeviceTest` (3 例, 含新增的 `titleFitsInEveryLanguage`) | 411dp 通过 3 / 3 |
| `LogActionModeBarDeviceTest#titleFitsInEveryLanguage` | 360dp 通过 |
| `FloatingActionMenuCollapseRaceDeviceTest` (2 例: 主页文件标签页的 `FloatingActionMenu` 与插件标签页的 `PluginFloatingActionMenu`) | 通过 2 / 2 |
| `ThemeColorStatusBarDeviceTest` | 通过 1 / 1 |

### 问题 1: 标题

`titleFitsInEveryLanguage` 依次切换 10 种语言, 各取 "1" 与 "4096" 两个数量, 共 20 个标题, 核对标题没有省略号且字号不低于样式字号的 0.7 倍:

- 411dp (样式字号 53 px): 20 个标题都不需要缩小.
- 360dp (样式字号 60 px, 标题可用宽度 408 px): 6 个缩小, 全部放下. ja "4096 件を選択済み" 47.9 px, fr "4096 sélectionnés" 50.0 px, es "1 seleccionados" 56.4 px, es "4096 seleccionados" 45.7 px, ru "Выбрано: 4096" 58.1 px, ja "1 件を選択済み" 59.5 px.
- ja "1 件を選択済み" 在 60 px 时需要 409 px, 只比可用宽度多 1 px. 按比例算出的 59.85 px 与当前字号相差不到容差 0.25 px, 所以没有生效, 标题仍被截断; 之后每次缩小 0.5 px 的兜底把它缩到 59.5 px. 测试为每个缩小过的标题记录一次探针 (按样式字号重新测量), 证实按 `ActionBarContextView` 测量方式算出的空间与标题实际得到的宽度都是 408 px; es "1 seleccionados" 的 56.4 px 正是 60 × 408 / 434.

截图 `P7-followup-log-title-languages.png`: 左为 411dp, 右为 360dp, 每行一个标题 (最后一行是切回英语后的复核).

### 问题 2: 状态栏图标

`ThemeColorStatusBarDeviceTest` 在日志页内把主题色由黄 (#FFEB3B) 改为靛蓝 (#3F51B5) 再改回黄, 每次在改色的同一个主线程任务里核对状态栏背景与图标深浅, `ThemeChangeNotifier` 通知之后再核对一次: 黄色时图标为深色, 靛蓝时为浅色. 原因: 此前只有 `ThemeColorCoordinator` 改色后发出的 `ThemeChangeNotifier` 会修正图标, 页面直接调用 `setThemeColor` 时从未修正; 现在图标与背景一起设置.

截图 `P7-followup-theme-status-bar.png`: 自上而下为黄, 靛蓝, 改回黄.

### 问题 4: 选中行

选中行的颜色为主题色加 25% 不透明度, 按窗口背景把对比度调整到至少 1.5: 黄为 #40DEC800 (对比度 1.63), 靛蓝为 #403F51B5 (对比度 6.58). 测试在多选栏显示期间改主题色, 选中行随之改变; 全选时所有行一致.

截图 `P7-followup-log-selected-rows.png`: 黄 1 行选中, 靛蓝 1 行选中, 靛蓝全选.

## 检查

- `py -3.12 -I .python/check_translations.py`: OK, 10 种语言 (changelog).
- `py -3.12 .python/generate_markdown.py --check`: OK, 10 种语言, 22 个生成文件.
- `py -3.12 -I tools/size/inrt_string_owner.py --check`, `inrt_res_owner.py --gate`, `inrt_move_list.py --gate`: 均为 0.
- `py -3.12 -I tools/plugin-center/ascii_punctuation_check.py`: 本会话新增与修改的行 0 处非 ASCII 标点.

## 测试环境说明

- 本机默认 adb 服务 (端口 5037) 在测试期间卡死: 客户端一直报 "could not read ok from ADB Server", 维护者的 IntelliJ 在反复执行 `adb start-server` / `kill-server`, 另一个会话的 logcat 客户端也挂住. 本会话改用私有 adb 服务 (`adb -P 5039`), 手动登记模拟器 (`host:emulator:5773`). `avd.sh` 用默认端口判断模拟器是否连上, 因此一度把已经开机的模拟器当成卡在启动阶段而结束并重启; 之后给 `avd.sh` 加 `ANDROID_ADB_SERVER_PORT=5039` 启动, 识别正常.
- 工作机上的模拟器开机后 SystemUI 常出现 "应用无响应" 对话框, 截图因此变暗, 状态栏外观也被它接管. 测试前用 `am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS` 关闭, 并以 `dumpsys window` 的 `mCurrentFocus` 确认; 入库的截图都在关闭之后拍摄.
