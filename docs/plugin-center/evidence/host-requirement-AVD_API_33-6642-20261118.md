# 需要更高版本 AutoJs6 的插件: 不提示更新, 安装前先询问 (2026-11-18)

维护者 2026-11-18 反馈: 宿主 6640 上出现 "插件启用失败 (requiresHostVersion=6641, hostVersionCode=6640)", 原因是插件先于它所需的宿主版本发布. 要求插件中心不提示高于宿主版本的插件更新; 未安装的插件经选择题定为 "保留条目, 安装前拦截". 不属于 ROADMAP 的条目. 提交: `712a23856` (代码, 11 种语言文案, 测试), `fbdad1945` (changelog 10 种语言).

## 现状核对

- 官方索引每个条目只列最新一个发行, `requiresHostVersion` 记在条目上, 描述的就是这个发行.
- 2026-11-18 索引中要求 6641 的条目共 6 个 (Java Libraries, 3-Chime Alarm, 3-Paper PDF, 3-Prism Camera, 3-Slate Studio, 3-Tally Sheet), 都从 1.0.0 起要求 6641, 因此 6640 宿主上的现象主要来自全新安装后自动启用失败.
- 本次改动只对包含它的宿主生效 (6.8.1 起). 已发布的 6.8.0 (6640) 不受影响, 那 6 个插件在 6.8.1 发布前仍会出现原现象; 要让 6.8.0 现在就看不到, 只能在索引一侧处理.

## 做法

- `PluginHostRequirementPolicy` 集中判断: 条目的要求用于它列出的发行, 不用于条目未列出的已安装版本, 也不用于 APK Builder 兼容矩阵选中的配套发行.
- 更新: `PluginReleaseTargetPolicy.resolve` 增加 `isSupportedByHost`, 需要更高宿主的发行不作为更新目标. 列表行的更新行, "可更新" 徽标, "全部更新" 与更新包预下载都取自同一条目数据, 因此一并不包含.
- 已安装的插件: 先按插件自身声明判断; 没有声明时, 索引的要求只用于它列出的那个 versionCode. 此前会把最新发行的要求套用到没有自身声明的已安装旧版本并将其关闭.
- 未安装的插件: 条目照常显示. 从列表行或详情安装时, `PluginInstallCompatibilityPrompt` 在下载之前先询问 (插件名, 要求与当前的 versionCode; "取消" / "继续"), 排在 ABI 与页大小提示之前. 已下载的安装包再次安装时不重复询问.
- 插件安装向导: 行内副标题加 "需要更高版本的 AutoJs6", 复选框不可用, 预设配置与外部请求都不会勾选它; 仍想安装的在列表行或详情操作.

## 环境与结果

- 宿主 debug 6.8.1 (6642), x86_64, 在共享工作区构建.
- 预置 `AVD_API_33` (`-read-only -no-snapshot`, emulator-5570, 用完即关).

| 运行 | 结果 |
|---|---|
| `PluginHostVersionPromptDeviceTest`, 英文界面 | 3 / 3 通过 (5.1 s) |
| `PluginHostVersionPromptDeviceTest`, 中文界面 | 3 / 3 通过 (15.5 s), 取证用例按设计跳过 |
| `holdsThePromptOnScreenForAScreenshot` (`-e hostPromptHoldMs 26000`), 中文界面 | 1 / 1 通过 |
| 单测 `org.autojs.autojs.core.plugin.center.*` + `StaticReferenceGuardTest` | 81 类 448 例, 0 失败 (新增 9 例) |
| `check_translations.py`, `generate_markdown.py --check`, `ascii_punctuation_check.py` | 通过 |

设备测试断言: 未安装且要求高于当前宿主时出现对话框, 内容与格式化后的文案一致, "取消" 后不继续, "继续" 后继续一次; 已安装, 要求已满足或没有要求时不出现对话框并立即继续; 向导行的副标题, 复选框与勾选结果如上.

未覆盖: 真实索引条目经列表行点按安装的整条路径 (开发版宿主 6642 高于索引里的全部要求, 碰不到这类条目), 以及 "全部更新" 横幅数量的界面表现 (由 `PluginReleaseTargetPolicyTest` 与 `PluginUpdatableSet` 的既有用例间接覆盖).

## 截图

- `host-requirement-AVD_API_33-6642-20261118-prompt-zh.png` (640 px): 中文界面下的安装前提示, 插件名为演示用的 "3-Chime Alarm", 要求 6643, 当前 6642.
