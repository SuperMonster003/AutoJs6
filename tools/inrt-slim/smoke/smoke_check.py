"""Packaged app smoke of the inrt template (docs/inrt-slim/ROADMAP.md P0.4).

Chain: host `:app:generateRuntimeKit` -> template plugin built with that Runtime Kit -> install host, host test APK and
template plugin -> the host builds the sample project through the remote build (InrtSlimSmokeProducerDeviceTest, the real
APK Builder template plugin) -> install and run the packaged app -> judge by the receipt file the app writes into its
external files directory (not by logcat). One PASS / FAIL line per item with key values only.

Variants (directories next to this script, `project.json` plus files):
- `smoke` (project/): XML layout with a drawable referenced by name, WebView with a JavaAdapter WebViewClient, JavaAdapter
  over an abstract class, runtime.loadJar of a jar in the project and runtime.loadAar of an AAR in the project (both built
  here from jar-src/ with javac; packaging converts them to DEX, P2.5), runtime.loadJar of a jar of class files written at
  runtime (loaded where the app has D8, refused with the error that names it where not, P2.2), a disposable timed
  task, a floating window, accessibility selector, the layout inspection (its bounds window opens from the broadcast and
  its menu has no "generate code", D23; required with `--layout-inspection`, info otherwise), notification listener,
  app.startActivity('console'), runtime.loadJarWithClasspath of a jar compiled against another jar, both written at runtime
  (compiled locally where the app has D8, refused where not, P6.13), the R8 routes runtime.loadJarWithR8 /
  runtime.retraceR8Stack throwing "only available in AutoJs6" with the R8_COMPILER feature (required with
  `--compile-support`, info otherwise), a JVM source file (`.java`) launched like engines.execScriptFile ending with "only
  available in AutoJs6" and the JVM_SOURCE feature (`.kt` too since P6.20; required with `--jvm-source`, info otherwise,
  P6.27), the "only available in AutoJs6" errors of a Python file, a Lua file, a "quickjs" directive, a TypeScript file
  launched at runtime, the ApkBuilder build steps and classes of five libraries only AutoJs6 includes (the console line
  after the error), and the inert debugging module (required with `--packaged-unavailable`, info otherwise, P6.20) and, with
  `--zxing-jar JAR`, the docs example of a project that brings its own ZXing core jar as libs/core-3.4.1.jar
  (runtime.loadJar, then a 240 x 240 QR code matrix, D51);
- `minimal` (minimal/): one script, no library, default options; the size of its APK is the S6 sample metric;
- `typescript` (typescript/): a TypeScript project (main.ts importing lib/value.ts) that the host compiles when it packages
  it (the TypeScript compiler plugin must be on the device, `--plugin-apk`); the packaged app runs the JavaScript (P6.13).
`--set VARIANT.KEY=JSON` overrides a project.json field of a variant (for example the build options of P1.5 / P2.6 / P3.3).
Every packaged APK must number its dex files classes.dex .. classesN.dex without gaps (the template plugin appends the
"Runtime DEX Compilation" add-on after the template's, P2.4). `--runtime-dex auto` also requires the add-on (the D8 class
in a dex file and resources/new_api_database.ser) exactly when the libs of the variant select that library, and the smoke
item loadJarRuntime to report D8 accordingly; `present` / `absent` force the expectation, `any` (default) checks neither.
When a variant sets `locales` (or the build page saved one), the language configurations of the packaged resources
(aapt2 `dump configurations`) must be exactly the kept ones of the protocol rule (3.3.1: the selected tags plus `en`).
`--producer build-page` builds through the build page instead (BuildPageProducerDeviceTest, batch 4 of the roadmap):
`--build-page-runtime-dex checked|unchecked` sets the "Runtime DEX compilation" check box first (`leave`, default, keeps
what the page loaded), the precheck prompt is answered with "Continue", `auto` then reads the libs the page saved, and
the lines of the success dialog (build result notices, Q47) are printed. `--shots PREFIX` pulls the screenshots of the
page, the precheck prompt and the success dialog into --work; `--locale TAGS` / `--orientation portrait|landscape` set
the app language (Android 13+) and the orientation of the page for the build.

Before launching the smoke app the script grants what a user would grant by hand: overlay (`appops`), notifications on
API 33+ (`pm grant`), the accessibility service and the notification listener (secure settings; the original values are
saved in --work and put back after the run, also by `restore`). The device must be unlocked. A package whose accessibility
service was uninstalled while bound may not bind again until a reboot (G8441 API 28); use `--set smoke.packageName="..."`.

Usage:
  py -3.12 -I tools/inrt-slim/smoke/smoke_check.py -s SERIAL --work DIR
      [--host-apk APK --test-apk APK --template-apk APK] [--variants smoke,minimal] [--abi ABI]
      [--set VARIANT.KEY=JSON ...] [--console-activity REGEX] [--packaged-short-forms] [--layout-inspection] [--keep-app]
      [--compile-support] [--jvm-source] [--packaged-unavailable] [--zxing-jar JAR] [--plugin-apk APK ...]
      [--runtime-dex any|auto|present|absent] [--producer remote|build-page]
      [--build-page-runtime-dex leave|checked|unchecked] [--shots PREFIX] [--locale TAGS] [--orientation portrait|landscape]
  py -3.12 -I tools/inrt-slim/smoke/smoke_check.py restore -s SERIAL --work DIR

The originals of the host, test and template packages are pulled once into --work (tools/issue594/device_common.py) and
installed back by `restore`, which also puts the secure settings back and uninstalls the packaged apps. The packaged APKs
and a summary JSON per variant stay in --work (`<serial>-<variant>.apk` / `.json`) for tools/size/inrt_size_baseline.py.

zh-CN:

inrt 模板的打包应用冒烟 (docs/inrt-slim/ROADMAP.md P0.4). 链路: 宿主 `:app:generateRuntimeKit` -> 用该 Runtime Kit 构建的模板插件
-> 安装宿主, 宿主测试包与模板插件 -> 宿主经远程构建打包样例项目 (InrtSlimSmokeProducerDeviceTest, 真实的模板插件) -> 安装并运行
打包应用 -> 按应用写入其外部文件目录的回执文件判定 (不依赖 logcat). 每项输出一行 PASS / FAIL 与关键数值.
变体: `smoke` (project/, 覆盖 roadmap P0.4 列出的场景, 另有布局分析一项: 广播打开布局范围窗口, 其菜单里没有 "生成代码", D23;
`--layout-inspection` 时要求通过, 否则只作信息输出; 还有 runtime.loadJarWithClasspath 加载依赖另一个 jar 编译的 jar, 两者都在运行时写出,
带 D8 时在本地编译, 不带时拒绝, P6.13; R8 路线 runtime.loadJarWithR8 / runtime.retraceR8Stack 抛出带 R8_COMPILER 的 "只在 AutoJs6 中可用",
`--compile-support` 时要求通过, 否则只作信息输出; 像 engines.execScriptFile 那样启动的 JVM 源码文件 (`.java`, P6.20 起还有 `.kt`) 以带
JVM_SOURCE 的 "只在 AutoJs6 中可用" 结束, `--jvm-source` 时要求通过, 否则只作信息输出, P6.27; Python 文件, Lua 文件, "quickjs" 指令, 运行时
启动的 TypeScript 文件, ApkBuilder 的构建步骤与只有 AutoJs6 包含的 5 个库中的类 (错误之后的控制台行) 的 "只在 AutoJs6 中可用" 报错, 以及
不起作用的 debugging 模块, `--packaged-unavailable` 时要求通过, 否则只作信息输出, P6.20; 给出 `--zxing-jar JAR` 时还有项目自带 ZXing 核心 jar (libs/core-3.4.1.jar) 的文档示例:
runtime.loadJar 后生成 240 x 240 的二维码矩阵, D51), `minimal` (minimal/, 一个脚本, 无附加库, 默认选项, 其 APK 字节即 S6 的样例指标)
与 `typescript` (typescript/, main.ts 导入 lib/value.ts 的 TypeScript 项目, 宿主打包时编译, 设备上要有 TypeScript 编译插件, 用 `--plugin-apk`
安装; 打包应用运行编译出的 JavaScript, P6.13);
`--set 变体.键=JSON` 覆盖某个变体 project.json 的字段 (例如 P1.5 / P2.6 / P3.3 的打包选项).
每个打包产物的 dex 都要从 classes.dex 到 classesN.dex 连续编号 (模板插件把 "运行时 DEX 编译" 附加件接在模板的 dex 之后, P2.4).
`--runtime-dex auto` 另外要求: 变体的 libs 选中该库时产物带附加件 (某个 dex 定义 D8 类, 且有 resources/new_api_database.ser), 未选中时
不带, 冒烟项 loadJarRuntime 报告的 D8 与之一致; `present` / `absent` 强制指定期望, `any` (默认) 两者都不查.
变体设了 `locales` (或打包页保存了它) 时, 产物资源的语言配置 (aapt2 `dump configurations`) 必须正好是协议规则 (3.3.1: 所选标签加 `en`) 保留的那些.
`--producer build-page` 改为经打包页打包 (BuildPageProducerDeviceTest, roadmap 批次 4): `--build-page-runtime-dex checked|unchecked`
先设置 "运行时 DEX 编译" 复选框 (`leave` 为默认, 保持打包页载入的状态), 预检提示选 "继续", `auto` 按打包页保存的 libs 判断, 并输出成功对话框里的
提示行 (构建结果提示, Q47). `--shots 前缀` 把打包页, 预检提示与成功对话框的截图拉到 --work; `--locale 标签` / `--orientation portrait|landscape`
设置打包时的应用语言 (Android 13 起) 与页面方向.
启动冒烟应用前, 脚本授予用户本会手动授予的权限: 悬浮窗 (`appops`), API 33 起的通知 (`pm grant`), 无障碍服务与通知监听
(secure 设置; 原值存于 --work, 运行后与 `restore` 时写回). 设备须处于解锁状态. 无障碍服务仍绑定时被卸载的包, 在重启前可能
无法再绑定 (G8441 API 28), 此时用 `--set smoke.packageName="..."` 换包名.
宿主, 测试包与模板插件的原包只备份一次到 --work (tools/issue594/device_common.py), 由 `restore` 装回; `restore` 同时写回 secure
设置并卸载打包应用. 打包产物与每个变体的摘要 JSON 留在 --work (`<序列号>-<变体>.apk` / `.json`), 供 tools/size/inrt_size_baseline.py 使用.
"""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import time
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent.parent / "issue594"))

