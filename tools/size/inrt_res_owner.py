"""The owner of each file resource of the shared source sets (docs/inrt-slim/ROADMAP.md P4.4): which layouts, menus, xml
files, drawables (apart from the icon sets), raw files and color state lists only the app flavor needs, so that they move
from `main` / `debug` / `release` to `app` / `appDebug` / `appRelease` and leave the inrt template.

Usage:
  py -3.12 -I tools/size/inrt_res_owner.py [--src app/src] [--keep tools/size/inrt-res-keep.txt] [--tree REV]
      [--out FILE] [--check FILE] [--apply] [--gate] [--overrides MERGER_XML]

A candidate (a file resource of a type above in `main`, `debug` or `release`) moves when the app flavor source sets name it
(directly or through other resources) and nothing that stays in the shared source sets does. What stays is, to a fixed
point: the resources that are no candidates (values, anim, interpolator, mipmap, the drawable icon sets of the keep list),
the candidates named by the shared code, manifests, assets (the samples included), `build.gradle.kts` or by the keep list
(resources that scripts name by their name, as the samples and the documentation do, library overrides), the candidates
nothing names (they are not "only used by the app flavor"; lint reports them as unused), and every resource that a staying
resource names (the inrt flavor compiles and links all of them: aapt2 fails on a missing one). An `@+id` that the shared
code or a staying resource needs keeps one candidate that declares it when no staying resource declares it.

References: `R.<type>.<name>` in Kotlin / Java (also fully qualified and `import ...R.<type>.<name>`), a ViewBinding class
name (`ActivityMainBinding` -> `layout/activity_main`), `getIdentifier("name", "type", ...)` with literals, the string
literals of a file that reflects on `R.<type>::class`, `@type/name` in XML (attributes of the `tools:` namespace and
comments aside), `R.<type>.<name>` / `R.strings.<name>` / `@type/name` in assets. Shared side: `main`, `debug`, `release`,
`inrt*`, `target37` and the shared test source sets (a shared test naming an app flavor resource would not compile for
inrt); app side: `app*` and the app flavor test source sets.

`--check FILE` compares the generated list with FILE (header aside), `--apply` moves the listed files with `git mv`
(rerunnable: an empty list moves nothing). `--gate` is the check after P4.4 that resources only the app flavor needs stay
out of the shared source sets: it exits with status 1 when the move list is not empty or when a shared resource or shared
code names a resource that only the app flavor source sets declare (the inrt flavor would not build). `--overrides MERGER_XML` prints the candidates that override a resource of a dependency (from the merger.xml
of a merge resources task), to be copied to the keep list.

zh-CN: 共用源集中每个文件类资源的归属 (docs/inrt-slim/ROADMAP.md P4.4): 哪些布局, 菜单, xml, drawable (图标集除外), raw 与
颜色状态列表只有 app 风味需要, 从 `main` / `debug` / `release` 移到 `app` / `appDebug` / `appRelease`, 离开 inrt 模板.
候选 (上述类型且位于 `main`, `debug`, `release` 的文件类资源) 在 app 风味源集 (直接或经其他资源) 用到它, 而留在共用源集的一切都
不用到它时搬迁. 留下的是以下集合的不动点: 非候选资源 (values, anim, interpolator, mipmap, 保留清单里的 drawable 图标集), 被共用代码,
清单, assets (含示例), `build.gradle.kts` 或保留清单 (脚本按名字取的资源, 即示例与文档写明的那些; 依赖库覆盖项) 用到的候选, 没有任何
地方用到的候选 (它们不属于 "只被 app 风味引用", lint 把它们报为未使用), 以及留下的资源用到的一切资源 (inrt 风味会编译并链接全部资源,
缺一个 aapt2 就失败). 共用代码或留下的资源需要的 `@+id`, 若留下的资源都没有声明, 就留下一个声明它的候选.
`--check FILE` 与 FILE 比较 (不含文件头), `--apply` 用 `git mv` 搬迁清单中的文件 (可重跑: 清单为空时不搬). `--gate` 是 P4.4 之后
"只有 app 风味需要的资源不得回到共用源集" 的检查: 搬迁清单不为空, 或共用资源 / 共用代码用到只在 app 风味源集声明的资源 (inrt 风味编译不过)
时退出码为 1. `--overrides MERGER_XML` 从合并资源
任务的 merger.xml 输出覆盖依赖库同名资源的候选, 供写进保留清单.

Created by Claude (Opus 5.5) on Nov 20, 2026.
"""
from __future__ import annotations

