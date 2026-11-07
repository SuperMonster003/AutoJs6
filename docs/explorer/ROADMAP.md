# 文件管理器精进路线图 (explorer)

更新日期: 2026-11-07 (15:40 维护者追加 7 项需求 -> D14 - D22, T19 - T25, 阶段 P6 - P8, Q18 改选 (b), Q20 - Q26 已决, P5 推到最后 (调度会话 P0.2); 设置页 "竖屏列数" / "横屏列数" 合并为一项 "列数", 说明移到 "了解更多" (维护者指示, 附录 B Q19, explorer-p4b, a573ed2f5a); P4.6-P4.8 列数选项完成 (explorer-p4b, 2da041eee8), Q13-Q17 已决, 新登记待决 Q18; P4.1-P4.5 完成 (explorer-p4, 8cbea453d5), Q12 已决; 2026-11-06 立项: 三轮选择题 12 项决策 D1-D12 已定, 阶段 P0-P5 共 27 条; 同日 P1.1-P1.6 完成 (explorer-p1, aef7d5b35d), 新登记待决 Q8-Q10; explorer-p2 登记的 Q7 同步到附录 B; P2 / P3 完成 (explorer-p2 / p3 / p3b))

本文是 AutoJs6 宿主文件管理器 (主界面 "文件" 页与其复用处) 的可执行状态表, 覆盖四件事: 全新安装时默认脚本工作目录的自动创建与权限提示; "目录访问" 对话框与错误面板的重做; 路径行下拉面板的精简, "特权编辑备份" 的命名与解释, 以及宽屏适配; 新增收藏夹与最近访问. 依据是 2026-11-06 维护者经三轮选择题确认的 12 项决策 (第 2 节), 记录现状证据 (第 1 节), 派生技术决策 (第 3 节), 红线 (第 4 节), 阶段任务 (第 5 节) 与附录 (面板结构对照, 待决事项, 证据等级, 设备矩阵, 文件地图, 文案清单).

使用方式:

1. 每次会话开始时, 从第 5 节选取未完成条目, 按阶段顺序推进; 条目完成后勾选 `[x]` 并追加证据 (提交 hash / 测试类名 / 设备型号与 API). 证据等级见附录 C.
2. 第 2 节固定决策不再重新讨论; 第 3 节派生决策可在标注的推翻点之前推翻, 之后视同固定; 附录 B 待决事项在进入对应阶段前由维护者拍板 (调度会话用选择题提问), 结果回填到第 2 节或第 3 节.
3. 涉及字符串资源的条目同时写全 11 个 values 目录; 涉及 feature / improvement 的提交同时写全 `.changelog/lang_*.json` 10 种语言并重新生成 Markdown (`.claude/rules/all-languages.md`); 全部语言只用 ASCII 标点.
4. 宿主仓库只本地提交, 不推送 (推送策略见记忆); 共享工作区里只提交本条目的文件, 语言文件有他人未提交改动时只暂存自己的 hunk.
5. 调度看板: `D:/idea-projects/.claude/boards/explorer.md`. 子会话完成时把结论追加到看板 "子会话结果" 区.

---

## 1. 现状与证据 (基线 `master@7312ff6691`, `VERSION_NAME=6.8.1`, `VERSION_BUILD=6640`)

### 1.1 默认工作目录

- 目录名由各语言的 `default_value_working_directory` 决定, 共 11 个 values 目录: Scripts (values, en, es, fr), 脚本 (zh), 腳本 (zh-rHK), 指令碼 (zh-rTW), スクリプト (ja), 스크립트 (ko), Сценарии (ru), نصوص (ar).
- `WorkingDirectoryUtils.determineIfNeeded` (`MainActivity` 启动时调用, 主线程) 只在首次启动 "选定" 目录: 在各语言默认目录中取最近修改的非空目录, 都不存在则取当前语言的目录名写入 `ExplorerKeys.WORKING_DIRECTORY`; 从不创建目录. 设置层唯一的创建点是导入向导的部署项 `CreateWorkingDirectoryItem` (`core/pref/deploy/DeploymentItems.kt`, 只在导入设置时运行).
- 全新安装的实际表现: 文件页读 `/storage/emulated/0/Scripts` 失败 (`ExplorerDirectoryAccessException.Reason.NOT_FOUND`), `ExplorerView.refreshCurrentPage` 的失败分支隐藏列表, 显示 `explorer_access_error` 面板 (文案 `text_explorer_access_missing` + "刷新" + "目录访问" 两个无边框按钮), 点 "目录访问" 弹四选对话框. Android 11+ 未授予 "全部文件访问" (`AllFilesAccessPermission.has()`) 时无法在共享存储根创建目录, 所以对话框反复出现.

### 1.2 目录访问对话框与错误面板

- `ExplorerDirectoryAccessUi.showOptions`: `MaterialDialog.Builder.items(...)` 四个纯文本项 (标准访问 / 全部文件访问 / Shizuku / Root), `content` 为路径 + `text_explorer_access_hint` 一段 50 余字的说明; 没有当前项高亮, 没有可用性状态, 没有宽度上限 (`DialogUtils.showAdaptive` 只处理悬浮窗类型).
- 授权回调: `onWindowFocusGained` 在等待的 "全部文件访问" 或 Shizuku 授权到位后切换访问模式并刷新; 权限向导 `PermissionWizardRunner.requestAllFilesAccess` 另有一套流程, 授权后只提示, 不创建目录.
- 可用性接口: `AllFilesAccessPermission.has() / request()` (Android 10 及以下回落到旧存储权限 `requestLegacyStoragePermissions`), `ShizukuPermission.has()`, `WrappedShizuku.isRunning()`, Root 走 `PrivilegedAccessMode.ROOT` (不预检查).

### 1.3 路径行下拉面板 (`ui/explorer/ExplorerPathMenu.kt`, 454 行)

- 由 `ExplorerView` 创建, 锚在 `explorer_path_row` 下方; 宽度 = 路径行宽 - 16dp (上限为窗口宽 - 16dp), 所以横屏与平板上整行撑满; 高度按内容, 超出可滚动.
- 现有顺序: 导航行 (后退 / 前进 / 上级 / 刷新) / 路径行 (主目录 / 复制路径 / 设为工作目录) / "Storage" 标题 / 存储条目 (根目录, 内部存储, 可移动卡, 带用量条, IO 线程加载) / Android/data 与 Android/obb 两个带锁图标的按钮 / "访问方式" 行 / "Display options" 标题 + "All settings" 按钮 (打开整个设置页) / 隐藏文件开关 / 扩展名行 / "Edit backups" 行.
- 面板在所有 `ExplorerView` 宿主里出现: 主界面文件页 (`ui/main/scripts/ExplorerFragment.kt`, surface `MAIN_FILES`), 文件选择对话框 (`ui/filechooser/FileChooseListView.java`), 悬浮窗脚本列表 (`ui/floating/CircularMenu.java`), Tasker / 桌面小部件的脚本选择 (`external/tasker/TaskPrefEditActivity.kt`, `external/widget/ScriptWidgetSettingsActivity.java`).

### 1.4 "Edit backups"

- `PrivilegedBackupUi` 显示 `PrivilegedBackupManager` 的记录: 用 Shizuku / Root 编辑文件前自动保存的副本 (事务级, 含失败与中断的保存), 保留策略默认 5 版 / 64 MB (`RetentionPolicy`), 对话框有 "保留策略" / "清理" 两个按钮. 入口三处: 下拉面板行 (`text_privileged_backups`, 无副标题), 文件行菜单 (`R.id.explorer_privileged_backups`, 序号 7), 编辑器保存详情 (`EditorFileService`). 字符串 `text_privileged_backups` 的值 "Edit backups" 没有解释含义.

### 1.5 宽屏

- 资源目录只有 `layout-land` / `layout-sw400dp-land` (都只含 `activity_about.xml`), 没有 sw600dp 资源; `ResourceQualifiers.kt` 只服务布局推断器.
- 文件列表 `GridLayoutManager(context, 2)`: 文件与分类行占 2 格, 目录占 `mDirectorySpanSize` (默认 2, `CircularMenu` 也设 2), 实际为单列满宽; 平板横屏上每行 1000dp 以上, 名称在最左, 操作按钮在最右.
- 对话框 (`MaterialDialog`) 没有宽度上限, 平板上 "目录访问" 对话框接近整屏宽. (P4 更正: material-dialogs 本来就按 `md_dialog_max_width` 限宽, 小米平板竖屏 496dp / 横屏 564dp, 见附录 B Q12.)

### 1.6 可复用先例

- 工作目录历史: `MiscStateKeys.WORKING_DIRECTORY_HISTORY` (`StateKey.json`, `SettingsJson.STRING_LIST`), 读写在 `WorkingDirectoryUtils.history`.
- 编辑器动作收藏: `ui/edit/keyboard/AceActionFavoritesDialog.kt` (自定义列表对话框).
- JSON 设置键: `SettingKey.Json` (先例 `ApkBuildKeys.PROFILES`, `EditorKeyboardKeys.SYMBOLS_PROFILES`), 分类 `SettingCategory.EXPLORER` 对应导出向导的 "文件管理器" 分类 (`docs/settings/ROADMAP.md` 附录 A.1); 新键必须进 `docs/settings/inventory.md` (`py -3.12 -I tools/settings/inventory.py`, `--check` 会重写 inventory.md / defaults.md / baseline json, 只验证时把输出指向 scratchpad).
- 设置页 "文件管理器" 分类: `res/xml/fragment_preferences.xml` 第 132-143 行 (回放历史开关 + 清除动作 `ClearExplorerPlaybackHistoryPreference`).
- 自定义列表对话框: `PrivilegedBackupUi` (`MaterialDialog.customView` + `RecyclerView`), `ui/dialog/InfoDialog.kt`.
- 纯逻辑单测: `app/src/test/java/org/autojs/autojs/ui/explorer/` 下 17 个测试类 (JUnit4, 无 Robolectric), 例如 `ExplorerListLayoutTest`, `ExplorerStorageCatalogTest`, `ExplorerNavigationHistoryTest`.
- 文件行菜单: `res/menu/menu_script_options.xml` (18 项) 与 `menu_dir_options.xml` (12 项, 含 "设为工作目录"), 处理在 `ExplorerView.onMenuItemClick` 与 `ExplorerBuiltInActionHandler`.

### 1.7 关联会话

- 宿主工作区有其他会话在改 `.changelog/lang_*.json`, `.readme/README-*.md`, `README.md`, `app/src/main/assets-app/doc/CHANGELOG-*.md` (6.8.1 的已有条目), 本路线图的子会话按第 4 节红线只暂存自己的 hunk.

---

## 2. 固定决策 (2026-11-06 三轮选择题, 不再重新讨论)

| 编号 | 决策 | 含义与边界 |
| --- | --- | --- |
| D1 | 默认工作目录有权限就创建 | 三个时机都创建: (a) 首次启动 `determineIfNeeded` 选定目录后; (b) 权限向导或目录访问流程授予 "全部文件访问" (Android 10 及以下为旧存储权限) 后补建; (c) 文件页读到工作目录缺失且已有权限时静默创建并刷新. 有权限时不再出现 "目录不存在" 面板. 只创建存储在 `ExplorerKeys.WORKING_DIRECTORY` 的目录 (默认目录或用户设定的目录), 且仅当它位于共享存储内 (`WorkingDirectoryUtils.isInternalStoragePath`). |
| D2 | 无权限时重做错误面板 | 工作目录缺失且无权限时, 面板文案改为 "需要全部文件访问权限才能创建并浏览 <路径>", 主按钮 "授予权限" 直接发起系统授权 (`AllFilesAccessPermission.request()`), 返回后自动创建并刷新; 次按钮 "目录访问方式" 保留 Shizuku / Root 路径. 不再默认弹四选对话框. |
| D3 | 目录访问对话框改为图标卡片列表 | 每项: 图标 + 标题 + 一行说明 + 状态标签 (当前 / 已授权 / 未安装或未运行 Shizuku / 未检测到 Root), 当前项高亮, 不可用项灰显但可点 (点了说明原因); 路径单独一行可复制; 原长段落拆到各项说明里; 宽屏上对话框宽度上限 560dp. |
| D4 | 收藏夹收目录与文件 | 手动加入 (文件行 / 目录行长按菜单 "收藏", 路径行 "收藏当前目录"); 记录绝对路径 + 显示名 (可改); 上限 50 条; 存为 `ExplorerKeys` 的 JSON 设置键, 归入设置导出的 "文件管理器" 分类; 文件收藏点开等同单击文件行. |
| D5 | 收藏夹放在下拉面板 | 面板新增 "收藏" 区, 在存储条目上方; 首行固定为工作目录 (home 图标, 不可删); 其余每行 图标 + 名称 + 缩短路径, 长按可重命名 / 删除 / 上移; 空时显示一行提示 "长按文件或目录可加入收藏". 不增加常驻控件. |
| D6 | 面板去标题, "更多" 折叠, 保留设置入口 | 顺序: 导航行 / 路径行 / 收藏区 / 最近区 / 存储条目 (不要 "Storage" 标题) / 访问方式 / 隐藏文件开关 / 扩展名 / 展开行 "更多" (默认收起, 记住展开状态): Android/data, Android/obb, 特权编辑备份, 末尾一行 "文件管理器设置" (直达设置页 "文件管理器" 分类). 去掉 "Display options" 标题与 "All settings" 按钮. |
| D7 | 宽屏: 限宽面板 + 多列列表 | 面板固定 360dp 宽, 右对齐锚在 "更多" 按钮下方 (窄屏不变); 文件列表在可用宽度 >= 600dp 时按宽度自适应 2-3 列 (每列最小 300dp, 分类标题仍整行); 对话框宽度上限 560dp. 不做常驻侧栏. |
| D8 | "Edit backups" 改名 + 副标题 | 行标题改为 "特权编辑备份", 副标题 "用 Shizuku / Root 编辑前自动保存的副本"; 对话框顶部加同样说明与当前保留策略 (5 版 / 64 MB); 没有 Shizuku / Root 授权时该行灰显并注明原因. 不加设置页入口. |
| D9 | 最近访问: 目录 + 文件, 随设置导出 | 记录导航到过的目录与打开过的文件 (编辑 / 运行 / 预览), 各保留最近 10 条, 按时间倒序; 面板 "最近" 区在收藏区下方, 默认显示 5 条, 可展开 / 清空; 条目长按可 "加入收藏" / 移除; 路径已不存在的条目显示时自动剔除; 设置页 "文件管理器" 加开关 (默认开); 存为 `ExplorerKeys` 的 JSON 设置键, 与收藏一起归入 "文件管理器" 导出分类. |
| D10 | 全部进 6.8.1 | 所有条目的 changelog 记在 `v6.8.1` (feature 2 条: 收藏夹, 最近访问; improvement 约 5 条: 工作目录自动创建与权限面板, 目录访问对话框, 面板精简, 宽屏, 特权编辑备份命名). |
| D11 | roadmap + 看板 + 调度会话 | 本文件 + `.claude/boards/explorer.md`; 立项会话 (local_fa7dc4dd-bb61-4214-bb34-15959f6517fc) 作为调度会话分批发卡片, 子会话用 claude-opus-5-5; 批次见第 5 节. |
| D12 | 验收设备 | 宽屏: 小米平板 968e9f18 (Android 15); 窄屏: XQ-AT72 (QV710AF65F, Android 12); 全新安装 (无权限 -> 授权 -> 自动建目录): 临时 AVD API 30 与 API 35 各一台, 用完删除; ColorOS: OnePlus 63751f63 (Android 15) 只删 Scripts 目录复现缺失, 不清数据. 真机测完装回原包并核对 md5. |
| D13 | 列数选项 (2026-11-07 09:30 维护者追加, 附录 B Q13 - Q16 全选推荐) | 主界面文件页的文件列表可分别为竖屏与横屏设定列数: 自动 (默认) / 1 / 2 / 3 / 4. 入口两处, 同一对设置键: 路径面板显示选项区 (隐藏文件 / 文件扩展名之后) 的 "列数" 行 (副标题为当前值, 两个方向都自动时为 "自动 (竖 2, 横 3)" 及实际列数, 否则如 "竖 2, 横 4"; 点开对话框两组单选, 选中立即重排) 与设置页 "文件管理器" 分类的 "列数" 项 (一项对应两个键, 副标题与面板行相同, 点按打开同一对话框, 回到文件页生效; 附录 B Q19, 此前为 "竖屏列数" / "横屏列数" 两个列表项); 两个键随 "文件管理器" 分类导出. 自动仍按每 300dp 一列, 上限由 D7 的 3 提到 4 (列表 >= 1200dp 才 4 列, 小米平板横屏 1152dp 仍 3 列). 手动 1 - 4 原样生效, 窄屏不设最小列宽 (手机竖屏选 4 就是 4 列); 行放不下时先把行内按钮 (查看 / 安装 / 运行 / 编辑 / 信息) 收进 "更多" 菜单顶部, 再按 文件名 > 文件大小 > 修改日期 > 左侧图标 的优先级从低到高依次隐藏, 文件名始终保留 (附录 B Q17, 2026-11-07 10:33 追加). 自动列数与窄行规则的说明放在对话框选项菜单的 "了解更多" 与设置项长按中, 副标题与对话框正文不再写提示 (Q19). 横屏 = 列表区域宽 > 高, 尺寸变化时重算 (分屏 / 多窗口按自身形状). 只有主界面文件页读手动值并显示 "列数" 行; 文件选择对话框, 悬浮窗脚本列表, Tasker 与小部件的脚本选择仍走自动. |
| D14 | 面板 "更多" 展开后滚到末尾 (2026-11-07 维护者追加, 需求 1) | 点 "更多" 展开 Android/data / Android/obb / 特权编辑备份 / 文件管理器设置 后, 面板内容自动滚到列表末尾, 展开的内容不留在屏幕外. |
| D15 | 特权编辑备份对话框整理 (需求 2) | "保留规则" 与 "清理过期备份" 全部移到对话框标题栏右侧的 "更多" (三点) 菜单; 正文的内边距, 字号, 行距与 MaterialDialog 一致 (标题 20sp, 正文按主题 14 / 16sp, 内容区左右 24dp), 不再自定一套. |
| D16 | 面板不自动收起 (需求 3) | 点 "访问方式", "特权编辑备份", "文件管理器设置", "列数" 等打开对话框或设置页的行时, 面板不收起; 对话框或设置页关闭后面板仍在, 保留原状态 ("更多" 是否展开, 滚动位置, 所在二级页). 选目录 / 存储条目 / 导航按钮等会改变当前路径的操作仍收起. |
| D17 | 收藏夹与最近访问改为二级页 (需求 4; 附录 B Q21 (a) / Q23 (a) / Q24 (a)) | 面板主页不再平铺收藏区与最近区, 改为两个按钮 "收藏夹" 与 "最近访问" (第 8 / 9 位, 见 D19); 点按在同一面板内切到二级页: 顶部 返回 + 标题 + 右上 三点菜单 (使用说明, 清空, 点击行为, 收藏当前目录 / 取消收藏 (收藏夹), 记录文件夹 (最近访问)); 条目显示与文件列表一致的控制按钮与更多菜单; 长按拖动排序; 右滑置顶, 左滑移除, Snackbar 可撤销, RTL 镜像. 收藏夹去掉常驻的 "首页" 项; 原第 8 按钮 "收藏" 去掉; 文件 / 目录菜单项 "收藏" 改名 "添加收藏". 最近访问加设置 "记录文件夹" (默认不记录; 关闭时隐藏已有文件夹记录, 与 Q7 一致). 点击行为一项共用 (默认行为 / 跳转到文件位置 / 每次询问, 默认 每次询问): 文件夹的默认行为 = 进入该目录, 跳转 = 打开父目录并滚到该项高亮; 询问框带 "不再询问" 勾选, 勾选后把所选写入该设置. |
| D18 | 路径栏长按复制 (需求 5) | 顶部路径栏每一段都支持长按, 复制从根到长按落点那一段的完整路径, toast 提示已复制. |
| D19 | 面板按钮两排 (需求 6) | 顺序: 1 后退, 2 前进, 3 回到首页, 4 上级, 5 刷新 (第一排, 等分, 文字只一行, 超出 ellipsize, 11 种语言精简按钮文案); 6 复制路径, 7 设为工作目录, 8 收藏夹, 9 最近访问 (第二排, 分散对齐, 文字最多两行, 第二行下沉: 第一行永远在同一水平线上, 图标不因两行文字被压缩). |
| D20 | 文件菜单重构与自定义 (需求 7; 附录 B Q25 (a) 并补充) | "版本历史", "发送", "用其他应用打开" 移入子菜单 "更多"; 自定义菜单项: 设置子页 (长按拖动排序, 开关显隐, 分组 = 子菜单, 可新建 / 重命名 / 删除, 最多三级, "更多" 为预置分组, 插件项标注来源插件名与图标, 一键恢复默认), 入口 菜单 "更多 > 自定义菜单项" 与 设置页 "文件管理器" 分类, 配置存一个 Json 键并随设置导入导出. AutoJs4 两项 ("使用 AutoJs4 运行", "使用 AutoJs4 运行并对照") 来自 AutoJs4 Runtime 插件, 按 D21 与其他插件一致: 安装后是一级菜单项 "AutoJs4" (两项在二级), 未安装时不出现 (原 "安装 AutoJs4 Runtime" 菜单项一并去掉, 安装入口仍在插件中心). |
| D21 | 插件菜单注册规则 (需求 7; 附录 B Q22 (a) 并补充) | 契约加字段 "一级菜单名" (插件自定, 注册了文件菜单动作的插件必填; 没有注册动作的插件不需要), 插件的动作放在该一级菜单的二级; 旧协议 catalog 没有该字段时宿主按插件显示名建一级菜单, 旧插件不改也能用; 用户可在自定义菜单项里把插件动作拆到不同分组, 并能看到来源插件. AutoJs4 Runtime 的注册名为 "AutoJs4". 官方插件随后逐个升级 (P8). |
| D22 | 顺序与批次 (附录 B Q20 (a) / Q26 (a)) | 新需求先做, P5 验收放最后. 批次 5 = P6 (面板) 与 P7 (菜单) 并行, 文件集合见附录 E; 批次 6 = P8 (官方插件升级, 插件仓库可推送可发布); 批次 7 = P5. |

