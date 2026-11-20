"""Fresh-install check of the working directory auto creation (docs/explorer/ROADMAP.md P1.5 / T14).

    py -3.12 -I tools/explorer/device_fresh_install_check.py SERIAL [--apk PATH] [--package org.autojs.autojs6]
        [--wipe-working-dir] [--timeout 40]

Preconditions:
  - an emulator or a test device whose system language is English (the expected texts come from
    app/src/{main,app}/res/values/strings.xml);
  - the AutoJs6 build to check is installed, or passed with --apk (installed with install -r);
  - the working directory /sdcard/Scripts holds nothing of value: it is removed by the check, which refuses to run
    while it exists unless --wipe-working-dir is given.

Steps (each prints PASS / FAIL with the key values only):
  1. clear the app data and take storage access back (appops MANAGE_EXTERNAL_STORAGE default on API 30+, pm revoke
     READ / WRITE_EXTERNAL_STORAGE on API 29 and below), remove /sdcard/Scripts; on API 33+ POST_NOTIFICATIONS is
     granted with pm grant, so the system notification prompt does not cover the Files page;
  2. launch AutoJs6 and read the Files page with a read-only uiautomator dump: the panel says "All files access is
     required to create and browse /storage/emulated/0/Scripts" (API 29 and below: "Storage permission is required
     ...") with the "Grant permission" button, and the directory was not created;
  3. grant the access by command (appops MANAGE_EXTERNAL_STORAGE allow, or pm grant on API 29 and below), then press
     HOME and bring AutoJs6 back, which is what returning from the system page does (the window regains focus);
  4. /sdcard/Scripts exists, the panel is gone and the file list is shown;
  5. remove /sdcard/Scripts again, force-stop and relaunch with the access kept: the directory is recreated without
     the panel showing.

--tap-grant walks step 3 the way a user does (P5.1): it taps the panel's own "Grant permission" button, expects the
system page of the access (Settings) in front, grants the access by command while that page shows (its switch is not
tapped), and presses Back to return to AutoJs6. --shots DIR saves <prefix>-panel.png (step 2), <prefix>-system-page.png
(with --tap-grant) and <prefix>-after.png (step 4).

Without --tap-grant nothing on the screen is tapped; no system dialog is answered in either way; the dump and screenshot
files on the device are removed afterwards. Exit code 0 when every step passes.
"""

import argparse
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ElementTree

REPO = pathlib.Path(__file__).resolve().parents[2]
STRINGS = REPO / "app" / "src" / "main" / "res" / "values" / "strings.xml"
APP_STRINGS = REPO / "app" / "src" / "app" / "res" / "values" / "strings.xml"
DUMP = "/data/local/tmp/explorer_fresh_install_dump.xml"
LEGACY_PERMISSIONS = ("android.permission.READ_EXTERNAL_STORAGE", "android.permission.WRITE_EXTERNAL_STORAGE")

results = []


def adb(serial, *args, timeout=60):
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8",
                          errors="replace", timeout=timeout)


def shell(serial, command, timeout=60):
    return adb(serial, "shell", command, timeout=timeout).stdout.strip()


def report(name, passed, detail=""):
    results.append(passed)
    print(f"{'PASS' if passed else 'FAIL'} {name}" + (f" ({detail})" if detail else ""), flush=True)
    return passed


def string_resource(name):
    text = "".join(path.read_text(encoding="utf-8") for path in (STRINGS, APP_STRINGS) if path.is_file())
    match = re.search(r'<string name="' + re.escape(name) + r'"[^>]*>(.*?)</string>', text, re.S)
    if not match:
        raise SystemExit(f"string {name} not found in {STRINGS}")
    return match.group(1).replace(chr(92) + "'", "'").replace(chr(92) + '"', '"')


def dump_nodes(serial):
    """A read-only dump of the window; returns (texts, resource ids) of the visible nodes."""
    shell(serial, f"uiautomator dump {DUMP}", timeout=60)
    xml = adb(serial, "exec-out", "cat", DUMP).stdout
    shell(serial, f"rm -f {DUMP}")
    try:
        root = ElementTree.fromstring(xml[xml.find("<"):]) if "<" in xml else None
    except ElementTree.ParseError:
        root = None
    if root is None:
        return [], set()
    # The panel keeps the path on one line with WORD JOINER (U+2060) after each slash.
    texts = [node.get("text", "").replace(chr(0x2060), "") for node in root.iter("node") if node.get("text")]
    ids = {node.get("resource-id", "") for node in root.iter("node")}
    return texts, ids


VIEW_LINE = re.compile(r"\{[0-9a-f]+ ([VIG])\S* \S+ (-?\d+),(-?\d+)-(-?\d+),(-?\d+) #[0-9a-f]+ (?:app|[\w.]+):id/(\w+)\}")


