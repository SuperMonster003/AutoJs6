# multi-column: 多栏显示 (列数上限, 平铺 / 分栏 / 分栏 + 平铺, 双指缩放) 与四处界面细节

- 立项: 2026-11-22, 基线 `master@aea64a222` (`VERSION_NAME=6.8.1`, `VERSION_BUILD=6642`), 全部进 6.8.1, 宿主只本地提交.
- 看板: `D:/idea-projects/.claude/boards/multi-column.md`; 笔记目录 `D:/idea-projects/.claude/boards/notes/multi-column/` (`brief.md` 是需求原话与选择题结果, `research-01` 至 `research-04` 是调研笔记, `batch-N-cards.md` 是卡片草稿).
- 前序: 文件管理器的多列与列数选项见 `docs/explorer/ROADMAP.md` (D7, D13, T10, T17, 附录 B Q13 - Q19), 插件中心的多列见 `docs/plugin-center/ROADMAP.md` (D19, D25, T26 - T29, 第 9 节 Q200 - Q216). 本文件与它们冲突时以本文件为准 (冲突点在 2.1 列出).
- 路径缩写: `M/` = `app/src/main/java/org/autojs/autojs/`, `A/` = `app/src/app/java/org/autojs/autojs/`, `MR/` = `app/src/main/res/`, `AR/` = `app/src/app/res/`. inrt-slim 在途的搬迁 (P6.14 - P6.16) 可能改变路径, 动手前先 Glob.

## 1. 目标与范围

1. 列数上限不再固定为 4, 按设备屏幕计算, 列数对话框两排都显示到两个方向上限的较大者, 本方向不可用的值灰显.
2. 新增显示模式: 平铺 (现有), 分栏 (每一栏是独立的单列列表), 分栏 + 平铺 (每一栏内部再平铺). 文件管理器主界面文件页与插件中心 (独立页与主页 "插件" 标签) 各存一份设置, 默认平铺. 文件管理器的各栏可以显示不同的文件夹并互相复制 / 移动文件; 插件中心的各栏有各自的分类, 筛选, 排序与搜索.
3. 双指缩放调整列数, 缩放时底部出现浮动条: 显示并可调节当前档位 (自动, 1, 2, ... 上限), 可切换显示模式, 几秒后自动消失.
4. 末行分割线: 没有排满的一行里, 最后一个单元格的末端一侧也画竖线 (P0.2 已完成).
5. 四处界面细节: 文件管理器 "添加收藏" 按钮与 Fab 菜单项; 收藏夹 "每次询问" 对话框的复选框, 文件菜单里插件子菜单的标题跟随主题色; 日志页长按进入多选后顶栏的背景与前景, 以及其下的蓝色窄条.

不在范围: 文件选择对话框, 悬浮窗脚本列表, Tasker / 桌面小部件的脚本选择 (保持自动列数, 不分栏, 无手势; 只受新上限下 "自动" 算法的影响, 见 T2); 插件安装向导只跟随 "列数" 与新上限, 不分栏, 不接手势; 跨栏拖拽 (维护者未选); 卡片网格等行样式的变化 (属 ui-theme).

## 2. 固定决策 (维护者 2026-11-22 两轮选择题, 不再重新讨论; 原题与未选项见 brief.md 第 3 节)

- D1 列数上限: 上限 = floor(显示屏该方向的宽度 dp / 每列下限), 每列下限文件 90dp, 插件 180dp. 竖屏得 m, 横屏得 n, 对话框两排都显示 "自动" 与 1 到 max(m, n), 超出本方向上限的值灰显, 不可点击, 但仍显示. 存储上限 16. 实际列表比屏幕窄时 (分屏, 自由窗口, 分栏) 按列表自身宽度再收紧.
- D2 显示模式三选一: 平铺 / 分栏 / 分栏 + 平铺 (非推荐项, 不要建议改成二选一). "分栏" 固定每栏单列; "分栏 + 平铺" 才读 "每栏列数". "列数" (平铺用), "分栏数", "每栏列数" 三组数字各分竖屏与横屏保存, 切换模式互不影响. 名称暂定 "平铺" 与 "分栏".
- D3 插件中心的分栏: 各栏完全独立 (非推荐项, 不要建议改成共用筛选): 每栏有自己的分类, 筛选, 排序与搜索, 工具栏的搜索 / 筛选 / 排序作用于 "活动栏" (最后点按的一栏, 有高亮).
- D4 文件管理器的跨栏操作: 分栏时多选工具栏与文件 / 目录菜单增加 "复制到另一栏" 与 "移动到另一栏"; 两栏时直接做到对侧的当前目录, 三栏及以上先列出各栏的当前目录供选择; 冲突确认, 进度, 中止, 版本历史迁移沿用现有实现; 目标栏处于压缩包或受限状态时动作不可用. 现有 "复制到" / "移动到" (目录选择框) 保留. 不做拖拽.
- D5 "添加收藏": 路径菜单第二排 "收藏夹" 之前加按钮 (第二排变为 复制路径 / 设为工作目录 / 添加收藏 / 收藏夹 / 最近访问, 与第一排 5 个按钮逐个对齐), 收藏当前目录, 已收藏时显示为 "取消收藏"; Fab 菜单在 "文件夹" 下方 (更靠近 Fab) 加 "添加收藏" 项.
- D6 双指缩放与浮动条按第 1 节第 3 条; 档位上限同 D1.
- D7 实施: 新主题 multi-column, 实现全部走卡片 (子会话 claude-opus-5-5), 立项会话只提交末行分割线.

### 2.1 与前序路线图的冲突点 (以本文件为准)

- explorer D13 / Q14 (手动 1 - 4, 自动最多 4) 与 Q16 (a) (手动列数原样生效, 不设最小列宽): 改为 D1 的上限与按列表宽度收紧; 手机竖屏 (>= 360dp) 的 1 - 4 列仍全部可用.
- plugin-center D19 / T26 (最多 4 列) 与 Q92 未采纳的 "固定列数按每列至少 240dp 收敛": 改为 D1, 插件列表每列至少 180dp (手机竖屏只剩 1 - 2 列可用).
- plugin-center T27 / T45 的列间线规则 "同一网格行里后面还有单元格时才画": 改为 "没有排到最后一列就画" (P0.2).
- 不变的: 600dp 才自动分列, 自动时文件每 300dp 一列 (explorer T10), 插件每 320dp 一列 (plugin-center Q50 A); 列表宽大于高为横屏 (explorer Q15 (a)); 多列时细线缩进 (plugin-center Q202 B); 向导分组标题占满整行 (D25).

## 3. 派生技术决策 (立项会话拟定, 可推翻; 推翻要在附录 A 登记并说明理由)

