"""Device checks of the export of a companion pack (docs/companion/ROADMAP.md P2.1 / P2.2 / P2.3 / P2.5).

Usage: py -3.12 -I tools/companion/device_export_check.py -s SERIAL [CHECK ...] [--install APK] [--real-folder PATH]
       [--keep DIR] [--wait SECONDS]

CHECK is any of (default: all four)
  plugins      P2.1: the plugins the export offers (CompanionExportSources.installedPlugins) against the device:
               every installed package under the official prefix is offered or left out with a reason, and for each
               offered plugin the versionCode of dumpsys, the number of paths of "pm path" (split or not) and the size
               of base.apk agree; at least 3 plugins are offered.
  permissions  P2.2: the 13 rows of the permission wizard as the export reads them agree with the helpers of the drawer
               switches, and where adb can tell (runtime permissions, app ops, device idle allowlist, notification
               listeners, accessibility services) with the system as well.
  files        P2.3: a project folder made in the working directory (with dot entries) resolves to its count and bytes;
               with --real-folder (a path relative to the working directory) that folder is resolved too and compared
               with "find" on the device (dot entries left out).
  export       P2.5: a pack of 3 embedded plugins + 1 manifest-only + a settings archive (the non-sensitive
               categories) + the permission profile + the project folder is written by CompanionPackExporter into
               /sdcard/Download/aj6-companion-check, pulled and checked with pack_inspect.py; a write cancelled midway
               and one refused for space leave no document, and the cache of the export is empty afterwards.

The host is brought to the front, the script device/export_check.js is pushed next to the pack, started through
RunIntentActivity and removed afterwards with the pack (--keep DIR keeps a copy of the pack). Nothing is tapped and no
setting is changed. Output is one line per check (PASS / FAIL and numbers, never a setting value, R4); the exit status
is 1 when a check fails.
"""
import argparse
import pathlib
import re
import subprocess
import sys
import time

HERE = pathlib.Path(__file__).resolve().parent
PACKAGE = "org.autojs.autojs6"
RUN_ACTIVITY = "org.autojs.autojs.external.open.RunIntentActivity"
DEVICE_DIR = "/sdcard/Download/aj6-companion-check"
MARK = "AJ6CMP"
RESULT_FILE = "aj6cmp-result.txt"
OFFICIAL_PREFIX = "io.github.supermonster003.autojs6.plugin."
CHECKS = ("plugins", "permissions", "files", "export")


def adb(serial, *args, check=False):
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8",
                          errors="replace", check=check)


def shell(serial, command):
    return adb(serial, "shell", command).stdout


def marked_lines(serial, epoch):
    out = adb(serial, "logcat", "-d", "-v", "epoch", "-T", f"{epoch}.000", "-s", "GlobalConsole").stdout
    return [line[line.find(MARK + " ") + len(MARK) + 1:].rstrip() for line in out.splitlines() if MARK + " " in line]


def run_script(serial, text, wait, keep_dir=False):
    local = HERE / "__pycache__" / f"aj6_companion_check-{re.sub(r'[^A-Za-z0-9._-]', '_', serial)}.js"
    local.parent.mkdir(exist_ok=True)
    local.write_text(text, encoding="utf-8")
    remote = f"{DEVICE_DIR}/aj6_companion_check.js"
    adb(serial, "shell", "mkdir", "-p", DEVICE_DIR, check=True)
    adb(serial, "push", str(local), remote, check=True)
    local.unlink()
    epoch = adb(serial, "shell", "date", "+%s", check=True).stdout.strip()
    # Scripts started while the host is in the background may be frozen or throttled (API 35, MIUI).
    adb(serial, "shell", "monkey", "-p", PACKAGE, "-c", "android.intent.category.LAUNCHER", "1")
    time.sleep(2)
    adb(serial, "shell", "am", "start", "-n", f"{PACKAGE}/{RUN_ACTIVITY}", "-e", "path", remote, check=True)
    deadline = time.time() + wait
    lines = []
    while time.time() < deadline:
        time.sleep(1)
        result = shell(serial, f"cat {DEVICE_DIR}/{RESULT_FILE} 2>/dev/null").splitlines()
        if "done" in result:
            lines = result
            break
        lines = marked_lines(serial, epoch)
        if "done" in lines:
            break
    adb(serial, "shell", "rm", "-f", remote, f"{DEVICE_DIR}/{RESULT_FILE}")
    if not keep_dir:
        adb(serial, "shell", "rm", "-rf", DEVICE_DIR)
    return lines


