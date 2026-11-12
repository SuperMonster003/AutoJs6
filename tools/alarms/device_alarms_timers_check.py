"""Checks the host modules `alarms.timers` and `alarms.stopwatch` (3-Chime Alarm roadmap P7.3) on a device.

Usage: py -3.12 -I tools/alarms/device_alarms_timers_check.py -s SERIAL [--expect auto|unavailable|incompatible|full]
       [--timeout 180] [--keep]

Pushes one script, runs it through RunIntentActivity (after bringing the host launcher activity to the front, see
device_alarms_check.py) and prints one line per check: PASS / FAIL / SKIP with the key value. What the plugin side
should answer follows from the installed 3-Chime Alarm package (--expect auto): none -> unavailable, a version before
1.1.0 -> incompatible, 1.1.0 or later -> full.

- module: alarms.timers has its 8 functions, alarms.stopwatch its 6.
- hostChecks: malformed durations and options fail with INVALID_OPTIONS before the plugin is looked up ("1d", 500 ms,
  an unknown option, a fractional addTime amount, an empty id).
- unavailable / incompatible: alarms.timers.start / list, alarms.stopwatch.state and alarms.bind of a timer id fail
  with PLUGIN_UNAVAILABLE / PLUGIN_INCOMPATIBLE and the install wizard hint; for incompatible the message names the
  release to update to ("update 3-Chime Alarm to 1.1.0 or later") while alarms.list() still answers. PLUGIN_DISABLED
  instead means the plugin center has 3-Chime Alarm switched off.
- full (3-Chime Alarm 1.1.0 or later, the end-to-end check of P7.3): a 1 h timer is started, read back, listed,
  paused, resumed, extended by 5 min and shortened by 1 min, reset, bound to a script and cancelled (its bindings go
  within 15 s); the stopwatch is reset, started, takes a lap, is paused, resumed and reset. The test timer is
  cancelled at the end even after a failure (the leftover line says so).

The pushed files are removed afterwards unless --keep is given.

zh-CN: 在设备上检查宿主模块 alarms.timers 与 alarms.stopwatch (3-Chime Alarm 路线图 P7.3). 推送一个脚本, 先把宿主启动器活动切到前台,
再经 RunIntentActivity 运行 (见 device_alarms_check.py), 每项检查打印一行 PASS / FAIL / SKIP 与关键值. 插件侧应有的应答由已安装的
3-Chime Alarm 决定 (--expect auto): 未安装为 unavailable, 低于 1.1.0 为 incompatible, 1.1.0 及以上为 full.
- module: alarms.timers 有 8 个函数, alarms.stopwatch 有 6 个.
- hostChecks: 格式错误的时长与选项在查找插件之前以 INVALID_OPTIONS 失败 ("1d", 500 ms, 未知选项, 带小数的 addTime 量, 空 id).
- unavailable / incompatible: alarms.timers.start / list, alarms.stopwatch.state 与计时器 id 的 alarms.bind 以 PLUGIN_UNAVAILABLE /
  PLUGIN_INCOMPATIBLE 失败并带安装向导提示; incompatible 时消息写明要升级到的版本 ("update 3-Chime Alarm to 1.1.0 or later"),
  alarms.list() 仍可用. 得到 PLUGIN_DISABLED 说明插件中心关闭了 3-Chime Alarm.
- full (3-Chime Alarm 1.1.0 及以上, P7.3 的端到端检查): 启动 1 小时计时器, 读回, 列出, 暂停, 继续, 加 5 分钟再减 1 分钟, 重置, 绑定脚本后取消
  (15 s 内绑定随之删除); 秒表依次重置, 开始, 计次, 暂停, 继续, 重置. 即使中途失败, 结束时也取消测试计时器 (leftover 行写明).
除非给出 --keep, 推送的文件在结束后删除.
"""
import argparse
import json
import pathlib
import random
import re
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from device_alarms_check import PACKAGE, CHIME_PACKAGE, RUN_ACTIVITY, adb, bring_host_to_front  # noqa: E402

DEVICE_DIR = "/sdcard/Download/aj6-alarms-timers-check"
MARK = "AJ6TIMERS"
LOG_TAIL = 50000

