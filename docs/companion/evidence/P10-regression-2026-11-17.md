# P10.1 证据: 全链路回归 (2026-11-17, companion-p10-close)

条目: ROADMAP P10.1. 两条链路: (一) 设备导出 -> 命令行部署到两台设备; (二) 命令行制作 -> 设备内向导应用. 另补测无人值守入口的反向检查里上一批没测到的 4 项. 证据等级 (附录 E): 模拟器 E2, 真机 E3. 本文不含任何设置值, 令牌或口令 (R4), 只有计数, 包名与结果.

## 被测版本与工具

- 宿主: 隔离克隆 `E:/.cache/companion-p10-close` (master `9f290c3c0`, 含 `37c92fcc9` 的 `plugins` 能力与全部伴生包提交) 的 debug 构建, versionName 6.8.1; 克隆内把 VERSION_BUILD 临时改为 6643 (共享工作区未改), 以便覆盖安装真机上的 6641. `assembleAppDebug` + `assembleAppDebugAndroidTest` (`--no-daemon`, in-process Kotlin) 18 分钟成功: universal 53231700 字节, x86_64 51915500 字节, 测试包 7517516 字节. 本次回归没有改宿主代码 (只修正一处 KDoc, 见 "发现").
- 命令行: AutoJs6-Companion-CLI `788ef49` (1.1.0), Node.js 24.15.0.
- 设备脚本: `tools/companion/device_pack_check.py` (导出, 制作的包的向导应用), `device_deploy_matrix.py` (多台部署, 核对, 还原), `device_unattended_check.py` (反向检查, 口令), `pack_inspect.py`. 本次对脚本的三处修正见 "工具修正".

| 设备 | 系统 | 序列号 | 用途 |
| --- | --- | --- | --- |
| 模拟器 API 35 (临时 AVD `companion_p10_src`) | `system-images;android-35;google_apis;x86_64` | emulator-5810 | 链路一导出, 链路二向导应用 |
| 模拟器 API 35 (临时 AVD `companion_p10_dst`, 全新, `-wipe-data`) | 同上 | emulator-5812 | 链路一部署目标, 反向检查 |
| Redmi 22120RN86C | MIUI 14 (V140), Android 13 (API 33) | bek749scrwv4wo8h | 链路一部署目标 |
| OnePlus OPD2413 | ColorOS 15 (V15.0.1), Android 15 (API 35) | 63751f63 | 链路一部署目标 |

真机由维护者选定 (两台都用), 同意覆盖安装 6643 并保留数据; 测前备份原 APK, 测后装回并逐项核对 (见 "真机测前测后").

## 链路一: 设备导出 -> 命令行部署

### 导出 (emulator-5810)

`device_pack_check.py host --root <克隆>`, `plugins --install three.color.picker@58,mcp.server@256,three.stamp.mail@162` (官方发布, sha256 核对), 3-Prism Camera 40 的 x86_64 安装包 (官方发布, sha256 核对), `seed --mcp` (16 个非默认设置值与 MCP Server 的测试令牌和端口), adb 授予 9 项权限与无障碍服务, 然后 `export --embed three.color.picker,three.prism.camera,mcp.server --manifest-only three.stamp.mail --plugin-settings mcp.server --password` (宿主导出向导的导出器, 仪器测试 `CompanionPackDeviceTest.exportSample`):

- 包 5901818 字节, 导出 551 ms 拉回; `pack_inspect.py` 与命令行 `inspect` 都为 `structure: PASS (0 problems)`.
- 插件 4 个: 3-Color Picker 2.0.1 (58), 3-Prism Camera 1.0.0 (40, 只含 x86_64), MCP Server 1.3.0 (256) 内嵌; 3-Stamp Mail 2.1.0 (162) 仅清单.
- 设置: 29 个分类与 MCP Server 的插件设置, 加密部分带口令槽 (口令由测试生成, 只在 `WORK/password.txt`); 权限 9 项 (源设备已授予的, D14) 与无障碍服务; 文件 4 个 (`p5-fixture/`).

### 部署 (`device_deploy_matrix.py --test-dir p5-fixture`)

| 轮 | 设备与选项 | 结果 |
| --- | --- | --- |
| A 首次 | emulator-5812 (全新), Redmi, OnePlus 同时; `--host-apk` universal 6643, 口令经环境变量, `--categories console --no-plugin-settings` | 退出码 0, 38 s, done 3 / 3 |
| B 全量 | emulator-5812; `--plugin-settings mcp.server`, 默认分类加口令能打开的加密部分 | 退出码 0, 17 s, done |
| C 再次 | 三台同时; `--host-apk` 同上, `--no-settings` | 退出码 0, 16 s, done 3 / 3, 宿主与插件全部 SKIPPED |