---

## 3. 派生技术决策 (可在推翻点之前推翻)

| 编号 | 决策 | 推翻点 |
| --- | --- | --- |
| T1 | 自动创建的判定抽成纯对象 `WorkingDirectoryAutoCreatePolicy` (输入: 存储值解码后的绝对路径, 是否在共享存储内, 目录是否存在, 是否有权限; 输出: 创建 / 跳过及原因), 执行函数 `WorkingDirectoryUtils.ensureExists()` 在 IO 线程 `mkdirs`, 三个时机 (D1) 都调用它; 创建失败只记日志, 不弹窗 (由文件页的面板承担提示). | P1.1 前 |
| T2 | 错误面板状态抽成纯对象 `ExplorerAccessErrorPolicy`: 输入 (异常原因, 页面路径是否为工作目录, 是否有存储权限, 是否为受限的 Android/data 或 obb 路径, API 级别), 输出三态之一: `PERMISSION_REQUIRED` (D2 的文案与 "授予权限" 主按钮), `MISSING` (现有文案 + "刷新" + "目录访问方式"), `FAILED` (现有文案, 受限目录附加提示 + "目录访问方式"). 面板布局改为 消息 + 主按钮 (填充式) + 次按钮 (无边框). | P1.2 前 |
| T3 | "授予权限" 后的回流复用 `ExplorerDirectoryAccessUi.awaitingAllFilesAt` 机制: `onWindowFocusGained` 发现权限到位就调用 `ensureExists()` 再刷新; 权限向导的 `requestAllFilesAccess` 授权成功分支也调用 `ensureExists()`. 不在任何地方静默申请权限 (保持 "Permission requests stay explicit"). | P1.2 前 |
| T4 | 对话框用 `MaterialDialog.customView` + 纵向 `LinearLayout` 四行 (不用 RecyclerView), 每行 48dp 图标区 + 标题 14sp + 说明 12sp + 状态标签 11sp; 可用性由纯对象 `DirectoryAccessOptionState` 计算 (输入: 当前模式, 是否有全部文件权限, Shizuku 是否运行与是否授权, Root 是否可用), 单测覆盖. 新图标 4 个矢量 drawable (`ic_explorer_access_standard / _all_files / _shizuku / _root`), 与 `ic_explorer_*` 同风格 (24dp, 单色, tint 由代码设置). | P1.3 前 |
| T5 | 收藏模型 `ExplorerFavoriteList` (`model/explorer/`): 条目 {path, name, directory, addedAt}; 按规范化路径去重; 上限 50, 到达上限时挤掉最早加入的一条 (按 addedAt) 并提示 (附录 B Q6 (b), 2026-11-06 拍板, 原默认为拒绝加入); 工作目录不存入列表, 显示时由面板固定在首行; 存储键 `ExplorerKeys.EXPLORER_FAVORITES` (`SettingKey.Json`, 资源名 `key_explorer_favorites`, 分类 EXPLORER). 收藏不因路径失效自动剔除 (附录 B Q4 默认), 显示时灰显并提示. | P2.1 前 |
| T6 | 最近访问模型 `ExplorerRecentList`: 条目 {path, directory, at}; 目录与文件各自上限 10; 显示前用注入的 `exists` 函数剔除失效条目并写回; 存储键 `ExplorerKeys.EXPLORER_RECENT_ITEMS` (`SettingKey.Json`, `key_explorer_recent_items`); 开关 `ExplorerKeys.EXPLORER_RECENT_HISTORY` (`SettingKey.Bool`, `key_explorer_recent_history`, 默认 true); 关闭开关时停止记录但保留已有记录, 设置页另加 "清除最近访问" 动作项. | P2.1 前 |
| T7 | 记录与展示的宿主范围 (附录 B Q2 (a), Q3 (b)): 主界面文件页 (`ExplorerFragment`, surface `MAIN_FILES`) 与悬浮窗脚本列表 (`CircularMenu`) 记录最近访问, 共用同一份列表; 由 `ExplorerView` 的显式开关 `recordsRecentItems` 决定 (两处宿主打开, 默认关), 不靠 surface 判断. 文件选择对话框 (`FileChooseListView`) 与 Tasker / 桌面小部件的脚本选择不记录. 面板的收藏区与最近区在所有宿主显示, 但只有打开开关 `pathMenuListsFiles` 的宿主 (同上两处) 列出文件条目, 选择类宿主只显示目录条目 (文件条目点开等同选中该文件的语义不明确). | P2.1 前 (Q2 / Q3, 已拍板) |
| T8 | 记录点只在 `recordsRecentItems` 打开的 `ExplorerView` 生效 (T7, Q3 (b)), 由纯对象 `ExplorerRecentRecordPolicy` 判定. 目录: 页面刷新成功后 (`refreshCurrentPage` 成功分支, 同一页面的原地刷新不重复写入), 只记 `ExplorerDirPage` 且非压缩包页 (`ArchiveExplorerPage`) 非特权项 (`PrivilegedExplorerItem`), 工作目录不记 (已固定在收藏区首行). 文件: 单击文件行 (含宿主单击 `dispatchHostItemClick` 与由插件或内置查看器打开) 与文件行主动作 (运行 / 编辑 / 预览按钮), 不记菜单里的复制 / 移动等操作, 也不记压缩包条目与特权项. 收藏区与最近区里点开文件等同单击文件行, 同样记录. | P3.4 前 (已按此实施) |
| T9 | "更多" 展开状态用记忆型键 `MiscStateKeys.EXPLORER_PATH_MENU_MORE_EXPANDED` (`StateKey.bool`, 默认 false, 不导出). | P3.1 前 |
| T10 | 列数策略抽成纯对象 `ExplorerColumnPolicy`: 输入列表可用宽度 (dp), 输出列数 = 宽度 >= 600 时 `clamp(floor(宽度 / 300), 1, 3)` (P4.6 起上限为 4, 并可由列数设置固定, 见 D13 / T17), 否则 1; `GridLayoutManager` 的 spanCount = 2 x 列数, 文件行占 2 格, 目录行占 `mDirectorySpanSize` 格, 分类行占满; 列数在 `onSizeChanged` 时重算 (横竖屏切换, 分屏); `ExplorerListLayout` 的纯模型不变. | P4.1 前 |
| T11 | 面板宽度: `min(360dp, 路径行宽 - 16dp)`; 宽屏时 x 坐标 = 路径行右边缘 - 面板宽 - 8dp (RTL 镜像), 窄屏保持现在的左对齐; 高度与动画不变. | P4.3 前 |
| T12 | 对话框宽度上限 560dp 只加在本路线图涉及的对话框 (目录访问, 特权编辑备份, 收藏重命名, 文件信息), 用 `ExplorerDialogWidth.apply(dialog)` 一个小工具在 `show` 后设置窗口宽度; 不改 `DialogUtils` 的全局行为. | P4.4 前 |
| T13 | 面板的区段用纯对象 `ExplorerPathMenuSections` 描述 (输入: 收藏列表, 最近列表, 是否展开更多, 宿主类型, 开关状态; 输出: 区段与行的有序列表), `ExplorerPathMenu` 只负责渲染; 单测覆盖 D6 的顺序与条件. | P3.1 前 |
| T14 | 设备验证脚本放 `tools/explorer/`: `device_fresh_install_check.py <serial>` (清数据 -> 启动 -> 读面板文案 (只读 `uiautomator dump`, 不代点) -> 用 `appops set ... MANAGE_EXTERNAL_STORAGE allow` 授权 (AVD / 调试包) -> 核对 Scripts 已创建且列表可见) 与 `device_explorer_check.py <serial>` (收藏 / 最近 / 面板结构的只读核对); 输出只保留每项通过 / 失败与关键数值. 真机上需要人工点按的授权停下来等维护者. | P1.5 前 |
| T15 | 字符串资源: 新增条目按 `name` 升序插入 11 个 `strings.xml`; `text_privileged_backups` 的值改为 "特权编辑备份" 对应译文 (键名不变, 三处入口同步改名); 省略号用 `...` 并加 `tools:ignore="TypographyEllipsis"`. | 不设 |
| T16 | changelog: 每个子会话为自己完成的条目写 10 种语言 (`.changelog/lang_*.json` v6.8.1, 放到与简体中文对应的位置), 运行 `.python/generate_markdown.py` 再生成; P5.3 统一校对与合并同一功能的连续记录. | 不设 |
| T17 | 列数设置 (D13): 键 `ExplorerKeys.EXPLORER_COLUMNS_PORTRAIT` / `EXPLORER_COLUMNS_LANDSCAPE` (`SettingKey.Enum`, 资源名 `key_explorer_columns_portrait` / `_landscape`, 候选 `key_explorer_columns_auto` / `_1` - `_4`, 默认 `default_key_explorer_columns` = 自动, 分类 EXPLORER), 读写经 `ExplorerKeys.columnsSetting(landscape)` (0 = 自动, 1 - 4; 不在候选中的旧值读作 0) / `setColumnsSetting`; 策略 `ExplorerColumnPolicy.columns(widthDp, setting)` (0 或越界 = 自动), `MAX_COLUMNS` = 4, `isLandscape(w, h)` = w > h, 面板副标题另一方向的列数由 `counts` 按显示屏尺寸换向估算; `ExplorerView.followsColumnSettings` 显式开关 (同 `recordsRecentItems` 写法, 仅 `ExplorerFragment` 打开), 横竖按 ExplorerView 内容区 (onSizeChanged 时列表自身尚未布局, 两者只差路径栏与工程工具栏的高度), 宽或高变化都重算, `reloadColumnSettings()` 由 `ExplorerFragment.onResume` 与对话框调用; 面板 `Section.COLUMNS` 在 `EXTENSIONS` 之后 (仅 `Input.showsColumns`); 对话框 `ExplorerColumnsDialog` (两组 RadioGroup, 正文无提示; 标题栏选项菜单 "使用默认值" (两组改回自动) / "了解更多" (`MaterialDialogPreference.displayDetailsOptionMenuItemSpecDialog`, 文本 `description_explorer_columns_preference`), 套 `ExplorerDialogWidth.apply`); 设置页 `ExplorerColumnsPreference` (`MaterialPreference` 子类, 键 `key_explorer_columns` 不持久化, 摘要与面板行同为 `ExplorerColumnsDialog.summary`, 自动列数按窗口宽度与显示屏尺寸估算 (`estimatedCounts`), 点按打开同一对话框并在变更时刷新摘要, 长按 (`longClickPrompt`) 显示同一说明; Q19 前为两个 `MaterialListPreference` 子类项, 摘要带窄行提示 `text_explorer_columns_compact_hint`, 该字符串已删除). | P4.6 前 (已按此实施) |
| T18 | 窄行收起 (D13, 附录 B Q17): 纯对象 `ExplorerRowCompaction` 按行宽决定 先收起行内按钮, 再隐藏图标 (`resolve`), 第二行 大小优先于日期, 放不下完整内容的部分隐藏 (`secondLine`, 目录行 `dateShown`); 文本列所需宽度取常见第二行 (一个日期 + 99.9 KiB, `ExplorerRowLayout.REFERENCE_*`) 与名称至少 48dp 的较大者, 同宽各行外观一致. 文件行的 `item` 与目录卡片的内层行改为 `ExplorerRowLayout` (LinearLayout 子类, 每次测量前把宽度交给持有者), 列数, 旋转, 分屏都以新宽度到达, 无需重新绑定; 各部分宽度取自布局参数 (不写死 dp). 行内按钮的可见性经 `setActionContainerVisibility` 记录请求值, 收起时容器 GONE, 子按钮自身可见性不变; 更多菜单在加载 `menu_script_options` 之前按行内顺序加入收起的按钮 (标题取按钮的 contentDescription, 点按转给按钮的 `performClick`). 图标隐藏后目录行文本留 12dp 起始外边距. 规则对所有宿主的文件行生效, 宽度足够的行 (文件选择框 356dp 起, 悬浮窗列表) 与改动前相同. | P4.7 中 (Q17 拍板后实施) |
| T19 | 二级页 (D16 / D17): `ExplorerPathMenu` 内两层容器切换, 纯对象 `ExplorerPathMenuPage` (HOME / FAVORITES / RECENT) 记录当前页, "更多" 展开与滚动位置, 面板重新显示时按它恢复; 面板宽度与高度规则不变 (P4). 收藏夹二级页的三点菜单保留 "收藏当前目录 / 取消收藏" (替代去掉的第 8 按钮). | P6 前 |
| T20 | 排序, 置顶与滑动 (D17): RecyclerView + ItemTouchHelper, 长按拖动, 滑动阈值 0.5 宽; `ExplorerFavoriteList` / `ExplorerRecentList` 条目加 `pinned` 与手动顺序 (旧 Json 无字段按 false, 顺序按原序), 置顶项排在最前且最近访问的置顶项不参与上限淘汰; 移除与置顶都可在 Snackbar (5 s) 撤销. | P6 前 |
| T21 | 点击行为与记录文件夹 (D17): `ExplorerKeys.EXPLORER_SHORTCUT_CLICK_ACTION` (`SettingKey.Enum`, 候选 ask / default / locate, 默认 ask) 与 `EXPLORER_RECENT_RECORDS_DIRECTORIES` (Bool, 默认 false), 分类 EXPLORER, names 登记, inventory 重新生成; 跳转定位 = `ExplorerView` 打开父目录后 `scrollToPosition` + 高亮 (新纯对象 `ExplorerItemHighlighter`, 1.5 s 渐隐); 询问框三选一 + "不再询问" 勾选写入键. | P6 前 |
| T22 | 按钮两排 (D19): 纯对象 `ExplorerNavigationLayout` 给出顺序与分排 (单测), 第一排 5 等分 (`singleLine` + `ellipsize=end`), 第二排 4 个 space-between; 每个按钮 图标 24dp 固定 + 文字区固定两行高度, 文字从顶部排 (第一行基线一致), 单行时第二行留空; 11 种语言的按钮文案精简表写入附录 F. | P6 前 |
| T23 | 菜单重构与自定义 (D20): `menu_script_options.xml` 保留全部项作为资源, 实际结构由纯对象 `ExplorerMenuLayout` 按默认模板 + 用户配置 (Json 键 `EXPLORER_MENU_CUSTOMIZATION`, 条目用稳定 id: 宿主项 = menu id 资源名, 插件项 = packageName + actionId; 卸载插件后其配置保留但不显示) 生成到 `PopupMenu` (支持子菜单, 三级可行, API 24 无需额外库); 默认模板: 一级 = 原顺序去掉移入 "更多" 的三项, 插件一级菜单按 priority 排在 "更多" 之前, "更多" 在最后 (版本历史 / 发送 / 用其他应用打开 / 自定义菜单项). | P7 前 |
| T24 | 协议字段 (D21): `org.autojs.plugin.explorer.api` 加 `menuGroupLabel` (资源名 + fallback, 与 label 同形式), `protocolVersion` +1, 宿主解析缺省时用插件显示名; AutoJs4 Runtime 的两项先由宿主侧 shim 归入一级 "AutoJs4" (宿主已持有这些项), P8 评估迁入其 catalog; "安装 AutoJs4 Runtime" 菜单项移除. 协议变更写进现有契约文档 (api 模块 README 或 docs, 子会话定位). | P7 前 |
| T25 | 特权编辑备份对话框 (D15): 保留 `PrivilegedBackupUi`, 正文改为 MaterialDialog customView 规范, 标题栏加 overflow 三点菜单 (保留规则 / 清理过期备份), 正文只剩说明与当前策略摘要. | P7 前 |

