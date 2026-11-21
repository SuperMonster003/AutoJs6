"""Checks the argument file channel of the Node.js and Bun runtimes for pdf calls on a device (3-Paper PDF Q320 (c), card
paper-rt-bigargs).

Usage: py -3.12 -I tools/paper-pdf/device_bigargs_check.py -s SERIAL [--runtimes rhino,node-cjs,node-esm,node-worker,bun]
       [--expect channel|inline] [--timeout SECONDS]

1. The host, 3-Paper PDF 1.1.0, Node.js Runtime and Bun Runtime (API 33 or later) must already be installed and enabled,
   and the host allowed to read and write shared storage. The tool installs nothing and answers no dialog; a runtime
   that is not installed is reported SKIP.
2. Every runtime runs the same code in /sdcard/Download/aj6-paper-bigargs/: a small outline (inline), 10,000 outline
   items of about 76 characters written by the runtime itself (about 750 KB of arguments, 1.5 MB as a Binder parcel)
   and read back (truncated, as in Rhino), the truncated outline written back (about 379 KB), a 2 MB fromText, a
   fromText above the 16,842,752-byte limit of the channel (Node.js and Bun: rejected before sending, naming the limit)
   and an OCR text call above 32 KiB without the OCR grant (Node.js: capability ocr not declared, Bun: ocr.control not
   granted), so the channel does not loosen the grant checks.
3. --expect channel (default) is a host and runtimes with the channel; --expect inline is a combination where one side
   lacks it (an older host or an older runtime): Node.js and Bun then refuse the large calls at their old bridge limits,
   and every run must still finish (no crash, no hang). Rhino is the reference in both modes.
4. Rhino runs the code as an AutoJs6 script, node-cjs as a Node project (main.cjs), node-esm as a Node project (main.mjs),
   node-worker inside a Worker of main.cjs, bun through host.pdf in a project with bun.timeoutMs 600000 (the 60 s
   default is too short for these calls on a slow emulator) with the pdf.control grant on and ocr.control off for the
   run (set by a host script and put back afterwards). The outline lengths read back must be the same everywhere.
5. Debug builds of the runtimes only (run-as): before the runs a session directory of a gone process is planted in each
   runtime's cache; afterwards no argument file may be left and the planted directories must be gone.
Output: one line per check (PASS / FAIL / SKIP / INFO, runtime, label, key numbers); argument contents are never
printed. The exit code is 1 when a check failed.

zh-CN: 在设备上检查 Node.js 与 Bun 运行时 pdf 调用的参数文件通道 (3-Paper PDF Q320 (c), 卡片 paper-rt-bigargs). 1. 宿主, 3-Paper PDF 1.1.0,
Node.js Runtime 与 Bun Runtime (API 33 或以上) 须已安装并启用, 宿主有共享存储读写权限; 本工具不安装任何东西, 不应答对话框, 未安装的运行时报 SKIP.
2. 每个运行时在 /sdcard/Download/aj6-paper-bigargs/ 运行同一段代码: 小目录 (内联), 由运行时自己写入 10,000 个约 76 个字符的目录项 (参数约
750 KB, 作为 Binder parcel 约 1.5 MB) 并读回 (与 Rhino 一样被截断), 把截断的目录写回 (约 379 KB), 2 MB 的 fromText, 超过通道上限 16,842,752
字节的 fromText (Node.js 与 Bun 在发送前拒绝并写明上限), 以及没有 OCR 授权时超过 32 KiB 的 OCR text 调用 (Node.js: 未声明 ocr 能力, Bun: 未授予
ocr.control), 用来确认通道不放宽许可. 3. --expect channel (默认) 对应宿主与运行时都有通道; --expect inline 对应一方没有 (旧宿主或旧运行时):
Node.js 与 Bun 按原来的桥上限拒绝大调用, 每次运行仍须正常结束 (不崩溃, 不卡住). 两种模式都以 Rhino 为参照. 4. Rhino 作为 AutoJs6 脚本运行,
node-cjs 与 node-esm 作为 Node 项目 (main.cjs / main.mjs), node-worker 在 main.cjs 的 Worker 中运行, bun 在 bun.timeoutMs 为 600000 的项目里经 host.pdf 运行 (默认的 60 秒在慢模拟器上不够), 运行期间由宿主脚本
打开 pdf.control 并关闭 ocr.control, 结束后恢复. 读回的目录长度在各处必须相同. 5. 仅运行时的 debug 包 (run-as): 运行前在各运行时的缓存里放一个
已不存在的进程留下的会话目录, 运行后不得留下参数文件, 放入的目录须已被清掉. 输出: 每项检查一行 (PASS / FAIL / SKIP / INFO, 运行时, 名称与
关键数值), 从不打印参数内容; 有检查失败时退出码为 1.
"""
import argparse
import json
import re
import subprocess
import sys
import tempfile
import threading
import time
import uuid
from pathlib import Path

