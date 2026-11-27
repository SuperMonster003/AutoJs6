# 伴生包路线图 (companion)

更新日期: 2026-11-27 (P12 全部完成, 第四期收口, 58 / 58: VSCode 扩展 1.4.0 跟进安全取消 (扩展 `44bc171` / `9384281` / `c1ee1bb`, 待上架), 宿主 `ide-integration.md` 同步 (`bba46399e`); 新待决 Q48 / Q49 (都已按推荐先行), 派生决策 T54; jetbrains 看板的登记与命令行核对后追加一行更正); 2026-11-27 (P11 全部完成: P11.6 文档与发布准备, 命令行 1.2.0 的发布点 `edd33e8`, 待维护者发布到 npm; 剩 P12, 55 / 58; T46 / T52 补充核对结果, 没有新待决与派生决策); 2026-11-27 (P11.4, P11.1 - P11.3, P11.5 完成, 命令行 1.2.0 进行中, 54 / 58); 2026-11-27 (第四期立项: 命令行 1.2.0 的 plugins 子命令, 进度流与安全取消, VSCode 扩展跟进; P11 / P12 共 9 条, 合计 58 条, 已完成 49; Q42 - Q47 已决, 派生决策 T49 - T53); 2026-11-17 (P10.1 / P10.2 完成, 第三期与整个主题收口, 49 / 49; 没有新待决与派生决策; 附录 A / C / F 回填); 2026-11-16 (P9.3 - P9.6 完成, VSCode 扩展 1.3.0, `ide-integration.md`; Q39, Q40 已决 (A), 新登记 Q41 (维护者选 A); 派生决策 T47 / T48; 附录 F 回填); 2026-11-16 (P9.1 / P9.2 完成, 命令行 1.1.0; Q38 已决 (B, 已实施); 派生决策 T44 - T46; 附录 F / G 回填); 2026-11-16 (P8.1 - P8.3 完成, 第二期 16 条全部完成并写收口结论; Q34, Q37 已决, 新登记待决 Q38 (A 已先行) 与派生决策 T43; 附录 A / G 回填实测); 2026-11-16 (P5.1 - P5.3 完成, 第一期 24 条全部完成并写收口结论; Q21 已决 (B, 已实施); 新登记待决 Q22 - Q24 与派生决策 T29 - T31; 附录 A 回填实测); 2026-11-15 (P3.2 / P3.3 / P3.6 - P3.8 完成, 待决 Q20 已决, 新登记 Q21; P1.1 - P1.5, P3.4 / P3.5 完成, 新增 T23 / T24 与待决 Q18; 立项 2026-11-14: 第 1 - 4 节, 第 5 节 P0 - P10 共 49 条, 附录 A - G)

本文是 "伴生包 (Companion pack)" 的可执行状态表. 伴生包是用户提前做好的一个文件 (后缀 `.aj6pack`), 里面有选定的官方插件 (内嵌 APK 或仅清单), 设置 (含插件设置), 权限配置, 可选的 AutoJs6 自身安装包, 以及选定的脚本与项目文件. 新装 AutoJs6 之后应用它, 就不用逐台在插件中心挑选, 下载, 安装. 应用有三条通道: 设备内向导 (无特权时每个插件一次系统确认), 设备内经 3-Setup Installer 的 Shizuku / Root / Dhizuku 静默安装, 以及电脑上一条命令经 adb 部署 (设备上通常零点按; ColorOS 每个新装的插件确认一次, P8.1 实测).

- 任务说明原文与四轮选择题的结果: `D:/idea-projects/.claude/boards/notes/companion/brief.md`.
- 调研笔记 (立项时读过的代码与结论, 实现前先读): 同目录 `research-01-settings-archive.md`, `research-02-wizards-plugin-center.md`, `research-03-install-routes.md`, `research-04-discovery-adb-pc.md`.
- 看板: `D:/idea-projects/.claude/boards/companion.md`.

使用方式:

1. 每次会话开始时, 从第 5 节选取未完成条目, 按阶段顺序推进; 条目完成后勾选 `[x]` 并追加证据 (提交 hash / 测试类名 / 设备型号与 API). 证据等级见附录 E.
2. 第 2 节固定决策不再重新讨论; 第 3 节派生决策可在标注的推翻点之前推翻, 之后视同固定; 附录 C 待决事项由维护者拍板 (调度会话用选择题提问), 不阻塞的按推荐项先行并登记.
3. 字符串 11 个 values 目录一次写全; 涉及 feature / fix / improvement 的提交同时写全 `.changelog/lang_*.json` 10 种语言并重新生成 Markdown (`D:/idea-projects/.claude/rules/all-languages.md`); 文档站, 新仓库的 README 按各仓库已有的语言集合写全; 全部语言只用 ASCII 标点.
4. 宿主仓库只本地提交, 不推送; 共享工作区里只提交本条目的文件, 语言文件有他人未提交改动时只暂存自己的 hunk; 不 amend, 不切分支.
5. 手机上需要人工确认的对话框 (系统安装确认, 权限授权, Shizuku 授权) 由维护者点按; 会话停下来说明要确认什么 (`D:/idea-projects/.claude/rules/device-testing.md`).

## 1. 现状与证据 (基线 `master@dc5c4010b0`, `VERSION_NAME=6.8.1`, `VERSION_BUILD=6640`)

### 1.1 今天装一组插件要做什么

- 插件是独立包名的 APK, 由宿主经 AIDL 绑定. 用户在新设备上: 装宿主 -> 首次启动向导 (权限 / 插件 / 设置导入, `ui/wizard/SetupWizards.kt`) 或插件中心里逐个勾选 -> 等下载 -> 每个插件一次系统安装确认 (无特权时).
- 插件安装向导已有批量安装器 `core/plugin/center/wizard/PluginInstallWizardInstaller` (下载与安装交叠, 一个进度对话框, 失败汇总) 与自定义配置 (`WizardProfile`, 成员是包名集合, 随设置分类 `wizards` 导出). 也就是说 "要哪几个插件" 今天能随设置迁移, 但 APK 仍要每台设备联网下载, 版本取索引最新.

### 1.2 可复用的积木

| 积木 | 位置 | 伴生包怎么用 |
| --- | --- | --- |
| 设置归档 v1 (zip, 清单, 分类文件, 插件设置目录, 加密信封与口令槽) | `core/pref/archive/`, `docs/settings/archive-format-v1.md` | 原样内嵌为伴生包里的一个条目, 读写与加密不改 |
| 设置导入 (计划, 内部备份, 写入, 生效, 部署项, 撤销) | `ui/settings/transfer/SettingsImporter.kt`, `core/pref/archive/SettingsImportPlanner.kt`, `core/pref/deploy/` | 插件装好后把内嵌归档交给它 |
| 批量安装器与安装前校验 | `core/plugin/center/wizard/PluginInstallWizardInstaller.kt`, `core/plugin/center/PluginPackageVerifier.kt` | 来源从 "下载" 泛化为 "下载或包内条目" |
| 统一安装入口与 3-Setup Installer (一次会话多个包, `auto` 交互在有特权时静默) | `core/plugin/installer/PackageInstallRouter.kt`, `InstallerPluginHost.kt` | 不新写安装逻辑 |
| 官方签名与信任 | `core/plugin/center/PluginTrustManager.kt` (`OFFICIAL_SHA_256`) | 内嵌 APK 的准入判定 |
| 默认启用与安装后自动启用 | `core/plugin/center/PluginDefaultEnabledPolicy.kt` | 装完即启用, 再由内嵌归档的 `plugin_enable_state` 覆盖 |
| 权限向导条目 (13 项) 与状态 | `ui/wizard/permission/PermissionWizardEntry.kt`, `PermissionWizardStates.kt` | 权限配置的词表 |
| 首次启动向导链 | `ui/wizard/SetupWizards.kt` | 发现伴生包后的提示与入口 |
| 官方索引的发布清单 (每个版本一份, 含各 ABI 附件的 sha256 与签名摘要) | 仓库 `AutoJs6-Official-Plugins-Index/release-manifests/` | 仅清单形态与 "改用最新版", PC 端下载 |
| 回收站 | `storage/history/Trash*.kt` | 覆盖文件前保留旧文件 |

### 1.3 约束 (决定了方案的形状)

- Android: 普通应用新装别的包, 系统对每个包都要一次确认 (免确认只适用于更新); 免确认只有 adb, Shizuku, Root, Dhizuku. 应用不知道自己的 APK 从哪个路径装来, 首次手动启动前不能运行代码.
- 设置归档有 16 MiB 硬上限 (`SettingsArchive.MAX_BYTES`), 读取方逐次顺序扫描; 内嵌 APK 不能放进设置归档本身, 伴生包必须是外层容器.
- 归档里没有 "已安装插件清单"; `plugin_enable_state` 的键在插件未安装时计 `TARGET_MISSING`, 所以必须先装插件再导入设置.
- 现有安装前校验不比对官方证书 (靠索引 sha256 保证来源); 包内 APK 没有这层保证, 要补官方签名比对.
- 凭据与含密钥的插件设置是加密信封, 跨设备只能靠导出时设的口令.
- 官方插件 85 个, arm64 最新版合计约 1889 MB, 中位数 21.3 MB, 最大 195 MB; 56 个按 ABI 分发. 7 个插件的内嵌伴生包典型约 100 - 200 MB.
- 宿主没有任何 zip / 自定义后缀的文件关联; 导入设置只能经系统 "打开文档" 选文件; 脚本侧没有导入设置的 API.

### 1.4 关联主题

- settings (设置归档与导入向导, 已完成): 本主题只调用, 不改归档格式; 需要改动导入流程的公共代码时保持现有行为与测试不变.
- jetbrains (JetBrains 插件, 已立项未实现): 第三期只登记对接点, 不在本主题实现 (P9.6).
- 3-probe (3-Probe Debugger T15 "从不自动启用"): D12 决定伴生包照内嵌归档写入启用状态, 与现有导入设置一致.

## 2. 固定决策 (2026-11-14 维护者拍板, 不再重新讨论)

| 编号 | 决策 | 内容 | 来源 |
| --- | --- | --- | --- |
| D1 | 形态: 文件, 不是 APK | 伴生包是一个文件; 不做伴生 APK, 不做重签名的定制宿主 (签名变了无法更新官方版, 插件仍要逐个确认) | 立项前讨论, 维护者回复 "立项" |
| D2 | 范围: 两端都做, 分三期 | 一期: 包格式, 导出, 设备内应用 (发现, 向导, 批量安装, 衔接设置导入). 二期: adb 无人值守入口与 PC 命令行 (含权限预授). 三期: PC 上制作与 VSCode / JetBrains 集成 | Q1 (推荐项) |
| D3 | 插件来源: 内嵌 APK 与仅清单都支持 | 导出时逐个选, 默认内嵌; 仅清单记包名与版本, 应用时从官方索引下载 | Q2 (推荐项) |
| D4 | 只收官方签名插件 | 第三方 (非官方签名) 插件不进清单也不内嵌; 应用时遇到非官方签名的 APK 一律拒绝该项 | Q4 (未选第三方) |
| D5 | 包内容 | 插件, 设置 (含插件设置), 权限配置, 可选的 AutoJs6 自身安装包, 可选的脚本与项目文件 | Q4 (脚本与项目文件为非推荐项) |
| D6 | 命名 | 界面与文档: 伴生包 / Companion pack; 后缀 `.aj6pack`; PC 工具仓库 `AutoJs6-Companion-CLI`, npm 包 `autojs6-companion` | Q9 (推荐项) |
| D7 | PC 工具: 独立 Node 命令行, 新仓库 | npm 发布, `npx` 运行; 核心模块供 VSCode 扩展复用 | Q3 (推荐项) |
| D8 | 发现方式三种并存 | 文件管理器 "用 AutoJs6 打开"; 首次启动时扫描约定目录; "管理 AutoJs6 设置" 页选文件. 发现只提示, 从不自动应用 | Q5 (三项均推荐) |
| D9 | 无人值守凭据: PC 工具交互输入口令 | 终端隐藏输入或读环境变量, 经临时文件交给宿主后立即删除; 不进命令行参数与 shell 历史; 不给口令就跳过凭据并在结果里列出 | Q6 (推荐项) |
| D10 | 不用无障碍自动点系统安装确认 | 确认页如实说明要确认几次, 并提示可先装 3-Setup Installer 并授权, 或改用 adb 通道 | Q7 (推荐项) |
| D11 | 版本策略: 默认装包内版本, 另给 "改用最新版" 开关 | 默认装伴生包记录的版本; 目标设备已有相同或更高版本时跳过 (不降级); 结果页提示哪些插件有更新. 向导与 PC 工具各有一个开关, 打开后联网查官方索引, 有更新的插件改为下载最新版 | Q8 (非推荐项, 重问后的结果) |
| D12 | 启用状态: 两条通道都照导入 | 设备内向导与无人值守通道都按内嵌设置归档里的 `plugin_enable_state` 写入, 包括 3-Probe Debugger 这类 "由用户自己开" 的插件; 不为伴生包单独过滤 | Q11 (非推荐项) |
| D13 | 同名文件: 向导里选策略, 默认跳过 | 脚本与项目文件写入工作目录遇到同名文件时, 确认页给 "跳过" 或 "覆盖" (覆盖前把旧文件移入回收站), 默认跳过; PC 工具给对应参数 | Q10 (非推荐项) |
| D14 | 权限配置默认值: 源设备已授予的权限 | 导出向导列出权限向导的 13 项并预选源设备上已授予的, 另加 "无障碍服务是否开启", 用户可增减 | Q14 (推荐项) |
| D15 | 在 PC 上制作伴生包: 放第三期 | 二期命令行只有 deploy 与 inspect; 三期加 build 子命令与 VSCode 的勾选界面 | Q13 (推荐项) |
| D16 | 验收设备: 四台真机与两个模拟器 | Redmi 22120RN86C (MIUI, API 33), OnePlus OPD2413 (ColorOS 15), Sony XQ-AT72, 小米平板 968e9f18 (HyperOS), 模拟器 API 24 与 API 35 | Q12 (非推荐项) |
| D17 | 安全底线 | (1) 无人值守应用只接受 adb (shell 或 root 身份) 触发; (2) 内嵌 APK 在交给安装器之前校验官方签名与 sha256; (3) 凭据只经口令槽, 包内不放明文; (4) 设备上发现的伴生包只提示, 应用前必须经过确认页 | 立项前讨论 |

## 3. 派生技术决策 (可在推翻点之前推翻)

