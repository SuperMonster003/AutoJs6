"""Device check of the file and directory menus of the file manager (docs/explorer/ROADMAP.md P7.1 - P7.5, D15, D20,
D21, T23 - T25, appendix B Q18).

    py -3.12 -I tools/explorer/device_menu_check.py SERIAL [--package org.autojs.autojs6] [--values values-zh]
        [--plugins archive,autojs4] [--archive-title "3-Stack Archive"] [--backups] [--columns4] [--no-drag]
        [--shots DIR] [--prefix p7-tablet] [--groups P7A,P7B]

Preconditions: a debug build with the P7 changes installed (run-as reads the settings), all files access granted, no
system dialog pending, and --values naming the res/values directory of the language the app shows (values-zh for a
Simplified Chinese device). --plugins names the plugins installed on the device whose menus are expected: "archive"
(3-Stack Archive, a catalog without menuGroupLabel, so its menu is named after the plugin) and "autojs4" (AutoJs4
Runtime); a plugin not named is expected to be absent from the menus ("autojs4": no AutoJs4 entry at all). --groups
names the two groups the check creates (P7A and P7B below); a Pinyin keyboard keeps letters typed after a digit in its
composition, so give such a device digit-only names (for example 7701,7702).

Steps (each prints PASS / FAIL with the key values only):
  1. setup: create <working directory>/p7check (d01, proj with project.json and main.js, f01.js, f02.txt), launch, go
     home through the path menu and open p7check; a stored menu layout is not expected (the check stops otherwise);
  2. file menu of f01.js: "More" is the last first-level entry; "Version history", "Send" and "Open with other apps"
     are not first-level entries; no "Install AutoJs4 Runtime" entry; the plugin menus of --plugins are present (and
     "AutoJs4" absent without "autojs4"); "More" lists those three and "Customize menu items" (screenshots
     <prefix>-file-menu.png, <prefix>-file-more.png; with plugins <prefix>-file-autojs4.png, <prefix>-file-archive.png);
  3. directory menu of d01: "More" is last and lists "Customize menu items"; the project directory "proj" lists the
     AutoJs4 menu only with "autojs4" (screenshot <prefix>-dir-menu.png);
  4. "Customize menu items" from the file menu: the page lists "More" as a preset group (and the plugin rows with their
     source) (<prefix>-customize.png); a new group P7A with a subgroup P7B (options menu and row menu), "Rename"
     moved into P7B and "Copy path" into P7A ("Move to"), "Delete" hidden with its switch (<prefix>-customize-edited.png);
     the stored layout holds both groups; the file menu then shows P7A (with "Copy path" and P7B) in place of the three
     items, and P7A > P7B > "Rename" opens the rename dialog: three menu levels (<prefix>-three-level.png);
     without --no-drag, a long-press drag of the first row two rows down changes the stored order;
  5. the settings entry: panel > More > File explorer settings lists "Customize menu items" (<prefix>-settings-entry.png),
     which opens the page; "Use default" in its options menu, confirmed, removes the stored layout and the file menu is
     the default one again;
  6. --backups: the privileged edit backups dialog (panel > More): the state of the panel row (authorized or not), no
     neutral or negative button, its "More" menu of the title bar lists "Refresh", "Retention" and "Clean old backups",
     the body text starts 24dp from the dialog edge, and "Retention" opens the policy dialog with the same inset
     (<prefix>-backups.png, <prefix>-backups-options.png, <prefix>-backups-policy.png);
  7. --columns4 (appendix B Q18 (b)): portrait 4 columns (stored through run-as while the app is stopped); a directory
     row whose icon is hidden has a 36dp more button, any other row keeps its width (<prefix>-columns4.png).

Only the app's own views are tapped (located with read-only uiautomator dumps); no system dialog is answered. Restored
at the end: the menu layout (none stored), the column settings (as before), p7check, and the dump and screenshot files
on the device. Exit code 0 when every step passes.
"""

import argparse
import json
import pathlib
import re
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import device_path_menu_check as base  # noqa: E402
import device_wide_layout_check as wide  # noqa: E402

LAYOUT = re.compile(r'<string name="key_\$_explorer_menu_customization">(.*?)</string>', re.S)
COLUMNS = re.compile(r'<string name="key_\$_explorer_columns_(portrait|landscape)">key_\$_explorer_columns_(\w+)</string>')
OVERFLOW = ("More options", "更多选项", "更多選項", "その他のオプション", "옵션 더보기")