HOST = "org.autojs.autojs6"
PLUGIN = "io.github.supermonster003.autojs6.plugin.three.paper.pdf"
NODE = "io.github.supermonster003.autojs6.plugin.nodejs"
BUN = "io.github.supermonster003.autojs6.plugin.bun.runtime"
RUN_ACTIVITY = "org.autojs.autojs.external.open.RunIntentActivity"
DEVICE_DIR = "/sdcard/Download/aj6-paper-bigargs"
RUNTIMES = ("rhino", "node-cjs", "node-esm", "node-worker", "bun")
PREFIX = re.compile(r"^\d\d:\d\d:\d\d\.\d{3}/[A-Z]: ")
MARK = "AJ6BIGARGS "
# The channel's limit of pdf.start arguments: PdfContract.MAX_PAYLOAD_BYTES + MAX_OPTIONS_BYTES.
CAP = 16 * 1024 * 1024 + 64 * 1024
STALE_PID = "999999999"

# The checks; AJ6_DIR, AJ6_RUNTIME and AJ6_EXPECT are replaced before the push. Plain JavaScript for Rhino, a Node module
# (CJS or ESM), a Worker (eval) and a Bun module; `await` also takes the plain values of Rhino's synchronous methods.
# zh-CN: 检查代码; 推送前替换 AJ6_DIR, AJ6_RUNTIME 与 AJ6_EXPECT. Rhino, Node 模块 (CJS 或 ESM), Worker (eval) 与 Bun 模块都可原样运行.
CHECKS_JS = r"""
async function bigArgs(pdf, log) {
  const DIR = AJ6_DIR, RUNTIME = AJ6_RUNTIME, EXPECT = AJ6_EXPECT, CAP = AJ6_CAP;
  const bridged = RUNTIME !== 'rhino';
  const LIMIT = /RESOURCE_LIMIT|PAYLOAD_TOO_LARGE|TransactionTooLarge|too large|exceed|limit/i;
  const describe = e => (e && e.code ? e.code + ' ' : '') + String(e && e.message !== undefined ? e.message : e);
  const check = async (label, body) => {
    const start = Date.now();
    try {
      const detail = await body();
      log('AJ6BIGARGS PASS ' + label + ' ' + detail + ' ' + (Date.now() - start) + 'ms');
    } catch (e) {
      log('AJ6BIGARGS FAIL ' + label + ' ' + describe(e).slice(0, 200));
    }
  };
  // A large call: written with the channel; refused at the old bridge limit without it (Rhino always writes).
  const large = async (label, bytes, body) => check(label, async () => {
    if (!bridged || EXPECT === 'channel') return 'args=' + bytes + ' ' + await body();
    // Without the channel the old behavior stays: the call fails with the error it had before (the bridge limit, or
    // the Binder transaction for the largest one), and the run goes on.
    try {
      await body();
    } catch (e) {
      return 'args=' + bytes + ' refused without the channel: ' + (e && e.code || 'error') + (LIMIT.test(describe(e)) ? ' (limit)' : '');
    }
    throw new Error('written although one side has no channel');
  });
  const source = (await pdf.fromText('Argument file channel', DIR + '/source-' + RUNTIME + '.pdf')).path;
  await check('small', async () => {
    const out = await pdf.setOutline(source, DIR + '/small-' + RUNTIME + '.pdf', [{ title: 'One', page: 1, children: [] }, { title: 'Two', page: 1, children: [] }]);
    const back = await pdf.outline(out.path);
    if (back.length !== 2 || back.truncated !== false) throw new Error('length=' + back.length + ' truncated=' + back.truncated);
    return 'length=2 truncated=false';
  });
  const items = [];
  const pad = new Array(31).join('x');
  for (let i = 0; i < 10000; i++) items.push({ title: 'Section ' + ('0000' + i).slice(-5) + ' ' + pad, page: 1, children: [] });
  let read = null;
  await large('write10k', JSON.stringify(items).length, async () => {
    const out = await pdf.setOutline(source, DIR + '/big-' + RUNTIME + '.pdf', items);
    read = await pdf.outline(out.path);
    if (read.truncated !== true || read.length < 1000 || read.length >= 10000) throw new Error('length=' + read.length + ' truncated=' + read.truncated);
    if (String(read[0].title).indexOf('Section 00000') !== 0) throw new Error('first title differs');
    return 'length=' + read.length + ' truncated=true';
  });
  const back = read || items.slice(0, 4210);
  await large('writeBack', JSON.stringify(back).length, async () => {
    const out = await pdf.setOutline(source, DIR + '/back-' + RUNTIME + '.pdf', back);
    const again = await pdf.outline(out.path);
    if (again.length !== back.length || again.truncated !== false) throw new Error('length=' + again.length + ' of ' + back.length + ' truncated=' + again.truncated);
    if (String(again[again.length - 1].title) !== String(back[back.length - 1].title)) throw new Error('last title differs');
    return 'written=' + again.length + ' truncated=false';
  });
  const text = new Array(52001).join('Line of text for the argument file channel.\n');
  await large('fromText2M', text.length, async () => {
    const out = await pdf.fromText(text, DIR + '/text-' + RUNTIME + '.pdf');
    if (!(out.pageCount > 1)) throw new Error('pageCount=' + out.pageCount);
    return 'pages=' + out.pageCount;
  });
  if (bridged) {
    await check('overCap', async () => {
      const huge = 'y'.repeat(CAP + 1);
      try {
        await pdf.fromText(huge, DIR + '/huge-' + RUNTIME + '.pdf');
      } catch (e) {
        const message = describe(e);
        if (EXPECT === 'inline') return 'refused without the channel: ' + (e && e.code || 'error');
        if (!LIMIT.test(message)) throw e;
        if (message.indexOf(String(CAP)) < 0) throw new Error('the message does not name ' + CAP + ': ' + message.slice(0, 160));
        return 'refused: ' + (e && e.code || 'error') + ' names ' + CAP;
      }
      throw new Error('a text above the limit was accepted');
    });
    await check('ocrGrant', async () => {
      const pages = '1' + new Array(20001).join(',1');
      try {
        await pdf.text(source, { ocr: true, pages: pages });
      } catch (e) {
        const code = String(e && e.code || '');
        const missing = e && e.missingCapabilities ? ' missing=' + JSON.stringify(e.missingCapabilities) : '';
        if (/NOT_DECLARED|NOT_GRANTED/.test(code)) return 'refused: ' + code + missing + ' args>' + pages.length;
        if (EXPECT === 'inline') return 'refused without the channel: ' + (code || 'error');
        throw e;
      }
      throw new Error('an OCR text call ran without the OCR grant');
    });
  }
  log('AJ6BIGARGS DONE');
}
"""

