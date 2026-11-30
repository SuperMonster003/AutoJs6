# P14 证据: 手测与对话框控件色的后续修正 (2026-11-30, mc-leftovers)

条目: ROADMAP P14.1 - P14.3 (附录 A Q46 - Q50). 本批派生 T110 - T118 (T119 与 Q51 - Q56 未用), 没有待确认的事项. 提交见 ROADMAP P14 各条. 起因是 [P10 证据](P10-handtest-fix.md) 第 3.1 节与 [P13 证据](P13-dialog-widgets.md) 第 6 节留下的范围外观察, 以及三个过时或偶发的设备测试.

## 1. 构建与环境

- 隔离克隆 `E:/.cache/mc-leftovers-host`, 起点为共享工作区当时的 HEAD `363ea3bae`, 经构建闸门在工作机上构建. "修改前" 是同一起点的另一份克隆构建的宿主, 装同一份新的测试包 (新测试不引用本批新增的符号).
- 模拟器都在工作机上只读启动: AVD_API_33 (`-port 5790`), AVD_API_24 (`-port 5792`). 尺寸: 手机 1080x2400 @ 420 (默认), 平板横屏 2880x1800 @ 340, 平板竖屏 1800x2880 @ 340, 窄屏 720x1280 @ 320.
- Shizuku: 13.5.4 (r1049) 的发布版 APK, 用它自带的启动程序以 shell 身份启动服务, 测完卸载. 真机只用小米平板做第 7 节的复测.

## 2. P14.1 其余 Shizuku 入口被拒绝后的说明

### 2.1 入口与修改前后

| 入口 | 谁调用 | 修改前被拒绝后 | 修改后 |
| --- | --- | --- | --- |
| 主页抽屉的 "Shizuku 权限" 开关 | `DrawerFragment` -> `ShizukuPermission.request` (toggle) | 申请发出后不监听结果, 立即返回 false, 540 ms 后开关按当时的状态回到关 (授权弹窗还开着); 没有任何提示. 返回抽屉时 `onResume` 再同步一次 | 用户答复后同步开关; 拒绝时给出说明; 拒绝且不再询问后再次打开开关 -> 打开 Shizuku 应用并提示 |
| 无障碍服务管理对话框的 Shizuku 行 | `A11yServiceManagerDialog` | 同样不监听结果; 行的状态只在手动刷新时更新 | 同上, 答复后刷新对话框里的状态 |
| 受限设置引导的 "其他方式 > Shizuku" | `A11yRestrictedSettingsGuide` (共用源集, 打包应用也有, 例如脚本 `auto.waitFor()` 触发的引导) | 同样不监听结果 | 同上. 打包应用相同, 文案里是该应用的名称 (Q48) |
| 文件页, 特权编辑备份, 代码编辑器 | `ShizukuAccessRequest` | P10.2 已处理 | 不变 (同一个类, 搬到共用源集) |
| 权限向导 | `PermissionWizardRunner` (直接调用 `WrappedShizuku.requestPermission` 并监听) | 等待结果, 结束时的对话框列出未授予的权限 | 不变 (Q49) |
| 脚本: Node / Bun | `RuntimeShellBridge.requestShizukuPermission` | 等待结果, 把 true / false 交给脚本 | 不变 (Q47), 宿主不替脚本提示 |
| 脚本: Rhino `shizuku.requestPermission()` | `WrappedShizuku.requestPermission` (没有写进文档的 Java 方法) | 只发起申请, 返回 undefined | 不变 (Q47) |

没有询问用户的情形 (未运行, 未安装, 版本过低) 与修改前一样: 抽屉打开 Shizuku 应用或提示未安装; 管理对话框与引导打开 Shizuku 应用.

### 2.2 做法

- T110: `ShizukuAccessRequest` 搬到共用源集 `permission/`, `ShizukuPermission.request()` 改用它的 `detached` 申请: 发出询问之后不持有页面 (弱引用, 文案事先取好), 用户答复时页面已重建或关闭也会给出说明; 每次询问用各自的 requestCode, 不会收到别处申请 (例如脚本的) 的答复. 页面通过 `ShizukuPermission.onAnswered` 更新自己的状态. Sui 没有可打开的应用, 拒绝且不再询问时直接提示 (与 T71 一致); 抽屉此前把 Sui 当作未安装, 现在也能从抽屉申请.
- T111: 说明里的应用名取当前应用的名称 (与 Shizuku 应用里列出的一致), 宿主是 AutoJs6. "请在 Shizuku 应用中授予 / 撤销 AutoJs6 授权" 这两条原有文案的 "AutoJs6" 同样改为占位, 因为打包应用也会用到. 文案搬到共用资源, 11 个语言目录, 没有新的句子.

