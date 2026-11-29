# P11 证据: 双指缩放方向 (2026-11-29, mc-pinch-direction)

条目: ROADMAP P11.1 - P11.3 (附录 A Q21, Q22). 本批派生 T80 - T83, 没有新的待决事项 (T84 - T89 与 Q23 - Q25 未用). 提交见 ROADMAP P11 各条.

## 1. 构建与环境

- 构建: 隔离克隆 `E:/.cache/mc-pinch-direction-host`, 起点为共享工作区当时的 HEAD `1fb33b66d`, 加本批改动; 经构建闸门在工作机上运行 `:app:assembleAppDebug :app:assembleAppDebugAndroidTest` (宿主构建 02), 设备测试改动后只重编测试包 (测试包 05).
- 模拟器: 工作机上的 AVD_API_33 只读启动 (`avd.sh -avd AVD_API_33 -port 5792 -read-only -no-snapshot`), 设备测试经 `tools/multi-column/device_matrix_check.py`, 尺寸: 手机 1096x2560 @ 420 (418 x 975dp), 窄屏 720x1280 @ 320 (360 x 640dp), 平板 1800x2880 @ 340 (847 x 1356dp); 阿拉伯语为应用语言 (`--rtl`, `-e expectRtl true`).
- 真机: 没有使用, 没有在任何真机上安装宿主.

## 2. P11.1 设置与手势

- 设置键 `key_$_multi_column_pinch_direction` (候选 `_enlarge_items` 默认 / `_more_columns`), 归分类 `explorer`, 两个界面的 `MULTI_COLUMN` 都读写它 (T80). 枚举 `MultiColumnPinchDirection`, 接口 `MultiColumnStore.pinchDirection` / `setPinchDirection`.
- 手势: 只有 `ColumnPinchStepper` 变了. `MORE_COLUMNS` 时把比例取倒数, 之后的阈值 (1.25 一档), 上下限 (T21), 受阻方向不累积都走同一段代码; `MultiColumnPinch` 在每次缩放开始时读取方向 (T83). 锚点 (`ColumnPinchGesture.keepAnchor`), 写入时机 (T22), 浮动条与滑块没有改动.
- 设置清单: `tools/settings/classification.json` 增加该键与两个候选, `docs/settings/inventory.md`, `defaults.md` 重新生成, `--check` 为 0 / 0 / 0.

## 3. P11.2 对话框

- "多栏显示" 对话框末尾一行 "双指张开时" 与两个单选: "放大条目 (列数减少)" (默认) / "增加列数"; "分栏" 模式下写 "放大条目 (分栏数减少)" / "增加分栏数"; 下面一行小字 "捏合时效果相反. 文件管理器与插件中心共用此设置." (T82). 选项与小字可换行. 选择只写入设置, 不改变排列, 副标题不显示它 (T83).
- "使用默认值" 连它一起恢复 (T81).
- 对话框底部 "关闭" 按钮的颜色不在本批改动之内 (P12).
- 截图: 手机 zh-CN `P11-pinch-direction-phone.png` (平铺, 内容一屏放得下); 窄屏 360dp 的 ja / ru / fr / ar `P11-pinch-direction-narrow-languages.png` (分栏, 滚到底). 阿拉伯语镜像正确, 长文字换行不截断.

## 4. 单元测试

`testAppDebugUnitTest` (工作机), 9 类 79 例全部通过: `ColumnPinchStepperTest` 14 (本批 +5: 默认方向不变; "增加列数" 时张开递增, 捏合递减; 阈值相同; 到达上下限后受阻方向不累积; 只有一个可选值时不变, 无效比例忽略), `MultiColumnKeysTest` 5 (本批 +1: 两个界面读写同一个键, 默认值, 未知值读作默认值且不改写, "使用默认值" 删除它), `MultiColumnPolicyTest` 11, `ExplorerKeysTest` 14, `ExplorerColumnPolicyTest` 11, `PluginCenterKeysOrdinalsTest` 2, `SettingsDomainsTest` 3, `MiscStateKeysTest` 10, `StaticReferenceGuardTest` 9.

## 5. 设备测试

测试包 05, 宿主构建 02. 表中是 "通过 / (通过 + 失败)", "第 2 次" 表示第一次有用例失败, 由 `device_matrix_check.py` 原样重跑一次后通过.

| 类 | 手机 | 窄屏 | 平板 | 阿拉伯语 手机 | 阿拉伯语 窄屏 | 阿拉伯语 平板 |
|---|---|---|---|---|---|---|
| `ColumnsDialogDeviceTest` | 11 / 11 | 11 / 11 | 11 / 11 | 11 / 11 | 11 / 11 | 11 / 11 |
| `MultiColumnPinchDeviceTest` | 6 / 6 | 6 / 6 | 6 / 6 | 6 / 6 | 6 / 6 | 6 / 6 |
| `MultiColumnBarDeviceTest` | 9 / 9 | 9 / 9 | 9 / 9 | 9 / 9 | - | - |
| `ExplorerPanesDeviceTest` | 11 / 11 | 11 / 11 | 11 / 11 | 11 / 11 | - | - |
| `PluginCenterPanesDeviceTest` | 10 / 10 | 10 / 10 | 10 / 10 | 10 / 10 | - | - |
| `PluginCenterColumnsDeviceTest` | 7 / 7 | 7 / 7 | 7 / 7 | - | - | - |
| `PluginIconGestureDeviceTest` | 10 / 10 | 10 / 10 | 10 / 10 | - | - | - |
| 合计 | 64 / 64 | 64 / 64 | 64 / 64 | 47 / 47 | 17 / 17 | 17 / 17 |

