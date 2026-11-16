# 伴生包的 IDE 集成 (P9.6)

更新日期: 2026-11-16 (companion-p9-vscode). 适用: 命令行与库 `autojs6-companion` 1.1.0 (命令行仓库 `788ef49`), VSCode 扩展 1.3.0 (扩展仓库 `150f699` / `05e7e9a`). 路线图见 `docs/companion/ROADMAP.md` 第 5 节 P9, 决策 T46 - T48 与附录 C Q39 - Q41.

本文给 IDE 插件 (VSCode 扩展已实现, JetBrains 插件待对接) 写明三件事: 库与命令行的接口, VSCode 扩展的命令入口与选项, JetBrains 的对接点. 伴生包的格式见 `pack-format-v1.md`, 无人值守入口见 `docs/dev/companion-unattended-contract-v1.md`; IDE 不直接调用无人值守入口, 一律经命令行或库 (检查, 安装计划, 授权与口令处理都在那里, 与宿主同一判定).

## 1. 两种接法

| 接法 | 适合 | 前提 | 进度 | 结果 |
| --- | --- | --- | --- | --- |
| 库 (Node.js 进程内) | VSCode 扩展等运行在 Node.js 里的宿主 | 库要求 Node.js >= 22 (`engines`); 打进扩展 bundle 时实际下限见第 3.4 节 | 进度事件 (第 2.2 节) | 报告对象 (`InspectReport`, `DeployReport`, `BuildReport`) |
| 命令行子进程 | JetBrains 等不在 Node.js 里的宿主 | 电脑上有 Node.js >= 22 与 `autojs6-companion` (npm 全局安装或随插件附带) | stderr 的英文进度行 (不是稳定接口) | `--json` 写到 stdout 的 JSON 与退出码 |

两种接法的检查, 部署与制作是同一份代码 (命令行是库的薄封装), 结论相同. 输出, 消息与说明都是英语 (附录 C Q19 A); IDE 的界面文字按自己的本地化写, 库的英文汇总可原样放进输出窗口.

## 2. 库接口 (以命令行仓库 `docs/library.md` 为准)

完整说明在命令行仓库 `docs/library.md` (英文, 随 npm 包发布), 类型声明 `dist/index.d.ts`, 编译检查的用例 `test/types/usage.ts`. 稳定范围见 T46: 1.x 之内导出, 选项, 报告字段, 事件类型与字段只增不改, `test/fixtures/api/exports-1.1.0.json` 列出 1.1.0 的导出并由测试核对.

### 2.1 入口

| 函数 | 作用 | 对应命令 |
| --- | --- | --- |
| `inspectPackFile(file, { index? })` | 读包并校验; 给了 `IndexClient` 时与官方索引比对 | `inspect` (`--index`) |
| `deploy(options, env)` | 经 adb 部署到一台或多台设备 (并行), 每台一个 `DeviceReport` | `deploy` |
| `build(options, env)` | 从官方索引取插件并写出伴生包 (T45) | `build` |
| `companionEnvironment(options?)` | 生成 `deploy` / `build` 的环境: adb 路径, 进度事件监听, 进度文本回调 | - |
| `renderText` / `renderJson`, `renderDeployText` / `renderDeployJson`, `renderBuildText` / `renderBuildJson` | 与命令行相同的英文汇总与 JSON | `--json` |
| `exitCodeOf(error)` | 任意错误对应的退出码 (`EXIT`) | 退出码 |

另有底层导出 (`FileSource`, `readDirectory`, `inspectSource`, `IndexClient`, `PERMISSION_IDS`, `DEFAULT_ABIS` 等), 同样只增不改; VSCode 扩展用它们读包里的设置归档清单 (分类与插件设置的包名, 不读设置值) 与官方索引的插件列表.

### 2.2 进度事件

`companionEnvironment({ onEvent })` 收到的事件, 多台设备时按 `serial` 区分: `device` (设备的阶段与状态), `install` (宿主与插件的安装), `download` (索引下载), `inbox` (伴生包写入设备 inbox), `task` (无人值守任务的进度), `resolve` (`build` 解析插件), `write` / `check` (`build` 写包与自检). 事件只含包名, 版本, 大小, 计数与状态, 不含设置值与口令 (R4). 监听器抛出的异常被忽略.

### 2.3 要点

- 只有 ES 模块: CommonJS 宿主用 `await import('autojs6-companion')`.
- 没有运行时依赖; `deploy` 需要 adb (`companionEnvironment({ adb })`), `inspect` 与 `build` 不需要.
- 1.1.0 的 `deploy` 与 `build` 不能取消: 部署在每台设备都结束时结束 (等任务至多 `taskTimeoutMs`).
- 口令 (加密设置的密码) 以 `Buffer` 交给 `deploy` 的 `password`, 用完由调用方清零; 库从不打印它 (D9, R4).
- 插件设置的选择 (Q38 B) 是 `pluginSettings`: 省略为导入向导的默认勾选, 空数组为不导入, 否则为包名列表; 设备上的 AutoJs6 要有 `features` 中的 `plugins` (T44), 旧宿主时该设备失败 (退出码 30).

