# GUI 视觉定位路线图 (gui-grounding)

> 本项目已于 2026-12 停止维护, 以下内容没有实施. 已完成的只有 P0.1 (立项调研与本文件), 其余条目没有完成, 宿主 6.8.1 不含 ai.locate; 附录 A 的待决不再拍板, 附录 C 的 changelog 草稿没有写入. 下文保留原定的设计与计划, 只作记录.

- 立项: 2026-11-16, 立项会话 local_07d3c798-cb1e-49e1-a867-3b1585a9431a
- 看板: `D:/idea-projects/.claude/boards/gui-grounding.md`; 调研笔记: `D:/idea-projects/.claude/boards/notes/gui-grounding/` (brief.md, research-01 至 08)
- 目标版本 (原定, 均未实施): 宿主 6.8.1 (基线 `master@69a4d0b65`, `VERSION_BUILD=6640`); 3-Stone AI 当时的下一个次版本 (基线 `0e6a1f5`, 1.7.0 已发布; 版本号见 D16); 3-Stove Agent 当时的下一个次版本 (基线 `ab3153be`, 1.4.1 开发中; 版本号见附录 A Q20)
- 涉及仓库: `AutoJs6` (宿主, 本文件所在), `AutoJs6-Plugin-Three-Stone-AI`, `AutoJs6-Plugin-Three-Stove-Agent`, `AutoJs6-Documentation`, `AutoJs6-Plugin-Offline-Docs`, `AutoJs6-TypeScript-Declarations`, `AutoJs6-Plugin-Ace-Editor`
- 路径缩写: `J/` = `app/src/main/java/org/autojs/autojs/`, `A/` = `J/core/plugin/ai/`, `R/` = `J/runtime/api/ai/`, `M/` = `J/runtime/api/modules/ai/`, `PA/` = `plugin-api/`, `S/` = 3-Stone AI 的 `app/src/main/java/io/github/supermonster003/autojs6/plugin/threestoneai/`

核心目标一句话: 脚本在选择器, OCR 与找图都找不到目标时, 把自己截的图和一句描述交给用户配置的视觉模型, 取回目标在图片中的一个点 (`ai.locate`), 点不点由脚本自己决定; 模型可换, 不绑定 UI-TARS.

## 1. 现状与证据

细节, 行号与外部来源见调研笔记, 这里只列结论.

### 1.1 今天已经能做到什么 (research-03)

- 脚本可以 `captureScreen()` + `http.post` 调用任意模型再 `click(x, y)`; 电脑上的代理也能经 MCP Server (开启 `ui_gesture` 组后) 按坐标操作手机. 所以新增接口的增量不在技术能力, 而在门槛, 背书与鲁棒性 (research-04 第 0 节).
- 脚本侧 `ai.ask` / `ai.chat` / `ai.stream` / `ai.session` 只收文本: `R/AiPluginAskInputMapper.kt` 的消息只取 `role` 与 `content` 两个字符串字段.
- 选择器没有失败钩子; 本主题不改选择器, 由脚本显式写 `sel.findOne(3000) || ...`.

### 1.2 模型与实测 (research-01, 02, 05)

- UI-TARS 开放权重停在 2025-04 的 1.5-7B, 官方两个仓库已归档; 同规模的新模型 (MAI-UI, GUI-Owl-1.5, UI-Venus-1.5, 通用的 Qwen3.5) 已超过它, 许可多为 Apache-2.0 / MIT.
- 各家都能走 OpenAI 兼容的 chat completions + base64 图片, 差异只在提示词模板, 输出格式与坐标约定 (0 - 1000 相对, 0 - 999 相对, 缩放图绝对像素, 原图绝对像素).
- 本机 CPU (i5-12400, 无显卡) 在 20 张中文应用截图上: MAI-UI-2B 18/20 16.1 s, Qwen3.5-4B 17/20 24.2 s, UI-TARS-1.5-7B 17/20 35.4 s, AutoGLM-Phone-9B 15/20 79.6 s (代理式, 会自行规划下一步). 失败主要来自指令歧义 (同名控件); Qwen3.5 曾一次返回 8 个点.
- 只靠提示词要求拒绝验证界面: MAI-UI, UI-TARS, AutoGLM 都是 0/2 遵守, 只有 Qwen3.5 是 2/2. 不加指令时四个模型 8/8 点中目标字.

### 1.3 对接点 (research-07)

- 宿主协议上限 2.1 (`PA/ai-provider-api/.../AiProviderProtocol.kt` 的 `HOST_PROTOCOL_RANGE`). 图片通道已有: `A/AiPluginAskRunner.kt` 的 `AiPluginMessage(images)` 与 `AiPluginAskRequest(vision = true)`, `A/AiPluginImages.kt` (JPEG / PNG, 描述符传输, 每张 <= 4 MiB, 边长 <= 4096), 目前只有 Agent 路径使用.
- 3-Stone AI 对请求是透传 (`S/provider/PromptPlanner.kt`), 没有按模型的模板与解析; 图片输入是用户逐个模型显式开启的 (`S/profile/OnlineAiProfile.kt` 的 `visionModelIds`, profile schema 5); 以 AAR 引用协议模块 (`libs/ai-common-api.aar`, `libs/ai-provider-api.aar`).
- 宿主内部已有从 Kotlin 调 OCR 引擎的先例 (`J/core/plugin/pdf/PdfOcr.kt` 经 `J/core/plugin/ocr/OcrPluginHost.kt`); 3-Stone AI 调不到 OCR 插件.
- `ai` 模块现有 5 个名称在 Node main / Worker / Bun 都已桥接, 新名称要在 api-coverage 矩阵登记三列状态.
- 宿主 v6.8.1 的 changelog 立项时已有 143 条 (feature 40 / fix 51 / improvement 52).

### 1.4 明文 HTTP 与 Agent (research-08)

- 3-Stone AI 在线服务地址强制 HTTPS (`S/profile/OnlineAiProfile.kt` 的 `OnlineAiProfileUrls.normalize`, 清单 `usesCleartextTraffic="false"`); 协议本身也要求 HTTPS 来源 (`PA/ai-common-api/.../AiCommonModels.kt` 的 `AiValidation.requireHttpsOrigin`, 用于提供方声明与目标信息).
- 3-Stove Agent: `screen_capture` 在 `observe` 组 (只读, 有视觉模型时自动可用), 返回的缩放图 "不可直接作为设备坐标"; 坐标点击 `ui_click_xy` 在 `gesture` 组, 敏感, 默认关, 每次确认 (Stove D8, D37). 模型调用经宿主代理 (`J/core/plugin/agent/`, 契约 `PA/three-stove-agent-api`). 内置 8 个支付应用包名在 `app/src/main/assets/catalog/payment-packages.json`.

