#!/usr/bin/env python3
"""Inventory of the controls of the dialogs of the host other than their buttons (docs/multi-column/ROADMAP.md P13.1).

Every control that MaterialDialog tints itself (the prompt check box, the single and multiple choices, the input, the
progress bars, the links of the content, the checkable options of the title menu) is assigned to the dialog it belongs
to, with the color the code gives it: none, or `widgetColor` / `widgetThemeColor` and so on. The controls inside custom
contents are found by the layouts and constructors of the files that call `customView`, and the dialogs of other
libraries are listed. The parser is the one of dialog_button_inventory.py (static, conditions count as given).

zh-CN: 宿主对话框里按钮以外的控件的清点 (docs/multi-column/ROADMAP.md P13.1). 由 MaterialDialog 自己着色的控件 (复选框提示,
单选与多选列表, 输入框, 进度条, 正文链接, 标题菜单的可勾选项) 归到所属的对话框, 记下代码给的颜色: 没有, 或 `widgetColor` /
`widgetThemeColor` 等. 自定义内容里的控件按调用 `customView` 的文件里的布局与构造查找, 其他库的对话框另列. 解析器沿用
dialog_button_inventory.py (静态分析, 条件分支里的也算).

Usage: python tools/multi-column/dialog_widget_inventory.py [--out FILE.md] [--json FILE.json] [--rev REV]
"""

import argparse
import collections
import importlib.util
import io
import json
import os
import re
import subprocess
import sys
import tarfile

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location("dialog_button_inventory", os.path.join(HERE, "dialog_button_inventory.py"))
buttons = importlib.util.module_from_spec(spec)
spec.loader.exec_module(buttons)
LF = chr(10)

CONTROLS = {
    "checkBoxPrompt": "prompt", "checkBoxPromptRes": "prompt",
    "itemsCallbackSingleChoice": "single", "itemsCallbackMultiChoice": "multi",
    "input": "input", "inputRange": "range", "inputRangeRes": "range", "progress": "progress",
    "progressIndeterminateStyle": "progressStyle", "customView": "custom", "adapter": "adapter",
}
COLORS = {
    "widgetColor": "widget", "widgetColorRes": "widget", "widgetColorAttr": "widget", "widgetThemeColor": "widgetTheme",
    "choiceWidgetColor": "choice", "choiceWidgetThemeColor": "choiceTheme",
    "linkColor": "link", "linkColorRes": "link", "linkColorAttr": "link",
}
NAMES = sorted(set(CONTROLS) | set(COLORS), key=len, reverse=True)
SITE = re.compile(r"\b(%s)\s*(?=[({])" % "|".join(NAMES))
REFERENCE = re.compile(r"\bDialogUtils(?:\.INSTANCE)?\s*(?:\.|::)\s*(widgetThemeColor|choiceWidgetThemeColor)\b")
TITLES = collections.OrderedDict((
    ("prompt", "prompt check box"), ("single", "single choice list"), ("multi", "multiple choice list"),
    ("input", "input (underline, cursor, handles)"), ("horizontal", "horizontal progress bar"),
    ("circular", "circular progress bar"), ("range", "count of the input"), ("option", "checkable option of the title menu"),
))
# Blue by default when the code gives none: the count of an input takes the color of the content (or the error color).
# zh-CN: 没有指定颜色时默认取蓝色的控件; 输入框的字数提示取正文色 (或错误色), 不在其内.
BLUE = ("prompt", "single", "multi", "input", "horizontal", "circular", "option")
SURFACES = ("host", "packaged", "script", "editor", "library")


