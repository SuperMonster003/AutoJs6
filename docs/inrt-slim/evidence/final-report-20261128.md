# inrt-slim 最终报告 (P7.2, 2026-11-28)

对应 [ROADMAP](../ROADMAP.md) P7.2, 子会话 slim-p7-final (调度 local_592febd3). 主题 2026-11-14 立项, 2026-11-28 收口, roadmap 60 条全部完成. 本文给没有跟过这个主题的人看: 做了什么, 省了多少, 代价是什么, 以后怎么维持, 还剩什么. 本卡没有重新构建或测量: 体积数字都引自已入库的证据 (每处写明文件与节), 源集, 名单与清单的计数是在宿主 `25070be63` (本卡第一笔提交) 上用只读命令当场数的, 命令在第 9 节.

基点: 基线宿主 `7b2a899a4` (6.8.1, VERSION_BUILD 6642, 2026-11-18, P0); 第一步收口 `e88e7bd79` (P5 预配对, 2026-11-20); 第二步收口 `7ecb10dac` (P6.20, 2026-11-28). 宿主提交都只在本地.

## 0. 结论

- 做了什么: 打包应用的 APK 由模板插件在宿主 `inrt` 风味的模板 (`template.apk`) 上改写而成, 模板原先与 AutoJs6 共用 `app/src/main` 的全部代码, 资源与清单. 本主题分两步把只有 AutoJs6 用的部分移出模板:
  - 第一步 (P0 - P5, 11-14 - 11-20): 清单精简 (P1), R8 / D8 编译器改为打包选项 "运行时 DEX 编译" (P2), 打包选项 "保留语言" (P3), 宿主界面簇的代码, 资源与字符串移到 app 风味 (P4).
  - 第二步 (P6 - P7, 11-20 - 11-28): 宿主逻辑块逐块评估 (P6.1 - P6.8, P6.21) 与实施 (P6.9 - P6.27), 收口 (P6.20), 门禁常态化 (P7.1).
- 省了多少 (第 1 节): universal 模板 40,481,800 -> 23,108,143 字节 (-17,373,657, -42.9%), arm64-v8a 39,262,046 -> 21,888,393 (-17,373,653, -44.3%). 第一步 -11,500,964, 第二步 -5,872,693 (universal). 用户拿到的打包样例 (XQ-AT72, minimal, 默认选项) 第二步又小 5,884,032 字节 (-21.0%).
- 清单 (第 2 节): 136 -> 49 个组件, 名单外 78 -> 0. 打包应用不再出现在桌面小组件, Tasker 插件与 zip "打开方式" 列表里; 无障碍与通知监听服务可以在打包页取消声明.
- 代价 (第 4 节): 打包应用里不再提供的功能都有明确的报错 (`PACKAGED_APP_UNAVAILABLE` 等) 与替代办法, 没有静默失败; 运行时才出现的 class jar 要勾选 "运行时 DEX 编译" (约 +6.73 MB); 推送前检查多一次 inrt release 构建 (本机 3 - 18 分钟).
- 怎么维持 (第 5 节): 规则文档 [docs/dev/inrt-source-sets.md](../../dev/inrt-source-sets.md), 一条命令 `tools/size/inrt_gates.py` 跑全部门禁 (源码三道约 30 秒, 包门禁约 20 秒), 接在推送前检查与 CI (D76), 模板体积上限 100 KiB (D77).
- 还剩什么 (第 7 节): 6.8.1 发布候选出来后按 D33 重新配对 Runtime Kit 并复跑冒烟, CI 改动未在 GitHub 上实跑, 各仓库的提交都只在本地; changelog 与文档站有 5 处数字或说法停在第一步 (第 8 节).

## 1. 体积

口径 (两份汇总的第 2 节): 模板是宿主 inrtRelease 的 `template.apk` (`:app:generateRuntimeKit` 的 `inrt-v6.8.1-<abi>.apk`, 与 `:app:assembleInrtRelease` 的 universal 逐字节相同); 各卡在自己的基线上量, 卡与卡之间其他主题的提交不归入本主题; zip 内容按 4 KiB 对齐, 小于 4 KiB 的差别在总字节里可能看不出.

### 1.1 模板: 两步合计与分步

| 阶段 | 宿主 | universal | arm64-v8a | 与上一行之差 (universal) | 出处 |
| --- | --- | ---: | ---: | ---: | --- |
| 基线 (P0.1) | `7b2a899a4` | 40,481,800 | 39,262,046 | - | [size-summary-20261120.md](size-summary-20261120.md) 第 3 节 |
| 第一步收口 (P5) | `e88e7bd79` | 28,980,836 | 27,761,090 | -11,500,964 (-28.4%) | 同上第 1, 3 节 |
| 第二步收口 (P6.20) | `7ecb10dac` | 23,108,143 | 21,888,393 | -5,872,693 (-20.3%) | [size-summary-20261128.md](size-summary-20261128.md) 第 1, 3.1 节 |
| 合计 | | | | -17,373,657 (-42.9%; arm64 -17,373,653, -44.3%) | 同上第 1 节 |

- 第一步的分解 (universal, size-summary-20261120 第 1, 3 节): P1 + P2 -6,728,621 (其中 P2 不带 R8 约 -6.70 MB, P1 清单约 -0.03 MB), P4 界面簇 -5,061,309 (代码 -2.36 MB, 字符串 -2.20 MB, 资源 -0.51 MB), 其间其他提交 +288,966.
- 第二步的分解 (size-summary-20261128 第 3 节): 各实施条目实测合计 -6,006,009; P5 到 P6.9 起点之间其他提交 +13,528, P6.9 到 P6.20 之间其他提交 +119,788.
- P6.20 的其余 ABI 模板 (size-summary-20261128 第 3.1 节): armeabi-v7a 21,834,745, x86_64 21,904,171, x86 21,907,817, 只差原生库.

### 1.2 各条目: 实测与预测

第一步 (universal; 第一步的条目大多没有事前估算, 有的两项列在这里):

| 条目 | 实测 | 事前估算 | 说明 | 出处 |
| --- | ---: | ---: | --- | --- |
| P1 清单 (单独) | -29,052 | - | | size-summary-20261120 第 3 节 |
| P2.3 模板不带 R8 (单独) | -6,702,265 (6.39 MiB) | 约 -5.4 MiB (118%) | DEX 里 R8 部分的压缩比约 0.53, 高于估算用的平均值 0.39 | [p2.2-p2.5-p2.3](p2.2-p2.5-p2.3-runtime-without-r8-20261119.md) 第 19 行 |
| P4.3 界面代码搬迁 | -2,358,219 (2.25 MiB) | -1.18 MiB (191%) | 估算的换算系数偏低 (定义字节不含共享表), 不是多删了代码 | [p4.3-move](p4.3-move-20261120.md) 结论与第 5 节 |
| P4.4 资源随迁 | -505,698 | - | `res/` -358,044, arsc -71,068 | size-summary-20261120 第 3 节 |
| P4.5 字符串迁移 | -2,197,392 | - | arsc 5,332,692 -> 3,171,372 | 同上 |

第二步 (universal, 预测出自 `p6-eval-20261120.md` 第 9 / 11 节与 `p6.21-plugin-clients-20261121.md` 第 5 节, 卡内重算过的以卡内为准; 原表与说明在 size-summary-20261128 第 3 节):

| 条目 | 实测 | 预测 | 实测 / 预测 |
| --- | ---: | ---: | ---: |
| P6.9 + P6.10 (ZXing 与小库, `core.companion`) | -653,503 | -668,971 | 98% |
| P6.14 文件管理 | -349,024 | -334,410 | 104% |
| P6.17a wdullaer | -117,921 | -52,422 | 225% (预测只计 DEX, DEX 部分 -46,100 吻合, 其余是库资源) |
| P6.17b 历史 / 回收站界面 | -22,844 | -19,865 | 115% |
| P6.17c 设置导入与备份 | -33,188 | -49,326 | 67% |
| P6.11 打包页与签名 | -321,658 | -288,544 | 111% |
| P6.13 编译支持 | -607,104 | -697,981 | 87% (JVM 部分推迟到 P6.27, D58) |
| P6.12 + P6.23 Python / Lua / QuickJS / AutoJs4 | -330,664 | 约 -317,000 | 104% |
| P6.24 占位机制 (不搬类) | +24,572 | - | - |
| P6.27 JVM 源码引擎 | -203,395 | -178,226 | 114% |
| P6.15 + P6.16 + P6.22 插件中心, network, 离线文档等 | -1,579,398 | -1,421,152 | 111% |
| P6.25 六个脚本模块的后端 | -672,179 | -636,856 | 106% |
| P6.18 宿主残留 | -522,121 | -485,126 | 108% |
| P6.26 四个部分可用的模块 | -466,858 | -573,369 | 81% (预测是上限) |
| P6.19 `core.debug` | -150,724 | 约 -139,000 | 108% |
| 合计 | -6,006,009 | | |