RHINO_MAIN = "bigArgs(pdf, line => console.log(line)).catch(e => console.error('Error: ' + (e && e.message || e)));\n"
NODE_CJS = "\"nodejs\";\nconst pdf = require('pdf');\n"
NODE_CJS_TAIL = "bigArgs(pdf, line => console.log(line)).catch(e => console.error('Error: ' + (e && e.stack || e)));\n"
NODE_ESM = "\"nodejs\";\nimport pdf from 'autojs6:pdf';\n"
NODE_ESM_TAIL = "await bigArgs(pdf, line => console.log(line)).catch(e => console.error('Error: ' + (e && e.stack || e)));\n"
WORKER_BODY = """const { parentPort } = require('node:worker_threads');
const pdf = require('pdf');
bigArgs(pdf, line => parentPort.postMessage(line)).catch(e => parentPort.postMessage('Error: ' + (e && e.stack || e)));
"""
WORKER_MAIN = """"nodejs";
const { Worker } = require("node:worker_threads");
const worker = new Worker(AJ6_SOURCE, { eval: true });
worker.on("message", line => console.log(String(line)));
worker.on("error", error => { console.error("Error: " + (error && error.stack || error)); process.exitCode = 1; });
"""
BUN_MAIN = """"bun";
const sdk = process.env.AUTOJS6_HOST_CLIENT_MODULE;
if (!sdk) throw new Error("Enable the Bun host capability bridge in AutoJs6 Plugin Center");
const { createHostClient } = await import(sdk);
const host = await createHostClient();
"""
BUN_TAIL = "await bigArgs(host.pdf, line => console.log(line)).catch(e => console.error('Error: ' + (e && e.stack || e)));\n"
# All grants of a run in one host script: a second host script right after the first one sometimes gets no answer.
GRANT_JS = """
Object.keys(AJ6_GRANTS).forEach(function (capability) {
    var value = AJ6_GRANTS[capability];
    var key = org.autojs.autojs.core.pref.keys.CredentialKeys.BUN_HOST_CAPABILITY_GRANT.key(capability);
    var before = key.storedOrNull();
    if (value === 'absent') key.set(null, true); else key.set(java.lang.Boolean.valueOf(value === 'true'), true);
    var after = key.storedOrNull();
    console.log('AJ6BIGARGS grant ' + AJ6_RUN + ' ' + capability + ' ' + (before === null ? 'absent' : String(before)) + ' ' + (after === null ? 'absent' : String(after)));
});
console.log('AJ6BIGARGS grant ' + AJ6_RUN + ' done');
"""


