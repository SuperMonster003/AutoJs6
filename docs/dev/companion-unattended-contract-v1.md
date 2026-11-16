# 伴生包无人值守契约 v1 (companion-unattended-contract-v1)

本文是 [ROADMAP.md](../companion/ROADMAP.md) 附录 G 契约草案的正式版 (P6.2), 规定 PC 经 adb 在设备上应用伴生包 (`.aj6pack`, 格式见 [pack-format-v1.md](../companion/pack-format-v1.md)) 的入口: 授权名, 门控, 四个方法的参数与应答, 结果码, 文件进入 inbox 的两条路线, 任务记录与结果 JSON. 读取方是命令行 `autojs6-companion deploy` (P7.5) 与设备检查脚本 `tools/companion/device_unattended_check.py` (P6.5).

- 源码路径相对 `app/src/main/java/org/autojs/autojs/`: provider 在 `external/companion/CompanionPackProvider.kt`; 执行器在 `core/companion/unattended/`: `CompanionUnattendedContract.kt` (常量, 结果码, 参数校验, JSON 写法), `CompanionUnattended.kt` (四个方法与任务运行), `CompanionUnattendedSteps.kt` (应用引擎各步骤的无界面实现), `CompanionUnattendedTasks.kt` (任务记录), `CompanionUnattendedReport.kt` (结果 JSON). 单测在 `app/src/test/java/org/autojs/autojs/core/companion/unattended/`.
- 决策编号 (D / T / Q / R) 见 ROADMAP. 本文定稿 T13 (按 Q26 改为两条写入路线), T26, 以及派生决策 T32 - T35.
- 版本规则: 契约版本 `contract` 为 1. v1 之内只增不改: 可以新增应答字段, 结果码与阶段名, 客户端忽略不认识的字段, 把不认识的结果码当作失败. 字段改名, 删除或含义改变时升到 v2. 新增的 extra 由 `info` 的 `features` 声明 (T44): 旧宿主会以 `BAD_ARGUMENT` 拒绝不认识的 extra, 客户端用之前先查 `features`.

## 1. 入口与门控 (R2, T32)

- 授权名 `<宿主包名>.companion`, 官方宿主为 `org.autojs.autojs6.companion`. provider 只声明在 app 风味的清单 (`app/src/app/AndroidManifest.xml`, `app/src/appTarget37/AndroidManifest.xml`), 打包应用 (inrt) 没有这个入口 (T32).
- provider 导出且不设权限; 门控在代码里: `call()` 与 `openFile()` 只接受 `Binder.getCallingUid()` 为 2000 (shell) 或 0 (root) 的调用, 其他调用方 (包括宿主自己与任何应用) 一律抛 `SecurityException`. `query` / `insert` / `update` / `delete` / `getType` 什么都不做.
- 宿主未运行, 被 `am force-stop` 停止, 或全新安装后从未启动 (`stopped=true`) 时, 一次 `content call` 就会把它拉起并清除 stopped 状态 (P6.1 (b), 模拟器 API 24 / 30 / 35 实测), 客户端不需要先启动宿主. 全新安装后的首次启动较慢: 负载高时可能超过系统等待 provider 发布的时限 (约 10 s, 系统日志 `timeout publishing content providers`, 宿主进程被结束, `content call` 输出异常文字); 客户端对 `info` 的这类失败重试 (推荐 3 次, 间隔 2 s), 第二次启动已不受影响.

## 2. 调用形式与应答 (T26)

```
adb shell content call --uri content://org.autojs.autojs6.companion --method <方法> [--arg <值>] [--extra <键>:<类型>:<值> ...]
```

