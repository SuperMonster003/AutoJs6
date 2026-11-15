"""Browses `_autojs6._tcp.local` from this computer with plain sockets (no third-party package), the way the VSCode
extension finds devices for "Client mode | LAN" (protocol.md section 10), for the checks of issue #600.

Usage:
  py -3.12 -I tools/issue600/mdns_browse.py [--timeout 3] [--expect-ip 192.168.3.100] [--port 7347] [--interface 192.168.3.222]

For every local IPv4 interface (or the given ones) it sends a PTR query to 224.0.0.251:5353 from an ephemeral port
(legacy unicast: responders answer that port directly), also listens on 5353 for multicast answers, follows up with
SRV / TXT / A queries for each instance found and prints one line per instance: name, target host, port, IPv4
addresses and the TXT keys v (app version) and p (protocol version). The device id (TXT `id`) is never printed.
With --expect-ip the exit code is 0 only when an instance with that address and --port answered.
zh-CN: 用标准库套接字在本机浏览 `_autojs6._tcp.local` (与 VSCode 扩展 "客户端模式 | 局域网" 的发现方式相同), 供 issue #600 的检查使用.
对每个本机 IPv4 网卡发送 PTR 查询 (临时端口, 应答方按 legacy unicast 直接回复), 同时在 5353 端口收组播应答, 再对每个实例补查
SRV / TXT / A, 每个实例打印一行; 不打印 TXT 中的设备 ID. 带 --expect-ip 时, 只有该地址与端口的实例应答了才以 0 退出.
"""
import argparse
import ipaddress
import random
import select
import socket
import struct
import sys
import time

GROUP = '224.0.0.251'
PORT = 5353
SERVICE = '_autojs6._tcp.local'
T_A, T_PTR, T_TXT, T_SRV = 1, 12, 16, 33


def encode_name(name):
    out = b''
    for label in name.rstrip('.').split('.'):
        raw = label.encode('utf-8')
        out += bytes([len(raw)]) + raw
    return out + b'\x00'


def query(questions, query_id=None):
    qid = random.randint(1, 0xffff) if query_id is None else query_id
    header = struct.pack('>HHHHHH', qid, 0, len(questions), 0, 0, 0)
    body = b''.join(encode_name(name) + struct.pack('>HH', qtype, 1) for name, qtype in questions)
    return header + body


def read_name(data, offset):
    labels = []
    jumped = False
    end = offset
    seen = 0
    while True:
        if offset >= len(data) or seen > 128:
            raise ValueError('bad name')
        seen += 1
        length = data[offset]
        if length & 0xc0 == 0xc0:
            pointer = ((length & 0x3f) << 8) | data[offset + 1]
            if not jumped:
                end = offset + 2
            jumped = True
            offset = pointer
            continue
        if length == 0:
            if not jumped:
                end = offset + 1
            break
        labels.append(data[offset + 1:offset + 1 + length].decode('utf-8', 'replace'))
        offset += 1 + length
    return '.'.join(labels), end


def parse(data):
    """Returns the resource records of a DNS message as (name, type, rdata-dict)."""
    if len(data) < 12:
        return []
    _, flags, qd, an, ns, ar = struct.unpack('>HHHHHH', data[:12])
    if not flags & 0x8000:
        return []  # A query, not a response. zh-CN: 是查询而非应答.
    offset = 12
    for _ in range(qd):
        _, offset = read_name(data, offset)
        offset += 4
    records = []
    for _ in range(an + ns + ar):
        name, offset = read_name(data, offset)
        rtype, _, _, length = struct.unpack('>HHIH', data[offset:offset + 10])
        offset += 10
        rdata = data[offset:offset + length]
        start = offset
        offset += length
        if rtype == T_PTR:
            records.append((name, rtype, {'target': read_name(data, start)[0]}))
        elif rtype == T_SRV:
            _, _, port = struct.unpack('>HHH', rdata[:6])
            records.append((name, rtype, {'port': port, 'host': read_name(data, start + 6)[0]}))
        elif rtype == T_TXT:
            entries, i = {}, 0
            while i < len(rdata):
                size = rdata[i]
                item = rdata[i + 1:i + 1 + size].decode('utf-8', 'replace')
                i += 1 + size
                key, _, value = item.partition('=')
                entries[key] = value
            records.append((name, rtype, {'txt': entries}))
        elif rtype == T_A and length == 4:
            records.append((name, rtype, {'address': socket.inet_ntoa(rdata)}))
    return records


