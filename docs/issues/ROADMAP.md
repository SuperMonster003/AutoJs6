# GitHub issue 处理路线图 (issues): #594 打包应用前台服务权限, #596 launchConfig 反向别名

更新日期: 2026-11-15 (2026-11-12 立项: 两轮选择题, Q1-Q5 拍板为 D1-D5; 15:27 Q6 / Q7 拍板为 D6 / D7, 新增 P5 / P6; 17:21 P5 / P6 完成, 新增待决 Q9-Q11 (issues-q6q7); 17:40 Q9-Q11 拍板为 D9-D11, 新增 P8 (issues-q9q11); 2026-11-13 00:53 P8 完成, 新增待决 Q12-Q15 (issues-q9q11); 08:10 Q12-Q15 拍板 (Q12 / Q13 / Q15 记为 D13-D15, Q14 保持现状), 新增 P9 (issues-q9q11); 09:30 P9 完成, 新增待决 Q16 / Q17 (issues-q9q11); 2026-11-15 第二期 P12 完成 (issues-598): Q31 / Q33 记为 D16 / D17, Q16 / Q17 拍板为 D18 / D19 (待 P15), 新增待决 Q40; P10 (#597) 与 P11 (#600) 完成 (issues-remote), 新增 T33-T38 与待决 Q34)

本文是 GitHub issue #594 "打包应用自定义 permissions 后开启前台服务即崩溃" 与 issue #596 "launchConfig 反向别名每保存一次翻转一次" 的可执行状态表. 它记录立项时在代码里核实的事实 (第 1 节), 维护者 2026-11-12 经两轮选择题确认的 5 项决策 (第 2 节), 派生技术决策 (第 3 节), 红线 (第 4 节), 阶段任务 (第 5 节) 与附录 (决策记录, 证据, 待决事项, 文件地图). 主题名 `issues` 之后可以继续接收新的 GitHub issue: 新 issue 在第 1 节加一小节, 在第 5 节加一个阶段, 不另起文件.

核心目标一句话: 打包应用无论 `project.json` 的 `permissions` 怎么写, 开启 "前台服务" 都不会崩溃; `launchConfig` 的反向别名 (`hideLogs` 等) 读取, 保存, 再读取后键名与取值都不变; `project.json` 的全部字段有一页完整的参考文档; 以上由仓库内的测试与可复用的真机脚本证明.

使用方式:

1. 每次会话开始时, 从第 5 节选取未完成条目, 按阶段顺序推进; 条目完成后勾选 `[x]` 并追加证据 (提交 hash / 测试类名与用例数 / 设备型号与 API / 关键数值).
2. 第 2 节固定决策不再重新讨论; 第 3 节派生决策可在标注的推翻点之前推翻 (推翻时在附录 A 记一行理由); 附录 C 待决事项由调度会话用选择题请维护者拍板, 结果回填第 2 节或第 3 节.
3. 工程约定以仓库 `AGENTS.md` 与 `../COMMON_AGENTS.md` 为准 (ASCII 标点, 共享工作区, 宿主只本地提交不推送). 真机规则见 `../.claude/rules/device-testing.md`: 手机上需要人工确认的对话框由维护者操作; 多步验证写成仓库内可复用脚本, 输出只保留通过 / 失败与关键数值.
4. 多语言文案一次写全 (`../.claude/rules/all-languages.md`): 字符串 11 个 values 目录, changelog 10 种语言, 翻译不留给维护者.

---

## 0. 阶段总览

| 阶段 | 目标 | 完成条件 | 仓库 | 预计会话数 |
| --- | --- | --- | --- | --- |
| P1 issue #596 反向别名往返 | 5 个反向别名经 "读取 -> 写回 -> 读取" 后键名与取值不变, 正向别名与规范键不受影响 | P1.1-P1.3 勾选, 往返测试修前红修后绿 | 宿主 | 与 P2 / P4 同一会话 |
| P2 issue #594 前台服务权限 | 打包时始终保留前台服务 2 项权限, 打包页 2 个复选框锁定, 缺权限时开启前台服务不崩溃, 其余同类入口有审计表 | P2.1-P2.5 勾选, XQ-AT72 (API 31) 修前 FAIL 修后 PASS, API 34+ 一次验证 | 宿主 (含 `plugins/apk-builder-template`) | 同上 |
| P3 project.json 参考页 | 文档站新增一页, 覆盖 `project.json` 全部字段与别名 (约 36 个键) | P3.1-P3.4 勾选, 字段数与源码对账一致, 生成检查通过 | 文档站, 离线文档插件 | 1 (可与 P1 / P2 并行; P3.4 依赖 P1 + P2) |
| P4 收口 | 6.8.1 changelog 两条 (10 语言), 两条 issue 回复草稿, 回归与回填 | P4.1-P4.3 勾选, 本地提交 | 宿主 | 与 P1 / P2 同一会话 |
| P5 打包应用读取 `useFeatures` (D6) | 打包应用像在 AutoJs6 内运行项目一样按 `useFeatures` 启用特性 (`continuation`); 文档与 changelog 写明 6.8.1 起读取 | P5.1-P5.4 勾选, XQ-AT72 修前 FAIL 修后 PASS, AutoJs6 内对照 PASS, T7 两种组合实测, changelog 10 语言, 文档站与离线文档同步 | 宿主 (含 `plugins/apk-builder-template` 的 Runtime Kit), 文档站, 离线文档插件 | 1 (issues-q6q7, 与 P6 同一会话) |
| P6 正则兜底补齐 `launchConfig` 别名 (D7) | 正则兜底补齐 10 个 `launchConfig` 别名模式 (其中 2 个反向), 同一输入经兜底与 Gson 读取的结果一致; 其他段只审计 | P6.1-P6.3 勾选, 新增用例修前红修后绿, 原 48 例结果与输出不变 | 宿主 | 同上 |
| P7 Q8 其余缺权限入口 (D8) | B.3 中归入 Q8 的 5 个入口: Python 长时运行, Node 网页媒体, Node 录音, 截图在启动前台服务前查清单, 缺权限时以写明权限名的错误结束, 进程不崩溃; 开机运行缺 `RECEIVE_BOOT_COMPLETED` 时按维护者选定的方式提示 | P7.1-P7.5 勾选, 单测与设备测试, 临时 AVD (API 35) 与 XQ-AT72 (API 31) 实测, changelog 10 语言, 文档站与离线文档同步 | 宿主, 文档站, 离线文档插件 | 1 (issues-q8) |
| P8 正则兜底补齐顶层别名与 `build` 规范键, 匹配前剔除三段 (D9 / D10 / D11) | 正则兜底识别顶层缺的 18 个别名 (其中 5 个通用词只认顶层键) 与 `build` 段的规范键 `id`, `number`, `time` (只在 `build` / `buildInfo` 段内), 匹配前剔除 `node`, `bun`, `agent` 三段; 同一输入经兜底与 Gson 读取的结果一致 | P8.1-P8.4 勾选, 新增用例修前红修后绿, 原 124 例与 (c) (d) 输出不变, 约 1 MB 输入的耗时, changelog 10 语言, 文档站与离线文档同步 | 宿主, 文档站, 离线文档插件 | 1 (issues-q9q11; 2026-11-13 完成) |
| P9 正则兜底保留段名原写法, 还原转义, 接受单引号 (D13 / D14 / D15) | 兜底读取用 `launch` / `buildInfo` 等写的段, 保存时保留原写法; 兜底读出的字符串与列表项按 JSON 规则反转义; 扫描器把单引号当作字符串, 兜底也接受单引号写的键与值; 同一输入经兜底与 Gson 读取与写回的结果一致 | P9.1-P9.4 勾选, 新增用例修前红修后绿, 原 177 例中只有写明原因的用例改变预期, (c) (d) 输出不变, 约 1 MB 输入的耗时, changelog 10 语言, 文档站与离线文档同步 | 宿主, 文档站, 离线文档插件 | 1 (issues-q9q11, 续 P8; 2026-11-13 完成) |
| P10 issue #597 协议 run 的脚本结束后误报 "runtime 未被回收" (第二期) | 经开发协议 v1 `run` / `rerun` 运行的脚本结束 (正常, 抛异常, 被停止) 后不再被强引用, 不再出现未回收警告; 运行中按 id `stop` 与同一 id 重复 `run` 的行为不变 | P10.1-P10.4 勾选, `tools/issue597` 修前按预期报警修后 0 条, 内存门禁 S17 修前红修后绿, JVM 单测, `StaticReferenceGuardTest`, changelog 10 语言, 回复草稿 | 宿主 | 1 (issues-remote, 与 P11 同一会话) |
| P11 issue #600 服务端模式切换网络后重新注册 mDNS 并刷新面板地址 (第二期) | 服务端运行期间跟随默认网络变化重新注册 `_autojs6._tcp`, "服务端模式" 面板与抽屉的监听地址随之刷新; 停止服务端或关闭 "局域网发现" 时注销回调与注册; 无网络, 只有移动数据, 连续切换都不崩溃, 不重复注册, 不残留回调 | P11.1-P11.4 勾选, 真机切换两次 Wi-Fi 后电脑端按 mDNS 发现新地址, 面板显示新地址, JVM 单测, changelog 10 语言, 回复草稿 | 宿主 | 同上 |
| P12 issue #598 与 PR #599: project.json 旧键与手动 "改用规范键名" (第二期) | 内置样例改用规范键, 去掉不起作用的 "稳定模式" 复选框与注释掉的代码 (采纳 PR #599 并署名, D17); 保存与打包仍保留用户写的键名 (D3 / D13 不变), 项目配置页新增手动 "改用规范键名" (D16) | P12.1-P12.4 勾选, 往返测试 u 组与页面 / 打包设备测试通过, 文档站一节, changelog 10 语言 (宿主与文档站), README 贡献表计入 PR #599, 回复草稿 4 份 | 宿主, 文档站, 离线文档插件 | 1 (issues-598) |
| P13 较早条目的调查与回复草稿 (第二期, 只读调查) | 宿主 #581, #574, #566 / #568, #580 / #422, #592, #588, MCP Server #1, VSCode 扩展 #37, 文档站 #14 逐条给出结论, 证据与回复草稿; 要改代码的登记待决, 本阶段不改产品代码 | P13.1-P13.6 勾选, 调研笔记 research-02 写成, 11 份回复草稿, 待决 Q46-Q51 登记 | 只读宿主与关联仓库, 本文; 设备: 临时 AVD (API 33) | 1 (issues-triage, 2026-11-15 完成) |
| P14 issue #575 RapidOCR JNI 结果转换的局部引用 (第二期) | 核实两个 Rapid OCR 插件 (v3 / v6) 结果转换在各 Android 版本上的局部引用影响, 修复 (已在插件 1.0.4 修复, 本期只核实与取证), 审计其他 OCR 插件, 回复草稿 | P14.1-P14.5 勾选, API 24 修前第 36 块溢出 / 修后 20000 块不溢出, 修前修后结果一致, 端到端 180 块, 附录 B.12 | 插件 `AutoJs6-Plugin-Rapid-OCR-PP-OCRv3` / `-v6` (本期无代码改动) | 1 (issues-rapidocr; 2026-11-15 完成) |
| P15 正则兜底按反转义后的名称比较键名与段名, 接受未加引号的键, 值与段名 (第二期拍板, 第三期落实; D18 / D19) | 兜底 (project.json 无法解析且 repairJson 也修不好时才走) 改由扫描器一趟找出全部键, 按反转义并清洗后的名称查找键与段; 未加引号的键, 字符串值与段名按 Gson 宽松模式的字面量规则读取; 用转义写或未加引号的 node / bun / agent 段照样剔除 | P15.1-P15.4 勾选, 新增 n / o 两组 21 例修前红修后绿, 原 321 例 (含 u 组 99 例) 与 (c) (d) 输出不变, 约 1 MB 输入的耗时, changelog 10 语言 (宿主与文档站), 文档站与离线文档同步 | 宿主, 文档站, 离线文档插件; 设备 bek749scrwv4wo8h | 1 (issues-fallback, 2026-11-26 完成) |
| P16 3-Stone AI #1 在线服务自定义请求头的设计 (第二期, 只读调研) | 核实 OpenCode Go 的会话头要求与其他网关的同类需求, 读清插件现状, 写出设计与 10 项选择题, 起草 issue 回复; 实现交 3-stone 主题新一期 | P16.1-P16.4 勾选, 设计笔记 research-03 写成, 待决 Q65-Q74 登记 | 只读 `../AutoJs6-Plugin-Three-Stone-AI`, 本文 | 1 (issues-stone-headers, 2026-11-15 完成) |
| P18 回复草稿补齐与拍板落实 (第三期) | 重写丢失的 #594 / #596 回复草稿, #597 草稿补 realysy 的复现, 新写 3-Stove Agent #1 草稿; 落实 Q49 A (文档站 "前台服务启动超时" 一节, #592) 与 Q47 A (#581 防回归用例); 按 2026-11-26 的拍板核对已有草稿, 建立草稿索引; 拍板结果写回附录 C | P18.1-P18.8 勾选, `SelectorMapParserTest` 10 例通过, 文档站与离线文档检查通过, `replies/README.md` 写成 | 宿主, 文档站, 离线文档插件, 本文 | 1 (issues-replies, 2026-11-26 完成) |
| P19 issue #601 截图 / 录屏授权入口的只读排查 (第三期, 只读) | 梳理宿主, MCP Server, 3-Stove, 3-Slate 及其他插件与工具申请屏幕捕获 (MediaProjection) 的全部入口, 以已发布 tag 为准并单列 6.8.1 本地改动, 找出无人操作时会反复申请的路径, 起草索取信息的回复 (Q75 A); 要改代码的登记待决 | P19.1-P19.5 勾选, 调研笔记 research-06 写成, 回复草稿 `issue-601-reply.md`, 待决 Q87-Q90 登记 | 只读宿主与 12 个关联仓库, 本文 | 1 (issues-601, 2026-11-26 完成) |
| P20 MCP Server 插件 #3 "部分手机无法正常使用 MCP" 的模拟器复现与关联启动提示 (第三期) | 在 AVD 上用宿主 6.8.0 发布版与本地 6.8.1 + MCP Server 1.3.1 复现 (正常, 设置入口, 插件中心关闭, 被强行停止, 关联启动拦截) 并排查其他失败原因; 修设置入口落到通用页的缺陷, 抽屉对绑定被拦截给出关联启动提示, 插件中心的暂停提示加魅族 Flyme (Q76 A); 起草回复 | P20.1-P20.7 勾选, 附录 B.18 矩阵, 设备脚本 `tools/mcp-server-issue3/drawer_hint_check.py` (6.8.0: 3 PASS, 2 FAIL 即两项缺陷; 6.8.1: 5 PASS), 单测 11 例, strings 11 个目录, changelog 10 种语言, 回复草稿 `mcp-server-issue-3-reply.md`, 待决 Q92-Q96 | 宿主, 本文; AVD_API_33 | 1 (issues-mcp3, 2026-11-26) |
| P21 10 个非 OCR 插件的 JNI 局部引用审计 (第三期, 只读) | 对 ImGui, Image-Quantization, Lua-Runtime, MediaInfo, NodeJs-Runtime, QuickJS-Runtime, R8-Compiler, Three-Hanzi-CC, TypeScript-Engine, Yolo-NCNN 的 15 个自写 JNI 文件逐个读码, 查 #575 同类的局部引用问题 (Q61 A), 有问题再出题 | P21.1-P21.4 勾选, 调研笔记 research-07 写成; 结果 15 个文件全部无问题, 无待决 | 只读 10 个插件仓库, 本文 | 1 (issues-jni-audit, 2026-11-26 完成) |
| P23 屏幕捕获自动申请被拒后不再自动申请, 通知写明捕获者 (第三期; D22 / D23) | 同一次执行内 `captureScreen()` 的自动申请被拒绝或超时后不再自动申请, 之后的调用直接抛出说明原因的异常, 显式 `requestScreenCapture()` 不受影响 (Q89 A); "屏幕捕获器前台服务" 通知写明当前的捕获者, 多个时写第一个与总数, 参与者变化时更新内容且不再提醒 (Q90 A) | P23.1-P23.5 勾选, JVM 单测 (3 个类 38 例, 新增 11 例), 模拟器设备检查 5 项 PASS, strings 11 个目录, changelog 10 语言 (宿主与文档站), 文档站 `api/image.md` 与离线文档同步, #601 回复草稿补充 | 宿主, 文档站, 离线文档插件; 工作机上的 AVD_API_33 | 1 (issues-capture, 2026-11-26 完成) |
| P24 MCP Server 截图授权被拒或超时后的冷却与投影说明 (第三期) | 插件端同一 MCP 会话在屏幕捕获授权被拒或超时后 60 秒内不再弹授权框, 立即返回说明原因的错误 (D20); README 10 种语言与 `screen_capture` 工具说明写明授权后投影保持多久, 怎样结束 (D21); README 排障加魅族 Flyme 一条 (P22 结论) | P24.1-P24.6 勾选, 单测 9 例, 设备上超时与拒绝两种变体通过, 1.4.0 changelog 10 种语言, `prepush_check.py` 通过 | `../AutoJs6-Plugin-MCP-Server`, 本文 | 1 (issues-mcp-capture, 2026-11-26 完成) |
| P25 插件中心: 官方插件绑定被系统拦截的本地化提示与自动暂停原因 (第三期; D24 / D25) | 插件中心启用官方插件时 bindService 抛 SecurityException, 错误对话框改为系统原文, 本地化提示与 "打开 "设置"", 第三方插件不变 (Q93 A); 插件因连接失败被插件中心自动暂停 (关闭) 后, 列表一项显示一行原因, 点按看详情, 用户重新打开前一直显示, 进程重启后仍在 (Q94 A) | P25.1-P25.5 勾选, JVM 单测 (新增 2 个类 10 例, 另 2 个类加 6 例, `SettingsDomainsTest` 登记新键族), 模拟器设备检查 3 项 PASS 与截图核对, strings 11 个目录, changelog 10 语言, 待决 Q117 / Q118; P25.6 魅族真机检查已交接 (READY_FOR_DEVICE) | 宿主; 工作机上的 AVD_API_33, 魅族真机 | 1 (issues-plugin-center, 2026-11-26 完成, 真机检查待维护者租机) |
| P26 正则兜底读取未加引号的列表项 (第三期; D27) | 兜底读取列表时, 未加引号的项按 Gson 宽松模式的字面量规则读取 (与 D19 的字符串值相同), 部分加引号的列表逐项读取; 分号, 注释, 空项与末尾逗号按 Gson 处理, Gson 拒绝的列表不读 | P26.1-P26.4 勾选, q 组 12 例修前红 (8) 修后绿, 原 342 例与 (c) (d) 输出不变, 约 1 MB 输入的耗时, JVM 单测, changelog 10 语言 (宿主与文档站), 文档站与离线文档同步, 待决 Q122 | 宿主, 文档站, 离线文档插件; 设备 bek749scrwv4wo8h | 1 (issues-fallback2, 2026-11-26 完成) |

依赖: P1 -> P2 -> P4 在同一个宿主会话里顺序做 (都改 `ProjectConfig` 周边与 changelog, 分开会互相等待). P3.1-P3.3 只读宿主源码, 与宿主会话并行; P3.4 在 P1 / P2 落地后核对措辞. P5 / P6 (批次 2, issues-q6q7) 在同一会话做: 先 P6 (只改 `ProjectConfig.java` 与往返测试), 再 P5 (打包应用的启动器, 文档与 changelog), 共用一次隔离克隆构建与设备时段. P8 (批次 4, issues-q9q11) 只改正则兜底, 它的测试与文档, 不依赖 P7. P9 (issues-q9q11 续做) 在 P8 的扫描器与测试类上改, 只依赖 P8. P15 (第三期批次 1, issues-fallback) 在 P9 的扫描器与测试类上改, 只依赖 P9. P26 (第三期批次 2, issues-fallback2) 在 P15 的扫描器与测试类上改, 只依赖 P15. P23 (第三期批次 2, issues-capture) 在 screen-capture 主题的会话与参与者模型 (`ScreenCaptureSessions`, `ScreenCaptureLeaseTable`) 上改, 不依赖本文其他阶段. P25 (第三期批次 2, issues-plugin-center) 只在插件中心列表项的数据与绑定里加内容 (不动 multi-column 的布局框架), 在 D26 (P22, issues-meizu) 唤醒重绑之后得到的错误上做显示时的本地化, 不改 `AidlPluginHost` 与 `PluginAutoWake`, 不依赖本文其他阶段.

---

## 1. 现状与证据 (基线 HEAD `739ac2f96e`, `VERSION_NAME=6.8.1`, `VERSION_BUILD=6640`, 2026-11-12 立项时阅读)

### 1.1 issue #596 (2026-11-11, open; 报告者 X-SCI-TECH)

- 现象: `project.json` 里用反向别名 (例如 `"launchConfig": { "hideLogs": true }`) 时, 每保存一次 `project.json` (打包, 项目配置页保存等), 该值翻转一次. 在打包应用里 `logsVisible` 被翻成 false 会走无头分支, 之后 `dialogs.*` 抛 `WindowLeaked`.
- 读取侧: `project/FuzzyDeserializer.kt` 的 `processField` 取 `@SerializedNameCompatible` 的别名与 `isReversed` (第 75 行附近), 命中反向别名时 `field.set(instance, if (isReversed) !value else value)` (第 110 行附近), 并调用 `instance.recordOriginalJsonKey(canonicalKey, jsonKey)` (第 99-101 行附近). 记录时不带 `isReversed`.
- 写回侧: `ProjectConfig.toJson(detectConflicts)` (第 773-818 行附近) 先按规范键序列化, 再经 `applyNestedOriginalKeys` 调 `LaunchConfig.applyOriginalJsonKeys`. 后者把规范键的值原样搬到原键名下 (`val value = json.remove(canonicalKey); json.add(originalKey, value)`), 没有取反. 于是 `hideLogs: true` -> 内存 `logsVisible = false` -> 写回 `hideLogs: false` -> 下次读取 `logsVisible = true`.
- 受影响的别名 (`LaunchConfig.kt`, `isReversed = true`, 共 5 个): `hideLogs` (规范键 `logsVisible`), `hideSplash` (`splashVisible`), `hideLauncher` (`launcherVisible`), `hideLogShortcut` (`logShortcutVisible`), `hideSettingsShortcut` (`settingsShortcutVisible`). 正向别名 (`showLogs`, `displayLogs` 等) 与规范键往返正常.
- 第二条读取路径: `ProjectConfig.java` 的正则兜底解析 (第 353-417 行附近) 对反向别名只处理 3 个: `hideLogs` (第 398 行附近, `setLogsVisible(!value)` 并 `recordOriginalJsonKey("logsVisible", "hideLogs")`), `hideLogShortcut`, `hideSettingsShortcut`; 没有 `hideSplash` / `hideLauncher` 的模式. 这条路径记录的原键名同样会在写回时被原样搬值.
- 写回 `project.json` 的调用点: `ui/project/BuildActivity.java` (`configToPersist.toJson(true)`, 第 1006 行附近), `ui/project/ProjectConfigActivity.kt` (第 193 行附近), `model/project/ProjectTemplate.java` (第 28 行附近), `apkbuilder/template/RemoteProjectConfigUpdater.kt` (`toJson(false)`, 第 33 行), 以及 `apkbuilder/template/RemoteApkBuildRequestPreparer.kt` 的 `cloneForRemoteRequest` (`toJson(false)` 再 `fromJson`, 第 429-434 行). 最后一处是内存克隆: 按上面的机制, 克隆出来的配置里反向别名对应的字段可能已被翻转一次再送进打包请求 (待 P1.3 用测试确认).
- 接口 `OriginalJsonKeyAware { fun recordOriginalJsonKey(canonicalKey: String, originalKey: String) }` 的实现者: `ProjectConfig`, `LaunchConfig`, `BuildInfo`; 设备测试 `app/src/androidTest/.../apkbuilder/template/RemoteProjectConfigCompatibilityTest.kt` 直接调用它.
- `LaunchConfig` 的构造函数经 `GlobalAppContext.get()` 取 `slug` 默认值, 纯 JVM 单测里要先解决这一依赖 (T2).

### 1.2 issue #594 (2026-11-10, open; 报告者 X-SCI-TECH)

- 环境: 打包应用 (inrt), 6.8.0 (6640), Android 12 (API 31).
- 现象: `project.json` 写了自定义 `permissions` (报告里是 4 项, 不含 `android.permission.FOREGROUND_SERVICE`), 打包后在打包应用的设置页开启 "前台服务", 进程崩溃: `AppForegroundService.onCreate()` 里 `startForeground` 抛 `SecurityException`.
- 清单语义: `ProjectConfig.java` 第 56 行附近 `DEFAULT_PERMISSIONS` 共 13 项 (`WAKE_LOCK`, `INTERNET`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_MEDIA_PROJECTION`, `FOREGROUND_SERVICE_SPECIAL_USE`, `RECEIVE_BOOT_COMPLETED`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `SYSTEM_ALERT_WINDOW`). `mPermissions` 默认值为这 13 项的副本 (第 197 行附近), `getPermissions()` 只在 null 时回退 (第 958 行附近). 所以用户写了 `permissions` 就是整体替换, 不是追加.
- 裁剪处 (模板插件侧): `plugins/apk-builder-template/.../impl/RemoteApkManifestEditor.java` 的 `isPermissionRequired(name)`: 嵌入式 Node 需要的前台服务权限为真, 否则 `mPermissions == null || mPermissions.contains(name)`; 不在清单里的 `uses-permission` 节点被丢弃. 已有先例 `addEmbeddedNodeForegroundServicePermissionsIfMissing()` 为嵌入式 Node 项目强制保留 / 补写 `FOREGROUND_SERVICE` 与 `FOREGROUND_SERVICE_SPECIAL_USE`. 同目录 `RemoteApkLightweightBuilder.kt` (第 116 / 271 行附近) 从请求 JSON 读 `permissions`.
- 宿主侧打包请求: `apkbuilder/template/RemoteApkBuildRequestPreparer.kt` 第 204 行 `val remoteConfig = cloneForRemoteRequest(projectConfig)`, 第 205-258 行已有按能力追加权限的写法 `remoteConfig.setPermissions((remoteConfig.permissions + X).distinct())` (Node / Bun 项目).
- 运行时: `external/foreground/AppForegroundService.kt` 的 `onCreate()` 调 `startForeground(...)` (API 34+ 类型为 `FOREGROUND_SERVICE_TYPE_SPECIAL_USE`), 没有 try / catch; manifest 声明 `foregroundServiceType="specialUse"`. `service/ForegroundService.kt` 的 `start()` 直接 `context.startForegroundService(...)`, 不检查权限. 打包应用的入口是 `inrt/theme/preference/ForegroundServiceSwitchPreference.kt`; 主应用入口是 `DrawerFragment.kt` 与 `MainActivity.kt`; 设置键 `GeneralKeys.FOREGROUND_SERVICE`.
- 打包页: `ui/project/BuildActivity.java` 的 `SUPPORTED_PERMISSIONS` (第 171 行附近, 权限到说明字符串的映射, 含 `FOREGROUND_SERVICE`), `initPermissionsChildren()` (第 1971 行附近) 生成复选框, `syncPermissionsCheckedStates` (第 1995 行附近), `state.permissions = collectCheckedItems(...)` (第 1707 行附近).
- 与其他 issue 的区别: #592 (启动超时, 非缺陷), #267 (foregroundServiceType 不匹配) 的触发条件不同, 不并案.
- 同类入口 (D2 只审计不改): `core/image/capture/ScreenCaptureRequester.java` (第 127 行附近), `engine/RuntimeWebMediaService.kt` (第 79 行附近), `engine/NodeAudioRecorder.kt` (第 223 行附近), `core/plugin/python/PythonLongRunningExecution.kt` (第 218 行附近), 以及 `runOnBoot` 依赖的 `RECEIVE_BOOT_COMPLETED`.

### 1.3 文档现状

- 文档站 `../AutoJs6-Documentation` (HEAD `7cd071e`, 工作区干净) 只有简体中文, `api/*.md` 是唯一内容源, 没有 `project.json` 的专门页面; 提到 `project.json` 的页面有 9 个 (`agentScriptEntryType`, `asyncAwait`, `autojs4Runtime`, `changelog`, `composeDesigner`, `imgui`, `modules`, `qa`, `runtimeApis`).
- 改文档前须读 `api/documentation.md` 与 `generator/README.md`, 并更新 `api/progress.md`; 生成用 `generator/auto-generate-for-autojs6.bat` (同时更新 `../AutoJs6-Plugin-Offline-Docs`).
- `project.json` 的键: 顶层约 19 个 (`name`, `packageName`, `versionName`, `versionCode`, `main`, `type`, `assets`, `excludeDirs`, `launchConfig`, `build`, `icon`, `abis`, `libs`, `node`, `bun`, `agent`, `permissions`, `signatureScheme`, `useFeatures`), `launchConfig` 8 个, `build` 3 个, `node` 5 个, `bun` 2 个, 加 `agent` 段 (`project/AgentManifest.kt`), 合计约 36 个键及各自的别名. 精确数字由 P3.1 对账.

### 1.4 并发与设备 (2026-11-12 12:20)

- 宿主工作区由多个会话共用. screen-capture 主题的 capture-p1 (占用 XQ-DQ72) 与 capture-p3 (占用小米平板 968e9f18) 正在运行, capture-p4 待启动 (会改 strings 与 `.changelog/lang_*.json`). 本主题不改截图相关文件, 语言文件只暂存自己的 hunk.
- 设备 (`../COMMON_AGENTS.md`): XQ-AT72 `QV710AF65F` (API 31, 与 #594 报告环境一致, 立项时空闲), G8441 `BH900ASK9E` (API 28), 22120RN86C `bek749scrwv4wo8h` (API 33), OPD2413 `63751f63` (API 35 ColorOS); 可临时建 AVD (自建自删). 占用登记在 `C:/Users/wu2du/AppData/Roaming/Claude/side-session-notes/local_8ab23cdc-d795-4973-9379-2554a76c2967/locks.md` (文件很大, 只读尾部并追加).

### 1.5 Q8 各入口在发布构建中能否缺权限 (2026-11-12 issues-q8 读码, P7 的依据)

- 宿主 APK 的清单始终声明 `FOREGROUND_SERVICE` 与 `FOREGROUND_SERVICE_CAMERA` / `_MICROPHONE` / `_MEDIA_PROJECTION` / `_SPECIAL_USE` 及 `RECEIVE_BOOT_COMPLETED` (`app/src/main/AndroidManifest.xml` 第 307-316, 363 行附近), 所以这些入口只有在打包应用 (inrt) 里才可能缺权限.
- Python 长时运行 (B.3 第 5 行): 打包应用不能运行 Python. `script/PythonRuntimeChannelPolicy.isEnabled(isInrt)` 返回 `!isInrt`, 打包应用里调用会得到 `PYTHON_RUNTIME_PREVIEW_DISABLED`. 所以这一行在任何发布构建里都不会缺权限, P7.1 只作纵深防御. 验收要求的 "去掉对应权限的打包应用" 实测做不到, 改用的方式见 Q20.
- Node 网页媒体与录音 (B.3 第 3, 4 行): 发布版模板插件在独立仓库 `../AutoJs6-Plugin-APK-Builder-Template`, 它的 `RemoteApkManifestEditor.setPermissions` 有配套规则: 清单含 `RECORD_AUDIO` 时保留 `FOREGROUND_SERVICE_MICROPHONE` 与 `MODIFY_AUDIO_SETTINGS`, 含 `CAMERA` 时保留 `FOREGROUND_SERVICE_CAMERA`, 含任一 `FOREGROUND_SERVICE_*` 时保留 `FOREGROUND_SERVICE`. 宿主的 `RemoteApkBuildRequestPreparer` 并不按能力追加这两项, B.3 原文 "Node 项目由 preparer 按能力追加" 有误. 宿主仓库内的 `plugins/apk-builder-template` 是 2026-09 的旧副本, 没有这些配套规则, 不是发布版模板. 没有 `RECORD_AUDIO` / `CAMERA` 时, 录音与相机通常在运行时权限检查处就已失败, 走不到前台服务 (`NodeAudioRecorder.start` 先查 `RECORD_AUDIO`). 所以这两行只有旧版 Builder 或其他打包器打出的应用会遇到.
- 截图 (B.3 第 2 行): `FOREGROUND_SERVICE_MEDIA_PROJECTION` 在默认 13 项内, 但 `permissions` 是替换语义 (R5), 自定义清单不写它时, 打包应用在 API 34+ 上缺这一项. 这是 4 个前台服务入口里唯一容易遇到的情况.
- 开机运行 (B.3 第 8 行): `RECEIVE_BOOT_COMPLETED` 同在默认 13 项内, 自定义清单不写它时开机不运行, 没有提示.

### 1.6 第二期 (2026-11-15 盘点)

调度会话 2026-11-15 用 gh 盘点关联仓库的 issue 与 PR, 结论在 `D:/idea-projects/.claude/boards/notes/issues/research-01-triage-2026-11-15.md`; 维护者选定本期范围 (Q30 四项全选). 宿主 #597 与 #600 由 issues-remote 做 (P10 / P11, 都在 `pluginclient/` 目录), #598 / PR #599 由 issues-598 做 (P12), 较早条目的调查由 issues-triage 做 (P13). 第二期的基线: 宿主 HEAD `5f20e663c0` (2026-11-15 14:00), `VERSION_NAME=6.8.1`, `VERSION_BUILD=6640`.

### 1.7 issue #597 (2026-11-13, open; 报告者 X-SCI-TECH; 2026-11-15 issues-remote 读码)

- 现象 (issue): 服务端模式下经协议 v1 `run` 命令下发的任意脚本, 结束约 10 s 后全局控制台出现 W 级警告 "脚本 $remote/<名> 结束后 runtime 未被回收"; 经 v2 `script.run` 请求运行设备上的文件则没有. 报告者的引擎数恒为 3, 旧引擎在下一次 `run` 时被替换.
- 强引用的来源: `pluginclient/DevPluginResponseHandler.java:52` 的 `HashMap<String, ScriptExecution> mScriptExecutions`, `runScript` 在第 149-152 行 `put(viewId, execution)`, 只有 `stopScript` (第 179-185 行, `stop` 与 `rerun` 命令) 才 `remove`. 处理器是 `DevPluginService` 的成员 (`DevPluginService.kt:57`), 而 `DevPluginService` 每个进程只有一个 (`AutoJs.kt:46`), 这张表因此是进程级的. 执行对象在脚本结束后仍持有引擎 (`RunnableScriptExecution.mScriptEngine` 不清空), 引擎持有 `ScriptRuntime`, 所以脚本自己结束后, 直到同一 id 的下一次 `run` (`put` 覆盖旧条目) 或 `stop` 之前, runtime 都可达. 报告者每次用同一个 id, 所以只看到 "被替换"; id 每次不同 (例如命令行客户端用随机 id) 时, 每个 id 各留一个 runtime 直至进程结束, 是真实的累积泄漏.
- issue 的归因 (`ScriptEngineService.onFinish` 不销毁引擎) 不成立: 引擎在 `RunnableScriptExecution.execute` 的 finally 中销毁 (`RunnableScriptExecution.java:79-80`, `LoopedBasedJavaScriptExecution` 在主 Looper 退出后同样回到这里), 销毁触发 `ScriptEngineManager.removeEngine`, `ScriptEngineService` 的 `onEngineRemove` 随即把执行移出自己的表 (`ScriptEngineService.java:63`). `script.run` 走的是同一个 `onFinish` 却不报警, 报告者观察到的 `engines.all()` 恒为 3 (含当前脚本) 也说明旧引擎已从引擎表移除.
- 范围: `JsonSocketClient.kt:348` (客户端模式, VSCode 的默认连接方式) 与 `JsonSocketServer.kt:100` (服务端模式) 都交给同一个处理器, 所以两种模式都受影响, 不止 issue 写的服务端模式. `run_project` (项目) 与 `save` 不入表, 不受影响. VSCode 扩展的 `stop` 只在运行中有意义 (`extension.ts` 的 `stop` 以文件路径为 id, `rerun` 为 `stop` + 300 ms 后 `run`), 不依赖结束后仍能按 id 操作.
- 顺带: 执行已登记但引擎尚未创建时 (TypeScript 编译中, 调试请求挂起启动), `stopScript` 的 `execution.getEngine().forceStop()` 抛 NPE, 被 socket 读循环的 catch 吞掉 (`JsonSocketServer.kt:102-104`), 效果是这次 `stop` 不生效.
- 修前实测见 B.8 (XQ-AT72 / API 31, 与报告环境同为 Android 12).

### 1.8 issue #600 (2026-11-15, open; 报告者 X-SCI-TECH; 2026-11-15 issues-remote 读码)

- 现象 (issue): 开启服务端模式后切换网络 (Wi-Fi A -> B, 或 Wi-Fi -> 移动数据), 电脑端按 `_autojs6._tcp` 浏览不到设备或拿到旧地址; "服务端模式" 面板仍显示旧 IP, 直到手动停止再启动或切换页面; 手动输入新 IP 能连上 (监听 socket 绑定 `0.0.0.0`).
- 发现服务只在启动时注册: `DevPluginService.enableLocalServer` 在监听 socket 打开后调 `registerDiscovery()` (`DevPluginService.kt:375`, 受 "局域网发现" 开关 `ConnectionKeys.SERVER_MODE_LAN_DISCOVERY` 控制), accept 循环退出时在 finally 中 `discovery.unregister()` (第 426 行); 面板的开关在监听期间立即注册 / 注销 (`ServerModeManagerDialog.kt:91-96`). `DevPluginDiscovery.kt` 与 `ui/devplugin/` 下没有任何 `ConnectivityManager` / `NetworkCallback`; `DevPluginDiscovery.register` 已注册时直接返回 (`listener != null`), 没有重新注册的路径.
- 地址显示: 面板的 `listeningAddress()` 在每次 `refresh()` 时现算 `NetworkUtils.getIpAddress()` (遍历网卡取第一个非回环 IPv4), 不缓存; `refresh()` 由 `JsonSocketServer.cxnState` 与连接数驱动 (`ServerModeManagerDialog.kt:106-110`), 面板显示期间基类 `ConnectionManagerDialog` 另外每秒刷新一次 (`REFRESH_INTERVAL_MILLIS`, `b3b0aba22` 起, 6.8.0 已含; 立项读码时漏看, B.9 实测面板会跟上新地址). 抽屉的 "服务端模式" 一行副标题同样只随这两者刷新 (`DrawerFragment.kt:408-427`), 切网后也停在旧地址, issue 没有提到这一处.
- 可照用的写法: 同目录 `DevPluginClientReconnector.kt:211-231` (客户端模式重连) 用 `registerDefaultNetworkCallback`, 并以 1.5 s 的窗口忽略注册后立即报告的当前网络.
- NSD 在切网后的实际表现与面板地址的修前实测见 B.9.

---

### 1.9 issue #598 与 PR #599 (2026-11-14, open; 报告者 X-SCI-TECH; 2026-11-15 issues-598 读码)

- issue 四点, 本地核对全部属实: (1) `assets-app/sample/布局/` 下 3 个项目 (专注时光, Vue2 + Vant (SFC), 可交互 HTML) 的 `project.json` 用旧键 `hideLogs` / `displaySplash` / `splashText`, 另有没有任何类读取的 `stableMode` 与 `scripts`; (2) 项目配置页的 `default_stable_mode` 复选框没有绑定任何配置, 页面只给它设主题色; (3) `LaunchConfig.kt` 注释掉的 permissions 块与 `ProjectConfig.java` 三处注释掉的 scriptConfigs 块; (4) 保存时把键名写回源文件里的写法 (`applyOriginalJsonKeys`).
- PR #599 (1 笔提交 af2ccf289, 2026-11-14T04:37:45Z, 基于 public master) 做了 (1) - (3), 并把 `toJson()` 改为 `sGson.toJson(this)` 一律写规范键. 第 (4) 点与 D3 / D13 相反, 本地 P1 / P6 / P8 / P9 已大改 `ProjectConfig.java` 并有往返测试守着 "保留原键名", PR 无法直接套用. 维护者 2026-11-15 拍板: Q31 选 "默认保留, 另加手动升级入口" (D16), Q33 选 "本地重做并署名" (D17).
- 规范键可识别的起始版本: launchConfig 的规范键 (`logsVisible`, `slug` 等) 与 build 段的 `id` / `number` / `time` 自 6.6.2 (ede5db5af / 7069b5762); `excludeDirs` 自 6.7.0 (6.6.x 的规范键是 `excludedDirs`). PR 与文档站 PR #16 中 "6.8.0 起" 的说法不准确.
- 检索别处的旧键 (P12.1): `assets-app` 下另有 "协程" 2 个项目用 `ignore`, `assets-inrt/project/project.json` 的 build 段用 `build_id` / `build_number` / `build_time`, 一并改为规范键 (T43); 文档站 `api/*.md` 的示例都已用规范键 (`qa.md:268` 正文有意提到 hideLogs); `../AutoJs6-Plugin-APK-Builder-Template` 只有 `KEY_BUILD_ID = "id"` (本身是规范键), 不需要改; `text_stable_mode` 仍被无障碍设置等处使用, 字符串资源不删.

## 2. 固定决策 (2026-11-12 两轮选择题, 维护者确认)

| 编号 | 决策 | 备注 |
| --- | --- | --- |
| D1 | `permissions` 仍是替换语义: 打包时照用户清单裁剪模板权限, 但始终保留 `android.permission.FOREGROUND_SERVICE` 与 `android.permission.FOREGROUND_SERVICE_SPECIAL_USE`. 打包页这 2 个复选框锁定为选中并注明原因, 其余 11 项默认权限仍可去掉. 另加运行时防御: 前台服务启动失败不再让进程崩溃 | 推荐项. 没有选 "合并全部默认权限" (会让想精简权限的用户无法精简) |
| D2 | 修复范围只含 `AppForegroundService` 这条路径. 其余缺权限可能崩溃的入口 (1.2 末条) 出审计表: 入口, 所需权限, 缺失时的表现; 是否逐项处理登记为待决, 由维护者再定. 不碰 screen-capture 主题在改的截图相关文件 | 推荐项 |
| D3 | #596 按 issue 的方案 A 修: 记录别名是否反向, 写回原键名时把布尔值再取反. 保留 "写回时保留用户原键名" 的行为. 覆盖 5 个反向别名与两条读取路径 (Gson 与正则兜底), 附往返测试 | 推荐项. 没有选 "写回时统一改成规范键" (会改动用户文件的键名) |
| D4 | 文档站写完整的 `project.json` 参考页, 覆盖全部字段 (约 36 个键及别名), 单独一张卡片 | 非推荐项 (推荐项是只写 `permissions` 与反向别名两节). 工作量约 2 天 |
| D5 | 两条 issue 的回复由子会话起草 (中文: 根因确认, 将在 6.8.1 修复, 当前规避方式), 放共享笔记, 维护者审阅后自己发; issue 等 6.8.1 发布时再关闭 | 推荐项. 会话不在 GitHub 上发言 |
| D6 | 打包应用读取 `useFeatures`: 修宿主, 让打包应用 (inrt) 像在 AutoJs6 内运行项目一样把 `project.json` 的 `useFeatures` 交给脚本引擎; 文档里 "打包应用目前不读取" 的说法改为 "6.8.1 起打包应用也读取 (更早版本打包的应用不读取)" | 维护者 2026-11-12 15:27 选 "文档不变, 并修宿主" (Q6), 非推荐项 (推荐项是 A: 文档写明当前限制, 另提后续修复). 落实为 P5 |
| D7 | 正则兜底 `ProjectConfig.tryReadCrucialData` 补齐 10 个 `launchConfig` 别名模式 (`hideSplash` / `hideLauncher` 按反向记录), 往返测试扩到这些别名, 同一输入经兜底与 Gson 读取的结果一致; 其他段 (顶层, `build`) 只审计, 缺口登记待决, 不扩大范围 | 维护者 2026-11-12 15:27 选 B "补齐 10 个模式" (Q7), 非推荐项 (推荐项是 A: 登记为已知差异). 落实为 P6 |
| D8 | 处理 B.3 审计表中标 "归入 Q8" 的全部 5 个入口 (Python 长时运行, Node 网页媒体, Node 录音, 截图, 开机运行的提示), 不缩减范围. 截图一行按 R2 与 screen-capture 主题协调; 开机运行的提示形式由维护者另选 | 非推荐项 (推荐项是保持现状, 以审计表为记录). 约 2-3 天. 维护者 2026-11-12 15:27 拍板 (Q8), 由 P7 落实 |
| D9 | 正则兜底补齐顶层 32 个别名中缺的全部 18 个 (`projectName`, `version`, `package`, `main` 的 7 个别名, `iconPath`, `signatureSchemes`, `signature`, `ignoredDirs`, `ignore`, `features`, `feature`, `featureList`); 其中 `version`, `package`, `signature`, `ignore`, `feature` 是通用词, 只算顶层键 | 维护者 2026-11-12 17:40 选 C "补齐全部 18 个" (Q9), 非推荐项 (推荐项是 A: 登记为已知差异). 由 P8 落实 (2026-11-13, 宿主 `4fb3698cc9`) |
| D10 | 正则兜底识别 `build` 段 (段名别名 `buildInfo`) 内的规范键 `id`, `number`, `time`, 只在该段内匹配, 不用全局模式 (`agent` 段也有 `id`) | 维护者 2026-11-12 17:40 选 B "加 build 段内匹配" (Q10), 非推荐项 (推荐项是 A: 保持现状). 由 P8 落实 (2026-11-13, 宿主 `4fb3698cc9`) |
| D11 | 正则兜底匹配前先按括号配对剔除 `node`, `bun`, `agent` 三段的文本, 往返测试加反例 (例如 `node.permissions` 写在顶层 `permissions` 之后时, 不再被当成打包应用的权限清单) | 维护者 2026-11-12 17:40 选 B "先剔除三段再匹配" (Q11), 非推荐项 (推荐项是 A: 保持现状). 由 P8 落实 (2026-11-13, 宿主 `4fb3698cc9`) |
| D12 | `launchConfig.runOnBoot` 为 true 时打包始终保留 `RECEIVE_BOOT_COMPLETED` (宿主 `RemoteApkBuildRequestPreparer` 经 `RuntimeRequiredPermissions.withRequired(permissions, runOnBoot)` 补进打包请求, 与 T3 相同, 磁盘上的 `project.json` 不改); 打包应用设置页在清单缺少该权限时停用 "开机时" 开关, 说明文字写明原因并提示重新打包 (新字符串 `summary_run_on_boot_missing_permission`, 11 个 values 目录) | 推荐项. 维护者 2026-11-12 16:06 拍板 (Q21), 由 P7.3 落实 |
| D13 | 正则兜底保留段名的原写法: 用 `launch`, `buildInfo` 等别名 (含大小写与下划线变体, 例如 `Launch`, `build_info`) 写的 `launchConfig` / `build` 段, 兜底读取后保存时保留原写法, 与 Gson 路径相同 | 维护者 2026-11-13 08:10 选 B (Q12), 非推荐项 (推荐项是 A: 保持现状, 保存时写为规范名). 由 P9 落实 (2026-11-13, 宿主 `c2a09a84bf`) |
| D14 | 正则兜底读出的字符串值与列表项按 JSON 规则反转义 (`\"`, `\\`, `\/`, `\b`, `\f`, `\n`, `\r`, `\t`, `\u` 加 4 位十六进制数, 以及 Gson 宽松模式另接受的 `\'` 与反斜杠加换行), 写回后与 Gson 路径一致 | 维护者 2026-11-13 08:10 选 B (Q13), 非推荐项 (推荐项是 A: 保持现状, 转义原样保留). 由 P9 落实 (2026-11-13, 宿主 `c2a09a84bf`) |
| D15 | 正则兜底的扫描器把单引号当作字符串 (含反斜杠转义), 单引号字符串里的括号不计入深度, 不影响三段剔除与通用词的顶层限定; 兜底的模式也接受单引号写的键与值 (含列表项) | 维护者 2026-11-13 08:10 选 C (Q15), 非推荐项 (推荐项是 A: 保持现状, 只认双引号). 由 P9 落实 (2026-11-13, 宿主 `c2a09a84bf`) |
| D16 | (Q31) 保存与打包时仍保留用户写的键名 (D3 / D13 不变): 不采纳 PR #599 把 `toJson()` 改为一律写规范键的部分, `mOriginalJsonKeys` 机制保留. 项目配置页提供手动 "改用规范键名": 用户确认后把别名键 (含写法变体) 改写为规范键, 反向别名取反后写规范键, 段名别名改为规范段名, 此后的保存即写规范键. 入口形式见 T40 / Q40 | 维护者选非推荐项 "默认保留, 另加手动升级入口"; 由 P12.2 落实 |
| D17 | (Q33) PR #599 中采纳的部分在本地 master 上重做, 不等作者 rebase; 提交带 `Co-authored-by: X-SCI-TECH <46757693+X-SCI-TECH@users.noreply.github.com>` 与 pr #599 引用; changelog 带 issue #598 / pr #599 引用与 `(by [X-SCI-TECH](https://github.com/X-SCI-TECH))` 署名; PR #599 计入 README "贡献参与" 表, 做法同 DeanTMaxim, djbclark (`CREDITED_PULL_REQUESTS`) | 推荐项加补充要求; 由 P12.1 / P12.3 落实 |
| D18 | (Q16) 正则兜底识别用转义写的键名 (扫描器记下反转义并清洗后的键名, 兜底按它查找) | 维护者选 B (非推荐项); 已落实 (P15, 宿主 `b84760a2f`) |
| D19 | (Q17) 正则兜底接受未加引号的键与字符串值 (按 Gson 的字面量规则) | 维护者选 B (非推荐项); 已落实 (P15, 宿主 `b84760a2f`) |
| D20 | (Q87) MCP Server 截图回退到 MediaProjection 时, 授权被拒或超时后同一 MCP 会话 60 秒内不再申请, 立即返回说明原因的英文工具错误 (建议开启 AutoJs6 无障碍服务或稍后重试); 60 秒后, 或期间开启无障碍服务, 经其他途径获得授权即恢复; 按会话计, 不改宿主 | 维护者 2026-11-26 19:15 选 A (推荐项); 已落实 (P24, 插件 `7daba5e`) |
| D21 | (Q88) 回退获得授权后投影保持常驻, 不改行为; README 10 种语言与 `screen_capture` 工具说明写明投影保持多久与怎样结束 | 维护者 2026-11-26 19:15 选 A (推荐项); 已落实 (P24, 插件 `7daba5e`) |
| D22 | (Q89) 同一次脚本执行内, `captureScreen()` 在后台线程自动申请屏幕捕获被拒绝或超时后, 本次执行不再自动申请, 之后的调用直接抛出说明原因 (被拒绝或超时) 的异常, 异常写明可以显式调用 `requestScreenCapture()` 重新申请; 显式申请不受影响, 申请成功后清掉拒绝记录; 新的一次执行重新允许自动申请 | 维护者 2026-11-26 19:15 选 A (推荐项); 已落实 (P23, 宿主 `06b24338c`) |
| D23 | (Q90) "屏幕捕获器前台服务" 通知的正文写明当前的捕获者 (脚本名, MCP 客户端名或插件名), 多个时写第一个加 "等 N 个"; 参与者变化时更新通知内容, 不重新提醒; 字符串写全 11 个 values 目录 | 维护者 2026-11-26 19:15 选 A (推荐项); 已落实 (P23, 宿主 `06b24338c`) |
| D24 | (Q93) 插件中心启用官方插件 (`PluginTrustManager.resolveTrustInfo(...).authorizedState == OFFICIAL`) 时 bindService 抛 SecurityException, 不再显示 `AidlPluginHost` 要求声明 `<uses-permission>` 的英文通用文案, 改为本地化提示 (关联启动 / 后台限制, 需要允许什么; 措辞同抽屉的 `prompt_mcp_server_bind_blocked`), 对话框给出打开应用信息页的入口; 第三方插件保持原文 | 维护者 2026-11-26 19:21 选 A (推荐项); 已落实 (P25, 宿主 `2089aec8c`) |
| D25 | (Q94) 绑定失败导致插件中心自动暂停 (关闭) 插件时, 列表一项用一行副标题显示原因, 点按看异常详情; 用户重新打开前一直显示, 进程重启后仍在 (与 `PluginEnableStore` 一同持久化), 重新打开成功后清除; 用户手动关闭的不显示 | 维护者 2026-11-26 19:21 选 A (推荐项); 已落实 (P25, 宿主 `2089aec8c`) |
| D27 | (Q77) 正则兜底读取列表时, 未加引号的列表项按 Gson 宽松模式的字面量规则读取 (与 D19 对未加引号字符串值的规则一致), 部分加引号的列表逐项读取, 结果与 Gson 宽松模式一致 | 维护者选 B (非推荐项); 已落实 (P26, 宿主 `285615b0d`) |

---

## 3. 派生技术决策 (可在推翻点之前推翻)

| 编号 | 决策 | 推翻点 |
| --- | --- | --- |
| T1 | #596 的实现形态: `OriginalJsonKeyAware` 增加携带 `isReversed` 的记录方法 (保留原两参数方法并委托, 使 `ProjectConfig`, `BuildInfo` 与现有测试不必改调用); `LaunchConfig` 另存反向键集合; `applyOriginalJsonKeys` 把值搬到原键名时, 该键是反向别名且值为 JSON 布尔则写入取反后的值, 其他类型原样搬 (不猜测). `ProjectConfig` 正则兜底里的 3 处反向别名同样按反向记录 | P1.2 实现时 |
| T2 | 测试层级: 优先 JVM 单测 (`app/src/test/java/org/autojs/autojs/project/`); `LaunchConfig` 对 `GlobalAppContext` 的依赖在 JVM 下无法满足时, 改为 androidTest (与 `RemoteProjectConfigCompatibilityTest` 同目录) 并在设备上跑, 在条目里写明原因. 不为了测试改生产代码的可见性以外的行为 | P1.1 实现时 |
| T3 | #594 补权限的位置: 宿主侧 `RemoteApkBuildRequestPreparer` 在 `cloneForRemoteRequest` 之后无条件把 2 项前台服务权限并入 `remoteConfig.permissions` (写法同第 205-258 行), 这样不依赖模板插件的版本. 子会话须核对全部打包入口 (打包页, 项目配置, 其他调用 preparer 的路径, 以及仍存在的非远程打包路径) 都经过该处; 有入口绕过, 或者只能改 `RemoteApkManifestEditor` 才能覆盖时, 两处都改并在附录 A 记理由. 磁盘上的 `project.json` 不因补权限被改写 (打包页保存时因复选框锁定自然包含这 2 项) | P2.2 实现时 |
| T4 | 运行时防御分两道. (1) `ForegroundService.start()` 启动前检查清单是否声明所需权限 (`FOREGROUND_SERVICE`; API 34+ 另查 `FOREGROUND_SERVICE_SPECIAL_USE`), 缺失时不调用 `startForegroundService`, 开关保持 / 关回关闭并给出一次提示 (新字符串 11 语言). (2) `AppForegroundService.onCreate` 的 `startForeground` 包 try / catch (`SecurityException` 与系统的前台服务启动类异常), 失败时记录日志并结束服务. 只做 (2) 不够: `startForegroundService()` 之后服务没有调用 `startForeground` 就结束, 系统仍会让进程崩溃, 所以 (1) 是主防线; (2) 的可达性与残余风险由子会话在设备上确认后写进条目 | P2.4 实现时 |
| T5 | 复现与验证脚本放 `tools/issue594/` (`py -3.12 -I`, 参照 `tools/issue590/reporter_scenarios.py`): 输出每项 PASS / FAIL 与关键数值 (清单里的权限数, 服务是否在前台, 是否有 FATAL), 不打印完整 logcat. 构造裁剪清单的打包应用优先复用现有打包设备测试的途径 (例如 `RemoteApkBuildEquivalenceMatrixDeviceTest`, `SharedStorageBuildConfigDeviceTest` 的做法). 开启 "前台服务" 优先用不需要点按的途径 (预置偏好, 脚本 API 或组件启动); 只能点开关时请维护者在手机上操作, 脚本负责等待与判定 | P2.1 实现时 |
| T6 | 设备: XQ-AT72 (API 31) 为主; API 34+ (`specialUse` 类型与 `FOREGROUND_SERVICE_SPECIAL_USE`) 用临时 AVD API 35 验证一次 (自建自删), 真机空闲时可改用 OPD2413 | P2.1 开始前 |
| T7 | 修复随哪个产物到达用户要写明: 宿主 APK, 打包模板插件 (`plugins/apk-builder-template` 内含打包应用的运行时) 或两者; 并写清 "新宿主 + 旧模板插件" 与 "旧宿主 + 新模板插件" 两种组合下的表现, 供 changelog 与 issue 回复引用 | P2.2 完成时 |
| T8 | 文档页暂名 `api/projectConfig.md`, 最终名称, 侧栏位置与标题由子会话按 `api/documentation.md` 的惯例确定; 只写简体中文 (文档站现有语言集合). 字段信息以宿主源码为准, 不从旧版文档或第三方资料抄; 起始版本只在 git 历史或 changelog 能确认时才写 | P3.2 开始前 |
| T9 | 两个修复都记在 6.8.1 (`.changelog/lang_*.json` 的 `v6.8.1` `fix`). 已被旧版本翻转过的 `project.json` 不做自动修复 (无法判断哪一次的值是用户本意), 在 changelog / issue 回复 / 文档里说明规避方式: 改用规范键 (`logsVisible` 等), 或核对一次当前值 | P4.1 开始前 |
| T10 | Q8 的共用检查 (D8): `ForegroundServicePermissionGuard` 泛化为按服务类型给出所需权限 (API 28+ `FOREGROUND_SERVICE`, API 34+ 本次申请的类型权限; 不传类型时仍为 `specialUse`, P2.4 的调用不变), 并给出失败原因文本. 新增 Android 侧的 `service/ForegroundServiceManifest.kt` 读取本应用清单 (`ForegroundService` 也改用它), 读不到清单时跳过检查 (同 P2.4). 失败原因用英文 (与这些入口已有的脚本错误一致), 写明缺少的完整权限名, 并提示在 `project.json` 的 `permissions` 中加上后重新打包; 不新增界面字符串. 为了在设备上覆盖 "缺权限" 分支, `ForegroundServiceManifest` 提供只供测试设置的清单覆盖 (internal), 生产代码不设置, 行为不变 | P7.1 实现时 |
| T11 | 每个入口都在 `startForegroundService` 之前检查. 缺权限时不启动服务, 经调用方已有的失败通道返回: Python 抛 `PythonRuntimeHostException(LONG_RUNNING_NOT_ALLOWED)`; Node 网页媒体 / 录音以 `Result.failure(SecurityException)` 回调 `ready` / `onReady`; 截图走 `Callback.onRequestError`. 截图的检查放在弹出系统录屏授权之前, 缺权限时不让用户白白授权. `startForeground` 已有 try / catch 的 3 个服务 (Node 两个, 截图) 不再改; Python 服务按 T4 (2) 补上 | P7.1 实现时 |
| T20 | D11 的剔除与段的判定用一个线性的宽松扫描器 (`ProjectConfig` 同包的辅助类, 不用正则): 识别双引号字符串与其中的反斜杠转义, 注释 (`//`, `#`, `/* */`; Gson 的宽松模式也接受), `{` / `[` 的深度 (两种括号同等计数, 多余的右括号忽略); 后跟 `:` 的字符串是键. 顶层的值以 `{` 或 `[` 开头, 且键名 (同 `FuzzyDeserializer`, 去掉非字母数字并转小写) 为 `node`, `bun` 或 `agent` 时, 从开括号到配对的右括号整段换成空格 (长度不变, 位置与段的标记对齐). 同时标出每个键的开引号所在的段: 顶层 (根对象内, 没有根对象时为最外层), `build` 段 (顶层键 `build` / `buildInfo` 的对象内), 其他. 原有模式照旧在整段文本上匹配, 只是先剔除三段, 需要限定段的模式再按匹配起点的段标记过滤 | P8.2 实现时 |
| T21 | 段的限定范围: `version`, `package`, `signature`, `ignore` (含列表模式另接受的 `ignores`, `ignoreList`) 与 `feature` 只认顶层键; `id`, `number`, `time` 只认 `build` 段内的键; 其余 13 个新别名 (`projectName`, `main` 的 7 个, `iconPath`, `signatureSchemes`, `ignoredDirs`, `features`, `featureList`) 与既有的键一样全文匹配 (三段已剔除). 理由: 兜底只处理损坏到无法自动修复的文件, 其中的括号层次不一定可靠, 只在会误配的地方 (通用词, `build` 段的短键) 依赖段的判定; 这 13 个不与 `launchConfig`, `build` 的键重名 (B.4), 与既有的键同样处理也便于说明. 既有的键与这 13 个仍会命中其他未知段中的同名键, 按 P8.3 登记 | P8.2 实现时 |
| T22 | 三段之一在文件末尾被截断 (括号不配对) 时, 从开括号剔除到文本末尾. 理由: 按结构, 开括号之后的内容都属于该段; `JsonUtils.repairJson` 也在文末补右括号, 修复后 Gson 读到的同样是 "这些键都在该段内"; 不剔除则会把该段的键 (例如 `node.permissions`) 当成顶层键, 正是 D11 要避免的 | P8.1 写反例时 |
| T23 | 新别名的模式放在对应规范键那一行 (注释 "优先") 之前, 规范键优先不变 (B.6); 同一字段的多个新别名合成一个模式 (`main` 的 7 个, `signatureSchemes` 与 `signature`, `feature` / `features` / `featureList`), 别名之间按文本中最后一处为准 (同 Gson 的 `lastOrNull`); `excludeDirs` 的 `ignoredDirs` 与 `ignore` 沿用既有 `excludedDirs` 的追加写法. `build` 段的规范键排在 `buildId` 等模式之后 | P8.2 实现时 |
| T24 | 测试放新类 `app/src/androidTest/java/org/autojs/autojs/apkbuilder/template/ProjectConfigFallbackCoverageTest.kt` (参数化, g / h / i 组与性能组 p), 不再扩 `LaunchConfigReversedAliasRoundTripTest` (那个类按 `launchConfig` 的键组织, 已有 123 例); 驱动脚本 `issue596_roundtrip_check.py` 一并运行并按组统计, 加 `--expect p8-red`; 约 1 MB 输入的耗时由性能组写进证据文件, 驱动打印 | P8.1 实现时 |
| T25 | D14 的反转义规则, 照 Gson 2.13 宽松模式: `\"`, `\\`, `\/`, `\'` 还原为该字符; `\b`, `\f`, `\n`, `\r`, `\t` 还原为对应的控制字符; 反斜杠加换行 (LF) 还原为换行; `\u` 加 4 位十六进制数还原为该 UTF-16 码元 (代理对两个码元各自还原后自然组成一个字符). Gson 遇到会抛错的写法 (其他字符前的反斜杠, 包括反斜杠加回车; `\u` 后不足 4 位十六进制数) 原样保留, 不猜测. 键名仍按原文匹配, 不反转义 (用转义写的键名不识别, 登记为 Q16). 字符串值改由扫描器按引号读出 (模式只匹配到值的开引号), 与 P8 的列表读取一样一遍读完, 不再用会回溯的正则表达式; 顺带修正以 `\\` 结尾的值 (例如 `"images\\"`) 此前被读过头的问题 (旧模式要求闭引号前不是反斜杠) | P9.2 实现时 |
| T26 | D15 的单引号字符串只从记号开头算起: 单引号前是文本开头, 空白, 或 `{`, `}`, `[`, `]`, `:`, `,`, `;`, `=` 之一 (仿照 Gson 宽松模式里结束未加引号字面量的字符), 并且其后有未转义的闭引号, 才是开引号; 否则仍是普通字符 (同 P8). 所以未加引号字面量中间的撇号 (例如 `Tom's`) 与没有闭引号的单引号不会吞掉其后的文本. 某处找不到闭引号时, 其后的单引号也找不到, 只查一次, 扫描仍是线性的. 双引号字符串的规则不变 (未闭合时到文本末尾) | P9.2 实现时 |
| T27 | D15 的匹配位置: 模式接受两种引号写的键, 键的开引号与闭引号须相同; 值也接受两种引号, 数值与布尔值两侧可有任一种引号 (同 P8 对双引号的宽容). (1) 开引号位于单引号字符串内部的键 (两种引号都算) 不计入, 扫描器为单引号字符串内部的每个字符标上新标签; (2) 单引号写的键还须位于扫描器认作键的位置 (后跟冒号, 不在双引号字符串或注释里), 所以双引号字符串或注释里写的 `'name': 'x'` 不读; (3) 双引号写的键维持 P8 的全文匹配 (Q14 = A), 不查是否在双引号字符串或注释里. 5 个通用词与 `build` 段规范键的段限定 (T21) 对两种引号相同 | P9.2 实现时 |
| T28 | D13 的段名记录: 扫描器记下顶层键中按 Gson 方式清洗后为 `launchconfig` / `launch` 或 `build` / `buildinfo` 的键的原写法 (两种引号都算, 按 T25 反转义; 值不限类型, 因为值为 null 或不是对象时 Gson 同样记录原写法), 多处时取文本中最后一处 (同 Gson 的 `lastOrNull`); 兜底读完后以规范名 `launchConfig` / `build` 交给 `recordOriginalJsonKey`, 由既有的 `toJson` 改名写回 (与 Gson 路径相同, 被改名的键移到对象末尾). 段名不做冲突检测 (唯一调用处 `fromFilePath` 传 `detectConflicts = false`). 规范写法时记录的原写法等于规范名, `toJson` 跳过, 输出不变 | P9.2 实现时 |
| T29 | P9 的测试仍放 `ProjectConfigFallbackCoverageTest`: 新增 j (D13), k (D14), l (D15), m (组合) 四组与性能组 2 例; 这四组的校验是全部关键字段与 Gson 相同, 加写回结构相同 (两条路径的 `toJson(true)` 递归按键排序后比较, 因为改名的键移到对象末尾, 多个键改名时键序可能不同), j 组与含段名别名的 m 组另断言顶层保留原段名. h 组的 `holderOf` 收紧为按原段名取 (此前兜底写回 `build` 时退而取 `build`). 驱动加 j / k / l / m 组与 `--expect p9-red` | P9.1 实现时 |
| T30 | #597 的修法: `DevPluginResponseHandler` 改为只记执行 id (新类 `pluginclient/RemoteScriptExecutions.kt`, 按 view id 存 `Int`, 不存执行对象), `stop` 到 `ScriptEngineService.getScriptExecution(id)` 查找 (引擎移除时已出表, 查不到即已结束, 什么都不停), 每次 `run` 先丢弃已结束的 id. 不改 `ScriptEngineService.onFinish` (1.7: 引擎已在 finally 中销毁), 不改 `MemoryDiagnostics` (不用 "跳过 `$remote` 来源" 之类只压掉警告的做法), 不改协议. 用 id 而不用弱引用: 结束与否由 `ScriptEngineService` 确定地给出, 不取决于 GC 时机 | P10.2 实现时 |
| T31 | #597 保持不变的行为: 同一 id 在前一个仍运行时再次 `run` 替换条目, `stop` 只停最近一次 (前一个继续运行, 由 `stopAll` 或任务列表停止); `rerun` 仍为先停后跑. 执行已登记但引擎尚未创建时 `stop` 不再抛 NPE, 改为不做任何事并忘掉该 id (修前的 NPE 被 socket 读循环吞掉, 效果同样是不停止, 1.7 末条) | P10.2 实现时 |
| T32 | #597 的验证分三层: (1) 设备脚本 `tools/issue597/protocol_run_check.py` 经 `adb forward` 连服务端模式, 逐例下发 `run` / `stop` / `rerun` / `stopAll` 与 `script.run`, 在脚本结束后 15 s 内统计 logcat 中点名该脚本的 `MemoryDiagnostics` 警告, `--expect issue` / `--expect fixed` 判定; (2) 内存门禁新增 S17: 经 `DevPluginService.responseHandler` 发送 v1 `run` (每次新 id, 与命令行客户端相同), F 模式用同一 id 的 `stop` 结束, 残留时门禁的 shark 分析给出强引用链 (修前即根因证据); (3) JVM 单测 `RemoteScriptExecutionsTest` (表里只有 id, 已结束的 id 不累积, 同一 id 替换后只停第二个). 设备用 XQ-AT72 (API 31, 与报告环境相同) | P10.1 实现时 |
| T33 | #600 的修法: 服务端监听期间注册默认网络回调 (新类 `pluginclient/ServerNetworkMonitor.kt`, 写法同客户端重连器; 只跟随可用, 丢失与链路属性变化, 不跟随能力变化, 因为 Wi-Fi 每次信号强度变化都报告一次), 事件合并 1 s 后交给纯逻辑的 `ServerNetworkFollower` (JVM 可测): 以 (默认网络, 显示地址, 是否有 IPv4) 为快照, 地址变化即发布 (`DevPluginService.listeningAddress`), 换了网络或地址且有 IPv4 时重新广播; 无网络时只发布地址. 重新广播用 `DevPluginDiscovery.reregister`: 先注销, 等系统回调 (`onServiceUnregistered` / `onUnregistrationFailed`) 后再注册, 服务名不被加冲突后缀; 等待期间再来的请求只更新端口, 等待超过 5 s 时下一次请求直接注册; 没有记录 (开关关过, 或此前注册失败) 时直接注册. 不改协议与 TXT 记录 | P11.2 实现时 |
| T34 | 网络回调随监听注册与注销, 不随 "局域网发现" 开关: 开关关闭时回调仍在, 只用于刷新显示的地址, 不注册发现服务 (`readvertiseDiscovery` 先查开关). 与 P11.2 原文 "关闭开关时注销回调" 不同, 登记为 Q34 | Q34 改选 B |
| T35 | 服务端模式显示的地址 (面板, 复制地址, 抽屉, `listeningAddress`) 改为优先 Wi-Fi 或以太网网络的 IPv4 (先默认网络, 再其他网络, 跳过 VPN), 没有时沿用 `NetworkUtils.getIpAddress()` (第一个非回环 IPv4, 也覆盖设备热点与移动数据). 修前遍历网卡取第一个, Wi-Fi 与移动数据 (或 VPN) 同时在线时可能显示另一张网卡的地址. 脚本 API (`device.getIpAddress` 等) 不变 | 维护者要求保持修前取法时 |
| T36 | 抽屉 "服务端模式" 一项显示服务端发布的地址 (`listeningAddress` 作为第三个 `combineLatest` 源, 取发布值而不在绑定时现算; 现算版在设备上出现过行内文本与模型不一致, B.9); 面板保留 6.8.0 起的每秒现算, 并订阅 `listeningAddress` 立即刷新. 启动时先发布地址再置已连接, 已连接状态不会配上次启动的地址 | - |
| T37 | 面板的 "局域网发现" 开关改调 `DevPluginService.setLanDiscoveryEnabled(Boolean)`: 写入设置 (与面板开关自身的写入相同取值), 监听期间立即注册或注销. 修前的注册 / 注销逻辑原样移入 | - |
| T38 | #600 的验证: `tools/issue600/mdns_browse.py` (只用标准库的 mDNS 浏览, 每张网卡发单播应答的查询并监听 5353, 不输出 TXT 中的设备 id) 与 `network_switch_check.py` (svc / flap / manual / none 四种换网, `--lan off`, `--peer`; 面板与抽屉由宿主脚本在主线程读 TextView, 抽屉先在主线程打开 (不点按); 观测期间设备地址变化时重测). `svc wifi enable` 后手机会加入它更优先的已保存网络, 常常不是关之前那个, 所以 svc 也产生真实的 Wi-Fi 换网 (B.9). 测试设备都没有 SIM 卡, "只有移动数据" 只由 `ServerNetworkFollowerTest` 覆盖 | 有带 SIM 的测试机时 |
| T40 | D16 的入口形式: 项目配置页工具栏溢出菜单中的一项 "改用规范键名", 只在 `project.json` 不经修复与兜底即可读出且有别名键时显示 (新建项目不显示). 点按时重新读取磁盘上的文件, 对话框按段 (project.json / launchConfig / build) 列出要改名的键, 只在值随键名改变时 (反向别名) 写出前后取值, 下方附兼容说明; 宽度放得下时为三列表格, 放不下时每键两行, 不在单词中间折断. 确认后在 io 线程写回 `toJson(true)`, 页面的内存配置也改用规范键, 页面中未保存的编辑不写入 | Q40 改选 |
| T41 | 只允许正常读取 (Gson 宽松模式) 能读出的文件改用规范键名 (`ProjectConfig.fromJsonForCanonicalKeys`): 经 `JsonUtils.repairJson` 或正则兜底才能读出的文件不显示入口, 点按时提示先修正. 修复会在读取前改文本 (在冒号后插入引号, 可能改变取值), 兜底只读它认识的键, 按它们的结果改写会改动键名以外的内容 | 维护者要求损坏文件也能改用 |
| T42 | 什么算别名键: `mOriginalJsonKeys` (顶层, launchConfig, build) 中原键名与规范键不同的项, 含大小写与分隔符变体 (`version_code`, `Launch`) 与段名别名; node / bun / agent 段区分大小写且没有别名, 不受影响. 同一键多种写法同时出现时按读取生效的那个 (JSON 中最后出现的) 写出, 其余写法与正常保存一样消失; 未知键删除与默认值写出也与正常保存相同 | 需要保留未知键或重复写法时 |
| T43 | P12.1 检索到的其他旧键一并改为规范键: "协程" 2 个样例的 `ignore` 改为 `excludeDirs`, `assets-inrt/project/project.json` 的 `build_id` / `build_number` / `build_time` 改为 `id` / `number` / `time`; 这两处不是 PR #599 的内容, 不写 changelog (内置文件, 用户不可见的写法变化) | 维护者要求另写 changelog |
| T44 | 测试分工: `ProjectConfigCanonicalKeysTest` (androidTest, 参数化 99 例, 理由同 T2) 并入往返驱动 `tools/issue594/issue596_roundtrip_check.py` 的 u 组, 只在 `--expect fixed` 时运行; `Issue598ProjectConfigPageDeviceTest` 与驱动 `tools/issue594/issue598_page_check.py` 测样例读取, 菜单可见性, 页面改写 (截图, 确认按钮以编程方式点击: 这是本应用自己的对话框, 不是系统或权限对话框) 与打包对比 (`--package`, 需要官方签名的 release 模板插件, 用克隆中 `:plugins:apk-builder-template:assembleRelease` 的产物; 模板发布目录的 1.2.26 (为 6.8.0 构建) 打包返回状态 100) | 改为 JVM 测试时 |
| T45 | 署名与贡献表 (D17): P12.1 的提交带 Co-authored-by; 宿主 changelog 的两条 improvement (样例, 稳定模式复选框) 带 `(by X-SCI-TECH)` 与 issue #598 / pr #599 引用, 新入口的 feature 只带 issue #598 (入口不是 PR 的内容); README 贡献表通过 `CREDITED_PULL_REQUESTS` 计入 #599 (1 笔提交, 2026-11-14T04:37:45Z, gh 只读核实), 不依赖 PR 在 GitHub 上的状态 | 维护者改为合并 PR 时去掉该项 |
| T46 | 回复草稿放第二期共享笔记目录 `C:/Users/wu2du/AppData/Roaming/MultiDeskClaude-Profiles/by-z425-gmail/side-session-notes/local_d691762c-8df5-4842-9742-f2486e696ca0/` (T51 所指的第一期目录在本机找不到); 2026-11-26 起草稿统一在 `.claude/boards/notes/issues/replies/` (工作区根目录下, 从本仓库看是 `../.claude/boards/notes/issues/replies/`), 索引 `README.md` 汇总每份草稿的对象, 建议动作与发出前要完成的事 | - |
| T50 | P13 的打包对照不经界面: 6.8.0 由宿主脚本调用 `RemoteApkBuildClient.buildBlocking` (`@JvmStatic`, 与 issue594 的生产者同一入口), 6.7.0 照 `BuildActivity.callApkBuilder` 直接调 `ApkBuilder`; 宿主与插件一律用 GitHub 发布版, 在本会话新建的临时 AVD 上做, 不动维护者的真机. 脚本与结果留在本主题共享笔记目录 (看板头部) 的 `issues-triage-probes/`, 供后续修复卡片复用 | 后续卡片需要真机或 ColorOS 实测时 |
| T51 | P13 的回复草稿按卡片放本主题共享笔记目录 (`AppData/Local/Claude-Data/claude_pzs8sxrjxfjjc/side-session-notes/local_0497c609-.../`, 看板头部), 与 P14 / P16 / P17 的草稿同处. 该目录 2026-11-15 14:30 由 issues-stone-headers 重新建立, 第一期的 `issue-594-reply.md`, `issue-596-reply.md` 与 `docs-flow.md` 已不在其中, 本机其他位置也没有找到 | 调度会话另定目录时 |
| T65 | #575 的问题在两个插件仓库已于 2026-09-15 修复 (v3 `f43de3d`, v6 `aef1f8c`, "fix(jni): bound local references and release UTF-8 conversion resources"): `OcrResultUtils.cpp` 的全部局部引用经 `include/JniUtils.h` 的 RAII `ocr::jni::LocalRef` 管理 (析构时 `DeleteLocalRef`, 异常路径也释放), ArrayList / Point / TextBlock 三个类与构造方法, `add` 每次转换只查一次 (`initJavaTypes`, 不做全局引用以免延长类加载器的生命周期), 返回给 Java 的结果经 `release()` 交给调用方. 调研笔记的 "0 处 `DeleteLocalRef`" 只 grep 了 `OcrResultUtils.cpp`, 释放在头文件里. 因此 P14.2 不再改代码, 验收改为对现行代码 (v3 `617d1c7` / v6 `e4bd546`, 均与 origin/master 同步) 取证. 修复首次公开于 1.0.5 (2026-09-20, GitHub Release 与官方索引 versionCode v3 30 / v6 32); 更新日志把它记在未单独发布的 v1.0.4 下, 已引用 `issue #575` | P14.1 核实时 |
| T66 | P14.4 不备补丁版本, 不改版本号与 changelog: 没有可发的代码改动, 1.0.4 条目已写明 Android 7.x 与 `issue #575`. 卡片的 "是否现在发布" 不再适用, 改由 Q60 请维护者确认 | P14.4 |
| T67 | 取证分三层: (1) 临时探针 (不入库, 保留在第二期共享笔记目录的 `issue-575-probe/`): 用真实 `JNIEnv` (不经代理) 驱动 v1.0.0 与 HEAD 的 `OcrResultUtils.cpp` (只编这一个文件与探针; 修前代码的 ONNX Runtime 头文件路径用 shim 补齐), `ramp` 逐块增加到溢出, `digest` 对结果的全部字段 (OcrResult 4 个字段, 每块的文本, 4 点坐标, boxScore, angleIndex, angleScore, angleTime, charScores, crnnTime, blockTime) 求 FNV-1a 64 比较修前修后, `capacity` 用 `NewLocalRef` 探各版本的表上限; (2) 仓库自带 `tools/jni/run_jni_tests.py` (CheckJNI 下代理计数并注入失败); (3) 宿主 6.8.0 发布包 + 插件 1.0.6 发布包经 `ocr.rapid.detect` 端到端. 设备只用只读 AVD (API 24 / 25 / 27 / 35), 不占真机 | P14.1 / P14.2 |
| T70 | P16 (3-Stone AI #1) 请求头的限额与校验: 每个服务最多 16 条; 名称 1 - 64 字节, 只允许 RFC 9110 token 字符, 不区分大小写唯一; 值 1 - 1024 字节, 只允许 0x20 - 0x7E (去首尾空白, OkHttp 也拒绝非 ASCII 值), 禁止 CR / LF / NUL; 全部自定义头合计不超过 8 KiB. 依据: OpenCode Go 接受 1024 字符的值 (research-03 2.2). 供 3-stone 新一期使用 | 3-stone 新一期写 codec 之前 |
| T71 | P16 profile schema 6 按需写: 没有服务用自定义头时仍写 schema 5 (降级到 1.7.0 照常读; 现有严格编码遇未知键整份拒绝, research-03 1.2), 有则写 schema 6, `headers` 键只出现在有请求头的服务上 | 同上 |
| T72 | P16 保密值存储: 一个服务的全部保密值合成一条 Android Keystore 加密记录, 记录 ID `<profileId>.headers` (现有 ID 格式允许, 存储层不改); 删除服务, 复制, 导入, 改提供方或主机时与 API Key 同步清除; "清除 API Key" 不动请求头 | 3-stone 新一期实现 registry 之前 |
| T73 | P16 会话号派生: `ses_` + SHA-256("3-stone/x-session/v1" NUL profileId NUL 对话键) 的前 32 位小写十六进制; 对话键: 聊天 = conversationId, 摘要检查点 = 所属 conversationId, 脚本持久会话 = persistentSessionId, 连接测试与一次性请求 = 每次随机 UUID; 经 `AiBackendSessionRequest` 新增的可选字段传到 `OnlineAiSession`. 依据: 聊天的后端会话会因压缩, 换模型, 重启而重建 (research-03 1.6), 按 `createSession` 生成做不到 "每个对话稳定"; Q69 选 B 时派生输入加 modelId | 3-stone 新一期实现会话贯通之前 |
| T74 | P16 验收不用真实密钥: 单测用假 `Call.Factory` 截获请求头; 真机用无效占位密钥测试连接 OpenCode Go, 400 MissingSessionID 变 401 即证明头已送达 (2026-11-15 已用 curl 验证此法, research-03 2.2) | 3-stone 新一期实现之前 |
| T75 | D18 的键名比较: 扫描器为每个键记下 Gson 读出的名称 (加引号的按 T25 反转义, 未加引号的为原文) 与按 `FuzzyDeserializer` 方式清洗后的名称 (只保留 ASCII 字母与数字, 转小写); 兜底的每条规则改为在清洗后的名称集合里查找 (规范键与别名, 列表键另含单数与 `List` 后缀), 不再用正则表达式匹配键名原文. 段名 (`launchConfig` / `launch`, `build` / `buildInfo`, `node` / `bun` / `agent`) 同样按清洗后的名称比较; 记录段名原写法 (D13 / T28) 时记反转义后的名称, 与 Gson 记下的相同. 依据: Gson 先解码键名再清洗比较, 只有这样两条路径的键集合才一致 | 6.8.1 发布前 |
| T76 | D18 / D19 的键的认定: (1) 扫描在结构中找到的键是后跟冒号 (中间可有空白与注释) 的字符串或未加引号的字面量. 双引号字符串里被转义的引号属于该字符串, 所以 `"a\"name":` 只是键 `a"name`, 不是 `name`; 未加引号字面量中间的引号是普通字符, 所以 `x"name":` 是键 `x"name"`. (2) 结构之外 (注释里, 引号不配对之后) 的双引号键仍按 P8 计入 (Q14 保持现状): 一对相邻的双引号, 内容不含空白与 `{ } [ ] : , ; '`, 其后是冒号且该冒号不在扫描找到的键之后; 这类键的标签是 `NOT_A_KEY`, 只供不限位置的规则使用. 依据: 维持 P8 / P9 对损坏文件的宽容, 同时不让转义引号或字面量里的引号凭空造出键 | 6.8.1 发布前 |
| T77 | D19 的字面量规则 (照 Gson 2.13 宽松模式): 未加引号的字面量是一串连续的字符, 不含 `/ \ ; # = { } [ ] : ,`, 空格, 制表符, 换页符, 回车与换行 (共 16 个), 所以其中的引号与撇号是普通字符. 字符串类型的键: `true` / `false` (大小写不限) 读作小写的 `"true"` / `"false"`, 其他字面量 (包括数值) 读作原文; `null` (大小写不限) 不算值 (Q79); 后跟冒号的字面量不算值, 它是下一个键 (例如 `name: version: 1` 里 `name` 没有值). 布尔类型的键接受大小写不限的 `true` / `false`, 与 Gson 相同. 未加引号的段名同样参与 node / bun / agent 的剔除与 `launchConfig` / `build` 段的识别. 依据: D19 要求规则与 Gson 一致 | 6.8.1 发布前 |
| T78 | 数值 (`versionCode`, `build.number`, `build.time` 等) 仍是可选的引号, 一个或多个 ASCII 数字, 可选的引号, 不检查其后的内容, 与 P8 起的模式相同; 全角数字等其他 Unicode 数字不算. 依据: 旧模式的 `\d` 不带 `UNICODE_CHARACTER_CLASS`, 只认 ASCII 数字, 本期不改数值规则 | 6.8.1 发布前 |
| T79 | P15 的测试: `ProjectConfigFallbackCoverageTest` 加 n 组 (D18, 9 例) 与 o 组 (D19, 12 例), 同一输入分别经兜底与 Gson 读取, 比较全部关键字段与写回结构 (与 j - m 组相同, 走 `verifyAgainstGson`); 反例写在同组 (三段的转义段名与未加引号的段名, 字符串值里的冒号与逗号, 被转义的引号, 字面量中间的引号). 往返驱动加 `--expect p15-red`, 列出修前应失败的 n / o 用例 (P15_RED), 更早的各个预期下 n / o 组的预期与 p15-red 相同. JVM 单测 `ProjectConfigFallbackScannerTest` 加转义键名, 未加引号的键, 值与段名, 字面量的结束字符, 关键字与 null 的用例 | 6.8.1 发布前 |
| T80 | P18.3 核实: 3-Stove Agent #1 的修复 (插件 `9ee5b47d`, 随 v1.4.1 于 2026-11-19 发布, versionCode 458) 不依赖宿主 6.8.1: v1.4.0 / v1.4.1 的 manifest 与官方索引 1.4.1 条目的 `requiresHostVersion` 都是 5298, 插件 ROADMAP P25.2 写明宿主与 3-Stone AI 无改动, 报告者在 6.8.0 (6640) 上更新插件即生效. 3-stone 看板 Q21 (D109) 等处 "依赖宿主 6.8.1" 的说法只适用于 1.4.1 中的其他改动 (P22 等), 对这项修复不成立; 本主题不改 3-stone 看板, 由调度会话转告 | 3-stone 主题另有依据时 |
| T81 | P18.4 文档站改动分三笔提交 (内容; 离线 HTML / JSON / 搜索索引; versionCode), 离线文档插件一笔; 完整流程写进 `../.claude/boards/notes/issues/docs-flow.md` (替代 T51 所说丢失的第一期同名文件). `api/qa.md` 新增小节会让其后各节的离线锚点 `qa_N` 顺延, 引用它们的离线页 (本次是 `projectConfig.html`) 随之重新生成; 已检索各仓库, 没有写死这些锚点的地方 | 以后改 qa 时照此核对 |
| T85 | P19 的版本口径: 以已发布 tag 为准 (宿主 `v6.8.0`, 插件与工具各自最近的 tag, research-06 第一节), 用 `git grep <模式> <tag>` / `git show <tag>:<路径>` 读, 不切分支, 行号是 tag 里的行号; 只在本地的提交 (宿主 6.8.1 的 screen-capture 主题, 插件领先的提交) 单列; 没有 tag 的仓库读 HEAD 并写明 | P19 |
| T86 | P19 "无人操作时能否反复" 的判定: 触发者不是当场在手机上操作的人就算无人操作, 包括此前已配对的 MCP 客户端, 已建立的 VSCode 连接 (含宿主启动时自动恢复), 定时任务与事件触发, 模型运行的脚本; 每次都要用户在手机上点按的入口 (3-Slate 内录, 3-Color Picker 取色, WebView 屏幕共享) 算不能. 新客户端的配对确认与 "投影媒体权限" 的开启本身不算触发 | P19 |
| T87 | P19 不用设备: 系统界面 (授权框文案, 录屏指示, "投影媒体权限" 免弹框是否在各系统上都有效) 以代码与 screen-capture 主题既有的真机记录为依据, 未在真机核对; research-06 与回复不写具体厂商的界面 | 维护者要求真机复现时 |
| T88 | P19 的回复草稿放本主题共享笔记目录 `../.claude/boards/notes/issues/replies/issue-601-reply.md` (同 T51), 每段说法标出 research-06 的小节, 发布前删去; 不承诺修复与版本 (Q87 - Q90 的改动不写进回复). 6.8.1 的 "停止" 按钮已实现 (4ec495e09, screen-capture P5.5, 有真机验收, changelog 与文档站都已写), 2026-11-26 维护者要求落地时核对后, 草稿由 "下一个版本计划" 改为 "即将发布的 6.8.1 已加入", 并写明停止后再次截图会重新申请 (开着 "投影媒体权限" 时不弹框, 只重新出现录屏指示); 6.8.1 发布后再回复时改成 "6.8.1" | 维护者发布回复前 |
| T90 | P20 只用模拟器复现 (Q76 A): 预置 AVD_API_33 (Android 13, x86_64, `-read-only`, adb root) 在构建工作机上运行; 宿主 6.8.0 用发布版 x86_64 安装包 (`app/app/releases/autojs6-v6.8.0-x86_64-b9726f1e.apk`, versionCode 6640), 6.8.1 用本地 master 的 debug x86_64 构建 (6642, 含 P20 的改动), MCP Server 用 1.3.1 (266) 发布版. 没有魅族真机, 回复与本文都不写 Flyme 的设置名称与路径 | 维护者要求真机复现时 |
| T91 | "关联启动拦截" 用 root + `/data/system/ifw` 规则拦截 MCP Server 的两个服务来近似 (脚本的 blocked 情形, 结束时删除规则); API 33 上它让 bindService 抛 SecurityException, 不是返回 false. 魅族的真实拦截方式未知 (Q96), B.18 的 "拦截" 一行只代表 IFW 这一种 | 拿到 Flyme 的信息或真机时 |
| T92 | MCP 设置入口 (长按抽屉标题, 插件中心的设置入口) 判断插件是否启用的口径与抽屉, 插件中心一致: 没有启用记录时按 `PluginDefaultEnabledPolicy` (官方签名默认启用), 有记录时按记录 (`McpServerSettingsLauncher.opensPluginSettings`). 插件中心对全新安装且已显示为启用的官方插件不写记录 (`scheduleAutoEnableAfterInstall`), 不改它 | 插件中心改为总写记录时 |
| T93 | 抽屉的拦截提示 (Q92 A) 只认 `PluginBindRefusedException` 与因果链里的 `SecurityException` (最多查 8 层), 不按厂商判断; 提示点名 vivo / ColorOS / Flyme, 不写具体的设置路径 (各系统与版本不同, 没有真机核对); 带中性按钮 "打开 "设置"" (应用信息页), 与 "已被强行停止" 共用同一按钮 | 拿到各系统确切的设置路径时 |
| T94 | P20 的回复草稿放本主题共享笔记目录 `../.claude/boards/notes/issues/replies/mcp-server-issue-3-reply.md` (同 T46 / T88). 未验证的做法 ("先打开插件自己的设置页") 写成 "可以试一下", 不写日期, 修复写作 "下一个版本 (6.8.1)"; 回复不依赖 6.8.1 已发布 | 维护者改稿时 |
| T95 | P21 (Q61 A) 审计的 15 个文件全部无问题: 10 个插件不改代码, 不出版本, 不写 changelog; 为这张卡预留的 Q97 - Q101 与 T96 - T99 不使用. 结论以各仓库 2026-11-26 的 HEAD 为准 (research-07 第一节列出 hash), 之后新增或改动的 JNI 代码不在结论内 | P21.4 |
| T105 | D22 的拒绝记录只由自动申请设置: `captureScreen()` 在后台线程没有捕获器时代脚本发出的申请 (`ScreenCaptureAutoRequestGate.requestAutomatically`) 被拒绝或超时才记录. 显式 `requestScreenCapture()` 不经门闩, 被拒绝或超时照旧应答 false 或抛出, 不设记录 (次数由脚本自己控制); 任何一次申请 (显式或自动) 成功都清掉记录. 记录属于一次执行 (脚本运行时的 `runtime/api/Images.java` 持有一个门闩), 新的一次执行重新允许自动申请 | 6.8.1 发布前 |
| T106 | D22 的 "超时" 指 `ScreenCaptureRequester` 为授权界面与其前台服务各等待 5 秒后的 `TimeoutException` (在原因链中查找), 或 `Images.java` 报告的 `TIMED_OUT` 结局; 其他失败原样抛出, 不记录. 被撤回的申请 (`stopScreenCapture()`, 脚本退出, 租约无法保留) 与拒绝一样应答 false, 但不记录: `Images.java` 在等待者得到应答之前用 `onRequestEnded` 报告每次申请的结局, 门闩据此区分两者 | 6.8.1 发布前 |
| T107 | 第一次自动申请被拒绝或超时也抛出同一个说明原因的异常 `ScreenCaptureAutoRequestRefusedException` (`SecurityException` 的子类, 原有的 catch 仍能接住), 取代此前的 "缺少屏幕捕获权限"; 消息两条 (被拒绝 / 超时), 都写明可以显式调用 `requestScreenCapture()` 重新申请. D22 只改宿主 Rhino 的 `captureScreen()`: Node 的 `captureScreen` 兼容层本来就要求已有授权, Bun 只有显式申请, MCP Server 与 3-Stove 的回退不经这里 (MCP 的冷却归 P24, D20) | 6.8.1 发布前 |
| T108 | D23 的捕获者名称在申请或加入租约时取一次 (`ScreenCaptureLease.displayName`): Rhino 执行用来源文件名 (`source.fullName` 的末段, 空时 ownerId), Node / Bun 经能力代理用来源文件名 (空时 "<引擎>:<执行 id>"), 网页 `getDisplayMedia` 用页面标题 (空时 "web:<id>"); MCP Server 写成 "<最近一次请求的客户端名> (MCP Server)" (客户端名超过 64 个字符截断), 没有客户端名时 "MCP Server"; 3-Stove 为 "3-Stove Agent". 无障碍不可用时为单次截图临时建立的租约不列出 (否则每截一次图通知变两次) | 6.8.1 发布前 |
| T109 | D23 的 "等 N 个" 中 N 是捕获者总数 (含第一个, 同名的不去重), 英文为 "and others (N in total)"; 顺序按加入的先后. 参与者变化时 `ScreenCapturerForegroundService` 合并 300 ms 内的变化再更新, 内容不变时跳过, 通知带 `FLAG_ONLY_ALERT_ONCE`, 更新不再提醒; 没有捕获者名称时正文保持原样 | 6.8.1 发布前 |
| T110 | P24 冷却按 MCP 会话计: 键为会话 id, 没有时退回客户端名 (`CatalogToolExecutor` 既有的会话键); 只记最后一次拒绝的时间与种类 (被拒 / 超时), 不记授权布尔值 (插件 AGENTS.md: 宿主在会话内复用授权); 每次访问时清掉超过 60 秒的项, 会话结束不另清理. 冷却只拦 `media_projection.requestScreenCapture`, 所以 `screen_capture` 与以 `image: "screen"` 为输入的 `ocr_recognize`, `barcode_detect`, OpenCV 找图工具共用同一冷却 | MCP Server 1.4.0 发布前 |
| T111 | 冷却期间的授权请求仍以 `requireExistingPermission` 问宿主一次 (限时 5 秒, 宿主不弹框): 能加入别的脚本或页面已持有的投影就结束冷却并照常截图; 同一会话任一截图成功 (例如期间开了无障碍服务, `accessibility.screenshot` 成功) 也结束冷却; 无障碍截图返回的 `fallback` 标记不算成功 | MCP Server 1.4.0 发布前 |
| T112 | 错误沿用插件既有的码: 被拒 `CAPABILITY_DENIED`, 超时 `TIMEOUT`, 都带 `retryAfterMs` (刚被拒时 60000, 冷却中为剩余毫秒数); 文案英文, 刚被拒时写 "this MCP session does not ask again for 60 s", 冷却中写 "N s ago; ... within 60 s"; hint 建议开启无障碍服务 (Android 11+ 截图不需授权) 或 N 秒后重试, 超时另提示先解锁手机. 宿主返回的其他授权失败 (缺前台服务权限等) 不冷却, 工具仍用自己的提示 | MCP Server 1.4.0 发布前 |
| T113 | D21 的说明只写在 `screen_capture` 的工具说明 (OCR 与找图工具不重复; 工具目录快照随之更新) 与 README FAQ 第 11 条; 不进应用内说明 (`instruction_faq` 已是上限 4 条). 投影的结束方式以宿主代码为准: 关抽屉 "MCP 服务器" 开关, 插件进程结束, 点通知的 "停止" (宿主 6.8.1, `4ec495e09`); 断开客户端不结束 (与 Q88 选项 A 原文不同, 见 Q112) | MCP Server 1.4.0 发布前 |
| T114 | 设备证据脚本叫 `tools/evidence/consent_cooldown.py` (插件 ROADMAP 有自己的 P 编号, 不用 P24 命名以免混淆), 超时变体在工作机 AVD 上无人值守跑, 拒绝变体在真机上由维护者点. README 的 Flyme 排障条目按 P22 笔记 1c (Flyme 8.1.9 实测) 写, 注明 "Flyme 8 实测"; 提示文字写 "无法连接插件或连接被系统拦截" 两种 (6.8.0 / 6.8.1, 后者按 T93 推断, P22 1d 写成后核对) | P22 1d 写成时 |
| T115 | D24 的判定: "官方" 是对话框打开时读到的签名状态 (`PluginTrustManager.resolveTrustInfo`, 读不到时用条目携带的) 为 `OFFICIAL`, 与 `PluginDefaultEnabledPolicy` 相同; "被系统拦截" 是错误码 `BIND_SECURITY_EXCEPTION` (原因链 8 层内有 SecurityException, 或文本带 "bindService SecurityException"), D26 的 `PluginBindDeniedException` 包装之后仍成立. 本地化在显示时做 (ViewModel 探测, 启用, 发现三处的 mappedError 与 Fragment 的启用失败), 不改 `AidlPluginHost` 与 `PluginAutoWake`. bindService 返回 false (`PluginBindRefusedException`, `BIND_FAILED`, Flyme / ColorOS 的拒绝) 不在 D24 之内, 见 Q118 | 6.8.1 发布前 |
| T116 | D24 的对话框: 异常信息为系统 SecurityException 的类名与消息 (只有文本的错误为去掉宿主通用权限建议后的原文), 复制按钮复制这段; 提示为 `hint_plugin_bind_blocked_by_system` (抽屉 `prompt_mcp_server_bind_blocked` 的措辞, 插件名为参数); 能激活时 "激活" 仍是主按钮 (既有规则), 否则 "打开 "设置"" 打开插件的应用信息页 (`IntentUtils.launchAppDetailsSettings`; Flyme 后台管理页见 Q117). 第三方插件与其他错误码的对话框不变 | 6.8.1 发布前 |
| T117 | D25 的存储: 键族 `key_$_suspended_plugin_reason_$_<包名>` (字符串, 命名存储 `plugin_center_enable_state`), 内容为错误码名, 换行, 消息 (截到 2000 字符); 只在挂起发生时与挂起同一次 commit 写入, 已挂起时保留第一次的原因; 挂起被清 (用户打开, 下一次发现连上后自动恢复, 用户的开关决定) 时一并删除; 设置导入导出随其插件的启用状态一起 (`classification.json`, `SettingsImportTargets`). P25 之前的挂起没有原因, 读作 UNKNOWN, 显示 "无法连接"; 不认识的错误码名 (更新的宿主写入) 保留消息 | 6.8.1 发布前 |
| T118 | D25 的显示: 原因行按错误码, `BIND_SECURITY_EXCEPTION` 为 "已暂时关闭: 连接被系统拦截", 其他为 "已暂时关闭: 无法连接"; 宽单元 (有开关) 用下载状态行的位置 (最多 2 行, `colorCaution`), 只在显示原因时可点; 窄单元 (约 260dp 以下, 无开关) 在标题旁显示 ENABLE_FAILED 警告图标, 无障碍描述为 "<标题>: <原因行>"; 点按打开详情对话框 (标题 "已被插件中心暂时关闭", 说明, 异常信息, 官方被拦时另有提示与 "打开 "设置"", 复制 / 关闭). 用户自己打开失败的插件仍是手动关闭, 不显示原因行. 只在列表项的数据与绑定里加内容, 不动 multi-column 的布局框架 | 6.8.1 发布前 |
| T119 | 自动暂停发生在列表下一次加载 (下拉刷新, 宿主重启, 偏好变化, 返回时的刷新) 的发现失败时, 不在抽屉启动失败的那一刻 (既有行为, 不改). 设备脚本 `tools/plugin-center/suspension_check.py` 因此在抽屉失败后下拉刷新, 一次一拉, 先关掉误开的详情对话框 | 6.8.1 发布前 |
| T120 | D27 的列表项 (照 Gson 2.13 宽松模式): 每一项是双引号或单引号字符串 (按 T25 反转义), 或未加引号的字面量 (T77 的 16 个结束字符); 字面量 `true` / `false` (大小写不限) 读作小写, 其他字面量 (包括数值) 读作原文, 关键字 `null` (大小写不限) 跳过. 项之间用 `,` 或 `;` 分隔, 记号之间可有空白与注释 (`//` 与 `#` 行注释, 块注释); 空白只有 Gson 认的空格, 制表符, 换行与回车, 换页符结束字面量但不是空白, Unicode 空格 (例如不换行空格) 属于字面量. 空项 (两个分隔符相连, `[` 之后或 `]` 之前紧跟分隔符, 包括末尾多余的逗号) 跳过 (Q122). 依据: D27 要求与 Gson 宽松模式一致; 60 万个随机列表与 Gson 2.13.2 对照, 只有 T25 的转义 (Gson 报错的写法原样保留) 与 Q122 的跳过不同 | 6.8.1 发布前 |
| T121 | Gson 拒绝的列表不读: 项是嵌套的列表或对象, 项后面不是分隔符或 `]` (冒号, `=`, 另一项, `/`, `\`), 引号或块注释没有闭合, 或文本在 `]` 之前结束时, 整个列表不读, 同一规则里写在前面且能读出的同名键或默认值生效 (与 T75 "取最靠后且值能读出的一个" 一致). Gson 对这类输入整体报错; 兜底只放弃这一个列表, 不影响其他键. 所以不加引号的路径在 `/` 处结束, 其后不是分隔符, 这个列表不读 (含 `/` 的路径仍须加引号) | 6.8.1 发布前 |
| T122 | 项全部被跳过的列表 (例如 `assets: [null, ,]`) 读作空列表, 算作读出了值, 写在前面的同名键不再生效, 与 `assets: []` 相同. 依据: Gson 对这类列表读出只含 null 元素的列表, 同样覆盖前面的值; 只是元素不同 (Q122) | 6.8.1 发布前 |

---

## 4. 红线

- R1 宿主仓库只本地提交, 不推送, 不切分支; 共享工作区只提交自己的文件. strings 与 `.changelog/lang_*.json` 可能有其他会话未提交的改动, 只暂存自己的 hunk (`git hash-object -w` + `git update-index --cacheinfo`, 或 `git apply --cached`), 不代别人提交也不回退别人的改动.
- R2 截图相关文件 (`core/image/capture/` 等, 以 `docs/screen-capture/ROADMAP.md` 的文件地图为准) 由 screen-capture 主题负责. D8 之后, P7.4 可以改 `core/image/capture/ScreenCaptureRequester.java` 与 `ScreenCapturerForegroundService.kt`, 条件是动手前核对 screen-capture 看板的当前批次, 锁表尾部, `git status` 与 `git log -5 -- <这两个文件>`: 文件有未提交改动, 或有在途子会话声明占用时不改, 用选择题问维护者 (等对方提交后再做 (推荐) / 把这一行移交给 screen-capture 主题 / 这一行不做). 其他截图相关文件仍不改.
- R3 真机: 用前在锁表登记, 用完写释放行; 装机前备份原包 (md5), 测后装回; 测试改过的设置测后还原; 手机上的对话框 (授权, 安装确认等) 由维护者点按, 不用 `input tap` 或解析 `uiautomator dump` 代点.
- R4 不改变 "写回时保留用户原键名" 的行为与 `detectConflicts` 的语义; 不自动改写已被翻转的旧 `project.json` (T9).
- R5 `permissions` 的替换语义不变: 除前台服务 2 项外, 其余权限照用户清单裁剪; 不把 13 项默认权限整体并回.
- R6 宿主构建前与其他会话协调 (Gradle 守护进程与设备占用); 不用 `gradlew --stop`; 自己启动的守护进程在会话结束时按 PID 结束.
- R7 文档站与离线文档插件只本地提交, 不推送 (内容描述 6.8.1 的行为, 推送时机由维护者随 6.8.1 发布决定).
- R8 多语言文案一次写全, 完成后运行仓库的检查 (`.python/check_translations.py`, `.python/generate_markdown.py --check`, `ApplicationTextPunctuationTest`) 并把结果写进汇报; 失败只因此前积压时注明是积压.
- R9 会话不在 GitHub 上发言, 不关闭 issue (D5). 已跟踪文件里只写 issue 编号与 GitHub 公开的报告者用户名, 不写其他个人信息.

---

## 5. 阶段任务

### P1 issue #596 反向别名往返 (D3; 宿主; 无需真机, T2 改用 androidTest 时需任一设备)

- [x] P1.1 先红的往返测试 (T2). 用例矩阵: (a) Gson 路径: 5 个反向别名 x 取值 true / false, 共 10 例; (b) 正则兜底路径: 现有的 3 个反向别名 x true / false, 共 6 例; 每例断言 "读取 -> `toJson(true)` -> 读取" 后: 键名仍是原别名, JSON 里的值等于原值, 内存字段等于第一次读取的值, 且连续保存 3 次结果稳定. (c) 对照: 正向别名 (`showLogs`, `displayLogs` 等) 与规范键各取 true / false, 往返不变. (d) `detectConflicts` 为 true / false 时的既有行为各 1 例 (原键与规范键同时存在). 验收: 在基线代码上 (a) (b) 中会翻转的用例失败, (c) (d) 通过; 失败与通过的用例数写进本条.
  - 结果 (2026-11-12, issues-host): 测试为 androidTest `app/src/androidTest/java/org/autojs/autojs/apkbuilder/template/LaunchConfigReversedAliasRoundTripTest.kt` (参数化 48 例). 按 T2 改用 androidTest 的原因: `LaunchConfig` 构造时经 `GlobalAppContext.get()` 取 `slug` 默认值, JVM 单测里无法满足, 且不为测试改生产代码. (c) 为 10 个正向别名 + 5 个规范键, 各取 true / false, 共 30 例; (b) 经反射调用 `ProjectConfig.tryReadCrucialData` 走正则兜底. 驱动脚本 `tools/issue594/issue596_roundtrip_check.py` (安装, 运行, 汇总, 可存 (c) (d) 的输出供修后逐字节比对).
  - 基线 (HEAD `4b80cba7ed` 的隔离克隆, debug 6640, XQ-AT72 / API 31): (a) 10 例全部失败, (b) 6 例全部失败, (c) 30 例全部通过, (d) 2 例全部通过; 合计 48 例中失败 16, 通过 32, 与预期一致 (脚本 `--expect baseline` 判定 PASS). 失败信息均为第一次保存后原键的值被反转 (例如 `hideLogs` 由 true 变 false). (c) (d) 的 32 份输出已保存, 供 P1.2 比对.
- [x] P1.2 修复 (T1). 验收: P1.1 全部通过; (c) (d) 的输出与修复前逐字节相同; `ProjectConfig`, `BuildInfo`, `RemoteProjectConfigCompatibilityTest` 仍可编译且该测试通过 (设备测试, 与 P2 的设备时段合并跑也可以); 本地提交.
  - 实现 (按 T1): `FuzzyDeserializer.kt` 的 `OriginalJsonKeyAware` 增加三参数 `recordOriginalJsonKey(canonicalKey, originalKey, isReversed)`, 默认实现委托原两参数方法, 所以 `BuildInfo` 不用改. Gson 路径读到反向别名时传 `isReversed`. `LaunchConfig.kt` 另存反向键集合, 同一规范键以最后记录的原键为准. `applyOriginalJsonKeys` 写回反向别名时, JSON 布尔值取反, 其他类型原样搬. `ProjectConfig.java` 正则兜底的 3 个反向别名 (`hideLogs`, `hideLogShortcut`, `hideSettingsShortcut`) 改用多一个 `isReversed` 参数的 `setFieldForBooleanIfMatchesWithKey`, 按反向记录.
  - 修后 (同一设备, 同样的隔离克隆构建方式, debug 6640): 48 例全部通过 (B.1). 脚本 `issue596_roundtrip_check.py --expect fixed --compare` 判定 PASS, (c) (d) 的 32 份输出与修前逐字节相同. `ProjectConfig` 与 `BuildInfo` 随 `assembleAppDebug` 编译通过. `RemoteProjectConfigCompatibilityTest` 1 / 1 通过 (P4.3 回归时一并跑). 本地提交见 P4.3.
- [x] P1.3 写回调用点核对. 逐一确认 1.1 列出的 5 处 `toJson` 调用点都经过修复后的路径, 并为 `cloneForRemoteRequest` 加 1 例测试: 含反向别名的配置克隆前后 5 个可见性字段相等 (在基线上先确认它是否翻转, 结果写进本条, 因为这决定 issue 回复里 "首次打包是否已受影响" 的说法). 正则兜底缺少的别名模式 (`hideSplash`, `hideLauncher` 等) 属于读取侧的既有差异: 核实触发条件后按待决登记规则写进附录 C, 不在未登记的情况下扩大读取侧行为. 验收: 调用点清单与测试结果写进本条.
  - 调用点 (路径相对 `app/src/main/java/org/autojs/autojs/`, 行号为修后): (1) `ui/project/BuildActivity.java:1007`, 打包页保存 `configToPersist.toJson(true)`. (2) `ui/project/ProjectConfigActivity.kt:193`, 项目配置页保存 `toJson(true)`. (3) `model/project/ProjectTemplate.java:28`, 新建项目 `toJson(true)`. (4) `apkbuilder/template/RemoteProjectConfigUpdater.kt:33`, `toJson(false)`. (5) `apkbuilder/template/RemoteApkBuildRequestPreparer.kt:436`, `cloneForRemoteRequest` (第 205 行调用) 先 `toJson(false)` 再读回. 5 处都经 `ProjectConfig.toJson(boolean)` (`ProjectConfig.java:791`) -> `applyNestedOriginalKeys` (833) -> `LaunchConfig.applyOriginalJsonKeys`, 即修复所在的路径.
  - 另外两处不写回: `RemoteApkBuildRequestPreparer.kt:213` 把 `toJson(false)` 交给 `NodeBridgePermissionManifest.fromJsonSources`, 只读 Node 权限声明; 请求体由 `serializeProjectConfigForRemoteRequest` (447) 用独立的 Gson 输出规范键, 不受别名影响.
  - `cloneForRemoteRequest` 测试: androidTest `RemoteProjectConfigCloneReversedAliasTest` (1 例, 用 5 个反向别名写的配置, 比较克隆前后 5 个可见性字段). 基线上失败 (克隆后的值与克隆前相反), 修后通过. 结论: 6.8.1 之前, 用反向别名写的选项在第一次打包时就已被翻转 (打包出的应用与用户写法相反), 不必等到保存 `project.json`. issue 回复按此表述.
  - 正则兜底: `tryReadCrucialData` (`ProjectConfig.java:324`) 只在 Gson 解析失败, 且 `JsonUtils.repairJson` 修复后仍失败时才会走到. 它的 `launchConfig` 模式缺 10 个别名: 可见性 6 个 (`showLogs`, `displayLogs`, `showSplash`, `hideSplash`, `showLauncher`, `hideLauncher`, 其中 `hideSplash` / `hideLauncher` 为反向), `runOnBoot` 3 个 (`bootRun`, `bootAutoStart`, `autoStartOnBoot`), `slug` 1 个 (`splashText`). 已登记为 Q7, 读取行为未改.

### P2 issue #594 前台服务权限 (D1 / D2; 宿主与 `plugins/apk-builder-template`; 设备 XQ-AT72, API 34+ 用临时 AVD)

- [x] P2.1 复现 (T5 / T6). 用 `permissions` 只含报告里 4 项的最小项目打包, 在 XQ-AT72 上安装并开启 "前台服务". 验收: 脚本 `tools/issue594/` 在基线上报 FAIL, 并给出: 打包出的清单不含 `FOREGROUND_SERVICE`, 开启后进程崩溃, 崩溃栈顶在 `AppForegroundService.onCreate`; 结果写进附录 B.2 的 "修前" 列.
  - 结果 (2026-11-12, XQ-AT72 / API 31, 基线 HEAD `4b80cba7ed` 的隔离克隆, debug 6640, 搭配官方签名的 release 模板插件): `tools/issue594/issue594_fgs_check.py` 报 FAIL, 5 项不过, 全在 custom 包. 清单只有用户的 4 项, 前台服务 2 项 0 / 2. 开启后服务未运行, 未进入前台. 进程崩溃: `RuntimeException: Unable to create service org.autojs.autojs.external.foreground.AppForegroundService: java.lang.SecurityException: Permission Denial: startForeground ...`, 栈中有 `AppForegroundService.onCreate`, 根因的栈顶帧是 `ActivityManagerService.enforcePermission`. default 包 (13 项默认权限) 全部 PASS. 写进 B.2 "修前".
  - 复现途径 (T5): 按需生产者 androidTest `Issue594ForegroundServiceProducerDeviceTest` 经 `RemoteApkBuildClient.buildBlocking` 用真实模板插件打包. 打包应用的脚本直接调用开关所用的 `ForegroundService.start()`, 不需要点按. 清单权限用 aapt2 读 APK 的声明来比对, 不读设备的 `requestedPermissions`: 后者在 API 31 上会略去带 `maxSdkVersion` 的 `WRITE_EXTERNAL_STORAGE`.
- [x] P2.2 打包时始终保留 2 项前台服务权限 (T3 / T7). 验收: 同一项目重新打包后清单含这 2 项, 其余权限仍照用户清单裁剪 (清单权限集合 = 用户清单 + 2 项, 嵌入式 Node / Bun 项目按原有规则另加); 加 1 例不依赖真机 UI 的测试断言这一集合; 默认清单 (未写 `permissions`) 的打包结果与修复前相同; 全部打包入口的核对结论与 T7 的产物说明写进本条.
  - 实现: 新增 `project/RuntimeRequiredPermissions.kt`, 含 2 项权限, `isRequired` 与 `withRequired` (原样保留用户清单, 在末尾补上缺少的项). `RemoteApkBuildRequestPreparer.prepare` 在 `cloneForRemoteRequest` 之后执行 `remoteConfig.setPermissions(RuntimeRequiredPermissions.withRequired(remoteConfig.permissions))`, 只改打包请求, 不改调用方的 `ProjectConfig` 与磁盘上的 `project.json`. 默认清单 (13 项) 已含这 2 项, 合并后不变. 嵌入式 Node 项目的前台服务权限仍由模板插件按原有规则另加.
  - 测试: androidTest `Issue594RequiredPermissionsDeviceTest#remoteRequestKeepsForegroundServicePermissions` 不依赖界面, 直接调用 preparer. 断言自定义清单 = 用户 4 项 + 2 项, 默认清单 = `DEFAULT_PERMISSIONS`, `project.json` 字节不变, 配置对象不变. XQ-AT72 上 1 / 1 通过. 设备上 (B.2 修后行): custom 包清单 6 项 = 4 + 2, default 包 13 项, 与修前相同 (APK 声明权限排序后的 sha256 一致); 两个包构建后磁盘上的 `project.json` 都没变.
  - 打包入口核对: 打包页 (`ui/project/BuildActivity.java:2737`) 与 `apkbuilder/ApkBuilder.kt:430` 是 `RemoteApkBuildClient.buildBlocking` 仅有的两个调用方, 都经 `RemoteApkBuildClient.kt:148` 的 `RemoteApkBuildRequestPreparer.prepare` -> `cloneForRemoteRequest` -> 合并, 没有绕过的入口. 模板插件的 `RemoteApkManifestEditor` 按请求里的 `permissions` 裁剪模板清单, 请求里有这 2 项就会保留, 所以不改它 (T3 的第二处不需要, 附录 A 不记).
  - T7 产物: #594 的打包修复 (清单保留 2 项) 在宿主 APK 里; 运行时防御 (`ForegroundService`, `AppForegroundService`, 开关) 是打包应用的代码, 随模板插件内嵌的 Runtime Kit (`assets/runtime-kit/`) 到达打包应用. 两种组合都在 XQ-AT72 上实测: 新宿主 + 旧模板插件 (6.8.0 版 release 模板) 的清单含 2 项, 服务进入前台, 关闭开关后退出, PASS; 旧宿主 + 新模板插件的清单缺这 2 项, 但 `start()` 返回 false, 不崩溃 (B.2 "防御" 行). 已经打包好的旧应用要用新版重新打包才能用前台服务. #596 的修复只在宿主 APK 里: 写回 `project.json` 与组装打包请求都由宿主完成, 与模板插件版本无关.
- [x] P2.3 打包页锁定 2 个复选框. 这 2 项恒为选中且不可取消, 旁边注明原因 (新字符串, 11 个 values 目录); 载入一个清单里不含它们的 `project.json` 时仍显示选中, 保存后清单包含它们. 验收: 1 例界面测试 (或等价的可复现检查) 覆盖 "不可取消" 与 "载入裁剪清单后仍选中"; `ApplicationTextPunctuationTest` 与 `.python/check_translations.py` 的结果写进本条.
  - 结果: `BuildActivity.initPermissionsChildren` 中, `RuntimeRequiredPermissions.isRequired` 为真的 2 个复选框恒为选中且禁用, 说明文字下加一行新字符串 `text_permission_required_by_packaged_app_runtime` (英文 "Always kept: the packaged app needs it to run the foreground service"). 代码触发的取消 (载入 `project.json`, 全选, 预设) 由监听器改回选中. 新字符串连同 P2.4 的 `text_foreground_service_missing_permissions` 写入 11 个 values 目录, 共 22 条, 按 name 排序.
  - 界面测试: androidTest `Issue594RequiredPermissionsDeviceTest#buildScreenLocksForegroundServicePermissions`. 载入只含报告 4 项权限的 `project.json` 后, 2 项仍选中且禁用; 用 `isChecked = false`, `performClick`, `toggle` 取消后仍选中. 其余权限照 `project.json` 显示 (`INTERNET` 未选中且可用). 打包页由控件状态生成的配置 (`determineProjectConfig()`) 含 4 + 2 项. XQ-AT72 上 1 / 1 通过.
  - 检查: 宿主仓库没有 `ApplicationTextPunctuationTest`, 改用脚本按 Unicode 类别检查: 22 条字符串与 P4.1 的 20 条 changelog 正文中非 ASCII 标点为 0, 22 条在 11 个目录里齐全且排序正确. `.python/check_translations.py` 输出 `CHANGELOG_TRANSLATIONS_OK languages=10` (该脚本只检查 changelog).
- [x] P2.4 运行时防御 (T4). 验收: 可注入检查器的单测覆盖 "缺权限时不调用 `startForegroundService`, 开关为关, 提示一次"; 设备上用缺权限但含新运行时的包 (能构造时) 开启 "前台服务" 不崩溃, 不能构造时写明原因并以单测与代码审读为准; 权限齐全时行为与修复前相同 (XQ-AT72 上服务进入前台, 关闭开关后退出); API 35 AVD 上权限齐全的包开启成功 (`specialUse`).
  - 实现: (1) `service/ForegroundService.kt` 的 `start()` 先经 `ForegroundServicePermissionGuard.startIfPermitted` 检查本应用清单: API 28+ 需要 `FOREGROUND_SERVICE`, API 34+ 另需 `FOREGROUND_SERVICE_SPECIAL_USE`. 缺少时不调用 `startForegroundService`, 返回 false, 并提示一次 (新字符串 `text_foreground_service_missing_permissions`, 11 个目录); 读不到清单时跳过检查, 行为同修前. 开关基类 `theme/preference/ThemeColorServiceSwitchPreference.kt` 改为 `start()` 成功才打开, 所以被拒绝时开关保持关闭; 它唯一的子类是打包应用的 `inrt/theme/preference/ForegroundServiceSwitchPreference.kt`. (2) `AppForegroundService.onCreate` 的 `startForeground` 包 try / catch (`RuntimeException`, 含 `SecurityException` 与 Android 12+ 的 `ForegroundServiceStartNotAllowedException`), 失败时记日志并 `stopSelf()`; `onDestroy` 在通知未建立时跳过 `stopForeground`.
  - 单测: JVM `app/src/test/java/org/autojs/autojs/service/ForegroundServicePermissionGuardTest.kt` 5 / 5 通过. 覆盖: 缺权限时不调用启动, 返回 false, 只提示一次; API 34+ 需要 `specialUse` 权限; 权限齐全时照常启动; API 28 以下或读不到清单时不拦; `withRequired` 保留用户清单. `StaticReferenceGuardTest` 9 / 9 通过.
  - 设备, 缺权限但含新运行时的包 (旧宿主 + 新模板插件, `--scenario guarded`, B.2 "防御" 行): custom 包 `start()` 返回 false, 服务未运行, 进程存活, 无 FATAL.
  - (2) 的探针: 同一个包里绕过 `start()` 直接调用 `startForegroundService`. (2) 的 catch 可达, 服务不再在 `onCreate` 中崩溃; 但服务没调用过 `startForeground` 就结束了, 系统随即以 `ForegroundServiceDidNotStartInTimeException: Context.startForegroundService() did not then call Service.startForeground()` 结束进程 (根因栈顶 `ActivityThread.throwRemoteServiceException`). 与 T4 的判断一致: (1) 是主防线, (2) 只把崩溃点从 `onCreate` 移到系统的超时检查, 不能单独防住.
  - 权限齐全时 (B.2 修后行): XQ-AT72 (API 31) 与临时 AVD (API 35, `specialUse`) 上, custom / default 包 `start()` 都返回 true, 服务进入前台. 关闭开关 (`stop()`) 后服务退出, 进程存活, 无崩溃.
- [x] P2.5 修后验证与审计表 (D2). `tools/issue594/` 在修复后的构建上报 PASS (XQ-AT72; 清单含 2 项, 服务在前台, 进程存活, 无 FATAL), 写进附录 B.2 "修后" 列. 审计表写进附录 B.3: 1.2 末条的入口, 加上子会话读码时发现的同类入口 (其余 11 项默认权限各自被去掉时的表现), 每行给出: 入口 (文件与行), 所需权限, 缺失时的表现 (崩溃 / 可捕获异常 / 静默失效; 注明代码审读还是实测), 建议. 是否逐项处理登记为附录 C 的一条待决 (写明选项与工作量), 不先行改代码.
  - 结果: 修后构建 (基线 + 本主题改动的隔离克隆, debug 6640, 新 release 模板插件) 在 XQ-AT72 上 PASS (B.2 修后行). 临时 AVD `issues_host_api35` (API 35 x86_64 google_apis) 同样 PASS, 用后已关闭并删除. 审计表 12 行写进 B.3; 是否逐项处理登记为 Q8, 未改代码.

### P3 project.json 参考页 (D4; 文档站 `../AutoJs6-Documentation` 与 `../AutoJs6-Plugin-Offline-Docs`; 无需真机)

- [x] P3.1 字段清单 (T8). 从宿主源码 (`project/ProjectConfig.java`, `LaunchConfig.kt`, `BuildInfo.java`, `AgentManifest.kt`, `FuzzyDeserializer.kt`, `annotation/SerializedNameCompatible.kt`, 以及 `node` / `bun` 段的配置类) 提取每个键: 规范键, 类型, 默认值, 取值范围, 别名 (来源 AutoJs4 / AutoX, 是否反向), 写回行为, 能确认的起始版本. 验收: 清单的键数与源码字段数对账一致 (对账方法与数字写进附录 B.4), 清单草稿放共享笔记.
  - 完成 (2026-11-12, issues-docs): 清单草稿为共享笔记目录的 `project-json-fields.md` (基于 HEAD 39c6436d04 附近的源码, 不含 issues-host 未提交的 P1 / P2 改动). 6 段共 46 个键, 56 个别名 (其中反向 5 个), 与源码字段数一致, 见附录 B.4. 立项时估计的 "约 36 个键" 漏算了 `agent` 段的 9 个键与 `build` 段, 以 B.4 为准. 起始版本按宿主 git 历史与 changelog 核实, 不能确认的不写. 发现打包应用不读取 `useFeatures`, 登记为 Q6.
- [x] P3.2 写页面. 内容: `project.json` 的位置与作用 (项目与打包), 一份完整示例, 顶层字段, `launchConfig`, `build`, `node`, `bun`, `agent`, `permissions` (默认 13 项, 自定义清单是替换语义, 6.8.1 起始终保留前台服务 2 项及其原因), 别名与兼容 (反向别名的含义, 写回时保留原键名, 6.8.1 之前反向别名会被翻转及规避方式), 常见问题. 验收: 遵循 `api/documentation.md` 的写作规范, ASCII 标点, P3.1 清单里的每个键在页面里都有条目 (对账数字写进本条).
  - 完成 (2026-11-12, issues-docs): 页面为文档站 `api/projectConfig.md`, 标题 "项目配置 (project.json)", 杂项页 (`<!-- type=misc -->`, 不是脚本 API). 结构: 文件位置与作用, 完整示例, 键名与读取规则, 保存时的行为, 顶层字段, `launchConfig`, `build`, `node`, `bun`, `agent`, 权限清单, 别名与兼容, 常见问题 (9 问).
  - 对账: 页面条目共 46 个 (19 + 8 + 3 + 5 + 2 + 9), 与清单键数一致; 56 个别名全部出现在页面中. `normalize-markdown.py --check` 通过.
  - 依赖宿主的措辞先按 D1 / D3 / T9 写出, 由 P3.4 对照宿主提交核对: 打包页锁定前台服务 2 项的复选框, 反向别名写回时取反. 涉及的版本都写为 6.8.1.
  - 按 Q6 的推荐项 A 先行: 页面写明打包应用目前不读取 `useFeatures`.
- [x] P3.3 接入与生成. 侧栏 / 索引, `api/progress.md`, 在提到 `project.json` 的现有页面里合适处加链接 (1.3 的 9 个页面逐个判断, 不强加), 文档站自身的更新记录按该仓库惯例登记 (有多语言文件时全部语言写全), 运行 `generator/auto-generate-for-autojs6.bat` 并同步离线文档插件. 验收: 生成器与仓库检查通过, 两个仓库各自本地提交 (R7).
  - 完成 (2026-11-12, issues-docs): `api/sidebar.md` 与 `api/toc.md` 在 "运行时 API" 之后加 "Project Config - 项目配置"; `api/progress.md` 顶部加一条 (注明 6.8.1 尚未发布).
  - 链接: 1.3 的 9 个页面中 7 个加了链接 (`agentScriptEntryType`, `asyncAwait`, `composeDesigner`, `imgui`, `modules`, `qa`, `runtimeApis`), 另加 `continuation`. `autojs4Runtime` 讲的是 AutoJs4 Runtime 插件自己的 `features`, `changelog` 是更新记录, 这两页不加. `qa` 的两处 `hideLogs` 示例改为 `"logsVisible": false`, 并注明旧写法在 6.8.1 之前每保存一次就翻转; `continuation` 的示例补成完整的 project.json.
  - 更新记录: 10 种 `.changelog/lang_*.json` 与 `api/changelog.md` 在 v6.8.0 "新增" 的视频 / 音频条目之后各加一条, `.python/generate_markdown.py` 重新生成 21 个产物.
  - 生成: `auto-generate-for-autojs6.bat` 生成 197 个模块与离线搜索索引 (9516 条), 离线文档插件新增 1 个文件, 修改 197 个; 文档站 versionCode 196 -> 197, 插件 VERSION_BUILD 272 -> 273.
  - 检查全部通过: `generate_markdown.py --check` (languages=10, artifacts=21), `normalize-markdown.py --check` (files=197, changed=0), `auto-generate.py --check` (current), 离线插件 `normalize_offline_docs.py --check` (files=197, changed=0), `git diff --check`. 另核对了离线 HTML 中所有指向 projectConfig 的锚点都有对应 id.
  - 本地提交 (未推送): 文档站 `14c0294` (内容) 与 `a2bd4e8` (重新生成, 同时包含 screen-capture 的 `d6269f5` 页面), 离线文档插件 `971ae29`. screen-capture 会话的 `d6269f5` 已顺带提交了本条 changelog 的生成行 (`CHANGELOG-*.md`, `README*.md`, `api/changelog.md`), 语言 JSON 源在 `14c0294` 提交, 自 `14c0294` 起两者一致.
- [x] P3.4 与宿主实现核对 (依赖 P1 + P2). 对照宿主最终提交核对 `permissions` 与别名两节的措辞 (锁定的 2 项, 运行时提示的文字, 修复所在版本与产物). 验收: 写明对照的宿主提交 hash; 有出入时改文档并重新生成. 宿主会话尚未完成时本条留空, 由调度会话在其完成后安排 (给本会话发消息或并入一张小卡片).
  - 2026-11-12 issues-docs 完成 P3.1-P3.3 时, 看板上还没有 issues-host 的结果行, 本条留空. 待核对的措辞: `api/projectConfig.md` 的 "始终保留的前台服务权限", "打包页的权限列表" (复选框总是选中且不能取消, 旁边注明原因; 载入时缺少这 2 项也显示为选中, 保存后写入清单), "反向别名" (6.8.1 起写回时同样取反) 三节, 以及 `qa` 的 hideLogs 注释与 changelog 条目里的 "6.8.1 起".
  - 核对 (2026-11-12, issues-docs): 依据宿主提交 `36dcc8108b` (#596), `93b6711071` (#594), `c18816ba21` (changelog) 的 diff 与本文 P1.3 / P2.2 / P2.4 / T7 的结果. 读过的代码 (路径相对 `app/src/main/java/org/autojs/autojs/`): `project/RuntimeRequiredPermissions.kt`, `apkbuilder/template/RemoteApkBuildRequestPreparer.kt` (`withRequired`, `cloneForRemoteRequest`), `ui/project/BuildActivity.java` (复选框锁定与说明行, 打包页保存写 `determineProjectConfig()`), `service/ForegroundService.kt`, `service/ForegroundServicePermissionGuard.kt`, `ThemeColorServiceSwitchPreference.kt`, `external/foreground/AppForegroundService.kt`, `project/FuzzyDeserializer.kt`, `project/LaunchConfig.kt` (`applyOriginalJsonKeys`), 以及 values / values-en 的 `text_permission_required_by_packaged_app_runtime` 与 `text_foreground_service_missing_permissions`.
  - 一致, 未改: 始终保留的 2 项与版本 6.8.1; 默认 13 项已含这 2 项; 打包页复选框选中且禁用, 载入时缺这 2 项也显示选中 (代码取消选中会被改回), 打包页保存时写入清单; 补权限只改打包请求, 不改磁盘上的 `project.json`; 72 项权限列表与匹配规则未被这三笔提交改动; 6.8.1 起写回反向别名时取反并保留原键名; 已被翻转的值不自动改回 (T9); changelog 中 #594 的说法与 `c18816ba21` 一致; "6.8.1 起" 的写法都成立.
  - 有出入, 已改 (文档站 `0a72f07`): (1) 反向别名的例子方向写反了: `"hideLogs": true` 在 6.8.1 之前实际让打包应用仍显示日志页面. 按 P1.3 的结论改为 "打包出的应用与写法相反, 第一次打包就是如此, 并且每保存一次值翻转一次", 同步到 "保存时的行为", 常见问题, `qa` 注释与文档站 changelog 10 种语言 (对应 `c18816ba21` 中 #596 一条的 "在打包出的应用中与设置相反"), 并补 "用旧版本打包的应用改好后重新打包". (2) 补打包页说明行的实际字符串 "始终保留: 打包后的应用需要此权限运行前台服务". (3) 补缺权限时的行为: 开关保持关闭, 提示一次 "前台服务未启动: 应用未声明 ... 权限. 请重新打包应用以包含该权限" (只列缺少的项), 以及 Android 9+ / 14+ 分别需要哪一项. (4) 补 T7: 打包时保留 2 项与 #596 的修复都在宿主 APK 中, 与模板插件版本无关; 缺权限时不开启前台服务的检查随 APK Builder Template 插件内含的 Runtime Kit 到达打包应用; 已打包的应用要重新打包. 页面加了一张两行的表.
  - `qa` 那一行的改动在提交前被 feedback-680 会话的文档站提交 `c8a4624` 一并提交 (内容就是本条的改动), 其余改动在 `0a72f07`.
  - 生成: `auto-generate-for-autojs6.bat` 生成 197 个模块与离线搜索索引 (9519 条), 离线文档插件修改 5 个文件 (含 `c8a4624` 的 qa 页面); 文档站 versionCode 198 -> 199, 插件 VERSION_BUILD 274 -> 275. 检查全部通过: `generate_markdown.py --check` (languages=10, artifacts=21), `normalize-markdown.py --check` (files=197, changed=0), `auto-generate.py --check` (current), 离线插件 `normalize_offline_docs.py --check` (files=197, changed=0), 两个仓库的 `git diff --check`.
  - 本地提交 (未推送): 文档站 `0a72f07` (内容) 与 `27640e4` (重新生成), 离线文档插件 `9f73abe`.

### P4 收口 (D5 / T9; 宿主; 依赖 P1 + P2)

- [x] P4.1 changelog. `.changelog/lang_*.json` 10 种语言的 `v6.8.1` `fix` 各加 2 条, 用用户看得懂的话写 (现象, 不写类名), 末尾带 issue 引用 (格式同已有条目, 例如 `_[issue #594](http://issues.autojs6.com/594)_` 的现行写法以文件里已有条目为准); 运行 `.python/generate_markdown.py`. 验收: 10 个 JSON 解析通过, `generate_markdown.py --check` 与 `check_translations.py` 的结果写进本条, 生成文件只暂存本主题的行.
  - 结果 (2026-11-12, issues-host): 10 种语言的 `v6.8.1` `fix` 末尾各加 2 条 (#596 在前, #594 在后), 引用写法 `` _[`issue #596`](http://issues.autojs6.com/596)_ `` 与已有条目一致. #596 一条写明打包出的应用与设置相反 (P1.3 的结论), 且已被反转的值不会自动改回; #594 一条写明打包时始终保留 2 项权限, 打包页固定勾选, 缺权限时提示原因. 繁体按香港与台湾用词分别写, 全部为 ASCII 标点. `.changelog/translation_baseline.json` 的 10 个语言哈希按本主题改动后的 JSON 更新. 检查: 10 个 JSON 解析通过; `.python/check_translations.py` 输出 `CHANGELOG_TRANSLATIONS_OK languages=10`; `.python/generate_markdown.py --check` 输出 `MARKDOWN_OK languages=10 artifacts=22 mode=check`. 生成的 22 个文件 (`README.md`, `.readme/README-*.md`, `app/src/main/assets-app/doc/CHANGELOG*.md`) 的改动只有这 2 条.
- [x] P4.2 issue 回复草稿 (D5). 共享笔记目录下 `issue-594-reply.md` 与 `issue-596-reply.md` (中文): 根因确认, 修复版本与产物 (T7), 当前版本的规避方式 (#594: 在 `permissions` 里补上 2 项前台服务权限; #596: 改用规范键, 并核对一次已被翻转的值), 不承诺发布日期. 验收: 两个文件存在, 路径写进最终汇报; 会话不在 GitHub 上发言.
  - 结果: 两个草稿在调度会话的共享笔记目录 (`side-session-notes/local_0497c609-cfc6-4890-a7ce-1304adda2870/`) 下, 由维护者审阅后发出. #596 草稿写明第一次打包时就已翻转 (P1.3), 列出 5 个反向别名与对应的规范键; #594 草稿说明 T7 的两种只更新一半的组合 (都已实测) 与重新打包的要求. 都不承诺发布日期; 会话未在 GitHub 上发言.
- [x] P4.3 回归与收尾. 与打包配置相关的既有测试 (`RemoteProjectConfigCompatibilityTest`, `SharedStorageBuildConfigDeviceTest`, `ApkBuilderCompatibilityFacadeTest`, `AgentProjectCompatibilityTest`) 通过; 本文勾选与附录回填; 本地提交; 看板 `../.claude/boards/issues.md` 子会话结果区追加结论; 设备装回原包并释放锁; 按 `../.claude/rules/session-cleanup.md` 清理并在汇报里写 "清理" 一段.
  - 回归 (2026-11-12, XQ-AT72 / API 31, 修后的隔离克隆构建 = 基线 `4b80cba7ed` + 本主题改动, debug 6640; `tools/issue594/device_common.py instrument`): `RemoteProjectConfigCompatibilityTest` 1 / 1, `SharedStorageBuildConfigDeviceTest` 3 / 3, `ApkBuilderCompatibilityFacadeTest` 1 / 1, `AgentProjectCompatibilityTest` 3 / 3, `LaunchConfigReversedAliasRoundTripTest` 48 / 48, `RemoteProjectConfigCloneReversedAliasTest` 1 / 1, 全部通过. `Issue594RequiredPermissionsDeviceTest` 首轮界面用例失败 2 次, 都是测试自身的问题 (`project.json` 写在设置权限之前; 反射取 `determineProjectConfig` 遇到重载), 改测试后 2 / 2 通过, 产品代码未改. JVM: `ForegroundServicePermissionGuardTest` 5 / 5, `StaticReferenceGuardTest` 9 / 9.
  - 克隆基线之后共享区多了 7 笔他人提交, 都没有改 `project/`, `service/`, `ui/project/`, `apkbuilder/`, `external/foreground/`, `theme/preference/`, `inrt/` 与 `androidTest/.../apkbuilder/`, 所以上面的设备结果适用于本主题提交后的 HEAD; 共享区本身没有再做一次 Android 构建.
  - 本地提交 (未推送): P1 `36dcc8108b` (#596 修复, 往返测试, `issue596_roundtrip_check.py` 与 `device_common.py`); P2 `93b6711071` (#594 修复, 11 个目录的字符串, 单测与设备测试, `issue594_fgs_check.py`); P4 (changelog 10 种语言, 22 个生成文件, 本文) 为其后一笔 `docs(issues)` 提交. `tools/` 被 `.gitignore` 忽略, 3 个脚本用 `git add -f` 入库.
  - 设备: XQ-AT72 用 `device_common.py restore` 装回原宿主 6641 (md5 `fe59a68e` 一致), 测试包与模板插件卸载 (原本未安装), 插件中心启用状态还原; 两个测试打包应用已不在设备上, 宿主外部文件目录下的 `issue596-roundtrip` 已删除. 临时 AVD `issues_host_api35` 已于 14:41 删除. 锁表已追加释放行.

### P5 打包应用读取 `useFeatures` (D6; 宿主与 `plugins/apk-builder-template` 的 Runtime Kit, 文档站与离线文档插件; 设备 XQ-AT72)

- [x] P5.1 复现 (先红). 最小项目: `project.json` 写 `"useFeatures": ["continuation"]`, 主脚本记录 `continuation.enabled`, 在主体代码里 `continuation.create()` 后由定时器 `resume`, 主体 `await` 取回结果, 再把结果写进自身外部文件目录. 按需生产者 androidTest 用真实模板插件打包 (与 P2.1 同一途径), 驱动脚本 (`tools/issue594/`, `py -3.12 -I`) 安装并启动打包应用, 读结果文件判定. 对照: 同一项目在 AutoJs6 内经 `ProjectLauncher` 运行 (与 "运行项目" 同一路径). 验收: 在修复前的构建上, 打包应用 FAIL (`enabled` 为 false, `await` 抛异常, 错误原文写进本条), 对照 PASS; 脚本输出只含每项 PASS / FAIL 与关键数值; 测试与脚本入库.
  - 结果 (2026-11-12, issues-q6q7): 测试 `PackagedAppUseFeaturesDeviceTest` (androidTest, 3 例: 按需生产者 `producesPackagedApp` 只在传入 `-e autojs.issues.usefeatures.produce true` 时运行, 否则跳过; AutoJs6 内对照 `inAppProjectRunEnablesContinuation`; P5.3 的执行配置断言) 与驱动 `tools/issue594/packaged_usefeatures_check.py`. 最小项目照本条所写, 主脚本把 `continuation.enabled` 与 `await` 的结果写进打包应用的外部文件目录, 驱动读这个文件判定.
  - 修前 (XQ-AT72 / API 31, 宿主工作区 HEAD `062a1fb07b` 的隔离克隆, debug 6640, 搭配修前 Runtime Kit 的官方签名 release 模板插件): 对照 PASS (6 s); 打包用时 12 s, 打包进去的 `project.json` 带 `"useFeatures": ["continuation"]` (APK 37652780 字节); 打包应用存活, 无崩溃, `continuation.enabled` 为 false, `await` 抛出异常, 原文 "A coroutine cannot suspend here. Use the await keyword in an async function, and then() in a callback of a Promise". 驱动按 `--expect broken` 判定 PASS, 即打包应用 FAIL, 与预期一致. 测试与驱动随 P5.2 提交 `bad9bdf313`.
  - 模板签名: 宿主只信任官方签名的模板插件. 用 debug 签名的模板时, 打包请求返回状态 100 (`STATUS_NOT_AVAILABLE`, logcat 为 "APK Builder plugin signing certificate is not trusted"). 所以修前与修后的模板都在克隆中用 `:plugins:apk-builder-template:assembleRelease -Pautojs.apkBuilder.templatePlugin.runtimeKitDir=<目录>` 构建, 目录是从对应 debug 模板中取出的 `assets/runtime-kit`; 两个模板只有 Runtime Kit 不同. 驱动的说明里写了这一做法, 遇到状态 100 时输出提示.
- [x] P5.2 修复. 打包应用的启动器 `inrt/launch/AssetsProjectLauncher` 像 `ProjectLauncher` 一样把 `project.json` 的 `useFeatures` 交给执行配置. 核对其他入口: 启动页 (`SplashActivity`), 日志页 (含其中的重新运行), 开机运行 (`InrtBootCompletedReceiver`), 快捷方式, 以及打包应用里是否有定时 / intent 任务入口; `useFeatures` 的别名 (`features`, `feature`, `featureList`) 是否读到. 按 T7 写明修复随哪个产物到达用户, 以及 "新宿主 + 旧模板插件" 与 "旧宿主 + 新模板插件" 的表现. 验收: 入口核对与 T7 结论写进本条.
  - 结果 (2026-11-12, issues-q6q7): `AssetsProjectLauncher.runScript` 用 `withProjectFeatures(createMainScriptLaunch(), mProjectConfig)` 把 `projectConfig.features` 放进 `ScriptLaunchSourceFactory.Launch.projectFeatures`. 这与 `ProjectLauncher` 经 `ScriptLaunchSourceFactory` 项目启动 (第 179 行) 设置的是同一字段, 之后生成执行配置与交给引擎的过程相同. 全仓库只有这两处设置 `projectFeatures`.
  - 入口核对 (路径相对 `app/src/main/java/org/autojs/autojs/`): 启动页 `inrt/SplashActivity.kt` 与日志页的重新运行 (经 `inrt/InrtLaunchGate.kt`) 都调用 `inrt/launch/GlobalProjectLauncher.kt` 的 `launch`, 开机运行 `inrt/InrtBootCompletedReceiver.kt` 调用 `launchOnBoot`; 三者都进入 `AssetsProjectLauncher.runScript`, 一处修复全部覆盖. 快捷方式 (`inrt/InrtShortcuts.kt`) 只打开日志页与设置页, 不运行脚本. 定时任务与 intent 任务 (`timing/TaskReceiver.java` / `timing/TimedTaskScheduler.kt` 的 `runTask` -> `ScriptIntents.handleIntent` -> `ScriptLaunchSourceFactory.createScriptLaunch` / `createPersistedPathLaunch`) 在 AutoJs6 内与打包应用中都只运行单个文件, 不按项目读取 `useFeatures`. 两边一致, 不在 D6 范围内, 未改.
  - 别名: 修复读的是解析后的 `ProjectConfig.features`. Gson 经 `@SerializedNameCompatible` 已把 `useFeature`, `useFeatureList`, `features`, `feature`, `featureList` 读进同一字段, 所以规范键与 5 个别名都生效 (P5.3 的设备测试逐个断言). 正则兜底只识别 `useFeature(s / List)`, 见 B.6 与 Q9.
  - T7: 启动器是打包应用的代码, 随 APK Builder Template 插件内含的 Runtime Kit (`assets/runtime-kit/`) 到达打包应用. 宿主 APK 修前就把 `useFeatures` 原样写进打包的 `project.json` (P5.1), 不需要改. 所以 "新宿主 + 旧模板插件" 打出的应用仍不读取, "旧宿主 + 新模板插件" 打出的应用读取; 已打包的应用要用 6.8.1 或更高版本的模板插件重新打包. 两种组合都已实测 (P5.3), 宿主 changelog 与文档站据此写明. 提交 `bad9bdf313`.
- [x] P5.3 修后验证. 修后构建上 P5.1 的脚本 PASS (XQ-AT72, 对照仍 PASS); 加 1 例设备测试断言打包应用的执行配置带上 `useFeatures` (规范键与别名); T7 两种组合在 XQ-AT72 上实测 (旧宿主与旧模板用 `E:/.cache/issues-host-apks/baseline/` 的基线包); 回归 `RemoteProjectConfigCompatibilityTest`, `SharedStorageBuildConfigDeviceTest`, `ApkBuilderCompatibilityFacadeTest`, `AgentProjectCompatibilityTest` 通过. 验收: 结果写进本条与附录 B.5; 设备装回原包.
  - 结果 (2026-11-12, issues-q6q7): 在 XQ-AT72 / API 31 上用与 P5.1 同一个克隆加上 P5.2 / P6.2 的修后构建 (debug 6640) 与修后 Runtime Kit 的 release 模板, 逐项数字见 B.5.
  - 驱动 `--expect fixed` PASS: 对照 PASS (6 s); 打包进去的 `project.json` 带 `useFeatures`; 打包应用的 `continuation.enabled` 为 true, `await` 返回 `resumed-42`, 无崩溃.
  - 执行配置断言 `executionConfigOfPackagedAppCarriesUseFeatures`: 分别用规范键 `useFeatures` 与 5 个别名写 `project.json`, 断言 `AssetsProjectLauncher` 生成的执行配置的 features 为 `["continuation"]`, 不写时为空. `PackagedAppUseFeaturesDeviceTest` 共 2 例通过, 生产者未传参而跳过 1 例.
  - T7 两种组合: "新宿主 + 旧模板插件" (修后宿主 + 修前 Runtime Kit 的 release 模板) 按 `--expect broken` PASS, `enabled` 为 false, `await` 抛出与 P5.1 相同的异常, 无崩溃; "旧宿主 + 新模板插件" (`E:/.cache/issues-host-apks/baseline/host.apk`, 即基线 `4b80cba7ed` 的 debug 6640, 加修后 release 模板) 按 `--expect fixed` PASS, `enabled` 为 true, `await` 返回 `resumed-42`. 结论与 P5.2 的 T7 一致. 基线目录的 `template.apk` 是 debug 签名 (CN=Android Debug), 宿主不信任 (状态 100), 所以 "旧模板插件" 改用修前 Runtime Kit 的官方签名 release 模板 (与 P5.1 是同一个).
  - 回归 (同一修后构建): `RemoteProjectConfigCompatibilityTest` 1 / 1, `SharedStorageBuildConfigDeviceTest` 3 / 3, `ApkBuilderCompatibilityFacadeTest` 1 / 1, `AgentProjectCompatibilityTest` 3 / 3, 全部通过. 第一次调用时后三个类的包名写错 (`initializationError`, 用例未运行), 改正后重跑. JVM 单测 (克隆): `StaticReferenceGuardTest` 9 / 9, `AgentManifestParserTest` 11 / 11, `AgentScriptCatalogTest` 11 例 (1 例跳过), 共 31 例 0 失败.
  - 设备已用 `device_common.py restore` 装回原宿主 6641 (md5 `fe59a68e`); 测试包, 模板插件与打包应用 `org.autojs.autojs6.issuesfeatures` 原本都未安装, 已卸载; 外部文件目录下本次的往返输出已删除.
- [x] P5.4 文案. 宿主 changelog `v6.8.1` `fix` 加一条 (10 种语言, 放在 #594 一条之后, 不带 issue 引用), 运行 `.python/generate_markdown.py`; 文档站 `api/projectConfig.md` 的 `useFeatures` 条目与常见问题由 "打包应用目前不读取" 改为 "6.8.1 起打包应用也读取 (更早版本打包的应用不读取)", 按实现与 T7 写明要用哪个产物重新打包; 提到同一限制的其他页面一并核对; 文档站 changelog 10 种语言, 重新生成, 同步离线文档插件. 验收: 宿主 `check_translations.py`, `generate_markdown.py --check`, 标点检查, 文档站与离线插件的生成检查通过, 结果写进本条; 各仓库只本地提交 (R7).
  - 宿主 changelog (2026-11-12, issues-q6q7): `v6.8.1` `fix` 加一条, 10 种语言, 不带 issue 引用. 位置在 #594 一条及其后两条打包应用条目之后, 与同为打包应用的条目相邻. 写明 `continuation.enabled` 为 false 与 `await` 抛出异常的现象, 以及已打包的应用需用 6.8.1 或更高版本的 APK Builder Template 插件重新打包 (T7). P6 的一条与此同一次改动, 见 P6.3. 繁体按香港与台湾用词分别写, 全部为 ASCII 标点. `.changelog/translation_baseline.json` 的 10 个哈希按改动后的 JSON 更新, 重新生成的 22 个文件每个只多这 2 行. 提交 `49917fa80d`.
  - 检查: `.python/check_translations.py` 输出 `CHANGELOG_TRANSLATIONS_OK languages=10` (含非 ASCII 标点检查); `.python/generate_markdown.py --check` 输出 `MARKDOWN_OK languages=10 artifacts=22 mode=check`. 本条未改字符串资源, 不涉及 `ApplicationTextPunctuationTest`.
  - 文档站 (`../AutoJs6-Documentation`): `0b59817` 改 `api/projectConfig.md` 4 处. 一是 `useFeatures` 条目, 二是常见问题 "打包应用中 continuation 不可用", 都改为 6.8.1 起打包应用也读取, 并写明这项读取随 APK Builder Template 插件内含的 Runtime Kit 到达, 更早版本或旧模板插件打包的应用不读取, 要用 6.8.1 或更高版本的模板插件重新打包. 三是开头列出打包应用读取哪些键的一句, 补上 "打包应用运行时还读取 useFeatures (6.8.1 起)", 四是 P6.3 的兜底一句. 同一提交还写了文档站 changelog 10 种语言. 其他提到 `useFeatures` 的页面 (`api/asyncAwait.md`, `api/continuation.md`, `api/runtime.md`) 只引用该项, 不涉及打包应用, 未改. `6096ab7` 重新生成 (documentation versionCode 201).
  - 离线文档插件 (`../AutoJs6-Plugin-Offline-Docs`): `b602454` 同步 (VERSION_BUILD 277). 生成检查: `auto-generate-for-autojs6.bat --dry-run` (变化 3 个文件) 后 `--verify-offline` 通过 (插件测试与 debug / release APK 门禁, BUILD SUCCESSFUL 1m35s). 三个仓库都只本地提交, 未推送.

### P6 正则兜底补齐 `launchConfig` 别名 (D7; 宿主; 往返测试为 androidTest, 需任一设备)

- [x] P6.1 先红. `LaunchConfigReversedAliasRoundTripTest` 扩展: (b) 组加 `hideSplash`, `hideLauncher` (反向) x true / false, 4 例, 断言同 P1.1; 新增 (e) 组: 其余 8 个别名经正则兜底往返 (`showLogs`, `displayLogs`, `showSplash`, `showLauncher`, `bootRun`, `bootAutoStart`, `autoStartOnBoot` 各取 true / false, `splashText` 取 2 个字符串), 16 例, 断言读到的值等于写入值, 写回保留原键名, 连续保存 3 次稳定; 新增 (f) 组: 一致性, `launchConfig` 的全部 29 个键 (规范键 8 + 别名 21) 各取每个值 (布尔 true / false, 字符串 1 个), 同一输入分别经 Gson 与正则兜底读取, 断言 8 个字段相同, 55 例. 验收: 在修复前的构建上, 新增用例中依赖缺失模式的失败 (预计 (b) 新增 4, (e) 16, (f) 19), 其余通过; 原 48 例结果不变, (c) (d) 输出与 P1 保存的逐字节相同; 数字写进本条与 B.1.
  - 结果 (2026-11-12, issues-q6q7): 测试仍为 androidTest `LaunchConfigReversedAliasRoundTripTest` (参数化, 共 124 例 = 原 48 + (b) 新增 4 + (e) 16 + (f) 55 + `cloneForRemoteRequest` 1 例; 后者在 `RemoteProjectConfigCloneReversedAliasTest`, 脚本一并跑). (f) 组除 8 个字段外还断言两条路径写回的 `launchConfig` 相同 (写回的键名由各自记录的原键名决定). 驱动脚本 `tools/issue594/issue596_roundtrip_check.py` 加 `--expect p6-red` 与 (e) (f) 两组, 按组统计.
  - 修前 (XQ-AT72 / API 31, 宿主工作区 HEAD `062a1fb07b` 的隔离克隆, 只含本条测试, debug 6640; P1 的修复已在其中): 124 例中通过 85, 失败 39. (a) 10 / 10 通过, (b) 6 通过 4 失败 (正是新增的 `hideSplash` / `hideLauncher` 4 例), (c) 30 / 30 与 (d) 2 / 2 通过, (e) 16 例全部失败, (f) 36 通过 19 失败, `cloneForRemoteRequest` 1 / 1 通过; 与预计的 4 / 16 / 19 一致, 原 48 例全部通过 (B.1). (f) 的 19 例恰是 10 个缺失模式的取值 (9 个布尔别名 x 2 + `splashText` 1).
  - (c) (d) 的逐字节比对: P1 保存的输出在其会话清理时已删除, 改为本次修前运行用 `--save-evidence` 保存 32 份输出 (P1 修复已在其中, 与 P1 修后相同的代码路径), 修后用 `--compare` 对比 (P6.2).
- [x] P6.2 补齐. `ProjectConfig.tryReadCrucialData` 加 10 个模式, 放在各规范键 (注释 "优先") 那一行之前, 保持规范键优先; `hideSplash` / `hideLauncher` 按反向记录 (同 P1.2 的 `hideLogs`). 验收: P6.1 全部通过; 原 48 例与 (c) (d) 输出不变; (f) 组逐别名一致.
  - 结果 (2026-11-12, issues-q6q7): `tryReadCrucialData` 加 10 个模式 (`showLogs`, `displayLogs`, `hideSplash`, `showSplash`, `hideLauncher`, `showLauncher`, `bootRun`, `bootAutoStart`, `autoStartOnBoot` 为布尔, `splashText` 为字符串), 各自放在对应规范键那一行之前. 记录的原键名与 Gson 一致, 写回时保留原键名; `hideSplash` / `hideLauncher` 取反后设置, 并按反向记录 (同 P1.2 的 `hideLogs`). 模式与已有的一样不分大小写.
  - 修后 (XQ-AT72 / API 31, 同一克隆加上 P6.2, debug 6640): 124 例全部通过 (a 10, b 10, c 30, d 2, e 16, f 55, `cloneForRemoteRequest` 1); (c) (d) 的 32 份输出与修前 `--save-evidence` 保存的逐字节相同 (`--compare` 32 / 32). 修后又单独跑了 `LaunchConfigReversedAliasRoundTripTest` 123 / 123 与 `RemoteProjectConfigCloneReversedAliasTest` 1 / 1. 驱动 `issue596_roundtrip_check.py --expect fixed` PASS. 数字见 B.1. 提交: P6.1 测试与驱动 `2bc0578636`, P6.2 修复 `e0efdff111`.
- [x] P6.3 其他段审计 (只查不改). 以 B.4 的键与别名为准, 核对正则兜底对顶层与 `build` 段的覆盖 (`node`, `bun`, `agent` 段没有别名, 也不由兜底读取), 结果写进附录 B.6; 缺口按待决登记 (Q9 起), 不扩大本阶段范围. 按 changelog 规范判断 P6 是否用户可感知, 是则 `v6.8.1` `fix` 加一条 (10 种语言, 放在 #596 一条之后); 文档页提到兜底差异时同步. 验收: 审计表, 待决编号与 changelog 判断写进本条.
  - 结果 (2026-11-12, issues-q6q7): 审计表见附录 B.6. 顶层 32 个别名中兜底缺 18 个, `build` 段缺 3 个规范键 (`id`, `number`, `time`, 正是 `toJson` 写出的键), `launchConfig` 段在 P6.2 之后无缺口; 另有两点与 Gson 不同: 段名不参与匹配 (同名键取文本中最后一处, 例如 `node.permissions`), 优先级按模式顺序 (总是取规范键). 登记 Q9 (顶层 18 个别名), Q10 (`build` 段规范键), Q11 (段名不参与匹配), 均按推荐项 "保持现状" 先行待确认, 未改代码.
  - changelog 判断: 用户可感知 (`project.json` 损坏到无法自动修复时, 用这 10 个别名写的启动选项从 "被忽略, 按默认值" 变为生效), 在 `v6.8.1` `fix` 中 #596 一条之后加一条, 10 种语言 (与 P5.4 同一次改动, 检查结果见 P5.4).
  - 文档页: `api/projectConfig.md` "键名与读取规则" 一节原已写 "这一还原只识别部分键", 补一句 6.8.1 起该还原能识别 `launchConfig` 的全部键与别名 (列出 10 个别名), 其他段仍只识别部分键; 文档站提交见 P5.4.

### P7 Q8 其余缺权限入口 (D8 / T10 / T11; 宿主, 文档站, 离线文档插件; 设备: 临时 AVD API 35 与 XQ-AT72 API 31)

可达性与各行的实测方式见 1.5. 每完成一条就勾选并回填证据; 设备结果写进附录 B.7 (B.5 留给 P5.3).

- [x] P7.1 Python 长时运行 (B.3 第 5 行, T4 的两道防御). (1) `core/plugin/python/PythonLongRunningExecution.kt` 的 `PythonLongRunningExecutionController.start` 在登记与 `startForegroundService` 之前查清单 (API 28+ `FOREGROUND_SERVICE`, API 34+ `FOREGROUND_SERVICE_SPECIAL_USE`). 缺少时抛 `PythonRuntimeHostException(LONG_RUNNING_NOT_ALLOWED)`, 原因写明缺少的权限名, 不登记, 不启动服务. (2) `external/foreground/PythonLongRunningForegroundService.kt` 的 `onCreate` 中 `startForeground` 包 try / catch: 失败时记日志, 通知注册表前台服务已停止, `stopSelf()`; `onDestroy` 在未进入前台时跳过 `stopForeground`. 验收: JVM 单测覆盖泛化后的守卫 (按类型的所需权限, 失败原因文本, 旧调用不变); 设备测试 (T10 的清单覆盖) 证明缺权限时抛出写明权限名的异常, 注册表为空, 服务未运行, 进程存活; 权限齐全时服务进入前台, 关闭后退出, 与修前相同. 打包应用实测做不到 (1.5), 以 Q20 选定的方式为准.
  - 结果 (2026-11-12, issues-q8): 共用检查按 T10 实现. `ForegroundServicePermissionGuard` 按服务类型给出所需权限 (camera, microphone, mediaProjection, specialUse) 与写明所缺权限的英文失败原因; 新增的 `service/ForegroundServiceManifest.kt` 读本应用清单, 另有只供测试设置的覆盖 `requestedPermissionsOverride`; `ForegroundService` 改用它读清单. 本条两道防御: `PythonLongRunningExecutionController.start` 在登记与 `startForegroundService` 之前查清单, 缺少时抛 `PythonRuntimeHostException(LONG_RUNNING_NOT_ALLOWED)`, 原因写明权限名; `PythonLongRunningForegroundService.onCreate` 的 `startForeground` 包 try / catch, 失败时记日志, 通知注册表并 `stopSelf()`, `onDestroy` 在未进入前台时跳过 `stopForeground`. 提交 `b553889de0`.
  - 验证 (Q20 = A): JVM `ForegroundServicePermissionGuardTest` 9 / 9 (克隆). 设备测试 `ForegroundServiceEntryPermissionDeviceTest` (清单覆盖, 在宿主进程内运行): 去掉全部 `FOREGROUND_SERVICE*` 时, API 35 AVD 报缺 `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, XQ-AT72 (API 31) 只报缺 `FOREGROUND_SERVICE`; 两台都等过 12 s 的前台服务启动超时, 注册表为空, 服务未运行, 进程存活. 权限齐全时两台的 Python 服务都进入前台, `close()` 后退出, 与修前相同. 数字见 B.7.
  - T7: 随宿主 APK 到达. 打包应用不能运行 Python (1.5), 与模板插件无关.
- [x] P7.2 Node 网页媒体与录音 (B.3 第 3, 4 行). `engine/RuntimeWebMediaService.kt` 与 `engine/NodeAudioRecorder.kt` (`NodeAudioRecordingService`) 的 `acquire` 在 `startForegroundService` 之前查清单 (API 28+ `FOREGROUND_SERVICE`; API 34+ 按本次申请的类型: 相机 `FOREGROUND_SERVICE_CAMERA`, 麦克风 `FOREGROUND_SERVICE_MICROPHONE`). 缺少时不启动服务, 以 `Result.failure(SecurityException)` 回调, 原因写明缺少的权限名; 脚本侧沿用已有的失败通道 (网页回调的 `webCallbackError`, 网页录制失败, 录音失败). `NodeAudioRecordingService.Lease` 的其他使用者 (`core/record/`) 一并受益. 验收: 设备测试 (清单覆盖) 断言回调失败且原因含权限名, `entryCount()` 为 0, 服务未运行, 进程存活; 权限齐全时 `acquire` 成功, 与修前相同. 依据写明为单测 + 设备测试 (清单覆盖) + 审读; 不做打包应用实测 (1.5: 发布版模板会自动保留配套权限).
  - 结果 (2026-11-12, issues-q8): `RuntimeWebMediaService.acquire` 与 `NodeAudioRecordingService.acquire` 在 `startForegroundService` 之前按本次申请的类型查清单 (T10 的共用检查), 缺少时不启动服务, 以 `Result.failure(SecurityException)` 回调, 原因写明权限名. 提交 `b553889de0`.
  - 依据 (逐行): 网页媒体一行, 设备测试 (清单覆盖) 在 API 35 AVD 上去掉全部 `FOREGROUND_SERVICE*` 时报缺 `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CAMERA`, `FOREGROUND_SERVICE_MICROPHONE`, 只缺类型权限时报缺后两项, 只录相机时只报缺 `FOREGROUND_SERVICE_CAMERA`; XQ-AT72 只报缺 `FOREGROUND_SERVICE`. 录音一行, AVD 分别报缺 `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE` 与 `FOREGROUND_SERVICE_MICROPHONE`, XQ-AT72 只报缺 `FOREGROUND_SERVICE`. 两行在两台上都是 `entryCount()` 为 0, 服务未运行, 进程存活. 权限齐全时设备测试只断言检查放行 (所缺权限为空); 检查之后的 `acquire` 代码未改动, 完整启动要运行时权限与网页或录音会话, 本次没有在设备上跑, 依据是审读. 脚本侧的失败通道 (网页回调的 `webCallbackError`, `startBackgroundRecording` 的 Promise 被拒绝, 录音失败) 沿用已有代码, 依据也是审读. JVM 单测覆盖按类型的所需权限与失败原因文本.
  - T7: 在 AutoJs6 内运行时随宿主 APK 到达; 在打包应用里属于运行时, 随 APK Builder Template 插件内含的 Runtime Kit 到达, 要用 6.8.1 或更高版本的模板插件重新打包.
- [x] P7.3 开机运行 (B.3 第 8 行). 先读 `ui/project/BuildActivity.java` 与打包应用设置页 (`res/xml/fragment_preferences_inrt.xml` 的 `key_run_on_boot_inrt`), 列 2-3 个方案, 用选择题请维护者选 (推荐项在前, 写明各方案的字符串数与返工量), 结果记为 D12 再实施 (D9-D11 已由 Q9-Q11 占用). 验收 (按 D12 补写): 打包时 runOnBoot 为 true 而自定义 permissions 不含 `RECEIVE_BOOT_COMPLETED`, 打出的清单仍含该权限, 其余用户权限不变, `project.json` 不改写; 打包应用设置页在清单缺少该权限时停用 "开机时" 开关并显示说明, 有该权限时照旧可用.
  - 结果 (2026-11-12, issues-q8): Q21 由维护者 16:06 选 "打包时自动保留 + 设置页提示" (推荐), 记为 D12 (实现提交 `b553889de0` 里按 D9 编号, `ef2c6dd30f` 改为 D12). 打包时: `RuntimeRequiredPermissions.withRequired(permissions, runOnBoot)` 在 runOnBoot 为 true 时补 `RECEIVE_BOOT_COMPLETED`, `RemoteApkBuildRequestPreparer` 用它生成打包请求. 设置页: `inrt/SettingsActivity` 经 `ForegroundServiceManifest` 读清单, 缺少该权限时 `key_run_on_boot_inrt` 不可用, 说明为新字符串 `summary_run_on_boot_missing_permission` (11 个 values 目录, 非 ASCII 标点 0).
  - 验证: JVM `ForegroundServicePermissionGuardTest` 含 runOnBoot 保留的用例 (9 / 9). 设备测试 `runOnBootSwitchFollowsTheManifest` (清单覆盖) 在 AVD 与 XQ-AT72 上都通过. 实际打包 (`q8_capture_check.py` 的 `boot`: runOnBoot 为 true, 用户清单 12 项不含该权限): AVD 与 XQ-AT72 打出的清单都是 13 项, 含 `RECEIVE_BOOT_COMPLETED`, 用户权限 12 / 12 保留.
  - T7: 打包时保留是宿主的处理, 随宿主 APK 到达, 与模板插件版本无关; 设置页的提示属于打包应用, 随模板插件内含的 Runtime Kit 到达.
- [x] P7.4 截图 (B.3 第 2 行; 最后做, R2). 动手前按 R2 核对 screen-capture 的占用; 可以改时: `core/image/capture/ScreenCaptureRequester.java` 在弹出系统录屏授权之前查清单 (API 28+ `FOREGROUND_SERVICE`; API 34+ `FOREGROUND_SERVICE_MEDIA_PROJECTION`), 缺少时以写明权限名的 `SecurityException` 走 `onRequestError`, 不弹授权, 不启动服务. 验收: 设备测试 (清单覆盖); 在 API 35 临时 AVD 上用去掉 `FOREGROUND_SERVICE_MEDIA_PROJECTION` 的打包应用实测 (修前现象 -> 修后现象, 系统授权对话框由维护者点); XQ-AT72 上权限齐全时截图正常.
  - 结果 (2026-11-12, issues-q8): 动手前按 R2 核对: 两个文件没有未提交改动, 之前最近的提交是 11-06 的 `2ce4e5d044`, screen-capture 在途的 capture-p5 没有声明占用它们. 只改了 `ScreenCaptureRequester.java`: 弹出系统录屏授权之前查清单, 缺少时以写明权限名的 `SecurityException` 走 `onRequestError`, 不弹授权, 不启动服务; `ScreenCapturerForegroundService.kt` 未改. 提交 `b553889de0`.
  - 验证: 设备测试 (清单覆盖) 在 AVD 上报缺 `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION` (去掉全部 `FOREGROUND_SERVICE*`) 与 `FOREGROUND_SERVICE_MEDIA_PROJECTION` (只缺类型权限), XQ-AT72 报缺 `FOREGROUND_SERVICE`; 两台都没有出现授权界面. 去掉 `FOREGROUND_SERVICE_MEDIA_PROJECTION` 的打包应用实测 (API 35 AVD, 修后模板): 不弹授权, images.requestScreenCapture 在 64 ms 内抛出写明该权限的 `SecurityException`, 12 s 后脚本仍在运行, 进程存活, 无 FATAL. 修前模板打包的同一应用 (API 35 AVD, 维护者点授权): 授权对话框 3.9 s 后弹出, 点 "开始" 后系统拒绝启动 mediaProjection 类型的前台服务, images.requestScreenCapture 抛出系统的 `SecurityException`, 没有截图, 进程存活, 无 FATAL; 即修前不崩溃, 而是同意授权之后才失败, 修后改为不弹授权, 直接报出所缺权限. 权限齐全时 (修后模板) 截图正常: API 35 AVD 1080x2400, XQ-AT72 (API 31) 1096x2560 (B.7).
  - T7: 随 APK Builder Template 插件内含的 Runtime Kit 到达, 已打包的应用要用 6.8.1 或更高版本的模板插件重新打包.
- [x] P7.5 验证与收尾. 隔离克隆构建 (不在共享工作区跑 Gradle); JVM 单测; 设备: 临时 AVD `issues_q8_api35` (API 35, 照 B.2 的做法重建, 用后删除, 不用也不改维护者预置的 `AVD_API_*`) 与 XQ-AT72 (API 31) 回归; `Issue594ForegroundServiceProducerDeviceTest`, `Issue594RequiredPermissionsDeviceTest`, `ForegroundServicePermissionGuardTest`, `RemoteProjectConfigCompatibilityTest`, `SharedStorageBuildConfigDeviceTest`, `ApkBuilderCompatibilityFacadeTest`, `AgentProjectCompatibilityTest` 全部通过; 脚本入库 `tools/issue594/` (`git add -f`, 输出每项 PASS / FAIL 与关键数值); 按 T7 写明每处修复随宿主 APK 还是随模板插件内含的 Runtime Kit 到达; 用户可见的新提示写全 11 个 values 目录; 宿主 changelog `v6.8.1` 10 种语言并重新生成; 文档站 `api/projectConfig.md` 的权限清单与 `launchConfig.runOnBoot` 等句子按新行为更新, 文档站 changelog 10 种语言, 重新生成并同步离线文档插件, 检查全部通过; 回填 B.3 的 "建议" 列, 附录 B.7, 附录 D; 看板子会话结果, 清理.
  - 结果 (2026-11-12, issues-q8): 隔离克隆构建与 JVM 单测; AVD 与 XQ-AT72 上的 7 个回归类全部通过, `issue594_fgs_check.py`, 截图的修后拒绝与开机运行的实际打包 (B.7; XQ-AT72 的 `Issue594RequiredPermissionsDeviceTest` 起初因凭据锁屏有 1 例超时, 解锁后重跑 2 / 2 通过); 脚本入库 (`q8_capture_check.py`); T7 写在 P7.1-P7.4; 新字符串写全 11 个 values 目录; 宿主 changelog `65aa4ba4ef` (`fix` 一条, `improvement` 一条, 10 种语言; `check_translations.py` 输出 `CHANGELOG_TRANSLATIONS_OK languages=10`, `generate_markdown.py --check` 输出 `MARKDOWN_OK languages=10 artifacts=22 mode=check`); 文档站 `b0d7d06` (`api/projectConfig.md` 新增 "缺少权限时的表现" 一节, runOnBoot 与常见问题的补充, `api/runtimeApis.md` 加链接, changelog 10 种语言) 与 `0caf9a4` (重新生成, versionCode 203), 离线文档插件 `1920072` (VERSION_BUILD 279); 检查: 文档站 `generate_markdown.py --check` (languages=10 artifacts=21), `normalize-markdown.py --check` (changed=0), `auto-generate-for-autojs6.bat --dry-run` (变化 6 个文件) 后 `--verify-offline` 通过 (插件测试与 debug / release APK 门禁, BUILD SUCCESSFUL 1m15s), `auto-generate.py --check` (current, 197 modules), `normalize_offline_docs.py --check` (changed=0); B.3 "建议" 列, B.7, 附录 D 已回填. AVD 上修前截图应用的实测 (维护者点授权) 为同意授权后系统拒绝启动前台服务, images.requestScreenCapture 抛出系统的 `SecurityException`, 不崩溃 (B.7), 与此前依据审读写下的 "崩溃" 不符, 已改正: 宿主 changelog `800ad96d18` (修复条目改写为修前实测现象, 10 种语言; `CHANGELOG_TRANSLATIONS_OK languages=10`, `MARKDOWN_OK languages=10 artifacts=22 mode=check`), 文档站 `f5fc87a` (`api/projectConfig.md` 的说明, 常见问题改题为 "打包应用同意截图授权后仍无法截图", changelog 10 种语言) 与 `e39e53a` (重新生成, versionCode 205), 离线文档插件 `4700b32` (VERSION_BUILD 281), `q8_capture_check.py` 的修前预期由 `crash` 改为 `unfixed` (授权后抛出系统的 `SecurityException` 或崩溃, `b6375798c4`); 检查: 文档站 `generate_markdown.py --check` (languages=10 artifacts=21), `--dry-run` (变化 3 个文件) 后 `--verify-offline` 通过 (BUILD SUCCESSFUL 1m), `auto-generate.py --check` (current, 197 modules), `normalize_offline_docs.py --check` (changed=0). 权限齐全时的截图 (维护者点授权) AVD PASS (1080x2400), XQ-AT72 解锁后 PASS (1096x2560), 见 B.7; XQ-AT72 已还原为原宿主 6641 (md5 fe59a68e), 测试包, 模板插件与打包应用已卸载; 临时 AVD `issues_q8_api35` 已关闭并删除. 宿主提交: `b553889de0`, `ef2c6dd30f`, `83c9a1cfc8`, `65aa4ba4ef`, `903c7aafe9`, `800ad96d18`, `b6375798c4`, `bbc555bf3f`, `ca10c01676` 与本次回填.

### P8 正则兜底补齐顶层别名与 `build` 规范键, 匹配前剔除三段 (D9 / D10 / D11, T20-T24; 宿主, 文档站, 离线文档插件; 测试为 androidTest, 需任一设备)

- [x] P8.1 先红. 新类 `ProjectConfigFallbackCoverageTest` (T24): 同一输入分别经正则兜底 (反射调用 `tryReadCrucialData`) 与 Gson 读取. (g) 顶层 18 个别名各取一个代表值 (基础项目里去掉对应的规范键), 断言兜底读到的值等于写入值且与 Gson 相同, 写回 (`toJson(true)`) 后该别名保留, 值不变, 不添加规范键, 与 Gson 路径的写回一致. (h) `build` / `buildInfo` 段的规范键 `id`, `number`, `time` 经兜底读出, 与 Gson 相同, 写回的 `build` 段与 Gson 路径相同; 既有的 `buildId` / `build_id` 等写法结果不变. (i) 段的反例, 比较 Gson 与兜底读出的全部关键字段: `node.permissions` 在顶层 `permissions` 之后; `agent.id` 不被当成 build id; 三段内含 `version`, `package`, `signature`, `ignore`, `feature`, `name`, `main`, `id`, `number`, `time` 时不影响顶层与 `build` 的结果; 5 个通用词写在 `launchConfig`, `build` 等嵌套对象里时不被当成顶层键; 含括号, 转义引号或段名文字的字符串值; 三段之一在文件末尾被截断 (T22). 驱动脚本加这几组与 `--expect p8-red`. 验收: 在修复前的构建上, 依赖新行为的用例失败, 数目与预计一致, 其余通过; 原 124 例结果不变, (c) (d) 输出与修前保存的逐字节相同; 数字写进本条与 B.1.
  - 结果 (2026-11-13, issues-q9q11): androidTest `ProjectConfigFallbackCoverageTest` (参数化, 53 例 = g 18, h 12, i 21, p 2), 驱动 `issue596_roundtrip_check.py` 加 g / h / i / p 四组, `--expect p8-red`, 按组统计, 并打印性能组的耗时. (h) 组为 `build` 与 `buildInfo` 各 6 例: 规范键 `id`, `number`, `time` 3 例按预计失败, 既有的 `buildId` / `build_number` / `build_time` 写法 3 例通过. 提交 `8ebddd4a8d`.
  - 修前 (XQ-AT72 / API 31, 宿主工作区 HEAD `e3e02c91d1` 的隔离克隆加本条测试, debug 6640): 177 例中通过 137, 失败 40 (g 18 / 18, h 6 / 12, i 14 / 21, p 2 / 2); 原 124 例 (a 10, b 10, c 30, d 2, e 16, f 55, `cloneForRemoteRequest` 1) 全部通过, (c) (d) 的 32 份输出用 `--save-evidence` 保存, 供 P8.2 逐字节比对.
  - 与预计 (38 = g 18, h 6, i 13, p 1) 的差别 2 例: `p-assets-1mb` (约 1 MB 的 `assets` 列表) 修前也失败, 兜底读成空列表 (Gson 48168 项), 原因是旧的列表模式在 ICU 上的回溯栈随列表长度增长, 超出上限后匹配静默失败, 属于修前就有的缺陷; 据此新增反例 `i-string-list-with-commas`, 修前把字符串 `"assets/a, b.js"` 按逗号拆成两项. 两者都由 P8.2 一并修复 (列表内容改由扫描器一遍读出).
  - 修前性能 (同一运行, 各 3 次取中位): `p-assets-1mb` 长 1048732 字符, 兜底 396 ms (读出空列表), Gson 34 ms; `p-node-section-1mb` (约 1 MB 的 `node` 段) 长 1048814 字符, 兜底 312 ms, Gson 24 ms.
- [x] P8.2 修复. 只改 `ProjectConfig.java` 与同包辅助类 (T20-T23). 验收: P8.1 全部通过; 原 124 例与 (c) (d) 输出不变; 剔除与匹配都是线性的, 约 1 MB 输入 (很长的 `assets` 列表, 很长的 `node` 段) 的耗时写进本条.
  - 结果 (2026-11-13, issues-q9q11): 新增同包辅助类 `ProjectConfigFallbackScanner` (T20, 一遍扫描: 剔除顶层 `node`, `bun`, `agent` 三段, 标出每个键所在的段, 并提供 `readStringList`); `tryReadCrucialData` 在剔除后的文本上匹配, 加 D9 的 18 个别名 (合成 9 个模式) 与 `build` 段的规范键 `time`, `number`, `id` (标 "优先", 只认 `build` / `buildInfo` 段的直接子键), 通用词按 T21 只认顶层键, 被拒的匹配从下一个字符继续查找; 列表模式只匹配到开括号, 列表内容由 `readStringList` 读出. JVM 单测 `ProjectConfigFallbackScannerTest` 15 例. 提交 `4fb3698cc9` (`ProjectConfig.java` +172 / -28, 扫描器 247 行, 单测 197 行).
  - 修后 (XQ-AT72 / API 31, 同一克隆加上 P8.2, debug 6640, 构建 14 分 15 秒): 177 例全部通过 (a 10, b 10, c 30, d 2, e 16, f 55, `cloneForRemoteRequest` 1, g 18, h 12, i 21, p 2); (c) (d) 的 32 份输出与修前逐字节相同 (`--compare` 32 / 32); JVM 单测 15 / 15. 驱动 `--expect fixed` PASS.
  - 耗时 (修后, 各 3 次取中位): `p-assets-1mb` 兜底 524 ms (529 / 522 / 524), 读出全部 48168 项, Gson 40 ms; `p-node-section-1mb` 兜底 222 ms (226 / 217 / 222), Gson 23 ms. 剔除与列表读取都是一遍扫描, JVM 单测另以约 1 MB 的输入设宽松上限 5 秒检查线性. `p-assets-1mb` 比修前慢约 130 ms, 是因为修前静默读成空列表, 修后真正读出 48168 项.
- [x] P8.3 审计, changelog 与文档. 更新 B.6 (缺口列与合计; "段名不参与匹配" 改写为修后的实际行为; 剩余差异写明); 新发现的差异只登记待决 (Q12 起). 宿主 changelog: 按规范判断改写 P6 的条目还是另加一条, 10 种语言, 重新生成; 文档站 `api/projectConfig.md` "键名与读取规则" 一节按 6.8.1 的实际行为改写, 文档站 changelog 10 种语言, 重新生成并同步离线文档插件. 验收: 判断与检查结果写进本条.
  - 结果 (2026-11-13, issues-q9q11): B.6 按 P8.2 之后的实际行为改写 (缺口列分 "P6.3 时" 与 "P8.2 之后", 合计改为三段都无缺口, "段名不参与匹配" 换成剔除三段与按段限定的说明, 补列表一遍读取, 剩余差异 5 点). 新差异登记 Q12 (段名别名写为规范名), Q13 (转义不还原), Q14 (全文匹配命中非顶层位置), Q15 (单引号), 均按推荐项 "保持现状" 先行 (附录 C).
  - 宿主 changelog 判断: 改写 P6.3 加的那条 `fix`, 不另加一条. 理由: 6.8.1 未发布, 规范要求同一功能的连续实现记录合并为最终行为; P8 与 P6 是同一个兜底的同一类问题 (用部分键名写的选项被忽略而按默认值处理), 另加一条会让同一版本出现两条重叠的描述. 新文案举例改为 launchConfig 的 showLogs, 顶层的 version 与 mainScript, build 的 id, 加上 "node, bun 或 agent 中的同名键被误当作项目配置读取", 附 "参阅 项目文档 > 键名与读取规则" 链接; 10 种语言, 位置不变, 生成 22 个文件. 提交 `027b0eb5b0` (33 个文件, 含 `--record-sync` 后的翻译基线).
  - 文档站: `api/projectConfig.md` "键名与读取规则" 末条改为父条目加 6 个子条目 (识别范围与 6.8.1 之前的差别, 只认顶层 / 只认 build 段的键与全文查找的其余键, 不读取三段, 规范键优先, 转义原样, 段名别名保存为规范名); 文档站 changelog 6.8.1 那条的尾句随之改写, 10 种语言, `generate_markdown.py` 生成 21 个文件. 提交 `03c1f2f` (内容), `f04ac04` (生成物, 文档 versionCode 208 -> 209); 离线文档插件 `0b88f5e` (3 个资产: projectConfig.html, changelog.html, 搜索索引; VERSION_BUILD 284 -> 285, 等于提交前 HEAD 计数 + 1).
  - 检查: 宿主 `check_translations.py` CHANGELOG_TRANSLATIONS_OK (10 种语言), `generate_markdown.py --check` MARKDOWN_OK (22); 文档站 `generate_markdown.py --check` MARKDOWN_OK (21), `normalize-markdown.py --check` changed=0 (197), `auto-generate.py --check` 生成物最新 (197 模块); BAT `--dry-run` 只改上述 3 个资产, `--verify-offline` 插件门禁 BUILD SUCCESSFUL (1 分 45 秒, debug / release APK 校验通过); 离线文档 `normalize_offline_docs.py --check` changed=0; 三个仓库 `git diff --check` 无输出.
- [x] P8.4 验证与收尾. 隔离克隆构建; JVM 单测; 设备上的往返测试与回归 (`RemoteProjectConfigCompatibilityTest`, `SharedStorageBuildConfigDeviceTest`, `ApkBuilderCompatibilityFacadeTest`, `AgentProjectCompatibilityTest` 与两个往返类), 测后装回原宿主; 宿主 `check_translations.py` 与 `generate_markdown.py --check`, 文档站与离线文档的检查, 各仓库 `git diff --check`; 回填第 0 节, B.1, B.6, 附录 C, 附录 D; 看板子会话结果, 清理.
  - 结果 (2026-11-13, issues-q9q11): 隔离克隆 `E:/.cache/issues-q9q11` (宿主工作区 HEAD `e3e02c91d1`) 修前与修后各构建一次 debug 6640; JVM 单测 `ProjectConfigFallbackScannerTest` 15 / 15; 往返测试 (两个往返类加 `ProjectConfigFallbackCoverageTest`, 共 177 例) 修前 137 / 177 (按预期), 修后 177 / 177; 回归 (XQ-AT72 / API 31, `device_common.py instrument`): `RemoteProjectConfigCompatibilityTest` 1 / 1, `SharedStorageBuildConfigDeviceTest` 3 / 3, `ApkBuilderCompatibilityFacadeTest` 1 / 1, `AgentProjectCompatibilityTest` 3 / 3. 测后 `device_common.py restore` 装回原宿主 6641 (md5 前缀 `fe59a68e`), 测试包与模板插件卸载, 设备临时文件已删.
  - 克隆里改动的 5 个文件与提交后 HEAD 中的逐个相同 (去掉 CR 后 md5 相同); 克隆基线之后共享区多了 19 笔提交, 除本主题的两笔外都没有改 `project/`, `apkbuilder/`, `inrt/` 与 `androidTest/.../apkbuilder/`, 所以上面的设备结果适用于提交后的 HEAD. 宿主检查与文档检查见 P8.3.
  - 回填: 第 0 节 P8 一行, 第 2 节与附录 A 的 D9 - D11, B.1 (g / h / i / p 四行), B.6, 附录 C (Q12 - Q15), 附录 D. 本地提交 (均未推送): 宿主 `8ebddd4a8d` (P8.1), `4fb3698cc9` (P8.2), `027b0eb5b0` (changelog), 本文为其后一笔; 文档站 `03c1f2f`, `f04ac04`; 离线文档插件 `0b88f5e`.

### P9 正则兜底保留段名原写法, 还原转义, 接受单引号 (D13 / D14 / D15, T25-T29; 宿主, 文档站, 离线文档插件; 测试为 androidTest, 需任一设备)

- [x] P9.1 先红. `ProjectConfigFallbackCoverageTest` 加 4 组 (T29), 同一输入分别经兜底与 Gson 读取, 比较全部关键字段与写回结构. (j) D13: 用 `launch`, `Launch`, `launch_config`, `buildInfo`, `build_info`, `BUILD` 写的段, 写回后顶层保留原写法, 不添加规范名; 规范写法作对照. (k) D14: 转义的双引号, 反斜杠, 控制字符, `\/`, `\'`, 反斜杠加换行, Unicode 转义 (含代理对) 在字符串字段 (`name`, `main`, `icon`, `versionName`, `build.id`, `launchConfig.slug`) 与列表项里还原, 写回后与 Gson 路径一致; 以 `\\` 结尾的值; T25 的对照 (未知转义, 不完整的 `\u` 原样保留). (l) D15: 单引号写的键与值, 混合引号, 单引号列表, 布尔与数值; 单引号字符串里的括号不计入深度 (其后的顶层通用词仍算顶层); 单引号写的 `node` 段被剔除; 单引号写的通用词在顶层与嵌套位置; 单引号字符串里写的双引号键不读; 对照 (修前修后都应通过): 未加引号字面量 `Tom's`, 双引号字符串与注释里的 `'name': 'x'`. (m) 组合: 单引号字符串里含 `\'`, 单引号写的段名别名 `'launch'` / `'buildInfo'` (段内含转义), 单引号列表项里的转义, 单引号字符串里的 `\'` 与括号. 性能组加 2 例: 约 1 MB 的双引号字符串值 (含转义) 与约 1 MB 的单引号字符串值. h 组 `holderOf` 收紧为按原段名取. 驱动 `issue596_roundtrip_check.py` 加 j / k / l / m 组与 `--expect p9-red`. 验收: 在修复前的构建上, 依赖新行为的用例失败, 数目与预计一致, 其余通过; 原 177 例中改变预期的逐条列出原因, 其余结果不变, (c) (d) 输出与修前逐字节相同; 数字写进本条与 B.1.

  - 修前 (XQ-AT72 / API 31, 宿主工作区 HEAD `7fa8dcb3be` 的隔离克隆加本条测试, debug 6640, 构建 7 分 44 秒): 222 例中通过 183, 失败 39 (h 3 / 12, j 10 / 13, k 8 / 9, l 9 / 14, m 7 / 7, p 2 / 4), 与驱动预设的各组预计数目相同 (`--expect p9-red` PASS). 修前就通过的新用例都是对照: j 组的 `canonical-launchConfig`, `canonical-build`, `launch-then-launchConfig`, k 组的 `unknown-escapes-kept`, l 组的 `single-quoted-generic-words-in-launchConfig`, `apostrophe-in-unquoted-literal`, `unclosed-single-quote`, `single-quoted-keys-in-double-quoted-string`, `single-quoted-keys-in-comments`. (c) (d) 的 32 份输出用 `--save-evidence` 保存, 供 P9.2 逐字节比对.
  - 原 177 例中改变预期的 3 例: `h-buildInfo-id`, `h-buildInfo-number`, `h-buildInfo-time`. 原因: `holderOf` 收紧为按原段名取 (T29), 修前兜底把 `buildInfo` 段写回为 `build`, 失败信息为 "section buildInfo is not saved", 正是 D13 要改的行为. 其余 174 例 (a 10, b 10, c 30, d 2, e 16, f 55, `cloneForRemoteRequest` 1, g 18, h 9, i 21, p 2) 修前全部通过. 另有 JVM 单测 `stringListsAreRead` 的预期按 D14 由 `c\"d` 改为 `c"d` (随 P9.2).

- [x] P9.2 修复. 只改 `ProjectConfig.java`, 扫描器与测试 (T25-T28), 保持线性, 不回溯. JVM 单测 `ProjectConfigFallbackScannerTest` 加单引号, 反转义, 段名记录的用例, `readStringList` 的转义预期按 D14 改. 验收: P9.1 全部通过; 原 177 例 (P9.1 列出的除外) 与 (c) (d) 输出不变; 约 1 MB 输入的耗时写进本条.

  - 修后 (XQ-AT72 / API 31, 同一克隆加上 P9.2, debug 6640, 构建 3 分 11 秒): 222 例全部通过 (a 10, b 10, c 30, d 2, e 16, f 55, `cloneForRemoteRequest` 1, g 18, h 12, i 21, j 13, k 9, l 14, m 7, p 4); (c) (d) 的 32 份输出与修前逐字节相同 (`--compare` 32 / 32); 驱动 `--expect fixed` PASS. JVM 单测 `ProjectConfigFallbackScannerTest` 25 / 25 (新增 10 例: 单引号字符串, 其中的转义引号, 只在记号开头开启, 未闭合的单引号, 键的候选判定, 段名记录, 闭引号, 反转义, 单引号列表项, 约 1 MB 的单引号输入扫描 54 ms).
  - 约 1 MB 输入的兜底耗时 (3 次的中位数, 修前 -> 修后, 括号内为同一输入两次运行的 Gson 读取): `p-assets-1mb` 524 -> 723 ms (28 / 51 ms), `p-node-section-1mb` 214 -> 320 ms (33 / 35 ms), `p-escaped-string-1mb` 514 -> 635 ms (20 / 19 ms), `p-single-quoted-string-1mb` 535 -> 1021 ms (11 / 12 ms); 后两例修前读出的值不对 (P9.1 的失败用例). 修后慢约 1.4-1.9 倍: 模式的开引号由 `"` 改为 `(["'])` 加反向引用后, ICU 不能再按单个字符快速定位候选起点, 单引号文本里的每个 `'` 也都成了候选起点. 扫描与读取仍是线性的: 扫描器一趟走完, 某处找不到闭引号后不再为同一种引号查找 (T26), 被接受的值的读取范围互不重叠. 兜底只在 Gson 与自动修复都失败后才走, 常见大小 (几 KB) 下耗时可以忽略; 同一设备上两次运行的 Gson 耗时也有起伏 (28 / 51 ms).

- [x] P9.3 审计, changelog 与文档. 改写 B.6 (段名, 转义, 引号三项的实际行为与剩余差异); 文档站 `api/projectConfig.md` "键名与读取规则" 里这三项差异的子条目删去或改写, Q14 那条保留; 宿主 changelog 按规范判断改写 `027b0eb5b0` 那条还是另加一条, 10 种语言, 重新生成; 文档站 changelog 10 种语言, 重新生成并同步离线文档插件; 新发现的差异只登记待决 (Q16 起). 验收: 判断与检查结果写进本条.

  - 结果 (2026-11-13, issues-q9q11): B.6 补上 P9.2 之后的段名, 转义与引号 (新增一小节), 剩余差异删去 Q12 / Q13 / Q15 三条, Q14 一条注明只对双引号写的键成立, 新增 Q16 (用转义写的键名不识别), Q17 (未加引号的键与字符串值不读, 未加引号的段名不剔除), 均按推荐项 "保持现状" 先行 (附录 C).
  - 宿主 changelog 判断: 改写 `027b0eb5b0` 那条 `fix`, 在 "用部分键名 ... 写的选项被忽略而按默认值处理" 里加上 "或单引号写的选项", 因为症状相同, 6.8.1 未发布, 规范要求同一版本内同一功能的记录合并为最终行为; 转义未还原与段名被改另加一条相邻的 `fix`, 因为症状不同 (读到的字符串带反斜杠, 保存后段名被改), 并进上一条会让一句话写三种症状. 10 种语言, 生成 22 个文件, `check_translations.py --record-sync` 后 `CHANGELOG_TRANSLATIONS_OK`, `generate_markdown.py --check` `MARKDOWN_OK` (22 个产物). 提交 `ed3a766e94` (33 个文件); 共享工作区里另一个会话在同一批 lang 文件第 60 行的未提交改动没有带入, 翻译基线按提交内容重算, 与本会话记录的相同.
  - 文档站 `api/projectConfig.md` "键名与读取规则" 的兜底子条目: 转义与段名别名两条改写为引号, 转义, 段名别名三条 (都写明 AutoJs6 6.8.1 起的行为与此前的行为; 引号一条写明未加引号的键与字符串值不识别, 转义一条写明正常读取会报错的转义保持原样, 用转义写的键名不识别), Q14 那条保留; 文档站 changelog 10 种语言在 P8 那条里加上 "接受单引号, 还原字符串中的转义, 用段名别名写的段保存后保留原写法". 提交: 文档站 `6d1b230` (内容), `33d488a` (生成, versionCode 210); 离线文档插件 `1c62b33` (VERSION_BUILD 286). 检查: 文档站 `generate_markdown.py --check` `MARKDOWN_OK` (21 个产物), `auto-generate.py --check` 197 个模块均为最新, `normalize_offline_docs.py --check` changed=0, `--verify-offline` BUILD SUCCESSFUL (debug / release 门禁通过); 门禁运行会把两个版本号再各加 1 而内容不变, 已改回.

- [x] P9.4 验证与收尾. 隔离克隆构建; JVM 单测; 设备上的往返测试与回归 (`RemoteProjectConfigCompatibilityTest`, `SharedStorageBuildConfigDeviceTest`, `ApkBuilderCompatibilityFacadeTest`, `AgentProjectCompatibilityTest` 与三个往返类), 测后装回原宿主; 宿主 `check_translations.py` 与 `generate_markdown.py --check`, 文档站与离线文档的检查, 各仓库 `git diff --check`; 回填第 0 节, 第 2 节, B.1, B.6, 附录 A, 附录 C, 附录 D; 看板子会话结果, 清理.

  - 隔离克隆 `E:/.cache/issues-q9q11-p9` (基线 HEAD `7fa8dcb3be`), 修前 / 修后构建见 P9.1 / P9.2, JVM 单测 25 / 25. 设备 XQ-AT72 / API 31: 三个往返类 222 / 222 (`LaunchConfigReversedAliasRoundTripTest` a - f 123 例, `RemoteProjectConfigCloneReversedAliasTest` 1 例, `ProjectConfigFallbackCoverageTest` g - m 与 p 98 例); 回归 `RemoteProjectConfigCompatibilityTest` 1 / 1, `SharedStorageBuildConfigDeviceTest` 3 / 3, `ApkBuilderCompatibilityFacadeTest` 1 / 1, `AgentProjectCompatibilityTest` 3 / 3; 测后装回原宿主 6641 (md5 一致), 测试包与模板插件已卸载, 宿主 files 下无测试残留.
  - 克隆里改动的 5 个文件与提交后 HEAD 中的逐个相同 (去掉 CR 后 md5 相同); 克隆基线之后共享区只多了 1 笔其他提交 (`50f45c62dc`, 只改 `docs/feedback-680/ROADMAP.md`), 没有改 `project/`, `apkbuilder/`, `inrt/` 与 `androidTest/.../apkbuilder/`; 本主题的 3 笔提交除这 5 个文件外只含 changelog 与生成文件. 所以上面的设备结果适用于提交后的 HEAD.
  - 宿主检查: `check_translations.py` `CHANGELOG_TRANSLATIONS_OK`, `generate_markdown.py --check` `MARKDOWN_OK` (在 HEAD 加本主题改动的导出副本上运行; 共享工作区里另一个会话对 lang 文件的未提交改动让工作区的基线暂时不符, 由该会话 `--record-sync`); 宿主, 文档站, 离线文档插件的 `git diff --check` 均无输出. 文档检查见 P9.3.
  - 回填: 第 0 节 P9 一行, 第 2 节与附录 A 的 D13 - D15, B.1 (h / j / k / l / m / p 六行), B.6, 附录 C (Q16 / Q17), 附录 D. 本地提交 (均未推送): 宿主 `b44e11439a` (P9.1), `c2a09a84bf` (P9.2), `ed3a766e94` (changelog), 本文为其后一笔; 文档站 `6d1b230`, `33d488a`; 离线文档插件 `1c62b33`.

### P10 issue #597 协议 run 的脚本结束后误报 "runtime 未被回收" (第二期; T30-T32; 宿主; 设备 XQ-AT72 API 31)

- [x] P10.1 复现与根因. 写一个按通信协议连接服务端模式 (默认端口 7347) 并下发 v1 `run` 命令的最小客户端, 放 `tools/issue597/` (Python, 可复用, 输出只保留每项通过 / 失败与关键数值); 在设备上复现 "run 后约 10 s 出现警告" 并与 `script.run` 请求对照; 核实根因 (调研笔记指向 `mScriptExecutions`, issue 正文归因于 `ScriptEngineService.onFinish`). 验收: 修前现象与根因写进 B.8.
  - 完成 (2026-11-15, issues-remote): `tools/issue597/protocol_client.py` (最小协议客户端与服务端模式助手) 与 `protocol_run_check.py` (7 个用例, `--expect issue|fixed`). XQ-AT72 修前 ok / error 各 1 条, 5 个不同 id 5 条, stop / same-id / rerun / script.run 0 条; 门禁 S17 的 shark 强引用链确认根因是 `DevPluginResponseHandler.mScriptExecutions`, issue 对 `onFinish` 的归因不成立; 客户端模式同样受影响 (1.7, B.8).
- [x] P10.2 修复. 脚本结束 (成功, 抛异常, 被停止) 后不再强引用其 execution / 引擎 / runtime; 运行中按 id `stop` 与同一 id 重复 `run` 的行为不变; 核对 VSCode 扩展是否依赖 "结束后仍能按 id 操作". 不采用 "内存诊断跳过 `$remote` 来源" 这类只压掉警告的做法; 认为需要改协议时登记待决, 不先行改协议; 遵守 `AGENTS.md` "脚本资源与静态引用" 一节.
  - 完成 (宿主 `2c9eb1415`): 新类 `pluginclient/RemoteScriptExecutions.kt` 只记 view id -> 执行 id (T30), `stop` 经 `ScriptEngineService.getScriptExecution` 查找运行中的执行, 引擎尚未创建时不再 NPE (T31). VSCode 扩展的 `stop` / `rerun` 只作用于运行中的脚本 (以文件路径为 id, `rerun` 为 stop 后 300 ms 再 run), 不依赖结束后的条目; 未改协议, 未压警告. 不新增进程级静态字段 (表是 `DevPluginService` 实例的成员, 只存 `Int`).
- [x] P10.3 验证. 设备上经协议 `run` 的三种脚本 (单行正常结束, 抛异常, 运行中被 `stop`) 结束后 15 s 内 0 条警告, `script.run` 对照不变; 内存门禁 (`docs/memory/ROADMAP.md` P2.3 与 `tools/memory`) 补一个协议 run 场景; 相关 JVM 与设备测试通过, `StaticReferenceGuardTest` 通过.
  - 完成 (宿主 `2c9eb1415`): 设备三种脚本修后 0 条, 5 个不同 id 0 条, stop / same-id / rerun / script.run 行为与修前相同 (B.8). 门禁新增 S17 (`GateScenarios.protocolRun`, `RuntimeLeakGateDeviceTest#s17ProtocolRun`, `run_gate.py` 的 S17; F 模式用同一 id 的 `stop`): 修前 N 20/20 留存 (+8.03 MB), 修后两种模式 0/20, S1 回归通过; 证据 `docs/memory/evidence/gate-XQ-AT72-6640-issue597-before|after-20261115.*`, `tools/memory/README.md` 与 `docs/memory/ROADMAP.md` 主表补 S17. JVM: `RemoteScriptExecutionsTest` 5 / 5, `StaticReferenceGuardTest` 9 / 9, `pluginclient` 包其余测试类全部通过.
- [x] P10.4 宿主 changelog (6.8.1 `fix`, 10 种语言, 带 `issue #597` 引用, 重新生成) 与回复草稿 `issue-597-reply.md` (第一期共享笔记目录).
  - 完成: 6.8.1 `fix` 一条 (10 种语言, 放在 "通过 VSCode 插件运行项目" 一条之后), 与 P11.4 的一条同一提交 (见 P11.4); 回复草稿按 T46 放第二期共享笔记目录 `issue-597-reply.md` (根因, 修法, 前后对照, 6.8.1 之前的规避).

### P11 issue #600 服务端模式切换网络后重新注册 mDNS 并刷新面板地址 (第二期; T33 起; 宿主; 设备: 切换两个 Wi-Fi 需维护者在手机上操作)

- [x] P11.1 复现与根因. 开启服务端模式与 "局域网发现", 让设备换网 (两个 Wi-Fi 之间切换), 电脑端浏览 `_autojs6._tcp` (工具放 `tools/issue600/`), 核实切网后 NSD 注册的实际表现与 "服务端模式" 面板显示的地址. 验收: 修前现象写进 B.9.
  - 完成: XQ-AT72 (API 31) 上 issue 的两个现象都没有复现 (系统 NSD 自行以新地址应答, 面板每秒刷新); 宿主侧确缺网络监听, 抽屉副标题刷新与按默认网络取地址三处 (B.9). 1.8 中 "面板只随连接状态刷新" 的读码有误, 已更正.
- [x] P11.2 修复. 服务端运行期间跟随默认网络变化重新注册发现服务, 面板 (与抽屉) 的监听地址随之刷新; 停止服务端或关闭 "局域网发现" 开关时注销回调与注册; 无网络, 只有移动数据, 短时间内连续切换都不崩溃, 不重复注册, 不残留回调.
  - 完成 (宿主 `48227e93d`): T33-T37. 新类 `pluginclient/ServerNetworkMonitor.kt` (默认网络回调与地址取法) 与 `ServerNetworkFollower.kt` (纯逻辑), `DevPluginDiscovery.reregister` (等系统撤下旧记录再注册), `DevPluginService.listeningAddress` / `serverAddress()` / `setLanDiscoveryEnabled`, 面板与抽屉改用新地址. 回调随监听注册, 停止服务端时注销; 关闭开关后不再注册, 但回调仍在 (只刷新地址), 与本条原文不同, 登记 Q34 (推荐保持, 已先行).
- [x] P11.3 验证. 真机切换两次 Wi-Fi 后, 电脑端按 mDNS 能发现新地址, 面板显示新地址, 已建立连接的行为与修前一致; 关闭开关后不再注册; 相关 JVM 测试通过.
  - 完成 (B.9): 最终构建上 svc 关开 Wi-Fi 时手机多次自行换到另一个已保存的 Wi-Fi (.131 <-> .212, 共 3 次以上), 每次换网后电脑端只发现一个实例且为新地址, 面板, 抽屉 (打开后读) 与 `listeningAddress` 都是新地址, 注销 / 注册各 1 次, 经 adb forward 的开发连接仍应答 `sys.info`; 3 秒内开关三次 (flap) 只重新注册一次; `--lan off` 换网后 0 次注册, mDNS 无实例. 维护者手动切换的一轮 (manual) 在 30 分钟内未操作, 改以 svc 引起的真实换网验收, 可选补跑. JVM: `ServerNetworkFollowerTest` 7 / 7, `StaticReferenceGuardTest` 9 / 9, `pluginclient` 包共 52 项全部通过.
- [x] P11.4 宿主 changelog (10 种语言, 带 `issue #600` 引用), 文档 (文档站有服务端模式或局域网发现的说明时同步修改并同步离线文档插件), 回复草稿 `issue-600-reply.md`.
  - 完成 (宿主 `2f331f280`): 6.8.1 `fix` 一条 (10 种语言, 放在 "局域网发现启动失败" 一条之后), 与 #597 一条同时写入, `translation_baseline.json` 已记录, CHANGELOG / README 重新生成; `check_translations.py` OK (10 种语言), `generate_markdown.py --check` OK. 文档站与离线文档没有服务端模式或局域网发现的说明 (检索 `AutoJs6-Documentation` 无相关页面), 不改. 回复草稿 `issue-600-reply.md` 在第二期共享笔记目录 (T46).

### P12 issue #598 与 PR #599: project.json 旧键与手动 "改用规范键名" (第二期; D16 / D17, T40-T46; 宿主, 文档站, 离线文档插件; 设备 bek749scrwv4wo8h)

- [x] P12.1 样例与死代码 (PR #599 中采纳的部分, D17). 3 个布局样例改用规范键 (`"hideLogs": true` 改为 `"logsVisible": false`, `displaySplash` 改为 `splashVisible`, `splashText` 改为 `slug`, 去掉 `stableMode` 与 `scripts`); 删除 `default_stable_mode` 复选框及只给它设主题色的代码; 删除 `LaunchConfig.kt` 注释掉的 permissions 块与 `ProjectConfig.java` 三处注释掉的 scriptConfigs 块; 检索别处是否还用旧键并一并处理 (1.9, T43). 验收: 项目配置页在设备上显示正常; 三个样例打包后的启动配置与修改前一致; 相关 JVM 测试通过.
  - 结果: 宿主 `a08241f6c` (带 `Co-authored-by: X-SCI-TECH`). 3 个样例改后与 PR #599 的文件逐字节一致. `text_stable_mode` 仍被无障碍设置等处使用, 字符串资源不删 (11 个目录都不动). 另改 "协程" 2 个样例 (`ignore` 改为 `excludeDirs`) 与 `assets-inrt/project/project.json` (`build_id` 等改为 `id` / `number` / `time`); 文档站与模板插件仓库无需改 (1.9). 设备: `samplesReadLikeBefore` (新旧样例读取的字段快照与打包请求的序列化结果都相同) 与 `packagedAppsKeepLaunchConfig` (3 对样例用真实模板插件打包, 打包进 APK 的 `project.json` 除 build 段外相同) 通过, 截图与打包摘要见 B.10.
- [x] P12.2 手动 "改用规范键名" (D16, T40-T42, T44). 往返测试加一组: 各类别名键与段名别名, 执行后文件只含规范键, 值的语义不变, 反向别名已取反, 再保存逐字节稳定; 没有别名键的文件不显示入口或操作为无变化; 经正则兜底读出的损坏文件不允许改用 (T41); 字符串 11 个目录写全. 验收: 设备上对含 `hideLogs` / `displaySplash` / `splashText` / `launch` 段名的项目执行, 结果与预期一致, 打包出的应用行为不变.
  - 结果: 宿主 `d4415cc98`. `ProjectConfig.fromJsonForCanonicalKeys` / `getAliasKeys` / `useCanonicalKeys` / `KeyAlias`, 项目配置页溢出菜单与确认对话框 (`TableOrStacked`: 放得下时三列表格, 窄屏每键两行; 第一版在 720 px 宽的设备上把 `displaySplash` 折成 `displaySpla` / `sh`, 已改), 6 条字符串 x 11 个目录. `ProjectConfigCanonicalKeysTest` 99 例 (每个别名与反向别名的 true / false, 5 种写法变体, 4 种段名别名含 `"launch": null`, 3 个旧样例, 全部反向别名, 设备项目, 规范键与别名混写, 5 个新样例与只含规范键的文件, 2 个损坏文件) 作为往返驱动的 u 组全部通过; 页面测试中设备项目 (`package`, `version`, `launch` 段, `hideLogs: true`, `displaySplash: false`, `splashText`) 改用后文件等于预期输出, 之后正常保存逐字节相同, 改用前后打包的 launchConfig 相同. 设备数字见 B.10. 在 `d4415cc98` 上重新编译 (`assembleAppDebug`, `compileAppDebugAndroidTestKotlin`) 与 JVM 单测 (project 包 3 类, `StaticReferenceGuardTest`) 通过.
- [x] P12.3 文档与 changelog (T45).
  - 结果: 文档站 `187fbf6` (`api/projectConfig.md` "保存时的行为" 下新增 "改用规范键名" 一节, "保存时的行为", "反向别名", "来自 AutoJs4 与 AutoX 的键" 与常见问题加链接; progress; 10 语言 changelog v6.8.0 第 15 条与 `api/changelog.md`), `6255c35` (重新生成的 HTML / JSON / 搜索索引), `59815fe` (versionCode 231); 离线文档插件 `9f949e9` (6 项资产, provenance 指向 `6255c35`, VERSION_BUILD 302). 检查: `normalize-markdown.py --check` changed=0, `generate_markdown.py --check` MARKDOWN_OK languages=10 artifacts=21, `auto-generate.py --check` 一致, `--dry-run` 后 `--verify-offline` 通过 (单测, debug / release APK 门禁, release APK 267 个文件, 20802566 字节). 宿主 `45e5721b2`: v6.8.1 feature 1 条 (放在 "打包应用支持 pdf 模块" 之后, 带 issue #598 与文档链接) 与 improvement 2 条 (放在 runOnBoot 一条之后, 都带 `(by X-SCI-TECH)` 与 issue #598 / pr #599), 10 种语言; `CREDITED_PULL_REQUESTS` 加 #599, 抓取脚本把 X-SCI-TECH (X.Tech, 1, 2026/11/14) 放进贡献表, 数据日期 2026/11/15. 检查: `check_translations.py` CHANGELOG_TRANSLATIONS_OK languages=10 (首次报 ru / ar 的 "3 个" 写成了单词, 已改为数字), `generate_markdown.py --check` MARKDOWN_OK languages=10 artifacts=22, `test_markdown*` 24 例 OK; 新增字符串无全角标点.
  - 提交方式: 共享工作区的 `lang_*.json` 与生成文件当时有 issues-remote (#597 / #600) 未提交的条目, 本条的 changelog 在隔离克隆中生成后经临时索引只提交 "HEAD + 本条", 再把本条合进工作区并重新生成, 工作区相对新 HEAD 只剩对方的条目.
- [x] P12.4 回复草稿 (T46, 简体中文, ASCII 标点): `issue-598-reply.md`, `pr-599-reply.md`, `pr-vscode-38-reply.md`, `pr-docs-16-reply.md`, 放第二期共享笔记目录.

### P13 较早条目的调查与回复草稿 (第二期; T50-T51; 只读调查, 不改产品代码; 设备: 临时 AVD `issues_triage_api33`, 已删)

背景: 2026-08 至 11 月一批已打标签但本地没有处理记录的条目 (research-01 第三节). 每条的结论, 证据 (文件与行号), 实验数据, 未确认项与建议在 `D:/idea-projects/.claude/boards/notes/issues/research-02-older-items.md`; 回复草稿在本主题共享笔记目录 (T51).

- [x] P13.1 宿主 #581 (选择器 `depth: 1` 开发模式与打包应用不一致). 结果: 6.7.0 的对象选择器 (`UiSelector.checkSelectorMap`) 没有 `java.lang.Integer` 分支, 标量 `Integer` 抛 "Invalid selector map element", 列表元素是 `Double` 时 `"1.0".toInt()` 抛错, 表现取决于交来的数值类型; 6.8.0 改用 `SelectorMapParser` (`d9272c7fa`), 本地 master 的 `core/automator/selector/` 与 6.8.0 相同. AVD API 33 设置首页实测: 6.7.0 宿主 (target 36) 与打包应用 (target 29) 都在 `{depth: 1}` 上抛 Integer 错误, `{depth: [1]}` 都可用, 节点树都是 142 个且各层相同; 6.8.0 宿主与打包应用 (都是 target 37) 22 项全部一致. 报告者那边两边的差异未能复现 (需要其运行方式与目标应用). 回复草稿 `issue-581-reply.md`; 待决 Q47 (补 Integer 用例).
- [x] P13.2 宿主 #574 (打包应用升级 Target SDK). 结果: 6.8.0 已完成, `77ea3d6bf` 把 `TARGET_SDK_VERSION_INRT` 29 -> 37, 6.8.0 changelog 第 14 行已写; 取值链 `version.properties` -> `Versions.kt:46-47` -> inrt flavor -> Runtime Kit -> 模板插件, 打包时不改写; 逐级行为变化与验证见 `docs/dev/android-sdk-37-roadmap.md` P3.3 / P3.4; 与 inrt-slim 无关. 实测 6.8.0 打出的包 targetSdk 37. 回复草稿 `issue-574-reply.md` (中英); 待决 Q46.
- [x] P13.3 宿主 #566 / #568 (启用 Paddle OCR 插件 bindService 失败, 打包勾选 Paddle 仍报错). 结果: 6.8.0 已有 `PluginAutoWake` (绑定被拒即唤醒重绑, `b905998a8`) 与插件中心手动激活, ColorOS 实测见 `docs/api-coverage/P6-2-COLOROS-2026-11-02.md`; #568 的报错来自 6.7.0 打包时绑定插件失败 (`ApkBuilder.selectPluginServiceOrThrow`), 6.8.0 打包先唤醒再重试并给出具体原因 (只支持 PP-OCRv3, ONNX Runtime 版还需 OpenCV). AVD 实测 6.8.0 + 模板 1.2.27 + PP-OCRv3 2.1.0: 未装 OpenCV 时报明确错误, 装 OpenCV 1.1.5 后打包成功 (83.7 MB), 打包应用 OCR 结果与开发模式相同. 未实测: 鸿蒙 4.2 (无设备), ColorOS 上打包时的唤醒 (Q48). 回复草稿 `issue-566-reply.md`, `issue-568-reply.md`.
- [x] P13.4 宿主 #580 / #422 (不支持 while 循环). 结果: #422 已由报告者查到原因 (自己的 `engines...forceStop()` 停掉了其他脚本), 不是缺陷; #580 无复现信息, 可能与 6.8.0 修复的循环体内 `const` 每轮不重新赋值 (`c814fb743`) 有关. 回复草稿 `issue-422-reply.md` (关闭), `issue-580-reply.md` (追问); 待决 Q50.
- [x] P13.5 其他仓库与宿主 #592 / #588. 结果: MCP Server #1 (6.8.0 已发布, 插件 1.3.0 要求 6.8.0) 与 VSCode 扩展 #37 (扩展 1.1.0 的 `autojs6.save.keepRelativePath` + 宿主 6.8.0 `saveFile` 建父目录, 扩展 changelog 已引用 #37) 可以回复并关闭; 宿主 #592 是环境原因, 致谢关闭, 文档说明见 Q49; 宿主 #588 与 3-Stone AI 1.6.0 修复的 "表单下滑收起并丢失已填内容" 吻合, 请其更新到 1.7.0; 文档站 #14 信息不足, 追问并请其到宿主仓库提 issue (Q51). 没有发现缺功能. 回复草稿 `mcp-server-issue-1-reply.md` (中英), `vscode-issue-37-reply.md`, `issue-592-reply.md`, `issue-588-reply.md`, `docs-issue-14-reply.md`.
- [x] P13.6 汇总. 结果: research-02 写成 (结论一览, 每条的证据与未确认项), 11 份回复草稿, 本节, 第 0 节一行, 第 3 节 T50 / T51, 附录 C (Q46 - Q51) 与附录 D 回填; 待决都未先行 (本阶段不改代码). 探针脚本与结果 JSON 在本主题共享笔记目录的 `issues-triage-probes/`.

### P14 issue #575 RapidOCR JNI 结果转换的局部引用 (第二期; T65-T67; 插件 `../AutoJs6-Plugin-Rapid-OCR-PP-OCRv3` 与 `../AutoJs6-Plugin-Rapid-OCR-PP-OCRv6`; 只读 AVD API 24 / 25 / 27 / 35)

结论: 问题属实 (修前 Android 7.x 在约 36 个文本块时进程中止), 但两个插件仓库已于 2026-09-15 修复 (T65), 本期没有代码改动, 也不出版本 (T66, Q60). 证据见 B.12.

- [x] P14.1 核实与复现. 修前 (插件 v1.0.0; 宿主 6.8.0 之前内置的 `libs/rapidocr`, 例如 issue 引用的 `ed3eb10e88`, 逻辑相同, 只少了异常检查) 每个文本块留下 14 个局部引用: `newJBoxPoint` 的 FindClass ArrayList 与列表 2 个, 每点 FindClass Point 与点对象 2 个 (4 点共 8 个); `getTextBlock` 的文本, 置信度数组, FindClass TextBlock 与文本块对象 4 个; 循环里每点 / 每块都重复 `FindClass` / `GetMethodID`. 现行代码没有未释放的局部引用 (T65); 同目录其他 JNI 代码 (`main.cpp`, `BitmapUtils.cpp`, `OcrUtils.cpp`, `OcrLite.cpp`, `JniUtils.h`) 的循环里不创建局部引用, `BitmapUtils.cpp` 4 处 catch 内的 `FindClass` 未释放, 但每次调用至多 1 个且不在循环里, 不影响. 实测表上限: API 24 / 25 为 512 (溢出即 SIGABRT), API 27 为 8388608, API 35 为 33554432 (Android 8.0 起可扩容); 修前代码在 API 24 / 25 的第 36 块中止, 在 API 27 / 35 上 20000 块 (约 28 万个引用) 也不溢出, 只是占用增长. 插件 minSdk 24 (`version.properties` 的 `MIN_SDK_VERSION`). (issues-rapidocr, 2026-11-15)
- [x] P14.2 修复与验收. 不改代码 (T65). 验收: 同一输入的结果摘要修前修后逐字节一致 (API 24 上 1 / 10 / 35 块, API 27 上 1 - 5000 块, API 35 上 100 - 20000 块); 现行代码在 API 24 / 25 / 27 / 35 上 20000 块不溢出; 端到端 API 24 + 宿主 6.8.0 + 插件 1.0.6 发布包识别 180 个文本块 (v3 / v6 各 180 / 180) 正常; 两个仓库的 `tools/jni` 测试在 API 24 (x86), 25 / 35 (x86_64) 都通过, 峰值 9 个引用; `prepush_check.py --no-gradle` 两个仓库都是 5 / 5. (同上)
- [x] P14.3 审计其他 OCR 插件. 只有 Paddle-Lite 版 (`AutoJs6-Plugin-Paddle-OCR-PP-OCRv3-Paddle-Lite`) 有自写 JNI: `forward` 把全部结果序列化为一个 `float[]` 返回, 引用数与文本块数无关, 初始化路径的临时引用已于 2026-09-15 修复 (`60cb756`), 无同类问题. Paddle v3 (ONNX Runtime 版 2.0.0), v4, v5, v6 与 ML Kit OCR 没有自写 JNI 代码 (结果在 Kotlin 中组装, 原生部分只有 OpenCV / ONNX Runtime 的官方 Java 绑定). 无需修复, 不登记 "是否一并修"; 非 OCR 的 10 个带自写 JNI 的插件是否做同类审计登记为 Q61. (同上)
- [x] P14.4 版本与 changelog: 不适用 (T66, Q60). 两个仓库的 HEAD 与 origin/master 同步, 本期无本地提交; 已公开的 1.0.5 / 1.0.6 都含修复. (同上)
- [x] P14.5 回复草稿 `issue-575-reply.md` (第二期共享笔记目录 `C:/Users/wu2du/AppData/Local/Claude-Data/claude_pzs8sxrjxfjjc/side-session-notes/local_0497c609-cfc6-4890-a7ce-1304adda2870/`): 结论, 各 Android 版本的影响, 修复做法与所在版本 (1.0.5 起), 验证. (同上)

### P16 3-Stone AI issue #1 在线服务自定义请求头: 调研与设计 (第二期; T70-T74; 只读插件仓库, 不写代码)

背景: SuperMonster003/AutoJs6-Plugin-Three-Stone-AI#1 (2026-11-05, 报告者 759855630, 环境 AutoJs6 6.8.0 (6640) + 3-Stone AI 1.5.0): OpenCode Go 的 OpenAI 兼容接口要求每个对话稳定的 `x-opencode-session`, 在线服务 (代码里叫 profile) 配不了请求头, 请求返回 400. 维护者 2026-11-15 决定先在本主题出设计 (Q30), 实现归 3-stone 主题新一期 (看板 `../.claude/boards/3-stone.md`, 该主题新待决从 Q31, 新决策从 D160 起). 设计笔记 (结论摘要, 证据行号, 各分叉的选项表与工作量): `../.claude/boards/notes/issues/research-03-stone-ai-custom-headers.md` (下称 research-03). 插件基线 HEAD `0e6a1f5` (1.7.0, VERSION_BUILD 357).

- [x] P16.1 现状 (research-03 第 1 节). 结果: `OnlineAiProfile` 没有请求头字段, 严格 JSON 编码遇未知键整份拒绝, 新字段要升 schema 6 且 1.7.0 及更早版本读不出 (`profile/OnlineAiProfileCodec.kt:150-172`); API Key 按服务存 Android Keystore 加密记录, 导出与复制都不带密钥; 全插件只有一处构造推理请求, 三种协议共用 (`backend/OpenAiCompatibleRequest.kt:56-97`), 但现有 `fixedHeaders` 无冲突检查, 能静默覆盖 Authorization 等内置头; 聊天的后端会话在上下文压缩, 换模型, 重启时会重建 (`ChatGenerationCoordinator.kt:495-545`, `:604`), 所以 issue 建议的 "在 `createSession` 生成" 做不到每个对话稳定; 插件不记录请求头, 错误详情已脱敏 API Key; 宿主协议只传 targetId 与生成选项, 脚本碰不到服务配置; 3-Stove Agent 经宿主按 targetId 调用, 每步都是一次性请求; 插件未接入宿主的设置迁移契约.
- [x] P16.2 需求核实 (research-03 第 2 节). 结果: 官方文档 (Go 页与 Harnesses 页) 要求每个对话一个稳定的会话号, Go "requires it", 示例 `ses_...`, 不规定格式; 2026-11-15 不带密钥实测: OpenAI 兼容, Anthropic, Google 三种端点缺头或空值都返回 400 `MissingSessionID`, 带任意非空值 (含无前缀 UUID, 1024 字符) 即变 401 缺密钥, issue 评论里的 `/zen/go/v1` 相同. 其他网关: Helicone (`Helicone-Auth` 保密, `Helicone-Session-Id` 每对话), Cloudflare AI Gateway (`cf-aig-authorization` 保密), Portkey (`x-portkey-api-key` 保密, `x-portkey-provider` 固定), OpenRouter (`HTTP-Referer`, `X-OpenRouter-Title` 可选署名); 5 家中 4 家要发插件不认识的头, 结论是做通用机制并给 OpenCode Go 预设.
- [x] P16.3 设计 (research-03 第 3 节). 结果: 10 个分叉各 2 - 4 个选项; 推荐方案: 每个服务最多 16 条请求头, 每条选 固定值 / 保密值 / 每个对话自动生成; 内置头一律不可自定义 (报错, 不覆盖); 保密值按 API Key 对待 (加密存储, 遮挡, 错误详情脱敏, 不随导出); 会话号按服务 ID 与对话 ID 派生 (T73), 同一对话换模型不换号; 三种协议都支持; 服务详情页加 "请求头" 行 + 二级页 + 居中对话框, 常用预设折叠, OpenCode Go 缺头时编辑页提示一键添加; 脚本侧不开放, 宿主协议与最低宿主不变; 3-stone 新一期单独发 1.8.0. 推荐方案约 5.5 - 6 个子会话工作日; 派生决策 T70 - T74.
- [x] P16.4 汇总. 结果: research-03 写成 (开头为结论摘要与总工作量); 待决 Q65 - Q74 登记到附录 C 与看板 (均未先行, 建议分三轮出题: Q65 / Q67 / Q68 / Q70, Q66 / Q69 / Q71 / Q74, Q72 / Q73; 选项依赖见 research-03 4.2); issue 回复草稿 `stone-ai-1-reply.md` (第一期共享笔记目录, 说明已受理与计划, 不承诺版本与日期); 未在 GitHub 发言.

交给 3-stone 新一期的实现条目建议 (Q65 - Q74 拍板后由该主题转写为自己的 D / 阶段编号, 本文不实施):

1. 数据与存储: profile 增加请求头 (T70), codec schema 6 按需写 (T71), 保密值加密记录 (T72), 删除 / 复制 / 导入 / 改目的地的同步清理.
2. 请求层: `OnlineAiRequestSupport.prepare` 合并自定义头并做冲突检查, 三个协议适配器传入; 错误详情脱敏扩展到保密值; 对话键经 `AiBackendSessionRequest` 贯通到聊天, 摘要检查点, 脚本会话与连接测试 (T73).
3. 界面: 入口行, 二级页, 对话框, 常用预设, OpenCode Go 提示; 仓库已有的全部 values 语言目录同时写全; 标题唯一性检查.
4. 收口: changelog 10 种语言, `.readme` 10 种语言, 单测 + 仪器测试 + 不用真实密钥的真机验收 (T74), 发布.

### P15 正则兜底按反转义后的名称比较键名与段名, 接受未加引号的键, 值与段名 (D18 / D19, T75-T79; 宿主, 文档站, 离线文档插件; 测试为 androidTest, 设备 bek749scrwv4wo8h)

- [x] P15.1 先红. `ProjectConfigFallbackCoverageTest` 加 2 组 (T79), 同一输入分别经兜底与 Gson 读取, 比较全部关键字段与写回结构 (`verifyAgainstGson`). (n) D18, 9 例: 用 Unicode 转义写的顶层键与别名 (例如 `"n\u0061me"`), `launchConfig` / `build` 段内的键, 段名别名, 单引号写的转义键, 用转义写的 `node` 段名与 `bun` / `agent` 段名 (段内同名键不得读到), 非顶层位置用转义写的通用词, 键名里被转义的引号 (`"a\"name":` 只是键 `a"name`). (o) D19, 12 例: 未加引号的键与值, 未加引号的键配加引号的值, 数字与 `true` / `false` 写给字符串类型的键, 未加引号的 `launchConfig` / `build` 段与段名别名, 顶层与 `launchConfig` 里未加引号的通用词, 未加引号的 `node` 段名, `node` 段里未加引号的 `permissions` 不被读取, 未加引号的键中间的引号 (`x"name":` 是键 `x"name"`); 对照 (修前修后都应通过): 字符串值里的冒号与逗号不被当作键, `bun` / `agent` 段里未加引号的键. 往返驱动加 `--expect p15-red`, P15_RED 列出修前应失败的 n / o 用例.

  - 修前 (bek749scrwv4wo8h / Redmi 22120RN86C, Android 13 / API 33; 设备上已装的宿主 6642 (2026-11-21 构建, 含 P9.2 与 P12, 不含 P15.2) 只换装本条的测试 APK): 243 例 (u 组只在 `--expect fixed` 时运行) 中通过 224, 失败 19 (n 9 / 9, o 10 / 12). 原 222 例 (a 10, b 10, c 30, d 2, e 16, f 55, `cloneForRemoteRequest` 1, g 18, h 12, i 21, j 13, k 9, l 14, m 7, p 4) 修前全部通过; o 组修前就通过的 2 例是对照 `colons-and-commas-in-string-values` 与 `unquoted-keys-in-bun-and-agent-sections`. 驱动最初的 P15_RED 只列了 n 组 8 例, `escaped-quote-in-key-name` 修前也失败 (旧模式在被转义的引号之后匹配到 `name`, 正是 T76 要改的), 已按这次运行补进 P15_RED, 补上后驱动的预计清单与这次的失败清单相同. (c) (d) 的 32 份输出用 `--save-evidence` 保存, 供 P15.2 逐字节比对.

- [x] P15.2 修复. 只改 `ProjectConfig.java`, 扫描器与测试 (T75-T78), 保持线性. 扫描器一趟找出全部键 (后跟冒号的字符串或未加引号的字面量), 记下反转义后的名称, 清洗后的名称与所在的段; 兜底的每条规则改为在清洗后的名称集合里查找, 同一规则内取文件中最靠后且值能读出的一个, 不再用正则表达式匹配键名; 剔除三段与识别 `launchConfig` / `build` 段都按清洗后的段名判断. JVM 单测 `ProjectConfigFallbackScannerTest` 加转义键名, 未加引号的键, 值与段名, 字面量的结束字符, 关键字与数值的用例. 验收: P15.1 全部通过; 原 321 例与 (c) (d) 输出不变; 约 1 MB 输入的耗时写进本条.

  - 修后 (同一设备; 隔离克隆 `E:/.cache/issues-fallback-p15` (基线 HEAD `5e9bc11e4`) 加 P15.1 / P15.2 的 debug 构建, 工作机构建 5 分 16 秒): 342 例全部通过 (a 10, b 10, c 30, d 2, e 16, f 55, `cloneForRemoteRequest` 1, g 18, h 12, i 21, j 13, k 9, l 14, m 7, n 9, o 12, p 4, u 99); (c) (d) 的 32 份输出与修前逐字节相同 (`--compare` 32 / 32); 驱动 `--expect fixed` PASS.
  - JVM 单测 `ProjectConfigFallbackScannerTest` 33 / 33 (新增 8 例: 转义键名的反转义与清洗, 用转义写的段名被剔除, 未加引号的键与段名, 含引号与被转义引号的字面量, 字符串值里的冒号与逗号不是键, 字符串值, 数值与布尔值的读取). 工作机上运行的 JVM 单测 60 例中只有 `AgentScriptCatalogTest.symbolicLinksOutsideTheApprovedRootCannotRegisterOrLaunch` 失败, 是已知的符号链接差异 (克隆基线早于跳过这类用例的 `fa7aa28a6`); 用 `BUILD_GATE_LOCAL=1` 在本机复核: `AgentScriptCatalogTest` 11 例 0 失败 (该例跳过), `ProjectConfigFallbackScannerTest` 33 / 33.
  - 约 1 MB 输入的兜底耗时 (3 次的中位数, 修前 -> 修后, 括号内为修前 / 修后两次运行的 Gson 读取): `p-assets-1mb` 1266 -> 61 ms (101 / 64 ms), `p-node-section-1mb` 472 -> 51 ms (61 / 74 ms), `p-escaped-string-1mb` 1175 -> 48 ms (46 / 51 ms), `p-single-quoted-string-1mb` 1960 -> 53 ms (30 / 28 ms). 修后快约 9-37 倍, 与 Gson 读取同一量级: 修前每条键规则各用一个 ICU 正则在全文上查找 (单引号文本里每个 `'` 都是候选起点, 见 P9.2), 修后扫描器只走一遍, 规则在名称集合里查找, 被接受的值的读取范围互不重叠. 修前的数字比 P9.2 (XQ-AT72) 高, 是设备不同.

- [x] P15.3 审计, changelog 与文档. 改写 B.6 (键名比较, 段名, 字面量的实际行为与剩余差异); 文档站 `api/projectConfig.md` "键名与读取规则" 里引号与转义两条子条目改为现状; 宿主 changelog 加一条 (10 种语言, 放在 P9 那一条附近), 重新生成; 文档站 changelog 10 种语言, 重新生成并同步离线文档插件; 新发现的差异只登记待决 (Q77 起). 验收: 判断与检查结果写进本条.

  - 结果 (2026-11-26, issues-fallback): B.6 标题与开头注明 P15, 新增 "P15.2 之后的键名, 段名与字面量" 一小节; 剩余差异删去 Q16 / Q17 两条, Q14 一条按 T76 改写, 新增 Q77 (未加引号的列表项不读), Q78 (`=` / `=>` 分隔的键值不认), Q79 (未加引号的 `null` 不算值), 均按推荐项 "保持现状" 先行 (附录 C).
  - 宿主 changelog 判断: 另加一条 `fix`, 放在 P9 那一条 (转义未还原与段名被改) 之后: "project.json 存在无法自动修复的格式错误时, 键名或段名用转义书写, 或键, 字符串值与段名未加引号的选项被忽略而按默认值处理的问题". 卡片要求另加一条; 症状 (用转义或不加引号写的选项被忽略) 与 P9 那条不同, 并进 P8 那条会让一句话写多种症状. 用转义写或未加引号的 node / bun / agent 段内同名键被误读, 症状已在 P8 那条的 "node, bun 或 agent 中的同名键被误当作项目配置读取" 里, 不再重复. 10 种语言, `check_translations.py` `CHANGELOG_TRANSLATIONS_OK`, `generate_markdown.py --check` `MARKDOWN_OK` (22 个产物), 翻译基线在 HEAD 加本主题改动的导出副本里计算. 提交 `b978ab991` (33 个文件).
  - 文档站 `api/projectConfig.md` "键名与读取规则" 的兜底子条目: 引号一条改为键与值也可以不加引号, 写明字面量的结束字符, `node: {...}` 段同样不读取, 数字与 `true` / `false` 写给字符串类型的键时与正常读取相同, 字符串中的冒号与逗号不会被当作键, 列表项仍须加引号; 转义一条改为键名与段名中的转义同样先还原再比较 (例如 `"\u006eame"` 识别为 name). 文档站 changelog 10 种语言在 P8 那条里改为 "接受单引号与未加引号的键和值, 还原字符串与键名中的转义", `api/progress.md` 加一行. 提交: 文档站 `a44dba5c` (内容, 34 个文件), `be9ee8b6` (离线 HTML / JSON / 搜索索引, 7 个文件; 与 `a44dba5c` 的干净导出重新生成的结果逐个相同), `3f988830` (versionCode 266); 离线文档插件 `c0ea70c` (VERSION_BUILD 340, 16 个文件). 检查: 离线门禁 BUILD SUCCESSFUL (1 分 41 秒, 资源 changed=4); 文档站 `generate_markdown.py --check` `MARKDOWN_OK` (21 个产物), `auto-generate.py --check` 209 个模块均为最新. 其他会话的 `2e81f4a5` (inrt-slim) 夹在 `a44dba5c` 与 `be9ee8b6` 之间, 它的离线同步由该会话完成 (`f897a3ba` / `3c5879d8`, 离线文档插件 `51a0cee`).

- [x] P15.4 验证与收尾. 隔离克隆构建; JVM 单测; 设备上的往返测试与回归 (`RemoteProjectConfigCompatibilityTest`, `SharedStorageBuildConfigDeviceTest`, `ApkBuilderCompatibilityFacadeTest`, `AgentProjectCompatibilityTest` 与往返驱动), 测后装回原宿主; 宿主 changelog 检查, 文档站与离线文档的检查, 各仓库 `git diff --check`; 回填第 0 节, 第 2 节, 第 3 节, B.1, B.6, 附录 A, 附录 C, 附录 D; 看板子会话结果, 清理.

  - 隔离克隆与修前 / 修后构建见 P15.1 / P15.2. 设备 bek749scrwv4wo8h / API 33: 往返驱动 342 / 342 (`LaunchConfigReversedAliasRoundTripTest` a - f 123 例, `RemoteProjectConfigCloneReversedAliasTest` 1 例, `ProjectConfigFallbackCoverageTest` g - p 119 例, `ProjectConfigCanonicalKeysTest` u 组 99 例); 回归 `RemoteProjectConfigCompatibilityTest` 1 / 1, `SharedStorageBuildConfigDeviceTest` 3 / 3, `ApkBuilderCompatibilityFacadeTest` 1 / 1, `AgentProjectCompatibilityTest` 3 / 3; 测后装回原宿主 6642 与原模板插件 (md5 一致), 本会话的测试包已卸载, `/data/local/tmp` 无本会话的文件.
  - 克隆里改动的 4 个代码与测试文件与提交 `b84760a2f` 中的逐个相同 (去掉 CR 后 md5 相同); 往返驱动在主工作区运行 (与提交中的相同). 克隆基线之后到 `b84760a2f` 之前共享区另有 5 笔提交, 其中只有 `fa7aa28a6` 改了测试 (跳过符号链接用例), 没有提交改动 `project/`, `apkbuilder/`, `inrt/` 的产品代码, `androidTest/.../apkbuilder/` 与 `tools/issue594/`, 之后到本文这笔也没有; 所以上面的设备结果适用于提交后的 HEAD.
  - 宿主检查: `check_translations.py` `CHANGELOG_TRANSLATIONS_OK`, `generate_markdown.py --check` `MARKDOWN_OK` (22 个产物). 共享工作区的 `.changelog/translation_baseline.json` 有未提交的改动: 本会话在主工作区 `--record-sync` 时把其他会话未提交的 lang 改动一并记入, 由那些改动的所属会话提交或重新同步; 本会话提交的基线按提交内容计算. 宿主, 文档站, 离线文档插件各提交的 `git show --check` 均无输出. 文档检查见 P15.3.
  - 回填: 第 0 节 P15 一行与依赖说明, 第 2 节与附录 A 的 D18 / D19, 第 3 节 T75 - T79, B.1 (n / o 两行), B.6, 附录 C (Q16 / Q17, 新增 Q77 - Q79), 附录 D. 本地提交 (均未推送): 宿主 `b84760a2f` (P15.1 / P15.2), `b978ab991` (changelog), 本文为其后一笔; 文档站 `a44dba5c`, `be9ee8b6`, `3f988830`; 离线文档插件 `c0ea70c`.

### P18 回复草稿补齐与拍板落实 (第三期; T80-T81; Q46 - Q51, Q60 A; 宿主, 文档站, 离线文档插件)

背景: 第三期批次 1 (2026-11-26) 的 issues-replies. 第一期的 #594 / #596 回复草稿与 `docs-flow.md` 已丢失 (T51); 2026-11-26 13:19 - 13:30 拍板的 Q46 - Q51, Q60 (均 A) 要落实到草稿, 文档站与测试. 草稿统一放 `../.claude/boards/notes/issues/replies/` (T46, 不在仓库内), 索引 `README.md`. 提交均只在本地, 未推送; 未在 GitHub 发言.

- [x] P18.1 重写 #594 / #596 回复草稿. 结果: `issue-594-reply.md`, `issue-596-reply.md` 按本文 1.1 / 1.2, P1 / P2 / P6 - P9 / P12 与附录 B 重写, 头部列出依据与宿主提交 (#594: `93b671107`, `b553889de`, changelog `c18816ba2`, `65aa4ba4e`; #596: `36dcc8108`, changelog `c18816ba2`). 建议动作均为 "回复; 6.8.1 发布后关闭"; 文末的文档链接 (`api/projectConfig.md` 的 "权限清单" 与 "反向别名") 要等文档站推送后才有效.
- [x] P18.2 #597 草稿补 realysy 的复现. 结果: `issue-597-reply.md` 文末加一段, 回应 realysy 2026-11-20 在 6.8.0 (6640) 上的复现 (research-05): 其 `$remote/` 前缀是 `RemoteScriptRunner.PREFIX`, 由 `DevPluginResponseHandler.runScript` 处理, 即 P10 修的 v1 `run` 路径 (`2c9eb1415`, changelog `2f331f280`); issue 与该评论合用这一条回复.
- [x] P18.3 3-Stove Agent #1 回复草稿. 结果: `stove-agent-issue-1-reply.md`: 修复 `9ee5b47d` 随 v1.4.1 公开, 不依赖宿主 6.8.1 (T80); 建议回复后关闭, 无需等待; 插件 P25.5 用真实智谱 GLM 的复现没有做 (本机没有账号), 回复请报告者复测, 不写成已在真实服务上验证.
- [x] P18.4 Q49 A: 文档站 #592 说明. 结果: `api/qa.md` 新增 "前台服务启动超时" 一节 (原因: 第三方启动管理 / 冻结工具让前台服务 10 秒内未调用 `startForeground`, 系统抛 `ForegroundServiceDidNotStartInTimeException`, 应用无法捕获; 处理: 在 Shizuku Next, 绿色守护, 冰箱, 小黑屋或系统省电策略中把 AutoJs6 与打包应用加入例外; 与缺少前台服务权限 (#594) 的区分), 文档站 changelog 10 种语言, 生成 Markdown; 离线同步改了 5 个离线资产 (qa, changelog, progress, projectConfig (锚点顺延, T81), 搜索索引). 提交: 文档站 `06928e55` (内容), `112eedcc` (离线 HTML / JSON / 搜索索引), `9379083f` (documentation versionCode 265); 离线文档插件 `69d9a92` (VERSION_BUILD 339). 检查: `normalize-markdown.py --check`, `generate_markdown.py --check`, `auto-generate.py --check`, `git diff --check` 通过; BAT 的 `--verify-offline` 通过 (debug / release APK 各 270 个文件, 21526503 字节, 内容哈希一致). 没有先跑 `--dry-run`, 事后审阅了文档站的全部差异并逐个比对了插件资产. `issue-592-reply.md` 改为附文档链接, 发出前先推送文档站 (至少到 `06928e55`), 不依赖 6.8.1.
- [x] P18.5 Q47 A: #581 防回归用例. 结果: 宿主 `SelectorMapParserTest` 新增 `integerAndLongScalarsFitIntProperties` (`depth` / `childCount` 的 `Integer` 与 `Long` 标量, 含匹配与不匹配) 与 `integerAndDoubleArraysFitIntProperties` (`[Integer]` / `[Long]` / `[Double]` 列表, 以及整数属性给两个元素时报 `IllegalValue`); 只加测试, 不改产品代码. 宿主 `92d6163ec`; 经构建闸门运行 `:app:testAppDebugUnitTest --tests ...SelectorMapParserTest`, 10 例全部通过 (原 8 例 + 新 2 例). `issue-581-reply.md` 头部改为 Q47 已决 A, 回复正文不提.
- [x] P18.6 按拍板核对已有草稿. 结果: 文件头改为 "Qxx 已决 A (2026-11-26)" 并写明建议动作与发出前条件: `issue-574-reply.md` (Q46, 回复后关闭), `issue-568-reply.md` (Q48, 回复后等待反馈; 测试一句改为 "在 Android 13 模拟器上测试过", 并写明没有覆盖 ColorOS 上打包时的唤醒, 不写成 ColorOS 实测), `issue-422-reply.md` / `issue-580-reply.md` (Q50, #422 回复后关闭, #580 追问并 14 天无回复按重复关闭, 建议同时发), `docs-issue-14-reply.md` (Q51, 追问并请其到宿主仓库提 issue, 14 天无回复关闭, 不转移), `issue-575-reply.md` (Q60, 回复后关闭). 另更正 `pr-vscode-38-reply.md` 头部: 第二期写的 "本地与 origin 同步" 已过时, VSCode 扩展本地 master 领先 origin 16 笔 (2026-11-16 至 11-19), 但都不碰 PR #38 唯一改动的 `assets/template/project.json`, GitHub 显示可合并.
- [x] P18.7 草稿索引. 结果: `replies/README.md` 按仓库分表, 每份草稿列出文件, 对象, 建议动作 (回复 / 回复后关闭 / 合并 / 关闭不合并), 发出前要完成的事与备注; 含 `issue-601-reply.md` (issues-601 写) 与 `mcp-server-issue-3-reply.md` (issues-mcp3 写); 开头汇总共同前置: 推送文档站 (#592, #594, #596, #598, PR #599, 文档站 PR #16), 发布 6.8.1 (只影响 #594, #596, #597, #598, #600 的关闭时机), 3-Stone AI #1 等 Q65 - Q74; PR #593 已于 2026-11-15 处理完毕.
- [x] P18.8 写回. 结果: 附录 C 的 Q34, Q40, Q46 - Q51, Q60, Q61 改为已决 A (2026-11-26, 均为推荐项), Q65 - Q74 改为暂缓 (留到 3-stone 新一期立项时问, 已登记到 3-stone 看板), 补登调度会话的 Q75 / Q76; T46 补草稿目录; 派生 T80 / T81; 未用的 Q82 - Q86 与 T82 - T84 不再使用. 看板 "子会话结果" 追加一行.

### P19 issue #601 "无故录制手机屏幕?": 截图 / 录屏授权入口的只读排查 (第三期; T85-T88; Q75 A; 只读宿主与关联仓库, 不改产品代码)

背景: 宿主 issue #601 (haoshimin, 2026-11-24, 标签 Documentation / Security / Anomaly): 连接电脑开发 js 脚本后, app 没在用时多次自动触发录制; 没有版本, 设备与日志, 另提了视频教程与真实场景示例的诉求. 维护者定 Q75 A: 回复索取信息, 并只读排查所有申请截图 / 录屏授权的入口. 调研笔记 (逐入口的文件:行, 触发条件, 机制, 系统上看得到什么, 无人操作时能否反复, 所在版本): `../.claude/boards/notes/issues/research-06-issue-601-capture-entries.md` (下称 research-06, 不在仓库内). 版本口径见 T85.

结论: 没有找到宿主或插件不经脚本, 已配对的 MCP 客户端或用户点按就申请屏幕捕获的路径. 无人操作时会出现授权框或录屏指示的只有两类: (A) 电脑端 MCP 客户端经 MCP Server 截图 / OCR / 当前屏幕找图, 且无障碍截图不可用时回退到 MediaProjection; (B) 由非人工途径运行 (VSCode 扩展 run / rerun, 定时任务与事件触发, MCP `script_run`, 3-Stove 运行脚本) 的脚本调用 `requestScreenCapture()` / `captureScreen()`. 把一次正常调用放大成 "反复录制" 观感的四个因素登记为待决 Q87 - Q90 (均未先行).

- [x] P19.1 入口梳理 (research-06 第二, 三节). 结果: 经宿主的 MediaProjection 授权都走 `ScreenCaptureRequester.request` (`core/image/capture/ScreenCaptureRequester.java:152`), 宿主在后台时经透明代理 Activity 把系统对话框弹到前台 (`:164`), 同意后启动 "屏幕捕获器前台服务" 通知 (`:114-136`). 各入口: MCP Server v1.3.1 的 `screen_capture`, OCR 与图片输入先用无障碍截图, UNAVAILABLE 时 `media_projection.requestScreenCapture` (`tools/ScreenTools.kt:62-104`, `OcrTools.kt:60-61`, `ImageInputs.kt:181-187`); 3-Stove Agent v1.4.1 只用无障碍截图 (`catalog/ToolHandlers.kt:58`); 3-Slate Studio v1.0.1 只在用户点 "内录" 时申请 (`ui/record/RecordScreen.kt:178-186`); 3-Color Picker v2.0.2 在用户点按取色时申请 (`PickerRequestActivity.kt:214-218`); 宿主 Rhino 的显式申请 (`runtime/api/Images.java:304`) 与 `captureScreen()` 在后台线程的自动申请 (`runtime/api/modules/images/Images.kt:225-236`); Node v2.1.0 / Bun v0.22.0 只在脚本显式申请时 (Node 的 `captureScreen` 兼容层强制要求已有授权); Python v0.5.5 只用无障碍截图; VSCode 扩展 v1.1.0 与 Companion CLI 没有截图命令; 定时任务与事件触发只负责运行脚本; 抽屉 "投影媒体权限" (`permission/MediaProjectionPermission.kt:9-18`) 开着时授权框不再弹出; WebView `getDisplayMedia` 要求页面可见且有焦点. 未发布的 3-Scope / 3-Probe / 3-Flint 不涉及.
- [x] P19.2 版本与本地改动 (research-06 第一, 五节). 结果: 以宿主 `v6.8.0` (b7c88e117) 与 12 个插件 / 工具最近的 tag 为准 (T85); 插件本地领先的提交都不改捕获的触发条件. 宿主 6.8.1 (screen-capture 主题, 本地未推送) 改的是授权的复用方式, 不改 "谁会申请": 进程内的消费者共享一个会话, 后续兼容申请者加入时不弹框 (D1); 最后一个参与者退出即释放 (D3, 与 6.8.0 一致); MCP / 3-Stove 回退先加入已有会话 (P3.3); 通知新增 "停止" 按钮 (P5.5, 4ec495e09); `captureScreen()` 在截图期间会话被结束时再申请一次 (P5.0, 920e95617).
- [x] P19.3 无人操作时能否反复 (research-06 3.1, 3.5, 3.9, 3.10 与第四节; 判定口径 T86). 结果: (A) 能, 前提是有此前已配对的 MCP 客户端: 被拒或超时 (`CONSENT_TIMEOUT_MS = 60_000`, `ToolCatalog.kt:264`) 后插件不记 "上次被拒", 客户端一重试就再弹 (只有每分钟 30 次截图的限速, `server/RateLimiter.kt:35`); 同意后投影常驻到 MCP 会话结束; 会话重开 (插件进程重绑, 宿主启动时自动恢复, `app/tool/McpServerTool.kt:48-50`) 要重新授权. (B) 能: Rhino 的投影属于每次执行, 脚本每运行一次授权一次 (Android 14+ 每次弹框), 循环 `captureScreen()` 并吞掉异常时每轮都弹, 没有节流; VSCode 连接在宿主启动时自动恢复 (`app/tool/JsonSocketClientTool.kt:84`, `JsonSocketServerTool.kt:66`). 其余入口每次都要用户点按, 不能. "投影媒体权限" 开着时用户只看到录屏指示, 看不出触发者. 系统界面 (授权框文案, 录屏指示) 未在真机核对 (T87).
- [x] P19.4 待决 (research-06 第六节). 结果: Q87 MCP 回退被拒 / 超时后没有冷却, Q88 MCP 回退成功后投影常驻到会话结束, Q89 Rhino `captureScreen()` 自动重新申请没有节流, Q90 免弹框时通知看不出触发者; 登记到附录 C 与看板, 均未先行, 不改代码 (Q91 不使用).
- [x] P19.5 回复草稿与汇总. 结果: `issue-601-reply.md` (本主题共享笔记目录 `../.claude/boards/notes/issues/replies/`, T88): 说明何时会申请屏幕捕获, 按优先级的 5 步自查 (MCP 客户端与无障碍, VSCode 连接与在调试的脚本, 定时任务与触发器, 投影媒体权限, 出现时的截图与日志), 索取 6 类信息, 对视频教程与示例的诉求致谢并指向内置示例 ("示例代码" 页的 "图像与颜色" 与 "任务" 分类), 文档站 `#/image?id=截图`, `#/tasks` 与 MCP Server 中文 README 的 "常见问题" (链接 2026-11-26 核实可以打开); 不写 "不是 bug" 一类的结论, 6.8.1 的 "停止" 按钮写作 "即将发布的 6.8.1 已加入" (2026-11-26 由 "下一个版本计划" 改, 见 T88). 附录 B.17 为入口摘要表. 未在 GitHub 发言.

### P20 MCP Server 插件 #3 "部分手机无法正常使用 MCP": 模拟器复现与关联启动提示 (第三期; T90-T94; Q76 A; 宿主, 本文)

背景: MCP Server 插件仓库 issue #3 (Run-os, 2026-11-19): 魅族 20 与某种模拟器上用不了 MCP, 截图是宿主的通用插件页 (`PluginSettingsActivity`), "跳转到启动页" 置灰并显示 "当前插件没有启动页"; 作者 11-25 补充: 魅族系统屏蔽了 "关联启动" 且没有开关, 自启动, 关联启动与后台运行都已允许. 维护者定 Q76 A: 回复草稿 + AVD 复现 + 关联启动提示加魅族 Flyme, 只用模拟器 (T90). 进度笔记: `../.claude/boards/notes/issues/p20-mcp3-progress.md` (不在仓库内).

结论: 截图里的页面来自一个宿主缺陷: 6.8.0 的 MCP 设置入口把 "没有启用记录" 当作未启用, 而抽屉与插件中心按官方签名默认启用, 所以只要用户没在插件中心手动切过开关, 设置入口就落到通用页 (改动前的 master 相同, 已修, T92). 魅族的关联启动屏蔽在模拟器上无法真实复现, 用 IFW 规则近似 (T91): bindService 抛 SecurityException, 6.8.0 的自动唤醒 (只处理返回 false) 不起作用, 抽屉与插件中心的提示都不说原因; 抽屉已补提示 (Q92, 已先行), 插件中心的两处登记待决 (Q93 / Q94). 魅族的实际行为未知, 回复索取信息 (Q96).

- [x] P20.1 复现矩阵 (附录 B.18 第一表). 结果: AVD_API_33 上宿主 6.8.0 发布版与改动前的 master 各配 MCP Server 1.3.1, 手动走正常, 设置入口, 插件中心关闭, 被强行停止, 关联启动拦截五种情形. 6.8.0 只有 "设置入口" (落到通用页) 与 "关联启动拦截" (提示不说原因) 两项不符合预期, 其余三项的对话框清楚, 点一次即可启动; 改动前的 master 相同. 设备脚本 `tools/mcp-server-issue3/drawer_hint_check.py` (每项按改动后的预期打印 PASS / FAIL 与关键文字, `--shots` 保存截图, 结束时还原插件状态并删除 IFW 规则) 在 6.8.0 上: normal PASS, settings FAIL 与 blocked FAIL (即上面两项缺陷), stopped PASS; disabled 第一次因界面转储失败未得出结果, 脚本已改为转储失败时跳过点按 (补跑见 P20.7, PASS). 改动后 (6.8.1) 的行为由单测覆盖, 设备上的核对见 P20.7.
- [x] P20.2 其他失败原因 (附录 B.18 第二表). 结果: ABI 不符 (arm64-v8a 宿主装到 x86_64 模拟器被系统拒装, 宿主无从提示); 宿主过旧 (6.8.0 之前的已发布宿主没有 MCP 开关); 插件签名权限与局域网权限都不是原因; 插件中心关闭与被强行停止两种情形宿主已有清楚的对话框; 自动唤醒不覆盖 SecurityException (Q95). 模拟器一条写进回复 (ABI 与 Android 7.0 要求).
- [x] P20.3 设置入口缺陷 (T92). 结果: `McpServerSettingsLauncher` 改为按 `PluginDefaultEnabledPolicy` 取默认值 (`opensPluginSettings`), 没有启用记录的官方插件也打开 MCP Server 自己的设置页, 插件中心明确关闭时仍打开通用页; `McpServerSettingsLauncherTest` 4 例. changelog 6.8.1 `fix` 一条 (10 种语言). 提交: 宿主 8a6d2335d (与 P20.4 同一提交).
- [x] P20.4 关联启动提示 (Q76 A, Q92 A 已先行, T93). 结果: 插件中心的暂停提示 `error_plugin_is_suspended_in_plugin_center` 加 Flyme (`strings_plugin_enable_state.xml`, 11 个目录); 抽屉在绑定被拒 (`PluginBindRefusedException`) 或因果链含 `SecurityException` 时显示新状态 "连接被系统拦截" (`mcp_server_state_bind_blocked`) 与对话框 `prompt_mcp_server_bind_blocked` (需要允许 MCP Server 被其他应用启动 (关联启动) 并在后台运行, 点名 vivo / ColorOS / Flyme, 中性按钮 "打开 "设置"" 到应用信息页), 代替原来的 "无法连接到插件..." 与 "启动失败. 请打开设置检查端口." (`McpServerUiPolicy.bindBlocked`, `McpServerTool`, 两条字符串 11 个目录); `McpServerUiPolicyTest` 新增 2 例, 共 7 例, 其中一例断言两条新字符串在 11 个目录里都只用 ASCII 标点且点名三个系统 (宿主没有 ApplicationTextPunctuationTest, 以此代替). changelog 6.8.1 `fix` 一条 (10 种语言). 提交: 宿主 8a6d2335d.
- [x] P20.5 待决 (附录 C). 结果: Q92 抽屉的拦截提示 (已先行); Q93 插件中心绑定 SecurityException 的错误文案要求官方插件 "声明 uses-permission"; Q94 插件中心悄悄暂停插件, 列表上没有标记; Q95 自动唤醒是否也处理 SecurityException; Q96 Flyme 的实际行为 (已先行: 回复索取信息). Q93 - Q95 未先行: 插件中心的文件有其他会话未提交的改动, 本卡不碰.
- [x] P20.6 回复草稿 (T94). 结果: `mcp-server-issue-3-reply.md` (本主题共享笔记目录 `../.claude/boards/notes/issues/replies/`, 已登记到 `replies/README.md`): 说明截图是通用页与正常的使用流程, 6.8.0 的设置入口缺陷与绕过办法 (在插件中心把开关关掉再打开), 自动唤醒与 "拦截" 的区别及下一版的提示, 魅族上可以尝试的通用做法, 模拟器的 ABI 与版本要求, 索取 5 类信息; 建议动作为回复并保持打开, 6.8.1 公开后请作者复测. 未在 GitHub 发言.
- [x] P20.7 6.8.1 设备复核 (附录 B.18 "脚本" 一列). 结果: 2026-11-26 19:00 前后在工作机的 AVD_API_33 (`-read-only`, root) 上, 本地 6.8.1 debug (6642, x86_64, 含 P20 的提交) + MCP Server 1.3.1 用 `drawer_hint_check.py` 跑五种情形, 5 项 PASS (normal, settings 打开 `McpServerSettingsActivity`, disabled, stopped, blocked 的对话框点名 Flyme, "打开 "设置"" 到应用信息页, 副标题 "连接被系统拦截", 删除规则后重新运行); 截图已由会话查看. 6.8.0 补跑 disabled 三次: 第一次在 40 秒内没等到服务器运行 (FAIL, 之后两次都 PASS, 其中一次带 `pm clear`), 判为模拟器负载下的偶发超时, 与手动核对的 "点后运行" 一致. 补跑中查明: 6.8.0 主页显示欢迎提示期间持续重绘 (6.8.1 已修), 在软件渲染的模拟器上界面一直不空闲, uiautomator 转储全部超时并引发 System UI 无响应; 脚本因此在 root 下先把欢迎提示标为已关闭 (`key_$_setup_wizard_welcome_done`) 再启动宿主, 失败时多存一张截图 (提交 30815fcf4). 此前因本机 adb 服务器被一个 IDE 进程的大量连接占满而中断 (16:30 - 18:28, 维护者关闭该 IDE 后恢复).

### P21 10 个非 OCR 插件的 JNI 局部引用只读审计 (第三期; T95; Q61 A; 只读 10 个插件仓库, 不改代码)

结论: 10 个插件共 15 个自写 JNI 文件全部无问题, 没有 #575 那样随输入或时间增长而不释放的局部引用; 不改代码, 不出版本, 不登记待决 (T95). 逐文件的结论, 创建点行号与依据见 `../.claude/boards/notes/issues/research-07-jni-local-ref-audit.md` (下称 research-07, 不在仓库内).

- [x] P21.1 范围与方法 (research-07 第一节). 10 个仓库里 git 跟踪的, 含 `JNIEnv` 的自写 C / C++ 文件共 15 个 (NodeJs-Runtime 4 个, 其余各 1 个); 第三方源码与不编入的 libimagequant 上游 Java 绑定 (`external/libimagequant/org/pngquant/PngQuant.c`) 不审. 基线为各仓库 HEAD (research-07 列出 hash, 工作区均无未提交改动). 10 个插件的 `MIN_SDK_VERSION` 都是 24, 都覆盖 Android 7.x (表上限 512, 溢出即中止, B.12). 口径: 逐个列出全部创建点所在的函数并追到调用者, 只把次数随输入或时间增长的 (循环, 回调, 附着在本地线程上长期不返回 Java 的循环, 被 Lua `pcall` 接住的 `luaL_error` 失败路径) 算作问题; 严重程度分 高 / 中 / 低 / 无. (issues-jni-audit, 2026-11-26)
- [x] P21.2 运行时类插件 (research-07 QuickJS-Runtime, NodeJs-Runtime, Lua-Runtime 三节). 结果: QuickJS 的脚本输出 `emitOutput` 按块创建并即删; Node 的输出回调, 读管道线程 (成对附着 / 分离), 原生桥 `post`, npm 准备回调与数组转换都在同一次回调或循环内删除; Lua 的 `print` / `console.*`, `device.info`, `storage.*`, `ui.toast`, `require` 回调在成功与失败路径 (含 `luaL_error` 之前) 都删除. 三者均无问题. (同上)
- [x] P21.3 其余 7 个插件 (research-07 对应各节). 结果: TypeScript-Engine 只调 `fcntl`; R8-Compiler 的文件是测试夹具 (插件本身没有原生代码); Three-Hanzi-CC 的转换循环只处理 C++ 缓冲区; Yolo-NCNN 的检测结果整体编码为一个 `float[]`, 引用数与检测框数无关; MediaInfo 读文件循环的取消检查只取 `int`; Image-Quantization 的像素循环不创建引用, 进度与编码取消回调只取布尔值, 其余引用由 RAII `LocalRef` 持有; ImGui 的系统 CJK 字形回调每字 2 个即删, 剪贴板回调与选项数组循环同样即删. 均无问题. (同上)
- [x] P21.4 汇总. 结果: research-07 写成 (开头为结论摘要与 10 行结论表); 无发现, 不登记待决 (Q97 - Q101 不使用), 不修代码, 不出补丁版 (T95); 另记 4 条与本题无关或不影响的观察, 均不登记: MediaInfo 取消 getter 假如抛异常会在异常挂起时调 JNI (实际 getter 不会抛), NodeJs-Runtime `nativeRunMain` 输出重定向启动失败时留下 2 个全局引用 (每进程一次), Yolo-NCNN `throw_java` 不删 `FindClass` (每次调用至多 1 个), ImGui `DragDropPayloadToJava` 内存不足时少删 1 个数组 (返回即释放). 未在 GitHub 发言, 无回复草稿 (#575 的回复已由 P14.5 起草). (同上)

### P23 屏幕捕获自动申请被拒后不再自动申请, 通知写明捕获者 (第三期; D22 / D23, T105-T109; Q89 A / Q90 A; 宿主, 文档站, 离线文档插件; 设备为工作机上的 AVD_API_33)

背景: P19 (issue #601) 登记的 Q89 (Rhino `captureScreen()` 的自动申请被拒后不记录, 循环调用时每轮都弹授权框) 与 Q90 (免弹框时通知看不出是谁在捕获), 维护者 2026-11-26 19:15 都选 A (推荐项). 沿用 screen-capture 主题的会话与参与者模型 (`ScreenCaptureSessions` -> `ScreenCaptureLeaseTable` -> `ScreenCaptureLease`), 不改会话的建立, 共享与释放.

- [x] P23.1 D22 自动申请的门闩 (T105 - T107). 结果: 新增 `core/image/capture/ScreenCaptureAutoRequestGate.kt` (门闩与 `ScreenCaptureAutoRequestRefusedException`, 后者是 `SecurityException` 的子类); 脚本运行时的 `runtime/api/Images.java` 持有一个门闩 (每次执行一个), 在等待者得到应答之前用 `onRequestEnded` 报告每次申请的结局 (成功, 拒绝, 超时, 其他失败, 撤回); `runtime/api/modules/images/Images.kt` 的 `captureScreen()` 在后台线程没有捕获器时 (含 P5.0 的会话中途结束后再申请) 经 `requestAutomatically` 申请. 自动申请被拒绝或超时后, 本次执行之后的自动申请立即抛出同一个异常, 不再弹授权框; 显式 `requestScreenCapture()` 不经门闩, 成功时清掉记录. 消息 `text_screen_capture_session_auto_request_denied` / `text_screen_capture_session_auto_request_timed_out` (11 个 values 目录). JVM 单测 `ScreenCaptureAutoRequestGateTest` 6 例 (拒绝后同一次执行不再申请, 超时同样不再申请, 显式申请不受限且成功后恢复, 新的一次执行重新申请, 撤回与其他失败不记录, 原因链中的 `TimeoutException` 判为超时). 提交: 宿主 `06b24338c` (与 P23.2 同一提交).
- [x] P23.2 D23 通知写明捕获者 (T108 / T109). 结果: `ScreenCaptureLease` 加 `displayName`, `ScreenCaptureLeaseTable.capturers()` 按加入的先后列出有名称的租约, 参与者每次变化通知一次; `ScreenCaptureSessions` 把名称交给 `ScreenCapturerForegroundService`, 后者合并 300 ms 内的变化后更新通知正文 (`ScreenCaptureMessages.capturers`: "当前捕获者: main.js", 多个时 "当前捕获者: main.js 等 3 个"), 内容不变时跳过, 更新不再提醒 (`FLAG_ONLY_ALERT_ONCE`, 经 `ForegroundServiceCreator` / `ForegroundServiceUtils`). 名称来源: Rhino 执行 (`Images.java`), Node / Bun 能力代理 (`HostCapabilityBrokerCore`, `NodeBridgeProtocol`, `NodeScreenCaptureSession`), 网页 `getDisplayMedia` (`RuntimeWebDisplayCapture`), MCP Server (`McpHostCapabilityBroker`, 最近一次请求的客户端名), 3-Stove (`ThreeStoveAgentLinkBrokers`). 字符串 `text_screen_capture_session_capturer` / `text_screen_capture_session_capturers` (11 个 values 目录, ASCII 标点). JVM 单测: `ScreenCaptureLeaseTableTest` 新增 4 例 (共 25 例: 按加入顺序列出且每次变化只通知一次, 默认用 owner 且不列单次截图的租约, 系统或通知结束会话时通知为空, 会话被替换时旧参与者在新会话建立时离开), `ScreenCaptureMessagesTest` 新增 1 例 (共 7 例: 两条拒绝消息与两条捕获者文字的英文兜底). 工作机上 `:app:testAppDebugUnitTest` 跑这 3 个类与 `StaticReferenceGuardTest` 共 47 例, 0 失败, 同一次构建编译 inrtDebug Java 通过; 门禁 `inrt_move_list.py --gate`, `inrt_string_owner.py --check`, `inrt_res_owner.py --gate` 均为 0. 提交: 宿主 `06b24338c`.
- [x] P23.3 设备检查. 结果: `tools/screen-capture/device_auto_request_check.py` 与探针 `auto_request_probe_rhino.js` (提交 `01057c628`): 经 `RunIntentActivity` 运行探针, 用 appops `PROJECT_MEDIA` 在 "每次弹框" 与 "允许" 之间切换, 结束时还原 appops 并删除推到设备上的探针. 2026-11-26 在工作机上的 AVD_API_33 (`emulator-5846`, API 33, `-read-only`) 上, 本地 6.8.1 debug (6642, x86_64, 含 `06b24338c`): deny PASS (第一次 `captureScreen()` 等授权框被拒后 6135 ms 抛出拒绝异常, 第二次 1 ms 抛出, 只弹一次框), again PASS (再运行一次, 重新弹框, 2570 ms 后同样被拒, 第二次 5 ms 抛出, 共两次框), explicit PASS (随后显式 `requestScreenCapture()` 应答 true, `captureScreen()` 769 ms 得到图像; 在通知里结束会话后自动申请恢复, 1324 ms 得到图像), notice PASS (单个参与者 "Capturing for: auto_request.js", 第二个脚本加入不弹框后 "Capturing for: auto_request.js and others (2 in total)", 它退出后回到单个, 通知带 onlyAlertOnce), crash PASS (logcat 无宿主崩溃). 模拟器上没有维护者点按, "拒绝" 用 BACK 键关掉授权框代替 (系统按 "取消" 处理), 只在模拟器上这样做; 超时只由 JVM 单测覆盖. 系统授权框与通知的观感未在真机核对.
- [x] P23.4 changelog 与文档. 结果: 宿主 6.8.1 `improvement` 两条 (10 种语言, 带 issue #601 引用): 自动申请被拒绝或超时后同一次执行不再申请, 之后的调用抛出说明原因的异常, 显式 `images.requestScreenCapture` 可以重新申请; 屏幕捕获通知写明当前的捕获者. 检查: `check_translations.py` `CHANGELOG_TRANSLATIONS_OK` (`--record-sync` 只记本条), `generate_markdown.py --check` `MARKDOWN_OK`; 提交 `00fe24aef` (33 个文件, 父提交为 P26 的 `f13309760`; 先前的一笔 `1457d194d` 基于 P26 提交之前的导出, 覆盖了 `f13309760` 的那一行, 发现后几分钟内用带旧值校验的 `update-ref` 换成 `00fe24aef`, 期间没有其他提交以它为父提交, P26 的改动保留). 文档站 `api/image.md` 两处: `captureScreen` 自动申请一段之后加一段 (6.8.1 起被拒绝或超时后不再弹框, 直接抛出异常, 显式申请不受限, 再次运行脚本时恢复), "屏幕捕获会话共享" 一节加一条 (通知写明捕获者, 多个时写第一个与总数, 变化时更新不再提醒); `api/progress.md` 一行, `api/changelog.md` 与 `.changelog/lang_*.json` 10 种语言一条 `update`. 提交: 文档站 `68d2d507` (内容与 changelog), `3c440c8c` (离线 HTML / JSON / 搜索索引), `c5ff5da4` (versionCode 273); 离线文档插件 `c5fb85a` (VERSION_BUILD 347). 检查: 文档站 `generate_markdown.py --check` `MARKDOWN_OK`, 各提交 `git show --check` 无输出.
- [x] P23.5 回复草稿与收尾. 结果: `issue-601-reply.md` (本主题共享笔记目录 `../.claude/boards/notes/issues/replies/`) 补一段 6.8.1 起的两处变化 (自动申请被拒后不再反复弹框; 通知写明捕获者), 写作 "即将发布的 6.8.1", 头部注明发出前先推送文档站 (至少到 `c5ff5da4`); 回填第 0 节, 第 2 节, 第 3 节 (T105 - T109), 附录 A, 附录 C (Q89 / Q90 已决), 附录 D; 无新待决 (Q107 - Q111 不使用); 看板子会话结果, 清理. 本地提交 (均未推送): 宿主 `06b24338c`, `01057c628`, `00fe24aef`, 本文为其后一笔; 文档站 `68d2d507`, `3c440c8c`, `c5ff5da4`; 离线文档插件 `c5fb85a`.

### P26 正则兜底读取未加引号的列表项 (第三期; D27, T120-T122; Q77 B; 宿主, 文档站, 离线文档插件; 测试为 androidTest, 设备 bek749scrwv4wo8h)

- [x] P26.1 先红. `ProjectConfigFallbackCoverageTest` 加 q 组 12 例, 同一输入分别经兜底与 Gson 读取, 比较全部关键字段与写回结构 (`verifyAgainstGson`): 未加引号的列表项, 加引号与未加引号的项混写, 引号内含逗号, 冒号与方括号的项, 数字与 `true` / `false` / `null` 作为项, 分号与注释, 空项与末尾逗号 (Gson 读作 null 元素, 本例另给去掉 null 的参考写法, Q122), 顶层通用词的列表 (`feature`, `ignore` 等), node / bun / agent 段内未加引号的列表不被读取; 反例 (修前修后都应通过: 列表不读, 写在前面的同名键生效, T121): 嵌套列表, 项后紧跟冒号, 两项之间缺少分隔符, 文本在 `]` 之前结束. 往返驱动加 q 组与 `--expect p26-red`, P26_RED 列出修前应失败的 8 例.

  - 修前 (bek749scrwv4wo8h / Redmi 22120RN86C, Android 13 / API 33; 隔离克隆 `E:/.cache/issues-fallback2-p26-red` (基线 HEAD `36bbc4a13`, 不含 P26.2) 的 debug 宿主, 工作机构建 13 分 10 秒; 测试 APK 用修后克隆构建的, 含本条的 q 组): 255 例 (u 组只在 `--expect fixed` 时运行) 中通过 247, 失败 8, 都在 q 组, 与驱动的 P26_RED 清单相同 (`unquoted-list-items`, `mixed-quoted-and-unquoted-items`, `special-characters-in-quoted-items`, `numbers-and-keywords-as-items`, `semicolons-and-comments-in-lists`, `empty-items-and-trailing-comma`, `unquoted-lists-in-node-bun-agent`, `generic-word-lists`). 原 243 例 (a 10, b 10, c 30, d 2, e 16, f 55, `cloneForRemoteRequest` 1, g 18, h 12, i 21, j 13, k 9, l 14, m 7, n 9, o 12, p 4) 修前全部通过; q 组修前就通过的 4 例是列表不读的对照 (`nested-list-not-read`, `item-followed-by-colon-not-read`, `missing-separator-not-read`, `unclosed-unquoted-list-at-end`). (c) (d) 的 32 份输出用 `--save-evidence` 保存, 供 P26.2 逐字节比对.

- [x] P26.2 修复. 只改扫描器 (T120-T122) 与 `ProjectConfig.tryReadCrucialData` 的说明, 保持线性. `readStringList` 改为逐个记号读取: 双引号或单引号字符串按 T25 反转义, 未加引号的字面量按 T77 的结束字符读到结束, `true` / `false` 转小写, `null` 与空项跳过; 记号之间用新加的 `skipSpaceAndComments` 跳过 Gson 认的空白与三种注释 (块注释不闭合时返回 -1); 项后面只接受 `,`, `;` 或 `]`, 其余情况整个列表不读并返回 -1, 由调用方按 "值读不出" 处理 (T75 的规则取前一个能读出的同名键). JVM 单测 `ProjectConfigFallbackScannerTest` 加 4 例 (未加引号的项, 分号与注释, 空项与 `null` 项, 约 1 MB 的未加引号列表一遍读出), `otherValuesAreNotStringLists` 扩充到 27 个输入, 共 37 例. 验收: P26.1 全部通过; 原 342 例与 (c) (d) 输出不变; 约 1 MB 输入的耗时写进本条.

  - 修后 (同一设备; 隔离克隆 `E:/.cache/issues-fallback2-p26-green` (基线同上) 加 P26.1 / P26.2 的 debug 构建, 宿主与测试 APK 在同一次工作机构建中产出, 17 分 12 秒): 354 例全部通过 (a 10, b 10, c 30, d 2, e 16, f 55, `cloneForRemoteRequest` 1, g 18, h 12, i 21, j 13, k 9, l 14, m 7, n 9, o 12, p 4, q 12, u 99); (c) (d) 的 32 份输出与修前逐字节相同 (`--compare` 32 / 32); 驱动 `--expect fixed` PASS.
  - JVM 单测 `ProjectConfigFallbackScannerTest` 37 / 37 (新增 4 例: 未加引号的项与混写, 分号与注释, 空项与 `null` 项, 约 1 MB 的未加引号列表一遍读出; `otherValuesAreNotStringLists` 扩充到 27 个输入, 含嵌套列表, 项后的冒号 / 等号 / 斜杠, 缺少分隔符, 未闭合的引号与块注释). 与 APK 同一次的构建里 `largeUnquotedListIsReadInOnePass` 失败: 测试里未加引号的项写成了 `assets/p26-N.js`, 按 T121 含 `/` 的列表不读, 是测试本身写错; 改为 `assets-p26-N.js` 后单独重跑通过 (只改测试, 设备上用的 APK 不受影响, 提交的是改后的版本). 工作机上运行的 `org.autojs.autojs.project.*` 共 64 例, 0 失败, 1 例跳过 (`AgentScriptCatalogTest` 的符号链接用例, 克隆基线已含 `fa7aa28a6`).
  - 约 1 MB 输入的兜底耗时 (3 次的中位数, 修前 -> 修后, 括号内为修前 / 修后两次运行的 Gson 读取): `p-assets-1mb` 69 -> 71 ms (70 / 70 ms), `p-node-section-1mb` 50 -> 47 ms (58 / 57 ms), `p-escaped-string-1mb` 44 -> 45 ms (51 / 48 ms), `p-single-quoted-string-1mb` 53 -> 56 ms (28 / 28 ms). 这 4 个输入的列表项都加了引号, 修前修后在同一量级 (差别在单次运行的波动之内). 未加引号的长列表由 JVM 单测 `largeUnquotedListIsReadInOnePass` 覆盖: 约 1.1 MB, 9 万项 (三分之一为 `null`) 一遍读出, 整个用例 0.065 秒 (工作机), 断言上限 5 秒只用于发现非线性读取.

- [x] P26.3 审计, changelog 与文档. 改写 B.6 (列表项的实际行为与剩余差异); 文档站 `api/projectConfig.md` "键名与读取规则" 里 "列表项仍须加引号" 改为现状; 宿主 changelog 改写 P15 那一条 (10 种语言), 重新生成; 文档站 changelog 10 种语言, 重新生成并同步离线文档插件; 新发现的差异只登记待决 (Q122 起). 验收: 判断与检查结果写进本条.

  - 结果 (2026-11-26, issues-fallback2): B.6 标题与 P8.2 一小节的列表一条注明 P26, P15.2 一小节的 "列表项仍须加引号" 改为指向新增的 "P26.2 之后的列表项" 一小节; 剩余差异删去 Q77 一条, 新增 Q122 (空项与 `null` 项跳过, Gson 读作 null 元素), 按推荐项 "跳过" 先行 (附录 C). Q78 / Q79 维护者 2026-11-26 19:32 拍板保持现状, 两条差异保留.
  - 宿主 changelog 判断: 不另加一条, 改写 P15 那一条 (症状相同, 都是 "这样写的选项被忽略而按默认值处理"; 另加一条会让同一类问题分在两条里). 改写后 (简体中文): "project.json 存在无法自动修复的格式错误时, 键名或段名用转义书写 (如 `"\u006eame"`), 键, 字符串值, 列表项与段名未加引号 (如 `name: My_App`, `assets: [a.js, b.js]`), 或列表中有注释, 分号或末尾多余的逗号的选项被忽略而按默认值处理的问题". 10 种语言, 在 HEAD (`06b24338c`) 加本条改动的导出副本里检查: `check_translations.py` `CHANGELOG_TRANSLATIONS_OK`, `generate_markdown.py --check` `MARKDOWN_OK` (22 个产物), 提交含 10 个语言文件, 翻译基线与 22 个生成文件, 共 33 个文件, 每个生成文件只差这一行, 翻译基线在 HEAD 加本条改动的内容上计算 (共享工作区的基线另含其他会话未提交的条目, 不提交). 提交 `f13309760`.
  - 文档站 `api/projectConfig.md` "键名与读取规则" 的兜底子条目: 引号一条删去 "列表项仍须加引号", 新增一条子条目: 列表项同样可以不加引号, 也可以与加引号的项混写 (例如 `assets: [a.js, "b c.js"]`), 按未加引号的值的规则识别, 所以含 `/` 的路径仍须加引号; 项之间可以用逗号或分号分隔并带注释, 空项, `null` 项与末尾多余的逗号被忽略; 嵌套的列表或对象, 项后紧跟冒号或等号, 两项之间缺少分隔符或列表没有闭合时正常读取会报错, 还原同样不读取这个列表, 不影响其他位置可以读取的同名键. 文档站 changelog 10 种语言在 P8 那条里改为 "接受单引号与未加引号的键, 值与列表项", `api/progress.md` 加一行. 提交: 文档站 `e1733d95` (内容, 34 个文件), `f11fbd1b` (离线 HTML / JSON / 搜索索引, 7 个文件), `43213658` (versionCode 272); 离线文档插件 `3f7cfe4` (VERSION_BUILD 346, 16 个文件; 资源 changed=4: 搜索索引, changelog, progress, projectConfig). 检查: 文档站 `generate_markdown.py --check` `MARKDOWN_OK` (21 个产物); `generator/auto-generate.py --check` 在 `43213658` 的干净导出里 "Generated documentation is current (209 modules)" (共享工作区里另有其他会话未提交的 `api/image.md`, 在工作区直接检查会报 image 的生成文件过期, 与本条无关); 离线文档插件同步 BUILD SUCCESSFUL (55 秒).

- [x] P26.4 验证与收尾. 隔离克隆构建; JVM 单测; 设备上的往返测试与回归 (`RemoteProjectConfigCompatibilityTest`, `SharedStorageBuildConfigDeviceTest`, `ApkBuilderCompatibilityFacadeTest`, `AgentProjectCompatibilityTest` 与往返驱动), 测后装回原宿主; 宿主 changelog 检查, 文档站与离线文档的检查, 各仓库 `git diff --check`; 回填第 0 节, 第 2 节, 第 3 节, B.1, B.6, 附录 A, 附录 C, 附录 D; 看板子会话结果, 清理.

  - 隔离克隆与修前 / 修后构建见 P26.1 / P26.2. 设备 bek749scrwv4wo8h / API 33: 往返驱动 354 / 354 (`LaunchConfigReversedAliasRoundTripTest` a - f 123 例, `RemoteProjectConfigCloneReversedAliasTest` 1 例, `ProjectConfigFallbackCoverageTest` g - q 131 例, `ProjectConfigCanonicalKeysTest` u 组 99 例); 回归 `RemoteProjectConfigCompatibilityTest` 1 / 1, `SharedStorageBuildConfigDeviceTest` 3 / 3, `ApkBuilderCompatibilityFacadeTest` 1 / 1, `AgentProjectCompatibilityTest` 3 / 3; 测后装回原宿主 6642 与原模板插件 (md5 一致), 本会话的测试包已卸载, `/data/local/tmp` 无本会话的文件.
  - 克隆里的扫描器, `ProjectConfig.java` 与 JVM 单测和提交 `285615b0d` 中的逐个相同 (去掉 CR 后 md5 相同, 单测为改正之后的版本); 覆盖测试与往返驱动只差注释里的阶段编号 (P26.1 改为 P26.2), 往返驱动在主工作区运行. 克隆基线 `36bbc4a13` 之后到 `285615b0d` 之前共享区另有 4 笔提交 (`e40bd0f13`, `06b24338c`, `e616d7ef1`, `01057c628`), 都没有改动 `project/`, `apkbuilder/`, `inrt/` 的产品代码, `androidTest/.../apkbuilder/` 与 `tools/issue594/`, 之后到本文这笔也没有; 所以上面的设备结果适用于提交后的 HEAD.
  - 宿主 changelog 检查见 P26.3; 共享工作区的 `.changelog/translation_baseline.json` 已含本条 (由其他会话的 `--record-sync` 一并记入), 工作区 `check_translations.py` 也是 `CHANGELOG_TRANSLATIONS_OK`. 宿主, 文档站, 离线文档插件各提交的 `git show --check` 均无输出.
  - 回填: 第 0 节 P26 一行与依赖说明, 第 2 节与附录 A 的 D27, 第 3 节 T120 - T122, B.1 (q 一行), B.6, 附录 C (Q77 / Q78 / Q79 已决, 新增 Q122), 附录 D. 本地提交 (均未推送): 宿主 `285615b0d` (P26.1 / P26.2), `f13309760` (changelog), 本文为其后一笔; 文档站 `e1733d95`, `f11fbd1b`, `43213658`; 离线文档插件 `3f7cfe4`.

### P24 MCP Server 截图授权被拒或超时后的冷却与投影说明 (第三期; D20 / D21; T110-T114; 插件 `../AutoJs6-Plugin-MCP-Server`, 本文)

结论: 插件 1.4.0 (开发中, 未升版本) 加了按 MCP 会话计的 60 秒授权冷却, 截图, OCR 与以屏幕为输入的找图 / 条码工具共用; 投影常驻不变, README 与工具说明写明怎样结束; README 加 Flyme 排障一条. 不改宿主. 提交 (插件, 只本地, 未推送): `7daba5e` (冷却, 工具说明, README 投影条目, changelog), `6bd07ce` (Flyme 排障), `b3cd636` (设备证据脚本).

- [x] P24.1 冷却 (D20, T110 - T112). 新增 `tools/ScreenConsentCooldown.kt`, 由 `CatalogToolExecutor` 包住每次工具调用的 BridgeCaller, 只拦 `media_projection.requestScreenCapture`: 被拒 (宿主 SecurityException, permission-denied) 或超时 (宿主 60 秒后撤回授权框, timeout) 后, 同一 MCP 会话 60 秒内不再弹框, 立即返回 `CAPABILITY_DENIED` / `TIMEOUT` 与 `retryAfterMs`; 冷却中先以 `requireExistingPermission` 试加入已有投影 (T111). `ScreenTools`, `OcrTools`, `ImageInputs` 原来一律用工具自己的提示覆盖授权失败的 hint, 改为冷却的拒绝保留自己的提示 (`consentFailure`). 结果: 完成, 插件 `7daba5e`. (issues-mcp-capture, 2026-11-26)
- [x] P24.2 单测. `ScreenConsentCooldownTest` 9 例, 注入时钟: 被拒, 超时, 按会话隔离, 无障碍截图成功结束冷却, 冷却中加入已有投影, OCR 与找图共用冷却, 其他失败不冷却, `fallback` 标记不结束冷却与过期清理, 工具提示只替换其他授权失败. 结果: 9 / 9 通过; `prepush_check.py` (经构建闸门) 5 / 5 通过. (同上)
- [x] P24.3 投影说明 (D21, T113). `screen_capture` 工具说明: 授权后投影保持, 之后不再弹框, 直到关闭抽屉的 MCP 服务器开关或点屏幕捕获通知的 "停止" (AutoJs6 6.8.1+), 断开客户端不结束; 被拒或未应答后本会话 60 秒内直接报错. 工具目录快照 (`tool-catalog.snapshot.json`) 更新. README FAQ 10 种语言加第 11 条 "屏幕捕获授权" (`.readme/lang_*.json` 与生成文件), `generate_markdown.py --check` 通过 (MARKDOWN_OK languages=10 artifacts=36). 结果: 完成, 插件 `7daba5e`. (同上)
- [x] P24.4 Flyme 排障 (P22 笔记 1c, T114). README FAQ 10 种语言加第 15 条 "魅族 Flyme 上连不上": Flyme 默认的 "智能后台" 无提示地拦下 AutoJs6 对 MCP Server 的绑定; 在 "手机管家 > 权限管理 > 后台管理" 把 MCP Server (插件, 不是 AutoJs6) 改为 "允许后台运行", 在插件中心确认已启用后再开抽屉开关; 从未启动过的插件从插件中心启用. 其他语言的菜单名后附中文原名. 只改文档, 不写 changelog. 结果: 完成, 插件 `6bd07ce`. (同上)
- [x] P24.5 changelog. 1.4.0 `improvement` 加一条 (10 种语言, 放在该版本已有的 improvement 之后, 生成 `CHANGELOG*.md`); 不升 `VERSION_NAME`, `VERSION_BUILD` 按插件规则逐提交为提交数加 1. 结果: 完成, 插件 `7daba5e`. (同上)
- [x] P24.6 设备验证 (T114). 证据脚本 `tools/evidence/consent_cooldown.py` (`--mode timeout|deny`, 插件 `b3cd636`): 无障碍不可用时截图回退到 MediaProjection (超时变体用宿主保持会话 (宿主本地 master debug + androidTest), 它重启宿主使无障碍断开; 拒绝变体在真机上用抽屉开关开的监听, 无障碍本就关闭); 每次调用期间约每秒读一次 `dumpsys activity activities` 判断授权框是否出现. 检查: 第一次弹框并返回对应错误与 `retryAfterMs` 60000; 立即再调不弹框, 7 秒内返回 "within 60 s" 与无障碍提示; 同一客户端的另一个 MCP 会话照常弹框; 60 秒后同一会话再次弹框. 结果: 超时变体 AVD_API_33 (工作机, 宿主 6642 debug + 插件 1.4.0 debug) 6 / 6 通过: 第一次 60.9 秒后 TIMEOUT, retryAfterMs 60000; 立即再调 1.2 秒被拒且不弹框, retryAfterMs 54749; 另一会话照常弹框; 60 秒后同一会话再次弹框; 拒绝变体 Redmi 22120RN86C (Android 13, 宿主 6642 debug + 插件 1.4.0 debug, 抽屉开关开的监听, 维护者点 "取消") 5 / 5 通过 (略过另一会话一步, 已由超时变体覆盖): 第一次 2.9 秒后 CAPABILITY_DENIED, retryAfterMs 60000; 立即再调 0.4 秒被拒且不弹框, retryAfterMs 56616, 提示含无障碍服务; 60 秒后同一会话再次弹框. 同机此前一次未应答的运行: 立即再调 0.6 秒被拒且不弹框. 报告在插件 `build/evidence/` (不入库). (同上)

### P25 插件中心: 官方插件绑定被系统拦截的本地化提示与自动暂停原因 (第三期; D24 / D25, T115-T119; Q93 A / Q94 A; 宿主; 设备为工作机上的 AVD_API_33, 真机为魅族)

背景: P20 (MCP Server issue #3) 登记的 Q93 (插件中心对被系统拦截的官方插件显示要求声明权限的英文通用文案) 与 Q94 (被自动暂停的插件在列表上没有标记), 维护者 2026-11-26 19:21 都选 A (推荐项). 插件中心的文件同时有 feedback-680 P31 (ABI 选择) 与 multi-column 在改, 本阶段只在列表项的数据与绑定里加内容; `PluginAutoWake` 与抽屉的提示归 P22 (issues-meizu, D26), 不改.

- [x] P25.1 D24 本地化提示 (T115 / T116). 结果: 新增 `core/plugin/center/PluginBindBlockedHint.kt` (纯函数: 是否适用, 原因链中的系统 SecurityException, 显示的消息, `localize`); ViewModel 探测, 启用, 发现三处的 mappedError 与 Fragment 的启用失败对话框接入; 官方插件被拦时对话框的异常信息为系统原文, 提示为新字符串 `hint_plugin_bind_blocked_by_system`, 不能激活时按钮为 "打开 "设置"" (应用信息页). JVM 单测 `PluginBindBlockedHintTest` 6 例 (官方 / 第三方 / 未知签名, D26 的 `PluginBindDeniedException` 包装, 只有文本的错误去掉通用建议, 其他错误码不变). 提交: 宿主 `2089aec8c`.
- [x] P25.2 D25 暂停原因的存储 (T117). 结果: 新增 `PluginSuspensionReason.kt` (错误码与消息, 编码 / 解码, 原因行文字); `PluginEnableStore.suspend(reason)` 与 `suspensionReason`, 键族 `PluginCenterKeys.PLUGIN_SUSPENDED_REASON`, 与挂起同一次 commit 写入, 挂起被清时一并删除; `tools/settings/classification.json` 与 `SettingsImportTargets` 登记, `docs/settings/inventory.md` / `defaults.md` 重新生成. JVM 单测 `PluginSuspensionReasonTest` 4 例, `PluginEnableStoreWriteTest` 加 5 例, `SettingsImportPlannerTest` 加 1 例, `SettingsDomainsTest` 登记新键族 (默认值 null). 提交: 宿主 `2089aec8c`.
- [x] P25.3 D25 列表显示 (T118 / T119). 结果: `PluginCenterItem.suspension`, `PluginCenterItemSemantics`, `PluginCenterViewModel.suspensionOf`; `PluginCenterItemViewHolder.renderSuspension` (宽单元在状态行显示一行, 可点) 与 `titleStatusOf` (窄单元为警告图标与无障碍描述); `PluginCenterFragment.showSuspensionDialog` (详情对话框). 字符串 5 条 (`strings_plugin_enable_state.xml`, 11 个 values 目录, ASCII 标点). 工作机上 `:app:testAppDebugUnitTest` 跑 `core.plugin.center.*` 与 `core.pref.*` 共 837 例, 0 失败; appDebug Kotlin 编译通过. 提交: 宿主 `2089aec8c`.
- [x] P25.4 设备检查. 结果: `tools/plugin-center/suspension_check.py` (复用 `tools/mcp-server-issue3/drawer_hint_check.py` 的设备辅助函数; IFW 规则 `/data/system/ifw/p25-check.xml` 拦截 MCP Server 的两个服务, 结束时删除). 2026-11-26 在工作机上的 AVD_API_33 (`emulator-5826`, `-read-only`, en-US), 本地 6.8.1 debug (6642, x86_64, 含 `dd0975b96` 的 D26) 与 MCP Server 1.3.1: hint PASS (插件中心打开 MCP Server 开关失败, 对话框为系统原文与本地化提示 "Android did not allow AutoJs6 to connect to the plugin "MCP Server"...", 按钮 "Go to "Settings"", 不含 `uses-permission`, 说明 D26 的重绑之后提示仍成立), suspended PASS (12 项: 抽屉开关失败后下拉刷新, MCP Server 关闭并显示 "Switched off for now: connection blocked by the system", 详情对话框, 宿主重启后仍在, 多栏窄单元为警告图标), restored PASS (删除 IFW 规则后打开开关, 一行消失, 重启后不再出现). 截图核对 (单栏, 存储为分栏时按平铺, 横屏 2 栏显示原因行, 竖屏 2 栏与横屏 4 栏为警告图标, 详情对话框, 恢复后): 无截断. 前一次完整运行 suspended 失败: 连续三次下拉中的一次落成了点按, 打开另一个插件的详情对话框挡住了列表 (原因行其实已显示), 改为一次一拉并先关掉误开的对话框 (`refresh_until`) 后通过. 提交: 宿主 `2089aec8c`.
- [x] P25.5 changelog 与收尾. 结果: 宿主 6.8.1 `fix` 两条 (10 种语言, 放在 MCP Server 开关一条与 D26 一条之后): 启用官方插件时系统拦截了连接, 错误对话框却只显示要求插件声明权限的英文文案; 被插件中心暂时关闭的插件在列表中只显示开关为关, 与手动关闭无法区分. 检查 (提交后的 HEAD): `check_translations.py` `CHANGELOG_TRANSLATIONS_OK languages=10`, `generate_markdown.py --check` `MARKDOWN_OK languages=10 artifacts=22`, `inrt_string_owner.py --check` 0, `inrt_move_list.py --gate` 0, settings `inventory.py --check` 0, `git show --check` 无输出. 共享的 changelog 与生成文件只提交本条的插入行 (翻译基线按 HEAD 加本条计算). 回填第 0 节, 第 2 节, 第 3 节 (T115 - T119), 附录 A, 附录 C (Q93 / Q94 已决, 新增 Q117 / Q118), 附录 D; 看板子会话结果, 清理. 本地提交 (均未推送): 宿主 `2089aec8c`, 本文为其后一笔.
- [ ] P25.6 魅族真机检查 (维护者租机时做, 不需要本阶段的会话). 步骤见本主题共享笔记 `p25-plugin-center-progress.md` 的 READY_FOR_DEVICE 一行 (宿主 `2089aec8c`, 5 步, 只验 D25): Flyme 拦截时 bindService 返回 false 而不是抛 SecurityException (P22 真机证据), 所以 D24 的提示在魅族上不会出现, 原因行显示 "已暂时关闭: 无法连接" (Q118). 结果回填本条.

---

## 附录 A 决策记录

| 编号 | 时间 | 事项 | 结果 |
| --- | --- | --- | --- |
| D1 | 2026-11-12 第 1 轮 (Q1) | #594 `permissions` 的语义 | 裁剪但始终保留前台服务 2 项 + 打包页锁定 + 运行时防御 (推荐项) |
| D2 | 2026-11-12 第 1 轮 (Q2) | #594 修复范围 | 只修 `AppForegroundService` 路径, 其余入口出审计表并登记待决 (推荐项) |
| D3 | 2026-11-12 第 1 轮 (Q3) | #596 修法 | 写回原键名时再取反, 保留原键名 (推荐项) |
| D4 | 2026-11-12 第 1 轮 (Q4) | 文档范围 | 完整的 `project.json` 参考页 (非推荐项) |
| D5 | 2026-11-12 第 2 轮 (Q5) | issue 回复 | 子会话起草, 维护者审阅后自己发, 6.8.1 发布时再关闭 (推荐项) |
| D6 | 2026-11-12 15:27 (Q6) | 打包应用不读取 `useFeatures` | 维护者 2026-11-12 15:27 选 "文档不变, 并修宿主", 非推荐项 (推荐项是 A: 文档写明当前限制); 由 P5 落实 |
| D7 | 2026-11-12 15:27 (Q7) | 正则兜底缺 10 个 `launchConfig` 别名模式 | 维护者 2026-11-12 15:27 选 B "补齐 10 个模式", 非推荐项 (推荐项是 A: 登记为已知差异); 由 P6 落实 |
| D8 | 2026-11-12 15:27 (Q8) | 其余缺权限入口 | 维护者选 "处理全部 5 个入口" (非推荐项; 推荐项是保持现状), 由 P7 落实 |
| D9 | 2026-11-12 17:40 (Q9) | 正则兜底缺顶层 18 个别名 | 维护者选 C "补齐全部 18 个", 通用词按段限定 (非推荐项; 推荐项是 A: 登记为已知差异); 由 P8 落实, 2026-11-13 完成 |
| D10 | 2026-11-12 17:40 (Q10) | 正则兜底缺 `build` 段规范键 | 维护者选 B "加 build 段内匹配" (非推荐项; 推荐项是 A: 保持现状); 由 P8 落实, 2026-11-13 完成 |
| D11 | 2026-11-12 17:40 (Q11) | 正则兜底不区分段 | 维护者选 B "先剔除三段再匹配" (非推荐项; 推荐项是 A: 保持现状); 由 P8 落实, 2026-11-13 完成 |
| D12 | 2026-11-12 16:06 (Q21) | 开机运行缺少 `RECEIVE_BOOT_COMPLETED` | runOnBoot 为 true 时打包始终保留该权限, 打包应用设置页在缺少该权限时停用 "开机时" 开关并说明原因 (推荐项); 由 P7.3 落实 |
| D13 | 2026-11-13 08:10 (Q12) | 正则兜底不记录段名别名 | 维护者选 B "扫描器记录段名原写法" (非推荐项; 推荐项是 A: 保持现状); 由 P9 落实, 2026-11-13 完成 |
| D14 | 2026-11-13 08:10 (Q13) | 正则兜底不还原转义 | 维护者选 B "按 JSON 规则反转义" (非推荐项; 推荐项是 A: 保持现状); 由 P9 落实, 2026-11-13 完成 |
| D15 | 2026-11-13 08:10 (Q15) | 正则兜底只认双引号 | 维护者选 C "扫描器与兜底模式都接受单引号" (非推荐项; 推荐项是 A: 保持现状); 由 P9 落实, 2026-11-13 完成 |
| D16 | 2026-11-15 (Q31) | 保存时保留用户键名与 PR #599 一律写规范键的取舍 | 维护者选 "默认保留, 另加手动升级入口" (非推荐项; 推荐项是保持现状, 不加入口); 由 P12.2 落实, 2026-11-15 完成 |
| D17 | 2026-11-15 (Q33) | PR #599 采纳部分的落地方式 | 维护者选推荐项 "本地重做" 并补充: 提交带 Co-authored-by 与 pr 引用, changelog 署名, 计入 README 贡献表, 依赖 PR 状态的统计写进维护者待办; 由 P12.1 / P12.3 落实, 2026-11-15 完成 |
| D18 | 2026-11-15 (Q16) | 正则兜底不识别用转义写的键名 | 维护者选 B "按反转义后的键名查找" (非推荐项); 已落实 (P15, 宿主 `b84760a2f`) |
| D19 | 2026-11-15 (Q17) | 正则兜底不读未加引号的键与值 | 维护者选 B "也接受未加引号的键与值" (非推荐项); 已落实 (P15, 宿主 `b84760a2f`) |
| D20 | 2026-11-26 19:15 (Q87) | MCP Server 截图授权被拒或超时后没有冷却 | 维护者选 A "插件端同一 MCP 会话 60 秒冷却" (推荐项); 由 P24 落实, 2026-11-26 完成 |
| D21 | 2026-11-26 19:15 (Q88) | MCP 回退获得授权后投影常驻 | 维护者选 A "保持常驻, README 与工具说明写明怎样结束" (推荐项); 由 P24 落实, 2026-11-26 完成 |
| D22 | 2026-11-26 19:15 (Q89) | Rhino `captureScreen()` 的自动申请被拒后没有节流 | 维护者选 A "同一次执行内被拒绝或超时后不再自动申请, 直接抛出说明原因的异常" (推荐项); 已落实 (P23, 宿主 `06b24338c`) |
| D23 | 2026-11-26 19:15 (Q90) | 免弹框时通知看不出是谁在捕获 | 维护者选 A "通知正文写明当前的捕获者" (推荐项); 已落实 (P23, 宿主 `06b24338c`) |
| D24 | 2026-11-26 19:21 (Q93) | 插件中心对被系统拦截的官方插件显示要求声明权限的英文通用文案 | 维护者选 A "按签名区分: 官方插件改为本地化提示, 第三方插件保持原文" (推荐项); 已落实 (P25, 宿主 `2089aec8c`) |
| D25 | 2026-11-26 19:21 (Q94) | 被插件中心自动暂停的插件在列表上没有任何标记 | 维护者选 A "列表显示暂停原因 (副标题, 点按看异常), 用户重新打开前一直显示" (推荐项); 已落实 (P25, 宿主 `2089aec8c`) |
| D27 | 2026-11-26 19:32 (Q77) | 正则兜底不读未加引号的列表项 | 维护者选 B "列表项也按 T77 的字面量规则读取" (非推荐项); 已落实 (P26, 宿主 `285615b0d`) |

## 附录 B 证据与数字 (各阶段回填)

### B.1 #596 往返矩阵 (P1.1 / P1.2)

| 路径 | 用例数 | 基线 (失败 / 通过) | 修复后 (失败 / 通过) |
| --- | --- | --- | --- |
| (a) Gson, 反向别名 | 10 | 10 / 0 | 0 / 10 |
| (b) 正则兜底, 反向别名 | 6 | 6 / 0 | 0 / 6 |
| (c) 正向别名与规范键 | 30 | 0 / 30 | 0 / 30 (输出与修前逐字节相同) |
| (d) `detectConflicts` | 2 | 0 / 2 | 0 / 2 (输出与修前逐字节相同) |
| `cloneForRemoteRequest` (P1.3) | 1 | 1 / 0 | 0 / 1 |
| (b) 新增: `hideSplash`, `hideLauncher` (P6.1) | 4 | 4 / 0 | 0 / 4 |
| (e) 正则兜底, 其余 8 个别名 (P6.1) | 16 | 16 / 0 | 0 / 16 |
| (f) Gson 与正则兜底一致, 29 个键 (P6.1) | 55 | 19 / 36 | 0 / 55 (8 个字段逐键一致) |
| (g) 正则兜底, 顶层 18 个别名 (P8.1) | 18 | 18 / 0 | 0 / 18 |
| (h) `build` / `buildInfo` 段: 规范键 `id`, `number`, `time` 与既有写法 (P8.1) | 12 | 6 / 6 | 0 / 12 |
| (i) 段的反例, Gson 与兜底一致 (P8.1) | 21 | 14 / 7 | 0 / 21 |
| (p) 约 1 MB 的输入, Gson 与兜底一致 (P8.1) | 2 | 2 / 0 | 0 / 2 (耗时见 P8.2) |
| (h) `holderOf` 按原段名取之后 (P9.1) | 12 | 3 / 9 | 0 / 12 |
| (j) 段名别名保存时保留原写法 (P9.1) | 13 | 10 / 3 | 0 / 13 |
| (k) 字符串与列表项的转义按 Gson 还原 (P9.1) | 9 | 8 / 1 | 0 / 9 |
| (l) 单引号写的键与值, 单引号字符串的扫描 (P9.1) | 14 | 9 / 5 | 0 / 14 |
| (m) 单引号, 转义与段名别名的组合 (P9.1) | 7 | 7 / 0 | 0 / 7 |
| (p) 新增: 约 1 MB 的转义双引号字符串与单引号字符串 (P9.1) | 2 | 2 / 0 | 0 / 2 (耗时见 P9.2) |
| (n) 用转义写的键名与段名 (P15.1) | 9 | 9 / 0 | 0 / 9 |
| (o) 未加引号的键, 值与段名 (P15.1) | 12 | 10 / 2 | 0 / 12 |
| (q) 未加引号的列表项 (P26.1) | 12 | 8 / 4 | 0 / 12 |

修前与修后都是 XQ-AT72 / API 31 上的 debug 6640 隔离克隆构建 (基线 HEAD `4b80cba7ed`), 驱动脚本 `tools/issue594/issue596_roundtrip_check.py`. 修后在 P4.3 回归中又跑了一次, 49 例全部通过.

P6 的三行 (issues-q6q7): "基线" 列是 P6.2 之前 (宿主工作区 HEAD `062a1fb07b` 的隔离克隆, P1 的修复已在其中), 同一次运行中原有的 49 例全部通过; "修复后" 列是加上 P6.2 的同一克隆: 124 例全部通过, (c) (d) 的 32 份输出与 P6.2 之前逐字节相同 (`--compare`). 设备与驱动脚本同上.

P8 的四行 (issues-q9q11): "基线" 列是 P8.2 之前 (宿主工作区 HEAD `e3e02c91d1` 的隔离克隆, P1 / P6 的修复已在其中), 同一次运行中原有的 124 例全部通过; "修复后" 列是加上 P8.2 的同一克隆: 177 例全部通过, (c) (d) 的 32 份输出与 P8.2 之前逐字节相同 (`--compare` 32 / 32). (p) 组的 `p-assets-1mb` 与 (i) 组的 `i-string-list-with-commas` 是 P8.1 运行后新发现的修前缺陷 (列表读取), 见 P8.1. 设备与驱动脚本同上.

P9 的六行 (issues-q9q11): "基线" 列是 P9.2 之前 (宿主工作区 HEAD `7fa8dcb3be` 的隔离克隆, P1 / P6 / P8 的修复已在其中), 同一次运行中原有 177 例里 174 例通过, 另 3 例是 h 组按 T29 收紧 `holderOf` 后改变预期的 `h-buildInfo-*` (见 P9.1); "修复后" 列是加上 P9.2 的同一克隆: 222 例全部通过, (c) (d) 的 32 份输出与 P9.2 之前逐字节相同 (`--compare` 32 / 32). j / k / l 组修前通过的是对照用例 (见 P9.1). 设备与驱动脚本同上.

P15 的两行 (issues-fallback): "基线" 列是 P15.2 之前 (bek749scrwv4wo8h / API 33 上已装的宿主 6642 只换装测试 APK, P1 / P6 / P8 / P9 / P12 的修复已在其中), 同一次运行中原有 222 例全部通过; "修复后" 列是隔离克隆 (基线 HEAD `5e9bc11e4`) 加上 P15.2 的构建: 342 例 (含 u 组 99 例) 全部通过, (c) (d) 的 32 份输出与 P15.2 之前逐字节相同 (`--compare` 32 / 32).

P26 的一行 (issues-fallback2): "基线" 列是 P26.2 之前 (bek749scrwv4wo8h / API 33; 隔离克隆 `E:/.cache/issues-fallback2-p26-red`, 基线 HEAD `36bbc4a13`, P1 / P6 / P8 / P9 / P12 / P15 的修复已在其中, 换装含 P26.1 的测试 APK), 同一次运行中原有 243 例全部通过, q 组修前通过的 4 例是列表不读的对照; "修复后" 列是同一基线加上 P26.2 的构建: 354 例 (含 u 组 99 例) 全部通过, (c) (d) 的 32 份输出与 P26.2 之前逐字节相同 (`--compare` 32 / 32).

### B.2 #594 设备结果 (P2.1 / P2.4 / P2.5)

| 设备 / API | 构建 | 清单含前台服务 2 项 | 开启 "前台服务" 后 | 脚本结论 |
| --- | --- | --- | --- | --- |
| XQ-AT72 / 31 | 修前 (基线宿主 + 6.8.0 版 release 模板) | custom 0 / 2 (清单 4 项); default 2 / 2 (13 项) | custom: 进程崩溃, `SecurityException: Permission Denial: startForeground`, 栈中有 `AppForegroundService.onCreate`, 服务未运行. default: 服务在前台 | FAIL (5 项, 全在 custom) |
| XQ-AT72 / 31 | 修后 (新宿主 + 新模板) | custom 2 / 2 (清单 6 项 = 4 + 2); default 2 / 2 (13 项, 与修前相同) | custom / default: `start()` true, 服务在前台, 进程存活, 无 FATAL. 关闭开关后服务退出, 进程存活 | PASS |
| XQ-AT72 / 31 | 新宿主 + 旧模板 (6.8.0 版 release 模板, T7) | custom 2 / 2 (6 项); default 2 / 2 | 同修后, 关闭开关后退出 | PASS |
| XQ-AT72 / 31 | 防御: 旧宿主 + 新模板 (T7, `--scenario guarded`) | custom 0 / 2 (4 项); default 2 / 2 | custom: `start()` false, 服务未运行, 进程存活, 无 FATAL. 探针直接启动服务时进程被系统结束 (P2.4). default: 服务在前台 | PASS |
| AVD / 35 | 修后 (新宿主 + 新模板) | custom 2 / 2 (6 项); default 2 / 2 (13 项) | custom / default: `start()` true, 服务在前台 (`specialUse`), 进程存活, 无 FATAL. 关闭开关后服务退出, 进程存活 | PASS |

脚本 `tools/issue594/issue594_fgs_check.py`, 每次运行都重新打包 custom (只有报告里的 4 项权限) 与 default (未写 `permissions`) 两个应用. "清单" 指 aapt2 读出的 APK 声明权限. 打包后磁盘上的 `project.json` 在各行都保持不变.

### B.3 缺权限入口审计表 (P2.5, D2)

| 入口 (文件与行) | 所需权限 | 缺失时的表现 | 依据 (审读 / 实测) | 建议 |
| --- | --- | --- | --- | --- |
| 打包应用设置页 "前台服务": `inrt/theme/preference/ForegroundServiceSwitchPreference.kt` -> `service/ForegroundService.kt` `start()` -> `external/foreground/AppForegroundService.kt` `onCreate` | `FOREGROUND_SERVICE`; API 34+ 另需 `FOREGROUND_SERVICE_SPECIAL_USE` | 修前: 进程崩溃 (`SecurityException: Permission Denial: startForeground`, 栈在 `onCreate`). 修后: 打包时始终保留这 2 项; 缺权限的包 (旧宿主 + 新模板) `start()` 返回 false, 开关保持关闭, 提示一次, 不崩溃 | 实测 (XQ-AT72 / API 31, AVD / API 35, B.2) + 单测 | 已修 (P2.2-P2.4) |
| 截图权限申请: `core/image/capture/ScreenCaptureRequester.java:127` -> `ScreenCapturerForegroundService.kt:53` | `FOREGROUND_SERVICE`; API 34+ 另需 `FOREGROUND_SERVICE_MEDIA_PROJECTION` | `startForeground` 的异常已捕获, 记为启动失败后 `stopSelfResult`, 申请以错误结束; 服务经 `startForegroundService` 启动而未进入前台就结束, 有与 P2.4 探针相同的残余风险 (见下). 修前实测 (API 35 AVD, B.7): 授权对话框照常弹出, 同意后系统拒绝启动 mediaProjection 类型的前台服务, images.requestScreenCapture 抛出系统的 `SecurityException`, 不崩溃, 进程存活 | 审读 + P2.4 探针 + 修前实测 | 已修 (P7.4): `ScreenCaptureRequester` 在弹出系统录屏授权之前查清单, 缺少时以写明权限名的 `SecurityException` 走 `onRequestError`, 不弹授权, 不启动服务, 进程存活. 依据: 设备测试 (清单覆盖) + API 35 AVD 上去掉 `FOREGROUND_SERVICE_MEDIA_PROJECTION` 的打包应用修前 / 修后实测 + XQ-AT72 权限齐全时截图正常 (B.7). 随模板插件的 Runtime Kit 到达 (T7) |
| Node 网页媒体 (相机 / 麦克风): `engine/RuntimeWebMediaService.kt:79` (启动), `:46` (`startForeground`) | `FOREGROUND_SERVICE`; API 34+ 另需 `FOREGROUND_SERVICE_CAMERA` / `_MICROPHONE` (不在默认 13 项内; 发布版模板插件的 `RemoteApkManifestEditor` 在清单含 `CAMERA` / `RECORD_AUDIO` 时保留对应项, 见 1.5. 原文 "Node 项目由 preparer 按能力追加" 有误, P7 更正) | 启动与 `startForeground` 的异常都已捕获, 以失败回调给脚本并 `stopIfIdle`; 同上残余风险 | 审读 | 已修 (P7.2): `RuntimeWebMediaService.acquire` 在 `startForegroundService` 之前按本次申请的类型查清单, 缺少时不启动服务, 以 `Result.failure(SecurityException)` 回调 (原因写明权限名), 网页经 `webCallbackError` 收到原因. 依据: 设备测试 (清单覆盖) + JVM 单测 (守卫) + 审读 (B.7); 不做打包应用实测, 因为发布版模板会自动保留配套权限 (1.5). 随模板插件的 Runtime Kit 到达 (T7) |
| Node 录音: `engine/NodeAudioRecorder.kt:223` (启动), `:187` (`startForeground`) | `FOREGROUND_SERVICE`; API 34+ 另需 `FOREGROUND_SERVICE_MICROPHONE` (发布版模板插件在清单含 `RECORD_AUDIO` 时保留, 见 1.5; 原文 "由 preparer 追加" 有误, P7 更正) | 同上: 捕获后失败回调, `stopIfIdle`; 同上残余风险 | 审读 | 已修 (P7.2): `NodeAudioRecordingService` 的 `acquire` 同样先查清单 (`FOREGROUND_SERVICE_MICROPHONE`), 缺少时以写明权限名的失败回调 `onReady`, 录音无法开始并返回错误; `core/record/` 的其他使用者一并受益. 依据: 设备测试 (清单覆盖) + JVM 单测 (守卫) + 审读 (B.7); 不做打包应用实测 (同上). 随模板插件的 Runtime Kit 到达 (T7) |
| Python 长时运行: `core/plugin/python/PythonLongRunningExecution.kt:218` (启动), `external/foreground/PythonLongRunningForegroundService.kt:41` / `:155` (`onCreate` 里 `startForeground`) | `FOREGROUND_SERVICE`; API 34+ 另需 `FOREGROUND_SERVICE_SPECIAL_USE` | 启动调用有 try / catch, 但 `onCreate` 的 `startForeground` 没有, 与修前的 `AppForegroundService` 相同, 缺权限时进程崩溃. P2.2 之后打包应用总有这 2 项, 只剩 "旧宿主打包 + 新模板" 的旧包 | 审读 | 已修 (P7.1): 启动前查清单, 缺少时抛 `PythonRuntimeHostException(LONG_RUNNING_NOT_ALLOWED)` (原因写明权限名), 不登记, 不启动服务; `onCreate` 的 `startForeground` 包 try / catch, 失败时记日志, 通知注册表并 `stopSelf()`. 依据 (Q20 = A): JVM 单测 + 宿主真实服务上的设备测试 (清单覆盖, B.7); 打包应用不能运行 Python, 不做打包应用实测 (1.5). 随宿主 APK 到达 (Python 只在 AutoJs6 内运行) |
| 脚本音乐 `media.playMusic`: `core/media/ScriptMusicService.kt:373` `promote()` | API 34+ (targetSdk >= 34) 需 `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | 绑定服务, 不经 `startForegroundService`; 启动前 `check` 清单权限, 缺失时抛带原因的 `IllegalStateException` 给脚本 | 审读 | 已有防御, 不需处理 |
| `device.keepScreenOn` 等: `runtime/api/Device.java:335` (`newWakeLock`), `:292` / `:298` (`acquire`) | `WAKE_LOCK` | `acquire` 抛 `SecurityException`, 在脚本线程中成为脚本异常 (脚本可捕获), 不影响进程 | 审读 | 不需处理 |
| 开机运行 `runOnBoot`: `inrt/InrtBootCompletedReceiver.kt` | `RECEIVE_BOOT_COMPLETED` | 收不到 `BOOT_COMPLETED`, 开机不运行脚本, 无提示 (静默失效) | 审读 | 已处理 (P7.3, D12): runOnBoot 为 true 时打包始终保留 `RECEIVE_BOOT_COMPLETED` (随宿主 APK 到达); 打包应用设置页在清单缺少该权限时停用 "开机时" 开关并说明原因 (随模板插件的 Runtime Kit 到达). 依据: JVM 单测 + 打包产物清单核对 (`boot` 包) + 设备测试 (清单覆盖下的开关状态与说明文字) (B.7) |
| 悬浮窗 / 控制台浮窗 | `SYSTEM_ALERT_WINDOW` | 无法申请悬浮窗权限 (设置页里无此应用), 相关 API 以权限不足报错 | 审读 | 不需处理 |
| 忽略电池优化申请: `runtime/api/modules/power/PowerManager.kt:40` 等 | `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | 系统拒绝该 Intent, 申请无效果 | 审读 | 不需处理 |
| 通知: 前台服务通知与脚本通知 | `POST_NOTIFICATIONS` (API 33+) | 通知不显示; 前台服务照常运行 (通知被隐藏) | 审读 | 不需处理 |
| 网络与存储: `INTERNET`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE` | 同左 | 网络请求失败 (常见为 `UnknownHostException` 或 `SocketException: EPERM`), 文件访问抛 `FileNotFoundException` (EACCES); 都在脚本中成为可捕获的异常; 无法申请 "所有文件访问" | 审读 | 不需处理 |

路径相对 `app/src/main/java/org/autojs/autojs/`, 行号以本主题提交时的 HEAD 为准. 第 1 行是 D2 的修复范围; 其余 11 行在 P2.5 时只做了审读, 没有改代码. Q8 已决 (D8): 第 2-5 行与第 8 行由 P7 处理, "建议" 列改写为结果与依据, 设备结果见 B.7; 其余 6 行维持 "不需处理". 第 2-4 行的 "残余风险" 指 P2.4 探针看到的现象: 经 `startForegroundService` 启动的服务没调用 `startForeground` 就结束, 系统会结束进程, 所以 catch 本身挡不住, 要靠启动前检查. P2.2 之后打包应用总是声明 `FOREGROUND_SERVICE` 与 `FOREGROUND_SERVICE_SPECIAL_USE`, 所以第 5 行 (Python 长时运行, 类型 `specialUse`) 只剩旧宿主打包的应用会遇到.

### B.4 project.json 字段对账 (P3.1 / P3.2)

| 段 | 源码字段数 | 清单键数 | 页面条目数 | 别名数 |
| --- | --- | --- | --- | --- |
| 顶层 | 19 | 19 | 19 | 32 |
| `launchConfig` | 8 | 8 | 8 | 21 (反向 5) |
| `build` | 3 | 3 | 3 | 3 |
| `node` | 5 | 5 | 5 | 0 |
| `bun` | 2 | 2 | 2 | 0 |
| `agent` | 9 | 9 | 9 | 0 |
| 合计 | 46 | 46 | 46 | 56 |

对账方法 (P3.1, issues-docs, 2026-11-12):

- 源码字段数: 逐类数非 transient 且带 `@SerializedName` 的字段. 各类为 `ProjectConfig` (19 个; 注释掉的 `scriptConfigs` 不计), `LaunchConfig` (8 个; 注释掉的 `permissions` 不计), `BuildInfo` (3 个), `ProjectConfig.NodeConfig` (5 个), `ProjectConfig.BunConfig` (2 个) 与 `AgentManifest` (9 个; 与 `AgentManifestParser` 允许的键集合一致).
- 别名数: 各字段 `@SerializedNameCompatible` 的 `With` 条目数 (注释掉的不计). `node`, `bun` 与 `agent` 段用普通 Gson 或严格解析, 没有别名.
- 页面条目数: `api/projectConfig.md` 各节的三级标题数 (P3.2). 另用脚本确认 56 个别名都以代码形式出现在页面中.
- `node` 段还有由 Node.js 运行时读取, 但不属于 `NodeConfig` 的键 (featureFlags, bridgeLimits 等). 这些键不计入本表, 页面只用一句话说明.

### B.5 设备结果 (P5)

P5 打包应用读取 `useFeatures` (issues-q6q7, 2026-11-12, XQ-AT72 / API 31; 驱动 `tools/issue594/packaged_usefeatures_check.py`):

| 组合 | 宿主 | 模板插件 (均为官方签名 release) | 对照 (AutoJs6 内) | 打包进去的 `useFeatures` | 打包应用 `continuation.enabled` | 打包应用 `await` | 判定 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 修前 (P5.1) | 克隆 `062a1fb07b`, debug 6640 | 修前 Runtime Kit | PASS (6 s) | `continuation` (APK 37652780 字节) | false | 抛出 "A coroutine cannot suspend here. ..." | `--expect broken` PASS |
| 修后 (P5.3) | 同一克隆加 P5.2 / P6.2 | 修后 Runtime Kit | PASS (6 s) | `continuation` (APK 37652779 字节) | true | `resumed-42` | `--expect fixed` PASS |
| 新宿主 + 旧模板插件 (T7) | 同修后 | 修前 Runtime Kit | 未跑 | `continuation` | false | 抛出 (同修前) | `--expect broken` PASS |
| 旧宿主 + 新模板插件 (T7) | `baseline/host.apk` (`4b80cba7ed`, debug 6640) | 修后 Runtime Kit | 未跑 | `continuation` | true | `resumed-42` | `--expect fixed` PASS |

各行打包用时 12-13 s, 打包应用均存活, 崩溃缓冲区无该应用的 FATAL. 两个模板只有 `assets/runtime-kit` 不同 (P5.1 "模板签名"); 基线目录的 `template.apk` 是 debug 签名, 宿主拒绝 (状态 100), 未使用. 同一修后构建的设备测试: `PackagedAppUseFeaturesDeviceTest` 2 通过 1 跳过 (生产者未传参), `RemoteProjectConfigCompatibilityTest` 1 / 1, `SharedStorageBuildConfigDeviceTest` 3 / 3, `ApkBuilderCompatibilityFacadeTest` 1 / 1, `AgentProjectCompatibilityTest` 3 / 3. 摘要输出在调度会话共享笔记目录的 `issues-q6q7-evidence/`. P7 的设备结果见 B.7.

### B.6 正则兜底覆盖审计 (P6.3 只查不改; P8.3 按 P8.2 之后的实际行为改写; P9.3 补上 P9.2 之后的段名, 转义与引号; P15.3 补上 P15.2 之后的键名比较与未加引号的写法; P26.3 补上 P26.2 之后的列表项)

以 B.4 的键与别名为准, 逐字段比对 Gson 读取的键名与 `ProjectConfig.tryReadCrucialData` 的模式. 兜底的模式不分大小写, 驼峰处也接受下划线 (`excludeDirs` 与 `exclude_dirs`), 列表模式另接受单数与 `List` 后缀, 所以它在键名写法上比 Gson 宽; 缺口只看 Gson 能读而兜底读不到的键. "P6.3 时的缺口" 列是 P6.2 之后, P8.2 之前的状态, "兜底识别的键" 列是 P8.2 之后的状态. P9.2 没有改变这张表的键名, 它改的是引号, 转义与段名的写回, 见表后 "P9.2 之后的段名, 转义与引号". P15.2 把键名的比较改为按反转义并清洗后的名称 (与 Gson 相同的清洗, 所以大小写与下划线之外的其他非字母数字字符也被忽略), 键与别名的集合没有变, 见 "P15.2 之后的键名, 段名与字面量".

| 段 / 字段 | Gson 读取的别名 | 兜底识别的键 (P8.2 之后) | P6.3 时的缺口 | P8.2 之后的缺口 |
| --- | --- | --- | --- | --- |
| `name` | `projectName` | `name`, `projectName` | `projectName` | - |
| `versionName` | `version` | `versionName`, `version` (只认顶层) | `version` | - |
| `versionCode` | - | `versionCode` | - | - |
| `packageName` | `package` | `packageName`, `package` (只认顶层) | `package` | - |
| `main` | `mainName`, `mainScript`, `mainScriptName`, `mainScriptFile`, `mainScriptFileName`, `mainFile`, `mainFileName` | `main` 与 7 个别名 | 7 个别名全缺 | - |
| `type` | `projectType` | `type`, `projectType` | - | - |
| `assets` | `asset`, `assetList` | `asset`, `assets`, `assetList` | - | - |
| `icon` | `iconPath` | `icon`, `iconPath` | `iconPath` | - |
| `abis` | `abi`, `abiList` | `abi`, `abis`, `abiList` | - | - |
| `libs` | `lib`, `libList` | `lib`, `libs`, `libList` | - | - |
| `permissions` | `permission`, `permissionList` | `permission`, `permissions`, `permissionList` | - | - |
| `signatureScheme` | `signatureSchemes`, `signature` | `signatureScheme`, `signatureSchemes`, `signature` (只认顶层) | `signatureSchemes`, `signature` | - |
| `excludeDirs` | `ignoredDirs`, `ignore`, `excludedDirs` | `excludeDir(s / List)`, `excludedDir(s / List)`, `ignoredDir(s / List)`, `ignore(s / List)` (只认顶层), 都是追加写法 | `ignoredDirs`, `ignore` | - |
| `useFeatures` | `useFeature`, `useFeatureList`, `features`, `feature`, `featureList` | `useFeature(s / List)`, `features`, `featureList`, `feature` (只认顶层) | `features`, `feature`, `featureList` | - |
| `launchConfig` (段名别名 `launch`) | 段内 8 个字段, 21 个别名 | 全部 29 个键 (P6.2) | - | - |
| `build` (段名别名 `buildInfo`) | `id`, `number`, `time` 与 `build_id`, `build_number`, `build_time` | `buildId`, `buildNumber`, `buildTime` (含 `build_id` 等下划线写法); 规范键 `id`, `number`, `time` 只认直接位于 `build` / `buildInfo` 段内的 | 规范键 `id`, `number`, `time` | - |
| `node`, `bun`, `agent` | 无别名 | 不读取; 匹配前整段替换为空格 | 整段 (兜底只还原 "关键信息", 这三段本来不在范围内) | 同左 (仍不读取, 段内的同名键不再干扰) |

合计: P6.3 时顶层 32 个别名中兜底缺 18 个, `build` 段缺 3 个规范键; P8.2 之后顶层, `launchConfig` 与 `build` 段都没有缺口.

P8.2 之后的段处理 (取代 P6.3 时的 "段名不参与匹配"):

- 匹配前, 顶层 `node`, `bun`, `agent` 的值 (以 `{` 或 `[` 开头, 按括号配对; 未闭合时到文本末尾) 替换为等长的空格, 段内的同名键 (例如 `node.permissions`, `agent.id`, `agent.parameters` 里的 `name` / `type`) 不再参与匹配 (D11). 段名按与 Gson 相同的方式清洗后比较, 所以 `NODE`, `Bun` 也算.
- 5 个通用词 `version`, `package`, `signature`, `ignore` (含 `ignores`, `ignoreList`), `feature` 只认顶层键; `id`, `number`, `time` 只认直接位于 `build` / `buildInfo` 段内的键 (D9 / D10). 其余模式 (P8 之前已有的规范键与别名, 以及 D9 的另外 13 个别名) 仍在全文中匹配: 损坏的文件结构不可靠 (例如少一个右括号时, 其后的顶层键会被算进上一个段), 这些键名也不与 `launchConfig` / `build` 的键重名.
- 段与键的位置由同包的线性扫描器 `ProjectConfigFallbackScanner` 给出 (不用正则): 识别双引号字符串与反斜杠转义 (P9.2 起也识别单引号字符串, 见下), 跳过 `//`, `#` 与块注释, `{` 与 `[` 同等计数, 多余的右括号忽略, 后跟冒号的字符串是键; 没有根对象时最外层的键即顶层键. 限定位置的模式按匹配起点 (键的开引号) 过滤, 被拒的匹配从下一个字符继续查找.
- 列表值 (`assets`, `permissions`, `excludeDirs` 等) 的模式只匹配到开括号, 列表内容由扫描器的 `readStringList` 一遍读出: 约 1 MB 的列表不再因 ICU 回溯栈耗尽而静默读成空列表 (P8.1 发现的修前缺陷), 字符串内含逗号的列表项也不再被拆开 (此前按逗号切分). P9.2 起列表项也可用单引号, 并按 Gson 的规则反转义. P26.2 起列表项也可以不加引号, 见 "P26.2 之后的列表项".

P9.2 之后的段名, 转义与引号 (D13 / D14 / D15, T25 - T28):

- 段名: 扫描器记下顶层段名的原写法 (按 Gson 方式清洗后为 `launchconfig` / `launch` 或 `build` / `buildinfo` 的最后一个顶层键, 值不限类型), 兜底读完后交给 `recordOriginalJsonKey`, 保存时与 Gson 路径一样写回原写法 (例如 `launch`, `Launch`, `build_info`), 被改名的键移到对象末尾; 规范写法时输出不变.
- 转义: 字符串值不再由正则表达式读出, 模式只匹配到值的开引号, 其后由扫描器读到闭引号并按 Gson 宽松模式的规则反转义: `\"`, `\\`, `\/`, `\'` 与反斜杠加换行还原为该字符, `\b`, `\f`, `\n`, `\r`, `\t` 还原为控制字符, `\u` 加 4 位十六进制数还原为该 UTF-16 码元 (代理对自然组成一个字符); Gson 会报错的写法 (例如 `\x`, 不完整的 `\u`, 反斜杠加回车) 原样保留. 列表项同样处理. 以 `\\` 结尾的值 (例如 `"images\\"`) 此前被读过头, 一并修正.
- 引号: 键与值都可以用单引号书写, 键的开引号与闭引号须相同. 单引号只在记号开头 (文本开头, 空白, 或 `{`, `}`, `[`, `]`, `:`, `,`, `;`, `=` 之后) 且其后有闭引号时才开启字符串, 所以未加引号字面量里的撇号 (例如 `Tom's`) 与没有闭引号的单引号仍是普通字符; 某处找不到闭引号后不再为其后的单引号查找, 扫描保持线性. 单引号字符串里的括号不计入深度, 不影响三段剔除与通用词的顶层限定; 单引号字符串内部写的键 (两种引号) 不读; 单引号写的键还须位于扫描器认作键的位置 (后跟冒号, 不在双引号字符串或注释里).
- 耗时: 约 1 MB 输入的兜底耗时比 P8.2 之后高约 1.4 - 1.9 倍 (数字见 P9.2), 原因是模式的开引号改为 `(["'])` 加反向引用后 ICU 不能再按单个字符快速定位候选起点, 单引号文本里的候选起点也更多; 仍是线性.

P15.2 之后的键名, 段名与字面量 (D18 / D19, T75 - T78):

- 键名: 扫描器一趟找出结构中的全部键 (后跟冒号的字符串或未加引号的字面量, 中间可有空白与注释), 为每个键记下 Gson 读出的名称 (加引号的按 T25 反转义, 未加引号的为原文) 与清洗后的名称 (只保留 ASCII 字母与数字, 转小写, 与 `FuzzyDeserializer` 相同). 兜底的每条规则改为在清洗后的名称集合里查找 (规范键与别名, 列表键另含单数与 `List` 后缀), 不再用正则表达式匹配键名原文, 所以 `"n\u0061me"` 与 `name` 等价; 同一规则内取文件中最靠后且值能读出的一个 (T75).
- 段名: 剔除 `node`, `bun`, `agent` 与识别 `launchConfig` / `launch`, `build` / `buildInfo` 段都按清洗后的段名判断, 用转义写的段名 (例如 `"n\u006fde"`) 与未加引号的段名 (例如 `node: {...}`) 同样剔除或识别; 记录段名原写法 (D13 / T28) 时记 Gson 读出的名称, 与 Gson 路径记下的相同.
- 字面量: 未加引号的键, 字符串值与段名按 Gson 2.13 宽松模式的规则读取: 字面量是一串不含 `/ \ ; # = { } [ ] : ,`, 空格, 制表符, 换页符, 回车与换行的字符, 其中的引号与撇号是普通字符. 字符串类型的键: `true` / `false` (大小写不限) 读作小写, 其他字面量 (包括数值) 读作原文; 未加引号的 `null` 不算值 (Q79); 后跟冒号的字面量是下一个键, 不算值. 布尔类型的键接受大小写不限的 `true` / `false`; 数值仍只认 ASCII 数字 (T78) (T77). 列表项在 P15.2 时仍须加引号, P26.2 起按同一规则读取 (D27, 见 "P26.2 之后的列表项").
- 键的认定: 双引号字符串里被转义的引号属于该字符串 (`"a\"name":` 只是键 `a"name`), 未加引号字面量中间的引号是普通字符 (`x"name":` 是键 `x"name"`), 都不会凭空造出键 `name`; 字符串值里的冒号与逗号不是键. 结构之外 (注释里, 引号不配对之后) 的双引号键仍按 P8 计入, 只供不限位置的规则使用 (Q14 保持现状, T76).
- 耗时: 规则不再各用一个正则在全文上查找, 扫描器只走一遍, 规则在名称集合里查找; 约 1 MB 输入的兜底耗时由 472 - 1960 ms 降到 48 - 61 ms (bek749scrwv4wo8h, 数字见 P15.2), 与同一输入的 Gson 读取 (28 - 101 ms) 同一量级. 上面 P9.2 的 "耗时" 一条是 P9.2 当时的情况.

P26.2 之后的列表项 (D27, T120 - T122):

- 项: 全部列表键 (`assets`, `abis`, `libs`, `permissions`, `excludeDirs`, `useFeatures` 与它们的别名) 的每一项是双引号或单引号字符串 (按 T25 反转义), 或未加引号的字面量 (T77 的结束字符; `true` / `false` (大小写不限) 读作小写, 其他字面量包括数值读作原文). 加引号与未加引号的项可以混写, 例如 `assets: [a.js, "b c.js"]`. 不加引号的路径在 `/` 处结束, 其后不是分隔符, 整个列表不读 (Gson 同样报错), 所以含 `/` 的路径仍须加引号.
- 分隔与注释: 项之间用 `,` 或 `;` 分隔; 记号之间可有空白与注释 (`//` 与 `#` 行注释, 块注释). 空白只有 Gson 认的空格, 制表符, 换行与回车; 换页符结束字面量但不是空白, Unicode 空格 (例如不换行空格) 属于字面量.
- 跳过的项: 关键字 `null` (大小写不限) 与空项 (两个分隔符相连, `[` 之后或 `]` 之前紧跟分隔符, 包括末尾多余的逗号) 跳过, 不进列表 (Q122). 项全部被跳过的列表读作空列表, 算作读出了值, 写在前面的同名键不再生效 (T122).
- 不读的列表 (T121): 项是嵌套的列表或对象, 项后面不是分隔符或 `]` (冒号, `=`, 另一项, `/`, `\`), 引号或块注释没有闭合, 或文本在 `]` 之前结束. 这类输入 Gson 整体报错; 兜底只放弃这一个列表, 同一规则里写在前面且能读出的同名键或默认值生效, 不影响其他键.
- 位置: 列表键的查找与 P15.2 相同 (清洗后的名称, 列表键另含单数与 `List` 后缀, 通用词只认顶层), node / bun / agent 段内的列表照样剔除.
- 耗时: 列表仍由 `readStringList` 一遍读出, 每个字符只看一次; 设备上约 1 MB 输入的耗时见 P26.2.

剩余差异 (与 Gson 不同, 不算缺口; P9.3 / P15.3 / P26.3 更新):

- 优先级按模式顺序, 不按文件中的出现顺序. 同一字段的规范键与别名同时出现时, Gson 取文件中靠后的一个 (`FuzzyDeserializer` 的 `lastOrNull`), 兜底则后执行的模式覆盖先执行的, 规范键的模式排在最后, 所以总是取规范键. 这是兜底一贯的取舍 (注释 "优先"), P6.2 与 P8.2 新加的模式沿用.
- 不读取 `node`, `bun`, `agent` 三段 (兜底只还原关键信息).
- 不限位置的规则仍会读到非顶层位置的同名键: 未知段 (例如自定义的 `extra` 对象) 与 `launchConfig` / `build` 段里的 `name`, `main`, `type` 等; 结构之外 (注释里, 引号不配对之后) 用双引号写的键也照 P8 读取 (Q14, 保持现状). 单引号写的键 (P9.2 起) 与未加引号的键 (P15.2 起) 只在扫描器认作键的位置读取, 字符串内部的键都不读 (T27 / T76).
- 列表中的空项与 `null` 项跳过: Gson 宽松模式把 `[a, , b]` 的空项, 末尾多余的逗号 (`[a,]`) 与 `null` 项读作 null 元素, 兜底跳过它们, 读出的列表里没有 null 元素 (Q122).
- 不认 `=` 与 `=>` 分隔的键值: Gson 宽松模式把 `name = "x"` 与 `name => "x"` 当作 `name: "x"`, 兜底只认冒号 (Q78).
- 未加引号的 `null` 不算值: 字符串类型的键写 `name: null` 时兜底跳过它, Gson 把该字段设为 null; 只有同一字段写了多次且最后一次是 `null` 时结果不同 (Q79).

新差异登记为 Q12 (段名别名写为规范名), Q13 (转义不还原), Q14 (全文匹配命中非顶层位置), Q15 (单引号), 均按推荐项 "保持现状" 先行. P9.3: Q12 / Q13 / Q15 已由 P9 落实 (D13 / D14 / D15), 删去对应的三条, Q14 保持现状; 新登记 Q16 (用转义写的键名), Q17 (未加引号的键与值), 均按推荐项 "保持现状" 先行. P15.3: Q16 / Q17 已由 P15 落实 (D18 / D19), 删去对应的两条, Q14 一条按 T76 改写; 新登记 Q77 (未加引号的列表项), Q78 (`=` / `=>` 分隔), Q79 (未加引号的 `null`), 均按推荐项 "保持现状" 先行. P26.3: Q77 已由 P26 落实 (D27), 删去对应的一条; Q78 / Q79 维护者拍板保持现状, 两条保留; 新登记 Q122 (空项与 `null` 项跳过), 按推荐项 "跳过" 先行.

### B.7 设备结果 (P7)

P7 Q8 其余缺权限入口 (issues-q8, 2026-11-12). 构建: 隔离克隆 `E:/.cache/issues-q8` (共享区 HEAD 加 P7 的改动, 内容即 `b553889de0` 与 `83c9a1cfc8`) 的 debug 宿主与测试包. 宿主只信任官方签名的模板插件 (P5.1 "模板签名"), 所以两个模板都用官方证书重新签名: 修后模板是该克隆的 `:plugins:apk-builder-template` (修后 Runtime Kit), 修前模板是 `E:/.cache/issues-host-apks/baseline/template.apk` (基线 `4b80cba7ed` 的 Runtime Kit). 设备: 临时 AVD `issues_q8_api35` (API 35, x86_64) 与 XQ-AT72 (API 31). 驱动: `tools/issue594/q8_capture_check.py` (打包, 核对清单, 安装并启动截图应用, 等维护者点授权), `device_common.py instrument`, `issue594_fgs_check.py`.

截图打包应用 (P7.4):

| 场景 | 设备 | 模板 | 打包应用清单 | 结果 | 判定 |
| --- | --- | --- | --- | --- | --- |
| 修前: 去掉 `FOREGROUND_SERVICE_MEDIA_PROJECTION` (`capture`) | AVD API 35 | 修前 | 12 项 (APK 37493022 字节) | 授权对话框 3.9 s 后弹出; 维护者点 "开始" 后系统拒绝 mediaProjection 类型的前台服务 (`am_foreground_service_denied`), images.requestScreenCapture 抛出系统的 `SecurityException` ("Starting FGS with type mediaProjection ... requires permissions: all of the permissions ..."); 无截图服务, 脚本与进程存活 (约 14 s 后由驱动结束), 崩溃缓冲区无 FATAL; 不崩溃 | 修前现象已实测 (驱动当时按旧预期 `crash` 报 FAIL, 预期已改为 `unfixed`, `b6375798c4`) |
| 修后: 同上 | AVD API 35 | 修后 | 12 项 (APK 37677341 字节) | 不弹授权; images.requestScreenCapture 在 64 ms 内抛出 `SecurityException` ("Screen capture foreground service not started: the manifest of this app does not request android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION. ..."); 12096 ms 后脚本仍在运行, 无截图服务, 进程存活, 崩溃缓冲区无该应用的 FATAL | PASS |
| 权限齐全 (`capturefull`) | AVD API 35 | 修后 | 13 项 (APK 37677342 字节) | 授权对话框 3.3 s 后弹出; 维护者点 "开始" 后 images.requestScreenCapture 返回 true, 截图 1080x2400; 脚本与进程存活, 崩溃缓冲区无 FATAL | PASS |
| 权限齐全 (`capturefull`) | XQ-AT72 API 31 | 修后 | 13 项 (APK 37656875 字节) | 第一次手机停在凭据锁屏, 授权对话框没有弹出 (4 项 FAIL 均因此), 进程存活, 无 FATAL; 解锁后重跑: 授权对话框 2.1 s 后弹出, 维护者点 "开始" 后 images.requestScreenCapture 返回 true, 截图 1096x2560, 脚本与进程存活, 崩溃缓冲区无 FATAL | PASS (重跑) |

开机运行打包应用 (P7.3, `boot`: runOnBoot 为 true, 用户清单 12 项不含 `RECEIVE_BOOT_COMPLETED`): AVD (APK 37677343 字节) 与 XQ-AT72 (APK 37656878 字节) 打出的清单都是 13 项, 含该权限, 用户权限 12 / 12 保留, PASS.

`ForegroundServiceEntryPermissionDeviceTest` (清单覆盖, 每个缺权限用例在调用后与等过 12 s 后各核对一次):

| 用例 | AVD API 35 | XQ-AT72 API 31 |
| --- | --- | --- |
| 去掉全部 `FOREGROUND_SERVICE*` | Python 缺 `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`; 网页媒体缺 `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CAMERA`, `FOREGROUND_SERVICE_MICROPHONE`; 录音缺 `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`; 截图缺 `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION`; 无登记, 无服务, 无授权界面, 进程存活 | 四个入口都只缺 `FOREGROUND_SERVICE` (API 34 以下没有类型权限); 其余同左 |
| 只缺类型权限 | 网页媒体缺 `FOREGROUND_SERVICE_CAMERA`, `FOREGROUND_SERVICE_MICROPHONE` (只录相机时只缺前者); 录音缺 `FOREGROUND_SERVICE_MICROPHONE`; 截图缺 `FOREGROUND_SERVICE_MEDIA_PROJECTION`; Python 不缺 (`FOREGROUND_SERVICE_SPECIAL_USE` 保留) | 跳过 (API 34 起才有类型权限) |
| 权限齐全 | 四类入口检查放行; Python 服务进入前台, `close()` 后退出 | 同左 |
| "开机时" 开关 | 缺 `RECEIVE_BOOT_COMPLETED` 时停用并显示说明, 有该权限时可用 | 同左 |
| 合计 | 4 / 4 (第一次 2 例失败: 测试 APK 的夹具 Activity 在测试进程, ActivityScenario 拒绝启动; 改用宿主进程的 `SettingsActivity` 后通过, `83c9a1cfc8`) | 3 通过, 1 跳过 |

回归 (同一修后构建):

| 测试 | AVD API 35 | XQ-AT72 API 31 |
| --- | --- | --- |
| `Issue594ForegroundServiceProducerDeviceTest` | 0 通过 1 跳过 (生产者未传参) | 同左 |
| `Issue594RequiredPermissionsDeviceTest` | 2 / 2 | 2 / 2 (解锁后重跑; 之前手机停在凭据锁屏时 `buildScreenLocksForegroundServicePermissions` 两次都在 `ActivityScenario.close()` 超时, Activity 停在 STOPPED 到不了 DESTROYED) |
| `RemoteProjectConfigCompatibilityTest` | 1 / 1 | 1 / 1 |
| `SharedStorageBuildConfigDeviceTest` | 3 / 3 | 3 / 3 |
| `ApkBuilderCompatibilityFacadeTest` | 1 / 1 | 1 / 1 |
| `AgentProjectCompatibilityTest` | 3 / 3 | 3 / 3 |
| `issue594_fgs_check.py` 修后场景 (自定义清单 4 项与默认清单 13 项各打包一次, 开关前台服务) | PASS: 自定义清单打出 6 项 (用户 4 + 前台服务 2), 默认 13 项; 两个应用都进入前台, 关闭后退出, 进程存活, 无 FATAL | PASS (同左) |

JVM (克隆): `ForegroundServicePermissionGuardTest` 9 / 9, `StaticReferenceGuardTest` 9 / 9. 摘要输出在调度会话共享笔记目录的 `issues-q8-evidence/`.

### B.8 #597 设备结果 (P10)

设备 XQ-AT72 (`QV710AF65F`, API 31), 隔离克隆 `E:/.cache/issues-remote` (宿主工作区 HEAD `5f20e663c0`) 构建的 debug 6640, "脚本结束后未回收时在控制台警告" 为开 (默认). `py -3.12 -I -u tools/issue597/protocol_run_check.py -s QV710AF65F --expect issue|fixed`: 经 `adb forward` 连服务端模式, 每例在脚本结束后 15 s 内统计 logcat 中点名该脚本的 `MemoryDiagnostics` 警告 (警告在结束 10 s 后的复查中发出, 一个 runtime 只报一次).

| 用例 | 修前 (2026-11-15 14:1x) | 修后 (14:3x) |
| --- | --- | --- |
| ok: `run` 单行脚本, 正常结束 | 1 条 (exit=normal) | 0 条 |
| error: `run` 抛 ReferenceError 的脚本 | 1 条 (exit=error) | 0 条 |
| stop: `run` 保活脚本, 运行中 `stop` 同一 id | 0 条, exit 处理器报告结束 | 0 条, 同左 |
| distinct: 5 个不同 id 依次 `run` 单行脚本 | 5 条 (5 个脚本各 1 条) | 0 条 |
| same-id: 同一 id 两次 `run` 保活脚本, 再 `stop` | 0 条; `stop` 结束第二个, 第一个继续运行, `stopAll` 结束第一个 | 0 条, 行为同左 |
| rerun: 保活脚本, `rerun` 同一 id, 再 `stop` | 0 条; `rerun` 结束旧的并启动新的, `stop` 结束新的 | 0 条, 行为同左 |
| script-run: 同一单行脚本推到 `/sdcard/Download`, v2 `script.run` | 0 条 (对照) | 0 条 |

修前判读: 警告只出现在脚本自己结束且之后没有同一 id 的 `run` / `stop` 的用例上 (ok, error, distinct), 与 1.7 的 "表里的条目只在 `put` 覆盖或 `stop` 时离开" 一致; `stop` 与 `rerun` 先把条目移出再停, same-id 的第一个条目被第二次 `run` 覆盖, 所以都不报. `script.run` 走同一个 `ScriptEngineService.onFinish` 而不报, 排除了 issue 正文的归因.

内存门禁 S17 (`py -3.12 -I -u tools/memory/run_gate.py -s QV710AF65F --scenarios S17 --label issue597-before|after`, 每个模式预热 2 次 + 计数 20 次, 证据 `docs/memory/evidence/gate-XQ-AT72-6640-issue597-before-20261115.md` 与 `-after-20261115.md`):

| 场景 | 修前 | 修后 |
| --- | --- | --- |
| S17 N (每次新 id 的 `run`, 脚本自行结束) | FAIL: 残留 20 / 20, Java 堆 +8.03 MB; 22 个 runtime 的最短强引用链 `AutoJs.instance -> AutoJs.devPluginService$delegate -> SynchronizedLazyImpl._value -> DevPluginService.responseHandler -> DevPluginResponseHandler.mScriptExecutions -> HashMap[] -> LoopedBasedJavaScriptExecution.mScriptEngine -> LoopBasedJavaScriptEngine.mRuntime -> ScriptRuntime` | PASS: 残留 0 / 20, Java 堆 +0.06 MB |
| S17 F (同一 id 的 `stop` 结束) | PASS: 残留 0 / 20 | PASS: 残留 0 / 20 |
| S1 N / F (回归, 确认运行器改动不影响普通场景) | - | PASS / PASS: 残留 0 / 20 |

门禁的强引用链就是 1.7 所说的那张表, 根因由此确认. JVM (克隆): `RemoteScriptExecutionsTest` 5 / 5, `StaticReferenceGuardTest` 9 / 9, `pluginclient` 包其余 4 个测试类 31 / 31.

### B.9 #600 设备结果 (P11)

设备 XQ-AT72 (`QV710AF65F`, API 31), 隔离克隆构建的 debug 6640 (此时只含 P10 的修复, 与 #600 有关的代码同修前), "局域网发现" 为开. 电脑 (有线网卡 192.168.3.222, 与手机同一网段) 用 `tools/issue600/mdns_browse.py` 浏览 `_autojs6._tcp`. `py -3.12 -I -u tools/issue600/network_switch_check.py -s QV710AF65F --switch svc|manual`: 宿主脚本启动服务端并在 MainActivity 上打开 "服务端模式" 面板, 每轮读设备 Wi-Fi 地址, 宿主状态 (是否已注册, 宿主算出的地址), 面板窗口里 TextView 显示的 `<ip>:7347` 与 mDNS 的发现结果. 面板每秒刷新运行时长, uiautomator 等不到空闲窗口, 所以面板文本由宿主脚本在主线程读取.

| 换网方式 (修前, 2026-11-15) | 换网前 | 换网后 (10 s 后) |
| --- | --- | --- |
| `svc wifi disable` 5 s 后 `enable` (同一 Wi-Fi, 两轮) | 192.168.3.131; 已注册; mDNS 找到 .131:7347 | 地址仍为 .131; 已注册; mDNS 仍找到 .131:7347 |
| 维护者在手机上从 `..._5G` 切到 `..._2.4G` (14:4x) | 192.168.3.131; 面板 .131:7347; mDNS 找到 .131:7347 | 192.168.3.212; 已注册; 面板 .212:7347; mDNS 只找到 .212:7347 |

修前判读:
- 这台 Android 12 设备上, issue 说的两个现象都没有复现: 系统的 NSD (mdnsresponder) 在 Wi-Fi 换网后自己用新地址继续应答, 电脑端 10 s 内就只看到新地址; 面板从 6.8.0 起每秒刷新一次 (`ConnectionManagerDialog` 的定时刷新, b3b0aba22), 每次都重新计算地址, 所以面板也跟上了. 报告者的 Motorola (同为 Android 12) 上发现失效, 可能与厂商的 NSD 实现或电脑端缓存有关, 本地无法复现.
- 宿主侧确实缺的部分 (读码, 与设备结果不矛盾): (1) 没有任何网络变化监听, 发现服务是否跟上完全取决于系统的 NSD 实现; (2) 地址取 `NetworkUtils.getIpAddress()`, 即遍历网卡得到的第一个非回环 IPv4, 不看默认网络, Wi-Fi 与移动数据 (或 VPN, 热点) 同时在线时可能显示另一张网卡的地址, issue 也提到了 Wi-Fi 与移动数据之间的切换; (3) 抽屉 "服务端模式" 一行的副标题只随连接状态与连接数刷新 (`DrawerFragment.kt:408-427`), 切网后停在旧地址, 直到有连接变化.

修后 (2026-11-15 19:2x - 20:5x, 隔离克隆加 P10 / P11 的 debug 6640, 每次改动后重新安装; 下表为最终构建, md5 前缀 `d064bbeadfba`):

| 场景 (`network_switch_check.py --expect fixed`) | 结果 |
| --- | --- |
| `--switch svc --rounds 6 --off 8 --peer` | 第 1 / 3 / 5 轮手机自行换到另一个已保存的 Wi-Fi (.131 -> .212 -> .131 ...), 换网后电脑端只发现 1 个实例且为新地址, 面板, 抽屉与 `listeningAddress` 均为新地址, 每轮注销 1 次注册 1 次, 进程不变, 开发连接仍应答; 第 2 轮的 "换网前" 观测恰逢手机自行换网 (该轮注销 / 注册各 2 次), 观测混了两个网络而判失败, 之后工具改为观测期间地址变化即重测 |
| `--switch svc --rounds 4 --off 8 --peer` (改进后的工具) | 4 / 4 通过 (未触发重测): 第 3 轮手机自行换到另一个已保存的 Wi-Fi (.131 -> .212), 其余 3 轮重连到同一网络; 每轮注销 1 次注册 1 次, 进程不变, 换网后 1 个实例, 面板, 抽屉与 `listeningAddress` 均为当前地址, 开发连接仍应答 |
| `--switch flap --rounds 2 --peer` (3 秒内关开三次) | 2 / 2 通过, 每轮注销 1 次注册 1 次, 进程不变 |
| `--switch svc --lan off` | 通过: 换网前后都未注册, mDNS 无实例, 期间 0 次注销 / 注册; 结束时开关恢复为开并重新注册 |

修后判读:
- 换网后重新注册一次, 服务名不变 (logcat: `unregistered AutoJs6 XQ-AT72` 约 0.6 s 后 `registered as AutoJs6 XQ-AT72 on port 7347`); 连续切换合并为一次; Wi-Fi 关闭期间 (该机无 SIM, 无任何网络) 只发布 `0.0.0.0`, 不注册.
- 抽屉: 第一版在绑定时现算地址, 关着的抽屉 (被脚本运行页盖住的 MainActivity) 曾出现行内文本停在旧地址而抽屉项持有的副标题已是新地址, 之后某次刷新才跟上; 改为显示发布的地址 (T36), 工具改为打开抽屉后读, 之后各轮均一致. 关着时的行是否已重绑不影响用户 (打开抽屉才看得到).
- 中途修正: `setLanDiscoveryEnabled` 第一版只注册 / 注销不写设置, `--lan off` 因设置仍为开而在换网后重新注册 (判失败), 改为同时写入设置 (T37).
- 未覆盖: 只有移动数据 (测试设备都没有 SIM 卡, 由 `ServerNetworkFollowerTest` 覆盖); Android 13 及以上的 NSD 新实现 (未在 API 33 / 35 设备上换网); 维护者手动切换的一轮未做 (可选).

### B.10 #598 设备结果 (P12)

设备 bek749scrwv4wo8h (Redmi 22120RN86C, MIUI, Android 13, 720 x 1650), 2026-11-15 14:39 - 19:2x. XQ-AT72 当时由 issues-remote 占用. 宿主为本主题隔离克隆的 debug 6640 (与设备原装同版本号, 不降级); 原宿主, 测试包与模板插件 1.2.25 先备份, 用后 `device_common.py restore` 装回, md5 (`92f0eb09` / `ce520c9d` / `a7a71a07`) 一致.

| 项目 | 命令 | 结果 |
| --- | --- | --- |
| 往返 (含 u 组) | `issue596_roundtrip_check.py --expect fixed` | 321 / 321; u 组 99 / 99. 首轮 320 / 321, 唯一失败 `u-section-launch-null` 是测试构造输入的 Gson 没开 `serializeNulls`, `"launch": null` 在写入前就被丢掉, 修测试后通过 |
| 页面与打包 | `issue598_page_check.py --package` | 4 / 4: samplesReadLikeBefore, pageOffersCanonicalKeysOnlyForAliasKeys (别名 / 只含规范键 / 损坏三种项目), pageRewritesProjectJsonWithCanonicalKeys (截图 1-page, 2-menu, 3-dialog, 4-after), packagedAppsKeepLaunchConfig (3 个样例与设备项目各一对, 打包进 APK 的 launchConfig 相同) |
| 回归 | `device_common.py instrument` | RemoteProjectConfigCompatibilityTest 1, SharedStorageBuildConfigDeviceTest 3, ApkBuilderCompatibilityFacadeTest 1, AgentProjectCompatibilityTest 3, 全部通过 |

- 打包对比的模板插件: 模板发布目录的 `v1.2.26+autojs6-6.8.0` (官方签名) 被 6.8.1 宿主判为不可用, 打包返回状态 100; 改用克隆中 `:plugins:apk-builder-template:assembleRelease` 的产物 (versionCode 6640, 官方签名), 与 P5 的做法相同. 安装前先卸载设备上的模板 (版本号更高, 不能降级覆盖).
- 打包摘要 (3 个样例改前改后相同): launcherVisible true, logShortcutVisible false, logsVisible false, runOnBoot false, settingsShortcutVisible false, splashVisible true, requiresSharedStorage false, slug "Powered by AutoJs6"; 设备项目改用前后相同: splashVisible false, slug "Issue 598 slug", 其余同上.
- 对话框: 第一版三列表格在该设备上把列压窄, 键名在单词中间折断; 改为 `TableOrStacked` 后窄屏每键两行 (原键名, 再是 `-> 规范键名`), 反向别名两行都带值 (`hideLogs: true` / `-> logsVisible: false`).
- 性能参考 (往返驱动的 p 组, 与本阶段无关): 1 MB 文件的兜底读取中位数 478 - 1998 ms, Gson 26 - 72 ms.

### B.12 #575 局部引用实测 (P14)

环境: 只读 AVD (`-read-only -no-snapshot`, 关机即丢弃改动) AVD_API_24 (x86), AVD_API_25 (x86_64), AVD_API_27 (x86), AVD_API_35_16K (x86_64); NDK 28.2.13676358. 探针与驱动 (不入库) 保留在第二期共享笔记目录的 `issue-575-probe/` (T67). 修前 = 插件 v1.0.0 的 `libs/rapidocr/src/main/cpp`; 修后 = v3 HEAD `617d1c7` (v6 `e4bd546` 的 `OcrResultUtils.cpp` / `JniUtils.h` / `OcrResultUtils.h` 与之逐字节相同).

表上限 (`NewLocalRef` 填充到中止, 括号内为 logcat 原文):

| API | 上限 | 说明 |
| --- | --- | --- |
| 24 (7.0) | 512 | 填 500 正常, 510 中止 (`local reference table overflow (max=512)`, exit 134) |
| 25 (7.1) | 512 | 同上 |
| 27 (8.1) | 8388608 | 8388000 正常, 8400000 中止 (`max=8388608`) |
| 35 (15) | 33554432 | 33000000 正常, 40000000 中止 (`max=33554432`) |

修前转换代码 (每块 4 点):

| API | 结果 |
| --- | --- |
| 24 | 逐块增加: 35 块正常, 第 36 块中止 (`max=512`, exit 134) |
| 25 | 同上 |
| 27 | 逐块增加到 60 块正常; 1 / 35 / 36 / 100 / 1000 / 5000 块正常 |
| 35 | 逐块增加到 60 块正常; 100 / 5000 / 20000 块正常 |

修前修后一致 (结果全部字段的 FNV-1a 64): 1 块 `f8cac76a134d3883`, 35 块 `59f8c695a57f05ab`, 36 块 `64c0330a6512c9e0`, 100 块 `616f7d49ad2852d4`, 1000 块 `1cb2fa19ddefa88e`, 5000 块 `594b64f42478e9be`, 20000 块 `cdae8a14cf66cbf2`. 修前在每个能跑完的 API 上与修后相同; 修后在 API 24 / 25 / 27 / 35 上都相同, 20000 块都不溢出.

仓库自带测试 (`py -I tools/jni/run_jni_tests.py --serial <AVD> --sdk E:/.android/sdk --jdk E:/.java/jdk-21.0.12.1`, CheckJNI): v3 与 v6 在 API 24 (x86), 25 (x86_64), 35 (x86_64) 上都是 `PASS UTF-8 conversion; injected failure paths=6` 与 `PASS result conversion; injected failure paths=39`. 计数 [峰值, 残留, FindClass 次数, 操作数, 违规, 钉住数组]: 0 块 [7, 1, 4, 12, 0, 0], 1 块 [9, 1, 4, 25, 0, 0], 100 块 [9, 1, 4, 1362, 0, 0], 5000 块 [9, 1, 4, 67512, 0, 0]. 报告在各仓库 `build/reports/jni/<ABI>/api-N.log` (构建目录, 不入库).

端到端: AVD_API_24 只读实例装宿主 6.8.0 发布包 x86 (versionCode 6640, 宿主 `app/app/releases/autojs6-v6.8.0-x86-ed6b451c.apk`) 与两个插件的 1.0.6 发布包 x86 (v3 49, v6 56), 经 `RunIntentActivity` 运行脚本: 1200x2680 白底, 60 行 x 3 列 "Item NNN" (字号 30), `ocr.rapid.detect(image, {variant})`. v3 识别 180 / 180 块 (16.0 s), v6 180 / 180 块 (17.5 s), 全部有边界且文本匹配, logcat 无 `table overflow`, crash 缓冲区无记录. 按修前每块 14 个引用计, 180 块约 2520 个, 是 API 24 上限的 5 倍.

发布时间线: 插件 1.0.0 (2026-07-17, 修前, GitHub Release 与官方索引), 1.0.4 (未单独发布, 更新日志记录修复), 1.0.5 (2026-09-20, 首个含修复的公开版本, 官方索引 v3 30 / v6 32), 1.0.6 (2026-11-04, 索引 49 / 56). 宿主 6.8.0 (2026-11-03) 起不再内置 RapidOCR.

### B.17 #601 屏幕捕获入口摘要 (P19)

完整的文件:行与依据见 research-06, 行号是各 tag 里的行号; "无人操作" 的口径见 T86.

| 入口 | 版本 | 触发者 | 机制 | 系统上看得到 | 无人操作时能否反复 |
| --- | --- | --- | --- | --- | --- |
| MCP Server `screen_capture` / OCR / 当前屏幕找图 | v1.3.1 | 已配对的电脑端 MCP 客户端 | 先 `accessibility.screenshot`, UNAVAILABLE 时 `media_projection.requestScreenCapture` (`ScreenTools.kt:62-104`, `:98`) | 无障碍可用时没有; 回退时授权框, 同意后通知与录屏指示保持到 MCP 会话结束 | 能 (被拒 / 超时后无冷却 Q87, 常驻 Q88) |
| MCP `script_run` / `script_run_file` / `script_registered_run` | v1.3.1 | 同上 | 运行 Rhino 脚本, 脚本里的截图按下面 Rhino 两行 (`ToolCatalog.kt:470-480`) | 同 Rhino | 能 |
| 3-Stove Agent 截图工具 | v1.4.1 | 手机上用户发起的模型任务 | 只用 `accessibility.screenshot` (`catalog/ToolHandlers.kt:58`) | 没有 | 不弹框 |
| 3-Stove Agent 运行脚本 | v1.4.1 | 模型 | 同 Rhino (`service/BinderRunTools.kt:45-52`) | 同 Rhino | 能 (随任务) |
| 3-Slate Studio 内录音频 | v1.0.1 | 用户点 "内录" | `createScreenCaptureIntent` (`ui/record/RecordScreen.kt:178-186`) | 授权框, 录音通知 | 不能 |
| 3-Color Picker 取色 | v2.0.2 | 用户点按 | `PickerRequestActivity.kt:214-218` (exported=false) | 授权框 | 不能 |
| Rhino `requestScreenCapture()` | 宿主 v6.8.0 | 运行脚本者 (手动, VSCode run / rerun, 定时任务 / 事件触发, MCP, 3-Stove) | `runtime/api/Images.java:304`; 投影属于每次执行, 退出即释放 (`:162`, `:1158-1167`) | 授权框 (Android 14+ 每次), 通知与录屏指示 | 能 (每次运行一次) |
| Rhino `captureScreen()` 自动申请 | 宿主 v6.8.0 | 同上 | 后台线程没有捕获器时自动申请 (`runtime/api/modules/images/Images.kt:225-236`) | 同上 | 能 (循环吞异常时每轮都弹, 无节流, Q89) |
| Node.js / Bun 脚本 | v2.1.0 / v0.22.0 | 运行脚本者 | 只在显式 `requestScreenCapture` 时 (宿主 `engine/NodeBridgeProtocol.kt:2546`, `engine/BunHostCapabilityBroker.kt:345-372`); Node 的 `captureScreen` 不自动申请; `screen_recorder` 要求先有授权 | 授权框; 录屏时通知可停止 | 随脚本 |
| Python 脚本 | v0.5.5 | 运行脚本者 | 只用无障碍截图 (宿主 `core/plugin/python/PythonHostCapabilityBroker.kt:575`) | 没有 | 不弹框 |
| WebView `getDisplayMedia` | 宿主 v6.8.0 | 脚本界面里的网页 | 要求页面可见且有焦点 (`engine/RuntimeWebDisplayCapture.kt:67-76`) | 授权框 | 不能 |
| 抽屉 "投影媒体权限" | 宿主 v6.8.0 | 用户开启 (root / Shizuku / adb) | `appops set PROJECT_MEDIA allow` (`permission/MediaProjectionPermission.kt:9-18`) | 之后各入口不再弹授权框, 只剩通知与录屏指示 | 本身不触发, 但让触发者不可见 (Q90) |
| VSCode 扩展, Companion CLI, ImGui, 3-Stone AI, 3-Adapt A11y | v1.1.0 等 | - | 没有截图命令或调用 (ImGui 只有手动运行的示例脚本) | - | 不能 |

### B.18 MCP Server #3 模拟器复现矩阵 (P20)

环境见 T90, 拦截的近似方式见 T91. 6.8.0 与改动前的 master 两列由会话在 AVD 上手动核对 (2026-11-26). 6.8.1 一列是改动后的行为, 由单测 `McpServerSettingsLauncherTest` 与 `McpServerUiPolicyTest` 覆盖, 并于 2026-11-26 在 AVD 上用脚本核对 (P20.7, 5 项 PASS). "脚本" 一列是 `tools/mcp-server-issue3/drawer_hint_check.py` 的结果, 按改动后的预期判 PASS / FAIL; 6.8.0 的 disabled 补跑三次, 第一次 40 秒内没等到运行, 之后两次 PASS (P20.7). 模拟器界面是英文, 下表引用简体中文资源里的对应文字.

| 情形 | 操作 | 6.8.0 (6640) | 改动前的 master | 6.8.1 (6642, P20 后) | 脚本 (6.8.0 / 6.8.1) |
| --- | --- | --- | --- | --- | --- |
| 正常 | 全新安装后打开抽屉 "远程连接 > MCP 服务器" 的开关 | 运行, 副标题 `http://127.0.0.1:9637/mcp`; 插件从未启动过时先出现 "MCP Server 已安装, 但尚未被 Android 激活..." + "激活" | 同 6.8.0 | 同 6.8.0 | normal: PASS / PASS |
| 设置入口 | 长按抽屉标题; 插件中心 MCP Server 的设置入口 | 都打开宿主通用页 ("当前插件没有启动页", 即截图); 在插件中心把开关关掉再打开后才进 MCP Server 自己的设置页 | 同 6.8.0, 通用页多一行 "打开插件设置" | 打开 MCP Server 自己的设置页 | settings: FAIL (缺陷) / PASS |
| 插件中心关闭 | 插件中心关掉 MCP Server, 再开抽屉开关 | 对话框 "在 AutoJs6 中启用 MCP Server 插件并启动服务器?" + "启用插件", 点后运行 | 同 6.8.0 | 同 6.8.0 | disabled: PASS / PASS |
| 被强行停止 | `am force-stop` 插件后开抽屉开关 | 对话框 "MCP Server 已安装, 但尚未被 Android 激活..." + "激活", 点后运行 | 开关前副标题已显示 "需要激活" | 同 master | stopped: PASS / PASS |
| 关联启动拦截 (IFW) | IFW 规则拦截 MCP Server 的两个服务后开抽屉开关 | bindService 抛 SecurityException; 对话框 "无法连接到插件. 请在插件中心检查其状态后重试." + "插件中心", 关闭后副标题 "启动失败. 请打开设置检查端口."; 插件中心悄悄关掉 MCP Server, 列表没有标记; 在插件中心重新打开报 "插件启用失败" 与英文异常 "...Please make sure the plugin declares <uses-permission .../>" | 同 6.8.0 | 副标题 "连接被系统拦截", 对话框说明关联启动与后台运行并点名 vivo / ColorOS / Flyme, 带 "打开 "设置""; 插件中心的两处同 6.8.0 (Q93 / Q94) | blocked: FAIL (缺陷) / PASS |

其他失败原因 (P20.2):

| 原因 | 结论 | 依据 |
| --- | --- | --- |
| ABI 不符 | arm64-v8a 的宿主装到 x86_64 模拟器被系统拒装 (`INSTALL_FAILED_NO_MATCHING_ABIS`), 宿主无从提示; MCP Server 安装包含 4 种 ABI | AVD 实测 |
| 宿主过旧 | 抽屉的 MCP 开关 (7430e588a) 首次出现在 v6.8.0, 更早的已发布宿主没有; 6.7.0 也没有通用插件页. 本机只有 6.6.4 standalone arm64, 模拟器装不上, 只做分析 | tag 与源码 |
| 插件签名权限 | `org.autojs.permission.PLUGIN` 是 signature 级, 官方插件与宿主同证书, 安装即授予, 不是原因 | `dumpsys package` |
| 局域网权限 | 只在 Android 17 及以上要求, 不涉及 | 源码 |
| 插件中心关闭 / 被强行停止 | 宿主已有清楚的对话框, 点一次即可启动 (上表) | AVD 实测 |
| 自动唤醒 | `PluginAutoWake` 只处理 bindService 返回 false (`PluginBindRefusedException`, ColorOS), 需要宿主在前台或有悬浮窗权限; IFW 让 bindService 抛 SecurityException, 不在其范围 (Q95) | 源码 |

## 附录 C 待决事项

格式: `| 编号 | 问题与选项 (标出推荐项与是否已先行) | 影响条目 | 改选的返工量 | 状态 |`. 立项时的 Q1-Q5 已全部拍板 (附录 A); 子会话从 Q6 起登记新事项: 不阻塞的按推荐项先行并标明, 阻塞的停下来用选择题问维护者; 不自行采用默认值.

| 编号 | 问题与选项 | 影响条目 | 改选的返工量 | 状态 |
| --- | --- | --- | --- | --- |
| Q6 | 打包应用不读取 `useFeatures`: `inrt/launch/AssetsProjectLauncher.createMainScriptLaunch` 没有传 projectFeatures, 所以打包应用的脚本不能用 continuation, 而在 AutoJs6 内运行项目时可以 (issues-docs P3.1 发现). 选项: A 文档写明这是当前的限制, 另提宿主后续修复 (推荐, 已先行); B 文档写成设计如此; C 文档不提 | P3.2 (`api/projectConfig.md` 的 useFeatures 条目与常见问题) | 改选只需改页面里的一两句并重新生成; 选 A 后若要修复宿主, 另立条目 | 已决 (2026-11-12 15:27, 维护者选: 文档不变, 并修宿主; 非推荐项, 记为 D6, 由 P5 落实) |
| Q7 | 正则兜底 `ProjectConfig.tryReadCrucialData` 缺 10 个 `launchConfig` 别名的模式: 可见性 6 个 (`showLogs`, `displayLogs`, `showSplash`, `hideSplash`, `showLauncher`, `hideLauncher`, 其中 `hideSplash` / `hideLauncher` 为反向), `runOnBoot` 3 个 (`bootRun`, `bootAutoStart`, `autoStartOnBoot`), `slug` 1 个 (`splashText`). 只有 Gson 解析失败且 `JsonUtils.repairJson` 也修不好的 `project.json` 才走兜底, 这时用这些别名写的值被忽略, 取默认值 (issues-host P1.3 发现). 选项: A 登记为已知差异, 保持现状 (推荐, 已先行); B 补齐 10 个模式 (2 个反向别名按反向记录), 并把 P1.1 (b) 组扩到这些别名, 约 0.5 天 | P1.3 (只涉及读取; #596 的写回修复不受影响) | 改选 B 约 0.5 天, 只改 `ProjectConfig.java` 与往返测试, 不返工已完成条目 | 已决 (2026-11-12 15:27, 维护者选: B 补齐 10 个模式; 非推荐项, 记为 D7, 由 P6 落实) |
| Q8 | B.3 审计表中其余入口是否逐项处理 (D2). 选项: A 保持现状, 以审计表为记录 (推荐, 已先行, 未改代码; P2.2 之后打包应用总有前台服务 2 项, 风险最高的 Python 长时运行同为 `specialUse` 类型, 只剩旧宿主打包的应用会遇到); B 只给 `PythonLongRunningForegroundService` 补 T4 的两道防御 (启动前查清单, `startForeground` 包 try / catch), 约 0.5 天; C 处理审计表中标 "归入 Q8" 的 5 行 (截图, Node 网页媒体, Node 录音, Python 长时运行, 开机运行的提示), 约 2-3 天, 截图一行要与 screen-capture 主题协调 | P2.5 / B.3 | A -> B 约 0.5 天, A -> C 约 2-3 天; 都是新增条目, 不返工 P2 | 已决 (2026-11-12 15:27, 维护者选: 处理全部 5 个入口) |
| Q9 | 正则兜底不识别顶层 32 个别名中的 18 个 (`projectName`, `version`, `package`, `main` 的 7 个别名, `iconPath`, `signatureSchemes`, `signature`, `ignoredDirs`, `ignore`, `features`, `feature`, `featureList`; B.6). 只有 Gson 解析失败且 `JsonUtils.repairJson` 也修不好的 `project.json` 才走兜底, 这时用这些别名写的值被忽略, 取默认值 (name 为空时另取目录名). 选项: A 登记为已知差异, 保持现状 (推荐, 已先行; 文档页已写明 "这一还原只识别部分键"); B 补齐其中不与其他段键名重名的 13 个 (`projectName`, `main` 的 7 个, `iconPath`, `signatureSchemes`, `ignoredDirs`, `features`, `featureList`), 往返测试加一组, 约 0.5 天; C 补齐全部 18 个, 其中 `version`, `package`, `signature`, `ignore`, `feature` 是通用词, 要与 Q11 一起按段限定, 约 1 天 | P6.3 / B.6 | A -> B 约 0.5 天, A -> C 约 1 天; 只改 `ProjectConfig.java` 与往返测试, 不返工 P6 | 已决 (2026-11-12 17:40, 维护者选 C "补齐全部 18 个"; 非推荐项, 记为 D9, 由 P8 落实) |
| Q10 | 正则兜底不识别 `build` 段的规范键 `id`, `number`, `time` (只识别 `buildId` / `build_id` 等), 而打包后写回的 `project.json` 用的正是规范键 (B.6). 所以打包过的项目在 `project.json` 损坏到无法修复时, 兜底还原不出打包信息, 按未打包过处理. 选项: A 保持现状 (推荐, 已先行; 修正文件后恢复); B 加只在 `build` 对象内匹配的模式 (`agent` 段也有 `id`, 不能用全局模式), 约 0.5 天 | P6.3 / B.6 | A -> B 约 0.5 天, 只改 `ProjectConfig.java` 与测试 | 已决 (2026-11-12 17:40, 维护者选 B "加 build 段内匹配"; 非推荐项, 记为 D10, 由 P8 落实) |
| Q11 | 正则兜底不区分段: 在整段文本里按键名找, 同名键取文本中最后一处. 例如 `node.permissions` (Node.js 运行时的权限) 写在顶层 `permissions` 之后时, 兜底把它当成打包应用的权限清单 (B.6). 选项: A 保持现状 (推荐, 已先行; 只有既有 `node` 段写了 `permissions`, 又损坏到无法修复的文件才会遇到); B 匹配前先剔除 `node`, `bun`, `agent` 三段的文本 (按括号配对), 往返测试加反例, 约 0.5 天 | P6.3 / B.6 | A -> B 约 0.5 天, 只改 `ProjectConfig.java` 与测试 | 已决 (2026-11-12 17:40, 维护者选 B "先剔除三段再匹配"; 非推荐项, 记为 D11, 由 P8 落实) |
| Q12 | 正则兜底不记录段名别名: 用 `launch` / `buildInfo` 写的段, 兜底读取后保存时写为 `launchConfig` / `build`, 而 Gson 路径保留原写法 (6.7.0 起, 见文档 "保存时的行为"). 只有损坏到无法修复且用段名别名的 `project.json` 会遇到 (B.6). 选项: A 保持现状 (推荐, 已先行; 文档 "键名与读取规则" 已写明); B 扫描器记录顶层段名的原写法, 兜底时交给原键名记录, 往返测试加 2 例, 约 0.25 天 | P8.3 / B.6 | A -> B 约 0.25 天, 只改 `ProjectConfig.java`, 扫描器与测试, 文档删去一条子条目 | 已决 (2026-11-13 08:10, 维护者选: B 扫描器记录段名原写法; 非推荐项, 记为 D13, 由 P9 落实) |
| Q13 | 正则兜底不还原字符串中的转义: 反斜杠转义 (例如 `\"`) 与 Unicode 转义原样保留, 例如 name 写作 `"a\"b"` 读成 `a\"b`, Gson 会还原. P8 之前的模式即如此 (B.6). 选项: A 保持现状 (推荐, 已先行; 文档已写明); B 兜底读出的字符串与列表项按 JSON 规则反转义, 往返测试加例, 约 0.25 天 | P8.3 / B.6 | A -> B 约 0.25 天, 改变所有字符串字段的兜底结果, 文档改一条子条目 | 已决 (2026-11-13 08:10, 维护者选: B 按 JSON 规则反转义; 非推荐项, 记为 D14, 由 P9 落实) |
| Q14 | 正则兜底的全文匹配仍会命中非顶层位置的同名键: 除 5 个通用词与 `build` 段规范键外, 其余模式在全文中匹配 (T21), 写在未知段 (例如自定义的 `extra` 对象), `launchConfig` / `build` 段或注释里的 `name`, `main`, `type`, `icon`, `permissions` 等会被读取, 同名键取文本中最后一处 (B.6). 选项: A 保持现状 (推荐, 已先行; T21 的理由: 损坏文件的括号层次不可靠, 全部按段限定会在少一个右括号时丢掉其后的顶层键; 文档已写明); B 只把注释换成空格后再匹配 (扫描器已识别注释), 约 0.25 天; C 顶层键全部只认顶层, 约 0.5 天, 代价是括号不配对时其后的顶层键读不到 | P8.2 / P8.3 / B.6 | A -> B 约 0.25 天, A -> C 约 0.5 天; 只改 `ProjectConfig.java`, 扫描器与测试, 文档改一条子条目 | 已决 (2026-11-13 08:10, 维护者选: A 保持现状; 推荐项, 已实施) |
| Q15 | 正则兜底只认双引号: 兜底的模式一向只匹配双引号写的键与值 (Gson 的宽松模式也接受单引号); P8 的扫描器同样不把单引号当作字符串, 单引号字符串里的括号会计入深度, 可能让其后的顶层键不再算作顶层 (只认顶层的 5 个通用词因此读不到), 或让三段提前结束 (B.6). 选项: A 保持现状 (推荐, 已先行; 单引号写的 `project.json` 在 Gson 宽松模式下通常能读, 很少走到兜底); B 扫描器把单引号也当作字符串 (含转义), 约 0.25 天; C 在 B 的基础上让兜底的模式也接受单引号写的键与值, 约 0.5 天 | P8.2 / B.6 | A -> B 约 0.25 天, A -> C 约 0.5 天; 只改扫描器, `ProjectConfig.java` 与测试 | 已决 (2026-11-13 08:10, 维护者选: C 扫描器与兜底模式都接受单引号; 非推荐项, 记为 D15, 由 P9 落实) |
| Q16 | 正则兜底不识别用转义写的键名: 键名按原文匹配 (T25), 例如 `"n\u0061me"` (Gson 解码为 `name`) 兜底读不到, 段名 `"l\u0061unch"` 也不被认作 `launch` 段 (T28). 只有损坏到无法修复且用转义写键名的 `project.json` 会遇到. 选项: A 保持现状 (推荐, 已先行; 键名几乎不会写成转义); B 扫描器为每个键记下反转义并清洗后的名称, 兜底改为按这个名称查找键, 不再用正则匹配键名, 约 0.5-1 天 | P9.2 / B.6 | A -> B 约 0.5-1 天, 只改 `ProjectConfig.java`, 扫描器与测试, 文档改一条子条目 | 已决 (2026-11-15, 维护者选 B, 记为 D18, 由 P15 落实: 宿主 `b84760a2f`) |
| Q17 | 正则兜底不读未加引号的键与字符串值: Gson 宽松模式接受 `name: abc` 这类未加引号的键与值, 兜底的模式只匹配加引号的键 (两种引号), 字符串值也须加引号 (数值与布尔值本来不要求引号, 不受影响); 未加引号的段名 (例如 `node: {...}`) 也不被剔除, 段内的同名键会被当成项目配置读取. 选项: A 保持现状 (推荐, 已先行; 未加引号的写法不是 JSON, 极少见); B 扫描器与模式也接受未加引号的键与值 (按 Gson 的字面量规则), 约 0.5-1 天 | P9.2 / B.6 | A -> B 约 0.5-1 天, 只改 `ProjectConfig.java`, 扫描器与测试, 文档改一条子条目 | 已决 (2026-11-15, 维护者选 B, 记为 D19, 由 P15 落实: 宿主 `b84760a2f`) |
| Q34 | #600 的网络回调随监听注册, "局域网发现" 开关关闭时不注销回调 (只刷新显示的地址, 不注册发现服务; T34), 与 P11.2 原文 "关闭开关时注销回调" 不同. 选项: A 保持现状, 回调随监听 (推荐, 已先行; 开关关闭期间抽屉与 `listeningAddress` 仍随换网刷新, 回调开销可忽略); B 开关关闭时也注销回调 (开关关闭期间抽屉停在旧地址, 回到 issue 的第 2 个现象; 面板仍每秒现算) | P11.2 | B 约 0.5 小时加复测 | 已决 A (2026-11-26 13:19, 维护者选: 保持现状, 推荐项, 已实施) |
| Q40 | "改用规范键名" 的入口形式 (D16 交由会话设计). 选项: A 项目配置页溢出菜单中的一项, 只在有别名键时显示, 确认对话框按段列出改名的键 (推荐, 已先行; T40); B 另在项目配置页顶部显示一行提示 (有别名键时), 点按打开同一对话框; C 打包页也提供同一入口 | P12.2 / P12.3 | A -> B 或 C 各约 0.5 天 (布局或打包页, 11 个目录的字符串, 页面测试与文档各改一处) | 已决 A (2026-11-26 13:19, 维护者选: 保持现状, 推荐项, 已实施) |
| Q20 | Python 长时运行一行的设备实测方式. 验收原要求用 "去掉对应权限的打包应用" 实测, 但打包应用不能运行 Python, 宿主清单又总有这 2 项 (1.5), 这一行在发布构建中碰不到缺权限. 选项: A 以 JVM 单测 + 宿主真实服务上的设备测试 (T10 的清单覆盖) 为准, 修前现象引用 B.3 的审读与 P2.4 探针 (推荐, 已先行); B 另外在隔离克隆中构建一个从清单去掉 `FOREGROUND_SERVICE_SPECIAL_USE` 的宿主 debug 包 (不提交), 在 API 35 临时 AVD 上做修前 (绕过检查的探针) 与修后对照 | P7.1 / P7.5 | A -> B 约 2-3 小时 (多一次构建与一轮设备运行), 不改代码 | 已决 (维护者 2026-11-12 16:06 在 issues-q8 的选择题, 17:40 在调度会话的选择题均选 A "保持现状", 推荐项, 已实施) |
| Q21 | 开机运行缺少 `RECEIVE_BOOT_COMPLETED` 的处理 (P7.3, B.3 第 8 行): 打包应用开启了 `launchConfig.runOnBoot`, 但自定义 `permissions` 不含该权限时, 开机不运行也没有提示. 选项: A 打包时 runOnBoot 为 true 就在打包请求里保留该权限 (同 T3, `project.json` 不改, 0 条字符串, 随宿主 APK 到达), 并在打包应用设置页清单缺该权限时停用 "开机时" 开关并说明原因 (1 条字符串 x 11 语言, 随模板插件的 Runtime Kit 到达), 约 3 小时 (推荐); B 只做打包时保留, 约 1 小时, 打包后在设置页打开开关的情况仍不生效也无提示; C 打包页弹窗确认 ("加上并打包 / 仍然打包 / 取消"), 约 3 条字符串 x 11 语言, 约半天, 不自动改清单, 设置页打开开关的情况仍无提示 | P7.3 | A -> B 删去设置页提示与 1 条字符串, 约 0.5 小时; A -> C 约半天 | 已决 (2026-11-12 16:06, 维护者选 A, 推荐项; 记为 D12, 由 P7.3 落实) |
| Q46 | #574 打包应用 targetSdk: 6.8.0 已从 29 升到 37 (P13.2). 选项: A 回复说明并关闭, 不改代码 (推荐, 未先行; 0 工作量); B 另做打包页 "目标 SDK" 选项, 允许 29 - 37 (不推荐: 6.8.0 起运行时代码只按 37 验证, Google Play 要求新应用 35 以上), 约 2 - 3 天加设备矩阵 | P13.2 | A -> B 是新增条目 | 已决 A (2026-11-26 13:27, 回复说明并关闭, 不改代码, 推荐项; 草稿见 P18.6) |
| Q47 | #581 是否补防回归用例: 6.7.0 在对象选择器的 `java.lang.Integer` 标量与 `[Double]` 列表上出错, 现有 `SelectorMapParserTest` 只覆盖 `Double` 标量与字符串列表 (P13.1). 选项: A 补 `Integer` / `Long` 标量与 `[Integer]` / `[Double]` 列表的整数属性用例, 只加测试, 约 0.25 天 (推荐, 未先行); B 不改, 只回复 | P13.1 | B -> A 随时可补 | 已决 A (2026-11-26 13:19, 推荐项; P18.5 落实: 宿主 `92d6163ec`, `SelectorMapParserTest` 10 例通过) |
| Q48 | #568 回复前是否在 ColorOS 上实测打包时的唤醒重试 (`RemoteApkBuildRequestPreparer.tryWakePluginServices`): AVD 不拒绝绑定, 这条路径只有代码依据; 运行时唤醒已有 ColorOS 实测 (P13.3). 选项: A 直接回复 (推荐, 未先行; 0 工作量); B 先在 OnePlus 63751f63 上用设备现有宿主 + PP-OCRv3 2.1.0 + OpenCV 1.1.5, `am force-stop` 插件后打包一次, 约 1 小时, 要与其他会话协调设备 | P13.3 | A -> B 回复后也可补测 | 已决 A (2026-11-26 13:25, 直接回复, 不实测, 推荐项; 草稿措辞不写成 ColorOS 实测, 见 P18.6) |
| Q49 | #592 是否在文档站加说明: 第三方启动管理 / 冻结工具 (Shizuku Next "禁止启动", 绿色守护, 冰箱, 小黑屋等) 让前台服务 10 s 内未调用 `startForeground`, 系统抛 `ForegroundServiceDidNotStartInTimeException`, 应用层拦不住 (P13.5). 选项: A `api/qa.md` 加一条原因与处理 (加入例外), 文档站 changelog 10 种语言, 同步离线文档插件, 约 1 小时 (推荐, 未先行); B 只回复并关闭 | P13.5 | B -> A 随时可补 | 已决 A (2026-11-26 13:25, 推荐项; P18.4 落实: 文档站 `06928e55` / `112eedcc` / `9379083f`, 离线文档插件 `69d9a92`) |
| Q50 | #580 / #422 的关闭方式 (P13.4). 选项: A #422 回复结论后关闭; #580 追问并提示 6.8.0 的 `const` 修复, 14 天无回复按 #422 的重复关闭 (推荐, 未先行); B 两条现在都关闭, #580 标为 #422 的重复 | P13.4 | 只影响回复措辞 | 已决 A (2026-11-26 13:27, 推荐项; 草稿见 P18.6) |
| Q51 | 文档站 #14 (运行一段时间后被关闭, 信息不足, 属宿主问题) (P13.5). 选项: A 回复追问与排查建议, 请其到宿主仓库提 issue, 14 天无回复关闭 (推荐, 未先行); B 维护者先 `gh issue transfer` 到宿主仓库再回复 | P13.5 | 只影响回复与 issue 位置 | 已决 A (2026-11-26 13:27, 推荐项, 不转移 issue; 草稿见 P18.6) |
| Q60 | #575 已在插件 1.0.4 修复并随 1.0.5 公开 (T65), 卡片原定的 "修复两个仓库 + 各备一个补丁版本" 还做不做. 选项: A 保持现状: 不改代码不出版本, issue 用回复草稿说明修复所在版本 (推荐, 已先行) / B 不出版本, 但把本期 API 24 的溢出复现 (修前第 36 块中止) 并入两个仓库 `tools/jni` 的 baseline 模式 (现只许 Android 8+; 改为在 Android 7.x 上期望中止并核对 `max=512`), 只本地提交 / C 仍各出一个补丁版本 1.0.7 (无代码改动, 只为在 changelog 再写一次 #575) | P14.2 / P14.4 | B 约 40 行 x 2 仓库 + API 24 复跑, 约 0.5 小时; C 版本号, 10 语言 changelog, 生成与发布流程约 1 小时, 另需维护者发布 | 已决 A (2026-11-26 13:27, 维护者选: 保持现状, 不改代码不出版本, 推荐项, 已实施; 草稿见 P18.6) |
| Q61 | 非 OCR 的 10 个带自写 JNI 代码的插件 (ImGui, Image-Quantization, Lua-Runtime, MediaInfo, NodeJs-Runtime (4 个文件), QuickJS-Runtime, R8-Compiler, Three-Hanzi-CC, TypeScript-Engine, Yolo-NCNN) 是否做同类审计. 粗扫 "循环体内直接创建局部引用且无释放" 为 0 处, 但粗扫看不到经辅助函数间接创建的情况 (修前的 Rapid 代码用同一粗扫也是 0 处), 结论要逐个读码. 选项: A 另发一张只读审计卡, 格式同 P14.3, 有问题再出题 (推荐, 未先行: 需调度会话发卡) / B 不做 | 新卡片 (P21) | A 约 1 个只读会话 | 已决 A (2026-11-26 13:19, 推荐项); P21 已完成: 15 个文件全部无问题, 不修 (T95) |
| Q65 | 3-Stone AI 服务上的请求头做成什么形态 (P16, research-03 (a)). 选项: A 有序列表, 每条选 固定值 / 保密值 / 每个对话自动生成, 每个服务最多 16 条 (推荐, 未先行); B issue 原案: 名称到值的映射 (只有固定值), 另把 OpenCode 会话头做成内置特例; C 一个多行文本框, 每行 `名称: 值`, 用占位符表示自动生成 | 3-stone 新一期的数据模型, codec, 界面, 导入导出 | 实现前改选无返工; 实现后 A 改 B 约 0.5 天, 改 C 约 1 天 | 暂缓, 留到 3-stone 新一期立项时问 (已登记到 3-stone 看板) |
| Q66 | 自定义头与插件自己发送的头同名时怎么办 (research-03 (a)). 选项: A 一律不允许, 保存时报错并写明 "由插件发送", 名单约 20 个 (含 Authorization, x-api-key, x-goog-api-key, Content-Type, User-Agent, anthropic-version / anthropic-beta) (推荐, 未先行); B 同 A, 但允许改 User-Agent, anthropic-beta 与插件的值合并; C 自定义的覆盖内置的 (现有 fixedHeaders 的行为) | 校验, 导入, 测试 | 约 0.2 - 0.3 天 | 暂缓, 留到 3-stone 新一期立项时问 (已登记到 3-stone 看板) |
| Q67 | 请求头的值要不要按密钥对待 (research-03 (b)). 选项: A 每条可选 "保密" (名称含 auth / key / token / secret 时默认选中): 保密值加密存储, 只显示 "已设置", 错误详情脱敏, 导出不带值, 导入后重填; 固定值明文并随导出带出 (推荐, 未先行); B 所有值都按密钥 (全部加密, 全部不导出); C 所有值都按普通配置 (明文, 随导出带出) | 存储, 导入导出, 复制, 脱敏, 界面 | A 改 B 约 0.3 天; 改 C 约 0.5 天 | 暂缓, 留到 3-stone 新一期立项时问 (已登记到 3-stone 看板) |
| Q68 | 每个对话的会话号怎么来 (research-03 (c)). 选项: A 通用的 "每个对话自动生成" 取值方式, 按聊天对话 ID 派生 (压缩, 重启, 后端重建后不变), 另给 OpenCode Go 预设 (推荐, 未先行); B issue 原案: 每次新建后端会话时随机生成 (上下文压缩 / 重启后会换号); C 只对 OpenCode Go 特例: Base URL 主机为 opencode.ai 时自动带上, 不开放通用方式; D 不做, 用户手填固定值 (所有对话共用一个号) | 会话贯通 (聊天, 摘要检查点, 脚本, 连接测试), 界面 | A 改 B 少约 1 天; 改 C 约 0.3 天; 改 D 少约 1.2 天 | 暂缓, 留到 3-stone 新一期立项时问 (已登记到 3-stone 看板) |
| Q69 | 同一对话里换成同一服务的另一个模型时会话号变不变 (research-03 (c)). 选项: A 不变, 按 服务 + 对话 派生, 与 OpenCode 自己的客户端一致 (推荐, 未先行); B 换新值, 按 服务 + 对话 + 模型 派生 (issue 原案) | T73 的派生公式 | 几乎为零 | 暂缓, 留到 3-stone 新一期立项时问 (已登记到 3-stone 看板) |
| Q70 | 哪些协议可以配请求头 (research-03 (d)). 选项: A 三种协议与全部 6 个提供方 (OpenCode Go 的 Anthropic / Google 端点同样要这个头) (推荐, 未先行); B 只 OpenAI 兼容协议 (openai, deepseek, openrouter, 兼容 OpenAI); C 只 "兼容 OpenAI" 一个提供方 | 冲突名单, 测试, 编辑页是否显示该行 | A 改 B / C 少约 0.3 天; 以后再放开约 0.5 天 | 暂缓, 留到 3-stone 新一期立项时问 (已登记到 3-stone 看板) |
| Q71 | 界面放在哪里 (research-03 (e)). 选项: A 服务详情页 "连接" 段加一行 "请求头" (摘要写出条数与取值方式), 点开进二级页, 键值对齐成块, 添加 / 编辑用居中对话框, 常用预设折叠 (推荐, 未先行); B 详情页内默认折叠的 "高级" 区, 展开后直接列出与添加; C 多行文本框 (随 Q65 C) | 界面, 字符串约 30 条, 标题唯一性检查, 仪器测试 | A 改 B 约 0.3 天 | 暂缓, 留到 3-stone 新一期立项时问 (已登记到 3-stone 看板) |
| Q72 | 脚本侧要不要开放 (research-03 (f)). 选项: A 不开放, 宿主协议不变, 请求头随服务配置自动生效 (推荐, 未先行); B 另立项: 宿主协议加调用方会话键, 让 3-Stove Agent 与脚本的多次请求共用会话号 (跨 5 个仓库, 约 3 - 4 天, 要新最低宿主); C 脚本可按请求传请求头 | 宿主, ai-provider-api, 文档站, 3-Stove Agent | A 改 B 为新增工作, 不返工 | 暂缓, 留到 3-stone 新一期立项时问 (已登记到 3-stone 看板) |
| Q73 | 版本与排期 (research-03 (g)). 选项: A 3-stone 新一期单独发 1.8.0 (约 5.5 - 6 天, 最低宿主不变) (推荐, 未先行); B 与 3-stone 下一期其他条目合并成一个 minor; C 1.7.1 补丁版 | 3-stone 新一期的范围与发布 | 只影响排期 | 暂缓, 留到 3-stone 新一期立项时问 (已登记到 3-stone 看板) |
| Q74 | OpenCode Go 怎样提示用户 (research-03 (c)). 选项: A Base URL 主机为 opencode.ai 且缺会话头时编辑页提示并给 "添加" 按钮, 收到 MissingSessionID 时错误说明给出同一入口, 对话框另有折叠的常用预设 (OpenCode Go, OpenRouter 署名, Helicone, Cloudflare) (推荐, 未先行); B 主机为 opencode.ai 时静默自动加上 (不显示条目); C 不识别, 只在预设里提供 | 编辑页, 错误说明, 字符串 | 约 0.2 - 0.3 天 | 暂缓, 留到 3-stone 新一期立项时问 (已登记到 3-stone 看板) |
| Q75 | 宿主 #601 "无故录制手机屏幕?" (haoshimin, 2026-11-24; 连接电脑开发脚本后, 没在用 app 时多次自动触发录制; 无版本, 设备, 日志) 的处理. 选项: A 回复草稿 + 只读梳理宿主, MCP Server, 3-Stove Agent, 3-Slate Studio 里所有申请截图 / 录屏授权的入口, 约 0.5 天, 无设备, 不改代码 (推荐); B 只回复索取信息, 约 0.1 天; C A + 文档站新增 "何时申请截图 / 录屏授权" 一节, 合计约 1 天 | P19 | A -> C 随时可补, 约 0.5 天 | 已决 A (2026-11-26 13:25, 推荐项; 调度会话登记, issues-601 落实为 P19) |
| Q76 | MCP Server 插件 #3 "部分手机无法正常使用 MCP" (Run-os, 2026-11-19; 魅族 20 与某种模拟器上宿主里的插件设置页只有通用项, 显示 "当前插件没有启动页"; 作者 11-25 自查魅族是系统屏蔽了关联启动) 的处理. 选项: A 回复草稿 + AVD 上用宿主 6.8.0 发布版与本地 6.8.1 + MCP Server 1.3.1 复现 + 关联启动提示加魅族 Flyme (strings 11 个目录), 约 0.5 - 1 天, 只用模拟器 (推荐); B 只回复索取信息; C issues 只写回复, 复现与提示交 plugin-center 主题 | P20 | 无 | 已决 A (2026-11-26 13:25, 推荐项; 调度会话登记, issues-mcp3 落实为 P20) |
| Q77 | 正则兜底不读未加引号的列表项: Gson 宽松模式接受 `assets: [a.js, b.js]`, 兜底的列表读取 (`readStringList`) 只接受双引号或单引号写的项, 列表里有未加引号的项时整个列表不读 (同名键的前一个列表或默认值生效). D19 只要求键与字符串值. 选项: A 保持现状 (推荐, 已先行; 列表项多是路径或权限名, 损坏到无法修复又不加引号的极少); B 列表项也按 T77 的字面量规则读取 (`null` 项与 Gson 一样跳过), 约 0.3 天 | P15.2 / B.6 | A -> B 约 0.3 天, 只改扫描器与测试, 文档改一句 | 已决 (2026-11-26 19:32, 维护者选: B, 非推荐项; 记为 D27, 由 P26 落实: 宿主 `285615b0d`) |
| Q78 | 正则兜底不认 `=` 与 `=>` 分隔的键值: Gson 宽松模式把 `name = "x"` 与 `name => "x"` 当作 `name: "x"`, 兜底只认冒号后的值 (成员之间用 `;` 分隔不受影响, 扫描器本来把 `;` 当作记号的结束). 选项: A 保持现状 (推荐, 已先行; 这不是 JSON 也不是常见的手误); B 扫描器把 `=` / `=>` 也当作键后的分隔符, 约 0.3 天 | P15.2 / B.6 | A -> B 约 0.3 天, 只改扫描器与测试, 文档改一句 | 已决 (2026-11-26 19:32, 维护者选: 保持现状, 推荐项, 已实施) |
| Q79 | 正则兜底把未加引号的 `null` 当作没有值: 字符串类型的键写 `name: null` 时兜底跳过它, 同名键的前一个值或默认值生效; Gson 把该字段设为 null (同一字段的多个写法中取靠后的一个, 见 B.6 第一条). 只有同一字段写了多次且最后一次是 `null` 时结果不同. 选项: A 保持现状 (推荐, 已先行; 与 P8 起加引号的值规则一致, 加引号的模式本来也不读 `null`); B 读到 `null` 时把字段清为默认值, 约 0.2 天 | P15.2 / B.6 | A -> B 约 0.2 天, 只改兜底与测试 | 已决 (2026-11-26 19:32, 维护者选: 保持现状, 推荐项, 已实施) |
| Q87 | MCP Server 截图回退到 MediaProjection 时, 被拒或超时后没有冷却, 电脑端客户端一重试手机上就再弹授权框 (P19.3, research-06 3.1). 选项: A 插件端在同一 MCP 会话内记住拒绝 / 超时, 60 秒内的 `screen_capture`, OCR 与当前屏幕找图不再申请, 直接返回 "用户拒绝了屏幕捕获, 可开启 AutoJs6 无障碍服务或稍后重试" (推荐, 未先行; 改 `ScreenTools.kt`, `OcrTools.kt`, `ImageInputs.kt` 与单测, 约 0.5 天, 不动宿主, 进 MCP Server 下一版本); B 不冷却, 只在拒绝 / 超时的错误里提示开启无障碍服务 (约 0.2 天); C 保持现状 | MCP Server 下一版本 (新条目) | 实现前改选无返工; 实现后 A 改 B 或 C 约 0.1 天 | 已决 (2026-11-26 19:15, 维护者选: A, 推荐项); 由 P24 落实 (插件 `7daba5e`) |
| Q88 | MCP 回退获得授权后, 投影与 "屏幕捕获器前台服务" 通知一直保持到 MCP 会话结束 (插件不调 `media_projection.stop`, P19.3, research-06 3.1). 选项: A 保持常驻 (之后的截图不再弹框), 在 MCP Server README 10 种语言与 `screen_capture` 工具说明里写明 "回退后投影保持到会话结束, 断开客户端, 关闭抽屉的 MCP 服务器开关或用通知的 '停止' 按钮 (宿主 6.8.1) 可以结束" (推荐, 未先行; 约 0.5 天, 进 MCP Server 下一版本); B 空闲一段时间 (例如 120 秒) 没有截图调用就由插件 `media_projection.stop` (约 0.5 天加单测; 代价: Android 14+ 下一次截图又要弹框, 可能让弹框更频繁); C 保持现状, 不改文档 | MCP Server 下一版本 (新条目) | 实现前改选无返工; 实现后 A 改 B 约 0.5 天 | 已决 (2026-11-26 19:15, 维护者选: A, 推荐项); 由 P24 落实 (插件 `7daba5e`) |
| Q89 | 宿主 Rhino `captureScreen()` 在后台线程没有捕获器时自动申请, 被拒后不记录, 脚本循环调用并吞掉异常时每一轮都弹授权框, 没有节流 (P19.3, research-06 3.5); 6.8.1 的 P5.0 (会话中途结束时再申请一次) 与通知的 "停止" 按钮会让这种情况更容易出现. 选项: A 同一脚本执行内自动申请被拒或超时后, 本次执行的 `captureScreen()` 不再自动申请, 直接抛出说明原因的异常; 显式 `requestScreenCapture()` 不受影响 (推荐, 未先行; 宿主约 0.5 天加单测, 文档站 `api/image.md` 补一句, 宿主与文档站 changelog 各 10 种语言; 要与 screen-capture 主题的 P5.0 协调); B 不改行为, 自动申请被拒时在控制台打印警告 (约 0.2 天); C 保持现状 | 宿主 6.8.1 或之后 (新条目); 文档站 `api/image.md` | 实现前改选无返工; 实现后 A 改 C 约 0.2 天 | 已决 (2026-11-26 19:15, 维护者选: A, 推荐项; 记为 D22, 由 P23 落实: 宿主 `06b24338c`) |
| Q90 | 抽屉 "投影媒体权限" 开着时授权框不再弹出, 用户只看到录屏指示与 "屏幕捕获器前台服务" 通知, 看不出是哪个脚本, 插件或 MCP 客户端在捕获 (P19.3, research-06 3.10). 选项: A 通知正文写明当前的捕获者 (脚本名, MCP 客户端名或插件名; 6.8.1 共享会话有多个参与者时写 "等 N 个"), 宿主 11 个 values 目录同时写 (推荐, 未先行; 约 1 天, 要与 screen-capture 主题的通知改动协调); B 只在文档站截图说明里写明 "开启后不再弹框, 只有通知与录屏指示" (约 0.3 天, 文档站 changelog 10 种语言); C 保持现状 | 宿主 6.8.1 或之后 (新条目); screen-capture 主题的通知 | 实现前改选无返工; 实现后 A 改 B 约 0.2 天 | 已决 (2026-11-26 19:15, 维护者选: A, 推荐项; 记为 D23, 由 P23 落实: 宿主 `06b24338c`) |
| Q92 | 抽屉 "MCP 服务器" 在绑定被拒 (`PluginBindRefusedException`) 或被系统拦截 (因果链含 `SecurityException`) 时的提示 (P20.4, B.18). 选项: A 新状态 "连接被系统拦截" + 对话框说明需要放开关联启动与后台运行, 点名 vivo / ColorOS / Flyme, 带 "打开 "设置"" (应用信息页) (推荐, 已先行; 已完成: 两条字符串 11 个目录, changelog 10 种语言, 单测); B 不加新状态, 只在原 "无法连接到插件..." 对话框末尾追加一句关联启动说明 (约 0.3 天); C 撤回, 保持 6.8.0 的提示 | P20.4; 宿主 6.8.1 | 改 B 约 0.3 天 (字符串 11 个目录, changelog 10 种语言, 单测); 改 C 约 0.2 天 | 已按推荐项 A 先行, 待确认 (2026-11-26 issues-mcp3 登记) |
| Q93 | 插件中心启用官方插件时 bindService 抛 SecurityException, 错误信息是 `AidlPluginHost` 的英文通用文案 "Please make sure the plugin declares <uses-permission android:name=\"org.autojs.permission.PLUGIN\"/>...", 对与宿主同证书的官方插件是误导 (P20.1, B.18). 选项: A 按签名区分: 官方插件改为本地化提示 "可能被系统的关联启动 / 后台限制拦截" (同 Q92 的说法), 第三方插件保持原文 (推荐, 未先行; 约 0.5 天, `AidlPluginHost` 与插件中心, 字符串 11 个目录, changelog 10 种语言; 插件中心文件目前有其他会话未提交的改动, 要等其提交); B 所有插件都在原文后追加 "也可能被系统拦截" (约 0.3 天); C 保持现状 | 宿主 6.8.1 或之后 (新条目); 插件中心 | 实现前改选无返工; 实现后 A 改 B 约 0.2 天 | 已决 (2026-11-26 19:21, 维护者选: A, 推荐项; 记为 D24, 由 P25 落实: 宿主 `2089aec8c`) |
| Q94 | 抽屉启动 MCP 因绑定异常失败后, 插件中心把 MCP Server 的开关自动关掉 (暂停), 列表上没有任何标记, 用户不知道开关为何变了; 6.8.0 之后从设置入口只能到通用页 (6.8.1 通用页有 "打开插件设置" 一行) (P20.1, B.18). 选项: A 插件中心列表给被自动暂停的插件显示原因 (副标题, 点按看异常), 用户重新打开前一直显示 (推荐, 未先行; 约 1 天, 插件中心, 字符串 11 个目录, changelog 10 种语言); B 只在抽屉的失败对话框里加一句 "插件中心已暂时关闭该插件" (约 0.3 天); C 保持现状 | 宿主 6.8.1 或之后 (新条目); 插件中心 | 实现前改选无返工; 实现后 A 改 B 约 0.3 天 | 已决 (2026-11-26 19:21, 维护者选: A, 推荐项; 记为 D25, 由 P25 落实: 宿主 `2089aec8c`) |
| Q95 | `PluginAutoWake` 只在 bindService 返回 false 时唤醒插件再重绑, 绑定抛 SecurityException (IFW 拦截, 可能也是 Flyme 的做法) 时不重试 (P20.2, B.18). 选项: A 等 Q96 的作者信息再定, 现在不改 (推荐, 未先行; 无工作量): 唤醒只是把插件进程拉起, 对 IFW 一类按组件拦截的做法无效, 对 Flyme 是否有效未知; B 现在就对 SecurityException 也唤醒重绑一次, 仍失败再显示 Q92 的提示 (约 0.5 天, 只能在 AVD 上验证 "无效" 的一面); C 不做 | 宿主 (新条目); Q96 | 无 (A 不改代码); 先做 B 再撤回约 0.2 天 | 需拍板 (2026-11-26 issues-mcp3 登记) |
| Q96 | 魅族 Flyme 的实际行为未知: 拦截时 bindService 是抛 SecurityException 还是返回 false, "先打开插件自己的设置页" 能否让 Flyme 放行, Flyme 里有无对应的设置 (P20.6, T91). 选项: A 回复里索取信息 (Flyme 版本, 拦截时的界面, 相关设置的名称与截图), 作者答复后再定是否改代码 (推荐, 已先行: 回复草稿已写); B 维护者借或租魅族真机复现 (约 0.5 - 1 天加租机); C 不再跟进 | P20.6; Q95 | 无 | 已按推荐项 A 先行, 待确认 (2026-11-26 issues-mcp3 登记) |
| Q112 | D21 的说明按实际行为写 "断开客户端不结束投影" (投影由插件进程持有, 关抽屉 MCP 服务器开关, 插件进程结束或点通知的 "停止" 才结束; T113), 与 Q88 选项 A 原文 "保持到会话结束, 断开客户端 ... 可以结束" 不同. 选项: A 保持现状, 文档按实际行为写 (推荐, 已先行); B 插件在最后一个 MCP 会话关闭或过期时调用 `media_projection.stop`, 让原文成立 (约 0.5 天加单测; 代价: 客户端重连后 Android 14+ 再弹框, 与 D21 "保持常驻" 的取向相反) | P24.3; 插件 README 第 11 条与 `screen_capture` 工具说明 | A 改 B 约 0.5 天, 另改 README 10 种语言与工具说明各一句 | 已按推荐项 A 先行, 待确认 (2026-11-26 issues-mcp-capture 登记) |
| Q117 | P25 的 "打开 "设置"" 按钮 (启用失败对话框与暂停详情对话框, D24 / T116) 打开插件的应用信息页; P22 给抽屉加了 `IntentUtils.launchAppBackgroundSettings` (能打开 Flyme 手机管家的后台管理页时直接打开, 其他系统回落到应用信息页, Q102). 选项: A P25 的两个按钮也改用它, `hint_plugin_bind_blocked_by_system` 照抽屉文案补一句 Flyme 的路径 (11 个目录) (推荐, 未先行; 约 0.2 天, 与 Q118 同做时合并); B 保持应用信息页 (D24 原文). 注: 只按 D24 的范围 (SecurityException), Flyme 上走不到这两个按钮 (Flyme 拦截时不抛异常), A 的实际意义取决于 Q118 | P25.1 / P25.3; `PluginCenterFragment` 两处, 字符串 11 个目录 | 实现前改选无返工; 实现后 A 改 B 约 0.1 天 | 需拍板 (2026-11-26 issues-plugin-center 登记) |
| Q118 | D24 / D25 只把 bindService 抛 SecurityException (`BIND_SECURITY_EXCEPTION`) 当作被系统拦截; P22 的真机证据 (Flyme 8.1.9) 表明 Flyme 拦截时 bindService 返回 false (`PluginBindRefusedException`, `BIND_FAILED`; ColorOS 拒绝绑定进程未运行的插件时也是如此), 而抽屉的 `McpServerUiPolicy.bindBlocked` 两种都算. 所以在魅族上: 暂停原因显示 "已暂时关闭: 无法连接" 而不是 "连接被系统拦截", 启用失败对话框没有本地化提示, 按 `BIND_FAILED` 建议 "激活". 选项: A 官方插件在 `PluginAutoWake` 唤醒重绑后仍被拒绝的也视为被系统拦截: 原因行为 "连接被系统拦截", 启用失败对话框保留 "激活" 主按钮 (没有自动唤醒的官方插件激活常有效), 提示改为 "可先激活; 仍失败时 ..." 接本地化提示, 暂停详情对话框给 "打开 "设置"" (推荐, 未先行; 约 0.5 天, 字符串 11 个目录, 单测, 设备检查要魅族或 ColorOS 真机, 如 OnePlus 63751f63); B 同 A, 但启用失败对话框用 "打开 "设置"" 取代 "激活" (约 0.4 天; 代价: 不是默认启用的官方插件没有自动唤醒, 失去激活入口); C 保持现状 (D24 原文的范围) | P25.1 / P25.3; P25.6 的魅族检查 (A / B 时 D24 也能在魅族上验) | 实现前改选无返工 | 需拍板 (2026-11-26 issues-plugin-center 登记) |
| Q122 | 正则兜底跳过列表中的空项与 `null` 项 (P26.2): Gson 2.13 宽松模式把 `[a, , b]` 的空项, 末尾多余的逗号 (`[a,]`) 与 `null` 项都读作 null 元素; 兜底跳过它们, 读出的列表里没有 null 元素. Q77 B 的原文 "`null` 项与 Gson 一样跳过" 与 Gson 2.13 的实际行为不符 (Gson 保留 null 元素), 本条按原文的 "跳过" 实现, 空项与末尾逗号一并跳过. 选项: A 跳过 (推荐, 已先行; 与 Q77 B 的原文一致, 列表项是路径, 权限名等, null 元素没有对应的含义); B 与 Gson 一样保留 null 元素, 约 0.1 天 | P26.2 / B.6 / 文档站 "键名与读取规则" | A -> B 约 0.1 天, 只改扫描器与测试, 文档改一句 | 已按推荐项 A 先行, 待确认 (2026-11-26 issues-fallback2 登记) |

## 附录 D 文件地图

| 路径 | 作用 | 条目 |
| --- | --- | --- |
| `docs/issues/ROADMAP.md` | 本文 | 立项 |
| `app/src/main/java/org/autojs/autojs/project/FuzzyDeserializer.kt` | 读取别名, `OriginalJsonKeyAware` 接口 | P1.2 |
| `app/src/main/java/org/autojs/autojs/project/LaunchConfig.kt` | 反向别名定义, `applyOriginalJsonKeys` | P1.2 |
| `app/src/main/java/org/autojs/autojs/project/ProjectConfig.java` | 正则兜底解析, `toJson`, `DEFAULT_PERMISSIONS`; P8 起在剔除三段后的文本上匹配, 按段限定通用词与 `build` 段规范键; P9 起模式接受两种引号, 字符串值由扫描器读出并反转义, 记录段名原写法 | P1.2 / P2.2 / P6.2 / P8.2 / P9.2 |
| `app/src/main/java/org/autojs/autojs/project/BuildInfo.java` | `OriginalJsonKeyAware` 的实现者 (保持可编译) | P1.2 |
| `app/src/androidTest/java/org/autojs/autojs/apkbuilder/template/LaunchConfigReversedAliasRoundTripTest.kt` | 往返测试 (T2, 48 例; 改用 androidTest 的原因见 P1.1, 原计划的 `app/src/test/java/org/autojs/autojs/project/` 未用; P6 扩展 (b) 组并新增 (e) (f) 组) | P1.1 / P1.2 / P6.1 / P6.2 |
| `app/src/androidTest/java/org/autojs/autojs/apkbuilder/template/RemoteProjectConfigCloneReversedAliasTest.kt` | `cloneForRemoteRequest` 的反向别名测试 | P1.3 |
| `app/src/androidTest/java/org/autojs/autojs/apkbuilder/template/RemoteProjectConfigCompatibilityTest.kt` | 既有兼容测试 (未改) | P1.2 / P4.3 |
| `app/src/main/java/org/autojs/autojs/project/RuntimeRequiredPermissions.kt` | 打包应用始终保留的 2 项前台服务权限 (新增); runOnBoot 为 true 时另保留 `RECEIVE_BOOT_COMPLETED` (D12) | P2.2 / P2.3 / P7.3 |
| `app/src/main/java/org/autojs/autojs/apkbuilder/template/RemoteApkBuildRequestPreparer.kt` | 打包请求里补 2 项权限 (runOnBoot 为 true 时另补 `RECEIVE_BOOT_COMPLETED`), `cloneForRemoteRequest` | P1.3 / P2.2 / P7.3 |
| `app/src/androidTest/java/org/autojs/autojs/apkbuilder/template/Issue594RequiredPermissionsDeviceTest.kt` | 打包请求的权限集合与打包页锁定的设备测试 | P2.2 / P2.3 |
| `app/src/androidTest/java/org/autojs/autojs/apkbuilder/template/Issue594ForegroundServiceProducerDeviceTest.kt` | 按需生产者: 用真实模板插件打出 custom / default 两个包 | P2.1 / P2.5 |
| `plugins/apk-builder-template/src/main/java/org/autojs/plugin/apkbuilder/template/impl/RemoteApkManifestEditor.java` | 清单权限裁剪 (T3 的第二处, 核对后未改) | P2.2 |
| `app/src/main/java/org/autojs/autojs/ui/project/BuildActivity.java` | 打包页权限复选框 | P2.3 |
| `app/src/main/res/values*/strings.xml` (11 个目录) | 锁定原因与缺权限提示; 打包应用 "开机时" 开关缺权限的说明 `summary_run_on_boot_missing_permission` | P2.3 / P2.4 / P7.3 |
| `app/src/main/java/org/autojs/autojs/service/ForegroundService.kt` | 启动前检查 (P7 起经 `ForegroundServiceManifest` 读清单) | P2.4 / P7.1 |
| `app/src/main/java/org/autojs/autojs/service/ForegroundServicePermissionGuard.kt` | 清单检查与只提示一次 (新增) | P2.4 |
| `app/src/test/java/org/autojs/autojs/service/ForegroundServicePermissionGuardTest.kt` | 上一行的 JVM 单测 (新增; P7 加按类型的所需权限, 失败原因文本与 runOnBoot 保留) | P2.4 / P7.1 / P7.3 |
| `app/src/main/java/org/autojs/autojs/external/foreground/AppForegroundService.kt` | `startForeground` 的 try / catch | P2.4 |
| `app/src/main/java/org/autojs/autojs/theme/preference/ThemeColorServiceSwitchPreference.kt` | 开关基类: `start()` 成功才打开 | P2.4 |
| `app/src/main/java/org/autojs/autojs/inrt/theme/preference/ForegroundServiceSwitchPreference.kt` | 打包应用的开关 (未改, 行为随基类) | P2.4 |
| `tools/issue594/device_common.py` | 设备脚本公共部分: 备份原包 (带 md5) 与 `restore` 装回, 启用模板插件, `instrument` 跑回归测试类 | P1.1 / P2.1 / P4.3 |
| `tools/issue594/issue596_roundtrip_check.py` | #596 往返测试的驱动与修前修后比对; P6 加 `--expect p6-red`, `--save-evidence` 与 `--compare`; P8 加 g / h / i / p 四组, `--expect p8-red` 与性能组的耗时; P9 加 j / k / l / m 四组与 `--expect p9-red` | P1.1 / P1.2 / P6.1 / P6.2 / P8.1 / P8.2 / P9.1 |
| `tools/issue594/issue594_fgs_check.py` | #594 打包, 安装, 开关前台服务与判定 | P2.1 / P2.4 / P2.5 |
| `.changelog/lang_*.json` (10 个) 与生成文件 | 6.8.1 `fix` 两条 (P4.1); P5 / P6 各加的条目; P7 的 `fix` 一条 (截图) 与 `improvement` 一条 (runOnBoot); P8.3 把 P6.3 那条 `fix` 改写为最终行为; P9.3 在那条里加上单引号, 另加转义与段名一条 | P4.1 / P5.4 / P6.3 / P7.5 / P8.3 / P9.3 |
| `../AutoJs6-Documentation/api/projectConfig.md` | 参考页 "项目配置 (project.json)"; P8.3 改写 "键名与读取规则" 末条 (兜底还原的规则); P9.3 把其中转义与段名两条子条目改写为引号, 转义, 段名三条 | P3.2 / P5.4 / P8.3 / P9.3 |
| `../AutoJs6-Documentation/api/progress.md`, 侧栏与生成产物 | 接入与生成 | P3.3 / P5.4 |
| `../AutoJs6-Plugin-Offline-Docs/` | 离线文档同步 | P3.3 / P5.4 / P8.3 / P9.3 |
| `app/src/main/java/org/autojs/autojs/inrt/launch/AssetsProjectLauncher.kt` | 打包应用的项目启动器: 把 `useFeatures` 交给执行配置 | P5.2 |
| `app/src/androidTest/java/org/autojs/autojs/apkbuilder/template/PackagedAppUseFeaturesDeviceTest.kt` | 按需生产者 (真实模板插件打包带 `useFeatures` 的项目), AutoJs6 内对照运行, 执行配置的断言 (新增) | P5.1 / P5.3 |
| `tools/issue594/packaged_usefeatures_check.py` | P5 的驱动: 打包, 安装, 启动, 读结果文件判定, 对照 | P5.1 / P5.3 |
| `app/src/main/java/org/autojs/autojs/service/ForegroundServicePermissionGuard.kt` | 按服务类型的所需权限与失败原因 (T10, 泛化) | P7.1 |
| `app/src/main/java/org/autojs/autojs/service/ForegroundServiceManifest.kt` | 读本应用清单, Q8 入口的共用检查, 只供测试设置的清单覆盖 (新增, T10) | P7.1-P7.4 |
| `app/src/main/java/org/autojs/autojs/core/plugin/python/PythonLongRunningExecution.kt` | Python 长时运行启动前检查 | P7.1 |
| `app/src/main/java/org/autojs/autojs/external/foreground/PythonLongRunningForegroundService.kt` | `startForeground` 的 try / catch | P7.1 |
| `app/src/main/java/org/autojs/autojs/engine/RuntimeWebMediaService.kt`, `engine/NodeAudioRecorder.kt` | Node 网页媒体与录音启动前检查 | P7.2 |
| `app/src/main/java/org/autojs/autojs/core/image/capture/ScreenCaptureRequester.java` | 截图授权前检查 (R2 协调后) | P7.4 |
| `app/src/androidTest/java/org/autojs/autojs/service/ForegroundServiceEntryPermissionDeviceTest.kt` | 4 个入口缺权限 / 权限齐全, 以及打包应用 "开机时" 开关随清单变化的设备测试 (清单覆盖, 新增) | P7.1-P7.5 |
| `app/src/main/java/org/autojs/autojs/inrt/SettingsActivity.kt` | 打包应用设置页: 清单缺少 `RECEIVE_BOOT_COMPLETED` 时停用 "开机时" 开关并说明原因 (D12) | P7.3 |
| `app/src/androidTest/java/org/autojs/autojs/apkbuilder/template/Issue594ScreenCaptureProducerDeviceTest.kt` | 按需生产者: 用真实模板插件打出 `capture` (去掉 `FOREGROUND_SERVICE_MEDIA_PROJECTION`), `capturefull` (默认权限), `boot` (去掉 `RECEIVE_BOOT_COMPLETED`, runOnBoot 为 true) 三个包 (新增) | P7.3 / P7.4 / P7.5 |
| `tools/issue594/q8_capture_check.py` | P7 的驱动: 打包, 核对清单, 安装并启动截图打包应用, 等维护者点授权, 判定 "拒绝 / 授权后正常 / 修前 (授权后失败或崩溃)" | P7.4 / P7.5 |
| `../AutoJs6-Documentation/api/projectConfig.md`, `api/runtimeApis.md`, `.changelog/lang_*.json` (10 个) 与生成产物 | "缺少权限时的表现" 一节, runOnBoot 与常见问题的补充, 文档站 changelog | P7.5 |
| `app/src/main/java/org/autojs/autojs/project/ProjectConfigFallbackScanner.java` | 正则兜底的线性扫描器: 剔除顶层 `node`, `bun`, `agent` 三段, 标出键所在的段, `readStringList` 一遍读出列表 (新增, T20); P9 加单引号字符串, 键的候选判定, 段名记录, `unescape`, `closingQuoteOf` (T25 - T28) | P8.2 / P9.2 |
| `app/src/test/java/org/autojs/autojs/project/ProjectConfigFallbackScannerTest.kt` | 上一行的 JVM 单测 (新增, 15 例; P9 加 10 例, 共 25 例) | P8.2 / P9.2 |
| `app/src/androidTest/java/org/autojs/autojs/apkbuilder/template/ProjectConfigFallbackCoverageTest.kt` | 正则兜底与 Gson 的对照: 顶层 18 个别名, `build` 段规范键, 段的反例, 约 1 MB 的输入与耗时 (新增, T24, 53 例); P9 加 j / k / l / m 四组与性能组 2 例, 共 98 例 (T29) | P8.1 / P8.2 / P9.1 / P9.2 |
| `../.claude/boards/notes/issues/research-02-older-items.md` (不在仓库内) | P13 较早条目的调查: 结论一览, 每条的证据 (文件与行号), 实验数据, 未确认项, Q46 - Q51 | P13 |
| `../.claude/boards/notes/issues/research-03-stone-ai-custom-headers.md` (不在仓库内) | 3-Stone AI #1 的调研与设计笔记: 现状证据, OpenCode Go 实测, 各分叉选项与工作量, Q65 - Q74 | P16 |
| `../AutoJs6-Plugin-Rapid-OCR-PP-OCRv3/libs/rapidocr/src/main/cpp/src/OcrResultUtils.cpp`, `include/JniUtils.h` (v6 同路径) | Rapid OCR 结果转换与 RAII `LocalRef` (2026-09-15 已修复, 本期未改) | P14.1 / P14.2 |
| `../AutoJs6-Plugin-Rapid-OCR-PP-OCRv3/tools/jni/` (v6 同路径) | 仓库自带的 JNI 引用测试 (`run_jni_tests.py`, `CheckedJniEnv.h`, `JniResultTest.java`) | P14.2 |
| `../AutoJs6-Plugin-Paddle-OCR-PP-OCRv3-Paddle-Lite/libs/paddleocr/src/main/cpp/native.cpp` | Paddle-Lite 版的 JNI (结果为单个 `float[]`, 无同类问题) | P14.3 |
| `app/src/main/assets-app/sample/布局/` 下 3 个 `project.json`, `sample/协程/` 下 2 个 `project.json`, `app/src/main/assets-inrt/project/project.json` | 改用规范键 (P12.1, T43) | P12.1 |
| `app/src/main/res/layout/activity_project_config.xml`, `app/src/main/res/menu/menu_project_config.xml` (新增) | 删去 "稳定模式" 复选框; "改用规范键名" 菜单项 | P12.1 / P12.2 |
| `app/src/main/java/org/autojs/autojs/ui/project/ProjectConfigActivity.kt` | 菜单, 确认对话框 (`TableOrStacked`), 改写文件 (T40) | P12.1 / P12.2 |
| `app/src/main/java/org/autojs/autojs/project/ProjectConfig.java`, `LaunchConfig.kt`, `BuildInfo.java` | `fromJsonForCanonicalKeys`, `getAliasKeys`, `useCanonicalKeys`, `KeyAlias`; 删去注释掉的代码 | P12.1 / P12.2 |
| `app/src/main/res/values*/strings.xml` (11 个) | `text_use_canonical_keys` 等 6 条 | P12.2 |
| `app/src/androidTest/java/org/autojs/autojs/apkbuilder/template/ProjectConfigCanonicalKeysTest.kt` (新增) | 改用规范键名的参数化测试 (99 例, 往返驱动 u 组) | P12.2 |
| `app/src/androidTest/java/org/autojs/autojs/apkbuilder/template/Issue598ProjectConfigPageDeviceTest.kt` (新增), `tools/issue594/issue598_page_check.py` (新增) | 页面与打包对比的设备测试及其驱动 | P12.1 / P12.2 |
| `tools/issue594/issue596_roundtrip_check.py` | 加 u 组 (只在 `--expect fixed` 时运行) | P12.2 |
| `../AutoJs6-Documentation/api/projectConfig.md` ("改用规范键名" 一节), `.changelog/lang_*.json` 与生成产物 | P12.3 文档 | P12.3 |
| `.utils/fetch-and-parse-autojs6-merged-pr-commits-statistics.mjs`, `.readme/template_readme.md`, `.readme/common.json` 与 README 生成产物 | 贡献表计入 PR #599 (D17, T45) | P12.3 |
| `app/src/main/java/org/autojs/autojs/pluginclient/RemoteScriptExecutions.kt` (新增), `DevPluginResponseHandler.java` | #597: 只记执行 id 的表 (T30 / T31) | P10.2 |
| `app/src/test/java/org/autojs/autojs/pluginclient/RemoteScriptExecutionsTest.kt` (新增) | #597 单测 (5 例) | P10.2 / P10.3 |
| `app/src/androidTest/java/org/autojs/autojs/memory/scenarios/GateScenarios.kt`, `RuntimeLeakGateDeviceTest.kt`, `tools/memory/run_gate.py`, `tools/memory/README.md`, `docs/memory/ROADMAP.md` | 内存门禁 S17 (协议 run) | P10.3 |
| `docs/memory/evidence/gate-XQ-AT72-6640-issue597-before-20261115.*`, `-after-20261115.*` | S17 修前 / 修后证据 | P10.3 |
| `tools/issue597/protocol_client.py`, `protocol_run_check.py` (新增) | #597 设备脚本 (协议客户端, 7 个用例) | P10.1 / P10.3 |
| `app/src/main/java/org/autojs/autojs/pluginclient/ServerNetworkMonitor.kt`, `ServerNetworkFollower.kt` (新增) | #600: 默认网络回调, 地址取法, 跟随逻辑 (T33 / T35) | P11.2 |
| `app/src/main/java/org/autojs/autojs/pluginclient/DevPluginDiscovery.kt`, `DevPluginService.kt` | #600: `reregister`, `listeningAddress`, `serverAddress`, `setLanDiscoveryEnabled` (T33 / T37) | P11.2 |
| `app/src/main/java/org/autojs/autojs/ui/devplugin/ServerModeManagerDialog.kt`, `ui/main/drawer/DrawerFragment.kt` | #600: 面板与抽屉的地址 (T36) | P11.2 |
| `app/src/test/java/org/autojs/autojs/pluginclient/ServerNetworkFollowerTest.kt` (新增) | #600 单测 (7 例) | P11.2 / P11.3 |
| `tools/issue600/mdns_browse.py`, `network_switch_check.py` (新增) | #600 设备脚本 (mDNS 浏览, 换网检查) | P11.1 / P11.3 |
| `.changelog/lang_*.json`, `.changelog/translation_baseline.json` 与生成产物 | #597 / #600 的 6.8.1 fix 条目 | P10.4 / P11.4 |
| `../.claude/boards/notes/issues/research-07-jni-local-ref-audit.md` (不在仓库内) | 10 个非 OCR 插件的 JNI 局部引用审计: 方法与口径, 结论表, 逐文件的创建点行号与依据, 4 条顺带观察 | P21 |
| `../AutoJs6-Plugin-QuickJS-Runtime/app/src/main/cpp/quickjs_runtime_jni.cpp`, `../AutoJs6-Plugin-Lua-Runtime/app/src/main/cpp/lua_runtime_jni.cpp` | QuickJS / Lua 运行时的 JNI 桥 (审计, 无问题, 未改) | P21.2 |
| `../AutoJs6-Plugin-NodeJs-Runtime/app/src/main/cpp/node_bridge_core.cpp`, `node_bridge_internal.h`, `node_bridge_jni.cpp`, `node_bridge_native_transport.cpp` | Node 运行时的 JNI 桥 (同上) | P21.2 |
| `../AutoJs6-Plugin-ImGui/app/src/main/cpp/ImGuiBridge.cpp`, `../AutoJs6-Plugin-Image-Quantization/app/src/main/cpp/PngQuantBridge.cpp`, `../AutoJs6-Plugin-Yolo-NCNN/app/src/main/cpp/yolo_jni.cpp` | ImGui, 图片量化, YOLO 检测的 JNI (同上) | P21.3 |
| `../AutoJs6-Plugin-MediaInfo/native/bridge/mediainfo_jni.cpp`, `../AutoJs6-Plugin-Three-Hanzi-CC/opencc-native/src/main/cpp/opencc_jni.cpp`, `../AutoJs6-Plugin-TypeScript-Engine/app/src/main/cpp/r2_file_descriptor_open_flags.cpp`, `../AutoJs6-Plugin-R8-Compiler/test-fixtures/g7/native/r8_g7_fixture.c` | MediaInfo, OpenCC, TypeScript 文件描述符标志, R8 测试夹具的 JNI (同上) | P21.3 |
| `../.claude/boards/notes/issues/research-06-issue-601-capture-entries.md` (不在仓库内) | #601 屏幕捕获入口排查: 版本表, 宿主授权机制, 逐入口的文件:行, 触发条件, 可见现象与能否反复, 结论, 6.8.1 的差异 | P19 |
| `../.claude/boards/notes/issues/replies/issue-601-reply.md` (不在仓库内) | #601 回复草稿 (何时申请, 自查步骤, 索取信息) | P19.5 |
| `app/src/main/java/org/autojs/autojs/core/image/capture/ScreenCaptureRequester.java`, `runtime/api/Images.java`, `runtime/api/modules/images/Images.kt` | 宿主 MediaProjection 授权与 Rhino 截图申请 (只读, 未改; Q89 若做在这里改) | P19.1 / P19.4 |
| `app/src/main/java/org/autojs/autojs/engine/NodeScreenCaptureSession.kt`, `engine/NodeBridgeProtocol.kt`, `core/plugin/mcp/McpServerSessionController.kt`, `permission/MediaProjectionPermission.kt` | 宿主能力代理的捕获会话, MCP 会话, 投影媒体权限 (只读, 未改) | P19.1 / P19.3 |
| `../AutoJs6-Plugin-MCP-Server/app/src/main/java/io/github/supermonster003/autojs6/plugin/mcp/server/tools/ScreenTools.kt`, `OcrTools.kt`, `ImageInputs.kt`, `ToolCatalog.kt` | MCP 截图回退与 `script_run` (只读, 未改; Q87 / Q88 若做在这里改) | P19.1 / P19.4 |
| `../.claude/boards/notes/issues/replies/README.md` (不在仓库内) | 回复草稿索引: 每份草稿的对象, 建议动作, 发出前要完成的事 | P18.7 |
| `../.claude/boards/notes/issues/replies/issue-594-reply.md`, `issue-596-reply.md`, `issue-597-reply.md`, `stove-agent-issue-1-reply.md`, `issue-592-reply.md`, `issue-581-reply.md` 与 P18.6 所列草稿 (不在仓库内) | P18 重写, 新写或按拍板修改的回复草稿 | P18.1 - P18.6 |
| `../.claude/boards/notes/issues/docs-flow.md` (不在仓库内) | 文档站改动的完整流程 (改内容, 检查与生成, 离线同步, 提交拆分, 发出依赖文档的回复) | P18.4 (T81) |
| `../AutoJs6-Documentation/api/qa.md` ("前台服务启动超时" 一节), `.changelog/lang_*.json` 与生成产物, 离线 HTML / JSON / 搜索索引; `../AutoJs6-Plugin-Offline-Docs/app/src/main/assets/docs` | #592 说明 (Q49 A) | P18.4 |
| `app/src/test/java/org/autojs/autojs/core/automator/selector/SelectorMapParserTest.kt` | #581 防回归用例 (Q47 A, 新增 2 例) | P18.5 |
| `app/src/main/java/org/autojs/autojs/project/ProjectConfigFallbackScanner.java`, `ProjectConfig.java` | P15: 扫描器一趟找出全部键 (加引号与未加引号), 记下反转义与清洗后的名称; 兜底的规则改为按清洗后的名称查找, 剔除三段与识别段名同样按清洗后的名称, 未加引号的值按 Gson 的字面量规则读取 (T75 - T78) | P15.2 |
| `app/src/test/java/org/autojs/autojs/project/ProjectConfigFallbackScannerTest.kt` | P15 加 8 例, 共 33 例 | P15.2 |
| `app/src/androidTest/java/org/autojs/autojs/apkbuilder/template/ProjectConfigFallbackCoverageTest.kt` | P15 加 n 组 (9 例) 与 o 组 (12 例), 共 119 例 (T79) | P15.1 |
| `tools/issue594/issue596_roundtrip_check.py` | 加 n / o 两组与 `--expect p15-red` | P15.1 |
| `.changelog/lang_*.json` (10 个), `.changelog/translation_baseline.json` 与生成文件 | 6.8.1 `fix` 一条: 用转义写或未加引号的键, 值与段名被忽略 | P15.3 |
| `../AutoJs6-Documentation/api/projectConfig.md`, `api/progress.md`, `.changelog/lang_*.json` (10 个) 与生成产物, 离线 HTML / JSON / 搜索索引; `../AutoJs6-Plugin-Offline-Docs/app/src/main/assets/docs` | "键名与读取规则" 里引号与转义两条子条目改为现状, 文档站 changelog 与离线同步 | P15.3 |
| `app/src/main/java/org/autojs/autojs/ui/settings/McpServerSettingsLauncher.kt` | MCP 设置入口按 `PluginDefaultEnabledPolicy` 取默认值 (`opensPluginSettings`, T92) | P20.3 |
| `app/src/test/java/org/autojs/autojs/ui/settings/McpServerSettingsLauncherTest.kt` | 设置入口的启用判断, 4 例 | P20.3 |
| `app/src/main/java/org/autojs/autojs/core/plugin/mcp/McpServerUiState.kt`, `app/src/main/java/org/autojs/autojs/app/tool/McpServerTool.kt` | `McpServerUiPolicy.bindBlocked`, 抽屉的 "连接被系统拦截" 状态与对话框 (Q92, T93) | P20.4 |
| `app/src/test/java/org/autojs/autojs/core/plugin/mcp/McpServerUiPolicyTest.kt` | `bindBlocked` 与两条新字符串的 11 个目录标点 / 品牌名断言, 共 7 例 | P20.4 |
| `app/src/main/res/values*/strings.xml` (11 个) | `mcp_server_state_bind_blocked`, `prompt_mcp_server_bind_blocked` | P20.4 |
| `app/src/main/res/values*/strings_plugin_enable_state.xml` (11 个) | `error_plugin_is_suspended_in_plugin_center` 加 Flyme | P20.4 |
| `.changelog/lang_*.json` (10 个), `.changelog/translation_baseline.json` 与生成文件 | 6.8.1 `fix` 两条: MCP 设置入口打开通用页; 关联启动被拦截时的提示 (MCP Server #3) | P20.3, P20.4 |
| `tools/mcp-server-issue3/drawer_hint_check.py` | 抽屉 MCP 开关与设置入口的设备核对 (正常, 设置入口, 插件中心关闭, 被强行停止, IFW 拦截) | P20.1, P20.7 |
| `../.claude/boards/notes/issues/p20-mcp3-progress.md`; `../.claude/boards/notes/issues/replies/mcp-server-issue-3-reply.md` | 手动复现记录; 回复草稿 (不在仓库内) | P20.1, P20.6 |
| `app/src/main/java/org/autojs/autojs/project/ProjectConfigFallbackScanner.java`, `ProjectConfig.java` | P26: `readStringList` 读取未加引号的列表项, 分号, 注释, 空项与 `null` 项, Gson 拒绝的列表不读 (新增 `skipSpaceAndComments`; T120 - T122); `ProjectConfig` 只改说明 | P26.2 |
| `app/src/test/java/org/autojs/autojs/project/ProjectConfigFallbackScannerTest.kt` | P26 加 4 例, 共 37 例 | P26.2 |
| `app/src/androidTest/java/org/autojs/autojs/apkbuilder/template/ProjectConfigFallbackCoverageTest.kt` | P26 加 q 组 (12 例), 共 131 例 | P26.1 |
| `tools/issue594/issue596_roundtrip_check.py` | 加 q 组与 `--expect p26-red` | P26.1 |
| `.changelog/lang_*.json` (10 个), `.changelog/translation_baseline.json` 与生成文件 | 6.8.1 P15 那一条 `fix` 改写: 加上未加引号的列表项与列表中的注释, 分号, 末尾逗号 | P26.3 |
| `../AutoJs6-Documentation/api/projectConfig.md`, `api/progress.md`, `.changelog/lang_*.json` (10 个) 与生成产物, 离线 HTML / JSON / 搜索索引; `../AutoJs6-Plugin-Offline-Docs/app/src/main/assets/docs` | "键名与读取规则" 新增列表项一条子条目, 文档站 changelog 与离线同步 | P26.3 |
| `app/src/main/java/org/autojs/autojs/core/image/capture/ScreenCaptureAutoRequestGate.kt` (新增) | 一次执行的自动申请门闩与 `ScreenCaptureAutoRequestRefusedException` (D22, T105 - T107) | P23.1 |
| `app/src/main/java/org/autojs/autojs/runtime/api/Images.java`, `runtime/api/modules/images/Images.kt` | 持有门闩并报告申请结局; `captureScreen()` 的两处自动申请经门闩; Rhino 执行的捕获者名称 | P23.1 / P23.2 |
| `app/src/main/java/org/autojs/autojs/core/image/capture/ScreenCaptureLease.kt`, `ScreenCaptureLeaseTable.kt`, `ScreenCaptureSessions.kt`, `ScreenCapturerForegroundService.kt`, `ScreenCaptureMessages.kt` | 租约的 `displayName`, `capturers()` 与变化通知, 通知正文的捕获者 (合并 300 ms, 不再提醒) 与两条拒绝消息 (D23, T108 / T109) | P23.1 / P23.2 |
| `app/src/main/java/org/autojs/autojs/tool/ForegroundServiceCreator.java`, `util/ForegroundServiceUtils.java` | 通知带 `FLAG_ONLY_ALERT_ONCE`, 更新正文 | P23.2 |
| `app/src/main/java/org/autojs/autojs/core/plugin/hostbroker/HostCapabilityBrokerCore.kt`, `core/plugin/mcp/McpHostCapabilityBroker.kt`, `core/plugin/agent/ThreeStoveAgentLinkBrokers.kt`, `engine/NodeBridgeProtocol.kt`, `engine/NodeScreenCaptureSession.kt`, `engine/RuntimeWebDisplayCapture.kt` | Node / Bun, MCP Server (客户端名), 3-Stove 与网页的捕获者名称 (T108) | P23.2 |
| `app/src/main/res/values*/strings.xml` (11 个) | `text_screen_capture_session_auto_request_denied`, `text_screen_capture_session_auto_request_timed_out`, `text_screen_capture_session_capturer`, `text_screen_capture_session_capturers` | P23.1 / P23.2 |
| `app/src/test/java/org/autojs/autojs/core/image/capture/ScreenCaptureAutoRequestGateTest.kt` (新增), `ScreenCaptureLeaseTableTest.kt`, `ScreenCaptureMessagesTest.kt` | 门闩 6 例; 捕获者列表新增 4 例 (共 25 例); 消息兜底新增 1 例 (共 7 例) | P23.1 / P23.2 |
| `tools/screen-capture/device_auto_request_check.py`, `tools/screen-capture/auto_request_probe_rhino.js` (新增) | P23 的模拟器检查 (deny, again, explicit, notice, crash) 与 Rhino 探针 | P23.3 |
| `.changelog/lang_*.json` (10 个), `.changelog/translation_baseline.json` 与生成文件 | 6.8.1 `improvement` 两条: 自动申请被拒或超时后不再申请; 通知写明捕获者 (issue #601) | P23.4 |
| `../AutoJs6-Documentation/api/image.md`, `api/progress.md`, `api/changelog.md`, `.changelog/lang_*.json` (10 个) 与生成产物, 离线 HTML / JSON / 搜索索引; `../AutoJs6-Plugin-Offline-Docs/app/src/main/assets/docs` | `captureScreen` 自动申请被拒后的行为, "屏幕捕获会话共享" 的通知捕获者 | P23.4 |
| `../AutoJs6-Plugin-MCP-Server/app/src/main/java/io/github/supermonster003/autojs6/plugin/mcp/server/tools/ScreenConsentCooldown.kt` | 按 MCP 会话计的 60 秒授权冷却 (新增) | P24.1 |
| `../AutoJs6-Plugin-MCP-Server/app/src/main/java/io/github/supermonster003/autojs6/plugin/mcp/server/tools/CatalogToolExecutor.kt`, `ScreenTools.kt`, `OcrTools.kt`, `ImageInputs.kt` | 接入冷却; 冷却的拒绝保留自己的提示 | P24.1 |
| `../AutoJs6-Plugin-MCP-Server/app/src/test/java/io/github/supermonster003/autojs6/plugin/mcp/server/tools/ScreenConsentCooldownTest.kt` | 冷却单测 9 例 (新增) | P24.2 |
| `../AutoJs6-Plugin-MCP-Server/app/src/main/java/io/github/supermonster003/autojs6/plugin/mcp/server/tools/ToolCatalog.kt`, `app/src/test/resources/tool-catalog.snapshot.json` | `screen_capture` 工具说明 | P24.3 |
| `../AutoJs6-Plugin-MCP-Server/.readme/lang_*.json` (10 个) 与生成的 README | FAQ 第 11 条 "屏幕捕获授权", 第 15 条 "魅族 Flyme 上连不上" | P24.3 / P24.4 |
| `../AutoJs6-Plugin-MCP-Server/.changelog/lang_*.json` (10 个) 与生成的 `CHANGELOG*.md` | 1.4.0 `improvement` 一条 | P24.5 |
| `../AutoJs6-Plugin-MCP-Server/tools/evidence/consent_cooldown.py`, `tools/evidence/README.md` | 冷却的设备证据脚本 (超时 / 拒绝两种变体) | P24.6 |
| `app/src/main/java/org/autojs/autojs/core/plugin/center/PluginBindBlockedHint.kt` | D24: 官方插件被系统拦截时显示的消息与本地化提示 (新增) | P25.1 |
| `app/src/main/java/org/autojs/autojs/core/plugin/center/PluginSuspensionReason.kt` | D25: 暂停原因 (错误码与消息) 的编码, 解码与原因行文字 (新增) | P25.2 |
| `app/src/main/java/org/autojs/autojs/core/plugin/center/PluginEnableStore.kt`, `app/src/main/java/org/autojs/autojs/core/pref/keys/PluginCenterKeys.kt`, `app/src/app/java/org/autojs/autojs/core/pref/archive/SettingsImportTargets.kt`, `tools/settings/classification.json`, `docs/settings/inventory.md`, `docs/settings/defaults.md` | 暂停原因的键族, 存储与导入导出 | P25.2 |
| `app/src/main/java/org/autojs/autojs/core/plugin/center/PluginCenterViewModel.kt`, `PluginCenterItem.kt`, `PluginCenterItemSemantics.kt`, `PluginCenterItemViewHolder.kt`, `PluginCenterFragment.kt` | D24 接入 (三处 mappedError, 启用失败对话框); D25 原因行, 窄单元图标, 详情对话框 | P25.1 / P25.3 |
| `app/src/main/res/values*/strings_plugin_enable_state.xml` (11 个) | 5 条新字符串 | P25.1 / P25.3 |
| `app/src/test/java/org/autojs/autojs/core/plugin/center/PluginBindBlockedHintTest.kt`, `PluginSuspensionReasonTest.kt` (新增), `PluginEnableStoreWriteTest.kt`, `app/src/test/java/org/autojs/autojs/core/pref/SettingsDomainsTest.kt`, `app/src/testApp/java/org/autojs/autojs/core/pref/archive/SettingsImportPlannerTest.kt` | JVM 单测 | P25.1 / P25.2 |
| `tools/plugin-center/suspension_check.py` | 设备检查脚本 (hint / suspended / restored, IFW 规则) | P25.4 |
| `.changelog/lang_*.json` (10 个) 与生成的 README / CHANGELOG | 宿主 6.8.1 `fix` 两条 | P25.5 |
