"""The move list of P4.3 (docs/inrt-slim/ROADMAP.md): which source files the host UI cluster list moves out of the shared
source sets, and which shared test sources name their declarations.

Usage:
  py -3.12 -I tools/size/inrt_move_list.py [--list tools/size/inrt-host-ui-cluster.txt] [--src app/src]
      [--tree REV] [--out FILE] [--check FILE] [--gate]

A source file of `main`, `debug` or `release` moves when its top-level declarations are in the list (as
tools/size/inrt_reach_report.py matches them: longest entry first, `!entry` keeps it); a file with declarations on both
sides is an error, since P4.2 left only whole files. A test source of `test`, `androidTest`, `testDebug` or `testRelease`
moves to the matching app flavor test source set when it names (by import, by its fully qualified name, or from the same
package) a declaration of a moving file, a host-only declaration already in `app`, `appDebug`, `appRelease` or in the
app flavor test source sets (apart from the names the inrt flavor declares as well, the S2 registrations), or a
declaration of a test source moving with them (test helpers, transitively; unit tests and device tests apart, since they
compile apart). Names in comments and string literals do not count; an import counts even when unused, since it does
not compile without the declaration. `--check FILE` compares the generated list with FILE apart from the header and
exits with status 1 when they differ (P4.3 runs it before moving, since other themes keep changing the files of the
cluster).

`--gate` is the check after P4.3 that cluster code stays out of the shared source sets (together with
`inrt_reach_report.py --assert-no-refs`): the move list has to be empty. It exits with status 1 when a file of `main`,
`debug` or `release` belongs to the list or a shared test source names a declaration of the app flavor source sets or of
their test source sets (it would not compile for inrt), status 2 when a file mixes both sides of the list, and prints
them.

zh-CN: P4.3 的搬迁清单 (docs/inrt-slim/ROADMAP.md): 宿主界面簇名单让哪些源文件移出共用源集, 以及哪些共用测试源文件随之搬迁.
`main`, `debug`, `release` 的源文件在其顶层声明属于名单时搬迁 (匹配方式同 tools/size/inrt_reach_report.py: 最长条目优先, `!条目`
留下); 同一文件的声明分属两边时报错, 因为 P4.2 之后只剩整个文件. `test`, `androidTest`, `testDebug`, `testRelease` 的测试源文件在
用到 (import, 完整限定名, 或同一个包) 以下声明时搬到对应的 app 风味测试源集: 随迁源文件的声明, `app`, `appDebug`, `appRelease` 与
app 风味测试源集中已有的宿主专用声明 (inrt 风味也声明的同名者除外, 即 S2 登记), 随迁测试源文件的声明 (测试辅助类, 传递; 单测与设备测试
分开编译, 分开计算). 注释与字符串字面量里的名字不算; import 即使没用到也算, 因为缺了声明就编译不过. `--check FILE` 把生成的清单与
FILE 比较 (不含文件头), 不同时退出码为 1 (其他主题一直在改簇内文件, P4.3 搬迁前先运行它).

`--gate` 是 P4.3 之后 "簇内代码不得回到共用源集" 的检查 (与 `inrt_reach_report.py --assert-no-refs` 一起): 搬迁清单必须为空.
`main`, `debug`, `release` 中有文件属于名单, 或共用测试源文件用到 app 风味源集或其测试源集的声明 (在 inrt 编译不过) 时退出码为 1,
同一文件的声明分属名单内外时为 2, 并输出这些文件.

Created by Claude (Opus 5.5) on Nov 19, 2026.
"""
from __future__ import annotations

import argparse
import re
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

import inrt_reach_report as reach  # noqa: E402

ROOT = HERE.parent.parent
PREFIX = reach.PREFIX
PACKAGE_DIR = "java/org/autojs/autojs/"
SOURCE_SETS = {"main": "app", "debug": "appDebug", "release": "appRelease"}
APP_SETS = tuple(SOURCE_SETS.values())
INRT_SETS = ("inrt", "inrtDebug", "inrtRelease")
TEST_SETS = {"test": "testApp", "androidTest": "androidTestApp", "testDebug": "testAppDebug", "testRelease": "testAppRelease"}
# Unit tests and device tests compile apart: a test helper of one family is never named by the other.
# zh-CN: 单测与设备测试分开编译: 一类的测试辅助类不会被另一类用到.
DEVICE_TEST_SETS = ("androidTest", "androidTestApp")
NAMES_SHOWN = 4

