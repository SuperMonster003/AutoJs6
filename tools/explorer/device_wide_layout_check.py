"""Device check of the wide-screen layout of the file manager (docs/explorer/ROADMAP.md P4.2 - P4.4, D7, T10 - T12).

    py -3.12 -I tools/explorer/device_wide_layout_check.py SERIAL [--apk PATH] [--package org.autojs.autojs6]
        [--values values-zh] [--locale ar] [--orientations portrait,landscape] [--shots DIR] [--prefix p4-tablet]
        [--dialogs access,backups,favorites] [--no-chooser]

Preconditions:
  - a debug build of AutoJs6 with the P4 changes, installed or passed with --apk (install -r keeps the data); run-as
    reads the working directory from the preferences;
  - all files access already granted (the list of the working directory shows), no system dialog pending;
  - --values names the res/values directory whose strings the app shows (values-zh for a Simplified Chinese device);
    --locale switches the app language only (per-app locale, the same as the language item of the app's settings)
    for the run and restores the previous value afterwards; the system language is never changed.

Steps (each prints PASS / FAIL with the key values only):
  1. setup: read the screen size and density, the rotation settings and the app locale; create <working directory>/p4check
     with the directories d01 - d06 and the files f01.js - f12.js; launch, go to the working directory with the path
     menu's home action and open p4check;
  2. for each orientation (accelerometer_rotation 0, user_rotation 0 / 1): the list shows the columns of
     ExplorerColumnPolicy for its width (one column per 300dp from 600dp, at most 3, at most 4 since P4.6, no longer
     capped at 4 since docs/multi-column/ROADMAP.md P1.1; distinct left edges of the row names), and both category rows
     span the list (screenshot <prefix>-<orientation>.png);
  3. the path menu panel: on a wide list it is 360dp wide with its end edge 8dp inside the path row's end edge
     (right in LTR, left in RTL); on a narrow list it is the row width minus 16dp, starting 8dp from the left edge
     (screenshot <prefix>-<orientation>-panel.png);
  4. dialogs (--dialogs): directory access (panel > access method), privileged edit backups (panel > More > the
     backups row) and the tap action of the favorites page (panel > Favorites > overflow > Tap action, canceled; it took
     the place of renaming a favorite, which went away with that page, docs/explorer/ROADMAP.md appendix B Q30) are no
     wider than 560dp and otherwise keep the width material-dialogs gives them
     (md_dialog_max_width: 356dp, 446dp from sw600dp, 496dp from sw720dp, 564dp in sw720dp landscape, or the screen
     minus 2 x 28dp) (screenshot <prefix>-<orientation>-<dialog>.png);
  5. the file chooser of "Move to" (f01.js > row menu; skipped with --no-chooser), a dialog no wider than 560dp, keeps a
     single column and the narrow path menu, and is closed with its Cancel button (BACK does not close it)
     (screenshot <prefix>-<orientation>-chooser.png).

Only the app's own views are tapped (located with read-only uiautomator dumps); no system dialog is answered. The
rotation settings and the app locale are restored, p4check and the dump / screenshot files on the device are removed.
Exit code 0 when every step passes.
"""

import argparse
import math
import pathlib
import re
import sys
import time
import urllib.parse

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import device_path_menu_check as base  # noqa: E402

REPO = pathlib.Path(__file__).resolve().parents[2]
RES = REPO / "app" / "src" / "main" / "res"
APP_RES = REPO / "app" / "src" / "app" / "res"
TOLERANCE = 3


def text(values, name):
    files = [res / values / "strings.xml" for res in (RES, APP_RES)]
    xml = "".join(path.read_text(encoding="utf-8") for path in files if path.is_file())
    match = re.search(r'<string name="' + re.escape(name) + r'"[^>]*>(.*?)</string>', xml, re.S)
    if not match:
        raise SystemExit(f"string {name} not found in {values}")
    return match.group(1).replace(chr(92) + "'", "'").replace(chr(92) + '"', '"').replace("&amp;", "&")


def screen(serial):
    size = base.shell(serial, "wm size")
    density = base.shell(serial, "wm density")
    sizes = re.findall(r"(\d+)x(\d+)", size)
    densities = re.findall(r"(\d+)", density)
    width, height = map(int, sizes[-1])
    return width, height, int(densities[-1]) / 160


def setting(serial, name):
    return base.shell(serial, f"settings get system {name}")


def rotate(serial, rotation):
    base.shell(serial, "settings put system accelerometer_rotation 0")
    base.shell(serial, f"settings put system user_rotation {rotation}")
    time.sleep(3)