- T1 上限的宽度来源: 视图所在显示屏的真实尺寸 (不扣系统栏), 短边为竖屏宽, 长边为横屏宽, 换算为 dp. `ColumnPolicy` 增加每列下限 `columnFloorWidthDp`, `maxColumns(widthDp) = floor(widthDp / columnFloorWidthDp).coerceIn(1, STORED_MAX)` (`STORED_MAX = 16`), 以及两个方向的上限 `Limits(portrait, landscape)`.
- T2 生效列数: 固定值 = min(设置, maxColumns(列表自身宽度)), 至少 1; 自动 = 列表宽度 >= 600dp 时 floor(宽 / 每列宽度), 不再封顶 4 (自然不超过上限). 其他宿主 (文件选择框等) 的自动列数因此在 1500dp 以上的列表里可以超过 4. 存储值超过本机上限 (例如从平板导入的设置) 时不改写存储, 布局与对话框都按收紧后的值.
- T3 存储: 列数仍是枚举候选键, 候选项补到 16 (`key_explorer_columns_5` 至 `_16`, 不翻译); 选项的无障碍文字改用一条 plurals ("%d 列"), 删除 `entry_explorer_columns_1..4` 与数组 `values_explorer_columns` 的对应项. 新键 (每个界面一组, 文件管理器在 `ExplorerKeys`, 插件中心在 `PluginCenterKeys`): 显示模式 (枚举 tiled / split / split_tiled, 默认 tiled), 分栏数竖 / 横 (1 至 16, 默认 2), 每栏列数竖 / 横 (自动或 1 至 16, 默认 "自动"; 附录 A Q5 已决 (b), 非推荐项). 全部按 research-01 第 9 条登记 (classification.json, inventory, defaults, 两个注册表测试).
- T4 对话框: 一个对话框容纳显示模式与三组数字 (布局见 brief.md 第一轮第 2 题所选预览); 每组选项换行排布, 保持单选语义与 `tag = 值` (现有设备测试靠它定位); 灰显项 `isEnabled = false`; 选中的是收紧后的生效值; 与当前模式无关的组折叠或灰显 (平铺只用 "列数", 分栏只用 "分栏数", 分栏 + 平铺用 "分栏数" 与 "每栏列数"); "使用默认值" 恢复模式与三组数字. 界面尚不支持分栏时 (P4 / P5 落地前) 对话框与浮动条不显示分栏的两个模式 (由调用方的 `supportsSplit` 之类的参数控制), 避免出现选了没反应的选项.
- T5 分栏数上限: 每栏下限宽度文件 180dp, 插件 180dp, 上限 = floor(显示屏该方向宽度 / 每栏下限) (XQ-AT72 竖 2 / 横 5, 小米平板 竖 4 / 横 7); 实际按容器宽度收紧. 每栏列数上限 = floor(栏宽 / 每列下限).
- T6 横竖由容器判定: 分栏时 "横屏" 取整个列表区域 (所有栏合起来) 的宽大于高, 再下发给各栏; 各栏只用自己的宽度做收紧. 否则横屏的半宽栏会被判成竖屏.
- T7 入口改名: 现有 "列数" 入口 (文件管理器路径菜单行与设置项, 插件中心菜单项, 主页插件标签 Fab "更多" 里的项, 插件中心设置项) 改名 "多栏显示", 打开 T4 的对话框. 副标题: 平铺沿用 "自动 (竖 2, 横 3)" / "竖 2, 横 4"; 分栏为 "分栏: 竖 2, 横 2"; 分栏 + 平铺为 "分栏 + 平铺: 竖 2 x 1, 横 2 x 2" (分栏数 x 每栏列数, 生效值). 名称按附录 A Q4 已决 (a): 入口 "多栏显示", 模式 "平铺" / "分栏" / "分栏 + 平铺", 英文 Multi-column, Tiled / Split / Split + tiled.
- T8 双指缩放: 张开 (放大) 减少一档, 捏合 (缩小) 增加一档, 跨过比例阈值才变一档, 手势中实时重排并以手势焦点下的条目为锚保持位置; 从 "自动" 出发时以当前实际列数为基准, 变化后成为固定值 (回到 "自动" 经滑块或对话框); 写入设置在手势结束或滑块松手时, 写当前方向的那一项. 调的是当前模式的数字: 平铺调 "列数", 分栏 + 平铺调 "每栏列数", 分栏调 "分栏数" (附录 A Q1 已决 (a)). 双指按下后禁止父视图拦截 (ViewPager, 下拉刷新). 只在读取列数设置的界面生效.
- T9 浮动条: 共用组件, 贴在列表区域底部 (导航栏之上; 主页上位于 Fab 之上; 多选工具栏显示时位于其上), 内容为显示模式的三段切换, 分档滑块 (0 = 自动, 1 至本方向上限; 带当前值文字, 如 "自动 (3)", "3 列"), 以及打开对话框的按钮. 3 秒无操作自动消失, 触摸时重新计时, 无障碍服务开启时用系统建议的超时. 滑块用现有的主题色 SeekBar 或自绘分档条, 不引入 Material Slider (AppTheme 是 AppCompat 主题). RTL 镜像.
- T10 插件中心的栏: 把 `PluginCenterFragment` 里与 "一份列表" 绑定的状态 (列表视图, 适配器, 预加载, 分类 chip 行, 空状态, 搜索词, 筛选, 排序, 滚动位置) 抽成 "栏" 对象, 平铺 = 只有一栏. 活动栏 = 最后触摸的栏, 栏顶以主题色细条高亮. 分类 chip 行在各栏内. 第 1 栏的筛选 / 排序沿用现有键 (平铺也用它), 第 2 栏起存在同一命名存储里带栏号的键 (界面状态, 不进设置导出). "全部更新" 横幅, 暂缓说明, 下拉刷新与多选工具栏全页共用; 选择集合全页共用 (同一插件在两栏都显示为已选). 独立页与主页标签共用设置 (plugin-center D19).
- T11 文件管理器的栏: `ExplorerFragment` 改为持有栏容器, 每栏一个 `ExplorerView`, 栏间细分隔线. 第 1 栏的实例始终保留且不脱离窗口 (detach 会清空它的内部状态, research-02 第 3 条), 增加栏时新建实例 (初始目录 = 活动栏的当前目录), 减少时移除末尾的栏 (先退出它的多选与压缩包). 活动栏 = 最后触摸的栏, 路径行以主题色高亮; Fab 的各项, 工具栏搜索与返回键作用于活动栏. 状态持久化按栏加键 (第 1 栏沿用现有 4 个键), 保存, 恢复与清除一并处理. 冷启动 (进程重新启动, 不是跨 Activity 重建) 后第 2 栏起的目录由设置项决定 (附录 A Q2 已决, 维护者自定义, 非推荐项): 设置 > 文件管理器 增加一项, 三选一 "工作目录" (默认) / "上次的目录" / "自定义目录"; 选 "自定义目录" 时第 2, 3, ... 栏各设一个目录 (按栏号展开, 栏数上限内每栏一项), 没填或目录不可用的栏回落到工作目录; 第 1 栏照旧回工作目录; 跨 Activity 重建仍保留各栏的目录. 新键按 research-01 第 9 条登记 (见 P5.4). 隐藏文件, 扩展名, 排序等全局设置的变化刷新所有栏. 中断操作对话框整页只弹一次.
- T12 分栏时的多选: 同一时间只有一栏处于多选 (另一栏进入多选时先清除原栏的选择); 多选工具栏占整页宽度 (不随栏宽), 导航栏颜色的修改与恢复只发生一次. 主按钮为 "复制到另一栏", "移动到另一栏", "删除", 原 "复制到" / "移动到" 进 "更多" (附录 A Q3 已决 (a)).
- T13 跨栏操作的实现: 从 `ScriptOperations` 的 `prepareCopyMovePlans` / `executeCopyMovePlans` 抽出不弹选择框的入口 (给定目标目录); 源或目标在特权访问 (Root / Shizuku) 下时走 `PrivilegedExplorerOperationsController` 的执行路径; 目标栏的目录操作受限 (压缩包内, 加载失败, 导航中, 只读的样例目录) 时动作不可用并说明原因. 菜单项紧跟 "复制到" / "移动到", 只在分栏且栏数 >= 2 时出现, 并进入 `ExplorerMenuLayout` 的名单 (自定义菜单项设置页可排序与隐藏). 顺带让解压完成后发目录变化事件, 使另一栏刷新.
- T14 四处细节的做法见 research-04; 颜色一律在代码里取主题色并相对所在背景保证对比度 (写死的 `colorAccent` 是这几处蓝色的共同来源).
- T15 changelog (v6.8.1 尚未发布): 把现有三条多列条目 (research-01 第 12 条) 改写为最终行为, 分栏, 双指缩放, 添加收藏各按 `AGENTS.md` 的规范成条; 三处主题色与日志页顶栏先用 `git log` 确认受影响的界面是否已随 6.8.0 发布, 已发布的写 fix 条目, 6.8.1 开发期间才出现的不单列.
- T16 (mc-limits, P1.3 设备测试): 列数对话框里点按已选中的 (收紧后的) 数字即写入该数字, 一次点按只写一次. 起因: 存储值超出本方向上限时选中的是收紧后的生效值 (例如手机竖屏存储 4, 选中 "2"), 单选组对已选中项不再发出选中变化, 点它原本什么也不写, 用户无法把存储值改成看到的数字. 做法: 每个选项另加点按回调, 已选中时写入; `onPick` 只在新值与存储值不同时写入并通知, 所以选中变化与点按回调不会重复写入. 可推翻.
- T17 (mc-limits, P1.4 设备脚本): 横屏时列数对话框打开即滚动到横屏一组 (连同标题). 起因: 手机横屏 (418dp 高) 时对话框比屏幕高, 当前生效的横屏一组排在竖屏一组之后, 落在可见区域以下, 要滚动才看得到 (`device_columns_check.py` 在 XQ-AT72 尺寸横屏时因此读不到横屏一组). 做法: 横屏时 (`screenWidthDp > screenHeightDp`, 分屏按窗口形状) 在内容每次以新宽度布局后把横屏一组的标题到末尾请求到可见区域 (对话框显示后才限宽, 会重新布局); 用户自己的滚动不引起布局, 保持不变. 放不下时 (例如 360 x 640dp 横屏, 对话框可用的高度低于标题加这一组) 标题在顶端, 这一组占满余下的高度. 竖屏一组仍在前面, 竖屏打开时不滚动. 可推翻.
- T18 (mc-mode-scale, P2.1): 不支持分栏的界面 (`supportsSplit = false`, 即 P4 / P5 落地前的两个界面) 把存储的 "分栏" / "分栏 + 平铺" 按平铺布局, 副标题也按平铺写, 但不改写存储. 起因: 这样的存储值可能来自将来的版本或从其他设备导入的设置, 改写会丢掉用户的选择; 界面支持分栏后它自动生效. 可推翻.
- T19 (mc-mode-scale, P2.2): 对话框隐藏 (而不是灰显) 当前模式不读取的组, 连同标题 (T4 允许 "折叠或灰显"); 可用的模式只有一个时不显示模式行, 浮动条同样不显示模式的三段切换. 各组以方向为先排列: 先竖屏各组, 再横屏各组, 方向内按 "列数" / "分栏数", "每栏列数" 的顺序, 使 T17 的横屏滚动一次到位. 起因: 灰显的组让对话框在手机横屏时更长, 而 P2 阶段两个界面都只有平铺, 只有一项的单选行没有意义. 可推翻.
- T20 (mc-mode-scale, P2.2): "分栏 + 平铺" 下 "每栏列数" 的按钮显示到与 "列数" 相同的数字 (本方向的列数上限), 超过当前分栏数下一栏能容纳的列数的灰显, 改变 "分栏数" 时灰显与选中项即时刷新, 存储值保留 (显示为收紧后的值); 一栏的宽度扣除栏间分隔线 (`MultiColumnPolicy.paneWidthDp` 的 `dividerWidthDp`). 起因: 按钮数随分栏数变化会让选项行跳动; 灰显与 "列数" 超出上限时的处理一致 (T4). 可推翻.
- T21 (mc-mode-scale, P3.1): 浮动条滑块与双指缩放的上限是列表在当前宽度下的生效上限 (本方向 "列数" 能排下的最大值, 分栏时为能放下的栏数), 不是 16; 存储值超过上限时滑块停在上限, 存储值不变 (同 T4 的收紧). 起因: 滑块拖到排不下的档位不会有任何变化, 与对话框里灰显的数字一致. 可推翻.
- T22 (mc-mode-scale, P3.1): 只在手势结束或滑块松手时写入设置, 中间各档只改变排列; 手势结束时回到出发值 (例如从 "自动 (3)" 出发又回到 3) 不写入, 存储仍是 "自动". 键盘与 TalkBack 调节滑块 (没有松手) 每一档立即写入. 起因: 避免缩放一下又放回去就把 "自动" 变成固定值. 可推翻.
- T23 (mc-mode-scale, P3.1): 浮动条的超时在 API 29 及以上一律经 `AccessibilityManager.getRecommendedTimeoutMillis` 取值 (系统设置 "操作执行时长" 未改时就是 3 秒), 不判断是否开着无障碍服务, 且不低于 3 秒; API 29 以下固定 3 秒. 起因: 该设置本身就是给需要更长时间的用户的, 不依赖服务; 细化 T9 的 "无障碍时用系统超时". 可推翻.
- T24 (mc-mode-scale, P3.1): 第二根手指按下 (且列表不为空, 没有在刷新) 时手势即接管: 各行收到取消 (不再触发点按与长按), 滚动停止, 每一层父视图都被请求不拦截, 其中的 `SwipeRefreshLayout` 在手势结束前停用 (它的目标视图不支持嵌套滚动时会忽略这个请求且不向上传递, 文件管理器正是如此); 缩放后剩下的那根手指在抬起前不滚动列表. 双击后拖动的单指缩放 (quick scale) 关闭. 起因: 细化 T8 的 "禁止父视图拦截". 可推翻.
- T25 (mc-mode-scale, P3.1): 浮动条只因双指缩放出现 (滚动, 打开页面, 修改设置都不显示), 显示期间对话框或别处修改了设置时随之刷新; 缩放期间暂停计时, 手指抬起后重新计时. 浮动条宽度至多 480dp 并居中 (平板上仍是一条浮动条). 起因: 细化 T9 与第 1 节第 3 条. 可推翻.
- T26 (mc-mode-scale, P3.2): 浮动条只避让在其宽度范围内 (居中, 至多 480dp) 伸到它下方的 Fab 与多选工具栏, 不与它水平重叠的不算; 障碍按静止位置计算 (窗口内位置减去平移量), 所以因滚动移出的 Fab 与正在滑入的工具栏都按它们最终停留的位置避让, 浮动条不随动画跳动; 多选工具栏出现或隐藏后的下一次布局时重新定位. 避让距离不超过列表区域高度的一半. 起因: 细化 T9 "Fab 之上, 多选工具栏出现时在其之上"; 宽屏上 Fab 在浮动条右侧之外时浮动条不必抬高. 可推翻.
- T27 (mc-mode-scale, P3.2): 插件中心的 "暂缓的插件" 页 (plugin-center P23.2, 行不能安装, 没有选择) 不接双指缩放与浮动条, 仍按 "列数" 设置排列; 插件安装向导使用自己的适配器, 同样不接. 起因: 该页是从菜单打开的说明性列表, 第 2 节的接入范围只有文件页与插件中心的主列表. 可推翻.
- T28 (mc-explorer-panes, P5.1): 工具栏搜索作用于活动栏: 搜索词只筛选提交时的活动栏, 换到另一栏再搜索时先清除原栏的筛选 (同一时间只有一栏被筛选); 收起搜索清除被筛选的那一栏, 不论此时哪栏活动; 被筛选的栏被移除时一并忘掉. 起因: T11 只写了 "搜索作用于活动栏", 没说换栏后原栏的筛选怎么办; 两栏各留一个看不见的筛选会让人以为文件丢了. 可推翻.
- T29 (mc-explorer-panes, P5.1): 会话中途增加的栏的初始目录 = 活动栏的当前目录 (T11), 细化: 活动栏在压缩包里时取压缩包所在的目录, 在特权访问 (Root / Shizuku) 目录时取工作目录. 起因: 压缩包与特权目录的浏览状态 (协调器, 授权) 绑在打开它的那一栏, 新栏照搬会两栏共用一份. 可推翻.
- T30 (mc-explorer-panes, P5.2): 栏数变化时的增删规则. 因页面变窄 (旋转, 分屏, 窗口尺寸变化) 而移除的栏保留目录, 历史与滚动位置, 变宽后回到原处; 因设置 (对话框, 双指缩放, 浮动条) 而移除的栏连同其后各栏一起丢弃状态, 设置在两个方向都不再需要的栏的状态也一并丢弃. 新增的栏: 有保存的状态就恢复; 否则页面首次排版 (冷启动) 时按冷启动规则 (P5.4), 页面显示期间增加时打开活动栏的目录 (T29). 起因: T11 只写了 "新增的栏打开活动栏的目录", 没区分旋转这类临时变窄与用户主动减少栏数; 旋转一下就丢掉第 2 栏的目录不合理, 而设置减掉的栏几天后又带着旧目录回来同样意外. 可推翻.
- T31 (mc-explorer-panes, P5.2): 多栏时多选工具栏放在页面层 (Fragment 根布局), 横跨整页, 位于各栏之上, 浮动条之下; 其他栏的列表底部留出工具栏的高度. 返回键先结束任一栏的多选; 多选从一栏换到另一栏时导航栏不恢复颜色, 没有栏在多选时才恢复. 只有一栏 (含平铺) 时工具栏与以前一样在所在栏的底部. 起因: 细化 T12 "工具栏横跨整页宽度"; 工具栏挂在栏里时只有栏宽, 挂在页面层才能整页宽. 可推翻.
- T32 (mc-explorer-panes, P5.2): 活动栏标记只在多栏时显示: 路径行加 12% 的主题色底色与底部 2dp 的主题色线, 线的颜色按与窗口背景对比度不低于 3.0 调整. 起因: 第 2 节 "活动栏高亮" 没说高亮什么, 路径行是每栏都有且最醒目的位置; 只改底色在浅色主题色下看不清. 可推翻.
- T33 (mc-explorer-panes, P5.2): 栏间分隔线不占宽度, 画在两栏交界处: 栏数 = floor(宽度 / 180dp) (T5), 每栏宽度 = 宽度 / 栏数; 取代 T20 中 "一栏的宽度扣除栏间分隔线" 一句 (`MultiColumnPolicy` 的 `dividerWidthDp` 参数保留, 默认 0, 容器与对话框都不再传). 起因: 扣除 1dp 分隔线后, 常见的 360dp 宽手机只能放下 1 栏, 与对话框给出的上限 2 不符. 可推翻.
- T34 (mc-explorer-panes, P5.4): "上次的目录" 的记录: 第 2 栏起各栏每次成功加载目录时记下该栏的目录 (状态键 `ExplorerView.explorer_pane_last_directories`, 归 `other`, 不随文件管理器分类导出); 在特权访问 (Root / Shizuku) 目录或目录访问授权页时不记, 在压缩包里时记压缩包所在的目录; 冷启动清除各栏状态时不清除它. 起因: 附录 A Q2 只写了 "上次的目录", 没说何时记, 记什么; 特权目录在冷启动后还没有授权, 打开会失败. 可推翻.
- T35 (mc-explorer-panes, P5.4): 自定义目录的行数 = 显示屏任一方向能容纳的最多栏数 - 1, 至少 1 行, 且不少于已存的目录数; 每行点按打开目录选择器, 行尾按钮清除该行, 没有设定的行显示 "未设置 (工作目录)". 起因: Q2 写了 "按栏号展开", 没说展开到第几栏; 按本机能显示的栏数展开不会多出永远用不到的行, 导入或换到更窄的设备时已存的目录也不丢. 可推翻.
- T36 (mc-explorer-panes, P5.4): 自定义目录的存储方式同工作目录: 存储根目录之下记相对路径 (根目录本身记为 "/", 以免与 "没有设定" 的 "" 混淆), 根目录之外记 `file://` URI; 第 i 项属于第 i + 2 栏, 末尾的空项不存. 起因: 与工作目录一致, 导入到存储根目录不同的设备后仍指向同一位置. 可推翻.
- T37 (mc-explorer-panes, P5.4): "冷启动" 指页面没有保存状态的启动: 结束进程后重新打开, 以及按返回键退出后重新打开都算; 跨 Activity 重建 (旋转, 改语言, 改主题) 与栏数变化 (T30) 不受设置影响. 起因: Q2 只写了冷启动; 按返回键退出后 Activity 已销毁, 各栏状态自 P5.1 起随之清除, 与结束进程无法区分. 可推翻.
- T38 (mc-explorer-panes, P5.4): 设置对话框点 "确定" 时才写入选项与自定义目录, "取消" 不改变任何设置; 菜单 "使用默认值" 选回 "工作目录" 并清空自定义目录, 同样在 "确定" 后写入. 起因: 一个对话框里有选项与多个目录, 逐项立即写入时取消无法还原. 可推翻.
- T40 (mc-pc-panes, P4.2): 插件中心的 "暂缓的插件" 页与插件安装向导在任何显示模式下都只有一个列表, 按 "列数" 设置排列, 不分栏; 存储的模式不改写. 起因: 这两处没有分类, 筛选, 排序与搜索, 分栏没有可以各自独立的内容 (同 T27 的接入范围). 可推翻.
- T41 (mc-pc-panes, P4.2): 操作后保留行位置 (用户在某行上安装, 启用, 更新, 打开详情等之后, 该行在重新排序时留在原处) 对所有栏生效: 在任一栏里对某个插件操作, 每一栏都把这个插件留在各自当前显示的位置; 下拉刷新时各栏一起清除, 某栏的筛选改变时只清除该栏. 起因: 同一插件常同时出现在几栏, 只在操作所在的栏保留, 另一栏里的同一行会跳走. 可推翻.
- T42 (mc-pc-panes, P4.2): 横竖由页面判定 (T6 的落实): 页面按整个列表区域的宽高决定各网格读取竖屏还是横屏的设置, 下发给每一栏的网格; 双指缩放与浮动条滑块的预览值同样由页面下发 (与文件页 `ExplorerPanes.columnSetting` 的做法相同). 起因: 各栏自己判断时, 横屏的半宽栏会被判成竖屏. 可推翻.
- T43 (mc-pc-panes, P4.2): 栏数变化时的增删规则, 与文件页 T30 相同. 因页面变窄 (旋转, 分屏, 窗口尺寸变化) 而离开的栏保留全部内容 (分类, 搜索词, 滚动位置; 排序与筛选本就按栏存储), 变宽后原样回来; 因设置 (对话框, 双指缩放, 浮动条) 而离开的栏只保留已存储的排序与筛选, 搜索词, 滚动位置与分类连同其后各栏的一并丢弃, 设置再增加栏时回来的栏从没有搜索词, 列表顶部与 "全部" 分类开始. 起因: 尺寸变化不是用户要减少栏, 回来时应当和离开前一样; 用设置减少栏是有意的, 排序与筛选是用户有意做的并已按栏存储, 搜索词与滚动是临时的. 可推翻.
- T44 (mc-pc-panes, P4.2): 工具栏搜索: 输入只筛选活动栏; 收起搜索框清除所有栏的搜索词; 设置新增的栏不带搜索词 (T43). 起因: D3 让各栏各有搜索词, 收起搜索框是结束搜索的明确动作, 只清活动栏会让其他栏留着搜索框收起后看不见的筛选. 与文件页 T28 (同一时间只有一栏被筛选) 不同, 是因为插件中心各栏的搜索词是各自独立的状态 (D3). 可推翻.
- T45 (mc-pc-panes, P4.2): 搜索框显示活动栏的搜索词: 换到另一栏时, 展开着的搜索框改为显示该栏的搜索词 (没有则为空), 只改显示, 不触发搜索 (`SearchViewItem.showQuerySilently`). 起因: 工具栏作用于活动栏 (D3), 搜索框应当显示搜索所作用的内容. 可推翻.
- T46 (mc-pc-panes, P4.2): 第 1 栏起的排序与筛选存于与第 0 栏相同的命名存储里的两个 JSON 数组键 (`key_$_plugin_center_pane_sorts`, `key_$_plugin_center_pane_filters`, 第 n 个元素是第 n + 1 栏, 排序按页面 "ALL" / "OFFICIAL" / "THIRD_PARTY" 分开), 归为页面状态, 不随 plugin_center 分类导出; 已存储的排序或筛选在别处改变时 (插件中心的其他页面, 恢复备份) 每栏重新读取自己的设置. 起因: T10 要求第 2 栏起按栏号存放在同一存储; 用两个数组键而不是每栏一组键, 键的数量不随栏数上限 (T5) 变化. 可推翻.
- T47 (mc-pc-panes, P4.2): 活动栏的主题色细条只在排出两栏及以上时显示; 页面重建 (旋转, 进程重建) 后活动栏与各栏的搜索词, 滚动位置, 分类都保留. 起因: 一栏时不存在 "哪一栏" 的问题, 细条只会多占一行像素; 重建后状态保留是 P4.2 的验收项. 可推翻.
- T48 (mc-pc-panes, P4.2): 每栏自己恢复滚动位置 (包括第 0 栏): 行是逐帧加入的, 在最近显示过的行全部进入列表后滚动到保存的位置; 用户拖动, 新的搜索词, 排序, 筛选或分类结束恢复; 索引加载后列表短于保存的位置时停在最后一行. 起因: 列表适配器没有设置恢复策略, 第 1 栏起的列表又是容器在运行时新建的, 不能靠系统的视图状态保存. 可推翻.
- T49 (mc-pc-panes, P4.2): 多选在各栏共用: 选择集合属于页面, 可选的插件是各栏渲染结果的并集 (按栏序去重), 在任一栏点选或长按都改同一个集合, 所有栏同步显示; 多选工具栏占整页宽度, 各栏的列表都避开它与导航栏, 长按后所有栏的列表停止滚动直到抬起手指, 多选期间所有栏停用下拉刷新. 起因: 卡片要求多选共用; 与文件页 T12 (同一时间只有一栏多选) 不同, 是因为插件中心的批量操作对象是插件, 不属于某一栏. 可推翻.

