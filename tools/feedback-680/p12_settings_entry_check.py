"""Device check for feedback-680 P12.1 (F22): the "Open plugin settings" row of the plugin settings page.

Usage: py -3.12 -I -u tools/feedback-680/p12_settings_entry_check.py -s SERIAL --work DIR [--install HOST_APK]

The installed host must be a debuggable build (run-as runs the probe scripts). With --install the installed host is
first pulled into DIR (version and md5 are printed), the given APK is installed with `install -r -d` (data kept), and
at the end the original APK is installed again and its md5 compared.

For each plugin the plugin settings page of the host is opened by a script (the activity is not exported):
  mcp       MCP Server: expects the settings row with the MCP summary; without a launcher no launch row; tapping the
            settings row opens the plugin's settings activity.
  terminal  3-Shell Terminal: expects the settings row with the terminal summary and the launch row; tapping opens it.
  stove     3-Stove Agent: without the org.autojs.plugin.SETTINGS_ACTION meta-data only the launch row (Q72); with
            it both rows, and tapping opens the plugin's settings.
  bare      the first installed plugin of a candidate list with neither a launcher nor the meta-data: no settings row,
            the launch row says "No launch page for current plugin".
The expected rows follow the plugin facts read in the host (launcher entry and meta-data). Row texts are matched
against all 11 values directories, so the device language does not matter. Prints one line per case (no screen
text beyond the matched row names) and returns 1 on FAIL.
zh-CN: feedback-680 P12.1 设备检查: 插件设置页的 "打开插件设置页" 行 (MCP Server / Terminal / Stove / 无启动页插件).
"""
import argparse
import hashlib
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

HOST = "org.autojs.autojs6"
RUN_ACTIVITY = "org.autojs.autojs.external.open.RunIntentActivity"
SETTINGS_ACTIVITY = "org.autojs.autojs.core.plugin.center.PluginSettingsActivity"
META = "org.autojs.plugin.SETTINGS_ACTION"
DEVICE_TMP = "/data/local/tmp/aj6-p12"
PRIVATE_DIR = "files/p12-probe"
PREFIX = "io.github.supermonster003.autojs6.plugin."
CASES = {
    "mcp": (PREFIX + "mcp.server", "MCP Server", "summary_plugin_settings_page_mcp_server"),
    "terminal": (PREFIX + "three.shell.terminal", "3-Shell Terminal", "summary_plugin_settings_page_terminal"),
    "stove": (PREFIX + "three.stove.agent", "3-Stove Agent", "summary_plugin_settings_page_three_stove_agent"),
}
OFFICIAL = {CASES["mcp"][0], CASES["terminal"][0]}
BARE_CANDIDATES = ["opencv", "offlinedocs", "dexcompiler", "mlkit.barcode", "imagequant", "yolo.ncnn", "autojs4.runtime"]
KEYS = ["text_plugin_open_settings_page", "text_plugin_jump_to_launch_page", "summary_plugin_jump_to_launch_page",
        "summary_plugin_no_launch_page", "summary_plugin_settings_page_default"] + [c[2] for c in CASES.values()]
RES = pathlib.Path(__file__).resolve().parents[2] / "app" / "src" / "main" / "res"
APP_RES = RES.parents[1] / "app" / "res"

FACTS_SCRIPT = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var pm = ctx.getPackageManager();
var lines = [];
__PACKAGES__.forEach(function (p) {
    var row = [p, 'no', '-', '-', '-'];
    try {
        var ai = pm.getApplicationInfo(p, android.content.pm.PackageManager.GET_META_DATA);
        row[1] = 'yes';
        row[2] = String(pm.getPackageInfo(p, 0).versionName);
        var li = pm.getLaunchIntentForPackage(p);
        if (li != null && li.getComponent() != null) row[3] = String(li.getComponent().getClassName());
        var md = ai.metaData;
        if (md != null && md.get('__META__') != null) row[4] = String(md.get('__META__'));
    } catch (e) {
    }
    lines.push(row.join('\\t'));
});
var out = new java.io.File(ctx.getFilesDir(), 'p12-probe/facts.txt');
files.write(out.getAbsolutePath(), lines.join('\\n'));
"""

OPEN_SCRIPT = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var i = new android.content.Intent();
i.setClassName(ctx, '__ACTIVITY__');
i.putExtra('extra_package_name', '__PKG__');
i.putExtra('extra_title', '__TITLE__');
i.putExtra('extra_source', 'OFFICIAL');
i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
ctx.startActivity(i);
"""