| 编号 | 决策 | 说明 | 推翻点 |
| --- | --- | --- | --- |
| T1 | 容器: zip (不用 zip64) | 条目顺序固定: `pack.json`, `settings/archive.zip`, `host/<文件名>.apk`, `plugins/<包名>/<文件名>.apk`, `files/<相对路径>`. APK 与内嵌设置归档用 STORED (写入前先算好 CRC, 大小, sha256), `pack.json` 与 `files/` 用 DEFLATED. 整包与单个条目都小于 4 GiB, 超过即拒绝导出并提示减少内嵌 | P1.1 结束 |
| T2 | 清单 `pack.json` | `format` 为 `autojs6-companion-pack`, `formatVersion` 为 1; 字段见附录 B. 经 `SettingsJson` 读写 (重复键, 非有限数, 语法错误都拒绝). 未知字段忽略, `formatVersion` 大于 1 只警告 | P1.1 结束 |
| T3 | 读取: 顺序流式, 不整包复制 | 来源抽象为可重开的流 (`content://` 或文件); 第一遍只读 `pack.json` (必须是第一个条目, 不超过 1 MiB) 与内嵌归档 (不超过 16 MiB, 复制到 `cacheDir`), 第二遍按计划把选中的 APK 逐个流出到缓存 (边写边算 sha256, 与清单不符即丢弃), 装完即删. 条目名只接受 T1 的五种形状, 重复条目, `..`, 绝对路径, 反斜杠一律拒绝 | P1.2 结束 |
| T4 | 设置部分 = 原样的设置归档 v1 | 由现有 `SettingsArchiveWriter` 写出, `SettingsArchiveReader` 读取; 分类勾选, 口令, 部署项, 内部备份, 撤销都走现有导入流程. 伴生包不改归档格式, `tools/settings/archive_inspect.py` 对内嵌归档照常通过 | 不可推翻 |
| T5 | 计划器是纯函数 | `CompanionPackPlanner.plan(清单, 本机事实, 已装插件事实, 安装能力, 索引快照, 用户选择)` 输出 `CompanionPlan`: 每个插件的动作 (装包内 APK / 从索引下载 / 已有相同或更高版本而跳过 / 不适用于本机 (ABI, minSdk, 宿主最低版本) / 拒绝), 设置, 权限, 每个文件的动作. 只依赖原始类型, JVM 单测覆盖 | P1.4 结束 |
| T6 | 官方签名校验 | 准入依据是 APK 文件自身的签名证书 SHA-256 属于 `PluginTrustManager.OFFICIAL_SHA_256` (设备上用 `PackageManager.getPackageArchiveInfo` 读, PC 上解析 APK 签名块 v2 / v3 取证书, 由 Android 在安装时完成密码学验证); 清单里的 `signerSha256` 只用于显示与提前提示, 不作依据. 没有 v2 / v3 签名块的 APK 在 PC 上视为无法校验而拒绝 | P3.5 / P7.2 结束 |
| T7 | 安装复用现有链路 | 设备内安装走泛化后的批量安装器与 `PackageInstallRouter`; 宿主不新写特权安装, 静默安装仍由 3-Setup Installer 提供. 导出向导在未勾选 3-Setup Installer 时提示把它加入; 应用时它排在安装顺序第一位, 装完后重新探测安装能力 | P3.5 结束 |
| T8 | 应用顺序 | 权限 (至少存储) -> 安装插件 -> 等新装插件被发现并按默认策略启用 -> 导入内嵌设置归档 (含 `plugin_enable_state` 与插件设置目录) -> 写入文件 -> 结果页 | P3.6 结束 |
| T9 | 幂等与续做 | 计划只看本机现状: 已装且版本满足的插件跳过, 已存在的文件按策略处理. 中途取消或部分失败后再次应用同一个伴生包即续做 | P3.8 结束 |
| T10 | 撤销 | 设置部分沿用 "撤销上次导入" (内部备份库). 已安装的插件与已写入的文件不随撤销回退; 结果页写明, 被覆盖的旧文件在回收站 | P3.8 结束 |
| T11 | "用 AutoJs6 打开" 的匹配 | 新增导出的入口活动, 接 `content` / `file` 的 VIEW, MIME 为 `application/octet-stream` 与 `application/zip`, 另加按后缀的路径匹配; 打开后按文件头与 `pack.json` 识别, 不是伴生包就提示并结束 | P4.1 结束 |
| T12 | 首次启动扫描 | 时机: 存储权限已就绪时在欢迎流程开始前, 否则在权限向导结束后. 位置: 下载目录, 工作目录, 存储根目录, 应用专属目录 `Android/data/<包名>/files/companion/`, 均不递归, 只看后缀, 取修改时间最新的至多 5 个. 找到则在欢迎流程里提示并在向导选择页列出 "应用伴生包"; 用户关掉提示后不再为同一文件 (路径 + 大小 + 修改时间) 提示 | P4.2 结束 |
| T13 | 无人值守入口: ContentProvider `call` (P6.1 / P6.2 定稿, 写入路线按 Q26) | 授权名 `<宿主包名>.companion`, 导出, 只在 app 风味 (T32); `call()` 与 `openFile()` 要求 `Binder.getCallingUid()` 为 2000 (shell) 或 0 (root), 否则抛 `SecurityException`. 方法 `info` / `apply` / `status` / `cancel`, 规范见 `docs/dev/companion-unattended-contract-v1.md` (附录 G). `apply` 立即返回任务 id, PC 用 `status` (可带 `wait` 长轮询) 等结束. P6.1 实测: shell 调用的 uid 为 2000, adb root 为 0, 宿主自己运行的脚本被拒绝; stopped / 全新安装未启动的宿主被一次 `content call` 拉起; 但 `adb push` 到 `Android/data/<包名>/files/companion/inbox/` 在 API 30 (Android 11, shell 不在 `ext_data_rw` 组) 被拒绝, API 31 起要先 `info` 由宿主建目录 (shell 建的目录宿主看不到). 因此输入文件有两条路线 (Q26 A): `content` 工具有 `write` 命令时 (API 30 / 35 有, API 24 没有) 用 `adb exec-in content write --uri content://<授权名>/inbox/<文件名>` 写入宿主私有的 `noBackupFilesDir/companion/inbox`, 否则 `info` 之后 `adb push` 到外部 inbox; `apply` 先找私有 inbox | 已定稿 (P6.1 / P6.2, 2026-11-16); Q26 改选时只改写入路线 |
| T14 | 无人值守时的部署项 | "创建工作目录" 与 "下载编辑器字体" 自动执行, 失败只记录; "安装插件 / 启用插件" 部署项不执行, 计 `DECLINED` 并在结果里列出 | P6.3 结束 |
| T15 | 口令传递 | PC 把口令写入 inbox 下的临时文件, `apply` 的参数给出文件名; 宿主读取后立即删除, PC 在调用返回后再删一次; 口令不写日志, 不进结果 | P6.4 结束 |
| T16 | 推给宿主的是 "瘦身包" | PC 端已经用 adb 装好宿主与插件, 推给宿主的伴生包去掉 `host/` 与 `plugins/` 的 APK 条目 (清单保留插件列表), 只含设置归档与文件, 通常只有几 MB | P7.5 结束 |
| T17 | 权限预授由 PC 经 adb 完成 | 按包内权限配置逐项执行对应命令 (附录 G 对照表), 逐项尽力而为并回报; 没有可靠 adb 途径的条目 (小米 / vivo 后台弹出界面, Shizuku 授权, 本地网络) 列为 "需在设备上操作" | P8.2 结束 |
| T18 | 宿主自身安装包 | 导出向导里默认不勾选; 勾选时复制本机宿主 APK (分包安装的宿主不提供该选项), 清单记录其版本, ABI 与签名摘要. PC 工具安装前按 T6 校验, 设备上已有相同或更高版本时跳过; 也可用参数另行指定宿主 APK | P2.4 / P7.5 结束 |
| T19 | PC 命令行的技术栈 | TypeScript, Node >= 22 (与 AutoJs6-MCP-Bridge 一致), 运行时依赖尽量少; 包格式校验与宿主共用一组样本包 (宿主 `tools/companion/samples/` 生成, 命令行仓库的测试读取其副本) | P7.1 结束 |
| T20 | 发版归属 | 宿主功能进当前开发版本 (立项时为 6.8.1); 一期完成即可随宿主发版, 二期的宿主入口同理. 命令行首发与宿主二期入口所在的版本同时或更晚 | 已固定: 附录 C Q15 已决 (2026-11-15, 维护者选 A, 全部进 6.8.1; 命令行首发 1.0.0 见 Q16) |
| T21 | 入口位置 | "管理 AutoJs6 设置" 页加两行: "导出伴生包", "应用伴生包"; 首次启动向导链加 `SetupWizards.Kind.COMPANION_PACK` (只在发现伴生包或用户从选择页进入时运行) | P2.4 / P4.3 结束 |
| T22 | 不提供脚本 API | 与 settings 的 D12 一致, 脚本侧不开放应用伴生包; 导出也暂不开放 | 不可推翻 (另立主题再议) |
| T23 | 计划器的输入与输出 (P1.4 定稿) | 输入: 清单, `Device` (API 级别, 按优先顺序的 ABI, 当前宿主包名与 versionCode, 本机权限向导提供的条目 id), 已装同名包 `Installed` (versionCode, 是否官方签名), `InstallCapability.silent`, 索引快照 `Index` (按包名的版本列表, 每个版本的 ABI, `minSdk`, `requiresHostVersion`, 大小; 离线为 null), `Choices` ("改用最新版", 同名策略, 取消勾选的插件, 三个部分的开关), 包内文件路径的现状, 已退役包名映射; 输出 `CompanionPlan` (插件步骤的处理与原因, 设置, 权限预选, 文件动作, 宿主说明, 系统确认次数, 所需缓存). 判定顺序见 `pack-format-v1.md` 第 7 节; 内嵌安装包 ABI 不符时取索引同版本, 否则适用的最新版; 下载版本不高于已装版本时改为跳过 | P3.2 结束 |
| T24 | 只认位于文件末尾的结尾记录 | 安装包本身是 zip, 从后往前找结尾记录签名的 zip 库 (Python `zipfile`, 常见的 Node zip 库) 会把截断的包误读成内层安装包. 读取方, `pack_inspect.py` 与命令行 (P7.2) 都只认恰好位于文件末尾的结尾记录, 条目名用原始字节解码 (Windows 上 Python `zipfile` 会把反斜杠换成 `/`) | P7.2 结束 |
| T25 | 命令行的退出码 (P7a 定稿) | 0 完成 (`inspect` 结构通过), 1 校验未通过, 2 用法错误, 3 本地文件读写失败, 10 找不到 adb, 11 无设备, 12 设备未授权 USB 调试, 13 设备未就绪 (offline, 无 USB 权限, recovery, bootloader), 14 设备选择 (多台设备未指定 `--serial` / `--all`, 或序列号不存在), 15 其他 adb 失败, 20 官方索引不可达或内容有误, 21 下载失败或与索引不符, 30 `deploy` 至少一台设备失败, 31 `deploy` 没有设备失败但有项目未完成 (P7.5 补充, 见 T36), 70 内部错误. 定义在命令行仓库 `src/cli/exit-codes.ts` 与 README; `inspect --index` 在索引不可达时仍给出结构结论, 只把退出码设为 20. P7.5 `deploy` 在多台设备上部分失败时的退出码 (例如单独一个 "部分设备失败" 的码) 由 P7.5 补充 (已补 30 / 31), 已有的码只增不改 | P7.8 结束 (发布后只增不改) |
| T26 | 无人值守契约的返回格式 (P6.2 定稿) | 应答是只有一个键 `json` 的 Bundle, adb 打印为 `Result: Bundle[{json=<JSON>}]`; JSON 只含 ASCII (其他字符写 `\uXXXX`, 无换行), 前三个字段为 `contract` (1), `ok`, `code`, 被拒绝时接 `detail`. 除门控外的错误都以结果码返回, 不抛异常 (provider 抛异常时 adb 退出码仍为 0). `apply` 的 extras 都是字符串 (`s`), `status` 的 `wait` 可用 `i` / `l` / `s`; 契约内的值都不含 `:`. 命令行的 `parseContentCall` 取出 `json` 键后整体按 JSON 解析 | 已定稿 (P6.2, 2026-11-16) |
| T27 | 导出向导的承载与限制 (P2.4 定稿) | 向导是挂在 "管理 AutoJs6 设置" 页上的无视图 fragment (`CompanionPackExportFragment`, 不新增活动与清单项), 每页一个对话框; 状态以 JSON 存入实例状态, 读出的插件, 安装包与权限行存在 ViewModel, 页面重建后从同一步继续. 设置步骤原样嵌套设置导出的分类与口令步骤, 分类步骤的可选提示参数允许全不选且不记忆勾选. 文件步骤最多 4000 个文件, 文件列表估算到约 896 KiB 即停止 (`pack.json` 上限 1 MiB). 预计大小把文件按未压缩大小计算, 只会偏大. 写出中页面重建时不删除文档, 由新页面重新写出; 页面关闭 (离开设置页) 时删除 | P5.2 结束 |
| T28 | 伴生包发现的时机与 "不再提示" (P4.2 定稿) | 只在设置向导流程里扫描: 首次启动的欢迎提示之前 (存储权限已就绪时扫全部位置, 否则只扫应用专属目录), 权限向导或缺失权限提醒新授予所有文件访问之后, 以及打开向导选择页时; 普通启动不扫描. 欢迎提示写出最新一个的文件名, 选择页只在发现未关掉的伴生包时列出并勾选 "应用伴生包" (其他向导的勾选不变). "发现伴生包" 对话框的任何明确回答 (查看, 其他文件, 关闭), 欢迎提示的关闭或滑走, 以及在选择页取消勾选, 都把列出的文件记为已关掉 (键为 "路径|大小|修改时间", 至多保留最近 50 个); 替换后的同名文件是另一个文件 | P3c 结束 |
| T29 | 伴生包页面的控件配色 (P5.2 定稿) | 开关用 `ThemeColorSwitch` (跟随主题色, 与宿主其他开关一致; 此前是未着色的 `SwitchCompat`, 维护者验收时指出), 复选框与单选沿用已着色的控件; 底部按钮沿用宿主对话框的配色 (`dialog_button_attraction` / `dialog_button_default`, 是否改为主题色见附录 C Q24). 宿主 `d9b338979` | P10 结束 |
| T30 | "改用最新版" 获取索引期间的显示 (P5.2 定稿) | 获取期间开关保持打开且不可点, 下方一行转圈与 "正在获取插件索引..." (此前开关退回关闭并变灰, 只换说明文字, 维护者验收时觉得像卡住); 获取失败时开关回到关闭并显示原因, 沿用包内版本. 宿主 `d9b338979` | P10 结束 |
| T31 | "打开方式" 不再加改动, 各 ROM 的表现写进文档 (P5.2 定稿) | 文件关联沿用 P4.1 (T11) 的入口活动, 不针对 ROM 加处理. 实测: 系统 Files (DocumentsUI) 弹系统选择器; Files by Google 直接打开; MT 管理器要在菜单选 "全部"; MIUI 文件管理先选类型; HyperOS 系统选择器点 "仅此一次" 时崩溃 (ROM 缺陷, 双击列表项可绕开). 后三条与设置页入口写进文档站 "伴生包" 页的常见问题 | P10 结束 |
| T32 | 无人值守入口只在 app 风味 | provider 只声明在 `app/src/app/AndroidManifest.xml` 与 `app/src/appTarget37/AndroidManifest.xml`; 打包应用 (inrt) 没有这个入口, 也没有伴生包的导出与应用 | P7.5 结束 (命令行只部署宿主本身) |
| T33 | 无人值守时不安装, 不下载插件 | 计划器离线运行 (不查官方索引), 安装能力为 "不能安装"; 插件由 PC 在 `apply` 之前经 `adb install` 装好. 设备上没有的插件在结果里记 `NOT_INSTALLED` (内嵌) 或 `UNAVAILABLE` (仅清单); 已装相同或更新版本的记 `SKIPPED`, 并回报 `ready` 与插件中心开关 `enabled`. 设置导入前等归档里有设置的插件可用 (每个至多 30 s, D12) | P7.5 结束 |
| T34 | 无人值守时的设置选择与口令 | 省略 `categories` 时用导入向导的默认勾选 (不含 `credentials`, `other`, `developer` 等默认不勾的分类; Q27); 给了口令文件即表示要导入加密部分: 口令能打开的与本设备密钥能打开的 (本机导出的包) 都导入; 没给口令文件时加密部分不导入, 需要口令的列在 `locked` / `lockedPlugins` (D9). 口令打不开需要口令的加密部分时, 任务在做任何修改之前以 `PASSWORD_WRONG` 结束. 内部备份照做, 结束后可 "撤销上次导入" | P7.5 结束 |
| T35 | 无人值守的结果与文件的生命周期 | 结果码 14 个 (契约第 3 节); 任务记录落盘于 `filesDir/companion/unattended/<id>.json`, 保留最近 10 份, 进程中断后 `status` 把仍为 `running` 的记录改为 `failed` / `INTERRUPTED`. 结果 JSON 只含 id, 状态与计数, 不含设置值, 口令与令牌 (R4). 口令文件在 `apply` 读到时立即删除 (即使之后被拒绝), 伴生包在任务结束时由宿主删除, 私有 inbox 中超过 1 小时未用的文件在 `info` 时删除; 外部 inbox 中未用上的文件由 PC 删除. 同一时间只有一个任务 (`BUSY`) | P7.5 结束 |
| T36 | `deploy` 的设备状态与退出码 (P7.5 定稿) | 每台设备 `done` / `incomplete` / `failed` (`--dry-run` 为 `planned`); `incomplete` = 没有失败但有未完成的项: 插件 `FAILED` / `NOT_APPLICABLE` / `UNAVAILABLE` / `REJECTED`, 权限授予失败, 结果中设置或权限部分 `FAILED` / `CANCELLED`, 文件 `FAILED` / `CONFLICT` / `REFUSED` / `CANCELLED`, 任务被取消. 退出码: 至少一台 `failed` 为 30, 否则有 `incomplete` 为 31, 否则 0; 部署开始前的问题沿用 1 - 15 (包有问题, `--host-apk` 不是官方签名的 AutoJs6 时为 1, 不碰任何设备); 部署中的索引与下载问题记在对应插件上, 不用 20 / 21. 一台设备失败不影响其他设备 (并行) | P7.8 结束 (发布后只增不改) |
| T37 | 预授权限的 adb 实现 (P7.5 定稿; 对照表由 P8.2 定稿) | `all_files_access`: API 30 起 `appops set MANAGE_EXTERNAL_STORAGE allow`, 之前 `pm grant` 读写外部存储; `post_notifications` 只在 API 33 起 `pm grant`; `ignore_battery_optimizations` 用 `dumpsys deviceidle whitelist +`; 悬浮窗, 使用情况访问, 修改系统设置, 录屏用 `appops set`; `write_secure_settings` 用 `pm grant`; `accessibility_service` 用 `settings put secure enabled_accessibility_services` (追加宿主的服务) 与 `accessibility_enabled 1`; `notification_access` 在 API 27 起用 `cmd notification allow_listener`, 之前只能在设备上开启; `xiaomi_background_popup`, `vivo_background_popup`, `shizuku`, `local_network` 只能在设备上开启, 汇总里列为 `ON_DEVICE`. 包里有文件 (且没有 `--no-files`) 时, 即使权限配置里没有 `all_files_access` 或指定了 `--no-permissions`, 也授予存储权限 (T33 的补充, 理由 `files`) | P8.2 结束 |
| T38 | `deploy` 的口令与 inbox 写入 (P7.5 / P7.7 定稿) | 口令只经 `--password` 的不回显输入或环境变量 `AUTOJS6_COMPANION_PASSWORD`, 不进命令行参数, 输出, 日志与证据. write 路线 (`content` 有 `write`) 经 `adb exec-in "head -c <字节数> | content write ..."` 的标准输入; push 路线把口令写进本机 `mkdtemp` 下 0600 的临时文件再 `adb push`, 推完清零删除, 外部 inbox 中本次的文件在任务结束后由 PC 删除 (T35). 实测: API 24 上 `adb exec-in` 收不到标准输入 (文件建出但 0 字节), 所以 push 路线不用 `exec-in`. 瘦身包与口令文件名为 `aj6c-<随机>.aj6pack` / `.pw` | P7.8 结束 |
| T39 | `deploy` 的索引, 安装与选择细节 (P7.5 定稿) | 官方索引按需使用: 只在有仅清单的插件, 内嵌包 ABI 不符或 `--latest` 时才取; 不可达时记一条说明, 相关插件 `UNAVAILABLE` (退出码 31); `--offline` 从不联网. 退役包名用命令行内置的快照 (与宿主 `CompanionRetiredPackages` 相同, Q18 A 照常计划只附替代提示). 下载的插件安装前核对官方签名与 APK 清单 (包名, versionCode), 不符记 `REJECTED`. 安装超时 = max(5 min, 2 min + 5 s/MiB) (API 24 模拟器刚开机时装 53 MB 的宿主超过 300 s). 提供 `--categories` (Q27 A), 汇总列出 `leftOut` / `leftOutPlugins` | P7.8 结束 |
| T40 | 伴生包结果页 "受限设置" 提示的判断 (Q23 B 定稿) | 普通应用读不到其他应用的 appop `ACCESS_RESTRICTED_SETTINGS` 与 Android 15 的 ECM 状态 (`core/accessibility/control/RestrictedSettings`), 所以按条件判断: API 33+, 本次装上或更新, 有无障碍服务且不在 `enabled_accessibility_services` 中, `getInstallSourceInfo().packageSource` 为本地文件 (3) 或下载文件 (4) (`RestrictedSettings.assess` 为 LIKELY); 来源不明 (0, 例如 ColorOS 系统安装器) 不提示, 与 P5.2 实测一致; 不经 Shizuku / Root 精确读取. 判断在界面层 (`ui/companion/apply/CompanionRestrictedA11y`, `State.Result.restricted`), 从系统页面返回时重算. 宿主 `5e741b65a` | P10 结束 |
| T43 | `deploy` 在改动设备之前检查入口 (P8.1) | 设备上的 AutoJs6 保留 (KEEP) 或跳过 (SKIP) 且有部分要应用时, 宿主一步先用 `dumpsys package <宿主包名>` 看是否声明了授权名 `<宿主包名>.companion` (API 24 - 35 都列为 `[授权名]:`); 没有时该设备以 "nothing was changed" 失败并提示 `--host-apk` (退出码 30), 演练同样报出; dumpsys 读不到该包时不拦, 留给 `info`. 此前要先装插件, 授予权限, 到 `info` 才失败. 命令行 `7be6cde`, Sony Z5 (AutoJs6 6.0.4) 实测 | P10 结束 |
| T44 | 契约 v1 之内新增能力的探测 (Q38 B) | `info` 的应答加 `features` (字符串数组), 列出 v1 之后加入的能力, 当前只有 `plugins` (`apply` 接受 extra `plugins`); 旧宿主没有该字段, 契约版本仍为 1 (只增). 命令行给了 `--plugin-settings` / `--no-plugin-settings` 时, 在宿主一步之后, 装插件与授权之前读 `info`: 不含 `plugins` 时该设备失败 (退出码 30, 提示升级 AutoJs6; 宿主一步刚装了 AutoJs6 时说明只装了 AutoJs6, 否则说明没有改动), 演练只记一条说明; 没给这两个选项时不检查, 与 1.0.0 相同. 宿主 `37c92fcc9`, 命令行 `672c9d2` | P10 结束 |
| T45 | `build` 写出的伴生包 (P9.1) | 插件只取官方索引 (D4): 不在索引里的名称被拒绝 (已退役的提示替代包名), 索引里仍有的退役包名照常放入并记一条说明 (Q18 A); 下载核对大小, SHA-256, 官方签名, 包名与版本, 包库里已有且校验通过的不再下载. `pack.json` 的宿主一栏依次取 `--host-apk` 的安装包, 设置归档记录的宿主, 内置默认 (`org.autojs.autojs6`, 6641, 6.8.1); 来源设备的 `model` 为 `autojs6-companion <版本>`, `sdk` 取设置归档的值, 否则 24, `abis` 为 `--abi` (默认 arm64-v8a). 设置归档原样复制, 不解密. 先写到同目录的临时文件, 按 `inspect` 的校验自检通过后改名, 已存在的输出要 `--force`. 命令行 `672c9d2` | P10 结束 |
| T46 | 命令行库接口的稳定范围 (P9.2) | 入口 `inspectPackFile`, `deploy`, `build`, `companionEnvironment`, 渲染函数, 进度事件 (`device`, `install`, `download`, `inbox`, `task`, `resolve`, `write`, `check`), 错误类与 `exitCodeOf`; 1.x 之内导出, 选项, 报告字段, 事件类型与字段只增不改, `test/fixtures/api/exports-1.1.0.json` 列出 1.1.0 的导出并由测试核对, `test/types/usage.ts` 编译检查用法; 只有 ES 模块, Node >= 22 (CommonJS 宿主用动态 `import`); 1.1.0 的 `deploy` / `build` 不能取消 (1.2.0 起经选项 `signal` 取消, T51, 只增); 监听器抛出的异常被忽略. 说明在命令行 `docs/library.md`. 命令行 `672c9d2` | 1.x 只增不改 |
| T47 | VSCode 扩展引入库的方式 (Q41 A) | 库 1.1.0 打进扩展的 CommonJS bundle: `esbuild.mjs` 的插件把库的 `dist/version.js` (`createRequire(import.meta.url)` 读 `package.json`) 换成常量 `VERSION`, bundle 中留有 `import.meta` (esbuild 的 `empty-import-meta` 警告) 即构建失败; 运行时 `import('autojs6-companion')` 懒加载, 不拖慢扩展启动. 依赖写作 devDependencies 的 `file:../AutoJs6-Companion-CLI` (已在 bundle 中, 放 dependencies 时 vsce 会跟随链接收集命令行仓库的 `node_modules` 而失败), 命令行发布到 npm 后改为版本号. `engines.vscode` 保持 `^1.75.0`: 没有全局 `fetch` 的 VS Code 1.75 - 1.81 (Node.js 16) 上检查与部署照常, 部署自动离线并在输出里说明, 制作提示需要 1.82. vsix +79757 字节. 扩展 `150f699` | 扩展 2.0 或库 2.0 |
| T48 | VSCode 扩展的取消与并发 | 通知上的 "取消" 只停止等待并在输出面板写明, 不给库传中止信号: 库 1.1.0 不能取消 (T46), 设备上中途停止会留下半套状态, 命令行同样没有取消; 部署继续到结束, 汇总照常写出. 同一时间只跑一个伴生包任务 (检查, 部署, 制作), 第二个被拒绝并提示. 扩展 `150f699` | 库支持取消时 |
| T49 | 进度流的行格式 (Q42 A, 第四期) | `deploy` 与 `build` 的新选项 `--events`: stdout 每行一个 JSON 对象 (UTF-8, LF, 写完一行即刷新). 第一行 `{"type":"start","schema":1,"version":"<命令行版本>","command":"deploy" 或 "build","serials":[...]}` (build 的 `serials` 为空数组); 中间每行是一个进度事件 (`src/events.ts` 的 `CompanionEvent` 原样序列化, 含 `type`, `serial`, `message`); 最后一行 `{"type":"result","exitCode":N,"report":{...}}`, `report` 与 `--json` 输出的对象相同; 没有报告的失败 (用法, 包被拒, adb 不可用等) 最后一行是 `{"type":"error","exitCode":N,"message":"..."}`. stderr 的英文行照旧; `--events` 与 `--json` 同时给出时按 `--events`; 调用方忽略未知的 `type` 与字段. 流里只有包名, 版本, 大小, 计数与状态 (R4). 实现细节 (P11.2): deploy 的 start 行在选定设备后写出, `serials` 为实际选中的设备, 选定之前就失败时为空数组并接 error 行; build 一开始就写 start 行; 参数解析出错 (未知选项, 缺包路径) 也以 start 与 error 两行收尾; 几台设备共用一次下载时 `download` 事件只记在第一台请求它的设备上; 带 `--events` 时口令只读环境变量 `AUTOJS6_COMPANION_PASSWORD`, 再给交互式的 `--password` 是用法错误 (退出码 2); `--help` / `--version` 与 `--events` 同时给出时照常打印帮助或版本, 不输出流; `inspect` 与 `plugins` 不接受 `--events`; 库新增导出 `EVENT_STREAM_SCHEMA` 与行类型 `StreamStartLine` / `StreamResultLine` / `StreamErrorLine` / `StreamLine` | P11.2 实现时; 发布后受 T46 约束 |
| T50 | `plugins` 子命令 (jetbrains Q34 A, Q43 B) | `autojs6-companion plugins [--json] [--refresh]`: 列出官方索引的插件. 文本为表格 (短名, 最新版本, 标题); JSON 为 `{"version", "plugins":[{"name" (短名, 可直接给 `--plugin`), "packageName", "title", "description" (英语), "iconUrl", "versionName", "versionCode", "requiresHostVersion", "supportedAbis" (无原生代码为 null), "assets":[{"abi", "name", "sizeBytes"}]}], "retired":{"<旧短名>":"<新短名>"}}`, `plugins` 按短名升序. 实现 (P11.1) 与其他命令的 JSON 一致, 另有 `"tool"`, `"command":"plugins"`, `"exitCode":0`; `assets[].abi` 为 null 表示文件名不带 ABI (universal, 或一个文件适用全部 ABI); 只有预发布版本的条目不列出; `retired` 合并内置快照与索引的退役名单. 索引不可达且没有缓存时退出码 20 (有缓存时用缓存, 与 deploy / build 相同), 不新增退出码. 库新增导出 `listPlugins` 与对应的渲染函数; `LatestRelease` 新增可选字段 `description`, `iconUrl` (只增). 不带全部语言的说明 (Q43 的另一选项, 以后可只增) | P11.1 实现时; 发布后受 T46 约束 |
| T51 | 安全取消的语义 (Q44 C, Q45 A, Q46 A) | 库: `deploy` / `build` 的选项新增 `signal?: AbortSignal`. 取消点在步骤之间: 每台设备开始前, 每个包安装前, 授权前, 写入 inbox 前, 发起无人值守导入前; build 的每个下载前与写包前. 进行中的 adb 安装做完; 进行中的下载中止并删掉临时文件; 已发起的无人值守任务等到结束 (至多 `taskTimeoutMs`), 结果照常 (Q46 A, 不改宿主契约). 被拦下的项与没做完的设备状态为新取值 `cancelled`, `device` 事件的 `status` 同样新增 `cancelled`, 另有新事件 `cancel` (请求已收到). build 被取消时不留输出文件. 退出码新增 32 = 已取消 (请求了取消且有项因此没做; 请求到达时已全部做完则按原退出码). 命令行: 第一次 Ctrl+C (SIGINT) 请求取消并在 stderr 说明, 第二次强行结束; 带 `--events` 时另读 stdin, 一行 `cancel` 即请求取消, stdin 关闭不算取消; 不带 `--events` 时不读 stdin (不回显的口令输入照旧). 取代 T48 对命令行与库 1.2.0 起的 "不能取消". 实现补充 (P11.3, 命令行 `48a01d8`): 取消请求到达时库发出一次 `cancel` 事件, 命令行把它的说明写到 stderr (deploy 与 build 的文案不同), 第一次 Ctrl+C 另提示再按一次立即结束; deploy 另有两个检查点: 插件或授权期间被取消时不询问入口, 不做瘦身包; 写入瘦身包之后, 写口令文件之前. push 路线已推送的瘦身包由收尾删掉, write 路线已写进私有 inbox 的按契约约 1 小时后删除, 两条路线都不会留下口令文件; 宿主安装前被取消时不再规划插件, 该设备只列出粗粒度的未做步骤; 退出码按 30 > 32 > 31 取 (有设备失败时仍为 30); `summary.cancelled` 与文本汇总的 ", N cancelled" 只在请求了取消时出现 (T52); 权限行沿用 `GRANTED x/y`, 被取消的权限写在详情 `cancelled: ...` (与 failed 相同); adb 子进程脱离终端的进程组, 终端的 Ctrl+C 不打断进行中的 adb 命令; 第二次 Ctrl+C 的退出码 130 是终端惯例, 不在 T25 的表里; 新导出 `CancelledError` (build 被取消时抛出) 与 `removePartial`, 类型 `CancelEvent`; README 的退出码表 30 / 31 / 70 自 1.0.0 起错位一行, 本期一并改正 (10 种语言) | P11.3 实现时; 发布后受 T46 约束 |
| T52 | 1.2.0 的兼容核对 | 已有命令不带新选项时, stdout / stderr 与退出码同 1.1.0 (快照测试); `test/fixtures/api/exports-1.1.0.json` 的核对保留, 另加 `exports-1.2.0.json`; 报告字段只增, 新的状态取值 `cancelled` 只在调用方请求了取消时出现. 核对结果 (P11.6): 1.1.0 的用例期望值都没有改而全部通过; 原先写的 "`--offline` 多余的那句说明除外" 不再需要, 那句说明的条件在 1.1.0 已经改好 (P11.4 只补了回归测试). 唯一变化的已有输出是 `--help` 的文本, 只增: 命令清单加 `plugins` 一行, 新增 "Options of plugins" (`--refresh`), `--json` 的适用命令加上 plugins, 新选项 `--events` 三行, 退出码一行末尾加 "32 cancelled", 末尾加两行 Ctrl+C 取消的说明; 原有各行的文字不变 (`--json` 与退出码两行只在末尾追加). 导出清单由 `test/api.test.mjs` 核对两份: 1.2.0 有 179 个, 是 1.1.0 的 172 个加上 `listPlugins`, `renderPluginsText`, `renderPluginsJson`, `runPlugins`, `EVENT_STREAM_SCHEMA`, `CancelledError`, `removePartial` | P11.6 |
| T53 | VSCode 扩展跟进 (Q47 A) | 命令行 1.2.0 发布到 npm 之后: 依赖改 `^1.2.0`, 通知上的 "取消" 给库传 `AbortSignal` (取代 T48 的 "只停止等待"), 文字说明 "等当前步骤完成后停止"; 版本号由 P12 的卡片按当时仓库状态定 (3-probe 在同一仓库的版本安排优先); JetBrains 一端是否做安全取消由 jetbrains 主题决定 (调度会话在其看板登记) | P12.1 |
| T54 | VSCode 扩展取消之后的界面 (P12.1) | 点 "取消" 立即给库的 `AbortSignal` 发出中止, 输出面板写一行说明 (部署: 进行中的安装会做完, AutoJs6 已开始的任务等它结束, 没开始的步骤不再做; 制作: 进行中的下载停止, 伴生包不写出, 已经开始写入时除外); 工作没结束时, 可取消的进度通知换成不可取消的 "正在停止部署 / 制作 ... (等当前步骤完成)", 直到库返回. 命令在工作真正结束后才返回, 任务的占用持续到结束 (同一时间只跑一个, T48 的并发规则保留). 部署结束后, 在库的英文汇总之后按设备列出本地化的 "因取消而没做的项" (取报告 `undone` 里以 `: CANCELLED` 结尾的条目: AutoJs6, 某个插件, 某项权限, 以及没有单独条目的步骤: 整台设备, 全部插件, 全部权限, 应用步骤), 并说明再次部署即可补齐; 部署取消的汇总通知为 warning (有设备失败时为 error). 制作被取消时库抛出 `CancelledError` (按类或 `name` 识别), 扩展写一行 info 并以 info 通知, 不当作错误. 测试用 `cancel()` (通知按钮走同一路径) 与 `onEvent`. 写法: 报告里项的 outcome 是大写 `CANCELLED` (与其他 outcome 一致), 设备与 `device` 事件的 status 是小写 `cancelled`; T51 说的 "新取值 `cancelled`" 指同一取值在两处的写法. 扩展 `44bc171` | 扩展 1.4.0 上架 |

## 4. 红线 (所有阶段必须遵守)

- R1 设备上任何入口都不静默应用伴生包: 必须经过概览与确认页. 唯一的无确认通道是 T13 的 shell 入口.
- R2 无人值守入口对 shell / root 以外的调用方一律拒绝, 不留调试后门, 不按文件位置或意图附加数据放行.
- R3 非官方签名, 哈希不符, 包名或版本与清单不符的 APK 不交给任何安装器, 结果里写明原因.
- R4 凭据与口令不写日志, 不进结果文档, 不出现在命令行参数里; 校验工具与 inspect 命令从不打印设置值.
- R5 伴生包可能有几百 MB: 不整包读入内存, 不整包复制到 `cacheDir`; 缓存里的 APK 用完即删; 写出失败或取消时删除不完整的文件.
- R6 条目名从不直接拼成文件路径: `files/` 下的相对路径先规范化并确认落在工作目录内, 再写入.
- R7 不降级已安装的插件, 不卸载任何包, 不删除用户文件 (覆盖时旧文件进回收站).
- R8 不改设置归档格式与现有导入行为; 泛化批量安装器时, 插件安装向导的现有行为与测试保持不变.
- R9 纯逻辑 (清单编解码, 读取校验, 计划器, 权限映射) 做成只依赖原始类型的对象, JVM 单测覆盖; 不为它们引入 Robolectric.
- R10 PC 命令行只对用户指定或确认的设备操作; 默认不对多台设备并发执行, 除非给出 `--all` 或多个序列号.

## 5. 阶段任务

批次划分, 并行关系与每批的文件边界见看板与 `notes/companion/batch-N-cards.md`. 每条的验收标准写在条目里; "设备" 指验收需要的设备.

### P0 立项 (已完成)

- [x] P0.1 调研, 四轮选择题, 本文与看板 (2026-11-14; 笔记 `notes/companion/research-01` 至 `04`, brief.md).

### 第一期: 包格式, 导出, 设备内应用 (宿主)

#### P1 包格式与纯逻辑 (批次 1; 不需要设备; 一个会话, 条目按序)

- [x] P1.1 格式规范与清单编解码. 写 `docs/companion/pack-format-v1.md` (zip 结构, `pack.json` 字段, 大小限制, 读取规则, 错误码, 与附录 B 草案的差别); `core/companion/CompanionPackManifest.kt` 经 `SettingsJson` 编解码. 验收: 单测覆盖每个必填字段缺失, 类型错误, 重复键, 未知字段忽略, 更高 `formatVersion` 的警告; 编码结果与规范示例逐字节一致.
  - 证据 (E1, 2026-11-15): `CompanionPackManifestTest` 12 个用例全部通过: 34 个必填字段逐个删除与置 null, 类型错误, 重复键与语法错误, 未知字段忽略, `formatVersion` 2 与其他宿主包名的警告, 格式拒绝的值 (非 UTF-8 / 大写摘要 / 非法包名与路径 / 文件与目录冲突等), 超限为 `TOO_LARGE`, 条目顺序; `encodesTheExampleOfTheFormatDocument` 从规范 3.1 节截取示例, 与 `toText()` 逐字节一致且解码相等. 规范新增文件 `pack-format-v1.md` (第 1 - 8 节与 "与草案的差别" 附录). 结构与错误码在 `CompanionPack.kt` (`CompanionPackException.Reason` 18 个错误码).
- [x] P1.2 读取器 `CompanionPackReader` (T3). 验收: 用构造的样本包单测: 正常包, `pack.json` 不在第一个, 重复条目, `..` 与绝对路径, 反斜杠, 超限的 `pack.json` / 内嵌归档, 截断, 清单列出而缺少的条目, 清单未列出的条目, 流出 APK 时哈希不符; 每种给出确定的错误码. 读取过程的堆占用与包大小无关 (用 200 MB 的稀疏样本验证峰值).
  - 证据 (E1, 2026-11-15): `CompanionPackReaderTest` 21 个用例全部通过 (验收所列每种情形各有确定错误码, 另含条目顺序, 压缩方式, 大小与摘要, 内嵌归档须能读成设置归档, 第二遍按序一次流出, 来源变化 `SOURCE_CHANGED`, 取消删除半成品, 进度, 来源出错 `IO_ERROR`); `CompanionPackHeapTest` 1 个用例: 含 200 MB 稀疏安装包的包 (209719446 字节) 校验全部摘要并流出该安装包, 堆峰值高于基线 1048576 字节, 测试线程分配 928592 字节 (2 MB 安装包时 716880 字节), 写出该包分配 2321504 字节; `CompanionPackSamplesTest` 1 个用例: P1.5 的 24 个样本经读取器的结果与 `expected.json` 一致. 只用 `ZipInputStream` 顺序读取, 只认位于文件末尾的结尾记录 (T24); 第一个条目不是 `pack.json` 时不论其名称一律为 `MANIFEST_NOT_FIRST` (规范 4.1).
- [x] P1.3 写入器 `CompanionPackWriter` (T1). 验收: 写出再读回的往返单测; APK 与内嵌归档为 STORED 且 CRC, 大小, sha256 与清单一致; 取消或异常时调用方能得到明确结果以删除半成品; 超过 4 GiB 在写出前拒绝.
  - 证据 (E1, 2026-11-15): `CompanionPackWriterTest` 7 个用例全部通过: 往返, 用 `ZipFile` 核对 STORED 条目的 CRC / 大小 / sha256 与清单一致, 取消与来源异常得到 `Result.Failed` (含 `outputTouched`) 且 `write(draft, File)` 已删除半成品, 超过 4 GiB (有大小提示时与只能先测量时) 在写出任何字节前拒绝, 格式拒绝的草稿为 `INVALID_MANIFEST`, 进度覆盖测量与写出两遍.
