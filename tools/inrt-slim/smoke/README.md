# 打包应用冒烟基座 (inrt-slim P0.4)

`smoke_check.py` 在真机上走一遍本地配对的打包链路, 用打包应用自己写出的回执文件判定 (不依赖 logcat). 路线图: `docs/inrt-slim/ROADMAP.md` P0.4; 基线结果: `docs/inrt-slim/evidence/p0.4-smoke-20261118.md`.

## 目录

- `project/`: 冒烟样例 (`smoke` 变体). `main.js` 覆盖 XML 布局与按名字引用 drawable, JavaAdapter 继承 WebViewClient 与抽象类, `runtime.loadJar` (项目内 jar) 与 `runtime.loadAar` (项目内 AAR; 两者打包时转换为 DEX, P2.5), `runtime.loadJar` 加载运行时写出的含 class 文件的 jar (`loadJarRuntime`: 应用带 D8 时加载, 不带时以给出该文件的错误拒绝, P2.2), 一次性定时任务 (`timed.js`), 悬浮窗, 无障碍选择器, 布局分析 (`layoutInspection`: 广播打开布局范围窗口, 其菜单里没有只有宿主提供的 "生成代码", D23), 通知监听, `app.startActivity('console')`, `runtime.loadJarWithClasspath` 加载依赖另一个 jar 编译的 jar (`loadJarWithClasspath`: 两个 jar 都在运行时写出, 应用带 D8 时在本地编译, 不带时以给出程序 jar 的错误拒绝, P6.13), R8 路线 (`r8Unavailable`: `runtime.loadJarWithR8` 与 `runtime.retraceR8Stack` 抛出带 `R8_COMPILER` 的 "只在 AutoJs6 中可用", P6.13), JVM 源码文件 (`jvmSourceUnavailable`: 像 `engines.execScriptFile` 那样启动的 `Main.java` 以带 `JVM_SOURCE` 的 "只在 AutoJs6 中可用" 结束并报给执行监听器, P6.27), 以及给出 `--zxing-jar` 时项目自带 ZXing 核心 jar 的文档示例 (`zxing`: `libs/core-3.4.1.jar` 经 `runtime.loadJar` 加载后生成 240 x 240 的二维码矩阵, D51).
- `minimal/`: 最小样例 (`minimal` 变体): 一个脚本, 无附加库, 默认选项; 其 arm64 产物字节是 roadmap S6 的样例指标.
- `typescript/`: TypeScript 项目样例 (`typescript` 变体): `main.ts` 导入 `lib/value.ts`, 宿主打包时编译 (设备上要有 TypeScript 编译插件, 用 `--plugin-apk` 安装), 打包应用只运行编译出的 JavaScript (P6.13 起模板没有 TypeScript 编译器); 回执项 `launch` 与 `module`.
- `jar-src/`: 上述加载用例的类, 运行时用 `$JAVA_HOME` 的 javac 编译后放进项目根目录: `inrt-slim-smoke.jar` (SmokeJar), `inrt-slim-smoke.aar` (classes.jar 内为 SmokeAar), `inrt-slim-smoke-runtime.bin` (SmokeRuntimeJar 的 jar, 扩展名不是 .jar, 打包时不转换, 应用运行时复制为 .jar 再加载).
- 生产者: `app/src/androidTestApp/java/org/autojs/autojs/apkbuilder/template/InrtSlimSmokeProducerDeviceTest.kt` (宿主测试包内, 按 `source` 目录原样读取 project.json 与文件, 经远程构建交给模板插件).

## 准备构建 (建议在隔离克隆里, 不占共享工作区)

```bash
git clone --shared --no-checkout D:/idea-projects/AutoJs6 E:/.cache/<名称>-host
```

在克隆里 checkout 目标提交, 复制被忽略的 `sign.properties`, `app/sm003.jks`, `local.properties` (否则不是官方证书, 设备上装不上, 模板也不被信任), 然后:

```bash
./gradlew.bat --no-daemon "-Dorg.gradle.jvmargs=-Xms1g -Xmx12001m -Dfile.encoding=UTF-8 -XX:+UseParallelGC" -Pkotlin.compiler.execution.strategy=in-process :app:generateRuntimeKit :app:assembleAppDebug :app:assembleAppDebugAndroidTest
```

模板插件同样 `git clone --shared` 一份, 复制 `sign.properties`, `local.properties`, `app/sm003.jks`, 把 `app/build/runtime-kit/autojs6-runtime-kit-v<版本>+<号>-universal/` 的文件放进克隆的 `runtime-kit/`, 运行 `py -3.12 -I scripts/sync_version_from_runtime_kit.py runtime-kit` 同步配对版本, 再 `./gradlew.bat --no-daemon :app:assembleDebug`. Runtime Kit 只接受与之同号的宿主 (versionCode 完全一致), 所以宿主与 Kit 要来自同一次构建.

