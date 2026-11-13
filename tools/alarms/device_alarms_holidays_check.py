"""Checks the host side of `alarms.holidays` and `beforeRing` (3-Chime Alarm roadmap P8.4 / P8.5) on a device.

Usage: py -3.12 -I tools/alarms/device_alarms_holidays_check.py -s SERIAL [--expect auto|unavailable|incompatible|full]
       [--refresh] [--timeout 180] [--keep]

Pushes one script, runs it through RunIntentActivity (after bringing the host launcher activity to the front, see
device_alarms_check.py) and prints one line per check: PASS / FAIL / SKIP with the key value. What the plugin side
should answer follows from the installed 3-Chime Alarm package (--expect auto): none -> unavailable, a version before
1.2.0 -> incompatible, 1.2.0 or later -> full.

- module: alarms.holidays has its 7 functions.
- hostChecks: a malformed region, date or year, holiday options without a mode or 'workdays' with a weekly repeat, a
  leadSeconds out of range or without beforeRing fail with INVALID_OPTIONS before the plugin is looked up.
- unavailable / incompatible: the holidays functions, alarms.add with the holidays option, alarms.bind with beforeRing,
  alarms.on('beforeRing') and alarms.holidays.refreshAsync (a rejected Promise) fail with PLUGIN_UNAVAILABLE /
  PLUGIN_INCOMPATIBLE and the install wizard hint; for incompatible the message names the release to update to
  ("update 3-Chime Alarm to 1.2.0 or later") while alarms.list() still answers and no alarm is created. PLUGIN_DISABLED
  instead means the plugin center has 3-Chime Alarm switched off.
- full (3-Chime Alarm 1.2.0 or later, a smoke check, not the end-to-end ring test): regions, list, isHoliday /
  isWorkday on the listed dates, info; a disabled test alarm with holidays 'workdays' is bound to a script with
  beforeRing (leadSeconds 120), a beforeRing listener is registered and removed, and the alarm is removed again (also
  after a failure, the leftover line says so). --refresh adds alarms.holidays.refreshAsync (network, up to 120 s).

The pushed files are removed afterwards unless --keep is given.

zh-CN: 在设备上检查宿主侧的 alarms.holidays 与 beforeRing (3-Chime Alarm 路线图 P8.4 / P8.5). 推送一个脚本, 先把宿主启动器活动切到前台,
再经 RunIntentActivity 运行 (见 device_alarms_check.py), 每项检查打印一行 PASS / FAIL / SKIP 与关键值. 插件侧应有的应答由已安装的
3-Chime Alarm 决定 (--expect auto): 未安装为 unavailable, 低于 1.2.0 为 incompatible, 1.2.0 及以上为 full.
- module: alarms.holidays 有 7 个函数.
- hostChecks: 格式错误的地区, 日期或年份, 缺少 mode 的节假日选项或与按周重复同用的 'workdays', 超出范围或没有 beforeRing 的 leadSeconds
  在查找插件之前以 INVALID_OPTIONS 失败.
- unavailable / incompatible: 节假日函数, 带 holidays 选项的 alarms.add, 带 beforeRing 的 alarms.bind, alarms.on('beforeRing') 与
  alarms.holidays.refreshAsync (Promise 被拒绝) 以 PLUGIN_UNAVAILABLE / PLUGIN_INCOMPATIBLE 失败并带安装向导提示; incompatible 时消息写明
  要升级到的版本 ("update 3-Chime Alarm to 1.2.0 or later"), alarms.list() 仍可用, 且不会建出闹钟. 得到 PLUGIN_DISABLED 说明插件中心
  关闭了 3-Chime Alarm.
- full (3-Chime Alarm 1.2.0 及以上, 冒烟检查, 不是响铃端到端测试): regions, list, 对列出日期的 isHoliday / isWorkday, info; 建一个停用的
  测试闹钟 (holidays 'workdays'), 以 beforeRing (leadSeconds 120) 绑定脚本, 登记并移除 beforeRing 监听, 再删除闹钟 (失败时也删除, leftover
  行写明). --refresh 追加 alarms.holidays.refreshAsync (联网, 至多 120 秒).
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

DEVICE_DIR = "/sdcard/Download/aj6-alarms-holidays-check"
MARK = "AJ6HOLIDAYS"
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

function finish() {
    console.log(MARK + ' done failed=' + failed);
    exit();
}

var HOLIDAY_FUNCTIONS = ['regions', 'isHoliday', 'isWorkday', 'list', 'info', 'refresh', 'refreshAsync'];
var BOUND = files.join(DIR, 'noop.js');

check('module', function () {
    assert(typeof alarms.holidays === 'object' && alarms.holidays !== null, 'no alarms.holidays');
    var missing = HOLIDAY_FUNCTIONS.filter(function (n) { return typeof alarms.holidays[n] !== 'function'; });
    assert(missing.length === 0, 'missing ' + missing.join(', '));
    return 'holidays ' + HOLIDAY_FUNCTIONS.length;
});

check('hostChecks', function () {
    expectError('INVALID_OPTIONS', 'ISO 3166-1', function () { return alarms.holidays.isHoliday(null, 'CHN'); });
    expectError('INVALID_OPTIONS', 'not a valid date', function () { return alarms.holidays.isWorkday('2026-02-30'); });
    expectError('INVALID_OPTIONS', 'year', function () { return alarms.holidays.list('CN', 0); });
    expectError('INVALID_OPTIONS', 'mode', function () { return alarms.add({ time: '07:30', label: LABEL, holidays: { region: 'CN' } }); });
    expectError('INVALID_OPTIONS', 'workdays', function () {
        return alarms.add({ time: '07:30', label: LABEL, repeat: 'FREQ=WEEKLY;BYDAY=MO', holidays: { mode: 'workdays' } });
    });
    expectError('INVALID_OPTIONS', 'leadSeconds must be', function () { return alarms.bind('a_1', BOUND, { events: ['beforeRing'], leadSeconds: 10 }); });
    expectError('INVALID_OPTIONS', 'needs the beforeRing', function () { return alarms.bind('a_1', BOUND, { events: ['ring'], leadSeconds: 60 }); });
    return 'INVALID_OPTIONS x7 before the plugin lookup';
});

var asyncCheck = null;

if (EXPECT === 'unavailable' || EXPECT === 'incompatible') {
    var code = EXPECT === 'unavailable' ? 'PLUGIN_UNAVAILABLE' : 'PLUGIN_INCOMPATIBLE';
    var fragment = EXPECT === 'unavailable' ? '' : 'update 3-Chime Alarm to 1.2.0 or later';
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
    check('holidaysRegions', function () {
        var e = expectError(code, fragment, function () { return alarms.holidays.regions(); });
        assert(e.hint && e.hint.length > 0, 'no hint');
        return code + ' hint=' + e.hint.length + ' chars' + (fragment ? ', names 1.2.0' : '');
    });
    check('holidaysQueries', function () {
        expectError(code, fragment, function () { return alarms.holidays.isHoliday('2026-10-01', 'CN'); });
        expectError(code, fragment, function () { return alarms.holidays.isWorkday(); });
        expectError(code, fragment, function () { return alarms.holidays.list(null, 2026); });
        expectError(code, fragment, function () { return alarms.holidays.info(); });
        expectError(code, fragment, function () { return alarms.holidays.refresh(); });
        return code + ' x5 (isHoliday, isWorkday, list, info, refresh)';
    });
    check('holidaysOption', function () {
        var before = EXPECT === 'incompatible' ? alarms.list().length : 0;
        expectError(code, fragment, function () { return alarms.add({ time: '07:30', label: LABEL, enabled: false, holidays: { region: 'CN', mode: 'skip' } }); });
        if (EXPECT === 'incompatible') {
            var mine = alarms.list().filter(function (a) { return a.label === LABEL; });
            mine.forEach(function (a) { alarms.remove(a.id); });
            assert(mine.length === 0, 'an alarm was created (' + mine.length + ', removed again)');
            return code + ', alarms ' + before + ' -> ' + alarms.list().length;
        }
        return code;
    });
    check('beforeRingBind', function () {
        expectError(code, fragment, function () { return alarms.bind('a_1', BOUND, { events: ['beforeRing'], leadSeconds: 120 }); });
        return code;
    });
    check('beforeRingOn', function () {
        expectError(code, fragment, function () { return alarms.on('beforeRing', function () {}); });
        return code;
    });
    asyncCheck = { code: code, fragment: fragment, millis: 20000 };
} else {
    var region = null;
    var year = new Date().getFullYear();
    check('regions', function () {
        var regions = alarms.holidays.regions();
        assert(Array.isArray(regions) && regions.length > 0, 'regions ' + JSON.stringify(regions));
        regions.forEach(function (r) {
            assert(/^[A-Z]{2}$/.test(r.code) && typeof r.name === 'string', 'region ' + JSON.stringify(r).slice(0, 120));
            assert(Array.isArray(r.years) && r.years.length === 2 && r.years[0] <= r.years[1], 'years ' + JSON.stringify(r).slice(0, 120));
            assert(typeof r.hasMakeupWorkdays === 'boolean', 'hasMakeupWorkdays ' + JSON.stringify(r).slice(0, 120));
        });
        region = regions.filter(function (r) { return r.code === 'CN'; })[0] || regions[0];
        year = Math.min(Math.max(year, region.years[0]), region.years[1]);
        return regions.length + ' regions, using ' + region.code + ' ' + year + ' (years ' + region.years.join(' - ') + ')';
    });
    if (region) {
        check('listAndCheck', function () {
            var entries = alarms.holidays.list(region.code, year);
            assert(Array.isArray(entries), 'list ' + entries);
            entries.forEach(function (e) {
                assert(e.date.indexOf(String(year)) === 0 && (e.type === 'holiday' || e.type === 'workday'), 'entry ' + JSON.stringify(e));
            });
            var holiday = entries.filter(function (e) { return e.type === 'holiday'; })[0];
            var workday = entries.filter(function (e) { return e.type === 'workday'; })[0];
            if (holiday) {
                assert(alarms.holidays.isHoliday(holiday.date, region.code) === true, 'isHoliday(' + holiday.date + ')');
                assert(alarms.holidays.isWorkday(holiday.date, region.code) === false, 'isWorkday(' + holiday.date + ')');
            }
            if (workday) {
                assert(alarms.holidays.isWorkday(workday.date, region.code) === true, 'isWorkday(' + workday.date + ')');
            }
            return entries.length + ' entries, holiday ' + (holiday ? holiday.date : '-') + ', makeup workday ' + (workday ? workday.date : '-');
        });
    }
    check('info', function () {
        var info = alarms.holidays.info();
        if (info === null) return 'null (no data)';
        assert(typeof info.version === 'string' && typeof info.updatedAt === 'number', 'info ' + JSON.stringify(info).slice(0, 160));
        return 'version ' + info.version + ', source ' + info.source;
    });
    var alarm = null;
    check('holidaysOptionBind', function () {
        alarm = alarms.add({ time: '07:30', label: LABEL, enabled: false, holidays: { region: region ? region.code : 'CN', mode: 'workdays' } });
        assert(alarm.holidays && alarm.holidays.mode === 'workdays', 'holidays ' + JSON.stringify(alarm.holidays));
        var binding = alarms.bind(alarm.id, BOUND, { events: ['beforeRing'], leadSeconds: 120 });
        assert(binding && binding.leadSeconds === 120, 'bind ' + JSON.stringify(binding));
        assert(alarms.bindings(alarm.id).length === 1, 'bindings ' + alarms.bindings(alarm.id).length);
        var handle = alarms.on('beforeRing', function () {});
        assert(handle.event === 'beforeRing', 'on ' + JSON.stringify(handle));
        handle.off();
        assert(alarms.remove(alarm.id) === true, 'remove');
        alarm.removed = true;
        return alarm.id + ' holidays workdays, beforeRing bound (lead 120), listener on / off, removed';
    });
    if (!alarm) {
        report('leftover', 'SKIP', 'no alarm created');
    } else if (alarm.removed) {
        report('leftover', 'INFO', 'none');
    } else {
        try {
            alarms.remove(alarm.id);
            report('leftover', 'INFO', 'test alarm ' + alarm.id + ' removed after a failure');
        } catch (e) {
            report('leftover', 'ACTION', 'remove alarm "' + LABEL + '" in 3-Chime Alarm: ' + e);
        }
    }
    if (REFRESH) asyncCheck = { code: null, fragment: '', millis: 130000 };
}

if (!asyncCheck) {
    finish();
} else {
    var settled = false;
    var timer = setTimeout(function () {
        if (settled) return;
        settled = true;
        report('refreshAsync', 'FAIL', 'not settled within ' + asyncCheck.millis + ' ms');
        finish();
    }, asyncCheck.millis);
    var settle = function (state, detail) {
        if (settled) return;
        settled = true;
        clearTimeout(timer);
        report('refreshAsync', state, detail);
        finish();
    };
    alarms.holidays.refreshAsync().then(function (info) {
        if (asyncCheck.code) {
            settle('FAIL', 'resolved, ' + asyncCheck.code + ' expected: ' + String(JSON.stringify(info)).slice(0, 120));
        } else {
            settle('PASS', info === null ? 'null' : 'version ' + info.version);
        }
    }, function (e) {
        if (!asyncCheck.code) {
            settle('FAIL', describe(e));
            return;
        }
        try {
            verifyError(e, asyncCheck.code, asyncCheck.fragment);
            settle('PASS', 'rejected with ' + asyncCheck.code);
        } catch (x) {
            settle('FAIL', describe(x));
        }
    });
}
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
    return "full" if numbers >= [1, 2, 0] else "incompatible"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--expect", choices=["auto", "unavailable", "incompatible", "full"], default="auto")
    parser.add_argument("--refresh", action="store_true", help="full only: also run alarms.holidays.refreshAsync (network)")
    parser.add_argument("--timeout", type=float, default=180)
    parser.add_argument("--keep", action="store_true")
    args = parser.parse_args()

    version = plugin_version(args.serial)
    expect = expectation(version) if args.expect == "auto" else args.expect
    print("plugin %s -> expect %s" % (version or "not installed", expect))
    label = "chime-holiday-check-%04d" % random.randrange(10000)
    flags = "var MARK = %s; var DIR = %s; var EXPECT = %s; var LABEL = %s; var REFRESH = %s;" % (
        json.dumps(MARK), json.dumps(DEVICE_DIR), json.dumps(expect), json.dumps(label), json.dumps(args.refresh))
    here = pathlib.Path(__file__).resolve().parent
    local = here / "device_alarms_holidays_check.generated.js"
    noop = here / "device_alarms_holidays_check.noop.js"
    local.write_text(flags + chr(10) + SCRIPT, encoding="utf-8")
    noop.write_text("/* bound to the disabled test alarm, never meant to run: the alarm is removed right away */" + chr(10), encoding="utf-8")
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
