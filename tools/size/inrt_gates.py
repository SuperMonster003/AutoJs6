"""All gates of the packaged app template in one command (docs/inrt-slim/ROADMAP.md P7.1), as the pre-push check
(D:/idea-projects/prepush_check.py) and CI (.github/workflows/android.yml) run them.

Usage:
  py -3.12 -I tools/size/inrt_gates.py source     # no build needed, about 30 s
  py -3.12 -I tools/size/inrt_gates.py package [--apk APK] [--build app/build]   # after :app:assembleInrtRelease
  py -3.12 -I tools/size/inrt_gates.py all [--apk APK] [--build app/build]
  py -3.12 -I tools/size/inrt_gates.py affected [--base REV]

`source` runs the gates that read the sources only: inrt_move_list.py --gate (cluster files in the shared source sets,
shared tests or shared code naming the app flavor), inrt_string_owner.py --check and inrt_res_owner.py --gate.
`package` runs the gates that read the inrt release build: inrt_reach_report.py --assert-no-refs (the list
tools/size/inrt-host-ui-cluster.txt) --assert-no-package-refs (tools/size/inrt-excluded-packages.txt) on the compiled
classes under `app/build/intermediates` (so a build on the build worker does not do, see .claude/rules/build-gate.md:
build with BUILD_GATE_LOCAL=1), inrt_manifest_audit.py and inrt_size_gate.py on the universal template APK. Every gate
prints its own findings and how to fix them; the summary lists each gate with its status and time. The exit status is 0
when every gate passed, 1 otherwise.

`affected` tells whether the changes since REV (default: the upstream branch; the merge base is used) plus the
uncommitted ones can change the template, that is whether the `package` gates have to run: exit status 0 (yes, with the
first such path) or 3 (only documentation: `docs/`, `.changelog/`, `.readme/`, `.github/`, Markdown files outside `app/`).
Without an upstream the answer is yes.

zh-CN: 打包应用模板的全部门禁, 一条命令运行 (docs/inrt-slim/ROADMAP.md P7.1), 推送前检查 (D:/idea-projects/prepush_check.py) 与 CI
(.github/workflows/android.yml) 都这样调用. `source` 只读源码 (不用构建, 约 30 秒): inrt_move_list.py --gate (名单内文件在共用源集,
共用测试或共用代码用到 app 风味), inrt_string_owner.py --check, inrt_res_owner.py --gate. `package` 读 inrt release 的构建产物:
在 `app/build/intermediates` 的编译产物上运行 inrt_reach_report.py 的两道断言 (所以工作机上的构建不行, 要加 BUILD_GATE_LOCAL=1 在本机
构建, 见 .claude/rules/build-gate.md), 在 universal 模板 APK 上运行 inrt_manifest_audit.py 与 inrt_size_gate.py. 每道门禁各自输出问题与
改法, 最后汇总每道门禁的结果与耗时; 全部通过时退出码为 0, 否则为 1. `affected` 判断 REV (默认上游分支, 取合并基点) 以来的改动加未提交
的改动会不会改变模板, 即是否要跑 `package`: 退出码 0 (要, 并给出第一个这样的路径) 或 3 (只有文档: `docs/`, `.changelog/`, `.readme/`,
`.github/`, `app/` 之外的 Markdown). 没有上游分支时回答 "要".

Created by Claude (Opus 5.5) on Nov 27, 2026.
"""
from __future__ import annotations

import argparse
import subprocess
import sys
import time
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
DOC_PREFIXES = ("docs/", ".changelog/", ".readme/", ".github/")
NOT_AFFECTED = 3


def source_gates():
    return [
        ("move list (inrt_move_list.py --gate)", ["inrt_move_list.py", "--gate"]),
        ("strings (inrt_string_owner.py --check)", ["inrt_string_owner.py", "--check"]),
        ("resources (inrt_res_owner.py --gate)", ["inrt_res_owner.py", "--gate"]),
    ]


def package_gates(build: str | None, apk: str | None):
    reach = ["inrt_reach_report.py", "--variant", "inrtRelease",
             "--assert-no-refs", str(HERE / "inrt-host-ui-cluster.txt"),
             "--assert-no-package-refs", str(HERE / "inrt-excluded-packages.txt")]
    if build:
        reach += ["--build", build]
    template = Path(apk) if apk else find_apk()
    gates = [("classes (inrt_reach_report.py --assert-no-refs --assert-no-package-refs)", reach)]
    if template is None:
        gates.append(("template APK", None))
    else:
        gates.append(("manifest (inrt_manifest_audit.py)", ["inrt_manifest_audit.py", str(template)]))
        gates.append(("size (inrt_size_gate.py)", ["inrt_size_gate.py", "--apk", str(template)]))
    return gates, template


def find_apk():
    sys.path.insert(0, str(HERE))
    import inrt_size_gate  # noqa: E402
    return inrt_size_gate.find_apk(ROOT)


def run_gates(gates):
    results = []
    for name, command in gates:
        print("== %s" % name, flush=True)
        if command is None:
            print("no template APK under app/build/outputs/apk/inrt/release or app/build/runtime-kit; "
                  "build :app:assembleInrtRelease first, or pass --apk", flush=True)
            results.append((name, 2, 0.0))
            continue
        start = time.monotonic()
        code = subprocess.run([sys.executable, "-I", str(HERE / command[0]), *command[1:]], cwd=ROOT).returncode
        results.append((name, code, time.monotonic() - start))
    print("== summary")
    for name, code, seconds in results:
        print("%s %-76s %6.1f s%s" % ("ok  " if code == 0 else "FAIL", name, seconds, "" if code == 0 else "  (exit %d)" % code))
    failed = sum(code != 0 for _, code, _ in results)
    print("%d/%d inrt gates passed" % (len(results) - failed, len(results)))
    return 1 if failed else 0


def git(root: Path, *args):
    return subprocess.run(["git", "-C", str(root), "-c", "core.quotepath=false", *args], capture_output=True, text=True, encoding="utf-8", errors="replace")


def documentation_only(path: str) -> bool:
    if path.startswith("app/"):
        return False
    return path.startswith(DOC_PREFIXES) or path.endswith(".md")


def affected(base: str | None, root: Path = ROOT):
    base = base or "@{upstream}"
    merge = git(root, "merge-base", base, "HEAD")
    if merge.returncode != 0:
        print("affected: no merge base with %s, so the package gates run" % base)
        return 0
    changed = git(root, "diff", "--name-only", merge.stdout.strip(), "HEAD").stdout.splitlines()
    for line in git(root, "status", "--porcelain", "--untracked-files=all").stdout.splitlines():
        changed.append(line[3:].split(" -> ")[-1].strip('"'))
    for path in changed:
        if not documentation_only(path):
            print("affected: %d changed paths since %s; %s can change the template" % (len(changed), base, path))
            return 0
    print("affected: %d changed paths since %s, documentation only; the package gates can be skipped" % (len(changed), base))
    return NOT_AFFECTED


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("what", choices=("source", "package", "all", "affected"))
    parser.add_argument("--apk", help="package: the universal template APK (default: the newest build)")
    parser.add_argument("--build", help="package: the app module build directory (default: app/build)")
    parser.add_argument("--base", help="affected: compare with this revision (default: the upstream branch)")
    args = parser.parse_args(argv)
    if args.what == "affected":
        return affected(args.base)
    gates = []
    if args.what in ("source", "all"):
        gates += source_gates()
    if args.what in ("package", "all"):
        gates += package_gates(args.build, args.apk)[0]
    return run_gates(gates)


if __name__ == "__main__":
    sys.exit(main())
