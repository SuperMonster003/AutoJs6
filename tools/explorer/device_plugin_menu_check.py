"""Device check of the plugin first-level menus in the file manager (docs/explorer/ROADMAP.md D21 / T24, P8.1): the
official plugins that declare menuGroupLabel in their Explorer Action catalog show their actions in a submenu named
after the plugin.

    py -3.12 -I tools/explorer/device_plugin_menu_check.py SERIAL [--package org.autojs.autojs6]
        [--plugins amber,folio,maple,shell,stack,terra] [--labels LABELS.json] [--shots DIR] [--prefix p8b]

Preconditions: a debug build with P7.5 installed (run-as reads the working directory), all files access granted, no
system dialog pending, and the plugins of --plugins installed and enabled. The check pushes small sample files to
<working directory>/p8check: v01.mp4, v02.mp4, a01.mp3, a02.mp3, b01.epub, i01.png, z01.zip and the folder d01.

--labels optionally names a JSON file {"<plugin display name>": {"<row>": ["<label>", ...]}} with the exact entries
expected in the submenu of that plugin for that row (in the language the app shows); without it a submenu only has to
be present and not empty. "selection" rows ("v01.mp4#selection") are the "More" menu of the selection toolbar.

Steps (each prints PASS / FAIL with the key values only):
  1. setup: push the samples, launch the app, go home through the path menu and open p8check;
  2. for every row, the menu of the row: the expected plugin menus are first-level entries named after the plugins,
     each submenu lists the expected entries, "More" is still last (screenshots <prefix>-<plugin>-<row>.png);
     3-Amber Player and 3-Terra Player register no file menu action, so their rows show no menu of theirs;
  3. selection toolbar (amber / terra): v01.mp4 + v02.mp4 / a01.mp3 + a02.mp3 selected (the selection actions take two
     or more files), the "More" menu of the toolbar lists the plugin's selection action (<prefix>-<plugin>-selection.png).

Only the app's own views are tapped (located with read-only uiautomator dumps); no system dialog is answered. Removed
at the end: p8check and the dump and screenshot files on the device. Exit code 0 when every step passes.
"""

import argparse
import json
import pathlib
import struct
import sys
import tempfile
import time
import zipfile
import zlib

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import device_menu_check as menu  # noqa: E402
import device_path_menu_check as base  # noqa: E402
import device_wide_layout_check as wide  # noqa: E402

PLUGINS = {
    "amber": "3-Amber Player",
    "folio": "3-Folio EPUB",
    "maple": "3-Maple Image",
    "shell": "3-Shell Terminal",
    "stack": "3-Stack Archive",
    "terra": "3-Terra Player",
}

# Row -> (directory?, plugins with a submenu on it, plugins without one).
ROWS = {
    "v01.mp4": (False, ["stack"], ["amber"]),
    "a01.mp3": (False, ["stack"], ["terra"]),
    "b01.epub": (False, ["folio"], []),
    "i01.png": (False, ["maple", "stack"], []),
    "z01.zip": (False, ["stack"], []),
    "d01": (True, ["maple", "shell", "stack"], []),
}

# Plugin -> the two rows whose selection toolbar lists its selection action (it takes two or more files).
SELECTION = {"amber": ("v01.mp4", "v02.mp4"), "terra": ("a01.mp3", "a02.mp3")}


def png_bytes():
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)
    header = struct.pack(">IIBBBBB", 2, 2, 8, 2, 0, 0, 0)
    raw = b"".join(b"\x00" + b"\xd0\x60\x30" * 2 for _ in range(2))
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b"")


def write_samples(folder):
    folder = pathlib.Path(folder)
    (folder / "d01").mkdir()
    (folder / "d01" / "i02.png").write_bytes(png_bytes())
    (folder / "i01.png").write_bytes(png_bytes())
    # Media rows are matched by extension and MIME type; the content is never played by the check.
    # The selection actions of the players take two or more files, hence v02 / a02.
    for name in ("v01.mp4", "v02.mp4"):
        (folder / name).write_bytes(b"\x00\x00\x00\x18ftypmp42\x00\x00\x00\x00mp42isom")
    for name in ("a01.mp3", "a02.mp3"):
        (folder / name).write_bytes(b"ID3\x03\x00\x00\x00\x00\x00\x00")
    with zipfile.ZipFile(folder / "z01.zip", "w") as archive:
        archive.writestr("p8.txt", "p8")
    with zipfile.ZipFile(folder / "b01.epub", "w") as book:
        book.writestr(zipfile.ZipInfo("mimetype"), "application/epub+zip")
        book.writestr("META-INF/container.xml", '<?xml version="1.0"?><container version="1.0" '
                      'xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles/></container>')