## 运行

```bash
py -3.12 -I tools/inrt-slim/smoke/smoke_check.py -s SERIAL --work E:/.cache/<名称>-work/SERIAL --host-apk <宿主 debug APK> --test-apk <androidTest APK> --template-apk <模板插件 APK>
```

- 首次运行把设备上原有的宿主, 测试包与模板插件备份到 `--work` (带 md5), 之后的运行共用这份备份, 可以省略三个 APK 参数.
- `--variants smoke,minimal` 选变体; `--set smoke.packageName="..."` 或 `--set minimal.<字段>=<JSON>` 覆盖 project.json 的字段 (打包选项落地后用来出 "最小选项" 的样例); `--abi` 替换 abis; `--console-activity` 收紧 console 页的期望 (默认任意 `LogActivity`); `--keep-app` 保留打包应用; `--packaged-short-forms` 把 P1.2 起的两项 (`startActivityHostOnly`: 宿主页面简称在打包应用里抛出含该简称的错误, `startActivitySettings`: `settings` 打开 `inrt.SettingsActivity`) 计入判定, 不带时只作信息输出 (旧模板没有这两项的行为). `--layout-inspection` 把 D23 起的 `layoutInspection` 计入判定 (项目声明无障碍服务时才有这一项), 不带时只作信息输出 (旧模板的菜单里仍有 "生成代码"). `--compile-support` 把 P6.13 起的 `r8Unavailable` 计入判定, 不带时只作信息输出 (旧模板的 R8 路线报告找不到 R8 编译插件). `--jvm-source` 把 P6.27 起的 `jvmSourceUnavailable` 计入判定, 不带时只作信息输出 (旧模板里 JVM 源码引擎仍在, 报告的是找不到 Java Runtime 插件之类的错误). `--packaged-unavailable` 把 P6.20 补的 7 项计入判定, 不带时只作信息输出: `pythonUnavailable`, `luaUnavailable`, `quickjsUnavailable`, `typeScriptRuntimeUnavailable` (打包应用里启动 Python / Lua 文件, "quickjs" 指令的脚本与运行时 TypeScript, 得到带对应 `PackagedAppFeature` 的 "只在 AutoJs6 中可用"), `apkBuilderUnavailable` (ApkBuilder 的 prepare / build / sign / commitProjectConfigIfNeeded / cleanWorkspace 都报 `APK_BUILDER`), `hostOnlyPackages` (按类名用只有 AutoJs6 包含的 5 个库, 错误之后的控制台行写明该库只在 AutoJs6 中可用, D49) 与 `debuggingInert` (打包应用里 debugging 模块从不附加, P6.19). 回归矩阵 `matrix.py --strict` 给每个组合同时传上面 5 个开关 (`--packaged-short-forms`, `--layout-inspection`, `--compile-support`, `--jvm-source`, `--packaged-unavailable`), `matrix.py --zxing-jar JAR` 传入 ZXing 核心 jar; P6.20 起的模板用 `--strict` 跑矩阵. `--zxing-jar JAR` 把 ZXing 核心 jar (`com.google.zxing:core`, 例如 Gradle 缓存里的 `core-3.4.1.jar`) 放进冒烟项目并要求 `zxing` 通过. `--plugin-apk APK` (可重复) 在打包前另外安装 APK, 例如 `typescript` 变体需要的 TypeScript 编译插件.
- 服务声明 (P1.5): 每个变体装好后核对系统是否列出两个服务 (`cmd package query-services -a android.accessibilityservice.AccessibilityService` 与 `-a android.service.notification.NotificationListenerService`; API 33 的 `dumpsys accessibility` 只给出已安装服务的个数; 命令不可用的旧系统看 `dumpsys package`), 声明时应列出, 不声明时不应列出. `--set smoke.accessibilityService=false` 时应用内的 `accessibilitySelector` 换成 `accessibilityUndeclared` (`auto()`) 与 `accessibilitySelectorUndeclared` (选择器), `--set smoke.notificationListenerService=false` 时 `notificationListener` 换成 `notificationListenerUndeclared` (`events.observeNotification()`), 都要求抛出说明服务未声明的错误; 不声明的服务也不授予.
- 每个打包产物都检查 dex 从 `classes.dex` 起连续编号 (P2.4 的附加件接在模板的 dex 之后). "运行时 DEX 编译" 用 `--set smoke.libs='["Runtime DEX Compilation"]'` 勾选; `--runtime-dex auto` 要求变体的 `libs` 选中它时产物带附加件 (某个 dex 定义 D8, 有 `resources/new_api_database.ser`), 未选中时不带, 且冒烟项 `loadJarRuntime` 与 `loadJarWithClasspath` 报告的 D8 与之一致; `present` / `absent` 强制指定期望, 默认 `any` 不查 (旧模板自带 R8).
- 冒烟前脚本会授予悬浮窗 (`appops`), API 33 起的通知 (`pm grant`), 无障碍服务与通知监听 (secure 设置, 原值存在 `--work`, 跑完写回). 设备须解锁; 不会点按任何对话框.
- 输出每项一行 PASS / FAIL 与关键数值, 最后一行是总结; 打包产物与摘要留在 `--work` (`<序列号>-<变体>.apk`, `.json`, `-receipt.json`), 体积报告用 `tools/size/inrt_size_baseline.py --sample LABEL=APK`.

