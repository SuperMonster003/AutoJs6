# inrt-slim 体积汇总 (P6.20 第二步收口, 2026-11-28)

对应 [ROADMAP](../ROADMAP.md) P6.20. 本卡在同一个基点上重测了全部模板: 宿主 `7ecb10dac` (6.8.1, VERSION_BUILD 6642), 隔离克隆, `BUILD_GATE_LOCAL=1` 在本机运行 `:app:generateRuntimeKit`, 得到 Runtime Kit v6.8.1+6642 的 universal 模板与 4 个 ABI 模板. 第二步各条目的贡献取自各卡已入库的证据, 每行注明出处. 第一步的汇总见 [size-summary-20261120.md](size-summary-20261120.md). 模板报告是 [size-p6.20-20261128.md](size-p6.20-20261128.md) / `.json`, 本文的机读版是 `size-summary-20261128.json`. 回归与覆盖见 [p6.20-20261128.md](p6.20-20261128.md).

## 1. 结论

- 模板 arm64-v8a: 39,262,046 -> 21,888,393 字节 (-17,373,653, -44.3%, 20.87 MiB). universal: 40,481,800 -> 23,108,143 字节 (-17,373,657, -42.9%, 22.04 MiB).
- 第一步 (P1 - P5): universal -11,500,964 字节 (-28.4%), 到 P5 为 28,980,836.
- 第二步 (P6): universal 28,980,836 -> 23,108,143, -5,872,693 字节 (-20.3%). 分成三部分:
  - 各实施条目的实测合计 -6,006,009;
  - P5 到 P6.9 起点之间, 其他主题的提交 +13,528;
  - P6.9 到本卡之间, 其他主题的提交 +119,788.
- 第二步的减少按组 (arm64): DEX -4,826,922 (82%), resources.arsc -811,300 (14%), res -202,277 (3%), 其余 -32,198.
- 各条目实测与预测的比: 多数在 98% - 114% 之间. 偏差较大的四项:
  - P6.13: 87%, 因为 JVM 部分推迟到 P6.27 (D58);
  - P6.17a: 预测只计了 DEX;
  - P6.18: 卡里重算后为 108%;
  - P6.26: 81%, 因为预测是上限.
- 打包应用的清单组件: 136 -> 50 (P1) -> 49 (P6.9 去掉 ZXing 的 `CaptureActivity`), 名单外 0.
- 可达性 (research-03 口径, 35 个包):
  - 顶层类 5412 -> 2932;
  - 名单内的类 1561 (27,962 KiB, 32.3%) -> 179 (2,433 KiB, 5.5%).
- 模板里还留着宿主专用代码 498,920 定义字节, 13 个包, 折合约 336 KB:
  - 单个包最多 94,120 定义字节, 约 63 KB, 都低于 100 KB 的搬迁成本线;
  - 每个包留下的原因见第 6 节.
  - 另有留在 main 的 python 存根 99,237 定义字节 (D57).
- 打包样例 (XQ-AT72, Android 12, arm64-v8a, minimal, 默认选项): P5 27,953,484 -> 22,069,452 字节 (-5,884,032, -21.0%).

## 2. 口径

- 模板: 宿主 inrtRelease 的 `template.apk`, 即 `:app:generateRuntimeKit` 输出的 `inrt-v6.8.1-<abi>.apk` (ABI 分包打开). 各卡证据多用 `:app:assembleInrtRelease` 的 universal (ABI 分包关闭), 两者对 universal 是同一个产物 (P4.3 证据核对过逐字节相同). P6.19 卡在 `a2b372243` 上量得 23,108,139, 本卡 23,108,143, 中间的提交只改了 4 字节.
- 各卡的数字在各自的基线上量 (卡开工时的 master 或导出副本), 前后两卡之间相差的其他提交不归入本主题. 合计与总差的差额写在第 3 节 "其他提交".
- DEX 归属是 apkanalyzer `dex packages` 的定义字节 (不含共享的字符串, 类型, 方法与字段表). 折合 APK 时乘本次实测的 "压缩 DEX / 定义字节" 0.674 (P5 为 0.680, P4.3 为 0.685).
- zip 内容按 4 KiB 对齐, 小于 4 KiB 的差别在总字节里可能看不出.

## 3. 模板: 第二步各条目的贡献

预测出自 [p6-eval-20261120.md](p6-eval-20261120.md) 第 9 / 11 节与 [p6.21-plugin-clients-20261121.md](p6.21-plugin-clients-20261121.md) 第 5 节, 卡内重算过的以卡内为准. 按落地先后排列. 字节为 universal 模板, 负数为减少.

