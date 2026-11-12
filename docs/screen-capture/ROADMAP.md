# 屏幕捕获会话共享路线图 (screen-capture)

更新日期: 2026-11-12 (P2 / P3 完成并回填, 附录 B Q8 - Q10 已决, 按 Q10 新增 P5.0 转屏卡顿修复); 2026-11-07 (立项: 评估文档 EVALUATION.md 的决策 D1-D4 迁入第 2 节, 派生决策 T1-T15, 阶段 P0-P5 共 27 条; P0.1 评估 9e0d869ba6)

本文是 AutoJs6 宿主屏幕捕获链路 (MediaProjection 授权, ScreenCapturer, 各引擎与桥接的截屏入口) 改为 "进程级共享会话" 的可执行状态表: 第一个申请者弹系统授权框并建立会话, 之后同一进程内兼容的申请者直接加入, 不再弹框; 租约计数, 最后一个参与者退出即释放. 依据是 2026-11-07 的评估 (同目录 EVALUATION.md, 9e0d869ba6) 与维护者同日拍板的 4 项决策 (第 2 节). 本文记录现状证据 (第 1 节), 派生技术决策 (第 3 节), 红线 (第 4 节), 阶段任务 (第 5 节) 与附录 (消费者接入点对照, 待决事项, 证据等级, 设备矩阵, 文件地图, 文案清单).

使用方式:

1. 每次会话开始时, 从第 5 节选取未完成条目, 按阶段顺序推进; 条目完成后勾选 `[x]` 并追加证据 (提交 hash / 测试类名 / 设备型号与 API). 证据等级见附录 C.
2. 第 2 节固定决策不再重新讨论; 第 3 节派生决策可在标注的推翻点之前推翻, 之后视同固定; 附录 B 待决事项在进入对应阶段前由维护者拍板 (调度会话用选择题提问), 不阻塞的按推荐项先行并登记, 结果回填到第 2 节或第 3 节.
3. 字符串 11 个 values 目录一次写全; 涉及 feature / fix / improvement 的提交同时写全 `.changelog/lang_*.json` 10 种语言并重新生成 Markdown (`.claude/rules/all-languages.md`); 文档站与 d.ts 按 AGENTS.md "关联项目" 的流程同步; 全部语言只用 ASCII 标点.
4. 宿主仓库只本地提交, 不推送 (推送策略见记忆); 共享工作区里只提交本条目的文件, 语言文件有他人未提交改动时只暂存自己的 hunk; 不 amend.
5. 调度看板: `D:/idea-projects/.claude/boards/screen-capture.md`. 子会话完成时把结论追加到看板 "子会话结果" 区.
6. 真机上的系统授权框由维护者点按 (`.claude/rules/device-testing.md`): 子会话停下来说明要点什么, 不用 `input tap` 或解析 `uiautomator dump` 代点; 临时 AVD 用检查脚本的 `--grant` (appops PROJECT_MEDIA) 跳过授权框.

---

## 1. 现状与证据 (基线 `master@bbacbe17c7`, `VERSION_NAME=6.8.1`, `VERSION_BUILD=6640`)

详细分析见同目录 EVALUATION.md 第 2 - 5 节; 本节只留实施要用的事实.

### 1.1 链路 (一个消费者一次授权一个投影)

