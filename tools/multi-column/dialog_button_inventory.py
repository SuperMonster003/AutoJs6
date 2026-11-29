#!/usr/bin/env python3
"""Inventory of the action buttons of the dialogs of the host (docs/multi-column/ROADMAP.md P12.1).

Every positive / negative / neutral button given to a MaterialDialog.Builder (or one of its subclasses) in the Java and
Kotlin sources of the host and of modules/ is assigned to the dialog it belongs to, with its text, its color (a color in
the source, or none) and the number of buttons of the dialog. The parser is static: calls inside conditions and lambdas
of a chain count as buttons of the dialog and are marked as conditional.

zh-CN: 宿主对话框底部按钮的清点 (docs/multi-column/ROADMAP.md P12.1). 把 Java / Kotlin 源码 (宿主与 modules/) 里交给
MaterialDialog.Builder (及其子类) 的每个 positive / negative / neutral 按钮归到所属的对话框, 记下文字, 颜色 (源码里指定的
颜色, 或没有) 与该对话框的按钮数. 解析是静态的: 链上条件与 lambda 里的调用算作该对话框的按钮, 并标为有条件.

Usage: python tools/multi-column/dialog_button_inventory.py [--out FILE.md] [--json FILE.json] [--rev REV]
"""

import argparse
import bisect
import collections
import io
import json
import os
import re
import subprocess
import tarfile
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SCOPES = ("app/src/main/java", "app/src/app/java", "app/src/inrt", "app/src/debug/java", "app/src/release", "modules")
SKIPPED = ("modules/android-axml", "modules/apk-", "modules/android-arsc")
SLOTS = ("positive", "negative", "neutral")
CALL = re.compile(r"\b(positive|negative|neutral)(Text|Color|ColorRes|ColorAttr)\s*\(")
# Scope functions of Kotlin whose lambda receives the builder as `this` / as `it`.
THIS_SCOPES = {"apply", "run", "with"}
IT_SCOPES = {"also", "let"}
CANCEL_TEXT = re.compile(r"(^|[:_])cancel$")
LF = chr(10)


def git(*args):
    return subprocess.run(("git", "-C", ROOT) + args, capture_output=True, check=True).stdout.decode("utf-8")


