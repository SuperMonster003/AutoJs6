"""Self-test of the inrt-slim size tools (docs/inrt-slim/ROADMAP.md P0.1 - P0.3).

    py -3.12 -I tools/size/test_inrt_tools.py

Covers inrt_reach_report.py (graph on a synthetic jdeps output, and end to end with javac + jdeps when a JDK is found),
inrt_manifest_audit.py (audit, conditional declarations, --compare), the resources.arsc locale parser of
inrt_size_baseline.py (a synthetic table with a default and a French configuration) and the P4.3 move list of
inrt_move_list.py (a synthetic source tree: moved sources, manifest, tests, test helpers, host-only declarations already
in the app flavor, --check, --gate and mixed files) and the P4.4 resource owners of inrt_res_owner.py (a synthetic resource tree: references from
code, ViewBinding, XML, assets, reflection and shared tests, the closure over what stays, @+id declarations, --check,
--apply, --gate and --overrides) and the P4.5 string owners of inrt_string_owner.py (a synthetic values tree: references
from code, other strings, string arrays, samples, uses by name, shared layouts and tests, the closure over what stays,
--check, --apply with sorted insertion, whole-file moves and the staging that leaves uncommitted edits of others alone,
and --overrides), and the P7.1 additions: the --gate check of shared code naming the app flavor (import, fully
qualified name, same package; names that resolve elsewhere), the fix hints of every gate (bilingual, ASCII punctuation),
inrt_size_gate.py (a synthetic APK: resource names from resources.arsc, the APK Signing Block left out, --update, pass,
fail with the growth tables, shrink note, DEX rows) and inrt_gates.py (documentation-only paths, `affected` on a temporary
repository).

zh-CN: inrt-slim 体积工具的自测. 覆盖可达性报告 (合成的 jdeps 输出, 以及找到 JDK 时用 javac + jdeps 端到端), 清单审计
(审计, 条件声明, --compare), inrt_size_baseline.py 的 resources.arsc 按语言解析 (含默认与法语配置的合成表), 以及
inrt_move_list.py 的 P4.3 搬迁清单 (合成源码树: 搬迁的源文件, 清单, 测试, 测试辅助类, app 风味中已有的宿主专用声明, --check,
--gate 与声明分属两边的文件), 以及 inrt_res_owner.py 的 P4.4 资源归属 (合成资源树: 代码, ViewBinding, XML, assets, 反射与
共用测试的引用, 留下资源的闭包, @+id 声明, --check, --apply, --gate 与 --overrides), 以及 inrt_string_owner.py 的 P4.5 字符串归属
(合成 values 树: 代码, 其他字符串, 字符串数组, 示例, 按名字取, 共用布局与测试的引用, 留下字符串的闭包, --check, 按名字有序插入的
--apply, 整个文件搬迁, 不暂存他人未提交改动的暂存方式, 以及 --overrides), 以及 P7.1 新增的部分: --gate 对共用代码用到 app 风味声明的检查 (import, 完整
限定名, 同一个包; 指向别处的同名者), 每道门禁的改法说明 (中英两段, ASCII 标点), inrt_size_gate.py (合成 APK: 从 resources.arsc 取资源名,
不计 APK 签名块, --update, 通过, 带增长表的失败, 变小时的提示, DEX 行), inrt_gates.py (只有文档的路径, 在临时仓库上运行 `affected`).
"""
from __future__ import annotations

import contextlib
import io
import json
import os
import shutil
import struct
import subprocess
import sys
import tempfile
import unittest
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

import inrt_gate_hints as hints  # noqa: E402
import inrt_gates as gates  # noqa: E402
import inrt_manifest_audit as audit  # noqa: E402
import inrt_move_list as moves  # noqa: E402
import inrt_reach_report as reach  # noqa: E402
import inrt_res_owner as owner  # noqa: E402
import inrt_size_baseline as baseline  # noqa: E402
import inrt_size_gate as size_gate  # noqa: E402
import inrt_string_owner as strings  # noqa: E402

P = "org.autojs.autojs."


def quiet(function, *args):
    with contextlib.redirect_stdout(io.StringIO()) as out:
        status = function(*args)
    return status, out.getvalue()


class ReachReportTest(unittest.TestCase):

    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.classes = self.root / "classes"
        # Kept code, a listed UI package with an inner class, a listed logic package and a ViewBinding class.
        # zh-CN: 保留代码, 带内部类的名单内界面包, 名单内逻辑包与一个 ViewBinding 类.
        for name, size in (("runtime/Kept", 100), ("ui/main/Screen", 40), ("ui/main/Screen$Inner", 10),
                           ("ui/main/Lonely", 7), ("core/plugin/center/Store", 30)):
            path = self.classes / ("org/autojs/autojs/%s.class" % name)
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(b"\0" * size)
        binding = self.classes / "org/autojs/autojs6/databinding/ScreenBinding.class"
        binding.parent.mkdir(parents=True, exist_ok=True)
        binding.write_bytes(b"\0" * 5)
        self.deps = self.root / "deps.txt"
        self.deps.write_text("\n".join([
            "classes -> classes",
            "   %sruntime.Kept -> %score.plugin.center.Store  classes" % (P, P),
            "   %score.plugin.center.Store -> %sui.main.Screen$Inner  classes" % (P, P),
            "   %sui.main.Screen -> %sruntime.Kept  classes" % (P, P),
            "   org.autojs.autojs6.databinding.ScreenBinding -> %sui.main.Screen  classes" % P,
        ]) + "\n", encoding="utf-8")
        self.list = self.root / "list.txt"
        self.list.write_text("[ui]\nui.main\n[logic]  # comment\ncore.plugin.center\n[later] optional\nruntime\n", encoding="utf-8")

    def tearDown(self):
        self.temp.cleanup()

    def model(self, groups=None):
        size = reach.class_sizes([self.classes])
        return reach.Model(size, reach.parse_edges(self.deps.read_text(encoding="utf-8")), reach.load_packages(self.list, groups))

    def test_packages_and_optional_groups(self):
        self.assertEqual(reach.load_packages(self.list), [("ui.main", "ui"), ("core.plugin.center", "logic")])
        self.assertEqual(len(reach.load_packages(self.list, ["all"])), 3)
        with self.assertRaises(SystemExit):
            reach.load_packages(self.list, ["missing"])

    def test_reachability_and_move_cost(self):
        model = self.model()
        self.assertEqual(model.size[P + "ui.main.Screen"], 50)
        result = model.reachability()
        self.assertEqual((result["listedClasses"], result["directClasses"], result["reachableClasses"]), (3, 1, 2))
        self.assertEqual(result["unreachableBytes"], 7)
        cost = model.move_cost()
        self.assertEqual((cost["ui.main"]["kept"], cost["ui.main"]["binding"], cost["ui.main"]["listed"]), (0, 1, 1))
        self.assertEqual(cost["core.plugin.center"]["kept"], 1)

    def test_cut_and_gate(self):
        cut = self.model().cut_summary(["ui.main"])
        self.assertEqual((cut["referrers"], cut["bindingReferrers"], cut["listedReferrers"]), (2, 1, 1))
        ui_only = self.root / "ui-only.txt"
        ui_only.write_text("ui.main\n", encoding="utf-8")
        common = ["--classes", str(self.classes), "--deps", str(self.deps), "--packages", str(self.list)]
        self.assertEqual(quiet(reach.main, common + ["--assert-no-refs", str(ui_only)])[0], 1)
        # Every group (the optional one included): only the ViewBinding class refers in, which --allow-databinding ignores.
        # zh-CN: 全部分组 (含 optional): 只有 ViewBinding 类从外部引用, --allow-databinding 时忽略.
        gate = ["--assert-no-refs", str(self.list), "--assert-groups", "all"]
        self.assertEqual(quiet(reach.main, common + gate)[0], 1)
        status, out = quiet(reach.main, common + gate + ["--allow-databinding"])
        self.assertEqual(status, 0, out)
        status, out = quiet(reach.main, common + ["--assert-no-refs", str(self.list), "--allow-databinding"])
        self.assertEqual(status, 1, out)  # runtime.Kept -> core.plugin.center.Store

    def test_package_gate(self):
        """P6.9: references into excluded packages of any name, from a saved jdeps output that is not limited to org.autojs.
        zh-CN: P6.9: 对排除包 (任意包名) 的引用, 读取不限于 org.autojs 的 jdeps 输出."""
        packages = self.root / "excluded.txt"
        packages.write_text("# stubs\norg.autojs.plugin.offlinedocs  # constants only\n\ncom.google.zxing\n", encoding="utf-8")
        self.assertEqual(reach.load_full_packages(packages), ["org.autojs.plugin.offlinedocs", "com.google.zxing"])
        clean = self.root / "clean.txt"
        clean.write_text("classes -> not found\n   %sruntime.Kept -> java.lang.String  java.base\n"
                         "   com.google.zxingx.Other -> com.google.zxing.BarcodeFormat  not found\n" % P, encoding="utf-8")
        refs = reach.package_refs(clean.read_text(encoding="utf-8"), reach.load_full_packages(packages))
        self.assertEqual(dict(refs), {"com.google.zxingx.Other": {"com.google.zxing.BarcodeFormat"}})
        dirty = self.root / "dirty.txt"
        dirty.write_text("   %sui.main.Screen$Inner -> com.google.zxing.qrcode.QRCodeWriter$1  not found\n"
                         "   com.google.zxing.common.BitMatrix -> com.google.zxing.BarcodeFormat  not found\n"
                         "   %sruntime.Kept -> org.autojs.plugin.offlinedocs.api.OfflineDocsPluginContract  not found\n" % (P, P), encoding="utf-8")
        refs = reach.package_refs(dirty.read_text(encoding="utf-8"), reach.load_full_packages(packages))
        self.assertEqual(dict(refs), {P + "ui.main.Screen": {"com.google.zxing.qrcode.QRCodeWriter"},
                                      P + "runtime.Kept": {"org.autojs.plugin.offlinedocs.api.OfflineDocsPluginContract"}})
        common = ["--classes", str(self.classes), "--deps", str(self.deps), "--packages", str(self.list), "--assert-no-package-refs", str(packages)]
        status, out = quiet(reach.main, common + ["--package-deps", str(dirty)])
        self.assertEqual(status, 1, out)
        self.assertIn("~.runtime.Kept -> org.autojs.plugin.offlinedocs.api.OfflineDocsPluginContract", out)
        only_other = self.root / "other.txt"
        only_other.write_text("   %sruntime.Kept -> java.lang.String  java.base\n" % P, encoding="utf-8")
        status, out = quiet(reach.main, common + ["--package-deps", str(only_other)])
        self.assertEqual(status, 0, out)
        self.assertIn("PASS no-package-refs gate", out)

    def test_class_entries_and_exclusions(self):
        # `!ui.main.Screen` keeps the class out of ui.main, `ui.main.Lonely` names one class (P4.1 splits ui.floating so).
        # zh-CN: `!ui.main.Screen` 把该类排除在 ui.main 之外, `ui.main.Lonely` 只点名一个类 (P4.1 这样拆分 ui.floating).
        split = self.root / "split.txt"
        split.write_text("[ui]\nui.main\n!ui.main.Screen\n[one]\nui.main.Lonely\n", encoding="utf-8")
        model = reach.Model(reach.class_sizes([self.classes]), reach.parse_edges(self.deps.read_text(encoding="utf-8")),
                            reach.load_packages(split))
        self.assertEqual(model.packages, [("ui.main", "ui"), ("ui.main.Lonely", "one")])
        self.assertIsNone(model.package_of(P + "ui.main.Screen"))
        self.assertEqual(model.package_of(P + "ui.main.Lonely"), "ui.main.Lonely")
        self.assertEqual(model.package_of(P + "ui.main.LonelyOther"), "ui.main")
        self.assertEqual(model.reachability()["listedClasses"], 1)
        # Screen is now outside the list, so nothing refers into it.
        # zh-CN: Screen 已在名单之外, 不再有外部引用.
        common = ["--classes", str(self.classes), "--deps", str(self.deps), "--packages", str(self.list)]
        status, out = quiet(reach.main, common + ["--assert-no-refs", str(split), "--assert-groups", "ui"])
        self.assertEqual(status, 0, out)

    def test_report_files(self):
        markdown, report = self.root / "r.md", self.root / "r.json"
        status, _ = quiet(reach.main, ["--classes", str(self.classes), "--deps", str(self.deps), "--packages", str(self.list),
                                       "--markdown", str(markdown), "--json", str(report)])
        self.assertEqual(status, 0)
        self.assertIn("`~.core.plugin.center.Store` -> `~.ui.main.Screen`", markdown.read_text(encoding="utf-8"))