### 1.5 关联主题

- 3-stone: 自定义请求头 (issues 主题 Q65 - Q74, 设计笔记 `notes/issues/research-03-stone-ai-custom-headers.md`) 尚未立项, 与本主题共用 3-Stone AI 的版本线 (D16); 该仓库的代码卡依次执行不并行 (3-stone D69).
- api-coverage: 新名称 `ai.locate` 登记为 Rhino 已有, Node / Bun 待桥接 (D12).
- screen-capture: 本主题不新增截图入口, 脚本仍用 `images.requestScreenCapture`.
- inrt-slim: 打包应用里不可用 (D6); 新增资产尽量不进打包应用.
- issues: PR #593 (后台虚拟屏) 已定不整合; 本主题不与后台执行结合.
- settings: 3-Stone AI 与 3-Stove Agent 新增的设置项按插件设置迁移契约处理 (T20).

## 2. 固定决策 (2026-11-16 维护者拍板, 不再重新讨论)

原始题目与选项见笔记 brief.md. "非推荐项" 表示维护者选的不是立项会话的推荐, 不要建议改回.

| 编号 | 决定 | 备注 |
|---|---|---|
| D1 | 范围: 文档站 "视觉脱困" 页与示例先行, 再做单步定位接口与模型预设 | 推荐项 |
| D2 | 形态: 宿主薄接口 + 3-Stone AI 定位预设; 本期末尾再给 3-Stove Agent 加视觉定位工具. 不做单独插件 | 非推荐项 (推荐是 Agent 工具留作后续) |
| D3 | 验证界面: 宿主在发图前用已装的 OCR 引擎做关键词预检, 命中即不发图并报错, 脚本不能关闭; 没有 OCR 引擎时照常定位, 结果标明未预检; 关键词表 10 语言; 预设提示词作第二道 | 推荐项 |
| D4 | 3-Stone AI 放开回环与私有网段的明文 HTTP 模型服务, 需显式开关 (默认关) 与警示 | 非推荐项 (推荐是保持只允许 HTTPS) |
| D5 | 支持自定义预设 (自写提示词模板, 从内置的解析方式与坐标约定里选); 自定义预设可在 3-Stone AI 界面里关闭验证界面预检 (醒目提示). 内置预设始终预检 | 非推荐项 (推荐是只做内置预设) |
| D6 | 打包应用里第一版不可用, 调用时报明确错误; 宿主与 3-Stone AI 两头都拦 | 推荐项 |
| D7 | 调用上限: 每次脚本运行 20 次, 每分钟 6 次 (默认值); 用户可在 3-Stone AI 里显式调高; 脚本不能调高 | 推荐项 |
| D8 | 前台是内置 8 个支付应用之一时拒绝定位 (清单复制到宿主); 前台包名取不到时不拦 | 推荐项 |
| D9 | 首批内置预设: MAI-UI (2B / 8B), Qwen3.5 (通用), UI-TARS-1.5-7B, 云端 Doubao Seed, GUI-Owl-1.5, UI-Venus-1.5. 不放 AutoGLM-Phone-9B 与 UI-Venus-2 | 非推荐项 (推荐是前四个) |
| D10 | 脚本 API 名称 `ai.locate(image, instruction, options)` | 推荐项 |
| D11 | 宿主侧进 6.8.1 | 非推荐项 (推荐是 6.8.1 之后的下一版) |
| D12 | 第一版只 Rhino; Node / Bun 在 api-coverage 矩阵登记为待桥接 | 推荐项 |
| D13 | 3-Stove Agent 新工具 `ui_locate` 在 `observe` 组, 只读, 只返回设备坐标; 点击仍要用户开启 `gesture` 组并经 `ui_click_xy` 每次确认. Stove D37 不变 | 推荐项 |
| D14 | 明文 HTTP 的允许范围: 127.0.0.0/8, ::1, 10.0.0.0/8, 172.16.0.0/12, 192.168.0.0/16, 169.254.0.0/16, fe80::/10, fc00::/7, 100.64.0.0/10 (Tailscale 地址段); 只接受字面 IP, 不接受主机名 (含 localhost) | 推荐项 |
| D15 | 文档: 现在先发 "视觉脱困" 一页 (分层策略 + 6.8.0 可用的 http 示例与坐标换算 + 不支持的用途声明), `ai.locate` 完成后改写为以它为主; 另加一页 "电脑上的 GUI 模型经 MCP Server 操作手机" | 非推荐项 (推荐是不加 MCP 一页) |
| D16 | 3-Stone AI 的明文 HTTP 与 GUI 定位合为一个版本, 一张发布卡; 版本号取发布时的下一个次版本 (自定义请求头若先发则它是 1.8.0, 本主题 1.9.0), changelog 先写在开发中的版本下 | 推荐项 |

## 3. 派生技术决策 (可在推翻点之前推翻; 推翻要登记到附录 A 并说明理由)

