# 6.8.0 社区反馈处理路线图 (feedback-680)

更新日期: 2026-11-05 (立项: 两轮 8 题拍板 D1-D8, 23 条; 同日 Q11 新增 P7, Q12 新增 P8, Q13 / Q23 = B 追加 P3.5 / P3.6, Q17 / Q18 = B 追加 P2.6 / P4.4, Q19 = B 追加 P8.4, Q24 新增 P9, 共 37 条, 34 / 37 完成)

本文是主题 feedback-680 的可执行状态表. 来源是 QQ 群 "AutoJs6 交流群" 2026-11-03 至 11-05 (v6.8.0 公开后三天) 的 106 条文字, 19 张图与 5 个视频 (导出件 `E:/tmp/AutoJs6.mht`, 不入库); 立项时逐条读过, 并对照宿主与插件源码核对了现状 (第 1 节). 它记录反馈清单与现状 (第 1 节), 维护者 2026-11-05 经两轮选择题确认的决策 (第 2 节), 派生技术决策 (第 3 节), 红线 (第 4 节), 阶段任务 (第 5 节) 与附录 (决策记录, 待决事项, 证据, 文件地图).

核心目标一句话: 群里的 4 个高优先级问题 (编辑器丢改动, 后台切回变黑或崩溃, 插件中心索引与下载失败, Stove Agent 连不上宿主) 在 6.8.1 里有可验证的修复或能说清原因的提示; VS Code 项目运行失败, Android 7 软键盘, 内存诊断入口, 缺插件引导与 6.7 -> 6.8 迁移说明一并解决; 不属于本主题的 (Pinyin4j 包导出, Macaw 预热与唤醒词 API) 转到对应主题并留链接.

使用方式:

1. 每次会话开始时, 从第 5 节选取未完成条目, 按阶段顺序推进; 条目完成后勾选 `[x]` 并追加证据 (提交 hash / 测试类名 / 设备或 AVD 与 API / 报告文件名 / 关键数值).
2. 第 2 节固定决策不再重新讨论; 第 3 节派生决策可在标注的推翻点之前推翻; 附录 B 待决事项由调度会话用选择题请维护者拍板, 结果回填第 2 节或第 3 节.
3. 工程约定以仓库 `AGENTS.md` 与 `../COMMON_AGENTS.md` 为准 (ASCII 标点, 构建号, 共享工作区, 宿主只本地提交不推送, 宿主 Gradle 构建前查 `D:/idea-projects/locks.md` 排队). 真机规则见 `../.claude/rules/device-testing.md`: 系统对话框与授权由维护者操作; 多步验证写成仓库内可复用脚本, 输出只保留通过 / 失败与关键数值.
4. 报告存 `docs/feedback-680/evidence/`, 命名 `<条目>-<设备或AVD>-<构建号>-<日期>.md`; 每条结论同时写进附录 C.
5. 看板 `D:/idea-projects/.claude/boards/feedback-680.md` 记当前批次, 子会话 id, 待决与调度日志; 子会话完成时把结论追加到看板 "子会话结果" 区.

---

## 0. 阶段总览

| 阶段 | 目标 | 完成条件 | 设备 | 预计会话数 |
| --- | --- | --- | --- | --- |
| P1 插件中心可靠性 (F3, F12, F13, F16) | 索引有回退源, 下载会重试并显示真实错误, 有复制链接 / 浏览器 / 系统下载器兜底, 下载后校验并说明安装失败原因; 向导有插件简介; README 说明 5 个 APK 怎么选 | P1.1-P1.5 勾选, Redmi 22120RN86C 上断网 / 屏蔽主源 / 截断 APK 三个场景的表现有证据 | Redmi 22120RN86C (Android 13) | 1 |
| P2 编辑器与项目 (F1, F5, F8, F11) | Ace 引擎超时不再丢新文本, Node 工作区写回不再覆盖运行期间的修改也不回滚 mtime, VS Code 项目缺 packageName 也能运行, Android 7 编辑器能弹软键盘, 内存诊断日志行可点进入口 | P2.1-P2.6 勾选, 每条有可重跑的用例 | Xiaomi 23046RP50C (Android 15) + Ace 与 Node.js Runtime 插件; AVD_API_24 / AVD_API_29 / AVD_API_35_16K | 1 |
| P3 Stove Agent 连接诊断 (F4) | ColorOS 上复现或排除 "15 秒内未建立连接"; 宿主丢弃 attach 请求时有日志, `ai.agent.status()` 的 PLUGIN_UNAVAILABLE 带原因; Stove 超时文案给出下一步; 给群友的排查回复写好; (2026-11-05 Q13 / Q23 = B 追加) Stove 重放宿主 API AAR, 用户点 "连接" 而请求没有送达时由 Stove 拉起 AutoJs6 | P3.1-P3.6 勾选 | OPD2413 (ColorOS 15, Android 15) | 1 |
| P4 后台切回变黑与崩溃 (F2) | 真机复现并拿到日志, 或排除; LogActivity 有状态恢复; 编辑器进程重建恢复有用例 | P4.1-P4.4 勾选 | XQ-AT72 (Android 12, 已装 Macaw 1.4.0 并可开常驻唤醒) | 1 |
| P5 引导与迁移说明 (F7) | 缺插件时弹引导对话框直达向导; 文档站有 "从 6.7 升级到 6.8" 页 (zh-Hans) | P5.1-P5.3 勾选 | 任一真机 | 1 (P1 之后) |
| P6 收口 | changelog zh-Hans 6.8.1 条目; 本文与看板回填; 给维护者的群回复要点 | P6.1-P6.3 勾选 | 无 | 0.5 (P1-P5 之后) |
| P7 服务端模式诊断 (F19, 2026-11-05 Q11 新增) | 抽屉 "服务端模式" 开关 "一点就自动关闭" 的四个嫌疑逐一复现或排除; 启动失败的原因用对话框说明 (权限 / 端口占用 / 其他), mDNS 注册失败不影响监听, 失败后再点能重新走完整流程; 给群友的回复要点写好 | P7.1-P7.3 勾选, AVD_API_37.1_16K 上四个嫌疑修复前后各有证据, G8441 正常路径与端口占用有证据 | AVD_API_37.1_16K (API 37) + G8441 BH900ASK9E (Android 9) | 1 |
| P8 无障碍受限设置引导 (F20, 2026-11-05 Q12 新增) | 核实 Android 13 与 15+ 两种 "受限设置" 机制和解锁 / 绕过路径; 从系统无障碍页返回后服务仍未启用且安装来源可能受限时弹一次说明对话框 (去应用信息 / 改用 ADB 或 Shizuku / 查看说明), 无障碍服务管理器加 "受限设置" 一行, 启用失败说明加提示; 文档站 "受限设置" 一节与群回复要点; 有 Shizuku / Root 时精确判断并一键解除 (Q19 B 新增 P8.4) | P8.1-P8.4 勾选, AVD_API_33 与 AVD_API_36.1_16K 上修复前后各有证据 | AVD_API_36.1_16K (API 36) + AVD_API_33; HyperOS 真机可选 (维护者点按) | 1 |
| P9 插件启用状态被改回未启用 (F21, 2026-11-05 Q24 新增) | 找出每一条把 "已启用" 写成 "关" 的路径并判定哪些能在脚本运行期间触发; 脚本调用遇到只是 "挂起" 的插件时先重新连接并恢复, 连不上才报错且文案区分 "暂时无法连接" 与 "已在插件中心关闭"; 已安装插件的签名一时读不到时不写永久关闭; 启用状态写入不因宿主被结束而丢失; 群回复要点与 changelog 草稿 | P9.1-P9.3 勾选, 能复现的每条路径修复前后在同一设备各有证据, 原有插件中心用例不回归 | OPD2413 (ColorOS 15) + AVD_API_33 / AVD_API_36.1_16K | 1 |

共 37 条: P1 5 条, P2 6 条 (P2.6 由 Q17 = B 追加), P3 6 条 (P3.5 / P3.6 由 Q13 / Q23 = B 追加), P4 4 条 (P4.4 由 Q18 = B 追加), P5 3 条, P6 3 条, P7 3 条, P8 4 条 (P8.4 由 Q19 = B 追加), P9 3 条 (Q24 新增).

并行关系: P1 / P2 / P3 / P4 互不依赖, 设备各用一台, 可同时启动 (第一批); P5 依赖 P1 (向导入口与文案稳定后再加引导对话框与插件简介的链接); P7 与第一批并行 (AVD + 备用机, 不占第一批的设备); P8 与第一批及 P7 并行 (只用 AVD, HyperOS 真机可选); P9 与第二批其他卡片并行 (OPD2413 与 P3.5 / P3.6 共用, 按 locks.md 先占先用); P6 依赖全部 (含 P7 / P8 / P9).

进度 (2026-11-05): 34 / 37 (P1 5 条, P2 6 条, P3 6 条, P4 4 条, P5 3 条, P7 3 条, P8 4 条, P9 3 条). 第一批卡片 P1-P4 立项当日发出; P7 同日由 Q11 新增并立即发卡片; P8 同日由 Q12 新增并立即发卡片, 当日完成; 第二批卡片 (含 P9, 由 Q24 新增) 同日晚发出.

---

## 1. 反馈清单与现状 (基线 HEAD `88bee14242`, `VERSION_NAME=6.8.1`, `VERSION_BUILD=6640`; 现状在 v6.8.0 tag 上核对, 2026-11-05)

编号 F1-F18 按影响面与数据风险排序. "来源" 是群昵称与日期; "处理" 指向第 5 节条目或转出主题.