- 应答是只有一个键 `json` 的 Bundle, adb 打印为一行 `Result: Bundle[{json=<JSON>}]`. 客户端去掉前缀 `Result: Bundle[{json=` 与末尾的 `}]` 后整体按 JSON 解析, 不按 `, ` 拆分 Bundle.
- JSON 只含 ASCII: U+0020 - U+007E 以外的字符写作 `\uXXXX` (经 `SettingsJson` 写出后再转义), 不含换行, 因此 adb 在任何代码页下都原样输出.
- 每个应答的前三个字段固定为 `contract` (整数, 1), `ok` (布尔, 只有 `OK` 与 `STARTED` 为 true), `code` (结果码, 第 3 节); 被拒绝的应答随后是 `detail` (英语短句, 第一个词通常是出错的参数名, 例如 `arg: no such file in the inbox`), 再后面是各方法的字段.
- 除门控外, 错误都以结果码返回, 不抛异常: `adb shell content call` 在 provider 抛异常时退出码仍为 0, 只打印异常文字. 客户端遇到不以 `Result: Bundle[` 开头的输出时, 按 "入口不可用" 处理 (`SecurityException` 说明调用方不是 shell / root; `Could not find provider` 说明宿主未安装或版本不含本入口).
- extras: `apply` 的四个 extra 都用字符串类型 `s`; `status` 的 `wait` 可以用 `i`, `l` 或 `s`. 契约内的值都不含 `:` (文件名与分类 id 的字符集不含它), 客户端不需要处理 `--extra` 值里的冒号.

## 3. 结果码

| 结果码 | ok | 出现于 | 含义 |
| --- | --- | --- | --- |
| `OK` | true | info, status, cancel; 任务的 `code` | 成功; 任务: 正常结束 (逐项结果仍可能含问题, 见 `result.clean`) |
| `STARTED` | true | apply | 任务已开始, 应答带 `taskId` |
| `BUSY` | false | apply | 已有任务在运行, 应答带该任务的 `taskId` (同一时间只允许一个任务) |
| `NOT_FOUND` | false | apply | inbox 中没有 `arg` 指定的伴生包 |
| `INVALID_PACK` | false | apply; 任务的 `code` | 伴生包结构或校验不合格, `detail` 为 `CompanionPackException.Reason` 名 (pack-format-v1 第 6 节, 例如 `MANIFEST_NOT_FIRST`, `ENTRY_DIGEST_MISMATCH`). apply 同步时只读 `pack.json`, 条目大小与摘要在任务的 `verify` 阶段校验 |
| `BAD_ARGUMENT` | false | 全部 | 参数不合格: 不认识的 extra, 类型不是字符串, 文件名不合格, 未知部分名或分类 id, `filePolicy` 不是 `skip` / `overwrite`, `wait` 不是非负整数, 任务 id 不合格, 口令文件超过 4096 字节或不可读 |
| `UNKNOWN_METHOD` | false | 全部 | 方法名不是 `info` / `apply` / `status` / `cancel` |
| `NO_TASK` | false | status, cancel | 没有该 id 的任务记录; status 省略 id 且从未有过任务 |
| `PASSWORD_FILE_MISSING` | false | apply | `passwordFile` 指定的文件不在 inbox 中 |
| `PASSWORD_EMPTY` | false | apply | 口令文件为空 (去掉末尾换行后) |
| `PASSWORD_WRONG` | false | 任务的 `code` | 口令打不开归档中需要口令的加密部分; 任务在做任何修改之前结束 (T34) |
| `INTERRUPTED` | false | 任务的 `code` | 任务运行中宿主进程结束 (被系统回收, force-stop, 崩溃); `detail` 为 `The process of AutoJs6 ended during <阶段>`. 已完成的部分保留, 客户端可以重新推送并 apply |
| `CANCELLED` | false | 任务的 `code` | 任务因 `cancel` 停在两部分之间 (已完成的部分保留) |
| `INTERNAL_ERROR` | false | 全部; 任务的 `code` | 宿主内部错误, `detail` 为阶段与异常类名 (不含消息文字, 以免带出路径之外的内容) |

## 4. 文件进入 inbox (T13, Q26)

