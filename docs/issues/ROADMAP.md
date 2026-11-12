# GitHub issue 处理路线图 (issues): #594 打包应用前台服务权限, #596 launchConfig 反向别名

更新日期: 2026-11-12 (立项: 两轮选择题, Q1-Q5 拍板为 D1-D5)

本文是 GitHub issue #594 "打包应用自定义 permissions 后开启前台服务即崩溃" 与 issue #596 "launchConfig 反向别名每保存一次翻转一次" 的可执行状态表. 它记录立项时在代码里核实的事实 (第 1 节), 维护者 2026-11-12 经两轮选择题确认的 5 项决策 (第 2 节), 派生技术决策 (第 3 节), 红线 (第 4 节), 阶段任务 (第 5 节) 与附录 (决策记录, 证据, 待决事项, 文件地图). 主题名 `issues` 之后可以继续接收新的 GitHub issue: 新 issue 在第 1 节加一小节, 在第 5 节加一个阶段, 不另起文件.

核心目标一句话: 打包应用无论 `project.json` 的 `permissions` 怎么写, 开启 "前台服务" 都不会崩溃; `launchConfig` 的反向别名 (`hideLogs` 等) 读取, 保存, 再读取后键名与取值都不变; `project.json` 的全部字段有一页完整的参考文档; 以上由仓库内的测试与可复用的真机脚本证明.

使用方式:

1. 每次会话开始时, 从第 5 节选取未完成条目, 按阶段顺序推进; 条目完成后勾选 `[x]` 并追加证据 (提交 hash / 测试类名与用例数 / 设备型号与 API / 关键数值).
2. 第 2 节固定决策不再重新讨论; 第 3 节派生决策可在标注的推翻点之前推翻 (推翻时在附录 A 记一行理由); 附录 C 待决事项由调度会话用选择题请维护者拍板, 结果回填第 2 节或第 3 节.
3. 工程约定以仓库 `AGENTS.md` 与 `../COMMON_AGENTS.md` 为准 (ASCII 标点, 共享工作区, 宿主只本地提交不推送). 真机规则见 `../.claude/rules/device-testing.md`: 手机上需要人工确认的对话框由维护者操作; 多步验证写成仓库内可复用脚本, 输出只保留通过 / 失败与关键数值.
4. 多语言文案一次写全 (`../.claude/rules/all-languages.md`): 字符串 11 个 values 目录, changelog 10 种语言, 翻译不留给维护者.

---

## 0. 阶段总览

| 阶段 | 目标 | 完成条件 | 仓库 | 预计会话数 |
| --- | --- | --- | --- | --- |
| P1 issue #596 反向别名往返 | 5 个反向别名经 "读取 -> 写回 -> 读取" 后键名与取值不变, 正向别名与规范键不受影响 | P1.1-P1.3 勾选, 往返测试修前红修后绿 | 宿主 | 与 P2 / P4 同一会话 |
| P2 issue #594 前台服务权限 | 打包时始终保留前台服务 2 项权限, 打包页 2 个复选框锁定, 缺权限时开启前台服务不崩溃, 其余同类入口有审计表 | P2.1-P2.5 勾选, XQ-AT72 (API 31) 修前 FAIL 修后 PASS, API 34+ 一次验证 | 宿主 (含 `plugins/apk-builder-template`) | 同上 |
| P3 project.json 参考页 | 文档站新增一页, 覆盖 `project.json` 全部字段与别名 (约 36 个键) | P3.1-P3.4 勾选, 字段数与源码对账一致, 生成检查通过 | 文档站, 离线文档插件 | 1 (可与 P1 / P2 并行; P3.4 依赖 P1 + P2) |
| P4 收口 | 6.8.1 changelog 两条 (10 语言), 两条 issue 回复草稿, 回归与回填 | P4.1-P4.3 勾选, 本地提交 | 宿主 | 与 P1 / P2 同一会话 |

依赖: P1 -> P2 -> P4 在同一个宿主会话里顺序做 (都改 `ProjectConfig` 周边与 changelog, 分开会互相等待). P3.1-P3.3 只读宿主源码, 与宿主会话并行; P3.4 在 P1 / P2 落地后核对措辞.

---

## 1. 现状与证据 (基线 HEAD `739ac2f96e`, `VERSION_NAME=6.8.1`, `VERSION_BUILD=6640`, 2026-11-12 立项时阅读)

### 1.1 issue #596 (2026-11-11, open; 报告者 X-SCI-TECH)

