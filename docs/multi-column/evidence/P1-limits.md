# P1 证据: 列数上限按屏幕计算 (2026-11-26, mc-limits)

条目: ROADMAP P1.1 - P1.5 (D1, T1 - T4, T15 - T17). 提交: P1.1 `db4e94ee0`, P1.2 `ae82f4418`, P1.3 `f65b62663`, P1.4 `ae9045da4`, P1.5 `fac86d3f1` (本文件随 P1.5 入库).

## 构建

- 隔离克隆 (基于 `ae82f4418`, 即 P1.2 提交时的 HEAD, 加上 P1.3 / P1.4 的文件), 经构建闸门 `:app:assembleAppDebug :app:assembleAppDebugAndroidTest :app:testAppDebugUnitTest --tests ...`. 共享工作区的 HEAD 此后被其他主题 (inrt-slim, issues, feedback-680) 与本主题的 P7 推进到 `8daa8bc70` (不涉及本条目的代码文件, 有 changelog 与 main / app 的 strings); 提交时按当时的 HEAD 重做了字符串与 changelog 的提交输入, 没有对新 HEAD 再做一次全量构建.
- P1.3 的中间提交 (对话框与字符串) 没有单独构建: 设备测试所用的构建同时含 P1.3 与 P1.4, P1.3 的文件不依赖 P1.4 的改动 (P1.4 只改说明文字, 设备测试与脚本).
- debug 宿主 versionName 6.8.1, versionCode 6642. 宿主 APK 来自含 T16 / T17 的构建 (14:24); 此后只改了设备测试 (横屏用例, 旋转还原, 置顶行步骤) 与设备脚本, 测试 APK 又重建了几次, 下面的设备结果以最后一个测试 APK 为准.

## 单元测试

`:app:testAppDebugUnitTest`, 7 类 58 例, 0 失败:

| 类 | 例数 | 覆盖 |
| --- | --- | --- |
| `ColumnPolicyTest` | 11 | 每列下限, `maxColumns` (1 - 16), 两个方向的上限, 固定值按列表宽度收紧, 自动不再封顶 4, 越界与非有限宽度 |
| `ExplorerColumnPolicyTest` | 11 | 文件列表 90dp: XQ-AT72 4 / 10, 小米平板 9 / 15, 360 x 640dp 4 / 7; 分屏与侧边导航栏收紧 |
| `PluginCenterColumnsTest` | 4 | 插件列表自动每列 320dp, 固定值每列至少 180dp, 安装向导与预加载随列数变化 |
| `ExplorerPathMenuSectionsTest` | 9 | 路径菜单 "列数" 行的副标题为收紧后的生效值 (存储 10 / 16 在手机上读作 "竖 4, 横 10"), 越界存储值读作 "自动" |
| `ExplorerKeysTest` | 12 | 候选键 1 - 16, 已存的 "自动" 与 1 - 4 读出不变, 越界值 |
| `SettingsRegistryGuardTest` | 8 | 新键的登记 |
| `SettingsDomainsTest` | 3 | 设置分类 |

`py -3.12 -I tools/settings/inventory.py --check` (输出指到临时目录): classification problems 0, default conflicts 0.

## 设备测试

设备: 模拟器 AVD_API_33 (只读, emulator-5790), 用 `wm size` / `wm density` 模拟三种屏幕. 模拟器最初在构建工作机上运行, 12:40 画面冻结, 13:08 重开后开机即段错误, 之后改在本机运行 (`AVD_LOCAL=1`):

| 尺寸 | wm | dp | 文件上限 竖 / 横 | 插件上限 竖 / 横 |
| --- | --- | --- | --- | --- |
| 手机 (等效 XQ-AT72) | 1096 x 2560 @ 420 | 418 x 975 | 4 / 10 | 2 / 5 |
| 平板 (等效小米平板 968e9f18) | 1800 x 2880 @ 340 | 847 x 1355 | 9 / 15 | 4 / 7 |
| 窄屏 (等效 G8441) | 720 x 1280 @ 320 | 360 x 640 | 4 / 7 | 2 / 3 |

最后一个测试 APK 的结果 (每种尺寸三个类共 21 例, 默认尺寸 1080 x 2400 @ 420 跑多选):

| 尺寸 | `ColumnsDialogDeviceTest` | `PluginCenterColumnsDeviceTest` | `PluginCenterRowPolishDeviceTest` (回归) | 合计 |
| --- | --- | --- | --- | --- |
| 手机 | 6 / 6 | 7 / 7 | 8 / 8 | OK (21) |
| 平板 | 6 / 6 | 7 / 7 | 8 / 8 | OK (21) |
| 窄屏 | 6 / 6 | 7 / 7 | 8 / 8 | OK (21) |
| 默认 | `PluginCenterMultiSelectDeviceTest` 10 / 10 | | | OK (10) |

