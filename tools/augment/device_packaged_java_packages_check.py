"""Java Libraries roadmap P2.3: packaged apps carry the Java packages of the official plugins they use (host
core/plugin/javapackage PackagedJavaPackages / PackagedJavaPackageAssets, ROADMAP D13 - D16 of the Java Libraries plugin).

    py -3.12 -I tools/augment/device_packaged_java_packages_check.py -s SERIAL --host-apk HOST.apk --test-apk TEST.apk \
        --template-apk TEMPLATE.apk --plugin-apk JAVA_LIBRARIES.apk --pinyin4j-apk PINYIN4J.apk --work DIR

--template-apk is the APK Builder Template plugin built from a Runtime Kit of the same host (`:app:generateRuntimeKit`,
then that repository with -Pautojs.apkBuilder.templatePlugin.runtimeKitDir); its debug build, so that the original can
be installed back over it. Steps:

    1. pull the installed host, test package, template plugin and the two plugins to --work, install the given ones;
       a template switched off in Plugin Center is switched on (run-as) and its bytes are put back at the end
    2. PackagedJavaPackagesProducerDeviceTest with both plugins installed: app a (Java Libraries by name, the scan),
       b (computed names, "Java Libraries" checked) and d (Pinyin4j by name); then with Java Libraries uninstalled: app c
       (as a); each payload must hold dex files and Java resources only and match the SHA-256 and size of its descriptor
    3. install the four apps, run each with the plugins uninstalled, then installed, and compare the JP2_RESULT line of
       its script with the expectation: the carried copy serves the classes in both cases (a DexClassLoader over the
       read-only payload under noBackupFilesDir/java-packages/), c gets the packaged-app guidance (printed after the
       final, uncaught call) without the plugin and the installed plugin with it
    4. uninstall the apps, install the originals back (or uninstall what was not there), compare their md5 and delete the
       outputs on the device

Prints one line per check with PASS / FAIL and the key values (payload bytes, entries, dex files, scan time).
"""
import argparse
import hashlib
import json
import pathlib
import re
import subprocess
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import device_bench as db  # noqa: E402

HOST = db.PACKAGE
TEST = f"{HOST}.test"
TEMPLATE = "org.autojs.plugin.apkbuilder.template"
JAVA_LIBRARIES = "io.github.supermonster003.autojs6.plugin.java.libraries"
PINYIN4J = "io.github.supermonster003.autojs6.plugin.pinyin4j"
APPS = {app: f"{HOST}.jp2{app}" for app in "abcd"}
RUNNER = f"{TEST}/androidx.test.runner.AndroidJUnitRunner"
PRODUCER = "org.autojs.autojs.apkbuilder.template.PackagedJavaPackagesProducerDeviceTest"
OUTPUTS = f"/sdcard/Android/data/{HOST}/files"
PRODUCER_RE = re.compile(r"JP2_PRODUCER app=(\w) bytes=(\d+) files=(\[.*?\]) payloads=(\[.*\])$")
NOTICES_RE = re.compile(r"JP2_NOTICES app=(\w) notices=(\[.*\])$")
SCAN_RE = re.compile(r"PackagedJavaPackages: scan (\d+) ms(?:, plan (\d+) ms)?")

JAVA_LIBRARIES_PREFIXES = ["org.apache.commons.lang3", "org.apache.commons.io", "com.fasterxml.jackson"]
# What each app must carry: plugin -> exported prefixes. zh-CN: 每个应用应带入的插件 -> 导出前缀.
CARRIED = {
    "a": {JAVA_LIBRARIES: JAVA_LIBRARIES_PREFIXES},
    "b": {JAVA_LIBRARIES: JAVA_LIBRARIES_PREFIXES},
    "c": {},
    "d": {PINYIN4J: ["net.sourceforge.pinyin4j"]},
}
TITLE = {"a": "Java Libraries", "b": "Java Libraries", "c": "Java Libraries", "d": "Pinyin4j"}
JAVA_LIBRARIES_OK = {"lang3": "ok abc...", "io": "ok hello io", "jackson": 'ok {"k":"v"} v'}
PINYIN4J_OK = {"pinyin": "ok han4", "format": "ok zhong"}
# The packaged app has no Plugin Center: its messages must not send the user there.
# zh-CN: 打包应用没有插件中心, 其消息不应指向那里.
PLUGIN_CENTER = ["Plugin center", "插件中心", "外掛程式中心", "外掛中心"]