import argparse
import fnmatch
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from collections import defaultdict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import inrt_gate_hints as hints  # noqa: E402

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent

MOVE_TARGET = {"main": "app", "debug": "appDebug", "release": "appRelease"}
APP_SETS = ("app", "appDebug", "appRelease", "testApp", "androidTestApp", "testAppDebug", "testAppRelease")
CANDIDATE_TYPES = ("layout", "menu", "xml", "drawable", "raw", "color")
FILE_TYPES = {"anim", "animator", "color", "drawable", "font", "interpolator", "layout", "menu", "mipmap", "navigation", "raw",
              "transition", "xml"}
VALUE_TAGS = {"string": "string", "plurals": "plurals", "string-array": "array", "integer-array": "array", "array": "array",
              "color": "color", "dimen": "dimen", "bool": "bool", "integer": "integer", "style": "style", "attr": "attr",
              "declare-styleable": "styleable", "fraction": "fraction", "drawable": "drawable", "id": "id"}
RES_TYPES = FILE_TYPES | set(VALUE_TAGS.values()) | {"id", "string"}
TEXT_ASSETS = {".js", ".mjs", ".cjs", ".ts", ".vue", ".xml", ".json", ".html", ".htm", ".md", ".txt", ".css"}

XML_COMMENT = re.compile(r"<!--.*?-->", re.S)
TOOLS_ATTR = re.compile(r"\btools:[\w.]+\s*=\s*(\"[^\"]*\"|'[^']*')")
XML_REF = re.compile(r"@(\+)?(\*?[\w.]+:)?([a-z]+)/([\w.]+)")
CODE_REF = re.compile(r"(?<![\w.])R\.([a-z]+)\.(\w+)|\borg\.autojs\.autojs6\.R\.([a-z]+)\.(\w+)")
ASSET_REF = re.compile(r"(?<![\w$.])R\.([a-z]+)\.(\w+)|@([a-z]+)/([\w.]+)")
REFLECT = re.compile(r"(?<![\w.])R\.([a-z]+)::class")
GET_IDENTIFIER = re.compile(r"getIdentifier\(\s*\"(\w+)\"\s*,\s*\"(\w+)\"")
STRING_LITERAL = re.compile(r"\"(\w+)\"")
CODE_STOP = re.compile(r"//|/\*|\"|'|[{}]")
STRING_STOP = re.compile(r"\\.|\"\"\"|\"|\$\{|\$[A-Za-z_]\w*|\n", re.S)
CHAR_LITERAL = re.compile(r"'(?:\\.|[^'\\\n])+'")
BINDING_IGNORE = re.compile(r"tools:viewBindingIgnore\s*=\s*\"true\"")
IDENTIFIER = re.compile(r"[A-Za-z_]\w*")
SHARED_TEST = re.compile(r"app/src/(test|androidTest|testDebug|testRelease)/")