---

## 4. 红线 (所有阶段必须遵守)

1. 不改 `FileChooseListView` 的选择语义, 不改 explorer 插件动作协议 (`docs/dev/explorer-action-protocol-v*.md`) 与 `ExplorerActionRegistry` 的接口.
2. 新设置键与状态键一律经 `SettingKey` / `StateKey` 声明并登记到 `docs/settings/inventory.md` (运行 `tools/settings/inventory.py` 重新生成并提交生成文件), 守卫测试通过; 不新建 SharedPreferences 文件.
3. 不静默申请权限; 不在主线程做目录创建, 存在性检查与失效剔除 (IO 线程, 与存储条目加载同一套 `Single` 模式); 面板与对话框的创建不读磁盘.
4. 字符串 11 个 values 目录一次写全, changelog 10 种语言一次写全, 全部语言 ASCII 标点; 不把翻译列为维护者待办.
5. 宿主只本地提交, 不推送, 不切分支, 不 amend (共享签出); 语言文件与 changelog 生成文件里有他人未提交改动时只暂存自己的 hunk (`git hash-object -w` + `git update-index --cacheinfo`); 未编译的新文件先放 scratchpad.
6. 同一批次的两个子会话不同时编辑同一个 Kotlin / 布局文件 (批次划分见第 5 节); `strings.xml` 与 changelog JSON 允许并行但各自只暂存自己的 hunk.
7. 真机测完装回原包并核对 md5; 临时 AVD 用完删除; 不碰维护者预置的 AVD (`AVD_API_*`); 设备占用登记到 `D:/idea-projects/locks.md`.
8. 注释里不写 `/*` 开头的序列 (记忆 shared-host-worktree-wip); KDoc 用英文 + zh-CN 两段 (沿用 `ExplorerKeys` 写法).

---

## 5. 阶段任务

每条格式: `- [ ] 编号 内容 | 验收 | 证据`. 批次与依赖: 批次 1 = P1 与 P2 并行 (不同文件); 批次 2 = P3 (依赖 P1 + P2, 单会话); 批次 3 = P4 (依赖 P3, 与 P3 同文件, 单会话); 批次 4 = P5 (依赖 P4). 2026-11-07 追加 (D22): 批次 5 = P6 与 P7 并行 (依赖 P4.6 - P4.8, 文件集合见附录 E), 批次 6 = P8 (依赖 P7.5, 插件仓库), 批次 7 = P5 (改为依赖 P6 - P8, 验收放最后). 设备需求写在各阶段标题.

### P0 立项 (调度会话, 2026-11-06)

- [x] P0.1 三轮选择题确定 D1-D12, 写本文件与看板 `.claude/boards/explorer.md` | 证据: 本文件首次提交.
- [x] P0.2 2026-11-07 维护者追加 7 项需求: 两轮选择题 (Q18 改选, Q20 - Q26), 写 D14 - D22, T19 - T25, P6 - P8 与附录 B / E / F | 证据: 本次提交.

### P1 工作目录自动创建, 错误面板与目录访问对话框 (子会话 explorer-p1; 设备: 临时 AVD API 30 + API 35)

文件: `util/WorkingDirectoryUtils.kt` (+ 新纯对象), `ui/main/MainActivity.kt` (调用点), `ui/wizard/permission/PermissionWizardRunner.kt`, `ui/explorer/ExplorerDirectoryAccessUi.kt`, `ui/explorer/ExplorerView.kt` (只改刷新失败分支与访问状态), `res/layout/explorer_view.xml` (错误面板), 新 drawable 4 个, `strings.xml` x 11, `.changelog` x 10, `app/src/test/.../explorer/`, `tools/explorer/device_fresh_install_check.py`. 不碰 `ExplorerPathMenu.kt`, `ExplorerKeys.kt`, 菜单 xml, 设置页 xml.

- [x] P1.1 `WorkingDirectoryAutoCreatePolicy` + `WorkingDirectoryUtils.ensureExists()` (T1), 首次启动调用 (D1 a) | 验收: 单测覆盖 在共享存储内 / 外, 已存在, 无权限, 创建失败 五种输入; AVD 全新安装授权后启动即有 Scripts | 证据 E2: aef7d5b35d; `WorkingDirectoryAutoCreatePolicyTest` 6 项 (另含 `..` 越界, 存储根本身, 并发创建); `MainActivity` 在 `determineIfNeeded()` 后调用; 临时 AVD API 29 / 30 / 35 删除 Scripts 后冷启动即重建 (检查脚本第 5 步)
- [x] P1.2 错误面板三态 (T2) 与 "授予权限" 回流 (T3, D1 b / c, D2) | 验收: 单测覆盖三态与工作目录 / 非工作目录; AVD 无权限时显示 "需要全部文件访问权限..." + "授予权限"; 授权返回后目录自动创建, 列表显示, 不再弹对话框; 删除 Scripts 后回到文件页有权限时静默重建 | 证据 E2: aef7d5b35d; `ExplorerAccessErrorPolicyTest` 7 项; 临时 AVD API 30 / 35 面板文案 "All files access is required to create and browse /storage/emulated/0/Scripts" + "Grant permission", 授权后回到前台 Scripts 建出且列表显示, 面板消失; 重启后静默重建全程未出现面板; 截图 `docs/explorer/evidence/p1-api35-permission-panel.png`. 实现补充: 行内路径在斜杠后加 WORD JOINER, 不在 "/" 后折行; 静默创建每个页面只试一次, 失败回落到 MISSING 面板; 面板为 PERMISSION_REQUIRED 时从别处授权 (抽屉, 向导) 回到前台同样补建并刷新
- [x] P1.3 目录访问对话框重做 (D3, T4): 四项图标卡片, 状态标签, 当前项高亮, 不可用项灰显可点, 路径行可复制, 原回调不变 | 验收: `DirectoryAccessOptionState` 单测 (有 / 无全部文件权限, Shizuku 未安装 / 未运行 / 未授权 / 已授权, Root 有 / 无); AVD 上截图存证据目录 | 证据 E2: aef7d5b35d; `DirectoryAccessOptionStateTest` 6 项; Root 可用性用仓库已有的 `RootUtils.isRootAvailable()` (su 路径 + RootShell 探测, 设置中的强制 Root / 非 Root 模式也生效), 3 s 未应答视为可用; 四项状态在 IO 线程读取后再弹出对话框; 点不可用项先 toast 说明 (Shizuku 未安装由原流程提示) 再执行原回调 (Q8 先行); 旧的长段说明 `text_explorer_access_hint` 已删除; 截图 `docs/explorer/evidence/p1-api35-access-dialog.png` (API 35, 无全部文件权限, 无 Shizuku, 无 Root)
- [x] P1.4 权限向导授权后补建 (D1 b, T3) 与 Android 10 及以下的旧存储权限路径 | 验收: AVD API 30 (旧权限) 与 API 35 (全部文件访问) 各走一遍向导, 目录都建出 | 证据 E2: aef7d5b35d; 向导 (欢迎条 "Start wizard" > 权限向导, 只勾 "All files access") 在临时 AVD API 35 / API 30 (全部文件访问, 系统页开关未代点, 用 `appops set ... allow` 后按返回) 与 API 29 (旧存储权限, 系统对话框未代点, 用 `pm grant` 后对话框自行关闭) 都建出 Scripts 并显示列表 (logcat 一次 CREATED, 一次 ALREADY_EXISTS: 向导与文件页回流各调用一次); 截图 `p1-api35-after-wizard.png`. 注: Android 11 (API 30) 起 `AllFilesAccessPermission` 只认全部文件访问, 旧存储权限路径只在 API 29 及以下, 所以另建 API 29 AVD 验证 (附录 D 已注明); Q5 (a) 先行: 面板文案 "Storage permission is required to create and browse ..." (`text_explorer_access_permission_required_legacy`), 截图 `p1-api29-legacy-panel.png` (第一版构建, 路径折行修正之前)
- [x] P1.5 `tools/explorer/device_fresh_install_check.py` (T14) | 验收: 对 AVD API 30 与 35 各跑一次, 输出逐项 PASS; 脚本 `--help` 说明前置条件 | 证据 E2: aef7d5b35d (`.gitignore` 加 `tools/explorer` 白名单); 最终构建 (x86_64 md5 5b24887a2335...) 上 API 35 9 / 9, API 30 10 / 10 (含 --apk 安装), API 29 9 / 9 PASS; 只读核对: 面板文案用 `uiautomator dump`, 列表与面板可见性用 `dumpsys activity top` (欢迎 Snackbar 动画时 uiautomator 等不到空闲); 用 launcher 组件启动 (调试包另有 LeakCanary 入口); API 33+ 预先 `pm grant` 通知权限, 避免系统通知对话框挡住文件页
- [x] P1.6 字符串 11 语言, changelog 10 语言 (improvement: 工作目录自动创建与权限面板; 目录访问对话框), 生成 Markdown, `check_translations.py` 与 `ApplicationTextPunctuationTest` 通过, `assembleAppDebug` 与 `ui/explorer` 单测通过 | 证据 E1: aef7d5b35d; 新字符串 16 条 (附录 F P1 行的候选名, `state_shizuku_not_granted` 合并为通用的 `state_not_granted`, 另加 `state_available`, `permission_required_legacy`, `unavailable_root`, `unavailable_shizuku_not_running`), 删除 1 条; changelog v6.8.1 improvement 末尾 2 条 x 10 语言, `check_translations.py --record-sync` 后 `CHANGELOG_TRANSLATIONS_OK`, `generate_markdown.py` 生成 22 个文件各 +2 行, `--check` 为 `MARKDOWN_OK` (需不加 `-I` 运行, 否则找不到同目录模块); 宿主仓库没有 `ApplicationTextPunctuationTest` (只在插件仓库), 改用 `check_translations.py` 同款规则核对 16 x 10 条新字符串无非 ASCII 标点; `:app:assembleAppDebug` 成功, `ui/explorer` + `WorkingDirectory*` + `StaticReferenceGuardTest` 共 22 个测试类 113 项 0 失败

### P2 收藏与最近访问的数据层 (子会话 explorer-p2; 不需要设备)

文件: `core/pref/keys/ExplorerKeys.kt`, `core/pref/keys/MiscStateKeys.kt` (T9 的键), `model/explorer/ExplorerFavoriteList.kt` / `ExplorerRecentList.kt` (新), `res/xml/fragment_preferences.xml` (文件管理器分类), `ui/settings/` 新的 "清除最近访问" 动作项, `docs/settings/inventory.md` 等生成文件, `tools/settings/classification.json` (如需分类), `strings.xml` x 11 (数据层与设置页用到的条目), `app/src/test/`. 不碰 `ui/explorer/` 下任何文件, 不碰 `.changelog` (功能在 P3 可见后再写).

- [x] P2.1 `ExplorerKeys.EXPLORER_FAVORITES` / `EXPLORER_RECENT_ITEMS` / `EXPLORER_RECENT_HISTORY` 与 `MiscStateKeys.EXPLORER_PATH_MENU_MORE_EXPANDED` 声明 (T5 / T6 / T9), 清单重新生成, 导出分类 "文件管理器" 包含前三者 | 验收: `inventory.py --check` 通过; 设置层守卫测试通过; 导出计划单测 (或现有 `SettingsImportPlanner` 测试) 证明 JSON 键随分类导出 | 证据 E1: c5db84055b (explorer-p2, 由 explorer-p3 回填); `ExplorerKeysTest` 8 项, `MiscStateKeysTest`, `SettingsDomainsTest`, `SettingsRegistryGuardTest`, `ExplorerSettingsTransferTest` 2 项 (导出分类 -> 归档编解码 -> 导入计划 -> 应用); `inventory.py --check` 0 问题 (inventory.md / defaults.md 随提交更新)
- [x] P2.2 `ExplorerFavoriteList` (T5): add / remove / rename / moveUp, 路径规范化去重, 上限 50, JSON 往返 | 验收: 单测覆盖 去重 (尾部斜杠, `..`), 上限拒绝, 重命名空名回退文件名, 旧 JSON 缺字段容错 | 证据 E1: c5db84055b (explorer-p2, 由 explorer-p3 回填); `ExplorerFavoriteListTest` 8 项 (上限的行为后经 Q6 (b) 由 explorer-p3 改为挤掉最早加入的一条, 见 P3.5)
- [x] P2.3 `ExplorerRecentList` (T6): record / clear / prune(exists), 目录与文件各 10 条, 倒序, JSON 往返 | 验收: 单测覆盖 重复访问上浮, 超限淘汰最旧, 失效剔除后写回, 开关关闭时 record 不写 | 证据 E1: c5db84055b (explorer-p2, 由 explorer-p3 回填); `ExplorerRecentListTest` 6 项
- [x] P2.4 设置页 "文件管理器" 分类: 开关 "记录最近访问" (默认开) 与动作 "清除最近访问" (仿 `ClearExplorerPlaybackHistoryPreference`) | 验收: `assembleAppDebug` 通过; 设置页截图 (AVD 可借 P1 的, 或本地构建后只核对 xml 引用) | 证据 E1: c5db84055b (explorer-p2, 由 explorer-p3 回填); 开关 `key_explorer_recent_history` 与 `ClearExplorerRecentHistoryPreference` (确认对话框 + toast); `assembleAppDebug` 通过 (隔离克隆 HEAD bae4613e28 + 本卡, 11m 45s); core.pref + model.explorer 单测 58 类 375 例 0 失败
- [x] P2.5 字符串 11 语言 (设置页条目, 数据层提示), `check_translations.py` 与 `ApplicationTextPunctuationTest` 通过 | 证据 E1: c5db84055b (explorer-p2, 由 explorer-p3 回填); 新字符串 5 条 x 11 目录, 标点 / 排序 / 占位符脚本检查 0 问题 (宿主没有 `ApplicationTextPunctuationTest`, 按 COMMON_AGENTS.md 规则用脚本查), `check_translations.py` OK

### P3 面板重排, 收藏区, 最近区, 特权编辑备份 (子会话 explorer-p3 实现, explorer-p3b 收口; 依赖 P1 + P2; 设备: 临时 AVD API 35 冒烟)

文件: `ui/explorer/ExplorerPathMenu.kt`, 新 `ExplorerPathMenuSections.kt` (T13), `ui/explorer/ExplorerView.kt` (记录点 T8, 菜单处理), `ExplorerItemViewHolder.kt` / `ExplorerPageViewHolder.kt` (菜单项可见性), `res/menu/menu_script_options.xml` / `menu_dir_options.xml`, `ui/explorer/PrivilegedBackupUi.kt`, `ui/edit/editor/service/EditorFileService.kt` (改名同步), 新图标 (收藏, 最近, 更多展开), `strings.xml` x 11, `.changelog` x 10.