def project(main):
    # No "ocr": the OCR check must be refused.
    return json.dumps({"name": "aj6-paper-bigargs", "type": "node", "main": main,
                       "node": {"timeoutMs": 600000, "permissions": ["files", "files.write"]}}, indent=2)


def bun_project(main):
    # A Bun script outside a project gets the 60 s default execution limit, too short for the large calls on a slow
    # emulator; the enclosing project.json gives it the same 10 minutes as the Node projects.
    return json.dumps({"name": "aj6-paper-bigargs", "main": main, "bun": {"timeoutMs": 600000}}, indent=2)


def adb(serial, *args, check=False, timeout=180):
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8",
                          errors="replace", check=check, timeout=timeout)


def shell(serial, command):
    return adb(serial, "shell", command).stdout


def version_code(serial, package):
    match = re.search(r"versionCode=(\d+)", shell(serial, "dumpsys package " + package))
    return int(match.group(1)) if match else None


def debuggable(serial, package):
    return "DEBUGGABLE" in shell(serial, "dumpsys package " + package).split("pkgFlags=", 1)[-1].split("\n", 1)[0]


def front(serial):
    """Force-stops the host and starts its launcher activity in a cleared task. zh-CN: 结束宿主后在新任务中启动其启动器活动."""
    shell(serial, "am force-stop " + HOST)
    out = shell(serial, "cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER " + HOST)
    activity = next((line.strip() for line in out.splitlines() if line.strip().startswith(HOST + "/") and "leakcanary" not in line), None)
    if activity:
        shell(serial, "am start -f 0x10008000 -n " + activity)
        time.sleep(4)


class Console:
    """Collects the GlobalConsole lines of one run until [done] matches. zh-CN: 收集一次运行的 GlobalConsole 行, 直到 [done] 匹配."""

    def __init__(self, serial, done):
        self.lines, self.done, self.finished = [], done, threading.Event()
        adb(serial, "logcat", "-c")
        self.process = subprocess.Popen(["adb", "-s", serial, "logcat", "-v", "raw", "-s", "GlobalConsole:*"],
                                        stdout=subprocess.PIPE, text=True, encoding="utf-8", errors="replace")
        threading.Thread(target=self.read, daemon=True).start()

    def read(self):
        for line in self.process.stdout:
            line = PREFIX.sub("", line.rstrip("\r\n"))
            self.lines.append(line)
            if self.done(line):
                self.finished.set()

    def close(self):
        self.process.kill()


def run(serial, files, main, wait, done, scratch):
    """Pushes [files], runs [main] and answers the console lines. zh-CN: 推送 [files], 运行 [main], 返回 console 行."""
    pushed = []
    for name, content in files.items():
        local = scratch / name.replace("/", "_")
        local.write_text(content, encoding="utf-8", newline="\n")
        adb(serial, "push", str(local), f"{DEVICE_DIR}/{name}", check=True)
        local.unlink()
        pushed.append(f"{DEVICE_DIR}/{name}")
    front(serial)
    console = Console(serial, done)
    try:
        time.sleep(0.5)
        adb(serial, "shell", "am", "start", "-n", f"{HOST}/{RUN_ACTIVITY}", "-e", "path", f"{DEVICE_DIR}/{main}", check=True)
        console.finished.wait(wait)
    finally:
        console.close()
        shell(serial, "rm -rf " + " ".join(f"'{path}'" for path in pushed))
    return console.lines