- 现象: `project.json` 里用反向别名 (例如 `"launchConfig": { "hideLogs": true }`) 时, 每保存一次 `project.json` (打包, 项目配置页保存等), 该值翻转一次. 在打包应用里 `logsVisible` 被翻成 false 会走无头分支, 之后 `dialogs.*` 抛 `WindowLeaked`.
- 读取侧: `project/FuzzyDeserializer.kt` 的 `processField` 取 `@SerializedNameCompatible` 的别名与 `isReversed` (第 75 行附近), 命中反向别名时 `field.set(instance, if (isReversed) !value else value)` (第 110 行附近), 并调用 `instance.recordOriginalJsonKey(canonicalKey, jsonKey)` (第 99-101 行附近). 记录时不带 `isReversed`.
- 写回侧: `ProjectConfig.toJson(detectConflicts)` (第 773-818 行附近) 先按规范键序列化, 再经 `applyNestedOriginalKeys` 调 `LaunchConfig.applyOriginalJsonKeys`. 后者把规范键的值原样搬到原键名下 (`val value = json.remove(canonicalKey); json.add(originalKey, value)`), 没有取反. 于是 `hideLogs: true` -> 内存 `logsVisible = false` -> 写回 `hideLogs: false` -> 下次读取 `logsVisible = true`.
- 受影响的别名 (`LaunchConfig.kt`, `isReversed = true`, 共 5 个): `hideLogs` (规范键 `logsVisible`), `hideSplash` (`splashVisible`), `hideLauncher` (`launcherVisible`), `hideLogShortcut` (`logShortcutVisible`), `hideSettingsShortcut` (`settingsShortcutVisible`). 正向别名 (`showLogs`, `displayLogs` 等) 与规范键往返正常.
- 第二条读取路径: `ProjectConfig.java` 的正则兜底解析 (第 353-417 行附近) 对反向别名只处理 3 个: `hideLogs` (第 398 行附近, `setLogsVisible(!value)` 并 `recordOriginalJsonKey("logsVisible", "hideLogs")`), `hideLogShortcut`, `hideSettingsShortcut`; 没有 `hideSplash` / `hideLauncher` 的模式. 这条路径记录的原键名同样会在写回时被原样搬值.
- 写回 `project.json` 的调用点: `ui/project/BuildActivity.java` (`configToPersist.toJson(true)`, 第 1006 行附近), `ui/project/ProjectConfigActivity.kt` (第 193 行附近), `model/project/ProjectTemplate.java` (第 28 行附近), `apkbuilder/template/RemoteProjectConfigUpdater.kt` (`toJson(false)`, 第 33 行), 以及 `apkbuilder/template/RemoteApkBuildRequestPreparer.kt` 的 `cloneForRemoteRequest` (`toJson(false)` 再 `fromJson`, 第 429-434 行). 最后一处是内存克隆: 按上面的机制, 克隆出来的配置里反向别名对应的字段可能已被翻转一次再送进打包请求 (待 P1.3 用测试确认).
- 接口 `OriginalJsonKeyAware { fun recordOriginalJsonKey(canonicalKey: String, originalKey: String) }` 的实现者: `ProjectConfig`, `LaunchConfig`, `BuildInfo`; 设备测试 `app/src/androidTest/.../apkbuilder/template/RemoteProjectConfigCompatibilityTest.kt` 直接调用它.
- `LaunchConfig` 的构造函数经 `GlobalAppContext.get()` 取 `slug` 默认值, 纯 JVM 单测里要先解决这一依赖 (T2).

### 1.2 issue #594 (2026-11-10, open; 报告者 X-SCI-TECH)