多数条目在 98% - 115% 之间; 偏差大的四项 (P6.13, P6.17a, P6.18, P6.26) 的原因见 size-summary-20261128 第 1 节.

### 1.3 构成 (arm64-v8a, zip 内压缩字节)

出自 size-summary-20261128 第 4 节 (基线, P5 与 P6.20 三个模板报告的 `groups`):

| 组 | 基线 | P5 | P6.20 | 全程 |
| --- | ---: | ---: | ---: | ---: |
| DEX | 10 个, 27,297,396 | 8 个, 21,405,363 | 7 个, 16,578,441 | -10,718,955 |
| `resources/new_api_database.ser` (R8 的数据) | 3,068,142 | 无 | 无 | -3,068,142 |
| resources.arsc (不压缩) | 5,310,152 | 3,173,428 | 2,362,128 | -2,948,024 |
| res | 3021 个, 2,150,675 | 2690 个, 1,784,694 | 2512 个, 1,582,417 | -568,258 |
| `lib/arm64-v8a` | 411,853 | 411,849 | 411,851 | -2 |
| 清单 | 16,086 | 11,220 | 10,334 | -5,752 |
| 其余 (assets, 松散资源, META-INF) | 557,966 | 557,649 | 547,782 | -10,184 |
| zip 结构 (条目数, 文件头与目录) | 3801, 449,776 | 3465, 416,887 | 3260, 395,440 | -54,336 |
| APK | 39,262,046 | 27,761,090 | 21,888,393 | -17,373,653 |

- DEX 定义方法 405,861 -> 305,556 -> 245,841, 定义字节 41,668,218 -> 31,461,799 -> 24,591,256; `org.autojs.autojs` 的定义字节 16.52 -> 13.60 -> 8.97 原始 MiB; 官方插件 API 存根 `org.autojs.plugin` 1,604,888 -> 1,603,431 -> 662,321 (第二步把只被宿主用到的存根改成 `"appImplementation"`).
- 模板里不再有 R8 (`com.android.tools.r8`) 与 `new_api_database.ser` (roadmap 第 1.2 节的基线里 R8 合计约 5.40 MiB, 占 arm64 模板的 14.4%).
- resources.arsc: 宿主 10 种非默认语言合计可裁字节 3,475,267 -> 1,752,709 -> 1,121,486, 默认配置 710,372 (基线 897,238). P6.20 每种语言的可裁字节: ru 171,759, ar 139,286, ja 138,780, ko 130,232, es 125,484, fr 124,554, zh 88,554, zh-TW 80,401, zh-HK 75,025, en 47,411 (英文始终保留) ([size-p6.20-20261128.md](size-p6.20-20261128.md) "resources.arsc 按语言").

### 1.4 打包样例

模板插件在设备上打出的应用 (按设备 ABI 裁剪原生库, 只比较同一台设备, 同一变体, 同一选项):

| 设备 | 样例 | 基线 | P5 | P6.20 | 出处 |
| --- | --- | ---: | ---: | ---: | --- |
| G8441 (Android 9, arm64-v8a) | minimal, 默认选项 | 39,490,491 | 27,957,579 (-11,532,912, -29.2%) | 未测 | size-summary-20261120 第 4.1 节 |
| XQ-AT72 (Android 12, arm64-v8a) | minimal, 默认选项 | 未测 | 27,953,484 | 22,069,452 (-5,884,032, -21.0%) | size-summary-20261128 第 7 节 |
| XQ-AT72 | smoke, 默认选项 | 未测 | - | 22,311,690 | size-summary-20261128 第 7 节 |
| 只读 AVD_API_33 (x86_64) | minimal, 默认选项 | 未测 | 未测 | 22,085,815 | size-summary-20261128 第 7 节 |

- 默认选项的 minimal 比 arm64-v8a 模板大 181,059 字节, 主要是 V1 签名 (`META-INF` 的 MANIFEST.MF 与 CERT.SF; D16 保持 "V1 + V2").
- 立项时的副指标 (roadmap 第 1.2 节): Redmi API 33 的最小样例 39,482,299 字节.

### 1.5 打包页选项的效果

XQ-AT72, minimal 变体, 括号内为与同一时期默认选项之差 (size-summary-20261120 第 5 节, size-summary-20261128 第 7 节):

| 组合 | P5 | P6.20 |
| --- | ---: | ---: |
| 默认 (全部语言, 声明两个服务, 不带 DEX 编译器) | 27,953,484 | 22,069,452 |
| 不声明两个服务 | 27,953,482 (-2) | 22,069,449 (-3) |
| 只留 zh-Hans + en | 26,376,525 (-1,576,959) | 21,061,836 (-1,007,616) |
| 运行时 DEX 编译 | 34,687,663 (+6,734,179) | 28,803,629 (+6,734,177) |
| 最小选项 (只留 en, 不声明两个服务) | 26,224,972 (-1,728,512) | 20,971,724 (-1,097,728) |

- 运行时 DEX 编译 (D3, P2.4): 勾选时模板插件并入 Runtime Kit 附带的 R8 (`com.android.tools:r8:8.13.17`), 约 +6.73 MB, 两步之间没有变化. 不勾选时项目内的 jar 与 aar 在打包时已预编译为 DEX (P2.5, D18), 只有运行时才出现的 class jar 需要它 (D17).
- 保留语言 (D5, D10 默认全部保留): 宿主文字随界面与逻辑代码移出后, 每种语言剩下的文字少了: zh-Hans + en 省的字节 P1.5 时 (G8441) 3,191,226, P5 时 1,576,959, 现在 1,007,616.
- 系统服务 (D7): 删掉的两个服务节点被 4 KiB 对齐吸收, 总字节看不出差别; 这个选项的意义是不向系统声明服务, 不在体积.

## 2. 清单

- 历程 ([p1-manifest-20261119.md](p1-manifest-20261119.md) "清单", size-summary-20261128 第 5 节): 基线 136 个组件, 名单外 78 个 (A1 2, A2 4, A3 5, A5 1, B 66) -> P1.1 之后 116 个 -> P1.3 之后 50 个, 名单外 0 -> P6.9 移出 ZXing Android Embedded 之后 49 个 (带走 `CaptureActivity`).
- 移走的: 桌面小组件与配置页, Tasker / Locale 插件入口, zip 的打开方式 (`CompanionPackOpenActivity`), 快速设置磁贴, 宿主启动页与别名, 主界面与约 50 个宿主界面活动, 面向官方插件的宿主入口 (UI 预览服务, 插件设置 provider 等), 以及随 Tasker 库一起消失的 provider (roadmap 第 1.3 节, P1.1 / P1.3). 声明都在 app 风味清单 `app/src/app/AndroidManifest.xml`.
- 留下的 49 个, 按允许名单 `tools/size/inrt-manifest-allowlist.txt` 的段 (P6.20 的审计全部在名单内, p6.20 证据第 3 节):

| 类别 | 个数 | 组件 | 为什么留 |
| --- | ---: | --- | --- |
| 脚本 API 的后端 (research-04 C) | 22 | 脚本执行, 权限请求与 startForResult 活动, 悬浮窗, 前台服务, 音乐, 截图前台服务, Node 桥的 4 个服务与 2 个活动, 运行时 Web 媒体服务与 Web / Compose / 互操作活动, 设备 ID provider, 定时任务与开机接收器, 静态广播接收器 | 打包应用里的脚本照常用 (`floaty`, `images.requestScreenCapture`, `timers`, `events` 等) |
| 打包应用自己的入口 | 5 | `inrt.SplashActivity` (启动), `LogActivity`, `SettingsActivity`, 开机与升级接收器 | 打包应用的启动页, 日志页, 设置页 (D6 把 settings / console 映射到这里) |
| 条件声明 (D7) | 2 | 无障碍服务, 通知监听服务 | 由打包页 "系统服务" 的两个勾选项决定 (默认勾选), 取消时模板插件删掉声明 (P1.5 / P1.6) |
| 错误页 | 2 | `CrashReportActivity`, `ErrorDialogActivity` | P1.4 复核后保留 (`p1.4-component-review-20261118.md`) |
| 依赖库 | 18 | androidx (应用语言, FileProvider, startup, profileinstaller, Room), WorkManager 5 个, android-job 6 个, Paho MQTT 服务, Shizuku provider | 共用代码在用的库自带的组件 |

