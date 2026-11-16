"""Device check of `target.launch` with engine `node` (3-Probe Debugger ROADMAP P2.6): drives
DebugNodeLaunchDeviceTest on the device and, for the `port` case, attaches a minimal CDP client from this computer
over `adb forward`, expects "Break on start" on line 0 of the launched text, sets a breakpoint on line 2, reads `b` (42)
on that frame, resumes, waits for the execution context to go away and lets the launch end. Prints one PASS / FAIL
line per case with key values only (ports, lines, timings); the script text, its output and the inspector URL are not
printed.

With `--frontend node-inspect` the `port` case attaches the stock `node inspect` client instead (Q71): it expects
"Break on start" on line 1 (node inspect counts from 1), sets a breakpoint with `sb(3)`, sends `cont`, reads `b` (42)
with `exec b` at that breakpoint, sends `cont` and leaves with `.exit`; the end is the targetExited of the launch (node
inspect prints nothing when a remote script ends). `--node` names the node command (shell words), `--wsl-distro` runs it inside a WSL
distribution through `wsl.exe --exec` (no shell there, so give absolute paths). The node version is printed.

`--program cjs|esm|ts|cts|mts` (repeatable, default `text`) runs the `port` case on a `.cjs`, `.mjs`, `.cts` or `.mts`
file, or on the `.ts` entry of a Node.js project (`ts`; a single `.ts` file is refused like in a normal run), instead of a
text. For the TypeScript ones the client reads the inline source map that `Debugger.scriptParsed` carries (Q80 B): it
expects `sources` to name the TypeScript file with its `sourcesContent`, "Break on start" to map to line 0 of that file
(the project bootstrap in front of the entry maps there too), and puts the breakpoint on the generated line that maps to
line 2 (where it reads `b`). `ts_throw` releases a TypeScript entry (project `.ts`, and `.cts` when given with `--program`)
that throws on its line 2 and expects the stack the host maps for the run to name that line; `ts_syntax` expects a project
`.ts` entry that does not compile to answer launch_failed with TypeScript error codes, and a single `.ts` file to answer
launch_failed as a normal run refuses it; `tasklist` expects the launch among the running scripts and a stop there to end
the target with an error that says cancelled (Q79 B).

Further programs (Q102 B, Q101 C, Q98 B): `js` (a single `.js` file) and `jsproj` (the `.js` entry of a Node.js project,
whose bootstrap now sits in front of line 0) expect "Break on start" on line 0 and the breakpoint on line 2 of the file
on disk; `text_mts` / `text_cts` launch a text under a TypeScript name and expect it compiled with a map whose source is
that name. Every `port` run steps once from the pause on entry and prints where the step lands; for TypeScript programs
that step must leave the source line of the pause. `ts_syntax` also expects a text named `.ts` to be refused like a
single `.ts` file. `node_child` releases a text launched with `nodeChildTargets` that starts a Rhino script through the
engines bridge and expects that child's target to name the Node.js target as its parent (Q99 B).

Texts as files (Q138 A): every text (`text`, `text_mts`, `text_cts`, and `text_node` / `text_mjs` / `text_cjs`, a text
named `.node.js`, `.mjs` or `.cjs`) runs as a file in a directory of its own in the cache of AutoJs6, which must be gone
after the launch ended. The plain texts must enter by a `file:` URL inside the remote root (the sandbox in which the
Node.js runtime plugin mirrors that directory), and the client sets its breakpoint by that URL with
`Debugger.setBreakpointByUrl` before it releases the launch, as js-debug does, instead of by script id; the TypeScript
texts enter by their compiled entry and map back through the source map as before.

Needs the debug host and its androidTest APK installed. `too_old` needs a Node.js runtime plugin without debug
launches (before 2.2.0), the other cases one with them (2.2.0 or later), the TypeScript programs, `ts_throw` and `ts_syntax` also the
TypeScript compiler plugin. Exit status: 0 = every case passed, 1 = otherwise.

zh-CN: 引擎为 `node` 的 `target.launch` 设备检查 (3-Probe Debugger ROADMAP P2.6): 在设备上运行 DebugNodeLaunchDeviceTest;
`port` 用例还会从本机经 `adb forward` 附加一个最小 CDP 客户端, 期望在启动文本第 0 行 "Break on start", 在第 2 行设断点并在
该帧上读取 `b` (42), 继续运行, 等执行上下文销毁后让启动结束. 每个用例一行 PASS / FAIL, 只含关键数值 (端口, 行号, 耗时),
不打印脚本文本, 脚本输出与 Inspector 地址.
加 `--frontend node-inspect` 时 `port` 用例改用 node 自带的 `node inspect` 客户端附加 (Q71): 期望在第 1 行 (node inspect 从 1 计数)
"Break on start", 用 `sb(3)` 设断点并发送 `cont`, 停在该断点时用 `exec b` 读取 `b` (42), 再 `cont` 后以 `.exit` 离开; 结束以该启动的
targetExited 为准 (远程脚本结束时 node inspect 不打印任何内容). `--node` 指定 node 命令 (按 shell
分词), `--wsl-distro` 经 `wsl.exe --exec` 在 WSL 发行版里运行它 (那里不经过 shell, 要写绝对路径). 结果里打印 node 版本.
`--program cjs|esm|ts|cts|mts` (可重复, 默认 `text`) 让 `port` 用例改用 `.cjs`, `.mjs`, `.cts` 或 `.mts` 文件, 或 Node.js 项目的
`.ts` 入口 (`ts`; 单个 `.ts` 文件与普通运行一样被拒绝), 而非文本. TypeScript 程序时客户端读取 `Debugger.scriptParsed` 携带的内联源映射
(Q80 B): 期望 `sources` 指向该 TypeScript 文件并带 `sourcesContent`, "Break on start" 换算到该文件第 0 行 (入口前面的项目引导代码也映射到
这里), 并把断点设在换算到第 2 行的生成行上 (在那里读取 `b`). `ts_throw` 放行一个在第 2 行抛出的 TypeScript 入口 (项目 `.ts`, 用 `--program`
给出时还有 `.cts`), 期望宿主为该次运行换算的堆栈指向这一行; `ts_syntax` 期望不能编译的项目 `.ts` 入口答 launch_failed 并带 TypeScript
错误码, 单个 `.ts` 文件按普通运行的拒绝答 launch_failed; `tasklist` 期望启动列在运行中脚本里, 从那里停止后目标以表示已取消的错误结束 (Q79 B).
其他程序 (Q102 B, Q101 C, Q98 B): `js` (单个 `.js` 文件) 与 `jsproj` (Node.js 项目的 `.js` 入口, 引导代码现在位于第 0 行之前)
期望 "Break on start" 在第 0 行, 断点命中磁盘文件第 2 行; `text_mts` / `text_cts` 以 TypeScript 名字启动文本, 期望它被编译,
源映射的源就是该名字. 每次 `port` 运行都从入口暂停单步一次并打印落点; TypeScript 程序这一步必须离开暂停所在的源行.
`ts_syntax` 还期望名为 `.ts` 的文本像单个 `.ts` 文件一样被拒绝. `node_child` 放行一个带 `nodeChildTargets` 启动并经 engines 桥
启动 Rhino 脚本的文本, 期望该子目标以 Node.js 目标为父 (Q99 B).
文本写成文件 (Q138 A): 每段文本 (`text`, `text_mts`, `text_cts`, 以及名为 `.node.js`, `.mjs`, `.cjs` 的文本 `text_node` / `text_mjs` /
`text_cjs`) 都以 AutoJs6 缓存中单独目录里的文件运行, 启动结束后该目录必须已删除. 普通文本的入口必须是远程根目录 (Node.js 运行时插件
镜像该目录的沙箱) 内的 `file:` URL, 断点由客户端在放行之前以 `Debugger.setBreakpointByUrl` 按该 URL 设置 (与 js-debug 相同), 不按脚本 id;
TypeScript 文本仍以编译后的入口运行, 经源映射对应回源.
需要已安装 debug 宿主与其 androidTest APK. `too_old` 需要不支持调试启动的 Node.js 运行时插件 (2.2.0 之前), 其他用例需要支持的版本
(2.2.0 及以后), TypeScript 程序, `ts_throw` 与 `ts_syntax` 还需要 TypeScript 编译插件. 退出码: 0 = 全部通过, 1 = 其他.

  py -3.12 -I tools/debug/node_debug_launch_check.py --serial <serial> --case too_old
  py -3.12 -I tools/debug/node_debug_launch_check.py --serial <serial> --case port
  py -3.12 -I tools/debug/node_debug_launch_check.py --serial <serial> --case port --program cjs --program esm --program ts --program cts --program mts --case ts_throw --case ts_syntax --case tasklist
  py -3.12 -I tools/debug/node_debug_launch_check.py --serial <serial> --case port --program js --program jsproj --program text_mts --program text_cts --case node_child
  py -3.12 -I tools/debug/node_debug_launch_check.py --serial <serial> --case port --program text --program text_node --program text_mjs --program text_cjs
  py -3.12 -I tools/debug/node_debug_launch_check.py --serial <serial> --case port --frontend node-inspect --wsl-distro Ubuntu-24.04 --node /home/<user>/.local/node-v26/bin/node
  py -3.12 -I -m unittest discover -s tools/debug -p "test_*.py"
"""
import argparse
import base64
import http.client
import json
import os
import re
import shlex
import socket
import struct
import subprocess
import sys
import threading
import time