| 条目 | 卡的基线 -> 结果 | 实测 | 预测 | 实测 / 预测 | 说明 | 出处 |
| --- | --- | ---: | ---: | ---: | --- | --- |
| P6.9 + P6.10 | 28,994,364 -> 28,340,861 | -653,503 | -668,971 | 98% | E1, ZXing 与小库改 `appImplementation`, `core.companion` 搬迁 | [p6.9-p6.10](p6.9-p6.10-20261121.md) |
| P6.14 | | -349,024 | -334,410 | 104% | 文件管理 (D36) | [p6.14-p6.17](p6.14-p6.17-20261126.md) 第 6 节 |
| P6.17a | | -117,921 | -52,422 | 225% | wdullaer; 预测只计 DEX, DEX 部分 -46,100 与之吻合, 其余是库资源 | 同上 |
| P6.17b | | -22,844 | -19,865 | 115% | | 同上 |
| P6.17c | | -33,188 | -49,326 | 67% | | 同上 |
| (P6.14 + P6.17 合计) | 28,354,321 -> 27,833,948 | -522,977 | -456,023 | 115% | 另有变基带进的 +2,604 | 同上 |
| P6.11 | 28,354,317 -> 28,032,659 | -321,658 | -288,544 | 111% | 打包页与签名 (单独量, 在 `b47ebe5a4` 上) | [p6.11-p6.13](p6.11-p6.13-20261126.md) |
| P6.13 | (两卡合计 27,833,948 -> 26,905,186, -928,762) | -607,104 | -697,981 | 87% | 编译支持; JVM 部分推迟到 P6.27 (D58), 卡内调整后的预测为 -519,755 / -561,355 | 同上 |
| P6.12 + P6.23 | 28,354,325 -> 28,023,661 | -330,664 | 约 -317,000 | 104% | 预测 384,419 扣掉留在 main 的 python 存根 (Q136 / D57, 约 67.4 KB) | [p6.12-p6.23](p6.12-p6.23-20261126.md) |
| P6.24 | 26,586,996 -> 26,611,568 | +24,572 | - | - | 只加占位机制, 不搬类 | [p6.24](p6.24-20261126.md) |
| P6.27 | 26,586,988 -> 26,383,593 | -203,395 | -178,226 | 114% | JVM 源码引擎 (D58) | [p6.27](p6.27-20261126.md) |
| P6.15 + P6.16 + P6.22 | 26,420,193 -> 24,840,795 | -1,579,398 | -1,421,152 | 111% | 插件中心 1,108,211 + network 207,655 + Node 离线文档 105,286 (预测) | [p6.15-p6.16-p6.22](p6.15-p6.16-p6.22-20261126.md) |
| P6.25 | 24,900,773 -> 24,228,594 | -672,179 | -636,856 | 106% | camera / gallery / terminal / yolo / installer / plugins.tools 的后端 | [p6.25](p6.25-20261127.md) |
| P6.18 | 24,902,573 -> 24,380,452 | -522,121 | -485,126 | 108% | 宿主残留; P6.8 的原估计约 278 KB, 卡内按定义字节重算为 485,126 | [p6.18](p6.18-20261127.md) |
| P6.26 | 23,724,925 -> 23,258,067 | -466,858 | -573,369 | 81% | alarms / video / audio 的子模块, batchRename, ai.agent; 预测是上限 | [p6.26](p6.26-20261127.md) |
| P6.19 | 23,258,863 -> 23,108,139 | -150,724 | 约 -139,000 | 108% | `core.debug` (D48) | [p6.19](p6.19-20261127.md) |
| **合计** | | **-6,006,009** | | | | |

- 第二步起点 (P6.9 卡的基线) 28,994,364 -> 本卡 23,108,143 = -5,886,221. 与合计相差 +119,788, 来自其他主题这段时间的提交 (新文案, 新模块与插件客户端代码), 不逐项归因.
- P5 (28,980,836) 到 P6.9 卡的基线之间另有 +13,528, 同样来自其他提交.
- 全程 (universal): 第一步 -11,500,964, 其他提交 +13,528, 第二步各条目 -6,006,009, 其他提交 +119,788, 合计 -17,373,657.

### 3.1 本卡的 5 个模板

| 模板 | 字节 | MiB | 条目 | 与基线之差 | 与 P5 之差 |
| --- | ---: | ---: | ---: | ---: | ---: |
| universal | 23,108,143 | 22.04 | 3278 | -17,373,657 (-42.9%) | -5,872,693 (-20.3%) |
| arm64-v8a | 21,888,393 | 20.87 | 3260 | -17,373,653 (-44.3%) | -5,872,697 (-21.2%) |
| armeabi-v7a | 21,834,745 | 20.82 | 3260 | - | - |
| x86_64 | 21,904,171 | 20.89 | 3260 | - | - |
| x86 | 21,907,817 | 20.89 | 3260 | - | - |