def strip_code(text: str) -> str:
    """Kotlin / Java source with the comments and the text of string and char literals blanked. The expressions of Kotlin string
    templates (`${...}`, `$name`) stay, since the code in them names resources too (`"${getString(R.string.x)}"`).
    zh-CN: 抹去注释以及字符串与字符字面量文字的 Kotlin / Java 源码. Kotlin 字符串模板里的表达式 (`${...}`, `$name`) 保留,
    因为其中的代码同样会引用资源."""
    out = []
    end = len(text)

    def code(i: int, template: bool) -> int:
        depth = 0
        while True:
            match = CODE_STOP.search(text, i)
            if not match:
                out.append(text[i:])
                return end
            out.append(text[i:match.start()])
            i, token = match.start(), match.group()
            if token == "//":
                newline = text.find("\n", i)
                i = end if newline < 0 else newline
                out.append(" ")
            elif token == "/*":
                close = text.find("*/", i + 2)
                i = end if close < 0 else close + 2
                out.append(" ")
            elif token == "\"":
                i = string(i + 3, True) if text.startswith("\"\"\"", i) else string(i + 1, False)
            elif token == "'":
                char = CHAR_LITERAL.match(text, i)
                out.append(" " if char else "'")
                i = char.end() if char else i + 1
            elif token == "{":
                depth += 1
                out.append(token)
                i += 1
            elif template and depth == 0:
                return i + 1
            else:
                depth -= 1
                out.append(token)
                i += 1

    def string(i: int, raw: bool) -> int:
        out.append(" ")
        while True:
            match = STRING_STOP.search(text, i)
            if not match:
                return end
            token, i = match.group(), match.end()
            if token.startswith("\\"):
                # A raw string has no escapes: the character after the backslash is scanned again.
                # zh-CN: 原始字符串没有转义, 反斜杠后的字符重新扫描.
                if raw:
                    i = match.start() + 1
            elif token == "\"\"\"":
                if not raw:
                    return match.start() + 1
                while text.startswith("\"", i):
                    i += 1
                return i
            elif token in ("\"", "\n"):
                if not raw:
                    return i
            elif token == "${":
                out.append(" ")
                i = code(i, True)
                out.append(" ")
            else:
                out.append(" " + token[1:] + " ")

    code(0, False)
    return "".join(out)


def norm(name: str) -> str:
    return name.replace(".", "_")


def norm_type(kind: str) -> str:
    return {"strings": "string", "plural": "plurals"}.get(kind, kind)


def side_of(source_set: str) -> str:
    return "app" if source_set in APP_SETS else "shared"


class ResFile:
    __slots__ = ("source_set", "path", "kind", "name", "refs", "ids", "value_defs")

    def __init__(self, source_set, path, kind, name):
        self.source_set, self.path, self.kind, self.name = source_set, path, kind, name
        self.refs, self.ids, self.value_defs = set(), set(), set()

    @property
    def key(self):
        return self.kind, self.name


