"""Checks speech contract version 3 in the Node.js and Bun facades on a device (3-Macaw Speech Q153 (c)).

Usage: py -3.12 -I tools/speech/device_speech_runtimes_check.py -s SERIAL [--runtimes node,bun]
       [--expect-code CODE[,CODE...]] [--old-host] [--keep]

The same script runs in the Node.js runtime (autojs6:speech in a project whose project.json declares speech) and in the
Bun runtime (host.speech with the grant speech.control, set for the run and restored afterwards). It reads:
members (prepare / prepareAsync / release are functions, resident get / set / enable / disable / on / off are functions,
resident.enabled is a getter), capabilities (plugin version and the speechPrepare / speechResident / speechBackgroundWake
features), prepare, prepareAsync, release of an unknown lease (false), release() without leases (0), resident.get,
resident.set (with the stored rules when get answers, else with one probe rule, which a plugin without speechResident
refuses), resident.set with 11 rules (LIMIT_EXCEEDED or INVALID_OPTIONS from the host, FEATURE_UNAVAILABLE from a host
before contract version 3), resident.enable / disable (only when get was refused, so the switch of a plugin with
speechResident is never changed), resident.enabled (a boolean, never rejected), resident.on (the first listener) and
resident.off. A call that rejects must reject with a SpeechError whose code is one of --expect-code (default
FEATURE_UNAVAILABLE: a plugin without the contract version 3 features, or a host before 6.8.1 whose bridge answers
"Unknown speech operation"); with no speech plugin installed pass PLUGIN_UNAVAILABLE. A call that resolves is reported
as INFO with its value. Each step is printed to the console with a pause between lines and read from the GlobalConsole
logcat (OPD2413 drops bursts of lines), and a final summary line repeats every verdict.

Nothing here answers a dialog or taps the screen, and nothing is installed. Output: PASS / FAIL / INFO per check with
the key values. The device directory is removed afterwards unless --keep is given.

zh-CN: 在设备上检查 Node.js 与 Bun 外观的 speech 契约第 3 版 (3-Macaw Speech Q153 (c)). 同一段脚本分别在 Node.js 运行时 (project.json
声明 speech 的项目里的 autojs6:speech) 与 Bun 运行时 (host.speech, 授权 speech.control 只在本次运行期间设置, 结束后还原) 中运行, 读取:
成员 (prepare / prepareAsync / release 与 resident 的 get / set / enable / disable / on / off 是函数, resident.enabled 是 getter),
capabilities (插件版本与 speechPrepare / speechResident / speechBackgroundWake 功能), prepare, prepareAsync, 归还未知租约 (false),
没有租约时的 release() (0), resident.get, resident.set (get 有结果时写回已存的规则, 否则写一条探测规则, 没有 speechResident 的插件会拒绝),
11 条规则的 resident.set (宿主报 LIMIT_EXCEEDED 或 INVALID_OPTIONS, 契约第 3 版之前的宿主报 FEATURE_UNAVAILABLE), resident.enable / disable
(只在 get 被拒时调用, 所以不会改动有 speechResident 的插件的开关), resident.enabled (布尔值, 不会拒绝), resident.on (第一个监听器) 与
resident.off. 被拒的调用必须是 code 属于 --expect-code 的 SpeechError (默认 FEATURE_UNAVAILABLE: 插件没有契约第 3 版的功能, 或 6.8.1 之前的
宿主桥接答复 "Unknown speech operation"); 没有安装语音插件时传 PLUGIN_UNAVAILABLE. 有结果的调用按 INFO 报告其值. 每一步隔一段时间打印到控制台,
从 GlobalConsole logcat 读取 (OPD2413 会丢弃连发的行), 最后一行汇总全部结论. 不点按, 不应答对话框, 不安装任何包. 输出每项 PASS / FAIL / INFO
与关键数值. 设备目录在结束后删除, 除非给出 --keep.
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
RUN_INTENT = f"{HOST}/org.autojs.autojs.external.open.RunIntentActivity"
REMOTE = "/sdcard/Download/autojs6-speech-v3-check"
RUNTIMES = {"node": "io.github.supermonster003.autojs6.plugin.nodejs", "bun": "io.github.supermonster003.autojs6.plugin.bun.runtime"}
SPEECH = "io.github.supermonster003.autojs6.plugin.three.macaw.speech"
BUN_GRANT = "speech.control"
CONSOLE_PREFIX = re.compile(r"^\d\d:\d\d:\d\d\.\d{3}/[A-Z]: ")

RUNTIME_JS = """
const TOKEN = "@@TOKEN@@";
const pause = ms => new Promise(resolve => setTimeout(resolve, ms));
const steps = {};
let speech;
async function out(name, value) {
    steps[name] = value;
    console.log("SPV3 " + TOKEN + " " + name + " " + JSON.stringify(value));
    await pause(300);
}
function brief(e) {
    if (e === null || e === undefined) return { thrown: String(e) };
    return {
        code: e.code !== undefined && e.code !== null ? String(e.code) : null,
        name: e.name ? String(e.name) : null,
        isSpeechError: e instanceof speech.SpeechError,
        message: String(e.message || e).slice(0, 160),
    };
}
async function attempt(name, fn) {
    try { await out(name, { ok: true, value: await fn() }); } catch (e) { await out(name, { ok: false, error: brief(e) }); }
}
async function main() {
@@PRELUDE@@
    const resident = speech.resident;
    await out("members", {
        functions: ["prepare", "prepareAsync", "release"].filter(n => typeof speech[n] === "function").length,
        resident: ["get", "set", "enable", "disable", "on", "off"].filter(n => resident && typeof resident[n] === "function").length,
        enabledGetter: !!resident && typeof (Object.getOwnPropertyDescriptor(resident, "enabled") || {}).get === "function",
    });
    await attempt("capabilities", async () => {
        const c = await speech.capabilities();
        const features = (c.features || []).map(String);
        return { contract: c.contractVersion, versionCode: c.versionCode, v3: ["speechPrepare", "speechResident", "speechBackgroundWake"].filter(f => features.includes(f)) };
    });
    await attempt("prepare", async () => await speech.prepare({ kind: "asr" }));
    await attempt("prepareAsync", async () => await speech.prepareAsync({ kind: "kws" }));
    await attempt("releaseUnknown", async () => await speech.release("lease-of-another-script"));
    await attempt("releaseAll", async () => await speech.release());
    await attempt("residentGet", async () => await resident.get());
    const stored = steps.residentGet.ok ? steps.residentGet.value.rules : null;
    await attempt("residentSet", async () => await resident.set(stored || ["q153 probe"]));
    await attempt("residentLimit", async () => await resident.set(Array.from({ length: 11 }, (_, i) => "word " + i)));
    if (!steps.residentGet.ok) {
        await attempt("residentEnable", async () => await resident.enable());
        await attempt("residentDisable", async () => await resident.disable());
    }
    await attempt("residentEnabled", async () => await resident.enabled);
    const listener = () => {};
    await attempt("residentOn", async () => { await resident.on("hit", listener); return "registered"; });
    await attempt("residentOff", async () => { await resident.off("hit", listener); return "removed"; });
}
"""

NODE_PRELUDE = """
    speech = require("autojs6:speech");
    await out("same", require("speech") === speech);