class ReachEndToEndTest(unittest.TestCase):
    """Real javac + jdeps on a few classes; skipped without a JDK. zh-CN: 真实的 javac + jdeps; 没有 JDK 时跳过."""

    def test_javac_and_jdeps(self):
        jdeps = reach.find_jdeps(None)
        javac = str(Path(jdeps).with_name(Path(jdeps).name.replace("jdeps", "javac"))) if jdeps else None
        if not jdeps or not javac or not Path(javac).is_file():
            self.skipTest("no JDK (set JAVA_HOME)")
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            sources = {
                "org/autojs/autojs/runtime/Kept.java": "package org.autojs.autojs.runtime; public class Kept { "
                                                       "public Object open() { return new org.autojs.autojs.ui.main.Screen(); } }",
                "org/autojs/autojs/ui/main/Screen.java": "package org.autojs.autojs.ui.main; public class Screen { "
                                                         "class Inner {} Object kept = new org.autojs.autojs.runtime.Kept(); }",
            }
            for name, text in sources.items():
                path = root / "src" / name
                path.parent.mkdir(parents=True)
                path.write_text(text, encoding="utf-8")
            out = root / "classes"
            subprocess.run([javac, "-d", str(out), *[str(root / "src" / n) for n in sources]], check=True, capture_output=True)
            listed = root / "list.txt"
            listed.write_text("[ui]\nui.main\n", encoding="utf-8")
            args = ["--classes", str(out), "--jdeps", jdeps, "--packages", str(listed)]
            status, text = quiet(reach.main, args + ["--assert-no-refs", str(listed)])
            self.assertEqual(status, 1, text)
            self.assertIn("~.runtime.Kept -> ~.ui.main.Screen", text)
            listed.write_text("[ui]\nui.main\nruntime\n", encoding="utf-8")
            self.assertEqual(quiet(reach.main, args + ["--assert-no-refs", str(listed)])[0], 0)


MANIFEST = """<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="org.autojs.autojs6.inrt">
  <uses-permission android:name="android.permission.INTERNET"/>
  <application android:label="x">
    <activity android:name="org.autojs.autojs.inrt.SplashActivity" android:exported="true">
      <intent-filter><action android:name="android.intent.action.MAIN"/></intent-filter>
    </activity>
    <service android:name="org.autojs.autojs.core.accessibility.AccessibilityServiceUsher" android:exported="true">
      <intent-filter><action android:name="android.accessibilityservice.AccessibilityService"/></intent-filter>
    </service>
    <receiver android:name="org.autojs.autojs.external.widget.ScriptWidget" android:exported="false">
      <intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE"/></intent-filter>
    </receiver>
    <activity android:name=".ui.Unknown"/>
    <receiver android:name="org.autojs.autojs.timing.TaskReceiver">
      <intent-filter><action android:name="org.autojs.autojs.action.task"/><action android:name="x.NEW"/></intent-filter>
    </receiver>
  </application>
</manifest>"""

ALLOWLIST = """[keep]
activity org.autojs.autojs.inrt.SplashActivity actions=android.intent.action.MAIN
receiver org.autojs.autojs.timing.TaskReceiver actions=org.autojs.autojs.action.task
activity org.autojs.autojs.inrt.LogActivity
[conditional]
service org.autojs.autojs.core.accessibility.AccessibilityServiceUsher actions=android.accessibilityservice.AccessibilityService if=accessibility
service org.autojs.autojs.core.notification.NotificationListenerService if=notification-listener
[extra: labels]
receiver org.autojs.autojs.external.widget.ScriptWidget ref=A1
activity org.autojs.autojs.external.tile.Gone ref=A3
"""


class ManifestAuditTest(unittest.TestCase):

    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.allowlist = self.root / "allow.txt"
        self.allowlist.write_text(ALLOWLIST, encoding="utf-8")

    def tearDown(self):
        self.temp.cleanup()

    def test_audit(self):
        report = audit.audit(ET.fromstring(MANIFEST), audit.load_allowlist(self.allowlist))
        names = {row["name"]: row for row in report["extras"]}
        self.assertEqual(set(names), {"org.autojs.autojs.external.widget.ScriptWidget", "org.autojs.autojs6.inrt.ui.Unknown"})
        self.assertEqual(names["org.autojs.autojs.external.widget.ScriptWidget"]["ref"], "A1")
        self.assertEqual(names["org.autojs.autojs6.inrt.ui.Unknown"]["exported"], "implicit-false")
        self.assertEqual([r["unexpectedActions"] for r in report["unexpectedActions"]], [["x.NEW"]])
        self.assertEqual(report["goneLabels"], ["~.external.tile.Gone"])
        self.assertEqual(report["missingAllowed"], ["~.inrt.LogActivity"])
        self.assertEqual(len(report["failures"]), 2)

    def test_conditional_expectations(self):
        root = ET.fromstring(MANIFEST)
        allow = audit.load_allowlist(self.allowlist)
        failures = audit.audit(root, allow, expect_absent=["accessibility"], expect_present=["notification-listener"])["failures"]
        self.assertTrue(any("AccessibilityServiceUsher" in f and "expected absent" in f for f in failures))
        self.assertTrue(any("NotificationListenerService" in f and "expected present" in f for f in failures))

    def test_main_status_and_compare(self):
        before, after = self.root / "before.xml", self.root / "after.xml"
        before.write_text(MANIFEST, encoding="utf-8")
        after.write_text(MANIFEST.replace(' android:exported="false">', ' android:exported="true">', 1), encoding="utf-8")
        self.assertEqual(quiet(audit.main, [str(before), "--allowlist", str(self.allowlist)])[0], 1)
        clean = self.root / "clean.xml"
        clean.write_text(MANIFEST.replace('<activity android:name=".ui.Unknown"/>', "")
                         .replace('<action android:name="x.NEW"/>', ""), encoding="utf-8")
        self.assertEqual(quiet(audit.main, [str(clean), "--allowlist", str(self.allowlist)])[0], 1)  # the A1 label still fails
        self.assertEqual(quiet(audit.main, [str(before), "--compare", str(before)])[0], 0)
        status, out = quiet(audit.main, [str(after), "--compare", str(before)])
        self.assertEqual(status, 1, out)
        diff = audit.compare(ET.fromstring(after.read_text(encoding="utf-8")), ET.fromstring(MANIFEST))
        self.assertEqual(list(diff["changedComponents"]), ["receiver org.autojs.autojs.external.widget.ScriptWidget"])
        reordered = MANIFEST.replace('<action android:name="org.autojs.autojs.action.task"/><action android:name="x.NEW"/>',
                                     '<action android:name="x.NEW"/><action android:name="org.autojs.autojs.action.task"/>')
        self.assertTrue(audit.compare(ET.fromstring(reordered), ET.fromstring(MANIFEST))["equal"])