- 名单里还有第 50 行 ZXing 的 `CaptureActivity` (待审段): P6.9 之后不再声明, 审计只提示.
- 可选项: 打包页 "系统服务" 取消勾选后, 打包应用不出现在系统的无障碍设置与通知使用权列表里, 脚本用自动化操作 (auto, 选择器, 手势) 或通知事件时给出明确的错误 (宿主 6.8.1 changelog feature[33]). 旧项目 (project.json 没有这两个字段) 照常声明.

## 3. 代码归属

### 3.1 源集布局 (宿主 `25070be63`, 当场数)

app 模块有两个风味: `app` 是 AutoJs6, `inrt` 是打包应用的模板. 共用源集同时进两个风味; 只有 AutoJs6 用的放 app 风味的源集, 包名不变.

| 源集 | 进哪些变体 | 源文件 (.kt / .java) | 资源文件 (`res/`, 不含 `values*`) | `values*` 文件 | 默认语言 `values/` 的 `<string>` / `<plurals>` / `<string-array>` | 其他 |
| --- | --- | ---: | ---: | ---: | --- | --- |
| `main` | 两个风味 | 1990 | 1590 | 236 | 2699 / 11 / 1 | 清单, `assets` 17, `assets-app` 300, `assets-inrt` 4, `jniLibs` 5, `cpp` 4, `aidl` 2 |
| `app` | AutoJs6 | 1485 | 440 | 532 | 3502 / 18 / 50 | 清单 |
| `appDebug` | AutoJs6 debug | 8 | 2 | 0 | - | 清单 (探针与冒烟活动) |
| `appRelease` | AutoJs6 release | 2 | 0 | 0 | - | |
| `inrt` | 打包应用 | 2 | 0 | 0 | - | `FlavorRegistrations.kt` (什么也不注册), `RemoteDebugEntry.kt` |
| `inrtDebug` | 打包应用 debug | 1 | 0 | 0 | - | |
| `debug` | 两个风味的 debug | 11 | 2 | 1 | - | 清单 |
| `release` | 两个风味的 release | 1 | 0 | 0 | - | |
| `target37` | 目标 SDK 37 时的 app 风味 | 0 | 0 | 0 | - | 清单 (经 `androidComponents` 的变体 API 加入) |
| `test` (共用单测) | 两个风味 | 717 | - | - | - | `resources` 81 |
| `testApp` / `testAppDebug` / `testAppRelease` | AutoJs6 | 673 / 3 / 2 | - | - | - | |
| `testInrt` | 打包应用 | 7 | - | - | - | 打包应用行为的单测 (例如 `PackagedAppEnginesTest`, `DebugHooksPackagedAppTest`) |
| `androidTest` (共用设备测试) | 两个风味 | 239 | 6 | 2 | - | 清单, `assets` 54, `aidl` 2 |
| `androidTestApp` | AutoJs6 | 334 | - | - | - | |

- 字符串的 11 个语言目录在 `main` 与 `app` 两侧同步 (`app/src/app/res` 下 12 个 `values*` 目录 = 11 个语言目录 + `values-night`). 第一步 P4.5 搬走 2626 个资源 (11 个语言目录合计 27,897 个元素), 留下 3513 个 ([p4.5-string-move-20261120.md](p4.5-string-move-20261120.md) 结论); 第二步各卡用 `inrt_string_owner.py --apply` 随代码搬迁.
- 非测试源文件共 3500 个 (上表 main, app, appDebug, appRelease, inrt, inrtDebug, debug, release 相加), 其中只进 AutoJs6 的 app 风味源集 (app + appDebug + appRelease) 1495 个, 约 43%.

### 3.2 登记点

共用代码不直接引用 app 风味的类 (那样 AutoJs6 照常构建, 模板却编译不过), 而是经登记点: main 定义登记点, 默认值就是打包应用的行为; app 风味在 `src/app/java/org/autojs/autojs/FlavorRegistrations.kt` 的 `install` 里注册宿主实现 (`App` 在每个进程最先调用它), 主进程的启动工作放 `initializeMainProcess`, 启动维护放 `scheduleMaintenance`; inrt 风味的同名对象什么也不注册. 与 [inrt-source-sets.md](../../dev/inrt-source-sets.md) 第 3 节一致:

| 登记点 (main) | 管什么 | 宿主实现 | 来自 |
| --- | --- | --- | --- |
| `HostUi` | 打开宿主页面 (插件中心, 插件安装向导, 插件设置等) | `AppHostUi` | P4.2 (S2), P6.15 |
| `engine.HostEngines` | 只在宿主登记的脚本引擎 (Python, Lua, QuickJS, AutoJs4, JVM 源码) | `AppHostEngines` | P6.12, P6.27 |
| `engine.compile.CompileSupport` | 运行期编译: TypeScript 预处理, 远程 JVM 引擎, R8 加载, retrace | `HostCompileSupport` | P6.13 (D39) |
| `ApkBuilder.registerRemoteBuildBackend` | ApkBuilder 的远程构建后端 | `RemoteApkBuildBackend` | P6.11 (D38) |
| `engine.NodeBridgePluginModules` | Node / Bun 桥上 AutoJs6 专用插件的模块 (默认 `PACKAGED_APP`, 按模块应答带码错误) | `HostNodeBridgePluginModules` | P6.24 - P6.26 (D63, D65) |
| `engine.NodeBridgeOfflineDocs` | Node 桥用的离线文档插件 | `OfflineDocsNodeBridgeProvider` | P6.22 (D52) |
| `runtime.ScriptRuntimeHostServices` | 每个脚本运行时创建并关闭的服务工厂 (installer, gallery, terminal; 空槽位即打包应用) | `InstallerService` 等 | P6.24 / P6.25 (D62) |
| `runtime.api.modules.ScriptPluginBackends` | 部分可用模块的插件部分 (alarm, mediastudio, batchrename, agent) | `HostScriptPluginBackends` | P6.26 (D55) |
| `core.debug.DebugHooks` | 调试核心的 12 个钩子与不透明的 `ScriptDebugTarget` / `ScriptDebugRequest` / `ScriptDebuggee` | `DebugCoreHooks` | P6.19 (D48) |
| `runtime.api.ActivityShortForms` | `app.startActivity` 的活动简称 | `HostActivityShortForms` | P1.2 (D6) |
| `core.pref.data.SettingsDataCapture.registerShortcutReader` | 设置导出读快捷方式 | 见 `FlavorRegistrations.install` | P4.2 |
| `model.explorer.ExplorerRefreshNotifier` | "文件已变" 刷新通知 | 见 `FlavorRegistrations.install` | P6.14 (D36) |

新登记点的写法照 `CompileSupport` / `ScriptPluginBackends` / `DebugHooks`: `interface Delegate` 的默认方法就是打包应用的行为, `@JvmField val PACKAGED_APP`, `@Volatile` 的当前实现, `register(...)`.

### 3.3 名单文件 (都在 `tools/size/`, 规则见 inrt-source-sets.md 第 5 节)

