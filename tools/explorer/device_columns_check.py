"""Device check of the column settings of the file manager (docs/explorer/ROADMAP.md P4.6 - P4.8, D13, T17, B Q17 / Q19).

    py -3.12 -I tools/explorer/device_columns_check.py SERIAL [--apk PATH] [--package org.autojs.autojs6]
        [--values values-zh] [--orientations portrait,landscape] [--portrait 3] [--landscape 4] [--settings 2]
        [--floating] [--no-chooser] [--shots DIR] [--prefix p4b-tablet]

Preconditions: as tools/explorer/device_wide_layout_check.py: a debug build with the P4.6 - P4.7 changes (installed, or
passed with --apk; install -r -d keeps the data and also replaces a build with a higher versionCode), all files access
granted, no system dialog pending, and --values naming the res/values directory of the language the app shows (values-zh
for a Simplified Chinese device).

Steps (each prints PASS / FAIL with the key values only):
  1. setup: read the rotation settings and the stored column settings (run-as); create <working directory>/p4check
     (d01 - d06, f01.js - f12.js), launch, close the welcome prompt of new data when it has not been answered (it lies
     over the bottom of the list, docs/multi-column/ROADMAP.md P9.3), go home through the path menu and open p4check;
     put both settings to "Auto" through the dialog when they are not;
  2. auto, for each orientation: the list shows the automatic count (one column per 300dp from 600dp), the
     path menu shows the row "Columns" below the extensions row, and its summary is the "auto" template with the list's
     count for the current orientation and the estimate for the other one (screenshots <prefix>-<orientation>-auto.png,
     <prefix>-<orientation>-panel.png);
  3. the dialog (path menu > Columns): no wider than 560dp, both groups present with "Auto" and 1 to the larger limit of
     the display (one column per 90dp of its short / long side, at most 16, docs/multi-column/ROADMAP.md P1.3), the
     numbers above the limit of each orientation disabled, the stored choice (tightened to that limit) checked and no
     other text in the body; choosing --portrait N and --landscape M checks them (screenshot <prefix>-dialog.png); the
     options menu of the title lists "Use default" then "Learn more" (<prefix>-dialog-options.png), "Learn more" shows
     the column description (<prefix>-dialog-details.png), "Use default" checks "Auto" in both groups, N and M are
     chosen again; "Close" closes it; where the dialog scrolls (a phone in landscape), each group is read and tapped
     after swiping the content to it, and in landscape the dialog opens with the landscape group whole
     (docs/multi-column/ROADMAP.md T17);
  4. manual, for each orientation: the list shows N / M columns at once (no resume in between), at most what the list
     holds (one column per 90dp of its width, P1.4), and the summary reads the "fixed" template with that count
     (screenshot <prefix>-<orientation>-manual.png);
     after each list check of steps 2, 4 and 7, narrow rows (appendix B Q17): every name stays (30dp or more), the parts
     hide in their order (buttons, icon, date, size: a shown part implies every part of higher priority is shown), all
     script rows look alike, and with the buttons collapsed the more menu of a row lists "Run" and "Edit" first
     (screenshot <prefix>-<orientation>-manual-menu.png);
  5. the file chooser of "Move to" (f01.js; skipped with --no-chooser) keeps the automatic count of its own width and
     its path menu has no "Columns" row; then, in portrait with N != M, the toolbar search with "0" typed: the keyboard
     leaves a list area wider than high, and the list keeps the portrait count N;
  6. --floating: the script list of the floating button keeps the automatic count; run only when the app may draw over
     other apps (appops SYSTEM_ALERT_WINDOW allow), the floating button switch is put back afterwards;
  7. --settings K (portrait): panel > More > File manager settings shows one item "Columns" (no "Columns in portrait" /
     "Columns in landscape" items) whose summary is the one of the path menu row (screenshot <prefix>-settings.png); a
     long click on it shows the column description; a click opens the dialog, choosing K for portrait there updates the
     summary, and going back lays the portrait list out in K columns, tightened as in step 4 (screenshots
     <prefix>-settings-portrait-K.png and,
     with the buttons collapsed, <prefix>-settings-portrait-K-menu.png).

Only the app's own views are tapped (located with read-only uiautomator dumps); no system dialog is answered. Restored
at the end: the column settings (the values stored before, through the dialog or, for counts above the limits of this
display that a larger one stored, written into the preferences file; or none when there were none), the rotation
settings, p4check, and the dump and screenshot files on the device. Exit code 0 when every step passes.
"""

import argparse
import pathlib
import re
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import device_path_menu_check as base  # noqa: E402
import device_wide_layout_check as wide  # noqa: E402

ORIENTATIONS = ("portrait", "landscape")
WELCOME_DONE = re.compile(r'<boolean name="key_\$_setup_wizard_welcome_done" value="true"')
STORED = re.compile(r'<string name="key_\$_explorer_columns_(portrait|landscape)">key_\$_explorer_columns_(\w+)</string>')


def fill(template, *args):
    for index, arg in enumerate(args, 1):
        template = re.sub(r"%" + str(index) + r"\$[sd]", lambda _: str(arg), template)
    return template