def string_pool(strings):
    data, offsets = b"", []
    for text in strings:
        encoded = text.encode("utf-8")
        offsets.append(len(data))
        data += bytes([len(text), len(encoded)]) + encoded + b"\0"
    while len(data) % 4:
        data += b"\0"
    start = 28 + 4 * len(strings)
    return struct.pack("<HHIIIIII", 0x0001, 28, start + len(data), len(strings), 0, 0x100, start, 0) \
        + struct.pack("<%dI" % len(strings), *offsets) + data


def type_chunk(language, values):
    config = bytearray(64)
    struct.pack_into("<I", config, 0, 64)
    config[8:10] = language
    offsets, entries = [], b""
    for value in values:
        if value is None:
            offsets.append(0xFFFFFFFF)
            continue
        offsets.append(len(entries))
        entries += struct.pack("<HHI", 8, 0, 0) + struct.pack("<HBBI", 8, 0, 0x03, value)
    start = 84 + 4 * len(values)
    return struct.pack("<HHIBBHII", 0x0201, 84, start + len(entries), 1, 0, 0, len(values), start) + bytes(config) \
        + struct.pack("<%dI" % len(values), *offsets) + entries


class ArscLocaleTest(unittest.TestCase):

    def test_synthetic_table(self):
        pool = string_pool(["Hello", "Bonjour", "shared"])
        chunks = type_chunk(b"\0\0", [0, 2, None]) + type_chunk(b"fr", [1, 2, None])
        package = struct.pack("<HHII", 0x0200, 288, 288 + len(chunks), 0x7F) + b"\0" * 276 + chunks
        table = struct.pack("<HHII", 0x0002, 12, 12 + len(pool) + len(package), 1) + pool + package
        result = baseline.arsc_locales(table)
        default, french = result["locales"][baseline.DEFAULT_LOCALE], result["locales"]["fr"]
        self.assertEqual((default["typeChunkBytes"], default["exclusiveStringBytes"], default["entries"]), (128, 12, 2))
        self.assertEqual((french["typeChunkBytes"], french["exclusiveStringBytes"], french["removableBytes"]), (128, 14, 142))
        self.assertTrue(french["host"])
        self.assertEqual(result["sharedStringBytes"], 13)
        self.assertEqual(result["summary"]["hostLocaleRemovableBytes"], 142)

    def test_packed_language(self):
        self.assertEqual(baseline._unpack_code(bytes([0xAD, 0x05]), ord("a")), "fil")
        self.assertEqual(baseline._unpack_code(b"zh", ord("a")), "zh")
        self.assertEqual(baseline._unpack_code(b"\0\0", ord("0")), "")