各 ABI 模板只差原生库 (`libc++_shared.so` 等 6 个文件, 压缩后 0.34 - 0.41 MiB). 基线与 P5 只量过 universal 与 arm64-v8a.

## 4. 分组 (arm64-v8a, zip 内压缩字节)

数字出自 `size-baseline-2026-11-18.json`, `size-p5-20261120.json` 与本卡 `size-p6.20-20261128.json` 的 `groups`.

| 组 | 基线 | P5 | P6.20 | 第二步 (P5 -> P6.20) | 全程 |
| --- | ---: | ---: | ---: | ---: | ---: |
| DEX | 10 个, 27,297,396 | 8 个, 21,405,363 | 7 个, 16,578,441 | -4,826,922 (-22.5%) | -10,718,955 |
| `resources/new_api_database.ser` | 3,068,142 | 无 | 无 | 0 | -3,068,142 |
| resources.arsc (不压缩) | 5,310,152 | 3,173,428 | 2,362,128 | -811,300 (-25.6%) | -2,948,024 |
| res | 3021 个, 2,150,675 | 2690 个, 1,784,694 | 2512 个, 1,582,417 | -202,277 | -568,258 |
| `lib/arm64-v8a` | 411,853 | 411,849 | 411,851 | +2 | -2 |
| 清单 | 16,086 | 11,220 | 10,334 | -886 | -5,752 |
| 其余 (assets, 松散资源, META-INF) | 557,966 | 557,649 | 547,782 | -9,867 | -10,184 |
| zip 结构 (文件头与目录) | 条目 3801, 449,776 | 条目 3465, 416,887 | 条目 3260, 395,440 | -21,447 | -54,336 |
| APK | 39,262,046 | 27,761,090 | 21,888,393 | -5,872,697 | -17,373,653 |

- DEX 定义方法: 405,861 -> 305,556 -> 245,841. 定义字节: 41,668,218 -> 31,461,799 -> 24,591,256.
- `org.autojs.autojs` 的定义字节 (原始 MiB): 16.52 -> 13.60 -> 8.97.
- `org.autojs.plugin` (官方插件 API 存根) 的定义字节: 1,604,888 -> 1,603,431 -> 662,321. 第二步把只被宿主用到的存根改成了 `appImplementation`.
- resources.arsc: 宿主 10 种非默认语言合计可裁 3,475,267 -> 1,752,709 -> 1,121,486. 第二步 -631,223, -36.0%. 默认配置 897,238 -> 776,943 -> 710,372. 现在每种语言的可裁字节在 47,411 (en) 到 171,759 (ru) 之间, 明细见 [size-p6.20-20261128.md](size-p6.20-20261128.md).
- 第二步的 DEX 定义字节减少 6,870,543:
  - `org.autojs.autojs` -4,854,800;
  - 插件 API 存根 -941,110;
  - 其余约 1.07 MB, 主要是移出的库 (ZXing, apksig, Markwon, retrofit2, wdullaer 等).

## 5. 清单与可达性

- 清单 ([manifest-audit](p6.20-20261128.md) 第 3 节): 合并清单 49 个组件, 名单外 0 个. 两个条件声明 (无障碍服务, 通知监听服务) 照常, 由打包选项决定是否保留 (P1.5).
- 名单允许但未声明的组件只剩 ZXing 的 `CaptureActivity`: P6.9 移出 ZXing Android Embedded 后它不再出现, 名单里保留这一项不影响审计.
- 历程: 基线 136 个 (名单外 78 个), P1 之后 50 个 (名单外 0 个), P6.9 之后 49 个.
- 可达性 (`inrt_reach_report.py`, 名单 `tools/size/inrt-host-only-packages.txt`, 35 个包, research-03 口径; 报告随 p6.20 证据):

| | 顶层类 | KiB | 名单内的类 | 名单内 KiB | 可达 | 不可达 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 基线 (P0.2) | 5412 | 86,444 | 1561 | 27,962 (32.3%) | 1436 | 125 |
| P6.19 | 3024 | - | - | - | - | - |
| P6.20 | 2932 | 44,362 | 179 | 2,433 (5.5%) | 173 (2,285 KiB) | 6 (148 KiB) |

