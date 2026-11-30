"""Device matrix of the multi-column display (docs/multi-column/ROADMAP.md P8.1, appendix B): every device test class of
the theme, at one display size, optionally in Arabic, with the pass / skip / fail counts per class.

    py -3.12 -I tools/multi-column/device_matrix_check.py SERIAL [--size phone|tablet|narrow|keep] [--rtl]
        [--group explorer|plugin-center|widget|p7|misc|split ...] [--class NAME ...] [--retry N]
        [--install-apk PATH --install-test-apk PATH] [--markdown FILE] [--package org.autojs.autojs6]

  1. setup: all files access for the host (the fixtures of the cross-pane tests lie in shared storage) and, on API 33+,
     the notification permission; on an emulator the system error dialogs are hidden (`hide_error_dialogs`: on a busy
     machine a "System UI isn't responding" dialog takes the window focus from every later test); --size sets the display (phone 418 x 975dp: 1096 x 2560 at 420dpi, tablet
     847 x 1356dp: 1800 x 2880 at 340dpi, narrow 360 x 640dp: 720 x 1280 at 320dpi; keep leaves it);
     --rtl sets the app language of the host to Arabic (`cmd locale set-app-locales`, API 33+) and passes
     `-e expectRtl true`, which the split tests check against the layout direction; without --group / --class it runs
     the split group;
  2. each class through `am instrument -w -r`: PASS / FAIL with the numbers of passed, skipped and failed tests and the
     head of the stack of each failure; a failed class runs again up to --retry times (default 1, for the timing of
     drags and the first start of the host), and the output says so;
  3. restore: the display, the app language, all files access and the notification permission found before; the
     fixture directories in shared storage are removed.
--markdown appends the device, size, language and one row per class to FILE, for docs/multi-column/evidence/.
Builds are not made here (`./gradlew :app:assembleAppDebug :app:assembleAppDebugAndroidTest` through the build gate);
--install-apk / --install-test-apk install them first. Exit code 0 when every class passes.

zh-CN: 多栏显示的设备矩阵 (docs/multi-column/ROADMAP.md P8.1, 附录 B): 在一种屏幕尺寸下 (可选阿拉伯语) 运行本主题的全部设备测试类,
逐类给出通过 / 跳过 / 失败数. 设置所有文件访问与通知权限, 在模拟器上隐藏系统错误对话框 (机器繁忙时 "System UI 无响应" 对话框会取走
之后所有测试的窗口焦点), 屏幕尺寸 (手机 / 平板 / 窄屏 / 保持), --rtl 把宿主的应用语言设为阿拉伯语并传入
`-e expectRtl true` (未指定 --group / --class 时运行分栏组); 逐类运行, 失败的类最多重跑 --retry 次并在输出中写明; 最后还原屏幕, 应用语言与
权限与错误对话框设置, 删除共享存储中的夹具目录. --markdown 把设备, 尺寸, 语言与每类一行追加到文件, 供 docs/multi-column/evidence/ 使用. 不在此构建.
"""

import argparse
import datetime
import re
import subprocess
import sys
import time

