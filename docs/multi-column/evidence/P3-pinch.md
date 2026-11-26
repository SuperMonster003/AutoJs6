# P3 证据: 双指缩放与浮动条 (2026-11-26, mc-mode-scale)

条目: ROADMAP P3.1 - P3.3 (T8, T9, 派生 T21 - T27). 提交: P3.1 `2767e706b`, P3.2 `72fa826f6`, P3.3 见 ROADMAP (本文件随 P3.3 入库).

## 构建

- 隔离克隆 (基于 `56a9ff0f9`, 加上 P2 与 P3 的文件), 经构建闸门在工作机上运行 `:app:testAppDebugUnitTest`, `:app:compileInrtDebugKotlin` 与 `:app:assembleAppDebug :app:assembleAppDebugAndroidTest` (分别排队). 共享工作区的 HEAD 此后被其他主题推进 (inrt-slim, issues, feedback-680); P3.2 的代码文件中只有 `PluginCenterFragment.kt` 有其他会话未提交的改动, 提交时按当时的 HEAD 只合入本条目的改动.
- P3.3 提交后把克隆切到共享 HEAD `b03109a61` 复核: `:app:compileAppDebugAndroidTestKotlin :app:compileAppDebugUnitTestKotlin :app:compileInrtDebugKotlin` 通过, 下表与本主题有关的 6 个单测类共 50 例全部通过; 设备测试没有在新 HEAD 上重跑.
- debug 宿主 versionName 6.8.1, 设备测试用 x86_64 分包.

## 单元测试

`:app:testAppDebugUnitTest` 全量 8522 例, 失败 2 例, 跳过 30 例 (P3.2 的代码在克隆中, 22:36). 两例失败与本主题无关, 与 P2 证据所记相同, 是基线 `56a9ff0f9` 上的积压: `ScriptModuleArityTest.checksInTheSourceAgreeWithTheDeclaredCounts` 与 `PickResultTypeInitOrderTest`.

与本主题有关的类:

| 类 | 例数 | 覆盖 |
| --- | --- | --- |
| `ColumnPinchStepperTest` | 9 | 越过阈值才走一档, 捏合加列 / 张开减列, 一次大幅缩放走多档, 从 "自动" 出发按实际列数计并且只在改变时写入 (T22), 上下限与折返后过一个阈值才反应, 出发值超过上限时先收紧 (T21), 只有一个选项时不变, 无效倍数被忽略, 阈值须大于 1 |
| `MultiColumnPolicyTest`, `MultiColumnKeysTest` | 11, 4 | P2 的设置与生效值 (回归) |
| `ColumnPolicyTest`, `ExplorerColumnPolicyTest`, `PluginCenterColumnsTest` | 11, 11, 4 | 列数规则与两个列表的上限 (回归) |

## 检查

| 检查 | 结果 |
| --- | --- |
| `py -3.12 .python/check_translations.py` | `CHANGELOG_TRANSLATIONS_OK languages=10` (`--record-sync` 记录基线后) |
| `py -3.12 .python/generate_markdown.py --check` | `MARKDOWN_OK languages=10 artifacts=22 mode=check` |
| `py -3.12 -I tools/plugin-center/ascii_punctuation_check.py` | 默认路径 (自基线 `56a9ff0f9` 新增的行, 含 11 个 strings 目录与 10 个 changelog 文件) 387 行 / 37 个文件, 另查 `docs/multi-column/**` 与 changelog 402 行 / 24 个文件, 均 0 处非 ASCII 标点 |
| `py -3.12 -I tools/size/inrt_move_list.py --gate` | 0 / 0 / 0 |
| `py -3.12 -I tools/size/inrt_res_owner.py --gate` | 0 / 0 |
| `py -3.12 -I tools/size/inrt_string_owner.py --check` | 0 / 0 |
| `py -3.12 -I tools/settings/inventory.py --check` (输出指到临时目录) | classification problems 0, default conflicts 0, settings without default source 0 |

## 设备测试

设备: 模拟器 AVD_API_33 (只读, 在构建工作机上运行; P3.1 用 emulator-5774, P3.2 用 emulator-5644), 用 `wm size` / `wm density` 模拟三种屏幕 (同 P1, P2):

| 尺寸 | wm | dp |
| --- | --- | --- |
| 手机 (等效 XQ-AT72) | 1096 x 2560 @ 420 | 418 x 975 |
| 平板 (等效小米平板 968e9f18) | 1800 x 2880 @ 340 | 847 x 1355 |
| 窄屏 (等效 G8441) | 720 x 1280 @ 320 | 360 x 640 |

| 测试类 | 条目 | 手机 | 平板 | 窄屏 |
| --- | --- | --- | --- | --- |
| `MultiColumnBarDeviceTest` | P3.1 | 9 / 9 | 9 / 9 | 9 / 9 |
| `MultiColumnPinchDeviceTest` | P3.2 | 4 / 4 | 4 / 4 | 4 / 4 |

### P3.1 浮动条 (`MultiColumnBarDeviceTest`)