| 环节 | 位置 | 现状 |
| --- | --- | --- |
| 授权 | `core/image/capture/ScreenCaptureRequester.java` | 每次 `request()` 经 StartForResultActivity 弹系统授权框, 授权后先起 mediaProjection 前台服务 (`ScreenCapturerForegroundService.kt`) 再回调; 前台服务按 `sServiceUsers` 计数, 全部使用者释放后停止 (已是进程级共享). Android 14+ 默认整屏, 设置 "屏幕捕获范围" (`RunningKeys.SCREEN_CAPTURE_SCOPE`) 可改为用户选择 (issue #591) |
| 采集器 | `core/image/capture/ScreenCapturer.java` | 一个 MediaProjection + 一个 VirtualDisplay + 一个 ImageReader (同步 3 缓冲 / 异步 1 缓冲) + `ScreenCapturer-ImageReader` HandlerThread; MediaProjection 回调跑在传入的 handler (同步模式下是脚本的 servant Looper); 方向变化与无帧自愈复用同一个 VirtualDisplay (`resize` + `setSurface`, 250 ms 早期自愈, `CAPTURE_TOTAL_TIMEOUT_MS = 1200`); 录屏时 `setRecordingSurface` 把 display 的 Surface 切给编码器, 期间 `capture()` 读 `RecordingFrames` 的录制画面, `restoreCaptureSurface` 切回 |
| Rhino 脚本 | `runtime/api/Images.java` (`requestScreenCapture` 约 310 - 407 行, `captureScreen` 约 429 - 516 行, 退出 `ownExitSteps` 约 165 行), `runtime/api/modules/images/Images.kt` (参数解析 `requestScreenCaptureInternal` 约 1751 行起: orientation 默认 auto, 可选 none / portrait / landscape 或布尔, 显式 width / height, isAsync) | 每个 ScriptRuntime 一个 Images, 一个 ScreenCapturer; 同脚本内 require / threads 的重复申请经 waiters / epoch 合并 (6.8.0 修 issue #551 的同脚本部分); `mPreCaptureImage` 零拷贝复用 ImageReader 的 Image; 退出按 `RuntimeResourceScope` 阶段 `SCREEN_CAPTURER` 与 `SCREEN_CAPTURE_SERVICE` 释放; 系统释放截图器后下一次 `captureScreen` 重新申请 (6.8.0) |
| 子脚本 | `runtime/api/Engines.kt` | `execScript` 建新 ScriptRuntime, 与父脚本不共享任何截屏状态 |
| Node / Bun 执行 | `engine/NodeScreenCaptureSession.kt`, `engine/NodeBridgeProviderRegistry.kt` (provider `media_projection`) | 每个 NodeBridgeProtocol (即每次执行) 一个会话, 自己 request 授权, 自己建 ScreenCapturer; provider 自述 "consent for each execution session" |
| Web getDisplayMedia | `engine/RuntimeWebDisplayCapture.kt` | 每个页面请求一个 NodeScreenCaptureSession |
| MCP Server / 3-Stove Agent | `engine/NodeBridgeScreenCapture.kt`, `core/accessibility/A11yScreenshotter.kt` | API 30+ 且无障碍可用时走无障碍截图 (无需授权, 系统限频); 否则回退到该执行的 NodeScreenCaptureSession 投影 |
| 录屏 | `core/record/ScreenRecorder.kt`, `core/record/RecordingFrames.kt`, `runtime/api/modules/mediastudio/MediaRecordings.kt`, `engine/RuntimeMediaStudioBridge.kt` (3-Slate Studio) | 复用脚本 Images 的采集器切 Surface; 没有会话时报 "call images.requestScreenCapture first" |
| Python Runtime | `core/plugin/python/PythonHostImages.kt` | 只走无障碍截图, 不建投影, 本路线图不涉及 |

### 1.2 Android 约束

| 约束 | 来源 | 对设计的含义 |
| --- | --- | --- |
| 系统同时只有一个活动投影, 新投影启动即停掉旧的 | AOSP `MediaProjectionManagerService.startProjectionLocked` 调用 `mProjectionGrant.stop(STOP_NEW_PROJECTION)` | 多消费者必须共用一个 MediaProjection; 两个并发消费者各自申请时后来者停掉先到者, 先到者下次截图又重新申请 (反复弹框) |
| 每份授权结果只能 `getMediaProjection` 一次, 一个投影只能 `createVirtualDisplay` 一次 | Android 14 行为变更 (ee4e390b5 / 3a3559cce 已按此修, 见 `tools/screen-capture/device_capture_check.py --second-display`) | 共享的是 MediaProjection + VirtualDisplay 这一组, 不是授权 Intent; 尺寸变化只能 `resize` + `setSurface` |
| 每次捕获会话都要用户同意, 没有 "记住选择" | 同上 | 复用窗口只在投影存活期间; 投影一停, 下一个消费者必然再弹框 (D3 不保活) |
| 投影前要先起 mediaProjection 类型前台服务 | Android 14 前台服务类型要求 | 已满足, 不改时序 |
| 一个 VirtualDisplay 只有一个 Surface | 平台 API | 同一时刻只能喂 ImageReader 或编码器之一; 录屏与截图并存只能靠切 Surface + 录制画面回读 (D4) |

### 1.3 痛点与修前基线 (P1 回填数字)

- issue #551 (2026-06, 开放): 多线程 / 跨文件 OCR 反复弹授权框. 同脚本内的部分 6.8.0 已修; 跨脚本 (主脚本 + `execScript` 子脚本, 两个独立脚本), 跨引擎 (脚本 + Node / Bun 执行, 脚本 + MCP 回退路径) 的部分没有改变.
- 修前基线 (P1 回填): 场景 A 两脚本交替截图 / B 脚本 + 子脚本 / C 脚本 + Node 执行 的授权框次数, onStop 次数, 截图失败数; 场景 D 单参与者 `captureScreen` 100 次的 p50 / p95 与调度组 (PCY). 预期 A / B / C 每个消费者各弹 1 次且后来者停掉先到者 (onStop >= 1), 先到者下次截图再弹.
- 修前基线, 临时 AVD API 35 (`--grant`, 每个参与者被抢占后最多重新申请 1 次, 用完跳过剩余截图; 2026-11-12 capture-p1): A 授权 4 / onStop 3 / 失败 0 - 1 / 跳过 31 - 32 (脚本 1 只截到 8 - 9 / 40 张); B 授权 4 / onStop 3 / 失败 0 - 1 / 跳过 32 - 33; C 授权 2 - 4 / onStop 1 - 3 / 失败 1 / 跳过 29 - 30; D p50 36.0 ms, p95 85.4 ms (另一轮 54.9 / 120.2 ms; 模拟器 swiftshader, 只作脚本自检, 不作 T4 的劣化基准), PCY ta. 即后来者必然停掉先到者, 两者轮流重新申请 ("乒乓"), 不限制时会一直弹框到某一方结束.
- 修前基线, XQ-AT72 (Android 12, P1.3 备选机; 维护者点授权框, 每个参与者最多重新申请 1 次): A 授权 3 / onStop 1 / 失败 0, 脚本 1 截满 40 / 40, 脚本 2 为 0 / 10 (申请返回 false); B 授权 4 / onStop 2 / 失败 1 / 跳过 39, 父脚本 10 / 40, 子脚本 0 / 10 (`SecurityException: No screen capture permission`); C 授权 3 / onStop 2 / 失败 3, 脚本 40 / 40, Node 0 / 10 (`provider-failed: No screen frame is available after 6 bounded attempts`); D p50 90.2 ms, p95 92.9 ms, max 102.9 ms, PCY ta. Android 12 上 "一个投影" 同样成立且更糟: 后到者授权后, 它自己新建的 VirtualDisplay 约 10 ms 后随先到者的投影一起被移除 (系统日志 "Virtual display device released because media projection stopped"), 申请得到 false 或随即失效, 先到者被停后重新申请再拿回; 所以修前在 Android 14 以下后到者根本截不到图. 系统日志没有 Android 14+ 的 "Stopped active MediaProjection" 行, 授权次数仍按 `wm_create_activity` (`com.android.systemui/.media.MediaProjectionPermissionActivity`) 计.
- 修前基线, XQ-DQ72 (Android 13, P1.3 补跑, Q5 (b); PROJECT_MEDIA 原为 allow, 授权自动通过): A 授权 3 / onStop 1 / 失败 0, 脚本 1 40 / 40, 脚本 2 0 / 10 (申请返回 false); B 两次都在授权 2 / onStop 1 之后宿主 SIGSEGV (Q4, 子脚本申请返回 false); C 授权 4 / onStop 4 / 失败 4 / 跳过 22, 脚本 24 / 40, Node 0 / 10 (`No screen frame is available`); D p50 79.4 ms, p95 84.4 ms, max 90.1 ms, PCY ta. 与 XQ-AT72 同为 "后到者自己也被停".
- 修前基线, 小米平板 968e9f18 (HyperOS, Android 15, P1.2; 维护者点授权框): A 授权 2 / onStop 0 / 旧帧 31, 两个脚本都 "截满" (40 / 40, 10 / 10); B 授权 2 / onStop 0 / 旧帧 29 (40 / 40, 10 / 10); C 授权 2 / onStop 0 / 旧帧 5 (之后按 5 张旧帧跳过剩余 23 张), Node 10 / 10; D p50 93.6 ms, p95 101.4 ms, max 103.2 ms, PCY ta. HyperOS 与 AOSP 不同: 后到者建投影时系统没有停掉先到者的投影 (两条 "Stopped active MediaProjection" 都出现在各自脚本结束时), 也不发 onStop, 但先到者的 VirtualDisplay 从此收不到帧, 后到者结束后也不恢复; 先到者此后每次 `captureScreen` 约 10 s (8 次取帧各 1200 ms 超时), 然后静默返回上一帧的副本, 脚本不报错也不重新申请, 只是拿到的一直是旧画面. 授权框没有 "乒乓", 但先到者等于失效且无从察觉. 检查脚本把 >= 5 s 的截图记为旧帧 (stale), 修后要求为 0.
- 修前缺陷 (P1 发现, 由 P2 的会话一并解决, 附录 B Q4): (1) 系统停掉投影 (onStop) 时 `ScreenCapturer.release` 关闭 ImageReader / Image, 而被抢占脚本的线程可能正在 `Images.captureScreen` -> `ImageWrapper(ScriptRuntime, Image)` 里拷贝同一帧 (`copyPixelsFromBuffer`), 两条路径没有共用锁: AVD 场景 A 4 次中 1 次宿主进程 SIGSEGV (libc memcpy <- goldfish 图形缓冲, 拷贝长度 1080 x 2400 x 4), 整个进程退出, 两个脚本一起丢失; XQ-DQ72 (Android 13) 场景 B 2 次中 2 次同样崩溃, 栈为 `Images.captureScreen` -> `ImageWrapper.<init>` -> `ImageWrapper.toBitmap` -> `Bitmap.copyPixelsFromBuffer` -> memcpy (SIGSEGV, 与该机已知的 ART JIT SIGABRT 无关); 单脚本截图时通知栏 "停止" 或其他应用抢投影也走同一条路径. (2) 场景 C: Node 执行的授权请求占着 StartForResultActivity 时, Rhino 脚本的重新申请报 `TimeoutException: Start activity to request screen capture timeout`, 系统授权活动没有启动. (3) 被抢占后的 Rhino 截图偶尔抛 "Failed to capture screen image" (capture 返回 null).
- 定时任务与 Agent: Android 14+ 每次运行都要人工授权, 本路线图只把 "同一轮并发消费者" 的弹框减到一次, 不改变单消费者场景.

### 1.4 可复用先例

- `Images.java` 的 waiters / epoch 合并 (同脚本重复申请), `mPreCaptureImage` 零拷贝复用, `onScreenCapturerStopped` 的失效处理 (约 1118 行), `ownExitSteps` 的阶段登记.
- `ScreenCaptureRequester.sServiceUsers` 前台服务计数.
- `ScreenCapturer`: 方向自愈, 像素格式回退, `setRecordingSurface` / `restoreCaptureSurface` + `RecordingFrames`.
- 资源登记: Rhino 经 `RuntimeResourceScope.own(Stage, name)`; Node 执行由 `NodeJsRuntimePluginBridge.runScript` 以 `own(PLUGINS, "node.execution:<id>")` 登记, 桥接资源在 `NodeBridgeResourceRegistry.register` 时传入 `resource`; Bun / QuickJS / Lua / Python 用 `core/plugin/scope/BridgeExecutionScope` (AGENTS.md "脚本资源与静态引用").
- 静态引用守卫: `app/src/test/java/org/autojs/autojs/memory/StaticReferenceGuardTest.kt` + 白名单 `app/src/test/resources/memory/static-reference-whitelist.txt` (新增行写理由) + `py -3.12 -I tools/memory/static_audit.py --guard`; 内存门禁场景矩阵 `docs/memory/ROADMAP.md` T2 (S4 截屏系列) / T6 / T7, 工具 `tools/memory/run_gate.py`, `gate_packages.py`.
- 设备脚本 `tools/screen-capture/device_capture_check.py` + `capture_probe.js`: 经 RunIntentActivity 启动探针, 结果走 GlobalConsole 标签的 `AJ6CAP` 行, `--grant` 在模拟器上用 appops 跳过授权框, 真机授权框由维护者点按; `--rotate` / `--second-display` 用例.
- 设置项先例: `RunningKeys.SCREEN_CAPTURE_SCOPE` (`SettingKey.Enum`, 分类 RUNNING, `isScreenCaptureUserChoiceEnabled()`), `res/xml/fragment_preferences.xml` 第 305 - 316 行 (请求延迟 + 捕获范围, `longClickPrompt` 说明), `PreferencesFragment.kt` 第 31 行按 API 级别控制可见性; 新键须登记 `docs/settings/inventory.md` (`py -3.12 -I tools/settings/inventory.py`, `--check` 会重写 inventory.md / defaults.md / baseline json, 只验证时把输出指向 scratchpad).
- 参考实现 jdkshen/ai.js-pro 的 `SharedCaptureRegistry` (租约计数, 会话锁内取帧 + 复制, 最后租约释放, 独立 HandlerThread): 只借思路; 代码与资源不搬 (许可证 MPL 2.0 + 非商业条款, 且含反编译材料).

### 1.5 关联会话

- 宿主工作区被多个会话共用 (explorer, 3-slate 等主题的子会话在改 `.changelog/lang_*.json`, `README.md`, `.readme/README-*.md`, `app/src/main/assets-app/doc/CHANGELOG-*.md`); 本路线图的子会话按第 4 节红线只暂存自己的 hunk, 未编译的新文件先放 scratchpad.
- `docs/memory/ROADMAP.md` 场景矩阵由本路线图 P2.6 追加一个场景 (T12), 不改其他条目.

---

## 2. 固定决策 (2026-11-07 维护者拍板, 四项均取推荐项, 不再重新讨论)

| 编号 | 决策 | 含义与边界 |
| --- | --- | --- |
| D1 | 进程内全部消费者默认共享, 设置项可关 | 共享范围: Rhino 脚本, `execScript` 子脚本, Node / Bun 执行, Web getDisplayMedia, MCP / 3-Stove Agent 回退路径, 3-Slate 录屏. 第一个申请者弹授权框建会话, 后续兼容申请者直接加入 (不弹框, 不等首帧延迟). 设置 "屏幕捕获会话共享" (运行分类, 默认开) 关闭后退回现状 (每个申请者各建会话). 未选: 只有同一脚本树默认共享; 全部显式选择 (ai.js-pro 的凭据 API) |
| D2 | 参数不兼容时新申请者另建会话并弹框 | 系统随之停掉旧会话, 旧参与者下次截图重新申请 (沿用 6.8.0 行为); 控制台与 logcat 写明原因 (哪一项不同). 不做缩放副本, 不按最新申请者 resize 会话. 兼容条件见 T3 |
| D3 | 最后一个参与者退出后立即释放 | 投影, VirtualDisplay, ImageReader, 线程与前台服务随最后一个租约关闭而释放, 与现状一致; 不做空闲保活 (状态栏录屏指示不会在无脚本运行时继续亮着). 未选: 可配置保活; 一直保活到用户停止 |
| D4 | v1 覆盖范围 | 同步截图全部参与者共享; 录屏占用会话 Surface, 同时只允许一个录制者, 其间其他参与者读录制画面; `isAsync: true` 的申请者独占会话, 不与他人共享; 无障碍截图回退路径 (MCP / Agent 的 API 30+ 优先无障碍) 不变. 未选: 异步帧流也纳入会话复制分发; 只做同步截图 |

---

## 3. 派生技术决策 (可在推翻点之前推翻)

| 编号 | 决策 | 推翻点 |
| --- | --- | --- |
| T1 | 会话对象 `ScreenCaptureSession` (新文件, `core/image/capture/`; 从 `ScreenCapturer` 抽出): 持有 MediaProjection + VirtualDisplay + ImageReader + 自己的 HandlerThread (`ScreenCaptureSession-<序号>`), MediaProjection 回调与 ImageReader 回调都在该线程, 不再使用任何脚本的 servant Looper; 方向自愈 (250 ms 早期自愈, 1200 ms 总超时), 像素格式回退, 录屏 Surface 切换 (`setRecordingSurface` / `restoreCaptureSurface` / `RecordingFrames`) 整体搬入; 对外暴露 options 快照 (方向模式, 显式尺寸, 捕获范围设置值, isAsync), 参与者数, `acquireFrame(lease)`, `beginRecording` / `endRecording`, `release`. `ScreenCapturer` 类名保留为会话的内部实现或薄包装; `device_capture_check.py` 的全部用例 (static / `--rotate` / `--second-display`) 行为不变. | P2.1 前 |
| T2 | 注册表 `ScreenCaptureSessions` (进程级, 同目录): 维护活动会话 (正常只有一个; D2 另建会话后旧会话在系统 onStop 时移除) 与租约; 租约 `ScreenCaptureLease` 实现 Closeable, 由参与者 own 到自己的资源作用域 (Rhino: `RuntimeResourceScope` 阶段 `SCREEN_CAPTURER`; Node / Bun: `NodeBridgeResourceRegistry.register` 的 `resource`; Web 页面: 页面销毁时关闭); 注册表只持租约, 租约对 owner 只保留弱引用 (日志用), 不持 ScriptRuntime; 白名单登记 1 行写明理由, 运行 `static_audit.py --guard` 更新生成列. | P2.2 前 |
| T3 | 申请流程 `acquire(request, requester)`: (1) 有活动会话且兼容且非独占 -> 立即返回租约 (不弹框, 不走 350 ms 首帧延迟门闩); (2) 有正在等待授权的会话且兼容 -> 等同一次授权 (现有 Images 的 waiters / epoch 合并提升到注册表); (3) 没有会话或不兼容 -> 经 `ScreenCaptureRequester` 弹框建新会话 (D2). 兼容 = 申请者未显式指定的项一律兼容, 显式指定的项必须与会话相同: 方向模式 (默认 auto 视为未指定; 显式 none / portrait / landscape 须相同), 显式宽高 (须等于会话当前帧尺寸), 捕获范围设置值 (`SCREEN_CAPTURE_SCOPE` 在建会话时的取值须相同; "用户选择" 下用户实际选了单应用还是整屏宿主不可知, 加入者接受建会话者的画面), isAsync (异步申请者永不加入, T8). 兼容判定抽成纯对象 `ScreenCaptureCompatibility` (输入两组 options, 输出兼容 / 不兼容及原因枚举), JVM 单测覆盖. 附录 B Q1 拍板前按此先行. | P2.2 前 |
| T4 | 取帧与复制: 租约的 `capture()` 在会话线程取最新帧. 会话当时只有一个参与者 -> 把 Image 直接交给该参与者包装 (与现状相同的零拷贝路径, `mPreCaptureImage` 复用逻辑保留); 两个及以上 -> 会话把最新帧复制一份 (RGBA Bitmap 包装的 ImageWrapper, 约 10 MB; 附录 B Q3) 给申请的参与者并立即关闭 Image, 参与者得到归自己 runtime 的 ImageWrapper (登记到该 runtime 的 ImageWrapper 注册表, 随脚本退出回收). 复制耗时在 P1 / P5 实测 (估算 3 - 8 ms). 单参与者的 `captureScreen` 耗时 p50 不得比 P1 基线劣化超过 10%. | P2.3 前 |
| T5 | 释放: `stopScreenCapture()` 与脚本 / 执行 / 页面退出只关自己的租约; 参与者数归零时同步 `release` 会话 (停 VirtualDisplay, ImageReader, MediaProjection, 线程) 并按 `sServiceUsers` 递减前台服务 (D3); 系统停掉投影 (通知栏停止, 其他应用抢投影, D2 另建会话) 时会话标记失效并通知全部租约, 租约下一次 `capture()` 重新 `acquire` (沿用 6.8.0 行为), 不自动重试. | P2.3 前 |
| T6 | 不兼容 (D2) 的可见行为: 新申请者的控制台 (`console.warn`) 与 logcat 标签 `ScreenCaptureSessions` 写明具体原因 (例如 "另建屏幕捕获会话: 方向模式 landscape 与现有会话 auto 不同"); 旧参与者在 onStop 时写一行 "屏幕捕获会话被新申请者替换, 下次截图将重新申请"; 不弹 toast; 不限制重新申请次数 (附录 B Q2, 不阻塞, 按推荐先行). | P2.5 前 |
| T7 | 录屏 (D4): `ScreenRecorder` 经租约调用 `session.beginRecording(surface)` 取得录制独占; 已有录制者时抛出带说明的异常 (3-Slate 的 `RuntimeMediaStudioBridge` 与宿主 `MediaRecordings` 共用同一错误文案), 不排队; 录制期间其他参与者的 `capture()` 读 `RecordingFrames` 的录制画面 (现有机制从 ScreenCapturer 层搬到会话层); 录制结束 `restoreCaptureSurface` 后回到 ImageReader. 3-Slate "没有会话时报 call images.requestScreenCapture first" 不变. | P3.4 前 |
| T8 | 异步帧流 (D4): `isAsync: true` 的申请者 `acquire` 时带独占标记: 有活动会话 -> 按 D2 另建会话 (弹框, 系统停掉旧会话); 之后其他申请者遇到独占会话也按 D2 另建. 异步会话内部行为 (1 缓冲, 事件 `screen_capture_available` / `capture_available` / `screen_capture`) 与现状一致. | P3.5 前 |
| T9 | 设置项: `RunningKeys.SCREEN_CAPTURE_SHARING` (`SettingKey.Bool`, 资源名 `key_screen_capture_sharing`, 分类 RUNNING, 默认 true), `fragment_preferences.xml` 放在 "屏幕捕获范围" 之后, 标题 "屏幕捕获会话共享", 摘要一句, `longClickPrompt` 说明 (共享范围, 不兼容时的行为, 关闭后的行为); 关闭时每个申请者各建会话 (现状行为, 含互相打断); 变更对下一次申请生效, 已有会话不变. 新键登记 `docs/settings/inventory.md`, 随 "运行" 分类导出. 键与读取在 P2.7, 设置页条目与文案在 P4.1 / P4.2. | P2.7 前 |
| T10 | 对外可见的 API 变化: `images.getScreenCaptureOptions()` 返回对象增加 `shared` (布尔, 本脚本是否与他人共用会话) 与 `participants` (当前会话参与者数), 其他签名不变. Node / Bun 的 `media_projection.requestScreenCapture` 在有兼容会话时立即兑现, `NodeBridgeProviderRegistry` 的 provider 自述由 "consent for each execution session" 改为说明共享; MCP / 3-Stove Agent 的 `screen_capture` 回退路径不再二次弹框 (无障碍优先逻辑不变, D4). 文档站 `AutoJs6-Documentation/api/image.md` 的 requestScreenCapture / getScreenCaptureOptions 段与 d.ts `AutoJs6-TypeScript-Declarations/declarations/autojs6/aj6-int-images.d.ts` 同步; 两组关联仓库按 AGENTS.md "关联项目" 的流程更新版本号与生成文件, 只本地提交, 推送等维护者指示. | P4.4 前 |
| T11 | 设备检查脚本 `tools/screen-capture/device_shared_capture_check.py` (+ 探针 `shared_capture_probe_*.js`, 沿用 `device_capture_check.py` 的 RunIntentActivity + GlobalConsole `AJ6CAP` 做法): 场景 A 两脚本交替截图 (脚本 1 每 500 ms 截一张共 40 张, 3 s 后启动脚本 2 截 10 张); 场景 B 脚本 + `execScript` 子脚本并发截图; 场景 C 脚本 + Node 执行并发 (需要设备装有 AutoJs6-Plugin-NodeJs-Runtime, 没有时跳过并写明); 场景 D 单参与者 `captureScreen` 100 次计时 (先暖机, p50 / p95, 记录调度组 PCY, 见记忆 device-timing-cpuset). 度量: 系统授权框出现次数 (logcat 里 MediaProjectionPermissionActivity / StartForResultActivity 的启动次数), MediaProjection onStop 次数, `captureScreen` 失败次数, 每次耗时; 输出只保留每场景一行 PASS / FAIL 与关键数值. 真机上授权框由维护者点按 (脚本提示后等待), AVD 用 `--grant`. 同一脚本修前 (P1) 与修后 (P5) 各跑一遍, 预期见第 5 节. | P1.1 前 |
| T12 | 内存门禁: `docs/memory/ROADMAP.md` 场景矩阵新增 S4h "两个 runtime 共享截屏会话" (立项时写的 S4c 在该文件附录 A 已被 "copy / clip / resize" 占用, capture-p2 改用 S4h) (runtime A 申请并截 10 张, B 加入并截 10 张, 先结束 A 再结束 B; 强制停止模式: 1 s 后 forceStop A), 判定: A 结束后会话仍活着且 B 可继续截图; B 结束后 ScreenCaptureSession / HandlerThread / VirtualDisplay 不残留, 注册表无租约. 进入 `tools/memory` 的场景清单 (沿用 `gate_packages.py` / `run_gate.py` 的写法), 在临时 AVD API 35 (`--grant`) 上跑; `StaticReferenceGuardTest` 通过. | P2.6 前 |
| T13 | 纯逻辑单测 (JUnit4, 无 Robolectric) 放 `app/src/test/java/org/autojs/autojs/core/image/capture/`: `ScreenCaptureCompatibilityTest` (兼容矩阵), `ScreenCaptureLeaseTableTest` (加入 / 退出 / 归零释放 / 失效通知 / 独占), 并沿用 `RuntimeResourceScopeTest` 的写法验证租约随阶段释放. 真机与 AVD 行为由 T11 / T12 覆盖. | P2.2 前 |
| T14 | 版本与文案: 全部进 6.8.1 (`.changelog/lang_*.json` v6.8.1): fix 1 条 (多个脚本 / 引擎并发截屏互相打断并反复弹授权框, issue #551), improvement 2 条 (共享会话与设置项; getScreenCaptureOptions 新字段); 每个子会话为自己完成的条目写 10 种语言 (P2 写 fix 条目, P3 把 fix 的范围补到 Node / Web / MCP 并写录屏规则的 improvement, P4 写设置项与 getScreenCaptureOptions 条目), P4.3 统一校对并合并同一功能的连续记录; 字符串新增条目按 `name` 升序插入 11 个 `strings.xml`; 全部 ASCII 标点; 草稿见附录 F, 子会话按实际行为定稿. | 不设 |
| T15 | 设备与批次: Android 14+ 主力设备 小米平板 968e9f18 (API 35); Android 14 以下对照 XQ-DQ72 (QV770340J7, API 33), 备选 XQ-AT72 (QV710AF65F, API 31); ColorOS 覆盖 OnePlus 63751f63 (API 35) 只在 P5; 自动化冒烟与内存门禁用临时 AVD API 35 (x86_64, google_apis, `--grant`), 用完删除; 真机测完装回原包并核对 md5, 占用登记到 `D:/idea-projects/locks.md`. 批次见第 5 节; P1 的修前基线从 HEAD 克隆 (`E:/.cache/<名称>`) 构建 debug 包, 不受 P2 在共享工作区的改动影响. | 不设 |

---

## 4. 红线 (所有阶段必须遵守)

1. 现有脚本 API 签名不变: `requestScreenCapture` / `captureScreen` / `stopScreenCapture` / `getScreenCaptureOptions` 的参数与返回形态不变 (只增字段), 异步帧流事件名不变; 单参与者时的行为 (零拷贝, 350 ms 首帧延迟, 方向自愈, 1200 ms 超时) 与现状一致, `device_capture_check.py` 的全部用例在每个阶段末都要通过.
2. 进程级对象遵守 AGENTS.md "脚本资源与静态引用": 租约 own 到所属 runtime / 执行的资源作用域, 注册表只持弱引用或按 owner 清理, 白名单新增行写明理由并运行 `static_audit.py --guard`; 不新增静态持有 ScriptRuntime 的字段.
3. 不代点系统授权框 (真机由维护者点按, AVD 用 `--grant`); 不改 `ScreenCaptureRequester` 的授权流程与前台服务时序 (Android 14 要求先起 mediaProjection 前台服务再 `getMediaProjection`).
4. 字符串 11 个 values 目录一次写全, changelog 10 种语言一次写全, 全部语言 ASCII 标点; 不把翻译列为维护者待办.
5. 宿主只本地提交, 不推送, 不切分支, 不 amend (共享签出); 语言文件与 changelog 生成文件里有他人未提交改动时只暂存自己的 hunk (`git hash-object -w` + `git update-index --cacheinfo`); 未编译的新文件先放 scratchpad, 放回共享工作区后立即编译.
6. 同一批次的两个子会话不同时编辑同一个 Kotlin / Java 文件 (批次划分见第 5 节); `strings.xml` 与 changelog JSON 允许并行但各自只暂存自己的 hunk; 本文件每批次只有一个写者 (第 5 节标注), 其他子会话的结论写看板, 由写者回填.
7. 真机测完装回原包并核对 md5; 临时 AVD 用完删除; 不碰维护者预置的 AVD (`AVD_API_*`); 设备占用登记到 `D:/idea-projects/locks.md` (与 `local_8ab23cdc` 笔记目录的 `locks.md` 两处都查); 真机计时前记录调度组 (记忆 device-timing-cpuset).
8. 注释里不写 `/*` 开头的序列 (记忆 shared-host-worktree-wip); KDoc 用英文 + zh-CN 两段 (沿用 `RunningKeys` 写法).
9. 关联仓库 (文档站, Offline Docs, d.ts, Ace) 只本地提交, 推送等维护者指示; 不从 ai.js-pro 搬任何代码或资源文件.

---

## 5. 阶段任务

### P0 立项 (已完成)

- [x] P0.1 评估文档 `docs/screen-capture/EVALUATION.md` 与决策 D1 - D4 (9e0d869ba6).
- [x] P0.2 本路线图与看板 `.claude/boards/screen-capture.md` (本次提交; 调度会话 local_151f3944-76b8-4b37-8c25-84457d85b0d1).

### P1 修前基线 (批次 1, 与 P2 并行; 设备: 968e9f18 + XQ-DQ72, 授权框由维护者点按; debug 包从 HEAD 克隆构建; 批次 1 里本文件的唯一写者)

- [x] P1.1 检查脚本与探针 (T11): `tools/screen-capture/device_shared_capture_check.py` + 探针, 场景 A - D, 在临时 AVD API 35 (`--grant`) 上跑通. 验收: 每场景一行 PASS / FAIL 与关键数值 (授权框次数, onStop 次数, 失败数, p50 / p95), 不打印完整日志. 证据 E2. 证据: 6d1b2d4825 (`device_shared_capture_check.py` + `shared_capture_probe_rhino.js` + `shared_capture_probe_node.js`; 授权次数取 events 日志里系统授权活动的 `wm_create_activity`, onStop 由探针按 "脚本未结束时被释放的 capturer" 计, 另报宿主崩溃; `--expect before|after`, `--rerequests` 限制每个参与者被抢占后的重新申请次数, 真机每场景最多 4 次授权框); 临时 AVD API 35 (x86_64 google_apis, 修前包 6640 = HEAD 94d64ca169 克隆构建, Node 插件 2.2.0 debug x86_64) `--grant --expect before` ABCD 全部 PASS (数值见 1.3 节); 2026-11-12 capture-p1.
- [x] P1.2 Android 15 基线: 968e9f18 跑场景 A - D, 结果写入 1.3 节与附录 D (预期 A / B / C 授权框 >= 2 且 onStop >= 1; D 记 p50 / p95 与 PCY). 证据 E3. 证据: 修前包 6640 (HEAD 94d64ca169 克隆, arm64 md5 552810d6), Node 插件 340 已装, 维护者点授权框; A / B 首轮, C / D 补跑 (首轮 C 的授权框 6 分钟未点, 场景超时); 授权 A 2 / B 2 / C 2 / D 1, onStop 全为 0, 先到者改为 "旧帧" (见 1.3 节); 判定 "授权 >= 2 且 (onStop >= 1 或旧帧 >= 1)" 全部 PASS (A / B 由保存的探针行按 409f226e31 起的判定重算; 409f226e31 给检查脚本加了旧帧计数, 连续 5 张旧帧即跳过剩余, 场景超时 force-stop 宿主); 原包 6551 装回 md5 eb5cfead 一致; 2026-11-12 capture-p1.
- [x] P1.3 Android 13 对照: XQ-DQ72 跑场景 A, B, D (C 视 Node 插件是否已装), 确认 "系统只允许一个投影" 在 Android 14 以下是否同样成立, 写入附录 D. 证据 E3. 证据: XQ-DQ72 11-12 不在线, 按调度备忘改用 T15 备选机 XQ-AT72 (QV710AF65F, Android 12 API 31, 附录 B Q5), 修前包 6640 (HEAD 94d64ca169 克隆, arm64 md5 552810d6), Node 插件 376 已装, A - D 全跑 (维护者点授权框 11 次); 成立且更糟: 后到的参与者自己的投影也随即被停, 一张都截不到 (数值见 1.3 节与附录 D); 原包 6641 装回 md5 fe59a68e 一致; 2026-11-12 capture-p1. Q5 维护者选 (b) 后在 XQ-DQ72 (QV770340J7, Android 13, 经远程 adb 服务器) 补跑 A - D: 宿主的 PROJECT_MEDIA app op 原已为 allow (非本会话所设, 未改), 系统授权活动启动后自动通过, 不显示对话框, 授权次数仍按其启动次数计; 与 XQ-AT72 同一形态 (后到者 0 张), 另外场景 B 两次都触发 Q4 的宿主 SIGSEGV (真机首次复现); 原 release 包 6640 装回 md5 d693d68b 一致; 2026-11-12 capture-p1.
- [x] P1.4 回填与清理: 1.3 节数字, 附录 D 的原包 versionCode / md5 与结果; 两台装回原包并核对 md5; 删除克隆与临时 AVD; 释放 locks. 证据: 1.3 节与附录 D 已填 AVD / XQ-AT72 / 平板 / XQ-DQ72 四台; 三台真机原包装回并核对 md5 (XQ-AT72 6641 fe59a68e, 平板 6551 eb5cfead, XQ-DQ72 6640 d693d68b), 探针目录已删, 未改任何 app op; 隔离克隆 E:/.cache/capture-p1-host (2.6 GB) 与临时 AVD capture_p1_api35 (5.8 GB) 已删; 两份 locks 的本会话行都已释放; 修前原始输出留在调度会话共享笔记 capture-p1-baseline-runs.txt 供 P5 对照; 2026-11-12 capture-p1.

### P2 会话抽取与 Rhino 接入 (批次 1, 与 P1 并行; 不碰 `tools/screen-capture/` 下 P1 新建的文件, 不改本文件 (结论写看板, 勾选由 P3 回填); 设备: 临时 AVD API 35 `--grant`; 真机回归在 P1 释放 968e9f18 之后, 用前查 locks; changelog v6.8.1 fix 条目 10 种语言随 P2.3 一起写 (T14, 附录 F 第 1 条))

- [x] P2.1 `ScreenCaptureSession` 抽取 (T1): 行为等价重构; `device_capture_check.py` 在 AVD API 35 (`--grant`, static / `--rotate` / `--second-display`) 全部通过, 真机 968e9f18 static + `--rotate` 通过. 证据 E3. 证据: 8fe9a7cae4; AVD API 35 (`--grant`) static / `--rotate` / `--second-display` 全部 PASS (capture-p2; capture-p3 用 8d27a89d4d 的克隆构建复核: static 中位 95 ms, `--rotate` 1080x2400 -> 2400x1080 -> 1080x2400 最慢 486 ms, `--second-display` 报 SecurityException 后重新申请恢复); 968e9f18 (8d27a89d4d 克隆 debug 6640, 维护者点授权框) static PASS (6 张, 中位 105 ms, 最大 175 ms), `--rotate` 两次 FAIL: 转屏瞬间有一次截图约 10.1 s 后返回转屏前的旧帧 (`ScreenCapturer.capture` 每轮 1.2 s 拿不到新帧, logcat 里 VirtualDisplay 已改为新尺寸但每次自愈都重建 ImageReader, `Images.captureScreen` 重试约 8 轮后回退到缓存帧); P2 之前的修前包 (94d64ca169 克隆, arm64 552810d6) 同机同样 FAIL (10154 ms), 抽取前后等价, 转屏卡顿是既有问题, 按附录 B Q10 (a) 由 P5.0 修复; 2026-11-12 capture-p2 / capture-p3.
- [x] P2.2 注册表 + 租约 + 兼容判定 (T2 / T3 / T13): `ScreenCaptureSessions`, `ScreenCaptureLease`, `ScreenCaptureCompatibility` + 两个测试类; 白名单登记 + `static_audit.py --guard`; `StaticReferenceGuardTest` 通过. 证据 E1. 证据: 8fe9a7cae4 (另有纯逻辑表 `ScreenCaptureLeaseTable`); ScreenCaptureCompatibilityTest 7, ScreenCaptureLeaseTableTest 12 (P3 增至 16), `static_audit.py --guard` 新增 0, StaticReferenceGuardTest 9 / 9; 2026-11-12 capture-p2.
- [x] P2.3 `Images.java` 接入租约 (T4 / T5): requestScreenCapture / captureScreen / stopScreenCapture / 退出阶段改走租约, waiters 合并上移, 单参与者零拷贝保留, 多参与者复制; 系统 onStop 后下一次 captureScreen 重新申请. 验收: AVD 上场景 A 授权框 1 次 (grant 下以会话数与注册表日志为准), onStop 0 次, 两脚本截图全部成功; 场景 D 单参与者 p50 不比 P1.2 同机基线劣化超过 10% (AVD 上先与修前 AVD 数值比, 真机留 P5). 证据 E2. 证据: 8fe9a7cae4; AVD 场景 A 授权 1 / onStop 0 / 失败 0, a1 40 / 40, a2 10 / 10, 连跑 5 次无宿主崩溃 (Q4 (a): `ScreenCapturer.release` 拿会话帧锁); 单参与者 p50 343.6 / 315.2 / 311.2 ms, 修前同一 AVD 384.1 / 366.1 / 375.4 ms (现状 `ImageWrapper(runtime, Image)` 构造时本就复制像素, 多参与者不另复制, Q3 (a)); 2026-11-12 capture-p2.
- [x] P2.4 `execScript` 子脚本 (场景 B): 子 runtime 的 Images 经注册表加入父脚本会话, 子脚本先退出不影响父脚本, 父脚本先退出不影响子脚本; AVD 验证. 证据 E2. 证据: 8fe9a7cae4; AVD 场景 B 授权 1 / onStop 0, 父先退 / 子先退两种顺序都不影响另一方; 2026-11-12 capture-p2.
- [x] P2.5 不兼容路径 (T6, D2): 显式 orientation 不同 / 显式尺寸不同 / isAsync 的申请者另建会话, 控制台与 logcat 写明原因, 旧参与者 onStop 后下次截图重新申请; AVD 用例. 证据 E2. 证据: 8fe9a7cae4; AVD 上 landscape / 显式尺寸 / isAsync 都另建会话, 控制台与 logcat (tag ScreenCaptureSessions) 写明原因, 旧参与者下次截图以默认参数重新申请 (Q2 (a), Q7 (a)); 共享关闭时与 6.8.0 一样各建会话; 2026-11-12 capture-p2.
- [x] P2.6 内存门禁 (T12): S4h 场景 (立项时写 S4c, 见 T12) 进 `docs/memory/ROADMAP.md` 场景矩阵与 `tools/memory` 清单, AVD API 35 门禁通过 (正常结束 + 强制停止两种模式), 门禁报告无 ScreenCaptureSession / HandlerThread 残留. 证据 E2. 证据: 31f9db7fe2; AVD S4a / S4h 的 N / F 全 PASS, 会话 / 租约 / 进行中授权计数结束为 0, 脚本线程 (含 `ScreenCaptureSession-`) +0, 报告 `gate-sdk_gphone64_x86_64-6640-capture-p2-20261112`; P3 后复核仍 PASS (aecbb007c4, `gate-sdk_gphone64_x86_64-6640-capture-p3-20261112`); 2026-11-12 capture-p2 / capture-p3.
- [x] P2.7 共享开关的键与读取 (T9): `RunningKeys.SCREEN_CAPTURE_SHARING` + `key_screen_capture_sharing` (`strings_donottranslate.xml`) + 注册表读取 (关闭即每个申请者各建会话) + `inventory.py` 登记; 设置页条目与 11 语言文案留 P4.1 / P4.2. 证据 E1. 证据: 8fe9a7cae4; 默认 true, 每次申请时读取, `inventory.py --check` 0 问题, SettingsDomainsTest 3 / 3; 2026-11-12 capture-p2.

### P3 其他消费者接入 (批次 2, 依赖 P2; 设备: 临时 AVD API 35 + 968e9f18; 需要把 AutoJs6-Plugin-NodeJs-Runtime 的 debug 包装到设备 (测前未装则测后卸载); 本文件唯一写者, 回填 P2 勾选)

- [x] P3.1 `NodeScreenCaptureSession` 改持租约 (T2 / T10): Node / Bun 执行加入现有会话, 执行结束关租约 (经 `NodeBridgeResourceRegistry` 登记释放); provider 自述更新; 场景 C 在 AVD 与 968e9f18 上授权框 1 次, onStop 0 次. 证据 E3. 证据: 8d27a89d4d; 租约以 `<engine>:<execution id>` 为 owner, 经 `NodeBridgeResourceRegistry` 登记 (resource 为租约), 停止 / 取消 / 系统撤销 / 执行结束时关租约, 没有其他等待者的进行中授权被撤回并关掉授权框 (与以前相同); `requireExistingPermission` 只加入活动兼容会话 (附录 B Q8); media_projection provider 自述改为共享说明; AVD 场景 C 授权 1 / onStop 0 / 旧帧 0 / 失败 0 (c1 40 / 40, c2 10 / 10), 连跑 5 次全 PASS 无宿主崩溃 (Q4); 968e9f18 (Node 插件 340, 维护者点授权框) 场景 C 授权 1 / onStop 0 / 旧帧 0 / 失败 0, c1 40 / 40, c2 10 / 10, p50 300 ms (修前同机授权 2 / 旧帧 5, 见 1.3 节), 不再出现 Node 占着 StartForResultActivity 时的 activity timeout; 内存门禁 S4a / S4h 与桥接门禁 ND8 在 AVD 上 N / F 全 PASS (aecbb007c4); 2026-11-12 capture-p3.
- [x] P3.2 `RuntimeWebDisplayCapture`: 页面 getDisplayMedia 加入会话, 页面销毁关租约; AVD 验证 (脚本 + Web 页面并发). 证据 E2. 证据: 8d27a89d4d; 页面经同一个 `NodeScreenCaptureSession` (owner `web:<capture id>`) 取租约; AVD 探针 (脚本持会话时页面经 web.enableDisplayCapture 调用 getDisplayMedia): 授权 1, 脚本截图 40 / 40, 页面收到 12 段 live 视频块, 关闭后状态 disabled, 会话随最后一个租约释放; 2026-11-12 capture-p3.
- [x] P3.3 MCP / 3-Stove Agent 回退路径 (`NodeBridgeScreenCapture`): 无障碍不可用时回退到会话, 已有会话不再弹第二次框; 无障碍优先逻辑不变; AVD (关无障碍) 验证. 证据 E2. 证据: 8d27a89d4d; 回退截图 `captureForFallback()`: 本执行有租约时用它, 否则临时加入活动兼容会话取一帧即退出, 两者都没有时与以前一样报需要先申请; AVD (关无障碍) 探针: 脚本持会话时 Node 回退截图 5 / 5, 来源 media_projection, 授权 1; 脚本退出后回退报 permission-denied, 不弹框; 2026-11-12 capture-p3.
- [x] P3.4 录屏规则 (T7, D4): `ScreenRecorder` / `MediaRecordings` / `RuntimeMediaStudioBridge` 经会话取录制独占, 第二个录制者报错, 录制期间其他参与者读录制画面; `RuntimeMediaStudioBridgeTest` 更新; AVD 验证 (脚本 A 录屏 + 脚本 B 截图). 证据 E2. 证据: 8d27a89d4d; 会话录制槽位 (`ScreenCaptureSession.beginRecording` -> `RecordingSlot`), 第二个录制者得到 `ScreenCaptureRecordingBusyException` (消息注明录制方, video.record 映射为 LIMIT_EXCEEDED, 不排队), 录制期间各参与者的 captureScreen 读录制画面 (`recordingFrame`, 取代每个脚本的 `setRecordingFrames`), `ScreenCapturer` 切换录制 Surface 时先拿会话帧锁再拿采集器锁 (Q4 (a)); `ScreenRecorder` / `RecordingFrames` 内核未改; RuntimeMediaStudioBridgeTest 3 / 3 (新增 1 例), ScreenCaptureLeaseTableTest 16 / 16; AVD 探针: 脚本 A 录 10 s (约 361 KB), 录制期间脚本 B 截图 10 / 10, 第二个 video.record 报 LIMIT_EXCEEDED, Node screen.record 以同一消息被拒, 录完各方继续截图; 2026-11-12 capture-p3.
- [x] P3.5 异步帧流独占 (T8, D4): isAsync 申请者另建独占会话, 其他申请者遇独占会话按 D2; 现有异步事件行为不变; AVD 验证. 证据 E2. 证据: 8d27a89d4d (加入路径 `ScreenCaptureLeaseTable.join` 同样不加入 isAsync 会话, 单测覆盖); AVD 探针: isAsync 申请另建会话 (授权 2, logcat 写明 isAsync 会话不共享), Node `requireExistingPermission` 遇异步会话被拒, 普通申请另建会话后截 5 张, screen_capture 异步事件两轮帧数 115 / 84, 行为与 6.8.0 相同 (Q6 (a)); 2026-11-12 capture-p3.
- [x] P3.6 回填 P2.1 - P2.7 的勾选与证据 (从看板 "子会话结果" 抄), 附录 E 的实际文件, 附录 B 已决项. 证据: 本次提交; P2 勾选按看板 capture-p2 结果抄录, P2.1 补真机回归; T12 / P2.6 的门禁场景名改为 S4h; 附录 B Q1 - Q3 / Q6 - Q9 已决, 新登记 Q10; 附录 E 回填 P2 / P3 实际文件; 2026-11-12 capture-p3.

### P4 设置项, 文案与关联仓库 (批次 3, 依赖 P3; 不需要真机; 文档生成需要 Offline Docs 构建; 本文件唯一写者)

- [x] P4.1 设置页条目 (T9): `fragment_preferences.xml` 在 "屏幕捕获范围" 之后加开关, `longClickPrompt` 说明; `inventory.md` / `defaults.md` 重新生成; 设置层守卫测试通过. 证据 E1. 证据: 9bab8ba3ae; 开关 `key_screen_capture_sharing` 在 "屏幕捕获范围" 之后, 默认开启, 长按说明共享范围, 不兼容时另建会话 (原会话被系统停止, 其参与者下次截图重新申请) 与关闭后各自申请; `inventory.py --check` 0 问题, SettingsRegistryGuardTest 8 / 8, SettingsDomainsTest 3 / 3, ScreenCaptureMessagesTest 的开关位置用例通过 (共享工作区 --no-daemon); 2026-11-12 capture-p4.
- [x] P4.2 字符串 11 语言 (附录 F): 标题 / 摘要 / 说明 / 控制台与错误文案; 升序插入; 标点与占位符检查. 证据 E0. 实际 E2: 9bab8ba3ae; 14 条 x 11 目录 (附录 F 实际), `ScreenCaptureMessages` 走资源 (无 Context 时英文后备), logcat 保持英文; Q9 (a) 另建会话原因与会话被替换写入 Node / Bun 执行的控制台 (面向模型的会话不写), 网页只写 logcat; ScreenCaptureMessagesTest 6 / 6 (11 语言齐全, 占位符一致, 无全角标点, values-en 与默认相同); 临时 AVD API 35 (`--grant`) 上 `tools/screen-capture/device_capture_notice_check.py` 场景 E (脚本默认 + Node landscape) / F (Node 默认 + 脚本 landscape) 在 en 与 zh-CN 下 PASS: 授权 2, 另建会话提示 1 + 替换提示 1 落在正确的控制台; 2026-11-12 capture-p4.
- [x] P4.3 changelog 校对 (T14, 附录 F): 核对 P2 / P3 已写的 v6.8.1 fix 与 improvement 条目 (10 种语言), 补设置项与 getScreenCaptureOptions 条目, 合并同一功能的连续记录, 新条目放到与简体中文对应的位置, `.python/generate_markdown.py` 重新生成, `check_translations.py` 与 `--check` 通过. 证据 E0. 证据: 0b7fcecf30; fix 1 条 (P2 / P3) 不变, improvement 3 条依次为共享会话与设置项 (新, 放在录屏规则之前), 录屏规则 (P3), getScreenCaptureOptions (新, 放在其后), 10 种语言位置一致; check_translations.py --record-sync, generate_markdown.py 与 --check 通过; 2026-11-12 capture-p4.
- [x] P4.4 文档站与 d.ts (T10): `api/image.md` 的 requestScreenCapture / getScreenCaptureOptions 段 (共享语义, 不兼容行为, 设置项, 对 Node / MCP 的影响一句), d.ts 增加 `shared` / `participants`; 按 AGENTS.md "关联项目" 运行生成脚本, 更新两组关联仓库版本号, 各仓库本地提交 (不推送). 证据 E0. 宿主 E2: 9bab8ba3ae, `ScreenCapturer.Options` 加记录分量 isShared / participants (快照由 `ScreenCaptureLease.options()` 生成; Rhino 读 `opts.shared` 或 `opts.isShared()` 与 `opts.participants()`, 见看板待决 Q11), Node / Bun 结果加 shared / participants, AVD 场景 E / F 双方都看到 shared=true participants=2. 文档站 d6269f5 (image.md 新节 "屏幕捕获会话共享" 与 "投影媒体权限" 对照表, runtimeApis.md, video.md, changelog 10 语言; 重生成与离线同步由 issues 会话的 a2bd4e8 / Offline Docs 971ae29 一并完成; 运行时支持表 ScreenCaptureOptions 7 项 fb66b3d, 重生成 0eee5f4, Offline Docs 86cbdd8 (--verify-offline 通过)); d.ts: TypeScript-Declarations bfebc44 (4.88.0 未发布, 沿用; 重新发布追上 10-24 以来的宿主改动, 顺带修 aj6-int-init 的 ContinuationCreator 与 aj6-int-ocr 的 ResultExtras 两处漂移, npm test 通过), Ace f1c459a (2.50.0, VERSION_BUILD 404); api-coverage MATRIX 的 ScreenCaptureOptions#isShared / #participants 两行由 3-Chime P7.3 的 c0ac3369c5 重生成时并入 (克隆上 check.py 无新增失败); Node / Bun 插件仓库的声明见看板待决 Q12; 2026-11-12 capture-p4.

### P5 验收收口 (批次 4, 依赖 P4; 设备: 968e9f18 + XQ-DQ72 + 63751f63, 授权框由维护者点按; 本文件唯一写者)

- [x] P5.0 转屏卡顿修复 (附录 B Q10 (a), 维护者 2026-11-12 拍板另立条目; 不依赖 P4, 与 P4 文件不相交, 可并行; 须在 P5.1 之前完成): 968e9f18 (HyperOS, Android 15) 上转屏瞬间有一次 captureScreen 约 10.1 s 后返回转屏前的旧帧, P2 之前的修前包同样如此 (既有问题, 不是本路线图引入; AVD 上不出现). 现象: 转屏后 VirtualDisplay 已改为新尺寸, 但 `ScreenCapturer.capture` 每轮 1.2 s 拿不到新帧, 250 ms 自愈与超时后的刷新每次都重建 ImageReader 并 setSurface, `Images.captureScreen` 重试约 8 轮后回退到缓存帧 (logcat 片段: 共享笔记目录 `capture-p3-q10-rotate-logs.txt`). 修复方向由实施会话定位后选定, 候选: 尺寸未变时自愈不重建 ImageReader; 刚 resize 后给首帧更长的等待再自愈; 拿不到与当前方向相符的新帧时不返回尺寸不符的缓存帧. 验收: 968e9f18 `device_capture_check.py --rotate` 连续 2 次通过 (每次 1 次授权框, 维护者点按), static 不劣化 (本批修后中位 105 ms); 临时 AVD API 35 (`--grant`) static / `--rotate` / `--second-display` 仍全部通过, 场景 A / C 各连跑 5 次无宿主崩溃 (Q4); 内存门禁 S4a / S4h 仍 PASS; changelog v6.8.1 补一条 fix (10 种语言). 文件: `core/image/capture/ScreenCapturer.java`, 视定位结果可能还有 `runtime/api/Images.java`. 证据 E3. 实际 E3: 920e956171 (修复) / 6482db8c60 (检查脚本 `--still-page autojs6`) / 0af72c3c7d (changelog). 根因不在 AutoJs6 (附录 B Q13): 这台 HyperOS 上会话开始之后, scrcpy 4.x 这类 DisplayManager 镜像虚拟显示的建立 / 销毁 / 转屏时重建, 会让 AutoJs6 的 VirtualDisplay 永久收不到帧, 系统不发 onStop, 重建 ImageReader 与 resize 都无效; 全程没有 scrcpy 时 `--rotate` 通过, `adb shell screenrecord` (SurfaceFlinger 层显示) 不触发. 按 Q13 (a): 自愈后连续 2 次截图都没有新帧且默认显示亮着时, `ScreenCapturer` 结束会话 (释放投影, 不再返回缓存的旧帧), 参与者控制台写停帧提示 (新字符串 1 条 x 11, Node / Bun 执行同样), 当次 captureScreen 随即重新申请 (已授予 "投影媒体权限" 时无需确认; AutoJs6 在后台且没有悬浮窗权限时授权页被系统拦下, 与 6.8.0 的重新申请相同). 968e9f18 (修复包, PROJECT_MEDIA 经维护者同意临时 allow, scrcpy 开着, AutoJs6 主界面在前台): `device_capture_check.py --rotate --rotate-ms 24000 --still-page autojs6` 连续 2 次 PASS (每次 scrcpy 重建显示 2 次, 各在约 2.5 s 内判定停帧, 约 0.2 s 拿到新会话, 最慢一张 3083 / 3108 ms, 修前每张约 10 s 且返回旧帧), static 中位数 98 / 98 ms (不劣于 105 ms); 默认 12 s 窗口时回到竖屏后只剩 1 张帧 (判定需 3 张), 所以用 24 s. 只有 scrcpy 退出而不再重建的时序未在真机复测 (维护者不在, 走同一检测路径). 临时 AVD API 35 (`--grant`, 4 GB): static / `--rotate` / `--second-display` PASS (冷启动后头 3 分钟首轮 static / `--rotate` 超时, 复跑通过), 场景 A-D PASS (D p50 55.5 ms), A / C 各连跑 5 次 PASS, 无宿主崩溃, 无误判停帧; 内存门禁 S4a / S4h N / F 全 PASS (`docs/memory/evidence/gate-sdk_gphone64_x86_64-6640-capture-p5-20261112`); 单测 42 / 42 (ScreenCaptureLeaseTableTest 17 含新增停帧用例, ScreenCaptureMessagesTest 6, ScreenCaptureCompatibilityTest 7, RuntimeMediaStudioBridgeTest 3, StaticReferenceGuardTest 9); changelog v6.8.1 fix 1 条 x 10 语言, check_translations / generate_markdown --check 通过; 2026-11-12 capture-p5.
- [ ] P5.1 修后复测 (T11): 三台跑场景 A - D (C 需 Node 插件): 预期 A / B / C 授权框各 1 次, onStop 0 次, 全部截图成功; D 单参与者 p50 不比 P1 同机基线劣化超过 10%; 双参与者复制耗时记录到附录 D. 证据 E3.
- [ ] P5.2 不兼容与录屏的真机用例: 968e9f18 上显式 landscape 申请者另建会话 (授权框第 2 次, 日志原因正确), 录屏 + 截图并发 (读录制画面), isAsync 独占; 通知栏 "停止" 后两脚本下次截图各重新申请. 证据 E3.
- [ ] P5.3 ColorOS 覆盖: 63751f63 场景 A + D, ColorOS 对投影 / 前台服务的额外限制记录到附录 D. 证据 E3.
- [ ] P5.4 收口: 检查脚本输出与截图入库 `docs/screen-capture/evidence/`, 本文件全部勾选与附录 D / E 回填, changelog 校对 (合并同一功能的连续记录), EVALUATION.md 顶部加一行指向本文件; 装回原包核对 md5, 清理 AVD / 克隆 / 守护进程 / locks.

---

## 附录 A 消费者与接入点对照

| 消费者 | 现状 | 目标 | 阶段 |
| --- | --- | --- | --- |
| Rhino 脚本 (`Images.java`) | 每个 ScriptRuntime 一个 ScreenCapturer, 同脚本内合并申请 | 持租约; 第一个申请者建会话, 其余加入; 单参与者零拷贝, 多参与者复制 | P2.3 |
| `execScript` 子脚本 (`Engines.kt`) | 独立 ScreenCapturer, 与父脚本互相打断 | 子 runtime 的 Images 自然经注册表加入 (无需改 Engines) | P2.4 |
| Node / Bun 执行 (`NodeScreenCaptureSession.kt`) | 每次执行一个会话, 自己授权 | 持租约, 执行结束关租约; provider 自述更新 | P3.1 |
| Web getDisplayMedia (`RuntimeWebDisplayCapture.kt`) | 每个页面一个 NodeScreenCaptureSession | 页面持租约, 销毁时关闭 | P3.2 |
| MCP / 3-Stove Agent 回退 (`NodeBridgeScreenCapture.kt`) | 无障碍优先, 回退时该执行自己授权 | 回退时加入现有会话, 不弹第二次框; 无障碍优先不变 | P3.3 |
| 录屏 (`ScreenRecorder.kt`, `MediaRecordings.kt`, `RuntimeMediaStudioBridge.kt`) | 切脚本采集器的 Surface | 经会话取录制独占, 其他参与者读录制画面 | P3.4 |
| 异步帧流 (`isAsync: true`) | 单监听者 ScreenCapturer | 独占会话, 不与他人共享 | P3.5 |
| 设置 (`RunningKeys`, `fragment_preferences.xml`) | 请求延迟 + 捕获范围 | 加 "屏幕捕获会话共享" 开关 | P2.7 / P4.1 |

## 附录 B 待决事项与拍板结果

格式: 编号, 问题, 选项 (推荐项在前, 标出是否已先行), 影响的条目, 改选返工量, 拍板时点. 调度会话用选择题提问, 子会话不自行拍板; 不阻塞的按推荐项先行并登记.

- 已决 (2026-11-12 10:20, 维护者选: a, capture-p2 在 8fe9a7cae4 实施) Q1 默认参数的兼容判定 (T3): (a) 申请者未显式指定的项一律兼容 (`requestScreenCapture()` 无参 = 加入任何非独占会话; 显式 orientation / 宽高须与会话相同) (推荐, 批次 1 先行) / (b) 严格相等 (默认 auto 也要与会话相同: 两个无参申请者仍兼容, 但 "显式 landscape 建会话 + 无参加入" 会另建会话) / (c) 加入者一律接受会话参数 (显式参数也忽略, 只记日志) | 影响: P2.2, P2.5 | 改选返工: (b) 判定对象约 10 行 + 单测; (c) 约 20 行 + 文档一句 | 拍板时点: P3 前
- 已决 (2026-11-12 10:20, 维护者选: a, capture-p2 在 8fe9a7cae4 实施) Q2 旧参与者被抢占后是否限制重新申请 (T6): (a) 不限制, 每次 captureScreen 都重新申请 (与现状一致, D2 字面) (推荐, 批次 1 先行) / (b) 同一脚本被抢占 3 次后 captureScreen 抛出带说明的异常, 提示改参数或关闭共享 | 影响: P2.5 | 改选返工: (b) 约 15 行 + 1 条字符串 x 11 + 文档一句 | 拍板时点: P3 前, 不阻塞
- 已决 (2026-11-12 10:20, 维护者选: a, capture-p2 在 8fe9a7cae4 实施; 实测 `ImageWrapper(runtime, Image)` 构造时本就复制像素, 多参与者只需在会话帧锁内完成 "取帧 + 包装", 无额外复制) Q3 多参与者时的复制产物形态 (T4): (a) 复制到 Bitmap 包装的 ImageWrapper (与 `images.read` 同形态, 约 10 MB, 可直接给 findImage / OCR) (推荐, 批次 1 先行) / (b) 复制到新的 Image 缓冲 (与零拷贝路径相同的 ImageWrapper 类型, 需要 ImageWriter 或自管缓冲) | 影响: P2.3 | 改选返工: (b) 约 60 行 + 复测 | 拍板时点: P3 前, 不阻塞

- 已决 (2026-11-12, 维护者选: a, capture-p2 在 8fe9a7cae4 实施, AVD 场景 A 连跑 5 次无宿主崩溃) Q4 修前 "系统停投影时关闭 ImageReader 与脚本线程拷贝帧" 竞态 (1.3 节修前缺陷 (1), 宿主 SIGSEGV) 的处置 (capture-p1 2026-11-12 登记): (a) 由 P2 的会话一并解决: 会话 release (含系统 onStop 触发的) 与 "取帧 + 包装" 用同一把会话截图锁 (或等进行中的拷贝结束再关 ImageReader), P2.3 / P2.5 验收加 "AVD 场景 A 连跑 5 次无宿主崩溃 (检查脚本报 host crashed 即失败)", P5.1 真机同样计入 (推荐; 已通知 capture-p2, 其实施即先行) / (b) 另立条目先在 6.8.0 现有 `ScreenCapturer` / `Images` 路径上加锁修复, 再做会话抽取 / (c) 不单独处理, 只靠共享会话减少抢占 | 影响: P2.1, P2.3, P2.5, P5.1 | 改选返工: (b) 约 30 行 + 一轮 AVD 复测, 与 P2.1 的抽取冲突需合并; (c) 无代码, 但 D2 不兼容路径与通知栏 "停止" 仍可能崩溃 | 拍板时点: P2.3 前, 不阻塞
- 已决 (2026-11-12, 维护者选: b, 非推荐项; XQ-AT72 结果保留, 另在 XQ-DQ72 补跑 A, B, D (+ C)) Q5 P1.3 对照机 (capture-p1 2026-11-12 登记): XQ-DQ72 (Android 13) 11-12 不在线, 调度备忘改用 XQ-AT72 (QV710AF65F, Android 12, API 31) 跑场景 A, B, D (+ C, 已装 Node 插件) (推荐, 已先行) / (b) 等 XQ-DQ72 连上再跑 Android 13 | 影响: P1.3, P5.1 (修后同机复测) | 改选返工: (b) 维护者连机后约 30 分钟 (含 4 x 3 次授权框点按) | 拍板时点: P5 前
- 已决 (2026-11-12 10:23, 维护者选: a, 与 6.8.0 相同, capture-p2 在 8fe9a7cae4 实施) Q6 异步独占会话会被旧参与者的自动重新申请抢回 (T6 / T8, D2 / D4; capture-p2 登记): isAsync 申请替换旧会话后, 旧参与者下一次 captureScreen 按 6.8.0 的做法自动重新申请, 遇独占会话按 D2 再建会话, 异步会话随即被停, 帧流中断 (AVD 两轮: 异步参与者 3 s 内 19 帧 / 0 帧) | 选项: (a) 保持 D2 字面, 后来者胜, 与 6.8.0 相同 (推荐, 已先行) / (b) 自动重新申请遇独占会话时不抢占, captureScreen 抛出 "异步帧流独占中" 的错误, 直到独占会话结束 / (c) 自动重新申请遇独占会话时等待其结束 (captureScreen 阻塞) | 影响: P2.5, P3.5 | 改选返工: (b) / (c) 约 30 - 50 行 (表的申请加 "不抢占独占会话" 选项, Images 自动重新申请时传入) + 2 个单测, (b) 另加 1 条字符串 x 11 | 拍板时点: P3.5 前, 不阻塞
- 已决 (2026-11-12 10:23, 维护者选: a, capture-p2 在 8fe9a7cae4 实施) Q7 被替换后自动重新申请用什么参数 (T6; capture-p2 登记): 6.8.0 在没有有效授权时 captureScreen 以默认参数重新申请 | 选项: (a) 默认参数 (推荐, 已先行; 按 Q1 (a) 旧参与者加入替换它的新会话, 不再乒乓; 代价是原先显式 landscape / 尺寸的参与者改用新会话的参数) / (b) 沿用该参与者上次的参数 (与新会话不兼容时会再次替换, 两者乒乓, 每轮一次授权框) | 影响: P2.5 | 改选返工: (b) 约 10 行 + 1 个设备用例 | 拍板时点: P3 前, 不阻塞
- 已决 (2026-11-12 11:22, 维护者选: a, 保持 8d27a89d4d 的实现) Q8 Node / Bun 的 `requireExistingPermission: true` 的含义 (T10; capture-p3 登记): 6.8.0 为 "本执行已有授权", 本执行没有就报 SecurityException; P3 起加入其他脚本的活动兼容会话 (不弹框, 只做 T3 第 (1) 步, 不等进行中的授权, 不加入 isAsync 会话, 共享关闭时同以前一样报错) | 选项: (a) 加入活动兼容会话 (推荐, 8d27a89d4d 已先行; 与 "已有会话不再弹第二次框" 一致, AVD 探针: 脚本持会话时加入后截 5 张, 脚本退出后再要求报 permission-denied) / (b) 保持 6.8.0 含义, 只认本执行自己的租约 | 影响: P3.1, P4.3 (文档) | 改选返工: (b) 删 `NodeScreenCaptureSession.request` 里的 join 分支约 5 行, AVD 探针改判 | 拍板时点: P4 前, 不阻塞
- 已决 (2026-11-12 11:22, 维护者选: a, P4.2 一并转发到 Node 执行的控制台, 网页仍只写 logcat) Q9 Node / Bun 执行与网页遇到不兼容而另建会话 (D2) 或会话被替换时的提示 (T6; capture-p3 登记): P3 只写 logcat (tag ScreenCaptureSessions), 不进 AutoJs6 控制台; Rhino 脚本按 T6 控制台与 logcat 都写 | 选项: (a) P4.2 做 "另建会话原因 / 会话被替换" 控制台文案 (附录 F) 时一并转发到 Node 执行的控制台 (`NodeBridgeProtocol` 已有执行控制台, 约 10 行), 网页仍只写 logcat (推荐, P3 不改) / (b) 维持只写 logcat / (c) 另开小卡立即补 | 影响: P4.2 | 改选返工: (b) 无; (c) 约 10 行 + 一轮 AVD 场景 C | 拍板时点: P4 前, 不阻塞
- 已决 (2026-11-12 12:33, 维护者选: a, 另立条目 P5.0 修转屏卡顿, P2.1 保持已勾) Q10 968e9f18 (HyperOS, Android 15) 上 `device_capture_check.py --rotate` 失败 (P2.1; capture-p3 登记): 转屏瞬间有一次 captureScreen 约 10.1 s 后返回转屏前的旧帧; logcat 显示 VirtualDisplay 已改为新尺寸, 但 `ScreenCapturer.capture` 每轮 1.2 s 内拿不到新帧, 250 ms 自愈与超时后的刷新每次都重建 ImageReader 并 setSurface, `Images.captureScreen` 重试约 8 轮后回退到缓存帧; P2 之前的修前包 (94d64ca169, 552810d6) 同机同样失败 (10154 ms), AVD 上通过, 属既有问题, 不是本路线图引入 | 选项: (a) P2.1 按 "抽取前后等价" 勾选, 转屏卡顿另立条目处理 (本路线图在 P5 前加一条, 或交给新主题; 方向: 尺寸未变时自愈不重建 ImageReader, 真机放宽首帧等待, 拿不到新帧时不回退旧帧而返回 null 或报错) (推荐, 已先行: P2.1 已勾) / (b) P2.1 退回 [~], 在 P3 / P4 之间加修复条目, 修好后再勾 / (c) 记为已知限制, 只在文档说明 | 影响: P2.1, P5.1 (真机 `--rotate` 复测) | 改选返工: (b) P2.1 改回 [~], 修复工作量未估 (需真机定位, 每轮约 2 次授权框); (c) P4 文档一句 | 拍板时点: P5 前, 不阻塞
- 已决 (2026-11-12 14:39, 维护者选: a, 保持现状, participants() 为方法) Q11 Rhino 中 getScreenCaptureOptions 新增的参与者数是方法 participants() 而不是属性: T10 写的是 "返回对象增加 shared 与 participants"; Rhino 返回 Java 记录 ScreenCapturer.Options, 已有的 width() / height() / orientation() / density() / isAsync() 都是方法. 新增记录分量 isShared 经 Rhino 的 bean 规则同时提供属性 shared 与方法 isShared(), participants 只有 participants(); Node / Bun 返回普通对象, 键为 shared 与 participants (都是属性) | 选项: (a) 保持现状, 与记录的其他成员一致 (推荐, 已先行; 文档站 image.md, d.ts 与 changelog 已按此写) / (b) 再加 getParticipants(), 使 Rhino 的 opts.participants 读作数字 (多一个公开方法与 api-coverage 矩阵行) | 影响: P4.4 | 改选返工: (b) 约 10 行代码 + 单测断言 (记录的公开方法集合) + 文档 / d.ts 各一处 + 矩阵行, 两组关联仓库重跑生成 | 来源: capture-p4
- 已决 (2026-11-12 14:39, 维护者选: a, 另发小卡 capture-q12 现在补; 已完成: Node.js Runtime 549fc3f9, Bun Runtime a44ddc0, TypeScript-Declarations a3be02c, Ace bd08a67, 只本地) Q12 Node.js / Bun 插件仓库的声明里 images.getScreenCaptureOptions 的返回类型仍只有 width / height / orientation (AutoJs6-Plugin-NodeJs-Runtime docs/nodejs/types/autojs6-node/image.d.ts 与 AutoJs6-Plugin-Bun-Runtime app/src/main/assets/autojs6/host-client.d.mts, 经 TypeScript-Declarations 的 sync-runtime-declarations 同步到 TS 与 Ace), 宿主 9bab8ba3ae 起实际还返回 shared / participants (AVD 已验证); 不在 capture-p4 卡片的仓库范围内, 未改 | 选项: (a) 另发小卡: 改 Node 与 Bun 两个插件的类型, 同步 TS / Ace, 各仓库本地提交 (推荐, 约 30 分钟, 不需设备) / (b) 等两个插件下次发版时顺带改 | 影响: P4.4 (Node / Bun 脚本的补全与类型检查), 不影响运行 | 改选返工: 无 | 来源: capture-p4
- 已决 (2026-11-12 15:4x, 维护者在 capture-p5 会话里选: a, 检测停帧并结束会话; 920e956171 实施) Q13 P5.0 转屏卡顿的根因不在 AutoJs6: 平板 968e9f18 (HyperOS) 上, 会话开始之后只要有其他镜像 / 投屏虚拟显示建立或销毁 (维护者远程用的 scrcpy 4.1 启动 / 退出 / 转屏时重建自己的显示, 或另一个投影), AutoJs6 的 VirtualDisplay 就永久收不到帧, 系统不发 onStop, 重建 ImageReader 与 resize 都无效; 全程没有 scrcpy 时 --rotate 通过 (85 张, 最慢 354 ms). 现状是每次截图卡约 10 s 后静默返回旧帧 | 选项: (a) 检测停帧并结束会话: 自愈后连续 2 个 1.2 s 预算没有任何新帧 (默认显示亮屏时) 即按系统停止投影处理, 各参与者下次截图重新申请 (开了投影媒体权限则自动通过), 控制台写明原因, 不再返回旧帧 (推荐) / (b) 不改代码, 记为已知限制 / (c) 只停止返回旧帧, 改为抛出说明原因的错误, 不自动重新申请 | 影响: P5.0, P5.1 (平板复测须在维护者 scrcpy 不启停的条件下进行) | 改选返工: (b) 撤回代码与 changelog 条目; (c) 去掉自动重新申请约 10 行 | 来源: capture-p5 (诊断记录在共享笔记 capture-p5.md)

拍板结果回填在此, 格式: `- 已决 (YYYY-MM-DD HH:MM, 维护者选: ...) Qn ...`.

## 附录 C 证据等级

| 等级 | 含义 |
| --- | --- |
| E0 | 代码已提交, 编译通过 |
| E1 | E0 + JVM 单测通过 |
| E2 | E1 + AVD 冒烟通过 (记录 API level) |
| E3 | E2 + 真机冒烟通过 (记录机型) |

## 附录 D 设备矩阵与基线 (P1 / P5 回填)

| 设备 | 系统 | 用途 | 原包 versionCode / md5 | 修前基线 (P1) | 修后 (P5) |
| --- | --- | --- | --- | --- | --- |
| 小米平板 968e9f18 (23046RP50C, 2880 x 1800) | Android 15 (API 35, MIUI; adb install 不弹确认) | Android 14+ 主力: 场景 A - D, 不兼容 / 录屏 / 异步用例 | 6551 (debuggable), md5 eb5cfead (11-12 pull 核对, 测后装回一致); Node 插件 340 | 2026-11-12 修前包 6640 (arm64 552810d6): A 授权 2 / onStop 0 / 旧帧 31, B 2 / 0 / 29, C 2 / 0 / 5 (Node 10 / 10), 先到者无 onStop 但收不到帧 (每张约 10 s 的旧帧); D p50 93.6 ms / p95 101.4 ms (PCY ta) | |
| Sony XQ-DQ72 (QV770340J7, 1096 x 2560) | Android 13 (API 33; 11-12 经远程 adb 服务器 100.107.160.16:5037) | Android 14 以下对照: 场景 A, B, D (Q5 (b) 补跑, 含 C) | 6640 release (非 debuggable), md5 d693d68b (11-12 pull 核对, 测后装回一致); Node 插件 376; PROJECT_MEDIA 原为 allow (授权自动通过) | 2026-11-12 修前包 6640 (arm64 552810d6): A 授权 3 / onStop 1, 脚本 2 为 0 / 10; B 2 次都宿主 SIGSEGV (Q4); C 4 / 4, Node 0 / 10; D p50 79.4 ms / p95 84.4 ms (PCY ta) | |
| Sony XQ-AT72 (QV710AF65F, 1096 x 2560) | Android 12 (API 31) | 备选 (XQ-DQ72 被占时); P1.3 实际用机 (11-12 XQ-DQ72 不在线, Q5) | 6641 (debuggable), md5 fe59a68e (11-12 pull 核对, 测后装回一致); Node 插件 376 | 2026-11-12 修前包 6640 (arm64 552810d6): A 授权 3 / onStop 1, 脚本 2 为 0 / 10; B 4 / 2, 子脚本 0 / 10; C 3 / 2, Node 0 / 10; D p50 90.2 ms / p95 92.9 ms (PCY ta) | |
| OnePlus 63751f63 (OPD2413) | Android 15 (API 35, ColorOS) | P5 ColorOS 覆盖: 场景 A + D | 待记录 (md5 2603aa37, chime-p5 2026-11-07) | | |
| 临时 AVD API 35 (x86_64, google_apis, `--grant`) | Android 15 | P1.1 脚本自检, P2 / P3 自动化冒烟, P2.6 内存门禁; 每个子会话自建自删 | - | 2026-11-12 capture_p1_api35 (修前包 6640, md5 be6b6b5a): A 授权 4 / onStop 3, B 4 / 3, C 2 - 4 / 1 - 3 (Node 2.2.0 debug), D p50 36.0 ms / p95 85.4 ms (PCY ta); A 4 次中 1 次宿主 SIGSEGV (Q4) | |

设备占用登记: `D:/idea-projects/locks.md` (与 `local_8ab23cdc` 笔记目录的 `locks.md` 两处都查). 真机授权框由维护者点按.

## 附录 E 文件地图 (计划, 阶段完成后回填实际路径)

| 阶段 | 新增 | 修改 |
| --- | --- | --- |
| P1 | `tools/screen-capture/device_shared_capture_check.py`, `tools/screen-capture/shared_capture_probe_*.js` | 本文件 (1.3 节, 附录 D) |
| P2 | 计划: `core/image/capture/ScreenCaptureSession.kt`, `core/image/capture/ScreenCaptureSessions.kt`, `core/image/capture/ScreenCaptureLease.kt`, `core/image/capture/ScreenCaptureCompatibility.kt`, 测试 `core/image/capture/ScreenCaptureCompatibilityTest.kt` / `ScreenCaptureLeaseTableTest.kt`, 门禁场景脚本 (tools/memory 现有写法). 实际 (8fe9a7cae4 / 31f9db7fe2): 以上 5 个源文件另加 `core/image/capture/ScreenCaptureLeaseTable.kt` (纯逻辑表), 2 个测试类, 证据 `docs/memory/evidence/gate-sdk_gphone64_x86_64-6640-capture-p2-20261112.md` / `.json` | 计划: `core/image/capture/ScreenCapturer.java`, `runtime/api/Images.java`, `runtime/api/modules/images/Images.kt` (getScreenCaptureOptions 字段), `core/pref/keys/RunningKeys.kt`, `res/values/strings_donottranslate.xml`, `app/src/test/resources/memory/static-reference-whitelist.txt`, `docs/memory/ROADMAP.md` (S4c), `docs/settings/inventory.md` / `defaults.md` / baseline. 实际: `core/image/capture/ScreenCapturer.java`, `runtime/api/Images.java`, `core/pref/keys/RunningKeys.kt`, `res/values/strings_donottranslate.xml`, `runtime/memory/MemoryDiagnosticsCore.kt`, `runtime/memory/StaticRegistries.kt`, 测试 `core/pref/SettingsDomainsTest.kt` / `runtime/memory/MemoryDiagnosticsCoreTest.kt`, `app/src/test/resources/memory/static-reference-whitelist.txt`, 门禁 `androidTest/.../memory/RuntimeLeakGateDeviceTest.kt` / `memory/scenarios/GateScenarios.kt` / `tools/memory/run_gate.py`, `docs/memory/ROADMAP.md` (S4h), `docs/settings/inventory.md` / `defaults.md`, `tools/settings/classification.json`, `.changelog/lang_*.json` x 10 + `translation_baseline.json` + 生成的 Markdown; `runtime/api/modules/images/Images.kt` (getScreenCaptureOptions 字段) 未改, 留 P4.3 |
| P3 | 计划: -. 实际 (8d27a89d4d / aecbb007c4): 证据 `docs/memory/evidence/gate-sdk_gphone64_x86_64-6640-capture-p3-20261112.md` / `.json` (S4a / S4h), `docs/memory-phase2/evidence/gate-sdk_gphone64_x86_64-6640-capture-p3-20261112.md` / `.json` (ND8) | 计划: `engine/NodeScreenCaptureSession.kt`, `engine/NodeBridgeProviderRegistry.kt`, `engine/RuntimeWebDisplayCapture.kt`, `engine/NodeBridgeScreenCapture.kt`, `core/record/ScreenRecorder.kt`, `core/record/RecordingFrames.kt`, `runtime/api/modules/mediastudio/MediaRecordings.kt`, `engine/RuntimeMediaStudioBridge.kt`, 测试 `engine/RuntimeMediaStudioBridgeTest.kt`, 本文件. 实际: `engine/NodeScreenCaptureSession.kt`, `engine/NodeBridgeProtocol.kt`, `engine/NodeBridgeProviderRegistry.kt`, `engine/NodeBridgeScreenCapture.kt`, `engine/RuntimeWebDisplayCapture.kt`, `engine/RuntimeMediaStudioBridge.kt`, `runtime/api/modules/mediastudio/MediaRecordings.kt`, `core/plugin/mediastudio/MediaStudioRecordingOptions.kt`, `core/image/capture/ScreenCaptureSession.kt` / `ScreenCaptureSessions.kt` / `ScreenCaptureLeaseTable.kt` / `ScreenCapturer.java`, `runtime/api/Images.java`, 测试 `engine/RuntimeMediaStudioBridgeTest.kt` / `core/image/capture/ScreenCaptureLeaseTableTest.kt`, `.changelog/lang_*.json` x 10 + `translation_baseline.json` + 生成的 Markdown, 本文件; `core/record/ScreenRecorder.kt` / `RecordingFrames.kt` 未改 (录制独占在会话的录制槽位里做) |
| P4 | - | `res/xml/fragment_preferences.xml`, `strings.xml` x 11, `.changelog/lang_*.json` x 10 + `translation_baseline.json` + 生成的 Markdown, `AutoJs6-Documentation/api/image.md` (+ 生成物, Offline Docs), `AutoJs6-TypeScript-Declarations/declarations/autojs6/aj6-int-images.d.ts` (+ Ace 同名文件与 LSP 聚合), 本文件 |
| P5 | `docs/screen-capture/evidence/*` | 本文件, `EVALUATION.md` (顶部指向), `.changelog` x 10 (校对; P5.0 补 fix 条目 + 生成的 Markdown), `core/image/capture/ScreenCapturer.java` (P5.0, 视定位可能还有 `runtime/api/Images.java`) |

## 附录 F 文案与 changelog 清单 (计划)

字符串 (资源名按 `name` 升序插入; 值以简体中文为源翻译到其余 10 种语言):

- P2.7: `key_screen_capture_sharing` (`strings_donottranslate.xml`).
- P4.2: `text_screen_capture_sharing` (标题 "屏幕捕获会话共享"), `summary_screen_capture_sharing` (摘要), `description_screen_capture_sharing` (`longClickPrompt` 说明: 共享范围, 不兼容时另建会话, 关闭后各自申请), `text_screen_capture_session_recording_busy` (录屏独占时的错误文案), 控制台日志文案 (另建会话原因, 会话被替换) 若走资源则同样 11 语言.
- P4.2 实际 (9bab8ba3ae, 14 条, 11 个目录, values-en 与默认相同): 上面 4 条, 另加 `text_screen_capture_session_separate` (另建会话提示, `%s` 为原因), 原因 8 条 `text_screen_capture_session_reason_async_request` / `_async_session` / `_private_session` / `_orientation` / `_size` / `_size_display` / `_scope` / `_sharing_disabled` (与 `ScreenCaptureCompatibility.Reason` 对应, 尺寸分显式与显示尺寸两种, 捕获范围用 "屏幕捕获范围" 设置项的选项名), `text_screen_capture_session_replaced` (会话被替换); `recording_busy` 的 `%s` 为录制方. 由 `core/image/capture/ScreenCaptureMessages.kt` 格式化, logcat 行保持英文 (`ScreenCaptureCompatibility.Notice.message`). 香港繁体用 "會話" (与 v6.8.1 的香港 changelog 一致), 台湾繁体用 "工作階段" / "共用".

changelog v6.8.1 (简体中文草稿, 子会话按实际行为定稿; 定稿见本节末 "实际"):

- fix: 多个脚本或引擎 (子脚本, Node / Bun 执行, Web 页面, MCP 回退路径) 并发截屏时相互打断并反复弹出屏幕捕获授权框的问题 _[`issue #551`](http://issues.autojs6.com/551)_
- improvement: 屏幕捕获会话在同一进程内共享, 已有授权时后续申请直接复用, 最后一个使用者退出后释放; 参数不兼容的申请者另建会话并在控制台说明原因 (设置 > 运行 > 屏幕捕获会话共享, 默认开启)
- improvement: images.getScreenCaptureOptions 返回值增加 shared 与 participants 字段

实际 (P2 8fe9a7cae4, P3 8d27a89d4d, P4.3 0b7fcecf30; 10 种语言同序): fix 1 条 (多个脚本或引擎同时截屏时相互打断并反复弹出授权窗口, 范围含子脚本, Node.js / Bun, 网页, MCP Server / 3-Stove Agent 回退, issue #551); improvement 3 条: (1) 屏幕捕获会话在 AutoJs6 进程内共享, 不兼容的申请者另建会话并在控制台说明原因, 原会话的使用者下次截图自动重新申请, requireExistingPermission 可加入兼容会话, 设置 > 脚本运行 > 屏幕捕获会话共享 (默认开启); (2) 共用会话时同一时刻只允许一个屏幕录制, 第二个报错并注明录制方 (LIMIT_EXCEEDED), 录制期间其他脚本截到录制中的画面; (3) images.getScreenCaptureOptions 的返回值增加 isShared 与 participants (Node.js / Bun 中为 shared 与 participants 属性). 文档站 changelog 另有 1 条 update (d6269f5, 10 语言).
