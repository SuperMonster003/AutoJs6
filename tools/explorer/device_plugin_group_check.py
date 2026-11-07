"""Device check of plugin first-level menus given as cases (docs/explorer/ROADMAP.md P8.1 / P8.2, D21, T24).

    py -3.12 -I tools/explorer/device_plugin_group_check.py SERIAL [--package org.autojs.autojs6] [--values values-zh]
        --case "APK Inspector|检查 Android 软件包|p8.apk" [--case ...] [--autojs4 [--autojs4-run]] [--shots DIR]
        [--prefix p8a-tablet]

Each --case is "<first-level menu name>|<action label>|<row>": the row is a file name created in <working
directory>/p8acheck (an empty file of that name) or, when it ends with "/", a directory. The check opens the row's menu
and expects the plugin's first-level menu (before "More", the action itself not at the first level), opens it and
expects the action in the submenu (screenshot <prefix>-<slug of the menu name>.png). --autojs4 also checks the
AutoJs4 Runtime group (the T24 shim of the host with AutoJs4 Runtime 1.0.1, or the plugin's own catalog items from 1.1.0
on, P8.2): "AutoJs4" once in the menu of p8acheck/f01.js with exactly the two items "Run with AutoJs4" and "Run with
AutoJs4 and compare" (<prefix>-autojs4.png); both sources show the same names, so one group of two items also shows that
the items are not shown twice. --autojs4-run then runs both items on f01.js (console.log("p8c-autojs4 " + (1 + 2))):
"Run with AutoJs4" must print "p8c-autojs4 3" to the console (logcat tag GlobalConsole), "Run with AutoJs4 and compare"
must open the comparison page with identical output (<prefix>-autojs4-compare.png).

tools/explorer/device_plugin_menu_check.py (explorer-p8b) covers the six Three plugins with sample files of real
formats; this check only needs the extension of a row, so it takes the expected names and labels as arguments.

Preconditions: a debug build of the host with P7 (run-as reads the working directory), all files access granted, the
plugins installed and enabled, no system dialog pending, and --values naming the res/values directory of the language
the app shows (values-zh for a Simplified Chinese device).

Only the app's own views are tapped (located with read-only uiautomator dumps); no system dialog is answered. Removed
at the end: p8acheck (the dump and screenshot files are deleted after each read). Each step prints PASS / FAIL with the
key values only; exit code 0 when every step passes.
"""

import argparse
import pathlib
import re
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import device_menu_check as menu  # noqa: E402
import device_path_menu_check as base  # noqa: E402
import device_wide_layout_check as wide  # noqa: E402

CHECK_DIR = "p8acheck"


def slug(name):
    return re.sub(r"[^a-z0-9]+", "-", name.lower()).strip("-")


def to_check_dir(serial, package):
    base.shell(serial, f"am force-stop {package}")
    base.launch(serial, package)
    time.sleep(4)
    nodes = wide.open_panel(serial)
    home = base.find(nodes, rid="explorer_menu_home")
    if home:
        base.tap(serial, home)
    else:
        base.close_panel(serial)
    return base.enter(serial, CHECK_DIR)


AUTOJS4_SCRIPT = 'console.log("p8c-autojs4 " + (1 + 2));'
AUTOJS4_OUTPUT = "p8c-autojs4 3"


def console_has(serial, text, timeout):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if text in base.shell(serial, "logcat -d -s GlobalConsole:D"):
            return True
        time.sleep(1)
    return False


