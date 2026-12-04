"""Release check of the AutoJs6 host on a 16 KB page size phone, over a plain or proxied adb connection.

Written for rented phones reached through a remote debugging proxy (Samsung Remote Test Lab), where
release builds cannot use run-as, long-running shell commands drop the connection, and shell streams
that run a shell script or change file modes are closed. So every step uses short adb commands only
(am, pm, appops, dumpsys, logcat -d, uiautomator dump, input, screencap, push / pull / install), and
all waiting and parsing happens on the PC.

Steps, in this order (--steps picks a subset, for example to resume after a dropped connection):

  info      page size (must be --page-size), model, Android version, ABI, WebView version
  static    LOAD segment alignment of the release APK's native libraries for the device ABI (>= 16 KB)
  fresh     uninstall the host, install the release APK, check versionName / versionCode
  cold      --cold-starts cold starts (force-stop, am start -W, settle, still alive and resumed)
  webview   --docs-rounds openings of the documentation tab (switching to online docs on the way when
            the offline docs are unavailable) and --script-webview-rounds script WebViews through RunIntentActivity
  upgrade   --upgrade-rounds rounds of old APK -> release APK (install -r), starting the app after each install
  basic     basic script items through RunIntentActivity (release_basic_check.js, 9 items)

Native and Java crashes are read from the crash log buffer after every start, split into the host
processes, WebView child processes and other processes; the native ones keep their key lines (signal,
abort message, first backtrace frames), the number of backtrace frames in the host's own code, and
whether the crash happened in the system WebView's code inside the host process (top frame in its
libraries, no host frame). A host process that is gone after a start is checked against the low memory
killer: such rounds are listed apart, as running out of memory is not a crash. Dropbox crash entries
since the run started are listed at the end as a cross-check.

The output folder (--out) receives receipt.json, crashes.txt and screenshots. The host stays installed.

Example (Remote Test Lab, adb port from the RDB proxy):
  py -3.12 -I tools/16kb/release_device_check.py localhost:<port> --release-apk <arm64 release APK> \
      --old-apk <arm64 APK of 6.8.0> --out <folder>
"""
import argparse
import json
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import scan_alignment  # noqa: E402

PACKAGE = "org.autojs.autojs6"
RUN_INTENT = f"{PACKAGE}/org.autojs.autojs.external.open.RunIntentActivity"
DEVICE_DIR = "/sdcard/Download/autojs6-release-check"
SCRIPT_DIR = Path(__file__).resolve().parent
STEPS = ("info", "static", "fresh", "cold", "webview", "upgrade", "basic")
# Shell commands the proxy closes the stream for; checked before every call so a rehearsal catches them.
FORBIDDEN_SHELL = re.compile(r"(^|[\s;|&])(sh|bash|chmod|su)(\s|$)")
LOGCAT_EPOCH = re.compile(r"^\s*(\d+)\.(\d+)\s+(\d+)\s+(\d+)\s+([VDIWEFA])\s+(.*)$")
DROPBOX_LINE = re.compile(r"^(\d{4}-\d\d-\d\d \d\d:\d\d:\d\d) (\S+) \(")
# Frames in the system WebView (Chromium) libraries, which run inside the host process.
WEBVIEW_CODE = re.compile(r"libmonochrome|libwebviewchromium|TrichromeLibrary|WebViewGoogle|com\.google\.android\.webview"
                          r"|com\.android\.webview|libchrome")
BOUNDS = re.compile(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]")


class AdbError(RuntimeError):
    pass


