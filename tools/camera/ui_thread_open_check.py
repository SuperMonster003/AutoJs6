"""Checks `camera.open()` and the discovery calls on the UI thread of a ui script and the frame rounds of the script
dispatcher on a device (3-Prism Camera roadmap appendix D Q44 (b), Q51 (b) / Q53 A and Q43 (a)), and the order of
`error` and `close` of a session opened in the background while the script thread sleeps (appendix D Q62 (a)).

Usage: py -3.12 -I tools/camera/ui_thread_open_check.py -s SERIAL [--host-apk APK] [--phases LIST] [--seconds 30]
       [--min-fps N] [--block 3000] [--via home|lock] [--keep]

The host must be a build with the `camera` module and 3-Prism Camera must be installed with the camera permission
granted. --host-apk installs that host build first (adb install -r) and prints its MD5. Each phase pushes one generated
script, brings the host launcher activity to the front, runs the script through RunIntentActivity and reads its result
file. One line per check: PASS / FAIL / INFO with the key values. At the end the events and crash buffers of logcat are
searched for an ANR or a crash of the host since the start (any one fails the run).

- discovery (Q51 (b) / Q53 A): in a fresh host process (force-stopped first, so the plugin is not bound yet) a ui script
  calls `camera.list()`, `capabilities()`, `isAvailable()` and `requestPermission()` on the UI thread: each must return
  a Promise within 1 s, and they must resolve (a non-empty list, an object, true, true); then `camera.list(callback)`
  on the UI thread and `camera.capabilities(callback)` on a worker thread return undefined and call back once on the
  calling thread with `(value, null)`, the synchronous `list()` / `isAvailable()` on that worker thread still return
  the values, any other argument than one callback fails with INVALID_ARGUMENT, and a 50 ms UI timer never stalls for
  1 s or more.
- starve (Q43): a script analyzes 640x480 frames with a callback that sleeps 300 ms (--work) and sets a 3 s timer; the
  timer must run within 4 s of being set.
- fps (Q43): 640x480 frames with an empty callback for --seconds; INFO with the frame rate and the dropped frames, a
  failure below --min-fps when it is given.
- repro (Q44): the repro of appendix D Q44 as written (a ui script: `camera.open()` on the UI thread, then `close()`);
  it must write "opened after N ms" with N below 1000.
- a5 (Q44): appendix A.5 example 4 as written on the UI thread of a ui script,
  `camera.open().preview(ui.cam).torch(true).zoom(2)`; the session must open and preview, and the queued torch and
  zoom must each be applied (the zoom clamped to the camera's maximum) or reported through the `error` event (an
  emulator camera has no flash unit and a zoom range of 1 - 1).
- uiopen (Q44): `camera.open()` on the UI thread returns within 1 s with `state().open` false and `zoomState()`
  refused with INVALID_ARGUMENT while it connects; a worker thread's `zoomState()` waits for the open; the queued
  `preview` and `analyze` run, frames reach the callback and `zoomState()` works on the UI thread once open.
- uifail (Q44): `camera.open({ id: '999' })` on the UI thread returns, then the session reports `error` and closes with
  reason `error`.
- uiclose (Q44): `close()` right after `camera.open()` on the UI thread closes with reason `script`; 3 s later a worker
  thread opens the camera again without CAMERA_BUSY.
- thread: `camera.open()` on a script thread still returns an open session, `zoomState()` answers and frames arrive.
- bgblock / bgfree (Q62 (a), not in the default phases; API 30+): the host goes home (--via lock: the screen turns off at
  the lock screen, woken and the keyguard dismissed afterwards), then a script thread calls `camera.open()`, listens to
  `error` and `close`, analyzes and, in bgblock, sleeps --block ms; the plugin reports `CAMERA_DISABLED` and closes the
  session meanwhile. The listeners must see `error` (`CAMERA_DISABLED`) and then `close` (`policy`), and no frame
  (frames or an open that fails by itself are INFO). bgfree is the same without the sleep. Key logcat lines follow.

Nothing here answers a dialog. The pushed files and the result file of the repro are removed afterwards unless --keep
is given.

zh-CN: 在设备上检查 ui 脚本在 UI 线程上调用 `camera.open()` 与发现类调用, 以及脚本分发器的逐轮排空 (3-Prism Camera 路线图附录 D Q44 (b), Q51 (b) /
Q53 A 与 Q43 (a)). discovery (Q51 (b) / Q53 A): 在新的宿主进程中 (先 force-stop, 插件尚未绑定), ui 脚本在 UI 线程上调用 `camera.list()`,
`capabilities()`, `isAvailable()` 与 `requestPermission()`, 各自须在 1 秒内返回 Promise 并落定 (非空列表, 对象, true, true); 随后 UI 线程上的
`camera.list(callback)` 与工作线程上的 `camera.capabilities(callback)` 返回 undefined, 并在调用线程上以 `(value, null)` 回调一次, 该工作线程上同步的
`list()` / `isAvailable()` 仍返回值本身, 单个回调以外的参数以 INVALID_ARGUMENT 失败, 50 ms 的 UI 定时器从不停顿 1 秒或更久. 宿主须为带
`camera` 模块的构建, 3-Prism Camera 须已安装并获得相机权限. --host-apk 先安装该宿主构建 (adb install -r) 并打印 MD5. 每个阶段推送一个生成的脚本,
把宿主启动器活动切到前台, 经 RunIntentActivity 运行并读取其结果文件; 每项检查一行 PASS / FAIL / INFO 与关键值. 最后在 logcat 的 events 与 crash
缓冲区中查找开始以来宿主的 ANR 或崩溃 (任一出现即失败). starve (Q43): 回调睡眠 300 ms (--work) 分析 640x480 帧, 同时设 3 秒定时器, 定时器须在设定后
4 秒内执行. fps (Q43): 空回调分析 640x480 帧 --seconds 秒, INFO 报告帧率与丢帧, 给出 --min-fps 时低于它即失败. repro (Q44): 附录 D Q44 的复现脚本原样运行
(ui 脚本在 UI 线程上 `camera.open()` 后 `close()`), 须写出 "opened after N ms" 且 N 小于 1000. a5 (Q44): 附录 A.5 示例 4 原样在 ui 脚本的 UI 线程上运行,
会话须打开并预览, 排队的 torch 与 zoom 须各自生效 (倍率按镜头上限截取) 或经 `error` 事件报告 (模拟器镜头没有闪光灯, 变焦范围为 1 - 1). uiopen (Q44): UI 线程上 `camera.open()` 在 1 秒内返回,
连接期间 `state().open` 为 false, `zoomState()` 以 INVALID_ARGUMENT 拒绝; 工作线程的 `zoomState()` 等待打开完成; 排队的 `preview` 与 `analyze` 执行,
帧到达回调, 打开后 UI 线程上 `zoomState()` 可用. uifail (Q44): UI 线程上 `camera.open({ id: '999' })` 返回后, 会话报告 `error` 并以 `error` 原因关闭.
uiclose (Q44): UI 线程上 `camera.open()` 后立即 `close()`, 关闭原因为 `script`; 3 秒后工作线程再次打开相机, 不出现 CAMERA_BUSY. thread: 在脚本线程上
`camera.open()` 仍返回已打开的会话, `zoomState()` 有应答, 帧照常到达. bgblock / bgfree (Q62 (a), 不在默认阶段内; API 30+): 宿主回桌面 (--via lock:
熄屏停在锁屏, 结束后点亮并解除非安全锁屏), 之后脚本线程调用 `camera.open()`, 监听 `error` 与 `close`, 开始分析, bgblock 再睡眠 --block 毫秒, 期间插件报告
`CAMERA_DISABLED` 并关闭会话; 监听器须先收到 `error` (`CAMERA_DISABLED`) 再收到 `close` (`policy`), 且没有帧 (有帧或 open 本身失败为 INFO). bgfree 相同但不睡眠.
随后列出关键 logcat 行. 不应答任何对话框. 推送的文件与复现脚本的结果文件在结束后删除, 给出 --keep 时保留.
"""
import argparse
import hashlib
import pathlib
import re
import subprocess
import sys
import time