- [x] P1.4 计划器 `CompanionPackPlanner` 与 `CompanionPlan` (T5, D11, D4). 验收: 单测矩阵覆盖 未安装 / 已装相同 / 更高 / 更低版本, 已装同名但非官方签名, ABI 不符 (有 / 无索引可下), minSdk 与宿主最低版本不满足, 仅清单且离线, "改用最新版" 开关开 / 关, 已退役包名 (给出替代包名的提示), 3-Setup Installer 排在首位, 文件的 跳过 / 覆盖 两种策略.
  - 证据 (E1, 2026-11-15): `CompanionPackPlannerTest` 13 个用例全部通过, 覆盖验收所列矩阵, 另含签名者都不是官方证书时拒绝, 取消勾选的插件与三个部分的开关, 文件与目录冲突, 权限预选与不支持的条目, 宿主说明, 系统确认次数与所需缓存, 每个原因属于其动作. 输入与输出见 T23 与 `pack-format-v1.md` 第 7 节; 已退役包名按 Q18 推荐项 A 先行 (附录 C).
- [x] P1.5 校验工具 `tools/companion/pack_inspect.py` 与样本包生成脚本 `tools/companion/make_samples.py` (输出到 `tools/companion/samples/`, 含上面各种畸形包). 验收: 对正常样本输出 `structure: PASS`, 对每个畸形样本输出对应的 `FAIL` 行并以非零退出; 从不打印设置值; 对内嵌归档调用 `tools/settings/archive_inspect.py` 的检查.
  - 证据 (E1, 2026-11-15): `py -3.12 -I tools/companion/make_samples.py --verify` 输出 `samples: 24 checked, all as expected` (3 个正常样本; 21 个畸形样本覆盖可由文件构造的全部 15 个错误码, 其余 `SOURCE_CHANGED` / `CANCELLED` / `IO_ERROR` 由 P1.2 / P1.3 单测覆盖; 重复生成逐字节一致). `valid-full.aj6pack` 输出 `settings: 2 categories, 0 plugins, plain; 778 bytes; archive_inspect: 2 categories, 0 plugins, PASS` 与 `structure: PASS (0 problems)`, 退出码 0; `bad-dotdot.aj6pack` 输出 `FAIL BAD_ENTRY_NAME: 'files/../evil.js' is not an entry name of the format` 与 `structure: FAIL (1 problems)`, 退出码 1; `valid-newer-format.aj6pack` 输出 `WARN NEWER_FORMAT` 后仍为 `structure: PASS`. 内嵌归档经 import `tools/settings/archive_inspect.py` 的 `Inspector` 检查, 输出只有类别数与插件数, 不含设置值.

#### P2 导出 (批次 2, 与 P3a / P3b 并行; 设备: 模拟器 API 35 与一台真机)

- [x] P2.1 已安装官方插件采集 `CompanionPluginCollector`: 只取官方签名的已安装插件, 读出版本, ABI, minSdk, APK 路径与大小; 分包安装的插件只能记为仅清单. 验收: 纯逻辑部分单测; 设备测试在装有至少 3 个官方插件的设备上核对采集结果与 `pm list packages` 一致.
  - 证据 (E1 + E2, 2026-11-15, 宿主 15f35fa47): `core/companion/CompanionPluginCollector.kt` (纯逻辑: 去重, 排除 AutoJs6 自身 / 非插件 / 非官方签名 / 包名或 versionCode 无效的包, 分包安装与读不出的 APK 只能仅清单, 3-Setup Installer 排首位其余按标题) 与 `CompanionExportSources.installedPlugins` (插件中心的已安装快照 + 签名证书 + 元数据缓存); `CompanionPluginCollectorTest` 7 个用例通过. 设备 `tools/companion/device_export_check.py plugins`: 临时 AVD API 35 (4 个官方插件) 与 XQ-AT72 (20 个官方插件) 上采集结果与 `pm list packages` 一致 (官方前缀下的包都已提供或注明排除原因), 每个插件的 versionCode, `pm path` 的路径数 (是否分包), base.apk 路径与大小都与 dumpsys / stat 一致 (20 / 20).
- [x] P2.2 权限配置采集 (D14): 权限向导 13 项的已授予状态与无障碍服务是否开启, 映射为清单的 `permissions`. 验收: 映射的单测; 设备上与抽屉里的开关状态一致.
  - 证据 (E1 + E2, 2026-11-15, 宿主 15f35fa47): `core/companion/CompanionPermissionCollector.kt` (13 个 id 都是格式允许的 id; 初始勾选本机显示且已授予的条目; 按向导顺序转为 `permissions`; 全不选且无障碍服务未勾选时不带权限配置; 本机不显示的条目折叠, 仍可为其他设备勾选); `CompanionPermissionCollectorTest` 6 个用例通过. 设备 `device_export_check.py permissions`: AVD 与 XQ-AT72 上 13 行与抽屉开关所用的检查逐行一致 (0 行不同), adb 能判断的行 (AVD 4 行, XQ-AT72 5 行) 与系统一致, 无障碍服务与 `enabled_accessibility_services` 一致. 观察 (未改): 宿主 `AppOps.isOpPermissionGranted` 只认 app op 的 allow, app op 为 default 而权限已授予时 (XQ-AT72 的使用情况访问权限) 抽屉与导出都显示未授予, 系统实际允许.
- [x] P2.3 脚本与项目文件选择: 工作目录下勾选文件或文件夹 (文件夹递归), 显示数量与体积; 默认不选; 排除 `backups/settings/` 与以 `.` 开头的条目. 验收: 选择结果转成相对路径清单的单测 (含符号链接与超长路径的拒绝); 设备上勾选一个项目文件夹后数量与体积正确.
  - 证据 (E1 + E2, 2026-11-15, 宿主 15f35fa47): `core/companion/CompanionFileSelection.kt` (勾选文件夹即递归包含; 在已勾选的文件夹下取消勾选改为勾选其余内容; `backups/settings` 与以点开头的条目不列出也不携带; 符号链接拒绝且不跟随; 超过 1024 字节的路径或 255 字节的段, 格式不接受的名称与只差大小写的路径拒绝; 超过 4000 个文件或文件列表约 896 KiB 时停止并提示); `CompanionFileSelectionTest` 10 个用例通过 (真实符号链接的用例在没有创建权限的 Windows 上跳过, 由构造节点的用例覆盖). 设备 `device_export_check.py files --real-folder`: AVD 与 XQ-AT72 上在工作目录建的项目文件夹 (含 `.git/` 与 `.nomedia`) 解析为 4 个文件 7993 字节; XQ-AT72 的真实项目 `Ant-Forest-003` 139 个文件 5475276 字节, `Node.js-Test` 3461 个文件 31599467 字节, 都与设备上 `find` (除去以点开头的条目) 一致.
- [x] P2.4 导出向导 `CompanionPackExportWizard` 与入口 (T21 的 "导出伴生包"). 步骤: 插件 (逐个选内嵌或仅清单, 未勾选 3-Setup Installer 时提示, T7) -> 设置 (复用分类勾选与口令步骤, 经 `SettingsArchiveWriter` 写到缓存) -> 权限 (P2.2) -> 文件 (P2.3) -> AutoJs6 自身安装包 (T18) -> 名称与保存位置 (系统 "创建文档", 建议名 `autojs6-companion-<yyyyMMdd-HHmmss>.aj6pack`) -> 写出 -> 完成. 验收: 页面重建后步骤与选择保持; 每一步都可返回; 预计体积随选择更新.
  - 证据 (E1 + E2, 2026-11-15, 宿主 15f35fa47): `ui/companion/export/` (向导 `CompanionPackExportWizard`; 无视图的 `CompanionPackExportFragment` 挂在 "管理 AutoJs6 设置" 页上, 状态 `CompanionPackExportState` 以 JSON 存入实例状态, T27; 设置步骤原样嵌套 `SettingsCategoryPickerStep` 与 `SettingsExportWizard.PasswordStep`), 设置页加 "导出伴生包" 一行, 文案 11 种语言 (`strings_companion_export.xml` 83 条). 单测 `CompanionPackExportStateTest` 6 个, `CompanionPackExporterTest` 5 个, `CompanionExportMessagesTest` 2 个用例通过 (状态往返, 页码与返回, 预计大小, 由状态构造的待写内容写出后读回; 各语言名称与占位符一致, 只用 ASCII 标点, 每条都被使用). 设备 `CompanionPackExportWizardDeviceTest` 4 个用例在 AVD (41 s) 与 XQ-AT72 (20 s) 上全部通过: 六页逐页经对话框的视图点击, 每页在进程内重建与 "不保留活动" (经系统服务) 后步骤与选择不变, 每页 "上一步" 回到前一页 (设置页回到插件页), 取消勾选插件, 切换仅清单, 勾选文件夹后预计大小随之变化, 名称页打开系统 "创建文档" 后用返回键离开回到名称页, "取消" 结束向导并清空缓存.
- [x] P2.5 写出与进度: 哈希预计算与写出共用一个进度对话框, 可取消; 取消, 空间不足, 写出失败时删除所建文档并说明原因; 完成页显示文件大小与各部分数量. 验收: 设备上导出含 3 个内嵌插件 + 1 个仅清单 + 设置 + 权限 + 1 个项目文件夹的伴生包, `pack_inspect.py` 通过; 写出中途取消后目标位置没有残留文件.
  - 证据 (E1 + E2, 2026-11-15, 宿主 15f35fa47): `CompanionPackExporter.write` (能读出可用空间时先按预计大小核对, 截断后写入, 不完整时删除文档; 写入器的失败映射为取消 / 空间不足 / 达到 4 GiB / 来源变化 / 内容不合格式 / I/O, 失败页写明原因与文档是否已删除; 写出中页面重建时保留文档并重新写出). 设备 `device_export_check.py export`: AVD 与 XQ-AT72 上导出 3 个内嵌插件 + 1 个仅清单 + 设置 (29 个非敏感分类) + 权限配置 + 项目文件夹 (4 个文件) 的伴生包 (XQ-AT72 上 12967099 字节, 预计大小高出 11021 字节), 拉回后 `pack_inspect.py` 输出 `structure: PASS (0 problems)`; 写出约 1/4 时取消得到 CANCELLED 且文档已删除, 空间不足在写出前拒绝且文档已删除, 导出缓存为空. androidTest: 文档为文件的写出走到完成页 (显示大小与各部分数量, 包可读回); 写出中点 "取消" 后失败页说明已删除且文件不存在, "上一步" 回到名称页; 写出中重建页面后重新写出并完成.

#### P3a 安装链路泛化与权限预选 (批次 2, 与 P2 / P3b 并行; 设备: 模拟器 API 35)

- [x] P3.4 权限向导支持外部预选: `PermissionWizardDialog` 接受一组条目 id 作为本次预选 (不改用户保存的配置), 已授予的照常显示为完成. 验收: 现有权限向导行为与测试不变; 设备测试以一组 id 打开向导后预选正确.
  - 证据 (E1 + E2, 2026-11-15, 宿主 c1b1266df): `PermissionWizardDialog.show(activity, isFollowedByAnotherWizard, preselectedIds, preselectionLabel, onFinished)`, 预选做成本次运行的临时自定义配置 (`WizardSelectionPolicy.preselectionProfile`), 下拉框显示临时条目 (默认 "自定义", 调用方可传标签), 不写上次配置与已保存的自定义配置; 不认识的 id 与本机无法申请的条目不勾选, 已授予的显示为完成. 单测: `WizardSelectionPolicyTest` 新增 1 个用例, 插件中心与向导两个包 66 个测试类 357 个用例全部通过. 设备: 临时 AVD (API 35) 上 `tools/companion/p3a_device_check.py wizard` 13 项 PASS (6 个 id 含 1 个已授予, 1 个本机不适用, 1 个不存在; 10 行逐行核对勾选与完成状态; 下拉框标签; 以已保存的自定义配置作上次配置时向导前后存储不变).
- [x] P3.5 批量安装器泛化 (T7, T6, R8): 条目的来源抽象为 "下载 (url, sha256)" 或 "本地提供方 (挂起函数, 返回缓存里的文件)", 进度对话框与汇总照用; 交给安装器之前增加官方签名校验, 不通过的项计失败并说明. 验收: 插件安装向导的现有测试全部通过; 新增单测覆盖本地来源的成功, 提供方失败, 哈希不符, 非官方签名; 设备测试用本地 APK 来源装一个官方插件成功, 用重签名的同包名 APK 被拒绝且没有唤起任何安装界面.
  - 证据 (E1 + E2, 2026-11-15, 宿主 c1b1266df): 来源 `PluginInstallSource` (`Download(url, sha256)` / `Local(sha256, provide)`), 目标 `PluginInstallTarget`, 结果 `PluginInstallResult` (`PluginInstallSource.kt`); 新入口 `PluginInstallWizardInstaller.install(context, targets, ...)` 挂起并按目标顺序返回逐项结果, 缓存里最多同时 2 个安装包; 插件安装向导 `start` 改为把向导行转成下载目标 (R8), 行为不变. 本地来源与 `requireOfficialSigner` 的目标经 `PluginPackageVerifier` 要求官方证书 (T6, 读不出签名同样不通过, 失败为 `UnofficialSigner` 并附本地化说明), 每次安装前重新探测安装器插件 (T7). "安装未知应用" 权限在新入口里只在第一次交给系统安装器之前才问. 单测: 新增 `PluginInstallStepsTest` 8 个用例 (本地来源成功, 提供方失败, 哈希不符, 非官方签名与读不出签名, 取消, 缓存需求, 向导行转换, 已安装判定), `PluginPackageVerifierTest` 新增 1 个; 插件中心与向导两个包 66 个测试类 357 个用例全部通过 (含插件安装向导的现有测试). 设备: 同一临时 AVD 上 `p3a_device_check.py local` 用官方发布的 Pinyin4j 1.3.2 (versionCode 26, sha256 与官方发布清单一致) 作本地来源 3 项 PASS (INSTALLED, 安装后 versionCode 26, 提供方只调用 1 次且缓存清空; 系统安装确认由维护者点按); 用临时 keystore 重签名的同包名 APK 4 项 PASS (FAILED `UnofficialSigner`, 前台没有安装界面也没有 "安装未知应用" 设置页, logcat 中安装器启动 0 次, 未安装, 缓存清空).

#### P3b 打开, 概览与发现入口 (批次 2, 与 P2 / P3a 并行; 设备: 模拟器 API 24 / 35 与一台真机)

- [x] P3.1 来源与概览页: `CompanionPackSource` (URI 或文件), 概览显示名称, 导出时间, 导出设备与宿主版本, 各部分数量与体积, 警告 (更高格式, 其他宿主包名); 读不出时的失败页写明原因并可改选文件. 验收: 设备上打开 P1.5 的正常样本与三种畸形样本, 显示分别正确.
  - 证据 (E1 + E2, 2026-11-15, 宿主 e9fc4b923): `ui/companion/apply/` 的 `CompanionPackSource` (URI 或文件, 页面重建时以文本保存), `CompanionPackOverview` (纯逻辑: 各部分数量与体积, 来源, 警告, 导出时间与 Android 版本的文字), `CompanionPackFailure` (18 个错误码归为不完整, 已损坏, 清单无效, 过大, 设置归档无效, 读取中被改动, 无法读取 7 类与 "不是伴生包"), `CompanionPackApplyModel` (先读 `pack.json` 显示概览, 再做校验安装包摘要的第一遍, 进度在标题下的状态行, 通过后把设置归档副本留在 `cacheDir/companion-apply/`), `CompanionPackApplyActivity` 的概览页 (插件清单折叠) 与失败页 (原因, 错误码与详情折叠, "其他文件" 改选); "继续" 由 `CONTINUE_AVAILABLE = false` 隐藏, P3c 打开它并实现 `onContinue` (取 `Check.Passed.verified` 与 `source`). 单测 `CompanionPackOverviewTest` 6 个 (24 个样本按页面的读法: 3 个概览, 其余失败码与失败类别一致) 与 `CompanionPackApplyStringsTest` 2 个 (11 种语言条目齐全, 占位符一致, 只用 ASCII 标点, 源码用到的文字都已定义) 通过. 设备: `tools/companion/p3b_device_check.py` 在模拟器 API 35 (emulator-5620) 与 API 24 (emulator-5622) 上 samples 10 / 10 PASS: valid-full / valid-minimal / valid-newer-format 进入概览并通过校验 (更高格式带警告, 空包带说明), bad-truncated / bad-apk-hash / bad-invalid-manifest / bad-settings-archive 分别显示 "不完整" / "已损坏" / "清单无效" / "设置归档无效" 的失败页, bad-manifest-not-first / bad-not-a-zip / 普通 zip 给出 "不是伴生包" 的提示; API 35 与 API 24 的截图核对过版面 (两张表的标签列对齐, 小屏不滚动即见校验结果).
- [x] P4.1 "用 AutoJs6 打开" (T11): 导出的入口活动, 识别后进入概览页; 不是伴生包时提示并结束, 不留任务栈残留. 验收: 模拟器 API 24 / 35 的系统文件应用里点 `.aj6pack` 文件能列出并打开; 点一个普通 zip 选 AutoJs6 时给出提示.
  - 证据 (E1 + E2, 2026-11-15, 宿主 e9fc4b923): 入口 `CompanionPackOpenActivity` (导出, 透明, `taskAffinity=""`, `noHistory`), 三组 `VIEW` 过滤器: MIME `application/octet-stream` / `application/zip` / `application/x-zip-compressed`; 任意类型与无类型时按后缀 `.aj6pack` (API 31+ `pathSuffix`, 以下用多组 `pathPattern` 覆盖文件名里的点). 只读 `pack.json` 判断, 伴生包连同读取授权交给概览页, 其他文件提示后结束 (是任务根时 `finishAndRemoveTask`). `p3b_device_check.py` resolve 8 / 8 PASS (两台模拟器; content 与 file URI, octet-stream / zip / 无类型 / 未知类型 / 多点文件名都列出 AutoJs6, 图片不列出), samples 每项按返回键后任务栈里没有入口与概览页. 维护者手动: API 35 系统 Files 应用 (DocumentsUI) 10:41:07 以 `content://com.android.providers.downloads.documents` + `application/octet-stream` 打开 valid-full.aj6pack 进入概览, 10:41:41 经 "Open with" 以 `application/zip` 打开普通 zip 给出提示; API 24 无 Files 应用, Downloads 应用只列下载管理器的记录, 改用 "设置 > 存储 > Explore" 同一文件界面 (`android.provider.action.BROWSE`): 10:49:09 点 valid-full.aj6pack 直接由 AutoJs6 打开进入概览; Android 7.0 的 DocumentsUI 把 zip 当压缩包自己处理, 点按与长按都无法选其他应用, 普通 zip 在 API 24 上由脚本 (同样的 content URI + `application/zip` 列出 AutoJs6 并给出提示) 覆盖, 手动改点 bad-not-a-zip.aj6pack (10:53:58, 带后缀的非伴生包), 提示 "不是伴生包", 关闭后回到文件界面, 无残留.
- [x] P4.2 首次启动扫描与向导链 (T12, D8): 扫描, 欢迎流程里的提示, `SetupWizards.Kind.COMPANION_PACK`, "不再为同一文件提示" 的状态键 (登记到设置层, 归 `other` 分类). 验收: 扫描逻辑单测 (位置, 不递归, 取最新 5 个, 去重键); 设备上清除数据后把样本包放到下载目录, 首次启动授予存储权限后出现提示; 关掉后重启不再提示.
  - 证据 (E1 + E2, 2026-11-15, 宿主 e9fc4b923, 时机见 T28; 提交说明里的 "T27" 即 T28, 与 P2 的 T27 撞号后改号): `CompanionPackScanner` (纯逻辑), `CompanionPackDiscovery` (位置, 已关掉的键, "发现伴生包" 对话框), `SetupWizards` (欢迎提示带上最新的伴生包, 选择页的 `Kind.COMPANION_PACK`, 权限向导或缺失权限提醒新授予所有文件访问后再扫描), 状态键 `MiscStateKeys.COMPANION_PACK_DISMISSED` (`key_$_companion_pack_dismissed`, State, `other`, 已登记 `tools/settings/classification.json` 与 `docs/settings/inventory.md`). 单测 `CompanionPackScannerTest` 4 个 (只看顶层与后缀, 跨目录取最新 5 个且每个文件一个结果, 已关掉的键在取最新之后过滤, 键含路径 + 大小 + 修改时间, 至多保留 50 个), `SettingsRegistryGuardTest` 与 `MiscStateKeysTest` 通过. 设备 (API 35 模拟器): `p3b_device_check.py --only first-launch-prepare --allow-clear` 清数据, 收回所有文件访问, 下载目录放样本; 维护者 "开始向导" -> 权限向导授予所有文件访问 (10:37:37) -> 出现 "发现伴生包" -> 关闭; `--only first-launch-verify` PASS (状态键含该样本, 重启后无伴生包提示).
- [x] P4.3 设置页入口 "应用伴生包" (T21): 经系统 "打开文档" 选文件后进入概览页. 验收: 设备上从设置页选样本包进入概览.
  - 证据 (E2, 2026-11-15, 宿主 e9fc4b923): "管理 AutoJs6 设置" 页的 "应用伴生包" 一行 (`SettingsTransferFragment`, 位于 P2 的 "导出伴生包" 之下) 打开概览页并拉起系统 "打开文档" (`OPEN_DOCUMENT`, `*/*`). 维护者手动 (API 35 模拟器): 10:43:02 由设置页进入 -> 系统选择器选 valid-full.aj6pack -> 进入概览.

#### P3c 应用向导主体 (批次 3, 依赖 P1 / P3a / P3b; 设备: 模拟器 API 35, 一台已 Root 或有 Shizuku 的真机, 一台无特权真机)

- [x] P3.2 选择页: 插件列表 (每项显示计划器给出的状态与原因, 可取消勾选), 设置分类 (读内嵌归档, 口令解锁, 复用现有勾选步骤), 权限条目, 文件与同名策略 (D13), "改用最新版" 开关 (D11, 打开时取索引并重新计划, 取不到索引时说明并保持包内版本). 验收: 开关切换后列表状态随之变化; 页面重建后选择保持.
  - 证据 (E1 + E2, 2026-11-15, 宿主 e1aaa8adc): `ui/companion/apply/CompanionApplyScreens.kt` 的选择页: 插件行 (状态与原因取计划, 可装的才有勾选框, 索引有更新时附 "有更新: 版本", 已退役包名附 "此包名已退役, 替代插件为 ..."), "改用最新版" 开关 (打开时取索引并重新计划, 取不到时说明原因, 开关保持关闭, 仍用包内版本), 设置 (开关, "选择分类..." 嵌套现有 `SettingsCategoryPickerStep`, 有加密部分时提示需要口令), 权限 (开关与折叠的条目), 文件 (开关, 同名时 "跳过" / "覆盖", 默认跳过, D13); 选择 `CompanionApplyChoices` 以文本存入实例状态 `companion_pack_choices`, 页面重建时由 `CompanionApplyFlowModel` 保留, 进程被结束后重新校验伴生包即回到原页面并恢复选择. 设备 (临时 AVD API 35, `tools/companion/p3c_device_check.py` 的 `select` / `restore` / `password`): 开关打开后 Pinyin4j 由包内 1.3.2 改为索引最新 1.4.0 (原因 LATEST), 关闭后计划复原; 取消勾选一个插件后其状态为 EXCLUDED, 安装数 3 -> 2; 同名策略改为覆盖; `run-as kill` 结束进程后页面与选择 (排除的插件, 同名策略) 恢复; 新设备上输入口令后 2 个加密部分 (credentials 分类, MCP Server 插件设置) 解锁, 选中 29 个分类与 2 个插件设置.
- [x] P3.3 确认页: 探测安装能力 (3-Setup Installer 是否可用, 哪种授权方式可用), 如实写出 "将静默安装" 或 "需要在系统页面确认 N 次", 无特权时给出 D10 的两条建议; 显示所需缓存空间, 不足时拦下. 验收: 三种设备状态 (无安装器 / 有安装器无特权 / 有特权) 下文字正确.
  - 证据 (E1 + E2, 2026-11-15, 宿主 e1aaa8adc): 确认页 (`CompanionApplyScreens`) 由 `CompanionApplyFacts` 探测安装能力 (3-Setup Installer 是否已装 / 可用 / 有特权, 各授权方式状态): 有特权时写 "将通过 Shizuku 静默安装 N 个插件", 有安装器无特权时写 "3-Setup Installer 尚未获得特权, 需要在系统页面确认 N 次", 没有安装器时写 "需要在系统页面确认 N 次"; 无特权时列出 D10 的两条建议 (已装安装器时为 "为 3-Setup Installer 授予 Shizuku 或 Root", 否则为 "先安装 3-Setup Installer 并授予 Shizuku 或 Root"; 以及 "或在电脑上经 adb 应用伴生包"), 可用的授权方式各有 "授权 ..." 入口; 包内有 3-Setup Installer 时说明它最先安装. 所需缓存 (`PluginInstallSteps.requiredCacheBytes`) 与 `cacheDir` 可用空间并列, 不足时说明且 "应用" 不可点. 设备 (`confirm --expect none|installer|privileged`, 三种状态在同一个临时 AVD 上依次构造, 未另用真机): 无安装器时 "确认 3 次" 与建议, 装 3-Setup Installer 1.2.0 后 "尚未获得特权, 确认 3 次" 与建议 (Shizuku 在运行但未授权), 经 "授权 Shizuku" 由维护者在 Shizuku 弹窗授权后 "将通过 Shizuku 静默安装 3 个插件", 0 次确认; 缓存 171,778,453 B / 可用 9.1 GB.
- [x] P3.6 运行: 权限步骤 (P3.4, 至少先拿到存储权限) -> 安装 (P3.5, 包内条目经读取器流出) -> 等新装插件被发现并启用 (超时后照常继续并记录) -> 把内嵌归档与用户勾选交给现有导入流程 (内部备份, 写入, 生效, 部署项). 验收: 模拟器上对全新安装的宿主应用含 3 个插件的样本包, 结束后插件已装已启用, 设置与源设备导出时一致 (用 `tools/settings/` 的现有检查脚本比对), 含密钥的插件设置在输入口令后导入.
  - 证据 (E1 + E2, 2026-11-15, 宿主 e1aaa8adc): 编排 `core/companion/CompanionApplyEngine` (纯 JVM, T8 顺序: 权限 -> 安装 -> 等就绪 -> 导入设置 -> 写文件; 一段失败不阻断后面, 取消后其余段记为已取消) 与 Android 实现 `CompanionApplyAndroidSteps` (权限向导以包内且本机提供的条目预选, 全部已授予时不弹; 安装经 `PluginInstallWizardInstaller.install`, 包内条目由读取器流出到缓存; 新装插件在已装插件快照中出现且其设置提供方可用即就绪, 30 s 超时只记录; 有部署项时先确认, 再 `SettingsImporter.importArchive`). 运行在 `CompanionApplyFlowModel` 的作用域, 页面重建后在新页面上继续, 运行中返回键提示用 "停止". 单测 `CompanionApplyEngineTest` 10 个. 设备 (临时 AVD, 宿主数据清空且未装插件, 样本包内嵌 MCP Server 1.3.0, 3-Macaw Speech 1.6.0, Pinyin4j 1.3.2; 有特权的 3-Setup Installer): 10 s 内 3 个插件静默安装, 均已就绪并启用; 设置 29 个分类导入, 与源设备导出时一致: 普通分类 18 / 18 个值 (按键摘要), 加密分类 credentials 一致, MCP Server (加密, 输入口令后导入) 与 3-Macaw Speech 的插件设置 20 / 20 与 10 / 10 个叶子一致 (文档的导出时间 `exportedAt` 除外); 对照方法同 `tools/settings/` 的检查: 源摘要取包内归档, 目标摘要取同分类同口令的新导出, 只比较摘要不输出值 (R4).