def adb(serial, *args, check=False, timeout=300):
    result = subprocess.run(["adb", "-s", serial, *args], capture_output=True, timeout=timeout)
    if check and result.returncode != 0:
        text = (result.stderr or result.stdout).decode("utf-8", "replace").strip().splitlines()[-1:]
        sys.exit(f"adb {args[0]} failed: {text}")
    return result


def shell(serial, command, timeout=300):
    return adb(serial, "shell", command, timeout=timeout).stdout.decode("utf-8", "replace").replace("\r", "")


def md5(path):
    return hashlib.md5(pathlib.Path(path).read_bytes()).hexdigest()


def load_texts():
    """Key -> set of texts of the key in every values directory (Android escapes undone)."""
    texts = {key: set() for key in KEYS}
    for directory in sorted(RES.glob("values*")) + sorted(APP_RES.glob("values*")):
        path = directory / "strings.xml"
        if not path.is_file():
            continue
        for node in ET.parse(path).getroot().iter("string"):
            key = node.get("name")
            if key in texts and node.text:
                texts[key].add(node.text.replace("\\'", "'").replace('\\"', '"').strip('"'))
    missing = [key for key, values in texts.items() if not values]
    if missing:
        sys.exit(f"strings not found: {missing}")
    return texts


def host_version(serial):
    out = shell(serial, f"dumpsys package {HOST}")
    code = re.search(r"versionCode=(\d+)", out)
    return code.group(1) if code else "?"


def pull_host(serial, target):
    path = shell(serial, f"pm path {HOST}").strip().splitlines()
    if len(path) != 1 or not path[0].startswith("package:"):
        sys.exit(f"unexpected host paths: {path}")
    adb(serial, "pull", path[0][len("package:"):], str(target), check=True)
    return md5(target)


def push_private(serial, work, name, content):
    local = work / name
    local.write_text(content, encoding="utf-8")
    adb(serial, "shell", "mkdir", "-p", DEVICE_TMP, check=True)
    adb(serial, "push", str(local), f"{DEVICE_TMP}/{name}", check=True)
    adb(serial, "shell", f"run-as {HOST} mkdir -p {PRIVATE_DIR} && cat {DEVICE_TMP}/{name} | "
                         f"run-as {HOST} sh -c 'cat > {PRIVATE_DIR}/{name}'", check=True)
    adb(serial, "shell", "rm", "-f", f"{DEVICE_TMP}/{name}")


def run_private_script(serial, name):
    files_dir = shell(serial, f"run-as {HOST} pwd").strip()
    adb(serial, "shell", "am", "start", "-n", f"{HOST}/{RUN_ACTIVITY}", "-e", "path",
        f"{files_dir}/{PRIVATE_DIR}/{name}", check=True)


def start_host(serial):
    adb(serial, "shell", "am", "force-stop", HOST)
    out = shell(serial, "cmd package query-activities --brief -a android.intent.action.MAIN "
                        f"-c android.intent.category.LAUNCHER {HOST}")
    activities = [l.strip() for l in out.splitlines() if l.strip().startswith(HOST + "/") and "leakcanary" not in l]
    if not activities:
        sys.exit("no launcher activity of the host")
    adb(serial, "shell", "am", "start", "-n", activities[0], check=True)
    deadline = time.time() + 15
    while time.time() < deadline and not shell(serial, f"pidof {HOST}").strip():
        time.sleep(0.3)
    time.sleep(4)