def set_grants(serial, grants, scratch):
    """Sets Bun grants {capability: value} in one host script; answers their previous values. zh-CN: 用一次宿主脚本设置多项 Bun
    授权, 返回原值."""
    token = uuid.uuid4().hex[:8]
    script = "var AJ6_RUN = '%s', AJ6_GRANTS = %s;%s" % (token, json.dumps(grants), GRANT_JS)
    pattern = re.compile(r"AJ6BIGARGS grant %s (\S+) (\S+) (\S+)" % token)
    done = "AJ6BIGARGS grant %s done" % token
    previous = {}
    for attempt in range(2):
        lines = run(serial, {"grant.js": script}, "grant.js", 60, lambda line: done in line, scratch)
        found = [match for match in map(pattern.search, lines) if match]
        if any(done in line for line in lines) and {match.group(1) for match in found} == set(grants):
            for match in found:
                previous[match.group(1)] = match.group(2)
                print(f"INFO bun grant {match.group(1)}: {match.group(2)} -> {match.group(3)}", flush=True)
            return previous
        print(f"INFO bun grants: no answer from the host script (attempt {attempt + 1})", flush=True)
    raise RuntimeError("setting the Bun grants: no answer from the host script")


def collect(runtime, lines):
    """Prints the result lines of one run; answers {label: detail of a PASS} and the failure count."""
    passed, failures, finished = {}, 0, False
    for line in lines:
        if line.startswith(MARK + "PASS") or line.startswith(MARK + "FAIL"):
            verdict, rest = line[len(MARK):].split(" ", 1)
            label, _, detail = rest.partition(" ")
            if verdict == "PASS":
                passed[label] = re.sub(r" \d+ms$", "", detail)
            failures += verdict == "FAIL"
            print(f"{verdict} {runtime} {rest}", flush=True)
        elif line.startswith(MARK + "DONE"):
            finished = True
    if not finished:
        # The first lines naming an error, not argument contents (the checks never log them).
        errors = [line.strip()[:200] for line in lines if re.search(r"Error|Exception|Caused by", line)][:4]
        print(f"FAIL {runtime} did not finish: {' | '.join(errors or lines[-3:])[:800]}", flush=True)
        failures += 1
    return passed, failures


# Leftovers in the runtimes' private caches (debug builds, run-as). zh-CN: 运行时私有缓存里的残留 (debug 包, run-as).
NODE_STALE = "cache/nodejs-bridge-live/aj6-bigargs-stale"
BUN_STALE = f"cache/bun-bridge/uploads-{STALE_PID}-0a1b2c3d4e5f"


def run_as(serial, package, command):
    return adb(serial, "shell", "run-as", package, "sh", "-c", f"'{command}'").stdout


NAMES = {NODE: "nodejs", BUN: "bun"}


def plant(serial, versions, runtimes):
    planted = {}
    if versions["node"] is not None and any(r.startswith("node") for r in runtimes) and debuggable(serial, NODE):
        run_as(serial, NODE, f"mkdir -p {NODE_STALE}/uploads && echo {STALE_PID} > {NODE_STALE}/.owner && echo 1 > {NODE_STALE}/uploads/args-1.json")
        planted[NODE] = NODE_STALE
    if versions["bun"] is not None and "bun" in runtimes and debuggable(serial, BUN):
        run_as(serial, BUN, f"mkdir -p {BUN_STALE} && echo 1 > {BUN_STALE}/request-1.json")
        planted[BUN] = BUN_STALE
    for package, path in planted.items():
        present = run_as(serial, package, f"test -d {path} && echo present").strip() == "present"
        print(f"INFO planted a stale session of a gone process for {NAMES[package]}: {present}", flush=True)
    return planted


