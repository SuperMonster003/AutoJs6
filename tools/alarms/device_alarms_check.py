"""Checks the host modules `alarms` and `alarms.system` (3-Chime Alarm roadmap P1.4 - P1.6) on a device.

Usage: py -3.12 -I tools/alarms/device_alarms_check.py -s SERIAL [--lead-minutes 5] [--dismiss-mode label] [--package PKG]
       [--no-system] [--refront-after 10] [--timeout 420] [--keep]

Pushes one script and the samples of app/src/main/assets-app/sample/3-Chime Alarm, runs the script through
RunIntentActivity (after bringing the host launcher activity to the front, see tools/imgui/device_global_check.py),
then prints one line per check: PASS / FAIL / SKIP with the key value.

- module: alarms and $alarms are the same object, alarms.AlarmError is a function, alarms.system has its 9 members.
- unavailable (only when the 3-Chime Alarm package is not installed): isAvailable() is false, add with valid options
  fails with PLUGIN_UNAVAILABLE and a hint, while unknown keys and an unsupported rule fail with INVALID_OPTIONS /
  INVALID_RULE before the plugin is looked up.
- samples: every sample compiles; the three plugin samples run and write { code: 'PLUGIN_UNAVAILABLE' } when the
  plugin is missing (the summary as written when it is installed). sampleChallenge runs the dismiss challenge
  sample the same way (PLUGIN_INCOMPATIBLE with plugin 1.2.0 and earlier) and removes the alarm it created.
- system (skipped with --no-system): option errors (INVALID_OPTIONS) and NO_HANDLER for a package without a clock
  activity; handlers(); the system clock sample runs with a unique label at now + --lead-minutes, next() reads the
  alarm back (trigger time within 60 s); dismissAlarm (search mode --dismiss-mode) is accepted, and dismissEffect
  checks that next() no longer shows the alarm (WARN, not FAIL, when the clock app keeps it: that is the clock app's
  behavior). --package sends setAlarm / dismissAlarm to one clock app instead of letting the system resolve them.
  A clock app may ask for confirmation or the system may show a chooser: the script waits, the person at the device
  answers (a WAITING line names the activity). When the clock app opens its own screen, the host is brought back to
  the front after --refront-after seconds without output (ColorOS / API 35 freeze a background script). The leftover
  line names the test alarm: ACTION when it is still scheduled (delete it in the clock app before it rings), INFO
  when it may stay as a disabled entry.

The pushed files are removed afterwards unless --keep is given.

zh-CN: 在设备上检查宿主模块 alarms 与 alarms.system (3-Chime Alarm 路线图 P1.4 - P1.6). 推送一个脚本与 app/src/main/assets-app/sample/3-Chime Alarm
中的样例, 先把宿主启动器活动切到前台, 再经 RunIntentActivity 运行脚本, 每项检查打印一行 PASS / FAIL / SKIP 与关键值.
- module: alarms 与 $alarms 为同一对象, alarms.AlarmError 为函数, alarms.system 有 9 个成员.
- unavailable (仅当未安装 3-Chime Alarm): isAvailable() 为 false, 选项正确的 add 以 PLUGIN_UNAVAILABLE 失败且带 hint, 未知键与不支持的规则则在查找插件之前
  以 INVALID_OPTIONS / INVALID_RULE 失败.
- samples: 每个样例都能编译; 三个需要插件的样例运行后写出 { code: 'PLUGIN_UNAVAILABLE' } (已安装插件时为其写出的摘要).
  sampleChallenge 以同样方式运行关闭挑战样例 (插件 1.2.0 及更早版本上为 PLUGIN_INCOMPATIBLE), 并删除它建的闹钟.
- system (--no-system 跳过): 选项错误 (INVALID_OPTIONS) 与无时钟界面的包 (NO_HANDLER); handlers(); 以唯一标签与 now + --lead-minutes 运行系统时钟样例,
  next() 读回 (触发时刻相差 60 s 以内); dismissAlarm (搜索模式 --dismiss-mode) 被接收, dismissEffect 检查 next() 不再是它 (时钟应用保留闹钟时
  记 WARN 而非 FAIL, 那是时钟应用自身的行为). --package 把 setAlarm / dismissAlarm 发给指定的时钟应用, 不交给系统解析. 时钟应用可能要求确认,
  系统可能显示选择器: 脚本等待, 由设备旁的人操作 (WAITING 行写明活动名). 时钟应用打开自身界面时, 超过 --refront-after 秒无输出就把宿主切回前台
  (ColorOS / API 35 会冻结后台脚本). leftover 行写明测试闹钟: ACTION 表示仍在排程 (响铃前在时钟应用中删除), INFO 表示可能以停用状态留下.
除非给出 --keep, 推送的文件在结束后删除.
"""
import argparse
import pathlib
import random
import subprocess
import sys
import time