| 编号 | 反馈 | 优先级 | 现状核对 | 处理 |
| --- | --- | --- | --- | --- |
| F1 | 编辑器运行的是旧代码, 文件修改时间回滚, 不是每次, 重启宿主恢复 (啊哦呃, 11-03 18:54-19:05) | 高 (丢改动) | 嫌疑 a: Ace 引擎取文本 750 ms 超时后用缓存, 插件晚到的新文本被丢 (`AceScriptEditorEngine.kt:389-430, 654-691, 726`), JsDroid 引擎同步取文本没有此问题; 嫌疑 b: Node 脚本结束后把工作区快照写回项目, 只比较内容不同就覆盖并 `setLastModified(entry.time)` (`NodeJsPluginWorkspaceArchiveTransport.kt:484-518, 530`), 是唯一会回滚修改时间的路径 | P2.2, P2.3 |
| F2 | 宿主后台久了切回来编辑器 / 日志页纯黑, 最近任务缩略图纯黑, 有时返回恢复有时崩溃重启; vivo, Macaw 常驻唤醒开着 (啊哦呃 11-05 07:20 / 15:10, while 的评论: 像是进程被杀后页面没恢复) | 高 | 代码里没找到纯黑来源 (夜间窗口背景 `md_gray_900`, `styles.xml:21-28, 67-79`); 编辑器有草稿恢复 (`EditActivity.kt:738-751`, `EditorDraftService.kt`), `LogActivity` 没有 `onSaveInstanceState` | P4 |
| F3 | 插件中心 "插件索引加载失败: 不可用", APK 下载失败 (美先购物店: 22 次下 7 成; 鄭: 自 6.7 列表为空; 1845336630: 无代理多刷几次; 量贩: Redmi Android 13 下载好安装不上, 浏览器下载可装) | 高 (影响面最大) | 索引只从 raw.githubusercontent.com 取, 无镜像 / 回退 / 重试, `fetchOnlineIndex` 吞掉异常只交给 `onIssue` 而向导没传 -> 空列表 + "不可用" (`PluginIndexRepository.kt:43-46, 348-359, 642-649`); 下载 `HttpURLConnection` 到 `cacheDir/plugin_dl`, 只有索引给了 sha256 才校验, 不校验大小 (`PluginInstaller.kt:144-294`); 失败框只有复制错误与重试, 进度框才有 "用浏览器下载"; 向导批量安装失败无浏览器入口 (`PluginInstallWizardInstaller.kt:191-200`) | P1.1-P1.3 |
| F4 | 3-Stove Agent 1.2.0 (155) 在 6.8.0 build 6640 + Android 16 ColorOS 16: `ai.agent.status()` PLUGIN_UNAVAILABLE, `providers` 无条目, App 报 "15 秒内未建立连接" (1845336630, 11-04 13:11) | 高 | `providers()` 没有它是正常的: 清单只注册 THREE_STOVE_AGENT 契约 2, 宿主 `PluginToolRegistry.kt:185-211` 只扫 TOOL_PROVIDER, Stove 是 CONSUMER_AGENT; 真正失败点是宿主 15 s 内没回调 attach (`LauncherActivity.kt:214-243`): 宿主 `ThreeStoveAgentAttachRequestReceiver.kt:87-106` 身份 / 授权不符时静默丢弃, 或状态非 AVAILABLE, 或 ColorOS 拦截发往后台宿主的广播; 最新 1.3.0 (437) 已发布但索引打不开时用户看不到 | P3 |
| F5 | VS Code 运行项目: main 为 "/src/main.js" 时偶尔 "项目主脚本文件 .../remote_project/<hash>/main.js 不存在" 或 "Cannot find module './core/Core.js'" (叶根) | 中高 | `ProjectLauncher.java:45` 用严格版 `ProjectConfig.fromProjectDir` (要 packageName / versionName / versionCode 齐全), 缺一项返回 null -> 主脚本回退根目录 main.js -> `:73` 抛错, `DevPluginResponseHandler.java:169` 以 "无效项目" 弹窗; `c722d6dc32` 只改了 `ScriptLaunchSourceFactory`, 漏改此处. 前导斜杠无害. 远端目录 `cache/remote_project/MD5(本地路径)`, 非 override 时叠加写入; 宿主解压失败不回执 (`JsonSocket.java:794-797`) | P2.1 |
| F6 | `importClass(net.sourceforge.pinyin4j.PinyinHelper)` 报 "importClass 需传入 '类' 参数, 而非 '[JavaPackage ...]'" | 中 | 包导出登记表与提示 (`PluginJavaPackageCatalog.kt`, `PluginJavaPackageMessages.kt:29-136`) 是 6.8.0 之后 (`392746d017`, 11-04) 加的, 6.8.0 没有提示; Pinyin4j 1.4.0 随 6.8.1 | 转 java-libraries 主题 (D10), 本主题不做 |
| F7 | 老脚本报 OpenCV 需装插件, "以前写脚本有不少的衰退" | 中 | 缺插件时只把 "缺少依赖插件: ..., 可在插件中心搜索并在线安装" 作为脚本异常抛出 (`OpenCvPluginHost.kt:345-353, 467-478`, `ScriptModulePluginMessages.kt:23-31`), 没有引导对话框; 文档站无迁移页, 说明散在 `api/bundledLibraries.md`, `api/plugins.md:51-75`, `api/image.md:49` | P5 |
| F8 | Android 7 模拟器编辑器不弹软键盘, 弹过一次后退出再进不弹; Android 10 正常; 用户说是旧问题 | 中 | 主动弹键盘只有 `FunctionsKeyboardHelper.java:97-98, 173-175` 用 SHOW_FORCED (API 33 起废弃), 不按 API 分支; `EditActivity` 为 stateHidden adjustResize (`AndroidManifest.xml:556-562`) | P2.4 |
| F9 | Macaw: 宿主后台久了 `speech.listen` 启动要 7-8 s 以上 | 中 | 引擎按需加载, 空闲 5 分钟释放 (Macaw ROADMAP D30 / D39, 可选 1-30 分钟), 无预热 / 保活接口 | 转 3-macaw (D2) |
| F10 | Macaw: 常驻唤醒词能否由脚本 / 广播在运行时设置, 命中后能否运行脚本; 与 `speech.listen` 的仲裁 (用户场景: 开灯 / 关灯互斥唤醒词) | 中 | 唤醒词只能在设置页 (`SettingsActivity.kt:880-891`) 或设置导入里改, 最多 5 个; 命中动作只有弹层 / 通知 / 忽略 (`ResidentWakeService.kt:266-294`); 脚本 `speech.wake` 持有会话时 `speech.listen` 得 SESSION_BUSY (`SessionTable.kt:63-113`, `ThreeMacawSpeechService.kt:80, 179, 196-198`); 现有绕法 `speech.wake(keywords, { thenListen })` | 转 3-macaw (D2) |
| F11 | "runtime 未被回收, 见 开发者选项 > 内存诊断" 日志, 入口难找 (`$remote/test-async.js`) | 低中 | 入口在 设置 > 开发者 > 开发者选项 > 内存诊断 (`fragment_developer_options.xml:137-150`); 日志行不可点击 (`ConsoleView.kt:545-562` 只给栈帧加链接); 触发条件见 `MemoryDiagnosticsCore.kt:338-360` | P2.5 |
| F12 | 插件安装向导缺插件介绍 | 低 | 向导列表只有名称 | P1.4 |
| F13 | 发布页 "两个 APK 下哪个" | 低 | 发布 5 个 APK (`build.gradle.kts:1261-1268`), README 无选择说明, `README.md:892` 过时 | P1.5 |
| F14 | "自定义插件 打包提示需要授权的问题改了没" | 待澄清 | 原意不明 (打包应用时的权限提示? 第三方插件安装授权?) | 附录 B Q9, 维护者在群里追问 |
| F15 | "剪贴板调不出来" (Android 7) | 待澄清 | 未说明是脚本 `getClip` 还是编辑器粘贴 | 附录 B Q10, 维护者在群里追问 |
| F16 | 插件中心列出 "MLKit Auto.js Pro插件 1.1 (2) hyb1996 [未知描述]", 用户疑惑 AutoJs Pro 插件能否用 | 低 | 索引里的非官方 / 旧条目显示为未知描述 | P1.4 |
| F17 | 体积与引擎的一般疑问 | 不立项 | 已有文档 | 无 |
| F18 | so / dex 能否直接打包 | 不立项 | 已有打包能力 | 无 |
| F19 | 升级 6.8 后抽屉 "服务端模式" 开关点一下又自动关闭, 重启手机无效 (群里这句也可能指同一人的无障碍问题 F20, 归属不确定; 与 H1 的表现吻合), 没有任何提示 (QQ 群, 2026-11-05, 维护者转述; 红米 K90, HyperOS 4.0.5.0 = Android 17 / API 37) | 高 | 6.8.0 起 targetSdk 37, 服务端模式先申请 ACCESS_LOCAL_NETWORK (`JsonSocketServerTool.kt:26-30`, `32bcd6c594`); 抽屉开关切换走 `DrawerMenuToggleableItem.toggle` 的后台线程分支 (`JsonSocketServerTool` 未声明 `isInMainThread`, 客户端模式的 `JsonSocketClientTool.kt:75` 声明了), 而 `LocalNetworkPermission.request` 要在主线程注册生命周期观察者 (`LocalNetworkPermission.kt:46-48`), 异常被 `SocketItemHelper.toggle` 的 runCatching 吞掉, 疑为 API 37 未授权时静默回弹的根因 (P7.1 已在 AVD API 37 上复现确认, 见附录 C); 其他嫌疑: 端口 7347 被占用 (只有 toast), mDNS 注册异常, 启动时恢复监听与手动切换竞争 | P7 |
| F20 | 无障碍服务在系统 "无障碍 > 已下载的应用" 里显示 "AutoJs6: 由受限设置控制", 灰色点不动; "上午还能用 ... 以前有时重新授权一下就行, 今天是点不动" (QQ 群, 2026-11-05, 维护者转述截图; 与 F19 同一反馈者, 红米 K90, HyperOS 4.0.5.0 = Android 17 / API 37) | 高 | 系统 "受限设置" (Android 13 起: 经文件管理器 / 浏览器等软件包安装程序侧载的应用, 无障碍开关被锁, 需在应用信息页右上角菜单 "允许受限设置"); 宿主打开系统页后没有任何说明; 普通应用读不到 appop / ECM 状态 (需特权权限), 只能按安装来源 (packageSource) 与 "返回后服务仍未启用" 旁证判断 | P8 |
| F21 | 在插件中心启用了 Pinyin 插件 (`io.github.supermonster003.autojs6.plugin.pinyin`), 脚本 `摇一摇语音识别.js` (同时用 3-Macaw Speech 常驻唤醒) 运行中某个时刻报 `方法 "pinyin.simple" 调用失败. 插件 "io.github.supermonster003.autojs6.plugin.pinyin" 未在插件中心启用`, "老这样, 开始明明打开的" (啊哦呃, vivo, 2026-11-05 晚维护者转来; 同一人报了 F1 / F2, F2 是宿主后台被杀) | 高 | 报错来自 `AidlPluginHost.buildSelectionFailure` (`AidlPluginHost.kt:392-397`): 发现已读到插件信息 (当时能连上) 且已授权, 但 `PluginEnableStore.isEnabled` 为 false. 把 "开" 写成 "关" 的路径: W1 插件中心发现时插件无法连接 (绑定失败 / 超时 / 进程退出 / 条目构建异常) 就 `suspend` 写关, 只有插件中心再次连上时恢复 (`PluginCenterViewModel.kt:844-850, 999`), 脚本路径 (`AidlPluginHost.selectFrom`) 不恢复, 文案与用户手动关闭相同; W2 已安装条目解析为 `PluginAuthorizedState.REQUIRED` (签名一时读不到) 且已启用即永久写关 (`PluginCenterViewModel.kt:786-806, 977`); W3 宿主版本不兼容写关; W4 API 37 本地网络权限缺失时 `isEnabled` 写关 (只涉及 Node.js / Bun / Python / MCP Server); W5 启用状态经 SharedPreferences `apply()` 写入 (`PluginEnableStore.write`), 进程在落盘前被结束会丢 | P9 |

正面反馈 (供 changelog 与文档措辞参考): 唤醒词场景 "爽爆了", 新向导 "现在这么牛逼了吗". 群友自发的绕过方法 (浏览器下载 APK, 复制链接, 多刷几次) 是 P1.2 兜底入口的直接依据.

---

## 2. 固定决策 (2026-11-05 两轮 8 题, 不再重新讨论)

| 编号 | 决策 | 说明 |
| --- | --- | --- |
| D1 | 主题名 feedback-680 | 看板 `.claude/boards/feedback-680.md`, roadmap 本文, 调度会话标题以 "(feedback-680)" 结尾. 未采用 community-680 / qq-feedback-680. |
| D2 | Macaw 的 F9 / F10 转 3-macaw 看板, 作为后续版本候选 | 本主题只留链接: 预热 / 保活接口与空闲释放默认值 (F9), 常驻唤醒词脚本 API 与 "运行脚本 / 发广播" 命中动作, 与 `speech.listen` 的仲裁说明 (F10). 已登记到 3-macaw 看板待决区, 版本由 Macaw 调度会话定 (1.5.0 目前只做设置迁移 P10.1). 未采用并入本主题 / 暂缓. |
| D3 | Stove F4 派诊断子会话 (P3) | 改宿主与 Stove 两个仓库; 未采用只回复用户 / 另开 Stove 主题. |
| D4 | 下载可靠性做三项: 回退源 + 重试 + 真实错误; 手动兜底入口 (复制链接 / 浏览器 / 系统下载器); 下载校验 + 安装失败原因 | 不自建镜像站. |
| D5 | F1 两个嫌疑都修并各配可重跑用例 | Ace 超时策略见 T5, Node 写回策略见 T4. 未采用只修 Node / 先复现再定. |
| D6 | F2 派复现子会话 (P4), 不论是否复现都补 LogActivity 状态恢复与编辑器重建用例 | 未采用只做确定部分 / 暂缓. |
| D7 | F7 做宿主引导对话框 + 文档站迁移页 + README APK 说明 + 向导插件简介 | 迁移页先写 zh-Hans, 其他 9 种语言由维护者同步 (同 changelog 惯例). 未采用只做对话框 / 只做文档. |
| D8 | F8 修并在 AVD API 24 复现, API 29 / 35 回归 | 与 P2 同一子会话. 未采用暂缓. |
| D9 | 宿主改动进 6.8.1 (`version.properties` 已是 6.8.1 / 6640), 只本地提交不推送, changelog 只写 zh-Hans, 提交信息不加 attribution 行 | 立项假设, 维护者未反对即生效. |
| D10 | F6 不在本主题 | java-libraries 主题已覆盖 Pinyin4j 1.4.0 与包导出提示, 随 6.8.1. |
| D11 | F17 / F18 不立项; F14 / F15 待维护者在群里澄清后再定 | 见附录 B Q9 / Q10. |
| D12 | 子会话一律 claude-opus-5-5, 共用宿主工作区: 只提交自己的文件, 不推送, 不切分支, 不碰其他会话在改的文件 | 立项时宿主工作区有 settings P19 的未提交改动, 恰好覆盖 `PluginIndexRepository.kt` / `PluginInstaller.kt` 等 6 个插件中心文件, P1 开工前要核对 (见 P1 说明). |

---

## 3. 派生技术决策 (可在推翻点之前推翻)

| 编号 | 决策 | 推翻点 |
| --- | --- | --- |
| T1 | 索引回退源用公共 CDN 的 GitHub 文件镜像 (如 jsDelivr 的 `gh` 路径), 按索引仓库的实际 owner / repo / 分支 / 路径拼; 主源与回退源各一次, 单源连接超时 10 s; 全部失败时保留上次缓存并显示每个源的真实错误 (异常类型, HTTP 状态, 域名) | P1.1 实测回退域在无代理网络下也不可达, 或体积 / 缓存时效不满足时, 改为 GitHub API 的 contents 接口或维护者指定的域 |
| T2 | APK 不走回退域 (release 资产体积大, 公共 CDN 不接), 只做自动重试 (2 次, 退避 2 s / 5 s) + 手动兜底入口; 失败框显示 HTTP 状态 / 异常类型 / 已下载字节数 | P1.2 发现 release 资产的 CDN 域可直连而 github.com 不可时, 可加该域为回退 |
| T3 | 下载后校验顺序: 大小 (索引 size, 有则比) -> 包名与 versionCode 与索引条目一致 -> 签名与已装版本一致 (覆盖安装时); 不一致时不发起安装, 直接说明; 安装阶段把 PackageInstaller / 系统返回的状态码翻译成原因 (签名不符, ABI 不匹配, 空间不足, 版本回退, 用户取消) | P1.3 发现索引 size 普遍缺失时, 大小校验改为 "Content-Length 与实际字节数" |
| T4 | Node 工作区写回只覆盖脚本运行期间在工作区内被脚本自己改过的文件 (与启动时快照比较); 目标文件在运行开始后被外部修改 (mtime 晚于启动) 则跳过并写日志; 不再 `setLastModified` 回滚 | P2.3 发现 Node 运行时拿不到可靠的启动快照时, 退为 "只跳过 mtime 晚于启动的文件" |
| T5 | Ace 引擎取文本: 保存 / 运行前同步等待插件回应, 750 ms 超时后再等一次 (累计不超过 2 s); 仍超时则提示 "编辑器引擎未响应" 并取消本次保存 / 运行, 不再静默用旧缓存; 晚到的回应仍更新缓存 | P2.2 实测正常设备上 2 s 仍频繁超时时, 改为后台重试并在状态栏提示 |
| T6 | `ai.agent.status()` 的 PLUGIN_UNAVAILABLE 加 `reason` 字段 (NOT_TRUSTED / DISABLED / NO_RESPONSE / REQUEST_DROPPED 等), 契约版本不升 (新增字段向后兼容); 宿主接收器丢弃请求时写一条带原因的全局日志 | P3.2 发现 Stove 1.3.0 对未知字段不兼容时, 改为只写日志 |
| T7 | 缺插件引导对话框由宿主统一实现, 所有插件化模块 (OpenCV, OCR, Node, Pinyin4j 等) 的 "缺少依赖插件" 路径都走它; 对话框带 "去安装" (直达向导并预选该插件) 与 "本次不再提示"; 同一脚本运行内只弹一次 | P5.1 发现部分模块的失败发生在非主线程且无 Activity 上下文时, 改为通知 + 控制台可点击链接 |
| T8 | 内存诊断日志行加可点击链接直达 内存诊断 页, 文案附入口路径 | 无 |