| 文件 | 内容 | 当前条目 |
| --- | --- | ---: |
| `inrt-host-ui-cluster.txt` | 宿主专用的包与顶层类 (`[host-ui]` 等界面分组, 第二步的 `[host-logic]`), `!条目` 留在共用源集 | 506 行 (`[host-logic]` 406, `[host-ui]` 65, 其余 6 组 35; 其中 `!` 条目 131) |
| `inrt-excluded-packages.txt` | 打包应用不包含的库与插件 API 存根的 Java 包 | 38 |
| `inrt-manifest-allowlist.txt` | 模板允许声明的组件与 action, `if=` 条件声明 | 50 (声明 49 + 已不声明的 `CaptureActivity`) |
| `inrt-res-keep.txt` / `inrt-string-keep.txt` | 按名字使用, 门禁看不出引用的资源与字符串 | 13 / 11 |
| `inrt-size-budget.json` | 体积门禁的基线 (`7ecb10dac`, universal 去掉签名块 23,095,855 字节) 与上限 `limitBytes` 102,400 (D77) | - |
| `inrt-host-only-packages.txt` | research-03 口径的 35 个包 (另有 3 个可选组的包), 只给可达性报告复现基线的数字 | 38 |

### 3.4 留在模板里的宿主专用代码

可达性 (research-03 名单, size-summary-20261128 第 5 节): 顶层类 5412 -> 2932, 名单内的类 1561 个 (27,962 KiB, 32.3%) -> 179 个 (2,433 KiB, 5.5%); 179 个里可达 173 个, 不可达 6 个 (Room 按反射加载的 5 个 `_Impl` 与一个只有常量被内联的枚举), 不需要处理.

留下的 13 个包, 498,920 定义字节, 约 336 KB (size-summary-20261128 第 6 节; 每个包都低于单独搬迁约 100 KB 的成本线, 这条线来自第二步评估 `p6-eval-20261120.md`):

| 包 | 定义字节 | 约合 APK | 为什么留下 |
| --- | ---: | ---: | --- |
| `storage` | 94,120 | 63 KB | 定时任务与颜色历史用同一套数据库与降级保护; 其中 `storage.history` 64,937 字节随 D61 的清理调度留下, P6.26 之后打包应用里没有写回收站与版本历史的入口, 维护者确认不为约 44 KB 再搬 (D75) |
| `ui.floating` | 91,557 | 62 KB | 打包应用保留布局检查 (D9; "生成代码" 已按 D23 移出), 其余是它用的悬浮窗基类 |
| `model.explorer` | 89,978 | 61 KB | 特权文件读写 (Shizuku / Root) 与文件管理收藏 / 最近列表的设置数据, 被 `files` 模块与设置数据捕获引用 (D36) |
| `core.plugin.center` | 68,474 | 46 KB | 打包应用里脚本也要发现, 启用, 信任已安装的插件 (D35) |
| `theme.app` | 41,906 | 28 KB | `colors` 模块, 颜色库与设置数据捕获引用 |
| `ui.edit` | 34,971 | 24 KB | 编码识别与编辑器设置键 |
| `apkbuilder` | 24,668 | 17 KB | `ApkBuilder` 门面, 在打包应用里回答 `APK_BUILDER` (D38) |
| `core.plugin.dex` | 22,574 | 15 KB | 本地 D8 的判定与 "运行时 DEX 编译" 附加件的入口 (P2.7, D39) |
| `ui.main` | 13,802 | 9 KB | 权限项辅助类 (`permission.*` 与 `app.tool.*` 共用) |
| `external.shortcut` | 9,177 | 6 KB | 设置数据的快捷方式编解码 |
| `ui.explorer` | 5,761 | 4 KB | 设置键 `core.pref.keys.ExplorerKeys` |
| `core.plugin.typescript` | 1,323 | 1 KB | `CompileSupport` 与执行入口判断 TypeScript 源 (P6.13) |
| `ui.settings` | 609 | 0.4 KB | 控制台与内存诊断 |

名单之外按决定留下的: python 运行时存根 `org.autojs.plugin.python.runtime.api` 99,237 定义字节 (D57, 共用的 Python 启动策略在运行时用到它的枚举与校验类), `core.plugin.python` 2 个小类, `core.debug` 的登记点与三个空接口 3,926 字节 (D48).

## 4. 打包应用里不再提供的功能

原则 (D9, D49): 除下面明示的变化外, 文档记载的脚本 API 在打包应用里行为不变; 不再提供的功能不允许静默失败. 脚本看到的有四种:

1. `PackagedAppUnavailableException` (`runtime.exception.PackagedAppUnavailable`, P6.10): 消息为 "<功能>: 只在 AutoJs6 中可用, 打包应用不支持." (英文 "<feature>: only available in AutoJs6, not in packaged applications.") 加替代办法, 文案 11 个语言目录. 当前 7 项 (`PackagedAppFeature`): `APK_BUILDER`, `PYTHON`, `LUA`, `QUICKJS`, `JVM_SOURCE`, `TYPESCRIPT_COMPILATION`, `R8_COMPILER`.
2. 模块原有的错误类型加错误码 `PACKAGED_APP_UNAVAILABLE` (D56): 整个搬走的模块在 `ScriptModulePlaceholders` 里有占位 (D54: 状态查询返回固定值, 其余成员失败, `*Async` 以带码的错误拒绝); Node / Bun 一侧由 `NodeBridgePluginModules` 的默认值应答, 门面把状态查询映射成 `false` / `"unavailable"` / `[]` (D65). 装没装对应插件结果一致.
3. Java 库的说明 (`PluginJavaPackageCatalog.HOST_ONLY`, D43 / D44): 脚本用到打包应用不含的库的类而出错时, 错误消息之后一行说明该库只在 AutoJs6 中可用 (ZXing 另附替代办法). 当前 16 个包前缀, 13 个库: ZXing, ZXing Android Embedded, LicensesDialog, JDeferred, ColorPicker, AnimatedSvgView, Material Date Time Picker, apksig, ApkSigner keystore reader, Markwon, Prism4j, CommonMark, Retrofit.
4. 按文档返回 "不可用" 的状态值 (例如 `debugging.isAttached` 永远为 false).

逐项 (第二步的 "实测" 与用例出自 [p6.20-20261128.md](p6.20-20261128.md) 第 4 节, 在只读 AVD_API_33 与 XQ-AT72 上全部通过; 冒烟项在 `tools/inrt-slim/smoke/project/main.js`, 探针在 `tools/inrt-slim/packaged-modules` 与 `tools/inrt-slim/plugin-clients`):