DEVICE_DIR = "/sdcard/Download/aj6-alarms-check"
RUN_ACTIVITY = "org.autojs.autojs.external.open.RunIntentActivity"
PACKAGE = "org.autojs.autojs6"
CHIME_PACKAGE = "io.github.supermonster003.autojs6.plugin.three.chime.alarm"
MARK = "AJ6ALARMS"
LOG_TAIL = 50000
SAMPLES = pathlib.Path(__file__).resolve().parents[2] / "app" / "src" / "main" / "assets-app" / "sample" / "3-Chime Alarm"
PLUGIN_SAMPLES = ["工作日起床闹钟 [v6.8.1+].js", "每月最后一个周五 [v6.8.1+].js", "轮班每 3 天 [v6.8.1+].js"]
SYSTEM_SAMPLE = "系统时钟闹钟 [v6.8.1+].js"
CHALLENGE_SAMPLE = "拔下充电器才能关闭 [v6.8.1+].js"

SCRIPT = r"""
var MARK = 'AJ6ALARMS';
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

function runSample(name, extra) {
    var out = files.join(DIR, 'out-' + name.length + '-' + Date.now() + '.json');
    var argv = { output: out };
    for (var key in extra) argv[key] = extra[key];
    engines.execScriptFile(files.join(DIR, 'samples', name), { arguments: argv });
    assert(waitFor(function () { return files.exists(out); }, 60000), 'no summary within 60 s (the sample failed or is waiting)');
    sleep(200);
    return JSON.parse(files.read(out));
}

function hhmm(t) {
    var d = new Date(t);
    return (d.getHours() < 10 ? '0' : '') + d.getHours() + ':' + (d.getMinutes() < 10 ? '0' : '') + d.getMinutes();
}

check('module', function () {
    assert(typeof alarms === 'object' && $alarms === alarms, '$alarms is not alarms');
    assert(typeof alarms.AlarmError === 'function', 'AlarmError');
    var names = ['setAlarm', 'setTimer', 'showAlarms', 'showTimers', 'dismissAlarm', 'snoozeAlarm', 'dismissTimer', 'next', 'handlers'];
    var missing = names.filter(function (n) { return typeof alarms.system[n] !== 'function'; });
    assert(missing.length === 0, 'alarms.system lacks ' + missing.join(', '));
    assert(typeof alarms.ringtones.list === 'function', 'ringtones.list');
    return 'alarms.system 9 members';
});

if (PLUGIN_INSTALLED) {
    report('unavailable', 'SKIP', 'the 3-Chime Alarm package is installed');
} else {
    check('isAvailable', function () {
        assert(alarms.isAvailable() === false, 'isAvailable() = ' + alarms.isAvailable());
        return 'false';
    });
    check('unavailable', function () {
        var e = expectError('PLUGIN_UNAVAILABLE', '', function () { alarms.add({ time: '07:30', repeat: [1, 2, 3, 4, 5], label: 'x' }); });
        assert(e.hint && e.hint.length > 0, 'no hint');
        return 'hint=' + e.hint.length + ' chars';
    });
    check('unknownKeys', function () {
        expectError('INVALID_OPTIONS', 'repet', function () { alarms.add({ time: '07:30', repet: [1] }); });
        return 'INVALID_OPTIONS names repet';
    });
    check('invalidRule', function () {
        expectError('INVALID_RULE', 'HOURLY', function () { alarms.add({ time: '07:30', repeat: 'FREQ=HOURLY' }); });
        return 'INVALID_RULE names HOURLY';
    });
}

check('compile', function () {
    var names = files.listDir(files.join(DIR, 'samples'));
    names.forEach(function (name) { new Function(files.read(files.join(DIR, 'samples', name))); });
    assert(names.length === 6, 'samples: ' + names.length);
    return names.length + ' samples';
});

PLUGIN_SAMPLES.forEach(function (name, i) {
    check('sample' + (i + 1), function () {
        var summary = runSample(name, {});
        if (PLUGIN_INSTALLED) return JSON.stringify(summary).slice(0, 160);
        assert(summary.code === 'PLUGIN_UNAVAILABLE', 'summary ' + JSON.stringify(summary).slice(0, 160));
        return 'PLUGIN_UNAVAILABLE';
    });
});

/* The challenge sample creates a daily alarm only a script can dismiss: remove it so the device keeps no such alarm. */
/* zh-CN: 挑战样例建的每日闹钟只能由脚本关闭: 删除它, 设备上不留这样的闹钟. */
check('sampleChallenge', function () {
    var summary = runSample(CHALLENGE_SAMPLE, {});
    if (!PLUGIN_INSTALLED) {
        assert(summary.code === 'PLUGIN_UNAVAILABLE', 'summary ' + JSON.stringify(summary).slice(0, 160));
        return 'PLUGIN_UNAVAILABLE';
    }
    var removed = summary.id ? alarms.remove(summary.id) : null;
    return JSON.stringify(summary).slice(0, 160) + (removed === null ? '' : ' removed=' + removed);
});

if (!SYSTEM) {
    report('system', 'SKIP', '--no-system');
} else {
    check('systemOptions', function () {
        expectError('INVALID_OPTIONS', 'repeat', function () { alarms.system.setAlarm({ hour: 7, minute: 0, repeat: 'FREQ=DAILY' }); });
        expectError('INVALID_OPTIONS', 'days', function () { alarms.system.setAlarm({ hour: 7, minute: 0, days: [7] }); });
        expectError('NO_HANDLER', '', function () { alarms.system.setAlarm({ hour: 7, minute: 0, package: 'org.autojs.autojs6' }); });
        return 'INVALID_OPTIONS x2, NO_HANDLER';
    });
    var handlers = [];
    check('handlers', function () {
        handlers = alarms.system.handlers();
        assert(handlers.length > 0, 'no app handles SET_ALARM');
        var dismiss = alarms.system.handlers('dismissAlarm');
        return 'setAlarm=' + handlers.join(',') + ' dismissAlarm=' + dismiss.join(',');
    });
    /* next() can only read the test alarm back when no other alarm comes first: an earlier one moves the target before it. */
    /* zh-CN: 只有没有更早的闹钟时 next() 才能读回测试闹钟: 已有更早的闹钟时把目标挪到它之前. */
    var baseline = alarms.system.next();
    var target = new Date(Date.now() + LEAD_MINUTES * 60000);
    target.setSeconds(0, 0);
    if (baseline && baseline.triggerTime < target.getTime() + 60000) {
        var earlier = new Date(baseline.triggerTime - 2 * 60000);
        earlier.setSeconds(0, 0);
        if (earlier.getTime() - Date.now() >= 2 * 60000) target = earlier;
    }
    var expected = target.getTime();
    var readable = !baseline || baseline.triggerTime >= expected + 60000;
    var blocker = baseline ? hhmm(baseline.triggerTime) + ' ' + baseline.packageName : '';
    var created = false;
    check('sample4', function () {
        var extra = { hour: target.getHours(), minute: target.getMinutes(), label: LABEL };
        if (PACKAGE_NAME) extra.package = PACKAGE_NAME;
        var summary = runSample(SYSTEM_SAMPLE, extra);
        assert(!summary.code, 'summary ' + JSON.stringify(summary).slice(0, 160));
        assert(summary.handlers && summary.handlers.length > 0, 'handlers');
        created = true;
        return 'label=' + LABEL + ' at ' + hhmm(expected) + ' sampleNext=' + (summary.next ? hhmm(summary.next.triggerTime) + ' ' + summary.next.packageName : 'null');
    });
    if (!readable) report('next', 'SKIP', 'an earlier alarm comes first (' + blocker + ')');
    else check('next', function () {
        assert(created, 'the sample did not create the alarm');
        var next = waitFor(function () {
            var n = alarms.system.next();
            return n && Math.abs(n.triggerTime - expected) < 60000 ? n : null;
        }, 60000);
        var last = alarms.system.next();
        assert(next, 'next() = ' + (last ? hhmm(last.triggerTime) + ' ' + last.packageName : 'null') + ', expected ' + hhmm(expected));
        return hhmm(next.triggerTime) + ' delta=' + (next.triggerTime - expected) + 'ms package=' + next.packageName;
    });
    var dismissed = false;
    check('dismissAlarm', function () {
        assert(created, 'the sample did not create the alarm');
        var options = DISMISS_MODE === 'label' ? { mode: 'label', label: LABEL } : { mode: DISMISS_MODE };
        if (PACKAGE_NAME) options.package = PACKAGE_NAME;
        assert(alarms.system.dismissAlarm(options) === true, 'dismissAlarm did not return true');
        dismissed = true;
        return 'mode=' + DISMISS_MODE + ' accepted by ' + (PACKAGE_NAME || alarms.system.handlers('dismissAlarm').join(','));
    });
    /* Whether the clock app honors the request is its own behavior (ColorOS opens its alarm list and keeps the alarm), so a kept alarm is WARN. */
    /* zh-CN: 时钟应用是否照办属于其自身行为 (ColorOS 打开闹钟列表并保留闹钟), 因此闹钟仍在时记为 WARN. */
    var kept = created;
    if (dismissed && !readable) {
        report('dismissEffect', 'SKIP', 'an earlier alarm comes first (' + blocker + ')');
    } else if (dismissed) {
        var gone = waitFor(function () {
            var n = alarms.system.next();
            return !n || Math.abs(n.triggerTime - expected) >= 60000;
        }, 60000);
        var n = alarms.system.next();
        kept = !gone;
        report('dismissEffect', gone ? 'PASS' : 'WARN', (gone ? 'taken off, next=' : 'the clock app kept it, next=') + (n ? hhmm(n.triggerTime) + ' ' + n.packageName : 'null'));
    }
    if (!created) {
        report('leftover', 'SKIP', 'no alarm created');
    } else if (kept) {
        report('leftover', 'ACTION', 'delete alarm "' + LABEL + '" at ' + hhmm(expected) + ' in the clock app before it rings');
    } else {
        report('leftover', 'INFO', 'alarm "' + LABEL + '" may stay as a disabled entry in the clock app');
    }
}

console.log(MARK + ' done failed=' + failed);
exit();
"""