- [x] P3.7 文件写入 (R6, D13): 按策略写入工作目录, 覆盖前把旧文件移入回收站, 逐个记录结果. 验收: 单测覆盖路径规范化与越界拒绝; 设备上 "跳过" 与 "覆盖" 两种策略各跑一次, 回收站里能找到被覆盖的旧文件.
  - 证据 (E1 + E2, 2026-11-15, 宿主 e1aaa8adc): `core/companion/CompanionFileWriter` (路径规范化, 越界与绝对路径拒绝 R6, 内容相同记 UNCHANGED, 跳过 / 覆盖; 覆盖先写临时文件, 再把旧文件交给回收站, 再改名), 结果逐个记录 (含回收站条目 id); 单测 `CompanionFileWriterTest` 10 个 (新文件与目录, 同内容在两种策略下都不重写, 跳过保留旧文件, 覆盖先进回收站, 回收站拒绝时保留旧文件, 冲突项不写, 路径规范化与越界拒绝, 指向工作目录外的符号链接拒绝, 损坏的条目不留残留, 取消后其余记为取消). 设备 (`files-setup` 在工作目录预置 2 个不同内容的同名文件): "跳过" 时这 2 个保留原内容, 其余 2 个写入; "覆盖" 时这 2 个被覆盖且回收站里的旧文件摘要与预置内容一致, 其余 2 个内容相同记为未改变.
- [x] P3.8 结果页与续做 (T9, T10): 分区列出插件, 设置, 权限, 文件的结果与失败原因; 列出有更新的插件; 说明撤销的范围; 部分失败时提供 "再次应用". 验收: 中途取消后再次应用, 已完成的项显示为跳过, 其余完成.
  - 证据 (E1 + E2, 2026-11-15, 宿主 e1aaa8adc): 结果页分区列出插件 (结果, 失败原因, 是否就绪与启用), 权限 (缺的项, "打开权限向导" / 无障碍设置入口), 设置 (导入结果, 需要重启时的入口), 文件 (逐个结果); 列出有更新的插件; "撤销" 一节写明设置可用 "撤销上次导入", 已装插件与已写入文件不回退, 被覆盖的旧文件在回收站 (T10); 中途停止或部分失败时提供 "再次应用" (重新取设备现状并重新计划, T9). 设备: (1) 页面的 "停止" (`apply --cancel-after 1`): 3 个插件在一个安装批次内静默装完, 停止点落在设置导入之后, 文件写入之前; "再次应用" 时 3 个插件显示为跳过 (已装同版本), 设置因已导入默认不选, 4 个文件写入. (2) 安装器进度对话框的 "取消其余" (`apply --stop-installer-after 1`, 按文字在宿主进程的窗口中找到该按钮, 不触碰宿主之外的界面): 第 1 个插件装好后取消, 结果为 1 个已安装, 2 个已取消, 设置与文件已取消, 提供 "再次应用"; "再次应用" 时已装的显示为跳过, 其余 2 个安装并就绪启用, 设置导入后与源设备一致 (18 / 18 个值, credentials, 两个插件设置), 4 个文件写入. 复测中发现并修正: 取消恰在某个安装收尾时, 安装器把已装上的包记为已取消, 应用侧按设备现状 (官方签名且不低于目标版本) 改记为已安装 (`InstallReport.reconciled`, 单测 1 个, 附录 C Q21); 停止后没有等待就绪的插件不再显示 "30 秒内未被插件中心发现".

#### P5 一期验收, 文档与发版准备 (批次 4, 依赖 P2 / P3c; 设备: D16 全部)

- [x] P5.1 设备检查脚本 `tools/companion/device_pack_check.py`: 从设备拉取导出的伴生包并用 `pack_inspect.py` 校验; 驱动仪器测试完成 "不需要系统确认" 的应用路径 (插件已由 adb 预装时的计划, 设置导入, 文件写入). 验收: 模拟器 API 24 与 API 35 上全部 PASS, 输出只有每项的通过 / 失败与关键数值.
  - 证据 (E2, 2026-11-16, 宿主 `c4f44fc7b`, 证据 `docs/companion/evidence/P5-devices-2026-11-16.md`): 仪器测试 `app/src/androidTest/java/org/autojs/autojs/ui/companion/apply/CompanionPackDeviceTest.kt` (`exportSample` 在设备上导出样本包, `applyWithoutSystemConfirmations` 在插件已由 adb 装好时走完整条应用流程; 只在脚本传参时运行) 与 `tools/companion/device_pack_check.py` (`plugins` / `host` / `seed` / `export` / `fresh` / `conflicts` / `apply` / `again` / `all` / `cross` / `retired` / `cleanup`). 临时 AVD API 35 与 API 24 上 `all` 各 39 PASS / 0 FAIL: 3 个内嵌 + 1 个仅清单, 29 个分类 + 1 个插件设置, 4 个文件的包通过 `pack_inspect.py`; 计划为 0 个安装, 0 次系统确认, 4 个插件跳过; 清除数据后应用, 普通设置 17 / 17, 加密分类 1 / 1, MCP Server 设置 20 / 20 个叶子与包内相同; 文件 3 个写入, 1 个冲突保留旧内容, 再次应用选覆盖后回收站条目的摘要等于旧内容. 插件取自官方发布 (sha256 与索引的发布清单一致).
- [x] P5.2 真机矩阵验收 (附录 D 的 一期-1 至 一期-10), 证据写入 `docs/companion/evidence/P5-devices-<日期>.md`: 每台设备的点按次数, 耗时, 各家文件管理器的 "打开方式" 表现, 3-Adapt A11y 经系统安装器装上后的受限设置表现.
  - 证据 (E3, 2026-11-16, 同上证据文件): 一期-1 至 一期-10 全部完成, 设备为 D16 的四台真机与两台临时 AVD (一期-3 在 API 24 新做, API 35 沿用 P4.2; 一期-10 在 API 35 导出, API 24 应用, 因为同一设备 `pm clear` 后设置归档仍可经本机密钥槽解开, 要验证 "需要口令" 必须换设备). 一期-2 是 "打开方式" 第一次上真机 (P3b 只用了模拟器): 五种文件管理器都能交给 AutoJs6 (T31). 点按次数与耗时回填附录 A. 3-Adapt A11y 的受限设置取决于安装时记录的来源: HyperOS 系统安装器与经 Shizuku 的 3-Setup Installer (`packageSource=3`, 平板与 Redmi) 都受限, ColorOS 系统安装器 (`packageSource=0`) 不受限 (Q23). 验收中发现并修正: 开关未跟随主题色 (T29), "改用最新版" 获取索引时像卡住 (T30), 宿主 `d9b338979`. 发现但不在本主题修: XQ-AT72 装有第二个安装器 (小黑屋) 时每次安装前多一次安装器选择 (Q22); MIUI 14 的 "允许安装未知应用" 在 10 秒警告后仍打不开, 该机无特权通道走不通, 确认页的两条建议 (D10) 可用; HyperOS 系统选择器点 "仅此一次" 时崩溃 (ROM 缺陷, 文档写了绕开办法). Q21 B 已实施 (宿主 `17b83038c`, 附录 C).
- [x] P5.3 文档与 changelog: 文档站新增 "伴生包" 页面 (制作, 应用, 三条通道的点按次数对照, 安全说明) 并重新生成离线文档; 宿主 changelog 当前版本的 feature 条目 10 种语言; 本文勾选与第一期收口结论.
  - 证据 (2026-11-16): 文档站 `D:/idea-projects/AutoJs6-Documentation` 新增 `api/companionPack.md` ("伴生包": 内容, 制作, 三种打开方式与应用流程, 三条通道的点按次数对照 (附录 A 实测), 口令与加密部分, 安全说明, 无障碍插件与受限设置, 常见问题), 侧栏与目录登记, 文档站 changelog 10 种语言; 提交 `48a734d` (源文件), `917e995` (`generator/auto-generate-for-autojs6.bat` 重新生成), `b932a1b` (版本号); 离线文档 `AutoJs6-Plugin-Offline-Docs` `0baa456`. 宿主 changelog 6.8.1 (Q15 A) 的 feature "伴生包" 与 fix "插件安装向导在某个插件即将装完时点 "停止安装"..." (Q21 B, 该问题在已发布的 6.8.0 中存在) 10 种语言, 宿主 `a3dad4b6d`; `check_translations.py` 为 CHANGELOG_TRANSLATIONS_OK, `generate_markdown.py --check` 为 MARKDOWN_OK, ASCII 标点检查 0 处. 本文勾选, 附录 A / C / F 与下面的收口结论.

#### 第一期收口结论 (2026-11-16)

- 范围: 第一期 P1 - P5 共 24 条全部完成 (P1 5 条, P2 5 条, P3a / P3b / P3c 8 条, P4 3 条, P5 3 条). 宿主功能进 6.8.1 (Q15 A), changelog 已写. 宿主, 文档站, 离线文档的提交都只在本地, 未推送.
- 决策核实 (P5.2 证据):
  - D16: 四台真机与 API 24 / 35 模拟器都跑过一期清单.
  - D10: 确认页写出的系统确认次数与实测一致 (3 个插件 3 次); 无特权通道走不通时 (Redmi), 确认页建议的 3-Setup Installer 可用, 启用后 "再次应用" 静默装完.
  - D11: 默认装包内版本, 已装相同或更高版本的跳过; "改用最新版" 在 XQ-AT72 与平板把包内旧版换成索引最新版; 结果页列出有更新的插件.
  - D13: 同名文件默认跳过; 覆盖时旧文件先进回收站 (平板新增 46 B 条目, 模拟器上摘要等于旧内容).
  - D14: 导出的权限档案预选源设备已授予的项 (XQ-AT72 6 项); 应用时权限向导按包内条目预选, 结果页 6 项已授予 0 项缺失.
  - Q18 A: 已退役包名照常计划, 只附替代包名提示; 快照与索引一致 (下一条).
  - Q21 B: 已实施, 见附录 C.
  - R4: 证据文件, 脚本输出与结果页不含设置值, 口令与令牌; 测试口令只在宿主私有目录与本机工作目录, 宿主读到即删.
- 已退役包名快照与官方索引的同步方式: `core/companion/CompanionRetiredPackages.kt` 的 `REPLACEMENTS` 是静态快照 (10 项). 2026-11-16 用 `python tools/companion/device_pack_check.py retired --index D:/idea-projects/AutoJs6-Official-Plugins-Index` 核对 (不需要设备), 与官方索引 `retired-packages.json` 完全一致 (该文件最后改于索引 `3b89f88`, 2026-10-05; 索引 HEAD `1402aad`), 无需修正. 以后官方索引的 `retired-packages.json` 有改动 (登记新的退役包名或改替代包名) 时运行同一命令, 不一致时按索引改快照并随宿主发版; 宿主每次发版前也运行一次.
- 设备侧的经验 (供 P8.1): 同一设备 `pm clear` 后设置归档仍可经本机密钥槽解开, 口令相关的验收要跨设备; `pm grant` 对 Shizuku 授权无效, 特权通道的授权只能在设备上点; 覆盖安装真机宿主前先备份 (比对 md5), 结束后装回; 设备要同时登记全工作区的 `locks.md` 与 companion 的 `device-claims.md` (本期只登记了后者, XQ-AT72 的宿主被其他主题的会话覆盖两次, 受影响的两项已重做).
- 待决与已知限制: Q22 (第二个安装器的选择), Q23 (受限设置), Q24 (底部按钮配色) 等维护者拍板, 都不阻塞发版; MIUI 14 的未知来源开关与 HyperOS 的系统选择器是 ROM 行为, 文档已写替代入口.

### 第二期: adb 无人值守入口与 PC 命令行

#### P6 宿主无人值守入口 (批次 5; P7a 已按 Q17 A 提前到批次 2; 设备: 模拟器 API 24 / 30 / 35, OnePlus OPD2413, Redmi 22120RN86C)

- [x] P6.1 平台行为验证与入口定稿 (T13 的推翻点): 用最小的 provider 骨架实测 (a) `adb shell content call` 时 `Binder.getCallingUid()` 的值, 以及设备上普通应用调用时被拒绝; (b) 全新安装且未启动过的宿主能否被 `content call` 拉起; (c) `adb push` 到 `Android/data/<包名>/files/companion/inbox/` 是否可写, 宿主是否可读. 验收: 证据文档列出每台设备每项的结果; 三项都成立则 T13 定稿, 否则登记待决并给出后备方案.
  - 证据 (E2 / E3, 2026-11-16, 宿主 1ee391959, 证据 `docs/companion/evidence/P6-2026-11-16.md`): 模拟器 API 24 / 30 / 35 与 OnePlus OPD2413 (ColorOS 15), Redmi 22120RN86C (MIUI, API 33) 五台全部: (a) shell 调用的 uid 为 2000, root 为 0 (API 24 adb root, API 35 su; 真机与 API 30 playstore 镜像没有 root), 宿主自己运行的脚本经 `ContentResolver.call` 调用得到 `SecurityException`; (b) 全新安装从未启动 (模拟器) 或 `am force-stop` 之后 (真机, 维护者同意覆盖安装, 测后装回原 APK 且 md5 一致) 的宿主被一次 `content call` 拉起, 1.6 - 9.7 s; (c) `adb push` 到 `Android/data/<包名>/files/companion/inbox/` 在 API 30 被拒绝 (shell 不在 `ext_data_rw` 组), API 31 起要先 `info`, 所以 T13 按后备方案定稿: `content` 工具有 `write` 时经 provider 写入宿主私有 inbox, 否则 `info` 后 `adb push` (Q26, A 已先行); 两条路线在可用的设备上都由 `apply` 读取并删除. 全新安装的首次启动在负载高的模拟器上会超过 provider 发布时限 (约 10 s), 契约要求客户端重试 `info`.
- [x] P6.2 `CompanionPackProvider` 与契约文档 `docs/dev/companion-unattended-contract-v1.md` (附录 G): `info` / `apply` / `status` / `cancel`, 调用方门控 (R2), 参数校验, 任务表 (同一时间只允许一个任务). 验收: 门控与参数校验的单测; 设备测试里普通应用的调用被拒绝, shell 调用 `info` 返回契约版本.
  - 证据 (E1 / E2, 2026-11-16, 宿主 1ee391959, 证据 `docs/companion/evidence/P6-2026-11-16.md`): `external/companion/CompanionPackProvider.kt` (只在 app 风味, T32) 与 `core/companion/unattended/`; 契约 `docs/dev/companion-unattended-contract-v1.md` (附录 G 定稿, T26 定稿: 单键 `json` 的一行 ASCII JSON). 单测 `CompanionUnattendedContractTest` 10 个 (门控只放行 2000 / 0, 文件名, 私有 inbox 只写与写入中的隐藏名, apply 的默认值与四个 extra, 参数错误逐项, `wait` 上限, ASCII JSON, 结果码), `CompanionUnattendedTasksTest` 4 个, `CompanionUnattendedReportTest` 3 个; companion 单测 15 类 124 例 0 失败 (含 StaticReferenceGuardTest). 设备: 五台上普通应用的调用被拒, shell 调用 `info` 返回契约版本 1; `negative` 在 API 24 / 30 / 35 上全部通过 (BAD_ARGUMENT, NOT_FOUND, PASSWORD_FILE_MISSING, PASSWORD_EMPTY, 同步与任务中的 INVALID_PACK, UNKNOWN_METHOD, NO_TASK, BUSY 带同一任务 id, cancel, INTERRUPTED).
- [x] P6.3 无人值守执行器 (T14, D12): 等插件被发现并启用 -> 无界面导入内嵌归档 (内部备份照做) -> 写入文件 -> 标记首次欢迎已完成 -> 生成逐项结果 (JSON, 不含任何设置值). 进程被系统结束后任务状态可查 (落盘). 验收: 模拟器上全流程由 adb 完成, 结束后在设备上能 "撤销上次导入".
  - 证据 (E2, 2026-11-16, 宿主 1ee391959, 证据 `docs/companion/evidence/P6-2026-11-16.md`): 执行器 verify -> plan (离线, 不装插件, T33) -> prepare (口令) -> 应用引擎 (权限只读, 等归档插件可用至多 30 s, 默认勾选 + 能打开的加密部分 (T34), 部署项只建目录 / 下字体 (T14), 内部备份) -> 标记首次欢迎 -> 结果 JSON (不含设置值); 任务记录落盘, 进程结束后 `status` 返回 INTERRUPTED. 模拟器 API 24 / 30 / 35 上由 adb 完成全流程: 3 个插件 SKIPPED 且插件中心开关与源设备一致 (Pinyin4j 关闭, Q11), 28 个分类与 2 个插件的设置导入, 摘要与导出时相同 (17 / 17 个值, 加密分类 1 / 1, MCP Server 20 / 20, 3-Macaw 10 / 10; API 35 另有默认值 `auto` 的语言键, 见证据), 首次欢迎已完成, 之后设备上的 "撤销上次导入" 执行成功且再无可撤销的操作.
- [x] P6.4 口令文件 (T15, D9, R4): 读取后立即删除; 口令错误, 文件缺失的结果码; 日志与结果里没有口令. 验收: 单测与设备测试; 对 logcat 与结果文档做一次关键字检查.
  - 证据 (E1 / E2, 2026-11-16, 宿主 1ee391959, 证据 `docs/companion/evidence/P6-2026-11-16.md`): 口令文件在 `apply` 读到时立即删除 (被拒绝时也删, 应答 `passwordFileDeleted`), 字节与字符用后清零; 文件缺失 `PASSWORD_FILE_MISSING`, 空 `PASSWORD_EMPTY`, 打不开 `PASSWORD_WRONG` (任务在修改前结束, "撤销上次导入" 的记录不变; API 35 13 s, API 24 36 s); 不给口令时加密部分列为 locked (D9). 关键字检查 `secrets`: API 24 与 API 35 的 logcat 全部缓冲区 (API 35 约 16.9 MB), PC 端保存的应答与宿主任务记录都不含口令, 私有 inbox 无残留.
- [x] P6.5 设备检查脚本 `tools/companion/device_unattended_check.py`: 只用 adb 完成 安装宿主与插件 -> 推瘦身包 -> `apply` -> 轮询 -> 核对结果. 验收: 模拟器 API 24 / 35 全部 PASS, 全程设备上零点按.
  - 证据 (E2, 2026-11-16, 宿主 1ee391959, 证据 `docs/companion/evidence/P6-2026-11-16.md`): `tools/companion/device_unattended_check.py` (`source` / `platform` / `deploy` / `verify` / `undo` / `negative` / `secrets` / `cleanup`) 与 `device/unattended_flow.js`; 只用 adb: 安装宿主与包内插件 -> 预授权限 -> 写入瘦身包 (11116 字节, 完整包 49714348 字节) 与口令文件 -> `apply` -> 长轮询 `status` -> 核对. API 24 (push 路线) 与 API 35 (content write 路线) 全部 PASS, API 30 同样通过; 全程设备上零点按. 期间发现并修正: `adb exec-in` 数据发完即断开会让设备上的 content 工具被结束 (改为远端 `head -c` + 连接保持到 `info.inboxFiles` 列出完整文件, 宿主写 `.part` 后改名), 本机导出的包由设备密钥打开时也导入加密部分.

#### P7a 命令行核心 (批次 2, 与 P2 / P3a / P3b 并行 (Q17 A); 新仓库 `D:/idea-projects/AutoJs6-Companion-CLI`, 本地 `git init`, 不推送; 不需要设备)

- [x] P7.1 仓库骨架 (T19): TypeScript, Node >= 22, 包名 `autojs6-companion`, bin 同名, 构建, lint, 单测, CI 配置, LICENSE, AGENTS.md, README 的多语言生成方式沿用 AutoJs6-MCP-Bridge. 验收: `npm test` 与构建通过.
  - 证据 (E1, 2026-11-15, 命令行仓库 53ae6ef): 包 `autojs6-companion` 1.0.0 (Q16 A), bin 同名, `engines` node >= 22, 没有运行时依赖; Node 24.15.0 上 `npm run build` (tsc), `npm run lint` (tsc --noEmit + ESLint / typescript-eslint) 与 `npm test` (7 个测试文件 99 个用例) 全部通过. CI `.github/workflows/ci.yml`: 文档检查 + Ubuntu / Windows 上 Node 22 / 24 / 26 的 lint, test, pack:check. LICENSE MPL-2.0. README 与 changelog 由 `.python/generate_markdown.py` 从 `.readme/` / `.changelog/` 的 10 种语言 JSON 生成 (与 AutoJs6-MCP-Bridge 同一套, `--check` 通过, 校验器单测 15 个通过). AGENTS.md (与 `CLAUDE.md`) 按 Bridge 惯例只在本地, 由 `.gitignore` 排除. `npm run pack:check` 69 个文件, 104.8 kB.
- [x] P7.2 包读取与校验库: 读 `pack.json` 与条目, 与宿主相同的结构校验 (用 P1.5 的样本包副本做测试), sha256 校验, APK 签名块 v2 / v3 的证书提取与官方证书比对 (T6). 验收: 样本包的通过 / 失败与宿主 `pack_inspect.py` 一致; 对官方发布的 APK 提取出的证书摘要等于官方值, 对重签名 APK 不等.
  - 证据 (E1, 2026-11-15, 命令行仓库 53ae6ef): `src/pack/` 移植 `pack_inspect.py` 与 `tools/settings/archive_inspect.py` (Q17 A: 读包与校验集中在这一个模块), zip 读取按 T24 只认文件末尾的结尾记录, 条目从 0 字节起连续, 名字按原始字节严格 UTF-8 解码. 样本副本取自宿主 8d0c9a19e 的 `tools/companion/samples/` (`npm run samples:sync` 复制并记录 `pack_inspect.py --json` 结果, `samples:check` 25 个文件一致): `samples.test.mjs` 26 个用例, 24 个样本的结论与 `pack_inspect.py` 逐个一致 (3 个通过, 其中 1 个 `NEWER_FORMAT` 警告; 21 个失败, 问题代码序列相同, 含 `bad-truncated` 的 `TRUNCATED`), zip 层以外的问题文字逐字相同; `format.test.mjs` 12 个 (清单编码与规范示例逐字节一致, T24 的截断 / 追加数据 / 注释 / 非 UTF-8 / 反斜杠, 数据描述符, CRC 与 deflate 损坏); `signing.test.mjs` 5 个 (v2, v3 优先, 无 v2 / v3 块与畸形块为 `unverifiable`); `extract.test.mjs` 4 个 (导出条目的大小与 sha256 校验, 写出的瘦身包 (T16) 复查通过; 同一个瘦身包另用 `pack_inspect.py` 复查为 PASS). 联网检查 `npm run test:online` (`scripts/online-check.mjs`): 官方索引的 Pinyin4j 1.4.0 证书摘要等于官方值 `31a681fc...c213` (v2), 用临时 keystore 经 apksigner 37.0.0 重签名后为 `3f7298ba...` (v3), 判定 `unofficial`.
- [x] P7.3 adb 层: 定位 adb, 列设备, 读设备事实 (ABI, API 级别, 已装包与版本), 安装并解析失败原因 (含 MIUI / HyperOS 的 USB 安装限制提示), 推送, `content call` 的调用与结果解析. 验收: 用录制的 adb 输出做单测; 找不到 adb, 无设备, 未授权设备各有明确的错误与退出码.
  - 证据 (E1, 2026-11-15, 命令行仓库 53ae6ef): `adb.test.mjs` 12 个用例, 输入是 `test/fixtures/adb/` 的 31 个文件 (2026-11-15 在五台真机与一个模拟器上只读录制: `adb devices -l`, `getprop`, `pm list packages --show-versioncode`, `dumpsys package`, `pm path`, `content call`; 状态与安装失败等无法按需产生的输出按 adb 与 Android 的原文构造, 来源表在其 README). 找不到 adb / 无设备 / 未授权 / 未就绪 / 多设备未指定分别为退出码 10 / 11 / 12 / 13 / 14 (T25), 错误文字附处理提示; ROM 识别 HyperOS / MIUI / ColorOS 等, 安装失败 `INSTALL_FAILED_USER_RESTRICTED` 在 MIUI / HyperOS 上提示开启 "USB 安装"; 已装 APK 的签名经 `exec-out` 分段读取签名块 (OnePlus OPD2413 上只读实测约 1.9 s, 官方插件得到官方摘要, `com.android.shell` 不是). 真机 `content call` 出错时退出码仍为 0, 只能解析输出 (见 T26).
- [x] P7.4 `inspect` 命令: 摘要表, 校验结果, `--json`, 退出码; 从不打印设置值 (R4). 验收: 对样本包的输出快照测试.
  - 证据 (E1, 2026-11-15, 命令行仓库 53ae6ef): `inspect.test.mjs` 27 个用例: 24 个样本的文本与 `--json` 快照 (`test/fixtures/inspect/` 48 个文件), 退出码 0 / 1 / 2 / 3; R4 用例把含秘密字符串的设置值写进分类与插件设置后检查文本与 JSON 输出都不含这些值. `--index` (与官方索引比对最新版本, 不在索引中的插件, 已退役包名的替代包名, Q18 A) 由 `extract.test.mjs` 覆盖, 索引不可达时结构结论不变, 退出码 20. 命令行输出用英语 (附录 C Q19, 已先行).
- [x] P7.6 官方索引客户端: 按包名 + versionCode + ABI 取发布清单与附件 (地址规则与宿主一致, 含镜像), 本地缓存, sha256 校验, 断点续传; "最新版" 查询. 验收: 用本地假服务器单测; 对真实索引取一个小插件成功.
  - 证据 (E1, 2026-11-15, 命令行仓库 53ae6ef): `index-client.test.mjs` 13 个用例 (本地假服务器): 三个镜像 (raw.githubusercontent.com, cdn / fastly.jsdelivr.net) 的地址与宿主一致, 整个主机失败时降到最后, 发布清单永久缓存, 聚合索引与退役名单缓存 1 小时并在断网时用旧副本; 下载按 sha256 存放, `Range` + `If-Range` 续传且比对 ETag (GitHub 不理会 `If-Range`), 416 与续传后摘要不符各重下一次, 503 重试, 摘要或大小不符的文件不保留, 取消后保留分段供下次续传. 联网检查 `npm run test:online`: 真实索引解析 Pinyin4j 最新版 1.4.0 (40, universal, 786779 字节), 中途取消后第二次调用续传成功 (`resumed=true`), 大小与 sha256 等于索引值, 未经任何镜像降级.

#### P7b 部署命令与发布准备 (批次 6, 依赖 P6 / P7a; 设备: 模拟器 API 24 / 35)

- [x] P7.5 `deploy` 命令 (T16, T17, T18, D9, D11, D13): 每台设备的流水线: 装宿主 (包内或 `--host-apk`, 已有相同或更高版本时跳过) -> 装插件 (包内; 仅清单, ABI 不符, `--latest` 时经 P7.6 下载) -> 预授权限 (可用 `--no-permissions` 关闭) -> 推瘦身包与口令文件 -> `apply` -> 轮询 -> 汇总表. `--serial` (可多个) / `--all`, `--files skip|overwrite`, 口令经隐藏输入或环境变量, `--dry-run` 只输出计划. 任一设备失败则退出码非零. 验收: 对两个模拟器同时部署成功, 汇总表逐台逐项列出结果; 设备上零点按.
  - 完成 (2026-11-16, 命令行 fd49a7b / baaeea2 / 22f1bdb): `src/deploy/` (契约客户端, 宿主与插件计划, 附录 G 的 adb 授权 (T37), 两条 inbox 路线 (Q26 A, T38), 流水线, 汇总表与 JSON), `src/apk/manifest.ts`, `src/cli/deploy.ts` / `password.ts`; 退出码 30 / 31 (T36). 单测 `test/deploy.test.mjs` 11 个 (假 adb 与设备; 两台并行, 再次部署全部跳过, 30 / 31, dry run, 拒绝路径, 口令不出现在输出), 全部 110 个通过. 两台模拟器 (API 24 x86 / API 35 x86_64) 同时部署: 宿主, 3 个插件 (API 24 上 Macaw 因 ABI 不符改从官方索引下载 x86 包), 存储权限, 28 个设置分类与 2 个插件设置 (口令), 4 个文件, 共 58 s; 汇总表逐台逐项; 部署后前台为桌面, 设备上零点按. 证据 `AutoJs6-Companion-CLI/docs/evidence/e2e-2026-11-16-api24-35.md`.
