"""Device check of the working directory rebuild on a test device whose app data is kept (docs/explorer/ROADMAP.md P5.2,
D1 a / c, D12).

    py -3.12 -I tools/explorer/device_explorer_check.py SERIAL [--package org.autojs.autojs6] [--shots DIR]
        [--prefix p5-oneplus] [--timeout 30]

Preconditions: a debug build of AutoJs6 installed (run-as reads the working directory from the preferences), all files
access granted, the screen unlocked and no system dialog pending. The app data is not cleared.

The working directory is never deleted: it is moved aside with everything it holds (renamed to <name>.p5bak-<time> in
the same parent folder, which is instant on the same volume) and moved back at the end, so a test device keeps its
scripts. tools/explorer/device_fresh_install_check.py covers the fresh install on an emulator (data cleared).

Steps (each prints PASS / FAIL with the key values only):
  1. setup: the working directory from the preferences lies in the shared storage, all files access is allowed (appops),
     its entry count; launch AutoJs6 and go home through the path menu: the list shows;
  2. away: press Home, move the working directory aside, bring AutoJs6 back; printed only, not checked: whether the
     directory is back already (the Files page reads its directory when it refreshes or navigates, not when the app
     returns to the front);
  3. refresh: the path menu's "Refresh" reads the missing working directory, which is created again silently (D1 c): the
     directory exists, the list shows and the access panel never shows (screenshot <prefix>-refresh.png);
  4. cold start: remove the recreated directory (empty), force-stop and launch: the directory is created at start (D1 a),
     the list shows and the access panel never shows (screenshot <prefix>-cold-start.png);
  5. restore: the recreated directory removed (only while empty), the original moved back with the same entry count.

Only the app's own views are tapped (the path menu and its "Refresh"); no system dialog is answered. Exit code 0 when
every step passes.
"""

import argparse
import pathlib
import re
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import device_fresh_install_check as fresh  # noqa: E402
import device_path_menu_check as base  # noqa: E402
import device_wide_layout_check as wide  # noqa: E402


def exists(serial, path):
    return base.shell(serial, f"[ -d '{path}' ] && echo yes || echo no") == "yes"


def entry_count(serial, path):
    value = base.shell(serial, f"ls -A '{path}' | wc -l")
    return int(value) if value.isdigit() else -1


# A view line of `dumpsys activity <package>`; ColorOS adds " alpha=1.0 viewInfo = " before the closing brace.
VIEW_LINE = re.compile(r"\{[0-9a-f]+ ([VIG])\S* \S+ (-?\d+),(-?\d+)-(-?\d+),(-?\d+) #[0-9a-f]+ (?:app|[\w.]+):id/(\w+)[ }]")


def view_states(serial, package):
    """Visibility of the app's views (read only): id -> list of (visible, has size). Dumps the activities of the package
    only: `dumpsys activity top` dumps every visible task and runs into its 10 s timeout on busy tablets (ColorOS)."""
    states = {}
    for match in VIEW_LINE.finditer(base.shell(serial, f"dumpsys activity {package}", timeout=60)):
        flag, left, top, right, bottom, name = match.groups()
        states.setdefault(name, []).append((flag == "V", int(right) > int(left) and int(bottom) > int(top)))
    return states