伴生包与口令文件由 PC 放进 inbox, `apply` 只接受 inbox 中的文件名: 1 - 128 个字符, 首字符为字母或数字, 其余为字母, 数字, `.`, `_`, `-`, 不含 `..`. 没有路径, 所以入口不读 inbox 以外的文件. P6.1 实测 (证据 `docs/companion/evidence/P6-2026-11-16.md`) 发现 `adb push` 到 `Android/data/<包名>/files/companion/inbox/` 不是在所有版本上都可行, 因此有两条路线, 宿主两条都接受, `apply` 先找私有 inbox, 再找外部 inbox:

| 路线 | 命令 | 目录 | 可用性 (实测) |
| --- | --- | --- | --- |
| 私有 inbox (首选) | `adb exec-in content write --uri content://<授权名>/inbox/<文件名> < <本地文件>` | `noBackupFilesDir/companion/inbox` (只有宿主可读) | 设备上的 `content` 工具有 `write` 命令时可用: API 30 / 35 有, API 24 没有. 客户端以 `adb shell content` 的用法文字是否含 `content write` 判断 |
| 外部 inbox | 先调用 `info` (宿主建好目录), 再 `adb push <本地文件> <info.inbox>/<文件名>` | `getExternalFilesDir(null)/companion/inbox`, 即 `/sdcard/Android/data/<包名>/files/companion/inbox` | API 24 可用 (sdcardfs, 宿主未运行时 push 也行); API 31 起要先 `info`: shell 先建的目录宿主看不到; API 30 (Android 11) 的 shell 没有 `ext_data_rw` 组, 无法写入 `Android/data`, 只能用私有 inbox |

- 私有 inbox 只接受写入: `openFile` 的路径必须是 `inbox/<文件名>`, 模式为 `w` 或 `wt` (adb 的 `content write` 用 `w`), 其他一律 `FileNotFoundException`; 不能经 provider 读回任何文件.
- **写入的做法与完成的判定** (P6.5 实测): `adb exec-in` 在 PC 端的数据发完就断开连接, adbd 随之结束设备上的命令, 小文件时 `content` 工具常常还没打开文件就被结束 (文件不出现, 紧接着的 `apply` 得到 `NOT_FOUND`). 因此远端命令用 `head -c <字节数>` 读取确切的字节数再交给 `content write`, PC 端写完数据后保持连接 (不关闭标准输入), 轮询 `info`, 直到 `inboxFiles` 里出现该文件 (`route` 为 `write`) 且 `size` 等于本地文件大小, 再关闭连接:

  ```
  adb exec-in "head -c <字节数> | content write --uri content://<授权名>/inbox/<文件名>"   (标准输入为文件内容, 写完后保持打开)
  adb shell content call --uri content://<授权名> --method info                         (重复, 直到 inboxFiles 列出该文件的完整大小)
  ```

  宿主把写入中的文件放在隐藏名 `.<文件名>.part` 下 (`apply` 与 `info` 都看不到), 写入方关闭描述符后才改名为 `<文件名>`, 写入方出错或进程结束时删除, 所以 `inboxFiles` 中出现的文件一定是完整的. 推荐超时 30 s 加每 MB 1 s (模拟器上 49 MB 约 15 - 45 s). `adb shell content write ... < 文件` 不能代替 `exec-in`: Windows 上的 adb 按文本读取 `shell` 的标准输入, 遇到字节 0x1A 即结束 (49 MB 的包只到达 541 字节).
- `adb push` 是同步的 (返回时文件已完整), 但同样会出现在 `inboxFiles` 中 (`route` 为 `push`), 客户端可以用同一方式确认.
- 生命周期: 口令文件在 `apply` 读取时立即删除, 即使之后 `apply` 因 `BUSY` / `NOT_FOUND` / `INVALID_PACK` 等被拒绝 (应答的 `passwordFileDeleted` 为 true 表示已删); 伴生包在任务结束时删除 (任何结束状态; 客户端重试时重新推送). 从未被 apply 的文件: 私有 inbox 中超过 1 小时的在下次 `info` 时删除; 外部 inbox 不自动清理, 客户端用 `adb shell rm` 删除自己推送而未用到的文件.
- 推荐客户端用 `content write` 写口令文件: 外部 inbox 在 API 29 及以下可被持有存储权限的应用读取, 口令文件在那里只停留到 `apply` 读取为止.

