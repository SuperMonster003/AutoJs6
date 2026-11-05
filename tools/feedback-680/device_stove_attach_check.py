"""Device check for feedback-680 P3 (3-Stove Agent "no connection within 15 seconds", F4).

For each scenario the host process is put into one state (running in the background, killed, force-stopped), 3-Stove
Agent's workbench is opened (it sends an attach request on start), and after --wait seconds the check reports whether
the request reached the host, which system lines mention a blocked start, the workbench banner and the link. With
--status the host then runs ai.agent.status() through RunIntentActivity and reports state / errorCode / reason.
The plugin-* scenarios check the other direction: the host keeps running, the plugin is killed (plugin-killed) or
force-stopped (plugin-stopped), and a host script connects on demand through ai.agent.presets(), in the foreground or
after the host was sent to the background (plugin-stopped-bg). Every workbench scenario also reports whether AutoJs6
came to the foreground (jump) while the workbench connected on its own, which it never should.
The tap-* scenarios check P3.6 (Stove 1.4.1): the workbench opens with the host killed, so its own request does not reach
the host, then the check taps the workbench's own "Connect to AutoJs6" button (only while the workbench is the top
activity and the button is enabled). tap-killed expects AutoJs6 to come to the foreground and finish connecting;
tap-running first starts the host process behind the workbench (the transparent RunIntentActivity without a script) and
expects the tap to connect without a jump. No other control is tapped: dialogs and plugin center switches are left to
the person at the device, and the tap-* scenarios stop with a NOTE when AutoJs6 shows anything but its main activity.

zh-CN: feedback-680 P3 的设备检查 (3-Stove Agent "15 秒内未建立连接", F4). 每个场景先把宿主进程置于一种状态 (后台运行, 已被杀,
已强行停止), 再打开 3-Stove Agent 的任务台 (启动时发出连接请求), --wait 秒后报告请求是否到达宿主, 系统日志中与启动被拦截有关的行,
任务台横幅与连接结果. 加 --status 时宿主随后经 RunIntentActivity 运行 ai.agent.status(), 报告 state / errorCode / reason.
plugin-* 场景检查反方向: 宿主保持运行, 插件被杀 (plugin-killed) 或被强行停止 (plugin-stopped), 宿主脚本经 ai.agent.presets()
按需连接, 宿主在前台或先进入后台 (plugin-stopped-bg). 任务台场景还报告自动连接期间 AutoJs6 是否被切到前台 (jump), 应当从不发生.
tap-* 场景检查 P3.6 (Stove 1.4.1): 宿主被杀后打开任务台, 自动连接的请求到不了宿主, 随后点任务台自己的 "连接 AutoJs6" 按钮
(只在任务台是最上层 Activity 且按钮可用时). tap-killed 期望 AutoJs6 被切到前台并完成连接; tap-running 先在任务台后面启动宿主进程
(不带脚本的透明 RunIntentActivity), 期望点按后连上且不跳转. 不点其他控件: 对话框与插件中心开关由设备旁的人操作,
AutoJs6 显示的不是主界面时 tap-* 场景以 NOTE 停下.

Usage: py -3 tools/feedback-680/device_stove_attach_check.py -s <serial>
           [--scenario running killed stopped asis plugin-killed plugin-stopped plugin-stopped-bg tap-killed tap-running]
           [--status]
"""
import argparse
import html
import pathlib
import re
import subprocess
import sys
import time

HOST = "org.autojs.autojs6"
STOVE = "io.github.supermonster003.autojs6.plugin.three.stove.agent"
STOVE_LAUNCHER = STOVE + "/.ui.LauncherActivity"
RUN_ACTIVITY = "org.autojs.autojs.external.open.RunIntentActivity"
BANNER_ID = STOVE + ":id/launcher_host_status"
CONNECT_ID = STOVE + ":id/launcher_connect"
HOST_MAIN = "org.autojs.autojs.ui.main.MainActivity"
DEVICE_DIR = "/sdcard/Download/aj6-f680-p3"
UI_DUMP = "/data/local/tmp/aj6-f680-p3-ui.xml"
MARK = "F680P3"
HOST_TAGS = ("ThreeStoveAgentAttach", "ThreeStoveAgentLink")
BLOCK_WORDS = ("prevent", "forbid", "block", "reject", "intercept", "denied", "not allow", "skip", "restrict")