def stored_columns(serial, package):
    """The stored settings by orientation: "auto", "1" - "16", or missing when never set."""
    xml = base.shell(serial, f"run-as {package} sh -c 'cat shared_prefs/*.xml'")
    return dict(STORED.findall(xml))


def remove_stored_columns(serial, package):
    """Removes both settings from the preferences file (the app is stopped first; debug builds only)."""
    base.shell(serial, f"am force-stop {package}")
    files = base.shell(serial, f"run-as {package} sh -c 'grep -l explorer_columns_ shared_prefs/*.xml'").split()
    for name in files:
        base.shell(serial, f"run-as {package} sed -i /explorer_columns_/d {name}")
    return not stored_columns(serial, package)


def close_welcome(serial, package):
    """The welcome prompt of new data (a fresh install, or the data of a read-only emulator) lies over the bottom of the
    file list until one of its actions is tapped, so the rows there are missing (docs/multi-column/ROADMAP.md P9.3). When
    the stored state says it has not been answered, it is waited for and closed through its "Close" (which marks it done,
    as a person's tap does). Returns how it went and whether no prompt is left."""
    xml = base.shell(serial, f"run-as {package} sh -c 'cat shared_prefs/*.xml'")
    if WELCOME_DONE.search(xml):
        return "answered before", True
    closed = base.dismiss_welcome(serial)
    return ("closed" if closed else "not shown within 60 s"), base.view_center(serial, "snackbar_action_two") is None


def selectable(serial, settings):
    """Whether the dialog can check [settings] at the current display size: "auto", or a count up to the limit."""
    limits, _ = display_limits(serial)
    return all(v == "auto" or (v.isdigit() and 1 <= int(v) <= limits[o]) for o, v in settings.items())


def write_stored_columns(serial, package, settings):
    """Writes [settings] over both stored values in the preferences file, removing an orientation [settings] lacks (the
    app is stopped first; debug builds only); for counts the dialog cannot check at the current display size."""
    base.shell(serial, f"am force-stop {package}")
    files = base.shell(serial, f"run-as {package} sh -c 'grep -l explorer_columns_ shared_prefs/*.xml'").split()
    for name in files:
        for o in ORIENTATIONS:
            if o in settings:
                old = f'explorer_columns_{o}">key_[$]_explorer_columns_[a-z0-9]*<'
                new = f'explorer_columns_{o}">key_$_explorer_columns_{settings[o]}<'
                base.shell(serial, f"run-as {package} sed -i 's#{old}#{new}#' {name}")
            else:
                base.shell(serial, f"run-as {package} sed -i '/explorer_columns_{o}\"/d' {name}")
    return stored_columns(serial, package) == settings


def list_box(nodes):
    return base.find(nodes, rid="explorer_item_list")


def width_dp(node, density):
    return (node.bounds[2] - node.bounds[0]) / density


def other_count(list_width_dp, display_width_dp, display_height_dp, setting):
    """ColumnPolicy.otherOrientationWidthDp + ColumnPolicy.counts for the other orientation, for the summary: the
    automatic estimate, or a fixed [setting] tightened by the estimated width of the list there."""
    other = max(0.0, display_height_dp - max(0.0, display_width_dp - list_width_dp))
    return wide.columns_for(other, setting)


def display_limits(serial):
    """ColumnPolicy.limits of the file list for the display size (wm size, the override when set): {orientation:
    limit} and the count of numbers in each row of the dialog (the larger limit)."""
    width_px, height_px, density = wide.screen(serial)
    short_dp, long_dp = min(width_px, height_px) / density, max(width_px, height_px) / density
    limits = {"portrait": wide.max_columns(short_dp), "landscape": wide.max_columns(long_dp)}
    return limits, max(limits.values())


def columns_row(serial):
    """Opens the path menu and returns (columns row, extensions row) of one dump, scrolling the panel to them."""
    if not wide.open_panel(serial):
        return None, None
    row = base.reveal(serial, rid="explorer_menu_columns")
    nodes = base.dump(serial)
    return base.find(nodes, rid="explorer_menu_columns") or row, base.find(nodes, rid="explorer_menu_extensions")


def check_summary(serial, values, label, expected, shots, shot):
    row, extensions = columns_row(serial)
    title = wide.text(values, "text_multi_column")
    if row is None:
        base.close_panel(serial)
        return base.report(f"{label}: panel row", False, "row \"Columns\" not found")
    below = extensions is not None and row.bounds[1] >= extensions.bounds[1]
    if shot:
        base.screenshot(serial, shots, shot)
    passed = row.desc == f"{title}, {expected}" and below
    result = base.report(f"{label}: panel row", passed, f"{row.desc!r}, expected summary {expected!r}, below extensions={below}")
    base.close_panel(serial)
    return result


def radios(nodes, group):
    box = base.find(nodes, rid=group)
    if box is None:
        return []
    left, top, right, bottom = box.bounds
    return [n for n in nodes if n.cls.endswith("RadioButton") and left <= n.center[0] <= right and top <= n.center[1] <= bottom]