def to_check_dir(serial, package, name):
    base.shell(serial, f"am force-stop {package}")
    base.launch(serial, package)
    time.sleep(4)
    nodes = wide.open_panel(serial)
    home = base.find(nodes, rid="explorer_menu_home")
    if home:
        base.tap(serial, home)
    else:
        base.close_panel(serial)
    return base.enter(serial, name)


def submenu(serial, row, title):
    """Opens the menu of [row], then its entry [title]; returns the entries of the submenu (None when [title] is not a
    first-level entry)."""
    first = menu.open_row_menu(serial, row)
    if title not in first:
        menu.close_menus(serial)
        return first, None
    items = []
    if menu.tap_entry(serial, title):
        time.sleep(1.5)
        items = [i for i in menu.collect_popup(serial) if i != title]
    return first, items


def selection_more(serial, rows):
    """Selects [rows] (a long press on the first, a tap on the others) and opens the "More" menu of the selection
    toolbar; returns its entries."""
    for index, row in enumerate(rows):
        node = base.reveal(serial, text=row, rid="name", area=base.LIST)
        if node is None:
            return None
        base.tap(serial, node, long=index == 0)
    more = base.wait_node(serial, timeout=8, rid="selection_more")
    if more is None:
        return None
    base.tap(serial, more)
    return menu.collect_popup(serial)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("serial")
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--values", default="values-zh")
    parser.add_argument("--plugins", default=",".join(PLUGINS))
    parser.add_argument("--labels")
    parser.add_argument("--shots")
    parser.add_argument("--prefix", default="p8b")
    args = parser.parse_args()
    serial, package, shots, prefix = args.serial, args.package, args.shots, args.prefix
    plugins = [p for p in args.plugins.split(",") if p]
    labels = json.loads(pathlib.Path(args.labels).read_text(encoding="utf-8")) if args.labels else {}
    more = wide.text(args.values, "text_explorer_menu_more")
    if shots:
        pathlib.Path(shots).mkdir(parents=True, exist_ok=True)

    root = wide.working_directory(serial, package)
    check_dir = f"{root}/p8check"
    print(f"     working directory {root}, plugins {plugins}")
    try:
        with tempfile.TemporaryDirectory() as temp:
            local = pathlib.Path(temp) / "p8check"
            local.mkdir()
            write_samples(local)
            base.shell(serial, f"rm -rf '{check_dir}'")
            pushed = base.adb(serial, "push", str(local), root, timeout=120).returncode == 0
        base.report("setup: push samples", pushed, check_dir)
        base.report("setup: open p8check", to_check_dir(serial, package, "p8check"))

        for row, (directory, present, absent) in ROWS.items():
            for key in present:
                if key not in plugins:
                    continue
                title = PLUGINS[key]
                first, items = submenu(serial, row, title)
                base.screenshot(serial, shots, f"{prefix}-{key}-{row.replace('.', '-')}.png")
                if items is None:
                    base.report(f"{row}: {title} menu", False, "not a first-level entry: " + " | ".join(first))
                    continue
                expected = labels.get(title, {}).get(row)
                # Completeness, not order: the order within a plugin menu follows the catalog priorities.
                ok = sorted(items) == sorted(expected) if expected is not None else bool(items) and more not in items
                base.report(f"{row}: {title} menu", ok and first[-1:] == [more], " | ".join(items))
                menu.close_menus(serial)
            for key in absent:
                if key not in plugins:
                    continue
                first = menu.open_row_menu(serial, row)
                base.screenshot(serial, shots, f"{prefix}-{key}-{row.replace('.', '-')}.png")
                base.report(f"{row}: no {PLUGINS[key]} menu", bool(first) and PLUGINS[key] not in first, " | ".join(first))
                menu.close_menus(serial)

        for key, rows in SELECTION.items():
            if key not in plugins:
                continue
            items = selection_more(serial, rows)
            base.screenshot(serial, shots, f"{prefix}-{key}-selection.png")
            expected = labels.get(PLUGINS[key], {}).get(f"{rows[0]}#selection")
            name = " + ".join(rows)
            if items is None:
                base.report(f"{name}: selection More", False, "selection toolbar not found")
            elif expected is not None:
                base.report(f"{name}: selection More lists {PLUGINS[key]}", all(e in items for e in expected), " | ".join(items))
            else:
                base.report(f"{name}: selection More", bool(items), " | ".join(items))
            menu.close_menus(serial)
            close = base.find(base.dump(serial), rid="selection_close")
            if close is not None:
                base.tap(serial, close)
            else:
                base.key(serial, "KEYCODE_BACK")
    finally:
        base.shell(serial, f"am force-stop {package}")
        base.shell(serial, f"rm -rf '{check_dir}' {base.DUMP} {base.SHOT}")

    failed = sum(1 for passed in base.results if not passed)
    print(f"{len(base.results) - failed} / {len(base.results)} PASS")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