| 条目 (决定) | 不再提供的 | 脚本看到什么 | 替代办法 | 用例 |
| --- | --- | --- | --- | --- |
| P1.2 (D6) | `app.startActivity` / `startDualActivity` / 通知 intent 的宿主页面简称 (homepage, documentation, about, build 等) | 含该简称的错误; settings / preferences / pref 打开打包应用自己的设置页, console / log 打开它的日志页 | - | 冒烟 `startActivityHostOnly` / `startActivitySettings` (`--packaged-short-forms`) |
| P1.5 (D7) | 打包页取消 "系统服务" 时的无障碍 / 通知监听 | 自动化操作或通知事件给出明确的错误 | 打包时勾选 (默认) | 冒烟矩阵的 services-off 组合 (服务项换成 `accessibilityUndeclared`, `accessibilitySelectorUndeclared`, `notificationListenerUndeclared`) |
| P2 (D3, D17) | 运行时才出现的 class jar (不带 D8 时) | 提示错误, 指向 "运行时 DEX 编译" 或把 jar 放进项目 | 勾选 "运行时 DEX 编译", 或把 jar / aar 放进项目 (打包时预编译, D18) | 冒烟 `loadJarRuntime`, `loadJarWithClasspath` |
| P4.1 (D23) | 布局分析的 "生成代码" | 菜单里没有这一项, 布局分析的其余功能不变 | 在 AutoJs6 里生成 | P4.1 / P4.2 证据第 7 节 |
| P4, P6 (D4) | 移出的宿主类 (`Packages.*` 按类名访问) | 得到 Java 包对象而不是类 (文档站 qa "打包应用中没有的 AutoJs6 页面与类") | - | 可达性门禁 |
| P6.9 (D43, D44, D47) | ZXing, ZXing Android Embedded 与 4 个小库; `core.companion` (伴生包, 内部类) | HOST_ONLY 说明 (ZXing 附替代办法) | 项目自带 `com.google.zxing:core` 的 jar, `runtime.loadJar` 后照文档示例生成二维码 | 冒烟 `hostOnlyPackages`, `zxing` (`--zxing-jar`, D51); inrt 单测 `PackagedAppHostOnlyPackagesTest` |
| P6.11 (D38) | `ApkBuilder` 的 prepare / build / sign / commitProjectConfigIfNeeded / cleanWorkspace; apksig | 每一步 `APK_BUILDER` (`finish()` 不抛); apksig 的 HOST_ONLY 说明 | 在 AutoJs6 里打包 | 冒烟 `apkBuilderUnavailable`, `hostOnlyPackages`; inrt 单测 `ApkBuilderPackagedAppTest` |
| P6.12 (D40) | `.py` 文件与 Python 项目 | 启动源上同步抛出 `PYTHON` | - | 冒烟 `pythonUnavailable`; inrt 单测 `PackagedAppEnginesTest` |
| P6.13 (D39) | 运行时编译 TypeScript (`.ts` 文件); `runtime.loadJarWithR8` / `runtime.retraceR8Stack` | `TYPESCRIPT_COMPILATION` 加 "打包时编译"; `R8_COMPILER` 加 "把 jar 放进项目" | 项目内的 TypeScript 在打包时编译为 JavaScript; jar 放进项目由 `runtime.loadJar` 加载 | 冒烟 `typeScriptRuntimeUnavailable`, `r8Unavailable`, typescript 变体 (AVD_API_37.1_16K, D60); inrt 单测 `CompileSupportPackagedAppTest` |
| P6.14, P6.17 (D36, D37, D45, D46) | 文件管理, 版本历史与回收站页面, 设置的导入与备份; Material Date Time Picker | 页面在打包应用里本来没有入口; wdullaer 的 HOST_ONLY 说明 | - | 冒烟 `hostOnlyPackages`; 宿主侧 `host_pages_check.py --suite host-files` |
| P6.15, P6.16, P6.22 (D35, D52) | 插件中心页面, 版本更新检查, MCP Server / 3-Color Picker / Offline Docs 的接入, Markwon / Prism4j / CommonMark / Retrofit | 缺插件的错误照常抛出, 只是不再显示去插件中心的链接; 库的 HOST_ONLY 说明 | 运行时需要的插件照常使用 (例如 3-Paper PDF) | 冒烟 `hostOnlyPackages`; p621 / p625 探针; inrt 单测 `PackagedAppOfflineDocsTest` |
| P6.18 (D41, D73) | 搬走的宿主内部类 | 找不到类 (不是脚本 API) | - | 可达性门禁 |
| P6.19 (D48) | 调试 (`debugging` 模块的附加) | `isAttached` 为 false, `waitForAttach()` 立即返回 false, `waitForAttach(t)` 等满 t 后 false, `breakpoint` 无操作 | 在 AutoJs6 里调试 | 冒烟 `debuggingInert`; inrt 单测 `DebugHooksPackagedAppTest` |
| P6.23 (D53) | `.lua` 文件, 带 `"quickjs";` 指令的脚本; AutoJs4 Runtime 的接入 (它本来只在 AutoJs6 的编辑器里运行, 文档写明不用于打包) | `LUA` / `QUICKJS` (`engines.on('exception')` 照常收到); 主脚本是 QuickJS 的项目打包时就被拒 | - | 冒烟 `luaUnavailable`, `quickjsUnavailable`; p621 `CONSOLE_EXPECT` |
| P6.24, P6.25 (D54, D62 - D65) | camera, gallery, terminal, yolo, installer, plugins.tools 六个模块 | 状态查询 `isAvailable` 一类为 false, `terminal.state` 为 `"unavailable"`, `installer.status` 为 `{ available: false, reason }`, `installer.authorizer.available` 与 `plugins.tools.list` / `providers` 为 `[]`; 其余成员以模块原有的错误类型 + `PACKAGED_APP_UNAVAILABLE` 失败 (Node / Bun 同码) | 在 AutoJs6 里使用 | Rhino 探针 p625 61 / 61, Node 27 / 27, Bun 27 / 27; 单测 `ScriptModulePlaceholdersTest` |
| P6.26 (D55, D66 - D72) | alarms, video / audio, `files.batchRename`, `ai.agent` 需要插件的部分 | 能用的部分照常 (`alarms.system`, `video.record` / `audio.record`, Node / Bun 的 Agent 委托); 状态查询答 false / null / 0 / detached 状态对象; batchRename 历史成员常量应答 (history `[]`, undo `UNDO_UNAVAILABLE`); 其余 `PACKAGED_APP_UNAVAILABLE` (Node / Bun 的 batchRename 为 `ERR_AUTOJS6_BATCH_RENAME_PACKAGED_APP_UNAVAILABLE`) | 在 AutoJs6 里使用 | Rhino 探针 p626 66 / 66, Node 23 / 23, Bun 23 / 23 |
| P6.27 (D58) | `.java` / `.kt` 文件 (JVM 源码引擎) | `JVM_SOURCE` | - | 冒烟 `jvmSourceUnavailable` (`--jvm-source`) |

- 覆盖的结论 (p6.20 第 4 节): 每个脚本可见的入口要么抛出带 feature 或错误码的错误, 要么按文档返回 "不可用" 的状态值, 没有静默失败. 不是脚本入口的 (内部类, 宿主页面的登记点, 只给 MCP Server 的桥方法) 在该表里注明.
- 没有上设备的两项 (p6.20 第 7 节): Python 项目 (只有 inrt 单测), 主脚本是 QuickJS 的项目 (打包时就被拒).

## 5. 门禁

规则与输出见 [inrt-source-sets.md](../../dev/inrt-source-sets.md) 第 6 节, 盘点, 接入, 正常与反例见 [p7.1-20261128.md](p7.1-20261128.md). 一条命令: `py -3.12 -I tools/size/inrt_gates.py source` (只读源码) / `package` (先构建 inrt release) / `all` / `affected` (判断改动是否只有文档).

| 门禁 | 拦什么 | 前置 | 耗时 (本机) |
| --- | --- | --- | --- |
| `inrt_move_list.py --gate` | 名单内的文件在共用源集; 共用测试用到 app 风味的声明; 共用代码用到只有 app 风味声明的类或函数 (P7.1 新增: AutoJs6 能构建, 模板编译不过的那一类) | 无 | 4 - 7 秒 |
| `inrt_string_owner.py --check` | 只被 app 风味用到的字符串在 `src/main/res`; 共用侧用到只在 `src/app/res` 声明的字符串 | 无 | 13 - 16 秒 |
| `inrt_res_owner.py --gate` | 同上, 对 layout / drawable / xml 等资源 | 无 | 9 秒 |
| `inrt_reach_report.py --assert-no-refs` / `--assert-no-package-refs` | 编进模板的类引用宿主名单内的类 (含 ViewBinding), 或引用 `inrt-excluded-packages.txt` 的包 (release 不开 minify, 这类引用只会在运行时失败) | inrt release 的编译产物 (`BUILD_GATE_LOCAL=1`) | 两道合计 8 秒 |
| `inrt_manifest_audit.py` | 模板清单里有允许名单之外的组件或 action | 模板 APK, apkanalyzer | 2 秒 |
| `inrt_size_gate.py` | universal 模板去掉签名块后比基线大出 `limitBytes` (102,400, D77) 以上; 超限时列出 zip 分组, DEX 包 (新包标明), res 类型与 arsc 语言的增长 | 模板 APK | 8 秒 |

- 接在哪里 (D76, p7.1 第 2 节): 推送前检查 (`D:/idea-projects/prepush_check.py`, 不在宿主仓库) 在宿主上每次跑工具自测 `tools/size/test_inrt_tools.py` (32 个用例) 与 `source`; 不带 `--no-gradle` 时在单测之后另起一条命令构建 `:app:assembleInrtRelease -x :app:lintVitalAnalyzeInrtRelease` (本机增量约 3 分钟, 新克隆冷构建 10 - 18 分钟) 再跑 `package`, 自上游以来只有文档改动时跳过. CI `.github/workflows/android.yml`: 作业 `inrt-source-gates` 跑自测与 `source`, `build` 作业在现有构建之后跑 `package` (约 20 秒, 不再构建).
- 失败时怎么改: 每道门禁先列出问题 (文件, 引用, 组件或增长表), 再打印 `how to fix` 与 `zh-CN 改法` 两段 (`tools/size/inrt_gate_hints.py`): 放到哪个源集, 经哪个登记点接入, 用哪条 `--apply`. 体积超限时先修误入共用源集的宿主代码, 库或资源; 有意的增长在同一个提交里运行 `inrt_size_gate.py --update --source "..."` 更新基线, 提交说明写明原因; 上限只由维护者调整.
- 验证 (p7.1 第 4 - 6 节): 正常 6 / 6 通过; 快速反例 7 个 (C1 - C5 与 C2b, C4b: 名单类进 main, 共用代码与共用测试引用 app 风味, 字符串与资源放错侧) 与一次包反例 (名单类进 main, ZXing 改 `implementation` 并被引用, main 清单加组件; 体积 +287,216, 超过上限) 全部被拦且带改法. 宿主推送前检查实跑新增的四行都通过.
- 本卡复跑 (2026-11-28, 共用工作区, 改了 `inrt-size-budget.json` 的说明之后): `test_inrt_tools.py` 32 个通过, `inrt_gates.py source` 3 / 3.