from device_common import HOST, HOST_FILES, TEMPLATE, adb, backup, enable_template, install, installed, instrument, restore  # noqa: E402

PRODUCER = "org.autojs.autojs.apkbuilder.template.InrtSlimSmokeProducerDeviceTest#producesPackagedApp"
BUILD_PAGE_PRODUCER = "org.autojs.autojs.ui.project.BuildPageProducerDeviceTest#producesPackagedAppThroughTheBuildPage"
SHOT_SUFFIXES = ("page", "precheck", "succeeded")
REMOTE_SOURCE = f"{HOST_FILES}/inrt-slim-smoke-src"
# Where the project goes when the host cannot read what adb pushed below its Android/data directory (API 35 emulator,
# FUSE refuses the shell-owned files even after chmod): /data/local/tmp, then `run-as` copies it into the host's files dir.
# zh-CN: 宿主读不到 adb 推到其 Android/data 目录下的文件时 (API 35 模拟器, FUSE 拒绝 shell 拥有的文件, chmod 也无效) 的去处:
# 先推到 /data/local/tmp, 再由 `run-as` 复制进宿主的 files 目录.
STAGED_SOURCE = "/data/local/tmp/inrt-slim-smoke-src"
PRIVATE_SOURCE = f"/data/user/0/{HOST}/files/inrt-slim-smoke-src"
REMOTE_OUTPUT = f"{HOST_FILES}/inrt-slim"
RESULT = "inrt-slim-smoke-result.json"
VARIANTS = {"smoke": HERE / "project", "minimal": HERE / "minimal", "typescript": HERE / "typescript"}
EXPECTED = {
    "smoke": ["uiDrawable", "webViewClient", "javaAdapterAbstract", "loadJar", "loadAar", "loadJarRuntime",
              "loadJarWithClasspath", "accessibilitySelector", "floaty", "notificationListener", "timedTask",
              "startActivityConsole"],
    "minimal": ["launch"],
    "typescript": ["launch", "module"],
}
# Items of templates from docs/inrt-slim/ROADMAP.md P6.13 on (--compile-support); reported as info otherwise.
# zh-CN: P6.13 起的模板才有的项 (--compile-support); 否则只作信息输出.
COMPILE_ITEMS = ["r8Unavailable"]
# Items of templates from docs/inrt-slim/ROADMAP.md P6.27 on (--jvm-source); reported as info otherwise.
# zh-CN: P6.27 起的模板才有的项 (--jvm-source); 否则只作信息输出.
JVM_SOURCE_ITEMS = ["jvmSourceUnavailable"]
# The "only available in AutoJs6" errors of docs/inrt-slim/ROADMAP.md P6.11 - P6.23 that P6.20 added to the smoke (Python,
# Lua and QuickJS files, runtime TypeScript, ApkBuilder, classes of libraries only AutoJs6 includes) and the inert
# debugging module (P6.19); required with --packaged-unavailable, info otherwise.
# zh-CN: P6.20 补进冒烟的 docs/inrt-slim/ROADMAP.md P6.11 - P6.23 的 "只在 AutoJs6 中可用" 报错 (Python, Lua 与 QuickJS 文件, 运行时
# TypeScript, ApkBuilder, 只有 AutoJs6 包含的库中的类) 与不起作用的 debugging 模块 (P6.19); --packaged-unavailable 时要求通过, 否则只作信息输出.
PACKAGED_ITEMS = ["pythonUnavailable", "luaUnavailable", "quickjsUnavailable", "typeScriptRuntimeUnavailable",
                  "apkBuilderUnavailable", "hostOnlyPackages", "debuggingInert"]
