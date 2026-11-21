# ui-theme 设计规格 (P0.3)

状态: 定稿 (2026-11-21 维护者在预览页第 2 版上确认五套风格的方向, 见第 10 节). token 源表仍叫 "草稿" (`tokens-draft/`), 由 P1.1 移到共用主题库 `KIT/tokens/` 并接上生成器; 间距, 圆角, 不透明度等细节在 P1.7 真机组件画廊时再调.

- 预览页: https://claude.ai/code/artifact/0e8b34a0-fc3d-41a4-8f72-18ceebf18bbb (源文件在看板笔记目录 `.claude/boards/notes/ui-theme/theme-preview-v2/`, `build.py` 从本仓库的 `tokens-draft/` 注入取值后生成 `theme-preview-v2.html`).
- token 源表草稿: `tokens-draft/` (格式见其中的 README). 校验: `py -3.12 -I docs/ui-theme/tokens-draft/verify.py` (2026-11-21: 五风格 121 / 121 个角色, 经典 139 项与资源相等, 0 项不符, 45 项是运行时规则或库的类常量, 不能静态核对).
- 依据: roadmap 的 D1 - D12, T2, T11, Q15 (A), Q19 (B), Q21 (A); 立项调研 research-01 (玻璃真机验证), research-02 (宿主主题基础设施); `AUTOJS6_PLUGIN_STANDALONE_SETTINGS_AGENTS.md` 第 4 - 9 节 (Material 3 的间距, 中性色与 HCT 规则); 2026-11-14 的五风格预览页.

## 1. 主题的结构

主题 = 风格 x 主题色 x 明暗. 五个风格 id: `classic` (经典, 默认), `material3`, `glass` (玻璃), `terminal` (终端), `pop` (撞色).

取值分四层, 后一层只引用前一层:

1. 种子: 现有的 `ThemeColor` (colorPrimary, colorPrimaryDark, colorAccent; 派生开关 `THEME_COLOR_DERIVED_ACCENT_AND_DARK` 默认关闭, 此时三者相同) 与明暗. 调色维度不重做 (research-02 结论 4).
2. 风格调色 (palette): 每个风格把种子换算成自己要用的几种颜色, 规则见第 2 节. 运行时计算, 换主题色或明暗时重算.
3. 语义 token: 121 个角色, 分 13 组 (第 3 节, `tokens-draft/roles.json`). 每个风格为每个角色给出明暗两套取值. 组件只读语义 token, 不读种子.
4. 组件规格: 第 5 节. 经典另有一层组件别名 (`classic.json` 的 `aliases`, 63 项), 只给经典的 View 界面用, 保证它逐项保持现值; 新风格不需要.

生成 (P1.1): 源表生成 Compose 侧的 token 对象, 以及 View 侧的 `attrs` 与经典主题 XML, 使 D9 的 View 经典与 D11 的 Compose 经典同源 (T2).

## 2. 各风格怎样使用主题色

| 风格 | 主题色的落点 | 规则 |
| --- | --- | --- |
| 经典 | 顶栏与状态栏填充; 开关, 复选, 光标, 设置分组标题, 进度; 悬浮按钮 | 现状原样. 顶栏文字与图标按主题色相对亮度取 `day` #DE212121 或 `night` #DEFBFBFB (`ViewUtils.isLuminanceLight`: 日间 >= 0.224, 夜间 >= 0.141 为亮). 控件色用 `ColorUtils.adjustColorForContrast` 把主题色在 HSL 亮度上调到对 `window_background` 的对比度: 开关滑块与选中态 2.3, 开关轨道与输入提示 3.6, 设置分组标题 3.2, 悬浮按钮 1.15, 对话框进度对 `dialog_progress_gray_background_tint` 2.3 |
| Material 3 | 只落在控件 (选中态, 开关, 分组标题, 悬浮按钮, 进度, 链接) | 插件设置规范第 6 节的 HCT 规则: 种子 chroma < 4 取 0, 否则 `min(max(c, 48), 96)`; 亮色 primary / onPrimary = tone 40 / 100, 暗色 80 / 20; 本草稿补充 primaryContainer / onPrimaryContainer = 亮 90 / 10, 暗 30 / 90. 种子用 colorAccent (插件跟随宿主时用宿主的 accent 种子). 页面, 卡片, 对话框与分隔线保持中性, 不混入主题色 |
| 玻璃 | 背景层 (主题色渐变), 悬浮按钮 (主题色 58% 不透明), 控件 | 控件与 Material 3 相同的 HCT 规则. 渐变背景的三个色标: g1 = HSL(h, max(s, 0.78), 0.72), g2 = HSL(h - 34, 0.85, 0.72), g3 = HSL(h + 150, 0.72, 0.74), 暗色模式与黑色混合. 面板底色带主题色: 主题色在 OKLab 中混入 #FFFFFF (亮 14%) 或 #161920 (暗 18%) (Q32 B); "降低透明度" 时不染色 |
| 终端 | 强调色: 标题前缀, 选中标签, 文件类型, 开关文字, 进度 | 默认与 Material 3 相同的 HCT 规则 (Q33 A 已决). 表面与文字是固定的高对比中性色 |
| 撞色 | 顶栏填充; 另外两个撞色做徽标, 开关, 选中, 悬浮按钮与对话框标题条 | 第二色 popB = HSL(h + 150, 0.90, 0.68), 第三色 popC = HSL(h - 72, 0.94, 0.70); 亮色页面底 = 主题色 20% 混入白色 (OKLab); 撞色块上一律用 #111111 文字; 顶栏文字取 #111111 或 #FFFFFF 中对比度高者; 硬阴影亮色 #111111, 暗色用主题色 |