class Widgets(buttons.Inventory):
    """Assigns the calls of [SITE] to the dialogs with the owner rules of the button inventory."""

    def __init__(self, files):
        super().__init__(files)
        self.sites = []
        self.ignored = []
        self._factories = self._find_factories()

    def _find_factories(self):
        """Names of the functions that return a builder, with the place of their bodies."""
        names = {}
        for src in self.files:
            for m in re.finditer(r"\bfun\s+(?:<[^>]*>\s*)?(?:[\w.]+\.)?(\w+)\s*\(", src.code):
                end = src.match.get(m.end() - 1, m.end()) + 1
                tail = src.code[end:end + 160]
                if re.match(r"\s*:\s*[\w.]*Builder\b", tail):
                    names.setdefault(m.group(1), []).append((src, end))
                value = re.match(r"\s*=\s*([\w.]+)\s*\(", tail)
                if value and self.builder_name(value.group(1)):
                    names.setdefault(m.group(1), []).append((src, end))
            for m in re.finditer(r"\b[\w.]*Builder\s+(\w+)\s*\([^;{}]*\)\s*(?:throws [\w, ]+)?\{", src.code):
                names.setdefault(m.group(1), []).append((src, m.end() - 1))
        return {k: v for k, v in names.items() if k not in ("build", "show")}

    def _factory_colors(self, name):
        """The kinds of color that the function which returns a builder gives it, as far as the text of its body tells."""
        given = set()
        for src, start in self._factories.get(name, ()):
            body = re.match(r"[^={]*([={])", src.code[start:])
            if not body:
                continue
            o = start + body.end() - 1
            end = src.match.get(o, o) if src.code[o] == "{" else self._chain_end(src, o + 1 + len(re.match(r"\s*", src.code[o + 1:]).group()))
            given |= {COLORS[m.group(1)] for m in SITE.finditer(src.code[o:end]) if m.group(1) in COLORS}
        return given

    def run(self):
        super().run()
        for src in self.files:
            for m in SITE.finditer(src.code):
                self._control(src, m)
            for m in REFERENCE.finditer(src.code):
                self._reference(src, m)
        for d in self.dialogs.values():
            d.setdefault("controls", collections.OrderedDict())
            d.setdefault("given", set())
        for d in list(self.dialogs.values()):
            self._inherit_controls(d)
            if d["kind"] in ("call", "expr"):
                d["given"] |= self._factory_colors(d["type"].split(".")[-1])

    def _control(self, src, m):
        if re.search(r"(\bfun\s+([\w.<>]+\.)?|\b(Builder|void|public|protected|boolean|int|static|final)\s+|::)$", src.code[max(0, m.start() - 60):m.start()]):
            return
        name = m.group(1)
        if src.code[max(0, m.start() - 12):m.start()].endswith("DialogUtils."):
            return
        if src.code[src.code.rfind(LF, 0, m.start()) + 1:m.start()].lstrip().startswith("import "):
            return
        p = src.back_ws(m.start() - 1)
        dotted = p >= 0 and src.code[p] == "."
        owner = self._owner_of_expression(src, src.chain_start(p)) if dotted else self._receiver_of_this(src, m.start())
        call = {"name": name, "path": src.path, "line": src.line(m.start()),
                "arg": src.arguments(m.end()) if src.code[m.end():m.end() + 1] == "(" else ""}
        if dotted and (owner is None or not self._is_builder(src, owner)):
            owner = self._preference(src, m.start()) or owner
        if owner is None or not self._is_builder(src, owner):
            self.ignored.append(call)
            return
        self._add(owner, call)

    def _is_builder(self, src, owner):
        if owner["kind"] in ("ctor", "class", "param", "extension"):
            return True
        root = owner["type"]
        if owner["kind"] == "call":
            return root.split(".")[-1] in self._factories or root.split(".")[-1] == "builder"
        if owner["kind"] == "lambda":
            return any(h in root for h in ("apply", "run", "with", "also", "let", "onBuilder", "builder", "configure"))
        head = src.head(owner["pos"]) if owner["path"] == src.path else ""
        return head.split(".")[-1] in self._factories or bool(re.search(r"[Bb]uilder", head + " " + root))

    def _preference(self, src, pos):
        """The dialog of a preference, whose builder comes from the superclass (`super.getBuilder().also { builder -> }`)."""
        o = src.enclosing_open(pos, "{")
        while o >= 0:
            if re.search(r"\bsuper\.getBuilder\(\)\s*\.\s*(also|apply|let|run)\s*$", src.code[max(0, o - 80):o]):
                return self._record(src, o, "extension", "super.getBuilder")
            o = src.enclosing_open(o, "{")
        return None

    def _reference(self, src, m):
        """`DialogUtils.widgetThemeColor(builder)` of Java, or `.let(DialogUtils::widgetThemeColor)`."""
        name, after = m.group(1), m.end()
        if src.code[src.code.rfind(LF, 0, m.start()) + 1:m.start()].lstrip().startswith("import "):
            return
        call = {"name": name, "path": src.path, "line": src.line(m.start()), "arg": ""}
        owner = None
        if src.code[after:after + 1] == "(":
            start = after + 1 + len(re.match(r"\s*", src.code[after + 1:]).group())
            owner = self._owner_of_expression(src, start)
        if owner is None:
            self.ignored.append(call)
            return
        self._add(owner, call)

    @staticmethod
    def _add(owner, call):
        controls = owner.setdefault("controls", collections.OrderedDict())
        given = owner.setdefault("given", set())
        name = call["name"]
        if name in COLORS:
            given.add(COLORS[name])
            owner.setdefault("color_lines", []).append("%s:%d" % (name, call["line"]))
        else:
            controls.setdefault(CONTROLS[name], []).append(call)

    def _inherit_controls(self, d):
        if d["kind"] != "ctor":
            return
        name, seen = d["type"], set()
        while name in self.classes and name not in seen:
            seen.add(name)
            if name in self.class_owner:
                src, pos, _ = self.class_owner[name]
                cls = self.dialogs.get((src.path, pos))
                if cls and cls is not d:
                    d["given"] |= cls.get("given", set())
                    for kind, calls in cls.get("controls", {}).items():
                        d["controls"].setdefault(kind, [dict(c, inherited=True) for c in calls])
            name = self.classes[name] or ""


