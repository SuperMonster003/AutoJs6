"""Device check of the drawer "Server mode" switch (docs/feedback-680/ROADMAP.md P7, F19).

Usage: py -3.12 -I -u tools/feedback-680/server_mode_switch_check.py -s SERIAL --case CASE [--watch 6] [--shots DIR]

Each case stops the host, prepares the state below, starts MainActivity, opens the drawer and taps the switch of the
"Server mode" row (AutoJs6's own switch; windows of other apps are never tapped). For --watch seconds it then samples the
switch, the front window (the system permission request is another app), an AutoJs6 dialog (by its title resource),
a toast window and port 7347 (LISTEN in /proc/net/tcp*), and counts the logcat lines of the P7Probe tag (probe builds).
  normal    the permission granted or not required: the tap must turn the server on, a second tap must turn it off
  h1        API 37, ACCESS_LOCAL_NETWORK revoked: the tap must reach the system request or an AutoJs6 dialog; on an
            emulator the script then grants the permission with pm grant and closes the request with BACK, and the
            server must start (a real device waits for the maintainer)
  h1-fixed  API 37, revoked and user-fixed (the system refuses at once): the tap must show the AutoJs6 dialog about the
            local network permission, the switch must be off afterwards and the last error row of the server mode
            manager must name the permission
  h2        port 7347 held by a shell listener: the tap must show the "port in use" dialog; after the listener ends,
            the dialog's positive button (Retry) must start the server and turn the switch on
  h3        probe build: files/p7-nsd-throw present, LAN discovery on: the tap must still start the server
  h4        restore on launch on, server left on, permission revoked: cold start, tap at once, then tap again; neither
            tap may end silently (off with no request, dialog or toast)
  perm-item API 37, revoked: tap the server mode switch, close what it opens, then tap the switch of the drawer row
            "Local network permission"; that tap must reach the system request or an AutoJs6 dialog
  flip      the server on: tap off and on again within 0.3 s; the server must listen afterwards
The preferences changed for a case are written back at the end. Prints one line per observation and PASS / FAIL against
the fixed behaviour; screen text is not printed (dialogs are named by their string resource).
zh-CN: 抽屉 "服务端模式" 开关的设备检查 (feedback-680 P7): 复现 (P7.1) 时 FAIL 即表示问题仍在, 验证 (P7.3) 时须全部 PASS.
"""
import argparse
import pathlib
import re
import subprocess
import sys
import threading
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1] / "memory"))

import xml.etree.ElementTree as ElementTree  # noqa: E402

from ui_leak_walk import App, Device, PACKAGE, RES, WalkError, Walker, label, log  # noqa: E402

PORT = 7347
PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
PREFS = "shared_prefs/org.autojs.autojs6_preferences.xml"
TMP_PREFS = "/data/local/tmp/aj6-p7-prefs.xml"
NSD_PROBE = "files/p7-nsd-throw"
KEYS = {
    "restore": "key_$_server_mode_restore_on_launch",
    "lan": "key_$_server_mode_lan_discovery",
    "closed": "key_$_server_socket_normally_closed",
}
DIALOGS = (
    "text_server_mode_needs_local_network_permission", "text_server_mode_port_in_use", "text_server_mode_start_failed",
    "text_server_mode_stopped", "text_local_network_permission",
)
CASES = ("normal", "h1", "h1-fixed", "h2", "h3", "h4", "perm-item", "flip")


_SERVER_MODE_STRINGS = {}


def _server_mode_strings():
    """The strings of strings_server_mode.xml (every language); ui_leak_walk reads strings.xml only."""
    if not _SERVER_MODE_STRINGS:
        for values in sorted(RES.glob("values*/strings_server_mode.xml")):
            for e in ElementTree.parse(values).getroot().iter("string"):
                text = "".join(e.itertext()).strip().replace("\\'", "'").replace('\\"', '"')
                _SERVER_MODE_STRINGS.setdefault(e.get("name"), set()).add(text)
    return _SERVER_MODE_STRINGS


def safe_label(name):
    try:
        return label(name)
    except KeyError:
        return frozenset(_server_mode_strings().get(name, ()))