- 环境: 打包应用 (inrt), 6.8.0 (6640), Android 12 (API 31).
- 现象: `project.json` 写了自定义 `permissions` (报告里是 4 项, 不含 `android.permission.FOREGROUND_SERVICE`), 打包后在打包应用的设置页开启 "前台服务", 进程崩溃: `AppForegroundService.onCreate()` 里 `startForeground` 抛 `SecurityException`.
- 清单语义: `ProjectConfig.java` 第 56 行附近 `DEFAULT_PERMISSIONS` 共 13 项 (`WAKE_LOCK`, `INTERNET`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_MEDIA_PROJECTION`, `FOREGROUND_SERVICE_SPECIAL_USE`, `RECEIVE_BOOT_COMPLETED`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `SYSTEM_ALERT_WINDOW`). `mPermissions` 默认值为这 13 项的副本 (第 197 行附近), `getPermissions()` 只在 null 时回退 (第 958 行附近). 所以用户写了 `permissions` 就是整体替换, 不是追加.
- 裁剪处 (模板插件侧): `plugins/apk-builder-template/.../impl/RemoteApkManifestEditor.java` 的 `isPermissionRequired(name)`: 嵌入式 Node 需要的前台服务权限为真, 否则 `mPermissions == null || mPermissions.contains(name)`; 不在清单里的 `uses-permission` 节点被丢弃. 已有先例 `addEmbeddedNodeForegroundServicePermissionsIfMissing()` 为嵌入式 Node 项目强制保留 / 补写 `FOREGROUND_SERVICE` 与 `FOREGROUND_SERVICE_SPECIAL_USE`. 同目录 `RemoteApkLightweightBuilder.kt` (第 116 / 271 行附近) 从请求 JSON 读 `permissions`.
- 宿主侧打包请求: `apkbuilder/template/RemoteApkBuildRequestPreparer.kt` 第 204 行 `val remoteConfig = cloneForRemoteRequest(projectConfig)`, 第 205-258 行已有按能力追加权限的写法 `remoteConfig.setPermissions((remoteConfig.permissions + X).distinct())` (Node / Bun 项目).
- 运行时: `external/foreground/AppForegroundService.kt` 的 `onCreate()` 调 `startForeground(...)` (API 34+ 类型为 `FOREGROUND_SERVICE_TYPE_SPECIAL_USE`), 没有 try / catch; manifest 声明 `foregroundServiceType="specialUse"`. `service/ForegroundService.kt` 的 `start()` 直接 `context.startForegroundService(...)`, 不检查权限. 打包应用的入口是 `inrt/theme/preference/ForegroundServiceSwitchPreference.kt`; 主应用入口是 `DrawerFragment.kt` 与 `MainActivity.kt`; 设置键 `GeneralKeys.FOREGROUND_SERVICE`.
- 打包页: `ui/project/BuildActivity.java` 的 `SUPPORTED_PERMISSIONS` (第 171 行附近, 权限到说明字符串的映射, 含 `FOREGROUND_SERVICE`), `initPermissionsChildren()` (第 1971 行附近) 生成复选框, `syncPermissionsCheckedStates` (第 1995 行附近), `state.permissions = collectCheckedItems(...)` (第 1707 行附近).
- 与其他 issue 的区别: #592 (启动超时, 非缺陷), #267 (foregroundServiceType 不匹配) 的触发条件不同, 不并案.
- 同类入口 (D2 只审计不改): `core/image/capture/ScreenCaptureRequester.java` (第 127 行附近), `engine/RuntimeWebMediaService.kt` (第 79 行附近), `engine/NodeAudioRecorder.kt` (第 223 行附近), `core/plugin/python/PythonLongRunningExecution.kt` (第 218 行附近), 以及 `runOnBoot` 依赖的 `RECEIVE_BOOT_COMPLETED`.

### 1.3 文档现状

- 文档站 `../AutoJs6-Documentation` (HEAD `7cd071e`, 工作区干净) 只有简体中文, `api/*.md` 是唯一内容源, 没有 `project.json` 的专门页面; 提到 `project.json` 的页面有 9 个 (`agentScriptEntryType`, `asyncAwait`, `autojs4Runtime`, `changelog`, `composeDesigner`, `imgui`, `modules`, `qa`, `runtimeApis`).
- 改文档前须读 `api/documentation.md` 与 `generator/README.md`, 并更新 `api/progress.md`; 生成用 `generator/auto-generate-for-autojs6.bat` (同时更新 `../AutoJs6-Plugin-Offline-Docs`).
- `project.json` 的键: 顶层约 19 个 (`name`, `packageName`, `versionName`, `versionCode`, `main`, `type`, `assets`, `excludeDirs`, `launchConfig`, `build`, `icon`, `abis`, `libs`, `node`, `bun`, `agent`, `permissions`, `signatureScheme`, `useFeatures`), `launchConfig` 8 个, `build` 3 个, `node` 5 个, `bun` 2 个, 加 `agent` 段 (`project/AgentManifest.kt`), 合计约 36 个键及各自的别名. 精确数字由 P3.1 对账.

### 1.4 并发与设备 (2026-11-12 12:20)

- 宿主工作区由多个会话共用. screen-capture 主题的 capture-p1 (占用 XQ-DQ72) 与 capture-p3 (占用小米平板 968e9f18) 正在运行, capture-p4 待启动 (会改 strings 与 `.changelog/lang_*.json`). 本主题不改截图相关文件, 语言文件只暂存自己的 hunk.
- 设备 (`../COMMON_AGENTS.md`): XQ-AT72 `QV710AF65F` (API 31, 与 #594 报告环境一致, 立项时空闲), G8441 `BH900ASK9E` (API 28), 22120RN86C `bek749scrwv4wo8h` (API 33), OPD2413 `63751f63` (API 35 ColorOS); 可临时建 AVD (自建自删). 占用登记在 `C:/Users/wu2du/AppData/Roaming/Claude/side-session-notes/local_8ab23cdc-d795-4973-9379-2554a76c2967/locks.md` (文件很大, 只读尾部并追加).

---

## 2. 固定决策 (2026-11-12 两轮选择题, 维护者确认)

| 编号 | 决策 | 备注 |
| --- | --- | --- |
| D1 | `permissions` 仍是替换语义: 打包时照用户清单裁剪模板权限, 但始终保留 `android.permission.FOREGROUND_SERVICE` 与 `android.permission.FOREGROUND_SERVICE_SPECIAL_USE`. 打包页这 2 个复选框锁定为选中并注明原因, 其余 11 项默认权限仍可去掉. 另加运行时防御: 前台服务启动失败不再让进程崩溃 | 推荐项. 没有选 "合并全部默认权限" (会让想精简权限的用户无法精简) |
| D2 | 修复范围只含 `AppForegroundService` 这条路径. 其余缺权限可能崩溃的入口 (1.2 末条) 出审计表: 入口, 所需权限, 缺失时的表现; 是否逐项处理登记为待决, 由维护者再定. 不碰 screen-capture 主题在改的截图相关文件 | 推荐项 |
| D3 | #596 按 issue 的方案 A 修: 记录别名是否反向, 写回原键名时把布尔值再取反. 保留 "写回时保留用户原键名" 的行为. 覆盖 5 个反向别名与两条读取路径 (Gson 与正则兜底), 附往返测试 | 推荐项. 没有选 "写回时统一改成规范键" (会改动用户文件的键名) |
| D4 | 文档站写完整的 `project.json` 参考页, 覆盖全部字段 (约 36 个键及别名), 单独一张卡片 | 非推荐项 (推荐项是只写 `permissions` 与反向别名两节). 工作量约 2 天 |
| D5 | 两条 issue 的回复由子会话起草 (中文: 根因确认, 将在 6.8.1 修复, 当前规避方式), 放共享笔记, 维护者审阅后自己发; issue 等 6.8.1 发布时再关闭 | 推荐项. 会话不在 GitHub 上发言 |

---

## 3. 派生技术决策 (可在推翻点之前推翻)

| 编号 | 决策 | 推翻点 |
| --- | --- | --- |
| T1 | #596 的实现形态: `OriginalJsonKeyAware` 增加携带 `isReversed` 的记录方法 (保留原两参数方法并委托, 使 `ProjectConfig`, `BuildInfo` 与现有测试不必改调用); `LaunchConfig` 另存反向键集合; `applyOriginalJsonKeys` 把值搬到原键名时, 该键是反向别名且值为 JSON 布尔则写入取反后的值, 其他类型原样搬 (不猜测). `ProjectConfig` 正则兜底里的 3 处反向别名同样按反向记录 | P1.2 实现时 |
| T2 | 测试层级: 优先 JVM 单测 (`app/src/test/java/org/autojs/autojs/project/`); `LaunchConfig` 对 `GlobalAppContext` 的依赖在 JVM 下无法满足时, 改为 androidTest (与 `RemoteProjectConfigCompatibilityTest` 同目录) 并在设备上跑, 在条目里写明原因. 不为了测试改生产代码的可见性以外的行为 | P1.1 实现时 |
| T3 | #594 补权限的位置: 宿主侧 `RemoteApkBuildRequestPreparer` 在 `cloneForRemoteRequest` 之后无条件把 2 项前台服务权限并入 `remoteConfig.permissions` (写法同第 205-258 行), 这样不依赖模板插件的版本. 子会话须核对全部打包入口 (打包页, 项目配置, 其他调用 preparer 的路径, 以及仍存在的非远程打包路径) 都经过该处; 有入口绕过, 或者只能改 `RemoteApkManifestEditor` 才能覆盖时, 两处都改并在附录 A 记理由. 磁盘上的 `project.json` 不因补权限被改写 (打包页保存时因复选框锁定自然包含这 2 项) | P2.2 实现时 |
| T4 | 运行时防御分两道. (1) `ForegroundService.start()` 启动前检查清单是否声明所需权限 (`FOREGROUND_SERVICE`; API 34+ 另查 `FOREGROUND_SERVICE_SPECIAL_USE`), 缺失时不调用 `startForegroundService`, 开关保持 / 关回关闭并给出一次提示 (新字符串 11 语言). (2) `AppForegroundService.onCreate` 的 `startForeground` 包 try / catch (`SecurityException` 与系统的前台服务启动类异常), 失败时记录日志并结束服务. 只做 (2) 不够: `startForegroundService()` 之后服务没有调用 `startForeground` 就结束, 系统仍会让进程崩溃, 所以 (1) 是主防线; (2) 的可达性与残余风险由子会话在设备上确认后写进条目 | P2.4 实现时 |
| T5 | 复现与验证脚本放 `tools/issue594/` (`py -3.12 -I`, 参照 `tools/issue590/reporter_scenarios.py`): 输出每项 PASS / FAIL 与关键数值 (清单里的权限数, 服务是否在前台, 是否有 FATAL), 不打印完整 logcat. 构造裁剪清单的打包应用优先复用现有打包设备测试的途径 (例如 `RemoteApkBuildEquivalenceMatrixDeviceTest`, `SharedStorageBuildConfigDeviceTest` 的做法). 开启 "前台服务" 优先用不需要点按的途径 (预置偏好, 脚本 API 或组件启动); 只能点开关时请维护者在手机上操作, 脚本负责等待与判定 | P2.1 实现时 |
| T6 | 设备: XQ-AT72 (API 31) 为主; API 34+ (`specialUse` 类型与 `FOREGROUND_SERVICE_SPECIAL_USE`) 用临时 AVD API 35 验证一次 (自建自删), 真机空闲时可改用 OPD2413 | P2.1 开始前 |
| T7 | 修复随哪个产物到达用户要写明: 宿主 APK, 打包模板插件 (`plugins/apk-builder-template` 内含打包应用的运行时) 或两者; 并写清 "新宿主 + 旧模板插件" 与 "旧宿主 + 新模板插件" 两种组合下的表现, 供 changelog 与 issue 回复引用 | P2.2 完成时 |
| T8 | 文档页暂名 `api/projectConfig.md`, 最终名称, 侧栏位置与标题由子会话按 `api/documentation.md` 的惯例确定; 只写简体中文 (文档站现有语言集合). 字段信息以宿主源码为准, 不从旧版文档或第三方资料抄; 起始版本只在 git 历史或 changelog 能确认时才写 | P3.2 开始前 |
| T9 | 两个修复都记在 6.8.1 (`.changelog/lang_*.json` 的 `v6.8.1` `fix`). 已被旧版本翻转过的 `project.json` 不做自动修复 (无法判断哪一次的值是用户本意), 在 changelog / issue 回复 / 文档里说明规避方式: 改用规范键 (`logsVisible` 等), 或核对一次当前值 | P4.1 开始前 |

---

## 4. 红线

- R1 宿主仓库只本地提交, 不推送, 不切分支; 共享工作区只提交自己的文件. strings 与 `.changelog/lang_*.json` 可能有其他会话未提交的改动, 只暂存自己的 hunk (`git hash-object -w` + `git update-index --cacheinfo`, 或 `git apply --cached`), 不代别人提交也不回退别人的改动.
- R2 不改截图相关文件 (`core/image/capture/` 等, 以 `docs/screen-capture/ROADMAP.md` 的文件地图为准); D2 的同类入口只读审计.
- R3 真机: 用前在锁表登记, 用完写释放行; 装机前备份原包 (md5), 测后装回; 测试改过的设置测后还原; 手机上的对话框 (授权, 安装确认等) 由维护者点按, 不用 `input tap` 或解析 `uiautomator dump` 代点.
- R4 不改变 "写回时保留用户原键名" 的行为与 `detectConflicts` 的语义; 不自动改写已被翻转的旧 `project.json` (T9).
- R5 `permissions` 的替换语义不变: 除前台服务 2 项外, 其余权限照用户清单裁剪; 不把 13 项默认权限整体并回.
- R6 宿主构建前与其他会话协调 (Gradle 守护进程与设备占用); 不用 `gradlew --stop`; 自己启动的守护进程在会话结束时按 PID 结束.
- R7 文档站与离线文档插件只本地提交, 不推送 (内容描述 6.8.1 的行为, 推送时机由维护者随 6.8.1 发布决定).
- R8 多语言文案一次写全, 完成后运行仓库的检查 (`.python/check_translations.py`, `.python/generate_markdown.py --check`, `ApplicationTextPunctuationTest`) 并把结果写进汇报; 失败只因此前积压时注明是积压.
- R9 会话不在 GitHub 上发言, 不关闭 issue (D5). 已跟踪文件里只写 issue 编号与 GitHub 公开的报告者用户名, 不写其他个人信息.

---

## 5. 阶段任务

### P1 issue #596 反向别名往返 (D3; 宿主; 无需真机, T2 改用 androidTest 时需任一设备)

- [ ] P1.1 先红的往返测试 (T2). 用例矩阵: (a) Gson 路径: 5 个反向别名 x 取值 true / false, 共 10 例; (b) 正则兜底路径: 现有的 3 个反向别名 x true / false, 共 6 例; 每例断言 "读取 -> `toJson(true)` -> 读取" 后: 键名仍是原别名, JSON 里的值等于原值, 内存字段等于第一次读取的值, 且连续保存 3 次结果稳定. (c) 对照: 正向别名 (`showLogs`, `displayLogs` 等) 与规范键各取 true / false, 往返不变. (d) `detectConflicts` 为 true / false 时的既有行为各 1 例 (原键与规范键同时存在). 验收: 在基线代码上 (a) (b) 中会翻转的用例失败, (c) (d) 通过; 失败与通过的用例数写进本条.
- [ ] P1.2 修复 (T1). 验收: P1.1 全部通过; (c) (d) 的输出与修复前逐字节相同; `ProjectConfig`, `BuildInfo`, `RemoteProjectConfigCompatibilityTest` 仍可编译且该测试通过 (设备测试, 与 P2 的设备时段合并跑也可以); 本地提交.
- [ ] P1.3 写回调用点核对. 逐一确认 1.1 列出的 5 处 `toJson` 调用点都经过修复后的路径, 并为 `cloneForRemoteRequest` 加 1 例测试: 含反向别名的配置克隆前后 5 个可见性字段相等 (在基线上先确认它是否翻转, 结果写进本条, 因为这决定 issue 回复里 "首次打包是否已受影响" 的说法). 正则兜底缺少的别名模式 (`hideSplash`, `hideLauncher` 等) 属于读取侧的既有差异: 核实触发条件后按待决登记规则写进附录 C, 不在未登记的情况下扩大读取侧行为. 验收: 调用点清单与测试结果写进本条.

### P2 issue #594 前台服务权限 (D1 / D2; 宿主与 `plugins/apk-builder-template`; 设备 XQ-AT72, API 34+ 用临时 AVD)

- [ ] P2.1 复现 (T5 / T6). 用 `permissions` 只含报告里 4 项的最小项目打包, 在 XQ-AT72 上安装并开启 "前台服务". 验收: 脚本 `tools/issue594/` 在基线上报 FAIL, 并给出: 打包出的清单不含 `FOREGROUND_SERVICE`, 开启后进程崩溃, 崩溃栈顶在 `AppForegroundService.onCreate`; 结果写进附录 B.2 的 "修前" 列.
- [ ] P2.2 打包时始终保留 2 项前台服务权限 (T3 / T7). 验收: 同一项目重新打包后清单含这 2 项, 其余权限仍照用户清单裁剪 (清单权限集合 = 用户清单 + 2 项, 嵌入式 Node / Bun 项目按原有规则另加); 加 1 例不依赖真机 UI 的测试断言这一集合; 默认清单 (未写 `permissions`) 的打包结果与修复前相同; 全部打包入口的核对结论与 T7 的产物说明写进本条.
- [ ] P2.3 打包页锁定 2 个复选框. 这 2 项恒为选中且不可取消, 旁边注明原因 (新字符串, 11 个 values 目录); 载入一个清单里不含它们的 `project.json` 时仍显示选中, 保存后清单包含它们. 验收: 1 例界面测试 (或等价的可复现检查) 覆盖 "不可取消" 与 "载入裁剪清单后仍选中"; `ApplicationTextPunctuationTest` 与 `.python/check_translations.py` 的结果写进本条.
- [ ] P2.4 运行时防御 (T4). 验收: 可注入检查器的单测覆盖 "缺权限时不调用 `startForegroundService`, 开关为关, 提示一次"; 设备上用缺权限但含新运行时的包 (能构造时) 开启 "前台服务" 不崩溃, 不能构造时写明原因并以单测与代码审读为准; 权限齐全时行为与修复前相同 (XQ-AT72 上服务进入前台, 关闭开关后退出); API 35 AVD 上权限齐全的包开启成功 (`specialUse`).
- [ ] P2.5 修后验证与审计表 (D2). `tools/issue594/` 在修复后的构建上报 PASS (XQ-AT72; 清单含 2 项, 服务在前台, 进程存活, 无 FATAL), 写进附录 B.2 "修后" 列. 审计表写进附录 B.3: 1.2 末条的入口, 加上子会话读码时发现的同类入口 (其余 11 项默认权限各自被去掉时的表现), 每行给出: 入口 (文件与行), 所需权限, 缺失时的表现 (崩溃 / 可捕获异常 / 静默失效; 注明代码审读还是实测), 建议. 是否逐项处理登记为附录 C 的一条待决 (写明选项与工作量), 不先行改代码.

### P3 project.json 参考页 (D4; 文档站 `../AutoJs6-Documentation` 与 `../AutoJs6-Plugin-Offline-Docs`; 无需真机)

- [x] P3.1 字段清单 (T8). 从宿主源码 (`project/ProjectConfig.java`, `LaunchConfig.kt`, `BuildInfo.java`, `AgentManifest.kt`, `FuzzyDeserializer.kt`, `annotation/SerializedNameCompatible.kt`, 以及 `node` / `bun` 段的配置类) 提取每个键: 规范键, 类型, 默认值, 取值范围, 别名 (来源 AutoJs4 / AutoX, 是否反向), 写回行为, 能确认的起始版本. 验收: 清单的键数与源码字段数对账一致 (对账方法与数字写进附录 B.4), 清单草稿放共享笔记.
  - 完成 (2026-11-12, issues-docs): 清单草稿为共享笔记目录的 `project-json-fields.md` (基于 HEAD 39c6436d04 附近的源码, 不含 issues-host 未提交的 P1 / P2 改动). 6 段共 46 个键, 56 个别名 (其中反向 5 个), 与源码字段数一致, 见附录 B.4. 立项时估计的 "约 36 个键" 漏算了 `agent` 段的 9 个键与 `build` 段, 以 B.4 为准. 起始版本按宿主 git 历史与 changelog 核实, 不能确认的不写. 发现打包应用不读取 `useFeatures`, 登记为 Q6.
- [x] P3.2 写页面. 内容: `project.json` 的位置与作用 (项目与打包), 一份完整示例, 顶层字段, `launchConfig`, `build`, `node`, `bun`, `agent`, `permissions` (默认 13 项, 自定义清单是替换语义, 6.8.1 起始终保留前台服务 2 项及其原因), 别名与兼容 (反向别名的含义, 写回时保留原键名, 6.8.1 之前反向别名会被翻转及规避方式), 常见问题. 验收: 遵循 `api/documentation.md` 的写作规范, ASCII 标点, P3.1 清单里的每个键在页面里都有条目 (对账数字写进本条).
  - 完成 (2026-11-12, issues-docs): 页面为文档站 `api/projectConfig.md`, 标题 "项目配置 (project.json)", 杂项页 (`<!-- type=misc -->`, 不是脚本 API). 结构: 文件位置与作用, 完整示例, 键名与读取规则, 保存时的行为, 顶层字段, `launchConfig`, `build`, `node`, `bun`, `agent`, 权限清单, 别名与兼容, 常见问题 (9 问).
  - 对账: 页面条目共 46 个 (19 + 8 + 3 + 5 + 2 + 9), 与清单键数一致; 56 个别名全部出现在页面中. `normalize-markdown.py --check` 通过.
  - 依赖宿主的措辞先按 D1 / D3 / T9 写出, 由 P3.4 对照宿主提交核对: 打包页锁定前台服务 2 项的复选框, 反向别名写回时取反. 涉及的版本都写为 6.8.1.
  - 按 Q6 的推荐项 A 先行: 页面写明打包应用目前不读取 `useFeatures`.
- [x] P3.3 接入与生成. 侧栏 / 索引, `api/progress.md`, 在提到 `project.json` 的现有页面里合适处加链接 (1.3 的 9 个页面逐个判断, 不强加), 文档站自身的更新记录按该仓库惯例登记 (有多语言文件时全部语言写全), 运行 `generator/auto-generate-for-autojs6.bat` 并同步离线文档插件. 验收: 生成器与仓库检查通过, 两个仓库各自本地提交 (R7).
  - 完成 (2026-11-12, issues-docs): `api/sidebar.md` 与 `api/toc.md` 在 "运行时 API" 之后加 "Project Config - 项目配置"; `api/progress.md` 顶部加一条 (注明 6.8.1 尚未发布).
  - 链接: 1.3 的 9 个页面中 7 个加了链接 (`agentScriptEntryType`, `asyncAwait`, `composeDesigner`, `imgui`, `modules`, `qa`, `runtimeApis`), 另加 `continuation`. `autojs4Runtime` 讲的是 AutoJs4 Runtime 插件自己的 `features`, `changelog` 是更新记录, 这两页不加. `qa` 的两处 `hideLogs` 示例改为 `"logsVisible": false`, 并注明旧写法在 6.8.1 之前每保存一次就翻转; `continuation` 的示例补成完整的 project.json.
  - 更新记录: 10 种 `.changelog/lang_*.json` 与 `api/changelog.md` 在 v6.8.0 "新增" 的视频 / 音频条目之后各加一条, `.python/generate_markdown.py` 重新生成 21 个产物.
  - 生成: `auto-generate-for-autojs6.bat` 生成 197 个模块与离线搜索索引 (9516 条), 离线文档插件新增 1 个文件, 修改 197 个; 文档站 versionCode 196 -> 197, 插件 VERSION_BUILD 272 -> 273.
  - 检查全部通过: `generate_markdown.py --check` (languages=10, artifacts=21), `normalize-markdown.py --check` (files=197, changed=0), `auto-generate.py --check` (current), 离线插件 `normalize_offline_docs.py --check` (files=197, changed=0), `git diff --check`. 另核对了离线 HTML 中所有指向 projectConfig 的锚点都有对应 id.
  - 本地提交 (未推送): 文档站 `14c0294` (内容) 与 `a2bd4e8` (重新生成, 同时包含 screen-capture 的 `d6269f5` 页面), 离线文档插件 `971ae29`. screen-capture 会话的 `d6269f5` 已顺带提交了本条 changelog 的生成行 (`CHANGELOG-*.md`, `README*.md`, `api/changelog.md`), 语言 JSON 源在 `14c0294` 提交, 自 `14c0294` 起两者一致.
- [ ] P3.4 与宿主实现核对 (依赖 P1 + P2). 对照宿主最终提交核对 `permissions` 与别名两节的措辞 (锁定的 2 项, 运行时提示的文字, 修复所在版本与产物). 验收: 写明对照的宿主提交 hash; 有出入时改文档并重新生成. 宿主会话尚未完成时本条留空, 由调度会话在其完成后安排 (给本会话发消息或并入一张小卡片).
  - 2026-11-12 issues-docs 完成 P3.1-P3.3 时, 看板上还没有 issues-host 的结果行, 本条留空. 待核对的措辞: `api/projectConfig.md` 的 "始终保留的前台服务权限", "打包页的权限列表" (复选框总是选中且不能取消, 旁边注明原因; 载入时缺少这 2 项也显示为选中, 保存后写入清单), "反向别名" (6.8.1 起写回时同样取反) 三节, 以及 `qa` 的 hideLogs 注释与 changelog 条目里的 "6.8.1 起".

### P4 收口 (D5 / T9; 宿主; 依赖 P1 + P2)

- [ ] P4.1 changelog. `.changelog/lang_*.json` 10 种语言的 `v6.8.1` `fix` 各加 2 条, 用用户看得懂的话写 (现象, 不写类名), 末尾带 issue 引用 (格式同已有条目, 例如 `_[issue #594](http://issues.autojs6.com/594)_` 的现行写法以文件里已有条目为准); 运行 `.python/generate_markdown.py`. 验收: 10 个 JSON 解析通过, `generate_markdown.py --check` 与 `check_translations.py` 的结果写进本条, 生成文件只暂存本主题的行.
- [ ] P4.2 issue 回复草稿 (D5). 共享笔记目录下 `issue-594-reply.md` 与 `issue-596-reply.md` (中文): 根因确认, 修复版本与产物 (T7), 当前版本的规避方式 (#594: 在 `permissions` 里补上 2 项前台服务权限; #596: 改用规范键, 并核对一次已被翻转的值), 不承诺发布日期. 验收: 两个文件存在, 路径写进最终汇报; 会话不在 GitHub 上发言.
- [ ] P4.3 回归与收尾. 与打包配置相关的既有测试 (`RemoteProjectConfigCompatibilityTest`, `SharedStorageBuildConfigDeviceTest`, `ApkBuilderCompatibilityFacadeTest`, `AgentProjectCompatibilityTest`) 通过; 本文勾选与附录回填; 本地提交; 看板 `../.claude/boards/issues.md` 子会话结果区追加结论; 设备装回原包并释放锁; 按 `../.claude/rules/session-cleanup.md` 清理并在汇报里写 "清理" 一段.

---

## 附录 A 决策记录

| 编号 | 时间 | 事项 | 结果 |
| --- | --- | --- | --- |
| D1 | 2026-11-12 第 1 轮 (Q1) | #594 `permissions` 的语义 | 裁剪但始终保留前台服务 2 项 + 打包页锁定 + 运行时防御 (推荐项) |
| D2 | 2026-11-12 第 1 轮 (Q2) | #594 修复范围 | 只修 `AppForegroundService` 路径, 其余入口出审计表并登记待决 (推荐项) |
| D3 | 2026-11-12 第 1 轮 (Q3) | #596 修法 | 写回原键名时再取反, 保留原键名 (推荐项) |
| D4 | 2026-11-12 第 1 轮 (Q4) | 文档范围 | 完整的 `project.json` 参考页 (非推荐项) |
| D5 | 2026-11-12 第 2 轮 (Q5) | issue 回复 | 子会话起草, 维护者审阅后自己发, 6.8.1 发布时再关闭 (推荐项) |

## 附录 B 证据与数字 (各阶段回填)

### B.1 #596 往返矩阵 (P1.1 / P1.2)

| 路径 | 用例数 | 基线 (失败 / 通过) | 修复后 (失败 / 通过) |
| --- | --- | --- | --- |
| (a) Gson, 反向别名 | 10 | | |
| (b) 正则兜底, 反向别名 | 6 | | |
| (c) 正向别名与规范键 | | | |
| (d) `detectConflicts` | 2 | | |
| `cloneForRemoteRequest` (P1.3) | 1 | | |

### B.2 #594 设备结果 (P2.1 / P2.4 / P2.5)

| 设备 / API | 构建 | 清单含前台服务 2 项 | 开启 "前台服务" 后 | 脚本结论 |
| --- | --- | --- | --- | --- |
| XQ-AT72 / 31 | 修前 | | | |
| XQ-AT72 / 31 | 修后 | | | |
| AVD / 35 | 修后 | | | |

### B.3 缺权限入口审计表 (P2.5, D2)

| 入口 (文件与行) | 所需权限 | 缺失时的表现 | 依据 (审读 / 实测) | 建议 |
| --- | --- | --- | --- | --- |
| | | | | |

### B.4 project.json 字段对账 (P3.1 / P3.2)

| 段 | 源码字段数 | 清单键数 | 页面条目数 | 别名数 |
| --- | --- | --- | --- | --- |
| 顶层 | 19 | 19 | 19 | 32 |
| `launchConfig` | 8 | 8 | 8 | 21 (反向 5) |
| `build` | 3 | 3 | 3 | 3 |
| `node` | 5 | 5 | 5 | 0 |
| `bun` | 2 | 2 | 2 | 0 |
| `agent` | 9 | 9 | 9 | 0 |
| 合计 | 46 | 46 | 46 | 56 |

对账方法 (P3.1, issues-docs, 2026-11-12):

- 源码字段数: 逐类数非 transient 且带 `@SerializedName` 的字段. 各类为 `ProjectConfig` (19 个; 注释掉的 `scriptConfigs` 不计), `LaunchConfig` (8 个; 注释掉的 `permissions` 不计), `BuildInfo` (3 个), `ProjectConfig.NodeConfig` (5 个), `ProjectConfig.BunConfig` (2 个) 与 `AgentManifest` (9 个; 与 `AgentManifestParser` 允许的键集合一致).
- 别名数: 各字段 `@SerializedNameCompatible` 的 `With` 条目数 (注释掉的不计). `node`, `bun` 与 `agent` 段用普通 Gson 或严格解析, 没有别名.
- 页面条目数: `api/projectConfig.md` 各节的三级标题数 (P3.2). 另用脚本确认 56 个别名都以代码形式出现在页面中.
- `node` 段还有由 Node.js 运行时读取, 但不属于 `NodeConfig` 的键 (featureFlags, bridgeLimits 等). 这些键不计入本表, 页面只用一句话说明.

## 附录 C 待决事项

格式: `| 编号 | 问题与选项 (标出推荐项与是否已先行) | 影响条目 | 改选的返工量 | 状态 |`. 立项时的 Q1-Q5 已全部拍板 (附录 A); 子会话从 Q6 起登记新事项: 不阻塞的按推荐项先行并标明, 阻塞的停下来用选择题问维护者; 不自行采用默认值.

| 编号 | 问题与选项 | 影响条目 | 改选的返工量 | 状态 |
| --- | --- | --- | --- | --- |
| Q6 | 打包应用不读取 `useFeatures`: `inrt/launch/AssetsProjectLauncher.createMainScriptLaunch` 没有传 projectFeatures, 所以打包应用的脚本不能用 continuation, 而在 AutoJs6 内运行项目时可以 (issues-docs P3.1 发现). 选项: A 文档写明这是当前的限制, 另提宿主后续修复 (推荐, 已先行); B 文档写成设计如此; C 文档不提 | P3.2 (`api/projectConfig.md` 的 useFeatures 条目与常见问题) | 改选只需改页面里的一两句并重新生成; 选 A 后若要修复宿主, 另立条目 | 已按推荐先行待确认 (issues-docs) |

## 附录 D 文件地图

| 路径 | 作用 | 条目 |
| --- | --- | --- |
| `docs/issues/ROADMAP.md` | 本文 | 立项 |
| `app/src/main/java/org/autojs/autojs/project/FuzzyDeserializer.kt` | 读取别名, `OriginalJsonKeyAware` 接口 | P1.2 |
| `app/src/main/java/org/autojs/autojs/project/LaunchConfig.kt` | 反向别名定义, `applyOriginalJsonKeys` | P1.2 |
| `app/src/main/java/org/autojs/autojs/project/ProjectConfig.java` | 正则兜底解析, `toJson`, `DEFAULT_PERMISSIONS` | P1.2 / P2.2 |
| `app/src/main/java/org/autojs/autojs/project/BuildInfo.java` | `OriginalJsonKeyAware` 的实现者 (保持可编译) | P1.2 |
| `app/src/test/java/org/autojs/autojs/project/` | 往返测试 (T2) | P1.1 |
| `app/src/androidTest/java/org/autojs/autojs/apkbuilder/template/RemoteProjectConfigCompatibilityTest.kt` | 既有兼容测试 | P1.2 / P4.3 |
| `app/src/main/java/org/autojs/autojs/apkbuilder/template/RemoteApkBuildRequestPreparer.kt` | 打包请求里补 2 项权限, `cloneForRemoteRequest` | P1.3 / P2.2 |
| `plugins/apk-builder-template/src/main/java/org/autojs/plugin/apkbuilder/template/impl/RemoteApkManifestEditor.java` | 清单权限裁剪 (T3 的第二处) | P2.2 |
| `app/src/main/java/org/autojs/autojs/ui/project/BuildActivity.java` | 打包页权限复选框 | P2.3 |
| `app/src/main/res/values*/strings.xml` (11 个目录) | 锁定原因与缺权限提示 | P2.3 / P2.4 |
| `app/src/main/java/org/autojs/autojs/service/ForegroundService.kt` | 启动前检查 | P2.4 |
| `app/src/main/java/org/autojs/autojs/external/foreground/AppForegroundService.kt` | `startForeground` 的 try / catch | P2.4 |
| `app/src/main/java/org/autojs/autojs/inrt/theme/preference/ForegroundServiceSwitchPreference.kt` | 打包应用的开关 | P2.4 |
| `tools/issue594/` | 复现与验证脚本 | P2.1 / P2.5 |
| `.changelog/lang_*.json` (10 个) 与生成文件 | 6.8.1 `fix` 两条 | P4.1 |
| `../AutoJs6-Documentation/api/projectConfig.md` | 参考页 "项目配置 (project.json)" | P3.2 |
| `../AutoJs6-Documentation/api/progress.md`, 侧栏与生成产物 | 接入与生成 | P3.3 |
| `../AutoJs6-Plugin-Offline-Docs/` | 离线文档同步 | P3.3 |