- 不可达的 6 个类不需要处理:
  - 5 个是 Room 生成的 `_Impl`, 由 Room 按反射加载, 所以静态分析里看不到引用: `storage.history.HistoryDao_Impl`, `storage.history.HistoryDatabase_Impl`, `theme.app.ColorHistoryDao_Impl`, `theme.app.ColorHistoryDatabase_Impl`, `theme.app.PaletteHistoryDao_Impl`;
  - 1 个是 `model.explorer.PrivilegedAccessMode` 枚举 (只有常量被内联引用).
- 两道包门禁都通过:
  - `--assert-no-refs tools/size/inrt-host-ui-cluster.txt`: inrt 字节码不引用名单内的类;
  - `--assert-no-package-refs tools/size/inrt-excluded-packages.txt`: 不引用已移出的库与存根.

## 6. 模板里留下的宿主专用代码

按 research-03 名单的默认分组统计 (arm64-v8a 模板, apkanalyzer 定义字节, 按顶层类合并内部类). 这些包被打包应用也会用到的代码引用, 所以留在共用源集; 单独搬走一个包的成本线约 100 KB APK (第二步评估 `p6-eval-20261120.md` 的口径), 下面每个包都低于它.

| 包 | 组 | 类 | 定义字节 | 约合 APK | 主要的类 | 为什么留下 |
| --- | --- | ---: | ---: | ---: | --- | --- |
| `storage` | host-logic | 41 | 94,120 | 63 KB | HistoryDao_Impl, RoomDowngrade, TrashRepository, HistoryRepository, DatabaseRecovery | 定时任务 (`timing.TimedTask` / `IntentTask` / `TimedTaskManager`) 与颜色历史用同一套数据库与降级保护 (db-downgrade 主题); 其中 `storage.history` 64,937 字节随 D61 的清理调度留下, 前提已过时, 见 Q237 |
| `ui.floating` | host-ui | 25 | 91,557 | 62 KB | FilterProfileDialog, InspectorSearchBar, LayoutBoundsFloatyWindow | `layoutinspector` 20 个类 83,155 字节: 打包应用保留布局检查 (D9, D23); 其余 5 个类是它用的悬浮窗基类 |
| `model.explorer` | host-logic | 19 | 89,978 | 61 KB | PrivilegedFileSaveEngine, PrivilegedFileEngine, PrivilegedFileBackupEngine | 特权文件读写 (Shizuku / Root) 与文件管理的收藏 / 最近列表的设置数据, 被 `files` 模块与设置数据捕获引用 (D36) |
| `core.plugin.center` | host-logic | 31 | 68,474 | 46 KB | PluginInfoServiceHost, PluginAbiUtils, InstalledPluginMetadataStore, PluginTrustManager | 打包应用里脚本也要发现, 启用, 信任已安装的插件 (D35) |
| `theme.app` | host-ui | 9 | 41,906 | 28 KB | ColorEntities, IntelligentSummaryFormatter, ColorHistoryDao_Impl | `colors` 模块 (`ColorsThemeValues`), 颜色库与设置数据捕获引用 |
| `ui.edit` | host-ui | 12 | 34,971 | 24 KB | EditorEncodingDetector, AceEditorLspPreferences, EditorEnginePreferences | 编码识别 (`StringUtils`, 历史记录) 与编辑器设置键 (`core.pref.keys.EditorKeys`) |
| `apkbuilder` | host-logic | 8 | 24,668 | 17 KB | ApkBuilder, ApkBuildLibrary, ApkBuildLibraryCatalog | `ApkBuilder` 门面, 在打包应用里回答 `APK_BUILDER` (D38, P6.11) |
| `core.plugin.dex` | host-logic | 20 | 22,574 | 15 KB | DexCompilerLocalInputSetFreezer, DexCompilerClasspathDecisionRunner | 本地 D8 的判定与 "运行时 DEX 编译" 附加件的入口 (P2.7, D39) |
| `ui.main` | host-ui | 10 | 13,802 | 9 KB | CommandBasedPermissionItemHelper, PermissionItemHelper | `permission.*` 与 `app.tool.*` 共用的权限项辅助类 |
| `external.shortcut` | host-ui | 3 | 9,177 | 6 KB | ShortcutBackupArchive, ShortcutBackupEntry | 设置数据的快捷方式编解码 (`SettingsDataCapture`, `ShortcutDataCodec`) |
| `ui.explorer` | host-ui | 2 | 5,761 | 4 KB | ExplorerMenuCustomization, ExplorerMenuIds | 设置键 `core.pref.keys.ExplorerKeys` |
| `core.plugin.typescript` | host-logic | 1 | 1,323 | 1 KB | TypeScriptPreparation | `CompileSupport` 与执行入口判断 TypeScript 源 (P6.13) |
| `ui.settings` | host-ui | 1 | 609 | 0.4 KB | MemoryDiagnosticsEntry | 控制台与内存诊断 |
| 合计 | | 182 | 498,920 | 336 KB | | |