设备证据 (P3.1 - P3.6 共用): `tools/explorer/device_path_menu_check.py emulator-5672 --wipe-working-dir --shots ...` 在临时 AVD explorer_p3_api35 (API 35, x86_64 google_apis, 英文) 上 16 / 16 PASS (含悬浮窗步骤, 2026-11-06 21:00, explorer-p3b; 装的是隔离克隆 HEAD 2cff864322 + P3 改动的 debug 构建, 与移植到共享树的源码逐文件一致), 截图 `docs/explorer/evidence/p3-api35-{panel,panel-favorites,panel-more,settings-focus,floating-recent}.png`. 脚本此前 (explorer-p3) 含悬浮窗的全量运行失败, explorer-p3b 查明是脚本本身的三处时序 / 步骤问题, 与应用代码无关: (1) 欢迎提示条在启动后数秒 (宿主机满载时超过 18 s) 才出现, 首次 dump 抢在它出现前成功就返回, 提示条留在屏幕上使之后的 uiautomator dump 全部为空 (第 2 步 walked=0); 改为等提示条出现后经 `dumpsys activity top` 点 "Close", dump 为空时也会关它; (2) 第 6 步 "Move to" 选择框自 2023 年起 `cancelable(false)`, 返回键只在选择框内后退而不关闭对话框, 脚本却在选择框自己的路径栏显示 p3check 时就认为已退出, 于是第 7 步实际在选择框的路径菜单里执行 (仍通过), 第 8 步找不到主界面的抽屉按钮; 改为点选择框的 "Cancel" 并在第 6 步结果里报告; (3) 单次 dump 偶尔为空时加重试.
- [x] P3.1 面板重排 (D6, T13): 去两个标题与 "All settings", 新增 "更多" 展开行 (记住状态 T9) 收纳 Android/data, Android/obb, 特权编辑备份, "文件管理器设置" (打开设置页并定位到 "文件管理器" 分类; `PreferencesActivity.launch` 目前无定位参数, 加一个可选分类参数) | 验收: `ExplorerPathMenuSections` 单测覆盖顺序, 展开 / 收起, 宿主类型; AVD 截图对照附录 A | 证据 E2: 902b6a132a; `ExplorerPathMenuSectionsTest` 9 项 (D6 顺序且无 "存储空间" / "显示设置" 标题, "更多" 只在展开时列出四行, 工作目录固定首行与失效收藏灰显, 选择类宿主只列目录, 最近 5 条与展开, 开关关闭隐藏最近区, 当前页的收藏动作, 上移跨过菜单不显示的条目, 第二行显示父路径与存储名); `PreferencesActivity.launch(context, Category.FILE_MANAGER)` 以 `key_change_working_dir` 所在分类定位, 打开后滚动到 "文件管理器" 分类并短暂高亮 (Q1 (a)); AVD 第 3 步面板顺序与第 7 步 "更多" / 设置页定位 PASS, 截图 `p3-api35-panel.png`, `p3-api35-panel-more.png`, `p3-api35-settings-focus.png`
- [x] P3.2 收藏区 (D4 / D5): 首行工作目录固定, 行样式, 点击导航 / 打开, 长按菜单 重命名 / 删除 / 上移, 空提示; 文件选择类宿主只显示目录 (T7) | 验收: AVD 上加入 / 重命名 / 删除 / 上移各一次并截图; 收藏的文件点开进入编辑器 | 证据 E2: 902b6a132a; AVD 第 4 步 加入 (路径行, d05 与 sample.js 的行菜单), 长按重命名为 "Renamed", 点收藏的 sample.js 进入 `EditActivity` 并记为最近文件 (等同单击文件行, `openByDefaultClick`), 上移, 取消收藏全部 PASS, 截图 `p3-api35-panel-favorites.png`; 空提示按 Q11 (a) 写实际入口 (`text_explorer_favorites_empty_hint`); 失效收藏灰显并注 "Path does not exist" (Q4 (a)); 选择类宿主只列目录 (Q2 (a), `pathMenuListsFiles` 默认关, 只有主界面文件页与悬浮窗脚本列表打开)
- [x] P3.3 最近区 (D9): 默认 5 条可展开, 清空, 长按 加入收藏 / 移除, 失效条目 IO 线程剔除 | 验收: AVD 上访问 12 个目录后只剩 10 条且顺序正确; 删除一个目录后再开面板该条消失 | 证据 E2: 902b6a132a; AVD 第 2 步访问 p3check 与 d01 - d12 后存储 10 条 (p3check, d12 ... d04, 工作目录与 d01 - d03 不在其中), 第 3 步面板 5 行 + "Show all (10)", 第 5 步删除 d12 后再开面板存储 9 条且行中无 d12; 失效剔除在面板打开时于 IO 线程 `editRecentItems { prune }`; "Clear" 与长按 加入收藏 / 从最近移除 由面板提供 (清空走设置页同款数据层 `clearRecentItems`)
- [x] P3.4 记录点 (T8) 与开关生效: 目录在刷新成功后记录, 文件在宿主单击与主动作记录, 只在 `MAIN_FILES` surface; 开关关闭不记录 | 验收: 单测覆盖记录点的过滤条件 (压缩包页, 特权项, surface); AVD 从文件选择对话框浏览后最近区不增加 | 证据 E2: 902b6a132a; 按 Q3 (b) 改为显式开关 `ExplorerView.recordsRecentItems` (主界面文件页与悬浮窗脚本列表打开, 共用一份列表, 不靠 surface 判断); `ExplorerRecentRecordPolicyTest` 3 项 (条目种类, 目录只由记录宿主的普通页面记录且工作目录与原地刷新不重复, 文件只由记录宿主的普通文件记录; 压缩包页 / 条目与特权项都不记); AVD 第 6 步在 "Move to" 选择框里浏览 d06 后最近不变 (10 -> 10), 第 7 步开关 "Record recent items" 关闭后最近区隐藏且记录保留 (Q7 (a)), 再打开后恢复, 第 8 步悬浮窗脚本列表浏览 d07 后最近首条为 p3check/d07, 截图 `p3-api35-floating-recent.png`
- [x] P3.5 菜单入口: 文件行与目录行菜单 "收藏" / "取消收藏" (按当前状态切换), 路径行 "收藏当前目录" / "取消收藏" 第四个动作 | 验收: AVD 三处入口各试一次; 已收藏项菜单显示 "取消收藏" | 证据 E2: 902b6a132a; `menu_script_options.xml` / `menu_dir_options.xml` 加 `action_favorite`, 标题随状态切换, 工作目录 / 压缩包条目 / 特权项不显示; AVD 第 4 步三处入口各加一次, 已收藏的 d05 行菜单显示 "Remove from favorites"; Q6 (b) 满 50 条时挤掉最早加入的一条并 toast `text_explorer_favorites_limit_replaced` (数据层 40b929da0e, `ExplorerFavoriteListTest` 8 项)
- [x] P3.6 特权编辑备份 (D8): 三处入口改名, 面板行副标题, 对话框顶部说明 + 当前保留策略, 无 Shizuku / Root 授权时面板行灰显并注明 | 验收: AVD 无授权时灰显文案正确; 有 Shizuku 的真机留到 P5 | 证据 E2: 902b6a132a; `text_privileged_backups` 改值 ("Privileged edit backups" / "特权编辑备份" 等 11 语言, 键名不变, 三处入口同步), 面板行副标题 `text_privileged_backups_summary`, 无授权时灰显并注 `text_privileged_backups_unavailable`, 对话框顶部用途 + 保留规则 (`text_privileged_backups_policy_summary`, 每个文件最多 n 份与空间目标); AVD 第 7 步无 Shizuku / Root 时行灰显, 副标题与原因都在 (截图 `p3-api35-panel-more.png`); 有 Shizuku 的真机留 P5.2; 计划中的 `EditorFileService.kt` 无需改动 (只经 `text_privileged_backup*` 引用)
- [x] P3.7 字符串 11 语言, changelog 10 语言 (feature: 收藏夹; 最近访问. improvement: 面板精简; 特权编辑备份命名), 生成 Markdown, 翻译检查与标点测试通过, `assembleAppDebug` 与 `ui/explorer` 单测通过 | 证据 E1: 902b6a132a; 字符串新增 17 条, 改值 3 条 (特权编辑备份), 删除 3 条 (`text_explorer_storage`, `text_explorer_display_options`, P2 的 `text_explorer_favorites_limit_reached` 由 `text_explorer_favorites_limit_replaced` 取代), 另按 Q9 (b) 改简体 4 条, 香港 / 台湾各 7 条 (`text_all_files_access` 及引用该名称的同组文案), 检查范围共 27 个名称 x 11 目录; changelog v6.8.1 feature 2 条 (收藏夹, 最近访问) + improvement 2 条 (路径菜单精简, 特权编辑备份) x 10 语言, 另按 Q9 (b) 改简繁三种语言 P1 的 1 条; 共享树 `check_translations.py` CHANGELOG_TRANSLATIONS_OK, `generate_markdown.py --check` MARKDOWN_OK (22 个生成文件), 新增与改值字符串的标点 / 引号 / 占位符 / 排序脚本检查 0 问题 (宿主没有 `ApplicationTextPunctuationTest`, 按 COMMON_AGENTS.md 规则用脚本查); 隔离克隆 `:app:assembleAppDebug` 通过, ui/explorer + model/explorer + core.pref 单测 79 类 476 例 0 失败 (explorer-p3); 移植后共享树 (HEAD d4945448d5 + 本改动) 同范围单测 79 类 476 例 0 失败 (含 ExplorerPathMenuSectionsTest 9, ExplorerRecentRecordPolicyTest 3, ExplorerFavoriteListTest 8)

### P4 宽屏适配 (子会话 explorer-p4; 依赖 P3; 设备: 小米平板 968e9f18, XQ-AT72)

文件: `ui/explorer/ExplorerView.kt` (列数), 新 `ExplorerColumnPolicy.kt`, `ExplorerPathMenu.kt` (宽度与定位), 新 `ExplorerDialogWidth.kt`, `ExplorerDirectoryAccessUi.kt` / `PrivilegedBackupUi.kt` (套用宽度), `.changelog` x 10.

- [x] P4.1 `ExplorerColumnPolicy` (T10) | 验收: 单测覆盖 599 / 600 / 900 / 1200 dp 与 RTL 无关性 | 证据 E1: 8cbea453d5; `ExplorerColumnPolicyTest` 5 项 (599 / 599.9 dp 单列, 600 / 720 / 899 dp 两列, 900 / 1152 / 1200 / 2400 dp 三列, 测量宽度减两侧内边距再按密度换算 (平板 1800 / 2880 px @ 2.5 = 2 / 3 列), 两侧内边距互换 (RTL 镜像) 列数不变, 行格数: 分类 / 越界位置占满整行, 文件 2 格, 目录按宿主设定 (夹在 1 到总格数)); 策略另含 `spanCount` 与 `spanSize`, 由 `ExplorerAdapter.rowAtOrNull` 取行; `:app:assembleAppDebug` 通过, ui/explorer 单测 24 类 114 例 0 失败 (共享工作区, --no-daemon)
- [x] P4.2 文件列表多列 (D7): spanCount 重算, 分类行占满, 横竖屏切换重算, 选择工具条与拖放不受影响 | 验收: 平板横屏 3 列 / 竖屏 2 列截图, XQ-AT72 仍单列; 悬浮窗脚本列表与文件选择对话框不回归 | 证据 E3: 8cbea453d5; `tools/explorer/device_wide_layout_check.py` (工作目录下临时建 p4check: 目录 6 + 文件 12, 测后删除; 用 user_rotation 切横竖屏后还原) 在小米平板 968e9f18 (Android 15, 1800 x 2880 @ 2.5, sw720dp) 中文界面 15 / 15: 竖屏列表 720dp 2 列, 横屏 1152dp 3 列 (同一次运行内竖 -> 横, 列数随 `onSizeChanged` 重算), 分类行占满整行; "移动到" 文件选择对话框 (竖 496dp / 横 564dp) 仍单列且面板为窄屏样式; 阿拉伯语 (应用语言) 11 / 11, 各列从右向左镜像; XQ-AT72 (Android 12, 1096 x 2560 @ 2.625) 竖屏 418dp 单列 (横屏 975dp 按 D7 宽度规则为 3 列). 截图 `p4-tablet-portrait.png`, `p4-tablet-landscape.png`, `p4-xqat72-portrait.png`. 选择工具条只按 ViewHolder 处理, 不依赖位置换算; 文件管理器没有拖放 (无 ItemTouchHelper / DragEvent), 两者未单独操作验证. 悬浮窗脚本列表的 ExplorerView 位于宽度不超过 564dp 的对话框内, 与文件选择对话框同理保持单列, 设备上未打开悬浮窗 (留 P5.2)
- [x] P4.3 面板限宽右对齐 (T11) | 验收: 平板横屏面板 360dp 贴右; XQ-AT72 与现状一致; RTL (阿拉伯语) 镜像 | 证据 E3: 8cbea453d5; 纯对象 `ExplorerPathMenuPlacement` (计划外新增, 宽屏判定为 `ExplorerView.isWideLayout`, 即列表宽度 >= 600dp), `ExplorerPathMenuPlacementTest` 5 项 (窄屏两个方向都保持满宽左对齐, 宽屏 360dp 贴末端 8dp, RTL 贴左 8dp 且与 LTR 互为镜像, 行或可见区域更窄时不超出, 放不下时不显示); 平板面板竖屏 [880, 1780] / 横屏 [1960, 2860] px, 宽 360dp, 右距 8dp; 阿拉伯语竖横都在 [20, 920], 左距 8dp; XQ-AT72 竖屏 402dp (行宽 - 16dp), 左距 8dp, 与改动前同一公式; 文件选择对话框里的面板为窄屏样式 (行宽 - 16dp). 截图 `p4-tablet-landscape-panel.png`, `p4-tablet-rtl-landscape-panel.png`, `p4-xqat72-portrait-panel.png`
- [x] P4.4 对话框宽度上限 560dp (T12) 套用到目录访问, 特权编辑备份, 收藏重命名, 文件信息 | 验收: 平板截图; 手机不变 | 证据 E3: 8cbea453d5; 按 Q12 (a) 只收窄 (`ExplorerDialogWidth.apply` 在 show 之后调用), `ExplorerDialogWidthTest` 3 项; 平板 目录访问 / 特权编辑备份 / 收藏重命名 竖屏 496dp (不变), 横屏 560dp (原 564dp), 阿拉伯语下目录访问同值; XQ-AT72 竖横都是 356dp (不变). "文件信息" 按 P4 文件清单理解为特权项的 `ExplorerDirectoryAccessUi.showFileInfo` (需 Shizuku / Root 才出现, 设备未覆盖, 与另三处同一调用); 普通文件行的图片 / APK / 媒体信息对话框是全应用共用的, 未改. 截图 `p4-tablet-landscape-access.png`
- [x] P4.5 changelog 10 语言 (improvement: 宽屏), 生成 Markdown, `assembleAppDebug` 与单测通过; 平板截图存 `docs/explorer/evidence/` | 证据 E1: 8cbea453d5; changelog v6.8.1 improvement 1 条 x 10 语言 (放在路径菜单精简之后, 特权编辑备份之前; 按 Q12 (a) 不提对话框), 改前 HEAD 的 `check_translations.py` 为 OK, `--record-sync` 后 CHANGELOG_TRANSLATIONS_OK, `generate_markdown.py` 22 个生成文件各 +1 行, `--check` MARKDOWN_OK; 未新增字符串; `:app:assembleAppDebug` 通过, ui/explorer 单测 24 类 114 例 0 失败 (共享工作区, --no-daemon, 2m 9s); 证据截图 7 张 `docs/explorer/evidence/p4-*.png` (185 - 275 KB)

列数选项 (D13 / T17, 维护者 2026-11-07 09:30 追加, 子会话 explorer-p4b; 依赖 P4.1 - P4.5; 设备: 小米平板 968e9f18, XQ-AT72). 文件: `ui/explorer/ExplorerColumnPolicy.kt`, `core/pref/keys/ExplorerKeys.kt`, `ui/explorer/ExplorerView.kt`, `ExplorerPathMenuSections.kt`, `ExplorerPathMenu.kt`, 新 `ExplorerColumnsDialog.kt`, `ui/main/scripts/ExplorerFragment.kt`, 新 `ui/settings/ExplorerColumnsPreference.kt`, `res/xml/fragment_preferences.xml`, `strings.xml` x 11, `.changelog` x 10; Q17 另加 新 `ExplorerRowCompaction.kt`, 新 `ExplorerRowLayout.kt`, `ExplorerItemViewHolder.kt`, `ExplorerPageViewHolder.kt`, `res/layout/explorer_file.xml` / `explorer_directory.xml`.