### 2.3 测试

- 注入授权结果 (允许, 拒绝, 拒绝且不再询问, 未运行) 的设备测试: `ShizukuEntriesDeviceTest` (新, 7 例, 抽屉与管理对话框, 走真实的界面), `ShizukuGuideRefusalDeviceTest` (新, 4 例, 引导用的 `requestOrOpenShizuku`, 含页面已关闭时的答复与应用名, 宿主包与打包应用模板包都跑), `ExplorerShizukuAccessDeviceTest` (原有, 11 种语言的文案在 218dp 宽的 toast 里不超过两行且不截断, 现在核对的是带应用名的文案).
- 真实弹窗: `tools/multi-column/shizuku_refusal_check.py` 现在跑文件页与抽屉两个入口, 各拒绝两次 (每次都有说明, 开关回到关) 再允许 (开关打开). 截图 [P14-shizuku-drawer.png](P14-shizuku-drawer.png) (左: 拒绝之后; 右: 允许之后).

## 3. P14.2 对话框自定义内容里的主题色控件

### 3.1 清点

自行按主题色着色的控件 (`ThemeColor*`, `PrefSwitch`), 按布局与所在的地方 (`tools/multi-column/dialog_widget_inventory.py` 的自定义内容一节给出按文件的数字: 宿主 60, 编辑器 18):

| 所在 | 布局 (使用者) | 控件 |
| --- | --- | --- |
| 宿主的对话框 | `dialog_console_settings` (控制台设置, 打包应用也有) | 开关 3, 滑块 3 |
| | `a11y_service_manager_switch_item` (无障碍服务管理, 连接管理) | 开关 1 |
| | `dialog_companion_export_form`, `item_companion_export_row` (导出伴生包) | 复选框 2 |
| | `dialog_explorer_pdf_searchable` (生成可搜索 PDF) | 输入框 4, 复选框 1 |
| | `dialog_new_key_store`, `dialog_verify_key_store` (密钥库, `DialogFragment`) | 单选 2, 输入框 15, 一个直接着色的开关 |
| | `dialog_scheduled_restart_settings`, `dialog_screen_capture_request_delay_settings`, `dialog_text_size_settings`, `dialog_editor_threshold_settings` | 单选 2, 滑块 4 |
| | `dialog_script_loop`, `dialog_settings_password`, `shortcut_create_dialog` | 输入框 6, 复选框 1 |
| | `item_plugin_instruction_code_block`, `permission_wizard_item`, `plugin_install_wizard_header_item`, `plugin_install_wizard_plugin_item`, `plugin_update_all_item`, `settings_category_picker_item` (列表对话框与向导的行) | 复选框 6 |
| | `pref_working_directory` (工作目录) | 开关 1, 单选 2, 一个直接着色的输入框 |
| | 文件选择框的行 (`filechooser` 的 3 个文件) | 复选框 |
| | 插件设置的单行输入 (`PluginSettingsFragment`) | 输入框 1 |
| 宿主的进度 | `applyProgressThemeColorTintLists` 6 处 (P13 的 4 处是其中没有指定 `widgetColor` 的) | 水平进度条 |
| | `WizardUi.tintLoadingProgress`: 对话框 4 处 (安装向导, 权限向导, 导出伴生包, 选择分类), 页面 3 处 (应用伴生包) | 圆形进度条 |
| 宿主的文字与图标 (Q50) | 无障碍服务管理与连接管理的分组标题和标题栏图标; "全部更新" 的版本号与默认图标; 插件信息与安装向导的默认图标; 导出伴生包, 选择分类, 部署确认的操作文字; 创建快捷方式的默认图标 | 文字 5 处, 图标 6 处 |
| 编辑器的对话框 (不变) | `dialog_ace_editor_font_filter`, `dialog_class_search`, `dialog_find_or_replace`, `dialog_code_evaluate` | 复选框 12, 输入框 3, 文字 2 |
| 页面 (不变) | 打包, 工程配置, 定时任务, 设置页, 抽屉, 插件中心, 文件菜单自定义, 符号设置, 智能配色库, 浮动条, 各下拉刷新 | - |