def surface(path):
    place = buttons.surface(path)
    if "/runtime/api/modules/dialogs/" in path:
        return "script"  # JsDialogBuilder.
    return "packaged" if place == "host" and path.startswith("app/src/inrt") else place


def rows_of(inv):
    used = {d["type"] for d in inv.dialogs.values() if d["kind"] == "ctor"}
    rows = []
    for d in sorted(inv.dialogs.values(), key=lambda x: (x["path"], x["pos"])):
        if d["kind"] == "class" and d["type"].split(" ", 1)[1] in used:
            continue
        given = d.get("given", set())
        for kind, calls in d.get("controls", {}).items():
            if kind in ("progressStyle", "custom", "adapter"):
                continue
            if kind != "progress":
                rows.append(row(d, kind, calls[0], explicit(kind, given)))
                continue
            # The shapes of a progress dialog: determinate or horizontal in style, else circular; a dialog may take either.
            # zh-CN: 进度对话框的形状: 有进度值或指定了水平样式的为水平, 否则为圆形; 同一处可能两种都有.
            shapes = {}
            for call in calls:
                style = d["controls"].get("progressStyle", [])
                horizontal = call["arg"].split(",")[0].strip() != "true" or any("false" not in s["arg"] for s in style)
                shapes.setdefault("horizontal" if horizontal else "circular", call)
            rows += [row(d, shape, call, explicit(kind, given)) for shape, call in shapes.items()]
    return rows


def row(d, kind, call, color):
    return {"path": d["path"], "line": d["line"] if call.get("inherited") else call["line"], "dialog": d["line"],
            "type": d["type"], "kind": d["kind"], "surface": surface(d["path"]), "control": kind, "color": color}


def explicit(kind, given):
    if kind in ("single", "multi") and "choice" in given or "widget" in given:
        return "other"
    if kind in ("single", "multi") and "choiceTheme" in given or "widgetTheme" in given:
        return "theme"
    return "none"


# Links: the content of a dialog (`linkColor`), by what makes a link of it.
LINKS = re.compile(r"\bLinkify\s*\.\s*addLinks|\bautoLinkMask\s*=|\.setAutoLinkMask\(|\bHtml(?:Compat)?\s*\.\s*fromHtml|\b(?:URLSpan|ClickableSpan)\b\s*[({]")
OPTION = re.compile(r"\bOptionMenuItemSpec\s*\(")


def links_of(inv):
    places = []
    for src in inv.files:
        if src.path.startswith("modules/") or not re.search(r"MaterialDialog|DialogBuilder", src.code):
            continue
        for m in LINKS.finditer(src.code):
            places.append((surface(src.path), src.path, src.line(m.start()), re.sub(r"\s", "", m.group()).rstrip("({")))
    return places