- [x] P4.6 数据与策略: `ExplorerKeys.EXPLORER_COLUMNS_PORTRAIT` / `EXPLORER_COLUMNS_LANDSCAPE` (0 = 自动, 1 - 4; 分类 EXPLORER; names 登记; inventory 重新生成), `ExplorerColumnPolicy` 带手动值与横竖判定的入口, `MAX_COLUMNS` 4 | 验收: 单测覆盖 自动 1200dp -> 4 / 1152dp -> 3, 手动 1 - 4 原样, 宽 > 高判横屏, 窄屏手动 4 仍 4, 旧值越界回退自动; 设置层守卫测试通过 | 证据 E1: 2da041eee8; `ExplorerColumnPolicyTest` 10 项 (自动 599.9dp 单列, 600 / 899dp 两列, 900 / 1152 / 1199.9dp 三列, 1200 / 2400dp 四列; 手动 1 - 4 在 0 - 2400dp 原样, 含 XQ-AT72 竖屏 418dp 手动 4 列; 越界值 -1 / 5 / 99 / Int 边界回退自动; 宽 > 高为横屏, 正方形与未测量为竖屏, 平板横屏二分屏按竖屏; 软键盘显示时保持此前判定; 另一方向估算 平板 竖 2 横 3, XQ-AT72 竖 1 横 3; spanCount 4 列 = 8), `ExplorerKeysTest` +1 (候选与读写, 键数 15), `SettingsDomainsTest` 基线登记两键 (默认 `default_key_explorer_columns`); inventory / defaults 重新生成, classification +7 条; `:app:assembleAppDebug` 通过, ui/explorer + core.pref + ui/settings + model/explorer 单测 95 类 575 例 0 失败 (共享工作区, --no-daemon)
- [x] P4.7 界面: 面板 "列数" 行 (`Section.COLUMNS`, 在 HIDDEN_FILES / EXTENSIONS 之后, 只在读手动值的宿主显示), 列数对话框 (两组单选, 立即生效), `ExplorerView.followsColumnSettings` 由 `ExplorerFragment` 打开, 设置页 "列数" 项 (Q19 前为两个列表项); 窄行收起 (T18, Q17) | 验收: 单测覆盖显示条件与副标题文本, 窄行的收起顺序与第二行取舍; 平板竖屏手动 3 列 / 横屏手动 4 列 / 自动 2 与 3 截图, 手机竖屏手动 2 列截图, 手机竖屏 4 列文件名仍显示, 收起的按钮在更多菜单顶部, 面板行与对话框截图, 设置页截图; 文件选择框与悬浮窗脚本列表不受手动值影响 | 证据 E3: 2da041eee8; 单测 `ExplorerPathMenuSectionsTest` +2 (COLUMNS 行只在 showsColumns 时出现且在扩展名之后; 副标题中英文模板, 越界值读作自动), `ExplorerRowCompactionTest` 7 项 (宽行全保留, 先收按钮, 再藏图标, 文件名不藏, 同宽的行图标一致, 未测量不动, 目录行先图标后日期, 第二行大小优先于日期); `tools/explorer/device_columns_check.py` (新; 工作目录下临时 p4check: 目录 6 + 文件 12, 测后删除; 列数设置测前无, 测后删除; 横竖用 user_rotation, 测后还原) 在小米平板 968e9f18 中文 29 / 29: 自动 竖 720dp 2 列 / 横 1152dp 3 列, 面板 "列数" 行在扩展名之后, 副标题 "自动 (竖 2, 横 3)"; 对话框 560dp, 两组各 5 项, 选 竖 3 / 横 4 立即重排, 副标题 "竖 3, 横 4", 提示显示; 横屏手动 4 列 (每列 288dp) 与竖屏手动 3 列 (240dp) 收起按钮, 图标 / 日期 / 大小保留, 更多菜单前两项 "运行" / "编辑"; "移动到" 文件选择对话框 (横 564dp / 竖 496dp) 仍自动单列且面板无 "列数" 行; 竖屏搜索弹出软键盘时保持 3 列; 悬浮窗脚本列表 (496dp) 自动单列; 设置页两项摘要 "3 列" / "4 列" + 窄行提示, 在设置页改竖屏 4 列返回后为 4 列 (每列 180dp: 按钮与图标隐藏, 文件名 124dp, 日期与大小保留; 目录卡片隐藏图标). XQ-AT72 英文 27 / 27: 自动 竖 418dp 1 列 / 横 975dp 3 列, 副标题 "Auto (portrait 1, landscape 3)"; 对话框 356dp; 横屏手动 4 列 (243dp) 收起按钮保留图标, 竖屏手动 2 列 (209dp) 收起按钮并隐藏图标, 文件名 152dp, 日期与大小完整; 文件选择对话框 356dp 单列; 软键盘不缩小列表 (418 x 791dp), 保持 2 列; 设置页改竖屏 4 列 (104dp): 文件名 48dp + 大小, 日期与图标隐藏, 目录名约 31dp, 菜单前两项 Run / Edit. Q17 由真机发现 (Q16 (a) 下手机竖屏 3 / 4 列文件名宽度为 0), 维护者 10:33 拍板后实施 (T18). 截图 10 张 `docs/explorer/evidence/p4b-*.png` (145 - 379 KB): 平板 竖 / 横 自动, 竖手动 3 / 横手动 4, 面板行, 对话框, 设置页, 竖 4 列 + 菜单; 手机 竖手动 2 列, 竖 4 列. Q19 (设置页合并为一项, a573ed2f5a) 后复测: 平板中文 33 / 33, 设置页只有一项 "列数", 摘要 "竖 3, 横 4" 与面板行相同, 长按显示说明, 点按在对话框改竖屏 4 列后摘要即为 "竖 4, 横 4", 返回后 4 列; 对话框 560dp, 正文只剩两组标签, 标题栏选项菜单依次为 "使用默认值" / "了解更多", "了解更多" 显示说明, "使用默认值" 使两组回到自动; 其余各项同上. XQ-AT72 英文 31 / 31, 设置页摘要 "Portrait 2, landscape 4", 对话框 356dp, 菜单 "Use default" / "Details", 其余同上. 截图换新 `p4b-tablet-settings.png` / `p4b-tablet-dialog.png`, 新增 `p4b-tablet-dialog-options.png` / `p4b-tablet-dialog-details.png` / `p4b-xqat72-settings.png` (共 13 张)
- [x] P4.8 文案 11 语言 (面板行标题 / 副标题模板, 对话框标题与两组标签, 五个选项值, 设置页 "列数" 项与 "了解更多" 说明 (Q19 前为两项标题与窄行提示)), changelog 10 语言 (feature: 列数选项), 生成 Markdown, `assembleAppDebug` 与单测 (ui/explorer + core.pref) 通过; 截图存 `docs/explorer/evidence/p4b-*.png` | 证据 E1: 2da041eee8; 字符串 12 条 x 11 语言 (`entry_explorer_columns_1` - `_4` / `_auto`, `text_explorer_columns` / `_portrait` / `_landscape` / `_summary` / `_summary_auto` / `_summary_auto_value` / `_compact_hint`), 键名与候选在 `strings_donottranslate.xml` / `arrays.xml`, 全部 ASCII 标点; changelog v6.8.1 feature 列数选项 (最近访问之后) x 10, improvement 宽屏条目 "最多 3 列" -> 4 x 10; `check_translations.py --record-sync` 后 CHANGELOG_TRANSLATIONS_OK, `generate_markdown.py --check` MARKDOWN_OK (22 个生成文件); 构建与单测同 P4.6; 截图见 P4.7. Q19 (a573ed2f5a): 删 `text_explorer_columns_compact_hint`, 加 `description_explorer_columns_preference` (11 语言), 键 `key_explorer_columns` (`strings_donottranslate.xml`), 删数组 `keys_explorer_columns`; changelog 入口改为 "设置 > 文件管理器 > 列数" x 10, CHANGELOG_TRANSLATIONS_OK, MARKDOWN_OK (22); `assembleAppDebug` 与单测 (ui/explorer + core.pref + ui/settings + model/explorer) 95 类 575 例 0 失败

### P5 验收与收口 (子会话 explorer-p5; 依赖 P4 与 P6 - P8 (Q20: 验收放最后); 设备: 临时 AVD API 30 + 35, 小米平板, XQ-AT72, OnePlus 63751f63)

- [ ] P5.1 全新安装流程: AVD API 30 与 35 各跑 `device_fresh_install_check.py`, 另人工走一遍 无权限面板 -> 授予权限 -> 自动建目录 -> 面板消失 | 证据 E2
- [ ] P5.2 真机: 平板 (宽屏全部条目), XQ-AT72 (窄屏回归 + Shizuku 下特权编辑备份行与对话框), OnePlus ColorOS (删 Scripts 目录复现缺失 -> 回到文件页自动重建; 收藏 / 最近 各一次); 另覆盖 列数选项 (P4.6 - P4.8, 读共享笔记 explorer-p4b.md 给 P5 的说明), 面板两排按钮 / 二级页 / 点击行为 (P6), 菜单重构 / 自定义菜单项 / 插件一级菜单 (P7, 装 3-Stack Archive 与 AutoJs4 Runtime); `tools/explorer/device_explorer_check.py` 输出逐项 PASS; 测完装回原包核对 md5 | 证据 E3
- [ ] P5.3 changelog 10 语言校对: 合并同一功能的连续记录, `generate_markdown.py --check` 通过 (失败只因此前积压时写明), `check_translations.py` 通过, 11 个 `strings.xml` 排序检查 | 证据 E1
- [ ] P5.4 收口: 本文件全部条目勾选并附证据, 附录 D 回填设备矩阵, 附录 E 回填实际文件路径, 看板 "子会话结果" 追加结论 | 证据 E0

### P6 面板: 两排按钮, 状态保持, 收藏夹 / 最近访问二级页, 路径栏长按 (子会话 explorer-p6; 依赖 P4.6 - P4.8; 与 P7 并行; 设备: 小米平板 968e9f18, XQ-AT72)

- [ ] P6.1 两排按钮 (D19 / T22): `ExplorerNavigationLayout` + 单测; 11 种语言按钮文案精简 (附录 F); 第一排单行 ellipsize, 第二排两行下沉, 图标不压缩 | 验收: 单测; 平板与 XQ-AT72 的中文 / 英文 / 阿拉伯语 (RTL) 截图, 最长的语言 (俄语, 法语, 西班牙语) 不溢出不遮挡 | 证据 E3
- [ ] P6.2 面板状态保持 (D14 / D16 / T19): "更多" 展开后滚到末尾; 点 访问方式 / 特权编辑备份 / 文件管理器设置 / 列数 不收起面板, 关闭后状态保留 (展开, 滚动位置, 二级页) | 验收: `ExplorerPathMenuPage` 单测; 真机每个入口各一次截图 | 证据 E3
- [ ] P6.3 收藏夹 / 最近访问二级页 (D17 / T19 / T20): 两个按钮, 二级页 (返回 / 标题 / 三点菜单: 使用说明, 清空, 点击行为, 收藏当前目录 / 取消收藏, 记录文件夹), 条目控件与更多菜单与文件列表一致, 长按拖动排序, 右滑置顶 / 左滑移除 + Snackbar 撤销 (RTL 镜像), 收藏夹去掉常驻 "首页", 数据层 pinned + 顺序 (兼容旧数据), 文件 / 目录菜单 "收藏" 改名 "添加收藏" | 验收: 数据层单测 (排序 / 置顶 / 淘汰 / 旧数据); 平板 + XQ-AT72 中文与阿拉伯语截图 (含滑动中的底色) | 证据 E3
- [ ] P6.4 点击行为与记录文件夹 (D17 / T21): 两个设置键 (names / inventory 登记), 设置页 "文件管理器" 两项 + 二级页三点菜单入口, 询问框 (三选一 + 不再询问), 跳转到位置并高亮 | 验收: 键与策略单测; 真机: 每次询问 -> 勾选不再询问 -> 之后直接执行; 文件夹两种行为; 跳转高亮截图 | 证据 E3
- [ ] P6.5 路径栏长按复制 (D18): 每段长按复制到该段的完整路径 + toast | 验收: 真机三段各一次, 剪贴板内容核对 | 证据 E3
- [ ] P6.6 文案 11 语言 + changelog 10 语言 (feature: 收藏夹 / 最近访问二级页与点击行为; improvement: 面板两排按钮, 面板保持状态, 路径栏长按复制) + 生成 Markdown; `tools/explorer/device_panel_check.py` 逐项 PASS; 截图 `docs/explorer/evidence/p6-*.png`; 本文件 P6 勾选, 附录 D / E / F 回填; `assembleAppDebug` 与 ui/explorer + model/explorer + core.pref 单测通过 | 证据 E1

### P7 菜单: 特权编辑备份对话框, 文件菜单重构, 自定义菜单项, 插件菜单规则 (子会话 explorer-p7; 依赖 P4.6 - P4.8; 与 P6 并行; 设备: XQ-AT72 (Shizuku, 窄屏), 小米平板; 真机装 3-Stack Archive (旧协议) 与 AutoJs4 Runtime)

- [x] P7.1 特权编辑备份对话框 (D15 / T25) | 验收: 有 / 无授权两种截图, 三点菜单两项可用, 内边距与字号与同页其他 MaterialDialog 一致 | 证据 E3: c4ecb3c503 + 证据提交; 正文按 MaterialDialog customView 的规范 (左右 `md_dialog_frame_margin` 24dp, 上下 `md_content_padding_top` / `_bottom` 8dp, 说明文字 `md_content_textsize` 16sp, 行距 1.2, 颜色 `md_content_color`), 正文只留说明, 状态行 (读取中 / 无备份 / 数量与总大小, 有清理警告时附警告; 14sp 次要色, 作列表标题, Q43) 与备份列表; 标题栏三点菜单 (`MaterialDialog.options`) 三项: 刷新 (Q42), 保留规则, 清理过期备份; 底部只留 "关闭"; 保留规则对话框同一内边距, 行最小高度 `md_listitem_height` 48dp, 16 / 14sp. `device_menu_check.py --backups`: XQ-AT72 (Shizuku 已授权, 英文) 与小米平板 (Shizuku 未运行 = 无授权, 中文) 都是 底部只有 "关闭", 正文左右 24.0dp, 三点菜单 刷新 / 保留规则 / 清理过期备份, 保留规则对话框左右 24dp; 截图 `p7-xqat72-backups.png` / `-backups-options.png` / `-backups-policy.png` (有授权), `p7-tablet-backups.png` (无授权). 仪器测试 `PrivilegedBackupUiDeviceTest` 改为经三点菜单打开保留规则 (XQ-AT72, Shizuku 已授权, `am instrument` 5 / 5 通过, 测试包测后卸载)
- [x] P7.2 Q18 (b): 目录卡片图标隐藏时 "更多" 收到 36dp (`ExplorerPageViewHolder` 约 10 行 + `ExplorerRowCompactionTest` 1 项) | 验收: 两台复拍 4 列截图, 名称约 47dp | 证据 E3: c4ecb3c503 + 证据提交; `ExplorerRowCompaction` 目录卡片在图标隐藏时 "更多" 按钮 36dp (原 48dp, 与文件行一致), `ExplorerPageViewHolder` 套用; `ExplorerRowCompactionTest` 8 项 (+1); 手动 4 列复拍: XQ-AT72 竖屏 (418dp) 手动 4 列: 目录卡片 d01 / proj 图标隐藏, "更多" 36dp, 名称可用宽度 45dp (原约 31dp), 文件行 "更多" 36dp, 名称 48dp; 小米平板竖屏手动 4 列: 目录卡片图标隐藏, "更多" 36dp, 名称 120dp, 文件行名称 124dp; 截图 `p7-xqat72-columns4.png`, `p7-tablet-columns4.png`
- [x] P7.3 菜单重构 (D20 / T23): `ExplorerMenuLayout` 默认模板 + 单测, "更多" 子菜单 (版本历史 / 发送 / 用其他应用打开 / 自定义菜单项), `PopupMenu` 三级子菜单验证 | 验收: 单测; 真机截图 一级 / 更多 / 三级 | 证据 E3: c4ecb3c503 + 证据提交; 纯对象 `ExplorerMenuLayout` (默认模板: 一级宿主项保持原顺序, 之后每个插件一个一级菜单 (AutoJs4 在前, 其余按优先级), 末尾是预置分组 "更多" = 版本历史 / 发送 / 用其他应用打开 / 自定义菜单项; `merge` 叠加用户布局, `resolve` 按该行可用的项取舍, 空分组不显示), `ExplorerOptionsMenu` 把树建成 `PopupMenu` (分组 = 子菜单); 文件菜单与目录菜单共用模板与布局, 各自显示自己拥有的项 (Q40); `ExplorerMenuLayoutTest` 8 项; 真机两台: 文件 / 目录菜单 "更多" 在末尾, 文件菜单的 "更多" 为三项 + 自定义菜单项, 目录菜单的 "更多" 只有自定义菜单项, 自建分组 P7A > P7B > 重命名 三级展开并打开重命名对话框 (手机上子菜单替换上一级并带标题行, 平板 sw720dp 层叠弹出; XQ-AT72 的 Pinyin 键盘会把数字后的字母留在输入组合里, 该机的分组名用 `--groups 7701,7702`); 截图 `p7-xqat72-file-menu.png` / `-file-more.png` / `-three-level.png`, `p7-tablet-file-menu.png` / `-dir-menu.png` / `-three-level.png`
- [x] P7.4 自定义菜单项 (D20 / T23): 设置子页 (拖动排序, 显隐开关, 分组 新建 / 重命名 / 删除, 插件来源标注, 恢复默认), Json 键登记 (随设置导入导出), 两处入口 | 验收: 配置合并 / 未知 id / 已卸载插件 单测; 真机操作截图 (排序, 隐藏, 建组并拖入) | 证据 E3: 6a15bf628c (键与模型) + c4ecb3c503 + 证据提交; 设置子页 `ExplorerMenuCustomizationActivity` / `Fragment` (拖动手柄排序, 每行显隐开关, 行菜单 重命名 (分组) / 移动到... / 删除 (自建分组), 插件项第二行 "来自 <插件名>", 分组第二行 "预置分组" / "自建分组", 分组可折叠; 三点菜单 新建分组 / 恢复默认 / 使用说明), 编辑操作在纯对象 `ExplorerMenuTreeEditor` (超过三级时拒绝并提示); 配置存 `EXPLORER_MENU_CUSTOMIZATION` (6a15bf628c, 随设置导入导出), 默认布局不存储; 入口: 文件 / 目录菜单 > 更多 > 自定义菜单项, 设置 > 文件管理器 > 自定义菜单项 (`key_explorer_menu_customization_settings`, 动作条目, 设置清单登记为 Excluded); 单测 `ExplorerMenuCustomizationTest` 6 项 (合并, 未知 id, 已卸载插件) + `ExplorerMenuCustomizationTransferTest` + `ExplorerMenuTreeEditorTest` 7 项; 真机两台: 建组 P7A 与其下 P7B, 重命名移入 P7B, 复制路径移入 P7A, 关闭删除的开关, 存储的布局核对 (两个自建分组, 重命名在第 3 级), 拖动排序, 设置页入口, 恢复默认后菜单还原; 截图 `p7-tablet-customize.png` / `-customize-edited.png` / `-settings-entry.png`, `p7-xqat72-customize-edited.png`
- [x] P7.5 插件菜单规则 (D21 / T24): 协议字段 + 解析 + 旧协议回退 (按插件显示名), AutoJs4 shim 为一级 "AutoJs4" (两项二级), 移除 "安装 AutoJs4 Runtime" 菜单项, 未安装时不出现; 契约文档更新 | 验收: 新 / 旧 catalog 单测; 真机装 3-Stack Archive (旧协议, 归为一级 "3-Stack Archive") 与 AutoJs4 Runtime 截图 | 证据 E3: c4ecb3c503 + 证据提交; 协议 v27 (`ExplorerActionProtocol.VERSION` / `MAX_SUPPORTED_VERSION` 27), catalog 键 `menuGroupLabelResourceName` / `menuGroupLabelFallback` (最长 160 字符), 解析不看 catalog 的协议版本 (Q41); `ExplorerActionMenuGroupPolicy`: 有一级菜单名用它, 没有 (旧协议) 用插件显示名; AutoJs4 shim 归一级 "AutoJs4" (使用 AutoJs4 运行 / 使用 AutoJs4 运行并对照), 未安装 AutoJs4 Runtime 时不出现; 删除 "安装 AutoJs4 Runtime" 菜单项与字符串 (在插件中心安装); 多选工具栏与重命名对话框菜单里的插件动作保持平铺 (Q44); 契约文档 `docs/dev/explorer-action-protocol-v27.md` (含 3-Stack Archive 示例); 单测 `ExplorerActionMenuGroupPolicyTest` 4 项, `ExplorerActionHostFileInfoPolicyTest` / `ExplorerActionAidlOrderTest` 随协议版本更新; 真机: 小米平板 (3-Stack Archive 旧协议 + AutoJs4 Runtime, 测前已装) 文件菜单一级有 "3-Stack Archive" (子菜单 Open as archive... / Compress...) 与 "AutoJs4" (两项), 项目目录菜单有 "AutoJs4", 普通目录没有; XQ-AT72 未装插件, 文件与项目菜单都没有 AutoJs4 项; 截图 `p7-tablet-file-archive.png` / `-file-autojs4.png`
- [x] P7.6 文案 11 语言 + changelog 10 语言 (feature: 自定义菜单项, 插件一级菜单; improvement: 文件菜单精简与 "更多" 子菜单, 特权编辑备份对话框) + 生成 Markdown; `tools/explorer/device_menu_check.py` 逐项 PASS; 截图 `docs/explorer/evidence/p7-*.png`; 本文件 P7 勾选, 附录 D / E / F 回填; `assembleAppDebug` 与 ui/explorer + core/plugin + core.pref 单测通过 | 证据 E1: c4ecb3c503 + 证据提交; 字符串新增 14 条 x 11 语言, 删除 `text_install_autojs4_runtime` x 11, 不翻译的 `text_autojs4` / `key_explorer_menu_customization_settings` 放 `strings_donottranslate.xml`, 全部 ASCII 标点; changelog v6.8.1 feature 2 条 + improvement 2 条 x 10 语言 (放在各自分类的文件管理器条目之后), `check_translations.py --record-sync` 后 OK, `generate_markdown.py` 22 个生成文件, `--check` MARKDOWN_OK; `device_menu_check.py` (工作目录下临时建 p7check, 测后删除, 菜单布局与列数设置还原) XQ-AT72 英文 32 / 32 (`--groups 7701,7702`), 小米平板中文 37 / 37; 证据截图 18 张 `docs/explorer/evidence/p7-*.png`; 因共享树有 P6 未提交的半成品, 构建与单测在隔离克隆 (HEAD 6a15bf628c + 本阶段改动, 即提交内容) 中运行: `:app:assembleAppDebug` 通过, 单测 ui.explorer 28 类 150 例, core.plugin 338 类 2008 例, core.pref 52 类 332 例, ui.settings 12 类 71 例, explorer-action-api 1 类, 共 431 类 2564 例 0 失败 (--no-daemon)

