"""Device check of the favorites and the recent items of the path menu (docs/explorer/ROADMAP.md P3.1 - P3.5, T5 - T8,
appendix B Q1 / Q3 / Q7; their second-level pages since D17 / T19 - T21, the favorite button since multi-column D5).

    py -3.12 -I tools/explorer/device_path_menu_check.py SERIAL [--apk PATH] [--package org.autojs.autojs6]
        [--wipe-working-dir] [--shots DIR] [--skip-floating]

Preconditions:
  - an emulator or a test device whose system language is English (the expected texts come from
    app/src/{main,app}/res/values/strings.xml), with no Shizuku and no Root granted to AutoJs6;
  - a debug build of AutoJs6 (run-as reads the stored lists), installed or passed with --apk (install -r);
  - the working directory /sdcard/Scripts holds nothing of value: the app data is cleared and the directory is
    removed, which the check refuses unless --wipe-working-dir is given.

Steps (each prints PASS / FAIL with the key values only):
  1. fresh state: clear the app data, grant all files access, notifications and the overlay with commands, create
     Scripts/p3check with the directories d01 - d12 and the file sample.js;
  2. launch, wait for the welcome prompt of the fresh install and tap its "Close" (located in `dumpsys activity top`;
     uiautomator gets no idle state while it shows), open p3check and d01: "Record folders" is off by default, so no
     directory is recorded, and the Recent page (the panel's "Recent" button) shows the empty hint; its menu turns
     "Record folders" on; then each of d01 - d12 is opened and left: the stored recent items keep 10 directories,
     p3check first, the working directory and d01 - d03 not among them;
  3. the Recent page has its title and the newest folders first (screenshot p3-<api>-recent.png); its "Back" returns
     to the home page of the panel;
  4. favorites: the panel's "Add current directory to favorites" button for p3check (it then says "Remove current
     directory from favorites") and "Add to favorites" in the row menus of d05 and sample.js (the menu of a favorite
     then says "Remove from favorites"); the Favorites page lists the three; a tap on sample.js asks what to do (the
     tap action is "Ask" by default), "Open file" opens the editor and records it as a recent file; swiping d05 toward
     the end pins it (a note, first in the stored list and on the page; screenshot p3-<api>-favorites.png); swiping
     sample.js toward the start removes it, "Undo" puts it back, and a second swipe removes it for good;
  5. a removed directory leaves the recent items when the panel opens again, on the Recent page too;
  6. "Move to" of sample.js opens the file chooser; browsing d06 in it (screenshot p3-<api>-file-chooser.png) and
     cancelling with its Cancel button (BACK does not close it) changes no recent item;
  7. More expands and shows the privileged edit backups row with its summary and the "not authorized" reason
     (screenshot p3-<api>-panel-more.png); More > "File explorer settings" opens the settings scrolled to the file
     explorer category (screenshot p3-<api>-settings-focus.png, taken about 0.9 s after the tap while the rows of the
     category flash), the switch "Record recent items" is turned off there: the Recent page lists nothing and says
     why, the stored items are kept; the switch is then turned on again through the same row, and the page lists them;
  8. the floating button's script list (an ExplorerView of the floating menu) records d07 when it is browsed
     (skipped with --skip-floating): the floating button is turned on with the switch of the drawer, the app goes to
     the home screen, and the button is located as the app's small visible APPLICATION_OVERLAY window in
     `dumpsys window windows` (uiautomator does not dump it); the script list is the first item of the expanded menu at
     (31dp, -80dp) from the center of the button (mirrored when the button is docked on the right edge); after
     browsing, the panel of the list is captured (screenshot p3-<api>-floating-recent.png) and the app is force-stopped.

Only the app's own views are tapped (located with read-only uiautomator dumps); no system dialog is answered. The
dump and screenshot files on the device are removed afterwards. Exit code 0 when every step passes.
"""

import argparse
import json
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ElementTree

REPO = pathlib.Path(__file__).resolve().parents[2]
STRINGS = REPO / "app" / "src" / "main" / "res" / "values" / "strings.xml"
APP_STRINGS = REPO / "app" / "src" / "app" / "res" / "values" / "strings.xml"
DUMP = "/data/local/tmp/explorer_path_menu_dump.xml"
SHOT = "/data/local/tmp/explorer_path_menu_shot.png"
BOUNDS = re.compile(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]")

results = []


def adb(serial, *args, timeout=60):
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, timeout=timeout)


def shell(serial, command, timeout=60):
    return adb(serial, "shell", command, timeout=timeout).stdout.decode("utf-8", "replace").strip()


def report(name, passed, detail=""):
    results.append(passed)
    print(f"{'PASS' if passed else 'FAIL'} {name}" + (f" ({detail})" if detail else ""), flush=True)
    return passed