| 编号 | 决定 | 推翻点 |
|---|---|---|
| T1 | 协议一次升到 2.2, 同时容纳 GUI 定位与明文来源, 不连升两次. `HOST_PROTOCOL_RANGE` = 2.0 - 2.2; 2.0 / 2.1 对端的行为与线上编码不变, AIDL 事务顺序不变; 新字段按 2.1 图片输入的同一办法加 (可选 tag + 协商) | P1.1 |
| T2 | 新能力 ID `gui-grounding`, 目标级: 只有用户为该模型开启 GUI 定位并选了预设时才声明, 且以 `vision` 为前提. `AiTargetCatalogPolicy.forProtocol` 对 2.2 以下的宿主剥掉它 | P1.1 |
| T3 | 定位请求 = 普通生成请求加一个定位标记 (生成选项的新可选字段): 恰好一条 USER 消息, 一张图, 一段指令 (UTF-8 <= 2 KiB); 不带工具, 不流式, 不进持久会话, 不带 responseSchema. 提示词模板, 采样参数与图片预缩放都由提供方的预设决定, 宿主不传 | P1.1 |
| T4 | 定位应答是一份 JSON 文档 (MIME JSON): `outcome` 为 `point` / `absent` / `multiple` / `refused` / `unparsed` 之一; `point` 时带归一化到 0 - 1 的 `x`, `y` (相对宿主发出的那张图), 可带一个 `box`, 以及 `preset`. 不含模型原文. 宿主用校验器严格检查 (未知字段, 越界坐标, 非 JSON 都按协议违例) | P1.1 |
| T5 | 提供方能力里新增可选的定位记录: 每分钟上限, 每次运行上限, 默认定位目标 ID (可空). 目标信息新增可选字段: 预设 ID, 是否豁免预检, 是否明文 | P1.1 |
| T6 | 来源规则放 `PA/ai-common-api` 的纯函数 (暂名 `AiOriginPolicy`), 宿主与插件用同一实现: `https://` 任意主机; `http://` 只接受 D14 范围内的字面 IP. 协商到 2.2 以下时插件不声明明文来源, 也不列出明文目标 | P1.2 |
| T7 | `ai.locate` 管线顺序: 参数校验 -> 打包应用拦截 -> 解析目标 (须声明 `gui-grounding`) -> 每次运行上限 -> 支付应用拦截 -> 图片准备 -> 验证界面预检 -> 发送 -> 应答校验 -> 坐标换算. 便宜的检查在前; 只有真正发出的请求才计入上限 | P3.1 |
| T8 | 参数: `image` 为 ImageWrapper 或路径 (与 `ocr` 模块一致); `instruction` 非空字符串; `options`: `target` / `plugin` / `timeout` 沿用 `ai.*` 的控制选项, `region` (只发送该区域, 返回坐标仍在原图坐标系), `maxEdge` (发送前缩放的最长边, 默认 1280, 范围 320 - 2048), `keepSystemBars` (默认 false). 没有调高上限或关闭预检的参数 | P1.4 |
| T9 | 结果: 找到时 Promise 以 `{ x, y, bounds, imageWidth, imageHeight, target, preset, precheck, durationMillis }` 兑现 (`x`, `y` 为传入图片的像素坐标, 整数; `bounds` 没有时为 null; `precheck` 为 `passed` / `unavailable` / `exempt`); 模型报告目标不在图中时以 `null` 兑现; 其余情况拒绝并带稳定的 `code` | P1.4 |
| T10 | 错误码: `LOCATE_PACKAGED_APP`, `LOCATE_UNSUPPORTED_TARGET` (目标未开启 GUI 定位, 或插件 / 协议过旧), `LOCATE_LIMIT_REACHED`, `LOCATE_SENSITIVE_APP`, `LOCATE_VERIFICATION_SCREEN`, `LOCATE_AMBIGUOUS` (模型返回多个点), `LOCATE_REFUSED` (模型拒绝), `LOCATE_UNPARSED`; 传输类错误沿用 `ai.*` 现有代码 | P1.4 |
| T11 | 图片准备: `region` 裁剪; 图片尺寸等于当前屏幕尺寸且 `keepSystemBars` 不为 true 时裁掉状态栏与导航栏 (其他尺寸不裁); 缩放到 `maxEdge`; JPEG 编码 (质量由 P3.1 用样本对比 70 / 80 / 90 后定). 坐标还原是纯函数 (裁剪偏移 + 缩放 + 取整 + 夹到图片内) | P3.1 |
| T12 | 验证界面预检: 对将要发出的那张图用 `OcrPluginHost` 的默认引擎识别, 与关键词表比对; 没有引擎, 引擎报错或超时 (5 s) 都按 "未预检" 继续并在日志记一行. 关键词表是宿主资产 (10 语言, 格式同 3-Stove Agent 的 `payment-keywords.json`), 针对人机验证挑战 (滑块, 拼图, 依次点击, 点选, 人机验证, 安全验证等短语), 不收 "验证码" 这类会命中短信验证码输入页的泛词 | P3.4 |
| T13 | 预检豁免 (D5): 只有自定义预设能设, 默认关, 在 3-Stone AI 界面里打开并确认; 经目标信息的豁免标记告知宿主, 宿主跳过预检并把 `precheck` 记为 `exempt`. 脚本参数与导入的设置都不能打开它 | P5.6 |
| T14 | 上限 (D7): 每分钟上限由 3-Stone AI 在收到定位请求时按调用方 UID 的滑动窗口执行; 每次运行上限由宿主按 `ScriptRuntime` 计数, 上限值取自提供方的定位记录 (T5). 两个值在 3-Stone AI 设置里可调 | P3.3 |
| T15 | 支付应用清单是宿主资产, 内容复制自 3-Stove Agent 的 8 个包名并注明来源; 前台包名取 `ActivityInfoProvider.latestPackage` | P3.3 |
| T16 | 打包应用 (D6): 宿主 `AbstractAutoJs.isInrt` 为真时 `ai.locate` 直接以 `LOCATE_PACKAGED_APP` 拒绝; 3-Stone AI 对非宿主调用方 (运行时服务) 不声明 `gui-grounding`, 收到带定位标记的请求答权限拒绝 | P3.3, P5.5 |
| T17 | 预设 (3-Stone AI): 一条预设 = 系统提示词 + 用户模板 (含指令占位) + 解析方式 + 坐标约定 + 图片预缩放规则 (边长倍数, 像素上下限) + 输出 token 上限 + 模型 ID 匹配规则 (用于自动建议). 内置预设是只读资产; 自定义预设复用内置的解析方式与坐标约定. 插件把模型输出统一成 T4 的应答; 发出前按预设重编码图片, 使模型端不再二次缩放 | P5.1 |
| T18 | 模型开关 (3-Stone AI): profile schema 6 增加 "模型 -> 预设" 映射, 默认空; 开启 GUI 定位的前提是该模型已开图片输入; 首次为某个服务开启时说明截图会发往哪个来源. 另有一个 "默认定位模型" 设置, `ai.locate` 未指定 `target` 时使用 | P5.2 |
| T19 | 明文开关 (3-Stone AI): 全局设置 "允许连接本机与局域网的 HTTP 服务", 默认关, 打开时确认框说明对话, 截图与密钥都以明文传输; 关着时不能保存 `http://` 地址, 已保存的明文服务显示为不可用; 服务卡片带 "HTTP" 标记. 网络层只对通过 T6 的地址放行明文, 不跟随到其他主机的重定向 | P4.2 |
| T20 | 设置迁移: 3-Stone AI 与 3-Stove Agent 新增的设置项进各自的导出 / 导入; 明文开关与预检豁免不随导入生效 (导入后保持关, 由用户重新打开) | P4.5, P5.9 |
| T21 | 试定位页 (3-Stone AI): 选一张图, 输入描述, 在图上标出返回的点并显示耗时与模型原文. 用于核对模型与预设配置, 自定义预设靠它调试. 立项时定为包含 (未单独出题) | P5.7 |
| T22 | 日志与留存: 宿主每次定位在 AutoJs6 日志记一行 (目标, 预设, 结果类别, 预检状态, 耗时), 不含图片与指令正文; 图片只以临时文件经描述符交给插件, 打开后即删除; 3-Stone AI 不把图片落盘 (试定位页也不保存) | P3.3 |
| T23 | 评测: 端到端评测走真实链路 (设备上的脚本循环调用 `ai.locate`), 工具放宿主 `tools/gui-grounding/`. 样本用 research-05 的做法 (CAGUI 定位子集 20 张 + 2 张本地合成验证图); CAGUI 的许可未核实, 样本不入库, 只入库评测脚本与结果数字. 模型服务在本机, 模拟器经 `10.0.2.2` 访问 (属于 D14 的范围) | P6.1 |
| T24 | Agent (D13): 契约 `PA/three-stove-agent-api` 加一个定位操作, 宿主用与 `screen_capture` 相同的方式取图后走同一条定位管线 (支付应用拦截, 预检, 每分钟上限); 每次运行上限换成 Agent 自己的模型调用预算. Agent 路径不认预检豁免 (附录 A Q19, 待确认) | P7.1 |
| T25 | 发版顺序: 3-Stone AI 新版可以先于宿主 6.8.1 公开 (旧宿主协商到 2.1, 定位与明文目标对脚本不可见); 3-Stove Agent 新版依赖宿主 6.8.1 的契约, 最低宿主版本随之提高 | P8.5 |

