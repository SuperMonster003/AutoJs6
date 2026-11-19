# 打包应用精简路线图 (inrt-slim)

更新日期: 2026-11-20 (第 2 节加 D31, 即 2026-11-20 01:07 对 Q54 的拍板; 2026-11-19 第 2 节加 D23 - D30, 即 2026-11-19 20:51 / 20:59 两轮拍板; 2026-11-18 P0.1 - P0.4 完成, 第 1 节 1.2 - 1.4 按 HEAD 重测回填; 立项 2026-11-14, 维护者三轮选择题的结果见附录 A)

本文是 "精简 AutoJs6 打包应用" 的可执行状态表. 打包应用的 APK 由官方插件 AutoJs6-Plugin-APK-Builder-Template 在宿主 `inrt` 风味构建出的模板上改写而成; 模板目前与完整宿主共用 `app/src/main` 的全部代码, 资源与清单, 因此带着打包应用用不到的清单组件 (桌面小组件, Tasker 插件入口, 宿主界面活动等), 代码 (R8 编译器, 宿主界面) 与资源 (宿主界面文案). 本路线图把它们移出模板, 或改为打包时可选.

使用方式:

1. 每次会话开始时, 从第 5 节选取未完成条目, 按阶段顺序推进; 条目完成后勾选 `[x]` 并追加证据 (提交 hash / 测试类名 / 设备型号与 API / 体积报告文件). 证据等级见附录 C, 证据文件放 `docs/inrt-slim/evidence/`.
2. 第 2 节固定决策不再重新讨论; 第 3 节派生决策可在标注的推翻点之前推翻, 之后视同固定; 附录 B 待决事项在进入对应条目前由维护者拍板 (调度会话用选择题提问), 不阻塞的按推荐项先行并登记.
3. 字符串 11 个 values 目录一次写全; 涉及 feature / fix / improvement 的提交同时写全 `.changelog/lang_*.json` 10 种语言并重新生成 Markdown (`D:/idea-projects/.claude/rules/all-languages.md`); 文档站与 d.ts 按 AGENTS.md "关联项目" 的流程同步. 模板插件仓库按其 AGENTS.md (changelog 10 语言, 生成与 `--check`, VERSION_BUILD 规则).
4. 宿主仓库只本地提交, 不推送; 共享工作区里只提交本条目的文件, 语言文件有他人未提交改动时只暂存自己的 hunk; 不 amend. 宿主 Gradle 与设备的使用在 `D:/idea-projects/locks.md` 登记与释放.
5. 调度看板: `D:/idea-projects/.claude/boards/inrt-slim.md`; 调研笔记, 数据与分析脚本: `D:/idea-projects/.claude/boards/notes/inrt-slim/` (research-01 至 06, `data/`, `tools/`). 子会话先读相关笔记, 笔记没有覆盖的再读代码; 完成时把结论追加到看板 "子会话结果" 区.
6. 真机上需要人工确认的对话框由维护者点按 (`D:/idea-projects/.claude/rules/device-testing.md`); 多步验证写成仓库内可复用的脚本, 输出只留通过 / 失败与关键数值.

---

## 1. 现状与证据 (立项: 宿主 `master@dc5c4010b0`, `VERSION_BUILD=6640`, 模板插件 `4265520`; P0 重测: 宿主 `7b2a899a4`, `VERSION_NAME=6.8.1`, `VERSION_BUILD=6642`, 模板插件 `2455f4e` 1.2.27 配对 Runtime Kit v6.8.1+6642)

1.2 - 1.4 的数字来自 P0.1 - P0.3 (2026-11-18) 对宿主 `7b2a899a4` 隔离克隆的 inrt release 构建产物的重测, 立项时 2026-10-31 构建产物的数字留作对比; 1.1 与 1.5 是立项时的代码审阅结论.

### 1.1 打包链路

| 环节 | 位置 | 现状 |
| --- | --- | --- |
| 模板 | 宿主 `app/build.gradle.kts` 风味 `inrt` (`org.autojs.autojs6.inrt`, `BuildConfig.isInrt`) | 风味源集只有 `app/src/inrt/java/.../core/plugin/RemoteDebugEntry.kt` 一个文件; 其余代码, 资源, 主清单来自 `app/src/main`. release 不启用 minify. 资产已按风味隔离并剪除 (`inrtMergedAssetPruneIncludes`). |
| Runtime Kit | 宿主任务 `:app:generateRuntimeKit` -> `app/build/runtime-kit/*.zip`; 插件 `runtime-kit/` | template.apk + runtime-kit.json + build-contract.json + public-api.txt 等; 与宿主版本一对一配对. 说明见 `docs/dev/apk-builder-template-plugin-repository.md`. |
| 构建请求 | 宿主 `apkbuilder/template/RemoteApkBuildRequestPreparer.kt`, `RemoteApkBuildClient.kt` | 项目归档 + 构建输入归档 (原生库等) + ProjectConfig JSON 交给插件; 有协议版本与能力门禁. |
| 插件构建 | 插件 `RemoteApkLightweightBuilder.kt`, `RemoteApkManifestEditor.java` | 解模板 -> 并入构建输入 -> 改清单 -> 按 ABI 删库 -> 拷项目 -> 换图标 -> 改 arsc 包名 -> 打包签名. DEX 原样带过. 清单只删 3 个脚本打开方式, 2 个磁贴与 `android.app.shortcuts` meta 的声明, 并按项目权限集合过滤 `uses-permission`. |

### 1.2 模板体积 (`inrt-v6.8.1-arm64-v8a.apk`, 39,262,046 字节 = 37.44 MiB; universal 40,481,800 字节 = 38.61 MiB)

立项时 2026-10-31 的 `inrt-v6.8.0-arm64-v8a.apk` 为 35,882,999 字节 (34.22 MiB); 两周多了 3,379,047 字节 (3.22 MiB), 主要是 DEX (+2.35 MiB, 宿主自有代码归属 13.58 -> 16.52 原始 MiB) 与 resources.arsc (+0.81 MiB).

| 组 | 压缩 MiB | 说明 |
| --- | ---: | --- |
| DEX (10 个) | 26.03 (10-31: 23.68) | 归属原始 MiB: `org.autojs.autojs` 16.52, `com.android.tools.r8` 6.59, androidx 3.90, kotlin 2.36 (含 kotlin.reflect 1.43, 为外部加载的库保留), `org.autojs.plugin` 1.53, Rhino 1.47, material 1.00, reactivex 0.86, kotlinx 0.59, 旧版 dx 0.43, joda 0.33; 定义方法 405,861. DEX 在 APK 里约为原始字节的 0.375 倍 |
| resources.arsc | 5.06 (10-31: 4.25) | 不压缩存储, 5,310,152 字节 (10-31: 4,453,552), 全局字符串池 2,760,044 字节. 每种语言的可裁字节 (类型块 + 只被该语言引用的字符串): 默认 897,238, ru 540,903, ar 456,425, ja 432,829, ko 396,996, fr 391,785, es 385,727, zh 290,505, zh-TW 237,492, zh-HK 229,029, en 113,576; 10 种语言合计 3,475,267 (3.31 MiB), 依赖库没有独有的语言. 另有 310,006 字节字符串被多种语言共用, 只裁部分语言时不计入, 所以下面是下限: 只留 {默认, zh, en} 至少省 3,071,186 字节 (2.93 MiB), 只留 {默认, en} 至少省 3,361,691 (3.21 MiB). P3.1 用 ARSCLib 对 10-31 样本实测: 只留 {默认, zh, en} 为 1,956,140 字节 (省 2,497,412 = 2.38 MiB; 同一样本上本节口径的下限为 2,435,172), {默认, en} 1,716,792, {默认} 1,620,568 |
| `resources/new_api_database.ser` | 2.93 | R8 的 API 建模数据 |
| res (3021 个文件) | 2.05 (10-31: 2.02) | drawable 图标集与 AOSP anim 集按旧决定保留; 文件名已缩短 (`res/dp.md`), 带语言的文件只能按 arsc 引用反查 |
| lib | 0.39 | `libc++_shared.so` (universal 1.55) |
| 其余 | 0.55 | assets, joda 时区表, Rhino Messages 等松散资源, 清单, 签名 |

R8 合计约 5.40 MiB (DEX 里的 R8 归属 6.59 原始 MiB 折合约 2.47, 加 `.ser` 2.93), 占 arm64 模板的 14.4% (10-31: 约 5.5 MiB, 16%). 报告: `evidence/size-baseline-2026-11-18.{md,json}` (工具 `tools/size/inrt_size_baseline.py`); 10-31 的报告: `notes/inrt-slim/data/inrt-v6.8.0-arm64-size-20261031-build.md`.

最小样例 (S6 副指标; `tools/inrt-slim/smoke/minimal`, 一个脚本, arm64, 无附加库, 默认选项, 由本地配对的模板插件在设备上打包): Redmi API 33 上 39,482,299 字节 (37.65 MiB), G8441 API 28 上 39,490,491 字节. 两台差 8,192 字节, 来自两台 Android 的 zlib 输出不同, 之后的样例对比固定用 Redmi API 33. 样例比模板大约 215 KiB, 主要是 V1 签名 (`META-INF` 由 42 KB 变为 280 KB: MANIFEST.MF 与 CERT.SF 原始 648 KB, 压缩约 238 KB; 默认签名方案 "V1 + V2", 见附录 B Q8). "最小选项" 的样例在 P1.5 / P2.6 / P3.3 的选项落地后再出 (`smoke_check.py --set minimal.<字段>=<JSON>`).

### 1.3 清单

主清单的组件声明全部进入模板 (明细与归属见 research-04). P0.3 重测 (`tools/size/inrt_manifest_audit.py`, 名单 `tools/size/inrt-manifest-allowlist.txt`): inrt 合并清单共 136 个组件, 名单外的多余项 78 个 (A1 2, A2 4, A3 5, A5 1, B 66), 与 research-04 的 A / B 类一致. research-04 之后新增的: A5 `ui.companion.apply.CompanionPackOpenActivity` (exported, VIEW zip / octet-stream, 每个打包应用都出现在这类文件的打开方式里), B 类的 `CompanionPackApplyActivity` 与插件中心 P17 的 `PluginAboutActivity` / `PluginSettingsActivity` / `PluginSettingsBridgeActivity` (见附录 B Q9); 另有两个依赖库组件看起来只服务宿主 (zxing 的 `CaptureActivity`, Tasker 插件库的 `DefaultProcessNameContentProvider`), 名单里列为待审. 插件打出的最小样例清单为 131 个组件, 多余项 73 个 (插件已删掉 A3 的 5 项). 报告: `evidence/manifest-audit-inrtRelease-20261118.md`, `evidence/manifest-audit-packaged-minimal-20261118.md`. P1 之后 (2026-11-19, P1.1 / P1.3): inrt 合并清单 50 个组件, 名单外 0 个; 打包出的最小样例与冒烟样例也是 50 / 0; zxing `CaptureActivity` 留到 P6.6, Tasker 库的 provider 随库改为 app 风味依赖而消失 (`evidence/p1-manifest-20261119.md`).

- 用户在系统界面里看得见的多余入口: 桌面小组件 (`external.widget.ScriptWidget` 及配置页), Tasker / Locale 插件入口 (`external.tasker.*`). 每装一个打包应用, 桌面小组件列表与 Tasker 插件列表各多一项.
- 宿主专用但仍声明: 宿主启动页与两个别名, 主界面, 约 50 个宿主界面活动 (其中 MainActivity, PreferencesActivity, ui.log.LogActivity, DocumentationActivity, ShortcutActivity 等为 exported), 面向官方插件的宿主入口 (UI 预览服务, 插件设置 provider, 文件管理动作输出 provider 等).
- 脚本 API `app.startActivity(name)` 把 settings / console / homepage / docs / about / build 等名字直接映射到宿主活动类 (`runtime/api/AppUtils.kt:305-321`), 没有 inrt 分支.
- 无障碍服务与通知监听服务固定声明, 每个打包应用都出现在系统的无障碍列表与通知使用权列表.

### 1.4 代码耦合 (research-03, research-06)

- 35 个宿主专用候选包占自有类字节的 33.7%, 但 94% 被其余代码传递引用, 现在不可达的只有 6% (6 个入口包: external.open / tasker / tile / widget, ui.splash, core.plugin.settings). P0.2 重测 (HEAD, `tools/size/inrt_reach_report.py`, 名单 `tools/size/inrt-host-only-packages.txt`; 对 10-31 的数据复现了 research-03 / 06 的数字): 5412 个顶层类 86,444 KiB, 名单内 1561 个类 27,962 KiB (32.3%); 被保留代码直接引用 272 个类, 传递可达 1436 个类 (26,473 KiB, 94.7%), 不可达 125 个类 (1,489 KiB) 仍是这 6 个入口包. 报告: `evidence/reach-inrtRelease-20261118.md`.
- 宿主界面簇 (23 个包, 614 个顶层类, 自有类字节的 16.9%, 约 0.9 MiB APK) 整簇移走时, 簇外引用它的类只有 80 个 (`notes/inrt-slim/data/cluster-cut-host-ui-edges-20261031-build.txt`); 逐包移则要先切断簇内互相引用. HEAD 上界面簇为 669 个顶层类, 13,591 KiB (15.7%), DEX 归属约 2.50 原始 MiB, 约 0.94 MiB APK; 簇外引用它的类 118 个 (保留代码 83, ViewBinding 16, 名单内其他组 19), 不计随布局一起移的 ViewBinding 为 102 个 (10-31: 80). 新增的来源主要是 companion (`ui.companion.apply` 7, `ui.companion.export` 4, `core.companion.unattended` 4), 其余为 `permission` 12, `core.plugin.center` 8, `app.tool` 7, `util` 6 等.
- research-04 之后新增的包 (P0.2 时为名单的可选组 `[review-new]`; 按 D15 拆为可选组 `[host-ui-candidate]` (`ui.companion`, P4.1 候选) 与 `[host-logic-new]` (`core.companion`, `core.debug`, P6.8), 默认不计入上面的数字, `--groups` 点名单独算): `ui.companion` 1,477 KiB, `core.companion` 1,060 KiB, `core.debug` 899 KiB, 合计 153 个类 (自有类字节的 4.0%), 152 个可达; 单独移走时名单外引用它的类: ui.companion 2, core.companion 1 (另有 ui.companion 的 19 个), core.debug 27. 归属见附录 B Q9.
- 名单另把 `core.plugin.installer`, `core.plugin.batchrename` 单列为 script-backend 组 (research-03 第 9 项: 脚本 API installer 与 files 的后端, 不算宿主专用, 保留只为复现 research-03 的数字).
- 簇外的宿主逻辑包 (core.plugin.center, core.plugin.explorer, core.plugin.typescript, core.plugin.dex / jvm / r8, model.explorer, storage, apkbuilder, network) 被大量引用, 属于第二步逐块评估.

### 1.5 R8 的运行时用途 (research-05)

`rhino/ClassFileDexer.kt` 是运行时 class -> dex 的唯一入口: D8 用于 `runtime.loadJar`, AAR 加载, 以及 API 26 起 Rhino 为 `JavaAdapter` / `defineClass` 生成的类; 旧版 dx 1.7.0 (`com.legacy.android.dx`) 目前只在 API 24 / 25 启用. 模板不带 R8 的前提是旧版 dx 能在 API 26+ 转换 Rhino 生成的类 (P2.1 实测).