"""
# The same members from a Node Worker (the Worker facade forwards to the main thread's speech client).
# zh-CN: 在 Node Worker 中调用同样的成员 (Worker 外观转发给主线程的 speech 客户端).
NODE_TAIL = """
const WORKER = "const {parentPort}=require('node:worker_threads'),s=require('speech');(async()=>{const r={};"
    + "try{r.release=await s.release()}catch(e){r.release='E:'+e.code}"
    + "try{await s.prepare({kind:'asr'});r.prepare='ok'}catch(e){r.prepare=e.code}"
    + "try{await s.resident.get();r.get='ok'}catch(e){r.get=e.code}"
    + "try{r.enabled=await s.resident.enabled}catch(e){r.enabled='E:'+e.code}"
    + "parentPort.postMessage(r)})();";
function workerProbe() {
    const { Worker } = require("node:worker_threads");
    return new Promise((resolve, reject) => {
        const worker = new Worker(WORKER, { eval: true });
        const timer = setTimeout(() => { worker.terminate(); reject(new Error("worker timeout")); }, 60000);
        worker.once("message", value => { clearTimeout(timer); worker.terminate(); resolve(value); });
        worker.once("error", e => { clearTimeout(timer); reject(e); });
    });
}
main().then(() => attempt("worker", workerProbe)).catch(e => out("fatal", String((e && e.stack) || e).slice(0, 300)))
    .then(() => speech && speech.close()).catch(() => {})
    .then(() => out("summary", Object.keys(steps).map(k => k + "=" + (steps[k] && steps[k].ok === false ? (steps[k].error || {}).code : "ok")).join(",")))
    .then(() => out("done", true));
