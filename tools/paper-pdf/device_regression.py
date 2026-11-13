"""Runs the 3-Paper PDF device regression script of the plugin repository on a device (3-Paper PDF roadmap P1.3, P1.4,
P2.7).

Usage: py -3.12 -I tools/paper-pdf/device_regression.py -s SERIAL [--plugin-repo DIR] [--view] [--keep] [--no-perf]
       [--ocr-sample] [--timeout SECONDS]

1. The host (with the pdf module, versionCode >= 6641) and 3-Paper PDF must already be installed, enabled and allowed
   to read and write shared storage (the script reads and writes /sdcard/Documents/3-Paper PDF/); the tool reports
   their versions and the storage state but installs nothing and answers no dialog.
2. samples/fixtures/*.pdf go to /sdcard/Documents/3-Paper PDF/fixtures/ and scripts/device-regression.js to
   /sdcard/Documents/3-Paper PDF/runner/; --view, --keep and --no-perf set VIEW = true, KEEP = true and PERF = false
   in the pushed copy. The host is brought to the foreground (force-stop, then its launcher activity), the script is
   run through RunIntentActivity and its result file regression/result.txt is polled until "AJ6PDF DONE" or the
   timeout (default 1200 s); every result line is printed without the "AJ6PDF " prefix.
3. --ocr-sample also runs samples/pdf-ocr-manual.js through a small wrapper that passes it an output file and prints
   the summary: image size, line and block counts, how many of the 7 words of scanned.pdf both ways found, and the
   times (never the recognized text). It passes when pdf.text delivers OCR text finding at least as many words as the
   manual path less one (how well the engine reads the page is the OCR plugin's business). Without an OCR plugin it
   passes when the manual path fails in the ocr module and pdf.text answers OCR_UNAVAILABLE.
4. The pushed fixtures, scripts and outputs are removed afterwards (the result file too) unless --keep is given;
   /sdcard/Documents/3-Paper PDF/ itself is removed only when it is empty and did not exist before.
The exit code is 1 when a check failed or the run did not finish.

zh-CN: 在设备上运行插件仓库的 3-Paper PDF 真机回归脚本 (3-Paper PDF 路线图 P1.3, P1.4, P2.7). 1. 宿主 (带 pdf 模块, versionCode >= 6641) 与
3-Paper PDF 须已安装, 启用并有共享存储读写权限 (脚本读写 /sdcard/Documents/3-Paper PDF/); 本工具报告它们的版本与存储权限状态, 不安装任何东西, 也不应答
任何对话框. 2. samples/fixtures/*.pdf 推到 /sdcard/Documents/3-Paper PDF/fixtures/, scripts/device-regression.js 推到
/sdcard/Documents/3-Paper PDF/runner/; --view, --keep 与 --no-perf 在推送的副本中设 VIEW = true, KEEP = true 与 PERF = false. 先把宿主切到前台
(force-stop 后启动其启动器活动), 再经 RunIntentActivity 运行脚本, 轮询其结果文件 regression/result.txt 直到出现 "AJ6PDF DONE" 或超时 (默认
1200 秒); 每行结果去掉 "AJ6PDF " 前缀后输出. 3. --ocr-sample 另经一个小包装脚本运行 samples/pdf-ocr-manual.js, 传给它输出文件并输出摘要: 图像尺寸,
行数与文字块数, 两种做法各找到 scanned.pdf 的 7 个词中的几个, 以及耗时 (从不输出识别出的文字). pdf.text 交出 OCR 文字且找到的词不少于手动做法减一时通过
(引擎识别得好不好归 OCR 插件). 没有 OCR 插件时, 手动做法在 ocr 模块中失败且 pdf.text 答 OCR_UNAVAILABLE 即通过. 4. 结束后删除推送的
样例, 脚本与产物 (含结果文件), 给出 --keep 时保留; /sdcard/Documents/3-Paper PDF/ 本身只在为空且原先不存在时删除. 有检查失败或运行未结束时退出码为 1.
"""
import argparse
import json
import re
import shlex
import subprocess
import sys
import time
from pathlib import Path

HOST = "org.autojs.autojs6"
RUN_ACTIVITY = f"{HOST}/org.autojs.autojs.external.open.RunIntentActivity"
PLUGIN = "io.github.supermonster003.autojs6.plugin.three.paper.pdf"
BASE = "/sdcard/Documents/3-Paper PDF"
FIXTURES = f"{BASE}/fixtures"
RUNNER = f"{BASE}/runner"
OUTPUT = f"{BASE}/regression"
RESULT = f"{OUTPUT}/result.txt"
OCR_SUMMARY = f"{RUNNER}/ocr-summary.json"
OCR_WORDS = ("SCANNED", "PAGE", "PAPER", "PDF", "HELLO", "WORLD", "2026")
DEFAULT_PLUGIN_REPO = Path(__file__).resolve().parents[3] / "AutoJs6-Plugin-Three-Paper-PDF"