# Where --zxing-jar puts the ZXing core jar in the smoke project: the path of the docs example (D51).
# zh-CN: --zxing-jar 把 ZXing 核心 jar 放到冒烟项目里的位置: 文档示例的路径 (D51).
ZXING_JAR = "libs/core-3.4.1.jar"
# Items of templates from docs/inrt-slim/ROADMAP.md P1.2 on (--packaged-short-forms); reported as info otherwise.
# zh-CN: P1.2 起的模板才有的项 (--packaged-short-forms); 否则只作信息输出.
SHORT_FORM_ITEMS = ["startActivityHostOnly", "startActivitySettings"]
# Items of templates from docs/inrt-slim/ROADMAP.md D23 on (--layout-inspection), needing the accessibility service;
# reported as info otherwise.
# zh-CN: D23 起的模板才有的项 (--layout-inspection), 需要无障碍服务; 否则只作信息输出.
LAYOUT_ITEMS = ["layoutInspection"]
# Items replacing a service item when project.json leaves the service out (P1.5, --set smoke.accessibilityService=false).
# zh-CN: project.json 不声明服务时替代该服务项的项 (P1.5, --set smoke.accessibilityService=false).
UNDECLARED_ITEMS = {"accessibilitySelector": ["accessibilityUndeclared", "accessibilitySelectorUndeclared"],
                    "notificationListener": ["notificationListenerUndeclared"]}
LISTENER_ACTION = "android.service.notification.NotificationListenerService"
A11Y_ACTION = "android.accessibilityservice.AccessibilityService"
A11Y_SERVICE = "org.autojs.autojs.core.accessibility.AccessibilityServiceUsher"
LISTENER_SERVICE = "org.autojs.autojs.core.notification.NotificationListenerService"
SETTINGS = (("secure", "enabled_accessibility_services"), ("secure", "accessibility_enabled"),
            ("secure", "enabled_notification_listeners"))
RESULT_TIMEOUT = 150
# project.json libs entry of "Runtime DEX Compilation" and its aliases (P2.6 / P2.4); trimmed, case-insensitive.
# zh-CN: "运行时 DEX 编译" 的 project.json libs 条目及别名 (P2.6 / P2.4); 去掉首尾空白后不区分大小写.
RUNTIME_DEX_LIBRARY = {"runtime dex compilation", "runtime-dex-compilation", "runtime_dex_compilation",
                       "runtimedexcompilation", "dex-compiler", "dex_compiler", "dexcompiler"}
D8_DESCRIPTOR = b"Lcom/android/tools/r8/D8;"
API_DATABASE = "resources/new_api_database.ser"


def dex_layout(apk):
    """(dex entry names in numeric order, numbered 1..N without gaps, a dex defines D8, has the R8 API database)."""
    with zipfile.ZipFile(apk) as zf:
        numbered = {}
        for name in zf.namelist():
            match = re.fullmatch(r"classes(\d*)\.dex", name)
            if match and match.group(1) != "1":
                numbered[int(match.group(1) or 1)] = name
        defines_d8 = any(defines_class(zf.read(name), D8_DESCRIPTOR) for name in numbered.values())
        has_database = API_DATABASE in zf.namelist()
    order = sorted(numbered)
    return [numbered[i] for i in order], order == list(range(1, len(order) + 1)), defines_d8, has_database


def resource_locales(apk):
    """Language-qualified resource configurations of [apk] as (language, region or None), from `aapt2 dump
    configurations` of the newest build-tools under $ANDROID_HOME; None when aapt2 is not there."""
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    tools = sorted(Path(sdk).glob("build-tools/*/aapt2*"), key=lambda p: [int(x) for x in re.findall(r"\d+", p.parent.name)]) if sdk else []
    if not tools:
        return None
    out = subprocess.run([str(tools[-1]), "dump", "configurations", str(apk)], capture_output=True, text=True).stdout
    found = set()
    for line in out.split():
        parts = line.split("-")
        if parts[0].startswith("b+"):
            sub = parts[0].split("+")[1:]
            found.add((sub[0], next((s for s in sub[1:] if len(s) in (2, 3) and not s.islower()), None)))
        elif re.fullmatch(r"[a-z]{2,3}", parts[0]) and parts[0] != "car":  # "car" is the UI mode, not a language
            region = parts[1][1:] if len(parts) > 1 and re.fullmatch(r"r[A-Z]{2}", parts[1]) else None
            found.add((parts[0], region))
    return found


