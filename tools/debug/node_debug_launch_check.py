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

Needs the debug host and its androidTest APK installed. `too_old` needs a Node.js runtime plugin without debug
launches (before 2.2.0), `port` one with them (2.2.0 or later). Exit status: 0 = every case passed, 1 = otherwise.

zh-CN: 引擎为 `node` 的 `target.launch` 设备检查 (3-Probe Debugger ROADMAP P2.6): 在设备上运行 DebugNodeLaunchDeviceTest;
`port` 用例还会从本机经 `adb forward` 附加一个最小 CDP 客户端, 期望在启动文本第 0 行 "Break on start", 在第 2 行设断点并在
该帧上读取 `b` (42), 继续运行, 等执行上下文销毁后让启动结束. 每个用例一行 PASS / FAIL, 只含关键数值 (端口, 行号, 耗时),
不打印脚本文本, 脚本输出与 Inspector 地址.
加 `--frontend node-inspect` 时 `port` 用例改用 node 自带的 `node inspect` 客户端附加 (Q71): 期望在第 1 行 (node inspect 从 1 计数)
"Break on start", 用 `sb(3)` 设断点并发送 `cont`, 停在该断点时用 `exec b` 读取 `b` (42), 再 `cont` 后以 `.exit` 离开; 结束以该启动的
targetExited 为准 (远程脚本结束时 node inspect 不打印任何内容). `--node` 指定 node 命令 (按 shell
分词), `--wsl-distro` 经 `wsl.exe --exec` 在 WSL 发行版里运行它 (那里不经过 shell, 要写绝对路径). 结果里打印 node 版本.
需要已安装 debug 宿主与其 androidTest APK. `too_old` 需要不支持调试启动的 Node.js 运行时插件 (2.2.0 之前), `port` 需要支持的版本
(2.2.0 及以后). 退出码: 0 = 全部通过, 1 = 其他.

  py -3.12 -I tools/debug/node_debug_launch_check.py --serial <serial> --case too_old
  py -3.12 -I tools/debug/node_debug_launch_check.py --serial <serial> --case port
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
}
ARG_EXPECT = "autojs.debugNode.expect"
EXPECTED_B = 42
LOG_LINE = 2
PORT_STATUS = re.compile(r"debugNodePort=(\d+)")
ANSWERED_STATUS = re.compile(r"debugNodeAnsweredMs=(\d+)")
RESULT_STATUS = re.compile(r"debugNodeResult=(.+)$")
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


def run_client(local_port, timeout):
    """Attaches and releases the launch; at the first pause sets a breakpoint on the line that logs (line 2), at that
    breakpoint reads `b` on the call frame, resumes every pause and leaves when the execution context goes away. The
    plugin's console does not go through the inspector, so the value is read on the frame instead.
    zh-CN: 附加并放行启动; 第一次暂停时在打印那一行 (第 2 行) 设断点, 停在该断点时在调用帧上读取 `b`, 每次暂停都继续, 执行上下文销毁后离开.
    插件的 console 不经过 Inspector, 所以改为在帧上读值."""
    client = CdpClient(local_port, timeout)
    summary = {"pause": None, "breakpoint": None, "value": "missing", "ended": False}
    scripts = {}
    evaluate_id = None
    try:
        client.connect()
        client.send("Runtime.enable")
        client.send("Debugger.enable")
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
            elif method == "Debugger.paused":
                top = params["callFrames"][0]
                location = top["location"]
                if summary["pause"] is None:
                    url = scripts.get(location["scriptId"]) or top.get("url", "")
                    summary["pause"] = (params.get("reason"), url.rsplit("/", 1)[-1], location["lineNumber"])
                    client.send("Debugger.setBreakpoint", {"location": {"scriptId": location["scriptId"], "lineNumber": LOG_LINE}})
                    client.send("Debugger.resume")
                elif summary["breakpoint"] is None and location["lineNumber"] == LOG_LINE:
                    summary["breakpoint"] = (params.get("reason"), len(params.get("hitBreakpoints", [])))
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