class Source:
    """A source file with comments and string contents blanked out (offsets unchanged) and its brackets matched."""

    CHAR = re.compile(r"'([^'\\]|\\[^'u]|\\'|\\[u][0-9a-fA-F]{4})'")

    def __init__(self, path, text):
        self.path, self.text = path, text
        self.kotlin = path.endswith(".kt")
        self.out = list(text)
        self._mask_code(0, False)
        self.code = "".join(self.out)
        self.match = {}
        self._brackets()
        self.line_starts = [0] + [i + 1 for i, c in enumerate(text) if c == LF]

    def _blank(self, a, b):
        for k in range(a, min(b, len(self.out))):
            if self.out[k] != LF:
                self.out[k] = " "

    def _mask_string(self, i, end, raw):
        """Blanks a string from [i] (after the opening quote); code inside ${...} stays code."""
        text, n = self.text, len(self.text)
        start = j = i
        while j < n:
            if text.startswith(end, j):
                self._blank(start, j)
                return j + len(end)
            if not raw and text[j] == "\\":
                j += 2
                continue
            if self.kotlin and text.startswith("${", j):
                self._blank(start, j + 2)
                j = self._mask_code(j + 2, True)
                self._blank(j - 1, j)
                start = j
                continue
            if not raw and text[j] == LF:
                break
            j += 1
        self._blank(start, j)
        return j

    def _mask_code(self, i, nested):
        text, n = self.text, len(self.text)
        depth = 0
        while i < n:
            c = text[i]
            if text.startswith("//", i):
                j = text.find(LF, i)
                j = n if j < 0 else j
                self._blank(i, j)
                i = j
            elif text.startswith("/*", i):
                j = text.find("*/", i + 2)
                j = n if j < 0 else j + 2
                self._blank(i, j)
                i = j
            elif text.startswith('"""', i):
                i = self._mask_string(i + 3, '"""', True)
            elif c == '"':
                i = self._mask_string(i + 1, '"', False)
            elif c == "'":
                m = self.CHAR.match(text, i)
                if m:
                    self._blank(i + 1, m.end() - 1)
                    i = m.end()
                else:
                    i += 1
            elif nested and c == "{":
                depth += 1
                i += 1
            elif nested and c == "}":
                if depth == 0:
                    return i + 1
                depth -= 1
                i += 1
            else:
                i += 1
        return i

    def _brackets(self):
        stack = []
        pairs = {")": "(", "]": "[", "}": "{"}
        for i, c in enumerate(self.code):
            if c in "([{":
                stack.append(i)
            elif c in ")]}":
                while stack and self.code[stack[-1]] != pairs[c]:
                    stack.pop()
                if stack:
                    o = stack.pop()
                    self.match[o] = i
                    self.match[i] = o
        self._opens = sorted(k for k in self.match if self.code[k] in "([{")

    def line(self, pos):
        return bisect.bisect_right(self.line_starts, pos)

    def enclosing_open(self, pos, kinds="([{"):
        """The innermost bracket of [kinds] that encloses [pos], or -1."""
        k = bisect.bisect_left(self._opens, pos) - 1
        while k >= 0:
            o = self._opens[k]
            if self.match[o] > pos and self.code[o] in kinds:
                return o
            k -= 1
        return -1

    def back_ws(self, pos):
        while pos >= 0 and self.code[pos].isspace():
            pos -= 1
        return pos

    def back_ident(self, pos):
        """Start of the identifier that ends at [pos]."""
        while pos >= 0 and (self.code[pos].isalnum() or self.code[pos] in "_$@"):
            pos -= 1
        return pos + 1

    def chain_start(self, dot):
        """Start of the receiver expression whose member is selected by the dot at [dot]."""
        p = self.back_ws(dot - 1)
        while p >= 0:
            c = self.code[p]
            if c in "!?":
                p = self.back_ws(p - 1)
                continue
            if c in ")]}":
                o = self.match.get(p, -1)
                if o < 0:
                    return p
                q = self.back_ws(o - 1)
                if c == "}" and q >= 0 and self.code[q] == ")":
                    p = q
                    continue
                if q >= 0 and self.code[q] == ">":
                    q = self.back_ws(self.code.rfind("<", 0, q) - 1)
                if q < 0 or not (self.code[q].isalnum() or self.code[q] in "_$"):
                    return o
                s = self.back_ident(q)
                if self.code[s:q + 1] in ("if", "when", "while", "return", "else", "in"):
                    return o
            elif c.isalnum() or c in "_$":
                s = self.back_ident(p)
            else:
                return p + 1
            d = self.back_ws(s - 1)
            if d >= 0 and self.code[d] == ".":
                p = self.back_ws(d - 1)
                continue
            return s
        return 0

    def head(self, start):
        """Dotted name at [start] (constructor, function or variable)."""
        m = re.compile(r"(?:new\s+)?([A-Za-z_$][\w$]*(?:@[\w$]+)?(?:\s*\??\.\s*[A-Za-z_$][\w$]*)*)").match(self.code, start)
        return re.sub(r"\s+|\?", "", m.group(1)) if m else ""

    def arguments(self, name_end):
        """Text between the parentheses that open at or after [name_end]."""
        o = self.code.find("(", name_end)
        return " ".join(self.text[o + 1:self.match.get(o, o + 1)].split())


