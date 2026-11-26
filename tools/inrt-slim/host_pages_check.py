"""Host pages smoke after the manifest moves of docs/inrt-slim/ROADMAP.md P1.1 / P1.3.

Runs `org.autojs.autojs.ui.HostPagesSmokeDeviceTest` (host test APK, app flavor) and prints one PASS / FAIL line per page
with the time to RESUMED: home, settings, about, editor (read-only content), build page (no source), Plugin Center and its
settings, theme colors, color libraries, trash and its settings, documentation, log. The device must be unlocked.

With --suite host-ui it runs `org.autojs.autojs.ui.HostUiSmokeDeviceTest` instead, one line per host entry that code shared
with packaged apps reaches through HostUi after the cut of P4.2: the registration, the main page, the page openers, the
plugin install wizard, the APK info dialog, the floating button (SKIP without the overlay permission), the settings export
then import of shortcuts and color libraries, and the editor font download (needs the network).
With --suite host-files it runs `org.autojs.autojs.ui.HostFilesSmokeDeviceTest`, one line per host file check after
the moves of P6.14 / P6.17: the app flavor registrations (workspace refresh, Explorer Action host, automatic settings
backups), the workspace refresh through the notifier and the Batch Rename environment, new and rename through the
Explorer model, the file page following a new file, a batch rename and a delete in the working directory (SKIP when it
is not writable), the script loop dialog, the version history page, the timed task date and time pickers, the settings
transfer page and an operation backup of the settings.
With --suite host-center it runs `org.autojs.autojs.ui.HostCenterSmokeDeviceTest`, one line per host check after the
moves of P6.15 / P6.16 / P6.22: the app flavor registrations (HostUi, the Offline Documentation provider of the Node
bridge), the plugin center entries reached through HostUi (the plugin center limited to a source and searching, the
install wizard, its notification intent, the settings page of a plugin), the plugin center settings, plugin details and
plugin instructions pages, the plugin center component and the `docs` family of the Node bridge report, `app.listDocs()`
of the Node bridge against the documentation monitor, and the debug update source override.
On API 33+ the host gets the notification permission for the run (revoked afterwards when it did not have it): the
debug host's LeakCanary otherwise asks for it with a system dialog once it sees retained objects, which covers the page
under test.

With --host-apk / --test-apk the originals are pulled once into --work (tools/issue594/device_common.py) and the given APKs
are installed; `restore` installs the originals back. Without them the installed host and test APKs are used (for example
right after tools/inrt-slim/smoke/smoke_check.py with --keep-app, before its `restore`).

Usage:
  py -3.12 -I tools/inrt-slim/host_pages_check.py -s SERIAL --work DIR [--suite pages|host-ui|host-files|host-center] [--host-apk APK --test-apk APK]
  py -3.12 -I tools/inrt-slim/host_pages_check.py restore -s SERIAL --work DIR

zh-CN: docs/inrt-slim/ROADMAP.md P1.1 / P1.3 清单移动之后的宿主页面冒烟. 运行 `org.autojs.autojs.ui.HostPagesSmokeDeviceTest`
(宿主测试包, app 风味), 每页输出一行 PASS / FAIL 与到达 RESUMED 的耗时: 主页, 设置, 关于, 编辑器 (只读内容), 打包页 (不带源文件),
插件中心及其设置, 主题色, 颜色库, 回收站及其设置, 文档, 日志. 设备须处于解锁状态.
带 --suite host-ui 时改为运行 `org.autojs.autojs.ui.HostUiSmokeDeviceTest`, 每个宿主入口一行: P4.2 切断之后与打包应用共用的代码经
HostUi 到达的入口, 即登记, 主页, 各页面入口, 插件安装向导, 安装包信息对话框, 悬浮按钮 (没有悬浮窗权限时为 SKIP), 快捷方式与颜色库的
设置导出再导入, 编辑器字体下载 (需要网络).
带 --suite host-files 时改为运行 `org.autojs.autojs.ui.HostFilesSmokeDeviceTest`, P6.14 / P6.17 搬迁之后的宿主文件检查每项一行:
app 风味的登记 (工作区刷新, Explorer Action 宿主, 设置自动备份), 经通知器与 Batch Rename 环境的工作区刷新, 经 Explorer 模型的新建与
重命名, 文件页跟随工作目录中的新建, 批量重命名与删除 (工作目录不可写时为 SKIP), 脚本循环对话框, 版本历史页, 定时任务的日期与时间
选择器, 设置迁移页与一次设置的操作后备份.
带 --suite host-center 时改为运行 `org.autojs.autojs.ui.HostCenterSmokeDeviceTest`, P6.15 / P6.16 / P6.22 搬迁之后的宿主检查每项一行:
app 风味的登记 (HostUi, Node 桥的离线文档提供者), 经 HostUi 到达的插件中心入口 (限定来源并搜索的插件中心, 安装向导, 供通知用的向导
intent, 插件设置页), 插件中心设置, 插件详情与插件使用说明页, Node 桥报告中的插件中心组件与 `docs` 家族, Node 桥的 `app.listDocs()`
与文档监视器一致, 以及调试用的更新来源覆盖.
API 33 起运行期间授予宿主通知权限 (原本没有的, 结束后撤销): 否则 debug 宿主的 LeakCanary 发现保留对象后会弹出系统权限对话框,
盖住正在检查的页面.
带 --host-apk / --test-apk 时原包只备份一次到 --work (tools/issue594/device_common.py) 并安装给定的 APK, `restore` 装回原包.
不带时使用已安装的宿主与测试包 (例如紧接 tools/inrt-slim/smoke/smoke_check.py 之后, 在其 `restore` 之前).
"""
from __future__ import annotations

