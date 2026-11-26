"""Device check of the path menu panel of the file manager (docs/explorer/ROADMAP.md P6.1 - P6.5, D14 / D16 - D19,
T19 - T22, appendix B Q21 / Q23 / Q24).

    py -3.12 -I tools/explorer/device_panel_check.py SERIAL [--apk PATH] [--package org.autojs.autojs6]
        [--values values-zh] [--locale ar] [--steps layout,state,pages,click,pathbar] [--shots DIR] [--prefix p6-tablet]

Preconditions: a debug build with the P6 changes (installed, or passed with --apk; install -r -d keeps the data), all
files access granted, no system dialog pending, and --values naming the res/values directory of the language the app
shows (values-zh for a Simplified Chinese device; with --locale, the directory of that language).

--locale switches the app language only, for the run: per-app locale on Android 13 and later (the same as the language
item of the app's settings), the stored language setting of the app before Android 13 (debug builds: run-as); the
system language is never changed, and the previous value comes back at the end.

Steps (each prints PASS / FAIL with the key values only; the screenshots go to --shots as <prefix>-*.png):
  setup: back up the preferences file of the app (run-as), clear the favorites, the recent items, the tap action and
     "Record folders" in it, create <working directory>/p6check (d01 - d03, a.js, b.js), launch, go home through the
     path menu and open p6check;
  layout (P6.1, multi-column P7.1): the ten buttons in the order of D19 with "Add to favorites" before "Favorites"
     (multi-column D5): the first row of five shares the width equally; in the second row of five every icon stands
     under the icon of the first row at the same place (appendix B Q34; mirrored in RTL); every icon is 24dp, the
     texts of a row start at one height (one baseline for the first line) and the second row has a text area of two
     lines; the visible texts are the short labels, TalkBack reads the full names (panel.png);
  state (P6.2): expanding "More" scrolls its last row into view (more.png); access method, file extensions, columns,
     privileged edit backups and file manager settings open over the panel (keep-<entry>.png), and after Back the
     panel shows with "More" expanded at the same scroll position; "Refresh" closes it;
  pages (P6.3): "Add to favorites" of the row menus of d01 and a.js; the favorites page lists them with the buttons of
     the file list and no working directory row (favorites.png); a long-press drag puts a.js first; swiping toward the
     end pins d01 (favorites-swipe-pin.png mid-swipe), "Undo" unpins it; swiping toward the start removes a.js
     (favorites-swipe-remove.png mid-swipe), "Undo" brings it back; d01 is pinned again (favorites-pinned.png); the page
     menu lists usage, tap action, favorite the current directory and clear (favorites-menu.png); the recent page turns
     "Record folders" on from its menu, then lists d02 after a visit (recent.png);
  click (P6.4): with "Ask every time", tapping a.js asks (ask.png); "Don't ask again" + "Go to file location" stores
     "locate", opens p6check and highlights a.js (locate.png); the next tap (d01) goes there without asking; the page
     menu "Tap action" > "Default action" makes d01 open itself;
  pathbar (P6.5): in p6check/d01, a long press on each of the last three segments of the path bar copies the path from
     the root to it (pathbar-toast.png for the first), checked by pasting into the toolbar search;
  toolbar (appendix B Q44): selecting a.js and b.js shows the fixed buttons of the selection toolbar, exit, copy to,
     move to, delete and more, whatever plugins match, and "More" lists the plugin actions flat after the host ones
     (toolbar.png, toolbar-more.png; the plugin items are printed, so the run shows whether a plugin matched).

Only the app's own views are tapped (located with read-only uiautomator dumps); no system dialog is answered. Restored
at the end: the preferences file as it was (favorites, recent items, settings), the app language, the rotation
settings, p6check, and the dump and screenshot files on the device. Exit code 0 when every step passes.
"""

import argparse
import pathlib
import re
import subprocess
import sys
import threading
import time
import xml.etree.ElementTree as ElementTree

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import device_path_menu_check as base  # noqa: E402
import device_wide_layout_check as wide  # noqa: E402

STEPS = ("layout", "state", "pages", "click", "pathbar", "toolbar")
RTL_LANGUAGES = ("ar", "fa", "he", "iw", "ur")
CLEARED_KEYS = (
    "key_$_explorer_favorites",
    "key_$_explorer_recent_items",
    "key_$_explorer_shortcut_click_action",
    "key_$_explorer_recent_records_directories",
)
LANGUAGE_KEY = "key_$_app_language"
UNDO_TAP_SECONDS = 4.5
# The separators between the segments of the path bar (text views of their own).
SEPARATORS = ("\u203a", "\u2039", ">", "<", "/")
NAVIGATION = (
    ("explorer_menu_back", "text_explorer_nav_back", "text_back"),
    ("explorer_menu_forward", "text_explorer_nav_forward", "text_explorer_forward"),
    ("explorer_menu_home", "text_explorer_nav_home", "text_explorer_home"),
    ("explorer_menu_up", "text_explorer_nav_up", "text_explorer_up"),
    ("explorer_menu_refresh", "text_explorer_nav_refresh", "text_refresh"),
    ("explorer_menu_copy_path", "text_explorer_nav_copy_path", "text_copy_path"),
    ("explorer_menu_set_home", "text_explorer_nav_set_working_dir", "text_set_as_working_dir"),
    # p6check is not in the favorites when the layout step runs (the setup clears them).
    ("explorer_menu_add_favorite", "text_explorer_nav_add_favorite", "text_explorer_favorite_current"),
    ("explorer_menu_favorites", "text_explorer_favorites", "text_explorer_favorites"),
    ("explorer_menu_recent", "text_explorer_recent", "text_explorer_recent"),
)