- [x] P7.7 端到端测试脚本 (起模拟器, 部署, 核对, 清理) 与 CI 的单测流水线. 验收: 本机跑通 API 24 与 API 35; 证据写入命令行仓库的 `docs/evidence/`.
  - 完成 (2026-11-16, 命令行 fd49a7b / baaeea2 / 22f1bdb): `scripts/e2e.mjs` (`npm run test:e2e`): 每个 API 建临时 AVD 并启动, 同时部署, 用 adb 核对宿主与插件版本, 任务结果, 设置分类与 leftOut, 文件, 存储权限, inbox 清空, 前台无对话框, 再部署一次全部跳过或不变, logcat 与输出中搜口令, 结束时删 AVD. API 24 与 API 35 本机跑通 (第 4 轮, 首轮发现 T38 的 `exec-in` 问题, 第 2 轮发现安装超时, 均已修). CI (`.github/workflows/ci.yml`) 保留单测矩阵并加端到端脚本自检 `--self-check`; 仓库尚无远程, CI 未在 GitHub 上运行过.
- [x] P7.8 README (仓库已有语言集合, 一次写全) 与文档站 "伴生包" 页的 "从电脑部署" 一节; 版本号与发布检查单 (npm 发布由维护者执行). 验收: 文档生成检查通过.
  - 完成 (2026-11-16): 命令行 fd49a7b / baaeea2 / 22f1bdb: README 与 changelog v1.0.0 的 10 种语言 (deploy 一节, 18 个选项, 退出码 30 / 31, 安全, 库入口, 端到端), `docs:check` 与 `docs:test` 通过; 版本 1.0.0 (Q16 A), 发布检查单 `docs/release-checklist.md` (发布日期改实际日期, GitHub 建仓与推送, npm 发布由维护者执行). 文档站 f9dd7a8 / 1bff793 / b435ae6: "伴生包" 页新增 "从电脑部署" 一节, 并写入 companion-host-fixes 的 "文档站待改" 两项 (Q22 A 安装器, Q23 B 受限设置的三步与结果页入口); 文档 changelog 10 种语言; normalize, generate_markdown 与 `auto-generate.py --check` 通过. 离线文档 8274835.

#### P8 二期验收 (批次 7, 依赖 P7b; 设备: D16 全部)

- [x] P8.1 真机矩阵无人值守验收 (附录 D 的 二期-1 至 二期-8), 证据 `docs/companion/evidence/P8-devices-<日期>.md`: 每台设备的点按次数 (目标为零; MIUI / HyperOS / ColorOS 的额外确认如实记录), 耗时, 失败项.
  - 证据 (E2 / E3, 2026-11-16, companion-p8-accept; 宿主 `71c756af0` 的 debug 构建 (克隆内 VERSION_BUILD 6642, 本卡未改宿主代码), 命令行 `22f1bdb` -> `7be6cde`; 证据 `docs/companion/evidence/P8-devices-2026-11-16.md`, 脚本 `tools/companion/device_deploy_matrix.py`): 七台设备 (全新模拟器 API 24 / 35, Sony Z5 E6683 API 25, XQ-AT72 API 31, Redmi 22120RN86C MIUI 14 API 33, 小米平板 HyperOS 2 API 35, OnePlus OPD2413 ColorOS 15 API 35) 上 二期-1 至 二期-8 全部通过. 点按: 模拟器, Z5, XQ-AT72, Redmi, 平板 0 次 (MIUI / HyperOS 已开 "USB 安装", 未出现确认); OnePlus 3 次 (ColorOS 为每个设备上原本没有的插件显示一组系统安装界面, 维护者各点 1 次 "安装"; 宿主升级不显示). 耗时: 两台全新模拟器同时 39 s, 再次 15 s; 四台真机同时 37 s (每台 16.5 - 36.3 s, 宿主升级 1.8 - 2.5 s), 再次 (`--no-settings`) 10.0 - 20.4 s 全部跳过或不变; Z5 卸载原宿主后一条命令 82 s (宿主安装 43.2 s). 失败项: 无; 构造的失败 (未装宿主且不带安装包, 旧宿主 6.0.4, `--offline` 缺仅清单插件) 分别以 30 / 30 / 31 结束, 失败的设备未被改动, 同批其他设备照常完成. 不降级: 包内 3-Macaw Speech 1.1.0 在装有 191 / 177 的三台上跳过. 口令: 隐藏输入不回显, logcat (最大约 12.8 M 字符), 输出与 JSON 中都没有口令. 普通应用 (AutoJs6 运行的脚本, 四个 uid) 调用入口得到 SecurityException; 四台真机部署后由维护者 "撤销上次导入" 成功. 发现: T43 (已改), Q38 (A 已先行). 真机全部还原 (宿主 md5, 插件, 权限, 无障碍设置, 测试目录与测前相同; Z5 的原宿主与私有数据恢复). 命令行端到端改动后重跑 63 项通过 (命令行 `docs/evidence/e2e-2026-11-16-api24-35-p8.md`).
- [x] P8.2 权限预授对照表定稿 (T17): 每个条目在各 API 级别与 ROM 上的命令与实测结果, 写进契约文档与文档站; 命令行里不可靠的条目改为提示.
  - 证据 (E2 / E3, 2026-11-16, companion-p8-accept): 13 项权限与无障碍服务在 API 24 / 25 / 31 / 33 / 35 (含 MIUI 14, HyperOS 2, ColorOS 15) 七台上逐项实测: 有 adb 途径的条目授予后, 设备读数 (`appops`, `dumpsys package`, `deviceidle`, `settings`) 与宿主自己的读取都为已授予; `post_notifications` 在 API 33 以下不需要, `notification_access` 在 API 27 以下没有 adb 途径, 两项后台弹出界面, Shizuku 与本地网络只能在设备上开启; 无障碍服务在 HyperOS 与 ColorOS 上几分钟后仍开启. 没有不可靠的条目, 命令行 `src/deploy/grants.ts` 只更新注释 (`7be6cde`). 对照表写进契约第 9.1 节, 附录 G 与文档站 "从电脑部署" 的 "预先授予的权限" 一节 (文档站 `b4d94f4`, 离线文档 `80c9fb7`).
- [x] P8.3 宿主 changelog (无人值守入口) 10 种语言, 文档站与离线文档同步, 本文第二期收口结论.
  - 完成 (2026-11-16, companion-p8-accept): 宿主 changelog 6.8.1 feature "伴生包的无人值守入口" 10 种语言, 紧跟伴生包条目 (`cfee6dc96`; generate_markdown 22 个文件, `check_translations.py --record-sync` 后 OK, `generate_markdown.py --check` OK). 文档站 `b4d94f4` / `7ebda20` / `1310bd4` (预先授予的权限, 实测, 点按次数表与开头改为 "通常不需要点按", T43 与 `--categories` 的说明, Q34 一句, 文档 changelog 10 种语言) 与 `d30012f` / `60384af` / `d41c9e3` (Q34 一句补全); normalize, generate_markdown 与 `auto-generate.py --check` 通过, 两次 `--verify-offline` 通过 (离线文档 `80c9fb7` / `c75cb9d`). 命令行 README 与 changelog v1.0.0 的 10 种语言 (ColorOS 的确认, T43) 在 `7be6cde`. 收口结论见下.

#### 第二期收口结论 (2026-11-16, companion-p8-accept)

- 范围: P6.1 - P6.5, P7.1 - P7.8, P8.1 - P8.3 共 16 条全部完成. 宿主的无人值守入口 (契约 v1) 与命令行 `autojs6-companion` 1.0.0 (`inspect`, `deploy`) 可以随 AutoJs6 6.8.1 一同发布.
- 决策核对: D9 (口令只经隐藏输入或环境变量, 不进参数, 输出, 日志与证据; 二期-4 与 P6.4 的关键字检查通过); D16 (附录 D 的四台真机与模拟器 API 24 / 35 全部覆盖, 另加 Sony Z5 (API 25) 做全新设备; API 30 在 P6 覆盖); T17 / T37 (adb 预授对照表 P8.2 实测定稿, 没有条目改为提示); T36 (退出码 30 / 31 与设备状态实测相符); T38 (push 路线在 API 24 / 25, write 路线在 API 31 起); T39 (索引按需, ABI 不符与仅清单的下载, `--offline`, 安装超时实测未触发); Q26 A (两条 inbox 路线); Q27 A (默认勾选, `--categories`; 插件设置不受其限制, 见 Q38); Q16 A (命令行首发 1.0.0, 发布点为命令行 `7be6cde`, 版本号不变, Q37 A); Q15 A (宿主 changelog 写在 6.8.1); Q19 A (命令行输出英语, README 与 changelog 10 种语言); R4 (证据, 日志与输出里没有口令与设置值, 设备脚本只输出 PASS / FAIL 与数值). 与设计不同之处: ColorOS 的 adb 安装每个新插件需确认一次 (附录 A), 文档与 README 已改为 "通常不需要点按".
- 待决: Q34, Q37 已决 (A); Q38 A 已先行, 待维护者确认 (后记: 2026-11-16 19:00 维护者改选 B, 由 companion-p9-build 实施, 见附录 C).
- 未推送: 宿主本主题的全部提交只在本地 (本卡 `cfee6dc96` 与本条目所在的提交); 命令行仓库没有远程, 5 个提交 (`53ae6ef` ... `7be6cde`) 待维护者建仓推送; 文档站 (`f9dd7a8` ... `d41c9e3`) 与离线文档 (`8274835`, `80c9fb7`, `c75cb9d`) 只在本地. npm 发布, GitHub 建仓与推送按命令行 `docs/release-checklist.md` 由维护者执行 (前提: AutoJs6 6.8.1 公开).
- 留给 P9 / P10: P9.1 `build` 与 P9.2 库接口在 1.0.0 之后做, 进命令行 1.1.0 (Q37 A); Q38 若改选 B, 契约加 `plugins` extra (v1 之内只增) 与命令行选项, 可并入 P9.2; P10.1 全链路回归的 "命令行部署到两台设备" 可直接用 `tools/companion/device_deploy_matrix.py` (用法见 P8 证据); 小问题: `--offline` 在没有插件需要索引时也打印说明 (未改). 交接明细在 `notes/companion/p8-progress.md` 的 "留给 P9 / P10 的接口".

### 第三期: 在 PC 上制作与 IDE 集成

#### P9 制作命令与 VSCode 集成 (批次 8 - 9; 设备: 模拟器 API 35)

- [x] P9.1 `build` 命令 (D15): 按插件清单 (文件或参数) 与目标 ABI 从官方索引取 APK 并打包, 可合入设备导出的设置归档 (`--settings`), 权限配置 (`--permissions`), 文件目录 (`--files-dir`), 宿主 APK (`--host-apk`). 验收: 产出的伴生包通过 `inspect` 与宿主 `pack_inspect.py`; 设备内向导能应用它.
  - 完成 (E2, 2026-11-16, companion-p9-build; 命令行 `672c9d2` / `788ef49`, 版本 1.1.0 (Q37 A), 1.1.0 的发布点为 `788ef49`; 证据 `docs/companion/evidence/P9-build-2026-11-16.md`): `src/build/` 与 `src/cli/build.ts`, 选项 `--plugin`, `--plugins-file`, `--abi`, `--manifest-only`, `--settings` (设置归档或伴生包), `--permissions` (权限 id, JSON 文件或伴生包), `--files-dir` / `--files`, `--host-apk`, `--name`, `--force`, `--json`; 写出规则见 T45. 单测 `test/build.test.mjs` 8 个, 全部 124 个通过. 用真实索引制作的包与带设置归档, 权限, 4 个文件, 宿主安装包和仅清单插件的 54.6 MB 包都经 `inspect` 与 `pack_inspect.py` 判为 `structure: PASS`; 后者在临时模拟器 API 35 上由设备内向导应用 (`device_pack_check.py` 新命令 `use --pack`, 仪器测试 `CompanionPackDeviceTest`): 首次 22 项, 冲突后覆盖再应用 9 项全部通过 (29 个设置分类与包一致, 加密部分在清除数据后由本设备密钥打开, 两个插件的设置叶子与 4 个文件一致, 系统确认 0 次). README, changelog v1.1.0 (10 种语言) 与发布检查单的 1.1.0 一节; 文档站 "伴生包" 页新增 "在电脑上制作" 一节 (`f435188` / `373d26d` / `b4a5ad5`, 离线文档 `43ecf81`). 顺带修了 P8 留下的小问题: `--offline` 只在确有插件因离线不可用时才打印说明.
- [x] P9.2 命令行作为库导出: inspect / deploy / build 的编程接口与进度事件, 语义化版本. 验收: 接口的类型声明与用例测试.
  - 完成 (E1, 2026-11-16, companion-p9-build; 命令行 `672c9d2`): `src/index.ts` 导出 `inspectPackFile`, `deploy`, `build`, `companionEnvironment` (`src/environment.ts`), 渲染函数, 进度事件 (`src/events.ts`: `device`, `install`, `download`, `inbox`, `task`, `resolve`, `write`, `check`), 错误类与 `exitCodeOf`, `VERSION`; 命令行本身也经这些入口. 类型声明 `dist/index.d.ts` 随包发布; `test/types/usage.ts` 由 `tsc` 编译检查 (`npm test` 的一步), `test/api.test.mjs` 3 个用例 (导出清单与 `test/fixtures/api/exports-1.1.0.json` 一致, 用假设备的 `deploy` 与事件顺序, `build` 的事件与报告), 监听器抛出异常不影响任务. 稳定范围见 T46, 说明 `docs/library.md` (英文, 随包发布). Q38 B 的 `pluginSettings` 选项并入本条 (宿主 `37c92fcc9`, 见附录 C Q38 与 T44).
- [x] P9.3 VSCode 扩展 (仓库 `AutoJs6-VSCode-Extension`): 命令 "伴生包: 部署到设备" 与 "伴生包: 检查" (选文件, 选设备, 进度, 输出面板). 验收: 扩展测试通过; 对模拟器部署成功.
  - 完成 (E2, 2026-11-16, companion-p9-vscode; 扩展 `150f699`, 起点 `4f59284` (1.2.0, Q39 A); 证据 `docs/companion/evidence/P9-vscode-2026-11-16.md`): `src/companion/` (`library.ts` 懒加载库, `core.ts` 不依赖 vscode 的选项映射, 进度与汇总, `commands.ts` 命令), `extension.ts` 只加注册; 命令面板与资源管理器里 `.aj6pack` 的右键菜单; 勾选 ADB 设备 (可多台), 菜单第一项 "部署", 第二项 "演练", "选项" 分组下为部署哪些部分, 插件版本, 设置分类, 插件设置 (Q38 B), 已有的同名文件, AutoJs6 安装包; 加密设置的密码经不回显输入, 以 `Buffer` 交给库后清零 (R4); 进度通知按设备显示, 库的英文汇总写进输出面板 "AutoJs6 Companion Pack" (Q19 A); 取消只停止等待, 同一时间只跑一个任务 (T48). 库打进 bundle (Q41 A, T47). 单测 `src/test/companion.test.ts` 10 个, `npm test` 77 / 77; 设备集成测试 `src/itest/companion/` 在临时模拟器 API 35 上 13 / 13 (部署 `done` 17.4 s: 宿主与两个插件安装, 28 个分类, 插件设置只导入所选, 2 个文件, 3 项权限; 再部署全部跳过; 演练; 忙碌), VS Code 1.82.0 6 / 6, 1.75.0 的离线路径 2 / 2, VS Code 日志与输出中没有口令.
- [x] P9.4 VSCode 扩展: 命令 "伴生包: 制作" (从官方索引多选插件, 选项, 保存位置). 验收: 产出的伴生包通过 `inspect`.
  - 完成 (E2, 2026-11-16, companion-p9-vscode; 扩展 `150f699`): 读官方索引后多选插件 (可不选), 菜单第一项 "制作", "选项" 分组下为内嵌安装包 / 只列插件, ABI, 设置 (设置归档或伴生包), 权限 (多选或从伴生包 / JSON 读取), 文件夹与同名文件的建议, AutoJs6 安装包, 名称; 保存对话框选位置, 写出后自动 `inspect`. 设备集成测试制作的 54631083 字节包 (`mcp.server` 与 `pinyin4j` 内嵌 x86_64, 宿主 6640, 29 个分类的加密设置与 2 个插件设置, 权限 2 项 + 无障碍, 2 个文件) `inspect` 0 问题, 并由同一测试部署成功; VS Code 1.75 - 1.81 (没有 `fetch`) 上提示需要 1.82 (Q41 A).
- [x] P9.5 VSCode 扩展的本地化 (`l10n/` 已有语言集合), README, 版本号与更新日志; 打包 vsix (上架由维护者执行).
  - 完成 (E2, 2026-11-16, companion-p9-vscode; 扩展 `150f699` / `05e7e9a`): 版本 1.3.0; 本地化按扩展已有的 en / zh-cn (`package.nls*.json` 三条命令, `l10n/bundle.l10n.zh-cn.json` 154 条, 用词与宿主一致); README 10 种语言 (功能, 用法 "7. 伴生包", 三条命令, 常见问题, 开发说明), 发行历史 v1.3.0 10 种语言, `generate_markdown.py --check` 为 `MARKDOWN_OK languages=10 artifacts=22`; `roadmap.md` 第 8 节写测试用法. `npm run package` 产出 `autojs6-vscode-ext-1.3.0.vsix` (58 个文件, 1299609 字节, md5 `c1dcb41b`), 装进隔离 VS Code 复验 13 / 13 与命令场景 3 / 3. 上架由维护者执行 (附录 C 维护者待办).
- [x] P9.6 JetBrains 对接点: `docs/companion/ide-integration.md` 写明库接口与命令清单; 由调度会话在 jetbrains 看板登记 "伴生包命令" 条目, 本主题不实现.
  - 完成 (E1, 2026-11-16, companion-p9-vscode): `docs/companion/ide-integration.md` 写明两种接法 (库 / 命令行子进程), 库接口 (以命令行 `docs/library.md` 为准, T46), 命令行三条命令的选项与退出码, VSCode 扩展的命令入口, 菜单选项与库参数 / 命令行选项的对应, 实现约定 (Q41 A, T47, T48), JetBrains 的对接点 (子进程 `--json`, 口令只经环境变量, 进度流需要命令行只增的选项时再登记). jetbrains 看板的登记由调度会话完成 (Q40 A).

#### P10 收口 (批次 10; 设备: 模拟器 API 35 与一台真机)

- [x] P10.1 全链路回归: 设备导出 -> 命令行部署到两台设备; 命令行制作 -> 设备内向导应用. 证据 `docs/companion/evidence/P10-regression-<日期>.md`.
  - 完成 (E2 / E3, 2026-11-17, companion-p10-close; 证据 `docs/companion/evidence/P10-regression-2026-11-17.md`): 被测宿主为 master `9f290c3c0` 的 debug 构建 (克隆内 6643), 命令行 `788ef49` (1.1.0). 链路一: 临时模拟器 API 35 上由导出向导导出 5.9 MB 的包 (3 内嵌 + 1 仅清单, 29 个分类与 MCP Server 插件设置加密带口令槽, 9 项权限与无障碍, 4 个文件), `deploy` 同时部署到全新模拟器 API 35, Redmi (MIUI 14) 与 OnePlus (ColorOS 15): 38 s 三台 done, 宿主安装或 6641 -> 6643 升级, ABI 不符改下载 arm64, 同版本跳过, 仅清单从索引装, 10 项授予与设备读数一致, 真机只导入 console 且不带插件设置; 模拟器再做全量设置 (28 个分类 + 插件设置); 再次部署三台全部跳过 (16 s); 输出与 logcat 无口令; 普通应用调用被拒; "撤销上次导入" 可用 (真机由维护者撤销). 真机点按: OnePlus 3 次 (ColorOS 安装界面), Redmi 与模拟器 0 次; 两台真机测后装回原 APK (md5 一致) 并与测前快照逐项相同. 链路二: `build` 制作的 4.4 MB 包 (`inspect` 与 `pack_inspect.py` 0 问题) 由设备内向导应用 19 / 19, 冲突后覆盖 9 / 9. 反向检查: 用 629 MB 的包让任务持续数秒, `negative` 22 / 22 (脚本共 22 项, P9.1 记的 "23" 有误), 补上 busy / info-shows-task / cancel / interrupted. 没有发现伴生包代码的缺陷; 修正 `PasswordUse.USED` 的 KDoc (与契约一致: 口令能打开加密部分, 与是否勾选无关); 设备脚本三处修正 (`--test-dir`, 包大小不同时重推, `fresh` 补授全部 adb 条目与无障碍, `conflicts` 用包内路径).
- [x] P10.2 文档站, 离线文档, 各仓库 changelog 与 README 的最终核对; 本文收口结论与未推送清单.
  - 完成 (E1, 2026-11-17, companion-p10-close):
    - 宿主: changelog 6.8.1 的两条伴生包 feature 在 10 种语言中位置一致; 无人值守条目写 "设备上的密码文件在导入结束后删除", 与契约 (`apply` 读取口令文件时立即删除) 不符, 10 种语言更正并生成 (`b84918f42`; `check_translations.py` 为 `CHANGELOG_TRANSLATIONS_OK languages=10`, `generate_markdown.py --check` 为 `MARKDOWN_OK languages=10 artifacts=22`). `docs/companion/` 的格式规范, 契约, `ide-integration.md` 与最终行为一致, 未改.
    - 命令行: README, changelog (1.0.0 / 1.1.0 两块), `docs/library.md`, `docs/release-checklist.md` 与最终行为一致; `npm run docs:check` 为 `MARKDOWN_OK languages=10 artifacts=21`, `docs:test` 15 个通过. 工作区有发布步骤的未提交改动 (见附录 C 维护者待办), 本条未改该仓库.
    - 文档站: "伴生包" 页新增 "在 VSCode 中使用" 一节 (扩展 1.3.0 的三条命令与命令行 `deploy` / `inspect` / `build` 的对应, 右键菜单, 不显示的密码输入, 进度与输出面板, 读取官方插件索引需要 VS Code 1.82, 同一时间一个任务, "取消" 只停止等待), "制作伴生包" 与 "从电脑部署" 加指向它的链接, "安全" 的密码文件一句同样更正; 文档 changelog 10 种语言, `api/changelog.md` 与 `progress.md` (`8ed1c76`), 生成物 (`49988d3`, 离线锚点 `companionpack_vscode`), versionCode 240 (`3fe8dea`). `normalize-markdown.py --check` changed=0, `auto-generate.py --check` 通过, `generate_markdown.py --check` 为 `MARKDOWN_OK languages=10 artifacts=21`, `.python/tests` 通过.
    - 离线文档: 与文档站 `49988d3` 同步 (`c86c60b`, VERSION_BUILD 311); `--verify-offline` 的样式检查, `:app:testDebugUnitTest` 与 debug / release 安装包门禁通过, 没有留下守护进程.
    - VSCode 扩展: README 十语言与发行历史 1.3.0 与最终行为一致, `generate_markdown.py --check` 为 `MARKDOWN_OK languages=10 artifacts=22`. 工作区有发布步骤的未提交改动, 本条未改该仓库. 小问题 (未改): 1.3.0 的 `hint` 排在两条 `feature` 之后 (宿主的约定是 `hint` 在前).

#### 第三期收口结论 (2026-11-17, companion-p10-close)

- 范围: P9.1 - P9.6, P10.1, P10.2 共 8 条全部完成. 命令行 1.1.0 (`build`, 库接口与进度事件, `deploy --plugin-settings`) 与 VSCode 扩展 1.3.0 (三条伴生包命令) 可以在 AutoJs6 6.8.1 公开后发布; 宿主的 `plugins` 能力 (Q38 B, T44) 进 6.8.1.
- 回归 (P10.1): 宿主 `9f290c3c0` 的 debug 构建与命令行 `788ef49` 走通两条链路, 设备导出 -> 命令行三台同时部署 (全新模拟器, MIUI 14, ColorOS 15) 与命令行制作 -> 设备内向导应用都通过, 再次部署全部跳过, 输出与 logcat 无口令, 真机测后与测前快照逐项相同; 无人值守入口的反向检查 22 项全部有通过的结果. 没有发现伴生包代码的缺陷 (只更正一处 KDoc 与三处设备脚本).
- 决策核对: D15 (PC 上制作在第三期: `build` 与扩展的 "制作"); D7 (核心模块供 VSCode 复用: 库打进扩展 bundle, Q41 A, T47); Q37 A (`build` 进 1.1.0); Q38 B (非推荐项, 已实施: `--plugin-settings` / `--no-plugin-settings`, 契约 v1 只增 `plugins` extra 与 `info.features`, T44); Q39 A / Q40 A / Q41 A; T45 - T48 实测与文档一致.

#### 主题收口结论 (2026-11-17, companion-p10-close)

- 范围: P0 - P10 共 49 条全部完成 (P0 1 条, 第一期 24 条, 第二期 16 条, 第三期 8 条). 宿主功能 (导出, 设备内应用, 发现入口, 无人值守入口契约 v1 与 `plugins` 能力) 进 6.8.1 (Q15 A); 命令行 `autojs6-companion` 1.0.0 / 1.1.0 与 VSCode 扩展 1.3.0 等维护者发布.
- 固定决策 D1 - D17 核对:
  - D1 / D6: 伴生包是一个 `.aj6pack` 文件 (格式 v1, `pack-format-v1.md`), 不做伴生 APK, 不重签宿主; 名称, 后缀, 仓库与 npm 包名如定.
  - D2 / D15: 三期都完成, PC 上制作在第三期.
  - D3 / D11: 内嵌与仅清单两种插件来源在 P10.1 两条链路中都走通; 默认装包内版本, 已有相同或更高版本跳过, 不降级; "改用最新版" / `--latest` 在 P5 / P8 实测.
  - D4 / D17 (2): 只收官方签名插件; 安装前校验官方签名与 SHA-256 (导出, 制作, 部署, 设备内应用四处); `build` 只取官方索引.
  - D5: 插件, 设置 (含插件设置), 权限配置, 可选的宿主安装包与文件 (Q4 的 "脚本与项目文件" 为非推荐项) 都在包内并经回归.
  - D7: 独立 Node 命令行仓库 `AutoJs6-Companion-CLI`, 库被 VSCode 扩展复用.
  - D8 / D17 (4): 三种发现方式并存, 只提示, 应用前必经概览与确认页 (P3b, P5).
  - D9 / D17 (3): 口令只经隐藏输入或环境变量, 设备上的口令文件读取即删, 凭据只经口令槽; P6.4, P8, P9, P10.1 的输出, logcat 与证据中都没有口令.
  - D10: 不用无障碍代点系统安装确认; ColorOS 15 上每个新插件仍要点 1 次 (P8, P10.1), 确认页如实说明.
  - D12 (Q11 非推荐项): 两条通道都照导入插件启用状态.
  - D13 (Q10 非推荐项): 同名文件默认跳过, 覆盖时旧文件进回收站 (P5, P10.1).
  - D14: 导出的权限档案预选源设备已授予的项 (P10.1 导出 9 项).
  - D16 (Q12 非推荐项): 四台真机与模拟器 API 24 / 35 在 P5 / P8 全部覆盖 (P6 另加 API 30, P8 另加 Sony Z5); P10 按 roadmap 用模拟器 API 35 与维护者选的两台真机.
  - D17 (1): 无人值守入口只接受 shell / root, 普通应用调用得到 SecurityException (P6, P8, P10.1).
