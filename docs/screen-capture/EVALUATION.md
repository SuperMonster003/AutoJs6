# 屏幕捕获会话共享: 设计评估

> 现状以同目录 [ROADMAP.md](ROADMAP.md) 为准: 本文的决策已迁入其第 2 节 (2026-11-07), 实施与验收 (P0 - P5) 已于 2026-11-12 完成并回填在 ROADMAP. 本文只保留立项前的评估记录, 不再更新.

日期: 2026-11-07. 范围: AutoJs6 宿主 6.8.1 开发版 (master, 2ce4e5d044 之后). 本文是立项前的评估, 决策定稿后迁入同目录 ROADMAP.md.

起因: 对比 jdkshen/ai.js-pro 时看到它的 `images.shareScreenCapture()` / `useSharedScreenCapture(token)` 让多个引擎共用一次录屏授权. 本文核对 AutoJs6 的现状, Android 的约束, 以及 ai.js-pro 的实现, 给出建议方案与待拍板的分叉.

## 1. 结论先说

- AutoJs6 现在是 "一个消费者一次授权一个投影": 每个 Rhino 脚本, 每个 `engines.execScript` 子脚本, 每次 Node / Bun 执行, 每个 Web 页面的 getDisplayMedia, 3-Stove Agent 的每次执行都各自走一遍系统授权框并各建一个 MediaProjection.
- Android 系统同一时刻只允许一个活动的 MediaProjection: AOSP `MediaProjectionManagerService.startProjectionLocked` 在新投影启动时调用 `mProjectionGrant.stop(STOP_NEW_PROJECTION)` 停掉已有投影. 因此两个并发截屏消费者 (例如主脚本 + 子脚本, 或脚本 + MCP 回退路径) 会互相打断: 后来者停掉先到者, 先到者下次 `captureScreen` 又重新申请 (6.8.0 起 "系统释放截图器后再次申请授权"), 形成反复弹窗. 这是代码分析加 AOSP 源码得出的结论, 还没有在真机上用两脚本交替截图复现, 立项后第一步就是补这个用例.
- 所以 "共享截屏会话" 不只是省一次点击, 而是让多消费者并发截屏在 Android 14+ 上可用的唯一路径. 建议做 "进程级共享会话" (方案 B), 不照搬 ai.js-pro 的显式凭据 API (方案 A), 后者解决不了 Node / Bun / MCP 这些不经脚本源码传递凭据的消费者.

## 2. AutoJs6 现状

### 2.1 链路

