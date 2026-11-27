"""The owner of each string resource of the shared source sets (docs/inrt-slim/ROADMAP.md P4.5): which `<string>`,
`<plurals>` and `<string-array>` elements only the app flavor needs, so that they move from `main/res/values*` (and
`debug` / `release`) to the same files under `app/res/values*` (`appDebug` / `appRelease`) and leave the inrt template.

Usage:
  py -3.12 -I tools/size/inrt_string_owner.py [--src app/src] [--keep tools/size/inrt-string-keep.txt] [--tree REV]
      [--out FILE] [--check [FILE]] [--apply] [--overrides MERGER_XML]

Owners: only the app flavor (`app*` and the app flavor test source sets) names the resource (directly or through other
resources) -> it moves; the shared side (`main`, `debug`, `release`, `inrt*`, `target37`, the shared test source sets,
manifests, assets, `build.gradle.kts`) names it, or a staying resource names it -> it stays; nothing names it -> it stays
and only counts ("unreferenced": unused strings are not deleted here). References are the ones of
tools/size/inrt_res_owner.py (`R.string.x`, `R.plurals.x`, `R.array.x`, `@string/x` in XML, ViewBinding aside), per element
for the string resources themselves (a string array naming strings, a string naming a string). Uses by name count as
shared wherever they are, the app flavor included: `getIdentifier("x", "string", ...)` with literals, the string literals
of a file that reflects on `R.string::class` or loads `org.autojs.autojs6.R$...`, calls like `value("string", "x")` (the
JVM stand-ins of tests that read `main/res/values`) and `@string/x` in code. The keep list adds the names that scripts use
by their name (the documentation; the samples are scanned as assets) and the overrides of dependency strings.

`--check` exits with status 1 when a string resource that only the app flavor needs is still in the shared source sets or
when the shared side names a resource that only the app flavor declares (with FILE: also when the generated list differs
from FILE, header aside). `--apply` moves the listed elements in every configuration (`values`, `values-en`, ... the same
file name under the target source set, sorted by name into an existing file, a whole file with `git mv`-like rename when
nothing else is left in it). It is rerunnable and stages only its own change: the working copy files are rewritten, and
the index gets the same move applied to the HEAD version of each file (`git hash-object -w` + `git update-index`), so
uncommitted edits of others in these files stay unstaged. `--overrides MERGER_XML` prints the candidates that a dependency
declares as well (string resources of the values directories of the `from-dependency` data sets of a merger.xml).

zh-CN: 共用源集中每个字符串资源的归属 (docs/inrt-slim/ROADMAP.md P4.5): 哪些 `<string>`, `<plurals>`, `<string-array>` 元素只有
app 风味需要, 从 `main/res/values*` (以及 `debug` / `release`) 移到 `app/res/values*` (`appDebug` / `appRelease`) 下的同名文件,
离开 inrt 模板. 只有 app 风味 (`app*` 与 app 风味测试源集) 直接或经其他资源用到 -> 搬迁; 共用侧 (`main`, `debug`, `release`,
`inrt*`, `target37`, 共用测试源集, 清单, assets, `build.gradle.kts`) 或留下的资源用到 -> 留下; 没有任何地方用到 -> 留下, 只计数
("unreferenced", 这里不删除未使用的字符串). 引用沿用 tools/size/inrt_res_owner.py, 字符串资源本身按元素计 (字符串数组用到字符串,
字符串用到字符串). 按名字取的用法不论在哪一侧 (含 app 风味) 都算共用侧: 字面量的 `getIdentifier("x", "string", ...)`, 对
`R.string::class` 反射或加载 `org.autojs.autojs6.R$...` 的文件中的字符串字面量, 形如 `value("string", "x")` 的调用 (测试里读
`main/res/values` 的 JVM 替身), 代码中的 `@string/x`. 保留清单补上脚本按名字取的名字 (文档; 示例作为 assets 扫描) 与依赖库字符串的覆盖项.
`--check` 在只有 app 风味需要的字符串资源仍在共用源集, 或共用侧用到只在 app 风味声明的资源时退出码为 1 (带 FILE 时, 生成的清单与 FILE
不同 (不含文件头) 也为 1). `--apply` 在每个配置 (`values`, `values-en` 等, 目标源集下的同名文件) 中搬迁清单里的元素: 按名字有序插入
已有文件, 文件里不再剩其他内容时整个文件改名. 可重跑, 且只暂存自己的改动: 改写工作区文件, 索引里写入 "HEAD 版本 + 同样的搬迁"
(`git hash-object -w` + `git update-index`), 他人在这些文件里未提交的改动保持未暂存. `--overrides MERGER_XML` 输出依赖库也声明了的候选
(merger.xml 中 `from-dependency` 数据集 values 目录里的字符串资源).
"""
from __future__ import annotations

