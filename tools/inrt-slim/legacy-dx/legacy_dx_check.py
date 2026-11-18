"""inrt-slim P2.1: legacy dx 1.7.0 against D8 for the classes Rhino generates at runtime, on devices.

Compiles LegacyDxHarness.java (javac + d8 of the SDK), pushes it with a host APK (used only as the class path of
app_process, never installed) and cases.js to /data/local/tmp, then runs one process per mode, alternating dx and d8,
so every run measures the first conversion of a process. Prints one summary block per device; --json keeps the parsed
lines. Nothing is installed and the device directory is removed at the end (unless --keep).

zh-CN: inrt-slim P2.1: 在设备上对比旧版 dx 1.7.0 与 D8 转换 Rhino 运行时生成的类. 编译 LegacyDxHarness.java (SDK 的 javac + d8),
与宿主 APK (只作 app_process 的类路径, 不安装) 及 cases.js 一起推到 /data/local/tmp, 每种模式一个进程, dx 与 d8 交替运行, 所以
每次都测得进程内的首次转换. 每台设备输出一段摘要; --json 保存解析后的行. 不安装任何包, 结束时删除设备上的目录 (除非 --keep).

Usage: py -3.12 -I tools/inrt-slim/legacy-dx/legacy_dx_check.py -s BH900ASK9E -s QV710AF65F --taskset QV710AF65F=f0 --json out.json
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import statistics
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
REPO = HERE.parents[2]
REMOTE = "/data/local/tmp/inrt-slim-dx"
MAIN = "org.autojs.inrtslim.LegacyDxHarness"
PREFIX = "LDX|"


def run(cmd: list[str], timeout: int = 900, check: bool = True, env: dict | None = None) -> subprocess.CompletedProcess:
    result = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=timeout, env=env)
    if check and result.returncode != 0:
        raise RuntimeError(f"{cmd[0]} failed ({result.returncode}): {(result.stderr or result.stdout)[-1500:]}")
    return result


def sdk_dir() -> Path:
    for key in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        if os.environ.get(key):
            return Path(os.environ[key])
    raise SystemExit("ANDROID_HOME is not set")


def newest(dirs, has: str) -> Path:
    def key(p: Path):
        return [int(x) if x.isdigit() else 0 for x in re.split(r"[.-]", p.name.replace("android-", ""))]
    found = sorted((d for d in dirs if (d / has).exists()), key=key)
    if not found:
        raise SystemExit(f"no directory with {has}")
    return found[-1]


def build_harness(jdk: Path, out_dir: Path) -> Path:
    sdk = sdk_dir()
    platform = newest((sdk / "platforms").iterdir(), "android.jar")
    tools = newest((sdk / "build-tools").iterdir(), "d8.bat" if os.name == "nt" else "d8")
    android_jar = platform / "android.jar"
    rhino = REPO / "libs" / "org-mozilla-rhino-2_0_0-SNAPSHOT.jar"
    classes = out_dir / "classes"
    classes.mkdir(parents=True, exist_ok=True)
    javac = jdk / "bin" / ("javac.exe" if os.name == "nt" else "javac")
    run([str(javac), "-encoding", "UTF-8", "-source", "8", "-target", "8", "-Xlint:-options", "-bootclasspath", str(android_jar),
         "-cp", str(rhino), "-d", str(classes), str(HERE / "LegacyDxHarness.java")])
    class_jar = out_dir / "harness-classes.jar"
    with zipfile.ZipFile(class_jar, "w") as zf:
        for f in sorted(classes.rglob("*.class")):
            zf.write(f, f.relative_to(classes).as_posix())
    dex_jar = out_dir / "harness.jar"
    env = dict(os.environ, JAVA_HOME=str(jdk), PATH=str(jdk / "bin") + os.pathsep + os.environ.get("PATH", ""))
    run([str(tools / ("d8.bat" if os.name == "nt" else "d8")), "--release", "--min-api", "26", "--lib", str(android_jar),
         "--classpath", str(rhino), "--output", str(dex_jar), str(class_jar)], env=env)
    return dex_jar


def adb(serial: str, *args: str, timeout: int = 900, check: bool = True) -> subprocess.CompletedProcess:
    return run(["adb", "-s", serial, *args], timeout=timeout, check=check)


def md5(path: Path) -> str:
    h = hashlib.md5()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def parse(stdout: str) -> dict:
    data = {"env": {}, "conversions": [], "failures": [], "cases": [], "end": None}
    for line in stdout.splitlines():
        if not line.startswith(PREFIX):
            continue
        parts = line[len(PREFIX):].split("|")
        kind = parts[0]
        if kind == "ENV":
            data["env"] = dict(p.split("=", 1) for p in parts[1:] if "=" in p)
        elif kind == "CONVERT":
            row = {"index": int(parts[1]), "case": parts[2], "class": parts[3]}
            row.update(dict(p.split("=", 1) for p in parts[4:]))
            row["convertMs"] = float(row["convertMs"])
            row["loadMs"] = float(row["loadMs"])
            data["conversions"].append(row)
        elif kind == "CONVERT_FAIL":
            data["failures"].append({"index": int(parts[1]), "case": parts[2], "class": parts[3], "error": "|".join(parts[4:])})
        elif kind == "CASE":
            data["cases"].append({"case": parts[1], "result": parts[2], "conversions": parts[3].split("=")[1], "detail": "|".join(parts[4:])})
        elif kind == "CONTROL":
            data.setdefault("controls", []).append({"control": parts[1], "result": parts[2], "detail": "|".join(parts[3:])})
        elif kind == "END":
            data["end"] = float(parts[2])
    return data


def run_mode(serial: str, mode: str, taskset: str | None) -> dict:
    pin = f"taskset {taskset} " if taskset else ""
    shell = (f"cd {REMOTE} && rm -rf work && mkdir work && CLASSPATH={REMOTE}/host.apk:{REMOTE}/harness.jar "
             f"{pin}app_process /system/bin {MAIN} {mode} {REMOTE}/work {REMOTE}/cases.js")
    result = adb(serial, "shell", shell, timeout=1200, check=False)
    data = parse(result.stdout)
    data["mode"] = mode
    data["exit"] = result.returncode
    if data["end"] is None:
        tail = [l for l in (result.stdout + "\n" + result.stderr).splitlines() if l.strip() and not l.startswith(PREFIX)][-12:]
        data["tail"] = tail
    return data


def check_device(serial: str, apk: Path, harness: Path, rounds: int, taskset: str | None, keep: bool) -> dict:
    sdk = adb(serial, "shell", "getprop ro.build.version.sdk").stdout.strip()
    model = adb(serial, "shell", "getprop ro.product.model").stdout.strip()
    adb(serial, "shell", f"mkdir -p {REMOTE}")
    remote_md5 = adb(serial, "shell", f"md5sum {REMOTE}/host.apk 2>/dev/null", check=False).stdout.split(" ")[0].strip()
    if remote_md5 != md5(apk):
        adb(serial, "push", str(apk), f"{REMOTE}/host.apk", timeout=1200)
    adb(serial, "push", str(harness), f"{REMOTE}/harness.jar")
    adb(serial, "push", str(HERE / "cases.js"), f"{REMOTE}/cases.js")
    runs = [run_mode(serial, "warmup", taskset)]
    for r in range(rounds):
        for mode in (("dx", "d8") if r % 2 == 0 else ("d8", "dx")):
            runs.append(run_mode(serial, mode, taskset))
    if not keep:
        adb(serial, "shell", f"rm -rf {REMOTE}", check=False)
    return {"serial": serial, "sdk": sdk, "model": model, "taskset": taskset, "runs": runs}


def summarize(device: dict) -> tuple[list[str], bool]:
    lines = [f"== {device['serial']} {device['model']} API {device['sdk']}" + (f" (taskset {device['taskset']})" if device["taskset"] else "")]
    ok = True
    warm = device["runs"][0]
    if warm["end"] is None:
        lines.append("  warmup FAILED: " + " / ".join(warm.get("tail", [])))
        return lines, False
    env = warm["env"]
    lines.append(f"  env: release {env.get('release')}, abi {env.get('abi')}, page {env.get('page')}, vm {env.get('vm')}")
    shas: dict[str, set] = {}
    for mode in ("dx", "d8"):
        runs = [r for r in device["runs"] if r["mode"] == mode]
        firsts, later, loads, cases_ok, case_total = [], [], [], 0, 0
        versions, dex = set(), set()
        failed: dict[str, str] = {}
        for r in runs:
            if r["end"] is None:
                ok = False
                failed["(process)"] = " / ".join(r.get("tail", []))
                continue
            conv = sorted(r["conversions"], key=lambda c: c["index"])
            if conv:
                firsts.append(conv[0]["convertMs"])
                later.extend(c["convertMs"] for c in conv[1:])
                loads.extend(c["loadMs"] for c in conv)
            versions.update(c["class"] for c in conv)
            dex.update(c["dex"] for c in conv)
            shas.setdefault(mode, set()).add(tuple((c["case"], c["sha"]) for c in conv))
            for c in r.get("controls", []):
                if c["result"] != "PASS":
                    ok = False
                    failed["control " + c["control"]] = c["detail"]
            if mode == "dx" and not r.get("controls"):
                ok = False
                failed["control"] = "no control line"
            for c in r["cases"]:
                case_total += 1
                if c["result"] == "PASS":
                    cases_ok += 1
                else:
                    ok = False
                    failed[c["case"]] = c["detail"]
        med = lambda xs: f"{statistics.median(xs):.1f}" if xs else "-"
        controls = sum(1 for r in runs for c in r.get("controls", []) if c["result"] == "PASS")
        lines.append(f"  {mode}: cases {cases_ok}/{case_total} pass over {len(runs)} runs; class {sorted(versions)}, dex {sorted(dex)}"
                     + (f"; control (dx refuses version 52) {controls}/{len(runs)}" if mode == "dx" else ""))
        lines.append(f"      first conversion ms {[round(x) for x in firsts]} (median {med(firsts)}); later median {med(later)}, "
                     f"max {max(later) if later else '-'}; load median {med(loads)}")
        for name, detail in failed.items():
            lines.append(f"      FAIL {name}: {detail[:400]}")
    same = len(shas.get("dx", set()) | shas.get("d8", set())) == 1
    lines.append(f"  same input in every run: {'yes' if same else 'NO'}")
    ok = ok and same
    return lines, ok


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("-s", "--serial", action="append", required=True)
    parser.add_argument("--apk", type=Path, help="host APK used as class path (default: newest app debug universal APK)")
    parser.add_argument("--rounds", type=int, default=3, help="runs per mode (default 3)")
    parser.add_argument("--taskset", action="append", default=[], help="SERIAL=MASK, e.g. QV710AF65F=f0")
    parser.add_argument("--jdk", type=Path, default=Path(os.environ.get("JAVA_HOME", "E:/.java/jdk-21.0.1")))
    parser.add_argument("--json", type=Path)
    parser.add_argument("--keep", action="store_true", help="keep the device directory")
    args = parser.parse_args()

    apk = args.apk
    if apk is None:
        candidates = sorted((REPO / "app/build/outputs/apk/app/debug").glob("*-universal.apk"), key=lambda p: p.stat().st_mtime)
        if not candidates:
            raise SystemExit("no app debug universal APK; pass --apk")
        apk = candidates[-1]
    masks = dict(item.split("=", 1) for item in args.taskset)
    with tempfile.TemporaryDirectory(prefix="inrt-slim-dx-") as tmp:
        harness = build_harness(args.jdk, Path(tmp))
        print(f"host APK {apk} ({apk.stat().st_size} bytes, md5 {md5(apk)}); harness {harness.stat().st_size} bytes")
        devices, all_ok = [], True
        for serial in args.serial:
            device = check_device(serial, apk, harness, args.rounds, masks.get(serial), args.keep)
            devices.append(device)
            lines, ok = summarize(device)
            all_ok = all_ok and ok
            print("\n".join(lines), flush=True)
    if args.json:
        args.json.write_text(json.dumps({"apk": str(apk), "apkMd5": md5(apk), "devices": devices}, ensure_ascii=True, indent=1), encoding="utf-8")
    print("ALL PASS" if all_ok else "FAILURES")
    return 0 if all_ok else 1


if __name__ == "__main__":
    sys.exit(main())
