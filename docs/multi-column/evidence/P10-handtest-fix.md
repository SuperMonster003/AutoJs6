# P10 证据: 手测后的修正 (2026-11-30, mc-handtest-fix)

条目: ROADMAP P10.1 - P10.3, 起因是 [2026-11-29 手测](manual-20261129.md) 第 7, 11 项不通过. 本批派生 T68 - T72, 没有新的待决事项 (T73 - T79 与 Q9 - Q19 未用). 提交见 ROADMAP P10 各条.

## 1. 构建与环境

- 构建: 隔离克隆 `E:/.cache/mc-handtest-fix-host`, 起点为共享工作区当时的 HEAD `5c5e1abd6` (已含 P11, P12), 经构建闸门在工作机上运行 `:app:assembleAppDebug :app:assembleAppDebugAndroidTest`. "修复前" 是同一起点只加测试文件的宿主 (构建 01); 完成后变基到 `7972602cb` (P13). 构建 07 是变基前的全部改动, 构建 08 起是变基后的; 08 之后产品代码只缩短了四种语言的两条文案 (构建 11), 其余改动都在测试里. 合入前再变基到 `309bf440e` (只多了与本批无交集的 3-Probe 大帧存活判定及其 changelog).
- 模拟器: 工作机上的 AVD_API_33 只读启动 (`avd.sh -avd AVD_API_33 -port 5760 -read-only -no-snapshot`). 尺寸: 平板横屏 2880x1800 @ 340 与 @ 440 (手测设备的像素), 平板竖屏 1800x2880 @ 340, 手机 1096x2560 @ 420, 窄屏 720x1280 @ 320.
- Shizuku: 13.5.4 (r1049) 的发布版 APK 装在同一模拟器上, 用它自带的启动程序以 shell 身份启动服务 (与 adb 启动相同), 测完卸载.

## 2. P10.1 滚动位置

### 2.1 原因

手测看到的是第 4 栏 (分屏时被收起又恢复的一栏) 上移约 84 px, 首个可见文件由 09 变为 10. 在模拟器上复现后, 受影响的不只是被收起的栏:

| 来源 | 受影响的栏 | 现象 | 何时有的 |
|---|---|---|---|
| 文件页只存 "首个完整可见的条目" 的序号, 恢复时总是把它放到列表顶部 | 全部: 分屏改变最小宽度时 MainActivity 整页重建 (configChanges 没有 smallestScreenSize), 一直留着的栏也从存储恢复 | 列表顶部只露出一部分的那一行丢失, 首个可见行 +1, 偏移归 0. 手测的 84 px 就是那一行露出的部分 | 6.8.0 已有 (单列表的重建与后退也一样) |
| 列数在中间宽度下变化时, 网格以首行的第一个单元格为准重排 | 留着的栏 ("平铺" 与 "分栏 + 平铺"), 文件页与插件中心 | 每次列数变化可能移动一行, 回到原宽度时不在原处; 接近末尾的列表变高时也会移动 | 6.8.1 内引入 (多列) |
| 页面还没列出目录时又保存一次 | 连续快速变化时恢复中的栏 | 回到顶部 | 6.8.1 内引入 (分栏) |
| 页面重新读取设置 (回到前台时, 例如拖完分屏线) 取消了尚未执行的 "尺寸变化" 同步, 改按 "设置变化" 处理 | 恰在这时离开的栏 | 丢掉目录与位置, 再恢复时打开活动栏的目录 | 6.8.1 内引入 (分栏) |
| 当前页收起的分类不保存 | 重建的栏 | 收起的文件夹 / 文件分类重新展开, 首个可见行随之错位 | 6.8.0 已有 |

插件中心存的是 "首个可见行 + 偏移", 没有丢半行的问题; 它只受 "列数在中间宽度下变化" 影响 ("分栏 + 平铺" 变窄到只剩一栏再拉宽, 第 1 栏移动), 一并修好.

### 2.2 修复