import argparse
import fnmatch
import re
import subprocess
import sys
from collections import defaultdict
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

import inrt_gate_hints as hints  # noqa: E402
import inrt_res_owner as res  # noqa: E402

ROOT = HERE.parent.parent
STRING_TAGS = {"string": "string", "plurals": "plurals", "string-array": "array"}
STRING_TYPES = ("string", "plurals", "array")
ELEMENT = re.compile(r"<(string|plurals|string-array)\b([^>]*?)(/>|>(.*?)</\1\s*>)", re.S)
NAME_ATTR = re.compile(r"\bname\s*=\s*\"([^\"]+)\"")
OPEN_TAG = re.compile(r"<resources\b[^>]*>")
CLOSE_TAG = re.compile(r"</resources\s*>")
COMMENT_LINE = re.compile(r"^[ \t]*<!--.*-->[ \t]*$")
BY_NAME_CALL = re.compile(r"\(\s*\"(string|plurals|array)\"\s*,\s*\"(\w+)\"")
CODE_XML_REF = re.compile(r"@(string|plurals|array)/(\w+)")
REFLECT_BY_NAME = re.compile(r"(?<![\w.])R\.(?:string|plurals|array)::class|autojs6\.R.?\$")


def rel(path: Path) -> str:
    try:
        return path.resolve().relative_to(ROOT).as_posix()
    except ValueError:
        return path.as_posix()


def mask_comments(text: str) -> str:
    return res.XML_COMMENT.sub(lambda m: re.sub(r"[^\n]", " ", m.group()), text)


def refs_of(text: str):
    found = set()
    for plus, package, kind, name in res.XML_REF.findall(res.Index.clean_xml(text)):
        kind = res.norm_type(kind)
        if not package and not plus and kind in res.RES_TYPES:
            found.add((kind, res.norm(name)))
    return found


class Element:
    """A string resource element with its whole lines (and the comment lines right above it).
    zh-CN: 一个字符串资源元素, 含它所在的整行 (以及紧贴其上的注释行)."""
    __slots__ = ("kind", "name", "start", "end", "refs", "body")

    def __init__(self, kind, name, start, end, refs, body):
        self.kind, self.name, self.start, self.end, self.refs, self.body = kind, name, start, end, refs, body

    @property
    def key(self):
        return self.kind, self.name


def parse_elements(text: str, where: str = "?"):
    """[Element] of a values file, in file order.
    zh-CN: values 文件中的 [Element], 按文件顺序."""
    masked = mask_comments(text)
    elements = []
    for match in ELEMENT.finditer(masked):
        name = NAME_ATTR.search(match.group(2))
        if not name:
            continue
        start, end = match.start(), match.end()
        line_start = text.rfind("\n", 0, start) + 1
        line_end = text.find("\n", end)
        line_end = len(text) if line_end < 0 else line_end + 1
        if text[line_start:start].strip() or text[end:line_end].strip():
            raise SystemExit("%s: <%s name=\"%s\"> shares a line with other content" % (where, match.group(1), name.group(1)))
        # Comment lines right above the element (no blank line in between) belong to it.
        # zh-CN: 紧贴在元素上方 (中间没有空行) 的注释行属于该元素.
        while line_start > 0:
            previous = text.rfind("\n", 0, line_start - 1) + 1
            if not COMMENT_LINE.match(text[previous:line_start - 1]):
                break
            line_start = previous
        elements.append(Element(STRING_TAGS[match.group(1)], res.norm(name.group(1)), line_start, line_end,
                                refs_of(text[start:end]), text[line_start:line_end]))
    return elements


class ValuesFile:
    __slots__ = ("source_set", "path", "elements", "rest_refs", "rest_defs")

    def __init__(self, source_set: str, path: Path, text: str):
        self.source_set, self.path = source_set, path
        self.elements = parse_elements(text, rel(path))
        rest = list(text)
        for e in self.elements:
            rest[e.start:e.end] = [" "] * (e.end - e.start)
        rest = "".join(rest)
        self.rest_refs = refs_of(rest)
        self.rest_defs = set()

    @property
    def side(self):
        return res.side_of(self.source_set)