PACKAGE_LINE = re.compile(r"^\s*package\s+([\w.]+)", re.M)
FILE_JVM_NAME = re.compile(r"^@file:JvmName\(\s*\"(\w+)\"\s*\)", re.M)
KOTLIN_CLASS = re.compile(
    r"^((?:(?:public|internal|private|data|sealed|abstract|open|enum|annotation|inline|value|inner|expect|actual|fun)\s+)*)"
    r"(?:class|object|interface|typealias)\s+(\w+)", re.M)
# `fun interface X` is a class declaration, not a function named "interface".
# zh-CN: `fun interface X` 声明的是类, 不是名为 "interface" 的函数.
KOTLIN_MEMBER = re.compile(
    r"^((?:(?:public|internal|private|inline|const|lateinit|operator|infix|suspend|tailrec|external)\s+)*)"
    r"(?:fun(?!\s+interface\b)|val|var)\s+(?:<[^>]*>\s*)?(?:[\w.<>?, ]+\.)?(\w+)", re.M)
IMPORT_LINE = re.compile(r"^\s*import\s+(?:static\s+)?([\w.]*\w)(\.\*)?", re.M)
IDENTIFIER = re.compile(r"[A-Za-z_]\w*")
# Comments and string literals: a class name inside a string is not a reference the compiler sees.
# zh-CN: 注释与字符串字面量: 字符串里的类名不是编译器看到的引用.
COMMENT = re.compile(r'//[^\n]*|/\*.*?\*/|""".*?"""|"(?:\\.|[^"\\\n])*"|' + r"'(?:\\.|[^'\\\n])+'", re.S)


def declarations(path: Path, text: str):
    """[(simple name, JVM top-level class, file-private)] of a source file.
    zh-CN: 源文件的顶层声明 [(简单名, JVM 顶层类, 是否文件私有)]."""
    match = PACKAGE_LINE.search(text)
    package = match.group(1) if match else ""
    if path.suffix == ".java":
        return package, [(path.stem, package + "." + path.stem, False)]
    code = COMMENT.sub(" ", text)
    jvm_name = FILE_JVM_NAME.search(text)
    facade = package + "." + (jvm_name.group(1) if jvm_name else path.stem + "Kt")
    # File-private declarations decide the side of the file but are named by no other file.
    # zh-CN: 文件私有的声明参与判断文件属于哪一边, 但不会被其他文件用到.
    result = [(name, package + "." + name, "private" in mods.split()) for mods, name in KOTLIN_CLASS.findall(code)]
    result += [(name, facade, "private" in mods.split()) for mods, name in KOTLIN_MEMBER.findall(code)]
    return package, result


def build(list_path: Path, src: Path):
    """(files of the list in the shared source sets with their target, mixed files, shared tests to move with them).
    zh-CN: (共用源集中属于名单的文件及目标源集, 声明分属两边的文件, 需随之搬迁的共用测试)."""
    model = reach.Model({}, {}, reach.load_packages(list_path))
    moved, mixed, names = [], [], {}
    for source_set, target in SOURCE_SETS.items():
        for path in sources(src, source_set):
            text = path.read_text(encoding="utf-8", errors="replace")
            package, decls = declarations(path, text)
            # A file-private class moves with its file, whatever the list says of its name.
            # zh-CN: 文件私有的类随文件搬迁, 不看名单对其名字的划分.
            visible = [jvm for _, jvm, private in decls if not private] or [jvm for _, jvm, _ in decls]
            sides = {model.package_of(jvm) is not None for jvm in visible}
            if len(sides) > 1:
                mixed.append(path)
                continue
            if sides == {True}:
                moved.append((path, target))
                add_names(names, package, decls)
    # The host-only declarations already in the app flavor source sets and their tests count as well, apart from those the
    # inrt flavor declares under the same name (the S2 registrations): a shared test naming them does not compile for inrt.
    # zh-CN: app 风味源集与其测试源集中已有的宿主专用声明也算在内, inrt 风味同名声明的 (S2 登记) 除外: 用到它们的共用测试在 inrt 编译不过.
    both = set()
    for source_set in INRT_SETS:
        for path in sources(src, source_set):
            package, decls = declarations(path, path.read_text(encoding="utf-8", errors="replace"))
            both.update(package + "." + name for name, _, _ in decls)
    test_names = {}
    for source_set in APP_SETS + tuple(TEST_SETS.values()):
        target = names if source_set in APP_SETS else test_names.setdefault(family(source_set), {})
        for path in sources(src, source_set):
            package, decls = declarations(path, path.read_text(encoding="utf-8", errors="replace"))
            add_names(target, package, [decl for decl in decls if package + "." + decl[0] not in both])
    return moved, mixed, tests_naming(src, names, test_names)


