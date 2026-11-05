"""Device check: the Plugin Center switch of a freshly installed plugin is on, even when the host stops right after.

Usage: py -3.12 -I -u tools/plugin-center/fresh_install_enable_check.py -s SERIAL --plugin-apk APK --work DIR
           [--record none|off|on] [--mode watch|kill] [--kill-after 1.0] [--watch 15] [--runs 1]

Each run stops the host, prepares the stored switch of the plugin (--record none: no record, a package never installed
before; off / on: the explicit switch an earlier installation of the same package left behind, which the host keeps
across an uninstall), starts the host launcher, opens Plugin Center through RunIntentActivity, waits --settle seconds and installs
the plugin with adb while Plugin Center is shown: the same fresh-installation path (ACTION_PACKAGE_ADDED, then the
automatic enable after an installation) as an installation from Plugin Center itself.
  watch  the stored switch is read about every 0.15 s for --watch seconds; every change is printed with its time after
         the installation finished (PASS when no change reads off and it ends on)
  kill   the host is force-stopped --kill-after seconds after the installation, started again (launcher only, Plugin
         Center closed) and the stored switch is read: PASS when it is on (no record, or enabled and not suspended)
The logcat warning "Failed to discover plugin services" for the plugin is counted per run (a failed bind of the fresh
package). The plugin is uninstalled after each run; at the end the host is stopped and the enable store
(shared_prefs/plugin_center_enable_state.xml) is written back byte for byte and compared by MD5.

The host must be a debuggable build (run-as) that satisfies the plugin's requiresHostVersion, and the plugin must not be
installed. Prints one line per run with the key values (no screen text) and returns 1 on a failure.
zh-CN: 设备检查: 插件中心观察到的全新安装在宿主随即被结束时开关仍为打开 (java-libraries ROADMAP 附录 D Q8).
"""
import argparse
import hashlib
import pathlib
import re
import subprocess
import sys
import time

HOST = "org.autojs.autojs6"
STORE = "shared_prefs/plugin_center_enable_state.xml"
RUN_ACTIVITY = "org.autojs.autojs.external.open.RunIntentActivity"
DEVICE_DIR = "/sdcard/Download/aj6-q8-fresh-install"
TMP_STORE = "/data/local/tmp/aj6-q8-enable-store.xml"
OPEN_SCRIPT = """
var ctx = org.autojs.autojs.app.GlobalAppContext.get();
var open = new android.content.Intent(ctx, ctx.getClassLoader().loadClass('org.autojs.autojs.core.plugin.center.PluginCenterActivity'));
open.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
ctx.startActivity(open);
"""


def adb(serial, *args, check=False, timeout=300, stdin=None):
    result = subprocess.run(["adb", "-s", serial, *args], capture_output=True, input=stdin, timeout=timeout)
    if check and result.returncode != 0:
        text = (result.stderr or result.stdout).decode("utf-8", "replace").strip().splitlines()[-1:]
        sys.exit(f"adb {args[0]} failed: {text}")
    return result


def shell(serial, command):
    return adb(serial, "shell", command).stdout.decode("utf-8", "replace").replace("\r", "")


def installed(serial, package):
    return f"package:{package}" in shell(serial, f"pm list packages {package}").split()


def apk_package(apk):
    out = subprocess.run(["aapt2", "dump", "packagename", str(apk)], capture_output=True, text=True)
    if out.returncode == 0 and out.stdout.strip():
        return out.stdout.strip()
    sys.exit("give --package: aapt2 could not read the package name")


def read_store(serial):
    result = adb(serial, "exec-out", "run-as", HOST, "cat", STORE)
    if result.returncode != 0:
        sys.exit(f"run-as could not read {STORE}: is the host a debuggable build?")
    return result.stdout


def write_store(serial, data, work):
    """Writes the enable store with the host stopped. adb exec-in drops stdin on some devices (G8441, Android 9), so the
    file goes through /data/local/tmp and a shell pipe into run-as; an empty or missing copy is never written."""
    if not data:
        sys.exit("refusing to write an empty enable store")
    local = work / "enable-store-write.xml"
    local.write_bytes(data)
    adb(serial, "shell", "am", "force-stop", HOST)
    adb(serial, "push", str(local), TMP_STORE, check=True)
    adb(serial, "shell", f"test -s {TMP_STORE} && cat {TMP_STORE} | run-as {HOST} sh -c 'cat > {STORE}'", check=True)
    adb(serial, "shell", "rm", "-f", TMP_STORE)
    if read_store(serial) != data:
        sys.exit("the enable store on the device differs from the bytes just written")


def record(data, package):
    """(enabled, suspended) of [package]: "true" / "false", or "-" for no record."""
    text = data.decode("utf-8", "replace")
    values = []
    for kind in ("enabled", "suspended"):
        match = re.search(rf'name="key_\$_{kind}_plugin_\$_{re.escape(package)}" value="(\w+)"', text)
        values.append(match.group(1) if match else "-")
    return tuple(values)


def is_on(state):
    return state[0] != "false" and state[1] != "true"