class Index:
    """Resource definitions and references of a source tree (`app/src`).
    zh-CN: 源码树 (`app/src`) 的资源定义与引用."""

    def __init__(self, src: Path):
        self.src = src
        self.files: list[ResFile] = []
        self.defs = defaultdict(list)  # (type, name) -> [ResFile]
        self.code_refs = {"shared": defaultdict(set), "app": defaultdict(set)}  # key -> {where}
        self.bindings = {}
        self.scan_res()
        self.scan_code()
        self.scan_manifests()
        self.scan_assets()
        self.scan_gradle()

    # Resources.
    def scan_res(self):
        for set_dir in sorted(p for p in self.src.iterdir() if p.is_dir()):
            res = set_dir / "res"
            if not res.is_dir():
                continue
            for type_dir in sorted(p for p in res.iterdir() if p.is_dir()):
                kind = type_dir.name.split("-")[0]
                for path in sorted(p for p in type_dir.iterdir() if p.is_file()):
                    if kind == "values":
                        self.add_values(set_dir.name, path)
                    elif kind in FILE_TYPES:
                        entry = ResFile(set_dir.name, path, kind, norm(path.name.split(".")[0]))
                        if path.suffix == ".xml":
                            self.read_xml_refs(entry, path.read_text(encoding="utf-8", errors="replace"))
                        self.files.append(entry)
                        self.defs[entry.key].append(entry)
        for (kind, name), entries in self.defs.items():
            if kind == "layout" and not any(BINDING_IGNORE.search(e.path.read_text(encoding="utf-8", errors="replace"))
                                           for e in entries if e.path.suffix == ".xml"):
                self.bindings["".join(part[:1].upper() + part[1:] for part in name.split("_")) + "Binding"] = name

    @staticmethod
    def clean_xml(text: str) -> str:
        return TOOLS_ATTR.sub(" ", XML_COMMENT.sub(" ", text))

    def read_xml_refs(self, entry: ResFile, text: str):
        for plus, package, kind, name in XML_REF.findall(self.clean_xml(text)):
            if package:
                continue
            kind = norm_type(kind)
            if kind not in RES_TYPES:
                continue
            if plus and kind == "id":
                entry.ids.add(norm(name))
            else:
                entry.refs.add((kind, norm(name)))

    def add_values(self, source_set: str, path: Path):
        text = path.read_text(encoding="utf-8", errors="replace")
        entry = ResFile(source_set, path, "values", path.stem)
        self.read_xml_refs(entry, text)
        try:
            root = ET.fromstring(text)
        except ET.ParseError:
            root = None
        if root is not None:
            for element in root:
                tag = element.tag
                kind = element.get("type") if tag == "item" else VALUE_TAGS.get(tag)
                name = element.get("name")
                if not kind or not name:
                    continue
                entry.value_defs.add((kind, norm(name)))
                if tag == "declare-styleable":
                    entry.value_defs.update(("attr", norm(child.get("name"))) for child in element if child.tag == "attr"
                                            and child.get("name") and ":" not in child.get("name"))
        for key in entry.value_defs:
            if key[0] == "id":
                entry.ids.add(key[1])
            self.defs[key].append(entry)
        self.files.append(entry)

    # Code.
    def scan_code(self):
        for set_dir in sorted(p for p in self.src.iterdir() if p.is_dir()):
            side = side_of(set_dir.name)
            for base in (set_dir / "java", set_dir / "kotlin"):
                if not base.is_dir():
                    continue
                for path in sorted(p for p in base.rglob("*") if p.suffix in (".kt", ".java")):
                    self.read_code(side, path)

    def read_code(self, side: str, path: Path):
        text = path.read_text(encoding="utf-8", errors="replace")
        where = rel(path)
        refs = self.code_refs[side]
        for name, kind in GET_IDENTIFIER.findall(text):
            refs[(norm_type(kind), name)].add(where)
        for kind in set(REFLECT.findall(text)):
            for name in STRING_LITERAL.findall(text):
                refs[(norm_type(kind), name)].add(where + " (reflection)")
        code = strip_code(text)
        for match in CODE_REF.finditer(code):
            kind, name = (match.group(1), match.group(2)) if match.group(1) else (match.group(3), match.group(4))
            refs[(norm_type(kind), name)].add(where)
        for token in set(IDENTIFIER.findall(code)) & self.bindings.keys():
            refs[("layout", self.bindings[token])].add(where + " (ViewBinding)")

    def scan_manifests(self):
        for manifest in sorted(self.src.glob("*/AndroidManifest.xml")):
            side = side_of(manifest.parent.name)
            for plus, package, kind, name in XML_REF.findall(self.clean_xml(manifest.read_text(encoding="utf-8"))):
                if not package and not plus:
                    self.code_refs[side][(norm_type(kind), norm(name))].add(rel(manifest))

    def scan_assets(self):
        # Assets are scripts and pages that name resources at run time (the samples among them): their names stay shared.
        # zh-CN: assets 是运行时按名字取资源的脚本与页面 (含示例): 它们用到的名字留在共用侧.
        for set_dir in sorted(p for p in self.src.iterdir() if p.is_dir()):
            for assets in sorted(set_dir.glob("assets*")):
                for path in sorted(p for p in assets.rglob("*") if p.suffix.lower() in TEXT_ASSETS):
                    if path.name.endswith(".min.js") or path.stat().st_size > 4 * 1024 * 1024:
                        continue
                    text = path.read_text(encoding="utf-8", errors="replace")
                    if "R." not in text and "@" not in text:
                        continue
                    where = rel(path)
                    for match in ASSET_REF.finditer(text):
                        kind, name = (match.group(1), match.group(2)) if match.group(1) else (match.group(3), match.group(4))
                        kind = norm_type(kind)
                        if kind in RES_TYPES:
                            self.code_refs["shared"][(kind, norm(name))].add(where + " (assets)")

    def scan_gradle(self):
        gradle = self.src.parent / "build.gradle.kts"
        if gradle.exists():
            for plus, package, kind, name in XML_REF.findall(gradle.read_text(encoding="utf-8")):
                if not package and not plus:
                    self.code_refs["shared"][(norm_type(kind), norm(name))].add(rel(gradle))


def load_keep(path: Path | None):
    """[(type, name pattern, reason)] of the keep list: `type/pattern  # reason` per line.
    zh-CN: 保留清单 [(类型, 名字模式, 原因)], 每行 `类型/模式  # 原因`."""
    rules = []
    if path and path.exists():
        for line in path.read_text(encoding="utf-8").splitlines():
            body, _, reason = line.partition("#")
            body = body.strip()
            if not body or "/" not in body:
                continue
            kind, pattern = body.split("/", 1)
            rules.append((kind.strip(), pattern.strip(), reason.strip()))
    return rules