def text_of(name, *args):
    text = "".join(path.read_text(encoding="utf-8") for path in (STRINGS, APP_STRINGS) if path.is_file())
    match = re.search(r'<string name="' + re.escape(name) + r'"[^>]*>(.*?)</string>', text, re.S)
    if not match:
        raise SystemExit(f"string {name} not found in {STRINGS}")
    value = match.group(1).replace(chr(92) + "'", "'").replace(chr(92) + '"', '"').replace("&amp;", "&")
    for index, arg in enumerate(args, 1):
        value = re.sub(r"%" + str(index) + r"\$[sd]", str(arg), value)
    return value


class Node:
    def __init__(self, element):
        # The path row keeps the path on one line with WORD JOINER (U+2060) after each slash.
        self.text = element.get("text", "").replace(chr(0x2060), "")
        self.desc = element.get("content-desc", "")
        self.id = element.get("resource-id", "").rpartition("/")[2]
        self.package = element.get("package", "")
        self.cls = element.get("class", "")
        self.checked = element.get("checked") == "true"
        self.enabled = element.get("enabled") == "true"
        left, top, right, bottom = map(int, BOUNDS.match(element.get("bounds", "[0,0][0,0]")).groups())
        self.bounds = (left, top, right, bottom)
        self.center = ((left + right) // 2, (top + bottom) // 2)


def dump(serial):
    """A read-only dump of the focused window. An empty dump closes the welcome prompt when it shows (see
    [dismiss_welcome]) before the next attempt."""
    for _ in range(3):
        shell(serial, f"uiautomator dump {DUMP}", timeout=60)
        xml = adb(serial, "exec-out", "cat", DUMP).stdout.decode("utf-8", "replace")
        shell(serial, f"rm -f {DUMP}")
        if "<" in xml:
            try:
                return [Node(e) for e in ElementTree.fromstring(xml[xml.find("<"):]).iter("node")]
            except ElementTree.ParseError:
                pass
        welcome = view_center(serial, "snackbar_action_two")
        if welcome:
            print(f"     welcome prompt closed late at {welcome}")
            shell(serial, f"input tap {welcome[0]} {welcome[1]}")
        time.sleep(1)
    return []


def find(nodes, text=None, rid=None, contains=False):
    for node in nodes:
        if rid is not None and node.id != rid:
            continue
        if text is not None and not (text in node.text if contains else node.text == text):
            continue
        return node
    return None


def wait_node(serial, timeout=20, **kwargs):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        node = find(dump(serial), **kwargs)
        if node:
            return node
        time.sleep(1)
    return None


def wait_for(serial, predicate, timeout=20):
    """The first node of a dump that matches [predicate], dumping again until [timeout] (a dump can come back empty
    while an animation or a toast keeps the window from getting idle)."""
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        node = next((n for n in dump(serial) if predicate(n)), None)
        if node:
            return node
        time.sleep(1)
    return None


def tap(serial, node, long=False):
    x, y = node.center
    if long:
        shell(serial, f"input swipe {x} {y} {x} {y} 900")
    else:
        shell(serial, f"input tap {x} {y}")
    time.sleep(1.2)


def tap_text(serial, text, long=False, timeout=20, contains=False):
    node = wait_node(serial, timeout=timeout, text=text, contains=contains)
    if node is None:
        return False
    tap(serial, node, long)
    return True


def key(serial, code):
    shell(serial, f"input keyevent {code}")
    time.sleep(1.2)


def screenshot(serial, folder, name):
    if folder is None:
        return
    data = b""
    for _ in range(3):
        shell(serial, f"screencap -p {SHOT}")
        data = adb(serial, "exec-out", "cat", SHOT).stdout
        shell(serial, f"rm -f {SHOT}")
        if data:
            break
        time.sleep(1)
    path = pathlib.Path(folder) / name
    path.write_bytes(data)
    print(f"     screenshot {path.name} ({len(data) // 1024} KiB)")


def stored(serial, package, name):
    """The JSON list a preference of the explorer stores (debug builds only: run-as)."""
    xml = shell(serial, f"run-as {package} sh -c 'cat shared_prefs/*.xml'")
    match = re.search(r'<string name="key_\$_explorer_' + name + r'">(.*?)</string>', xml, re.S)
    if not match:
        return []
    raw = match.group(1).replace("&quot;", '"').replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
    try:
        return json.loads(raw)
    except ValueError:
        return []


def recent_paths(serial, package, directories=True):
    return [entry.get("path") for entry in stored(serial, package, "recent_items") if bool(entry.get("directory")) == directories]


def favorite_entries(serial, package):
    return [(entry.get("path"), entry.get("name")) for entry in stored(serial, package, "favorites")]


def short(paths, root):
    return [p[len(root) + 1:] if p and p.startswith(root + "/") else p for p in paths]


def launcher_component(serial, package):
    out = shell(serial, f"cmd package query-activities --brief -a android.intent.action.MAIN "
                        f"-c android.intent.category.LAUNCHER {package}")
    components = [line.strip() for line in out.splitlines() if line.strip().startswith(package + "/")]
    preferred = [c for c in components if "leakcanary" not in c]
    return (preferred or components or [None])[0]


def launch(serial, package):
    component = launcher_component(serial, package)
    if component is None:
        raise SystemExit(f"no launcher activity of {package}")
    shell(serial, f"am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -f 0x10200000 -n {component}")


VIEW_LINE = re.compile(r"^(\s*)\S+\{[0-9a-f]+ (\S)\S* \S+ (-?\d+),(-?\d+)-(-?\d+),(-?\d+)(?: #[0-9a-f]+ (?:app|[\w.]+):id/(\w+))?")


def view_center(serial, view_id):
    """The center of the visible view [view_id] on the screen, from the view tree of `dumpsys activity top` (read only;
    it works while uiautomator cannot get an idle state): the offsets of the ancestors are added up."""
    stack, found = [], None
    for line in shell(serial, "dumpsys activity top", timeout=60).splitlines():
        match = VIEW_LINE.match(line)
        if not match:
            continue
        indent = len(match.group(1))
        while stack and stack[-1][0] >= indent:
            stack.pop()
        base_left, base_top, base_visible = stack[-1][1:] if stack else (0, 0, True)
        left, top, right, bottom = (int(match.group(i)) for i in range(3, 7))
        visible = base_visible and match.group(2) == "V"
        stack.append((indent, base_left + left, base_top + top, visible))
        if match.group(7) == view_id and visible and right > left:
            found = (base_left + (left + right) // 2, base_top + (top + bottom) // 2)
    return found


def dismiss_welcome(serial, timeout=60):
    """The welcome prompt of a fresh install shows some seconds after the launch (more than 18 s on a busy host) and
    stays until one of its actions is tapped; uiautomator cannot get an idle state while it is shown (a dump returns
    nothing after about 37 s). Its "Close" action (snackbar_action_two), found in the view tree of
    `dumpsys activity top`, is tapped, which marks it done. A dump that succeeds before the prompt shows proves nothing:
    returning on it left the prompt in place and failed step 2 with walked=0, so the prompt is waited for until
    [timeout]; [dump] also closes it when it shows later."""
    deadline = time.monotonic() + timeout
    closed = False
    while time.monotonic() < deadline:
        center = view_center(serial, "snackbar_action_two")
        if center:
            shell(serial, f"input tap {center[0]} {center[1]}")
            closed = True
            time.sleep(1.5)
        elif closed:
            break
        else:
            time.sleep(1)
    return closed and bool(dump(serial))


def current_name(nodes):
    """The name of the current directory: the rightmost segment of the path bar (it scrolls to its end)."""
    bar = find(nodes, rid="explorer_path_bar")
    if bar is None:
        return ""
    left, top, right, bottom = bar.bounds
    segments = [n for n in nodes if n.text and left <= n.center[0] <= right and top <= n.center[1] <= bottom]
    return max(segments, key=lambda n: n.bounds[0]).text if segments else ""


def panel_shown(nodes):
    return any(n.id.startswith("explorer_menu_") for n in nodes)


def open_panel(serial):
    """Opens the panel at its home page; the nodes of the panel, or [] when it did not open. The panel stays open while
    the settings it links to are shown, and a dump then lists the panel only (no path bar): an open panel is taken as
    it is, a second-level page left first."""
    nodes = dump(serial)
    if panel_shown(nodes):
        back = find(nodes, rid="explorer_shortcut_back")
        if back is None:
            return nodes
        tap(serial, back)
        if wait_node(serial, timeout=8, rid="explorer_menu_favorites") is not None:
            return dump(serial)
    node = wait_node(serial, rid="explorer_path_more")
    if node is None:
        return []
    tap(serial, node)
    deadline = time.monotonic() + 15
    while time.monotonic() < deadline:
        nodes = dump(serial)
        if panel_shown(nodes):
            return nodes
        time.sleep(1)
    return []


def close_panel(serial):
    """Closes the panel; BACK may first leave a second-level page."""
    for _ in range(3):
        if not panel_shown(dump(serial)):
            return
        key(serial, "KEYCODE_BACK")


def reveal(serial, text=None, rid=None, area=None, attempts=5):
    """Finds the node [text] / [rid]; when it is not shown, scrolls the view [area] (default: the whole window) down,
    then back up, until it shows."""
    for direction in (1, -1):
        for _ in range(attempts):
            nodes = dump(serial)
            node = find(nodes, text=text, rid=rid)
            if node:
                return node
            box = find(nodes, rid=area) if area else (nodes[0] if nodes else None)
            if box is None:
                return None
            left, top, right, bottom = box.bounds
            x, near, far = (left + right) // 2, top + (bottom - top) // 4, bottom - (bottom - top) // 4
            start, end = (far, near) if direction == 1 else (near, far)
            shell(serial, f"input swipe {x} {start} {x} {end} 500")
            time.sleep(1)
    return None


LIST = "explorer_item_list"


def enter(serial, name):
    """Opens the directory row [name] of the list and waits until the path bar ends with it."""
    row = reveal(serial, text=name, rid="name", area=LIST)
    if row is None:
        return False
    tap(serial, row)
    deadline = time.monotonic() + 15
    while time.monotonic() < deadline:
        if current_name(dump(serial)) == name:
            return True
        time.sleep(1)
    return False


def covered(node, cover):
    """Whether the center of [node] lies within the bounds of [cover]."""
    x, y = node.center
    left, top, right, bottom = cover.bounds
    return left <= x <= right and top <= y <= bottom


def row_menu(serial, name, action, tap_action=True):
    """Taps the options button of the list row [name], then [action] in its menu (or only looks for it)."""
    row = reveal(serial, text=name, rid="name", area=LIST)
    if row is None:
        return False
    more = []
    for _ in range(3):
        nodes = dump(serial)
        row = find(nodes, text=name, rid="name") or row
        more = [n for n in nodes if n.id == "more" and n.bounds[1] <= row.center[1] <= n.bounds[3]]
        fab = find(nodes, rid="fab")
        if not more or fab is None or not covered(more[0], fab):
            break
        # The options button of the last row lies under the floating button, which then opens its own menu. The button
        # hides only while the list scrolls toward its end (ScrollAwareFABBehavior), and a list at its end does not
        # scroll that way: move it back a little first, then forward to the end again.
        box = find(nodes, rid=LIST)
        if box is None:
            break
        left, top, right, bottom = box.bounds
        x, height = (left + right) // 2, bottom - top
        shell(serial, f"input swipe {x} {top + height // 3} {x} {top + height // 2} 400")
        time.sleep(0.8)
        shell(serial, f"input swipe {x} {top + height * 2 // 3} {x} {top + height // 6} 400")
        time.sleep(1.2)
    if not more:
        return False
    tap(serial, more[0])
    if not tap_action:
        return wait_node(serial, timeout=8, text=action) is not None
    return tap_text(serial, action)


def panel_tap(serial, text, long=False):
    """Taps (or long-presses) the panel row [text], scrolling the panel to it."""
    node = reveal(serial, text=text)
    if node is None:
        return False
    tap(serial, node, long)
    return True


def stored_bool(serial, package, name):
    """A switch of the explorer as stored (debug builds only: run-as); false while it was never written."""
    xml = shell(serial, f"run-as {package} sh -c 'cat shared_prefs/*.xml'")
    match = re.search(r'<boolean name="key_\$_explorer_' + name + r'" value="(\w+)"', xml)
    return bool(match) and match.group(1) == "true"


def same_name(text, name):
    """Whether the row text [text] names [name]: rows of scripts may leave out the extension."""
    return text == name or text == name.rsplit(".", 1)[0]


def open_page(serial, rid):
    """Opens the panel and the second-level page of the navigation button [rid] (explorer_menu_favorites or
    explorer_menu_recent); the nodes of the page, or [] when it did not open."""
    nodes = open_panel(serial)
    button = find(nodes, rid=rid)
    if button is None:
        return []
    tap(serial, button)
    deadline = time.monotonic() + 10
    while time.monotonic() < deadline:
        nodes = dump(serial)
        if find(nodes, rid="explorer_shortcut_title"):
            return nodes
        time.sleep(1)
    return []


def page_rows(nodes):
    """The names of the rows the page shows, top to bottom (".js" left out)."""
    box = find(nodes, rid="explorer_shortcut_list")
    if box is None:
        return []
    left, top, right, bottom = box.bounds
    names = [n for n in nodes if n.id == "name" and n.text and left <= n.center[0] <= right and top <= n.center[1] <= bottom]
    return [n.text.removesuffix(".js") for n in sorted(names, key=lambda n: n.center[1])]


def page_row(serial, name):
    nodes = dump(serial)
    box = find(nodes, rid="explorer_shortcut_list")
    if box is None:
        return None, None
    left, top, right, bottom = box.bounds
    row = next((n for n in nodes if n.id == "name" and same_name(n.text, name)
                and left <= n.center[0] <= right and top <= n.center[1] <= bottom), None)
    return row, box


def page_tap(serial, name):
    row, _ = page_row(serial, name)
    if row is None:
        return False
    tap(serial, row)
    return True


def swipe_row(serial, name, toward_end):
    """Swipes the row [name] of the page across most of its width, toward the end (pin) or the start (remove); the
    screen is left-to-right (English). Both ends keep 12 % of the width from the edges of the list: with gesture
    navigation a swipe that starts within about 24dp of the edge of the screen is the system back gesture, which
    closed the panel instead of removing the row."""
    row, box = page_row(serial, name)
    if row is None:
        return False
    left, _, right, _ = box.bounds
    width = right - left
    start, end = left + width * 12 // 100, right - width * 12 // 100
    if not toward_end:
        start, end = end, start
    shell(serial, f"input swipe {start} {row.center[1]} {end} {row.center[1]} 300")
    time.sleep(1.2)
    return True


def page_overflow(serial, item):
    """Taps [item] in the overflow menu of the page."""
    button = wait_node(serial, timeout=8, rid="explorer_shortcut_overflow")
    if button is None:
        return False
    tap(serial, button)
    return tap_text(serial, item, timeout=8)


def page_back(serial):
    """Taps "Back" of the page and waits for the home page of the panel."""
    button = find(dump(serial), rid="explorer_shortcut_back")
    if button is None:
        return False
    tap(serial, button)
    return wait_node(serial, timeout=8, rid="explorer_menu_favorites") is not None


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("serial")
    parser.add_argument("--apk", help="install this APK first (install -r)")
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--wipe-working-dir", action="store_true", help="allow removing an existing /sdcard/Scripts")
    parser.add_argument("--shots", help="save screenshots to this directory")
    parser.add_argument("--skip-floating", action="store_true", help="skip the floating script list step")
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    serial, package = args.serial, args.package
    if args.shots:
        pathlib.Path(args.shots).mkdir(parents=True, exist_ok=True)

    api = int(shell(serial, "getprop ro.build.version.sdk") or 0)
    scripts = "/storage/emulated/0/Scripts"
    check = f"{scripts}/p3check"
    print(f"device {serial} api={api}")
    if api < 30:
        raise SystemExit("API 30+ is expected (all files access by appops)")

    # 1. Fresh state.
    if args.apk:
        installed = adb(serial, "install", "-r", args.apk, timeout=300)
        report("install", installed.returncode == 0, installed.stdout.decode("utf-8", "replace").strip().splitlines()[-1])
    if shell(serial, f"[ -d '{scripts}' ] && echo yes") == "yes" and not args.wipe_working_dir:
        report("precondition", False, f"{scripts} exists; pass --wipe-working-dir to allow removing it")
        return 1
    shell(serial, f"am force-stop {package}")
    cleared = shell(serial, f"pm clear {package}")
    shell(serial, f"appops set {package} MANAGE_EXTERNAL_STORAGE allow")
    shell(serial, f"appops set {package} SYSTEM_ALERT_WINDOW allow")
    if api >= 33:
        shell(serial, f"pm grant {package} android.permission.POST_NOTIFICATIONS")
    dirs = [f"d{i:02d}" for i in range(1, 13)]
    shell(serial, f"rm -rf '{scripts}' && mkdir -p " + " ".join(f"'{check}/{d}'" for d in dirs)
          + f" && echo 'toast(1)' > '{check}/sample.js'")
    report("fresh state", cleared == "Success" and shell(serial, f"ls '{check}' | wc -l") == "13", f"pm clear={cleared}")

    # 2. Recent folders: off by default (only files are recorded), turned on through the menu of the Recent page, then
    #    p3check, d01 - d12 and back each time.
    launch(serial, package)
    time.sleep(3)
    welcome_closed = dismiss_welcome(serial)
    entered = enter(serial, "p3check")
    if enter(serial, "d01"):
        key(serial, "KEYCODE_BACK")
    off_by_default = not stored_bool(serial, package, "recent_records_directories") and recent_paths(serial, package) == []
    nodes = open_page(serial, "explorer_menu_recent")
    empty_hint = find(nodes, rid="explorer_shortcut_empty", text=text_of("text_explorer_recent_empty_hint")) is not None
    switched_on = page_overflow(serial, text_of("text_explorer_recent_records_directories")) and stored_bool(serial, package, "recent_records_directories")
    close_panel(serial)
    report("recent folders off by default, on through the page menu", entered and off_by_default and empty_hint and switched_on,
           f"welcome closed={welcome_closed}, nothing recorded while off={off_by_default}, empty hint={empty_hint}, switched on={switched_on}")
    walked = 0
    for name in dirs:
        if enter(serial, name):
            walked += 1
        key(serial, "KEYCODE_BACK")
        if current_name(dump(serial)) != "p3check":
            break
    recent = short(recent_paths(serial, package), scripts)
    expected = ["p3check"] + [f"p3check/{d}" for d in reversed(dirs[3:])]
    report("recent keeps 10 directories", walked == 12 and recent == expected,
           f"walked={walked}, stored={len(recent)}: {', '.join(recent[:3])} ... {', '.join(recent[-2:])}")

    # 3. The Recent page: its title and the newest folders first; "Back" returns to the home page of the panel.
    nodes = open_page(serial, "explorer_menu_recent")
    title = find(nodes, rid="explorer_shortcut_title")
    rows = page_rows(nodes)
    screenshot(serial, args.shots, f"p3-api{api}-recent.png")
    went_back = page_back(serial)
    report("recent page", title is not None and title.text == text_of("text_explorer_recent") and rows[:5] == ["p3check", "d12", "d11", "d10", "d09"] and went_back,
           f"title={title.text if title else None}, rows={rows[:5]}, back to the home page={went_back}")
    close_panel(serial)

    # 4. Favorites: the button of the panel and the row menus add, the menus then say remove; the Favorites page lists
    #    them, a tap on a file asks and opens it, swiping toward the end pins, toward the start removes (with undo).
    nodes = open_panel(serial)
    action = find(nodes, rid="explorer_menu_add_favorite")
    added = action is not None and action.desc == text_of("text_explorer_favorite_current")
    if added:
        tap(serial, action)
        action = find(dump(serial), rid="explorer_menu_add_favorite")
        added = action is not None and action.desc == text_of("text_explorer_unfavorite_current")
    close_panel(serial)
    added_d05 = row_menu(serial, "d05", text_of("text_add_to_favorites"))
    added_file = row_menu(serial, "sample.js", text_of("text_add_to_favorites"))
    favorites = short([p for p, _ in favorite_entries(serial, package)], scripts)
    report("favorites added", added and added_d05 and added_file and sorted(favorites) == ["p3check", "p3check/d05", "p3check/sample.js"],
           f"panel button={added}, d05 menu={added_d05}, sample.js menu={added_file}, stored={favorites}")
    toggles = row_menu(serial, "d05", text_of("text_remove_from_favorites"), tap_action=False)
    key(serial, "KEYCODE_BACK")
    report("menu of a favorite says remove", toggles)

    nodes = open_page(serial, "explorer_menu_favorites")
    rows = page_rows(nodes)
    listed = sorted(rows) == ["d05", "p3check", "sample"]
    asked = page_tap(serial, "sample.js")
    question = wait_node(serial, timeout=8, text=text_of("text_explorer_click_action_ask_hint")) is not None
    opened = question and tap_text(serial, text_of("text_explorer_click_action_open_file"), timeout=5)
    time.sleep(2.5)
    top = shell(serial, "dumpsys activity activities | grep -m1 topResumedActivity")
    files = short(recent_paths(serial, package, directories=False), scripts)
    activity = top.rpartition("/")[2].split()[0].split("}")[0] if "/" in top else top
    report("favorites page lists them, a file asks and opens", listed and asked and opened and "EditActivity" in top and files == ["p3check/sample.js"],
           f"rows={rows}, asked={question}, top={activity}, recent files={files}")
    for _ in range(3):
        if "MainActivity" in shell(serial, "dumpsys activity activities | grep -m1 topResumedActivity"):
            break
        key(serial, "KEYCODE_BACK")

    open_page(serial, "explorer_menu_favorites")
    pinned = swipe_row(serial, "d05", toward_end=True)
    pinned_note = wait_node(serial, timeout=5, text=text_of("text_explorer_shortcut_pinned", "d05")) is not None
    entries = stored(serial, package, "favorites")
    first = short([entries[0].get("path")], scripts)[0] if entries else None
    rows = page_rows(dump(serial))
    report("swipe toward the end pins", pinned and pinned_note and first == "p3check/d05" and bool(entries[0].get("pinned")) and rows[:1] == ["d05"],
           f"note={pinned_note}, stored first={first} pinned={bool(entries and entries[0].get('pinned'))}, rows={rows}")
    screenshot(serial, args.shots, f"p3-api{api}-favorites.png")
    # The note of the pin lies over the last row of the short page for 5 s, and a swipe there dismisses the note instead
    # of removing the row: wait until it has gone (a dump comes back empty while it slides).
    pinned_text = text_of("text_explorer_shortcut_pinned", "d05")
    deadline = time.monotonic() + 10
    while time.monotonic() < deadline:
        nodes = dump(serial)
        if nodes and find(nodes, text=pinned_text) is None:
            break
        time.sleep(0.5)
    removed = swipe_row(serial, "sample.js", toward_end=False)
    # The note offers "Undo" for 5 s and a dump takes 1 - 3 s on a busy emulator: "Undo" is tapped from the dump that
    # shows the note, which also shows the page without the row, and the stored list is read afterwards.
    note_text = text_of("text_explorer_shortcut_removed", "sample.js")
    undo_texts = {text_of("text_undo"), text_of("text_undo").upper()}
    removed_note = undone = gone = False
    deadline = time.monotonic() + 5
    while time.monotonic() < deadline:
        nodes = dump(serial)
        if find(nodes, text=note_text) is not None:
            removed_note = True
            gone = "sample" not in page_rows(nodes)
            action = next((n for n in nodes if n.text in undo_texts), None)
            if action is not None:
                tap(serial, action)
                undone = True
            break
        time.sleep(0.3)
    after_undo = len(favorite_entries(serial, package))
    removed_again = swipe_row(serial, "sample.js", toward_end=False)
    time.sleep(6)
    order = short([p for p, _ in favorite_entries(serial, package)], scripts)
    report("swipe toward the start removes, undo puts it back", removed and removed_note and gone and undone and after_undo == 3
           and removed_again and order == ["p3check/d05", "p3check"],
           f"note={removed_note}, row gone={gone}, undo={undone} -> stored {after_undo} -> {order}")
    close_panel(serial)

    # 5. A removed directory leaves the recent items when the panel opens.
    shell(serial, f"rm -rf '{check}/d12'")
    open_page(serial, "explorer_menu_recent")
    deadline = time.monotonic() + 8
    recent, rows = [], []
    while time.monotonic() < deadline:
        recent = short(recent_paths(serial, package), scripts)
        rows = page_rows(dump(serial))
        if "p3check/d12" not in recent and "d12" not in rows and "d11" in rows:
            break
        time.sleep(1)
    report("removed directory pruned", "p3check/d12" not in recent and len(recent) == 9 and "d12" not in rows and "p3check" in rows and "d11" in rows,
           f"stored={len(recent)}, rows={rows[:5]}")
    close_panel(serial)

    # 6. The file chooser ("Move to") records nothing.
    before = recent_paths(serial, package) + recent_paths(serial, package, directories=False)
    chooser = row_menu(serial, "sample.js", text_of("text_move_to"))
    time.sleep(1.5)
    browsed = chooser and tap_text(serial, "d06", timeout=8)
    time.sleep(2)
    screenshot(serial, args.shots, f"p3-api{api}-file-chooser.png")
    # The chooser has a path bar and a list of its own, and BACK does not close it (FileChooserDialogBuilder sets
    # cancelable(false)): its Cancel button does. Leaving it open made step 7 run inside the chooser and step 8 fail.
    closed = False
    for _ in range(4):
        nodes = dump(serial)
        if find(nodes, rid="md_title", text=text_of("text_move_to")) is None and current_name(nodes) == "p3check":
            closed = True
            break
        cancel = find(nodes, rid="md_buttonDefaultNegative")
        if cancel:
            tap(serial, cancel)
        else:
            key(serial, "KEYCODE_BACK")
    after = recent_paths(serial, package) + recent_paths(serial, package, directories=False)
    report("file chooser records nothing", chooser and browsed and closed and before == after
           and shell(serial, f"ls '{check}/sample.js'") != "",
           f"chooser={chooser}, browsed d06={browsed}, cancelled={closed}, stored {len(before)} -> {len(after)}")

    # 7. More: the privileged backups row (P3.6), the settings link (Q1) and the switch (Q7): while it is off the Recent
    #    page shows why and lists nothing, and the stored items are kept.
    open_panel(serial)
    expanded = find(dump(serial), text=text_of("text_privileged_backups")) is not None or panel_tap(serial, text_of("text_explorer_more"))
    backups = reveal(serial, text=text_of("text_privileged_backups"))
    nodes = dump(serial)
    reason = find(nodes, text=text_of("text_privileged_backups_unavailable"), contains=True)
    summary = find(nodes, text=text_of("text_privileged_backups_summary"), contains=True)
    settings_row = reveal(serial, text=text_of("text_explorer_file_manager_settings"))
    screenshot(serial, args.shots, f"p3-api{api}-panel-more.png")
    report("privileged backups row", expanded and backups is not None and reason is not None and summary is not None,
           f"row={backups is not None}, summary={summary is not None}, not authorized reason={reason is not None}")
    opened = settings_row is not None
    if opened:
        # The rows of the category flash for about 1.6 s: the screenshot is taken while they do.
        shell(serial, f"input tap {settings_row.center[0]} {settings_row.center[1]}")
        time.sleep(0.9)
    switch_title = text_of("text_record_explorer_recent_history")
    screenshot(serial, args.shots, f"p3-api{api}-settings-focus.png")
    time.sleep(1.5)
    nodes = dump(serial)
    title = find(nodes, text=switch_title)
    report("settings scrolled to the file explorer category", opened and title is not None,
           f"opened={opened}, switch shown without scrolling={title is not None}")
    switched = title is not None and (tap(serial, title) or True)
    key(serial, "KEYCODE_BACK")
    nodes = open_page(serial, "explorer_menu_recent")
    disabled_hint = find(nodes, rid="explorer_shortcut_empty", text=text_of("text_explorer_recent_disabled_hint")) is not None
    hidden = page_rows(nodes) == []
    kept = len(recent_paths(serial, package)) == 9
    report("switch off: the Recent page says why, the items are kept", switched and disabled_hint and hidden and kept,
           f"hint={disabled_hint}, no rows={hidden}, kept={kept}")
    page_back(serial)
    settings_row = reveal(serial, text=text_of("text_explorer_file_manager_settings"))
    if settings_row:
        tap(serial, settings_row)
        tap_text(serial, switch_title)
        key(serial, "KEYCODE_BACK")
    rows = page_rows(open_page(serial, "explorer_menu_recent"))
    report("switch on lists the recent items again", "p3check" in rows, f"rows={rows[:4]}")
    close_panel(serial)

    # 8. The floating script list records.
    if not args.skip_floating:
        floating_check(serial, package, scripts, args.shots, api)

    print(f"{sum(results)}/{len(results)} passed")
    return 0 if all(results) else 1


OVERLAY_BLOCK = re.compile(r"Window #\d+ Window\{[0-9a-f]+ u0 ([^}]*)\}:(.*?)(?=Window #\d+ Window|\Z)", re.S)
FRAME = re.compile(r" frame=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]")


def floating_ball(serial, package):
    """The center of the floating button: the small visible overlay window of the app in `dumpsys window windows`
    (uiautomator does not dump overlay windows that cannot take focus)."""
    for match in OVERLAY_BLOCK.finditer(shell(serial, "dumpsys window windows", timeout=60)):
        name, body = match.groups()
        frame = FRAME.search(body)
        if name != package or "ty=APPLICATION_OVERLAY" not in body or "isVisible=true" not in body or not frame:
            continue
        left, top, right, bottom = map(int, frame.groups())
        if 0 < right - left < 400 and 0 < bottom - top < 400:
            return max((left + right) // 2, 10), (top + bottom) // 2
    return None


def floating_check(serial, package, scripts, shots, api):
    """Shows the floating button through the drawer switch, opens its script list and browses p3check/d07 (Q3 (b)).
    The script list is the first item of the expanded menu, measured at (31dp, -80dp) from the center of the button
    docked on the left edge (mirrored on the right edge); the list dialog itself takes focus and is dumped as usual."""
    before = short(recent_paths(serial, package), scripts)
    for _ in range(3):
        if "MainActivity" in shell(serial, "dumpsys activity activities | grep -m1 topResumedActivity"):
            break
        key(serial, "KEYCODE_BACK")
    # A single dump right after the panel closed came back empty once (drawer switch=False): retry for a while.
    drawer = wait_for(serial, lambda n: "drawer" in n.desc.lower())
    if drawer is None:
        screenshot(serial, shots, f"p3-api{api}-debug-floating.png")
        print("     focus: " + shell(serial, "dumpsys window | grep -m2 -E 'mCurrentFocus|mFocusedApp'").replace("\n", " | "))
        print("     uiautomator: " + shell(serial, f"uiautomator dump {DUMP} 2>&1; rm -f {DUMP}", timeout=90).replace("\n", " | "))
        print("     snackbar: " + str(view_center(serial, "snackbar_text")))
    toggled = False
    if drawer:
        tap(serial, drawer)
        row = reveal(serial, text=text_of("text_floating_button"))
        switch = row and wait_for(serial, lambda n: n.id == "sw" and abs(n.center[1] - row.center[1]) < 60, timeout=10)
        if switch:
            tap(serial, switch)
            toggled = True
    key(serial, "KEYCODE_BACK")
    key(serial, "KEYCODE_HOME")
    time.sleep(2)
    ball = floating_ball(serial, package)
    opened = False
    if ball:
        density = int(re.search(r"(\d+)", shell(serial, "wm density")).group(1)) / 160
        width = int(re.search(r"(\d+)x", shell(serial, "wm size")).group(1))
        dx, dy = round(31 * density), round(-80 * density)
        if ball[0] > width // 2:
            dx = -dx
        shell(serial, f"input tap {ball[0]} {ball[1]}")
        time.sleep(1.5)
        shell(serial, f"input tap {ball[0] + dx} {ball[1] + dy}")
        time.sleep(2.5)
        opened = enter(serial, "p3check") and enter(serial, "d07")
        time.sleep(1.5)
    after = short(recent_paths(serial, package), scripts)
    report("floating script list records", toggled and ball is not None and opened and after[:2] == ["p3check/d07", "p3check"],
           f"drawer switch={toggled}, button={ball}, browsed={opened}, newest {before[:1]} -> {after[:2]}")
    if opened and open_panel(serial):
        time.sleep(1)
        screenshot(serial, shots, f"p3-api{api}-floating-recent.png")
        close_panel(serial)
    for _ in range(3):
        key(serial, "KEYCODE_BACK")
    shell(serial, f"am force-stop {package}")


if __name__ == "__main__":
    sys.exit(main())