def resumed(serial):
    out = shell(serial, "dumpsys activity activities")
    match = re.search(r"(?:mResumedActivity|ResumedActivity)\S*:? ActivityRecord\{\S+ u\d+ (\S+)/(\S+)", out)
    return (match.group(1), match.group(2)) if match else ("-", "-")


def read_facts(serial, work, packages):
    script = FACTS_SCRIPT.replace("__PACKAGES__", repr(packages)).replace("__META__", META)
    push_private(serial, work, "facts.js", script)
    adb(serial, "shell", f"run-as {HOST} rm -f {PRIVATE_DIR}/facts.txt")
    run_private_script(serial, "facts.js")
    deadline = time.time() + 30
    while time.time() < deadline:
        out = adb(serial, "exec-out", "run-as", HOST, "cat", f"{PRIVATE_DIR}/facts.txt")
        if out.returncode == 0 and out.stdout.strip() and b"No such file" not in out.stdout:
            facts = {}
            for line in out.stdout.decode("utf-8").splitlines():
                package, installed, version, launcher, meta = line.split("\t")
                facts[package] = {"installed": installed == "yes", "version": version,
                                  "launcher": None if launcher == "-" else launcher,
                                  "meta": None if meta == "-" else meta}
            return facts
        time.sleep(1)
    sys.exit("the facts probe wrote nothing")


