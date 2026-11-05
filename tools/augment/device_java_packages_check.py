"""Java direct access (app core/plugin/javapackage): the classes of net.sourceforge.pinyin4j from the Pinyin4j plugin and of
org.apache.commons.lang3, org.apache.commons.io and com.fasterxml.jackson from the Java Libraries plugin, the guidance where
they cannot be loaded, and the timing of the paths the change touches.

    py -3.12 -I tools/augment/device_java_packages_check.py -s SERIAL states --plugin-apk NEW.apk --old-plugin-apk OLD.apk
    py -3.12 -I tools/augment/device_java_packages_check.py -s SERIAL java-libraries --plugin-apk JAVA_LIBRARIES.apk
    py -3.12 -I tools/augment/device_java_packages_check.py -s SERIAL retired
    py -3.12 -I tools/augment/device_java_packages_check.py -s SERIAL bench --probe-apk ANY.apk [--runs 5] [--json OUT]
    py -3.12 -I tools/augment/device_java_packages_check.py compare BASE.json PILOT.json [MORE.json ...]

states: in one host process (so the package broadcasts of each change are what makes it visible) the plugin goes through
not-installed, incompatible (--old-plugin-apk, a version without the export), enabled (--plugin-apk), plugin-disabled (the
Plugin Center switch through PluginEnableStore, on again after) and uninstalled. In each state the failing forms run once:
call, import, new, variable and package must print the guidance of the state (enabled: run to the end), detached never gets
it (its message names only the variable). In the enabled state bench/java_packages/functional.js must give the expected values. The
plugin is left uninstalled.

java-libraries: the same for the Java Libraries plugin (1.0.0 is its first version, so there is no incompatible state):
not-installed, enabled (--plugin-apk; the forms reach all three packages, bench/java_packages/functional_java_libraries.js
checks StringUtils, IOUtils / FilenameUtils / FileUtils and ObjectMapper writing and reading, and that a class of each
library comes from a PathClassLoader over the base.apk of the plugin), plugin-disabled, and not-installed again after the
uninstall (after-uninstall). The plugin is left uninstalled.

retired: the packages of libraries AutoJs6 no longer includes (PluginJavaPackageCatalog.RETIRED) in five forms; each must
end with the notice of its library, with the replacing module and plugin where the catalog has them. No plugin is touched.

bench: bench/java_packages/bench.js and bench_dex.js (failed lookups after runtime.loadDex of --probe-apk) run once to warm
up, then --runs times each; prints min / median / max per case (microseconds per operation) and the scheduling group of
the host process (PCY) before and after; a change of it makes the numbers incomparable. The plugin state is left as found.
--json writes the samples for compare, which prints the medians side by side with their ratio, and the ratio of each case
to ref-type-error of the same file (a Rhino TypeError, to see a drift of the device state).

The device directory is removed at the end. Prints PASS / FAIL (states) and returns 1 on a failure.
"""
import argparse
import json
import pathlib
import re
import statistics
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import device_bench as db  # noqa: E402

PINYIN4J = "io.github.supermonster003.autojs6.plugin.pinyin4j"
JAVA_LIBRARIES = "io.github.supermonster003.autojs6.plugin.java.libraries"
LOCAL = db.HERE / "bench" / "java_packages"
REMOTE = f"{db.DEVICE_DIR}/java-packages"
MARK_RE = re.compile(r"AJ6JP (\S+) (.+)$")
BENCH_RE = re.compile(r"AJ6JP bench (\S+) ([\d.]+)$")
SWITCH_MARK = "AJ6JPSWITCH"
DONE = "AJ6JP form-done"

