# P12 证据: 对话框默认按钮色跟随主题色 (2026-11-29, mc-dialog-buttons)

条目: ROADMAP P12.1 - P12.3 (附录 A Q20, Q26 - Q34). 本批派生 T90 - T95; Q26 - Q33 已由维护者决定, 待确认的只有 Q34 (已按推荐先行). 提交见 ROADMAP P12 各条.

## 1. 规则 (维护者 2026-11-29 确认)

| 按钮 | 颜色 | 出处 |
| --- | --- | --- |
| 没有指定颜色, 对话框只有一个按钮 (任何位置, 包括单独的 "取消") | 主题色 | Q20, Q28 |
| 没有指定颜色, 对话框有多个按钮: Positive, Neutral | 主题色 | Q20, Q28 |
| 没有指定颜色, 对话框有多个按钮: Negative 位置的 "取消" | 默认蓝色 (`android:colorAccent`, #03A9F4) | Q20 |
| 没有指定颜色, 对话框有多个按钮: Negative 位置的关闭, 返回, 停止等 | 主题色 | Q27 |
| 代码显式指定了颜色 (含 `dialog_button_default`, 语义色, 编辑器配色, 建好后直接设在按钮上的颜色) | 不变 | Q20, Q26, T90 |
| 脚本的对话框 (`dialogs.alert` 等, `dialogs.build`) | 不变 (默认蓝色或脚本指定的颜色) | Q30 |
| 打包应用的内置对话框 | 同宿主的规则, 主题色取打包应用的 (默认 #263238) | Q31 |
| 不用内嵌对话框库的宿主对话框 6 处 (Agent 授权 3, 调色盘, 打包应用的存储提示, 时间选择器的按钮) | 同一规则 | Q32 |
| 对话框里按钮以外的默认蓝 (复选框, 单选, 输入框, 进度条, 链接) | 本卡不动, 另开卡片跟随主题色 | Q33 |

主题色在对话框背景上的对比度不足 4.5:1 时, 用内嵌库里原有的修正 (向黑或白混合到刚好达标, Q29). 以两个主题色为例:

| 源色 | 白色背景 (#FFFFFF) | 深色背景 (#424242) |
| --- | --- | --- |
| 主题色 #FFDEAD (宿主默认) | #86745B (原 1.29:1, 修正后 4.50:1) | #FFDEAD (7.80:1, 不用修正) |
| 主题色 #263238 (打包应用默认) | #263238 (13.16:1, 不用修正) | #AAAFB1 (原 1.31:1, 修正后 4.53:1) |
| 默认蓝色 #03A9F4 ("取消") | #027EB6 (原 2.63:1) | #32B9F6 (原 3.82:1) |

## 2. 清点 (P12.1)

- 脚本: `py -3.12 -I tools/multi-column/dialog_button_inventory.py [--rev REV] [--out FILE.md] [--json FILE.json]` (约 6 秒), 静态分析宿主 (`app/src/main`, `app/src/app`, `app/src/inrt`, `debug`, `release`) 与 `modules/` 里用 `MaterialDialog.Builder` 及其子类构造的对话框, 按颜色来源, 按钮位置与按钮数量分类. 完整清单 (出处, 按钮文字) 见 [P12-dialog-buttons-inventory.md](P12-dialog-buttons-inventory.md), 在基线 `1fb33b66d` 上生成.
- 结果: 511 处构造, 191 个文件, 923 个按钮, 无法归属的调用 0.

| 代码里的颜色 | 对话框的按钮数 | Positive | Negative (取消) | Negative (其他) | Neutral |
| --- | --- | ---: | ---: | ---: | ---: |
| 未指定 | 一个 | 27 | 17 | 5 | 3 |
| 未指定 | 两个及以上 | 56 | 62 | 15 | 18 |
| `dialog_button_default` | 一个 | 51 | 8 | 14 | 2 |
| `dialog_button_default` | 两个及以上 | 24 | 174 | 32 | 10 |
| 其他颜色 | 一个 | 18 | 4 | 11 | 2 |
| 其他颜色 | 两个及以上 | 255 | 8 | 21 | 86 |

- 未指定颜色的按钮共 203 个: 宿主 168, 编辑器 13 (颜色由编辑器配色指定), 脚本 5 (`dialogs.*`), 内嵌库自带的 prefs / color / folderselector 17 (宿主没有用到).
- 宿主的 168 个里, **跟随主题色的 112 个** (单按钮 42: Positive 20, Negative "取消" 16, Negative 其他 3, Neutral 3; 多按钮 70: Positive 47, Negative 其他 9, Neutral 14), **保持蓝色的 56 个** (多按钮, Negative "取消").
- 没有清点成单独一处的: 设置页的列表与输入类对话框共用 `MaterialDialogPreference` 等封装, 各算一处构造; 按钮在打开期间换文字的 16 处 (`setActionButton`), 建好后设颜色的 5 处, 由 T92 处理.
- 不用内嵌库的: AlertDialog 7 处 (其中调色盘在 `modules/color-picker`), 框架的 TimePickerDialog 1 处.
- 边界情形, 选项与维护者的选择见 ROADMAP 附录 A Q26 - Q33 (2026-11-29 21:4x, 两轮 8 题).

## 3. 实现 (P12.2)

- 一处实现 (T91): 内嵌库 `modules/material-dialogs` 新增 `DefaultActionColorProvider` 接口与 `MaterialDialog.setDefaultActionColorProvider`; `DialogInit` 只对没有指定颜色 (`*ColorSet == false`) 的按钮询问它, 返回 null 时仍用原来的强调色. 宿主的 `theme/dialog/DialogActionColors.kt` 实现规则, `App.onCreate` 在主题色初始化之后安装 (各进程, 打包应用相同). 没有逐处改宿主的 112 个按钮, 没有改 `ColumnsDialog.kt`.
- 生效时机: 构造时取当时的主题色, 所以改主题色之后新开的对话框立即是新颜色; 已经打开的对话框保持原色 (之后它的按钮换文字或可见性时会按当时的主题色重新计算).
- 打开期间的变化 (T92): 按钮的文字或可见性改变时重新判定 ("取消" 换成 "返回", 另一个按钮隐藏后只剩 "取消" 等); 直接设在按钮上的颜色之后不再被默认值覆盖.
- 对比度 (T93): 原有修正提取为 `internal/ActionColorContrast` (纯计算), 结果与此前相同.
- AlertDialog 与时间选择器 (T94): 显示之后用 `DialogActionColors.applyTo`, 对比度相对对话框实际绘制的背景 (取窗口背景中心的像素), 取不到时才用主题的 `colorBackgroundFloating`. 起因: 设备测试发现, 应用的夜间模式与系统不一致时, AppCompat 会在显示过程中改掉上下文的资源, 只看主题会把深色背景当成白色, 深色主题色的文字就看不清. 保持蓝色的 "取消" 与此前一样不做修正.
- 其余部分不变: `widgetColor`, `linkColor`, 标题与正文的颜色不经这里.

## 4. 单测 (JVM)

`DialogActionColorsTest` 7 例: 单按钮, 多按钮与 Negative 位置的取消, "取消" 的识别 (语言, 大小写, 空格, 相近文字), 对比度修正 (维护者在 Q29 看到的值, 8 个颜色 x 7 个背景全组合达标且不过度, 不用修正时原样), 半透明色. 按钮文字与可见性在运行时的变化要真实的按钮, 由设备测试核对.

`DefaultActionColorTest` 1 例: 三个按钮各自是否指定颜色的 8 种组合里, 取默认颜色的正是没有指定颜色的按钮 (代码指定的颜色始终优先, 与其他按钮无关).

`testAppDebugUnitTest` (上述两类, `StaticReferenceGuardTest`, `CallableSurfaceCompatibilityTest` 与名字含 Dialog / ThemeColor / MultiColumn 的类等) 在合入 P11 之后的基线 `9c24b17a8` 上: 39 类 151 例, 0 失败; `testInrtDebugUnitTest` (打包应用, 名字含 Dialog 的类与上述两类; 在 `1fb33b66d` 上): 13 类 35 例, 0 失败.

## 5. 设备测试 (模拟器, 没有使用真机)

构建: 隔离克隆 `E:/.cache/mc-dialog-buttons-host`, 经构建闸门在工作机上构建. 下表 "终版" 为合入 P11 (双指缩放方向) 之后的基线 `9c24b17a8` 加 P12.2 的提交 (构建 05), "前版" 为基线 `1fb33b66d` 加同样的实现 (构建 01 - 04, 差别见表后). 模拟器都在工作机上只读启动, 没有使用真机.

| 测试 | 设备 | 结果 |
| --- | --- | --- |
| `DialogActionColorsDeviceTest` (新, 15 例) | AVD_API_33, 终版 | 15 / 15 |
| 同上 | AVD_API_24, 前版 (构建 04) | 13 / 15, 2 例跳过 (窗口截图 PixelCopy 需要 API 26) |
| `DialogActionContrastDeviceTest` | AVD_API_33 终版, AVD_API_24 前版 | 5 / 5, 5 / 5 |
| `ColumnsDialogDeviceTest` | AVD_API_33, 终版 | 11 / 11 |
| `InrtStorageDialogDeviceTest` (加了颜色断言), 宿主包 | AVD_API_33, 终版 | 2 / 2 |
| 同上, 打包应用模板包 (`org.autojs.autojs6.inrt`, 主题色为默认的 #263238) | AVD_API_33, 前版 (构建 03) | 2 / 2 |
| `InfoDialogInstrumentationTest` | AVD_API_33, 前版 (构建 04) | 6 / 6 |
| `HostUiSmokeDeviceTest`, `HostPagesSmokeDeviceTest` | AVD_API_33, 前版 (构建 02) | 1 / 1, 1 / 1 |
| `EditorE4FixesDeviceTest` | AVD_API_33, 前版 (构建 02) | 7 / 13, 6 例按条件跳过 |
| `ExplorerRenameDialogMenuInstrumentationTest`, `ExplorerThemeColorCheckBoxDeviceTest` | AVD_API_33, 前版 (构建 02) | 3 / 3, 3 / 3 |
| `PluginHostVersionPromptDeviceTest`, `PluginCenterUpdateEntriesDeviceTest` | AVD_API_33, 前版 (构建 02) | 3 / 4, 4 / 5 (各 1 例按条件跳过) |
| `ThemeColorTextInputLayoutFormShotsDeviceTest` | AVD_API_33, 前版 (构建 02) | 3 / 3 |
| `PluginCenterColumnsDeviceTest`, `PluginCenterMultiSelectDeviceTest`, `PluginCenterRowStateDeviceTest`, `PluginCenterRowPolishDeviceTest`, `PopupOverlayDisabledItemsDeviceTest`, `LogActionModeBarDeviceTest`, `ExplorerPanesDeviceTest` | AVD_API_33, 前版 (构建 01) | 7 / 7, 11 / 11, 6 / 6, 7 / 8 (1 例跳过), 5 / 5, 3 / 3, 11 / 11 |

- `DialogActionColorsDeviceTest` 每例都在 2 个主题色 (#FFDEAD, #263238) x 日间 / 夜间共 4 种情形下核对: 三个验收对话框; 单独的 Positive / Negative "取消" / Neutral; Negative 不是 "取消"; "取消" 在 Positive; 三种资源的 "取消"; 打开期间换文字, 隐藏, 清空文字; 直接设在按钮上的颜色; 输入框隐含的 "确定"; 主题色变化后新开的对话框; 脚本的两种 builder; 编辑器配色; 框架与 AppCompat 的 AlertDialog, 时间选择器, 调色盘 (背景以窗口截图的像素为准).
- 各构建的差别: 构建 02 起 `applyTo` 按实际绘制的背景取色; 构建 04 起 `DialogInit` 的 "没有指定颜色" 判断提取为 `takesDefaultColor` (行为不变); 构建 05 只多出 P11 的三笔提交.
- 环境所致, 与本卡无关的失败: `RuntimeDeviceDialogsDeviceTest` 0 / 5 (AVD 上的 Node.js 插件过旧, 没有 `screen_recorder` 等模块, 也没有装 Bun 插件, 对话框没有出现), `NodeAppDialogExpansionInstrumentationTest` 1 / 2 (要求无障碍服务已启用). 两者走的 `NodeDialogs` / `RuntimeWebActionActivity` 按 Q32 没有改动. 模拟器长时间运行后 `HostUiSmokeDeviceTest` 曾两次停在关于页 (系统界面进程占满 CPU, 一次 ANR), 重新启动模拟器后通过.
- 没有验证: 真机 (卡片要求只用模拟器).

截图 (由 `DialogActionColorsDeviceTest -e dialogActions.screenshots true` 生成, 每行从左到右: 主题色 #FFDEAD 日间, #263238 日间, #FFDEAD 夜间, #263238 夜间):

- [P12-dialog-buttons-acceptance.png](P12-dialog-buttons-acceptance.png): "多栏显示" 对话框 (单按钮 "关闭"), Negative 是 "取消" 的三按钮对话框 ("取消" 保持蓝色), 显式语义色的对话框 (四种情形颜色相同, 不随主题色变).
- [P12-dialog-buttons-alerts.png](P12-dialog-buttons-alerts.png): 框架 AlertDialog, AppCompat AlertDialog, 框架时间选择器. AppCompat 夜间两格里正文是深色, 是测试所用上下文的夜间模式与应用不一致造成的 (见第 3 节 T94), 正是用来核对按钮取色是否可靠的情形, 应用里不会这样搭配.

观察 (不属于本卡): "多栏显示" 对话框的单选按钮在深色背景 + 深色主题色 (如 #263238) 下很暗, 是此前就有的着色方式, 与按钮无关.

## 6. 插件是否受影响

不受影响. 官方插件里只有 AutoJs4 Runtime 自带一份 material-dialogs, 那是它自己的副本, 没有安装 `DefaultActionColorProvider`, 颜色不变; 其余插件不使用这个库, 也不使用宿主的对话框代码.

## 7. 给 ui-theme 的说明

(本卡没有改 ui-theme 的 roadmap, 看板与笔记.)

- 与 D10 / 红线 3 (脚本对话框外观行为不变) 相容: `dialogs.*` 的两种 builder (`JsDialogBuilder`, `BlockedMaterialDialog.Builder`) 明确排除, 有设备测试. 脚本经 Java 互操作直接 `new MaterialDialog.Builder` 的不在排除之列 (本主题 Q34, 待维护者确认).
- 与 D14 / Q46 (编辑器对话框的颜色取编辑器主题) 相容: `EditorMaterialDialogThemeDelegate` 给三个按钮都显式设了颜色, 默认值不参与, 有设备测试.
- 与 T7 (对话框门面) 的关系: 经典风格由现有 MaterialDialog 渲染时, 自动得到本规则; 门面的其他渲染器要沿用这条规则时, 取 `DialogActionColors.followsThemeColor(which, buttonCount, isCancel)`, 颜色不足 4.5:1 时用 `ActionColorContrast.readable`.
- 与 T13 / P0.5 (经典截图基线) 的关系: 基线重拍时, 没有指定颜色的对话框按钮会由蓝色变为主题色 (112 个按钮, 清单见 P12-dialog-buttons-inventory.md), 属预期差异; 默认主题色 #FFDEAD 下白底上显示为 #86745B.
- 语义色 `dialog_button_*` 的取值没有改; `dialog_button_default` 仍是 #03A9F4, 显式用它的 315 个按钮保持蓝色 (Q26). ui-theme 将来重新定义语义色时, 这 315 个不会自动跟随主题色.
- 对话框的其余默认蓝 (`widgetColor`, `linkColor`) 由另一张卡处理 (Q33), 入口是同一个内嵌库的 `MaterialDialog.Builder` 构造函数.

## 8. 其他检查 (在 `9c24b17a8` 加本批提交上)

- inrt 三门禁 (`tools/size/inrt_gates.py source`): 3 / 3 通过; `tools/memory/static_audit.py --guard --check`: current; `tools/settings/inventory.py --check`: 0 问题 (没有新增设置键, 重新生成的清单只有日期与行号变化, 不提交).
- changelog: v6.8.1 "优化" 一条, 10 种语言; `check_translations.py` (`--record-sync` 之后), `generate_markdown.py --check`, `tools/plugin-center/ascii_punctuation_check.py` 通过. 宿主没有 `ApplicationTextPunctuationTest` (只在插件仓库), 没有新增字符串资源.