class Device:
    def __init__(self, adb: str, serial: str, verbose: bool):
        self.adb = adb
        self.serial = serial
        self.verbose = verbose

    def run(self, *args, timeout=60, binary=False, check=True):
        command = [self.adb, "-s", self.serial, *args]
        for attempt in (1, 2):
            try:
                result = subprocess.run(command, capture_output=True, timeout=timeout)
            except subprocess.TimeoutExpired:
                if attempt == 2:
                    raise AdbError(f"adb timed out after {timeout} s: {args}")
                time.sleep(3)
                continue
            out = result.stdout if binary else result.stdout.decode("utf-8", "replace")
            err = result.stderr.decode("utf-8", "replace")
            if result.returncode == 0 or not check:
                return out
            if attempt == 2 or "not found" not in err and "offline" not in err and "closed" not in err:
                raise AdbError(f"adb {args} exited {result.returncode}: {err.strip()[:300]}")
            time.sleep(3)
        raise AdbError(f"adb {args} failed")

    def shell(self, command: str, timeout=60, check=True) -> str:
        if FORBIDDEN_SHELL.search(command):
            raise ValueError(f"shell command the proxy would close: {command}")
        if self.verbose:
            print(f"  $ {command}", flush=True)
        return self.run("shell", command, timeout=timeout, check=check).replace("\r\n", "\n")

    def prop(self, name: str) -> str:
        return self.shell(f"getprop {name}").strip()

    def epoch(self) -> float:
        return float(self.shell("date +%s").strip())

    def local_time(self) -> str:
        return self.shell("date '+%Y-%m-%d %H:%M:%S'").strip()


def apk_badging(apk: Path) -> dict:
    info = {"versionCode": None, "versionName": None, "nativeCode": []}
    if scan_alignment.AAPT2 is None:
        raise SystemExit("Android SDK build-tools (aapt2) not found")
    out = subprocess.run([str(scan_alignment.AAPT2), "dump", "badging", str(apk)], capture_output=True,
                         text=True, timeout=120, errors="replace").stdout
    for line in out.splitlines():
        if line.startswith("package:"):
            for key in ("versionCode", "versionName"):
                m = re.search(rf"{key}='([^']*)'", line)
                info[key] = m.group(1) if m else None
        elif line.startswith("native-code:"):
            info["nativeCode"] = re.findall(r"'([^']+)'", line)
    return info