def working_directory(serial, package):
    xml = base.shell(serial, f"run-as {package} sh -c 'cat shared_prefs/*.xml'")
    match = re.search(r'<string name="key_\$_working_directory">(.*?)</string>', xml)
    value = match.group(1).replace("&amp;", "&") if match else "Scripts"
    # WorkingDirectoryPathPolicy: an absolute path is stored as a file URI, anything else is relative to the storage root.
    if value.startswith("file:///"):
        return urllib.parse.unquote(value[len("file://"):]).rstrip("/")
    return "/storage/emulated/0/" + re.sub("/+", "/", value).strip("/")


COLUMN_FLOOR_DP = 90
COLUMNS_STORED_MAX = 16


def max_columns(width_dp):
    # ExplorerColumnPolicy.policy.maxColumns: one column per 90dp, 1 to 16 (docs/multi-column/ROADMAP.md P1.1, T1).
    if width_dp <= 0:
        return 1
    return max(1, min(COLUMNS_STORED_MAX, math.floor(width_dp / COLUMN_FLOOR_DP)))


def columns_for(width_dp, setting="auto"):
    # The count of ExplorerColumnPolicy: automatic, one column per 300dp from 600dp (no longer at most 4 since
    # docs/multi-column/ROADMAP.md P1.1, T2); a fixed setting is tightened to what the list holds ([max_columns]).
    if setting != "auto":
        return min(int(setting), max_columns(width_dp))
    if width_dp < 600:
        return 1
    return max(1, min(max_columns(width_dp), math.floor(width_dp / 300)))


def library_dialog_width(width_px, height_px, density):
    smallest = min(width_px, height_px) / density
    landscape = width_px > height_px
    if smallest >= 720:
        maximum = 564 if landscape else 496
    elif smallest >= 600:
        maximum = 446
    else:
        maximum = 356
    return min(round(maximum * density), width_px - 2 * round(28 * density))


def near(a, b):
    return abs(a - b) <= TOLERANCE


def open_panel(serial):
    nodes = base.open_panel(serial)
    if not nodes:
        base.key(serial, "KEYCODE_BACK")
        nodes = base.open_panel(serial)
    return nodes


def check_list(serial, nodes, density, label, rtl=False, expected=None):
    """The list shows [expected] columns (by default the automatic count for its width) and its category rows span it."""
    box = base.find(nodes, rid="explorer_item_list")
    if box is None:
        return base.report(f"{label}: list", False, "list not found")
    left, top, right, bottom = box.bounds
    width_dp = (right - left) / density
    if expected is None:
        expected = columns_for(width_dp)
    inside = [n for n in nodes if top <= n.center[1] <= bottom and left <= n.center[0] <= right]
    # Each entry row ("item": the file row, the directory card) starts at the start edge of its cell (the right edge in
    # RTL); the card keeps a 3dp margin, so a new column starts 40dp or more further on. Names would do too, but a narrow
    # row may hide its icon (appendix B Q17), which moves the names of one column apart. Older builds without "item"
    # nodes in the dump fall back to the names.
    starts = [n for n in inside if n.id == "item"] or [n for n in inside if n.id == "name"]
    columns = []
    for x in sorted({(n.bounds[2] if rtl else n.bounds[0]) for n in starts}):
        if not columns or x - columns[-1] >= 40 * density:
            columns.append(x)
    # A category row spans the list: its title starts at the list's start and its last button ends at the list's end.
    margin = (right - left) * 0.05
    spans = []
    for title in (n for n in nodes if n.id == "title_container"):
        row = [n for n in nodes if title.bounds[1] <= n.center[1] <= title.bounds[3] and n.id in ("title_container", "go_up", "sort_order", "sort_type")]
        spans.append((min(n.bounds[0] for n in row), max(n.bounds[2] for n in row)))
    spanning = all(start <= left + margin and end >= right - margin for start, end in spans)
    return base.report(
        f"{label}: {expected} column(s)",
        len(columns) == expected and bool(spans) and spanning,
        f"list {width_dp:.0f}dp, column starts {columns}, category rows {spans} spanning={spanning}",
    )


def check_panel(serial, row, wide, rtl, density, label):
    nodes = open_panel(serial)
    panel = base.find(nodes, rid="explorer_menu_panel")
    if panel is None:
        return base.report(f"{label}: panel", False, "panel not shown"), nodes
    left, _, right, _ = panel.bounds
    inset = round(8 * density)
    row_left, _, row_right, _ = row.bounds
    if wide:
        width_ok = near(right - left, min(round(360 * density), row_right - row_left - 2 * inset))
        gap = (left - row_left) if rtl else (row_right - right)
        position_ok = near(gap, inset)
        expected = f"360dp, {'left' if rtl else 'right'} gap 8dp"
    else:
        width_ok = near(right - left, row_right - row_left - 2 * inset)
        gap = left - row_left
        position_ok = near(gap, inset)
        expected = "row - 16dp, left gap 8dp"
    detail = f"panel {(right - left) / density:.0f}dp at [{left},{right}], row [{row_left},{row_right}], gap {gap / density:.0f}dp; expected {expected}"
    return base.report(f"{label}: panel", width_ok and position_ok, detail), nodes


