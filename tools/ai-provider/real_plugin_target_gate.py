"""Outer transaction for the opt-in real 3-Stone AI cases of AiProviderTargetListingAndroidConformanceTest.

The two real-plugin methods never touch the plugin's private files; this script owns provisioning and cleanup.
With ``--fake-apk`` it also runs the fake-provider cases of the three Android AI provider conformance classes
(handshake, session, target listing) while the real plugin is installed beside them:

    py -3.12 -I tools/ai-provider/real_plugin_target_gate.py -s SERIAL --host-apk HOST.apk --test-apk TEST.apk
        --plugin-apk PLUGIN.apk [--fake-apk FAKE.apk] [--case all|listing|default|fake] [--allow-physical]

1. Preflight: an emulator (``ro.kernel.qemu=1``; ``--allow-physical`` lifts this), and the host, the
   instrumentation, the real plugin (and the fake provider when ``--fake-apk`` is given) absent for every user,
   with every reserved external ``Android/{data,media,obb}/<package>`` path absent.
2. Install the APKs and compare each artifact SHA-256 with the installed ``base.apk``.
3. Per case, clear the plugin data, write catalog-only fixtures through ``run-as`` (eight-byte files that are not
   LiteRT-LM models, plus a schema-3 ``files/models/catalog.json``) and run the exact method with its arguments:
   - ``listing``: three rows, ``realTargetListing`` arguments with the model IDs in catalog order (sorted by ID);
     no frozen generation, since 1.7.0 generations are digests the transaction cannot compute.
   - ``default``: two rows with the first selected, so the merged default is ``local:<first>``; the method chooses
     ``local:<second>`` on the "Default target" row and checks Binder and restart persistence. Afterwards the
     plugin's ``files/ai-default-target/default-target`` must name the chosen target. A system ANR or crash
     dialog in front (slow ``-no-window`` emulators show one for SystemUI) is closed first with the
     ``CLOSE_SYSTEM_DIALOGS`` broadcast; nothing is tapped.
4. Run each of the three classes without opt-in arguments: every method must be skipped by its assumption.
5. With ``--fake-apk`` (``--case fake`` runs only this step and the previous one): run each class with its own
   fake-provider argument, ``AiProviderAndroidConformanceTest`` and ``AiProviderSessionAndroidConformanceTest``
   whole and the fake method of the listing class, and require every method to pass. All three classes declare the
   production host capabilities (``AiProviderConformanceHost``).
6. Uninstall everything installed here and repeat the preflight absence checks.

The script prints one PASS / FAIL line per step or method with key numbers, and ``RESULT PASS`` or ``RESULT FAIL``
last.
Running it uninstalls the packages and wipes their data, so the preflight refuses a device that has any of them.
A ``-read-only`` emulator whose image already carries some of them can pass ``--reset-emulator-packages``: the
script removes them first, and the instance discards that change when it exits.

zh-CN: AiProviderTargetListingAndroidConformanceTest 中两个真实 3-Stone AI 用例的外层事务. 两个方法都不碰插件私有文件,
由本脚本负责准备与清理: 预检 (默认只允许模拟器, 相关包对所有用户都不存在, 预留的外部 data / media / obb 路径都不存在),
安装并核对 SHA-256, 每个用例先清插件数据再经 run-as 写只作目录行的 8 字节文件与 schema 3 目录, 带参数运行对应方法,
UI 用例前先用 CLOSE_SYSTEM_DIALOGS 广播关掉盖在前面的系统无响应 / 崩溃对话框 (不点按), 再不带参数运行三个一致性类
(全部应被跳过); 给了 --fake-apk 时, 再带各自的假提供者参数运行握手类, 会话类的全部方法与列表类的假提供者方法
(真实插件同时装着; --case fake 只跑这一步与跳过检查), 最后卸载并复查. 每步或每个方法一行 PASS / FAIL 与关键数值,
最后一行 RESULT.
"""
from __future__ import annotations