- 待决 Q1 - Q41: 全部已决, 没有待决或已先行未确认的事项. 非推荐项 Q4 (脚本与项目文件), Q8, Q10, Q11, Q12, Q21 B, Q23 B, Q38 B 都已按维护者的选择实施并保留. Q25, Q28 - Q33, Q35, Q36 预留未用.
- 派生决策 T1 - T48: 共 46 条 (T41 / T42 未用); 推翻点为 "P10 结束" 的各条至此定稿; T44 (契约 v1 之内只增) 与 T46 (库 1.x 之内只增) 作为以后改动的约束保留.
- 未推送清单 (都只在本地; 本主题的提交与其他主题交错, 按提交说明里的 `companion` 归属统计):

  | 仓库 | 本主题提交 | 首 ... 末 | 备注 |
  | --- | --- | --- | --- |
  | 宿主 `AutoJs6` (`master`, 收口前领先 `public/master` 570 笔) | 36 笔 | `8670c2c3f` (立项) ... 本条目所在的提交 | 含其他作用域下的本主题修复: `635cd5379` (Q20), `17b83038c` (Q21 B), `7a5929ce9` / `49d692181` (Q22); 不含 feedback-680 与 plugin-center 中提到 "companion" 的提交 |
  | 命令行 `AutoJs6-Companion-CLI` (`master`, 无远程) | 7 笔 (全部) | `53ae6ef` ... `788ef49` | 1.0.0 发布点 `7be6cde`, 1.1.0 发布点 `788ef49`; 工作区有发布步骤的未提交改动 |
  | 文档站 `AutoJs6-Documentation` (领先 `origin/master` 152 笔) | 18 笔 | `48a734d` ... `3fe8dea` | 每次增补为三笔 (正文, 生成物, versionCode); 现为 versionCode 240 |
  | 离线文档 `AutoJs6-Plugin-Offline-Docs` (领先 `origin/master` 51 笔) | 6 笔 | `0baa456` ... `c86c60b` | VERSION_BUILD 311 |
  | VSCode 扩展 `AutoJs6-VSCode-Extension` (领先 `origin/master` 11 笔) | 2 笔 | `150f699`, `05e7e9a` | 在 3-probe 的 1.2.0 提交之后; 工作区有发布步骤的未提交改动 |

- 维护者待办: 见附录 C "维护者待办" (建仓并发布命令行 1.0.0 / 1.1.0, 扩展依赖改 `^1.1.0` 后重打 vsix 并上架 1.3.0, 各仓库推送).
- 遗留事项 (不属于本主题的条目, 不阻塞发版):
  - JetBrains 侧的伴生包命令未实现: Q40 A, 已由调度会话登记到 jetbrains 看板, 对接点见 `docs/companion/ide-integration.md` 第 4 节.
  - VSCode 扩展的选择器与菜单未人工点按 (集成测试从选择之后的同一代码开始); 维护者上架前可在命令面板走一遍.
  - 命令行 `--offline` 在没有插件需要索引时也打印说明 (P8 记录, 未改). 2026-11-27 核对: 已在 1.1.0 修好 (P9.1), 见 P11.4.
  - 扩展 1.3.0 发行历史的 `hint` 排在 `feature` 之后 (见 P10.2), 发布时可顺手调整.

### 第四期: 命令行 1.2.0 (机器可读接口与安全取消) 与 VSCode 扩展跟进

立项 2026-11-27 (维护者经 jetbrains 调度会话的待办发起; 简报 `.claude/boards/notes/companion/brief.md` 第 4 节, 调研 `research-05-cli-120.md`). 起因: JetBrains 插件 1.0.0 (2026-11-26 发布) 以子进程运行命令行, 它的 P10 (制作的插件列表, 按设备进度条) 需要命令行提供两项只增的接口 (jetbrains Q34 A / Q35 B); 维护者另选了把安全取消并入 1.2.0 (Q44). 约束: T44 (宿主契约 v1 之内只增, 本期不改宿主代码), T46 (命令行与库 1.x 之内只增), 红线 R4 (不打印设置值与口令) 照旧. 决策 T49 - T53, 拍板 Q42 - Q47 (附录 C). 共 9 条.

依赖与批次: P11 的 6 条都改命令行仓库的同一批文件 (`src/cli/main.ts`, `src/deploy/deploy.ts`, 文档 JSON), 放进一张卡片 (批次 11) 顺序完成; P12 依赖命令行 1.2.0 已发布到 npm (维护者操作), 批次 12 一张卡片, 与 3-probe 在扩展仓库的写入错开. jetbrains 的 P10 在命令行 1.2.0 发布到 npm 后由 jetbrains 调度会话发卡, 不属本主题.

#### P11 命令行 1.2.0 (批次 11; 设备: 两台临时模拟器 API 24 / 35, 不占真机)

- [x] P11.1 `plugins` 子命令 (T50): 列出官方索引的插件, `--json` 给出短名, 包名, 标题, 英语说明, 图标地址, 最新版本, 所需宿主版本, ABI 与各安装包大小, 退役名对照; `--refresh` 跳过缓存. 验收: 单测 (录制的索引样本: 字段, 按短名排序, 退役名, 无原生代码插件的 ABI 为 null, 索引不可达退出码 20), 文本与 JSON 的快照, `npm run test:online` 对真实索引跑通并核对条目数与索引一致; 输出的短名逐个可被 `build --plugin` 接受.
  - 完成 (E1, 2026-11-27, companion-p11-cli120; 命令行 `20b9bb7`): `src/plugins/` 的 `listPlugins` 与 `renderPluginsText` / `renderPluginsJson`, 命令 `src/cli/plugins.ts`; `LatestRelease` 新增可选 `description` (`description`, 没有时取 `localizedDescriptions["values-en"]`) 与 `iconUrl`. 单测 `test/plugins.test.mjs` 7 例, 用录制的真实索引片段 (`test/fixtures/index/`, 7 个条目, 其中 1 个只有预发布版本): 字段, 短名排序, 退役名 (索引名单与内置快照), 无原生代码为 null, universal 文件的 ABI 为 null, `--refresh` 绕过缓存, 索引不可达退出码 20, 文本与 JSON 快照 (`test/fixtures/plugins/`), 全部短名一次交给 `build --manifest-only --plugin` 通过. `npm run test:online`: 真实索引 79 个条目中 75 个有正式版本, 列出 75 个, 退役名 10 个, 75 个短名的仅清单 build 25.4 s 通过. 导出核对另加 `test/fixtures/api/exports-1.2.0.json` (新增 `listPlugins`, `renderPluginsJson`, `renderPluginsText`, `runPlugins`). 与 T50 不同处: JSON 多 `tool` / `command` / `exitCode` 三个字段 (T50 已改).
- [x] P11.2 `--events` 进度流 (T49): deploy 与 build 的 stdout 按行输出 JSON 事件, 首行 start, 末行 result 或 error. 验收: 单测用假 adb 与假索引跑两台设备的 deploy 与一次 build, 每行可独立解析, 事件的 `serial` 区分两台设备, 每个进度文本都有对应的事件 (deploy 现在只接了文本回调, 要补接事件), `result.report` 与 `--json` 的对象深度相等; 口令与设置值不出现在流里 (R4 与口令断言).
  - 完成 (E1, 2026-11-27, companion-p11-cli120; 命令行 `4aa75bb`): `src/cli/events-stream.ts` 的 `EventStream` 写行, `deployJsonObject` / `buildJsonObject` 让 `result.report` 与 `--json` 同源; deploy 补接 `onEvent`, 选定设备时写 start 行. 单测 (`test/deploy.test.mjs`, `test/build.test.mjs` 共 3 例): 两台设备 (API 24 走 push 路线, API 35 走 write 路线) 同时给 `--events --json`, 每次写入恰好一行且可独立解析, start 行的 `serials`, 每台设备的事件以 `started` 开头 `done` 结尾, 中间有 install / inbox / task 且安装顺序正确, stderr 的每个进度行与有 `message` 的事件逐条相等, `result.report` 与单独一次 `--json` 去掉 `durationMs` 后深度相等, 包里放了字符串设置值, 设置值与口令都不出现在流里; 一台设备忙时退出码 30 仍以 result 收尾; dry-run 为 `planned`; 没有报告的 8 种失败 (用法, 未知选项, 缺包路径, `--index`, `--events --password`, 包被拒 1, 无设备 11, 未知 serial 14) 都是 start 与 error 两行, stderr 照旧; build 一次: resolve / download / resolve / download / write / check, `serial` 全为 null, report 与 `--json` 相等, 被拒与用法错误为 start 与 error. 全部 134 例与 lint 通过; 导出核对 `exports-1.2.0.json` 加 `EVENT_STREAM_SCHEMA`. 与 T49 不同处: 补了实现细节 (见 T49 行), 行格式未变.
- [x] P11.3 安全取消 (T51): 库的 `signal`, 命令行的 Ctrl+C 与 `--events` 下的 stdin `cancel`, 状态 `cancelled`, 事件 `cancel`, 退出码 32. 验收: 单测覆盖各取消点 (设备开始前, 两个包的安装之间, 写入 inbox 之前, 导入已发起之后) 与 build 的两个取消点; 被拦下的项为 `cancelled`, 已完成的项保持原状态; 已发起的导入等到结束且结果照常; 第二次 Ctrl+C 强行结束; build 被取消后没有输出文件与临时文件; 没请求取消时行为与 1.1.0 相同.
  - 完成 (E1, 2026-11-27, companion-p11-cli120; 命令行 `48a01d8`): `src/cancel.ts` (`CancelledError`), `src/events.ts` 的 `watchCancel` 与 `cancel` 事件, deploy / build 的取消点, `src/cli/cancel.ts` (Ctrl+C 与 `--events` 下的 stdin), 退出码 32 (`src/cli/exit-codes.ts`, `.readme/common.json` 与 10 种语言的 `exit_meanings`, USAGE 末尾的 Exit status). 单测 10 例. deploy 6 例: 设备开始前 (两台都 `cancelled`, 设备上没有任何安装, shell 与入口调用); 两个包的安装之间 (宿主与第一个插件保持 `INSTALLED`, 其余两个插件与 3 项授权为 `CANCELLED`, 没有索引请求, 授权, inbox 与入口调用; 再部署一次补齐两个插件并完成导入); 写入 inbox 之前 (API 24 在询问入口时取消, 以及推送瘦身包中途取消: 只推了一个文件, 收尾把它删掉, 没有口令文件); 导入已发起之后 (任务等到结束, 设备 `done`, 口令照常送达, `cancel` 事件之后仍有 task 事件); 命令行 Ctrl+C (退出码 32, 第二次 Ctrl+C 退出 130 并说明, 文本汇总的 CANCELLED 与 ", 1 cancelled", 结束时移除 SIGINT 处理); `--events` 下 stdin 一行 `cancel` (退出码 32, 流里有 cancel 行与 `cancelled`, result 的 `summary.cancelled` 为 1), stdin 关闭不算取消, 不带 `--events` 时不读 stdin 且输出与不给 stdin 时逐字相同. build 4 例: 下载前 (抛出 `CancelledError`, 没有请求, 输出目录与包仓库都为空); 下载中 (收到 100 字节后中止, 不留 `.part`); 写包前 (输出目录为空, 已完成的下载留在包仓库); 命令行 `--events` 的 stdin `cancel` (末行 error 退出码 32), 以及 stdin 保持打开时真实进程照常结束. 原有 134 例不改断言照常通过 (没请求取消时与 1.1.0 相同), 全部 144 例, lint, `docs:check` / `docs:test` 通过. 与 T51 不同处: 见 T51 行的实现补充.
- [x] P11.4 `--offline` 的多余说明: 没有插件需要索引时不再打印那句说明. 验收: 两个用例 (不需要索引时不打印, 需要时照旧), 其余输出不变.
  - 完成 (E1, 2026-11-27, companion-p11-cli120; 命令行 `d5c79dc`): 行为在 1.1.0 已实现 (`672c9d2`, P9.1 "顺带修了 P8 留下的小问题"; 第三期收口的遗留事项那一行未同步), 1.2.0 的输出因此与 1.1.0 相同, T52 的 "除外" 不再需要. 本期核对 `src/deploy/deploy.ts` 只此一处打印, 并把用例 `--offline notes the official index only when a plugin needed it` 补到文本汇总与 stderr: 全部已装时 stdout 与 stderr 都没有 `--offline`, 文本汇总与不带 `--offline` 的一次逐字相同; 缺仅清单插件时 JSON 与文本都有那条说明, 退出码 31.
- [x] P11.5 端到端 (E2): `scripts/e2e.mjs` 增加 `--events` 与取消的检查. 验收: 两台临时模拟器 (API 24 与 35) 同时部署, 事件流按 serial 区分且阶段齐全 (安装, 写入 inbox, 任务, 结束), 末行结果与设备实况一致; 取消一轮 (安装阶段经 stdin 请求取消): 退出码 32, 已装的包完整可用, inbox 没有残留文件, 再部署一次能补齐; 输出与 logcat 里没有口令; 报告写命令行仓库 `docs/evidence/`. 宿主包用含无人值守入口的 appDebug (6.8.1 开发版, 经构建闸门构建或用已有的新鲜产物).
  - 完成 (E2, 2026-11-27, companion-p11-cli120; 命令行 `0597986`; 证据 `docs/evidence/e2e-2026-11-26-api35-24-cancel.md`, 文件名日期是 UTC): `scripts/e2e.mjs` 新增 `--serial` (用事先启动的模拟器, 等 `sys.boot_completed` 与负载平稳, 要求未装 AutoJs6 与包内插件, 结束时不关), `--events` 与 `--cancel` (含 `--events`). 两台临时模拟器 aj6c_p11_api35 (API 35 x86_64, emulator-5792) 与 aj6c_p11_api24 (API 24 x86, emulator-5794) 用 avd.sh 在工作机上 `-wipe-data` 冷启动, 同时部署三轮, 0 失败, 386 秒. 源包 `p3c-sample.aj6pack` (25904080 字节, 5 个内嵌插件, 设置 29 类加密, 1 项授权, 4 个文件) 由宿主在 5792 上导出; 宿主包是已有的 appDebug 产物 6.8.1 (6642) universal. 取消轮: 第一个插件 (pinyin4j, 5792 上) 开始安装时经 stdin 写 `cancel`, 退出码 32, 59 秒, `summary.cancelled` 为 2; 流里有 cancel 行且 stderr 有同一句说明; 5792 已装宿主与 pinyin4j, 5794 只装了宿主, 其余插件, 授权与 apply 都是 `CANCELLED`, 两台都没有 inbox 文件与任务, 没有口令文件残留. 再部署 (带 `--events`): 退出码 0, 123 行, 两台都有 device / install / inbox / task 行 (5794 另有 101 行 download, three.macaw.speech 内嵌的是 x86_64, API 24 x86 改从索引下载), 末行结果与设备实况逐项一致, 设置 28 类与 2 个插件导入, 文件 4 个写入. 第三次部署全部 SKIPPED / UNCHANGED. 两台 logcat (约 1260 万与 100 万字符) 与三轮的 stdout / stderr 都没有口令. 另: 5792 在第二, 三轮结束时焦点是 systemui 的 "Application Not Responding" 窗口 (工作机负载约 15, API 35 冷启动 184 秒才平稳), 不是部署造成的; no-dialog 检查原先的正则不认 ANR 窗口, 已改为 AutoJs6 或包内插件的 ANR 判失败, 其他进程的 ANR 记录但不判失败 (同一提交). 两台模拟器已关闭, 临时 AVD (本机与工作机副本) 已删除.
- [x] P11.6 文档与发布准备 (T52): README 与 changelog 1.2.0 十种语言 (`.readme/`, `.changelog/` 的 JSON, 生成并检查), `docs/library.md` (新导出, `signal`, 事件与状态的新取值, 进度流的行格式), `docs/release-checklist.md` 的 1.2.0 一节, `package.json` 版本 1.2.0, `exports-1.2.0.json`; 宿主 `docs/companion/ide-integration.md` 更新到 1.2.0 (第 1 节 "进度" 一格, 第 2 节, 第 3.1 节命令清单与退出码, 第 4 节 JetBrains 对接点: `plugins --json`, `--events` 的行格式, stdin `cancel`, 版本下限); 文档站 "伴生包" 页列有命令清单时一并补 (按仓库语言集合). 验收: `npm run lint`, `npm test`, `samples:check`, `docs:check`, `docs:test`, `pack:check` 全部通过; 发布点的提交 hash 与 `npm pack` 的包名写进检查单; npm 发布, 建远程, 推送与标签是维护者操作.
  - 完成 (E1, 2026-11-27, companion-p11-cli120; 命令行 `edd33e8` (1.2.0 的发布点) / `ce198ed` (检查单填入发布点, 不在 npm 包内); 文档站 `6867f649` / `caa60e16` / `68a9119d`): 命令行 README 与 changelog v1.2.0 的 10 种语言 (`plugins` 命令, `--events`, 取消与退出码 32, 库的新入口; `released_date` 暂为 2026/11/27, 发布时改为实际日期), `docs/library.md` (`listPlugins`, 选项 `signal`, `CancelledError`, `removePartial`, `cancel` 事件, `cancelled` 状态, 进度流的行格式与 `EVENT_STREAM_SCHEMA`; 带 `--events` 时口令只来自 `AUTOJS6_COMPANION_PASSWORD`), `docs/release-checklist.md` 的 1.2.0 一节 (发布点 `edd33e8`, 包名 `autojs6-companion-1.2.0.tgz`, 维护者的发布步骤), `package.json` / `package-lock.json` 1.2.0; `exports-1.2.0.json` 与实际导出一致 (T52). `--help` 文本的变化见 T52. 宿主 `ide-integration.md` 第 1 - 4 节更新到 1.2.0 (JetBrains 对接点的版本下限为 1.2.0). 文档站 "伴生包" 页 (仓库的 `api/*.md` 只有中文一份): "从电脑部署" 与 "在电脑上制作" 的选项表加 `--events`, 新节 "取消部署", 退出码 32, `plugins` 命令, 制作时的取消; JetBrains 与 VSCode 两节不改 (插件 1.0.0 与扩展 1.3.0 用不上这些新功能); changelog 10 种语言各一条, progress 一条, 离线 HTML / JSON / 搜索索引重新生成, 文档 versionCode 276. 检查: 命令行 `npm run lint`, `npm test` (144 例), `samples:check` (25 个文件), `docs:check` (MARKDOWN_OK, 10 种语言 21 个文件), `docs:test` (15 例), `pack:check` (114 个文件, 265.1 kB; 默认 npm 缓存报 EEXIST, 改用临时 `--cache`) 全部通过; 文档站 `generate_markdown.py --check` MARKDOWN_OK (10 种语言 21 个文件), `normalize-markdown.py --check` 0 处改动, `auto-generate.py --check` 为 current. 提交只在本地, npm 发布, 建远程, 推送与标签由维护者按检查单执行.

#### P12 VSCode 扩展跟进安全取消 (批次 12; 依赖: 命令行 1.2.0 已发布到 npm; 设备: 一台临时模拟器 API 35)

- [x] P12.1 依赖与安全取消 (T53): 依赖 `^1.2.0`, 通知上的 "取消" 给库传 `AbortSignal`, 输出面板写明被取消的项. 验收: 单测; 集成测试 (自建模拟器: 部署中取消, 设备不留半套状态, 再部署能补齐; 制作中取消不留文件); bundle 仍满足 T47 的构建检查.
  - 完成 (E2, 2026-11-27, companion-p12-vscode; 扩展 `44bc171`; 证据 `docs/companion/evidence/P12-vscode-2026-11-27.md`): `package.json` 的 `autojs6-companion` `^1.1.0` -> `^1.2.0` (devDependencies, 打进 bundle); `src/companion/commands.ts` 给库传 `signal`, 取消之后的界面按 T54 (新派生决策); `src/companion/core.ts` 的 `cancelledItems` / `cancelledLines` / `isCancelled`, 状态 `cancelled` 的描述与部署取消的汇总; `l10n/bundle.l10n.zh-cn.json` 新增 15 条, 删 2 条旧文案. 单测新增 3 个, `npm test` 81 / 81. 设备集成测试 `src/itest/companion/` 新增 `cancel-build` 与 `cancel-deploy` 场景, `deploy` 场景另核对补齐; 运行时用临时包仓库 (`AUTOJS6_COMPANION_CACHE`) 与 `autojs6.language: en`, 设备行写出出错的步骤与消息. 临时 AVD aj6c_p12v_api35 (API 35, emulator-5814, 在工作机上) 跑了三轮: 第一轮 (刚擦除的设备) 20 / 24, 取消两个场景通过, 之后的 deploy / again 以 `failed` 结束, 原因当时没有记录 (同一设备上命令行直接部署成功); 设备行补上 error 后第二轮 24 / 24; vsix 一轮 (重新擦除) 24 / 24, 第一轮的失败没有复现. 部署中取消: 进行中的 `mcp.server` 安装做完, `pinyin4j`, 三项权限与应用步骤为 `CANCELLED`, 设备上只有完整安装的包, inbox 为空, 没有任务, 没有授予权限; 再部署补齐 `pinyin4j` 并完成导入. 制作中取消 (下载到 1% 时): 没有报告, 包没有写出, 输出文件夹与包仓库里没有半成品, 输出面板没有错误行. bundle: `dist/extension.js (autojs6-companion 1.2.0)`, 没有 `import.meta` 与 `createRequire` (T47).
- [x] P12.2 文档与版本: README 与发行历史十种语言, 版本号, vsix 重打; 宿主 `ide-integration.md` 第 3.2 - 3.4 节同步. 验收: 扩展仓库的文档检查通过, vsix 在隔离的 VS Code 里装得上并能跑三条伴生包命令.
  - 完成 (E1 + E2, 2026-11-27, companion-p12-vscode; 扩展 `9384281` / `c1ee1bb`, 宿主 `bba46399e`): 版本 1.4.0 (Q48, 1.3.0 已于 2026-11-17 上架); 1.3.0 上架之后加入 v1.3.0 的 5 条发行历史 (数据断点, 配对等待提示, "了解更多", 协议文档的客户端身份与脚本生命周期) 十种语言移到 v1.4.0 (Q49); README 十种语言 "伴生包命令" 的取消一条按安全取消改写, 开发一节的依赖改为 `autojs6-companion@^1.2.0`; 发行历史 v1.4.0 十种语言新增安全取消一条与依赖 "升级 autojs6-companion 版本 1.1.0 -> 1.2.0" (`released_date` 暂为 2026/11/27, 上架时改为实际日期). `generate_markdown.py --check` 为 MARKDOWN_OK (10 种语言 22 个文件), `docs:test` 13 个通过. `npm run package`: `autojs6-vscode-ext-1.4.0.vsix` (扩展仓库根目录, 被 gitignore) 58 个文件, 1305459 字节, sha256 `9d20d8f47c3b9f298adfe528a5a5e327e4382dd4e30f5afd78d79eebaf2649fe`; 隔离的 VS Code 1.143.0 装上后三条命令已注册, 以文件 Uri 执行检查写出 14 行, 设备场景全部通过 (见 P12.1). 宿主 `ide-integration.md`: 第 3.2 节标题改为 "1.3.0 起", 第 3.4 节的取消改为 T53 / T54 的做法, 库的引入改为 npm 版本号, 测试与证据; 第 4 节补 "build 被取消时末行是 error 行", JetBrains 一端已决 (jetbrains Q101 并入其 P10).
- [x] P12.3 第四期收口: 回填附录 F 与未推送清单, 维护者待办 (扩展上架, 各仓库推送), 核对 jetbrains 看板的登记与命令行的实际接口一致. 验收: 本节 9 条全部勾选或写明遗留.
  - 完成 (2026-11-27, companion-p12-vscode; 宿主为本条目所在的提交): 附录 F 的命令行一行补 P11 的文件, VSCode 一行补 P12, 证据一行补 P12; 第四期收口见下面一节 (完成情况, 未推送清单, 维护者待办, 遗留事项); 附录 C 登记 Q48 / Q49 与第四期的编号说明. jetbrains 看板核对: 待决区由 companion 调度会话登记的三行 (Q101 一行, 02:58 与 09:36 追加的两行) 与 npm 上的命令行 1.2.0 实测对照, 发布核对, `plugins --json` 的字段, start / error 两行的失败形式, 不接受 `--events` 的命令, 口令的环境变量, 退出码的优先次序与 130 都一致; 两处写法不准: 被拦下的项在报告里是大写 `CANCELLED` (小写 `cancelled` 是设备状态与计数), 以及 build 被取消时末行是 error 行而不是 result 行. 按任务要求不改那几行, 在该区末尾追加一行更正 (写明由 companion-p12-vscode 追加). 两点都是命令行的既定行为 (第 4 节已写明), 不登记命令行待决.

#### 第四期收口 (2026-11-27, P12.3)

- 完成情况: 9 / 9 (P11.1 - P11.6, P12.1 - P12.3), 全部勾选, 没有遗留未做的条目. 命令行 1.2.0 已由维护者发布到 npm 并推送 (`v1.2.0` = `ace9760`); VSCode 扩展 1.4.0 做到 vsix 为止, 上架是维护者操作.
- 待决 Q42 - Q49: Q42 - Q47 由维护者拍板 (Q43, Q44 为非推荐项, 已实施并保留); Q48 / Q49 由 companion-p12-vscode 按推荐先行, 等维护者确认 (附录 C).
- 派生决策 T49 - T54: T49 - T52 为命令行 1.2.0 (1.x 之内只增, T46), T53 / T54 为 VSCode 扩展; T54 的推翻点是扩展 1.4.0 上架.
- 未推送清单 (都只在本地, 命令行除外; 按提交说明里的 `companion` 归属统计):

  | 仓库 | 第四期提交 | 首 ... 末 | 备注 |
  | --- | --- | --- | --- |
  | 宿主 `AutoJs6` (`master`, 收口提交之前领先 `public/master` 959 笔) | 8 笔 | `5ef351a4c` (立项) ... 本条目所在的提交 | 只有 `docs/companion/` 的文档与证据, 第四期不改宿主代码 (T44); 第三期的 36 笔同样未推送 |
  | 命令行 `AutoJs6-Companion-CLI` (`master`) | 8 笔 | `d5c79dc` (P11.4) ... `ace9760` | 已由维护者推送并打标签 `v1.2.0`, npm latest = 1.2.0; 与 `origin/master` 一致 |
  | 文档站 `AutoJs6-Documentation` (领先 `origin/master` 288 笔) | 3 笔 | `6867f649`, `caa60e16`, `68a9119d` | "伴生包" 页的 1.2.0 内容, versionCode 276; 离线文档 `AutoJs6-Plugin-Offline-Docs` 没有本主题的单独提交, 这些内容由其他主题的 `19918ef` (feedback-680 的重新打包) 一并带入, 该仓库领先 `origin/master` 35 笔 |
  | VSCode 扩展 `AutoJs6-VSCode-Extension` (领先 `origin/master` 19 笔) | 3 笔 | `44bc171`, `9384281`, `c1ee1bb` | 在 1.3.0 上架之后的 3-probe / jetbrains 文档提交 (`c56b54a` 等) 之上; 第三期的 `150f699` / `05e7e9a` 同样不在 `origin/master` |

- 维护者待办: 见附录 C "维护者待办 (第四期)".
- 遗留事项 (不阻塞, 不属于本期条目):
  - P12.1 第一轮集成测试中 deploy / again 的 `failed` 原因没有记录, 之后两轮 (其中一轮同样是刚擦除的设备) 都没有复现; 测试的设备行现在会写出出错的步骤与消息, 再出现时可直接定位.
  - VSCode 扩展的选择器, 菜单与通知按钮仍未人工点按 (测试从选择之后的同一代码开始, "取消" 经 `cancel()` 与通知按钮同一路径); 通知的观感与 "正在停止 ... (等当前步骤完成)" 的文字列在 companion-p12-vscode 交给维护者的手测清单里.
  - JetBrains 一端的安全取消由 jetbrains 主题的 P10 卡片 (jb-p10-companion) 实现, 不属本主题; 对接点见 `ide-integration.md` 第 4 节, 看板已追加更正.

