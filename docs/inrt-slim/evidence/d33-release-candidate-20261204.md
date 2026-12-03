# D33: 6.8.1 发布候选的 Runtime Kit 与 APK Builder Template 1.3.0 (2026-12-04)

子会话 finale-host-d33 (finale 批次 4 卡 B, 调度 local_bca2c07b), finale ROADMAP P5.4. 按 D33 (Q73 A), 预配对 (P5.1, 宿主 `e88e7bd79`, 证据 [p5.1-pre-pair-20261120.md](p5.1-pre-pair-20261120.md)) 之后, 用 6.8.1 发布候选重新生成 Runtime Kit, 更新模板插件并复跑冒烟. 步骤见 [APK 体积维护者清单](../../dev/apk-size-maintainer-checklist.md) 第 5 节.

## 结论

- 候选: 冻结提交 `3a39de78f05a5237e23a053e89992fa17cbc406f`, 没有修改. 在隔离克隆 `E:/.cache/finale-host-d33` 上构建 (`git clone --shared`, 用 `cp` 放入被忽略的签名配置).
- 构建之后宿主又有两个文档提交 `2d317cf1f` / `b92a74f63` (归档日期与路线图里的路径). 它们只改 `.changelog/`, `.readme/`, `docs/` 与 `app/src/main/assets-app/doc/` (只加入 app 风味的 assets 目录), 不进打包应用模板, 所以本次的 Kit 与模板插件不受影响.
- Runtime Kit: `autojs6-runtime-v6.8.1+6642-3a39de78f05a5237e23a053e89992fa17cbc406f-universal`. universal 模板 23,135,463 字节, arm64-v8a 21,915,713 字节.
- 模板插件 (AutoJs6-Plugin-APK-Builder-Template): `9850ea2`, 只在本地. 版本 1.3.0, build 131, 配对宿主 6.8.1 / 6642. v1.3.0 changelog 的 10 种语言都加了第二步条目 (finale F4).
- 验收:

| 项 | 结果 |
| --- | --- |
| 包门禁 `inrt_gates.py package` | 3 / 3 通过 |
| 体积 (对比 P6.20) | 5 个模板各 +27,320 - 27,328 字节 (+0.12%), 远低于 5% |
| 模板插件 `:app:assembleDebug`, `:app:testDebugUnitTest` | 通过, 73 / 73 |
| 模板插件仓库检查 (`generate_markdown.py --check`, `check_repository.py`) | 通过 |
| 打包应用矩阵 (只读 AVD_API_33, x86_64) | default 39 / 39, dex 39 / 39, texts 10 / 10 |
| 旧域名 (`apk_old_links.py`) | Kit 模板与模板插件 APK 没有; 宿主 appDebug 只有有意保留的兼容映射 |

- 体积报告: [size-release-6.8.1.md](size-release-6.8.1.md) / `.json` (按清单第 5 节命名).

## 1. Runtime Kit

构建在本机运行 (`BUILD_GATE_LOCAL=1`), 因为 Kit 目录 `app/build/runtime-kit/` 不在工作机回传的范围内, 包门禁也要读本机的 `build/intermediates`. BUILD SUCCESSFUL, 18 分 28 秒:

```
./gradlew --no-daemon "-Dorg.gradle.jvmargs=-Xms1g -Xmx12001m -Dfile.encoding=UTF-8 -XX:+UseParallelGC" -Pkotlin.compiler.execution.strategy=in-process -Pautojs.git.sha=3a39de78f05a5237e23a053e89992fa17cbc406f :app:generateRuntimeKit :app:assembleAppDebug :app:assembleAppDebugAndroidTest
```

每个 ABI 的 Kit `template.apk` 与同一次构建的 `app/build/outputs/apk/inrt/release/inrt-v6.8.1-<abi>.apk` 逐字节相同 (sha256 核对), 所以体积报告直接量后者.

## 2. 包门禁

`py -3.12 -I tools/size/inrt_gates.py package --apk app/build/runtime-kit/autojs6-runtime-kit-v6.8.1+6642-universal/template.apk`, 3 / 3 通过:

- classes: 2,939 个类, 名单内 179 个. 名单外的类引用名单内的类 0 处; 引用 38 个排除包 0 处.
- manifest: 49 个组件, 名单外 0 个, 意外的 action 0 个.
- size: 不含签名块 23,123,175 字节, 基线 23,095,855 (P7.1), +27,320 字节, 上限 +102,400.

## 3. 体积

与 P6.20 ([size-p6.20-20261128.md](size-p6.20-20261128.md)) 同口径 (5 个 `inrt-v6.8.1-<abi>.apk`):

| 模板 | P6.20 | 发布候选 | 差 |
| --- | ---: | ---: | ---: |
| arm64-v8a | 21,888,393 | 21,915,713 | +27,320 (+0.12%) |
| universal | 23,108,143 | 23,135,463 | +27,320 (+0.12%) |

armeabi-v7a 同样 +27,320 字节, x86_64 +27,324, x86 +27,328. `resources.arsc` +1,020 字节, 其余是 P6.20 之后各主题的代码改动. 比上一次大得远不到 5%, 不需要另写原因.

- 相对 6.8.0 的模板 (universal 40,481,800): -17,346,337 字节 (-42.8%, 16.54 MiB).
- 相对第一步收口 (P5 预配对, universal 28,980,836): -5,845,373 字节 (-20.2%, 5.57 MiB).
- 宿主 10 种语言可裁的文字合计 3,475,267 -> 1,752,709 (P5) -> 1,121,816 字节, 第二步再少 36%.

## 4. 模板插件