RUNNER = "org.autojs.autojs6.test/androidx.test.runner.AndroidJUnitRunner"
TEST = "org.autojs.autojs.core.plugin.debug.DebugNodeLaunchDeviceTest"
METHODS = {
    "too_old": "anOlderPluginAnswersEngineUnavailableTooOld",
    "port": "aDebugLaunchAnnouncesItsPortAndEndsAfterTheFrontendReleasesIt",
    "ts_throw": "aThrowingTypeScriptEntryReportsItsTypeScriptLine",
    "ts_syntax": "aTypeScriptEntryThatDoesNotCompileAnswersLaunchFailed",
    "tasklist": "aStopFromTheTaskListEndsTheLaunch",
    "node_child": "aRhinoChildOfANodeLaunchNamesItAsItsParent",
}
DEFAULT_RESULTS = {"too_old": "engine_unavailable", "ts_syntax": "launch_failed", "tasklist": "stopped"}
PROGRAMS = ["text", "cjs", "esm", "ts", "cts", "mts", "js", "jsproj", "text_mts", "text_cts", "text_node", "text_mjs", "text_cjs"]
ARG_EXPECT = "autojs.debugNode.expect"
ARG_PROGRAM = "autojs.debugNode.program"
# "ts" is the entry of a Node.js project (a single .ts file is refused like in a normal run); "cts" and "mts" are single files.
# zh-CN: "ts" 是 Node.js 项目的入口 (单个 .ts 文件与普通运行一样被拒绝); "cts" 与 "mts" 是单个文件.
TS_NAMES = {"ts": "probe-node-launch.ts", "cts": "probe-node-launch.cts", "mts": "probe-node-launch.mts",
            "text_mts": "probe-node-launch.mts", "text_cts": "probe-node-launch.cts"}
