# P8.3 无障碍 "受限设置" 引导: 修复后验证

F20 (红米 K90, HyperOS 4.0.5.0 = Android 17): 系统无障碍页 AutoJs6 显示 "由受限设置控制" 点不动. P8.2 (宿主本地提交 `c5f54df7f0`) 加了从系统无障碍页返回后的说明对话框, 无障碍服务管理器的 "受限设置" 行与启用失败说明里的提示. 复现与机制见 `p8-reproduce.md`.

## 环境

- AVD_API_33 (`-read-only` 实例 emulator-5640): Android 13, Google 版设置.
- AVD_API_36.1_16K (`-read-only` 实例 emulator-5644): Android 16 (SDK 36).
- 宿主: 隔离克隆构建的 debug 6.8.1 / 6640 (`c5f54df7f0` 的工作区内容, x86_64), 每台先卸载再经 "文件" 应用 > 软件包安装程序侧载 (`--fresh`).
- 脚本: `py -3.12 -I -u tools/feedback-680/p8_restricted_settings_check.py -s <serial> --apk <apk> --fresh [--shots DIR]` (只用于模拟器: 会在系统页上点按; 每项一行 PASS / FAIL 与关键数值).
- 构建与单元测试: `:app:assembleAppDebug` + 8 类 81 例 0 失败 (RestrictedSettingsTest 5, A11yServiceControllerTest 22, AutomatorModulesTest 16, EnabledA11yServicesTest 4, MiscStateKeysTest 10, SettingsRegistryGuardTest 8, SettingsStoreStartStrategyTest 7, StaticReferenceGuardTest 9).

## 各项做法

| 项 | 做法 | 通过条件 |
| --- | --- | --- |
| R1 | 卸载后经 "文件" 应用 (内部存储 > Download) 点 APK, 软件包安装程序安装 | packageSource 为 3 (LOCAL_FILE), 系统无障碍开关受限 (API 33 appop deny, API 36 appop default + ECM) |
| R2 | 启动宿主, 脚本 `auto.launchSettings()` 打开系统无障碍页, 点 AutoJs6 条目 (被系统拦下), 返回宿主 | 系统拦截, 宿主在 5 s 内弹出说明对话框 |
| R3 | 点对话框的 "去应用信息" | 打开系统设置里 AutoJs6 的应用信息页 |
| R4 | 同一受限期再走一次 R2 (不点条目) | 对话框不再弹出 |
| R5 | 应用信息页 > 右上角菜单 > "允许受限设置" | appop 变为 allow (API 33 镜像的菜单没有这一项, 改用等效的 shell `cmd appops set ... allow`, 行内注明) |
| R6 | 系统无障碍页打开 AutoJs6 的开关并确认 | 服务启用且已绑定 |
| R7 | 关掉服务, 解锁后再侧载同一 APK (观察项) | 只记录更新后是否重新受限 |
| R8 | 更新带来新的受限期, 再走一次 R2 (不点条目) | 对话框再次弹出 (R7 未装上时跳过) |
| R9 | shell 重新设为受限, 关服务, `pm grant org.autojs.autojs6 android.permission.WRITE_SECURE_SETTINGS`, 脚本 `auto.start()` | 不经系统开关, 服务启用且已绑定 |

结束时脚本关掉服务, 撤销 WRITE_SECURE_SETTINGS, 删除推到设备上的文件; 两台都是 `-read-only` 实例, 关机即丢弃安装.

## 结果 (第五次运行, 定稿)

| 项 | AVD_API_33 (API 33) | AVD_API_36.1_16K (API 36) |
| --- | --- | --- |
| R1 | PASS: packageSource 3, appop deny | PASS: packageSource 3, appop default |
| R2 | PASS: 系统拦截, appop ignore, 对话框弹出 | PASS: 系统拦截 (ECM "App was denied access"), appop ignore, 对话框弹出 |
| R3 | PASS: 前台为 com.android.settings 应用信息页 | PASS: 同左 |
| R4 | PASS: 不再弹出 | PASS: 不再弹出 |
| R5 | PASS: 经 shell (菜单无此项), appop allow | PASS: 经菜单 "Allow restricted settings", appop allow |
| R6 | PASS: 启用且已绑定 | PASS: 启用且已绑定 |
| R7 (观察) | 更新已安装, packageSource 3, appop deny: 重新受限 | 更新已安装, packageSource 3, appop allow: 不重新受限 |
| R8 | PASS: 新受限期再次弹出 | PASS: 新受限期再次弹出 (此时开关并未受限, 见结论末条) |
| R9 | PASS: appop deny 下 WRITE_SECURE_SETTINGS + `auto.start()` 启用并绑定 | PASS: appop default 下 WRITE_SECURE_SETTINGS + `auto.start()` 启用并绑定 |
| 合计 | 8 / 8 PASS | 8 / 8 PASS |