def host_facts(serial):
    out = shell(serial, f"dumpsys package {PACKAGE}")
    code = re.search(r"versionCode=(\d+)", out)
    updated = re.search(r"lastUpdateTime=([0-9 :-]+)", out)
    return (code.group(1) if code else "?"), (updated.group(1).strip() if updated else "?")


class Report:
    def __init__(self, serial):
        self.serial = serial
        self.failed = 0

    def line(self, ok, name, detail=""):
        print(f"{'PASS' if ok else 'FAIL'} {self.serial} {name}{' ' + detail if detail else ''}")
        self.failed += not ok

    def script_lines(self, lines):
        for line in lines:
            kind, _, rest = line.partition(" ")
            if kind in ("PASS", "FAIL"):
                self.line(kind == "PASS", rest)
        if "done" not in lines:
            self.line(False, "script-finished", "(see logcat GlobalConsole)")


def check_plugins(report, lines):
    serial = report.serial
    offered = {}
    excluded = {}
    for line in lines:
        parts = line.split()
        if parts[:1] == ["PLUGIN"]:
            offered[parts[1]] = {"versionCode": parts[2], "splits": int(parts[3]), "size": int(parts[4]), "block": parts[5],
                                 "mode": parts[6], "path": parts[9]}
        elif parts[:1] == ["EXCLUDED"]:
            excluded[parts[1]] = parts[2]
    installed = {line[len("package:"):].strip() for line in shell(serial, "pm list packages").splitlines() if line.startswith("package:")}
    official = sorted(p for p in installed if p.startswith(OFFICIAL_PREFIX))
    report.line(len(offered) >= 3, "plugins-offered", f"{len(offered)} offered ({sum(v['mode'] == 'embed' for v in offered.values())} embeddable), "
                f"{len(excluded)} left out, {len(official)} installed under the official prefix")
    missing = [p for p in official if p not in offered and p not in excluded]
    report.line(not missing, "plugins-official-prefix-covered", f"{len(missing)} neither offered nor left out {missing[:3]}")
    unknown = [p for p in offered if p not in installed]
    report.line(not unknown, "plugins-offered-are-installed", f"{len(unknown)} not in pm list {unknown[:3]}")
    differ = []
    for name, facts in sorted(offered.items()):
        dump = shell(serial, f"dumpsys package {name}")
        code = re.search(r"versionCode=(\d+)", dump)
        paths = [line[len("package:"):].strip() for line in shell(serial, f"pm path {name}").splitlines() if line.startswith("package:")]
        base = next((p for p in paths if p.endswith("/base.apk")), paths[0] if paths else "")
        size = shell(serial, f"stat -c %s {base}").strip() if base else ""
        problems = []
        if not code or code.group(1) != facts["versionCode"]:
            problems.append(f"versionCode {facts['versionCode']} != {code.group(1) if code else '?'}")
        if (len(paths) > 1) != (facts["splits"] > 0):
            problems.append(f"{facts['splits']} splits but {len(paths)} paths")
        if facts["splits"] > 0 and facts["mode"] != "manifest":
            problems.append("split but embeddable")
        if size.isdigit() and int(size) != facts["size"] and facts["block"] != "UNREADABLE":
            problems.append(f"size {facts['size']} != {size}")
        if base and facts["path"] != base:
            problems.append("path differs")
        if problems:
            differ.append(f"{name}: {', '.join(problems)}")
    report.line(not differ, "plugins-facts-match-device", f"{len(offered) - len(differ)} of {len(offered)} agree" + (f"; {differ[0]}" if differ else ""))
    for name, reason in sorted(excluded.items()):
        print(f"INFO {serial} left out {name} {reason}")


APPOPS = {
    "display_over_other_apps": ("SYSTEM_ALERT_WINDOW", "android.permission.SYSTEM_ALERT_WINDOW"),
    "all_files_access": ("MANAGE_EXTERNAL_STORAGE", "android.permission.MANAGE_EXTERNAL_STORAGE"),
    "usage_stats": ("GET_USAGE_STATS", "android.permission.PACKAGE_USAGE_STATS"),
    "write_system_settings": ("WRITE_SETTINGS", "android.permission.WRITE_SETTINGS"),
}
RUNTIME = {
    "post_notifications": "android.permission.POST_NOTIFICATIONS",
    "write_secure_settings": "android.permission.WRITE_SECURE_SETTINGS",
}


