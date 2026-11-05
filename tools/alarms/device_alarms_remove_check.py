"""Checks that a script's own alarms.remove still starts the scripts bound to `change` (3-Chime Alarm roadmap Q14 (b)).

Usage: py -3.12 -I tools/alarms/device_alarms_remove_check.py -s SERIAL [--grace 10] [--timeout 180] [--keep]

Needs a debug host (run-as reads files/alarm/bindings.json) with the 3-Chime Alarm plugin installed and enabled. Pushes
two bound scripts and one check script, runs the check script through RunIntentActivity (host launcher activity in front
first, as tools/alarms/device_alarms_check.py), then prints one line per check: PASS / FAIL / SKIP with the key value.
The test alarms are added disabled, so nothing rings and no exact alarm permission is needed.

- available: alarms.isAvailable() is true.
- removeChange: alarm A has bound.js on `change` and ring.js on `ring`; alarms.remove(A) answers true and
  alarms.bindings(A) is empty right away; bound.js starts once with currentEvent() type `change`, action `remove`,
  source `script` (the delay from the removal is printed); ring.js does not start.
- removeThenBind: alarm B has bound.js on `change`; right after alarms.remove(B) the script binds alarm C (the hint send
  that follows reports B unknown); bound.js still starts once for B.
- removeOther: alarm C (bound on `ring` only) is removed; no script starts.
- once: after the grace period every alarm has exactly the records above (no second start).
- bindingsFile: --grace + 2 seconds after the last removal files/alarm/bindings.json holds none of A, B, C.

The pushed files are removed afterwards unless --keep is given; the test alarms are removed by the check itself.

zh-CN: 检查脚本自己的 alarms.remove 仍会启动绑定在 `change` 上的脚本 (3-Chime Alarm 路线图 Q14 (b)). 需要 debug 宿主 (run-as 读取
files/alarm/bindings.json) 并已安装启用 3-Chime Alarm 插件. 推送两个绑定脚本与一个检查脚本, 先把宿主启动器活动切到前台, 再经 RunIntentActivity
运行检查脚本 (同 tools/alarms/device_alarms_check.py), 每项检查打印一行 PASS / FAIL / SKIP 与关键值. 测试闹钟以停用状态添加, 不会响铃, 也不需要精确闹钟权限.
- available: alarms.isAvailable() 为 true.
- removeChange: 闹钟 A 的 change 绑定 bound.js, ring 绑定 ring.js; alarms.remove(A) 返回 true, 随即 alarms.bindings(A) 为空; bound.js 以 currentEvent()
  type change, action remove, source script 启动一次 (打印距删除的延迟); ring.js 不启动.
- removeThenBind: 闹钟 B 的 change 绑定 bound.js; alarms.remove(B) 之后立即绑定闹钟 C (随后的提示表发送把 B 报为未知); bound.js 仍为 B 启动一次.
- removeOther: 删除只绑定 ring 的闹钟 C; 不启动任何脚本.
- once: 宽限期过后每个闹钟的记录与上述一致 (没有第二次启动).
- bindingsFile: 最后一次删除后 --grace + 2 秒, files/alarm/bindings.json 不含 A, B, C.
除非给出 --keep, 推送的文件在结束后删除; 测试闹钟由检查脚本自行删除.
"""
import argparse
import json
import pathlib
import random
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from device_alarms_check import CHIME_PACKAGE, PACKAGE, RUN_ACTIVITY, adb, bring_host_to_front, console_lines, js_string  # noqa: E402

DEVICE_DIR = "/sdcard/Download/aj6-alarms-remove-check"
MARK = "AJ6ALARMS"

BOUND = r"""
var e = alarms.currentEvent();
files.append(DIR + '/events.txt', JSON.stringify({
    script: NAME, type: e && e.type, action: e && e.action, source: e && e.source, alarmId: e && e.alarmId, at: Date.now(),
}) + '\n');
"""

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

function records(alarmId) {
    var path = files.join(DIR, 'events.txt');
    if (!files.exists(path)) return [];
    return files.read(path).split('\n').filter(function (line) { return line.trim(); })
        .map(function (line) { return JSON.parse(line); })
        .filter(function (r) { return r.alarmId === alarmId; });
}