### 3.2 规则与做法

- T112 (怎么判断 "在对话框里"): 内嵌库在定下对话框背景之后, 加入内容之前通知宿主 (`DefaultWidgetColorProvider.onDialogBackground`, 不通知有主题委托的, 也就是编辑器的对话框), 宿主把背景色记在对话框的根视图上 (视图标记, 脚本的对话框与半透明背景不记). 控件着色时沿父视图查找标记: 找到就按对话框的规则, 找不到 (页面, 脚本与编辑器的对话框, 悬浮窗) 就是原来的算法. 主题色控件在构造时还没有父视图, 所以加入窗口时 (`onAttachedToWindow`) 再着色一次, 只在查到标记时; 列表后来加入的行也因此生效. 密钥库的两个对话框是 `DialogFragment`, 直接标记它们的卡片. 没有逐个改 20 多个布局.
- T113 (取色): 选中的复选框 / 单选, 输入框 (下划线, 光标, 手柄), 滑块的圆点, 圆形进度条与 P13 相同 (3:1, 只调亮度); 未选中的复选框 / 单选同 T104; `TextInputLayout` 的浮动标签是文字, 4.5:1; 滑块已走过的部分保持比圆点淡一档, 但不低于 3:1; 开关的轨道只是底色, 不要求对比度, 仍按对话框背景取淡色; `applyProgressThemeColorTintLists` 原来按进度条底色算, 在对话框背景上多半已有 3:1 (如 #263238 深色下 3.9:1), 够的不变, 不足的 (很深的主题色) 才改.
- T117 (开关的圆点): AppCompat 的开关把颜色与图片的 #FAFAFA 相乘后绘制, 深色背景上恰好 3.05:1 的颜色画出来只有 2.93:1. 画出来不足时改按 3.2:1 取色, 画出来 3.13:1. 未选中的灰色同样补到 3:1 (深色对话框里原来几乎看不见).
- T114 (文件选择框): 行有自己的背景色 (文件夹行与文件行不同), 各按行的背景算 3:1.
- T116 (Q50): 文字与图标先取页面上的颜色 (原来的系数), 在对话框背景上不足 4.5:1 / 3:1 才改, 所以本来够的不变. 创建快捷方式对话框里默认图标的底色圆不改 (它是图标的底, 上面的图案按它的亮度取黑或白, 已经清楚), 只改应用图标的边框与备用图标.

两个主题色的前后 (对话框背景: 浅色 #FFFFFF, 深色 #424242; 括号里是对比度):

| 控件 | 浅色 + #FFDEAD | 深色 + #263238 |
| --- | --- | --- |
| 复选框, 单选, 选中 | #EA8C00 (2.55) -> #D68000 (3.02) | #475D69 (1.45) -> #7592A1 (3.05) |
| 复选框, 单选, 未选中 | #FFC672 (1.55) -> #B38F58 (3.01) | #404C51 (1.13) -> #838F94 (3.03) |
| 开关的圆点 (画出来的), 选中 | #E58900 (2.65) -> #D17D00 (3.16) | #455B66 (1.41) -> #7894A1 (3.13) |
| 开关的圆点 (画出来的), 未选中 | 不变 | #434343 (1.02) -> #8E8E8E (3.07) |
| 滑块的圆点 / 已走过的部分 | #EA8C00 (2.55) / #FFA014 (2.04) -> #D68000 (3.02) / #CB861F (3.01) | #475D69 (1.45) / #3F535C (1.25) -> #7592A1 (3.05) / #79909B (3.00) |
| 输入框的下划线, 光标, 手柄 | #EA8C00 (2.55) -> #D68000 (3.02) | #475D69 (1.45) -> #7592A1 (3.05) |
| 浮动标签 | #B76D00 (4.04) -> #A36100 (4.92) | #607E8D (2.33) -> #9FB4BE (4.66) |
| 圆形进度条 | #EA8C00 (2.55) -> #D68000 (3.02) | #475D69 (1.45) -> #7592A1 (3.05) |
| 分组标题 (Q50, 文字) | #C17400 (3.64) -> #A26200 (4.90) | #577381 (2.00) -> #9FB4BE (4.66) |
| 分组标题旁的图标 (Q50) | #C17400 (3.64), 不变 | #577381 (2.00) -> #7492A1 (3.05) |

截图 (每行: #FFDEAD 浅色修改前, 修改后, #263238 深色修改前, 修改后): [P14-dialog-contents.png](P14-dialog-contents.png) (各种控件, 控制台设置, 新建密钥库, 文件选择框), [P14-dialog-texts.png](P14-dialog-texts.png) (无障碍服务管理, 进度条).

### 3.3 输入框着色串色 (C)

- `ThemeColorHelper.setColorPrimary(EditText)` 与 `setColorPrimary(TextView)` (T115, 控制台用后者) 改用 `MDTintHelper` 的同一段代码, 着色前先 `mutate()`. 修改前实测: 把一个输入框着成 #FF00FF 之后, 同一进程里新建的任何输入框的光标与三个手柄都是 #FF00FF; 修改后新建的保持原色, 已着色的仍是指定的颜色.
- Android 10 起才有这个问题: 更早的版本没有公开的设置方法, 反射写入的是输入框自己的 drawable (T103 的口径), API 24 上的用例核对的是 "不影响其他输入框" 与下划线.
- 看得见的变化: 此前没有单独着色的输入框 (脚本界面的, 搜索栏的等), 只要之前显示过任何主题色输入框, 光标与手柄就会跟着变成主题色; 现在它们始终是默认的强调色. 已写进 changelog.

### 3.4 页面, 脚本与编辑器的对话框没有变

`DialogContentColorsDeviceTest` 的三例 (页面, 脚本的两种 builder, 编辑器的对话框) 在修改前后的宿主上都通过; 另外用 `-e dialogContents.record true` 把这三处所有控件的实际颜色逐条记下 (4 种情形 x 25 个布局里的全部控件, 共 624 条), 修改前与修改后逐条相同 (`diff` 为空).

## 4. P14.3 三个测试

| 测试 | 原因 | 改法 | 结果 |
| --- | --- | --- | --- |
| `PrivilegedBackupUiDeviceTest.pathMenuOpensBackupsAndPreviewIsReadOnly` | 路径菜单重排之后 "编辑备份" 在收起的 "更多" 里, 测试还在一级菜单里找 | 先展开 "更多" (保存并还原 "更多" 的展开状态) | 已授权 Shizuku 的 AVD_API_33 上整类 5 / 5 |
| `MultiColumnBarDeviceTest.arabicMirrorsTheBar` (及其他拖动滑块的用例) | 系统的 `InputConsumer` 按帧时间对移动事件重采样并向前外推, 之后的移动只要坐标不变就沿用外推出来的坐标, 所以测试里 "在终点再发一次同样的移动" 并不能让滑块回到终点, 恰好赶上外推时数字多出一档 (T118) | 拖到终点后多移 1 px 再移回, 让最后一次坐标是真实的 | 旧写法 1800x2880 @ 340 连跑 6 轮失败 5 轮; 新写法同尺寸 6 轮, 默认 3 轮, 2880x1800 4 轮, 720x1280 2 轮, 每轮 9 / 9 |
| `PluginCenterPanesDeviceTest.thePanesKeepTheirStateThroughARecreationAndARotation` | 固定请求横屏, 在自然横屏的尺寸上屏幕不变, 不会重建 | 请求与当前方向相反的方向 | 2880x1800 整类 16 / 16 (旧写法在该尺寸失败: "The page was not recreated"), 1800x2880 与默认尺寸通过 |

## 5. 设备测试结果

| 测试 | AVD_API_33 | AVD_API_24 |
| --- | --- | --- |
| `DialogContentColorsDeviceTest` (新, 13 例), 修改后 | 13 / 13 | 13 / 13 |
| 同上, 修改前的宿主 (对照) | 10 例失败, 通过的 3 例是页面, 脚本与编辑器 | - |
| `DialogWidgetColorsDeviceTest` | 21 / 21 | 21 / 21 |
| `DialogActionColorsDeviceTest`, `DialogActionContrastDeviceTest` | 15 / 15, 5 / 5 | 15 / 15 (2 例要 PixelCopy, API 26 起, 跳过), 5 / 5 |
| `ColumnsDialogDeviceTest` | 11 / 11 | 11 / 11 (见下) |
| `ShizukuEntriesDeviceTest`, `ShizukuGuideRefusalDeviceTest`, `ExplorerShizukuAccessDeviceTest` | 6 / 6, 4 / 4, 3 / 3 (真实弹窗的两例另跑, 通过) | 6 / 6, 4 / 4, 2 / 2 (toast 行数的一例只在 Android 12 起核对) |
| `InrtDialogWidgetColorsDeviceTest`, `InrtStorageDialogDeviceTest` (宿主包) | 3 / 3, 2 / 2 | 3 / 3, 2 / 2 |
| 打包应用模板包 (`org.autojs.autojs6.inrt`): 上一行两类, `ShizukuGuideRefusalDeviceTest` | 3 / 3, 2 / 2, 4 / 4 | 3 / 3, 2 / 2, 4 / 4 |
| `ThemeColorTextInputLayoutFormShotsDeviceTest`, `ThemeColorTextInputLayoutErrorDeviceTest` | 3 / 3, 1 / 1 | 3 / 3, 1 / 1 |
| `ExplorerPdfSearchableFormTintDeviceTest`, `ExplorerThemeColorCheckBoxDeviceTest`, `InfoDialogInstrumentationTest` | 1 / 1, 3 / 3, 6 / 6 | - |
| `PluginCenterUpdateEntriesDeviceTest`, `PluginCenterActionPositionDeviceTest` | 4 / 4 (1 例按条件跳过), 5 / 5 | - |
| `CompanionPackExportWizardDeviceTest`, `WizardUiReturnDeviceTest` | 通过 | - |
| `RestrictedSettingsAutomaticDeviceTest`, `RestrictedSettingsManagerDeviceTest`, `DrawerLifecycleInstrumentationTest`, `DrawerSmallScreenInstrumentationTest` | 2 / 2 (1 例按条件跳过), 4 / 4, 3 / 3, 3 / 3 | - |

- AVD_API_24 的动画原本关闭, 圆形进度条没有像素可核对, 上表是打开动画后的结果 (只读模拟器). `ColumnsDialogDeviceTest` 在工作机同时有 8 个构建时有一次未跑完: `theChoicesFitA360dpScreenInEveryLanguage` 在主线程上连续排版 11 种语言超过 60 秒, 宿主的主线程看门狗结束了进程; 负载降下来后整类单跑 11 / 11.
- 有意更新的旧断言: `ThemeColorTextInputLayoutFormShotsDeviceTest` 与 `ExplorerPdfSearchableFormTintDeviceTest` 按页面背景核对对话框里的输入框 (下划线 2.3:1, 标签 3.6:1), 改为按对话框背景 (3:1, 4.5:1).
- `DialogContentColorsDeviceTest` 在 2 个主题色 x 日间 / 夜间共 4 种情形下核对 (进度条另加纯黑与纯白): 19 个对话框布局里的全部控件, 各种控件各一, 对话框显示期间更换主题色, 对话框显示之后才加入的行, 直接着色的输入框, 密钥库的两个真实对话框, 真实的文件选择框, 进度条, Q50 的文字与图标 (含真实的无障碍服务管理), 以及第 3.3, 3.4 节的各例. 颜色取自控件实际绘制的像素或其着色列表, 期望值用 `ColorUtils` 独立计算.

## 6. 其他检查

- 单测 (工作机): `testAppDebugUnitTest` 8784 例, 2 失败, 30 跳过; `testInrtDebugUnitTest` 4738 例, 3 失败, 8 跳过. 失败都与本批无关: 已登记的积压 4 例 (`ScriptModuleArityTest` 的 camera 与连带的 `PickResultTypeInitOrderTest`, inrt 的 `PluginModuleDifferentialTest.notInstalled` 与 `LuaRestartRoutingTest`), 计时用例 `AidlPluginHostAbandoningLateTest` 1 例只在工作机上失败, 本机重跑 (`BUILD_GATE_LOCAL=1`) 通过. `StaticReferenceGuardTest`, `ShizukuAccessRequestTest`, `DialogWidgetColorsTest` (10 例) 通过.
- inrt 门禁: `inrt_gates.py source` 3 / 3; 打包应用模板的 release 包 (本机构建) `inrt_gates.py package` 3 / 3, 23,119,619 字节, 比基线多 23,764 字节 (0.10%, 上限 102,400; 基线早于 P12, P13 时是 +13,568).
- `tools/memory/static_audit.py --guard --check`: current (白名单加一行 `ShizukuAccessRequest.backendFactory`, 写明理由). `tools/settings/inventory.py --check`: 没有新增设置键.
- changelog: v6.8.1 "修复" 里 P10.2 的一条与 "优化" 里 P12 / P13 的一条按最终行为扩写, "修复" 新增输入框串色一条 (10 种语言); `check_translations.py` (`--record-sync` 之后), `generate_markdown.py --check`, `tools/plugin-center/ascii_punctuation_check.py` 通过.
- 手测清单第 11 项的预期没有变化, 没有改动.
- 插件不受影响: 官方插件里只有 AutoJs4 Runtime 自带一份 material-dialogs, 是它自己的副本.

## 7. 真机复测与没有验证的

2026-11-30 23:5x 维护者同意后在小米平板 (23046RP50C, 968e9f18, HyperOS 2 (Android 15), Shizuku 13.5.4) 上覆盖安装 arm64 调试宿主 (产品代码同 `d3bfeb0c6`), 弹窗由维护者点, 两项都通过:

1. 抽屉的 "Shizuku 权限" 开关: 真实弹窗里拒绝后出现说明, 开关回到关; 再次打开并允许后开关保持打开.
2. 深色模式 + 深色主题色 (如 #263238) 下的 "无障碍服务管理" 与控制台设置对话框: 分组标题, 图标, 开关 (含关闭状态) 与滑块都看得清; 浅色模式 + 默认主题色下观感可以接受.

没有验证的:

- 真实的 Sui ("拒绝且不再询问" 的来源): 模拟器上没有, 用注入的授权结果核对.
- Android 7 - 9 显示之后才可选择的正文, 选择手柄保持蓝色 (T103, 不在本批范围).

## 8. 给 ui-theme 的说明

(本批没有改 ui-theme 的 roadmap, 看板与笔记.) P13 证据第 8 节最后一条说 "自定义内容里的 `ThemeColor*` 控件没有动", 现在变为:

- 动了的 (只在对话框里): 宿主 (含打包应用) 的 `MaterialDialog` 与密钥库的两个 `DialogFragment` 里, `ThemeColorCheckBox`, `ThemeColorRadioButton`, `ThemeColorSwitch`, `PrefSwitch`, `ThemeColorSeekBar`, `ThemeColorTextInputLayout` 及其输入框, 文件选择框的复选框, `applyProgressThemeColorTintLists` 与 `WizardUi.tintLoadingProgress`, 以及 Q50 的文字与图标, 按所在对话框的背景取色 (控件 3:1, 文字 4.5:1).
- 没有动的: 这些控件在页面里的颜色 (逐条核对相同), `ThemeColorHelper.getThemeColorStateList`, 脚本的对话框, 编辑器的对话框, 悬浮窗. `ThemeColorHelper` 各重载在页面里的算法与系数没有改. ui-theme 统一页面控件的对比度时只需要改页面那一侧.
- 查询方法: `DialogWidgetColors.backgroundAround(view)` 返回视图所在对话框的背景, 页面里为 null; 不是 `MaterialDialog` 的对话框 (对话框门面 T7 的其他渲染器) 显示内容之前调用 `DialogWidgetColors.markContent(root, background)` 即可让里面的主题色控件按同一规则取色; 半透明或没有确定背景的不要标记.
- 取色的函数: 控件 `controlColor(background, color)`, 未选中 `choiceColors`, 文字 `textColor`, 开关 `switchThumbColors` (已考虑与图片相乘), 滑块已走过的部分 `ControlColorContrast.progress`.
- 与 T13 / P0.5 (经典截图基线) 的关系: 基线重拍时, 上面这些控件在对话框里会深一些 (浅色) 或亮一些 (深色), 深色对话框里未选中的开关与复选框由几乎看不见变为清楚, 属预期差异; 页面的截图不应有差异, 唯一的例外是没有单独着色的输入框 (光标与手柄不再被别的输入框染色, 第 3.3 节).
