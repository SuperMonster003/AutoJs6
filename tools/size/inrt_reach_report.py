"""Reachability of host-only packages in the inrt template code (docs/inrt-slim/ROADMAP.md P0.2).

Input: the compiled classes of a variant (Kotlin and javac output directories under `app/build/intermediates`) and a
package list (tools/size/inrt-host-only-packages.txt). The script runs `jdeps -v` itself (or reads a saved output) and
works on top-level classes (`A$B` counts as `A`); class bytes are .class file sizes, a ratio only (not DEX bytes).

A list entry is a package or a top-level class; `!entry` takes a package or class out of its listed parent (P4.1,
tools/size/inrt-host-ui-cluster.txt).

Referrers fall into three kinds: kept code (outside the list), other listed packages, and the generated ViewBinding
classes `org.autojs.autojs6.databinding.*` (they follow the layouts, so they are not roots of the reachability, but they
are real references while the layouts stay in main and are reported on their own).

Report sections:
- reachability (research-03): listed classes referenced directly by kept code, reachable transitively, unreachable;
- (b) move cost per package (research-06 move_cost): classes outside the package that reference it, by kind;
- cut of each group and of the whole list (research-06 cluster_cut), and (a) the referrer -> referenced detail.

Usage:
  py -3.12 -I tools/size/inrt_reach_report.py [--build app/build] [--variant inrtRelease] [--classes DIR ...]
      [--jdeps PATH | --deps SAVED.txt] [--save-deps OUT.txt] [--packages LIST] [--groups g1,g2]
      [--markdown OUT.md] [--json OUT.json]
      [--assert-no-refs LIST [--assert-groups g1,g2] [--allow-databinding]]
      [--assert-no-package-refs PACKAGES [--package-deps SAVED.txt]]

`--assert-no-refs LIST` is the gate of the moving stages: it exits with status 1 when any class outside the packages of
LIST (the selected groups, default all) references a class inside them, and prints the references. jdeps defaults to
$JAVA_HOME/bin/jdeps, then `jdeps` on PATH (JDK 21: E:/.java/jdk-21.0.1/bin/jdeps.exe).

`--assert-no-package-refs PACKAGES` is the gate of the libraries and plugin API stubs the inrt flavor does not include
(P6.9, tools/size/inrt-excluded-packages.txt): full Java package names, any package; it runs jdeps once more for those
packages (or reads `--package-deps`, a saved `jdeps -v` output that is not limited to org.autojs) and exits with status 1
when a compiled class of the variant references a class in one of them or below. release does not minify (D2), so a
reference to a stub main compiles against with `compileOnly` would only fail at run time.

zh-CN:

inrt 模板代码中宿主专用包的可达性 (docs/inrt-slim/ROADMAP.md P0.2). 输入变体的编译产物 (`app/build/intermediates` 下的
Kotlin 与 javac 输出目录) 与包名单 (tools/size/inrt-host-only-packages.txt); 脚本自己运行 `jdeps -v` (或读取保存的输出),
按顶层类统计 (`A$B` 计入 `A`), 类字节为 .class 文件大小, 只作比例 (不等于 DEX 字节).

名单条目可以是包或顶层类; `!条目` 把包或类从名单内的父包中排除 (P4.1, tools/size/inrt-host-ui-cluster.txt).

引用方分三类: 保留代码 (名单外), 名单内的其他包, 生成的 ViewBinding 类 `org.autojs.autojs6.databinding.*` (随布局走,
不作为可达性的起点, 但布局还在 main 时是真实引用, 单独列出).

报告: 可达性 (research-03); (b) 每个包单独移走的引用数 (research-06 move_cost); 每组与整份名单的切割 (research-06
cluster_cut) 以及 (a) 引用方 -> 被引类的明细. `--assert-no-refs 名单` 是搬迁阶段的门禁: 名单 (所选分组, 默认全部)
之外有类引用名单内的类时退出码为 1, 并输出这些引用.

`--assert-no-package-refs 包名单` 是 inrt 风味不包含的库与插件 API 存根的门禁 (P6.9, tools/size/inrt-excluded-packages.txt): 完整的
Java 包名, 不限于 org.autojs; 脚本为这些包再运行一次 jdeps (或读取 `--package-deps`, 即不限于 org.autojs 的 `jdeps -v` 输出), 变体的
编译产物中有类引用这些包或其子包中的类时退出码为 1. release 不开 minify (D2), main 以 `compileOnly` 编译的存根若被引用, 只会在运行时失败.
"""
from __future__ import annotations

