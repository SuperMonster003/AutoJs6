# 行号长按 (原生与 Ace 编辑器) 真机验收 (2026-11-17 / 11-18)

3-Probe Debugger ROADMAP P8.6 (Ace 编辑器的行号长按, Q177 B) 第 4 步的设备证据: 宿主 Ace 引擎接线之后, 两种编辑器长按行号都打开断点菜单; 新宿主配较早的 Ace 编辑器插件时长按行号保持原有行为, 菜单入口照常可用. 同时验证 Q198 A (停在代码左缘的手指不再被抽屉的探出取消, 从左缘滑动仍打开抽屉) 与 Q199 A (被系统扣住, 抬起时才送达的按住也算长按).

- 宿主 (2026-11-17): 隔离克隆构建, 共享 master 08cbc038d (P8 已落地) 之上的 45323ee2e (Ace 引擎接线), 9361104cc (changelog), 20e0aaedd (Q198 A 抽屉防护), 696f8f6bb (设备测试与脚本); debug 6.8.1 (6642), arm64-v8a, md5 8ba68874; 宿主测试包 md5 8298f3f6. 落地时变基到 f1b89a5f7, 对应提交为 d4e941ccf, bb6201d77 (changelog 在新基础上重新生成), bdf7c2cc6, ed315704e; 上游的 8 个提交没有改动这些代码文件, 代码与设备测试的构建相同.
- 宿主 (2026-11-18, Q199): 隔离克隆 e2dfd00fa 之上的 Q199 A (CodeEditText 抬起时补判长按) 与新设备测试用例; debug 6642, arm64-v8a, md5 d472839e; 宿主测试包 md5 851e82b0. 落地时变基到 8ea37e1f1, 对应提交为 3686d4c40 (修复), 5d9434d7d (设备测试), 990ea86c4 (脚本只装插件, 打印安装失败原因); 上游的 12 个提交 (P10.2e 数据断点与插件中心) 没有改动这些文件, 变基后编译与 `org.autojs.autojs.ui.edit.*` 单测 (35 类 227 项) 通过.
- Ace 编辑器插件: 2.51.0 第一版候选包 (versionCode 426, arm64-v8a, md5 ba7e36cb, CRC32 1950b2f4) 与 Q199 后重建的候选包 (同为 426, 插件提交 2d0619a, arm64-v8a, md5 03d5b1c6, CRC32 ca58268f; 仓库 `docs/development/release-2.51.0.md`); 设备上原装的 2.0.2 (Redmi, versionCode 270, md5 a8526b8d) 与 2.0.4 (OnePlus, versionCode 274, md5 35854ef4).
- 驱动: `tools/debug/editor_gutter_long_press_check.py -s <序列号> --work <目录> backup | install | run [--shots <前缀>] | restore`, 运行 `EditorGutterLongPressDeviceTest` (11-17 为 3 项, Q199 后 4 项), 每项与每个检查点输出 PASS / FAIL. 触摸经 UiAutomation 注入到手指会停留的位置 (原生行号的中点, Ace 行号的左四分之一, 即抽屉边缘区内); 抽屉一项与迟到触摸一项把合成事件直接交给编辑器视图 (两台测试设备都用手势导航, 其返回手势会拿走从边缘注入的滑动; 迟到触摸是时间相隔 1.5 s 的按下与抬起一起送达).
- JVM: `AceGutterLongPressWiringTest` (3), `EditorEdgeDrawerGuardTest` (5); `org.autojs.autojs.ui.edit.*` 全部通过.