---

## 4. 红线

- 不自建镜像站或任何需要维护者长期运维的服务.
- 不改脚本 API 的既有行为, 只新增字段或修 bug; 契约版本不升.
- 不碰其他会话正在改的文件; 宿主只本地提交, 不推送; 不加 attribution 行.
- 日志与证据里不出现令牌, 账号或群友的个人信息 (群昵称只出现在本文第 1 节).
- 真机上需人工确认的对话框由维护者操作, 不用 `input tap` 代点.

---

## 5. 阶段任务

### P1 插件中心可靠性 (F3, F12, F13, F16; 设备 Redmi 22120RN86C)

开工前先 `git status`: 立项时 `PluginIndexRepository.kt`, `PluginInstaller.kt`, `InstalledPluginMetadataStore.kt`, `PluginCenterItemViewHolder.kt`, `PluginInfoDialogManager.kt`, `DeveloperKeys.kt` 有他人 (settings P19) 未提交改动. 这些文件仍脏时, 先做不冲突的部分 (新类: 回退源加载器, 下载重试器, 校验器, 失败原因翻译), 等对方提交后再接到调用点; 超过半天仍脏就用 AskUserQuestion 问维护者.

- [x] P1.1 索引回退源与真实错误 (T1): 向导与插件中心都传 `onIssue`; 全部失败时显示每个源的错误而不是 "不可用". 验收: Redmi 上 (a) 断网, (b) hosts 屏蔽 raw.githubusercontent.com 只留回退域, (c) 正常网络, 三个场景的表现与文案有截图或日志; JVM 单测覆盖 "主源失败回退成功" 与 "全部失败保留缓存".
- [x] P1.2 APK 下载重试与兜底入口 (T2): 自动重试; 失败框与向导批量安装失败处都有 "复制下载链接" / "用浏览器下载" / "用系统下载管理器下载"; 系统下载管理器下载完成后能回到安装流程. 验收: Redmi 上模拟下载失败 (中途断网) 看到重试与三个入口, 每个入口走通一次.
- [x] P1.3 下载校验与安装失败原因 (T3). 验收: Redmi 上用截断的 APK 与签名不同的同包名 APK 各试一次, 显示对应原因且不进入系统安装器; 正常包安装成功.
- [x] P1.4 向导插件简介 (F12) 与索引非官方 / 旧条目的显示 (F16): 查明 "MLKit Auto.js Pro插件 [未知描述]" 条目来源, 决定隐藏或标注来源, 登记为待决 (附录 B) 若需维护者定. 验收: 向导每个插件有一句简介; F16 条目有明确显示规则.
- [x] P1.5 README 的 5 个 APK 选择说明 (F13): 改源文件 (`README.md` 与 `.readme/README-zh-Hans.md`, 其他语言派生文件按仓库惯例由维护者生成), 修正 `README.md:892` 过时内容. 验收: 说明包含 ABI 与 universal 的取舍与一行 "不确定就下哪个".

### P2 编辑器与项目 (F1, F5, F8, F11; 设备 Xiaomi 23046RP50C + Ace / Node.js Runtime 插件; AVD_API_24, AVD_API_29, AVD_API_35_16K)

- [x] P2.1 F5: `ProjectLauncher.java:45` 改用 `fromProjectDirForExecution`; 宿主解压失败时回执扩展 (`JsonSocket.java:794-797`) 可一并做. 验收: 单测 "缺 packageName 的 project.json + main 为 /src/main.js 能解析到主脚本"; 用 VS Code 扩展或模拟 DevPlugin 消息实际运行一个含 `./core/Core.js` 相对 require 的项目通过.
- [x] P2.2 F1a Ace 超时策略 (T5). 验收: 用例模拟插件延迟 1 s 与 3 s 两种情况, 1 s 保存到的是新文本, 3 s 取消并提示; JsDroid 引擎行为不变.
- [x] P2.3 F1b Node 工作区写回 (T4). 验收: 用例 "Node 项目运行中保存源文件", 运行结束后文件内容是新的, mtime 不回滚; 脚本自己写的输出文件仍写回.
- [x] P2.4 F8 软键盘: AVD_API_24 复现 (含 "弹过一次后退出再进不弹" 的序列), 改为按焦点时序 `showSoftInput` / `WindowInsetsController` 分支; AVD_API_29 与 AVD_API_35_16K 回归. 验收: 三个 AVD 上打开编辑器点击文本区均弹出键盘, 退出再进仍弹; 报告存 evidence.
- [x] P2.5 F11 内存诊断日志行可点击 (T8). 验收: 触发一次 "runtime 未被回收" 日志 (用 `$remote/test-async.js` 一类保留引用的脚本), 点击日志行进入 内存诊断 页.
- [x] P2.6 (2026-11-05 Q17 = B 追加, 子会话 feedback-680-rw1) F5 顶层相对 require 回退主脚本目录: 顶层 (无 parent) 的相对 id (`./`, `../`) 在 `require.root` (项目根, 即运行时 cwd) 下找不到, 且主脚本所在目录与之不同时, 再按主脚本所在目录找一次; `require.resolve` 同样回退; 两处都找不到时错误消息列出两个目录; 根目录与主脚本目录下同名时仍取根目录 (只影响原本会报错的情况); 裸 id 与模块内部的 require 不变. 验收: JVM 单测覆盖根目录命中, 回退命中, 两处都无, 同名取根, `require.resolve`; AVD 上 project.json 只有 name 与 main (`/src/main.js`), 模块在 `src/core/Core.js` 的项目经 run_project 与模拟 DevPlugin 的远程项目两种方式运行通过; 证据 `p2.6-<AVD>-<宿主 versionCode>-2026-11-05.md`. 完成 (宿主 `0e4e9ff3a4`, 复测脚本与证据 `cb2fa67d32`, 文档站 `ff31a63`): `Host.mainDirectory()` 取 Rhino 引擎 `sourcePath` 的父目录, require 相关 4 个测试类 30 / 30; AVD_API_29 宿主 6640 本地项目运行与 VS Code run_project 各 3 例 PASS (只在主脚本目录 -> 回退命中, 两处都有 -> 取根, 两处都无 -> `Cannot find module './core/Core.js' (from <proj> or <proj>/src)`), P2.1 回归 PASS, `p2.6-AVD_API_29-6640-2026-11-05.md`; 裸 id 不回退 (Q40).

### P3 Stove Agent 连接诊断 (F4; 设备 OPD2413)

- [x] P3.1 复现: OPD2413 装宿主 6640 debug + Stove 1.3.0 (437) 正式包, 走 "打开 AutoJs6 / 连接" 流程; 记录 attach 请求广播是否到达宿主接收器, 宿主状态 (信任 / 启用), ColorOS 自启动与后台限制设置. 验收: evidence 报告写明复现与否, 每一步的日志摘录; 复现不了时写明排除了哪些原因.
- [x] P3.2 宿主: 接收器丢弃请求写日志; `ai.agent.status()` PLUGIN_UNAVAILABLE 加 reason (T6); Stove 1.2.0 与 1.3.0 都能读到不报错. 验收: 单测覆盖四种 reason; 真机 `ai.agent.status()` 输出含 reason.
- [x] P3.3 Stove: 超时文案给下一步 (检查插件中心的信任与启用, ColorOS 自启动, 升级到最新版), 显示宿主侧 reason; 条目登记进 Stove `ROADMAP.md` 1.4.0 (P20 之后新节), 版本号与 changelog 按仓库惯例, 只本地提交. 验收: OPD2413 上制造 "未信任" 与 "停用" 两种状态, 文案各对应.
- [x] P3.4 群回复要点: 写到共享笔记 `feedback-680-p3-reply.md` (排查步骤 3-5 行, 升级 1.3.0, 索引打不开时的手动下载方法), 由维护者复制回复 1845336630. 验收: 笔记存在, 看板结果行给出路径.
- [x] P3.5 (2026-11-05 Q13 = B 追加, 子会话 feedback-680-stove) Stove 重放 `three-stove-agent-api.aar`: 用宿主当前代码 (含 `8e3dfa3237` 的回复常量) 重建 release AAR, 同步 Stove `libs/README.md`, `locks/host-api-aars.lock`, `THIRD_PARTY_NOTICES.md`; Stove `AttachReply` 以字面量镜像的常量改为引用 AAR 常量 (`ThreeStoveAgentActions.ATTACH_RESULT_ANSWERED` / `ATTACH_REPLY_ACCEPTED` / `META_ATTACH_REPLY`, `ThreeStoveAgentContract.UNAVAILABLE_REASONS`), 删除钉住字面量的 JVM 单测 (其他用例保留). 验收: Stove `assembleDebug` 与 JVM 单测通过; 宿主与 Stove 对同一常量的取值对照表写进证据 `p3.5-*.md`. 完成 (Stove `356860ab`, 1.4.1 / Q45): AAR 取自宿主 `c8f814c5de` (sha256 `15ef32b4...`, javap 只多出回复常量与 reason), 11 项常量取值一致, `assembleDebug` 与 JVM 单测 726 例 0 失败 (AttachReplyTest 7 / 7), `p3.5-three-stove-agent-api-c8f814c5de-2026-11-05.md`.
- [x] P3.6 (2026-11-05 Q23 = B 追加, 子会话 feedback-680-stove) Stove 点 "连接" 时拉起 AutoJs6: 用户在 Stove 明确点 "连接" 且判为请求没有送达 (P3.3 的 `NotReached`) 时, Stove 以 Activity 启动 AutoJs6 (与 "打开 AutoJs6" 同一入口, 带连接请求与身份证明), AutoJs6 起来后自动完成连接; 任务台启动时的自动连接不跳转 (保持横幅 + 按钮); 11 语言文案, 文档站一句. 验收: OPD2413 上 AutoJs6 进程不在时点 "连接" 跳到 AutoJs6 并连上, 进程在时不跳; 复测脚本 `tools/feedback-680/device_stove_attach_check.py` 扩展; 证据 `p3.6-OPD2413-<宿主 versionCode>-2026-11-05.md`. 完成 (Stove `356860ab`, 1.4.1 / Q45): OPD2413 宿主 6640 + Stove 443 两轮 PASS (进程不在时点 "连接" 0.1-0.3 s 切到 AutoJs6 并连上, 进程在时不跳转, 自动连接不跳转), 两个应用 "自动启动" / "关联启动" 均为关闭 (bucket=10, 未改动), `p3.6-OPD2413-6640-2026-11-05.md`.

### P4 后台切回变黑与崩溃 (F2; 设备 XQ-AT72)

- [x] P4.1 复现: XQ-AT72 装 6640 debug, 开 Macaw 常驻唤醒, 打开编辑器与日志页后压后台 30-60 分钟 (可用 `am send-trim-memory` 与内存压力加速), 切回观察并抓 logcat (LMK / `am_proc_died` / Activity 重建 / 崩溃栈), 截最近任务缩略图. 验收: evidence 报告写明是否复现, 进程是否被杀, 切回时走的恢复路径, 崩溃栈 (若有).
- [x] P4.2 不论复现与否: `LogActivity` 加 `onSaveInstanceState` 恢复 (筛选, 滚动位置); 编辑器进程重建恢复加 instrumentation 用例 (草稿 + 文件路径 + 选区). 验收: 用例在 XQ-AT72 与一个 AVD 上通过; 开发者选项 "不保留活动" 开着时切回编辑器与日志页内容完整.
- [x] P4.3 复现得到根因时修复; 修不了或需要设计决定时登记待决 (附录 B, 编号从 Q11 起). 验收: 修复有用例, 或待决已登记.
- [x] P4.4 (2026-11-05 Q18 = B 追加, 子会话 feedback-680-rw1) F2 控制台条目持久化: 全局控制台 (日志页) 的条目批量异步写到应用私有目录 (`cache/console/`), 上限 2000 条 / 1 MB, 超出丢最旧, 不在脚本输出线程上同步写盘; 进程重启后日志页恢复这些条目, P4.3 的说明行保留作降级 (有恢复内容时改为 "以下是 AutoJs6 在后台被系统结束前恢复的日志", 没有时沿用原文案); 清空日志同时清文件; 不写共享存储, 不进设置导出. 验收: 用例覆盖上限裁剪, 恢复顺序, 清空; XQ-AT72 上 `am kill` 后切回日志页能看到被杀前的条目; 连续输出 1 万行的耗时与改动前相比无明显下降 (记录前后数字); 证据 `p4.4-XQ-AT72-<宿主 versionCode>-2026-11-05.md`. 完成 (宿主 `1498ce3d43`): 主进程全局控制台的条目入队, 低优先级守护线程最多每 300 ms 批量追加到 `cache/console/entries.bin`, 新进程以负数 id 恢复在本进程条目之前 (Q42 / Q43 / Q44); 说明行有恢复内容时为 "已恢复 AutoJs6 在后台被系统结束前的日志" (措辞与上文拟稿略有不同), 没有时沿用原文 (Q41); ConsoleEntryStoreTest 13 / 13, StaticReferenceGuardTest 9 / 9; XQ-AT72 宿主 6640 吞吐中位数 4220 -> 4265 ms (+1%), `am kill` 往返可见被杀前条目, 全局清空删除文件; AVD_API_29 LogActivityStateRestoreDeviceTest 4 / 4 (改为等恢复完成再核对说明行文字) + EditorRecreationDeviceTest 6 / 6, `p4.4-XQ-AT72-6640-2026-11-05.md`.

