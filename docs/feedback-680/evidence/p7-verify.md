# P7.3 服务端模式开关回弹: 修复验证

F19 的修复 (P7.2) 在 AVD_API_37.1_16K 与 G8441 上的验证. 复现与定位见 `p7-reproduce.md`.

## 构建与单元测试

- 构建: 69fb9c270a 加本会话 P7.2 修复的隔离克隆 debug 包 (6.8.1, versionCode 6640), 修复涉及的 11 个文件与提交内容逐字节相同. 克隆另有 P7.1 的两处临时探针, 不入库: `SocketItemHelper.toggle` 失败时记 `P7Probe` 日志; `DevPluginDiscovery.register` 在 `files/p7-nsd-throw` 存在时抛异常, 用于模拟 H3.
- 编译: `:app:assembleAppDebug` 通过 (in-process Kotlin, -Xmx12001m). 共享工作区当时有其他会话未编译完的改动, 不能在工作区构建, 所以以隔离克隆的编译为准.
- 单元测试: `ServerStartFailureTest` 6 例 (归类: BindException, 深层 cause 与 CompositeException 里的 EADDRINUSE, 缺权限优先, 其他错误保留文本, cause 成环), `JsonSocketServerToolRetentionTest` 1 例, `StaticReferenceGuardTest` 9 例, 共 16 例 0 失败.
- 脚本: `tools/feedback-680/server_mode_switch_check.py --case normal|h1|h1-fixed|h2|h3|h4|perm-item|flip`. 新对话框的标题从 `strings_server_mode.xml` 读取, 支持带占位符的标题. 每项只输出通过 / 失败与关键数值.

## AVD_API_37.1_16K (API 37, emulator-5612 只读实例)

| 项 | 做法 | 结果 | 关键观察 |
| --- | --- | --- | --- |
| normal | 已授权, 端口空闲, 开后再关 | PASS | 开: 开关 1, 7347 由宿主监听; 关: 开关 0, 不再监听 |
| h1 | 撤销本地网络权限并清除授权标记后点开关 | PASS | 直接弹出系统授权页 (GrantPermissionsActivity). 英文界面的文案是 "Allow AutoJs6 to find, connect to, and determine the relative position of nearby devices?", 用的是附近设备权限组的措辞, 没有出现 "本地网络"; adb 授权后服务端随即监听 |
| h1-fixed | 权限被永久拒绝 (user-set + user-fixed) 后点开关 | PASS | 弹出 "服务端模式需要本地网络权限" 说明框 (截图核对文案与 "取消" / "授权" 按钮); 关闭后开关保持关闭; 管理器 "最近错误" 显示该原因及时间; 再点开关并点 "授权" 打开系统设置的应用信息页 (com.android.settings/SpaActivity); 在该处允许 (由 adb 代替) 后点开关, 开关 1, 端口宿主 |
| h2 | `nc -l -p 7347` 占住端口后点开关 | PASS | 弹出 "端口 7347 已被占用" (常见原因 + "重试"), 不再有原始 toast; 放开端口后点 "重试", 开关 1, 端口宿主 |
| h3 | 开局域网发现, 让 `register` 抛异常后点开关 | PASS | 开关 1, 端口宿主, 抽屉显示监听地址; 只有一条 toast "局域网发现启动失败, 服务端模式仍在监听: ..." |
| h4 | 开 "启动时恢复监听", 上次未正常关闭, 撤销权限后冷启动并连点两次 | PASS | 冷启动时不监听 (缺权限, 记为最近错误, 不在启动时弹申请); 两次点按都弹出系统授权页, 关闭授权页 (视为拒绝) 后都显示权限说明框, 没有静默的点按 |
| perm-item | 先点服务端开关并关闭弹出的申请, 再点抽屉 "本地网络权限" | PASS | 权限条目仍能弹出系统授权页 (修复前这一步无声无息, 见下节) |
| flip | 已授权, 打开后快速关再开 | PASS | 开关 1, 端口宿主 (上一次服务端在 2 秒内停完, 新的监听接上) |

所有项的日志: 0 次开关切换失败, 0 次未捕获异常 (修复前 H2 / H3 有 IO 线程上的 RecyclerView 异常).

## G8441 (Android 9, BH900ASK9E)

同一 debug 包的 arm64-v8a 版 (6640). 测完装回原宿主 5935, md5 与备份一致 (b958b465). Android 9 没有本地网络权限, h1 / h1-fixed / h4 / perm-item 不适用.

| 项 | 结果 | 关键观察 |
| --- | --- | --- |
| normal | PASS | 开: 开关 1, 端口宿主; 关: 开关 0, 不再监听 |
| h2 | PASS | 弹出 "端口 7347 已被占用" (截图核对文案与 "取消" / "重试"), 端口仍由 shell 占着; 放开后点 "重试", 开关 1, 端口宿主 |
| h3 | PASS | 局域网发现注册抛异常时开关 1, 端口宿主, 一条 toast |
| flip | PASS | 快速关再开后开关 1, 端口宿主 |

日志同样是 0 次切换失败, 0 次未捕获异常. 首轮测试时设备停在加密锁屏 (前一个会话的锁屏响铃测试留下), 4 项都没开始; 维护者解锁后重跑, 结果即上表.

## 修复前对照 (群回复的依据)

同一 AVD, 69fb9c270a 加探针的修复前构建 (6640):

- perm-item: 点服务端开关后无授权页, 再点抽屉 "本地网络权限" 也什么都不发生 (FAIL, 开关采样 00, 无授权页 / 对话框 / toast). 日志只有一次切换失败: RxSingleScheduler-1 上 `IllegalStateException: Method addObserver must be called on the main thread`. 第二次申请被残留登记吞掉, 不再抛异常.
- 先点权限条目 (冷启动后不碰服务端开关, 直接点 "本地网络权限"): 弹出系统授权页, 授权后点服务端开关, 开关 1, 端口宿主. 这就是 6.8.0 用户的临时办法: 重开 AutoJs6 后先授权再开服务端模式.

## 说明与未覆盖

- 没有 HyperOS 真机. 反馈者的 HyperOS 4.0.5.0 上权限组的名称与位置未核实, 群回复里按 AOSP 的 "附近的设备" 写, 并给了抽屉权限条目这条不依赖系统页面的路径.
- 真机上的系统授权页由维护者点按; 本轮 G8441 是 Android 9, 不涉及该权限. AVD 上的授权与撤销都用 adb 完成.
- "仅提示一次" 指同一进程内局域网发现失败只 toast 一次; 本轮只触发了一次失败, 没有单独统计重复触发.