def options_of(inv):
    """Options of a title menu with a check box: a third argument, or `checked = `."""
    places = []
    for src in inv.files:
        if src.path.startswith("modules/"):
            continue
        for m in OPTION.finditer(src.code):
            o = m.end() - 1
            end = src.match.get(o, o)
            depth, commas = 0, 0
            i = o + 1
            while i < end:
                c = src.code[i]
                if c in "([{":
                    i = src.match.get(i, i)
                elif c == ",":
                    commas += 1
                i += 1
            values = commas + (0 if src.code[o + 1:end].rstrip().endswith(",") else 1)
            if values >= 3 or "checked =" in src.code[o + 1:end]:
                places.append((surface(src.path), src.path, src.line(m.start())))
    return places


# Custom contents.

TAG = re.compile(r"<([\w.]*(?:CheckBox|RadioButton|EditText|ProgressBar|SeekBar|Switch(?:Compat|Material)?|TextInputLayout))(?=[\s>])")
CTOR = re.compile(r"(?<![\w.])(?:new\s+)?((?:AppCompat|Material)?(?:CheckBox|RadioButton|EditText|ProgressBar|SeekBar|Switch(?:Compat)?)|TextInput(?:Layout|EditText))\s*\(")
TINT = r"TintList|setThemeColorPrimary|setColorPrimary|ColorFilter|tintLoadingProgress|applyProgressThemeColorTintLists|WidgetColors|setButtonDrawable"


def load_layouts(rev):
    paths = ("app/src/main/res/layout", "app/src/app/res/layout")
    names = (buttons.git("ls-tree", "-r", "--name-only", rev, *paths) if rev else buttons.git("ls-files", *paths)).splitlines()
    layouts = {}
    archive = None
    if rev:
        data = subprocess.run(("git", "-C", buttons.ROOT, "-c", "core.autocrlf=false", "archive", rev, *paths), capture_output=True, check=True).stdout
        archive = tarfile.open(fileobj=io.BytesIO(data))
    for name in names:
        if not name.endswith(".xml"):
            continue
        if rev:
            text = archive.extractfile(name).read().decode("utf-8")
        else:
            with open(os.path.join(buttons.ROOT, name), encoding="utf-8") as f:
                text = f.read()
        layouts[os.path.basename(name)[:-4]] = text
    return layouts


def layout_controls(name, layouts, seen=()):
    if name not in layouts or name in seen:
        return []
    text, result, themed_until = layouts[name], [], -1
    for m in re.finditer(TAG.pattern + r'|layout="@layout/(\w+)"', text):
        if m.group(2):
            result += layout_controls(m.group(2), layouts, seen + (name,))
            continue
        tag = m.group(1)
        block = text[m.start():text.find(">", m.end())]
        ident = re.search(r'android:id="@\+?id/(\w+)"', block)
        if tag.endswith("ThemeColorTextInputLayout"):
            close = text.find("</" + tag, m.end())
            themed_until = max(themed_until, close)
        themed = "ThemeColor" in tag or tag.endswith(".PrefSwitch") or m.start() < themed_until
        result.append((tag.split(".")[-1], ident.group(1) if ident else "", themed or bool(re.search(r':(button|progress|thumb|backgroundT)\w*int="', block))))
    return result


def camel(name):
    head, *rest = name.split("_")
    return head + "".join(w[:1].upper() + w[1:] for w in rest)