| 设备 | 宿主 | Ace 插件 | 结论 | 说明 |
| --- | --- | --- | --- | --- |
| Redmi 22120RN86C (bek749scrwv4wo8h, Android 13, API 33, MIUI, 中文, 竖屏, 手势导航) | 8ba68874 (11-17) | 2.51.0 第一版 (426) | 3 PASS | 原生: 长按第 3 行弹出该行菜单, 不切换断点, 菜单 "添加断点" 生效, 点按第 6 行切换; Ace: 长按第 3 行 (行号左四分之一) 弹出该行菜单, 不切换断点, 菜单添加的断点出现在 Ace 行号栏, 点按第 6 行切换且不弹菜单, "编辑断点..." 打开光标所在第 9 行的菜单; 抽屉: 左缘按住 400 ms 不探出, 向右滑动打开抽屉 |
| 同上 | 8ba68874 (11-17) | 2.0.2 (270) | 3 PASS | Ace: 长按第 3 行 2 秒内既不弹菜单也不切换断点 (原有行为), 点按照常切换, "编辑断点..." 照常打开菜单; 原生与抽屉同上 |
| OnePlus OPD2413 (63751f63, Android 15, API 35, ColorOS, 英文, 横屏, 手势导航) | 8ba68874 (11-18 补测) | 2.51.0 第一版 (426) | 1 PASS, 2 FAIL | 抽屉一项通过; 原生长按第 3 行变成点按 (切换了断点, 没有菜单), Ace 长按第 3 行左四分之一什么都没发生. 原因见下文 Q199. P8 面板测试同机通过: `EditorDebugPanelDeviceTest` 7 PASS 1 按设计跳过 (截图用例需参数), `EditorDebugUiDeviceTest` 3 PASS |
| 同上 | d472839e (Q199) | 2.51.0 重建 (426, ca58268f) | 4 PASS | 原生与 Ace 长按第 3 行左侧都在抬起时弹出该行菜单, 不切换断点; 迟到触摸一项同样弹出菜单; 点按, "编辑断点...", 抽屉同上 |
| 同上 | d472839e (Q199) | 2.0.4 (274) | 4 PASS | Ace: 长按与迟到触摸都什么都不做 (原有行为), 点按与 "编辑断点..." 照常; 原生与抽屉同上 |
| Redmi 22120RN86C | d472839e (Q199) | 2.51.0 重建 (426, ca58268f) | 4 PASS | 与 11-17 相同, 另加迟到触摸一项: 原生与 Ace 都弹出第 3 行菜单, 不切换断点 |
| 同上 | d472839e (Q199) | 2.0.2 (270) | 4 PASS | Ace 迟到触摸什么都不做; 其余同 11-17 |

每轮结束后设备都恢复原状: Redmi 宿主 6641 (md5 cee98c8d, 11-18 开始时所装) 与 Ace 2.0.2, OnePlus 宿主 6641 (md5 91844af8) 与 Ace 2.0.4; 测试包已卸载, `/data/local/tmp` 无残留, 已启用的无障碍服务不变. Android 15 拒绝用 `install -d` 把 release 插件从 426 降到 274 (`INSTALL_FAILED_VERSION_DOWNGRADE`), OnePlus 上先卸载 Ace 再装回 2.0.4, 插件自身的数据因此清空.

## 设备上发现的情况与处理 (Q198)

- 加防护之前, Redmi 上原生编辑器长按行号既不弹菜单也不切换断点. 测试记录的事件序列是按下后约 176 ms 收到坐标为 (0, 0) 的 ACTION_CANCEL, 调用栈为 `DrawerLayout$ViewDragCallback.peekDrawer` -> `DrawerLayout.cancelChildViewTouch`: 抽屉关闭时, 落在其边缘区 (20 dp, 系统手势区更宽时取其宽度) 的按下会让抽屉在 160 ms 后探出并取消子视图的触摸, 早于长按时限 (该机 300 ms). 原生编辑器的行号栏 54 px (该机 2.0 倍密度下 27 dp) 整个落在边缘区内; Ace 的行号栏更宽, 按在中线能触发, 按在左半边同样被取消.
- 维护者选 Q198 A: EditorView 让在代码左缘 48 dp 内按下的触摸不交给抽屉 (抽屉看到按下之后调用 `requestDisallowInterceptTouchEvent(true)`, 同时撤掉它的探出), 手指向右移动超过触摸阈值的一半后交还给抽屉, 从边缘滑动照常打开; 抽屉打开或被锁定时不处理.