def dump_rows(serial):
    """Preference rows of the current screen: list of (title, summary, center)."""
    for _ in range(3):
        shell(serial, f"mkdir -p {DEVICE_TMP} && uiautomator dump {DEVICE_TMP}/ui.xml >/dev/null 2>&1")
        data = adb(serial, "exec-out", "cat", f"{DEVICE_TMP}/ui.xml").stdout
        if data.startswith(b"<?xml"):
            break
        time.sleep(1)
    else:
        sys.exit("uiautomator dump failed")
    root = ET.fromstring(data.decode("utf-8"))
    parents = {child: parent for parent in root.iter() for child in parent}
    rows = []
    for node in root.iter("node"):
        if node.get("resource-id") != "android:id/title":
            continue
        container = parents.get(node)
        while container is not None and parents.get(container) is not None and \
                not any(n.get("resource-id") == "android:id/summary" for n in container.iter("node")):
            container = parents.get(container)
        summary = next((n.get("text") for n in container.iter("node") if n.get("resource-id") == "android:id/summary"), "") \
            if container is not None else ""
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
        rows.append((node.get("text"), summary, ((x1 + x2) // 2, (y1 + y2) // 2)))
    return rows


def find_row(rows, titles):
    return next((row for row in rows if row[0] in titles), None)


def check_case(serial, work, name, package, title, summary_key, fact, texts):
    expect_settings = fact["meta"] is not None or package in OFFICIAL
    expect_launch_enabled = fact["launcher"] is not None
    expect_launch = not expect_settings or expect_launch_enabled
    start_host(serial)
    script = OPEN_SCRIPT.replace("__ACTIVITY__", SETTINGS_ACTIVITY).replace("__PKG__", package).replace("__TITLE__", title)
    push_private(serial, work, f"open-{name}.js", script)
    run_private_script(serial, f"open-{name}.js")
    time.sleep(4)
    page = resumed(serial)
    if page != (HOST, SETTINGS_ACTIVITY):
        return False, f"plugin settings page not shown (resumed {page[1]})"
    rows = dump_rows(serial)
    settings_row = find_row(rows, texts["text_plugin_open_settings_page"])
    launch_row = find_row(rows, texts["text_plugin_jump_to_launch_page"])
    notes = []
    ok = True
    if (settings_row is not None) != expect_settings:
        ok = False
    if settings_row is not None:
        good = settings_row[1] in texts[summary_key]
        ok &= good
        notes.append(f"settings=shown(summary {'ok' if good else 'WRONG'})")
    else:
        notes.append("settings=hidden")
    if (launch_row is not None) != expect_launch:
        ok = False
    if launch_row is not None:
        key = "summary_plugin_jump_to_launch_page" if expect_launch_enabled else "summary_plugin_no_launch_page"
        good = launch_row[1] in texts[key]
        ok &= good
        notes.append(f"launch=shown({'enabled' if key.startswith('summary_plugin_jump') else 'no launch page'} "
                     f"summary {'ok' if good else 'WRONG'})")
    else:
        notes.append("launch=hidden")
    if settings_row is not None:
        adb(serial, "shell", "input", "tap", str(settings_row[2][0]), str(settings_row[2][1]))
        time.sleep(4)
        opened = resumed(serial)
        good = opened[0] == package
        ok &= good
        notes.append(f"tap->{opened[0].replace(PREFIX, '~.')}/{opened[1]}")
        if good:
            adb(serial, "shell", "input", "keyevent", "4")
            time.sleep(2)
            back = resumed(serial)
            notes.append(f"back->{'plugin settings page' if back == (HOST, SETTINGS_ACTIVITY) else back[1]}")
    expected = f"expected settings={'shown' if expect_settings else 'hidden'} launch={'shown' if expect_launch else 'hidden'}"
    return ok, "; ".join(notes) + f" ({expected})"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--work", required=True, type=pathlib.Path)
    parser.add_argument("--install", type=pathlib.Path, help="host APK to test; the original is restored afterwards")
    parser.add_argument("--cases", default="mcp,terminal,stove,bare")
    args = parser.parse_args()
    serial, work = args.serial, args.work
    work.mkdir(parents=True, exist_ok=True)
    texts = load_texts()
    original = work / "host-original.apk"
    if args.install:
        version = host_version(serial)
        digest = pull_host(serial, original)
        print(f"BACKUP host {version} md5 {digest[:8]} -> {original.name}")
        result = adb(serial, "install", "-r", "-d", str(args.install), timeout=600)
        if b"Success" not in result.stdout:
            sys.exit(f"install failed: {(result.stdout + result.stderr).decode('utf-8', 'replace').strip()[-200:]}")
        print(f"INSTALL test host {host_version(serial)} md5 {md5(args.install)[:8]}")
    failures = 0
    try:
        packages = [c[0] for c in CASES.values()] + [PREFIX + c for c in BARE_CANDIDATES]
        facts = read_facts(serial, work, packages)
        for package in packages:
            fact = facts[package]
            if fact["installed"]:
                print(f"FACT {package.replace(PREFIX, '~.')} {fact['version']} launcher="
                      f"{'yes' if fact['launcher'] else 'no'} meta={fact['meta'] or '-'}")
        for name in args.cases.split(","):
            if name == "bare":
                package = next((p for p in [PREFIX + c for c in BARE_CANDIDATES] if facts[p]["installed"]
                                and facts[p]["launcher"] is None and facts[p]["meta"] is None), None)
                if package is None:
                    print("CASE bare SKIP (no installed candidate without launcher and meta-data)")
                    continue
                title, summary_key = package.replace(PREFIX, ""), "summary_plugin_settings_page_default"
            else:
                package, title, summary_key = CASES[name]
                if not facts[package]["installed"]:
                    print(f"CASE {name} SKIP (not installed)")
                    continue
            ok, detail = check_case(serial, work, name, package, title, summary_key, facts[package], texts)
            failures += 0 if ok else 1
            print(f"CASE {name} {package.replace(PREFIX, '~.')} {'PASS' if ok else 'FAIL'}: {detail}")
    finally:
        adb(serial, "shell", "am", "force-stop", HOST)
        adb(serial, "shell", f"run-as {HOST} rm -rf {PRIVATE_DIR}")
        adb(serial, "shell", "rm", "-rf", DEVICE_TMP)
        if args.install:
            result = adb(serial, "install", "-r", "-d", str(original), timeout=600)
            restored = work / "host-restored.apk"
            same = b"Success" in result.stdout and pull_host(serial, restored) == md5(original)
            print(f"RESTORE host {host_version(serial)} md5 {'matches' if same else 'DIFFERS'} the backup")
            failures += 0 if same else 1
    print(f"SUMMARY {'PASS' if failures == 0 else 'FAIL'} failures={failures}")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