def fill(template, *args):
    for index, arg in enumerate(args, 1):
        template = re.sub(r"%" + str(index) + r"\$[sd]", lambda _: str(arg), template)
    return template


def api_level(serial):
    value = base.shell(serial, "getprop ro.build.version.sdk")
    return int(value) if value.isdigit() else 0


# Preferences (debug builds only: run-as).

def prefs_name(serial, package):
    names = base.shell(serial, f"run-as {package} ls shared_prefs").split()
    preferred = f"{package}_preferences.xml"
    if preferred in names:
        return preferred
    raise SystemExit(f"no {preferred} in the shared_prefs of {package}: {names}")


def read_prefs(serial, package, name):
    return base.adb(serial, "exec-out", "run-as", package, "cat", f"shared_prefs/{name}").stdout


def write_prefs(serial, package, name, data):
    """Writes the preferences file while the app is stopped; true when it reads back the same."""
    base.shell(serial, f"am force-stop {package}")
    subprocess.run(["adb", "-s", serial, "shell", f"run-as {package} sh -c 'cat > shared_prefs/{name}'"], input=data,
                   capture_output=True, timeout=60)
    return read_prefs(serial, package, name) == data


def edit_prefs(xml, remove=(), strings=None):
    for key in remove:
        xml = re.sub(r'\s*<(\w+) name="' + re.escape(key) + r'"(?:[^>]*/>|[^>]*>.*?</\1>)', "", xml, flags=re.S)
    for key, value in (strings or {}).items():
        xml = re.sub(r'\s*<string name="' + re.escape(key) + r'">.*?</string>', "", xml, flags=re.S)
        xml = xml.replace("</map>", f'    <string name="{key}">{value}</string>\n</map>')
    return xml


def stored_string(serial, package, key):
    xml = base.shell(serial, f"run-as {package} sh -c 'cat shared_prefs/*.xml'")
    match = re.search(r'<string name="' + re.escape(key) + r'">(.*?)</string>', xml)
    return match.group(1) if match else None


def stored_bool(serial, package, key):
    xml = base.shell(serial, f"run-as {package} sh -c 'cat shared_prefs/*.xml'")
    match = re.search(r'<boolean name="' + re.escape(key) + r'" value="(\w+)"', xml)
    return None if match is None else match.group(1) == "true"


def favorites(serial, package):
    return [(entry.get("path"), bool(entry.get("pinned"))) for entry in base.stored(serial, package, "favorites")]


# Gestures on the app's own views.

def motion(serial, action, x, y):
    base.shell(serial, f"input motionevent {action} {int(x)} {int(y)}")


def drag(serial, node, target_y):
    """A long press on [node] (which starts the drag of a second-level page entry), then a move to [target_y]."""
    x, y = node.center
    motion(serial, "DOWN", x, y)
    time.sleep(1.2)
    for step in range(1, 9):
        motion(serial, "MOVE", x, y + (target_y - y) * step / 8)
    time.sleep(0.4)
    motion(serial, "UP", x, target_y)
    time.sleep(1.5)