def dialog_root(serial, timeout=10):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        nodes = base.dump(serial)
        if nodes and any(n.id.startswith("md_") for n in nodes):
            return nodes[0]
        time.sleep(1)
    return None


def check_dialog(serial, name, width_px, height_px, density, label, shots, shot):
    root = dialog_root(serial)
    if root is None:
        return base.report(f"{label}: {name} dialog", False, "dialog not shown")
    width = root.bounds[2] - root.bounds[0]
    expected = min(library_dialog_width(width_px, height_px, density), round(560 * density))
    base.screenshot(serial, shots, shot)
    passed = near(width, expected) and width <= round(560 * density) + TOLERANCE
    result = base.report(f"{label}: {name} dialog", passed, f"{width / density:.0f}dp, expected {expected / density:.0f}dp")
    cancel = base.find(base.dump(serial), rid="md_buttonDefaultNegative")
    if cancel:
        base.tap(serial, cancel)
    else:
        base.key(serial, "KEYCODE_BACK")
    if dialog_root(serial, timeout=2):
        base.key(serial, "KEYCODE_BACK")
    return result


def open_access_dialog(serial, values):
    if not open_panel(serial):
        return False
    return base.panel_tap(serial, text(values, "text_explorer_access_mode"))


def open_backups_dialog(serial):
    if not open_panel(serial):
        return False
    if base.reveal(serial, rid="explorer_privileged_backups") is None:
        more = base.reveal(serial, rid="explorer_menu_more")
        if more is None:
            return False
        base.tap(serial, more)
    node = base.reveal(serial, rid="explorer_privileged_backups")
    if node is None:
        return False
    base.tap(serial, node)
    return True


def open_favorites_dialog(serial, values):
    """The tap action dialog of the favorites page (panel > Favorites > overflow > Tap action), limited like the other
    dialogs of the panel (ExplorerDialogWidth). It took the place of the rename dialog of a favorite, which went away
    with the favorites page (docs/explorer/ROADMAP.md appendix B Q30 (a)); check_dialog cancels it, so the stored tap
    action stays as it was."""
    nodes = open_panel(serial)
    button = base.find(nodes, rid="explorer_menu_favorites")
    if button is None:
        return False
    base.tap(serial, button)
    overflow = base.wait_node(serial, timeout=6, rid="explorer_shortcut_overflow")
    if overflow is None:
        return False
    base.tap(serial, overflow)
    return base.tap_text(serial, text(values, "text_explorer_click_action"), timeout=6)


def leave_favorites_page(serial):
    """Back to the first page of the panel, which keeps its page when it closes (docs/explorer/ROADMAP.md P6.2)."""
    back = base.wait_node(serial, timeout=4, rid="explorer_shortcut_back")
    if back is not None:
        base.tap(serial, back)


