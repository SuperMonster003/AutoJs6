"""Regression matrix of the packaged app smoke on one device (docs/inrt-slim/ROADMAP.md P5.2).

Runs smoke_check.py once per build option combination (both variants, `--runtime-dex auto`), then packages the
`minimal` variant with launchConfig.requiresSharedStorage under its own package name and runs packaged_texts_check.py
on it (settings, log and shared storage request pages in zh-CN / en / ar; system languages below API 33). Combinations:
- default: project.json as it is;
- services-off: accessibilityService / notificationListenerService false;
- zh-en: locales ["zh-Hans", "en"];
- dex: libs ["Runtime DEX Compilation"];
- minimal: services off and locales ["en"] (no runtime DEX compilation either).
The host, host test and template APKs are installed by the first run only; smoke_check backs the originals up once into
--work. The log of every run is `<work>/matrix/<combo>.log`, its packaged APKs and summaries are copied to
`<work>/matrix/<combo>/`, and `<work>/matrix/matrix-<serial>.json` records the item counts, failures and APK bytes.
One line per combination; the exit code is 1 when any run failed. `--restore` installs the originals back at the end
(real devices; read-only AVDs drop everything when closed).

Usage:
  py -3.12 -I tools/inrt-slim/smoke/matrix.py -s SERIAL --work DIR --host-apk APK --test-apk APK --template-apk APK
      [--abi ABI] [--combos default,services-off,zh-en,dex,minimal] [--no-texts] [--restore] [--package-suffix SUFFIX]
      [--strict] [--zxing-jar JAR]

`--strict` (templates from docs/inrt-slim/ROADMAP.md P6.20 on) passes --packaged-short-forms, --layout-inspection,
--compile-support, --jvm-source and --packaged-unavailable to every run, so that the items those switches require fail the
combination instead of printing as info (without it the matrix only checks the items smoke_check always requires);
`--zxing-jar JAR` passes the ZXing core jar of the docs example (D51).

`--package-suffix .p5` appends SUFFIX to the package names of both variants (for a device whose accessibility component
of the usual package cannot be bound again before a reboot, the known G8441 issue of smoke/README.md); those packages are
uninstalled at the end.

zh-CN:

单台设备上的打包应用冒烟回归矩阵 (docs/inrt-slim/ROADMAP.md P5.2). 每种打包选项组合运行一次 smoke_check.py (两个变体,
`--runtime-dex auto`), 然后用独立包名打包带 launchConfig.requiresSharedStorage 的 `minimal` 变体, 对它运行 packaged_texts_check.py
(设置页, 日志页与共享存储申请, zh-CN / en / ar; API 33 以下切系统语言). 组合: default (project.json 原样), services-off (两项服务都为
false), zh-en (locales 为 zh-Hans 与 en), dex (libs 为 Runtime DEX Compilation), minimal (服务都关, locales 只有 en, 也不带运行时 DEX 编译).
宿主, 宿主测试包与模板插件只在第一次运行时安装; smoke_check 只在第一次把原包备份到 --work. 每次运行的日志为
`<work>/matrix/<组合>.log`, 打包产物与摘要复制到 `<work>/matrix/<组合>/`, `<work>/matrix/matrix-<序列号>.json` 记录各项计数, 失败项与 APK 字节.
每个组合输出一行; 有运行失败时退出码为 1. `--restore` 在最后装回原包 (真机用; 只读 AVD 关闭后一切随覆盖层丢弃).
`--package-suffix .p5` 给两个变体的包名加后缀 (用于原包名的无障碍组件在重启前无法再绑定的设备, 即 smoke/README.md 记录的 G8441 已知问题),
这些包在最后卸载.
`--strict` (docs/inrt-slim/ROADMAP.md P6.20 起的模板) 给每次运行传 --packaged-short-forms, --layout-inspection, --compile-support,
--jvm-source 与 --packaged-unavailable, 让这些开关要求的项失败时该组合判为失败, 而不只是作为信息输出 (不带时矩阵只核对 smoke_check 总是要求的项);
`--zxing-jar JAR` 传入文档示例的 ZXing 核心 jar (D51).
"""
from __future__ import annotations

import argparse
import json
import os
import shutil
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
SMOKE = HERE / "smoke_check.py"
TEXTS = HERE.parent / "packaged_texts_check.py"
VARIANTS = ("smoke", "minimal")
SERVICES_OFF = ["accessibilityService=false", "notificationListenerService=false"]
COMBOS = {
    "default": [],
    "services-off": SERVICES_OFF,
    "zh-en": ['locales=["zh-Hans","en"]'],
    "dex": ['libs=["Runtime DEX Compilation"]'],
    "minimal": SERVICES_OFF + ['locales=["en"]'],
}
STORAGE_PACKAGE = "org.autojs.autojs6.inrtslim.storage"
PACKAGES = {"smoke": "org.autojs.autojs6.inrtslim.smoke", "minimal": "org.autojs.autojs6.inrtslim.minimal"}
STRICT = ["--packaged-short-forms", "--layout-inspection", "--compile-support", "--jvm-source", "--packaged-unavailable"]


def run(command, log):
    """Runs a tool with UTF-8 output into [log]; returns (exit code, output lines). zh-CN: 以 UTF-8 输出运行工具并写日志."""
    env = {**os.environ, "PYTHONIOENCODING": "utf-8", "PYTHONUTF8": "1"}
    out = subprocess.run(command, capture_output=True, text=True, encoding="utf-8", errors="replace", env=env)
    text = out.stdout + (("\n[stderr]\n" + out.stderr) if out.stderr.strip() else "")
    log.write_text(text, encoding="utf-8")
    return out.returncode, out.stdout.splitlines()