def open_dialog(serial):
    row, _ = columns_row(serial)
    if row is None:
        return None
    base.tap(serial, row)
    return wide.dialog_root(serial)


def radio_value(index):
    """The value of a radio button by its place in the group: "Auto" first, then 1, 2, ... (since
    docs/multi-column/ROADMAP.md P1.3 a number shows its digits, localized, and the plural as its description, so the
    script goes by order rather than by text)."""
    return "auto" if index == 0 else str(index)


def dialog_scroll(nodes):
    """The scrolling container of the dialog content (the one around md_customViewFrame), or None."""
    frame = base.find(nodes, rid="md_customViewFrame")
    boxes = [n for n in nodes if n.cls.endswith("ScrollView")]
    if frame is not None:
        x, y = frame.center
        inside = [n for n in boxes if n.bounds[0] <= x <= n.bounds[2] and n.bounds[1] <= y <= n.bounds[3]]
        boxes = inside or boxes
    return boxes[0] if boxes else None


def whole(nodes, orientation, options):
    """Whether the group of [orientation] shows whole: all of its [options] + 1 buttons, none cut by the edges of the
    scrolling content (uiautomator leaves out the nodes out of view and clips the bounds of those partly in view)."""
    buttons = radios(nodes, f"explorer_columns_{orientation}")
    if len(buttons) != options + 1:
        return False
    box = dialog_scroll(nodes)
    return box is None or all(box.bounds[1] < n.bounds[1] and n.bounds[3] < box.bounds[3] for n in buttons)


def show_group(serial, orientation, nodes=None):
    """A dump with the group of [orientation] whole. On a phone in landscape the dialog is taller than the screen (since
    docs/multi-column/ROADMAP.md T17 it opens on the landscape group), so a cut group is brought in by swiping the
    content to its top (portrait) or bottom (landscape); a dialog that fits is not swiped."""
    _, options = display_limits(serial)
    nodes = nodes if nodes is not None else base.dump(serial)
    for _ in range(3):
        box = dialog_scroll(nodes)
        if whole(nodes, orientation, options) or box is None:
            return nodes
        left, top, right, bottom = box.bounds
        x, near, far = (left + right) // 2, top + (bottom - top) // 5, bottom - (bottom - top) // 5
        start, end = (near, far) if orientation == "portrait" else (far, near)
        base.shell(serial, f"input swipe {x} {start} {x} {end} 300")
        time.sleep(1)
        nodes = base.dump(serial)
    return nodes


def group_dumps(serial):
    """{orientation: a dump with that group whole} of the open dialog ([show_group]), the landscape one taken last."""
    portrait = show_group(serial, "portrait")
    return {"portrait": portrait, "landscape": show_group(serial, "landscape", portrait)}


def select(serial, settings):
    """Taps the radio buttons of [settings] in the open dialog, each with its group whole ([show_group]); returns
    [group_dumps] taken afterwards. A disabled button is not tapped (its value is above the limit of that orientation)."""
    for orientation, value in settings.items():
        buttons = radios(show_group(serial, orientation), f"explorer_columns_{orientation}")
        button = next((n for i, n in enumerate(buttons) if radio_value(i) == value), None)
        if button is not None and button.enabled and not button.checked:
            base.tap(serial, button)
    return group_dumps(serial)


def checked_of(groups):
    """{orientation: the checked values} of [group_dumps]."""
    return {o: [radio_value(i) for i, n in enumerate(radios(groups[o], f"explorer_columns_{o}")) if n.checked] for o in ORIENTATIONS}


def check_rows(serial, groups):
    """Both rows of the dialog ([group_dumps]): "Auto" and 1 to the larger limit, the numbers up to the limit of each
    orientation enabled and the others disabled (docs/multi-column/ROADMAP.md P1.3); returns (passed, detail)."""
    limits, options = display_limits(serial)
    rows = {}
    for o in ORIENTATIONS:
        buttons = radios(groups[o], f"explorer_columns_{o}")
        enabled = [i for i, n in enumerate(buttons) if n.enabled]
        rows[o] = (len(buttons) == options + 1 and enabled == list(range(limits[o] + 1)), len(buttons) - 1, limits[o], len(enabled) - 1)
    passed = all(r[0] for r in rows.values())
    return passed, ", ".join(f"{o} 1 - {r[1]} (limit {r[2]}, enabled up to {r[3]})" for o, r in rows.items())


def effective(serial, settings):
    """The values the dialog checks for [settings]: "auto", or a fixed count tightened to the limit of the orientation."""
    limits, _ = display_limits(serial)
    return {o: v if v == "auto" else str(min(int(v), limits[o])) for o, v in settings.items()}


def details_shown(serial, values, timeout=8):
    """Whether the details dialog ("Learn more" or a long click) shows the column description; closes it."""
    content = base.wait_node(serial, timeout=timeout, rid="md_content")
    first = wide.text(values, "description_explorer_columns_preference").split(chr(92) + "n")[0]
    shown = content is not None and content.text.startswith(first)
    if content is not None:
        close = base.find(base.dump(serial), rid="md_buttonDefaultPositive")
        if close is not None:
            base.tap(serial, close)
    return shown