## 6. 决定索引

D1 - D77 按主题分组, 每项一行; 完整含义在 roadmap 第 2 节, 选择题记录在附录 A. 维护者选的非推荐项标 "(非推荐项)", 共 6 项: D23, D27, D51, D55, D56, D62 (不要建议改回).

立项, 节奏与排期:

| 编号 | 决定 |
| --- | --- |
| D1 | 分两步, 不卡 6.8.1: 第一步 (P0 - P5) 随 6.8.1 的模板, 第二步 (P6 - P7) 跟随之后的版本 |
| D13 | 模板插件这一版为 1.3.0, 插件侧条目并入同一版本 |
| D22 | P4 先于 ui-theme 批次 2 |
| D29 | P4.3 搬迁不约固定时段, 维护者说 "现在搬" 再发卡 |
| D30 | 第二步评估卡按原排期在 P5 之后发 |
| D33 | P5.1 / P5.2 用当前 HEAD 预配对, 发布候选出来后重新生成 Runtime Kit 并复跑冒烟 |
| D50 | P6 实施条目与分批顺序 |
| D68 | P6.26 与 P6.25 重叠的部分等 P6.25 落地后再做 |
| D74 | P6.19 不再等 3-Probe P10.3, 与 3-probe 在途会话协调 |

原则与范围:

| 编号 | 决定 |
| --- | --- |
| D2 | release 不开 minify, 靠把宿主专用代码移到 app 风味, inrt 编译通过即为不再引用 |
| D4 | 先移零引用与低耦合的, 高耦合的逐块评估; 移出的类不能再被脚本用 `Packages.*` 访问 |
| D9 | 脚本表面的底线: 除明示的变化外文档记载的 API 不变; 图标集, AOSP 动画集, kotlin-reflect, `libc++_shared.so` 不动 |
| D15 | research-04 之后新增的组件与包归入 P1.1 / P1.3 / P4.1 / P6.8 |
| D25 | P4.2 下沉的小类就近放到非簇包, 名字不变 |
| D26 | 打包应用里 `HostUi.PACKAGED_APP` 的可见差异保持现状 |

清单与系统入口:

| 编号 | 决定 |
| --- | --- |
| D6 | `app.startActivity` 的 settings / console 一类映射到打包应用自己的页面, 宿主页面简称报错 |
| D7 | 无障碍与通知监听服务改为打包页勾选项, 默认勾选 |
| D16 | 默认签名方案保持 "V1 + V2" |

R8 与 DEX:

| 编号 | 决定 |
| --- | --- |
| D3 | 模板默认不带 R8 / D8, 打包时预编译项目 jar, 打包页 "运行时 DEX 编译" 勾选项 |
| D11 | 预检发现 `loadJar` / `loadAar` / `loadDex` 而未勾选时只提示 |
| D12 | 有 R8 时生成类也先走旧版 dx, D8 只作回退 |
| D17 | 不带 D8 时运行时出现的 class jar 直接提示, 不试旧版 dx |
| D18 | 项目内的 AAR 打包时预处理为 DEX `classes.jar` |
| D21 | 选中运行时 DEX 编译而模板插件没有附加件时原样打包并写进 warnings |

语言:

| 编号 | 决定 |
| --- | --- |
| D5 | 打包页 "保留语言" 选项, 宿主专用字符串随代码移到 app 风味 |
| D10 | "保留语言" 默认全部保留 |
| D14 | `locales` 里模板没有的语言忽略并在 warnings 列出 |
| D20 | "保留语言" 对话框的说明缩成一句, 每种语言的体积只写在文档里 |
| D28 | RTL 系统语言下设置页分类标题跟随布局方向 |

打包页与构建结果:

| 编号 | 决定 |
| --- | --- |
| D19 | 三个新选项排在 "支持库" 之后的 "打包内容" 一段 |
| D27 | 构建结果用结构化字段表达 D14 / D21 的两种情况, 宿主按字段显示译文 (非推荐项) |
| D31 | 脚本 API `ApkBuilder` 不扩大, 不给出 D14 / D21 的两项 |

第一步的宿主界面簇:

| 编号 | 决定 |
| --- | --- |
| D8 | 界面簇整簇移到 app 风味: 先切簇外引用点, 再一次性搬迁 |
| D23 | 布局分析的 "生成代码" 整个并入界面簇, 打包应用不再提供 (非推荐项) |
| D24 | `core.companion.unattended` 与 `CompanionPackProvider` 随 `ui.companion` 并入簇 |

打包应用的既有缺陷:

| 编号 | 决定 |
| --- | --- |
| D32 | 共享存储申请对话框的崩溃 (Q64) 另开卡修 (对话框用 AppCompat 主题包装的上下文) |
| D34 | 共享存储申请对话框的说明按 API 级别分开 (Q69) |

第二步: 搬什么, 留什么:

| 编号 | 决定 |
| --- | --- |
| D35 | 插件中心: 公共逻辑 26 类留 main, 其余连同 network 与 markwon 等库搬 |
| D36 | 文件管理全部搬, 刷新通知改通知接口, Privileged 文件引擎留 main |
| D37 | 回收站核心留 main, 只搬历史 / 回收站界面 |
| D38 | `ApkBuilder` 改门面并明确报错, 33 类与 apksig 搬 |
| D39 | 编译链经 "编译支持" 登记点整体搬, 本地 D8 与旧版 dx 留 main |
| D40 | Python 通道搬, 运行 `.py` 明确报错 |
| D41 | inrt 不可达的宿主残留逐个核对后搬 |
| D42 | 无打包通道的 16 个插件客户端另开评估卡 P6.21 |
| D43 | 零引用小库改 `appImplementation` 并登记明确报错 |
| D44 | ZXing core 与 journeyapps 移出, 文档写明替代办法 |
| D45 | wdullaer 随两个重载搬, android-job 暂留 main |
| D46 | `core.pref` 只搬导入 / 备份 / 自动备份, 键族不动 |
| D47 | `core.companion` 现在就搬, 并入 P6.9 |
| D48 | `core.debug`: main 留不透明类型与钩子接口, 其余搬 (P6.19) |
| D52 | 宿主专用的 mcp, screencolorpicker, docs 客户端并入 P6.15 |
| D53 | Lua, QuickJS, AutoJs4 的引擎客户端与 Python 同法搬 |
| D54 | camera 等六个脚本模块先加占位机制与桥登记点, 再整体搬 |
| D55 | alarm, mediastudio, batchrename, agent 拆分后搬插件部分, 能用的部分行为不变 (非推荐项) |
| D57 | python 存根留 main `implementation` |
| D58 | JVM 源码引擎单开小卡搬 (P6.27) |
| D59 | 搬走的客户端在 main 清单里的宿主专用 `<queries>` 随 P6.15 移到 app 清单 |
| D61 | 4 个过期清理类留 main |
| D62 | installer / gallery / terminal 三个服务用风味登记的服务工厂, 创建时序不变 (非推荐项) |
| D63 | Node / Bun 桥适配器随 P6.25 搬到 app 风味 |
| D69 | P6.26 四项全搬 |
| D73 | 两个风味都不用的 79 个类随残留搬到 app 风味保留, 不删 |
| D75 | `storage.history` (约 44 KB) 留在模板里, 不为它再开卡 |

报错与占位:

| 编号 | 决定 |
| --- | --- |
| D49 | main 加统一的 "打包应用不可用" 异常与消息, Java 包登记表加 "打包应用不包含" 变体 |
| D51 | ZXing 替代办法补一轮打包应用冒烟, 文档不动 (非推荐项) |
| D56 | 打包应用里这些插件模块用原错误类型加新码 `PACKAGED_APP_UNAVAILABLE` (非推荐项) |
| D64 | `installer.status` 返回 `{ available: false, reason }`, `plugins.tools.providers` 与 `installer.authorizer.available` 返回 `[]` |
| D65 | Node / Bun 桥的默认值对每个方法应答带码错误, 门面把状态查询映射成占位值 |
| D66 | batchrename 的历史成员在打包应用里常量应答, 日志与执行器整包搬 |
| D67 | `ai.agent.status()` 返回 detached 状态对象并带 `errorCode: "PACKAGED_APP_UNAVAILABLE"` |
| D70 | `alarms` 的 `isAvailable` / `currentEvent` / `off` 应答, 其余抛错 |
| D71 | `video` / `audio` 的 `record` 照常, `isAvailable` / `cancelAll` 应答, 其余抛错 |
| D72 | Node / Bun 的 `files.batchRename` 用宿主共用的打包应用版桥, 历史成员与 Rhino 一致 |

测试与门禁:

| 编号 | 决定 |
| --- | --- |
| D60 | TypeScript 相关的设备测试在 `AVD_API_37.1_16K` 上跑 (AVD_API_33 的 WebView 是 109) |
| D76 | 要先构建 inrt release 的包门禁放在推送前检查与 CI 两处 |
| D77 | 模板体积上限 `limitBytes` = 102,400 (100 KiB) |

## 7. 遗留与后续 (不属于本主题, 或在等外部条件)

1. 6.8.1 发布候选与 Runtime Kit (D33, [apk-size-maintainer-checklist.md](../../dev/apk-size-maintainer-checklist.md) 第 5 节第 1, 2 条): 宿主还没有发布候选. 出来之后用它重新生成 Runtime Kit, 跑 `inrt_gates.py package` 与发版体积报告 (`--compare` 用 `size-p6.20-20261128.json`), 模板插件更新 `runtime-kit/` 并构建, 至少一台设备复跑冒烟与三语言检查, 然后发布 Runtime Kit 到 AutoJs6-Runtime-Kits, 模板插件发版, 宿主推送 (roadmap 附录 B "维护者待办"). 模板插件现在配对的还是第一步的 Runtime Kit (插件 `f42fd07`, 宿主 `e88e7bd79`), 第二步的模板要靠这一步才进插件.
2. CI 的改动未在 GitHub 上实跑 (p7.1 第 6 节): `android.yml` 的作业 `inrt-source-gates` 与 `build` 作业的 package 一步只用本地等价命令与 WSL 验证过; 第一次 CI 运行的体积行会给出 CI 构建与本机构建的差值 (签名块已扣除, 其余预期相同).
3. 宿主里还有 9 处写着 R8 编译组件的版本 8.13.17 ([p6.18-20261127.md](p6.18-20261127.md) 第 11 节), 由负责 R8 编译组件的卡核对是否随插件升级: `DexCompilerLocalD8Plan.COMPILER_IDENTITY` (`DexCompilerLocalD8Plan.kt:42`), `R8CompilerRealProviderLifecycleAndroidTest.kt:387`, `RemoteJvmSourceHostTest.kt:1815` / `1821` / `1837` / `1843`, `R8CompilerHostControlPlaneTest.kt:48`, `R8CompilerHostFixtures.kt:80`, `R8CompilerProtocolGateTest.kt:24`.
4. 只读 AVD_API_33 的 Android System WebView 是 109, 低于 TypeScript 编译插件要求的 119, `DebugTypeScriptLaunchDeviceTest` 的 3 个用例与 3-Probe 的两项 TypeScript 往返在它上面失败 (环境, 起点同样; [p6.19-20261127.md](p6.19-20261127.md) 第 7 节). TypeScript 相关的设备测试按 D60 在 AVD_API_37.1_16K 上跑.
5. 已知积压的单测失败 (不属于本主题, p6.20 第 5 节): app 风味 `ScriptModuleArityTest.checksInTheSourceAgreeWithTheDeclaredCounts` (camera 四项) 与连带的 `PickResultTypeInitOrderTest`; inrt 风味 `PluginModuleDifferentialTest.notInstalled` 与 `LuaRestartRoutingTest`; 两个风味的 `StaticReferenceGuardTest` 两例 (multi-column 主题的 `ExplorerSelectionToolbarController.navigationBarOwners` 没有登记). 计时用例 `AidlPluginHostAbandoningLateTest` 只在工作机上失败, 本机复核通过.
6. 只在本地的提交 (都没有推送; 2026-11-28 用 `git log <上游>..HEAD` 核对, 命令见第 9 节):

| 仓库 | 提交 | 内容 |
| --- | --- | --- |
| 宿主 AutoJs6 | 提交说明含 inrt-slim 的 162 笔 (从 `f2bc2cea2` 2026-11-14 到本卡第一笔 `25070be63`; 本卡第二笔之后为 163), 宿主相对 `public/master` 共 1,024 笔未推送 | 全部条目 |
| AutoJs6-Plugin-APK-Builder-Template | `1e27fab`, `781e68b`, `3650174`, `917294e`, `671ef51`, `e5cd956`, `f42fd07` | 1.3.0: 保留语言, 不声明服务, 运行时 DEX 编译附加件, 结构化结果字段, 预配对 |
| AutoJs6-Plugin-NodeJs-Runtime | `f30f337f`, `7ad6dbfc` | 打包应用里六个模块与四个部分可用模块的门面 (D65) |
| AutoJs6-Plugin-Bun-Runtime | `1c92726`, `c488cdc`, `af7145d` | 同上 |
| AutoJs6-Documentation | 内容提交 `9a28a4d7`, `d7ba8cc5`, `860e7432`, `07665081`, `320bd527`, `bbf9f409`, `62575885`, `0581860e`, `bbb6fd43`, `2e81f4a5`, `343faf58`, `a3d1a317`, `9b7697e7`, `d696a4ef`, 每笔之后各有离线同步的重新生成与 versionCode 提交 (最后是 `63b242d9`, versionCode 279) | 打包应用的活动简称, 打包内容一节, 不包含的库, 各模块与运行时的 "打包应用" 说明, qa |
| AutoJs6-Plugin-Offline-Docs | `7a6c7fd`, `6ab4901`, `7b71c65`, `e7e3aee`, `caa9e59`, `50cc2bc`, `bcf90be`, `51a0cee`, `7de8e1c`, `aa9444e`, `79d7dc8`, `2e89d6e` | 打包上面各次重新生成的页面 |
| AutoJs6-TypeScript-Declarations | `6c2cc24`, `e177408` | `Intent.ShortForm.Activity` 的打包应用说明, `app.intentToShell` 示例 |
| AutoJs6-Plugin-Ace-Editor | `6ca137e`, `33b8ce3` | 同上 (补全数据) |

7. P6.20 没有覆盖的项 (p6.20 第 7 节): XQ-AT72 上没有跑 host-ui / host-center / host-files 三个宿主套件 (会改维护者真机上的宿主数据) 与 Node.js / Bun 探针; "装上模块插件" 的第二轮探针没有跑; P5.2 的其余 5 台设备没有重跑矩阵.
8. 低于成本线, 没有计划做的: 留 main 的 ViewBinding 生成类 23 个 (10,617 字节) 可以用 `tools:viewBindingIgnore` 省掉 (p6.18 第 11 节); `storage.history` 约 44 KB (D75); python 存根 99,237 定义字节 (D57).
9. changelog 与文档站里停在第一步的数字或说法 5 处, 见第 8 节 "发现" (2026-11-28 已更正 F1 - F3 与 F5, 剩 F4 随第 1 条重新配对时补写).

## 8. changelog 核对 (只读)

核对范围是本主题面向用户的条目: 打包应用的体积, 打包页的新选项, 打包应用里不再提供的功能. 各仓库的 10 种语言 (ar, en, es, fr, ja, ko, ru, zh-Hans, zh-Hant-HK, zh-Hant-TW) 条目数逐一相同; 本主题的每一条在各语言的同一位置, 用语言无关的标记 (数字, 版本号, API 名, 错误码) 逐条比对都一致. 宿主 `generate_markdown.py --check` 为 `MARKDOWN_OK languages=10 artifacts=22`.