- T68: 新的 `PlaceKeepingGridLayoutManager` 记 "首个可见行 + 该行顶部的像素偏移"; 尺寸或列数变化期间始终以用户离开的位置为锚排列, 直到用户滚动, 列表被程序滚动或内容被替换; 该位置之前增删行时随之移动. 文件页直接使用, 插件中心经 `ColumnGridLayoutManager` (改为继承它) 使用. 后退与历史里的页面同样记偏移.
- T69: `MultiColumnPanes.reload()` 先执行待处理的尺寸变化同步, 再按设置变化处理.
- T70: 一栏当前显示的页面存成一个对象 (路径, 首个可见行, 偏移, 两个分类是否收起): 第 0 栏是新状态键 `ExplorerView.explorer_page`, 第 1 栏起在 `explorer_panes` 的 `page` 里; 旧键 `explorer_page_state` 仍同时写. 读取时路径与该栏目录不一致的对象不用.

### 2.3 修复前的失败

`ExplorerPanesResizeDeviceTest` (新) 在修复前的宿主上 10 例里 9 例失败, 失败内容与手测一致, 例如 "分栏 + 平铺", 4 栏 (2880 px) -> 1428 px -> 1885 px -> 2880 px, 整页重建:

| 栏 | 离开时的首个可见条目与偏移 | 修复前恢复后 | 修复后 |
|---|---|---|---|
| 1 | `alpha-00.txt` (5), -107 px | `alpha-01.txt` (6), 0 px | 与离开时相同 |
| 2 | `bravo-05.txt` (10), -21 px | `bravo-06.txt` (11), 0 px | 与离开时相同 |
| 3 | `folder-1` (2), -73 px | `folder-2` (3), 0 px | 与离开时相同 |
| 4 | `delta-10.txt` (15), -9 px | `delta-11.txt` (16), 0 px | 与离开时相同 |

不重建, 只改页面宽度时, 修复前只有被收起又恢复的第 4 栏丢失半行. `PluginCenterPanesDeviceTest` 新增的 6 例里 2 例在修复前失败 (每栏列数变化的两例, 第 1 栏漂移).

### 2.4 修复后

两个类的新用例 (允许 2 px 误差):

- 文件页 10 例: "分栏" 与 "分栏 + 平铺" 各两种方式 (改显示屏使 MainActivity 重建; 只改页面宽度, 不重建), 都走 4 栏 -> 1428 px -> 1885 px -> 2880 px, 再依次 1885 px -> 1428 px -> 2880 px, 再到只剩一栏 -> 2880 px, 每一步核对留着的每一栏的首个可见行仍含原来的首个条目, 回到全宽时逐栏核对条目与偏移; 每栏多列变少再变多 (两种方式); 目录还没列出就离开的栏; 尺寸变化后页面恰在排列之前重新读取设置 (T69); 收起的分类; 后退.
- 插件中心 6 例: 同样的两种模式与两种方式, 以及每栏多列变少再变多.
- 变基后的最终构建, 2880x1800 @ 440 (手测设备的像素): 4 -> 2 栏 (1428 px) -> 3 栏 (1885 px) -> 4 栏, 文件页 8 例通过, 插件中心 4 例通过, 各跳过 2 例 (该密度下每栏只有一列, "每栏多列" 的两例不适用). 2880x1800 @ 340: 文件页 10 例, 插件中心 6 例全过. 其他尺寸见第 5 节.

插件中心的 `thePanesKeepTheirStateThroughARecreationAndARotation` (原有用例) 请求横屏, 在自然横屏的 2880x1800 上屏幕不变, 不会重建, 因而失败; 这是用例的前提 (竖屏设备), 与本批无关, 在竖屏尺寸上通过.

## 3. P10.2 拒绝 Shizuku 授权

### 3.1 原因与相邻情形

文件页申请授权的结果监听只处理 "已允许", 拒绝时什么也不做 (6.8.0 已有). 特权编辑备份与代码编辑器里选择 Shizuku 时只发起申请, 不监听结果. 相邻情形:

| 情形 | 现有做法 | 本批 |
|---|---|---|
| 点 "拒绝" | 没有任何说明 | 提示 "Shizuku 授权已被拒绝, 再次选择 Shizuku 可重新申请", 访问方式不变 |
| 拒绝且不再询问 | 没有说明; 再次选择时立即得到拒绝, 界面没有任何反应 | 提示 "Shizuku 授权已被拒绝, 请在 Shizuku 应用中授权 AutoJs6"; 再次选择时打开 Shizuku 应用并提示授权 (与抽屉的 Shizuku 开关一致) |
| Shizuku 未运行 | toast 说明并打开 Shizuku 应用 | 不变 |
| Shizuku 未安装 | toast 说明 | 不变 |
| Root 被拒绝 | 错误页显示原因; 但 Android/data 等受限目录的错误页只写 "可尝试 Shizuku 或 Root" | 以 Shizuku / Root 读取失败时显示失败的原因 (T72) |
| 特权编辑备份, 代码编辑器里选择 Shizuku 被拒绝 | 没有说明 | 与文件页相同 (共用 `ShizukuAccessRequest`, T71); 备份对话框在允许后自动刷新列表 |

