# 调试服务的插件警告与强行停止引导 真机验收 (2026-11-17)

3-Probe Debugger ROADMAP 附录 F Q148 A (维护者 2026-11-17 选 "6.8.1 做全"): 主页抽屉 "调试服务" 一项显示插件的警告 (`EVENT_WARNING`), 插件被系统强行停止时照 MCP Server 的 D20 自动恢复, 暂时无法恢复时说明原因并提供 "打开 "设置"".

- 宿主: 本提交所在分支的隔离克隆构建, debug 6.8.1 (6641), arm64-v8a. 插件: 3-Probe Debugger 1.0.0 debug (插件仓库 e6a73b5, versionCode 55).
- 驱动: `tools/debug/debug_adapter_guide_check.py` (仪器测试 `DebugAdapterToolDeviceTest` 的三个用例; 运行前强行停止插件, 使监听重新启动). 截图由测试在设备上截取后缩小.
- JVM: `DebugAdapterWarningTest` (6), `DebugAdapterStringsTest` (3), `McpStopRecoveryTest` (8, 未改) 与 `org.autojs.autojs.app.tool.*`, `core.plugin.mcp.*` 共 50 个用例通过.

| 设备 | 用例 | 结论 | 关键值 |
| --- | --- | --- | --- |
| Xiaomi Pad 23046RP50C (968e9f18, Android 15, HyperOS, 中文) | `--case warning` (插件自己的警告, 未注入) | PASS | 开开关前等系统限制生效 0 s; 副标题 2 行 ("运行中, 端口 8347" / "后台活动受限"), toast 1 次; 说明对话框列出警告与 "保持运行" 说明, "打开 "设置"" 打开 `package:<插件>` 的应用信息; 关闭后无警告, 重新开启后警告再现, toast 仍为 1 次 |
| 同上 | `--case lift` (维护者把插件的电池用量设为 "无限制") | PASS | 维护者操作并返回 AutoJs6 后 125 s 内警告消失, 副标题 1 行, 监听仍在运行, 无新 toast |
| OnePlus OPD2413 (63751f63, Android 15, ColorOS, 英文) | `--case stopped` | PASS | 开关为开时 `am force-stop` 插件: 自动唤醒并重新连接 (端口 8347 -> 8347); 退避期内再次强行停止: "Force-stopped, activation required", 开关意图保留 (`isNormallyClosed` false); 点开关的引导对话框正文为强行停止说明, 按钮 "ACTIVATE" 与 "GO TO "SETTINGS"", 后者打开插件的应用信息 |

## 设备上发现的情况

- HyperOS 对新安装的插件约 1 分钟后设 `RUN_ANY_IN_BACKGROUND ignore`; 插件显示在屏幕上时改回 allow, 离开约 1 分钟后再设为 ignore. 插件只在监听启动时检查这一限制, 因此刚打开过插件界面就开启调试服务时插件不报告警告 (前三次运行即如此). 宿主据此在抽屉显示时与接管运行中的监听时自行读取该限制, 监听运行中读到受限而没有该警告时补上 (只提示一次); 仪器测试的真实模式先等限制生效 (最多 150 s) 再开开关, 以验证插件自己的报告.
- 开关为开时失败的测试会把开关意图留在设置里, 下一次 MainActivity 恢复时会尝试恢复它, 检查期间的切换被忽略; 测试准备阶段先清掉残留的意图.

## 截图

| 文件 | 内容 |
| --- | --- |
| `probe-host-guide-968e9f18-6641-20261117-warning-drawer.png` | 抽屉 "调试服务" 副标题第二行 "后台活动受限", toast "调试服务: 后台活动受限" |
| `probe-host-guide-968e9f18-6641-20261117-warning-dialog.png` | 点按该项的说明对话框: 警告, "保持运行" 说明, "打开 "设置"" |
| `probe-host-guide-968e9f18-6641-20261117-warning-settings.png` | "打开 "设置"" 打开的 3-Probe Debugger 应用信息 |
| `probe-host-guide-968e9f18-6641-20261117-lifted-drawer.png` | 解除限制后回到 AutoJs6: 副标题只剩 "运行中, 端口 8347" |
| `probe-host-guide-63751f63-6641-20261117-stopped-drawer.png` | 第二次强行停止后: "Force-stopped, activation required" |
| `probe-host-guide-63751f63-6641-20261117-stopped-guide.png` | 开关的引导对话框: 强行停止说明, "GO TO "SETTINGS"", "ACTIVATE" |
| `probe-host-guide-63751f63-6641-20261117-stopped-settings.png` | "GO TO "SETTINGS"" 打开的 3-Probe Debugger 应用信息 |

两台设备测前 pull 备份现装宿主 (6641, md5 c0af6dde / 91844af8), 测后装回并核对 md5 一致, 卸载本次安装的宿主测试包与 3-Probe Debugger debug 包, `/data/local/tmp` 无残留. 安装确认与平板的电池设置由维护者在设备上操作.

## Q173 A: TypeScript Engine 拒绝编译时的控制台首行与 toast (AVD_API_24)

3-Probe Debugger ROADMAP 附录 F Q173 A (维护者 2026-11-17 决定): TypeScript Engine 插件已安装并启用, 拒绝编译且给出原因时, 控制台首行与 toast 显示插件给的原因; 插件未安装或被禁用时仍用宿主原句 "TypeScript Compiler plugin is unavailable. Install or enable it in Plugin Center, then try again.". 错误码 `ERR_AUTOJS6_TYPESCRIPT_COMPILER_UNAVAILABLE` 留在 `Caused by:` 一行.

- 宿主: 隔离克隆构建 (提交 de0f183cd 的代码), debug 6.8.1 (6641), x86. 插件: TypeScript Engine 0.7.1 release x86 (versionCode 127, `app/releases/0.7.1/`).
- 设备: AVD_API_24 只读实例 (emulator-5622, `-read-only -no-snapshot -no-window`, 系统 WebView 为 com.android.chrome 69.0.3497.100, 英文), 用完即关.
- 驱动: TypeScript Engine 仓库的 `tools/check-device-ts-scripts.py --expect-old-webview` (只读使用), 之后读 logcat 的 `GlobalConsole` 与 `ScriptEngineService` 行.
- JVM: `TypeScriptCompilerUnavailableMessageTest` (4) 与 `org.autojs.autojs.core.plugin.typescript.*` 共 96 个用例, 0 失败 (1 个按设计跳过).

| 情形 | 结论 | 控制台首行 (`GlobalConsole` 的 `/E:` 行) 与 toast |
| --- | --- | --- |
| 插件已安装并启用, 系统 WebView 69 | PASS | "TypeScript compilation needs Android System WebView 119 or later; the current one is 69.0.3497.100 (com.android.chrome). Update Android System WebView or Chrome, then try again."; toast 同句; 脚本不运行; `Caused by:` 行为 `ERR_AUTOJS6_TYPESCRIPT_COMPILER_UNAVAILABLE: <同句>` |
| 卸载插件后再运行同一脚本 | PASS | 宿主原句 "TypeScript Compiler plugin is unavailable. Install or enable it in Plugin Center, then try again."; 同时弹出 "Plugin Required" 对话框 (未改) |

| 文件 | 内容 |
| --- | --- |
| `probe-host-guide-avd24-6641-20261117-q173-toast.png` | 插件已安装并启用时的 toast: 插件给出的 WebView 119 原因 |
