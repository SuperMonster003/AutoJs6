# P7.3 证据: "更多" 子菜单标题跟随主题色 (2026-11-26, mc-details)

条目: ROADMAP P7.3 (T14). 本文件与同名前缀的截图随 P7.3 的提交入库.

## 构建

与 P7.1 相同的隔离克隆 (基于 `5e9bc11e4`), 加上下面 "对比度按实际绘制的背景计算" 的改动后重新构建 `:app:assembleAppDebug :app:assembleAppDebugAndroidTest` (构建工作机, 3 分钟). debug 宿主 versionName 6.8.1, versionCode 6642.

## 设备测试

设备: 模拟器 AVD_API_33 (只读, emulator-5772, 在构建工作机上运行). `ExplorerSubmenuHeaderDeviceTest` 2 例, 全部通过. 每例依次在日间与夜间模式下以靛蓝 (#3F51B5) 与琥珀 (#FFC107) 两种主题色运行 (共 4 种组合, Activity 不重建, 主题色在两轮之间改变):

| 用例 | 覆盖 |
| --- | --- |
| `moreSubmenuHeaderOfAFileRowFollowsTheThemeColor` | 文件行 "更多" 菜单中的 "更多" 子菜单 |
| `moreSubmenuHeaderOfADirectoryRowFollowsTheThemeColor` | 目录行 "更多" 菜单中的 "更多" 子菜单 |

每次核对: 标题文字带一个覆盖整个标题的颜色 span, 颜色等于 `ExplorerOptionsMenu.headerTitleColor`; 把子菜单窗口绘制到位图后, 标题区域的背景 (出现最多的像素) 与日间 / 夜间模式一致, 标题颜色与该背景的对比度至少 4.5, 画出的像素含标题颜色且不含固定强调色 #03A9F4.

本轮实测 (文件行与目录行相同):

| 组合 | 标题颜色 | 背景 | 对比度 |
| --- | --- | --- | --- |
| 日间 靛蓝 | #3F51B5 | #FAFAFA | 6.58 |
| 日间 琥珀 | #8C6800 | #FAFAFA | 4.91 |
| 夜间 靛蓝 | #A4ADDF | #303030 | 6.05 |
| 夜间 琥珀 | #FFC107 | #303030 | 8.10 |

对比度按实际绘制的背景计算: AppCompat 的弹出菜单背景是浮层颜色 (`android:colorBackgroundFloating`) 与 9-patch 相乘, 日间模式下白色浮层画出来是 #FAFAFA (与窗口背景相同). 最初只按白色调整的琥珀色是 #967000, 在 #FAFAFA 上对比度只有 4.36, 设备测试因此失败. `headerTitleColor` 现在先按浮层颜色调整, 再按窗口背景调整, 两者都至少 4.5.

测试在探针 Activity 中以带夜间配置的 `ContextThemeWrapper` 创建文件管理器, 夜间截图里文件管理器之外的区域仍是探针 Activity 的日间窗口背景, 与产品无关.

截图 `P7-3-submenu-header.png`: 文件行与目录行 x 4 种组合.

## 其他子菜单

插件分组与 "AutoJs4" 的子菜单标题走同一段代码 (`ExplorerOptionsMenu.headerTitle`), 不另行测试.