def custom_of(inv, layouts):
    """Controls of the custom contents: (surface, path, line, class, name, color)."""
    result = []
    bindings = {camel(n)[:1].upper() + camel(n)[1:] + "Binding": n for n in layouts}
    for src in inv.files:
        calls = [m for m in re.finditer(r"\bcustomView\s*\(", src.code) if not re.search(r"\bfun\s+$", src.code[max(0, m.start() - 6):m.start()])]
        if not calls or src.path.startswith("modules/"):
            continue
        inspector = "InspectorTheme" in src.code
        names = [n for n in dict.fromkeys(re.findall(r"R\.layout\.(\w+)", src.code) + [bindings[b] for b in re.findall(r"\b(\w+Binding)\b", src.code) if b in bindings])
                 if not re.match(r"(mt_)?activity_|fragment_|editor_view", n)]
        place = surface(src.path)
        for n in names:
            for tag, ident, themed in layout_controls(n, layouts):
                if tag == "TextInputLayout" or tag.endswith("SeekBar") and themed:
                    if themed:
                        continue
                color = "theme" if themed or tinted(src, ident) else "inspector" if inspector else "none"
                result.append((place, src.path, src.line(calls[0].start()), tag, "%s#%s" % (n, ident), color))
        for m in CTOR.finditer(src.code):
            before = src.code[max(0, m.start() - 12):m.start()]
            if re.search(r"(\bclass\s+|:\s*|\bis\s+)$", before) and not re.search(r"new\s+$", m.group(0)[:4]):
                continue
            end = src.match.get(m.end() - 1, m.end())
            body = src.code[m.start():end + 1]
            apply = re.match(r"\s*\.\s*(?:apply|also)\s*\{", src.code[end + 1:])
            if apply:
                o = end + 1 + apply.end() - 1
                body += src.code[o:src.match.get(o, o)]
            var = re.search(r"(?:\bval\s+|\bvar\s+|\b%s\s+)(\w+)\s*=\s*$" % m.group(1), src.code[max(0, m.start() - 80):m.start()])
            color = "theme" if re.search(TINT, body) or var and tinted(src, var.group(1), src.enclosing_open(m.start(), "{")) else "inspector" if inspector else "none"
            result.append((place, src.path, src.line(m.start()), m.group(1), var.group(1) if var else "", color))
    return result


def tinted(src, name, block=-1):
    """Whether the code of the file (or of the block that opens at [block]) gives the control [name] a color."""
    if not name:
        return False
    code = src.code[block:src.match[block]] if block >= 0 else src.code
    n = "(?:%s|%s)" % (re.escape(name), re.escape(camel(name)))
    return bool(re.search(r"\b%s\b[^;\n]{0,80}(?:%s)|(?:%s)\w*\([^;\n)]{0,80}\b%s\b" % (n, TINT, TINT, n), code)
                or re.search(r"\b%s\b\)?\s*(?:\?\.)?\.?(?:apply|also)?\s*\{[^}]{0,200}(?:%s)" % (n, TINT), code))


ELSEWHERE = (
    ("AlertDialog (AppCompat / framework)", r"AlertDialog\.Builder\("),
    ("time / date pickers of the framework", r"(?<![\w.])(?:Time|Date)PickerDialog\((?!\s*\))"),
    ("pickers of material-date-time-picker", r"Material(?:Time|Date)PickerDialog\.newInstance\("),
    ("inputs of the palette (modules/color-picker)", r"\bhexEditText\s*=\s*contentView"),
    ("controls tinted after the dialog is built", r"\bapplyProgressThemeColorTintLists\(\)|\bmd_promptCheckbox\b"),
    ("color state lists of the theme color in other code", r"\bThemeColorHelper\.get(?:ThemeColor|ColorPrimary)StateList\("),
)


def elsewhere(inv):
    result = []
    for title, pattern in ELSEWHERE:
        places = []
        for src in inv.files:
            if src.path.startswith("modules/material-d"):
                continue
            for m in re.finditer(pattern, src.code):
                if not re.search(r"\b(fun|class)\s+([\w.]+\.)?$", src.code[max(0, m.start() - 30):m.start()]):
                    places.append("%s:%d" % (src.path, src.line(m.start())))
        result.append((title, places))
    return result


COLOR_NAMES = (("none", "none"), ("theme", "theme color (`widgetThemeColor`, `choiceWidgetThemeColor`)"), ("other", "another color"))