## 4. 红线 (所有阶段必须遵守)

1. 只返回坐标: 一个点 (可附一个框). 不点击, 不返回多个点, 拖动轨迹或偏移量, 不做代理循环; 模型返回多个点按错误处理; 交给脚本的结果不含模型原文.
2. 只接受脚本传入的图片; 不新增免授权的截图入口; 不改选择器, 不加隐式的视觉兜底.
3. 不提供验证码专用能力: 不内置专训验证码的模型预设 (UI-Venus-2), 文档与示例不出现验证码; 内置预设始终预检; 预检豁免只能由用户在 3-Stone AI 界面里对自定义预设打开, 脚本与导入的设置都不能打开.
4. 打包应用里不可用 (宿主与插件两头拦); 不与虚拟屏, 后台执行结合.
5. 默认全关: 模型的图片输入, 模型的 GUI 定位, 明文 HTTP, 预检豁免都要用户显式打开; 首次开启 GUI 定位时说明截图去向.
6. 日志与诊断不含图片, 指令正文与密钥; 不缓存截图.
7. 明文 HTTP 只到 D14 范围内的字面 IP; 不跟随到其他主机的重定向.
8. 协议: 2.0 / 2.1 对端的行为不回退 (黄金样本字节不变); 一致性测试全部通过.
9. 姿态: 文案, changelog 与文档称 "视觉定位", 定位为脚本作者的脱困手段; 不宣传为 AI 自动操作手机. 文档写明不支持验证码, 刷激励 / 刷量, 金融交易, 竞技游戏, 提醒用户自担应用协议风险; 示例不使用会触发风控的应用.
10. 文案一次写全: 宿主 strings 11 个 values 目录, changelog 10 种语言; 插件按各自仓库的语言集合; 文档按仓库已有语言集合; 全部 ASCII 标点.
11. 共用工作区: 只提交自己的文件, 不切分支, 不碰其他会话在改的文件; 宿主不推送; 插件的推送, 标签与 Release 只在发布卡里经维护者同意后做. 语言文件有他人未提交改动时只暂存自己的 hunk.
12. 手机上的系统确认框由维护者点按, 不用 `input tap` 代点; 会话自建的临时 AVD 上可以用设备测试操作界面. 下载模型权重或工具前先列出文件名, 来源与体积并经维护者同意.

## 5. 阶段任务

每条的验收都包含:

- 宿主: `:plugin-api:ai-common-api:test :plugin-api:ai-provider-api:test` 与 `:app:testAppDebugUnitTest --tests 'org.autojs.autojs.core.plugin.ai.*' --tests 'org.autojs.autojs.runtime.api.ai.*' --tests 'org.autojs.autojs.memory.StaticReferenceGuardTest'` 通过; `:app:assembleAppDebug` 通过 (改了设备测试时加 `:app:assembleAppDebugAndroidTest`). 改了 changelog 时 10 种语言齐全, 先 `py -3.12 -I .python/check_translations.py --record-sync` 再 `py -3.12 .python/generate_markdown.py`, 之后 `py -3.12 -I .python/check_translations.py` 与 `py -3.12 .python/generate_markdown.py --check` 通过. ASCII 标点用 `py -3.12 -I tools/plugin-center/ascii_punctuation_check.py --since <本条目开工时的 HEAD>` 检查新增行.
- 3-Stone AI 与 3-Stove Agent: 各自 `AGENTS.md` "Validation" 一节的命令 (`generate_markdown.py --check`, `check_repository.py`, `:app:assembleDebug :app:testDebugUnitTest`, 改了界面或清单时加 `:app:lintDebug`); 提交前按其规则设置 `VERSION_BUILD`.
- 证据写入本仓库 `docs/gui-grounding/evidence/<条目>-<设备或环境>-<日期>.md` (插件的证据放插件仓库自己的证据目录, 这里只记路径), 数字回填附录 B.
- 每完成一个条目就在本文件勾选并写一行落点 (提交 hash, 关键数字); 不是 "本文件唯一写者" 的卡片把结论写进看板, 由下一批的写者回填.

### P0 立项 (已完成 2026-11-16)

- [x] P0.1 立项前调研 (research-01 至 06, 含本机 spike), 立项补充调研 (research-07, 08), 四轮选择题 (D1 - D16), 本文件与看板.

### P1 契约: 协议 2.2 (批次 1, 与 P2 并行; 本文件唯一写者; 设备: 不需要, 一致性测试在会话自建的临时 AVD 上跑)

文件边界: `PA/ai-common-api/`, `PA/ai-provider-api/`, `test-apps/ai-provider-conformance/`, `docs/dev/ai-provider-protocol-v2.md`, `docs/gui-grounding/`, 以及 `A/` 里只为让宿主声明 2.2 范围而必须改的协商代码. 不实现 `ai.locate` (P3).