def prepared(data, package, mode):
    text = data.decode("utf-8")
    text = re.sub(rf'\s*<boolean name="key_\$_(enabled|suspended)_plugin_\$_{re.escape(package)}" value="\w+" />', "", text)
    if mode in ("off", "on"):
        value = "true" if mode == "on" else "false"
        text = text.replace("</map>", f'    <boolean name="key_$_enabled_plugin_$_{package}" value="{value}" />\n</map>')
    return text.encode("utf-8")


def start_host(serial):
    adb(serial, "shell", "am", "force-stop", HOST)
    activity = shell(serial, f"cmd package resolve-activity --brief -c android.intent.category.LAUNCHER {HOST}")
    adb(serial, "shell", "am", "start", "-n", activity.strip().splitlines()[-1], check=True)
    time.sleep(4)


def open_plugin_center(serial, work):
    local = work / "open_plugin_center.js"
    local.write_text(OPEN_SCRIPT, encoding="utf-8")
    adb(serial, "shell", "mkdir", "-p", DEVICE_DIR, check=True)
    adb(serial, "push", str(local), f"{DEVICE_DIR}/{local.name}", check=True)
    adb(serial, "shell", "am", "start", "-n", f"{HOST}/{RUN_ACTIVITY}", "-e", "path", f"{DEVICE_DIR}/{local.name}",
        check=True)


def bind_failures(serial, package):
    out = adb(serial, "logcat", "-d", "-t", "20000").stdout.decode("utf-8", "replace")
    return sum(1 for l in out.splitlines() if "Failed to discover plugin services for " + package in l)


def short(state):
    return f"{state[0]}/{state[1]}"


def one_run(serial, args, package, original, work, index):
    write_store(serial, prepared(original, package, args.record), work)
    start_host(serial)
    open_plugin_center(serial, work)
    time.sleep(args.settle)
    before = record(read_store(serial), package)
    adb(serial, "logcat", "-c")
    adb(serial, "install", "-t", str(args.plugin_apk), check=True)
    t0 = time.time()
    trace = [(0.0, record(read_store(serial), package))]
    ok = True
    if args.mode == "watch":
        while time.time() - t0 < args.watch:
            state = record(read_store(serial), package)
            if state != trace[-1][1]:
                trace.append((time.time() - t0, state))
        ok = is_on(trace[-1][1]) and all(is_on(s) for _, s in trace[1:])
        detail = " -> ".join(f"{t:.2f}s {short(s)}" for t, s in trace)
    else:
        while time.time() - t0 < args.kill_after:
            state = record(read_store(serial), package)
            if state != trace[-1][1]:
                trace.append((time.time() - t0, state))
        adb(serial, "shell", "am", "force-stop", HOST)
        killed_at = time.time() - t0
        after_kill = record(read_store(serial), package)
        start_host(serial)
        after_restart = record(read_store(serial), package)
        ok = is_on(after_restart)
        detail = (" -> ".join(f"{t:.2f}s {short(s)}" for t, s in trace)
                  + f"; killed at {killed_at:.2f}s: {short(after_kill)}; after restart: {short(after_restart)}")
    failures = bind_failures(serial, package)
    adb(serial, "uninstall", package)
    print(f"{'PASS' if ok else 'FAIL'} run {index} [{args.mode}, record {args.record}, before {short(before)}]: {detail}; "
          f"bind failures {failures}", flush=True)
    return ok


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--plugin-apk", required=True, type=pathlib.Path)
    parser.add_argument("--package", help="package name of the plugin (read with aapt2 when omitted)")
    parser.add_argument("--work", required=True, type=pathlib.Path)
    parser.add_argument("--record", choices=("none", "off", "on"), default="none")
    parser.add_argument("--mode", choices=("watch", "kill"), default="watch")
    parser.add_argument("--kill-after", type=float, default=1.0)
    parser.add_argument("--watch", type=float, default=15.0)
    parser.add_argument("--settle", type=float, default=10.0, help="seconds Plugin Center loads before the install")
    parser.add_argument("--runs", type=int, default=1)
    args = parser.parse_args()
    serial = args.serial
    package = args.package or apk_package(args.plugin_apk)
    args.work.mkdir(parents=True, exist_ok=True)
    if installed(serial, package):
        sys.exit(f"{package} is installed; uninstall it first")

    original = read_store(serial)
    (args.work / "enable-store-backup.xml").write_bytes(original)
    original_md5 = hashlib.md5(original).hexdigest()
    print(f"enable store backup: {len(original)} bytes, md5 {original_md5[:8]}, record before {short(record(original, package))}",
          flush=True)
    results = []
    try:
        for index in range(1, args.runs + 1):
            results.append(one_run(serial, args, package, original, args.work, index))
    finally:
        if installed(serial, package):
            adb(serial, "uninstall", package)
        adb(serial, "shell", "rm", "-rf", DEVICE_DIR)
        write_store(serial, original, args.work)
        restored = hashlib.md5(read_store(serial)).hexdigest()
        results.append(restored == original_md5)
        print(f"{'PASS' if restored == original_md5 else 'FAIL'} enable store restored: md5 {restored[:8]}, host stopped",
              flush=True)
    print(f"total: {sum(results)} / {len(results)} PASS", flush=True)
    return 0 if all(results) else 1


if __name__ == "__main__":
    sys.exit(main())