def sources(src: Path, source_set: str):
    base = src / source_set / "java"
    return sorted(p for p in base.rglob("*") if p.suffix in (".kt", ".java")) if base.exists() else []


def add_names(names, package, decls):
    for name, _, private in decls:
        if not private:
            names.setdefault(name, set()).add((package, package + "." + name))


def family(source_set: str) -> str:
    return "device" if source_set in DEVICE_TEST_SETS else "unit"


def tests_naming(src: Path, names, test_names=None):
    """[(path, target, used)] of the shared test sources that name one of [names], or of [test_names] (family -> names
    of test declarations), or of the declarations of a test source already in the result (to a fixed point).
    zh-CN: 用到 [names] 或 [test_names] (类别 -> 测试中的声明) 中声明的共用测试源文件 [(路径, 目标源集, 用到的声明)];
    已列入的测试源文件的声明也算在内, 直到不再增加."""
    test_names = {key: {name: set(found) for name, found in value.items()} for key, value in (test_names or {}).items()}
    files = []
    for source_set, target in TEST_SETS.items():
        base = src / source_set / "java"
        if not base.exists():
            continue
        for path in sorted(p for p in base.rglob("*") if p.suffix in (".kt", ".java")):
            text = path.read_text(encoding="utf-8", errors="replace")
            package, decls = declarations(path, text)
            imports = IMPORT_LINE.findall(text)
            body = COMMENT.sub(" ", text)
            files.append({
                "path": path, "target": target, "family": family(source_set), "package": package, "decls": decls,
                "explicit": {name for name, star in imports if not star},
                "wildcard": {name for name, star in imports if star},
                "body": body, "tokens": set(IDENTIFIER.findall(body)),
            })
    found = {}
    changed = True
    while changed:
        changed = False
        for entry in files:
            if entry["path"] in found:
                continue
            used = naming(entry, names) | naming(entry, test_names.get(entry["family"], {}))
            if used:
                found[entry["path"]] = (entry["path"], entry["target"], sorted(used))
                add_names(test_names.setdefault(entry["family"], {}), entry["package"], entry["decls"])
                changed = True
    return [found[path] for path in sorted(found, key=lambda p: p.as_posix())]


def naming(entry, names):
    used = set()
    for name in entry["tokens"] & names.keys():
        for decl_package, fqn in names[name]:
            if (fqn in entry["explicit"] or decl_package in entry["wildcard"] or decl_package == entry["package"]
                    or fqn in entry["body"]):
                used.add(fqn[len(PREFIX):])
    return used


def gate(list_path: Path, src: Path):
    """(files of the list in the shared source sets, mixed files, shared tests naming declarations of the app flavor sets):
    after P4.3 all three are empty.
    zh-CN: (共用源集中属于名单的文件, 声明分属两边的文件, 用到 app 风味源集声明的共用测试): P4.3 之后三者都为空."""
    return build(list_path, src)


def manifest_lines(src: Path, moved):
    lines = []
    for source_set, target in SOURCE_SETS.items():
        if source_set == "main":
            continue
        manifest = src / source_set / "AndroidManifest.xml"
        if not manifest.exists():
            continue
        text = manifest.read_text(encoding="utf-8")
        components = [path.stem for path, _ in sorted(moved, key=lambda m: m[0].as_posix().lower())
                      if path.parts[len(src.parts)] == source_set and "." + path.stem + "\"" in text]
        if components:
            lines.append("%s (the components of %s) -> %s" % (
                rel(manifest), " and ".join(components), rel(src / target / "AndroidManifest.xml")))
    return lines


def rel(path: Path) -> str:
    try:
        return path.resolve().relative_to(ROOT).as_posix()
    except ValueError:
        return path.as_posix()