HOST = "org.autojs.autojs6"
RUN_ACTIVITY = "org.autojs.autojs.external.open.RunIntentActivity"
DEVICE_DIR = "/sdcard/Download/aj6-prism-check"
REPRO_RESULT = "/sdcard/Download/q44-result.txt"
ALL_PHASES = "discovery,starve,fps,repro,a5,uiopen,uifail,uiclose,thread"

COMMON = r"""
var DIR = '%(dir)s';
var RESULT = files.join(DIR, '%(result)s');
function out(line) { files.append(RESULT, line + '\n'); }
function clip(detail) { return String(detail).replace(/\s+/g, ' ').slice(0, 400); }
function report(name, ok, detail) { out(name + ' ' + (ok ? 'PASS' : 'FAIL') + ' ' + clip(detail)); }
function info(name, detail) { out(name + ' INFO ' + clip(detail)); }
function describe(e) { return e && e.code ? '[' + e.code + '] ' + e.message : String(e); }
"""

STARVE = r"""
var frames = 0, done = false, s = null;
function finish(ok, detail) {
    if (done) return;
    done = true;
    report('starve', ok, detail);
    try { s.close(); } catch (e) {}
    out('done');
}
s = camera.open({ facing: 'back', resolution: '640x480' });
s.analyze(function () { frames += 1; sleep(%(work)d); });
var set = Date.now();
setTimeout(function () {
    var after = Date.now() - set;
    finish(after <= 4000, 'work=%(work)dms timer=3000ms ran after ' + after + ' ms, frames=' + frames);
}, 3000);
threads.start(function () {
    sleep(15000);
    if (!done) {
        finish(false, 'work=%(work)dms the 3 s timer did not run within 15 s, frames=' + frames);
        engines.myEngine().forceStop();
    }
});
"""