| 环节 | 位置 | 现状 |
|---|---|---|
| 授权 | `core/image/capture/ScreenCaptureRequester` | 每次 `request()` 启动 StartForResultActivity 弹系统授权框, 授权后先起 mediaProjection 前台服务再回调; 前台服务按 `sServiceUsers` 计数在全部使用者释放后停止 (已共享). Android 14+ 默认申请整屏, 设置 "屏幕捕获范围" 可改为用户选择 (#591) |
| 采集器 | `core/image/capture/ScreenCapturer` | 持有 MediaProjection + 一个 VirtualDisplay + ImageReader (同步 3 缓冲 / 异步 1 缓冲) + 回调线程; 方向变化与无帧自愈都复用同一个 VirtualDisplay (da7f27cbbd, 2026-11-03); 录屏时把 display 的 Surface 切到编码器 (`setRecordingSurface`), 期间 `capture()` 拒绝 |
| Rhino 脚本 | `runtime/api/Images.java` | 每个 ScriptRuntime 一个 Images, 一个 ScreenCapturer; 同一脚本内 require / threads 复用 (6.8.0 修 #551 的重复申请); 脚本退出按 RuntimeResourceScope 阶段 SCREEN_CAPTURER 释放 |
| 子脚本 | `runtime/api/Engines.kt` | `execScript` 建新 ScriptRuntime, 与父脚本不共享任何截屏状态 |
| Node / Bun 执行 | `engine/NodeScreenCaptureSession.kt` | 每个 NodeBridgeProtocol (即每次执行) 一个会话, 自己 request 授权, 自己建 ScreenCapturer; provider 自述 "consent for each execution session" |
| Web getDisplayMedia | `engine/RuntimeWebDisplayCapture.kt` | 每个页面请求一个 NodeScreenCaptureSession |
| MCP Server / 3-Stove Agent | `engine/NodeBridgeScreenCapture.kt` | API 30+ 且无障碍可用时走无障碍截图 (无需授权, 系统限频约每几百毫秒一张); 否则回退到该执行的 NodeScreenCaptureSession 投影 |
| 3-Slate Studio 录屏 | `engine/RuntimeMediaStudioBridge.kt` | 复用脚本 Images 的采集器, 没有会话时报 "call images.requestScreenCapture first" |
| Python Runtime | `core/plugin/python/PythonHostImages.kt` | 只走无障碍截图, 不建投影 |

### 2.2 Android 约束 (与设计直接相关)

| 约束 | 来源 | 对设计的含义 |
|---|---|---|
| 系统同时只有一个活动投影, 新投影启动即停掉旧的 | AOSP `MediaProjectionManagerService.startProjectionLocked` | 多消费者必须共用一个 MediaProjection, "各自申请" 在逻辑上就不成立 |
| 每份授权结果只能 `getMediaProjection` 一次, 一个投影只能 `createVirtualDisplay` 一次 | Android 14 行为变更 "User consent required for each MediaProjection capture session" | 共享的是 MediaProjection + VirtualDisplay 这一组, 而不是授权 Intent; 尺寸变化只能 `resize` + `setSurface` |
| 每次捕获会话都要用户同意, 没有 "记住选择" | 同上 | 复用窗口只能在投影存活期间; 投影一停, 下一个消费者必然再弹框 |
| 投影前要先起 mediaProjection 类型前台服务 | Android 14 前台服务类型要求 | 已满足, 服务已按使用者计数共享 |
| 一个 VirtualDisplay 只有一个 Surface | 平台 API | 同一时刻只能喂 ImageReader 或编码器之一; 录屏与截图共用时靠切 Surface (现有做法), 多个 ImageReader 并存不可能 |

### 2.3 用户侧痛点

- issue #551 (2026-06, 开放): 多线程 / 跨文件 OCR 反复弹授权框. 同脚本内的重复申请 6.8.0 已修, 跨脚本与跨引擎的部分没有改变.
- issue #591 (2026-11): 单应用捕获选项, 已在 2ce4e5d044 落地, 与本题正交 (共享会话必须同 scope).
- 定时任务与 Agent 场景: 每次运行都要人工点一次授权, 在 Android 14+ 没有任何办法免除; 共享会话只能缩短到 "同一轮并发消费者一次".

## 3. ai.js-pro 的做法

实现在 `com.stardust.autojs.core.image.capture.SharedCaptureRegistry` 与 `runtime/api/Images.java` (dev-763, 2026-10-02):

- 所有者脚本先正常申请授权, 再调用 `shareScreenCapture()`: 把自己的 ScreenCapturer 移交给注册表里的会话, 换回一个 UUID 凭据; 所有者自己也只持有一个租约.
- 子引擎拿到凭据后调用 `useSharedScreenCapture(token)` 取得租约, 之后 `captureScreen()` 走会话; 凭据只在当前进程有效, 由脚本自己传给子引擎 (例如拼进 `engines.execScript` 的源码).
- 租约计数, 最后一个租约关闭时才 `release()` 投影; 所有者先退出不影响子引擎.
- `Lease.use()` 在会话锁内完成 "取帧 + 复制", 每个引擎得到独立的 ImageWrapper, 互不回收.
- 捕获线程改为会话自己的 HandlerThread, 不再用所有者脚本的 Looper.
- 不共享: 异步帧流, 自动切换通道 (无障碍 / 投影自动选择). 无障碍截图也能 "共享", 但无障碍截图本来不需要授权, 该分支意义不大.

评价: 租约计数, 帧复制隔离, 最后退出者释放, 独立线程这四点是对的, 值得照搬. 不足是显式凭据必须经脚本代码传递, 只覆盖 Rhino / QuickJS 子引擎这一种并发形态; 参数不兼容 (方向模式, 显式尺寸) 没有处理, 子引擎只能继承所有者的配置; 也没有利用 "系统只允许一个投影" 这一事实去做默认共享.

## 4. 方案

| 方案 | 做法 | 覆盖的消费者 | 用户改动 | 评价 |
|---|---|---|---|---|
| A. 显式凭据 | 照搬 `shareScreenCapture` / `useSharedScreenCapture`, 凭据由脚本传给子脚本 | 父子 Rhino 脚本 | 要改脚本 | 改动最小, 但 Node / Bun / MCP / Web 等不经脚本源码的消费者覆盖不到, 两个互不相识的脚本仍会互相打断 |
| B. 进程级共享会话 (推荐) | 宿主维护一个进程级会话注册表; 第一个申请者弹授权建会话, 后续申请者在兼容条件下直接加入, 不弹框; 租约计数, 最后一个退出才停投影; 每个参与者各得独立图像 | 全部: Rhino, 子脚本, Node / Bun, Web, MCP / Agent, 3-Slate 录屏 | 无, 现有 API 不变 | 一次解决 #551 剩余部分与并发互斥; 需要定义兼容条件与释放语义 (见第 6 节分叉) |
| C. B + A | 在 B 之上再提供显式凭据 API | 同 B | 可选 | 凭据在同进程内没有额外价值; 只在以后想把会话精确限定给某几个脚本时才需要, 不建议 v1 做 |

### 4.1 方案 B 的设计要点

1. 会话对象 `ScreenCaptureSession` (从 ScreenCapturer 抽出): 一个 MediaProjection + 一个 VirtualDisplay + 一个 ImageReader + 自己的 HandlerThread (MediaProjection 回调与 ImageReader 回调都在它上面, 不再依赖任何脚本的 servant Looper). 现有 ScreenCapturer 的方向自愈, 像素格式回退, 录屏切 Surface 逻辑整体保留在会话里.
2. 注册表 `ScreenCaptureSessions` (进程级静态): 持有当前会话 (正常只有一个, 因为系统只允许一个投影) 与各参与者的租约; 键值用弱引用或在 `ScriptRuntime.onExit` / 执行结束时按 owner 清理, 满足 AGENTS.md 的静态表规则与 `StaticReferenceGuardTest`.
3. 申请流程 `acquire(options, requester)`: 有活动会话且兼容则直接返回租约 (不弹框, 立即兑现); 没有会话则走 ScreenCaptureRequester 弹框建会话; 多个申请者同时到达时合并到同一次授权 (现有 Images 内已有 waiters 合并, 提升到注册表层).
4. 参与者侧: Images / NodeScreenCaptureSession / RuntimeWebDisplayCapture 不再 new ScreenCapturer, 改持租约; `captureScreen()` 经租约取帧, 得到自己的 ImageWrapper (复制自会话最新帧, 归本 runtime 的 ImageWrapper 记录与回收); 延迟首帧的 "授权弹窗渐隐" 门闩只对建会话的那一次生效.
5. 释放: `stopScreenCapture()` 与脚本退出只关自己的租约; 最后一个租约关闭才 `release()` 投影并停前台服务; 系统停掉投影 (用户点通知栏停止, 或别的应用抢投影) 时通知全部参与者, 它们下次截图再重新申请 (沿用 6.8.0 行为).
6. 录屏: `video.record` / `screen.record` 需要独占 display 的 Surface. v1 规则: 录屏参与者加入时若会话已被别的录屏占用则报错; 录屏期间其他参与者的 `captureScreen` 读录制画面 (现有 `setRecordingFrames` 机制推广到会话层).
7. 异步帧流 (`isAsync: true`): 现在是单监听者; v1 可以让异步参与者也加入会话, 由会话把每帧复制分发给各监听者, 但分发开销与语义要单独验证, 见分叉 Q4.
8. 设置项: "屏幕捕获会话共享" 开关 (运行类别, 默认见 Q1), 关闭时退回现状; 与 "屏幕捕获范围" 相邻.
9. 对外可见变化: `images.getScreenCaptureOptions()` 增加 `shared` 与参与者数; Node / Bun 的 `media_projection.requestScreenCapture` 在有会话时立即兑现; MCP 的 `screen_capture` 回退路径不再弹第二次框. 文档站, d.ts, changelog 10 种语言, 字符串 11 种语言同步.

### 4.2 关键数字 (估算, 1080 x 2400 设备)

| 项 | 数值 |
|---|---|
| 一帧 RGBA | 约 10.4 MB |
| 一个 ScreenCapturer 的 ImageReader 缓冲 (同步 3 张) | 约 31 MB |
| 每个参与者一次 `captureScreen` 的复制 | 约 10 MB, 约 3-8 ms (需实测) |
| 省下的系统授权框 | 每个额外并发消费者 1 次, 定时任务每轮 1 次 (仅并发时) |
| 涉及文件 | ScreenCapturer, Images.java, NodeScreenCaptureSession, RuntimeWebDisplayCapture, ScreenRecorder, RunningKeys, PreferencesFragment, 11 份 strings, 10 份 changelog, 文档站 image.md, d.ts |

## 5. 风险

- 帧复制成为新开销: 现在 Rhino 的 `captureScreen` 直接包装 ImageReader 的 Image (零拷贝, 由 `mPreCaptureImage` 复用); 共享后参与者拿到的是复制. 对图色循环脚本 (每秒数十次截图) 要实测; 可以让 "唯一参与者" 仍走零拷贝路径.
- 参数不兼容: 两个参与者的方向模式 / 显式尺寸不同时, 会话只能满足一个. 见 Q2.
- 隐私观感: 若加入空闲保活, 状态栏的录屏指示会在没有脚本运行时继续亮着. 见 Q3.
- 释放顺序与内存门禁: 会话是进程级对象, 必须按 owner 清理并补 memory 门禁用例 (docs/memory/ROADMAP.md 的静态引用守卫与 S4g 类场景).
- 单应用捕获 (#591 的用户选择): 单应用会话与整屏会话互不兼容, 用户在设置里选 "用户选择" 后, 两个参与者可能一个选了单应用一个选了整屏; v1 规则: scope 由建会话者决定, 不兼容按 Q2 处理.
- 真机覆盖: 需要维护者在手机上点授权, 用例按 `tools/screen-capture/device_capture_check.py` 的方式写成脚本, 加 "两脚本交替截图" 与 "脚本 + Node 执行并发" 两个场景.

## 6. 决策 (维护者 2026-11-07 拍板, 四项均取推荐项)

| 编号 | 问题 | 决定 | 未选的选项 |
|---|---|---|---|
| D1 | 默认共享范围 | 进程内全部消费者默认共享 (Rhino 脚本, execScript 子脚本, Node / Bun 执行, Web getDisplayMedia, MCP / Agent 回退路径), 设置项可关 | 只有同一脚本树默认共享; 全部显式选择 (方案 A) |
| D2 | 参数不兼容时 | 新申请者另建会话并弹框, 系统随之停掉旧会话, 旧参与者下次截图重新申请; 控制台日志写明原因 | 复用会话并按新申请者尺寸缩放副本; 按最新申请者 resize 会话 |
| D3 | 最后一个参与者退出后 | 立即释放投影与前台服务, 与现状一致; 不做空闲保活 | 可配置保活 (默认 0 秒, 可开 10-60 秒); 一直保活到用户停止 |
| D4 | v1 覆盖范围 | 同步截图全部参与者共享; 录屏占用会话 Surface, 同时只允许一个, 其间其他参与者读录制画面; 异步帧流 (isAsync) 的申请者独占会话, 不与他人共享; 无障碍截图回退路径不变 | 异步帧流也纳入会话复制分发; 只做同步截图 |

## 7. 建议的实施切分 (立项后写入 ROADMAP)

1. P1 真机复现: 两脚本交替截图, 脚本 + Node 执行并发, 记录弹框次数与 onStop 日志, 作为修前基线.
2. P2 会话抽取: ScreenCaptureSession + 注册表 + 租约, Rhino Images 接入, 单参与者零拷贝路径保留, 内存门禁登记.
3. P3 其他消费者接入: NodeScreenCaptureSession, RuntimeWebDisplayCapture, MCP 回退, 3-Slate 录屏规则.
4. P4 设置项, 字符串 11 语言, changelog 10 语言, 文档站与 d.ts, 真机复测与证据入库.