class MoveListTest(unittest.TestCase):

    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.src = self.root / "src"
        self.list = self.root / "list.txt"
        self.list.write_text("[ui]\nui.main\n!ui.main.Kept\n", encoding="utf-8")
        files = {
            # A listed file with a file-private class and a top-level function.
            # zh-CN: 名单内的文件, 带文件私有类与顶层函数.
            "main/java/org/autojs/autojs/ui/main/Screen.kt":
                "package org.autojs.autojs.ui.main\n\nclass Screen\n\nprivate data class Stamp(val time: Long)\n\n"
                "fun screenTitle() = \"class NotADeclaration\"\n",
            "main/java/org/autojs/autojs/ui/main/Kept.kt": "package org.autojs.autojs.ui.main\n\nobject Kept\n",
            "main/java/org/autojs/autojs/runtime/Engine.java": "package org.autojs.autojs.runtime;\n\npublic class Engine {}\n",
            "debug/java/org/autojs/autojs/ui/main/Probe.kt": "package org.autojs.autojs.ui.main\n\nclass Probe\n",
            "debug/AndroidManifest.xml": "<manifest><application><activity android:name=\"org.autojs.autojs.ui.main.Probe\" />"
                                         "</application></manifest>\n",
            "test/java/org/autojs/autojs/ui/main/ScreenTest.kt": "package org.autojs.autojs.ui.main\n\nclass ScreenTest { val s = Screen() }\n",
            "test/java/org/autojs/autojs/other/TitleTest.kt":
                "package org.autojs.autojs.other\n\nimport org.autojs.autojs.ui.main.screenTitle\n\nclass TitleTest { val t = screenTitle() }\n",
            "test/java/org/autojs/autojs/other/StringOnlyTest.kt":
                "package org.autojs.autojs.other\n\n// Screen\nclass StringOnlyTest { val n = \"org.autojs.autojs.ui.main.Screen\" }\n",
            "test/java/org/autojs/autojs/ui/main/KeptTest.kt": "package org.autojs.autojs.ui.main\n\nclass KeptTest { val k = Kept }\n",
            "testDebug/java/org/autojs/autojs/other/ProbeTest.kt":
                "package org.autojs.autojs.other\n\nimport org.autojs.autojs.ui.main.*\n\nclass ProbeTest { val p = Probe() }\n",
        }
        for name, text in files.items():
            path = self.src / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8")

    def tearDown(self):
        self.temp.cleanup()

    def generate(self, *extra):
        return quiet(moves.main, ["--list", str(self.list), "--src", str(self.src), "--tree", "test"] + list(extra))

    def test_sources_manifest_and_tests(self):
        status, out = self.generate()
        self.assertEqual(status, 0, out)
        lines = out.splitlines()
        sources = [line.split(" -> ") for line in lines if " -> app/src/app" in line and "#" not in line]
        self.assertEqual([(Path(s).name, t) for s, t in sources],
                         [("Screen.kt", "app/src/app/java"), ("Probe.kt", "app/src/appDebug/java")])
        self.assertIn("[sources] 2", lines)
        self.assertTrue(any("(the components of Probe) -> " in line for line in lines), out)
        tests = {Path(line.split(" -> ")[0]).name: line.split("  # ")[1] for line in lines if "  # " in line}
        # Same package, an imported top-level function and a wildcard import count; a name in a string or comment does not.
        # zh-CN: 同一个包, import 的顶层函数与通配 import 都算; 字符串或注释里的名字不算.
        self.assertEqual(tests, {"ScreenTest.kt": "ui.main.Screen", "TitleTest.kt": "ui.main.screenTitle",
                                 "ProbeTest.kt": "ui.main.Probe"})
        self.assertTrue(any("ProbeTest.kt -> app/src/testAppDebug/java" in line for line in lines), out)

    def test_check_and_mixed_files(self):
        listed = self.root / "moves.txt"
        status, out = self.generate("--out", str(listed))
        self.assertEqual(status, 0, out)
        status, out = self.generate("--check", str(listed))
        self.assertEqual(status, 0, out)
        (self.src / "main/java/org/autojs/autojs/ui/main/Kept.kt").write_text(
            "package org.autojs.autojs.ui.main\n\nobject Kept\n\nclass Moved\n", encoding="utf-8")
        with contextlib.redirect_stderr(io.StringIO()) as err:
            status, _ = self.generate("--check", str(listed))
        self.assertEqual(status, 2)
        self.assertIn("Kept.kt", err.getvalue())
        (self.src / "main/java/org/autojs/autojs/ui/main/Kept.kt").unlink()
        status, out = self.generate("--check", str(listed))
        self.assertEqual(status, 0, out)
        (self.src / "test/java/org/autojs/autojs/ui/main/KeptTest.kt").write_text(
            "package org.autojs.autojs.ui.main\n\nclass KeptTest { val s = Screen() }\n", encoding="utf-8")
        status, out = self.generate("--check", str(listed))
        self.assertEqual(status, 1, out)
        self.assertIn("+ ", out)

    def move(self, source, target):
        path = self.src / target
        path.parent.mkdir(parents=True, exist_ok=True)
        (self.src / source).rename(path)

    def test_gate_after_the_move(self):
        # Before the move the gate reports the move list: the files of the list and the tests naming them.
        # zh-CN: 搬迁前门禁报出搬迁清单: 名单内的文件与用到它们的测试.
        status, out = self.generate("--gate")
        self.assertEqual(status, 1, out)
        self.assertIn("gate: 2 sources of the list in the shared source sets, 3 shared tests to move to the app flavor test sets, "
                      "0 mixed", out)
        package = "java/org/autojs/autojs/"
        for source, target in (("main", "app"), ("debug", "appDebug")):
            for name in ("ui/main/Screen.kt", "ui/main/Probe.kt"):
                if (self.src / source / package / name).exists():
                    self.move("%s/%s%s" % (source, package, name), "%s/%s%s" % (target, package, name))
        for source, target, name in (("test", "testApp", "ui/main/ScreenTest.kt"), ("test", "testApp", "other/TitleTest.kt"),
                                     ("testDebug", "testAppDebug", "other/ProbeTest.kt")):
            self.move("%s/%s%s" % (source, package, name), "%s/%s%s" % (target, package, name))
        status, out = self.generate("--gate")
        self.assertEqual(status, 0, out)
        self.assertIn("gate: 0 sources of the list in the shared source sets, 0 shared tests to move to the app flavor test sets, "
                      "0 mixed", out)
        # A host-only class outside the list counts as well: a shared test naming it belongs to testApp.
        # zh-CN: 名单之外的宿主专用类同样算数: 用到它的共用测试应放在 testApp.
        (self.src / "app" / package / "external").mkdir(parents=True)
        (self.src / "app" / package / "external/Launcher.kt").write_text(
            "package org.autojs.autojs.external\n\nclass Launcher\n", encoding="utf-8")
        (self.src / "androidTest" / package / "other").mkdir(parents=True)
        (self.src / "androidTest" / package / "other/LaunchTest.kt").write_text(
            "package org.autojs.autojs.other\n\nimport org.autojs.autojs.external.Launcher\n\nclass LaunchTest { val l = Launcher() }\n",
            encoding="utf-8")
        status, out = self.generate("--gate")
        self.assertEqual(status, 1, out)
        self.assertIn("LaunchTest.kt -> app/src/androidTestApp/java  # external.Launcher", out)
        # Cluster code written back into main is reported, and a file mixing both sides wins with status 2.
        # zh-CN: 写回 main 的簇内代码会报出; 声明分属两边的文件优先, 退出码为 2.
        (self.src / "main" / package / "ui/main/Back.kt").write_text("package org.autojs.autojs.ui.main\n\nclass Back\n",
                                                                       encoding="utf-8")
        status, out = self.generate("--gate")
        self.assertEqual(status, 1, out)
        self.assertIn("shared source of the list: ", out)
        self.assertIn("Back.kt -> app/src/app/java", out)
        (self.src / "main" / package / "ui/main/Kept.kt").write_text(
            "package org.autojs.autojs.ui.main\n\nobject Kept\n\nclass Moved\n", encoding="utf-8")
        status, out = self.generate("--gate")
        self.assertEqual(status, 2, out)
        self.assertIn("mixed: ", out)

    def test_existing_app_sets_and_test_helpers(self):
        package = "java/org/autojs/autojs/"
        files = {
            # Host-only code outside the list, already in the app flavor: a shared test naming it moves as well.
            # zh-CN: 名单之外, 已在 app 风味中的宿主专用代码: 用到它的共用测试同样搬迁.
            "app/%sexternal/Launcher.kt": "package org.autojs.autojs.external\n\nclass Launcher\n",
            "androidTest/%sother/LaunchTest.kt":
                "package org.autojs.autojs.other\n\nimport org.autojs.autojs.external.Launcher\n\nclass LaunchTest { val l = Launcher() }\n",
            # The inrt flavor declares the same name (an S2 registration): a shared test naming it stays.
            # zh-CN: inrt 风味声明了同名对象 (S2 登记): 用到它的共用测试留下.
            "app/%sFlavorRegistrations.kt": "package org.autojs.autojs\n\nobject FlavorRegistrations\n",
            "inrt/%sFlavorRegistrations.kt": "package org.autojs.autojs\n\nobject FlavorRegistrations\n",
            "test/%sother/RegistrationsTest.kt":
                "package org.autojs.autojs.other\n\nimport org.autojs.autojs.FlavorRegistrations\n\n"
                "class RegistrationsTest { val r = FlavorRegistrations }\n",
            # A declaration of an app flavor test source set.
            # zh-CN: app 风味测试源集中的声明.
            "testApp/%sother/HostFixture.kt": "package org.autojs.autojs.other\n\nobject HostFixture\n",
            "test/%sother/HostFixtureTest.kt": "package org.autojs.autojs.other\n\nclass HostFixtureTest { val f = HostFixture }\n",
            # A unit test helper naming the list moves, and so does its user; the device test helper of the same name stays.
            # zh-CN: 用到名单的单测辅助类搬迁, 用到它的测试也搬迁; 设备测试中的同名辅助类留下.
            "test/%sother/ScreenFixture.kt":
                "package org.autojs.autojs.other\n\nimport org.autojs.autojs.ui.main.Screen\n\n"
                "object ScreenFixture { fun screen() = Screen() }\n",
            "test/%sother/FixtureUserTest.kt":
                "package org.autojs.autojs.other\n\nclass FixtureUserTest { val s = ScreenFixture.screen() }\n",
            "androidTest/%sother/ScreenFixture.kt": "package org.autojs.autojs.other\n\nobject ScreenFixture\n",
            "androidTest/%sother/DeviceUserTest.kt": "package org.autojs.autojs.other\n\nclass DeviceUserTest { val f = ScreenFixture }\n",
        }
        for name, text in files.items():
            path = self.src / (name % package)
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8")
        status, out = self.generate()
        self.assertEqual(status, 0, out)
        tests = {}
        for line in out.splitlines():
            if "  # " in line:
                source, rest = line.split(" -> ")
                tests[Path(source).relative_to(self.src).as_posix().replace(package, "")] = (rest.split("  # ")[0],
                                                                                               rest.split("  # ")[1])
        self.assertEqual(tests, {
            "test/ui/main/ScreenTest.kt": ("app/src/testApp/java", "ui.main.Screen"),
            "test/other/TitleTest.kt": ("app/src/testApp/java", "ui.main.screenTitle"),
            "testDebug/other/ProbeTest.kt": ("app/src/testAppDebug/java", "ui.main.Probe"),
            "androidTest/other/LaunchTest.kt": ("app/src/androidTestApp/java", "external.Launcher"),
            "test/other/HostFixtureTest.kt": ("app/src/testApp/java", "other.HostFixture"),
            "test/other/ScreenFixture.kt": ("app/src/testApp/java", "ui.main.Screen"),
            "test/other/FixtureUserTest.kt": ("app/src/testApp/java", "other.ScreenFixture"),
        })
        # After the move the gate passes; the same files back in the shared test sets are reported.
        # zh-CN: 搬迁后门禁通过; 同样的文件回到共用测试源集时被报出.
        for source, target in (("main/%sui/main/Screen.kt", "app/%sui/main/Screen.kt"),
                               ("debug/%sui/main/Probe.kt", "appDebug/%sui/main/Probe.kt")):
            self.move(source % package, target % package)
        for name, (target, _) in tests.items():
            source_set, rest = name.split("/", 1)
            self.move("%s/%s%s" % (source_set, package, rest), "%s/%s%s" % (target.split("/")[2], package, rest))
        status, out = self.generate("--gate")
        self.assertEqual(status, 0, out)
        self.move("testApp/%sother/FixtureUserTest.kt" % package, "test/%sother/FixtureUserTest.kt" % package)
        status, out = self.generate("--gate")
        self.assertEqual(status, 1, out)
        self.assertIn("shared test to move: ", out)
        self.assertIn("FixtureUserTest.kt -> app/src/testApp/java  # other.ScreenFixture", out)

    def test_fun_interface_declares_a_class(self):
        # `fun interface Name` declares Name and no member called "interface", which every test of the same package that
        # says `interface` would name (P6.23).
        # zh-CN: `fun interface Name` 声明的是 Name, 不是名为 "interface" 的成员; 否则同包中写了 `interface` 的测试都算用到它 (P6.23).
        source = "package org.autojs.autojs.engine\n\nfun interface Callback {\n    fun call()\n}\n\nfun helper() = 1\n"
        _, decls = moves.declarations(Path("Callback.kt"), source)
        self.assertEqual(sorted(name for name, _, _ in decls), ["Callback", "helper"])