function waitRecords(alarmId, count, millis) {
    var end = Date.now() + millis;
    var found = records(alarmId);
    while (found.length < count && Date.now() < end) {
        sleep(200);
        found = records(alarmId);
    }
    return found;
}

/* The `change` / `add` trigger of a new alarm is handled before the bindings exist (sleep after adding). */
/* zh-CN: 新闹钟的 `change` / `add` 触发在绑定之前处理完 (添加后等待片刻). */
function addAlarm(suffix) {
    var alarm = alarms.add({ time: '03:17', label: LABEL + '-' + suffix, enabled: false });
    sleep(1500);
    return alarm;
}

function expectChange(found, removedAt) {
    assert(found.length === 1, found.length + ' records: ' + JSON.stringify(found).slice(0, 200));
    var r = found[0];
    assert(r.script === 'bound', 'started ' + r.script);
    assert(r.type === 'change' && r.action === 'remove', 'type=' + r.type + ' action=' + r.action);
    assert(r.source === 'script', 'source=' + r.source);
    return 'bound.js type=change action=remove source=script delay=' + (r.at - removedAt) + 'ms';
}

var bound = files.join(DIR, 'bound.js');
var ringOnly = files.join(DIR, 'ring.js');
var ids = {};
var lastRemoval = Date.now();

check('available', function () {
    assert(alarms.isAvailable() === true, 'isAvailable() = ' + alarms.isAvailable());
    return 'true';
});

check('removeChange', function () {
    var a = addAlarm('a');
    ids.a = a.id;
    alarms.bind(a.id, bound, { events: ['change'] });
    alarms.bind(a.id, ringOnly, { events: ['ring'] });
    assert(alarms.bindings(a.id).length === 2, 'bindings before: ' + alarms.bindings(a.id).length);
    var removedAt = Date.now();
    assert(alarms.remove(a.id) === true, 'remove did not answer true');
    lastRemoval = Date.now();
    var left = alarms.bindings(a.id).length;
    assert(left === 0, 'alarms.bindings() right after remove: ' + left);
    return expectChange(waitRecords(a.id, 1, 15000), removedAt) + ' bindingsAfterRemove=0';
});

check('removeThenBind', function () {
    var b = addAlarm('b');
    var c = addAlarm('c');
    ids.b = b.id;
    ids.c = c.id;
    alarms.bind(b.id, bound, { events: ['change'] });
    var removedAt = Date.now();
    assert(alarms.remove(b.id) === true, 'remove did not answer true');
    lastRemoval = Date.now();
    alarms.bind(c.id, ringOnly, { events: ['ring'] });
    return expectChange(waitRecords(b.id, 1, 15000), removedAt) + ' then bound C';
});

check('removeOther', function () {
    assert(ids.c, 'no alarm C');
    assert(alarms.remove(ids.c) === true, 'remove did not answer true');
    lastRemoval = Date.now();
    var found = waitRecords(ids.c, 1, 5000);
    assert(found.length === 0, found.length + ' records: ' + JSON.stringify(found).slice(0, 200));
    return 'no start for the ring-only binding';
});

/* Waits out the grace period of the last removal, then checks that nothing started a second time. */
/* zh-CN: 等过最后一次删除的宽限期, 再检查没有第二次启动. */
var wait = lastRemoval + GRACE_MS + 2000 - Date.now();
if (wait > 0) sleep(wait);
check('once', function () {
    var counts = ['a', 'b', 'c'].map(function (key) { return key + '=' + (ids[key] ? records(ids[key]).length : '-'); });
    assert(ids.a && records(ids.a).length === 1 && ids.b && records(ids.b).length === 1 && ids.c && records(ids.c).length === 0, counts.join(' '));
    var ring = files.exists(files.join(DIR, 'events.txt')) && files.read(files.join(DIR, 'events.txt')).indexOf('"ring"') >= 0;
    assert(!ring, 'ring.js started');
    return counts.join(' ') + ' after ' + (Date.now() - lastRemoval) + 'ms';
});