def tally(lines):
    """Item lines of a smoke_check run (the closing summary line excluded). zh-CN: 统计各项 PASS / FAIL 行."""
    items = [line for line in lines if line.startswith(("PASS ", "FAIL ")) and " inrt-slim smoke on " not in line]
    failed = [line.split(":", 1)[0][5:] for line in items if line.startswith("FAIL ")]
    return len(items), failed


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n", 1)[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--work", required=True)
    parser.add_argument("--host-apk", required=True)
    parser.add_argument("--test-apk", required=True)
    parser.add_argument("--template-apk", required=True)
    parser.add_argument("--abi")
    parser.add_argument("--combos", default=",".join(COMBOS))
    parser.add_argument("--no-texts", action="store_true")
    parser.add_argument("--restore", action="store_true")
    parser.add_argument("--package-suffix", default="", help="appended to the package names of both variants")
    parser.add_argument("--strict", action="store_true", help="require the items of the optional smoke_check switches (P6.20)")
    parser.add_argument("--zxing-jar", help="ZXing core jar for the zxing item (D51)")
    args = parser.parse_args()

    work = Path(args.work).resolve()
    out_dir = work / "matrix"
    out_dir.mkdir(parents=True, exist_ok=True)
    combos = [c.strip() for c in args.combos.split(",") if c.strip()]
    unknown = [c for c in combos if c not in COMBOS]
    if unknown:
        parser.error(f"unknown combinations {unknown}; known: {list(COMBOS)}")
    base = [sys.executable, "-I", str(SMOKE), "-s", args.serial, "--work", str(work)] + (["--abi", args.abi] if args.abi else [])
    strict = STRICT if args.strict else []
    strict += ["--zxing-jar", args.zxing_jar] if args.zxing_jar else []
    install = ["--host-apk", args.host_apk, "--test-apk", args.test_apk, "--template-apk", args.template_apk]
    results, failed_any = {}, False
    for combo in combos:
        sets = [arg for item in COMBOS[combo] for variant in VARIANTS for arg in ("--set", f"{variant}.{item}")]
        if args.package_suffix:
            sets += [arg for v in VARIANTS for arg in ("--set", f'{v}.packageName="{PACKAGES[v]}{args.package_suffix}"')]
        code, lines = run(base + install + ["--runtime-dex", "auto"] + strict + sets, out_dir / f"{combo}.log")
        install = []
        count, failed = tally(lines)
        combo_dir = out_dir / combo
        combo_dir.mkdir(exist_ok=True)
        sizes = {}
        for variant in VARIANTS:
            for suffix in (".apk", ".json"):
                source = work / f"{args.serial}-{variant}{suffix}"
                if source.exists():
                    shutil.copy2(source, combo_dir / source.name)
                    if suffix == ".apk":
                        sizes[variant] = source.stat().st_size
                        source.unlink()
        ok = code == 0 and not failed and count > 0
        failed_any |= not ok
        results[combo] = {"exit": code, "items": count, "failed": failed, "bytes": sizes}
        print(f"{'PASS' if ok else 'FAIL'} {combo}: {count - len(failed)} / {count} items"
              + (f", failed: {', '.join(failed)}" if failed else "") + (f" (exit {code})" if code and not failed else "")
              + ", bytes " + ", ".join(f"{v} {b:,}" for v, b in sizes.items()), flush=True)

    if not args.no_texts:
        storage = ["--variants", "minimal", "--keep-app", "--set", 'minimal.launchConfig={"requiresSharedStorage":true}',
                   "--set", f'minimal.packageName="{STORAGE_PACKAGE}"']
        code, lines = run(base + install + storage, out_dir / "storage.log")
        build = next((line for line in lines if line.startswith(("PASS minimal build", "FAIL minimal build"))), "")
        apk = work / f"{args.serial}-minimal.apk"
        size = apk.stat().st_size if apk.exists() else None
        if apk.exists():
            (out_dir / "storage").mkdir(exist_ok=True)
            shutil.move(str(apk), out_dir / "storage" / apk.name)
        texts_dir = out_dir / "texts"
        code, lines = run([sys.executable, "-I", str(TEXTS), "-s", args.serial, "--work", str(texts_dir), "--app", STORAGE_PACKAGE,
                           "--storage-app", STORAGE_PACKAGE, "--shots"], out_dir / "texts.log")
        verdicts = [line for line in lines if line.startswith(("PASS ", "FAIL "))]
        passed = sum(line.startswith("PASS ") for line in verdicts)
        ok = build.startswith("PASS") and code == 0 and verdicts and passed == len(verdicts)
        failed_any |= not ok
        results["texts"] = {"build": build, "storageBytes": size, "exit": code, "verdicts": verdicts}
        print(f"{'PASS' if ok else 'FAIL'} texts: storage build {'ok' if build.startswith('PASS') else 'failed'}"
              + (f" ({size:,} bytes)" if size else "") + f", {passed} / {len(verdicts)} checks", flush=True)
        subprocess.run(["adb", "-s", args.serial, "uninstall", STORAGE_PACKAGE], capture_output=True)

    if args.restore:
        code, lines = run([sys.executable, "-I", str(SMOKE), "restore", "-s", args.serial, "--work", str(work)], out_dir / "restore.log")
        results["restore"] = {"exit": code, "lines": lines[-3:]}
        print(f"{'PASS' if code == 0 else 'FAIL'} restore: " + (lines[-1] if lines else "no output"), flush=True)
        failed_any |= code != 0

    if args.package_suffix:
        for variant in VARIANTS:
            subprocess.run(["adb", "-s", args.serial, "uninstall", PACKAGES[variant] + args.package_suffix], capture_output=True)

    (out_dir / f"matrix-{args.serial}.json").write_text(json.dumps(results, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    sys.exit(1 if failed_any else 0)


if __name__ == "__main__":
    main()