## 4. 红线 (所有阶段)

1. 共用宿主工作区: 只提交自己的文件 (`git commit --only -- <路径>`), 不推送, 不切分支, 不 stash; 没编译过的新文件不留在工作区; 共享文件有他人未提交改动时只暂存自己的 hunk.
2. 构建一律经 `D:/idea-projects/.claude/tools/build_gate.sh` 并在后台运行; 模拟器用 `D:/idea-projects/.claude/tools/avd.sh` 启动, 自己启动的不再使用时立即关闭.
3. 源集: 新类放在使用它的代码所在的源集 (被 `src/main` 的插件中心代码用到的共用组件留在 `src/main`, 只被宿主界面用到的放 `src/app`), 字符串与资源同理; 改动后运行宿主 `AGENTS.md` "源集布局" 一节的门禁 (`inrt_move_list.py --gate`, `inrt_res_owner.py --gate`, `inrt_string_owner.py --check`). 打包应用不因本主题增重.
4. 多语言一次写全: 字符串 11 个 values 目录, changelog 10 种语言, 全部 ASCII 标点; 不留给维护者.
5. 设置键的增改同步登记 (T3), `tools/settings/inventory.py --check` 与两个注册表测试通过.
6. 其他宿主 (文件选择框, 悬浮窗脚本列表, Tasker / 小部件脚本选择) 与插件安装向导的行为除 T2 外不变.
7. RTL (阿拉伯语): 栏的顺序, 列间线, 浮动条都镜像; TalkBack: 灰显项, 滑块, 模式切换可读可操作.
8. 界面核对写成设备测试或脚本并先跑通; 交给维护者的手测清单只留观感, 手势手感, 厂商系统行为与主观体验, 每份约 30 分钟 (约 15 项) 以内. 真机上覆盖安装宿主之前先问维护者.

