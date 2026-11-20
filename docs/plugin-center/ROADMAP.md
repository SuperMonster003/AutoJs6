# 插件中心体验提升路线图 (plugin-center)

- 立项: 2026-11-14, 立项会话 local_88f5d4a6-2f6e-4fd2-b7ab-fbd95b00da73
- 看板: `D:/idea-projects/.claude/boards/plugin-center.md`; 调研笔记: `D:/idea-projects/.claude/boards/notes/plugin-center/` (brief.md, research-01 / 02 / 03)
- 目标版本: 6.8.1 (基线 `master@dc5c4010b0`, `VERSION_BUILD=6640`)
- 完成: 2026-11-16, P1 - P7 共 36 / 36 条 (收口 pc-p7-closing); Q40 已决 (2026-11-16 17:10, 维护者选 A 保持现状, 无改动), 没有遗留的待决; 提交均只在本地, 未推送清单见看板
- 第二期: 2026-11-16 立项 (立项会话 local_46030312-3364-425b-94bf-623be54eb80f), 下载机制推广, 行重新设计, 多列, P8 - P14 共 36 条, 见第 6 节; 调研笔记 research-04 / 05 / 06 / 07, 选择题原文在笔记 brief.md "第二期" 各节; 目标版本仍为 6.8.1
- 第二期完成: 2026-11-18, P8 - P14 共 36 / 36 条 (收口 pc2-p14-closing); 收口走查新登记的 Q92 (手机固定多列时单元格内容被挤压) 已于 2026-11-18 拍板并实施 (pc2-q92-narrow-cells, T49, Q93 - Q95), 第二期的待决均已拍板; 提交均只在本地, 未推送清单见看板
- 路径缩写: `J/` = `app/src/main/java/org/autojs/autojs/`, `C/` = `J/core/plugin/center/`

核心目标一句话: 在插件中心装一个插件, 下载过的安装包不再重复下载 (校验后复用, 中断可续传), 下载不再锁住页面, 点一次 "安装" 就能装完; 更新可以一键全部完成, 也可以提前下载好; 85 个插件的列表能按用途筛选, 每一行只显示当前能用的操作.

## 1. 现状与证据

细节与行号见调研笔记, 这里只列结论.

### 1.1 下载与安装 (research-01, research-03)

- 重复下载的原因: `C/PluginInstaller.kt` `downloadOnce` 每次把 `cacheDir/plugin_dl/<URL 文件名>.apk` 截断重写, 不发 `Range`, 不看已有文件; 自动重试 (2 次, 2 s / 5 s) 也从 0 开始 (feedback-680 P1.2 设备证据: 3 次尝试各 676251 B 后失败).
- 下载好的包不复用: 单个安装路径装后留在缓存但下次照样重下; 向导路径在安装尝试后无论成败都删除.
- 下载是 `cancelable(false)` 的模态对话框; 列表入口的协程挂在 Fragment 视图生命周期上, 视图重建即中断.
- 下载后先把包再复制一份到 `cacheDir/from_uri/import-<uuid>/`, 弹 "APK 信息" 确认框, 再交给安装器; 单个安装路径不等待安装结果.
- 校验依据充足: 官方索引 85 个插件, 最新发布 302 个安装包全部带 `sha256`, `size`, `packageName`, `versionCode`, `signerSha256`. 宿主目前只用前四项, `PluginIndexRelease` 没有签名字段.
- 体积: 各插件最大安装包的中位数 30.5 MB, >= 50 MB 35 个, >= 100 MB 5 个, 最大 250 MB (Paddle OCR PP-OCRv4 Server), Node.js Runtime 127 MB.
- 现成能力: `PackageInstallRouter.installAndAwait(uri, packageName, interaction)` 能等到安装结果; 以 content URI 交给安装器插件的包不会被它删除; `PluginPackageVerifier` 九项检查与失败详情框 (复制链接 / 浏览器 / 系统下载管理器) 来自 feedback-680 P1.

### 1.2 列表, 更新与分类 (research-02)

- 每行固定 4 个操作按钮 (卸载 / 更新 / 设置 / 详情), 未安装时 3 个置灰但仍占位.
- 更新只能逐个进行; `PluginIndexSyncWorker` 每 24 小时只刷新索引缓存, 不下载, 不提醒. 没有 "全部更新".
- 分类只存在于安装向导: `C/wizard/PluginInstallWizardCatalog.kt` 内置 56 个官方插件 / 12 个分类 (图像 14, 工具 11, 文件管理 10, 运行时 8, 文本转换 3, 其余各 1-2), 目录不认识的归 OTHERS; featured 条目中 AutoJs4 Runtime, Bundled Libraries, Java Libraries 不在目录里. 列表没有分类维度.
- 向导的批量安装器 `PluginInstallWizardInstaller` 只接受未安装的条目, 并把 "已安装" 直接算成功, 不能直接用于更新.
- 安装后自动启用与 "新安装" 置顶由 `PluginCenterFragment` 的包广播触发, 只在页面处于前台时生效.
- 主页的插件页 (`J/ui/main/plugin/PluginFragment.kt`) 以子 Fragment 承载同一个 `PluginCenterFragment`.

### 1.3 可复用的测试与工具

- JVM 单测 `app/src/test/java/org/autojs/autojs/core/plugin/center/` (约 50 个类, 含 `PluginCenterCacheTest`, `PluginPackageVerifierTest`, `PluginCenterItemSemanticsTest`).
- 设备测试 `PluginCenterActionPositionDeviceTest`, `PluginCenterPresentationDeviceTest`.
- `tools/feedback-680/p1_device_check.py`: `serve` (本机 HTTP 服务, 支持 Range / HEAD, 逐请求 JSON 日志, `/cut/` 中途断开), `point` (改写缓存索引里的 APK 地址), `install-url`. 本主题的工具在 `tools/plugin-center/` 下从它扩展.

### 1.4 关联主题

- feedback-680 (已完成): P1 的自动重试, 失败详情, 三种兜底下载方式, 包校验九项是本主题的起点, 不得回退.
- companion (伴生包, 2026-11-14 立项, `docs/companion/ROADMAP.md` `8670c2c3f8`): 计划就地把 `PluginInstallWizardInstaller` 的来源从 "下载" 泛化为 "下载或包内条目", 并给 `PluginPackageVerifier` 加官方证书比对, 与 P1.3 / P1.6 / P5.1 文件有交集. 约定: 后落地的一方按当时 HEAD 重做自己的改动. 它先落地时, P5.1 在其泛化后的结构上加 "更新" 模式与经下载管理器下载, 不另起一套; 本主题先落地时, P5.1 抽出的批量核心接受 "已在本机的文件" 作为来源, 并在两个看板各留一句供其沿用. 调度会话在分配 P1 与 P5 前看一眼 `.claude/boards/companion.md` 的进度.
- settings: 新设置键按 `docs/settings/ROADMAP.md` 的登记方式加入 `J/core/pref/keys/PluginCenterKeys.kt`.
- 3-cable: 约定给向导目录新增 "硬件" 分类; 分类标签直接读目录, 自动跟随.

## 2. 固定决策 (2026-11-14 维护者拍板, 不再重新讨论)

| 编号 | 决定 | 备注 |
|---|---|---|
| D1 | 范围: 安装包缓存复用, 断点续传, 已下载待安装状态, 后台下载与行内进度, 精简安装步骤, 全部更新, 更新包预下载, 按用途分类, 行内按钮按状态显示 | 第一轮 |
| D2 | 不做: 主页抽屉入口的更新数量角标; 详情改为独立页面 | 第一轮未选 |
| D3 | 保留策略: 超过 7 天没用过的安装包删除; 总量上限 2 GiB, 超出时从最久没用的删起; 装成功或索引出了更新的版本时立即删除对应的包; 未下完的 `.part` 3 天后删除; 插件中心全局设置显示占用并可手动清理 | 非推荐项 (推荐是 1 GB), 维护者自填 "7 days, 2 GiB" |
| D4 | 后台下载只在应用进程内存活: 离开页面, 旋转屏幕继续; 进程被结束则中断, 之后从断点续传. 不加前台服务, 通知与新权限 | 推荐项 |
| D5 | 下载并校验完成后: 插件中心 (含主页插件页) 在前台时自动进入安装, 多个则逐个排队; 不在前台时停在 "已下载", 由用户点 "安装" | 推荐项 |
| D6 | 分类呈现: 列表上方一行可横向滑动的标签 (全部 + 有条目的分类, 带数量), 点选即筛选, 与现有搜索, 筛选, 排序叠加; 不做列表分组标题 | 推荐项 |
| D7 | 未安装的行不显示底部操作行: 右侧按钮负责 安装 / 下载中 (进度环, 点击取消) / 已下载 (点击安装), 下载时在描述下方显示进度 (已下载 / 总大小), 点标题或描述看详情. 已安装的行只显示适用的按钮 | 推荐项 |
| D8 | 全部更新入口: 列表顶部横幅 "N 个插件可更新, 共 X MB [全部更新]" (无可更新时不显示) 与溢出菜单 "全部更新 (N)" 都有, 指向同一个可勾选的清单对话框 | 非推荐项 (推荐是只有横幅) |
| D9 | 更新包预下载: 设置项默认关; 打开后在不计流量的网络且系统未报电量低 / 存储低时, 随每天一次的索引同步下载 "已安装且检查更新开着的插件" 的新版本; 受 D3 上限约束, 不为预下载挤掉用户手动下载的包 | 推荐项 |
| D10 | 单个安装 / 更新在有 3-Setup Installer 时用 `auto` 交互 (有 Shizuku / root 等授权时静默安装, 否则显示它的确认框); 没有安装器插件走系统安装器 | 推荐项 |
| D11 | 精简安装步骤: 官方索引里的包通过大小, SHA-256, 包名, 版本, 签名校验后不再弹 "APK 信息" 确认框, 也不再复制一份, 直接交给安装器. "从 URL 安装" 与 "从本地文件安装" 保持确认框 | 第一轮 |
| D12 | 命中缓存时每次重算整包 SHA-256, 不符即删除重下; 期间行上显示 "校验中" | 推荐项 |
| D13 | "从 URL 安装" 的包: 记 ETag / Last-Modified, 再次安装时条件请求得到 304 才复用缓存, 否则重新下载; 服务器不提供验证头时不复用; 未下完的部分在服务器确认未变时续传 | 推荐项 |
| D14 | 分类标签不记住选择: 每次进入为 "全部"; 同一次停留期间 (旋转, 从安装器或设置页返回) 保持 | 推荐项 |
| D15 | 全部更新清单里, 已安装但已关闭的插件列出并默认勾选, 标出 "已关闭", 更新后保持关闭 | 推荐项 |

## 3. 派生技术决策 (可在推翻点之前推翻; 推翻要登记到附录 A 并说明理由)

| 编号 | 决定 | 推翻点 |
|---|---|---|
| T1 | 安装包仓库 `PluginPackageStore` (新子包 `C/download/`): 目录仍是 `cacheDir/plugin_dl/`, 每个包一个子目录 `<key>/`, 内含安装包, `.part` 与 `meta.json`. 索引包的 key = 其 SHA-256; URL 安装的 key = `url-` + URL 的 SHA-256 前 32 位. 旧版留在顶层的文件首次运行时清掉 | P1.1 |
| T2 | 命中判定 (索引包): 文件存在, 长度等于预期, 重算 SHA-256 等于预期; 之后仍过 `PluginPackageVerifier.verify`. `meta.json` 只作索引与保留策略用, 不作为 "已校验" 的凭据 (D12) | P1.1 |
| T3 | 续传: 写 `.part`, 请求带 `Range: bytes=N-` 与 `If-Range` (有强 ETag 用 ETag, 否则 Last-Modified); 206 且 `Content-Range` 起点与总长相符才追加, 200 则从头, 416 丢弃 `.part` 从头. 索引包没有可用验证头时也续传, 由最终 SHA-256 兜底: 续传得到的文件哈希不符时删除并自动整包重下一次. URL 安装没有验证头时不续传 (D13). 完成后原子改名 | P1.2 |
| T4 | 自动重试沿用 2 次 (2 s / 5 s), 重试即续传; 失败详情与三种兜底方式不变; 系统下载管理器下完的文件导入仓库 | P1.2 |
| T5 | 同一 key 同时只有一个下载; 列表, 详情, 更新对话框, 向导, 全部更新, 预下载对同一个包的请求合并到同一个任务并共享进度 | P1.1 |
| T6 | 应用级 `PluginDownloadManager`: 自有作用域 (SupervisorJob + IO), 对外是按包名索引的状态流. 状态: 排队 / 下载中 (已下载, 总大小) / 校验中 / 已下载 (可带上次安装未完成的原因) / 安装中 / 失败 (feedback-680 的失败详情). 同时下载 2 个, 其余排队. 进程重启后从仓库恢复 "已下载" 与 "有未下完的部分" | P2.1 |
| T7 | 安装协调器: 一次只跑一个安装; 经 `PackageInstallRouter.installAndAwait(FileProvider uri, packageName, auto)`; 系统安装器路径先检查 "安装未知应用" 权限并沿用向导的 "返回后 3 s 未落地即未确认" 判定. 成功 (全新安装: 包已安装; 更新: 已安装 versionCode >= 目标) 后仓库删包; 未完成则保留包并记原因 | P2.2 |
| T8 | 不改安装后自动启用与置顶的语义: 仍由 `PluginCenterFragment` 的包广播触发 | 不可推翻 (红线 2) |
| T9 | 行内进度与 "已下载" 状态由行视图直接订阅 T6 的状态流 (绑定时订阅, 回收时取消), 不进 `PluginCenterItem`, 不经 DiffUtil | P3.2 |
| T10 | "从 URL 安装" 没有列表行, 保留模态进度框; 下载同样走仓库 (D13) | P1.4 |
| T11 | 签名比对: 索引 asset 的 `signerSha256` 进入 `PluginIndexRelease` 与 `PluginPackageExpectation`; 安装包的签名证书不在索引声明之内时拒绝安装 (新的 `PluginPackageProblem`). 索引未提供该字段的条目 (第三方库) 跳过. 这是 D11 跳过确认框的前提 | P1.6 |
| T12 | 批量核心 `PluginBatchInstaller` 从 `PluginInstallWizardInstaller` 抽出: 目标 = 包名, 标题, 来源 (URL + SHA-256 + 大小, 或已在本机的文件), 目标 versionCode, 模式 (安装 / 更新); 向导与全部更新共用, 下载走 T6 | P5.1 |
| T13 | 预下载用单独的一次性 WorkManager 任务 `PluginUpdatePrefetchWorker` (约束: 不计流量网络, 电量不低, 存储不低), 在索引同步成功且开关打开时入队; 仓库里的包记来源 (用户 / 预下载), 预下载只用上限内的剩余空间, 驱逐时先删预下载的包; 被系统停止时 `.part` 留给下次 | P6.2 |
| T14 | 分类数据: 向导目录是唯一来源 (`PluginInstallWizardCatalog` 按包名查分类), 第三方与目录不认识的归 "其他"; 标签按目录的固定顺序排列, 数量按当前搜索与筛选后的结果计. 索引增加分类字段留作以后 | P4.1 |
| T15 | 可更新集合由纯函数给出 (输入: 列表条目与每插件 "检查更新" 开关), 供横幅, 菜单, 清单, 预下载共用: 排除需要先卸载再装的与关闭了检查更新的; ABI / 16 KB 不兼容的列出但默认不勾 | P5.2 |
| T16 | 验证工具 `tools/plugin-center/pc_device_check.py`: 复用 `p1_device_check.py` 的 `serve` / `point` / `install-url`, 增加对请求序列的断言 (请求数, `Range` 头, 传输字节) 与输出每项 PASS / FAIL | P1.7 |
| T17 | D5 的 "插件中心在前台" 由安装宿主登记表 `PluginInstallHosts` 判定: 插件中心列表 Fragment 在视图存在期间登记, 可用 = 已附着, 有视图, 所在 Activity 未结束, 生命周期 >= STARTED (不要求 RESUMED, 自家对话框或系统安装器盖住时仍算), 且仍在插件中心会话中 (主页切到其他标签即不可用); 发起安装的模态对话框在显示期间另持有其所在页面. 下载完成时没有可用宿主则停在 "已下载"; 协调器正忙时就绪的包照常排队, 轮到时再判定一次. P2.4 已在 `PluginCenterFragment` 接线 (过渡), P3 接入行内状态时沿用 (P2 新增; P3 起各入口直接 enqueue, 不再有持有页面的模态对话框, `hold` 保留但无调用方) | P3.3 |

## 4. 红线 (所有阶段必须遵守)

1. 校验不放松: 任何被复用或续传得到的安装包, 安装前都要过大小与 SHA-256 (索引包) 或服务器确认 (URL 包), 以及 `PluginPackageVerifier` 的全部检查.
2. 不改插件的启用, 信任, 授权, 自动启用与置顶的语义 (`PluginEnableStore`, `PluginTrustManager`, `PluginDefaultEnabledPolicy`, `scheduleAutoEnableAfterInstall`, `PluginCenterAttention*`).
3. feedback-680 P1 的能力不回退: 自动重试, 失败详情 (域名, HTTP 状态, 已下载, 重试次数), 复制链接 / 浏览器 / 系统下载管理器, 包校验九项与其文案.
4. 不引入前台服务, 通知与新权限 (D4).
5. 索引只读取新增的可选字段, 不要求索引仓库改格式.
6. 文案 11 个 values 目录一次写全, changelog 10 种语言一次写全, 全部 ASCII 标点; 新增字符串按 name 升序插入.
7. 共用宿主工作区: 只提交自己的文件, 不推送, 不切分支, 不碰其他会话在改的文件; 语言文件有他人未提交改动时只暂存自己的 hunk.
8. 手机上的确认框 (系统安装器, 权限) 由维护者点按, 不用 `input tap` 代点; 会话自建的临时 AVD 上可以用设备测试操作界面.
9. 列表性能不回退: 进度更新不触发整表重新发布; 冷启动首屏与滚动沿用 `PluginCenterPresentationDeviceTest` 的口径.

## 5. 阶段任务

每条的验收都包含 (宿主没有 `ApplicationTextPunctuationTest`, 2026-11-15 由 P2 改写为下列可直接运行的检查):

- 相关 JVM 单测通过: `:app:testAppDebugUnitTest --tests 'org.autojs.autojs.core.plugin.center.*' --tests 'org.autojs.autojs.memory.StaticReferenceGuardTest'`; `:app:assembleAppDebug` 通过 (改了设备测试时加 `:app:assembleAppDebugAndroidTest`).
- 新文案 11 个 values 目录齐全; 改了 changelog 时 10 种语言齐全, 先 `py -3.12 -I .python/check_translations.py --record-sync` 再 `py -3.12 .python/generate_markdown.py`, 之后 `py -3.12 -I .python/check_translations.py` 与 `py -3.12 .python/generate_markdown.py --check` 通过 (`generate_markdown.py` 不加 `-I`, 它要导入同目录的 `check_translations`).
- ASCII 标点: `py -3.12 -I tools/plugin-center/ascii_punctuation_check.py --since <本条目开工时的 HEAD>` 通过 (按 COMMON_AGENTS.md 的盘点范围检查新增行: 11 个 values 目录, changelog 源文件, 本主题文档与证据, 插件中心源码与测试, `tools/plugin-center/`; `--all` 查整个文件, 也可以给出其他路径).
- 设备证据写入 `docs/plugin-center/evidence/<条目>-<设备>-<构建号>-<日期>.md`, 数字回填附录 B.

### P0 立项 (已完成 2026-11-14)

- [x] P0.1 调研笔记 research-01 / 02 / 03, 四轮选择题 (D1-D15), 本文件与看板.

### P1 安装包仓库与断点续传 (批次 1, 与 P4 并行; 批次 1 里本文件的唯一写者; 设备: 会话自建临时 AVD API 33 或 35, 真机留到 P7)

文件边界: `C/PluginInstaller.kt`, 新子包 `C/download/`, `C/PluginCenterCache.kt`, `C/PluginPackageVerifier.kt`, `C/PluginIndexRelease.kt` 与索引解析, `C/wizard/PluginInstallWizardInstaller.kt` (只改下载与删包处), `tools/plugin-center/`. 不碰 `PluginCenterFragment.kt` 与行布局 (P4 / P3 的范围).

- [x] P1.1 `PluginPackageStore` (T1, T2, T5): 目录结构, `meta.json` (URL, 包名, versionCode, 大小, ETag, Last-Modified, 完成时间, 最近使用时间, 来源, 上次安装未完成的原因), 命中判定, 原子改名, 单键互斥, 旧顶层文件清理. 验收: 单测覆盖 命中 / 大小不符 / 哈希不符即删 / 同键并发只下载一次 / 元数据损坏按未命中处理. 完成 (pc-p1-store, 7027b7280): `C/download/PluginPackageStore.kt` + `PluginPackageKey` / `PluginPackageMeta`; 同键合并与进度扇出在 `PluginPackageFetcher` (每个调用方一个信箱, 慢的监听器不拖慢下载与哈希); 单测 `PluginPackageStoreTest` 10 例, `PluginPackageFetcherTest` 的并发 / 取消 / 慢监听器 3 例.
- [x] P1.2 断点续传 (T3, T4): `downloadOnce` 与 `downloadWithSystemManager` 落到仓库上; 自动重试改为续传. 验收: 单测用进程内 HTTP 服务覆盖 中断后只请求剩余字节 / 服务器答 200 时从头 / ETag 变化从头 / 416 / 续传后哈希不符自动整包重下一次且只一次; 进度回调从已有字节数起步. 完成 (7027b7280): `PluginPackageFetcher` 续传 (`Range` + `If-Range`, 206 校验 `Content-Range` 与验证头), 系统下载管理器的结果导入仓库; GitHub 发布资产忽略 `If-Range`, 改由客户端比对 206 的强 ETag (附录 A Q1, 证据 `evidence/P1.2-github-release-assets-20261115.md`); 单测 `PluginPackageFetcherTest` 续传 6 例.
- [x] P1.3 复用接入现有入口 (D12): `installFromUrl` 与向导下载先问仓库, 命中则跳过下载并显示 "校验中"; 向导不再 "装后必删", 安装成功由仓库删包, 失败或取消保留. 验收: 单测 + P1.7 场景 a. 完成 (7027b7280): `installFromUrl` 与向导先问仓库, 命中只重算 SHA-256 并显示 "校验中" (`text_verifying`, `text_plugin_install_wizard_verifying_with_progress`); 向导安装成功才删包, 失败 / 取消保留并记原因; `ensureCacheSpace` 扣除命中; APK 信息对话框仍显示 URL 中的文件名. 设备场景 a PASS (`docs/plugin-center/evidence/P1.7-pc_p1_api33-6640-20261115.md`).
- [x] P1.4 URL 安装的条件请求 (D13, T10). 验收: 单测覆盖 304 复用 / 200 重下 / 无验证头不复用也不续传. 完成 (7027b7280): URL 包带 `If-None-Match` / `If-Modified-Since`, 304 复用 (核对大小与保存的 SHA-256), 200 重下, 无验证头不复用不续传; 单测 3 例, 设备场景 e PASS.
- [x] P1.5 保留策略 (D3): 清理时机 (打开插件中心, 安装成功后, 索引刷新后, 索引同步任务里), 7 天 / 2 GiB / 被新版本取代 / `.part` 3 天; 正在下载或安装的 key 不删; `PluginCenterCache` 的下载统计与清理改走仓库. 验收: 单测注入时钟覆盖四条规则与驱逐顺序 (先预下载来源, 再最久未用), `PluginCenterCacheTest` 同步更新. 完成 (7027b7280): `PluginPackageRetention` 纯函数 (已安装, 被取代, 7 天, `.part` 3 天, 2 GiB 先删预下载再按最久未用, 使用中与 5 分钟内用过的不删, 损坏即删) + `PluginPackageStores.cleanup` (打开插件中心节流 60 s, 索引刷新写缓存后, `PluginIndexSyncWorker`, 向导安装成功后); `PluginCenterCache` 统计与清理改走仓库; 单测 `PluginPackageRetentionTest` 7 例, `PluginCenterCacheTest` 3 例. 另在 `PluginCenterViewModel.load` 与 `PluginIndexSyncWorker.doWork` 各加一行清理调用.
- [x] P1.6 签名比对 (T11): 解析索引 `signerSha256`, 预期与校验, 新问题类型及其 11 种语言文案; 核对索引缓存 JSON 的向后兼容. 验收: `PluginPackageVerifierTest` 新增 相符 / 不符 / 索引未提供 三例, `PluginIndexCacheJsonTest` 通过. 完成 (7027b7280): asset `signerSha256` -> `PluginIndexRelease.apkSignerSha256` (缓存 JSON 键缺省省略, 旧缓存读为空) -> `PluginPackageExpectation.signerSha256`, 新问题 `UndeclaredSigner` 与 11 种语言文案; 单测 `PluginPackageVerifierTest` 相符 / 不符 / 未提供, `PluginIndexCacheJsonTest` 往返与旧缓存; 设备场景 f (索引声明的证书被换掉即拒绝并移出仓库) PASS. 官方索引 90 个发布中 84 个带该字段.
- [x] P1.7 设备工具与证据 (T16): 场景 a 下载完成后取消安装, 再点安装: 服务端 0 个 GET; b `/cut/` 中断后重试: 后续请求带 `Range` 且传输字节 = 剩余部分; c 把缓存文件改 1 字节: 检出, 删除并重新下载; d 命中校验耗时 (30 MB 与 250 MB 各一次, 回填附录 B). 验收: 四个场景 PASS, 证据入库. 完成 (7027b7280): `tools/plugin-center/pc_device_check.py` 场景 a - f 在临时 AVD 上全部 PASS, 证据 `docs/plugin-center/evidence/P1.7-pc_p1_api33-6640-20261115.md`, 数字见附录 B.
- [x] P1.8 changelog v6.8.1 (10 种语言): 安装包复用与断点续传两条 (草稿见附录 C). 完成 (7027b7280): v6.8.1 优化 "断点续传" 并入下载重试一条, 新增 "安装包复用" 一条, 校验一条补 "签名证书不在插件索引声明之列"; 10 种语言, `check_translations.py` 与 `generate_markdown.py --check` 通过.

### P2 下载管理器与安装协调器 (批次 2, 依赖 P1; 核心逻辑, 暂不改列表界面; 本文件唯一写者, 回填 P4 的勾选)

文件边界: 新文件在 `C/download/`; `C/PluginInstaller.kt` 增加直接安装路径; 不改行布局与 `PluginCenterItemViewHolder.kt`. (实际另改: `C/PluginCenterFragment.kt` 登记安装宿主的 3 处 (P2.4 过渡接线), `C/download/PluginPackageStore.kt` 增加 `entry(key)`, `C/download/PluginPackageStores.kt` 清理后刷新管理器状态.)

完成 (pc-p2-manager, `7e64f86fe`; 本批次另有 Q31 B `a43c8a2dc` 与 Q32 `287be689c`). 给 P3 的接口说明见看板笔记 `notes/plugin-center/progress-pc-p2-manager.md`.

- [x] P2.1 `PluginDownloadManager` 与状态模型 (T6): 入队, 合并同包请求, 并发 2, 取消, 失败保留 `.part`, 进程重启后的状态恢复. 验收: 单测 (虚拟时间) 覆盖状态迁移全路径, 取消后状态回到 "有未下完的部分", 第三个任务排队. 完成 (`7e64f86fe`): `C/download/PluginDownloadState.kt` (请求 `PluginDownloadRequest`, 状态 `Idle` / `Queued` / `Verifying` / `Downloading` (可带当前的自动重试) / `Partial` / `Downloaded` (可带上次安装未完成的原因) / `Installing` (等待宿主或进行中) / `Failed` (下载失败带 feedback-680 详情, 或安装包检查不通过)) 与 `PluginDownloadManager.kt` (应用级 SupervisorJob + IO, `states` / `stateOf(packageName)` 状态流, 同包同 key 合并, 同包换 key 时取消旧任务, 信号量并发 2, 自动重试 2 次即续传, 取消回到 `Partial` 或 `Idle`, `restore()` 从仓库重建 "已下载" 与 "有未下完的部分"); 入口 `PluginDownloads` (单例, 接线真实仓库, 校验与安装路径). 单测在手动调度器上逐步推进 (未引入 kotlinx-coroutines-test): `PluginDownloadManagerTest` 9 例.
- [x] P2.2 安装协调器 (T7, D5, D10): `installAndAwait` + `auto`; "安装未知应用" 权限检查; 安装队列; 结果回写仓库; "插件中心在前台" 的判定接口 (由界面层在 P3 接入). 验收: 单测用假安装路由覆盖 成功删包 / 失败保留并记原因 / 更新按 versionCode 判定 / 不在前台时不自动安装. 完成 (`7e64f86fe`): `C/download/PluginInstallCoordinator.kt` (互斥锁一次一个, 无宿主时停在 "已下载", 校验不通过移出仓库并转 `Failed`, 成功按 versionCode 判定后删包, 未完成记原因到 `meta.json`) 与 `PluginDownloads.kt` 里的 `AndroidInstallRoute` (FileProvider URI, 3-Setup Installer 用 `auto`, 否则先请求 "安装未知应用" 再走系统安装器, 沿用向导 "返回后 3 s 未装上即未确认") 和宿主登记表 `PluginInstallHosts` (T17, 新增). 单测 `PluginInstallCoordinatorTest` 7 例 (含一次一个与排队, 经管理器全程). 设备场景 h: 下载中离开插件中心, 下完停在 "已下载" 不弹安装器, 再装 0 请求, 取消后记 "The installation was not confirmed".
- [x] P2.3 直接安装路径 (D11): 索引包校验通过后跳过 `toCacheFile` 复制与 APK 信息框; URL 与本地文件路径不变. 验收: 单测 + 代码走查确认 `from_uri/` 不再产生索引包的副本. 完成 (`7e64f86fe`): `PluginDirectInstallPolicy` 只对官方索引且大小, SHA-256, 包名, 版本号, 签名证书齐全的发布直接安装, 其他来源经 `installFromFileUriWithPrompt` 保留 APK 信息框; 直接安装从仓库文件经 FileProvider 交给安装器, 不调用 `toCacheFile`. 单测 `PluginDirectInstallPolicyTest` 3 例; 设备场景 g 核对 `cache/from_uri` 副本 0 -> 0. 校验拒绝由安装路径在页面上弹出原有的 "安装包检查未通过" 框, 直接安装的其他失败 (非取消 / 未确认) 弹 "Failed to install" 与原因 (后者设备上未触发).
- [x] P2.4 把现有模态下载框改为经管理器下载 (行为不变的过渡接线: 入口仍弹框, 框里的进度来自状态流, 关闭页面不再中断下载). 验收: AVD 上旋转屏幕后下载继续并能完成安装. 完成 (`7e64f86fe`): `PluginInstaller.installFromUrlWithPrompt` 带 SHA-256 且索引收录时走 `installThroughManager` (请求即要求安装; 进度框跟随 `stateOf`, "取消下载" 取消管理器任务, 失败仍给重试 / 浏览器 / 系统下载管理器, 系统下载管理器下完导入仓库后再经管理器安装), 其余仍走原模态路径; 列表 Fragment 登记为安装宿主. 设备 (临时 AVD API 33, 构建 6640): 场景 g 旋转于下载开始后 2.3 s (整次 9.8 s), 1 个完整 GET, 重建的页面弹出系统安装器并装上版本 40, 仓库删包; 回归 b (经管理器续传 472068 / 472068 B), f (签名证书不符拒绝并弹框), 插件中心三组仪器测试通过. 证据 `docs/plugin-center/evidence/P2.4-pc_p2_api33-6640-20261115.md` (+3 张截图). 过渡状态留给 P3: 页面重建后不再显示进度框 (下载在后台继续, 完成即进入安装).
- [x] P2.5 changelog v6.8.1 (10 种语言): 省去确认步骤一条. 完成 (`7e64f86fe`): improvement 紧接 "安装包保留" 一条, 写明 "官方插件库" 省去安装包信息对话框, "第三方插件库" 保留, 旋转或离开不中断下载, 完成时在前台即安装否则保留; `check_translations.py` (已 `--record-sync`) 与 `generate_markdown.py --check` 通过.

### P3 列表行: 按状态显示按钮, 行内进度, 已下载 (批次 3, 依赖 P2 与 P4; 本文件唯一写者; 设备: 临时 AVD + 一台真机走查, 安装确认由维护者点)

文件边界: `res/layout/plugin_center_recycler_view_item.xml`, `C/PluginCenterItemViewHolder.kt`, `C/PluginCenterItemViewPreloader.kt`, `C/PluginCenterFragment.kt` (onInstall 与前台判定), `C/PluginInfoDialogManager.kt` (安装 / 更新按钮), 设备测试.

- [x] P3.1 行布局按状态显示 (D7): 未安装行隐藏操作行与其分隔线; 已安装行只显示适用的按钮; 预加载器与 `PluginCenterPresentationDeviceTest` 同步. 验收: 设备测试断言三种行 (未安装 / 已安装无更新无设置 / 已安装可更新有设置) 的可见按钮; 截图入证据. 完成 (`46e78d9a6`): 未安装行隐藏操作行与分隔线 (`actions_divider`), 右侧按钮固定 44dp (`plugin_center_download_button_size`); 已安装行只显示 "卸载", "详情" 与适用的 "更新" / "设置" (连同其前的间隔), 不再有灰色按钮; 预加载 10 行, 视口就绪 8 行 (未安装行约 89 dp, 914 dp 竖屏约 9 行); `PluginCenterPresentationDeviceTest#rowsShowOnlyTheActionsThatApply` 断言三种行的可见按钮并保存渲染图, 行高 245 / 361 / 410 px (2.75x), 证据 `evidence/P3-pc_p3_api33-6640-20261115.md`.
- [x] P3.2 右侧按钮三态与行内进度 (T9): 安装 / 下载中 (进度环, 点击取消) / 已下载 (点击安装), 描述下方进度条与 "已下载 / 总大小", "校验中" 与 "安装中" 文案, "已下载" 徽标; 无障碍描述. 验收: 设备测试驱动状态流断言各状态的视图; 滚动复用后状态不串行. 完成 (`46e78d9a6`): 纯函数 `C/PluginCenterRowDownloadPolicy.kt` (行的发布, 相关状态: 进行中的总显示, 静止的只在 key 等于行的发布时显示; 按钮 / 状态 / 进度 / 徽标; 点按动作), 行视图经 `C/PluginCenterRowDownloads.kt` 订阅管理器的按包状态流 (绑定时订阅, 同包重绑保留, 回收时关闭, 迟到回调按包名丢弃), 不进 `PluginCenterItem`, 不经 DiffUtil; 进度环与状态行是 ViewStub, 首次用到才 inflate (红线 9); 可更新行的 "更新" 按钮随下载显示 "取消下载" / "安装" / "安装中", "已下载" 复用可更新徽标; 7 条无障碍描述. 设备测试 `PluginCenterRowStateDeviceTest` 4 例 (未安装行的各状态, 更新按钮的各状态, 回收的行丢弃旧插件的状态, 滚动后各行只显示自己插件的状态), 单测 `PluginCenterRowDownloadPolicyTest` 5 例.
- [x] P3.3 入口迁移与自动安装 (D5): 列表行, 详情对话框, 更新对话框经管理器下载, 不再弹模态下载框; 插件中心或主页插件页在前台时下载完成即安装, 否则停在 "已下载"; 失败改为行上状态, 点击打开 feedback-680 的失败详情框. 验收: AVD 上 旋转 / 离开再返回 / 同时下载两个 / 取消 / 中断后再点续传 五个场景 PASS. 完成 (`46e78d9a6`): 列表行, 详情对话框, 更新对话框经 `PluginInstaller.installFromUrlWithPrompt` 对索引收录的包直接 enqueue 后返回, 去掉 P2 的过渡接线 (`installThroughManager`, `awaitWithProgressDialog` 模态进度框) 与 `AndroidInstallRoute` 的拒绝框和 "安装失败" 框; 失败留在行上, 点按打开 `PluginInstaller.showDownloadFailure` (feedback-680 失败详情框: 重试与系统下载管理器都重新经过管理器, 放弃即 `dismissFailure`; 包问题显示问题框). T17 的 `PluginInstallHosts.hold` 不再有调用方 (保留). AVD 五个场景 PASS, 真机 63751f63 走查 安装 / 离开再返回 / 取消安装器后再装 / 同时下载两个 通过 (`tools/plugin-center/p3_rows_check.py` rotate / leave / two / cancel / resume 与真机步骤 open / rows / press / back / log, 数字见附录 B, 证据 `evidence/P3-pc_p3_api33-6640-20261115.md`).
- [x] P3.4 已下载待安装 (D1): 系统安装器取消或安装失败后行显示 "已下载" 并可查看原因; 点击直接安装 (0 个下载请求); 详情对话框提供 "重新下载" 与 "删除安装包". 可更新的已安装行同理 ("更新" 按钮标出已下载). 验收: P1.7 场景 a 在新界面上重跑 PASS. 完成 (`46e78d9a6`): 安装器取消或失败后行显示 "已下载" 徽标与原因, 点按直接安装; 详情对话框 (仓库有该发布的完整包或部分时) 选项菜单 "重新下载" / "删除安装包" (`PluginDownloads.downloadAgain` / `deletePackage`, 下载中, 活动状态或使用中拒绝), 状态行附加下载状态; 未安装时中性按钮按状态为 "安装" 或 "取消下载"; 可更新行的 "更新" 按钮在已下载时显示 "安装"; 管理器新增 `dismissFailure` / `settle` (单测 +2). P1.7 场景 a 在新界面上 = `p3_rows_check.py leave` 的后半段 PASS (0 个 GET, 命中校验 1 ms).
- [x] P3.5 需要先卸载再装的版本 (降级重装): 用户确认后先下载并校验, 再调起卸载; 卸载完成且页面在前台时自动安装缓存的包. 复杂度超出预期时停下来登记待决, 不硬做. 验收: AVD 上用两个版本号的同签名测试包走通, 卸载后 0 个下载请求. 完成 (`46e78d9a6`), 未超出复杂度: `C/download/PluginReinstallPlans.kt` (确认后标记使用中并 enqueue `installWhenReady = false`; 下载完成且有显示中的页面才调起系统卸载; `PluginCenterFragment` 的包移除广播或页面 onStart 的 `resume()` 在插件已不在时 enqueue `installWhenReady = true`, 命中仓库即安装; 下载被取消或失败即结束计划); 降级提示与更新对话框的正按钮改为 "重新安装", 提示最后一段 11 种语言改写 (先下载校验, 再卸载, 卸载后自动安装). AVD 上官方 Pinyin4j 1.4.0 (40) -> 1.3.2 (26) (同一官方签名) PASS: 下载期间 40 仍在, 下载完 1.0 s 后才请求卸载, 卸载后命中 4 ms, 0 个 GET; 单测 `PluginReinstallPlansTest` 4 例. 计划只在进程内, 见附录 A Q33.
- [x] P3.6 changelog v6.8.1 (10 种语言): 后台下载与行内进度, 行内按钮按状态显示两条. 完成 (`46e78d9a6`): improvement 中 P2.5 一条改写合并 (安装或更新时后台下载, 行内进度, 同时下载多个, 再点取消与续传, 旋转或离开不中断, "官方插件库" 省去确认, 已下载与原因, 下载失败在行上, 降级重装先下后卸), 其后新增行内按钮一条; `check_translations.py` (已 `--record-sync`), `generate_markdown.py --check`, `ascii_punctuation_check.py --since 6bc39c3e6` 通过.

### P4 分类标签 (批次 1, 与 P1 并行; 不改本文件, 结论写看板, 勾选由 P2 回填; 设备: 临时 AVD)

文件边界: `C/PluginCenterFragment.kt` (渲染与筛选), `res/layout/fragment_plugin_center.xml`, 新文件 `C/category/`, `C/wizard/PluginInstallWizardCatalog.kt` (补条目), 设备测试. 不碰 `PluginInstaller.kt`, 行布局与 ViewHolder.

- [x] P4.1 分类查询 (T14): 按包名查目录, 其余归 "其他"; 目录补上 AutoJs4 Runtime, Bundled Libraries, Java Libraries (分类由实现者按用途定, 写进看板). 验收: 单测覆盖 目录内 / 目录外官方 / 第三方 / 旧 SDK 插件. 完成 (pc-p4-category, `1692296f7f`; P2 回填): `C/category/` 的 Resolver / Policy 按包名查向导目录, 目录外与第三方归 "其他"; 三个补录条目先按 Q31 A 归 "脚本运行时", 维护者改选 Q31 B 后由 pc-p2-manager 在 `a43c8a2dc` 新增 "脚本库" (`LIBRARY`, 紧随 "脚本运行时"): Bundled Libraries 与 Java Libraries 归 "脚本库", AutoJs4 Runtime 仍在 "脚本运行时"; 标签行与向导分组跟随分类枚举, 不写死分类数量 (3-cable 的 "硬件" 加入时自动出现). 单测 category 12 例 (Q31 后 `PluginCenterCategoryPolicyTest` 7 例, `PluginCenterCategoryResolverTest` 5 例), `PluginInstallWizardCatalogTest` 6 例.
- [x] P4.2 标签行 (D6, D14): 全部 + 有条目的分类, 带数量, 横向滑动, 主题色; 与搜索, 筛选, 排序, 置顶, 操作位置保持叠加; 选择在同一次停留期间保持, 重新进入回到 "全部"; 第三方库页面与附加变体页面不显示标签行. 验收: 设备测试断言 选中后列表只含该分类 / 搜索后数量变化 / 旋转后选择保持 / 重新进入为全部; 截图入证据. 完成 (`1692296f7f`; P2 回填): `C/category/` 的 Selection / Bar / Controller, Fragment 只接线 (渲染时收窄, 空态提示, 离开时 reset); 布局根改为纵向 LinearLayout + 顶部 `ThemeColorHorizontalScrollView`; 选择存在 Activity 级 ViewModel (SavedStateHandle); 主页切到其他标签再回来回到 "全部" (Q30 A). 设备 `PluginCenterCategoryDeviceTest` (API 35 AVD 7 / 7, 证据 `evidence/P4-avd35-6640-20261115.md`; Q31 后 API 33 AVD 8 例 1 跳过, 证据 `evidence/P4-Q31-pc_p2_api33-6640-20261115.md`, 真实索引官方库: 全部 58, 脚本运行时 9, 脚本库 2, 图像 14, 工具 10); Q32 修复后旋转只建一个列表 Fragment (`287be689c`, 证据 `evidence/Q32-pc_p2_api33-6640-20261115.md`). 工具 `tools/plugin-center/p4_category_check.py`.
- [x] P4.3 文案与 changelog: 标签沿用向导已有的分类字符串, 新增文案 11 种语言; changelog v6.8.1 (10 种语言) 分类筛选一条. 完成 (`1692296f7f`, `a43c8a2dc`; P2 回填): plurals `text_plugin_center_category_chip_description` 与 `text_plugin_install_wizard_category_library` ("脚本库") 11 个目录; changelog v6.8.1 feature "分类筛选" 10 种语言, Q31 B 后措辞改为 AutoJs4 Runtime 改列入 "脚本运行时", Bundled Libraries 与 Java Libraries 改列入新增的 "脚本库".

### P5 全部更新 (批次 4, 与 P6 并行, 依赖 P3; 本文件唯一写者; 设备: 临时 AVD + 一台真机)

文件边界: `C/wizard/PluginInstallWizardInstaller.kt` 与新子包 `C/batch/`, `C/update/` (可更新集合), `PluginCenterFragment.kt` (横幅), `PluginCenterActivity.kt` 与菜单, 对话框. 开工前看 companion 看板 (1.4).

- [x] P5.1 抽出批量核心 (T12), 向导改用它, 行为不变. 验收: 向导相关单测通过; AVD 上向导装 2 个插件走通 (下载命中缓存时 0 请求). 完成 (`114a55ed9`): `C/batch/` 下 `PluginBatchInstaller.kt` (运行, 兼容与缓存空间询问, 下载与安装交叠, 进度框, 汇总; `Options(mode, showLauncherIcons, packagesInCache, showSummary, askUnknownAppsFirst, installedAtStart)`), `PluginBatchMode.kt` (安装 / 更新两套文案, 更新 8 条 11 种语言), `PluginBatchProgress.kt`, `PluginBatchDownloads.kt`; `PluginInstallWizardInstaller` 只剩门面 `start` (向导) 与 `install` (伴生包), 签名与返回值不变, 目标类型仍是 `wizard/PluginInstallSource.kt`; 带 SHA-256 的索引包经下载管理器下载 (`installWhenReady = false`), 行上显示进度, 未装上的停在 "已下载", 停止时留下可续传的部分; 安装器报成功也要设备上达到目标 versionCode 才算. 单测 77 类 408 例 0 失败; AVD 上向导装 Pinyin4j 与 3-Color Picker: 第一次各 1 个 GET, 离开安装器后两个都停在 "已下载", 第二次 0 个 GET 装到 40 / 58 (证据 `evidence/P5.4-pc_p5_api33-6640-20261116.md`). companion Q21 B 在本条落地时尚未提交, 其分支改放 `PluginBatchInstaller` 私有 `install` 的 `catch (e: CancellationException)` (已在 companion 看板 Q21 行下留言, 按 1.4 由后落地的一方重做; companion-p5-accept 随后以 `17b83038c` 落在该分支).
- [x] P5.2 可更新集合 (T15, D15). 验收: 单测覆盖 降级重装排除 / 检查更新关闭排除 / 不兼容默认不勾 / 已关闭默认勾选. 完成 (`ce173d636`): `C/update/PluginUpdatableSet.kt` 纯函数 `of(items, isUpdateCheckEnabled, deviceAbis, pageSize)` 与 `Entry` / `Summary` / `Incompatibility` (ABI, 16 KB 页); 每个包一条, 按标题再按包名排序; 隐藏的插件由调用方排除. 单测 `PluginUpdatableSetTest` 6 例 (含验收四项). P6 预下载用同一函数, 只取默认勾选的条目.
- [x] P5.3 清单对话框, 横幅与菜单项 (D8): 清单列出插件名, 版本变化, 大小与合计, 可勾选; 批量进度与汇总用 "更新" 口径; 更新成功按 versionCode 判定; 更新后启用状态不变. 验收: 设备测试断言横幅与菜单的数量一致, 无可更新时横幅隐藏且菜单项置灰. 完成 (`e2a4c19a4`): `C/update/` 下 `PluginUpdateAll.kt` (清单入口; 运行批量核心的更新模式: 不限缓存个数, 显示汇总, 先问 "安装未知应用"; 同时只跑一轮), `PluginUpdateAllDialog.kt` (清单: 图标, 名称, 版本变化, 大小, 标记 "已关闭" / "已下载"; 可能不适用本机的收在默认折叠, 不勾选的组里并写明原因; 下方为所勾选的个数与合计, 有已关闭的插件时说明更新后仍关闭; 肯定按钮 "更新 (N)", 0 个时不可用), `PluginUpdateAllBanner.kt` (ViewStub, 第一次有更新时才 inflate), `PluginUpdateAllSelection.kt`; 新布局 4 个, `fragment_plugin_center.xml` (横幅), `menu_plugin_center.xml` (`action_update_all`, 只在溢出菜单), `PluginCenterFragment.kt` (`renderUpdateAll`: 列表每次渲染时用 P5.2 的函数重算, 横幅与菜单用同一份结果; 库模式不显示), `PluginCenterActivity.kt` (`renderUpdateAllMenuItem`: 只改标题与可用状态, 不重建菜单, 搜索框保持展开); 文案 11 条与 plurals 2 条, 11 个 values 目录. 横幅的 N 是清单行数, X 是已知大小之和; 主页插件标签页只有横幅 (主页菜单属于 MainActivity, 不含插件中心的菜单项). 单测 `PluginUpdateAllSelectionTest` 2 例; 设备测试 `PluginCenterUpdateAllDeviceTest` 4 例 (横幅与菜单数量一致, 无可更新时横幅隐藏且菜单项不可用, 搜索不改变数量而关闭检查更新会减少, 两个入口打开同一份清单) 在 AVD 上通过; 变基到 P6 之后单测 125 类 736 例 0 失败. AVD 截图复看时修正清单图标空白 (改为与列表行同样的取法) 与 "已下载" 被截断 (版本行最多两行). 新待决 Q34, Q35.
- [x] P5.4 设备验收: 先装 2-3 个官方插件的旧版本, 全部更新到最新; 其中一个在更新前关闭, 更新后仍为关闭; 中途 "取消剩余" 后已下载的包保留为 "已下载". 证据入库. 完成. AVD (`e0dcdd36f`, 证据 `evidence/P5.4-pc_p5_api33-6640-20261116.md`, 工具 `tools/plugin-center/p5_update_all_check.py`): 3 个官方插件旧版 (Pinyin4j 1.3.2, 3-Color Picker 2.0.0, File Inspector 1.1.2, 后者先关闭) 全部更新到索引版本, 各 1 个 GET, 关闭的仍关闭, 之后横幅消失且 "全部更新 (0)" 不可用; 中途停止: 都未安装, 两个停在 "已下载" (包完整保留), 第三个留下可续传的部分 (360448 / 786779 B), 横幅仍为 3. 真机 63751f63 (OPD2413, Android 15, 真实官方索引, 点按由维护者完成) PASS: 只装本机没有的 3-Color Picker 2.0.0 与 File Inspector 1.1.2 (后者关闭), 横幅 "21 plugins can be updated, 323 MB in total" 与 "Update all (21)" 一致; 清单 21 行默认全勾, 8 个标 "Off" 并有 "更新后仍关闭" 的说明; 维护者取消 19 个已装插件后为 "Selected: 2, 3.9 MB in total" 与 "Update (2)"; 更新到 58 / 32, File Inspector 仍关闭, 之后横幅与菜单都是 19; 走查后卸载这两个插件, 装回原宿主 6641 (md5 一致). 全部成功时汇总为数秒后消失的 Snackbar (与向导一致), 有失败或取消时为对话框. 工具加了真机步骤 (`phone-host`, `phone-prepare`, `phone-read`, `phone-result`, `phone-cleanup`: 经宿主视图读取, 不点按).
- [x] P5.5 changelog v6.8.1 (10 种语言): 全部更新一条. 完成 (`e68ff7042`): feature 一条 (插件中心分类筛选之后, P6 两条之前), 10 种语言, 发布日期 2026/11/16; `check_translations.py`, `generate_markdown.py --check`, `ascii_punctuation_check.py --since 69a4d0b65` 通过.

### P6 更新包预下载与缓存设置项 (批次 4, 与 P5 并行, 依赖 P3; 不改本文件, 结论写看板, 勾选由 P7 回填; 设备: 临时 AVD)

文件边界: `J/core/pref/keys/PluginCenterKeys.kt`, `res/xml/fragment_plugin_center_preferences.xml`, `C/PluginCenterSettingsFragment.kt`, `C/PluginIndexSyncWorker.kt`, 新文件 `C/update/PluginUpdatePrefetchWorker.kt`. 可更新集合用 P5.2 的函数: 两张卡并行时由 P5 先提交 P5.2, P6 在其上接入 (卡片里写明先后).

- [x] P6.1 设置项: "更新" 组增加 "预下载更新包" 开关 (默认关, 摘要写明条件); 新增 "安装包缓存" 一行显示占用, 点击后确认清理 (D3). 设置键按 settings 主题的方式登记. 验收: 单测覆盖键的默认值与登记; AVD 上清理后占用归零. 完成于 `6e6f43cff` (证据 `evidence/P6-pc_p6_api33-6640-20261116.md`, 勾选由 P7 回填): 开关 `key_$_plugin_center_prefetch_updates` (默认关, 依赖 "自动检查插件更新") 已登记到设置层 (`tools/settings/classification.json`, `docs/settings/inventory.md` / `defaults.md`); "安装包缓存" 行显示仓库占用, 确认后清理 (使用中或 5 分钟内用过的包保留). AVD 上 787 kB -> 0 B, 仓库条目 1 -> 0, 行回到 "安装".
- [x] P6.2 预下载任务 (D9, T13): 入队与取消, 约束, 预算 (只用上限内剩余空间, 不驱逐用户来源的包), 被停止后续传. 验收: 单测覆盖预算与范围; AVD 上打开开关并触发任务后更新包进入仓库, 把网络设为按流量计费时不下载. 完成于 `6e6f43cff` (证据同上): 开关打开时安排每天的索引同步 (Q38 A), 同步成功后入队一次性 WorkManager 任务 (不计流量, 电量与存储不低), 范围为 P5.2 可更新集合的默认勾选项, 只用 2 GiB 上限的剩余空间, 不驱逐用户来源的包, 预下载的先淘汰, 被停止留 `.part`. 单测 `PluginUpdatePrefetchPlanTest` 5 例与仓库, 引擎, 管理器的相关用例; AVD 上按流量计费 30 s 内 0 个 GET, 换回 Wi-Fi 后 1 个 GET 786779 B, 来源 PREFETCH.
- [x] P6.3 列表联动: 预下载好的更新在行上标出已下载, 点 "更新" 或 "全部更新" 时 0 个下载请求. 验收: 工具断言请求数. 完成于 `6e6f43cff` (证据同上): 行显示 "已下载" 徽标, 按钮变为 "安装", 点按命中仓库 3 ms, 0 个 GET, 26 -> 40. 经 "全部更新" 的 0 请求断言由 P7.3 在临时 AVD 上补做 (见 P7.3).
- [x] P6.4 changelog v6.8.1 (10 种语言): 预下载与缓存占用两条. 完成于 `6e6f43cff`: feature 两条, 10 种语言, 插在分类筛选一条之后 (P5.5 的 "全部更新" 一条在它们之前).

### P7 收口 (批次 5, 依赖 P5 与 P6; 本文件唯一写者; 设备: Redmi 22120RN86C + 63751f63 (OPD2413) + API 24 AVD, 安装确认由维护者点)

- [x] P7.1 changelog 合并校对: 同一功能的多条合并为最终行为, 10 种语言一致, 运行 `.python/generate_markdown.py`. 完成于 `0635d217e`: 本主题的 v6.8.1 条目 (feature: 分类筛选, 全部更新, 预下载更新包, 安装包缓存; improvement: 下载重试与续传, 安装前检查, 安装包保留, 后台下载与行内进度, 行上按钮) 写入时已按最终行为合并, 只改两处: 安装包保留上限写为 2 GiB (原 2 GB, 与 "安装包缓存" 一行一致), 预下载一条补 "需要开启 "自动检查插件更新""; 10 种语言, `.python/check_translations.py --record-sync`, `generate_markdown.py` 与 `--check`, 标点检查通过. 开发者选项清理缓存一条属 settings 主题, 未动.
- [x] P7.2 文档: 检查 `AutoJs6-Documentation` 与离线文档里介绍插件中心操作的页面, 有则按仓库语言集合同步并生成. 完成: 文档站只有 `api/upgradeTo68.md` 的 "插件安装失败怎么办" 一节介绍插件中心操作, 按最终行为改写 (下载失败的自动重试与续传, 列表行显示的失败原因, 版本低于已安装版本时的 "重新安装", 保留的安装包 7 天与 "安装包缓存"), `api/changelog.md` 与 `api/progress.md` 各记一笔, 文档站 changelog 10 种语言加一条并链接到该节; 文档站 `6e91db2` (内容与 changelog), `c9b4e78` (生成), `bd0c9c8` (versionCode 234), 离线文档 `50894fa` (同步, VERSION_BUILD 305), `--verify-offline` 通过. 没有 "全部更新", 分类筛选或插件中心设置项的专页, 未新增.
- [x] P7.3 真机全链路: 每台设备走 安装 (含取消后再装) / 中断续传 / 全部更新 / 分类筛选; API 24 AVD 上确认宿主能从 GitHub 下载安装包 (不能则登记, 不算本主题回归). 证据入库, 数字回填附录 B. 完成于 `59bef1757`: Redmi 22120RN86C 与 OPD2413 (真实官方索引, 点按由维护者完成) 的分类筛选, 安装与取消安装器后再装 (命中 216 / 37 ms, 0 次下载), 飞行模式中断后续传 (停在 15998784 / 23661696 B, 日志 "(resumed)"), 全部更新 (只留本机没有的两个旧版官方插件, Redmi 经 3-Setup Installer 静默安装, OPD2413 经系统安装器; 已关闭的仍关闭) 全部 PASS; API 24 AVD 从 GitHub 下载 PASS (宿主自 6.7.1 Alpha2 起自带 ISRG Root X1, 无需登记); P6.3 遗留的 "全部更新" 0 请求断言在 API 33 AVD 上 PASS. OPD2413 上只含 32 位 ABI 的 Pytorch-AjPlugin 下载后被包检查拒绝是正确行为, 下载前提示与包检查的配合登记为 Q40. 证据 `evidence/P7.3-bek749scrwv4wo8h-6640-20261116.md`, `P7.3-63751f63-6640-20261116.md`, `P7.3-pc_p7_api24-6640-20261116.md`, `P7-pc_p7_api33-6640-20261116.md`; 数字见附录 B.
- [x] P7.4 性能与回归: `PluginCenterPresentationDeviceTest` 与 `PluginCenterActionPositionDeviceTest` 通过; 下载进行中滚动列表无整表刷新 (日志或计数证明). 完成于 `59bef1757`: 单测 (`plugin.center.*` 与 `StaticReferenceGuardTest`) 73 类 404 例 0 失败; `PluginCenterPresentationDeviceTest` 6 例, `PluginCenterActionPositionDeviceTest` 4 例, `PluginCenterCategoryDeviceTest` 8 例 (1 例跳过) 通过; 下载中滚动 28 次, 宿主内计数适配器整表刷新 0 次, 行变更 0 次; `PluginWizardSelectionDeviceTest` 卡住在主题开工前的 `dc5c4010b0` 上同样复现, 记为既有问题 (附录 A), 不修. 证据 `evidence/P7-pc_p7_api33-6640-20261116.md`.
- [x] P7.5 清理与交接: 临时 AVD 与设备上的测试文件清理; 未推送提交清单写入看板. 完成 (pc-p7-closing): 两台手机装回原宿主 (md5 与备份一致, 数据保留), 无障碍设置与测前相同, 本会话装的插件, 宿主缓存里的测试安装包与手机测试目录已删; 临时 AVD `pc_p7_api33` / `pc_p7_api24`, 隔离克隆与工作目录在会话结束时删除; 本主题宿主提交与文档类仓库提交均只在本地, 未推送清单写入看板 "子会话结果".

## 6. 第二期: 下载机制推广, 行重新设计, 多列 (2026-11-16 立项)

第 1 - 5 节与各附录继续有效, 本节的编号接着排: 决策 D16 起, 派生决策 T18 起, 阶段 P8 起, 待决 Q49 起. 每条的验收同样包含第 5 节开头的四条; 改到插件仓库的条目另按该仓库的检查 (单测, `prepush_check.py`, changelog 的翻译与生成检查). 设备证据的文件名前缀用 P8 - P14.

一句话: 插件中心的每一行右侧固定为 "主操作 + 更多" 两格, 不再有单独的操作行, 进度环完整显示, 宽屏上可以多列; 插件中心的取包器与安装包仓库抽成共用库, 宿主的应用更新, 代码生成模型, Ace 字体以及三个官方插件的下载都改用它.

### 6.1 需求 (维护者 2026-11-16; 原话与三轮选择题在笔记 brief.md "第二期" 各节)

- R1 把插件中心的下载机制用到 AutoJs6 的其他下载功能.
- R2 改版后的行内按钮过大, 圆圈进度图标显示不全, 部分超出范围.
- R3 重新设计行内按钮: 不单独占一行, 并解决不同插件可用按钮数量不同的问题.
- R4 插件中心像文件管理器那样支持多列显示.
- R5 主页 "插件" 标签页点 FAB 弹出的菜单里, "插件中心" 选项的图标非常小 (选择题中追加).

### 6.2 现状与证据 (细节与行号见 research-04 / 05 / 06 / 07)

- 宿主另有三处独立下载, 都没有断点续传: 应用更新 (`J/network/UpdateChecker.java` -> `J/network/download/DownloadManager.java`: 不可关闭的模态框, 不发 Range, 不校验哈希, 失败即删, 存到 `/sdcard/Download`); 代码生成模型 (`J/core/accessibility/codegen/store/ModelDownloader.kt`) 与 Ace 字体 (`J/ui/edit/editor/ace/font/FontDownloader.kt`) 各有下载器, 有 SHA-256 与多镜像, 每个镜像从 0 开始写. `J/ui/common/ScriptOperations.java` 的 `download` / `temporarilyDownload` 没有调用方.
- `C/download/` 的 `PluginPackageKey` / `Meta` / `Store` / `Fetcher` / `Retention` 五个文件没有 Android 依赖, 宿主依赖只有 `SettingsJson`; 取包器只支持单个 URL (没有多镜像). 在插件中心之外没有使用者.
- 插件仓库里真正的文件下载只有三个: Ace Editor (字体, 与宿主的 `FontDownloader.kt` 几乎逐行相同), 3-Macaw Speech (`core/model/Downloader.kt`, 已有续传与校验), 3-Stone AI (`download/ModelDownload*`, 已有续传与校验). 插件以复制进各自 `libs/` 的宿主 release AAR 引用 `plugin-api/` 的模块 (Macaw 以 `locks/host-api-aars.lock` 锁定 SHA-256).
- 进度环被裁切的根因: 环与下载按钮固定 44dp, 所在的 `FrameLayout` 高度跟随右侧两行 13sp 文字 (约 35dp), 上下各被切约 4.5dp; 与设备无关 (证据截图 `evidence/P3.2-not-installed-states-*.png`, `P3-63751f63-*-two-downloading.png`). 四种状态图标的大小不一 (16 - 36dp).
- 已安装行的操作行 (卸载 / 更新 / 设置 / 详情) 有 2 - 4 个按钮, 位置随数量变化; 操作行与分隔线约占已安装行高的三分之一.
- 文件管理器的多列: `J/ui/explorer/ExplorerColumnPolicy.kt` (自动: 列表宽 >= 600dp 时每 300dp 一列, 最多 4 列; 竖屏与横屏各一项设置, 自动或 1 - 4), `GridLayoutManager`, `ExplorerColumnsDialog`, `ExplorerKeys.EXPLORER_COLUMNS_PORTRAIT / _LANDSCAPE`. 插件中心列表是 `LinearLayoutManager`, 安装向导的列表也是.
- FAB 菜单 (`J/ui/main/plugin/PluginFloatingActionMenu.java`) 的 "插件中心" 用 `ic_plugin_center_default` (108dp 的自适应图标前景, 图形只占画布约一半), 被 FAB 缩到 24dp 后图形只有约 12dp.

### 6.3 固定决策 (2026-11-16 维护者拍板, 不再重新讨论)

| 编号 | 决定 | 备注 |
|---|---|---|
| D16 | R1 的范围: 宿主的应用更新, 代码生成模型, Ace 编辑器字体; 插件仓库的 Ace Editor (字体), 3-Macaw Speech 与 3-Stone AI (模型). 不动: 脚本 API 的下载 (`http`, `web.download`, 邮件附件等), AutoJs4 Runtime 里的旧下载代码, 各插件的检查更新与小数据请求; "从 URL 安装插件" 第一期已接入 | 第一轮, 四项全选 (后两项非推荐, 维护者选了做全, 不要建议缩减) |
| D17 | 行方案 A "固定两格": 每行右侧永远是 [主操作][更多]. 主操作 = 未安装: 下载按钮 (下载中为进度环, 点击取消; 已下载为安装); 已安装: 启用开关. "更多" 菜单 = 设置 (有设置页时) / 详情 / 卸载. 可更新时新版本号旁出现 "更新" 小按钮. 取消底部操作行与其分隔线 | 第一轮, 推荐项 |
| D18 | R2 (进度环被裁切, 按钮过大) 并入行重新设计, 不单独出一版; 环完整可见写成设备断言 | 第一轮, 推荐项 |
| D19 | 多列与文件管理器一致: 竖屏与横屏各一项设置, "自动" (默认) 或 1 - 4 列; 入口 = 插件中心设置页一行 + 列表溢出菜单一项; 独立页与主页插件标签共用同一组设置 | 第一轮, 推荐项 |
| D20 | 应用更新: 进度框可以关闭 ("后台下载"), 关闭后在应用进程内继续; 下载完成时应用在前台就进入安装, 否则停在 "已下载", 各入口再点即安装 (0 次请求); 进程被结束则下次从断点续传. 不加前台服务与通知 (红线 4 对应用更新同样成立) | 第二轮 Q41, 推荐项 |
| D21 | 应用更新的安装包进应用私有缓存的仓库 (独立根目录, 不占插件的 2 GiB 上限), 并在 "已下载" 状态与失败框里提供 "保存到 Download" (复制一份) | 第二轮 Q42, 非推荐项 (推荐是只放缓存), 不要建议改回 |
| D22 | 插件侧: 取包器抽成共用库 (宿主 `plugin-api/` 下的新模块), 宿主与三个插件都改用同一份 | 第二轮 Q43, 非推荐项 (推荐是审计后各自补齐), 不要建议改回 |
| D23 | 五项需求都留在 plugin-center 主题 (本文件, 同一个看板与调度会话), 都进 6.8.1 | 第二轮 Q44, 推荐项 |
| D24 | 代码生成模型的下载界面不变 (可取消的模态进度框), 只换内核 | 第三轮 Q45, 推荐项 |
| D25 | 安装向导的插件列表也支持多列, 用同一组列数设置; 分组标题占满整行 | 第三轮 Q46, 非推荐项 (推荐是不动), 不要建议改回 |
| D26 | 共用库只给官方插件用: 以 AAR 进各插件的 `libs/`, 不发布到 Maven Central, 不背兼容承诺 | 第三轮 Q47, 推荐项 |
| D27 | 三个插件做到发版并登记官方索引. 3-Macaw Speech 有常设推送授权; Ace Editor 与 3-Stone AI 推送前逐次向维护者确认 | 第三轮 Q48, 推荐项 |

### 6.4 派生技术决策 (可在推翻点之前推翻; 推翻要登记到附录 A 并说明理由)

| 编号 | 决定 | 推翻点 |
|---|---|---|
| T18 | 共用库 = 新模块 `plugin-api/download-kit` (Android library, 与其他 API 模块同样的构建约定; 核心类不用 Android 框架类; 依赖 kotlinx-coroutines-core; 元数据 JSON 用平台的 `org.json`, 单测加 `org.json` 测试依赖). 内容 = `C/download/` 里与插件无关的部分: 键, 元数据的通用字段, 已校验文件仓库, 可续传取包器, 保留规则的通用部分; 类名去掉 Plugin 前缀. 宿主 `C/download/` 的 `PluginPackage*` 改为建立在它之上的薄封装 (插件专有的 `packageName` / `versionCode` / `lastInstallFailure` / `reinstall` 与 INSTALLED / SUPERSEDED 规则留在宿主), 对外行为与第一期相同 | P10.1 |
| T19 | 多镜像: 请求接受有序的 URL 列表; 一个 URL 的自动重试用尽, 或遇到不可重试的 HTTP 错误时换下一个; `.part` 在镜像之间保留并续传 (键是 SHA-256 时跨镜像不带 `If-Range`, 由最终 SHA-256 兜底, 不符则删除并整包重下一次且只一次); 进度不回退; 失败详情列出每个镜像的原因 | P10.2 |
| T20 | 仓库分域: 根目录与保留规则由调用方给. 插件安装包仍是 `cacheDir/plugin_dl/` 与 D3 的规则; 应用更新用独立根目录 (装上的版本不低于包的版本, 或出现更新的版本即删; `.part` 3 天; 7 天没用过即删); 模型与字体只把仓库当暂存, 校验通过后交给各自的 `ModelStore` / `FontStore` 落库并删除暂存; 各插件用自己的目录 | P10.3 |
| T21 | 应用更新的校验: 期望值来自 GitHub 资产的 `size` 与 `digest` (`sha256:`, 有则作为键与校验; 没有时以 URL 为键, 靠强 ETag 续传, 同第一期 Q1 A); 下载后自检: 包名 = 宿主包名, 签名证书 = 当前安装的宿主的证书, versionCode 高于当前; 不符即拒绝并删除, 失败详情写明原因 | P11.1 |
| T22 | 应用更新的状态由进程级单例给出 (空闲 / 下载中 / 校验中 / 已下载 / 失败, 状态流); 进度框, 关于页, 主页提示条, 更新对话框都跟随它; "应用在前台" = 进程生命周期不低于 STARTED; 安装仍经 `PackageInstallRouter.install`; 失败用 feedback-680 的失败详情形式 (重试即续传, 用浏览器下载, 保存到 Download 仅在已有完整文件时) | P11.2 |
| T23 | "保存到 Download": 从仓库复制到公共 Download 目录, 文件名用资产名; API 29 及以上经 MediaStore (不需要存储权限, 重名由系统加序号), 以下直接写文件 (没有权限时按现有方式申请) | P11.4 |
| T24 | 模型与字体下载器保留各自的对外模型 (`ModelDownloadEvent` / `FontDownloadEvent`, 订阅与取消, 授权与提交校验, store), 只把内部 "逐镜像从 0 流式下载" 换成共用库的多镜像取包; 得到的文件仍经原有的 `installStaged` / `installVerifiedPart` 校验后落库 | P12.1 |
| T25 | 行布局: 右侧两格相对整行垂直居中, 不再受文字高度限制; 主操作格的宽度取开关与下载按钮中较宽者并固定, "更多" 36dp; 进度环直径不超过 36dp 且完全落在父容器内; 下载 / 取消 / 安装 / 警告四种图标同为 24dp 视觉尺寸; "更新" 小按钮在新版本行末尾, 文字随状态为 更新 / 取消下载 / 安装 / 安装中 (降级为 重新安装), 触摸高度不小于 32dp; 点标题, 中间区域, 描述 = 详情, 图标的点按与长按行为不变; "更多" 的菜单项顺序 设置, 详情, 卸载; 未安装行的 "更多" 只有详情 (附录 A Q49) | P8.1 |
| T26 | 列策略共用: 把 `ExplorerColumnPolicy` 里与文件无关的部分 (自动规则, 归一化, 横竖判定, 两个方向的列数) 与 `ExplorerColumnsDialog` 提成共用, 文件管理器保留与行模型相关的部分, 行为不变. 插件列表的每列最小宽度是独立常量 (初值 320dp, 附录 A Q50), 自动规则仍是宽度不小于 600dp 才分列, 最多 4 列 | P9.1 |
| T27 | 多列下单元格顶对齐, 沿用细分隔线 (行间与列间), 不做卡片; 下载状态展开只影响所在的网格行; 进度更新仍不触发整表刷新 (红线 9) | P9.3 |
| T28 | 列数设置键 `PLUGIN_CENTER_COLUMNS_PORTRAIT` / `_LANDSCAPE` (取值与默认同文件管理器), 按 settings 主题的登记方式加入 `PluginCenterKeys.kt`, `classification.json` 与 inventory; 对话框与文案尽量复用文件管理器已有的 | P9.2 |
| T29 | 安装向导的列表用同一列策略与同一组设置, 按对话框内列表的实际宽度计算 (自动规则下窄对话框仍是单列), 分组标题占满整行 | P9.5 |
| T30 | FAB 菜单新增 24dp 视口的插头图标 (图形占 18 - 20dp), 只在 `PluginFloatingActionMenu.ICONS` 换用; `ic_plugin_center_default` 的其他使用处不动; 同一菜单的 5 个图标视觉大小对齐 | P8.6 |
| T31 | 插件接入: 共用库的 release AAR 由宿主 `:plugin-api:download-kit:assembleRelease` 产出, 复制进各插件的 `libs/` (有锁文件的登记 SHA-256); 没有协程依赖的插件 (Ace Editor) 自行声明; 插件不依赖宿主 6.8.1 的运行时改动, 可以先于宿主发版 | P13.1 |
| T32 | 三个插件保留各自的对外行为 (Macaw `Downloader.fetch` 的签名与错误码, Stone AI 的状态机与协调器, Ace 的 `FontDownloadEvent`), 只把传输与暂存换成共用库; 旧格式未完成文件的处理见附录 A Q51 | P13.2 |
| T33 | 行的两格放在版本行与作者行 (含新版本行) 的右侧, 相对这几行垂直居中, 不再受文字高度裁切; 标题行与描述 (以及其下的下载状态行) 占满文字列的宽度. 改写 T25 的 "右侧两格相对整行垂直居中" (附录 A Q52 A); 新版本行末尾的 "更新" 按钮只在同一行放得下时显示 (T49 修订, 附录 A Q92); 文字列 (`text_area`) 是一个可点的无障碍焦点 (点按 = 详情), 其中的 "更新", 主操作与 "更多" 各自是焦点 | P8.1 (已定) |
| T34 | 行与页面顶部的胶囊与边距 (附录 A Q54 - Q57): 标题行角标与描述 (含下载状态行) 的文字距行右缘 16dp, 两格仍距 8dp; "更新" 胶囊与文字行同高, 可点高度 32dp 由 `item_middle_area` 的触摸代理提供 (新版本行隐藏时撤掉); 分类标签为 32dp 可点范围内的 24dp 胶囊; "全部更新" 横幅最小高 32dp. 改写 Q53 A 的 "胶囊高 24dp" | P8.1, P8.3 (已定) |
| T35 | 应用更新的键与 "再点即安装": 资产有 `digest` 时以 SHA-256 为键, 命中由共用库只重算哈希; 没有 digest 时以 URL 为键, 已完成的包由下载器按 `meta.json` 记下的 SHA-256 本地重算, 不发条件请求 (D20 的 0 次请求), 不符即 `discardFile` 并重新下载 | P11.2 (已定) |
| T36 | 自检顺序 非 APK -> 包名 -> 签名证书 -> versionCode, 比插件的包检查严: 安装包或已安装宿主的证书任一方读不出即拒绝 (有交集才通过, 兼容证书轮换历史); 不通过立即 `store.remove`, 失败详情写明原因; 通过后把从安装包读到的 versionCode 写回 extras (`version.properties` 的 `VERSION_BUILD` 可能高于发布包) | P11.2 (已定) |
| T37 | 应用更新的保留规则: INSTALLED = 已安装的 versionCode 不低于包; SUPERSEDED = 检查得到的最新版本的版本名与包不同且 versionCode 更高, 并且 5 分钟内没用过 (同一版本名不删, 避免 `VERSION_BUILD` 递增误删); 其余用共用库默认 (7 天, `.part` 3 天, 不限总量). 清理时机: 主页启动时 (与自动检查更新开关无关) 与每次检查得到版本后 | P11.2 (已定) |
| T38 | "应用在前台" = 宿主有处于 resumed 的活动 (宿主自己的 `AutoJs.instance.appUtils.currentActivity`, resume 时设置, pause 时清空), 改写 T22 的 "进程生命周期不低于 STARTED" (附录 A 有记录): `ProcessLifecycleOwner` 不在编译类路径上, 不为此新增依赖; Android 7.x 上进程重要性会把前台服务算作前台 | P11.2 (已定) |
| T39 | 界面接线: 进度框是 `DialogFragment` (旋转后重建并订阅状态流, 返回键 = "后台下载"); 关于页 "检查更新" 按钮的文字跟随状态 (下载中 N% / 校验中 / 安装更新 / 更新失败), 不是空闲时点按打开对应界面 (进度框 / 安装 / 失败详情); 更新对话框在已下载时主按钮为 "安装", 菜单首项 "保存到 Download"; 主页提示条为 "新版本已下载" + "安装" | P11.3 (已定) |
| T40 | "保存到 Download" 的文件名用资产名; API 29 及以上经 MediaStore (`IS_PENDING`, 查回系统给的实际文件名), 以下用 `createNewFile` 依次尝试 `名称 (1).apk`, `名称 (2).apk` ... 不覆盖已有文件, 写完通知媒体扫描; 没有存储权限时请求权限, 授权后再点一次 | P11.4 (已定) |
| T41 | 更新源覆盖入口 = debug 源码集的 `AppUpdateSourceOverride` 读 `files/app_update_source_override.json` (`versionPropertiesUrl`, `apiBaseUrl`, `owner`, `repo`); release 源码集的同名对象恒为 null, 不访问文件. 证明: `AppUpdateSourceOverrideSourceTest` (文件名只出现在 `src/debug`), `AppUpdateSourceOverrideReleaseTest` (testRelease 里有效文件也返回 null) | P11.6 (已定) |
| T42 | 安装包的签名证书只在 `PluginPackageVerifier.readArchive` 一处读取 (Q65 A): API 28 起先用 `GET_SIGNING_CERTIFICATES`, 读不出签名者时再用 `GET_SIGNATURES` 读一次 (`archiveSignerSha256`, 回退时 logcat `PluginPackageVerifier` 记一行). 受影响的是 Android 9 与 10 (临时 AVD 实测: API 28 / 29 不给 `signingInfo`, 同一次读取的 `signatures` 也为空; API 30 - 33 给). 读出的签名者参与全部证书检查; 两种方式都读不出时语义不变 (UndeclaredSigner 与 SignatureMismatch 跳过, `requireOfficialSigner` 与应用更新拒绝), 不放宽. 应用更新经 `AppUpdateArchive.of` 使用它, T36 的自带回退删除, 只剩一处实现. 已安装包的读取 (`readInstalled`) 不变 (已安装包有 `signingInfo`). 局限: 密钥轮换过的安装包, `GET_SIGNATURES` 只给最早的证书, 索引只声明当前证书时 Android 9 / 10 上会判为 UndeclaredSigner; 2026-11-17 官方索引 302 个安装包都只声明官方证书 31a681fc..., 没有轮换 | Q65 (已定) |
| T43 | 多列的预加载与回收池: 单列保持第一期的预加载 10 行, 视口就绪 8 行; 多列为 (屏高 / 89dp 向上取整 + 1, 至多 10) 个网格行 x 列数, 视口就绪至多 8 个网格行 x 列数; 回收池 max(3 x 列数, 5) | P9.3 (已定) |
| T44 | 安装向导的宽度 (附录 A Q59 A): `PluginInstallWizardWidth` 在屏宽不小于 840dp 时取屏宽的 90% (上限 1200dp), 更窄时恢复 MaterialDialog 的宽度; 窗口每次布局时核对 (主页旋转不重建对话框) | P9.5 (已定) |
| T45 | 网格分隔线 (附录 A Q58 A): `ColumnGridDividers` 可指定取线的主题, 插件中心独立页与主页插件标签都取 `AppTheme` 的线 (独立页自身的 `AppTheme.Settings` 把 `listDivider` 设为无尺寸的颜色, 原来单列也看不到线); 行间线同原 `DividerItemDecoration`, 列间线画在非末列单元格的 end 边 | P9.3 (已定) |
| T46 | 网格的格数与行高: `ColumnGridLayoutManager` 在每次布局前按列表宽度, 设置与横竖改格数, 不重新绑定; GridLayoutManager 只重新测量请求布局的单元格, 所以同一网格行有单元格高度变化时把同行其他单元格一起 `forceLayout`; 行根 `TopAlignedRowLayout` (插件行与向导行) 被网格拉高时内容按自然高度排在顶部 | P9.3 (已定) |
| T47 | 模型与字体的共用库暂存 (T20 的实际做法): 各自仓库根目录下的 `.downloads/` (`codegen_models/.downloads`, `ace_fonts/.downloads`; 与仓库同一文件系统, 改名落库; 点开头, 避开两边的孤立目录清理), 未下完的部分按共用库默认的 `Limits` 清理 (`.part` 3 天, 闲置 7 天, 不限总量; 每个进程在下载器构造时清理一次, 落库成功的条目当场删除); 一个下载器实例一个 `DownloadStore` 与一个 `DownloadFetcher`, 不加进程级静态表; 生产里不记下载日志 (同旧实现); 共用库的 `meta.json` 不登记到 `JsonFileStores` (该守卫按源码扫描, 共用库在 plugin-api 模块) | P12.1 / P12.2 (已定) |
| T48 | 三个插件接入共用库的实际做法 (T31, T32): AAR 的来源与 SHA-256 记在锁文件 (3-Macaw Speech `locks/host-api-aars.lock`, 3-Stone AI `libs/SHA256SUMS`) 或 `app/build.gradle.kts` 的注释 (Ace Editor 没有锁文件; 共用库重新产出 AAR 时三处都要改); 各自用继承 `HttpURLConnection` 的包装把传输接到共用库 (Ace `FontSourceConnections` 同宿主, Macaw `TransportUrlConnection` 接自己的 `HttpTransport`, 3-Stone AI `PolicyRedirectConnection` 逐跳检查重定向白名单); Ace 的 `FontDownloader` 比宿主多保留 `3b4c0c6` 的 "失败通知前先删 part" (插件既有单测断言它, 宿主照搬后两处才完全同源); 3-Stone AI 关掉共用库的时间上限, 以 `Rule` 只保留当前模型的部分文件 (同 1.7.0, 代价是放弃下载又不点取消时部分文件一直占空间); targetSdk 37 的插件做本机 HTTP 设备测试时, 要么在 debug 源集只放行 127.0.0.1 的明文 (Ace), 要么在测试进程内起回环服务 (3-Stone AI) | P13 (已定) |
| T49 | 窄单元格与更新入口 (附录 A Q92 - Q95): 单元格窄于 260dp (`PluginCenterRowCompaction.NARROW_BELOW_DP`; 360dp 手机固定 2 列的 180dp 单元格是, P9.4 的 300dp 及以上不是) 时, 行在测量前 (`TopAlignedRowLayout.beforeMeasure`) 省略图标 (文字从行内边距开始), 主操作格, "可更新" 提示与 "新安装" / "启用失败" 提示, 180dp 单元格的版本行由约 5dp 增至约 125dp, 放不下的版本与作者以省略号截断; 主操作成为 "更多" 的第一项: 已安装为可勾选的 "已启用" (勾选标记取主题色, 同 `ThemeColorMenuCheckBox`; 点按切换隐藏的开关, 由开关上报), 未安装为 "安装" (随下载按钮的状态: 安装 / 取消下载 / 安装 / 安装中 (不可点) / 下载失败, 查看原因; 不能安装的行 (第 8 节的 `PluginCenterRowLock`) 中置灰); 未安装的插件在版本号前显示下载标记 (宽高为文字大小的 0.92 倍, 主题色, 不改变行高; 不能安装的行中置灰; Q95). 与宽度无关: "更新" 按钮只在新版本行中完整版本文字之后放得下时显示, 不再换行 (`PluginCenterUpdateLine`); 有更新时新旧版本两行, 右上角 "可更新" 提示 (窄单元格中没有, 32dp 可点高度) 与 "更多" 中 "设置" 之后, "详情" 之前的 "更新" 项都执行按钮的回调, 名称与可点随按钮的状态 (更新 / 取消下载 / 安装 / 安装中不可点, 降级为重新安装; 菜单与无障碍名称写全 "取消下载"; Q93); "更多" 的菜单项顺序因此为 (窄单元格的主操作), 设置, 更新, 详情, 卸载 (补充 T25); 标题在每种单元格中以颜色表示状态: 新安装取主题色, 启用失败取警示色 (二者按与背景的对比度 4.5 调整; 警示色与主题色的 CIE76 色差小于 35 时依次改用紫红 #C2185B, 蓝紫 #5E35B1, `PluginCenterTitleColors`), 停用时为文字色 60%, 宽单元格的 "新安装" / "启用失败" 提示取同样的颜色. 修订 T33 的 "行窄时按钮换到新版本号的下一行" | P9.4 / Q92 (已定) |

T18 - T20 的实际情况与出入 (P10 完成, 由 P11 回填):

- T18: (1) 类名不是 "去掉 Plugin 前缀", 而是 `Download*` (`DownloadStore`, `DownloadFetcher`, `DownloadMeta`, `DownloadKey`, `DownloadRetention`, `DownloadRequest`, `DownloadFailure`, `DownloadOutcome`, `DownloadListener`), 因为模型, 字体与应用更新都不是 "package"; (2) 宿主 `C/download/` 的五个类保留原名与原有成员 (含嵌套类型), 由封装与库的同名类型互转, 第一期单测一行未改; (3) 宿主专有逻辑经 `DownloadStore.MetaPolicy` (`accepts` / `holds` / `onCommit`) 与 `DownloadRetention.Rule` 接入; (4) 核心类依赖 kotlinx-coroutines-core 1.9.0 (`api`), JSON 用 `org.json`, 单测加 `libs.org.json`.
- T19: (1) 换镜像的条件比原文宽: 一个 URL 的重试用尽, 或任何不可重试的失败 (404 等 HTTP 错误, 新下载的大小或哈希不符, 安全异常等) 都换下一个, 取消除外; (2) `meta.json` 新增通用字段 `sourceUrl` (磁盘上字节与验证头的来源), 第一期写的文件没有它时按 `url`; (3) "整包重下一次且只一次" 按整个请求计, 不按镜像计; (4) 边角变化: 键是 SHA-256 的 `.part` 若下载中途索引换了地址, 第一期带旧 `If-Range` 请求新地址, 现在按跨镜像续传 (不带 `If-Range`, 最终 SHA-256 兜底); (5) 宿主插件中心只用单个 URL, 宿主的 `PluginPackageFetcher.Failure` 不含 `mirrors`.
- T20: 根目录, 文件名, `Limits`, `Rule` 都由调用方给; 库的 `Limits` 默认 7 天 / `.part` 3 天 / 不限总量 / 5 分钟内用过的不驱逐, 插件中心照旧传 2 GiB. 应用更新的实际用法: 根目录 `cacheDir/app_update/`, 文件名 `update.apk`, 规则见 T37.

### 6.5 红线补充 (第 4 节的 9 条继续有效)

10. 第一期的行为不回退: P10 抽取后插件中心的全部单测与 P1.7 / P2.4 / P3.3 的设备场景口径不变.
11. 不动脚本 API 的下载行为与 AutoJs4 Runtime 的旧下载代码 (D16).
12. 插件仓库: 只提交自己的文件; 推送, 打 tag, 发布与索引登记按 D27 的授权进行, 没有授权的先停下来问.
13. 应用更新安装包的自检 (包名, 签名证书, 版本) 不得省略; 调试用的更新源覆盖入口不得进入 release 构建.

### 6.6 阶段任务

批次划分 (批次号接第一期): 批次 6 = P8 与 P10 并行 (文件不重叠); 批次 7 = P9 (依赖 P8), P11 与 P12 (依赖 P10) 三张卡并行; 批次 8 = P13 的三张卡并行 (三个仓库; 依赖 P10, Ace Editor 另依赖 P12.2); 批次 9 = P14. 同一批里只有一张卡改本文件, 其余把结论写看板, 由下一批指定的卡回填勾选.

### P8 行重新设计, 进度环与 FAB 图标 (批次 6, 与 P10 并行; 批次 6 里本文件的唯一写者; 设备: 临时 AVD + Redmi 22120RN86C 与 63751f63 走查, 点按由维护者完成)

文件边界: `res/layout/plugin_center_recycler_view_item.xml`, `plugin_center_item_download_ring.xml`, `plugin_center_item_download_status.xml`, `res/values/dimens.xml`, 新的 "更多" 菜单资源, `C/PluginCenterItemViewHolder.kt`, `C/PluginCenterItemViewPreloader.kt`, `C/PluginCenterRowDownloadPolicy.kt` (需要时), `C/PluginCenterFragment.kt` (只接 "更多" 的回调), `J/ui/main/plugin/PluginFloatingActionMenu.java` 与新图标, 四个设备测试类, `tools/plugin-center/` 里按视图 id 找按钮的步骤. 不碰 `C/download/` (P10 的范围) 与列表的布局管理器 (P9).

- [x] P8.1 新行布局 (D17, T25): 取消操作行与分隔线, 右侧固定 [主操作][更多], 新版本行末尾的 "更新" 小按钮. 验收: 设备测试断言未安装 / 已安装无更新无设置 / 已安装可更新有设置三种行以及下载中各状态下, "更多" 的左右边界与主操作格的中心 x 在所有行相同, 且行内不再有 `ll_actions`; 三种行的行高回填附录 B (预期已安装行比第一期少约 44dp); Redmi (720 px 宽) 与 AVD 的截图入证据. 完成于 `c461cfde8`, `897bcf473`: 行布局按 Q52 A / T33, 文字列 `text_area` (标题行, 版本行, 新版本行 `update_line`, 作者, 描述, 下载状态行) 加版本行与作者行右侧的两格 `primary_action` (宽度取开关与 36dp 中较大者) 与 `more` (36dp); 布局里已无 `ll_actions` 与分隔线; 维护者审阅时追加的边距与胶囊 (Q54 - Q57, T34): 角标与描述距边 16dp, "更新" 胶囊与文字行同高, 分类标签 24dp 胶囊, "全部更新" 横幅 32dp. 两格在三种行, 下载各状态与字体 0.85 / 1.0 / 1.3 下都是 (959, 1058, 895) px (`PluginCenterPresentationDeviceTest#rowsHaveTheSameTwoCellsAndOnlyTheActionsThatApply`, `PluginCenterActionPositionDeviceTest#everyKindOfRowKeepsTheTwoCellsInPlaceAndMoreShowsWhatApplies`, `tools/plugin-center/p8_rows_check.py rows`); 行高 246 / 246 / 295 px, 已安装行与可更新行都比第一期少 115 px (约 42dp), 见附录 B. 真机: 63751f63 (OPD2413, 2400 x 3392) 走查 11 行两格坐标一致, "更多" 菜单截图 (截于 Q54 - Q57 之前); Redmi 22120RN86C 当时被 3-probe 占用, 按维护者选择在 AVD 上以 720 x 1650 / 320dpi 模拟 (两格 (632, 704, 585) px, "更新" 换到新版本号下一行), Redmi 实机截图留给 P14 走查. 证据 `evidence/P8-pc2_p8_api33-6640-20261116.md`
- [x] P8.2 进度环与图标尺寸 (D18, T25). 验收: 设备测试断言环显示时其可见矩形等于自身边界 (不被父容器裁切), 四种状态图标的绘制尺寸相同; 字体缩放 0.85 / 1.0 / 1.3 三档各一张截图. 完成于 `c461cfde8`, `897bcf473`: 环与下载按钮同在 36dp 的主操作格内, `PluginCenterRowStateDeviceTest#aRowThatIsNotInstalledShowsEachDownloadState` 断言环的可见矩形等于自身边界, 下载 / 停止 / 安装 / 警告四种图标统一 24dp 资源与 6dp 内边距, 绘制尺寸同为 24dp (误差 <= 1.5 px); 字体 0.85 / 1.0 / 1.3 各有离屏渲染的全部状态图与真实列表截图. 证据 `evidence/P8-pc2_p8_api33-6640-20261116.md`
- [x] P8.3 "更新" 小按钮与下载状态: 文字随状态变化 (更新 / 取消下载 / 安装 / 安装中 / 重新安装), 失败时为警告色并可点开失败详情, "已下载" 徽标保留. 验收: `PluginCenterRowStateDeviceTest` 改写后通过 (未安装行各状态, 更新按钮各状态, 回收的行丢弃旧状态, 滚动后不串行); `PluginCenterRowDownloadPolicyTest` 通过. 完成于 `c461cfde8`, `897bcf473`: "更新" 为新版本号后的描边胶囊 (Q53 A), 与文字行同高 (Q55 A, 上下各 1dp), 可点高度 32dp 由 `item_middle_area` 的触摸代理提供, 可换行; 文字按状态 更新 / 取消下载 / 安装 / 安装中 / 重新安装, 失败时警示色并转给更新回调 (显示失败详情), "已下载" 徽标保留; 行的下载状态行不再单独响应点按. `PluginCenterRowStateDeviceTest` 改写为 6 例全部通过 (含胶囊高度与触摸代理范围), `PluginCenterRowDownloadPolicyTest` 通过. 证据 `evidence/P8-pc2_p8_api33-6640-20261116.md`
- [x] P8.4 "更多" 菜单 (T25): 设置 (有设置页时) / 详情 / 卸载, 各项触发原有回调; 无障碍描述含插件名; 未安装行按 Q49 的先行项只有详情. 验收: 设备测试断言三种行的菜单项集合与点按结果; TalkBack 焦点顺序为 标题区, 主操作, 更多. 完成于 `c461cfde8`, `897bcf473`: `C/PluginCenterRowMoreMenu.kt` 按行给出菜单项 (设置 / 详情 / 卸载, 未安装只有详情, Q49 A), 菜单 `res/menu/menu_plugin_center_item.xml`, 各项调用原有回调; "更多" 的无障碍说明 `text_plugin_more_cd` (11 种语言) 含插件名; 设备测试断言三种行的菜单项与 "设置" 打开插件设置页, 无障碍顺序 标题区, (更新), 主操作, 更多; 回收的行关闭旧菜单; 63751f63 上 3-Stone AI 的菜单为 设置 / 详情 / 卸载. 单测 `PluginCenterRowMoreMenuTest`. 证据 `evidence/P8-pc2_p8_api33-6640-20261116.md`
- [x] P8.5 测试与工具同步: `PluginCenterActionPositionDeviceTest` 改为断言两格位置一致, `PluginCenterPresentationDeviceTest` 的冷启动与滚动口径不回退并按新行高重算预加载数量, `rowsShowOnlyTheActionsThatApply` 按新行改写, `tools/plugin-center/*.py` 的相关步骤更新. 验收: 插件中心的设备测试类全部通过; P7.4 的 "下载中滚动" 场景重跑, 整表刷新 0 次. 完成于 `c461cfde8`, `897bcf473`: 三个设备测试类按新行改写 (`PluginCenterActionPositionDeviceTest` 新增两格位置断言, `PluginCenterPresentationDeviceTest` 的 `rowsShowOnlyTheActionsThatApply` 改为 `rowsHaveTheSameTwoCellsAndOnlyTheActionsThatApply`, 冷启动与滚动口径不变, 按新行高重算后预加载 10 行仍够, 数量不改), 共用的 `PluginCenterRowSheets.kt`; `tools/plugin-center/p3_rows_check.py` 探针加 more / cells / ringWhole, 新增 `p8_rows_check.py`, `tools/memory/ui_leak_walk.py` 改点文字列与 "更多" 菜单 (未在设备上重跑). 单测 75 类 409 例 0 失败; 设备 RowState 6, Presentation 6, ActionPosition 5, Category 9 (其中取证截图 1 例按设计跳过), UpdateAll 4, IconGesture 10, FAB 图标 1 全部通过 (UpdateAll 重跑前要清掉上一轮遗留的 alpha "检查更新" 开关, 见附录 B); P7.4 "下载中滚动" 在最终版式上重跑: 12.7 s 内滚动 10 次, 环 13 个值, 整表刷新 0 次. 证据 `evidence/P8-pc2_p8_api33-6640-20261116.md`
- [x] P8.6 FAB 菜单图标 (R5, T30). 验收: 截图里 5 个菜单图标的图形外接框高度相差不超过 2dp, 浅色与深色主题各一张; `ic_plugin_center_default` 的其他使用处截图无变化. 完成于 `c461cfde8`, `897bcf473`: `PluginFloatingActionMenu.ICONS` 换用三个菜单专用图标 (插头取 `ic_plugin_center_default` 的路径缩放到 17.5dp, 下载图标 23dp, 向导放大 1.1 倍), `ic_plugin_center_default` 其他使用处不变; `PluginFloatingActionMenuIconDeviceTest` 测得 5 个字形高度 16.00 / 17.45 / 17.09 / 17.09 / 16.36 dp, 差 1.45dp, 浅色与深色相同, 另有主页实拍两张. 证据 `evidence/P8-pc2_p8_api33-6640-20261116.md`
- [x] P8.7 changelog v6.8.1 (10 种语言): 把第一期 "行内按钮按状态显示" 一条改写为最终行为 (同一版本内不出现前后冲突的描述); FAB 图标过小若在已发布的 6.8.0 中存在则写一条 fix (用 `git blame` 与 v6.8.0 标签核对), 否则不写. 完成于 `c461cfde8`, `897bcf473`: 第一期 improvement "仅显示当前状态下可用的操作按钮" 一条改写为最终行为; FAB 图标过小自 `560a3567f` 起存在于 `v6.8.0`, 新增一条 fix; 进度环被裁切只出现在未发布的 6.8.1 开发版本中, 不写; Q54 - Q57 的边距与胶囊调整属于同一版本内未发布的界面, 不另写. 10 种语言, 运行了 `generate_markdown.py`, `check_translations.py --record-sync` 与 `tools/plugin-center/ascii_punctuation_check.py` (见附录 C).

### P9 多列显示 (批次 7, 依赖 P8; 不改本文件, 结论写看板, 勾选由 P14 回填; 设备: 临时 AVD (手机与平板两种尺寸) + 63751f63 平板横竖屏与 Redmi 走查)

文件边界: 共用列策略的新文件与 `J/ui/explorer/ExplorerColumnPolicy.kt`, `ExplorerColumnsDialog.kt` (只做提取), `C/PluginCenterFragment.kt` (布局管理器, 分隔线, 列数更新), `C/PluginCenterItemViewPreloader.kt`, 行布局的窄宽度适配, `C/wizard/PluginInstallWizardDialog.kt` 与 `PluginInstallWizardAdapter.kt`, `J/core/pref/keys/PluginCenterKeys.kt`, 插件中心设置页与溢出菜单, settings 的登记文件.

- [x] P9.1 共用列策略 (T26): 提取后文件管理器行为不变. 验收: 文件管理器既有的列相关单测与设备测试原样通过; 共用策略的单测覆盖 自动 (599dp 为 1 列, 600dp 起按最小列宽取整, 上限 4), 固定 1 - 4, 越界值按自动, 横竖判定与软键盘可见时沿用之前的判定. 完成于 `01a5ee7be` (pc2-p9-columns, 由 P14 回填): 共用 `J/ui/widget/ColumnPolicy.kt` (参数为每列最小宽度; 自动规则, 归一化, 横竖判定, 两个方向的列数) 与 `J/ui/widget/ColumnsDialog.kt`; `ExplorerColumnPolicy` 改为委托 (嵌套 typealias 保留原 API), `ExplorerColumnsDialog` 变为薄封装, `ExplorerPathMenuSections` 只做提取; 文件管理器的列相关单测 (`ExplorerColumnPolicyTest`, `ExplorerPathMenuSectionsTest`, `ExplorerKeysTest`) 原样通过, 文件管理器没有列相关的设备测试; 新单测 `ColumnPolicyTest` 7 例覆盖 599dp 为 1 列, 600dp 起每个最小列宽一列且至多 4 列, 固定 1 - 4 原样使用 (窄列表也是), 越界值按自动, 列表区域宽大于高为横屏且软键盘显示时沿用之前的判定, 内边距不影响列数, 两个方向的列数与摘要
- [x] P9.2 设置键与入口 (D19, T28): 两个设置键, 插件中心设置页一行 (副标题显示两个方向的实际列数), 列表溢出菜单 "列数", 两处打开同一个对话框. 验收: settings 的 `inventory.py --check` 通过, `SettingsDomainsTest` 通过; 新文案 11 个目录齐全 (能复用的不新增); 设备测试断言改设置后列表立即按新列数排列. 完成于 `01a5ee7be`, settings 清单 `643daf6ec`: 键 `PLUGIN_CENTER_COLUMNS_PORTRAIT` / `_LANDSCAPE` 加入 `PluginCenterKeys.kt` (取值复用 `key_explorer_columns_auto` / `_1` - `_4`, 默认同文件管理器), `classification.json` 与 `docs/settings/` 清单 (`inventory.py --check` 0 问题, `SettingsDomainsTest` 通过); 插件中心设置页 "显示" 分类末尾一行 `PluginCenterColumnsPreference` (key `plugin_center_columns`, 副标题为两个方向的实际列数), 独立页溢出菜单 "列数" (`action_columns`, 在筛选之后) 与主页插件标签的 "更多" 列表一项, 都打开共用对话框; 新文案只有 `description_plugin_center_columns_preference` (11 种语言, 600 / 320 / 4 为占位参数, 改选 Q50 不动文案), 其余复用文件管理器的; `PluginCenterColumnsDeviceTest#thePageItsMenuItemAndTheSettingsPageShareTheColumnSettings` 断言设置 1 - 4 列后列表立即重排, 菜单项选 2 列即生效, 设置页副标题一致
- [x] P9.3 列表改为网格 (T27): 独立页与主页插件标签; 列数随宽度, 设置, 旋转, 分屏更新且不重新绑定; 行间与列间分隔线, 单元格顶对齐; 预加载数量按 "视口行数 x 列数"; "新安装" 置顶后的滚动定位正确. 验收: 设备测试在手机与平板两种窗口尺寸上断言 自动与固定 1 - 4 列的实际列数, 旋转后按另一方向的设置; 多列下下载一个插件, 整表刷新 0 次, 只有所在网格行的高度变化; `PluginCenterPresentationDeviceTest` 的冷启动口径在 1 列下不回退, 多列的数字回填附录 B. 完成于 `01a5ee7be` (测试修复 `cae491bcd`): 独立页与主页插件标签改用 `J/ui/widget/ColumnGridLayoutManager.kt` (布局前按列表宽度, 设置与横竖改格数, 不重新绑定; 同一网格行有单元格变高或变矮时同行其他单元格一起重新测量, 见 T46), `ColumnGridDividers.kt` 画行间线与列间线 (独立页也用主页标签的线, Q58 A, T45), 行根换成 `TopAlignedRowLayout` (顶对齐); 预加载与回收池见 T43; `PluginCenterColumnsDeviceTest` 6 例 (手机与平板尺寸下自动与固定 1 - 4 列, 旋转后按另一方向的设置, 下载只改所在网格行的高度, 顶对齐, 窄单元格, 三处入口共用设置, 置顶的新安装插件在网格左上角) 与 `PluginCenterPresentationDeviceTest` (1 列冷启动口径不变) 通过; P7.4 下载中滚动在平板横屏 4 列上重跑, 整表刷新 0 次. 首轮设备测试抓到的缺陷 (单元格变矮后该网格行仍保持拉伸高度) 在提交前已修. `PluginCenterUpdateAllDeviceTest` 可在同一设备上连跑 (`cae491bcd`, 附录 B 第一期记录的遗留开关). 多列数字见附录 B, 证据 `evidence/P9-pc2_p9_api33-6640-20261117.md`
- [x] P9.4 窄单元格适配与最小列宽 (Q50): 标题, 徽标, "更新" 小按钮, 两格在窄宽度下不重叠不截断控件. 验收: 300 / 320 / 360dp 三种列宽下中文与英文长标题各一张截图, 连同 Q50 的选择题提交维护者 (先按 320dp 实施); 阿拉伯语 (RTL) 多列截图一张. 完成于 `01a5ee7be`, 证据 `643daf6ec`: `PluginCenterColumnsDeviceTest#narrowCellsKeepEveryControlAndTheEvidenceSheets` 断言窄单元格里控件不重叠, 两格完整; 300 / 320 / 360dp 中文与英文长标题截图 (`P9.4-*-cells-300-320-360-zh.png` / `-en.png`) 随 Q50 提交维护者, 维护者选 A 320dp (常量 `PluginCenterColumns.COLUMN_MIN_WIDTH_DP`): 300dp 时版本日期被截, 320dp 只截可更新行新版本的日期, 360dp 完整; 阿拉伯语多列截图 `P9.4-*-grid-ar-rtl.png`. 手机固定 2 列的 180dp 单元格由 Q92 补做 (pc2-q92-narrow-cells, `e451ea527`, T49): `PluginCenterColumnsDeviceTest` 加 180dp 用例, 证据 `evidence/Q92-pc2_q92_api33-6642-20261118.md`
- [x] P9.5 安装向导多列 (D25, T29). 验收: 平板尺寸上向导列表按设置分列, 分组标题占满整行, 勾选与预设功能不变; `PluginWizardSelectionDeviceTest` 中不受既有卡死影响的用例通过, 卡死的用例照附录 A 的记录处理 (不算本条目的失败). 完成于 `01a5ee7be`: 向导列表用同一列策略与设置, 按对话框里列表的宽度计算, 分类标题占满整行 (`PluginInstallWizardAdapter.gridLayoutManager`); 自动规则下约 563dp 的向导仍是 1 列, 维护者选 Q59 A: 屏宽不小于 840dp 时向导取屏宽 90% (上限 1200dp, T44); `PluginCenterColumnsDeviceTest#theWizardSplitsItsPluginsIntoColumnsWithTheHeadersAcross`, `PluginWizardDetailsDeviceTest` 2 / 2 通过; `PluginWizardSelectionDeviceTest` 的 `allProfiles...` 一例当时被首页欢迎提示条持续出帧卡住 (关掉提示条后 8 s 通过), 已由 `cc4d85d10` 修复, 卡死的 `manualSelection...` 一例照附录 A 处理. 真机: OPD2413 横屏向导 1162dp 3 列, Redmi 356dp 不加宽
- [x] P9.6 changelog v6.8.1 (10 种语言): 多列显示一条 (草稿见附录 C). 完成于 `643daf6ec`: feature 一条 (10 种语言), 放在分类筛选一条之后, 翻译基线已记录, `generate_markdown --check` 通过; P14.1 校对后措辞不变 (见附录 C)

### P10 共用下载库 (批次 6, 与 P8 并行; 不改本文件, 结论写看板, 勾选与 T18 - T20 的实际情况由 P11 回填; 设备: 临时 AVD)

文件边界: 新模块 `plugin-api/download-kit/`, `settings.gradle.kts` 与 `app/build.gradle.kts` 的模块接入, `C/download/PluginPackage{Key,Meta,Store,Fetcher,Retention,Stores}.kt` 及其单测, `tools/plugin-center/`. 不改 `PluginDownloadManager` / `PluginInstallCoordinator` / `PluginDownloads` 的对外接口, 不碰行布局与 `PluginCenterFragment.kt`.

- [x] P10.1 抽取 (D22, T18). 验收: 插件中心单测与 `StaticReferenceGuardTest` 全部原样通过 (只允许改 import 与类名); 共用库自带的单测覆盖 仓库命中与损坏, 续传 (206 校验, 200 从头, 416), 同键合并与取消, 保留规则; `:plugin-api:download-kit:assembleRelease` 产出 AAR, 其中不引用 `org.autojs.autojs.*`; `:app:assembleAppDebug` 通过. 完成于 `4ef5a2aa5` (pc2-p10-kit, 由 P11 回填): 新模块 `plugin-api/download-kit/` (包 `org.autojs.plugin.downloadkit`, 8 个源文件: `DownloadKey`, `DownloadMeta` + `DownloadJson`, `DownloadRequest`, `DownloadResults` (`DownloadFailure` / `DownloadFailureKind` / `DownloadOutcome`), `DownloadListener`, `DownloadStore`, `DownloadRetention`, `DownloadFetcher`; 6 个测试文件); 宿主 `PluginPackage{Key,Meta,Store,Fetcher,Retention}.kt` 改为薄封装, 第一期单测一行未改 (连 import 都没改), 新增 `PluginPackageStoreKitTest`; 共用库单测 46 例 0 失败, `download-kit-release.aar` 172058 B (classes.jar 94 项, 不引用 `org/autojs/autojs` 与 `android/`), 插件中心单测 + `StaticReferenceGuardTest` 74 类 407 例 0 失败, `:app:assembleAppDebug` 通过. T18 的出入见第 6.4 节 T18 后的说明
- [x] P10.2 多镜像 (T19). 验收: 单测用进程内 HTTP 服务覆盖 第一个镜像 404 即换第二个 / 第一个镜像中途断开且重试用尽后第二个镜像带 Range 续传且传输字节等于剩余部分 / 换镜像续传后哈希不符则整包重下一次且只一次 / 全部镜像失败时失败详情列出每个镜像 / 进度不回退. 完成于 `4ef5a2aa5`: 共用库 `DownloadMirrorsTest` 7 例覆盖验收的五项 (404 换镜像, 断开且重试用尽后第二个镜像带 Range 续传且传输字节等于剩余, 换镜像续传后哈希不符整包重下一次且只一次, 全部失败时 `failure.mirrors` 列出每个镜像, 进度不回退). 出入见 T19 后的说明
- [x] P10.3 仓库分域 (T20): 根目录与保留规则参数化. 验收: 单测覆盖两个根目录互不影响 (清理, 上限, 统计); 插件安装包仓库的保留行为与第一期相同 (`PluginPackageRetentionTest` 原样通过). 完成于 `4ef5a2aa5`: `DownloadStore(root, fileName, ...)` 与 `cleanup(limits, rule)` 由调用方给根目录, 文件名, `Limits` 与 `Rule`; `DownloadStoreDomainsTest` 4 例覆盖两个根目录互不影响 (清理, 上限, 统计, 持有); `PluginPackageRetentionTest` 原样通过. 应用更新的实际用法见 P11.2
- [x] P10.4 设备回归 (红线 10): `pc_device_check.py` 场景 a (再装 0 个 GET), b (续传字节等于剩余), c (改 1 字节检出), `p3_rows_check.py` 的 leave 与 resume 在临时 AVD 上 PASS. 证据入库. 完成于 `a41537b34`: 临时 AVD `pc2_p10_api33` 上场景 a (再装 0 个 GET, 命中 2 ms), b (续传 472068 B = 剩余), c (改 1 字节检出) 与 p3 的 leave (命中 3 ms), cancel, resume (续传 549211 B = 剩余) 全部 PASS; 工具修正: 场景 a 在包交给系统安装器后多等 5 s 再装 (`AndroidInstallRoute` 的 3 s 宽限期). 证据 `evidence/P10.4-pc2_p10_api33-6640-20261116.md`
- [x] P10.5 接入说明 `docs/plugin-center/download-kit.md`: 公开的类与用法 (单 URL, 多镜像, 仓库分域, 取消, 进度与失败详情), 插件接入步骤 (AAR 复制, 锁文件, 协程依赖), 与第一期类名的对照. 验收: P11 - P13 的卡片只读这份说明与代码即可接入 (由 P11 的子会话在结论里确认或列出缺的内容). 完成于 `f5b75dfc4`, P11 补充于本批提交: P11 只读这份说明与库的代码即完成接入 (应用更新的仓库, 取包器, 保留规则, 失败详情都照第 4 节与第 6 节写成), 结论是足够; 缺的 5 点已补进说明: 没有 SHA-256 时要求 0 次请求复用的做法 (4.1 末条), 根目录必须专用 (`cleanup` 删除非条目文件, 4.4), `usingKey` 是 inline 可包挂起调用 (4.4), 进程重启后从条目还原状态 (4.5), 单例不必放在 `core/` 下 (4.5); 第 6 节 P11 一条补了实际做法

### P11 应用更新改用共用库 (批次 7, 依赖 P10; 批次 7 里本文件的唯一写者, 回填 P10 的勾选; 设备: 临时 AVD API 33 与 API 24 或 28, 真机一台走查)

文件边界: `J/network/` (`UpdateChecker.java`, `github/`, `entity/VersionInfo.kt`, 新的应用更新下载类), 关于页与主页提示条里与更新有关的接线, 更新对话框, `J/network/download/DownloadManager.java` 与 `J/network/api/DownloadApi.java` (删除), `J/ui/common/ScriptOperations.java` (只删两个死方法), 应用更新的单测与设备工具. 不碰代码生成模型, 字体与插件中心的行.

- [x] P11.1 资产摘要与期望值 (T21): 解析 GitHub 资产的 `digest`. 验收: 单测用保存在测试资源里的真实 API 响应 (含有 digest 与没有 digest 的各一份) 覆盖两条路径; 实测 AutoJs6 最新发布的响应并把结论写进附录 B. 完成于 `4150456da`: `GitHubReleaseAsset` 解析 `digest` 并给出 `sha256` (只认 `sha256:` 加 64 位十六进制, 不分大小写, 其余为 null); `GitHubReleaseClient.create(context, apiBaseUrl)` 可换 API 地址 (P11.6 的覆盖入口用); `GitHubReleaseDigestTest` 3 例: 测试资源 `github/release-v6.8.0.json` (5 个资产都有 digest, 选中的 x86_64 包 36510786 B) 与 `release-v6.6.4.json` (6 个资产都为 null, 走 URL 键) 两份真实响应, 另 1 例覆盖格式不对的 digest. 实测: v6.7.0 起的资产都有 digest, 下载后的 SHA-256 与之一致 (附录 B)
- [x] P11.2 下载, 状态与自检 (D20, T20, T22): 进程级状态流, 独立根目录的仓库与保留规则, 下载后自检 (包名, 签名证书, 版本). 验收: 单测覆盖 状态迁移全路径 / 同一版本并发请求合并 / 自检三项各自拒绝并删包 / 装上后清理 / 出现更新的版本后旧包被删. 完成于 `4150456da`: 新包 `J/network/update/`: `AppUpdateDownloader` (纯 JVM 核心: 状态流, 键, 自检, 保留), `AppUpdates` (进程级单例与 Android 侧: 仓库根目录 `cacheDir/app_update/`, 文件名 `update.apk`, 前台判断 (T38), 经 `PackageInstallRouter.install` 安装, 主页启动时与每次检查后清理), `AppUpdateState`, `AppUpdateTarget`, `AppUpdatePackageCheck` (T36); `AppUpdateDownloaderTest` 13 例覆盖验收的五项 (空闲 -> 下载中 -> 校验中 -> 已下载 -> 前台安装, 后台时停在已下载且再装 0 个请求; 同一版本启动两次只发 1 个请求; 非 APK / 包名 / 证书 / versionCode 各自拒绝并删包, 证书任一方读不出也拒绝; 装上后删除; 出现更新的版本后删除), 另覆盖损坏重下, 无 digest 的 URL 键再装 0 个请求, 取消保留 `.part` 后重试带 Range 续传, 重启后找回已下载的包, 换版本替换正在进行的下载. Android 9 的安装包读不出 `signingInfo` 时回退 `GET_SIGNATURES` (P11.6 在 API 28 上发现; 插件中心的同一问题见 Q65)
- [x] P11.3 界面 (D20): 进度框增加 "后台下载"; 关于页的检查更新, 主页提示条, 更新对话框在 "已下载" 时显示安装而不是下载; 下载完成时应用在前台即进入安装, 否则停在已下载; 失败详情 (重试即续传, 用浏览器下载). 新文案 11 个目录. 验收: 设备场景 (见 P11.6) PASS; 旋转屏幕后进度框重新挂上状态. 完成于 `4150456da` (界面接线 T39): `AppUpdateUi` 的进度框是 `DialogFragment`, 按钮 [浏览器下载] ... [取消下载] [后台下载] (Q64 A, 返回键 = 后台下载); 关于页按钮文字跟随状态 (下载中 N% / 校验中 / 安装更新 / 更新失败); 更新对话框已下载时主按钮为 "安装", 主页提示条为 "新版本已下载" + "安装" (`UpdateChecker`); 失败详情沿用 feedback-680 的形式; 12 条新文案写全 11 个目录. 设备 (`ed2ba5be1`): API 33 上 background, away, rotate PASS (旋转后进度框重新挂上, 3 s 内 37 % -> 52 %), 浅色与深色截图; 关于页按钮宽 72dp, 按设备实测改短了 en, fr, es, ja, ko, ar 的按钮文字 (证据 "发现"). 主页提示条没有单独的设备场景 (与关于页, 更新对话框读同一状态, `UpdateChecker` 一处判断). 真机走查 (维护者点按, 2026-11-17): 63751f63 (英文) 关闭进度框后在前台下完即进入安装器, 取消后再装 0 个请求; Redmi (中文, 360dp) 离开期间下完不弹安装器, 回来按钮为 "安装更新", 经 3-Setup Installer 装上; 两台都以原 6641 为更新包, 装上后 md5 与备份一致 (证据 "真机走查")
- [x] P11.4 保存到 Download (D21, T23). 验收: API 29 及以上与以下各一台 AVD 上保存成功, 保存的文件与仓库里的 SHA-256 相同; 重名时不覆盖已有文件. 完成于 `4150456da` (`AppUpdateSaver`, T40), 设备 `ed2ba5be1`: API 33 (MediaStore) 与 API 28 (直接写文件) 各保存两次, 第二份为 `autojs6-v6.8.2-universal-p11 (1).apk`, 四份的 SHA-256 都与仓库相同 (`fa709dc5ebc0...`)
- [x] P11.5 删除旧下载代码: `DownloadManager.java`, `DownloadApi.java`, `ScriptOperations` 的 `download` / `temporarilyDownload`, 以及只为它们服务的资源与测试; Retrofit 依赖保留 (更新说明仍用). 验收: 仓库内 grep 无残留引用; `:app:assembleAppDebug` 与相关单测通过. 完成于 `4150456da`: 删除 `J/network/download/DownloadManager.java`, `DownloadFailedException.java`, `ProgressInfo.java`, `J/network/api/DownloadApi.java`, `ScriptOperations` 的两个方法与 `DownloadManagerCancelTest.kt`; `tools/memory/q54_residue_check.py` 用了 `DownloadManager` 的 download 用例一并移除 (docstring 记明); 旧文案都还有其他使用者, 不删资源. grep 只剩说明文字; 变基到 `a074eb80c` 后 `:app:assembleAppDebug` 与相关单测 (network.*, 插件中心 download.*, `StaticReferenceGuardTest`) 通过 (16 类 113 例 0 失败, 在该基线上以 `--rerun` 重跑)
- [x] P11.6 设备工具与证据 (红线 13): 仅 debug 构建可用的更新源覆盖入口, 指向 `tools/plugin-center` 的本机 HTTP 服务; 场景: 中断后续传 (传输字节等于剩余) / 关闭进度框后下载继续并在前台时进入安装 / 下完时不在前台则停在已下载, 再点 0 个 GET / 缓存文件改 1 字节被检出并重下 / 证书不同的包被拒绝. 验收: 五个场景 PASS, 证据入库; 单测或构建检查证明 release 构建不含覆盖入口. 完成于 `4150456da` (覆盖入口 T41) 与 `ed2ba5be1` (工具 `tools/plugin-center/p11_app_update_check.py`, 证据 `evidence/P11-pc2_p11-6640-20261117.md`): 临时 AVD `pc2_p11_api33` 上五个场景与 rotate, save 全部 PASS: 续传 206 `Range: bytes=20785424-` 传 31178136 B = 剩余; 18 % 时关闭进度框, 1 个 GET 传完后在前台进入安装器; 离开时停在已下载, 再点 0 个请求, 命中 54 ms; 改 1 字节被检出, 整包重下 1 个 GET; 证书不同的包被拒绝 (`SignerMismatch`) 并删除. `pc2_p11_api28` 上 away, save, signer PASS. release 不含覆盖入口: `AppUpdateSourceOverrideSourceTest` (覆盖文件名只出现在 `src/debug`, release 源码集的 `read` 恒为 null 且不访问文件) 与 `AppUpdateSourceOverrideReleaseTest` (`src/testRelease`, 有效的覆盖文件也返回 null; 在 `-PyoloR6ReleaseAndroidTest=true :app:testAppReleaseUnitTest` 下通过)
- [x] P11.7 changelog v6.8.1 (10 种语言): 应用更新下载一条 (草稿见附录 C). 完成于 `75dae176b`: improvement 一条, 10 种语言放在 "从 6.7 升级至 6.8" 一条之后, README 与 CHANGELOG 已生成, 翻译基线已记录; 定稿见附录 C

### P12 代码生成模型与 Ace 字体改用共用库 (批次 7, 依赖 P10; 不改本文件, 结论写看板, 勾选由 P14 回填; 设备: 临时 AVD)

文件边界: `J/core/accessibility/codegen/store/ModelDownloader.kt` 及其测试, `J/ui/edit/editor/ace/font/FontDownloader.kt` 及其测试, 必要时两者共用的 `FontDownloadSource` 抽象. 不改 `CodeGenModelsActivity`, 字体对话框, 编辑器与设置部署的界面逻辑 (D24).

- [x] P12.1 模型下载器换内核 (T24). 验收: 既有 `ModelDownloader` 单测通过; 新增单测覆盖 中断后只请求剩余字节 / 换镜像保留已下载部分 / 自动重试 / 取消后再下从断点继续 / 哈希不符拒绝落库; 模型页的安装, 更新, 切换逻辑不变 (既有测试通过). 完成于 `b38fb2c46` (共用库补上限), `5366c5df5` (pc2-p12-model-font, 由 P14 回填): `ModelDownloader` 保留 `ModelDownloadEvent`, 订阅与取消, 授权与提交校验, 内部改用共用库的 `DownloadStore` 与 `DownloadFetcher` (暂存与清理见 T47), 校验通过后仍经原有的 `installStaged` 落库; 既有 `ModelDownloaderTest` 通过, 只改 1 例 (第一个镜像给半截时先在同一镜像自动重试 2 次再换, T19 有意的变化), 新增 `p12_*` 5 例覆盖验收的五项; 共用库补 "已知大小时不读超过预期大小的字节" (声明长度过大的 200 应答在读正文前以 SIZE_MISMATCH 拒绝, 正文读过预期大小即停; 新单测 `DownloadSizeBoundTest` 4 例, 共用库 50 例), 插件中心只在错误路径上更早失败, 失败种类与可否重试不变; 模型页代码未改, 宿主 codegen / ace / 插件中心 / `StaticReferenceGuardTest` 145 类 918 例 0 失败
- [x] P12.2 字体下载器换内核 (T24). 验收: 既有 `FontDownloader` 单测通过; 新增单测同 P12.1; 三个入口 (字体对话框含 "全部下载", 编辑器, 设置部署) 行为不变. 完成于 `5366c5df5`: `FontDownloader` 同样换内核, 公开 API (`enqueue` / `cancel` / `close`, `FontDownloadEvent`, `FontMirrorsExhaustedException`) 不变; 传输仍经 `FontDownloadSource` (新增带请求头的 `open(url, headers)` 与 `responseCode` / `header` / `finalUrl`, 都有默认实现, 旧的假来源照样编译), 由 `FontSourceConnections` 适配为共用库要的 `HttpURLConnection`, 取消时关掉登记的连接 (立即结束, 保留 `.part`); 既有 `FontDownloaderTest` 通过, 改 1 例 (同一 SHA-256 的并发请求并入同一次传输, T5 有意的变化), 新 `FontDownloaderKitTest` 5 例 (续传 / 503 重试 / 换镜像 / 取消后续传 / 哈希不符); 三个入口的界面代码未改 (D24), 只经下载器的公开 API
- [x] P12.3 设备场景: 本机 HTTP 服务作镜像 (用现有的目录注入点或 debug 入口), 模型与字体各走 中断续传 / 第一个镜像失败换第二个. 验收: PASS, 请求序列 (Range 与传输字节) 写入证据. 完成于 `9f290c3c0`: 设备测试 `ModelFontDownloadDeviceTest` (4 例, 需 `-e p12Port`) 与 `tools/plugin-center/p12_model_font_check.py` 在临时 AVD `pc2_p12_api33` 上 4 例 PASS, 12 个请求: 模型与字体各走中断续传 (206 `Range` 带 `If-Range`, 传输字节 = 剩余) 与第一个镜像失败换第二个 (两次 503 后第二个镜像带 `Range` 不带 `If-Range` 接着已有字节); 请求序列见附录 B, 证据 `evidence/P12.3-pc2_p12_api33-6640-20261116.md`
- [x] P12.4 changelog v6.8.1 (10 种语言): 模型与字体下载一条 (草稿见附录 C). 完成于 `93743b0df`: improvement 一条 (10 种语言), 翻译基线已记录; P14.1 把它移到应用更新一条之后, 让插件中心的各条相邻 (见附录 C)

### P13 三个插件改用共用库并发版 (批次 8, 三张卡并行, 各在自己的仓库; 依赖 P10, Ace Editor 另依赖 P12.2; 宿主文件不改, 结论写看板, 勾选由 P14 回填)

每张卡的共同验收 (D27, T31, T32): 共用库 AAR 进 `libs/` (有锁文件的登记 SHA-256); 既有单测通过并新增续传与换镜像的用例; 设备上走通 中断续传 与 哈希不符被拒绝; changelog 10 种语言; 版本号按该仓库惯例加一; `prepush_check.py` 通过; 推送, tag, release 与官方索引登记完成 (授权见 D27), 发布的 versionCode 与索引提交 hash 写进看板.

- [x] P13.1 Ace Editor 插件的字体下载: 与 P12.2 保持同源 (两处的差异只在包名与导入). 完成于 Ace Editor `b9d833f` / `a9daece` (pc2-p13-ace, 由 P14 回填): `core/font/FontDownloader.kt` 为宿主 `5366c5df5` 的版本换包名, 另保留插件原有的 `3b4c0c6` "失败通知前先删 part" (7 行, 插件既有单测断言它; 与 "差异只在包名" 的出入见 T48); AAR `libs/download-kit.aar` (宿主 `b38fb2c46`, 172207 B, SHA-256 `31d4cdd1...5e81364`; 仓库没有锁文件, 记在 `app/build.gradle.kts` 注释与提交信息), 补 kotlinx-coroutines-core 1.9.0; 单测 +5 (`FontDownloaderKitTest`), 改 1 例 (T5), 全部 JVM 单测 39 类 193 例 0 失败; 设备 3 / 3 (中断续传, 换镜像, 哈希不符被拒绝); changelog 10 种语言; `prepush_check` 6 / 6, 维护者 2026-11-17 批准推送; 发布 v2.50.0 (versionCode 423, tag `a9daece`, 2026-11-17), 官方索引 `d2731ef`, 发版记录 `d032ba6`
- [x] P13.2 3-Macaw Speech 的模型下载: `Downloader` 内部改用共用库, `fetch` 的签名与错误码不变; 旧的未完成文件按 Q51 处理. 完成于 3-Macaw Speech `bbeda79` (pc2-p13-macaw, 由 P14 回填): `Downloader` 内部改用共用库, `TransportUrlConnection` 把库的 `open` 接到插件自己的 `HttpTransport` (网络策略与 API 24 锁定的 ISRG Root X1 不变), `fetch` 的签名, 取消与错误码不变; Q51 A: 1.6.0 的未完成文件经 `importPartial` 导入续传, 在 XQ-AT72 的 1.6.0 -> 1.6.1 真实升级上验证; AAR 登记在 `locks/host-api-aars.lock`; 临时 AVD API 33 与 API 24 上本机 HTTP 四项与真实 GitHub 暂停续传通过; changelog 10 种语言; 发布 1.6.1 (versionCode 196, tag `bbeda79`, 2026-11-17, 连同本卡之前的 `09d5108` 前台服务修复), 证据 `59bedb3`, 官方索引 `234243f`; 维护者在该会话内拍板 Q80 A, Q81 B (附录 A)
- [x] P13.3 3-Stone AI 的模型下载: 传输与暂存改用共用库, 状态机与协调器的对外行为不变; 旧的未完成文件按 Q51 处理; 设备验证用小模型或本机 HTTP 服务, 不要求下完 GB 级模型. 完成于 3-Stone AI `d8dde3e` (pc2-p13-stone, 由 P14 回填): 新 `download/ModelDownloadStorage.kt` (仓库, 抓取, 旧文件导入, 交接, 保留) 与 `ModelDownloadTransport.kt` (`PolicyRedirectConnection` 逐跳检查重定向白名单), 删除旧的 `ModelDownloadHttpClient` / `ModelDownloadTransfer`; 状态机与协调器的对外行为不变, 共用库自动重试期间显示 "连接中"; Q51 A: `models/.download-<sha>.part` 在冷启动恢复与每次开始下载前经 `importPartial` 导入; 保留规则沿用 1.7.0 (关掉共用库的时间上限, 以 `Rule` 只保留当前模型的部分文件, T48); 单测 694 例 0 失败 (+14 `ModelDownloadStorageTest`, -9 旧传输层); 设备 `ModelDownloadDeviceTest` 6 / 6 (测试进程内的本机 HTTP 服务, 不下 GB 级模型); changelog 10 种语言; 维护者 2026-11-17 批准推送; 发布 1.7.1 (versionCode 359, tag `d8dde3e`, 2026-11-17), 官方索引 `117f927`, 发布记录 `6b23421`; 共用库的缺口见附录 A 的 "共用库的已知局限"

### P14 收口 (批次 9, 依赖 P9, P11, P12, P13; 本文件唯一写者, 回填 P9, P12, P13 的勾选; 设备: Redmi 22120RN86C + 63751f63, 点按由维护者完成)

- [x] P14.1 changelog 合并校对: v6.8.1 中本主题的条目按最终行为合并, 10 种语言一致, 重新生成并通过检查. 完成于 `67f96bebd` (由 P14 回填): 第二期写入的条目都已是最终行为, 10 种语言的数字一致; "代码生成模型与编辑器字体下载" 一条移到应用更新一条之后, 让插件中心的各条相邻, 日文 "两格" 一条改一处措辞; 第三期的条目未动; `check_translations.py --record-sync` 10 种语言 OK, `generate_markdown.py` 写入与 `--check` 均 MARKDOWN_OK 22, ASCII 标点检查 0 问题 (见附录 C)
- [x] P14.2 文档: 文档站与离线文档里介绍插件中心与应用更新的页面, changelog 同步 (按各仓库的语言集合), 生成并本地提交. 完成 (文档站 `bf02020` / `f486ee3` / `5dd4dfa`, 离线文档 `9c6e1d2`, 均只本地): `plugins.md` 的插件设置页入口改为列表项 "更多" 菜单 > "设置", `ai.md` 3-Stone AI 启动页的路径加 "更多", `upgradeTo68.md` 注明更新插件时经新版本号后的 "更新" 按钮, `progress.md` 一行; 文档 changelog 10 种语言 update 一条 (紧接 P7.2 那条); 全量生成, 离线同步脚本自增文档站 versionCode 244 与离线文档 VERSION_BUILD 316; `generate_markdown --check`, `normalize-markdown --check`, `--verify-offline` 通过. 应用更新, 多列与 FAB 菜单没有专门的文档页, 不新增
- [x] P14.3 回归与真机走查: 插件中心的全部设备测试类通过; 两台真机上走 新行与 "更多" 菜单 / 多列 (平板横竖屏, 手机固定 2 列) / FAB 菜单图标 / 应用更新的进度框与后台下载 (用 debug 覆盖入口) / 安装一个插件 (取消后再装 0 次下载). 证据入库. 完成 (证据 `evidence/P14-pc2_p14-20261118.md` 与同名前缀 15 张截图): 临时 AVD API 33 上插件中心 10 个设备测试类 49 通过, 1 跳过 (取证截图, 按设计), 0 失败 (`PluginWizardSelectionDeviceTest` 的 manualSelection 用例仍按附录 A 的注记卡死, allProfiles 通过); AVD 补充回归: p12 工具 4 / 4, `pc_device_check` a / b / c 3 / 3 (取消后再装 0 个 GET, 续传只补剩余字节, 改 1 字节整包重下), `ui_leak_walk.py` 的插件标签与插件中心各 3 轮 0 泄漏 (P8 遗留); 两台真机 (Redmi 22120RN86C 中文 360dp, OPD2413 平板英文) 走查新行, "更多" 菜单, 多列 (平板自动竖屏 2 列, 横屏 4 列; 手机固定 2 列), FAB 菜单图标, 取消后再装 0 次下载 (平板命中校验 2 ms; Redmi 经 3-Setup Installer 静默安装, 没有可取消的界面), 应用更新的进度框与后台下载 (各 1 个 GET 传完, 装回原 6642, md5 与备份一致). 发现: 手机固定 2 列时单元格只有 180dp, 版本行, "更新" 按钮与作者行被挤没, 登记 Q92 待拍板; 3-Setup Installer 把成功的安装报告为取消 (三次, 属于该插件, 列为后续事项, 宿主回到列表后自行纠正)
- [x] P14.4 清理与交接: 临时 AVD 与设备上的测试文件清理; 未推送提交清单 (宿主, 文档类仓库, 三个插件的发布情况) 写入看板; 本文件头部写明第二期完成. 完成: 临时 AVD `pc2_p14_api33` 已关闭并删除; 两台真机的更新源覆盖, 宿主更新仓库, `adb reverse` 规则, 测试插件 Java Libraries 与本次工具目录已清理, 宿主回到原 6642; 未推送清单 (宿主第二期的提交与 P14 的提交, 文档站, 离线文档; 三个插件已推送, 发布并登记索引) 写入看板 "子会话结果"; 本文件头部写明第二期完成; 笔记目录里三个插件共用的 AAR 与其 `.sha256` 已删除

## 7. 第三期: 插件设置页, 使用说明, 发行历史, 关于页, 设置页桥接 (2026-11-17 立项)

第 1 - 6 节与各附录继续有效, 本节的编号接着排: 决策 D28 起, 派生决策 T50 起, 阶段 P15 起, 待决 Q100 起 (T42 - T49 与 Q75 - Q95 留给第二期的批次 8 / 9). 本节自带待决, 数字, changelog 草稿与文件地图 (7.7 - 7.10), 第三期的写者只改第 7 节, 不改第 6 节与附录 A - D (第二期的 P14 与 pc2-q65-signer 在改它们), 提交时只暂存自己的 hunk. 每条的验收同样包含第 5 节开头的四条; 改到插件仓库的条目另按该仓库的检查 (单测, `generate_markdown.py --check`, `prepush_check.py`) 与多语言集合. 目标版本: 宿主 6.8.1.

一句话: 插件的通用设置页理顺分区并补上 "发行历史" 与 "关于插件与开发者"; 使用说明页可以分别复制内容, Markdown 与代码, 59 份使用说明按 "功能与用法" 重写; 发行历史保留两套界面并各自统一 (宿主的经典页, 插件自带的 M3 页); 有自定义设置页的三个插件与通用设置页互相可达.

### 7.1 需求 (维护者 2026-11-17; 原话与两轮选择题在笔记 brief.md "第三期" 各节)

- R6 通用设置页增加 "发行历史" 入口, 放在 "管理已忽略更新" 下方 (现在只有可更新的插件能从更新对话框进入).
- R7 没有启动器入口的插件, "显示启动器图标" 为关闭且不可用, 子标题提示该插件没有启动器图标.
- R8 "隐藏插件" 反转为 "显示插件" (默认开启).
- R9 "变体优先级" 放到 "更新" 上方, 让 "更新" 与 "关于" 相连.
- R10 "关于" 分区增加 "关于插件与开发者": 展示插件与开发者的基本信息, 可跳转 GitHub 项目页 (参照宿主的 "关于应用与开发者").
- R11 使用说明页的复制按钮移入溢出菜单并拆成 "复制内容" (不含 Markdown 语法), "复制 Markdown", "复制代码" (复选框对话框, 默认全选, 右上角菜单有全选类操作, 按两个换行拼合).
- R12 使用说明的内容重写: 突出功能与使用方式, 去掉内部实现细节与版本迭代叙述.
- R13 发行历史页: 标题 "发行历史", 子标题插件名; 页面布局与风格统一, 3-Maple Image 的页面符合要求 (除标题外).
- R14 3-Adapt A11y 的 "高级保护": 去掉按钮下方的解释 (点击后查看); 改名 "高级保护 (Android 17+)" 且仅 Android 17 及以上显示; 归入 "安全" 分区 (在 "显示" 与 "变体优先级" 之后, "更新" 之前).
- R15 有自定义设置页的插件 (如 MCP Server): 自定义页与通用设置页的溢出菜单里各有一项跳到对方; 插件中心 "设置" 默认进自定义页 (保持现状). (Q119: 通用设置页一侧只用 "启动 > 打开插件设置页" 一行, 不设菜单项.)

### 7.2 现状与证据 (细节与行号见笔记 research-08 / 09 / 10 / 11)

- 通用设置页完全由宿主渲染 (`center/PluginSettingsActivity`, `center/PluginSettingsFragment`, 官方与第三方两份 XML), 没有溢出菜单. 分区: 启动, 显示, 更新, 变体优先级 (官方) 或 挂载 (第三方), Bun 宿主能力 (仅 Bun Runtime), 关于; "高级保护" 是宿主按包名追加在整页末尾的一项, 摘要里带一整段解释.
- 启动器入口: `PluginLauncherIconController.components(includeDisabled = true)` 为空即插件没有启动器入口; 现状下开关仍可拨动, 摘要显示 "允许此插件显示在启动器中".
- 自定义设置页只有三个插件有 (清单 meta-data `org.autojs.plugin.SETTINGS_ACTION`): MCP Server, 3-Shell Terminal, 3-Stove Agent; 插件中心 "设置" 对这三个包名硬编码分流, 所以它们平时进不到通用设置页. 三个页面都是 View 写的, 没有溢出菜单. 通用设置页没有导出; 插件打开宿主页面的先例是 Batch Rename 的 `org.autojs.autojs6.action.RENAME_HISTORY`.
- 发行历史有两套: (甲) 宿主的 `DisplayReleaseHistoryActivity` 插件模式 (可折叠卡片, 类别筛选; 标题 "<插件名> - 发行历史"; 在线取各仓库默认分支的 `CHANGELOG-<语言>.md`; 唯一入口是更新对话框的中性按钮); (乙) 28 个插件自带的页面, 实现分五类 (弹窗显示原文 5 个, 同模板 Compose 7 个, 各自实现的 11 个, WebView 3 个, 其他 2 个; P19 更正 (Q115): "各自实现的 11 个" 里只有 3-Maple Image 是 Compose, 其余 10 个是 View, 所以 28 个里有 Compose 的只有 8 个, 按 Q102 B 要引入 Compose 的是 20 个). CHANGELOG 写法: 54 个仓库标准, 4 个用 `_日期_` 与 `-` 条目 (APK Inspector, File Inspector, 3-Color Picker, 3-Stack Archive), 1 个用小节标题且无类别标签 (3-Adapt A11y).
- 使用说明在各插件 APK 的 `res/raw*/plugin_instruction.md` (52 个仓库, 各 11 个目录), 由各仓库 `.python/generate_markdown.py` 从 `.readme/` 的 10 种语言文案生成, 现为 README 的节选 (带版本迭代, 验收过程, 内部实现). 7 个已发布插件没有使用说明: Ace Editor, Java / Kotlin / Lua / Python Runtime, R8 Compiler, TypeScript Engine. 使用说明页的复制按钮只复制 JavaScript 代码块.
- 官方索引每条有 `repository {owner, name}`, `author`, `collaborators`, 宿主尚未解析 `repository`. 行菜单的 "详情" 对话框已列出 16 项键值信息.
- Android 17 = API 37; 预置 AVD `AVD_API_36.1_16K` 与 `AVD_API_37.1_16K`. `AdvancedProtectionManager` 自 API 36 起可用.

### 7.3 固定决策 (2026-11-17 维护者拍板, 不再重新讨论)

| 编号 | 决策 |
|---|---|
| D28 | 主题归属: 第三期全部留在 plugin-center (本节), 与第二期由同一个调度会话调度. |
| D29 | 发行历史保留两套界面并各自统一 (为以后的 "主题" 功能预留, 见 ui-theme 的立项前调研): 经典样式 = 宿主的通用页 (可折叠 / 展开), 更新对话框的 "发行历史" 按钮与通用设置页的新入口都进这一页, 它不改成 Maple 的布局; M3 样式 = 插件自带的页面, 以 3-Maple Image 为样板统一, 并与各插件自己的设置页风格一致. 两套的标题都是 "发行历史", 子标题为插件名. |
| D30 | 28 个插件自带页统一后都做到发版并登记官方索引 (非推荐项; 推荐是只提交并随下次发版, 维护者选了都发版, 不要建议改回). |
| D31 | 使用说明范围: 现有 52 份全部重写, 并给 7 个没有使用说明的已发布插件新写, 共 59 份, 10 种语言 (选择题里写的 53 / 60 是统计多算了一个仓库的缓存副本). |
| D32 | 使用说明的送达: 随各插件的下一个版本带出, 不为使用说明专门发版; 因 D30 要发版的 28 个插件顺带带上, 其余 31 个仓库只提交. |
| D33 | 使用说明的推进: 先写写作规范并重写 3 份样板 (简体中文与英文) 请维护者审, 定稿后补齐 10 种语言, 再按插件族并行铺开其余 56 份. |
| D34 | "关于插件与开发者" 是独立页面 (简版关于页): 顶部插件图标, 名称, 版本与包名; 开发者卡片 (开发者, 有合作者时列出); 功能按钮 "GitHub 项目页", "反馈问题", "发行历史", "详细信息" (打开现有的详情对话框). 不重复键值清单. |
| D35 | "复制代码" 列出所有围栏代码块 (不限 JavaScript), 每项显示语言标记, 首行与行数, 默认全选; 对话框右上角菜单为全选, 取消全选, 反选; 没有代码块时菜单项置灰; "复制" 按两个换行拼合. |

### 7.4 派生技术决策 (可在推翻点之前推翻; 推翻要登记到 7.7 并说明理由)

| 编号 | 决策 | 推翻点 |
|---|---|---|
| T50 | 通用设置页的分区顺序. 官方: 启动, 显示, 变体优先级, Bun 宿主能力, 安全, 更新, 关于. 第三方: 启动, 显示, 挂载, 更新, 关于. "更新" 与 "关于" 始终相连且在最后. 实际 (P15.1): 第三方的 XML 也有 "安全" 分区 (在 "挂载" 之后, "更新" 之前), 与官方一样只在 3-Adapt A11y 且 API >= 37 时保留 (改动前高级保护按包名追加, 不分来源); 分区的 key 写在 XML, 代码只移除不出现的分区, 不再追加条目. | P15.1 |
| T51 | 启动器入口用 `PluginLauncherIconController` 新增的 `hasLauncherEntry(context, pkg)` 判断 (含被禁用的组件; 空 = 没有入口). 没有入口时开关为关闭且不可用 (标题, 摘要, 开关都按不可用着色), 摘要为新文案 "此插件没有启动器图标"; 有入口时行为不变. | P15.2 |
| T52 | "显示插件" 只反转界面 (`isChecked = !hidden`), `PluginVisibilityStore` 的存储与 "管理已隐藏插件" 不变; 关闭时沿用现有的确认框, 摘要沿用 `summary_plugin_visibility_shown / hidden`. | P15.3 |
| T53 | "安全" 是新分区, 目前只有 3-Adapt A11y 在 `SDK_INT >= 37` 时出现 (分区内没有条目时整个分区不出现). "高级保护 (Android 17+)" 一行没有摘要, 点击弹出对话框显示状态 (已开启 / 已关闭 / 无法读取) 与原解释. 维护者 2026-11-18 修订: 行的摘要直接显示当前状态 (已开启 / 已关闭 / 无法读取, 不含解释), 每次刷新摘要时重读, 页面在前台期间经 `AdvancedProtectionManager` 的回调随系统状态更新; 对话框不变. | P15.4 |
| T54 | 经典发行历史页 (插件模式) 的标题为 "发行历史", 子标题为插件名, 做法同 `PluginInstructionActivity`; 宿主自己的发行历史不变. 解析另认 `_yyyy/mm/dd_` 形式的日期行 (已发布的旧版本里有 4 个插件这样写). | P16.3 |
| T55 | 按包名打开经典页: 先读已安装插件 APK 内置的 `assets/doc/CHANGELOG-<语言>.md` (当前语言, 再 en) 立即显示, 再在线取默认分支的文件补上更新的版本; 在线地址由索引的 `repository` 拼出, 没有时用任一发行条目的 `changelogUrl` 换算. 两者都没有时, 通用设置页的 "发行历史" 行不可用并说明. 更新对话框的入口保持现有参数. | P16.4 |
| T56 | 索引条目新增 `repository` (解析, 缓存的编码与解码); 提供 "按包名取索引缓存条目" 的入口供关于页与发行历史行共用. 第三方条目没有 `repository` 时从 `changelogUrl` 或安装包地址推断 GitHub 仓库, 推断不出就不显示 "GitHub 项目页" 与 "反馈问题". | P16.4 |
| T57 | "复制内容" 取渲染后的纯文本 (WebView 的 `document.body.innerText`); "复制 Markdown" 取原文; 代码块用现有的围栏正则提取. | P16.1 |
| T58 | 桥接的宿主入口: 导出一个受 `org.autojs.permission.PLUGIN` 保护的 Activity, action `org.autojs.autojs6.action.PLUGIN_SETTINGS`, extra 为插件自己的包名; 宿主核对该包已安装且是被识别的插件后打开它的通用设置页 (标题与来源由宿主解析), 其余一律拒绝. 插件侧照 Batch Rename 的 `HostRenameHistory`: 解析不到该 action (旧宿主) 时不显示菜单项. | P17.4 |
| T59 | 通用设置页的溢出菜单只在 `PluginSettingsEntryResolver` 解析到自定义页时出现一项 "打开插件设置页" (Q100 B), 打开自定义页; 从自定义页跳过来再跳回去时不叠加新的页面实例 (回到已有的那一个). 插件中心 "设置" 对三个插件的分流不变 (R15). P17 实际 (Q119, 维护者 2026-11-18 看截图后): 自定义页存在时 "启动 > 打开插件设置页" 一行一定存在, 去掉菜单项, 通用设置页不设溢出菜单; 不叠加改由该行实现 (T66). | P17.3 |
| T60 | 插件自带的 M3 发行历史页的规范写在工作区根的 `AUTOJS6_PLUGIN_RELEASE_HISTORY_AGENTS.md` (P19 产出, 与其他跨仓库规范同处). P19.2 修订 (维护者 2026-11-18 审阅 3-Maple Image 样板两轮后): 独立页面而不是弹窗; 标题 "发行历史" + 子标题插件名; 每个版本一组, 版本头可展开 / 收起 (收起时显示日期与各类别的条目数, 展开后每个类别只标注一次, 各条前为绘制的圆点), 最新一版默认展开 (Q117 A), 顶栏有 "展开全部 / 收起全部"; 读内置 CHANGELOG (当前语言, 再 en), 只认标准写法; 加载失败显示空状态; 只用 Compose Material 3 实现 (Q102 B, Q115 A: 没有 Compose 的 20 个插件为此引入 Compose), 主题与该插件自己的设置页同源; 平板不限宽 (Q116 A). 不抽共用库 (各插件主题不同), 各仓库照规范实现. | P19.2 |
| T61 | CHANGELOG 写法统一: 5 个不标准的仓库 (APK Inspector, File Inspector, 3-Color Picker, 3-Stack Archive, 3-Adapt A11y) 在各自的 P21 卡片里把生成格式改为标准写法 (`# vX` 或 `## vX`, `###### 日期`, 带类别标签的条目), 3-Adapt A11y 的条目补上类别标签. | P21 各卡 |
| T62 | 使用说明的写作规范写在工作区根的 `AUTOJS6_PLUGIN_INSTRUCTION_AGENTS.md` (P18 产出). 各仓库给使用说明单独的文案字段与骨架, 不再借用 README 的字段; README 不改; 生成物仍由各仓库的生成脚本产出并通过 `--check`. 骨架: 这个插件做什么; 怎样开始用; 主要功能与入口; 脚本里怎么用 (有脚本接口的给最短示例); 需要的 AutoJs6 版本与权限; 常见问题 (可选). 不写: 版本迭代叙述, 验收与证据, 内部类名与协议, 改名与迁移史, 构建号. | P18.1 |
| T64 | 桥接入口不核对调用方身份: signature 级的 `org.autojs.permission.PLUGIN` 已把调用方限定为与宿主同签名的应用, 普通 `startActivity` 也拿不到调用方包名; 入口为插件中心列出的任一已安装插件 (含已隐藏与旧版插件) 打开通用设置页, 一个官方插件可以打开另一个插件的设置页. 拒绝时宿主自己 toast, 结果码只是附带信息. | P21.8 |
| T65 | 契约常量放在 common-plugin-api 的 `AutoJs6PluginSettingsPageContract` (action, 权限, extra `packageName` / `error`, 两个错误码), 照 `AutoJs6CreateScriptContract` 的先例不提高 mavenVersion (1.1.1); 已发布的 1.1.1 没有这些常量, P21.8 的三个插件直接写字面值 (文档站给出完整示例). | P21.8 |
| T66 | 不叠加的做法: 通用页 ("启动 > 打开插件设置页" 一行) 打开自定义页时一律加 `FLAG_ACTIVITY_CLEAR_TOP | FLAG_ACTIVITY_SINGLE_TOP` (同一任务里已有该页就回到它并关掉其上的通用页, 没有就新开); 跳板只在 "同一任务里最近打开的通用设置页属于该包" 时才对通用页加同样的标志 (`PluginSettingsNavigation` 登记已打开的通用页与 taskId), 否则新开一页, 以免把别处打开的通用页清掉. 插件的自定义页保持 standard launchMode, 不设 taskAffinity. | P21.8 |
| T67 | "关于插件与开发者" 一行没有摘要 (与宿主 "关于应用与开发者" 一致); "发行历史" 一行没有数据时标题与摘要置灰但仍可点击, 点击提示原因 (同 "跳转到启动页" 一行), 是否可用在进页面后于后台判断, 判断完成前按可用显示. | P17.1 |
| T68 | 不可用的开关行与 "跳转到启动页" 观感一致 (Q120): 没有启动器入口时的 "显示启动器图标" 与全局关闭时的 "自动检查插件更新" 不再设 `isEnabled = false` (`ThemeColorSwitchPreference` 会对禁用的行整体再乘 0.58 透明度, 叠在着色助手的灰色上更浅), 只用三个着色助手按不可用着色, 变更监听拒绝改动并 toast 摘要里的原因; 隐藏 / 显示启动器图标进行中的短暂禁用不变. 修订 T51 的 "不可用" 为 "不可改动". | P15.2 |
| T69 | Q107 只改工具栏溢出菜单共用的 `AppTheme.PopupOverlay` (亮色 `android:textColorPrimary` 换成禁用 38 % 的颜色选择器 `res/color/popup_overlay_text_primary.xml`). 其他弹出主题不改: 主页 (`PopupMenuTheme`) 没有溢出菜单; 符号设置页 (`PopupMenuTheme`) 的菜单没有禁用项; 编辑器 (`EditorPopupMenuTheme`) 的菜单标题由 `EditorChromePalette.applyTo` 在 onPrepareOptionsMenu 之后按可用状态上色 (禁用 43 %, 子菜单同样), 本来就置灰. | Q107 |
| T63 | 插件发版 (D30): 每个仓库一版, 同时带上 M3 发行历史页, 重写的使用说明与 (三个插件的) 桥接菜单; 版本号按各仓库惯例取下一个修订号, 仓库里已有未发布版本时并入它. 推送, 打 tag, 发布与索引登记前逐仓库问维护者 (3-Macaw Speech 有常设推送授权); 索引登记按并发经验逐条比对. 发版前查看该仓库里其他会话的在途改动 (图标重新设计, 3-probe, 第二期批次 8), 有则先问. | P21 各卡 |

### 7.5 红线补充 (第 4 节与 6.5 的 13 条继续有效)

14. 宿主的经典发行历史页不改布局, 不去掉折叠与筛选 (D29); 插件自带页不改成跳转宿主页 (插件可以脱离宿主运行).
15. 插件中心 "设置" 对 MCP Server, 3-Shell Terminal, 3-Stove Agent 的默认去向不变 (R15); `PluginVisibilityStore` 与启动器图标的存储格式不变.
16. 导出的通用设置页入口只能打开 "已安装且被识别的插件" 的通用设置页, 不接受组件名或其他页面; 其余宿主页面不因此导出.
17. 使用说明重写不改 README 与 CHANGELOG 的内容; 生成物不手改.
18. 插件仓库: 只提交自己的文件; 没有授权不推送, 不打 tag, 不发布 (T63).
19. "高级保护" 只报告系统的全局状态, 不声称某个服务已被限制 (沿用 `AdvancedProtectionNotice` 的口径).

### 7.6 阶段任务

批次划分 (批次号接第二期, 批次 8 / 9 属于第二期): 批次 10 = P15, P16, P18, P19 四张卡并行 (P15 与 P16 都在宿主但源文件不重叠, 只有语言文件与 changelog 共用); 批次 11 = P17 (依赖 P15, P16) 与 P20 的三张卡 (依赖 P18 定稿); 批次 12 起 = P21 的九张卡, 每批至多四张 (依赖 P18, P19; P21.8 另依赖 P17; 含 3-Macaw Speech 与 3-Stone AI 的两张在第二期批次 8 结束之后); 最后一批 = P22. 同一批里只有一张卡改本节 (批次 10 是 P15, 批次 11 是 P17, 之后是 P22), 其余把结论写看板, 勾选由下一张写者回填. 界面类条目做完要给截图 (亮 / 暗, 中 / 英), 拿不准的带截图用选择题问维护者.

### P15 通用设置页 (批次 10, 与 P16 并行; 批次 10 里本节的唯一写者; 文件: `PluginSettingsFragment`, 两份设置页 XML, `PluginLauncherIconController`; 设备: 临时 AVD API 33 或 35, 预置的 `AVD_API_36.1_16K` 与 `AVD_API_37.1_16K`)

- [x] P15.1 分区顺序按 T50 调整 (官方与第三方两份 XML, 以及代码里追加条目的位置). 验收: 有变体优先级的插件 (同引擎已装 >= 2 个), Bun Runtime, 一个第三方插件, 一个普通官方插件四种情况下的分区顺序与 T50 一致, "更新" 与 "关于" 相连. 完成于 `5c2427de3`: 两份 XML 的分区都有 key (`category_launch`, `category_show`, `category_variant_priority`, `category_bun_host_capabilities`, `category_auto_mount`, `category_security`, `category_updates`, `category_about`), 顺序按 T50 (第三方的 "安全" 见 T50 实际); `PluginSettingsFragment` 删掉按包名追加高级保护的代码, 只移除不出现的分区. `PluginSettingsLayoutTest` 核对两份 XML 的顺序; 设备测试 4 例 (普通官方插件, 同引擎 2 个的变体优先级, Bun Runtime, 第三方) 在 API 35 / 36.1 / 37.1 通过 (Bun Runtime 只装在 API 35, 另两台按 assume 跳过)
- [x] P15.2 没有启动器入口的插件 (T51): 开关关闭且不可用, 摘要提示没有启动器图标; 有入口的插件 (含图标被隐藏的) 行为不变. 验收: 单测覆盖 "没有入口 / 有入口且显示 / 有入口但被隐藏" 三种情况; 设备上各找一个插件截图. 完成于 `5c2427de3`: `PluginLauncherIconController.hasLauncherEntry` (含被禁用的组件), `PluginLauncherIconPolicy.row` 给出行状态 (没有入口 = 关闭, 不可用, 摘要 `summary_plugin_launcher_icon_unavailable`), 标题, 摘要与开关用 `PreferenceUtils` 的三个着色助手; 隐藏 / 显示进行中开关保持不可用 (`launcherIconBusy`), 结束后按新状态刷新. 单测 `PluginLauncherIconPolicyTest` 新增 3 例; 设备上 Pinyin (没有入口), 3-Adapt A11y (有入口且显示), 测试包的启动器别名 (有入口, 经 `su` 隐藏) 各有截图
- [x] P15.3 "隐藏插件" 改为 "显示插件" (T52): 默认开启; 关闭时弹现有确认框, 确认后插件从列表隐藏; 再打开即恢复; 插件中心设置页的 "管理已隐藏插件" 一致. 验收: 设备测试走一遍关闭与恢复; 旧数据 (已隐藏的插件) 升级后开关为关闭. 完成于 `5c2427de3`: 标题 `text_show_plugin` (删去只在两份 XML 用的 `text_hide_plugin`), `isChecked = !hidden`, 关闭时弹原确认框 (取消不改存储), 存储与 "管理已隐藏插件" 不变 (R15). 设备测试: 关闭 -> 确认 -> `PluginVisibilityStore` 记为隐藏且 `listHidden` 含该插件 -> 再打开即恢复; 先写入隐藏记录 (与 6.8.0 同一存储) 再打开页面, 开关为关闭
- [x] P15.4 "安全" 分区与 "高级保护 (Android 17+)" (T53): 仅 3-Adapt A11y 且 API 37 及以上出现, 位置在 "更新" 之前; 行内没有解释文字, 点击后对话框显示状态与解释. 验收: `AVD_API_36.1_16K` 上不出现 "安全" 分区, `AVD_API_37.1_16K` 上出现并截图; 其他插件在两台上都不出现. 完成于 `5c2427de3`: `AdvancedProtectionNotice` 改为 `appliesTo(包名, SDK)` (门槛 `MIN_SHOWN_SDK = 37`), `isEnabled` 与 `details` (首行 "当前状态: 已开启 / 已关闭 / 无法读取", 空一行后为原解释); 对话框标题 "高级保护", 按钮 "关闭"; 只报告系统全局状态 (R19). `AVD_API_36.1_16K` 上没有 "安全", `AVD_API_37.1_16K` 上有 (状态 "已关闭"), 两台上其他插件都没有. 2026-11-18 维护者要求把状态显示在行的摘要 (T53 修订), 完成于 `9ca4931f7` (代码与设备测试) 与 `a2d111c30` (changelog 10 种语言改写): `AdvancedProtectionNotice.statusText` / `watch`, 设备测试改为断言摘要等于当前状态; `AVD_API_37.1_16K` 上摘要为 "已关闭", 证据 `evidence/P15-avd37-6642-20261118-security-summary.md`
- [x] P15.5 文案 11 种语言, 单测与设备测试 (新的通用设置页设备测试类, 覆盖 P15.1 - P15.4), changelog v6.8.1 (10 种语言), 截图证据写入 `docs/plugin-center/evidence/`. 完成于 `5c2427de3` (文案 5 条新增 1 条删除, 11 个 values 目录; 单测 `PluginSettingsLayoutTest` 5 例; 设备测试 `PluginSettingsPageDeviceTest` 10 例), `3c46c7e93` (changelog 两条 improvement, 10 种语言, 定稿见 7.9) 与本节的证据 `evidence/P15-pc3_p15-6642-20261117.md` (5 张对照图, 亮 / 暗, 中 / 英). 设备测试在 `pc3_p15_api35` (中英, 亮暗), `AVD_API_36.1_16K`, `AVD_API_37.1_16K` 上整类 10 / 10 通过; 单测按第 5 节 (插件中心全部与 `StaticReferenceGuardTest`) 77 类 424 例 0 失败, 翻译, 生成与 ASCII 标点检查通过

### P16 三个子页面 (批次 10, 与 P15 并行; 不改本节, 结论写看板, 勾选由 P17 回填; 文件: `PluginInstructionActivity` 与其菜单, `DisplayReleaseHistoryActivity`, `ReleaseHistoryRepository`, 新的关于页, `PluginIndexRepository` / `PluginIndexEntry`; 不改 `PluginSettingsFragment` 与设置页 XML; 设备: 临时 AVD)

- [x] P16.1 使用说明页的溢出菜单 (R11, T57): "复制内容", "复制 Markdown", "复制代码" 三项, 工具栏上不再有常显的复制图标. 验收: 三项各复制一次, 剪贴板内容分别为纯文本 (无 Markdown 记号), 原文, 所选代码. 完成于 `5f41602c0`: 菜单 `menu_plugin_instruction.xml` 三项; "复制内容" 取渲染后页面的 `document.body.innerText`, "复制 Markdown" 取原文; 内容未加载时三项都不可用. 设备上三种复制都通过 (内容 1588 字符, 无 Markdown 记号; Markdown 1757 字符, 等于原文; 代码 3 块按两个换行拼合). 禁用项的置灰先在页内用颜色 span 实现, Q107 A 后由 P17 改为共用样式并删去 span
- [x] P16.2 "复制代码" 对话框 (D35): 所有围栏代码块各一项, 默认全选, 右上角菜单全选 / 取消全选 / 反选, "复制" 按两个换行拼合; 只有一个代码块时也弹对话框; 没有代码块时菜单项置灰. 对话框里代码块多时可滚动, 每项不超过两行. 验收: 单测覆盖提取 (不同语言标记, 无标记, 波浪线围栏, 空代码块); 设备上用 0 / 1 / 多个代码块的说明各截图. 完成于 `5f41602c0`: `PluginInstructionCodeBlocks` (逐行解析, 反引号与波浪线围栏, 有缩进的开围栏去掉同等缩进, 未闭合时到文末, 空白块不列出) 与 `PluginInstructionCopyCodeDialog` (每行复选框, 首行单行省略, 下方小字为语言与行数; 菜单全选 / 取消全选 / 反选; 没有勾选时 "复制" 不可用); 单测覆盖提取的各种写法; 设备上 3 / 1 / 0 个代码块各有截图 (0 个时 "复制代码" 不可用)
- [x] P16.3 经典发行历史页的标题与子标题 (T54), 解析兼容 `_日期_` 行. 验收: 插件模式标题 "发行历史", 子标题插件名; 宿主自己的发行历史页不变; `ReleaseHistoryRepositoryTest` 增加 `_日期_` 的用例. 完成于 `5f41602c0`: 插件模式标题 `text_release_history`, 子标题插件名, 宿主自己的页面没有子标题 (不变); `_yyyy/mm/dd_` 行作为日期, `ReleaseHistoryRepositoryTest` 增加用例
- [x] P16.4 按包名打开经典页与索引的 `repository` (T55, T56): 新的启动入口 (包名, 标题, 来源); 先内置后在线; 没有数据时返回 "不可用" 供调用方置灰. 验收: 离线时已安装的官方插件能看到内置的发行历史; 联网后补上更新的版本且不重复; 单测覆盖地址换算与缓存往返. 完成于 `5f41602c0`: 入口 `DisplayReleaseHistoryActivity.launchPluginPackage(context, packageName, title, source)`; 数据来源 `PluginReleaseHistorySources` (先读已安装 APK 的 `assets/doc/CHANGELOG-<语言>.md`, 再 en, 再无后缀; 在线地址由索引 `repository` 拼出, 没有时由发行条目的 `changelogUrl` 换算; `isAvailable` 只读 APK 与索引缓存, 不联网); `PluginIndexEntry.repository` 的解析与缓存往返; `PluginIndexRepository.getCachedEntry` (不按启用的来源过滤, Q108 A); `PluginGitHubRepository` (第三方由 `changelogUrl` 或 `/releases/download/` 地址推断, 排除第三方索引仓库 Auto.js-SDK-Plugins-Garage 自身). 设备上离线只显示内置版本, 联网 2.7 - 4 秒补齐 9 个版本, 无重复
- [x] P16.5 "关于插件与开发者" 页面 (D34): 入口函数 (包名, 标题, 来源); 四个按钮, 没有仓库地址时隐藏 "GitHub 项目页" 与 "反馈问题", 没有发行历史数据时 "发行历史" 不可用. 验收: 官方插件, 第三方插件 (无仓库地址), 未在索引里的本地插件三种情况截图; 宽屏不拉伸变形. 完成于 `5f41602c0`: `PluginAboutActivity.launch(context, packageName, title, source)` (不导出); 图标与插件中心一致, 开发者行 (开发者在前, 合作者去重; 名字为合法 GitHub 账号且有仓库时可点), 四个按钮 (没有仓库时隐藏 GitHub 与反馈; 没有发行历史时置灰, 点击说明原因; "详细信息" 打开只读的详情对话框, 含已隐藏与旧版 SDK 插件). 官方, 第三方 (无仓库, 字母头像), 不在索引 (作者未知, 发行历史置灰) 三种截图; 宽屏 1280dp 时开发者行 480dp 居中
- [x] P16.6 文案 11 种语言, 单测, changelog v6.8.1 (10 种语言), 截图证据. 完成于 `5f41602c0` (文案 10 条与 plurals `text_n_lines`, 删去 `text_no_js_code_to_copy`, 11 个 values 目录; 单测 5 个文件 43 例), `7fbb47ec7` (changelog 两条 improvement, 10 种语言, 定稿见 7.9) 与 `f1b89a5f7` (检查脚本 `tools/plugin-center/p16_pages_check.py`, 证据 `evidence/P16-pc3_p16_api35-6642-20261117.md` 与 5 张拼图, 中 / 英, 亮 / 暗)

### P17 接线与桥接的宿主侧 (批次 11, 依赖 P15 与 P16; 批次 11 里本节的唯一写者, 回填 P16, P18, P19 的勾选; 文件: `PluginSettingsActivity`, `PluginSettingsFragment`, 设置页 XML, `AndroidManifest.xml`; 设备: 临时 AVD + 一台真机走查)

- [x] P17.1 "更新" 分区在 "管理已忽略更新" 下方增加 "发行历史" (R6), 打开 P16.4 的入口; 没有数据时该行不可用并说明. 完成于 `5a68dc5d6`: "更新" 分区 `plugin_ignored_versions` 之后新行 `plugin_release_history` (标题 `text_release_history`, 摘要新文案 `summary_plugin_release_history`); 进页面后在后台判断 `PluginReleaseHistorySources.isAvailable`, 不可用时标题与摘要置灰 (沿用 "跳转到启动页" 一行的着色助手), 摘要为 `text_plugin_release_history_unavailable`, 点击提示原因 (T67); 可用时打开 `DisplayReleaseHistoryActivity.launchPluginPackage`. 单测 `PluginSettingsLayoutTest` 增加两份 XML 的 "更新" 分区顺序; 设备上 `everyRowWorksFromBothEntries` 在两种入口下都打开发行历史页, 摘要按是否有数据 (P17.5).
- [x] P17.2 "关于" 分区增加 "关于插件与开发者" (R10), 打开 P16.5 的页面; 位置在 "插件使用说明" 之后. 完成于 `5a68dc5d6`: "关于" 分区 `plugin_instruction_view` 之后新行 `plugin_about` (标题 `text_about_plugin_and_developer`, 没有摘要, 与宿主 "关于应用与开发者" 一致, T67), 点击打开 `PluginAboutActivity.launch`. 单测覆盖两份 XML 的 "关于" 分区顺序; 设备上两种入口都打开关于页 (P17.5)
- [x] P17.3 通用设置页的溢出菜单 (T59): 有自定义设置页的插件出现一项 "打开插件设置页" (Q100 B); 其余插件没有溢出菜单. 现有的 "启动 > 打开插件设置页" 一行保留 (Q101 A), 于是页面上有同名的一行与一个菜单项: 做完带截图给维护者看. 完成于 `5a68dc5d6`: 先按 T59 做了只在解析到自定义页时出现的菜单项, 维护者看截图后决定去掉 (Q119): 自定义页存在时 "启动 > 打开插件设置页" 一行一定存在, 所以通用设置页不设溢出菜单, 该行是去插件自定义页的唯一入口. 该行用 `PluginSettingsNavigation.openOwnSettingsPage` 打开自定义页并加 `FLAG_ACTIVITY_CLEAR_TOP | FLAG_ACTIVITY_SINGLE_TOP`, 通用页 `onNewIntent` 换包时替换内容 (T66). 设备上 `theRowIsTheOnlyWayToThePluginPage` (MCP Server 与 Pinyin 的通用设置页都没有溢出菜单按钮, 只有 MCP Server 有该行), `backFromThePluginPageReturnsToTheSameSettingsPage` 与 `theRowReturnsToThePluginPageItCameFrom` (回到同一 ActivityRecord, 不叠加) 通过. 同批按维护者意见改了不可用行的观感 (Q120, T68).
- [x] P17.4 导出的通用设置页入口 (T58) 与校验; 文档站的插件开发文档补充该约定 (按文档站已有的语言集合), 本地提交. 验收: 设备测试用一个测试包调用: 已识别的插件包名可打开, 未安装或非插件的包名被拒绝; 未持有插件权限的调用被系统拒绝. 完成于 `5a68dc5d6`: `PluginSettingsBridgeActivity` (透明, noHistory, excludeFromRecents, exported, `android:permission="org.autojs.permission.PLUGIN"`, intent-filter 只有该 action 与 DEFAULT); 只读 extra `packageName` (`PluginSettingsBridgeRequest.packageNameOf`: 字符串, 合法包名, 不超过 255 字符), 在后台用 `PluginCenterViewModel().snapshotItems(includeHidden = true, includeLegacy = true)` 找已安装条目, 找到按 "带条目" 入口打开 (标题, 来源, 引擎数由宿主取), 否则 toast `text_plugin_settings_request_refused` 并 `RESULT_CANCELED` + extra `error` (`INVALID_REQUEST` / `NOT_A_PLUGIN`); 不核对调用方身份 (T64). 契约常量在 common-plugin-api `AutoJs6PluginSettingsPageContract` (T65). 红线 16: 单测 `PluginSettingsBridgeRequestTest` 解析清单, 只有跳板导出, 通用设置页, 使用说明页, 关于页, 变体优先级页与发行历史页都不导出且没有 intent-filter. 设备: `theActionResolvesToTheProtectedBridgeOnly`, `aRecognizedPluginOpensItsSettingsPage` (`RESULT_OK`), `anythingButAnInstalledPluginIsRefused` (未安装的包, `com.android.shell`, 宿主自己为 `NOT_A_PLUGIN`; 组件名, 非字符串 extra, 没有 extra 为 `INVALID_REQUEST`), `aCallerWithoutThePluginPermissionIsRefusedBySystem` ("Permission Denial") 通过, 检查脚本 `resolve` 与 `deny` 在 AVD 与真机上都 PASS. 文档站 `api/plugins.md` 新增 "从插件打开插件设置页" 一节 (文档站正文只有简体中文, changelog 10 种语言), 提交 `5c2582d` (新增一节) 与生成 `7ddf2e0`, Q119 后修订 `8f615af` 与生成 `023c8dd`, 离线同步 `5ec1aee` (versionCode 246); 离线文档插件 `5fef80f` (VERSION_BUILD 320, `--verify-offline` 通过); 均只本地.
- [x] P17.5 走查与回归: 通用设置页的设备测试类与 `tools/plugin-center/` 的新检查脚本; 两种入口 (带条目进入, 只带包名进入) 下各行都可用; 截图证据; changelog v6.8.1 (10 种语言). 完成于 `5a68dc5d6` (代码, 文案, 单测, 设备测试类, 检查脚本), `269399a48` (changelog 三条 feature 与一条 fix, 10 种语言, 定稿见 7.9) 与 本节回填所在的提交 (证据 `docs/plugin-center/evidence/P17-pc3_p17_api35-6642-20261118.md` 与 4 张拼图). 两种入口 (带条目, 只带包名经跳板) 下 "启动", "显示", "更新" (含发行历史), "关于" (使用说明, 关于插件与开发者) 各行都打开对应页面: `PluginSettingsBridgeDeviceTest.everyRowWorksFromBothEntries`. 临时 AVD API 35 中 / 英 x 亮 / 暗: `PluginSettingsBridgeDeviceTest` 8 / 8, `PopupOverlayDisabledItemsDeviceTest` 5 / 5 (Q119 / Q120 前后各一轮), P15 的 `PluginSettingsPageDeviceTest` 10 / 10 (T68 改了一处断言); 真机 63751f63 (OnePlus OPD2413, Android 15, 英 / 亮, 维护者选定): `resolve`, `deny` PASS, 13 / 13. 单测 544 例 0 失败 (变基到 `4d4a05b07` 后); `check_translations.py`, `generate_markdown.py --check` 与 `ascii_punctuation_check.py` 通过.

### P18 使用说明的写作规范与样板 (批次 10; 不改本节, 结论写看板; 仓库: 3-Stove Agent, 3-Paper PDF, Paddle OCR PP-OCRv5, 以及工作区根的规范文件; 不需要设备)

- [x] P18.1 写作规范 `AUTOJS6_PLUGIN_INSTRUCTION_AGENTS.md` (T62): 骨架, 语气, 篇幅上限, 不写什么, 代码示例的要求, 各语言的术语沿用, 生成与检查步骤. 完成: `D:/idea-projects/AUTOJS6_PLUGIN_INSTRUCTION_AGENTS.md` (工作区根, 不在 git 里; 2026-11-17 落盘, 2026-11-18 按维护者审样板的意见补充书面语, 陈述句式的常见问题, 引号吞并与引号成对校验)
- [x] P18.2 三份样板 (简体中文与英文): 3-Stove Agent (篇幅大, 带独立界面), 3-Paper PDF (脚本模块类), Paddle OCR PP-OCRv5 (很短, 以示例代码为主). 给出重写前后的对照请维护者审 (选择题或直接改稿), 按意见改到定稿. 完成: 维护者 2026-11-17 三份都选 "定稿", 另提两条意见 (注意引号吞并; 减少口语化, 疑问改为陈述句式), 已改进三份稿与规范; 对照稿 `notes/plugin-center/p18-samples/`
- [x] P18.3 定稿后补齐这三份的 10 种语言, 各仓库生成并通过 `--check`, 本地提交 (不推送). 完成 (只本地提交): 3-Stove Agent `388ba4de` (简体中文 10583 -> 6011 B; 另 `d824d36a` 把西班牙语 "Estandar" 改为 "Estándar"), 3-Paper PDF `51557e1` (2418 -> 4166 B), Paddle OCR PP-OCRv5 `f98b08b` (663 -> 1665 B, 由手写改为生成); 三个仓库 `generate_markdown.py --check` 通过, 各语言引号与反引号数量与简体中文一致, README 与 CHANGELOG 不变 (红线 17)
- [x] P18.4 铺开清单写入笔记 `notes/plugin-center/instruction-rollout.md`: 59 个仓库各自的生成器类型, 骨架文件与文案字段, 现有篇幅, 所属卡片 (P20.1 - P20.3 或 P21.1 - P21.9), 7 个新写的仓库要补的生成步骤. 完成: 59 行, 生成器类型 A 新式模板 26 / A2 旧式模板 2 / B 单键 1 / C 手写加生成器校验 7 / D 手写 16 / E 新写 7; 新写的 7 个仓库的补充步骤 (Java, Lua, Python, TypeScript 另需 keep.xml); P21.1 的 3-Paper PDF 与 P21.8 的 3-Stove Agent 已由 P18 完成

### P19 M3 发行历史页的样板与规范 (批次 10; 不改本节, 结论写看板; 仓库: 3-Maple Image 与工作区根的规范文件; 设备: 临时 AVD)

- [x] P19.1 3-Maple Image 的发行历史页加子标题 (插件名), 其余保持; 查看器与编辑器里旧的弹窗版入口改为打开这一页. 截图 (亮 / 暗, 中 / 英, 手机与平板) 请维护者确认这就是样板. 本地提交, 发版留给 P21.9. 完成于 3-Maple Image `af359c6` (只本地提交, 不发版): 标题 "发行历史" + 子标题插件名; 维护者第一轮审阅后要求加展开收起 (收起时显示日期与各类别条目数) 与 "每个类别只标注一次, 各条前一个圆点", 第二轮确认为样板; 查看器 / 编辑器的菜单与设置行都打开该页 (旧弹窗删除); 文案 11 种语言; changelog 草稿 (10 种语言) 在 Maple `docs/release/v3.5.1.md`, 由 P21.9 并入
- [x] P19.2 规范 `AUTOJS6_PLUGIN_RELEASE_HISTORY_AGENTS.md` (T60): 布局与尺寸, 解析与语言回退, 空状态, 无障碍与键盘焦点, Compose 版的写法 (Q102 B; 另有 "给没有 Compose 的插件" 一节: 引入 Compose 的依赖与构建配置, 记下安装包增量), 验收清单 (截图项, 单测项), 28 个仓库的现状分类与所属卡片. 完成: `D:/idea-projects/AUTOJS6_PLUGIN_RELEASE_HISTORY_AGENTS.md` (工作区根, 不在 git 里), 只写 Compose 版 (Q115 A), 含 "给没有 Compose 的插件" 一节与 28 个仓库的现状 / 所属卡片; T60 已按样板修订

### P20 使用说明铺开: 只提交的 31 个仓库 (批次 11, 三张卡并行, 依赖 P18 定稿; 不改本节, 结论写看板, 勾选由 P22 回填; 不需要设备)

每张卡: 按规范重写或新写, 10 种语言, 各仓库生成并通过检查, 本地提交, 不推送不发版 (D32). 验收: 每个仓库 `generate_markdown.py --check` (或该仓库的等价检查) 通过; 简体中文稿不含 T62 列出的 "不写" 内容; 卡片结论里列出每个仓库的提交与前后篇幅.

- [ ] P20.1 识别族 10 个: Paddle OCR PP-OCRv3 / v3 Paddle-Lite / v4 / v6 (v5 已由 P18 完成, 核对一致), Rapid OCR PP-OCRv3 / v6, MLKit OCR, MLKit Barcode, Yolo NCNN.
- [ ] P20.2 运行时与编译族 10 个: Bun Runtime, NodeJs Runtime, QuickJS Runtime, DEX Compiler (重写); Java Runtime, Kotlin Runtime, Lua Runtime, Python Runtime, R8 Compiler, TypeScript Engine (新写, 含生成步骤).
- [ ] P20.3 库与工具族 11 个: Pinyin, Pinyin4j, OpenCV, MediaInfo, Image Quantization, ImGui, Batch Rename, Offline Docs, APK Builder Template, 3-Block Compose (重写); Ace Editor (新写, 在第二期 P13.1 结束之后).

### P21 插件自带发行历史页统一, 使用说明与发版: 28 个仓库 (批次 12 起, 九张卡, 每批至多四张; 依赖 P18 与 P19; 不改本节, 结论写看板, 勾选由 P22 回填; 设备: 临时 AVD + 已连接的测试机安装走查)

每张卡对其中每个仓库: 发行历史页按 `AUTOJS6_PLUGIN_RELEASE_HISTORY_AGENTS.md` 实现 (T60); CHANGELOG 写法不标准的改为标准 (T61); 使用说明按规范重写 (T62, 10 种语言); 该版本的 changelog (10 种语言); 仓库的单测与检查通过; 设备上截图 (亮 / 暗, 中 / 英); 按 T63 发版并登记索引. 验收: 截图与规范的验收清单逐项一致; 发布的 APK 安装后页面与使用说明为新内容; 索引里该版本的条目与发布资产一致; 卡片结论列出每个仓库的版本号, tag, 提交, 索引提交.

P19 补充 (Q115 A): P21.3 - P21.8 的各仓库与 P21.9 的 3-Stone AI 都要引入 Compose (依赖与构建配置; 原生库门禁改为允许 `libandroidx.graphics.path.so` x 4 ABI, 不压缩且 16 KB 对齐, `NATIVE_PAGE_ALIGNMENT` 16384; 16 KB AVD 冷启动冒烟), P21.1 / P21.2 改同模板; 各卡先读规范第 9 - 11 节, 截图脚本 `notes/plugin-center/tools/release_history_shots.py`.

- [ ] P21.1 同模板 Compose (一): 3-Chime Alarm, 3-Paper PDF, 3-Prism Camera, 3-Tally Sheet.
- [ ] P21.2 同模板 Compose (二): 3-Slate Studio, 3-Probe Debugger, 3-Macaw Speech (3-Macaw Speech 在第二期 P13.2 发版之后; 3-Probe Debugger 与 3-probe 主题的在途会话错开).
- [ ] P21.3 弹窗改页面: APK Inspector, File Inspector, HTML Previewer, Markdown Previewer (前两个另改 CHANGELOG 写法; 页面用 Compose Material 3, 没有 Compose 的仓库按 Q102 B 引入 Compose, 卡片结论写明安装包增量).
- [ ] P21.4 3-Amber Player, 3-Terra Player, 3-Folio EPUB.
- [ ] P21.5 AutoJs4 Runtime, Bundled Libraries, Java Libraries.
- [ ] P21.6 3-Hanzi CC, 3-Stamp Mail, 3-Stack Archive (后者另改 CHANGELOG 写法).
- [ ] P21.7 3-Setup Installer, 3-Color Picker, 3-Adapt A11y (后两个另改 CHANGELOG 写法, 3-Adapt A11y 的条目补类别标签).
- [ ] P21.8 桥接三件: MCP Server, 3-Shell Terminal, 3-Stove Agent (另依赖 P17): 除上述各项外, 自定义设置页加溢出菜单与一项 "打开通用设置页" (Q100 B, T58, 10 种语言); 旧宿主上不显示. 验收另加: 与含 P17 的宿主构建互相跳转, 来回不叠加页面; 在 6.8.0 宿主上菜单项不出现.
- [ ] P21.9 3-Maple Image (页面已由 P19 完成), 3-Stone AI (在第二期 P13.3 发版之后; 使用说明 18 KB, 重写量最大).

### P22 收口 (最后一批, 依赖 P17, P20, P21; 本节唯一写者, 回填 P20, P21 的勾选; 设备: Redmi 22120RN86C + 63751f63, 点按由维护者完成)

- [ ] P22.1 changelog 合并校对: v6.8.1 中第三期的条目按最终行为合并, 10 种语言一致, 重新生成并通过检查 (与第二期 P14.1 的结果不冲突).
- [ ] P22.2 真机走查与截图: 通用设置页 (四种插件), 使用说明页的三种复制, 经典发行历史页, 关于页, 三个插件的双向跳转, 抽查 6 个插件的 M3 发行历史页.
- [ ] P22.3 核对清单: 28 个插件的版本都已发布并登记索引; 31 个只提交的仓库的提交清单; 59 份使用说明都通过各自的生成检查; 两份规范文件在工作区根.
- [ ] P22.4 清理与交接: 临时 AVD 与设备上的测试文件清理; 未推送提交清单 (宿主, 文档站, 31 个插件仓库) 写入看板; 本节头部写明第三期完成.

### 7.7 第三期的待决事项与拍板结果 (Q100 起; 都不阻塞, 子会话按推荐项先行, 带截图请维护者确认)

- Q100 [已决 B, 维护者 2026-11-17 20:42, 非推荐项, 不要建议改回] 桥接两个菜单项的文案 | 选项: A (推荐) 通用设置页的菜单项为 "插件自身设置", 自定义设置页的菜单项为 "AutoJs6 中的插件设置" / **B "打开插件设置页" 与 "打开通用设置页"** / C 由维护者给出 | 结果: 通用设置页的溢出菜单项为 "打开插件设置页", 三个插件自定义设置页的溢出菜单项为 "打开通用设置页"; 与 Q101 A 并存时, 通用设置页有同名的一行 ("启动 > 打开插件设置页") 与一个菜单项: P17 做完带截图给维护者看; 看截图后维护者去掉了通用设置页的菜单项 (Q119), "打开通用设置页" 不变 | 影响: P17.3 (T59), P21.8 | 改选返工: 改两条文案 (宿主 11 种语言, 三个插件各 10 种语言); P21.8 发版之后再改要三个插件各再发一版 | 来源: 第三期立项.
- Q101 [已决 A, 维护者 2026-11-17 20:42, 推荐项] 通用设置页已有的 "启动 > 打开插件设置页" 一行, 在溢出菜单有了跳转之后是否保留 | 选项: **A (推荐) 保留** (6.8.1 的 feedback-680 P12 刚加, 行上有各插件的摘要) / B 去掉, 只留溢出菜单 | 影响: P17.3 | 改选返工: 约 30 分钟 (一处可见性, 相关单测与 changelog 措辞) | 来源: 第三期立项.
- Q102 [已决 B, 维护者 2026-11-17 20:42, 非推荐项, 不要建议改回] 没有 Compose 的插件 (弹窗族 4 个等) 的 M3 发行历史页用什么实现 | 选项: A (推荐) 用 View 与 Material 3 主题照规范实现, 不引入 Compose (安装包不增大) / **B 引入 Compose** | 结果: 28 个插件自带的发行历史页一律用 Compose Material 3, 没有 Compose 的插件为此引入 Compose (T60); P19.2 的规范只写 Compose 版, 另有 "给没有 Compose 的插件" 一节; P21 各卡写明引入 Compose 的仓库与安装包增量 | 影响: P19.2, P21.3 等 | 改选返工: 每个仓库约 2 小时 | 来源: 第三期立项.
- P15 (2026-11-17) 没有新的待决事项.
- Q107 [已决 A, 维护者 2026-11-18 07:48, 推荐项, P17 已实施] 宿主所有工具栏溢出菜单的禁用项不显示置灰: 共用的 `AppTheme.PopupOverlay` (`values/styles.xml`) 把亮色 `android:textColorPrimary` 设成无状态的纯色 `@color/day_full`, 禁用项与可用项同为 #212121 (暗色主题走 `ThemeOverlay.AppCompat.Dark.ActionBar`, 不受影响); P16.1 只在使用说明页内给禁用项标题加 38 % 透明度的颜色 span | 选项: **A (推荐) 改共用样式: 亮色 `textColorPrimary` 换成带 `state_enabled=false` 的颜色选择器, 全应用的溢出菜单一起生效, 再去掉说明页内的 span** / B 保持现状, 只有使用说明页置灰 | 结果: P17 新增 `res/color/popup_overlay_text_primary.xml` (禁用时 38 %), 删去说明页内的 span; 用其他弹出主题的页面不改 (T69); 维护者 2026-11-18 看截图 (使用说明页, 插件中心, 日志页, 编辑器, 中 / 英, 亮 / 暗) 后选 "编辑器也一起改", 核对代码发现编辑器的菜单标题本来就由 `EditorChromePalette` 按可用状态上色 (禁用 43 %, 子菜单同样), 提问时说它 "写死为黑色" 有误, 因此不改并在汇报中说明; 截图见 7.8 | 影响: P16.1, 全应用的溢出菜单 | 改选返工: 选 B 恢复样式的一行与说明页的 span, 约 20 分钟 | 来源: pc3-p16-pages.
- Q108 [已决 A, 维护者 2026-11-18 07:48, 推荐项, P16 已实施] 关于页与按包名打开的发行历史取索引缓存条目时, 是否只认当前启用的来源 | 选项: **A (推荐) 不按来源过滤: 缓存里有该包就用 (先调用方给的来源, 再官方, 再任一), 关闭第三方源之前取得的条目仍能给出已装插件的开发者, 关闭官方源时官方插件的关于页照常显示 GitHub 与反馈** / B 只认当前启用的来源, 与插件中心列表一致; 关闭某个来源后, 该来源插件的关于页只剩插件自己上报的作者, 没有 GitHub 与反馈, 在线发行历史也取不到 | 结果: `PluginIndexRepository.getCachedEntry` 保持不按启用的来源过滤 | 影响: P16.4, P16.5, P17.1, P17.2 | 改选返工: 选 B 约 20 行 (加来源集合参数与单测) | 来源: pc3-p16-pages.
- Q115 [已决 A, 维护者 2026-11-18, 保持 Q102 B] Q102 B 的实际范围: research-09 第 5 条把 10 个插件 (3-Amber Player, 3-Terra Player, 3-Stone AI, 3-Hanzi CC, 3-Stack Archive, 3-Stamp Mail, 3-Folio EPUB, AutoJs4 Runtime, Bundled Libraries, Java Libraries) 记成 Compose, 核对后都是 View (ViewBinding, Spannable 文本或 LinearLayout); 28 个仓库里有 Compose 的只有 8 个 (3-Maple Image 与同模板 7 个), 按 Q102 B 要引入 Compose 的是 20 个, 不是约 5 个. 每个引入 Compose 的插件多出 Compose 的 dex 与 `libandroidx.graphics.path.so` x 4 ABI (约 37 KB, 须不压缩且 16 KB 对齐, 改原生库门禁); Maple 2.1.0 只接入 Compose 依赖 (尚未用于界面) 时 release 包 +212,906 B | 选项: **A 保持 B, 20 个都引入 Compose (规范只写 Compose 版)** / B 已有 View 发行历史页的 10 个与 WebView / 其他 5 个用 View 照规范改, 只有弹窗族 5 个引入 Compose (规范加 View 版) / C 20 个都用 View (即 Q102 A) | 结果: 规范只写 Compose 版, 另有 "给没有 Compose 的插件" 一节; 7.2, T60 与 P21 的说明已据此更正 | 影响: P19.2, P21.3 - P21.9 的工作量与安装包体积 | 改选返工: 规范写完后再加 View 版约 1 小时; P21 已实施的仓库每个约 2 小时 | 来源: pc3-p19-m3-spec.
- Q116 [已决 A, 维护者 2026-11-18, 推荐项, 已实施] 平板 (横屏 1280dp 宽) 上发行历史的正文是否限宽 | 选项: **A (推荐) 不限宽, 与插件自己的设置页一致 (Maple 设置页同样铺满)** / B 发行历史页的列表限宽 840dp 并居中 / C 设置页与发行历史页都限宽 840dp | 影响: P19.1 样板, P19.2 规范的 "布局与尺寸", P21 各卡 | 改选返工: B 约 20 分钟 (一个 `widthIn` 与截图); C 另加设置页约 30 分钟 | 来源: pc3-p19-m3-spec.
- Q117 [已决 A, 维护者 2026-11-18, 推荐项, 已实施; 第二轮样板同时确认] M3 发行历史页 (维护者 2026-11-18 要求支持展开收起) 打开时的默认展开状态 | 选项: **A (推荐) 最新一版展开, 其余收起** / B 全部收起, 与宿主经典页一致 / C 全部展开 | 影响: P19.1 样板, P19.2 规范, P21 各卡 | 改选返工: 改初始集合一行与一个仪器测试断言, 约 10 分钟 | 来源: pc3-p19-m3-spec.
- Q119 [已决, 维护者 2026-11-18 看截图后自拟, 非推荐项, 不要建议改回, P17 已实施] P17.3 按 T59 做完后, 有自定义页的插件 (MCP Server 等) 的通用设置页同时有 "启动 > 打开插件设置页" 一行与同名的右上角菜单项 | 选项: A (推荐, 已实施) 保持现状, 两者并存 / B 去掉启动行 (改 Q101 为 B) / C 菜单项改名 / **维护者自拟: 两者都存在时只显示页面中的一行, 去掉菜单项** | 结果: 自定义页存在时该行一定存在, 所以通用设置页不再有溢出菜单 (删去菜单文件与菜单代码); 不叠加改由该行实现 (T66); Q100 B 的通用设置页菜单项因此不存在, 三个插件自定义页的 "打开通用设置页" 不变 (P21.8); 文档站 "插件设置页入口" 一节与 changelog 第三条 feature 已按此修订 | 影响: P17.3, T59, R15, P21.8 的说明 | 改选返工: 恢复菜单约 30 分钟 (菜单文件, 三个回调, 一个设备测试例, 文档一句, 10 种语言的 changelog 措辞) | 来源: pc3-p17-bridge.
- Q120 [已决, 维护者 2026-11-18 随 Q119 提出, P17 已实施] Pinyin 设置页中, 同为不可用的 "显示启动器图标" 及摘要比 "跳转到启动页" 颜色更浅, 辨识度偏低, 要求两者视觉上一致 | 结果: 原因是禁用的开关行被 `ThemeColorSwitchPreference` 整体再乘 0.58 透明度, 叠在着色助手的灰色上; 改为只按不可用着色, 不设禁用, 点按时拒绝改动并提示原因, "自动检查插件更新" 在全局关闭时同样处理 (T68); 截图见 7.8 | 影响: P15.2 (T51), P17 | 改选返工: 恢复 `isEnabled = false` 两处, 约 10 分钟 | 来源: pc3-p17-bridge.
- 未用的编号: Q103 - Q106 (P15), Q109 - Q110 (P16), Q111 - Q114 (P18), Q118 (P19), Q121 - Q122 (P17).

### 7.8 设备与数字 (各阶段回填)

- 使用说明: 52 个仓库各 11 个目录 (简体中文合计约 165 KB, 最大 3-Stone AI 18.3 KB), 7 个仓库新写; 28 个仓库随 D30 发版, 31 个只提交.
- 插件自带发行历史页 28 个; CHANGELOG 写法不标准的 5 个.
- P15 (构建 6642, debug x86_64): 临时 AVD `pc3_p15_api35` (API 35, 中 / 英, 亮 / 暗), 预置 `AVD_API_36.1_16K` 与 `AVD_API_37.1_16K` (`-read-only`); `PluginSettingsPageDeviceTest` 10 例每台整类通过 (23 - 37 s); 单测 `PluginLauncherIconPolicyTest` 8, `PluginSettingsLayoutTest` 5, `PluginSettingsEntryResolverTest` 13. 用到的插件: Pinyin 1.0.4 (没有启动器入口), 3-Adapt A11y 1.4.2 (三个启动器别名), Bun Runtime 0.23.0 (只在 API 35). 截图 5 张 (约 1.15 MB): `evidence/P15-pc3_p15_api35-6642-20261117-{order-zh-light, launcher-zh, show-plugin-zh, en}.png`, `evidence/P15-avd36-avd37-6642-20261117-security.png`.
- P16 (构建 6642, debug x86_64): 临时 AVD `pc3_p16_api35` (API 35, 中 / 英, 亮 / 暗, 已删除); 单测 43 例; 用例插件: 本地构建的官方插件, 第三方索引 Garage 的 toolsample ktsample, 不在索引的本地插件, APK Inspector (0 个代码块); 发行历史联网 2.7 - 4 秒补齐 9 个版本; 截图 5 张拼图: `evidence/P16-pc3_p16_api35-6642-20261117-{instruction, instruction-themes, history, about, wide}.png`.
- P18: 简体中文篇幅 3-Stove Agent 10583 -> 6011 B, 3-Paper PDF 2418 -> 4166 B, Paddle OCR PP-OCRv5 663 -> 1665 B; 铺开清单 59 行 (A 26 / A2 2 / B 1 / C 7 / D 16 / E 7). 不需要设备.
- P19: 临时 AVD `pc3_p19_phone` (API 33 google_apis x86_64, pixel_5 1080 x 2340) 与 `pc3_p19_tablet` (API 33, pixel_tablet 2560 x 1600), 已删除; Maple JVM 414 例, 仪器测试 `ReleaseHistoryPageInstrumentationTest` 4 例, `SettingsKeyboardInstrumentationTest` 4 例, `AppSettingsComposeInstrumentationTest` 通过; Maple 2.1.0 只接入 Compose 依赖时 release +212,906 B (参考值); 截图在共享笔记目录 `pc3-p19-maple-{phone,tablet}-r2.png`.
- P17 (构建 6642, debug x86_64 与 arm64-v8a, 变基到 `4d4a05b07`): 临时 AVD `pc3_p17_api35` (google_apis x86_64 API 35, pixel_5 1080 x 2340, 端口 5842, 中 / 英, 亮 / 暗, 已删除) 与真机 63751f63 (OnePlus OPD2413, ColorOS 15, Android 15, 英 / 亮, 维护者选定); 插件 MCP Server 1.3.0 (有自定义页), Pinyin (没有自定义页与启动器入口), 真机上另用 Ace Editor; 设备测试 `PluginSettingsBridgeDeviceTest` 8 例与 `PopupOverlayDisabledItemsDeviceTest` 5 例每种组合全过, P15 类 10 / 10; 单测 544 例 0 失败; 截图 4 张拼图: `evidence/P17-pc3_p17_api35-6642-20261118-{pages, rows, q107}.png`, `evidence/P17-opd2413-6642-20261118-walkthrough.png`.
- (其余阶段的设备, 构建号, 截图清单与发布版本号在此回填.)

### 7.9 changelog 草稿 (v6.8.1, 简体中文; 各阶段写入时按 `AGENTS.md` 更新日志规范定稿并同时写全 10 种语言)

- `feature` (P17 已写入 10 种语言, 位于 "安装包缓存" 一条之后, 三条相连; 定稿如下) 插件中心的插件设置页在 "更新" 分组增加 "发行历史" 选项, 用于查看已安装插件各版本的更新内容 (此前仅在插件有可用更新时可从更新对话框进入; 插件没有可显示的发行历史时该选项不可用)
- `feature` (P17 定稿) 插件中心的插件设置页在 "关于" 分组增加 "关于插件与开发者" 选项, 用于查看插件的版本, 包名与开发者, 并可打开插件的 GitHub 项目页, 反馈问题, 查看发行历史与详细信息 (未能确定 GitHub 仓库的第三方插件不显示项目页与反馈问题)
- `feature` (P17 定稿, Q119 后) MCP Server, 3-Shell Terminal 与 3-Stove Agent 的设置页可通过右上角菜单直接打开插件中心中该插件的插件设置页 (需要对应插件的新版本), 与插件设置页中的 "打开插件设置页" 来回跳转时回到已打开的页面, 不重复叠加 (参阅 项目文档 > 插件设置页入口)
- `fix` (P17 已写入 10 种语言, 位于 "应用图标的快捷菜单中 "插件" 被 "快捷方式备份" 占位" 一条之后; Q107) 亮色主题下工具栏右上角菜单中不可用的选项与可用选项颜色相同, 难以分辨的问题 (如没有可更新的插件时插件中心菜单中的 "全部更新 (0)")
- `improvement` (P15 已写入 10 种语言, 位于 "打开插件设置页" 一条之后) 插件中心的插件设置页中, 没有启动器入口的插件其 "显示启动器图标" 选项为关闭且不可用, 并提示该插件没有启动器图标; "隐藏插件" 改为 "显示插件" 开关 (已隐藏的插件显示为关闭); "变体优先级" 移至 "更新" 之前, "更新" 与 "关于" 两个分组排在最后
- `improvement` (P15 已写入 10 种语言, 紧接上一条) 插件中心的插件设置页中, 3-Adapt A11y 的 "高级保护" 选项改名为 "高级保护 (Android 17+)", 仅在 Android 17 及以上显示并归入新的 "安全" 分组, 选项下方直接显示当前状态, 说明改为点击后在对话框中查看
- `improvement` (P16 已写入 10 种语言, 紧接 P15 的两条) 插件使用说明页面的复制按钮改为菜单中的 "复制内容", "复制 Markdown" 与 "复制代码", 复制代码时可勾选要复制的代码块 (不再限于 JavaScript 代码)
- `improvement` (P16 已写入 10 种语言, 紧接上一条) 插件的发行历史页面以 "发行历史" 为标题, 以插件名称为副标题, 离线时显示插件自带的发行历史

### 7.10 文件地图 (计划, 阶段完成后回填实际路径)

- 宿主 (`app/src/main/java/org/autojs/autojs/`): `core/plugin/center/PluginSettingsActivity.kt`, `PluginSettingsFragment.kt`, `PluginLauncherIconController.kt`, `PluginInstructionActivity.kt`, `PluginIndexEntry.kt`, `PluginIndexRepository.kt`, 新的关于页与导出入口; `ui/settings/DisplayReleaseHistoryActivity.kt`, `ReleaseHistoryRepository.kt`; `core/accessibility/AdvancedProtectionNotice.kt`.
- 宿主资源: `res/xml/fragment_plugin_settings_preferences_official.xml`, `..._third_party.xml`, `res/menu/menu_plugin_instruction.xml`, 新的设置页菜单与关于页布局, 11 个 values 目录, `AndroidManifest.xml`.
- 宿主测试与工具: `PluginLauncherIconPolicyTest`, `PluginSettingsEntryResolverTest`, `ReleaseHistoryRepositoryTest`, 新的通用设置页设备测试类, `tools/plugin-center/` 的新检查脚本, `docs/plugin-center/evidence/`.
- 工作区根: `AUTOJS6_PLUGIN_INSTRUCTION_AGENTS.md`, `AUTOJS6_PLUGIN_RELEASE_HISTORY_AGENTS.md`.
- 插件仓库: 各自的 `.readme/` (使用说明的文案字段与骨架), `.python/generate_markdown.py`, `app/src/main/res/raw*/plugin_instruction.md` (生成物), 发行历史页源码, `.changelog/`; 三个桥接插件的设置页与清单 (`<queries>`).
- 笔记: `D:/idea-projects/.claude/boards/notes/plugin-center/` 的 research-08 - 11, `instruction-rollout.md` (P18.4), batch-10-cards.md.
- P15 实际: `core/plugin/center/PluginSettingsFragment.kt`, `PluginLauncherIconController.kt` (`hasLauncherEntry`), `PluginLauncherIconPolicy.kt` (`row`), `core/accessibility/AdvancedProtectionNotice.kt`; 两份设置页 XML; 11 个 values 目录的 `strings.xml`; `.changelog/lang_*.json` 10 个, `translation_baseline.json` 与生成的 README / CHANGELOG; 单测 `app/src/test/.../core/plugin/center/PluginLauncherIconPolicyTest.kt`, `PluginSettingsLayoutTest.kt` (新); 设备测试 `app/src/androidTest/.../core/plugin/center/PluginSettingsPageDeviceTest.kt` (新, 参数 `p15NoEntry`, `p15WithEntry`, `p15Shots`); 证据 `docs/plugin-center/evidence/P15-pc3_p15-6642-20261117.md` 与 5 张截图. 进度笔记 `progress-pc3-p15-settings.md`.
- P16 实际: `core/plugin/center/PluginInstructionActivity.kt`, `PluginInstructionCodeBlocks.kt` (新), `PluginInstructionCopyCodeDialog.kt` (新), `PluginAboutActivity.kt` (新, 含 `PluginAboutDevelopers`), `PluginGitHubRepository.kt` (新), `PluginIndexEntry.kt` (`repository`), `PluginIndexRepository.kt` (解析, 缓存, `getCachedEntry`), `PluginCenterViewModel.kt` (`snapshotItems(includeHidden, includeLegacy)`), `LegacyInstalledPluginRepository.kt` (`localIcon`); `ui/settings/DisplayReleaseHistoryActivity.kt` (标题, `launchPluginPackage`, 空状态), `ReleaseHistoryRepository.kt`, `PluginReleaseHistorySources.kt` (新); 资源 `res/menu/menu_plugin_instruction.xml`, `item_plugin_instruction_code_block.xml`, 关于页的三个布局与两个图标 (含 `drawable-night` 的 GitHub 图标), 11 个 values 目录, `AndroidManifest.xml` (关于页, 不导出); 单测 5 个文件; 检查脚本 `tools/plugin-center/p16_pages_check.py`; 证据 `docs/plugin-center/evidence/P16-pc3_p16_api35-6642-20261117.md` 与 5 张拼图. 进度笔记 `progress-pc3-p16-pages.md`.
- P18 实际: 规范 `D:/idea-projects/AUTOJS6_PLUGIN_INSTRUCTION_AGENTS.md`; 3-Stove Agent, 3-Paper PDF, Paddle OCR PP-OCRv5 三个仓库的 `.readme/lang_*.json` (`instruction_*` 字段), `.readme/template_plugin_instruction.md`, `.python/generate_markdown.py` (`build_instruction_values` 与引号成对校验), `app/src/main/res/raw*/plugin_instruction.md` (生成物); 对照稿 `notes/plugin-center/p18-samples/`, 铺开清单 `notes/plugin-center/instruction-rollout.md`. 进度笔记 `progress-pc3-p18-style.md`.
- P17 实际: `core/plugin/center/PluginSettingsActivity.kt` (`onNewIntent`, `intentFor`, 登记已打开的页面; 不设菜单, Q119), `PluginSettingsFragment.kt` (两行, `refreshReleaseHistoryRow`, 不可用开关行的着色与拒绝改动 T68), `PluginSettingsNavigation.kt` (新), `PluginSettingsBridgeActivity.kt` (新, 含 `PluginSettingsBridgeRequest`), `PluginInstructionActivity.kt` (删去 P16.1 的颜色 span); `plugin-api/common-plugin-api/.../AutoJs6PluginSettingsPageContract.kt` (新); 两份设置页 XML, `res/color/popup_overlay_text_primary.xml` (新), `values/styles.xml` (`AppTheme.PopupOverlay`), `AndroidManifest.xml` (跳板); 11 个 values 目录的 `strings.xml` (2 条); `.changelog/lang_*.json` 10 个与生成物; 单测 `PluginSettingsLayoutTest` (+2), `PluginSettingsBridgeRequestTest` (新); 设备测试 `PluginSettingsBridgeDeviceTest`, `PopupOverlayDisabledItemsDeviceTest` (新), `PluginSettingsPageDeviceTest` (T68 一处断言); 检查脚本 `tools/plugin-center/p17_bridge_check.py`; 证据 `docs/plugin-center/evidence/P17-pc3_p17_api35-6642-20261118.md` 与 4 张拼图; 文档站 `api/plugins.md`, `api/progress.md`, `api/changelog.md`, `.changelog/lang_*.json` 与生成物; 进度笔记 `notes/plugin-center/progress-pc3-p17-bridge.md` ("给 P21.8 的说明", "给 P22 回填").
- P19 实际: 3-Maple Image `ui/compose/ReleaseHistoryScreen.kt` (新), `ReleaseHistoryActivity.kt` (模型, 语言候选), `ReleaseHistory.kt` (打开函数与读取), 三个图标, 11 个 `strings.xml`, `ReleaseHistoryPageInstrumentationTest.kt`, `docs/release/v3.5.1.md`; 规范 `D:/idea-projects/AUTOJS6_PLUGIN_RELEASE_HISTORY_AGENTS.md`; 截图脚本 `notes/plugin-center/tools/release_history_shots.py`; 截图在共享笔记目录 `pc3-p19-maple-*.png`. 进度笔记 `progress-pc3-p19-m3-spec.md`.

## 8. 追加需求: "暂缓的插件" 页面 (2026-11-18)

第 1 - 7 节与各附录继续有效, 本节的编号接着排: 阶段 P23 起, 派生决策 T105 起, 待决 Q205 起. 本节自带阶段任务, 待决, 数字, changelog 与文件地图 (8.4 - 8.8), 本需求的写者只改第 8 节.

一句话: 索引把最新发行需要比已发布的 AutoJs6 更高版本的插件移到顶层的 `deferredItems` (索引仓库 `11fb82c` / `cde9970`, 2026-11-18 已推送), 插件中心的更多菜单在 "其他插件变体" 之后增加 "暂缓的插件", 打开与 "官方插件库" 相似的独立页面列出这些插件, 可以查看详情与发行历史, 但不能安装.

### 8.1 需求 (维护者 2026-11-18)

> 移到顶层新数组, 在插件中心右上角更多菜单中, "其他插件变体" 下方增加菜单项读取并展示这些数据 (新的独立页面, 类似 "官方插件库" 页面), 但不能安装 (按钮灰色).

- 文案 (选择题 2026-11-18, 维护者选的不是推荐项, 不要建议改回): 菜单项与页面标题用 "暂缓的插件" (英文 "Deferred plugins"); 推荐项曾是 "需要更高版本 AutoJs6 的插件". 菜单项带数量 "暂缓的插件 (N)", 页面标题不带.

### 8.2 现状与证据

- 索引: `plugins.official.generated.json` 顶层新增 `deferredItems` (条目结构与 `items` 相同) 与 `publishedHost` (`versionName`, `versionCode`); 本地样本 `cde9970` 的 `publishedHost` 为 6.8.0 / 6640, `items` 79 个, `deferredItems` 6 个 (Java Libraries 1.0.0, 3-Chime Alarm 1.3.0, 3-Paper PDF 1.0.0, 3-Prism Camera 1.0.0, 3-Slate Studio 1.0.0, 3-Tally Sheet 1.0.0, 都要求 6641). 同一个包可以同时在 `items` (较旧的发行版) 与 `deferredItems` (最新发行版) 中.
- 宿主 6.8.1 起已按 `requiresHostVersion` 过滤更新并在安装前询问 (`712a23856`, 见记忆 "插件所需宿主版本的处理"); 本节不改这套规则, 只增加读取与展示.

### 8.3 派生技术决策 (可推翻; 推翻要登记到 8.5 并说明理由)

- T105 页面复用 `PluginCenterActivity` + `PluginCenterFragment`, 新增页面模式 `PluginVariantDisplayMode.DEFERRED` (来源范围固定为官方), 与 "其他插件变体" 同一做法. 复用搜索, 排序与多列 (列数设置与其他插件列表共用); 不显示分类标签行, 置顶与 "全部更新", 也不再提供自身与 "其他插件变体" 的入口; 页面顶部一行说明写明已发布的 AutoJs6 版本 (`publishedHost`).
- T106 行: 每个暂缓条目按未安装的目录行构建 (`local = null`, 不读写插件开关, 不触发任何下载), 行只多一个 "安装锁定" (`PluginCenterRowLock`, 适配器与 ViewHolder 的构造参数): 主操作置灰且不可用 (无障碍说明 "x 暂不能安装"), 图标长按打开详情而不是安装, 下载状态行显示 "已安装: x | 要求 AutoJs6 versionCode: N". 不改行布局文件, 与第二期 Q92 (窄格小卡) 改动的位置不重叠.
- T107 索引与缓存: 解析顶层 `deferredItems` (宽松: 不是数组视为空, 跳过不是对象或没有 `packageName` 的元素, 不让整份索引失败) 与 `publishedHost`; 缓存 JSON 在原有成员之后追加 `deferredSources`, `deferredItems` 与 `publishedHost`, 只在已知时写 (旧快照的写法逐字不变); `deferredSources` 区分 "旧缓存, 还不知道" 与 "已知为空". 主列表, 更新检查, 全部更新与预下载只读 `items`, 暂缓条目从不并入; 只带包名打开的页面 (关于页, 发行历史) 在 `items` 没有该包时回退到暂缓条目.
- T108 详情: `PluginInfoDialogManager.showDeferredPluginInfoDialog`, 只读; 状态为 "未安装" 或 "已安装: x" 以及要求的 versionCode; 中性按钮 "发行历史" (插件页的发行历史, 不可用时置灰并提示), 没有安装按钮; 列表刷新不替换该对话框.
- T109 菜单项: 插件中心与官方插件库页面的溢出菜单紧接 "其他插件变体", 主页插件标签页的 "更多" 列表同一位置; 标题与可用状态见 Q205. 数量取缓存中官方来源的暂缓条目 (按包名去重, 不计已隐藏的插件).

### 8.4 阶段任务

### P23 暂缓的插件 (子会话 pc-deferred-page; 本节唯一写者; 文件: `PluginIndexRepository`, 新的 `PluginIndexDeferred.kt` / `PluginDeferredPage.kt` / `PluginCenterRowLock.kt`, `PluginCenterViewModel` / `Fragment` / `Activity`, `PluginCenterItemAdapter` / `ViewHolder` (只加锁定), `PluginInfoDialogManager`, `PluginVariantDisplayPolicy`, 主页 `PluginFragment`; 设备: 临时 AVD)

- [x] P23.1 索引与缓存 (T107): 解析顶层 `deferredItems` 与 `publishedHost`, 缓存读写, 旧缓存与没有新字段的索引照常可用, 同一个包可以同时在两个列表中; 主列表, 更新检查, 全部更新与预下载不读暂缓条目. 验收: 单测覆盖有 / 无 `deferredItems`, 空数组, 同包两边, 字段缺失或类型不对, 缓存读写与旧缓存兼容, 刷新按来源替换且暂缓条目不并入主列表. 完成于 `25ad05911`: `PluginIndexDeferred.kt` (`PluginIndexList`, `PluginIndexPublishedHost`, `PluginIndexDocument`), `PluginIndexRepository` (`parseIndexDocument`, `encodeCache` / `decodeCache` 的三个新成员, `mergeFetched`, `getCachedDeferred`, `fetchOnlineIndex(list = DEFERRED)`, `getCachedEntry` 回退到暂缓条目); 单测 `PluginIndexDeferredItemsTest` 8 例, 原有 `PluginIndexCacheJsonTest` 不改 (旧格式逐字不变).
- [x] P23.2 菜单项, 页面与详情 (T105, T106, T108, T109): 溢出菜单与主页 "更多" 列表在 "其他插件变体" 之后增加 "暂缓的插件 (N)"; 页面 `PluginVariantDisplayMode.DEFERRED`; 行的安装锁定; 只读详情. 验收: 设备测试覆盖菜单位置与数量, 页面列表 (6 个, 标题, 说明行, 没有分类标签行), 主操作不可用, 详情没有安装按钮 (点文字列与长按图标两种打开方式), 已安装插件的注明, 已知为空时菜单项不可用与页面空状态, 旧缓存时菜单项不带数量. 完成于 `25ad05911`: `PluginDeferredPage.kt`, `PluginCenterRowLock.kt`, `PluginCenterViewModel.loadDeferred` / `refreshDeferredCount`, `PluginCenterFragment` / `PluginCenterActivity` 的 DEFERRED 模式与 `renderDeferredMenuItem`, `PluginCenterItemAdapter` / `PluginCenterItemViewHolder` 的锁定 (构造参数, 图标长按, `renderInstallButton`, `renderLockNote`), `PluginInfoDialogManager.showDeferredPluginInfoDialog`, `PluginVariantDisplayPolicy`, 主页 `PluginFragment`, 布局 `plugin_center_deferred_notice.xml` 与 `fragment_plugin_center.xml` 的 ViewStub, `menu_plugin_center.xml`; 单测 `PluginDeferredPageTest` 3 例; 设备测试 `PluginCenterDeferredPageDeviceTest` 7 例 (临时 AVD `pc_deferred_api33` 上 7 例通过, 页面涉及的 6 个回归类 37 例通过).
- [x] P23.3 文案, changelog 与文档: 8 条文案写全 11 个 values 目录; changelog v6.8.1 `feature` 一条写全 10 种语言 (见 8.7); 文档站 `upgradeTo68` 新增 "插件列表中找不到某个官方插件" 一节. 完成于 `25ad05911` (文案) 与 `5187ff947` (changelog, `translation_baseline.json` 与生成的 README / CHANGELOG), 文档站 `74620ee` (源文件, progress, 文档 changelog 10 种语言) 与 `01de5a9` (重新生成 HTML / JSON / 搜索索引); 离线文档插件的同步与版本号随下一次文档同步一起做 (P17 会话, 已告知).
- [x] P23.4 检查脚本与证据: `tools/plugin-center/pc_deferred_check.py` (安装, 设备测试与回归类, 多语言 / 主题 / 尺寸截图, 只输出 PASS / FAIL 与关键数值); 证据 `docs/plugin-center/evidence/P23-pc_deferred_api33-6642-20261118.md` (10 张截图: 中 / 英, 亮 / 暗, 手机单列 / 平板两列). 脚本随 `25ad05911`, 证据与本节随本节的提交.

### 8.5 待决事项与拍板结果 (Q205 起; 都不阻塞, 已按推荐项先行, 带截图请维护者确认)

- Q205 [已决 A, 维护者 2026-11-18 13:5x, 推荐项, 已实施] "暂缓的插件" 菜单项在没有暂缓插件或尚不知道时怎么显示 | 选项: **A (推荐) 始终显示, 已知为 0 时 "暂缓的插件 (0)" 并禁用 (同 "全部更新 (0)"), 旧缓存不知道时不带数量且可用 (打开页面联网获取)** / B 为 0 时隐藏 / C 始终可用且不带数量 | 影响: P23.2 | 改选返工: 约 30 分钟 | 来源: pc-deferred-page. 注: 禁用项暂不显示置灰是 Q107, 由 P17 全局修复.
- Q206 [已决 A, 维护者 2026-11-18 13:5x, 推荐项, 已实施] 本机 AutoJs6 已满足要求的 versionCode (未发布的开发构建, 例如 6642 >= 6641) 时能否在本页面安装 | 选项: **A (推荐) 仍不能安装, 页面只展示索引的暂缓列表** / B 满足时允许安装 | 影响: P23.2 | 改选返工: 约 1 小时 | 来源: pc-deferred-page.
- Q207 [已决 A, 维护者 2026-11-18 13:5x, 推荐项, 已实施] 已安装的插件 (例如装着 1.2.0, 暂缓的是 1.3.0) 在本页面怎么显示 | 选项: **A (推荐) 仍按目录行显示暂缓的版本, 行上注明 "已安装: x"** / B 显示成已安装行 (开关与 "更多") / C 不列出 | 影响: P23.2 | 改选返工: 0.5 - 2 小时 | 来源: pc-deferred-page.
- Q208 [已决 A, 维护者 2026-11-18 13:5x, 推荐项, 已实施] 主页 "插件" 标签页的 "更多" 列表也加 "暂缓的插件" | 选项: **A (推荐) 加, 位置与规则同插件中心菜单** / B 只在插件中心菜单 | 影响: P23.2 | 改选返工: 约 15 分钟 | 来源: pc-deferred-page.

### 8.6 设备与数字

- 构建 6642 (debug x86_64, 隔离克隆, 基于共享 master `e53187c2e`); 临时 AVD `pc_deferred_api33` (API 33 google_apis, 1080x2280 440dpi; 平板尺寸 `wm size 1800x2880` + `wm density 320`), 用完即关并已删除.
- 单测: 插件中心 83 个类 459 例全部通过 (新增 11 例). 设备测试: `PluginCenterDeferredPageDeviceTest` 7 例, 回归 `PluginCenterActionPositionDeviceTest` 5, `PluginCenterPresentationDeviceTest` 6, `PluginCenterRowStateDeviceTest` 6, `PluginCenterCategoryDeviceTest` 8 (1 跳过), `PluginIconGestureDeviceTest` 10, `PluginInfoDialogIconDeviceTest` 2, 全部通过.
- 截图 6 组 36 张 (zh / en, 亮 / 暗, 手机 / 平板), 入库 10 张; 文案 8 条 x 11 个 values 目录; changelog 1 条 x 10 种语言 (`feature` 第 4 条); `generate_markdown.py --check`, `check_translations.py`, `ascii_punctuation_check.py` 通过.
- 索引 (`cde9970`, 2026-11-18 已推送): `items` 79, `deferredItems` 6, `publishedHost` 6.8.0 / 6640. 3-Chime Alarm 1.3.0 的条目没有 ABI 信息而带原生库 (详情显示 "支持 ABI: 未知"), 属索引数据.

### 8.7 changelog (v6.8.1, 已写入 10 种语言, 位于 "插件列表支持多列显示" 一条之后)

- `feature` "暂缓的插件" 页面, 用于列出最新版本需要比已发布的 AutoJs6 更高版本而暂不能安装的官方插件, AutoJs6 新版本发布后它们会回到插件列表 (页面与 "官方插件库" 相似, 显示各插件要求的 AutoJs6 versionCode 与本机已安装的版本, 可查看详情与发行历史, 安装按钮置灰; 菜单项显示插件数, 没有暂缓的插件时不可用) (入口: 插件中心菜单 > 暂缓的插件)

### 8.8 文件地图

- 宿主新文件: `core/plugin/center/PluginIndexDeferred.kt`, `PluginDeferredPage.kt`, `PluginCenterRowLock.kt`, `res/layout/plugin_center_deferred_notice.xml`.
- 宿主改动: `core/plugin/center/PluginIndexRepository.kt`, `PluginCenterViewModel.kt`, `PluginCenterFragment.kt`, `PluginCenterActivity.kt`, `PluginCenterItemAdapter.kt`, `PluginCenterItemViewHolder.kt` (只加锁定, 未改行布局), `PluginInfoDialogManager.kt`, `PluginVariantDisplayPolicy.kt`, `ui/main/plugin/PluginFragment.kt`, `res/layout/fragment_plugin_center.xml`, `res/menu/menu_plugin_center.xml`, 11 个 `values*/strings.xml`; `.changelog/lang_*.json` 10 个, `translation_baseline.json` 与生成的 README / CHANGELOG.
- 测试与工具: `app/src/test/.../core/plugin/center/PluginIndexDeferredItemsTest.kt`, `PluginDeferredPageTest.kt`; `app/src/androidTest/.../core/plugin/center/PluginCenterDeferredPageDeviceTest.kt` 与 `app/src/androidTest/assets/pc-deferred/index.json`; `tools/plugin-center/pc_deferred_check.py`; `docs/plugin-center/evidence/P23-pc_deferred_api33-6642-20261118*`.
- 文档站: `api/upgradeTo68.md` ("插件列表中找不到某个官方插件"), `api/progress.md`, `api/changelog.md` 与 `.changelog/lang_*.json` 10 个 (`74620ee`), 生成的 HTML / JSON / 搜索索引 (`01de5a9`).
- 笔记: `D:/idea-projects/.claude/boards/notes/plugin-center/progress-pc-deferred-page.md`.

## 9. 追加需求: 圆环按钮大小与多列布局优化 (2026-11-18)

第 1 - 8 节与各附录继续有效, 本节的编号接着排: 阶段 P24 起; 派生决策 T100 - T104 (分配给本节), T105 - T109 已被第 8 节使用, 本节新增的接 T110 - T112; 待决 Q200 - Q204 (分配给本节), Q205 - Q208 已被第 8 节使用, 本节新增的接 Q209 - Q216. 本节自带阶段任务, 待决, 数字, 后续, changelog 与文件地图 (9.4 - 9.9), 本需求的写者 (子会话 pc2-row-polish) 只改第 9 节.

一句话: 行内下载 / 安装的圆环由 36dp 缩到 28dp, 安装图标由 24dp 缩到 20dp; 多列时分隔线两端缩进, 整个单元格可点; 单元格宽度分为三档, 紧凑与窄单元格以标题前的小图标代替插件图标, 窄单元格不再显示任何状态文字, 改由标题颜色与标题末尾的状态图标表示.

### 9.1 需求 (维护者 2026-11-18 / 19)

> 安装时的圆环进度 (可停止) 按钮以及下载后安装时的圆环 (无限循环样式) 按钮, 它们的大小有些过大, 希望可以调节到合适的大小.

> 多列时希望额外优化布局 (目前视觉效果和交互方面, 在多列下均体验欠佳).

2026-11-19 维护者在 Q204 处没有选选项, 改发以下要求 (原话). 第 2 - 4 点由本节实施, 第 1 点另开卡片 (Q211, 见 9.7):

> 1. 插件列表支持长按多选 (窄列和宽列均支持).
> 2. 窄列时三点按钮的纵向位置希望与宽列一致 (即参考版本即开发者这两行或三行的位置, 做垂直居中, 注: 有更新时, 版本内容是两行), 另外希望可以稍微靠右一点点, 为内容区留出多一些空间 (靠右为可选项, 可根据下面的第三点决定是否协调处理).
> 3. 窄列时, 所有状态全部替换为图标 (图标的位置统一放置在标题行的最右侧, 注意避免加入图标后影响原有的行高, 所有状态图标的大小保持视觉统一且与下方的三点按钮保持水平居中), 所有状态文字不再显示, 更新按钮也不再显示:
>    - 可下载: 下载图标. 点击图标可直接下载.
>    - 可更新: 主题色的版本提示 + 标题着色, 无图标.
>    - 下载过程: 圆形进度指示器按钮 (不再显示横向进度条和已下载大小等信息), "安装中" 处理方式类似. 点击图标按按钮默认行为执行.
>    - 启用失败等异常: 标题着色, 增加一个三角形内含叹号的与标题着色一致的图标 (尽量使用边框描画, 避免视觉重量过重). 点击图标可直接查看异常详情.
>    - 禁用: 标题着色 (另外标题下方的信息字段也希望做一下淡化处理), 无图标.
>    另外我想通过双击的方式快速启用和禁用插件, 但我不确定这是否是个好主意.
> 4. 窄列等级. 目前似乎只有两级 (普通和窄列), 希望增加一级, 即只去掉图标占位.

维护者看最终截图后的反馈 (2026-11-19, 原话):

> 效果非常好, 谢谢你.
> 1. 在最窄列宽时, 图标出现了缺失 (以 TS 插件为例可以明显看出).
> 2. 在最窄列宽时, 禁用的插件图标在亮色模式下着色过浅 (以 AutoJs4 插件为例可以明显看出), 其他两个列宽下, 着色正常.

两点都已修复, 见 T112 的修订与 P24.6.

### 9.2 现状与证据 (2026-11-18, 构建 6642, 临时 AVD)

- 圆环: 圆形 `MaterialProgressBar` 36dp, 与下载按钮 (`plugin_center_download_button_size`) 一样大, 线宽按比例约 3.4dp; 下载中的停止方块 12dp (24dp 的框), 安装中只有环; 下载, 安装与警告图标都在 24dp 的框中 (内边距 6dp); "更多" 为 36dp 按钮配 24dp 图标; 触摸范围 36dp (T25).
- 多列 (手机固定 2 列的 180dp 单元格, 平板竖屏 2 列 400dp, 横屏 4 列 320dp; 中 / 英, 亮 / 暗; 四个页面与 "更多" 菜单): 同一网格行的单元格高低不齐, 矮的下方留白而竖线穿过留白, 整体像表格; 留白处点按无反应, 按压效果只覆盖文字列; 180dp 时版本行的日期全被截成 "2026-1...", 标题中间省略, "已下载" 挤占标题; 320dp 时可更新行的版本也被截; 窄单元格的安装 / 启用要经 "更多" 两步 (附录 A Q92, T49).
- 测量截图, 圆环候选 (36 / 32 / 28 / 24dp), 多列原型 (卡片网格, 细线缩进) 与窄单元格操作的四种原型只在会话的临时目录与共享笔记目录; 入库的是最终效果 (9.6).

### 9.3 派生技术决策 (可推翻; 推翻要登记到 9.5 并说明理由)

- T100 圆环与图标的尺寸 (Q200, Q213): 行内圆环 `plugin_center_download_ring_size` 28dp (线宽约 2.7dp), 居中于 36dp 按钮, 触摸范围仍为 36dp; 下载中的停止图标内边距 9dp (18dp 的框, 方块 9dp); 实心的安装图标内边距 8dp (20dp, 原为 24dp); 下载, 警告等其余图标保持 24dp. 只改内边距而图片不变时重新设置图片, 否则 ImageView 不会按新的内边距重新适配.
- T101 多列的细线缩进 (Q202 非推荐项 B): `ColumnGridDividers(insetInColumns = true)`, 两列及以上时横线两端各缩 16dp, 列间竖线上下各缩 12dp, 颜色仍取主题的 `listDivider`; 单列保持通栏的线. 卡片网格留给 ui-theme 主题的新风格 (9.7).
- T102 整格可点 (Q201): 行的根布局 `TopAlignedRowLayout` 带前景 `?selectableItemBackground`, 并经 `pressSource` 取用文字列的按下 / 聚焦状态与触点, 按压效果覆盖整个单元格 (包括网格行中内容下方的空白); 点按根布局也打开详情; 文字列仍是唯一的无障碍焦点 (根布局 `importantForAccessibility="no"`).
- T103 窄单元格的版本行不带日期 (Q203): `PluginCenterRowCompaction.versionSummary(narrow = true)` 只显示 "1.1.0 (14)", 新版本行同样; 详情中仍有日期.
- T104 窄单元格的状态图标 (维护者 2026-11-19 第 3 点; 取代附录 A Q95 的版本号前下载标记): 窄单元格不显示任何状态文字 ("可更新", "新安装", "启用失败" 等提示, 进度条与状态行, "更新" 按钮). 状态图标在标题行末尾, 高 20dp, 与 "更多" 同为 36dp 宽并位于其正上方, 不改变标题行高度; 文字列上的触摸代理给它 36dp 的点按范围. 未安装为下载图标, 下载中为 20dp 圆环加停止图标 (12dp 的框), 安装中为圆环, 已下载为安装图标 (15dp), 下载失败与启用失败为描边的警告三角 (`ic_warning_outline_24dp`; 下载失败取警示色, 启用失败与标题同色). 点按的作用与宽单元格的主操作相同; 启用失败的警告再次显示上次启用的错误 (`Listener.onEnableFailure`, 没有记录时打开详情). 有更新时标题取主题色, 版本两行仍可发起更新, 没有图标; 已安装而关闭的插件标题变淡, 版本, 作者与描述 alpha 0.6. "暂缓的插件" 页面的锁定说明行保留 (不是状态文字), 锁定时状态图标置灰且不可点.
- T110 窄单元格的 "更多" (维护者第 2 点): 与宽单元格一样相对版本与作者两行 (有更新时为版本两行) 垂直居中; 窄单元格根布局的末端内边距由 8dp 改为 4dp, "更多" 与状态图标一同向边缘移 4dp, 内容区多出 4dp.
- T111 三档宽度 (Q209, 维护者第 4 点): `PluginCenterRowCompaction.Width`: 宽 (340dp 及以上) 不变; 紧凑 (260 - 339dp, 例如平板横屏 4 列的 320dp) 只省略大图标, 其余同宽单元格; 窄 (窄于 260dp, 例如手机固定 2 列的 180dp) 再按 T103, T104, T110. 宽度未知 (0) 时按宽处理.
- T112 标题前的小图标 (Q209 追加, Q214, Q215): 省略大图标的单元格在标题前显示 `title_icon` (`PluginIconView`), 紧凑单元格 22dp, 窄单元格 18dp, 向起始方向偏 2dp, 使圆形边缘与下方文字的左缘看齐 (量得原先约靠右 3dp); 不接收点按, 无障碍不朗读; 经 `PluginIconView.onImageChanged` 显示大图标的图片 (包括 Glide 稍后加载的图片: 取 `TransitionDrawable` 的最后一层, 复制后恢复为不透明), 插件关闭时一同去色.
  修订 (维护者 2026-11-19 看最终截图后的两点反馈, 9.1; `455bfc7dd`): (1) 小图标的起始边缘被裁掉: 向起始方向偏的 2dp 落在文字列 8dp 的起始内边距里, 被文字列的 `clipToPadding` 裁掉 (纯色的 TypeScript Engine 图标最明显) -> 偏移改到标题行 (`title_row` 的 marginStart -2dp, 图标本身不偏, 各位置与之前相同), 文字列 `android:clipToPadding="false"`; (2) 小图标过浅: 小图标直接使用大图标 192 px 的位图, 由渲染器缩到 54 px (窄) / 66 px (紧凑) 时细笔画极浅 (启用的插件也浅, 停用的再叠加 0.5 透明度的去色后几乎是白色) -> `PluginIconScaling` 按小图标的显示像素尺寸逐级减半生成位图 (每次带过滤的减半是方框滤波), 换档时重新生成, 同一图片同一尺寸不重复缩放. 窄单元格截图量得: 图标起始边缘 x 52 -> 42 px (完整), Batch Rename 最深灰度 216 -> 39, 停用的 AutoJs4 Runtime 218 -> 144.

### 9.4 阶段任务

### P24 圆环按钮大小与多列布局 (子会话 pc2-row-polish; 本节唯一写者; 文件: 行布局 `plugin_center_recycler_view_item.xml`, 两个圆环布局, `values/dimens.xml`, 新图标 `ic_warning_outline_24dp.xml`, `PluginCenterItemViewHolder` / `PluginCenterItemAdapter` / `PluginCenterFragment` / `PluginCenterRowCompaction` / `PluginCenterUpdateLine` / `PluginIconView`, `ui/widget/ColumnGridDividers` / `TopAlignedRowLayout`; 设备: 临时 AVD)

- [x] P24.1 测量与选择题: 量出现有尺寸 (9.2); 圆环四个尺寸与多列现状 / 原型的真实页面截图 (手机 2 列, 平板竖横; 中 / 英, 亮 / 暗); 三轮选择题 Q200 - Q204, Q209 - Q216 (9.5).
- [x] P24.2 圆环与图标的尺寸 (T100). 完成于 `dc11cb988`: `dimens.xml` (`plugin_center_download_ring_size`, `plugin_center_download_stop_padding`, `plugin_center_install_icon_padding`), `plugin_center_item_download_ring.xml`, ViewHolder `renderInstallButton`.
- [x] P24.3 多列的细线缩进与整格可点 (T101, T102). 完成于 `dc11cb988`: `ColumnGridDividers` (`insetInColumns`), `TopAlignedRowLayout.pressSource`, 行布局的根前景, ViewHolder 的点按与触点转发, `PluginCenterFragment`.
- [x] P24.4 三档宽度, 小图标与窄单元格的状态图标 (T103, T104, T110 - T112). 完成于 `dc11cb988`: `PluginCenterRowCompaction` (`Width`, `widthOf`, `COMPACT_BELOW_DP`, `versionSummary`), 行布局的 `title_row` / `title_icon` / `title_status`, 新布局 `plugin_center_item_title_ring.xml`, ViewHolder (`compactRow`, `renderTitleStatus`, `titleStatusOf`, `applyNarrowDimming`, 触摸代理; 移除 Q95 的标记), `PluginCenterUpdateLine.buttonAllowed`, `PluginIconView.onImageChanged`, `PluginCenterItemAdapter.Listener.onEnableFailure` 与片段的实现.
- [x] P24.5 测试, changelog, 检查脚本与证据: 设备测试 `PluginCenterRowPolishDeviceTest` (新, 5 例, 另有截图入口 `captureScreens`, 不带参数时跳过); 更新 `PluginCenterColumnsDeviceTest`, `PluginCenterUpdateEntriesDeviceTest`, `PluginCenterRowStateDeviceTest`; 单测 `PluginCenterRowCompactionTest` 增 2 例; 驱动 `tools/plugin-center/p24_row_polish_check.py` (shots, tests); changelog v6.8.1 两条改写并写全 10 种语言 (9.8), 没有新文案 (11 个 values 目录不改); 证据 `docs/plugin-center/evidence/P24-pc2_row_phone_api33-6642-20261119.md`. 代码与测试随 `dc11cb988`, changelog `e596d67a9`, 证据与本节随本节的提交.
- [x] P24.6 维护者用中 / 英, 亮 / 暗截图确认最终效果 (手机 2 列与单列, 平板竖屏 2 列与横屏 4 列). 第一次 (2026-11-19) 维护者反馈窄单元格小图标的两点 (9.1), 已修复于 `455bfc7dd`: `PluginIconScaling.kt` (新), ViewHolder `showSmallIcon` 与 `compactRow`, 行布局文字列 `clipToPadding="false"`; 新增设备测试 `PluginCenterRowPolishDeviceTest#theSmallTitleIconIsWholeAndAtItsSize` (纯色图标在起始边缘仍是原色, 小图标的位图与其显示尺寸相同); 入库截图换成修复后的. 第二次 (2026-11-19) 维护者看修复后重拍的截图, 回复 "确认, 定稿"; 第 9 节 P24.1 - P24.6 全部完成.

### 9.5 待决事项与拍板结果 (Q200 - Q204, Q209 - Q216)

- Q200 [已决, 维护者 2026-11-19, 推荐项, 已实施] 圆环按钮调到多大 | 选项: **28dp (推荐; 线宽约 2.7dp, 停止方块 9dp)** / 24dp / 32dp | 影响: P24.2 | 来源: pc2-row-polish.
- Q201 [已决, 维护者 2026-11-19, 多选全选, 已实施] 多列下哪些地方欠佳 | 选项: 留白与分隔线 / 窄格信息被截 / 点按区域 / 窄格操作要两步 | 影响: P24.3, P24.4.
- Q202 [已决 B, 维护者 2026-11-19, 非推荐项, 已实施; 不要建议改回] 多列的改进方向 | 选项: A 卡片网格 (推荐) / **B 细线缩进** / C 只修所选问题 | 维护者原话: "当前宿主主题选择 "细线缩进", 未来其他主题 (如 M3 等) 可以考虑卡片网格." | 影响: P24.3 | 卡片网格见 9.7.
- Q203 [已决 A, 维护者 2026-11-19, 推荐项, 已实施] 窄单元格的版本行是否去掉日期 | 选项: **A 窄格去掉日期 (推荐)** / B 保持截断 | 影响: P24.4.
- Q204 [已决, 维护者 2026-11-19 以消息作答, 没有选任何选项, 已实施] 窄单元格的主操作要点两步, 怎么改 | 选项: A 底部一行并对齐 (推荐) / B 底部一行跟在内容后 / C 放回 "更多" 旁 / D 保持现状 | 维护者改发 9.1 的四点要求: 主操作仍在 "更多" 中, 状态全部改为标题末尾的图标, 点按图标即可下载, 停止, 安装或查看失败原因 (T104, T110, T111) | 影响: P24.4.
- Q209 [已决 A, 维护者 2026-11-19, 推荐项加追加, 已实施] 中间档的上限 | 选项: **A 窄于 340dp (推荐)** / B 窄于 360dp / C 窄于 300dp | 追加 (原话): "另外希望在标题栏左侧增加缩小版的图标 (可适当撑起标题栏行高), 根据不同的尺寸查看一下效果, 如果效果都很差, 再考虑移除掉不显示." (T111, T112) | 影响: P24.4.
- Q210 [已决 A, 维护者 2026-11-19, 推荐项] 双击单元格快速启用 / 停用 | 选项: **A 不做双击 (推荐; 单击会因等待双击判定而慢约 300ms, 也易误停)** / B 只在窄列做 / C 所有宽度都做 | 影响: 无.
- Q211 [已决 A, 维护者 2026-11-19, 推荐项] 长按多选在哪里做 | 选项: **A 另开卡片, 排在本卡之后 (推荐)** / B 本卡接着做 | 影响: 9.7.
- Q212 [已决, 维护者 2026-11-19, 多选] 长按多选后的批量操作 | 选项: 启用 / 停用, 更新, 安装, 卸载 (全选) | 追加 (原话): "显示启动器图标开关; 显示插件开关; 自动检查插件更新开关." | 影响: 9.7 的卡片.
- Q213 [已决, 维护者 2026-11-19 自定义作答, 不是任何选项, 已实施] 已下载时的安装图标与文件管理器 APK 安装按钮同一图形, 换成哪个 | 选项: A system_update (推荐) / B download_done / C archive | 维护者原话: "我理解错了, 现有的两个语义都是 "安装", 图标保持现状即可, 不过希望可以调小一些, 目前视觉上明显感觉安装按钮过重也偏大一些. :)" | 结果: 图标不换, 宽单元格 24dp -> 20dp, 窄单元格 17dp -> 15dp (T100, T104) | 影响: P24.2, P24.4.
- Q214 [已决 A, 维护者 2026-11-19, 推荐项加追加, 已实施] 窄单元格标题前的小图标多大 | 选项: **A 18dp (推荐)** / B 22dp / C 不显示 | 追加 (原话, Q215 同): "另外视觉上会感觉到图标相较于下方的文字左边缘更靠右一些, 希望图标可以左移一些." (T112: 左移 2dp) | 影响: P24.4.
- Q215 [已决 A, 维护者 2026-11-19, 推荐项加追加, 已实施] 紧凑单元格标题前的小图标多大 | 选项: **A 22dp (推荐)** / B 18dp / C 不显示 | 追加同 Q214 | 影响: P24.4.
- Q216 [已决 A, 维护者 2026-11-19, 推荐项] 窄单元格按第 2, 3 点实施后的整体效果 | 选项: **A 可以, 继续 (推荐)** / B 需要调整 | 影响: P24.5, P24.6.

### 9.6 设备与数字

- 构建 6642 (debug x86_64, 隔离克隆, 变基到共享 master `f7ca3f2a7` 后重新构建, 设备测试与截图都用这个构建; 提交前再变基到 `59d6dad3b` 并重新编译, 单测通过); 临时 AVD `pc2_row_phone_api33` (API 33 google_apis, 1080x2400 480dpi = 360x800dp) 与 `pc2_row_tablet_api33` (1600x2560 320dpi = 800x1280dp, 横屏用 `wm size 2560x1600`), 无窗口, 用完即关.
- 尺寸: 圆环 36 -> 28dp (线宽约 3.4 -> 2.7dp), 停止方块 12 -> 9dp, 安装图标 24 -> 20dp, 按钮与触摸范围 36dp 不变; 多列横线两端各缩 16dp, 竖线上下各缩 12dp; 宽度档 340 / 260dp; 小图标 22dp (紧凑) / 18dp (窄), 偏移 2dp; 窄单元格状态图标高 20dp, 宽 36dp (圆环 20dp, 停止图标 12dp 的框, 安装图标 17 -> 15dp), 点按范围 36dp; 窄单元格末端内边距 8 -> 4dp; 关闭的插件各行 alpha 0.6.
- 单测: 插件中心与 `ui.widget` 86 个类 476 例全部通过 (`PluginCenterRowCompactionTest` 新增 2 例). 设备测试 (`p24_row_polish_check.py tests`): 10 个类 60 例通过, 4 例按设计跳过, 0 失败 (`PluginCenterRowPolishDeviceTest` 5, `Columns` 6, `RowState` 6, `UpdateEntries` 4, `DeferredPage` 6, `ActionPosition` 5, `Presentation` 6, `Category` 8, `UpdateAll` 4, `PluginIconGesture` 10).
- 小图标修复后 (`455bfc7dd`, 同一构建号 6642, 基于 `177868204`): 单测 86 个类 476 例通过; 10 个设备测试类 61 例通过, 4 例按设计跳过, 0 失败 (`PluginCenterRowPolishDeviceTest` 6).
- 截图: 手机 2 列 (180dp, 窄) 与单列 (360dp, 宽), 平板横屏 4 列 (320dp, 紧凑) 与竖屏 2 列 (400dp, 宽), 各为中文浅色与英文深色; 入库 6 张 (证据文件). changelog 2 条 x 10 种语言; `check_translations.py`, `generate_markdown.py --check`, ASCII 标点检查通过; 没有新文案.

### 9.7 后续 (不在本节实施)

- 长按多选 (维护者第 1 点, Q211 A, Q212): 由调度会话另发卡片, 排在本节之后 (改的是同一批文件: 行布局, ViewHolder, 适配器); 卡片草稿 `D:/idea-projects/.claude/boards/notes/plugin-center/pc2-multiselect-card-draft.md` (批量操作: 启用 / 停用, 更新, 安装, 卸载, 以及显示启动器图标, 显示插件, 自动检查插件更新三个开关).
- 卡片网格 (Q202): 宿主当前风格用细线缩进; 卡片网格留给 ui-theme 主题的新风格 (例如 M3), 由该主题决定是否采用, 本主题不再做.

### 9.8 changelog (v6.8.1, 已写入 10 种语言, 不新增条目)

- `feature` "插件列表支持多列显示" 一条改写括号中的多列部分: 多列时分隔线两端留出空白; 列宽不足 340dp 时以名称前的小图标代替插件图标, 不足 260dp 时还将安装按钮与启用开关移到 "更多" 菜单中, 不再以文字显示 "可更新", "新安装", "已下载" 等提示与下载进度, 改由名称颜色与名称右侧的图标表示 (点按图标可下载, 取消下载, 安装或查看失败原因), 已停用的插件整项变淡, 版本号不显示发布日期 (取代附录 A Q95 的 "未安装的插件在版本号前显示下载标记").
- `improvement` "列表项改为右侧固定两个按钮" 一条的末句改为: 点按列表项中按钮以外的任何位置 (包括多列时名称下方的空白处) 均可查看详情, 按压效果覆盖整个列表项.

### 9.9 文件地图

- 宿主新文件: `res/drawable/ic_warning_outline_24dp.xml`, `res/layout/plugin_center_item_title_ring.xml`, `core/plugin/center/PluginIconScaling.kt` (`455bfc7dd`).
- 宿主改动: `core/plugin/center/PluginCenterItemViewHolder.kt`, `PluginCenterItemAdapter.kt`, `PluginCenterFragment.kt`, `PluginCenterRowCompaction.kt`, `PluginCenterUpdateLine.kt`, `PluginIconView.kt`, `ui/widget/ColumnGridDividers.kt`, `ui/widget/TopAlignedRowLayout.kt`, `res/layout/plugin_center_recycler_view_item.xml`, `res/layout/plugin_center_item_download_ring.xml`, `res/values/dimens.xml`; `.changelog/lang_*.json` 10 个, `translation_baseline.json` 与生成的 README / CHANGELOG.
- 测试与工具: `app/src/androidTest/.../core/plugin/center/PluginCenterRowPolishDeviceTest.kt` (新), `PluginCenterColumnsDeviceTest.kt`, `PluginCenterUpdateEntriesDeviceTest.kt`, `PluginCenterRowStateDeviceTest.kt`; `app/src/test/.../core/plugin/center/PluginCenterRowCompactionTest.kt`; `tools/plugin-center/p24_row_polish_check.py`; `docs/plugin-center/evidence/P24-pc2_row_*-6642-20261119*`.
- 笔记: `D:/idea-projects/.claude/boards/notes/plugin-center/progress-pc2-row-polish.md`, `pc2-multiselect-card-draft.md`.

## 10. 追加需求: 插件列表长按多选与批量操作 (2026-11-19)

第 1 - 9 节与各附录继续有效, 本节的编号接着排: 阶段 P25 起; 派生决策 T120 - T134; 待决 Q220 - Q239. 本节自带需求, 现状, 决策, 阶段任务, 待决, 数字, 后续, changelog 与文件地图 (10.1 - 10.9), 本需求的写者 (子会话 pc2-multiselect) 只改第 10 节.

一句话: 插件列表 (窄列与宽列) 长按单元格进入多选, 点按切换, 可全选, 返回键退出; 底部的选择工具栏提供启用 / 停用, 更新, 安装, 卸载, 以及显示启动器图标, 隐藏插件, 自动检查插件更新三个开关的批量设置, 每项只作用于所选插件中适用的那些.

### 10.1 需求 (维护者 2026-11-19)

> 1. 插件列表支持长按多选 (窄列和宽列均支持).

Q212 (9.5) 定下的批量操作: 启用 / 停用, 更新, 安装, 卸载; 追加 (原话): "显示启动器图标开关; 显示插件开关; 自动检查插件更新开关." Q210 A: 不做双击. Q211 A: 另开卡片 (本节).

卡片草稿的默认 (已定): 长按单元格进入选择; 选择工具栏照搬文件管理器的多选 (全选可用, 返回键退出); 长按插件图标保持原有快捷方式; 启用 / 停用只作用于已安装且不处于目标状态的插件; 更新只作用于有更新的插件, 打开与 "全部更新" 相同的清单且只勾选所选插件; 安装只作用于未安装的插件, 逐个加入后台下载与安装; 卸载依次弹出系统卸载确认. 不在范围: 更新数角标, 独立的插件详情页, 前台服务与下载通知.

### 10.2 现状与证据 (2026-11-19, 共享 master `1475ce1a1`)

- 单元格没有长按 (只有插件图标有长按快捷方式, PluginIconGesture); 点按打开详情, "更多" 与主操作各为按钮.
- 文件管理器 (ui/explorer) 的多选: 底部选择工具栏 (上行 32dp "已选 N 项", 下行 64dp 按钮: 退出 | 最多 4 个主按钮 | 更多), 不适用的按钮置灰 (alpha 0.38) 而不隐藏, 滑入滑出动画, 导航栏同色; 选中行高亮, 行内按钮隐藏; 没有全选. 其类与布局在 inrt-slim P4.3 的搬迁名单 (移到 app 风味), 插件中心在 main 中不能引用.
- 三个开关的存储都按包名, 立即生效: `PluginLauncherIconController.setShown` (异步, 需有启动器入口), `PluginVisibilityStore.hide` (隐藏后不在列表中, 取消隐藏在插件中心设置页), `PluginUpdateCheckStore.setEnabled` (全局开关 `PluginOnlineSettingsStore.isAutoCheckUpdatesEnabled` 关闭时单个开关不起作用).
- 单个启用要经过授权, 本地网络权限与 ABI / 16 KB 对齐提示 (各按需出现), AIDL 插件还要实时探测; 单个卸载先宿主确认框再发 `ACTION_DELETE`; 单个安装经宿主版本 / 设备检查提示后交给应用级下载管理器 (并发上限, 其余排队).
- 原型截图与选择题截图只在会话临时目录与共享笔记目录; 入库的是最终效果 (10.6).

### 10.3 派生技术决策 (可推翻; 推翻要登记到 10.5 并说明理由)

- T120 自有选择工具栏: 插件中心不引用文件管理器的工具栏类与布局 (inrt-slim P4.3 会把它们移到 app 风味), 在 `core/plugin/center/selection` 自建 `PluginCenterSelectionToolbar` 与两个布局, 尺寸, 颜色, 置灰与动画同文件管理器 (上行 32dp 计数, 下行 64dp 按钮, 主题色底, 导航栏同色, 120 / 90 ms 滑入滑出). 两套工具栏是否合并留给 inrt-slim 与 ui-theme 之后 (10.7).
- T121 "暂缓的插件" 页面不进入选择: 该页什么都不安装 (P23.2), 行只有详情, 全部批量操作都不适用.
- T122 选择与重新渲染: 可选择的插件是最近一次渲染的整份列表 (分块提交期间也是整份); 分类, 过滤, 搜索或刷新后保留仍在列表中的插件并换成新条目, 其余移出选择; 选择期间停用下拉刷新. 旋转或页面重建后恢复选择 (按包名保存, 重建后第一次渲染时只恢复仍在列表中的插件).
- T123 选择按包名记, 依选择顺序.
- T124 退出选择: 返回键 (独立页用只在选择中启用的 `OnBackPressedCallback`; 主页 "插件" 标签经 `PluginFragment.onBackPressed`, 先于抽屉与双击退出), 工具栏的 "退出", 取消最后一个所选, 离开 "插件" 标签.
- T125 主页 "插件" 标签在选择期间隐藏悬浮按钮 (展开的菜单先收起), 退出后只在由选择隐藏时恢复.
- T126 批量启用逐个串行: 每个插件照单个启用的链路 (授权, 本地网络权限, ABI / 对齐提示, AIDL 探测), 提示只在需要的插件上出现, 在提示中取消只跳过该插件; 停用直接写入. 已处于目标状态的跳过.
- T127 批量安装: 只作用于未安装的插件; 已下载的直接安装, 正在下载的跳过, 其余逐个经过安装前提示 (宿主版本, 16 KB 对齐, ABI, 各按需出现) 后加入应用级下载队列 (并发上限照旧, 其余排队), 行上照常显示圆环; 下载完成后照单个安装的方式安装.
- T128 批量卸载: 一个宿主确认框列出将卸载的 N 个插件 (Q224), 确认后依次发系统卸载 (`ACTION_UNINSTALL_PACKAGE` 带返回结果), 上一个返回后再发下一个, 返回后按插件是否仍已安装判断; 在系统框中取消只跳过该插件. 发系统卸载的一步可替换 (`PluginCenterBatchUninstall.launcher`), 设备测试用桩, 不代点系统框.
- T129 批量更新: 打开 "全部更新" 的清单 (`PluginUpdateAll.showChecklist(preselected = ...)`), 只勾选所选插件中可更新的; 可能不适用的仍不勾选; 其余流程 (进度框, 汇总) 同 "全部更新".
- T130 适用性: 每项操作的按钮在没有适用插件时置灰; 执行结束后提示处理与跳过的个数 (例如 "启用: 已处理 3 个, 跳过 2 个"), 不适用的插件计入跳过; 有失败时改为汇总框列出失败的插件 (Q226).
- T131 批量执行: `PluginCenterBatchRun` 逐个串行执行, 每个插件的步骤结束 (完成, 跳过或失败) 后才开始下一个, 提示不会叠在一起; 开始时退出选择 (Q223); 执行期间再次进入选择时工具栏按钮置灰; 页面离开时停止尚未开始的插件.
- T132 提示的取消回调: 启用前与安装前的各个提示 (授权, 本地网络权限, 宿主版本, 16 KB 对齐, ABI, 降级重装) 增加可选的取消回调 (默认什么都不做), 单个操作的行为不变, 批量操作借此在取消时跳过该插件.
- T133 夜间标志随启动同步 (P25.9 反馈): `ViewUtils.isNightModeEnabled` 是持久化的标志, 只在应用运行期间随配置变化更新; 应用未运行时切换过系统主题, 标志就会过时, 插件图标 (变体与缓存键), 图标背景与分类栏按它取另一主题的样式 (平板截图第二次开机所见: 亮色界面上的夜间图标). 跟随系统时 `App.setUpDefaultNightMode` 启动即按当前配置改写标志.
- T134 关闭的插件图标的透明度 (P25.9 反馈): 灰度后再乘 alpha 0.5, 亮色背景上对比度约 2.6:1 (暗色约 4.6:1), 显得过浅; 亮色主题改为 0.75 (约 4.8:1), 暗色保持 0.5. 由 `PluginCenterItemViewHolder.offIconAlpha` 按界面实际的夜间配置取值, 列表各列宽与插件信息对话框共用.

### 10.4 阶段任务

### P25 长按多选与批量操作 (子会话 pc2-multiselect; 本节唯一写者; 文件: 新目录 `core/plugin/center/selection/`, `PluginCenterRowSelection.kt`, `PluginCenterFragment` / `PluginCenterItemAdapter` / `PluginCenterItemViewHolder` / `PluginCenterActivity`, `ui/main/plugin/PluginFragment`, `ui/widget/TopAlignedRowLayout`, `update/PluginUpdateAll` / `PluginUpdateAllDialog` / `PluginUpdateAllSelection`, 两个新布局与 `fragment_plugin_center.xml`, 新图标; 设备: 临时 AVD)

- [x] P25.1 调研与第一轮选择题: 适用页面, 三个开关的存储, 文件管理器工具栏 (10.2); 原型的真实页面截图 (手机单列与固定 2 列, 平板竖屏 2 列与横屏 4 列; 中 / 英, 亮 / 暗); 选择题 Q220 - Q223 (10.5).
- [x] P25.2 选择的进入与退出: 长按单元格进入 (插件图标的长按保持快捷方式), 点按切换, 全选 / 取消全选, 返回键, "退出", 离开标签退出; 窄列与宽列; 暂缓页不进入; 重新渲染时保留; 选择期间停用下拉刷新, 隐藏悬浮按钮 (T121 - T125). 验收: 设备测试覆盖单列与 2 列的进入, 切换, 全选, 返回键退出, 图标长按仍为快捷方式.
- [x] P25.3 选择工具栏: 计数, 全选, 按钮与 "更多", 不适用置灰, 主题色与导航栏, 动画 (T120, T130). 验收: 截图与设备测试 (按钮的启用状态随所选插件变化).
- [x] P25.4 批量启用 / 停用 (T126). 验收: 设备测试 (只作用于已安装且不处于目标状态的插件; 提示中取消只跳过该插件).
- [x] P25.5 批量更新与安装 (T127, T129). 验收: 设备测试 (更新清单只勾选所选的可更新插件; 安装只加入未安装且可下载的插件).
- [x] P25.6 批量卸载 (T128). 验收: 设备测试用可替换的卸载启动桩 (不代点系统框), 依次发出, 取消只跳过该个.
- [x] P25.7 三个开关的批量设置: 启动器图标, 隐藏插件, 自动检查更新 (Q222). 验收: 设备测试 (只作用于适用插件, 全局开关关闭时自动检查不可用).
- [x] P25.8 测试, 文案, changelog 与证据: 新设备测试类与回归 (10.6), 单测, 文案 11 个目录, changelog v6.8.1 写全 10 种语言, 检查脚本, 证据 `docs/plugin-center/evidence/P25-*`.
- [x] P25.9 维护者用中 / 英, 亮 / 暗截图确认最终效果 (手机单列与 2 列, 平板竖屏 2 列与横屏 4 列). 第一轮 (2026-11-20 01:37) 反馈亮色下关闭的插件图标过浅, 转 P25.10; P25.10 重拍后维护者于 2026-11-20 确认通过.
- [x] P25.10 按 P25.9 的反馈修正 (2026-11-20 01:37): 亮色模式下关闭的插件图标过浅 (T134), 过时的夜间标志 (T133), 批量卸载与批量隐藏的确认框支持 "不再提示" (Q224, Q225). 验收: 单测 (`DialogStateKeysTest`, 设置登记与分类), 设备测试 (勾选 "不再提示" 后该操作不再询问, 另一操作仍询问) 与回归, 中 / 英, 亮 / 暗重拍后维护者确认 (P25.9).

### 10.5 待决事项与拍板结果 (Q220 - Q239)

- Q220 [已决 (2026-11-20 00:15, 维护者选 A, 推荐项, 已实施)] 选择期间单元格的样子 | 选项: **A 勾选圈代替 "更多", 主操作隐藏, 所选格高亮 (推荐)** / B 只高亮所选格, 按钮全部隐藏 (同文件管理器) / C 同 A, 但未选的格不显示空圈 | 影响: P25.2 | 结果: 原型的 B / C 与外观切换已删除, 拼图 `pc2-q220-cell-look.png` 在共享笔记目录.
- Q221 [已决 (2026-11-20 00:15, 维护者选 A, 推荐项, 已实施)] "全选" 放在哪里 | 选项: **A 计数行末尾 (推荐; 下行按钮不变)** / B 下行第一个按钮 (把 "安装" 挤进 "更多") | 影响: P25.3 | 结果: 原型的 B (按钮行中的 "全选" 与其图标) 已删除.
- Q222 [已决 (2026-11-20 00:15, 维护者选 A, 推荐项, 已实施)] 三个开关的批量设置入口 | 选项: **A "更多" 中成对的菜单项 (显示 / 隐藏启动器图标, 隐藏插件, 打开 / 关闭自动检查更新) (推荐)** / B "更多" 中一项 "批量设置", 打开带三个三态开关的对话框 / C 每个开关一项, 点按后再选打开或关闭 | 影响: P25.7.
- Q223 [已决 (2026-11-20 00:15, 维护者选 A, 推荐项, 已实施)] 批量操作执行后 | 选项: **A 退出选择 (推荐; 同文件管理器)** / B 保持选择 | 影响: P25.4 - P25.7.
- Q224 [已决 (2026-11-20 01:37, 维护者选 A 并要求支持 "不再提示", 已实施)] 批量卸载前是否先由宿主确认一次 | 选项: **A 宿主确认框列出将卸载的 N 个插件, 确认后依次弹出系统卸载框 (推荐; 同单个卸载先确认)** / B 直接依次弹出系统卸载框 | 影响: P25.6, P25.10 | 结果: 确认框加 "不再提示" 复选框 (`NotAskAgainDialog`, 键 `DialogStateKeys.PLUGIN_BATCH_UNINSTALL_CONFIRM_PROMPT`), 勾选后批量卸载直接依次弹出系统卸载框.
- Q225 [已决 (2026-11-20 01:37, 维护者选 A 并要求支持 "不再提示", 已实施)] 批量隐藏插件前是否确认 | 选项: **A 确认框写明个数与取消隐藏的位置 (插件中心设置) (推荐)** / B 直接隐藏 | 影响: P25.7, P25.10 | 结果: 确认框加 "不再提示" 复选框 (键 `DialogStateKeys.PLUGIN_BATCH_HIDE_CONFIRM_PROMPT`, 与批量卸载的键分开, 也与单个隐藏的 `PLUGIN_HIDE_CONFIRM_PROMPT` 分开).
- Q226 [已决 (2026-11-20 01:37, 维护者选 "保持现状", 推荐项, 已实施)] 批量启用中某个插件启用失败时 | 选项: **A 不逐个弹出失败对话框, 结束后在汇总中列出失败的插件, 点按可看原因 (推荐)** / B 每个失败都像单个启用一样弹框, 关闭后继续下一个 | 影响: P25.4.
- Q227 [已决 (2026-11-20, 维护者选 "保持现状", 推荐项)] `NotAskAgainDialog` 在勾选 "不再提示" 的同时就写入键, 随后点取消也不再询问 (单个隐藏与 P25.10 的两个批量确认都是如此, 全应用 21 个文件使用该对话框) | 选项: **A 保持现状, 与其他用处一致 (推荐)** / B 只把批量卸载与批量隐藏改为确认时才记住 / C 共用对话框统一改为确认时才记住 (另开任务评估各用处) | 影响: P25.10.

### 10.6 设备与数字

- 构建: debug x86_64, 6.8.1 / versionCode 6642, 隔离克隆构建, 基于共享 master `a7e1874d0`; 落地前变基到 `dafb61053` (其间只多了 `docs/inrt-slim/ROADMAP.md`, 未重新构建). 宿主提交 `5746f5058` (代码, 文案, 单测, 设备测试, 驱动) 与 `e2d1578eb` (changelog).
- 临时 AVD (API 33 google_apis x86_64, 无窗口, `-gpu swiftshader_indirect`, 一次只开一台, 用完即关): `tmp_pc2ms_phone_33` (1080x2400, 480dpi; 单列 360dp 宽, 固定 2 列 180dp 窄), `tmp_pc2ms_tablet_33` (1600x2560, 320dpi; 竖屏 2 列 400dp 宽, 横屏 `wm size 2560x1600` 4 列 320dp 紧凑). 主机负载高时驱动用 zygote 重启切换语言会让 AVD 失去响应, 改为每种语言冷启动一次.
- 数字: 选择工具栏上行 32dp (计数居中, "全选" 在末尾), 1dp 分隔线, 下行 64dp 按钮 (图标 22dp); 不适用的按钮与菜单项 alpha 0.38; 滑入 120 ms, 滑出 90 ms; 单元格勾选圈 24dp.
- 单测 4 个类 15 例全部通过 (`PluginCenterSelectionTest` 4, `PluginCenterBatchActionsTest` 4, `PluginCenterBatchRunTest` 4, `PluginUpdateAllSelectionTest` 3).
- 设备测试 (手机 AVD, `p24_row_polish_check.py tests`): 新类 `PluginCenterMultiSelectDeviceTest` 9 例, 与回归 RowPolish 6, Columns 6, RowState 6, UpdateEntries 4, DeferredPage 6, ActionPosition 5, Presentation 6, Category 8, UpdateAll 4, PluginIconGesture 10 合计 70 例通过, 4 例按设计跳过, 0 失败.
- 截图: 手机单列与固定 2 列, 平板竖屏 2 列与横屏 4 列, 各有中文浅色与英文深色, 插件中心与主页 "插件" 标签各一组 (选择前, 选择中, "更多" 菜单), 共 48 张; 6 张入库, 拼图在共享笔记目录 `side-session-notes/local_e00e7a34-ebed-4c5d-8968-dfa4253fb5cd/pc2-ms-final-*.png`.
- 检查脚本: `check_translations.py` `CHANGELOG_TRANSLATIONS_OK languages=10`; `generate_markdown.py --check` `MARKDOWN_OK languages=10 artifacts=22`; `ascii_punctuation_check.py` PASS (0 处非 ASCII 标点).
- 证据: `docs/plugin-center/evidence/P25-tmp_pc2ms_33-6642-20261120.md`.
- P25.10 (2026-11-20): 隔离克隆基于共享 master `77d99290d` (inrt-slim P4.3 搬迁之后) 重新构建; 测试包用 `:app:compileAppDebugAndroidTestKotlin --rerun` 重编 (增量编译漏掉了 6 个搬到 `androidTestApp` 的测试类, 见 10.7). 关闭的插件图标 alpha: 亮色 0.75 (对比度约 4.8:1, 原 0.5 约 2.6:1), 暗色 0.5 (约 4.6:1). 单测 `DialogStateKeysTest` 18 个键与设置登记 / 分类检查通过. 设备测试 (手机 AVD): `PluginCenterMultiSelectDeviceTest` 10 例 (新增 1 例) 与回归 RowPolish 6, Columns 6, RowState 6, UpdateEntries 4, DeferredPage 6, ActionPosition 5, Presentation 6, Category 8, UpdateAll 4, PluginIconGesture 10, PluginInfoDialogIcon 2 合计 73 例通过, 4 例按设计跳过, 0 失败. `p24_row_polish_check.py SERIAL nightsync` (T133) 5 轮全部 PASS. 手机与平板重拍 (中文浅色, 英文深色), 证据中的 6 张截图换成新构建的, 拼图在共享笔记目录 `pc2-ms-p2510-*.png`.

### 10.7 后续 (不在本节实施)

- 插件中心与文件管理器的选择工具栏外观相同但各自实现 (T120); inrt-slim P4.3 搬迁与 ui-theme 新风格之后, 再决定是否合并为一个共享组件.
- `NotAskAgainDialog` 在勾选 "不再提示" 的同时就写入键, 用户随后点取消也不再询问 (单个隐藏与 P25.10 的两个批量确认都是如此); 维护者 2026-11-20 选择保持现状 (Q227); 以后要改, 宜对共用对话框的全部用处统一评估.
- inrt-slim P4.3 (`77d99290d`) 搬迁后, 搬迁前做过增量构建的克隆或工作区里, Kotlin 增量编译可能漏掉搬到 `androidTestApp` 的测试类 (测试包缺类, 运行时报 "Failed loading specified test class"); 本节的克隆用 `:app:compileAppDebugAndroidTestKotlin --rerun` 恢复.
- 英文主页标签 "DOCUMENTS" 在 360dp 宽度下折成两行 (原有现象).

### 10.8 changelog (v6.8.1, 10 种语言)

- 新条目, v6.8.1 `feature` 第 6 条 (紧接 "全部更新" 的条目), 10 种语言同时写入 `.changelog/lang_*.json`, 并经 `generate_markdown.py` 生成 README 与应用内 CHANGELOG (22 个产物), `check_translations.py --record-sync` 记录基线. 简体中文原文:
- `功能` 插件中心与主页插件标签页的插件列表支持长按多选 (单列与多列均可): 长按列表项进入选择, 点按切换所选, 可全选, 按返回键或点 "退出" 结束选择; 底部工具栏可对所选插件批量启用, 禁用, 更新, 安装与卸载, "更多" 菜单中还可批量显示或隐藏启动器图标, 隐藏插件, 开启或关闭自动检查更新; 每项操作只作用于所选插件中适用的那些, 没有适用的插件时按钮置灰, 完成后提示处理与跳过的个数, 有失败时列出失败的插件; 批量更新打开 "全部更新" 的清单并只勾选所选插件, 批量安装逐个加入后台下载, 批量卸载先确认一次, 再依次弹出系统的卸载确认 (长按插件图标仍打开插件的启动页; "暂缓的插件" 页面不支持多选)
- P25.10 (2026-11-20): 上一条的批量卸载一句之后补写 ", 批量隐藏插件也先确认一次 (两种确认均可勾选 "不再提示", 分别记忆)"; 另加两条, 同样 10 种语言, 位置与简体中文对应:
- `修复` (v6.8.1 `fix` 第 4 条, 紧接 "亮色主题下工具栏右上角菜单..." 一条) 夜间模式设为 "跟随系统" 时, 在 AutoJs6 未运行期间切换系统深浅主题后再打开 AutoJs6, 插件中心等界面的部分图标与颜色仍按切换前的主题显示的问题
- `优化` (v6.8.1 `improvement` 第 25 条, 紧接 "插件中心列表项不再另占一行..." 一条) 插件中心与主页插件标签页的插件列表及插件详情中, 已停用的插件的图标在亮色主题下颜色加深, 与背景的对比度更高

### 10.9 文件地图

- 选择与批量执行 (新目录 `app/src/main/java/org/autojs/autojs/core/plugin/center/selection/`): `PluginCenterSelection` (按包名, 依选择顺序, 重新渲染时保留, 重建后恢复), `PluginCenterBatchAction` (10 项操作: 4 个主按钮与 "更多" 中的 6 项, 适用性与次序), `PluginCenterBatchRun` (逐个串行, 汇总处理 / 跳过 / 失败), `PluginCenterBatchUninstall` (可替换的系统卸载启动), `PluginCenterSelectionToolbar` (计数行与 "全选", 按钮行, "更多", 置灰, 动画, 导航栏同色).
- 列表接入: `core/plugin/center/PluginCenterRowSelection.kt` (单元格的选择接口), `PluginCenterFragment` (长按进入, 返回键, 批量执行与汇总框, 下拉刷新与暂缓页), `PluginCenterItemAdapter` / `PluginCenterItemViewHolder` (勾选圈代替 "更多", 主操作隐藏, 选中高亮), `PluginCenterUpdateLine` (选择期间 "更新" 按钮占位不显示), `PluginCenterActivity` 与 `ui/main/plugin/PluginFragment` (返回键, 悬浮按钮, 离开标签退出), `ui/widget/TopAlignedRowLayout`.
- 提示的取消回调 (T132): `PluginNativeAlignmentPrompt`, `PluginAbiCompatibilityPrompt`, `PluginInstallCompatibilityPrompt`, `PluginLocalNetworkPermission`.
- 批量更新: `update/PluginUpdateAll` (`showChecklist` 的 `preselected`), `PluginUpdateAllDialog`, `PluginUpdateAllSelection`.
- 资源: `res/layout/plugin_center_selection_toolbar.xml`, `plugin_center_selection_action.xml`, `fragment_plugin_center.xml`; 图标 `ic_plugin_batch_{enable,disable,update,install,uninstall,launcher_icon,hide,auto_check}.xml`, `ic_plugin_selection_{checked,unchecked}.xml`; 文案 11 个 `values*` 目录各 11 条 (`text_plugin_batch_*`, `prompt_plugin_batch_*`).
- 测试: 单测 `app/src/test/.../selection/PluginCenterSelectionTest`, `PluginCenterBatchActionsTest`, `PluginCenterBatchRunTest` 与 `update/PluginUpdateAllSelectionTest`; 设备测试 `app/src/androidTest/.../PluginCenterMultiSelectDeviceTest` (新), `PluginCenterRowPolishDeviceTest` (选择截图); 驱动 `tools/plugin-center/p24_row_polish_check.py` (`shots --select / --select-more`, `tests` 含新类).
- 证据: `docs/plugin-center/evidence/P25-tmp_pc2ms_33-6642-20261120.md` (与 6 张截图).
- inrt-slim P4.3 (`77d99290d`) 搬迁后的实际位置: 设备测试在 `app/src/androidTestApp/.../core/plugin/center/` (`PluginCenterMultiSelectDeviceTest`, `PluginCenterRowPolishDeviceTest`), 单测仍在 `app/src/test/.../selection/` 与 `update/`, 其余主代码仍在 `app/src/main`.
- P25.10 (按 P25.9 反馈修正): `App.kt` (`setUpDefaultNightMode` 在跟随系统时按实际配置同步夜间标志, T133); `PluginCenterItemViewHolder` (`OFF_ICON_ALPHA_DAY` 0.75 / `OFF_ICON_ALPHA_NIGHT` 0.5 与 `offIconAlpha`, T134) 与 `PluginInfoDialogManager` (插件详情的图标共用 `offIconAlpha`); `PluginCenterFragment.confirmBatch` 改用 `NotAskAgainDialog` (Q224, Q225); `core/pref/keys/DialogStateKeys` 两个新键 `PLUGIN_BATCH_UNINSTALL_CONFIRM_PROMPT` / `PLUGIN_BATCH_HIDE_CONFIRM_PROMPT` 及 `app/src/testApp/.../DialogStateKeysTest`, `tools/settings/classification.json`, `docs/settings/inventory.md`; 设备测试 `PluginCenterMultiSelectDeviceTest.aTickedDoNotShowAgainSkipsTheConfirmationOfThatActionOnly`; 驱动 `p24_row_polish_check.py SERIAL nightsync` (T133 的冷启动检查).

## 附录 A 待决事项与拍板结果

编号从 Q1 起. 格式: `- Q编号 [状态] (来源) 问题 | 选项: A (推荐, 是否已先行) / B | 影响条目 | 改选返工`.

- (立项时无遗留待决; D1-D15 见第 2 节, 原始题目与选项见笔记 brief.md.)
- Q1 [已决 (2026-11-15 11:26, 维护者选 A 保持现状, 推荐项, 已实施)] (pc-p1-store, P1.2) GitHub 发布资产忽略 `If-Range` (验证器不符仍答 206, 证据 `evidence/P1.2-github-release-assets-20261115.md`), T3 原文只靠 `If-Range` 发现文件被替换 | 选项: A (推荐, 已先行) 仍发 `If-Range`, 并由客户端比对 206 响应的强 ETag (没有时比 Last-Modified) 与 `meta.json` 保存的值, 不同即丢弃 `.part` 从头下载; 索引包另有最终 SHA-256 兜底 / B 服务器忽略 `If-Range` 时不续传 (GitHub 上的官方插件失去续传) / C 只靠最终 SHA-256 (URL 包无法发现文件被替换) | 影响 P1.2, P1.4 | 改选返工: B 约半天, C 约 15 分钟
- Q30 [已决 (2026-11-15 11:26, 维护者选 A 保持现状, 推荐项, 已实施)] (pc-p4-category, P4.2) 主页切到其他标签再回到插件标签, 算不算 D14 的 "重新进入" (分类回到 "全部") | 选项: A (推荐, 已先行) 算, 回到 "全部" (与切标签时搜索被清除一致, 沿用插件中心置顶 "会话" 的现有定义: 切标签或关闭页面即结束) / B 不算, 保持到主页 Activity 关闭 | 影响 P4.2 | 改选返工: 删 `PluginCenterFragment.onAttentionSessionEnded` 里的 1 行 reset 并改 1 个设备测试用例, 约 15 分钟
- Q31 [已决 (2026-11-15 11:26, 维护者选 B, 非推荐项, 不要建议改回; 已由 pc-p2-manager 实施, `a43c8a2dc`)] (pc-p4-category, P4.1) 向导目录补录的 AutoJs4 Runtime, Bundled Libraries, Java Libraries 归哪个分类 | 选项: A (推荐, 曾先行) 三个都归 "脚本运行时" / B 新增 "脚本库" 分类放 Bundled Libraries 与 Java Libraries, AutoJs4 Runtime 仍在 "脚本运行时" | 影响 P4.1, 安装向导分组, changelog v6.8.1 分类筛选条目 | 结果: 新枚举值 `LIBRARY` 紧随 `RUNTIME`, 11 种语言文案, 向导多一组, changelog 措辞 10 种语言; 标签行与向导分组跟随枚举, 不写死分类数量
- Q32 [已决 (2026-11-15 11:26, 维护者选 A 并入批次 2, 推荐项; 已由 pc-p2-manager 验证并修复, `287be689c`)] (pc-p4-category 的发现) `PluginCenterActivity` 旋转时先恢复旧列表 Fragment 再被 replace, 旧实例多跑一次 load 并可能提前消耗置顶 | 选项: A 并入批次 2 的 P2 卡 (推荐) / B 批次 3 / C P7 / D 不处理 | 影响 P2.4, P3.3 的旋转场景 | 结果: 属实 (修前旋转后建视图的列表 Fragment 2 个, 销毁 1 个, 模型换新, 置顶被消耗; 修后 1, 0, 同一模型, 置顶保留); Activity 只在 FragmentManager 中没有列表 Fragment 时才 replace; 设备用例 `PluginCenterCategoryDeviceTest#aRotationBuildsOneListFragmentAndKeepsThePinsAndTheChoice`, 证据 `evidence/Q32-pc_p2_api33-6640-20261115.md`
- (pc-p2-manager 无新待决; 新编号从 Q33 起. 新增派生决策 T17 (D5 的前台判定) 见第 3 节.)
- Q33 [已决 (2026-11-16 维护者选 B (非推荐项, 不要建议改回): 降级重装计划写入仓库 meta.json 跨进程恢复, 并改用带结果的卸载请求, 卸载框返回而插件仍在时结束计划; 已由 pc-p6-prefetch 实施于 `6e6f43cff`, 证据 `evidence/Q33B-pc_p6_api33-6640-20261116.md`: downgrade / downgrade-restart / downgrade-cancel 三个场景 PASS; 恢复后不自动弹卸载框见 Q39)] (pc-p3-rows, P3.5) 降级重装计划的生命周期 | 选项: A (推荐, 曾先行) 计划只在进程内: 系统卸载框被取消时计划保留, 之后无论从哪里卸载, 卸载后都自动装配套版本, 再点 "重新安装" 会重新发起 (命中仓库不再下载); 进程结束即丢弃计划, 卸载后行显示未安装, 由用户再点安装 / B 计划写入仓库 `meta.json` 跨进程恢复, 并改用带结果的卸载请求, 卸载框返回而插件仍在时结束计划 | 影响 P3.5 | 改选返工: B 约半天 (仓库元数据字段, 恢复, 卸载结果回调与单测)
- (pc-p3-rows 新待决 Q33; 新编号从 Q34 起.)
- Q34 [已决 (2026-11-16 13:42, 维护者选 A 保持现状, 推荐项, 已实施)] (pc-p5-update-all, P5.3) 第三方插件库的更新 (索引未声明签名证书, 不满足 D11 跳过确认的前提) 在 "全部更新" 里也不弹 "APK 信息" 确认框 | 选项: A (推荐, 已先行) 不弹: 覆盖安装要求与已装版本同一签名 (由系统保证), 安装包仍过大小, SHA-256, 包名, 版本等校验, 清单本身就是确认 / B 第三方条目在清单里默认不勾选并标出 "第三方", 勾选即视为确认 / C 第三方条目不进 "全部更新", 只能在各自的行上更新 (仍弹确认框) | 影响 P5.3, P6 (预下载同用可更新集合, 选 C 时一并排除) | 改选返工: B 约 1 小时 (标记文案 11 种语言, 默认勾选与单测), C 约半小时 (可更新集合加条件与单测)
- Q35 [已决 (2026-11-16 13:42, 维护者选 A 保持现状, 推荐项, 已实施)] (pc-p5-update-all, P5.1 / P5.3) 一轮 "全部更新" 跟随插件中心页面: 旋转屏幕或退出插件中心 (页面被销毁) 即结束这一轮, 进度框关闭, 不显示汇总; 正在下载的那个由下载管理器照常下完并停在 "已下载", 尚未开始的不下载, 已弹出的安装器仍可确认; 按 Home 离开不受影响 | 选项: A (推荐, 已先行) 保持 (与安装向导一致; 再点 "全部更新" 时已下载的包不再请求) / B 改为应用级运行: 页面重建后进度框重新挂上, 退出插件中心后继续下载, 安装只在插件中心在前台时进行 (D5), 否则停在 "已下载" | 影响 P5.1, P5.3 | 改选返工: B 约 1 天 (运行与页面解耦, 进度框重挂, 设备测试)
- (pc-p5-update-all 新待决 Q34, Q35, 未用 Q36, Q37; pc-p6-prefetch 在看板登记的 Q38, Q39 由 P7 回填本附录; 新编号从 Q40 起.)
- Q38 [已决 (2026-11-16 13:42, 维护者选 A 保持现状, 推荐项, 已实施于 `6e6f43cff`)] (pc-p6-prefetch, P6.2) 每天一次的后台索引同步从未被安排 (`PluginIndexSyncScheduler.schedulePeriodicSync` 自 6.7.0 Alpha12 起没有调用方, `PluginIndexSyncWorker` 实际不运行; "自动检查插件更新" 只在打开插件中心时按 1 小时间隔检查), 而 T13 要求预下载在索引同步成功后入队, 何时安排这个同步 | 选项: A (推荐, 已先行) 只在 "预下载更新包" 打开时安排每天的同步 (唯一任务 KEEP, 沿用同步任务原有约束), 关闭时取消同步与预下载; 同步成功后入队预下载. 不开预下载的用户没有新增后台请求 / B "自动检查插件更新" 打开 (默认开) 就安排每天的同步, 预下载开关只决定同步后是否入队 (所有用户每天多一次后台索引请求, 打开插件中心时的列表更新) / C 在 A 的基础上, 打开插件中心时前台刷新成功也入队预下载 (开关打开时更早拿到更新包) | 影响 P6.2 (`PluginUpdatePrefetchWorker.onSwitchChanged`, `PluginIndexSyncWorker`), 开关摘要 "随每天的更新检查" 的措辞 | 改选返工: B 约 30 分钟 (同步的安排挪到应用启动与自动检查开关, 改 switch 场景与开关摘要 11 种语言); C 约 30 分钟 (插件中心刷新成功处加一行入队, 补单测与设备断言)
- Q39 [已决 (2026-11-16 13:42, 维护者选 A 保持现状, 推荐项, 已实施于 `6e6f43cff`)] (pc-p6-prefetch, Q33 B) 进程重启后恢复的降级重装计划 (Q33 B) 要不要自动弹出系统卸载框 | 选项: A (推荐, 已先行) 不自动弹: 行显示 "已下载" 与 "重新安装", 用户再点 "重新安装" 才弹卸载框 (不再下载); 重启前已弹出的卸载框照常收取结果, 插件已在别处卸载的随即装上配套版本 / B 打开插件中心时对恢复的计划自动弹出卸载框 (重启后用户未操作就出现系统对话框) | 影响 Q33 B 实施 (`PluginReinstallPlans.resume`) | 改选返工: B 约 1 小时 (resume 里对已恢复且未请求过卸载的计划调用 askToUninstall, 改 2 个单测与 downgrade-restart 场景)
- Q40 [已决 (2026-11-16 17:10, 维护者选 A 保持现状, 推荐项, 无改动)] (pc-p7-closing, P7.3 OPD2413) 下载前的 ABI 提示 (6.7.1 起, `prompt_plugin_abi_mismatch_before_download`) 允许 "继续下载", 而下载后的包检查 (`52b378ff0` feedback-680 P1 起, `PluginPackageVerifier` 的 `AbiMismatch`) 在安装包确实不含本机 ABI 时必然拒绝: OPD2413 (只有 arm64-v8a) 上 Pytorch-AjPlugin (索引声明 armeabi-v7a / x86) 选继续后下载完 73 MB 才被拒绝, 安装包删除 | 选项: A (推荐, 已先行) 保持现状: 索引声明的 ABI 可能不准, 以安装包实际内容为准, 提示已说明没有交集 / B 提示改写为 "安装包确实不含本机 ABI 时将无法安装", 仍可继续 (1 条文案 11 种语言) / C 索引 ABI 与本机没有交集时不提供继续, 只能取消 (索引声明有误时无法绕过) | 影响 下载前 ABI 提示 (非本主题条目, 本主题已完成的条目不受影响) | 改选返工: B 约 30 分钟, C 约 30 分钟 (提示改为只告知并补单测)
- (P7.4 记录, 既有问题, 不修, 不设待决) `PluginWizardSelectionDeviceTest#manualSelectionShowsTransientCustomAndTheSamePresetCanBeReapplied` 卡在 `waitForIdleSync` (420 s 超时): 当前构建与主题开工前的 `dc5c4010b0` 上都复现, 卡住时 MainActivity 在前台持续出帧, 主线程等不到空闲; 证据 `evidence/P7-pc_p7_api33-6640-20261116.md`. (P14 补记) 同一类的 `allProfilesShowCheckboxesAndOnlyUninstalledAvailablePluginsCanChange` 在 P9 时也卡在 `waitForIdleSync`, 原因是首页欢迎提示条显示期间 MainActivity 持续出帧 (约 60 帧/秒, 浮动按钮锚在 pager 上又避让提示条), 已由 `cc4d85d10` (home-welcome-frames, 由 pc2-p9-columns 另起) 修复; `manualSelection...` 一例与它无关, 未处理.
- (pc-p7-closing 新待决 Q40, 已于 2026-11-16 拍板, 由调度会话写入; 新编号从 Q41 起.)
- (第二期立项 2026-11-16: 三轮选择题的结果编为 D16 - D27, 见第 6.3 节. 第二, 三轮提问时用过的题号 Q41 - Q48 依次对应 D20 - D27, 都已拍板, 不作为待决; 新编号从 Q49 起.)
- Q49 [已决 (2026-11-16 19:40 前后, 维护者选 A, 推荐项; 已由 pc2-p8-rows 实施, 见 P8.4)] (第二期立项, T25) 未安装行的 "更多" 菜单只有 "详情" 一项时还要不要显示 | 选项: A (推荐) 仍显示 "更多", 每行都是两格, 位置一致 / B 未安装行不显示 "更多" (点标题或描述即详情), 右侧只有下载按钮 | 影响 P8.1, P8.4 | 改选返工: 约 30 分钟 (一处可见性与两个设备断言)
- Q50 [已决 (2026-11-17 00:2x, 维护者选 A 320dp, 推荐项, 已实施; pc2-p9-columns 带 300 / 320 / 360dp 的中文与英文截图提问, 截图 `evidence/P9.4-*-cells-300-320-360-*.png`; 附录 A 由 P14 写入)] (第二期立项, T26) 插件列表自动分列时每列的最小宽度 | 选项: A (推荐初值) 320dp (1356dp 宽的平板横屏为 4 列) / B 300dp, 与文件管理器相同 / C 360dp (同一平板为 3 列) | 影响 P9.3, P9.4 | 改选返工: 改 `PluginCenterColumns.COLUMN_MIN_WIDTH_DP` 与 `PluginCenterColumnsTest` 的两个断言, 约 15 分钟
- Q51 [已决 (2026-11-16 19:40 前后, 维护者选 A, 推荐项; 由批次 8 的 P13 实施)] (第二期立项, T32) 3-Macaw Speech 与 3-Stone AI 改用共用库后, 用户设备上旧格式的未完成文件 (`<sha256>.part` 等) 怎么处理 | 选项: A (推荐) 适配层识别旧的未完成文件并导入共用库的仓库继续续传 (Stone AI 的模型可达 GB 级, 重下代价大) / B 不迁移, 升级后清掉旧的未完成文件并重新下载 | 影响 P13.2, P13.3 | 改选返工: A 改 B 删适配代码约 30 分钟; B 改 A 每个插件约 2 小时
- Q52 [已决 (2026-11-16 20:35, 维护者选 A, 推荐项, 已实施; 由此新增 T33)] (pc2-p8-rows, P8.1, T25) 行的两格 [主操作][更多] 放在哪里 (提问时附 360dp 手机宽度下三种版式的截图) | 选项: A (推荐) 放在版本行与作者行的右侧, 相对这几行垂直居中, 标题与描述占满文字列的宽度 (360dp 上标题约 268dp, 长标题不截断) / B 相对整行垂直居中, 与图标中心对齐 (T25 原文), 标题与描述都让出约 92dp, 长标题被截断 / C 标题占满宽度, 两格相对标题以下的部分居中, 描述变窄 | 影响 P8.1, P8.5, P9 (单元格内的版式) | 改选返工: B 或 C 约 15 分钟 (行布局与设备断言的说明)
- Q53 [已决 (2026-11-16 20:35, 维护者选 A, 推荐项, 已实施)] (pc2-p8-rows, P8.3) 新版本号后的 "更新" 小按钮的样式 | 选项: A (推荐) 描边胶囊: 文字与 1dp 描边同为状态色, 背景透明, 胶囊高 24dp, 触摸高度 32dp / B 色块胶囊: 状态色约 14% 透明度的底色, 无描边 | 影响 P8.3 | 改选返工: B 约 10 分钟 (背景与取色)
- Q54 [已决 (2026-11-16 21:40 前后, 维护者选 B 并补充 "插件描述右侧也为 16dp", 已实施)] (pc2-p8-rows, 维护者看 63751f63 走查截图时提出 "可更新" 角标离屏幕右缘过近, P8.1) 标题行角标 ("可更新", "已下载", "新安装") 的右边距 (提问时附 393dp 截图) | 选项: A (推荐) 角标右端与 "更多" 三点右端对齐, 距边 24dp / B 角标文字距屏幕右缘 16dp / C 整行右内边距改为 16dp, 两格一起左移 | 结果: B, 另把描述与其下的下载状态行的右侧也限制为距边 16dp; 两格位置不变 | 影响 P8.1, P9 | 改选返工: 约 10 分钟 (两个 dimen)
- Q55 [已决 (2026-11-16 21:50 前后, 维护者选 A, 推荐项, 已实施)] (pc2-p8-rows, 维护者提出 "更新" 按钮把新版本行撑高, 行距不一致, P8.3) 怎样让 "更新" 按钮不撑高行距 | 选项: A (推荐) 胶囊与文字行同高 (文字上下各 1dp, 约 20dp), 可点高度由中间区域的触摸代理补到 32dp / B 胶囊仍为 24dp, 布局上只占一行文字的高度, 上下伸入行间 | 结果: A; 改写 Q53 A 里 "胶囊高 24dp, 触摸高度 32dp" 一句 (描边样式不变), 可更新行 333 -> 295 px | 影响 P8.3, P9 | 改选返工: B 约 20 分钟
- Q56 [已决 (2026-11-16 22:00 前后, 维护者选 B, 非推荐项, 已实施)] (pc2-p8-rows, 维护者要求 "其他胶囊按钮" 与新的 "更新" 胶囊统一风格) 分类标签 (插件中心与主页插件页顶部) 的胶囊 | 选项: A (推荐) 与文字同高 (文字行 + 2dp, 约 21dp), 左右内边距 8dp / B 24dp 胶囊, 左右内边距 10dp / C 保持 32dp | 结果: B, 标签本身仍是 32dp 的可点范围 (胶囊上下各内缩 4dp 绘制), 标签栏上下内边距 6dp -> 4dp, 栏高 122 -> 110 px | 影响 P4 的分类标签 (`C/category/PluginCenterCategoryBar.kt`, `res/layout/fragment_plugin_center.xml`) | 改选返工: 约 10 分钟
- Q57 [已决 (2026-11-16 22:00 前后, 维护者选 A, 推荐项, 已实施)] (pc2-p8-rows, 维护者要求压缩顶部 "全部更新" 横幅的行高) 横幅的高度 | 选项: A (推荐) 最小高 32dp, 文字上下各 4dp, "全部更新" 按钮可点高 32dp, 上边距 8dp -> 6dp / B 最小高 36dp | 结果: A, 中文横幅 132 -> 88 px (英文较长时仍换两行) | 影响 P5 的横幅 (`res/layout/plugin_center_update_all_banner.xml`) | 改选返工: 约 5 分钟
- (pc2-p8-rows 新待决 Q52 - Q57, 均已拍板; 本卡未用 Q58 - Q59, pc2-p10-kit 用 Q60 - Q69.)
- (pc2-p11-app-update 记录, 不设待决) T22 的 "应用在前台 = 进程生命周期不低于 STARTED" 改为 T38: `ProcessLifecycleOwner` 只在运行时类路径上 (lifecycle-process 是传递依赖), 编译不过; 改用宿主已有的活动跟踪 (`AutoJs.instance.appUtils.currentActivity`, `PdfViewerLauncher` / `McpServerTool` 的先例), 不新增依赖, 也避开 Android 7.x 把前台服务算作前台的问题. 行为差别: 宿主的活动被别的窗口部分遮住 (paused) 时算不在前台, 下载完成停在 "已下载".
- Q64 [已决 (2026-11-17 00:58, 维护者选 A, 推荐项, 已实施)] (pc2-p11-app-update, P11.3) 应用更新进度框的按钮 (提问时附浅色与深色截图, `evidence/P11-progress-dialog-a-b.png`) | 选项: A (推荐, 已先行) 三个按钮 [浏览器下载] ... [取消下载] [后台下载], 与 6.8.0 的进度框一致, 改用浏览器前先确认会中断当前下载 / B 两个按钮 [取消下载] [后台下载], 浏览器下载只留在失败详情与更新对话框 | 影响 P11.3 | 改选返工: 约 10 分钟
- Q65 [已决 (2026-11-17 15:45, 维护者选 A, 推荐项, 已实施: pc2-q65-signer, `e68854fe3` / `f2461c9d5`, T42)] (pc2-p11-app-update 的发现, P11.6 API 28 AVD) Android 9 上 `PluginPackageVerifier.readArchive` 读不出安装包的签名证书: `getPackageArchiveInfo(GET_SIGNING_CERTIFICATES)` 不给 `signingInfo` (宿主自己的 6641 包: signingInfo null, `GET_SIGNATURES` 读出 1 个), 结果 `signerSha256` 为空. 插件中心对 "索引声明的证书" 与 "与已装插件的证书不同" 两项检查在为空时跳过 (检查被静默省略), 而 `requireOfficialSigner` (本地来源, 伴生包) 为空时一律拒绝 (Android 9 上本地官方插件装不上, 未实测). 应用更新已在自己的 `AppUpdates` 里回退到 `GET_SIGNATURES` (T36) | 选项: A (推荐) 把同样的回退移进 `PluginPackageVerifier.readArchive` (signingInfo 为空时再用 `GET_SIGNATURES` 读一次), 应用更新改用它; 在 API 28 (以及 29 - 32 中至少一台) AVD 上验证插件中心安装与伴生包本地安装, 由 P14 或单独一张卡做 / B 只在 changelog 记为已知问题, 不改 / C 不处理 | 影响 插件中心的包检查 (第一期 P1 / feedback-680 P1 的代码, 不属于 P11 的文件边界), 伴生包的本地安装 | 改选返工: A 约 1 小时 (含两个 AVD 的验证) | 实施结果 (pc2-q65-signer): `readArchive` 在读不出签名者时再用 `GET_SIGNATURES` 读一次, 应用更新改用它 (T42); 范围实测为 Android 9 与 10 (API 28 / 29 无 `signingInfo`, 30 - 33 有), 比登记时多了 Android 10. 修复后临时 AVD API 28 与 29 上: 索引声明的证书不符 -> UndeclaredSigner, 与已装插件证书不同 -> SignatureMismatch (都移出仓库), 证书相符 -> 交给系统安装器; 伴生包本地来源的官方 Pinyin4j 通过检查到达安装器确认页, 临时密钥副本仍报 UnofficialSigner; API 28 应用更新 signer 场景 SignerMismatch (signers 1); API 33 回归同样通过 (不回退). 插件中心 "从本地文件安装" 不经过这项检查, 不受影响. 单测 PluginPackageVerifierTest +4, AppUpdateArchiveTest 4. 证据 `evidence/Q65-pc2_q65-6640-20261117.md`, 工具 `tools/plugin-center/q65_signer_check.py`. changelog 不写: `PluginPackageVerifier`, 伴生包与新的应用更新都是 6.8.1 开发中加入的 (v6.8.0 没有这些文件), 已发布版本没有这个问题. 未用 Q90 - Q91. 未验证: 在系统安装器里点 "安装" 之后的完整安装 (不代点)
- (pc2-p11-app-update 新待决 Q64 (已决), Q65; 未用 Q66 - Q69. 新派生决策 T35 - T41 见第 6.4 节.)
- Q58 [已决 (2026-11-17 00:2x, 维护者选 A, 推荐项, 已实施; 由 P14 写入, T45)] (pc2-p9-columns, P9.3) 插件中心独立页的分隔线: 独立页的设置页主题 `AppTheme.Settings` 把 `listDivider` 设为无尺寸的颜色, 单列与多列都看不到行间线, 主页插件标签有行列线 (提问截图在调度会话的共享笔记目录 `pc2-p9-q58-*.png`, 不入库) | 选项: A (推荐) 独立页也画主页标签的行间线与列间线 / B 保持现状 (独立页无可见分隔线, 多列时单元格之间也无线) | 影响 P9.3 | 改选返工: 约 10 分钟 (独立页不传取线的主题)
- Q59 [已决 (2026-11-17 00:2x, 维护者选 A, 推荐项, 已实施; 由 P14 写入, T44)] (pc2-p9-columns, P9.5) 宽屏上安装向导的宽度: 向导对话框约 563dp, 按自动规则 (600dp 起分列) 在平板上也只有 1 列 (提问截图 `pc2-p9-q59-*.png`, 不入库) | 选项: A (推荐) 屏宽不小于 840dp 时向导取屏宽的 90% (上限 1200dp), 自动规则下也能分列, 更窄的屏幕保持 MaterialDialog 的宽度 / B 不加宽, 只有设为固定列数时向导才分列 | 影响 P9.5 | 改选返工: 约 15 分钟 (删 `PluginInstallWizardWidth` 的调用与一个单测)
- (pc2-p9-columns 新待决 Q58, Q59, 连同 Q50 均已拍板; 未用 Q60 - Q63. 它的派生决策由 P14 编为 T43 - T46. pc2-p12-model-font 无新待决, 未用 Q70 - Q74, 派生决策由 P14 编为 T47. pc2-p13-ace 未用 Q75 - Q79; pc2-p13-stone 未用 Q85 - Q89; pc2-q65-signer 未用 Q90 - Q91; P13 的接入做法由 P14 编为 T48.)
- Q80 [已决 (2026-11-17 16:25, 维护者在 pc2-p13-macaw 会话内选 A, 推荐项, 已实施; 由 P14 写入)] (pc2-p13-macaw, P13.2) 3-Macaw Speech 1.6.1 的 R8 release 候选包怎么复核 (debug 包已在临时 AVD API 33 / 24 通过本机 4 / 4 与真实 GitHub 下载) | 选项: A (推荐) 按插件 R3 / D180 惯例在 XQ-AT72 (QV710AF65F, 当时装 1.6.0 正式包 191) 直接升级到候选包, 跑 `device_smoke.py` (经 release 包下载 67 MB 识别与 31 MB 合成模型, 外放各播放一次, 约 10 分钟) / B 只在临时 AVD 装 6.8.1 debug 宿主与 release x86_64 包, 下载一个约 6 MB 的模型 / C 不复核直接发布 | 影响 P13.2 | 结果: XQ-AT72 上导入 1.6.0 的未完成文件 21037056 B, 续传只再下载 49289728 B (归档 70326784 B), 其余冒烟项通过
- Q81 [已决 (2026-11-17 16:3x, 维护者在 pc2-p13-macaw 会话内选 B, 非推荐项, 16:38 已重启; 由 P14 写入)] (pc2-p13-macaw, Q80 的冒烟) XQ-AT72 上 AutoJs6 宿主至少从 13:03 起无法启动 (系统等已退出进程的死亡通知, "refused to die" / "obituary delivery is slow", 每 2 秒重试, 不是该会话造成), 冒烟被卡住 | 选项: A (推荐) 先 `am force-stop` 宿主, 不行再 `adb reboot` / B 维护者手动重启 / C 改用 G8441 冒烟 / D 改为临时 AVD 复核 | 影响 Q80 | 结果: 维护者手动重启后冒烟继续并通过
- (pc2-p13-macaw 新待决 Q80, Q81, 均已拍板; 未用 Q82 - Q84.)
- (P14 记录, 不设待决) 共用库的已知局限 (P12 与三张 P13 卡的记录, 都已由各接入方用现有接口绕过; P14 不改共用库): 1 没有逐跳的重定向策略钩子: `DownloadFetcher` 在 `open` 之后强制 `instanceFollowRedirects = true`, 3-Stone AI 的白名单靠 `PolicyRedirectConnection` 自己逐跳 (不在白名单抛 SecurityException, 记为 SECURITY 不重试; 超过 8 跳或缺 Location 时把该 3xx 交给共用库, 记为 HTTP_STATUS 不重试), 与宿主 `FontSourceConnections`, Macaw `TransportUrlConnection` 是同一种包装; 共用库若加 `redirectPolicy(from, to)` 之类的钩子, 这些包装可以变薄; 2 本地写盘错误 (ENOSPC) 与 `store.commit` 的改名失败被归为 NETWORK (会自动重试): 3-Stone AI 按消息里的 ENOSPC / "No space left" 映射为存储空间不足; 宿主插件中心的批量安装下载前查缓存目录的可用空间, 单个下载与应用更新会显示为网络失败; 建议共用库加 STORAGE 类失败; 3 完成时不 fsync: 3-Stone AI 交接前对改名后的文件 `fd.sync()`, 宿主模型与字体落库跨文件系统复制时 fsync, 插件中心与应用更新交给系统安装器前不 fsync (安装器另行读取完整文件, 断电时最多再下一次); 4 没有 "交出文件" (move-out) API: 只当暂存的接入方 (宿主模型与字体, 3-Stone AI) 在 `usingKey` 里改名再删条目; 5 取消后被放弃的任务要等下一次读取返回才检查 `isAbandoned`, 其间同键的新任务可能与旧任务的最后一次写入交错写同一个 `.part`, 由最终 SHA-256 兜底 (整包重下一次); Macaw 在最后一个调用方取消时中止连接, 宿主插件中心与应用更新取消时也中止连接 (P3 / P11 的取消场景 GET 立即中止), 窗口很小. P14 的判断: 都不影响正确性 (哈希与大小校验在前), 也不是 6.8.0 已有行为的回退, 不必在 6.8.1 发布前修; 改共用库要重新产出 AAR 并更新三个插件的副本与锁文件, 适合单独一期. 未登记待决 (共用库方面; Q92 后来用于 P14.3 走查的发现, Q93 - Q95 未用).
- Q92 [已决 (2026-11-18, 维护者选 A 并调整, 三轮截图确认, 已实施 `e451ea527`, changelog `6f61c5105`; 由此新增 T49 与 Q93 - Q95)] (pc2-p14-closing, P14.3 真机走查) 手机把竖屏列数固定为 2 时 (Redmi 22120RN86C 360dp, 每列 180dp), 行的中间区 (版本行, 新版本行与 "更新" 按钮, 作者行) 夹在图标 (64dp) 与右侧两格 (36dp + 36dp) 之间只剩约 5dp, 屏幕上只有 1 px 宽的残影, "更新" 按钮看不到, 标题缩成 "A...r" (截图 `evidence/P14.3-bek749scrwv4wo8h-6641-20261118-port-2col-fixed.png`); 自动规则每列至少 320dp, 不受影响, P9.4 只验收了 300 / 320 / 360dp; 网格本身 (列数, 顶对齐, 两格位置) 正确 | 选项: A (推荐, 未先行) 窄单元格降级, 与文件管理器窄列的做法一致 (D19 "与文件管理器一致"): 单元格窄于约 260dp 时隐藏图标 (让出约 72dp), 180dp 时中间区约 80dp, 版本行与作者行按省略号截断, "更新" 按钮按 T33 换到下一行; 固定列数照旧生效 / B 固定列数也按每列至少 240dp 收敛 (360dp 手机竖屏固定 2 列实际为 1 列, 设置页副标题已显示实际列数), 设置说明 11 个目录补一句 / C 保持现状, 设置说明里注明窄屏上固定多列会挤掉版本与作者信息 | 影响 P9.3, P9.4 (行布局与绑定, `PluginCenterColumnsDeviceTest` 的窄单元格用例加 180dp), changelog v6.8.1 多列一条不变 | 改选返工: A 约 2 小时 (布局, 设备测试, 两种语言截图), B 约 45 分钟 (`PluginCenterColumns` 与单测, 设置说明 11 个目录), C 约 20 分钟 (设置说明 11 个目录) | 拍板 (维护者原话): 初始 "按建议选项实施. 关于 "更新" 按钮, 希望做出微调, 如果 "更新" 按钮无法与新版本文本在同一行, 则不再显示. 当存在版本更新时, 提供以下点击入口 (与 "更新" 按钮点击后效果一致): a. 新旧版本号 (两行) 文本. b. "三点" 菜单中, 且位于第二项 (设置于详情之间). c. 右上角 "可更新" 提示文本."; 看第一版后 (整体效果) "列宽过窄时, "可更新" 状态文本退化到不再显示 (直接用两行版本号及一行高亮新版本替代状态), 按钮 (如下载安装/启用禁用) 退化到更多菜单中, "新安装" 状态文本退化到不再显示且使用高亮标题为主题色 (注意对比度) 替代."; 看第二版后 (整体效果) "细节微调: 1. 已启用的复选框没有与主题色关联. 2. 标题变色机制目前仅作用于窄列, 希望扩展到所有情况 (宽列也应用标题变色机制). 3. 标题变色机制中, 警示色可能与主题色难以区分 (例如用户使用了红色作为主题色). 希望可以准备与红色色相相临的其他适合作为警示色的颜色, 当主题色与之相近时, 自动替换为其他警示色 (举个例子, 用户选择了红色作为警示色, 自动切换到紫红色或蓝紫色或其他更合适的颜色来表示警示), 同样注意与背景色的对比度避免过低导致难以辨识."; 第三版 "确认, 按此定稿 (推荐)". 实际做法见 T49, 截图与数字见 `evidence/Q92-pc2_q92_api33-6642-20261118.md` 与附录 B
- (pc2-p14-closing 新待决 Q92; 派生决策 T49 未用.)
- Q93 [已决 (2026-11-18, 维护者选 A, 推荐项, 已先行)] (pc2-q92-narrow-cells, T49) 更新下载进行中时 (按钮文字为 "取消下载"), 点按新旧版本两行或右上角 "可更新" 提示应当怎样 | 选项: A (推荐, 已先行) 与按钮一致: 取消下载; 三处入口在每个状态都等同按钮 (空闲更新, 下载中取消, 已下载安装, 安装中不可点), 无障碍名称随之变化 / B 下载中这两处不可取消: 恢复为普通文字 (点按打开详情), 取消只经按钮 (显示时) 与 "更多" 菜单 | 影响 T49 | 改选返工约 20 分钟
- Q94 [已决 (2026-11-18, 维护者选 A, 推荐项, 已先行)] (pc2-q92-narrow-cells, T49) 360dp 手机单列时, 带日期的新版本号 (约 139dp) 加按钮 (4dp + 48dp) 比可用的 181dp 多约 10dp, "更新" 按钮不显示 (393dp 及以上显示), 是否保持 | 选项: A (推荐, 已先行) 保持, 按字面规则: 360dp 单列靠版本两行, "可更新" 与菜单更新 / B 放不下时省略新版本日期再判断 (360dp 单列多数能显示按钮, 180dp 仍放不下) | 影响 T49 | 改选返工约 40 分钟
- Q95 [已决 (2026-11-18, 维护者选 A, 推荐项, 原话 "按推荐项实施, 请确保图标足够小, 不影响文字的行高, 且具备辨识度."; 已实施 `e451ea527`)] (pc2-q92-narrow-cells, T49) 窄单元格没有下载按钮后, 未安装插件与已安装且启用的插件外观完全相同, 只有打开 "更多" 才能区分, 是否加一个区分 | 选项: A (推荐) 版本行前加下载小图标 / B 保持外观相同 | 实际: 版本号前的下载标记, 宽高为文字大小的 0.92 倍 (箭头约与大写字母同高, 不超出文字行, 行高不变), 主题色 (对比度 2.3), 与文字间距 2dp; 不能安装的行 (第 8 节) 中置灰 | 影响 T49
- (pc2-q92-narrow-cells 记录, 不设编号) 标题颜色 (新安装 / 启用失败 / 停用) 是第二版的派生做法, 维护者选 "保持现状 (推荐, 已实施)", 随后在第二版的整体效果里要求扩展到所有宽度并让警示色避让主题色 (见 Q92 的第三段原话), 均写入 T49. 变基时第 8 节 (P23) 的行锁定已在共享 master 上, 窄单元格 "更多" 中的 "安装" 与下载标记随锁定置灰, 设备测试一例.
- (pc2-q92-narrow-cells 新待决 Q93 - Q95, 均已拍板; 派生决策 T49. 第二期没有遗留的待决.)

## 附录 B 设备与数字 (各阶段回填)

| 项目 | 设备 | 构建 | 数值 | 条目 |
|---|---|---|---|---|
| 命中校验耗时 (30 MB) | 临时 AVD `pc_p1_api33` (API 33 x86_64, 3 GB) | 6640 | 31465879 B: 46 / 74 / 76 ms (3 次) | P1.7 d |
| 命中校验耗时 (250 MB) | 临时 AVD `pc_p1_api33` (API 33 x86_64, 3 GB) | 6640 | 262152599 B: 791 / 984 / 753 ms (3 次) | P1.7 d |
| 再次安装的下载请求数 | 临时 AVD `pc_p1_api33` (API 33 x86_64, 3 GB) | 6640 | 0 个 GET (首次 1 个); 命中校验 4 ms (786779 B) | P1.7 a |
| 续传请求的传输字节 / 剩余字节 | 临时 AVD `pc_p1_api33` (API 33 x86_64, 3 GB) | 6640 | 472068 / 472068 (首个请求在 314711 B 处中断, 续传 206 带 `Range: bytes=314711-`) | P1.7 b |
| 下载中旋转屏幕 | 临时 AVD `pc_p2_api33` (API 33 x86_64) | 6640 | 下载开始后 2.3 s 旋转 (整次 9.8 s, `/slow/` 16 KiB / 200 ms); 1 个 GET 传完 786779 B; 重建的页面装上版本 40, 仓库删包, `from_uri` 副本 0 | P2.4 g |
| 下载中离开插件中心, 再安装 | 临时 AVD `pc_p2_api33` (API 33 x86_64) | 6640 | 离开于 2.5 s, 下载照常完成 (1 个 GET) 并停在 "已下载", 不弹安装器; 再装 0 个 GET, 命中校验 2 / 3 ms (786779 B) | P2.2 h |
| 经管理器的续传字节 / 剩余字节 | 临时 AVD `pc_p2_api33` (API 33 x86_64) | 6640 | 472068 / 472068 (首个请求在 314711 B 处中断) | P2.4 b |
| 装一个官方插件的点击次数 (修前 / 修后) | 临时 AVD `pc_p3_api33` (API 33 x86_64) | 6640 | 修前 (6.8.0) 3 次: 行上 "安装", 安装包信息对话框 "安装", 系统安装器 "安装"; 修后 2 次: 行右侧按钮, 系统安装器 "安装" (经 3-Setup Installer 时 1 次) | P3.3 |
| 行高 (未安装 / 已安装 / 可更新有设置) 与预加载 | 临时 AVD `pc_p3_api33` (2.75x, sw 393dp) | 6640 | 245 / 361 / 410 px; 竖屏视口 1698 px 需 7 个未安装行, 预加载 10, 视口就绪 8 | P3.1 |
| 列表行下载中旋转 | 临时 AVD `pc_p3_api33` | 6640 | 下载开始后 1.5 s 旋转 (整次 9.8 s); 重建页面的行接着显示进度 (45%); 1 个 GET 传完 786779 B, 自动交给安装器并装上 40 | P3.3 |
| 列表行下载中离开再返回, 已下载再装 | 临时 AVD `pc_p3_api33` | 6640 | 离开于 2.2 s, 不在前台时不弹安装器; 返回同一页面实例, 行接着显示进度; 安装器取消后行显示 "Downloaded" 徽标与 "Installation not finished: The installation was not confirmed" (AVD 为英文); 再点 0 个 GET, 命中校验 1 ms, 装上 40 | P3.3 / P3.4 |
| 同时下载两个 | 临时 AVD `pc_p3_api33` | 6640 | Java Libraries 1210067 B 与 Bundled Libraries 1125943 B 两个 GET 重叠 13.8 s, 两行同时显示进度, 依次装上 | P3.3 |
| 行上取消 / 再点续传 | 临时 AVD `pc_p3_api33` | 6640 | 取消: GET 中止, 行显示 "Paused: 213 kB / 787 kB" (27%), 保留 `.part` 221184 B, 不弹安装器; 续传: 206 `Range: bytes=221184-` 传 565595 / 565595 B, 装上 40 | P3.3 |
| 降级重装 (同签名两个版本) | 临时 AVD `pc_p3_api33` | 6640 | Pinyin4j 40 -> 26: 下载 389379 B 期间 40 仍在, 下载完 1.0 s 后请求卸载, 卸载后命中 4 ms, 卸载后 0 个 GET | P3.5 |
| 真机走查 (真实官方索引, 安装确认由维护者点) | 63751f63 OPD2413 (Android 15) | 6640 (走查后恢复 6641) | Rapid OCR 21284587 B 在离开的 3 s 内下完, 停在 "已下载" 不弹安装器; 取消安装器后行显示 "已下载" 与原因, 再点命中 25 ms, 0 次下载, 装上; Java Libraries 与 Bundled Libraries 同时下载, 依次装上 | P3.3 / P3.4 |
| 向导经批量核心安装 2 个 | 临时 AVD `pc_p5_api33` (API 33 x86_64, 3 GB) | 6640 | 第一次各 1 个 GET, 离开安装器后两个停在 "已下载"; 第二次 0 个 GET, 装到 40 / 58 | P5.1 |
| 全部更新 3 个旧版官方插件 | 临时 AVD `pc_p5_api33` (API 33 x86_64, 3 GB) | 6640 | 横幅 "3 plugins can be updated, 4.7 MB in total" 与菜单 "Update all (3)" 一致; 21 -> 58, 31 -> 32, 26 -> 40, 各 1 个 GET (1690628 / 2247364 / 786779 B); 关闭的 File Inspector 仍关闭; 之后无横幅, "Update all (0)" 不可用 | P5.4 |
| 全部更新中途停止 | 临时 AVD `pc_p5_api33` (API 33 x86_64, 3 GB) | 6640 | 安装器出现 11.4 s 后停止: 汇总 "Updated: 0, Cancelled: 3"; 两个 "Downloaded" (包完整保留), Pinyin4j "Paused: 303 kB / 787 kB" (服务端发出 360448 / 786779 B 后中止); 都未安装, 横幅仍为 3 | P5.4 |
| 全部更新真机走查 (真实官方索引, 点按由维护者完成) | 63751f63 OPD2413 (Android 15) | 6640 (走查后恢复 6641) | 横幅与菜单 21 / 21 (323 MB); 清单 21 行默认全勾, 8 个 "Off"; 留 2 个时 "Selected: 2, 3.9 MB in total"; 21 -> 58, 31 -> 32, 关闭的仍关闭; 之后 19 / 19 (319 MB) | P5.4 |
| 下载中滚动列表 | 临时 AVD `pc_p7_api33` (API 33 x86_64, 3 GB) | 6640 | 列表 63 行, 32.9 s 内滚动 28 次, 进度环 29 个不同值; 适配器整表刷新 0 次, 行变更 / 增 / 删 / 移 0 次; 行附着 317 / 回收 263; 1 个 GET 786779 B | P7.4 |
| 预下载的更新经 "全部更新" | 临时 AVD `pc_p7_api33` (API 33 x86_64, 3 GB) | 6640 | 横幅与菜单 1 (787 kB), 清单 "Pinyin4j 1.3.2 -> 1.4.0 Downloaded" 已勾; 命中 3 ms, 26 -> 40, "全部更新" 期间 0 个 GET | P6.3 / P7.3 |
| API 24 从 GitHub 下载 | 临时 AVD `pc_p7_api24` (API 24 x86, 3 GB) | 6640 | Pinyin4j 786779 B 下载并校验; 取消安装器后再点命中 9 ms, 0 次下载, 装上 40 | P7.3 |
| 真机全链路 (真实官方索引, 点按由维护者完成) | bek749scrwv4wo8h Redmi 22120RN86C (Android 13, MIUI 14) | 6640 (走查后恢复 6641) | 分类 "图像 14" -> 14 行, "全部 76" -> 76 行; Pytorch-AjPlugin 73049812 B: 飞行模式时停在 15998784 B, 自动重试 2 次后停下, 点重试续传 57051028 B; 取消安装器后再装命中 216 ms, 0 次下载; 全部更新 40 项留 2 项 (4.3 MB), 经 3-Setup Installer 静默安装, 21 -> 58, 76 -> 162 (仍关), 之后 38 | P7.3 |
| 真机全链路 (真实官方索引, 点按由维护者完成) | 63751f63 OPD2413 (Android 15, ColorOS 15) | 6640 (走查后恢复 6641) | 分类 "Images 14" -> 14 行, "All 70" -> 70 行; Pytorch-AjPlugin: 飞行模式时停在 23661696 B, 续传完成后包检查 AbiMismatch 拒绝 (本机只有 arm64-v8a, Q40); Paddle OCR (PP-OCRv6 Small) 41800144 B 取消安装器后再装命中 37 ms, 0 次下载; 全部更新 21 项留 2 项 (4.3 MB), 系统安装器两次, 21 -> 58, 76 -> 162 (仍关), 之后 19 | P7.3 |
| 行高 (未安装 / 已安装 / 可更新有设置) 与预加载 (P8 新行) | 临时 AVD `pc2_p8_api33` (2.75x, sw 393dp) | 6640 | 246 / 246 / 295 px (89.45 / 89.45 / 107.27dp; 已安装行与可更新行都比 P3.1 少 115 px); 竖屏视口 1774 px 需 8 个最矮行, 预加载 10, 视口就绪 8; 360dp 宽度下可更新行 390 px ("更新" 换到新版本号下一行), 字体 1.3 时 484 px | P8.1 |
| 两格位置 ("更多" 左 / 右, 主操作中心 x) | 临时 AVD `pc2_p8_api33`; 63751f63 OPD2413 (2400 x 3392) | 6640 | AVD: 三种行, 下载各状态, 字体 0.85 / 1.0 / 1.3, 真实列表 (含可更新行): 全部 (959, 1058, 895) px; 以 720 x 1650 / 320dpi 模拟 Redmi: (632, 704, 585) px; OPD2413 真实官方索引 11 行: (2284, 2379, 2223) px | P8.1 / P8.2 |
| 顶部区域 (横幅 + 分类标签栏, 393dp, 中文) | 临时 AVD `pc2_p8_api33` (离屏渲染) | 6640 | 横幅 132 -> 88 px (Q57), 标签栏 122 -> 110 px (Q56), 连同边距 282 -> 232 px | P8.1 |
| FAB 菜单 5 个图标的字形高度 | 临时 AVD `pc2_p8_api33` | 6640 | 浅色与深色相同: 更多 16.00, 插件中心 17.45, 官方库 17.09, 第三方库 17.09, 向导 16.36 dp; 差 1.45dp | P8.6 |
| 下载中滚动列表 (P8 新行) | 临时 AVD `pc2_p8_api33` (API 33 x86_64, 3 GB) | 6640 | 列表 63 行, 目标在第 47 行; 12.7 s 内滚动 10 次, 进度环 13 个不同值; 适配器整表刷新 0 次, 行变更 / 增 / 删 / 移 0 次; 行附着 119 / 回收 101; 1 个 GET 786779 B | P8.5 |
| `PluginCenterUpdateAllDeviceTest` 重跑失败 (测试自身遗留的状态) | 临时 AVD `pc2_p8_api33` | 6640 | `aSearchDoesNotChangeTheCountButASwitchedOffUpdateCheckDoes` 在 finally 里经异步 apply 把 alpha 的 "检查更新" 改回开, 进程随测试结束时这次写入会丢, 同一设备上再跑整个类 4 例都报 "Expected 3: fragment 2"; 删掉该键后 4 / 4 通过 (未改测试, 见看板后续事项) | P8.5 |
| 共用库 AAR 与单测 | 电脑 (JVM 单测) | 6640 | `download-kit-release.aar` 172058 B (classes.jar 94 项, 不引用 `org/autojs/autojs` 与 `android/`); 共用库单测 46 例 0 失败; 插件中心单测 + `StaticReferenceGuardTest` 74 类 407 例 0 失败 | P10.1 |
| 插件中心经共用库的设备回归 | 临时 AVD `pc2_p10_api33` (API 33 x86_64) | 6640 | 场景 a 再装 0 个 GET, 命中 2 ms; b 续传 472068 B = 剩余; c 改 1 字节检出; p3 leave 命中 3 ms, cancel, resume 续传 549211 B = 剩余 | P10.4 |
| AutoJs6 发布资产的 digest (2026-11-16 实测) | GitHub API `releases/latest` 与历史发布 | - | v6.8.0 (2026-11-03) 5 / 5 个资产有 `digest: sha256:...`, v6.7.0 6 / 6 有, v6.6.4 (2025-05-30) 及更早全部为 null; `autojs6-v6.8.0-x86_64-b9726f1e.apk` 36510786 B, 下载后的 SHA-256 `9dd3b0c3...` 与 digest 一致; 资产重定向到 `release-assets.githubusercontent.com`, 强 ETag `"0x8DF3985029F9511"`, `Accept-Ranges: bytes`; v6.8.0 各 ABI 包 36.4 - 37.7 MB (v6.6.4 为 93 - 203 MB) | P11.1 |
| 应用更新续传 | 临时 AVD `pc2_p11_api33` (API 33 x86_64, 3 GB) | 6640, 更新包 6641 (51963560 B) | 首个请求在 20785424 B 处切断, 自动重试 206 `Range: bytes=20785424-` 传 31178136 / 31178136 B, 校验后在前台进入安装器 | P11.6 |
| 应用更新后台下载与离开 | 临时 AVD `pc2_p11_api33` | 6640, 更新包 6641 | 后台: 18 % 时关闭进度框, 关于页按钮 "Download 26%", 1 个 GET 传完 51963560 B, 关框后 20.5 s 在前台进入安装器; 离开: 下载 3.9 s 时按 Home, 离开后 21.5 s 传完, 停在已下载不弹安装器, 关于页 "Install update", 再点 0 个请求, 命中 54 ms (其他几轮 54 / 69 / 136 ms) | P11.3 / P11.6 |
| 应用更新的包损坏与证书不同 | 临时 AVD `pc2_p11_api33` | 6640, 更新包 6641 | 改 1 字节 (SHA-256 变为 `50089f1a1dca...`) 在安装前被检出, 删除后整包重下 1 个 GET 不带 Range; 证书不同的伪造包 (versionCode 999999, 3154327 B) 以 `SignerMismatch` 拒绝并删除, 显示失败详情, 不弹安装器 | P11.6 |
| 应用更新下载中旋转, 保存到 Download | 临时 AVD `pc2_p11_api33` | 6640, 更新包 6641 | 旋转前 17 %, 旋转后进度框重新挂上, 3 s 内 37 % -> 52 %; 取消后 GET 中止于 29491200 B, `.part` 保留; 保存两次 (MediaStore), 第二份 `... (1).apk`, 两份 SHA-256 都与仓库相同 | P11.3 / P11.4 |
| 应用更新 (Android 9) | 临时 AVD `pc2_p11_api28` (API 28 x86_64, 3 GB) | 6640, 更新包 6641 | `GET_SIGNING_CERTIFICATES` 不给安装包的 signingInfo, 回退 `GET_SIGNATURES` 读出 1 个证书; 离开 4.0 s, 离开后 22.3 s 传完, 再点 0 个请求, 命中 394 ms; 保存两次 (直接写文件), 第二份 `... (1).apk`, SHA-256 相同; 伪造包以 `SignerMismatch` 拒绝 | P11.4 / P11.6 |
| 应用更新真机走查 (本机更新源, 更新包为设备上原有的 6641, 点按由维护者完成) | 63751f63 OPD2413 (Android 15); bek749scrwv4wo8h Redmi 22120RN86C (Android 13) | 6640 (走查后恢复原 6641, md5 `91844af8` / `85e234f4` 与备份一致) | OPD2413: 1 个 GET 传完 50445418 B (52.2 s), 关闭进度框后在前台下完即进入安装器, 取消后再装 0 个请求, 命中 53 ms; Redmi: 1 个 GET 传完 51651064 B (49.8 s), 离开期间下完停在已下载, 不弹安装器, 经 3-Setup Installer 安装时补授权限, 共点 4 次, 每次 0 个请求, 命中 94 - 170 ms | P11.3 / P11.6 |
| 网格行高与两格位置 (多列) | 临时 AVD `pc2_p9_api33` (API 33 x86_64, 4 GB; 手机 1080 x 2280 与 `wm size` 模拟的平板) | 6640 | 平板 2.0x 时网格行高 208 px (104dp, 2 列与 4 列相同); 两格 ("更多" 左 / 右, 主操作中心 x) 相对单元格: 手机 1 列 (959, 1058, 895) px (同 P8), 2 列 (712, 784, 665), 4 列 (552, 624, 505), 同一列的单元格一致 | P9.3 |
| 预加载数量 (多列) | 临时 AVD `pc2_p9_api33` (API 33 x86_64, 4 GB; 手机 1080 x 2280 与 `wm size` 模拟的平板) | 6640 | 1 列 10 / 8 (与分列前相同); 横屏 1280 x 672dp 4 列 36 / 32; 竖屏 800 x 1152dp 2 列 20 / 16 | P9.3 |
| 下载中滚动列表 (4 列) | 临时 AVD `pc2_p9_api33` (API 33 x86_64, 4 GB; 手机 1080 x 2280 与 `wm size` 模拟的平板), 平板横屏 1280dp | 6640 | 列表 63 行; 7 次滚动, 进度环 9 个不同值; 适配器整表刷新 0 次, 单项变化 0 次; 行附着 260 / 回收 231; 1 个 GET 385127 B | P9.3 |
| 窄单元格 (中文与英文长标题) | 临时 AVD `pc2_p9_api33` (API 33 x86_64, 4 GB; 手机 1080 x 2280 与 `wm size` 模拟的平板) (离屏渲染) | 6640 | 300dp 版本日期被截, 320dp 只截可更新行新版本的日期, 360dp 完整; 行高 285 - 393 px (2.75x) | P9.4 |
| 安装向导宽度 (Q59 A) | 临时 AVD `pc2_p9_api33` (API 33 x86_64, 4 GB; 手机 1080 x 2280 与 `wm size` 模拟的平板) | 6640 | 横屏 1280dp: 窗口 2304 px (1152dp), 3 列; 转到竖屏 800dp: 992 px (496dp, MaterialDialog 原宽度), 1 列; 转回横屏又是 2304 px | P9.5 |
| 多列真机走查 (点按由维护者完成) | 63751f63 OPD2413 (Android 15); bek749scrwv4wo8h Redmi 22120RN86C (Android 13) | 6640 (走查后恢复原 6641) | OPD2413: 竖屏 914dp 2 列, 横屏 1292dp 4 列, 向导 1162dp 3 列; Redmi: 竖屏 360dp 1 列, 横屏 800dp 2 列 (列表 1601 px, 两格 800 / 801 px), 向导 356dp 不加宽 | P9.3 / P9.5 |
| 模型 / 字体下载中断后续传 (同一镜像) | 临时 AVD `pc2_p12_api33` (API 33 x86_64, 3 GB) | 6640 | 模型 23633 B 在 9453 B 处中断, 2.9 s 后 206 `Range: bytes=9453-` 带 `If-Range` 传 14180 / 14180 B (3436 ms); 字体 614400 B 在 245760 B 处中断, 2.3 s 后续传 368640 / 368640 B (2798 ms) | P12.3 |
| 模型 / 字体第一个镜像失败, 第二个接手 | 临时 AVD `pc2_p12_api33` (API 33 x86_64, 3 GB) | 6640 | 第一个镜像中断后两次 503 (间隔约 2.5 s 与 5.6 s), 第二个镜像 206 `Range` 不带 `If-Range` 接着已有字节: 模型 14180 / 14180 B (9127 ms), 字体 368640 / 368640 B (8192 ms) | P12.3 |
| 共用库与宿主相关单测 (P12 后) | 电脑 (JVM 单测) | 6640 | 共用库 50 例 (+4 `DownloadSizeBoundTest`); 宿主 codegen / ace / 插件中心 / `StaticReferenceGuardTest` 145 类 918 例 0 失败 (`ModelDownloaderTest` 19, `FontDownloaderTest` 16, `FontDownloaderKitTest` 5) | P12.1 / P12.2 |
| Ace Editor 插件字体下载中断后续传与换镜像 | 临时 AVD `pc2_p13_api33` (API 33 x86_64, 3 GB) | Ace Editor debug 2.50.0 (421 工作区) x86_64 | 614400 B 在 245760 B 处中断, 2.0 s 后 206 `Range: bytes=245760-` 带 `If-Range` 传 368640 / 368640 B (2092 ms); 第一个镜像中断后两次 503 (间隔 2.0 s 与 5.1 s), 第二个镜像 206 `Range` 不带 `If-Range` 传 368640 / 368640 B (7228 ms) | P13.1 |
| Ace Editor 插件字体哈希不符被拒绝 | 临时 AVD `pc2_p13_api33` | Ace Editor debug 2.50.0 (421 工作区) x86_64 | 改了一个字节的同长度文件: 一次 200 整包 614400 B, 不重试, 结果 `FontMirrorsExhaustedException` (原因 `FontFileValidationException`, 字体对话框显示完整性失败), 未落库, 无 part, 共用库无残留 | P13.1 |
| 3-Macaw Speech 本机 HTTP 服务四项 | 临时 AVD `pc2_p13_macaw_api33` (API 33 x86_64) 与 `pc2_p13_macaw_api24` (API 24 x86_64) | 3-Macaw Speech debug 196 | 两台均 4 / 4: 1000000 B 处断开后 `Range: bytes=1000000-` 带 `If-Range` 续传; 暂停于 1114112 B 后下一个下载器续传; 内容损坏拒为 MODEL_CHECKSUM_MISMATCH (续传后整包重下一次仍拒绝, 不留文件); 1.6.0 的 `.part` 以 `bytes=1500000-` 续传, `.bin` 0 个请求复用 | P13.2 |
| 3-Macaw Speech 真实 GitHub 暂停续传 | 同上两台 | 3-Macaw Speech debug 196 | 5994496 B 归档经 `release-assets.githubusercontent.com` 206 续传, 暂停于 2074240 / 2018752 B, SHA-256 通过; API 24 `TrustAnchorDeviceTest` 通过 | P13.2 |
| 3-Macaw Speech 1.6.0 的未完成文件随升级导入续传 (Q80 A) | Sony XQ-AT72 (API 31) | 宿主 6641, 插件 191 -> 196 (release) | 导入 21037056 B, 续传只再下载 49289728 B (归档 70326784 B); 其余冒烟项通过 | P13.2 |
| 3-Stone AI 模型下载 (本机 HTTP 服务) | 临时 AVD `pc2_p13_stone_api33` (API 33 x86_64) | 3-Stone AI debug 1.7.1 (359) | `ModelDownloadDeviceTest` 6 / 6: 中断续传 cut 2097152, 2000 ms 后自动重试 `Range: bytes=2097152-` 带 `If-Range`; 失败后重试 failedAt 2097152, 请求 [无 Range, bytes=2097152- x3]; 暂停续传 paused 5636096 带 `If-Range`; 旧的未完成文件 3145728 B 导入后 `Range: bytes=3145728-` (旧文件没有 ETag, 不带 `If-Range`); 哈希不符 2097152 B -> INTEGRITY_MISMATCH, 1 次请求, 保留 0 字节; 单测 694 例 0 失败 | P13.3 |
| 插件中心设备测试类 (第二期收口) | 临时 AVD `pc2_p14_api33` (API 33 x86_64, 4 GB) | 6642 (`67f96bebd`) | 10 类 49 通过, 1 跳过 (取证截图), 0 失败; manualSelection 用例 240 s 超时 (已知卡死) | P14.3 |
| AVD 补充回归 (第二期收口) | 临时 AVD `pc2_p14_api33` | 6642 (`67f96bebd`, 工具 `bcf13edb7`) | p12 工具 4 / 4 (模型续传 14180 B, 字体 368640 B, 均等于剩余字节); `pc_device_check` a 再装 0 个 GET, 命中 1 ms (443243 B), b 200 发 177297 B 后 `Range: bytes=177297-` 补 265946 B, c 改 1 字节检出后整包 1 个 GET; `ui_leak_walk` 插件标签 30 个对象, 插件中心 36 个, 保留 0 | P14.3 |
| 第二期真机走查 (点按由维护者完成) | bek749scrwv4wo8h Redmi 22120RN86C (Android 13, 中文); 63751f63 OPD2413 (Android 15, 英文) | 6641 (`bcf13edb7` 临时改号, 走查后恢复原 6642) | 网格: Redmi 固定 2 列每列 180dp (Q92), 平板自动竖屏 2 列 (914dp) / 横屏 4 列 (1292dp); 取消后再装: 平板 0 个下载, 命中 2 ms (1210067 B); 应用更新 0.5 MiB/s: Redmi 1 个 GET 52001530 B 99.8 s, 平板 57402082 B 110.1 s, 装回后 md5 与备份一致 | P14.3 |
| 窄单元格与更新入口 (Q92 / T49) | 临时 AVD `pc2_q92_api33` (API 33 x86_64, 4 GB, 1080 x 2400 / 480dpi = 360dp) | 6642 (隔离克隆构建) | 固定 2 列的 180dp 单元格: 中间区由约 5dp 增至约 125dp (只隐藏图标时约 69dp); p9 grid 2 列: 12 个单元格全为窄, 图标与主操作格隐藏 12 / 12, 提示 0, 版本行截断 12, 作者截断 0, 有更新的 4 个都以版本两行为入口, 按钮 0, 未安装标记 4 / 4, 行高 325 / 376 px (插件描述为中文时; 定稿版那次描述为英文, 312 / 363 px; 都与只隐藏图标时相同, 下载标记不改变行高); 标题色 (默认主题, 浅色) 新安装 ffa36100, 启用失败 ffd63300, 停用 9a212121; 360dp 单列中间区 181dp, "1.6.0 (191) | 2026-11-07" 139dp + 4 + 按钮 48dp = 191dp 放不下, 393dp 起显示 (Q94); 警示色避让 (浅 #FAFAFA / 深 #212121): 默认 #FFDEAD 保留 (色差 40.5 / 49.3), 红 / 深橙 / 珊瑚改紫红, crimson 改蓝紫; 单测 86 类 474 例 0 失败; 设备测试 13 个类 61 通过, 3 跳过 (取证用例, 按设计), 0 失败; p8 rows PASS | Q92 |

## 附录 C changelog 草稿 (v6.8.1, 简体中文; 各阶段写入时按 `AGENTS.md` 更新日志规范定稿并同时写全 10 种语言)

- improvement: 插件中心下载的安装包经校验后保留, 未安装或安装失败后再次安装无需重新下载 (P1, 已写入)
- improvement: 插件中心下载支持断点续传 (P1, 已并入下载重试一条)
- improvement: 插件中心安装官方插件库中的插件时省去 "APK 信息" 确认步骤 (P2, 已写入: 插件中心安装 "官方插件库" 中的插件时省去安装包信息对话框的确认步骤, 下载并校验后直接交给 3-Setup Installer 或系统安装器 ("第三方插件库" 中的插件仍先显示该对话框); 旋转屏幕或离开插件中心不再中断下载, 下载完成时插件中心正在显示则随即安装, 否则保留安装包, 再次安装时无需重新下载. P3.6 的后台下载一条写入时与它合并)
- improvement: 插件中心的下载在后台进行并在列表中显示进度, 支持同时下载多个插件 (P3, 已写入: 与 P2 一条合并为一条)
- improvement: 插件中心列表仅显示当前状态下可用的操作按钮 (P3, 已写入)
- feature: 插件中心列表支持按分类筛选 (P4, 已写入)
- feature: 插件中心支持一次更新全部可更新的插件 (P5, 已写入: 列表上方横幅与插件中心菜单 "全部更新 (N)" 打开清单, 列出版本变化与大小; 可能不适用本机的单列且不勾选, 已关闭的勾选并标出, 更新后仍关闭; 中途可停止, 已下载的保留; 关闭了自动检查更新的与需要卸载后改装的不列入)
- feature: 插件中心全局设置增加 "预下载更新包" 选项 (P6, 已写入)
- feature: 插件中心全局设置显示安装包缓存占用并支持清理 (P6, 已写入)
- (P7.1 合并校对, `0635d217e`: 以上各条写入时已按最终行为合并; 安装包保留上限写为 2 GiB, 预下载一条补 "需要开启 "自动检查插件更新"", 10 种语言一致.)
- (以下为第二期的草稿, 写入时与上面的条目按最终行为合并.)
- improvement: 插件中心列表每行右侧固定为主操作 (未安装时为下载, 已安装时为启用开关) 与 "更多" 菜单 (设置 / 详情 / 卸载), 可更新时在新版本号旁显示 "更新" (P8, 已写入: 改写了上面 "仅显示当前状态下可用的操作按钮" 一条, 不另加: 插件中心列表项不再另占一行显示 "卸载", "更新", "设置" 与 "详情" 操作按钮, 改为在右侧固定显示主操作与 "更多" 两个按钮, 列表项更紧凑, 一屏能显示更多插件: 主操作在未安装时为安装按钮, 已安装时为启用开关; "更多" 菜单包含 "设置" (插件有设置页时), "详情" 与 "卸载", 未安装的插件只有 "详情"; 可更新的插件在新版本号后显示 "更新" 按钮; 点按插件名称或描述仍可查看详情. 进度环被裁切只出现在未发布的 6.8.1 开发版本中 (P3, 2026-11-15), 不写 fix)
- fix: 主页 "插件" 标签页浮动按钮菜单中 "插件中心" 的图标过小的问题 (P8.6, 已写入: 该问题存在于已发布的 6.8.0 (`v6.8.0` 标签 2026-11-03 的 `PluginFloatingActionMenu.ICONS` 已用 `ic_plugin_center_default`, 自 `560a3567f` 起): 主页插件标签页浮动按钮菜单中 "插件中心" 的图标明显小于其他选项图标的问题)
- feature: 插件中心与插件安装向导的列表支持多列显示, 竖屏与横屏可分别设置为自动或 1 - 4 列 (P9, 已写入 `643daf6ec`, 放在分类筛选一条之后: 插件中心, 主页插件标签页与插件安装向导的插件列表支持多列显示: 列表宽度达到 600dp 时每 320dp 一列, 最多 4 列, 也可分别为竖屏与横屏设置为 1 到 4 列 (默认自动; 列表宽大于高时按横屏处理, 旋转屏幕或分屏后自动调整列数; 安装向导在宽屏上加宽并按其中列表的宽度计算, 分类标题仍占整行) (入口: 插件中心菜单 > 列数, 插件中心菜单 > 全局设置 > 列数))
- improvement: 应用更新的下载支持断点续传与校验, 下载时可关闭进度框在后台继续, 已下载的安装包再次安装时无需重新下载并可保存到 Download 目录 (P11, 已写入 `75dae176b`, 放在 "从 6.7 升级至 6.8" 一条之后: 检查更新下载 AutoJs6 安装包时中断会自动重试, 重试及之后再次下载都从中断处继续 (断点续传), 下载后核对安装包的完整性, 包名, 签名证书与版本号, 不相符时删除安装包并说明原因; 下载进度对话框增加 "后台下载" 按钮, 关闭对话框后下载继续, 完成时 AutoJs6 在前台则随即安装, 否则保留安装包, 关于页面的 "检查更新" 按钮随之显示下载进度或 "安装更新"; 已下载的安装包再次安装时无需重新下载 (安装成功, 出现更新的版本或 7 天未使用时删除, 未下完的部分保留 3 天), 也可通过更新对话框的菜单保存到 Download 目录; 下载失败时显示 HTTP 状态码等失败详情, 并提供 "重试" (从中断处继续) 与 "用浏览器下载". es / ja 的按钮名与关于页一致)
- improvement: 代码生成模型与 Ace 编辑器字体的下载支持断点续传与自动重试 (P12, 已写入 `93743b0df`: 代码生成模型与编辑器字体下载中断时自动重试, 重试及取消后再次下载都从中断处继续 (断点续传); 一个下载地址失败时改用下一个地址, 已下载的部分无需重新下载. 写入时在 "安装包经校验后保留" 一条之后, P14.1 移到应用更新一条之后)
- (三个插件的 changelog 写在各自仓库, P13: Ace Editor v2.50.0 improvement 末条 "编辑器字体下载中断时自动重试, 重试及取消后再次下载都从中断处继续 (断点续传); 一个下载地址失败时改用下一个地址, 已下载的部分无需重新下载"; 3-Macaw Speech 1.6.1 两条 improvement (模型下载改用与插件中心相同的下载组件: 续传核对服务器文件是否更换, 校验不符整个重下一次, 边下边算 SHA-256, HTTP 408 / 429 也自动重试; 从 1.6.0 或更早版本升级后未下完的模型接着下载, 已下完未安装的直接使用), 另有本卡之前的一条前台服务 fix; 3-Stone AI 1.7.1 improvement 一条 (推荐的本地模型下载中断时自动重试两次, 约 2 秒与 5 秒后, 每次从中断处继续; 从 1.7.0 升级后未下完的模型接着下载); 各 10 种语言. 宿主 changelog 不为它们加条目.)
- (P14.1 合并校对, `67f96bebd`: 第二期写入的条目都已是最终行为, 10 种语言的数字一致; 把 "代码生成模型与编辑器字体下载" 一条从插件中心两条之间移到应用更新一条之后, 让插件中心的各条相邻 (`AGENTS.md` 更新日志规范第 5 条); 日文的 "两格" 一条改了一处措辞; 第三期的条目未动. 未写的: 进度环被裁切 (只在未发布的开发版本中), Q54 - Q57 的边距与胶囊, Q65 (相关代码都是 6.8.1 开发中加入的), 共用库本身 (内部模块).)
- (pc2-q92-narrow-cells, Q92 / T49 / Q95, `6f61c5105`: 改写第二期 "多列" 一条 (列宽不足 260dp 时不显示插件图标与 "可更新", "新安装" 等提示, 安装按钮与启用开关移到 "更多" 菜单中, 未安装的插件在版本号前显示下载标记, 版本与作者显示不下时截断) 与 "两格" 一条 ("更多" 菜单加 "更新"; "更新" 按钮同一行放不下时不显示, 点按新旧版本号或 "可更新" 提示同样可以更新; 插件标题以颜色表示状态), 10 种语言, 不另起新条目.)

## 附录 D 文件地图 (计划, 阶段完成后回填实际路径)

- 安装包仓库, 下载引擎, 下载管理器, 安装协调器: `C/download/`
- 批量核心: `C/batch/`; 可更新集合与预下载任务: `C/update/`; 分类: `C/category/`
- 设备工具: `tools/plugin-center/`; 证据: `docs/plugin-center/evidence/`
- P1 实际 (7027b7280): `C/download/` 下 `PluginPackageKey.kt`, `PluginPackageMeta.kt`, `PluginPackageStore.kt`, `PluginPackageFetcher.kt`, `PluginPackageRetention.kt`, `PluginPackageStores.kt` (Android 侧入口: 目录, 单例, 清理节流); 改动 `C/PluginInstaller.kt`, `C/wizard/PluginInstallWizardInstaller.kt`, `C/PluginPackageVerifier.kt`, `C/PluginIndexRelease.kt`, `C/PluginIndexRepository.kt`, `C/PluginCenterCache.kt`, 以及 `C/PluginCenterViewModel.kt` 与 `C/PluginIndexSyncWorker.kt` 的清理调用各一行; 单测 `app/src/test/.../center/download/` (`PluginPackageStoreTest`, `PluginPackageFetcherTest`, `PluginPackageRetentionTest`, 测试用 `TinyHttpServer`); 工具 `tools/plugin-center/pc_device_check.py`, `github_range_probe.py`
- P4 实际 (1692296f7f, Q31 `a43c8a2dc`, Q32 `287be689c`): `C/category/` (Resolver / Policy / Selection / Bar / Controller), 改动 `C/PluginCenterFragment.kt`, `C/PluginCenterActivity.kt` (Q32), `res/layout/fragment_plugin_center.xml`, `C/wizard/PluginInstallWizardCatalog.kt` 与 `PluginInstallWizardCategory.kt` (Q31); 单测 `app/src/test/.../center/category/`; 设备测试 `PluginCenterCategoryDeviceTest`; 工具 `tools/plugin-center/p4_category_check.py`
- P2 实际 (7e64f86fe): `C/download/` 下 `PluginDownloadState.kt`, `PluginDownloadManager.kt`, `PluginInstallCoordinator.kt`, `PluginDirectInstallPolicy.kt`, `PluginDownloads.kt` (单例入口, `PluginInstallHosts`, `AndroidInstallRoute`); 改动 `C/PluginInstaller.kt` (`installThroughManager`, `awaitWithProgressDialog`), `C/PluginCenterFragment.kt` (安装宿主登记), `C/download/PluginPackageStore.kt`, `C/download/PluginPackageStores.kt`; 单测 `app/src/test/.../center/download/` (`ManualDispatcher`, `PluginDownloadManagerTest`, `PluginInstallCoordinatorTest`, `PluginDirectInstallPolicyTest`); 工具 `pc_device_check.py` 场景 g / h 与 `/slow/` 路由, `point --route`; 标点检查 `tools/plugin-center/ascii_punctuation_check.py`
- P3 实际 (`46e78d9a6`): 新增 `C/PluginCenterRowDownloadPolicy.kt`, `C/PluginCenterRowDownloads.kt`, `C/download/PluginReinstallPlans.kt`, `res/layout/plugin_center_item_download_ring.xml`, `res/layout/plugin_center_item_download_status.xml`; 改动 `res/layout/plugin_center_recycler_view_item.xml`, `res/values/dimens.xml`, `C/PluginCenterItemViewHolder.kt`, `C/PluginCenterItemAdapter.kt`, `C/PluginCenterItemViewPreloader.kt`, `C/PluginCenterFragment.kt`, `C/PluginInfoDialogManager.kt`, `C/PluginInstallCompatibilityPrompt.kt`, `C/PluginInstaller.kt`, `C/download/PluginDownloadManager.kt`, `C/download/PluginDownloads.kt`, `C/download/PluginInstallCoordinator.kt` (注释), 11 个 values 目录的 strings.xml; 单测 `PluginCenterRowDownloadPolicyTest`, `PluginReinstallPlansTest`, `PluginDownloadManagerTest` (+2); 设备测试 `PluginCenterRowStateDeviceTest`, `PluginCenterPresentationDeviceTest#rowsShowOnlyTheActionsThatApply`; 工具 `tools/plugin-center/p3_rows_check.py`
- P5 实际 (`ce173d636`, `114a55ed9`, `e2a4c19a4`, `e68ff7042`, `e0dcdd36f`): `C/update/` 下 `PluginUpdatableSet.kt`, `PluginUpdateAll.kt`, `PluginUpdateAllDialog.kt`, `PluginUpdateAllBanner.kt`, `PluginUpdateAllSelection.kt`; `C/batch/` 下 `PluginBatchInstaller.kt`, `PluginBatchMode.kt`, `PluginBatchProgress.kt`, `PluginBatchDownloads.kt`; 改动 `C/wizard/PluginInstallWizardInstaller.kt` (门面), `C/PluginCenterFragment.kt`, `C/PluginCenterActivity.kt`, `res/layout/fragment_plugin_center.xml`, `res/menu/menu_plugin_center.xml`, 新布局 `dialog_plugin_update_all.xml`, `plugin_update_all_item.xml`, `plugin_update_all_group.xml`, `plugin_center_update_all_banner.xml`, 11 个 values 目录的 strings.xml 与 plurals.xml; 单测 `PluginUpdatableSetTest`, `PluginUpdateAllSelectionTest`, `PluginBatchDownloadsTest`; 设备测试 `PluginCenterUpdateAllDeviceTest`; 工具 `tools/plugin-center/p5_update_all_check.py`
- P6 实际 (`6e6f43cff`, 证据 `0ac3150f3`; 由 P7 回填): 新增 `C/update/PluginUpdatePrefetchWorker.kt` (含 `PluginUpdatePrefetchPlan`); 改动 `C/download/PluginPackageMeta.kt` (新增 `reinstall`), `C/download/PluginPackageStore.kt` (`setReinstallPlan`, `reinstallPlans`, `claimForUser`, 计划算使用中), `C/download/PluginPackageFetcher.kt`, `C/download/PluginDownloadManager.kt` (`enqueuePrefetch`, `cancelPrefetch`, `userJoined`), `C/download/PluginReinstallPlans.kt` (含 `AndroidReinstallUninstaller`), `C/download/PluginDownloads.kt`, `C/PluginIndexSyncWorker.kt`, `C/PluginCenterSettingsFragment.kt`, `C/PluginCenterViewModel.kt` (`snapshotItems`, 文件边界外), `J/core/pref/keys/PluginCenterKeys.kt`, `res/xml/fragment_plugin_center_preferences.xml`, 11 个 values 目录的 strings.xml, `res/values/bools.xml`, `res/values/strings_donottranslate.xml`, `tools/settings/classification.json`, `docs/settings/inventory.md` / `defaults.md`; 单测 `PluginUpdatePrefetchPlanTest`, `PluginPackageStoreTest`, `PluginPackageFetcherTest`, `PluginDownloadManagerTest`, `PluginReinstallPlansTest`, `SettingsDomainsTest`, `MiscStateKeysTest`; 工具 `tools/plugin-center/p6_prefetch_check.py`, `p3_rows_check.py` (downgrade-restart / downgrade-cancel)
- P7 实际 (`2fd26ace0` 回填 P6, `0635d217e` changelog, `59bef1757` 工具与证据, 本文件的勾选另一提交; 文档站 `6e91db2` / `c9b4e78` / `bd0c9c8`, 离线文档 `50894fa`): `.changelog/lang_*.json` 10 种语言与生成的 README / CHANGELOG; 文档站 `api/upgradeTo68.md`, `api/changelog.md`, `api/progress.md`, `.changelog/lang_*.json`; 工具 `tools/plugin-center/p7_closing_check.py` (scroll / github, 真机只读的 store / watch / chips / rows), `p6_prefetch_check.py` (prefetch-all); 证据 `docs/plugin-center/evidence/P7-pc_p7_api33-6640-20261116.md`, `P7.3-pc_p7_api24-6640-20261116.md`, `P7.3-bek749scrwv4wo8h-6640-20261116.md`, `P7.3-63751f63-6640-20261116.md` 与截图
- P8 实际 (pc2-p8-rows): 新增 `C/PluginCenterRowMoreMenu.kt`, `res/menu/menu_plugin_center_item.xml`, `res/drawable/plugin_center_update_button_background.xml`, `res/drawable/ic_floating_action_menu_plugin_center.xml`, `ic_floating_action_menu_plugin_download.xml`, `ic_floating_action_menu_plugin_install_wizard.xml`; 改动 `res/layout/plugin_center_recycler_view_item.xml` (重写: 去掉操作行与分隔线, 两格 `primary_action` / `more`, 文字列 `text_area`, 新版本行 `update_line`, 角标与描述距边 16dp), `res/values/dimens.xml` (按钮 36dp, 图标内边距 6dp, "更新" 胶囊上下 1dp 与可点高 32dp, 角标与描述的右侧内缩, 去掉 `plugin_center_action_icon_size`), 维护者审阅时追加 (Q56 / Q57, P8 文件边界之外): `C/category/PluginCenterCategoryBar.kt` (24dp 胶囊), `res/layout/fragment_plugin_center.xml` (横幅上边距, 标签栏上下内边距), `res/layout/plugin_center_update_all_banner.xml` (横幅 32dp), `C/PluginCenterItemViewHolder.kt` (含 "更新" 的触摸代理), `C/PluginCenterItemViewPreloader.kt` (注释), `J/ui/main/plugin/PluginFloatingActionMenu.java`, 11 个 values 目录的 strings.xml (`text_plugin_more_cd`); `plugin_center_item_download_ring.xml` 与 `C/PluginCenterFragment.kt` 未改 (环沿用尺寸 dimen, "更多" 直接调用已有回调); 单测 `PluginCenterRowMoreMenuTest`; 设备测试 `PluginCenterRowSheets.kt` (共用), `PluginCenterRowStateDeviceTest`, `PluginCenterPresentationDeviceTest` (`rowsHaveTheSameTwoCellsAndOnlyTheActionsThatApply`), `PluginCenterActionPositionDeviceTest` (`everyKindOfRowKeepsTheTwoCellsInPlaceAndMoreShowsWhatApplies`), `ui/main/plugin/PluginFloatingActionMenuIconDeviceTest`; 工具 `tools/plugin-center/p8_rows_check.py`, `p3_rows_check.py` (探针加 more / cells / ringWhole), `tools/memory/ui_leak_walk.py` (改点文字列与 "更多" 菜单); `.changelog/lang_*.json` 10 种语言与生成的 README / CHANGELOG; 证据 `docs/plugin-center/evidence/P8-*`
- P10 实际 (`4ef5a2aa5` 共用库, `a41537b34` 设备回归, `f5b75dfc4` 说明; 由 P11 回填): 新模块 `plugin-api/download-kit/` (`build.gradle.kts`; 包 `org.autojs.plugin.downloadkit`: `DownloadKey.kt`, `DownloadMeta.kt` (含 `DownloadJson`), `DownloadRequest.kt`, `DownloadResults.kt`, `DownloadListener.kt`, `DownloadStore.kt`, `DownloadRetention.kt`, `DownloadFetcher.kt`; 单测 `DownloadFetcherTest`, `DownloadMirrorsTest`, `DownloadRetentionTest`, `DownloadStoreDomainsTest`, `DownloadStoreTest`, 测试用 `TinyHttpServer`), `settings.gradle.kts` 与 `app/build.gradle.kts` 接入; 宿主 `C/download/PluginPackage{Key,Meta,Store,Fetcher,Retention}.kt` 改为薄封装, 新单测 `PluginPackageStoreKitTest`; 说明 `docs/plugin-center/download-kit.md`; 工具 `tools/plugin-center/pc_device_check.py` (场景 a 多等 5 s); 证据 `docs/plugin-center/evidence/P10.4-pc2_p10_api33-6640-20261116.md` 与截图
- P11 实际 (`4150456da` 代码, `ed2ba5be1` 工具与证据, `75dae176b` changelog, 本文件与 `download-kit.md` 另一提交): 新包 `J/network/update/` (`AppUpdateTarget.kt`, `AppUpdateState.kt`, `AppUpdatePackageCheck.kt`, `AppUpdateDownloader.kt`, `AppUpdates.kt`, `AppUpdateSaver.kt`, `AppUpdateUi.kt`, `AppUpdateSource.kt`), `app/src/debug/.../network/update/AppUpdateSourceOverride.kt` 与 `app/src/release/.../network/update/AppUpdateSourceOverride.kt`; 改动 `J/network/github/GitHubRelease.kt`, `GitHubReleaseClient.kt`, `J/network/UpdateChecker.java`, `J/ui/settings/AboutActivity.kt`, `res/layout/activity_about_function_buttons.xml`, `J/util/UpdateUtils.kt`, `J/ui/common/ScriptOperations.java`, 11 个 values 目录的 strings.xml, `tools/memory/q54_residue_check.py`; 删除 `J/network/download/DownloadManager.java`, `DownloadFailedException.java`, `ProgressInfo.java`, `J/network/api/DownloadApi.java`, `DownloadManagerCancelTest.kt`; 单测 `GitHubReleaseDigestTest` (资源 `app/src/test/resources/github/release-v6.8.0.json`, `release-v6.6.4.json`), `AppUpdateDownloaderTest`, `AppUpdateSourceOverrideSourceTest`, `AppUpdateSourceOverrideDebugTest` (`src/testDebug`), `AppUpdateSourceOverrideReleaseTest` (`src/testRelease`); 工具 `tools/plugin-center/p11_app_update_check.py`; 证据 `docs/plugin-center/evidence/P11-pc2_p11-6640-20261117.md` 与截图; `.changelog/lang_*.json` 10 种语言与生成的 README / CHANGELOG
- P9 实际 (`cae491bcd` 测试修复, `01a5ee7be` 代码, `643daf6ec` changelog 与 settings 清单, `2caa07cbe` 证据; 由 P14 回填): 新增 `J/ui/widget/ColumnPolicy.kt`, `ColumnsDialog.kt`, `ColumnGridLayoutManager.kt`, `ColumnGridDividers.kt`, `TopAlignedRowLayout.kt`, `C/PluginCenterColumns.kt`, `J/ui/settings/PluginCenterColumnsPreference.kt`; 改动 `J/ui/explorer/ExplorerColumnPolicy.kt`, `ExplorerColumnsDialog.kt`, `ExplorerPathMenuSections.kt` (只做提取), `C/PluginCenterFragment.kt` (布局管理器, 分隔线, 列数更新, 预加载数量, `reloadColumnSettings` / `showColumnsDialog`), `C/PluginCenterActivity.kt` (菜单项), `C/PluginCenterItemViewPreloader.kt` (`counts`), `C/wizard/PluginInstallWizardAdapter.kt` (`gridLayoutManager`, 标题占满), `C/wizard/PluginInstallWizardDialog.kt` (网格, 宽屏加宽, `PluginInstallWizardWidth`), `J/core/pref/keys/PluginCenterKeys.kt`, `J/ui/main/plugin/PluginFragment.kt` ("更多" 列表一项), `res/layout/plugin_center_recycler_view_item.xml` 与 `plugin_install_wizard_plugin_item.xml` (根换成 `TopAlignedRowLayout`), `res/menu/menu_plugin_center.xml`, `res/xml/fragment_plugin_center_preferences.xml`, `res/values/strings_donottranslate.xml` (两个键), 11 个 values 目录的 strings.xml (`description_plugin_center_columns_preference`), `tools/settings/classification.json`, `docs/settings/defaults.md`, `inventory.md`; 单测 `ColumnPolicyTest`, `PluginCenterColumnsTest`, `SettingsDomainsTest`; 设备测试 `PluginCenterColumnsDeviceTest` (新, 6 例), `PluginCenterPresentationDeviceTest` (预加载), `PluginCenterUpdateAllDeviceTest` (可重跑); 工具 `tools/plugin-center/p9_columns_check.py`; `.changelog/lang_*.json` 10 种语言与生成文件; 证据 `docs/plugin-center/evidence/P9-pc2_p9_api33-6640-20261117.md` 与 20 张截图 (AVD 14 张, 63751f63 与 Redmi 各 3 张)
- P12 实际 (`b38fb2c46` 共用库上限, `5366c5df5` 代码与单测, `93743b0df` changelog, `9f290c3c0` 设备测试, 工具与证据; 由 P14 回填): 共用库 `plugin-api/download-kit/src/main/java/org/autojs/plugin/downloadkit/DownloadFetcher.kt` (已知大小时的上限), 测试 `DownloadSizeBoundTest.kt` 与 `TinyHttpServer.kt` (`withoutLength`); 宿主 `J/core/accessibility/codegen/store/ModelDownloader.kt`, `J/ui/edit/editor/ace/font/FontDownloader.kt` (含 `FontSourceConnections` 与 `FontDownloadSource.open(url, headers)`); 单测 `ModelDownloaderTest.kt` (+5 例 `p12_*`, 改 1 例), `FontDownloaderTest.kt` (改 1 例), 新 `FontDownloaderKitTest.kt` (5 例); 设备测试 `app/src/androidTest/java/org/autojs/autojs/core/accessibility/codegen/store/ModelFontDownloadDeviceTest.kt` (4 例, 需 `-e p12Port`); 工具 `tools/plugin-center/p12_model_font_check.py`; 证据 `docs/plugin-center/evidence/P12.3-pc2_p12_api33-6640-20261116.md`; 运行时暂存目录见 T47 (正式版 `noBackupFilesDir/codegen_models/.downloads/` 与 `noBackupFilesDir/ace_fonts/.downloads/`, 模型的非正式构建根目录是 `codegen_models-debug-<profile>`)
- P13 实际 (插件仓库, 由 P14 回填; 共用库 AAR 都是宿主 `b38fb2c46` 产出的 172207 B, SHA-256 `31d4cdd169c6d05f08066716e95307576ca4976525257dbe023802cbc5e81364`): Ace Editor (`b9d833f`, `a9daece` = v2.50.0, `d032ba6`) `app/src/main/java/io/github/supermonster003/autojs6/plugin/ace/editor/core/font/FontDownloader.kt`, `libs/download-kit.aar`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, 单测 `FontDownloaderKitTest.kt` (新), `TinyHttpServer.kt` (新, 共用库测试服务器的副本), `FontDownloaderTest.kt` (改 1 例), 设备测试 `core/font/FontDownloadKitDeviceTest.kt` (3 例, 需 `-e p13Port`), debug 源集 `app/src/debug/AndroidManifest.xml` 与 `res/xml/debug_network_security_config.xml`, 工具 `tools/device/font_download_check.py`, 证据 `docs/development/font-download-kit-device-2026-11-17.md`, 发版记录 `docs/development/release-2.50.0.md`; 3-Macaw Speech (`09d5108`, `bbeda79` = v1.6.1, `59bedb3`) `core/model/Downloader.kt` (重写内部), `TransportUrlConnection.kt` (新), `HttpTransport.kt`, `ModelInstaller.kt`, `ModelManager.kt`, `service/SpeechModels.kt`, 单测 `DownloaderTest.kt` (19 例), `ModelManagerTest.kt`, `ModelTestSupport.kt`, `HostApiAarLockTest.kt`, 设备 `ModelDownloadDeviceTest.kt` 与 `.python/device_download_run.py`, 说明 `docs/development/model-downloads.md`, `libs/download-kit.aar`, `locks/host-api-aars.lock`, `libs/README.md`, `THIRD_PARTY_NOTICES.md`; 3-Stone AI (`0e6a1f5`, `d8dde3e` = v1.7.1, `6b23421`) `download/ModelDownloadStorage.kt` (新), `ModelDownloadTransport.kt` (新), `ModelDownloadCoordinator.kt`, `ModelDownloadStateMachine.kt`, 删除 `ModelDownloadHttpClient.kt`, `ModelDownloadTransfer.kt` 与 `ModelDownloadTransferTest.kt`, 单测 `ModelDownloadStorageTest.kt`, `ModelTestHttpServer.kt`, 设备 `ModelDownloadDeviceTest.kt` (重写), `ModelDownloadLoopback.kt` (新), `LiteRtRealModelInferenceInstrumentationTest.kt`, `libs/download-kit.aar`, `libs/SHA256SUMS`, `libs/README.md`, `app/build.gradle.kts`, 证据 `docs/dev/p13-download-kit-evidence-2026-11-17.md`; 官方索引 `d2731ef` / `234243f` / `117f927`
- P14 实际 (pc2-p14-closing): changelog 10 种语言与生成的 README / CHANGELOG, 翻译基线 (`67f96bebd`); 本文件第 6 节与第二期附录行 (`bcf13edb7` 与本次收尾提交); 证据 `docs/plugin-center/evidence/P14-pc2_p14-20261118.md` 与 `P14.3-*-6641-20261118-*.png` 15 张; 文档站 `api/plugins.md`, `api/ai.md`, `api/upgradeTo68.md`, `api/progress.md`, `api/changelog.md` 与 `.changelog/` 10 种语言及生成文件, 离线文档 6 个页面与 VERSION_BUILD. 没有新代码与新工具
- Q92 实际 (pc2-q92-narrow-cells, `e451ea527` 代码, `6f61c5105` changelog): 新增 `C/PluginCenterRowCompaction.kt`, `C/PluginCenterRowUpdateEntries.kt`, `C/PluginCenterUpdateLine.kt`, `C/PluginCenterTitleColors.kt`; 改动 `J/ui/widget/TopAlignedRowLayout.kt` (`beforeMeasure`), `res/layout/plugin_center_recycler_view_item.xml` (`version_lines`, `update_line`), `res/menu/menu_plugin_center_item.xml` (已启用 / 安装 / 更新), `C/PluginCenterItemViewHolder.kt` (窄单元格, 更新入口, 标题颜色, 未安装标记, AppCompat `PopupMenu` 与勾选着色, 锁定行的 "安装" 项), `C/PluginCenterRowMoreMenu.kt`, 11 个 values 目录的 strings.xml (`text_cancel_download`, `text_plugin_download_failed_show_reason`); 单测 `PluginCenterRowCompactionTest`, `PluginCenterTitleColorsTest` (新), `PluginCenterRowMoreMenuTest`; 设备测试 `PluginCenterUpdateEntriesDeviceTest` (新), `PluginCenterColumnsDeviceTest`, `PluginCenterRowStateDeviceTest`, `PluginCenterActionPositionDeviceTest`; 工具 `tools/plugin-center/p9_columns_check.py`, `p3_rows_check.py`; `.changelog/lang_*.json` 10 种语言与生成的 README / CHANGELOG; 证据 `docs/plugin-center/evidence/Q92-pc2_q92_api33-6642-20261118.md` 与 6 张截图
- 第二期计划 (各阶段完成后回填实际路径): 共用下载库 `plugin-api/download-kit/` 与说明 `docs/plugin-center/download-kit.md` (P10); 行布局与 "更多" 菜单仍在 `res/layout/plugin_center_*.xml` 与 `C/PluginCenterItemViewHolder.kt`, FAB 菜单图标在 `J/ui/main/plugin/PluginFloatingActionMenu.java` 与新 drawable (P8); 共用列策略从 `J/ui/explorer/ExplorerColumnPolicy.kt` 提出 (位置由 P9.1 定), 列数设置键在 `J/core/pref/keys/PluginCenterKeys.kt` (P9); 应用更新的下载在 `J/network/` (P11, 删除 `J/network/download/DownloadManager.java` 与 `J/network/api/DownloadApi.java`); 模型与字体下载器原地改 (P12); 插件仓库 `AutoJs6-Plugin-Ace-Editor`, `AutoJs6-Plugin-Three-Macaw-Speech`, `AutoJs6-Plugin-Three-Stone-AI` (P13); 工具与证据仍在 `tools/plugin-center/` 与 `docs/plugin-center/evidence/`
