# P7.1 证据: 添加收藏 (2026-11-26, mc-details)

条目: ROADMAP P7.1 (D5). 本文件与同名前缀的截图随 P7.1 的提交入库.

## 构建

- 隔离克隆 (基于 `5e9bc11e4`, 加上本会话 P7.1 - P7.4 的提交输入共 34 个文件), 经构建闸门在构建工作机上运行 `:app:assembleAppDebug :app:assembleAppDebugAndroidTest :app:testAppDebugUnitTest --tests org.autojs.autojs.ui.explorer.ExplorerNavigationLayoutTest`, 用时 24 分钟; 加入 P7.3 的对比度修正 (只改 `ExplorerOptionsMenu.kt`) 后重新构建一次, P7.1 - P7.4 的设备测试最后一轮都在这次构建上运行. 没有在共享工作区构建: 其他会话未提交的 `ColumnsDialog.kt` 当时处于编译不过的中间状态. 共享工作区的 HEAD 此后推进到 `d8befcd0c` (只改 docs/issues 下的回复草稿, 不涉及本条目的文件).
- debug 宿主 versionName 6.8.1, versionCode 6642.

## 单元测试

`ExplorerNavigationLayoutTest` 7 例, 0 失败: 按 D19 顺序分两排 (添加收藏在收藏夹之前), 文字区高度, 第二排首尾与第一排首尾对齐, 第二排每个图标都在第一排某个图标的正下方, 按钮以图标为中心且 RTL 镜像, 过宽的文字限制在各自的空间内, 整排文字共用的缩小比例 (`labelScale`, 最多缩到 0.8 倍).

## 设备测试

设备: 模拟器 AVD_API_33 (只读, emulator-5772, 在构建工作机上运行, 1080 x 2400 @ 420dpi). `ExplorerAddFavoriteDeviceTest` 5 例, 全部通过:

| 用例 | 覆盖 |
| --- | --- |
| `pathMenuButtonAddsAndRemovesTheCurrentDirectoryAndTheFavoritesPageFollows` | 路径菜单按钮收藏当前目录后变为 "取消收藏" 且面板保持打开; 收藏夹页列出该目录; 再点一次取消收藏, 收藏夹页换成空列表提示 |
| `workingDirectoryAndArchivePagesCannotBeAdded` | 工作目录页上按钮禁用 (工作目录总在收藏夹首位, 读屏仍读 "收藏当前目录"), Fab 菜单项禁用并以 0.38 不透明度显示; 压缩包内的页面不可收藏 |
| `floatingActionMenuItemAddsAndRemovesTheCurrentDirectory` | Fab 菜单中紧挨 Fab 的一项 (在 "文件夹" 之下) 收藏与取消收藏当前目录, 文字随状态变化, 点击后菜单收起 |
| `secondRowLabelsFitInEveryLanguageOnAPhone` | 手机竖屏的全宽面板, 11 种语言 (de 代表没有对应目录时的默认 `values`), 两种状态: 第二排文字不省略, 最多两行, 单词不从中间断开, 不重叠, 图标在第一排图标的正下方 |
| `secondRowLabelsFitInEveryLanguageInTheWidePanel` | 同上, 横屏宽窗口 (2400 x 1080) 的 360dp 面板 |

宽窗口的 360dp 面板里第二排每个按钮的文字约有 160px, 放不下 12sp 的较长俄语单词: "Копировать путь" (复制路径, 在 HEAD 上就有同样的宽度上限) 与新文字 "Из избранного" 曾被从单词中间断开. `ExplorerNavigationRowView` 现在按排统一缩小字号 (最多 0.8 倍), 设备测试新增 "每行行尾必须是合法断行位置" 的断言, 本轮通过.

## 截图

- `P7-1-add-favorite.png`: 按钮收藏 / 取消收藏, 收藏夹页随之变化, Fab 菜单项两种状态, 工作目录页上按钮与 Fab 菜单项都禁用.
- `P7-1-languages-phone.png`: 手机竖屏, 11 种语言 x 两种状态的路径菜单前两排.
- `P7-1-languages-wide.png`: 宽窗口 360dp 面板, 11 种语言 x 两种状态.

## 设备脚本

`tools/explorer/device_panel_check.py` 的 layout 步骤改为检查 10 个按钮 (第二排 5 个, 添加收藏在收藏夹之前, 每个图标都在第一排对应图标的正下方). 本轮没有在设备上运行该脚本, 同样的布局断言由上面的设备测试覆盖.