def start_instrument(serial, case):
    return subprocess.Popen(
        ["adb", "-s", serial, "shell", "am", "instrument", "-w", "-r", "-e", ARG_EXPECT, case, "-e", "class", "%s#%s" % (TEST, METHODS[case]), RUNNER],
        stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace")


def instrument_outcome(lines):
    if lines.find(re.compile(r"^OK \(1 test\)")):
        return True, None
    failure = lines.find(re.compile(r"(AssertionError.*|Exception.*|INSTRUMENTATION_FAILED.*)"))
    if lines.find(re.compile(r"^OK \(0 tests\)")) or lines.find(re.compile(r"AssumptionViolatedException")):
        return False, "the case was skipped (wrong -e %s?)" % ARG_EXPECT
    return False, failure.group(1)[:200] if failure else "no OK line"


def check_too_old(serial):
    instrument = start_instrument(serial, "too_old")
    lines = Lines(instrument.stdout)
    try:
        instrument.wait(120)
    except subprocess.TimeoutExpired:
        instrument.kill()
        return False, "instrumentation did not finish within 120 s"
    ok, error = instrument_outcome(lines)
    if not ok:
        return False, error
    result = lines.find(RESULT_STATUS)
    return True, result.group(1) if result else "engine_unavailable"


def check_port(serial, frontend=None):
    instrument = start_instrument(serial, "port")
    lines = Lines(instrument.stdout)
    local_port = None
    try:
        started = time.time()
        match = lines.wait_for(PORT_STATUS, 75)
        if match is None:
            instrument.wait(30)
            ok, error = instrument_outcome(lines)
            return False, "no port status: %s" % (error or "the test ended without one")
        device_port = int(match.group(1))
        answered = lines.find(ANSWERED_STATUS)
        forwarded = adb(serial, "forward", "tcp:0", "tcp:%d" % device_port)
        if forwarded.returncode != 0 or not forwarded.stdout.strip().isdigit():
            return False, "adb forward failed"
        local_port = int(forwarded.stdout.strip())
        attach_at = time.time()
        if frontend is not None:
            return check_node_inspect(instrument, lines, frontend, local_port, device_port, attach_at, started)
        summary = run_client(local_port, 20)
        client_ms = int((time.time() - attach_at) * 1000)
        try:
            instrument.wait(150)
        except subprocess.TimeoutExpired:
            return False, "the launch did not end after the client left (pause=%s)" % (summary["pause"],)
        ok, error = instrument_outcome(lines)
        if not ok:
            return False, "instrumentation: %s (pause=%s)" % (error, summary["pause"])
        pause = summary["pause"]
        if pause is None or pause[0] != "Break on start" or pause[2] != 0:
            return False, "expected Break on start on line 0, got %s" % (pause,)
        if not summary["ended"]:
            return False, "the execution context was not destroyed"
        hit = summary["breakpoint"]
        if hit is None or hit[1] < 1:
            return False, "the breakpoint on line %d was not hit (%s)" % (LOG_LINE, hit)
        if summary["value"] != "match":
            return False, "b on the call frame: %s" % summary["value"]
        return True, "device_port=%d answered_ms=%s pause=\"%s %s:%d\" breakpoint=line%d value=match client_ms=%d total_ms=%d" % (
            device_port, answered.group(1) if answered else "?", pause[0], pause[1], pause[2], LOG_LINE, client_ms,
            int((time.time() - started) * 1000))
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
    parser.add_argument("--case", action="append", choices=["too_old", "port"], required=True)
    parser.add_argument("--frontend", choices=["cdp", "node-inspect"], default="cdp")
    parser.add_argument("--node", default="node", help="node command for --frontend node-inspect (shell words)")
    parser.add_argument("--wsl-distro", help="run node inside this WSL distribution")
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding="utf-8")
    frontend = frontend_command(args.node, args.wsl_distro) if args.frontend == "node-inspect" else None
    all_ok = True
    for case in args.case:
        ok, detail = check_too_old(args.serial) if case == "too_old" else check_port(args.serial, frontend)
        all_ok = all_ok and ok
        print("%s node-debug-launch-%s %s" % ("PASS" if ok else "FAIL", case, detail))
    return 0 if all_ok else 1


if __name__ == "__main__":
    sys.exit(main())