本批增补的用例:

- `MultiColumnPinchDeviceTest.onTheMainFilePageTheDirectionSettingAppliesToEveryMode` 与 `inThePluginCenterTheDirectionSettingAppliesToEveryMode`: 在文件页与插件中心各走 "平铺" / "分栏 + 平铺" / "分栏" 三种模式, 页面保持打开, 依次设为默认, "增加列数", 再设回默认 (不重进页面即生效); 每个取值做一次应当增加的手势 (1 -> 2), 一次应当减少的 (2 -> 1), 再在下限做一次 (仍为 1). 每一步核对: 该模式的数字与存储值, 另一方向与其他组的数字不变, 浮动条滑块的位置 (两个方向下都从左到右递增), 两指下的行的顶部移动不超过 2 px (手机实测都是 0 px, 例如文件页 797 -> 797, 插件中心 809 -> 809).
- `ColumnsDialogDeviceTest.theDirectionOfThePinchIsSharedByTheDialogsOfBothPages`: 在一个界面的对话框选择 "增加列数", 存储值随之变化, 另一个界面的对话框显示同一选项; "使用默认值" 后两个界面都回到默认; 选择方向不触发排列改变的回调; 打开对话框不写入; 未知的存储值显示为默认值且不改写. 其余用例增补: 三种模式下该行都显示且文字跟随模式, 切换模式后保留; 11 种语言, 各种宽度下标题, 选项与小字逐行完整 (没有省略, 没有超出视图宽度, 选项不重叠); 阿拉伯语从右到左排列; 选项的无障碍角色是单选按钮, 朗读内容为其文字, 选中状态正确.
- 其他类只补了存储接口的实现, 或在用例前后保存并清除该键 (`MultiColumnBarDeviceTest`, `ExplorerPanesDeviceTest`, `PluginCenterPanesDeviceTest`).

运行中遇到并已处理的:

- 窄屏的两个新用例第一次 (测试包 03) 失败, 提示锚点行移动了 114 / 182 px (正好一行高). 原因在测试: 两指中心落在屏幕正中, 即两列的分界线上 (720 / 2 = 360 px), 测试取到右列的行, 手势取到左列的行. 测试改为偏离正中 12dp; "分栏" 模式下栏宽 180dp, 两指放不下检测器的最小跨度 (27 mm, 按模拟器的物理密度 420 计算), 测试把两侧余量收到 12dp. 应用代码没有改.
- `ColumnsDialogDeviceTest` 第一次 10 / 11: 断言用 `Layout.getLineWidth` 把行尾空格算进了行宽, 改用 `getLineMax`.
- 测试包 03 的一轮里另有两处偶发, 之后的完整一轮没有再出现: `PluginCenterPanesDeviceTest.theSelectionIsOneForAllPanes` 在手机与窄屏各有一次 "No row nodejs in pane 0" (列表尚未加载完), 重跑通过; `PluginIconGestureDeviceTest.homeViewPagerCanTakeOverASwipeStartingOnTheIcon` 在窄屏连续两次失败, 单独运行与之后的完整一轮都是 10 / 10 (该用例自带 ViewPager, 不经过本批代码).

## 6. changelog 与检查

- v6.8.1 changelog 10 种语言: 双指缩放一条的括号里并入 "可在 "多栏显示" 对话框的 "双指张开时" 一行改为相反的方向, 文件管理器与插件中心共用", 不另开一条; `generate_markdown.py` 重新生成 22 个文件.
- `docs/multi-column/manual-test-checklist.md`: 第 1, 2, 12 项写明方向 (第 1 项多做一次 "增加列数"), 第 5 节补 T81 - T83, 项数不变 (15 项).
- 检查: `.python/check_translations.py` `CHANGELOG_TRANSLATIONS_OK languages=10`, `generate_markdown.py --check` `MARKDOWN_OK`, `tools/plugin-center/ascii_punctuation_check.py` 0 处非 ASCII 标点 (宿主仓库没有 `ApplicationTextPunctuationTest`, 它只在插件仓库); inrt 三门禁 (`inrt_move_list.py --gate`, `inrt_string_owner.py --check`, `inrt_res_owner.py --gate`) 全为 0; 设置清单 `inventory.py --check` 0 / 0 / 0.
- 11 个语言目录的字符串各 6 条.

## 7. 没有验证的

- 真机手感 (两个方向的节奏与习惯) 留给维护者, 见手测清单第 1, 2 项.
- TalkBack 的实际朗读没有在真机上听, 只核对了无障碍节点 (角色, 选中状态, 文字).