class Inventory:
    GENERIC_NAMES = ("Builder", "Pending", "Prompt", "Update", "DialogBuilder")

    def __init__(self, files):
        self.files = files
        self.classes = {"MaterialDialog.Builder": None}
        self.class_owner = {}
        self.dialogs = {}
        self.unresolved = []
        self._find_subclasses()

    # Builder classes.

    def _find_subclasses(self):
        changed = True
        while changed:
            changed = False
            for src in self.files:
                for start, name, parent, end in self._subclasses(src):
                    if parent == "Builder" or parent not in self.classes and parent.split(".")[-1] not in self.classes:
                        continue
                    full = name
                    if name in self.GENERIC_NAMES:
                        outer = self._outer(src, start)
                        full = (outer + "." if outer else "") + name
                    if full in self.classes:
                        continue
                    self.classes[full] = parent
                    self.class_owner[full] = (src, start, src.code.find("{", end))
                    changed = True

    @staticmethod
    def _subclasses(src):
        """(start, name, superclass, position after the superclass) of the classes with a superclass."""
        if not src.kotlin:
            for m in re.finditer(r"\bclass\s+(\w+)\s*(?:<[^>]*>)?\s+extends\s+([\w.]+)", src.code):
                yield m.start(), m.group(1), m.group(2), m.end()
            return
        supertype = re.compile(r"\s*:\s*([\w.]+)\s*\(")
        for m in re.finditer(r"\bclass\s+(\w+)\s*(?:<[^>]*>)?\s*(?:(?:private|internal)?\s*constructor\s*)?", src.code):
            end = m.end()
            if src.code[end:end + 1] == "(":
                end = src.match.get(end, end) + 1
            s = supertype.match(src.code, end)
            if s:
                yield m.start(), m.group(1), s.group(1), src.match.get(s.end() - 1, s.end())

    @staticmethod
    def _outer(src, pos):
        o = src.enclosing_open(pos, "{")
        found = re.findall(r"\b(?:class|object|interface)\s+(\w+)", src.code[max(0, o - 300):o]) if o >= 0 else []
        return found[-1] if found else ""

    def builder_name(self, name):
        """The builder class [name] refers to, or None."""
        if name in self.classes:
            return name
        for c in self.classes:
            if name.endswith("." + c):
                return c
        return name if name.endswith("MaterialDialog.Builder") else None

    # Records.

    def _record(self, src, pos, kind, name):
        key = (src.path, pos)
        if key not in self.dialogs:
            self.dialogs[key] = {
                "path": src.path, "pos": pos, "line": src.line(pos), "type": name, "kind": kind, "input": False,
                "slots": {s: {"texts": [], "colors": []} for s in SLOTS},
            }
        return self.dialogs[key]

    def _dialog(self, src, start, name):
        d = self._record(src, start, "ctor", name)
        if not d.get("scanned"):
            d["scanned"] = True
            d["input"] = bool(re.search(r"\.\s*input\s*\(", src.code[start:self._chain_end(src, start)]))
        return d

    @staticmethod
    def _chain_end(src, start):
        """End of the fluent chain that begins at [start]."""
        code, i = src.code, start
        step = re.compile(r"\s*[A-Za-z_$][\w$]*")
        bracket = re.compile(r"\s*(?:<[\w\s,.?*]*>)?\s*([({\[])")
        dot = re.compile(r"\s*(?:\?\.|!!\s*\.|\.)")
        while True:
            m = step.match(code, i)
            if not m:
                return i
            i = m.end()
            while True:
                b = bracket.match(code, i)
                if not b or b.group(1) == "{" and LF in code[i:b.start(1)]:
                    break
                i = src.match.get(b.start(1), len(code) - 1) + 1
            d = dot.match(code, i)
            if not d:
                return i
            i = d.end()

    def _class_dialog(self, full):
        src, pos, _ = self.class_owner[full]
        return self._record(src, pos, "class", "class " + full)

    # Owners of calls.

    def run(self):
        ctor = re.compile(r"(?<![\w.])([A-Za-z_][\w.]*)\s*\(")
        for src in self.files:
            for m in ctor.finditer(src.code):
                name = self.builder_name(m.group(1))
                if name and not self._is_declaration(src, m.start()):
                    self._dialog(src, m.start(1), name)
            for m in CALL.finditer(src.code):
                self._site(src, m)
        for d in list(self.dialogs.values()):
            self._inherit(d)

    @staticmethod
    def _is_declaration(src, pos):
        """Whether the name at [pos] is a supertype, a constructor declaration or a function declaration."""
        before = src.code[max(0, pos - 500):pos]
        if src.kotlin:
            return bool(re.search(r"\b(class\b[^{}]*|object\s*):\s*$|\bfun\s+$", before))
        return not re.search(r"\bnew\s+$", before)

    def _owner_of_expression(self, src, start, depth=0):
        """The dialog that the expression starting at [start] evaluates to."""
        name = src.head(start)
        root = name.split(".")[0].split("@")[0]
        if not name or depth > 8:
            return None
        dotted = re.compile(r"((?:new\s+)?)([A-Za-z_$][\w$]*(?:\s*\.\s*[A-Za-z_$][\w$]*)*)\s*\(").match(src.code, start)
        if dotted:
            full = self.builder_name(re.sub(r"\s", "", dotted.group(2)))
            if full:
                return self._dialog(src, dotted.start(2), full)
        anonymous = re.compile(r"object\s*:\s*([\w.]+)\s*\(").match(src.code, start)
        if anonymous and self.builder_name(anonymous.group(1)):
            return self._record(src, start, "ctor", self.builder_name(anonymous.group(1)))
        if root == "it" or self._lambda_with(src, start, root) is not None:
            brace = self._lambda_with(src, start, root)
            if brace is not None:
                return self._owner_of_lambda(src, brace, depth + 1)
        if root in ("this", "super"):
            return self._receiver_of_this(src, start, depth + 1)
        declared = self._declaration(src, root, start)
        if declared is None:
            return self._record(src, start, "call", name)
        kind, at = declared
        if kind == "expr":
            owner = self._owner_of_expression(src, at, depth + 1)
            if owner is not None:
                return owner
        return self._record(src, at, kind, root)

    @staticmethod
    def _lambda_params(src, brace):
        m = re.compile(r"\{\s*([\w\s,:.<>?()]*?)\s*->").match(src.code, brace)
        return [p.split(":")[0].strip() for p in m.group(1).split(",")] if m else []

    def _lambda_with(self, src, pos, name):
        """The lambda around [pos] whose parameter is [name]."""
        o = src.enclosing_open(pos, "{")
        while o >= 0:
            params = self._lambda_params(src, o)
            if name in params or name == "it" and not params and self._scope_name(src, o) in IT_SCOPES:
                return o
            o = src.enclosing_open(o, "{")
        return None

    @staticmethod
    def _scope_name(src, brace):
        """Name of the call the lambda at [brace] is passed to, or None."""
        p = src.back_ws(brace - 1)
        if p >= 0 and src.code[p] == ")":
            p = src.back_ws(src.match.get(p, 0) - 1)
        if p < 0 or not (src.code[p].isalnum() or src.code[p] == "_"):
            return None
        word = src.code[src.back_ident(p):p + 1].split("@")[0]
        return None if word in ("if", "else", "when", "for", "while", "try", "catch", "finally", "do", "init") else word

    def _owner_of_lambda(self, src, brace, depth):
        """The dialog that is the receiver of the scope function whose lambda opens at [brace]."""
        p = src.back_ws(brace - 1)
        args = None
        if src.code[p] == ")":
            args = src.match.get(p, 0)
            p = src.back_ws(args - 1)
        s = src.back_ident(p)
        d = src.back_ws(s - 1)
        word = src.code[s:p + 1].split("@")[0]
        if d >= 0 and src.code[d] == ".":
            return self._owner_of_expression(src, src.chain_start(d), depth + 1)
        if word == "with" and args is not None:
            return self._owner_of_expression(src, args + 1 + len(re.match(r"\s*", src.code[args + 1:]).group()), depth + 1)
        if word in THIS_SCOPES | IT_SCOPES:
            return self._receiver_of_this(src, s, depth + 1)
        return self._record(src, s, "lambda", word + " {}")

    def _receiver_of_this(self, src, pos, depth=0):
        """The dialog that a call without receiver at [pos] acts on."""
        if depth > 8:
            return None
        o = src.enclosing_open(pos, "{")
        while o >= 0:
            if src.kotlin and self._scope_name(src, o) in THIS_SCOPES:
                return self._owner_of_lambda(src, o, depth + 1)
            for full, (csrc, _, body) in self.class_owner.items():
                if csrc is src and body == o:
                    return self._class_dialog(full)
            header = src.code[max(0, o - 500):o]
            m = re.search(r"\bfun\s+(?:<[^>]*>\s*)?([\w.]*Builder)\.(\w+)\s*\([^{}]*$", header)
            if m:
                return self._record(src, o, "extension", m.group(1) + "." + m.group(2))
            m = re.search(r"\bobject\s*:\s*[\w.]*Builder\s*\([^{}]*$", header)
            if m:
                return self._record(src, max(0, o - 500) + m.start(), "ctor", "MaterialDialog.Builder")
            o = src.enclosing_open(o, "{")
        # A lambda that is passed on and later applied to a builder, e.g. of a drawer item.
        # zh-CN: 传给别处, 之后作用于 builder 的 lambda, 例如抽屉项的.
        o = src.enclosing_open(pos, "{")
        named = re.search(r"(\w+)\s*=\s*$", src.code[max(0, o - 120):o])
        name = named.group(1) if named else self._scope_name(src, o) if o >= 0 else None
        return self._record(src, o, "lambda", name + " {}") if src.kotlin and name else None

    @staticmethod
    def _declaration(src, name, pos):
        """("expr" | "param", position) of the nearest declaration or assignment of [name] before [pos]."""
        n = re.escape(name)
        best = None
        for p in (r"\b(?:val|var)\s+%s\b\s*(?::\s*[\w.<>?]+)?\s*=\s*" % n,
                  r"(?<![\w.])%s\s*=\s*(?=(?:new\s+)?[A-Z])" % n,
                  r"\b[A-Z][\w.]*(?:<[^>]*>)?\s+%s\s*=\s*" % n):
            for m in re.finditer(p, src.code[:pos]):
                if best is None or m.end() > best[1]:
                    best = ("expr", m.end())
        for m in re.finditer(r"\b%s\s*:\s*[\w.]*Builder\b|\b[\w.]*Builder\s+%s\b\s*[,)]" % (n, n), src.code[:pos]):
            if best is None or m.start() > best[1]:
                best = ("param", m.start())
        return best

    def _site(self, src, m):
        slot, what = m.group(1), m.group(2)
        if re.search(r"(\bfun\s+([\w.]+\.)?|\b(Builder|void|public|protected)\s+)$", src.code[max(0, m.start() - 60):m.start()]):
            return
        p = src.back_ws(m.start() - 1)
        if p >= 0 and src.code[p] == ".":
            owner = self._owner_of_expression(src, src.chain_start(p))
        else:
            owner = self._receiver_of_this(src, m.start())
        call = {"arg": src.arguments(m.end() - 1), "line": src.line(m.start()), "conditional": self._conditional(src, m.start(), owner)}
        if owner is None:
            self.unresolved.append(dict(call, path=src.path, slot=slot, what=what))
            return
        owner["slots"][slot]["texts" if what == "Text" else "colors"].append(call)

    @staticmethod
    def _conditional(src, pos, owner):
        """Whether the call is inside a condition that starts after the dialog it belongs to."""
        if owner is None or owner["path"] != src.path:
            return False
        o = src.enclosing_open(pos, "{")
        while o > owner["pos"]:
            header = src.code[max(0, o - 200):o].rstrip()
            if re.search(r"(\bif\s*\(.*\)|\belse|\bwhen\b[^{}]*|->|\?\.\s*\w+)$", header, re.S) and not header.endswith((".apply", ".also")):
                return True
            o = src.enclosing_open(o, "{")
        start = src.code.rfind(LF, 0, pos) + 1
        return bool(re.match(r"\s*(if\b|else\b|.*\?\.let\b)", src.code[start:pos])) and start > owner["pos"]

    def _inherit(self, d):
        """Texts and colors that the class of the builder sets count for its dialogs."""
        if d["kind"] != "ctor":
            return
        name, seen = d["type"], set()
        while name in self.classes and name not in seen:
            seen.add(name)
            if name in self.class_owner:
                src, pos, _ = self.class_owner[name]
                cls = self.dialogs.get((src.path, pos))
                for s in SLOTS if cls else ():
                    for k in ("texts", "colors"):
                        if not d["slots"][s][k]:
                            d["slots"][s][k] = [dict(r, inherited=True) for r in cls["slots"][s][k]]
            name = self.classes[name] or ""