import argparse
import json
import sys
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "issue594"))

from device_common import HOST, HOST_FILES, TEST, adb, backup, install, instrument, restore  # noqa: E402

SUITES = {
    "pages": ("org.autojs.autojs.ui.HostPagesSmokeDeviceTest", "inrt-slim-host-pages.json", "host pages", "opened"),
    "host-ui": ("org.autojs.autojs.ui.HostUiSmokeDeviceTest", "inrt-slim-host-ui.json", "host UI entries", "passed"),
    "host-files": ("org.autojs.autojs.ui.HostFilesSmokeDeviceTest", "inrt-slim-host-files.json", "host file checks", "passed"),
    "host-center": ("org.autojs.autojs.ui.HostCenterSmokeDeviceTest", "inrt-slim-host-center.json", "host center checks", "passed"),
}


NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS"


def grant_notifications(serial):
    """Grants the host the notification permission on API 33+; True when this call granted it (to be revoked after the run)."""
    if int(adb(serial, "shell", "getprop", "ro.build.version.sdk").stdout.strip() or 0) < 33:
        return False
    if f"{NOTIFICATIONS}: granted=true" in adb(serial, "shell", "dumpsys", "package", HOST).stdout:
        return False
    return adb(serial, "shell", "pm", "grant", HOST, NOTIFICATIONS).returncode == 0
def run(serial, work, host_apk, test_apk, suite="pages"):
    test_class, result_file, title, verb = SUITES[suite]
    work.mkdir(parents=True, exist_ok=True)
    if host_apk or test_apk:
        if not (host_apk and test_apk):
            sys.exit("--host-apk and --test-apk go together")
        backup(serial, work, (HOST, TEST))
        install(serial, host_apk)
        install(serial, test_apk)
    adb(serial, "shell", "input keyevent KEYCODE_WAKEUP")
    remote = f"{HOST_FILES}/{result_file}"
    adb(serial, "shell", f"rm -f {remote}")
    granted = grant_notifications(serial)
    try:
        results, out = instrument(serial, test_class)
    finally:
        if granted:
            adb(serial, "shell", "pm", "revoke", HOST, NOTIFICATIONS)
    with tempfile.TemporaryDirectory() as folder:
        local = Path(folder) / result_file
        pulled = adb(serial, "pull", remote, str(local)).returncode == 0
        pages = json.loads(local.read_text(encoding="utf-8")) if pulled else {}
    adb(serial, "shell", f"rm -f {remote}")
    failures = skipped = 0
    for name, page in pages.items():
        ok = page.get("ok") is True
        failures += not ok
        skipped += ok and page.get("skipped") is True
        detail = f"{page.get('page') or page.get('detail', '')}, {page.get('ms', '-')} ms"
        if not ok:
            detail += f", {page.get('state', '')} {page.get('error', '')}".rstrip()
        print(f"{'FAIL' if not ok else 'SKIP' if page.get('skipped') else 'PASS'} {name}: {detail}")
    if not pages:
        failures += 1
        print(f"FAIL {test_class.rsplit('.', 1)[-1]}: no result file; {results or 'no test result'}; {out.strip()[-400:]}")
    elif list(results.values()) != ["pass"] and not failures:
        failures += 1
        print(f"FAIL {test_class.rsplit('.', 1)[-1]}: {results}")
    passed = len(pages) - failures - skipped if pages else 0
    print(f"{'PASS' if not failures else 'FAIL'} {title}: {passed} / {len(pages)} {verb}" + (f", {skipped} skipped" if skipped else ""))
    return failures


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("command", nargs="?", choices=["run", "restore"], default="run")
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--work", required=True)
    parser.add_argument("--suite", choices=sorted(SUITES), default="pages")
    parser.add_argument("--host-apk")
    parser.add_argument("--test-apk")
    args = parser.parse_args()
    work = Path(args.work)
    if args.command == "restore":
        sys.exit(1 if restore(args.serial, work) else 0)
    sys.exit(1 if run(args.serial, work, args.host_apk, args.test_apk, args.suite) else 0)


if __name__ == "__main__":
    main()