SCRIPT = r"""
var failed = 0;

function report(name, state, detail) {
    console.log(MARK + ' ' + name + ' ' + state + ' ' + detail);
    if (state === 'FAIL') failed++;
}

function assert(cond, msg) {
    if (!cond) throw new Error(msg);
}

function check(name, fn) {
    try {
        report(name, 'PASS', String(fn()));
    } catch (e) {
        report(name, 'FAIL', String(e && e.code ? '[' + e.code + '] ' + e.message : e).slice(0, 240));
    }
}

function expectError(code, fragment, fn) {
    try {
        fn();
    } catch (e) {
        assert(e instanceof alarms.AlarmError, 'not an AlarmError: ' + e);
        if (e.code === 'PLUGIN_DISABLED' && code !== 'PLUGIN_DISABLED') throw new Error('PLUGIN_DISABLED: switch 3-Chime Alarm on in the plugin center first');
        assert(e.code === code, 'code ' + e.code + ': ' + e.message);
        assert(!fragment || String(e.message).indexOf(fragment) >= 0, 'message lacks "' + fragment + '": ' + e.message);
        return e;
    }
    throw new Error('no error, ' + code + ' expected');
}

function waitFor(fn, millis) {
    var end = Date.now() + millis;
    var value = fn();
    while (!value && Date.now() < end) {
        sleep(500);
        value = fn();
    }
    return value;
}

var TIMER_FUNCTIONS = ['start', 'get', 'list', 'pause', 'resume', 'addTime', 'reset', 'cancel'];
var STOPWATCH_FUNCTIONS = ['state', 'start', 'pause', 'resume', 'lap', 'reset'];

check('module', function () {
    assert(typeof alarms.timers === 'object' && typeof alarms.stopwatch === 'object', 'no alarms.timers / alarms.stopwatch');
    var missing = TIMER_FUNCTIONS.filter(function (n) { return typeof alarms.timers[n] !== 'function'; })
        .concat(STOPWATCH_FUNCTIONS.filter(function (n) { return typeof alarms.stopwatch[n] !== 'function'; }).map(function (n) { return 'stopwatch.' + n; }));
    assert(missing.length === 0, 'missing ' + missing.join(', '));
    return 'timers ' + TIMER_FUNCTIONS.length + ', stopwatch ' + STOPWATCH_FUNCTIONS.length;
});

check('hostChecks', function () {
    expectError('INVALID_OPTIONS', 'duration', function () { alarms.timers.start('1d'); });
    expectError('INVALID_OPTIONS', '1 s - 100 h', function () { alarms.timers.start(500); });
    expectError('INVALID_OPTIONS', 'lable', function () { alarms.timers.start('25m', { lable: 'x' }); });
    expectError('INVALID_OPTIONS', '', function () { alarms.timers.addTime('t_1', '1.5h'); });
    expectError('INVALID_OPTIONS', 'id', function () { alarms.timers.get(''); });
    return 'INVALID_OPTIONS x5 before the plugin lookup';
});

if (EXPECT === 'unavailable' || EXPECT === 'incompatible') {
    var code = EXPECT === 'unavailable' ? 'PLUGIN_UNAVAILABLE' : 'PLUGIN_INCOMPATIBLE';
    var fragment = EXPECT === 'unavailable' ? '' : 'update 3-Chime Alarm to 1.1.0 or later';
    check('availability', function () {
        var available = alarms.isAvailable();
        assert(available === (EXPECT === 'incompatible'), 'isAvailable() = ' + available);
        if (EXPECT === 'incompatible') {
            var list = alarms.list();
            assert(Array.isArray(list), 'alarms.list() = ' + list);
            return 'isAvailable=true, alarms.list() answers (' + list.length + ' alarms)';
        }
        return 'isAvailable=false';
    });
    check('timersStart', function () {
        var e = expectError(code, fragment, function () { alarms.timers.start('25m', { label: 'x' }); });
        assert(e.hint && e.hint.length > 0, 'no hint');
        return code + ' hint=' + e.hint.length + ' chars' + (fragment ? ', names 1.1.0' : '');
    });
    check('timersList', function () {
        expectError(code, fragment, function () { alarms.timers.list(); });
        return code;
    });
    check('stopwatchState', function () {
        expectError(code, fragment, function () { alarms.stopwatch.state(); });
        return code;
    });
    check('timerBind', function () {
        expectError(code, fragment, function () { alarms.bind('t_1', files.join(DIR, 'check.js')); });
        return code;
    });
} else {
    var timer = null;
    check('timerStart', function () {
        timer = alarms.timers.start('1h', { label: LABEL });
        assert(/^t_/.test(timer.id), 'id ' + timer.id);
        assert(timer.state === 'running', 'state ' + timer.state);
        assert(timer.durationMillis === 3600000, 'durationMillis ' + timer.durationMillis);
        assert(timer.remainingMillis > 3500000 && timer.remainingMillis <= 3600000, 'remainingMillis ' + timer.remainingMillis);
        assert(timer.label === LABEL, 'label ' + timer.label);
        assert(Object.keys(timer).indexOf('pause') < 0 && typeof timer.pause === 'function', 'snapshot methods');
        return timer.id + ' remaining=' + timer.remainingMillis;
    });
    if (timer) {
        check('timerRead', function () {
            var read = alarms.timers.get(timer.id);
            assert(read && read.id === timer.id, 'get ' + JSON.stringify(read));
            var listed = alarms.timers.list().filter(function (t) { return t.id === timer.id; });
            assert(listed.length === 1, 'list has it ' + listed.length + ' times');
            return 'get + list';
        });
        check('timerControl', function () {
            var paused = timer.pause();
            assert(paused.state === 'paused', 'pause -> ' + paused.state);
            var resumed = timer.resume();
            assert(resumed.state === 'running', 'resume -> ' + resumed.state);
            var longer = timer.addTime('5m');
            assert(longer.remainingMillis > resumed.remainingMillis + 290000, 'addTime 5m: ' + resumed.remainingMillis + ' -> ' + longer.remainingMillis);
            var shorter = timer.addTime(-60000);
            assert(shorter.remainingMillis < longer.remainingMillis - 50000, 'addTime -1m: ' + longer.remainingMillis + ' -> ' + shorter.remainingMillis);
            expectError('INVALID_OPTIONS', '', function () { timer.addTime('100h'); });
            var reset = timer.reset();
            assert(reset.id === timer.id, 'reset ' + JSON.stringify(reset));
            return 'pause / resume / addTime +5m -1m / reset (' + reset.state + ', remaining=' + reset.remainingMillis + ')';
        });
        check('timerBindCancel', function () {
            var binding = timer.bind(files.join(DIR, 'noop.js'), { events: ['ring', 'dismiss'] });
            assert(binding && binding.alarmId === timer.id, 'bind ' + JSON.stringify(binding));
            assert(alarms.bindings(timer.id).length === 1, 'bindings ' + alarms.bindings(timer.id).length);
            expectError('INVALID_OPTIONS', 'change', function () { timer.bind(files.join(DIR, 'noop.js'), { events: ['change'] }); });
            var cancelled = timer.cancel();
            assert(cancelled === true, 'cancel -> ' + cancelled);
            var cleared = waitFor(function () { return alarms.bindings(timer.id).length === 0; }, 15000);
            assert(cleared, 'bindings left: ' + alarms.bindings(timer.id).length);
            assert(alarms.timers.get(timer.id) === null, 'get after cancel');
            timer.cancelled = true;
            return 'bound, cancelled, bindings gone';
        });
    }
    check('stopwatch', function () {
        var idle = alarms.stopwatch.reset();
        assert(idle.state === 'idle' && idle.elapsedMillis === 0 && idle.laps.length === 0, 'reset ' + JSON.stringify(idle));
        var running = alarms.stopwatch.start();
        assert(running.state === 'running', 'start -> ' + running.state);
        sleep(600);
        var lap = alarms.stopwatch.lap();
        assert(lap.index === 1 && lap.lapMillis >= 500 && lap.totalMillis >= lap.lapMillis, 'lap ' + JSON.stringify(lap));
        var paused = alarms.stopwatch.pause();
        assert(paused.state === 'paused' && paused.laps.length === 1, 'pause ' + JSON.stringify(paused).slice(0, 120));
        var resumed = alarms.stopwatch.resume();
        assert(resumed.state === 'running' && resumed.elapsedMillis >= paused.elapsedMillis, 'resume ' + JSON.stringify(resumed).slice(0, 120));
        var again = alarms.stopwatch.reset();
        assert(again.state === 'idle' && again.laps.length === 0, 'reset ' + JSON.stringify(again).slice(0, 120));
        return 'lap 1 = ' + lap.lapMillis + ' ms, paused at ' + paused.elapsedMillis + ' ms';
    });
    if (!timer) {
        report('leftover', 'SKIP', 'no timer started');
    } else if (timer.cancelled) {
        report('leftover', 'INFO', 'none');
    } else {
        try {
            alarms.timers.cancel(timer.id);
            report('leftover', 'INFO', 'test timer ' + timer.id + ' cancelled after a failure');
        } catch (e) {
            report('leftover', 'ACTION', 'cancel timer "' + LABEL + '" in 3-Chime Alarm: ' + e);
        }
    }
}

console.log(MARK + ' done failed=' + failed);
exit();
"""