形式沿用相邻情形的 toast, 文案沿用 "在 Shizuku 应用中授权 AutoJs6" 的说法. Android 12 起 toast 最多两行, 11 个语言目录的两条新文案都在两行以内 (设备测试核对).

"不再询问" 在 Shizuku 13.5.4 与 13.6.0 的弹窗里没有 (核对了两个版本的弹窗与服务代码: 拒绝总是一次性的, 服务启动时按系统权限重写记录), Sui 有这个选项. 因此这条分支由注入结果的设备测试与单测覆盖, 真实弹窗上无法出现.

抽屉的 Shizuku 开关, 无障碍管理与脚本的入口 (都经 `ShizukuPermission.request()`) 本来就不等结果, 本批没有改.

### 3.2 验证

- `ShizukuAccessRequestTest` (新, 8 例) 与 `ExplorerAccessErrorPolicyTest` (+1) 在 JVM 上.
- `ExplorerShizukuAccessDeviceTest` (新): 注入结果 2 例 (与用户一样从访问方式里点 Shizuku: 拒绝后提示出现, 访问方式仍为普通访问, 再次选择重新申请, 允许后变为 Shizuku; 拒绝且不再询问后提示, 再次选择打开 Shizuku 而不再申请, 在 Shizuku 应用中授权后回到页面即生效), 文案行数 1 例.
- 真实弹窗: `tools/multi-column/shizuku_refusal_check.py` 在模拟器上启动 Shizuku 13.5.4, 运行 `realDialogAllowedAfterTwoRefusals`: 选择 Shizuku -> 弹窗点 "Deny" -> 提示出现且访问方式为普通访问 -> 再选, 再拒绝, 提示再次出现 -> 第三次选择 -> "Allow all the time" -> 访问方式变为 Shizuku, 没有多余提示. 通过. 截图 ![拒绝后的提示](P10-shizuku-refused.png).
- 已授权的 Shizuku 下 (模拟器上平时因没有 Shizuku 而跳过的用例): `PrivilegedExplorerOperationsUiTest` 3 / 3; `PrivilegedBackupUiDeviceTest` 4 / 5, 失败的 `pathMenuOpensBackupsAndPreviewIsReadOnly` ("Path menu should contain Edit backups") 在修复前的宿主上同样失败: 该用例按旧的路径菜单布局直接找 "编辑备份", 与本批无关.

## 4. 单元测试

- 变基前, app 风味全部 JVM 单测 (工作机): 8755 项, 30 跳过, 2 项失败: `ScriptModuleArityTest.checksInTheSourceAgreeWithTheDeclaredCounts` (camera 的 4 个函数) 与连带的 `PickResultTypeInitOrderTest`, 是相机提交带来的已知积压 (3-prism, feedback-680 等看板已记), 与本批无关.
- 变基到 P13 之后的 `7972602cb`, 相关选集 (`ui.explorer`, `ui.widget`, `core.pref.keys`, 插件中心, 设置, 主题, `StaticReferenceGuardTest`): 186 类 1126 项全部通过; 合入前在变基到 `309bf440e` 的最终树上再跑一次: 188 类 1173 项全部通过.

## 5. 设备测试矩阵

`tools/multi-column/device_matrix_check.py`, AVD_API_33. 表中是 "通过 (跳过)", 没有失败的.

