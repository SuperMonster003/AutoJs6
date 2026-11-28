# 宿主与打包应用的源集规则

更新日期: 2026-11-28 (inrt-slim P7.1 门禁常态化; 同日写明包门禁的位置与体积上限已由维护者定为 D76 / D77, 第 7 节加最终报告). 本文是完整规则, 宿主根目录 `AGENTS.md` (给编码会话的说明, 不入库) 的 "源集布局" 一节是它的摘要: 新增宿主专用的代码, 资源, 字符串, 清单组件与依赖放在哪里, 共用代码怎样经登记点用到它们, 打包应用里用不了的功能怎么报错, 名单怎么维护, 改完跑哪些门禁. 背景与各阶段的数字见 [inrt-slim Roadmap](../inrt-slim/ROADMAP.md), 体积的发版流程见 [APK 体积维护者清单](apk-size-maintainer-checklist.md) 第 5 节.

## 1. 两个风味

- `app` 风味是 AutoJs6 本身 (宿主), `inrt` 风味是打包应用的模板 (Runtime Kit 里的 `template.apk`, 打包页用它生成用户的 APK).
- 共用源集 `src/main`, `src/debug`, `src/release` 同时进两个风味. 只有 AutoJs6 用的内容放 app 风味的源集, 打包应用因此不带它们: universal 模板从精简前的 40,481,800 字节 (2026-11-18) 降到 23,108,139 字节 (2026-11-27, P6.19 之后).
- 门禁 (第 6 节) 守住这个结果: 往共用源集里加宿主专用的内容, 或让共用代码直接引用宿主专用的类, 都会被拦下, 输出里写明该放到哪里, 经哪个登记点接入.

## 2. 新增的东西放在哪里

| 新增的东西 | 只有 AutoJs6 用 | 打包应用也用 |
| --- | --- | --- |
| 代码 | `src/app/java` (只在宿主 debug / release 构建用的放 `src/appDebug/java` / `src/appRelease/java`), 包名不变. 新建的宿主专用包写进 `tools/size/inrt-host-ui-cluster.txt` (界面进 `[host-ui]` 等分组, 逻辑进 `[host-logic]`) | `src/main/java`, 不得引用 app 风味的声明 (第 3 节) |
| 测试 | `src/testApp`, `src/androidTestApp`, `src/testAppDebug`, `src/testAppRelease` | `src/test`, `src/androidTest`, 不得引用 app 风味源集或其测试中的声明 |
| 资源 (layout, menu, xml, drawable, raw, color) | `src/app/res` (宿主 debug 专用的放 `src/appDebug/res`); 布局的 ViewBinding 用到宿主专用 View 时也放这里 | `src/main/res`: 被共用代码, 共用测试, 清单, assets 或示例用到的, 被留下的资源引用的, 以及脚本按名字取的图标集, 文档写明的资源, 依赖库的覆盖项 (保留清单 `tools/size/inrt-res-keep.txt`) |
| 字符串 | `src/app/res/values*/` 下与 main 同名的文件, 11 个语言目录同步, 按 name 升序 | `src/main/res/values*`: 被共用代码或共用资源用到的, 按名字取的 (`getIdentifier`, 反射), 设置键 `key_*`, 文档站写明的名字 (保留清单 `tools/size/inrt-string-keep.txt`), 以及 `PackagedAppUnavailable` 的文案 |
| 清单组件 (Activity, Service, Receiver, Provider, intent-filter) 与权限 | `src/app/AndroidManifest.xml` (宿主 debug 的探针放 `src/appDebug/AndroidManifest.xml`) | `src/main` 或 `src/inrt` 的清单, 同时在 `tools/size/inrt-manifest-allowlist.txt` 加一行并在提交说明写明理由 |
| 依赖 (库, 插件 API 存根) | `app/build.gradle.kts` 末尾风味依赖块里的 `"appImplementation"`, 包名写进 `tools/size/inrt-excluded-packages.txt`; 脚本可能按类名用到的库再登记到 `PluginJavaPackageCatalog.HOST_ONLY` (第 4 节). 共用代码只用它的 `const val` 常量时, main 另加 `compileOnly` | `implementation`; 新库的体积代价用 `inrt_size_gate.py` 核对 |