---

## 2. 固定决策 (维护者拍板, 2026-11-14, 2026-11-18, 2026-11-19, 2026-11-20)

| 编号 | 决策 | 含义 |
| --- | --- | --- |
| D1 | 立项与发版节奏 | 立项为 roadmap 主题. 分两步, 不卡 6.8.1: 第一步 (P0 - P5: 清单精简, R8 可选, 保留语言, 零引用入口与宿主界面簇移出) 随 6.8.1 的模板发布; 第二步 (P6 - P7: 宿主逻辑块逐块评估实施) 跟随之后的版本. 界面簇 (P4) 排在第一步末尾, 6.8.1 发版时没做完就顺延到下一版. |
| D2 | release 不启用 minify | 沿用 `docs/dev/apk-size-reduction-roadmap.md` D3 / D10. 代码精简靠把宿主专用代码移到 app 风味源集, inrt 变体编译通过即为 "不再引用" 的保证; 不用 R8 收缩或混淆. |
| D3 | R8 / D8 编译器 | 模板默认不带. 打包时由宿主把项目里的 jar 预先转成 dex; 运行时生成类走旧版 dx; 打包页提供 "运行时 DEX 编译" 勾选项, 勾选后把 R8 并入打包应用. 只处理 inrt, 不改 app 风味的 R8 依赖 (旧 roadmap P5.2 的门禁不变). |
| D4 | 宿主专用代码的移出范围 | 先移零引用与低耦合的, 高耦合的逐块给出解耦成本与收益后再拍板. 移出的类在打包应用里不再能被脚本用 `Packages.*` 访问 (维护者已接受). |
| D5 | 字符串资源 | 两者都做: 打包页 "保留语言" 选项 (打包时裁掉未选语言); 宿主专用字符串随代码移到 app 风味. |
| D6 | `app.startActivity` 的页面名 | 打包应用里 settings / preferences / pref 打开打包应用自己的设置页, console / log 打开它自己的日志页; homepage / home, documentation / docs / doc, about, build 抛出明确的错误. 宿主里行为不变. |
| D7 | 无障碍服务与通知监听服务 | 打包页增加两个勾选项, 默认勾选 (与现在一致). 取消勾选后打包应用不再声明对应服务, 不出现在系统列表里, 脚本调用相关 API 时明确报错. 旧项目行为不变. |
| D8 | 宿主界面簇 | 整簇移到 app 风味. 先切断簇外的引用点 (不搬文件, 普通提交, 可与其他会话并行), 再由维护者指定一个宿主工作区空闲的时段一次性搬迁; 字符串随之迁移. |
| D9 | 脚本表面的底线 | 除 D3 / D6 / D7 明示的变化外, 文档记载的脚本 API 在打包应用里行为不变. 第三方库默认不动 (`org.joda.time` 等文档记载的不移除; 其余在 P6.6 逐个评估). drawable 图标集与 `res/anim` AOSP 动画集保留 (旧 roadmap D15 / D19). kotlin-reflect 与 `libc++_shared.so` 不动. |
| D10 | "保留语言" 的默认值 | 全部保留. 新旧项目的行为与体积都不变, 想精简的用户自己在打包页取消语言; project.json 不写 `locales` 或写空数组即全部保留. 附录 B Q6, 2026-11-18. |
| D11 | 预检与 "运行时 DEX 编译" | 打包预检发现项目源码用到 `loadJar` / `loadAar` / `loadDex` 而未勾选 "运行时 DEX 编译" 时只给出提示, 由用户决定是否勾选, 不自动勾选 (项目内的 jar 打包时已预编译, 多数情况不需要勾选). 附录 B Q7, 2026-11-18. |
| D12 | 生成类的转换顺序 | 有 R8 时 (宿主, 以及勾选了 "运行时 DEX 编译" 的打包应用) 所有 API 级别的生成类也先走旧版 dx, D8 只作回退 (旧版 dx 转换失败时). 打包应用勾选与不勾选时走同一路径; 依据是 P2.1 实测首次创建适配器快 2.8 - 8.2 倍. 在 P2.2 实施. 附录 B Q13, 2026-11-18. |
| D13 | 模板插件的版本号 | 这一版为 1.3.0 (插件提交 `1e27fab` 已实施), 同批插件侧条目 P1.6 / P2.4 并入同一个 1.3.0. 附录 B Q17, 2026-11-18. |
| D14 | `locales` 里有模板没有的语言 | 语法正确而模板没有的语言 (例如 `pt`) 由插件忽略, 在构建结果 warnings 里列出, 其余照常 (插件已实施). 附录 B Q18, 2026-11-18. |
| D15 | research-04 之后新增的组件与包 | `ui.companion.apply.CompanionPackOpenActivity` (exported, VIEW zip / octet-stream) 的声明并入 P1.1, 只把声明移到 app 风味清单, 类随 P4 / P6 移走; `CompanionPackApplyActivity` 与插件中心的 `PluginAboutActivity` / `PluginSettingsActivity` / `PluginSettingsBridgeActivity` 的声明并入 P1.3; 包 `ui.companion` 作为 P4.1 的界面簇候选; `core.companion` 与 `core.debug` 并入 P6 逐块评估 (P6.8; `core.debug` 有 27 个名单外引用方, 可能是打包应用远程调试的后端, 评估时先确认). 之后再新增的宿主专用组件按同一口径归入 P1.3. 附录 B Q9, 2026-11-18. |
| D16 | 打包页默认签名方案 | 保持 "V1 + V2", 不改默认值, 不加条目. 附录 B Q8, 2026-11-18. |
| D17 | 不带 D8 的打包应用遇到 class jar | 运行时才出现的 class jar (下载的或脚本写出的; 项目内的 jar 已由 P2.5 预编译) 不试旧版 dx, 直接给出提示错误, 提示指向 "运行时 DEX 编译" 或把 jar 放进项目. 旧版 dx 只接受 class 版本 51 及以下, 试了会让同一脚本因 jar 的编译 JDK 不同而时好时坏. P2.2 已实施. 附录 B Q26, 2026-11-19. |
| D18 | 项目内的 AAR | 打包时预处理: 把 `classes.jar` 与 `libs/` 下 jar 的类合成一个 DEX `classes.jar`, 去掉 `libs/` 下的 jar, 其他条目不变; 运行时 `loadAar` 照旧合并加载, 不勾选 "运行时 DEX 编译" 也能用. P2.5 已实施 (`ProjectJarDexer`). 附录 B Q27, 2026-11-19. |
| D19 | 打包页三个新选项的排布 | 在 "支持库" 之后新增一段 "打包内容": "保留语言" 与 "系统服务" 各一行摘要 (前者点开多选对话框, 后者就地展开两个勾选项), "运行时 DEX 编译" 是勾选项加一行说明; 插件不支持的项不显示. P1.5 / P2.6 / P3.3 已实施. 附录 B Q31, 2026-11-19. |
| D20 | "保留语言" 对话框的说明 | 缩成一句 (例如 "英文始终保留, 未选的语言从应用资源中删除"), 每种语言的体积只写在文档里. 由 P3.3 的收尾实施 (slim-regress). 附录 B Q32, 2026-11-19. |
| D21 | 选中 "运行时 DEX 编译" 而模板插件没有附加件 | 项目 `libs` 选中 `Runtime DEX Compilation` 而模板插件所带的 Runtime Kit 没有可用的 `dex-compiler` 附加件时, 模板原样打包, 在构建结果 warnings 里写明. P2.4 已实施. 附录 B Q36, 2026-11-19. |
| D22 | P4 与 ui-theme 的先后 (调度层面的排期) | inrt-slim P4 先于 ui-theme 批次 2: 现在做 P4.1 / P4.2, 维护者指定宿主空闲时段后做 P4.3 - P4.5; ui-theme 批次 1 可同时进行, 它的批次 2 (按包改宿主页面) 等 P4.3 搬完. 附录 B Q41, 2026-11-19. |
| D23 | 布局分析的 "生成代码" | 整个并入宿主界面簇: `ui.floating.codegen` 全部, 以及 `core.accessibility.codegen` 里只服务于这项功能的代码; 布局分析通向它的入口经 `HostUi` (S2). 打包应用的布局分析不再提供 "生成代码" (菜单里没有这一项), 布局分析的其余功能不变. 批次 5 (slim-q42-q47) 已实施 (宿主 896308137), 验证见 evidence `p4.1-p4.2-host-ui-cluster-20261119.md` 第 7 节. 附录 B Q42 (维护者选 B, 非推荐项), 2026-11-19. |
| D24 | `core.companion.unattended` 与 `external.companion.CompanionPackProvider` | 随 `ui.companion` 并入宿主界面簇 (两者只被伴生包页面使用). P4.1 已实施. 附录 B Q43, 2026-11-19. |
| D25 | P4.2 下沉的小类放在哪里 | 就近放到非簇包, 名字不变 (`theme.library`, `storage.history`, `core.accessibility` 顶层, `IntentUtils.App` 与 `ConsoleView` 的嵌套接口, 根包 `HostUi`), 不新建统一的 host api 包. P4.2 已实施. 附录 B Q44, 2026-11-19. |
| D26 | 打包应用里 S2 默认实现 (`HostUi.PACKAGED_APP`) 带来的可见差异 | 保持现状: Python 长任务通知的点击打开日志页 (与前台服务通知一致); 内存诊断入口无动作 (原来抛出 `ActivityNotFoundException`); `console.launch` 等宿主页面入口仍无动作 (与此前相同). P4.2 已实施. 附录 B Q45, 2026-11-19. |
| D27 | 打包成功时怎样告诉用户 D14 / D21 的情形 | 插件构建结果用结构化字段 (结果 `extras` 里的被忽略保留语言列表与运行时 DEX 编译附加件缺失标志) 表达 "被忽略的保留语言" 与 "运行时 DEX 编译附加件缺失", 宿主按字段在打包成功对话框里显示自己的译文, 不再匹配英文提示的开头; `warnings` 里的英文句子保留 (日志与其他调用方仍可读); 字段缺失 (更早的插件) 时不显示. 批次 5 (slim-q42-q47) 已实施 (宿主 1e9e528d9, 模板插件 `671ef51`), 验证见 evidence `p2.7-p3.4-regress-20261119.md` 的 D27 一节; 脚本 API `ApkBuilder` 不变 (附录 B Q54, D31). 附录 B Q47 (维护者选 B, 非推荐项), 2026-11-19. |
| D28 | RTL 系统语言下设置页分类标题的对齐 | 宿主 `preference_category_custom.xml` 的标题加 `android:textAlignment="viewStart"`, 跟随布局方向 (宿主 `459d56b3f`, changelog 6.8.1 fix 10 种语言). 附录 B Q48, 2026-11-19. |
| D29 | P4.3 搬迁的时机 (调度层面的排期) | 不约固定时段: 维护者在其他主题的宿主批次间隙对调度会话说 "现在搬" 后再发 P4.3 卡片; 仍按 D22 排在 ui-theme 批次 2 之前. 附录 B Q52, 2026-11-19. |
| D30 | 第二步 P6 评估卡的时机 (调度层面的排期) | 不提前, 按原排期在第一步收口 (P5) 之后发出. 附录 B Q53, 2026-11-19. |
| D31 | 脚本 API `ApkBuilder` 与 D14 / D21 的提示 | 保持现状, 脚本 API 不扩大: `ApkBuilder` 打包成功时不给出 D14 / D21 的两项 (被忽略的保留语言, 缺运行时 DEX 编译附加件), 失败时的异常信息不变 (插件 errors 与 warnings 的英文句子). D27 的结构化字段只由打包页的成功对话框使用. 不需要代码改动. 附录 B Q54, 2026-11-20. |

---

## 3. 派生决策 (立项会话的设计选择)

| 编号 | 选择 | 理由 | 推翻点 |
| --- | --- | --- | --- |
| S1 | 宿主专用的清单声明放 app 风味清单. 目标 SDK >= 37 时 app 风味用 `src/appTarget37/AndroidManifest.xml` 取代 `src/app/AndroidManifest.xml`, 两份都要有同样的声明 (或改成单份清单加条件权限) | 模板里不存在声明, 比插件打包时删声明可靠; 已有先例 (RuntimeAgentProvider) | P1.1 开始前 |
| S2 | main 需要调用宿主专用功能时, 在 main 定义接口或注册点, 由 app 风味在初始化时注册实现; inrt 不注册, 调用点走打包应用分支. 只有静态入口必须同名时才用风味副本 (`src/app/java` 与 `src/inrt/java` 各一份同名类, 先例 `RemoteDebugEntry`) | 接口只有一份签名, 不会两边漂移 | P1.2 开始前 |
| S3 | R8 作为 Runtime Kit 的 "附加件" 随模板插件分发 (独立的 dex 与 `new_api_database.ser`), 勾选时由插件并入 APK; 不经宿主的构建输入归档传递 | 模板插件 APK 的总大小基本不变 (模板减约 5.5 MiB, 附加件加约 5.5 MiB); 宿主 APK 里的 R8 与其他类混在同一批 dex 里, 运行期拆不出来 | P2.4 开始前 |
| S4 | 模板不带 R8 时, 运行时生成类的转换器是旧版 dx (放开到全部 API 级别) | 已在模板里 (0.43 MiB 归属 DEX), 不引入新依赖 | 成立 (2026-11-18 P2.1 实测: API 28 / 31 / 33 真机与 API 35 / 37 的 16 KB AVD 全部通过, 生成类的 class 版本都是 48; 证据 `evidence/p2.1-legacy-dx-generated-classes-20261118.md`); 附录 B Q5 已关闭 |
| S5 | 新的打包选项落在 project.json: "运行时 DEX 编译" 是 `libs` 里的一个库条目 (沿用 `ApkBuildLibrary` 目录); "保留语言" 是新字段 `locales` (缺省 = 全部保留); 两个服务声明是新字段 (缺省 = 声明). 字段名在 P1.5 / P3.3 定稿并写进协议文档, 宿主与插件同一批次落地; 旧插件忽略未知字段, 宿主按插件能力决定是否显示选项 | 与现有 `libs` / `abis` / `permissions` 的做法一致, 旧项目文件不用改 | P1.5 开始前 |
| S6 | 度量口径: 主指标是 inrt arm64-v8a 模板 APK 字节; 副指标是 universal 模板, 以及 "最小样例" 打包产物 (单 ABI arm64, 无附加库) 在默认选项与最小选项下的字节 | 用户拿到的是打包产物, 模板是其上限 | P0.1 开始前 |
| S7 | 插件的 `shouldIgnoreComponentNode` 名单保留 | 兼容旧模板 | 不推翻 |

---

## 4. 范围与非目标

范围内:

- 宿主: `app/src/main/AndroidManifest.xml` 与 app 风味清单; `app/src/app/java`, `app/src/inrt/java` 源集; `app/build.gradle.kts` 的风味依赖与 Runtime Kit 任务; `runtime/api/AppUtils.kt`; `rhino/ClassFileDexer.kt`, `rhino/AndroidClassLoader.kt`; `project/ProjectConfig.java`, `ui/project/BuildActivity.java`, `ui/project/BuildPrecheck.kt`; `apkbuilder/template/RemoteApkBuild*.kt`; 字符串与布局资源的风味归属; `tools/size/`.
- 模板插件: `RemoteApkLightweightBuilder.kt`, `RemoteApkManifestEditor.java`, `RemoteProjectConfigParser.kt`, Runtime Kit 的读取与附加件, 协议与能力声明.
- 文档站, d.ts, 离线文档, 两个仓库的 changelog.

