"""Emulator check of the accessibility "restricted settings" guide (docs/feedback-680/ROADMAP.md P8, F20).

Usage: py -3.12 -I -u tools/feedback-680/p8_restricted_settings_check.py -s SERIAL --apk PATH [--fresh] [--skip-update]
       [--shots DIR]

Emulators only (the script taps system pages: the Files app, the package installer, the accessibility settings and App
info), so it refuses a serial that is not emulator-*. The APK is a debug host built with P8.2 (signed like the host
installed on the emulator). Steps, one line each with PASS / FAIL and the key values (no screen text):
  R1  sideload the APK through Files (Internal storage > Download) > package installer (--fresh uninstalls the host
      first): packageSource must be 3
      (LOCAL_FILE) and the accessibility switch restricted (appop deny on Android 13 / 14, default on Android 15+)
  R2  start MainActivity, run auto.launchSettings(), tap the AutoJs6 entry (the system refuses), come back: the guide
      dialog must show
  R3  the guide's "Open app info" button must open the App info page of AutoJs6
  R4  the same round trip again: the guide must not show again in the same restriction period
  R5  App info > More options > "Allow restricted settings" must lift the restriction (appop allow); when the menu does
      not offer it (seen on the AVD_API_33 image), the equivalent shell command is used and the line says so
  R6  the system switch of AutoJs6 must then turn the service on (Use AutoJs6 > Allow)
  R7  sideload the same APK again after the unlock (skipped with --skip-update): prints whether the update restricts
      the switch again (expected: again on Android 13 / 14, not on Android 15+)
  R8  a new period (the update of R7): the round trip of R2 without tapping the entry must show the guide again
      (skipped when the update of R7 was not installed)
  R9  restricted again (shell), WRITE_SECURE_SETTINGS granted: auto.start() must bind the service without the system
      switch
The guide counts as shown when it appears within 5 s of coming back; every guide is closed after its check.
At the end the service is turned off, WRITE_SECURE_SETTINGS revoked and the files pushed by the script deleted; the
installed host stays (use a -read-only emulator to drop it).
zh-CN: 模拟器上检查无障碍 "受限设置" 引导 (feedback-680 P8.3); 验证时 R1 - R6, R8, R9 须全部 PASS, R7 为观察项.
"""
import argparse
import pathlib
import re
import shlex
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1] / "memory"))

import xml.etree.ElementTree as ElementTree  # noqa: E402

from ui_leak_walk import DEVICE_DIR, Device, PACKAGE, RES, WalkError, log  # noqa: E402

MAIN = f"{PACKAGE}/org.autojs.autojs.ui.main.MainActivity"
RUNNER = f"{PACKAGE}/org.autojs.autojs.external.open.RunIntentActivity"
SERVICE = f"{PACKAGE}/org.autojs.autojs.core.accessibility.AccessibilityServiceUsher"
REMOTE_APK = "/sdcard/Download/aj6-p8.apk"
APK_NAME = REMOTE_APK.rsplit("/", 1)[-1]
DOWNLOAD_DIR_URI = "content://com.android.externalstorage.documents/document/primary%3ADownload"
SETTINGS = "com.android.settings"
WSS = "android.permission.WRITE_SECURE_SETTINGS"

# System texts of the en-US emulator images (AOSP Settings, DocumentsUI and PackageInstaller).
# zh-CN: en-US 模拟器镜像的系统文字 (AOSP 设置, 文件, 软件包安装程序).
INSTALL_BUTTON = re.compile(r"^(INSTALL|UPDATE|Install|Update)$")
INSTALLED = re.compile(r"App installed|Installed", re.I)
DONE_BUTTON = re.compile(r"^(DONE|Done)$")
UNKNOWN_SOURCE = re.compile(r"not allowed to install unknown apps", re.I)
SETTINGS_BUTTON = re.compile(r"^(SETTINGS|Settings)$")
ALLOW_SOURCE = re.compile(r"Allow from this source", re.I)
REFUSAL = re.compile(r"Restricted setting|denied access|currently unavailable", re.I)
CLOSE_BUTTON = re.compile(r"^(OK|Got it|Close|Cancel)$", re.I)
MORE_OPTIONS = re.compile(r"More options", re.I)
ALLOW_RESTRICTED = re.compile(r"Allow restricted settings", re.I)
USE_SERVICE = re.compile(r"^Use AutoJs6$")
ALLOW_BUTTON = re.compile(r"^(Allow|ALLOW)$")
APP_ENTRY = re.compile(r"^AutoJs6$")
SCAN_PROMPT = re.compile(r"^(Install anyway|INSTALL ANYWAY|Don't send|DON'T SEND|Install without scanning)$")
# The warning a first install from an unknown source shows ("Your phone and personal data are more vulnerable ...").
# zh-CN: 首次从未知来源安装时的风险提示.
CONTINUE_BUTTON = re.compile(r"^(Continue|CONTINUE)$")