def run_autojs4(serial, shots, prefix, expected, t):
    """Runs both AutoJs4 items on f01.js; true when the run prints the expected line and the comparison is identical."""
    base.shell(serial, "logcat -c")
    menu.open_row_menu(serial, "f01.js")
    menu.open_entry(serial, "AutoJs4", expected[0])
    tapped = menu.tap_entry(serial, expected[0])
    ran = tapped and console_has(serial, AUTOJS4_OUTPUT, 40)
    base.report(f"f01.js: \"{expected[0]}\" prints \"{AUTOJS4_OUTPUT}\"", ran, f"tapped {tapped}")
    menu.close_menus(serial)

    menu.open_row_menu(serial, "f01.js")
    menu.open_entry(serial, "AutoJs4", expected[1])
    tapped = menu.tap_entry(serial, expected[1])
    identical = t("text_autojs4_comparison_identical")
    # The summary line and the durations share one TextView. zh-CN: 结论行与耗时在同一个 TextView 中.
    node = base.wait_node(serial, timeout=120, text=identical, contains=True) if tapped else None
    time.sleep(0.5)
    base.screenshot(serial, shots, f"{prefix}-autojs4-compare.png")
    compared = node is not None
    base.report(f"f01.js: \"{expected[1]}\" shows \"{identical}\"", compared, f"tapped {tapped}")
    if compared:
        base.key(serial, "KEYCODE_BACK")
    return ran and compared


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("serial")
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--values", default="values")
    parser.add_argument("--case", action="append", default=[])
    parser.add_argument("--autojs4", action="store_true")
    parser.add_argument("--autojs4-run", action="store_true")
    parser.add_argument("--shots")
    parser.add_argument("--prefix", default="p8a")
    args = parser.parse_args()
    args.autojs4 = args.autojs4 or args.autojs4_run
    serial, package, shots, prefix = args.serial, args.package, args.shots, args.prefix
    t = lambda name: wide.text(args.values, name)  # noqa: E731
    cases = [tuple(c.split("|")) for c in args.case]
    if shots:
        pathlib.Path(shots).mkdir(parents=True, exist_ok=True)

    root = wide.working_directory(serial, package)
    check_dir = f"{root}/{CHECK_DIR}"
    rows = sorted({row for _, _, row in cases} | ({"f01.js"} if args.autojs4 else set()))
    directories = [r.rstrip("/") for r in rows if r.endswith("/")]
    files = [r for r in rows if not r.endswith("/")]
    command = f"mkdir -p '{check_dir}'" + "".join(f" '{check_dir}/{d}'" for d in directories)
    command += f" && cd '{check_dir}'" + "".join(f" && touch '{f}'" for f in files)
    if args.autojs4_run:
        command += f" && echo '{AUTOJS4_SCRIPT}' > f01.js"
    base.shell(serial, command)
    print(f"     working directory {root}, rows {', '.join(rows)}")
    more = t("text_explorer_menu_more")
    failures = 0
    try:
        opened = base.report(f"setup: open {CHECK_DIR}", to_check_dir(serial, package), check_dir)
        failures += not opened
        for name, label, row in cases:
            items = menu.open_row_menu(serial, row.rstrip("/"))
            # The action itself is not at the first level; when its label equals the menu name (HTML Previewer in
            # English) the name appears there once, as the group.
            first_ok = items.count(name) == 1 and (label == name or label not in items) and items[-1] == more \
                and items.index(name) < items.index(more)
            base.report(f"{row} menu: first-level \"{name}\" before More", first_ok,
                        f"{len(items)} entries: " + " | ".join(items))
            sub = menu.open_entry(serial, name, label)
            time.sleep(0.5)
            base.screenshot(serial, shots, f"{prefix}-{slug(name)}.png")
            sub_ok = label in sub
            base.report(f"{row} menu: \"{name}\" lists \"{label}\"", sub_ok, " | ".join(sub))
            failures += (not first_ok) + (not sub_ok)
            menu.close_menus(serial)
        if args.autojs4:
            expected = [t("text_run_with_autojs4"), t("text_compare_with_autojs4")]
            items = menu.open_row_menu(serial, "f01.js")
            first_ok = items.count("AutoJs4") == 1 and not any(i in items for i in expected)
            base.report("f01.js menu: first-level \"AutoJs4\" once", first_ok, f"{len(items)} entries")
            sub = menu.open_entry(serial, "AutoJs4", expected[0])
            time.sleep(0.5)
            base.screenshot(serial, shots, f"{prefix}-autojs4.png")
            sub_ok = sub == expected
            base.report("f01.js menu: \"AutoJs4\" lists the two items", sub_ok, " | ".join(sub))
            failures += (not first_ok) + (not sub_ok)
            menu.close_menus(serial)
        if args.autojs4_run:
            failures += not run_autojs4(serial, shots, prefix, expected, t)
    finally:
        # The dump and screenshot helpers delete their device files after each read.
        base.shell(serial, f"rm -rf '{check_dir}'")
    print(f"RESULT {'PASS' if failures == 0 else 'FAIL'} ({failures} failed)")
    return 0 if failures == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