## 5. 方法

### 5.1 `info`

参数: 无 (`arg` 与 extras 被忽略). 应答 (`OK`):

| 字段 | 类型 | 含义 |
| --- | --- | --- |
| `host` | 对象 | `packageName`, `versionName`, `versionCode` (整数), `sdk` (设备 API 级别) |
| `inbox` | 字符串 / null | 外部 inbox 的绝对路径 (`info` 会建好它); 共享存储不可用时为 null |
| `inboxReady` | 布尔 | 外部 inbox 目录存在 |
| `inboxUri` | 字符串 | 私有 inbox 的前缀 `content://<授权名>/inbox/`, 后接文件名即 `content write` 的地址 |
| `inboxFiles` | 数组 | 两个 inbox 中已完整的文件 `{name, size, route}` (`route`: `write` 为私有 inbox, `push` 为外部 inbox), 按名称排序; 写入中的文件不列出 (第 4 节) |
| `caller` | 对象 | `uid`: 调用方 uid (2000 或 0) |
| `features` | 数组 | 本宿主在契约 1 之上新增的能力 (T44), 目前为 `["plugins"]`: `apply` 接受 extra `plugins` (附录 C Q38 B). 早于它的宿主没有这个字段; 客户端要用某项能力时先检查 (旧宿主要到 `apply` 时才拒绝不认识的 extra, 那时设备往往已被改动) |
| `task` | 对象 / null | 正在运行的任务 `{id, state, phase}`, 没有为 null |

### 5.2 `apply`

参数: `arg` 为 inbox 中伴生包的文件名 (必填). extras (都可省略, 只接受下列五个, 类型 `s`):

| extra | 值 | 省略时 |
| --- | --- | --- |
| `sections` | 逗号分隔的部分名: `settings`, `permissions`, `files` (插件不是可选部分: 插件由客户端经 adb 安装, 见 5.2.2) | 三部分都应用 |
| `categories` | 逗号分隔的设置分类 id (`[a-z][a-z0-9_]{0,63}`, 例如 `appearance,developer`), 只在应用设置时有效; 只导入其中归档有且可以导入的分类, 其余列在 `settings.ignoredCategories`. 只筛设置分类, 插件设置由 `plugins` 选择 | 归档的默认勾选 (与设备内导入向导相同, 不含 `credentials`, `other`, `developer` 等默认不勾的分类); 给了口令文件时另加能打开的加密部分 (T34) |
| `plugins` | 逗号分隔的插件包名 (完整包名, 每个至多 255 字符), 只在应用设置时有效 (否则 `BAD_ARGUMENT`); 空串表示不导入任何插件设置. 只导入其中归档有且可以勾选的插件设置 (加密的需要口令文件或本设备密钥能打开), 其余列在 `settings.ignoredPlugins`, 未列出的列在 `settings.leftOutPlugins`. 附录 C Q38 B; 宿主 `info` 的 `features` 含 `plugins` 时才接受 | 导入向导默认勾选的插件设置; 给了口令文件时另加能打开的加密插件设置 (T34) |
| `filePolicy` | `skip` / `overwrite`: 工作目录中已有不同内容的同名文件时跳过还是覆盖 (覆盖的旧文件进回收站, R6) | 包内的 `files.policyHint`, 没有则 `skip` |
| `passwordFile` | inbox 中口令文件的文件名 (不能与 `arg` 相同). 文件内容为 UTF-8 口令, 末尾的 CR / LF 会去掉, 至多 4096 字节. 给了口令文件即表示要导入加密部分: 口令能打开的, 以及本设备密钥能打开的 (在本机导出的包, 此时 `settings.password` 为 `unused`) | 不使用口令: 加密部分不导入, 需要口令的列在 `settings.locked` / `settings.lockedPlugins` (D9), 本设备密钥能打开的列在 `settings.leftOut` / `settings.leftOutPlugins` |

