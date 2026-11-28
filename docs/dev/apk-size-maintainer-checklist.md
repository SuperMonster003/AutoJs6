# APK 体积维护者清单

更新日期: 2026-09-18 (第 5 节打包应用模板为 2026-11-28). 对应 [APK 体积 Roadmap](apk-size-reduction-roadmap.md) P7.1, 阶段汇总见 [apk-size-summary-20260918.md](evidence/apk-size-summary-20260918.md). 与 [16 KB 维护者收尾清单](page-size-16kb-maintainer-checklist.md) 并列: 前者管原生库对齐, 本文管安装包体积.

## 1. 发版前检查 (每次发布必做)

1. 构建发布产物: `./gradlew :app:assembleAppRelease` (度量口径 D1: universal 与 arm64-v8a 两个 APK).
2. 与上一发布的报告比较并落盘:

   ```bash
   python tools/size/apk_size_report.py \
       app/build/outputs/apk/app/release/autojs6-v<ver>-universal.apk \
       app/build/outputs/apk/app/release/autojs6-v<ver>-arm64-v8a.apk \
       --compare docs/dev/evidence/apk-size-release-<上一版本>.json \
       --json docs/dev/evidence/apk-size-release-<ver>.json \
       --markdown docs/dev/evidence/apk-size-release-<ver>.md \
       --max-growth-percent 5
   ```

   脚本按文件名 (版本号替换为 `*`) 匹配上一发布的条目, 退出码 3 表示某个 APK 比上一发布大了 5% 以上 (报告仍会写出). 首次发布时 `--compare` 用 [基线](evidence/apk-size-baseline-20260917.json) 或最近的阶段报告 ([P6.6](evidence/apk-size-p6-6-20260918.json)).
3. 退出码 3 时, 在 PR / 提交说明里写明增长原因 (新依赖, 新资产, 新原生库或方法数增长), 并引用报告中对应的分组 / DEX 包行; 不接受 "未知". 增长若来自有意的功能, 记录后照常发布; 若来自误入的依赖 (报告 "仅被引用" 行或 DEX 表中的新包), 先修再发.
4. 提交 `evidence/apk-size-release-<ver>.{json,md}`, 下一次发布以它为 `--compare` 输入.

## 2. 日常开发默认值 (已采用, 无需再问)

- 新增依赖前先看它在 DEX 表中的落点: 大于 150 KiB 原始 DEX 的包会出现在报告的 DEX 表 (`--dex-min-kib`), 提交说明写明体积代价; 优先使用平台 API 或已有依赖 (P2 / P6.1 / P6.2 的做法).
- 位图资源直接放无损 WebP (`res/drawable*/`), 启动 / 快捷方式图标 (`mipmap*/`) 保持 PNG; 九宫格保持 `.9.png` (P6.6).
- 只给脚本按名字使用的资源目录 (drawable 图标集, `res/anim` AOSP 动画集, string / color / style) 不按 lint `UnusedResources` 删除; 删除应用内部遗留资源前用 `git grep -w` 复核并写入证据 (P6.6, D19); 新增或删除 `res/anim` 视图动画时同步文档 `uiAttributes.md` 的「动画资源」清单.
- 资产剪除清单在 `app/build.gradle.kts` 的 `appMergedAssetPruneIncludes`; 内置版本历史只保留 zh-Hans 与 en (`bundledChangelogLanguageTags`, P6.5), 新增语言时把标签加进推导列表.
- Rhino 只打包瘦身 jar (`slimRhinoJar`, 去掉 `org/jline/**`), 编译与测试仍用完整 jar (P1).
- 打包排除 (`packaging.resources.excludes`) 用 java.nio glob, `dir/**/*` 只匹配深度 >= 2, 需要时写 `dir/*` (P1).
- 不做 minify / R8 (D10); `com.stardust` 兼容包保留 (D16); joda-time 时区表保留 (P6.3); 旧版 dx 1.7.0 为 API 24 / 25 保留 (D18, 7.x 退出支持时再删).

## 3. 受门禁的体积项 (发布不阻塞, 评审时只更新状态)

| 编号 | 内容 | 门禁 | 预估 |
| --- | --- | --- | --- |
| P5.2 | 去掉运行时 R8 (`com.android.tools.r8` + `new_api_database.ser`) | D5: DEX 编译器插件晋级默认路径, 且 `loadAar` / `defineClass` 有非 R8 方案 | 约 5.5 MiB |

## 4. 证据与工具

- 度量工具 `tools/size/apk_size_report.py` (P0.1): zip 分组, 最大条目, `apkanalyzer dex packages` 的包级 DEX 原始字节, `--compare` 差异表, `--max-growth-percent` 门禁.
- 基线 [apk-size-baseline-20260917.{json,md}](evidence/apk-size-baseline-20260917.md); 各阶段报告 `evidence/apk-size-p*-2026091{7,8}.{json,md}` 与说明文档 `evidence/apk-size-p*-<主题>-<日期>.md`.
- 设备验证脚本 (未纳入仓库) 位于 `build/tmp-size/`; 复现方法写在各阶段证据的 "验证" 一节.
- `:app:lintAppDebug` 需要更大的守护进程堆: `./gradlew :app:lintAppDebug --offline --no-daemon "-Dorg.gradle.jvmargs=-Xms1g -Xmx10g -Dfile.encoding=UTF-8 -XX:+UseParallelGC"` 约 10 分钟; 默认 4 GB 堆会在约 60 分钟后守护进程消失 (2026-09-18 实测). 报告 `app/build/reports/lint-results-appDebug.xml` 的 `UnusedResources` 只是候选集, 处理规则见第 2 节.

