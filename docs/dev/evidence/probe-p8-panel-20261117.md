# 编辑器调试面板 真机验收 (2026-11-17)

3-Probe Debugger ROADMAP P8 (宿主编辑器内调试界面升级) P8.1 - P8.4 的设备证据, 与 P8.5 的截图. 面板的说明见提交 "feat(editor-debug): debug panel at the bottom of the code editor", 目检清单见 `probe-p8-panel-e4-checklist.md`.

- 宿主: 隔离克隆构建 (共享 master 33a8a6ddb 的代码: 2208c8c59 与 33a8a6ddb 两笔, 基于 d1a141ab0), debug 6.8.1 (6641, 克隆内临时改版本号, 未提交), arm64-v8a, md5 f47bf500; 宿主测试包 md5 7b51a298.
- 驱动: `tools/debug/editor_debug_panel_check.py <序列号> [--shots <前缀> --out <目录>]`, 运行 `EditorDebugPanelDeviceTest` (8, 含截图用例, 未给 `--shots` 时跳过) 与 `EditorDebugUiDeviceTest` (3, 改用面板), 每项输出 PASS / FAIL. 截图由 `screenshotsLightAndDark` 与其他用例在设备上截取 (`--shots`), 之后缩小为调色板 PNG.
- JVM: `DebugPanelHeightsTest` (6), `DebugVariableTreeTest` (8), `EditorBreakpointStoreTest` (8), `EditorBreakpointGutterTest` (5), `EditorDebugPanelStringsTest` (1, 11 个目录的文案同名同占位符, 无全角标点), `EditorDebuggerShownTextTest` (2), 以及 `org.autojs.autojs.ui.edit.*`, `ScriptRequire*`, `StaticReferenceGuardTest`, `EditorPlugin*` 共 252 个用例通过.

| 设备 | 结论 | 说明 |
| --- | --- | --- |
| Sony XQ-AT72 (QV710AF65F, Android 12, API 31, 英文, 竖屏) | 11 PASS | 三档拖拽, 点按摘要行收起与展开, 横屏后按新空间保持半屏档并转回; 变量展开与长按修改值 (脚本按新值继续); 监视的添加, 刷新与随文件保存; 两个线程与帧切换 (单步作用于所选线程); 模块文件的帧只读显示并恢复; 断点菜单, 条件断点与日志点 (日志点写入控制台不停下), 列表的启用, 停用, 删除与跳转; 重新打开文件后断点仍在; P1.9 的工具栏流程, UI 线程的断点自动继续 (Q111 B), 被其他前端控制时先提示 (T5) |
| Xiaomi Pad 23046RP50C (968e9f18, Android 15, API 35, HyperOS, 中文, 横放) | 11 PASS | 同上; 旋转部分跳过 (见下), 面板在当时的空间中保持档位 |

## 设备上发现的情况与处理

- 平板转动时 HyperOS 重建 EditActivity (`shouldRelaunchLocked = true`), 调试会话随之结束. EditActivity 的 `configChanges` 原为 `orientation|keyboardHidden|screenSize|locale`, 加上 `smallestScreenSize|screenLayout` 后不再重建 (这两项也是分屏调整大小时不重建所需).
- 平板忽略应用的方向请求 (大屏策略; 物理方向为横向时请求竖屏无效), 仪器测试无法驱动旋转. 测试在 sw >= 600dp 的设备上请求不生效时跳过旋转部分, 手机上仍要求转过去并转回. 平板上的旋转与分屏列入目检清单.
- 开启自动旋转且平放的手机在请求 "未指定方向" 后保持横屏, 测试改为明确请求转回起始方向, 两次方向请求之间停顿 1.5 s (Android 14+ 可能忽略一秒内的连续请求).
- 平板偶尔整段丢弃注入的拖拽手势 (面板完全没动, 3 次运行中 1 次), 测试此时重发一次; 事件时间改为发送时的时钟.
- 其他文件的帧: 调试核心给出的模块源码带 `require` 的函数包装 (`function (exports, require, module, __filename, __dirname) {` 与末尾 `}`), 编辑器显示时去掉 (包装与第一行同行, 行号不变).

## 截图

浅色与深色各 6 张 (变量, 监视, 调用栈, 断点, 摘要行, 断点对话框), 断点停在示例脚本第 4 行 (`inner` 内), 第 8 行为条件断点, 第 16 行为停用的断点, 第 19 行为日志点. 截图取自变基前的构建 (md5 5df62610, 面板代码相同, 基底为 9d58f7f8e), 两台设备当时也是 11 PASS. 手机为英文, 平板为中文.

| 文件 | 内容 |
| --- | --- |
| `probe-p8-panel-QV710AF65F-6641-20261117-light-variables.png` / `-dark-variables.png` | 手机竖屏: 变量页, 局部作用域展开 (`this`, `depth`, `deep`), 全局折叠 |
| `probe-p8-panel-QV710AF65F-6641-20261117-light-watch.png` / `-dark-watch.png` | 监视页: 添加按钮, `log.length` 与 `deep + 1` 的值 |
| `probe-p8-panel-QV710AF65F-6641-20261117-light-call-stack.png` / `-dark-call-stack.png` | 调用栈页: 主线程与工作线程, 主线程的三帧 |
| `probe-p8-panel-QV710AF65F-6641-20261117-light-breakpoints.png` / `-dark-breakpoints.png` | 断点页: 普通, 条件, 停用, 日志点 |
| `probe-p8-panel-QV710AF65F-6641-20261117-light-summary.png` / `-dark-summary.png` | 收为摘要行 |
| `probe-p8-panel-QV710AF65F-6641-20261117-light-dialog.png` / `-dark-dialog.png` | 第 8 行的断点对话框 (条件, 命中次数折叠, 启用) |
| `probe-p8-panel-QV710AF65F-6641-20261117-1-rotated.png` | 手机横屏: 面板保持半屏档 |
| `probe-p8-panel-QV710AF65F-6641-20261117-3-other-file.png` | 停在 `require` 的模块中: 只读显示模块文件 |
| `probe-p8-panel-968e9f18-6641-20261117-light-*.png` / `-dark-*.png` | 平板横向 (中文), 同上 6 张 |

## 示例脚本

目检时可用 (仪器测试的 `SCRIPT_THREADS`, 最后一行的写文件换成 `console.log`):

```js
var log = [];
function inner(depth) {
    var deep = depth * 2;
    log.push(deep);
}
function outer() {
    var outerLocal = 'outer';
    inner(3);
}
var worker = threads.start(function () {
    for (var k = 0; k < 400; k++) {
        var inThread = 'thread' + k;
        sleep(50);
    }
});
sleep(300);
outer();
worker.interrupt();
console.log(log.join('|'));
```

两台设备测前 pull 备份现装宿主 (6641, md5 c0af6dde), 测后装回并核对 md5 一致, 卸载本次安装的宿主测试包, `/data/local/tmp` 无残留.