FPS = r"""
var frames = 0, dropped = 0, first = 0, size = '';
var s = camera.open({ facing: 'back', resolution: '640x480' });
s.on('dropped', function (total) { dropped = total; });
s.analyze(function (img) {
    frames += 1;
    if (first) return;
    first = Date.now();
    size = img.getWidth() + 'x' + img.getHeight();
    setTimeout(function () {
        var seconds = (Date.now() - first) / 1000;
        var fps = (frames - 1) / seconds;
        out('fps ' + (%(min)s > 0 && fps < %(min)s ? 'FAIL' : 'INFO') + ' ' + fps.toFixed(1) + ' fps, frames=' + frames
            + ' dropped=' + dropped + ' size=' + size + ' seconds=' + seconds.toFixed(1));
        s.close();
        out('done');
    }, %(seconds)d * 1000);
});
"""

# Appendix D Q44 repro, as written. zh-CN: 附录 D Q44 的复现脚本, 原样.
REPRO = r""""ui";
// Repro (appendix D Q44): camera.open() on the UI thread of a ui script.
ui.layout(<frame><SurfaceView id="cam" w="*" h="*"/></frame>);
let t0 = Date.now();
let s = camera.open();
files.write("/sdcard/Download/q44-result.txt", "opened after " + (Date.now() - t0) + " ms");
s.close();
ui.finish();
"""