def adb(serial, *args, check=True, timeout=300):
    result = subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8",
                            errors="replace", timeout=timeout)
    if check and result.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args[:3])} failed: {(result.stderr or result.stdout).strip()[:300]}")
    return result.stdout.strip()


def shell(serial, command, check=False, timeout=120):
    return adb(serial, "shell", command, check=check, timeout=timeout)


def quote(path):
    return shlex.quote(path)


def version(serial, package):
    match = re.search(r"versionCode=(\d+)", shell(serial, f"dumpsys package {package}"))
    return int(match.group(1)) if match else None


def exists(serial, path):
    return shell(serial, f"[ -e {quote(path)} ] && echo yes || echo no") == "yes"


def storage_state(serial, sdk):
    if sdk >= 30:
        return "MANAGE_EXTERNAL_STORAGE " + (shell(serial, f"appops get {HOST} MANAGE_EXTERNAL_STORAGE").split(":")[-1].strip() or "?")
    granted = "granted=true" in shell(serial, f"dumpsys package {HOST} | grep 'WRITE_EXTERNAL_STORAGE: granted'")
    return "WRITE_EXTERNAL_STORAGE " + ("granted" if granted else "not granted")


def push_text(serial, local_text, remote, scratch):
    scratch.write_text(local_text, encoding="utf-8", newline="\n")
    adb(serial, "push", str(scratch), remote)


def front(serial):
    shell(serial, f"am force-stop {HOST}")
    # A debug host also has the LeakCanary launcher activity. zh-CN: debug 宿主还有 LeakCanary 的启动器活动.
    found = shell(serial, f"cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER {HOST}")
    activity = next((line.strip() for line in found.splitlines() if line.strip().startswith(HOST + "/") and "leakcanary" not in line), None)
    if activity is None:
        raise RuntimeError("the launcher activity of the host was not found")
    shell(serial, f"am start -f 0x10008000 -n {activity}")
    time.sleep(4)


def run_script(serial, path):
    out = shell(serial, f"am start -n {RUN_ACTIVITY} -e path {quote(path)}")
    if "Error" in out:
        raise RuntimeError(out[:300])


def poll_results(serial, timeout):
    printed, deadline = 0, time.time() + timeout
    while time.time() < deadline:
        lines = [line for line in shell(serial, f"cat {quote(RESULT)} 2>/dev/null").splitlines() if line.startswith("AJ6PDF ")]
        for line in lines[printed:]:
            print(line[len("AJ6PDF "):], flush=True)
        printed = max(printed, len(lines))
        if lines and lines[-1].startswith("AJ6PDF DONE"):
            return lines
        time.sleep(3)
    return None


def console_errors(serial):
    lines = shell(serial, "logcat -d -v raw -s GlobalConsole:E", timeout=60).splitlines()
    return [re.sub(r"^\d\d:\d\d:\d\d\.\d{3}/[A-Z]: ", "", line)[:200] for line in lines if line.strip()][-8:]


def regression(serial, repo, args, scratch_dir):
    source = (repo / "scripts" / "device-regression.js").read_text(encoding="utf-8")
    for name, value in (("VIEW", args.view), ("KEEP", args.keep), ("PERF", not args.no_perf)):
        source, count = re.subn(rf"^const {name} = (true|false);", f"const {name} = {'true' if value else 'false'};", source, count=1, flags=re.M)
        if count != 1:
            raise RuntimeError(f"const {name} not found in device-regression.js")
    push_text(serial, source, f"{RUNNER}/device-regression.js", scratch_dir / "device-regression.js")
    shell(serial, f"rm -rf {quote(OUTPUT)}")
    adb(serial, "logcat", "-c", check=False)
    front(serial)
    run_script(serial, f"{RUNNER}/device-regression.js")
    lines = poll_results(serial, args.timeout)
    if lines is None:
        print(f"FAIL run did not finish within {args.timeout} s")
        for line in console_errors(serial):
            print(f"INFO console {line}")
        return False
    done = re.search(r"fail=(\d+)", lines[-1])
    return bool(done) and done.group(1) == "0"