- [ ] P1.1 协议模型与编解码 (T1 - T5): 能力 ID `gui-grounding`; 生成选项的定位标记; 定位应答文档与校验器; 提供方能力的定位记录; 目标信息的预设 ID / 预检豁免 / 明文三个可选字段; `HOST_PROTOCOL_RANGE` 上限 2.2; `AiTargetCatalogPolicy.forProtocol` 对 2.2 以下剥掉 `gui-grounding` 并滤掉明文目标. 验收: 编解码往返与非法值拒绝的单测; 2.0 / 2.1 的黄金样本字节不变, 新增 2.2 黄金样本; 定位请求带工具 / 流式 / 多张图 / 多条消息时被策略拒绝.
- [ ] P1.2 来源规则 (T6, D14): `AiOriginPolicy` 纯函数, 替换两处 `requireHttpsOrigin` 的调用 (2.2 以下的语义保持只收 HTTPS). 验收: 单测覆盖每个网段的首尾地址与紧邻的界外地址, IPv4 与 IPv6, 主机名与 `localhost` 被拒, 带端口, 带路径 / 查询 / 用户信息被拒, 大小写.
- [ ] P1.3 一致性测试 (`test-apps/ai-provider-conformance` 与宿主侧用例): 假提供方增加声明定位的目标与明文目标, 能按用例返回 点 / 未找到 / 多点 / 拒绝 / 无法解析 / 越界坐标 / 非 JSON / 超过每分钟上限; 协商用例: 2.1 提供方配新宿主 (看不到定位), 2.2 提供方按 2.1 协商 (目录里没有定位能力与明文目标). 验收: 新旧用例在临时 AVD 上全部通过, 记通过数.
- [ ] P1.4 文档: `docs/dev/ai-provider-protocol-v2.md` 增加 "Negotiated 2.2" 一节 (GUI grounding, cleartext private origins); 新建 `docs/gui-grounding/CONTRACT.md`: `ai.locate` 的参数, 结果, 错误码, 管线顺序 (T7 - T11), 供 P3, P5, P7 与文档卡共用. 验收: 两份文档与 P1.1 / P1.2 的实现逐项对应, 无悬空名称.
- [ ] P1.5 供插件同步的制品: 在不含其他会话未提交改动的副本里 (隔离克隆, 见记忆 host-isolated-clone-build) 构建 `protocol-wire-api`, `common-plugin-api`, `ai-common-api`, `ai-provider-api` 的 release AAR, 把来源提交 hash, 构建命令与四个文件的 SHA-256 写进证据; AAR 本身放共享笔记目录供 P4 取用, 不入宿主仓库. 验收: 证据里的哈希可由同一提交重现.

### P2 文档先行 (批次 1, 与 P1 并行; 不改本文件, 结论写看板, 勾选由 P3 回填; 仓库: `AutoJs6-Documentation`, `AutoJs6-Plugin-Offline-Docs`)

- [ ] P2.1 文档站新页 "视觉脱困" (D15): 分层策略 (选择器与 `auto.explain` -> OCR / 找图 -> 视觉模型, 说明各层解决什么); 公开版 6.8.0 可用的做法: `images.captureScreen` + `http` 调用用户自己的 OpenAI 兼容模型服务, 以一种坐标约定为例给出换算; 延迟与成本的实测量级 (无显卡 16 - 35 s / 步, 只适合偶尔脱困); 不支持的用途与应用协议风险 (红线 9); 截图会离开手机的提醒. 示例用系统设置等中性界面. 验收: 示例脚本在 6.8.0 或当前调试包上对本机模型服务实际跑通一次 (没有可用模型环境时登记为待补并写明); 页面进导航; 按该仓库 `AGENTS.md` 生成站点与离线文档并分别提交.
- [ ] P2.2 文档站新页 "电脑上的 GUI 模型经 MCP Server 操作手机" (D15): 说明现有能力的组合方式 (`screen_capture` 取图, `ui_click` 的坐标形式只在 `ui_gesture` 组开启时可用, 截图只到用户自己的电脑), 同样的用途声明; 不新增任何代码. 页面放文档站, MCP Server 插件 README 的文档入口处加链接 (该仓库 10 种语言 README 一并更新). 验收: 文中每个工具名, 组名与默认值都与 MCP Server 当前 README 一致; 两个仓库的生成检查通过.

### P3 宿主 `ai.locate` (批次 2, 依赖 P1, 与 P4 并行; 本文件唯一写者, 回填 P2 的勾选; 设备: 临时 AVD + 一致性测试提供方)

文件边界: `M/Ai.kt`, `M/AiModule.kt`, `R/` 新增定位相关文件, `A/` 新子包 `locate/` (图片准备, 坐标还原, 预检, 敏感应用, 运行计数), 宿主资产里的两张表, `tools/gui-grounding/`, `.changelog/`, 文档与声明仓库. 不碰 `J/core/plugin/agent/` (P7).

- [ ] P3.1 参数解析与图片准备 (T8, T11): `ai.locate(image, instruction, options)` 入口与参数校验 (错误消息写明哪个参数, 期望与实际); `region`, 系统栏裁剪, 缩放, JPEG 编码; 坐标还原纯函数. 验收: 单测覆盖 ImageWrapper 与路径两种输入, 非法参数逐项, 裁剪 + 缩放后的坐标还原 (含取整与边界), 横屏, 图片尺寸不等于屏幕时不裁系统栏; JPEG 质量的取值与样本对比数字写进附录 B.
- [ ] P3.2 发送与结果 (T7, T9, T10): 经现有 ask runner 发定位请求, 应答校验后换算坐标并兑现; `absent` 兑现 null; 其余按错误码拒绝; 超时, 取消, 脚本结束时的清理沿用 `ai.*` (`RuntimeResourceScope` 登记不新增静态引用). 验收: 对假提供方的单测覆盖 T4 的五种 `outcome` 与协议违例; `StaticReferenceGuardTest` 通过.
- [ ] P3.3 约束 (T14 - T16, T22): 打包应用拦截; 每次运行计数 (上限取自提供方定位记录, 只计真正发出的请求); 支付应用清单资产与前台包名判断; 每次定位一行日志. 验收: 单测覆盖 第 21 次被拒 / 上限缺省时的默认值 / 清单命中与未命中 / 前台包名为空不拦 / inrt 标志为真即拒; 日志行不含指令与路径 (单测断言).
- [ ] P3.4 验证界面预检 (D3, T12, T13): 关键词表资产 (10 语言) 与匹配纯函数; 经 `OcrPluginHost` 识别将要发出的图; 命中 -> `LOCATE_VERIFICATION_SCREEN`; 无引擎 / 报错 / 超时 -> `precheck: 'unavailable'`; 目标带豁免标记 -> 跳过并记 `exempt`. 验收: 匹配函数单测, 命中与不命中的文本样本各不少于 10 条 (不命中样本含短信验证码输入页, 登录页, 实名认证页的常见文案), 10 种语言各至少 1 条命中样本; 设备用例: 两张本地合成的点选验证图在装有 OCR 引擎的 AVD 上被拦, 卸掉引擎后为 `unavailable`.
- [ ] P3.5 `ai.catalog()` 的目标条目增加定位信息 (预设 ID, 是否豁免预检) 与明文标记. 验收: 单测; 对 2.1 提供方这些字段缺省.
- [ ] P3.6 api-coverage 登记 (D12): `ai.locate` 进导出与矩阵, Node main / Worker / Bun 三列记为待桥接, 按该主题的流程重生成受影响的文件. 验收: `tools/api-coverage/check.py --matrix` 通过, pending 基线的变化只有这一个名称.
- [ ] P3.7 设备端到端 (临时 AVD, 假提供方): 脚本调用 `ai.locate` 走完 点 / 未找到 / 多点 / 拒绝 / 超过每次运行上限 / 超过每分钟上限 / 预检命中 / 目标未开定位 八种情形, 每种的兑现值或错误码与 CONTRACT.md 一致. 验收: 工具 `tools/gui-grounding/locate_device_check.py` 输出每项 PASS / FAIL, 证据入库.
- [ ] P3.8 changelog v6.8.1 (10 种语言; 草稿见附录 C) 与宿主内置示例 (示例代码里加一个 "视觉定位" 示例: 先选择器, 再 OCR, 最后 `ai.locate`, 用中性界面). 验收: 生成与翻译检查通过; 示例在 P3.7 的环境里跑通.
- [ ] P3.9 文档与声明: 文档站 `api/ai.md` 增加 `ai.locate` 一节 (参数, 结果, 错误码, 上限, 预检, 不可用的场合), 运行时支持表标明只 Rhino; d.ts (`AutoJs6-TypeScript-Declarations` 与 `AutoJs6-Plugin-Ace-Editor` 同步, 版本按宿主 `AGENTS.md` "关联项目" 的规则递增, Ace 跑 `:app:generateAutoJs6LspDeclarations`); 离线文档同步. 验收: 各仓库的生成与检查通过并分别提交.