各风格的对话框按钮语义色 (`action.*`) 与日志级别色 (`console.*`) 保留经典的色相: Material 3 与玻璃把经典的颜色经 HCT 调到 tone 40 / 80, 终端与撞色用各自的状态色. 经典的 `dialog_button_error` 是蓝色 (#003C8F / #4FC3F7), 新风格保留蓝色语义, 不改成红色.

## 3. 语义 token 清单

完整清单与说明在 `tokens-draft/roles.json`, 五风格的取值在 `tokens-draft/<风格>.json`. 分组:

| 组 | 数量 | 角色 |
| --- | ---: | --- |
| surface 表面 | 11 | page, container, containerHigh, selected, appbar, drawer, dialog, menu, snackbar, floating, scrim |
| content 内容 | 8 | primary, secondary, disabled, icon, onAppbar, onAccent, onSnackbar, link |
| accent 强调 | 12 | primary, container, onContainer, indicator, fab, onFab, progress, progressTrack, switchTrackOn, switchThumbOn, switchTrackOff, switchThumbOff |
| outline 轮廓 | 3 | divider, border, focus |
| state 状态 | 4 | error, warning, success, info |
| action 对话框按钮 | 14 | default, caution, warn, attraction, hint, manager, reset, notRecommended, unavailable, finish, success, error, failure, advancedSettings (对应宿主 `dialog_button_*`) |
| console 日志级别 | 6 | verbose, debug, info, warn, error, assert |
| shape 形状 | 15 | appbar, group, row, card, button, fab, dialog, drawer, menu, snackbar, badge, chip, input, floating, switchTrack |
| elevation 高度与阴影 | 11 | appbar, card, fab, dialog, drawer, menu, snackbar, floating; shadow.style (soft / hard / none), shadow.offset, shadow.color |
| space / size 间距与尺寸 | 17 | gutter, listPad, groupGap, rowVertical, rowStart, iconSlot, groupTitleTop, groupTitleBottom; appbar, tabIndicator, fab, rowMin, rowMinTwoLine, touch, drawerWidth, divider, border |
| type 文字 | 10 | familyUi, familyMono; appbarTitle, dialogTitle, groupTitle, rowTitle, rowSubtitle, body, button, caption (字号 / 字重) |
| effect 效果 | 10 | backdrop, panelAlpha, blurBackdrop, blurPanel, blurWindow, saturation, edgeAlpha, lens, separator (solid / dashed), textDecor (none / prompt) |

主要取值一览 (亮 / 暗; 完整的见 JSON 或预览页底部的 "当前取值"):

| token | 经典 | Material 3 | 玻璃 | 终端 | 撞色 |
| --- | --- | --- | --- | --- | --- |
| surface.page | #FAFAFA / #212121 | #F3F4F5 / #121212 | #E7EAF0 / #0D0F13 (背景层之下) | #F5F6F3 / #0C0E0D | 主题色 20% 混白 / #121212 |
| surface.container | #FAFAFA / #252525 | #FFFFFF / #1E1E1E | 面板色 (主题色轻染), 不透明度 0.42 | 同页面 | #FFFFFF / #1D1D1D |
| surface.dialog | #FFFFFF / #424242 | #FFFFFF / #1E1E1E | 同上, 0.56 | 同页面 | #FFFFFF / #1D1D1D |
| content.primary | #DE212121 / #DEBFBFBF | #1D1B20 / #E6E1E5 | #0F1319 / #F3F5F9 | #15191A / #D5DAD4 | #111111 / #F2F2F2 |
| content.secondary | #9DA0A2 / #808080 | #5F6368 / #B9BAC0 | 主文字 64% / 66% | #687074 / #7A837B | #4F4F4F / #A4A4A4 |
| outline.divider | #F2F3F5 / #191919 | #E0E3E7 / #34363A | 黑 10% / 白 10% | #C6CCC7 / #2B312C (虚线) | #111111 / #F2F2F2 (2.5dp) |
| shape.group / card | 0 / 2dp | 0 / 12dp | 22dp | 0 | 14dp |
| shape.dialog | 2dp | 24dp | 26dp | 0 | 16dp |
| shape.fab | 圆形 | 16dp | 圆形 | 0 | 16dp |
| 阴影 | 柔和 (顶栏 4dp, FAB 6dp) | 柔和, 顶栏 0 | 柔和 + 边缘高光 | 无 | 硬阴影 5dp |
| space.gutter / rowStart | 0 / 16dp | 24dp / 24dp | 12dp / 16dp | 0 / 16dp | 14dp / 16dp |
| size.rowMin | 52dp | 56dp (双行 72dp) | 58dp | 48dp | 58dp |
| type.appbarTitle | 20sp / 500 | 22sp / 400 | 20sp / 600 | 16sp / 700 | 21sp / 700 |
| type.familyUi | 系统 | 系统 | 系统 | JetBrains Mono (Q18) | Space Grotesk (Q31) |

经典里有 9 个角色写的是 `null`: 现状没有统一的取值 (禁用文字色, 强调色容器, 焦点环, SwitchCompat 关闭态的两种颜色, 溢出菜单与开关轨道的形状, 对话框窗口阴影, 提示条文字色). 它们按现状由各控件或库决定, 列在第 8 节的小修候选里; 预览页用近似值画出.

## 4. 各风格的方向

### 4.1 经典

现有外观的正式名称, 默认风格, 也是打包应用唯一的风格 (D7). 本卡的取值与现状逐项相等 (`verify.py` 核对资源, 布局与代码片段); D3 / D9 允许的小修与 token 化在 P4.2 做, 候选见第 8 节.

### 4.2 Material 3

与插件设置页一致: 中性表面, HCT 控件色, 24dp 页面留白, 单行 56dp / 双行 72dp, 分组标题上 24dp 下 8dp, 组内 1dp 淡分隔线, 24dp 圆角居中对话框 (标题 20sp, 最大宽 560dp). 64dp 顶栏, 滚动后底色从 `surface.page` 换为 `surface.container`.

列表形态 (Q30 A 已决): 平面列表 (与插件设置页及多数 M3 插件一致). 没有采用的 "分段卡片" 是 2026-11-14 预览页的样子: 分组外角 20dp, 行之间 2dp 间隙, 内角 4dp, 页面左右 12dp.

### 4.3 玻璃

见第 6 节.

### 4.4 终端

T11: 等宽字体 JetBrains Mono (Q18 A), 直角, 1dp 细线, 高对比, 没有阴影与模糊. 装饰 (`effect.textDecor = prompt`, 可关):

- 顶栏标题前缀 `> `, 分组标题前缀 `# `, 选中的标签写成 `[文件]`, 没有指示条.
- 行首是文件类型文字 (js, json, dir), 不画图标.
- 单选 `( )` / `(*)`, 复选 `[ ]` / `[x]`, 开关画成 `[on]` / `[off]` 文字框; 进度画成 `[######----] 62%`, 不定进度 `[ / ]`.
- 分组之间与行之间用 1dp 虚线; 对话框是 1dp 实线框加反色标题条; 悬浮按钮是 56dp 空心方块.
- 行高 48dp (不低于触控下限); 中文回落到系统字体.

### 4.5 撞色

T11: 粗边框, 硬阴影, 高饱和色块 (新野兽派).

- 描边 2.5dp 墨色 (#111111, 暗色 #F2F2F2), 分隔线同色同粗.
- 硬阴影: 分组与悬浮按钮偏移 5dp, 对话框 7dp, 按钮 3dp, 不模糊; 按下时元素向右下移动偏移量, 阴影收回. 顶栏, 抽屉与菜单不画硬阴影.
- 顶栏主题色填充, 标签指示条 5dp 方头; 第二色 popB 用于徽标, 开关 (开), 选中, 主按钮; 第三色 popC 用于悬浮按钮与对话框标题条.
- 圆角: 分组与卡片 14dp, 对话框 16dp, 按钮 10dp, 开关轨道 9dp, 抽屉直角.
- 字体 (Q31 B 已决): 内置 Space Grotesk 2.000 (OFL-1.1, 没有保留字体名), Regular / Medium / Bold 三个字重对应 token 用到的 400 / 500 / 700, 每个 TTF 约 67 KB, APK 约 +102 KB; 只含拉丁字母, 中文仍是系统字体. 标题 700.

## 5. 组件规格

每个组件只读语义 token; 下表写结构与各风格的差别. "现状" 指经典的现有实现 (来源见 `classic.json` 的 `checks` 与看板笔记 `p0-design-classic-components.md`).

### 5.1 顶栏

- 结构: 状态栏 + 工具条 (`size.appbar`) + 可选的标签页. 导航图标 24dp 在 48dp 触控区, 标题 `type.appbarTitle`, 最多 2 个操作图标加溢出菜单.
- 底色 `surface.appbar`, 文字与图标 `content.onAppbar`, 阴影 `elevation.appbar`.
- 经典: 主题色填充, 56dp, elevation 4dp, 标题 20sp (有副标题时 18sp, 副标题 12sp, 横屏 11sp); 二级页没有共用 include, 各页复制同一结构 (P4 整理时可抽出).
- Material 3: 与页面同色, 64dp, 滚动后换 `surface.container`. 玻璃: 半透明面板 (1 档实时模糊下方内容, 0 档 0.84 不透明), 底边 1dp 高光. 终端: 48dp, 底边 1dp 线, 标题前缀 `> `. 撞色: 主题色填充, 底边 2.5dp 描边.

### 5.2 页面脚手架

- 层次: 背景层 (只有玻璃) -> 页面底 `surface.page` -> 内容 (列表外边距 `space.listPad`, 分组间距 `space.groupGap`) -> 顶栏 -> 悬浮按钮 -> 遮罩 `surface.scrim` -> 抽屉 / 对话框 / 菜单 -> 提示条.
- 沉浸: 新风格一律 edge-to-edge, 处理状态栏, 导航栏, 键盘与横屏 insets; 玻璃需 `setDecorFitsSystemWindows(false)`, 否则底部有一条浅色带 (research-01).
- 未迁移的页面在新风格下仍是经典外观 (D5); 进入经典页面时不切换明暗与主题色.

### 5.3 列表行

- 结构: 行首图标槽 `space.iconSlot` (可无) + 标题 `type.rowTitle` + 副标题 `type.rowSubtitle` + 行尾 (箭头, 开关, 操作按钮, 文字). 行高下限 `size.rowMin` / `size.rowMinTwoLine`, 上下内边距 `space.rowVertical`, 起始 `space.rowStart`.
- 分隔线 `size.divider` + `effect.separator` + `outline.divider`; 第一行不画.
- 整行可点, 行内装饰图标不单独成为无障碍焦点; 开关行只由一次动作改变状态 (插件设置规范第 4 节).
- 经典现状: 文件行上下内边距 9dp, 起始 8dp, 首字母图标 36dp, 标题 14sp / 副标题 11sp, 上下各一条 1px 通栏线; 目录行是 elevation 0.618dp 的 CardView.

### 5.4 分组与卡片

- 分组 = 分组标题 (`type.groupTitle`, 上 `space.groupTitleTop` 下 `space.groupTitleBottom`) + 容器 (`surface.container`, `shape.group`, 描边, 阴影 `elevation.card`). 经典与 Material 3 (平面) 没有容器外观, 只有标题.
- 卡片 (`shape.card`) 用于插件中心网格, 发行历史, 组件画廊. 卡片的选中态用 `surface.selected` 加 `accent.primary` 描边, 不只靠颜色 (加勾选标记).
- plugin-center 的输入 (Q202): 插件中心经典保持 "细线缩进" 的多列列表 (横线左右各缩 16dp, 竖线上下各缩 12dp, 单列通栏); "卡片网格" 由新风格提供: 手机 2 列, 平板按 `ColumnGridDividers` 的列数规则, 卡片含图标 (38dp), 名称, 版本, 两行描述与一个主操作. 预览页的 "插件中心" 页有两种画法.

### 5.5 设置行

- Material 3 按插件设置规范第 4 节: 24dp 页面留白, 单行 56dp, 双行 72dp, 有图标时文字起点 64dp, 标题与摘要间距 4dp, 箭头与文字间距 16dp, 组内 1dp 淡分隔线; 开关行不同时显示箭头.
- 经典现状: 最小高 52dp, 标题 15sp `day_night_full`, 摘要 12sp `day_night_alpha_60`, 分组标题 13sp 加粗 (主题色调到 3.2), 行间没有可见分隔线 (`dividerHeight 0dp`).
- 其他新风格沿用 Material 3 的结构, 只换 token. "界面风格" 一行位于 "夜间模式" 与 "主题色" 之间 (Q21), 摘要写当前风格名.

### 5.6 按钮

- 三种: 主按钮 (填充 `accent.primary`, 文字 `content.onAccent`), 次按钮 (Material 3 / 玻璃为 `accent.container` 色调填充, 终端与撞色为描边), 文字按钮 (`accent.primary`). 高 40dp, 触控 48dp, 圆角 `shape.button`, 文字 `type.button`, 不强制大写.
- 对话框按钮按语义取 `action.*` (经典沿用 `dialog_button_*`).
- 终端: 1dp 线框直角. 撞色: 2.5dp 墨色描边加 3dp 硬阴影, 主按钮 popB 填充.

### 5.7 悬浮按钮

- 56dp (`size.fab`), 底色 `accent.fab`, 图标 `accent.onFab` 26dp, 圆角 `shape.fab`, 阴影 `elevation.fab`; 边距 16dp.
- 经典现状: 圆形, colorAccent 调到对比度 1.15, 透明度 0.9, 图标按亮度取 `fab_tint_*`. 展开菜单的标签 (2dp 圆角, `floating_action_menu_label_bg`) 随风格换成 `surface.menu` 与 `shape.chip`.
- 玻璃: 主题色 58% 加实时模糊, 1dp 白色 50% 描边; 2 档改为 22% 加折射与上下内阴影. 终端: 空心方块. 撞色: popC 填充加硬阴影.

### 5.8 抽屉

- 宽 `size.drawerWidth` (不超过屏宽减 56dp), 底色 `surface.drawer`, 内容侧两个角 `shape.drawer`, 阴影 `elevation.drawer`.
- 经典现状: 288dp, 没有头部, 分组标题 12sp, 条目最小高 43dp / 14sp, 分组之间 1.5dp 分隔, 底栏 4 个按钮 (图标 17 / 18 / 20 / 20dp, 小修候选).
- 新风格加头部 (logo 46dp + 名称 + 版本): Material 3 用 `accent.container`; 玻璃半透明 logo; 终端线框 logo; 撞色 popB 头部.

### 5.9 标签页

- 高 44 - 48dp, 文字 14sp / 500, 指示条 `accent.indicator` 高 `size.tabIndicator`.
- 经典: 指示条 2dp 通宽, 颜色按主题色亮度取 `tab_*_dark` / `tab_*_light`. Material 3: 3dp, 宽为标签的 36%, 上两角 3dp. 玻璃: 选中标签后面一枚胶囊 (`accent.indicator`). 终端: `[文件]`. 撞色: 5dp 方头条, 宽 60%.

### 5.10 输入框

- 标签 12sp `content.secondary`, 输入区最小高 44dp, 光标与焦点 `accent.primary`; 错误时边框与提示用 `state.error`, 不清空草稿.
- 经典现状: AppCompat 下划线式, hint 对比度 3.6, 光标与下划线 2.3. Material 3: outlined 4dp. 玻璃: `surface.containerHigh` 填充加 1dp 高光, 14dp. 终端: 1dp 线框直角. 撞色: 2.5dp 描边 10dp.

### 5.11 开关, 复选, 单选

- 状态用形状与颜色同时表达 (勾, 圆点, 滑块位置), 不只靠色相; 禁用态有独立的填充与文字色.
- 经典现状: SwitchCompat (滑块 2.3, 轨道 3.6), 复选 / 单选选中 2.3, 未选中 1.9 加 0.6 透明度; 少数控件不跟主题色 (小修候选).
- Material 3: 52 x 32dp 轨道, 关闭时 16dp 滑块加 2dp 描边, 打开时 24dp. 玻璃: 46 x 28dp 胶囊, 白色滑块带阴影. 终端: `[on]` / `[off]`, `[x]`, `(*)`. 撞色: 9dp 圆角方轨, 方滑块, popB 填充.

### 5.12 进度

- 水平: 高 4dp (玻璃 6dp, 撞色 12dp 带描边), 前景 `accent.progress`, 轨道 `accent.progressTrack`. 圆形: 3dp 线宽. 终端画成字符块.
- 经典现状有平台 ProgressBar 与 MaterialProgressBar 两套 (小修候选); 对话框进度色是主题色对灰轨道调到 2.3.

### 5.13 菜单

- 弹出菜单与溢出菜单: 底色 `surface.menu`, 圆角 `shape.menu`, 阴影 `elevation.menu`, 条目高 48dp, 文字 14.5sp, 选中条目 `surface.selected`; 距锚点 5dp.
- 经典现状: 溢出菜单 AppCompat 默认背景, 条目底 `item_background`; 路径菜单 4dp 加 elevation 3dp; 气泡菜单 16dp. 编辑器的菜单不随风格 (Q15).
- 玻璃: 18dp, 0.56 不透明度加实时模糊. 终端: 1dp 实线框. 撞色: 2.5dp 描边, 12dp.

### 5.14 对话框

- 居中, 左右至少 24dp, 最大宽 560dp (经典现状 356dp), 高度不超过窗口约 85%, 只有内容区滚动, 标题与按钮保持可见 (插件设置规范第 8 节).
- 底色 `surface.dialog`, 圆角 `shape.dialog`, 标题 `type.dialogTitle`, 正文 `type.body`, 按钮按 `action.*`.
- 经典: MaterialDialogs 现状 (#FFFFFF / #424242, 2dp, 标题 20sp, 正文 16sp, 按钮 14sp 高 48dp). 新风格是逐个改写的 Compose 对话框 (D6, T7).
- 玻璃: 窗口内对话框 0.56 加实时模糊 (1 档), 26dp; 跨窗口的对话框按第 6.4 节. 终端: 反色标题条, 1dp 实线框. 撞色: popC 标题条加 2.5dp 分隔, 7dp 硬阴影.

### 5.15 提示条

- 底色 `surface.snackbar` (反色), 文字 `content.onSnackbar`, 操作按钮用反色上可读的强调色 (Material 3: HCT tone 80 / 40), 圆角 `shape.snackbar`, 距底 16dp.
- 经典现状: 大多是没有定制的 Snackbar (#323232, 直角), 两处自定义布局 (`snackbar_custom.xml`) 的操作按钮用 colorAccent.

### 5.16 徽标

- 计数徽标: 高 20dp, 最小宽 20dp, 11sp 粗体, 底色 `state.error` (撞色 popC 加描边). 文字徽标 (插件中心的 "需要关注", "可更新"): 12sp, 由 `accent.container` 或语义色填充.
- 经典现状是纯文字 (可更新为字面量 #03A5EF) 与 100dp 胶囊; 新风格统一用 `shape.chip`.

### 5.17 空状态

- 居中: 48dp 图标 (透明度 0.7) + 14sp 文字 (`content.secondary`, 行距 1.5) + 可选按钮, 左右 24dp.
- 经典现状有 4 种文字色与 3 种内边距 (小修候选).

### 5.18 宿主悬浮窗 (Q15)

- 范围: 录制控制条, 悬浮控制台, 圆形悬浮按钮与圆形菜单, 布局检查器的搜索栏与面板. 编辑器外框不随风格.
- 底色 `surface.floating`, 圆角 `shape.floating`, 描边 1dp (`outline.border`), 阴影 `elevation.floating`.
- 玻璃: 悬浮窗是独立系统窗口, 只有 `WindowManager.isCrossWindowBlurEnabled()` 为真时才半透明 (0.92 加 `setBackgroundBlurRadius` 40dp), 否则用不透明底色; 监听该状态的变化 (省电模式会关闭).
- 经典现状: 录制控制条 22dp 圆角加 1dp 描边, 悬浮控制台 12dp 圆角 (标题栏 #CC181818, 内容 #99262626), 圆形菜单 42dp.

### 5.19 发行历史

维护者 2026-11-17 的要求: 两套 UI 都保留. 经典用现有的可折叠页面 (每个版本一张卡片, 折叠头 18 x 12dp 箭头, 版本号 16sp 粗体, 日期与条目数); Material 3 与其他新风格用 M3 发行历史页的结构 (版本标题, 日期, 带分类标签的条目, 不折叠), 按各自 token 着色. 预览页的 "发行历史" 页有两种画法.

## 6. 玻璃

### 6.1 档位

| 档 | 内容 | 系统 | 选择 |
| --- | --- | --- | --- |
| 0 | 背景层只预模糊一次; 面板只画模糊切片, 不做实时模糊; 顶栏 0.84 不透明 | Android 7.0+ | 全部设备的基线, 也是 1 档的回退 |
| 1 | 顶栏, 悬浮按钮, 抽屉, 对话框, 菜单实时模糊下方的内容 (窗口内) | Android 12+ | 按设备自动开启; 中低端 1/4 降采样; 连续错过帧截止时间退回 0 档 |
| 2 | 1 档之上, 悬浮按钮与对话框边缘加折射, 面板加高光描边 | Android 13+ | 跟随 1 档, 只用于小元素 |

列表卡片在所有档位都只画背景层的模糊切片, 不做实时模糊 (research-01 的实现要点).

### 6.2 背景层 (D8)

- 主题色渐变 (默认): 第 2 节的三个色标叠成五层径向渐变, 亮色底 #F1F3F7, 暗色底 #0A0C10.
- 内置图: 随宿主发布的若干张, 不做可下载资源.
- 相册自选: 用户选图后宿主保存一份缩放后的副本 (长边不超过屏幕长边).
- 系统壁纸: Android 13 起需要 "所有文件访问" 权限, 未授权或动态壁纸取不到画面时回退到主题色渐变, 并在设置里说明原因.
- 图片来源在暗色模式下叠 36% 的 #06080E 暗化.

### 6.3 参数

| 参数 | 取值 | 来源 |
| --- | --- | --- |
| 面板底色 | 主题色在 OKLab 中混入 #FFFFFF (亮 14%) / #161920 (暗 18%); "降低透明度" 时为中性 #FFFFFF / #1C1F26 | glass-spike 的中性底色 + Q32 B |
| 面板不透明度 | 0.42 (容器), +0.12 (抽屉), +0.14 (对话框, 菜单, 高一级容器) | glass-spike |
| 背景预模糊 | sigma 20dp; 缩到 1/10 后三遍盒式模糊; 饱和度 1.7 | glass-spike Backdrop |
| 实时模糊 | 顶栏 sigma 20dp, 抽屉与对话框 x1.3, 菜单 x1.2; 2 档对话框 x0.8 加折射 | glass-spike |
| 边缘高光 | 1dp, 亮 60%, 暗 14% 白 | glass-spike |
| 圆角 | 卡片 22dp, 对话框与抽屉 26dp, 菜单 18dp, 悬浮按钮圆形 | glass-spike |
| 折射 (2 档) | 悬浮按钮 bezel 18dp 强度 16dp, 对话框 22dp / 26dp | glass-spike |

### 6.4 降低透明度, 省电与独立窗口

- 设置里提供 "降低透明度": 面板完全不透明 (亮 #FFFFFF, 暗 #1C1F26), 不画背后内容, 没有模糊开销; 省电模式下自动按此显示.
- 独立窗口 (宿主悬浮窗, 跨窗口的对话框): 支持跨窗口模糊时不透明度至少 0.92; 不支持时完全不透明 (底色仍是面板色). 原因: XQ-AT72 不支持, 半透明窗口与后面的文字叠在一起无法阅读; 支持的设备上模糊强度也不一致 (research-01 结论 5).

### 6.5 插件侧的背景 (Q19 B)

缩略图的尺寸与格式, 传输方式, 下发哪些来源, 隐私开关与第三方插件由 ui-theme-p0-inventory 登记为 Q41 - Q45 (P6.1 开工前出题). 这里只写设计侧的约束, 供出题时对照:

- 主题色渐变: 插件按同一规则与种子自己生成 (第 6.2 节), 不需要位图.
- 显示方式: 插件把背景层整体按模糊后的样子显示, 卡片之间的间隙也是模糊的 (宿主的间隙是清晰背景, 插件不必一致). 不要把低分辨率缩略图当清晰背景铺满: 长边 256 px 放大到全屏明显发虚 (预览页玻璃的 "插件" 选项可以对比几种做法).
- 分辨率下限: 模糊后的位图不低于窗口的 1/10. 宿主 0 档自己就是在这个分辨率上模糊后放大显示的 (1080 x 2400 竖屏约 108 x 240), 所以 Q41 的三个选项都满足.
- 宽高比: 插件按自己的窗口 cover 居中裁剪. 竖屏时与宿主一致. 横屏与分屏时, 如果下发的是按宿主竖屏窗口裁过的位图 (Q41 A 的现成位图), 只用到中间一段, 放大倍数约为竖屏的 2.2 倍; 位图已经模糊, 观感差别小, 可以接受. 要横竖屏一致, 就下发按原图宽高比, 未裁剪的位图, 短边不低于屏幕长边的 1/10 (约 240 px).
- 颜色与压缩: sRGB, 不需要 alpha. 模糊后的图没有细节, 有损 (质量 80) 与无损压缩看不出差别, 格式按 Q41 的体积定.
- 暗色: 图片来源叠 36% 暗化 (第 6.2 节). 契约写明下发的是暗化前还是暗化后的位图, 避免插件叠两次.
- 背景更换: 插件拿到新版本后淡入 200ms, 不闪白; 加载前用平均色 (Q41 A 附带) 做占位底色.
- 设计侧观察 (供 Q41 / Q44 参考, 不在本卡决定): 下发已经模糊的位图, 原图细节不可还原, 交给插件的信息更少, 插件也省去模糊计算; 代价是插件不能自己改模糊强度.

### 6.6 验收

P1.7 的真机组件画廊是 "玻璃效果是否达到预期" 的检查点 (在大规模迁移页面之前), 至少覆盖 research-01 的 5 台设备与四种背景来源, 并单独看独立窗口在支持 / 不支持跨窗口模糊时的样子.

## 7. 终端字体 (Q18)

宿主现在没有打包等宽字体 (只有 `assets/fonts/droid_sans.ttf` 190,776 B 与打包应用的 `roboto_medium.ttf`); Ace 编辑器的内置 Iosevka 不在宿主里. 候选取自 AutoJs6-Shared-Assets 的 `ace-fonts` (已审计许可与字符覆盖, 编辑器字体下载目录里都有). 体积是 2026-11-21 把 woff2 转为 TTF 实测, APK 增量按 zlib 9 级压缩估算; 拉丁子集 = Basic Latin, Latin-1, Latin Extended-A, 通用标点, 箭头, 制表符. 只量了 Regular, Bold 体积相近.

| 字体 (版本) | 许可 | 保留字体名 | 完整 TTF (APK 增量) | 拉丁子集 TTF (APK 增量) | 说明 |
| --- | --- | --- | ---: | ---: | --- |
| JetBrains Mono 2.304 | OFL-1.1 | 无 | 266 KB (125 KB) | 125 KB (56 KB) | 推荐. 小字号清晰, 0 / O, 1 / l 易辨, 有制表符; 编辑器字体目录里已有同款, 与编辑器观感一致; 没有保留字体名, 子集化后可保留原名 |
| IBM Plex Mono 2.005 | OFL-1.1 | "Plex" | 167 KB (69 KB) | 82 KB (33 KB) | 最小. 人文风格, 终端感稍弱; 子集化属于修改, 须改名 |
| Source Code Pro 2.042 | OFL-1.1 | "Source" | 203 KB (98 KB) | 79 KB (38 KB) | 子集化须改名 |
| Noto Sans Mono 2.003 | OFL-1.1 | 无 | 344 KB (177 KB) | 51 KB (27 KB) | 字符最全, 子集很小, 字形偏宽 |
| Cascadia Code 2407.024 | OFL-1.1 | "Cascadia Code" | 568 KB (218 KB) | 121 KB (53 KB) | 子集化须改名 |
| Inconsolata 3.000 | OFL-1.1 | 无 | 105 KB (51 KB) | 60 KB (30 KB) | 较窄, 小字号偏细 |
| 系统 monospace | - | - | 0 | 0 | 不增加体积; 各设备观感不一, 部分 ROM 没有等宽粗体 |
| Maple Mono CN / Sarasa Mono SC Nerd | OFL-1.1 | - | 18,075 KB / 27,997 KB | - | 带中文的等宽字体, 体积过大, 不考虑 |

选项 (看板 Q18, 维护者选 A):

- A (推荐, 2026-11-21 已决): 内置 JetBrains Mono 拉丁子集, Regular 与 Bold 两个字重, APK 约 +112 KB (2 x 56 KB), 中文回落系统字体. 随包附 OFL 许可文本并登记到 "关于 > 开源许可".
- B: 内置 IBM Plex Mono 拉丁子集, 约 +66 KB, 子集须改名 (例如 "AutoJs6 Plex Mono" 不可用 "Plex", 需另取名).
- C: 系统 monospace, 0 KB, 观感各设备不一.
- 共同的后续问题 (P6.1 再定, 不阻塞): 共用主题库给插件用终端风格时, 每个插件各带一份字体 (+约 112 KB), 或由宿主经契约 v2 提供字体文件.

## 8. 经典小修候选 (供 P4.2)

D3 / D9 允许经典顺带小修并全面 token 化. 下面的不一致之处在本卡不改, P4.2 开工前请维护者逐条确认 (每处差异要人工确认, 见 brief 第一轮 Q3). 路径缩写: `A/` = `app/src/app/`, `M/` = `app/src/main/`.

1. 悬浮按钮外边距: 主页等 4 处写字面量 16dp (`A/res/layout/activity_main.xml` 等), 只有日志页用 `@dimen/fab_margin`.
2. 悬浮按钮布局里的 `android:tint` (5 处) 被 `ThemeColorFloatingActionButton` 覆盖, 不起作用; `activity_display_scrollable_content.xml` 用原生 FAB, 不跟主题色.
3. popupTheme 有三种 (`PopupMenuTheme`, `AppTheme.PopupOverlay`, `MtAppTheme.PopupOverlay`).
4. 列表分隔线粗细与颜色各异: 文件行 1px `?android:divider`, 任务列表 2px `@color/divider` 带缩进, 多选工具栏 1dp `day_night_alpha_20`, 备份界面 1px 前景 alpha 32, 抽屉 1.5dp.
5. 相邻文件行上下各有一条 1px 线, 相接处可能叠成 2px (需上机确认).
6. 列表起始内边距: 文件行 8dp, 目录卡片 3 + 16dp, 分组箭头 9dp, 路径栏 8dp, 设置行 16dp, 抽屉分组 15dp.
7. 主 / 副字号: 文件, 任务, 抽屉 14 / 11sp; 回收站与历史版本 16 / 12sp; 设置 15 / 12sp; 插件中心 16sp 粗体 / 13 / 12sp.
8. 卡片 elevation 0.618 / 0.97 / 1dp 混用, 圆角 2 / 4 / 6dp 与库默认混用.
9. 空状态文字色有 4 种 (`text_color_primary_alpha_70`, `day_night_alpha_60`, `text_color_secondary`, `?android:textColorSecondary`), 字号 14 / 13sp, 内边距 24 / 32 / 16dp.
10. 抽屉底栏 4 个图标 17 / 18 / 20 / 20dp, 各自的 translationY 不同.
11. 胶囊圆角写法 100dp 与 999dp 两种; 插件中心的 #03A5EF 是字面量, 重复 4 处, 没有颜色资源.
12. 弹出菜单圆角: 路径菜单 4dp 加 elevation 3dp, 气泡菜单 16dp, 编辑器 4dp, 溢出菜单 AppCompat 默认.
13. 不跟主题色的控件: `SwitchMaterial` (`dialog_new_key_store.xml`), 原生 CheckBox (`item_trash.xml`, `item_revision.xml` 等), 原生 RadioButton (`dialog_plugin_center_sort.xml` 等).
14. 水平进度条两套实现 (平台 ProgressBar 与 MaterialProgressBar).
15. 悬浮窗圆角两档 22dp / 12dp, 页内控制台直角.
16. 红色有多处取值: `editor_encoding_risk_error` (md_red_600 / md_red_400), `console_view_error` #C62828, `dialog_button_caution` #FF3D00 / #E57373, `trash_expiring_soon` #D84315 / #FF8A65, `layout_hierarchy_window_node_bounds` #D32F2F / #FF6659; `dialog_button_error` 与日志的 warn 却是蓝色. 建议统一到 `state.*` 与 `action.*` 两组, 保留现有语义.
17. 没有统一的禁用文字色与焦点环 (经典的 `content.disabled`, `outline.focus` 为 null).
18. `md_blue_gray_200` 在宿主里是 #B0BBC5, Material 标准值是 #B0BEC5 (疑似笔误, 影响暗色的 `dialog_button_advanced_settings`).
19. 设置页的 `divider_app_settings_list` 暗色 #737B8A 明显偏亮, 但 `dividerHeight 0dp` 使它不可见; 若 P4.2 打开设置行分隔线, 先改这个值.
20. 未被引用的资源可清理: `pref_divider.xml`, `drawer_header_shadow.xml`, `bg_label_root_permission.xml`, 6 组 `dialog_progress_*_{act_btn,bg_tint,tint}` 颜色.

## 9. 待决事项 (本卡登记, 编号 Q30 - Q39)

| 编号 | 问题 | 选项 (推荐项在前) | 影响 | 状态 |
| --- | --- | --- | --- | --- |
| Q18 | 终端风格的等宽字体 | 见第 7 节: A JetBrains Mono 拉丁子集 / B IBM Plex Mono 拉丁子集 / C 系统 monospace | P1.2 | 已决 (2026-11-21 14:20, 维护者选 A) |
| Q30 | Material 3 的列表形态 | A 平面列表 (与插件设置页一致) / B 分段卡片 | P1.3, P3.9 | 已决 (2026-11-21 14:30, 维护者选 A, 推荐项) |
| Q31 | 撞色风格的字体 | A 系统字体加粗 (0 KB) / B 内置 Space Grotesk (只含拉丁字母, 三个字重 APK 约 +102 KB) | P1.2 | 已决 (2026-11-21 14:20, 维护者选 B, 非推荐项) |
| Q32 | 玻璃面板底色 | A 中性 (真机验证的基线) / B 主题色轻染 (OKLab 混入主题色, 亮 14%, 暗 18%) | P1.2, P1.5 | 已决 (2026-11-21 14:20, 维护者选 B, 非推荐项) |
| Q33 | 终端风格的强调色 | A 跟随主题色 (HCT) / B 固定荧光绿 (#127A2E / #4AF626) / C 固定琥珀 (#8A5300 / #FFB000) | P1.2 | 已决 (2026-11-21 14:20, 维护者选 A, 推荐项) |

Q31 B 与 Q32 B 是非推荐项, 后续条目不要建议改回. Q34 - Q39 未用.

## 10. 维护者确认记录

- 2026-11-21 14:20 (预览页第 1 版): 玻璃方向确认, 面板改为主题色轻染 (Q32 B); 终端方向确认, 字体 JetBrains Mono (Q18 A), 强调色跟随主题色 (Q33 A); 撞色方向确认, 字体改为内置 Space Grotesk (Q31 B). 随后发布第 2 版 (这两项设为默认; 撞色用到 400 / 500 / 700 三个字重, 体积由 +67 KB 更正为约 +102 KB).
- 2026-11-21 14:30 (预览页第 2 版): Material 3 列表形态按平面列表 (Q30 A); 五套风格方向定稿, 细节在 P1.7 真机组件画廊时再调.