- 拿不准时先放共用源集, 再跑门禁: `inrt_string_owner.py --check` 与 `inrt_res_owner.py --check` 会报出 "只被 app 风味用到" 的字符串与资源, 用各自的 `--apply` 搬过去 (可重跑, 只暂存自己的改动, 不要手工剪切).
- 改依赖之前与之后各导出一次 `:app:dependencies --configuration inrtReleaseRuntimeClasspath` 并对比: 随移出的库一起消失的传递依赖, 留在 main 的代码可能还要用, 需要的在 main 显式声明 (包门禁查不出这类缺失, P6.9 时由 inrt 单测发现).
- 删除或搬走带合成版本限定符的资源 (例如 `layout-sw400dp-land`) 后, 第一次构建 inrt 变体前运行 `:app:cleanMergeInrtReleaseResources :app:cleanPackageInrtReleaseResources`; 源文件在源集之间搬迁后, 本机第一次构建加 `:app:cleanCompile<变体>Kotlin`.

## 3. 共用代码怎样用到宿主功能: 登记点

共用代码不直接引用 app 风味的类 (那样 AutoJs6 照常构建, 打包应用模板却编译不过). 做法:

1. 在 `src/main` 定义登记点, 它的默认值就是打包应用的行为 (什么也不做, 返回 "不可用" 的状态, 或报第 4 节的错误).
2. 宿主实现放 `src/app/java`, 在 `src/app/java/org/autojs/autojs/FlavorRegistrations.kt` 的 `install` 里注册 (`App` 在每个进程最先调用它, 宿主里的脚本看不到默认值). 宿主页面在主进程的启动工作放 `initializeMainProcess`, 启动维护放 `scheduleMaintenance`.
3. inrt 风味的 `src/inrt/java/org/autojs/autojs/FlavorRegistrations.kt` 签名相同, 什么也不注册.

已有的登记点 (在 main, 宿主实现在 app 风味):

| 登记点 | 管什么 | 宿主实现 |
| --- | --- | --- |
| `HostUi` | 打开宿主页面 (`openPluginCenter`, `openPluginInstallWizard`, `pluginInstallWizardIntent`, `openPluginSettings` 等) | `AppHostUi` |
| `engine.HostEngines` | 只在宿主登记的脚本引擎 (Python, Lua, QuickJS, AutoJs4, JVM 源码) | `AppHostEngines` |
| `engine.compile.CompileSupport` | 运行期编译: TypeScript 预处理, 远程 JVM 引擎, R8 加载, retrace | `HostCompileSupport` |
| `ApkBuilder.registerRemoteBuildBackend` | 打包 (ApkBuilder) 的远程构建后端 | `RemoteApkBuildBackend` |
| `engine.NodeBridgePluginModules` | Node / Bun 桥上 AutoJs6 专用插件的模块 (默认 `PACKAGED_APP`, 按模块应答带码错误) | `HostNodeBridgePluginModules` |
| `engine.NodeBridgeOfflineDocs` | Node 桥用的离线文档插件 | `OfflineDocsNodeBridgeProvider` |
| `runtime.ScriptRuntimeHostServices` | 每个脚本运行时创建并关闭的服务工厂 (installer, gallery, terminal; D62, 空槽位即打包应用) | `InstallerService` 等 |
| `runtime.api.modules.ScriptPluginBackends` | 打包应用里也能部分使用的 Rhino 模块的插件部分 (alarm, mediastudio, batchrename, agent; D55) | `HostScriptPluginBackends` |
| `core.debug.DebugHooks` | 调试核心的 12 个钩子与不透明的 `ScriptDebugTarget` / `ScriptDebugRequest` / `ScriptDebuggee` (D48) | `DebugCoreHooks` |
| 其他 | `runtime.api.ActivityShortForms` (活动短名), `core.pref.data.SettingsDataCapture.registerShortcutReader` (设置导出读快捷方式), `model.explorer.ExplorerRefreshNotifier` ("文件已变" 通知) | 见 `FlavorRegistrations.install` |

新的登记点照同样的写法 (`CompileSupport`, `ScriptPluginBackends`, `DebugHooks` 是现成的例子): `interface Delegate` 的默认方法就是打包应用的行为, `@JvmField val PACKAGED_APP`, `@Volatile` 的当前实现, `register(...)`.

## 4. 打包应用里用不了的功能怎么报错

不允许静默失败 (返回空结果, 吞掉调用). 统一用共用源集的 `runtime.exception.PackagedAppUnavailable` (D49, roadmap P6.10):