| 类 | 手机 | 窄屏 | 平板竖屏 | 阿拉伯语 平板竖屏 |
|---|---|---|---|---|
| `ExplorerPanesResizeDeviceTest` (新) | 8 (2) | 8 (2) | 8 (2) | 8 (2) |
| `ExplorerShizukuAccessDeviceTest` (新; 跳过的一例要真实的 Shizuku, 见第 3.2 节) | 3 (1) | 3 (1) | 3 (1) | - |
| `PluginCenterPanesDeviceTest` (+6 例) | 14 (2) | 14 (2) | 14 (2) | 14 (2) |
| `ExplorerPanesDeviceTest` | 11 | 11 | 11 | 11 |
| `ExplorerCrossPaneActionsDeviceTest` | 5 (1) | 5 (1) | 6 | 6 |
| `ExplorerCrossPaneTransferDeviceTest` | 6 | 6 | 6 | 6 |
| `ExplorerSnackbarAnchorDeviceTest` | 6 | 6 | 6 | 6 |
| `ExplorerPathMenuInstrumentationTest` | 4 | 4 | 4 | - |
| `PluginCenterColumnsDeviceTest` | 7 | 7 | 7 | - |
| `PluginCenterMultiSelectDeviceTest` | 11 | 11 | 11 | - |
| `ColumnsDialogDeviceTest` | 11 | 11 | 11 | - |
| `MultiColumnBarDeviceTest` | 9 | 9 | 9 | 9 |
| `MultiColumnPinchDeviceTest` | 6 | 6 | 6 | - |
| `EditorFileServiceDeviceTest` | 12 | 12 | 12 | - |
| `MainActivityTabPagesDeviceTest` | 3 | 3 | 3 | - |
| 其余 30 类 (平板竖屏跑全部 45 类) | - | - | 102 (20) | - |

平板竖屏全部 45 类在变基前的构建 07 上跑: 219 通过, 26 跳过 (没有安装对应插件, 没有 Shizuku, 或该尺寸不适用), 0 失败; 手机, 窄屏与阿拉伯语在变基后的构建 08 上跑; `ExplorerShizukuAccessDeviceTest` 与 `PluginCenterPanesDeviceTest` 在缩短文案后的构建 11 与最终的测试包上四种尺寸都重跑过. `ExplorerPanesResizeDeviceTest` 的横屏结果见第 2.4 节.

运行中遇到并已处理的 (都在测试里, 产品代码没有因此改动):

- `PluginCenterPanesDeviceTest.eachPaneKeepsItsScrollPositionThroughARecreation` (原有用例) 在手机上失败: 插件中心逐行放入条目, 用例只等第 2 栏列完就给两栏发滚动请求, 第 1 栏当时只有 7 行, 滚到第 24 行的请求被丢弃. 加临时日志确认与列表位置的代码无关 (修复前的宿主同样丢弃, 时序恰好错开); 改为等两栏都列完.
- 同一用例在阿拉伯语下失败, 信息里的清单看上去与期望完全相同: 夹具用 `"row%02d".format(i)` 生成标题, 条目在应用切到阿拉伯语之前生成 (ASCII 数字), 期望值在之后生成 (阿拉伯语数字). 起初误以为是等待超时 (放宽到 30 秒仍两次失败), 在同一条件下取到完整信息后查明; 改用 `Locale.ROOT`, 时限恢复原值, 阿拉伯语第一次运行即通过.
- 窄屏 (360dp) 变得更窄时, 插件中心页仍属同一组资源限定符, 系统只改变尺寸而不重建; 夹具原来要求必定重建, 放宽.
- 窄屏密度下韩语与西语的两条文案差一点排成三行: 韩, 西, 法, 日四种语言各缩短, 测试改用 218dp (比 230dp 少 5%) 核对, 为其他设备的字体留余量.
- `MultiColumnBarDeviceTest.arabicMirrorsTheBar` 在阿拉伯语平板上第一次失败 (拖动的时序), 原样重跑通过.

## 6. changelog, 手测清单与检查

- v6.8.1 changelog "修复" 三条 (10 种语言): 列表位置与收起的分类 (6.8.0 已有), 拒绝 Shizuku 授权没有说明 (6.8.0 已有), 受限目录不显示 Shizuku / Root 的失败原因 (6.8.0 已有). 列数漂移, 连续变化回到顶部, 重新读取设置时丢栏 (T69) 只在未发布的提交里, 不写. `generate_markdown.py` 重新生成 22 个文件.
- 手测清单: 第 7, 11 项的预期按最终行为核对, 第 4 节加一条已由测试覆盖的, 第 5 节补 T68, T71, T72; 项数不变 (15 项).
- 检查: `.python/check_translations.py` `CHANGELOG_TRANSLATIONS_OK languages=10`, `generate_markdown.py --check` `MARKDOWN_OK`, `tools/plugin-center/ascii_punctuation_check.py` 0 处非 ASCII 标点 (宿主仓库没有 `ApplicationTextPunctuationTest`); inrt 源码门禁 `inrt_gates.py source` 3 / 3; 设置清单 `inventory.py --check` 0 / 0 / 0 (新状态键 `ExplorerView.explorer_page` 已登记); `StaticReferenceGuardTest` 通过, 没有新增白名单.