class StringIndex:
    """The references of tools/size/inrt_res_owner.py plus the string elements of every values file and the uses by name.
    zh-CN: tools/size/inrt_res_owner.py 的引用, 加上每个 values 文件的字符串元素与按名字取的用法."""

    def __init__(self, src: Path):
        res.ROOT = ROOT
        self.src = src
        self.base = res.Index(src)
        self.values = []
        for f in self.base.files:
            if f.kind == "values":
                vf = ValuesFile(f.source_set, f.path, f.path.read_text(encoding="utf-8", errors="replace"))
                vf.rest_defs = f.value_defs - {e.key for e in vf.elements}
                self.values.append(vf)
        self.by_name = defaultdict(set)  # key -> {where}
        for set_dir in sorted(p for p in src.iterdir() if p.is_dir()):
            for base in (set_dir / "java", set_dir / "kotlin"):
                if base.is_dir():
                    for path in sorted(p for p in base.rglob("*") if p.suffix in (".kt", ".java")):
                        self.read_by_name(path)

    def read_by_name(self, path: Path):
        text = path.read_text(encoding="utf-8", errors="replace")
        where = rel(path)
        for name, kind in res.GET_IDENTIFIER.findall(text):
            if res.norm_type(kind) in STRING_TYPES:
                self.by_name[(res.norm_type(kind), name)].add(where + " (getIdentifier)")
        for kind, name in BY_NAME_CALL.findall(text):
            self.by_name[(kind, name)].add(where + " (by name)")
        for kind, name in CODE_XML_REF.findall(text):
            self.by_name[(kind, name)].add(where + " (@%s/ in code)" % kind)
        if REFLECT_BY_NAME.search(text):
            for name in res.STRING_LITERAL.findall(text):
                for kind in STRING_TYPES:
                    self.by_name[(kind, name)].add(where + " (reflection)")


def load_keep(path: Path | None):
    return res.load_keep(path)