### P5 引导与迁移说明 (F7; P1 之后)

- [x] P5.1 缺插件引导对话框 (T7). 验收: 未装 OpenCV 插件时运行 `images.read` 一类脚本弹对话框, "去安装" 到向导且该插件预选; 同一脚本内多次缺失只弹一次; 至少两个模块 (OpenCV + 另一个) 验证. 完成 (宿主 `886e7bc291`, 子会话 feedback-680-p5): `core/plugin/guide/MissingPluginGuide` 统一处理, 各插件宿主在 "缺少依赖插件" 的失败上标记要装的官方插件, 运行中在抛出处上报, 运行以未捕获的失败结束时再按错误链上报 (Q27); 一次运行只弹一个 "需要安装插件" 对话框, 之后缺少的插件补入; "去安装" 打开向导并预选, "本次不再提示" 到进程重启前不再为这些插件提示 (Q25); 没有前台界面时改发通知, 未加控制台链接 (T7 推翻点, Q26); 已安装但关闭的插件无法预选 (Q29); 打包应用不弹. Redmi 22120RN86C (API 33) 上 OpenCV + 3-Stamp Mail 两个模块 fg / wizard / multi / suppress / background 全部 PASS, mail 在后台线程标记的缺失补了上报; 复测脚本 `tools/feedback-680/p5_missing_plugin_guide_check.py`.
- [x] P5.2 文档站 "从 6.7 升级到 6.8" 页 (zh-Hans, `AutoJs6-Documentation`): 能力到插件的对照表 (OpenCV, OCR, Pinyin4j, Node.js, Bundled Libraries 等), 常见报错与对应插件, 插件安装失败 FAQ (手动下载, 浏览器安装, 校验失败怎么办), 两类 APK 怎么选; 从 `api/plugins.md` 与 `api/bundledLibraries.md` 加链接. 验收: 页面可本地生成预览; 10 语言 JSON 按文档站惯例只填 zh-Hans, 其他留维护者同步. 完成 (文档仓库 `32b8985`, 未推送): zh-Hans 页 `api/upgradeTo68.md`, `api/plugins.md` 与 `api/bundledLibraries.md` 加链接; 文档站 changelog 只填 zh-Hans, 其他 9 种语言草稿在共享笔记 `feedback-680-p5-changelog.md` (Q28); 本地生成预览 187 个站内链接 0 个失效.
- [x] P5.3 宿主内链接: 向导与插件中心的帮助入口指向迁移页 (文档站上线前用占位 URL 并登记维护者待办). 验收: 点击可打开. 完成 (宿主 `886e7bc291`): 插件中心菜单与插件安装向导的选项增加 "从 6.7 升级到 6.8", 打开 `DocsUtils.getUrl("upgradeTo68.html")`, 真机两处都打开文档页 (PASS). 维护者待办 (上线后替换): 页面在在线文档与离线文档插件上线前打开的是不存在的页面; 地址已按正式页名写好, 上线时页名不变则只需复核两处入口, 改名则替换 `UpgradeGuideDocs` 里的页名.

### P6 收口 (P1-P5 之后)

- [ ] P6.1 changelog zh-Hans 6.8.1 条目: 每个处理过的反馈一条, 用户能看懂的措辞 (规范见 COMMON_AGENTS.md); 不写内部编号.
- [ ] P6.2 本文回填: 第 0 节进度, 附录 C 证据索引, 附录 B 收口; 看板已完成批次摘要.
- [ ] P6.3 给维护者的群回复要点汇总 (共享笔记 `feedback-680-replies.md`): 对 F1-F5, F7, F8 各一两句, 指向 6.8.1.

### P7 服务端模式诊断 (F19; AVD_API_37.1_16K + G8441 BH900ASK9E; 2026-11-05 Q11 新增)

四个嫌疑: H1 API 37 设备上本地网络权限未授予 / 被拒 (含抽屉开关在后台线程申请权限, HyperOS 可能的自动拒绝或权限页命名差异), 开关回弹且无说明; H2 端口 7347 被占用 (同机另一个 AutoJs6 变体 / 残留进程), 只有一闪而过的 toast; H3 mDNS 注册抛异常, 本来已成功的监听被整体判为失败; H4 启动时恢复监听与手动切换竞争, 或启动失败后状态未复位, 第二次点击静默无效.

- [x] P7.1 复现与定位: AVD_API_37.1_16K (预置, 勿删; 冷引导后约 1 分钟内 LMK 会杀前台进程, 等稳定再测) 用 debug 宿主逐一复现 H1-H4: H1 用 `adb shell pm revoke / grant` 切换 ACCESS_LOCAL_NETWORK (真机上的授权对话框由维护者手动点); H2 先起一个占用 7347 的监听再开开关; H3 临时让 `register` 抛异常或在无 NSD 的环境验证; H4 开 "启动时恢复监听" 后冷启动并立刻手动切换. 每个嫌疑记录是否复现, 开关表现, 有无可见提示, logcat 关键行 (10 行内). 验收: `docs/feedback-680/evidence/p7-reproduce.md` (不含完整日志), 写明哪些嫌疑成立, 以及最可能对应反馈者现象的那一个. 完成 (d9c5ece628): 四个嫌疑都成立, H1 最可能对应反馈 (开关在后台线程申请权限, `addObserver` 抛异常被吞, 残留的登记让之后的申请都无声无息, 抽屉 "本地网络权限" 条目也不弹), `p7-reproduce.md`.
- [x] P7.2 修复: (a) 启动失败原因改为可见对话框: 权限被拒显示 "服务端模式需要本地网络权限" 并带 "去授权", 端口占用显示端口号与可能原因 (另一个 AutoJs6 变体 / 上次未退出的进程) 并带 "重试", 其他异常显示异常消息; 文案 zh-Hans + en 两套 strings (其余语言由维护者同步). (b) `DevPluginDiscovery.register` 的异常不得导致监听失败: 捕获, 记日志, 必要时 toast 一次, 监听继续. (c) H4 的状态复位与竞争: 失败后再次点击能重新走完整启动流程, 抽屉开关回弹前已给出原因. (d) 服务端连接管理器状态区显示最近一次启动失败的原因 (改动面大则登记待决). (e) changelog 6.8.1 zh-Hans 加一条通俗说明. 验收: 相关单元测试通过, `:app:compileDebugKotlin` 通过, 本地提交. 完成 (d9c5ece628): 开关改在主线程切换; `ServerModeStartFailureDialog` 分缺权限 ("授权" 再次申请, 永久拒绝时打开应用信息页) / 端口占用 / 其他 ("重试") 三种; `DevPluginService` 记最近一次失败, 管理器状态区显示; 局域网发现注册失败只 toast 一次, 监听继续; 字符串放新文件 `strings_server_mode.xml` (Q15); `ServerStartFailureTest` 6 例等 16 例 0 失败, 隔离克隆 `:app:assembleAppDebug` 通过.
- [x] P7.3 验证与回复要点: 修复后的 debug 宿主在 AVD_API_37.1_16K 上四个嫌疑各验一次 (H1 看到对话框并在授权后成功启动; H2 对话框 + 重试; H3 监听不受影响; H4 不再静默), G8441 (Android 9, 不需要权限) 验正常路径与端口占用. 验收: `docs/feedback-680/evidence/p7-verify.md`; 群回复要点写到共享笔记 `p7-reply.md` (本地网络权限在 HyperOS 里的入口与名称, 怎样看提示, 6.8.1 的改动), 群回复由维护者自己发. 完成 (cfbd4a4c5f): AVD 8 / 8 PASS (含 "授权" 打开应用信息页, 权限条目不再被吞), G8441 4 / 4 PASS, 脚本 `tools/feedback-680/server_mode_switch_check.py` (Q16), `p7-verify.md`; 回复要点在共享笔记 `p7-reply.md` (含修复前的临时办法: 重开 AutoJs6 后先点抽屉 "本地网络权限"; HyperOS 上的名称未在真机核实).

### P8 无障碍受限设置引导 (F20; AVD_API_36.1_16K + AVD_API_33; 2026-11-05 Q12 新增)

机制 (P8.1 核实): Android 13 / 14 在经软件包安装程序从文件安装或更新时把 appop ACCESS_RESTRICTED_SETTINGS 设为 deny, 系统无障碍页条目外观正常但点开被拦, 每次侧载更新都重新受限; Android 15+ 由 EnhancedConfirmationManager 按安装来源判定, 条目变灰并显示 "由受限设置控制", 在应用信息页允许后侧载更新不再受限, 卸载重装会再受限. 写安全设置 (ADB 授权 WRITE_SECURE_SETTINGS / Shizuku / Root) 两种机制下都能绕过; shell 身份可 `cmd appops get / set` 精确读取与解除.

- [x] P8.1 复现: AVD_API_33 与 AVD_API_36.1_16K 上经 "文件" 应用侧载, 记录 packageSource, appop, 系统页表现, 解锁路径与绕过方式; 核实宿主自身能读到什么. 验收: `docs/feedback-680/evidence/p8-reproduce.md`.
- [x] P8.2 宿主引导: (a) 经 `AccessibilityTool.launchSettings` 打开系统无障碍页 (抽屉开关, 服务管理器, 启用失败说明, 脚本 `auto.launchSettings()` / `auto.start()` 的系统页回退) 后返回宿主时, 若服务仍未启用且安装来源可能受限 (`RestrictedSettings.assess`: API 33+, 来源非应用商店), 弹一次说明对话框 ("去应用信息" / "改用 ADB 或 Shizuku" / "查看说明"), 同一受限期 (按最后更新时间) 只弹一次; (b) 无障碍服务管理器加 "受限设置" 一行, 点按打开同一对话框; (c) 启用失败说明 (`explainFailure`) 加受限设置提示; (d) 文案 `strings_a11y_restricted_settings.xml` (values / values-en / values-zh, 其他 8 种语言由维护者同步); (e) changelog 6.8.1 zh-Hans 一条. 验收: RestrictedSettingsTest 等单元测试通过, `:app:compileAppDebugKotlin` 通过, 本地提交 `c5f54df7f0`.
- [x] P8.3 验证与说明: 修复后的 debug 宿主在两台 AVD 上用 `tools/feedback-680/p8_restricted_settings_check.py` 跑侧载, 引导, 去应用信息, 同期不重复, 解锁, 开启, 更新后行为, 新受限期, 写安全设置绕过; 文档站 "自动化 > 受限设置" 一节; 群回复要点 (共享笔记 `p8-reply.md`, 群回复由维护者自己发). 验收: `docs/feedback-680/evidence/p8-verify.md`. 结果: AVD_API_33 与 AVD_API_36.1_16K 各 8 / 8 PASS (`d53632d7cb`); 解锁后侧载更新 API 33 重新受限, API 36 不再受限; HyperOS 真机未验证 (需维护者侧载并点按).
- [x] P8.4 Shizuku / Root 精确判断与一键解除 (2026-11-05 Q19 B 新增): (a) API 33+ 且 Shizuku 可用 (运行中并已授权) 或已 Root 时, 在后台线程用 `cmd appops get <宿主包名> ACCESS_RESTRICTED_SETTINGS` 精确判断是否受限, 替代安装来源旁证; 两者都不可用或命令失败时沿用 P8.2 的旁证 (Q20 / Q21 / Q22 行为不变); (b) 精确判为受限且 Shizuku / Root 可用时, `A11yRestrictedSettingsGuide` 对话框加 "用 Shizuku / Root 解除" 按钮, 经同一通道执行 `cmd appops set <宿主包名> ACCESS_RESTRICTED_SETTINGS allow` 并读回核对, 成功后直接继续开启服务 (不必再去系统页), 失败时说明原因并回到原引导; 精确判为未受限时不弹引导; (c) 命令输出解析与判定的 JVM 单元测试, 设备脚本 `tools/feedback-680/p8_4_unlock_check.py`; (d) 文案追加到 `strings_a11y_restricted_settings.xml` (values / values-en / values-zh, 其他 8 种语言由维护者同步); 文档站 "受限设置" 一节加一段, 群回复要点 `p8-reply.md` 加一句, changelog 草稿在共享笔记 `feedback-680-p8b-changelog.md` (P6 合入). 验收: 单元测试通过; AVD_API_33 与 AVD_API_36.1_16K 上侧载触发受限后, 有 Shizuku (或 adb root) 时一键解除后无障碍服务能启动, 无 Shizuku / Root 时与 P8 一致; 证据 `docs/feedback-680/evidence/p8.4-<AVD>-<构建号>-2026-11-05.md`. 结果: AVD_API_33 与 AVD_API_36.1_16K 各 9 / 9 PASS (`p8.4-AVD_API_33-36.1_16K-6640-2026-11-05.md`): 无 Shizuku 时与 P8 一致; Shizuku (shell / root 身份) 可用时 2.1-2.3 s 弹出带解除按钮的对话框, 点按后 0.1-0.3 s 服务启用并绑定, 不经系统页; 覆盖安装后来源 0 / 1 且未受限时不再弹; 单元测试 6 类 68 例 0 失败. AVD 的 su 对应用不可执行, Root 通道以 root 身份的 Shizuku 代替, 真机 Root 未测; 新待决 Q35-Q37 (均已按推荐先行).