def local_ipv4_addresses():
    addresses = set()
    for info in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET):
        addresses.add(info[4][0])
    usable = []
    for address in sorted(addresses):
        ip = ipaddress.ip_address(address)
        if ip.is_loopback or ip.is_link_local:
            continue
        usable.append(address)
    return usable


def open_sockets(interfaces):
    sockets = []
    for address in interfaces:
        try:
            s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM, socket.IPPROTO_UDP)
            s.bind((address, 0))
            s.setsockopt(socket.IPPROTO_IP, socket.IP_MULTICAST_IF, socket.inet_aton(address))
            s.setsockopt(socket.IPPROTO_IP, socket.IP_MULTICAST_TTL, 255)
            sockets.append(s)
        except OSError:
            continue
    try:
        listener = socket.socket(socket.AF_INET, socket.SOCK_DGRAM, socket.IPPROTO_UDP)
        listener.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        listener.bind(('', PORT))
        for address in interfaces:
            try:
                listener.setsockopt(socket.IPPROTO_IP, socket.IP_ADD_MEMBERSHIP,
                                    socket.inet_aton(GROUP) + socket.inet_aton(address))
            except OSError:
                pass
        sockets.append(listener)
    except OSError:
        pass
    return sockets


def browse(timeout=3.0, interfaces=None, service=SERVICE):
    """Returns {instance: {'host', 'port', 'addresses', 'txt', 'via'}} of the instances that answered."""
    interfaces = interfaces or local_ipv4_addresses()
    sockets = open_sockets(interfaces)
    senders = sockets[:len(interfaces)] if len(sockets) > len(interfaces) else sockets
    instances, hosts = {}, {}

    def send(questions):
        packet = query(questions)
        for s in senders:
            try:
                s.sendto(packet, (GROUP, PORT))
            except OSError:
                pass

    def absorb(packet, source):
        for name, rtype, data in parse(packet):
            if rtype == T_PTR and name.lower() == service.lower():
                instances.setdefault(data['target'], {'host': None, 'port': None, 'addresses': set(), 'txt': {},
                                                       'via': set()})['via'].add(source)
            elif rtype == T_SRV and name in instances:
                instances[name]['host'] = data['host']
                instances[name]['port'] = data['port']
            elif rtype == T_TXT and name in instances:
                instances[name]['txt'] = data['txt']
            elif rtype == T_A:
                hosts.setdefault(name.lower(), set()).add(data['address'])

    send([(service, T_PTR)])
    deadline = time.monotonic() + timeout
    followed = set()
    resent = False
    while time.monotonic() < deadline:
        readable, _, _ = select.select(sockets, [], [], max(0.05, min(0.25, deadline - time.monotonic())))
        for s in readable:
            try:
                packet, source = s.recvfrom(9000)
            except OSError:
                continue
            try:
                absorb(packet, source[0])
            except (ValueError, struct.error, IndexError):
                continue
        for name, entry in list(instances.items()):
            if name not in followed:
                followed.add(name)
                send([(name, T_SRV), (name, T_TXT)])
            if entry['host'] and entry['host'].lower() not in hosts and ('A', entry['host']) not in followed:
                followed.add(('A', entry['host']))
                send([(entry['host'], T_A)])
        if not resent and time.monotonic() > deadline - timeout / 2:
            resent = True
            send([(service, T_PTR)])
    for s in sockets:
        s.close()
    for entry in instances.values():
        if entry['host']:
            entry['addresses'] |= hosts.get(entry['host'].lower(), set())
    return instances


def describe(name, entry, service=SERVICE):
    txt = entry['txt']
    return (f"{name.split('.' + service)[0] if service in name else name}: host {entry['host'] or '?'} port {entry['port'] or '?'} "
            f"addresses {','.join(sorted(entry['addresses'])) or '-'} v={txt.get('v', '?')} p={txt.get('p', '?')} "
            f"answered from {','.join(sorted(entry['via']))}")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--timeout', type=float, default=3.0)
    parser.add_argument('--expect-ip')
    parser.add_argument('--port', type=int, default=7347)
    parser.add_argument('--interface', action='append', help='local IPv4 address to query from (repeatable)')
    parser.add_argument('--service', default=SERVICE, help='another service type, only to try the browser itself')
    args = parser.parse_args()
    instances = browse(args.timeout, args.interface, args.service)
    if not instances:
        print(f'no {args.service} instance answered')
    for name, entry in sorted(instances.items()):
        print(describe(name, entry, args.service))
    if args.expect_ip:
        found = any(args.expect_ip in e['addresses'] and e['port'] == args.port for e in instances.values())
        print(f"expected {args.expect_ip}:{args.port}: {'PASS' if found else 'FAIL'}")
        return 0 if found else 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