def ocr_sample(serial, repo, args, scratch_dir):
    sample = (repo / "samples" / "pdf-ocr-manual.js").read_text(encoding="utf-8")
    push_text(serial, sample, f"{RUNNER}/pdf-ocr-manual.js", scratch_dir / "pdf-ocr-manual.js")
    wrapper = ("engines.execScriptFile(" + json.dumps(f"{RUNNER}/pdf-ocr-manual.js") +
               ", { arguments: { output: " + json.dumps(OCR_SUMMARY) + " } });\n")
    push_text(serial, wrapper, f"{RUNNER}/run-ocr-sample.js", scratch_dir / "run-ocr-sample.js")
    shell(serial, f"rm -f {quote(OCR_SUMMARY)}")
    front(serial)
    run_script(serial, f"{RUNNER}/run-ocr-sample.js")
    deadline = time.time() + min(args.timeout, 600)
    while time.time() < deadline and not exists(serial, OCR_SUMMARY):
        time.sleep(3)
    time.sleep(1)
    text = shell(serial, f"cat {quote(OCR_SUMMARY)} 2>/dev/null")
    if not text:
        print("FAIL ocr.sample no summary within the timeout")
        return False
    summary = json.loads(text)

    def words(value):
        found = str(value or "").upper()
        return sum(1 for word in OCR_WORDS if word in found)

    manual, auto = summary.get("manual") or {}, summary.get("auto") or {}
    if "code" in auto:
        # Without an OCR plugin the manual path fails in the ocr module and pdf.text must answer OCR_UNAVAILABLE.
        # zh-CN: 没有 OCR 插件时手动做法在 ocr 模块中失败, pdf.text 必须答 OCR_UNAVAILABLE.
        ok = auto.get("code") == "OCR_UNAVAILABLE" and "code" in manual
        print(f"{'PASS' if ok else 'FAIL'} ocr.sample pdf.text code={auto.get('code')}; "
              f"manual code={manual.get('code')} message={str(manual.get('message'))[:120]}")
        return ok
    manual_words, auto_words = words("\n".join(manual.get("lines", []))), words(auto.get("text"))
    # How well the engine reads the page is the OCR plugin's business: pdf.text must deliver OCR text that finds at least
    # as many words as the manual path on its own 300 dpi render (one word of slack), and both must find something.
    # zh-CN: 引擎识别得好不好归 OCR 插件: pdf.text 须交出 OCR 文字, 找到的词不少于手动做法在其 300 dpi 渲染上找到的 (允许差一个), 两者都要有结果.
    ok = (auto.get("sources") == ["ocr"] and bool(manual.get("lines")) and bool(str(auto.get("text") or "").strip())
          and auto_words >= manual_words - 1)
    note = "" if manual_words >= 6 else " (the OCR engine reads this page poorly)"
    print(f"{'PASS' if ok else 'FAIL'} ocr.sample manual size={manual.get('size')} lines={len(manual.get('lines', []))} "
          f"blocks={manual.get('blocks')} words={manual_words}/{len(OCR_WORDS)} {manual.get('ms')}ms; "
          f"pdf.text ocr sources={','.join(auto.get('sources', []))} words={auto_words}/{len(OCR_WORDS)} {auto.get('ms')}ms{note}")
    return ok


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--plugin-repo", type=Path, default=DEFAULT_PLUGIN_REPO)
    parser.add_argument("--view", action="store_true", help="also check pdf.view (opens the viewer window)")
    parser.add_argument("--keep", action="store_true", help="keep the pushed files and every output")
    parser.add_argument("--no-perf", action="store_true", help="skip the P2.7 baseline")
    parser.add_argument("--ocr-sample", action="store_true", help="also run samples/pdf-ocr-manual.js")
    parser.add_argument("--timeout", type=int, default=1200)
    args = parser.parse_args()
    serial, repo = args.serial, args.plugin_repo.resolve()
    # One scratch directory per device, so runs on several devices at once do not share files.
    # zh-CN: 每台设备一个暂存目录, 多台设备同时运行时不共用文件.
    scratch_dir = repo / "build" / "device-regression" / re.sub(r"[^A-Za-z0-9._-]", "_", serial)
    scratch_dir.mkdir(parents=True, exist_ok=True)

    sdk = int(shell(serial, "getprop ro.build.version.sdk") or 0)
    host, plugin = version(serial, HOST), version(serial, PLUGIN)
    print(f"INFO device={shell(serial, 'getprop ro.product.model')} sdk={sdk} host={host} plugin={plugin} storage={storage_state(serial, sdk)}")
    if host is None or plugin is None:
        print("FAIL host or plugin not installed")
        return 1
    base_existed = exists(serial, BASE)
    shell(serial, f"rm -rf {quote(FIXTURES)} {quote(RUNNER)}; mkdir -p {quote(FIXTURES)} {quote(RUNNER)}")
    for fixture in sorted((repo / "samples" / "fixtures").glob("*.pdf")):
        adb(serial, "push", str(fixture), f"{FIXTURES}/{fixture.name}")
    ok = True
    try:
        ok = regression(serial, repo, args, scratch_dir)
        if args.ocr_sample:
            ok = ocr_sample(serial, repo, args, scratch_dir) and ok
    finally:
        if not args.keep:
            shell(serial, f"rm -rf {quote(FIXTURES)} {quote(RUNNER)} {quote(OUTPUT)}")
            if not base_existed:
                shell(serial, f"rmdir {quote(BASE)} 2>/dev/null")
        for leftover in scratch_dir.glob("*.js"):
            leftover.unlink()
        scratch_dir.rmdir()
    print("PASS run" if ok else "FAIL run")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
