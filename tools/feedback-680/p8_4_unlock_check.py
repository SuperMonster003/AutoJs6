"""Emulator check of the precise restricted settings check and the one-tap unlock (docs/feedback-680/ROADMAP.md P8.4).

Usage: py -3.12 -I -u tools/feedback-680/p8_4_unlock_check.py -s SERIAL --apk PATH [--skip-baseline] [--root-shizuku]
       [--shots DIR]

Emulators only (the script taps system pages, like p8_restricted_settings_check.py whose helpers it reuses). The APK is
a debug host built with P8.4 (signed like the host installed on the emulator). Shizuku must be installed and AutoJs6
authorized in it beforehand (the authorization dialog is the maintainer's to confirm); the script starts and stops the
Shizuku server through adb itself. Steps, one line each with PASS / FAIL and the key values (no screen text):
  P0  preconditions (info): host versionCode, Shizuku server uid, whether su is executable for apps
  B1  Shizuku server stopped (no precise channel), sideload: packageSource 3 and the switch restricted
  B2  the round trip of P8 R2 (tap the AutoJs6 entry, come back): the guide inferred from the install source shows,
      without an unlock button (the behavior of P8)
  U1  Shizuku server started, sideload again (new period): restricted, and AutoJs6 sees Shizuku as operational
  U2  the same round trip: the verified guide shows with "Unlock with Shizuku"; the line says how long it took
  U3  tapping it lifts the restriction (appop allow) and turns the service on (enabled and bound) while AutoJs6 stays
      in front (no system page); the line says how long it took
  U4  service off, a new period through adb install -r with the switch not restricted (set to allow through adb when
      the reinstall restricted it again): the round trip must not show the guide, although the install source alone
      would (packageSource 0 / 1)
  R1-R3 (with --root-shizuku) U1 - U3 again with the Shizuku server running as root (adb root), the setup of a rooted
      device; the app-level Root channel (su) cannot be reached on the emulator images (su is root:shell 4750)
At the end the service is turned off, the Shizuku server left running as shell, adb unrooted and the files pushed by the
script deleted; the installed host stays.
zh-CN: 模拟器上检查 P8.4 精确判断与一键解除; 验证时 B1 - B2, U1 - U4 (以及 --root-shizuku 时的 R1 - R3) 须全部 PASS.
"""
import argparse
import pathlib
import re
import shlex
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1] / "memory"))

from p8_restricted_settings_check import (  # noqa: E402
    GUIDE_TITLE, REMOTE_APK, SETTINGS, Check, any_case, strings,
)
from ui_leak_walk import PACKAGE, WalkError, log  # noqa: E402

SHIZUKU = "moe.shizuku.privileged.api"
UNLOCK_BUTTON = any_case({t.replace("%1$s", "Shizuku") for t in strings("dialog_button_a11y_restricted_settings_unlock")})
STATE_FILE = "files/p8_4_state.txt"
# Written by a script run in the host: whether Shizuku is operational for AutoJs6 and whether su is executable for it.
# zh-CN: 在宿主内运行的脚本写出 Shizuku 对 AutoJs6 是否可用, 以及 su 对它是否可执行.
STATE_SCRIPT = (
    "var w = org.autojs.autojs.runtime.api.WrappedShizuku.INSTANCE;"
    "var su = new java.io.File('/system/xbin/su');"
    "files.write(context.getFilesDir() + '/p8_4_state.txt',"
    " 'shizuku=' + w.isOperational() + ' su=' + (su.exists() && su.canExecute()));"
)