STATUS_JS = """var MARK = '%s';
try {
    var s = ai.agent.status();
    console.log(MARK + ' status state=' + s.state + ' errorCode=' + s.errorCode + ' reason=' + s.reason + ' keys=' + Object.keys(s).sort().join('/'));
} catch (e) {
    console.log(MARK + ' status error=' + e);
}
console.log(MARK + ' done');
exit();
""" % MARK

# The host connects on demand (ai.agent.presets binds the plugin's agent service) while the plugin is not running.
# zh-CN: 插件未运行时由宿主按需连接 (ai.agent.presets 绑定插件的 agent 服务).
CONNECT_JS = """var MARK = '%s';
var keep = setInterval(function () {}, 1000);
function report() {
    var s = ai.agent.status();
    console.log(MARK + ' status state=' + s.state + ' errorCode=' + s.errorCode + ' reason=' + s.reason + ' keys=' + Object.keys(s).sort().join('/'));
    clearInterval(keep);
    exit();
}
setTimeout(function () {
  try {
    ai.agent.presets().then(function (p) {
        console.log(MARK + ' connect ok presets=' + p.length);
        report();
    }, function (e) {
        console.log(MARK + ' connect error=' + String(e).slice(0, 120));
        report();
    });
  } catch (e) {
    console.log(MARK + ' connect threw=' + String(e).slice(0, 120));
    report();
  }
}, %d);
"""


def adb(serial, *args, check=False):
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8",
                          errors="replace", check=check)


def shell(serial, *args):
    return adb(serial, "shell", *args).stdout.strip()


def package_line(serial, package):
    """versionCode / versionName / md5 of base.apk. zh-CN: 版本号 / 版本名 / base.apk 的 md5."""
    dump = shell(serial, "dumpsys", "package", package)
    code = re.search(r"versionCode=(\d+)", dump)
    name = re.search(r"versionName=(\S+)", dump)
    path = shell(serial, "pm", "path", package).splitlines()
    base = next((p[len("package:"):] for p in path if p.endswith("base.apk")), "")
    md5 = shell(serial, "md5sum", base).split()[0] if base else "-"
    return "%s versionCode=%s versionName=%s md5=%s" % (package, code.group(1) if code else "-",
                                                         name.group(1) if name else "-", md5[:8])


def background_line(serial, package):
    """Stopped state, standby bucket, background app ops and the idle whitelist. zh-CN: 停止状态, 待机分组, 后台 appops 与省电白名单."""
    dump = shell(serial, "dumpsys", "package", package)
    stopped = re.search(r"stopped=(\w+)", dump)
    bucket = shell(serial, "am", "get-standby-bucket", package)
    ops = []
    for op in ("RUN_IN_BACKGROUND", "RUN_ANY_IN_BACKGROUND"):
        out = shell(serial, "cmd", "appops", "get", package, op)
        ops.append("%s=%s" % (op, out.split(":", 1)[1].split(";")[0].strip() if ":" in out else out or "default"))
    whitelist = package in shell(serial, "dumpsys", "deviceidle", "whitelist")
    pid = shell(serial, "pidof", package)
    return "%s stopped=%s bucket=%s %s idleWhitelist=%s pid=%s" % (
        package, stopped.group(1) if stopped else "-", bucket, " ".join(ops), whitelist, pid or "-")


def launcher_activity(serial):
    out = shell(serial, "cmd", "package", "query-activities", "--brief", "-a", "android.intent.action.MAIN",
                "-c", "android.intent.category.LAUNCHER", HOST)
    for line in out.splitlines():
        line = line.strip()
        if line.startswith(HOST + "/") and "leakcanary" not in line:
            return line
    return None