## 5. 打包应用模板 (inrt)

对应 [inrt-slim Roadmap](../inrt-slim/ROADMAP.md) P5.4, D33 与 P7.1, 各阶段体积见 inrt 体积汇总的 [第一步](../inrt-slim/evidence/size-summary-20261120.md) 与 [第二步](../inrt-slim/evidence/size-summary-20261128.md); 两步做了什么, 代价与以后怎么维持见 [inrt-slim 最终报告](../inrt-slim/evidence/final-report-20261128.md). 打包应用的体积主要由 Runtime Kit 里的 `template.apk` (inrtRelease) 决定; 模板插件只附加打包选项选中的部分 (运行时 DEX 编译附加件), 再按选项裁剪 (ABI, 保留语言, 服务声明). 新增的代码, 资源, 字符串, 清单组件与依赖放在哪里, 以及各道门禁, 见 [宿主与打包应用的源集规则](inrt-source-sets.md).

2026-11-28 (P7.1) 起, 模板的门禁已接入推送前检查与 CI (`tools/size/inrt_gates.py`, 那份文档第 6 节): 源码门禁每次都跑, 包门禁 (可达性的两道断言, 清单审计, 体积上限) 在构建 inrt release 之后跑. 体积上限的基线在 `tools/size/inrt-size-budget.json`, 有意的增长在同一个提交里用 `inrt_size_gate.py --update` 更新. 下面第 1 条是发版时另做的完整报告.

1. 发版前, 生成正式 Runtime Kit 时 (`:app:generateRuntimeKit`, 它依赖 inrtRelease 的组装; 不要在同一条命令里显式请求 `:app:assembleInrtRelease`, 那会关掉 ABI 分包, Runtime Kit 缺 arm64-v8a 模板):
   - 包门禁: `py -3.12 -I tools/size/inrt_gates.py package --apk app/build/runtime-kit/autojs6-runtime-kit-v<ver>+<build>-universal/template.apk`, 退出码 0. 其中的清单审计要求名单 `tools/size/inrt-manifest-allowlist.txt` 之外没有组件: 新组件确属打包应用时写进名单, 提交说明写明理由; 宿主专用的组件改声明在 `src/app/AndroidManifest.xml`. 体积上限超了时按输出的增长表处理 ([源集规则](inrt-source-sets.md) 第 6 节).
   - 体积对比:

     ```bash
     py -3.12 -I tools/size/inrt_size_baseline.py \
         --template app/build/runtime-kit/autojs6-runtime-kit-v<ver>+<build>-arm64-v8a/template.apk \
         --template app/build/runtime-kit/autojs6-runtime-kit-v<ver>+<build>-universal/template.apk \
         --source "host <hash> (<ver>, VERSION_BUILD <build>) Runtime Kit template.apk" \
         --compare docs/inrt-slim/evidence/size-<上一次>.json \
         --json docs/inrt-slim/evidence/size-release-<ver>.json --markdown docs/inrt-slim/evidence/size-release-<ver>.md
     ```

     首次用 `docs/inrt-slim/evidence/size-p6.20-20261128.json` (第二步收口时的模板, 宿主 `7ecb10dac`; 第一步收口时为 `size-p5-20261120.json`) 作 `--compare` 输入. 模板 (universal 或 arm64-v8a) 比上一次大 5% 以上时, 在提交说明里写明原因 (新的共用代码, 资源, 依赖或原生库), 并引用报告中对应的 DEX 包行或 arsc 语言行; 不接受 "未知". 宿主专用的代码或资源误入共用源集时先修再发. 提交报告, 下一次以它为 `--compare` 输入.
2. 配对 (D33): 6.8.1 的 Runtime Kit 与模板插件 1.3.0 是用发布前的 HEAD 预配对的. 发布候选出来后, 用它重新生成 Runtime Kit, 模板插件更新 `runtime-kit/` (插件仓库 `scripts/sync_version_from_runtime_kit.py runtime-kit`) 并构建, 在至少一台设备上重跑冒烟 (`tools/inrt-slim/smoke/smoke_check.py`, 或 `tools/inrt-slim/smoke/matrix.py --combos default`) 与三语言检查 (`tools/inrt-slim/packaged_texts_check.py --storage-app`), 然后把 Runtime Kit 发布到 AutoJs6-Runtime-Kits, 插件按其发布流程发版.
3. 日常: 改了共用源集 (`src/main`, `src/debug`, `src/release`), app 风味源集, 名单 `tools/size/inrt-host-ui-cluster.txt`, 资源或任何 `values*` 字符串之后, 运行 `py -3.12 -I tools/size/inrt_gates.py source` (约 30 秒, 三道源码门禁), 退出码为 0; 改了依赖, 清单或 `tools/size/inrt-excluded-packages.txt` 之后, 先构建 `:app:assembleInrtRelease` (`BUILD_GATE_LOCAL=1`), 再运行 `py -3.12 -I tools/size/inrt_gates.py package`. 推送前检查与 CI 会再跑一次. 新的代码, 资源与字符串放在哪里见 [源集规则](inrt-source-sets.md).