# Appendix A.5 example 4 as written (layout tag per appendix D Q23); the checks follow it.
# zh-CN: 附录 A.5 示例 4 原样 (布局标签按附录 D Q23), 检查在其后.
A5 = r""""ui";
%(common)s
ui.layout(<frame><SurfaceView id="cam" w="*" h="*"/></frame>);
var t0 = Date.now();
let s = camera.open().preview(ui.cam).torch(true).zoom(2);
var returned = Date.now() - t0;
var errors = [];
s.on('error', function (e) { errors.push(describe(e)); });
var deadline = Date.now() + 15000;
var timer = setInterval(function () {
    var st = s.state();
    if (!(st.open && st.previewing) && Date.now() < deadline) return;
    clearInterval(timer);
    setTimeout(function () {
        var st = s.state();
        // The plugin clamps the ratio to the camera's range (an emulator camera: 1 - 1).
        // zh-CN: 插件把倍率限制在镜头的范围内 (模拟器镜头为 1 - 1).
        var range = s.zoomState();
        var wanted = Math.min(2, range.max);
        var torch = st.torch === true || errors.some(function (e) { return /torch|flash|UNSUPPORTED/i.test(e); });
        var zoom = Math.abs(st.zoom - wanted) < 0.05 || errors.some(function (e) { return /zoom/i.test(e); });
        var ok = st.open && st.previewing && torch && zoom;
        report('a5', ok, 'returned=' + returned + 'ms opened=' + (Date.now() - t0) + 'ms previewing=' + st.previewing
            + ' torch=' + st.torch + ' zoom=' + st.zoom + ' (wanted ' + wanted + ', max ' + range.max + ') errors='
            + (errors.join('; ') || 'none'));
        s.close();
        out('done');
        ui.finish();
    }, 1500);
}, 200);
"""

UI_OPEN = r""""ui";
%(common)s
ui.layout(<frame><SurfaceView id="cam" w="*" h="*"/></frame>);
var t0 = Date.now();
var s = camera.open({ resolution: '640x480' });
var returned = Date.now() - t0;
var openAtReturn = s.state().open;
var early = 'answered';
try { s.zoomState(); } catch (e) { early = e.code || String(e); }
var worker = 'pending';
threads.start(function () {
    try { var z = s.zoomState(); worker = 'zoom=' + (z && z.ratio !== undefined ? z.ratio : JSON.stringify(z)); }
    catch (e) { worker = 'error ' + describe(e); }
});
var frames = 0, errors = [];
s.on('error', function (e) { errors.push(describe(e)); });
s.preview(ui.cam);
s.analyze(function () { frames += 1; });
var deadline = Date.now() + 15000;
var timer = setInterval(function () {
    if (frames < 10 && Date.now() < deadline) return;
    clearInterval(timer);
    var st = s.state();
    var late = 'answered';
    try { s.zoomState(); } catch (e) { late = describe(e); }
    var refused = openAtReturn ? 'skipped (already open)' : early;
    var ok = returned < 1000 && (openAtReturn || early === 'INVALID_ARGUMENT') && /^zoom=/.test(worker)
        && st.open && st.previewing && frames > 0 && late === 'answered' && errors.length === 0;
    report('uiOpen', ok, 'returned=' + returned + 'ms openAtReturn=' + openAtReturn + ' zoomStateWhileConnecting='
        + refused + ' worker ' + worker + ' frames=' + frames + ' previewing=' + st.previewing + ' zoomStateOpen=' + late
        + ' errors=' + (errors.join('; ') || 'none'));
    s.stopAnalysis();
    s.close();
    out('done');
    ui.finish();
}, 200);
"""

UI_FAIL = r""""ui";
%(common)s
ui.layout(<frame><SurfaceView id="cam" w="*" h="*"/></frame>);
var events = [], done = false, returned = -1, s = null;
function finish(note) {
    if (done) return;
    done = true;
    var ok = returned >= 0 && returned < 1000 && events.length >= 2 && /^error:/.test(events[0])
        && events[events.length - 1] === 'close:error';
    report('uiFail', ok, 'returned=' + returned + 'ms events=' + (events.join(', ') || 'none') + (note ? ' ' + note : ''));
    out('done');
    ui.finish();
}
try {
    var t0 = Date.now();
    s = camera.open({ id: '999' });
    returned = Date.now() - t0;
    s.on('error', function (e) { events.push('error:' + (e.code || e)); });
    s.on('close', function (reason) { events.push('close:' + reason); setTimeout(function () { finish(); }, 300); });
    s.preview(ui.cam);
} catch (e) {
    finish('open threw ' + describe(e));
}
setTimeout(function () { finish('timed out'); }, 20000);
"""