def view_states(serial):
    """Visibility of the resumed activity's views from `dumpsys activity top` (read only, no idle wait, unlike
    uiautomator, which gives up while the welcome snackbar animates): id -> list of (visible, has size)."""
    states = {}
    for match in VIEW_LINE.finditer(shell(serial, "dumpsys activity top", timeout=60)):
        flag, left, top, right, bottom, name = match.groups()
        states.setdefault(name, []).append((flag == "V", int(right) > int(left) and int(bottom) > int(top)))
    return states


def list_shown_without_panel(states):
    listed = any(visible and sized for visible, sized in states.get("explorer_item_list", []))
    panel = any(visible for visible, _ in states.get("explorer_access_error", []))
    return listed and not panel


def wait_for_views(serial, predicate, timeout):
    deadline = time.monotonic() + timeout
    states = {}
    while time.monotonic() < deadline:
        states = view_states(serial)
        if predicate(states):
            return True, states
        time.sleep(2)
    return False, states


def describe(states):
    return ", ".join(f"{name}={'V' if any(v for v, _ in values) else 'G'}" for name, values in sorted(states.items())
                     if name in ("explorer_item_list", "explorer_access_error")) or "no explorer views"


def wait_for(serial, predicate, timeout):
    deadline = time.monotonic() + timeout
    texts, ids = [], set()
    while time.monotonic() < deadline:
        texts, ids = dump_nodes(serial)
        if predicate(texts, ids):
            return True, texts, ids
        time.sleep(2)
    return False, texts, ids


def directory_exists(serial, path):
    return shell(serial, f"[ -d '{path}' ] && echo yes || echo no") == "yes"


def launcher_component(serial, package):
    """The home screen entry of AutoJs6; debug builds also have a LeakCanary launcher entry, which is skipped."""
    out = shell(serial, f"cmd package query-activities --brief -a android.intent.action.MAIN "
                        f"-c android.intent.category.LAUNCHER {package}")
    components = [line.strip() for line in out.splitlines() if line.strip().startswith(package + "/")]
    preferred = [c for c in components if "leakcanary" not in c]
    return (preferred or components or [None])[0]


def launch(serial, package):
    component = launcher_component(serial, package)
    if component is None:
        raise SystemExit(f"no launcher activity of {package}")
    # Like a tap on the home screen icon: starts AutoJs6 or brings its task back to the front.
    shell(serial, f"am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -f 0x10200000 -n {component}")


def node_center(serial, text):
    """Center of the first node whose text equals [text] (ignoring case), from a read-only dump; None when absent."""
    shell(serial, f"uiautomator dump {DUMP}", timeout=60)
    xml = adb(serial, "exec-out", "cat", DUMP).stdout
    shell(serial, f"rm -f {DUMP}")
    try:
        nodes = ElementTree.fromstring(xml[xml.find("<"):]).iter("node") if "<" in xml else []
    except ElementTree.ParseError:
        nodes = []
    for node in nodes:
        if node.get("text", "").lower() == text.lower():
            left, top, right, bottom = map(int, re.findall(r"-?\d+", node.get("bounds", "[0,0][0,0]")))
            return (left + right) // 2, (top + bottom) // 2
    return None


def focused_window(serial):
    match = re.search(r"mCurrentFocus=Window\{\S+ \S+ (\S+)\}", shell(serial, "dumpsys window | grep mCurrentFocus"))
    return match.group(1) if match else ""


def screenshot(serial, folder, name):
    if not folder:
        return
    shot = "/data/local/tmp/explorer_fresh_install_shot.png"
    shell(serial, f"screencap -p {shot}")
    data = subprocess.run(["adb", "-s", serial, "exec-out", "cat", shot], capture_output=True, timeout=60).stdout
    shell(serial, f"rm -f {shot}")
    path = pathlib.Path(folder) / name
    path.write_bytes(data)
    print(f"     screenshot {path.name} ({len(data) // 1024} KiB)", flush=True)