def kept_for(config, tags):
    """Whether the configuration (language, region) serves one of the BCP 47 [tags] the way remote-build-protocol.md 3.3.1
    of the template plugin keeps it: same language, compatible script (Chinese without one inferred from the region), and
    no region or the same region."""
    def script(language, explicit, region):
        return explicit or (("Hant" if region in ("TW", "HK", "MO") else "Hans") if language == "zh" else None)
    language, region = config
    for tag in tags:
        parts = tag.split("-")
        t_script = next((p.title() for p in parts[1:] if len(p) == 4), None)
        t_region = next((p.upper() for p in parts[1:] if len(p) in (2, 3)), None)
        if parts[0].lower() == language and script(language, None, region) == script(language, t_script, t_region) \
                and region in (None, t_region):
            return True
    return False


def defines_class(dex, descriptor):
    """True when the class_defs of [dex] contain [descriptor] (header tables: string_ids, type_ids, class_defs)."""
    import struct
    string_ids, type_ids = struct.unpack_from("<I", dex, 0x3C)[0], struct.unpack_from("<I", dex, 0x44)[0]
    count, class_defs = struct.unpack_from("<II", dex, 0x60)

    def type_name(index):
        offset = struct.unpack_from("<I", dex, string_ids + 4 * struct.unpack_from("<I", dex, type_ids + 4 * index)[0])[0]
        while dex[offset] & 0x80:
            offset += 1
        offset += 1
        return dex[offset:dex.index(0, offset)]

    return any(type_name(struct.unpack_from("<I", dex, class_defs + 32 * i)[0]) == descriptor for i in range(count))


def sh(serial, command):
    return adb(serial, "shell", command).stdout.strip()


def check(failures, ok, label, detail):
    print(f"{'PASS' if ok else 'FAIL'} {label}: {detail}")
    if not ok:
        failures.append(label)


def first_lines(out, count=4):
    stack = out.split("stack=", 1)[-1].strip().splitlines()[:count] if "stack=" in out else out.strip().splitlines()[-count:]
    return " | ".join(line.strip() for line in stack)[:600]


def build_jars(project):
    """Compiles jar-src/ with the JDK of $JAVA_HOME (or PATH) into files of [project]: inrt-slim-smoke.jar (SmokeJar),
    inrt-slim-smoke.aar (SmokeAar in its classes.jar), inrt-slim-smoke-runtime.bin (a jar of SmokeRuntimeJar that the
    app copies to a .jar at runtime; the extension keeps packaging from converting it) and the two jars of the
    runtime.loadJarWithClasspath item, inrt-slim-smoke-cp-base.bin (SmokeClasspathBase) and inrt-slim-smoke-cp-program.bin
    (SmokeClasspathProgram only, compiled against the base)."""
    javac = None
    home = os.environ.get("JAVA_HOME")
    for name in ("javac.exe", "javac"):
        if home and (Path(home) / "bin" / name).is_file():
            javac = str(Path(home) / "bin" / name)
            break
    javac = javac or shutil.which("javac")
    if not javac:
        sys.exit("javac not found; set JAVA_HOME")
    sources = sorted((HERE / "jar-src").rglob("*.java"))
    with tempfile.TemporaryDirectory() as temp:
        out = subprocess.run([javac, "--release", "8", "-Xlint:-options", "-d", temp, *map(str, sources)],
                             capture_output=True, text=True)
        if out.returncode != 0:
            sys.exit("javac: " + (out.stdout + out.stderr).strip()[-400:])
        project.mkdir(parents=True, exist_ok=True)
        classes = {path.stem: path for path in Path(temp).rglob("*.class")}

        def class_jar(target, name):
            with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as archive:
                archive.write(classes[name], classes[name].relative_to(temp).as_posix())

        class_jar(project / "inrt-slim-smoke.jar", "SmokeJar")
        class_jar(project / "inrt-slim-smoke-runtime.bin", "SmokeRuntimeJar")
        class_jar(project / "inrt-slim-smoke-cp-base.bin", "SmokeClasspathBase")
        class_jar(project / "inrt-slim-smoke-cp-program.bin", "SmokeClasspathProgram")
        class_jar(Path(temp) / "classes.jar", "SmokeAar")
        with zipfile.ZipFile(project / "inrt-slim-smoke.aar", "w", zipfile.ZIP_DEFLATED) as aar:
            aar.writestr("AndroidManifest.xml", '<manifest xmlns:android="http://schemas.android.com/apk/res/android" '
                                                'package="org.autojs.inrtslim" />\n')
            aar.write(Path(temp) / "classes.jar", "classes.jar")


def stage(variant, work, overrides, zxing_jar=None):
    """Copies the variant project into [work], applies the overrides and returns the directory.

    [zxing_jar]: the ZXing core jar that the smoke project brings as libs/core-3.4.1.jar (`--zxing-jar`), or None.
    """
    target = work / "stage" / variant
    if target.exists():
        shutil.rmtree(target)
    shutil.copytree(VARIANTS[variant], target)
    if variant == "smoke":
        build_jars(target)
        if zxing_jar:
            (target / ZXING_JAR).parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(zxing_jar, target / ZXING_JAR)
    config = json.loads((target / "project.json").read_text(encoding="utf-8"))
    config.update(overrides.get(variant, {}))
    (target / "project.json").write_text(json.dumps(config, indent=2) + "\n", encoding="utf-8")
    return target, config