def classify(index: StringIndex, keep_rules):
    """(move: {key: [(ValuesFile, Element)]}, stay: {key: reason}, broken: [(where, key)], candidates) of the string resources.
    zh-CN: 字符串资源的 (搬迁 {资源: [(文件, 元素)]}, 留下 {资源: 原因}, 在 inrt 缺失的引用 [(位置, 资源)], 候选)."""
    base = index.base
    defs = defaultdict(list)
    for vf in index.values:
        for e in vf.elements:
            defs[e.key].append((vf, e))
    other_defs = defaultdict(list)  # definitions that are no string elements (file resources, other values, ids)
    for f in base.files:
        if f.kind == "values":
            continue
        other_defs[f.key].append(f)
    for vf in index.values:
        for key in vf.rest_defs:
            other_defs[key].append(vf)
    candidates = {key for key, entries in defs.items() if key[0] in STRING_TYPES and key not in other_defs
                  and all(vf.source_set in res.MOVE_TARGET for vf, _ in entries)}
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
        elif key in base.code_refs["shared"]:
            where = sorted(base.code_refs["shared"][key])
            production = [w for w in where if not res.SHARED_TEST.match(w)]
            stay[key] = "named by " + (production or where)[0] + ("" if production else " (shared tests only)")
        elif key in index.by_name:
            stay[key] = "by name in " + sorted(index.by_name[key])[0]
    # Reach from the app side, through the candidate elements of every configuration.
    # zh-CN: 从 app 侧出发, 经各配置中的候选元素可达.
    app_files = [f for f in base.files if f.kind != "values" and res.side_of(f.source_set) == "app"]
    app_values = [vf for vf in index.values if vf.side == "app"]
    work = list(base.code_refs["app"]) + [ref for f in app_files for ref in f.refs]
    work += [ref for vf in app_values for ref in vf.rest_refs] + [ref for vf in app_values for e in vf.elements for ref in e.refs]
    reached = set()
    while work:
        key = work.pop()
        if key in reached:
            continue
        reached.add(key)
        if key in candidates:
            for _, e in defs[key]:
                work.extend(e.refs)
    for key in sorted(candidates - reached):
        stay.setdefault(key, "unreferenced")
    # Everything a staying shared resource names stays as well (fixed point).
    # zh-CN: 留下的共用资源用到的一切也留下 (不动点).
    shared_files = [f for f in base.files if f.kind != "values" and res.side_of(f.source_set) == "shared"]
    shared_values = [vf for vf in index.values if vf.side == "shared"]
    fixed = [("%s/%s" % (f.kind, f.name), rel(f.path), f.refs) for f in shared_files]
    fixed += [("values/%s" % vf.path.stem, rel(vf.path), vf.rest_refs) for vf in shared_values]
    fixed += [("%s/%s" % e.key, rel(vf.path), e.refs) for vf in shared_values for e in vf.elements if e.key not in candidates]
    for label, where, refs in fixed:
        for ref in sorted(refs):
            if ref in candidates and ref not in stay:
                stay[ref] = "needed by %s (%s)" % (label, where)
    changed = True
    while changed:
        changed = False
        for key in sorted(stay):
            if key not in candidates or stay[key] == "unreferenced":
                continue
            for vf, e in defs[key]:
                for ref in sorted(e.refs):
                    if ref in candidates and stay.get(ref, "unreferenced") == "unreferenced" and ref != key:
                        stay[ref] = "needed by %s/%s (%s)" % (key[0], key[1], rel(vf.path))
                        changed = True
    move = {key: defs[key] for key in sorted(candidates - stay.keys())}
    # References that the inrt flavor cannot resolve: the shared side naming resources that only the app flavor declares.
    # zh-CN: inrt 风味无法解析的引用: 共用侧用到只在 app 侧声明的资源.
    declared = defaultdict(set)
    for f in base.files:
        if f.kind != "values":
            declared[res.side_of(f.source_set)].add(f.key)
            declared[res.side_of(f.source_set)].update(("id", name) for name in f.ids)
    for vf in index.values:
        declared[vf.side].update(e.key for e in vf.elements)
        declared[vf.side].update(vf.rest_defs)
    app_only = declared["app"] - declared["shared"]
    broken = set()
    for key, where in base.code_refs["shared"].items():
        if key in app_only and not any(w.endswith("(assets)") for w in where):
            broken.add((sorted(where)[0], key))
    for label, where, refs in fixed:
        for ref in refs:
            if ref in app_only:
                broken.add((where, ref))
    for key in stay:
        for vf, e in defs.get(key, []):
            for ref in e.refs:
                if ref in app_only:
                    broken.add((rel(vf.path), ref))
    return move, stay, sorted(broken), candidates


def file_pattern(vf: ValuesFile, src: Path) -> str:
    return "%s/res/values*/%s" % (vf.source_set, vf.path.name)


def render(index: StringIndex, move, stay, candidates, tree, keep_path) -> str:
    by_type = defaultdict(lambda: [0, 0, 0])
    for key in candidates:
        by_type[key[0]][0] += 1
    by_file = defaultdict(lambda: [0, 0])
    for key, entries in move.items():
        by_type[key[0]][1] += 1
        by_type[key[0]][2] += len(entries)
    for vf in index.values:
        if vf.side == "shared":
            for e in vf.elements:
                if e.key in candidates and vf.path.parent.name == "values":
                    by_file[file_pattern(vf, index.src)][0] += 1
                    if e.key in move:
                        by_file[file_pattern(vf, index.src)][1] += 1
    out = [
        "# P4.5 string move list (docs/inrt-slim/ROADMAP.md), generated by tools/size/inrt_string_owner.py: resource, source"
        " files, configurations.",
        "# Generated on the tree of %s with the keep list %s." % (tree or "the working copy", rel(keep_path) if keep_path else "(none)"),
        "# zh-CN: P4.5 字符串搬迁清单 (tools/size/inrt_string_owner.py 生成), 每行 \"资源  源文件  配置数\", 移到目标源集下的同名文件;"
        " [stay] 列出留下的候选及原因.",
        "",
        "[summary] type: candidates / moved resources / moved elements",
    ]
    for kind in STRING_TYPES:
        if kind in by_type:
            out.append("%s: %d / %d / %d" % (kind, *by_type[kind]))
    out += ["", "[files] default configuration: candidates / moved"]
    out += ["%s: %d / %d" % (name, *counts) for name, counts in sorted(by_file.items())]
    out += ["", "[move] %d resources, %d elements" % (len(move), sum(len(v) for v in move.values()))]
    for key, entries in move.items():
        files = sorted({file_pattern(vf, index.src) for vf, _ in entries})
        out.append("%s/%s  %s  %d" % (key[0], key[1], ", ".join(files), len(entries)))
    groups = defaultdict(list)
    for key, reason in stay.items():
        groups["keep" if reason.startswith("keep list") else reason.split(" ")[0]].append(key)
    out += ["", "[stay] %d candidates (%s)" % (len(stay), ", ".join("%s %d" % (k, len(v)) for k, v in sorted(groups.items())))]
    for key in sorted(stay):
        out.append("%s/%s  # %s" % (key[0], key[1], stay[key]))
    return "\n".join(out) + "\n"