def set_access(serial, package, api, allowed):
    if api >= 30:
        shell(serial, f"appops set {package} MANAGE_EXTERNAL_STORAGE {'allow' if allowed else 'default'}")
        return shell(serial, f"appops get {package} MANAGE_EXTERNAL_STORAGE").split(";")[0]
    for permission in LEGACY_PERMISSIONS:
        shell(serial, f"pm {'grant' if allowed else 'revoke'} {package} {permission}")
    granted = shell(serial, f"dumpsys package {package} | grep -c 'EXTERNAL_STORAGE: granted=true'")
    return f"legacy granted={granted}"


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("serial")
    parser.add_argument("--apk", help="install this APK first (install -r)")
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--wipe-working-dir", action="store_true", help="allow removing an existing /sdcard/Scripts")
    parser.add_argument("--timeout", type=int, default=40, help="seconds to wait for each screen state")
    parser.add_argument("--tap-grant", action="store_true", help="tap the panel's \"Grant permission\" and come back with Back")
    parser.add_argument("--shots", help="save screenshots of the panel, the system page and the list to this folder")
    parser.add_argument("--prefix", default="fresh-install")
    args = parser.parse_args()
    serial, package = args.serial, args.package
    if args.shots:
        pathlib.Path(args.shots).mkdir(parents=True, exist_ok=True)

    api = int(shell(serial, "getprop ro.build.version.sdk") or 0)
    storage = shell(serial, "echo $EXTERNAL_STORAGE") or "/sdcard"
    storage = shell(serial, f"realpath {storage}") or storage
    if storage == "/sdcard" or storage.startswith("/storage/self"):
        storage = "/storage/emulated/0"
    scripts = f"{storage}/Scripts"
    print(f"device {serial} api={api} storage={storage}")

    if args.apk:
        installed = adb(serial, "install", "-r", args.apk, timeout=300)
        report("install", installed.returncode == 0, installed.stdout.strip().splitlines()[-1] if installed.stdout else "")
    if directory_exists(serial, scripts) and not args.wipe_working_dir:
        report("precondition", False, f"{scripts} exists; pass --wipe-working-dir to allow removing it")
        return 1

    # 1. Fresh state.
    shell(serial, f"am force-stop {package}")
    cleared = shell(serial, f"pm clear {package}")
    access = set_access(serial, package, api, allowed=False)
    if api >= 33:
        # The system notification prompt would cover the Files page; it is unrelated to this check.
        # zh-CN: 系统的通知授权对话框会挡住文件页, 与本检查无关, 预先授予.
        shell(serial, f"pm grant {package} android.permission.POST_NOTIFICATIONS")
    shell(serial, f"rm -rf '{scripts}'")
    report("fresh state", cleared == "Success" and not directory_exists(serial, scripts), f"pm clear={cleared}; {access}")

    # 2. Permission panel.
    message_name = "text_explorer_access_permission_required" if api >= 30 else "text_explorer_access_permission_required_legacy"
    expected_message = string_resource(message_name).replace("%1$s", scripts)
    expected_button = string_resource("text_explorer_access_grant")
    launch(serial, package)
    shown, texts, ids = wait_for(serial, lambda t, _: expected_message in t, args.timeout)
    report("permission panel text", shown, expected_message if shown else "visible: " + " | ".join(t for t in texts if "Scripts" in t or "access" in t.lower())[:300])
    report("grant button", any(t.lower() == expected_button.lower() for t in texts), expected_button)
    report("not created without access", not directory_exists(serial, scripts), scripts)
    screenshot(serial, args.shots, f"{args.prefix}-panel.png")

    # 3. Grant and come back.
    if args.tap_grant:
        center = node_center(serial, expected_button)
        if center is not None:
            shell(serial, f"input tap {center[0]} {center[1]}")
        deadline = time.monotonic() + args.timeout
        window = ""
        while time.monotonic() < deadline:
            window = focused_window(serial)
            if window and not window.startswith(package):
                break
            time.sleep(1)
        report("grant button opens the system page", center is not None and window != "" and not window.startswith(package),
               window or "no focused window")
        time.sleep(2)
        screenshot(serial, args.shots, f"{args.prefix}-system-page.png")
        access = set_access(serial, package, api, allowed=True)
        shell(serial, "input keyevent KEYCODE_BACK")
        time.sleep(2)
        if not focused_window(serial).startswith(package):
            # A second page (for example the app list of the access on some systems) needs one more Back.
            shell(serial, "input keyevent KEYCODE_BACK")
            time.sleep(2)
    else:
        access = set_access(serial, package, api, allowed=True)
        shell(serial, "input keyevent KEYCODE_HOME")
        time.sleep(2)
        launch(serial, package)
    report("access granted", ("allow" in access) if api >= 30 else access.endswith("=2"), access)

    # 4. Created and listed.
    listed, states = wait_for_views(serial, list_shown_without_panel, args.timeout)
    report("created after grant", directory_exists(serial, scripts), scripts)
    report("list shown, panel gone", listed, describe(states))
    if listed:
        time.sleep(2)
    screenshot(serial, args.shots, f"{args.prefix}-after.png")

    # 5. Recreated silently with the access kept: the panel must not show up while the directory is missing.
    shell(serial, f"rm -rf '{scripts}'")
    shell(serial, f"am force-stop {package}")
    removed = not directory_exists(serial, scripts)
    launch(serial, package)
    panel_seen = False
    deadline = time.monotonic() + args.timeout
    relisted, states = False, {}
    while time.monotonic() < deadline:
        states = view_states(serial)
        panel_seen = panel_seen or any(visible for visible, _ in states.get("explorer_access_error", []))
        if list_shown_without_panel(states) and directory_exists(serial, scripts):
            relisted = True
            break
        time.sleep(1)
    report("recreated on relaunch", removed and directory_exists(serial, scripts), scripts)
    report("no panel on relaunch", relisted and not panel_seen, describe(states))

    shell(serial, f"rm -f {DUMP}")
    passed = sum(results)
    print(f"summary: {passed} / {len(results)} PASS (api={api})")
    return 0 if all(results) else 1


if __name__ == "__main__":
    sys.exit(main())
