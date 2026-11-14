"""Host-side checks for node_debug_launch_check.py (WebSocket framing and instrumentation output); no devices.

py -3.12 -I -m unittest discover -s tools/debug -p "test_*.py"
"""
import base64
import json
import re
import struct
import unittest

import node_debug_launch_check as check


def server_frame(payload, opcode=0x1):
    length = len(payload)
    if length < 126:
        header = bytes([0x80 | opcode, length])
    elif length < 1 << 16:
        header = bytes([0x80 | opcode, 126]) + struct.pack(">H", length)
    else:
        header = bytes([0x80 | opcode, 127]) + struct.pack(">Q", length)
    return header + payload


class FramingTest(unittest.TestCase):

    def unmask(self, frame):
        self.assertEqual(0x81, frame[0])
        length = frame[1] & 0x7F
        offset = 2
        if length == 126:
            length = struct.unpack(">H", frame[2:4])[0]
            offset = 4
        elif length == 127:
            length = struct.unpack(">Q", frame[2:10])[0]
            offset = 10
        self.assertTrue(frame[1] & 0x80, "client frames are masked")
        mask = frame[offset:offset + 4]
        body = frame[offset + 4:]
        self.assertEqual(length, len(body))
        return bytes(b ^ mask[i % 4] for i, b in enumerate(body))

    def test_client_frames_round_trip_at_every_length_class(self):
        for size in (0, 125, 126, 65535, 65536):
            payload = bytes(i % 251 for i in range(size))
            self.assertEqual(payload, self.unmask(check.encode_frame(payload, mask=b"\x01\x02\x03\x04")))

    def test_server_frames_are_split_and_partial_ones_kept(self):
        data = server_frame(b"{}") + server_frame(b"x" * 300) + server_frame(b"", 0x8)
        frames, rest = check.decode_frames(data[:-1])
        self.assertEqual([(0x1, b"{}"), (0x1, b"x" * 300)], frames)
        self.assertEqual(data[-2:-1], rest)
        frames, rest = check.decode_frames(rest + data[-1:])
        self.assertEqual([(0x8, b"")], frames)
        self.assertEqual(b"", rest)


class InstrumentOutputTest(unittest.TestCase):

    class FakeLines(check.Lines):
        def __init__(self, lines):
            self.lines = lines

    def test_outcomes(self):
        ok = self.FakeLines(["INSTRUMENTATION_STATUS: debugNodePort=40123", "OK (1 test)"])
        self.assertEqual((True, None), check.instrument_outcome(ok))
        self.assertEqual("40123", ok.find(check.PORT_STATUS).group(1))
        skipped = self.FakeLines(["OK (0 tests)"])
        self.assertFalse(check.instrument_outcome(skipped)[0])
        failed = self.FakeLines(["java.lang.AssertionError: launch failed: launch_failed x", "FAILURES!!!"])
        self.assertEqual((False, "AssertionError: launch failed: launch_failed x"), check.instrument_outcome(failed))
        self.assertEqual("ended exitCode=0 elapsedMs=12", self.FakeLines(["INSTRUMENTATION_STATUS: debugNodeResult=ended exitCode=0 elapsedMs=12"]).find(check.RESULT_STATUS).group(1))
        self.assertIsNone(self.FakeLines([]).find(re.compile("x")))


