# P13 证据: 对话框里按钮以外的默认蓝色控件跟随主题色 (2026-11-30, mc-dialog-widgets)

条目: ROADMAP P13.1 - P13.3 (附录 A Q33, Q34, Q36 - Q39). 本批派生 T100 - T105; 没有待确认的事项. 提交见 ROADMAP P13 各条. 按钮的规则见 [P12-dialog-buttons.md](P12-dialog-buttons.md), 本批没有改.

## 1. 规则 (维护者 2026-11-30 确认)

| 控件 | 颜色 | 出处 |
| --- | --- | --- |
| 没有指定颜色的复选框提示, 单选 / 多选列表, 标题菜单的可勾选项 | 选中的跟随主题色, 没有选中的保持灰色 (`colorControlNormal`) | Q33, T101 |
| 没有指定颜色的输入框 | 获得焦点时的下划线, 光标, 选择手柄, 选中文字的底色跟随主题色; 没有焦点时的下划线保持灰色 | Q33, T101, T103 |
| 没有指定颜色的进度条 (水平 / 圆形, 确定 / 不确定) | 跟随主题色 | Q33 |
| 没有指定颜色的正文链接 | 跟随主题色 (与按钮同样的 4.5:1) | Q33, T100, T101 |
| 代码显式指定了 `widgetColor` / `choiceWidgetColor` / `linkColor`, 或建好后直接着色的 | 不变 | Q33 |
| `widgetThemeColor` / `choiceWidgetThemeColor` (76 处) | 已经是主题色, 改为按对话框背景计算, 选中与未选中都至少 3:1; 本来够的不变 | Q37, T104 |
| 自定义内容里没有着色的控件 (输入框 12, 打包页 "固定字段" 复选框 21, 导入部署进度条 1, 调色盘十六进制输入框 1) | 跟随主题色 | Q38, T105 |
| 对话框自定义内容里用 `getThemeColorStateList` 的单选 ("多栏显示", 插件中心排序与筛选, "第 2 栏起的启动目录") | 按对话框背景计算, 同 Q37 | Q37, T104 |
| 脚本的对话框 (`dialogs.alert` 等, `dialogs.build`) | 不变 (默认蓝色或脚本指定的颜色) | Q30, Q33 |
| 脚本经 Java 互操作直接 `new MaterialDialog.Builder` | 同宿主的规则 | Q34 |
| 编辑器的对话框 | 不变 (编辑器配色) | Q33 |
| 打包应用的内置对话框 | 同宿主的规则, 主题色取打包应用的 (默认 #263238) | Q31, Q33 |
| 框架时间选择器的表盘 | 保持蓝色 | Q39 |

对比度: 非文字控件不足 3:1 时用宿主给页面控件着色的算法 (`ColorUtils.adjustColorForContrast`: 保持色相与饱和度, 只改亮度, Q36), 链接不足 4.5:1 时用按钮的算法 (向黑或白混合). 以两个主题色为例:

| 源色与用途 | 白色背景 (#FFFFFF) | 深色背景 (#424242) |
| --- | --- | --- |
| #FFDEAD (宿主默认), 控件 | #D68000 (原 1.29:1, 修正后 3.02:1) | #FFDEAD (7.80:1, 不用修正) |
| #FFDEAD, 链接 | #86745B (4.50:1) | #FFDEAD |
| #263238 (打包应用默认), 控件 | #263238 (13.16:1, 不用修正) | #7592A1 (原 1.31:1, 修正后 3.05:1) |
| #263238, 链接 | #263238 | #AAAFB1 (4.53:1) |
| 修改前的 `widgetThemeColor`, 选中 / 未选中 | #FFDEAD: 2.55:1 / 1.55:1 | #263238: 1.45:1 / 1.1:1 |

修改前的默认蓝 #03A9F4 在白底上是 2.63:1, 在 #424242 上是 3.82:1.

## 2. 清点 (P13.1)

- 脚本: `py -3.12 -I tools/multi-column/dialog_widget_inventory.py [--rev REV] [--out FILE.md] [--json FILE.json]` (约 8 秒). 完整清单 (出处) 见 [P13-dialog-widgets-inventory.md](P13-dialog-widgets-inventory.md), 在 `5c5e1abd6` (实现之前) 上生成.

| 内嵌库自己着色的控件 | 没有指定颜色 | 显式主题色 | 其他颜色 |
| --- | ---: | ---: | ---: |
| 宿主 | 46 | 76 | 4 |
| 编辑器 | 2 | 9 | 0 |
| 脚本 (`dialogs.*`) | 13 | 0 | 0 |
| 内嵌库自带, 宿主没有用到 | 3 | 0 | 0 |

- 宿主没有指定颜色的 46 处里有 4 处进度条建好后用 `applyProgressThemeColorTintLists` 另行着色 (显式, 不变), 跟随主题色的是 42 处.
- 另外: 标题菜单的可勾选项 4 个 (都在显式主题色的对话框里), 自定义内容里没有着色的控件 11 处代码, 链接来源 11 处; 不用内嵌库的对话框 (AlertDialog 7, TimePickerDialog 1) 里只有调色盘有这类控件, material-date-time-picker 3 处早已跟随主题色.

## 3. 实现 (P13.2)

- 提供点 (T102): 内嵌库 `modules/material-dialogs` 新增 `DefaultWidgetColorProvider` (控件色与链接色) 与 `MaterialDialog.setDefaultWidgetColorProvider`; `DialogInit.resolveWidgetColors` 在背景色定下之后, 控件着色之前询问, 只问没有指定颜色的. 宿主的 `theme/dialog/DialogWidgetColors.kt` 实现规则, `App.onCreate` 紧跟 `DialogActionColors.install()` 安装 (各进程, 打包应用相同). 没有逐处改宿主的 42 处控件.
- 惰性取色 (T102): `WidgetColorFactory` 与 `widgetColors` / `choiceWidgetColors`, 构建时才按对话框的背景取色; `DialogUtils.widgetThemeColor` / `choiceWidgetThemeColor` 改用它, 76 处调用没有改. 之后的显式颜色清掉它, 编辑器的 `EditorMaterialDialogThemeDelegate` 因此照旧覆盖.
- 对比度 (T100, T101, T104): `theme/dialog/ControlColorContrast.kt` 是不依赖 Android 框架的纯计算, 设备测试核对它与 `ColorUtils.adjustColorForContrast` 在 2 个背景 x 216 个颜色上结果相同. 半透明的对话框背景不修正 (没有确定的背景).
- 输入框与正文 (T103): `MDTintHelper` 增加 `setCursorAndHandleTint` (取代 `DialogInit` 里的同一段代码) 与 `setSelectionTint` (底色与手柄). 手柄与光标 drawable 着色前先 `mutate()`; 修改前 `DialogInit` 直接改系统共享的 drawable, 同一进程里之后创建的其他输入框 (包括脚本界面的) 会跟着变色, 默认蓝与系统强调色相同时看不出来, 跟随主题色之后会显出来, 有设备测试.
- "多栏显示" 对话框: 单选原来按页面背景 (#212121) 算到 2.3:1, 而对话框背景是 #424242, 所以深色主题色很暗; 改按对话框背景 3:1 (T104). 截图见下.
- 自定义内容 (T105): `DialogWidgetColors.tint`; `TextInputLayout` (导出伴生包的名称) 在 Android 10+ 自己给光标着色, 另设 `cursorColor`.
- 生效时机: 构造时取当时的主题色, 改主题色之后新开的对话框立即是新颜色, 已经打开的保持原色 (与按钮相同).

## 4. 单测 (JVM)

`DialogWidgetColorsTest` 8 例: 够的颜色原样, 维护者在 Q36 看到的值 (#D68000, #7592A1) 与灰色, 每通道 16 级 (4096 个颜色) x 2 个背景全部达标 (控件 3:1, 未选中 3:1 且不比选中的更重, 链接与浮动标签 4.5:1), 透明度.

全量: `testAppDebugUnitTest` 8753 例, 4 失败, 30 跳过; `testInrtDebugUnitTest` 4709 例, 2 失败, 8 跳过 (工作机, 基线 `5c5e1abd6` 加本批的实现). 失败都与本批无关: 此前登记的积压 4 例 (`ScriptModuleArityTest` 的 camera 四项与连带的 `PickResultTypeInitOrderTest`, inrt 的 `PluginModuleDifferentialTest.notInstalled` 与 `LuaRestartRoutingTest`), `AppUpdateDownloaderTest` 2 例只在工作机上失败, 本机重跑 (`BUILD_GATE_LOCAL=1`) 通过. `StaticReferenceGuardTest` 9 / 9, `CallableSurfaceCompatibilityTest` 2 / 2, `DialogActionColorsTest` 7 / 7.

## 5. 设备测试 (模拟器, 没有使用真机)

构建: 隔离克隆 `E:/.cache/mc-dialog-widgets-host`, 经构建闸门在工作机上构建. 模拟器都在工作机上只读启动.

| 测试 | AVD_API_33 | AVD_API_24 |
| --- | --- | --- |
| `DialogWidgetColorsDeviceTest` (新, 21 例) | 21 / 21 | 21 / 21 |
| `InrtDialogWidgetColorsDeviceTest` (新, 3 例), 打包应用模板包 (`org.autojs.autojs6.inrt`, 主题色 #263238) / 宿主包 | 3 / 3, 3 / 3 | 3 / 3, - |
| `InrtStorageDialogDeviceTest`, 宿主包 / 打包应用模板包 | 2 / 2, 2 / 2 | 2 / 2, 2 / 2 |
| `DialogActionColorsDeviceTest`, `DialogActionContrastDeviceTest` (按钮规则回归) | 15 / 15, 5 / 5 | 15 / 15, 5 / 5 |
| `ColumnsDialogDeviceTest` | 11 / 11 | 11 / 11 |
| `ExplorerThemeColorCheckBoxDeviceTest` (断言按 Q37 更新) | 3 / 3 | - |
| `InfoDialogInstrumentationTest`, `HostUiSmokeDeviceTest`, `HostPagesSmokeDeviceTest` | 6 / 6, 1 / 1, 1 / 1 | - |
| `EditorE4FixesDeviceTest`, `ExplorerRenameDialogMenuInstrumentationTest` | 13 / 13 (按条件跳过的计入), 3 / 3 | - |
| `PluginHostVersionPromptDeviceTest`, `PluginCenterUpdateEntriesDeviceTest` | 4 / 4, 5 / 5 (各含按条件跳过的) | - |
| `ThemeColorTextInputLayoutFormShotsDeviceTest`, `ThemeColorTextInputLayoutErrorDeviceTest` | 3 / 3, 1 / 1 | - |
| `PluginCenterColumnsDeviceTest`, `PluginCenterMultiSelectDeviceTest`, `PopupOverlayDisabledItemsDeviceTest`, `ExplorerPanesDeviceTest` | 7 / 7, 11 / 11, 5 / 5, 11 / 11 | - |
| `CompanionPackExportWizardDeviceTest`, `BuildPageProducerDeviceTest` | 4 / 4 (见下), 1 / 1 | - |

- `DialogWidgetColorsDeviceTest` 每例都在 2 个主题色 (#FFDEAD, #263238) x 日间 / 夜间共 4 种情形下核对, 期望值用 `ColorUtils` 独立计算, 并取实际绘制的像素 (有期望的颜色, 没有默认蓝): 复选框提示, 单选, 多选, 输入框 (下划线两种状态, 光标, 三个手柄, 底色), 正文选中, 三种进度条, 链接, 标题菜单; 任意背景色与半透明背景; 主题色变化后新开的对话框; 显式颜色的七种写法不变; `widgetThemeColor` / `choiceWidgetThemeColor`; 脚本的两种 builder; 编辑器配色 (含先调用 `widgetThemeColor` 的); "多栏显示" 对话框; 自定义内容 (含真实的 "手动输入坐标" 与导入部署进度, 打包页的复选框); 调色盘 (含切到预设再切回); 对话框外的输入框不受影响.
- API 24 的 AVD 关闭了动画 (`animator_duration_scale` 为 0), 圆形进度条的弧长为零, 没有像素可核对; 上表的结果是临时打开动画后的 (只读模拟器), 关闭动画时这一项跳过. API 24 没有 PixelCopy, 截图用 `screencap`.
- `CompanionPackExportWizardDeviceTest` 连跑时 1 例失败过一次 (从系统的文件页返回后, 30 秒内名称页没有出现), 单独重跑通过; 名称页的改动只有着色.
- 环境所致, 没有验证: `BuildPageApkContentsDeviceTest` (要求安装 APK Builder 插件, AVD 上没有); 真机 (卡片要求只用模拟器).

截图 (`DialogWidgetColorsDeviceTest -e dialogWidgets.screenshots true`, 每行从左到右: 主题色 #FFDEAD 日间, #263238 日间, #FFDEAD 夜间, #263238 夜间):

- [P13-dialog-widgets-default.png](P13-dialog-widgets-default.png): 没有指定颜色的复选框提示, 单选, 多选, 输入框, 进度条, 链接, 自定义内容.
- [P13-dialog-widgets-theme-color.png](P13-dialog-widgets-theme-color.png): "多栏显示" 对话框, `choiceWidgetThemeColor` 的单选, `widgetThemeColor` 的多选与 "不再询问".
- [P13-dialog-widgets-api24.png](P13-dialog-widgets-api24.png): API 24 的实际画面 (输入框, 主题色的单选与复选框, "多栏显示" 对话框).

## 6. 观察 (不属于本批)

- 自定义内容里的 `ThemeColor*` 控件 (`ThemeColorCheckBox`, `ThemeColorRadioButton`, `ThemeColorTextInputLayout` 等), `applyProgressThemeColorTintLists` 的 4 处进度条与 `WizardUi.tintLoadingProgress` 早已跟随主题色, 仍按页面背景 2.3:1 计算, 在深色对话框 + 深色主题色下同样偏暗. 它们也用在页面里, 按 "建好后直接着色的不变" 没有改.
- `ThemeColorHelper.setColorPrimary(EditText)` 直接给系统共享的光标与手柄 drawable 着色, 没有 `mutate()`, 会影响同一进程里之后创建的其他输入框 (此前就有).
- 打包应用启动页的主题继承平台主题, 在它上面显示带列表项的 `MaterialDialog` 会因为找不到列表项的背景属性而崩溃 (API 24 上见到, 与颜色无关, 此前就有); 打包应用里没有这样的对话框, `InrtDialogWidgetColorsDeviceTest` 因此只在其他页面的主题上核对列表.
- Android 7 - 9 上, 显示之后才变为可选择的正文 (`makeTextCopyable` 一类) 的选择手柄保持蓝色, 因为这些版本没有设置方法 (T103); 底色跟随.

## 7. 插件是否受影响

不受影响. 官方插件里只有 AutoJs4 Runtime 自带一份 material-dialogs, 那是它自己的副本, 没有安装 `DefaultWidgetColorProvider`; 其余插件不使用这个库.

## 8. 给 ui-theme 的说明

(本批没有改 ui-theme 的 roadmap, 看板与笔记.)

- 与 D10 / 红线 3 (脚本对话框外观行为不变) 相容: `dialogs.*` 的两种 builder 明确排除 (`DialogActionColors.isOfScript`), 有设备测试.
- 与 D14 / Q46 (编辑器对话框的颜色取编辑器主题) 相容: 编辑器委托显式设置控件与链接的颜色, 默认值不参与; 委托在构造时运行, 晚于 `widgetThemeColor`, 后写的优先, 有设备测试.
- 与 P1.2 (控件 3:1, 正文 4.5:1) 一致: 控件用 `DialogWidgetColors.controlColor(background)` / `choiceColors(background)`, 链接用 `linkColor(background)`. 经典风格由现有 MaterialDialog 渲染时自动得到本规则; 对话框门面 (T7) 的其他渲染器要沿用时取这三个函数.
- 与 T13 / P0.5 (经典截图基线) 的关系: 基线重拍时, 对话框里没有指定颜色的控件由蓝色变为主题色, 已经是主题色的复选框与单选会深一些或亮一些 (默认主题色 #FFDEAD 在白底上: 选中 #EA8C00 -> #D68000, 未选中也更清楚), 属预期差异.
- 自定义内容里的 `ThemeColor*` 控件没有动 (见第 6 节), ui-theme 统一控件的对比度时要一并处理, 可用 `ControlColorContrast.readable(color, background)`.

## 9. 其他检查

- inrt 源码门禁 (`tools/size/inrt_gates.py source`) 3 / 3 通过; 打包应用模板的 release 包 (本机构建) 的 `inrt_gates.py package` 3 / 3 通过, 23,109,423 字节, 比基线多 13,568 字节 (0.06%, 上限 102,400). 基线早于 P12, 差值里也有 P12 的部分.
- `tools/memory/static_audit.py --guard --check`: current (提供点与工厂不属于守卫的类型, 白名单不变); `tools/settings/inventory.py --check`: 0 问题 (没有新增设置键, 重新生成的清单不提交).
- changelog: v6.8.1 "优化" 里 P12 的一条按最终行为并入本批 (10 种语言); `check_translations.py` (`--record-sync` 之后), `generate_markdown.py --check`, `tools/plugin-center/ascii_punctuation_check.py` 通过. 没有新增字符串资源.