def matches(text, templates):
    """Whether [text] is one of [templates], with %1$d / %1$s placeholders standing for any text."""
    for t in templates:
        pattern = re.escape(t)
        pattern = re.sub(r"%(?:\d+\\\$)?[ds]", ".+", pattern)
        if re.fullmatch(pattern, text or ""):
            return True
    return False


class Check:
    def __init__(self, dev, app, walker, args):
        self.dev, self.app, self.w, self.args = dev, app, walker, args
        self.failures = 0
        self.sdk = int(dev.prop("ro.build.version.sdk") or 0)
        self.emulator = args.serial.startswith("emulator-")
        self.shots = pathlib.Path(args.shots) if args.shots else None
        self.shot_no = 0

    # ---------------------------------------------------------------------------------------------------- device state

    def listening(self):
        out = self.dev.shell("cat /proc/net/tcp /proc/net/tcp6")
        for line in out.splitlines():
            parts = line.split()
            if len(parts) > 7 and parts[1].endswith(f":{PORT:04X}") and parts[3] == "0A":
                return "app" if parts[7] != "2000" else "shell"
        return "no"

    def permission(self):
        out = self.dev.shell(f"dumpsys package {PACKAGE} | grep '{PERMISSION}: granted'")
        m = re.search(r"granted=(\w+), flags=\[([^\]]*)\]", out)
        return (m.group(1), m.group(2).strip()) if m else ("n/a", "")

    def prefs(self):
        return self.app.run_as(f"cat {PREFS}")

    def write_prefs(self, xml):
        self.dev.shell(f"am force-stop {PACKAGE}")
        time.sleep(1)
        # adb exec-in drops stdin on some devices, hence the copy through /data/local/tmp and a pipe into run-as.
        local = pathlib.Path(self.args.work) / "p7-prefs.xml"
        local.write_bytes(xml.encode("utf-8"))
        self.dev.adb("push", str(local), TMP_PREFS, check=True)
        self.dev.shell(f"test -s {TMP_PREFS} && cat {TMP_PREFS} | run-as {PACKAGE} sh -c 'cat > {PREFS}'")
        self.dev.shell(f"rm -f {TMP_PREFS}")
        local.unlink()
        if self.prefs() != xml:
            raise WalkError("the preferences on the device differ from the text just written")

    def set_bools(self, values):
        xml = self.prefs()
        if "<map" not in xml:
            raise WalkError("cannot read the default preferences through run-as")
        for key, value in values.items():
            name = KEYS[key]
            entry = f'<boolean name="{name}" value="{"true" if value else "false"}" />'
            pattern = re.compile(rf'<boolean name="{re.escape(name)}" value="(true|false)" />')
            xml = pattern.sub(entry, xml) if pattern.search(xml) else xml.replace("</map>", f"    {entry}\n</map>")
        self.write_prefs(xml)

    def device_time(self):
        return self.dev.shell("date '+%m-%d %H:%M:%S.000'").strip()

    def probe_lines(self, since):
        """(toggle failures logged by the probe build, uncaught exceptions of the host, first exception, its thread)."""
        out = self.dev.adb("logcat", "-d", "-T", since, "-s", "P7Probe:W", "CrashHandler:E", "AndroidRuntime:E",
                           timeout=60).stdout
        toggles = sum("failed on " in x for x in out.splitlines())
        uncaught = sum("CrashHandler: Uncaught Exception" in x or "AndroidRuntime: FATAL" in x for x in out.splitlines())
        found = re.findall(r"((?:java|kotlin|io\.reactivex)\.[\w.]*\.[A-Z]\w*(?:Exception|Error))(?::[ \t]*([^\r\n]{0,90}))?", out)
        details = []
        for name, message in found:
            item = f"{name}: {message.strip()}"[:120]
            if item not in details and len(details) < 4:
                details.append(item)
        thread = re.search(r"failed on (\S+)", out)
        return toggles, uncaught, details, (thread.group(1) if thread else "")

    def toast(self):
        out = self.dev.shell("dumpsys window windows | grep -ciE 'toast'").strip()
        return out.isdigit() and int(out) > 0

    # ---------------------------------------------------------------------------------------------------------- the UI

    def server_switch(self, row="text_server_mode"):
        """The switch of the drawer row titled by the string resource [row] (the server mode row by default)."""
        self.w.open_drawer()
        title = self.w.scroll_to("drawer_menu", rid="title", text=label(row))
        switches = [n for n in self.dev.find_all(rid="sw", fresh=False) if n.bounds[1] <= title.center[1] <= n.bounds[3] + 40]
        if not switches:
            raise WalkError(f"the switch of the {row} row was not found")
        return min(switches, key=lambda n: abs(n.center[1] - title.center[1]))

    def dialog(self, nodes):
        title = next((n for n in nodes if n.rid.endswith("/md_title") and n.pkg == PACKAGE), None)
        if title is None:
            return ""
        for name in DIALOGS:
            if matches(title.text, safe_label(name)):
                return name
        return "other"

    def switch_state(self):
        """The checked state of the server mode switch on the screen now (the drawer open, no dialog), or None."""
        try:
            return self.server_switch().checked
        except WalkError:
            return None

    def manager_last_error(self):
        """Opens the server mode manager (long press on the row title) and returns the reason in its last error row."""
        self.w.open_drawer()
        title = self.w.scroll_to("drawer_menu", rid="title", text=label("text_server_mode"))
        self.dev.long_press(title)
        nodes = self.dev.dump()
        self.shot("manager")
        texts = [n.text for n in nodes if n.pkg == PACKAGE and n.text]
        heading = safe_label("text_last_error")
        found = ""
        for i, text in enumerate(texts):
            if text in heading or any(text.startswith(h + ":") for h in heading):
                rest = text.split(":", 1)[1].strip() if ":" in text else (texts[i + 1] if i + 1 < len(texts) else "")
                found = next((name for name in DIALOGS if any(rest.startswith(t.split("%")[0].strip()) for t in safe_label(name))), "other")
                break
        self.dev.back(pause=1.0)
        return found

    def shot(self, tag):
        if self.shots is not None:
            self.shot_no += 1
            self.dev.screenshot(self.shots / f"{self.args.case}-{self.shot_no:02d}-{tag}.png")

    def tap_and_watch(self, tag, watch=None, stop_on_foreign=True, row="text_server_mode"):
        """Taps the switch of [row] (server mode by default) and samples what follows; returns a dict of the observations."""
        sw = self.server_switch(row)
        before = sw.checked
        self.dev.tap_node(sw, pause=0.2)
        seen = {"before": before, "foreign": "", "dialog": "", "toast": False, "states": []}
        deadline = time.time() + (watch or self.args.watch)

        def poll_toast():
            # A short toast lasts about 2 s, less than two window dumps, so it is polled on its own.
            while time.time() < deadline + 1 and not seen["toast"]:
                seen["toast"] = self.toast()
                if seen["toast"]:
                    self.shot(f"{tag}-toast")
                time.sleep(0.25)

        poller = threading.Thread(target=poll_toast, daemon=True)
        poller.start()
        while time.time() < deadline:
            pkg, act = self.dev.top()
            if pkg and pkg != PACKAGE and pkg != "com.android.systemui":
                seen["foreign"] = f"{pkg}/{act.rsplit('.', 1)[-1]}"
                self.shot(f"{tag}-foreign")
                if stop_on_foreign:
                    break
            nodes = self.dev.dump()
            name = self.dialog(nodes)
            if name and not seen["dialog"]:
                seen["dialog"] = name
                self.shot(f"{tag}-dialog")
            sw_now = next((n for n in nodes if n.rid.endswith("/sw") and abs(n.center[1] - sw.center[1]) < 40), None)
            if sw_now is not None:
                seen["states"].append(sw_now.checked)
            if name:
                break
            time.sleep(0.3)
        poller.join(timeout=3)
        seen["after"] = seen["states"][-1] if seen["states"] else None
        seen["port"] = self.listening()
        return seen

    def report(self, step, seen, ok):
        states = "".join("1" if s else "0" for s in seen["states"])
        log(f"{'PASS' if ok else 'FAIL'} {self.args.case}/{step}: switch {int(bool(seen['before']))}->"
            f"{'?' if seen['after'] is None else int(seen['after'])} (samples {states or '-'}), "
            f"system request {seen['foreign'] or 'no'}, dialog {seen['dialog'] or 'no'}, toast {'yes' if seen['toast'] else 'no'}, "
            f"port {seen['port']}")
        if not ok:
            self.failures += 1

    def probe_report(self, since):
        toggles, uncaught, details, thread = self.probe_lines(since)
        log(f"INFO log: {toggles} toggle failure(s){' on ' + thread if thread else ''}, {uncaught} uncaught"
            f"{''.join('; ' + d for d in details)}")

    def start(self, cold=True):
        self.app.start_main(cold=cold)
        self.w.main()

    def stop_server(self):
        self.set_bools({"closed": True})

    # ---------------------------------------------------------------------------------------------------------- cases

    def case_normal(self):
        self.stop_server()
        if self.sdk >= 37:
            self.dev.shell(f"pm grant {PACKAGE} {PERMISSION}")
        self.start()
        on = self.tap_and_watch("on", watch=4)
        self.report("on", on, on["port"] == "app" and on["after"] is True and not on["dialog"])
        off = self.tap_and_watch("off", watch=3)
        self.report("off", off, off["port"] == "no" and off["after"] is False)

    def case_h1(self, fixed=False):
        if self.sdk < 37:
            log("SKIP h1: API < 37 (no local network permission)")
            return
        self.stop_server()
        self.dev.shell(f"pm revoke {PACKAGE} {PERMISSION}")
        self.dev.shell(f"pm clear-permission-flags {PACKAGE} {PERMISSION} user-set user-fixed")
        if fixed:
            self.dev.shell(f"pm set-permission-flags {PACKAGE} {PERMISSION} user-set user-fixed")
        granted, flags = self.permission()
        log(f"INFO permission granted={granted} flags=[{flags}]")
        self.start()
        since = self.device_time()
        seen = self.tap_and_watch("tap")
        if fixed:
            visible = seen["dialog"] == "text_server_mode_needs_local_network_permission"
        else:
            visible = bool(seen["foreign"] or seen["dialog"])
        self.report("tap", seen, visible)
        self.probe_report(since)
        if fixed and seen["dialog"]:
            self.dev.back(pause=1.5)
            state = self.switch_state()
            log(f"{'PASS' if state is False else 'FAIL'} h1-fixed/switch-after-dialog: switch {state}")
            self.failures += state is not False
            reason = self.manager_last_error()
            ok = reason == "text_server_mode_needs_local_network_permission"
            log(f"{'PASS' if ok else 'FAIL'} h1-fixed/manager-last-error: {reason or 'no row'}")
            self.failures += not ok
            if self.emulator:
                self.authorize_opens_app_info()
        if seen["foreign"] and not fixed:
            if self.emulator:
                self.dev.shell(f"pm grant {PACKAGE} {PERMISSION}")
                self.dev.key("KEYCODE_BACK", pause=3)
                port = self.listening()
                log(f"{'PASS' if port == 'app' else 'FAIL'} h1/granted-then-closed: port {port}")
                self.failures += port != "app"
            else:
                log("HUMAN: the system permission request is shown; allow it on the phone")
                self.app.check_foreign_window()
                time.sleep(3)
                port = self.listening()
                log(f"{'PASS' if port == 'app' else 'FAIL'} h1/after-maintainer: port {port}")
                self.failures += port != "app"
        self.dev.shell(f"pm clear-permission-flags {PACKAGE} {PERMISSION} user-set user-fixed")

    def authorize_opens_app_info(self):
        """h1-fixed on the emulator: "Authorize" opens the app info page when the system no longer asks; once granted, the switch starts the server."""
        seen = self.tap_and_watch("again")
        if seen["dialog"] != "text_server_mode_needs_local_network_permission":
            log(f"FAIL h1-fixed/authorize: the second tap showed {seen['dialog'] or 'no dialog'}")
            self.failures += 1
            return
        button = self.dev.find(rid="md_buttonDefaultPositive")
        if button is None:
            log("FAIL h1-fixed/authorize: no positive button")
            self.failures += 1
            return
        self.dev.tap_node(button, pause=2.5)
        pkg, act = self.dev.top()
        self.shot("authorize-opened")
        ok = bool(pkg) and pkg != PACKAGE
        log(f"{'PASS' if ok else 'FAIL'} h1-fixed/authorize-opens: {pkg + '/' + act.rsplit('.', 1)[-1] if pkg else 'nothing'}")
        self.failures += not ok
        # On a phone the maintainer allows it on that page (which also clears the fixed denial); on the emulator adb does both.
        # zh-CN: 真机上由维护者在该页允许 (同时清除固定拒绝); 模拟器上由 adb 完成这两步.
        self.dev.shell(f"pm clear-permission-flags {PACKAGE} {PERMISSION} user-set user-fixed")
        self.dev.shell(f"pm grant {PACKAGE} {PERMISSION}")
        self.dev.key("KEYCODE_BACK", pause=2)
        if self.dev.top()[0] != PACKAGE:
            self.start(cold=False)
        after = self.tap_and_watch("after-grant", watch=4)
        self.report("after-grant", after, after["port"] == "app" and after["after"] is True and not after["dialog"])

    def case_h2(self):
        self.stop_server()
        if self.sdk >= 37:
            self.dev.shell(f"pm grant {PACKAGE} {PERMISSION}")
        holder = None
        try:
            for _ in range(3):
                holder = subprocess.Popen(["adb", "-s", self.args.serial, "shell", f"toybox nc -l -p {PORT}"],
                                          stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
                time.sleep(2)
                if self.listening() == "shell":
                    break
                holder.kill()
            else:
                raise WalkError("the shell listener could not take port 7347")
            log("INFO port held by: shell")
            self.start()
            since = self.device_time()
            seen = self.tap_and_watch("tap")
            # The dialog window hides the drawer from the dump, so the switch is read after Retry.
            # zh-CN: 对话框窗口使 dump 中看不到抽屉, 因此在 "重试" 之后读取开关.
            self.report("tap", seen, seen["dialog"] == "text_server_mode_port_in_use" and seen["port"] != "app")
            self.probe_report(since)
        finally:
            if holder is not None:
                holder.kill()
            self.dev.shell(f"pkill -f 'nc -l -p {PORT}'")
            time.sleep(1)
        if seen["dialog"]:
            retry = self.dev.find(rid="md_buttonDefaultPositive")
            if retry is not None:
                self.dev.tap_node(retry, pause=3)
                port = self.listening()
                state = self.switch_state()
                ok = port == "app" and state is True
                log(f"{'PASS' if ok else 'FAIL'} h2/retry: port {port}, switch {state}")
                self.failures += not ok

    def case_h3(self):
        self.stop_server()
        self.set_bools({"lan": True, "closed": True})
        if self.sdk >= 37:
            self.dev.shell(f"pm grant {PACKAGE} {PERMISSION}")
        self.app.run_as(f"touch {NSD_PROBE}")
        try:
            self.start()
            since = self.device_time()
            seen = self.tap_and_watch("tap", watch=4)
            self.report("tap", seen, seen["port"] == "app" and seen["after"] is True and not seen["dialog"])
            self.probe_report(since)
        finally:
            self.app.run_as(f"rm -f {NSD_PROBE}")

    def case_h4(self):
        if self.sdk < 37:
            log("SKIP h4: API < 37")
            return
        self.set_bools({"restore": True, "closed": False})
        self.dev.shell(f"pm revoke {PACKAGE} {PERMISSION}")
        self.dev.shell(f"pm clear-permission-flags {PACKAGE} {PERMISSION} user-set user-fixed")
        since = self.device_time()
        self.app.start_main(cold=True, timeout=25)
        log(f"INFO after cold start: port {self.listening()}")
        for step in ("tap1", "tap2"):
            seen = self.tap_and_watch(step)
            visible = bool(seen["foreign"] or seen["dialog"] or seen["toast"])
            self.report(step, seen, visible)
            if seen["foreign"]:
                self.dev.key("KEYCODE_BACK", pause=2)
                # Closing the request is a denial: AutoJs6 explains it in its own dialog.
                # zh-CN: 关闭申请即为拒绝: AutoJs6 用自己的对话框说明.
                after = self.dialog(self.dev.dump())
                log(f"INFO {step}: after the request was closed, dialog {after or 'no'}")
                if after:
                    self.dev.back(pause=1.5)
            elif seen["dialog"]:
                self.dev.back(pause=1.5)
        self.probe_report(since)

    def case_perm_item(self):
        if self.sdk < 37:
            log("SKIP perm-item: API < 37")
            return
        self.stop_server()
        self.dev.shell(f"pm revoke {PACKAGE} {PERMISSION}")
        self.dev.shell(f"pm clear-permission-flags {PACKAGE} {PERMISSION} user-set user-fixed")
        self.start()
        since = self.device_time()
        server = self.tap_and_watch("server")
        log(f"INFO perm-item/server: system request {server['foreign'] or 'no'}, dialog {server['dialog'] or 'no'}, port {server['port']}")
        if server["foreign"]:
            self.dev.key("KEYCODE_BACK", pause=2)
        if server["dialog"] or self.dialog(self.dev.dump()):
            self.dev.back(pause=1.5)
        item = self.tap_and_watch("item", row="text_local_network_permission")
        self.report("item", item, bool(item["foreign"] or item["dialog"]))
        if item["foreign"]:
            self.dev.key("KEYCODE_BACK", pause=2)
        elif item["dialog"]:
            self.dev.back(pause=1.5)
        self.probe_report(since)
        self.dev.shell(f"pm clear-permission-flags {PACKAGE} {PERMISSION} user-set user-fixed")

    def case_flip(self):
        self.stop_server()
        if self.sdk >= 37:
            self.dev.shell(f"pm grant {PACKAGE} {PERMISSION}")
        self.start()
        on = self.tap_and_watch("on", watch=3)
        self.report("on", on, on["port"] == "app")
        sw = self.server_switch()
        self.dev.tap_node(sw, pause=0.3)
        self.dev.tap_node(sw, pause=3)
        port = self.listening()
        states = [n.checked for n in self.dev.find_all(rid="sw") if abs(n.center[1] - sw.center[1]) < 40]
        log(f"{'PASS' if port == 'app' else 'FAIL'} flip/off-on: switch {states[-1] if states else '?'}, port {port}")
        self.failures += port != "app"


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--case", required=True, choices=CASES)
    parser.add_argument("--watch", type=float, default=6.0)
    parser.add_argument("--shots", help="save screenshots of system requests and dialogs here")
    parser.add_argument("--work", default=str(pathlib.Path(__file__).resolve().parent / "__pycache__"))
    args = parser.parse_args()
    pathlib.Path(args.work).mkdir(parents=True, exist_ok=True)

    dev = Device(args.serial)
    app = App(dev, None)
    check = Check(dev, app, Walker(dev, app, "/sdcard/Download"), args)
    saved = check.prefs()
    info = dev.shell(f"dumpsys package {PACKAGE}")
    code = re.search(r"versionCode=(\d+)", info)
    log(f"INFO device {dev.prop('ro.product.model')} API {check.sdk}, host versionCode {code.group(1) if code else '?'}")
    try:
        if args.case == "h1-fixed":
            check.case_h1(fixed=True)
        else:
            getattr(check, "case_" + args.case.replace("-", "_"))()
    except WalkError as e:
        log(f"FAIL {args.case}: {e}")
        check.failures += 1
    finally:
        if "<map" in saved:
            check.write_prefs(saved)
        dev.shell(f"am force-stop {PACKAGE}")
    log(f"{'PASS' if check.failures == 0 else 'FAIL'} {args.case}: {check.failures} failure(s)")
    return 1 if check.failures else 0


if __name__ == "__main__":
    sys.exit(main())