### P9 插件启用状态被改回未启用 (F21; 设备 OPD2413 + AVD_API_33 / AVD_API_36.1_16K; 2026-11-05 Q24 新增)

背景: 同一反馈者是 vivo 手机, 宿主会在后台被系统结束 (F2), 脚本同时开着 3-Macaw 常驻唤醒. 报错时插件能连上 (发现已读到插件信息) 且已授权, 只是存储的开关为关. 嫌疑按可疑程度: W1 插件中心发现时插件无法连接就 "挂起" (写关并记 suspended), 挂起只在插件中心再次连上时恢复, 脚本调用不恢复, 且插件中心的列表加载跑在 ViewModel 作用域, 离开页面后仍会完成并写入, 正好可能落在脚本运行期间; W2 已安装插件签名一时读不到 (包替换期间, PackageManager 异常) 时解析为 REQUIRED, 已启用即永久写关, 无任何恢复; W5 启用写入用 `apply()`, 宿主在落盘前被结束则丢失最近一次写入. W3 (宿主版本不兼容) 与 W4 (API 37 本地网络权限, 只涉及四个插件) 与 F21 无关, 只核对不改.

- [x] P9.1 复现: 找出每一条把 "开" 写成 "关" 的路径 (至少 W1-W5, 另查用户开关探测期间离开页面, 设置导入等), 判定哪些能在脚本运行期间触发. (a) 插件无法连接时插件中心发现把插件挂起, 随后脚本调用报 "未在插件中心启用": AVD 上用 root 冻结插件进程 (SIGSTOP) 让绑定超时, OPD2413 上用 ColorOS 拒绝绑定 (见 PluginAutoWake 的来历; OPD2413 上 AutoJs6 与 3-Stove Agent 的自动启动 / 关联启动目前开着, 是 P3 留下的, 复现时注意区分, 不改其他应用的设置); (b) 包替换期间 / 签名读不到时的写关: AVD 上插件中心打开时 `adb install -r` 覆盖安装插件, 并用 JVM 单测模拟已安装行的 trustInfo 为 REQUIRED; (c) 宿主进程在启用写入后被结束, 最近一次写入是否丢失. 复现脚本 `tools/feedback-680/p9_*.py` (逐个 `git add -f`, 见 Q16). 验收: `docs/feedback-680/evidence/p9.1-<设备>-<构建号>-2026-11-05.md`, 每条路径写明能 / 不能复现与关键日志行 (10 行内). 完成 (2026-11-05, AVD_API_33, 6640 修复前): W1 发现连不上即挂起复现 4 / 4 (脚本调用 NOT_ENABLED, 重开插件中心恢复), W5 写入丢失在 100 ms 内复现 (0 ms 2 / 3, 300 ms 0 / 3), W2 覆盖安装 0 / 5 未复现 (只有代码路径), W3 / W4 / W6 / 设置导入为代码审查; `p9.1-AVD_API_33-6640-2026-11-05.md`.
- [x] P9.2 修复 (以 P9.1 结果为准): (a) 脚本调用遇到被挂起的插件时, 自己的发现连上即恢复启用 (必要时先唤醒, 复用 PluginAutoWake), 连不上才报错, 错误文案区分 "插件当前无法连接, 已被插件中心暂时关闭 (打开插件中心重新连接; vivo / ColorOS 等给插件应用放开后台与关联启动)" 与 "插件已在插件中心关闭"; (b) 已安装插件签名一时读不到时不写永久关闭 (保持上次状态); (c) 启用写入立即落盘或等价手段 (若 (c) 确有丢失); (d) P9.1 找到的其他根因. 新字符串放 `strings_plugin_enable_state.xml` (values / values-en / values-zh, 其他 8 种语言由维护者同步, 同 Q15). 验收: JVM 单测 + 设备验证脚本, P9.1 能复现的每条路径修复后在同一设备 PASS, 原有插件中心用例不回归; 证据 `p9.2-<设备>-<构建号>-2026-11-05.md`; 本地提交. 完成 (2026-11-05, AVD_API_33, 6640 debug 修复后): W1 挂起后下一次脚本调用恢复 5 / 5 (1.0-2.8 s), 调用期间插件被冻结时约 121 s 报 "已被插件中心暂时关闭" 2 / 2 (状态保持挂起, 重开插件中心恢复), W5 0 / 50 ms 结束宿主保留 5 / 5, W2 覆盖安装 3 / 3 不回归; 单测 349 / 0; 新字符串 11 种语言写全; Q30-Q34 已按推荐先行; `p9.2-AVD_API_33-6640-2026-11-05.md`.
- [x] P9.3 群回复要点与 changelog 草稿: 共享笔记 `p9-reply.md` (根因一两句, 6.8.0 的临时办法: 重新打开插件中心让它恢复, vivo 上给 Pinyin 插件与 AutoJs6 放开后台 / 关联启动; 6.8.1 的改动; 要问群友的信息: 当时插件中心里 Pinyin 显示的状态, 重新打开插件中心是否自动恢复, 是否重装过插件); changelog zh-Hans 草稿 `feedback-680-p9-changelog.md` (用户能看懂的措辞, 不写内部编号), 由 P6 统一写入, 不直接改 `.changelog/`. 完成 (2026-11-05): 两份草稿已写入共享笔记, 按 P9.2 的设备结果核对过; changelog 拟稿 3 条 fix, 10 种语言 (挂起后脚本调用自动重连, 启用状态立即保存, 签名读不到不永久关闭).

---

## 附录 A. 决策记录 (2026-11-05 两轮选择题)

| 题 | 问题 | 选项 | 维护者选 |
| --- | --- | --- | --- |
| Q1 | 主题名 | feedback-680 (推荐) / community-680 / qq-feedback-680 | feedback-680 -> D1 |
| Q2 | Macaw F9 / F10 归属 | 转 3-macaw 看板 (推荐) / 并入本主题 P4 / 暂缓 | 转 3-macaw -> D2 |
| Q3 | Stove F4 处理 | 派诊断子会话 (推荐) / 只回复用户 / 转 Stove 自己的路线图 | 派诊断子会话 -> D3 |
| Q4 | 下载可靠性 (多选) | 回退源 + 重试 + 真实错误 (推荐) / 手动兜底入口 (推荐) / 下载校验 + 安装失败原因 (推荐) / 自建镜像站 (不推荐) | 前三项 -> D4 |
| Q5 | F1 修哪些 | 两个都修并复现 (推荐) / 只修 Node 写回 / 先复现再定 | 两个都修 -> D5 |
| Q6 | F2 处理 | 派复现子会话 (推荐) / 只做确定的部分 / 暂缓 | 派复现子会话 -> D6 |
| Q7 | F7 做哪些 | 引导对话框 + 迁移页 (推荐) / 只做宿主对话框 / 只做文档 | 对话框 + 迁移页 -> D7 |
| Q8 | F8 这轮修吗 | 修并在 AVD 验证 (推荐) / 暂缓 | 修 -> D8 |
| Q11 | F19 服务端模式开关自动关闭 (2026-11-05 追加反馈) 怎么处理 | 新增阶段 P7 (服务端模式诊断) 并立即发卡片 / 其他选项见调度会话 | 已决 2026-11-05, 维护者选: 新增 P7 并立即发卡片 -> P7 |
| Q12 | F20 无障碍 "由受限设置控制" 点不动 (2026-11-05 追加反馈, 与 F19 同一反馈者) 怎么处理 | 新增阶段 P8 (受限设置引导) 并立即发卡片 / 其他选项见调度会话 | 已决 2026-11-05, 维护者选: 新增 P8 并立即发卡片 -> P8 |
| Q24 | F21 已启用的 Pinyin 插件在脚本运行中报 "未在插件中心启用" (2026-11-05 晚追加反馈, 与 F1 / F2 同一反馈者) 怎么处理 | 新增阶段 P9 并立即发卡片 (推荐) / 先在群里追问 / 并入 P5 | 已决 2026-11-05, 维护者选: 新增 P9 并立即发卡片 -> P9 |

## 附录 B. 待决事项

格式: 编号, 问题, 选项 (标出推荐项与是否已先行), 影响条目, 改选返工. 新待决从 Q23 起 (Q11 已用于 P7, Q12 已用于 P8; Q13-Q22 已由子会话在看板登记; 批次 2 各卡编号区间见看板, feedback-680-rw1 用 Q40-Q44, feedback-680-stove 用 Q45-Q49).