# The Plugin Center switches of the host; the producer needs the template plugin switched on.
# zh-CN: 宿主的插件中心开关; 生产者需要模板插件处于开启状态.
ENABLE_STATE = "shared_prefs/plugin_center_enable_state.xml"
TEMPLATE_OFF = f'<boolean name="key_$_enabled_plugin_$_{TEMPLATE}" value="false" />'.encode()
TEMPLATE_ON = f'<boolean name="key_$_enabled_plugin_$_{TEMPLATE}" value="true" />'.encode()


def read_host_file(serial, path):
    """Bytes of [path] in the data directory of the debuggable host, or None when it is missing."""
    if db.adb(serial, "shell", f"run-as {HOST} test -f {path} && echo found").stdout.strip() != "found":
        return None
    return subprocess.run(["adb", "-s", serial, "exec-out", "run-as", HOST, "cat", path], capture_output=True, check=True).stdout


def write_host_file(serial, path, data, work):
    """Replaces [path] in the data directory of the debuggable host (stopped first) with [data] and checks the bytes."""
    local = work / "host-file.tmp"
    remote = "/data/local/tmp/jp2-host-file.tmp"
    local.write_bytes(data)
    try:
        db.adb(serial, "push", str(local), remote, check=True)
        db.adb(serial, "shell", "chmod", "644", remote)
        db.adb(serial, "shell", "am", "force-stop", HOST)
        db.adb(serial, "shell", "run-as", HOST, "cp", remote, path)
    finally:
        db.adb(serial, "shell", "rm", "-f", remote)
        local.unlink(missing_ok=True)
    if read_host_file(serial, path) != data:
        raise RuntimeError(f"{path}: the bytes on the device differ after the write")


def installed(serial, package):
    return f"package:{package}" in db.adb(serial, "shell", "pm", "list", "packages", package).stdout.split()


def code_paths(serial, package):
    return [l.removeprefix("package:").strip() for l in db.adb(serial, "shell", "pm", "path", package).stdout.splitlines() if l.startswith("package:")]


def device_md5(serial, package):
    return sorted(db.adb(serial, "shell", "md5sum", p).stdout.split()[0] for p in code_paths(serial, package))


def install(serial, apk, *flags):
    out = db.adb(serial, "install", "-r", "-t", *flags, str(apk))
    if "Success" not in out.stdout:
        sys.exit(f"install {pathlib.Path(apk).name}: {(out.stdout + out.stderr).strip()[-300:]}")


def backup(serial, work):
    """{package: (local apk, md5) or None} of the packages the check replaces."""
    saved = {}
    for package in (HOST, TEST, TEMPLATE, JAVA_LIBRARIES, PINYIN4J):
        if not installed(serial, package):
            saved[package] = None
            continue
        paths = code_paths(serial, package)
        if len(paths) != 1:
            sys.exit(f"{package}: split APKs are not handled ({len(paths)})")
        local = work / f"original-{package}.apk"
        db.adb(serial, "pull", paths[0], str(local), check=True)
        md5 = hashlib.md5(local.read_bytes()).hexdigest()
        if [md5] != device_md5(serial, package):
            sys.exit(f"{package}: the pulled APK differs from the installed one")
        saved[package] = (local, md5)
    return saved