# The failing forms; each ends its script with an uncaught error unless the classes can be loaded.
# zh-CN: 失败的几种写法; 类不能加载时各自以未捕获的错误结束脚本.
PINYIN4J_FORMS = {
    "call": "net.sourceforge.pinyin4j.PinyinHelper.toHanyuPinyinStringArray(27721);",
    "import": "importClass(net.sourceforge.pinyin4j.PinyinHelper);",
    "new": "new net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat();",
    "variable": "var P = net.sourceforge.pinyin4j.PinyinHelper; P.toHanyuPinyinStringArray(27721);",
    "package": "importPackage(net.sourceforge.pinyin4j); PinyinHelper.toHanyuPinyinStringArray(27721);",
    "detached": "var f = net.sourceforge.pinyin4j.PinyinHelper.toHanyuPinyinStringArray; f(27721);",
}
# The same forms over the three packages of Java Libraries.
# zh-CN: Java Libraries 三个包的同样几种写法.
JAVA_LIBRARIES_FORMS = {
    "call": "org.apache.commons.lang3.StringUtils.isBlank('');",
    "import": "importClass(org.apache.commons.io.IOUtils);",
    "new": "new com.fasterxml.jackson.databind.ObjectMapper();",
    "variable": "var U = org.apache.commons.io.FilenameUtils; U.getExtension('a.txt');",
    "package": "importPackage(com.fasterxml.jackson.databind); new ObjectMapper();",
    "detached": "var f = org.apache.commons.lang3.StringUtils.isBlank; f('');",
}
GUIDED_FORMS = ["call", "import", "new", "variable", "package"]

# A fragment of the guidance of each state in English and in Simplified Chinese (the app languages of the test devices).
# zh-CN: 各状态指引中的一段, 英文与简体中文 (测试设备的应用语言).
GUIDANCE = {
    "not-installed": ("which is not installed", "该插件尚未安装"),
    "incompatible": ("does not export it", "没有导出该类"),
    "plugin-disabled": ("which is disabled", "该插件已被禁用"),
}

PINYIN4J_FUNCTIONAL = {
    "typeof": ["ok", "function"],
    "direct-call": ["ok", "han4"],
    "packages-call": ["ok", "guo2"],
    "import-class": ["ok", "zhong1"],
    # pinyin4j 2.5.1 toHanYuPinyinString adds no separator where its look-ahead for a longer word reaches the end of the
    # string (two characters that are not one dictionary word), the same in any process.
    # zh-CN: pinyin4j 2.5.1 的 toHanYuPinyinString 向后查找更长词条到达字符串末尾时不加分隔符 (两个字不构成一个词条), 与进程无关.
    "format": ["ok", "ZHŌNGGUÓ"],
    "checked-exception": ["ok", "net.sourceforge.pinyin4j.format.exception.BadHanyuPinyinOutputFormatCombination"],
    "class-loader": ["ok", [True, True]],
    "module": ["ok", "han4"],
}

JAVA_LIBRARIES_FUNCTIONAL = {
    "typeof": ["ok", ["function", "function", "function"]],
    "lang3-is-blank": ["ok", ["true", "false", "true"]],
    "lang3-abbreviate": ["ok", "abc..."],
    "io-to-string": ["ok", "hello io"],
    "io-filename": ["ok", "gz"],
    "io-file-utils": ["ok", "x1"],
    "jackson-write": ["ok", '{"name":"aj6","ok":true}'],
    "jackson-tree": ["ok", ["3", "d"]],
    "jackson-read": ["ok", ["v", "2"]],
    "jackson-core": ["ok", "JSON"],
    "jackson-annotation": ["ok", "function"],
    # [PathClassLoader, over the base.apk of the plugin (, jackson-core in the loader of jackson-databind)]
    # zh-CN: [PathClassLoader, 加载自插件的 base.apk (, jackson-core 与 jackson-databind 同一加载器)]
    "lang3-loader": ["ok", [True, True]],
    "io-loader": ["ok", [True, True]],
    "jackson-loader": ["ok", [True, True, True]],
}


class Subject:
    """A plugin under test: package, title in the guidance, forms, functional script and its values.
    zh-CN: 被测插件: 包名, 指引中的插件名, 各写法, 功能脚本及其期望值."""

    def __init__(self, plugin, title, forms, functional, expected):
        self.plugin, self.title, self.forms, self.functional, self.expected = plugin, title, forms, functional, expected