非目标:

- app 风味 (完整宿主) 的体积与其 R8 依赖.
- 启用 minify / 混淆; 打包加密.
- 插件库 (OpenCV, OCR, Node.js 等) 的体积; `libc++_shared.so`; kotlin-reflect.
- 脚本 API 的行为变更 (D3 / D6 / D7 明示的除外).
- 美术资源重绘.

---

## 5. 阶段与条目

依赖关系: P0 最先. P1, P2, P3 在 P0 之后可并行, 但改打包页 / ProjectConfig / 协议的条目 (P1.5, P2.6, P3.3) 文件重叠, 交给同一个子会话或串行; 插件侧的 P1.6, P2.4, P3.2 同理. P2.1 是 P2 其余条目的前提, 只新增测试文件, 可与 P0 同批. P4 排在 P1 之后, P4.3 等维护者指定时段. P5 在第一步其余条目之后. P6 各条互不依赖.

设备见 `D:/idea-projects/COMMON_AGENTS.md` "可用测试设备"; 16 KB 用 AVD_API_35_16K.

### P0 度量与门禁基座 (宿主)

- [x] P0.1 inrt 体积基线. 用当前 HEAD 构建 `:app:assembleInrtRelease`, 以 `tools/size/apk_size_report.py` 出 arm64-v8a 与 universal 模板的报告; 另出 resources.arsc 按语言的字节 (aapt2 dump 或 apkanalyzer resources). 再用本地配对的模板插件打一个最小样例 (见 P0.4), 记录打包产物字节. 验收: `docs/inrt-slim/evidence/size-baseline-<日期>.{md,json}` 入库; 第 1 节数字回填; 第 5 节各阶段的预期值据此修正.
  - 证据 (E1 + E3, 2026-11-18, slim-p0-base): 提交 `03611a0b9`. 工具 `tools/size/inrt_size_baseline.py` (复用 `apk_size_report.py` 的分析, 自己解析 resources.arsc 的类型块与字符串池得出每种语言的可裁字节; `--sample` 加打包产物, `--compare` 对比两份 json, `--arsc` 只看一个 APK 的语言表); 证据 `evidence/size-baseline-2026-11-18.{md,json}`. 宿主 `7b2a899a4` (6642) 隔离克隆: arm64-v8a 39,262,046 / universal 40,481,800 字节; 最小样例 (默认选项) Redmi API 33 39,482,299 / G8441 API 28 39,490,491 字节. 第 1 节 1.2 已回填, P2.3 / P4.3 的预期值已按此修正. 最小选项的样例待 P1.5 / P2.6 / P3.3 落地后出.
- [x] P0.2 可达性报告工具. 把 `notes/inrt-slim/tools/reach.py`, `move_cost.py`, `cluster_cut.py` 整理为 `tools/size/inrt_reach_report.py`: 输入变体的编译产物目录 (自己调用 jdeps) 与包名单文件, 输出 (a) 名单内的类被名单外引用的明细, (b) 每个包单独移走的引用数, (c) `--assert-no-refs <名单>` 在有引用时退出码非 0. 名单文件: `tools/size/inrt-host-only-packages.txt` (初始为 research-06 的 23 个包加 research-03 的其余候选, 分组标注). 验收: 对当前 HEAD 的 inrtDebug 或 inrtRelease 产物跑出与 research-03 / 06 同口径的表并入库; 带一个 JVM 或 Python 自测.
  - 证据 (E1 + E2, 2026-11-18, slim-p0-base): 提交 `03611a0b9`. `tools/size/inrt_reach_report.py`: 按 `--build` / `--variant` 找编译产物目录 (或 `--classes`), 调用 JDK 21 的 jdeps (`-v`, 只取 `org.autojs.*` 之间的边), `--save-deps` / `--deps` 保存与复用依赖表; 输出 (a) 名单内的类被名单外引用的明细, (b) 每个包单独移走的引用数 (保留代码 / ViewBinding / 名单内其他包三类), 分组整体移走的引用数; (c) `--assert-no-refs <名单>` (`--assert-groups` 选组) 有引用时退出码 1, ViewBinding 引用方默认也算, `--allow-databinding` 放行. 名单 `tools/size/inrt-host-only-packages.txt`: host-ui 23 个包 (research-06), host-logic 10, script-backend 2, 可选组 review-new 3 (research-04 之后新增, 默认不计入). 自测 `tools/size/test_inrt_tools.py` (10 个用例, 含 javac + jdeps 的端到端; 也覆盖 P0.1 / P0.3 的工具), `py -3.12 -I tools/size/test_inrt_tools.py` 通过. 对 10-31 的数据复现 research-03 / 06 (4663 个类, 名单内 1401, 可达 1275, 不可达 126, 界面簇簇外引用 80); HEAD 的报告 `evidence/reach-inrtRelease-20261118.md`, 数字见 1.4.
- [x] P0.3 清单审计工具. `tools/size/inrt_manifest_audit.py`: 输入 inrt 的合并清单 (或模板 APK, 或插件打出的 APK, 用 apkanalyzer manifest print), 对照允许名单 `tools/size/inrt-manifest-allowlist.txt` (组件名, 允许的 intent-filter action, 是否为条件声明项), 列出名单外的组件与 exported 状态, 有名单外组件时退出码非 0; 另有 `--compare <改前清单>` 用来证明 app 风味的合并清单在迁移前后等价 (组件集合与属性一致). 验收: 基线下列出的多余项与 research-04 的 A / B 类一致, 报告入库.
  - 证据 (E1 + E2, 2026-11-18, slim-p0-base): 提交 `03611a0b9`. `tools/size/inrt_manifest_audit.py`: 输入合并清单 XML 或 APK (apkanalyzer `manifest print`); 名单外的组件列出类型, exported, intent-filter action 与标注, 有名单外组件时退出码 1; `--expect-absent` / `--expect-present <标记>` 核对条件声明项 (P1.5 / P1.6 用); `--compare <改前清单>` 比较组件集合与属性 (与顺序无关, 有差异时退出码 1); `--suggest` 生成名单行. 名单 `tools/size/inrt-manifest-allowlist.txt`: 允许 research-04 C 类, `inrt.*`, 条件声明的无障碍服务 (`if=accessibility`) 与通知监听服务 (`if=notification-listener`), D 类待核对项, 依赖库组件, 两个待审的依赖库组件; `extra` 段按 research-04 的 A / B 编号标注已知多余项 (照样判失败, 移走声明时删行). 报告 `evidence/manifest-audit-inrtRelease-20261118.md` (合并清单 136 个组件, 多余 78: A1 2, A2 4, A3 5, A5 1, B 66, 与 research-04 A / B 类一致, research-04 之后新增的已登记, 见 1.3), `evidence/manifest-audit-packaged-minimal-20261118.md` (插件打出的最小样例, 131 个组件, 多余 73). 自测在 `test_inrt_tools.py`.
- [x] P0.4 打包应用冒烟基座 (设备). 写出本地配对链路的脚本: 宿主 `:app:generateRuntimeKit` -> 放入插件 `runtime-kit/` -> 插件 assembleDebug -> 安装宿主与插件 -> 用宿主的远程构建打包样例项目 -> 安装运行 -> 用结果文件回执判定 (不依赖 logcat). 样例项目覆盖: 纯界面 (ui 布局 + 按名字引用 drawable), 无障碍选择器, `new JavaAdapter(抽象类, ...)` 与继承 WebViewClient, `runtime.loadJar` (项目内 jar), 定时任务, 悬浮窗, `app.startActivity("console")`, 通知监听. 复用 `app/src/androidTest/.../apkbuilder/template/*ProducerDeviceTest` 与 `tools/issue594/device_common.py`. 验收: 基线模板在至少两台设备 (API 28 与 API 33 或以上) 全部通过; 脚本入库 `tools/inrt-slim/`, 附用法.
  - 证据 (E3, 2026-11-18, slim-p0-base): 提交 `03611a0b9`. 驱动 `tools/inrt-slim/smoke/smoke_check.py` (`run` / `restore`, 用法见同目录 README.md, 构建步骤写在其中), 样例 `smoke/project/` (9 项) 与 `smoke/minimal/`; 生产者是新增的 androidTest `app/src/androidTest/java/org/autojs/autojs/apkbuilder/template/InrtSlimSmokeProducerDeviceTest.kt` (按样例目录读 project.json, 经 `RemoteApkBuildClient` 远程构建). 判定只看打包应用写入自身外部文件目录的回执 `inrt-slim-smoke-result.json`, 外加 `dumpsys activity` 的顶层活动. 基线 (宿主 `7b2a899a4` 6642 debug + Runtime Kit v6.8.1+6642 + 模板插件 1.2.27 debug, 官方证书) 在 G8441 API 28 (连续两轮) 与 Redmi 22120RN86C API 33 上 smoke 9 项与 minimal 启动全部通过, 一轮约 25 s, 远程构建约 30 s; `app.startActivity('console')` 两台都打开宿主的 `ui.log.LogActivity` (P1.2 之后用 `--console-activity` 收紧). 证据 `evidence/p0.4-smoke-20261118.md`, 含三个设备问题的处理: MIUI 不能整目录推送到 `Android/data`, G8441 刚装宿主后冷启动被系统结束 (生产者重试一次), G8441 在无障碍服务绑定时卸载应用会让该组件重启前无法再绑定 (改为先解绑再卸载; 包名 `org.autojs.autojs6.inrtslim.smoke` 在 G8441 重启前仍不可用, 本轮用 `--set smoke.packageName=...smokeb`). 两台都已装回原包并核对 md5.

### P1 清单精简 (宿主 + 插件; 依赖 P0.3, P0.4)