## 5. 阶段任务

每条的共同验收: 相关单元测试与设备测试通过并写进证据 (`docs/multi-column/evidence/`); 涉及文案的条目 11 / 10 种语言写全并通过仓库的翻译与标点检查; 本文件对应条目勾选并写明提交 hash.

### P0 立项 (立项会话, 2026-11-22)

- [x] P0.1 需求细化 (7 道选择题), 调研笔记 research-01 至 04, 本路线图与看板.
- [x] P0.2 末行分割线: `ColumnGridDividers` 对没有排到最后一列的单元格都画末端竖线 (含 RTL), 设备测试 `PluginCenterRowPolishDeviceTest#theLastCellOfARowThatIsNotFullHasTheLineAtItsEnd` (AVD API 30 通过; 同类的 `theLinesOfColumnsStopShortOfTheCellEdges` 这次只编译未重跑, 由 P1 的回归覆盖). 提交 `ad27ff790`.

### P1 列数上限 (卡 mc-limits; 设备: 手机 XQ-AT72 或等效 AVD, 平板 968e9f18)

- [x] P1.1 `ColumnPolicy`: 每列下限, `maxColumns`, 两个方向的上限, 固定值按列表宽度收紧, 自动不再封顶 4 (T1, T2); `ExplorerColumnPolicy` (90dp, `spanCount` 不再 `coerceIn(1, 4)`) 与 `PluginCenterColumns` (180dp, `expectedColumns`) 跟进. 验收: `ColumnPolicyTest`, `ExplorerColumnPolicyTest`, `PluginCenterColumnsTest` 按新规则改写并覆盖 research-01 表中三台设备的 m / n, 分屏收紧, 越界存储值. 完成 (2026-11-26, mc-limits): 单测 58 / 58. 提交 `db4e94ee0`.
- [x] P1.2 设置键: 候选键补到 16 并登记 (T3). 验收: 注册表测试与 `inventory.py --check` 通过; 已存的 "自动" 与 1 - 4 读出不变. 完成 (2026-11-26, mc-limits). 提交 `ae82f4418`.
- [x] P1.3 `ColumnsDialog`: 两排显示到 max(m, n), 换行排布, 超出本方向上限的灰显不可点, 选中收紧后的生效值, plurals 文案 (T3, T4 中与列数有关的部分). 验收: 设备测试在手机尺寸 (418 x 975dp) 上两排各有 "自动" 与 1 - 10, 竖屏排 5 - 10 灰显且点击无效, 横屏排全部可点; 平板尺寸上到 15 (文件) / 7 (插件); 对话框在 360dp 宽的屏幕上不横向溢出; 阿拉伯语镜像. 完成 (2026-11-26, mc-limits): 新增 `WrappingRadioGroup` 与 `ColumnsDialogDeviceTest`, 派生 T16 (点按选中的收紧值即写入) 与 T17 (横屏打开即滚动到横屏一组); 手机, 平板, 窄屏三种模拟尺寸 6 / 6. 证据 `docs/multi-column/evidence/P1-limits.md`. 提交 `f65b62663`.
- [x] P1.4 使用方: 文件管理器, 插件中心, 主页插件标签, 向导按新上限布局; "列数" 副标题与两处说明文案 (`description_explorer_columns_preference`, `description_plugin_center_columns_preference`, 数字改为占位符或新数字) 更新. 验收: 设备测试核对手机横屏设 10 列时文件列表 10 列 (文件名可见), 插件列表横屏设 5 列生效, 竖屏存储值 4 的插件列表显示 2 列; 分屏时收紧; `tools/explorer/device_columns_check.py` 与 `tools/plugin-center/p9_columns_check.py` 更新后通过. 完成 (2026-11-26, mc-limits): `PluginCenterColumnsDeviceTest` 7 / 7, `PluginCenterRowPolishDeviceTest` 8 / 8 (三种尺寸), `PluginCenterMultiSelectDeviceTest` 10 / 10; `device_columns_check.py` 24 / 24, `p9_columns_check.py` 手机与平板尺寸通过 (两处落后于 T104 / T111 的单元格检查一并更新); 分屏收紧由单测覆盖. 证据 `docs/multi-column/evidence/P1-limits.md`. 提交 `ae9045da4`.
- [x] P1.5 changelog 改写 (T15 中多列的三条, 10 种语言) 并重新生成; 证据. 完成 (2026-11-26, mc-limits). 提交 `fac86d3f1`.