def swipe(serial, node, toward_end, rtl, shots=None, shot=None, settle=1.5):
    """A horizontal swipe on [node] toward the end of the line (right in LTR) or its start over 82% of the row, with a
    screenshot of the colored background about halfway. One `input swipe` of 3 s carries the whole gesture: separate
    `input motionevent` calls take about 0.5 s each on XQ-AT72 (API 31), past the long-press timeout, so the row was
    dragged instead. [settle] seconds of waiting follow the release."""
    left, _, right, _ = node.bounds
    width, y = right - left, node.center[1]
    to_right = toward_end != rtl
    sign = 1 if to_right else -1
    x0 = left + width * 0.12 if to_right else right - width * 0.12
    x1 = x0 + sign * width * 0.82
    gesture = subprocess.Popen(["adb", "-s", serial, "shell", f"input swipe {int(x0)} {y} {int(x1)} {y} 3000"],
                               stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(2)
    if shot:
        base.screenshot(serial, shots, shot)
    gesture.wait()
    time.sleep(settle)


def quick_tap(serial, node):
    base.shell(serial, f"input tap {node.center[0]} {node.center[1]}")


def inside(node, box):
    left, top, right, bottom = box.bounds
    return left <= node.center[0] <= right and top <= node.center[1] <= bottom


def near(a, b, tolerance=3):
    return abs(a - b) <= tolerance


def entry_names(nodes):
    box = base.find(nodes, rid="explorer_shortcut_list")
    if box is None:
        return []
    rows = [n for n in nodes if n.id == "name" and inside(n, box)]
    return [n.text for n in sorted(rows, key=lambda n: n.bounds[1])]


def entry_row(nodes, name):
    """The row of the entry [name] on a second-level page: the view holder's row (R.id.item) holding its name."""
    label = next((n for n in nodes if n.id == "name" and n.text == name), None)
    if label is None:
        return None
    return next((n for n in nodes if n.id == "item" and inside(label, n)), label)


def row_menu(serial, name, action):
    """Taps the options button of the list row [name] (the one inside the row container holding the name: in Arabic the
    taller date line lifts the name above the button), then [action] in its menu."""
    label = base.reveal(serial, text=name, rid="name", area=base.LIST)
    if label is None:
        return False
    nodes = base.dump(serial)
    rows = [n for n in nodes if n.id == "item" and inside(label, n)]
    more = [n for n in nodes if n.id == "more" and rows and inside(n, rows[-1])]
    if not more:
        return False
    base.tap(serial, more[0])
    return base.tap_text(serial, action)


def open_page(serial, rid):
    nodes = wide.open_panel(serial)
    button = base.find(nodes, rid=rid)
    if button is None:
        return []
    base.tap(serial, button)
    return base.dump(serial)


def quick_dump(serial):
    """A dump written straight to the output, without the file the shared helper reads and deletes: a dump takes about
    4 s on XQ-AT72 (API 31), close to the 5 s the undo Snackbar stays. Falls back to the shared helper."""
    out = base.adb(serial, "exec-out", "uiautomator", "dump", "/dev/tty").stdout.decode("utf-8", "replace")
    start, end = out.find("<"), out.rfind("</hierarchy>")
    if start >= 0 and end > start:
        try:
            return [base.Node(e) for e in ElementTree.fromstring(out[start:end + len("</hierarchy>")]).iter("node")]
        except ElementTree.ParseError:
            pass
    return base.dump(serial)


def snackbar_undo(serial, released_at, before_tap=None):
    """The text of the Snackbar shown after a swipe, then a tap on its action (found by id: the theme shows the label
    in capitals); (text, tapped, seconds from the release to the tap). The Snackbar stays for 5 s, so both come from
    one dump, and the tap is left out when that dump comes back later than [UNDO_TAP_SECONDS] after the release: a
    late tap lands on the row under the gone Snackbar (XQ-AT72 then opened the tap action dialog)."""
    while time.monotonic() - released_at < UNDO_TAP_SECONDS:
        nodes = quick_dump(serial)
        text, action = base.find(nodes, rid="snackbar_text"), base.find(nodes, rid="snackbar_action")
        if text is not None and action is not None:
            if before_tap is not None:
                before_tap()
            elapsed = time.monotonic() - released_at
            if elapsed > UNDO_TAP_SECONDS:
                return text.text, False, elapsed
            base.tap(serial, action)
            time.sleep(1.5)
            return text.text, True, elapsed
        time.sleep(0.3)
    return None, False, time.monotonic() - released_at


def swipe_and_undo(serial, package, node, toward_end, rtl, shots=None, shot=None):
    """Swipes [node], then undoes the edit from its Snackbar; (favorites stored before the undo, Snackbar text, tapped,
    seconds from the release to the tap). The stored favorites are read a second after the release (when the swiped
    row has left and the edit is saved) while the Snackbar is looked up, so the undo comes within the 5 s of the
    Snackbar on slow devices: a dump takes about 3 - 4 s on XQ-AT72 (API 31)."""
    if node is None:
        return [], None, False, 0.0
    swipe(serial, node, toward_end=toward_end, rtl=rtl, shots=shots, shot=shot, settle=0)
    released_at = time.monotonic()
    box = {}

    def read():
        time.sleep(1)
        box["stored"] = favorites(serial, package)

    reader = threading.Thread(target=read)
    reader.start()
    note, undo_ok, elapsed = snackbar_undo(serial, released_at, before_tap=reader.join)
    reader.join()
    return box.get("stored", []), note, undo_ok, elapsed


def open_overflow(serial):
    node = base.wait_node(serial, timeout=8, rid="explorer_shortcut_overflow")
    if node is None:
        return []
    base.tap(serial, node)
    return [n.text for n in base.dump(serial) if n.text and n.id in ("title", "")]


# Steps.

def check_layout(serial, values, density, rtl, shots, prefix):
    nodes = wide.open_panel(serial)
    panel = base.find(nodes, rid="explorer_menu_panel")
    buttons = [base.find(nodes, rid=rid) for rid, _, _ in NAVIGATION]
    if panel is None or None in buttons:
        missing = [rid for (rid, _, _), node in zip(NAVIGATION, buttons) if node is None]
        base.close_panel(serial)
        return base.report("layout: ten buttons", False, f"panel={panel is not None}, missing {missing}")
    texts = [next((n for n in nodes if n.id == "explorer_menu_button_text" and inside(n, b)), None) for b in buttons]
    labels_ok = all(
        b.desc == wide.text(values, full) and t is not None and t.text == wide.text(values, short)
        for b, t, (_, short, full) in zip(buttons, texts, NAVIGATION)
    )
    base.report("layout: short texts and full names", labels_ok,
                ", ".join(f"{t.text if t else None!r}" for t in texts))
    first, second = buttons[:5], buttons[5:]
    order = (lambda row: all((a.bounds[0] > b.bounds[0]) if rtl else (a.bounds[0] < b.bounds[0]) for a, b in zip(row, row[1:])))
    widths = [b.bounds[2] - b.bounds[0] for b in first]
    base.report("layout: first row of five, equal widths, in order", order(first) and max(widths) - min(widths) <= 2
                and len({b.bounds[1] for b in first}) == 1, f"widths {widths} px, order {'RTL' if rtl else 'LTR'}")
    icon = round(24 * density)
    icons = [next((n for n in nodes if n.cls.endswith("ImageView") and inside(n, b)), None) for b in buttons]
    if None not in icons:
        # Q34 / multi-column P7.1: with five buttons in each row, every icon of the second row stands under the icon of
        # the first row at the same place; the buttons neither overlap nor leave the panel.
        xs = [n.center[0] for n in icons]
        ordered = sorted(second, key=lambda b: b.bounds[0])
        gaps = [b.bounds[0] - a.bounds[2] for a, b in zip(ordered, ordered[1:])]
        inside_panel = all(panel.bounds[0] <= b.bounds[0] and b.bounds[2] <= panel.bounds[2] for b in second)
        base.report("layout: every second row icon under the first row icon at the same place",
                    order(second) and all(near(xs[5 + i], xs[i], 2) for i in range(5))
                    and min(gaps) >= 0 and inside_panel and len({b.bounds[1] for b in second}) == 1,
                    f"icon x first row {xs[:5]}, second row {xs[5:]}, gaps {gaps}")
    sizes = [None if n is None else (n.bounds[2] - n.bounds[0], n.bounds[3] - n.bounds[1]) for n in icons]
    base.report("layout: icons 24dp", all(s and near(s[0], icon, 1) and near(s[1], icon, 1) for s in sizes), f"{sizes}, expected {icon} px")
    tops = [[t.bounds[1] for t in group] for group in (texts[:5], texts[5:])]
    heights = [t.bounds[3] - t.bounds[1] for t in texts[5:]]
    # The heights of the second row may differ by a few pixels: a text that wraps lays out both lines with the line
    # height of its own script (Arabic falls back to a taller font), one that does not adds the second line with the
    # line height of the default font. The first lines still start at one height.
    base.report("layout: texts of a row start at one height, two lines in the second row",
                all(max(group) - min(group) <= 1 for group in tops)
                and min(heights) > (texts[0].bounds[3] - texts[0].bounds[1]) * 1.6,
                f"tops {tops}, second row text heights {heights} px, first row {texts[0].bounds[3] - texts[0].bounds[1]} px")
    base.screenshot(serial, shots, f"{prefix}-panel.png")
    base.close_panel(serial)


def check_state(serial, values, shots, prefix):
    nodes = wide.open_panel(serial)
    if base.find(nodes, rid="explorer_menu_file_manager_settings") is None:
        more = base.reveal(serial, rid="explorer_menu_more")
        if more is None:
            base.close_panel(serial)
            return base.report("state: More", False, "row not found")
        base.tap(serial, more)
        time.sleep(1)
    nodes = base.dump(serial)
    panel = base.find(nodes, rid="explorer_menu_panel")
    last = base.find(nodes, rid="explorer_menu_file_manager_settings")
    shown = panel is not None and last is not None and last.bounds[3] <= panel.bounds[3] + 2
    base.report("state: expanding More scrolls its rows into view", shown,
                f"settings row bottom {last.bounds[3] if last else None}, panel bottom {panel.bounds[3] if panel else None}")
    base.screenshot(serial, shots, f"{prefix}-more.png")
    entries = (
        ("access", dict(text=wide.text(values, "text_explorer_access_mode")), "dialog"),
        ("extensions", dict(rid="explorer_menu_extensions"), "dialog"),
        ("columns", dict(rid="explorer_menu_columns"), "dialog"),
        ("backups", dict(rid="explorer_privileged_backups"), "dialog"),
        ("settings", dict(rid="explorer_menu_file_manager_settings"), "activity"),
    )
    for name, query, kind in entries:
        target = base.reveal(serial, **query)
        anchor = base.find(base.dump(serial), rid="explorer_menu_more")
        if target is None or anchor is None:
            base.report(f"state: {name} keeps the panel", False, "row not found")
            continue
        base.tap(serial, target)
        if kind == "dialog":
            opened = wide.dialog_root(serial) is not None
        else:
            time.sleep(2)
            # topResumedActivity since Android 12L, mResumedActivity before.
            opened = "PreferencesActivity" in base.shell(serial, "dumpsys activity activities | grep -m1 ResumedActivity")
        base.screenshot(serial, shots, f"{prefix}-keep-{name}.png")
        base.key(serial, "KEYCODE_BACK")
        time.sleep(1.5)
        nodes = base.dump(serial)
        after = base.find(nodes, rid="explorer_menu_more")
        kept = after is not None and near(after.bounds[1], anchor.bounds[1], 4) and base.find(nodes, rid="explorer_menu_file_manager_settings") is not None
        base.report(f"state: {name} keeps the panel", opened and kept,
                    f"opened={opened}, More at {anchor.bounds[1]} -> {after.bounds[1] if after else None} px, still expanded={kept}")
        if not base.panel_shown(nodes):
            wide.open_panel(serial)
    refresh = base.reveal(serial, rid="explorer_menu_refresh")
    if refresh is not None:
        base.tap(serial, refresh)
    base.report("state: Refresh closes the panel", refresh is not None and not base.panel_shown(base.dump(serial)))


def check_pages(serial, package, values, check_dir, rtl, shots, prefix):
    add = wide.text(values, "text_add_to_favorites")
    added = row_menu(serial, "d01", add) and row_menu(serial, "a.js", add)
    stored = favorites(serial, package)
    base.report("pages: row menus add to favorites", added and [p for p, _ in stored] == [f"{check_dir}/d01", f"{check_dir}/a.js"],
                f"menu item {add!r}, stored {[p.rsplit('/', 1)[-1] for p, _ in stored]}")
    nodes = open_page(serial, "explorer_menu_favorites")
    title = base.find(nodes, rid="explorer_shortcut_title")
    names = entry_names(nodes)
    box = base.find(nodes, rid="explorer_shortcut_list")
    buttons = [n for n in nodes if n.id == "more" and box is not None and inside(n, box)]
    base.report("pages: favorites page", title is not None and title.text == wide.text(values, "text_explorer_favorites")
                and names == ["d01", "a.js"] and len(buttons) == 2,
                f"title {title.text if title else None!r}, entries {names}, more buttons {len(buttons)}")
    base.screenshot(serial, shots, f"{prefix}-favorites.png")
    first, second = entry_row(nodes, "d01"), entry_row(nodes, "a.js")
    if first is None or second is None:
        return base.report("pages: entries", False, "rows not found")
    drag(serial, second, first.bounds[1] + 4)
    order = [p.rsplit("/", 1)[-1] for p, _ in favorites(serial, package)]
    base.report("pages: long-press drag reorders", order == ["a.js", "d01"], f"stored {order}")

    nodes = base.dump(serial)
    stored, note, undo_ok, elapsed = swipe_and_undo(serial, package, entry_row(nodes, "d01"), toward_end=True, rtl=rtl,
                                                    shots=shots, shot=f"{prefix}-favorites-swipe-pin.png")
    expected = fill(wide.text(values, "text_explorer_shortcut_pinned"), "d01")
    base.report("pages: swipe toward the end pins", stored[:1] == [(f"{check_dir}/d01", True)] and note == expected,
                f"stored {[(p.rsplit('/', 1)[-1], pin) for p, pin in stored]}, snackbar {note!r}")
    stored = favorites(serial, package)
    base.report("pages: undo unpins", undo_ok and stored == [(f"{check_dir}/a.js", False), (f"{check_dir}/d01", False)],
                f"stored {[(p.rsplit('/', 1)[-1], pin) for p, pin in stored]}, undo {'tapped' if undo_ok else 'not tapped'} "
                f"{elapsed:.1f} s after the release")

    nodes = base.dump(serial)
    stored, note, undo_ok, elapsed = swipe_and_undo(serial, package, entry_row(nodes, "a.js"), toward_end=False, rtl=rtl,
                                                    shots=shots, shot=f"{prefix}-favorites-swipe-remove.png")
    removed = [p for p, _ in stored] == [f"{check_dir}/d01"]
    expected = fill(wide.text(values, "text_explorer_shortcut_removed"), "a.js")
    restored = [p for p, _ in favorites(serial, package)] == [f"{check_dir}/a.js", f"{check_dir}/d01"]
    base.report("pages: swipe toward the start removes, undo restores", removed and note == expected and undo_ok and restored,
                f"snackbar {note!r}, undo {'tapped' if undo_ok else 'not tapped'} {elapsed:.1f} s after the release, "
                f"back {[p.rsplit('/', 1)[-1] for p, _ in favorites(serial, package)]}")

    nodes = base.dump(serial)
    row = entry_row(nodes, "d01")
    if row is None:
        return base.report("pages: pinned entry first", False, f"row d01 not found, entries {entry_names(nodes)}")
    swipe(serial, row, toward_end=True, rtl=rtl)
    time.sleep(5.5)
    nodes = base.dump(serial)
    base.report("pages: pinned entry first", entry_names(nodes) == ["d01", "a.js"] and favorites(serial, package)[0] == (f"{check_dir}/d01", True),
                f"entries {entry_names(nodes)}")
    base.screenshot(serial, shots, f"{prefix}-favorites-pinned.png")

    items = open_overflow(serial)
    expected = [wide.text(values, n) for n in ("text_usage_instructions", "text_explorer_click_action", "text_explorer_favorite_current", "text_clear")]
    base.screenshot(serial, shots, f"{prefix}-favorites-menu.png")
    base.report("pages: favorites page menu", all(e in items for e in expected), f"items {items}")
    base.key(serial, "KEYCODE_BACK")
    back = base.wait_node(serial, timeout=6, rid="explorer_shortcut_back")
    if back is not None:
        base.tap(serial, back)
    base.report("pages: Back shows the home page", base.wait_node(serial, timeout=6, rid="explorer_menu_favorites") is not None)

    recent = base.find(base.dump(serial), rid="explorer_menu_recent")
    if recent is None:
        return base.report("pages: recent page", False, "button not found")
    base.tap(serial, recent)
    open_overflow(serial)
    toggled = base.tap_text(serial, wide.text(values, "text_explorer_recent_records_directories"), timeout=6)
    records = stored_bool(serial, package, "key_$_explorer_recent_records_directories")
    base.report("pages: recent page menu turns Record folders on", toggled and records is True, f"stored {records}")
    base.close_panel(serial)
    base.enter(serial, "d02")
    base.key(serial, "KEYCODE_BACK")
    time.sleep(1.5)
    nodes = open_page(serial, "explorer_menu_recent")
    names = entry_names(nodes)
    base.report("pages: recent page lists the visited folder", "d02" in names, f"entries {names}")
    base.screenshot(serial, shots, f"{prefix}-recent.png")
    base.close_panel(serial)


def check_click(serial, package, values, shots, prefix):
    nodes = open_page(serial, "explorer_menu_favorites")
    row = entry_row(nodes, "a.js")
    if row is None:
        base.close_panel(serial)
        return base.report("click: favorites page", False, "a.js not listed")
    base.tap(serial, row)
    root = wide.dialog_root(serial)
    nodes = base.dump(serial)
    texts = [n.text for n in nodes if n.text]
    expected = [wide.text(values, n) for n in ("text_explorer_click_action_open_file", "entry_explorer_shortcut_click_action_locate", "text_explorer_click_action_dont_ask_again")]
    base.report("click: Ask every time asks", root is not None and "a.js" in texts and all(e in texts for e in expected), f"texts {texts}")
    base.screenshot(serial, shots, f"{prefix}-ask.png")
    base.tap_text(serial, expected[2], timeout=4)
    locate = base.find(base.dump(serial), text=expected[1])
    if locate is None:
        base.key(serial, "KEYCODE_BACK")
        base.close_panel(serial)
        return base.report("click: Go to file location", False, "choice not found")
    quick_tap(serial, locate)
    time.sleep(0.6)
    base.screenshot(serial, shots, f"{prefix}-locate.png")
    time.sleep(1.5)
    stored = stored_string(serial, package, "key_$_explorer_shortcut_click_action")
    nodes = base.dump(serial)
    base.report("click: Don't ask again stores Go to file location", stored == "key_$_explorer_shortcut_click_action_locate"
                and base.current_name(nodes) == "p6check" and not base.panel_shown(nodes),
                f"stored {stored}, current {base.current_name(nodes)!r}")
    nodes = open_page(serial, "explorer_menu_favorites")
    row = entry_row(nodes, "d01")
    if row is not None:
        base.tap(serial, row)
    nodes = base.dump(serial)
    asked = any(n.id.startswith("md_") for n in nodes)
    base.report("click: the next tap goes there without asking", row is not None and not asked and base.current_name(nodes) == "p6check",
                f"dialog={asked}, current {base.current_name(nodes)!r}")

    open_page(serial, "explorer_menu_favorites")
    open_overflow(serial)
    base.tap_text(serial, wide.text(values, "text_explorer_click_action"), timeout=6)
    chose = base.tap_text(serial, wide.text(values, "entry_explorer_shortcut_click_action_default"), timeout=6)
    confirmed = base.tap_text(serial, wide.text(values, "dialog_button_confirm"), timeout=6)
    stored = stored_string(serial, package, "key_$_explorer_shortcut_click_action")
    row = entry_row(base.dump(serial), "d01")
    if row is not None:
        base.tap(serial, row)
    time.sleep(1)
    nodes = base.dump(serial)
    base.report("click: Default action opens the folder", chose and confirmed and stored == "key_$_explorer_shortcut_click_action_default"
                and base.current_name(nodes) == "d01", f"stored {stored}, current {base.current_name(nodes)!r}")
    base.key(serial, "KEYCODE_BACK")
    time.sleep(1.5)


def paste_into_search(serial):
    search = base.wait_node(serial, timeout=8, rid="action_search")
    if search is None:
        return None
    base.tap(serial, search)
    base.shell(serial, "input keyevent 279")
    time.sleep(1.2)
    field = base.find(base.dump(serial), rid="search_src_text")
    value = field.text if field else None
    for _ in range(3):
        if base.find(base.dump(serial), rid="search_src_text") is None:
            break
        base.key(serial, "KEYCODE_BACK")
    return value


def check_pathbar(serial, root, rtl, shots, prefix):
    base.close_panel(serial)
    for _ in range(3):
        if base.current_name(base.dump(serial)) in ("p6check", "d01"):
            break
        base.key(serial, "KEYCODE_BACK")
        time.sleep(1)
    if base.current_name(base.dump(serial)) != "d01" and not base.enter(serial, "d01"):
        return base.report("pathbar: open d01", False, f"current {base.current_name(base.dump(serial))!r}")
    expected = [root, f"{root}/p6check", f"{root}/p6check/d01"]
    for index, path in enumerate(expected):
        nodes = base.dump(serial)
        bar = base.find(nodes, rid="explorer_path_bar")
        segments = sorted((n for n in nodes if bar is not None and n.text and n.text.strip() not in SEPARATORS and inside(n, bar)),
                          key=lambda n: n.bounds[0], reverse=rtl)
        segment = segments[len(segments) - len(expected) + index] if len(segments) >= len(expected) else None
        if segment is None:
            base.report(f"pathbar: segment {index + 1}", False, f"segments {[n.text for n in segments]}")
            continue
        x, y = segment.center
        base.shell(serial, f"input swipe {x} {y} {x} {y} 900")
        if index == 0:
            time.sleep(0.3)
            base.screenshot(serial, shots, f"{prefix}-pathbar-toast.png")
        time.sleep(1)
        pasted = paste_into_search(serial)
        base.report(f"pathbar: long press on {segment.text!r} copies the path", pasted == path, f"clipboard {pasted!r}")


TOOLBAR_TEXTS = ("selection_close_text", "selection_action_text", "selection_more_text")


def check_toolbar(serial, values, rtl, shots, prefix):
    base.close_panel(serial)
    for _ in range(3):
        if base.current_name(base.dump(serial)) == "p6check":
            break
        base.key(serial, "KEYCODE_BACK")
        time.sleep(1)
    first = base.reveal(serial, text="a.js", rid="name", area=base.LIST)
    if first is None:
        return base.report("toolbar: select a.js and b.js", False, "a.js not listed")
    base.tap(serial, first, long=True)
    second = base.reveal(serial, text="b.js", rid="name", area=base.LIST)
    if second is not None:
        base.tap(serial, second)
    nodes = base.dump(serial)
    bar = base.find(nodes, rid="selection_actions")
    labels = [n.text for n in sorted((n for n in nodes if n.id in TOOLBAR_TEXTS and bar is not None and inside(n, bar)),
                                    key=lambda n: n.bounds[0], reverse=rtl)]
    expected = [wide.text(values, n) for n in ("text_exit", "text_copy_to", "text_move_to", "text_delete", "text_more")]
    base.report("toolbar: exit, copy to, move to, delete and more", labels == expected, f"buttons {labels}")
    base.screenshot(serial, shots, f"{prefix}-toolbar.png")
    more = base.find(nodes, rid="selection_more")
    items = []
    if more is not None:
        before = {(n.text, n.bounds) for n in nodes if n.text}
        base.tap(serial, more)
        after = base.dump(serial)
        items = [n.text for n in after if n.text and (n.text, n.bounds) not in before and n.text not in labels]
        base.screenshot(serial, shots, f"{prefix}-toolbar-more.png")
        base.key(serial, "KEYCODE_BACK")
        time.sleep(1)
    copy_path = wide.text(values, "text_copy_path")
    plugins = items[items.index(copy_path) + 1:] if copy_path in items else []
    base.report("toolbar: More lists the host actions, then the plugin actions flat", bool(items) and items[0] == copy_path,
                f"items {items}, plugin items {plugins}")
    close = base.find(base.dump(serial), rid="selection_close")
    if close is not None:
        base.tap(serial, close)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("serial")
    parser.add_argument("--apk")
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--values", default="values")
    parser.add_argument("--locale")
    parser.add_argument("--steps", default=",".join(STEPS))
    parser.add_argument("--shots")
    parser.add_argument("--prefix", default="p6")
    args = parser.parse_args()
    # Labels and paths of any language go to a console of any code page (-I ignores PYTHONIOENCODING).
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    serial, package, values = args.serial, args.package, args.values
    steps = [s for s in args.steps.split(",") if s in STEPS]
    if args.shots:
        pathlib.Path(args.shots).mkdir(parents=True, exist_ok=True)
    if args.apk:
        out = base.adb(serial, "install", "-r", "-d", args.apk, timeout=300).stdout.decode("utf-8", "replace")
        base.report("install -r -d", "Success" in out, out.strip().splitlines()[-1] if out.strip() else "")

    accelerometer, user_rotation = wide.setting(serial, "accelerometer_rotation"), wide.setting(serial, "user_rotation")
    if not (accelerometer.isdigit() and user_rotation.isdigit()):
        raise SystemExit(f"cannot read the rotation settings of {serial} (offline?): {accelerometer!r} / {user_rotation!r}")
    api = api_level(serial)
    name = prefs_name(serial, package)
    base.shell(serial, f"am force-stop {package}")
    backup = read_prefs(serial, package, name)
    if b"</map>" not in backup:
        raise SystemExit(f"cannot read shared_prefs/{name} of {package}")
    previous_locale = None
    if args.locale and api >= 33:
        locales = base.shell(serial, f"cmd locale get-app-locales {package}")
        previous_locale = re.search(r"\[(.*?)\]", locales).group(1) if "[" in locales else ""
    rtl = bool(args.locale) and args.locale.split("-")[0] in RTL_LANGUAGES
    root = wide.working_directory(serial, package)
    check_dir = f"{root}/p6check"
    print(f"     API {api}, rotation {accelerometer} / {user_rotation}, prefs {name} ({len(backup)} bytes), "
          f"app locales [{previous_locale}], working directory {root}")
    base.shell(serial, f"mkdir -p '{check_dir}' && cd '{check_dir}' && mkdir -p d01 d02 d03"
                       f" && echo '// p6check' > a.js && echo '// p6check' > b.js")
    _, _, density = wide.screen(serial)
    try:
        wide.rotate(serial, 0)
        strings = {}
        if args.locale and api < 33:
            strings[LANGUAGE_KEY] = "key_$_app_language_" + args.locale.lower().replace("-r", "_").replace("-", "_")
        cleared = edit_prefs(backup.decode("utf-8"), remove=CLEARED_KEYS, strings=strings).encode("utf-8")
        base.report("setup: favorites, recent items, tap action and Record folders cleared", write_prefs(serial, package, name, cleared))
        if args.locale and api >= 33:
            base.shell(serial, f"cmd locale set-app-locales {package} --locales {args.locale}")
        base.launch(serial, package)
        time.sleep(4)
        nodes = wide.open_panel(serial)
        home = base.find(nodes, rid="explorer_menu_home")
        if home:
            base.tap(serial, home)
        else:
            base.close_panel(serial)
        base.report("setup: open p6check", base.enter(serial, "p6check"), check_dir)
        if "layout" in steps:
            check_layout(serial, values, density, rtl, args.shots, args.prefix)
        if "state" in steps:
            check_state(serial, values, args.shots, args.prefix)
        if "pages" in steps:
            check_pages(serial, package, values, check_dir, rtl, args.shots, args.prefix)
        if "click" in steps:
            check_click(serial, package, values, args.shots, args.prefix)
        if "pathbar" in steps:
            check_pathbar(serial, root, rtl, args.shots, args.prefix)
        if "toolbar" in steps:
            check_toolbar(serial, values, rtl, args.shots, args.prefix)
    finally:
        if base.adb(serial, "get-state").stdout.decode("utf-8", "replace").strip() != "device":
            base.report("restore", False, f"device offline: restore rotation {accelerometer} / {user_rotation}, the app locale "
                                          f"[{previous_locale}], shared_prefs/{name} and remove {check_dir} by hand")
            return 1
        base.shell(serial, f"settings put system user_rotation {user_rotation}")
        base.shell(serial, f"settings put system accelerometer_rotation {accelerometer}")
        if previous_locale is not None:
            base.shell(serial, f"cmd locale set-app-locales {package} --locales '{previous_locale}'")
        base.report("restore: preferences file as before", write_prefs(serial, package, name, backup))
        base.shell(serial, f"rm -rf '{check_dir}'")
        restored = (wide.setting(serial, "accelerometer_rotation"), wide.setting(serial, "user_rotation"))
        print(f"     restored rotation {restored[0]} / {restored[1]}, app locales "
              f"{base.shell(serial, f'cmd locale get-app-locales {package}') if previous_locale is not None else 'unchanged'}, p6check removed")
    failed = wide.results_failed()
    print(f"{len(base.results) - failed} / {len(base.results)} PASS")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