## 7. 没有验证的与遗留

- "拒绝且不再询问" 的真实弹窗 (只有 Sui 有这个选项), 真实的 Root 拒绝 (模拟器没有 root 管理应用, 由单测核对错误页的文字), 折叠屏的展开与折叠 (与改变显示屏尺寸走同一条路径, 没有另外模拟).
- 既有失败, 与本批无关: `PrivilegedBackupUiDeviceTest.pathMenuOpensBackupsAndPreviewIsReadOnly` (第 3.2 节), 单测 camera 积压 (第 4 节), 自然横屏上的 `thePanesKeepTheirStateThroughARecreationAndARotation` (第 2.4 节).
- 抽屉的 Shizuku 开关, 无障碍管理与脚本的入口不等授权结果 (第 3.1 节), 本批没有改.

## 8. 真机复测

2026-11-30 维护者在小米平板 23046RP50C (968e9f18, Android 15 / HyperOS, 横屏, 简体中文) 上复测手测清单第 7, 11 项, **两项都通过**. 经维护者同意覆盖安装由 `e9ff03693` 的代码构建的 arm64-v8a 调试宿主 (APK 的 SHA-256 为 `88b8c47c044a43b624eec7ec04f718ba026435728e2c93b90c945e9232a3aca3`, 与实装的一致; 首次安装时间不变), 会话准备 "分栏 + 平铺" 横屏 4 栏与测试目录并截图, 分屏线, Shizuku 应用与授权弹窗都由维护者操作.

| # | 结果 | 观察 |
|---|---|---|
| 7 | 通过 | 4 栏 (每栏 3 个文件夹与 40 个文件) 各停在不同位置, 顶部都是露出一部分的条目. 维护者进入分屏并来回拖动分隔柄, 实测窗口宽度依次为 2880 -> 1428 -> 1885 -> 971 -> 1428 -> 1885 -> 2880 px. 回到全屏后目录都在, 前后截图逐栏比对: 第 1 - 3 栏的列表区域逐像素相同, 第 4 栏只有悬浮按钮所在的方块不同 (滚动后隐藏, 重建后显示), 四栏的位移都是 0 px. 维护者看到的结果也是四栏都在原位置, 没有卡顿或崩溃. 上图为分屏前, 下图为回到全屏后: ![分屏前后](P10-pad-split.png) |
| 11 | 通过 | 维护者先在 Shizuku 13.5.4 里关掉 AutoJs6 的授权, 回到文件页从第 4 栏的访问方式里选 Shizuku: 弹窗点 "拒绝" 后提示 "Shizuku 授权已被拒绝, 再次选择 Shizuku 可重新申请", 访问方式仍是 "普通访问"; 再选一次重新弹窗, 再拒绝, 提示再次出现; 第三次选择并点 "始终允许", 访问方式变为 Shizuku, 没有多余提示, 没有崩溃. 截图核对了三次弹窗与各次的访问方式, 提示文字由维护者看到 (截图脚本等的是主界面重新取得焦点, 而弹窗关闭后焦点回到路径菜单, 没有截到提示). |

同一次安装里维护者顺便看了 P11 (双指缩放方向), P12 与 P13 (对话框按钮与控件的默认颜色跟随主题色) 的真机观感, 都没有问题 (主题色为浅麦色, 浅色模式).

测后: 还原多栏设置, 启动目录, 双指缩放方向与页面状态 (偏好与安装前相比只差两项 "检查更新" 的时间戳), Shizuku 授权已由维护者恢复, 无障碍服务, 旋转与系统设置没有改动; 删除测试目录与推送的临时文件, 停在桌面. 平板上留下的是这次安装的宿主.