### P2 显示模式的设置, 对话框与入口 (卡 mc-mode-scale 的前半; 依赖 P1)

- [x] P2.1 设置键与读取层: 显示模式, 分栏数, 每栏列数 (两个界面各一组, T3), 以及按 T5 / T6 计算生效值的纯逻辑 (输入容器宽高, 设置, 上限; 输出模式, 栏数, 每栏列数). 验收: 单测覆盖三种模式, 收紧, 横竖下发; 注册表测试与 inventory 通过. 完成 (2026-11-26, mc-mode-scale): `MultiColumnKeys` (每个界面 7 个键的读写与恢复默认, 现有列数键留给平铺), `MultiColumnPolicy` 与 `MultiColumnSettings` (分栏数按 180dp 收紧, 每栏列数按栏宽收紧, 横竖由整个容器判定后下发), 派生 T18; `MultiColumnPolicyTest` 11 / 11, `MultiColumnKeysTest` 4 / 4, 注册表测试与 `inventory.py --check` 通过. 证据 `docs/multi-column/evidence/P2-mode.md`. 提交 `ba95e665f`.
- [x] P2.2 对话框扩展为 "多栏显示" (T4) 与入口改名, 副标题 (T7); 分栏的两个模式受 `supportsSplit` 控制, 本阶段两个界面都还是 false. 验收: 设备测试核对三种模式下各组的可用状态, 默认值, "使用默认值", 副标题三种写法; 11 种语言. 完成 (2026-11-26, mc-mode-scale): `ColumnsDialog` 加模式行与 "分栏数" / "每栏列数" 两组 (各分竖 / 横), 派生 T19 (隐藏当前模式不读取的组, 只有一个模式时不显示模式行) 与 T20 ("每栏列数" 随 "分栏数" 灰显); 五处入口改名 "多栏显示" (`text_multi_column`), 三种副标题; 11 种语言. `ColumnsDialogDeviceTest` 10 例与 `PluginCenterColumnsDeviceTest` 7 例在手机, 平板, 窄屏三种模拟尺寸各 17 / 17. 证据 `docs/multi-column/evidence/P2-mode.md`. 提交 `e40bd0f13`.

### P3 双指缩放与浮动条 (卡 mc-mode-scale 的后半; 依赖 P2)

- [x] P3.1 共用的缩放手势组件与浮动条组件 (T8, T9). 验收: 手势的分档逻辑有单测 (阈值, 从自动出发, 上下限); 浮动条的设备测试: 出现, 3 秒后消失, 触摸重新计时, 滑块拖到各档即时生效并在松手后写入当前方向的设置, 模式切换, 打开对话框, RTL. 完成 (2026-11-26, mc-mode-scale): `ColumnPinchStepper` (分档, 单测 9 例), `ColumnPinchGesture` (列表的条目触摸监听器, 第二指按下即接管, 以焦点条目为锚), `MultiColumnBar` (三段模式切换, 分档滑块, 对话框按钮, 3 秒超时), `ColumnGridLayoutManager.preview` / `maxColumns`; 派生 T21 - T25. `MultiColumnBarDeviceTest` 9 例在手机, 平板, 窄屏三种模拟尺寸各 9 / 9. 证据 `docs/multi-column/evidence/P3-pinch.md` (随 P3.3 入库).
- [x] P3.2 接入文件管理器主界面文件页与插件中心 (独立页, 主页标签): 平铺下双指缩放改变 "列数", 列表以焦点条目为锚; 与下拉刷新, ViewPager 横向滑动, 长按多选, Fab, 多选工具栏互不干扰; 向导与其他宿主不接. 验收: 设备测试用注入的双指手势核对列数变化与设置写入, 以及上述各项不被误触发. 完成 (2026-11-26, mc-mode-scale): `MultiColumnPinch` (新) 把 `ColumnPinchGesture` 与 `MultiColumnBar` 接到页面列表 (缩放逐档预览并以两指下的条目为锚, 抬起时写入当前方向, 回到出发值不写入; 浮动条避让导航栏, Fab 与多选工具栏, T26), 接入 `ExplorerView` (仅 `followsColumnSettings` 为真的主界面文件页; 文件选择对话框与悬浮窗脚本列表不接) 与 `PluginCenterFragment` (独立页与主页插件标签, "暂缓的插件" 页除外, T27), Fab 经 `multiColumnObstacles` 传入 (`ExplorerFragment`, `PluginFragment`); 派生 T26, T27. `MultiColumnPinchDeviceTest` 4 例 (注入双指手势: 列数逐档变化, 写入当前方向且另一方向不变, 以焦点条目为锚; 两指朝左右任一侧移动都不翻页, 列表顶部向下移动不触发下拉刷新, 按住两倍长按时长不触发长按, 选择中缩放保持选择; 浮动条不与 Fab 和多选工具栏重叠且 Fab 不动; 刷新期间不响应; 单指仍能翻页与下拉刷新; 暂缓页与不跟随设置的列表没有缩放) 在手机, 平板, 窄屏三种模拟尺寸各 4 / 4.
- [x] P3.3 changelog (双指缩放与浮动条) 与证据. 完成 (2026-11-26, mc-mode-scale): v6.8.1 "新功能" 中紧跟 "文件管理器列数选项" 一条, 10 种语言同时写入, 重新生成 `README.md`, `.readme/README-*.md` 与应用内 `CHANGELOG*.md`, 记录翻译基线; 证据 `docs/multi-column/evidence/P3-pinch.md` (P3.1 - P3.3 的构建, 单测, 检查与三种模拟尺寸的设备测试).

### P4 插件中心分栏 (卡 mc-pc-panes; 依赖 P3; 可与 P5 并行, 文件不相交)

- [x] P4.1 把列表状态抽成 "栏", 平铺 = 一栏 (T10), 行为与抽取前一致. 验收: 现有的插件中心设备测试全部通过 (列数, 行样式, 多选, 更新条目等). 完成 (2026-11-27, mc-pc-panes): 新类 `A/core/plugin/center/PluginCenterPane.kt` 持有一栏的列表状态 (列表, 适配器, 分块提交与预加载, 分类 chip 行, 空状态, 搜索词, 筛选, 排序, 动作位置保留, 滚动) 与渲染管线 (隐藏与变体过滤, 搜索, 筛选, 分类收窄, 置顶与排序), 布局 `A/res/layout/plugin_center_pane.xml`; `PluginCenterFragment` 保留全页状态 (数据, 横幅与更新, 暂缓说明, 下拉刷新, 选择集合与多选工具栏, 批量操作, 缩放); 平铺 = 只有第 0 栏, 沿用原有的视图 id 与存储键. 插件中心与多栏相关的 16 个设备测试类在手机, 平板, 窄屏三种模拟尺寸全部通过 (跳过的是各测试原有的条件跳过); `PluginCenterActionPositionDeviceTest` 改按行内坐标比较 "更多" 与主动作单元格 (平板两列时第二列的行在列表坐标里位于别处), `PluginCenterColumnsDeviceTest` / `PluginCenterRowPolishDeviceTest` 改经测试钩子取第 0 栏的适配器; `tools/plugin-center/p9_columns_check.py grid` 在三种尺寸与主页插件标签 PASS. 明细见 `docs/multi-column/evidence/P4-panes.md` (随 P4.3 入库).
- [x] P4.2 分栏与分栏 + 平铺: 多栏并排, 各栏独立的分类, 筛选, 排序, 搜索与滚动; 活动栏高亮, 工具栏作用于活动栏; 第 2 栏起的状态按栏保存; 共用的横幅, 说明, 下拉刷新, 多选; `supportsSplit` 打开; 双指缩放按 T8 调对应的数字. 验收: 设备测试核对两栏各设不同分类与筛选后互不影响, 工具栏搜索只改活动栏, 旋转与重建后各栏状态保留, 选择集合跨栏一致, 独立页与主页标签一致, RTL 栏序镜像; 栏宽不足 180dp 时栏数收紧. 完成 (2026-11-27, mc-pc-panes, 派生 T40 - T49): 页面的各栏放在共用容器 `M/ui/widget/MultiColumnPanes` 里 (第 0 栏仍是布局里的原有视图, 第 1 栏起由容器按宽度与设置新建, 经 `PluginCenterPane` 同样设置); 每栏的排序与筛选经新类 `A/core/plugin/center/PluginCenterPaneMemory.kt` 读写, 第 0 栏沿用原有键, 第 1 栏起存于同一命名存储的两个 JSON 数组键 `PluginCenterKeys.PANE_SORTS` / `PANE_FILTERS` (页面状态, 不导出; `docs/settings/inventory.md`, `defaults.md`, `tools/settings/classification.json` 已同步); 排序与筛选对话框, 工具栏搜索与多选工具栏改为作用于活动栏 或整页 (`PluginCenterDialogs.kt`, `PluginCenterActivity.kt`, `PluginFragment.kt`, `MainActivity.kt`, `selection/PluginCenterSelectionToolbar.kt`, `category/PluginCenterCategoryController.kt`, `M/ui/widget/SearchViewItem.java`); 栏的增删按 P5.2 的 `MultiColumnPanes.Change` 区分尺寸变化与设置变化 (T43); `PluginCenterColumns.SUPPORTS_SPLIT` 打开. 新设备测试 `PluginCenterPanesDeviceTest` 10 例 (两栏互不影响, 工具栏搜索只改活动栏, 搜索框显示活动栏的搜索词, 各栏滚动位置, 重建与旋转后各栏状态保留, 选择集合跨栏一致, 主页标签与独立页一致, RTL 栏序镜像, 栏数收紧到每栏不窄于 180dp, 页面变窄时离开的栏变宽后原样回来, "分栏" 模式下双指缩放改变栏数) 在 AVD_API_33 (只读) 上按手机 1096x2560@420, 平板 1800x2880@340, 窄屏 720x1280@320 三种尺寸各 10 / 10; 单测 `PluginCenterPaneMemoryTest` 4 例 (新) 与 `PluginCenterStoresTest`, `SettingsDomainsTest`, `MultiColumnPolicyTest`, `MultiColumnKeysTest`, `PluginCenterColumnsTest` 共 33 例通过 (提交前在 `f0326afee` 之上连同 `ExplorerKeysTest` 重跑, 47 / 47); P4.1 的 16 个回归设备测试类 在同一构建, 同一 AVD 的三种尺寸上都通过 (跳过项为各测试原有的条件跳过; 手机尺寸的 `HostCenterSmokeDeviceTest` 首轮一次在安装向导启动时报 `Current state was null`, 单独重跑两次都通过, 判为偶发). 明细见 `docs/multi-column/evidence/P4-panes.md` (随 P4.3 入库).
- [x] P4.3 changelog 与证据. 完成 (2026-11-27, mc-pc-panes): v6.8.1 "新功能" 中紧跟 P5.3 的 "文件页分栏" 一条新增 "插件中心分栏" (两种分栏模式, 各栏独立的分类, 筛选, 排序, 搜索与滚动位置, 活动栏与主题色细条, 竖屏横屏分别设置栏数, 共用的提示, 下拉刷新与多选, 双指缩放, RTL 镜像, "暂缓的插件" 页与插件安装向导不分栏), 10 种语言同时写入 (术语沿用界面字符串与 P5.3 条目), `check_translations.py --record-sync` 记录翻译基线, `generate_markdown.py` 重新生成 `README.md`, `.readme/README-*.md` 与应用内 `CHANGELOG*.md`; `generate_markdown.py --check`, `check_translations.py`, `tools/plugin-center/ascii_punctuation_check.py` 均通过; 证据 `docs/multi-column/evidence/P4-panes.md` (P4.1 - P4.3 的构建, 单测, 检查与三种尺寸的设备测试); 附录 C 回填 P4 实际路径. 同一版本中较早的两条 (第 3 条插件列表多列显示, 第 57 条文件管理器列数选项) 的入口仍写 "> 列数", 留给 P8.2 合并时改.