### P4 3-Stone AI: 局域网明文 HTTP (批次 2, 依赖 P1, 与 P3 并行; 不改本文件, 结论写看板, 勾选由 P5 回填; 设备: 临时 AVD, 本机起一个 http 的 OpenAI 兼容假服务)

- [ ] P4.1 同步协议制品: 用 P1.5 的四份 AAR 更新 `libs/`, 记来源提交, 许可与哈希 (按该仓库 "Keep local API artifacts with their source and checksum" 的规则); 提供方声明协议范围 2.0 - 2.2. 验收: 构建自包含; 与 2.1 宿主 (当前公开的 6.8.0 或未含 P1 的调试包) 协商到 2.1 且行为不变 (设备或仪器用例).
- [ ] P4.2 地址策略与开关 (D4, D14, T19): 设置项, 确认框, 地址校验改走 `AiOriginPolicy`, 服务卡片的 "HTTP" 标记, 开关关闭后已保存明文服务的不可用状态. 验收: 单测覆盖 开 / 关 两种状态下的保存与加载, 允许范围内外的地址; 界面截图 (浅色 / 深色) 入证据.
- [ ] P4.3 网络层把关: 清单允许明文后由代码限制 (只有通过策略的地址才发明文请求; 重定向到其他主机即失败; 模型目录更新等其他请求不受影响). 验收: 单测用进程内 HTTP 服务覆盖 允许地址成功 / 界外地址在发出前被拒 / 302 到其他主机失败; 现有 HTTPS 路径的测试不变.
- [ ] P4.4 目录与协商 (T6): 明文服务的目标在 2.2 宿主下带明文标记, 在 2.2 以下不出现在提供方声明与目标目录里 (聊天页仍可用). 验收: 单测 + 一条设备用例.
- [ ] P4.5 设置迁移 (T20): 明文开关与明文服务进导出 / 导入; 导入后开关保持关, 明文服务显示为不可用直到用户打开开关. 验收: 单测.
- [ ] P4.6 文案与文档: strings (该仓库全部语言), changelog (10 种语言, 写在开发中的版本下), README 的 "联网与数据" 等受影响小节 (10 种语言). 验收: `generate_markdown.py --check` 与 `check_repository.py` 通过.
- [ ] P4.7 设备验收: 临时 AVD 上打开开关, 添加 `http://10.0.2.2:<端口>` 的假服务, 聊天页完成一次问答; 关掉开关后该服务不可用; 填 `http://example.com` 被拒. 验收: 证据入插件仓库, 路径记到附录 B.

### P5 3-Stone AI: 定位预设与 GUI 定位 (批次 3, 依赖 P1 与 P4; 本文件唯一写者, 回填 P4 的勾选; 设备: 临时 AVD; 模型环境见附录 A Q18)

- [ ] P5.1 预设模型与解析 (T17): 预设数据结构, 内置预设资产的格式, 解析方式 (点标签, JSON 点, JSON 框取中心, 动作调用里的点等, 以六个内置预设实际需要的为准) 与坐标约定四种, 图片预缩放, 输出统一为 T4 应答; 多个点 -> `multiple`, 拒绝标记 -> `refused`, 解析失败 -> `unparsed`. 验收: 纯函数单测, 每种解析方式与坐标约定都有 正常 / 多点 / 越界 / 垃圾输出 的用例.
- [ ] P5.2 模型开关与设置 (T18): profile schema 6 与迁移 (旧文档读入后映射为空); 服务详情页里每个模型的 "GUI 定位" 开关与预设选择 (按模型 ID 自动建议, 可改); 首次开启的说明; "默认定位模型" 设置; 上限两个值的设置 (D7). 界面遵循该插件的模型页设计 (3-stone D95 - D105) 与维护者的对话框偏好 (不常用项折叠, 不做又长又平铺的对话框). 验收: 迁移与策略单测; 截图 (浅色 / 深色).
- [ ] P5.3 提供方侧 (T2 - T5, T14): 目录按开关声明 `gui-grounding` 与预设 ID; 能力里的定位记录; 收到定位请求时按预设组装提示词, 重编码图片, 调后端, 解析并应答; 每分钟上限. 验收: 单测覆盖 请求形状不合 (多图, 带工具) 被拒 / 目标未开定位被拒 / 第 7 次在一分钟内被拒并在窗口滑过后恢复.
- [ ] P5.4 六个内置预设 (D9): MAI-UI, Qwen3.5, UI-TARS-1.5-7B, Doubao Seed, GUI-Owl-1.5, UI-Venus-1.5. 模板与输出格式取自各自的上游仓库或模型卡 (记来源链接与取用日期); GUI-Owl-1.5 与 UI-Venus-1.5 的坐标约定先补调研 (写 `notes/gui-grounding/research-09-*.md`). 能遵守拒绝指令的模型 (Qwen3.5) 的模板带验证界面拒绝指令. 验收: 每个预设有来自真实模型输出的解析样本单测 (样本来自 P6 的评测或上游文档示例); 许可与来源写进仓库的第三方说明.
- [ ] P5.5 打包应用入口 (T16): 运行时服务对非宿主调用方不声明 `gui-grounding`, 带定位标记的请求答权限拒绝. 验收: 单测 + 现有运行时访问用例不回退.
- [ ] P5.6 自定义预设与预检豁免 (D5, T13): 新建 / 编辑 / 删除自定义预设 (模板, 解析方式, 坐标约定, 预缩放规则), 模板校验 (必须含指令占位, 长度上限); "跳过验证界面预检" 开关 (默认关, 打开时确认框写明后果), 经目标信息的豁免标记传给宿主; 内置预设没有这个开关. 验收: 单测覆盖 内置预设永不豁免 / 自定义预设开关的持久化 / 目录里的豁免标记; 截图.
- [ ] P5.7 试定位页 (T21): 选图, 输入描述, 选模型, 显示返回的点 (叠加在图上), 结果类别, 耗时与模型原文; 不保存图片. 验收: 仪器测试用假后端覆盖 点 / 多点 / 无法解析 三种显示; 截图.
- [ ] P5.8 文案与文档: strings (全部语言), changelog (10 种语言), README 新增 "GUI 定位" 一节与数据去向说明 (10 种语言). 验收: 生成与仓库检查通过.
- [ ] P5.9 设置迁移 (T20): 模型 -> 预设映射, 默认定位模型, 上限, 自定义预设进导出 / 导入; 预检豁免不随导入生效. 验收: 单测.