| 设备 | 首次 (A) | 宿主一步 | 插件 | 入口任务 | 设置 (A) | 文件 | 前台窗口 | 再次 (C) |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| emulator-5812 | 23.9 s | 安装 1.1 s | 4 个 INSTALLED (仅清单从索引) | 3.1 s (路线 write, 瘦身包 10635 B) | console, 0 项改动 | 4 WRITTEN | 0 | 11.8 s |
| Redmi | 37.1 s | 6641 -> 6643, 2.7 s | Color Picker 内嵌, Prism Camera ABI 不符改下载 arm64-v8a, MCP Server 同版本跳过, Stamp Mail 从索引 | 12.3 s (write) | console, 0 项改动 | 4 WRITTEN | 0 | 15.9 s |
| OnePlus | 29.1 s | 6641 -> 6643, 2.3 s | 同 Redmi | 2.2 s (write) | console, 0 项改动 | 4 WRITTEN | 7 (3 组 ColorOS 安装界面, 维护者点 3 次 "安装") | 13.8 s |

核对 (`check`, 每台设备逐项, 全部 PASS):

- 插件: 版本与来源同包和测前快照相符 (内嵌 / ABI 不符改下载 / 同版本跳过 / 仅清单从索引), 其他插件未改动; 再次部署全部 `INSTALLED_SAME / SKIPPED`.
- 权限: 10 项授予 (9 项 + 无障碍) 都为 GRANTED, 设备读数 (`appops`, `dumpsys package`, `deviceidle`, 通知监听, 无障碍设置) 与 AutoJs6 自己的读取一致; 10 s 后无障碍服务仍开启 (结果 `ALREADY_ON`); 宿主结果 `missing` 为空.
- 设置: 轮 A 三台只导入 console (左出 28 个分类, 0 个插件设置), `undo` 可用; 轮 B 模拟器导入 28 个分类 + MCP Server 插件设置 (written 18, changed 16), `password used`.
- 文件: 轮 A 4 个 WRITTEN (`/sdcard/Scripts/p5-fixture`), 轮 B / C 4 个 UNCHANGED.
- 两个 inbox 都已清空; 部署后没有对话框留在前台.

其他:

- 口令 (二期-4): 三轮的命令行输出 (JSON 与进度) 与三台设备的 logcat (emulator-5812 约 11.6 M, Redmi 约 46.4 M, OnePlus 约 4.6 M 字符) 里都没有口令.
- 普通应用调用入口 (二期-7): 三台都得到 SecurityException (Redmi uid 10778, OnePlus uid 10432, 模拟器同样).
- "撤销上次导入" (二期-8): 三台部署后都可撤销 (states 为 import); 模拟器由脚本撤销后为 none; 两台真机由维护者在设备上撤销后为 none.

### 真机测前测后

`snapshot --backup` 记录测前状态并拉回原宿主 APK; 测后 `restore --host-backup --pack` (宿主 `install -r -d` 装回, 卸载本次装上的插件, 写回权限与无障碍设置, 删除测试目录) 与 `diff`:

| 设备 | 测前 | 测后 |
| --- | --- | --- |
| Redmi | AutoJs6 6641 (md5 85e234f4), 59 个插件, 无障碍 1 个服务 (不含 AutoJs6), appops / pm / deviceidle / 通知监听如快照, 无测试目录 | 相同 (`same as before`); 卸载 3-Color Picker, 3-Prism Camera, 3-Stamp Mail |
| OnePlus | AutoJs6 6641 (md5 91844af8), 33 个插件, 无障碍 0 个服务, 其余如快照, 无测试目录 | 相同 (`same as before`); 卸载同上三个 |

设置的 console 导入 0 项改动, 且已由维护者撤销. 两台的宿主数据保留.

## 链路二: 命令行制作 -> 设备内向导应用

制作 (命令行 1.1.0):

```shell
autojs6-companion build p10-built.aj6pack --plugins-file plugins.txt --abi x86_64 --settings p5-sample.aj6pack --permissions p5-sample.aj6pack --files-dir files --name "P10 build check"
```

`plugins.txt` 为 `three.color.picker`, `mcp.server`, `pinyin4j@40`, `three.stamp.mail manifest-only`; 设置与权限取自链路一的导出包 (加密部分带口令槽); 文件 4 个 (`p10-build/`, 含非 ASCII 文件名). 结果 4417095 字节, 自检 2.5 s; 宿主一栏为 `NAMED` 6.8.1 (6643, 取自设置归档, T45), 来源设备 `autojs6-companion 1.1.0` / x86_64; 命令行 `inspect` 与 `pack_inspect.py` 都为 `structure: PASS (0 problems)`.

向导应用 (emulator-5810, 即导出端, 设备密钥保留; 仪器测试 `CompanionPackDeviceTest.applyWithoutSystemConfirmations`, 不点按):