- Q9 [维护者待办] F14 "自定义插件 打包提示需要授权的问题改了没" 原意不明: 请维护者在群里追问 (是打包应用时的权限提示, 还是第三方插件安装时的授权?), 澄清后决定是否立条目.
- Q10 [维护者待办] F15 "剪贴板调不出来" (Android 7): 请维护者在群里追问场景 (脚本 `getClip` / `setClip` 还是编辑器粘贴, 前台还是后台), 澄清后决定.
- Q13 [已决 (2026-11-05, 维护者选: B) -> P3.5] Stove 1.4.0 读宿主有序连接回复所用的常量 (ATTACH_RESULT_ANSWERED = 1, ATTACH_REPLY_ACCEPTED, META_ATTACH_REPLY 与 7 个 reason 码, 宿主 `8e3dfa3237`) 放在哪: A 只在宿主 three-stove-agent-api 模块定义, Stove 以字面量镜像并由 JVM 单测钉住, 下次宿主契约改动时再重放 AAR (推荐, 已先行, Stove `4a02b552`) / B 现在就把 three-stove-agent-api.aar 重放进 Stove (宿主本地暂存库重建, libs/README.md, locks/host-api-aars.lock, THIRD_PARTY_NOTICES.md 同步). 影响: P3.3. 改选返工: B 约 0.5 小时, 字面量改为引用 AAR 常量, 钉住测试删除.
- Q14 已决 (2026-11-05, 维护者选: 推荐项, 文案精简为 [ 旧 SDK 插件 ], 宿主 `c8f814c5de`): F16 本机安装但不在任何插件索引里的旧版 SDK 插件 (如 "MLKit Auto.js Pro插件 1.1 (2) hyb1996", 自身不带描述) 的显示: A 描述位置显示 "本机安装的旧版 SDK 插件, 未收录于插件索引" 代替 "[ 未知描述 ]" (推荐, 已先行; 判定为已安装 + SDK 机制 + 无索引发行版 + 无远程图标) / B 默认隐藏, 列表筛选加 "显示未收录的旧版插件" / C 保持现状. 影响 P1.4. 改选返工: B 约半天, C 约 10 分钟. (Q12 / Q13 已由看板用于 P8 与 P3.)
- Q15 [已按推荐先行待确认] F19 新增的 8 条服务端模式字符串 (缺权限 / 端口占用 / 启动失败对话框, 局域网发现失败 toast 等) 放在哪: A 新建 `strings_server_mode.xml` (values / values-en / values-zh), 其他 8 种语言 (ar, es, fr, ja, ko, ru, zh-rHK, zh-rTW) 由维护者按同名文件同步 (推荐, 已先行, d9c5ece628; 各语言 strings.xml 当时都有其他会话未提交的改动) / B 等其他会话提交后并入各语言 strings.xml 并按 name 排序. 影响 P7.2. 改选返工: B 约 10 分钟 (3 个文件挪 8 条, 删 3 个新文件, 不改代码).
- Q16 [已按推荐先行待确认] `tools/feedback-680/` 被 .gitignore 的 `/tools/*` 忽略 (目录里另有其他会话的未跟踪脚本), P7 的 `server_mode_switch_check.py` 怎么入库: A 只对本脚本 `git add -f`, .gitignore 不动 (推荐, 已先行, d9c5ece628) / B 按仓库惯例在 .gitignore 加 `!/tools/feedback-680/`, `!/tools/feedback-680/**`, `/tools/feedback-680/__pycache__/` (其他会话的脚本随之显示为未跟踪, 由各自会话或 P6 提交). 影响 P7.3 及其他子会话的复测脚本. 改选返工: B 约 2 分钟.
- Q17 [已决 (2026-11-05, 维护者选: B) -> P2.6] F5 项目主脚本在子目录 (main 为 `/src/main.js`) 时, 主脚本里的顶层相对 require (如 `require('./core/Core.js')`) 以项目根 (运行时 cwd) 为起点解析, 不以主脚本所在目录为起点; 模块放在 `src/core/` 下仍报 "Cannot find module './core/Core.js'" (宿主现有语义, 本次未改). 选项: A 保持现有语义, 在群回复与文档里说明 "相对 require 以项目根为起点, 或写成 `./src/core/Core.js`" (推荐, 已先行, 不改代码) / B 顶层 require 在项目根找不到时再按主脚本所在目录找一次 (只影响原本会报错的情况) / C 项目运行时把 cwd 改为主脚本所在目录 (会改变 files 等相对路径的含义, 不推荐). 影响 P2.1, P6.3. 改选返工: B 约 1-2 小时 (ScriptRequire 回退 + 单测 + AVD 复测), C 约 1 小时另需排查相对路径兼容.
- Q18 [已决 (2026-11-05, 维护者选: B) -> P4.4] F2 宿主在后台被系统结束后, 切回的日志页是空的 (控制台条目只在内存里, 深色主题下即 "一片黑"; XQ-AT72 用 `am kill` 复现): A 日志页列表上方显示一行说明 "AutoJs6 在后台被系统结束前的日志已无法查看 (日志仅保存在内存中)", 点按或清空日志后隐藏 (推荐, 已先行; 判定为保存状态来自先前进程且当时有条目) / B 把控制台条目持久化到文件, 进程重启后恢复 (需定条数 / 体积上限, 隐私与写盘开销) / C 保持空白页. 影响 P4.3. 改选返工: B 约半天 (可保留 A 的提示作降级), C 约 10 分钟.
- Q19 [已决 (2026-11-05, 维护者选: B) -> P8.4] F20 宿主是否借 Shizuku / Root 精确判断并一键解除受限设置 (shell 身份 `cmd appops get / set org.autojs.autojs6 ACCESS_RESTRICTED_SETTINGS` 能读能解, API 33 与 36.1 都有效): A 本阶段不做, 引导按安装来源旁证判断, 替代入口只说明 ADB 授权 / Shizuku / Root 启用服务 (推荐, 已先行) / B 有 Shizuku 或 Root 时先精确判断, 受限时对话框加 "用 Shizuku / Root 解除". 影响 P8.2. 改选返工: B 约 2-3 小时.
- Q20 [已决 (2026-11-05, 维护者选: 保持现状)] F20 安装来源未知 (packageSource 0 / 1 或读不到, 如 adb 安装 / 覆盖安装) 时也弹引导: A 也弹 (推荐, 已先行; 受限后 adb 覆盖安装保留限制而来源变成 0 / 1; 代价是从未受限的 adb 安装用户在系统页没开服务就返回时每个安装期看到一次) / B 只在来源为本地文件 / 下载文件 (3 / 4) 时弹. 影响 P8.2. 改选返工: B 约 10 分钟.
- Q21 [已决 (2026-11-05, 维护者选: 保持现状)] F20 引导的触发入口: A 凡经 `AccessibilityTool.launchSettings` 打开系统无障碍页都触发, 含脚本 `auto.launchSettings()` 与 `auto.start()` 的系统页回退 (推荐, 已先行) / B 只在宿主界面入口触发. 影响 P8.2. 改选返工: B 约 20 分钟.
- Q22 [已决 (2026-11-05, 维护者选: 保持现状)] F20 受限期按最后更新时间划分, Android 15+ 解锁后侧载更新并不重新受限, 但更新后若服务未开且从系统页返回会再提示一次: A 保持, 每次安装 / 更新后最多一次 (推荐, 已先行; HyperOS 4 / Android 17 更新后是否重新受限未核实) / B Android 15+ 改按首次安装时间划分. 影响 P8.2. 改选返工: B 约 15 分钟.
- Q23 [已决 (2026-11-05, 维护者选: B) -> P3.6] F4 连接请求没有送达 AutoJs6 (ColorOS 拦下宿主进程不在时的广播, 见 P3.1) 时, 3-Stove Agent 是否自动拉起 AutoJs6: A 不自动, 横幅说明原因并指向 "打开 AutoJs6" 按钮, 由用户点 (推荐, 已先行, Stove `ddba9307`; 前台启动 Activity 不受限, 点一下即连上) / B 用户明确点 "连接" 且判为没有送达时, Stove 直接以 Activity 启动 AutoJs6 并带上连接请求, 回到 Stove 即连上 (代价: 宿主不在时每次点连接都会跳到 AutoJs6 界面; 任务台启动时的自动连接仍不跳). 影响: P3.3 (Stove P21). 改选返工: B 约 1 小时 (Stove LauncherActivity, 11 语言文案, 真机复测).
- Q24 已决 (2026-11-05, 维护者选: 新增 P9 并立即发卡片): F21 已启用的 Pinyin 插件在脚本运行中报 "未在插件中心启用" 的归属. 选项: A 新增 P9 并立即发卡片 (推荐) / B 先在群里追问 / C 并入 P5. 影响: 新增 P9.1-P9.3. 本卡 (feedback-680-p9) 的新待决用 Q30-Q34.
- Q30 [已按推荐先行待确认] (feedback-680-p9) 用户自己关闭的插件被脚本调用时的报错文案: A 沿用 6.8.0 的 "未在插件中心启用", 只为插件中心暂时关闭 (挂起) 新增 `error_plugin_is_suspended_in_plugin_center` (推荐, 已先行) / B 另加一条 "插件已在插件中心关闭" 并替换用户关闭时的报错. 影响 P9.2. 改选返工: B 约 15 分钟 (`strings_plugin_enable_state.xml` 11 种语言各加 1 条, `PluginEnableStore.notEnabledMessageId` 换资源, 单测 1 处).
- Q31 [已按推荐先行待确认] (feedback-680-p9) 脚本调用时重连挂起插件的覆盖范围: A 只改通用的 `AidlPluginHost` (Pinyin, Pinyin4j, OpenCC, 3-Macaw Speech, Yolo, MCP Server, Mail, Terminal 等 23 个宿主共用) (推荐, 已先行) / B 另外改 Barcode / OCR / OpenCV / 图片量化等自带插件选择逻辑的宿主. 影响 P9.2, changelog 拟稿. 改选返工: B 约 1-2 小时 (每个宿主的选择失败处各接一次重连, 外加各自的设备回归).
- Q32 [已按推荐先行待确认] (feedback-680-p9) W6: 用户在插件中心手动打开开关时 `PluginCenterFragment.enableAidlPlugin` 先写关闭再探测, 探测随页面关闭而取消时留下关闭: A 只记录 (推荐, 已先行; 只在用户手动操作时发生, 再点一次即可, 不会在脚本运行期间触发) / B 改为探测成功前不写. 影响 P9.2. 改选返工: B 约 30 分钟 + 插件中心开关的设备回归.
- Q33 [已按推荐先行待确认] (feedback-680-p9) 被挂起的插件在脚本调用时仍连不上, 约 2 分钟后才报 "已被插件中心暂时关闭" (发现的绑定超时 60 s + 唤醒后再发现 60 s, 与已启用的插件连不上时相同; 发现读到信息的挂起插件才另做一次实连, 连不上的不再试第三次). 选项: A 保持 (推荐, 已先行; 缩短超时会让冷启动慢的插件误报) / B 挂起的插件不唤醒重试, 约 1 分钟报错 (代价: 被系统结束的插件少一次唤醒, 恢复率下降). 影响 P9.2. 改选返工: B 约 20 分钟 (`recoverFailedDiscoveries` 对挂起的包跳过唤醒, 单测 1 处) + AVD 冻结用例复测.
- Q34 [已按推荐先行待确认] (feedback-680-p9) 已启用的插件在脚本调用时连不上, 按 engine / variant 选择的宿主 (Pinyin, Pinyin4j, OpenCC 等) 报 "缺少插件" (`error_missing_required_plugin_for_module_label`, 6.8.0 起即如此, 不是 F21 的报错, AVD 冻结插件进程 121 s 后出现). 选项: A 只记录, 本卡不改 (推荐, 已先行; 不属于 F21 的范围, 改动影响 23 个宿主的错误文案) / B 信息读不到时改报已有文案 "没有可用的已启用插件" 并附连接错误 (`error_no_available_enabled_plugin_variants_found`, 不加字符串). 影响 P9.2 之外的错误文案. 改选返工: B 约 20 分钟 (`buildSelectionFailure` 一处判断 + 单测) + 1 个 AVD 冻结用例.
- Q25 [已按推荐先行待确认] (feedback-680-p5) 缺插件引导 "本次不再提示" 的范围: A 只对对话框里列出的这些插件生效, 到 AutoJs6 进程重新启动为止 (推荐, 已先行; 其他插件缺失仍会提示) / B 对所有插件生效, 到进程重新启动为止 / C 永久不再提示, 设置里加恢复项. 影响 P5.1. 改选返工: B 约 10 分钟, C 约 1 小时 (设置项, 3 种语言文案, 恢复入口).
- Q26 [已按推荐先行待确认] (feedback-680-p5) T7 推翻点 "失败发生在非主线程且无 Activity 时改为通知 + 控制台可点击链接": 现在前台没有界面时发通知 (需要通知权限, 没有权限时不提示), 没有加控制台可点击链接 (控制台里已有原始报错 "缺少 ... 插件"). 选项: A 只用对话框 + 通知 (推荐, 已先行) / B 再在控制台输出可点击的 "去安装" 链接. 影响 P5.1. 改选返工: B 约 1-2 小时 (可复用 P2.5 的控制台链接).
- Q27 [已按推荐先行待确认] (feedback-680-p5) 引导的上报时机: A 两处上报: 标记缺失插件时若当前线程在运行脚本即上报, 运行以未捕获的失败结束时再按错误链上报; 所以脚本自己 try / catch 了缺插件的错误也会提示 (推荐, 已先行; 宿主内部的可用性探测用 `MissingPluginGuide.quietly` 不提示) / B 只在运行以未捕获的失败结束时上报, 脚本捕获的不提示. 影响 P5.1. 改选返工: B 约 20 分钟. 已知缺口: 在后台线程标记且被脚本捕获的失败只有 mail 补了上报, speech / alarm 的 `missingPlugin()` 未标记, imgui / ai / 3-Stove Agent 未核对.
- Q28 [已按推荐先行待确认] (feedback-680-p5) 文档站 changelog (文档仓库 `32b8985`) 只填了 zh-Hans: 其他 9 种语言补齐之前, `.python/generate_markdown.py` 的 `validate_parity` 与 CI markdown.yml 失败 (文档仓库在本卡之前的 HEAD `392d639` 已因 api/changelog.md 与 JSON 不一致而失败). 选项: A 保持只填 zh-Hans, 9 种语言由维护者同步 (推荐, 已先行; 草稿在共享笔记 `feedback-680-p5-changelog.md`) / B 现在按草稿补齐 10 种语言 / C 不写文档站 changelog 条目. 影响 P5.2. 改选返工: B 约 20 分钟, C 约 10 分钟.
- Q29 [已按推荐先行待确认] (feedback-680-p5) 引导里的插件已安装但在插件中心关闭时, 向导无法预选 (向导只列未安装的插件), 现在打开向导后 toast 说明 "所需插件已安装 (可能被关闭) 或未收录于插件索引, 已按当前配置选择". 选项: A 保持 (推荐, 已先行; 对话框正文已写明 "未安装, 或在插件中心里关闭了") / B 对话框对已安装但关闭的插件把 "去安装" 换成 "去插件中心" 并定位到该插件. 影响 P5.1. 改选返工: B 约 1 小时 (含 3 种语言文案与真机复测).
- Q35 [已按推荐先行待确认] (feedback-680-p8b) P8.4 的自动核实 (从系统无障碍页返回时, 打开无障碍服务管理器时) 是否也用 Root: Shizuku 不可用而 su 可用时, 宿主在后台经 su 执行 `cmd appops get`, Magisk 等 Root 管理器首次可能弹授权提示. 选项: A 也用 Root, Shizuku 优先 (推荐, 已先行; 与卡片 "Shizuku 可用或已 Root 时精确判断" 一致, 未授权时 su 失败即沿用推测) / B 自动核实只用 Shizuku, Root 只在用户点按时使用 (对话框另加 "用 Root 核实" 按钮与 3 份字符串) / C 只在设置 "使用 root 权限自动启用无障碍服务" 打开时用 Root. 影响 P8.4 (`RestrictedSettingsChannels.available`), 文档站 "受限设置" 一节, changelog 草稿. 改选返工: B 约 1 小时, C 约 20 分钟.
- Q36 [已按推荐先行待确认] (feedback-680-p8b) 一键解除后经同一通道写安全设置直接启用服务, 不看设置 "使用 Shizuku 自动启用无障碍服务" / "使用 root 权限自动启用无障碍服务". 选项: A 直接启用 (推荐, 已先行; 点按解除按钮就是要开启服务, 两台 AVD 上点按后 0.1-0.3 s 启用并绑定) / B 经 `AccessibilityTool` 的启用流程, 对应设置关闭时改为打开系统无障碍页, 由用户再点开关. 影响 P8.4 (`RestrictedSettingsChannels.enableService`). 改选返工: B 约 20 分钟.
- Q37 [已按推荐先行待确认] (feedback-680-p8b) 启用失败说明 (`AccessibilityTool.explainFailure`, 打开系统页之前的提示) 仍按安装来源推测是否提及受限设置, 不做精确核实. 选项: A 保持推测 (推荐, 已先行; 精确核实须在后台线程执行, 绑定 Shizuku 用户服务约 2 s, 而从系统页返回时的对话框已精确核实) / B 先异步核实再决定提示内容. 影响 P8.4 (`AccessibilityTool.explainFailure`). 改选返工: B 约 40 分钟.
- Q40 [已按推荐先行待确认] (feedback-680-rw1) P2.6 的回退范围: 只回退顶层脚本的相对 id (`./`, `../`), 裸名 (`require('lodash')`, `require('core/Core')`) 与模块内部的 require 按原有规则解析. 选项: A 只回退顶层相对 id (推荐, 已先行, `0e4e9ff3a4`; 裸名另有内置模块 / node_modules 的查找顺序, 再到主脚本目录找会让同名本地文件意外遮蔽它们) / B 裸名按原有规则找不到时也到主脚本目录下找. 影响 P2.6, 文档站 `api/modules.md`. 改选返工: B 约 1 小时 (ScriptRequire 裸名分支 + 单测 + 文档).
- Q41 [需拍板] (feedback-680-rw1) P4.4 之后, 保存状态来自先前进程但没有可恢复的条目时 (保存的日志被系统清理, 从不含 P4.4 的版本升级后首次切回等), 说明行仍是 P4.3 原文 "AutoJs6 在后台被系统结束前的日志已无法查看 (日志仅保存在内存中)", 括注已不准确. 选项: A 换成去掉括注的新字符串 ("AutoJs6 在后台被系统结束前的日志已无法查看"), values / values-en / values-zh 三份, 其他 8 种语言为维护者待办 (推荐, 未先行) / B 保留原文 (P4.4 条目写的 "没有时沿用原文案", 已实施). 影响 P4.4, `strings_console_persist.xml`, changelog 拟稿备注. 改选返工: A 约 15 分钟 (新字符串 3 个文件, ConsoleView 与 LogActivityStateRestoreDeviceTest 改引用; 旧字符串 11 语言保留或删除).
- Q42 [已按推荐先行待确认] (feedback-680-rw1) P4.4 恢复的条目用负数 id (-n..-1), MCP 与 Node / Bun 桥接的控制台尾随 (从 `latestLogId` 起取 `id > sinceId`) 读不到它们, 只有日志页能看. 选项: A 保持 (推荐, 已先行; 尾随的含义是 "本进程此后的输出", 旧条目混入会被当成新输出) / B 另给读取方式 (如 MCP 读控制台工具加 includeRestored 参数). 影响 P4.4, MCP Server 插件. 改选返工: B 约 2 小时 (宿主接口 + MCP 插件 + 文档).
- Q43 [已按推荐先行待确认] (feedback-680-rw1) P4.4 每次进程启动都恢复保留的条目 (含用户手动结束应用, 设备重启之后), 说明行只在保存状态来自先前进程 (被系统结束后切回) 时显示. 选项: A 保持, 日志页的内容跨启动连续, 清空日志才删除 (推荐, 已先行) / B 只在上次是被系统结束时恢复, 其他情况启动时删除文件 (按 ApplicationExitInfo 判断上次结束原因, API 30 以下判断不了). 影响 P4.4. 改选返工: B 约 1 小时 (启动判断 + 用例 + 真机复测).
- Q44 [已按推荐先行待确认] (feedback-680-rw1) P4.4 只持久化主进程的全局控制台; `:background` 等其他进程的全局控制台, 以及另行创建的全局控制台 (如 JsGridView 的) 不写文件. 选项: A 保持 (推荐, 已先行; 日志页只显示主进程的全局控制台, 多个进程写同一文件还要加锁) / B 每个进程各写一个文件. 影响 P4.4. 改选返工: B 约 1 小时, 但日志页看不到其他进程的条目, 写了也读不出来.
- Q45 [已按推荐先行待确认] (feedback-680-stove) P3.5 / P3.6 进 Stove 哪个版本: 卡片写的是 1.4.0, 但 Stove 1.4.0 已于 2026-11-05 20:18 由 settings-release 发布 (tag `v1.4.0` = `ddba9307`, versionCode 441, 已推送并登记官方索引 `16619ab`). 选项: A 1.4.1 (修订版: 依赖换 AAR 与连接体验改进, 无新脚本 API, 最低宿主不变; changelog 新建 v1.4.1 条目, versionCode 接着提交数) (推荐, 已先行) / B 1.5.0. 影响 P3.5, P3.6, Stove ROADMAP P22, 群回复要点. 改选返工: B 约 10 分钟 (`version.properties`, 10 个 changelog JSON 的版本键, 重新生成文档).