def system_view(serial):
    """What adb tells of the rows it can see: id -> True / False (None: cannot tell)."""
    dump = shell(serial, f"dumpsys package {PACKAGE}")
    sdk = int(shell(serial, "getprop ro.build.version.sdk").strip() or 0)

    def granted(permission):
        match = re.search(re.escape(permission) + r": granted=(true|false)", dump)
        return None if not match else match.group(1) == "true"

    view = {}
    for row, permission in RUNTIME.items():
        view[row] = granted(permission)
    if sdk < 33:
        view["post_notifications"] = None  # granted at install before Android 13, NotificationManager decides
    for row, (op, permission) in APPOPS.items():
        mode = re.search(r":\s*(allow|ignore|deny|default|foreground|errored)", shell(serial, f"appops get {PACKAGE} {op}"))
        mode = mode.group(1) if mode else None
        # With the default mode the system falls back to the permission grant; of the helpers of the drawer the overlay
        # one (Settings.canDrawOverlays) and, since Q20, the usage stats one (AppOps.isUsageStatsPermissionGranted)
        # follow that, the others read the mode alone (AppOps.kt), so a default mode is left out of the comparison for
        # them.
        if mode == "default":
            view[row] = granted(permission) if row in ("display_over_other_apps", "usage_stats") else None
        else:
            view[row] = True if mode == "allow" else False if mode in ("ignore", "deny", "errored") else None
    if sdk < 30:
        view["all_files_access"] = None
    view["ignore_battery_optimizations"] = PACKAGE in shell(serial, "dumpsys deviceidle whitelist")
    view["notification_access"] = PACKAGE in shell(serial, "settings get secure enabled_notification_listeners")
    view["accessibility"] = PACKAGE in shell(serial, "settings get secure enabled_accessibility_services")
    return view


def check_permissions(report, lines):
    rows = {}
    visible = set()
    a11y = {}
    for line in lines:
        parts = line.split()
        if parts[:1] == ["PERM"]:
            rows[parts[1]] = parts[3] == "granted"
            if parts[2] == "visible":
                visible.add(parts[1])
        elif parts[:1] == ["A11Y"]:
            a11y = dict(p.split("=") for p in parts[1:])
    view = system_view(report.serial)
    compared = [(row, granted, view.get(row)) for row, granted in rows.items() if view.get(row) is not None]
    differ = [f"{row} {granted}/{system}" for row, granted, system in compared if granted != system]
    report.line(not differ and len(compared) >= 3, "permission-rows-match-system",
                f"{len(compared) - len(differ)} of {len(compared)} rows adb can tell agree ({', '.join(row for row, _, _ in compared)})"
                + (f"; differ {differ}" if differ else ""))
    granted_ids = [row for row, granted in rows.items() if granted and row in visible]
    print(f"INFO {report.serial} granted rows shown on this device (ticked at first): {', '.join(granted_ids) or 'none'}")
    if a11y:
        report.line((a11y.get("enabled") == "true") == view["accessibility"], "accessibility-matches-system",
                    f"export {a11y.get('enabled')}, settings {view['accessibility']}, running {a11y.get('running')}")