def prepare(serial, scenario):
    """Puts the host process into the scenario's state. zh-CN: 把宿主进程置于场景要求的状态."""
    adb(serial, "shell", "am", "force-stop", STOVE)
    if scenario == "stopped":
        adb(serial, "shell", "am", "force-stop", HOST)
        return
    activity = launcher_activity(serial)
    if activity:
        adb(serial, "shell", "am", "start", "-n", activity)
        time.sleep(4)
    # The system settings screen sends the host to the background without touching it.
    # zh-CN: 打开系统设置页, 让宿主进入后台, 不对宿主做任何操作.
    adb(serial, "shell", "am", "start", "-a", "android.settings.SETTINGS")
    time.sleep(2)
    if scenario == "killed":
        adb(serial, "shell", "am", "kill", HOST)
        time.sleep(1)


def ui_node(serial, resource_id):
    """The dumped node of [resource_id] on screen, or None. zh-CN: 屏幕上 [resource_id] 的节点, 没有时为 None."""
    adb(serial, "shell", "uiautomator", "dump", UI_DUMP)
    xml = adb(serial, "exec-out", "cat", UI_DUMP).stdout
    adb(serial, "shell", "rm", "-f", UI_DUMP)
    return next((m.group(0) for m in re.finditer(r"<node [^>]*>", xml) if 'resource-id="%s"' % resource_id in m.group(0)), None)


def banner_text(serial):
    """The text of the workbench banner, or None when it is hidden (attached). zh-CN: 任务台横幅文字, 隐藏 (已连接) 时为 None."""
    tag = ui_node(serial, BANNER_ID)
    if tag is None:
        return None
    # A text holding double quotes is dumped in single quotes. zh-CN: 含双引号的文字以单引号包裹.
    text = re.search(r""" text=(?:"([^"]*)"|'([^']*)')""", tag)
    return html.unescape(text.group(1) if text.group(1) is not None else text.group(2)) if text else ""


def foreground(serial):
    """Package and activity of the top resumed activity. zh-CN: 最上层 (top resumed) Activity 的包名与类名."""
    out = shell(serial, "dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity|ResumedActivity:' | head -n 2")
    m = re.search(r"ActivityRecord\{\S+ u\d+ ([^/\s]+)/(\S+)", out)
    if not m:
        return None, None
    activity = m.group(2)
    return m.group(1), m.group(1) + activity if activity.startswith(".") else activity


def watch_foreground(serial, seconds, until_host=False):
    """Polls the top activity for [seconds]; returns the seconds until the host first came to the front (or None) and the
    host activity seen. zh-CN: 在 [seconds] 秒内轮询最上层 Activity, 返回宿主首次到前台的秒数 (没有为 None) 与看到的宿主 Activity."""
    start = time.time()
    while time.time() - start < seconds:
        package, activity = foreground(serial)
        if package == HOST:
            seen = round(time.time() - start, 1)
            if until_host:
                return seen, activity
            time.sleep(max(0.0, seconds - (time.time() - start)))
            return seen, activity
        time.sleep(0.4)
    return None, None