同步检查的顺序 (任一步失败即返回): 参数 -> 读取并删除口令文件 (`PASSWORD_FILE_MISSING` / `PASSWORD_EMPTY` / `BAD_ARGUMENT`) -> `BUSY` -> `NOT_FOUND` -> 读 `pack.json` (`INVALID_PACK`). 通过后返回 `STARTED`, 字段 `taskId` (UUID 小写字符串) 与 `passwordFileDeleted` (给了口令文件时为布尔, 否则 null). 拒绝应答在给了口令文件时也带 `passwordFileDeleted`.

#### 5.2.1 任务的阶段

任务记录的 `phase` 依次为 `verify` -> `plan` -> `prepare` -> 应用引擎的部分 (`permissions`, `plugins`, `settings`, `files`, 按 T8 的顺序, 只出现包内有且被选中的部分) -> `finish`.

- `verify`: 校验整个伴生包 (pack-format-v1 第 5 节: 条目大小, CRC, 设置归档与文件的 sha256; 不校验插件 APK 的摘要, 因为入口不安装插件, 瘦身包也没有 APK). 不合格以 `INVALID_PACK` 结束.
- `plan`: 用设备内应用向导同一个计划器 (`CompanionPackPlanner.plan`), 离线 (不查官方索引), 安装能力为 "不能安装" (T33).
- `prepare`: 有口令文件且归档中有需要口令的加密部分时, 先检查口令 (归档全部加密部分共用一个口令); 打不开以 `PASSWORD_WRONG` 结束, 此前什么都没有改 (T34).
- 应用引擎 (`CompanionApplyEngine`, 与设备内应用向导同一个, 换成无界面的步骤实现), 见 5.2.2.
- `finish`: 标记首次欢迎已完成 (设备由伴生包设置, 打开宿主不再出现首次欢迎), 写出结果.

#### 5.2.2 各部分在无人值守时的做法 (T14, T33, T34)

- 插件: 入口不安装, 不下载插件 (T33). 客户端在 `apply` 之前用 `adb install` 装好包内的插件; 计划为 "已安装相同 / 更新的版本" 的插件记 `SKIPPED`, 设备上没有的插件记 `NOT_INSTALLED` (内嵌包, 计划为安装) 或计划器给出的 `UNAVAILABLE` (瘦身包, 只有清单, 离线). 每个插件附 `ready` (插件可用) 与 `enabled` (插件中心开关, 设置导入之后的状态).
- 权限: 只读取, 不弹任何界面; 每个条目给出应用前后的授予状态, 未授予的列在 `missing`. 唯一的例外是无障碍服务: 包内要求开启且宿主自己能开 (已授予 `WRITE_SECURE_SETTINGS`, Root 或 Shizuku) 时由宿主开启 (`TURNED_ON`), 否则 `NEEDS_USER`. 客户端在 `apply` 之前按 9.1 的对照表经 adb 预授 (T17, P8.2 定稿).
- 设置: 先等归档里有设置的插件被发现并可用 (每个至多 30 s, D12), 再按选择 (5.2 的 `categories` 与 `passwordFile`) 导入, 与设备内导入相同: 导入前做内部备份, 结束后设备上的 "撤销上次导入" 可以撤回本次导入 (`settings.undoAvailable`). 导入后的部署项只执行 "建目录" 与 "下载编辑器字体"; "安装插件" 与 "启用插件" 由客户端负责, 记为拒绝 (T14). 插件中心开关按归档的 `plugin_enable_state` 分类导入 (Q11).
- 文件: 需要 "所有文件访问" (API 30 起) 或存储权限 (API 29 及以下), 没有时整个部分失败, 每个文件 `failure` 为 `ACCESS`. 写入宿主的工作目录, 冲突按 `filePolicy` 处理, 覆盖的旧文件进回收站 (R6, D13).

### 5.3 `status`