不在上面名单里, 但按决定留在模板里的:

| 内容 | 类 | 定义字节 | 决定 |
| --- | ---: | ---: | --- |
| python 运行时存根 `org.autojs.plugin.python.runtime.api` | 54 | 99,237 | D57 (Q136): 留在 main, 打包应用里由 `PYTHON` 报错 |
| `core.plugin.python` | 2 | 686 | Q136: 超时与参数的两个小类 |
| `core.debug` | 4 | 3,926 | D48 / P6.19: `DebugHooks` 登记点与三个空接口 |
| `storage.history` 的清理调度 (HistoryCleanup 等) | 4 | 4,595 | D61; 已包含在上表 `storage` 中 |

## 7. 打包样例

模板插件 1.3.0 (导出副本 `4785cae`, Runtime Kit 换成本卡的, 不推送) 在设备上打出的应用. smoke / minimal 两个变体, 5 种选项组合, 见 [p6.20-20261128.md](p6.20-20261128.md) 第 2 节.

XQ-AT72 (arm64-v8a, Android 12) 与 P5.2 矩阵 (`p5.2-matrix-20261120.md`) 的同一台设备, 同一组合比较:

| 组合 | smoke | minimal | P5 minimal | minimal 之差 |
| --- | ---: | ---: | ---: | ---: |
| default | 22,311,690 | 22,069,452 | 27,953,484 | -5,884,032 (-21.0%) |
| services-off | 22,311,692 | 22,069,449 | 27,953,482 | -5,884,033 |
| zh-en (zh-Hans + en) | 21,308,170 | 21,061,836 | 26,376,525 | -5,314,689 |
| dex (运行时 DEX 编译) | 29,045,869 | 28,803,629 | 34,687,663 | -5,884,034 |
| minimal (最小选项) | 21,213,961 | 20,971,724 | 26,224,972 | -5,253,248 |

AVD_API_33 (x86_64) 不在 P5.2 的设备里, 只列本卡的数字 (P6.19 卡在同一镜像上的 minimal 为 22,085,818):

| 组合 | smoke | minimal |
| --- | ---: | ---: |
| default | 22,328,055 | 22,085,815 |
| services-off | 22,328,055 | 22,085,815 |
| zh-en | 21,324,536 | 21,078,199 |
| dex | 29,062,235 | 28,819,997 |
| minimal | 21,230,329 | 20,983,991 |

- 默认选项的 minimal 比 arm64-v8a 模板大 181,059 字节, 主要是 V1 签名 (见 ROADMAP 第 1.2 节).
- 语言只留 zh-Hans + en: P5 时省 1,576,959, 现在省 1,007,616. 第二步又把每种语言的文字减了约 36% (第 4 节), 所以这个选项省得少了.
- "运行时 DEX 编译" 附加件: +6,734,177, 与 P5 (+6,734,179) 相同.
- 不声明两个服务在总字节里看不出差别, 原因同第一步: 被 4 KiB 对齐吸收.
- typescript 变体 (本机 AVD_API_37.1_16K, x86_64): 22,090,323 字节. P6.13 时为 26,460,018.

## 8. 复现

- 模板: 在宿主 `7ecb10dac` 的隔离克隆里运行 `BUILD_GATE_LOCAL=1 D:/idea-projects/.claude/tools/build_gate.sh ./gradlew :app:generateRuntimeKit`, 然后运行 `py -3.12 -I tools/size/inrt_size_baseline.py --template <5 个 inrt-v6.8.1-*.apk> --compare docs/inrt-slim/evidence/size-p5-20261120.json --json ... --markdown ...`.
- 残留: `apkanalyzer dex packages --defined-only <arm64 模板>` 的输出, 按 `tools/size/inrt-host-only-packages.txt` 的默认分组合并 (本卡临时脚本, 未入库; 数字在 JSON 的 `residue_*`).
- 可达性与清单: `py -3.12 -I tools/size/inrt_reach_report.py --variant inrtRelease --assert-no-refs tools/size/inrt-host-ui-cluster.txt --assert-no-package-refs tools/size/inrt-excluded-packages.txt`, `py -3.12 -I tools/size/inrt_manifest_audit.py`. P7.1 之后可以用 `py -3.12 -I tools/size/inrt_gates.py package`.