def produce(serial, work, variant, local, abi, page=None):
    """Pushes the project, builds it on the device with the producer and pulls the APK and its summary.

    [page]: the extras of the build page producer (`--producer build-page`), None for the remote build producer.
    """
    producer = PRODUCER if page is None else BUILD_PAGE_PRODUCER
    name = f"inrt-slim-{variant}"
    remote = f"{REMOTE_SOURCE}/{variant}"
    sh(serial, f"rm -rf {REMOTE_SOURCE} {REMOTE_OUTPUT}/{name}.apk {REMOTE_OUTPUT}/{name}.json")
    # Directories first, then one push per file: a directory push below Android/data fails on MIUI (secure_mkdirs).
    # zh-CN: 先建目录, 再逐个文件推送: MIUI 上整目录推送到 Android/data 下会失败 (secure_mkdirs).
    files = sorted(p for p in local.rglob("*") if p.is_file())
    folders = sorted({remote + ("/" + p.parent.relative_to(local).as_posix() if p.parent != local else "") for p in files})
    sh(serial, "mkdir -p " + " ".join(folders))
    for path in files:
        out = adb(serial, "push", str(path), f"{remote}/{path.relative_to(local).as_posix()}")
        if out.returncode != 0:
            sys.exit(f"push {path.name}: {(out.stdout + out.stderr).strip()[-300:]}")
    if adb(serial, "shell", f"run-as {HOST} ls {remote}/project.json").returncode != 0:
        staged = f"{STAGED_SOURCE}/{variant}"
        sh(serial, f"rm -rf {REMOTE_SOURCE} {STAGED_SOURCE}; mkdir -p " + " ".join(f.replace(remote, staged, 1) for f in folders))
        for path in files:
            out = adb(serial, "push", str(path), f"{staged}/{path.relative_to(local).as_posix()}")
            if out.returncode != 0:
                sys.exit(f"push {path.name}: {(out.stdout + out.stderr).strip()[-300:]}")
        sh(serial, f"chmod -R a+rX {STAGED_SOURCE}; run-as {HOST} sh -c 'rm -rf {PRIVATE_SOURCE}; mkdir -p {PRIVATE_SOURCE}; "
                   f"cp -r {staged} {PRIVATE_SOURCE}/'; rm -rf {STAGED_SOURCE}")
        remote = f"{PRIVATE_SOURCE}/{variant}"
        if adb(serial, "shell", f"run-as {HOST} ls {remote}/project.json").returncode != 0:
            sys.exit(f"{variant}: the host can read neither {REMOTE_SOURCE} nor {PRIVATE_SOURCE}")
        print(f"note: {variant} source staged in the host's files dir (it cannot read {REMOTE_SOURCE})")
    extras = ["-e", "autojs.inrtSlim.produce", "true", "-e", "autojs.inrtSlim.source", remote, "-e", "autojs.inrtSlim.name", name]
    if abi:
        extras += ["-e", "autojs.inrtSlim.abi", abi]
    for key, value in (page or {}).items():
        extras += ["-e", f"autojs.inrtSlim.{key}", value]
    started = time.monotonic()
    results, out = instrument(serial, producer, *extras)
    if not results and "Process crashed" in out:
        # A cold start right after the host is installed can die before the test runs (G8441, 2026-11-18: killed for
        # "timeout publishing content providers"); one retry.
        # zh-CN: 宿主刚安装后的冷启动可能在测试开始前被结束 (G8441, 2026-11-18: "timeout publishing content providers"); 重试一次.
        print(f"note: {variant} producer: the host process died before the test ran, retrying once")
        time.sleep(5)
        started = time.monotonic()
        results, out = instrument(serial, producer, *extras)
    elapsed = time.monotonic() - started
    summary_path = work / f"{serial}-{variant}.json"
    apk_path = work / f"{serial}-{variant}.apk"
    pulled = adb(serial, "pull", f"{REMOTE_OUTPUT}/{name}.json", str(summary_path))
    summary = json.loads(summary_path.read_text(encoding="utf-8")) if pulled.returncode == 0 else {}
    ok = list(results.values()) == ["pass"] and summary.get("success") is True
    if ok:
        adb(serial, "pull", f"{REMOTE_OUTPUT}/{name}.apk", str(apk_path), check=True)
    shots = (page or {}).get("shots")
    if shots:
        for suffix in SHOT_SUFFIXES:
            adb(serial, "pull", f"{REMOTE_OUTPUT}/{shots}-{suffix}.png", str(work / f"{shots}-{suffix}.png"))
        sh(serial, " ".join(["rm -f"] + [f"{REMOTE_OUTPUT}/{shots}-{suffix}.png" for suffix in SHOT_SUFFIXES]))
    sh(serial, f"rm -rf {REMOTE_SOURCE} {REMOTE_OUTPUT}/{name}.apk {REMOTE_OUTPUT}/{name}.json")
    if remote.startswith(PRIVATE_SOURCE):
        sh(serial, f"run-as {HOST} rm -rf {PRIVATE_SOURCE}")
    detail = (f"status {summary.get('status')}, {summary.get('bytes')} bytes, {summary.get('packageName')}, "
              f"abis {summary.get('abis')}, built in {elapsed:.0f} s")
    if page is not None:
        detail += (f"; page: runtime DEX row {summary.get('runtimeDexRow')}, checked {summary.get('runtimeDexChecked')}, "
                   f"hint {summary.get('runtimeDexHint')}, precheck {summary.get('precheck')}, libs {summary.get('libs')}, "
                   f"notices {summary.get('notices')}")
    if not ok:
        hint = " (status 100: the host does not trust the template signature)" if "but was:<100>" in out else ""
        failure = summary.get("errors") or (summary.get("exception") or "")[:300]
        detail += f"; {results or 'no result'}; {failure} {first_lines(out)}{hint}"
    return ok, detail[:1500], summary, apk_path


def save_settings(serial, work):
    record = work / f"{serial}-settings.json"
    if not record.exists():
        record.write_text(json.dumps({f"{ns}/{key}": sh(serial, f"settings get {ns} {key}") for ns, key in SETTINGS}, indent=2),
                          encoding="utf-8")
    return json.loads(record.read_text(encoding="utf-8"))


def restore_settings(serial, work):
    record = work / f"{serial}-settings.json"
    if not record.exists():
        return []
    saved = json.loads(record.read_text(encoding="utf-8"))
    for item, value in saved.items():
        ns, key = item.split("/", 1)
        sh(serial, f"settings delete {ns} {key}" if value in ("null", "") else f"settings put {ns} {key} {value}")
    changed = [item for item, value in saved.items() if sh(serial, f"settings get {item.replace('/', ' ', 1)}") != value]
    if not changed:
        record.unlink()
    return changed