| 仓库与版本 | 条目 (`.changelog/lang_*.json` 的 `$data` 下标) | 内容 |
| --- | --- | --- |
| 宿主 v6.8.1 (feature 67 / fix 81 / improvement 93 条) | feature[32] | 打包页 "保留语言" |
| | feature[33] | 打包页 "系统服务" |
| | fix[5] | RTL 下设置页分类标题 (D28) |
| | fix[80] | 共享存储申请对话框崩溃与 API 24 - 29 的说明 (D32, D34) |
| | improvement[57] | 不再出现在小组件, Tasker, zip 打开方式里 (P1) |
| | improvement[58] | `app.startActivity` 等的活动简称 (D6) |
| | improvement[59] | 布局分析不再提供 "生成代码" (D23) |
| | improvement[60] | 不再自带 R8, "运行时 DEX 编译" 选项 (P2) |
| | improvement[61] | 不再包含宿主界面代码, 资源与文字 (P4) |
| | improvement[62] - [69] | 第二步各块: P6.9, P6.14 + P6.17, P6.11 + P6.13, P6.12 + P6.23, P6.27, P6.15 + P6.16 + P6.22, P6.24 + P6.25, P6.26, 各带体积与脚本看到的报错 |
| 模板插件 v1.3.0 (feature 3 / fix 2 / improvement 4 条) | feature[0] - [2], improvement[0], [2]; fix[0] | 保留语言, 不声明服务, 运行时 DEX 编译附加件 (约小 6 MiB), Runtime Kit 6642 的界面代码移出 (约小 5 MiB), 结构化结果字段 (D27), 共享存储对话框 |
| Node.js Runtime v2.2.0 | improvement[2], [3] | 打包应用里六个模块不可用, video / audio 只能录制, `files.batchRename` 只保留历史成员 |
| Bun Runtime v0.23.0 | improvement[4], [5] | 同上 (`host.*`) |
| 文档站 v6.8.0 (201 条) | entries[55] - [65] | 活动简称, `sendBroadcast` 与布局分析, 打包内容一节与 locales, qa "打包应用中没有的 AutoJs6 页面与类", 各运行时与模块的 "打包应用" 说明, 不包含的库, `loadDex` / `loadJarWithR8` 等 |
| 离线文档插件 | - | changelog 不逐条记录同步的页面 (v6.8.42 只有图标一条), 不需要 |

第二步各条目的 "约减小 X MB" 与实测 (第 1.2 节) 按 MiB 四舍五入一致 (例如 P6.15 + P6.16 + P6.22 -1,579,398 字节 = 1.51 MiB, 写作 "约 1.5 MB").

发现 (缺漏或过时, 本卡不补写, 列为后续; 宿主的两条要 10 种语言一起改). 2026-11-28 收尾卡 slim-changelog-fix 已更正 F1 - F3 与 F5 (各行 "建议" 末尾写明提交), F4 仍待重新配对 Runtime Kit 时补写:

| 编号 | 位置 | 现在写的 | 问题 | 建议 |
| --- | --- | --- | --- | --- |
| F1 | 宿主 v6.8.1 improvement[61] | "连同不再自带 DEX 编译器, 打包应用比此前约小 11 MB" | 是第一步收口时的合计; 两步合计约小 17 MB (17,373,657 字节, 16.6 MiB, 第 1.1 节), 没有条目给出两步的合计 | 把合计改为约 17 MB, 或在第二步的条目里给出合计. 已更正 (宿主 `85a6ee737`, 10 种语言): 改为 "连同不再自带 DEX 编译器以及以下几条, 打包应用比此前合计约小 17 MB, 每种界面语言的文字约为此前的三分之一", 同一条里第一步的 "每种界面语言的文字也约为此前的一半" 一并改掉 |
| F2 | 宿主 v6.8.1 improvement[63] | "打包应用中脚本的文件操作 (包括 ... 以及 files.batchRename 覆盖文件时移入回收站) 不受影响" | 与 improvement[69] (P6.26) 矛盾: 打包应用里 `files.batchRename` 的改名以 `PACKAGED_APP_UNAVAILABLE` 失败, 只有历史成员常量应答 (D55, D66, D75 的前提) | 删掉括注里 batchRename 的半句, 或改为指向 improvement[69]. 已更正 (宿主 `85a6ee737`, 10 种语言): 删掉了这半句 |
| F3 | 宿主 v6.8.1 feature[32] | "每种语言约 0.1 - 0.3 MB" | 第二步之后每种可裁语言为 75,025 (zh-HK) - 171,759 (ru) 字节, 约 0.08 - 0.17 MB (0.07 - 0.16 MiB, 第 1.3 节) | 改为约 0.08 - 0.17 MB. 已更正 (宿主 `85a6ee737`, 10 种语言) |
| F4 | 模板插件 v1.3.0 improvement[0] | Runtime Kit 6642 "约小 5 MiB" 只写了第一步 | 第二步的模板 (约再小 5.6 MiB, 以及不再提供的功能) 要等第 7 节第 1 条重新配对时才进插件 | 重新配对的同一提交里补第二步的条目 (10 种语言) |
| F5 | 文档站 `api/projectConfig.md` 第 776 行与第 290 - 303 行的 locales 体积表 (文档站 changelog entries[58] 同) | "6.8.1 的模板比此前约小 11 MiB (universal 38.6 -> 27.6 MiB)", 各语言 0.11 - 0.26 MiB, 只留简体中文与英文约小 1.5 MiB | 都是第一步的数字; 第二步之后 universal 为 22.04 MiB (约小 16.6 MiB), 各语言 0.07 - 0.16 MiB, 只留 zh-Hans + en 约小 0.96 MiB (1,007,616 字节, 第 1.5 节) | 文档站与离线文档按 AGENTS.md 的流程更新 (文档站自己的 changelog 10 种语言). 已更正 (文档站 `cbc4b360` 源文件与 10 种语言 changelog, `750acec5` 重新生成, `26680ac9` versionCode 280; 离线文档插件 `57df497`, VERSION_BUILD 352, `--verify-offline` 通过): 模板 38.6 -> 22.0 MiB, 约小 16.6 MiB, 构成加一条 "其余代码与库约 5.6 MiB"; locales 表 0.07 - 0.16 MiB, 只留 zh-Hans + en 约小 0.96 MiB, 同段 "约为此前的一半" 改为 "三分之一" |

## 9. 复现与当场计数的命令

在宿主根目录运行, 只读:

- 源集计数 (第 3.1 节): `git ls-files app/src`, 按第三段 (源集名) 与第四段 (`java` / `res` / `assets*` 等) 分组; `.kt` / `.java` 计为源文件, `res/` 下 `values*` 目录之外的文件计为资源文件. 默认语言的条目: `cat app/src/<源集>/res/values/*.xml | grep -c '<string '` (`<plurals ` 与 `<string-array ` 同理).
- 清单分类 (第 2 节): `tools/size/inrt-manifest-allowlist.txt` 按 `[段]` 统计非注释行.
- 名单条目 (第 3.3 节): 各文件不含注释, 空行与 `[分组]` 行的行数; `inrt-host-ui-cluster.txt` 按分组统计, `grep -c '^!'` 数 `!` 条目.
- 报错入口 (第 4 节): `app/src/main/java/org/autojs/autojs/runtime/exception/PackagedAppUnavailable.kt` 的 `PackagedAppFeature` 枚举项; `app/src/main/java/org/autojs/autojs/core/plugin/javapackage/PluginJavaPackageCatalog.kt` 的 `HostOnly(` 行数.
- 未推送的提交 (第 7 节): 宿主 `git log public/master..HEAD --oneline -i --grep=inrt-slim | wc -l`; 其他仓库 `git log origin/<分支>..HEAD` 并逐笔对照 roadmap 结果行里写的 hash (`git merge-base --is-ancestor <hash> origin/<分支>` 为假即只在本地).
- changelog (第 8 节): 读各仓库 `.changelog/lang_<语言>.json` 的 `$data.<版本>`, 按分类比较条目数, 对本主题的条目取简体中文里的数字, 版本号与英文标识, 核对其余 9 种语言的同一下标都含有它们; 宿主再运行 `py -3.12 .python/generate_markdown.py --check`.
- 体积与门禁的复现: size-summary-20261128 第 8 节, p7.1 第 4 - 6 节.