def report(inv, rows, options, links, custom):
    short = buttons.short
    dialogs = {(r["path"], r["dialog"]) for r in rows}
    out = ["Controls that the dialog library tints: %d in %d dialogs (%d files); calls on other receivers (not builders): %d." % (
        len(rows), len(dialogs), len({r["path"] for r in rows}), len(inv.ignored)), ""]
    places = [s for s in SURFACES if any(r["surface"] == s for r in rows)]
    out += ["| Control | Color in the source | %s | total |" % " | ".join(places), "|---|---|%s---:|" % ("---:|" * len(places))]
    for kind, title in TITLES.items():
        if kind == "option":
            count = collections.Counter(p[0] for p in options)
            out.append("| %s | (see the list below) | %s | %d |" % (title, " | ".join(str(count[s]) for s in places), len(options)))
            continue
        for color, name in COLOR_NAMES:
            part = [r for r in rows if r["control"] == kind and r["color"] == color]
            if part:
                count = collections.Counter(r["surface"] for r in part)
                out.append("| %s | %s | %s | %d |" % (title, name, " | ".join(str(count[s]) for s in places), len(part)))
    for color, name in COLOR_NAMES:
        part = [r for r in rows if r["color"] == color and r["control"] in BLUE]
        count = collections.Counter(r["surface"] for r in part)
        out.append("| **all that are blue by default** | %s | %s | %d |" % (name, " | ".join(str(count[s]) for s in places), len(part)))
    count = collections.Counter((p[0], p[5]) for p in custom)
    out += ["", "Controls of custom contents (by file, static):", "", "| Color in the source | %s |" % " | ".join(SURFACES), "|---|%s" % ("---:|" * len(SURFACES))]
    for color, name in (("none", "none"), ("theme", "theme color"), ("inspector", "palette of the layout inspector")):
        out.append("| %s | %s |" % (name, " | ".join(str(count[(s, color)]) for s in SURFACES)))
    out += ["", "Controls without a color:", ""]
    groups = collections.OrderedDict()
    for r in rows:
        if r["color"] == "none" and r["control"] in BLUE:
            groups.setdefault((r["surface"], r["path"], r["dialog"], r["type"]), []).append(r)
    for place in SURFACES:
        part = [(k, v) for k, v in groups.items() if k[0] == place]
        if not part:
            continue
        out += ["- %s (%d)" % (place, sum(len(v) for _, v in part))]
        out += ["  - %s:%d%s %s" % (short(path), line, "" if kind == "MaterialDialog.Builder" else " [%s]" % kind, ", ".join(r["control"] for r in group))
                for (_, path, line, kind), group in part]
    out += ["", "Controls with a color:", ""]
    for r in rows:
        if r["color"] != "none":
            out.append("- %s:%d %s (%s, %s)" % (short(r["path"]), r["line"], r["control"], r["color"], r["surface"]))
    out += ["", "Links (what makes links of the text of a dialog or of another view in these files): %d" % len(links), ""]
    out += ["- %s:%d `%s` (%s)" % (short(p), line, what, place) for place, p, line, what in links]
    out += ["", "Checkable options of the title menu: %d" % len(options), ""]
    out += ["- %s:%d (%s)" % (short(p), line, place) for place, p, line in options]
    out += ["", "Controls of custom contents without a color: %d" % sum(c[5] == "none" for c in custom), ""]
    out += ["- %s:%d %s `%s` (%s)" % (short(p), line, tag, name, place) for place, p, line, tag, name, color in custom if color == "none"]
    out += ["", "Elsewhere:", ""]
    for title, found in elsewhere(inv):
        out.append("- %s: %d" % (title, len(found)))
        out += ["  - " + short(p) for p in found]
    return LF.join(out) + LF


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--out", help="write the tables and lists to this Markdown file")
    parser.add_argument("--json", help="write every control to this JSON file")
    parser.add_argument("--rev", help="read the sources of this revision instead of the working tree")
    args = parser.parse_args()
    inv = Widgets(buttons.load(args.rev))
    inv.run()
    rows = rows_of(inv)
    options, links, custom = options_of(inv), links_of(inv), custom_of(inv, load_layouts(args.rev))
    text = report(inv, rows, options, links, custom)
    if args.json:
        with open(args.json, "w", encoding="utf-8", newline=LF) as f:
            json.dump({"rows": rows, "options": options, "links": links, "custom": custom, "ignored": inv.ignored}, f, ensure_ascii=False, indent=1)
    if args.out:
        with open(args.out, "w", encoding="utf-8", newline=LF) as f:
            f.write(text)
        print(text.split(LF + "Controls without a color:")[0])
    else:
        print(text)
    return 0


if __name__ == "__main__":
    sys.exit(main())