def grant(serial, package, sdk, saved, declared):
    """Grants overlay, notifications, accessibility and notification listener access to [package] (the declared services)."""
    notes = []
    sh(serial, f"appops set {package} SYSTEM_ALERT_WINDOW allow")
    if sdk >= 33:
        sh(serial, f"pm grant {package} android.permission.POST_NOTIFICATIONS")
    a11y = f"{package}/{A11Y_SERVICE}"
    if declared["accessibility"]:
        services = [s for s in saved["secure/enabled_accessibility_services"].split(":") if s and s != "null"]
        sh(serial, f"settings put secure enabled_accessibility_services {':'.join(services + [a11y])}")
        sh(serial, "settings put secure accessibility_enabled 1")
    listener = f"{package}/{LISTENER_SERVICE}"
    if declared["notificationListener"]:
        sh(serial, f"cmd notification allow_listener {listener}")
        if listener not in sh(serial, "settings get secure enabled_notification_listeners"):
            listeners = [s for s in saved["secure/enabled_notification_listeners"].split(":") if s and s != "null"]
            sh(serial, f"settings put secure enabled_notification_listeners {':'.join(listeners + [listener])}")
            notes.append("listener via settings")
    time.sleep(2)
    if declared["accessibility"] and a11y not in sh(serial, "settings get secure enabled_accessibility_services"):
        notes.append("accessibility setting reverted by the system")
    return notes


def declared_services(config):
    """The services project.json declares (P1.5: missing or null means declared). zh-CN: project.json 声明的服务."""
    return {"accessibility": config.get("accessibilityService") is not False,
            "notificationListener": config.get("notificationListenerService") is not False}


def listed_services(serial, package):
    """Whether the system lists [package] among the accessibility services and the notification listeners: the services
    `cmd package query-services` resolves for each action (API 33 `dumpsys accessibility` only prints a count of the
    installed services). zh-CN: 系统是否把 [package] 列为无障碍服务与通知监听服务: 按 action 解析的服务 (API 33 的
    `dumpsys accessibility` 只给出已安装服务的个数)."""
    listed = {}
    for name, action, service in (("accessibility", A11Y_ACTION, A11Y_SERVICE), ("notificationListener", LISTENER_ACTION, LISTENER_SERVICE)):
        out = sh(serial, f"cmd package query-services -a {action}")
        if "services found" not in out and "No services found" not in out:
            # Older systems: the services of the package with the action. zh-CN: 较旧系统: 带该 action 的本包服务.
            out = sh(serial, f"dumpsys package {package}")
            listed[name] = service in out and action in out
        else:
            listed[name] = re.search(rf"packageName={re.escape(package)}\s*$", out, re.M) is not None
    return listed


def check_service_listing(serial, variant, package, declared, failures):
    """P1.5: a declared service is listed by the system, a service left out is not."""
    listed = listed_services(serial, package)
    for name, label in (("accessibility", "query-services accessibility"), ("notificationListener", "query-services listener")):
        check(failures, listed[name] == declared[name], f"{variant} {name} declaration",
              f"{'declared' if declared[name] else 'left out'}, {label} {'lists' if listed[name] else 'does not list'} the app")


def resumed_activity(serial):
    text = adb(serial, "shell", "dumpsys", "activity", "activities").stdout
    for pattern in (r"topResumedActivity=ActivityRecord\{\S+ \S+ ([^\s}]+)", r"mResumedActivity: ActivityRecord\{\S+ \S+ ([^\s}]+)",
                    r"ResumedActivity: ActivityRecord\{\S+ \S+ ([^\s}]+)"):
        match = re.search(pattern, text)
        if match:
            return match.group(1)
    return ""