class NodeInspectTest(unittest.TestCase):

    def test_break_on_start_keeps_the_file_name_and_line_only(self):
        self.assertEqual(("probe-node-launch.js", 1), check.parse_break_on_start("Break on start in file:///data/user/0/x/cache/probe-node-launch.js:1"))
        self.assertEqual(("main.js", 3), check.parse_break_on_start("debug> Break on start in main.js:3"))
        self.assertIsNone(check.parse_break_on_start("connecting to 127.0.0.1:40123 ... ok"))
        self.assertEqual("3", check.BREAK_IN.search("debug> break in probe-node-launch.js:3").group(2))
        self.assertIsNone(check.BREAK_IN.search("debug> Break on start in probe-node-launch.js:1"))
        self.assertTrue(check.EXEC_VALUE.search("debug> 42"))
        self.assertIsNone(check.EXEC_VALUE.search("debug> 420"))
        self.assertEqual("26.13.1", check.NODE_VERSION.search("v26.13.1\n").group(1))

    def test_the_node_command_runs_here_or_in_a_wsl_distribution(self):
        self.assertEqual(["node"], check.frontend_command("node", None))
        node = "env LD_LIBRARY_PATH=/home/u/lib /home/u/node/bin/node"
        self.assertEqual(["wsl.exe", "-d", "Ubuntu-24.04", "--exec", "env", "LD_LIBRARY_PATH=/home/u/lib", "/home/u/node/bin/node"],
                         check.frontend_command(node, "Ubuntu-24.04"))


class SourceMapTest(unittest.TestCase):
    """The inline source map reading of the TypeScript program (Q80 B). zh-CN: TypeScript 程序的内联源映射读取 (Q80 B)."""

    def test_vlq_segments(self):
        self.assertEqual([0, 0, 0, 0], check.decode_vlq("AAAA"))
        self.assertEqual([0, 0, 1, 0], check.decode_vlq("AACA"))
        self.assertEqual([-1], check.decode_vlq("D"))
        self.assertEqual([16], check.decode_vlq("gB"))

    def test_mappings_are_absolute_per_generated_line(self):
        # The source column carries over from line to line; only the generated column starts again.
        # zh-CN: 源列跨行累计, 只有生成列每行从头算.
        self.assertEqual([[], [], [[0, 0, 0, 0], [4, 0, 0, 4]], [[0, 0, 1, 4]]], check.decode_mappings(";;AAAA,IAAI;AACA"))

    def test_lines_map_both_ways(self):
        lines = check.decode_mappings(";;AAAA,IAAI;AACA")
        self.assertEqual(0, check.original_line(lines, 2, 0))
        self.assertEqual(0, check.original_line(lines, 2, 9))
        self.assertEqual(1, check.original_line(lines, 3, 0))
        self.assertIsNone(check.original_line(lines, 0, 0))
        self.assertIsNone(check.original_line(lines, 9, 0))
        self.assertEqual(3, check.generated_line_for(lines, 1))
        self.assertIsNone(check.generated_line_for(lines, 7))

    def test_inline_maps_are_summarised(self):
        source_map = {"version": 3, "sources": ["probe-node-launch.ts"], "sourcesContent": ["const a = 1;"], "mappings": ";;AAAA"}
        url = check.DATA_URL_PREFIX + base64.b64encode(json.dumps(source_map).encode("utf-8")).decode("ascii")
        summary, lines = check.inspect_source_map(url)
        self.assertEqual("probe-node-launch.ts content=yes bare=yes", summary)
        self.assertEqual([[], [], [[0, 0, 0, 0]]], lines)
        del source_map["sourcesContent"]
        url = check.DATA_URL_PREFIX + base64.b64encode(json.dumps(source_map).encode("utf-8")).decode("ascii")
        self.assertEqual("probe-node-launch.ts content=no bare=yes", check.inspect_source_map(url)[0])
        source_map["sources"] = ["../src/probe-node-launch.ts"]
        url = check.DATA_URL_PREFIX + base64.b64encode(json.dumps(source_map).encode("utf-8")).decode("ascii")
        self.assertEqual("probe-node-launch.ts content=no bare=no", check.inspect_source_map(url)[0])
        self.assertEqual(("missing", None), check.inspect_source_map(None))
        self.assertEqual(("missing", None), check.inspect_source_map(""))
        self.assertEqual(("not-inline", None), check.inspect_source_map("main.js.map"))
        self.assertEqual(("unreadable", None), check.inspect_source_map(check.DATA_URL_PREFIX + "%%%"))


if __name__ == "__main__":
    unittest.main()