- [x] P1.1 零引用的宿主专用入口移到 app 风味. 清单声明与类一起移: `external.widget.*` (含 appwidget 的 xml 与布局), `external.tasker.*` (含别名 `PluginActivity`), `external.open.*` 6 个活动, `external.tile.*` 2 个磁贴, `ui.splash.SplashActivity` 及别名 `launcher.AdaptiveIconAlias` / `TransparentBackgroundIconAlias`, `core.plugin.settings.OfficialPluginSettingsProvider`; 另把 `ui.companion.apply.CompanionPackOpenActivity` (A5, exported, VIEW zip / octet-stream) 的声明移到 app 风味清单, 类随 P4 / P6 移走 (D15). 按 S1 处理两份 app 风味清单. 验收: inrt 与 app 两个变体编译通过; `inrt_manifest_audit` 不再报这些组件, `inrt_reach_report --assert-no-refs` 对这 6 个包通过, 模板 DEX 里没有这些包; 设备: 打包应用不在桌面小组件提供方与 Tasker 插件查询结果里 (`dumpsys appwidget`, `cmd package query-activities -a com.twofortyfouram.locale.intent.action.EDIT_SETTING`), 宿主的小组件, 磁贴, 三个打开方式, Tasker 入口仍在 (同样的查询加 app 风味合并清单 `--compare`). 结果 (2026-11-19, slim-p1-manifest): 宿主 `a2a954148` (与 P1.3 / P1.4 同一提交). 两个变体编译通过; P1.1 之后 inrt 合并清单 136 -> 116 个组件 (名单外 78 -> 59); 6 个包在 inrt 变体里 0 个类, `--assert-no-refs` 通过, 模板 DEX 里这些包与 `com.twofortyfouram` 的类型描述符出现 0 次; 三个 Tasker 库改为 `appImplementation` (放在 android 块之后的风味依赖块). S1: 删掉 `src/appTarget37`, 目标 SDK >= 37 时 app 变体源集另加 `src/target37` (ACCESS_LOCAL_NETWORK); app 风味合并清单 `--compare` 162 -> 162 个组件, 属性全部一致, 只多出 3-Probe P2.3 写在 `src/app` 而 `appTarget37` 漏掉的两条 queries (`DEBUG_ADAPTER` intent 与 probe 包名; 宿主有 QUERY_ALL_PACKAGES, 可见性不变). 设备 (G8441 API 28, Redmi API 33, `tools/inrt-slim/entry_points_check.py`): 打包应用不在小组件, 磁贴, Tasker, 打开脚本 / zip 任何一类入口里 (改前旧模板的打包应用出现在前四类), 宿主的组件数与改前相同 (小组件 1, 磁贴 2, Tasker 1, 打开脚本 3, 打开 zip 1). arm64 模板 39,262,046 -> 39,232,990 字节 (-29,056, 含基线之后其他提交; DEX -29,834). 证据 `evidence/p1-manifest-20261119.md`.
- [x] P1.2 `app.startActivity` 页面名映射 (D6). `AppUtils` 的名字表改为由风味提供 (S2): 宿主是现有全表; inrt 把 settings / preferences / pref 映射到 `inrt.SettingsActivity`, console / log 映射到 `inrt.LogActivity`, 其余名字抛出带名字的错误 (新字符串 11 语言). 验收: JVM 单测覆盖两张表; 打包应用设备用例 (两个可用名字打开对应页面, 四组不可用名字报错); `inrt_reach_report` 显示 `runtime.api.AppUtils` 不再引用 ui.main / ui.settings / ui.project / ui.doc / ui.log; 文档站 `app.startActivity` 条目与 d.ts 注释同步; 宿主 changelog 10 语言. 结果 (2026-11-19, slim-p1-manifest): 宿主 `0aa13297c`. 注册点 `runtime/api/ActivityShortForms.kt` (main, 默认是打包应用的表), app 风味的 `HostActivityShortForms` 由 `FlavorRegistrations.install` 在 `App.onCreate` 开头注册 (inrt 有同名空实现); `app.startActivity`, `app.startDualActivity`, 运行时的简称属性与通知的 `intent` 选项都经注册点; 新字符串 `error_activity_short_form_unavailable_in_packaged_app` 11 语言. JVM 单测 `ActivityShortFormsTest` (两个风味) 与 `HostActivityShortFormsTest` (app). 设备 (G8441 API 28, Redmi API 33, 冒烟 `--packaged-short-forms`): settings 打开 `inrt.SettingsActivity`, console 打开 `inrt.LogActivity`, 4 组 7 个宿主名字都抛出含该名字的错误. `AppUtils` 引用的包里不再有 ui.main / ui.settings / ui.project / ui.doc / ui.log (剩下的界面引用是 `app.sendBroadcast` 的后端 `ui.floating.layoutinspector` / `ui.enhancedfloaty`). 文档站 `9a28a4d` / `beade246` / `030b0784` 与离线文档 `7a6c7fd`, 声明 `6c2cc24` 与 Ace `6ca137e` (只改注释, 不升版本), 宿主 changelog `515615e33` (6.8.1 improvement 两条, 10 语言, 生成与翻译检查通过).
- [x] P1.3 其余宿主专用组件的声明移到 app 风味清单 (类暂留 main, 随 P4 / P6 移走): research-04 B 类里的宿主界面活动, `core.ui.preview.UiPreviewService`, `ThreeStoveAgentAttachRequestReceiver`, 文件管理动作输出 provider 与代理活动, `PrivilegedEditProvider` / `PrivilegedViewProvider`, `PythonLongRunningForegroundService`, `external.shortcut.*` (P1.4 核对无脚本入口后), 以及 D15 归入的 `ui.companion.apply.CompanionPackApplyActivity` 与插件中心的 `PluginAboutActivity` / `PluginSettingsActivity` / `PluginSettingsBridgeActivity`; 本卡工作期间其他主题新增的宿主专用组件按 D15 的口径一并归入. 前置: P1.2, P1.4 的结论. 验收: `inrt_manifest_audit` 只剩允许名单 (research-04 C 类, `inrt.*`, 两个条件声明服务); app 风味合并清单 `--compare` 等价; P0.4 冒烟全过; 宿主界面逐页打开的冒烟 (设置, 编辑器, 打包页, 插件中心, 主题色, 回收站, 文档) 通过. 结果 (2026-11-19, slim-p1-manifest): 宿主 `a2a954148`. 66 个声明移到 app 风味清单 (research-04 B 类 59 个, 含 D15 的四个; P1.4 结论的 7 个), 本卡期间其他主题没有再往主清单加宿主专用组件 (变基到 `1f322956f` 后审计不变). `inrt_manifest_audit` PASS: 50 个组件, 名单外 0 个 (主清单 37 个组件, app 风味清单 89 个); app 风味合并清单 `--compare` 同 P1.1. 设备 (G8441 API 28, Redmi API 33): P0.4 冒烟全过 (smoke 13 项与 minimal; 最小样例 Redmi 39,482,299 -> 39,457,556); 宿主逐页打开 `tools/inrt-slim/host_pages_check.py` (`HostPagesSmokeDeviceTest`, 13 页: 主页, 设置, 关于, 编辑器, 打包页, 插件中心及其设置, 主题色, 颜色库, 回收站及其设置, 文档, 日志) 两台都是 13 / 13. 移走引用之后, inrt 变体里名单内不可达的类从 125 个 (都是 6 个入口包) 变为 102 个 (1,274 KiB, 其中 ui.settings 803 KiB), 留给 P4.
- [x] P1.4 待核对组件的归类 (research-04 D 类). 逐项给出结论并实施不需拍板的: `MailTriggerReceiver` / `AlarmTriggerReceiver` / `SpeechResidentRunReceiver` 在打包应用里是否有调用方 (查三个插件的 `*_PACKAGED` 通道); `external.ScriptExecutionIntentService` 是否有外部调用约定; `ui.error.*` 与 `tool.hang.HangRelaunchReceiver` 在打包应用的崩溃 / 卡死处理中是否用到; `external.shortcut.*` 与 `ui.floating` (悬浮按钮, 布局分析) 是否有脚本入口; `<queries>` 与 `uses-permission` 里只服务宿主的条目. 验收: 结论表入库 evidence (每项: 结论, 证据位置, 处置); 需拍板的登记附录 B 与看板. 结果 (2026-11-19, slim-p1-manifest): 宿主 `a2a954148`, 结论表 `evidence/p1.4-component-review-20261118.md`, 没有需拍板的事项. 三个插件触发接收器在打包应用里没有调用方 (邮件与语音只发给宿主包, 闹钟的登记要绑 PLUGIN 签名权限保护的服务), `ScriptExecutionIntentService` 未导出且没有启动点, `HangReportActivity` / `ProcessExitHistoryActivity` / `HangRelaunchReceiver` 只服务宿主, `external.shortcut` 没有脚本入口: 这 7 项的声明已随 P1.3 移走; `CrashReportActivity` / `ErrorDialogActivity` 打包应用也用, 保留. `ui.floating` 的悬浮按钮只由抽屉工具项打开, 但 `ui.floating.layoutinspector`, `FullScreenFloatyWindow`, `FloatyWindowManger` 是 `app.sendBroadcast` 布局分析名字的后端 (D9), P4.1 要把它们拆开. `<queries>` 在 P1 不改 (插件发现用的 `org.autojs.plugin.INFO` 打包应用也要), 随对应代码在 P6 移动; `uses-permission` 不改 (打包页已按项目选项过滤); zxing `CaptureActivity` 留到 P6.6.
- [x] P1.5 无障碍服务与通知监听服务的条件声明 (D7), 宿主侧. project.json 新字段 (S5), 打包页两个勾选项 (默认勾选, 11 语言), 随 ProjectConfig JSON 传给插件; 运行时在服务未声明时让 `auto` 系列与通知事件 API 抛出明确错误 (按自身包里是否存在该组件判断, 新字符串 11 语言). 验收: 单测; 设备: 两项都取消的打包应用不在 `dumpsys accessibility` 的已安装服务与 `cmd package query-services -a android.service.notification.NotificationListenerService` 的结果里, 调用相关 API 得到预期错误; 默认选项的打包应用与改前一致; 插件不支持该能力时打包页不显示这两个选项.
  - 结果 (2026-11-19, slim-build-options): 宿主 `eded42db2` (功能), `355f4d870` / `55b28ffa3` (设备检查). 字段 `accessibilityService` / `notificationListenerService` (缺省为声明, 只写 `false`); 打包页 "打包内容" > "系统服务" (摘要一行, 点开两个勾选项与后果说明, 排布见 Q31); 能力 `supportsProjectServiceDeclarations`. 运行时: 包内未声明无障碍服务时 `A11yServiceController` 以 `NOT_DECLARED` 失败, `auto()`, 选择器, `auto.waitFor` 抛出说明原因的错误; 未声明通知监听服务时 `events.observeNotification` 与 Node.js 通知事件抛出错误 (`DeclaredServices`, 新字符串 2 条 x 11 语言). 验收: 单测 `A11yServiceControllerTest` (NOT_DECLARED); 设备 (模板插件 `781e68b` + 本卡 Runtime Kit 6642): 两项都不声明的样例在 Redmi API 33 / G8441 API 28 上都不被 `cmd package query-services` 列为无障碍服务或通知监听服务 (API 33 的 `dumpsys accessibility` 只给个数, 改用 query-services), `auto()` / 选择器 / `events.observeNotification` 3 / 3 抛出预期错误, 其余冒烟项通过; 默认选项冒烟两台全部通过且两个服务都被列出, 系统入口 5 / 5, 宿主逐页 13 / 13; 旧插件 1.2.25 下打包页不显示该段. 证据 `evidence/p1.5-p2.6-p3.3-build-options-20261119.md`.
- [x] P1.6 模板插件侧. `RemoteProjectConfigParser` 读取 P1.5 的字段, `RemoteApkManifestEditor` 按字段删除两个 service 节点; 能力声明加入对应标志; 旧名单保留 (S7); 构建产物的清单审计作为插件测试 (JVM 测试用模板清单样本). 验收: 插件单测; 与 P1.5 的设备用例同一轮通过; 插件 changelog 10 语言与生成检查.
  - 结果 (2026-11-19, slim-plugin-options 交付, slim-regress 核对后勾选): 模板插件 `781e68b` (1.3.0, VERSION_BUILD 120). 字段只接受 JSON 布尔, 缺省或 `null` 为声明, 其他类型构建失败; `<service>` 的 `android:name` 是两个服务类之一, 或 intent-filter 含 `android.accessibilityservice.AccessibilityService` / `android.service.notification.NotificationListenerService` 时整个节点删除, `xml/accessibility_service_config` 保留 (模板里没有只为这两个服务存在的 `uses-permission`); 能力 `supportsProjectServiceDeclarations`; 旧名单照旧 (S7); 协议文档 3.3.2. 核对: 插件单测 `RemoteApkServiceDeclarationsTest` 3 项 (严格布尔; 6.8.0 模板清单样本四种组合的组件, action, meta-data 与 `uses-permission` 审计; 改名服务按 action 匹配), 在 `3650174` 上随插件单测 60 / 60 通过; 设备用例与 P1.5 同一轮 (Redmi API 33, G8441 API 28, 模板插件 `781e68b` + Runtime Kit 6642, 两项都不声明的样例不被 `cmd package query-services` 列出, 证据 `evidence/p1.5-p2.6-p3.3-build-options-20261119.md`); 插件 changelog v1.3.0 第二条 10 语言齐全, `generate_markdown.py --check` 通过 (2026-11-19 slim-regress 复核). 契约 `notes/inrt-slim/build-options-contract.md` 的 P1.6 一节.
- [x] P1.7 清单归属门禁. JVM 单测 (例如 `ManifestFlavorGuardTest`): 主清单里的每个组件必须出现在 inrt 允许名单里, 否则失败并提示 "宿主专用组件应声明在 app 风味清单". 验收: 现状通过; 人为在主清单加一个未登记组件时失败. 结果 (2026-11-19, slim-p1-manifest): 宿主 `db0335671`, `app/src/test/java/org/autojs/autojs/inrt/ManifestFlavorGuardTest.kt` (两个风味都跑): 主清单组件必须在名单的非 extra 段, app 风味清单的组件不得在主清单重复; 现状通过; 合成清单的用例里未登记的页面与登记在 extra 段的页面都被报出, 提示里写明 app 风味清单的路径.

### P2 R8 可选 (宿主 + 插件; 依赖 P0; P2.1 的结论决定后续)