## 附录 C. 证据

报告存 `docs/feedback-680/evidence/`; 每条结论一行: 日期, 条目, 设备或 AVD 与 API, 构建号, 结果与关键数值, 文件名.

- 2026-11-05, P2.1, AVD_API_24 (API 24), 5835 (修复前), FAIL: 缺 packageName 的项目 run_project 弹 "无效的项目", 截断 zip 解压失败扩展无回执, `p2.1-AVD_API_24-968e9f18-6640-2026-11-05.md`
- 2026-11-05, P2.1, AVD_API_24 (API 24) + 968e9f18 (Android 15), 6640, PASS: 缺 packageName + main `/src/main.js` 的项目运行并 require `./core/Core.js`, 解压失败回执到扩展; ProjectLauncherInstrumentationTest 4 / 4 (AVD_API_29, 968e9f18), `p2.1-AVD_API_24-968e9f18-6640-2026-11-05.md`
- 2026-11-05, P2.2, JVM, 6640, PASS: EditorTextSnapshotRequestTest 7 / 7 (插件延迟 1 s 保存到新文本, 3 s 在 2 s 时取消并提示, 迟到回复更新缓存; 原生引擎同步路径不变), `p2.2-JVM-6640-2026-11-05.md`
- 2026-11-05, P2.3, AVD_API_29 (API 29) + 968e9f18 (Android 15), 6640, PASS: 运行中保存的源文件内容与 mtime 保留, 脚本输出写回, 外部改动文件跳过并报告 (instrumentation 1 / 1, PolicyTest 5 / 5); 968e9f18 Node.js 实跑 PASS, `p2.3-968e9f18-AVD_API_29-6640-2026-11-05.md`
- 2026-11-05, P2.4, AVD_API_24 (API 24), 5835 (修复前), FAIL: 原生编辑器 2 / 2 轮点按不弹键盘 (含退出再进), Ace 2 / 2 PASS, `p2.4-AVD_API_24-29-35_16K-6640-2026-11-05.md`
- 2026-11-05, P2.4, AVD_API_24 / AVD_API_29 / AVD_API_35_16K (API 24 / 29 / 35), 6640, PASS: 原生与 Ace 各 2 轮 (含退出再进) 点按均弹出键盘, `p2.4-AVD_API_24-29-35_16K-6640-2026-11-05.md`
- 2026-11-05, P2.5, AVD_API_29 (API 29, en) + 968e9f18 (Android 15, zh), 6640, PASS: 留存脚本触发 "runtime 未被回收" 告警, 文本含 "设置 > 开发者 > 开发者选项 > 内存诊断", 链接用例 2 / 2, AVD_API_29 点击打开内存诊断页 (968e9f18 锁屏未点), `p2.5-AVD_API_29-968e9f18-6640-2026-11-05.md`
- 2026-11-05, P2.6, AVD_API_29 (API 29), 6640, PASS: 本地项目运行与 VS Code run_project 各 3 例 (模块只在 `src/core/` -> 回退到主脚本目录, 两处都有 -> 取项目根, 两处都无 -> 错误列出两个目录), require 4 个测试类 30 / 30, P2.1 回归 PASS, `p2.6-AVD_API_29-6640-2026-11-05.md`
- 2026-11-05, P7.1, AVD_API_37.1_16K (API 37), 5352 (6.8.0) + 6640 (修复前), FAIL: H1-H4 四个嫌疑都复现; H1 每次都回弹且无任何提示 (后台线程 `addObserver` 抛 IllegalStateException 被吞, 之后同一界面的权限申请都无声无息), 最可能对应反馈, `p7-reproduce.md`
- 2026-11-05, P7.3, AVD_API_37.1_16K (API 37), 6640 (d9c5ece628), PASS: normal / h1 / h1-fixed / h2 / h3 / h4 / perm-item / flip 8 / 8, 0 次开关切换失败, 0 次未捕获异常; 单元测试 16 例 0 失败, `p7-verify.md`
- 2026-11-05, P7.3, G8441 BH900ASK9E (Android 9), 6640 (d9c5ece628), PASS: normal / h2 / h3 / flip 4 / 4, 测完装回 5935 (md5 与备份一致), `p7-verify.md`
- 2026-11-05, P4.1, XQ-AT72 QV710AF65F (API 31), 6640 (修复前), 复现: 编辑器未保存草稿 258032 字符时保存状态 527892 字节, 切后台即 TransactionTooLargeException 崩溃 (250032 字符 511752 字节正常); 宿主被 `am kill` 后切回日志页为空 (#212121, 均值 33.0 / 标准差 0.0), 编辑器草稿完整; 常驻开 / 关自然后台 30 分钟与 21 次内存压力都未被系统结束 (adj 700), 缩略图变黑未复现 (无 vivo 设备), `p4.1-XQ-AT72-6640-2026-11-05.md`
- 2026-11-05, P4.2, AVD_API_33 (API 33) + XQ-AT72 QV710AF65F (API 31), 6640, PASS: EditorRecreationDeviceTest 6 / 6 (保存状态 11792-44460 字节, 草稿文件路径约 12 KB), LogActivityStateRestoreDeviceTest 4 / 4; 不保留活动往返日志页 300 行完整停在最新条目, `p4.2-XQ-AT72-AVD_API_33-6640-2026-11-05.md`
- 2026-11-05, P4.3, XQ-AT72 QV710AF65F (API 31) + AVD_API_33 (API 33), 6640, PASS: 草稿阈值 256 K -> 16 K 字符, 258030 字符草稿保存状态 11936 字节无崩溃 (AVD 262143 字符 536296 -> 12260 字节); 进程结束后日志页显示 "先前日志已无法查看" 说明 (Q18 A 已先行), `p4.3-XQ-AT72-AVD_API_33-6640-2026-11-05.md`
- 2026-11-05, P4.4, XQ-AT72 QV710AF65F (API 31) + AVD_API_29 (API 29), 6640, PASS: ConsoleEntryStoreTest 13 / 13; 10000 行 console.log 8 轮中位数 4220 -> 4265 ms (+1%, 在逐轮波动内), 之后保存文件 74106 字节 (2000 条); 日志页 300 行后 `am kill`, 被杀前文件 84130 字节, 切回 0.31 s, 可见被杀前的条目 (原时间戳) 与 "已恢复" 说明, 0 崩溃 / ANR; 全局清空后文件删除; LogActivityStateRestoreDeviceTest 4 / 4 + EditorRecreationDeviceTest 6 / 6 (AVD_API_29), `p4.4-XQ-AT72-6640-2026-11-05.md`
- 2026-11-05, P8.1, AVD_API_33 (API 33) + AVD_API_36.1_16K (API 36), 5282 (6.8.0) + 6640 (修复前), 复现: 经 "文件" 应用侧载 packageSource 3; API 33 appop deny, 条目外观正常但点开被拦, shell 解锁后再侧载又变 deny; API 36 appop default, 条目变灰 "Controlled by Restricted Setting" (与 F20 截图一致), 菜单 "Allow restricted settings" 解锁后侧载更新仍为 allow; 受限时写安全设置两台都能启用服务; 宿主读 appop / ECM 状态都抛 SecurityException, 只能读 packageSource 与 lastUpdateTime, `p8-reproduce.md`
- 2026-11-05, P8.3, AVD_API_33 (API 33), 6640 (c5f54df7f0), PASS: R1-R6 / R8 / R9 8 / 8 (侧载后 appop deny, 从系统页返回弹出引导, "去应用信息" 直达应用信息页, 同一受限期不重复, shell 解锁后开关可开, 新受限期再弹, appop deny 下 WRITE_SECURE_SETTINGS + `auto.start()` 启用并绑定); R7 解锁后侧载更新重新受限 (appop deny), `p8-verify.md`
- 2026-11-05, P8.3, AVD_API_36.1_16K (API 36), 6640 (c5f54df7f0), PASS: R1-R6 / R8 / R9 8 / 8 (appop default + ECM, 经菜单 "Allow restricted settings" 解锁, appop default 下 WRITE_SECURE_SETTINGS 绕过); R7 解锁后侧载更新不重新受限 (appop allow), `p8-verify.md`
- 2026-11-05, P8.4, AVD_API_33 (API 33), 6640, PASS: 9 / 9 (B1-B2 无 Shizuku 时 2.3 s 弹出 P8 对话框且无解除按钮; U1-U3 Shizuku (shell) 下侧载后 appop deny, 2.1 s 弹出带 "用 Shizuku 解除" 的对话框, 点按后 0.1 s 服务启用并绑定, 前台仍为 AutoJs6; U4 `adb install -r` 后 packageSource 0, appop allow, 不弹; R1-R3 Shizuku 以 root 运行同样 PASS, 0.2 s), `p8.4-AVD_API_33-36.1_16K-6640-2026-11-05.md`
- 2026-11-05, P8.4, AVD_API_36.1_16K (API 36), 6640, PASS: 9 / 9 (B 轮同上; U 轮 appop ignore, 2.1 s 弹出, 点按后 0.3 s 启用并绑定; U4 packageSource 1 不弹; R 轮 0.2 s); 第一次运行 B2 因宿主在系统页期间被内存不足结束 (WebView 渲染进程被 LMK 结束, 宿主 signal 9) 未弹, 属环境问题, `p8.4-AVD_API_33-36.1_16K-6640-2026-11-05.md`
- 2026-11-05, P1.1, Redmi 22120RN86C bek749scrwv4wo8h (API 33), 6640, PASS: 正常网络从主源刷新 official 80 + third-party 5 项; 屏蔽 raw.githubusercontent.com (debug 钩子改写到不可路由地址) 10.04 s 超时后回退 cdn.jsdelivr.net 1 次成功; 断网时插件中心 toast 与向导都写明每个域名的错误 (UnknownHostException), 有缓存时保留 80 + 5 项; 相关 JVM 单测 274 例 0 失败 (PluginIndexMirrorSessionTest 6 / 6), `p1-22120RN86C-6640-2026-11-05.md`
- 2026-11-05, P1.2, Redmi 22120RN86C bek749scrwv4wo8h (API 33), 6640, PASS: 中途断开的下载自动重试 2 次 (间隔 2.1 s / 5.1 s), 插件中心失败框与向导汇总都显示异常, 域名, HTTP 状态 200, 已下载 676 kB / 1.69 MB 与重试次数; "复制下载链接" / "用浏览器下载" (浏览器取到完整的 1690628 B) / "用系统下载管理器下载" (完成后回到安装流程, 由 3-Setup Installer 装好) 各走通一次, `p1-22120RN86C-6640-2026-11-05.md`
- 2026-11-05, P1.3, Redmi 22120RN86C bek749scrwv4wo8h (API 33), 6640, PASS: 截断包 (1000000 / 1690628 B) 报大小与索引不符, 非 APK 文件与另签的同包名包报 "安装包检查未通过" 并写明 "未开始安装.", 三种都未进入安装器; 正常包经宿主安装框装好 (lastUpdateTime 19:41:00 -> 19:50:40); PluginPackageVerifierTest 7 / 7, InstallFailureReasonsTest 3 / 3 (安装阶段失败原因只有单测), `p1-22120RN86C-6640-2026-11-05.md`
- 2026-11-05, P1.4, Redmi 22120RN86C bek749scrwv4wo8h (API 33), 6640, PASS (F12) / 只有代码 (F16): 向导每个插件下有一句简介; F16 显示规则已实现 (Q14 A 已先行), 测试机上没有未收录的旧版 SDK 插件, 未实测, `p1-22120RN86C-6640-2026-11-05.md`
- 2026-11-05, P3.1, OPD2413 63751f63 (Android 15, ColorOS 15), 6640 + Stove 1.3.0 (437), 复现: 宿主后台运行时连上; 宿主被杀 / 强行停止时连接广播被 ColorOS 拦下 (`OplusAppStartupManager` prevent start / `filterBlackList`), 宿主日志 0 行, 15 s 超时; 两个应用都开 "自动启动" + "关联启动" 仍被拦 (待机分组 10 -> 5); "打开 AutoJs6" 与宿主 -> 插件按需绑定 (插件强行停止, 宿主前台 / 后台) 均连上; 信任 / 启用 / 后台权限已排除, `p3.1-OPD2413-6640-2026-11-05.md`
- 2026-11-05, P3.2, OPD2413 63751f63 (Android 15), 6640, PASS: 插件停用时宿主日志 `Plugin attach request not completed: DISABLED`, `ai.agent.status()` errorCode=PLUGIN_UNAVAILABLE reason=DISABLED, Stove 1.3.0 / 1.4.0 均不报错, `p3.3-OPD2413-6640-2026-11-05.md`
- 2026-11-05, P3.3, OPD2413 63751f63 (Android 15), 6640 / 5935 + Stove 438 / 441, PASS: 停用横幅显示原因 (DISABLED) 与下一步; 请求没有送达时 4 s 内提示并指向 "打开 AutoJs6" (441); 旧宿主 5935 后台运行时连上, 被杀后 15 s 通用超时; 未信任对官方签名不可达 (单测覆盖), `p3.3-OPD2413-6640-2026-11-05.md`
- 2026-11-05, P3.5, JVM, 宿主 `c8f814c5de` + Stove 1.4.1 (443, `356860ab`), PASS: three-stove-agent-api.aar 37228 -> 37602 B (javap 只多出 ATTACH_RESULT_ANSWERED / ATTACH_REPLY_ACCEPTED / META_ATTACH_REPLY 与 7 个 UNAVAILABLE_REASON_* / UNAVAILABLE_REASONS), 宿主与 Stove 11 项常量取值一致, Stove `AttachReply` 改引用 AAR 常量, JVM 单测 726 例 0 失败 (AttachReplyTest 7 / 7), `p3.5-three-stove-agent-api-c8f814c5de-2026-11-05.md`
- 2026-11-05, P3.6, OPD2413 63751f63 (Android 15, ColorOS 15), 6640 + Stove 1.4.1 (443), PASS: 宿主进程不在时点 "连接" 0.3 s (首轮 0.1 s) 切到 AutoJs6 MainActivity 并连上; 宿主在后台时点 "连接" 观察 11 s 不跳转并连上; 自动连接两种情况都不跳转 (进程不在时仍被 `OplusAppStartupManager` 拦下, 显示 not_reached 横幅); 两个应用 bucket=10 / idleWhitelist=False (自启动 / 关联启动关闭, 未改动), 测后装回 5935 / Stove 438 (md5 一致), `p3.6-OPD2413-6640-2026-11-05.md`
- 2026-11-05, P9.1, AVD_API_33 (API 33), 6640 (修复前), 复现: W1 插件中心发现期间插件进程被结束 (force-stop 26-37 次) 即挂起 (false / true), 之后脚本调用 pinyin.simple 报未启用, 重开插件中心恢复, 4 / 4; W5 setEnabled 后 0 ms / 50 ms 结束宿主丢失 2 / 3, 1 / 2, 300 ms 0 / 3, 不结束 0 / 3; W2 插件中心打开时覆盖安装 0 / 5 未复现, `p9.1-AVD_API_33-6640-2026-11-05.md`
- 2026-11-05, P5.1 / P5.3, Redmi 22120RN86C bek749scrwv4wo8h (API 33), 6640, PASS: 未装 OpenCV 时未捕获的 images.findColor 弹 1 个 "需要安装插件" 对话框, "去安装" 打开向导且 OpenCV 预选; 同一次运行 3 次 findColor + 1 次 mail.connect (均被捕获) 只弹 1 个对话框并列出 OpenCV 与 3-Stamp Mail; "本次不再提示" 后再运行 0 个对话框; 宿主在后台时发通知, 0 个对话框; 插件中心菜单与向导选项都打开文档页; 旧 SDK 插件标签 (Q14) 本机无样本, 未覆盖, `p5-22120RN86C-6640-2026-11-05.md`
- 2026-11-05, P5.2, 文档仓库本地生成预览, `32b8985`, PASS: `api/upgradeTo68.md` 生成, 187 个站内链接 0 个失效 (无单独报告)
- 2026-11-05, P9.2, AVD_API_33 (API 33), 6640 (修复后, 首版 + 跟进版), PASS: W1 发现期间结束插件进程而挂起后, 下一次 pinyin.simple 调用 1.0-2.8 s 恢复启用 5 / 5 (日志 `select: ... was suspended by Plugin Center and answers again, switched back on`, 未挂起的轮次 SKIP); 调用期间 SIGSTOP 冻结插件时约 121 s 报挂起文案 2 / 2, 状态保持 false / true, 重开插件中心恢复; W5 0 ms 3 / 3, 50 ms 2 / 2 保留; W2 覆盖安装 3 / 3 保持; 首版冻结用例暴露挂起插件连不上时报 "缺少插件" 且多试两次 (已在跟进版修复), 已启用插件连不上仍报 "缺少插件" (Q34), `p9.2-AVD_API_33-6640-2026-11-05.md`

## 附录 D. 文件地图 (J = `app/src/main/java/org/autojs/autojs`)

- 插件中心: `J/core/plugin/center/PluginIndexRepository.kt`, `PluginInstaller.kt`, `PluginInstallWizardLoader.kt`, `PluginInstallWizardDialog.kt`, `PluginInstallWizardInstaller.kt`; `J/core/plugin/installer/PackageInstallRouter.kt`; 文案 `text_unavailable`.
- VS Code 项目: `J/pluginclient/DevPluginService.kt`, `DevPluginResponseHandler.java`, `JsonSocket.java`; `J/project/ProjectLauncher.java`, `ProjectConfig.java`; 扩展仓库 `AutoJs6-VSCode-Extension` (`src/device.ts:941-942`, `src/extension.ts:1225`).
- 编辑器: `J/ui/edit/EditorView.kt`, `EditActivity.kt`, `editor/service/EditorFileService.kt`, `EditorDraftService.kt`, `editor/engine/AceScriptEditorEngine.kt`, `NativeCodeEditorEngine.kt`, `RunScriptTextProvider.kt`, `J/ui/edit/keyboard/FunctionsKeyboardHelper.java`; Node 写回 `J/engine/NodeJsPluginWorkspaceArchiveTransport.kt`.
- 内存诊断: `J/runtime/memory/MemoryDiagnostics.kt`, `MemoryDiagnosticsCore.kt`, `ConsoleView.kt`, `res/xml/fragment_developer_options.xml`.
- 日志页与主题: `LogActivity`, `res/values/styles.xml`.
- 顶层相对 require 回退 (P2.6): `J/runtime/api/modules/bootstrap/require/ScriptRequire.kt` (`Host.mainDirectory`, 回退与错误消息), `J/runtime/ScriptRuntime.kt` (主脚本目录); 复测脚本 `tools/feedback-680/p2_6_require_fallback_check.py` (复用 `devplugin_project_run.py`); 文档站 `api/modules.md`.
- 控制台条目持久化 (P4.4): `J/core/console/ConsoleEntryStore.kt` (文件格式, 上限, 批量写), `GlobalConsole.kt` (`attachEntryStore`, 恢复与清空), `ConsoleImpl.kt` (`restoredEntryCount`, `onLogRestored`), `ConsoleView.kt` (说明行文字), `J/AbstractAutoJs.kt` (主进程挂接); 文案 `res/values*/strings_console_persist.xml`; 复测脚本 `tools/feedback-680/p4_recreation_check.py` (`--expect-restored`), `p4_4_console_throughput.py`.
- 缺插件提示: `J/core/opencv/OpenCVHelper.java`, `J/core/plugin/opencv/OpenCvPluginHost.kt`, `J/engine/module/PluginModuleScriptProvider.kt`, `J/core/plugin/scriptmodule/ScriptModulePluginMessages.kt`.
- 服务端模式 (P7): `J/app/tool/JsonSocketServerTool.kt`, `AbstractJsonSocketTool.kt`; `J/ui/main/drawer/DrawerFragment.kt` (服务端模式条目), `DrawerMenuToggleableItem.kt`, `SocketItemHelper.kt`; `J/pluginclient/DevPluginService.kt` (`enableLocalServer`, `Port.AJ_SERVER` = 7347), `JsonSocketServer.kt`, `DevPluginDiscovery.kt`, `RemoteServerStarter.kt`; `J/permission/LocalNetworkPermission.kt`; `J/ui/devplugin/ServerModeManagerDialog.kt`; 证据 `docs/feedback-680/evidence/p7-reproduce.md`, `p7-verify.md`.
- 无障碍受限设置 (P8): `J/core/accessibility/control/RestrictedSettings.kt` (判断), `J/ui/accessibility/A11yRestrictedSettingsGuide.kt` (对话框与触发), `A11yServiceManagerDialog.kt` (状态行); `J/core/accessibility/AccessibilityTool.kt` (`launchSettings` 布防, `explainFailure`), `diagnostics/A11yServiceDiagnostics.kt`; `J/AbstractAutoJs.kt` (`onActivityResumed`); `MiscStateKeys.A11Y_RESTRICTED_SETTINGS_GUIDE_PERIOD`; 文案 `res/values*/strings_a11y_restricted_settings.xml`; 复测脚本 `tools/feedback-680/p8_restricted_settings_check.py`; 文档站 `api/automator.md` (受限设置); 证据 `docs/feedback-680/evidence/p8-reproduce.md`, `p8-verify.md`.
- 精确判断与一键解除 (P8.4): `RestrictedSettings.kt` (appop 输出解析 `parseOpState`, 判定 `isRestricted`, `probe` / `unlock`), `J/core/accessibility/control/RestrictedSettingsChannels.kt` (Shizuku / Root 通道, 解除后经 `SettingsStoreStartStrategy` 启用服务), `A11yRestrictedSettingsGuide.kt` (`probeAsync`, 核实后的对话框与解除按钮), `A11yServiceManagerDialog.kt` / `A11yServiceDiagnostics.kt` (状态行 "经 ... 核实"); 单元测试 `app/src/test/.../control/RestrictedSettingsTest.kt`; 复测脚本 `tools/feedback-680/p8_4_unlock_check.py`; 证据 `docs/feedback-680/evidence/p8.4-*.md`.
- 插件启用状态 (P9): `J/core/plugin/center/PluginEnableStore.kt` (读写, 挂起与恢复), `PluginEnableSuspension.kt` (判定), `PluginCenterViewModel.kt` (条目构建时的策略写关与挂起 / 恢复), `PluginCenterFragment.kt` (开关与探测), `PluginTrustManager.kt`, `PluginLocalNetworkPermission.kt`; 脚本路径 `J/core/plugin/AidlPluginHost.kt` (`selectFrom`, `buildSelectionFailure`, P9.2 `reconnectSuspended` / `reachSuspended`), `PluginAutoWake.kt`; Pinyin `J/core/plugin/text/PinyinPluginHost.kt`; 存储 `J/core/pref/store/SharedPreferencesStore.kt` (`edit(commit)`); 文案 `res/values*/strings_plugin_enable_state.xml`; 单测 `PluginEnableSuspensionTest.kt`, `PluginEnableStoreWriteTest.kt`; 设备脚本 `tools/feedback-680/p9_enable_state_repro.py`; 插件仓库 `AutoJs6-Plugin-Pinyin`.
- Stove: 宿主 `ThreeStoveAgentAttachRequestReceiver.kt`, `ThreeStoveAgentPluginHost.kt`, `PluginToolRegistry.kt`, `NodeBridgePluginToolsBridge.kt`; 插件仓库 `AutoJs6-Plugin-Three-Stove-Agent` (`LauncherActivity.kt:214-243`, `ThreeStoveAgentPluginInfo.kt:56`, `values-zh/strings.xml:128, 142-143`, `ROADMAP.md`).
- Macaw (只读, 转出): `AutoJs6-Plugin-Three-Macaw-Speech` (`ResidentWake.kt`, `ResidentWakeService.kt`, `SessionTable.kt`, `ThreeMacawSpeechService.kt`, `ROADMAP.md` D30 / D39 / P10).
- 文档站: `AutoJs6-Documentation/api/plugins.md`, `api/bundledLibraries.md`, `api/image.md`, `api/pinyin4j.md`.
- 共享笔记目录: `C:/Users/wu2du/AppData/Local/Claude-Data/claude_pzs8sxrjxfjjc/side-session-notes/local_e8c63a4e-01dd-4698-9a9f-b6a08612c1c5/`.
