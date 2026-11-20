# Q64 / D32 打包应用共享存储申请对话框一弹就崩溃的修复 (2026-11-20)

子会话 slim-q64-fix (调度 local_592febd3). 在隔离克隆 `E:/.cache/slim-q64-host` (起点 `c449267ab`) 与模板克隆 `E:/.cache/slim-q64-tpl` (APK Builder Template 插件, 起点 `671ef51`, 不改源码, 只换 Runtime Kit) 里复现, 修复与验证; 移入共用工作区时 HEAD 为 `a2e04314e` (`InrtLaunchGate.kt` 与 debug 清单自 `c449267ab` 起未变).

## 结论

- 缺陷 (既有, 自 `7f949d7d3` 2026-09-14, 已在 v6.8.0): 打包应用开启 `launchConfig.requiresSharedStorage` 且没有共享存储权限时, 如果显示启动页, 存储授权说明对话框一弹出应用就崩溃, `Resources$NotFoundException: Resource ID #0x0`. 不显示启动页的应用 (日志隐藏或 `isSplashVisible=false`) 不受影响.
- 根因: 显示启动页时 `inrt.SplashActivity` (AppCompatActivity) 的主题是 `AppTheme.Splash`, 它继承 `@android:style/Theme.NoTitleBar.Fullscreen`, 只带 `windowNoTitle` / `windowActionBar` 两个 AppCompat 属性 (所以启动页本身能建), 没有 `alertDialogTheme`; `InrtLaunchGate.StorageDialog` 用 androidx `AlertDialog`, 在该主题上解析出的布局 id 为 0.
- 修复 (方案 a): `StorageDialog` 用 `ContextThemeWrapper(requireContext(), R.style.AppTheme)` 构建 `AlertDialog`. 启动页主题不变; 对话框外观与不显示启动页时 (`AppTheme.SevereTransparent`, 父 `AppTheme`) 相同.
- 同类排查: 共用代码与 inrtRelease 合并清单里没有其他 "非 AppCompat 主题的 Activity 上弹 androidx / Material 对话框" 的位置 (第 5 节).
- 回归测试 `InrtStorageDialogDeviceTest` (2 项) 修复前 2 / 2 失败, 修复后 2 / 2 通过 (AVD_API_33).
- 设备: API 24 / 33 / 35 (16 KB) 三台只读 AVD 上, 显示启动页的打包应用无权限启动时对话框正常显示, 崩溃缓冲区没有该包; zh-CN / en / ar 文字完整 (API 33 / 35 用 `packaged_texts_check.py --storage-app` 9 / 9, API 24 用 uiautomator 核对); 用 appops (API 30+) / pm grant (API 24) 授权后脚本运行.
- 体积: 模板 `template.apk` 28,976,176 -> 28,976,324 字节 (+148), 模板插件 APK 46,678,483 -> 46,678,871 字节 (+388).
- 验收: 卡片各项全部完成 (第 6 - 9 节). `:app:assembleInrtRelease` 作为 `:app:generateRuntimeKit` 的依赖执行, 不在同一次调用里显式请求 (原因见第 8 节).

## 1. 提交

| 提交 | 内容 |
| --- | --- |
| `5c0b68d90` | 修复, 回归测试 (debug 探针 + androidTest), 6.8.1 changelog fix 10 种语言与生成的 Markdown, 翻译基线 |
| 本文件所在提交 | 证据 (本文件与 3 张截图), roadmap D32, 附录 A 第 12 轮, 附录 B Q64, P5.2 |

## 2. 复现

第 1 轮构建 (起点 `c449267ab` + 回归测试, 未修复) 的宿主 appDebug 与 Runtime Kit, 模板插件换上该 Runtime Kit 后, 在只读 AVD_API_33 (emulator-5994) 上用 `tools/inrt-slim/smoke/smoke_check.py --variants minimal --abi x86_64 --set 'minimal.launchConfig={"requiresSharedStorage":true}' --set 'minimal.packageName="org.autojs.autojs6.inrtslim.storage"' --keep-app` 打包 (27,969,849 字节), 无共享存储权限启动. 冒烟判定 `minimal launch: missing` (151 s 内无回执, 崩溃缓冲区有该包). 崩溃缓冲区关键行:

```
E/AndroidRuntime( 6641): FATAL EXCEPTION: main
E/AndroidRuntime( 6641): Process: org.autojs.autojs6.inrtslim.storage, PID: 6641
E/AndroidRuntime( 6641): android.content.res.Resources$NotFoundException: Resource ID #0x0
E/AndroidRuntime( 6641): 	at android.content.res.ResourcesImpl.getValue(ResourcesImpl.java:230)
E/AndroidRuntime( 6641): 	at android.content.res.Resources.getLayout(Resources.java:1261)
E/AndroidRuntime( 6641): 	at androidx.appcompat.app.AppCompatDelegateImpl.setContentView(AppCompatDelegateImpl.java:751)
E/AndroidRuntime( 6641): 	at androidx.appcompat.app.AppCompatDialog.setContentView(AppCompatDialog.java:96)
E/AndroidRuntime( 6641): 	at androidx.appcompat.app.AlertController.installContent(AlertController.java:232)
E/AndroidRuntime( 6641): 	at androidx.appcompat.app.AlertDialog.onCreate(AlertDialog.java:278)
E/AndroidRuntime( 6641): 	at android.app.Dialog.show(Dialog.java:325)
E/AndroidRuntime( 6641): 	at androidx.fragment.app.DialogFragment.onStart(DialogFragment.java:993)
```

随后宿主的 `CrashHandler` 拉起 `CrashReportActivity` (前台 Activity 即为它).

## 3. 根因

- `SplashActivity.onCreate`: `shouldHideMainPage = Pref.shouldHideLogs() || !launchConfig.isLogsVisible`, `shouldShowSplash = launchConfig.isSplashVisible && !shouldHideMainPage`, `setTheme(if (shouldShowSplash) R.style.AppTheme_Splash else R.style.AppTheme_SevereTransparent)`. 默认配置 (日志可见, 显示启动页) 走 `AppTheme.Splash`.
- `AppTheme.Splash` 的父主题是平台主题, 不含 AppCompat 的 `alertDialogTheme` 与 `alertDialogStyle`; AppCompat `AlertDialog.resolveDialogTheme` 取不到对话框主题, `AlertController` 读到的 `layout` 为 0, `setContentView(0)` 抛 `Resources$NotFoundException`.
- `InrtLaunchGate` 的两处 `show` (权限说明, 以及系统设置入口都打不开时的提示) 都是这个 `StorageDialog`, 都受影响.

## 4. 修复

`app/src/main/java/org/autojs/autojs/inrt/InrtLaunchGate.kt`:

```kotlin
override fun onCreateDialog(savedInstanceState: Bundle?): Dialog = AlertDialog.Builder(ContextThemeWrapper(requireContext(), R.style.AppTheme))
```

`androidx.appcompat.view.ContextThemeWrapper` 先复制 Activity 主题, 再叠加 `AppTheme` (`Theme.AppCompat.DayNight.NoActionBar` 系), 对话框取到 AppCompat 的 `alertDialogTheme` 与应用的配色. 未采用方案 b (给启动页换 AppCompat 主题): 那会改动启动页的窗口与系统栏外观, 影响面大于对话框本身.

## 5. 同类排查

- 共用源集 (`main/java`, `inrt`, `release`) 的对话框类: androidx `AlertDialog` 2 个文件 (`InrtLaunchGate` 即本缺陷; `RuntimeAgentAccessActivity` 是 `BaseActivity`, 只在 `app/src/app/AndroidManifest.xml` 声明); `MaterialAlertDialogBuilder` / `AppCompatDialog` 0; `BottomSheetDialog` 只出现在 `ClassNameFilter` 的类名映射里; 平台 `android.app.AlertDialog` 2 个 (`NodeDialogs`, `RuntimeWebActionActivity`, 不依赖 AppCompat 主题); afollestad `MaterialDialog` 81 个文件 (自带主题, 与 Activity 主题无关). `inrt` 源集只有 `RemoteDebugEntry.kt` 与 `FlavorRegistrations.kt`, 没有清单与对话框.
- inrtRelease 合并清单 (含依赖库) 的 14 个 Activity: 非 AppCompat 主题的只有 `inrt.SplashActivity` (`AppTheme.Splash`, 本缺陷), `engine.NodeDialogActivity` (`@android:style/Theme.Translucent.NoTitleBar`, 用平台 `android.app.AlertDialog`) 与 `com.journeyapps.barcodescanner.CaptureActivity` (`zxing_CaptureTheme`, 父 `android:Theme.Holo.NoActionBar.Fullscreen`; zxing-android-embedded 4.3.0 的 `CaptureManager` 只用平台 `android.app.AlertDialog`, 不引用 `androidx.appcompat`). 其余 (`ErrorDialogActivity`, `PermissionRequestActivity`, `StartForResultActivity`, `RuntimeWebActionActivity`, `ScriptExecuteActivity`, `RuntimeComposeActivity`, `RuntimeInteropActivity`, `NodeBridgeUiActivity`, `LogActivity`, `SettingsActivity`, 未写主题而继承 application `AppTheme` 的 `CrashReportActivity`) 都是 AppCompat 主题.
- 结论: 除 `InrtLaunchGate` 外没有受影响的位置, 不需要其他修改.