| 验收项 | 用例 |
| --- | --- |
| 出现, 3 秒后消失 | `theBarAppearsAtTheBottomAndHidesAfterThreeSeconds` |
| 触摸重新计时 | `aTouchOnTheBarHoldsTheTimerAndStartsItAgain`, `aPinchMovesTheSliderAndHoldsTheTimer` (缩放期间暂停计时, T25) |
| 滑块拖到各档即时生效, 松手后写入当前方向 | `theSliderLaysTheListOutAtEachStepAndStoresTheOrientationOnRelease` (另一方向不变, T22); `aChangeWithoutADragIsStoredAtOnce` (键盘 / TalkBack 调节每档立即写入) |
| 模式切换 | `theSegmentsSwitchTheModeAndTheGroupOfTheSlider` (以支持分栏的测试规格切换三段, 滑块随之改调 "列数", "分栏数" 或 "每栏列数") |
| 打开对话框 | `theButtonHidesTheBarAndOpensTheDialog` |
| RTL | `arabicMirrorsTheBar` |
| 系统 "操作执行时长" (T23) | `aLongerTimeToTakeActionKeepsTheBarLonger` |

### P3.2 接入 (`MultiColumnPinchDeviceTest`)

手势由 `UiAutomation.injectInputEvent` 注入 (两指各自的按下, 移动, 抬起, 与真实触摸一样经过窗口分发). 每次缩放后都核对: 列数逐档变化并写入当前方向的键, 另一方向的键不变; 浮动条出现; 两指下的条目 (焦点条目) 在屏幕上移动不超过 2 px; 没有长按, 选择不变; 下拉刷新的状态不变且没有开始刷新; 在主页上还核对页面不变, ViewPager 停在原页, Fab 不动.

| 用例 | 页面 | 内容 |
| --- | --- | --- |
| `onThePluginCenterPageAPinchChangesTheColumnsAndNothingElse` | 插件中心独立页 | 按住两倍长按时长的缩放不触发长按; 列表顶部的捏合与张开都不触发下拉刷新; 长按进入多选后缩放保持选择, 浮动条在多选工具栏之上; 刷新期间缩放不起作用也不显示浮动条; 单指仍能下拉刷新 |
| `theDeferredPluginsPageHasNoPinch` | "暂缓的插件" 页 | 没有缩放与浮动条 (T27) |
| `onThePluginsTabAPinchTurnsNoPageAndKeepsClearOfTheFloatingButton` | 主页插件标签 | 第一指朝左右任一侧的相邻页移动的捏合与张开都不翻页; 浮动条在 Fab 之上且不与它重叠 (T26); 列表顶部不触发下拉刷新; 长按进入多选 (Fab 隐藏) 后缩放保持选择, 浮动条在多选工具栏之上; 单指横滑仍能翻页 |
| `onTheMainFilePageAPinchTurnsNoPageAndOtherHostsHaveNone` | 主页文件页 | 同上一条的翻页, Fab, 下拉刷新, 多选各项; 把该列表的 `followsColumnSettings` 设为假 (文件选择对话框与悬浮窗脚本列表的 `ExplorerView` 即是如此) 后没有缩放, 改回真后恢复 |

平板尺寸有一轮整类运行在文件页 "长按进入多选" 一步没有进入多选 (注入的长按偶发未被识别, 与缩放无关), 该用例单独重跑 2 / 2 通过, 整类复跑 4 / 4 通过; 表中是最后一轮的结果.

手机尺寸上主页插件标签的实测位置 (像素): 浮动条 (32, 2034) - (1064, 2276), Fab (907, 2308) - (1054, 2455); 多选时浮动条 (32, 1968) - (1064, 2210), 多选工具栏 (0, 2242) - (1096, 2560); 手机竖屏列数上限 2.

### 调试中查明的几点 (测试写法, 不是产品问题)

- 较慢的模拟器上注入的单指横滑可能被计为零速度, 没有甩动时 ViewPager 要拖过约 0.6 个宽度才翻页, 所以 "单指仍能翻页" 的横滑跨 0.8 个宽度.
- API 33 上主页启动时申请通知权限 (`POST_NOTIFICATIONS`), 系统对话框夺走窗口焦点, 注入的手势落到对话框上; 测试在启动主页前授予该权限 (与 `ResumedMainActivity` 的做法相同).
- `ScaleGestureDetector` 的最小跨度是按屏幕物理密度计算的 27mm, `wm size` / `wm density` 不改变它: 本模拟器 (物理 1080 x 2400) 上为 446 px, 而窄屏模拟下列表宽 720 px, 两指沿宽度方向 (距两侧 40dp) 捏合到 0.7 时只相距 392 px, 检测器不开始缩放. 测试在两指沿列表方向的间距不够时把两指沿另一个方向斜过去 (同样的边距之内), 使间距保持在最小跨度的 1.08 倍以上. 真机窄屏 (G8441, 约 320 dpi) 的最小跨度约 340 px, 不受影响.
- 浮动条的隐藏动画 (90 ms) 期间它仍接收触摸. 窄屏上斜放的手指会落到正在淡出的浮动条上, 该指的事件不再经过列表; 测试等浮动条完全隐藏后再下指.

## P3.3 changelog

v6.8.1 "新功能" 中紧跟 "文件管理器列数选项" 一条, 10 种语言同时写入, 运行 `generate_markdown.py` 重新生成 `README.md`, `.readme/README-*.md` 与 `app/src/main/assets-app/doc/CHANGELOG*.md`, `check_translations.py --record-sync` 记录基线.