def prefs(serial, package):
    return base.shell(serial, f"run-as {package} sh -c 'cat shared_prefs/*.xml'")


def stored_layout(serial, package):
    match = LAYOUT.search(prefs(serial, package))
    if not match:
        return None
    raw = match.group(1).replace("&quot;", '"').replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
    try:
        return json.loads(raw)
    except ValueError:
        return raw


def remove_prefs(serial, package, pattern):
    """Removes the preference lines matching [pattern] (the app is stopped first; debug builds only)."""
    base.shell(serial, f"am force-stop {package}")
    for name in base.shell(serial, f"run-as {package} sh -c 'grep -l {pattern} shared_prefs/*.xml'").split():
        base.shell(serial, f"run-as {package} sed -i /{pattern}/d {name}")


def put_columns(serial, package, values):
    """Stores the column settings [values] ({orientation: "auto" / "1" - "4"}) in the main preferences file."""
    remove_prefs(serial, package, "explorer_columns_")
    name = base.shell(serial, f"run-as {package} sh -c 'grep -l key_\\$_working_directory shared_prefs/*.xml'").split()
    if not name:
        return False
    for orientation, value in values.items():
        line = f'    <string name="key_$_explorer_columns_{orientation}">key_$_explorer_columns_{value}</string>'
        base.shell(serial, f"run-as {package} sed -i 's#</map>#{line}\\n</map>#' {name[0]}")
    return dict(COLUMNS.findall(prefs(serial, package))) == values


def popup_list(nodes):
    """The list of the open popup menu (the menu rows of the customization page are in a RecyclerView instead)."""
    lists = [n for n in nodes if n.cls.endswith("ListView")]
    return lists[-1] if lists else None


def entry_nodes(nodes):
    """The entry nodes of the open popup menu, top to bottom: TextViews with id "title" inside its list (the toolbar
    title has the same id)."""
    box = popup_list(nodes)
    if box is None:
        return []
    left, top, right, bottom = box.bounds
    items = [n for n in nodes if n.id == "title" and n.text and n.cls.endswith("TextView")
             and left <= n.center[0] <= right and top <= n.center[1] <= bottom]
    return sorted(items, key=lambda n: n.bounds[1])


def popup_items(nodes):
    return [n.text for n in entry_nodes(nodes)]


def swipe_list(serial, box, down=True):
    left, top, right, bottom = box.bounds
    x, near, far = (left + right) // 2, top + (bottom - top) // 5, bottom - (bottom - top) // 5
    start, end = (far, near) if down else (near, far)
    base.shell(serial, f"input swipe {x} {start} {x} {end} 400")
    time.sleep(1)


def collect_popup(serial, timeout=10):
    """All entries of the open popup menu, top to bottom, scrolling its list to the end (a phone shows about 11)."""
    deadline = time.monotonic() + timeout
    nodes = []
    while time.monotonic() < deadline:
        nodes = base.dump(serial)
        if entry_nodes(nodes):
            break
        time.sleep(1)
    seen = []
    for _ in range(8):
        items = popup_items(nodes)
        new = [i for i in items if i not in seen]
        seen.extend(new)
        box = popup_list(nodes)
        if not new or box is None:
            break
        swipe_list(serial, box)
        nodes = base.dump(serial)
    return seen


def tap_entry(serial, title):
    """Taps the entry [title] of the open popup menu, scrolling its list to it."""
    for down in (True, False):
        for _ in range(6):
            nodes = base.dump(serial)
            node = next((n for n in entry_nodes(nodes) if n.text == title), None)
            if node is not None:
                base.tap(serial, node)
                return True
            box = popup_list(nodes)
            if box is None:
                # The menu may still be opening.
                time.sleep(1)
                continue
            swipe_list(serial, box, down)
    return False


def wait_popup(serial, expected, timeout=10):
    deadline = time.monotonic() + timeout
    items = []
    while time.monotonic() < deadline:
        items = collect_popup(serial, timeout=3)
        if expected in items:
            return items
        time.sleep(1)
    return items