### P8 官方插件升级一级菜单名 (子会话 explorer-p8; 依赖 P7.5; 插件仓库按推送策略可推送可发布; 设备: XQ-AT72 或小米平板)

- [ ] P8.1 注册了文件菜单动作的 11 个官方插件 (APK Inspector, Batch Rename, File Inspector, HTML Previewer, Markdown Previewer, 3-Amber Player, 3-Folio EPUB, 3-Maple Image, 3-Shell Terminal, 3-Stack Archive, 3-Terra Player) 加一级菜单名 (插件自定, 各插件已有语言写全), `protocolVersion` 升级, 版本号 +patch, CI 通过, 按发布门槛发布; 名称建议先列表请维护者确认 (登记 Q27) | 验收: 每个插件在真机上一级菜单名正确, 二级动作齐全 | 证据 E3
- [ ] P8.2 AutoJs4 Runtime: 评估把 "使用 AutoJs4 运行" / "运行并对照" 迁入插件 catalog 并去掉宿主 shim; 不可行时保留 shim 并在此记录原因 | 证据 E2


---

## 附录 A 面板结构对照

| 现状 (从上到下) | 目标 (D5 / D6 / D9) |
| --- | --- |
| 导航行: 后退 / 前进 / 上级 / 刷新 | 不变 |
| 路径行: 主目录 / 复制路径 / 设为工作目录 | 加第四项 收藏当前目录 / 取消收藏 |
| 标题 "Storage" | 删除 |
| (无) | 收藏区: 首行工作目录 (固定), 其余收藏条目, 空时一行提示 |
| (无) | 最近区: 5 条, 展开 / 清空 |
| 存储条目 (根目录, 内部存储, 可移动卡) | 不变, 紧接最近区 |
| Android/data 与 Android/obb 按钮行 | 移入 "更多" |
| 访问方式 行 | 不变 |
| 标题 "Display options" + "All settings" | 删除 |
| 隐藏文件开关 | 不变 |
| 扩展名 行 | 不变 |
| Edit backups 行 | 改名 "特权编辑备份" + 副标题, 移入 "更多", 无授权灰显 |
| (无) | 展开行 "更多" (默认收起): Android/data, Android/obb, 特权编辑备份, 文件管理器设置 |

## 附录 B 待决事项与拍板结果

格式: 编号, 问题, 选项 (推荐项在前, 标出是否已先行), 影响的条目, 改选返工量, 拍板时点. 调度会话用选择题提问, 子会话不自行拍板; 不阻塞的按推荐项先行并登记.

- Q1 "文件管理器设置" 行的落点: (a) `PreferencesActivity.launch` 加可选分类参数, 打开后滚动到 "文件管理器" 分类并高亮 (推荐) / (b) 只打开设置页顶部 / (c) 新建只含该分类的设置子页 | 影响: P3.1 | 改选返工: (b) 删 10 行; (c) 新 Fragment 约 60 行 | 拍板时点: P3 前 (批次 2 前问)
- Q2 文件选择对话框里的收藏区是否显示文件条目: (a) 只显示目录 (推荐, T7 先行) / (b) 显示文件, 点开等同选中该文件 | 影响: P3.2 | 改选返工: (b) `FileChooseListView` 加一个回调, 约 20 行 | 拍板时点: P3 前
- Q3 悬浮窗脚本列表是否记录最近访问: (a) 不记录 (推荐, T7 先行) / (b) 记录 (与主界面共用同一列表) | 影响: P3.4 | 改选返工: (b) 去掉 surface 过滤, 5 行 | 拍板时点: P3 前
- Q4 收藏的路径失效后: (a) 保留, 灰显并提示 "路径不存在", 长按可删除 (推荐, T5 先行) / (b) 显示时自动剔除 (与最近访问相同) | 影响: P2.2, P3.2 | 改选返工: (b) prune 一处, 10 行 | 拍板时点: P3 前
- Q5 Android 10 及以下 (旧存储权限) 的面板文案: (a) 与 Android 11+ 同一面板, 文案为 "需要存储权限才能创建并浏览 <路径>" (推荐, 先行) / (b) 直接申请旧权限, 不显示面板 | 影响: P1.2, P1.4 | 改选返工: (b) 10 行 | 拍板时点: P1 前 (子会话按推荐先行并登记) | 状态: 已按推荐先行待确认 (explorer-p1 已实施, aef7d5b35d, 字符串 `text_explorer_access_permission_required_legacy`)
- Q6 收藏达到 50 条上限: (a) 拒绝加入并提示 (推荐, T5 先行) / (b) 挤掉最旧的一条 | 影响: P2.2, P3.5 | 改选返工: (b) 5 行 | 拍板时点: P3 前
- Q7 开关 "记录最近访问" 关闭后, 路径菜单是否还显示已有的最近条目 (T6 只定了 "停止记录, 保留已有记录"): (a) 关闭时隐藏 "最近" 区, 记录保留, 重新打开后恢复显示 (推荐) / (b) 仍显示已有记录, 只是不再新增 | 影响: P3.3, P3.4 (数据层不受影响, 未先行) | 改选返工: 两者都在 P3 实施, 互换约 2 行条件 | 拍板时点: P3 前 (来源 explorer-p2, 看板登记, 由 explorer-p1 同步到本附录)
- Q8 目录访问对话框里点按不可用项 (Shizuku 未运行, 未检测到 Root) 之后: (a) 先 toast 说明原因, 再照常执行原回调 (Root 仍尝试以 Root 读取, 检测有误时也能用; Shizuku 未运行时原流程打开 Shizuku 应用; 未安装 Shizuku 由原流程提示 "Shizuku 未安装") (推荐, 已先行) / (b) 只说明原因, 不执行回调 / (c) 弹确认对话框 "仍然尝试" | 影响: P1.3 | 改选返工: (b) `ExplorerDirectoryAccessUi.choose` 约 5 行; (c) 约 20 行 + 1 条字符串 x 11 | 拍板时点: P3 前 (来源 explorer-p1)
- Q9 简体中文 / 繁体的术语并存: 面板与 changelog 按 D2 原文用 "全部文件访问权限" (繁体 "全部文件存取權限" / "全部檔案存取權限"), 而对话框选项标题沿用既有的 `text_all_files_access` "所有文件管理权限" (繁体 "所有文件管理權限" / "所有檔案管理許可權"), 受限目录提示用 "所有文件访问权限"; 同一屏幕出现两种叫法: (a) 保持现状 (推荐, 已先行; D2 原文不改) / (b) 统一为系统设置里的叫法 "所有文件访问权限" (改面板文案 3 条, 选项标题 3 条, changelog 简繁 3 条) / (c) 统一为 "全部文件访问权限" (改选项标题与受限提示 6 条) | 影响: P1.2, P1.3, P1.6 | 改选返工: (b) 9 处文案 + 重新生成 Markdown; (c) 6 处文案 | 拍板时点: P3 前 (来源 explorer-p1)
- Q10 D2 里的次按钮 "目录访问方式": 现沿用既有字符串 `text_explorer_access_options` (简体 "目录访问权限", 英文 "Directory access"), 与对话框标题和路径菜单入口同名: (a) 保持现状 (推荐, 已先行; 三处一致) / (b) 简体改为 "目录访问方式" (按钮, 对话框标题, 受限提示中的引用一起改, 11 语言按 "访问方式" 调整措辞) | 影响: P1.2, P1.3 | 改选返工: (b) 11 个 strings 各 1 - 2 条 + changelog 10 语言各 2 处 | 拍板时点: P3 前 (来源 explorer-p1)
- Q11 收藏区的空提示: D5 原文 "长按文件或目录可加入收藏" 与文件列表现有行为冲突 (长按文件 / 目录行进入多选, 不弹菜单), 实施时改为写实际入口 `text_explorer_favorites_empty_hint` "在文件或目录的菜单中点 "收藏", 或在上方收藏当前目录": (a) 保持现状 (推荐, 已先行; 列表长按行为不变) / (b) 多选工具栏增加 "收藏" 动作 (批量加入), 提示改为 "长按选择文件或目录后可加入收藏" | 影响: P3.2, P3.5 | 改选返工: (b) `ExplorerSelectionToolbarController` 一个动作约 30 行 + 提示文案 x 11 | 拍板时点: P4 前, 不阻塞 (来源 explorer-p3) | 状态: 已决 (2026-11-06 19:50, 维护者选: a, 已实施)

- Q12 对话框宽度上限 560dp 的语义: 1.5 节 "对话框没有宽度上限, 平板上接近整屏宽" 与实际不符, material-dialogs (`modules/material-dialogs` 的 `DialogInit`) 本来就把对话框宽度设为 `md_dialog_max_width` 与 "屏幕宽 - 2 x 28dp" 的较小值 (356dp; sw600dp 起 446dp; sw720dp 起 496dp; sw720dp 横屏 564dp), 小米平板实测竖屏 496dp, 横屏 564dp: (a) 按 T12 字面做上限, `ExplorerDialogWidth.apply` 只收窄 (四个对话框在 sw720dp 横屏 564 -> 560dp, 其余尺寸与手机不变; changelog 不提对话框) (推荐, 已先行) / (b) 宽屏 (最小宽度 >= 600dp) 上四个对话框统一放宽到 min(560dp, 屏幕宽 - 56dp) (平板竖屏 496 -> 560dp, sw600dp 平板 446 -> 560dp; 手机不变), 目录访问卡片与备份列表更宽 | 影响: P4.4, P4.5 (changelog) | 改选返工: (b) `ExplorerDialogWidth` 约 10 行 + 单测 1 项 + changelog 10 语言各补半句 + 重新生成 Markdown + 平板复拍 | 拍板时点: P5 前, 不阻塞 (来源 explorer-p4) | 状态: 已决 (2026-11-07 09:12, 维护者选: a, 已实施)

- Q13 列数选项的位置 (维护者 2026-11-07 09:30 追加需求 "文件管理器列数选项, 竖屏与横屏分开, 最多 4 列, 默认自动"): (a) 面板显示选项区加一行 "列数" (副标题当前值, 对话框两组单选 竖屏 / 横屏, 各 自动 / 1 - 4) + 设置页 "文件管理器" 分类加 "竖屏列数" / "横屏列数" 两项, 同一对设置键 (推荐) / (b) 只在设置页 / (c) 只在面板 | 影响: P4.7 | 拍板时点: P4.6 前 (调度会话选择题)
- Q14 列数范围: (a) 手动 1 - 4, 自动仍按每 300dp 一列, 上限由 3 提到 4 (>= 1200dp 才 4 列) (推荐) / (b) 手动 1 - 4, 自动仍最多 3 / (c) 都最多 3 | 影响: P4.6 | 拍板时点: P4.6 前
- Q15 横竖屏判定与宿主范围: (a) 列表 宽 > 高为横屏, `onSizeChanged` 重算 (分屏 / 多窗口也正确); 只有主界面文件页读手动值, 其他宿主走自动 (推荐) / (b) `Configuration.orientation`, 所有宿主 / (c) 列表宽高, 所有宿主 | 影响: P4.6, P4.7 | 拍板时点: P4.6 前
- Q16 手动列数在窄屏: (a) 原样生效, 不设最小列宽, 设置页摘要与对话框提示 "列较多时文件名会截断" (推荐) / (b) 受最小列宽 160dp 约束并显示 "4 (实际 2)" / (c) 窄屏不显示该选项 | 影响: P4.6, P4.7 | 拍板时点: P4.6 前
- Q17 真机发现 Q16 (a) 的前提不成立: 手机竖屏 (XQ-AT72, 列表 418dp) 手动 3 / 4 列时文件名完全不显示, 而非截断 (脚本行的图标, 运行, 编辑, 更多固定占约 172dp, 3 列每格 139dp, 4 列每格 104dp; 平板竖屏 4 列 180dp 名称只剩约 8dp): (a) 最小列宽 200dp, 不足时自动减少列数 (手机竖屏最多 2 列, 平板竖屏最多 3 列, 摘要写 "竖 4 (实际 2)"; 改 Q16 (a)) (提问时的推荐) / (b) 窄格收起行内按钮, 移到更多菜单顶部 (保留 Q16 (a)) / (c) 窄格改为图标在上名称在下的网格样式, 另立 P4.9 / (d) 保持现状, 只改提示 | 影响: P4.7, P4.8 (提示文案 11 语言, changelog 10 语言) | 阻塞 P4.7 验收, 子会话 explorer-p4b 当轮用选择题提问 | 拍板时点: P4.7 中

