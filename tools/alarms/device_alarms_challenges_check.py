"""Checks the host side of the dismiss challenges (3-Chime Alarm roadmap P9.4 / P9.2) on a device.

Usage: py -3.12 -I tools/alarms/device_alarms_challenges_check.py -s SERIAL [--expect auto|unavailable|incompatible|full]
       [--timeout 120] [--keep]

Pushes one script, runs it through RunIntentActivity (after bringing the host launcher activity to the front, see
device_alarms_check.py) and prints one line per check: PASS / FAIL / SKIP / INFO with the key value. What the plugin
side should answer follows from the installed 3-Chime Alarm package (--expect auto): none -> unavailable, a version
before 1.3.0 -> incompatible, 1.3.0 or later -> full.

- hostChecks: an unknown challenge or fallback, a math difficulty or count, a shake count out of range, an unknown key
  of dismiss and dismiss on a timer fail with INVALID_OPTIONS, a type text over 200 characters with LIMIT_EXCEEDED,
  before the plugin is looked up.
- unavailable / incompatible: alarms.add with a dismiss challenge, and with an empty dismiss object, fails with
  PLUGIN_UNAVAILABLE / PLUGIN_INCOMPATIBLE and the install wizard hint; for incompatible the message names the release
  to update to ("update 3-Chime Alarm to 1.3.0 or later"), no alarm is created, capabilities().features lacks
  'challenges', alarms.ringing() answers with challenge null on every entry, and a disabled test alarm without dismiss
  refuses alarms.update with a dismiss object but accepts dismiss: null (the alarm reads dismiss null) and is removed
  again. PLUGIN_DISABLED instead means the plugin center has 3-Chime Alarm switched off.
- full (3-Chime Alarm 1.3.0 or later, a smoke check, not the ring test): capabilities().features has 'challenges'; a
  disabled test alarm with a math challenge echoes its dismiss options, a patch to the script challenge keeps the math
  group and allowSnooze, dismiss: null clears it, alarms.ringing() entries carry the challenge key, and the alarm is
  removed again (also after a failure, the leftover line says so).
The script challenge itself (the plugin's scriptStatus poll and its fallback reasons) needs a ringing alarm and the
plugin's broadcast, which a shell cannot send (the receiver is behind the host's signature permission): it is left to
the plugin's device test.

The pushed files are removed afterwards unless --keep is given.

zh-CN: 在设备上检查宿主侧的关闭挑战 (3-Chime Alarm 路线图 P9.4 / P9.2). 推送一个脚本, 先把宿主启动器活动切到前台, 再经 RunIntentActivity
运行 (见 device_alarms_check.py), 每项检查打印一行 PASS / FAIL / SKIP / INFO 与关键值. 插件侧应有的应答由已安装的 3-Chime Alarm 决定
(--expect auto): 未安装为 unavailable, 低于 1.3.0 为 incompatible, 1.3.0 及以上为 full.
- hostChecks: 未知的挑战或备选挑战, 超出范围的算术难度或题数, 摇晃次数, dismiss 的未知键与计时器上的 dismiss 以 INVALID_OPTIONS 失败,
  超过 200 字符的输入文字以 LIMIT_EXCEEDED 失败, 都在查找插件之前.
- unavailable / incompatible: 带关闭挑战与带空 dismiss 对象的 alarms.add 以 PLUGIN_UNAVAILABLE / PLUGIN_INCOMPATIBLE 失败并带安装向导
  提示; incompatible 时消息写明要升级到的版本 ("update 3-Chime Alarm to 1.3.0 or later"), 不会建出闹钟, capabilities().features 不含
  'challenges', alarms.ringing() 可用且每项的 challenge 为 null, 不带 dismiss 的停用测试闹钟拒绝带 dismiss 对象的 alarms.update, 但接受
  dismiss: null (闹钟读出 dismiss 为 null), 最后删除. 得到 PLUGIN_DISABLED 说明插件中心关闭了 3-Chime Alarm.
- full (3-Chime Alarm 1.3.0 及以上, 冒烟检查, 不是响铃测试): capabilities().features 含 'challenges'; 带算术挑战的停用测试闹钟原样读回
  dismiss 选项, 改为脚本挑战的补丁保留算术分组与 allowSnooze, dismiss: null 清除挑战, alarms.ringing() 的各项带 challenge 键, 最后删除闹钟
  (失败时也删除, leftover 行写明).
脚本挑战本身 (插件的 scriptStatus 轮询与退回原因) 需要正在响的闹钟与插件的广播, shell 发不出该广播 (接收器受宿主签名权限保护), 留给插件的
设备测试.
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

DEVICE_DIR = "/sdcard/Download/aj6-alarms-challenges-check"
MARK = "AJ6CHALLENGES"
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

function describe(e) {
    return String(e && e.code ? '[' + e.code + '] ' + e.message : e).slice(0, 240);
}

function check(name, fn) {
    try {
        report(name, 'PASS', String(fn()));
    } catch (e) {
        report(name, 'FAIL', describe(e));
    }
}

function verifyError(e, code, fragment) {
    assert(e instanceof alarms.AlarmError, 'not an AlarmError: ' + e);
    if (e.code === 'PLUGIN_DISABLED' && code !== 'PLUGIN_DISABLED') throw new Error('PLUGIN_DISABLED: switch 3-Chime Alarm on in the plugin center first');
    assert(e.code === code, 'code ' + e.code + ': ' + e.message);
    assert(!fragment || String(e.message).indexOf(fragment) >= 0, 'message lacks "' + fragment + '": ' + e.message);
    return e;
}

function expectError(code, fragment, fn) {
    var value;
    try {
        value = fn();
    } catch (e) {
        return verifyError(e, code, fragment);
    }
    throw new Error('no error, ' + code + ' expected (got ' + String(JSON.stringify(value)).slice(0, 80) + ')');
}

function repeat(text, times) {
    var out = '';
    for (var i = 0; i < times; i++) out += text;
    return out;
}

function addInvalid(fragment, dismiss) {
    return expectError('INVALID_OPTIONS', fragment, function () { return alarms.add({ time: '06:30', label: LABEL, enabled: false, dismiss: dismiss }); });
}

check('hostChecks', function () {
    addInvalid('dismiss.challenge must be', { challenge: 'puzzle' });
    addInvalid('dismiss.math.difficulty must be 1 - 3, got 4', { challenge: 'math', math: { difficulty: 4 } });
    addInvalid('dismiss.math.count must be 1 - 20, got 21', { math: { count: 21 } });
    addInvalid('dismiss.shake.count must be 1 - 300, got 301', { challenge: 'shake', shake: { count: 301 } });
    addInvalid('dismiss.script.fallback must be', { challenge: 'script', script: { fallback: 'script' } });
    addInvalid('unknown option dismiss.challange', { challange: 'math' });
    addInvalid('dismiss must be an object', 'math');
    expectError('LIMIT_EXCEEDED', 'dismiss.type.text has 201 characters', function () {
        return alarms.add({ time: '06:30', label: LABEL, enabled: false, dismiss: { challenge: 'type', type: { text: repeat('a', 201) } } });
    });
    expectError('INVALID_OPTIONS', 'unknown option dismiss', function () { return alarms.timers.start(60000, { label: LABEL, dismiss: { challenge: 'math' } }); });
    return 'INVALID_OPTIONS x8 + LIMIT_EXCEEDED x1 before the plugin lookup';
});

/* Removes the test alarms of this run, also after a failure. zh-CN: 删除本次运行的测试闹钟, 失败后也删除. */
function sweep() {
    var mine = alarms.list().filter(function (a) { return a.label === LABEL; });
    mine.forEach(function (a) { alarms.remove(a.id); });
    return mine.length;
}

function leftover() {
    try {
        var count = sweep();
        report('leftover', 'INFO', count === 0 ? 'none' : count + ' test alarm(s) removed after a failure');
    } catch (e) {
        report('leftover', 'ACTION', 'remove the alarms labelled "' + LABEL + '" in 3-Chime Alarm: ' + describe(e));
    }
}

if (EXPECT === 'unavailable' || EXPECT === 'incompatible') {
    var code = EXPECT === 'unavailable' ? 'PLUGIN_UNAVAILABLE' : 'PLUGIN_INCOMPATIBLE';
    var fragment = EXPECT === 'unavailable' ? '' : 'update 3-Chime Alarm to 1.3.0 or later';
    check('availability', function () {
        var available = alarms.isAvailable();
        assert(available === (EXPECT === 'incompatible'), 'isAvailable() = ' + available);
        if (EXPECT === 'incompatible') {
            var caps = alarms.capabilities();
            assert(Array.isArray(caps.features) && caps.features.indexOf('challenges') < 0, 'features ' + JSON.stringify(caps.features));
            return 'isAvailable=true, plugin ' + caps.pluginVersionName + ', features ' + caps.features.join(' ');
        }
        return 'isAvailable=false';
    });
    check('addChallenge', function () {
        var before = EXPECT === 'incompatible' ? alarms.list().length : 0;
        var e = expectError(code, fragment, function () {
            return alarms.add({ time: '06:30', label: LABEL, enabled: false, dismiss: { challenge: 'math', math: { difficulty: 3 }, allowSnooze: false } });
        });
        assert(e.hint && e.hint.length > 0, 'no hint');
        expectError(code, fragment, function () { return alarms.add({ time: '06:30', label: LABEL, enabled: false, dismiss: {} }); });
        if (EXPECT === 'incompatible') {
            var created = sweep();
            assert(created === 0, 'an alarm was created (' + created + ', removed again)');
            return code + ' x2 (challenge, empty dismiss), hint=' + e.hint.length + ' chars, names 1.3.0, alarms ' + before + ' -> ' + alarms.list().length;
        }
        return code + ' x2 (challenge, empty dismiss), hint=' + e.hint.length + ' chars';
    });
    if (EXPECT === 'incompatible') {
        check('ringing', function () {
            var ringing = alarms.ringing();
            assert(Array.isArray(ringing), 'ringing ' + ringing);
            ringing.forEach(function (r) {
                assert('challenge' in r && r.challenge === null, 'entry ' + JSON.stringify(r).slice(0, 160));
            });
            return ringing.length + ' ringing, challenge null on each';
        });
        check('updateDismiss', function () {
            var alarm = alarms.add({ time: '06:30', label: LABEL, enabled: false });
            assert(alarm.dismiss === null, 'dismiss of a plain alarm ' + JSON.stringify(alarm.dismiss));
            expectError(code, fragment, function () { return alarms.update(alarm.id, { dismiss: { challenge: 'none' } }); });
            var cleared = alarms.update(alarm.id, { dismiss: null });
            assert(cleared.dismiss === null, 'dismiss after dismiss: null ' + JSON.stringify(cleared.dismiss));
            assert(alarms.get(alarm.id).dismiss === null, 'get().dismiss');
            assert(alarms.remove(alarm.id) === true, 'remove');
            return alarm.id + ': update with dismiss ' + code + ', dismiss: null accepted, removed';
        });
        leftover();
    } else {
        check('updateDismiss', function () {
            expectError(code, fragment, function () { return alarms.update('a_1', { dismiss: { challenge: 'math' } }); });
            return code;
        });
    }
} else {
    check('capabilities', function () {
        var caps = alarms.capabilities();
        assert(Array.isArray(caps.features) && caps.features.indexOf('challenges') >= 0, 'features ' + JSON.stringify(caps.features));
        return 'plugin ' + caps.pluginVersionName + ', features ' + caps.features.join(' ');
    });
    check('challengeOptions', function () {
        var alarm = alarms.add({ time: '06:30', label: LABEL, enabled: false, dismiss: { challenge: 'math', math: { difficulty: 3, count: 5 }, allowSnooze: false } });
        var d = alarm.dismiss;
        assert(d && d.challenge === 'math' && d.math.difficulty === 3 && d.math.count === 5 && d.allowSnooze === false, 'add ' + JSON.stringify(d));
        var patched = alarms.update(alarm.id, { dismiss: { challenge: 'script', script: { fallback: 'shake' } } }).dismiss;
        assert(patched.challenge === 'script' && patched.script.fallback === 'shake', 'patch ' + JSON.stringify(patched));
        assert(patched.math && patched.math.difficulty === 3 && patched.allowSnooze === false, 'patch dropped a group ' + JSON.stringify(patched));
        var cleared = alarms.update(alarm.id, { dismiss: null });
        assert(cleared.dismiss === null, 'dismiss: null ' + JSON.stringify(cleared.dismiss));
        assert(alarms.remove(alarm.id) === true, 'remove');
        return alarm.id + ': math 3 x 5 -> script (fallback shake, math kept) -> null, removed';
    });
    check('ringing', function () {
        var ringing = alarms.ringing();
        assert(Array.isArray(ringing), 'ringing ' + ringing);
        ringing.forEach(function (r) {
            assert('challenge' in r, 'entry without challenge ' + JSON.stringify(r).slice(0, 160));
        });
        return ringing.length + ' ringing' + (ringing.length ? ', challenges ' + ringing.map(function (r) { return r.challenge; }).join(' ') : '');
    });
    leftover();
}

console.log(MARK + ' done failed=' + failed);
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
    return "full" if numbers >= [1, 3, 0] else "incompatible"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--expect", choices=["auto", "unavailable", "incompatible", "full"], default="auto")
    parser.add_argument("--timeout", type=float, default=120)
    parser.add_argument("--keep", action="store_true")
    args = parser.parse_args()

    version = plugin_version(args.serial)
    expect = expectation(version) if args.expect == "auto" else args.expect
    print("plugin %s -> expect %s" % (version or "not installed", expect))
    label = "chime-challenge-check-%04d" % random.randrange(10000)
    flags = "var MARK = %s; var EXPECT = %s; var LABEL = %s;" % (json.dumps(MARK), json.dumps(expect), json.dumps(label))
    local = pathlib.Path(__file__).resolve().parent / "device_alarms_challenges_check.generated.js"
    local.write_text(flags + chr(10) + SCRIPT, encoding="utf-8")
    remote = DEVICE_DIR + "/check.js"
    try:
        adb(args.serial, "shell", "rm", "-r", DEVICE_DIR)
        adb(args.serial, "shell", "mkdir", "-p", DEVICE_DIR, check=True)
        adb(args.serial, "push", str(local), remote, check=True)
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
        failed = [line for line in seen if " FAIL " in line or " ACTION " in line]
        return 0 if done and not failed else 1
    finally:
        if not args.keep:
            adb(args.serial, "shell", "rm", "-r", DEVICE_DIR)
            local.unlink(missing_ok=True)


if __name__ == "__main__":
    sys.exit(main())