PINYIN4J_SUBJECT = Subject(PINYIN4J, "Pinyin4j", PINYIN4J_FORMS, "functional.js", PINYIN4J_FUNCTIONAL)
JAVA_LIBRARIES_SUBJECT = Subject(JAVA_LIBRARIES, "Java Libraries", JAVA_LIBRARIES_FORMS, "functional_java_libraries.js",
                                 JAVA_LIBRARIES_FUNCTIONAL)


def push(serial, local, name):
    db.adb(serial, "push", str(local), f"{REMOTE}/{name}", check=True)
    return f"{REMOTE}/{name}"


def run_text(serial, name, text, wait=60):
    script = db.HERE / "__pycache__" / f"aj6_jp_{name}.js"
    script.parent.mkdir(exist_ok=True)
    script.write_text(text, encoding="utf-8")
    return db.run_script(serial, push(serial, script, script.name), wait)


def installed(serial, plugin):
    return f"package:{plugin}" in db.adb(serial, "shell", "pm", "list", "packages", plugin).stdout.split()


def set_plugin_enabled(serial, plugin, enabled):
    value = "true" if enabled else "false"
    text = (
        "var store = org.autojs.autojs.core.plugin.center.PluginEnableStore.INSTANCE;\n"
        "var context = org.autojs.autojs.app.GlobalAppContext.get();\n"
        f"store.setEnabled(context, '{plugin}', {value});\n"
        f"console.log('{SWITCH_MARK} ' + store.isEnabled(context, '{plugin}', true));\n"
    )
    lines = run_text(serial, "switch", text)
    after = next((l.split(SWITCH_MARK + " ", 1)[1].strip() for l in lines if SWITCH_MARK + " " in l), None)
    if after != value:
        sys.exit(f"the Plugin Center switch did not change: {after}")


def check_forms(serial, subject, state, label=None):
    """Runs the failing forms; returns the failures. zh-CN: 运行各失败写法, 返回失败项."""
    failures = []
    fragments = GUIDANCE.get(state)
    state = label or state
    title = f'"{subject.title}"'
    for form, code in subject.forms.items():
        lines = run_text(serial, f"form_{form}", code + "\nconsole.log('" + DONE + "');\n")
        guided = [l for l in lines if title in l and any(f in l for g in GUIDANCE.values() for f in g)]
        done = any(DONE in l for l in lines)
        if fragments is None:
            ok, got = done and not guided, "ran to the end" if done else "failed"
        elif form in GUIDED_FORMS:
            ok = not done and any(any(f in l for f in fragments) for l in guided)
            got = "guidance" if ok else ("no guidance" if not guided else "other guidance: " + guided[0][-120:])
        else:
            ok, got = not done and not guided, "no guidance" if not guided else "guidance"
        print(f"{state} {form}: {'ok' if ok else 'FAIL'} ({got})")
        if not ok:
            failures.append(f"{state} {form}")
            for l in lines[-6:]:
                print("    " + l[-200:])
    return failures


# The retired forms: code, library, and the replacing plugin (None: no replacement).
# zh-CN: 已不再内置的库的写法: 代码, 库名, 替代插件 (None: 没有替代).
RETIRED = {
    "call": ("com.ibm.icu.text.Transliterator.getInstance('Any-Latin');", "ICU4J", None),
    "import": ("importClass(javax.mail.Session);", "JavaMail", '"3-Stamp Mail"'),
    "new": ("new com.huaban.analysis.jieba.JiebaSegmenter();", "Jieba Analysis", None),
    "package": ("importPackage(com.zqc.opencc.android.lib); ChineseConverter.convert('a', null, context);", "OpenCC (android-opencc)", '"3-Hanzi CC"'),
    "nested": ("importClass(com.google.mlkit.vision.common.InputImage);", "ML Kit", '"ML Kit OCR (Chinese)" / "ML Kit Barcode"'),
}
RETIRED_FRAGMENTS = ("no longer includes since 6.8.0", "起不再内置")
NL = chr(10)