"""
BUN_PRELUDE = """
    const sdk = process.env.AUTOJS6_HOST_CLIENT_MODULE;
    if (!sdk) throw new Error("AUTOJS6_HOST_CLIENT_MODULE is not set (Bun host capability bridge off)");
    const { createHostClient } = await import(sdk);
    const host = await createHostClient();
    speech = host.speech;
"""
BUN_TAIL = """
await main().catch(e => out("fatal", String((e && e.stack) || e).slice(0, 300)));
await Promise.resolve(speech && speech.close()).catch(() => {});
await out("summary", Object.keys(steps).map(k => k + "=" + (steps[k] && steps[k].ok === false ? (steps[k].error || {}).code : "ok")).join(","));
await out("done", true);
"""

# Sets the Bun grant (name to "true" / "false" / "absent") in a host script and answers the values before and after.
# zh-CN: 在宿主脚本中设置 Bun 授权 (名称到 "true" / "false" / "absent"), 返回设置前后的值.
GRANT_JS = """
var OUT = "@@OUT@@", GRANTS = @@GRANTS@@;
var r = { before: {}, after: {} };
try {
    Object.keys(GRANTS).forEach(function (name) {
        var key = org.autojs.autojs.core.pref.keys.CredentialKeys.BUN_HOST_CAPABILITY_GRANT.key(name);
        var before = key.storedOrNull();
        r.before[name] = before === null ? "absent" : String(before);
        if (GRANTS[name] === "absent") key.set(null, true); else key.set(java.lang.Boolean.valueOf(GRANTS[name] === "true"), true);
        var after = key.storedOrNull();
        r.after[name] = after === null ? "absent" : String(after);
    });
} catch (e) {
    r.error = String(e.message || e).slice(0, 200);
}
files.write(OUT, JSON.stringify(r));
"""

results = []


def report(status, name, detail=""):
    results.append(status)
    print(f"{status} {name}" + (f": {detail}" if detail else ""), flush=True)


def adb(serial, *args, check=True, timeout=120):
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8", errors="replace",
                          check=check, timeout=timeout).stdout.strip()


def installed_version(serial, package):
    match = re.search(r"versionCode=(\d+)", adb(serial, "shell", "dumpsys", "package", package, check=False))
    return int(match.group(1)) if match else None


def launcher(serial):
    listed = adb(serial, "shell", "cmd", "package", "query-activities", "--brief", "-a", "android.intent.action.MAIN",
                 "-c", "android.intent.category.LAUNCHER", HOST)
    own = [line.strip() for line in listed.splitlines() if line.strip().startswith(HOST + "/") and "leakcanary" not in line]
    return own[0] if own else f"{HOST}/org.autojs.autojs.ui.splash.SplashActivity"


def push_text(serial, text, remote):
    local = Path(tempfile.gettempdir()) / f"speech-v3-check-{uuid.uuid4().hex[:8]}"
    local.write_text(text, encoding="utf-8", newline=chr(10))
    try:
        adb(serial, "push", str(local), remote)
    finally:
        local.unlink(missing_ok=True)


def fill(template, **values):
    for key, value in values.items():
        template = template.replace(f"@@{key}@@", str(value))
    return template


def set_bun_grant(serial, value):
    """Sets the Bun grant speech.control to [value] and answers its previous value (None when the host script fails)."""
    adb(serial, "shell", "mkdir", "-p", REMOTE)
    adb(serial, "shell", "rm", "-f", f"{REMOTE}/grants.json", check=False)
    push_text(serial, fill(GRANT_JS, OUT=f"{REMOTE}/grants.json", GRANTS=json.dumps({BUN_GRANT: value})), f"{REMOTE}/grants.js")
    adb(serial, "shell", "input", "keyevent", "KEYCODE_WAKEUP", check=False)
    adb(serial, "shell", "am", "start", "-n", launcher(serial), check=False)
    time.sleep(2)
    adb(serial, "shell", "am", "start", "-a", "android.intent.action.VIEW", "-t", "application/x-javascript",
        "-d", f"file://{REMOTE}/grants.js", "-n", RUN_INTENT, check=False)
    deadline = time.time() + 60
    while time.time() < deadline:
        raw = adb(serial, "shell", "cat", f"{REMOTE}/grants.json", check=False)
        if raw.startswith("{"):
            result = json.loads(raw)
            if result.get("error"):
                break
            report("INFO", "bun.grant", f"{BUN_GRANT} {result['before'][BUN_GRANT]} -> {result['after'][BUN_GRANT]}")
            return result["before"][BUN_GRANT]
        time.sleep(1)
    report("FAIL", "bun.grant", "no answer from the host script")
    return None


class ConsoleLines:
    """The GlobalConsole lines of one run (time prefix removed), collected until [done] matches a line."""

    def __init__(self, serial, done):
        self.lines = []
        self.done = done
        self.finished = threading.Event()
        adb(serial, "logcat", "-c", check=False)
        self.process = subprocess.Popen(["adb", "-s", serial, "logcat", "-v", "raw", "-s", "GlobalConsole:*"],
                                        stdout=subprocess.PIPE, text=True, encoding="utf-8", errors="replace")
        threading.Thread(target=self.read, daemon=True).start()

    def read(self):
        for line in self.process.stdout:
            line = CONSOLE_PREFIX.sub("", line.rstrip(chr(13) + chr(10)))
            self.lines.append(line)
            if self.done(line):
                self.finished.set()

    def close(self):
        self.process.kill()


def run_runtime(serial, runtime, token, wait=120):
    body = fill(RUNTIME_JS, TOKEN=token)
    directory = f"{REMOTE}/{runtime}"
    adb(serial, "shell", f"rm -rf '{directory}'; mkdir -p '{directory}'", check=False)
    if runtime == "node":
        project = {"name": "speech-v3-check", "type": "node", "main": "main.cjs", "node": {"timeoutMs": 180000, "permissions": ["speech"]}}
        push_text(serial, json.dumps(project, indent=2), f"{directory}/project.json")
        push_text(serial, body.replace("@@PRELUDE@@", NODE_PRELUDE) + NODE_TAIL, f"{directory}/main.cjs")
        main = "main.cjs"
    else:
        push_text(serial, '"bun";' + body.replace("@@PRELUDE@@", BUN_PRELUDE) + BUN_TAIL, f"{directory}/speech-v3-check.js")
        main = "speech-v3-check.js"
    adb(serial, "shell", "input", "keyevent", "KEYCODE_WAKEUP", check=False)
    adb(serial, "shell", "am", "force-stop", HOST, check=False)
    adb(serial, "shell", "am", "start", "-n", launcher(serial), check=False)
    time.sleep(4)
    marker = f"SPV3 {token} "
    console = ConsoleLines(serial, lambda line: line.startswith(marker + "done "))
    try:
        time.sleep(0.5)
        adb(serial, "shell", "am", "start", "-n", RUN_INTENT, "-e", "path", f"{directory}/{main}")
        console.finished.wait(wait)
        time.sleep(1)
    finally:
        console.close()
    steps = {}
    for line in console.lines:
        if line.startswith(marker):
            name, _, raw = line[len(marker):].partition(" ")
            try:
                steps[name] = json.loads(raw)
            except ValueError:
                steps[name] = {"unparsed": raw[:200]}
    return steps


def code_of(entry):
    return ((entry or {}).get("error") or {}).get("code")


def judge(runtime, steps, expected, old_host=False):
    p = runtime
    if not steps:
        report("FAIL", f"{p}.run", "no console output")
        return
    if "fatal" in steps:
        report("FAIL", f"{p}.fatal", steps["fatal"])
    summary = dict(item.partition("=")[::2] for item in str(steps.get("summary", "")).split(",") if "=" in item)
    if runtime == "node":
        report("PASS" if steps.get("same") is True else "FAIL", f"{p}.sameModule", f"require('speech') === autojs6:speech: {steps.get('same')}")
    members = steps.get("members") or {}
    ok = members.get("functions") == 3 and members.get("resident") == 6 and members.get("enabledGetter") is True
    report("PASS" if ok else "FAIL", f"{p}.members", json.dumps(members))
    capabilities = steps.get("capabilities") or {}
    report("INFO", f"{p}.capabilities", json.dumps(capabilities.get("value") if capabilities.get("ok") else capabilities.get("error")))
    for name in ("prepare", "prepareAsync", "residentGet", "residentSet", "residentEnable", "residentDisable", "residentOn"):
        entry = steps.get(name)
        if entry is None:
            if name in ("residentEnable", "residentDisable") and (steps.get("residentGet") or {}).get("ok"):
                report("INFO", f"{p}.{name}", "skipped (resident.get answered, the switch stays as it is)")
            elif name in summary:
                report("PASS" if summary[name] in expected else "FAIL", f"{p}.{name}", f"code {summary[name]} (summary line)")
            else:
                report("FAIL", f"{p}.{name}", "missing")
            continue
        if entry.get("ok"):
            report("INFO", f"{p}.{name}", "resolved " + json.dumps(entry.get("value"))[:200])
            continue
        error = entry.get("error") or {}
        good = error.get("code") in expected and error.get("isSpeechError") is True and error.get("name") == "SpeechError"
        report("PASS" if good else "FAIL", f"{p}.{name}",
               f"code {error.get('code')}, name {error.get('name')}, instanceof {error.get('isSpeechError')}, {error.get('message')}")
    for name, want in (("releaseUnknown", False), ("releaseAll", 0), ("residentOff", "removed")):
        entry = steps.get(name) or {}
        prepared = (steps.get("prepare") or {}).get("ok") or (steps.get("prepareAsync") or {}).get("ok")
        if name == "releaseAll" and prepared:
            report("INFO", f"{p}.{name}", f"{json.dumps(entry)} (a prepare answered, so leases were held)")
            continue
        if old_host and name != "residentOff":
            # A host before speech contract version 3 has no release operation: the facade answers FEATURE_UNAVAILABLE.
            report("PASS" if code_of(entry) == "FEATURE_UNAVAILABLE" else "FAIL", f"{p}.{name}", json.dumps(entry)[:200])
            continue
        report("PASS" if entry.get("ok") and entry.get("value") == want else "FAIL", f"{p}.{name}", json.dumps(entry)[:200])
    limit = steps.get("residentLimit") or {}
    report("PASS" if code_of(limit) in {"LIMIT_EXCEEDED", "INVALID_OPTIONS"} | set(expected) else "FAIL", f"{p}.residentLimit",
           f"code {code_of(limit)}")
    enabled = steps.get("residentEnabled") or {}
    report("PASS" if enabled.get("ok") and isinstance(enabled.get("value"), bool) else "FAIL", f"{p}.residentEnabled", json.dumps(enabled))
    if runtime == "node":
        worker = (steps.get("worker") or {}).get("value") or {}
        allowed = set(expected) | {"ok"}
        good = worker.get("release") == ("E:FEATURE_UNAVAILABLE" if old_host else 0) and isinstance(worker.get("enabled"), bool) and worker.get("prepare") in allowed and worker.get("get") in allowed
        report("PASS" if good else "FAIL", f"{p}.worker", json.dumps(steps.get("worker"))[:240])


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--runtimes", default="node,bun")
    parser.add_argument("--expect-code", default="FEATURE_UNAVAILABLE")
    parser.add_argument("--old-host", action="store_true", help="the host predates speech contract version 3 (6.8.0 or a 6.8.1 build without it)")
    parser.add_argument("--keep", action="store_true")
    args = parser.parse_args()
    serial, expected = args.serial, set(args.expect_code.split(","))
    report("INFO", "host", f"versionCode {installed_version(serial, HOST)}")
    report("INFO", "speechPlugin", f"versionCode {installed_version(serial, SPEECH)}")
    try:
        for runtime in [name.strip() for name in args.runtimes.split(",") if name.strip()]:
            version = installed_version(serial, RUNTIMES[runtime])
            if version is None:
                report("FAIL", f"{runtime}.runtime", "not installed")
                continue
            report("INFO", f"{runtime}.runtime", f"versionCode {version}")
            saved = set_bun_grant(serial, "true") if runtime == "bun" else None
            if runtime == "bun" and saved is None:
                continue
            try:
                judge(runtime, run_runtime(serial, runtime, uuid.uuid4().hex[:8]), expected, args.old_host)
            finally:
                if saved is not None:
                    set_bun_grant(serial, saved)
    finally:
        if not args.keep:
            adb(serial, "shell", "rm", "-rf", REMOTE, check=False)
    failed = results.count("FAIL")
    print(f"SUMMARY pass={results.count('PASS')} fail={failed} info={results.count('INFO')}", flush=True)
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