def classify(index: Index, keep_rules):
    """(move: {key: [ResFile]}, stay: {key: reason}, broken: [(where, key)]) for the candidates of the shared source sets.
    zh-CN: 共用源集候选的 (搬迁 {资源: [文件]}, 留下 {资源: 原因}, 在 inrt 缺失的引用 [(位置, 资源)])."""
    shared_files = [f for f in index.files if side_of(f.source_set) == "shared"]
    app_files = [f for f in index.files if side_of(f.source_set) == "app"]
    shared_defs = defaultdict(list)
    for f in shared_files:
        if f.kind == "values":
            for key in f.value_defs:
                shared_defs[key].append(f)
        else:
            shared_defs[f.key].append(f)
    candidates = {key for key, files in shared_defs.items()
                  if key[0] in CANDIDATE_TYPES and all(f.kind != "values" and f.source_set in MOVE_TARGET for f in files)}
    stay = {}

    def keep_reason(key):
        for kind, pattern, reason in keep_rules:
            if kind == key[0] and fnmatch.fnmatchcase(key[1], pattern):
                return "keep list %s/%s%s" % (kind, pattern, (" (" + reason + ")") if reason else "")
        return None

    for key in sorted(candidates):
        reason = keep_reason(key)
        if reason:
            stay[key] = reason
        elif key in index.code_refs["shared"]:
            where = sorted(index.code_refs["shared"][key])
            production = [w for w in where if not SHARED_TEST.match(w)]
            stay[key] = "named by " + (production or where)[0] + ("" if production else " (shared tests only)")
    # Reach from the app side, through candidates and app flavor resources.
    # zh-CN: 从 app 侧出发, 经候选与 app 风味资源可达.
    reached = set()
    work = [key for key in index.code_refs["app"]] + [ref for f in app_files for ref in f.refs]
    while work:
        key = work.pop()
        if key in reached:
            continue
        reached.add(key)
        for f in shared_defs.get(key, []) if key in candidates else []:
            work.extend(f.refs)
    for key in sorted(candidates - reached):
        stay.setdefault(key, "unreferenced")
    # Everything a staying shared resource names stays as well (fixed point, @+id included).
    # zh-CN: 留下的共用资源用到的一切也留下 (不动点, 含 @+id).
    id_definers = defaultdict(list)
    for f in shared_files:
        for name in f.ids:
            id_definers[name].append(f)
    while True:
        staying_files = [f for f in shared_files if f.kind == "values" or f.key not in candidates or f.key in stay]
        changed = False
        for f in staying_files:
            for ref in sorted(f.refs):
                if ref in candidates and ref not in stay:
                    stay[ref] = "needed by %s/%s (%s)" % (f.kind, f.name, rel(f.path))
                    changed = True
        defined_ids = {name for f in staying_files for name in f.ids}
        needed_ids = {}
        for f in staying_files:
            for kind, name in f.refs:
                if kind == "id":
                    needed_ids.setdefault(name, "%s/%s" % (f.kind, f.name))
        for (kind, name), where in index.code_refs["shared"].items():
            if kind == "id":
                needed_ids.setdefault(name, sorted(where)[0])
        for name in sorted(needed_ids.keys() - defined_ids):
            definers = sorted((f for f in id_definers.get(name, []) if f.key in candidates),
                              key=lambda f: (f.key not in reached, rel(f.path)))
            if definers:
                # Prefer a definer that the app side does not reach (it stays anyway), else the first by path.
                # zh-CN: 优先留下 app 侧不可达的声明者 (反正要留下), 否则按路径取第一个.
                chosen = next((f for f in definers if f.key not in reached), definers[0])
                if chosen.key not in stay:
                    stay[chosen.key] = "declares @+id/%s needed by %s" % (name, needed_ids[name])
                    changed = True
        if not changed:
            break
    # A candidate that the app side does not reach but a staying resource names is "needed", not "unreferenced".
    # zh-CN: app 侧不可达但被留下的资源用到的候选, 原因记为 "needed" 而不是 "unreferenced".
    changed = True
    while changed:
        changed = False
        for f in shared_files:
            if f.kind != "values" and f.key in candidates and stay.get(f.key, "unreferenced") == "unreferenced":
                continue
            for ref in sorted(f.refs):
                if stay.get(ref) == "unreferenced" and ref != f.key:
                    stay[ref] = "needed by %s/%s (%s)" % (f.kind, f.name, rel(f.path))
                    changed = True
    move = {key: shared_defs[key] for key in sorted(candidates - stay.keys())}
    # References that the inrt flavor cannot resolve: shared code or staying resources naming app-only resources.
    # zh-CN: inrt 风味无法解析的引用: 共用代码或留下的资源用到只在 app 侧声明的资源.
    declared_shared = set(shared_defs) | {("id", name) for name in id_definers}
    app_only = {key for f in app_files for key in ([f.key] if f.kind != "values" else f.value_defs)} - declared_shared
    app_only |= {("id", name) for f in app_files for name in f.ids} - declared_shared
    broken = []
    for key, where in index.code_refs["shared"].items():
        if key in app_only and not any(w.endswith("(assets)") for w in where):
            broken.append((sorted(where)[0], key))
    for f in shared_files:
        if f.kind == "values" or f.key not in move:
            for ref in f.refs:
                if ref in app_only:
                    broken.append((rel(f.path), ref))
    return move, stay, sorted(set(broken)), candidates, reached