## 附录 A 三条通道的点按次数 (设计目标, P5.2 / P8.1 回填实测)

| 通道 | 前提 | 设备上的点按 (N 个插件) | 实测 (P5.2 / P8.1, 2026-11-16) |
| --- | --- | --- | --- |
| PC 命令行 (adb) | USB 调试已开并已授权电脑 | 0 (MIUI / HyperOS 的 "USB 安装" 确认, ColorOS 的安装验证除外) | 0 次: 模拟器 API 24 / 35, Sony Z5 (Android 7.1, 全新安装宿主), XQ-AT72, Redmi (MIUI 14), 平板 (HyperOS 2); MIUI 与 HyperOS 已开启 "USB 安装", 未出现确认. OnePlus (ColorOS 15): 每个设备上原本没有的插件 1 次 "安装" (本次 3 个插件 3 次), 宿主升级与已装插件不弹. 耗时: 四台真机同时 37 s, 两台全新模拟器同时 39 s, Z5 全新 82 s. 明细见 `docs/companion/evidence/P8-devices-2026-11-16.md` |
| 设备内 + 3-Setup Installer + Shizuku / Root / Dhizuku 已授权 | 特权就绪 | 打开伴生包 1 次 + 确认 1 次; 3-Setup Installer 自己未装时另加 1 次系统确认与 1 次授权 | 页面 3 次 (概览 "继续", 选择页 "下一步", 确认页 "应用") + 打开文件, 0 次系统确认: 平板 (HyperOS) 4 个插件下载后约 4 s 装完, Redmi (MIUI 14) 3 个约 21 s |
| 设备内, 无特权 | 无 | 打开 1 次 + 确认 1 次 + N 次系统安装确认 (首次另有 "允许安装未知应用") | 页面 3 次 + 打开文件 + N 次系统确认, 与设计一致: XQ-AT72 3 次, 安装段 18 s (该机另装有第二个安装器, 当时每个插件多一次安装器选择; Q22 A 之后直接进入系统安装器, 复测 3 / 3 无选择); 平板 3 次 + 首次 "允许安装未知应用", 24.5 s; OnePlus (ColorOS 15) 3 次, 约 14 s, 未出现安装验证; Redmi (MIUI 14) 的 "允许安装未知应用" 打不开, 该机只能走特权通道 |

"打开文件" 的点按因文件管理器而异: 系统 Files 弹选择器 (点文件 + 选 AutoJs6 + "仅此一次"), Files by Google 点文件直接进入, MT 管理器要先在菜单选 "全部", MIUI 文件管理先选类型; 设置页入口为 设置 > 管理 AutoJs6 设置 > 应用伴生包 + 选文件. 结果页 "完成" 不计. 明细见 `docs/companion/evidence/P5-devices-2026-11-16.md`. P10.1 回归 (2026-11-17, 宿主 6643, 命令行 1.1.0) 复测 PC 命令行通道: 全新模拟器 API 35 与 Redmi (MIUI 14) 0 次, OnePlus (ColorOS 15) 3 个新插件 3 次 "安装", 与上表一致; 设备内向导 (制作的包, 插件已由 adb 装好) 0 次系统确认.

## 附录 B `pack.json` 字段草案 (P1.1 定稿到 `pack-format-v1.md`)

> 已定稿: 字段, 校验与示例以 [pack-format-v1.md](pack-format-v1.md) 为准. 与下面草案不同之处 (该文附录): `host.apk` 里的 `abis` / `signerSha256` 移到 `host` 下; 插件新增可省略的 `requiresHostVersion`; `name`, 插件的 `abis` / `minSdk` / `signerSha256`, `permissions.accessibilityService`, `files.policyHint` 可省略; 整数只接受不带小数点的写法, 摘要只接受小写.

```json
{
  "format": "autojs6-companion-pack",
  "formatVersion": 1,
  "createdAt": "2026-11-14T21:00:00+08:00",
  "name": "测试机标准环境",
  "host": {
    "packageName": "org.autojs.autojs6",
    "versionCode": 8292,
    "versionName": "6.8.1",
    "apk": { "file": "host/autojs6-v6.8.1-arm64-v8a.apk", "sha256": "<64 位十六进制>", "sizeBytes": 37748736, "abis": ["arm64-v8a"], "signerSha256": ["<64 位十六进制>"] }
  },
  "device": { "model": "XQ-AT72", "sdk": 31, "abis": ["arm64-v8a", "armeabi-v7a"] },
  "plugins": [
    {
      "packageName": "io.github.supermonster003.autojs6.plugin.ace.editor",
      "title": "Ace Editor",
      "versionCode": 393,
      "versionName": "2.49.0",
      "abis": ["arm64-v8a"],
      "minSdk": 24,
      "signerSha256": ["31a681fcfffb3e428420cae280ded89292b12a3b0f59e19b7a73e32a8ae4c213"],
      "apk": { "file": "plugins/io.github.supermonster003.autojs6.plugin.ace.editor/base.apk", "sha256": "<64 位十六进制>", "sizeBytes": 18130684 }
    },
    {
      "packageName": "io.github.supermonster003.autojs6.plugin.pinyin4j",
      "title": "Pinyin4j",
      "versionCode": 12,
      "versionName": "1.4.0",
      "apk": null
    }
  ],
  "settings": { "file": "settings/archive.zip", "sha256": "<64 位十六进制>", "sizeBytes": 20480, "categories": 24, "plugins": 2, "sealed": true, "passwordSlot": true },
  "permissions": { "entries": ["post_notifications", "all_files_access", "ignore_battery_optimizations", "display_over_other_apps"], "accessibilityService": true },
  "files": {
    "policyHint": "skip",
    "entries": [ { "path": "projects/demo/main.js", "sizeBytes": 1024, "sha256": "<64 位十六进制>" } ]
  }
}
```

- `host.apk`, `settings`, `permissions`, `files` 可为 null 或省略; `plugins` 可为空数组. `apk` 为 null 的插件是仅清单.
- 包名, 分类 id 的模式沿用设置归档; `file` 必须符合 T1 的形状; `files.entries[].path` 是相对工作目录的正斜杠路径, 不含 `..`, 不以 `/` 开头.
- 版本号示例仅为示意; 清单里的 `signerSha256` 只用于显示 (T6).

## 附录 C 待决事项与拍板结果

已决 (2026-11-14, 四轮选择题, 明细在 brief.md): Q1 - Q14, 对应 D2 - D16. 非推荐项: Q4 的 "脚本与项目文件", Q8, Q10, Q11, Q12.

待决与拍板结果 (Q15 - Q20 于 2026-11-15 拍板, 均选推荐项 A; Q21 于 2026-11-15 13:40 拍板, 维护者选 B (非推荐项), P5 已实施; Q22, Q23, Q26, Q27 于 2026-11-16 13:45 拍板, Q24 于 13:47 拍板, Q23 选 B (非推荐项), 其余选 A, companion-host-fixes 已落实; Q34, Q37 于 2026-11-16 16:30 拍板, 均选 A, companion-p8-accept 写入; Q38 于 2026-11-16 19:00 改选 B (非推荐项), companion-p9-build 已实施; Q39, Q40 于 2026-11-16 20:35 拍板, 均选 A, Q41 由 companion-p9-vscode 登记并经维护者选 A, 均由 companion-p9-vscode 写入; 新登记的待决接在表末):

| 编号 | 问题 | 选项 (推荐项在前) | 影响 | 改选返工 | 状态 |
| --- | --- | --- | --- | --- | --- |
| Q15 | 宿主功能的发版归属 | A 进当前开发版本 6.8.1 (推荐); B 6.8.1 只进第一期, 第二期入口进下一版; C 全部进下一版 | T20, P5.3 / P8.3 的 changelog 版本 | 只改 changelog 所在版本 | 已决 (2026-11-15, 维护者选 A): 宿主功能全部进当前开发版本 6.8.1, 第一期与第二期的宿主入口都是; P5.3 / P8.3 的 changelog 写在 6.8.1 |
| Q16 | 命令行首发版本号 | A 1.0.0, 与宿主第二期入口同时发布 (推荐); B 先发 0.x 预览 | P7.8 | 只改版本号与 README | 已决 (2026-11-15, 维护者选 A): 命令行首发 1.0.0, 与宿主第二期入口同时发布, 不做 0.x 预发布 |
| Q17 | 命令行核心 P7a (P7.1 - P7.4, P7.6) 的分配时机 | A 提前到与批次 2 并行 (推荐; 只依赖 P1 的格式文档与样本包, 新仓库, 不占设备与宿主构建); B 按原顺序放在批次 5 与 P6 并行 | 批次 2 的卡片数, P7.2 / P7.4 | 无代码返工; 选 A 时若第一期实现中改了包格式, P7.2 / P7.4 要跟着改 | 已决 (2026-11-15, 维护者选 A): 命令行核心 P7a = P7.1 - P7.4, P7.6 提前到与批次 2 并行; 接受的风险是第一期实现中若改了包格式, P7.2 / P7.4 要跟着改 |
| Q18 | 伴生包里出现已退役的包名 (索引 `retired-packages.json`, 例如 opencc -> three.hanzi.cc) 时计划器怎么处理 | A 照常计划 (内嵌的照装, 仅清单的从索引下载, 索引已无则 "取不到"), 只在该插件上附替代包名的提示, 用户可在选择页自行取消 (推荐, 已先行, P1.4); B 默认不勾选 (计 "用户取消"), 用户可勾回; C 一律不装, 列为不适用并提示替代包名 | P1.4 计划器, P3.2 选择页文案, P7.5 `deploy` 的同一判定 | B / C: 计划器约 10 行与 2 个用例, 选择页文案随 P3.2 一起写 | 已决 (2026-11-15, 维护者选 A): 保持现状, 已退役包名照常计划, 只附替代包名提示 (P1.4 已实施) |
| Q19 | 命令行 (`autojs6-companion`) 的输出语言 | A 只用英语 (推荐, 已先行, P7a; 与 AutoJs6-MCP-Bridge 一致, 错误文字便于搜索与在 issue 里引用, 脚本按退出码与 `--json` 判断不受影响); B 按系统语言输出 10 种语言 (文本输出与错误提示走资源文件, `--json` 的字段名仍为英语) | P7.4 `inspect`, P7.5 `deploy` 的汇总表与提示, P7.8 README | B: 约 80 条消息 x 10 种语言, 加语言检测与资源加载, 快照测试按语言重做; 在 P7.8 之前改选不影响发布 | 已决 (2026-11-15, 维护者选 A) |
| Q20 | 宿主 `app/src/main/java/org/autojs/autojs/app/AppOps.kt` 的 `isOpPermissionGranted` 只认 app op 为 allow; app op 为 default 而权限实际已授予时 (XQ-AT72 的 "使用情况访问权限"), 抽屉, 权限向导与伴生包导出都显示未授予, 导出的权限档案漏掉该项 (D14) | A 并入批次 3 修 (推荐); B 放到批次 4 验收时修; C 不在本主题修, 只记为已知限制 | P2.2 权限采集, P3.6 权限步骤, 抽屉与权限向导的显示 | B: 批次 4 再改同一处; C: 无代码改动, 受影响设备的权限档案缺该项 | 已决 (2026-11-15 10:58, 维护者选 A): companion-p3c-apply 已修 (宿主 635cd5379): op 为 default 时改看其背后的权限 (只给使用情况访问权限传入 `PACKAGE_USAGE_STATS`, 投影媒体等没有对应权限的 op 仍只认 allow), 单测 `AppOpsTest`; XQ-AT72 复核权限档案 13 行与抽屉一致, 6 / 6 与 adb 一致 (含 usage_stats); changelog 6.8.1 fix 10 种语言 |
| Q21 | 安装器进度对话框的 "取消其余" 恰在某个插件安装收尾时按下: `PluginInstallWizardInstaller` 取消的是对该安装结果的等待, 安装包已装上, 该项却记为 "已取消" (插件安装向导的汇总同样如此; P3.8 设备复测时发现) | A 伴生包应用侧按设备现状修正: 已取消且设备上已有官方签名, 不低于目标版本的包记为已安装 (`InstallReport.reconciled`), 安装器本身不改, 作为插件中心的已知问题转告 plugin-center 主题 (推荐, 已先行, e1aaa8adc); B 本主题直接在安装器的取消分支里再查一次已装版本, 插件安装向导一并受益 (改 plugin-center 正在改的文件); C 两处都不改, 只在结果页说明 | P3.6 / P3.8 结果页, 插件安装向导的汇总 | B: 安装器约 10 行与 1 个用例, 需与 plugin-center 会话协调 (A 的修正可保留); C: 撤掉 `reconciled` 约 15 行 | 已决 (2026-11-15 13:40, 维护者选 B): companion-p5-accept 已实施 (宿主 `17b83038c`). plugin-center 此前已把安装器主体移到 `core/plugin/center/batch/PluginBatchInstaller.kt` (114a55ed9), 分支放在其私有 `install` 的取消分支里: 不是 "未确认" 时先读一次已装包, 官方签名且 versionCode 不低于目标即记为已安装, 否则仍为已取消; 插件安装向导与伴生包共用. 判定为纯函数 `PluginInstallSteps.installedDespiteCancel`, `PluginPackageVerifier.readInstalled` 改为 internal; 单测 `PluginInstallStepsTest` 新增 1 个用例. 伴生包应用侧的 `InstallReport.reconciled` 保留 (两处判定一致). 该问题在已发布的 6.8.0 中存在, changelog 6.8.1 fix 10 种语言 (`a3dad4b6d`). 改动位置另记在 `notes/companion/p5-progress.md` |
| Q26 | 输入文件 (瘦身包, 口令文件) 怎样进入宿主的 inbox (T13 的后备方案; P6.1 实测 `adb push` 到 `Android/data/<包名>/files/companion/inbox/` 在 API 30 被拒绝, API 31 起要先 `info`) | A 两条路线: 设备的 `content` 工具有 `write` 命令时 (API 30 / 35 有, API 24 没有) 经 provider 写入宿主私有的 `noBackupFilesDir/companion/inbox` (`adb exec-in "head -c <字节数> | content write ..."`, 连接保持到 `info.inboxFiles` 列出完整文件), 否则 `info` 之后 `adb push` 到外部 inbox (推荐, 已先行); B 改用共享存储 `/sdcard/Download/aj6-companion/` (宿主需要 "所有文件访问", 口令文件在写入到读取之间对其他有存储权限的应用可见); C 只用 `content write` (放弃没有 write 命令的 API 24 - 29 的部分或全部) | T13, P6.2 / P6.5, P7.5 `deploy` 的写入步骤 | B: 宿主约 30 行与契约第 4 节, 口令文件的暴露另议; C: 删外部 inbox 约 20 行, 命令行少一个分支 | 已决 (2026-11-16 13:45, 维护者选 A): 保持现状, companion-p6-host 已实施 (两条写入路线; P7.5 `deploy` 按设备能力选择, T38) |
| Q27 | 无人值守 `apply` 省略 `categories` 时导入哪些设置分类 | A 与设备内导入向导相同的默认勾选 (不含 `credentials`, `other`, `developer` 等默认不勾的分类), 给了口令文件时另加能打开的加密部分; 归档中有而未选的列在结果的 `leftOut` / `leftOutPlugins`, 客户端可用 `categories` 明确列出 (推荐, 已先行); B 归档里的全部分类 (导出时已由用户勾选; 含 `developer` 与 `other` 的内部状态), 加密部分仍需口令文件 | T34, P6.3, P7.5 是否提供 `--categories` | B: 宿主约 5 行与 1 个设备检查断言, 契约第 5.2 节 | 已决 (2026-11-16 13:45, 维护者选 A): 保持现状, companion-p6-host 已实施 (省略 `categories` 时用导入向导的默认勾选, T34) |
| Q22 | 设备上另有应用登记为 APK 安装器时 (XQ-AT72 的小黑屋 `web1n.stopapp`), 无特权安装每个插件之前系统先弹一次安装器选择 (3 个插件多 3 次点按; P5.2 发现). 原因: `core/plugin/installer/PackageInstallRouter.kt` 的 `launchSystemInstaller` 发出的 `ACTION_VIEW` 没有指定包名; 插件安装向导, 插件中心的本地安装与伴生包共用它 | A 发出前找到系统自带的安装器 (能处理该意图且为系统应用) 并指定包名, 找不到时照旧弹选择 (推荐; 宿主约 15 行与 1 个用例, 需在 XQ-AT72 复测); B 改用 `PackageInstaller` 会话安装, 由系统直接弹确认 (改动整条无特权安装链路, 与插件中心的安装器结构一起改); C 不改, 只在文档里说明 (文档站 "伴生包" 页的点按次数一节已写) | P3.5 / P3.7 的无特权安装, 插件安装向导, 插件中心的本地安装, 附录 A 的点按次数 | A: 宿主约 15 行; B: 约 200 行, 需与 plugin-center 协调; C: 无 | 已决 (2026-11-16 13:45, 维护者选 A): companion-host-fixes 已实施 (宿主 `7a5929ce9`): `launchSystemInstaller` 发出前查询能处理该意图的活动, 系统应用中只有一个时用 `setPackage` 指定它 (有多个时取其中唯一持有 `INSTALL_PACKAGES` 的), 否则照旧由系统选择 (纯函数 `PackageInstallRouter.SystemInstaller.pick`, 单测 `PackageInstallRouterSystemInstallerTest`); 宿主所有不经 3-Setup Installer 的安装都经过它 (插件安装向导, 插件中心, 文件管理器, APK 信息, 打包后安装, 版本更新, 伴生包). D16 四台真机的系统安装器都唯一 (`tools/companion/device_installer_check.py candidates`); XQ-AT72 复测 3 / 3 直接进入 `com.google.android.packageinstaller` (文件页 APK, 插件安装向导, 伴生包; 证据 `docs/companion/evidence/host-fixes-2026-11-16.md`). 该现象在 6.8.0 中存在, changelog 6.8.1 fix 10 种语言 (`49d692181`) |
| Q23 | 3-Adapt A11y 等提供无障碍服务的插件经伴生包安装后, 在 Android 13 起的多数设备上 "由受限设置控制": HyperOS 系统安装器, 以及经 Shizuku 的 3-Setup Installer (安装来源记为 `packageSource=3` 本地文件, 平板与 Redmi 实测) 都受限, 只有 ColorOS 系统安装器 (`packageSource=0`) 不受限; 用户要先在应用信息页的菜单中 "允许受限设置" 才能开启服务 (P5.2 发现) | A 保持现状, 文档站 "伴生包" 页写明原因与解除方法 (推荐, 已先行: `api/companionPack.md` "无障碍插件与受限设置" 一节); B 另在结果页的权限部分, 对处于受限状态的无障碍插件给出说明与 "打开应用信息" 入口 (宿主约 40 行, 文案 11 种语言, 真机复测); C 3-Setup Installer 静默安装时把安装来源设为应用商店 (`SessionParams.setPackageSource`, API 33+), 受限设置不再生效 (改插件仓库并发版, 未实测; 把来源报为商店等于绕开系统的这道防护, 不推荐) | P3.8 结果页, 文档站 "伴生包" 页, 3-Setup Installer | B: 宿主约 40 行与 11 种语言; C: 插件约 5 行与一次发版 | 已决 (2026-11-16 13:45, 维护者选 B, 非推荐项): companion-host-fixes 已实施 (宿主 `5e741b65a`): 结果页权限部分列出本次装上或更新, 无障碍服务未开且安装来源为本地 / 下载文件的插件 (判断见 T40), 每个附 "去应用信息", 下方一行解除方法与 "打开无障碍设置", 从系统页面返回后重算; 文案 2 条 x 11 种语言 (按钮复用已有文案), 单测 `CompanionRestrictedA11yTest`; `CompanionApplyResult` 与无人值守结果 JSON 不变 (无人值守入口不装插件, 命令行经 adb 安装的插件不受限, 不登记待决). 平板 968e9f18 复测: 经伴生包静默装回 3-Adapt A11y 后结果页显示该项与两个入口, 维护者按入口完成 "允许受限设置" (appop 变为 allow); 开启服务另被 HyperOS 安全中心拦截 (Q34). 文档站 "无障碍插件与受限设置" 一节保留, 待补结果页入口 (`notes/companion/host-fixes-progress.md` 的 "文档站待改") |
| Q24 | 伴生包页面底部按钮的配色: 沿用宿主对话框的 `dialog_button_attraction` (主操作) 与 `dialog_button_default`, 不跟随主题色; 维护者验收时指出开关未跟随主题色 (已按 T29 改), 按钮是否也改未答复 | A 保持现状, 与宿主其他对话框的按钮一致 (推荐, 现状即 A); B 伴生包页面的按钮改用主题色 (与宿主其他对话框不一致) | P3b / P3c 的概览, 选择, 确认, 运行与结果页 | B: 宿主约 5 行, 真机看一眼 | 已决 (2026-11-16 13:47, 维护者选 A): 保持现状, 底部按钮沿用宿主对话框的配色 |
| Q34 | HyperOS (小米平板 968e9f18, Android 15) 上, 经伴生包装上的 3-Adapt A11y 在 "允许受限设置" 之后 (appop 已为 allow) 开启无障碍服务仍被系统安全中心拦下: `com.miui.securitycenter/...SpecialPermissionInterceptActivity` 倒计时确认后开关仍关闭; adb 写入 `enabled_accessibility_services` 2 - 4 s 内被撤回, 改为 adb 安装 (来源 1) 后同样被撤回; 同机另两个插件的服务 (来源 1) 能保持开启. 结果页的受限提示因服务未开而保留, 其解除方法对该机不够 (companion-host-fixes 复测 Q23 时发现) | A 宿主不改, 文档站 "无障碍插件与受限设置" 一节写明 HyperOS 安全中心可能另行拦截 (与受限设置无关) (推荐, 已先行: 宿主现状, 文档站内容记在 `notes/companion/host-fixes-progress.md` 的 "文档站待改"); B 结果页在 HyperOS / MIUI 上另加一行说明安全中心可能拦截 (宿主约 10 行, 1 条文案 x 11 种语言); C 另做一次真机调查 (安全中心的拦截条件与设置项), 有结论后再定文档与结果页 | Q23 B 的结果页, 文档站 "伴生包" 页, P8.1 真机矩阵 | B: 宿主约 10 行与 11 种语言; C: 一次真机调查 | 已决 (2026-11-16 16:30, 维护者选 A): 宿主不改; 文档站 "无障碍插件与受限设置" 一节已写 (HyperOS 上允许受限设置之后开启插件的无障碍服务仍可能被安全中心拦下, 倒计时确认后开关仍关闭, 与受限设置无关, 结果页那一项不会消失; 文档站 `b4d94f4` / `d30012f`, 离线文档 `80c9fb7` / `c75cb9d`, companion-p8-accept) |
| Q37 | P9.1 / P9.2 (`build` 命令与库接口) 与 P8 的先后与版本归属: 两者只依赖 P7b, 可与 P8 并行, 但都改命令行仓库 | A P8 之后再做, `build` 进 1.1.0 (推荐); B 并行, `build` 并入 1.0.0 首发; C 并行, 仍分两个版本, `build` 的提交排在 P8 之后 | 批次 7 / 8 的卡片, 命令行 1.0.0 的范围与发布点 | B: 1.0.0 推迟到 `build` 完成, README 与 changelog 重写; C: 只调整提交顺序 | 已决 (2026-11-16 16:30, 维护者选 A): 批次 7 只有 P8; 命令行版本保持 1.0.0, 不加 `build`, P8 在命令行仓库的最后一个提交 `7be6cde` 即 1.0.0 的发布点; P9.1 / P9.2 在 P8 之后做, 进 1.1.0 |
| Q38 | 无人值守 `apply` 的 `categories` (命令行 `--categories`) 只筛设置分类, 包内的插件设置仍按导入向导的默认勾选导入 (`CompanionUnattendedSteps.select`; 给了口令文件时另加能打开的), 只想导入部分分类时也会导入插件设置 (P8.1 发现) | A 保持现状, 契约与文档站写明 (推荐, 已先行: 契约第 5.2 节 `categories` 一行, 文档站 `b4d94f4` 的选项表); B 契约加 extra `plugins` (逗号分隔的包名, 空串表示不导入插件设置; v1 之内只增), 命令行加对应选项 (例如 `--plugin-settings <包名>` / `--no-plugin-settings`); C 给了 `categories` 时不导入插件设置, 除非另行列出 (改变已定稿的含义, 要升契约 v2 或另议) | 契约第 5.2 节, 命令行 `deploy` 的选项与 README, 文档站 "从电脑部署" | B: 宿主约 15 行与单测, 命令行约 20 行与 10 种语言 README, 可并入 P9.2; C: 宿主约 5 行, 契约升版 | 已决 (2026-11-16 19:00, 维护者选 B), 由 companion-p9-build 实施: 宿主 `37c92fcc9` (`apply` 的 extra `plugins`, 逗号分隔的包名, 空串表示不导入插件设置, 需与 `sections` 中的 `settings` 同用; 包里没有或口令打不开的列在结果的 `settings.ignoredPlugins`; `info` 的 `features` 列出 `plugins` (T44); 契约第 1, 5.1, 5.2, 6, 7, 9, 10 节; `CompanionUnattendedSelection.kt` 与单测; 设备脚本 `device_unattended_check.py` 的 `deploy --plugins` 与两个新的拒绝项, 模拟器 API 35 通过), 命令行 `672c9d2` / `788ef49` (`deploy --plugin-settings <名称>` / `--no-plugin-settings`, 互斥; 库选项 `pluginSettings`; 10 种语言 README 与 changelog; 端到端 31 项通过), 文档站 `f435188` / `373d26d` / `b4a5ad5` ("从电脑部署" 的选项表), 离线文档 `43ecf81`; 宿主 changelog 6.8.1 的无人值守条目不列导入选项, 未改 |
| Q39 | VSCode 扩展的伴生包命令 (P9.3 - P9.5) 与 3-probe 的扩展 1.2.0 收尾改同一批文件 (`package.json`, `extension.ts`, l10n, README 与 changelog 的 JSON), 先后与版本归属 | A 等 1.2.0 收尾后做, 进 1.3.0 (推荐); B 现在在隔离克隆里做, 1.2.0 打包后带回, 进 1.3.0; C 并入 1.2.0 | 批次 9 的卡片, 扩展的版本号与 changelog | B: 带回时要按 1.2.0 的最终文件重做冲突的 hunk; C: 1.2.0 推迟, changelog 合并重写 | 已决 (2026-11-16 20:35, 维护者选 A): companion-p9-vscode 在 3-probe 的 probe-vscode-rel 完成后开工, 起点扩展 `4f59284` (1.2.0), 版本 1.3.0 (`150f699` / `05e7e9a`) |
| Q40 | P9.6 的 jetbrains 看板登记怎么做 | A 批次 9 完成后由调度会话只在 jetbrains 看板的待决事项区追加一行, 指向 `docs/companion/ide-integration.md` (推荐); B 写进 jetbrains 的笔记目录; C 不登记 | jetbrains 主题的看板与卡片 | 只改登记的位置 | 已决 (2026-11-16 20:35, 维护者选 A): 子会话不写其他主题的看板, `ide-integration.md` 第 4 节写明对接点, 登记由调度会话完成 |
| Q41 | VSCode 扩展怎样引入库 1.1.0: 库只有 ES 模块且要求 Node.js >= 22, 扩展是 CommonJS bundle, `engines.vscode` 为 `^1.75.0`; 实测 VS Code 1.75 - 1.81 (Node.js 16) 没有全局 `fetch`, 读索引与制作都失败, 1.82 (Node.js 18.15) 起全部通过 (companion-p9-vscode 第 0 步, 见证据) | A 打进 bundle, `engines` 不变, 1.75 起可装: 1.75 - 1.81 上检查与不联网的部署照常, 制作与联网部署提示需要 1.82 (推荐); B 打进 bundle, 另加 `fetch` 兼容层, 1.75 起全部可用; C 打进 bundle, `engines` 改为 `^1.82.0`; D 不打包, 子进程运行用户自装的命令行 (要 Node.js 22) | 扩展的 `engines`, bundle 与 vsix 体积, 旧版 VS Code 用户 | B: 兼容层约 100 行与测试, 只为 1.75 - 1.81 上的制作; C: 只改 `engines` 与 README, 1.75 - 1.81 的用户停在 1.2.0; D: 改为解析 `--json`, 没有按设备的进度, 用户要装 Node.js 22 | 已决 (2026-11-16 晚, companion-p9-vscode 第 0 步之后, 维护者选 A): T47; 1.82.0 与 1.75.0 的隔离 VS Code 实测与设计相符 (证据 `P9-vscode-2026-11-16.md`) |