TEXT_TS_PROGRAMS = {"text_mts", "text_cts"}
# Plain texts: written as a file (Q138 A), broken by URL. zh-CN: 普通文本: 写成文件 (Q138 A), 按 URL 下断点.
URL_PROGRAMS = {"text", "text_node", "text_mjs", "text_cjs"}
TEXT_PROGRAMS = URL_PROGRAMS | TEXT_TS_PROGRAMS
TEXT_DIRECTORY_PREFIX = "probe-text-"
THROW_PROGRAMS = ["ts", "cts"]
DATA_URL_PREFIX = "data:application/json;charset=utf-8;base64,"
BASE64_DIGITS = {c: i for i, c in enumerate("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/")}
EXPECTED_B = 42
LOG_LINE = 2
PORT_STATUS = re.compile(r"debugNodePort=(\d+)")
ENTRY_STATUS = re.compile(r"debugNodeEntry=scheme=(\S+) inRoot=(\S+) name=(\S*)")
ENTRY_URL_STATUS = re.compile(r"debugNodeEntryUrl=(\S+)")
TEMP_STATUS = re.compile(r"debugNodeTemp=(\S+)")
ANSWERED_STATUS = re.compile(r"debugNodeAnsweredMs=(\d+)")
RESULT_STATUS = re.compile(r"debugNodeResult=(.+)$")
STACK_STATUS = re.compile(r"debugNodeStack=(.+)$")
BREAK_ON_START = re.compile(r"Break on start in (\S+):(\d+)")
BREAK_IN = re.compile(r"\bbreak in (\S+):(\d+)")
EXEC_VALUE = re.compile(r"(?:^|debug>\s*)%d\s*$" % EXPECTED_B)
NODE_VERSION = re.compile(r"\bv(\d+\.\d+\.\d+)\b")


def adb(serial, *args, timeout=60):
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True,
                          encoding="utf-8", errors="replace", timeout=timeout)


class Lines:
    """Collects a process's output lines on a background thread."""

    def __init__(self, stream):
        self.lines = []
        self._thread = threading.Thread(target=self._read, args=(stream,), daemon=True)
        self._thread.start()

    def _read(self, stream):
        for line in stream:
            self.lines.append(line.rstrip())

    def find(self, regex):
        for line in list(self.lines):
            match = regex.search(line)
            if match:
                return match
        return None

    def wait_for(self, regex, timeout):
        deadline = time.time() + timeout
        while time.time() < deadline:
            match = self.find(regex)
            if match:
                return match
            time.sleep(0.05)
        return None


def encode_frame(payload, opcode=0x1, mask=None):
    """One masked client frame, written by the caller in a single send (Q68: Node 26.13 misreads split frames)."""
    mask = mask if mask is not None else os.urandom(4)
    header = bytearray([0x80 | opcode])
    length = len(payload)
    if length < 126:
        header.append(0x80 | length)
    elif length < 1 << 16:
        header.append(0x80 | 126)
        header += struct.pack(">H", length)
    else:
        header.append(0x80 | 127)
        header += struct.pack(">Q", length)
    masked = bytes(b ^ mask[i % 4] for i, b in enumerate(payload))
    return bytes(header) + mask + masked


def decode_frames(buffer):
    """Splits complete server frames off [buffer]: returns ([(opcode, payload)], rest)."""
    frames = []
    while len(buffer) >= 2:
        opcode = buffer[0] & 0x0F
        length = buffer[1] & 0x7F
        offset = 2
        if length == 126:
            if len(buffer) < 4:
                break
            length = struct.unpack(">H", buffer[2:4])[0]
            offset = 4
        elif length == 127:
            if len(buffer) < 10:
                break
            length = struct.unpack(">Q", buffer[2:10])[0]
            offset = 10
        if buffer[1] & 0x80:
            offset += 4  # servers do not mask; skip a mask key if one is present anyway
        if len(buffer) < offset + length:
            break
        frames.append((opcode, bytes(buffer[offset:offset + length])))
        buffer = buffer[offset + length:]
    return frames, buffer


def decode_vlq(text):
    """The signed values of one Base64 VLQ source map segment."""
    values = []
    value = shift = 0
    for char in text:
        digit = BASE64_DIGITS[char]
        value += (digit & 31) << shift
        if digit & 32:
            shift += 5
        else:
            values.append(-(value >> 1) if value & 1 else value >> 1)
            value = shift = 0
    return values