def options_menu(serial, values):
    """Opens the options menu of the dialog title; returns its "Use default" and "Learn more" items, top to bottom."""
    button = base.find(base.dump(serial), rid="md_options")
    if button is None:
        return []
    base.tap(serial, button)
    names = {wide.text(values, name) for name in ("dialog_button_use_default", "dialog_button_details")}
    return sorted((n for n in base.dump(serial) if n.text in names), key=lambda n: n.bounds[1])


def check_options(serial, values, label, settings, shots, shot):
    """The options menu of the dialog: "Use default" then "Learn more"; "Learn more" shows the column description,
    "Use default" checks "Auto" in both groups; [settings] are chosen again afterwards."""
    use_default, details = (wide.text(values, name) for name in ("dialog_button_use_default", "dialog_button_details"))
    items = options_menu(serial, values)
    order = [n.text for n in items]
    if shot:
        base.screenshot(serial, shots, shot.replace(".png", "-options.png"))
    target = next((n for n in items if n.text == details), None)
    shown = False
    if target is not None:
        base.tap(serial, target)
        if shot:
            base.screenshot(serial, shots, shot.replace(".png", "-details.png"))
        shown = details_shown(serial, values)
    elif items:
        base.key(serial, "KEYCODE_BACK")
    base.report(f"{label}: dialog options", order == [use_default, details] and shown, f"menu {order}, details shown={shown}")
    reset = {}
    target = next((n for n in options_menu(serial, values) if n.text == use_default), None)
    if target is not None:
        base.tap(serial, target)
        reset = checked_of(group_dumps(serial))
    again = checked_of(select(serial, settings))
    wanted = {o: [v] for o, v in effective(serial, settings).items()}
    passed = reset == {o: ["auto"] for o in ORIENTATIONS} and all(again[o] == wanted[o] for o in settings)
    return base.report(f"{label}: dialog use default", passed, f"after \"Use default\" {reset}, chosen again {again}")


def choose(serial, values, density, label, settings, shots=None, shot=None, check_width=False):
    """Opens the dialog and checks [settings] ({orientation: "auto" / "1" - "16"}), then closes it. With [check_width]
    also the width, the absence of the former hint text and the options menu ([check_options])."""
    root = open_dialog(serial)
    if root is None:
        base.close_panel(serial)
        return base.report(f"{label}: dialog", False, "dialog not shown")
    groups = select(serial, settings)
    checked = checked_of(groups)
    wanted = {o: [v] for o, v in effective(serial, settings).items()}
    rows_passed, rows_detail = check_rows(serial, groups)
    passed = all(checked[o] == wanted[o] for o in settings) and rows_passed
    detail = f"checked {checked}, {rows_detail}"
    if check_width:
        width = root.bounds[2] - root.bounds[0]
        # The two group headers, gathered from both dumps when the dialog scrolls.
        texts = sorted({n.text for o in ORIENTATIONS for n in groups[o] if n.cls.endswith("TextView") and not n.cls.endswith("RadioButton") and n.text and not n.id.startswith("md_")})
        passed = passed and width <= round(560 * density) + wide.TOLERANCE and len(texts) == 2
        detail += f", {width / density:.0f}dp, body texts {texts}"
    if shot:
        base.screenshot(serial, shots, shot)
    result = base.report(f"{label}: dialog", passed, detail)
    if check_width:
        result = check_options(serial, values, label, settings, shots, shot) and result
    close = base.find(base.dump(serial), rid="md_buttonDefaultPositive")
    if close is not None:
        base.tap(serial, close)
    if wide.dialog_root(serial, timeout=2):
        base.key(serial, "KEYCODE_BACK")
    # Since P6 (D16) the path menu stays open after the dialog; close it, or the next dump only sees the panel.
    base.close_panel(serial)
    return result


def summary_for(values, settings, counts):
    if all(settings[o] == "auto" for o in ORIENTATIONS):
        return fill(wide.text(values, "text_explorer_columns_summary_auto"), counts["portrait"], counts["landscape"])
    auto_value = wide.text(values, "text_explorer_columns_summary_auto_value")
    shown = [fill(auto_value, counts[o]) if settings[o] == "auto" else str(counts[o]) for o in ORIENTATIONS]
    return fill(wide.text(values, "text_explorer_columns_summary"), *shown)


def check_orientation(serial, values, orientation, settings, label, shots, shot_list, shot_panel, shot_menu=None):
    """List columns and the panel summary for the current [orientation] under [settings]."""
    wide.rotate(serial, 1 if orientation == "landscape" else 0)
    width_px, height_px, density = wide.screen(serial)
    if (width_px > height_px) != (orientation == "landscape"):
        width_px, height_px = height_px, width_px
    nodes = base.dump(serial)
    box = list_box(nodes)
    if box is None:
        return base.report(f"{label}: list", False, "list not found")
    current = settings[orientation]
    expected = wide.columns_for(width_dp(box, density), current)
    wide.check_list(serial, nodes, density, label, expected=expected)
    if shot_list:
        base.screenshot(serial, shots, shot_list)
    check_compact(serial, values, density, label, shots, shot_menu)
    other = "portrait" if orientation == "landscape" else "landscape"
    counts = {orientation: expected, other: other_count(width_dp(box, density), width_px / density, height_px / density, settings[other])}
    return check_summary(serial, values, label, summary_for(values, settings, counts), shots, shot_panel)