class ResOwnerTest(unittest.TestCase):

    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.src = self.root / "app" / "src"
        self.keep = self.root / "keep.txt"
        self.keep.write_text("# icon set\ndrawable/*_black_*dp  # Material icon set\n", encoding="utf-8")
        pkg = "java/org/autojs/autojs/"
        files = {
            # Reached from the app side only: the layout (by its ViewBinding class), what it includes and names, the night
            # variant of a drawable; a tools: attribute and a comment name nothing.
            # zh-CN: 只从 app 侧可达: 布局 (经 ViewBinding 类), 它 include 与用到的资源, drawable 的夜间变体; tools: 属性与注释不算引用.
            "main/res/layout/screen_host.xml":
                "<LinearLayout xmlns:tools=\"http://schemas.android.com/tools\"><!-- @drawable/tools_only -->\n"
                "<include layout=\"@layout/row_host\" /><ImageView android:id=\"@+id/host_title\" android:src=\"@drawable/host_badge\""
                " tools:src=\"@drawable/tools_only\" /></LinearLayout>\n",
            "main/res/layout/row_host.xml": "<ImageView android:src=\"@drawable/ic_star_black_48dp\" />\n",
            "main/res/drawable/host_badge.xml": "<shape><solid android:color=\"@color/accent\" /></shape>\n",
            "main/res/drawable-night/host_badge.xml": "<shape />\n",
            "main/res/drawable/ic_star_black_48dp.xml": "<vector />\n",
            "main/res/drawable/tools_only.xml": "<shape />\n",
            "main/res/drawable/app_only_icon.xml": "<shape />\n",
            "main/res/drawable/comment_code.xml": "<shape />\n",
            "main/res/menu/menu_host.xml": "<menu><item android:title=\"@string/text_host\" /></menu>\n",
            "main/res/xml/host_prefs.xml": "<PreferenceScreen />\n",
            # Stays: named by shared code (ViewBinding) and what it names, a values resource names it, a shared test names it
            # (also by reflection), a sample names it, it declares an id that shared code needs.
            # zh-CN: 留下: 被共用代码 (ViewBinding) 用到及其用到的资源, 被值资源用到, 被共用测试用到 (含反射), 被示例用到, 声明了共用代码需要的 id.
            "main/res/layout/shared_screen.xml": "<FrameLayout android:background=\"@drawable/shared_bg\" />\n",
            "main/res/drawable/shared_bg.xml": "<shape />\n",
            "main/res/drawable/needed_by_value.xml": "<shape />\n",
            "main/res/drawable/reflected.xml": "<shape />\n",
            "main/res/menu/menu_shared_test.xml": "<menu />\n",
            "main/res/raw/sample_clip.mp4": "clip",
            "main/res/layout/id_holder.xml": "<View android:id=\"@+id/shared_id\" />\n",
            "main/res/values/styles.xml":
                "<resources><color name=\"accent\">#fff</color><string name=\"text_host\">Host</string>"
                "<style name=\"Host.Page\"><item name=\"android:background\">@drawable/needed_by_value</item></style></resources>\n",
            "main/assets/sample/clip.js": "ui.videoView.setSource('@raw/sample_clip');\n",
            "debug/res/raw/debug_key.der": "key",
            "app/res/layout/app_page.xml": "<ImageView android:src=\"@drawable/app_only_icon\" />\n",
            "app/" + pkg + "ui/HostActivity.kt":
                "package org.autojs.autojs.ui\n\nimport org.autojs.autojs6.R\nimport org.autojs.autojs6.databinding.ScreenHostBinding\n\n"
                "class HostActivity { val b: ScreenHostBinding? = null\n"
                "    val ids = listOf(R.menu.menu_host, R.layout.id_holder, R.raw.sample_clip, R.layout.app_page, R.drawable.comment_code,\n"
                "        R.drawable.reflected, R.menu.menu_shared_test, R.layout.shared_screen) }\n",
            "app/" + pkg + "ui/Prefs.kt": "package org.autojs.autojs.ui\n\nimport org.autojs.autojs6.R.xml.host_prefs\n\nval prefs = host_prefs\n",
            "appDebug/" + pkg + "ui/DebugKey.kt": "package org.autojs.autojs.ui\n\nval key = org.autojs.autojs6.R.raw.debug_key\n",
            "main/" + pkg + "core/Shared.kt":
                "package org.autojs.autojs.core\n\nimport org.autojs.autojs6.R\nimport org.autojs.autojs6.databinding.SharedScreenBinding\n\n"
                "// R.drawable.comment_code\nclass Shared { val b: SharedScreenBinding? = null; val id = R.id.shared_id\n"
                "    val framework = android.R.drawable.host_badge }\n",
            "androidTest/" + pkg + "core/MenuTest.kt": "package org.autojs.autojs.core\n\nclass MenuTest { val m = R.menu.menu_shared_test }\n",
            "test/" + pkg + "core/ReflectTest.kt":
                "package org.autojs.autojs.core\n\nclass ReflectTest { val f = R.drawable::class.java.getDeclaredField(\"reflected\") }\n",
        }
        for name, text in files.items():
            path = self.src / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8")

    def tearDown(self):
        self.temp.cleanup()

    def generate(self, *extra):
        return quiet(owner.main, ["--src", str(self.src), "--keep", str(self.keep), "--tree", "test"] + list(extra))

    def sections(self, out):
        moved, stay, section = [], {}, None
        for line in out.splitlines():
            if line.startswith("["):
                section = line.split("]")[0][1:]
            elif section == "move" and " -> " in line:
                moved.append(tuple(part.split("/app/src/")[-1] if "/app/src/" in part else part.replace("app/src/", "", 1)
                                   for part in line.split(" -> ")))
            elif section == "stay" and "  # " in line:
                key, reason = line.split("  # ", 1)
                stay[key] = reason
        return moved, stay

    def test_move_and_stay(self):
        status, out = self.generate()
        self.assertEqual(status, 0, out)
        moved, stay = self.sections(out)
        self.assertEqual(sorted(moved), sorted([
            ("debug/res/raw/debug_key.der", "appDebug/res/raw/debug_key.der"),
            ("main/res/drawable-night/host_badge.xml", "app/res/drawable-night/host_badge.xml"),
            ("main/res/drawable/app_only_icon.xml", "app/res/drawable/app_only_icon.xml"),
            ("main/res/drawable/comment_code.xml", "app/res/drawable/comment_code.xml"),
            ("main/res/drawable/host_badge.xml", "app/res/drawable/host_badge.xml"),
            ("main/res/layout/row_host.xml", "app/res/layout/row_host.xml"),
            ("main/res/layout/screen_host.xml", "app/res/layout/screen_host.xml"),
            ("main/res/menu/menu_host.xml", "app/res/menu/menu_host.xml"),
            ("main/res/xml/host_prefs.xml", "app/res/xml/host_prefs.xml"),
        ]))
        self.assertIn("[move] 8 resources, 9 files", out)
        self.assertTrue(stay["drawable/ic_star_black_48dp"].startswith("keep list drawable/*_black_*dp"), stay)
        self.assertEqual(stay["drawable/tools_only"], "unreferenced")
        self.assertIn("(ViewBinding)", stay["layout/shared_screen"])
        self.assertTrue(stay["drawable/shared_bg"].startswith("needed by layout/shared_screen"), stay)
        self.assertTrue(stay["drawable/needed_by_value"].startswith("needed by values/styles"), stay)
        self.assertTrue(stay["menu/menu_shared_test"].endswith("(shared tests only)"), stay)
        self.assertIn("(reflection)", stay["drawable/reflected"])
        self.assertIn("(assets)", stay["raw/sample_clip"])
        self.assertTrue(stay["layout/id_holder"].startswith("declares @+id/shared_id"), stay)

    def test_check_apply_and_gate(self):
        listed = self.root / "res.txt"
        status, out = self.generate("--out", str(listed))
        self.assertEqual(status, 0, out)
        self.assertEqual(self.generate("--check", str(listed))[0], 0)
        status, out = self.generate("--gate")
        self.assertEqual(status, 1, out)
        self.assertIn("resource only the app flavor needs in the shared source sets: layout/screen_host", out)
        git = ["git", "-C", str(self.root), "-c", "user.name=t", "-c", "user.email=t@t", "-c", "core.autocrlf=false"]
        subprocess.run(git[:3] + ["init", "-q"], check=True)
        subprocess.run(git + ["add", "-A"], check=True)
        subprocess.run(git + ["commit", "-q", "-m", "tree"], check=True)
        status, out = self.generate("--apply")
        self.assertEqual(status, 0, out)
        self.assertIn("moved 9 files of 8 resources", out)
        self.assertTrue((self.src / "app/res/drawable-night/host_badge.xml").exists())
        self.assertFalse((self.src / "main/res/layout/screen_host.xml").exists())
        staged = subprocess.run(git + ["diff", "--cached", "--name-status", "-M"], capture_output=True, text=True, check=True).stdout
        self.assertEqual(sum(1 for line in staged.splitlines() if line.startswith("R100")), 9, staged)
        # Rerunnable: nothing left to move; the old list no longer matches.
        # zh-CN: 可重跑: 没有可搬的了; 旧清单不再一致.
        status, out = self.generate("--apply")
        self.assertIn("moved 0 files of 0 resources", out)
        self.assertEqual(self.generate("--check", str(listed))[0], 1)
        status, out = self.generate("--gate")
        self.assertEqual(status, 0, out)
        self.assertIn("gate: 0 references to app-only resources from the shared side, 0 movable candidates", out)
        # Shared code naming a resource that only the app flavor declares now: the inrt flavor would not compile.
        # zh-CN: 共用代码用到现在只在 app 风味声明的资源: inrt 风味编译不过.
        shared = self.src / "main/java/org/autojs/autojs/core/Shared.kt"
        shared.write_text(shared.read_text(encoding="utf-8").replace("R.id.shared_id", "R.drawable.host_badge"), encoding="utf-8")
        status, out = self.generate("--gate")
        self.assertEqual(status, 1, out)
        self.assertIn("app-only resource named by the shared side: drawable/host_badge in ", out)

    def test_overrides(self):
        library = self.root / "library" / "res"
        (library / "drawable").mkdir(parents=True)
        (library / "drawable" / "host_badge.png").write_bytes(b"png")
        (library / "layout").mkdir()
        (library / "layout" / "library_only.xml").write_text("<View />", encoding="utf-8")
        merger = self.root / "merger.xml"
        merger.write_text(
            "<merger version=\"3\"><dataSet config=\"lib:widgets:1.0\" from-dependency=\"true\"><source path=\"%s\">"
            "</source></dataSet><dataSet config=\"main$Generated\"><source path=\"%s\"/></dataSet></merger>\n"
            % (library, self.src / "main" / "res"), encoding="utf-8")
        status, out = self.generate("--overrides", str(merger))
        self.assertEqual(status, 0, out)
        self.assertEqual(out.strip().splitlines(), ["drawable/host_badge  # overrides lib:widgets:1.0"])

    def test_strip_code_keeps_string_templates(self):
        source = (
            'val a = "x ${getString(R.string.a, "q")} $b" // R.string.c\n'
            '/* R.string.d */ val e = """raw ${R.string.f} """ + \'"\' + R.string.g + "esc \\" R.string.h" + R.string.i\n'
            'val m = "${list.map { R.string.j }}"\n'
        )
        code = owner.strip_code(source)
        self.assertEqual([match.group(2) for match in owner.CODE_REF.finditer(code)], ["a", "f", "g", "i", "j"])
        self.assertIn(" b ", code)