def decode_mappings(mappings):
    """Source map v3 `mappings` as one list per generated line of [generatedColumn, sourceIndex, sourceLine,
    sourceColumn] segments with absolute values; a segment without a source keeps only its column.
    zh-CN: 把源映射 v3 的 `mappings` 解成每个生成行一个列表, 元素是取绝对值的 [生成列, 源序号, 源行, 源列]; 没有源的段只留列."""
    lines = []
    source = source_line = source_column = 0
    for text in mappings.split(";"):
        column = 0
        segments = []
        for part in text.split(","):
            if not part:
                continue
            values = decode_vlq(part)
            column += values[0]
            if len(values) >= 4:
                source += values[1]
                source_line += values[2]
                source_column += values[3]
                segments.append([column, source, source_line, source_column])
            else:
                segments.append([column])
        lines.append(segments)
    return lines


def original_line(lines, line, column):
    """The source line of a generated position: the last mapped segment at or before the column, else the first
    mapped one on that line; None when the line maps nothing."""
    mapped = [segment for segment in lines[line] if len(segment) == 4] if 0 <= line < len(lines) else []
    if not mapped:
        return None
    before = [segment for segment in mapped if segment[0] <= column]
    return (before[-1] if before else mapped[0])[2]


def generated_line_for(lines, source_line):
    """The first generated line with a segment of the source line, or None."""
    for index, segments in enumerate(lines):
        if any(len(segment) == 4 and segment[2] == source_line for segment in segments):
            return index
    return None


def inspect_source_map(url):
    """(summary, decoded mappings) of the `sourceMapURL` of a script: the summary names the single source file and
    whether its content is inlined, or says why there is no inline map (the mappings are then None).
    zh-CN: 脚本 `sourceMapURL` 的 (摘要, 解码后的 mappings): 摘要写出唯一源文件名与是否内联原文, 或说明为何没有内联源映射 (此时 mappings 为 None)."""
    if not url:
        return "missing", None
    if not url.startswith(DATA_URL_PREFIX):
        return "not-inline", None
    try:
        source_map = json.loads(base64.b64decode(url[len(DATA_URL_PREFIX):]).decode("utf-8"))
        lines = decode_mappings(source_map.get("mappings", ""))
    except (ValueError, KeyError, IndexError, AttributeError):
        return "unreadable", None
    sources = source_map.get("sources") or []
    contents = source_map.get("sourcesContent") or []
    name = sources[0].rsplit("/", 1)[-1] if len(sources) == 1 else "sources=%d" % len(sources)
    bare = "yes" if len(sources) == 1 and "/" not in sources[0] else "no"
    return "%s content=%s bare=%s" % (name, "yes" if contents and contents[0] else "no", bare), lines