- `runtime-kit/` 换成本次的 universal Kit, 运行 `scripts/sync_version_from_runtime_kit.py runtime-kit`: `runtimeKitId` 改为上面的 id, `VERSION_BUILD` / `PLUGIN_VERSION_BUILD` 为 131 (提交后 `git rev-list --count HEAD` 为 131).
- 脚本在同一宿主版本上重跑会把 `PLUGIN_RELEASE_SEQ` 从 1 推到 2. 已改回 1: 6642 在 `compat-matrix.json` 里还没有发布条目, 发版时 CI 再运行一次脚本得到 664202. 以后重跑 sync 后都要核对 SEQ.
- 契约文档 `docs/remote-build-protocol.md` 的统计不变: 用 aapt2 重新统计默认资源 (先在旧 Kit 上校准), 带中文的默认字符串仍是 439 条, 其中 `legacy_*` 427 条, 没有 `values-en` 的 282 条.
- v1.3.0 changelog 的 10 种语言都加了第二步条目 (finale F4): 打包应用也不再包含只供 AutoJs6 使用的伴生包, 文件管理器, 插件中心, 打包与编译代码及相关的库, 以及 6 个 Runtime 插件的客户端代码, 安装包再小约 5.6 MiB, 合计约小 16.5 MiB. 已有的 "约小 5 MiB" (P4 实测 4.83 MiB) 与 "约小 6 MiB" (DEX 编译器 6.39 MiB) 与实测相符, 不改.
- 构建与单测在工作机上运行: debug APK 46,687,803 字节 (P5.1 时 46,687,211), `:app:testDebugUnitTest` 73 / 73.

## 5. 冒烟与三语言

只读 AVD_API_33 (`avd.sh`, 构建工作机, emulator-5842). 宿主是本次构建的 appDebug x86_64, 测试包是同一次构建的 androidTest, 模板插件是 `9850ea2` 内容的 debug 包:

```
py -3.12 -I tools/inrt-slim/smoke/matrix.py -s emulator-5842 --work <DIR> --abi x86_64 --host-apk app/build/outputs/apk/app/debug/autojs6-v6.8.1-x86_64.apk --test-apk app/build/outputs/apk/androidTest/app/debug/app-app-debug-androidTest.apk --template-apk <模板插件 debug universal APK> --combos default,dex --strict --zxing-jar <zxing core 3.4.1 jar>
```

| 组合 | 结果 | smoke 包 (字节) | minimal 包 (字节) |
| --- | --- | ---: | ---: |
| default | 39 / 39 | 22,356,727 | 22,114,487 |
| dex (带运行时 DEX 编译) | 39 / 39 | 29,090,907 | 28,848,669 |
| texts (zh-CN / en / ar 的设置, 日志与共享存储页) | 10 / 10 | - | 22,114,487 (storage 变体) |

覆盖: 打包, 7 个 DEX 不带 D8 与 API 数据库, 两种服务的声明与运行 (无障碍选择器找到 TextView, 服务在 41 ms 内就绪), 悬浮窗, 通知监听, 定时任务, `loadJar` / `loadAar`, 运行时 DEX 编译的拒绝与 dex 组合的可用, WebView 与 JavaAdapter, 宿主专用短名与 6 种只在 AutoJs6 中可用的功能的报错, ZXing, 布局分析 (菜单 7 项, 不含 "Generate code"), 控制台活动, 共享存储与界面文字.

前两轮没有计入 (都不是候选的问题):

| 轮次 | 现象 | 原因 | 处置 |
| --- | --- | --- | --- |
| 第一轮 | 两个组合的打包都是 status 3: `Remote APK build requires native libraries, but the host did not provide a build input archive.` | 命令漏了 `--abi x86_64`. 冒烟工程默认的 abis 是 arm64-v8a, 宿主按目标 ABI 从自身 APK 取每次都带的终端库 (`libjackpal-*.so`); 装的是 x86_64 分包, 取不到, 归档为空就不提供 (`RemoteApkBuildRequestPreparer.writeBuildInputsArchive` 返回 null), 模板按 `DEFAULT_NATIVE_LIBRARIES` 要求归档 | 加 `--abi x86_64` (P6.15 - P6.20 都是这样跑的) |
| 第二轮 | default 与 dex 都是 38 / 39, 只差 `smoke accessibilitySelector` (`not found, service after 8083 ms`) | 截屏: "System UI isn't responding" 对话框盖住打包应用 (P6.15 / P6.19 / P6.20 证据记过的工作机模拟器环境问题) | `am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS` 后重跑, 即上表 |

只读 AVD 关闭后数据即丢弃, 所以没有运行 `smoke_check.py restore`.

## 6. 旧域名

`D:/idea-projects/.claude/boards/notes/finale/fleet-tools/apk_old_links.py`:

- Kit universal `template.apk` 与模板插件 debug APK: 没有旧域名.
- 宿主 appDebug universal: 只有 `classes25.dex` 里的 `docs.autojs6.com`. 它来自 `DocsUtils.kt` 把旧自定义域名的已存地址映射到新的文档页面, 是有意保留的兼容映射.

## 7. 宿主之后若再有修复

按清单第 5 节重跑: 隔离克隆新的冻结提交并构建 (第 1 节的命令), 包门禁 (第 2 节), 体积对比 (覆盖 `size-release-6.8.1.*`, 仍对比 P6.20), 模板插件换 Kit 并运行 sync (核对 SEQ 仍是 1), 模板插件构建与单测, 冒烟矩阵 (在 x86_64 模拟器上要加 `--abi x86_64`), 旧域名扫描. 修复动了 `plugin-api/` 时再重新生成 Maven Central 上传包.