维护者待办 (操作类, 不出题):

- 建 GitHub 仓库 `AutoJs6-Companion-CLI` (公开), 按命令行 `docs/release-checklist.md` 依次发布 npm 1.0.0 (发布点 `7be6cde`) 与 1.1.0 (发布点 `788ef49`), 打标签并推送.
- P9.5 之后 VSCode 扩展的上架: 先把命令行 1.1.0 发布到 npm, 再把扩展 `package.json` 的 `"autojs6-companion": "file:../AutoJs6-Companion-CLI"` 改为 `"^1.1.0"`, 重新 `npm install` 与 `npm run package` 后上架 1.3.0 (vsix 本地已有, 见 P9.5).
- 验收阶段在真机上点按系统安装确认, 权限授权与 Shizuku / Root 授权 (P10.1 已完成: OnePlus 3 次 "安装", 两台真机 "撤销上次导入").
- 推送 (P10.2 的未推送清单, 见第三期收口结论): 宿主, 文档站, 离线文档, VSCode 扩展; 命令行仓库建好后推送 `master`.
- 2026-11-17 01:09 - 01:14 命令行与扩展的工作区里已有上述发布步骤的未提交改动 (命令行 1.1.0 与扩展 1.3.0 的 `released_date` 改为 2026/11/17, 命令行 README 的安装说明改为从 npm 安装, 扩展依赖改为 `^1.1.0`), 不是 companion-p10-close 所改; 发布与提交以维护者的实际操作为准.

编号到此为止: 主题已收口 (2026-11-17), companion-p10-close 未用 Q42 / T49; 以后的新问题另立主题或新一期, 从 Q42 / T49 起. 此前 (companion-p9-vscode 用了 Q41 与 T47 / T48, Q39 / Q40 是调度会话为批次 9 登记的拍板项; companion-p9-build 用了 T44 - T46, 未登记新待决; Q37 是调度会话为批次 7 登记的拍板项; companion-p8-accept 用了 Q38 与 T43; Q30 - Q33 为 companion-p7b-deploy 预留, 未用; companion-host-fixes 用了 Q34 与 T40, 预留的 Q35 / Q36 与 T41 / T42 未用; 此前批次 4 预留的 Q25 未用, Q28 / Q29 为 companion-p6-host 预留).

第四期 (2026-11-27 立项, 两轮选择题, 明细在 brief.md 第 4 节; 立项会话 local_245329c9):

- 已决 (2026-11-27 00:41, 维护者选: stdout 按行 JSON, 推荐项) Q42 命令行 1.2.0 机器可读进度的通道 | 选项: A 新选项 `--events`, stdout 每个事件一行 JSON, 首行 start, 末行结果, stderr 照旧 (推荐) / B 事件按行写到 stderr 取代英文行 / C 写到文件 | 影响: P11.2, T49, jetbrains P10.2 | 改选返工: 发布前改只动 `src/cli/` 约 60 行与文档; 发布后受 T46 约束
- 已决 (2026-11-27 00:41, 维护者选: 另加英语说明与图标地址, 非推荐项, 不要建议改回) Q43 `plugins` 子命令的字段 | 选项: A 与 VSCode 扩展一致 (短名, 包名, 标题, 版本, 所需宿主版本, ABI 与大小, 退役名) (推荐) / B 另加 `description` (英语) 与 `iconUrl` / C 另加全部语言的说明 | 影响: P11.1, T50, jetbrains P10.1 | 改选返工: B -> A 删两个字段约 20 行; B -> C 约多 10 行
- 已决 (2026-11-27 00:41, 维护者选: 再加安全取消, 非推荐项, 不要建议改回) Q44 1.2.0 的范围 | 选项: A 两项只增改动加 `--offline` 小修 (推荐) / B 只做两项 / C 再加安全取消 (deploy 流水线约 100 - 150 行, 端到端多一轮, IDE 两端的取消要跟着改) | 影响: P11.3, P11.4, P12, T51 | 改选返工: 未开工, 改选只删条目
- 已决 (2026-11-27 00:43, 维护者选: Ctrl+C 加 stdin 一行, 推荐项) Q45 子进程调用方怎样请求取消 | 选项: A 终端 Ctrl+C, 带 `--events` 时另从 stdin 读一行 `cancel`, 库里是 AbortSignal (推荐) / B 只做 Ctrl+C 与库接口 / C 取消文件 | 影响: P11.3, T51 | 改选返工: 发布前约 40 行
- 已决 (2026-11-27 00:43, 维护者选: 等它结束, 推荐项) Q46 取消时已交给 AutoJs6 的无人值守任务 | 选项: A 等到结束, 取消只拦未开始的步骤, 不改宿主 (推荐) / B 不等立即返回 / C 宿主契约加取消方法 | 影响: P11.3, T51 | 改选返工: C 要另加一张宿主卡片
- 已决 (2026-11-27 00:43, 维护者选: 本期跟进, 推荐项) Q47 VSCode 扩展是否本期跟进安全取消 | 选项: A 命令行发布到 npm 后的第二张卡片 (推荐) / B 本期不动扩展 / C 只登记 | 影响: P12, T53 | 改选返工: 未开工
- 待确认 (companion-p12-vscode 2026-11-27 按推荐先行) Q48 VSCode 扩展这一版的版本号 (1.3.0 已于 2026-11-17 上架, 之后同一仓库只有 3-probe / jetbrains 的文档提交, 没有排定的版本) | 选项: A 1.4.0, 新增用户可见的行为 (安全取消) 按次版本号 (推荐, 已先行) / B 1.3.1 | 影响: P12.2 (`package.json`, 十种语言的发行历史, vsix 文件名) | 改选返工: 改 `package.json` 与十种语言 `.changelog` 的版本号, 重新生成与打包, 约 10 分钟
- 待确认 (companion-p12-vscode 2026-11-27 按推荐先行) Q49 1.3.0 上架之后才加进发行历史 v1.3.0 的 5 条 (数据断点, 配对等待提示, "了解更多", 协议文档的客户端身份与脚本生命周期, 来自 3-probe / jetbrains 主题) 放在哪一版 | 选项: A 移到 v1.4.0, 已上架的 1.3.0 不含这些改动 (推荐, 已先行) / B 留在 v1.3.0 | 影响: P12.2 | 改选返工: 十种语言移回 v1.3.0 并重新生成, 约 10 分钟

第四期的编号: 本期用到 Q49 与 T54 (companion-p12-vscode 用了 Q48 / Q49 与 T54); 以后的新问题从 Q50 / T55 起.

维护者待办 (第四期): 命令行 1.2.0 的 npm 发布, 推送与标签已完成 (`v1.2.0` = `ace9760`); jetbrains 的 P10 卡片由 jetbrains 调度会话发出. 剩下:

- VSCode 扩展 1.4.0 上架: vsix 已在扩展仓库根目录 (`autojs6-vscode-ext-1.4.0.vsix`, sha256 见 P12.2); 上架当天把 `.changelog/lang_*.json` 里 v1.4.0 的 `released_date` (暂为 2026/11/27) 改为实际日期, 运行 `python .python/generate_markdown.py` 重新生成后提交, 日期变了要重新 `npm run package`. 确认 Q48 / Q49.
- 推送: 宿主 (`docs/companion/` 第四期 8 笔, 连同第三期), 文档站 (第四期 3 笔), 离线文档 (`19918ef` 带入的 "伴生包" 页), VSCode 扩展 (第四期 3 笔, 连同此前未推送的 1.3.0 提交); 明细见第四期收口.

## 附录 D 设备矩阵与验收清单 (D16)

| 设备 | 系统 | 用途 |
| --- | --- | --- |
| 模拟器 API 24 | AOSP | 最低版本: 存储权限模型, 文件关联, adb 入口可达性, GitHub 下载的证书问题 |
| 模拟器 API 35 | AOSP | 最新版本: 所有文件访问, 受限设置, 16 KB 不涉及 |
| Redmi 22120RN86C | MIUI, API 33 | adb 安装的 "USB 安装" 确认, MIUI 文件管理器的打开方式 |
| 小米平板 968e9f18 | HyperOS | 后台限制, 平板布局 |
| OnePlus OPD2413 | ColorOS 15 | 自动启动与后台绑定限制, 安装验证, 插件设置导入的唤醒 |
| Sony XQ-AT72 | 接近 AOSP | 基准真机; debug 宿主的慢路径 |

一期清单 (P5.2):

- 一期-1 导出: 3 个内嵌 + 1 个仅清单 + 设置 (含一个带密钥的插件, 设口令) + 权限 + 1 个项目文件夹, `pack_inspect.py` 通过.
- 一期-2 "用 AutoJs6 打开": 系统文件应用与该 ROM 自带的文件管理器各试一次.
- 一期-3 首次启动扫描: 清除数据后放到下载目录, 出现提示; 关掉后不再提示.
- 一期-4 设置页入口选文件.
- 一期-5 无特权应用: 记录系统确认次数等于待装插件数, 结果页正确.
- 一期-6 有特权应用 (3-Setup Installer + Shizuku 或 Root): 静默装完.
- 一期-7 "改用最新版" 开关: 包内旧版的插件被换成索引最新版.
- 一期-8 重复应用: 全部显示为跳过; 中途取消后续做.
- 一期-9 同名文件的 跳过 / 覆盖, 回收站里有旧文件.
- 一期-10 口令: 输入正确口令后凭据与带密钥的插件设置导入; 不输入时跳过并列出; "撤销上次导入" 可用.

二期清单 (P8.1):

- 二期-1 全新设备 (未装宿主) 一条命令部署, 记录设备上的点按次数.
- 二期-2 已装宿主与部分插件的设备: 跳过与不降级.
- 二期-3 权限预授逐项结果与设备上的实际状态一致.
- 二期-4 口令经隐藏输入; logcat 与结果里没有口令.
- 二期-5 `--latest`, 仅清单与 ABI 不符时的下载.
- 二期-6 两台设备同时部署, 汇总表正确; 一台失败时退出码非零.
- 二期-7 设备上的普通应用调用无人值守入口被拒绝.
- 二期-8 无人值守完成后在设备上 "撤销上次导入".

## 附录 E 证据等级

- E1 JVM 单测或命令行单测 (类名 / 文件名与用例数).
- E2 仪器测试或设备检查脚本在模拟器上的 PASS 输出.
- E3 真机上的检查脚本输出或人工清单 (设备型号, API, 日期), 写入 `docs/companion/evidence/`.
- 条目的验收标准写明需要哪一级; 未写明时, 纯逻辑条目为 E1, 界面与流程条目为 E2, 验收条目为 E3.

## 附录 F 文件地图 (计划, 阶段完成后回填实际路径)

| 内容 | 路径 |
| --- | --- |
| 清单, 读取, 写入, 计划 (纯逻辑) | `app/src/main/java/org/autojs/autojs/core/companion/` (P1 已建: `CompanionPack.kt` 结构, 条目名, 上限, 错误码 `CompanionPackException`, 进度 `CompanionPackProgress`; `CompanionPackManifest.kt`; `CompanionPackReader.kt`; `CompanionPackWriter.kt`; `CompanionPackPlanner.kt`; `CompanionPlan.kt`; P3c 已建: `CompanionApplyEngine.kt` 应用顺序 (T8) 与续做, `CompanionApplyResult.kt` 分区结果, `CompanionFileWriter.kt` 文件写入与回收站 (R6, D13), `CompanionRetiredPackages.kt` 已退役包名快照) |
| 导出与应用向导, 入口活动 | `app/src/main/java/org/autojs/autojs/ui/companion/` (P2 已建 `export/`: `CompanionPackExportWizard.kt` 向导, `CompanionPackExportFragment.kt` 承载与宿主接口, `CompanionPackExportState.kt` 状态, `CompanionExportSources.kt` 设备事实, `CompanionPackExporter.kt` 待写内容与写出, `CompanionPackExportViews.kt` 行与键值块; 采集与文件选择在 `core/companion/CompanionPluginCollector.kt`, `CompanionPermissionCollector.kt`, `CompanionFileSelection.kt`; 布局 `dialog_companion_export_page.xml`, `dialog_companion_export_form.xml`, `item_companion_export_row.xml`, 文案 `strings_companion_export.xml`; 设置页入口在 `ui/settings/transfer/SettingsTransferFragment.kt`; P3b 已建 `apply/`: `CompanionPackOpenActivity.kt` "用 AutoJs6 打开" 的入口, `CompanionPackApplyActivity.kt` 概览页与失败页, `CompanionPackApplyModel.kt` 读取与第一遍校验, `CompanionPackSource.kt` 来源, `CompanionPackOverview.kt` 概览数据, `CompanionPackFailure.kt` 失败类别, `CompanionPackViews.kt` 页面构件, `CompanionPackScanner.kt` 扫描, `CompanionPackDiscovery.kt` 发现与 "不再提示"; 布局 `activity_companion_pack_apply.xml`, 图标 `ic_companion_pack*.xml`, 文案 `strings_companion_pack_apply.xml`; 向导链在 `ui/wizard/SetupWizards.kt`, 状态键在 `core/pref/keys/MiscStateKeys.kt`; P3c 已建 `apply/` 的 `CompanionApplyFlowModel.kt` 页面状态与运行, `CompanionApplyScreens.kt` 选择 / 确认 / 运行 / 结果页, `CompanionApplyChoices.kt` 选择 (以文本存入实例状态), `CompanionApplyFacts.kt` 设备事实与安装能力, `CompanionApplyAndroidSteps.kt` 引擎各步骤的 Android 实现) |
| 无人值守 provider 与执行器 | P6 已建: provider `app/src/main/java/org/autojs/autojs/external/companion/CompanionPackProvider.kt` (清单只在 app 风味: `app/src/app/AndroidManifest.xml`, `app/src/appTarget37/AndroidManifest.xml`, T32); 执行器 `core/companion/unattended/`: `CompanionUnattendedContract.kt` 常量, 结果码, 参数校验, ASCII JSON; `CompanionUnattended.kt` 四个方法, inbox 与任务运行; `CompanionUnattendedSteps.kt` 引擎步骤的无界面实现; `CompanionUnattendedTasks.kt` 任务记录; `CompanionUnattendedReport.kt` 结果 JSON; Q38 B 增: `CompanionUnattendedSelection.kt` 按 extra `plugins` 选择插件设置 |
| 单测 | `app/src/test/java/org/autojs/autojs/core/companion/` (P1 已建: `CompanionPackTestKit`, `CompanionPackManifestTest`, `CompanionPackReaderTest`, `CompanionPackWriterTest`, `CompanionPackHeapTest`, `CompanionPackPlannerTest`, `CompanionPackSamplesTest`; P2 已建: `CompanionPluginCollectorTest`, `CompanionPermissionCollectorTest`, `CompanionFileSelectionTest`), `app/src/test/java/org/autojs/autojs/ui/companion/export/` (P2: `CompanionPackExportStateTest`, `CompanionPackExporterTest`, `CompanionExportMessagesTest`); 设备测试 `app/src/androidTest/java/org/autojs/autojs/ui/companion/export/CompanionPackExportWizardDeviceTest.kt` (P2.4 / P2.5), `app/src/androidTest/java/org/autojs/autojs/ui/companion/apply/CompanionPackDeviceTest.kt` (P5.1: 设备上导出样本包, 不经系统确认的完整应用流程); `app/src/test/java/org/autojs/autojs/ui/companion/apply/` (P3b: `CompanionPackOverviewTest`, `CompanionPackScannerTest`, `CompanionPackApplyStringsTest`); P3c 已建: `core/companion/CompanionApplyEngineTest`, `core/companion/CompanionFileWriterTest`, `app/AppOpsTest` (Q20); P6 已建: `core/companion/unattended/` 的 `CompanionUnattendedContractTest`, `CompanionUnattendedTasksTest`, `CompanionUnattendedReportTest`; Q38 B 增: `CompanionUnattendedSelectionTest` |
| 格式规范, 证据 | `docs/companion/pack-format-v1.md` (P1.1 已建), `docs/companion/evidence/` (P5: `P5-devices-2026-11-16.md`; P6: `P6-2026-11-16.md`; Q22 / Q23: `host-fixes-2026-11-16.md`; P8: `P8-devices-2026-11-16.md`; P9.1 / P9.2 / Q38 B: `P9-build-2026-11-16.md`; P9.3 - P9.5: `P9-vscode-2026-11-16.md`; P10.1: `P10-regression-2026-11-17.md`; P12.1 / P12.2: `P12-vscode-2026-11-27.md`; P11 的证据在命令行仓库 `docs/evidence/e2e-2026-11-26-api35-24-cancel.md`) |
| 用户文档 | 文档站 `D:/idea-projects/AutoJs6-Documentation/api/companionPack.md` ("伴生包", P5.3 已建; 侧栏 `sidebar.md`, 目录 `toc.md`; P7.8 / P8 "从电脑部署", P9.1 "在电脑上制作", P10.2 "在 VSCode 中使用"), 离线文档 `D:/idea-projects/AutoJs6-Plugin-Offline-Docs` 由生成脚本同步 |
| 无人值守契约 | `docs/dev/companion-unattended-contract-v1.md` (P6.2 已建) |
| 校验工具, 样本, 设备脚本 | `tools/companion/` (P1.5 已建: `pack_inspect.py`, `make_samples.py`, `samples/` 24 个样本与 `expected.json`; P3a 已建: `p3a_device_check.py` 权限预选与本地来源安装的设备检查; P2 已建: `device_export_check.py` 与 `device/export_check.js` 导出的设备检查: 采集的插件, 权限行, 文件夹计数, 写出的包与取消后无残留; P3b 已建: `p3b_device_check.py` 打开入口的匹配, 样本的概览与失败页, 无残留, 以及首次启动的准备与核对; P3c 已建: `p3c_device_check.py` 与 `device/p3c_flow.js` 应用向导的设备检查: 选择页, 重建与进程重建后的选择, 口令, 确认页三种安装能力, 应用与设置摘要比对, 文件的跳过 / 覆盖与回收站, 取消后再次应用; P6 已建: `device_unattended_check.py` 与 `device/unattended_flow.js` 无人值守入口的设备检查: P6.1 三项, 只用 adb 的部署与核对, 撤销, 结果码, 口令关键字检查; P5 已建: `device_pack_check.py` 一期验收的设备检查: 导出并用 `pack_inspect.py` 校验, 清除数据后应用并逐项比对设置分类, 插件设置叶子与文件, 冲突与覆盖, 跨设备口令, 已退役包名快照与索引的核对 `retired --index`; P8 已建: `device_deploy_matrix.py` 命令行部署的设备矩阵: 测前快照与备份, 多台同时 `deploy` 并计数到前台的确认窗口, 逐项核对授予与设备读数, logcat 口令检查, 普通应用调用被拒, 撤销状态, 还原与比较; P9 增: `device_pack_check.py` 的 `use --pack` (用电脑上制作的包代替设备导出的包), `device_unattended_check.py` 的 `deploy --plugins` 与拒绝项 `apply-bad-plugins` / `apply-plugins-without-settings`) |
| 泛化的批量安装器 | `app/src/main/java/org/autojs/autojs/core/plugin/center/wizard/PluginInstallWizardInstaller.kt` (现有文件, P3.5 新增入口 `install`; plugin-center 114a55ed9 起它只保留 `start` 与 `install` 两个入口, 主体在 `core/plugin/center/batch/PluginBatchInstaller.kt`, Q21 B 的取消分支在其私有 `install` 中), 同目录 `PluginInstallSource.kt` (来源, 目标, 结果) 与 `PluginInstallSteps.kt` (本地来源的取得与校验, 缓存需求); 官方证书校验在 `core/plugin/center/PluginPackageVerifier.kt`; 单测 `app/src/test/java/org/autojs/autojs/core/plugin/center/wizard/PluginInstallStepsTest.kt` |
| 权限向导预选 | `app/src/main/java/org/autojs/autojs/ui/wizard/permission/PermissionWizardDialog.kt` (P3.4 参数 `preselectedIds`), `ui/wizard/WizardSelectionPolicy.kt` (`preselectionProfile`), `ui/wizard/WizardProfileController.kt` (临时条目的标签) |
| PC 命令行 | `D:/idea-projects/AutoJs6-Companion-CLI/` (新仓库, 本地 `master`, 无远程; P7a 已建: `src/pack/` 读包与校验 (`zip.ts`, `manifest.ts`, `settings-archive.ts`, `inspector.ts`, `writer.ts`), `src/apk/signing.ts`, `src/adb/`, `src/index-client/` (`index-client.ts`, `download.ts`, `abi.ts`), `src/cli/` (`main.ts`, `inspect.ts`, `exit-codes.ts`); P7b 增: `src/apk/manifest.ts`, `src/deploy/` (`entry.ts`, `plan.ts`, `grants.ts`, `inbox.ts`, `retired.ts`, `deploy.ts`, `render.ts`), `src/cli/deploy.ts`, `src/cli/password.ts`, `scripts/e2e.mjs` 与证据 `docs/evidence/`, 发布检查单 `docs/release-checklist.md`, 测试 `test/deploy.test.mjs` 与 `test/helpers/` (假 adb, 带二进制清单的测试 APK), 官方公开证书夹具 `test/fixtures/official-certificate.der`; 测试 `test/*.test.mjs`, 样本副本 `test/fixtures/samples/` (`scripts/sync-samples.mjs`), 录制的 adb 输出 `test/fixtures/adb/`, 联网检查 `scripts/online-check.mjs`; P9 增: `src/build/` (`build.ts`, `render.ts`), `src/cli/build.ts`, 库入口 `src/index.ts`, `src/environment.ts`, `src/events.ts`, `src/version.ts`, 说明 `docs/library.md`, 测试 `test/build.test.mjs`, `test/api.test.mjs`, `test/types/usage.ts`, 导出清单 `test/fixtures/api/exports-1.1.0.json`; P11 增 (1.2.0): `src/plugins/` (`plugins.ts`, `render.ts`), `src/cli/plugins.ts`, `src/cli/events-stream.ts`, 安全取消 `src/cancel.ts` 与 `src/cli/cancel.ts`, 测试 `test/plugins.test.mjs`, 夹具 `test/fixtures/plugins/`, `test/fixtures/index/`, `test/fixtures/api/exports-1.2.0.json`, 证据 `docs/evidence/e2e-2026-11-26-api35-24-cancel.md`; 现有远程 `origin` (GitHub `AutoJs6-Companion-CLI`), 已推送到 `ace9760`, 标签 `v1.2.0`) |
| VSCode 集成 | `D:/idea-projects/AutoJs6-VSCode-Extension/` (P9 已建: `src/companion/` (`library.ts`, `core.ts`, `commands.ts`), `esbuild.mjs` (把库打进 bundle, T47), 单测 `src/test/companion.test.ts` 与样本 `src/test/fixtures/companion/valid-full.aj6pack`, 设备集成测试 `src/itest/companion/` (`runCompanionTest.ts`, `suite/index.ts`); `extension.ts` 的注册, `package.json` 的命令与菜单; P12 增 (1.4.0): `core.ts` 的 `cancelledItems` / `cancelledLines` / `isCancelled`, `commands.ts` 的安全取消 (T54, `cancel()` 与 `onEvent` 供测试), 集成测试场景 `cancel-build` / `cancel-deploy`); IDE 对接说明 `docs/companion/ide-integration.md` (P9.6, P12.2 同步) |

## 附录 G 无人值守契约草案与权限预授对照 (P6.2 / P8.2 定稿)

契约已定稿 (P6.2, 2026-11-16): `docs/dev/companion-unattended-contract-v1.md`, 以它为准. 要点: 授权名 `<宿主包名>.companion`, 仅 shell / root 可调用; 应答是 Bundle 的单个键 `json` (T26); `info` (契约版本, 宿主版本, 两个 inbox 与其中已完整的文件, 运行中的任务; `features` 列出 v1 之后加入的能力, 现为 `plugins`, T44), `apply` (inbox 中的包文件名; extras `sections`, `categories`, `filePolicy`, `passwordFile`, `plugins` (Q38 B, 要导入设置的插件包名, 空串为不导入), 都是字符串; 返回任务 id 或 `BUSY` / `NOT_FOUND` / `INVALID_PACK` / `BAD_ARGUMENT` / 口令文件的结果码), `status` (任务 id 可省略; `wait` 长轮询至多 30 s; 任务记录含逐项结果, 不含设置值), `cancel` (是否已请求取消). 输入文件经 `content write` 写入私有 inbox 或经 `adb push` 写入外部 inbox (T13, Q26).

PC 端调用形式: `adb shell content call --uri content://<授权名> --method <方法> [--arg <值>] [--extra 键:s:值]`.

权限: 无人值守入口只读取权限状态 (逐项 before / after / missing), 不弹任何界面; 无障碍服务在宿主自己能开时开启. 预授由 PC 按下表经 adb 完成 (T17); `tools/companion/device_unattended_check.py` 的 `GRANTS` 是下表的一个实现, 模拟器 API 24 / 30 / 35 上 `all_files_access` 与 `post_notifications` 等已用于 P6.5.

权限预授对照 (P8.2 实测定稿, 2026-11-16; 逐设备的表格在契约第 9.1 节, 证据 `docs/companion/evidence/P8-devices-2026-11-16.md`; `<pkg>` 为宿主包名):

| 权限向导条目 | 命令 | 实测 (API 24 / 25 / 31 / 33 / 35, MIUI 14, HyperOS 2, ColorOS 15) |
| --- | --- | --- |
| `post_notifications` | `pm grant <pkg> android.permission.POST_NOTIFICATIONS` (API 33 起) | API 33 起生效; 更低不需要 |
| `all_files_access` | `appops set <pkg> MANAGE_EXTERNAL_STORAGE allow` (API 30 起); 更低版本 `pm grant` 读写存储权限 | 全部生效 |
| `ignore_battery_optimizations` | `dumpsys deviceidle whitelist +<pkg>` | 全部生效 |
| `display_over_other_apps` | `appops set <pkg> SYSTEM_ALERT_WINDOW allow` | 全部生效 |
| `usage_stats` | `appops set <pkg> GET_USAGE_STATS allow` | 全部生效 |
| `write_system_settings` | `appops set <pkg> WRITE_SETTINGS allow` | 全部生效 |
| `write_secure_settings` | `pm grant <pkg> android.permission.WRITE_SECURE_SETTINGS` | 全部生效 |
| `project_media` | `appops set <pkg> PROJECT_MEDIA allow` | 全部生效 |
| `notification_access` | `cmd notification allow_listener <组件>` (API 27 起) | API 31 起的设备生效; API 24 / 25 没有该命令, 列为 "需在设备上操作" |
| 无障碍服务 | `settings put secure enabled_accessibility_services` (在已有值末尾加宿主的服务) 与 `accessibility_enabled 1` | 全部生效, 10 s 后仍开启, HyperOS 与 ColorOS 上几分钟后仍开启 |
| `xiaomi_background_popup`, `vivo_background_popup`, `shizuku`, `local_network` | 没有可靠的 adb 途径, 列为 "需在设备上操作" | 同左 |

"生效" 指授予后设备读数与宿主自己的读取都为已授予. 没有授予后被撤回或读数不一致的条目, 命令行没有条目改为提示.