# Moving elements between two texts.
# zh-CN: 在两段文本之间搬迁元素.

def lines_of(text: str):
    return text.splitlines(keepends=True)


def is_blank(line: str) -> bool:
    return not line.strip()


def separated(text: str, elements) -> bool:
    """Whether the elements of the file are separated by blank lines (plurals.xml, arrays.xml).
    zh-CN: 文件中的元素之间是否空一行 (plurals.xml, arrays.xml)."""
    if len(elements) < 2:
        return False
    blank = sum(1 for e in elements[:-1] if text.startswith("\n", e.end) or text[e.end:e.end + 2] == "\r\n")
    return blank * 2 >= len(elements) - 1


def remove_elements(text: str, names: set):
    """(text without the elements of these keys, [removed Element], whether nothing but comments is left).
    zh-CN: (去掉这些资源元素后的文本, [去掉的 Element], 是否只剩注释)."""
    elements = parse_elements(text)
    removed = [e for e in elements if e.key in names]
    if not removed:
        return text, [], False
    open_match, close_match = OPEN_TAG.search(text), CLOSE_TAG.search(text)
    lines = lines_of(text)
    offsets, total = [], 0
    for line in lines:
        offsets.append(total)
        total += len(line)
    index_of = {offset: i for i, offset in enumerate(offsets)}
    open_line = text.count("\n", 0, open_match.end())
    close_line = text.count("\n", 0, close_match.start())
    blank_after_open = open_line + 1 < len(lines) and is_blank(lines[open_line + 1])
    blank_before_close = close_line > 0 and is_blank(lines[close_line - 1])
    drop = set()
    for e in removed:
        drop.update(range(index_of[e.start], index_of[e.start] + len(lines_of(e.body))))
    kept = [(i, line) for i, line in enumerate(lines) if i not in drop]
    # Blank lines that the removal made double, or put next to the tags where there was none.
    # zh-CN: 去掉元素后变成连续两行的空行, 以及原来没有而现在贴着首尾标签的空行.
    result = []
    for position, (i, line) in enumerate(kept):
        if is_blank(line) and open_line < i < close_line:
            previous = result[-1][0] if result else None
            following = kept[position + 1][0] if position + 1 < len(kept) else None
            if previous is not None and previous != open_line and is_blank(lines[previous]):
                continue
            if previous == open_line and not blank_after_open:
                continue
            if following == close_line and not blank_before_close:
                continue
        result.append((i, line))
    new_text = "".join(line for _, line in result)
    body = new_text[OPEN_TAG.search(new_text).end():CLOSE_TAG.search(new_text).start()]
    return new_text, removed, not res.XML_COMMENT.sub("", body).strip()