class Check:
    def __init__(self, args):
        self.args = args
        self.dev = Device(args.adb, args.serial, args.verbose)
        self.out: Path = args.out
        self.out.mkdir(parents=True, exist_ok=True)
        self.receipt_path = self.out / "receipt.json"
        self.receipt = json.loads(self.receipt_path.read_text(encoding="utf-8")) if self.receipt_path.exists() else {}
        self.crash_log = self.out / "crashes.txt"
        self.release = apk_badging(args.release_apk)
        self.old = apk_badging(args.old_apk) if args.old_apk else None
        self.launcher = None
        self.sdk = None

    # ---- helpers ----

    def save(self):
        self.receipt_path.write_text(json.dumps(self.receipt, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    def report(self, name: str, ok: bool, detail: str):
        print(f"{'PASS' if ok else 'FAIL'} {name}: {detail}", flush=True)

    def sdk_int(self) -> int:
        if self.sdk is None:
            self.sdk = int(self.dev.prop("ro.build.version.sdk"))
        return self.sdk

    def package_state(self) -> dict:
        text = self.dev.shell(f"dumpsys package {PACKAGE}", timeout=60)
        state = {}
        for key in ("versionCode", "versionName", "firstInstallTime", "lastUpdateTime", "primaryCpuAbi"):
            # The install times are "yyyy-MM-dd HH:mm:ss"; the date alone would hide an update on the same day.
            value = r"(\d{4}-\d\d-\d\d \d\d:\d\d:\d\d)" if key.endswith("Time") else r"(\S+)"
            m = re.search(rf"\b{key}={value}", text)
            state[key] = m.group(1) if m else None
        if text.find("Unable to find package") >= 0 or state["versionCode"] is None:
            return {}
        return state

    def install(self, apk: Path, replace: bool) -> str:
        args = ["install", "-r", str(apk)] if replace else ["install", str(apk)]
        out = self.dev.run(*args, timeout=600, check=False)
        return "Success" if "Success" in out else out.strip()[-300:]

    def uninstall(self):
        self.dev.run("uninstall", PACKAGE, timeout=120, check=False)

    def resolve_launcher(self) -> str:
        if self.launcher is None:
            out = self.dev.shell("cmd package resolve-activity --brief -a android.intent.action.MAIN "
                                 f"-c android.intent.category.LAUNCHER {PACKAGE}")
            lines = [line.strip() for line in out.splitlines() if line.strip().startswith(PACKAGE + "/")]
            if not lines:
                raise AdbError(f"no launcher activity: {out.strip()[:200]}")
            self.launcher = lines[-1]
        return self.launcher

    def grant_basics(self):
        """Notification permission (no system dialog over the app) and file access for the check scripts."""
        if self.sdk_int() >= 33:
            self.dev.shell(f"pm grant {PACKAGE} android.permission.POST_NOTIFICATIONS", check=False)
        if self.sdk_int() >= 30:
            self.dev.shell(f"appops set --uid {PACKAGE} MANAGE_EXTERNAL_STORAGE allow", check=False)
        else:
            for perm in ("READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE"):
                self.dev.shell(f"pm grant {PACKAGE} android.permission.{perm}", check=False)

    def alive(self) -> bool:
        return bool(self.dev.shell(f"pidof {PACKAGE}", check=False).strip())

    def resumed(self) -> bool:
        text = self.dev.shell("dumpsys activity activities", timeout=60)
        lines = [line for line in text.splitlines() if "ResumedActivity" in line]
        return any(PACKAGE + "/" in line for line in lines)

    def wake(self):
        self.dev.shell("input keyevent KEYCODE_WAKEUP", check=False)
        self.dev.shell("wm dismiss-keyguard", check=False)

    def cold_start(self) -> dict:
        self.dev.shell(f"am force-stop {PACKAGE}")
        time.sleep(1)
        out = self.dev.shell(f"am start -W -n {self.resolve_launcher()}", timeout=90)
        m = re.search(r"TotalTime:\s*(\d+)", out)
        return {"status": "ok" if "Status: ok" in out else out.strip()[-120:], "totalMs": int(m.group(1)) if m else None}

    # ---- crashes ----

    def crashes_since(self, since: float, label: str) -> dict:
        text = self.dev.shell("logcat -b crash -d -v epoch", timeout=60)
        entries = []
        records = []
        for line in text.splitlines():
            m = LOGCAT_EPOCH.match(line)
            if not m:
                continue
            t = float(f"{m.group(1)}.{m.group(2)}")
            if t < since:
                continue
            rest = m.group(6)
            tag, _, msg = rest.partition(":")
            entries.append((t, int(m.group(3)), tag.strip(), msg.strip()))
        current = None
        for t, writer, tag, msg in entries:
            native = re.search(r">>> (.+?) <<<", msg)
            if tag == "DEBUG" and native:
                pid = re.search(r"pid: (\d+)", msg)
                current = {"kind": "native", "name": native.group(1), "pid": pid.group(1) if pid else None,
                           "time": t, "writer": writer, "lines": [msg], "frames": []}
                records.append(current)
                continue
            if tag == "AndroidRuntime" and msg.startswith("FATAL EXCEPTION"):
                current = {"kind": "java", "name": None, "pid": None, "time": t, "writer": writer,
                           "lines": [msg], "frames": []}
                records.append(current)
                continue
            if current is None or writer != current["writer"]:
                continue
            if current["kind"] == "java":
                proc = re.match(r"Process: ([^,]+), PID: (\d+)", msg)
                if proc:
                    current["name"], current["pid"] = proc.group(1), proc.group(2)
                if len(current["lines"]) < 8:
                    current["lines"].append(msg)
            elif re.match(r"#\d+ pc ", msg):
                current["frames"].append(msg)
            elif msg.startswith(("signal ", "Abort message", "Cmdline", "uid:", "Cause:")):
                current["lines"].append(msg)
        summary = {"host": 0, "hostJava": 0, "webview": 0, "other": 0, "hostInWebViewCode": 0, "records": []}
        for rec in records:
            name = rec["name"] or "?"
            owner = ("host" if name.startswith(PACKAGE) else
                     "webview" if "sandboxed_process" in name or "webview" in name.lower() else "other")
            host_frames = sum(1 for f in rec["frames"] if PACKAGE in f or "libautojs6" in f)
            # Crashed in the system WebView's own code: the top frame is in its libraries and no frame is the host's.
            webview_top = bool(rec["frames"]) and host_frames == 0 and bool(WEBVIEW_CODE.search(rec["frames"][0]))
            if rec["kind"] == "java":
                if owner == "host":
                    summary["hostJava"] += 1
                else:
                    summary["other"] += 1
            else:
                summary[owner] += 1
                if owner == "host" and webview_top:
                    summary["hostInWebViewCode"] += 1
            item = {"kind": rec["kind"], "owner": owner, "name": name, "pid": rec["pid"],
                    "keyLines": rec["lines"][:8], "frames": rec["frames"][:12], "hostFrames": host_frames,
                    "webViewTopFrame": webview_top}
            summary["records"].append(item)
            with self.crash_log.open("a", encoding="utf-8") as stream:
                stream.write(f"== {label} {rec['kind']} {owner} {name} pid={rec['pid']} hostFrames={host_frames} "
                             f"webViewTopFrame={webview_top}\n")
                for line in item["keyLines"] + item["frames"]:
                    stream.write(f"   {line}\n")
        return summary

    def death_cause(self, since: float) -> dict:
        """Why the host process went away: low memory killer lines and activity manager kill / death events."""
        text = self.dev.shell("logcat -b main,system,events -d -v epoch -s lowmemorykiller:I am_kill:I am_proc_died:I",
                              timeout=60, check=False)
        lines = []
        for line in text.splitlines():
            m = LOGCAT_EPOCH.match(line)
            if m and float(f"{m.group(1)}.{m.group(2)}") >= since and PACKAGE in m.group(6):
                lines.append(m.group(6).strip()[:240])
        lmk = any(line.startswith("lowmemorykiller") and f"'{PACKAGE}'" in line for line in lines)
        return {"lowMemoryKiller": lmk, "lines": lines[:8]}

    @staticmethod
    def crash_text(c: dict) -> str:
        only = c.get("hostInWebViewCode", 0)
        return (f"native host {c['host']}{f' ({only} in system WebView code, no host frames)' if only else ''}, "
                f"native WebView {c['webview']}, Java host {c['hostJava']}, other {c['other']}")

    def dropbox_since(self, since_local: str) -> dict:
        found = {}
        for tag in ("SYSTEM_TOMBSTONE", "data_app_native_crash", "data_app_crash", "data_app_anr"):
            text = self.dev.shell(f"dumpsys dropbox {tag}", timeout=60, check=False)
            lines = text.splitlines()
            hits = []
            for i, line in enumerate(lines):
                m = DROPBOX_LINE.match(line)
                if m and m.group(2) == tag and m.group(1) >= since_local:
                    preview = lines[i + 1].strip() if i + 1 < len(lines) else ""
                    hits.append(f"{m.group(1)} {preview[:120]}")
            found[tag] = hits
        return found

    # ---- UI ----

    def dump_ui(self):
        for _ in range(4):
            self.dev.shell(f"rm -f {DEVICE_DIR}/ui.xml", check=False)
            out = self.dev.shell(f"uiautomator dump {DEVICE_DIR}/ui.xml", timeout=60, check=False)
            if "dumped to" in out:
                xml = self.dev.shell(f"cat {DEVICE_DIR}/ui.xml", timeout=60, check=False)
                try:
                    return ET.fromstring(xml[xml.find("<?xml"):] if "<?xml" in xml else xml)
                except ET.ParseError:
                    pass
            time.sleep(2)
        return None

    @staticmethod
    def center(node):
        m = BOUNDS.match(node.get("bounds", ""))
        if not m:
            return None
        x1, y1, x2, y2 = map(int, m.groups())
        return (x1 + x2) // 2, (y1 + y2) // 2

    def tap(self, node) -> bool:
        point = self.center(node) if node is not None else None
        if not point:
            return False
        self.dev.shell(f"input tap {point[0]} {point[1]}")
        return True

    @staticmethod
    def by_id(root, rid: str):
        for node in root.iter("node"):
            if node.get("resource-id") == f"{PACKAGE}:id/{rid}":
                return node
        return None

    @staticmethod
    def webview_text_nodes(root) -> int:
        best = 0
        for node in root.iter("node"):
            if node.get("class") == "android.webkit.WebView" and node.get("package") == PACKAGE:
                count = sum(1 for n in node.iter("node") if n is not node and (n.get("text") or n.get("content-desc")))
                best = max(best, count)
        return best

    def docs_tab(self, root):
        """Second tab of the main page (file, documents, plugins, tasks); the selected tab is not clickable."""
        tab = self.by_id(root, "tab")
        strip = tab.find("node") if tab is not None else None
        if strip is None:
            return None
        tabs = [n for n in strip.findall("node") if self.center(n)]
        tabs.sort(key=lambda n: self.center(n)[0])
        return tabs[1] if len(tabs) >= 4 else None

    def screenshot(self, name: str):
        data = self.dev.run("exec-out", "screencap -p", timeout=60, binary=True)
        (self.out / name).write_bytes(data)

    def open_docs(self, round_no: int, shot: bool) -> dict:
        result = {"round": round_no}
        since = self.dev.epoch()
        result["start"] = self.cold_start()
        time.sleep(3)
        root = self.dump_ui()
        tab = self.docs_tab(root) if root is not None else None
        if tab is None:
            # For example a system dialog over the app: keep what the screen showed.
            result["error"] = "documentation tab not found"
            result["screenTexts"] = ([n.get("text") for n in root.iter("node") if n.get("text")][:8]
                                     if root is not None else None)
            name = f"docs-round{round_no}.png"
            self.screenshot(name)
            result["screenshot"] = name
            result["crashes"] = self.crashes_since(since, f"docs-{round_no}")
            return result
        self.tap(tab)
        time.sleep(3)
        root = self.dump_ui()
        if root is not None and self.by_id(root, "offline_docs_switch_online") is not None:
            result["switchedToOnline"] = True
            self.tap(self.by_id(root, "offline_docs_switch_online"))
            time.sleep(2)
            root = self.dump_ui()
            positive = self.by_id(root, "md_buttonDefaultPositive") if root is not None else None
            if not self.tap(positive):
                result["error"] = "confirmation button not found"
        loaded_at = None
        nodes = 0
        begin = time.time()
        while time.time() - begin < self.args.docs_timeout:
            root = self.dump_ui()
            nodes = self.webview_text_nodes(root) if root is not None else 0
            if nodes >= 5:
                loaded_at = time.time() - begin
                break
            time.sleep(3)
        result["webViewTextNodes"] = nodes
        result["loaded"] = loaded_at is not None
        result["loadSeconds"] = round(loaded_at, 1) if loaded_at is not None else None
        if shot or loaded_at is None:
            name = f"docs-round{round_no}.png"
            self.screenshot(name)
            result["screenshot"] = name
        result["alive"] = self.alive()
        result["crashes"] = self.crashes_since(since, f"docs-{round_no}")
        if not result["alive"]:
            result["death"] = self.death_cause(since)
        return result

    def run_script(self, local: Path, result_name: str, timeout: int) -> dict | None:
        self.dev.shell(f"mkdir -p {DEVICE_DIR}")
        self.dev.run("push", str(local), f"{DEVICE_DIR}/{local.name}", timeout=120)
        self.dev.shell(f"rm -f {DEVICE_DIR}/{result_name}", check=False)
        self.dev.shell(f"am start -n {RUN_INTENT} -e path {DEVICE_DIR}/{local.name}")
        begin = time.time()
        while time.time() - begin < timeout:
            text = self.dev.shell(f"cat {DEVICE_DIR}/{result_name}", check=False).strip()
            if text.startswith("{"):
                try:
                    return json.loads(text)
                except json.JSONDecodeError:
                    pass
            time.sleep(2)
        return None

    # ---- steps ----

    def step_info(self):
        page = self.dev.shell("getconf PAGE_SIZE").strip()
        webview = ""
        for line in self.dev.shell("dumpsys webviewupdate", check=False).splitlines():
            if "Current WebView package" in line:
                webview = line.split(":", 1)[-1].strip()
                break
        info = {"pageSize": int(page) if page.isdigit() else page,
                "manufacturer": self.dev.prop("ro.product.manufacturer"), "model": self.dev.prop("ro.product.model"),
                "android": self.dev.prop("ro.build.version.release"), "sdk": self.sdk_int(),
                "build": self.dev.prop("ro.build.display.id"), "abi": self.dev.prop("ro.product.cpu.abi"),
                "webView": webview}
        self.receipt["info"] = info
        ok = info["pageSize"] == self.args.page_size
        self.report("info", ok, f"page size {info['pageSize']}, {info['manufacturer']} {info['model']}, Android "
                    f"{info['android']} (API {info['sdk']}), {info['build']}, ABI {info['abi']}, WebView {webview or '?'}")
        return ok

    def step_static(self):
        abi = self.receipt.get("info", {}).get("abi") or self.dev.prop("ro.product.cpu.abi")
        rows = [r for r in scan_alignment.scan_apk(self.args.release_apk) if r["abi"] == abi]
        bad = [r["entry"] for r in rows if not r["ok"]]
        self.receipt["static"] = {"abi": abi, "libraries": len(rows), "notAligned": bad,
                                  "aligns": sorted({r["elfAlign"] for r in rows if r["elfAlign"]})}
        ok = bool(rows) and not bad
        self.report("static", ok, f"{len(rows)} native libraries for {abi}, LOAD alignment "
                    f"{self.receipt['static']['aligns']}, not 16 KB aligned: {bad or 'none'}")
        return ok

    def step_fresh(self):
        self.uninstall()
        result = self.install(self.args.release_apk, replace=False)
        state = self.package_state()
        self.grant_basics()
        ok = (result == "Success" and state.get("versionCode") == self.release["versionCode"]
              and state.get("versionName") == self.release["versionName"])
        self.receipt["fresh"] = {"install": result, "state": state, "expected": self.release}
        self.report("fresh", ok, f"install {result}, versionName {state.get('versionName')}, versionCode "
                    f"{state.get('versionCode')} (APK {self.release['versionCode']}), ABI {state.get('primaryCpuAbi')}")
        return ok

    def step_cold(self):
        self.wake()
        rounds = []
        totals = {"host": 0, "hostJava": 0, "webview": 0, "other": 0, "hostInWebViewCode": 0}
        for i in range(1, self.args.cold_starts + 1):
            since = self.dev.epoch()
            start = self.cold_start()
            time.sleep(self.args.settle)
            entry = {"round": i, "start": start, "alive": self.alive(), "resumed": self.resumed()}
            entry["crashes"] = self.crashes_since(since, f"cold-{i}")
            if not entry["alive"]:
                entry["death"] = self.death_cause(since)
            for key in totals:
                totals[key] += entry["crashes"][key]
            rounds.append(entry)
            death = entry.get("death")
            print(f"  cold {i}/{self.args.cold_starts}: {start['status']} {start['totalMs']} ms, alive {entry['alive']}, "
                  f"resumed {entry['resumed']}, {self.crash_text(entry['crashes'])}"
                  f"{', killed by the low memory killer' if death and death['lowMemoryKiller'] else ''}", flush=True)
        times = sorted(r["start"]["totalMs"] for r in rounds if r["start"]["totalMs"] is not None)
        lmk = [r["round"] for r in rounds if r.get("death", {}).get("lowMemoryKiller")]
        # A low memory kill is the device running out of memory, not a crash: listed apart, not failed.
        failed = [r["round"] for r in rounds if r["start"]["status"] != "ok"
                  or (not r["alive"] or not r["resumed"]) and r["round"] not in lmk]
        self.receipt["cold"] = {"rounds": rounds, "totals": totals, "failedRounds": failed, "lowMemoryKillRounds": lmk}
        ok = not failed and totals["host"] == 0 and totals["webview"] == 0 and totals["hostJava"] == 0
        median = times[len(times) // 2] if times else None
        self.report("cold", ok, f"{len(rounds)} cold starts, failed rounds {failed or 'none'}, killed by the low memory "
                    f"killer {lmk or 'none'}, TotalTime median {median} ms (min {times[0] if times else None}, max "
                    f"{times[-1] if times else None}), {self.crash_text(totals)}")
        return ok

    def step_webview(self):
        self.wake()
        self.grant_basics()
        docs = []
        for i in range(1, self.args.docs_rounds + 1):
            entry = self.open_docs(i, shot=i in (1, self.args.docs_rounds))
            docs.append(entry)
            print(f"  docs {i}/{self.args.docs_rounds}: loaded {entry.get('loaded')} in {entry.get('loadSeconds')} s, "
                  f"switched {entry.get('switchedToOnline', False)}, alive {entry.get('alive')}, "
                  f"{self.crash_text(entry['crashes'])}{', ' + entry['error'] if entry.get('error') else ''}"
                  f"{', screen: ' + ' | '.join(entry['screenTexts']) if entry.get('screenTexts') else ''}", flush=True)
        scripts = []
        for i in range(1, self.args.script_webview_rounds + 1):
            since = self.dev.epoch()
            r = self.run_script(SCRIPT_DIR / "release_webview_check.js", "webview-result.json", 120)
            time.sleep(2)
            entry = {"round": i, "result": r, "crashes": self.crashes_since(since, f"script-webview-{i}")}
            scripts.append(entry)
            print(f"  script WebView {i}/{self.args.script_webview_rounds}: "
                  f"{'no result' if r is None else 'text ' + str(r.get('textLength')) + ', title ' + str(r.get('title')) + ', ' + str(r.get('ms')) + ' ms'}"
                  f", {self.crash_text(entry['crashes'])}", flush=True)
        self.dev.shell(f"am force-stop {PACKAGE}")
        crashes = {k: sum(e["crashes"][k] for e in docs + scripts) for k in ("host", "hostJava", "webview", "other", "hostInWebViewCode")}
        docs_ok = [e for e in docs if e.get("loaded")]
        first_switch_blank = bool(docs and docs[0].get("switchedToOnline") and not docs[0].get("loaded"))
        scripts_ok = [e for e in scripts if e["result"] and e["result"].get("textLength", 0) > 500]
        self.receipt["webview"] = {"docs": docs, "scripts": scripts, "crashes": crashes,
                                   "firstSwitchBlank": first_switch_blank}
        later_docs = docs[1:] if first_switch_blank else docs
        ok = (all(e.get("loaded") for e in later_docs) and len(scripts_ok) == len(scripts)
              and crashes["host"] == 0 and crashes["webview"] == 0 and crashes["hostJava"] == 0)
        self.report("webview", ok, f"documentation tab loaded {len(docs_ok)}/{len(docs)}"
                    f"{' (blank right after switching to online docs)' if first_switch_blank else ''}, script WebView "
                    f"{len(scripts_ok)}/{len(scripts)}, {self.crash_text(crashes)}")
        return ok

    def step_upgrade(self):
        if self.old is None:
            self.report("upgrade", False, "--old-apk not given")
            return False
        self.wake()
        rounds = []
        for i in range(1, self.args.upgrade_rounds + 1):
            entry = {"round": i}
            self.uninstall()
            entry["installOld"] = self.install(self.args.old_apk, replace=False)
            self.grant_basics()
            before = self.package_state()
            since = self.dev.epoch()
            entry["startOld"] = self.cold_start()
            time.sleep(self.args.settle)
            entry["aliveOld"] = self.alive()
            entry["crashesOld"] = self.crashes_since(since, f"upgrade-{i}-old")
            self.dev.shell(f"am force-stop {PACKAGE}")
            entry["installNew"] = self.install(self.args.release_apk, replace=True)
            after = self.package_state()
            since = self.dev.epoch()
            entry["startNew"] = self.cold_start()
            time.sleep(self.args.settle)
            entry["aliveNew"] = self.alive()
            entry["resumedNew"] = self.resumed()
            entry["crashesNew"] = self.crashes_since(since, f"upgrade-{i}-new")
            if not entry["aliveNew"]:
                entry["death"] = self.death_cause(since)
            entry["before"], entry["after"] = before, after
            entry["ok"] = (entry["installOld"] == "Success" and before.get("versionCode") == self.old["versionCode"]
                           and entry["installNew"] == "Success" and after.get("versionCode") == self.release["versionCode"]
                           and after.get("firstInstallTime") == before.get("firstInstallTime")
                           and after.get("lastUpdateTime") != before.get("lastUpdateTime")
                           and entry["startNew"]["status"] == "ok"
                           and (entry["aliveNew"] and entry["resumedNew"] or entry.get("death", {}).get("lowMemoryKiller"))
                           and not any(entry["crashesNew"][k] for k in ("host", "hostJava", "webview")))
            rounds.append(entry)
            print(f"  upgrade {i}/{self.args.upgrade_rounds}: {before.get('versionCode')} -> {after.get('versionCode')}, "
                  f"install {entry['installOld']} / {entry['installNew']}, first install time kept "
                  f"{after.get('firstInstallTime') == before.get('firstInstallTime')}, alive after upgrade "
                  f"{entry['aliveNew']}{' (low memory killer)' if entry.get('death', {}).get('lowMemoryKiller') else ''}, "
                  f"old build: {self.crash_text(entry['crashesOld'])}, release: {self.crash_text(entry['crashesNew'])}",
                  flush=True)
        self.receipt["upgrade"] = {"rounds": rounds}
        passed = sum(1 for r in rounds if r["ok"])
        ok = passed == len(rounds)
        self.report("upgrade", ok, f"{passed}/{len(rounds)} rounds {self.old['versionName']} ({self.old['versionCode']}) "
                    f"-> {self.release['versionName']} ({self.release['versionCode']})")
        return ok

    def step_basic(self):
        state = self.package_state()
        if not state:
            self.step_fresh()
        self.grant_basics()
        since = self.dev.epoch()
        r = self.run_script(SCRIPT_DIR / "release_basic_check.js", "basic-result.json", 150)
        crashes = self.crashes_since(since, "basic")
        self.receipt["basic"] = {"result": r, "crashes": crashes}
        if r is None:
            self.report("basic", False, f"no result within 150 s, {self.crash_text(crashes)}")
            return False
        items = r.get("items", {})
        for name, value in items.items():
            print(f"  {'PASS' if value.get('ok') else 'FAIL'} {name}: {value.get('value', value.get('error'))}", flush=True)
        ok = len(items) == 9 and not r.get("failed")
        self.report("basic", ok, f"{sum(1 for v in items.values() if v.get('ok'))}/{len(items)} items, "
                    f"{self.crash_text(crashes)}")
        return ok

    def run(self, steps):
        run_start_local = self.dev.local_time()
        self.receipt.setdefault("runs", []).append({"steps": steps, "deviceTime": run_start_local,
                                                    "releaseApk": self.args.release_apk.name,
                                                    "oldApk": self.args.old_apk.name if self.args.old_apk else None})
        self.dev.shell(f"mkdir -p {DEVICE_DIR}")
        results = {}
        for step in steps:
            try:
                results[step] = getattr(self, f"step_{step}")()
            except AdbError as e:
                results[step] = False
                self.report(step, False, f"adb error, connection lost? {e}")
                self.save()
                break
            self.receipt.setdefault("results", {})[step] = results[step]
            self.save()
            if step == "info" and not results[step] and not self.args.allow_page_size:
                print("Stopped: the page size is not the expected one (--allow-page-size to go on)", flush=True)
                break
        try:
            dropbox = self.dropbox_since(run_start_local)
            self.receipt.setdefault("dropbox", {})[run_start_local] = dropbox
            print("dropbox since " + run_start_local + ": "
                  + ", ".join(f"{tag} {len(hits)}" for tag, hits in dropbox.items()), flush=True)
            for tag, hits in dropbox.items():
                for hit in hits:
                    print(f"  {tag} {hit}", flush=True)
        except AdbError as e:
            print(f"dropbox not read: {e}", flush=True)
        self.dev.shell(f"rm -rf {DEVICE_DIR}", check=False)
        self.save()
        print(("ALL PASS" if results and all(results.values()) and len(results) == len(steps) else "NOT ALL PASS")
              + f" ({', '.join(f'{k} {v}' for k, v in results.items())}); receipt {self.receipt_path}", flush=True)
        return 0 if results and all(results.values()) and len(results) == len(steps) else 1


def main():
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("serial", help="adb serial, for example localhost:<port> of the Remote Test Lab proxy")
    parser.add_argument("--release-apk", type=Path, required=True, help="release APK for the device ABI")
    parser.add_argument("--old-apk", type=Path, help="APK of the previous release for the upgrade step")
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--steps", default=",".join(STEPS), help=f"comma separated, from {', '.join(STEPS)}")
    parser.add_argument("--page-size", type=int, default=16384)
    parser.add_argument("--allow-page-size", action="store_true", help="go on when the page size differs (rehearsal)")
    parser.add_argument("--cold-starts", type=int, default=20)
    parser.add_argument("--docs-rounds", type=int, default=5)
    parser.add_argument("--docs-timeout", type=int, default=45, help="seconds for the documentation to show text")
    parser.add_argument("--script-webview-rounds", type=int, default=3)
    parser.add_argument("--upgrade-rounds", type=int, default=5)
    parser.add_argument("--settle", type=int, default=6, help="seconds the app runs after each start")
    parser.add_argument("--adb", default="adb")
    parser.add_argument("--verbose", action="store_true", help="print every shell command")
    args = parser.parse_args()
    steps = [s.strip() for s in args.steps.split(",") if s.strip()]
    unknown = [s for s in steps if s not in STEPS]
    if unknown:
        parser.error(f"unknown steps: {unknown}")
    raise SystemExit(Check(args).run(steps))


if __name__ == "__main__":
    main()
