# token 源表草稿 (P0.3)

本目录是 ui-theme 的 token 源表草稿, 供维护者确认五套风格的方向, 以及 P1.1 写生成器时作为输入. 正式源表在 P1.1 移到共用主题库 `KIT/tokens/` (见 roadmap T2), 届时本目录删除或只留跳转说明.

设计规格 (组件, 风格方向, 玻璃, 终端字体, 经典小修候选) 在 `../design-spec.md`. 预览页由这些 JSON 驱动, 源文件在看板笔记目录 (`.claude/boards/notes/ui-theme/theme-preview-v2.html`).

## 文件

| 文件 | 内容 |
| --- | --- |
| `roles.json` | 语义角色清单 (T2 的分组). 五套风格都必须为每个角色给出明暗两套取值 |
| `classic.json` | 经典. `tokens` 是语义角色, `aliases` 是只给经典 View 界面用的组件别名 (逐项保留现有资源, 新风格不需要) |
| `material3.json`, `glass.json`, `terminal.json`, `pop.json` | 四套新风格 (Compose) |
| `verify.py` | 校验: 结构完整, 引用可解析, 经典的取值与宿主现有资源逐项相等 |

## 取值格式

每个 token 是一个对象:

- `"value": v`: 明暗相同; 或 `"light": v, "dark": v`.
- 颜色字面量用 Android 的写法: `#RRGGBB` 或 `#AARRGGBB` (alpha 在前).
- 尺寸带单位: `16dp`, `14sp`, `1px`. 数字不带单位的是比例或倍数 (例如 alpha 0.42).
- `$名称`: 引用本风格 `palette` 里的运行时派生色 (由主题色计算, 见 design-spec.md 第 3 节).
- `{角色}`: 引用同一风格同一明暗下的另一个 token, 例如 `{state.error}`.
- 颜色对象: `{"color": "$seed", "alpha": 0.58}` 给颜色加 alpha; `{"color": "$seed", "contrast": 2.3, "against": "{surface.page}"}` 表示按经典的 `ColorUtils.adjustColorForContrast` 在 HSL 亮度上调整到对比度 (先变亮后变暗, 步长 0.02, 最多 50 步); `{"hct": "#F57C00", "light": 40, "dark": 80}` 表示固定种子色经 HCT 规则取色调 (与主题色无关的状态色).
- `null` 加 `note`: 现状没有对应的统一取值 (只出现在经典, 并进入 design-spec.md 的小修候选).

经典的取值还带来源, 供 `verify.py` 核对:

- `"res": "@color/window_background"`: 按宿主的 `values` 与 `values-night` 解析后比较 (`app/src/main/res`, `app/src/app/res`, `modules/material-dialogs/src/main/res`).
- `"layout": "路径", "attr": "android:layout_margin", "is": "16dp"`: 文件里必须出现 `attr="is"` (不看行号, 免得别人改动同一文件后失效).
- `"code": "路径", "has": "片段"`: 代码里必须出现这个片段.
- `"lib": "appcompat-1.7.1:background_floating_material_dark"`: 库的默认值, 在 Gradle 缓存里找得到对应 aar 时核对, 找不到时记为未核实.
- `"rule": "..."`: 运行时规则 (主题色推送, 按亮度取黑白), 不核对取值, 核对 `code` 片段.

## 校验

```bash
py -3.12 -I docs/ui-theme/tokens-draft/verify.py
```

在宿主仓库根目录运行. 输出每个风格的角色覆盖数, 经典的核对结果 (通过 / 不符 / 未核实), 最后一行是总结; 有不符或缺角色时退出码为 1.