- [x] P2.1 实测旧版 dx 在 API 26+ 转换 Rhino 生成的类. 设备用例 (androidTest 或设备脚本, 只新增测试文件): 直接调用 `ClassFileDexer.convertWithLegacyDx` 路径转换 `JavaAdapter` 继承抽象类, 实现多个接口, 继承 `WebViewClient` / `BroadcastReceiver`, `defineClass` 的产物, 并加载执行; 记录 class 文件版本与首次转换耗时 (对比 D8). 设备: API 28, 31, 33 真机各一, AVD API 35 (16 KB), AVD API 37. 验收: 证据文件给出每台设备的通过 / 失败与耗时; 全部通过则 S4 成立; 有失败则停下, 把失败形态与备选方案的估算 (只含 D8 的精简包的体积与做法) 写进附录 B Q5 请维护者拍板. 结果 (2026-11-18, slim-p2-dx): 全部通过, S4 成立, Q5 关闭. 工具 `tools/inrt-slim/legacy-dx/legacy_dx_check.py` (app_process, 不安装), 14 个用例 15 个生成类 (含 ES6 class 继承 Java 类与 `RuntimeJavaSubclassGenerator` 的子类), 5 台设备每轮全部通过; class 版本都是 48, dx 产物 dex 035; 首次转换 dx 比 D8 快 2.8 - 8.2 倍 (例如 XQ-AT72 71 / 461 ms, Redmi 191 / 1567 ms). 证据 `evidence/p2.1-legacy-dx-generated-classes-20261118.md`. 有 R8 时 API 26+ 的生成类也先走旧版 dx (附录 B Q13, 已决为 D12).
- [x] P2.2 `ClassFileDexer` / `AndroidClassLoader` 的无 R8 路径. R8 类不在场时 (启动时探测一次): 生成类走旧版 dx; `loadJar` / `loadAar` 遇到已含 `classes*.dex` 的 jar 直接加载; 遇到 class jar 时抛出明确错误, 提示在打包页勾选 "运行时 DEX 编译" 或把 jar 放进项目随应用打包 (新字符串 11 语言). 对 D8 的调用集中到独立的类里, 使缺少 R8 时其余类的校验不受影响. `AndroidClassLoader` 对 `core.plugin.dex` / `core.plugin.r8` 协调器的调用在打包应用里的行为一并确定 (不可用时跳过). 验收: JVM 单测 (探测与分支); inrtDebug 设备用例覆盖三种输入; 宿主 (有 R8) 行为不变 (现有 loadJar / 生成类设备用例通过); 生成类的转换顺序按 D12: 有 R8 时所有 API 级别也先走旧版 dx, D8 只作回退, 回退条件有用例覆盖, 并更新 `docs/dev/evidence/loadjar-d8-api24-20261101.md` 的转换路径表. 结果 (2026-11-19, slim-p2-runtime): 宿主 `d255ffeed`. `rhino/D8Compiler.kt` 是唯一引用 `com.android.tools.r8` 的类; `ClassFileDexer.isD8Available` 每个进程探测一次 (`Class.forName` 不初始化). 无 D8 时 `loadJar` / `loadJarWithClasspath` / `loadAar` 对 DEX jar 直接 `loadDex`, class jar 与只含 class jar 的 AAR 抛 `RuntimeDexCompilationUnavailableException` (新字符串 `error_runtime_dex_compilation_unavailable`, 11 语言, 给出脚本请求的文件); DEX 编译器协调器不再询问 (选择加入在宿主开发者设置, 打包应用用不到); `RuntimeJavaSession` 同样原样使用 DEX jar; 旧版 dx 不代替 D8 转换 jar (附录 B Q26). D12: `convertGeneratedToDexJar` 在所有 API 级别先走旧版 dx; dx 失败 (非 0 状态或异常, 例如 class 52+) 且有 D8 时回退 D8, dx 的失败附为 suppressed; 无 D8 时抛出 dx 的失败. 旧版 dx 的 `Main` 状态是静态的, 调用改为进程内串行 (此前 API 24 / 25 上并发转换可能串扰). 有 D8 时 jar 的转换不变. 验收: JVM 单测 `ClassFileDexerTest` 14 项 (inrt 风味 5 项需要 D8 而跳过); inrt debug 设备用例 (新工具 `tools/inrt-slim/runtime-dex/inrt_runtime_dex_check.py`) 在 API 28 / 31 / 33 真机各 7 通过, 5 跳过 (需要 D8); `device_rhino_check.py --inrt` 三台 27 / 27; 宿主 `device_rhino_check.py` 默认集 G8441 / Redmi 78 / 78 (含 `ClassFileDexerDeviceTest` 12 项, D12 的 dx 优先与 D8 回退各一项); 转换路径表已更新; 宿主 changelog 6.8.1 improvement 单列一条 (生成类先由旧版 dx 转换, 首次创建更快). 证据 `evidence/p2.2-p2.5-p2.3-runtime-without-r8-20261119.md`.
- [x] P2.3 inrt 不带 R8. `libs.r8` 改为 app 风味 `implementation` + inrt 风味 `compileOnly` (或等价做法). 验收: 模板 DEX 中 `com.android.tools.r8` 为 0, APK 里没有 `resources/new_api_database.ser`; 体积报告 (预期约 -5.4 MiB: DEX 里的 R8 归属 6.59 原始 MiB 折合约 2.47, 加 `.ser` 2.93; P0.1 基线); P0.4 冒烟全过 (此时 loadJar 样例依赖 P2.5, 未完成前该样例标记为预期失败并写明). 结果 (2026-11-19, slim-p2-runtime): 宿主 `42178c5d0`. `app/build.gradle.kts` 在 android 块之后新增 dependencies 块 `"appImplementation"(libs.r8)` + `"inrtCompileOnly"(libs.r8)` (风味配置在 android 块里才创建). inrt release arm64-v8a 模板 32,559,785 字节, 比 P0.1 基线 39,262,046 少 6,702,261 字节 (-6.39 MiB). 实测比预期 -5.4 MiB 多省约 1 MiB, 原因是 DEX 里 R8 部分的压缩比约 0.53, 高于预估用的 0.39. DEX 组 26.03 -> 22.56 MiB; `resources/new_api_database.ser` 不再存在; DEX 定义的 R8 库类为 0, 另有 1 个 D8 为每个应用合成的脱糖辅助类 `com.android.tools.r8.RecordTag`, 不属于 R8 库. 最小样例 (Redmi API 33) 32,784,981 字节, 少 6,697,318 字节. P0.4 冒烟全套在 G8441 API 28 与 Redmi API 33 通过: smoke 12 项 + console 活动 (含 P2.5 的 `loadJar` / `loadAar` 与 P2.2 的 `loadJarRuntime`), 以及 minimal. G8441 的 smoke 用包名 `...smokeb`, 原因见 P0.4 证据. 证据 `evidence/p2.2-p2.5-p2.3-runtime-without-r8-20261119.md`, `evidence/size-p2.3-2026-11-19.{md,json}`.
- [x] P2.4 Runtime Kit 附加件与插件并入 (S3). 宿主 `generateRuntimeKit` 产出 `addons/dex-compiler/` (只含 `com.android.tools.r8.**` 的 dex 与 `new_api_database.ser`, 带摘要), `runtime-kit.json` 增加附加件描述; 做法三选一并在条目里记录取舍: (a) 从 app 风味 release 的 dex 按包前缀重分 (D8 按类输出再合并, 字节码与宿主一致且已脱糖), (b) 对 r8 jar 单独跑 D8 并套用同一份核心库脱糖配置, (c) 另建只含 R8 的库模块. 插件侧: 读取附加件, 项目选中该库条目时把 dex 以连续序号并入 APK, 放入 `.ser`, 校验摘要. 验收: 勾选后打出的应用在 API 24 AVD, API 33 真机, API 35 16 KB AVD 上 `runtime.loadJar(运行时生成的 class jar)` 成功; 未勾选时得到 P2.2 的错误; dex 序号连续, 16 KB 对齐检查通过; Runtime Kit 与插件的契约文档更新. 结果 (2026-11-19, slim-plugin-options): 宿主 `c16276734`, 模板插件 `3650174` (1.3.0, VERSION_BUILD 121). 做法选 (b): 新任务 `:app:buildRuntimeKitDexCompilerAddon` 对 `libs.r8` 的 jar (8.13.17) 单独运行 D8 (`--release --min-api 24`, 应用的核心库脱糖配置 desugar_jdk_libs_nio 2.1.5), 约 13 s, 产出 classes.dex 7,550,868 + classes2.dex 1,340,136 字节 (13,277 个类, 全在 `com.android.tools.r8`) 与 Java 资源 `resources/new_api_database.ser` 6,692,573, `META-INF/services/...`, `r8-version.properties`. 取舍: (a) 要先构建 app release 并用 dex 改写库按包拆分, 宿主 release 未开 minify, 字节码与 (b) 同源, 得不到更小的产物; (c) 库模块产出的仍是 class, 等于 (b) 加一个模块. 三者都需要: D8 为附加件写出的脱糖库 keep 规则 (约 80 行) 交给 `l8DexDesugarLibInrtRelease` 的 `keepRulesConfigurations`, 否则 inrt release 的 L8 按模板 自己的代码收缩 `j$`, 附加件缺 6 个 `j$` 类与成员 (A/B 实测); 代价每个模板 +4,592 字节 (deflate 约 +2 KB). `generateRuntimeKit` 逐变体核对 (模板不含附加件的类与资源, 含 keep 规则列出的脱糖库成员), 写出 `addons/dex-compiler/` 与 `runtime-kit.json#addons` (路径, 大小, SHA-256). 插件: 能力 `supportsDexCompilerAddon` 只在所带 Runtime Kit 有可用附加件时为 true; `libs` 选中时 dex 接在模板之后连续编号 (8 + 2 = classes10.dex), 资源放回原路径, 边复制边核对大小与 SHA-256, 冲突或模板序号不连续时构建失败; 选中但没有附加件时原样打包并写进 warnings (附录 B Q36, A 已先行); Gradle 与 CI 脚本 `verify_runtime_kit.py` 都核对附加件. 体积: 插件 APK arm64 带附加件 48,822,003 / 不带 41,409,125 (+7.07 MiB); 最小样例 (Redmi) 勾选 39,506,706 / 不勾选 32,772,528, 勾选后与 P2.3 之前的 39,482,299 只差 +24,407. 设备: API 24 AVD (x86), Redmi API 33, API 35 16 KB AVD 上 smoke 与 minimal 勾选 / 不勾选两轮全部通过 (勾选时 `loadJarRuntime` 加载运行时 jar 成功, 不勾选时得到 P2.2 的错误), dex 序号连续, `zipalign -c -P 16` 12 / 12. 冒烟脚本新增 dex 编号检查与 `--runtime-dex auto|present|absent`, 以及 API 35 模拟器宿主读不到 Android/data 下源码时的回退. 契约文档: 插件 `docs/remote-build-protocol.md` 3.3.3, 宿主 `docs/dev/apk-builder-template-plugin-repository.md`. 证据 `evidence/p2.4-runtime-dex-addon-20261119.md`.
- [x] P2.5 打包时预编译项目 jar. 宿主写项目归档时, 把项目内含 class 条目且不含 `classes.dex` 的 `.jar` 用 `ClassFileDexer.convertToDexJar` 转成同名的 dex jar (路径不变, 脚本不用改); `.aar` 的处理给出结论 (预处理其中的 classes.jar, 或要求勾选); 转换失败时构建失败并报出文件名; 加密项目与 TypeScript 项目的归档流程不受影响. 验收: JVM 单测 (识别规则); 设备: 未勾选 "运行时 DEX 编译" 的打包应用加载项目内 jar 成功并调用其中的类; 归档大小限制复核. 结果 (2026-11-19, slim-p2-runtime): 宿主 `6701bf6c1`. 新类 `apkbuilder/template/ProjectJarDexer.kt`, 由 `RemoteApkBuildRequestPreparer.writeProjectArchive` 在写入时调用. 含 class 条目且没有顶层 `classes*.dex` 的 `.jar`, 由 D8 转成同名 dex jar (minApi 取宿主的 minSdk 24), 保留资源, 去掉清单与签名文件. `.aar` 的结论是预处理 (附录 B Q27): `classes.jar` 与 `libs/` 下 jar 的类与资源合成一个 DEX `classes.jar`, 去掉 `libs/` 下的 jar, 清单, 资源与原生库不变. 已含 DEX jar 的 AAR 与非 zip 文件原样归档. 转换失败时构建以新字符串 `error_apk_project_jar_dex_conversion_failed` (11 语言) 报错, 给出文件在项目内的路径. 加密与 TypeScript 项目不受影响: 插件只加密 JS 文件, jar / aar 原样复制, 转换发生在宿主写归档时, 与项目类型无关. 归档上限 (插件 `RemoteZipExtractor`: 4 GiB / 262,144 条目 / 单条 2 GiB / 合计 8 GiB / 压缩比 2000) 复核后不受影响, 转换不增加条目数. 验收: JVM 单测 `ProjectJarDexerTest` 6 项 (识别规则, 保留的资源, jar 与 AAR 的转换结构, 失败信息); 冒烟 `loadJar` (项目内 class jar, `smoke-jar:ok`) 与新增 `loadAar` (项目内 AAR, `smoke-aar:ok`) 在 G8441 API 28 / Redmi API 33 的打包应用里加载并调用成功, 选项 (P2.6) 尚无, 相当于未勾选.
- [x] P2.6 打包页勾选项与预检. `ApkBuildLibrary` 新条目 (标签, 别名, 写入 project.json 的 `libs`); 打包页显示 (11 语言); `BuildPrecheck` 在项目源码出现 `loadJar(` / `loadAar(` / `loadDex(` 且未勾选时给出提示 (只提示, 不自动勾选, 见 D11); 插件不带附加件能力时不显示该项 (旧模板自带 R8). 验收: 单测; 打包页人工核对 (维护者); 文档站打包说明与 `runtime.loadJar` 条目补充打包应用的说明; 宿主 changelog 10 语言.
  - 结果 (2026-11-19, slim-build-options): 宿主 `eded42db2`. `ApkBuildLibrary.RUNTIME_DEX_COMPILATION` (label `Runtime DEX Compilation`, 别名 6 个, 不区分大小写匹配, 不列入普通库列表), 打包页 "打包内容" 中的勾选项加一行说明 (11 语言), 能力 `supportsDexCompilerAddon` 缺失时不显示也不写入. 预检 `BuildPrecheck.findRuntimeDexLoads`: 页面载入时扫描源码, 有 `loadJar(` / `loadAar(` / `loadDex(` 且未勾选时该项下方提示文件与调用, 点打包时每个源提示一次, 可继续打包, 不自动勾选 (D11). 文档站 `d7ba8cc5` (projectConfig "打包内容" > "运行时 DEX 编译", libs 表格, 常见问题; runtime.loadJar / loadAar 与 "动态加载注意事项"), 离线同步 `a5da1960` / 插件 `6ab4901`; 宿主 changelog 10 语言 (含上一批未登记的模板不带 R8 与项目 jar / aar 预编译, 并成一条). 验收: 单测 `ApkContentOptionsTest`, `ApkBuildOptionCapabilitiesTest`, `BuildPrecheckTest`. 设备上该行要等 P2.4 合入后才有提供能力的插件, 本轮未在设备上显示; 打包页人工核对 (维护者) 待做. 证据 `evidence/p1.5-p2.6-p3.3-build-options-20261119.md`.
- [x] P2.7 回归与结论. P0.4 冒烟全套在 API 24 AVD, API 28 / 31 / 33 真机, API 35 16 KB AVD 上通过 (默认选项与勾选两种); 体积证据; `core.plugin.dex` / `r8` / `jvm` 与存根 `org.autojs.plugin.r8compiler` / `dexcompiler` / `jvmsource` 在 inrt 的去留结论 (能移的并入 P6.4). 验收: 证据文件; 看板登记结论.
  - 结果 (2026-11-19, slim-regress): 构建出自隔离克隆 (宿主 `a92542844` appDebug 6642, 测试包与冒烟脚本 `eb0a69e97`, 模板插件 `917294e` 配 Runtime Kit 6642). 冒烟 (远程打包 smoke + minimal, 每轮 25 项) 默认 / 勾选 "运行时 DEX 编译" 两轮: AVD_API_24 (x86), G8441 API 28, XQ-AT72 API 31, Redmi API 33, AVD_API_35_16K (x86_64) 全部 25 / 25; 16K 的勾选轮第三次通过, 前两次各有一项失败, 都与打包逻辑无关 (模板插件 debug 进程在 ART JIT 线程 SIGSEGV; 一次通知权限检查失败). 默认: 8 个 dex, 不含 D8 与 API 数据库, 项目内 jar / aar 可加载, 运行期 class jar 报 D17 的错误; 勾选: 10 个 dex (附加件为 classes9 / classes10), 含 D8 与 `new_api_database.ser`, 运行期 class jar 加载成功. 体积: minimal (arm64) 默认 32,936,478 / 勾选 39,666,564 字节 (+6.42 MiB); 模板 arm64 32,710,973 (比 P2.3 +151,188, 来自之后新增的文案与代码); 报告 `evidence/size-p2.7-2026-11-19.md`. 去留结论: 三个插件服务都要求签名级权限 `org.autojs.permission.PLUGIN`, 打包应用拿不到, inrt 里经插件提供方的路径全部走不通. `com.legacy.android.dx` 与 `core.plugin.dex` 中本地 D8 用的 7 个类留在 main ("运行时 DEX 编译" 附加件要用); `core.plugin.dex` 的提供方部分, `core.plugin.r8`, `core.plugin.jvm` 与三个存根并入 P6.4 (五个包约 0.75 MiB 原始 DEX, 折合 APK 约 0.3 MiB), 前提是先拆接口; 本卡不移动代码. 证据 `evidence/p2.7-p3.4-regress-20261119.md` (另含批次 3 未覆盖项的补测).

### P3 保留语言 (插件为主 + 宿主打包页; 依赖 P0)

- [x] P3.1 实测与原型 (插件仓库, JVM). 用 ARSCLib 对模板的 resources.arsc 量出每种语言的字节; 写裁剪原型: 保留默认资源与所选语言, 删除其余语言的配置并整理字符串池. 验收: JVM 测试对模板样本裁到 {默认, zh} 与 {默认} 两种, 产物能被 aapt2 dump 正常读取, 给出字节数; 结论回填第 1 节与附录 B Q6 的数字.
  - 证据 (E2): 插件 1e27fab `RemoteApkLocaleTrimmerTest.runtimeKitTemplateTrimsToChineseAndEnglish` (插件 runtime-kit/template.apk, 2026-09 的 6.8.0 早期模板, 只用于验证裁剪逻辑): resources.arsc 3,188,600 -> {默认, zh} 1,565,472 / {默认} 1,419,184 / {默认, zh, en} 1,630,940 字节; 放回模板后 aapt2 (build-tools 37.0.0) `dump resources` / `dump configurations` / `dump xmltree` 正常, 去掉语言配置后的 dump 与原模板逐行相同. 10-31 的 inrt 构建 4,453,552 -> {默认, zh} 1,859,916 / {默认} 1,620,568 / {默认, zh, en} 1,956,140. 各语言字节与做法见 `notes/inrt-slim/p3-arsc-measurements.md`. 要点: ARSCLib 1.3.8 删配置前要先把每个 Entry 置空, 否则字符串池不收缩 (只省约 0.6 MiB); 模板的 res 文件名已缩短 (`res/Br.xml`), 带语言的文件只能按 arsc 引用反查.
- [x] P3.2 插件实现. `locales` 字段: 缺省或空 = 全部保留; 默认资源始终保留; 保留了任何非英文语言时 `en` 也保留 (避免多语言偏好的设备错选语言); 同步处理 `res/` 下带语言限定的文件与 `res/xml/locales_config.xml` (系统的应用语言列表只列保留的语言); 能力声明加标志. 验收: 插件单测 (裁剪, 清单与 xml 一致性); 产物安装成功并可启动 (设备, 与 P3.4 同轮); 插件 changelog 10 语言.
  - 证据 (E2): 插件 1e27fab (1.3.0, 未发布): `RemoteApkLocaleSelection` / `RemoteApkLocaleTrimmer`, `RemoteProjectConfigParser` 读 `locales`, 裁剪放在换图标之后, `zhao.arsceditor` 包名重写之前 (单测验证重写能读裁剪后的表); 能力标志 `supportsProjectLocales`; 单测 `RemoteApkLocaleSelectionTest` (8) 与 `RemoteApkLocaleTrimmerTest` (4) 通过. 契约写在插件 `docs/remote-build-protocol.md` 3.3.1 与 `notes/inrt-slim/p3-locales-contract.md`: 取值是 `language[-Script][-REGION]` (宿主 `Language.languageTag`), 缺省 / null / 空 = 全部保留, 非空时总是加 `en` (默认资源里有 158 条中文旧字符串), 未知标签忽略并写进 warnings, 不合语法则构建失败. "产物安装成功并可启动" 一项留给 P3.4 同轮的设备验收, 本条未做设备测试.
  - 设备 (2026-11-19, slim-regress): "产物安装成功并可启动" 已在 P3.4 同轮验证 (AVD_API_35_16K x86_64, 模板插件 `917294e`), 见 P3.4.