FILE_PARTS = ("first_char", "script_file_date", "script_file_size", "run", "edit", "more")


def file_cells(nodes):
    """The file rows inside the list, each as {part id: node} with the parts shown (gone views are not in a dump). A row
    the list cuts at its top or bottom edge is left out, as the dump lacks the parts outside the list (a scrolled list)."""
    box = list_box(nodes)
    if box is None:
        return []
    left, top, right, bottom = box.bounds
    cells = []
    for item in (n for n in nodes if n.id == "item" and top < n.bounds[1] and n.bounds[3] < bottom and left <= n.center[0] <= right):
        parts = {n.id: n for n in nodes if n.id in FILE_PARTS + ("name",)
                 and item.bounds[0] <= n.center[0] <= item.bounds[2] and item.bounds[1] <= n.center[1] <= item.bounds[3]}
        # Directory cards have no date-and-size line of this kind: keep the file rows only.
        if "name" in parts and parts["name"].text.endswith(".js"):
            cells.append(parts)
    return cells


def check_compact(serial, values, density, label, shots=None, menu_shot=None):
    """Narrow rows (appendix B Q17): every name stays, and the parts hide in their order: the buttons first, then the
    icon, the date and the size (a shown part implies every part of higher priority is shown). All script rows of one
    width look the same. When the buttons are collapsed, the more menu lists "Run" and "Edit" first."""
    nodes = base.dump(serial)
    cells = file_cells(nodes)
    # Where the folder cards fill the list (a phone in landscape lays out two columns of three folder rows), the script
    # rows lie below: scroll the list to them, and back to its top afterwards for the steps that follow.
    # zh-CN: 文件夹卡片占满列表时 (横屏手机两列, 三行文件夹), 脚本行在下方: 滚动列表到那里, 检查后滚回顶部供后续步骤使用.
    scrolled = 0
    while not cells and scrolled < 4 and scroll_list(serial, nodes, down=True):
        scrolled += 1
        nodes = base.dump(serial)
        cells = file_cells(nodes)
    try:
        return compact_rows(serial, values, density, label, cells, shots, menu_shot)
    finally:
        for _ in range(scrolled):
            scroll_list(serial, base.dump(serial), down=False)


def scroll_list(serial, nodes, down):
    """Swipes the list by half its height: [down] shows the rows below. False when the list is not found."""
    box = list_box(nodes)
    if box is None:
        return False
    left, top, right, bottom = box.bounds
    x, near, far = (left + right) // 2, top + (bottom - top) // 4, bottom - (bottom - top) // 4
    start, end = (far, near) if down else (near, far)
    base.shell(serial, f"input swipe {x} {start} {x} {end} 500")
    time.sleep(1)
    return True


def compact_rows(serial, values, density, label, cells, shots=None, menu_shot=None):
    if not cells:
        return base.report(f"{label}: narrow rows", False, "no file rows found")
    patterns = []
    for parts in cells:
        patterns.append((
            "run" in parts and "edit" in parts, "first_char" in parts, "script_file_date" in parts, "script_file_size" in parts,
        ))
    buttons, icon, date, size = patterns[0]
    names = [round((p["name"].bounds[2] - p["name"].bounds[0]) / density) for p in cells]
    ordered = all((not b or i) and (not i or d) and (not d or s) for b, i, d, s in patterns)
    alike = all(p == patterns[0] for p in patterns)
    kept = all(width >= 30 for width in names)
    detail = f"{len(cells)} rows, buttons={buttons} icon={icon} date={date} size={size}, name {min(names)} - {max(names)}dp"
    result = base.report(f"{label}: narrow rows", ordered and alike and kept, detail)
    if not buttons:
        first = cells[0]
        if "more" not in first:
            return base.report(f"{label}: collapsed buttons in the more menu", False, "more button not found")
        base.tap(serial, first["more"])
        time.sleep(1)
        menu = base.dump(serial)
        # The popup menu is a ListView; the category rows of the list behind it have "title" nodes too.
        lists = [n for n in menu if n.cls.endswith("ListView")]
        titles = sorted((n for n in menu if n.id == "title" and n.text and any(
            m.bounds[0] <= n.center[0] <= m.bounds[2] and m.bounds[1] <= n.center[1] <= m.bounds[3] for m in lists)),
            key=lambda n: n.bounds[1])
        if menu_shot:
            base.screenshot(serial, shots, menu_shot)
        expected = [wide.text(values, "text_run"), wide.text(values, "text_edit")]
        shown = [n.text for n in titles[:2]]
        base.report(f"{label}: collapsed buttons in the more menu", shown == expected, f"first items {shown} of {len(titles)} ({first['name'].text})")
        base.key(serial, "KEYCODE_BACK")
        time.sleep(0.5)
    return result