GROUPS = {
    "explorer": [
        "ui.explorer.ApkInspectorIntegrationTest",
        "ui.explorer.ExplorerAccessibilityInstrumentationTest",
        "ui.explorer.ExplorerAddFavoriteDeviceTest",
        "ui.explorer.ExplorerArchiveExtractionPaneRefreshDeviceTest",
        "ui.explorer.ExplorerArchiveFolderFailureDeviceTest",
        "ui.explorer.ExplorerArchiveUserMessageDeviceTest",
        "ui.explorer.ExplorerCrossPaneActionsDeviceTest",
        "ui.explorer.ExplorerCrossPaneTransferDeviceTest",
        "ui.explorer.ExplorerM3uPlaylistInstrumentationTest",
        "ui.explorer.ExplorerPanesDeviceTest",
        "ui.explorer.ExplorerPanesResizeDeviceTest",
        "ui.explorer.ExplorerPathMenuInstrumentationTest",
        "ui.explorer.ExplorerPdfPreviewerInstrumentationTest",
        "ui.explorer.ExplorerPdfSearchableFormTintDeviceTest",
        "ui.explorer.ExplorerProjectToolbarInstrumentationTest",
        "ui.explorer.ExplorerRenameDialogMenuInstrumentationTest",
        "ui.explorer.ExplorerShizukuAccessDeviceTest",
        "ui.explorer.ExplorerSnackbarAnchorDeviceTest",
        "ui.explorer.ExplorerSubmenuHeaderDeviceTest",
        "ui.explorer.ExplorerThemeColorCheckBoxDeviceTest",
        "ui.explorer.PrivilegedBackupUiDeviceTest",
        "ui.explorer.PrivilegedExplorerOperationsUiTest",
        "ui.explorer.PrivilegedExternalOpenUiDeviceTest",
    ],
    "plugin-center": [
        "core.plugin.center.PluginCenterPanesDeviceTest",
        "core.plugin.center.PluginCenterActionPositionDeviceTest",
        "core.plugin.center.PluginCenterCategoryDeviceTest",
        "core.plugin.center.PluginCenterColumnsDeviceTest",
        "core.plugin.center.PluginCenterDeferredPageDeviceTest",
        "core.plugin.center.PluginCenterMultiSelectDeviceTest",
        "core.plugin.center.PluginCenterPresentationDeviceTest",
        "core.plugin.center.PluginCenterRowPolishDeviceTest",
        "core.plugin.center.PluginCenterRowStateDeviceTest",
        "core.plugin.center.PluginCenterUpdateAllDeviceTest",
        "core.plugin.center.PluginCenterUpdateEntriesDeviceTest",
        "core.plugin.center.PopupOverlayDisabledItemsDeviceTest",
        "core.plugin.center.PluginIconGestureDeviceTest",
        "ui.HostCenterSmokeDeviceTest",
    ],
    "widget": [
        "ui.widget.ColumnsDialogDeviceTest",
        "ui.widget.MultiColumnBarDeviceTest",
        "ui.widget.MultiColumnPinchDeviceTest",
    ],
    "p7": ["ui.log.LogActionModeBarDeviceTest"],
    "misc": [
        "ui.HostFilesSmokeDeviceTest",
        "ui.edit.editor.EditorFileServiceDeviceTest",
        "ui.main.HomeWelcomeFramesDeviceTest",
        "ui.main.MainActivityTabPagesDeviceTest",
    ],
    # The split cases rerun in Arabic. zh-CN: 以阿拉伯语重跑的分栏用例.
    "split": [
        "ui.explorer.ExplorerPanesDeviceTest",
        "ui.explorer.ExplorerPanesResizeDeviceTest",
        "ui.explorer.ExplorerCrossPaneActionsDeviceTest",
        "ui.explorer.ExplorerCrossPaneTransferDeviceTest",
        "ui.explorer.ExplorerSnackbarAnchorDeviceTest",
        "core.plugin.center.PluginCenterPanesDeviceTest",
        "ui.widget.MultiColumnBarDeviceTest",
    ],
}
ALL_GROUPS = ["explorer", "plugin-center", "widget", "p7", "misc"]
SIZES = {"phone": ("1096x2560", "420"), "tablet": ("1800x2880", "340"), "narrow": ("720x1280", "320")}
FIXTURES = ["/storage/emulated/0/mc-cross-test", "/storage/emulated/0/mc-snack-test"]
CODES = {0: "PASS", -1: "ERROR", -2: "FAIL", -3: "IGNORED", -4: "SKIPPED"}


def adb(serial, *args, check=True, timeout=3600):
    result = subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=timeout)
    if check and result.returncode != 0:
        raise SystemExit(f"adb {' '.join(args)} failed: {(result.stderr or result.stdout).strip()[-300:]}")
    return result.stdout


def shell(serial, command, check=True):
    return adb(serial, "shell", command, check=check)


def appops_mode(serial, package):
    match = re.search(r"MANAGE_EXTERNAL_STORAGE: (\w+)", shell(serial, f"appops get {package} MANAGE_EXTERNAL_STORAGE", check=False))
    return match.group(1) if match else "default"


def notifications_granted(serial, package):
    return "android.permission.POST_NOTIFICATIONS: granted=true" in shell(serial, f"dumpsys package {package}", check=False)


def app_locales(serial, package):
    out = shell(serial, f"cmd locale get-app-locales {package}", check=False)
    match = re.search(r"\[(.*?)\]", out)
    return match.group(1) if match else ""


def display(serial):
    """(physical size, override size or None, physical density, override density or None)."""
    size = shell(serial, "wm size")
    density = shell(serial, "wm density")

    def pick(text, label):
        match = re.search(label + r": (\S+)", text)
        return match.group(1) if match else None
    return pick(size, "Physical size"), pick(size, "Override size"), pick(density, "Physical density"), pick(density, "Override density")