参数: `arg` 为任务 id (省略时为最新的任务); extra `wait` (毫秒, 0 - 30000, 大于 30000 按 30000): 任务仍在运行时, 至多等这么久或等到任务结束再应答 (长轮询). 应答 (`OK`): `task` 为任务记录 (第 6 节). 没有记录时 `NO_TASK`.

- 推荐客户端每次以 `wait` = 10000 - 30000 轮询. 长轮询期间 `content` 工具持有 provider, 宿主处于前台优先级 (`ext-provider`), 不会被冷冻或作为缓存进程回收; 短间隔轮询之间宿主是后台进程.
- 记录为 `running` 而当前进程中没有这个任务时 (进程在任务运行中结束), 记录改为 `failed` / `INTERRUPTED` 后返回.

### 5.4 `cancel`

参数: `arg` 为任务 id (必填). 应答 (`OK`): `taskId`, `cancelRequested` (任务在运行而已请求取消为 true; 任务已结束为 false), `state`. 取消在两部分之间生效 (正在安装 / 导入的一项会做完), 任务以 `cancelled` / `CANCELLED` 结束; 用 `status` 等它结束.

## 6. 任务记录

每个任务一份记录, 写在 `filesDir/companion/unattended/<id>.json` (先写临时文件再改名), 每次阶段变化时更新, 进程结束后仍可用 `status` 查询; 只保留最近 10 份. 字段:

| 字段 | 类型 | 含义 |
| --- | --- | --- |
| `id` | 字符串 | 任务 id |
| `state` | 字符串 | `running` / `done` / `failed` / `cancelled` |
| `phase` | 字符串 | 当前或结束时的阶段 (5.2.1) |
| `code` | 字符串 / null | 结束时的结果码 (`OK`, `CANCELLED`, `INVALID_PACK`, `PASSWORD_WRONG`, `INTERRUPTED`, `INTERNAL_ERROR`), 运行中为 null |
| `detail` | 字符串 / null | 结束原因的补充 (失败时的阶段或错误码名) |
| `createdAt`, `updatedAt` | 整数 | 毫秒时间戳 |
| `request` | 对象 | `pack`, `sections`, `categories`, `filePolicy`, `passwordFile` (只记是否给了口令文件, 布尔, 不记文件名与内容), `plugins` (`plugins` extra 的包名列表, 没给为 null) |
| `progress` | 对象 | 引擎各部分的进度 `{<部分>: {phase, done, total}}` |
| `result` | 对象 / null | 结束时的逐项结果 (第 7 节), `state` 为 `done` 或 `cancelled` 时有 |

## 7. 结果 JSON (`task.result`)

不含任何设置值, 口令与令牌 (R4), 只有 id, 状态与计数.