import argparse
import collections
import datetime
import json
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import inrt_gate_hints as hints  # noqa: E402

PREFIX = "org.autojs.autojs."
BINDING = "org.autojs.autojs6.databinding."
KIB = 1024.0
EDGE = re.compile(r"\s+(\S+)\s+->\s+(\S+)")


def top(name):
    return name.split("$", 1)[0]


def short(name):
    return "~." + name[len(PREFIX):] if name.startswith(PREFIX) else name


def load_packages(path, groups=None):
    """[(package, group)] in file order; [groups] limits the groups (None = every group not marked `optional`,
    ["all"] = every group). An entry is a package or a top-level class; `!entry` excludes it from its listed parent."""
    result = []
    group = "default"
    optional = set()
    for raw in Path(path).read_text(encoding="utf-8").splitlines():
        line = raw.split("#", 1)[0].strip()
        if not line:
            continue
        if line.startswith("["):
            group = line[1:line.index("]")].strip()
            if line[line.index("]") + 1:].split()[:1] == ["optional"]:
                optional.add(group)
            continue
        if groups == ["all"] or (groups is None and group not in optional) or (groups and group in groups):
            result.append((line, group))
    if groups is not None and groups != ["all"]:
        known = {g for _, g in load_packages(path, ["all"])}
        missing = sorted(set(groups) - known)
        if missing:
            raise SystemExit("unknown groups in %s: %s" % (path, ", ".join(missing)))
    return result


def class_dirs(build, variant):
    upper = variant[0].upper() + variant[1:]
    return [Path(build) / "intermediates/built_in_kotlinc" / variant / ("compile%sKotlin" % upper) / "classes",
            Path(build) / "intermediates/javac" / variant / ("compile%sJavaWithJavac" % upper) / "classes"]


def class_sizes(dirs):
    size = collections.Counter()
    for root in dirs:
        root = Path(root)
        for path in root.rglob("*.class"):
            name = path.relative_to(root).as_posix()[:-6].replace("/", ".")
            if name.endswith("module-info") or name.startswith("META-INF."):
                continue
            size[top(name)] += path.stat().st_size
    return size


def find_jdeps(explicit):
    if explicit:
        return explicit
    home = os.environ.get("JAVA_HOME")
    if home:
        for name in ("jdeps.exe", "jdeps"):
            candidate = Path(home) / "bin" / name
            if candidate.is_file():
                return str(candidate)
    return shutil.which("jdeps")