- [x] P3.3 宿主打包页. project.json `locales` 字段 (S5), 打包页 "保留语言" 多选 (默认值见 D10: 全部保留; 11 语言文案), 随 ProjectConfig JSON 传给插件; 插件无此能力时不显示. 验收: 单测 (序列化, 旧项目文件不变); 打包页人工核对 (维护者); 文档站打包说明; 宿主 changelog 10 语言.
  - 结果 (2026-11-19, slim-build-options): 宿主 `eded42db2`. `locales` 字段 (缺省或空 = 全部保留, D10; 全部选中时不写; 英文固定保留), 打包页 "保留语言" 摘要一行 ("全部语言" 或所选语言名), 点开多选对话框 (英文不可取消, "全部语言" 按钮), 能力 `supportsProjectLocales`; 载入时识别 zh-CN / zh-TW / zh-HK 等写法. 文档站 projectConfig 的 `locales` 条目. 验收: 单测 `ApkContentOptionsTest` (选中与写入规则), `ProjectConfigApkContentsTest` (序列化, 旧项目文件不变; 需要 Android, 放 androidTest, 未在设备上跑); 设备: `locales` = zh-Hans + en 的 minimal 在两台安装并运行, 体积 32,833,965 -> 29,642,742 字节 (Redmi, -3.04 MiB), arsc 5,351,348 -> 2,173,792, 语言表只剩默认 / zh / en; 打包页截图 (中英文, 收起 / 展开 / 对话框) 在证据目录; 打包页人工核对 (维护者) 待做. 证据 `evidence/p1.5-p2.6-p3.3-build-options-20261119.md`.
- [x] P3.4 设备验收与体积. 只留中文与英文的打包应用: 系统语言为中文 / 英文时文案正确; 系统语言为被裁语言 (日文, 阿拉伯文) 时回落英文且布局方向正常; 系统设置的应用语言列表只列保留语言; 打包应用自己的设置页里如有语言项, 只列保留语言. 验收: 设备证据; 打包产物字节与默认选项的对比.
  - 结果 (2026-11-19, slim-regress): 在 AVD_API_35_16K 上远程打包 minimal, `locales` = zh-Hans + en (模板插件 `917294e` universal 带附加件), 冒烟 7 / 7 (含 P3.2 的 "产物安装成功并可启动"). 体积: 29,737,046 字节, 同一 AVD 上默认选项 32,956,940, 少 3,219,894 (3.07 MiB); Redmi 打包页产出的 arm64 产物 29,716,584 / 默认 32,936,477, 少 3,219,893. `aapt2` 的 locales 为 `--_--` en zh, `locales_config.xml` 只剩 zh 与 en. 切换系统语言 (AVD_API_33 x86_64, 经 `app_process` 调用 `updatePersistentConfigurationWithAttribution` 原地切换, 设置页首屏 22 条文案): zh-CN 22 / 22 中文, en-US 22 / 22 英文, ja-JP 与 ar-EG 都回落英文 22 / 22, ar-EG 为 RTL 布局 (工具栏标题与设置项在右, 开关在左). 系统的应用语言页 "所有语言" 只列 English 与 简体中文 (API 33 与 API 35 相同); API 33 的 "建议的语言" 另列当前系统语言, 属平台行为, 选它同样回落英文. 打包应用的设置页没有语言项, 不适用. RTL 下英文分类标题靠左, 登记 Q48 并按推荐先行修复 (宿主 `459d56b3f`, 复测通过). AVD_API_35_16K 三次在客体重启 (zygote, 整机, system_server) 时模拟器进程崩溃 (exit 139), 四种语言因此改在 AVD_API_33 上跑完. 证据 `evidence/p2.7-p3.4-regress-20261119.md`.

### P4 宿主界面簇移出 (宿主; 依赖 P0.2, P1.1 - P1.3; D8)

- [x] P4.1 名单定稿与引用点清单. 用 P0.2 的工具在当前 HEAD 重算宿主界面簇 (起点是 research-06 的 23 个包), 把 "引用方本身也是宿主专用" 的包并入 (候选: `app.tool`, `core.pref.deploy`, `core.accessibility.codegen`, `core.plugin.center.wizard`, `ui.filechooser`, 以及 D15 的 `ui.companion` (伴生包界面, 1,477 KiB, 名单 `[host-ui-candidate]` 组), 逐个确认; `ui.floating` 要拆开 (P1.4): 悬浮按钮 (`CircularMenu` 等) 随簇移走, `ui.floating.layoutinspector`, `FullScreenFloatyWindow`, `FloatyWindowManger` 是 `app.sendBroadcast` 布局分析名字的后端 (D9), 留在 main 或下沉), 得到定稿名单与引用点清单, 每个引用点标注处置方式: 下沉被引的小类到非界面包 / 改为接口注册 (S2) / 引用方并入簇 / 删除死代码. 验收: 清单入库 evidence, 簇外引用类数与预计改动文件数; 涉及脚本表面或行为取舍的登记附录 B.
  - 结果 (2026-11-19, slim-p4-cut): 定稿名单 `tools/size/inrt-host-ui-cluster.txt` 7 组 47 个条目 (另有 86 个 `!` 排除项留在 main), 684 个顶层类, 类字节 15,567 KiB (inrtRelease 的 17.8%). 候选逐个确认: `app.tool`, `core.pref.deploy`, `ui.filechooser`, `ui.companion` 并入; `core.accessibility.codegen` 只并入 `codegen.store` (Q42), `core.plugin.center.wizard` 只并入对话框 3 个类; `core.companion.unattended` 与 `CompanionPackProvider` 随 `ui.companion` 并入 (Q43); 另有 17 个只被簇内使用的条目 (61 个类) 随簇移走. `ui.floating` 拆开: 悬浮按钮 (`CircularMenu` 等与新拆出的 `CircularMenuManager`) 随簇移走, `layoutinspector`, `FullScreenFloatyWindow`, `FloatyWindowManger` (只剩 `addWindow` / `getWindowType`), `LayoutFloatyWindow`, `WindowSwitchingDialog` 与 `codegen` 的 4 个对话框类留在 main. 簇外引用类: 研究口径的 P0 基线 118 个 (不计 ViewBinding 102), 定稿名单在切断前 49 个 (保留代码 33, ViewBinding 16); 33 个引用点逐个标注处置方式 (下沉 / S2 / 并入 / 删除死代码), 预计改动 29 个引用方的代码另加被引类的调用方. 新待决 Q42 - Q45. 证据 `evidence/p4.1-p4.2-host-ui-cluster-20261119.md`. D23 (2026-11-19, slim-q42-q47, 宿主 896308137; Q42 改选 B): 布局分析的 "生成代码" 整体并入, 即整个 `core.accessibility.codegen` 与去掉 4 个排除项后的 `ui.floating.codegen`, 名单变为 47 个条目, 82 个排除项, 746 个顶层类, 类字节 16,580 KiB (19.0%); 证据第 7 节.
- [x] P4.2 切断引用点 (不搬文件). 按清单分组提交 (建议: 通知与权限回到主界面的入口; 抽屉工具项 `app.tool`; 编辑器字体下载与偏好枚举的下沉; 设置导入导出引用的快捷方式与颜色库实体; 插件安装向导; 其余). 验收: `inrt_reach_report --assert-no-refs <界面簇名单>` 通过; `:app:testAppDebugUnitTest` 相关包通过; 宿主冒烟 (抽屉各工具项, 权限引导后返回主界面, 编辑器字体下载, 设置导出再导入含快捷方式与颜色库, 插件安装向导) 通过; P0.4 冒烟通过.
  - 结果 (2026-11-19, slim-p4-cut): 分 7 组提交 663881bc9 (名单与门禁), 2a8c21567 (共用声明拆出簇内文件), b066901b2 (颜色选择与预置颜色库下沉), 739a7e0df (回收站回调与对话框返回处理), 50be6ce20 (无障碍事件, 日志页, 工具栏透明度), f21380009 (设置导出与快捷方式读取器), a6c7d9468 (S2 登记点 `HostUi`, app 风味登记 `AppHostUi`, 悬浮按钮管理拆到 `CircularMenuManager`), 共 95 个文件 +1,499 / -919 行 (代码 90 个, 新增 11 个); 另有 bff1e7b81 与 884f02e17 (宿主冒烟 `HostUiSmokeDeviceTest` 与 `host_pages_check.py --suite host-ui`). 门禁 `inrt_reach_report.py --assert-no-refs tools/size/inrt-host-ui-cluster.txt --allow-databinding` 通过: 簇内 684 个类在 inrtRelease 中全部不可达 (切断前直接引用 23 个, 传递可达 549 个), 簇外引用方 49 -> 16, 只剩 main 布局引用簇内自定义 View 的 16 个 ViewBinding 类 (P4.4 随布局处理; 试搬后 inrtRelease 只剩这 16 个类的错误). 单测: 每组提交都编译通过; `StaticReferenceGuardTest` 通过; appDebug 的 `ScriptModuleArityTest` (camera 模块 4 项) 与连带的 `PickResultTypeInitOrderTest`, inrtDebug 的 6 个失败类都在基线 7466e85b7 上同样失败 (积压). 设备冒烟 (只读 AVD_API_33, 克隆构建的 6642 debug 宿主, 真机未使用): P0.4 冒烟 21 项全部通过, 入口 5 / 5, 宿主页面 13 / 13, 新增的 host-ui 冒烟 16 / 16 (抽屉悬浮按钮, 插件安装向导的两种入口, 设置导出再导入的快捷方式与颜色库, 编辑器字体下载等), 已有的抽屉, 权限向导返回, 插件向导与悬浮菜单设备测试 22 / 22. 宿主行为不变; 打包应用两处可见差异登记 Q45. P4.3 的搬迁清单 `evidence/p4.2-move-list-20261119.txt` (源文件 493 个: main 489 -> `src/app/java`, debug 3 -> `src/appDebug/java`, release 1 -> `src/appRelease/java`; 共用测试 217 个 -> `testApp` / `androidTestApp`), 在途改动的风险与 P4.4 / P4.5 前提见证据第 5 节. D23 后: 门禁照样通过 (簇内 746 个类全部不可达, 簇外引用方仍为 16 个 ViewBinding 类); 搬迁清单改由 `tools/size/inrt_move_list.py` 生成, 以该工具在搬迁时的输出为准, 入库的清单只是快照 (D23 时源文件 524 个: main 520, debug 3, release 1; 共用测试 270 个).
- [ ] P4.3 搬迁 (D29: 不约固定时段, 维护者在其他主题的宿主批次间隙对调度会话说 "现在搬" 后发卡; 按 D22 排在 ui-theme 批次 2 之前). 在 `locks.md` 登记后, 先运行 `py -3.12 -I tools/size/inrt_move_list.py --check docs/inrt-slim/evidence/p4.2-move-list-20261119.txt` (不一致时以重新生成的清单为准), 把名单内的包 `git mv` 到 `app/src/app/java`, 对应的 ViewBinding 布局按 P4.4 一起移或保留; 不移动带有他人未提交改动的文件 (先与其所属会话协调). 验收: `:app:assembleInrtRelease` 与 `:app:assembleAppDebug` 通过; 模板 DEX 里这些包为 0 (体积报告, 预期代码约 -1.18 MiB: 定稿名单 (含 D23) 在 af0ac2d40 + D23 的 inrtRelease 中 DEX 归属 3.18 原始 MiB, 按 DEX 压缩比 0.370 换算; 其中 23 个包 2.44 原始 MiB, 并入的包与类 0.74 原始 MiB, D23 约占 0.07 MiB; 原估计 -0.94 MiB 只算 23 个包在 P0.1 / P0.2 基线的 2.50 原始 MiB, 证据第 7 节); `:app:testAppDebugUnitTest` 全量与宿主冒烟通过; 宿主 `AGENTS.md` 增加一节说明源集布局 (宿主专用代码放 `src/app/java`, 新增宿主专用组件声明在 app 风味清单, 门禁脚本的用法); 在途主题的看板调度备忘里各加一行路径变化提示 (由调度会话做).
- [ ] P4.4 资源随迁. 只被 app 风味引用的 layout / menu / xml / 非图标集 drawable 移到 `app/src/app/res`; 依据 inrt 变体的 lint `UnusedResources` 加 `git grep` 复核 (脚本按名字引用的 drawable 图标集, `res/anim`, 示例引用的资源留在 main; 经验见旧 roadmap P6.6). 验收: inrt 模板 `res/` 条目数与字节的前后对比; `:app:assembleAppRelease` 通过, 宿主界面冒烟无缺资源崩溃; 打包应用按名字引用 drawable 的样例通过.
- [ ] P4.5 字符串迁移 (D5). 工具 `tools/size/inrt_string_owner.py` 给出每条 string 的归属 (只被 `src/app` 引用 / 被 main 引用 / 未引用), 只被 app 风味引用的移到 `app/src/app/res/values*/strings.xml` (11 个目录同步, 按 name 升序; `strings_donottranslate.xml`, `plurals.xml` 同理); 脚本或运行时按名字取字符串的用法先核对. 验收: inrt 模板 resources.arsc 字节的前后对比 (各语言); `ApplicationTextPunctuationTest` 与 `.python/check_translations.py` 通过; 打包应用自己的页面 (设置页, 日志页, 权限申请, 错误对话框) 在中文, 英文, 阿拉伯文下文案完整 (设备).

### P5 第一步收口 (宿主 + 插件)

- [ ] P5.1 配对产物. 用 6.8.1 发布候选生成 Runtime Kit; 模板插件更新 `runtime-kit/`, `compat-matrix.json`, 版本号, changelog, 契约文档; 插件 `:app:assembleDebug :app:testDebugUnitTest` 与仓库检查通过. Runtime Kit 发布到 AutoJs6-Runtime-Kits 与插件发版是维护者待办.
- [ ] P5.2 回归矩阵. P0.4 冒烟全套 x 设备 (API 24 AVD, API 28 / 31 / 33 真机, API 35 16 KB AVD, API 37 AVD, 一台 ColorOS 或 HyperOS) x 选项组合 (默认; 取消两个服务; 只留中文与英文; 勾选运行时 DEX 编译; 全部最小). 验收: 矩阵表入库 evidence, 失败项逐条有处置.
- [ ] P5.3 文档与声明. 文档站: `app.startActivity` 在打包应用里的行为, 打包页三个新选项, `runtime.loadJar` / `loadAar` 在打包应用里的说明, 打包应用里不可用的宿主类; 按 AGENTS.md 流程生成并同步离线文档; d.ts 有变化时发布. 验收: 生成脚本与检查通过, 提交 hash.
- [ ] P5.4 体积汇总与发布检查. 基线 -> P1 -> P2 -> P3 -> P4 的模板与最小样例字节汇总 (`evidence/size-summary-<日期>.md`); `docs/dev/apk-size-maintainer-checklist.md` 增加 inrt 一节 (发版前跑 `inrt_manifest_audit` 与体积对比, 模板增长超过 5% 时说明原因).

### P6 宿主逻辑块逐块评估 (第二步; 每条先出评估, 维护者拍板后在本节追加实施条目)

评估条目的产出: 该块里哪些是宿主专用, 哪些是脚本 API 的后端; 切断点清单与预计改动量; 代码 / 资源 / 依赖的预期收益 (用 P0 的工具量); 风险; 推荐方案. 结论登记附录 B.