def open_row_menu(serial, name):
    """Taps the more button of the list row [name]; returns the entries of its menu."""
    row = base.reveal(serial, text=name, rid="name", area=base.LIST)
    if row is None:
        return []
    # The more button of the same card: the nearest one after the name (several columns share a band).
    more = [n for n in base.dump(serial) if n.id == "more" and n.bounds[1] <= row.center[1] <= n.bounds[3]
            and n.bounds[0] >= row.bounds[0]]
    if not more:
        return []
    base.tap(serial, min(more, key=lambda n: n.bounds[0]))
    return collect_popup(serial)


def open_entry(serial, title, expected):
    """Taps the entry [title] of the open popup menu and waits for a menu that lists [expected]."""
    if not tap_entry(serial, title):
        return []
    items = wait_popup(serial, expected)
    # A submenu may repeat its title as a header row.
    return items[1:] if items and items[0] == title else items


def close_menus(serial):
    for _ in range(4):
        if not entry_nodes(base.dump(serial)):
            return
        base.key(serial, "KEYCODE_BACK")


def overflow(serial):
    nodes = base.dump(serial)
    node = next((n for n in nodes if n.desc in OVERFLOW), None)
    if node is None:
        tops = [n for n in nodes if n.cls.endswith("ImageView") and n.bounds[1] < 400 and n.bounds[0] > nodes[0].bounds[2] * 0.7]
        node = max(tops, key=lambda n: n.bounds[0]) if tops else None
    if node is not None:
        base.tap(serial, node)
    return node is not None


def page_rows(nodes):
    """The rows of the customization page: (title node, subtitle text, more node, switch node)."""
    rows = []
    for title in (n for n in nodes if n.id == "title" and n.text and not n.cls.endswith("CheckedTextView")):
        band = lambda n: n.bounds[1] <= title.center[1] <= n.bounds[3]  # noqa: E731
        # The subtitle sits right below the title, at the same start.
        subtitle = next((n.text for n in nodes if n.id == "subtitle" and abs(n.bounds[0] - title.bounds[0]) <= 4
                         and 0 <= n.bounds[1] - title.bounds[3] <= 40), "")
        more = next((n for n in nodes if n.id == "more" and band(n)), None)
        switch = next((n for n in nodes if n.id == "shown" and band(n)), None)
        handle = next((n for n in nodes if n.id == "drag_handle" and band(n)), None)
        if more is not None:
            rows.append((title, subtitle, more, switch, handle))
    return sorted(rows, key=lambda r: r[0].bounds[1])


PAGE_LIST = "explorer_menu_customization_list"


def page_row(serial, text):
    """The row [text] of the customization page, scrolled fully into view: on a phone the last rows sit at the bottom
    edge, with the second line and half of the buttons cut off (and the gesture bar over them)."""
    for attempt in range(4):
        node = base.reveal(serial, text=text, rid="title", area=PAGE_LIST)
        if node is None:
            return None
        nodes = base.dump(serial)
        rows = page_rows(nodes)
        row = next((r for r in rows if r[0].text == text), None)
        if row is None:
            continue
        box = base.find(nodes, rid=PAGE_LIST)
        height = max(r[2].bounds[3] - r[2].bounds[1] for r in rows)
        window_bottom = nodes[0].bounds[3]
        limit = min(box.bounds[3] if box else window_bottom, window_bottom) - height
        if attempt < 3 and row[2].bounds[3] > limit:
            swipe_list(serial, box or nodes[0], down=True)
            continue
        return row
    return None


def type_into_dialog(serial, value):
    """Types [value] into the input field of the open dialog and confirms it once the field shows it (a keyboard may
    still be busy with the last characters when the dialog is confirmed at once)."""
    for _ in range(3):
        field = base.wait_for(serial, lambda n: n.cls.endswith("EditText"), timeout=8)
        if field is None:
            return False
        if field.text != value:
            base.tap(serial, field)
            for _ in range(len(field.text) + 2):
                base.shell(serial, "input keyevent KEYCODE_MOVE_END KEYCODE_DEL")
            base.shell(serial, f"input text {value}")
            time.sleep(1.5)
            continue
        ok = base.wait_node(serial, timeout=5, rid="md_buttonDefaultPositive")
        if ok is None:
            return False
        base.tap(serial, ok)
        return True
    return False