import argparse
import base64
import hashlib
import json
import pathlib
import re
import subprocess
import sys

HOST = "org.autojs.autojs6"
TEST = f"{HOST}.test"
PLUGIN = "io.github.supermonster003.autojs6.plugin.threestoneai"
FAKE = "org.autojs.plugin.ai.provider.fake"
RUNNER = f"{TEST}/androidx.test.runner.AndroidJUnitRunner"
TEST_PACKAGE = "org.autojs.autojs.core.plugin.ai"
TEST_CLASS = f"{TEST_PACKAGE}.AiProviderTargetListingAndroidConformanceTest"
HANDSHAKE_CLASS = f"{TEST_PACKAGE}.AiProviderAndroidConformanceTest"
SESSION_CLASS = f"{TEST_PACKAGE}.AiProviderSessionAndroidConformanceTest"
LISTING_METHOD = "exactRealPluginListsExternallyProvisionedThreeModelCatalogAcrossStablePages"
DEFAULT_METHOD = "exactRealPluginDefaultTargetPersistsAcrossManagerProcessRestartAndOnlyMovesBinderDefault"
FAKE_METHOD = "exactComponentTargetListingRevalidatesAndCollectsAllFakeModels"
LISTING_ARG = "autojs.aiProvider.realTargetListing.conformance"
DEFAULT_ARG = "autojs.aiProvider.realDefaultTarget.conformance"
FAKE_ARG = "autojs.aiProvider.targetListing.conformance.enabled"
# Fake-provider runs: label, class, single method (None runs the whole class), opt-in argument.
# zh-CN: 假提供者运行: 标签, 类, 单个方法 (None 表示整个类), 开关参数.
FAKE_RUNS = (
    ("handshake", HANDSHAKE_CLASS, None, "autojs.aiProvider.conformance.enabled"),
    ("session", SESSION_CLASS, None, "autojs.aiProvider.session.conformance.enabled"),
    ("listing", TEST_CLASS, FAKE_METHOD, FAKE_ARG),
)
INSTRUMENTATION_CODES = {0: "passed", -1: "error", -2: "failed", -3: "ignored", -4: "assumption-skipped"}
EXTERNAL_KINDS = ("data", "media", "obb")
MODELS_DIR = "files/models"
DEFAULT_TARGET_FILE = "files/ai-default-target/default-target"
IMPORTED_AT_MILLIS = 1_763_020_800_000

# Eight-byte catalog-only rows; the display names avoid every recommended model name and file name.
# zh-CN: 只作目录行的 8 字节文件; 显示名避开所有推荐模型的名称与文件名.
FIXTURES = (
    ("p9fixa01", "P9 Fixture Alpha"),
    ("p9fixb02", "P9 Fixture Beta"),
    ("p9fixc03", "P9 Fixture Gamma"),
)

failures: list[str] = []


def report(ok: bool, step: str, detail: str = "") -> bool:
    print(f"{'PASS' if ok else 'FAIL'} {step}" + (f": {detail}" if detail else ""), flush=True)
    if not ok:
        failures.append(step)
    return ok


def adb(serial: str, *args: str, timeout: int = 600) -> subprocess.CompletedProcess:
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, timeout=timeout)


def shell(serial: str, command: str, timeout: int = 600) -> str:
    return adb(serial, "shell", command, timeout=timeout).stdout.decode("utf-8", "replace")


