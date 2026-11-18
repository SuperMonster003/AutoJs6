# 编辑器调试面板的数据断点 真机验收 (2026-11-18)

3-Probe Debugger ROADMAP P10.2e (宿主编辑器内调试面板的数据断点) 的设备证据与截图. 调试核心的数据断点见 P10.2b (`docs/dev/debug-data-breakpoint-evaluation.md`, `DebugDataBreakpointsDeviceTest`), 面板本身见 `probe-p8-panel-20261117.md`, 目检清单见 `probe-p8-panel-e4-checklist.md` 的 "数据断点 (P10.2e)" 一节.

- 宿主: 隔离克隆构建 (共享 master 19a7c6e65 加本次改动), debug 6.8.1 (6641, 克隆内临时改版本号, 未提交), arm64-v8a, md5 47dba552; 宿主测试包 md5 a3fa3aa6.
- 驱动: `tools/debug/editor_debug_panel_check.py <序列号> [--shots <前缀> --out <目录>]`, 运行 `EditorDebugPanelDeviceTest` (10, 含截图用例, 未给 `--shots` 时跳过) 与 `EditorDebugUiDeviceTest` (3), 每项输出 PASS / FAIL. 本次新增 `dataBreakpointsOnAPropertyAnElementAndALocal` 与 `dataBreakpointConditionDisableAndGone`, `screenshotsLightAndDark` 加上数据断点的截图. 截图之后缩小为调色板 PNG (短边 640).
- JVM: `EditorDataBreakpointsTest` (7: 添加顺序与编辑留在原位, 上限取核心的 32, 只下发启用项且都是写入, 只采用最新一张表的答复, 失效事件与等待暂停, 每种问题都有文案, 停下原因的文案), `EditorDebugPanelStringsTest` (1, 11 个目录同名同占位符, 无全角标点), 以及 `org.autojs.autojs.ui.edit.*`, `org.autojs.autojs.core.debug.*`, `org.autojs.autojs.core.pref.*` 共 691 个用例 0 失败.

| 设备 | 结论 | 说明 |
| --- | --- | --- |
| Sony XQ-AT72 (QV710AF65F, Android 12, API 31, 英文, 竖屏) | 13 PASS | 数据断点两项: 变量页长按 `obj.n`, `list[1]`, `count` 经 "值改变时暂停..." 加入, getter 属性 `obj.g` 弹出不能监视的说明且不加入; 断点页数据断点组排在最前; 依次在第 8, 10, 12 行停下 (写于第 7, 9, 11 行), 摘要行写明位置, 新值与写入的行, 命中项高亮; 条件 `$newValue == 30` 只在循环写入 30 时停下 (第 14 行写入), 停用的 `count` 不停下并显示 "已停用", 重新启用后照常监视, 从行上删除 `obj.n`; `work()` 返回后 `count` 标为失效 (红色); 脚本的写入结果不受影响, 行断点仍随文件保存而数据断点不保存. P8 原 11 项同时通过 |
| Xiaomi Pad 23046RP50C (968e9f18, Android 15, API 35, HyperOS, 中文, 横放) | 13 PASS | 同上 |

## 设备上发现的情况与处理

- 第一轮手机上 `dataBreakpointConditionDisableAndGone` 失败: 函数返回后局部变量 `count` 没有标为失效. 原因在测试脚本: `work()` 里有对象字面量的 getter (嵌套函数), Rhino 因此把 `work()` 的局部变量放进激活对象, 函数返回后仍可能被闭包写入, 调试核心按设计不判失效 (只有寄存器局部变量随帧结束, 与核心设备用例的 `work(n)` 一致). 测试脚本改为由脚本末尾的 `makeObj()` 创建带 getter 的对象 (行号不变), 之后两台都通过. 面板代码未改.
- 手机上完整运行时 P8 的 `panelShowsWhileDebuggingWithThreeHeights` 偶发 1 次 (大半屏档的高度 1515, 按当时空间应为 1534, 吸附动画期间软键盘增强栏出现改变了可用空间), 单独重跑 3 / 3 通过, 再次完整运行 12 PASS + 截图用例跳过. 与数据断点无关, 未改.

## 截图

数据断点的截图来自 `dataBreakpointsOnAPropertyAnElementAndALocal` (不能监视, 列表, 摘要行, 命中), `dataBreakpointConditionDisableAndGone` (对话框, 失效) 与 `screenshotsLightAndDark` (浅色与深色的断点页和对话框, 数据断点设在 P8 示例脚本的 `deep` 上). 手机为英文, 平板为中文.

| 文件 | 内容 |
| --- | --- |
| `probe-p10-2e-panel-QV710AF65F-6641-20261118-unwatchable.png` | 长按 getter 属性 `obj.g`: 说明对话框 (标题写明变量, 内容为原因) |
| `probe-p10-2e-panel-QV710AF65F-6641-20261118-list.png` | 断点页: 数据断点组 (`obj.n`, `list[1]`, `count`, 方形图标, 等宽字体) 在行断点的文件组之前 |
| `probe-p10-2e-panel-QV710AF65F-6641-20261118-summary.png` | 收为摘要行: "obj.n changed to 5 (written at line 7)" |
| `probe-p10-2e-panel-QV710AF65F-6641-20261118-hit.png` | 同一次停下的断点页: 命中的 `obj.n` 高亮 |
| `probe-p10-2e-panel-QV710AF65F-6641-20261118-dialog.png` | `obj.n` 的数据断点对话框: 条件 `$newValue == 30`, 命中次数折叠, 移除按钮 |
| `probe-p10-2e-panel-QV710AF65F-6641-20261118-gone.png` | `work()` 返回后停在第 20 行: `count` 一行为红色的失效原因 |
| `probe-p10-2e-panel-QV710AF65F-6641-20261118-light-breakpoints.png` / `-dark-breakpoints.png` | 浅色与深色: 数据断点 `deep` 与 P8 的普通, 条件, 停用, 日志点断点 |
| `probe-p10-2e-panel-QV710AF65F-6641-20261118-light-dialog.png` / `-dark-dialog.png` | 浅色与深色: `deep` 的数据断点对话框 (条件的提示写明 `$newValue`) |
| `probe-p10-2e-panel-968e9f18-6641-20261118-*.png` | 平板横向 (中文), 同上 10 张 |

## 示例脚本

目检时可用 (仪器测试的 `SCRIPT_DATA`, 写文件一行换成 `console.log`). 在第 6 行加断点后开始调试, 停下后在变量页长按 `obj` 下的 `n` 与 `g`, `list` 下的 `1`, 以及 `count`:

```js
var report = [];
function work() {
    var count = 0;
    var obj = makeObj();
    var list = [10, 20, 30];
    report.push('start');
    obj.n = 5;
    report.push('n' + obj.n);
    list[1] = 99;
    report.push('e' + list[1]);
    count = 7;
    report.push('c' + count);
    for (var k = 0; k < 5; k++) {
        obj.n = k * 10;
    }
    report.push('k' + obj.n);
    return count;
}
work();
report.push('done');
console.log(report.join('|'));
function makeObj() {
    return { n: 1, get g() { return 2; } };
}
```

两台设备测前 pull 备份现装宿主 (6641, md5 c0af6dde), 测后装回并核对 md5 一致, 卸载本次安装的宿主测试包, `/data/local/tmp` 无残留.
