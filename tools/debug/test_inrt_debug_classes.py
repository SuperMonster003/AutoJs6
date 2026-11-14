"""Host-side checks for inrt_debug_classes.py on synthetic dex files; no SDK tools or devices.

py -3.12 -I -m unittest discover -s tools/debug -p "test_*.py"
"""
import io
import struct
import tempfile
import unittest
import zipfile
from pathlib import Path

import inrt_debug_classes

HEADER_SIZE = 0x70


def uleb128(value):
    out = bytearray()
    while True:
        byte = value & 0x7F
        value >>= 7
        if value:
            out.append(byte | 0x80)
        else:
            out.append(byte)
            return bytes(out)


def make_dex(descriptors):
    """A dex with only the header, string ids, type ids and class defs filled. zh-CN: 只填了头, 字符串表, 类型表与类定义的 dex."""
    count = len(descriptors)
    string_ids_off = HEADER_SIZE
    type_ids_off = string_ids_off + 4 * count
    class_defs_off = type_ids_off + 4 * count
    data_off = class_defs_off + 32 * count
    data = bytearray()
    string_offsets = []
    for descriptor in descriptors:
        string_offsets.append(data_off + len(data))
        raw = descriptor.encode("utf-8")
        data += uleb128(len(descriptor)) + raw + bytes([0])
    body = bytearray(HEADER_SIZE)
    body[0:8] = b"dex" + bytes([0x0A]) + b"035" + bytes([0])
    struct.pack_into("<II", body, 0x38, count, string_ids_off)
    struct.pack_into("<II", body, 0x40, count, type_ids_off)
    struct.pack_into("<II", body, 0x60, count, class_defs_off)
    for offset in string_offsets:
        body += struct.pack("<I", offset)
    for index in range(count):
        body += struct.pack("<I", index)
    for index in range(count):
        body += struct.pack("<I", index) + bytes(28)
    body += data
    struct.pack_into("<I", body, 0x20, len(body))
    return bytes(body)


def make_apk(directory, name, dex_files):
    path = Path(directory) / name
    with zipfile.ZipFile(path, "w") as archive:
        for entry, descriptors in dex_files.items():
            archive.writestr(entry, make_dex(descriptors))
        archive.writestr("AndroidManifest.xml", b"")
        archive.writestr("assets/classes.dex.txt", b"not a dex")
    return path


PROXY = "Lorg/autojs/autojs/core/plugin/debug/DebugAdapterProxy;"
PROXY_INNER = "Lorg/autojs/autojs/core/plugin/debug/session/Broker$Session;"
LOOKALIKE = "Lorg/autojs/autojs/core/plugin/debugger/Other;"
CORE = "Lorg/autojs/autojs/core/debug/DebugCore;"
MCP = "Lorg/autojs/autojs/core/plugin/mcp/McpServer;"


class DexTest(unittest.TestCase):
    def test_class_names_from_class_defs(self):
        names = inrt_debug_classes.dex_class_names(make_dex([CORE, PROXY_INNER]))
        self.assertEqual(names, ["org.autojs.autojs.core.debug.DebugCore",
                                 "org.autojs.autojs.core.plugin.debug.session.Broker$Session"])

    def test_long_names_use_multi_byte_lengths(self):
        long_name = "Lorg/autojs/" + "a" * 200 + "/C;"
        self.assertEqual(inrt_debug_classes.dex_class_names(make_dex([long_name])), ["org.autojs." + "a" * 200 + ".C"])

    def test_not_a_dex(self):
        with self.assertRaises(ValueError):
            inrt_debug_classes.dex_class_names(bytes(HEADER_SIZE))

    def test_prefix_is_a_package_not_a_string_prefix(self):
        prefixes = inrt_debug_classes.DEFAULT_PREFIXES
        self.assertTrue(inrt_debug_classes.in_packages("org.autojs.autojs.core.plugin.debug.A", prefixes))
        self.assertTrue(inrt_debug_classes.in_packages("org.autojs.autojs.core.plugin.debug.x.B$C", prefixes))
        self.assertFalse(inrt_debug_classes.in_packages("org.autojs.autojs.core.plugin.debugger.A", prefixes))
        self.assertFalse(inrt_debug_classes.in_packages("org.autojs.autojs.core.debug.DebugCore", prefixes))


class CheckTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)

    def run_main(self, *argv):
        out = io.StringIO()
        import contextlib
        with contextlib.redirect_stdout(out):
            code = inrt_debug_classes.main(list(argv))
        return code, out.getvalue()

    def test_clean_inrt_passes_across_dex_files(self):
        apk = make_apk(self.directory.name, "inrt.apk", {"classes.dex": [CORE, LOOKALIKE], "classes2.dex": [MCP]})
        code, out = self.run_main(str(apk))
        self.assertEqual(code, 0)
        self.assertIn("PASS inrt.apk: 2 dex, 3 classes, 0 under", out)

    def test_proxy_in_a_secondary_dex_fails(self):
        apk = make_apk(self.directory.name, "inrt.apk", {"classes.dex": [CORE], "classes3.dex": [PROXY, PROXY_INNER]})
        code, out = self.run_main(str(apk))
        self.assertEqual(code, 1)
        self.assertIn("FAIL inrt.apk", out)
        self.assertIn("org.autojs.autojs.core.plugin.debug.DebugAdapterProxy", out)

    def test_expect_present_for_the_host_apk(self):
        host = make_apk(self.directory.name, "app.apk", {"classes.dex": [CORE, PROXY]})
        self.assertEqual(self.run_main("--expect", "present", str(host))[0], 0)
        inrt = make_apk(self.directory.name, "inrt.apk", {"classes.dex": [CORE]})
        self.assertEqual(self.run_main("--expect", "present", str(inrt))[0], 1)

    def test_custom_prefix(self):
        apk = make_apk(self.directory.name, "inrt.apk", {"classes.dex": [MCP]})
        self.assertEqual(self.run_main("--prefix", "org.autojs.autojs.core.plugin.mcp", str(apk))[0], 1)

    def test_missing_apk_or_no_dex(self):
        self.assertEqual(self.run_main(str(Path(self.directory.name) / "none.apk"))[0], 2)
        apk = make_apk(self.directory.name, "empty.apk", {})
        code, out = self.run_main(str(apk))
        self.assertEqual(code, 2)
        self.assertIn("no dex", out)


if __name__ == "__main__":
    unittest.main()
