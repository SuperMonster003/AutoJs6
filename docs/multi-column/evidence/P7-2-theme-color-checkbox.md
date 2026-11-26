# P7.2 证据: "不再询问" 等复选框跟随主题色 (2026-11-26, mc-details)

条目: ROADMAP P7.2 (Q6 (a), T14). 本文件与同名前缀的截图随 P7.2 的提交入库.

## 构建

与 P7.1 相同的构建 (隔离克隆, 基于 `5e9bc11e4`, 见 `P7-1-add-favorite.md`). debug 宿主 versionName 6.8.1, versionCode 6642.

## 设备测试

设备: 模拟器 AVD_API_33 (只读, emulator-5772, 在构建工作机上运行). `ExplorerThemeColorCheckBoxDeviceTest` 3 例, 全部通过. 每例依次在日间与夜间模式下以靛蓝 (#3F51B5) 与琥珀 (#FFC107) 两种主题色运行 (共 4 种组合, Activity 不重建, 主题色在两轮之间改变):

| 用例 | 覆盖 |
| --- | --- |
| `dontAskAgainOfTheAskDialogFollowsTheThemeColor` | 收藏夹页 "每次询问" 对话框的 "不再询问": 着色与对话框中其他控件相同 (主题色), 勾选后画出的像素是主题色而不是固定的蓝色强调色 #03A9F4 |
| `choicesOfTheFilenameEncodingDialogFollowTheThemeColor` | 压缩包 "文件名编码" 对话框的三个单选按钮: 只有选中项被勾选, 着色为主题色, 选中项画出主题色 |
| `recordFoldersOfTheRecentItemsMenuFollowsTheThemeColor` | 最近访问页 "更多" 菜单中 "记录文件夹" 的复选框由 `ExplorerThemeColorCheckBoxDrawable` 绘制, 颜色为按窗口背景调整对比度后的主题色 (勾选 2.3, 未勾选按 60% 透明度 1.9), 主题色改变后重新打开菜单即跟随 |

截图 `P7-2-theme-color-checkbox.png`: 三种控件 x 4 种组合.

## 排查其他对话框

文件管理器中其余带复选框或单选项的对话框此前已跟随主题色, 本条目没有改动: 点击动作设置, 文件扩展名, ScriptOperations, 回收站恢复, 批量重命名历史, 插件相关对话框, 文件选择器, 排序弹出菜单, 隐藏文件开关, 以及 NotAskAgainDialog 的各调用处. 列数对话框 (`ExplorerColumnsDialog`) 属于并行条目 P1 (mc-limits), 不在本条目范围内.