def load(rev):
    names = git("ls-tree", "-r", "--name-only", rev, *SCOPES) if rev else git("ls-files", *SCOPES)
    files = []
    # One archive instead of one `git show` for each of the thousands of files.
    archive = None
    if rev:
        data = subprocess.run(("git", "-C", ROOT, "-c", "core.autocrlf=false", "archive", rev, *SCOPES), capture_output=True, check=True).stdout
        archive = tarfile.open(fileobj=io.BytesIO(data))
    for name in names.splitlines():
        if not name.endswith((".kt", ".java")) or "/test/" in name or "/androidTest" in name or name.startswith(SKIPPED):
            continue
        if name.startswith("modules/material-dialogs") and not re.search(r"/(prefs|color|folderselector)/", name):
            continue
        if rev:
            text = archive.extractfile(name).read().decode("utf-8")
        else:
            with open(os.path.join(ROOT, name), encoding="utf-8") as f:
                text = f.read()
        text = text.replace(chr(13), "")
        if "Builder" in text or CALL.search(text):
            files.append(Source(name, text))
    return files


def text_name(arg):
    m = re.fullmatch(r"(?:[\w.()]*getString\(|[\w.()]*getText\()?\s*((?:android\.)?)(?:\w+\.)?R\.string\.(\w+)\s*\)?", arg)
    if m:
        return ("android:" if m.group(1) else "") + m.group(2)
    return arg if len(arg) <= 60 else arg[:57] + "..."