UI_CLOSE = r""""ui";
%(common)s
ui.layout(<frame><SurfaceView id="cam" w="*" h="*"/></frame>);
var reasons = [];
var s = camera.open();
s.on('close', function (reason) { reasons.push(reason); });
s.close();
var openAfterClose = s.state().open;
setTimeout(function () {
    threads.start(function () {
        var ok = false, detail;
        try {
            var again = camera.open();
            var st = again.state();
            again.close();
            ok = st.open === true && reasons.join(',') === 'script' && openAfterClose === false;
            detail = 'reopen open=' + st.open;
        } catch (e) {
            detail = 'reopen ' + describe(e);
        }
        report('uiClose', ok, 'close=' + (reasons.join(',') || 'none') + ' openAfterClose=' + openAfterClose + ' ' + detail);
        out('done');
        ui.post(function () { ui.finish(); });
    });
}, 3000);
"""

DISCOVERY = r""""ui";
%(common)s
ui.layout(<frame><text id="t" text="camera discovery"/></frame>);
var gapMax = 0, last = Date.now();
var beat = setInterval(function () { var now = Date.now(); gapMax = Math.max(gapMax, now - last); last = now; }, 50);
function isPromise(v) { return v != null && typeof v.then === 'function'; }
function tid() { return String(java.lang.Thread.currentThread().getId()); }
function size(v) { return Array.isArray(v) ? v.length : typeof v; }
var t0 = Date.now();
var given = [camera.list(), camera.capabilities(), camera.isAvailable(), camera.requestPermission()];
var returned = Date.now() - t0;
var forms = given.map(isPromise);
Promise.all(given).then(function (v) {
    var ok = returned < 1000 && forms.every(Boolean) && size(v[0]) > 0 && v[1] != null && typeof v[1] === 'object'
        && v[2] === true && v[3] === true;
    report('uiPromise', ok, 'returned=' + returned + 'ms promises=' + forms.join('/') + ' list=' + size(v[0])
        + ' capabilities=' + (v[1] ? Object.keys(v[1]).length + ' keys' : v[1]) + ' available=' + v[2]
        + ' permission=' + v[3] + ' settled=' + (Date.now() - t0) + 'ms');
    uiCallback();
}, function (e) {
    report('uiPromise', false, 'returned=' + returned + 'ms rejected ' + describe(e));
    uiCallback();
});
function uiCallback() {
    var calls = 0, me = tid();
    var r = camera.list(function (value, error) {
        calls += 1;
        var same = tid() === me;
        setTimeout(function () {
            var ok = r === undefined && error === null && size(value) > 0 && same && ui.isUiThread() && calls === 1;
            report('uiCallback', ok, 'returned=' + r + ' list=' + size(value) + ' error=' + error + ' sameThread=' + same
                + ' calls=' + calls);
            threadForms();
        }, 300);
    });
}
function threadForms() {
    threads.start(function () {
        var me = tid(), sync, syncError = 'none', available;
        try { sync = camera.list(); available = camera.isAvailable(); } catch (e) { syncError = describe(e); }
        var r = camera.capabilities(function (value, error) {
            var ok = size(sync) > 0 && available === true && r === undefined && error === null && value != null
                && typeof value === 'object' && !isPromise(value) && tid() === me && !ui.isUiThread();
            report('threadForms', ok, 'syncList=' + size(sync) + ' syncAvailable=' + available + ' syncError=' + syncError
                + ' callbackError=' + error + ' sameThread=' + (tid() === me));
            ui.post(badArguments);
        });
    });
}
function badArguments() {
    var codes = [
        function () { return camera.list(5); },
        function () { return camera.capabilities(function () {}, 1); },
        function () { return camera.isAvailable({}); },
        function () { return camera.requestPermission('back'); },
    ].map(function (f) {
        try { f(); return 'none'; } catch (e) { return e.code || String(e); }
    });
    report('badArgument', codes.every(function (c) { return c === 'INVALID_ARGUMENT'; }), 'codes=' + codes.join('/'));
    clearInterval(beat);
    report('uiHeartbeat', gapMax < 1000, 'maxGap=' + gapMax + 'ms');
    out('done');
    ui.finish();
}
setTimeout(function () { report('discovery', false, 'timed out'); out('done'); ui.finish(); }, 40000);
"""