## 3. 命令清单

### 3.1 命令行

| 命令 | 用途 | 主要选项 |
| --- | --- | --- |
| `autojs6-companion inspect <包>` | 校验伴生包, 列出内容 | `--index` (与官方索引比对), `--json` |
| `autojs6-companion deploy <包>` | 经 adb 部署 | `-s <serial>` (可重复) / `--all`, `--host-apk`, `--latest` / `--offline`, `--no-plugins`, `--no-settings`, `--no-permissions`, `--no-files`, `--categories <ids>`, `--plugin-settings <名称>` / `--no-plugin-settings`, `--files skip\|overwrite`, `--password`, `--dry-run`, `--adb`, `--json` |
| `autojs6-companion build <输出>` | 从官方索引制作伴生包 | `--plugin <name[@code]>` (可重复) / `--plugins-file`, `--abi`, `--manifest-only`, `--settings`, `--permissions`, `--files-dir`, `--files skip\|overwrite`, `--host-apk`, `--name`, `--force`, `--json` |

退出码 (T25, 只增不改): 0 完成, 1 检查未通过, 2 用法, 3 文件不可读, 10 - 15 adb 与设备, 20 索引不可达, 21 下载失败, 30 某台设备部署失败, 31 部署留有未完成的项. 口令只经 `--password` 的不回显输入或环境变量 `AUTOJS6_COMPANION_PASSWORD`, 不进参数 (T38).

### 3.2 VSCode 扩展的命令 (1.3.0)

| 命令 id | 标题 (en / zh-cn) | 入口 |
| --- | --- | --- |
| `extension.companion.deploy` | Companion Pack: Deploy to Devices / 伴生包: 部署到设备 | 命令面板; 资源管理器里 `.aj6pack` 文件的右键菜单 |
| `extension.companion.inspect` | Companion Pack: Inspect / 伴生包: 检查 | 命令面板; 资源管理器里 `.aj6pack` 文件的右键菜单 |
| `extension.companion.build` | Companion Pack: Make / 伴生包: 制作 | 命令面板 |

命令面板执行时先选文件 (`showOpenDialog`, 过滤 `.aj6pack`); 从资源管理器执行时直接用所点的文件.

### 3.3 VSCode 扩展的选项与库参数的对应

部署: 检查伴生包 -> 勾选设备 (`adb devices` 中就绪的设备, 可多台) -> 菜单 (第一项 "部署", 第二项 "演练", 其下 "选项" 分组) -> 需要时输入加密设置的密码 -> 运行.

| 菜单项 | 取值 | 库选项 (`deploy`) | 命令行 |
| --- | --- | --- | --- |
| 部署 / 演练 | - | `dryRun` | `--dry-run` |
| 部署哪些部分 | 插件, 设置, 权限, 文件 (只列包里有的) | `plugins` / `settings` / `permissions` / `files` 为 `false` | `--no-plugins` 等 |
| 插件版本 | 包里的版本 / 官方索引的最新版 / 离线 | `latest` / `offline` | `--latest` / `--offline` |
| 设置分类 | 导入向导的默认勾选 / 多选 | `categories` | `--categories` |
| 插件设置 | 导入向导的默认勾选 / 不导入 / 多选 | `pluginSettings` (省略 / `[]` / 包名) | `--plugin-settings` / `--no-plugin-settings` |
| 已有的同名文件 | 按包的建议 / 跳过 / 覆盖 | `filePolicy` | `--files` |
| AutoJs6 安装包 | 包里的 (或设备上已装的) / 选一个 `.apk` (只接受官方签名) | `hostApk` | `--host-apk` |
| 加密设置的密码 | `showInputBox` 不回显; 留空跳过加密部分 | `password` (`Buffer`, 用完清零; 演练不传) | `--password` |

制作: 读官方索引 -> 多选插件 (可不选) -> 菜单 (第一项 "制作", 其下 "选项" 分组) -> 保存位置 (`showSaveDialog`) -> 运行; 写出后自动 `inspect`, 汇总写进输出面板.