def adb(serial, *args, check=False):
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8",
                          errors="replace", check=check)


def console_lines(serial):
    """The GlobalConsole lines of logcat that carry the marker, from the marker on (see tools/imgui/device_global_check.py).

    zh-CN: logcat 中带标记的 GlobalConsole 行, 从标记起截取 (见 tools/imgui/device_global_check.py).
    """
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


def js_string(text):
    return "'" + text.replace("\\", "\\\\").replace("'", "\\'") + "'"


def launcher_activity(serial):
    """The host's own launcher activity. A debug host also has the LeakCanary launcher activity, where
    `resolve-activity` answers with the system ResolverActivity (a chooser), so the activities are listed and that
    one is left out.

    zh-CN: 宿主自身的启动器活动. debug 宿主还有 LeakCanary 的启动器活动, 此时 `resolve-activity` 返回系统的 ResolverActivity (选择器),
    因此列出全部活动并排除那一个.
    """
    out = adb(serial, "shell", "cmd", "package", "query-activities", "--brief", "-a", "android.intent.action.MAIN",
              "-c", "android.intent.category.LAUNCHER", PACKAGE).stdout
    for line in out.splitlines():
        line = line.strip()
        if line.startswith(PACKAGE + "/") and "leakcanary" not in line:
            return line
    return None