def watch_list(serial, package, path, timeout):
    """Polls the app's views until the directory exists and the list shows without the access panel; returns (listed,
    panel seen at any time, last view states)."""
    deadline = time.monotonic() + timeout
    panel_seen, states = False, {}
    while time.monotonic() < deadline:
        states = view_states(serial, package)
        panel_seen = panel_seen or any(visible for visible, _ in states.get("explorer_access_error", []))
        if fresh.list_shown_without_panel(states) and exists(serial, path):
            return True, panel_seen, states
        time.sleep(1)
    return False, panel_seen, states


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("serial")
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--shots")
    parser.add_argument("--prefix", default="p5")
    parser.add_argument("--timeout", type=int, default=30)
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    serial, package = args.serial, args.package
    if args.shots:
        pathlib.Path(args.shots).mkdir(parents=True, exist_ok=True)

    # 1. Setup.
    root = wide.working_directory(serial, package)
    shared = root.startswith("/storage/emulated/0/") and root.count("/") >= 4
    # The uid mode, when set, decides over the package mode (for example "Uid mode: ...: allow" with a package "default").
    ops = base.shell(serial, f"appops get {package} MANAGE_EXTERNAL_STORAGE")
    uid_mode = re.search(r"Uid mode: MANAGE_EXTERNAL_STORAGE: (\w+)", ops)
    package_mode = re.search(r"^MANAGE_EXTERNAL_STORAGE: (\w+)", ops, re.M)
    uid_mode, package_mode = (uid_mode.group(1) if uid_mode else None), (package_mode.group(1) if package_mode else None)
    effective = uid_mode if uid_mode not in (None, "default") else package_mode
    access = f"{effective} (uid {uid_mode}, package {package_mode})"
    count = entry_count(serial, root) if exists(serial, root) else -1
    base.report("setup: working directory in the shared storage", shared and count >= 0, f"{root}, {count} entries")
    base.report("setup: all files access", effective == "allow", access)
    if not (shared and count >= 0 and effective == "allow"):
        print(f"{sum(base.results)} / {len(base.results)} PASS")
        return 1
    aside = f"{root}.p5bak-{time.strftime('%H%M%S')}"
    base.shell(serial, f"am force-stop {package}")
    base.launch(serial, package)
    time.sleep(4)
    nodes = wide.open_panel(serial)
    home = base.find(nodes, rid="explorer_menu_home")
    if home:
        base.tap(serial, home)
    else:
        base.close_panel(serial)
    listed, _, states = watch_list(serial, package, root, args.timeout)
    base.report("setup: list of the working directory", listed, fresh.describe(states))

    moved = False
    try:
        # 2. Away: the directory goes missing while AutoJs6 is in the background.
        base.key(serial, "KEYCODE_HOME")
        base.shell(serial, f"mv '{root}' '{aside}'")
        moved = exists(serial, aside) and not exists(serial, root)
        base.report("away: working directory moved aside", moved, aside)
        if not moved:
            return 1
        base.launch(serial, package)
        time.sleep(4)
        print(f"     back in front without a read: directory {'exists' if exists(serial, root) else 'missing'} "
              f"({fresh.describe(view_states(serial, package))})", flush=True)

        # 3. Refresh reads the missing directory.
        nodes = wide.open_panel(serial)
        refresh = base.find(nodes, rid="explorer_menu_refresh")
        if refresh:
            base.tap(serial, refresh)
        listed, panel_seen, states = watch_list(serial, package, root, args.timeout)
        base.report("refresh: recreated silently", refresh is not None and listed and not panel_seen,
                    f"{root} {'exists' if exists(serial, root) else 'missing'}, {fresh.describe(states)}"
                    + (", panel seen" if panel_seen else ""))
        base.screenshot(serial, args.shots, f"{args.prefix}-refresh.png")

        # 4. Cold start.
        base.shell(serial, f"am force-stop {package}")
        emptied = entry_count(serial, root) == 0 and base.shell(serial, f"rmdir '{root}' && echo ok") == "ok"
        base.launch(serial, package)
        listed, panel_seen, states = watch_list(serial, package, root, args.timeout)
        base.report("cold start: recreated at start", emptied and listed and not panel_seen,
                    f"{fresh.describe(states)}" + (", panel seen" if panel_seen else "")
                    + ("" if emptied else ", the recreated directory was not empty"))
        time.sleep(1)
        base.screenshot(serial, args.shots, f"{args.prefix}-cold-start.png")
    finally:
        # 5. Restore.
        if moved:
            if base.adb(serial, "get-state").stdout.decode("utf-8", "replace").strip() != "device":
                base.report("restore", False, f"device offline: move {aside} back to {root} by hand")
                return 1
            base.key(serial, "KEYCODE_HOME")
            base.shell(serial, f"am force-stop {package}")
            if exists(serial, root):
                left = entry_count(serial, root)
                if left == 0:
                    base.shell(serial, f"rmdir '{root}'")
                else:
                    base.report("restore", False, f"{root} holds {left} new entries; {aside} kept, move it back by hand")
                    return 1
            base.shell(serial, f"mv '{aside}' '{root}'")
            restored = entry_count(serial, root) if exists(serial, root) else -1
            base.report("restore: working directory moved back", restored == count and not exists(serial, aside),
                        f"{restored} entries (before: {count})")
    passed = sum(base.results)
    print(f"{passed} / {len(base.results)} PASS")
    return 0 if all(base.results) else 1


if __name__ == "__main__":
    sys.exit(main())