def row_action(serial, row_text, action):
    row = page_row(serial, row_text)
    if row is None:
        return False
    base.tap(serial, row[2])
    collect_popup(serial, timeout=8)
    return tap_entry(serial, action)


def move_to(serial, row_text, move_label, target):
    if not row_action(serial, row_text, move_label):
        return False
    node = base.wait_for(serial, lambda n: n.text == target or n.text.endswith(" > " + target) or n.text.endswith(target), timeout=8)
    if node is None:
        base.key(serial, "KEYCODE_BACK")
        return False
    base.tap(serial, node)
    return True


def nodes_of(layout):
    if not isinstance(layout, dict):
        return []
    out = []

    def walk(nodes, depth):
        for node in nodes:
            out.append((node.get("id"), depth, bool(node.get("hidden", False))))
            walk(node.get("children", []), depth + 1)
    walk(layout.get("nodes", []), 1)
    return out


def to_p7check(serial, package):
    base.shell(serial, f"am force-stop {package}")
    base.launch(serial, package)
    time.sleep(4)
    nodes = wide.open_panel(serial)
    home = base.find(nodes, rid="explorer_menu_home")
    if home:
        base.tap(serial, home)
    else:
        base.close_panel(serial)
    return base.enter(serial, "p7check")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("serial")
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--values", default="values")
    parser.add_argument("--plugins", default="")
    parser.add_argument("--archive-title", default="3-Stack Archive")
    parser.add_argument("--backups", action="store_true")
    parser.add_argument("--columns4", action="store_true")
    parser.add_argument("--no-drag", dest="drag", action="store_false")
    parser.add_argument("--shots")
    parser.add_argument("--prefix", default="p7")
    parser.add_argument("--groups", default="P7A,P7B")
    args = parser.parse_args()
    serial, package, values, shots, prefix = args.serial, args.package, args.values, args.shots, args.prefix
    group_a, group_b = args.groups.split(",")
    plugins = {p for p in args.plugins.split(",") if p}
    t = lambda name: wide.text(values, name)  # noqa: E731
    if shots:
        pathlib.Path(shots).mkdir(parents=True, exist_ok=True)

    if stored_layout(serial, package) is not None:
        raise SystemExit("a menu layout is stored on the device; remove it (Use default) before the check")
    columns_before = dict(COLUMNS.findall(prefs(serial, package)))
    root = wide.working_directory(serial, package)
    check_dir = f"{root}/p7check"
    print(f"     working directory {root}, stored columns {columns_before or 'none'}, plugins {sorted(plugins) or 'none'}")
    base.shell(serial, f"mkdir -p '{check_dir}/d01' '{check_dir}/proj' && cd '{check_dir}' && touch f01.js f02.txt proj/main.js"
                       f" && echo '{{\"name\":\"p7\",\"main\":\"main.js\",\"packageName\":\"org.example.p7\","
                       f"\"versionName\":\"1.0.0\",\"versionCode\":1}}' > proj/project.json")
    _, _, density = wide.screen(serial)
    more, customize = t("text_explorer_menu_more"), t("text_explorer_customize_menu")
    moved = [t("text_version_history"), t("text_send"), t("text_open_by_other_apps")]
    autojs4_items = [t("text_run_with_autojs4"), t("text_compare_with_autojs4")]
    try:
        base.report("setup: open p7check", to_p7check(serial, package), check_dir)

        # 2. The file menu.
        items = open_row_menu(serial, "f01.js")
        base.screenshot(serial, shots, f"{prefix}-file-menu.png")
        first = items[:]
        base.report("file menu: More is last", bool(first) and first[-1] == more, f"{len(first)} entries, last {first[-1] if first else None!r}")
        base.report("file menu: moved entries not first-level", not any(m in first for m in moved), ", ".join(m for m in moved if m in first) or "none")
        base.report("file menu: no install entry", not any("AutoJs4 Runtime" in i for i in first))
        if "autojs4" in plugins:
            base.report("file menu: AutoJs4 menu", "AutoJs4" in first and not any(i in first for i in autojs4_items))
        else:
            base.report("file menu: no AutoJs4 entry", not any("AutoJs4" in i for i in first))
        if "archive" in plugins:
            base.report("file menu: archive plugin menu", args.archive_title in first, args.archive_title)
        sub = open_entry(serial, more, customize)
        base.screenshot(serial, shots, f"{prefix}-file-more.png")
        base.report("file menu: More lists the three and Customize", sub == moved + [customize], " | ".join(sub))
        close_menus(serial)
        if "autojs4" in plugins:
            open_row_menu(serial, "f01.js")
            sub = open_entry(serial, "AutoJs4", autojs4_items[0])
            base.screenshot(serial, shots, f"{prefix}-file-autojs4.png")
            base.report("file menu: AutoJs4 submenu", sub == autojs4_items, " | ".join(sub))
            close_menus(serial)
        if "archive" in plugins:
            open_row_menu(serial, "f01.js")
            sub = []
            if tap_entry(serial, args.archive_title):
                time.sleep(1.5)
                sub = [i for i in collect_popup(serial) if i != args.archive_title]
            base.screenshot(serial, shots, f"{prefix}-file-archive.png")
            base.report("file menu: archive submenu", bool(sub) and more not in sub, " | ".join(sub))
            close_menus(serial)

        # 3. The directory menu.
        items = open_row_menu(serial, "d01")
        base.screenshot(serial, shots, f"{prefix}-dir-menu.png")
        base.report("dir menu: More is last", bool(items) and items[-1] == more, f"{len(items)} entries")
        base.report("dir menu: no AutoJs4 entry outside a project", not any("AutoJs4" in i for i in items))
        sub = open_entry(serial, more, customize)
        base.report("dir menu: More lists Customize", sub == [customize], " | ".join(sub))
        close_menus(serial)
        items = open_row_menu(serial, "proj")
        expected = "autojs4" in plugins
        base.report("project menu: AutoJs4 menu", ("AutoJs4" in items) == expected, f"expected {expected}")
        close_menus(serial)

        # 4. The customization page.
        open_row_menu(serial, "f01.js")
        open_entry(serial, more, customize)
        tap_entry(serial, customize)
        title = base.wait_node(serial, timeout=15, text=customize)
        rows = page_rows(base.dump(serial))
        base.report("page: opened from the menu", title is not None and bool(rows), f"{len(rows)} rows shown")
        preset = page_row(serial, more)
        base.report("page: More is a preset group", preset is not None and preset[1] == t("text_explorer_menu_preset_group"),
                    preset[1] if preset else "row not found")
        if "autojs4" in plugins:
            row = page_row(serial, "AutoJs4")
            base.report("page: AutoJs4 group row", row is not None, row[1] if row else "row not found")
        if "archive" in plugins:
            row = page_row(serial, args.archive_title)
            base.report("page: archive plugin row", row is not None, row[1] if row else "row not found")
        base.reveal(serial, text=rows[0][0].text if rows else None, rid="title", area=PAGE_LIST)
        base.screenshot(serial, shots, f"{prefix}-customize.png")

        new_group, move_label = t("text_explorer_menu_new_group"), t("text_move_to")
        added = overflow(serial) and tap_entry(serial, new_group) and type_into_dialog(serial, group_a)
        added = added and row_action(serial, group_a, new_group) and type_into_dialog(serial, group_b)
        base.report(f"page: groups {group_a} > {group_b}", bool(added) and page_row(serial, group_b) is not None)
        rename, copy_path, delete = t("text_rename"), t("text_copy_path"), t("text_delete")
        base.report(f"page: Rename into {group_b}", move_to(serial, rename, move_label, group_b))
        base.report(f"page: Copy path into {group_a}", move_to(serial, copy_path, move_label, group_a))
        row = page_row(serial, delete)
        if row is not None and row[3] is not None:
            base.tap(serial, row[3])
        layout = nodes_of(stored_layout(serial, package))
        by_id = {i: (d, h) for i, d, h in layout}
        groups = [i for i, d, h in layout if i and i.startswith("group:user:")]
        passed = len(groups) == 2 and by_id.get("action_rename", (0,))[0] == 3 and by_id.get("action_copy_path", (0,))[0] == 2 \
            and by_id.get("action_delete", (0, False))[1]
        base.report("page: stored layout", passed, f"user groups {len(groups)}, rename level {by_id.get('action_rename', (0,))[0]}, "
                                                   f"copy path level {by_id.get('action_copy_path', (0,))[0]}, delete hidden "
                                                   f"{by_id.get('action_delete', (0, False))[1]}")
        base.reveal(serial, text=group_a, rid="title", area=PAGE_LIST)
        base.screenshot(serial, shots, f"{prefix}-customize-edited.png")

        if args.drag:
            base.reveal(serial, text=t("text_info"), rid="title", area=PAGE_LIST)
            rows = page_rows(base.dump(serial))
            before = [i for i, d, h in nodes_of(stored_layout(serial, package)) if d == 1]
            if len(rows) >= 3 and rows[0][4] is not None:
                start, end = rows[0][4].center, rows[2][0].center
                base.shell(serial, f"input draganddrop {start[0]} {start[1]} {start[0]} {end[1]} 1500")
                time.sleep(2)
                after = [i for i, d, h in nodes_of(stored_layout(serial, package)) if d == 1]
                base.report("page: drag reorders", bool(after) and after != before and after[0] != before[0],
                            f"first level starts {after[:3]}")
            else:
                base.report("page: drag reorders", False, "rows not found")

        base.key(serial, "KEYCODE_BACK")
        items = open_row_menu(serial, "f01.js")
        base.report("menu: user group replaces the items", group_a in items and not any(i in items for i in (rename, copy_path, delete)),
                    f"{len(items)} entries")
        sub = open_entry(serial, group_a, group_b)
        base.report(f"menu: {group_a} lists Copy path and {group_b}", copy_path in sub and group_b in sub, " | ".join(sub))
        sub = open_entry(serial, group_b, rename)
        base.screenshot(serial, shots, f"{prefix}-three-level.png")
        base.report(f"menu: third level {group_b} > Rename", sub == [rename], " | ".join(sub))
        tap_entry(serial, rename)
        dialog = wide.dialog_root(serial, timeout=8)
        base.report("menu: third-level entry runs", dialog is not None, "rename dialog shown" if dialog else "no dialog")
        if dialog is not None:
            cancel = base.find(base.dump(serial), rid="md_buttonDefaultNegative")
            base.tap(serial, cancel) if cancel else base.key(serial, "KEYCODE_BACK")
        close_menus(serial)

        # 5. The settings entry and "Use default".
        opened = wide.open_panel(serial)
        if opened and base.reveal(serial, text=t("text_explorer_file_manager_settings")) is None:
            node = base.reveal(serial, rid="explorer_menu_more")
            if node:
                base.tap(serial, node)
        found = opened and base.panel_tap(serial, t("text_explorer_file_manager_settings"))
        entry = found and base.reveal(serial, text=customize)
        if entry:
            base.screenshot(serial, shots, f"{prefix}-settings-entry.png")
            base.tap(serial, entry)
        rows = page_rows(base.dump(serial)) if entry else []
        base.report("settings: entry opens the page", bool(entry) and bool(rows), f"{len(rows)} rows")
        used = bool(rows) and overflow(serial) and tap_entry(serial, t("dialog_button_use_default"))
        ok = used and base.wait_node(serial, timeout=5, rid="md_buttonDefaultPositive")
        if ok:
            base.tap(serial, ok)
        time.sleep(1)
        base.report("settings: Use default removes the layout", stored_layout(serial, package) is None)
        base.report("menu: default again", to_p7check(serial, package))
        items = open_row_menu(serial, "f01.js")
        base.report("menu: default entries back", group_a not in items and delete in items and rename in items, f"{len(items)} entries")
        close_menus(serial)

        # 6. The privileged edit backups dialog.
        if args.backups:
            nodes = wide.open_panel(serial)
            if nodes and base.reveal(serial, rid="explorer_privileged_backups") is None:
                node = base.reveal(serial, rid="explorer_menu_more")
                if node:
                    base.tap(serial, node)
            row = base.reveal(serial, rid="explorer_privileged_backups")
            unavailable = t("text_privileged_backups_unavailable")
            state = "unauthorized" if row is not None and unavailable in row.desc else "authorized"
            base.report("backups: panel row", row is not None, state)
            if row is not None:
                base.tap(serial, row)
            dialog = wide.dialog_root(serial, timeout=10)
            time.sleep(2)
            nodes = base.dump(serial)
            buttons = {n.id for n in nodes if n.id.startswith("md_buttonDefault") and n.text}
            intro = next((n for n in nodes if n.text.startswith(t("text_privileged_backups_summary"))), None)
            inset = (intro.bounds[0] - dialog.bounds[0]) / density if dialog and intro else -1
            base.screenshot(serial, shots, f"{prefix}-backups.png")
            base.report("backups: buttons", buttons == {"md_buttonDefaultPositive"}, ", ".join(sorted(buttons)))
            base.report("backups: body inset 24dp", abs(inset - 24) <= 1, f"{inset:.1f}dp")
            options = base.find(nodes, rid="md_options")
            if options is not None:
                base.tap(serial, options)
            entries = [t("text_refresh"), t("text_privileged_backup_policy"), t("text_privileged_backup_cleanup")]
            items = wait_popup(serial, entries[0])
            base.screenshot(serial, shots, f"{prefix}-backups-options.png")
            base.report("backups: title bar menu", items == entries, " | ".join(items))
            tap_entry(serial, entries[1])
            time.sleep(1.5)
            nodes = base.dump(serial)
            policy = base.find(nodes, text=entries[1], rid="md_title")
            hint = next((n for n in nodes if n.text == t("text_privileged_backup_policy_hint")), None)
            root_node = nodes[0] if nodes else None
            inset = (hint.bounds[0] - root_node.bounds[0]) / density if hint and root_node else -1
            base.screenshot(serial, shots, f"{prefix}-backups-policy.png")
            base.report("backups: policy dialog", policy is not None and abs(inset - 24) <= 1, f"inset {inset:.1f}dp")
            for _ in range(3):
                if wide.dialog_root(serial, timeout=2) is None:
                    break
                base.key(serial, "KEYCODE_BACK")

        # 7. Q18 (b): the more button of a directory row without its icon.
        if args.columns4:
            stored = put_columns(serial, package, {"portrait": "4", "landscape": columns_before.get("landscape", "auto")})
            base.report("columns4: stored", stored)
            to_p7check(serial, package)
            nodes = base.dump(serial)
            base.screenshot(serial, shots, f"{prefix}-columns4.png")
            details = []
            passed = True
            for name in ("d01", "proj", "f01.js"):
                label = base.find(nodes, text=name, rid="name")
                if label is None:
                    passed = False
                    details.append(f"{name} missing")
                    continue
                band = lambda n: n.bounds[1] <= label.center[1] <= n.bounds[3]  # noqa: E731
                # The card's own button and icon: the nearest after / right before the name (columns share a band).
                mores = [n for n in nodes if n.id == "more" and band(n) and n.bounds[0] >= label.bounds[0]]
                more_node = min(mores, key=lambda n: n.bounds[0]) if mores else None
                icons = [n for n in nodes if n.id == "icon" and band(n) and 0 <= label.bounds[0] - n.bounds[2] <= 40 * density]
                icon = icons[0] if icons else None
                width = (more_node.bounds[2] - more_node.bounds[0]) / density if more_node else -1
                # The space of the name: from its start to the more button (the label itself wraps its text).
                name_dp = ((more_node.bounds[0] if more_node else label.bounds[2]) - label.bounds[0]) / density
                if name.endswith(".js"):
                    expected = 36
                else:
                    expected = 52 if icon is not None else 36
                passed = passed and abs(width - expected) <= 1.5
                details.append(f"{name} icon {'shown' if icon else 'hidden'}, more {width:.0f}dp, name {name_dp:.0f}dp")
            base.report("columns4: more button width", passed, "; ".join(details))
    finally:
        if base.adb(serial, "get-state").stdout.decode("utf-8", "replace").strip() != "device":
            base.report("restore", False, f"device offline: remove {check_dir}, the menu layout and the column settings by hand")
            return 1
        remove_prefs(serial, package, "explorer_menu_customization")
        if args.columns4:
            if columns_before:
                put_columns(serial, package, columns_before)
            else:
                remove_prefs(serial, package, "explorer_columns_")
        base.shell(serial, f"am force-stop {package}")
        base.shell(serial, f"rm -rf '{check_dir}'")
        columns_after = dict(COLUMNS.findall(prefs(serial, package)))
        print(f"     restored: menu layout {stored_layout(serial, package) or 'none'}, columns {columns_after or 'none'}, p7check removed")
    failed = wide.results_failed()
    print(f"{len(base.results) - failed} / {len(base.results)} PASS")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