### P5 文件管理器分栏 (卡 mc-explorer-panes; 依赖 P3 与 P7; 可与 P4 并行)

- [x] P5.1 栏容器与 `ExplorerFragment` 解耦 (T11): 活动栏, Fab / 搜索 / 返回键, 按栏的状态持久化, 全局设置变化刷新所有栏, 横竖由容器判定 (T6); 平铺 = 一栏, 行为与改动前一致. 验收: 现有的文件管理器设备测试与 `tools/explorer/device_*_check.py` 全部通过; `MiscStateKeysTest` 等登记测试通过. 完成 (2026-11-27, mc-explorer-panes): 共用的栏容器 `M/ui/widget/MultiColumnPanes.kt` (第 1 栏为布局声明的列表, 始终保留), `MultiColumnPinch` 可服务多个列表, 文件页 `A/ui/explorer/ExplorerPanes.kt`; 第 2 栏起的状态存于 `ExplorerView.explorer_panes`; 派生 T28 / T29. 单测 86 / 86; 设备测试与脚本的失败项与改动前的构建 (`fa8256ccf`) 逐项相同, 明细见 `docs/multi-column/evidence/P5-panes.md` (随 P5.3 入库). 提交 `19cfdc2b5`.
- [x] P5.2 分栏与分栏 + 平铺: 各栏独立的目录, 路径栏, 路径菜单, 滚动与前进后退; 栏数变化时的增删规则; 分栏时的多选 (T12, 不含跨栏动作); `supportsSplit` 打开; 双指缩放按 T8. 验收: 设备测试核对两栏进入不同目录后互不影响, Fab 新建文件落在活动栏的目录, 返回键只后退活动栏, 重建后各栏目录保留, 一栏在压缩包或特权目录时另一栏照常, 多选工具栏整页宽且导航栏颜色正确恢复, RTL. 完成 (2026-11-27, mc-explorer-panes): `ExplorerColumnsDialog.SUPPORTS_SPLIT` 打开; 各栏独立的目录, 路径栏, 路径菜单与前进后退, 栏数变化时的增删按 T30, 多选工具栏多栏时横跨整页 (T31), 活动栏路径行标记 (T32), 栏间分隔线不占宽度 (T33); 给 P6 (Q3 (a)) 留的位置: 工具栏按钮按 `ExplorerSelectionActionLevel` 排列, P6 把 "复制到另一栏 / 移动到另一栏" 设为主要操作, 把 "复制到 / 移动到" 降为次要即可. 设备测试 `ExplorerPanesDeviceTest` 6 例在手机, 平板, 窄屏 (360dp, 两栏) 与阿拉伯语 RTL 下均通过; `ui.widget` 三种尺寸 23 / 23 (平板上一次浮动条拖动偶发失败, 重跑通过); 包 `ui.explorer` 59 例, 失败 3 例与改动前的构建相同; 单测 66 / 66. 真实压缩包 (3-Stack) 与 Shizuku 目录在 AVD 上无法运行, 受限的栏由加载 `/data` 失败覆盖. 明细见 `docs/multi-column/evidence/P5-panes.md` (随 P5.3 入库). 提交 `62124e899`.
- [x] P5.3 changelog 与证据. 完成 (2026-11-27, mc-explorer-panes): v6.8.1 "新功能" 中紧跟双指缩放一条新增 "文件页分栏" (两种分栏模式, 各栏独立的目录与导航, 活动栏, 竖屏横屏分别设置栏数, 一次一栏的多选, 双指缩放, "第 2 栏起的启动目录" 设置, 文件选择对话框与悬浮窗脚本列表不分栏), 10 种语言同时写入 (韩语, 俄语, 阿拉伯语的栏号与界面一致用数字), `check_translations.py --record-sync` 记录翻译基线, `generate_markdown.py` 重新生成 `README.md`, `.readme/README-*.md` 与应用内 `CHANGELOG*.md`; 证据 `docs/multi-column/evidence/P5-panes.md` (P5.1 - P5.4 的构建, 单测, 检查, 四种设备配置的设备测试, 改动前就有的失败与覆盖限制); 附录 C 回填 P5 实际路径.
- [x] P5.4 第 2 栏起的冷启动目录设置 (T11, 附录 A Q2): 设置 > 文件管理器 增加 "第 2 栏起的启动目录" (暂名) 三选一 "工作目录" (默认) / "上次的目录" / "自定义目录", 以及按栏号展开的自定义目录 (第 2, 3, ... 栏各一个, 没填或不可用时回落到工作目录; 第 1 栏不受影响). 验收: 设备测试分别以三种取值冷启动 (结束进程后重新打开), 核对第 2 栏起各栏的目录; 自定义目录按栏号展开 (三栏时第 2, 3 栏各自的目录), 只填第 2 栏时第 3 栏回落到工作目录, 目录被删除后回落; 跨 Activity 重建不受设置影响; 新键登记 (`classification.json`, inventory, defaults, 注册表测试) 与设置导入导出; 11 种语言. 实现属于批次 3 的 mc-explorer-panes (与 P5.1 / P5.2 同卡). 完成 (2026-11-27, mc-explorer-panes): 名称定为 "第 2 栏起的启动目录"; 设置项 `ExplorerKeys.EXPLORER_PANE_START_DIRECTORY` (三选一) 与 `EXPLORER_PANE_START_DIRECTORIES` (各栏的自定义目录) 归 "文件管理器" 分类, 随该分类导入导出; "上次的目录" 记于状态键 `ExplorerView.explorer_pane_last_directories` (归 `other`); 冷启动时由 `A/ui/explorer/ExplorerPaneStartDirectory.kt` 决定第 2 栏起各栏的目录, 设置对话框 `A/ui/settings/ExplorerPaneStartDirectoryPreference.kt`; 派生 T34 - T38. 设备测试 `ExplorerPanesDeviceTest` 新增 4 例 (三种取值冷启动后三栏的目录, 只设定第 2 栏与目录被删除后回落, 页面重建不受设置影响, 设置对话框只在 "确定" 时写入), 连同 P5.2 的 6 例在手机, 平板, 窄屏与阿拉伯语 RTL 下均 10 / 10; `ColumnsDialogDeviceTest` 三种尺寸 10 / 10; 单测 53 / 53. 设备测试里的冷启动是没有保存状态的新 Activity 启动, 与结束进程后重新打开是同一条路径 (T37), 没有在设备上真的结束进程. 明细见 `docs/multi-column/evidence/P5-panes.md` (随 P5.3 入库). 提交 `dd290362d`.

### P6 跨栏复制与移动 (卡 mc-explorer-cross; 依赖 P5)

- [ ] P6.1 不弹选择框的复制 / 移动入口, 含特权访问路径与目标栏受限时的判断 (T13). 验收: 单测或设备测试覆盖普通目录, 同目录 (复制自动编号, 移动中止), 目标已存在 (确认覆盖并留版本快照), 中止, 目标栏受限.
- [ ] P6.2 入口: 多选工具栏 (T12 的主按钮安排) 与文件 / 目录菜单 (含自定义菜单项名单), 三栏及以上的目标选择; 完成后两栏刷新 (含解压完成后发事件). 验收: 设备测试在两栏与三栏下各做一次复制与移动并核对两侧列表与文件内容; 11 种语言.
- [ ] P6.3 changelog 与证据.

### P7 四处界面细节 (卡 mc-details; 不依赖 P1 - P6, 与 P1 并行; 要先于 P5 完成)