## 6. 回归测试与运行方法

- 探针 `app/src/debug/java/org/autojs/autojs/inrt/InrtSplashThemeProbeActivity.kt` (AppCompatActivity, 只在 debug 清单声明, 主题 `@style/AppTheme.Splash`, 与打包应用启动页相同). 放共用的 `src/debug` 而不是 `src/appDebug`: 被测的 `InrtLaunchGate` 与 `AppTheme.Splash` 都在共用源集, 测试在共用的 `src/androidTest`, 两个风味的 debug 测试都能用; release 构建 (含 Runtime Kit 用的 inrtRelease) 不带它.
- 测试 `app/src/androidTest/java/org/autojs/autojs/inrt/InrtStorageDialogDeviceTest.kt`: 先断言探针主题里解析不到 `alertDialogTheme` (保证测的是启动页条件), 再显示 `InrtLaunchGate.StorageDialog` 并核对标题, 说明文字, 取消按钮, 以及 "设置" 按钮 (可申请时显示, 不可申请时不显示). 两项: `theStorageRequestShowsOnTheSplashTheme`, `theUnavailableNoticeShowsOnTheSplashTheme`.
- 运行: 构建 `:app:assembleAppDebug :app:assembleAppDebugAndroidTest` (经构建闸门), 装好 appDebug 宿主与 `app-app-debug-androidTest.apk` 后:

```
adb shell am instrument -w -r -e class org.autojs.autojs.inrt.InrtStorageDialogDeviceTest org.autojs.autojs6.test/androidx.test.runner.AndroidJUnitRunner
```

- 结果: 修复前 (第 1 轮, AVD_API_33) `Tests run: 2, Failures: 2`, 两项都是 `Resources$NotFoundException: Resource ID #0x0` (`Dialog.show` <- `DialogFragment.onStart`); 修复后 (第 2 轮, AVD_API_33) `OK (2 tests)`, 用时 3.4 s.

## 7. 设备验证

三台 AVD 都以 `-read-only -no-snapshot` 启动 (退出即丢弃安装, 不需要 `smoke_check.py restore`), 装第 2 轮的宿主 appDebug 与换上第 2 轮 Runtime Kit 的模板插件. storage 变体用第 2 节的 `smoke_check.py` 参数打包, 默认配置 (日志可见, 显示启动页). 冒烟对 storage 变体判 `minimal launch: missing` 是预期: 没有权限时启动停在授权对话框, `main.js` 不运行. 是否崩溃与对话框文字另行核对 (uiautomator dump + 崩溃缓冲区), 授权 (appops / pm grant, 不点按) 后再启动核对脚本运行.

| 设备 | 打包 | 无权限启动 | 三语言 | 授权后 |
| --- | --- | --- | --- | --- |
| AVD_API_33 (emulator-5994, x86_64) | minimal 27,965,754 字节, 冒烟全部通过 (`main.js` 运行); storage 27,965,755 字节 | 前台为对话框, 崩溃缓冲区没有该包, 4 项文字 | `packaged_texts_check.py --app <minimal> --storage-app <storage>` zh-CN / en / ar 9 / 9 | `appops set <pkg> MANAGE_EXTERNAL_STORAGE allow`, 脚本 2.4 s 内运行 |
| AVD_API_24 (emulator-5996, x86) | storage 27,973,928 字节 | 同上 (en-US) | 只用 uiautomator 核对 (`packaged_texts_check.py` 需要 Android 13+) | `pm grant` READ / WRITE_EXTERNAL_STORAGE, 脚本 1.2 s 内运行 |
| AVD_API_35_16K (emulator-5998, x86_64) | storage 27,969,848 字节 | 同上 | storage 包同时作 `--app` 与 `--storage-app`, 9 / 9 | appops, 脚本 3.6 s 内运行 |

- 对话框文字 (API 33, 说明文字只列开头):
  - zh-CN: 启动需要共享存储访问 / 此项目需要访问共享文件. 请授予存储访问权限, 然后返回此页面启动脚本. ... / 取消 / 设置
  - en: Startup requires shared storage access / This project needs access to shared files. Grant storage access, then return here to start the script. ... / CANCEL / SETTINGS
  - ar: يتطلب بدء التشغيل الوصول إلى التخزين المشترك / يحتاج هذا المشروع إلى الوصول إلى الملفات المشتركة. ... / إلغاء / إعدادات