def check_chooser(serial, values, density, label):
    if not base.row_menu(serial, "f01.js", wide.text(values, "text_move_to")):
        return base.report(f"{label}: file chooser", False, "could not open")
    time.sleep(1.5)
    nodes = base.dump(serial)
    box = list_box(nodes)
    listed = wide.check_list(serial, nodes, density, f"{label}: file chooser keeps auto") if box else base.report(f"{label}: file chooser", False, "list not found")
    if wide.open_panel(serial):
        more = base.reveal(serial, rid="explorer_menu_more")
        panel = base.dump(serial)
        extensions = base.find(panel, rid="explorer_menu_extensions")
        columns = base.find(panel, rid="explorer_menu_columns")
        base.report(f"{label}: file chooser panel has no \"Columns\" row", more is not None and columns is None,
                    f"extensions row shown={extensions is not None}, columns row shown={columns is not None}")
        base.close_panel(serial)
    for _ in range(3):
        cancel = base.find(base.dump(serial), rid="md_buttonDefaultNegative")
        if cancel is None:
            break
        base.tap(serial, cancel)
    return listed


def check_keyboard(serial, density, expected, label):
    """Searching in portrait: the keyboard leaves a list area wider than high, which must keep the portrait count."""
    wide.rotate(serial, 0)
    search = base.wait_node(serial, timeout=8, rid="action_search")
    if search is None:
        return base.report(f"{label}: keyboard", False, "search action not found")
    base.tap(serial, search)
    # Digits only: some IMEs (XQ-AT72) turn typed letters into full-width ones, so "f0" would search a full-width f.
    base.shell(serial, "input text 0")
    time.sleep(2.5)
    shown = "mInputShown=true" in base.shell(serial, "dumpsys input_method | grep -m1 mInputShown")
    nodes = base.dump(serial)
    box = list_box(nodes)
    shape = f"list {width_dp(box, density):.0f} x {(box.bounds[3] - box.bounds[1]) / density:.0f}dp" if box else "list not found"
    listed = wide.check_list(serial, nodes, density, f"{label}: keyboard shown={shown}, {shape}", expected=expected) if box else False
    for _ in range(3):
        if base.find(base.dump(serial), rid="search_src_text") is None:
            break
        base.key(serial, "KEYCODE_BACK")
    return shown and listed


def to_main(serial, package):
    for _ in range(3):
        if "MainActivity" in base.shell(serial, "dumpsys activity activities | grep -m1 topResumedActivity"):
            return True
        base.key(serial, "KEYCODE_BACK")
    base.launch(serial, package)
    time.sleep(3)
    return "MainActivity" in base.shell(serial, "dumpsys activity activities | grep -m1 topResumedActivity")


def floating_switch(serial, values):
    """Opens the drawer and returns the switch of the floating button (None when not found)."""
    descs = (wide.text(values, "text_drawer_open"), wide.text(values, "text_drawer_close"))
    drawer = base.wait_for(serial, lambda n: n.desc in descs, timeout=15)
    if drawer is None:
        return None
    base.tap(serial, drawer)
    row = base.reveal(serial, text=wide.text(values, "text_floating_button"))
    if row is None:
        return None
    return base.wait_for(serial, lambda n: n.id == "sw" and abs(n.center[1] - row.center[1]) < 60, timeout=10)


def check_floating(serial, package, values, density, label):
    ops = base.shell(serial, f"appops get {package} SYSTEM_ALERT_WINDOW")
    if "allow" not in ops:
        print(f"SKIP {label}: floating script list (SYSTEM_ALERT_WINDOW: {ops.strip()!r}; not granted here, no system dialog is answered)")
        return None
    to_main(serial, package)
    switch = floating_switch(serial, values)
    if switch is None:
        return base.report(f"{label}: floating script list", False, "floating button switch not found")
    was_on = switch.checked
    if not was_on:
        base.tap(serial, switch)
    base.key(serial, "KEYCODE_BACK")
    base.key(serial, "KEYCODE_HOME")
    time.sleep(2)
    ball = base.floating_ball(serial, package)
    result = None
    if ball:
        width = int(re.search(r"(\d+)x", base.shell(serial, "wm size")).group(1))
        dx, dy = round(31 * density), round(-80 * density)
        if ball[0] > width // 2:
            dx = -dx
        base.shell(serial, f"input tap {ball[0]} {ball[1]}")
        time.sleep(1.5)
        base.shell(serial, f"input tap {ball[0] + dx} {ball[1] + dy}")
        time.sleep(2.5)
        nodes = base.dump(serial)
        if list_box(nodes) is not None:
            result = wide.check_list(serial, nodes, density, f"{label}: floating script list keeps auto")
    if result is None:
        result = base.report(f"{label}: floating script list", False, f"button={ball}, list not shown")
    # BACK only walks up the list of the overlay dialog: stop the app to close it and the button, put the stored switch
    # back (debug builds: run-as) and launch again.
    base.shell(serial, f"am force-stop {package}")
    if not was_on:
        base.shell(serial, f"run-as {package} sed -i '/floating_menu_shown/s/value=\"true\"/value=\"false\"/' shared_prefs/{package}_preferences.xml")
    print(f"     floating button switch put back to {'on' if was_on else 'off'}: {floating_shown(serial, package) == was_on}")
    base.launch(serial, package)
    time.sleep(4)
    return result