| 菜单项 | 取值 | 库选项 (`build`) | 命令行 |
| --- | --- | --- | --- |
| 内嵌安装包 | 内嵌插件安装包 / 只列插件 (设备自己下载) | `manifestOnly` | `--manifest-only` |
| ABI | 多选 (默认 arm64-v8a) | `abis` | `--abi` |
| 设置 | 无 / 设备导出的设置归档或伴生包 | `settings` | `--settings` |
| 权限 | 无 / 多选 / 从伴生包或 JSON 文件读取 | `permissions` | `--permissions` |
| 文件 | 无 / 一个文件夹, 以及设备上已有同名文件时的建议 | `filesDir`, `filePolicy` | `--files-dir`, `--files` |
| AutoJs6 安装包 | 无 / 选一个 `.apk` | `hostApk` | `--host-apk` |
| 名称 | 一行, 至多 256 字节 | `name` | `--name` |
| (保存位置) | 已存在时由保存对话框确认替换 | `output`, `overwrite: true` | `<输出>`, `--force` |

检查: 结果的英文汇总 (与 `autojs6-companion inspect --index` 相同) 写进输出面板, 通知里给问题数.

### 3.4 VSCode 扩展的实现约定

- 输出面板 "AutoJs6 Companion Pack": 库的英文汇总与逐设备的进度行; 进度通知按设备显示阶段与百分比.
- 口令 (R4): `showInputBox({ password: true })`, 转成 `Buffer` 交给库, `finally` 中清零; 不写进输出面板, 日志, 设置与证据. 设备集成测试在结束时扫描 VS Code 的日志目录确认没有口令.
- 取消 (T48): 通知上的 "取消" 只停止等待, 不打断库; 设备上的部署继续到结束, 结果仍写进输出面板. 同一时间只跑一个伴生包任务, 第二个会被拒绝并提示.
- adb: 沿用扩展已有的 `autojs6.adb.path`; 找不到时提示并给 "打开设置".
- 库的引入 (Q41 A, T47): 库打进扩展的 CommonJS bundle (`esbuild.mjs` 的插件把库的 `version.js` 换成常量, bundle 中留有 `import.meta` 即构建失败), 运行时 `import('autojs6-companion')` 懒加载; 开发时以 `file:../AutoJs6-Companion-CLI` 引用 (devDependencies, 不随 vsix 收集 `node_modules`), 命令行发布到 npm 后改为版本号. `engines.vscode` 保持 `^1.75.0`: VS Code 1.82 起 (Node.js 18) 全部可用; 1.75 - 1.81 (Node.js 16, 没有 `fetch`) 上检查与不联网的部署照常 (部署自动离线, 输出里有说明), 制作提示需要 VS Code 1.82.
- 测试: 单测 `src/test/companion.test.ts` (`npm test`); 设备集成测试 `src/itest/companion/` (隔离的 VS Code 与自建模拟器, 用法见扩展 `roadmap.md` 第 8 节与 `runCompanionTest.ts` 文件头). 证据 `docs/companion/evidence/P9-vscode-2026-11-16.md`.

## 4. JetBrains 对接点

JetBrains 插件 (主题 jetbrains, 仓库 `AutoJs6-JetBrains-Plugin`) 运行在 JVM 上, 不能在进程内加载库. 本主题只登记对接点, 不实现 (P9.6); jetbrains 看板的登记由调度会话完成 (附录 C Q40 A).

- 建议接法: 子进程运行命令行, 加 `--json`, 读 stdout 的 JSON 与退出码; stderr 的英文行原样显示在工具窗口 (不解析). 不在 Kotlin 里重写校验与部署: 包格式, 安装计划, adb 授权与无人值守契约都已在命令行里与宿主对齐, 重写会出现两套判定.
- 命令行的定位: 优先让用户配置路径 (`autojs6-companion` 可执行文件, 或 Node.js 与包目录), 其次 PATH; 找不到时提示安装 Node.js 22 与 `npm install -g autojs6-companion`. 版本用 `autojs6-companion --version` 核对 (1.x 只增不改, 要求 >= 1.1.0 才有 `build` 与 `--plugin-settings`).
- adb: 传 `--adb <路径>`, 与插件已有的 adb 设置一致; 设备选择用 `-s` (可重复).
- 口令: 用 `JPasswordField` 一类的不回显输入, 只放进子进程的环境变量 `AUTOJS6_COMPANION_PASSWORD` (不放参数, 不进运行配置与日志), `char[]` 用完清零; 演练不传.
- 动作与选项: 与第 3.3 节的三张表一一对应 ("部署到设备", "检查", "制作"); 选项名与取值沿用命令行, 界面文字按插件自己的本地化写.
- 进度: 1.1.0 的命令行只在 stderr 打印英文进度行, 没有机器可读的进度流. 如果 JetBrains 的工具窗口要按设备显示进度条, 需要命令行增加只增的选项 (例如把第 2.2 节的事件按行输出为 JSON), 届时在本主题或 jetbrains 主题登记, 不改已有输出.
- 取消: 与 VSCode 扩展相同, 只停止等待 (T48); 结束子进程会让设备停在部分应用的状态, 不建议.
- 测试: 可复用命令行的 `scripts/e2e.mjs` (自建临时模拟器) 与样本 `test/fixtures/samples/`; 设备测试只用自建模拟器.
