# 屏幕捕获会话共享路线图 (screen-capture)

更新日期: 2026-11-13 下午 (P6.1 / P6.2 完成; P6.3 / P6.4 的 QV710AF65F 部分完成, 6.6 节回填该机基线与目标, 968e9f18 待测; 证据 docs/screen-capture/evidence/P6-devices-20261113.md); 2026-11-13 (第二期立项: 截图吞吐优化, D5 - D8 / T16 - T25 / P6 - P9 共 17 条, 见第 6 节); 2026-11-13 (P5.1 / P5.4 完成, 路线图 P0 - P5 全部勾选; 证据 docs/screen-capture/evidence/P5-devices-20261112.md); 2026-11-12 夜 (P5.2 / P5.3 完成, 维护者新增 P5.5 截图服务通知的 "停止" 按钮并完成, 附录 B Q14 / Q15 已决, 附录 D / E 回填); 2026-11-12 晚 (P5.0 完成, 附录 B Q13 已决; P5.2 发现 HyperOS 另建会话时系统不停旧会话, 按 Q14 (a) 先行修复; P5.1 / P5.2 平板部分完成); 2026-11-12 (P2 / P3 完成并回填, 附录 B Q8 - Q10 已决, 按 Q10 新增 P5.0 转屏卡顿修复); 2026-11-07 (立项: 评估文档 EVALUATION.md 的决策 D1-D4 迁入第 2 节, 派生决策 T1-T15, 阶段 P0-P5 共 27 条; P0.1 评估 9e0d869ba6)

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
- [x] P5.1 修后复测 (T11): 三台跑场景 A - D (C 需 Node 插件): 预期 A / B / C 授权框各 1 次, onStop 0 次, 全部截图成功; D 单参与者 p50 不比 P1 同机基线劣化超过 10%; 双参与者复制耗时记录到附录 D. 证据 E3. 进度 (2026-11-12 capture-p5, 未勾): 968e9f18 (P5.1 包 = 0af72c3c7d 同树的克隆 debug 6640, arm64 ca297285; PROJECT_MEDIA 经维护者同意临时 allow; Node 插件 340) `device_shared_capture_check.py --expect after --baseline-p50 93.6`: A / B / C PASS (授权 1, onStop 0, 旧帧 0, 失败 0; 双参与者复制耗时 p50 326 / 326 / 326 ms, max 577 / 428 / 418 ms), D p50 93.5 / p95 101.3 / max 106.8 ms (基线 93.6, 不劣化), 无宿主崩溃; Q14 修复后的包 (q14b) 复跑 A - D 仍 PASS (D p50 94.5). XQ-AT72 (被 feedback-680-p14 占用) 与 XQ-DQ72 (远程 adb 不在线) 待补. 完成 (2026-11-13, capture-p5): XQ-AT72 (P5.5 包, 4ec495e09e 同树 arm64 af66949f; PROJECT_MEDIA 经维护者同意临时 allow): A / B / C PASS (授权 1, onStop 0, 旧帧 0, 失败 0, 双参与者 ms p50 118 / 120 / 119), D PASS p50 87.5 / p95 91.8 ms (基线 90.2; 首轮跑到中途手机锁屏, PCY fg/bg 测得 284.5 ms, 作废, 维护者解锁后重跑). XQ-DQ72 (同一包, 经远程 adb, 链路约 17 KB/s, 包分 4 MB 块推送; PROJECT_MEDIA 原为 allow): D PASS p50 82.4 / p95 88.3 ms (基线 79.4, +3.8%), B PASS (授权 1, 父 40 / 40, 子 10 / 10, 修前两次宿主 SIGSEGV 不再出现), A / C 首轮授权 2 (检查脚本经慢链路启动第二参与者晚约 30 s, 第一参与者 40 张已截完并释放会话, 两者没有重叠; 截图全部成功), 用第一参与者截 240 张的临时副本补跑 A / C PASS (授权 1, onStop 0, 旧帧 0). 三台均无宿主崩溃, 未见 ART JIT 问题; 双参与者复制耗时记入附录 D. 证据 `docs/screen-capture/evidence/P5-devices-20261112.md`.
- [x] P5.2 不兼容与录屏的真机用例: 968e9f18 上显式 landscape 申请者另建会话 (授权框第 2 次, 日志原因正确), 录屏 + 截图并发 (读录制画面), isAsync 独占; 通知栏 "停止" 后两脚本下次截图各重新申请. 证据 E3. 进度 (2026-11-12 capture-p5, 未勾): 首轮 (P5.1 包) 发现 HyperOS 上 D2 另建会话时系统不停掉旧投影 (AOSP 会停), 旧的异步会话继续出帧 (Y 失败), 旧参与者收不到 "被替换" 提示 (E / F 失败) -> 附录 B Q14 (a) 先行修复; 修复过程中另修了两处: 异步帧拷贝与会话释放并发时宿主 SIGSEGV (Q4 同类竞态, 异步路径原来不走帧锁, 现在在截图器的两把锁内拷贝, 锁外派发), 参与者在停止处理之前就重新申请时替换提示丢失 (租约关闭时先处理会话停止; Node 执行未关闭即输出提示, 每次截图前核对租约有效). E3: 1b54bd7ecc (修复, ScreenCaptureLeaseTableTest 20 例), 04cfa1c6bf (`tools/screen-capture/device_capture_cases_check.py` + `cases_probe_rhino.js`: R 录屏 + 截图并发, Y / Y2 isAsync 独占的两种先后, S 通知栏 "停止"), 6f13214153 (changelog fix 1 条 x 10 语言). 968e9f18 (q14c 包, arm64 6a8508a4): landscape 另建会话 `device_capture_notice_check.py --locale zh-CN` E / F 两轮 PASS (授权框各 2 次, 另建会话原因与替换提示各 1 次, Node 无多余失败), R PASS (录制中第二参与者截图全部成功, 第二个 video.record 报 LIMIT_EXCEEDED), Y / Y2 PASS (异步与默认申请互相另建会话, 被替换方停止并收到原因), 无宿主崩溃. 临时 AVD API 35 (`--grant`, q14c x86_64 ff731854): E / F 3 / 3 PASS, 场景 C PASS, 内存门禁 S4a / S4h N / F 全 PASS (`docs/memory/evidence/gate-sdk_gphone64_x86_64-6640-capture-p5-q14-20261112`), 无宿主崩溃; q14b 包 Y / Y2 2 / 2 PASS, 场景 A - D PASS; 单测 339 / 339 (capture.*, engine.*, StaticReferenceGuardTest). 剩 S (通知栏 "停止", 需维护者点按). 完成 (2026-11-12 22:05, capture-p5): 场景 S 在 968e9f18 上用 P5.5 新加的 "屏幕捕获器前台服务" 通知 "停止" 按钮 PASS (4ec495e09e 同树 arm64 af66949f; 授权 2: 停止前 1, 停止后重新申请 1, PROJECT_MEDIA 临时 allow 自动通过; 两脚本各停止 1 次, 控制台各 1 条 "屏幕捕获已从通知栏停止, 下次截图时将重新申请", 约 0.5 s 后新会话打开并再次共享, 停止后各 5 张全部成功, 无宿主崩溃). 系统自带的停止入口不可用: HyperOS (968e9f18) 的通知栏, 控制中心与状态栏都没有停止屏幕捕获投影的入口 (SystemUI CastController 记着投影但界面不露出), 两次各等 10 分钟超时; ColorOS (63751f63) 有系统通知 "Recording your screen..." (没有按钮, 点通知本身管理), 但投影期间经 scrcpy 下拉的通知栏整屏为黑, 远程无法点按, 超时. 因此维护者要求新增 P5.5.
- [x] P5.3 ColorOS 覆盖: 63751f63 场景 A + D, ColorOS 对投影 / 前台服务的额外限制记录到附录 D. 证据 E3. 完成 (2026-11-12 19:2x, capture-p5): 63751f63 (OPD2413, ColorOS 15.0.1.801; HEAD 6f13214153 同树 arm64 c434d30c; PROJECT_MEDIA 经维护者同意临时 allow, 测后改回 default): A PASS (授权 1, onStop 0, 旧帧 0, 40 / 40 + 10 / 10, 双参与者 ms p50 124 max 519), D PASS p50 110.6 / p95 114.6 / max 119.8 ms (PCY ta; 本机无 P1 基线), 无宿主崩溃; 原包 6640 debug (md5 2603aa37) 装回一致. ColorOS 的限制见附录 D.
- [x] P5.5 截图服务通知的 "停止" 按钮 (维护者 2026-11-12 19:4x 在 capture-p5 会话里提出, 附录 B Q15 三项都取推荐项): "屏幕捕获器前台服务" 通知加 "停止" 按钮 (复用 `text_stop`), 点按后在工作线程上结束全部屏幕捕获会话, 与系统停止投影 (T5) 同一路径: 参与者得知停止 (不算被替换), 控制台各 1 条提示 (新字符串 `text_screen_capture_session_stopped_by_user` x 11, Node / Bun 执行同样), 下一次截图重新申请; 进行中的授权请求不受影响; 没有会话时 (通知比会话存活得久) 服务自行停止. 证据 E3: 4ec495e09e (代码, 字符串, 单测: ScreenCaptureLeaseTableTest 21 含 theStopOfTheNotificationEndsEverySessionLikeASystemStop, ScreenCaptureMessagesTest 6; capture.* / engine.* / StaticReferenceGuardTest 347 / 347), 2515c9ef5b (changelog v6.8.1 feature 1 条 x 10 语言), 文档站 d821c0a (image.md 共享一节加一条, 文档站 changelog 10 语言) / b654d08 (重新生成, versionCode 207), Offline Docs bdc54ad (VERSION_BUILD 283); 968e9f18 场景 S PASS (见 P5.2), 通知的按钮经 dumpsys 核对为 actions [0] "停止"; 2026-11-12 capture-p5.
- [x] P5.4 收口: 检查脚本输出与截图入库 `docs/screen-capture/evidence/`, 本文件全部勾选与附录 D / E 回填, changelog 校对 (合并同一功能的连续记录), EVALUATION.md 顶部加一行指向本文件; 装回原包核对 md5, 清理 AVD / 克隆 / 守护进程 / locks. 完成 (2026-11-13, capture-p5): 证据 `docs/screen-capture/evidence/P5-devices-20261112.md` (各设备运行的 PASS / FAIL 行; 截图未入库, 检查脚本不产出截图), 内存门禁证据在 `docs/memory/evidence/` (capture-p5 两份); 本文件 P5 全部勾选, 附录 D / E 回填; changelog 校对: v6.8.1 截屏相关条目 (feature "屏幕捕获范围" 与 "停止" 按钮, fix #551 会话共享 / P5.0 停帧 / Q14 异步崩溃, improvement 会话共享 / 录屏数量 / isShared) 各自是不同的变化, 无可合并的连续记录, 10 种语言顺序一致 (check_translations, generate_markdown --check 通过); EVALUATION.md 顶部指向本文件; 四台真机装回原包 md5 一致 (968e9f18 eb5cfead, 63751f63 2603aa37, XQ-AT72 fe59a68e, XQ-DQ72 d693d68b), PROJECT_MEDIA 还原 (ignore / default / default / allow 未改); 两个临时 AVD 已删, 克隆与守护进程按会话清理规则处理.

---

## 6. 第二期: 截图吞吐优化 (2026-11-13 立项, 全部进 6.8.1)

第一期 (P0 - P5) 让多个参与者共用一次授权, 截图串行在会话帧锁上. 第二期只处理耗时与吞吐, 不改兼容判定, 租约表, 授权流程与脚本 API 签名. 调研笔记: `D:/idea-projects/.claude/boards/notes/screen-capture/research-01-frame-path.md`; 任务说明与选择题结果: 同目录 `brief.md`. 编号接着第一期: 固定决策 D5 起, 派生决策 T16 起, 阶段 P6 起, 待决 Q16 起.

### 6.1 现状 (基线 `master@50f45c62dc`, 第一期末提交 `f6729e67de` 已在其中)

- 锁: `ScreenCaptureSession.capture(reader)` 在 `engine.frameLock` 内完成 "`ScreenCapturer.capture()` 取帧 + reader 复制" 整段 (ScreenCaptureSession.kt:122). 同一把锁还用于 release / onStop 关闭缓冲区, 录屏切换 Surface 与异步帧回调 (附录 B Q4 (a) 的修复).
- 等新帧: 同步模式每次截图都先清掉 "有新帧" 标记再等回调 (ScreenCapturer.java `acquireLatestImage`, 6.7.0 的 `2a9025fc4a` 引入), 60 ms 一个等待片; 250 ms (`EARLY_HEALING_AT_MS`) 仍无帧就自愈: 关闭并重建 ImageReader + resize + setSurface, 逼系统重新出一帧; 总预算 1200 ms. 静止画面每次截图必走这条路.
- 复制: `ImageWrapper.toBitmap` createBitmap + copyPixelsFromBuffer, 行填充不为零时再整幅裁剪一次; 一帧约 11 MB (1096 x 2560) 至 21 MB (2880 x 1800). 每个参与者各拿一份 (附录 B Q3 (a)), 帧不共享.
- 已有数字 (证据 `evidence/P5-devices-20261112.md`): 场景 A / B / C (两个参与者各自 500 ms 间隔, 画面静止) 单张 p50 平板 326 ms, XQ-AT72 118 - 120 ms; 场景 D (单参与者, 转圈进度条持续出帧) p50 82.4 - 93.5 ms. 平板的 326 ms 三个场景完全相同, 是 "250 ms + 自愈" 的固定超时, 不是锁竞争.
- 缺的数据: 分段占比 (锁等待 / 等新帧 / 自愈 / 复制 / 包装); 不带间隔的并发吞吐 (2 / 4 个参与者); XQ-AT72 静止画面为什么是约 120 ms. 由 P6 补齐.

### 6.2 固定决策 (2026-11-13 维护者拍板, 四项均取推荐项, 不再重新讨论)

| 编号 | 事项 | 决定 |
| --- | --- | --- |
| D5 | 范围 | 四步都做: 分段基线 -> 静止画面免等 -> 帧共享 (等帧挪到锁外, 一帧只从 ImageReader 复制一次) -> 复制优化. 每步以实测收益验收; 基线显示某一步针对的分段占单张耗时不足 10% 时, 记下数据后跳过该步 (条目标 `[-]` 并写明数字). 代码条目串行 |
| D6 | 静止画面的帧语义 | 没有新帧时只等一个短宽限 (约 2 个 vsync), 仍无新帧就返回最新一帧的副本; 宽限内到来的帧照常取到. 不加脚本选项或设置项 |
| D7 | 版本 | 进 6.8.1, changelog 写在 v6.8.1 已有的截图条目旁 |
| D8 | 测试授权 | 性能基线与复测时, 子会话在测试机上临时 `appops set org.autojs.autojs6 PROJECT_MEDIA allow`, 测完恢复原值; 收口 (P9.3) 留一轮由维护者点按授权框, 核对 "授权 1 次" |

### 6.3 派生技术决策 (可在推翻点之前推翻)

| 编号 | 决策 | 推翻点 |
| --- | --- | --- |
| T16 | 度量口径: 吞吐场景 T = {静止画面, 持续出帧} x {1, 2, 4 个 Rhino 参与者} 加一档 "1 Rhino + 1 Node", 每个参与者预热 20 张后不带间隔连续截 100 张; 指标为每参与者单张 p50 / p95, 全体合计张每秒, 各分段的 p50 占比. 设备: 平板 968e9f18 (API 35), XQ-AT72 QV710AF65F (API 31), 临时 AVD API 35 (软件渲染, 只看相对变化与崩溃回归) | P6.2 前 |
| T17 | 宽限取值: 2 个刷新周期, 按默认显示的刷新率计算, 钳制在 20 - 50 ms; 宽限内有新帧回调就取新帧, 否则返回最新帧的副本 | P7.1 前 |
| T18 | 探活 (保留附录 B Q13 (a) 的语义): 免等之后 "自愈后仍无帧回调" 不再自然发生, 改为: 有参与者截图且距上一帧到达超过 1000 ms 时, 强制刷新一次 (每 1000 ms 至多一次, 不阻塞返回缓存帧的那次截图); 连续 2 次强制刷新后各 1200 ms 内都没有帧回调且默认显示亮屏, 按 Q13 结束会话. 显示已死时参与者最多在约 3.5 s 内拿到旧帧, 之后得到与第一期相同的结束提示 | P7.2 前 |
| T19 | 缓存失效: 尺寸或方向变化, 自愈重建 ImageReader, 录屏 Surface 切换与恢复, 默认显示亮灭变化之后, 缓存的最新帧作废, 下一次截图必须等真正的新帧 (沿用现有 1200 ms 预算与自愈). 转屏检查 (`device_capture_check.py` static / `--rotate` / `--second-display`) 结果不得变化 | P7.3 前 |
| T20 | 帧槽所有权: 会话持有最新一帧的只读副本与帧序号; 参与者拿到的仍是各自可回收的 Bitmap (Q3 (a) 延续, 不引入引用计数或写时复制). 单参与者不得因帧槽多出一次整幅复制 (实现自选: 例如按帧序号复用该参与者上一张的包装, 或第二个消费者要同一序号时才填帧槽), 以 "场景 D p50 不超过基线的 1.1 倍" 验收 | P7.1 前 |
| T21 | 锁划分: 帧锁只保护 ImageReader 的 acquire / 读取 / 关闭与 Surface 切换; 等新帧在锁外按帧序号等待; release 与 onStop 关闭缓冲区仍与任何对 Image 缓冲的读取互斥 (Q4 (a)); 帧槽 Bitmap 另设读写保护, 回收前等读者结束. 验收含 "场景 A 连跑 5 次无宿主崩溃" | P8.1 前 |
| T22 | 内存: 帧槽在会话最后一个租约关闭时释放; 没有任何参与者截图超过 5 s 时也释放 (之后第一次截图走等新帧与自愈). 内存门禁 S4a / S4h 仍须 PASS | P8.3 前 |
| T23 | 初始目标 (P6.4 按基线校准, 不现实的登记待决): (1) 静止画面单参与者 p50 不超过 "持续出帧单参与者 p50 + 50 ms"; (2) 持续出帧单参与者 p50 不超过基线的 1.1 倍; (3) 2 个参与者时每参与者 p50 不超过同条件单参与者的 1.3 倍, 4 个参与者不超过 1.8 倍 (静止与持续出帧分别计) | P6.4 |
| T24 | 不在范围: `isAsync` 独占会话, 录屏槽位 (T7), 网页 getDisplayMedia, 兼容判定与租约表, `Images.captureScreen` 之外的图像处理 | - |
| T25 | D8 细则: 检查脚本加 `--appops-allow`: 先读原值, 设为 allow, 结束 (含异常) 时恢复; 原值已是 allow 的设备 (XQ-DQ72) 不改也不恢复. 该模式下 "授权次数" 断言改为不判, 输出里注明 | P6.2 前 |

第二期红线 (第 4 节九条继续适用, 另加): (a) 不重新引入 Q4 的竞态; (b) 不静默返回超过 T18 时限的旧帧; (c) 分段计时默认关闭, 关闭时不得让场景 D 变慢; (d) D8 只允许改 `PROJECT_MEDIA` 这一项 appops 并且必须恢复, 仍不代点任何对话框; (e) 四个阶段依次改同一组文件 (ScreenCapturer.java, ScreenCaptureSession.kt, Images.java, NodeScreenCaptureSession.kt, ImageWrapper.kt, tools/screen-capture/), 同一时刻只有一个子会话在做.

### 6.4 阶段任务

#### P6 分段基线与吞吐场景 (批次 5; 不改截图行为; 设备: 临时 AVD API 35 + 968e9f18 + QV710AF65F)

- [x] P6.1 分段计时: 取帧路径 (会话锁等待, 等新帧, 自愈, 从 Image 复制, 包装) 加分段计时, 默认关闭, 由检查脚本经现有探针入口打开并取回汇总. 验收: 关闭时 AVD 与一台真机的场景 D p50 不超过现基线的 1.05 倍; 打开时各分段之和与单张总耗时相差不超过 10%; 单测覆盖汇总计算. 证据 E2. 完成 (2026-11-13, capture-p6, 8868b863be, E3): 计时类 `core/image/capture/ScreenCaptureTiming.kt` (每会话一个日志, 静态开关默认关, 关闭时每个计时点只多一次 volatile 读), 计时点在 `ScreenCaptureSession.capture` (lock, read), `ScreenCapturer` (wait, heal), `ImageWrapper.toBitmap` (copy), `Images.captureScreen` 与 `NodeScreenCaptureSession.captureFrom` (外层总时长, 重试 sleep); 探针经 Java 互操作 `ScreenCaptureTiming.setEnabled(true)` 打开, 不加脚本 API, 设置或字符串. 场景 D 计时关闭, 基线包 (c253c27d5e) 与计时包交替: 临时 AVD API 35 各 5 轮中位 88.5 / 75.0 ms (0.85 倍, 本机 CPU 一直 100%, 只看相对), XQ-AT72 各 3 轮中位 88.3 / 87.8 ms (0.99 倍); 计时打开时分段均值之和 / 总时长均值 (coverage) 0.99 - 1.00, 对脚本测得时长 0.98 - 1.00; 单测 `ScreenCaptureTimingTest` 7 / 7 (汇总, 跳过预热, 合并, 上限), 截图相关单测全过, `static_audit.py --guard` 新增 0. 证据 `docs/screen-capture/evidence/P6-devices-20261113.md`.
- [x] P6.2 吞吐场景: `device_shared_capture_check.py` 增加场景 T (T16) 与 `--appops-allow` (T25); 持续出帧沿用场景 D 的进度条活动, 静止画面用不含动画的活动. 验收: 临时 AVD (`--grant`) 上场景 T 全部档位跑通并输出 T16 的指标, 原有场景 A - D 的输出与判定不变. 证据 E2. 完成 (2026-11-13, capture-p6, 8868b863be): 场景 T 档位 s1 / s2 / s4 / sn / f1 / f2 / f4 / fn (`--tiers` 可选), 每参与者预热 20 张后经会话计时日志对齐 (屏障), 连续截 100 张 (`--t-warmup`, `--t-count`), 输出每参与者 p50 / p95, 全体重叠窗口内的合计张每秒, 分段 p50 与占比; 场景 D 加 `--timing` 输出分段; `--appops-allow` 只改 PROJECT_MEDIA, 先读原值, 结束 (含异常) 恢复, 原值为 allow 不改, 授权次数输出 "(not judged)". 临时 AVD (capture_p6_api35, `--grant`) T 8 档全部 PASS, 场景 A - D PASS 且输出格式与判定未变; XQ-AT72 上 T 8 档与 A - C 同样 PASS. 第二次提交修正 `--appops-allow` 时 A - C 仍打印 "confirm up to N consent dialogs" 的提示 (不带该参数时输出不变).
- [ ] P6.3 真机基线: 968e9f18 与 QV710AF65F 用 `--appops-allow` 跑场景 T 与 D, 结果回填 6.6 节 "基线" 列, 原始输出放 `docs/screen-capture/evidence/`. 同时回答 6.1 的三个缺口 (分段占比, 并发吞吐, XQ-AT72 静止画面约 120 ms 的原因). 测完恢复 appops 原值, 装回原包并核对 md5. 证据 E3. 进度 (2026-11-13, capture-p6): QV710AF65F 已完成 (15:20 - 15:50, 维护者经调度选择题同意先借), 6.6 节已回填, 原始输出见 `docs/screen-capture/evidence/P6-devices-20261113.md`; 968e9f18 等 tally-p3-viewer 释放. 三个缺口在 XQ-AT72 上的回答: (1) 分段占比: 持续出帧单参与者 wait 60.3 ms (69%, 每张恒为一个 60 ms 等待片), copy 24.6 (28%), wrap 2.6 (3%); 静止单参与者 wait 279.9 (84%, 250 ms 早期自愈 + 自愈后约 30 ms 出帧), heal 9.8 (3%), copy 30.0 (11%); (2) 并发吞吐: 合计张每秒不随参与者数增加 (静止 3.46 - 3.60, 持续出帧 10.8 - 11.5), 2 个参与者时 lock 段占 48 - 50%, 4 个占 75%, 即锁内串行; (3) "静止约 120 ms" 不是机型差异: 真正静止且连续截 (场景 T s1) 时也是 324 ms; 场景 A - C 每张间隔 500 ms, 间隔里屏幕偶有一帧 (宿主自身不出帧, 来自其他图层), 截图先清 "有新帧" 标记再等回调, 于是等满一个 60 ms 片后取到已排队的帧, 约 90 - 120 ms (临时探针: 间隔 500 ms p50 112 / 122 ms, 多数张不自愈; 连续截 p50 345 ms, 20 张中 15 张自愈). 自愈段 p50 9.8 - 11.0 ms (AVD 5.4 - 6.5). 每轮后 PROJECT_MEDIA 恢复 default 并核对, 原宿主 6641 (md5 93834505) 已装回核对.
- [ ] P6.4 目标校准: 对照 T23 写出每个目标在各机上的具体数值 (填入 6.6 节 "目标" 列); 按 D5 的 10% 规则判断 P7 / P8 / P9.1 是否都值得做, 不值得做的写明数字并在看板登记待决 (推荐跳过). 证据 E0. 进度 (2026-11-13, capture-p6): QV710AF65F 的目标已填入 6.6 节 (多参与者档按单参与者达到目标时折算, 验收时与同一轮的单参与者实测比较); D5 初判 (XQ-AT72 与 AVD): P7 针对的 wait + heal 在静止单参与者占 87%, 持续出帧占 69%, P8 针对的 lock 占 48 - 75%, P9.1 针对的 copy 占 11 - 28%, 三者都不低于 10%; P9.1 只在行填充不为零时有收益, 平板上读 rowStride 后定稿. 待平板数据定稿.

#### P7 帧槽与静止画面免等 (批次 6, 依赖 P6; 设备同 P6)

- [ ] P7.1 帧槽与免等 (D6, T17, T20): 会话保留最新帧与帧序号; 没有新帧时等 T17 的宽限后返回最新帧的副本, 不再等 250 ms 也不自愈. 验收: 场景 T 静止画面单参与者达到 T23 (1), 持续出帧单参与者达到 T23 (2); 单测覆盖 "宽限内来帧取新帧 / 无帧取缓存 / 无缓存走等新帧". 证据 E3.
- [ ] P7.2 探活 (T18): 验收: 单测覆盖 "静止画面强制刷新后有帧, 会话继续" 与 "连续 2 次无帧, 会话按 Q13 结束"; 第一期 `device_capture_cases_check.py` 里与停帧有关的用例在 AVD 上仍通过; 平板上维护者的 scrcpy 启停一次, 会话在 T18 时限内结束并给出原有提示 (需维护者配合, 开跑前停下来说明). 证据 E3.
- [ ] P7.3 缓存失效 (T19): 验收: AVD 上 `device_capture_check.py` static / `--rotate` / `--second-display` 通过, 968e9f18 上 static 与 `--rotate` 连续 2 次通过 (转屏后第一张是新方向的画面); 录屏开始与结束前后各截一张, 都不是录屏前的缓存帧. 证据 E3.
- [ ] P7.4 外层重试收敛: `Images.captureScreen` 的 40 / 60 ms 睡眠重试与会话内预算对齐, 不再在已返回缓存帧的路径上叠加等待; Node / Bun 的 `captureFreshFrame` 同样处理. 验收: 场景 A - D 判定不变 (AVD 连跑 5 次无宿主崩溃), 单测通过. 证据 E2.
- [ ] P7.5 阶段收尾: changelog v6.8.1 improvement 10 种语言 (images.captureScreen 在画面静止时的耗时), 生成 Markdown; 内存门禁 S4a / S4h PASS; `static_audit.py --guard` 新增 0; 6.6 节 "P7 后" 列回填. 证据 E3.

#### P8 锁外等帧与并发共享 (批次 7, 依赖 P7; 设备同 P6)

- [ ] P8.1 锁划分 (T21): 等新帧挪到帧锁之外, 同一帧被多个参与者要时只从 ImageReader 复制一次, 参与者各自的副本在帧锁外完成. 验收: 单测覆盖并发 (多线程同时 capture 得到同一帧序号, release 与复制互斥); AVD 场景 A 连跑 5 次无宿主崩溃. 证据 E2.
- [ ] P8.2 消费者接入: Rhino (`Images.java`), Node / Bun (`NodeScreenCaptureSession.kt`), MCP 回退都走新路径; 录屏期间读录制画面的路径 (T7) 不变. 验收: 场景 A - D 判定不变; Node 插件已装时场景 C 通过. 证据 E2.
- [ ] P8.3 内存 (T22): 帧槽随最后一个租约或空闲 5 s 释放. 验收: 内存门禁 S4a / S4h PASS (会话, 租约, 帧槽计数结束为 0); 单测覆盖空闲释放后再截图. 证据 E2.
- [ ] P8.4 阶段复测: 968e9f18 与 QV710AF65F 场景 T 达到 T23 (3) (按 P6.4 校准后的数值), 场景 A - D 通过; changelog v6.8.1 improvement 10 种语言 (多个脚本同时截图的耗时); 6.6 节 "P8 后" 列回填. 证据 E3.

#### P9 复制优化, 文档与收口 (批次 8, 依赖 P8; 设备: 968e9f18 + QV710AF65F + 63751f63, XQ-DQ72 在线时加测)

- [ ] P9.1 复制优化: 行填充不为零时省掉第二次整幅分配与复制; P6 的数据显示复制分段占比不足 10% 时按 D5 跳过. 验收: 输出图像与优化前逐像素一致 (单测 + 一台真机抽查), 场景 D p50 不变慢. 证据 E3.
- [ ] P9.2 文档: 文档站 image.md 写明 captureScreen 返回调用时的最新画面 (画面静止时不再等待新帧; 需要某个操作之后的画面时自行等待), 以及多个脚本同时截图的行为; 重新生成文档站与 Offline Docs (按仓库已有语言集合写全). d.ts 无签名变化, 不改. 证据 E0.
- [ ] P9.3 修后真机复测: 三台 (XQ-DQ72 在线时四台) 跑场景 T 与 A - D, 其中一轮由维护者点按授权框核对 "授权 1 次" (D8); 63751f63 至少跑场景 A + D + T 的双参与者档; XQ-DQ72 在线时场景 B 连跑 2 次无 SIGSEGV. 证据入库 `docs/screen-capture/evidence/`, 6.6 节 "修后" 列回填. 证据 E3.
- [ ] P9.4 收口: 本节全部勾选或标 `[-]`, 6.5 / 6.6 / 6.7 回填, changelog 校对, 给出未推送清单. 证据 E0.

### 6.5 待决事项与拍板结果 (第二期, Q16 起)

(暂无)

### 6.6 设备与数字 (P6 / P7 / P8 / P9 回填; 单位 ms, 每参与者单张 p50)

| 设备 | 档位 | 基线 (P6.3) | 目标 (P6.4) | P7 后 | P8 后 | 修后 (P9.3) |
| --- | --- | --- | --- | --- | --- | --- |
| 968e9f18 | 静止 x 1 / 2 / 4 | | | | | |
| 968e9f18 | 持续出帧 x 1 / 2 / 4 | | | | | |
| QV710AF65F | 静止 x 1 / 2 / 4 | 324 / 602 - 611 / 1099 - 1128 (1 Rhino + 1 Node: 626 / 633) | <= 138 / <= 179 / <= 248 | | | |
| QV710AF65F | 持续出帧 x 1 / 2 / 4 | 87.6 / 182 / 371 (1 Rhino + 1 Node: 180 / 175) | <= 96 / <= 114 / <= 158 | | | |
| 63751f63 | 静止 x 2, 持续出帧 x 2 | - | - | - | - | |

原包 versionCode / md5 与装回核对沿用附录 D 的做法, 各子会话开跑前重新 pull 核对.

### 6.7 文件地图 (计划, 阶段完成后回填实际路径)

| 阶段 | 文件 |
| --- | --- |
| P6 | 实际 (8868b863be): `core/image/capture/ScreenCaptureTiming.kt` (新), `ScreenCaptureSession.kt` (lock / read 计时与每会话日志), `ScreenCapturer.java` (wait / heal), `core/image/ImageWrapper.kt` (copy), `runtime/api/Images.java` 与 `engine/NodeScreenCaptureSession.kt` (外层总时长与重试 sleep), 单测 `app/src/test/.../core/image/capture/ScreenCaptureTimingTest.kt`, `tools/screen-capture/device_shared_capture_check.py` (场景 T, `--appops-allow`, `--timing`), `shared_capture_probe_rhino.js` / `shared_capture_probe_node.js`, 证据 `docs/screen-capture/evidence/P6-devices-20261113.md` |
| P7 | `ScreenCapturer.java`, `ScreenCaptureSession.kt`, `runtime/api/Images.java`, `engine/NodeScreenCaptureSession.kt`, 对应单测, `.changelog/lang_*.json` |
| P8 | 同 P7, 另加 `ScreenCaptureSessions.kt` / 租约 (帧槽释放时机), 内存门禁场景 |
| P9 | `core/image/ImageWrapper.kt`, 文档站 `image.md` 与 Offline Docs, `docs/screen-capture/evidence/` |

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
- 已决 (2026-11-12 19:2x, 维护者在 capture-p5 会话里选: a, 保持现状; 1b54bd7ecc 实施) Q14 HyperOS (968e9f18) 上 D2 另建会话时系统不停掉旧投影 (AOSP 在新投影开始时停掉旧的), 会话表原本靠系统停止来通知旧会话的参与者: 旧会话要么一直活着 (isAsync 会话继续出帧, P5.2 场景 Y 失败), 要么显示停帧后由 P5.0 的检测结束并被报成 "停帧" 而不是 "被替换" (旧参与者截图卡约 2.5 s, Node 多 1 次失败) | 选项: (a) 会话表在新会话打开时结束系统没停掉的被替换会话, 原因按 "被替换" 告知 (有新申请在等时 "被替换" 优先于 "停帧"); 连带: 异步帧在截图器的锁内拷贝 (否则会话结束时撞上拷贝, 宿主 SIGSEGV), 参与者在停止处理之前重新申请时也收到替换提示 (推荐, 已先行) / (b) 只改提示优先级, 旧会话仍靠停帧检测结束 (旧参与者每次约 2.5 s; 不截图的旧参与者的会话一直保留; 异步会话照常出帧, 不会结束) / (c) 不改 | 影响: P5.2, T5 / T6 / D2 | 改选返工: (b) 撤回 onOpened 里约 6 行 + 1 个单测 (异步帧加锁与提示修复保留); (c) 再撤回提示优先级 1 行 + 1 个单测 | 拍板时点: P5.4 前, 不阻塞 | 来源: capture-p5
- 已决 (2026-11-12 19:4x, 维护者在 capture-p5 会话里提出并三项都取推荐项; 4ec495e09e 实施) Q15 "屏幕捕获器前台服务" 通知加 "停止" 按钮 (HyperOS 没有停止投影的系统入口, P5.2 场景 S 无法进行) | 选项: 停止语义 (a) 同系统停止, 各参与者下次截图重新申请 (推荐) / (b) 停止后截图报错, 直到脚本再次调用 requestScreenCapture; 控制台提示 (a) 写一句, 新字符串 x 11 (推荐) / (b) 只写 logcat; 登记与文档 (a) P5.5 + changelog feature x 10 + 文档站 (推荐) / (b) 不动文档站 | 影响: P5.2, P5.5 | 改选返工: 停止语义 (b) 约 80 行, Node / Bun 跟改; 提示 (b) 撤回 1 条字符串 x 11; 文档 (b) 撤回文档站 3 笔 | 来源: capture-p5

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
| 小米平板 968e9f18 (23046RP50C, 2880 x 1800) | Android 15 (API 35, MIUI; adb install 不弹确认) | Android 14+ 主力: 场景 A - D, 不兼容 / 录屏 / 异步用例 | 6551 (debuggable), md5 eb5cfead (11-12 pull 核对, 测后装回一致); Node 插件 340 | 2026-11-12 修前包 6640 (arm64 552810d6): A 授权 2 / onStop 0 / 旧帧 31, B 2 / 0 / 29, C 2 / 0 / 5 (Node 10 / 10), 先到者无 onStop 但收不到帧 (每张约 10 s 的旧帧); D p50 93.6 ms / p95 101.4 ms (PCY ta) | 2026-11-12 P5.1 包 (0af72c3c7d 同树, arm64 ca297285): A / B / C 授权 1 / onStop 0 / 旧帧 0 / 失败 0 (双参与者 ms p50 326), D p50 93.5 / p95 101.3 ms (PCY ta, 基线 93.6); Q14 包复跑 A - D PASS (D p50 94.5); P5.0 `--rotate` (scrcpy 重建显示) 连续 2 次 PASS (最慢 3083 / 3108 ms); P5.2 R / Y / Y2 / E / F / S PASS. HyperOS 的限制: 会话开始后其他镜像虚拟显示 (scrcpy 4.x) 建立 / 销毁 / 重建会让本会话永久停帧且无 onStop (Q13, P5.0 检测停帧后结束会话); 另建会话时系统不停旧投影 (Q14, 会话表结束被替换会话); 系统界面没有停止投影的入口 (Q15, P5.5 通知按钮); PROJECT_MEDIA 原为 ignore, 测试期间经维护者同意临时 allow |
| Sony XQ-DQ72 (QV770340J7, 1096 x 2560) | Android 13 (API 33; 11-12 经远程 adb 服务器 100.107.160.16:5037) | Android 14 以下对照: 场景 A, B, D (Q5 (b) 补跑, 含 C) | 6640 release (非 debuggable), md5 d693d68b (11-12 pull 核对, 测后装回一致); Node 插件 376; PROJECT_MEDIA 原为 allow (授权自动通过) | 2026-11-12 修前包 6640 (arm64 552810d6): A 授权 3 / onStop 1, 脚本 2 为 0 / 10; B 2 次都宿主 SIGSEGV (Q4); C 4 / 4, Node 0 / 10; D p50 79.4 ms / p95 84.4 ms (PCY ta) | 2026-11-13 P5.5 包 (4ec495e09e 同树, arm64 af66949f): D p50 82.4 / p95 88.3 ms (PCY ta, 基线 79.4); B 授权 1 / onStop 0 / 旧帧 0 / 失败 0 (双参与者 ms p50 93, 修前两次 SIGSEGV 不再出现); A / C 用第一参与者截 240 张的临时副本补跑, 授权 1 / onStop 0 / 旧帧 0 / 失败 0 (双参与者 ms p50 90 / 91); 无宿主崩溃, 未见 ART JIT 问题. 11-13 远程 adb 链路约 17 KB/s, 原包在设备上复制备份后装回 (md5 d693d68b), 测试包分 4 MB 块推送 |
| Sony XQ-AT72 (QV710AF65F, 1096 x 2560) | Android 12 (API 31) | 备选 (XQ-DQ72 被占时); P1.3 实际用机 (11-12 XQ-DQ72 不在线, Q5) | 6641 (debuggable), md5 fe59a68e (11-12 pull 核对, 测后装回一致); Node 插件 376 | 2026-11-12 修前包 6640 (arm64 552810d6): A 授权 3 / onStop 1, 脚本 2 为 0 / 10; B 4 / 2, 子脚本 0 / 10; C 3 / 2, Node 0 / 10; D p50 90.2 ms / p95 92.9 ms (PCY ta) | 2026-11-12 P5.5 包 (4ec495e09e 同树, arm64 af66949f): A / B / C 授权 1 / onStop 0 / 旧帧 0 / 失败 0 (双参与者 ms p50 118 / 120 / 119), D p50 87.5 / p95 91.8 ms (PCY ta, 基线 90.2; 首轮跑到中途手机锁屏, PCY fg/bg 测得 284.5 ms, 作废, 维护者解锁后重跑), 无宿主崩溃; PROJECT_MEDIA 原为 default, 测试期间经维护者同意临时 allow; 原包 6641 (md5 fe59a68e) 装回一致 |
| OnePlus 63751f63 (OPD2413) | Android 15 (API 35, ColorOS) | P5 ColorOS 覆盖: 场景 A + D | 6640 (debuggable, 11-12 16:22 由 feedback-680-p15 安装), md5 2603aa37 (11-12 pull 核对, 测后装回一致); Node 插件已装; PROJECT_MEDIA 原为 default, 测试期间经维护者同意临时 allow | - (P1 未用此机) | 2026-11-12 HEAD 6f13214153 包 (arm64 c434d30c): A 授权 1 / onStop 0 / 旧帧 0 / 失败 0 (双参与者 ms p50 124), D p50 110.6 / p95 114.6 ms (PCY ta). ColorOS 15 的限制: 投影期间的系统通知 "Recording your screen..." 没有按钮 (点通知本身管理), 且通知栏对 scrcpy 镜像整屏隐藏, 远程无法点按停止 (场景 S 改在平板用 P5.5 的按钮); RUN_ANY_IN_BACKGROUND 与悬浮窗本已 allow, 未见对投影或前台服务的其他限制; logcat 丢行未影响本检查的授权计数 |
| 临时 AVD API 35 (x86_64, google_apis, `--grant`) | Android 15 | P1.1 脚本自检, P2 / P3 自动化冒烟, P2.6 内存门禁; 每个子会话自建自删 | - | 2026-11-12 capture_p1_api35 (修前包 6640, md5 be6b6b5a): A 授权 4 / onStop 3, B 4 / 3, C 2 - 4 / 1 - 3 (Node 2.2.0 debug), D p50 36.0 ms / p95 85.4 ms (PCY ta); A 4 次中 1 次宿主 SIGSEGV (Q4) | 2026-11-12 capture_p5_api35 (P5.0 包): static / `--rotate` / `--second-display` PASS, A - D PASS (D p50 55.5 ms), A / C 各连跑 5 次无宿主崩溃, 内存门禁 S4a / S4h N / F PASS; capture_p5b_api35 (Q14 包): 通知 E / F 3 / 3, R / Y / Y2, A - D, C PASS, 门禁 S4a / S4h N / F PASS; 两个 AVD 用后已删 |

设备占用登记: `D:/idea-projects/locks.md` (与 `local_8ab23cdc` 笔记目录的 `locks.md` 两处都查). 真机授权框由维护者点按.

## 附录 E 文件地图 (计划, 阶段完成后回填实际路径)

| 阶段 | 新增 | 修改 |
| --- | --- | --- |
| P1 | `tools/screen-capture/device_shared_capture_check.py`, `tools/screen-capture/shared_capture_probe_*.js` | 本文件 (1.3 节, 附录 D) |
| P2 | 计划: `core/image/capture/ScreenCaptureSession.kt`, `core/image/capture/ScreenCaptureSessions.kt`, `core/image/capture/ScreenCaptureLease.kt`, `core/image/capture/ScreenCaptureCompatibility.kt`, 测试 `core/image/capture/ScreenCaptureCompatibilityTest.kt` / `ScreenCaptureLeaseTableTest.kt`, 门禁场景脚本 (tools/memory 现有写法). 实际 (8fe9a7cae4 / 31f9db7fe2): 以上 5 个源文件另加 `core/image/capture/ScreenCaptureLeaseTable.kt` (纯逻辑表), 2 个测试类, 证据 `docs/memory/evidence/gate-sdk_gphone64_x86_64-6640-capture-p2-20261112.md` / `.json` | 计划: `core/image/capture/ScreenCapturer.java`, `runtime/api/Images.java`, `runtime/api/modules/images/Images.kt` (getScreenCaptureOptions 字段), `core/pref/keys/RunningKeys.kt`, `res/values/strings_donottranslate.xml`, `app/src/test/resources/memory/static-reference-whitelist.txt`, `docs/memory/ROADMAP.md` (S4c), `docs/settings/inventory.md` / `defaults.md` / baseline. 实际: `core/image/capture/ScreenCapturer.java`, `runtime/api/Images.java`, `core/pref/keys/RunningKeys.kt`, `res/values/strings_donottranslate.xml`, `runtime/memory/MemoryDiagnosticsCore.kt`, `runtime/memory/StaticRegistries.kt`, 测试 `core/pref/SettingsDomainsTest.kt` / `runtime/memory/MemoryDiagnosticsCoreTest.kt`, `app/src/test/resources/memory/static-reference-whitelist.txt`, 门禁 `androidTest/.../memory/RuntimeLeakGateDeviceTest.kt` / `memory/scenarios/GateScenarios.kt` / `tools/memory/run_gate.py`, `docs/memory/ROADMAP.md` (S4h), `docs/settings/inventory.md` / `defaults.md`, `tools/settings/classification.json`, `.changelog/lang_*.json` x 10 + `translation_baseline.json` + 生成的 Markdown; `runtime/api/modules/images/Images.kt` (getScreenCaptureOptions 字段) 未改, 留 P4.3 |
| P3 | 计划: -. 实际 (8d27a89d4d / aecbb007c4): 证据 `docs/memory/evidence/gate-sdk_gphone64_x86_64-6640-capture-p3-20261112.md` / `.json` (S4a / S4h), `docs/memory-phase2/evidence/gate-sdk_gphone64_x86_64-6640-capture-p3-20261112.md` / `.json` (ND8) | 计划: `engine/NodeScreenCaptureSession.kt`, `engine/NodeBridgeProviderRegistry.kt`, `engine/RuntimeWebDisplayCapture.kt`, `engine/NodeBridgeScreenCapture.kt`, `core/record/ScreenRecorder.kt`, `core/record/RecordingFrames.kt`, `runtime/api/modules/mediastudio/MediaRecordings.kt`, `engine/RuntimeMediaStudioBridge.kt`, 测试 `engine/RuntimeMediaStudioBridgeTest.kt`, 本文件. 实际: `engine/NodeScreenCaptureSession.kt`, `engine/NodeBridgeProtocol.kt`, `engine/NodeBridgeProviderRegistry.kt`, `engine/NodeBridgeScreenCapture.kt`, `engine/RuntimeWebDisplayCapture.kt`, `engine/RuntimeMediaStudioBridge.kt`, `runtime/api/modules/mediastudio/MediaRecordings.kt`, `core/plugin/mediastudio/MediaStudioRecordingOptions.kt`, `core/image/capture/ScreenCaptureSession.kt` / `ScreenCaptureSessions.kt` / `ScreenCaptureLeaseTable.kt` / `ScreenCapturer.java`, `runtime/api/Images.java`, 测试 `engine/RuntimeMediaStudioBridgeTest.kt` / `core/image/capture/ScreenCaptureLeaseTableTest.kt`, `.changelog/lang_*.json` x 10 + `translation_baseline.json` + 生成的 Markdown, 本文件; `core/record/ScreenRecorder.kt` / `RecordingFrames.kt` 未改 (录制独占在会话的录制槽位里做) |
| P4 | - | `res/xml/fragment_preferences.xml`, `strings.xml` x 11, `.changelog/lang_*.json` x 10 + `translation_baseline.json` + 生成的 Markdown, `AutoJs6-Documentation/api/image.md` (+ 生成物, Offline Docs), `AutoJs6-TypeScript-Declarations/declarations/autojs6/aj6-int-images.d.ts` (+ Ace 同名文件与 LSP 聚合), 本文件 |
| P5 | 计划: `docs/screen-capture/evidence/*`. 实际: `tools/screen-capture/device_capture_cases_check.py`, `tools/screen-capture/cases_probe_rhino.js` (04cfa1c6bf), 证据 `docs/screen-capture/evidence/P5-devices-20261112.md`, `docs/memory/evidence/gate-sdk_gphone64_x86_64-6640-capture-p5-20261112.md` / `.json` 与 `...-capture-p5-q14-20261112.md` / `.json` | 计划: 本文件, `EVALUATION.md` (顶部指向), `.changelog` x 10, `core/image/capture/ScreenCapturer.java`. 实际: P5.0 (920e956171) `core/image/capture/ScreenCapturer.java`, `ScreenCaptureSession.kt`, `ScreenCaptureLeaseTable.kt`, `ScreenCaptureMessages.kt`, `runtime/api/Images.java`, `runtime/api/modules/images/Images.kt`, `engine/NodeScreenCaptureSession.kt`, `strings.xml` x 11, `tools/screen-capture/device_capture_check.py` (6482db8c60); Q14 (1b54bd7ecc) 另有 `runtime/api/ScreenCaptureAvailableHandler.java`; P5.5 (4ec495e09e) 另有 `core/image/capture/ScreenCapturerForegroundService.kt`, `ScreenCaptureSessions.kt`, `tool/ForegroundServiceCreator.java`, `util/ForegroundServiceUtils.java`, `strings.xml` x 11; 测试 `ScreenCaptureLeaseTableTest.kt`, `ScreenCaptureMessagesTest.kt`; `.changelog` x 10 (fix 2 条 + feature 1 条) + `translation_baseline.json` + 生成的 Markdown; 文档站 `api/image.md` 与 changelog (+ 生成物, Offline Docs); 本文件; `EVALUATION.md` |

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