- 功能入口: 在 `PackagedAppFeature` 加一项 (英文兜底文字与默认资源逐字相同), 字符串 `text_packaged_app_feature_<key>` 与可选的 `text_packaged_app_alternative_<key>` 写在 `src/main/res/values*/strings.xml` (11 个语言目录; inrt 要用, 不能放 `src/app/res`), 入口处调用 `PackagedAppUnavailable.check(PackagedAppFeature.<KEY>)`. 只在 inrt 风味抛出 `PackagedAppUnavailableException`, 脚本看到 "<功能>: 只在 AutoJs6 中可用, 打包应用不支持." 加替代建议. 引擎写明 `engine` 即可. `PackagedAppUnavailableTest` 检查每一项.
- 脚本模块整个搬走时: 在 `runtime.api.modules.ScriptModulePlaceholders` 加占位项 (D54, P6.24): 状态查询 (`isAvailable`, 列表, 状态名) 返回固定值, 其余成员以模块原有的错误类型和错误码 `PACKAGED_APP_UNAVAILABLE` (`PackagedAppUnavailable.CODE`) 失败, `*Async` 成员以带 code 的错误拒绝. 写法与例子见 `docs/inrt-slim/evidence/p6.24-20261126.md` 第 2, 3 节. `ScriptModuleOrderTest` 保证 `ScriptModuleLayer.ORDER` 的每个名字要么在注册表里, 要么有占位.
- Node / Bun 一侧: 在 `NodeBridgePluginModules.Delegate` 加带默认实现的方法, 默认值用 `PackagedAppUnavailable.coded("<模块>.<方法>") { code, message -> ... }` 造模块自己的错误形状.
- Java 库: 打包应用不含的库在 `PluginJavaPackageCatalog.HOST_ONLY` 加 `HostOnly(prefix, library, alternative)`, 脚本用到其中的类而出错时, 错误消息之后给出 "只在 AutoJs6 中可用" 的说明.
- 脚本可见的行为变化写 changelog (10 种语言) 与文档 (文档站, 离线文档), 并有 inrt 单测覆盖 (`src/testInrt`).

## 5. 名单

| 文件 | 内容 | 什么时候改 |
| --- | --- | --- |
| `tools/size/inrt-host-ui-cluster.txt` | 宿主专用的包与顶层类 (相对 `org.autojs.autojs`, 每行一个, `[组名]` 分组, `!条目` 把名单内父包中的包或类留在共用源集) | 新建宿主专用包时加一行 (界面进对应的界面分组, 逻辑进 `[host-logic]`); 名单内的包里有类要给打包应用用时加 `!条目` 并写明理由 |
| `tools/size/inrt-excluded-packages.txt` | 打包应用不包含的库与插件 API 存根的完整 Java 包名 | 把库或存根改成 `"appImplementation"` (或在 main 改为 `compileOnly`) 的同一个提交里加; 改回 `implementation` 时删 |
| `tools/size/inrt-manifest-allowlist.txt` | 模板允许声明的组件与 intent-filter action, `if=<标记>` 为打包选项控制的条件声明, `[extra*]` 段只标注已知的多余组件 | 打包应用确实需要新组件时加一行 (`inrt_manifest_audit.py --suggest` 打印它), 提交说明写明理由 |
| `tools/size/inrt-res-keep.txt`, `tools/size/inrt-string-keep.txt` | 按名字使用, 门禁看不出引用的资源与字符串 | 新增这类资源时加 |
| `tools/size/inrt-size-budget.json` | 体积门禁的基线 (universal 模板去掉签名块的字节, zip 分组, DEX 包, res 类型, arsc 语言) 与上限 `limitBytes` | 只用命令更新基线 (第 6 节); 上限 102,400 字节 (100 KiB) 是维护者的决定 (roadmap D77), 只由维护者调整 |

## 6. 门禁

一条命令跑全部 (每道门禁各自输出问题与改法, 最后汇总结果与耗时; 退出码 0 = 全部通过):

```bash
py -3.12 -I tools/size/inrt_gates.py source    # 只读源码, 约 30 秒
py -3.12 -I tools/size/inrt_gates.py package   # 先构建 inrt release, 约 20 秒
```