def outcomes(out):
    """({test: PASS / FAIL / ...}, {test: first line of its stack}) from `am instrument -r`."""
    results, stacks, test = {}, {}, None
    for line in out.splitlines():
        if line.startswith("INSTRUMENTATION_STATUS: test="):
            test = line.split("=", 1)[1].strip()
        elif line.startswith("INSTRUMENTATION_STATUS: stack=") and test:
            stacks[test] = line.split("=", 1)[1].strip()
        elif line.startswith("INSTRUMENTATION_STATUS_CODE: ") and test:
            code = int(line.split(": ", 1)[1])
            if code != 1:
                results[test] = CODES.get(code, str(code))
    return results, stacks


SETTLE_SECONDS = 3


def run_class(serial, package, cls, extras):
    """(ok, passed, skipped, failed, details) of one run of [cls]."""
    runner = f"{package}.test/androidx.test.runner.AndroidJUnitRunner"
    command = ["am", "instrument", "-w", "-r"]
    for name, value in extras:
        command += ["-e", name, value]
    out = adb(serial, "shell", *command, "-e", "class", cls, runner, check=False)
    results, stacks = outcomes(out)
    passed = sum(1 for result in results.values() if result == "PASS")
    skipped = [test for test, result in results.items() if result in ("SKIPPED", "IGNORED")]
    failed = [test for test, result in results.items() if result not in ("PASS", "SKIPPED", "IGNORED")]
    ok = bool(re.search(r"OK \((\d+) tests?\)", out)) and not failed
    details = [f"  {test}: {stacks.get(test, '-')[:400]}" for test in failed]
    if not ok and not failed:
        details.append(f"  processCrashed={'Process crashed' in out} {out.strip()[-400:]}")
    if not ok:
        # A system dialog (an ANR on a busy machine, for one) in front of the page fails every test that needs the
        # window focus; name the window in front. zh-CN: 页面前方的系统对话框 (例如机器繁忙时的 ANR) 会让所有需要窗口焦点的
        # 测试失败; 写明前方的窗口.
        focus = re.search(r"mCurrentFocus=(.*)", shell(serial, "dumpsys window | grep mCurrentFocus", check=False))
        details.append(f"  window in front: {focus.group(1).strip() if focus else '-'}")
    return ok, passed, len(skipped), len(failed), details


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("serial")
    parser.add_argument("--package", default="org.autojs.autojs6")
    parser.add_argument("--size", choices=["phone", "tablet", "narrow", "keep"], default="keep")
    parser.add_argument("--rtl", action="store_true")
    parser.add_argument("--group", dest="groups", action="append", choices=sorted(GROUPS))
    parser.add_argument("--class", dest="classes", action="append")
    parser.add_argument("--retry", type=int, default=1)
    parser.add_argument("--install-apk")
    parser.add_argument("--install-test-apk")
    parser.add_argument("--markdown")
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    serial, package = args.serial, args.package
    groups = args.groups or ([] if args.classes else (["split"] if args.rtl else ALL_GROUPS))
    classes = [c for group in groups for c in GROUPS[group]] + (args.classes or [])
    classes = [c if c.startswith("org.") else f"org.autojs.autojs.{c}" for c in dict.fromkeys(classes)]
    extras = [("expectRtl", "true")] if args.rtl else []

    for apk in (args.install_apk, args.install_test_apk):
        if apk:
            adb(serial, "install", "-r", "-d", "-g", apk)
            print(f"installed: {apk.replace(chr(92), '/').rsplit('/', 1)[-1]}")

    api = int(shell(serial, "getprop ro.build.version.sdk").strip() or 0)
    model = shell(serial, "getprop ro.product.model").strip()
    if args.rtl and api < 33:
        raise SystemExit("--rtl sets the app language (cmd locale set-app-locales), API 33+")
    mode = appops_mode(serial, package)
    hide_dialogs = shell(serial, "settings get global hide_error_dialogs", check=False).strip() if serial.startswith("emulator-") else None
    granted = api < 33 or notifications_granted(serial, package)
    locales = app_locales(serial, package) if api >= 33 else ""
    physical_size, override_size, physical_density, override_density = display(serial)
    size_text = f"{SIZES[args.size][0]} @ {SIZES[args.size][1]} ({args.size})" if args.size in SIZES else \
        f"{override_size or physical_size} @ {override_density or physical_density} (keep)"
    language = "ar (expectRtl)" if args.rtl else (locales or "system")
    print(f"device {serial} {model} API {api}; display {size_text}; app language {language}; "
          f"all files access {mode} -> allow; notifications granted before={granted}; {len(classes)} class(es)")
    rows, all_ok = [], True
    try:
        shell(serial, f"appops set {package} MANAGE_EXTERNAL_STORAGE allow")
        if hide_dialogs is not None:
            shell(serial, "settings put global hide_error_dialogs 1")
        if api >= 33:
            shell(serial, f"pm grant {package} android.permission.POST_NOTIFICATIONS", check=False)
        if args.size in SIZES:
            size, density = SIZES[args.size]
            shell(serial, f"wm size {size}")
            shell(serial, f"wm density {density}")
        if args.rtl:
            shell(serial, f"cmd locale set-app-locales {package} --locales ar")
        if args.size in SIZES or args.rtl:
            # The display and locale changes reach running activities a moment later; a test that starts at once can be
            # left holding views of an activity that is then recreated. zh-CN: 屏幕与语言的修改稍后才到达运行中的活动,
            # 立即开始的测试可能拿着随后被重建的活动的视图.
            shell(serial, f"am force-stop {package}")
            time.sleep(SETTLE_SECONDS)
        for cls in classes:
            name = cls.rsplit(".", 1)[-1]
            attempts = 0
            while True:
                attempts += 1
                ok, passed, skipped, failed, details = run_class(serial, package, cls, extras)
                if ok or attempts > args.retry:
                    break
                print(f"{name}: FAIL on attempt {attempts} (passed={passed} failed={failed}), running again")
                for line in details:
                    print(line)
            note = f" (attempt {attempts})" if attempts > 1 else ""
            print(f"{name}: {'PASS' if ok else 'FAIL'} passed={passed} skipped={skipped} failed={failed}{note}", flush=True)
            if not ok:
                for line in details:
                    print(line)
            rows.append((name, ok, passed, skipped, failed, attempts))
            all_ok = all_ok and ok
    finally:
        for fixture in FIXTURES:
            shell(serial, f"rm -rf {fixture}", check=False)
        if args.rtl:
            shell(serial, f"cmd locale set-app-locales {package} --locales '{locales}'", check=False)
        if args.size in SIZES:
            shell(serial, f"wm size {override_size or 'reset'}", check=False)
            shell(serial, f"wm density {override_density or 'reset'}", check=False)
        if mode != "allow":
            shell(serial, f"appops set {package} MANAGE_EXTERNAL_STORAGE {mode}", check=False)
        if hide_dialogs is not None and hide_dialogs != "1":
            if hide_dialogs in ("", "null"):
                shell(serial, "settings delete global hide_error_dialogs", check=False)
            else:
                shell(serial, f"settings put global hide_error_dialogs {hide_dialogs}", check=False)
        if not granted:
            shell(serial, f"pm revoke {package} android.permission.POST_NOTIFICATIONS", check=False)
        restored = display(serial)
        print(f"restored: display {restored[1] or restored[0]} @ {restored[3] or restored[2]}, all files access {appops_mode(serial, package)}"
              + (f", app language [{app_locales(serial, package)}]" if api >= 33 else ""))
    totals = [sum(row[i] for row in rows) for i in (2, 3, 4)]
    print(f"overall: {'PASS' if all_ok else 'FAIL'} ({sum(row[1] for row in rows)} / {len(rows)} classes; "
          f"tests passed={totals[0]} skipped={totals[1]} failed={totals[2]})")
    if args.markdown:
        with open(args.markdown, "a", encoding="utf-8", newline="\n") as out:
            out.write(f"\n### {model} API {api}, {size_text}, {language}\n\n")
            out.write(f"{datetime.date.today().isoformat()}, `{serial}`, groups {', '.join(groups) or '-'}"
                      f"{', classes ' + ', '.join(args.classes) if args.classes else ''}.\n\n")
            out.write("| Class | Result | Passed | Skipped | Failed | Runs |\n|---|---|---|---|---|---|\n")
            for name, ok, passed, skipped, failed, attempts in rows:
                out.write(f"| {name} | {'PASS' if ok else 'FAIL'} | {passed} | {skipped} | {failed} | {attempts} |\n")
            out.write(f"| total | {'PASS' if all_ok else 'FAIL'} | {totals[0]} | {totals[1]} | {totals[2]} | |\n")
    return 0 if all_ok else 1


if __name__ == "__main__":
    sys.exit(main())