- [ ] P6.1 `core.plugin.center`: 插件中心界面与插件发现 / 启用状态等公共逻辑的拆分 (被 60 个保留类引用). 主清单的 `<queries>` 在 P1 没有改 (P1.4: 插件发现用的 `org.autojs.plugin.INFO` 打包应用也要), 只服务宿主的查询条目随对应代码在 P6 移到 app 风味清单.
- [ ] P6.2 文件管理逻辑: `model.explorer`, `core.plugin.explorer`, 相关的 `ui.common` 对话框.
- [ ] P6.3 `storage` (回收站, 版本历史, 相关数据库), `apkbuilder` (密钥库数据库, 远程构建客户端), `network` (更新检查).
- [ ] P6.4 编译链: `core.plugin.typescript` (打包应用是否在运行期编译 TS), `core.plugin.dex` / `jvm` / `r8`, 以及只服务宿主的插件 API 存根 (`org.autojs.plugin.r8compiler`, `dexcompiler`, `jvmsource`, `packagearchive`, `apkbuilder`, `editor`, `explorer`) 改为 app 风味依赖. P2.7 结论 (2026-11-19): `core.plugin.dex` 只移出插件提供方部分 (`AndroidDexCompilerRuntime` 协调器, 传输, 选择加入, 实验开关, 持久缓存, 设置), 本地 D8 用的 7 个类 (`DexCompilerLocalD8Plan`, `DexCompilerRetainedInput`, `DexCompilerLocalRuntimeLibraryFingerprint`, `DexCompilerRuntimeDecision`, `DexCompilerRuntimeDiagnostics`, `DexCompilerVerifiedArtifact`, `DexCompilerClasspathDecisionRunner`) 与 `com.legacy.android.dx` 留在 main; `core.plugin.r8` 移出后 `ScriptRuntime` 的 `loadJarWithR8` 与 retrace 在 inrt 报不可用, `AndroidClassLoader.loadR8CompilerDexZip` 一并移出; 先拆接口, main 里的引用方清单见 `evidence/p2.7-p3.4-regress-20261119.md`.
- [ ] P6.5 inrt 已关闭的通道: Python (`script/PythonRuntimeChannelPolicy.kt` 在 inrt 返回 false; `core.plugin.python` 与存根约 0.3 MiB 归属 DEX) 及其他带 `isInrt` 早退的功能, 逐个核对后列出可移出的代码.
- [ ] P6.6 只被宿主使用的第三方库改为 app 风味依赖: 逐个给出脚本侧使用证据 (文档, 示例, 常见脚本用法) 与体积; 初始候选 apksig (0.20 MiB 归属), wdullaer 日期时间选择器 (0.07), markwon / commonmark (0.17), zxing (0.30), android-job (0.06). jsoup, okhttp, glide 等脚本常用库默认保留.
- [ ] P6.7 宿主设置项 (`core.pref`) 与打包应用设置页的边界: 打包应用用得到的设置键与界面项, 其余随宿主设置页移出.
- [ ] P6.8 research-04 之后新增的逻辑包 (D15): `core.companion` (伴生包的应用与导出逻辑, 1,060 KiB) 与 `core.debug` (899 KiB, 有 27 个名单外引用方; 先确认它是否为打包应用远程调试 (3-Probe) 的后端, 是则保留并只评估其中的宿主专用部分).

### P7 收尾

- [ ] P7.1 门禁常态化. `inrt_manifest_audit`, `inrt_reach_report --assert-no-refs`, 模板体积增长阈值接入推送前检查或 CI; 文档说明新增宿主专用代码时的放置规则.
- [ ] P7.2 汇总. 两步的体积, 清单, 代码归属的最终报告; 回填第 1 节; 看板收尾.

---

## 附录 A. 决策记录 (维护者选择题, 2026-11-14 起; 原始记录在 `notes/inrt-slim/brief.md`)

| 轮 | 问题 | 所选项 | 对应 |
| --- | --- | --- | --- |
| 1 | 推进方式 | 立项为 roadmap 主题 | D1 |
| 1 | R8 / D8 编译器 (模板内约 5.5 MiB) | 默认不带, 可勾选; 打包时预编译项目 jar | D3 |
| 1 | 宿主专用代码拆分的程度 | 先做低耦合的, 高耦合的逐块评估 | D4 |
| 1 | 字符串资源 | 保留语言选项与宿主专用字符串迁移都做 | D5 |
| 2 | Q1 `app.startActivity` 页面名 | 映射到打包应用自己的页面, 其余报错 | D6 |
| 2 | Q2 无障碍 / 通知监听服务声明 | 打包页勾选项, 默认保留 | D7 |
| 2 | Q3 发版节奏 | 分两步, 不卡 6.8.1 | D1 |
| 3 | Q4 宿主界面簇 | 排进第一步末尾, 不卡发版; 先切引用点, 再在指定时段搬迁 | D8 |
| 4 | Q6 "保留语言" 的默认值 (2026-11-18) | 全部保留 | D10 |
| 4 | Q7 预检发现 `loadJar` / `loadAar` / `loadDex` 而未勾选 "运行时 DEX 编译" (2026-11-18) | 只提示, 由用户决定 | D11 |
| 5 | Q13 有 R8 时生成类是否也先走旧版 dx (2026-11-18) | A 是, 所有 API 级别都先走旧版 dx, D8 只作回退 | D12 |
| 5 | Q17 模板插件这次的版本号 (2026-11-18) | A 1.3.0, P1.6 / P2.4 并入同一版本 | D13 |
| 5 | Q18 `locales` 里有模板没有的语言 (2026-11-18) | A 忽略该项并在 warnings 里列出 | D14 |
| 6 | Q9 research-04 之后新增的清单组件与包归入哪些条目 (2026-11-18) | A: 打开方式活动并入 P1.1, 其余 B 类组件并入 P1.3, `ui.companion` 进 P4.1 候选, `core.companion` / `core.debug` 进 P6 | D15 |
| 6 | Q8 打包页默认签名方案 (2026-11-18) | A: 保持 "V1 + V2" | D16 |
| 7 | Q26 不带 D8 的打包应用遇到运行时才出现的 class jar 时是否先试旧版 dx (2026-11-19) | A 保持现状: 不试, 直接提示 (已实施) | D17 |
| 7 | Q27 项目内的 `.aar` 打包时怎么处理 (2026-11-19) | A 保持现状: 打包时预处理为 DEX `classes.jar` (已实施) | D18 |
| 8 | Q31 打包页三个新选项怎么排布 (2026-11-19 17:00) | A 保持现状: "支持库" 之后的 "打包内容" 一段 (已实施) | D19 |
| 8 | Q32 横屏时 "保留语言" 对话框的说明挤掉语言列表 (2026-11-19 17:00) | A 说明缩成一句, 各语言体积只写在文档里 | D20 |
| 8 | Q36 选中 "运行时 DEX 编译" 而模板插件没有附加件 (2026-11-19 17:00) | A 保持现状: 原样打包并写进 warnings (已实施) | D21 |
| 8 | Q41 P4 与 ui-theme 的先后 (2026-11-19 17:00) | A P4 先, ui-theme 批次 2 等 P4.3 搬完 | D22 |
| 9 | Q42 布局分析的 "生成代码" 是否留在打包应用 (2026-11-19 20:51) | B 整个并入宿主界面簇, 打包应用的布局分析不再提供 (非推荐项) | D23 |
| 9 | Q43 `core.companion.unattended` 与 `CompanionPackProvider` 是否随 `ui.companion` 并入簇 (2026-11-19 20:51) | A 并入 (推荐项, 已实施) | D24 |
| 9 | Q44 P4.2 下沉的小类放在哪里 (2026-11-19 20:51) | A 就近放到非簇包, 名字不变 (推荐项, 已实施) | D25 |
| 9 | Q52 P4.3 搬迁什么时候做 (2026-11-19 20:51) | A 不约固定时段, 等维护者说 "现在搬" 再发卡 (推荐项) | D29 |
| 10 | Q45 打包应用里 S2 默认实现的可见差异 (2026-11-19 20:59) | A 保持现状 (推荐项, 已实施) | D26 |
| 10 | Q47 打包成功时怎样提示 D14 / D21 (2026-11-19 20:59) | B 构建结果加结构化字段, 宿主按字段显示 (非推荐项) | D27 |
| 10 | Q48 RTL 系统语言下设置页分类标题靠左 (2026-11-19 20:59) | A 标题加 `textAlignment="viewStart"` (推荐项, 已实施) | D28 |
| 10 | Q53 等 P4.3 期间是否提前发第二步 P6 的评估卡 (2026-11-19 20:59) | A 先不发, 按原排期 (推荐项) | D30 |
| 11 | Q54 脚本 API `ApkBuilder` 打包成功时是否也给出 D14 / D21 的两项 (2026-11-20 01:07) | A 保持现状, 脚本 API 不扩大 (推荐项, 已先行, 无需改动) | D31 |

第 1 - 8 轮与第 11 轮全部为推荐项; 第 9 / 10 轮的 Q42 与 Q47 是维护者选的非推荐项 (不要建议改回), 其余为推荐项.

## 附录 B. 待决事项

格式: 编号, 问题, 选项 (标出推荐项与是否已先行), 影响的条目, 改选的返工量.

