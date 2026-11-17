# P15 补充证据: "高级保护 (Android 17+)" 的摘要显示当前状态 (2026-11-18)

维护者 2026-11-18 要求: 把高级保护的状态 (如 "已关闭") 显示在该行的摘要, 便于直接看到实时状态. 这修订了 T53 的 "行没有摘要" (ROADMAP 第 7 节 T53 与 P15.4). 提交: `9ca4931f7` (代码与测试), `a2d111c30` (changelog 10 种语言改写).

## 做法

- `AdvancedProtectionNotice.statusText` 给出 "已开启 / 已关闭 / 无法读取" (沿用原有的三条文案, 不新增文案); 对话框的 `details` 用同一个函数, 仍是 "当前状态: X" + 空行 + 解释.
- `PluginSettingsFragment` 每次刷新摘要 (进入页面, `onResume`, 点击该行) 时重读状态; 页面处于 started 期间经 `AdvancedProtectionNotice.watch` (`AdvancedProtectionManager.registerAdvancedProtectionCallback`, 主线程执行器, 失败时为 null) 随系统状态更新, `onStop` 时注销. 只报告系统的全局状态 (R19).
- XML 里仍没有固定摘要, `PluginSettingsLayoutTest` 的对应用例改名为 `...WithoutStaticSummary`; 设备测试 `securityAppearsFor3AdaptA11yFromAndroid17Only` 改为断言摘要等于 `statusText`.

## 环境与结果

- 宿主 debug 6.8.1 (6642), x86_64, 隔离克隆构建 (基线 `f1b89a5f7`).
- 预置 `AVD_API_37.1_16K` (`-read-only`, emulator-5650, 用完即关), 系统高级保护为关闭, 3-Adapt A11y 已预装.

| 运行 | 结果 |
|---|---|
| `PluginSettingsPageDeviceTest` 整类, 中文浅色 | 10 / 10 通过 (32.3 s) |
| `securityAppearsFor3AdaptA11yFromAndroid17Only`, 中文深色 / 英文深色 / 英文浅色 | 各 1 / 1 通过 |
| 单测 `org.autojs.autojs.core.plugin.center.*` + `StaticReferenceGuardTest` | 80 类 439 例, 0 失败 |

摘要: 中文 "已关闭", 英文 "Off"; 对话框首行 "当前状态: 已关闭" / "Current status: Off".

## 截图

- `P15-avd37-6642-20261118-security-summary.png`: 上排为四种组合 (中 / 英, 亮 / 暗) 的页面, "安全" 分区一行的摘要为当前状态; 下排为点击后的对话框.