def retired(args):
    """Runs the retired forms; prints PASS / FAIL. zh-CN: 运行已不再内置的库的各写法, 输出 PASS / FAIL."""
    failures = []
    for form, (code, library, plugins) in RETIRED.items():
        lines = run_text(args.serial, f"retired_{form}", f"{code}{NL}console.log('{DONE}');{NL}")
        notices = [l for l in lines if library in l and any(f in l for f in RETIRED_FRAGMENTS)]
        done = any(DONE in l for l in lines)
        ok = not done and bool(notices) and (plugins is None or plugins in notices[0])
        replaced = "" if plugins is None else (", replacement named" if notices and plugins in notices[0] else ", no replacement")
        print(f"retired {form}: {'ok' if ok else 'FAIL'} ({'notice' if notices else 'no notice'}{replaced})")
        if not ok:
            failures.append(f"retired {form}")
            for l in lines[-6:]:
                print("    " + l[-200:])
    print("FAIL: " + ", ".join(failures) if failures else "PASS")
    return 1 if failures else 0


def check_functional(serial, subject):
    lines = db.run_script(serial, push(serial, LOCAL / subject.functional, subject.functional), 60)
    items = {}
    for l in lines:
        m = MARK_RE.search(l)
        if m and m.group(1) != "bench":
            items[m.group(1)] = json.loads(m.group(2))
    failures = []
    for item, want in subject.expected.items():
        got = items.get(item)
        ok = got == want or (item == "module" and got and got[0] == "ok")
        print(f"enabled {item}: {'ok' if ok else 'FAIL'} {json.dumps(got)}")
        if not ok:
            failures.append(f"enabled {item}")
    return failures


def states(args):
    s, subject = args.serial, PINYIN4J_SUBJECT
    plugin = subject.plugin
    failures = []
    try:
        if installed(s, plugin):
            db.adb(s, "uninstall", plugin, check=True)
        failures += check_forms(s, subject, "not-installed")
        db.adb(s, "install", "-r", args.old_plugin_apk, check=True)
        failures += check_forms(s, subject, "incompatible")
        db.adb(s, "install", "-r", args.plugin_apk, check=True)
        failures += check_forms(s, subject, "enabled")
        failures += check_functional(s, subject)
        set_plugin_enabled(s, plugin, False)
        failures += check_forms(s, subject, "plugin-disabled")
        set_plugin_enabled(s, plugin, True)
        db.adb(s, "uninstall", plugin, check=True)
        failures += check_forms(s, subject, "not-installed")
    finally:
        if installed(s, plugin):
            db.adb(s, "uninstall", plugin)
    print("FAIL: " + ", ".join(failures) if failures else "PASS")
    return 1 if failures else 0


def java_libraries(args):
    s, subject = args.serial, JAVA_LIBRARIES_SUBJECT
    plugin = subject.plugin
    failures = []
    try:
        if installed(s, plugin):
            db.adb(s, "uninstall", plugin, check=True)
        failures += check_forms(s, subject, "not-installed")
        db.adb(s, "install", "-r", args.plugin_apk, check=True)
        failures += check_forms(s, subject, "enabled")
        failures += check_functional(s, subject)
        set_plugin_enabled(s, plugin, False)
        failures += check_forms(s, subject, "plugin-disabled")
        set_plugin_enabled(s, plugin, True)
        db.adb(s, "uninstall", plugin, check=True)
        failures += check_forms(s, subject, "not-installed", "after-uninstall")
    finally:
        if installed(s, plugin):
            db.adb(s, "uninstall", plugin)
    print("FAIL: " + ", ".join(failures) if failures else "PASS")
    return 1 if failures else 0


def pcy(serial):
    out = db.adb(serial, "shell", "ps", "-A", "-o", "PCY,PID,NAME").stdout
    rows = [l.split() for l in out.splitlines() if l.strip().endswith(db.PACKAGE)]
    return " ".join(f"{r[0]}:{r[1]}" for r in rows) or "none"