def target_of(f: ResFile, src: Path) -> Path:
    return src / MOVE_TARGET[f.source_set] / f.path.relative_to(src / f.source_set)


def rel(path: Path) -> str:
    try:
        return path.resolve().relative_to(ROOT).as_posix()
    except ValueError:
        return path.as_posix()


def render(index: Index, move, stay, candidates, tree, keep_path) -> str:
    files = sorted((f for files in move.values() for f in files), key=lambda f: rel(f.path))
    by_type = defaultdict(lambda: [0, 0, 0])
    for key in candidates:
        by_type[key[0]][0] += 1
    for key in move:
        by_type[key[0]][1] += 1
    for f in files:
        by_type[f.kind][2] += 1
    out = [
        "# P4.4 resource move list (docs/inrt-slim/ROADMAP.md), generated by tools/size/inrt_res_owner.py: source path -> target path.",
        "# Generated on the tree of %s with the keep list %s." % (tree or "the working copy", rel(keep_path) if keep_path else "(none)"),
        "# zh-CN: P4.4 资源搬迁清单 (tools/size/inrt_res_owner.py 生成), 每行 \"源路径 -> 目标路径\"; [stay] 列出留下的候选及原因.",
        "",
        "[summary] type: candidates / moved resources / moved files",
    ]
    for kind in CANDIDATE_TYPES:
        if kind in by_type:
            out.append("%s: %d / %d / %d" % (kind, *by_type[kind]))
    out += ["", "[move] %d resources, %d files" % (len(move), len(files))]
    out += ["%s -> %s" % (rel(f.path), rel(target_of(f, index.src))) for f in files]
    groups = defaultdict(list)
    for key, reason in stay.items():
        groups[reason.split(" ")[0] if not reason.startswith("keep list") else "keep"].append(key)
    out += ["", "[stay] %d candidates (%s)" % (len(stay), ", ".join("%s %d" % (k, len(v)) for k, v in sorted(groups.items())))]
    for key in sorted(stay):
        out.append("%s/%s  # %s" % (key[0], key[1], stay[key]))
    return "\n".join(out) + "\n"


def body_of(text: str):
    return [line for line in text.splitlines() if not line.startswith("#")]