| 步骤 | 结果 |
| --- | --- |
| `use --pack p10-built.aj6pack` | PASS: 包检查 0 问题; 仅清单的 3-Stamp Mail 已装同版本 162 |
| `fresh` | PASS: 三个内嵌插件按包内 APK 重装, 宿主 `pm clear`, 补授包内 9 项权限与无障碍 |
| `apply --run p10-first --settings all` | 19 / 19 PASS: 校验 4.3 s, 应用 2.1 s; 计划安装 0, 系统确认 0; 4 个插件跳过 (同版本) 且开关为开; 权限 DONE, 无障碍 ALREADY_ON; 设置 29 个分类导入 (written 19, changed 16), 18 / 18 值与包一致, 加密的 `credentials` 1 / 1 由本设备密钥在 `pm clear` 后打开; MCP Server 20 / 20 叶子与包一致; 4 个文件 WRITTEN 且与包一致 |
| `conflicts --paths p10-build/main.js`, `again --run p10-again2` (覆盖) | 9 / 9 PASS: 插件跳过, 设置 changed 0 且仍与包一致 (含加密 1 / 1), `main.js` OVERWRITTEN 且旧内容进回收站, 其余 3 个文件 UNCHANGED |

## 反向检查补测 (P6.2 / P6.4, `device_unattended_check.py negative`)

上一批 (P9.1) 在单台模拟器上应用同一设备导出的包, 任务几百毫秒完成, busy / info-shows-task / cancel / interrupted 没有测到. 本次在 emulator-5812 上 `-wipe-data` 后只装宿主 6643 (授予所有文件访问), 源包换成命令行制作的大包: 链路一导出包的设置归档 (加密, 口令) 加两个 300 MB 随机文件, 629347299 字节 (`build --settings ... --files-dir ...`, 自检 40.1 s). 瘦身包仍带这 600 MB 文件, 任务的整包校验持续数秒.

结果 22 / 22 PASS: `apply-no-arg`, `apply-bad-name`, `apply-unknown-extra`, `apply-bad-policy`, `apply-int-extra`, `apply-bad-plugins`, `apply-plugins-without-settings` (以上 BAD_ARGUMENT), `apply-missing-pack` (NOT_FOUND), `apply-missing-password-file` (PASSWORD_FILE_MISSING), `unknown-method` (UNKNOWN_METHOD), `status-unknown-task` (NO_TASK), `status-bad-id`, `status-bad-wait`, `cancel-no-id` (BAD_ARGUMENT), `apply-empty-password` (PASSWORD_EMPTY, 口令文件已删), `apply-invalid-pack` (INVALID_PACK, MANIFEST_NOT_FIRST), `task-invalid-pack` (任务 failed INVALID_PACK, HASH_MISMATCH), 以及上一批未测到的 `busy` (STARTED 后第二个 apply 得到 BUSY 且 taskId 相同), `info-shows-task` (info 列出该任务, phase verify), `cancel` (cancelRequested true, 任务在 verify 中结束为 cancelled / CANCELLED), `cancel-finished` (已结束的任务 cancelRequested false), `interrupted` (任务运行 1 s 后 `am force-stop`, status 为 failed / INTERRUPTED, "The process of AutoJs6 ended during verify").

脚本的 `negative` 共有上列 22 项检查; P9.1 证据记为 "19 / 23", 与脚本的项数不符 (该轮未测到的仍是这 4 项). 至此 22 项都有通过的结果. `secrets` 4 / 4 PASS (logcat 11037857 字节, 任务记录 3 条, 私有 inbox 无口令文件).

## 工具修正 (`tools/companion/`, 不涉及宿主与命令行代码)

- `device_deploy_matrix.py`: 全局选项 `--test-dir` (默认 `aj6-companion-p8`), 让导出向导的夹具目录 `p5-fixture` 也能作为测试目录核对与还原.
- `device_pack_check.py apply`: 设备上的包大小与本机不同时也重新推送. 起因: 导出后被 `emu kill` 强关的模拟器重启后该文件变为 0 字节, 刚开机时 `use` 的删除因外部存储未就绪而落空, 旧逻辑只看文件是否存在, 应用时报 `NOT_A_ZIP`.
- `device_pack_check.py fresh`: `pm clear` 之后补授包内全部 adb 能授予的权限 (P8.2 的表: 新增 `write_system_settings`, `project_media`, `ignore_battery_optimizations`, `notification_access`) 与无障碍服务. 起因: 包有 9 项权限时, 未补授的条目让向导打开权限页等用户操作 (设计内行为), 仪器测试 10 分钟超时.
- `device_pack_check.py conflicts`: 包内已有的路径原样使用 (此前一律放进 `p5-fixture/`, `use` 的包有自己的目录时冲突文件放错位置, 覆盖分支测不到).

## 发现

- 没有发现伴生包代码 (宿主 `core/companion/`, `external/companion/`, 命令行 `src/`) 的缺陷.
- `CompanionUnattendedReport.PasswordUse.USED` 的 KDoc 写 "口令打开了加密部分, 并已勾选", 实现 (`CompanionUnattended.checkPassword`) 与契约第 154 行都只表示 "口令能打开归档的加密部分", 与是否勾选无关 (轮 A 只导入 console 时为 `used`). 行为符合契约, 只更正 KDoc.
- ColorOS 15 仍为每个设备上原本没有的插件显示一组安装界面 (本次 3 组, 与 P8 相同); MIUI 14 (已开 "USB 安装") 与模拟器 0 次.