def check_chooser(serial, values, rtl, density, label, shots, shot):
    """The file chooser of "Move to" is a dialog no wider than 560dp: its own Explorer stays a single column and its
    path menu keeps the narrow geometry (P4.2: no regression of the choosing hosts)."""
    if not base.row_menu(serial, "f01.js", text(values, "text_move_to")):
        return base.report(f"{label}: file chooser", False, "could not open")
    time.sleep(1.5)
    nodes = base.dump(serial)
    listed = check_list(serial, nodes, density, f"{label}: file chooser list", rtl)
    row = base.find(nodes, rid="explorer_path_row")
    box = base.find(nodes, rid="explorer_item_list")
    if row is not None and box is not None:
        wide = (box.bounds[2] - box.bounds[0]) / density >= 600
        check_panel(serial, row, wide, rtl, density, f"{label}: file chooser")
        base.screenshot(serial, shots, shot)
        base.close_panel(serial)
    else:
        base.report(f"{label}: file chooser panel", False, "path row or list not found")
    for _ in range(3):
        nodes = base.dump(serial)
        cancel = base.find(nodes, rid="md_buttonDefaultNegative")
        if cancel is None:
            break
        base.tap(serial, cancel)
    return listed


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("serial")
    parser.add_argument("--apk")
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--values", default="values")
    parser.add_argument("--locale")
    parser.add_argument("--orientations", default="portrait,landscape")
    parser.add_argument("--dialogs", default="access,backups,favorites")
    parser.add_argument("--no-chooser", dest="chooser", action="store_false")
    parser.add_argument("--shots")
    parser.add_argument("--prefix", default="p4")
    args = parser.parse_args()
    serial, package = args.serial, args.package
    if args.shots:
        pathlib.Path(args.shots).mkdir(parents=True, exist_ok=True)
    if args.apk:
        out = base.adb(serial, "install", "-r", args.apk, timeout=300).stdout.decode("utf-8", "replace")
        base.report("install -r", "Success" in out, out.strip().splitlines()[-1] if out.strip() else "")

    accelerometer, user_rotation = setting(serial, "accelerometer_rotation"), setting(serial, "user_rotation")
    if not (accelerometer.isdigit() and user_rotation.isdigit()):
        raise SystemExit(f"cannot read the rotation settings of {serial} (offline?): {accelerometer!r} / {user_rotation!r}")
    locales = base.shell(serial, f"cmd locale get-app-locales {package}")
    previous_locale = re.search(r"\[(.*?)\]", locales).group(1) if "[" in locales else ""
    root = working_directory(serial, package)
    check_dir = f"{root}/p4check"
    print(f"     rotation {accelerometer} / {user_rotation}, app locales [{previous_locale}], working directory {root}")
    base.shell(serial, f"mkdir -p '{check_dir}' && cd '{check_dir}' && for i in 01 02 03 04 05 06; do mkdir -p d$i; done"
                       f" && for i in 01 02 03 04 05 06 07 08 09 10 11 12; do touch f$i.js; done")
    rtl = False
    try:
        if args.locale is not None:
            base.shell(serial, f"cmd locale set-app-locales {package} --locales {args.locale}")
            base.shell(serial, f"am force-stop {package}")
            rtl = args.locale.split("-")[0] in ("ar", "fa", "he", "iw", "ur")
        rotate(serial, 0)
        base.launch(serial, package)
        time.sleep(4)
        nodes = open_panel(serial)
        home = base.find(nodes, rid="explorer_menu_home")
        if home:
            base.tap(serial, home)
        else:
            base.close_panel(serial)
        base.report("setup: open p4check", base.enter(serial, "p4check"), check_dir)

        for orientation in args.orientations.split(","):
            rotate(serial, 1 if orientation == "landscape" else 0)
            width_px, height_px, density = screen(serial)
            if (width_px > height_px) != (orientation == "landscape"):
                width_px, height_px = height_px, width_px
            label = orientation + (" rtl" if rtl else "")
            nodes = base.dump(serial)
            check_list(serial, nodes, density, label, rtl)
            base.screenshot(serial, args.shots, f"{args.prefix}-{orientation}.png")
            row = base.find(nodes, rid="explorer_path_row")
            box = base.find(nodes, rid="explorer_item_list")
            wide = box is not None and (box.bounds[2] - box.bounds[0]) / density >= 600
            if row is None:
                base.report(f"{label}: panel", False, "path row not found")
            else:
                check_panel(serial, row, wide, rtl, density, label)
                base.screenshot(serial, args.shots, f"{args.prefix}-{orientation}-panel.png")
                base.close_panel(serial)
            for dialog in filter(None, args.dialogs.split(",")):
                opened = {
                    "access": lambda: open_access_dialog(serial, args.values),
                    "backups": lambda: open_backups_dialog(serial),
                    "favorites": lambda: open_favorites_dialog(serial, args.values),
                }[dialog]()
                if not opened:
                    base.report(f"{label}: {dialog} dialog", False, "could not open")
                    base.close_panel(serial)
                    continue
                check_dialog(serial, dialog, width_px, height_px, density, label, args.shots, f"{args.prefix}-{orientation}-{dialog}.png")
                if dialog == "favorites":
                    leave_favorites_page(serial)
                base.close_panel(serial)
            if args.chooser:
                check_chooser(serial, args.values, rtl, density, label, args.shots, f"{args.prefix}-{orientation}-chooser.png")
    finally:
        if base.adb(serial, "get-state").stdout.decode("utf-8", "replace").strip() != "device":
            base.report("restore", False, f"device offline: restore accelerometer_rotation {accelerometer}, user_rotation "
                                          f"{user_rotation}, app locales [{previous_locale}] and remove {check_dir} by hand")
            return 1
        base.shell(serial, f"settings put system user_rotation {user_rotation}")
        base.shell(serial, f"settings put system accelerometer_rotation {accelerometer}")
        if args.locale is not None:
            base.shell(serial, f"cmd locale set-app-locales {package} --locales '{previous_locale}'")
        base.shell(serial, f"am force-stop {package}")
        base.shell(serial, f"rm -rf '{check_dir}'")
        restored = (setting(serial, "accelerometer_rotation"), setting(serial, "user_rotation"))
        print(f"     restored rotation {restored[0]} / {restored[1]}, p4check removed")
    failed = results_failed()
    print(f"{len(base.results) - failed} / {len(base.results)} PASS")
    return 1 if failed else 0


def results_failed():
    return sum(1 for passed in base.results if not passed)


if __name__ == "__main__":
    sys.exit(main())