def color_name(arg):
    return "dialog_button_default" if "R.color.dialog_button_default" in arg else re.sub(r".*R\.color\.", "", arg)


def surface(path):
    """Where a dialog is shown, as far as its buttons take their default color from somewhere else."""
    if path.startswith("modules/material-dialogs/"):
        return "library"  # Not used by the host. / 宿主没有用到.
    if path.endswith(("runtime/api/Dialogs.java", "dialog/JsDialogBuilder.java", "dialog/BlockedMaterialDialog.java")):
        return "script"
    if "/ui/edit/" in path and "SymbolsSettingsActivity" not in path:
        return "editor"  # Colored by EditorMaterialDialogThemeDelegate. / 由编辑器主题着色.
    return "host"


def classify(inv):
    used = {d["type"] for d in inv.dialogs.values() if d["kind"] == "ctor"}
    rows = []
    for d in sorted(inv.dialogs.values(), key=lambda x: (x["path"], x["pos"])):
        # A builder class counts through its constructions; only one without any counts by itself.
        # zh-CN: builder 类按其构造处计数; 没有构造处的才单独计.
        if d["kind"] == "class" and d["type"].split(" ", 1)[1] in used:
            continue
        shown = [s for s in SLOTS if d["slots"][s]["texts"]]
        implicit = d["input"] and "positive" not in shown
        count = len(shown) + (1 if implicit else 0)
        for s in SLOTS:
            slot = d["slots"][s]
            if not slot["texts"] and not (implicit and s == "positive"):
                continue
            texts = [text_name(t["arg"]) for t in slot["texts"]] or ["android:ok"]
            colors = [color_name(c["arg"]) for c in slot["colors"]]
            rows.append({
                "path": d["path"], "line": slot["texts"][0]["line"] if slot["texts"] and not slot["texts"][0].get("inherited") else d["line"],
                "dialog": d["line"], "type": d["type"], "kind": d["kind"], "surface": surface(d["path"]),
                "slot": s, "count": count, "text": " / ".join(texts), "colors": colors,
                "cancel": all(CANCEL_TEXT.search(t) for t in texts),
                "dynamic": any(not (t.startswith("android:") or re.fullmatch(r"\w*_\w*", t)) for t in texts),
                "color": "none" if not colors else "default" if set(colors) == {"dialog_button_default"} else "other",
                "conditional": any(t["conditional"] for t in slot["texts"]),
            })
    return rows