def console_lines(serial):
    """The GlobalConsole lines of logcat that carry the marker. zh-CN: logcat 中带标记的 GlobalConsole 行."""
    out = adb(serial, "logcat", "-d", "-t", str(LOG_TAIL)).stdout
    lines = []
    for line in out.splitlines():
        if "GlobalConsole: " not in line:
            continue
        text = line.split("GlobalConsole: ", 1)[1].rstrip()
        at = text.find(MARK + " ")
        if at >= 0:
            lines.append(text[at:])
    return lines


def plugin_version(serial):
    """The versionName of the installed 3-Chime Alarm package, or None. zh-CN: 已安装的 3-Chime Alarm 的 versionName, 未安装为 None."""
    if not adb(serial, "shell", "pm", "path", CHIME_PACKAGE).stdout.strip():
        return None
    found = re.search(r"versionName=(\S+)", adb(serial, "shell", "dumpsys", "package", CHIME_PACKAGE).stdout)
    return found.group(1) if found else "?"


def expectation(version):
    if version is None:
        return "unavailable"
    numbers = [int(part) for part in re.findall(r"\d+", version)[:3]]
    return "full" if numbers >= [1, 1, 0] else "incompatible"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--expect", choices=["auto", "unavailable", "incompatible", "full"], default="auto")
    parser.add_argument("--timeout", type=float, default=180)
    parser.add_argument("--keep", action="store_true")
    args = parser.parse_args()

    if adb(args.serial, "shell", "pidof", CHIME_PACKAGE).stdout.strip() and args.expect != "full":
        print("NOTE the 3-Chime Alarm package is running on %s" % args.serial)
    version = plugin_version(args.serial)
    expect = expectation(version) if args.expect == "auto" else args.expect
    print("plugin %s -> expect %s" % (version or "not installed", expect))
    label = "chime-timer-check-%04d" % random.randrange(10000)
    flags = "var MARK = %s; var DIR = %s; var EXPECT = %s; var LABEL = %s;" % (
        json.dumps(MARK), json.dumps(DEVICE_DIR), json.dumps(expect), json.dumps(label))
    here = pathlib.Path(__file__).resolve().parent
    local = here / "device_alarms_timers_check.generated.js"
    noop = here / "device_alarms_timers_check.noop.js"
    local.write_text(flags + chr(10) + SCRIPT, encoding="utf-8")
    noop.write_text("/* bound to the test timer, never meant to run: the timer is cancelled before it rings */" + chr(10), encoding="utf-8")
    remote = DEVICE_DIR + "/check.js"
    try:
        adb(args.serial, "shell", "rm", "-r", DEVICE_DIR)
        adb(args.serial, "shell", "mkdir", "-p", DEVICE_DIR, check=True)
        adb(args.serial, "push", str(local), remote, check=True)
        adb(args.serial, "push", str(noop), DEVICE_DIR + "/noop.js", check=True)
        bring_host_to_front(args.serial)
        adb(args.serial, "logcat", "-c")
        adb(args.serial, "shell", "am", "start", "-n", PACKAGE + "/" + RUN_ACTIVITY, "-e", "path", remote, check=True)
        seen = []
        deadline = time.time() + args.timeout
        done = False
        while time.time() < deadline and not done:
            time.sleep(0.5)
            for line in console_lines(args.serial):
                if line in seen:
                    continue
                seen.append(line)
                print(line[len(MARK) + 1:])
                if line.startswith(MARK + " done"):
                    done = True
        if not done:
            print("TIMEOUT after %.0f s (%d lines seen)" % (args.timeout, len(seen)))
        failed = [line for line in seen if " FAIL " in line]
        return 0 if done and not failed else 1
    finally:
        if not args.keep:
            adb(args.serial, "shell", "rm", "-r", DEVICE_DIR)
            local.unlink(missing_ok=True)
            noop.unlink(missing_ok=True)


if __name__ == "__main__":
    sys.exit(main())