def overrides(index: Index, merger: Path):
    """[(type, name, dependency)] of the candidates whose type and name a dependency of the merger.xml declares as well
    (file resources of the res directories of its `from-dependency` data sets).
    zh-CN: merger.xml 中依赖库 (其 `from-dependency` 数据集的 res 目录中的文件类资源) 也声明了同类型同名资源的候选
    [(类型, 名字, 依赖)]."""
    text = merger.read_text(encoding="utf-8", errors="replace")
    found = defaultdict(set)
    for data_set in re.finditer(r"<dataSet ([^>]*)>(.*?)</dataSet>", text, re.S):
        attributes, chunk = data_set.groups()
        if "from-dependency=\"true\"" not in attributes:
            continue
        config = re.search(r"config=\"([^\"]+)\"", attributes)
        for source in re.findall(r"<source path=\"([^\"]+)\"", chunk):
            res = Path(source)
            if not res.is_dir():
                continue
            for type_dir in res.iterdir():
                kind = type_dir.name.split("-")[0]
                if kind in CANDIDATE_TYPES and type_dir.is_dir():
                    for path in type_dir.iterdir():
                        found[(kind, norm(path.name.split(".")[0]))].add(config.group(1) if config else source)
    shared = {f.key for f in index.files if f.source_set in MOVE_TARGET and f.kind != "values"}
    return [(kind, name, ", ".join(sorted(found[(kind, name)]))) for kind, name in sorted(shared & found.keys())]


def git_mv(files, src: Path):
    root = src.parent.parent
    for f in files:
        target = target_of(f, src)
        if target.exists():
            raise SystemExit("target exists: %s" % rel(target))
        target.parent.mkdir(parents=True, exist_ok=True)
        subprocess.run(["git", "-C", str(root), "mv", str(f.path.relative_to(root)), str(target.relative_to(root))], check=True)


def main(argv=None):
    global ROOT
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("--src", default=str(ROOT / "app" / "src"))
    parser.add_argument("--keep", default=str(HERE / "inrt-res-keep.txt"))
    parser.add_argument("--tree", help="the revision named in the header (default: HEAD of the repository)")
    parser.add_argument("--out", help="write the list here instead of standard output")
    parser.add_argument("--check", help="compare with this list (header aside); status 1 when they differ")
    parser.add_argument("--apply", action="store_true", help="move the listed files with git mv")
    parser.add_argument("--gate", action="store_true", help="status 1 when the move list is not empty or shared code or resources name app-only resources")
    parser.add_argument("--overrides", help="print the candidates overriding a dependency resource of this merger.xml")
    args = parser.parse_args(argv)
    src = Path(args.src).resolve()
    ROOT = src.parent.parent
    keep_path = Path(args.keep) if args.keep else None
    index = Index(src)
    if args.overrides:
        for kind, name, dependency in overrides(index, Path(args.overrides)):
            print("%s/%s  # overrides %s" % (kind, name, dependency))
        return 0
    move, stay, broken, candidates, _ = classify(index, load_keep(keep_path))
    if args.gate:
        for where, (kind, name) in broken:
            print("app-only resource named by the shared side: %s/%s in %s" % (kind, name, where))
        for kind, name in move:
            print("resource only the app flavor needs in the shared source sets: %s/%s" % (kind, name))
        print("gate: %d references to app-only resources from the shared side, %d movable candidates" % (len(broken), len(move)))
        if move:
            hints.show("res-move")
        if broken:
            hints.show("res-broken")
        return 1 if broken or move else 0
    tree = args.tree
    if tree is None:
        try:
            tree = subprocess.run(["git", "-C", str(src.parent.parent), "rev-parse", "--short=9", "HEAD"], capture_output=True,
                                  text=True, check=True).stdout.strip()
        except (OSError, subprocess.CalledProcessError):
            tree = None
    text = render(index, move, stay, candidates, tree, keep_path)
    if args.check:
        expected = body_of(Path(args.check).read_text(encoding="utf-8"))
        actual = body_of(text)
        if expected != actual:
            removed = [line for line in expected if line not in actual]
            added = [line for line in actual if line not in expected]
            for line in removed[:20]:
                print("- " + line)
            for line in added[:20]:
                print("+ " + line)
            print("resource list differs: %d lines only in %s, %d only in the generated list" % (len(removed), args.check, len(added)))
            return 1
        print("resource list up to date: %d resources to move" % len(move))
        return 0
    if args.apply:
        files = sorted((f for files in move.values() for f in files), key=lambda f: rel(f.path))
        git_mv(files, src)
        print("moved %d files of %d resources" % (len(files), len(move)))
        return 0
    if args.out:
        Path(args.out).write_text(text, encoding="utf-8", newline="\n")
        print("%s: %d resources to move, %d candidates stay, %d broken references" % (args.out, len(move), len(stay), len(broken)))
    else:
        sys.stdout.write(text)
    return 0


if __name__ == "__main__":
    sys.exit(main())