class CdpClient:
    """Minimal CDP frontend over a raw socket (text frames only, no fragmentation)."""

    def __init__(self, port, timeout):
        self.port = port
        self.timeout = timeout
        self.sock = None
        self.buffer = b""
        self.next_id = 0

    def connect(self):
        path = None
        deadline = time.time() + self.timeout
        while path is None and time.time() < deadline:
            try:
                conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=2)
                conn.request("GET", "/json/list")
                targets = json.loads(conn.getresponse().read().decode("utf-8"))
                conn.close()
                if targets:
                    url = targets[0]["webSocketDebuggerUrl"]
                    path = "/" + url.split("://", 1)[1].split("/", 1)[1]
            except (OSError, ValueError, KeyError, IndexError):
                time.sleep(0.1)
        if path is None:
            raise RuntimeError("no inspector target on the forwarded port")
        self.sock = socket.create_connection(("127.0.0.1", self.port), timeout=self.timeout)
        self.sock.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        key = base64.b64encode(os.urandom(16)).decode("ascii")
        request = ("GET %s HTTP/1.1\r\nHost: 127.0.0.1:%d\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                   "Sec-WebSocket-Key: %s\r\nSec-WebSocket-Version: 13\r\n\r\n") % (path, self.port, key)
        self.sock.sendall(request.encode("ascii"))
        response = b""
        while b"\r\n\r\n" not in response:
            chunk = self.sock.recv(4096)
            if not chunk:
                raise RuntimeError("the inspector closed the handshake")
            response += chunk
        head, self.buffer = response.split(b"\r\n\r\n", 1)
        if b" 101 " not in head.split(b"\r\n", 1)[0]:
            raise RuntimeError("the inspector refused the WebSocket upgrade")

    def send(self, method, params=None):
        self.next_id += 1
        message = {"id": self.next_id, "method": method}
        if params:
            message["params"] = params
        self.sock.sendall(encode_frame(json.dumps(message).encode("utf-8")))

    def messages(self):
        while True:
            frames, self.buffer = decode_frames(self.buffer)
            for opcode, payload in frames:
                if opcode == 0x8:
                    return
                if opcode == 0x1:
                    yield json.loads(payload.decode("utf-8"))
            chunk = self.sock.recv(65536)
            if not chunk:
                return
            self.buffer += chunk

    def close(self):
        if self.sock is not None:
            try:
                self.sock.sendall(encode_frame(b"", opcode=0x8))
            except OSError:
                pass
            self.sock.close()
            self.sock = None


def run_client(local_port, timeout, mode="plain", entry_url=None):
    """Attaches and releases the launch; at the first pause sets a breakpoint on the line that logs (line 2), at that
    breakpoint reads `b` on the call frame, resumes every pause and leaves when the execution context goes away. The
    plugin's console does not go through the inspector, so the value is read on the frame instead. Mode "typescript"
    maps the first pause and the breakpoint through the inline source map of the paused script (Q80 B); mode "url" sets
    the breakpoint by [entry_url] before it releases the launch, as js-debug does (Q138 A); mode "release" only resumes.
    Pauses and breakpoints are (reason, file name or hit count, generated line, source line).
    zh-CN: 附加并放行启动; 第一次暂停时在打印那一行 (第 2 行) 设断点, 停在该断点时在调用帧上读取 `b`, 每次暂停都继续, 执行上下文销毁后离开.
    插件的 console 不经过 Inspector, 所以改为在帧上读值. 模式 "typescript" 经被暂停脚本的内联源映射换算第一次暂停与断点 (Q80 B); 模式
    "url" 在放行之前按 [entry_url] 下断点, 与 js-debug 相同 (Q138 A); 模式 "release" 只继续运行. 暂停与断点记为 (原因, 文件名或命中数, 生成行, 源行)."""
    client = CdpClient(local_port, timeout)
    summary = {"pause": None, "step": None, "step2": None, "breakpoint": None, "value": "missing", "ended": False, "map": None}
    scripts = {}
    maps = {}
    mapping = None
    breakpoint_line = LOG_LINE
    evaluate_id = None
    try:
        client.connect()
        client.send("Runtime.enable")
        client.send("Debugger.enable")
        if mode == "url":
            client.send("Debugger.setBreakpointByUrl", {"lineNumber": LOG_LINE, "url": entry_url})
        client.send("Runtime.runIfWaitingForDebugger")
        for message in client.messages():
            method = message.get("method")
            params = message.get("params", {})
            if evaluate_id is not None and message.get("id") == evaluate_id:
                value = message.get("result", {}).get("result", {}).get("value")
                summary["value"] = "match" if value == EXPECTED_B else "other"
                client.send("Debugger.resume")
            elif method == "Debugger.scriptParsed":
                scripts[params.get("scriptId")] = params.get("url", "")
                if params.get("sourceMapURL"):
                    maps[params.get("scriptId")] = params["sourceMapURL"]
            elif method == "Debugger.paused":
                top = params["callFrames"][0]
                location = top["location"]
                line = location["lineNumber"]
                column = location.get("columnNumber", 0)
                if summary["pause"] is None:
                    url = scripts.get(location["scriptId"]) or top.get("url", "")
                    source_line = line
                    if mode == "typescript":
                        summary["map"], mapping = inspect_source_map(maps.get(location["scriptId"]))
                        source_line = original_line(mapping, line, column) if mapping is not None else None
                        breakpoint_line = generated_line_for(mapping, LOG_LINE) if mapping is not None else None
                    summary["pause"] = (params.get("reason"), url.rsplit("/", 1)[-1], line, source_line)
                    if mode not in ("release", "url") and breakpoint_line is not None:
                        client.send("Debugger.setBreakpoint", {"location": {"scriptId": location["scriptId"], "lineNumber": breakpoint_line}})
                    # One step from the pause on entry (Q101 C): where it lands. zh-CN: 从入口暂停单步一次 (Q101 C): 落在哪里.
                    client.send("Debugger.stepOver" if mode != "release" else "Debugger.resume")
                elif mode != "release" and summary["step"] is None:
                    source_line = original_line(mapping, line, column) if mapping is not None else line
                    summary["step"] = (params.get("reason"), line, source_line)
                    # Still on the source line of the pause (the first statement itself): one more step must leave it.
                    # zh-CN: 仍在暂停所在的源行 (即第一条语句本身): 再单步一次必须离开.
                    again = mode == "typescript" and source_line == summary["pause"][3]
                    client.send("Debugger.stepOver" if again else "Debugger.resume")
                elif mode == "typescript" and summary["step2"] is None and summary["step"][2] == summary["pause"][3]:
                    summary["step2"] = (params.get("reason"), line, original_line(mapping, line, column))
                    client.send("Debugger.resume")
                elif mode != "release" and summary["breakpoint"] is None and line == breakpoint_line:
                    source_line = original_line(mapping, line, column) if mapping is not None else line
                    summary["breakpoint"] = (params.get("reason"), len(params.get("hitBreakpoints", [])), line, source_line)
                    client.send("Debugger.evaluateOnCallFrame", {"callFrameId": top["callFrameId"], "expression": "b"})
                    evaluate_id = client.next_id
                else:
                    client.send("Debugger.resume")
            elif method == "Runtime.executionContextDestroyed":
                summary["ended"] = True
                break
    finally:
        client.close()
    return summary


def frontend_command(node, wsl_distro):
    """The command that runs node: the shell words of [node], through `wsl.exe --exec` when [wsl_distro] is given.
    zh-CN: 运行 node 的命令: [node] 按 shell 分词, 给出 [wsl_distro] 时经 `wsl.exe --exec` 运行."""
    words = shlex.split(node)
    return ["wsl.exe", "-d", wsl_distro, "--exec", *words] if wsl_distro else words


def parse_break_on_start(line):
    """(file name, line) of a "Break on start in <url>:<line>" line of node inspect, or None; the URL is not kept.
    zh-CN: node inspect 的 "Break on start in <url>:<line>" 行里的 (文件名, 行号), 不是这种行时为 None; 不保留 URL."""
    match = BREAK_ON_START.search(line)
    return (match.group(1).rsplit("/", 1)[-1], int(match.group(2))) if match else None


def run_node_inspect(command, local_port, timeout):
    """Attaches `node inspect` (Q71): at the break on start sets a breakpoint on the line that logs (`sb(3)`, node inspect
    counts from 1) and sends `cont`, at that breakpoint reads `b` with `exec b`, sends `cont` again and leaves with
    `.exit`, which releases the launch. node inspect prints nothing when a remote script ends, so the end is the
    targetExited of the launch on the device.
    zh-CN: 附加 `node inspect` (Q71): 启动时暂停后在打印那一行设断点 (`sb(3)`, node inspect 从 1 计数) 并发送 `cont`, 停在该断点时用
    `exec b` 读取 `b`, 再次 `cont` 后以 `.exit` 离开, 由此放行启动. 远程脚本结束时 node inspect 不打印任何内容, 所以结束以设备上
    该启动的 targetExited 为准."""
    summary = {"version": "?", "pause": None, "breakpoint": None, "value": "missing"}
    version = subprocess.run([*command, "--version"], capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=60)
    match = NODE_VERSION.search(version.stdout.replace("\0", ""))
    if match:
        summary["version"] = match.group(1)
    process = subprocess.Popen([*command, "inspect", "127.0.0.1:%d" % local_port], stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                               stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace")
    lines = Lines(process.stdout)

    def send(text):
        process.stdin.write(text + "\n")
        process.stdin.flush()

    try:
        match = lines.wait_for(BREAK_ON_START, timeout)
        if match:
            summary["pause"] = parse_break_on_start(match.group(0))
            send("sb(%d)" % (LOG_LINE + 1))
            send("cont")
            hit = lines.wait_for(BREAK_IN, timeout)
            if hit:
                summary["breakpoint"] = int(hit.group(2))
                send("exec b")
                summary["value"] = "match" if lines.wait_for(EXEC_VALUE, 10) else "other"
                send("cont")
                time.sleep(1.5)
        send(".exit")
        process.wait(15)
    except (OSError, subprocess.TimeoutExpired):
        pass
    finally:
        if process.poll() is None:
            process.kill()
    return summary


def start_instrument(serial, case, program=None):
    command = ["adb", "-s", serial, "shell", "am", "instrument", "-w", "-r", "-e", ARG_EXPECT, case]
    if program is not None:
        command += ["-e", ARG_PROGRAM, program]
    command += ["-e", "class", "%s#%s" % (TEST, METHODS[case]), RUNNER]
    return subprocess.Popen(command, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace")


def instrument_outcome(lines):
    if lines.find(re.compile(r"^OK \(1 test\)")):
        return True, None
    failure = lines.find(re.compile(r"(AssertionError.*|Exception.*|INSTRUMENTATION_FAILED.*)"))
    if lines.find(re.compile(r"^OK \(0 tests\)")) or lines.find(re.compile(r"AssumptionViolatedException")):
        return False, "the case was skipped (wrong -e %s?)" % ARG_EXPECT
    return False, failure.group(1)[:200] if failure else "no OK line"


def check_instrument_only(serial, case):
    """A case the device test settles by itself (too_old, ts_syntax, tasklist). zh-CN: 由设备测试独自判定的用例."""
    instrument = start_instrument(serial, case)
    lines = Lines(instrument.stdout)
    try:
        instrument.wait(180)
    except subprocess.TimeoutExpired:
        instrument.kill()
        return False, "instrumentation did not finish within 180 s"
    ok, error = instrument_outcome(lines)
    if not ok:
        return False, error
    result = lines.find(RESULT_STATUS)
    return True, result.group(1) if result else DEFAULT_RESULTS[case]


def check_too_old(serial):
    return check_instrument_only(serial, "too_old")


def forward_announced_port(serial, instrument, lines):
    """Waits for the port status of the launch and forwards it: (device port, local port), or (None, why not).
    zh-CN: 等待启动的端口状态并转发: 返回 (设备端口, 本机端口), 失败时返回 (None, 原因)."""
    match = lines.wait_for(PORT_STATUS, 75)
    if match is None:
        try:
            instrument.wait(30)
        except subprocess.TimeoutExpired:
            pass
        ok, error = instrument_outcome(lines)
        return None, "no port status: %s" % (error or "the test ended without one")
    device_port = int(match.group(1))
    forwarded = adb(serial, "forward", "tcp:0", "tcp:%d" % device_port)
    if forwarded.returncode != 0 or not forwarded.stdout.strip().isdigit():
        return None, "adb forward failed"
    return device_port, int(forwarded.stdout.strip())


def check_port(serial, frontend=None, program="text"):
    instrument = start_instrument(serial, "port", program)
    lines = Lines(instrument.stdout)
    local_port = None
    try:
        started = time.time()
        device_port, forwarded = forward_announced_port(serial, instrument, lines)
        if device_port is None:
            return False, forwarded
        local_port = forwarded
        answered = lines.find(ANSWERED_STATUS)
        attach_at = time.time()
        if frontend is not None:
            return check_node_inspect(instrument, lines, frontend, local_port, device_port, attach_at, started)
        typescript = program in TS_NAMES
        entry = lines.find(ENTRY_STATUS)
        entry_url = lines.find(ENTRY_URL_STATUS)
        if program in URL_PROGRAMS and (entry is None or entry.group(1) != "file" or entry.group(2) != "yes"):
            return False, "expected the text to run as a file: URL inside the remote root, got %s" % (entry.groups() if entry else None,)
        if program in URL_PROGRAMS and entry_url is None:
            return False, "no entry URL to break by"
        mode = "typescript" if typescript else "url" if program in URL_PROGRAMS else "plain"
        summary = run_client(local_port, 20, mode, entry_url.group(1) if entry_url else None)
        client_ms = int((time.time() - attach_at) * 1000)
        try:
            instrument.wait(150)
        except subprocess.TimeoutExpired:
            return False, "the launch did not end after the client left (pause=%s map=%s)" % (summary["pause"], summary["map"])
        ok, error = instrument_outcome(lines)
        if not ok:
            return False, "instrumentation: %s (pause=%s map=%s)" % (error, summary["pause"], summary["map"])
        pause = summary["pause"]
        where = "source line" if typescript else "line"
        if typescript and not (summary["map"] or "").startswith(TS_NAMES[program] + " content=yes"):
            return False, "expected an inline source map of %s with its content, got %s (pause=%s)" % (TS_NAMES[program], summary["map"], pause)
        if pause is None or pause[0] != "Break on start" or pause[3] != 0:
            return False, "expected Break on start on %s 0, got %s" % (where, pause)
        if program in TEXT_TS_PROGRAMS and " bare=yes" not in (summary["map"] or ""):
            return False, "expected the source of the map to be the name of the text, got %s" % summary["map"]
        step = summary["step"]
        if step is None:
            return False, "the step from the pause on entry did not pause (pause=%s)" % (pause,)
        # A project entry or an ES module pauses in front of the first statement and stops once more on it (T130, Q117).
        # zh-CN: 项目入口与 ES 模块在第一条语句之前暂停, 单步时会在该语句上再停一次 (T130, Q117).
        extra = typescript and step[2] == pause[3]
        if extra and (summary["step2"] is None or summary["step2"][2] == pause[3]):
            return False, "two steps from the pause on entry stayed on source line %d (step=%s step2=%s)" % (pause[3], step, summary["step2"])
        if not summary["ended"]:
            return False, "the execution context was not destroyed"
        hit = summary["breakpoint"]
        if hit is None or hit[1] < 1 or hit[3] != LOG_LINE:
            return False, "the breakpoint on %s %d was not hit (%s)" % (where, LOG_LINE, hit)
        if summary["value"] != "match":
            return False, "b on the call frame: %s" % summary["value"]
        temp = lines.find(TEMP_STATUS)
        if program in TEXT_PROGRAMS and (temp is None or temp.group(1) != "gone"):
            return False, "the directory of the text is not gone after the launch (%s)" % (temp.group(1) if temp else "no status")
        texts = ' entry="%s %s" by=%s temp=%s' % (entry.group(1), entry.group(3), "url" if mode == "url" else "script",
                                                   temp.group(1)) if program in TEXT_PROGRAMS else ""
        mapped = ' map="%s" source_pause=line%d source_breakpoint=line%d' % (summary["map"], pause[3], hit[3]) if typescript else ""
        return True, 'program=%s device_port=%d answered_ms=%s pause="%s %s:%d" step=line%d/source%s extra_stop=%s breakpoint=line%d%s value=match%s client_ms=%d total_ms=%d' % (
            program, device_port, answered.group(1) if answered else "?", pause[0], pause[1], pause[2], step[1], step[2],
            "yes" if extra else "no", hit[2], mapped, texts, client_ms, int((time.time() - started) * 1000))
    except (OSError, RuntimeError) as error:
        return False, "client: %s" % error
    finally:
        if instrument.poll() is None:
            instrument.kill()
        if local_port is not None:
            adb(serial, "forward", "--remove", "tcp:%d" % local_port)


def check_ts_throw(serial, program="ts"):
    """Releases a TypeScript entry that throws (a project `.ts` or a single `.cts`); the device test checks the mapped
    stack (Q80 B). zh-CN: 放行会抛出的 TypeScript 入口 (项目 `.ts` 或单个 `.cts`); 由设备测试检查换算后的堆栈 (Q80 B)."""
    instrument = start_instrument(serial, "ts_throw", program)
    lines = Lines(instrument.stdout)
    local_port = None
    try:
        started = time.time()
        device_port, forwarded = forward_announced_port(serial, instrument, lines)
        if device_port is None:
            return False, forwarded
        local_port = forwarded
        summary = run_client(local_port, 20, "release")
        try:
            instrument.wait(150)
        except subprocess.TimeoutExpired:
            return False, "the launch did not end after the client left (pause=%s)" % (summary["pause"],)
        ok, error = instrument_outcome(lines)
        stack = lines.find(STACK_STATUS)
        if not ok:
            return False, "instrumentation: %s (stack=%s)" % (error, stack.group(1) if stack else "?")
        return True, 'program=%s device_port=%d stack="%s" total_ms=%d' % (
            program, device_port, stack.group(1) if stack else "?", int((time.time() - started) * 1000))
    except (OSError, RuntimeError) as error:
        return False, "client: %s" % error
    finally:
        if instrument.poll() is None:
            instrument.kill()
        if local_port is not None:
            adb(serial, "forward", "--remove", "tcp:%d" % local_port)


def check_node_child(serial):
    """Releases a Node.js text launched with `nodeChildTargets` that starts a Rhino script through the engines bridge; the
    device test expects that child's target to name the Node.js target as its parent (Q99 B).
    zh-CN: 放行一个带 `nodeChildTargets` 启动, 并经 engines 桥启动 Rhino 脚本的 Node.js 文本; 设备测试期望该子目标以 Node.js 目标为父 (Q99 B)."""
    instrument = start_instrument(serial, "node_child")
    lines = Lines(instrument.stdout)
    local_port = None
    try:
        started = time.time()
        device_port, forwarded = forward_announced_port(serial, instrument, lines)
        if device_port is None:
            return False, forwarded
        local_port = forwarded
        run_client(local_port, 20, "release")
        try:
            instrument.wait(150)
        except subprocess.TimeoutExpired:
            return False, "the launch did not end after the client left"
        ok, error = instrument_outcome(lines)
        result = lines.find(RESULT_STATUS)
        if not ok:
            return False, "instrumentation: %s" % error
        return True, 'device_port=%d result="%s" total_ms=%d' % (device_port, result.group(1) if result else "?", int((time.time() - started) * 1000))
    except (OSError, RuntimeError) as error:
        return False, "client: %s" % error
    finally:
        if instrument.poll() is None:
            instrument.kill()
        if local_port is not None:
            adb(serial, "forward", "--remove", "tcp:%d" % local_port)


def check_node_inspect(instrument, lines, command, local_port, device_port, attach_at, started):
    summary = run_node_inspect(command, local_port, 30)
    client_ms = int((time.time() - attach_at) * 1000)
    try:
        instrument.wait(150)
    except subprocess.TimeoutExpired:
        return False, "the launch did not end after node inspect left (node=%s pause=%s)" % (summary["version"], summary["pause"])
    ok, error = instrument_outcome(lines)
    if not ok:
        return False, "instrumentation: %s (node=%s pause=%s)" % (error, summary["version"], summary["pause"])
    pause = summary["pause"]
    if pause is None or pause[1] != 1:
        return False, "expected Break on start on line 1 in node inspect (node=%s), got %s" % (summary["version"], pause)
    if summary["breakpoint"] != LOG_LINE + 1:
        return False, "the breakpoint on line %d was not hit (node=%s, got %s)" % (LOG_LINE + 1, summary["version"], summary["breakpoint"])
    if summary["value"] != "match":
        return False, "exec b: %s (node=%s)" % (summary["value"], summary["version"])
    result = lines.find(RESULT_STATUS)
    return True, "frontend=node-inspect node=%s device_port=%d pause=\"Break on start %s:%d\" breakpoint=line%d value=match %s client_ms=%d total_ms=%d" % (
        summary["version"], device_port, pause[0], pause[1], summary["breakpoint"], result.group(1) if result else "ended",
        client_ms, int((time.time() - started) * 1000))


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--serial", required=True)
    parser.add_argument("--case", action="append", choices=list(METHODS), required=True)
    parser.add_argument("--program", action="append", choices=PROGRAMS,
                        help="programs of the port case (repeatable, default text); ts_throw runs the ts and cts ones (default ts)")
    parser.add_argument("--frontend", choices=["cdp", "node-inspect"], default="cdp")
    parser.add_argument("--node", default="node", help="node command for --frontend node-inspect (shell words)")
    parser.add_argument("--wsl-distro", help="run node inside this WSL distribution")
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")
    frontend = frontend_command(args.node, args.wsl_distro) if args.frontend == "node-inspect" else None
    programs = args.program or ["text"]
    if frontend is not None and any(program in TS_NAMES for program in programs):
        parser.error("--frontend node-inspect reads no source maps; use --program text, cjs or esm")
    throw_programs = [program for program in programs if program in THROW_PROGRAMS] or ["ts"]
    all_ok = True
    for case in args.case:
        for program in {"port": programs, "ts_throw": throw_programs}.get(case, [None]):
            if case == "port":
                ok, detail = check_port(args.serial, frontend, program)
            elif case == "ts_throw":
                ok, detail = check_ts_throw(args.serial, program)
            elif case == "node_child":
                ok, detail = check_node_child(args.serial)
            else:
                ok, detail = check_instrument_only(args.serial, case)
            all_ok = all_ok and ok
            label = case if program in (None, "text") else "%s-%s" % (case, program)
            print("%s node-debug-launch-%s %s" % ("PASS" if ok else "FAIL", label, detail))
    return 0 if all_ok else 1


if __name__ == "__main__":
    sys.exit(main())