THREAD = r"""
var t0 = Date.now();
var s = camera.open({ resolution: '640x480' });
var opened = Date.now() - t0;
var st = s.state();
var zoom = s.zoomState();
var frames = 0;
s.analyze(function () { frames += 1; });
setTimeout(function () {
    s.stopAnalysis();
    var ok = st.open === true && zoom != null && frames > 0;
    report('threadOpen', ok, 'opened=' + opened + 'ms open=' + st.open + ' zoomState=' + (zoom != null) + ' frames=' + frames);
    s.close();
    out('done');
}, 3000);
"""


# Q62 (a): the host leaves the screen, then a script thread opens, listens, analyzes and (bgblock) sleeps --block ms while
# the plugin reports CAMERA_DISABLED and closes; the listeners must then see error before close.
# zh-CN: Q62 (a): 宿主离开屏幕后, 脚本线程打开会话, 注册监听, 开始分析, 并 (bgblock) 睡眠 --block 毫秒, 期间插件报告 CAMERA_DISABLED 并关闭会话;
# 之后监听器须先看到 error 再看到 close.
BACKGROUND_OPEN = r"""
out('step:leave');
setTimeout(function () {
    var session = null, t0 = Date.now();
    try {
        session = camera.open({ facing: 'back', resolution: '640x480' });
    } catch (e) {
        info('%(name)s', 'block=%(block)dms open itself failed after ' + (Date.now() - t0) + ' ms: ' + describe(e));
        out('done');
        return;
    }
    var opened = Date.now() - t0;
    t0 = Date.now();
    var frames = 0, events = [], order = [];
    session.on('error', function (e) { events.push('error +' + (Date.now() - t0) + ' ms ' + (e && e.code)); order.push('error:' + (e && e.code)); });
    session.on('close', function (reason) { events.push('close +' + (Date.now() - t0) + ' ms ' + reason); order.push('close:' + reason); });
    session.analyze(function () { frames += 1; });
    if (%(block)d > 0) sleep(%(block)d);
    var woke = Date.now() - t0;
    setTimeout(function () {
        var detail = 'block=%(block)dms woke +' + woke + ' ms open=' + opened + 'ms frames=' + frames + ' events=' + (events.join('; ') || '-');
        if (frames > 0) info('%(name)s', 'the background open delivered frames, ' + detail);
        else report('%(name)s', order.join(',') === 'error:CAMERA_DISABLED,close:policy', detail);
        try { session.close(); } catch (e) {}
        out('done');
    }, 8000);
}, 5000);
"""


class Device:
    def __init__(self, serial):
        self.serial = serial

    def run(self, *args, check=False, timeout=180):
        return subprocess.run(["adb", "-s", self.serial, *args], capture_output=True, text=True, encoding="utf-8",
                              errors="replace", check=check, timeout=timeout)

    def shell(self, command, timeout=120):
        return self.run("shell", command, timeout=timeout).stdout

    def launcher(self):
        listing = self.shell("cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER " + HOST)
        for line in listing.splitlines():
            line = line.strip()
            if line.startswith(HOST + "/") and "leakcanary" not in line:
                return line
        return None

    def front(self):
        self.shell("am force-stop " + HOST)
        activity = self.launcher()
        if activity:
            self.shell("am start -n " + activity)
            time.sleep(4)

    def cat(self, path):
        return self.shell("cat '%s' 2>/dev/null" % path)

    def clock(self):
        return self.shell("date +'%m-%d %H:%M:%S.000'").strip()