def insert_elements(target: str | None, source: str, removed) -> str:
    """The target text with the removed elements inserted by name (a new file takes the prolog of the source).
    zh-CN: 按名字插入元素后的目标文本 (新文件沿用源文件的开头部分)."""
    source_elements = parse_elements(source)
    if target is None:
        open_match, close_match = OPEN_TAG.search(source), CLOSE_TAG.search(source)
        head_end = source.find("\n", open_match.end()) + 1
        head = source[:head_end]
        lines = lines_of(source)
        open_line = source.count("\n", 0, open_match.end())
        close_line = source.count("\n", 0, close_match.start())
        blank_open = "\n" if open_line + 1 < len(lines) and is_blank(lines[open_line + 1]) else ""
        blank_close = "\n" if close_line > 0 and is_blank(lines[close_line - 1]) and close_line - 1 != open_line else ""
        gap = "\n" if separated(source, source_elements) else ""
        blocks = [e.body for e in sorted(removed, key=lambda e: e.name)]
        return head + blank_open + gap.join(blocks) + blank_close + source[close_match.start():]
    elements = parse_elements(target)
    gap = "\n" if (separated(target, elements) if len(elements) >= 2 else separated(source, source_elements)) else ""
    text = target
    for e in sorted(removed, key=lambda e: e.name, reverse=True):
        elements = parse_elements(text)
        if any(x.key == e.key for x in elements):
            raise SystemExit("%s/%s is already in the target file" % e.key)
        after = next((x for x in elements if x.name > e.name), None)
        if after is not None:
            text = text[:after.start] + e.body + gap + text[after.start:]
        elif elements:
            text = text[:elements[-1].end] + gap + e.body + text[elements[-1].end:]
        else:
            close = CLOSE_TAG.search(text).start()
            line_start = text.rfind("\n", 0, close) + 1
            text = text[:line_start] + e.body + text[line_start:]
    return text


# Git.
# zh-CN: Git 操作.

def git(root: Path, *args, data: bytes | None = None, check=True) -> bytes:
    return subprocess.run(["git", "-C", str(root), *args], input=data, capture_output=True, check=check).stdout


def head_text(root: Path, path: str):
    result = subprocess.run(["git", "-C", str(root), "show", "HEAD:" + path], capture_output=True)
    return result.stdout.decode("utf-8") if result.returncode == 0 else None


def stage(root: Path, path: str, text: str | None):
    if text is None:
        git(root, "update-index", "--force-remove", "--", path)
        return
    blob = git(root, "hash-object", "-w", "--stdin", "--path=" + path, data=text.encode("utf-8")).decode().strip()
    git(root, "update-index", "--add", "--cacheinfo", "100644,%s,%s" % (blob, path))


def move_text(source: str, target: str | None, names: set):
    """(new source text or None when the whole file goes, new target text or None when nothing moved, moved count).
    zh-CN: (新的源文本, 整个文件搬走时为 None; 新的目标文本, 没有搬迁时为 None; 搬迁的元素数)."""
    new_source, removed, empty = remove_elements(source, names)
    if not removed:
        return source, target, 0
    if empty and target is None:
        return None, source, len(removed)
    return (None if empty else new_source), insert_elements(target, source, removed), len(removed)


def move_file_texts(source: str, target: str | None, names: set):
    """move_text on the texts with LF line endings, each result written back with the line endings of its file (a new
    target takes the ones of the source): working copies have CRLF where Git converts them (core.autocrlf), blobs LF.
    zh-CN: 在 LF 换行的文本上做 move_text, 结果按各自文件原来的换行写回 (新目标文件沿用源文件的): 工作区在 Git 转换换行时
    (core.autocrlf) 是 CRLF, blob 是 LF."""
    source_eol = "\r\n" if "\r\n" in source else "\n"
    target_eol = source_eol if target is None else ("\r\n" if "\r\n" in target else "\n")

    def lf(text):
        return None if text is None else text.replace("\r\n", "\n")

    def back(text, eol):
        return text if text is None or eol == "\n" else text.replace("\n", eol)

    new_source, new_target, count = move_text(lf(source), lf(target), names)
    return back(new_source, source_eol), back(new_target, target_eol), count


def apply(index: StringIndex, move, src: Path):
    root = src.parent.parent
    names_by_file = defaultdict(set)
    for key, entries in move.items():
        for vf, e in entries:
            names_by_file[vf.path].add(key)
    moved = files = 0
    for path in sorted(names_by_file):
        vf = next(v for v in index.values if v.path == path)
        target = src / res.MOVE_TARGET[vf.source_set] / path.relative_to(src / vf.source_set)
        source_rel, target_rel = path.relative_to(root).as_posix(), target.relative_to(root).as_posix()
        names = names_by_file[path]
        # The working copy.
        # zh-CN: 工作区.
        source_text = path.read_bytes().decode("utf-8")
        target_text = target.read_bytes().decode("utf-8") if target.exists() else None
        new_source, new_target, count = move_file_texts(source_text, target_text, names)
        if not count:
            continue
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(new_target.encode("utf-8"))
        if new_source is None:
            path.unlink()
        else:
            path.write_bytes(new_source.encode("utf-8"))
        moved += count
        files += 1
        # The index: HEAD versions with the same move, so that uncommitted edits of others stay unstaged.
        # zh-CN: 索引: 对 HEAD 版本做同样的搬迁, 他人未提交的改动保持未暂存.
        head_source, head_target = head_text(root, source_rel), head_text(root, target_rel)
        if head_source is None:
            continue
        staged_source, staged_target, staged = move_file_texts(head_source, head_target, names)
        if staged:
            stage(root, target_rel, staged_target)
            stage(root, source_rel, staged_source)
    return moved, files