| 门禁 | 拦什么 | 前置 | 耗时 (本机, 2026-11-27) |
| --- | --- | --- | --- |
| `inrt_move_list.py --gate` | 名单内的文件在共用源集; 共用测试用到 app 风味的声明; 共用代码 (`src/main`, `src/debug`, `src/release`, `src/inrt*`) 用到只有 app 风味声明的类或函数 (P7.1 新增: AutoJs6 能构建, 模板编译不过的那一类) | 无 | 4 - 7 秒 |
| `inrt_string_owner.py --check` | 只被 app 风味用到的字符串在 `src/main/res`; 共用侧用到只在 `src/app/res` 声明的字符串 | 无 | 13 - 16 秒 |
| `inrt_res_owner.py --gate` | 只被 app 风味用到的资源在 `src/main/res`; 共用侧用到只在 `src/app/res` 声明的资源 | 无 | 9 秒 |
| `inrt_reach_report.py --assert-no-refs` | 编进模板的类引用名单 `inrt-host-ui-cluster.txt` 内的类 (含 ViewBinding) | inrt release 的编译产物 (`app/build/intermediates`) | 两道合计 8 秒 |
| `inrt_reach_report.py --assert-no-package-refs` | 编进模板的类引用 `inrt-excluded-packages.txt` 的包 (release 不开 minify, 这类引用只会在运行时失败) | 同上 | (同上) |
| `inrt_manifest_audit.py` | 模板清单里有允许名单之外的组件或 action | universal 模板 APK, `apkanalyzer` | 2 秒 |
| `inrt_size_gate.py` | 模板比 `inrt-size-budget.json` 的基线大出 `limitBytes` 以上 (超限时列出 zip 分组, DEX 包, res 类型与 arsc 语言的增长, 新出现的包标明) | universal 模板 APK; `apkanalyzer` (只用于 DEX 包的解释) | 8 秒 |

- 包门禁的构建: `:app:assembleInrtRelease` (CI 里由 `:app:generateRuntimeKit` 一并构建). 编译产物要留在本机, 所以经构建闸门时加 `BUILD_GATE_LOCAL=1`: `BUILD_GATE_LOCAL=1 D:/idea-projects/.claude/tools/build_gate.sh ./gradlew :app:assembleInrtRelease -x :app:lintVitalAnalyzeInrtRelease`. 本机耗时: 增量约 3 分钟, 热构建约 6 分钟, 新克隆的冷构建 10 - 18 分钟.
- 谁在什么时候跑:
  - 推送前检查 (`py D:/idea-projects/prepush_check.py`, 宿主根目录): 每次都跑工具自测 `tools/size/test_inrt_tools.py` 与 `inrt_gates.py source`; 不带 `--no-gradle` 时, 在单测之后另起一条 Gradle 命令构建 inrt release 再跑 `inrt_gates.py package`, 只有自上游分支以来的改动全是文档 (`inrt_gates.py affected` 判断: `docs/`, `.changelog/`, `.readme/`, `.github/`, `app/` 之外的 Markdown) 时跳过. 包门禁放在推送前检查与 CI 两处是维护者的决定 (roadmap D76).
  - CI (`.github/workflows/android.yml`): 作业 `inrt-source-gates` 跑工具自测与 `source` (约 1 分钟); `build` 作业在现有构建之后跑 `package` (产物已在, 约 20 秒).
  - 日常开发: 改了共用源集, app 风味源集, 名单或字符串之后跑 `source`; 改了依赖, 清单或 `inrt-excluded-packages.txt` 之后再构建并跑 `package`.
- 体积门禁超限时: 先看表里涨在哪里, 宿主专用的代码, 库或资源误入共用源集的先修; 增长是有意的, 在同一个提交里更新基线并在提交说明写明原因:

  ```bash
  py -3.12 -I tools/size/inrt_size_gate.py --update --source "host <提交> (<版本>, VERSION_BUILD <构建号>), :app:assembleInrtRelease, local build"
  ```

  基线用与门禁相同的构建量 (本机 `:app:assembleInrtRelease` 或 Runtime Kit 的 `template.apk`); 门禁不计 APK 签名块, 本机签名的构建与 CI 不签名的构建可以直接比较. 模板比基线小出上限以上时门禁照样通过, 并提示用 `--update` 守住成果.
- 失败时的输出: 每道门禁先列出问题 (文件, 引用, 组件或增长表), 然后是 `how to fix: ...` 与 `zh-CN 改法: ...` 两段 (文字在 `tools/size/inrt_gate_hints.py`, 与本文一致).

## 7. 证据

- P7.1 的盘点, 接入方式, 正常通过与反例被拦的记录: [evidence/p7.1-20261128.md](../inrt-slim/evidence/p7.1-20261128.md).
- 各阶段体积: [inrt-slim/evidence/](../inrt-slim/evidence/) 的 `size-*.md`.
- 两步的最终结果 (体积, 清单, 源集布局与登记点, 打包应用里不再提供的功能, 门禁, 决定索引与遗留): [evidence/final-report-20261128.md](../inrt-slim/evidence/final-report-20261128.md) (P7.2).
