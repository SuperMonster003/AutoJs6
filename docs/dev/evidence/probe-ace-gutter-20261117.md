# 行号长按 (原生与 Ace 编辑器) 真机验收 (2026-11-17)

3-Probe Debugger ROADMAP P8.6 (Ace 编辑器的行号长按, Q177 B) 第 4 步的设备证据: 宿主 Ace 引擎接线之后, 两种编辑器长按行号都打开断点菜单; 新宿主配较早的 Ace 编辑器插件时长按行号保持原有行为, 菜单入口照常可用. 同时验证 Q198 A (停在代码左缘的手指不再被抽屉的探出取消, 从左缘滑动仍打开抽屉).

- 宿主: 隔离克隆构建, 共享 master 08cbc038d (P8 已落地) 之上的 45323ee2e (Ace 引擎接线), 9361104cc (changelog), 20e0aaedd (Q198 A 抽屉防护), 696f8f6bb (设备测试与脚本); debug 6.8.1 (6642), arm64-v8a, md5 8ba68874; 宿主测试包 md5 8298f3f6. 落地时变基到 f1b89a5f7, 对应提交为 d4e941ccf, bb6201d77 (changelog 在新基础上重新生成), bdf7c2cc6, ed315704e; 上游的 8 个提交没有改动这些代码文件, 代码与设备测试的构建相同.
- Ace 编辑器插件: 2.51.0 发布候选包 (versionCode 426, arm64-v8a, md5 ba7e36cb, 仓库 `docs/development/release-2.51.0.md`) 与设备上原装的 2.0.2 (versionCode 270, md5 a8526b8d).
- 驱动: `tools/debug/editor_gutter_long_press_check.py -s <序列号> --work <目录> backup | install | run [--shots <前缀>] | restore`, 运行 `EditorGutterLongPressDeviceTest` (3 项), 每项与每个检查点输出 PASS / FAIL. 触摸经 UiAutomation 注入到手指会停留的位置 (原生行号的中点, Ace 行号的左四分之一, 即抽屉边缘区内); 抽屉一项把合成事件直接交给编辑器视图 (两台测试设备都用手势导航, 其返回手势会拿走从边缘注入的滑动).
- JVM: `AceGutterLongPressWiringTest` (3), `EditorEdgeDrawerGuardTest` (5); `org.autojs.autojs.ui.edit.*` 全部通过.

| 设备 | Ace 插件 | 结论 | 说明 |
| --- | --- | --- | --- |
| Redmi 22120RN86C (bek749scrwv4wo8h, Android 13, API 33, MIUI, 中文, 手势导航) | 2.51.0 (426) | 3 PASS | 原生: 长按第 3 行弹出该行菜单, 不切换断点, 菜单 "添加断点" 生效, 点按第 6 行切换; Ace: 长按第 3 行 (行号左四分之一) 弹出该行菜单, 不切换断点, 菜单添加的断点出现在 Ace 行号栏, 点按第 6 行切换且不弹菜单, "编辑断点..." 打开光标所在第 9 行的菜单; 抽屉: 左缘按住 400 ms 不探出, 向右滑动打开抽屉 |
| 同上 | 2.0.2 (270) | 3 PASS | Ace: 长按第 3 行 2 秒内既不弹菜单也不切换断点 (原有行为), 点按照常切换, "编辑断点..." 照常打开菜单; 原生与抽屉同上 |
| OnePlus OPD2413 (63751f63, Android 15, API 35, ColorOS) | - | 未测 | 登记占用时设备已从 adb 断开, 等维护者重新连接并在手机上确认安装后补测 |

## 设备上发现的情况与处理 (Q198)

- 加防护之前, Redmi 上原生编辑器长按行号既不弹菜单也不切换断点. 测试记录的事件序列是按下后约 176 ms 收到坐标为 (0, 0) 的 ACTION_CANCEL, 调用栈为 `DrawerLayout$ViewDragCallback.peekDrawer` -> `DrawerLayout.cancelChildViewTouch`: 抽屉关闭时, 落在其边缘区 (20 dp, 系统手势区更宽时取其宽度) 的按下会让抽屉在 160 ms 后探出并取消子视图的触摸, 早于长按时限 (该机 300 ms). 原生编辑器的行号栏 54 px (该机 2.0 倍密度下 27 dp) 整个落在边缘区内; Ace 的行号栏更宽, 按在中线能触发, 按在左半边同样被取消.
- 维护者选 Q198 A: EditorView 让在代码左缘 48 dp 内按下的触摸不交给抽屉 (抽屉看到按下之后调用 `requestDisallowInterceptTouchEvent(true)`, 同时撤掉它的探出), 手指向右移动超过触摸阈值的一半后交还给抽屉, 从边缘滑动照常打开; 抽屉打开或被锁定时不处理.

## 截图

640 px 宽, Redmi 竖屏 (中文).

| 文件 | 内容 |
| --- | --- |
| `probe-ace-gutter-bek749scrwv4wo8h-6642-20261117-ace-menu.png` | Ace 编辑器 (插件 2.51.0) 长按第 3 行: "gutter-long-press.js 第 3 行" 的断点菜单 |
| `probe-ace-gutter-bek749scrwv4wo8h-6642-20261117-native-menu.png` | 原生编辑器长按第 3 行: 同一菜单 |
| `probe-ace-gutter-bek749scrwv4wo8h-6642-20261117-ace-earlier-plugin-held.png` | Ace 编辑器 (插件 2.0.2) 按住第 3 行之后: 没有菜单, 没有断点, 抽屉没有探出 |