## 宿主侧的设备检查 (P1.1 / P1.3)

带 `--keep-app` 跑完冒烟后, 在 `restore` 之前 (宿主与测试包还是被测的构建):

```bash
py -3.12 -I tools/inrt-slim/entry_points_check.py -s SERIAL --packaged org.autojs.autojs6.inrtslim.smoke,org.autojs.autojs6.inrtslim.minimal
py -3.12 -I tools/inrt-slim/host_pages_check.py -s SERIAL --work E:/.cache/<名称>-work/SERIAL-pages
```

- `entry_points_check.py`: 小组件 (`dumpsys appwidget` 与 APPWIDGET_UPDATE), 磁贴 (QS_TILE), Tasker (EDIT_SETTING), 打开脚本 / 打开 zip (VIEW) 这几类系统入口里, 宿主至少有一个组件且给定的打包应用都没有时通过; 每类输出宿主的组件数, 改动前先用旧宿主跑一次作对照.
- `host_pages_check.py`: 运行测试包里的 `org.autojs.autojs.ui.HostPagesSmokeDeviceTest`, 逐页打开 13 个宿主页面 (主页, 设置, 关于, 编辑器, 打包页, 插件中心及其设置, 主题色, 颜色库, 回收站及其设置, 文档, 日志), 每页输出到达 RESUMED 的耗时. 不带源文件, 不打开用户文档, 不留下内容. 也可以用 `--host-apk` / `--test-apk` 单独安装 (原包备份到 `--work`, `restore` 子命令装回).

## 恢复

```bash
py -3.12 -I tools/inrt-slim/smoke/smoke_check.py restore -s SERIAL --work E:/.cache/<名称>-work/SERIAL
```

装回备份的原包并核对 md5 (原本没有的包卸载), 写回 secure 设置, 卸载样例应用, 删除设备上的临时目录. 用 `--set` 改过包名的样例应用要自己卸载.

## 已知设备问题

- MIUI 上整目录 `adb push` 到 `Android/data` 下会失败, 脚本已改为逐个文件推送.
- G8441 (Android 9): 无障碍服务绑定时卸载应用, 该组件在重启前无法再绑定; 脚本已改为先解绑再卸载, 遇到旧的失效状态时用 `--set smoke.packageName=...` 换包名 (回归矩阵 `matrix.py` 用 `--package-suffix .p5`, 两个变体一起换, 结束时卸载).
- Android 13 以下切换系统语言后, 打包应用 (以及宿主) 第一次打开的页面可能仍是上一种语言, 再打开才是新语言: `BaseActivity` 在系统语言跟随模式下把每次启动时的系统语言经 AppCompat (`autoStoreLocales`) 存为应用语言, 下次启动时 AppCompat 先套用存下的那一个, 是否赶在第一个页面之前取决于时机 (P5.2: G8441 API 28 上设置页出现, AVD_API_24 上没有). 这是 6.4.0 起的既有行为, 不是本主题引入的; `packaged_texts_check.py` 在系统语言模式下每次切换后先启动一次, 把这次的结果输出为 NOTE 行, 不计入判定.
- OnePlus OPD2413 (ColorOS 15): P5.2 第一轮里 storage 样例 (`launchConfig.requiresSharedStorage`) 装上后就有共享存储权限, 申请对话框不出现, 脚本直接运行 (冒烟里该变体的 launch 为 "main.js ran", 其他设备为 missing), 原因未查明; 本机重启后再装 (ColorOS 要求在机上确认每次 adb 安装) 没有出现. `packaged_texts_check.py` 因此在每次打开 storage 页之前收回该权限 (有权限时输出 NOTE 行), 脚本仍然运行时 storage 页判为失败.
- 2 GB 内存的 AVD_API_35_16K 上, 模板插件或打包应用可能在冒烟中途被系统回收: 打包报 "Remote APK build session was lost before returning a result", 或 smoke 的 timedTask / startActivityConsole 缺失. 冷启动后先等两三分钟再跑, 失败的组合单独重跑 (`matrix.py --combos ...`).
- 宿主刚安装后的冷启动可能在测试开始前被系统结束, 生产者自动重试一次.