ELSEWHERE = (
    ("AlertDialog (AppCompat / framework) built in code", r"AlertDialog\.Builder\("),
    ("time / date pickers of the framework", r"(?<![\w.])(?:Time|Date)PickerDialog\((?!\s*\))"),
    ("buttons whose text changes after the dialog is built (setActionButton)", r"\.\s*setActionButton\(\s*DialogAction"),
    ("buttons whose color is set after the dialog is built", r"getActionButton\([^)]*\)\??\.?(?:setTextColor|textColor)"),
)


def elsewhere(inv):
    result = []
    for title, pattern in ELSEWHERE:
        places = []
        for src in inv.files:
            if src.path.startswith("modules/material-d"):
                continue
            for m in re.finditer(pattern, src.code):
                before = src.code[max(0, m.start() - 10):m.start()]
                if not re.search(r"\b(fun|class)\s+$", before):
                    places.append("%s:%d" % (src.path, src.line(m.start())))
        result.append((title, places))
    return result


def short(path):
    for prefix, mark in (("app/src/app/java/org/autojs/autojs/", "A/"), ("app/src/main/java/org/autojs/autojs/", "M/")):
        if path.startswith(prefix):
            return mark + path[len(prefix):]
    return path


def report(inv, rows):
    dialogs = [d for d in inv.dialogs.values() if d["kind"] == "ctor"]
    out = ["Builder constructions: %d in %d files; buttons: %d; calls that belong to no dialog: %d." % (
        len(dialogs), len({d["path"] for d in dialogs}), len(rows), len(inv.unresolved)), ""]
    out += ["| Color in the source | Buttons of the dialog | positive | negative (Cancel) | negative (other) | neutral |", "|---|---|---:|---:|---:|---:|"]
    for color, name in (("none", "none"), ("default", "`dialog_button_default`"), ("other", "another color")):
        for many in (False, True):
            part = [r for r in rows if r["color"] == color and (r["count"] > 1) == many]
            cells = (
                sum(r["slot"] == "positive" for r in part),
                sum(r["slot"] == "negative" and r["cancel"] for r in part),
                sum(r["slot"] == "negative" and not r["cancel"] for r in part),
                sum(r["slot"] == "neutral" for r in part),
            )
            out.append("| %s | %s | %d | %d | %d | %d |" % ((name, "two or more" if many else "one") + cells))
    none = [r for r in rows if r["color"] == "none"]
    out += ["", "Buttons without a color: %d (%s)." % (len(none), ", ".join(
        "%s %d" % (k, v) for k, v in sorted(collections.Counter(r["surface"] for r in none).items())))]
    edges = (
        ("Negative button of several that is not Cancel", lambda r: r["slot"] == "negative" and r["count"] > 1 and not r["cancel"]),
        ("Cancel that is not the negative button", lambda r: r["slot"] != "negative" and r["cancel"]),
        ("Negative button alone", lambda r: r["slot"] == "negative" and r["count"] == 1),
        ("Neutral button", lambda r: r["slot"] == "neutral"),
        ("Text decided at run time", lambda r: r["dynamic"]),
        ("Button shown under a condition", lambda r: r["conditional"]),
    )
    for title, test in edges:
        found = [r for r in none if test(r)]
        out += ["", "%s (no color): %d" % (title, len(found)), ""]
        out += ["- %s:%d %s `%s`" % (short(r["path"]), r["line"], r["slot"], r["text"]) for r in found]
    out += ["", "Dialogs with a button without a color (`*` has a color, `?` is shown under a condition):", ""]
    groups = collections.OrderedDict()
    for r in rows:
        groups.setdefault((r["path"], r["dialog"], r["type"]), []).append(r)
    for (path, line, kind), group in groups.items():
        if any(r["color"] == "none" for r in group):
            out.append("- %s:%d%s %s" % (short(path), line, "" if kind == "MaterialDialog.Builder" else " [%s]" % kind, ", ".join(
                "%s `%s`%s%s" % (r["slot"], r["text"], "" if r["color"] == "none" else "*", "?" if r["conditional"] else "") for r in group)))
    out += ["", "Elsewhere:", ""]
    for title, places in elsewhere(inv):
        out.append("- %s: %d" % (title, len(places)))
        out += ["  - " + short(p) for p in places]
    return LF.join(out) + LF


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--out", help="write the tables and lists to this Markdown file")
    parser.add_argument("--json", help="write every button to this JSON file")
    parser.add_argument("--rev", help="read the sources of this revision instead of the working tree")
    args = parser.parse_args()
    inv = Inventory(load(args.rev))
    inv.run()
    rows = classify(inv)
    text = report(inv, rows)
    if args.json:
        with open(args.json, "w", encoding="utf-8", newline=LF) as f:
            json.dump({"rows": rows, "unresolved": inv.unresolved}, f, ensure_ascii=False, indent=1)
    if args.out:
        with open(args.out, "w", encoding="utf-8", newline=LF) as f:
            f.write(text)
        print(LF.join(text.split(LF)[:12]))
    else:
        print(text)
    return 1 if inv.unresolved else 0


if __name__ == "__main__":
    sys.exit(main())