- Q18 目录卡片在窄格的 "更多" 按钮: Q17 之后手机竖屏 4 列 (104dp) 的目录卡片隐藏图标与日期, 名称只剩约 31dp, 其中 "更多" 按钮占 52dp (36dp 图标区 + 两侧 16dp 内边距, 文件行为 36dp): (a) 保持现状, 触控区与改动前一致 (推荐, 已先行) / (b) 图标隐藏时把目录 "更多" 收到 36dp, 与文件行一致, 名称约 47dp (多约 2 个字符) | 影响: P4.7 | 改选返工: (b) `ExplorerPageViewHolder` 约 10 行 + `ExplorerRowCompactionTest` 1 项 + 两台复拍 4 列截图 | 拍板时点: P5 前, 不阻塞 (来源 explorer-p4b)

拍板结果回填在此, 格式: `- 已决 (YYYY-MM-DD HH:MM, 维护者选: ...) Qn ...`.

- 已决 (2026-11-06 17:55, 维护者选: a) Q1 "文件管理器设置" 行打开设置页后滚动到 "文件管理器" 分类并短暂高亮 (`PreferencesActivity.launch` 加可选分类参数), explorer-p3 实施 (902b6a132a).
- 已决 (2026-11-06 17:55, 维护者选: a) Q2 文件选择对话框与脚本选择类宿主 (Tasker / 桌面小部件) 的收藏区与最近区只显示目录条目, explorer-p3 实施 (902b6a132a).
- 已决 (2026-11-06 17:55, 维护者选: b, 非推荐项) Q3 悬浮窗脚本列表也记录最近访问, 与主界面共用同一份列表; 文件选择对话框与 Tasker / 小部件的选择器仍不记录. 实现为 `ExplorerView` 的显式开关 (不靠 surface 判断), 由 `ExplorerFragment` 与 `CircularMenu` 打开; T7 / T8 已按此改写. explorer-p3 实施 (902b6a132a).
- 已决 (2026-11-06 17:55, 维护者选: a, 已实施) Q4 收藏的路径失效后保留, 面板里灰显并注 "路径不存在", 长按可删除; 数据层不剔除 (explorer-p2 已实施, 面板由 explorer-p3 实施, 902b6a132a).
- 已决 (2026-11-06 17:55, 维护者选: a, 已实施) Q5 Android 10 及以下与 Android 11+ 同一面板, 文案 "需要存储权限才能创建并浏览 <路径>" (explorer-p1, aef7d5b35d).
- 已决 (2026-11-06 17:55, 维护者选: b, 非推荐项) Q6 收藏满 50 条再加时挤掉最早加入的一条 (按 addedAt), 不再拒绝; `ExplorerFavoriteList.add` 的 `LIMIT_REACHED` 改为 `REPLACED_OLDEST`, toast "收藏已达上限 50 条, 已替换最早加入的一条" (T5 已同步改写). explorer-p3 实施 (数据层 40b929da0e, 面板 902b6a132a).
- 已决 (2026-11-06 17:55, 维护者选: a) Q7 "记录最近访问" 关闭时路径菜单隐藏整个 "最近" 区, 记录保留, 重新打开后恢复显示. explorer-p3 实施 (902b6a132a).
- 已决 (2026-11-06 17:55, 维护者选: a, 已实施) Q8 点按不可用项先 toast 说明原因, 再照常执行原回调 (explorer-p1, aef7d5b35d).
- 已决 (2026-11-06 17:55, 维护者选: b, 非推荐项) Q9 简体与繁体统一为系统设置页的叫法: 简体 "所有文件访问权限", 香港与台湾 "所有檔案存取權"; 改 P1 面板文案, `text_all_files_access` 选项标题, 受限目录提示及引用该名称的同组文案, changelog v6.8.1 简繁三种语言的相关条目, 并重新生成 Markdown; 其他 8 种语言不动. explorer-p3 实施 (902b6a132a).
- 已决 (2026-11-06 17:55, 维护者选: a, 已实施) Q10 次按钮沿用 `text_explorer_access_options` (简体 "目录访问权限"), 与对话框标题和路径菜单入口同名 (explorer-p1, aef7d5b35d).
- 已决 (2026-11-06 19:50, 维护者选: a, 已实施) Q11 收藏区空提示保持写实际入口的文案, 列表长按行为不变 (explorer-p3).
- 已决 (2026-11-07 09:12, 维护者选: a, 已实施) Q12 对话框宽度 560dp 按 T12 字面做上限: `ExplorerDialogWidth.apply` 只收窄, 实际只影响 sw720dp 横屏 (564 -> 560dp), 手机与平板竖屏保持 material-dialogs 给出的宽度; changelog 不提对话框 (explorer-p4, 8cbea453d5).
- 已决 (2026-11-07 09:30, 维护者选: a) Q13 面板显示选项区 "列数" 行 + 设置页 "竖屏列数" / "横屏列数" 两项, 同一对设置键 (D13; explorer-p4b 实施; 设置页两项由 Q19 合并为一项).
- 已决 (2026-11-07 09:30, 维护者选: a) Q14 手动 1 - 4, 自动上限由 3 提到 4 (>= 1200dp 才 4 列) (D13; explorer-p4b 实施).
- 已决 (2026-11-07 09:30, 维护者选: a) Q15 列表宽 > 高为横屏, 尺寸变化时重算; 只有主界面文件页读手动值并显示 "列数" 行, 其他宿主走自动 (D13 / T17; explorer-p4b 实施).
- 已决 (2026-11-07 09:30, 维护者选: a) Q16 手动列数在窄屏原样生效, 不设最小列宽; 提示文案由 Q17 改写 (D13; explorer-p4b 实施).
- 已决 (2026-11-07 10:33, 维护者选: b 并补充, 非提问时的推荐项) Q17 窄格先收起行内按钮 (移到更多菜单顶部), 再按优先级逐步隐藏, 优先级高的优先保留: 文件名 > 文件大小 > 修改日期 > 左侧图标; 文件名始终显示. 提示改为 "列较窄时, 行内按钮收进更多菜单, 再依次隐藏图标, 修改日期与文件大小" (`text_explorer_columns_compact_hint`, 11 语言), changelog 同步 (D13 / T18; explorer-p4b 实施; 提示由 Q19 移到 "了解更多").
- 已决 (2026-11-07 13:2x, 维护者指示, 未出选择题) Q19 设置页 "竖屏列数" / "横屏列数" 合并为一项 "列数", 处理方式与面板 "列数" 行相同: 副标题同为 "自动 (竖 2, 横 3)" / "竖 2, 横 4" (不再附提示), 点按打开同一对话框. 副标题与对话框正文去掉窄行提示, 较细的说明 (自动列数的规则, 横屏判定, 不受影响的列表, 窄行收起顺序) 收进对话框标题栏选项菜单的 "了解更多", 与 "使用默认值" 放在一起 (原中性按钮 "使用默认" 去掉); 设置项长按显示同一说明. 字符串删 `text_explorer_columns_compact_hint`, 加 `description_explorer_columns_preference` (11 语言), 键 `key_explorer_columns` (动作条目, 不持久化), 删数组 `keys_explorer_columns`; changelog 入口改为 "设置 > 文件管理器 > 列数" x 10 (D13 / T17; explorer-p4b 实施, a573ed2f5a).
- Q20 新需求与 P5 的先后 (2026-11-07 维护者追加 7 项需求): (a) 新需求先做, P5 最后 (推荐) / (b) 先 P5 再新需求 / (c) 并行, P5 只验不受影响部分 | 影响: 批次顺序 | 拍板时点: 发卡前
- Q21 收藏夹 / 最近访问的展示形式 (需求 4): (a) 面板内二级页 (推荐) / (b) 独立对话框 / (c) 底部弹层 | 影响: P6.3 | 拍板时点: P6 前
- Q22 插件菜单注册规则与旧插件 (需求 7): (a) 加必填一级菜单名, 旧协议按插件名分组 (推荐) / (b) 加规则, 旧插件仍平铺 / (c) 只做宿主侧分组不改协议 | 影响: P7.5, P8 | 拍板时点: P7 前
- Q23 二级页条目的左右滑动 (需求 4): (a) 右滑置顶, 左滑移除, Snackbar 可撤销, RTL 镜像 (推荐) / (b) 滑动露出按钮再点 / (c) 不做滑动只用长按菜单 | 影响: P6.3 | 拍板时点: P6 前
- Q24 点击行为设置的范围与位置 (需求 4): (a) 一项共用, 文件夹也适用 (默认行为 = 进入, 跳转 = 父目录高亮), 设置页 + 二级页三点菜单, "不再询问" 写入设置 (推荐) / (b) 收藏夹与最近访问各一项 / (c) 文件与文件夹各一项 | 影响: P6.4 | 拍板时点: P6 前
- Q25 自定义菜单项的界面与分组含义 (需求 7): (a) 设置子页, 分组 = 子菜单, 最多三级, 入口两处 (推荐) / (b) 对话框内完成 / (c) 子页但分组 = 分隔线段落 | 影响: P7.3, P7.4 | 拍板时点: P7 前
- Q26 批次划分: (a) 两张并行 (P6 面板, P7 菜单) + P5 最后 (推荐) / (b) 三张, 小改先行 / (c) 串行 | 影响: 批次 5 - 7 | 拍板时点: 发卡前
- Q40 目录菜单是否与文件菜单共用 "自定义菜单项" 的布局: (a) 共用一份默认模板与配置, 目录菜单只显示其中目录可用的项 (推荐, 已先行) / (b) 目录菜单只按插件规则分组, 不受自定义影响 / (c) 自定义页分 "文件菜单" / "目录菜单" 两个标签, 各存一份配置 | 影响: P7.3, P7.4 | 改选返工: (b) `ExplorerPageViewHolder` 约 10 行; (c) 约 150 行 + 文案 11 语言 + 设置键改为两个 (inventory 再生成) | 拍板时点: P5 前 | 来源: explorer-p7
- Q41 `menuGroupLabel` 从哪些 catalog 读取: (a) 任何协议版本的 catalog 都读, 插件不提高协议版本也能声明, 旧宿主忽略该键 (推荐, 已先行; P8 的插件在 6.8.0 宿主上仍可用) / (b) 只读 v27 及以上的 catalog | 影响: P7.5, P8 | 改选返工: (b) 解析处 1 行 + 单测 1 项; P8 各插件须把 catalog 提到 v27 并要求宿主 6.8.1, 6.8.0 宿主上插件动作会消失 | 拍板时点: P8 前 | 来源: explorer-p7
- Q42 特权编辑备份对话框的 "刷新" (D15 只点名 "保留规则" 与 "清理过期备份"): (a) 也移入标题栏三点菜单, 排在最前 (推荐, 已先行; 正文只剩说明与策略摘要) / (b) 正文状态行右侧保留 "刷新" 文字按钮 | 影响: P7.1 | 改选返工: (b) 约 10 行 + 仪器测试 1 处 | 拍板时点: P5 前 | 来源: explorer-p7
- Q43 特权编辑备份列表上方的状态行 (读取中 / 无备份 / 数量与总大小, 有清理警告时附警告): (a) 保留, 作为列表的标题行 (14sp 次要色) (推荐, 已先行) / (b) 去掉, 数量与大小并入策略摘要, 清理警告改为打开时 toast | 影响: P7.1 | 改选返工: (b) 约 15 行 | 拍板时点: P5 前 | 来源: explorer-p7
- Q44 多选工具栏与重命名对话框菜单中的插件动作: (a) 保持平铺, 不按插件分组, 不受 "自定义菜单项" 影响 (推荐, 已先行; 这两处只列匹配所选项的少量动作, 多选工具栏在 P6 的 `ExplorerView.kt`) / (b) 也按插件分组 | 影响: P7.5 | 改选返工: (b) 约 40 行 (其中 `ExplorerView.kt` 约 15 行, 需与 P6 协调) + 截图 | 拍板时点: P5 前 | 来源: explorer-p7
- 已决 (2026-11-07 15:40, 维护者选: b, 非推荐项) Q18 目录卡片图标隐藏时 "更多" 收到 36dp, 与文件行一致, 名称约 47dp (P7.2; explorer-p7 实施, 两台复拍 4 列截图).
- 已决 (2026-11-07 15:40, 维护者选: a) Q20 新需求 (P6 - P8) 先做, P5 验收放最后 (D22).
- 已决 (2026-11-07 15:40, 维护者选: a) Q21 收藏夹 / 最近访问在同一面板内切到二级页 (D17 / T19; explorer-p6 实施).
- 已决 (2026-11-07 15:40, 维护者选: a 并补充) Q22 契约加一级菜单名, 只有注册了文件菜单动作的插件必填, 没有注册动作的插件不需要该字段; 旧协议按插件显示名建一级菜单 (D21 / T24; explorer-p7 实施, 官方插件升级在 P8).
- 已决 (2026-11-07 15:40, 维护者选: a) Q23 右滑置顶, 左滑移除, Snackbar 可撤销, RTL 镜像 (D17 / T20; explorer-p6 实施).
- 已决 (2026-11-07 15:40, 维护者选: a) Q24 点击行为一项共用, 文件夹也适用; 设置页 + 二级页三点菜单; "不再询问" 写入设置 (D17 / T21; explorer-p6 实施).
- 已决 (2026-11-07 15:40, 维护者选: a 并更正) Q25 自定义菜单项为设置子页, 分组 = 子菜单, 最多三级; 更正: AutoJs4 两项来自 AutoJs4 Runtime 插件, 默认不存在, 安装后是一级菜单项 "AutoJs4" (与其他插件一致, 注册名 "AutoJs4"), 不放进 "更多" (D20 / D21 / T23 / T24; explorer-p7 实施).
- 已决 (2026-11-07 15:40, 维护者选: a) Q26 两张并行卡片 (explorer-p6 面板, explorer-p7 菜单), 之后 P8 插件升级, P5 最后 (D22).

## 附录 C 证据等级

| 等级 | 含义 |
| --- | --- |
| E0 | 代码已提交, 编译通过 |
| E1 | E0 + JVM 单测通过 |
| E2 | E1 + AVD 冒烟通过 (记录 API level) |
| E3 | E2 + 真机冒烟通过 (记录机型) |

## 附录 D 设备矩阵与基线 (P5 回填)

| 设备 | 系统 | 用途 | 原包 versionCode / md5 | 结果 |
| --- | --- | --- | --- | --- |
| 临时 AVD API 29 (x86_64, google_apis) | Android 10 | 全新安装, 旧存储权限路径 (P1 补加: Android 11 起 `AllFilesAccessPermission` 只认全部文件访问) | - | P1: 检查脚本 9 / 9, 向导建出 (explorer-p1, 已删除) |
| 临时 AVD API 30 (x86_64, google_apis_playstore, 本机无 google_apis 镜像) | Android 11 | 全新安装, 全部文件访问 (原写 "旧权限路径" 有误) | - | P1: 检查脚本 10 / 10, 向导建出 (explorer-p1, 已删除) |
| 临时 AVD API 35 (x86_64, google_apis) | Android 15 | 全新安装, 全部文件访问 | - | P1: 检查脚本 9 / 9, 向导建出, 截图 3 张 (explorer-p1, 已删除) |
| 临时 AVD explorer_p3_api35 (API 35, x86_64, google_apis, 英文) | Android 15 | P3 路径菜单冒烟: 收藏 / 最近 / 更多 / 特权编辑备份 / 设置页定位 / 文件选择框与悬浮窗脚本列表的记录范围 | - (每次 `pm clear`, 装隔离克隆的 debug 构建) | P3: `device_path_menu_check.py` 16 / 16 (含悬浮窗), 截图 5 张 (explorer-p3 建, explorer-p3b 收口后已删除) |
| 小米平板 968e9f18 (23046RP50C, Xiaomi Pad 6 Pro, 1800 x 2880 @ 400 dpi, sw720dp) | Android 15 | 宽屏 (横 / 竖) | 原包 6551, base.apk md5 eb5cfeadef06... (2026-11-07 explorer-p4 核对, 单 APK, debuggable) | P4: 装 debug 6640 (md5 f52cd189), `device_wide_layout_check.py` 中文 15 / 15, 阿拉伯语 (应用语言) 11 / 11; 测后 install -r -d 装回 6551, md5 一致, 旋转 1 / 0 与应用语言 [] 还原 (explorer-p4); P4.6 - P4.8: 装 debug 6640 (含 Q17, md5 a9aa4ddb), `device_columns_check.py` 中文 29 / 29; 测后 install -r -d 装回 6551, md5 一致, 旋转 1 / 0, 列数设置与悬浮按钮开关还原 (explorer-p4b); P7: 装隔离克隆 debug 6640 (arm64 md5 17eeb515), 3-Stack Archive (旧协议) 与 AutoJs4 Runtime 测前已装 (测后保留), Shizuku 未运行 (无授权), `device_menu_check.py` 中文 37 / 37; 测后 install -r -d 装回 6551, md5 eb5cfead 一致 (explorer-p7) |
| Sony XQ-AT72 (QV710AF65F, 1096 x 2560 @ 420 dpi) | Android 12 | 窄屏回归, Shizuku | 原包 6641, base.apk md5 fe59a68e600e... (2026-11-07 explorer-p4 核对; 2026-11-03 记录的 5935 已被其他会话的克隆宿主取代) | P4: 装 debug 6640, `device_wide_layout_check.py` 英文 11 / 11 (竖屏单列, 面板满宽左对齐, 对话框 356dp 不变; 横屏 975dp 3 列); 测后 install -r -d 装回 6641, md5 一致 (explorer-p4); P4.6 - P4.8: 装 debug 6640 (含 Q17, md5 a9aa4ddb; 原包 6641 更高, 须 install -r -d), `device_columns_check.py` 英文 27 / 27; 测后装回 6641, md5 一致, 旋转按开测时的 0 / 0 还原 (explorer-p4b); P7: 装隔离克隆 debug 6640 (arm64 md5 17eeb515), Shizuku 已授权, 未装插件, `device_menu_check.py` 英文 32 / 32 (`--groups 7701,7702`), 仪器测试 `PrivilegedBackupUiDeviceTest` 5 / 5 (测试包测后卸载); 测后 install -r -d 装回 6641, md5 fe59a68e 一致 (explorer-p7) |
| OnePlus 63751f63 | Android 15 (ColorOS) | 权限授予与自动建目录 (只删 Scripts 目录) | 待记录 | |