def floating_shown(serial, package):
    xml = base.shell(serial, f"run-as {package} sh -c 'cat shared_prefs/{package}_preferences.xml'")
    return '<boolean name="key_$_floating_menu_shown" value="true" />' in xml


def ensure_p4check(serial):
    if base.current_name(base.dump(serial)) != "p4check":
        base.enter(serial, "p4check")
    return base.current_name(base.dump(serial)) == "p4check"


def check_settings(serial, package, values, density, current, columns, label, shots, shot):
    """Settings > File manager: one item "Columns" whose summary reads as the path menu row for the [current] settings
    (the automatic counts estimated from the screen, as ExplorerColumnsDialog.estimatedCounts), a long click on it shows
    the column description, a click opens the dialog; portrait set to [columns] there updates the summary and applies on
    return."""
    wide.rotate(serial, 0)
    if not wide.open_panel(serial):
        return base.report(f"{label}: settings page", False, "panel not shown")
    if base.reveal(serial, rid="explorer_menu_file_manager_settings") is None:
        more = base.reveal(serial, rid="explorer_menu_more")
        if more is not None:
            base.tap(serial, more)
    entry = base.reveal(serial, rid="explorer_menu_file_manager_settings")
    if entry is None:
        base.close_panel(serial)
        return base.report(f"{label}: settings page", False, "row \"File manager settings\" not found")
    base.tap(serial, entry)
    title = wide.text(values, "text_multi_column")
    former = [wide.text(values, f"text_explorer_columns_{o}") for o in ORIENTATIONS]
    width_px, height_px, _ = wide.screen(serial)
    portrait_dp, display = width_px / density, (width_px / density, height_px / density)

    def counts_for(settings):
        return {"portrait": wide.columns_for(portrait_dp, settings["portrait"]), "landscape": other_count(portrait_dp, *display, settings["landscape"])}
    base.wait_node(serial, timeout=15, text=title)
    base.reveal(serial, text=title)

    def summary():
        nodes = base.dump(serial)
        node = base.find(nodes, text=title)
        below = [n for n in nodes if n.id == "summary" and node is not None and n.bounds[1] >= node.bounds[1] and n.bounds[1] - node.bounds[3] < 60 * density]
        return (min(below, key=lambda n: n.bounds[1]).text if below else None), [t for t in former if base.find(nodes, text=t)]

    before, leftover = summary()
    expected = summary_for(values, current, counts_for(current))
    base.screenshot(serial, shots, shot)
    base.report(f"{label}: settings page item", before == expected and not leftover, f"summary {before!r}, expected {expected!r}, former items {leftover}")
    shown = base.tap_text(serial, title, long=True, timeout=8) and details_shown(serial, values)
    base.report(f"{label}: settings page long click", shown, f"details shown={shown}")
    applied = False
    chosen = dict(current, portrait=columns)
    if base.tap_text(serial, title, timeout=8) and wide.dialog_root(serial):
        checked = checked_of(select(serial, {"portrait": columns}))
        close = base.find(base.dump(serial), rid="md_buttonDefaultPositive")
        if close is not None:
            base.tap(serial, close)
        after, _ = summary()
        applied = checked["portrait"] == [effective(serial, {"portrait": columns})["portrait"]] and after == summary_for(values, chosen, counts_for(chosen))
        print(f"     settings page: checked {checked}, summary {after!r}")
    base.report(f"{label}: settings page choice", applied, f"portrait set to {columns} in the settings page")
    base.key(serial, "KEYCODE_BACK")
    time.sleep(2)
    to_main(serial, package)
    nodes = base.dump(serial)
    result = wide.check_list(serial, nodes, density, f"{label}: after the settings page", expected=counts_for(chosen)["portrait"])
    base.screenshot(serial, shots, shot.replace(".png", f"-portrait-{columns}.png"))
    check_compact(serial, values, density, f"{label}: after the settings page", shots, shot.replace(".png", f"-portrait-{columns}-menu.png"))
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("serial")
    parser.add_argument("--apk")
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--values", default="values")
    parser.add_argument("--orientations", default="portrait,landscape")
    numbers = [str(n) for n in range(1, wide.COLUMNS_STORED_MAX + 1)]
    parser.add_argument("--portrait", default="3", choices=["auto"] + numbers)
    parser.add_argument("--landscape", default="4", choices=["auto"] + numbers)
    parser.add_argument("--settings", choices=numbers)
    parser.add_argument("--floating", action="store_true")
    parser.add_argument("--no-chooser", dest="chooser", action="store_false")
    parser.add_argument("--shots")
    parser.add_argument("--prefix", default="p4b")
    args = parser.parse_args()
    serial, package, values = args.serial, args.package, args.values
    orientations = [o for o in args.orientations.split(",") if o in ORIENTATIONS]
    if args.shots:
        pathlib.Path(args.shots).mkdir(parents=True, exist_ok=True)
    if args.apk:
        out = base.adb(serial, "install", "-r", "-d", args.apk, timeout=300).stdout.decode("utf-8", "replace")
        base.report("install -r -d", "Success" in out, out.strip().splitlines()[-1] if out.strip() else "")

    accelerometer, user_rotation = wide.setting(serial, "accelerometer_rotation"), wide.setting(serial, "user_rotation")
    if not (accelerometer.isdigit() and user_rotation.isdigit()):
        raise SystemExit(f"cannot read the rotation settings of {serial} (offline?): {accelerometer!r} / {user_rotation!r}")
    before = stored_columns(serial, package)
    root = wide.working_directory(serial, package)
    check_dir = f"{root}/p4check"
    print(f"     rotation {accelerometer} / {user_rotation}, stored columns {before or 'none'}, working directory {root}")
    base.shell(serial, f"mkdir -p '{check_dir}' && cd '{check_dir}' && for i in 01 02 03 04 05 06; do mkdir -p d$i; done"
                       f" && for i in 01 02 03 04 05 06 07 08 09 10 11 12; do touch f$i.js; done")
    _, _, density = wide.screen(serial)
    try:
        wide.rotate(serial, 0)
        base.shell(serial, f"am force-stop {package}")
        base.launch(serial, package)
        time.sleep(4)
        welcome, gone = close_welcome(serial, package)
        base.report("setup: welcome prompt", gone, welcome)
        nodes = wide.open_panel(serial)
        home = base.find(nodes, rid="explorer_menu_home")
        if home:
            base.tap(serial, home)
        else:
            base.close_panel(serial)
        base.report("setup: open p4check", base.enter(serial, "p4check"), check_dir)
        automatic = {o: "auto" for o in ORIENTATIONS}
        if any(before.get(o, "auto") != "auto" for o in ORIENTATIONS):
            choose(serial, values, density, "setup: back to auto", automatic)

        for orientation in orientations:
            check_orientation(serial, values, orientation, automatic, f"{orientation} auto", args.shots,
                              f"{args.prefix}-{orientation}-auto.png", f"{args.prefix}-{orientation}-panel.png")

        manual = {"portrait": args.portrait, "landscape": args.landscape}
        wide.rotate(serial, 1 if orientations[-1] == "landscape" else 0)
        choose(serial, values, density, f"{orientations[-1]}: choose {manual}", manual, args.shots, f"{args.prefix}-dialog.png", check_width=True)
        for orientation in reversed(orientations):
            check_orientation(serial, values, orientation, manual, f"{orientation} manual", args.shots,
                              f"{args.prefix}-{orientation}-manual.png", None, f"{args.prefix}-{orientation}-manual-menu.png")
            if args.chooser:
                check_chooser(serial, values, density, f"{orientation} manual")
        if "portrait" in orientations and args.portrait != args.landscape:
            check_keyboard(serial, density, None if args.portrait == "auto" else int(args.portrait), "portrait manual")
        if args.floating:
            check_floating(serial, package, values, density, "manual")
            to_main(serial, package)
            base.report("floating: back in p4check", ensure_p4check(serial))
        if args.settings:
            check_settings(serial, package, values, density, manual, args.settings, "settings", args.shots, f"{args.prefix}-settings.png")
    finally:
        if base.adb(serial, "get-state").stdout.decode("utf-8", "replace").strip() != "device":
            base.report("restore", False, f"device offline: restore accelerometer_rotation {accelerometer}, user_rotation "
                                          f"{user_rotation}, the column settings {before or 'none'} and remove {check_dir} by hand")
            return 1
        base.shell(serial, f"settings put system user_rotation {user_rotation}")
        base.shell(serial, f"settings put system accelerometer_rotation {accelerometer}")
        if before and selectable(serial, before):
            # Put the stored values back through the dialog (the app is still running in the foreground).
            to_main(serial, package)
            choose(serial, values, density, "restore", {o: before.get(o, "auto") for o in ORIENTATIONS})
        elif before:
            # Counts above the limits of this display (stored on a larger one) have no enabled button in the dialog.
            base.report("restore: stored counts written back", write_stored_columns(serial, package, before), str(before))
        else:
            base.report("restore: column settings removed", remove_stored_columns(serial, package))
        base.shell(serial, f"am force-stop {package}")
        base.shell(serial, f"rm -rf '{check_dir}'")
        restored = (wide.setting(serial, "accelerometer_rotation"), wide.setting(serial, "user_rotation"))
        print(f"     restored rotation {restored[0]} / {restored[1]}, stored columns {stored_columns(serial, package) or 'none'}, p4check removed")
    failed = wide.results_failed()
    print(f"{len(base.results) - failed} / {len(base.results)} PASS")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