def overrides(index: StringIndex, merger: Path, candidates):
    """[(type, name, dependency)] of the candidates that a dependency of the merger.xml declares as well.
    zh-CN: merger.xml 中依赖库也声明了的候选 [(类型, 名字, 依赖)]."""
    text = merger.read_text(encoding="utf-8", errors="replace")
    found = defaultdict(set)
    for data_set in re.finditer(r"<dataSet ([^>]*)>(.*?)</dataSet>", text, re.S):
        attributes, chunk = data_set.groups()
        if "from-dependency=\"true\"" not in attributes:
            continue
        config = re.search(r"config=\"([^\"]+)\"", attributes)
        for source in re.findall(r"<source path=\"([^\"]+)\"", chunk):
            res_dir = Path(source)
            if not res_dir.is_dir():
                continue
            for values in res_dir.glob("values*/*.xml"):
                for e in parse_elements(values.read_text(encoding="utf-8", errors="replace"), str(values)):
                    found[e.key].add(config.group(1) if config else source)
    return [(kind, name, ", ".join(sorted(found[(kind, name)]))) for kind, name in sorted(candidates & found.keys())]


def main(argv=None):
    global ROOT
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("--src", default=str(ROOT / "app" / "src"))
    parser.add_argument("--keep", default=str(HERE / "inrt-string-keep.txt"))
    parser.add_argument("--tree", help="the revision named in the header (default: HEAD of the repository)")
    parser.add_argument("--out", help="write the list here instead of standard output")
    parser.add_argument("--check", nargs="?", const="", help="status 1 when strings only the app flavor needs are shared"
                        " or the shared side names app-only resources (with FILE: or the list differs from FILE)")
    parser.add_argument("--apply", action="store_true", help="move the listed elements and stage only this move")
    parser.add_argument("--overrides", help="print the candidates that a dependency of this merger.xml declares as well")
    args = parser.parse_args(argv)
    src = Path(args.src).resolve()
    ROOT = src.parent.parent
    keep_path = Path(args.keep) if args.keep else None
    index = StringIndex(src)
    move, stay, broken, candidates = classify(index, load_keep(keep_path))
    if args.overrides:
        for kind, name, dependency in overrides(index, Path(args.overrides), candidates):
            print("%s/%s  # overrides %s" % (kind, name, dependency))
        return 0
    if args.apply:
        moved, files = apply(index, move, src)
        print("moved %d elements of %d resources in %d files" % (moved, len(move), files))
        return 0
    tree = args.tree
    if tree is None:
        try:
            tree = subprocess.run(["git", "-C", str(ROOT), "rev-parse", "--short=9", "HEAD"], capture_output=True, text=True,
                                  check=True).stdout.strip()
        except (OSError, subprocess.CalledProcessError):
            tree = None
    text = render(index, move, stay, candidates, tree, keep_path)
    if args.check is not None:
        for where, (kind, name) in broken:
            print("app-only resource named by the shared side: %s/%s in %s" % (kind, name, where))
        if args.check:
            differs = res.body_of(Path(args.check).read_text(encoding="utf-8")) != res.body_of(text)
            print("check: the list %s %s, %d references to app-only resources from the shared side" % (
                "differs from" if differs else "matches", args.check, len(broken)))
            return 1 if differs or broken else 0
        for kind, name in move:
            print("string resource only the app flavor needs in the shared source sets: %s/%s" % (kind, name))
        print("check: %d string resources to move, %d references to app-only resources from the shared side" % (len(move), len(broken)))
        if move:
            hints.show("string-move")
        if broken:
            hints.show("string-broken")
        return 1 if move or broken else 0
    if args.out:
        Path(args.out).write_text(text, encoding="utf-8", newline="\n")
        print("%d resources to move, %d candidates stay" % (len(move), len(stay)))
    else:
        sys.stdout.write(text)
    return 0


if __name__ == "__main__":
    sys.exit(main())