def produce(serial, apps):
    db.clear_log(serial)
    out = db.adb(serial, "shell", "am", "instrument", "-w", "-r", "-e", "class", PRODUCER, "-e", "autojs.jp2.apps", ",".join(apps), RUNNER).stdout
    if "OK (1 test)" not in out:
        sys.exit(f"producer {apps}: {out.strip()[-800:]}")
    log = db.adb(serial, "logcat", "-d", "-t", str(db.LOG_TAIL)).stdout.splitlines()
    results = {}
    notices = {}
    for line in log:
        match = PRODUCER_RE.search(line)
        if match:
            results[match.group(1)] = (int(match.group(2)), json.loads(match.group(3)), json.loads(match.group(4)))
        match = NOTICES_RE.search(line)
        if match:
            notices[match.group(1)] = json.loads(match.group(2))
    scans = [(int(m.group(1)), int(m.group(2) or 0)) for m in (SCAN_RE.search(l) for l in log) if m]
    return {app: result + (notices.get(app, []),) for app, result in results.items()}, scans


def check_producer(app, result, scan, failures):
    size, files, payloads, notices = result
    wanted = CARRIED[app]
    problems = []
    expected_files = sorted(f"{p}.{ext}" for p in wanted for ext in ("json", "zip"))
    if files != expected_files:
        problems.append(f"files {files} != {expected_files}")
    for payload in payloads:
        pkg = payload["pkg"]
        if pkg not in wanted:
            problems.append(f"unexpected payload {pkg}")
            continue
        if sorted(payload["exports"]) != sorted(wanted[pkg]):
            problems.append(f"{pkg}: exports {payload['exports']}")
        for key in ("shaOk", "sizeOk", "sorted"):
            if not payload[key]:
                problems.append(f"{pkg}: {key} false")
        if payload["dex"] < 1:
            problems.append(f"{pkg}: no dex file")
        if payload["forbidden"]:
            problems.append(f"{pkg}: excluded entries {payload['forbidden']}")
        if pkg == PINYIN4J and payload["pinyindb"] < 1:
            problems.append(f"{pkg}: no pinyindb resource")
    prefixes = next(iter(wanted.values())) if wanted else JAVA_LIBRARIES_PREFIXES
    if len(notices) != 1:
        problems.append(f"{len(notices)} notices")
    elif f'"{TITLE[app]}"' not in notices[0] or not all(p in notices[0] for p in prefixes):
        problems.append("notice does not name the plugin and its packages")
    # The packaged notice names no version; the not-installed one names the minimum version.
    # zh-CN: 已带入的提示不含版本; 未安装的提示含最低版本.
    elif ("1.0.0" in notices[0]) != (app == "c"):
        problems.append("notice of the wrong kind")
    status = "FAIL" if problems else "PASS"
    failures += [f"producer {app}: {p}" for p in problems]
    timing = f" scan {scan[0]} ms, plan {scan[1]} ms" if scan else ""
    details = " ".join(f"{p['pkg'].rsplit('.', 1)[-1]}: bytes={p['size']} entries={p['entries']} dex={p['dex']} pinyindb={p['pinyindb']}" for p in payloads)
    print(f"producer {app}: {status} app-bytes={size} payloads={len(payloads)}{timing} {details}".rstrip())
    for problem in problems:
        print(f"  {problem}")
    print(f"  notice: {notices[0] if notices else '-'}")


def run_app(serial, app, wait=45, settle=10):
    """(JP2_RESULT of the script, whether it reached JP2_END, the guidance line printed after its uncaught error)."""
    package = APPS[app]
    db.adb(serial, "shell", "am", "force-stop", package)
    db.clear_log(serial)
    db.adb(serial, "shell", "monkey", "-p", package, "-c", "android.intent.category.LAUNCHER", "1")
    results, ended, guidance = None, False, None
    deadline = time.time() + wait
    while time.time() < deadline:
        time.sleep(1)
        lines = db.console_lines(serial)
        if results is None:
            for line in lines:
                start = line.find("JP2_RESULT ")
                if start >= 0:
                    results = json.loads(line[start + len("JP2_RESULT "):])
                    deadline = time.time() + settle
                    break
        if results is not None:
            ended = any("JP2_END" in line for line in lines)
            guidance = next((line for line in lines if f'"{TITLE[app]}"' in line), None)
            if ended or guidance:
                break
    db.adb(serial, "shell", "am", "force-stop", package)
    return results, ended, guidance


