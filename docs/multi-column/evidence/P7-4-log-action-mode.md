# P7.4 证据: 日志页多选栏跟随主题色 (2026-11-26, mc-details)

条目: ROADMAP P7.4 (T14). 本文件与同名前缀的截图随 P7.4 的提交入库.

## 构建

与 P7.1 相同的构建 (隔离克隆, 基于 `5e9bc11e4`, 见 `P7-1-add-favorite.md`). debug 宿主 versionName 6.8.1, versionCode 6642.

## 设备测试

设备: 模拟器 AVD_API_33 (只读, emulator-5772, 在构建工作机上运行). `LogActionModeBarDeviceTest` 2 例, 全部通过. 主题色用浅色的黄 (#FFEB3B, 前景取日间色) 与深色的靛蓝 (#3F51B5, 前景取夜间色):

| 用例 | 覆盖 |
| --- | --- |
| `barFollowsTheThemeColorWhileItShows` | 长按日志行进入多选, 多选栏为纯色主题色; 多选栏显示期间主题色由黄改为靛蓝再改回黄, 多选栏每次都跟随 |
| `barKeepsItsColorsForANewCountAndASecondMultiSelect` | "全选" 后标题计数更新, 颜色不变; 退出多选后改主题色, 再次进入多选时为新的主题色 |

每次核对: 背景为主题色的 `ColorDrawable`; 标题, 关闭按钮与 "全选" / "复制" / "分享" 三个按钮的颜色按主题色亮度取日间或夜间色 (与 ThemeColorToolbar 相同); 把窗口绘制到位图后, 多选栏底部几行全部为主题色 (没有 AppCompat 默认背景画出的强调色底线), 多选栏及其下方一条区域都没有强调色 #03A9F4 (原先多选栏下方露出的蓝色条).

截图 `P7-4-log-action-mode.png`: 两个用例中的 6 个状态 (靛蓝: 进入多选, 再次进入, 全选; 黄: 进入多选, 改回黄色, 第二次多选).

## 排查其他 ActionMode 页面

日志页是唯一使用主 ActionMode 栏的页面, 其余没有改动: 回收站, 修订记录列表与文件管理器的选择模式用各自已跟随主题色的工具栏; 编辑器用浮动的文字选择模式; JsDialog 的 ActionMode 属于脚本; 打包应用没有这类页面.
