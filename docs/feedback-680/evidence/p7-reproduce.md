# P7.1 服务端模式开关回弹: 复现与定位

F19 (红米 K90, HyperOS 4.0.5.0, Android 17 / API 37): 抽屉 "服务端模式" 开关点一下又自动关闭, 没有任何提示.

## 环境

- 设备: AVD_API_37.1_16K (sdk_gphone16k_x86_64, API 37), `-read-only` 实例 emulator-5612, 2026-11-05.
- 宿主: 6.8.0 正式包 (versionCode 5352, 模拟器预装) 与 69fb9c270a 的隔离克隆 debug 构建 (versionCode 6640). 后者只多两处临时探针, 不入库:
  - `SocketItemHelper.toggle` 的 runCatching 失败时记一行 `P7Probe` 日志 (原代码直接吞掉异常);
  - `DevPluginDiscovery.register` 在 `files/p7-nsd-throw` 存在时抛 IllegalStateException (模拟 H3).
- 脚本: `tools/feedback-680/server_mode_switch_check.py --case normal|h1|h2|h3|h4|flip`. 每项点一次开关, 采样开关状态, 系统授权页, 宿主对话框, toast (`dumpsys window` 轮询) 与 7347 监听方, 并从 logcat 摘出异常类名.

## 结果

| 嫌疑 | 做法 | 是否复现 | 开关表现 | 可见提示 | 结论 |
| --- | --- | --- | --- | --- | --- |
| H1 本地网络权限 | `pm revoke` ACCESS_LOCAL_NETWORK 并清除授权标记后点开关 | 是, 6.8.0 (5352) 与 6640 都复现, 每次都复现 | 开关不打开 (采样全是关), 端口不监听 | 无: 没有系统授权页, 没有对话框, 没有 toast | 成立, 是根因 |
| H2 端口占用 | `adb shell nc -l -p 7347` 占住端口后点开关 | 是 | 开关回弹, 端口仍是 shell 占着 | 只有一条原始 toast "bind failed: EADDRINUSE (Address already in use)"; 宿主自己的 "AutoJs6 服务启用失败: ..." 提示在 3 次自动运行中有 2 次随 IO 线程上的 UI 异常丢失 | 成立 (提示不可读, 且有一处线程错误) |
| H3 mDNS 注册异常 | 开局域网发现, 让 `register` 抛异常后点开关 | 是 | 开关回弹, 端口不再监听 (监听整体失败) | 只有一条原始 toast (异常消息); 2 次运行中有 1 次同样出现 IO 线程上的 UI 异常 | 成立 (mDNS 失败拖垮监听) |
| H4 恢复监听竞争 | 开 "启动时恢复监听", 上次未正常关闭, 撤销权限后冷启动, 立刻连点两次 | 是 (与 H1 同因) | 冷启动时恢复被静默跳过; 第 1 次点抛异常, 第 2 次点什么都不发生 | 两次都没有任何提示 | 成立, 第 2 次以后的静默是 H1 留下的残留登记 |
| 对照 | 已授权, 端口空闲, 局域网发现关 | 不适用 | 开关打开并保持, 关后再开也正常 | 不适用 | 正常路径无问题 |

## 定位

1. H1: 抽屉开关的切换在 `DrawerMenuToggleableItem.toggle` 里. `JsonSocketServerTool` 没有声明 `isInMainThread`, 所以切换跑在 `Schedulers.single()` (RxSingleScheduler-1) 线程; 客户端模式的 `JsonSocketClientTool` 声明了, 不受影响. `LocalNetworkPermission.request` 在这个线程上调用 `activity.lifecycle.addObserver(...)`, androidx 要求主线程, 于是抛 IllegalStateException. `SocketItemHelper.toggle` 用 runCatching 吞掉异常, 不记日志, 也不提示; 切换结果为失败, 状态同步后开关回到关.
2. 残留登记: `request` 先写 `pending[activity]` 再调用 `addObserver`. 异常发生在两步之间, 登记已写入而观察者没注册, 之后每次点开关都只是往这条登记里追加回调就返回 (不再抛异常). 这个状态一直持续到 MainActivity 被回收. 重启也没用, 因为重启后第一次点仍会走第 1 步. 反馈者说过 "重启手机还是不行", 但这句归属不明, 也可能指 F20, 所以不把它当确证.
3. H2 / H3: `enableLocalServer` 在 IO 线程运行, 出错时 `subscribeServer` 的错误回调也在 IO 线程: 先 toast 原始消息, 再调用 `onConnectionException`. 抽屉里的这个回调调用 `setCheckedIfNeeded(false)`, 进而在 IO 线程通知 RecyclerView 刷新, 偶发 "Cannot call this method while RecyclerView is computing a layout or scrolling". 合成异常交给 CrashHandler, 只记日志; 带 "AutoJs6 服务启用失败: ..." 的 toast 因此丢失. CrashHandler 在同一消息累计超过 4 次后会走崩溃报告并结束进程 (代码路径, 未实测).
4. H3: `discovery.register` 位于开启监听与发布成功之间, 没有异常保护. 它抛出的异常从 Observable.create 冒出, 走 finally 并报错, 已打开的监听随之被关闭. `DevPluginDiscovery.register` 里只有 `registerService` 在 try 内, 构造 NsdServiceInfo (含 `setAttribute`) 的部分不在.

## 关键日志 (10 行内)

```
W/P7Probe: toggle(true) failed on RxSingleScheduler-1
W/P7Probe: java.lang.IllegalStateException: Method addObserver must be called on the main thread
W/P7Probe:     at org.autojs.autojs.permission.LocalNetworkPermission.request(LocalNetworkPermission.kt:51)
W/P7Probe:     at org.autojs.autojs.app.tool.JsonSocketServerTool.connect(JsonSocketServerTool.kt:27)
W/P7Probe:     at org.autojs.autojs.ui.main.drawer.SocketItemHelper.toggle(SocketItemHelper.kt:33)
E/CrashHandler: io.reactivex.exceptions.CompositeException: 2 exceptions occurred.
E/CrashHandler:     java.net.BindException: bind failed: EADDRINUSE (Address already in use)
E/CrashHandler:     Caused by: java.lang.IllegalStateException: Cannot call this method while RecyclerView is computing a layout or scrolling ... app:id/drawer_menu
E/CrashHandler:         at org.autojs.autojs.app.tool.JsonSocketServerTool.subscribeServer$lambda$0(JsonSocketServerTool.kt:54)
E/CrashHandler:     java.lang.IllegalStateException: P7 probe: forced NSD register failure   (H3, 其余同上)
```

## 结论

- 四个嫌疑都成立. H1 与反馈者的现象一致 (API 37, 每次都回弹, 没有任何提示, 重启也不会好), 最可能就是反馈者遇到的情况. 前提是 targetSdk 37 宿主在 API 37 设备上尚未授予 ACCESS_LOCAL_NETWORK. 6.8.0 首次申请它, 升级用户都会走到这一步, 而且因为申请根本没发出, 授权页也不会出现.
- H4 不是独立的竞争问题. 它是 H1 的延续: 恢复监听因缺权限被静默跳过, 加上残留登记, 后续点按全部静默.
- H2 / H3 会出现提示, 但提示是原始异常文本, 或被线程错误吞掉. H3 还会让一个可选功能 (局域网发现) 拖垮整个监听.
- 修复要点 (P7.2): 抽屉切换与权限申请放到主线程; 先注册观察者再写登记, 申请失败要能复位; 错误回调回到主线程, 改为可读的对话框; mDNS 注册失败不影响监听; 管理器显示最近一次失败.