结论:

- 受限时 (两种机制) 从系统无障碍页返回都会弹出说明对话框, "去应用信息" 直达应用信息页; 同一受限期只弹一次, 侧载更新后的新受限期再弹一次.
- 解锁路径: API 36 经应用信息页菜单 "允许受限设置" 解锁后开关可用; API 33 的这个 Google 镜像菜单里没有这一项 (P8.1 已记录), 以 shell 等效操作代替, 之后开关同样可用.
- 写安全设置绕过: 受限状态下 (API 33 deny, API 36 default) 授予 WRITE_SECURE_SETTINGS 后 `auto.start()` 都能直接启用并绑定服务.
- 解锁后侧载更新: API 33 重新受限 (每次侧载更新都要再允许一次), API 36 保持允许, 与 P8.1 一致. API 36 上更新后若服务未开, 从系统页返回仍会按新受限期提示一次 (R8), 即 Q22 所说的情况.

## 运行经过

- 第一, 二次: 调试脚本本身, 未得出结论, 不计.
- 第三次: API 36 的 R2 在 5 s 内未检测到对话框 (单独重跑 R2 通过); R3 因按钮显示为全大写 ("OPEN APP INFO") 而按原文精确匹配失败; R2 的对话框没有关掉, 使 R4 / R8 的判断失真. 修正: 按钮文字不区分大小写匹配, 每次检查后关闭对话框, 超时后再等 10 s 并在行内注明 "late" (第四, 五次都在 5 s 内出现, 没有 late).
- 第四次: API 36 全部 8 / 8 PASS; API 33 除 R7 外通过, R7 的更新没有装上, R8 跳过. 原因: 脚本从 "文件" 应用的 "下载" 视图打开 APK, 经 `com.android.providers.downloads.ui/.TrampolineActivity` 中转, 安装请求带上了文件所有者 (adb push 的 shell, uid 2000) 作为来源, 软件包安装程序报 "Requesting uid 2000 needs to declare permission android.permission.REQUEST_INSTALL_PACKAGES" 后中止. 这是脚本推文件方式的问题, 与宿主无关. 修正: 改为直接打开 内部存储 > Download 目录 (`content://com.android.externalstorage.documents/document/primary%3ADownload`) 再点 APK; 另外安装完成即结束等待 (按 lastUpdateTime), 不再等满 150 s.
- 第五次 (本文结果): 两台全部通过.

## HyperOS

- 968e9f18 (HyperOS 2, OS2.0.9.0, Android 15) 只读探测: 有 ECM 服务 (EnhancedConfirmationManager), AutoJs6 的 ACCESS_RESTRICTED_SETTINGS appop 记录里有一次拒绝 (rejectTime), 说明 HyperOS 保留了 AOSP 的受限设置机制, 解锁与绕过路径大概率适用. 该机上的 AutoJs6 是 adb 安装的 debug 6551 (packageSource 1), 并未受限, 没有走点按流程.
- HyperOS 4 / Android 17 (反馈者的红米 K90) 与真机点按流程: 未验证 (需维护者在真机上侧载并点按).

## 关键输出 (第五次)

```
device emulator-5640 sdk=33 installed host=6640
R5 PASS: via shell (the menu has no Allow restricted settings), appop=allow
R7 OBSERVED: sideloaded=True packageSource=3 appop=deny restricted again=True (P8.1 saw again on sdk 33)
R9 PASS: appop=deny enabled=True bound=True
SUMMARY PASS: 8 / 8
device emulator-5644 sdk=36 installed host=6640
R5 PASS: via menu, appop=allow
R7 OBSERVED: sideloaded=True packageSource=3 appop=allow restricted again=False (P8.1 saw not again on sdk 36)
R9 PASS: appop=default enabled=True bound=True
SUMMARY PASS: 8 / 8
```