class StringOwnerTest(unittest.TestCase):

    HEAD = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n"
    PLURALS = ("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n\n"
               "    <plurals name=\"host_count\">\n        <item quantity=\"one\">%d host</item>\n"
               "        <item quantity=\"other\">%d hosts</item>\n    </plurals>\n\n"
               "    <plurals name=\"shared_count\">\n        <item quantity=\"other\">%d</item>\n    </plurals>\n\n</resources>\n")

    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.src = self.root / "app" / "src"
        self.keep = self.root / "keep.txt"
        self.keep.write_text("string/key_*  # setting keys\nstring/text_doc  # documentation\n", encoding="utf-8")
        pkg = "java/org/autojs/autojs/"
        files = {
            # Moves: named by the app flavor only, directly or through another string (an alias, a string array); the
            # comment line right above an element goes with it. Stays: the keep list, shared code, a sample, a use by name,
            # a shared layout, a shared test, what a staying string names, nothing at all.
            # zh-CN: 搬迁: 只有 app 风味直接或经其他字符串 (别名, 字符串数组) 用到; 紧贴元素的注释行随元素走. 留下: 保留清单, 共用代码,
            # 示例, 按名字取, 共用布局, 共用测试, 留下的字符串用到的, 什么都没用到的.
            "main/res/values/strings.xml": self.HEAD +
                "    <string name=\"key_host_setting\">host_setting</string>\n"
                "    <string name=\"text_by_name\">By name</string>\n"
                "    <string name=\"text_doc\">Documented</string>\n"
                "    <string name=\"text_entry_a\">Entry A</string>\n"
                "    <!-- The title of the host page. -->\n"
                "    <string name=\"text_host\">Host</string>\n"
                "    <string name=\"text_host_alias\">@string/text_nested</string>\n"
                "    <string name=\"text_needed\">Needed</string>\n"
                "    <string name=\"text_nested\">Nested</string>\n"
                "    <string name=\"text_sample\">Sample</string>\n"
                "    <string name=\"text_shared\">Shared</string>\n"
                "    <string name=\"text_shared_alias\">@string/text_shared_target</string>\n"
                "    <string name=\"text_shared_target\">Target</string>\n"
                "    <string name=\"text_stand_in\">Stand-in</string>\n"
                "    <string name=\"text_test_only\">Test only</string>\n"
                "    <string name=\"text_unused\">Unused</string>\n"
                "</resources>\n",
            "main/res/values-zh/strings.xml": self.HEAD +
                "    <string name=\"text_host\">Host zh</string>\n"
                "    <string name=\"text_nested\">Nested zh</string>\n"
                "    <string name=\"text_shared\">Shared zh</string>\n"
                "    <string name=\"text_unused\">Unused zh</string>\n"
                "</resources>\n",
            "main/res/values/plurals.xml": self.PLURALS,
            "main/res/values/arrays.xml": self.HEAD +
                "    <string-array name=\"app_entries\">\n        <item>@string/text_entry_a</item>\n    </string-array>\n"
                "</resources>\n",
            "main/res/layout/shared.xml": "<TextView android:text=\"@string/text_needed\" />\n",
            "main/assets/sample/strings.js": "toast(context.getString(R.strings.text_sample));\n",
            "debug/res/values/strings_debug.xml": self.HEAD + "    <string name=\"debug_label\">Debug</string>\n</resources>\n",
            "app/res/values/strings.xml": self.HEAD +
                "    <string name=\"text_aaa\">A</string>\n    <string name=\"text_zzz\">Z</string>\n</resources>\n",
            "app/" + pkg + "ui/HostActivity.kt":
                "package org.autojs.autojs.ui\n\nimport org.autojs.autojs6.R\n\nclass HostActivity {\n"
                "    val ids = listOf(R.string.text_host, R.string.text_host_alias, R.string.key_host_setting, R.string.text_doc,\n"
                "        R.string.text_needed, R.string.text_stand_in, R.plurals.host_count, R.array.app_entries, R.string.text_aaa)\n"
                "    fun byName(r: android.content.res.Resources) = r.getIdentifier(\"text_by_name\", \"string\", \"org.autojs.autojs6\")\n}\n",
            "appDebug/" + pkg + "ui/DebugLabel.kt": "package org.autojs.autojs.ui\n\nval label = org.autojs.autojs6.R.string.debug_label\n",
            "main/" + pkg + "core/Shared.kt":
                "package org.autojs.autojs.core\n\nimport org.autojs.autojs6.R\n\n// R.string.text_unused\n"
                "val ids = listOf(R.string.text_shared, R.string.text_shared_alias, R.plurals.shared_count, R.layout.shared)\n",
            "test/" + pkg + "core/StringsTest.kt":
                "package org.autojs.autojs.core\n\nclass StringsTest {\n    val t = R.string.text_test_only\n"
                "    val s = value(\"string\", \"text_stand_in\")\n}\n",
        }
        for name, text in files.items():
            path = self.src / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(text.encode("utf-8"))

    def tearDown(self):
        self.temp.cleanup()

    def generate(self, *extra):
        return quiet(strings.main, ["--src", str(self.src), "--keep", str(self.keep), "--tree", "test"] + list(extra))

    def sections(self, out):
        moved, stay, section = {}, {}, None
        for line in out.splitlines():
            if line.startswith("["):
                section = line.split("]")[0][1:]
            elif section == "move" and line.strip():
                key, files, count = line.split("  ")
                moved[key] = (files, int(count))
            elif section == "stay" and "  # " in line:
                key, reason = line.split("  # ", 1)
                stay[key] = reason
        return moved, stay

    def names(self, name):
        return [e.name for e in strings.parse_elements((self.src / name).read_text(encoding="utf-8"))]

    def test_move_and_stay(self):
        status, out = self.generate()
        self.assertEqual(status, 0, out)
        moved, stay = self.sections(out)
        self.assertEqual(moved, {
            "array/app_entries": ("main/res/values*/arrays.xml", 1),
            "plurals/host_count": ("main/res/values*/plurals.xml", 1),
            "string/debug_label": ("debug/res/values*/strings_debug.xml", 1),
            "string/text_entry_a": ("main/res/values*/strings.xml", 1),
            "string/text_host": ("main/res/values*/strings.xml", 2),
            "string/text_host_alias": ("main/res/values*/strings.xml", 1),
            "string/text_nested": ("main/res/values*/strings.xml", 2),
        })
        self.assertIn("[move] 7 resources, 9 elements", out)
        self.assertIn("string: 16 / 5 / 7", out)
        self.assertTrue(stay["string/key_host_setting"].startswith("keep list string/key_*"), stay)
        self.assertTrue(stay["string/text_doc"].startswith("keep list string/text_doc"), stay)
        self.assertTrue(stay["string/text_shared"].startswith("named by app/src/main/"), stay)
        self.assertIn("(assets)", stay["string/text_sample"])
        self.assertIn("(getIdentifier)", stay["string/text_by_name"])
        self.assertIn("(by name)", stay["string/text_stand_in"])
        self.assertTrue(stay["string/text_needed"].startswith("needed by layout/shared"), stay)
        self.assertTrue(stay["string/text_test_only"].endswith("(shared tests only)"), stay)
        self.assertTrue(stay["string/text_shared_target"].startswith("needed by string/text_shared_alias"), stay)
        self.assertEqual(stay["string/text_unused"], "unreferenced")
        self.assertEqual(stay["plurals/shared_count"][:8], "named by")

    def test_check_apply_and_staging(self):
        listed = self.root / "strings.txt"
        self.assertEqual(self.generate("--out", str(listed))[0], 0)
        self.assertEqual(self.generate("--check", str(listed))[0], 0)
        status, out = self.generate("--check")
        self.assertEqual(status, 1, out)
        self.assertIn("string resource only the app flavor needs in the shared source sets: string/text_host", out)
        git = ["git", "-C", str(self.root), "-c", "user.name=t", "-c", "user.email=t@t"]
        subprocess.run(git[:3] + ["init", "-q"], check=True)
        subprocess.run(git[:3] + ["config", "core.autocrlf", "true"], check=True)
        subprocess.run(git + ["add", "-A"], check=True)
        subprocess.run(git + ["commit", "-q", "-m", "tree"], check=True)
        # Working copies with CRLF line endings (core.autocrlf, blobs with LF) and an uncommitted edit of another session
        # in a file that the move rewrites: the line endings of each file stay, the edit stays unstaged.
        # zh-CN: 工作区是 CRLF 换行 (core.autocrlf, blob 是 LF), 他人在被改写文件里有未提交的改动: 各文件的换行不变, 改动保持未暂存.
        for name in ("main/res/values/strings.xml", "main/res/values-zh/strings.xml"):
            path = self.src / name
            text = path.read_bytes().decode("utf-8")
            if "-zh" in name:
                text = text.replace("</resources>", "    <string name=\"text_other\">Other zh</string>\n</resources>")
            path.write_bytes(text.replace("\n", "\r\n").encode("utf-8"))
        status, out = self.generate("--apply")
        self.assertEqual(status, 0, out)
        self.assertIn("moved 9 elements of 7 resources in 5 files", out)
        for name in ("main/res/values/strings.xml", "main/res/values-zh/strings.xml", "app/res/values-zh/strings.xml"):
            raw = (self.src / name).read_bytes()
            self.assertEqual(raw.count(b"\n"), raw.count(b"\r\n"), name)
        self.assertNotIn(b"\r", (self.src / "app/res/values/strings.xml").read_bytes())
        self.assertEqual(self.names("app/res/values/strings.xml"),
                         ["text_aaa", "text_entry_a", "text_host", "text_host_alias", "text_nested", "text_zzz"])
        app_text = (self.src / "app/res/values/strings.xml").read_text(encoding="utf-8")
        self.assertIn("    <string name=\"text_entry_a\">Entry A</string>\n    <!-- The title of the host page. -->\n"
                      "    <string name=\"text_host\">Host</string>\n", app_text)
        self.assertNotIn("host page", (self.src / "main/res/values/strings.xml").read_text(encoding="utf-8"))
        self.assertEqual(self.names("app/res/values-zh/strings.xml"), ["text_host", "text_nested"])
        self.assertEqual(self.names("main/res/values-zh/strings.xml"), ["text_shared", "text_unused", "text_other"])
        self.assertEqual((self.src / "main/res/values/plurals.xml").read_text(encoding="utf-8"),
                         self.PLURALS.replace(self.PLURALS[self.PLURALS.index("    <plurals name=\"host_count\">"):
                                                           self.PLURALS.index("    <plurals name=\"shared_count\">")], ""))
        self.assertEqual((self.src / "app/res/values/plurals.xml").read_text(encoding="utf-8"),
                         self.PLURALS[:self.PLURALS.index("    <plurals name=\"shared_count\">")] + "</resources>\n")
        self.assertFalse((self.src / "main/res/values/arrays.xml").exists())
        self.assertFalse((self.src / "debug/res/values/strings_debug.xml").exists())
        self.assertTrue((self.src / "appDebug/res/values/strings_debug.xml").exists())
        staged = subprocess.run(git + ["diff", "--cached", "--name-status", "-M"], capture_output=True, text=True, check=True).stdout
        self.assertEqual(sorted(line.split("\t")[0] for line in staged.splitlines()), ["A", "A", "M", "M", "M", "M", "R100", "R100"], staged)
        unstaged = subprocess.run(git + ["diff", "-U0"], capture_output=True, text=True, check=True).stdout
        self.assertEqual([line for line in unstaged.splitlines() if line[:1] in "+-" and line[:3] not in ("+++", "---")],
                         ["+    <string name=\"text_other\">Other zh</string>"], unstaged)
        # Rerunnable: nothing left to move; the old list no longer matches.
        # zh-CN: 可重跑: 没有可搬的了; 旧清单不再一致.
        self.assertIn("moved 0 elements of 0 resources in 0 files", self.generate("--apply")[1])
        self.assertEqual(self.generate("--check", str(listed))[0], 1)
        status, out = self.generate("--check")
        self.assertEqual(status, 0, out)
        self.assertIn("check: 0 string resources to move, 0 references to app-only resources from the shared side", out)
        # Shared code naming a string that only the app flavor declares now: the inrt flavor would not compile.
        # zh-CN: 共用代码用到现在只在 app 风味声明的字符串: inrt 风味编译不过.
        shared = self.src / "main/java/org/autojs/autojs/core/Shared.kt"
        shared.write_text(shared.read_text(encoding="utf-8").replace("R.string.text_shared,", "R.string.text_host,"), encoding="utf-8")
        status, out = self.generate("--check")
        self.assertEqual(status, 1, out)
        self.assertIn("app-only resource named by the shared side: string/text_host in ", out)

    def test_overrides(self):
        library = self.root / "library" / "res" / "values"
        library.mkdir(parents=True)
        (library / "values.xml").write_text(self.HEAD + "    <string name=\"text_host\">Library</string>\n"
                                            "    <string name=\"library_only\">Library</string>\n</resources>\n", encoding="utf-8")
        merger = self.root / "merger.xml"
        merger.write_text(
            "<merger version=\"3\"><dataSet config=\"lib:widgets:1.0\" from-dependency=\"true\"><source path=\"%s\">"
            "</source></dataSet><dataSet config=\"main$Generated\"><source path=\"%s\"/></dataSet></merger>\n"
            % (library.parent, self.src / "main" / "res"), encoding="utf-8")
        status, out = self.generate("--overrides", str(merger))
        self.assertEqual(status, 0, out)
        self.assertEqual(out.strip().splitlines(), ["string/text_host  # overrides lib:widgets:1.0"])