def leftovers(serial, planted, expect):
    failures = 0
    for package, path in planted.items():
        name = NAMES[package]
        # Only directories of the argument channel count; the runtime's other session files are not part of this check.
        listing = run_as(serial, package, "find cache/nodejs-bridge-live cache/bun-bridge -name \"args-*.json\" -o -name \"request-*.json\" 2>/dev/null")
        files = [line for line in listing.split() if line and "aj6-bigargs-stale" not in line and STALE_PID not in line]
        failures += bool(files)
        print(f"{'FAIL' if files else 'PASS'} {name} argument files left after the runs: {len(files)}", flush=True)
        gone = run_as(serial, package, f"test -e {path} && echo present || echo gone").strip() == "gone"
        if expect == "channel":
            failures += not gone
            print(f"{'PASS' if gone else 'FAIL'} {name} the stale session of a gone process removed: {gone}", flush=True)
        else:
            print(f"INFO {name} the stale session of a gone process removed: {gone}", flush=True)
            run_as(serial, package, f"rm -rf {path}")
    return failures


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--runtimes", default=",".join(RUNTIMES))
    parser.add_argument("--expect", choices=("channel", "inline"), default="channel")
    parser.add_argument("--timeout", type=int, default=600)
    args = parser.parse_args()
    serial = args.serial
    sdk = int(shell(serial, "getprop ro.build.version.sdk").strip() or 0)
    versions = {name: version_code(serial, package) for name, package in (("host", HOST), ("plugin", PLUGIN), ("node", NODE), ("bun", BUN))}
    print(f"INFO device={shell(serial, 'getprop ro.product.model').strip()} sdk={sdk} expect={args.expect} "
          + " ".join(f"{k}={v}" for k, v in versions.items()), flush=True)
    shell(serial, f"rm -rf '{DEVICE_DIR}'; mkdir -p '{DEVICE_DIR}'")
    runtimes = [r.strip() for r in args.runtimes.split(",") if r.strip()]
    planted = plant(serial, versions, runtimes)
    # The host's "[<path>] finished in" line ends a run that died before DONE (a Java exception, for one).
    done = lambda line: line.startswith(MARK + "DONE") or line.startswith("Error") or "] finished in " in line
    results, failures = {}, 0
    with tempfile.TemporaryDirectory(prefix="aj6-bigargs-") as temporary:
        scratch = Path(temporary)
        try:
            for runtime in runtimes:
                checks = (CHECKS_JS.replace("AJ6_DIR", json.dumps(DEVICE_DIR)).replace("AJ6_RUNTIME", json.dumps(runtime))
                          .replace("AJ6_EXPECT", json.dumps(args.expect)).replace("AJ6_CAP", str(CAP)))
                if runtime.startswith("node") and versions["node"] is None:
                    print(f"SKIP {runtime} Node.js Runtime not installed", flush=True)
                    continue
                if runtime == "bun" and (versions["bun"] is None or sdk < 33):
                    print(f"SKIP bun {'Bun Runtime not installed' if sdk >= 33 else f'API {sdk} < 33'}", flush=True)
                    continue
                if runtime == "rhino":
                    files, entry = {"bigargs-rhino.js": checks + RHINO_MAIN}, "bigargs-rhino.js"
                elif runtime == "node-cjs":
                    files, entry = {"project.json": project("main.cjs"), "main.cjs": NODE_CJS + checks + NODE_CJS_TAIL}, "main.cjs"
                elif runtime == "node-esm":
                    files, entry = {"project.json": project("main.mjs"), "main.mjs": NODE_ESM + checks + NODE_ESM_TAIL}, "main.mjs"
                elif runtime == "node-worker":
                    files, entry = {"project.json": project("main.cjs"), "main.cjs": WORKER_MAIN.replace("AJ6_SOURCE", json.dumps(checks + WORKER_BODY))}, "main.cjs"
                elif runtime == "bun":
                    files, entry = {"project.json": bun_project("bigargs.bun.js"), "bigargs.bun.js": BUN_MAIN + checks + BUN_TAIL}, "bigargs.bun.js"
                else:
                    print(f"FAIL {runtime} unknown runtime", flush=True)
                    failures += 1
                    continue
                grants = {}
                if runtime == "bun":
                    grants = set_grants(serial, {"pdf.control": "true", "ocr.control": "false"}, scratch)
                started = time.time()
                try:
                    passed, failed = collect(runtime, run(serial, files, entry, args.timeout, done, scratch))
                finally:
                    if grants:
                        set_grants(serial, grants, scratch)
                print(f"INFO {runtime} run took {time.time() - started:.0f}s", flush=True)
                results[runtime] = passed
                failures += failed
            for label in ("write10k", "writeBack"):
                values = {runtime: passed.get(label) for runtime, passed in results.items()}
                written = {runtime: re.search(r"(length|written)=(\d+)", value).group(2) for runtime, value in values.items()
                           if value and re.search(r"(length|written)=(\d+)", value)}
                if written:
                    same = len(set(written.values())) == 1
                    failures += not same
                    print(f"{'PASS' if same else 'FAIL'} same {label} length in {','.join(written)}: {sorted(set(written.values()))}", flush=True)
            failures += leftovers(serial, planted, args.expect)
        finally:
            shell(serial, f"rm -rf '{DEVICE_DIR}'")
    print("PASS run" if failures == 0 else f"FAIL run ({failures})", flush=True)
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