def sha256_file(path: pathlib.Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def users(serial: str) -> list[int]:
    found = [int(m) for m in re.findall(r"UserInfo\{(\d+):", shell(serial, "pm list users"))]
    return found or [0]


def packages() -> list[str]:
    return [HOST, TEST, PLUGIN] + ([FAKE] if fake_apk else [])


def installed_rows(serial: str, user_ids: list[int], names: list[str]) -> list[str]:
    rows = []
    for user in user_ids:
        listed = set(shell(serial, f"pm list packages --user {user}").split())
        rows += [f"{name}@{user}" for name in names if f"package:{name}" in listed]
    return rows


def external_paths(user_ids: list[int], names: list[str]) -> list[str]:
    return [f"/storage/emulated/{user}/Android/{kind}/{name}"
            for user in user_ids for name in names for kind in EXTERNAL_KINDS]


def present_paths(serial: str, paths: list[str]) -> list[str]:
    script = "; ".join(f"[ -e '{p}' ] && echo '{p}'" for p in paths) + "; true"
    return [line.strip() for line in shell(serial, script).splitlines() if line.strip()]


def absence(serial: str, label: str) -> bool:
    user_ids = users(serial)
    names = packages()
    rows = installed_rows(serial, user_ids, names)
    paths = external_paths(user_ids, names)
    left = present_paths(serial, paths)
    return report(
        not rows and not left,
        f"{label} absence",
        f"users {user_ids}, {len(names)} packages installed rows {len(rows)}, "
        f"external paths absent {len(paths) - len(left)}/{len(paths)}" + (f", present {rows + left}" if rows or left else ""),
    )


def reset_emulator_packages(serial: str) -> None:
    """Removes preinstalled copies from an emulator; a -read-only instance discards this on exit."""
    user_ids = users(serial)
    names = packages()
    removed = []
    for row in installed_rows(serial, user_ids, names):
        name = row.split("@", 1)[0]
        if name not in removed:
            adb(serial, "uninstall", name)
            removed.append(name)
    left = present_paths(serial, external_paths(user_ids, names))
    for path in left:
        shell(serial, f"rm -rf '{path}'")
    print(f"INFO emulator reset: uninstalled {removed or 'nothing'}, deleted {len(left)} external paths", flush=True)


def install(serial: str, apk: pathlib.Path, package: str) -> bool:
    out = adb(serial, "install", "-t", str(apk))
    text = (out.stdout + out.stderr).decode("utf-8", "replace")
    if "Success" not in text:
        return report(False, f"install {package}", text.strip()[-300:])
    paths = [l.removeprefix("package:").strip() for l in shell(serial, f"pm path {package}").splitlines()
             if l.startswith("package:")]
    base = next((p for p in paths if p.endswith("/base.apk")), None)
    device_hash = shell(serial, f"sha256sum {base}").split()[0] if base else "missing"
    artifact_hash = sha256_file(apk)
    return report(device_hash == artifact_hash, f"install {package}", f"sha256 {artifact_hash} (installed base.apk matches)"
                  if device_hash == artifact_hash else f"artifact {artifact_hash} != installed {device_hash}")


def write_private(serial: str, relative: str, data: bytes) -> None:
    # Base64 on the command line: stdin through `adb exec-in` did not reach run-as from a Windows host.
    # zh-CN: 用命令行传 base64: 在 Windows 主机上经 `adb exec-in` 的 stdin 到不了 run-as.
    encoded = base64.b64encode(data).decode("ascii")
    shell(serial, f"run-as {PLUGIN} sh -c 'echo {encoded} | base64 -d > {relative}'")
    if read_private(serial, relative).encode("utf-8") != data:
        raise RuntimeError(f"run-as write {relative} did not round-trip")


def read_private(serial: str, relative: str) -> str:
    return adb(serial, "exec-out", "run-as", PLUGIN, "cat", relative).stdout.decode("utf-8", "replace")


def provision(serial: str, count: int) -> list[dict]:
    """Clears the plugin data and writes [count] catalog-only rows; the first row is selected."""
    shell(serial, f"am force-stop {PLUGIN}")
    cleared = shell(serial, f"pm clear {PLUGIN}").strip()
    if cleared != "Success":
        raise RuntimeError(f"pm clear {PLUGIN}: {cleared}")
    shell(serial, f"run-as {PLUGIN} mkdir -p {MODELS_DIR}")
    entries = []
    for content, name in FIXTURES[:count]:
        data = content.encode("ascii")
        digest = hashlib.sha256(data).hexdigest()
        entry = {
            "modelId": f"litertlm.{digest[:32]}",
            "displayName": name,
            "fileName": f"model-{digest}.litertlm",
            "sizeBytes": len(data),
            "sha256": digest,
            "importedAtMillis": IMPORTED_AT_MILLIS,
            "healthStatus": "not_checked",
        }
        write_private(serial, f"{MODELS_DIR}/{entry['fileName']}", data)
        entries.append(entry)
    catalog = {
        "schema": 3,
        "revision": 1,
        "selectedModelId": entries[0]["modelId"],
        "entries": sorted(entries, key=lambda e: e["modelId"]),
    }
    write_private(serial, f"{MODELS_DIR}/catalog.json", json.dumps(catalog, separators=(",", ":")).encode("utf-8"))
    listed = shell(serial, f"run-as {PLUGIN} ls -l {MODELS_DIR}")
    sizes = re.findall(r"\s(\d+)\s+\S+\s+\S+\s+model-[0-9a-f]{64}\.litertlm", listed)
    if len(sizes) != count or any(int(s) != 8 for s in sizes):
        raise RuntimeError(f"fixture files not as expected: {len(sizes)} rows")
    shell(serial, f"am force-stop {PLUGIN}")
    return entries


def instrument(serial: str, method: str | None, extras: dict[str, str], test_class: str = TEST_CLASS) -> dict:
    args = ["shell", "am", "instrument", "-w", "-r"]
    for key, value in extras.items():
        args += ["-e", key, value]
    args += ["-e", "class", f"'{test_class}#{method}'" if method else test_class, RUNNER]
    text = adb(serial, *args, timeout=900).stdout.decode("utf-8", "replace")
    results: dict[str, int] = {}
    stacks: dict[str, str] = {}
    current_test = None
    current_stack: list[str] = []
    in_stack = False
    for line in text.splitlines():
        if line.startswith("INSTRUMENTATION_STATUS: test="):
            current_test = line.split("=", 1)[1]
            in_stack = False
        elif line.startswith("INSTRUMENTATION_STATUS: stack="):
            in_stack = True
            current_stack = [line.split("=", 1)[1]]
        elif line.startswith("INSTRUMENTATION_STATUS_CODE:"):
            code = int(line.split(":", 1)[1])
            if current_test and code != 1:
                results[current_test] = code
                if current_stack:
                    stacks[current_test] = " | ".join(s.strip() for s in current_stack[:3])[:400]
            current_stack = []
            in_stack = False
        elif line.startswith("INSTRUMENTATION_STATUS:"):
            in_stack = False
        elif in_stack:
            current_stack.append(line)
    time_match = re.search(r"^Time: ([0-9.,]+)", text, re.M)
    code_match = re.search(r"^INSTRUMENTATION_CODE: (-?\d+)", text, re.M)
    ok_match = re.search(r"^OK \((\d+) tests?\)", text, re.M)
    return {
        "results": results,
        "stacks": stacks,
        "time": time_match.group(1) if time_match else "?",
        "code": int(code_match.group(1)) if code_match else None,
        "ok": int(ok_match.group(1)) if ok_match else None,
    }


def run_listing(serial: str, device_serial: str) -> None:
    entries = provision(serial, 3)
    model_ids = [e["modelId"] for e in sorted(entries, key=lambda e: e["modelId"])]
    run = instrument(serial, LISTING_METHOD, {
        f"{LISTING_ARG}.enabled": "true",
        f"{LISTING_ARG}.serial": device_serial,
        f"{LISTING_ARG}.modelIds": ",".join(model_ids),
    })
    ok = run["ok"] == 1 and run["code"] == -1 and run["results"].get(LISTING_METHOD) == 0
    report(ok, f"case listing ({LISTING_METHOD})",
           f"OK ({run['ok']} test), time {run['time']} s, model IDs {','.join(model_ids)}" if ok
           else f"code {run['code']}, results {run['results']}, {run['stacks'].get(LISTING_METHOD, '')}")


def focused_window(serial: str) -> str:
    match = re.search(r"mCurrentFocus=Window\{\S+ u\d+ ([^}]*)\}", shell(serial, "dumpsys window displays"))
    return match.group(1).strip() if match else "?"


def close_system_dialogs(serial: str) -> bool:
    """A system ANR or crash dialog (slow -no-window emulators show them for SystemUI) covers the plugin window.

    zh-CN: 系统的无响应 / 崩溃对话框 (无窗口模拟器上 SystemUI 常出现) 会盖住插件窗口, UI 用例开始前先关掉.
    """
    before = focused_window(serial)
    if not re.match(r"Application (Not Responding|Error)", before):
        return True
    shell(serial, "am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS")
    after = focused_window(serial)
    if re.match(r"Application (Not Responding|Error)", after):
        return report(False, "system dialog", f"{before} still in front after CLOSE_SYSTEM_DIALOGS")
    print(f"INFO system dialog closed before the UI case: {before}", flush=True)
    return True


def run_default(serial: str, device_serial: str) -> None:
    entries = provision(serial, 2)
    if not close_system_dialogs(serial):
        return
    initial = f"local:{entries[0]['modelId']}"
    chosen = f"local:{entries[1]['modelId']}"
    run = instrument(serial, DEFAULT_METHOD, {
        f"{DEFAULT_ARG}.enabled": "true",
        f"{DEFAULT_ARG}.serial": device_serial,
        f"{DEFAULT_ARG}.initialDefaultTargetId": initial,
        f"{DEFAULT_ARG}.chosenTargetId": chosen,
    })
    ok = run["ok"] == 1 and run["code"] == -1 and run["results"].get(DEFAULT_METHOD) == 0
    report(ok, f"case default ({DEFAULT_METHOD})",
           f"OK ({run['ok']} test), time {run['time']} s, {initial} -> {chosen}" if ok
           else f"code {run['code']}, results {run['results']}, {run['stacks'].get(DEFAULT_METHOD, '')}")
    stored = read_private(serial, DEFAULT_TARGET_FILE).splitlines()
    report(stored == ["v1", chosen], "case default stored target", f"{DEFAULT_TARGET_FILE} = {stored}")


def run_skip_check(serial: str) -> None:
    for label, test_class in (("listing", TEST_CLASS), ("handshake", HANDSHAKE_CLASS), ("session", SESSION_CLASS)):
        run = instrument(serial, None, {}, test_class)
        skipped = sorted(name for name, code in run["results"].items() if code == -4)
        other = {name: code for name, code in run["results"].items() if code != -4}
        expected_ok = set(skipped) == {FAKE_METHOD, LISTING_METHOD, DEFAULT_METHOD} if test_class == TEST_CLASS \
            else bool(skipped)
        ok = expected_ok and not other and run["code"] == -1
        report(ok, f"no-argument {label} run skips every opt-in method",
               f"{len(run['results'])} tests, {len(skipped)} assumption-skipped, time {run['time']} s" if ok
               else f"code {run['code']}, skipped {skipped}, other {other}")


def run_fake(serial: str) -> None:
    """Runs every fake-provider case with its argument: one line per method, then one line per class.

    zh-CN: 带参数运行全部假提供者用例: 每个方法一行, 每个类再一行汇总.
    """
    for label, test_class, method, argument in FAKE_RUNS:
        run = instrument(serial, method, {argument: "true"}, test_class)
        results = run["results"]
        for name, code in results.items():
            report(code == 0, f"fake {label} {name}", INSTRUMENTATION_CODES.get(code, f"code {code}") +
                   ("" if code == 0 else f", {run['stacks'].get(name, '')}"))
        expected = {method} if method else set(results)
        ok = bool(results) and set(results) == expected and all(code == 0 for code in results.values()) \
            and run["ok"] == len(results) and run["code"] == -1
        passed = sum(1 for code in results.values() if code == 0)
        report(ok, f"fake {label} class {test_class.rsplit('.', 1)[1]}",
               f"{passed}/{len(results)} passed, OK ({run['ok']}), time {run['time']} s" if ok
               else f"{passed}/{len(results)} passed, OK {run['ok']}, code {run['code']}")


def cleanup(serial: str, installed: list[str]) -> None:
    for package in reversed(installed):
        out = adb(serial, "uninstall", package).stdout.decode("utf-8", "replace").strip()
        report(out == "Success", f"uninstall {package}", out[-120:])


fake_apk: pathlib.Path | None = None


def main() -> int:
    global fake_apk
    parser = argparse.ArgumentParser(description=__doc__.split("\n", 1)[0])
    parser.add_argument("-s", "--serial", required=True, help="adb transport serial")
    parser.add_argument("--host-apk", type=pathlib.Path, required=True)
    parser.add_argument("--test-apk", type=pathlib.Path, required=True)
    parser.add_argument("--plugin-apk", type=pathlib.Path, required=True)
    parser.add_argument("--fake-apk", type=pathlib.Path,
                        help="also run the fake-provider cases of the handshake, session and listing classes")
    parser.add_argument("--case", choices=("all", "listing", "default", "fake"), default="all",
                        help="fake: only the fake-provider cases (needs --fake-apk) and the no-argument skip check")
    parser.add_argument("--allow-physical", action="store_true", help="allow a non-emulator device")
    parser.add_argument("--reset-emulator-packages", action="store_true",
                        help="emulator only (meant for -read-only instances): uninstall preinstalled copies of the "
                             "packages and delete their external paths before the preflight")
    args = parser.parse_args()
    if args.case == "fake" and not args.fake_apk:
        parser.error("--case fake needs --fake-apk")
    fake_apk = args.fake_apk
    serial = args.serial

    state = adb(serial, "get-state").stdout.decode().strip()
    if state != "device":
        report(False, "device", f"{serial} state {state or 'missing'}")
        return 1
    emulator = shell(serial, "getprop ro.kernel.qemu").strip() == "1"
    device_serial = shell(serial, "getprop ro.serialno").strip() or shell(serial, "getprop ro.boot.serialno").strip()
    sdk = shell(serial, "getprop ro.build.version.sdk").strip()
    abi = shell(serial, "getprop ro.product.cpu.abi").strip()
    if not report(emulator or args.allow_physical, "device",
                  f"{serial}, ro.serialno {device_serial}, API {sdk}, {abi}, emulator {emulator}"):
        print("RESULT FAIL")
        return 1
    if args.reset_emulator_packages:
        if not report(emulator, "emulator reset", "allowed on emulators only" if emulator else "refused on a physical device"):
            print("RESULT FAIL")
            return 1
        reset_emulator_packages(serial)
    if not absence(serial, "preflight"):
        print("RESULT FAIL")
        return 1

    installed: list[str] = []
    try:
        for apk, package in ((args.host_apk, HOST), (args.test_apk, TEST), (args.plugin_apk, PLUGIN)) + (
                ((fake_apk, FAKE),) if fake_apk else ()):
            ok = install(serial, apk, package)
            if installed_rows(serial, [0], [package]):
                installed.append(package)
            if not ok:
                raise RuntimeError(f"install {package} failed")
        if args.case in ("all", "listing"):
            run_listing(serial, device_serial)
        if args.case in ("all", "default"):
            run_default(serial, device_serial)
        run_skip_check(serial)
        if fake_apk:
            run_fake(serial)
    except (RuntimeError, subprocess.TimeoutExpired) as error:
        report(False, "transaction", str(error)[:300])
    finally:
        cleanup(serial, installed)
        absence(serial, "post-cleanup")
    print(f"RESULT {'FAIL' if failures else 'PASS'}" + (f" ({len(failures)} failed: {', '.join(failures)})" if failures else ""))
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