- `ColumnsDialogDeviceTest` (新): 两组都是 "自动" 加 1 到横屏上限, 当前方向以外的数字照样可选, 当前方向超过上限的数字不可选 (手机竖屏 5 - 10); 点不可选的数字什么也不写, 点可选的写入; 存储值超过上限时选中收紧后的数字, 存储值不变, 点按选中的数字即写入它 (T16); 横屏时打开即滚动到横屏一组 (T17, 窄屏横屏时对话框放不下标题加这一组, 标题在顶端, 这一组占满余下的高度); 10 种语言在 360dp 宽时数字不溢出 (每个按钮完整显示在对话框内); 阿拉伯语时两组镜像排列.
- `PluginCenterColumnsDeviceTest`: 固定列数按屏幕与列表宽度收紧 (手机横屏 5, 存储竖 4 时竖屏 2), 网格随宽度, 设置与方向变化而不重新绑定; 页面, 菜单项与设置页共用同一组列数设置; 安装向导按列数分列.
- `PluginCenterMultiSelectDeviceTest`: 期望的列数改为按列表宽度收紧后的列数 (固定 2 列在列表窄于两个 180dp 单元格的 360dp 手机上是 1 列); 默认尺寸 (411dp) 下仍是 2 列, 多选的长按, 按钮状态与批量操作不变.
- 过程中遇到并处理的问题:
  - `thePageItsMenuItemAndTheSettingsPageShareTheColumnSettings` 首轮失败: 存储 4 在竖屏收紧为 2, 点已选中的 "2" 不写入. 由此有了 T16.
  - 置顶行步骤 (`PluginCenterColumnsDeviceTest`) 偶发失败, 置顶的条目被页面加载的真实列表替换: 页面分几帧提交首批条目, 被后来的提交取代的提交不再回调. 测试改为等列表 500ms 不再变化再插入, 被替换时再插入 (300ms 内最多一次).
  - 横屏用例最初在测试结束后留下 `user_rotation 1` (冻结与解冻旋转的竞态), 改为经 `settings` 还原.
  - 新开机的 AVD 上通知权限对话框挡住注入的点按, 测试前 `pm grant` `POST_NOTIFICATIONS`. 窄屏尺寸时模拟器一度画面冻结为白屏, 冷启动重开.
  - 宿主 APK 每次覆盖安装都只在本会话启动的模拟器上, 没有动维护者的真机.

## 设备脚本

同一台模拟器, 同一个宿主 APK. 截图留在会话临时目录, 未入库.

| 脚本 | 尺寸 | 结果 | 要点 |
| --- | --- | --- | --- |
| `tools/explorer/device_columns_check.py` | 手机 | 24 / 24 PASS | 自动: 竖屏 1 列, 横屏 3 列 (926dp); 对话框两组都是 "自动" 与 1 - 10, 竖屏 5 - 10 不可选; 横屏选竖 4 / 横 10 后列表 10 列, 转回竖屏 4 列, 软键盘弹出时仍是 4 列; 路径菜单 "列数" 行读作 "竖屏 4, 横屏 10"; "使用默认值" 回到自动; 文件选择器保持单列且没有 "列数" 行 |
| `tools/plugin-center/p9_columns_check.py` | 手机 | 9 / 9 PASS | 存储竖 4 / 横 5: 竖屏 2 列 (存储值不变), 横屏 5 列; 存储 16 / 16: 横屏 5 列, 竖屏 2 列; 自动: 竖屏 1 列 |
| `tools/plugin-center/p9_columns_check.py` | 平板 | 全部 PASS | 存储 16 / 16: 竖屏 4 列, 横屏 7 列; 存储竖 3 / 横自动: 横屏 4 列 (每列 320dp), 竖屏 3 列 (282dp 的单元格以标题前的小图标代替大图标) |
| `tools/explorer/device_wide_layout_check.py` | 平板 | 9 / 11 | 列数 (竖屏 847dp 2 列, 横屏 1283dp 4 列), 路径菜单面板, 目录访问与备份两个对话框 PASS; 两个方向的 "重命名收藏" 对话框打不开, 见下 |

- T17 之前 `device_columns_check.py` 在手机尺寸横屏时是 16 / 22: 横屏时对话框比屏幕高, 横屏一组落在可见区域以下, 脚本读不到. 这是 T17 的起因; 脚本也改为在对话框可以滚动时先滑到各组再读取与点按.
- `p9_columns_check.py` 有两处检查落后于插件中心的现状 (与列数无关), 本条目一并改了: Q95 在版本前的标记已由 T104 的标题末尾状态图标取代; 窄于 340dp (原为 260dp) 的单元格以标题前的小图标代替大图标 (Q209, T111, T112). 改之前平板尺寸存储竖 3 / 横自动的两次网格检查因 "大图标隐藏" 报 FAIL, 列数本身正确.
- `device_wide_layout_check.py` 的 "重命名收藏" 步骤找的是 `explorer_menu_favorite`, HEAD 里已是 `explorer_menu_favorites`, 添加收藏的入口也已改成导航行上的按钮, 属于脚本既有的过时步骤, 与列数无关, 本条目没有改它 (收藏的入口由 P7 在改).

## 检查

在共享工作区运行 (工作区里同时有其他会话未提交的改动, 结果对全部内容成立):

| 检查 | 结果 |
| --- | --- |
| `py -3.12 -I .python/check_translations.py` | `CHANGELOG_TRANSLATIONS_OK languages=10` |
| `py -3.12 .python/generate_markdown.py --check` | `MARKDOWN_OK languages=10 artifacts=22 mode=check` |
| `py -3.12 -I tools/size/inrt_string_owner.py --check` | 0 条该搬的字符串, 共用侧 0 处引用只在 app 风味声明的资源 |
| `py -3.12 -I tools/size/inrt_res_owner.py --gate` | 0 处引用, 0 个可搬候选 |
| `py -3.12 -I tools/size/inrt_move_list.py --gate` | 0 个文件, 0 个该搬的共用测试, 0 个混合 |
| `py -3.12 -I tools/plugin-center/ascii_punctuation_check.py --all` | 74 处非 ASCII 标点, 都是此前积压 (例如 `strings_legacy.xml`), 本条目改动的字符串, plurals 与 changelog 中 0 处 |

P1.5 的提交输入只含本会话的三条 changelog 改写 (工作区里还有其他会话未提交的条目), 在 `git archive` 导出的临时根里另跑了 `check_translations.py` 与 `generate_markdown.py --check`, 均通过.