def md5(path):
    digest = hashlib.md5()
    with open(path, "rb") as stream:
        for block in iter(lambda: stream.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


def fill(template, **values):
    text = template
    for key, value in values.items():
        text = text.replace("%(" + key + ")s", str(value)).replace("%(" + key + ")d", str(value))
    return text


def run_script(device, name, body, timeout, result_path, on_line=None):
    """Pushes [body], runs it and waits for "done" in [result_path] (or any text when [result_path] is not the phase's
    own file). [on_line] sees each new line once. Returns the lines.
    zh-CN: 推送 [body] 并运行, 等待 [result_path] 出现 "done" (不是阶段自己的结果文件时, 出现任何内容即可). [on_line] 对每个新行调用一次. 返回各行."""
    local = pathlib.Path(__file__).resolve().parent / ("ui_thread_open_check.%s.generated.js" % name)
    local.write_text(body, encoding="utf-8")
    remote = "%s/check-%s.js" % (DEVICE_DIR, name)
    try:
        device.run("push", str(local), remote, check=True)
    finally:
        local.unlink()
    own = result_path.startswith(DEVICE_DIR + "/result-")
    device.shell("rm -f '%s'" % result_path)
    device.front()
    device.shell("am start -n %s/%s -e path '%s'" % (HOST, RUN_ACTIVITY, remote))
    deadline = time.time() + timeout
    lines = []
    while time.time() < deadline:
        time.sleep(1)
        seen = len(lines)
        lines = [line for line in device.cat(result_path).splitlines() if line.strip()]
        if on_line:
            for line in lines[seen:]:
                on_line(line)
        if (own and "done" in lines) or (not own and lines):
            return lines
    return lines + ["%s FAIL no result within %d s" % (name, timeout)]


def phase(device, name, args):
    result = "%s/result-%s.txt" % (DEVICE_DIR, name)
    common = fill(COMMON, dir=DEVICE_DIR, result="result-%s.txt" % name)
    if name == "starve":
        return run_script(device, name, common + fill(STARVE, work=args.work), 40, result)
    if name == "fps":
        body = common + fill(FPS, seconds=args.seconds, min=args.min_fps or 0)
        return run_script(device, name, body, args.seconds + 40, result)
    if name == "repro":
        lines = run_script(device, name, REPRO, 30, REPRO_RESULT)
        found = re.search(r"opened after (\d+) ms", " ".join(lines))
        if not found:
            return ["repro FAIL " + (" ".join(lines) or "no result")]
        millis = int(found.group(1))
        return ["repro %s opened after %d ms" % ("PASS" if millis < 1000 else "FAIL", millis)]
    templates = {"a5": (A5, 40), "uiopen": (UI_OPEN, 40), "uifail": (UI_FAIL, 40), "uiclose": (UI_CLOSE, 40)}
    if name in templates:
        template, timeout = templates[name]
        return run_script(device, name, fill(template, common=common), timeout, result)
    if name == "thread":
        return run_script(device, name, common + THREAD, 40, result)
    if name in ("bgblock", "bgfree"):
        block = args.block if name == "bgblock" else 0
        leave = "input keyevent 223" if args.via == "lock" else "input keyevent 3"
        since = device.clock()
        try:
            lines = run_script(device, name, common + fill(BACKGROUND_OPEN, name=name, block=block), 40, result,
                               on_line=lambda line: line == "step:leave" and device.shell(leave))
        finally:
            if args.via == "lock":
                device.shell("input keyevent 224")
                device.shell("wm dismiss-keyguard")
        log = device.shell("logcat -d -t '%s'" % since, timeout=60)
        keys = ("CAMERA_DISABLED", "Session closed", "camera access", "startForeground", "Background start")
        evidence = [line.strip() for line in log.splitlines() if any(key in line for key in keys)]
        return [line for line in lines if line != "step:leave"] + \
            ["%s INFO via=%s logcat %s" % (name, args.via, line[:220]) for line in evidence[:6]]
    if name == "discovery":
        # A fresh host process: the first calls must find the plugin unbound. zh-CN: 新的宿主进程: 首批调用须遇到插件尚未绑定.
        device.shell("am force-stop " + HOST)
        return run_script(device, name, fill(DISCOVERY, common=common), 60, result)
    return ["%s FAIL unknown phase" % name]


def host_problems(device, since):
    """ANRs and crashes of the host since [since] (device clock). zh-CN: 自 [since] (设备时钟) 以来宿主的 ANR 与崩溃."""
    events = device.shell("logcat -b events -d -t '%s'" % since, timeout=60)
    crashes = device.shell("logcat -b crash -d -t '%s'" % since, timeout=60)
    anrs = [line for line in events.splitlines() if "am_anr" in line and HOST in line]
    fatal = [line for line in crashes.splitlines() if "FATAL" in line or ("Process: " + HOST) in line]
    return anrs, fatal


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--host-apk")
    parser.add_argument("--phases", default=ALL_PHASES)
    parser.add_argument("--seconds", type=int, default=30, help="duration of the fps phase")
    parser.add_argument("--work", type=int, default=300, help="milliseconds each frame callback sleeps in the starve phase")
    parser.add_argument("--min-fps", type=float, default=0.0)
    parser.add_argument("--block", type=int, default=3000, help="milliseconds the script thread sleeps after the open in bgblock")
    parser.add_argument("--via", choices=("home", "lock"), default="home", help="how the host leaves the screen in bgblock / bgfree")
    parser.add_argument("--keep", action="store_true")
    args = parser.parse_args()
    device = Device(args.serial)
    if args.host_apk:
        installed = device.run("install", "-r", args.host_apk, timeout=300)
        ok = "Success" in installed.stdout
        print("install %s %s md5=%s" % ("PASS" if ok else "FAIL", pathlib.Path(args.host_apk).name, md5(args.host_apk)), flush=True)
        if not ok:
            print((installed.stdout + installed.stderr).strip()[-300:], flush=True)
            return 1
    version = re.search(r"versionCode=(\d+)", device.shell("dumpsys package %s | grep versionCode" % HOST))
    sdk = device.shell("getprop ro.build.version.sdk").strip()
    print("device INFO serial=%s sdk=%s host versionCode=%s" % (args.serial, sdk, version.group(1) if version else "?"), flush=True)
    device.shell("mkdir -p '%s'" % DEVICE_DIR)
    since = device.clock()
    failed = False
    try:
        for name in [p.strip() for p in args.phases.split(",") if p.strip()]:
            for line in phase(device, name, args):
                if line in ("done", "ready"):
                    continue
                print(line, flush=True)
                failed = failed or " FAIL " in (line + " ")
        anrs, fatal = host_problems(device, since)
        print("anr %s %d host ANR(s)%s" % ("FAIL" if anrs else "PASS", len(anrs), (": " + anrs[0][-200:]) if anrs else ""), flush=True)
        print("crash %s %d line(s)%s" % ("FAIL" if fatal else "PASS", len(fatal), (": " + fatal[0][-200:]) if fatal else ""), flush=True)
        failed = failed or bool(anrs) or bool(fatal)
    finally:
        device.shell("am force-stop " + HOST)
        if not args.keep:
            device.shell("rm -f %s/check-*.js %s/result-*.txt '%s'" % (DEVICE_DIR, DEVICE_DIR, REPRO_RESULT))
    print("summary %s" % ("FAIL" if failed else "PASS"), flush=True)
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