def expected(app, plugins):
    """{item: "ok ..." or "throws"} for [app] with the plugins installed or not."""
    if app == "d":
        return {**PINYIN4J_OK, "loader": "ok packaged", "copy": "ok true false"}
    if app != "c":
        return {**JAVA_LIBRARIES_OK, "loader": "ok packaged", "copy": "ok true false"}
    if plugins:
        return {**JAVA_LIBRARIES_OK, "loader": "ok installed", "copy": "ok false false"}
    return {"lang3": "throws", "io": "throws", "jackson": "throws", "loader": "throws", "copy": "ok false false"}


# What the error of each failing probe says: Rhino names the package where a script constructs a class of it, only the
# method where the script calls one. zh-CN: 每个失败探针的错误内容: 构造类时 Rhino 给出包名, 调用方法时只给出方法名.
THROWS = {
    "lang3": "abbreviate is not a function, it is object.",
    "io": "toString is not a function, it is object.",
    "jackson": "[JavaPackage com.fasterxml.jackson.databind.ObjectMapper]",
    "loader": "[JavaPackage com.fasterxml.jackson.",
}


def check_run(app, plugins, run, failures):
    state = "plugins" if plugins else "no-plugins"
    results, ended, guidance = run
    if results is None:
        failures.append(f"run {app} {state}: no JP2_RESULT")
        print(f"run {app} {state}: FAIL no JP2_RESULT")
        return
    problems = []
    missing = False
    for item, want in expected(app, plugins).items():
        got = results.get(item, "")
        if want == "throws":
            missing = True
            if not got.startswith("throws | ") or THROWS[item] not in got:
                problems.append(f"{item}: {got[:200]}")
        elif got != want:
            problems.append(f"{item}: {got[:200]}")
    # The final uncaught call: a missing plugin ends the script with the packaged-app guidance printed after the error
    # (the minimum version, no Plugin Center), otherwise the script reaches its end mark.
    # zh-CN: 最后一次未捕获的调用: 缺少插件时脚本以错误结束, 其后打印打包应用的指引 (含最低版本, 不指向插件中心), 否则脚本输出结束标记.
    if missing:
        if ended:
            problems.append("reached JP2_END without the plugin")
        if guidance is None:
            problems.append("no guidance after the uncaught error")
        elif "org.apache.commons.lang3" not in guidance or "1.0.0" not in guidance or any(word in guidance for word in PLUGIN_CENTER):
            problems.append(f"guidance: {guidance[:200]}")
    else:
        if not ended:
            problems.append("no JP2_END")
        if guidance is not None:
            problems.append(f"unexpected guidance: {guidance[:200]}")
    failures += [f"run {app} {state}: {p}" for p in problems]
    ok = sum(1 for v in results.values() if v.startswith("ok "))
    print(f"run {app} {state}: {'FAIL' if problems else 'PASS'} ok={ok} throws={len(results) - ok} end={ended} loader={results.get('loader', '-')[:40]} copy={results.get('copy', '-')}")
    for problem in problems:
        print(f"  {problem}")
    if missing and guidance is not None:
        print(f"  guidance: {guidance}")


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--host-apk", required=True)
    parser.add_argument("--test-apk", required=True)
    parser.add_argument("--template-apk", required=True)
    parser.add_argument("--plugin-apk", required=True, help="the Java Libraries plugin")
    parser.add_argument("--pinyin4j-apk", required=True, help="the Pinyin4j plugin (1.4.0 or later)")
    parser.add_argument("--work", required=True, help="local directory for the backups and the produced apps")
    args = parser.parse_args()
    serial = args.serial
    work = pathlib.Path(args.work)
    work.mkdir(parents=True, exist_ok=True)
    if any(installed(serial, package) for package in APPS.values()):
        sys.exit("a JP2 app is installed already")

    a11y_before = db.adb(serial, "shell", "settings", "get", "secure", "enabled_accessibility_services").stdout.strip()
    saved = backup(serial, work)
    print("backup: " + ", ".join(f"{p.rsplit('.', 1)[-1]} {s[1][:8] if s else '-'}" for p, s in saved.items()))
    failures = []
    enable_state = None
    try:
        for apk in (args.host_apk, args.test_apk, args.template_apk, args.plugin_apk, args.pinyin4j_apk):
            install(serial, apk)
        # A template switched off in Plugin Center is not offered to the producer; switch it on for the check and put the
        # bytes back afterwards, so the settings of the user stay as they were.
        # zh-CN: 在插件中心关闭的模板不会提供给生产者; 检查期间打开它, 结束后按字节还原, 维护者的设置保持不变.
        state = read_host_file(serial, ENABLE_STATE)
        if state is not None and TEMPLATE_OFF in state:
            enable_state = state
            write_host_file(serial, ENABLE_STATE, state.replace(TEMPLATE_OFF, TEMPLATE_ON), work)
            print("note: the template plugin is switched off in Plugin Center, switched on for the check")

        produced, scans = produce(serial, ["a", "b", "d"])
        db.adb(serial, "uninstall", JAVA_LIBRARIES)
        produced_c, scans_c = produce(serial, ["c"])
        produced.update(produced_c)
        # One scan line per build, in the order of the apps. zh-CN: 每次构建一行扫描记录, 顺序同应用.
        timings = dict(zip("abd", scans))
        timings["c"] = scans_c[0] if scans_c else None
        for app in "abcd":
            if app not in produced:
                sys.exit(f"producer {app}: no JP2_PRODUCER line")
            check_producer(app, produced[app], timings.get(app), failures)
            local = work / f"jp2-{app}.apk"
            db.adb(serial, "pull", f"{OUTPUTS}/jp2-{app}.apk", str(local), check=True)
            install(serial, local)

        db.adb(serial, "uninstall", PINYIN4J)
        for plugins in (False, True):
            if plugins:
                install(serial, args.plugin_apk)
                install(serial, args.pinyin4j_apk)
            for app in "abcd":
                check_run(app, plugins, run_app(serial, app), failures)
    finally:
        if enable_state is not None:
            # Still the debuggable host here. zh-CN: 此时仍是可调试的宿主.
            try:
                write_host_file(serial, ENABLE_STATE, enable_state, work)
                print("enable state: restored")
            except (OSError, RuntimeError, subprocess.CalledProcessError) as e:
                failures.append(f"restore {ENABLE_STATE}: {e}")
        for package in APPS.values():
            db.adb(serial, "uninstall", package)
        db.adb(serial, "shell", "rm", "-f", *(f"{OUTPUTS}/jp2-{app}.apk" for app in "abcd"))
        restored = []
        for package, entry in saved.items():
            name = package.rsplit(".", 1)[-1]
            if entry is None:
                if installed(serial, package):
                    db.adb(serial, "uninstall", package)
                restored.append(f"{name} removed")
                continue
            install(serial, entry[0], "-d")
            same = device_md5(serial, package) == [entry[1]]
            restored.append(f"{name} {'md5 ok' if same else 'MD5 DIFFERS'}")
            if not same:
                failures.append(f"restore {package}: md5 differs")
        print("restore: " + ", ".join(restored))
        a11y_after = db.adb(serial, "shell", "settings", "get", "secure", "enabled_accessibility_services").stdout.strip()
        if a11y_after != a11y_before:
            # Reinstalling may drop an enabled service; turning it on again is left to the user.
            # zh-CN: 重装可能使已启用的无障碍服务失效, 由维护者重新开启.
            print(f"note: enabled accessibility services changed ({len(a11y_before.split(':'))} -> {len(a11y_after.split(':'))}), turn them on again on the device")
    print(f"Java Libraries P2.3 device check: {'FAIL' if failures else 'PASS'} ({len(failures)} failures)")
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