class SharedSourceNamingTest(unittest.TestCase):
    """P7.1: shared code naming a declaration only the app flavor declares (the inrt flavor would not compile).
    zh-CN: P7.1: 共用代码用到只有 app 风味声明的类或函数 (inrt 风味编译不过)."""

    PACKAGE = "java/org/autojs/autojs/"

    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.src = self.root / "src"
        self.list = self.root / "list.txt"
        self.list.write_text("[ui]\nui.main\n", encoding="utf-8")
        self.write("app/%score/HostCore.kt", "package org.autojs.autojs.core\n\nclass HostCore\n\nfun hostHelper() = 1\n")
        self.write("app/%sFlavorRegistrations.kt", "package org.autojs.autojs\n\nobject FlavorRegistrations\n")
        self.write("inrt/%sFlavorRegistrations.kt", "package org.autojs.autojs\n\nobject FlavorRegistrations\n")
        self.write("main/%sruntime/Clean.kt", "package org.autojs.autojs.runtime\n\nimport org.autojs.autojs.FlavorRegistrations\n\n"
                                              "object Clean { val r = FlavorRegistrations }\n")

    def tearDown(self):
        self.temp.cleanup()

    def write(self, name, text):
        path = self.src / (name % self.PACKAGE)
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8")

    def gate(self):
        return quiet(moves.main, ["--list", str(self.list), "--src", str(self.src), "--tree", "test", "--gate"])

    def test_counted_references(self):
        status, out = self.gate()
        self.assertEqual(status, 0, out)
        self.assertIn("0 shared sources naming the app flavor", out)
        self.assertNotIn("how to fix", out)
        cases = {
            "main/%sruntime/ByImport.kt": "package org.autojs.autojs.runtime\n\nimport org.autojs.autojs.core.HostCore\n\n"
                                          "object ByImport { val c = HostCore() }\n",
            "debug/%sruntime/ByName.kt": "package org.autojs.autojs.runtime\n\nobject ByName { val c = org.autojs.autojs.core.HostCore() }\n",
            "main/%score/SamePackage.kt": "package org.autojs.autojs.core\n\nobject SamePackage { val v = hostHelper() }\n",
            "inrt/%score/InrtSide.java": "package org.autojs.autojs.core;\n\npublic class InrtSide { HostCore core; }\n",
        }
        for name, text in cases.items():
            self.write(name, text)
        status, out = self.gate()
        self.assertEqual(status, 1, out)
        found = {Path(line.split("  # ")[0].split(": ", 1)[1]).name: line.split("  # ")[1]
                 for line in out.splitlines() if line.startswith("shared source naming the app flavor: ")}
        self.assertEqual(found, {"ByImport.kt": "core.HostCore", "ByName.kt": "core.HostCore", "SamePackage.kt": "core.hostHelper",
                                 "InrtSide.java": "core.HostCore"})
        self.assertIn("4 shared sources naming the app flavor", out)
        self.assertIn("how to fix: Shared code", out)
        self.assertIn("FlavorRegistrations.kt", out)
        self.assertIn("zh-CN 改法: 共用代码", out)

    def test_names_resolving_elsewhere(self):
        cases = {
            # Another class of that name imported, a nested declaration of the file itself, qualified use only, a string
            # and a comment, a Java file with a Kotlin top-level function name.
            # zh-CN: import 了另一个同名类, 文件自己的嵌套声明, 只带限定的用法, 字符串与注释, Java 文件里与 Kotlin 顶层函数同名.
            "main/%score/Imported.kt": "package org.autojs.autojs.core\n\nimport android.other.HostCore\n\nobject Imported { val c = HostCore() }\n",
            "main/%score/Nested.java": "package org.autojs.autojs.core;\n\npublic class Nested {\n    interface HostCore {}\n    HostCore c;\n}\n",
            "main/%score/Qualified.kt": "package org.autojs.autojs.core\n\nobject Qualified { val c = Outer.HostCore }\n",
            "main/%score/Text.kt": "package org.autojs.autojs.core\n\n// HostCore\nobject Text { val s = \"HostCore\" }\n",
            "main/%score/JavaHelper.java": "package org.autojs.autojs.core;\n\npublic class JavaHelper { int hostHelper() { return 0; } }\n",
        }
        for name, text in cases.items():
            self.write(name, text)
        status, out = self.gate()
        self.assertEqual(status, 0, out)