### P6 预设复测与端到端联调 (批次 4, 依赖 P3 与 P5, 可与 P7 并行; 本文件唯一写者; 设备: 临时 AVD 经 `10.0.2.2` 访问本机模型服务; 模型环境见附录 A Q17 / Q18)

文件边界: `tools/gui-grounding/`, `docs/gui-grounding/evidence/`; 发现的缺陷只在 P3 (宿主 `A/locate/`, `R/`, `M/`) 与 P5 (插件预设) 的文件里修, 不碰 `J/core/plugin/agent/`.

- [ ] P6.1 评测工具 (T23): `tools/gui-grounding/locate_eval.py` 把样本推到设备, 由设备上的脚本逐张调用 `ai.locate` (按上限分多次运行, 不调高默认上限), 取回结果后在电脑上按标注框判定, 输出每个预设的 命中数 / 耗时中位 / 各类错误数. 验收: 工具对假提供方自测通过; 样本不入库, 获取与准备步骤写进工具说明.
- [ ] P6.2 逐预设复测 (D9): 能在本机跑的预设各跑 20 张定位样本与 2 张合成验证图 (预检开与豁免各一次); 云端预设 (Doubao Seed) 按 Q17 的结果处理. 验收: 本机可跑的预设命中不低于 research-05 同模型的数字减 1 (MAI-UI-2B >= 17/20, Qwen3.5-4B >= 16/20, UI-TARS-1.5-7B >= 16/20; 新增的两个模型以首次实测为基线); 合成验证图在预检开启时 2/2 被拦; 没能实测的预设在 README 与预设说明里标明. 数字回填附录 B.
- [ ] P6.3 缺陷修复与回归: P6.2 暴露的解析, 坐标, 预缩放问题在对应仓库修复并补单测. 验收: 修复后重跑受影响预设.
- [ ] P6.4 协商矩阵联调: 新宿主 + 新插件 (定位可用); 新宿主 + 已发布的 1.7.0 (`LOCATE_UNSUPPORTED_TARGET`, 文案指向升级插件); 公开版 6.8.0 宿主 + 新插件 (协商 2.1, 聊天与 `ai.ask` 不回退). 验收: 三种组合各有设备证据.

### P7 3-Stove Agent `ui_locate` (批次 4, 依赖 P3 与 P5, 可与 P6 并行; 不改本文件, 结论写看板, 勾选由 P8 回填; 设备: 临时 AVD + 一台真机做最后一条)

文件边界: 宿主 `PA/three-stove-agent-api/`, `J/core/plugin/agent/`; 3-Stove Agent 仓库. 宿主的定位管线只调用, 不修改 (要改先在看板登记并与 P6 协调).

- [ ] P7.1 Agent 契约与宿主桥 (T24): `three-stove-agent-api` 增加定位操作与版本协商 (旧 Agent 与旧宿主互不受影响); 宿主实现: 取图, 调定位管线, 返回设备坐标与截图尺寸, 被拦时返回对应的拒绝类别. 验收: 契约编解码单测; 宿主单测覆盖 成功 / 四种被拦 / 定位目标未配置.
- [ ] P7.2 工具与策略 (D13): `tools.json` 新增 `ui_locate` (`observe`, 只读; 预设里选了定位模型时才可用), `ToolPolicy` 与观察结果的格式 (坐标, 截图尺寸, 提示点击需要 `gesture` 组的 `ui_click_xy`); 提示词目录说明何时用它 (节点引用与 OCR 都找不到目标时). Stove D37 不变. 验收: JVM 单测; `gesture` 组关闭时模型收到的观察里没有可直接执行的点击途径.
- [ ] P7.3 设置与预算: Agent 预设里的 "定位模型" 选择 (来自宿主目录中声明 `gui-grounding` 的目标, 默认不选); 定位调用计入模型调用次数与时长预算; 任务历史显示定位步骤但不保存截图; 新设置进导出 / 导入. 验收: JVM 单测; 截图.
- [ ] P7.4 文案与文档: strings (全部语言), 十语言 README 工具表与 changelog; 文档站 `ai.agent` 相关页的工具表. 验收: 各仓库的生成与检查通过.
- [ ] P7.5 真机用例: 一个无字图标界面的任务, 开启 `gesture` 组后由 `ui_locate` + `ui_click_xy` 完成一次 (确认框由维护者点); 关闭 `gesture` 组时任务以 "需要用户开启手势组或改用其他途径" 收尾. 验收: 证据入插件仓库, 路径记到附录 B.

### P8 收口与发布 (批次 5, 依赖 P6 与 P7; 本文件唯一写者, 回填 P7 的勾选; 设备: 一台真机 + OnePlus 63751f63 做 ColorOS 冒烟, 系统确认框由维护者点)