| 编号 | 问题 | 选项 | 影响 | 改选返工 | 状态 |
| --- | --- | --- | --- | --- | --- |
| Q5 | P2.1 实测发现旧版 dx 在某些 API 级别不能转换生成类时, 模板靠什么转换? | 等 P2.1 的数据再出题. 预想选项: A 从 r8 jar 派生只含 D8 的精简包放进模板 (体积待估); B 模板保留完整 R8, 放弃 D3 的默认不带; C 仅在失败的 API 级别上要求勾选 | P2.2 - P2.7 | 取决于结论 | 已关闭 (2026-11-18: P2.1 全部通过, S4 成立, 不需要备选) |
| Q6 | "保留语言" 的默认值? | A 全部保留 (推荐, 旧项目与新项目行为都不变, 体积不变); B 新项目默认只留默认英文加中文 (P3.1 实测: 10-31 模板省 2.38 MiB, 9 月模板省 1.49 MiB; 只留英文省 2.61 / 1.62 MiB), 旧项目不变; C 新项目默认跟随打包时宿主的界面语言加英文 | P3.3 | 只改默认值与文案, 很小 | 已决 (2026-11-18, A, 推荐项, 记为 D10); 实测数字供用户文档与文案参考 |
| Q7 | 预检发现项目源码用到 `loadJar` / `loadAar` / `loadDex` 而未勾选 "运行时 DEX 编译" 时? | A 只提示, 由用户决定 (推荐: 项目内的 jar 已被预编译, 多数情况不需要勾选); B 自动勾选并提示; C 不预检 | P2.6 | 只改预检逻辑, 很小 | 已决 (2026-11-18, A, 见 D11) |
| Q8 | 打包页默认签名方案 "V1 + V2" 是否改为只用 V2? (P0.1 发现: 最小样例比模板大约 215 KiB, 主要是 V1 签名的 MANIFEST.MF / CERT.SF, 压缩约 238 KB; minSdk 24 的设备都支持 V2) | A 保持现状 (推荐, 未先行也无需先行: 不属于本路线图的条目, 改默认值可能影响仍按 V1 校验的分发渠道或工具, 每个应用只省约 0.23 MiB); B 新项目默认只用 V2, 旧项目不变 (省约 0.23 MiB / 个); C 默认改为 V2 并在打包页说明 V1 的用途 | 不影响现有条目; 选 B / C 时另加一条 (打包页默认值, 11 语言文案, 宿主 changelog 10 语言) | 很小: 一个默认值与文案 | 已决 (2026-11-18, A, 推荐项, 记为 D16: 保持 "V1 + V2", 不加条目) |
| Q9 | research-04 之后新增的清单组件与包归入哪些条目? (P0.2 / P0.3 发现: A5 `ui.companion.apply.CompanionPackOpenActivity` exported 并声明 VIEW zip / octet-stream, 每个打包应用都出现在这类文件的打开方式里; B 类新增 `CompanionPackApplyActivity` 与插件中心 P17 的 `PluginAboutActivity` / `PluginSettingsActivity` / `PluginSettingsBridgeActivity`; 包 `ui.companion` 1,477 KiB, `core.companion` 1,060 KiB, `core.debug` 899 KiB, 见 1.3 / 1.4) | A (推荐, 未先行) `CompanionPackOpenActivity` 的声明并入 P1.1 (只把声明移到 app 风味清单, 类随 P4 / P6 移), 其余 B 类组件并入 P1.3; `ui.companion` 作为 P4.1 的界面簇候选, `core.companion` 与 `core.debug` 并入 P6 逐块评估 (`core.debug` 有 27 个名单外引用方, 可能是打包应用远程调试的后端, 先确认); B 组件同 A, 三个包都留到 P6 再评估; C 全部留到 P6 (6.8.1 的打包应用仍会出现在 zip 文件的打开方式里) | P1.1, P1.3, P4.1, P6; 名单 `inrt-manifest-allowlist.txt` 与 `inrt-host-only-packages.txt` 的分组 | 小: 条目文字与名单分组; A5 的声明移走是 P1.1 内一处清单改动 | 已决 (2026-11-18, A, 推荐项, 记为 D15; P1.1 / P1.3 / P4.1 / P6.8 的条目文字与名单分组已按此改写) |
| Q13 | 有 R8 时 (宿主, 以及勾选了 "运行时 DEX 编译" 的打包应用), API 26+ 的生成类是否也先走旧版 dx, D8 只作回退? | A 是, 所有 API 级别都先走旧版 dx (推荐: P2.1 实测首次创建适配器快 2.8 - 8.2 倍, 例如 XQ-AT72 71 / 461 ms, Redmi API 33 191 / 1567 ms, 其后每个类快 2.4 - 4.8 倍; 打包应用勾选与不勾选时走同一路径; 生成类都是 class 48, D8 回退很少用到); B 保持现状, 只在 R8 不在场时走旧版 dx (宿主行为完全不变) | P2.2 (`convertGeneratedToDexJar` 的门槛与相应单测 / 设备用例), `docs/dev/evidence/loadjar-d8-api24-20261101.md` 的转换路径表 | 很小: 一个条件与相应用例, A 与 B 互改都只是改回条件 | 已决 (2026-11-18, A, 推荐项, 记为 D12) |
| Q17 | 模板插件这次的版本号? | A 1.3.0 (推荐, 已先行: 新增能力标志与打包选项, 按 SemVer 升 minor; 同批插件侧条目 P1.6 / P2.4 并入同一版本) / B 1.2.28 | P3.2, P1.6, P2.4, 插件发版 | 改 version.properties 两个版本名与 10 语言 changelog 的版本键, 很小 | 已决 (2026-11-18, A, 推荐项, 已实施, 记为 D13) |
| Q18 | `locales` 里有模板没有的语言 (语法正确, 例如 `pt`) 时? | A 忽略该项, 在构建结果 warnings 里列出, 其余照常 (推荐, 已先行: 打包页只列宿主语言, 出现时多半是手改 project.json 或新旧模板错配, 不值得让打包失败) / B 构建失败并提示 | P3.2, P3.3 | 插件一处判断与单测, 很小 | 已决 (2026-11-18, A, 推荐项, 已实施, 记为 D14) |
| Q26 | 不带 D8 的打包应用在运行时遇到 class jar (脚本运行时写出或下载的 jar, 项目内的 jar 已由 P2.5 预编译) 时, 是否先试旧版 dx? | A 不试, 直接给出提示错误 (推荐, 已先行: 旧版 dx 只接受 class 版本 51 及以下, 结果取决于 jar 由哪个 JDK 编出, 同一脚本换个 jar 就可能时好时坏; 提示指向 "运行时 DEX 编译" 或把 jar 放进项目) / B 先试旧版 dx, 失败 (例如 class 52+) 再给出提示 | P2.2, P2.6 (提示文案与文档) | 小: `AndroidClassLoader.loadJarWithoutD8` 与 `ClassFileDexer.convertToDexJar` 各一个分支, 加单测与设备用例 | 已决 (2026-11-19, A, 推荐项, 已实施, 记为 D17) |
| Q27 | 项目内的 `.aar` 打包时怎么处理? | A 预处理 (推荐, 已先行): 把 `classes.jar` 与 `libs/` 下 jar 的类合成一个 DEX `classes.jar`, 去掉 `libs/` 下的 jar, 其他条目不变, 运行时 `loadAar` 照旧合并加载, 未勾选也能用 (冒烟 `loadAar` 已在 API 28 / 33 通过) / B 不处理, 用到 AAR 的项目要求勾选 "运行时 DEX 编译" (P2.4 的附加件) | P2.5, P2.6 (预检提示) | 小: 去掉 `ProjectJarDexer` 的 AAR 分支与相应用例, 冒烟 `loadAar` 改为期望拒绝 | 已决 (2026-11-19, A, 推荐项, 已实施, 记为 D18) |
| Q31 | 打包页三个新选项怎么排布? (维护者偏好: 打包页不要又长又平, "保留语言" 默认收成一行摘要) | A (推荐, 已先行) 在 "支持库" 之后新增一段 "打包内容": "保留语言" 与 "系统服务" 对齐成两行键值, 前者点开多选对话框 (英文固定勾选, 带 "全部语言" 按钮, 摘要 "全部语言" 或所选语言名), 后者点开就地展开两个勾选项与后果说明 (默认收起, 摘要 "全部声明" / "不声明: ..."); "运行时 DEX 编译" 是勾选项加一行说明, 项目源码有 `loadJar(` 等且未勾选时下方再加一行提示; 插件不支持的项不显示, 三项都不支持时整段不显示; 打包配置的 "固定字段" 多一项 "打包内容" (默认不固定, 使旧配置不覆盖 project.json) / B 各归原段: 保留语言放 "配置" 段, 两个服务放 "需要的权限" 段, 运行时 DEX 编译作为 "支持库" 的圆形勾选项 (与其他库一样没有说明) / C 三项收进一个默认折叠的 "高级选项" | P1.5, P2.6, P3.3 (`activity_build.xml`, `BuildActivity`) | B 约半天 (布局与状态同步), C 约 1 - 2 小时; 字段与插件不变 | 已决 (2026-11-19 17:00, A, 推荐项, 已实施, 记为 D19) |
| Q32 | 横屏时 "保留语言" 对话框的说明 (约 4 行) 占满可用高度, 10 种语言的列表被挤到看不见 (Redmi API 33 横屏截图; 竖屏未核对) | A (推荐) 说明缩成一句 (例如 "英文始终保留, 未选的语言从应用资源中删除"), 每种语言的体积只写在文档里 / B 去掉对话框说明, 在 "打包内容" 一段加一行说明 / C 保持现状 | P3.3 (`BuildActivity.showApkLocalesDialog`, `text_apk_locales_dialog_content` 11 语言) | 很小: 一条字符串 11 语言与重拍截图 | 已决 (2026-11-19 17:00, A, 推荐项, 记为 D20; 由 slim-regress 实施) |
| Q36 | 项目 `libs` 选中 `Runtime DEX Compilation`, 但模板插件所带的 Runtime Kit 没有可用的 `dex-compiler` 附加件时? (宿主只在插件声明 `supportsDexCompilerAddon` 时显示该选项; 出现时多半是手改 project.json 或新旧插件错配, 旧 Runtime Kit 的模板本来就带 R8) | A 模板原样打包, 在构建结果 warnings 里写明 (推荐, 已先行: 与 Q18 / D14 同一处理方式; 失败反而让旧插件打不了包) / B 构建失败并提示更新模板插件 | P2.4, P2.6 (宿主如何展示 warnings) | 很小: 插件一处判断与单测 | 已决 (2026-11-19 17:00, A, 推荐项, 已实施, 记为 D21) |
| Q41 | inrt-slim P4 (P4.2 切断 118 处簇外引用, P4.3 约 600 个文件 `git mv` 到 `app/src/app/java`) 与 ui-theme 主题 (批次 2 起按包改宿主页面) 改同一批文件, 先后怎么排? (调度层面的排期) | A (推荐) 现在做 P4.1 / P4.2, 维护者指定时段后做 P4.3 - P4.5; ui-theme 批次 1 可同时进行, 批次 2 等 P4.3 搬完 (6.8.1 的打包应用再省约 0.94 MiB) / B 只切引用点, 搬迁等 ui-theme 核心集迁移之后 / C P4 整体推迟到第二步 | P4.1 - P4.5, ui-theme 批次 2 的启动时机 | 无代码返工, 只改排期 | 已决 (2026-11-19 17:00, A, 推荐项, 记为 D22) |
| Q42 | 布局分析的 "生成代码" 是否留在打包应用? (P4.1 发现: `core.accessibility.codegen` 与 `ui.floating.codegen` 的对话框属于 `app.sendBroadcast` 的布局分析, 打包应用现在可用) | A (推荐, 已先行) 留在 main, 只把模型目录与下载设置 (`core.accessibility.codegen.store`, 只被宿主的 "生成代码" 设置页使用) 并入簇 / B 整个 "生成代码" 并入簇, 打包应用的布局分析不再提供生成代码 (脚本可见差异) | P4.1 名单, P4.3 | B 名单去掉 4 个排除项, 布局分析菜单的入口改为 S2, 小 | 已决 (2026-11-19 20:51, B, 非推荐项, 记为 D23; 已由批次 5 slim-q42-q47 实施 (宿主 896308137), 不要建议改回) |
| Q43 | `core.companion.unattended` 与 `external.companion.CompanionPackProvider` 是否随 `ui.companion` (D15) 并入宿主界面簇? | A (推荐, 已先行) 并入: 两者只被伴生包页面使用 / B 留到 P6 与 `core.companion` 一起评估 | P4.1 名单, P4.3, P6 | B 名单删两行, 很小 | 已决 (2026-11-19 20:51, A, 推荐项, 已实施 (宿主 663881bc9), 记为 D24) |
| Q44 | P4.2 下沉的小类放在哪里? | A (推荐, 已先行) 就近放到非簇包, 名字不变 (`theme.library`, `storage.history`, `core.accessibility` 顶层, `IntentUtils.App` 与 `ConsoleView` 的嵌套接口, 根包 `HostUi`) / B 新建统一的 host api 包集中存放 | P4.2 已提交的代码, P4.3 | B 约 11 个新文件改包名, 调用方改 import, 中 | 已决 (2026-11-19 20:51, A, 推荐项, 已实施 (宿主 2a8c21567 - a6c7d9468), 记为 D25) |
| Q45 | P4.2 的 S2 默认实现 (`HostUi.PACKAGED_APP`) 在打包应用里有两处可见差异: Python 长任务通知的点击从不可用的主页面改为打开日志页 (与前台服务通知一致); 内存诊断入口原来抛出 `ActivityNotFoundException`, 现在无动作. `console.launch` 等宿主页面入口仍无动作 (与此前相同). 怎么处理? | A (推荐, 已先行) 保持现状 / B `console.launch` 等也改为打开打包应用自己的日志页 | P4.2 `HostUi.PACKAGED_APP`, 脚本 `console.launch` 的文档 | B 改 `PACKAGED_APP` 几个函数与文档, 小 | 已决 (2026-11-19 20:59, A, 推荐项, 已实施 (宿主 a6c7d9468), 记为 D26) |
| Q47 | 打包成功时怎样把插件构建结果里的 D14 (模板没有的保留语言被忽略) 与 D21 (勾选了 "运行时 DEX 编译" 但 Runtime Kit 没有附加件) 告诉用户? (此前成功时插件的 warnings 一律不显示, 只在失败时连同错误列出; 脚本 API `ApkBuilder` 也只在失败时列出) | A (推荐, 已先行) 宿主识别这两条英文提示的开头, 在打包成功对话框里显示宿主的译文 (2 条字符串 11 语言), 其余 warnings (每次都有的 "lightweight builder" 一行, 打包前已确认过的兼容提示) 只写日志 / B 协议加结构化字段 (结果 extras 里的忽略语言列表与附加件缺失标志), 宿主按字段显示, 插件与宿主都改 / C 成功对话框原样列出插件的全部 warnings (英文, 每次都多一行轻量构建器说明) / D 只写日志 | P2.4, P3.2 的构建结果, 打包页成功对话框 | B 插件结果加两个字段与宿主读取, 约半天; C / D 改 `RemoteApkBuildClient` 一处, 很小 | 已决 (2026-11-19 20:59, B, 非推荐项, 记为 D27; 已由批次 5 slim-q42-q47 实施 (宿主 1e9e528d9, 模板插件 671ef51), 替换 A 的先行实现 (宿主 a92542844, 插件注释 917294e), 不要建议改回) |
| Q48 | 打包应用保留的语言不含当前的 RTL 系统语言 (如阿拉伯语) 时, 设置页的英文分类标题靠左, 设置项却靠右; 宿主在希伯来语等未翻译的 RTL 系统语言下也一样. 怎么处理? (原因: 宿主 `preference_category_custom.xml` 的标题只设了 gravity, 水平方向按英文的 LTR 段落取 start) | A (推荐, 已先行) 标题加 `android:textAlignment="viewStart"`, 跟随布局方向; LTR 布局与阿拉伯文字不变; changelog 6.8.1 fix 写 10 种语言 / B 保持现状 / C 插件在保留语言不含 RTL 语言时把打包应用的 `supportsRtl` 改为 false (脚本界面也不再镜像, 宿主自身的问题仍在) | P3.4, 宿主的设置类页面 (设置, 代码编辑器设置, 开发者选项, 插件中心设置等) 与打包应用设置页 | B 撤回一行布局与 changelog 条目, 很小; C 插件改清单约半天, 宿主是否仍修另定 | 已决 (2026-11-19 20:59, A, 推荐项, 已实施 (宿主 459d56b3f), 记为 D28) |
| Q52 | P4.3 搬迁 (源文件约 493 + 共用测试 217 个 `git mv`) 什么时候做? (D22 的后续; 出题时 plugin-center 有 5 个子会话在跑, 3-paper 与 jetbrains 的调度在活动, 近 4 天其他主题改过簇内 74 个文件) | A (推荐) 不约固定时段, 等维护者在其他主题的宿主批次间隙对调度会话说 "现在搬" 再发 P4.3 卡片 / 其余选项未选 (原题在调度会话的选择题里) | P4.3 - P4.5, ui-theme 批次 2 | 无 (只是排期) | 已决 (2026-11-19 20:51, A, 推荐项, 记为 D29; 调度会话出的题) |
| Q53 | 等 P4.3 期间是否提前发第二步 P6 的评估卡? | A (推荐) 先不发, 按原排期在第一步收口之后 / 其余选项未选 | P6.1 - P6.8 | 无 (只是排期) | 已决 (2026-11-19 20:59, A, 推荐项, 记为 D30; 调度会话出的题) |
| Q54 | 脚本 API `ApkBuilder` 打包成功时是否也给出 D14 / D21 的两项 (被忽略的保留语言, 运行时 DEX 编译附加件缺失)? (D27 只改了打包页的成功对话框; 现在 `ApkBuilder` 成功时不给出插件的任何提示, 失败时把 errors 与 warnings 的英文句子写进异常信息) | A (推荐, 已先行) 保持现状, 脚本 API 不扩大 / B `ApkBuilder` 加只读的结果访问 (例如 `getIgnoredLocales()` 与 `isDexCompilerAddonMissing()`, 读结构化字段), 文档站与 d.ts 同步, 写全各语言 | `ApkBuilder` 脚本 API, 文档站, d.ts | B 宿主加两个方法与单测, 文档与 d.ts 各语言, 约半天 | 已决 (2026-11-20 01:07, A, 推荐项, 已先行 (不需要任何改动), 记为 D31; 2026-11-19 批次 5 slim-q42-q47 登记) |

维护者待办 (操作类, 不出题):

- P4.3 搬迁: 在其他主题的宿主批次间隙对调度会话说 "现在搬" (D29); 前提是批次 5 (slim-q42-q47) 已完成, 名单与搬迁清单是最终版.
- ~~P1.5 / P2.6 / P3.3 完成后在打包页人工核对新选项.~~ 已关闭 (2026-11-19, 维护者在 slim-regress 里选择不留人工核对环境; 想看时装含这些提交的宿主与模板插件 1.3.0 即可).
- 第一步发版: Runtime Kit 发布到 AutoJs6-Runtime-Kits, 模板插件发版, 宿主推送.

## 附录 C. 证据等级

- E1: 代码审阅或静态工具输出 (`inrt_reach_report`, `inrt_manifest_audit`, 体积报告).
- E2: JVM 单测或构建任务通过.
- E3: 设备验证 (写明设备型号, API, 页大小, 用例与结果).

改变模板内容的条目至少 E2 加体积报告; 改变打包应用运行时行为或清单的条目需要 E3.

## 附录 D. 文件地图

| 内容 | 位置 |
| --- | --- |
| 风味, 依赖, 资产剪除, Runtime Kit 任务 | `app/build.gradle.kts` (风味 42-73, 1155-1204; 剪除 277-291; `generateRuntimeKit` 1419 起) |
| 主清单与风味清单 | `app/src/main/AndroidManifest.xml`, `app/src/app/AndroidManifest.xml`, `app/src/appTarget37/AndroidManifest.xml`, `app/src/target37/AndroidManifest.xml` |
| inrt 专用代码 | `app/src/main/java/org/autojs/autojs/inrt/`, `app/src/inrt/java/` |
| 页面名映射 | `app/src/main/java/org/autojs/autojs/runtime/api/AppUtils.kt:305-321` |
| class -> dex | `app/src/main/java/org/autojs/autojs/rhino/ClassFileDexer.kt`, `AndroidClassLoader.kt` |
| 打包配置与打包页 | `project/ProjectConfig.java`, `project/RuntimeRequiredPermissions.kt`, `ui/project/BuildActivity.java`, `ui/project/BuildPrecheck.kt`, `apkbuilder/ApkBuildLibraryCatalog.kt` |
| 远程构建客户端 | `apkbuilder/template/RemoteApkBuildRequestPreparer.kt`, `RemoteApkBuildClient.kt`, `RemoteApkBuildAdmissionPolicy.kt` |
| 插件构建器 | `D:/idea-projects/AutoJs6-Plugin-APK-Builder-Template/app/src/main/java/org/autojs/plugin/apkbuilder/template/impl/` (`RemoteApkLightweightBuilder.kt`, `RemoteApkManifestEditor.java`, `RemoteProjectConfigParser.kt`) |
| 体积工具 | `tools/size/apk_size_report.py`; 本主题新增 `tools/size/inrt_*.py`, `tools/inrt-slim/` |
| 旧体积路线图 | `docs/dev/apk-size-reduction-roadmap.md`, `docs/dev/apk-size-maintainer-checklist.md` |
| 打包相关设备测试 | `app/src/androidTest/java/org/autojs/autojs/apkbuilder/template/`, `tools/issue594/` |