class GateHintsTest(unittest.TestCase):

    def test_every_hint_is_bilingual_with_ascii_punctuation(self):
        for key, (english, chinese) in hints.HINTS.items():
            self.assertTrue(english and chinese, key)
            self.assertTrue(english.isascii(), key)
            full_width = [ch for ch in chinese if ch in "\uff0c\u3002\uff1a\uff1b\uff08\uff09\u201c\u201d\u3001\uff01\uff1f"]
            self.assertEqual(full_width, [], key)
            self.assertIn("how to fix: ", hints.text(key))
            self.assertIn("zh-CN 改法: ", hints.text(key))


def apk_table(files):
    """A resources.arsc whose package has type and key pools: [files] is [(type name, key name, res/ path)]."""
    paths = [path for _, _, path in files]
    types = sorted({kind for kind, _, _ in files})
    keys = [key for _, key, _ in files]
    pool = string_pool(paths)
    type_pool, key_pool = string_pool(types), string_pool(keys)
    chunks = b""
    for type_index, kind in enumerate(types):
        rows = [(index, files[index]) for index in range(len(files)) if files[index][0] == kind]
        offsets, entries = [], b""
        for index, _ in rows:
            offsets.append(len(entries))
            entries += struct.pack("<HHI", 8, 0, index) + struct.pack("<HBBI", 8, 0, 0x03, index)
        start = 84 + 4 * len(rows)
        config = bytearray(64)
        struct.pack_into("<I", config, 0, 64)
        chunks += struct.pack("<HHIBBHII", 0x0201, 84, start + len(entries), type_index + 1, 0, 0, len(rows), start) \
            + bytes(config) + struct.pack("<%dI" % len(rows), *offsets) + entries
    header = 288
    body = type_pool + key_pool + chunks
    package = struct.pack("<HHII", 0x0200, header, header + len(body), 0x7F) + b"\0" * 256 \
        + struct.pack("<IIIII", header, 0, header + len(type_pool), 0, 0) + body
    return struct.pack("<HHII", 0x0002, 12, 12 + len(pool) + len(package), 1) + pool + package


def signed(data: bytes) -> bytes:
    """[data] (a zip) with an APK Signing Block of 4,096 bytes before its central directory."""
    eocd = data.rfind(b"PK\x05\x06")
    central = struct.unpack_from("<I", data, eocd + 16)[0]
    pairs = b"\0" * (4096 - 8 - 8 - 16)
    size = len(pairs) + 8 + 16
    block = struct.pack("<Q", size) + pairs + struct.pack("<Q", size) + b"APK Sig Block 42"
    patched = bytearray(data[:central] + block + data[central:])
    struct.pack_into("<I", patched, eocd + len(block) + 16, central + len(block))
    return bytes(patched)


class SizeGateTest(unittest.TestCase):

    FILES = [("drawable", "icon", "res/a.png"), ("layout", "main", "res/b.xml")]

    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.budget = self.root / "budget.json"
        self.apk = self.root / "inrt-v1.0-universal.apk"

    def tearDown(self):
        self.temp.cleanup()

    def build(self, dex=b"dex" * 1000, extra=None, sign=False):
        buffer = io.BytesIO()
        with zipfile.ZipFile(buffer, "w") as archive:
            archive.writestr(zipfile.ZipInfo("resources.arsc"), apk_table(self.FILES), compress_type=zipfile.ZIP_STORED)
            archive.writestr("classes.dex", dex, compress_type=zipfile.ZIP_STORED)
            archive.writestr("res/a.png", os.urandom(3000), compress_type=zipfile.ZIP_STORED)
            archive.writestr("res/b.xml", b"<x/>" * 100, compress_type=zipfile.ZIP_DEFLATED)
            for name, data in (extra or {}).items():
                archive.writestr(name, data, compress_type=zipfile.ZIP_STORED)
        data = buffer.getvalue()
        self.apk.write_bytes(signed(data) if sign else data)
        return len(data)

    def gate(self, *extra):
        return quiet(size_gate.main, ["--apk", str(self.apk), "--budget", str(self.budget), "--no-dex"] + list(extra))

    def test_names_types_and_signing_block(self):
        unsigned = self.build(sign=True)
        self.assertEqual(size_gate.signing_block_bytes(self.apk), 4096)
        self.assertEqual(self.apk.stat().st_size, unsigned + 4096)
        self.assertEqual(size_gate.res_files(self.apk), {"res/a.png": ("drawable", "icon"), "res/b.xml": ("layout", "main")})
        measured = size_gate.measure(self.apk, None, False)
        self.assertEqual(measured["measuredBytes"], unsigned)
        self.assertEqual(set(measured["resTypes"]), {"drawable", "layout"})

    def test_update_pass_fail_and_shrink(self):
        self.build(sign=True)
        self.assertEqual(self.gate()[0], 2)  # no budget yet
        status, out = self.gate("--update", "--source", "test base")
        self.assertEqual(status, 0, out)
        document = json.loads(self.budget.read_text(encoding="utf-8"))
        self.assertEqual(document["limitBytes"], 102400)
        self.assertEqual(document["baseline"]["source"], "test base")
        # The unsigned build of CI measures like the signed local one.
        # zh-CN: CI 不签名的构建与本机签名的构建计量相同.
        self.build(sign=False)
        status, out = self.gate()
        self.assertEqual(status, 0, out)
        self.assertIn("PASS size gate", out)
        self.assertIn("+0 (+0.00%), limit +102,400", out)
        document["limitBytes"] = 1000
        self.budget.write_text(json.dumps(document), encoding="utf-8")
        self.build(extra={"res/c.png": os.urandom(5000), "assets/big.bin": os.urandom(3000)})
        status, out = self.gate()
        self.assertEqual(status, 1, out)
        self.assertIn("FAIL size gate", out)
        self.assertIn("zip groups (compressed bytes):", out)
        self.assertIn("assets/(root files)", out)
        self.assertIn("res/ files by resource type", out)
        self.assertIn("(not in the table)", out)
        self.assertIn("how to fix: The packaged app template grew", out)
        self.build(dex=b"d")
        status, out = self.gate()
        self.assertEqual(status, 0, out)
        self.assertIn("lock the gain in with --update", out)

    def test_dex_rows(self):
        before = {"org": 10000, "org.a": 6000, "org.a.b": 6000, "com": 100}
        after = {"org": 30000, "org.a": 25000, "org.a.b": 25500, "com": 100, "io": 4000, "io.new": 4000}
        rows = size_gate.specific_rows(before, after)
        self.assertEqual(rows, [("org.a.b", 19500), ("io.new", 4000)])
        # A new subtree shows as its topmost new package.
        # zh-CN: 新出现的整棵包只列最上层的新包.
        after.update({"io.new.x": 2500, "io.new.y": 1500})
        self.assertEqual(size_gate.specific_rows(before, after), [("org.a.b", 19500), ("io.new", 4000)])


class GatesRunnerTest(unittest.TestCase):

    def test_documentation_only(self):
        for path in ("docs/inrt-slim/ROADMAP.md", ".changelog/lang_en.json", ".readme/README-en.md", "AGENTS.md",
                     ".github/workflows/android.yml"):
            self.assertTrue(gates.documentation_only(path), path)
        for path in ("app/src/main/assets/doc/x.md", "app/build.gradle.kts", "tools/size/inrt-host-ui-cluster.txt",
                     "gradle/libs.versions.toml", "plugin-api/x/build.gradle.kts"):
            self.assertFalse(gates.documentation_only(path), path)

    def test_affected(self):
        if shutil.which("git") is None:
            self.skipTest("git not found")
        with tempfile.TemporaryDirectory() as name:
            root = Path(name)

            def git(*args):
                subprocess.run(["git", "-C", str(root), "-c", "user.name=t", "-c", "user.email=t@t", *args], check=True,
                               capture_output=True)

            git("init", "-q")
            (root / "README.md").write_text("a\n", encoding="utf-8")
            git("add", ".")
            git("commit", "-qm", "base")
            base = subprocess.run(["git", "-C", str(root), "rev-parse", "HEAD"], capture_output=True, text=True).stdout.strip()
            (root / "docs").mkdir()
            (root / "docs" / "note.md").write_text("b\n", encoding="utf-8")
            git("add", ".")
            git("commit", "-qm", "docs")
            self.assertEqual(quiet(gates.affected, base, root)[0], gates.NOT_AFFECTED)
            (root / "app").mkdir()
            (root / "app" / "x.kt").write_text("c\n", encoding="utf-8")  # untracked counts as well
            status, out = quiet(gates.affected, base, root)
            self.assertEqual(status, 0, out)
            self.assertIn("app/x.kt", out)
            self.assertEqual(quiet(gates.affected, "no-such-revision", root)[0], 0)


if __name__ == "__main__":
    unittest.main(verbosity=1)