def tap_connect(serial):
    """Taps the workbench's own Connect button when the workbench is on top and the button is enabled.
    zh-CN: 任务台在最上层且按钮可用时, 点任务台自己的 "连接" 按钮."""
    package, activity = foreground(serial)
    if package != STOVE or not (activity or "").endswith(".ui.LauncherActivity"):
        return "SKIP foreground=%s" % (activity or "-")
    tag = ui_node(serial, CONNECT_ID)
    bounds = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag or "")
    if not tag or 'enabled="true"' not in tag or not bounds:
        return "SKIP connectButton=%s" % ("hidden" if not tag else "disabled")
    x1, y1, x2, y2 = map(int, bounds.groups())
    adb(serial, "shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
    return None


def tap_scenario(serial, scenario, wait):
    """tap-killed / tap-running, see the module doc. zh-CN: 见模块说明."""
    prepare(serial, "killed")
    print("SCENARIO %s before: %s" % (scenario, background_line(serial, HOST)))
    adb(serial, "logcat", "-c")
    adb(serial, "shell", "am", "start", "-n", STOVE_LAUNCHER)
    jump, _ = watch_foreground(serial, wait)
    text = banner_text(serial)
    _, _, blocked = log_summary(serial)
    print("AUTO %s jump=%s banner=%s" % (scenario, jump is not None, "-" if text is None else text))
    for line in blocked[:2]:
        print("  system: " + line[:200])
    if jump is not None or text is None:
        print("INFO %s the workbench did not stay with an unconnected banner, no tap" % scenario)
        return
    if scenario == "tap-running":
        adb(serial, "shell", "am", "start", "-n", HOST + "/" + RUN_ACTIVITY)
        time.sleep(3)
        print("HOST %s started behind the workbench pid=%s top=%s" % (scenario, shell(serial, "pidof", HOST) or "-",
                                                                     foreground(serial)[1] or "-"))
    skipped = tap_connect(serial)
    if skipped:
        print("INFO %s %s" % (scenario, skipped))
        return
    tapped = time.time()
    jump, activity = watch_foreground(serial, 10, until_host=scenario == "tap-killed")
    if scenario == "tap-killed":
        if jump is None:
            print("FAIL %s AutoJs6 did not come to the foreground within 10 s" % scenario)
            return
        if activity != HOST_MAIN:
            print("NOTE %s AutoJs6 shows %s, left to the person at the device" % (scenario, activity))
            return
        time.sleep(4)
        host_lines, started, _ = log_summary(serial)
        print("TAP %s jump=True after=%.1fs activity=%s hostPid=%s procStart=%d hostLogLines=%d" % (
            scenario, jump, activity.rsplit(".", 1)[-1], shell(serial, "pidof", HOST) or "-", len(started), len(host_lines)))
        for line in started:
            print("  start: " + line[:200])
        adb(serial, "shell", "am", "start", "-n", STOVE_LAUNCHER)
        time.sleep(5)
    else:
        print("TAP %s jump=%s watched=%.0fs" % (scenario, jump is not None, time.time() - tapped))
    top = foreground(serial)[0]
    if top != STOVE:
        print("FAIL %s the workbench is not on top (top=%s)" % (scenario, top or "-"))
        return
    text = banner_text(serial)
    attached = text is None
    ok = attached and (scenario == "tap-killed" or jump is None)
    print("%s %s attached=%s banner=%s" % ("PASS" if ok else "FAIL", scenario, attached, "-" if text is None else text))


def log_summary(serial, target=HOST):
    """Whether the request reached the host, and the system lines about a blocked start of [target].
    zh-CN: 请求是否到达宿主, 以及系统日志中 [target] 启动被拦截的行."""
    out = adb(serial, "logcat", "-d", "-v", "brief").stdout.splitlines()
    host_lines = [l for l in out if any(t in l for t in HOST_TAGS)]
    started = [l for l in out if "Start proc" in l and re.search(re.escape(target) + r"[/: ]", l)]
    blocked = [l for l in out if "start " + target in l or (target in l and "AppsFilter" not in l and "ThreeStoveAgent" not in l
                                                             and any(w in l.lower() for w in BLOCK_WORDS))]
    return host_lines[:6], started[:2], blocked[:6]


def prepare_plugin(serial, scenario):
    """Leaves the host running and the plugin killed or force-stopped. zh-CN: 宿主保持运行, 插件被杀或被强行停止."""
    adb(serial, "shell", "am", "force-stop", STOVE)
    if scenario.startswith("plugin-killed"):
        adb(serial, "shell", "am", "start", "-n", STOVE_LAUNCHER)
        time.sleep(4)
        adb(serial, "shell", "am", "start", "-a", "android.settings.SETTINGS")
        time.sleep(2)
        adb(serial, "shell", "am", "kill", STOVE)
        time.sleep(1)


def run_status(serial, timeout, script=STATUS_JS, background=False):
    path = pathlib.Path(__file__).resolve().parent / "device_stove_attach_check.generated.js"
    path.write_text(script, encoding="utf-8")
    remote = DEVICE_DIR + "/status.js"
    adb(serial, "shell", "mkdir", "-p", DEVICE_DIR)
    adb(serial, "push", str(path), remote, check=True)
    path.unlink(missing_ok=True)
    adb(serial, "logcat", "-c")
    activity = launcher_activity(serial)
    if activity:
        adb(serial, "shell", "am", "start", "-n", activity)
        time.sleep(3)
    adb(serial, "shell", "am", "start", "-n", HOST + "/" + RUN_ACTIVITY, "-e", "path", remote)
    if background:
        # The script waits 8 s before connecting; the settings screen sends the host to the background first.
        # zh-CN: 脚本先等 8 秒再连接, 期间打开系统设置页让宿主进入后台.
        time.sleep(3)
        adb(serial, "shell", "am", "start", "-a", "android.settings.SETTINGS")
    deadline = time.time() + timeout
    result, lines = None, []
    while time.time() < deadline:
        time.sleep(0.5)
        lines = [l[l.find(MARK) + len(MARK) + 1:].strip()
                 for l in adb(serial, "logcat", "-d", "-s", "GlobalConsole").stdout.splitlines() if MARK + " " in l]
        result = next((l for l in lines if l.startswith("status ")), None)
        if result:
            break
    adb(serial, "shell", "rm", "-r", DEVICE_DIR)
    extra = [l for l in lines if not l.startswith("status ") and l != "done"]
    return " | ".join(extra + [result or "status TIMEOUT"])


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--scenario", nargs="+", default=["running", "killed", "stopped"],
                        choices=["running", "killed", "stopped", "asis", "plugin-killed", "plugin-stopped", "plugin-stopped-bg",
                                 "tap-killed", "tap-running"])
    parser.add_argument("--wait", type=float, default=18)
    parser.add_argument("--status", action="store_true")
    parser.add_argument("--status-timeout", type=float, default=30)
    args = parser.parse_args()
    s = args.serial
    print("DEVICE model=%s android=%s rom=%s" % (shell(s, "getprop", "ro.product.model"),
                                                shell(s, "getprop", "ro.build.version.release"),
                                                shell(s, "getprop", "ro.build.version.oplusrom") or "-"))
    print("PACKAGE " + package_line(s, HOST))
    print("PACKAGE " + package_line(s, STOVE))
    print("BACKGROUND " + background_line(s, HOST))
    print("BACKGROUND " + background_line(s, STOVE))
    for scenario in args.scenario:
        if scenario.startswith("tap-"):
            tap_scenario(s, scenario, args.wait)
            continue
        if scenario.startswith("plugin-"):
            prepare_plugin(s, scenario)
            print("SCENARIO %s before: %s" % (scenario, background_line(s, STOVE)))
            adb(s, "logcat", "-c")
            background = scenario.endswith("-bg")
            result = run_status(s, args.status_timeout, CONNECT_JS % (MARK, 8000 if background else 0), background)
            _, _, blocked = log_summary(s, STOVE)
            for line in blocked:
                print("  system: " + line[:200])
            print("%s %s %s" % ("PASS" if "connect ok" in result else "INFO", scenario, result))
            continue
        if scenario != "asis":
            prepare(s, scenario)
        print("SCENARIO %s before: %s" % (scenario, background_line(s, HOST)))
        pid_before = shell(s, "pidof", HOST)
        adb(s, "logcat", "-c")
        if scenario == "asis":
            adb(s, "shell", "am", "force-stop", STOVE)
        adb(s, "shell", "am", "start", "-n", STOVE_LAUNCHER)
        jump, _ = watch_foreground(s, args.wait)
        host_lines, started, blocked = log_summary(s)
        pid_after = shell(s, "pidof", HOST)
        text = banner_text(s)
        attached = text is None
        print("SCENARIO %s hostPid %s -> %s, procStart=%d, hostLogLines=%d, jump=%s" % (
            scenario, pid_before or "-", pid_after or "-", len(started), len(host_lines), jump is not None))
        for line in host_lines:
            print("  host: " + line[:200])
        for line in blocked:
            print("  system: " + line[:200])
        print("%s %s attached=%s banner=%s" % ("PASS" if attached else "INFO", scenario, attached,
                                               "-" if text is None else text))
        if args.status:
            print("STATUS %s %s" % (scenario, run_status(s, args.status_timeout)))
    adb(s, "shell", "am", "force-stop", STOVE)
    print("DONE")
    return 0


if __name__ == "__main__":
    sys.exit(main())