- [ ] P8.1 文档改写 (D15): "视觉脱困" 页改为以 `ai.locate` 为主 (配置 3-Stone AI 的步骤, 示例, 错误码处理, 上限与预检说明), http 做法保留为一小节; 与 P3.9 的 `api/ai.md` 互相链接; 离线文档同步.
- [ ] P8.2 changelog 合并校对: 宿主 v6.8.1, 3-Stone AI 与 3-Stove Agent 的开发中版本, 同一功能的多条合并为最终行为, 10 种语言一致, 重新生成.
- [ ] P8.3 红线复核: 对照第 4 节逐条给出证据 (测试名或设备证据的路径), 特别是 结果不含模型原文 / 多点报错 / 打包应用两头拦 / 导入不带开明文与豁免 / 日志不含图片与指令 / 四个开关默认关. 产出 `docs/gui-grounding/evidence/P8.3-redline-review-<日期>.md`.
- [ ] P8.4 真机全链路: 宿主调试包 + 3-Stone AI 候选包, 从开启开关到脚本调用成功走一遍; 预检命中, 支付应用拦截 (用设备上已有的清单内应用, 没有则写明未覆盖), 上限各触发一次; 试定位页; 明文服务经 Tailscale 或局域网地址连通一次. 证据入库.
- [ ] P8.5 3-Stone AI 发布 (D16, T25): 版本号按 D16; 正式包冒烟 (含一次真实定位请求); Release 说明请维护者预览, 同意后推送, 打标签, 建 Release, 登记官方索引.
- [ ] P8.6 3-Stove Agent 发布 (版本号见附录 A Q20): 最低宿主版本提高到含 P7.1 的构建; 流程同 P8.5.
- [ ] P8.7 清理与交接: 临时 AVD, 设备上的测试文件, 模型权重缓存 (`E:/.cache/gui-grounding-eval/`) 清理; 各仓库未推送提交清单与 api-coverage 待桥接项写入看板.

## 附录 A 待决事项与拍板结果

编号从 Q17 起 (Q1 - Q16 即 D1 - D16). 项目停止维护后, Q17 - Q20 不再拍板. 格式: `- Q编号 [状态] (来源) 问题 | 选项: A (推荐, 是否已先行) / B | 影响条目 | 改选返工`.

- Q17 [未决, 不再拍板] (立项) Doubao Seed 预设用什么实测 | 选项: A (推荐) 维护者在测试机的 3-Stone AI 里配置一个火山方舟服务, 评测时发约 22 次请求 / B 不实测, 按官方文档实现, 预设说明里标 "未经实测" / C 首版不放 Doubao Seed 预设 | 影响 P5.4, P6.2 | 不阻塞批次 1 - 2; 批次 3 开工前要定. 改选返工: A -> B 无, B -> C 删一个预设与文案
- Q18 [未决, 不再拍板] (立项) 预设复测的模型环境 | 选项: A (推荐) 本机 CPU + llama.cpp, 重新下载 GGUF (MAI-UI-2B 2.28 GB, Qwen3.5-4B 3.41 GB, UI-TARS-1.5-7B 5.54 GB, 另加 GUI-Owl-1.5 与 UI-Venus-1.5 的小规格, 合计约 15 - 20 GB), 放 `E:/.cache/gui-grounding-eval/`, 主题结束时删除; 下载前逐项列出文件并经同意 / B 维护者提供带显卡的机器或可用的推理端点 / C 只实测云端能调到的模型, 其余标 "未经实测" | 影响 P5.4, P6 | 不阻塞批次 1 - 2. 改选返工: 只影响评测耗时与覆盖面
- Q19 [未决, 不再拍板; 本文件按 A 写] (立项) 自定义预设的预检豁免在 3-Stove Agent 的 `ui_locate` 路径是否生效 | 选项: A (推荐) 不生效, Agent 路径始终预检 / B 与脚本路径一致 | 影响 P7.1 | 不阻塞批次 1 - 3. 改选返工: 宿主桥里一个条件, 约 15 分钟
- Q20 [未决, 不再拍板] (立项) 3-Stove Agent 的版本号 (1.4.1 开发中, 尚未发布) | 选项: A (推荐) `ui_locate` 并入后把开发中的版本改为 1.5.0 一并发 / B 先发 1.4.1, `ui_locate` 另发 1.5.0 | 影响 P7.4, P8.6 | 不阻塞批次 1 - 3. 改选返工: changelog 版本键与一张发布卡

## 附录 B 设备与数字 (各阶段回填)

| 项目 | 设备或环境 | 构建 | 数值 | 条目 |
|---|---|---|---|---|
| 立项前 spike: MAI-UI-2B | i5-12400, 无显卡, llama.cpp b11777 | - | 18/20, 中位 16.1 s | research-05 |
| 立项前 spike: Qwen3.5-4B | 同上 | - | 17/20, 中位 24.2 s; 拒绝指令 2/2 | research-05 |
| 立项前 spike: UI-TARS-1.5-7B | 同上 | - | 17/20, 中位 35.4 s | research-05 |

## 附录 C changelog 草稿 (简体中文; 原定各阶段写入时按各仓库的更新日志规范定稿并同时写全 10 种语言; 没有写入任何仓库的 changelog)

宿主 v6.8.1 (原定):

- feature: ai.locate 方法, 用于把图片与一段描述交给已开启 "GUI 定位" 的视觉模型并取得目标在图片中的坐标 (需要 3-Stone AI 插件; 仅返回坐标, 不执行点击; 打包应用中不可用) (参阅 项目文档 > ai.locate)
- improvement: ai.catalog 返回的目标信息增加 GUI 定位与明文连接的标记

3-Stone AI (开发中的版本):

- feature: 模型支持开启 "GUI 定位" 并选择定位预设, 供 AutoJs6 的 ai.locate 使用 (需要 AutoJs6 6.8.1 或更高版本)
- feature: 支持自定义定位预设, 并提供 "试定位" 页面核对模型与预设的配置
- feature: 设置增加 "允许连接本机与局域网的 HTTP 服务" 选项 (默认关闭), 开启后服务地址可填写回环与私有网段 IP 的 http 地址

3-Stove Agent (开发中的版本):

- feature: ui_locate 工具, 用于在节点引用与文字识别都找不到目标时由定位模型给出屏幕坐标 (需在预设中选择定位模型; 点击仍需开启手势组并逐次确认)

## 附录 D 文件地图 (计划, 阶段完成后回填实际路径)

- 协议: `PA/ai-common-api/` (来源规则), `PA/ai-provider-api/` (能力, 定位标记, 应答校验, 目录策略), `test-apps/ai-provider-conformance/`
- 宿主定位管线: `A/locate/` (图片准备, 坐标还原, 预检, 敏感应用, 运行计数), `R/` (参数映射与运行时), `M/Ai.kt` (入口)
- 宿主资产: 验证界面关键词表, 支付应用清单 (位置由 P3 定, 尽量不进打包应用)
- 工具与证据: `tools/gui-grounding/`, `docs/gui-grounding/evidence/`; 契约 `docs/gui-grounding/CONTRACT.md`
- 3-Stone AI: 预设 (`S/` 下新子包), profile schema 6 (`S/profile/`), 提供方 (`S/provider/`), 设置与试定位页
- 3-Stove Agent: `catalog/tools.json`, `ToolPolicy`, 预设设置; 宿主 `PA/three-stove-agent-api/`, `J/core/plugin/agent/`