def check_real_folder(report, lines, folder):
    workdir = next((line.split(" ", 1)[1] for line in lines if line.startswith("WORKDIR ")), None)
    real = next((line.split()[1:] for line in lines if line.startswith("REAL ")), None)
    if not workdir or not real:
        report.line(False, "files-real-folder", "no result")
        return
    base = f"{workdir}/{folder}"
    # Files whose relative path has no segment starting with a dot, symbolic links left out (refused by the export).
    listing = shell(report.serial, f"cd '{base}' && find . -type f -o -type l")
    sizes = shell(report.serial, f"cd '{base}' && find . -type f -exec stat -c '%s %n' {{}} +")
    files = [p[2:] for p in listing.splitlines() if p.startswith("./") and not any(s.startswith(".") for s in p[2:].split("/"))]
    total = 0
    for line in sizes.splitlines():
        size, _, name = line.partition(" ")
        if name.startswith("./") and not any(s.startswith(".") for s in name[2:].split("/")) and size.isdigit():
            total += int(size)
    count, nbytes, rejected = int(real[0]), int(real[1]), int(real[2])
    report.line(count + rejected == len(files) and (rejected > 0 or nbytes == total), "files-real-folder",
                f"{count} files {nbytes} bytes {rejected} refused, find: {len(files)} files {total} bytes")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("checks", nargs="*", metavar="CHECK", help="any of " + " ".join(CHECKS) + " (default: all)")
    parser.add_argument("--install", type=pathlib.Path, help="APK to install with adb install -r -d first")
    parser.add_argument("--real-folder", default="", help="a folder of the working directory to resolve as well (files)")
    parser.add_argument("--keep", type=pathlib.Path, help="directory to keep a copy of the exported pack in")
    parser.add_argument("--wait", type=int, default=300, help="seconds to wait for the in-app script (default 300)")
    args = parser.parse_args()
    unknown = [c for c in args.checks if c not in CHECKS]
    if unknown:
        parser.error(f"unknown check {unknown[0]}")
    checks = [c for c in CHECKS if c in (args.checks or CHECKS)]
    serial = args.serial
    if args.install:
        result = adb(serial, "install", "-r", "-d", str(args.install))
        if "Success" not in result.stdout:
            sys.exit(f"install failed: {(result.stdout + result.stderr).strip()[-300:]}")
        print(f"installed {args.install.name} on {serial}")
    code, updated = host_facts(serial)
    model = adb(serial, "shell", "getprop", "ro.product.model").stdout.strip()
    print(f"device {serial}: {model}, host versionCode {code}, lastUpdateTime {updated}")

    fixture = f"aj6-companion-check-{int(time.time())}"
    config = (f"var PHASES = {checks!r};\nvar DEVICE_DIR = {DEVICE_DIR!r};\nvar FIXTURE = {fixture!r};\n"
              f"var REAL_FOLDER = {args.real_folder!r};\n")
    script = config + (HERE / "device" / "export_check.js").read_text(encoding="utf-8")
    lines = run_script(serial, script, args.wait, keep_dir="export" in checks)
    report = Report(serial)
    report.script_lines(lines)
    if "plugins" in checks:
        check_plugins(report, lines)
    if "permissions" in checks:
        check_permissions(report, lines)
    if "files" in checks and args.real_folder:
        check_real_folder(report, lines, args.real_folder)
    if "export" in checks:
        pack = next((line.split()[1:] for line in lines if line.startswith("PACK ")), None)
        if pack:
            out_dir = args.keep or HERE / "__pycache__"
            out_dir.mkdir(parents=True, exist_ok=True)
            local = out_dir / pack[0]
            adb(serial, "pull", f"{DEVICE_DIR}/{pack[0]}", str(local), check=True)
            report.line(local.stat().st_size == int(pack[1]), "export-pulled", f"{local.stat().st_size} bytes")
            inspect = subprocess.run([sys.executable, "-I", str(HERE / "pack_inspect.py"), str(local)], capture_output=True, text=True,
                                     encoding="utf-8", errors="replace")
            last = (inspect.stdout.strip().splitlines() or ["?"])[-1]
            report.line(inspect.returncode == 0, "export-pack-inspect", last)
            for line in inspect.stdout.splitlines():
                if line.startswith(("FAIL", "WARN")):
                    print(f"INFO {serial} pack_inspect {line}")
            if not args.keep:
                local.unlink()
        leftovers = shell(serial, f"ls {DEVICE_DIR} 2>/dev/null").split()
        report.line(not [f for f in leftovers if f != (pack[0] if pack else None)], "export-no-other-documents", f"{len(leftovers)} files in the folder")
        adb(serial, "shell", "rm", "-rf", DEVICE_DIR)
        cache = shell(serial, f"run-as {PACKAGE} ls cache/companion-export 2>/dev/null").split()
        print(f"INFO {serial} cache/companion-export after the run: {len(cache)} entries (run-as works only on debug builds)")
    print(f"export check: {'FAIL' if report.failed else 'PASS'} ({report.failed} failed)")
    return 1 if report.failed else 0


if __name__ == "__main__":
    sys.exit(main())