def run_app(serial, variant, apk, summary, sdk, work, failures, console_pattern, keep, short_forms=False, config=None,
            expect_d8=None, layout_inspection=False, compile_support=False, zxing=False, jvm_source=False,
            packaged_unavailable=False):
    package = summary["packageName"]
    result_path = f"/sdcard/Android/data/{package}/files/{RESULT}"
    declared = declared_services(config or {})
    if installed(serial, package):
        adb(serial, "uninstall", package)
    install(serial, apk)
    check_service_listing(serial, variant, package, declared, failures)
    notes = grant(serial, package, sdk, save_settings(serial, work), declared) if variant == "smoke" else []
    adb(serial, "logcat", "-b", "crash", "-c")
    sh(serial, "input keyevent KEYCODE_WAKEUP")
    started = time.monotonic()
    adb(serial, "shell", "monkey", "-p", package, "-c", "android.intent.category.LAUNCHER", "1")
    result = {}
    deadline = time.monotonic() + RESULT_TIMEOUT
    while time.monotonic() < deadline:
        text = sh(serial, f"cat {result_path}")
        if text.startswith("{"):
            try:
                result = json.loads(text)
            except ValueError:
                pass
        if result.get("done"):
            break
        time.sleep(1)
    elapsed = time.monotonic() - started
    top = ""
    if variant == "smoke" and result.get("done"):
        for _ in range(16):
            top = resumed_activity(serial)
            if top.startswith(package + "/") and re.search(console_pattern, top):
                break
            time.sleep(0.5)
    crashed = f"Process: {package}" in adb(serial, "logcat", "-b", "crash", "-d").stdout
    print(f"info app {variant}: API {result.get('sdk', '?')}, receipt {'done' if result.get('done') else 'incomplete'} "
          f"in {elapsed:.0f} s, crash buffer {'has ' + package if crashed else 'clean'}{', ' + ', '.join(notes) if notes else ''}")
    items = result.get("items", {})
    expected = []
    for name in EXPECTED[variant]:
        service = "accessibility" if name == "accessibilitySelector" else "notificationListener" if name == "notificationListener" else None
        expected += UNDECLARED_ITEMS[name] if service and not declared[service] else [name]
    layout = variant == "smoke" and declared["accessibility"]
    for name in (expected + (SHORT_FORM_ITEMS if short_forms and variant == "smoke" else [])
                 + (COMPILE_ITEMS if compile_support and variant == "smoke" else [])
                 + (JVM_SOURCE_ITEMS if jvm_source and variant == "smoke" else [])
                 + (PACKAGED_ITEMS if packaged_unavailable and variant == "smoke" else [])
                 + (["zxing"] if zxing and variant == "smoke" else [])
                 + (LAYOUT_ITEMS if layout_inspection and layout else [])):
        item = items.get(name)
        check(failures, bool(item and item.get("ok")), f"{variant} {name}", item.get("detail", "") if item else "missing")
    if layout and not layout_inspection:
        for name in LAYOUT_ITEMS:
            item = items.get(name) or {}
            print(f"info {variant} {name}: {'ok' if item.get('ok') else 'not ok'} {item.get('detail', 'missing')}")
    if variant == "smoke" and expect_d8 is not None:
        wanted = "D8 present" if expect_d8 else "D8 absent"
        for name in ("loadJarRuntime", "loadJarWithClasspath"):
            detail = (items.get(name) or {}).get("detail", "")
            check(failures, detail.startswith(wanted), f"{variant} runtime DEX compilation in the app ({name})",
                  f"{detail or 'missing'} (expected {wanted})")
    if variant == "smoke" and not compile_support:
        for name in COMPILE_ITEMS:
            item = items.get(name) or {}
            print(f"info {variant} {name}: {'ok' if item.get('ok') else 'not ok'} {item.get('detail', 'missing')}")
    if variant == "smoke" and not packaged_unavailable:
        for name in PACKAGED_ITEMS:
            item = items.get(name) or {}
            print(f"info {variant} {name}: {'ok' if item.get('ok') else 'not ok'} {item.get('detail', 'missing')}")
    if variant == "smoke" and not jvm_source:
        for name in JVM_SOURCE_ITEMS:
            item = items.get(name) or {}
            print(f"info {variant} {name}: {'ok' if item.get('ok') else 'not ok'} {item.get('detail', 'missing')}")
    if variant == "smoke" and not short_forms:
        for name in SHORT_FORM_ITEMS:
            item = items.get(name) or {}
            print(f"info {variant} {name}: {'ok' if item.get('ok') else 'not ok'} {item.get('detail', 'missing')}")
    if variant == "smoke" and declared["accessibility"] and not (items.get("accessibilitySelector") or {}).get("ok"):
        bound = re.findall(r"Service\[label=([^,]+)", adb(serial, "shell", "dumpsys", "accessibility").stdout)
        print(f"info accessibility: setting {sh(serial, 'settings get secure enabled_accessibility_services')[:200]}; bound {bound}")
    if variant == "smoke":
        activity = top.split("/", 1)[-1] if top.startswith(package + "/") else top
        ok = top.startswith(package + "/") and re.search(console_pattern, top) is not None
        check(failures, ok, "smoke console activity", f"{activity or 'none'} (expected /{console_pattern}/ in {package})")
    (work / f"{serial}-{variant}-receipt.json").write_text(json.dumps(dict(result, topActivity=top), indent=2), encoding="utf-8")
    if variant == "smoke":
        # Settings first, so that the services are unbound before the app stops: uninstalling while the accessibility
        # service is bound left that component unbindable until a reboot (G8441 API 28, 2026-11-18).
        # zh-CN: 先写回设置, 让服务在应用停止前解绑: 无障碍服务仍绑定时卸载, 该组件在重启前都无法再绑定 (G8441 API 28, 2026-11-18).
        changed = restore_settings(serial, work)
        if changed:
            print(f"note: settings not restored yet: {', '.join(changed)} (run restore)")
        time.sleep(3)
    adb(serial, "shell", "am", "force-stop", package)
    if not keep:
        adb(serial, "uninstall", package)


def install_template(serial, apk):
    out = adb(serial, "install", "-r", "-t", "-d", str(apk))
    if "Success" in out.stdout:
        return
    if "INSTALL_FAILED_UPDATE_INCOMPATIBLE" not in out.stdout + out.stderr or not installed(serial, TEMPLATE):
        sys.exit(f"install {Path(apk).name}: {(out.stdout + out.stderr).strip()[-300:]}")
    adb(serial, "uninstall", TEMPLATE)
    print("note: the template plugin had another signature, uninstalled before the install")
    install(serial, apk, "-d")


def parse_overrides(items):
    overrides = {}
    for item in items:
        target, _, value = item.partition("=")
        variant, _, key = target.partition(".")
        if variant not in VARIANTS or not key or not value:
            sys.exit(f"--set expects VARIANT.KEY=JSON with VARIANT in {sorted(VARIANTS)}: {item}")
        overrides.setdefault(variant, {})[key] = json.loads(value)
    return overrides