## 设备上发现的情况与处理 (Q199)

- OnePlus 补测时 (宿主 8ba68874), 系统日志在每次长按时记录 `InputDispatcherExtImpl ... MotionEvent action_down is in interception region`: ColorOS 在手势导航下把离屏幕侧边 63 px (该机 2.625 倍密度下 24 dp; 窗口 insets 报告的 systemGestures 左右各 78 px) 以内的按下扣住, 直到抬起才把按下与抬起一起交给应用, 两者保留原来的时间. 测试在窗口回调上记录到按下送达时已晚约 1.5 s, 抬起的 `eventTime - downTime` 约 1.52 s. 原生编辑器因此在抬起时才见到按下, 长按计时器来不及运行, 当成点按切换了断点; Ace 页面看到按住超过 500 ms 却没有跑过计时器, 既不算点击也不算长按.
- 横屏下原生行号栏宽 76 px, 数字靠左, 平常按的位置几乎都在 63 px 内; Ace 行号栏宽 144 px (55 CSS px), 数字靠右, 按在数字上本来就在区外. 探针 (不提交的仪器测试, 同一构建) 的结果: 原生按在 x=19 变成点按, x=73 弹出菜单; Ace 按在 x=36 无反应, x=72 与 x=129 弹出菜单; 给行号附近 180 dp 高的一段设系统手势排除区后 x=19 / x=36 都弹出菜单, 排除整栏高度时第 9 行仍变成点按 (每条边 200 dp 的上限).
- 维护者选 Q199 A (推荐项): 行号栏的触摸从按下到抬起满长按时限, 一直在同一行, 而长按还没发生时, 在抬起时当作长按 (原生: 宿主 3686d4c40 的 CodeEditText; Ace: 插件 2d0619a 的页面脚本, 中途取消的触摸不补). 被扣住的长按在松手时弹出菜单, 其他设备照旧在按住时弹出. 设备测试新增 `aTouchDeliveredLateIsALongPress`, 用时间相隔 1.5 s 的按下与抬起在任何设备上复现这种送达方式.

## 截图

Redmi 竖屏 (中文) 640 px 宽; OnePlus 横屏 (英文) 960 px 宽.

| 文件 | 内容 |
| --- | --- |
| `probe-ace-gutter-bek749scrwv4wo8h-6642-20261117-ace-menu.png` | Ace 编辑器 (插件 2.51.0) 长按第 3 行: "gutter-long-press.js 第 3 行" 的断点菜单 |
| `probe-ace-gutter-bek749scrwv4wo8h-6642-20261117-native-menu.png` | 原生编辑器长按第 3 行: 同一菜单 |
| `probe-ace-gutter-bek749scrwv4wo8h-6642-20261117-ace-earlier-plugin-held.png` | Ace 编辑器 (插件 2.0.2) 按住第 3 行之后: 没有菜单, 没有断点, 抽屉没有探出 |
| `probe-ace-gutter-63751f63-6642-20261118-before-q199-native-held.png` | Q199 之前, OnePlus 原生编辑器按住第 3 行左侧 1.5 s 之后: 没有菜单, 第 3 行行号变成蓝底 (断点被切换) |
| `probe-ace-gutter-63751f63-6642-20261118-native-menu.png` | Q199 之后, OnePlus 原生编辑器长按第 3 行: "gutter-long-press.js, line 3" 的断点菜单 |
| `probe-ace-gutter-63751f63-6642-20261118-ace-menu.png` | Q199 之后, OnePlus Ace 编辑器 (插件 2.51.0 重建包) 长按第 3 行左四分之一: 同一菜单 |
| `probe-ace-gutter-63751f63-6642-20261118-ace-earlier-plugin-held.png` | OnePlus Ace 编辑器 (插件 2.0.4) 按住第 3 行之后: 没有菜单, 没有断点 |