def strings(name):
    """Every translation of [name] in strings_a11y_restricted_settings.xml. zh-CN: 该资源在各语言中的文字."""
    found = set()
    for path in RES.glob("values*/strings_a11y_restricted_settings.xml"):
        for e in ElementTree.parse(path).getroot().iter("string"):
            if e.get("name") == name:
                found.add("".join(e.itertext()).strip().replace('\\"', '"').replace("\\'", "'"))
    if not found:
        raise KeyError(name)
    return frozenset(found)


def any_case(texts):
    """Dialog buttons may be shown in capitals (textAllCaps). zh-CN: 对话框按钮可能以全大写显示."""
    return re.compile("^(" + "|".join(re.escape(t) for t in sorted(texts)) + ")$", re.I)


GUIDE_TITLE = strings("text_a11y_restricted_settings_guide_title")
APP_INFO_BUTTON = any_case(strings("dialog_button_a11y_restricted_settings_app_info"))
# A guide shown later than this after coming back counts as not shown (the line also says when it did show).
# zh-CN: 返回后超过这个时间才出现的引导算未出现 (该行同时写出实际出现的时间).
GUIDE_TIMEOUT = 5.0


class Check:
    def __init__(self, serial, apk, shots=None):
        self.dev = Device(serial)
        self.apk = apk
        self.shots = shots
        self.sdk = int(self.dev.prop("ro.build.version.sdk") or 0)
        self.results = []

    # State. zh-CN: 状态读取.

    def appop(self):
        out = self.dev.shell(f"cmd appops get {PACKAGE} ACCESS_RESTRICTED_SETTINGS")
        m = re.search(r"ACCESS_RESTRICTED_SETTINGS: (\w+)", out)
        return m.group(1) if m else "default"

    def package_line(self, key):
        out = self.dev.shell(f"dumpsys package {PACKAGE} | grep -m1 -E '^ +{key}='")
        m = re.search(rf"{key}=(.+)", out)
        return m.group(1).strip() if m else ""

    def restricted(self, mode):
        return mode in ("deny", "ignore") or (self.sdk >= 35 and mode == "default")

    def service_enabled(self):
        return PACKAGE in self.dev.shell("settings get secure enabled_accessibility_services")

    def service_bound(self):
        out = self.dev.shell("dumpsys accessibility | grep -E 'Bound services|Enabled services'")
        return PACKAGE in out

    def disable_service(self):
        value = self.dev.shell("settings get secure enabled_accessibility_services").strip()
        rest = [s for s in value.split(":") if s and s != "null" and not s.startswith(PACKAGE + "/")]
        if rest:
            self.dev.shell("settings put secure enabled_accessibility_services " + shlex.quote(":".join(rest)))
        else:
            self.dev.shell("settings delete secure enabled_accessibility_services")
        time.sleep(1.5)

    def restrict(self):
        self.dev.shell(f"cmd appops set {PACKAGE} ACCESS_RESTRICTED_SETTINGS {'default' if self.sdk >= 35 else 'deny'}")

    # Actions. zh-CN: 操作.

    def record(self, item, ok, detail):
        self.results.append((item, ok))
        log(f"{item} {'PASS' if ok else 'FAIL'}: {detail}")
        if not ok:
            self.shot(item)

    def shot(self, name):
        """With --shots DIR, a screenshot and the recent activity events for a failed step.
        zh-CN: 指定 --shots 时为失败的步骤保存截图与近期页面事件."""
        if self.shots is None:
            return
        self.dev.screenshot(self.shots / f"{self.dev.serial}-{name}.png")
        events = self.dev.shell("logcat -b events -d -v time -t 400")
        keep = [line for line in events.splitlines() if re.search(r"wm_(on_resume|on_paused|create_activity|finish_activity)", line)]
        (self.shots / f"{self.dev.serial}-{name}-events.txt").write_text("\n".join(keep[-60:]) + "\n", encoding="utf-8")

    def front_package(self):
        return self.dev.top()[0]

    def wait_front(self, package, timeout=10.0):
        deadline = time.time() + timeout
        while time.time() < deadline:
            if self.front_package() == package:
                return True
            time.sleep(0.5)
        return False

    def start_main(self):
        self.dev.shell(f"am start -n {MAIN}")
        if not self.wait_front(PACKAGE, 20):
            raise WalkError("MainActivity not in front")
        time.sleep(3)

    def run_script(self, js):
        self.dev.shell(shlex.join(["am", "start", "-n", RUNNER, "--es", "script", js]))

    def back_to_host(self):
        """Back presses, then MainActivity brought to the front (both resume a host activity, which is what the guide
        waits for). zh-CN: 按返回键回到宿主, 不行就把 MainActivity 调到前台."""
        for _ in range(3):
            if self.front_package() == PACKAGE:
                return True
            self.dev.back(1.2)
        if self.front_package() != PACKAGE:
            self.dev.shell(f"am start -n {MAIN}")
        return self.wait_front(PACKAGE, 10)

    def open_settings(self, action_or_script):
        """Opens a system page from a fresh Settings process (it would keep the last scroll position otherwise).
        zh-CN: 先结束设置应用再打开, 否则沿用上次的滚动位置."""
        self.dev.shell(f"am force-stop {SETTINGS}")
        if action_or_script.startswith("android.settings."):
            self.dev.shell(f"am start -a {action_or_script}")
        else:
            self.run_script(action_or_script)
        if not self.wait_front(SETTINGS, 10):
            raise WalkError("the settings page did not open")
        time.sleep(1.5)

    def tap_app_entry(self):
        entry = self.dev.wait(8, text=APP_ENTRY)
        for _ in range(5):
            if entry is not None:
                break
            self.dev.scroll_down()
            entry = self.dev.find(text=APP_ENTRY)
        if entry is None:
            raise WalkError("the AutoJs6 entry is not listed")
        self.dev.tap_node(entry, pause=2)

    def sideload(self):
        """Files > the APK > Install / Update; returns whether lastUpdateTime moved. zh-CN: 经文件应用侧载安装."""
        before = self.package_line("lastUpdateTime")
        self.dev.home()
        # Internal storage > Download, not the Downloads view: once the pushed APK is indexed, the Downloads view opens
        # it through the downloads provider, which passes the file owner (uid 2000, shell) as the originating uid, and
        # the installer then aborts ("needs to declare permission REQUEST_INSTALL_PACKAGES"; seen on AVD_API_33).
        # zh-CN: 走 "内部存储 > Download" 而不是 "下载" 视图: 推送的 APK 被索引后, "下载" 视图经下载提供程序打开它, 把文件
        # 归属 uid 2000 (shell) 作为发起方传给安装程序, 安装程序随即中止.
        self.dev.shell("am force-stop com.google.android.documentsui; am force-stop com.android.documentsui")
        self.dev.shell(f"am start -a android.intent.action.VIEW -t vnd.android.document/directory -d {DOWNLOAD_DIR_URI}")
        node = self.dev.wait(15, text=re.compile(re.escape(APK_NAME)))
        if node is None:
            raise WalkError("the APK is not listed in Downloads")
        self.dev.tap_node(node, pause=2)
        deadline = time.time() + 150
        while True:
            if time.time() >= deadline:
                log("sideload: no install finished within 150 s")
                self.shot("sideload")
                break
            # An update may finish without an "App installed" page (seen on AVD_API_36.1_16K).
            # zh-CN: 更新可能不显示 "已安装" 页就结束.
            if self.package_line("lastUpdateTime") not in ("", before):
                time.sleep(2)
                break
            self.dev.dump()
            if self.dev.find(text=UNKNOWN_SOURCE, fresh=False):
                self.dev.tap_any(text=SETTINGS_BUTTON)
                self.dev.tap_any(text=ALLOW_SOURCE)
                self.dev.back(2)
                continue
            scan = self.dev.find(text=SCAN_PROMPT, fresh=False) or self.dev.find(text=CONTINUE_BUTTON, fresh=False)
            if scan is not None:
                self.dev.tap_node(scan, pause=3)
                continue
            button = self.dev.find(text=INSTALL_BUTTON, fresh=False)
            if button is not None and self.dev.find(text=INSTALLED, fresh=False) is None:
                self.dev.tap_node(button, pause=3)
                continue
            if self.dev.find(text=INSTALLED, fresh=False) is not None:
                done = self.dev.find(text=DONE_BUTTON, fresh=False)
                if done is not None:
                    self.dev.tap_node(done)
                break
            time.sleep(2)
        after = self.package_line("lastUpdateTime")
        moved = after != "" and after != before
        if not moved:
            log("sideload: lastUpdateTime did not move")
            self.shot("sideload-end")
        self.dev.home()
        return moved

    def round_trip(self, tap_entry):
        """MainActivity > auto.launchSettings() > (tap the AutoJs6 entry) > back; returns whether the system refused.
        zh-CN: 打开无障碍设置再返回; 返回系统是否拦下了点击."""
        self.start_main()
        self.open_settings("auto.launchSettings()")
        refused = False
        if tap_entry:
            self.tap_app_entry()
            refused = self.dev.find(text=REFUSAL) is not None
            close = self.dev.find(text=CLOSE_BUTTON, fresh=False)
            if close is not None:
                self.dev.tap_node(close)
        if not self.back_to_host():
            raise WalkError("could not come back to AutoJs6")
        return refused

    def guide_shown(self, timeout=GUIDE_TIMEOUT):
        return self.dev.wait(timeout, text=GUIDE_TITLE) is not None

    def guide_check(self, item, expected, detail, close=True):
        """Records whether the guide showed as [expected], then (with [close]) closes it so later steps start without
        it; a guide that was expected but late is waited for another 10 s and the line says when it showed.
        zh-CN: 记录引导是否按预期出现, 然后 (close 时) 关掉它; 预期出现却迟到时再等 10 秒并写明出现时间."""
        start = time.time()
        shown = self.guide_shown(GUIDE_TIMEOUT if expected else GUIDE_TIMEOUT - 1)
        if expected and not shown and self.guide_shown(10):
            detail += f", late: shown after {time.time() - start:.1f} s"
        else:
            detail += f", shown={shown}"
        self.record(item, shown == expected, detail)
        if close:
            self.dismiss_guide()

    def dismiss_guide(self):
        for _ in range(2):
            if self.dev.find(text=GUIDE_TITLE) is None:
                return
            self.dev.back(1.2)
        raise WalkError("the guide dialog does not close")

    # Steps. zh-CN: 步骤.

    def run(self, fresh, skip_update):
        dev = self.dev
        log(f"device {dev.serial} sdk={self.sdk} installed host={(self.package_line('versionCode').split() or ['none'])[0]}")
        dev.adb("push", str(self.apk), REMOTE_APK, timeout=300)
        dev.shell(f"pm revoke {PACKAGE} {WSS}")
        if fresh:
            dev.shell(f"pm uninstall {PACKAGE}")
        else:
            self.disable_service()

        installed = self.sideload()
        source, mode = self.package_line("packageSource"), self.appop()
        self.record("R1", installed and source == "3" and self.restricted(mode),
                    f"sideloaded={installed} packageSource={source} appop={mode}")
        dev.shell(f"pm grant {PACKAGE} android.permission.POST_NOTIFICATIONS")

        refused = self.round_trip(tap_entry=True)
        self.guide_check("R2", True, f"system refused the entry={refused}, appop={self.appop()}", close=False)

        button = dev.find(text=APP_INFO_BUTTON)
        opened = False
        if button is not None:
            dev.tap_node(button, pause=2.5)
            opened = self.front_package() == SETTINGS and dev.find(text=APP_ENTRY) is not None
        self.record("R3", opened, f"button found={button is not None}, front={self.front_package()}")

        if not self.back_to_host():
            raise WalkError("could not come back to AutoJs6")
        self.dismiss_guide()
        self.round_trip(tap_entry=False)
        self.guide_check("R4", False, "second round trip in the same period")

        dev.shell(f"am force-stop {SETTINGS}")
        dev.shell(f"am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:{PACKAGE}")
        self.wait_front(SETTINGS)
        time.sleep(1.5)
        via = "menu"
        more = dev.wait(6, desc=MORE_OPTIONS)
        allow = None
        if more is not None:
            dev.tap_node(more, pause=1.5)
            allow = dev.find(text=ALLOW_RESTRICTED)
        if allow is not None:
            dev.tap_node(allow, pause=2)
        else:
            via = "shell (the menu has no Allow restricted settings)"
            dev.back()
            dev.shell(f"cmd appops set {PACKAGE} ACCESS_RESTRICTED_SETTINGS allow")
        self.record("R5", self.appop() == "allow", f"via {via}, appop={self.appop()}")

        self.open_settings("android.settings.ACCESSIBILITY_SETTINGS")
        self.tap_app_entry()
        dev.tap_any(text=USE_SERVICE)
        allow_button = dev.wait(5, text=ALLOW_BUTTON)
        if allow_button is not None:
            dev.tap_node(allow_button, pause=3)
        time.sleep(2)
        self.record("R6", self.service_enabled() and self.service_bound(), f"enabled={self.service_enabled()} bound={self.service_bound()}")
        dev.home()
        self.disable_service()

        if not skip_update:
            installed = self.sideload()
            mode = self.appop()
            expected = self.sdk < 35
            log(f"R7 OBSERVED: sideloaded={installed} packageSource={self.package_line('packageSource')} appop={mode} "
                f"restricted again={self.restricted(mode)} (P8.1 saw {'again' if expected else 'not again'} on sdk {self.sdk})")
            if not installed:
                self.record("R7", False, "the update was not installed")
            if installed:
                self.round_trip(tap_entry=False)
                self.guide_check("R8", True, "round trip after the update (new period)")
            else:
                log("R8 SKIPPED: no new period without the update of R7")
            dev.home()

        self.restrict()
        self.disable_service()
        dev.shell(f"pm grant {PACKAGE} {WSS}")
        dev.shell(f"am force-stop {PACKAGE}")
        self.start_main()
        self.run_script("auto.start()")
        bound = False
        for _ in range(20):
            time.sleep(1)
            if self.service_enabled() and self.service_bound():
                bound = True
                break
        self.record("R9", bound, f"appop={self.appop()} enabled={self.service_enabled()} bound={bound}")

    def cleanup(self):
        dev = self.dev
        dev.home()
        self.disable_service()
        dev.shell(f"pm revoke {PACKAGE} {WSS}")
        dev.shell(f"rm -f {REMOTE_APK}; rm -rf {DEVICE_DIR}")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--apk", required=True, type=pathlib.Path)
    parser.add_argument("--fresh", action="store_true", help="uninstall the host before the first sideload")
    parser.add_argument("--skip-update", action="store_true", help="skip R7 / R8")
    parser.add_argument("--shots", type=pathlib.Path, help="directory for screenshots of failed steps")
    args = parser.parse_args()
    if not args.serial.startswith("emulator-"):
        sys.exit("emulators only: this script taps system pages")
    if not args.apk.is_file():
        sys.exit(f"no such APK: {args.apk}")
    check = Check(args.serial, args.apk, args.shots)
    try:
        check.run(args.fresh, args.skip_update)
    except WalkError as e:
        log(f"ABORT: {e}")
        check.results.append(("abort", False))
    finally:
        check.cleanup()
    failed = [item for item, ok in check.results if not ok]
    log(f"SUMMARY {'PASS' if not failed else 'FAIL'}: {len(check.results) - len(failed)} / {len(check.results)}"
        + (f", failed {' '.join(failed)}" if failed else ""))
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