| 字段 | 含义 |
| --- | --- |
| `clean` | 全部部分都没有问题, 且没有未安装的插件 |
| `retryable` | 有可重试的问题 (再次 apply 会尝试未完成的项) |
| `cancelled` | 引擎被取消 |
| `plugins[]` | `packageName`, `action` / `reason` (计划, 见 pack-format-v1 第 7 节), `outcome` (`SKIPPED`, `NOT_INSTALLED`, `UNAVAILABLE`, `NOT_APPLICABLE`, `REJECTED`, `EXCLUDED`, `FAILED`, `CANCELLED`), `packVersionCode`, `installedVersionCode`, `ready`, `enabled`, `replacement` (已退役包名的替代包名) |
| `permissions` | `state` (部分状态: `DONE`, `SKIPPED`, `NOT_IN_PACK`, `EXCLUDED`, `FAILED`, `CANCELLED`), `entries[] {id, before, after}`, `missing` (id 列表), `unsupported` (本设备没有的条目), `accessibility` (`NOT_WANTED` / `ALREADY_ON` / `TURNED_ON` / `NEEDS_USER`) |
| `settings` | `state`; `categories` (导入的分类 id), `plugins` (导入了设置的插件包名), `locked` / `lockedPlugins` (需要口令而没有导入的), `ignoredCategories` (`categories` extra 里归档没有或不可选的 id), `ignoredPlugins` (`plugins` extra 里归档没有或不可勾选的包名, 例如需要口令而没给口令文件; 没给 `plugins` 时为空), `leftOut` / `leftOutPlugins` (归档中有且可以导入, 但不在选择中: 默认不勾的分类, 不在 `categories` 中的分类, 没给口令文件时本设备密钥能打开的加密部分), `password` (`none` 没给口令文件 / `used` 口令打开了加密部分 / `unused` 给了口令文件但没有需要口令的部分, 例如本机导出的包由设备密钥打开), `imported` (导入结果的计数: `categories`, `written`, `restored`, `changed`, `skips`, `failedEffects`, `restartNeeded`, `languageChanged`, `credentialsLocked`, `backupFailed`, `deployments[] {kind, failure}`, `data[] {id, entries, added, failed}`, `plugins[] {packageName, written, skipped, failed}`), `undoAvailable` |
| `files[]` | `path` (相对工作目录), `outcome` (`WRITTEN`, `OVERWRITTEN`, `UNCHANGED`, `SKIPPED`, `CONFLICT`, `REFUSED`, `EXCLUDED`, `FAILED`, `CANCELLED`), `failure` (`READ`, `WRITE`, `TRASH`, `ACCESS` 或 null), `trashed` (覆盖的旧文件已进回收站) |
| `welcomeMarked` | 首次欢迎已标记为完成 |

## 8. 安全 (R2, R4)

- 门控只放行 shell 与 root (第 1 节); 设备上的应用 (包括宿主自己运行的脚本) 调用得到 `SecurityException` (P6.2 设备测试).
- 口令只经口令文件传入, 从不出现在命令行参数, 应答, 任务记录与日志中; 读取后立即删除文件, 用后清除内存中的字节与字符. 日志 (`CompanionUnattended` 标签) 只记任务 id, 状态, 结果码与异常类名.
- 伴生包在任务结束时删除; 设置归档的副本放在缓存目录, 任务结束时删除.

## 9. 客户端流程 (供 P7.5 参考)

1. `adb install` 宿主 (已有相同或更高版本时跳过) 与包内的插件; 按附录 G 预授权限. 要用新增的 extra (如 `plugins`) 时, 装好宿主后先 `info` 查 `features`, 没有就在装插件与授权之前停下 (T44, 命令行 `--plugin-settings` 即如此).
2. `info` (输出不是 `Result: Bundle[` 时重试, 见第 1 节): 确认 `contract` 为 1, 取 `inbox` / `inboxUri`, 有运行中的任务时等待或报 `BUSY`.
3. 写入瘦身包 (T16) 与口令文件: `content` 工具有 `write` 时用私有 inbox (第 4 节的 `exec-in` + `head -c`, 连接保持到 `inboxFiles` 列出完整文件), 否则 `adb push` 到 `inbox`.
4. `apply`, 拿到 `taskId`; 检查 `passwordFileDeleted`.
5. `status <taskId>` 带 `wait` 轮询到 `state` 不是 `running`; 按 `code` 与 `result` 汇总. `INTERRUPTED` 时可重新推送并 apply (已完成的项会跳过或不变).
6. 外部 inbox 中未被用到的文件由客户端删除.

### 9.1 权限预授对照 (T17, P8.2 实测定稿)

入口只读取权限 (5.2.2), 预授由客户端经 `adb shell` 完成. `<pkg>` 为宿主包名, 监听服务为 `org.autojs.autojs.core.notification.NotificationListenerService`, 无障碍服务为 `org.autojs.autojs.core.accessibility.AccessibilityServiceUsher`. 实测 (2026-11-16, 证据 `docs/companion/evidence/P8-devices-2026-11-16.md`): G = 授予后设备读数 (`appops get`, `dumpsys package`, `dumpsys deviceidle whitelist`, `settings get secure`) 与宿主自己的读取都为已授予; N = 该 API 级别不需要; D = 没有 adb 途径, 客户端列为 "需在设备上操作".