def render(list_path: Path, src: Path, tree: str | None, moved, tests) -> str:
    out = [
        "# P4.2 move list for P4.3 (docs/inrt-slim/ROADMAP.md), generated by tools/size/inrt_move_list.py: source path -> target source set.",
        "# Generated from %s on the tree of %s; whole files only (no file of the list mixes" % (rel(list_path), tree or "the working copy"),
        "# listed and kept top-level declarations). P4.3 moves them with git mv and keeps the package names.",
        "# zh-CN: P4.2 给 P4.3 的搬迁清单 (tools/size/inrt_move_list.py 生成), 每行 \"源路径 -> 目标源集\"; 只搬整个文件, 包名不变.",
        "",
        "[sources] %d" % len(moved),
    ]
    order = list(SOURCE_SETS)
    for path, target in sorted(moved, key=lambda m: (order.index(m[0].parts[len(src.parts)]), m[0].as_posix().lower())):
        out.append("%s -> app/src/%s/java" % (rel(path), target))
    manifest = manifest_lines(src, moved)
    if manifest:
        out += ["", "[manifest]"] + manifest
    out += ["", "[tests] %d (shared test sources that name declarations of the files above; after # the declarations they name, "
                "\"...\" when more)" % len(tests)]
    test_order = list(TEST_SETS)
    for path, target, used in sorted(tests, key=lambda t: (test_order.index(t[0].parts[len(src.parts)]) % 2, t[0].as_posix().lower())):
        shown = ", ".join(used[:NAMES_SHOWN]) + (" ..." if len(used) > NAMES_SHOWN else "")
        out.append("%s -> app/src/%s/java  # %s" % (rel(path), target, shown))
    return "\n".join(out) + "\n"


def body_of(text: str):
    return [line for line in text.splitlines() if not line.startswith("#")]


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("--list", default=str(HERE / "inrt-host-ui-cluster.txt"))
    parser.add_argument("--src", default=str(ROOT / "app" / "src"))
    parser.add_argument("--tree", help="the revision named in the header (default: HEAD of the repository)")
    parser.add_argument("--out", help="write the list here instead of standard output")
    parser.add_argument("--check", help="compare with this move list (header aside); status 1 when they differ")
    parser.add_argument("--gate", action="store_true",
                        help="status 1 when the move list is not empty (a shared source of the list, "
                             "a shared test naming the app flavor sets)")
    args = parser.parse_args(argv)
    list_path, src = Path(args.list), Path(args.src)
    tree = args.tree
    if tree is None:
        try:
            tree = subprocess.run(["git", "-C", str(ROOT), "rev-parse", "--short=9", "HEAD"], capture_output=True, text=True,
                                  check=True).stdout.strip()
        except (OSError, subprocess.CalledProcessError):
            tree = None
    if args.gate:
        moved, mixed, tests = gate(list_path, src)
        for path in mixed:
            print("mixed: %s (declarations on both sides of the list)" % rel(path))
        for path, target in moved:
            print("shared source of the list: %s -> app/src/%s/java" % (rel(path), target))
        for path, target, used in tests:
            print("shared test to move: %s -> app/src/%s/java  # %s" % (
                rel(path), target, ", ".join(used[:NAMES_SHOWN]) + (" ..." if len(used) > NAMES_SHOWN else "")))
        print("gate: %d sources of the list in the shared source sets, %d shared tests to move to the app flavor test sets, %d mixed" % (
            len(moved), len(tests), len(mixed)))
        return 2 if mixed else 1 if moved or tests else 0
    moved, mixed, tests = build(list_path, src)
    if mixed:
        for path in mixed:
            print("mixed: %s (declarations on both sides of the list)" % rel(path), file=sys.stderr)
        return 2
    text = render(list_path, src, tree, moved, tests)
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
            print("move list differs: %d lines only in %s, %d only in the generated list" % (len(removed), args.check, len(added)))
            return 1
        print("move list up to date: %d sources, %d tests" % (len(moved), len(tests)))
        return 0
    if args.out:
        Path(args.out).write_text(text, encoding="utf-8", newline="\n")
        print("%s: %d sources, %d tests" % (args.out, len(moved), len(tests)))
    else:
        sys.stdout.write(text)
    return 0


if __name__ == "__main__":
    sys.exit(main())