- [x] P7.1 "添加收藏": 路径菜单第二排的按钮 (已收藏时为 "取消收藏", 压缩包内等不可收藏的页面禁用) 与 Fab 菜单项 (D5). 验收: `ExplorerNavigationLayoutTest` 更新 (第二排 5 个按钮的中心与第一排重合); 设备测试核对按钮与 Fab 项的收藏 / 取消, 收藏夹页同步, 11 种语言下第二排文字不重叠. 完成 (2026-11-26, mc-details): 证据 `docs/multi-column/evidence/P7-1-*`. 提交 `ea33e2609`.
- [x] P7.2 收藏夹 / 最近访问 "每次询问" 对话框的 "不再询问" 复选框跟随主题色, 并排查文件管理器其他带复选框或多选的对话框 (research-04 第 2 节). 验收: 设备测试取复选框的着色核对. 完成 (2026-11-26, mc-details): 证据 `P7-2-*`. 提交 `c8d9a7d7b`.
- [x] P7.3 文件 / 目录 "更多" 菜单里子菜单 (插件组, "AutoJs4", "更多") 的标题跟随主题色并保证对比度 (research-04 第 3 节). 验收: 设备测试或截图核对, 日间与夜间各一. 完成 (2026-11-26, mc-details): 证据 `P7-3-*`. 提交 `22caef8ce`.
- [x] P7.4 日志页长按进入多选后: 顶栏背景保持当前主题色, 标题, 关闭箭头与文字按钮按亮度取对比色, 顶栏下不再有蓝色窄条; 排查其他使用 ActionMode 的宿主页面并列出 (research-04 第 4 节). 验收: 设备测试核对顶栏背景色与前景对比度 (浅色与深色主题色各一), 截图存证. 完成 (2026-11-26, mc-details): 证据 `P7-4-*`. 提交 `d8c15948d`.
- [x] P7.5 changelog (按 T15 判断哪些成条) 与证据. 完成 (2026-11-26, mc-details). 提交 `8daa8bc70`.

### P8 验收收口 (卡 mc-closing; 依赖 P1 - P7)

- [ ] P8.1 设备矩阵回归 (附录 B): 手机, 平板, 窄屏, RTL, 以及 AVD API 24 / 30 / 35 上的全新安装与升级 (旧的列数设置读出不变).
- [ ] P8.2 changelog 10 种语言校对合并 (同一功能合并为最终行为), 附录 C 文件地图回填, 设置清单复核.
- [ ] P8.3 交给维护者的手测清单 (观感, 双指缩放手感, 厂商系统手势, 主观体验; 约 15 项以内), 末尾列出已由测试覆盖的项.

批次建议: 批次 1 = P1 (mc-limits) 与 P7 (mc-details) 并行; 批次 2 = P2 + P3 (mc-mode-scale); 批次 3 = P4 (mc-pc-panes) 与 P5 (mc-explorer-panes) 并行; 批次 4 = P6 (mc-explorer-cross); 批次 5 = P8 (mc-closing). P1 - P8 共 28 条待做 (2026-11-26 回填附录 A Q2 时新增 P5.4), 另有 P0 的 2 条已完成 (合计 30 条). 2026-11-26 批次 1 完成 P1 与 P7 共 10 条, 剩 18 条. 2026-11-26 批次 2 完成 P2 与 P3 共 5 条, 剩 13 条. 2026-11-27 批次 3 的 P5 共 4 条完成 (mc-explorer-panes), 连同已完成的 P4.1 剩 8 条.

## 附录 A 待决事项与拍板结果

格式同看板. 立项时登记的都不阻塞, 子会话按推荐项先行, 调度会话用选择题请维护者确认. 新编号从 Q7 起; 派生决策从 T28 起 (T16 / T17 由 mc-limits 在 P1 登记, T18 - T27 由 mc-mode-scale 在 P2 / P3 登记; 批次 3 中 mc-explorer-panes 用 T28 - T39 与 Q7 - Q19, mc-pc-panes 用 T40 - T49 与 Q20 - Q29; T28 / T29 已在 P5.1 登记, T30 - T33 在 P5.2 登记, T34 - T38 在 P5.4 登记).

- [已决 (2026-11-22, 维护者选: (a) 调 "分栏数", 推荐项)] Q1 纯 "分栏" 模式下双指缩放的作用 | 选项: (a) 调 "分栏数" (推荐, 已写入 T8) / (b) 不改数字, 只唤出浮动条 / (c) 不响应 | 影响: P3.1, P4.2, P5.2
- [已决 (2026-11-22, 维护者自定义, 非推荐项, 不要建议改回)] Q2 冷启动后第 2 栏起的目录 | 维护者选: 设置页可选 "工作目录" (默认) / "上次的目录" / "自定义目录"; 选 "自定义目录" 时第 2, 3, ... 栏各设一个目录 (非推荐项, 未选 "第 2 栏起共用一个"), 没填的栏回落到工作目录; 第 1 栏照旧回工作目录 | 原选项: (a) 各栏都回到工作目录, 只跨 Activity 重建保留 (原推荐) / (b) 记住上次各栏的目录 | 影响: P5.1, 新增 P5.4 (设置项, 按栏号展开的自定义目录, 设置清单登记, 11 种语言), T11 已同步
- [已决 (2026-11-22, 维护者选: (a), 推荐项)] Q3 分栏时多选工具栏的主按钮 | 选项: (a) 复制到另一栏, 移动到另一栏, 删除; 原 "复制到" / "移动到" 进 "更多" (推荐, 已写入 T12) / (b) 主按钮不变, 跨栏动作进 "更多" | 影响: P5.2, P6.2
- [已决 (2026-11-22, 维护者选: (a), 推荐项)] Q4 入口与模式的名称 | 选项: (a) 入口 "多栏显示", 模式 "平铺" / "分栏" / "分栏 + 平铺", 英文 Multi-column, Tiled / Split / Split + tiled (推荐, 已写入 T7) / (b) 入口保留 "列数" / (c) 维护者另给名称 | 影响: P2.2 及全部文案
- [已决 (2026-11-22, 维护者选: (b) 分栏数默认 2, 每栏列数默认 "自动"; 非推荐项, 不要建议改回 2 与 2)] Q5 "分栏数" 与 "每栏列数" 的默认值 | 选项: (a) 2 与 2 (原推荐) / (b) 2 与 "自动" / (c) 2 与 1 | 影响: P2.1 (T3 已同步为每栏列数默认 "自动")
- [已决 (2026-11-22, 维护者选: (a))] Q6 "收藏夹对话框的复选框" 指的是哪一个 | 选项: (a) 收藏夹 / 最近访问页里点条目后 "每次询问" 对话框里的 "不再询问" 复选框 (立项会话的理解, P7.2 按此写) / (b) 其他, 由维护者指出 | 影响: P7.2

## 附录 B 设备矩阵

| 设备 | 用途 | 竖 x 横 (dp) | 文件上限 竖 / 横 | 插件上限 竖 / 横 |
|---|---|---|---|---|
| XQ-AT72 (QV710AF65F, Android 12) | 手机主测 | 418 x 975 | 4 / 10 | 2 / 5 |
| 小米平板 (968e9f18, Android 15, HyperOS) | 平板与厂商系统 | 847 x 1356 | 9 / 15 | 4 / 7 |
| G8441 (BH900ASK9E, Android 9) | 窄屏与旧系统 | 360 x 640 | 4 / 7 | 2 / 3 |
| OnePlus 63751f63 (ColorOS 15) | 厂商系统手势 (P8) | 回填 | 回填 | 回填 |
| AVD API 24 / 30 / 33 / 35 | 设备测试与全新安装 | 按 AVD | - | - |

设备占用按工作区的设备登记协调; 真机上覆盖安装宿主之前先问维护者.

## 附录 C 文件地图 (计划, 阶段完成后回填实际路径)