console.log(MARK + ' ids ' + [ids.a, ids.b, ids.c].join(','));
console.log(MARK + ' done failed=' + failed);
exit();
"""


def bindings_file(serial):
    """The alarm ids in files/alarm/bindings.json of the host (run-as, debug host only), or None when unreadable.

    zh-CN: 宿主 files/alarm/bindings.json 中的闹钟 id (run-as, 仅 debug 宿主); 读不到时为 None.
    """
    result = adb(serial, "shell", "run-as", PACKAGE, "cat", "files/alarm/bindings.json")
    text = result.stdout.strip()
    if result.returncode != 0 or not text:
        return None if "No such file" not in (result.stdout + result.stderr) else set()
    try:
        return {row.get("alarmId") for row in json.loads(text).get("bindings", [])}
    except (ValueError, AttributeError):
        return None


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--grace", type=int, default=10, help="the host's remove grace in seconds (AlarmRemovalGrace.GRACE_MS)")
    parser.add_argument("--timeout", type=float, default=180)
    parser.add_argument("--keep", action="store_true")
    args = parser.parse_args()

    if not adb(args.serial, "shell", "pm", "path", CHIME_PACKAGE).stdout.strip():
        print("SKIP the 3-Chime Alarm package is not installed on %s" % args.serial)
        return 2
    label = "chime-q14-%04d" % random.randrange(10000)
    flags = "var DIR = %s; var MARK = %s; var LABEL = %s; var GRACE_MS = %d;" % (
        js_string(DEVICE_DIR), js_string(MARK), js_string(label), args.grace * 1000)
    here = pathlib.Path(__file__).resolve().parent
    generated = {
        "check.js": flags + chr(10) + SCRIPT,
        "bound.js": "var DIR = %s; var NAME = 'bound';" % js_string(DEVICE_DIR) + chr(10) + BOUND,
        "ring.js": "var DIR = %s; var NAME = 'ring';" % js_string(DEVICE_DIR) + chr(10) + BOUND,
    }
    locals_ = []
    try:
        adb(args.serial, "shell", "rm", "-r", DEVICE_DIR)
        adb(args.serial, "shell", "mkdir", "-p", DEVICE_DIR, check=True)
        for name, text in generated.items():
            local = here / ("device_alarms_remove_check.generated." + name)
            local.write_text(text, encoding="utf-8")
            locals_.append(local)
            adb(args.serial, "push", str(local), DEVICE_DIR + "/" + name, check=True)
        bring_host_to_front(args.serial)
        adb(args.serial, "logcat", "-c")
        adb(args.serial, "shell", "am", "start", "-n", PACKAGE + "/" + RUN_ACTIVITY, "-e", "path", DEVICE_DIR + "/check.js", check=True)
        seen = []
        ids = []
        deadline = time.time() + args.timeout
        done = False
        while time.time() < deadline and not done:
            time.sleep(0.5)
            for line in console_lines(args.serial):
                if not line.startswith(MARK + " ") or line in seen:
                    continue
                seen.append(line)
                if line.startswith(MARK + " ids "):
                    ids = [i for i in line[len(MARK) + 5:].split(",") if i]
                    continue
                print(line[len(MARK) + 1:])
                if line.startswith(MARK + " done"):
                    done = True
        if not done:
            print("TIMEOUT after %.0f s (%d lines seen)" % (args.timeout, len(seen)))
        bound_ids = bindings_file(args.serial)
        if bound_ids is None:
            print("bindingsFile FAIL files/alarm/bindings.json unreadable (run-as needs a debug host)")
            file_ok = False
        elif not ids:
            print("bindingsFile SKIP the check script named no alarm")
            file_ok = False
        else:
            left = [i for i in ids if i in bound_ids]
            file_ok = not left
            print("bindingsFile %s %d test alarm(s) left of %d, %d other row(s)" % (
                "PASS" if file_ok else "FAIL", len(left), len(ids), len(bound_ids - set(ids))))
        failed = [line for line in seen if " FAIL " in line]
        return 0 if done and not failed and file_ok else 1
    finally:
        if not args.keep:
            adb(args.serial, "shell", "rm", "-r", DEVICE_DIR)
            for local in locals_:
                local.unlink(missing_ok=True)


if __name__ == "__main__":
    sys.exit(main())