| 条目 | 命令 | API 24 模拟器 | API 25 Sony | API 31 Sony | API 33 MIUI 14 | API 35 模拟器 | API 35 HyperOS 2 | API 35 ColorOS 15 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `post_notifications` | API 33 起 `pm grant <pkg> android.permission.POST_NOTIFICATIONS`; 更低不需要 | N | N | N | G | G | G | G |
| `all_files_access` | API 30 起 `appops set <pkg> MANAGE_EXTERNAL_STORAGE allow`; 更低 `pm grant` `READ_EXTERNAL_STORAGE` 与 `WRITE_EXTERNAL_STORAGE` | G | G | G | G | G | G | G |
| `ignore_battery_optimizations` | `dumpsys deviceidle whitelist +<pkg>` | G | G | G | G | G | G | G |
| `display_over_other_apps` | `appops set <pkg> SYSTEM_ALERT_WINDOW allow` | G | G | G | G | G | G | G |
| `usage_stats` | `appops set <pkg> GET_USAGE_STATS allow` | G | G | G | G | G | G | G |
| `write_system_settings` | `appops set <pkg> WRITE_SETTINGS allow` | G | G | G | G | G | G | G |
| `write_secure_settings` | `pm grant <pkg> android.permission.WRITE_SECURE_SETTINGS` | G | G | G | G | G | G | G |
| `project_media` | `appops set <pkg> PROJECT_MEDIA allow` | G | G | G | G | G | G | G |
| `notification_access` | API 27 起 `cmd notification allow_listener <pkg>/<监听服务>`; 更低没有 adb 途径 | D | D | G | G | G | G | G |
| 无障碍服务 | `settings put secure enabled_accessibility_services` (在已有值末尾加 `<pkg>/<无障碍服务>`, 不替换) 与 `settings put secure accessibility_enabled 1` | G | G | G | G | G | G | G |
| `xiaomi_background_popup`, `vivo_background_popup`, `shizuku`, `local_network` | 无 | D | D | D | D | D | D | D |

- 无障碍服务在授予 10 s 后仍开启 (七台), HyperOS 与 ColorOS 上几分钟后仍开启; 入口任务结果中为 `ALREADY_ON`.
- 包里有文件时, 即使权限配置里没有 `all_files_access`, 客户端也授予存储权限 (第 5.2.2 节 "文件", T37).
- 实测中没有授予后被系统撤回或读数不一致的条目, 所以没有条目从 adb 授予改为 "需在设备上操作". 插件自己的无障碍服务不在预授之列 (HyperOS 的安全中心会撤回 adb 写入的插件服务, 见附录 C Q34).

## 10. 测试

- 单测: `CompanionUnattendedContractTest` (门控, 文件名, 私有 inbox 写入, apply 参数与默认值, wait, ASCII JSON, 结果码), `CompanionUnattendedTasksTest` (记录落盘, 保留 10 份, 中断改写), `CompanionUnattendedReportTest` (结果 JSON 的结构, 不含设置值), `CompanionUnattendedSelectionTest` (插件设置的选择: 默认勾选, 指定的插件, 空列表, 忽略的包名).
- 设备: `tools/companion/device_unattended_check.py` (`platform` = P6.1 三项, `deploy` / `verify` / `undo` = 全流程, `negative` = 结果码, `secrets` = R4 关键字检查; `deploy --plugins` 检查 `features` 与按请求导入的插件设置, `negative` 含 `plugins` 的两项拒绝), 设备端辅助脚本 `tools/companion/device/unattended_flow.js`. 证据见 `docs/companion/evidence/P6-2026-11-16.md`.
- 命令行部署的设备矩阵 (P8.1 / P8.2): `tools/companion/device_deploy_matrix.py` (`snapshot` / `deploy` / `check` / `secrets` / `reject` / `states` / `restore` / `diff`), 证据见 `docs/companion/evidence/P8-devices-2026-11-16.md`.
