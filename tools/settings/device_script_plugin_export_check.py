"""Device check of the plugin categories of settings.categories / settings.export (docs/settings/ROADMAP.md P17.2, T28).

Usage: py -3.12 -I tools/settings/device_script_plugin_export_check.py -s SERIAL --plugin PACKAGE --out DIR [--wait SECONDS]

device/script_plugin_export_check.js, run inside AutoJs6 as a script, lists the categories (the plugin items after the
host ones, sorted, of the shape of T28) and exports twice: without categories (no plugin, Q58), and with "appearance",
the plugin PACKAGE (a plugin that takes part in the settings transfer protocol and is enabled in the plugin center),
every plugin listed as sensitive or unavailable and a package that is not installed (all skipped with their reasons).
Both archives are pulled to DIR and checked with archive_inspect.py: no problems, no plugin in the default one, and in
the other exactly PACKAGE, plain (not sealed), with the entries settings.categories reported. Every file the check
wrote on the device is removed afterwards. Nothing has to be confirmed on the device. Output is one line per check,
ids, package names, counts and reasons only (R6); the exit status is 1 when a check fails.
"""
import argparse
import json
import pathlib
import sys

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

import archive_inspect  # noqa: E402
import device_store_check as base  # noqa: E402

REMOTE_DIR = "/sdcard/Download/aj6-script-plugin-export-check"


def inspect(local, expected_plugins):
    inspector = archive_inspect.Inspector()
    result = inspector.inspect(local)
    for problem in inspector.problems:
        print(f"FAIL {local.name}: {problem}")
    print(f"{'FAIL' if inspector.problems else 'PASS'} {local.name} structure ({len(inspector.problems)} problems)")
    failed = len(inspector.problems) + (result is None)
    # (package name, entries listed, sensitive, slot kinds or None for a plain file)
    found = [(name, entries, bool(sensitive), slots is not None) for name, entries, sensitive, slots in inspector.plugins]
    same = found == expected_plugins
    shown = ",".join(f"{name}={entries}{':sealed' if sealed else ''}" for name, entries, _, sealed in found) or "-"
    print(f"{'PASS' if same else 'FAIL'} {local.name} plugins ({shown})")
    return failed + (not same)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--plugin", required=True, help="package name of a plugin that takes part in the protocol")
    parser.add_argument("--out", type=pathlib.Path, required=True)
    parser.add_argument("--wait", type=int, default=120)
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    serial = args.serial

    print(f"device {serial}: {base.adb(serial, 'shell', 'getprop', 'ro.product.model').stdout.strip()}, host versionCode {base.host_version(serial)}")
    base.adb(serial, "shell", "rm", "-rf", REMOTE_DIR)
    base.adb(serial, "shell", "mkdir", "-p", REMOTE_DIR)
    explicit = f"{REMOTE_DIR}/plugin.zip"
    defaults = f"{REMOTE_DIR}/defaults.zip"
    prelude = f"var AJ6_PATH = {json.dumps(explicit)}; var AJ6_DEFAULTS = {json.dumps(defaults)}; var AJ6_PLUGIN = {json.dumps(args.plugin)};"
    script = (HERE / "device" / "script_plugin_export_check.js").read_text(encoding="utf-8")
    lines = base.run_script(serial, prelude + chr(10) + script, args.wait)

    failed = 0
    info = {}
    for line in lines:
        kind, _, rest = line.partition(" ")
        if kind in ("PASS", "FAIL"):
            print(f"{kind} {rest}")
            failed += kind == "FAIL"
        elif kind == "INFO":
            name, _, value = rest.partition(" ")
            info[name] = value
            print(f"INFO {name} {value}")
    if "done" not in lines:
        print("FAIL the script did not finish (see logcat GlobalConsole)")
        failed += 1

    entries = int(info.get("target-entries", "-1"))
    for name, remote, expected in (("defaults", defaults, []), ("plugin", explicit, [(args.plugin, entries, False, False)])):
        local = args.out / f"{serial}-{name}.zip"
        if base.adb(serial, "pull", remote, str(local)).returncode != 0:
            print(f"FAIL cannot pull the {name} archive")
            failed += 1
            continue
        failed += inspect(local, expected)

    base.adb(serial, "shell", "rm", "-rf", REMOTE_DIR)
    left = base.adb(serial, "shell", "ls", REMOTE_DIR).returncode == 0
    print(f"{'FAIL' if left else 'PASS'} cleanup ({int(left)} paths left)")
    failed += left
    print(f"script plugin export: {'FAIL' if failed else 'PASS'} ({failed} failed)")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
