# companion 宿主补丁 Q22 A / Q23 B 的真机复测 (2026-11-16)

子会话 companion-host-fixes (roadmap 49 条之外). 维护者 2026-11-16 13:45 拍板 Q22 A (指定系统安装器) 与 Q23 B (结果页对受限设置的无障碍插件给出说明与入口). 证据等级 E3 (真机, 维护者点按系统确认).

- 宿主: 隔离克隆 (宿主 `0635d217e` 加本卡改动, 即 `7a5929ce9` / `5e741b65a` 的内容; 克隆内 VERSION_BUILD 改为 6641, 与设备原有构建一致) 的 app 风味 debug 构建, md5 `c0af6dde`. 维护者 14:12 同意在 XQ-AT72 与小米平板上覆盖安装 (数据保留, 测后保留本构建); 两台原宿主为 companion-p5-accept 的 debug 6641 (md5 `9042c283`).
- 单测 (克隆, `:app:testAppDebugUnitTest` 的安装入口与伴生包两组): 20 个类 131 个用例 0 失败 (2 个按设计跳过), 含新增 `PackageInstallRouterSystemInstallerTest` 与 `CompanionRestrictedA11yTest`, 以及 `CompanionPackApplyStringsTest`.
- 设备脚本: `tools/companion/device_installer_check.py` (`candidates`: 能处理宿主 APK 意图的应用与选出的系统安装器; `watch`: 从此刻起读 logcat 的活动启动, 宿主发出的每个 APK 意图指定了系统安装器的包名为 PASS, 弹出系统选择为 FAIL; 不点按, 不清日志), `tools/companion/p3c_device_check.py` (导出, 打开, 应用伴生包与读取页面文字).

## Q22 A: 无特权安装不再先弹安装器选择

`device_installer_check.py candidates` (只读):

| 设备 | 能处理 APK `ACTION_VIEW` 的应用 | 选出的系统安装器 |
| --- | --- | --- |
| Sony XQ-AT72 (Android 12) | `com.google.android.packageinstaller`, MT 管理器, 小黑屋 `web1n.stopapp` | `com.google.android.packageinstaller` |
| 小米平板 968e9f18 (HyperOS, Android 15) | `com.android.packageinstaller`, MT 管理器, ES 文件浏览器, APK Inspector 插件, 3-Setup Installer 插件 | `com.android.packageinstaller` |
| Redmi 22120RN86C (MIUI 14, Android 13) | `com.android.packageinstaller`, APK Inspector 插件, 3-Setup Installer 插件 | `com.android.packageinstaller` |
| OnePlus OPD2413 (ColorOS 15) | `com.android.packageinstaller`, MT 管理器, 小黑屋 | `com.android.packageinstaller` |

四台的系统应用里都只有一个安装器, 且持有 `INSTALL_PACKAGES`. 官方插件 APK Inspector 与 3-Setup Installer 也登记了 APK 的打开方式, 接近原生的系统上装了它们同样会让旧版本弹出选择.

XQ-AT72 复测 (未装 3-Setup Installer, 走系统安装器; 维护者点系统 "安装"):

| 入口 | 意图 (logcat `ActivityTaskManager`, 来自宿主 uid) | 结果 |
| --- | --- | --- |
| 文件页安装工作目录中的 APK (Pinyin4j 1.3.2; 与插件中心本地安装同为 `PackageInstallRouter.install` -> `route`) | `pkg=com.google.android.packageinstaller cmp=.../com.android.packageinstaller.InstallStart` | PASS, 无选择, 已装上 |
| 插件安装向导 (Markdown Previewer, 从官方索引下载) | 同上 | PASS, 无选择, 已装上 |
| 伴生包 (内嵌 Pinyin4j 1.3.2, 先卸载该插件; 确认页 "需要在系统页面确认 1 次") | 同上 | PASS, 无选择; 结果 "已应用", 插件已装上且启用, 设置 1 个分类 0 项改变, 文件 4 个未变 |

P5.2 时同一台设备每个插件安装前多一次安装器选择 (`P5-devices-2026-11-16.md`), 改后 3 / 3 直接进入系统安装器.

观察 (与本改动无关, 未深究): 插件中心 "从本地文件安装" 打开的系统选择器 (`com.google.android.documentsui`, `OPEN_DOCUMENT` 带 APK 类型) 里, 维护者没有看到 `Download/aj6-host-fixes/` 下 adb 推入的 APK, 而 MediaStore 中该文件已有记录且类型正确; 选中文件之后才经过本次改动的代码, 因此改用文件页安装验证同一路径.

## Q23 B: 结果页的受限设置提示与入口

小米平板 968e9f18 (HyperOS, Android 15, 3-Setup Installer 1.2.0 已获 Shizuku 授权):

1. 导出内嵌 3-Adapt A11y 1.4.2 的伴生包 (设置只选 console 分类; `pack_inspect.py` structure PASS), `adb uninstall` 该插件, 打开并应用: 确认页为静默安装 (0 次确认), 2 s 装回 1.4.2, `installerPackageName=com.android.shell`, `packageSource=3` (本地文件), 服务未开启.
2. 结果页权限部分 (截图核对): "3-Adapt A11y / 无障碍开关受 "受限设置" 限制", "去应用信息" 按钮, 一行解除方法 ("先在无障碍设置中点一次该服务, 再在应用信息页右上角 "更多" 中选择 "允许受限设置", 然后开启服务"), "打开无障碍设置" 按钮. 设置 1 个分类 0 项改变, 文件 4 个未变.
3. 维护者按入口操作: 在无障碍设置中点一次该服务 (系统记下 rejectTime), 去应用信息 > 更多 > 允许受限设置: `cmd appops get ... ACCESS_RESTRICTED_SETTINGS` 变为 `allow`. 受限设置已解除, 入口与说明有效.
4. 开启服务时 HyperOS 安全中心 (`com.miui.securitycenter/com.miui.permcenter.privacymanager.SpecialPermissionInterceptActivity`) 弹出倒计时, 确认后开关仍关闭. 经维护者同意的诊断: 用 adb 把该服务写入 `enabled_accessibility_services`, 立即可读到, 2 - 4 s 内被系统撤回; 用 `adb install -r` 装同版本 (来源变为 1, appop 仍为 allow) 后再写, 同样被撤回. 平板上另两个插件的服务 (AutoJs4 Runtime, 3-Macaw Speech, 来源 1) 保持开启. 这是 HyperOS 对该应用另有的拦截, 与受限设置无关, 登记为待决 Q34. 无障碍设置已与测前一致; 3-Adapt A11y 留为 adb 装的 1.4.2.
5. 服务未开期间结果页该项保留 (符合设计). 第 4 步的 adb 重装之后, 维护者在结果页点 "打开无障碍设置" 再返回: 插件来源已为 1, 返回时重算后该项消失, 权限部分只剩 "已授予 3 / 未授予 0" (`p3c_device_check.py texts`), 返回时重算的路径有效. "服务开启后消失" 因 HyperOS 拦截无法在该机验证, 由单测 (服务已开启时不提示) 覆盖.

Redmi 22120RN86C (MIUI 14, Android 13) 未复测: 平板已覆盖 "来源为本地文件 -> 提示" 的路径; ColorOS 系统安装器 (来源 0) 不受限, 判断为不提示, 与 P5.2 一致.