def bring_host_to_front(serial):
    """Force-stops the host and starts its launcher activity, so that RunIntentActivity runs in a foreground process
    (an API 35 freeze or MIUI throttling otherwise delays the script).

    zh-CN: 结束宿主并启动其启动器活动, 让 RunIntentActivity 在前台进程中运行 (否则 API 35 的冻结或 MIUI 的限速会推迟脚本).
    """
    adb(serial, "shell", "am", "force-stop", PACKAGE)
    activity = launcher_activity(serial)
    if activity:
        adb(serial, "shell", "am", "start", "-n", activity)
        time.sleep(4)


def top_activity(serial):
    """The component of the top resumed activity, or an empty string. zh-CN: 顶层已恢复活动的组件名, 取不到时为空串."""
    out = adb(serial, "shell", "dumpsys", "activity", "activities").stdout
    for line in out.splitlines():
        if "topResumedActivity=" in line or "mResumedActivity:" in line:
            for word in line.split():
                if "/" in word and not word.startswith("t"):
                    return word.rstrip("}")
    return ""


# Activities that wait for the person at the device (a chooser, a permission dialog): the script never answers them.
# zh-CN: 等设备旁的人操作的活动 (选择器, 权限对话框): 脚本不代为操作.
WAITING_HINTS = ("Resolver", "Chooser", "permissioncontroller", "GrantPermissions")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--lead-minutes", type=int, default=5)
    parser.add_argument("--dismiss-mode", choices=["label", "next", "all"], default="label")
    parser.add_argument("--package", default="", help="clock app for setAlarm / dismissAlarm (default: resolved by the system)")
    parser.add_argument("--no-system", action="store_true")
    parser.add_argument("--refront-after", type=float, default=10)
    parser.add_argument("--timeout", type=float, default=420)
    parser.add_argument("--keep", action="store_true")
    args = parser.parse_args()

    if adb(args.serial, "shell", "pidof", CHIME_PACKAGE).stdout.strip():
        print("BUSY the 3-Chime Alarm package is running on %s (another session may be testing it), use another device" % args.serial)
        return 2
    installed = bool(adb(args.serial, "shell", "pm", "path", CHIME_PACKAGE).stdout.strip())
    label = "chime-check-%04d" % random.randrange(10000)
    flags = "var DIR = %s; var PLUGIN_INSTALLED = %s; var SYSTEM = %s; var LEAD_MINUTES = %d; var DISMISS_MODE = %s; " \
            "var LABEL = %s; var PLUGIN_SAMPLES = [%s]; var SYSTEM_SAMPLE = %s; var CHALLENGE_SAMPLE = %s; " \
            "var PACKAGE_NAME = %s;" % (
                js_string(DEVICE_DIR), "true" if installed else "false", "false" if args.no_system else "true",
                args.lead_minutes, js_string(args.dismiss_mode), js_string(label),
                ", ".join(js_string(name) for name in PLUGIN_SAMPLES), js_string(SYSTEM_SAMPLE),
                js_string(CHALLENGE_SAMPLE), js_string(args.package))
    local = pathlib.Path(__file__).resolve().parent / "device_alarms_check.generated.js"
    local.write_text(flags + chr(10) + SCRIPT, encoding="utf-8")
    remote = DEVICE_DIR + "/check.js"
    try:
        adb(args.serial, "shell", "rm", "-r", DEVICE_DIR)
        adb(args.serial, "shell", "mkdir", "-p", DEVICE_DIR + "/samples", check=True)
        for sample in sorted(SAMPLES.glob("*.js")):
            adb(args.serial, "push", str(sample), DEVICE_DIR + "/samples/" + sample.name, check=True)
        adb(args.serial, "push", str(local), remote, check=True)
        bring_host_to_front(args.serial)
        adb(args.serial, "logcat", "-c")
        adb(args.serial, "shell", "am", "start", "-n", PACKAGE + "/" + RUN_ACTIVITY, "-e", "path", remote, check=True)
        seen = []
        deadline = time.time() + args.timeout
        done = False
        last_progress = time.time()
        waiting_noted = ""
        launcher = launcher_activity(args.serial)
        while time.time() < deadline and not done:
            time.sleep(0.5)
            for line in console_lines(args.serial):
                if not line.startswith(MARK + " ") or line in seen:
                    continue
                seen.append(line)
                last_progress = time.time()
                print(line[len(MARK) + 1:])
                if line.startswith(MARK + " done"):
                    done = True
            if done or time.time() - last_progress < args.refront_after:
                continue
            # A clock app that opens its own screen sends the host to the background, where ColorOS / API 35 freeze the
            # script; after --refront-after seconds without output the host is brought back (never over a chooser or a
            # permission dialog, which the person at the device answers).
            # zh-CN: 打开自身界面的时钟应用会把宿主送到后台, ColorOS / API 35 会在那里冻结脚本; 超过 --refront-after 秒无输出时
            # 把宿主切回前台 (选择器或权限对话框除外, 由设备旁的人操作).
            top = top_activity(args.serial)
            if any(hint in top for hint in WAITING_HINTS):
                if waiting_noted != top:
                    print("WAITING for the person at the device: %s" % top)
                    waiting_noted = top
            elif top and not top.startswith(PACKAGE + "/") and launcher:
                print("NOTE host brought back to the front (top was %s)" % top)
                adb(args.serial, "shell", "am", "start", "-n", launcher)
            last_progress = time.time()
        if not done:
            print("TIMEOUT after %.0f s (%d lines seen)" % (args.timeout, len(seen)))
        failed = [line for line in seen if " FAIL " in line]
        return 0 if done and not failed else 1
    finally:
        if not args.keep:
            adb(args.serial, "shell", "rm", "-r", DEVICE_DIR)
            local.unlink(missing_ok=True)


if __name__ == "__main__":
    sys.exit(main())