class UnlockCheck(Check):

    # Shizuku server. zh-CN: Shizuku 服务端.

    def server(self):
        """(user, pid) of the running Shizuku server, or None. zh-CN: 正在运行的 Shizuku 服务端的用户与 pid."""
        for line in self.dev.shell("ps -A -o USER,PID,NAME").splitlines():
            parts = line.split()
            if len(parts) == 3 and parts[2] == "shizuku_server":
                return parts[0], parts[1]
        return None

    def stop_server(self):
        found = self.server()
        if found is not None:
            self.dev.shell(f"kill {found[1]}")
            for _ in range(10):
                time.sleep(0.5)
                if self.server() is None:
                    break
        return self.server() is None

    def start_server(self):
        """Starts the server as the current adb user (shell, or root after adb root). zh-CN: 以当前 adb 身份启动服务端."""
        if self.server() is not None:
            return True
        path = self.dev.shell(f"pm path {SHIZUKU}").strip().removeprefix("package:")
        if not path:
            raise WalkError("Shizuku is not installed")
        abi = "x86_64" if "x86_64" in self.dev.prop("ro.product.cpu.abilist") else "arm64"
        self.dev.shell(shlex.quote(path.rsplit("/", 1)[0] + f"/lib/{abi}/libshizuku.so") + " >/dev/null 2>&1")
        for _ in range(20):
            time.sleep(0.5)
            if self.server() is not None:
                return True
        return False

    def adb_root(self, on):
        self.dev.adb("root" if on else "unroot", timeout=60)
        time.sleep(3)
        self.dev.adb("wait-for-device", timeout=60)
        for _ in range(30):
            if self.dev.shell("getprop sys.boot_completed").strip() == "1" and ("uid=0" in self.dev.shell("id")) == on:
                return True
            time.sleep(1)
        return False

    # Host state. zh-CN: 宿主状态.

    def host_state(self, timeout=15.0):
        """{'shizuku': bool, 'su': bool} read in the host; the Shizuku binder arrives a moment after a process start, so
        a false answer is asked again until [timeout]. zh-CN: 在宿主内读取; 进程启动后 Shizuku binder 稍后才到, 故重试."""
        self.start_main()
        deadline = time.time() + timeout
        state = {}
        while True:
            self.dev.shell(f"run-as {PACKAGE} rm -f {STATE_FILE}")
            self.run_script(STATE_SCRIPT)
            for _ in range(10):
                time.sleep(0.5)
                out = self.dev.shell(f"run-as {PACKAGE} cat {STATE_FILE} 2>/dev/null")
                if "shizuku=" in out:
                    state = dict(kv.split("=", 1) for kv in out.split())
                    break
            if state.get("shizuku") == "true" or time.time() >= deadline:
                return {k: v == "true" for k, v in state.items()}
            time.sleep(1.5)

    def host_pid(self):
        return self.dev.shell(f"pidof {PACKAGE}").strip()

    def start_main(self):
        super().start_main()
        self.started_pid = self.host_pid()

    def died_away(self):
        """Whether the host process was replaced since [start_main]: the arming of the guide lives in memory and is lost
        then (seen on AVD_API_36.1_16K, where the low memory killer ends the WebView renderer of the host while the system
        page is in front and Chromium then ends the host). zh-CN: 宿主进程自 start_main 后是否已被替换: 引导的布防状态在内存中,
        此时丢失 (AVD_API_36.1_16K 上见过: 系统页在前台时低内存回收结束宿主的 WebView 渲染进程, Chromium 随即结束宿主)."""
        return self.host_pid() != getattr(self, "started_pid", "")

    def versioncode(self):
        return (self.package_line("versionCode").split() or ["none"])[0]

    # Steps. zh-CN: 步骤.

    def baseline(self):
        stopped = self.stop_server()
        installed = self.sideload()
        source, mode = self.package_line("packageSource"), self.appop()
        forced = ""
        if not self.restricted(mode):
            # Same as the U round: an earlier allow survives an update on Android 15+. zh-CN: 同 U 轮, Android 15+ 上更新保留之前的允许.
            self.restrict()
            forced = f" (the update left {mode}, restricted through adb: {self.appop()})"
        self.record("B1", stopped and installed and source == "3" and self.restricted(self.appop()),
                    f"server stopped={stopped} sideloaded={installed} packageSource={source} appop={mode}{forced}")
        refused = self.round_trip(tap_entry=True)
        start = time.time()
        shown = self.guide_shown(8)
        after = time.time() - start
        unlock = self.dev.find(text=UNLOCK_BUTTON, fresh=False) is not None
        self.record("B2", shown and not unlock,
                    f"system refused the entry={refused}, guide shown={shown} after {after:.1f} s, unlock button={unlock}, "
                    f"host died while away={self.died_away()}")
        self.dismiss_guide()
        self.dev.home()

    def unlock_round(self, prefix):
        """U1 - U3 (or R1 - R3): a new period, the verified guide, the one-tap unlock. zh-CN: 新周期, 核实后的引导, 一键解除."""
        dev = self.dev
        self.disable_service()
        installed = self.sideload()
        source, mode = self.package_line("packageSource"), self.appop()
        forced = ""
        if not self.restricted(mode):
            # An update from a file keeps an earlier allow on Android 15+ (P8 R7). zh-CN: Android 15+ 上从文件更新保留之前的允许.
            self.restrict()
            forced = f" (the update left {mode}, restricted through adb: {self.appop()})"
        state = self.host_state()
        server = self.server()
        self.record(f"{prefix}1", installed and self.restricted(self.appop()) and state.get("shizuku", False),
                    f"server={server[0] if server else None} sideloaded={installed} packageSource={source} appop={mode}"
                    f"{forced} shizuku operational in host={state.get('shizuku')}")
        refused = self.round_trip(tap_entry=True)
        start = time.time()
        button = dev.wait(12, text=UNLOCK_BUTTON)
        after = time.time() - start
        title = dev.find(text=GUIDE_TITLE, fresh=False) is not None
        self.record(f"{prefix}2", button is not None and title,
                    f"system refused the entry={refused}, guide title={title}, unlock button={button is not None} "
                    f"after {after:.1f} s, host died while away={self.died_away()}")
        if button is None:
            self.dismiss_guide()
            dev.home()
            return
        dev.tap_node(button, pause=0.5)
        start = time.time()
        enabled = bound = False
        while time.time() - start < 25:
            enabled, bound = self.service_enabled(), self.service_bound()
            if enabled and bound:
                break
            time.sleep(0.5)
        took = time.time() - start
        time.sleep(1.5)
        front = self.front_package()
        mode = self.appop()
        self.record(f"{prefix}3", mode == "allow" and enabled and bound and front == PACKAGE,
                    f"appop={mode} enabled={enabled} bound={bound} after {took:.1f} s, front={front}")
        dev.home()

    def cleared_round(self):
        """U4: the precise answer "not restricted" overrides the install source. zh-CN: 精确结果 "未受限" 优先于安装来源."""
        dev = self.dev
        self.disable_service()
        before = self.package_line("lastUpdateTime")
        dev.adb("install", "-r", str(self.apk), timeout=300)
        moved = self.package_line("lastUpdateTime") not in ("", before)
        mode = self.appop()
        forced = ""
        if mode != "allow":
            dev.shell(f"cmd appops set {PACKAGE} ACCESS_RESTRICTED_SETTINGS allow")
            forced = f" (reinstall left {mode}, set to allow through adb)"
        source = self.package_line("packageSource")
        state = self.host_state()
        self.round_trip(tap_entry=False)
        start = time.time()
        shown = self.guide_shown(8)
        died = self.died_away()
        ok = not died and moved and source in ("0", "1") and state.get("shizuku", False) and not shown
        self.record("U4", ok, f"reinstalled={moved} packageSource={source} appop={self.appop()}{forced} "
                              f"shizuku operational in host={state.get('shizuku')} guide shown={shown} host died while away={died}"
                              + (f" after {time.time() - start:.1f} s" if shown else ""))
        if shown:
            self.dismiss_guide()
        dev.home()

    def run_all(self, skip_baseline, root_shizuku):
        dev = self.dev
        dev.adb("push", str(self.apk), REMOTE_APK, timeout=300)
        dev.shell(f"pm grant {PACKAGE} android.permission.POST_NOTIFICATIONS")
        self.disable_service()
        if not self.start_server():
            raise WalkError("the Shizuku server does not start")
        state = self.host_state()
        server = self.server()
        log(f"P0 INFO: device {dev.serial} sdk={self.sdk} host={self.versioncode()} server={server[0] if server else None} "
            f"shizuku operational in host={state.get('shizuku')} su executable for apps={state.get('su')}")
        if not state.get("shizuku"):
            raise WalkError("AutoJs6 is not authorized in Shizuku (the maintainer confirms that dialog)")
        if not skip_baseline:
            self.baseline()
        if not self.start_server():
            raise WalkError("the Shizuku server does not start")
        self.unlock_round("U")
        self.cleared_round()
        if root_shizuku:
            self.stop_server()
            if not self.adb_root(True):
                raise WalkError("adb root failed")
            if not self.start_server():
                raise WalkError("the Shizuku server does not start as root")
            self.unlock_round("R")

    def cleanup_all(self):
        dev = self.dev
        try:
            dev.home()
            self.disable_service()
            if "uid=0" in dev.shell("id"):
                self.stop_server()
                self.adb_root(False)
            self.start_server()
            dev.shell(f"run-as {PACKAGE} rm -f {STATE_FILE}")
            dev.shell(f"am force-stop {SETTINGS}")
        finally:
            self.cleanup()


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--apk", required=True, type=pathlib.Path)
    parser.add_argument("--skip-baseline", action="store_true", help="skip B1 / B2")
    parser.add_argument("--root-shizuku", action="store_true", help="also R1 - R3 with the Shizuku server as root")
    parser.add_argument("--shots", type=pathlib.Path, help="directory for screenshots of failed steps")
    args = parser.parse_args()
    if not args.serial.startswith("emulator-"):
        sys.exit("emulators only: this script taps system pages")
    if not args.apk.is_file():
        sys.exit(f"no such APK: {args.apk}")
    check = UnlockCheck(args.serial, args.apk, args.shots)
    try:
        check.run_all(args.skip_baseline, args.root_shizuku)
    except WalkError as e:
        log(f"ABORT: {e}")
        check.results.append(("abort", False))
    finally:
        check.cleanup_all()
    failed = [item for item, ok in check.results if not ok]
    log(f"SUMMARY {'PASS' if not failed else 'FAIL'}: {len(check.results) - len(failed)} / {len(check.results)}"
        + (f", failed {' '.join(failed)}" if failed else ""))
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