- 共用层 (P1 - P3): `M/ui/widget/ColumnPolicy.kt`, `ColumnsDialog.kt`, `ColumnGridLayoutManager.kt`, `ColumnGridDividers.kt`, 新的模式 / 手势 / 浮动条组件; `M/core/pref/keys/ExplorerKeys.kt`, `PluginCenterKeys.kt`; `MR/values*/strings.xml`, `plurals.xml`, `strings_donottranslate.xml`, `arrays.xml`; `tools/settings/classification.json`, `docs/settings/*.md`.
- 文件管理器 (P1, P3, P5, P6, P7): `A/ui/explorer/ExplorerView.kt`, `ExplorerColumnPolicy.kt`, `ExplorerColumnsDialog.kt`, `ExplorerPathMenu.kt`, `ExplorerNavigationLayout.kt`, `ExplorerShortcutPageView.kt`, `ExplorerOptionsMenu.kt`, `ExplorerSelectionToolbarController.kt`, `ExplorerViewStateStore.kt`, `ExplorerMenuLayout.kt`; `A/ui/main/scripts/ExplorerFragment.kt`, `A/ui/main/FloatingActionMenu.java`, `A/ui/common/ScriptOperations.java`; `M/core/pref/keys/MiscStateKeys.kt`; `AR/layout/fragment_explorer.xml`, `explorer_view.xml`; `tools/explorer/`.
- 插件中心 (P1, P3, P4): `M/core/plugin/center/PluginCenterFragment.kt`, `PluginCenterColumns.kt`, `PluginCenterActivity.kt`, `category/`, `PluginFilterStore.kt`, `PluginCenterItemViewPreloader.kt`; `A/ui/main/plugin/PluginFragment.kt`; `A/core/plugin/center/wizard/`; `MR/layout/fragment_plugin_center.xml`; `tools/plugin-center/`.
- 日志页 (P7.4): `A/ui/log/LogActivity.kt`, `M/core/console/ConsoleView.kt`.
- P1 实际路径 (mc-limits, 回填): `M/ui/widget/ColumnPolicy.kt`, `ColumnsDialog.kt`, `WrappingRadioGroup.kt` (新); `A/ui/explorer/ExplorerColumnPolicy.kt`, `ExplorerColumnsDialog.kt`; `M/core/plugin/center/PluginCenterColumns.kt`; `M/core/pref/keys/ExplorerKeys.kt`, `PluginCenterKeys.kt`; `MR/values/strings_donottranslate.xml` (键 5 - 16), `MR/values/arrays.xml` (删去 `values_explorer_columns`), `MR/values*/plurals.xml` (11 个目录, `text_n_columns`), `MR/values*/strings.xml` (删去 `entry_explorer_columns_1` - `4`, 改 `description_plugin_center_columns_preference`), `AR/values*/strings.xml` (`description_explorer_columns_preference`); `docs/settings/defaults.md`, `inventory.md`, `tools/settings/classification.json`; 测试 `app/src/test/.../ui/widget/ColumnPolicyTest.kt`, `.../core/plugin/center/PluginCenterColumnsTest.kt`, `.../core/pref/keys/ExplorerKeysTest.kt`, `app/src/testApp/.../ui/explorer/ExplorerColumnPolicyTest.kt`, `ExplorerPathMenuSectionsTest.kt`, `app/src/androidTestApp/.../ui/widget/ColumnsDialogDeviceTest.kt` (新), `.../core/plugin/center/PluginCenterColumnsDeviceTest.kt`, `PluginCenterMultiSelectDeviceTest.kt`; 脚本 `tools/explorer/device_columns_check.py`, `device_wide_layout_check.py`, `tools/plugin-center/p9_columns_check.py`; 证据 `docs/multi-column/evidence/P1-limits.md`.
- P7 实际路径 (mc-details 的提交, mc-limits 回填): `A/ui/explorer/ExplorerFavoriteToggle.kt` (新), `ExplorerNavigationLayout.kt`, `ExplorerNavigationRowView.kt`, `ExplorerPathMenu.kt`, `ExplorerShortcutPageView.kt`, `ExplorerArchiveCoordinator.kt`, `ExplorerThemeColorCheckBoxDrawable.kt` (新), `ExplorerOptionsMenu.kt`; `A/ui/main/FloatingActionMenu.java`, `A/ui/main/scripts/ExplorerFragment.kt`; `A/ui/log/LogActivity.kt`, `LogActionModeBarColors.kt` (新; 计划中的 `M/core/console/ConsoleView.kt` 未改); `AR/drawable/ic_explorer_favorite_add.xml`, `ic_explorer_favorite_remove.xml`, `explorer_popup_theme_color_checkbox.xml`, `AR/values/styles.xml`, `AR/values*/strings.xml` (11 个目录), `MR/values/ids_explorer_path_menu.xml`; 测试 `app/src/testApp/.../ui/explorer/ExplorerNavigationLayoutTest.kt`, `app/src/androidTestApp/.../ui/explorer/ExplorerAddFavoriteDeviceTest.kt`, `ExplorerThemeColorCheckBoxDeviceTest.kt`, `ExplorerSubmenuHeaderDeviceTest.kt`, `.../ui/log/LogActionModeBarDeviceTest.kt`; 脚本 `tools/explorer/device_panel_check.py`; 证据 `docs/multi-column/evidence/P7-1-*` 至 `P7-4-*`.
- P2 实际路径 (mc-mode-scale): `M/core/pref/keys/MultiColumnKeys.kt` (新), `ExplorerKeys.kt`, `PluginCenterKeys.kt`; `M/ui/widget/MultiColumnPolicy.kt` (新), `MultiColumnSettings.kt` (新), `ColumnsDialog.kt`; `M/core/plugin/center/PluginCenterColumns.kt`; `A/ui/explorer/ExplorerColumnsDialog.kt`, `ExplorerPathMenu.kt`, `ExplorerView.kt`; `A/ui/main/plugin/PluginFragment.kt`; `A/ui/settings/ExplorerColumnsPreference.kt`, `PluginCenterColumnsPreference.kt`; `AR/xml/fragment_preferences.xml`, `MR/xml/fragment_plugin_center_preferences.xml`, `MR/menu/menu_plugin_center.xml`, `MR/values/ids_explorer_path_menu.xml`, `MR/values/strings_donottranslate.xml` (新键), `MR/values*/strings.xml` 与 `plurals.xml` (11 个目录); `docs/settings/defaults.md`, `inventory.md`, `tools/settings/classification.json`; 测试 `app/src/test/.../ui/widget/MultiColumnPolicyTest.kt` (新), `.../core/pref/keys/MultiColumnKeysTest.kt` (新), `ExplorerKeysTest.kt`, `.../core/pref/SettingsDomainsTest.kt`, `app/src/androidTestApp/.../ui/widget/ColumnsDialogDeviceTest.kt`, `.../core/plugin/center/PluginCenterColumnsDeviceTest.kt`; 脚本 `tools/explorer/device_columns_check.py`; 证据 `docs/multi-column/evidence/P2-mode.md`.
- P3 实际路径 (mc-mode-scale): `M/ui/widget/ColumnPinchStepper.kt` (新), `ColumnPinchGesture.kt` (新), `MultiColumnBar.kt` (新), `MultiColumnPinch.kt` (新), `ColumnGridLayoutManager.kt`; `M/core/plugin/center/PluginCenterFragment.kt`; `A/ui/explorer/ExplorerView.kt`; `A/ui/main/plugin/PluginFragment.kt`, `A/ui/main/scripts/ExplorerFragment.kt`; `MR/layout/multi_column_bar.xml` (新), `fragment_plugin_center.xml`, `MR/drawable/ic_multi_column_tune_24dp.xml` (新), `MR/values*/strings.xml` (11 个目录, `text_multi_column_bar_auto`); `.changelog/lang_*.json` (10 种语言) 与 `translation_baseline.json`, 生成的 `README.md`, `.readme/README-*.md`, `app/src/main/assets-app/doc/CHANGELOG*.md`; 测试 `app/src/test/.../ui/widget/ColumnPinchStepperTest.kt` (新), `app/src/androidTestApp/.../ui/widget/MultiColumnBarDeviceTest.kt` (新), `MultiColumnPinchDeviceTest.kt` (新); 证据 `docs/multi-column/evidence/P3-pinch.md`.
- P5 实际路径 (mc-explorer-panes): `M/ui/widget/MultiColumnPanes.kt` (新), `MultiColumnPinch.kt`; `A/ui/explorer/ExplorerPanes.kt` (新), `ExplorerColumnHost.kt` (新), `ExplorerActivePaneMark.kt` (新), `ExplorerPaneStartDirectory.kt` (新), `ExplorerView.kt`, `ExplorerViewStateStore.kt`, `ExplorerPathMenu.kt`, `ExplorerColumnsDialog.kt`, `ExplorerSelectionToolbarController.kt`, `PrivilegedExplorerOperationsController.kt`; `A/ui/main/scripts/ExplorerFragment.kt`; `A/ui/settings/ExplorerPaneStartDirectoryPreference.kt` (新); `AR/layout/fragment_explorer.xml`, `AR/xml/fragment_preferences.xml`, `AR/values*/strings.xml` (11 个目录); `M/core/pref/keys/ExplorerKeys.kt`, `MiscStateKeys.kt`, `MR/values/strings_donottranslate.xml`; `docs/settings/defaults.md`, `inventory.md`, `tools/settings/classification.json`; `.changelog/lang_*.json` (10 种语言) 与 `translation_baseline.json`, 生成的 `README.md`, `.readme/README-*.md`, `app/src/main/assets-app/doc/CHANGELOG*.md`; 测试 `app/src/test/.../core/pref/SettingsDomainsTest.kt`, `.../core/pref/keys/ExplorerKeysTest.kt`, `app/src/testApp/.../core/pref/keys/MiscStateKeysTest.kt`, `.../core/pref/archive/ExplorerSettingsTransferTest.kt`, `.../ui/explorer/ExplorerPaneStartDirectoryTest.kt` (新), `app/src/androidTestApp/.../ui/explorer/ExplorerPanesDeviceTest.kt` (新), `.../ui/widget/ColumnsDialogDeviceTest.kt`; 证据 `docs/multi-column/evidence/P5-panes.md`.
- P4 实际路径 (mc-pc-panes): `A/core/plugin/center/PluginCenterPane.kt` (新), `PluginCenterPaneMemory.kt` (新), `PluginCenterFragment.kt`, `PluginCenterActivity.kt`, `PluginCenterColumns.kt`, `PluginCenterDialogs.kt`, `category/PluginCenterCategoryController.kt`, `selection/PluginCenterSelectionToolbar.kt`; `A/ui/main/MainActivity.kt`, `A/ui/main/plugin/PluginFragment.kt`; `AR/layout/plugin_center_pane.xml` (新), `AR/layout/fragment_plugin_center.xml`; `M/core/pref/keys/PluginCenterKeys.kt`, `M/ui/widget/SearchViewItem.java`; `docs/settings/defaults.md`, `inventory.md`, `tools/settings/classification.json`; `.changelog/lang_*.json` (10 种语言) 与 `translation_baseline.json`, 生成的 `README.md`, `.readme/README-*.md`, `app/src/main/assets-app/doc/CHANGELOG*.md`; 测试 `app/src/testApp/.../core/plugin/center/PluginCenterPaneMemoryTest.kt` (新), `.../core/pref/keys/PluginCenterStoresTest.kt`, `app/src/androidTestApp/.../core/plugin/center/PluginCenterPanesDeviceTest.kt` (新), `PluginCenterActionPositionDeviceTest.kt`, `PluginCenterColumnsDeviceTest.kt`, `PluginCenterRowPolishDeviceTest.kt`, `.../ui/widget/ColumnsDialogDeviceTest.kt`, `MultiColumnPinchDeviceTest.kt`; 证据 `docs/multi-column/evidence/P4-panes.md`.
- 测试: `app/src/test/.../ui/widget/`, `app/src/testApp/.../ui/explorer/`, `app/src/androidTestApp/.../core/plugin/center/`, `app/src/androidTestApp/.../ui/explorer/`.