- 与 P4.5 基线 (`p4.5` 证据的 `packaged-texts.json`) 对比: 设置页三语言各 22 项, 与基线相同; 日志页与基线相同, 只多出脚本运行产生的日志行; 对话框页是新增的 (基线没有). API 35 的设置页与对话框文字与 API 33 相同.
- 截图 (API 33): `q64-storage-dialog-api33-zh-CN.png`, `q64-storage-dialog-api33-en.png`, `q64-storage-dialog-api33-ar.png`; 阿拉伯语为 RTL 排版, 对话框在启动页之上.
- 顺带观察 (不属于本卡, 未改): 说明文字 `text_inrt_shared_storage_required` 不分 API 级别, 在 API 24 - 29 也提到 "所有文件访问权限" (All files access), 而这些版本没有该权限.

## 8. 构建, 单测与体积

- 第 2 轮 (修复后) 在隔离克隆里, 经构建闸门: `:app:generateRuntimeKit :app:assembleAppDebug :app:assembleAppDebugAndroidTest :app:testAppDebugUnitTest --tests 'org.autojs.autojs.inrt.*' --tests 'org.autojs.autojs.project.*'` 通过, Runtime Kit `autojs6-runtime-kit-v6.8.1+6642-universal`; 模板插件换上该 Runtime Kit 后 `:app:assembleDebug` 通过 (原生库 16 KB 对齐校验通过).
- `:app:assembleInrtRelease` 作为 `generateRuntimeKit` 的依赖执行 (`app/build.gradle.kts`). 不要在同一次调用里显式写它: 显式请求 inrt 打包任务时 `isInrtAssembleTaskRequested` 关闭 ABI 拆分, 同一调用里的 `generateRuntimeKit` 随后报 "Missing INRT arm64-v8a APK" (第 2 轮第一次排队即如此, 去掉显式任务后通过).
- 单测: `ManifestFlavorGuardTest` 3, `AgentManifestParserTest` 11, `AgentScriptCatalogTest` 11, `ProjectConfigFallbackScannerTest` 25, `ProjectJsonMergeTest` 5, 共 55 项, 跳过 1, 失败 0.
- 门禁 (提交后在共用工作区复跑): `tools/size/inrt_move_list.py --gate` 0 / 0 / 0, `tools/size/inrt_string_owner.py --check` 0 / 0. 本卡没有新增或修改字符串资源.
- 体积 (修复前为第 1 轮, 两轮只差修复与 debug / androidTest 侧的测试文件):

| 产物 | 修复前 (字节) | 修复后 (字节) | 差 |
| --- | ---: | ---: | ---: |
| 模板 `template.apk` | 28,976,176 | 28,976,324 | +148 |
| 模板插件 APK (universal debug) | 46,678,483 | 46,678,871 | +388 |

- 工具限制 (未改工具): `smoke_check.py` 的 `backup()` 用 `adb pull /data/app/...` 备份已装的宿主与插件, API 24 的 shell 不能 stat 该路径而失败. 本次先用 `adb exec-out cat` 取出已装 APK (核对 md5), 预先写好 `--work` 下的 `backup.json` 绕过. P5.2 回归矩阵在 API 24 AVD 上跑冒烟时会再遇到.

## 9. changelog

v6.8.1 fix 末尾 (打包应用一组的 `useFeatures` 条目之后) 加 1 条, 10 种语言同位置 (fix[61], 共 62 条). 简体中文:

> 打包应用开启 "启动需要共享存储访问" (project.json 中 launchConfig 的 requiresSharedStorage) 且尚未获得存储权限时, 如果启动时显示启动页, 应用一弹出存储授权对话框就闪退的问题; 已打包的应用需用 6.8.1 或更高版本的 APK Builder Template 插件重新打包

- `py -3.12 .python/generate_markdown.py` 重新生成 README (`README.md`, `.readme/README-*.md`) 与应用内 CHANGELOG (`app/src/main/assets-app/doc/CHANGELOG*.md`); `--check` 输出 `MARKDOWN_OK`.
- `py -3.12 .python/check_translations.py`: 审阅新条目的译文后用 `--record-sync` 更新翻译基线 (`.changelog/translation_baseline.json`), 之后检查输出 `CHANGELOG_TRANSLATIONS_OK`.
- 这两个脚本要不带 `-I` 运行 (`generate_markdown.py --check` 从脚本目录导入 `check_translations`).