def main():
    # Output redirected to a file uses the console code page (GBK on Chinese Windows), which cannot hold every notice of
    # the build page (Arabic, for example). zh-CN: 重定向到文件时默认用控制台代码页 (中文 Windows 为 GBK), 写不下打包页的
    # 全部提示 (例如阿拉伯文).
    for stream in (sys.stdout, sys.stderr):
        stream.reconfigure(encoding="utf-8", errors="replace")
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("command", nargs="?", choices=["run", "restore"], default="run")
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--work", required=True)
    parser.add_argument("--host-apk")
    parser.add_argument("--test-apk")
    parser.add_argument("--template-apk")
    parser.add_argument("--variants", default="smoke,minimal")
    parser.add_argument("--abi", help="packaged ABI (default: the abis of project.json, arm64-v8a)")
    parser.add_argument("--set", action="append", default=[], metavar="VARIANT.KEY=JSON")
    parser.add_argument("--console-activity", default=r"(^|[./])LogActivity$",
                        help="regex the activity opened by app.startActivity('console') must match")
    parser.add_argument("--packaged-short-forms", action="store_true",
                        help="also require the short form items of P1.2 (settings opens inrt.SettingsActivity, host pages throw)")
    parser.add_argument("--layout-inspection", action="store_true",
                        help="also require the layout inspection item of D23 (bounds window opens, its menu has no generate code)")
    parser.add_argument("--keep-app", action="store_true")
    parser.add_argument("--compile-support", action="store_true",
                        help="the template is from docs/inrt-slim/ROADMAP.md P6.13 on: require the r8Unavailable item")
    parser.add_argument("--jvm-source", action="store_true",
                        help="the template is from docs/inrt-slim/ROADMAP.md P6.27 on: require the jvmSourceUnavailable item")
    parser.add_argument("--packaged-unavailable", action="store_true",
                        help="the template is from docs/inrt-slim/ROADMAP.md P6.20 on: require the items of PACKAGED_ITEMS")
    parser.add_argument("--zxing-jar", help="ZXing core jar (com.google.zxing:core) that the smoke project brings as "
                                            f"{ZXING_JAR}; requires the zxing item (D51)")
    parser.add_argument("--plugin-apk", action="append", default=[], metavar="APK",
                        help="another APK to install first, for example the TypeScript compiler plugin of the typescript variant")
    parser.add_argument("--runtime-dex", choices=["any", "auto", "present", "absent"], default="any",
                        help="expect the Runtime DEX Compilation add-on: auto = exactly when libs select it (P2.4)")
    parser.add_argument("--producer", choices=["remote", "build-page"], default="remote",
                        help="build with the remote build directly (default) or through the build page")
    parser.add_argument("--build-page-runtime-dex", choices=["leave", "checked", "unchecked"], default="leave",
                        help="build page producer: set the Runtime DEX compilation check box before the build")
    parser.add_argument("--shots", help="build page producer: screenshot prefix (pulled into --work)")
    parser.add_argument("--locale", help="build page producer: app language for the build (Android 13+)")
    parser.add_argument("--orientation", choices=["portrait", "landscape"], help="build page producer: page orientation")
    args = parser.parse_args()

    serial = args.serial
    work = Path(args.work).resolve()
    work.mkdir(parents=True, exist_ok=True)
    if args.command == "restore":
        for variant in VARIANTS:
            config = json.loads((VARIANTS[variant] / "project.json").read_text(encoding="utf-8"))
            if installed(serial, config["packageName"]):
                adb(serial, "uninstall", config["packageName"])
        changed = restore_settings(serial, work)
        failures = restore(serial, work)
        sh(serial, f"rm -rf {REMOTE_SOURCE} {REMOTE_OUTPUT}")
        print("settings: " + ("restored" if not changed else "NOT restored: " + ", ".join(changed)))
        sys.exit(1 if failures or changed else 0)

    variants = [v.strip() for v in args.variants.split(",") if v.strip()]
    unknown = [v for v in variants if v not in VARIANTS]
    if unknown:
        parser.error(f"unknown variants {unknown}; known: {sorted(VARIANTS)}")
    if args.zxing_jar and not Path(args.zxing_jar).is_file():
        parser.error(f"--zxing-jar: no such file: {args.zxing_jar}")
    overrides = parse_overrides(args.set)
    model = sh(serial, "getprop ro.product.model")
    sdk = int(sh(serial, "getprop ro.build.version.sdk") or 0)
    print(f"device: {model} API {sdk} ({serial})")
    saved = backup(serial, work)
    print("backup: " + ", ".join(f"{p.rsplit('.', 1)[-1]} {e['md5'][:8] if e else '-'}" for p, e in saved.items()))
    for apk in (args.host_apk, args.test_apk):
        if apk:
            install(serial, apk, "-d")
    if args.template_apk:
        install_template(serial, args.template_apk)
    for apk in args.plugin_apk:
        install(serial, apk, "-d")
    enable_template(serial, work)

    page = None
    if args.producer == "build-page":
        page = {"runtimeDex": {"checked": "true", "unchecked": "false"}.get(args.build_page_runtime_dex),
                "locale": args.locale, "orientation": args.orientation}
        page = {key: value for key, value in page.items() if value}
    failures = []
    for variant in variants:
        local, config = stage(variant, work, overrides, args.zxing_jar)
        variant_page = None if page is None else {**page, **({"shots": f"{args.shots}-{variant}"} if args.shots else {})}
        ok, detail, summary, apk = produce(serial, work, variant, local, args.abi, variant_page)
        check(failures, ok, f"{variant} build", detail)
        if ok:
            # The build page saves its options into project.json first; its libs are the ones packaged.
            # zh-CN: 打包页先把选项存进 project.json; 打包的是保存后的 libs.
            libs = summary.get("libs") if page is not None else config.get("libs")
            selected = any(str(lib).strip().lower() in RUNTIME_DEX_LIBRARY for lib in libs or [])
            expect_d8 = {"auto": selected, "present": True, "absent": False}.get(args.runtime_dex)
            names, contiguous, defines_d8, has_database = dex_layout(apk)
            check(failures, contiguous, f"{variant} dex numbering", f"{len(names)} dex files ({names[0] if names else '-'} .. "
                  f"{names[-1] if names else '-'}), D8 {'defined' if defines_d8 else 'absent'}, API database "
                  f"{'present' if has_database else 'absent'}, libs select the add-on: {selected}")
            if expect_d8 is not None:
                check(failures, defines_d8 == expect_d8 and has_database == expect_d8, f"{variant} runtime DEX compilation add-on",
                      f"D8 {'defined' if defines_d8 else 'absent'}, API database {'present' if has_database else 'absent'} "
                      f"(expected {'present' if expect_d8 else 'absent'})")
            locales = config.get("locales") if page is None else summary.get("locales", config.get("locales"))
            configs = resource_locales(apk) if locales else None
            if configs is not None:
                tags = list(locales) + ["en"]
                extra = sorted(f"{l}-r{r}" if r else l for l, r in configs if not kept_for((l, r), tags))
                missing = [t for t in tags if not any(kept_for(c, [t]) for c in configs)]
                check(failures, not extra and not missing, f"{variant} retained locales",
                      f"{len(configs)} language configurations ({', '.join(sorted({l for l, _ in configs}))}) for {tags}"
                      + (f"; not retained but present: {extra[:6]}" if extra else "") + (f"; missing: {missing}" if missing else ""))
            run_app(serial, variant, apk, summary, sdk, work, failures, args.console_activity, args.keep_app,
                    args.packaged_short_forms, config, expect_d8, args.layout_inspection, args.compile_support,
                    bool(args.zxing_jar), args.jvm_source, args.packaged_unavailable)
    shutil.rmtree(work / "stage", ignore_errors=True)
    print(f"{'PASS' if not failures else 'FAIL'} inrt-slim smoke on {model} API {sdk}: "
          + (f"{len(failures)} failed ({', '.join(failures)})" if failures else "all checks passed"))
    print(f"note: originals are not restored; run: py -3.12 -I tools/inrt-slim/smoke/smoke_check.py restore -s {serial} --work {work}")
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