def collect(lines, samples):
    for l in lines:
        m = BENCH_RE.search(l)
        if m:
            samples.setdefault(m.group(1), []).append(float(m.group(2)))
        elif "AJ6JP bench-note" in l or "/E:" in l:
            print("    " + l[-200:])


def bench(args):
    s = args.serial
    main = push(s, LOCAL / "bench.js", "bench.js")
    dex = push(s, LOCAL / "bench_dex.js", "bench_dex.js")
    push(s, pathlib.Path(args.probe_apk), "probe.apk")
    before = pcy(s)
    collect(db.run_script(s, main, 180), {})
    collect(db.run_script(s, dex, 120), {})
    samples = {}
    for _ in range(args.runs):
        collect(db.run_script(s, main, 180), samples)
        collect(db.run_script(s, dex, 120), samples)
    after = pcy(s)
    print(f"label {args.label}: PCY before {before}, after {after}")
    for case, values in samples.items():
        values.sort()
        print(f"{case}: min={values[0]:.3f} median={statistics.median(values):.3f} max={values[-1]:.3f} us n={len(values)}")
    if args.json:
        pathlib.Path(args.json).write_text(json.dumps({"label": args.label, "pcy": [before, after], "samples": samples}, indent=1), encoding="utf-8")
    return 0


def compare(args):
    files = [json.loads(pathlib.Path(p).read_text(encoding="utf-8")) for p in args.files]
    cases = list(dict.fromkeys(c for f in files for c in f["samples"]))
    medians = [{c: statistics.median(v) for c, v in f["samples"].items()} for f in files]
    print("case | " + " | ".join(f["label"] for f in files) + " | ratio to first | per ref-type-error")
    for case in cases:
        row = [m.get(case) for m in medians]
        cells = [f"{v:.3f}" if v is not None else "-" for v in row]
        ratios = [f"{v / row[0]:.2f}" if v is not None and row[0] else "-" for v in row[1:]]
        refs = [f"{v / m['ref-type-error']:.3f}" if v is not None and m.get("ref-type-error") else "-" for v, m in zip(row, medians)]
        print(f"{case} | " + " | ".join(cells) + " | " + " ".join(ratios) + " | " + " ".join(refs))
    print("PCY: " + "; ".join(f"{f['label']} {f['pcy'][0]} -> {f['pcy'][1]}" for f in files))
    return 0


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("-s", "--serial")
    sub = parser.add_subparsers(dest="command", required=True)
    p = sub.add_parser("states")
    p.add_argument("--plugin-apk", required=True, help="a Pinyin4j plugin that exports net.sourceforge.pinyin4j (1.4.0+)")
    p.add_argument("--old-plugin-apk", required=True, help="a Pinyin4j plugin without the export (1.3.x)")
    p = sub.add_parser("java-libraries")
    p.add_argument("--plugin-apk", required=True, help="a Java Libraries plugin (1.0.0+)")
    sub.add_parser("retired")
    p = sub.add_parser("bench")
    p.add_argument("--probe-apk", required=True, help="any APK with a dex, loaded by bench_dex.js")
    p.add_argument("--runs", type=int, default=5)
    p.add_argument("--label", default="run")
    p.add_argument("--json")
    p = sub.add_parser("compare")
    p.add_argument("files", nargs="+")
    args = parser.parse_args()
    # Device output may hold characters the console code page lacks (GBK here).
    # zh-CN: 设备输出可能含控制台代码页 (此处为 GBK) 没有的字符.
    sys.stdout.reconfigure(errors="backslashreplace")
    if args.command == "compare":
        return compare(args)
    if not args.serial:
        parser.error("-s SERIAL is required")
    db.adb(args.serial, "shell", "rm", "-rf", REMOTE)
    db.adb(args.serial, "shell", "mkdir", "-p", REMOTE, check=True)
    try:
        return {"states": states, "java-libraries": java_libraries, "retired": retired, "bench": bench}[args.command](args)
    finally:
        db.adb(args.serial, "shell", "rm", "-rf", REMOTE)


if __name__ == "__main__":
    sys.exit(main())
