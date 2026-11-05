# P8.1 无障碍服务 "由受限设置控制": 复现与机制核实

F20 (QQ 群 2026-11-05, 红米 K90, HyperOS 4.0.5.0 = Android 17 / API 37): 系统 "无障碍 > 已下载的应用" 里 AutoJs6 显示 "由受限设置控制", 灰色点不动; "上午还能用", "以前有时重新授权一下就行".

## 环境

- AVD_API_33 (`-read-only` 实例 emulator-5640): Android 13, TE1A.240213.009, 安全补丁 2024-03-01, Google 版设置.
- AVD_API_36.1_16K (`-read-only` 实例 emulator-5644): Android 16 (SDK 36), BE4B.251210.005, 安全补丁 2026-01-05.
- 宿主: 6.8.0 正式包 (versionCode 5282, API 33 预装) 与当前 HEAD 的 debug 包 (versionCode 6640).
- 侧载路径: 把 APK 推到 `/sdcard/Download`, 在 "文件" 应用里点开, 经 "软件包安装程序" 安装或更新. shell 直接拉起安装程序会被拒 (uid 2000 没有 REQUEST_INSTALL_PACKAGES), 所以在 AVD 上用 `input tap` 操作界面.
- 状态读取: `cmd appops get org.autojs.autojs6 ACCESS_RESTRICTED_SETTINGS` (shell 身份), `dumpsys package` 的 packageSource; 宿主视角用 RunIntentActivity 跑探针脚本 (临时, 不入库).

## 结果

### API 33 (Android 13 机制: 安装时写 appop)

| 步骤 | packageSource | appop | 无障碍列表 | 说明 |
| --- | --- | --- | --- | --- |
| adb 安装 5282 | 0 (UNSPECIFIED) | default (等同允许) | "AutoJs6 / Off" | 可正常打开 |
| 经文件应用侧载升级到 6640 | 3 (LOCAL_FILE) | deny | "AutoJs6 / Off" (外观正常, 不变灰) | 点进去弹 "Restricted setting / For your security, this setting is currently unavailable.", appop 变为 ignore |
| 应用信息页右上角 | | ignore | | 没有出现菜单 (按 AOSP 源码 appop 为 ignore 时应显示 "Allow restricted settings"; 本镜像未出现, 原因未查明) |
| shell `cmd appops set ... allow` | 3 | allow | 开关页可打开 | 与菜单解锁等价 |
| 解锁后再次侧载 (同版本覆盖) | 3 | deny | 点进去又弹受限对话框 | **侧载升级会重新受限** |
| 受限时 `adb install -r` | 0 | deny | | adb 覆盖安装不会解除 |
| 受限时 `settings put secure enabled_accessibility_services` + `accessibility_enabled 1` | | deny | 服务被绑定运行 | 写安全设置能绕过 |

### API 36.1 (Android 15+ 机制: EnhancedConfirmationManager)

| 步骤 | packageSource | appop | 无障碍列表 | 说明 |
| --- | --- | --- | --- | --- |
| 全新侧载安装 6640 | 3 | default (由安装来源隐式决定受限) | "AutoJs6 / Controlled by Restricted Setting", 灰色 | 与 F20 截图一致 |
| 点该条目 | 3 | ignore | | 弹 "App was denied access" 对话框, 带 "Learn how to allow access" |
| 应用信息页右上角 > "Allow restricted settings" | 3 | allow | "AutoJs6 / Off" | 解锁后可正常打开 |
| 解锁后经文件应用侧载更新 | 3 | allow | "AutoJs6 / Off" | **更新不会重新受限** (与 API 33 不同) |
| shell 把 appop 改回 default | 3 | default | 又变成 "Controlled by Restricted Setting" | 卸载重装会回到 default, 即重新受限 |
| 受限时 `adb install -r` | 1 (OTHER) | default | 仍是 "Controlled by Restricted Setting" | adb 覆盖安装不会解除 |
| shell `cmd appops set ... allow` | 1 | allow | "AutoJs6 / Off" | shell 可直接解除 |
| 受限时写安全设置 (同上) | 3 | default | 服务被绑定运行, 无 "Skipping" 日志 | 写安全设置能绕过 |

### 宿主自身能读到什么 (两台一致)

| 途径 | API 33 | API 36.1 |
| --- | --- | --- |
| `AppOpsManager.unsafeCheckOpNoThrow("android:access_restricted_settings", ...)` | SecurityException (需要 MANAGE_APPOPS 等) | SecurityException (需要 MANAGE_APPOPS / GET_APP_OPS_STATS / MANAGE_APP_OPS_MODES) |
| `getSystemService("ecm_enhanced_confirmation")` | null (无此服务) | 有服务, `isRestricted` 抛 SecurityException (需要 MANAGE_ENHANCED_CONFIRMATION_STATES) |
| `PackageManager.getInstallSourceInfo(pkg).getPackageSource()` | 可读 (3) | 可读 (3 / 1) |
| `PackageInfo.lastUpdateTime` | 可读 | 可读 |