设备占用登记: `D:/idea-projects/locks.md` (与 `local_8ab23cdc` 笔记目录的 `locks.md` 两处都查).

## 附录 E 文件地图 (计划, 阶段完成后回填实际路径)

| 阶段 | 新增 | 修改 |
| --- | --- | --- |
| P1 (实际, aef7d5b35d) | `util/WorkingDirectoryAutoCreatePolicy.kt`, `ui/explorer/ExplorerAccessErrorPolicy.kt`, `ui/explorer/DirectoryAccessOptionState.kt`, `res/drawable/ic_explorer_access_{standard,all_files,shizuku,root}.xml`, `tools/explorer/device_fresh_install_check.py`, `docs/explorer/evidence/p1-*.png` (4 张), 测试 `util/WorkingDirectoryAutoCreatePolicyTest.kt`, `ui/explorer/ExplorerAccessErrorPolicyTest.kt`, `ui/explorer/DirectoryAccessOptionStateTest.kt` | `util/WorkingDirectoryUtils.kt`, `ui/main/MainActivity.kt`, `ui/wizard/permission/PermissionWizardRunner.kt`, `ui/explorer/ExplorerDirectoryAccessUi.kt` (对话框重写), `ui/explorer/ExplorerView.kt` (失败 / 成功分支, 页面切换时的状态复位, 面板按钮), `res/layout/explorer_view.xml`, `strings.xml` x 11, `.changelog` x 10 + `translation_baseline.json` + 生成的 Markdown 22 个, `.gitignore` (`tools/explorer` 白名单) |
| P2 | `model/explorer/ExplorerFavoriteList.kt`, `model/explorer/ExplorerRecentList.kt`, `ui/settings/ClearExplorerRecentHistoryPreference.kt`, 对应测试 | `core/pref/keys/ExplorerKeys.kt`, `core/pref/keys/MiscStateKeys.kt`, `res/xml/fragment_preferences.xml`, `docs/settings/inventory.md` / `defaults.md` / baseline, `strings.xml` x 11 |
| P3 (实际, explorer-p3 / p3b; 40b929da0e, 902b6a132a) | `ui/explorer/ExplorerPathMenuSections.kt`, `ui/explorer/ExplorerRecentRecordPolicy.kt`, `res/drawable/ic_explorer_{folder,file,favorite,favorite_border,recent}.xml`, `tools/explorer/device_path_menu_check.py`, `docs/explorer/evidence/p3-api35-*.png` (5 张), 测试 `ui/explorer/ExplorerPathMenuSectionsTest.kt`, `ui/explorer/ExplorerRecentRecordPolicyTest.kt` | `ui/explorer/ExplorerPathMenu.kt` (重写), `ui/explorer/ExplorerView.kt` (`recordsRecentItems` / `pathMenuListsFiles`, 记录点, 收藏动作), `ExplorerItemViewHolder.kt` (`openByDefaultClick` 抽出), `ExplorerPageViewHolder.kt`, `ExplorerBuiltInActionHandler.kt`, `ui/main/scripts/ExplorerFragment.kt`, `ui/floating/CircularMenu.java`, `res/menu/menu_script_options.xml`, `menu_dir_options.xml`, `res/values/ids_explorer_path_menu.xml`, `ui/explorer/PrivilegedBackupUi.kt`, `ui/settings/PreferencesActivity.kt` (`Category`), `ui/settings/PreferencesFragment.kt` (定位与高亮), `model/explorer/ExplorerFavoriteList.kt` + 测试 (Q6), `strings.xml` x 11, `.changelog` x 10 + `translation_baseline.json` + 生成的 Markdown 22 个 (计划中的 `EditorFileService.kt` 无需改动: 备份文案只经 `text_privileged_backup*` 引用) |
| P4 (实际, explorer-p4; 8cbea453d5 + 第 2 笔证据提交) | `ui/explorer/ExplorerColumnPolicy.kt`, `ui/explorer/ExplorerPathMenuPlacement.kt` (计划外: 面板宽度与 x 的纯对象, 便于单测 RTL), `ui/explorer/ExplorerDialogWidth.kt`, 测试 `ui/explorer/ExplorerColumnPolicyTest.kt` / `ExplorerPathMenuPlacementTest.kt` / `ExplorerDialogWidthTest.kt`, `tools/explorer/device_wide_layout_check.py`, `docs/explorer/evidence/p4-*.png` | `ui/explorer/ExplorerView.kt` (`mColumns`, `onSizeChanged` -> `updateColumns`, 跨格查询改用策略, `isWideLayout`), `ExplorerAdapter.kt` (`rowAtOrNull`), `ExplorerPathMenu.kt` (面板定位, 收藏重命名对话框限宽), `ExplorerDirectoryAccessUi.kt` (目录访问对话框, 特权项文件信息限宽), `PrivilegedBackupUi.kt` (备份主对话框限宽), `.changelog` x 10 + `translation_baseline.json` + 生成的 Markdown 22 个 |
| P4.6 - P4.8 (实际, explorer-p4b; 2da041eee8 + 第 2 笔证据提交) | `ui/explorer/ExplorerColumnsDialog.kt`, `ui/explorer/ExplorerRowCompaction.kt` 与 `ui/explorer/ExplorerRowLayout.kt` (Q17), `ui/settings/ExplorerColumnsPreference.kt`, 测试 `ui/explorer/ExplorerRowCompactionTest.kt`, `tools/explorer/device_columns_check.py`, `docs/explorer/evidence/p4b-*.png` (10 张) | `core/pref/keys/ExplorerKeys.kt`, `ui/explorer/ExplorerColumnPolicy.kt`, `ExplorerView.kt`, `ExplorerPathMenu.kt`, `ExplorerPathMenuSections.kt`, `ExplorerItemViewHolder.kt` / `ExplorerPageViewHolder.kt` (窄行), `ui/main/scripts/ExplorerFragment.kt`, `res/layout/explorer_file.xml` / `explorer_directory.xml`, `res/xml/fragment_preferences.xml`, `res/values/arrays.xml` / `ids_explorer_path_menu.xml` / `strings_donottranslate.xml`, `strings.xml` x 11, 测试 `ExplorerColumnPolicyTest` / `ExplorerPathMenuSectionsTest` / `ExplorerKeysTest` / `SettingsDomainsTest`, `docs/settings/inventory.md` / `defaults.md`, `tools/settings/classification.json`, `tools/explorer/device_wide_layout_check.py` (自动上限 4, 按条目左缘分列), `.changelog` x 10 + `translation_baseline.json` + 生成的 Markdown 22 个; Q19 (a573ed2f5a + 证据提交): `ExplorerColumnsPreference.kt` 改为 `MaterialPreference`, `ExplorerColumnsDialog.kt` (选项菜单, 去掉提示, 共用摘要与估算), `ExplorerPathMenu.kt`, `fragment_preferences.xml` (两项合并), `strings_donottranslate.xml` / `arrays.xml`, `strings.xml` x 11, 测试 `SettingsDomainsTest` (注释), `.changelog` x 10 + 基线 + Markdown 22 个, `inventory.md` / `defaults.md` / `classification.json`, `device_columns_check.py` (选项菜单与设置页单项), 截图 2 张换新 + 3 张新增 |
| P5 | `tools/explorer/device_explorer_check.py` | 本文件, `.changelog` x 10 (校对) |
| P6 (计划, explorer-p6) | `ui/explorer/ExplorerNavigationLayout.kt`, `ui/explorer/ExplorerPathMenuPage.kt`, `ui/explorer/ExplorerShortcutPageView.kt` (二级页列表), `ui/explorer/ExplorerShortcutClickPolicy.kt`, `ui/explorer/ExplorerItemHighlighter.kt`, 对应测试, `tools/explorer/device_panel_check.py`, `docs/explorer/evidence/p6-*.png` | `ui/explorer/ExplorerPathMenu.kt`, `ui/explorer/ExplorerPathMenuSections.kt`, `ui/explorer/ExplorerView.kt` (路径栏长按, 定位高亮, 面板不收起), `model/explorer/ExplorerFavoriteList.kt` / `ExplorerRecentList.kt`, 面板布局 xml; 共用文件 (只暂存自己的 hunk): `core/pref/keys/ExplorerKeys.kt`, `res/xml/fragment_preferences.xml`, `strings.xml` x 11 (含 `text_add_to_favorites` 值改 "添加收藏"), `.changelog` x 10, settings inventory / defaults / baseline |
| P7 (实际, explorer-p7; 6a15bf628c, c4ecb3c503 + 证据提交) | `ui/explorer/ExplorerMenuCustomization.kt` (Json 模型, 6a15bf628c), `ui/explorer/ExplorerMenuLayout.kt`, `ui/explorer/ExplorerMenuTreeEditor.kt` (子页编辑操作的纯对象, 计划外), `ui/explorer/ExplorerOptionsMenu.kt` (树 -> `PopupMenu`, 计划外), `ui/settings/ExplorerMenuCustomizationActivity.kt` / `ExplorerMenuCustomizationFragment.kt` / `ExplorerMenuCustomizationPreference.kt`, `res/layout/fragment_explorer_menu_customization.xml` / `item_explorer_menu_customization.xml`, `res/values/ids_explorer_menu_customization.xml`, `core/plugin/explorer/ExplorerActionMenuGroupPolicy.kt`, 测试 `ui/explorer/ExplorerMenuCustomizationTest.kt` / `ExplorerMenuCustomizationTransferTest.kt` (6a15bf628c) / `ExplorerMenuLayoutTest.kt` / `ExplorerMenuTreeEditorTest.kt`, `core/plugin/explorer/ExplorerActionMenuGroupPolicyTest.kt`, 契约文档 `docs/dev/explorer-action-protocol-v27.md`, `tools/explorer/device_menu_check.py`, `docs/explorer/evidence/p7-*.png` (18 张) | `ui/explorer/ExplorerItemViewHolder.kt` / `ExplorerPageViewHolder.kt` (菜单改由 `ExplorerMenuLayout` 生成; Q18 (b)), `ui/explorer/ExplorerRowCompaction.kt`, `ui/explorer/PrivilegedBackupUi.kt`, `ui/explorer/ExplorerBuiltInActionHandler.kt` / `ExplorerPluginActionProvider.kt`, `ui/autojs4/AutoJs4RuntimePluginUi.kt`, `res/menu/menu_script_options.xml` / `menu_dir_options.xml`, `core/plugin/explorer/ExplorerActionCatalogParser.kt` / `ExplorerActionRegistry.kt` (`ExplorerActionDescriptor.kt` 未改), `plugin-api/explorer-action-api` 的 `ExplorerActionProtocol.kt` / `ExplorerActionCatalogKeys.kt` / `ExplorerActionAidlOrderTest.kt`, `AndroidManifest.xml` (子页 Activity), `core/pref/keys/ExplorerKeys.kt`, `res/xml/fragment_preferences.xml`, `strings_donottranslate.xml`, `docs/settings/inventory.md` / `defaults.md`, `tools/settings/classification.json`, `ExplorerKeysTest.kt` / `SettingsDomainsTest.kt` (6a15bf628c), 仪器测试 `PrivilegedBackupUiDeviceTest.kt`, 测试 `ExplorerActionHostFileInfoPolicyTest.kt` / `ExplorerRowCompactionTest.kt`; 共用: `strings.xml` x 11, `.changelog` x 10 + `translation_baseline.json`, 生成的 Markdown 22 个 (只暂存本会话的 hunk). `ExplorerView.kt` 未改 |
| P8 (计划, explorer-p8) | 各插件仓库: catalog 加一级菜单名, 版本号, changelog | AutoJs4 Runtime 插件与宿主 shim (T24) |

## 附录 F 文案与 changelog 清单 (计划)

字符串 (资源名按 `name` 升序插入; 值以简体中文为源翻译到其余 10 种语言):

- P1: `text_explorer_access_permission_required` (带 `%1$s` 路径), `text_explorer_access_grant`, `text_explorer_access_option_normal_summary` / `_all_files_summary` / `_shizuku_summary` / `_root_summary`, `text_explorer_access_state_current` / `_granted` / `_shizuku_missing` / `_shizuku_not_running` / `_shizuku_not_granted` / `_root_unavailable`.
- P2: `key_explorer_favorites`, `key_explorer_recent_items`, `key_explorer_recent_history`, `key_clear_explorer_recent_history` (键名放 `strings_donottranslate.xml` 如仓库惯例), `text_record_explorer_recent_history` + `summary_...`, `text_clear_explorer_recent_history` + `summary_...`, `text_explorer_favorites_limit_reached`.
- P3: `text_explorer_favorites`, `text_explorer_recent`, `text_explorer_add_to_favorites`, `text_explorer_remove_from_favorites`, `text_explorer_favorites_empty_hint`, `text_explorer_favorite_rename`, `text_explorer_favorite_move_up`, `text_explorer_favorite_path_missing`, `text_explorer_recent_clear`, `text_explorer_show_more` / `text_explorer_show_less`, `text_explorer_more`, `text_explorer_file_manager_settings`, `text_privileged_backups` (改值), `text_privileged_backups_summary`, `text_privileged_backups_unavailable`.

changelog v6.8.1 (简体中文草稿, 子会话按实际行为定稿):

- feature: 文件管理器收藏夹, 可在路径菜单的 "收藏" 区固定常用目录与文件 (入口: 文件 / 目录菜单 > 收藏, 路径菜单 > 收藏当前目录), 收藏随设置导出
- feature: 文件管理器最近访问, 路径菜单 "最近" 区列出最近访问的目录与文件 (设置 > 文件管理器 > 记录最近访问)
- improvement: 默认脚本工作目录在获得存储权限后自动创建, 目录缺失且无权限时文件页直接提供 "授予权限" 按钮
- improvement: "目录访问" 对话框改为带图标与状态说明的选项列表
- improvement: 文件管理器路径菜单精简, Android/data, Android/obb 与特权编辑备份收入 "更多"
- improvement: 文件管理器在宽屏设备上限制菜单与对话框宽度, 文件列表按宽度显示多列
- improvement: "编辑备份" 更名为 "特权编辑备份" 并说明用途

2026-11-07 追加 (P6 / P7, 子会话按实际定稿):

- P6 字符串: 按钮 `text_explorer_favorites_page` ("收藏夹"), `text_explorer_recent_page` ("最近访问"); 第一排 / 第二排按钮的精简文案 (11 种语言, 单行能放下: 后退 / 前进 / 首页 / 上级 / 刷新; 复制路径 / 设为工作目录 / 收藏夹 / 最近访问), `text_add_to_favorites` 值改为 "添加收藏"; 二级页: `text_explorer_shortcut_usage` (使用说明正文), `text_explorer_pin` / `_unpin` / `_remove`, `text_explorer_undo`, `text_explorer_click_action` + 三个候选 + `summary_...`, `text_explorer_click_action_ask_title` / `_dont_ask_again`, `text_explorer_recent_records_directories` + `summary_...`, `text_explorer_path_copied`.
- P7 字符串 (实际, explorer-p7): 新增 14 条 x 11 语言: `text_explorer_menu_more` ("更多"), `text_explorer_customize_menu` ("自定义菜单项") + `summary_explorer_customize_menu`, `text_explorer_menu_customization_usage` (子页使用说明), `text_explorer_menu_new_group` / `_group_name` / `_delete_group_confirm` (带 `%1$s`) / `_use_default_confirm`, `text_explorer_menu_first_level` ("一级菜单", 移动目标), `text_explorer_menu_preset_group` / `_user_group`, `text_explorer_menu_source` ("来自 %1$s"), `text_explorer_menu_show_in_menu` (开关的无障碍说明), `text_explorer_menu_too_deep`; 不翻译: `text_autojs4` ("AutoJs4"), `key_explorer_menu_customization_settings`; 删除 `text_install_autojs4_runtime` x 11; 特权编辑备份对话框三点菜单沿用 `text_refresh` / `text_privileged_backup_policy` / `text_privileged_backup_cleanup`.
- changelog v6.8.1 草稿: feature 文件管理器收藏夹与最近访问改为二级页 (排序, 置顶, 移除, 点击行为可设置); feature 文件菜单可自定义 (排序, 显隐, 分组), 插件动作按插件归入一级菜单; improvement 路径菜单按钮改为两排并精简文案; improvement 路径菜单在打开对话框或设置页后保持展开状态; improvement 顶部路径栏长按复制路径; improvement 文件菜单精简, 版本历史 / 发送 / 用其他应用打开 收入 "更多"; improvement 特权编辑备份对话框整理.
- P7 changelog v6.8.1 (实际, 10 语言): feature "自定义菜单项" 页面 (顺序, 显示与分组; 入口两处); feature 文件 / 目录菜单为每个插件增加一级菜单; improvement 文件 / 目录菜单精简, "版本历史", "发送" 与 "用其他应用打开" 移入末尾的 "更多" 子菜单, 未安装 AutoJs4 Runtime 时不显示 AutoJs4 项并去掉 "安装 AutoJs4 Runtime"; improvement 特权编辑备份对话框的操作移到标题栏更多菜单, 正文边距, 字号与行距与其他对话框一致.