def run_jdeps(jdeps, dirs):
    command = [jdeps, "-v", "-e", r"org\.autojs\..*", *[str(d) for d in dirs]]
    out = subprocess.run(command, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if out.returncode != 0 and not out.stdout:
        raise SystemExit("jdeps failed (%d): %s" % (out.returncode, out.stderr.strip()[-500:]))
    return out.stdout


def parse_edges(text):
    edges = collections.defaultdict(set)
    for line in text.splitlines():
        match = EDGE.match(line)
        if match:
            a, b = top(match.group(1)), top(match.group(2))
            if a != b:
                edges[a].add(b)
    return edges


def load_full_packages(path):
    """Full Java package names of a list, one per line (`#` comments and blank lines ignored)."""
    result = []
    for raw in Path(path).read_text(encoding="utf-8").splitlines():
        line = raw.split("#", 1)[0].strip()
        if line:
            result.append(line)
    return result


def run_jdeps_packages(jdeps, dirs, packages):
    """`jdeps -v` of [dirs] limited to the dependences on [packages] and below."""
    regex = "|".join(re.escape(p) + r"(\..*)?" for p in packages)
    command = [jdeps, "-v", "-e", regex, *[str(d) for d in dirs]]
    out = subprocess.run(command, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if out.returncode != 0 and not out.stdout:
        raise SystemExit("jdeps failed (%d): %s" % (out.returncode, out.stderr.strip()[-500:]))
    return out.stdout


def package_refs(text, packages):
    """{referrer: set(referenced)} of top-level classes for the references of a `jdeps -v` output into [packages] (a
    package or below) from classes outside them."""
    def inside(name):
        return any(name == p or name.startswith(p + ".") for p in packages)
    refs = collections.defaultdict(set)
    for line in text.splitlines():
        match = EDGE.match(line)
        if match:
            a, b = top(match.group(1)), top(match.group(2))
            if inside(b) and not inside(a):
                refs[a].add(b)
    return refs


class Model:
    def __init__(self, size, edges, packages):
        self.size = size
        self.edges = edges
        # An entry `!x` takes the package or class x out of its listed parent (P4.1: the layout inspector stays in main
        # while the rest of ui.floating moves); it is not a package of the report.
        # zh-CN: 条目 `!x` 把包或类 x 从名单内的父包中排除 (P4.1: 布局分析留在 main, ui.floating 的其余部分移走); 它不是报告里的包.
        self.packages = [(p, g) for p, g in packages if not p.startswith("!")]
        self.group_of = dict(self.packages)
        # Longest entry first, so a nested listed package (or an exclusion) wins over its parent.
        # zh-CN: 先匹配最长的条目, 嵌套的包 (或排除项) 优先于其父包.
        self._ordered = sorted(((p.lstrip("!"), p.startswith("!")) for p, _ in packages), key=lambda e: len(e[0]), reverse=True)

    def package_of(self, name):
        if not name.startswith(PREFIX):
            return None
        rest = name[len(PREFIX):]
        for package, excluded in self._ordered:
            # A package matches the classes below it, an entry naming a top-level class matches that class.
            # zh-CN: 包匹配其下的类, 指向顶层类的条目匹配该类本身.
            if rest.startswith(package + ".") or rest == package:
                return None if excluded else package
        return None

    @staticmethod
    def kind(name):
        return "binding" if name.startswith(BINDING) else "kept"

    def reachability(self):
        listed = {c for c in self.size if self.package_of(c)}
        roots = [c for c in self.size if c not in listed and not c.startswith(BINDING)]
        direct = set()
        for root in roots:
            for target in self.edges.get(root, ()):
                if target in listed:
                    direct.add(target)
        seen = set(direct)
        stack = list(direct)
        while stack:
            current = stack.pop()
            for target in self.edges.get(current, ()):
                if target in listed and target not in seen:
                    seen.add(target)
                    stack.append(target)
        total = sum(self.size.values())
        listed_bytes = sum(self.size[c] for c in listed)
        per = {}
        for package, group in self.packages:
            names = [c for c in listed if self.package_of(c) == package]
            per[package] = {
                "group": group,
                "classes": len(names),
                "bytes": sum(self.size[c] for c in names),
                "reachableBytes": sum(self.size[c] for c in names if c in seen),
                "directlyReferenced": sum(1 for c in names if c in direct),
            }
        return {
            "classes": len(self.size), "bytes": total,
            "listedClasses": len(listed), "listedBytes": listed_bytes,
            "directClasses": len(direct), "directBytes": sum(self.size[c] for c in direct),
            "reachableClasses": len(seen), "reachableBytes": sum(self.size[c] for c in seen),
            "unreachableClasses": len(listed) - len(seen), "unreachableBytes": listed_bytes - sum(self.size[c] for c in seen),
            "packages": per,
        }

    def cut(self, members):
        """References from classes outside the package set [members] into it: {referrer: set(referenced)}."""
        members = set(members)
        refs = collections.defaultdict(set)
        for a, targets in self.edges.items():
            if self.package_of(a) in members:
                continue
            for b in targets:
                if self.package_of(b) in members:
                    refs[a].add(b)
        return refs

    def move_cost(self):
        rows = {}
        for package, group in self.packages:
            refs = self.cut([package])
            kept = sorted(a for a in refs if self.package_of(a) is None and self.kind(a) == "kept")
            binding = sorted(a for a in refs if a.startswith(BINDING))
            listed = collections.Counter(self.package_of(a) for a in refs if self.package_of(a))
            rows[package] = {"group": group, "kept": len(kept), "binding": len(binding),
                             "listed": sum(listed.values()), "listedBy": dict(listed.most_common()),
                             "keptReferrers": [short(a) for a in kept]}
        return rows

    def cut_summary(self, members):
        refs = self.cut(members)
        targets = set().union(*refs.values()) if refs else set()
        by_source = collections.Counter()
        for a in refs:
            by_source[short(a.rsplit(".", 1)[0]) if a.startswith(PREFIX) else a.rsplit(".", 1)[0]] += 1
        inside = [c for c in self.size if self.package_of(c) in set(members)]
        return {
            "packages": len(members), "classes": len(inside), "bytes": sum(self.size[c] for c in inside),
            "referrers": len(refs), "referenced": len(targets),
            "keptReferrers": sum(1 for a in refs if self.package_of(a) is None and not a.startswith(BINDING)),
            "bindingReferrers": sum(1 for a in refs if a.startswith(BINDING)),
            "listedReferrers": sum(1 for a in refs if self.package_of(a)),
            "bySource": dict(by_source.most_common()),
            "edges": {short(a): sorted(short(b) for b in bs) for a, bs in sorted(refs.items())},
        }


def build_report(model, source):
    groups = []
    for _, group in model.packages:
        if group not in groups:
            groups.append(group)
    report = {
        "schema": "autojs.inrt-reach-report/v1",
        "generatedAt": datetime.datetime.now().isoformat(timespec="seconds"),
        "source": source,
        "groups": {g: [p for p, pg in model.packages if pg == g] for g in groups},
        "reachability": model.reachability(),
        "moveCost": model.move_cost(),
        "cuts": {g: model.cut_summary([p for p, pg in model.packages if pg == g]) for g in groups},
    }
    report["cuts"]["(all)"] = model.cut_summary([p for p, _ in model.packages])
    return report


def render(report):
    reach = report["reachability"]
    pct = 100.0 * reach["listedBytes"] / reach["bytes"] if reach["bytes"] else 0.0
    lines = ["# inrt 宿主专用包可达性报告", "", "生成时间: %s; 来源: %s" % (report["generatedAt"], report["source"] or "-"), "",
             "名单分组: " + "; ".join("%s %d 个包" % (g, len(ps)) for g, ps in report["groups"].items()) + ". "
             "按顶层类统计, 类字节为 .class 文件大小 (只作比例). 引用方分 保留 (名单外), 名单内其他包, ViewBinding "
             "(`org.autojs.autojs6.databinding.*`, 不作为可达性起点) 三类.", "",
             "## 可达性 (research-03 口径)", "",
             "- 顶层类 %d 个, 类字节 %.0f KiB; 名单内 %d 个, %.0f KiB (%.1f%%)" % (
                 reach["classes"], reach["bytes"] / KIB, reach["listedClasses"], reach["listedBytes"] / KIB, pct),
             "- 被保留代码直接引用: %d 个类, %.0f KiB" % (reach["directClasses"], reach["directBytes"] / KIB),
             "- 传递可达: %d 个类, %.0f KiB; 不可达: %d 个类, %.0f KiB" % (
                 reach["reachableClasses"], reach["reachableBytes"] / KIB, reach["unreachableClasses"], reach["unreachableBytes"] / KIB),
             "", "## 每个包 (可达性与单独移走的引用数, research-06 move_cost 口径)", "",
             "| 包 | 组 | 类 | KiB | 可达 KiB | 被保留代码直接引用的类 | 包外引用类: 保留 | ViewBinding | 名单内其他包 | 名单内来源 |",
             "| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |"]
    cost = report["moveCost"]
    rows = sorted(reach["packages"].items(), key=lambda kv: (cost[kv[0]]["kept"] + cost[kv[0]]["listed"] + cost[kv[0]]["binding"], kv[0]))
    for package, row in rows:
        c = cost[package]
        lines.append("| %s | %s | %d | %.0f | %.0f | %d | %d | %d | %d | %s |" % (
            package, row["group"], row["classes"], row["bytes"] / KIB, row["reachableBytes"] / KIB, row["directlyReferenced"],
            c["kept"], c["binding"], c["listed"], ", ".join("%s:%d" % kv for kv in c["listedBy"].items()) or "-"))
    lines += ["", "## 分组整体移走 (research-06 cluster_cut 口径)", "",
              "| 集合 | 包 | 类 | KiB | 组外引用类 | 其中 保留 / ViewBinding / 名单内其他组 | 被引类 |", "| --- | ---: | ---: | ---: | ---: | --- | ---: |"]
    for name, cut in report["cuts"].items():
        lines.append("| %s | %d | %d | %.0f | %d | %d / %d / %d | %d |" % (
            name, cut["packages"], cut["classes"], cut["bytes"] / KIB, cut["referrers"], cut["keptReferrers"],
            cut["bindingReferrers"], cut["listedReferrers"], cut["referenced"]))
    for name, cut in report["cuts"].items():
        lines += ["", "### %s: 组外引用类的来源包" % name, ""]
        lines += ["- %d %s" % (n, source) for source, n in list(cut["bySource"].items())[:40]] or ["- (无)"]
    for name, cut in report["cuts"].items():
        lines += ["", "### %s: 引用明细 (组外引用类 -> 组内被引类)" % name, ""]
        lines += ["- `%s` -> %s" % (a, ", ".join("`%s`" % b for b in bs)) for a, bs in cut["edges"].items()] or ["- (无)"]
    return "\n".join(lines).rstrip() + "\n"


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    here = Path(__file__).resolve().parent
    parser.add_argument("--build", default=str(here.parent.parent / "app" / "build"), help="the app module build directory")
    parser.add_argument("--variant", default="inrtRelease")
    parser.add_argument("--classes", action="append", help="class directory (repeatable; replaces --build / --variant)")
    parser.add_argument("--jdeps", help="jdeps executable")
    parser.add_argument("--deps", help="read a saved `jdeps -v` output instead of running jdeps")
    parser.add_argument("--save-deps", help="write the jdeps output to this file")
    parser.add_argument("--packages", default=str(here / "inrt-host-only-packages.txt"))
    parser.add_argument("--groups", help="comma separated groups of --packages, or `all` (default: the groups not marked optional)")
    parser.add_argument("--source", help="free text recorded as the source (commit, variant)")
    parser.add_argument("--markdown")
    parser.add_argument("--json")
    parser.add_argument("--assert-no-refs", metavar="LIST", help="exit 1 when classes outside LIST reference classes inside it")
    parser.add_argument("--assert-groups", help="comma separated groups of the --assert-no-refs list, or `all` (default: not optional)")
    parser.add_argument("--allow-databinding", action="store_true", help="the gate ignores ViewBinding referrers")
    parser.add_argument("--assert-no-package-refs", metavar="PACKAGES",
                        help="exit 1 when a class of the variant references a class of these full Java packages (P6.9)")
    parser.add_argument("--package-deps", help="a saved `jdeps -v` output for --assert-no-package-refs (not limited to org.autojs)")
    args = parser.parse_args(argv)

    dirs = [Path(d) for d in args.classes] if args.classes else class_dirs(args.build, args.variant)
    missing = [str(d) for d in dirs if not d.is_dir()]
    if missing:
        print("class directory missing: " + ", ".join(missing), file=sys.stderr)
        return 2
    if args.deps:
        text = Path(args.deps).read_text(encoding="utf-8", errors="replace")
    else:
        jdeps = find_jdeps(args.jdeps)
        if not jdeps:
            print("jdeps not found; pass --jdeps or set JAVA_HOME", file=sys.stderr)
            return 2
        text = run_jdeps(jdeps, dirs)
    if args.save_deps:
        Path(args.save_deps).write_text(text, encoding="utf-8", newline="\n")
    size = class_sizes(dirs)
    edges = parse_edges(text)
    groups = [g.strip() for g in args.groups.split(",")] if args.groups else None
    model = Model(size, edges, load_packages(args.packages, groups))
    report = build_report(model, args.source or ", ".join(str(d) for d in dirs))
    if args.json:
        Path(args.json).parent.mkdir(parents=True, exist_ok=True)
        Path(args.json).write_text(json.dumps(report, ensure_ascii=False, indent=1) + "\n", encoding="utf-8", newline="\n")
    if args.markdown:
        Path(args.markdown).parent.mkdir(parents=True, exist_ok=True)
        Path(args.markdown).write_text(render(report), encoding="utf-8", newline="\n")
    reach = report["reachability"]
    print("classes %d (%.0f KiB); listed %d (%.0f KiB); direct %d; reachable %d (%.0f KiB); unreachable %d (%.0f KiB)" % (
        reach["classes"], reach["bytes"] / KIB, reach["listedClasses"], reach["listedBytes"] / KIB, reach["directClasses"],
        reach["reachableClasses"], reach["reachableBytes"] / KIB, reach["unreachableClasses"], reach["unreachableBytes"] / KIB))
    for name, cut in report["cuts"].items():
        print("cut %-16s %3d packages, %5d classes, referrers %d (kept %d, binding %d, listed %d)" % (
            name, cut["packages"], cut["classes"], cut["referrers"], cut["keptReferrers"], cut["bindingReferrers"], cut["listedReferrers"]))
    status = 0
    if args.assert_no_refs:
        gate_groups = [g.strip() for g in args.assert_groups.split(",")] if args.assert_groups else None
        gate = Model(size, edges, load_packages(args.assert_no_refs, gate_groups))
        refs = gate.cut([p for p, _ in gate.packages])
        if args.allow_databinding:
            refs = {a: bs for a, bs in refs.items() if not a.startswith(BINDING)}
        if refs:
            print("FAIL no-refs gate (%s): %d referrer classes outside the list" % (args.assert_no_refs, len(refs)))
            for a, bs in sorted(refs.items())[:200]:
                print("  %s -> %s" % (short(a), ", ".join(sorted(short(b) for b in bs))))
            hints.show("reach-refs")
            status = 1
        else:
            print("PASS no-refs gate (%s): no class outside the list references it" % args.assert_no_refs)
    if args.assert_no_package_refs:
        packages = load_full_packages(args.assert_no_package_refs)
        if args.package_deps:
            package_text = Path(args.package_deps).read_text(encoding="utf-8", errors="replace")
        else:
            jdeps = find_jdeps(args.jdeps)
            if not jdeps:
                print("jdeps not found; pass --jdeps or set JAVA_HOME", file=sys.stderr)
                return 2
            package_text = run_jdeps_packages(jdeps, dirs, packages)
        refs = package_refs(package_text, packages)
        if refs:
            print("FAIL no-package-refs gate (%s): %d classes reference the excluded packages" % (args.assert_no_package_refs, len(refs)))
            for a, bs in sorted(refs.items())[:200]:
                print("  %s -> %s" % (short(a), ", ".join(sorted(bs))))
            hints.show("reach-packages")
            status = 1
        else:
            print("PASS no-package-refs gate (%s): no class references the %d excluded packages" % (
                args.assert_no_package_refs, len(packages)))
    return status


if __name__ == "__main__":
    sys.exit(main())