结论: 第三方应用 **无法直接读出** 自己是否受限. 只能用旁证: SDK >= 33, packageSource 为 LOCAL_FILE (3) / DOWNLOADED_FILE (4), 加上 "从系统设置页返回后服务仍未启用". 旁证会漏判: 受限后再 adb 覆盖安装, packageSource 变成 0 / 1, 但仍受限. shell 身份 (adb, Shizuku, Root) 可以用 `cmd appops get` 精确读取, 用 `cmd appops set ... allow` 直接解除.

## 各系统的触发条件, 检测与解锁路径

| 系统 | 触发条件 | 系统页表现 | 解锁路径 | 核实情况 |
| --- | --- | --- | --- | --- |
| Android 12 及以下 | 无此机制 | | | 不适用 |
| Android 13 (API 33) | 经文件管理器 / 浏览器下载等 "软件包安装程序" 界面安装或更新 (packageSource 3 / 4); 商店与 adb 安装不受限 | 条目外观正常, 点开后弹 "受限设置" 对话框 | 先点一次被拦的开关, 再到 应用信息 > 右上角 ⋮ > "允许受限设置" (锁屏有密码时要验证) | 触发与重新受限: AVD 已核实; 菜单解锁: AVD 镜像未出菜单, 未核实, shell 等价操作已核实 |
| Android 14 (API 34) | 同 Android 13 (AOSP 源码) | 同上 | 同上 | 未核实 (无 AVD) |
| Android 15 / 16 (API 35 / 36) | 同上, 改由 EnhancedConfirmationManager 按安装来源判定 | 条目直接变灰, 标 "由受限设置控制" | 先点一次灰色条目 (弹 "应用被拒绝访问"), 再到 应用信息 > ⋮ > "允许受限设置" | API 36.1 AVD 已核实; 解锁后更新不再受限, 卸载重装会再次受限 |
| HyperOS (Android 15 起) | 同 AOSP (公开资料) | 截图与 API 36 一致 | 设置 > 应用设置 > 应用管理 > AutoJs6 > 右上角 ⋮ > "允许受限设置" (cleanbrowsing.org, github.com/jakobholmelund/hyper-vip, community.ikeymonitor.com) | 未核实 (未在 HyperOS 真机上操作) |
| Android 17 / HyperOS 4.0.5.0 | 未知 | F20 截图显示 "由受限设置控制" | 推测同上 | 未核实; 解锁后更新是否重新受限未核实 |

替代路径 (不经过系统开关页):

- ADB 授予 `adb shell pm grant org.autojs.autojs6 android.permission.WRITE_SECURE_SETTINGS` 后, 宿主用 "修改安全设置" 方式启用. API 33 / 36.1 AVD 上受限时也能启用; HyperOS / Android 17 未核实. 注: dev.moe/en/3030 称 Android 15 上写安全设置不能绕过, 与 API 36.1 AVD 的结果不符, 可能与厂商系统有关.
- Shizuku / Root: 宿主现有的 Shizuku / Root 启用方式走同样的安全设置写入, 同理可绕过 (未逐一实测); 也可执行 `cmd appops set org.autojs.autojs6 ACCESS_RESTRICTED_SETTINGS allow` 直接解除.

## "上午还能用" 的可能解释 (均未在反馈者机器上核实)

1. 按 Android 13 / 14 的行为, 每次经文件管理器侧载升级都会重新受限 (API 33 已核实). 若 HyperOS 4 沿用这一点, 反馈者当天侧载升级 (F19 提到 "升级到 6.8") 后就会受限.
2. 按 Android 15+ 的行为, 解锁后的更新不会重新受限 (API 36.1 已核实), 但卸载重装会.
3. 之前是用 ADB / Shizuku / Root 写安全设置启用的 (能绕过限制, 系统页不需要可点), 服务停掉后改从系统页开启才第一次碰到限制.

## 关键输出 (10 行内)

```
[33] after sideload: packageSource=3  ACCESS_RESTRICTED_SETTINGS: deny
[33] after appops allow + sideload again: ACCESS_RESTRICTED_SETTINGS: deny
[36] fresh sideload: packageSource=3  ACCESS_RESTRICTED_SETTINGS: default  -> "Controlled by Restricted Setting"
[36] after "Allow restricted settings" + sideload update: packageSource=3  ACCESS_RESTRICTED_SETTINGS: allow  -> "Off"
[36] adb install -r while restricted: packageSource=1  ACCESS_RESTRICTED_SETTINGS: default  -> "Controlled by Restricted Setting"
[36] host probe: opErr=SecurityException ... MANAGE_APPOPS ... ; ecmErr=SecurityException ... MANAGE_ENHANCED_CONFIRMATION_STATES
```

logcat 里没有比上面更有用的行 (API 36.1 只有 EnhancedConfirmationService 的 "The packageName should not be null." 警告, 与本问题无关).

## 对 P8.2 的输入

- 检测只能用旁证: SDK >= 33 且 packageSource 不是 STORE (2), 并且从设置页返回后服务仍未启用. 同一次受限期只提示一次, 用 lastUpdateTime 作为受限期的标识.
- 对话框给三条出路: 应用信息页 (允许受限设置), ADB / Shizuku / Root 启用, 说明文档. 写安全设置的方式在两台 AVD 上都能绕过.
- 有 Shizuku / Root 时可精确读取并自动解除: 登记为待决 (见看板), 不在本期实施.
