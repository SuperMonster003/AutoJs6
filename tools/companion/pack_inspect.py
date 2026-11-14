"""Inspect a companion pack of AutoJs6 (docs/companion/pack-format-v1.md, ROADMAP P1.5, T1 / T3).

Usage: py -3.12 -I tools/companion/pack_inspect.py PACK [--json]

Prints a summary of the pack (size and entries, format and version, creation time and name, AutoJs6 and device, one
line per plugin, the settings archive, the permission profile and the files), then checks the structure with the rules
and the order of checks of CompanionPackReader.verify (section 4.2 of the format document), the package digests
included:
  - the file is a zip without zip64 whose first entry is pack.json of at most 1 MiB, strict UTF-8 JSON without
    duplicate keys, with every required field of the right type and value (section 3);
  - every other entry has one of the five shapes of T1, is there once, comes in the order of T1, is STORED when it is a
    package or the settings archive, is listed by pack.json, has the listed size and SHA-256, and the settings archive
    is at most 16 MiB; every listed entry is there;
  - the embedded settings archive passes the checks of tools/settings/archive_inspect.py (its Inspector, not a copy)
    and has the numbers of categories and plugin directories pack.json lists.
Each problem is a line "FAIL <CODE>: <message>" with the error codes of section 6 (the codes of
CompanionPackException.Reason), each warning a line "WARN <WARNING>: <message>", and the last line is
"structure: PASS (0 problems)" or "structure: FAIL (N problems)". The exit status is 1 when a check fails.
Setting values are never printed (R4): of the settings archive only numbers and the result of its checks.
The packages themselves (their signatures) are not parsed; the device and the command line tool check them (T6).
"""
import argparse
import hashlib
import io
import json
import pathlib
import re
import sys
import types
import zipfile
import zlib

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent.parent / "settings"))
import archive_inspect  # noqa: E402  (tools/settings/archive_inspect.py, T4)

FORMAT = "autojs6-companion-pack"
MANIFEST = "pack.json"
SETTINGS = "settings/archive.zip"
MAX_MANIFEST_BYTES = 1024 * 1024
MAX_SETTINGS_BYTES = 16 * 1024 * 1024
MAX_PACK_BYTES = 0xFFFFFFFE
MAX_PATH_BYTES = 1024
MAX_SEGMENT_BYTES = 255
INT_MAX = 2 ** 31 - 1
LONG_MAX = 2 ** 63 - 1

# The kinds of entries in the order of T1, and whether they may be compressed.
KINDS = ["MANIFEST", "SETTINGS", "HOST_APK", "PLUGIN_APK", "FILE"]
COMPRESSED = {"MANIFEST": True, "SETTINGS": False, "HOST_APK": False, "PLUGIN_APK": False, "FILE": True}

PACKAGE_NAME = re.compile(r"[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+")
APK_FILE_NAME = re.compile(r"[A-Za-z0-9][A-Za-z0-9._+-]*\.apk")
SHA_256 = re.compile(r"[0-9a-f]{64}")
ABI = re.compile(r"[A-Za-z0-9_-]+")
PERMISSION_ID = re.compile(r"[a-z][a-z0-9_]*")
TIME = re.compile(r"\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(\.\d{1,9})?(Z|[+-]\d{2}:\d{2})")
FAT_FORBIDDEN = set('"*:<>?|') | {chr(92)}


class Problem(Exception):
    def __init__(self, code, message):
        super().__init__(message)
        self.code = code
        self.message = message


def utf8_len(text):
    return len(text.encode("utf-8"))


def is_package_name(name):
    return len(name) <= 255 and PACKAGE_NAME.fullmatch(name) is not None


def is_apk_file_name(name):
    return len(name) <= MAX_SEGMENT_BYTES and APK_FILE_NAME.fullmatch(name) is not None


def is_file_path(path):
    if not path or utf8_len(path) > MAX_PATH_BYTES:
        return False
    for segment in path.split("/"):
        if not segment or segment in (".", "..") or utf8_len(segment) > MAX_SEGMENT_BYTES:
            return False
        if any(ord(c) < 0x20 or ord(c) == 0x7F or c in FAT_FORBIDDEN for c in segment):
            return False
    return True


def kind_of(name):
    """The kind of an entry name (CompanionPack.kindOf), or None outside the five shapes of T1."""
    if name == MANIFEST:
        return "MANIFEST"
    if name == SETTINGS:
        return "SETTINGS"
    if name.startswith("host/"):
        return "HOST_APK" if is_apk_file_name(name[len("host/"):]) else None
    if name.startswith("plugins/"):
        rest = name[len("plugins/"):]
        slash = rest.find("/")
        ok = slash > 0 and is_package_name(rest[:slash]) and is_apk_file_name(rest[slash + 1:])
        return "PLUGIN_APK" if ok else None
    if name.startswith("files/"):
        return "FILE" if is_file_path(name[len("files/"):]) else None
    return None


def plugin_of(name):
    return name[len("plugins/"):].split("/")[0] if kind_of(name) == "PLUGIN_APK" else None


# ------------------------------------------------------------------------------------------------- pack.json

class Node:
    """A JSON value and its path in pack.json, checked like CompanionPackManifest.Node."""

    def __init__(self, value, path):
        self.value = value
        self.path = path

    def __getitem__(self, name):
        return Node(self.value.get(name), f"{self.path}.{name}" if self.path else name)

    def invalid(self, message):
        raise Problem("INVALID_MANIFEST", f"pack.json {message}" if not self.path else f"pack.json: {self.path} {message}")

    def describe(self):
        v = self.value
        if isinstance(v, str):
            return "a string"
        if isinstance(v, bool):
            return "a boolean"
        if isinstance(v, float):
            return "a number with a fraction"
        if isinstance(v, int):
            return "a number"
        if isinstance(v, list):
            return "an array"
        if isinstance(v, dict):
            return "an object"
        return f"a {type(v).__name__}"

    def missing_or(self, expected):
        if self.value is None:
            self.invalid("is missing")
        self.invalid(f"is {self.describe()}, expected {expected}")

    def obj(self):
        if not isinstance(self.value, dict):
            self.missing_or("an object")
        return self

    def opt_obj(self):
        return None if self.value is None else self.obj()

    def array(self):
        if not isinstance(self.value, list):
            self.missing_or("an array")
        return [Node(v, f"{self.path}[{i}]") for i, v in enumerate(self.value)]

    def str(self):
        if not isinstance(self.value, str):
            self.missing_or("a string")
        return self.value

    def opt_str(self):
        return None if self.value is None else self.str()

    def bool(self):
        if not isinstance(self.value, bool):
            self.missing_or("a boolean")
        return self.value

    def opt_bool(self):
        return None if self.value is None else self.bool()

    def long(self, minimum):
        v = self.value
        if not isinstance(v, int) or isinstance(v, bool) or not -LONG_MAX - 1 <= v <= LONG_MAX:
            self.missing_or("an integer")
        if v < minimum:
            self.invalid(f"is {v}, less than {minimum}")
        return v

    def opt_long(self, minimum):
        return None if self.value is None else self.long(minimum)

    def int(self, minimum):
        v = self.value
        if isinstance(v, int) and not isinstance(v, bool) and not -INT_MAX - 1 <= v <= INT_MAX:
            self.invalid(f"is {v}, out of range")
        return self.long(minimum)

    def opt_int(self, minimum):
        return None if self.value is None else self.int(minimum)

    def size(self, limit):
        v = self.long(0)
        if v > limit:
            raise Problem("TOO_LARGE", f"pack.json: {self.path} is {v}, more than {limit}")
        return v

    def package_name(self):
        v = self.str()
        if not is_package_name(v):
            self.invalid("is not a package name")
        return v

    def digest(self):
        v = self.str()
        if not SHA_256.fullmatch(v):
            self.invalid("is not a SHA-256 of 64 lower-case hex digits")
        return v

    def abis(self):
        result = []
        for node in self.array():
            v = node.str()
            if len(v) > 64 or not ABI.fullmatch(v):
                node.invalid("is not an ABI")
            result.append(v)
        return result

    def opt_abis(self):
        return [] if self.value is None else self.abis()

    def opt_digests(self):
        return [] if self.value is None else [node.digest() for node in self.array()]

    def opt_blob(self, accepts):
        b = self.opt_obj()
        if b is None:
            return None
        file = b["file"].str()
        if not accepts(file):
            b["file"].invalid("is not a package entry of this shape (section 2.2)")
        return {"file": file, "sha256": b["sha256"].digest(), "sizeBytes": b["sizeBytes"].size(MAX_PACK_BYTES)}

    def check_unique(self, values, key=lambda v: v):
        seen = set()
        for v in values:
            k = key(v)
            if k in seen:
                self.invalid(f'lists "{v}" more than once')
            seen.add(k)


def reject_duplicates(pairs):
    keys = [k for k, _ in pairs]
    for k in keys:
        if keys.count(k) > 1:
            raise Problem("INVALID_MANIFEST", f'pack.json: Duplicate key "{k}"')
    return dict(pairs)


def reject_constant(name):
    raise Problem("INVALID_MANIFEST", f"pack.json: {name} is not JSON")


def decode_manifest(data):
    """The manifest of the bytes of pack.json (CompanionPackManifest.fromText), or raises Problem."""
    try:
        text = data.decode("utf-8")
    except UnicodeDecodeError:
        raise Problem("INVALID_MANIFEST", "pack.json is not UTF-8")
    if text.startswith(chr(0xFEFF)):
        text = text[1:]
    try:
        doc = json.loads(text, object_pairs_hook=reject_duplicates, parse_constant=reject_constant)
    except json.JSONDecodeError as e:
        raise Problem("INVALID_MANIFEST", f"pack.json: {e}")
    root = Node(doc, "").obj()
    fmt = root["format"].str()
    if fmt != FORMAT:
        root["format"].invalid(f'is "{fmt}", not "{FORMAT}"')
    m = {"formatVersion": root["formatVersion"].int(1)}
    created = root["createdAt"].str()
    if not TIME.fullmatch(created):
        root["createdAt"].invalid("is not a time like 2026-11-14T21:00:00+08:00")
    m["createdAt"] = created
    m["name"] = root["name"].opt_str() or ""
    h = root["host"].obj()
    m["host"] = {
        "packageName": h["packageName"].package_name(),
        "versionCode": h["versionCode"].long(1),
        "versionName": h["versionName"].str(),
        "abis": h["abis"].opt_abis(),
        "signerSha256": h["signerSha256"].opt_digests(),
        "apk": h["apk"].opt_blob(lambda f: kind_of(f) == "HOST_APK"),
    }
    d = root["device"].obj()
    m["device"] = {"model": d["model"].str(), "sdk": d["sdk"].int(1), "abis": d["abis"].abis()}
    plugins = []
    for node in root["plugins"].array():
        p = node.obj()
        package = p["packageName"].package_name()
        plugins.append({
            "packageName": package,
            "title": p["title"].str(),
            "versionCode": p["versionCode"].long(1),
            "versionName": p["versionName"].str(),
            "abis": p["abis"].opt_abis(),
            "minSdk": p["minSdk"].opt_int(1),
            "requiresHostVersion": p["requiresHostVersion"].opt_long(0),
            "signerSha256": p["signerSha256"].opt_digests(),
            "apk": p["apk"].opt_blob(lambda f, package=package: plugin_of(f) == package),
        })
    m["plugins"] = plugins
    s = root["settings"].opt_obj()
    if s is not None:
        file = s["file"].str()
        if file != SETTINGS:
            s["file"].invalid(f'is "{file}", not "{SETTINGS}"')
        m["settings"] = {
            "file": file,
            "sha256": s["sha256"].digest(),
            "sizeBytes": s["sizeBytes"].size(MAX_SETTINGS_BYTES),
            "categories": s["categories"].int(0),
            "plugins": s["plugins"].int(0),
            "sealed": s["sealed"].bool(),
            "passwordSlot": s["passwordSlot"].bool(),
        }
    else:
        m["settings"] = None
    p = root["permissions"].opt_obj()
    if p is not None:
        entries = []
        for node in p["entries"].array():
            v = node.str()
            if len(v) > 64 or not PERMISSION_ID.fullmatch(v):
                node.invalid("is not a permission id")
            entries.append(v)
        p["entries"].check_unique(entries)
        m["permissions"] = {"entries": entries, "accessibilityService": p["accessibilityService"].opt_bool() or False}
    else:
        m["permissions"] = None
    f = root["files"].opt_obj()
    if f is not None:
        entries = []
        for node in f["entries"].array():
            e = node.obj()
            path = e["path"].str()
            if not is_file_path(path):
                e["path"].invalid("is not a relative path (section 2.3)")
            entries.append({"path": path, "sizeBytes": e["sizeBytes"].size(MAX_PACK_BYTES), "sha256": e["sha256"].digest()})
        paths = [e["path"] for e in entries]
        f["entries"].check_unique(paths, key=lambda v: v.lower())
        keys = {v.lower() for v in paths}
        for path in paths:
            parts = path.split("/")
            for i in range(1, len(parts)):
                parent = "/".join(parts[:i])
                if parent.lower() in keys:
                    f["entries"].invalid(f'lists "{parent}" both as a file and as a directory of "{path}"')
        hint = f["policyHint"].opt_str()
        m["files"] = {"policyHint": hint if hint in ("skip", "overwrite") else "skip", "entries": entries}
    else:
        m["files"] = None
    root["plugins"].check_unique([pl["packageName"] for pl in plugins])
    total = sum(e["sizeBytes"] for e in listed_entries(m).values())
    if total > MAX_PACK_BYTES:
        raise Problem("TOO_LARGE", f"pack.json: the entries add up to {total} bytes, more than {MAX_PACK_BYTES}")
    return m


def listed_entries(m):
    """The entries pack.json lists besides itself, in the order of T1: name -> {kind, sizeBytes, sha256}."""
    listed = {}
    if m["settings"]:
        listed[m["settings"]["file"]] = {"kind": "SETTINGS", "sizeBytes": m["settings"]["sizeBytes"], "sha256": m["settings"]["sha256"]}
    if m["host"]["apk"]:
        apk = m["host"]["apk"]
        listed[apk["file"]] = {"kind": "HOST_APK", "sizeBytes": apk["sizeBytes"], "sha256": apk["sha256"]}
    for p in m["plugins"]:
        if p["apk"]:
            listed[p["apk"]["file"]] = {"kind": "PLUGIN_APK", "sizeBytes": p["apk"]["sizeBytes"], "sha256": p["apk"]["sha256"]}
    for e in (m["files"] or {}).get("entries", []):
        listed["files/" + e["path"]] = {"kind": "FILE", "sizeBytes": e["sizeBytes"], "sha256": e["sha256"]}
    return listed


# ------------------------------------------------------------------------------------------------- the zip

class _ArchiveBytes(io.BytesIO):
    """The embedded settings archive in memory, as archive_inspect.Inspector.inspect reads a path (stat, ZipFile)."""

    def stat(self):
        return types.SimpleNamespace(st_size=len(self.getvalue()))


EOCD_SIZE = 22
TAIL_SIZE = EOCD_SIZE + 0xFFFF
EOCD_SIGNATURE = b"PK\x05\x06"
LOCAL_SIGNATURE = b"PK\x03\x04"


def first_local_name(path):
    """The raw name of the first local entry, or None when the file does not start with one."""
    with open(path, "rb") as fh:
        header = fh.read(30)
        if len(header) < 30 or header[:4] != b"PK\x03\x04":
            return None
        return fh.read(int.from_bytes(header[26:28], "little"))


def check_end_record(tail, size, head):
    """(code, message) when the end of central directory record is not at the end of the pack, else None."""
    for i in range(len(tail) - EOCD_SIZE, -1, -1):
        if tail[i:i + 4] == EOCD_SIGNATURE and i + EOCD_SIZE + int.from_bytes(tail[i + 20:i + 22], "little") == len(tail):
            return None
    position = size - len(tail)
    for i in range(len(tail) - EOCD_SIZE, -1, -1):
        if tail[i:i + 4] == EOCD_SIGNATURE:
            cen_size = int.from_bytes(tail[i + 12:i + 16], "little")
            cen_offset = int.from_bytes(tail[i + 16:i + 20], "little")
            # An end record of this pack (its central directory right before it): data was appended.
            if cen_offset + cen_size == position + i:
                return "CORRUPT", "data follows the end of central directory record"
    if head == LOCAL_SIGNATURE:
        return "TRUNCATED", "the pack ends before its end of central directory record"
    return "NOT_A_ZIP", "not a zip"


class PackInspector:
    def __init__(self):
        self.problems = []  # (code, message)
        self.warnings = []
        self.manifest = None
        self.size = 0
        self.entries = 0
        self.settings_summary = None

    def fail(self, code, message):
        self.problems.append((code, message))

    def inspect(self, path):
        self.size = path.stat().st_size
        with open(path, "rb") as fh:
            head = fh.read(4)
            fh.seek(max(self.size - TAIL_SIZE, 0))
            tail = fh.read()
        # zipfile takes the last end record signature it finds, which may be that of a package (packages are zips):
        # like CompanionPackReader, only an end record at the very end counts (section 4.2).
        problem = check_end_record(tail, self.size, head)
        if problem:
            self.fail(*problem)
            return
        try:
            zf = zipfile.ZipFile(path)
        except zipfile.BadZipFile as e:
            self.fail("CORRUPT", f"the central directory cannot be read ({e})")
            return
        except UnicodeDecodeError as e:
            if first_local_name(path) != MANIFEST.encode("ascii"):
                self.fail("MANIFEST_NOT_FIRST", f"the first entry is not {MANIFEST}: the file is not a companion pack")
            else:
                self.fail("BAD_ENTRY_NAME", f"an entry name is not UTF-8 ({e})")
            return
        with zf:
            if any(info.file_size >= 0xFFFFFFFF or info.compress_size >= 0xFFFFFFFF or info.header_offset >= 0xFFFFFFFF for info in zf.infolist()) \
                    or self.size > MAX_PACK_BYTES:
                self.fail("CORRUPT", "the pack is a zip64 archive or reaches 4 GiB (section 2.1)")
                return
            self.inspect_zip(zf)

    def inspect_zip(self, zf):
        infos = zf.infolist()
        self.entries = len(infos)
        if not infos:
            self.fail("NOT_A_ZIP", "a zip without any entry")
            return
        first = infos[0]
        # Whatever else the first entry is, it is not pack.json: the file is not a companion pack (section 4.1).
        if first.orig_filename != MANIFEST:
            self.fail("MANIFEST_NOT_FIRST", f"the first entry is {first.orig_filename!r}, not {MANIFEST}: the file is not a companion pack")
            return
        if first.file_size > MAX_MANIFEST_BYTES:
            self.fail("TOO_LARGE", f"{MANIFEST} is larger than {MAX_MANIFEST_BYTES} bytes")
            return
        try:
            _, data = self.read(zf, first, MAX_MANIFEST_BYTES, keep=True)
            self.manifest = decode_manifest(data)
        except Problem as p:
            self.fail(p.code, p.message)
            return
        m = self.manifest
        if m["formatVersion"] > 1:
            self.warnings.append(("NEWER_FORMAT", f"formatVersion {m['formatVersion']} is newer than 1: fields of the newer format are ignored"))
        listed = listed_entries(m)
        seen = {MANIFEST}
        last = 0
        for info in infos[1:]:
            name = info.orig_filename
            kind = kind_of(name)
            if kind is None:
                self.fail("BAD_ENTRY_NAME", f"{name!r} is not an entry name of the format")
                continue
            if name in seen:
                self.fail("DUPLICATE_ENTRY", f"{name} is in the pack more than once")
                continue
            seen.add(name)
            rank = KINDS.index(kind)
            if rank < last:
                self.fail("ENTRY_ORDER", f"{name} comes after an entry of {KINDS[last].lower()} (section 2.1)")
            last = max(last, rank)
            if not COMPRESSED[kind] and info.compress_type != zipfile.ZIP_STORED:
                self.fail("BAD_COMPRESSION", f"{name} is compressed, the format stores it (section 2.1)")
                continue
            expected = listed.get(name)
            if expected is None:
                self.fail("UNLISTED_ENTRY", f"pack.json does not list {name}")
                continue
            if kind == "SETTINGS" and info.file_size > MAX_SETTINGS_BYTES:
                self.fail("TOO_LARGE", f"{name} is larger than {MAX_SETTINGS_BYTES} bytes")
                continue
            if info.file_size != expected["sizeBytes"]:
                self.fail("SIZE_MISMATCH", f"{name} has {info.file_size} bytes, pack.json lists {expected['sizeBytes']}")
                continue
            try:
                digest, data = self.read(zf, info, expected["sizeBytes"], keep=kind == "SETTINGS")
            except Problem as p:
                self.fail(p.code, p.message)
                continue
            if digest != expected["sha256"]:
                self.fail("HASH_MISMATCH", f"{name} has another SHA-256 than pack.json lists")
                continue
            if kind == "SETTINGS":
                self.check_settings(data, m["settings"])
        for name in listed:
            if name not in seen:
                self.fail("MISSING_ENTRY", f"{name} is listed but missing")

    def read(self, zf, info, limit, keep=False):
        """(SHA-256, bytes or None) of an entry read in chunks; more than [limit] bytes is a problem."""
        digest = hashlib.sha256()
        kept = bytearray() if keep else None
        n = 0
        try:
            with zf.open(info) as stream:
                while True:
                    chunk = stream.read(64 * 1024)
                    if not chunk:
                        break
                    n += len(chunk)
                    if n > limit:
                        if info.orig_filename == MANIFEST:
                            raise Problem("TOO_LARGE", f"{MANIFEST} is larger than {limit} bytes")
                        raise Problem("SIZE_MISMATCH", f"{info.orig_filename} has more than the {limit} bytes pack.json lists")
                    digest.update(chunk)
                    if kept is not None:
                        kept.extend(chunk)
        except (zipfile.BadZipFile, zlib.error) as e:
            raise Problem("CORRUPT", f"damaged zip data in {info.orig_filename}: {e}")
        except EOFError as e:
            raise Problem("TRUNCATED", f"the pack ends early in {info.orig_filename}: {e}")
        return digest.hexdigest(), bytes(kept) if kept is not None else None

    def check_settings(self, data, listed):
        inspector = archive_inspect.Inspector()
        result = inspector.inspect(_ArchiveBytes(data))
        for problem in inspector.problems:
            self.fail("INVALID_SETTINGS", f"{SETTINGS}: {problem}")
        if result is None:
            return
        _, manifest, _ = result
        categories = len(manifest.get("categories") or [])
        plugins = len(manifest.get("plugins") or [])
        self.settings_summary = (categories, plugins, len(inspector.problems))
        if categories != listed["categories"] or plugins != listed["plugins"]:
            self.fail("INVALID_SETTINGS", f"pack.json lists {listed['categories']} categories and {listed['plugins']} plugins, "
                                          f"the settings archive has {categories} and {plugins}")


# ------------------------------------------------------------------------------------------------- output

def summary_lines(path, inspector):
    m = inspector.manifest
    lines = [f"pack {path.name}: {inspector.size} bytes, {inspector.entries} entries"]
    if not m:
        return lines
    lines.append(f"manifest: {FORMAT} v{m['formatVersion']}, created {m['createdAt']}, name {json.dumps(m['name'], ensure_ascii=False)}")
    host, device = m["host"], m["device"]
    embedded = f", embedded package {host['apk']['sizeBytes']} bytes" if host["apk"] else ""
    lines.append(f"host: {host['packageName']} {host['versionName']} ({host['versionCode']}){embedded}; "
                 f"device: {device['model']}, API {device['sdk']}, {', '.join(device['abis']) or 'no ABI'}")
    embedded_count = sum(1 for p in m["plugins"] if p["apk"])
    lines.append(f"plugins: {len(m['plugins'])} ({embedded_count} embedded, {len(m['plugins']) - embedded_count} manifest-only)")
    for p in m["plugins"]:
        where = f"embedded {p['apk']['sizeBytes']} bytes" if p["apk"] else "manifest-only"
        abis = ", ".join(p["abis"]) or "no native code"
        lines.append(f"  {p['packageName']}  {p['versionName']} ({p['versionCode']})  {where}  [{abis}]")
    s = m["settings"]
    if s:
        flags = ", ".join(x for x in ("sealed" if s["sealed"] else "", "password slot" if s["passwordSlot"] else "") if x) or "plain"
        checked = ""
        if inspector.settings_summary:
            c, pl, n = inspector.settings_summary
            checked = f"; archive_inspect: {c} categories, {pl} plugins, {'PASS' if n == 0 else 'FAIL'}"
        lines.append(f"settings: {s['categories']} categories, {s['plugins']} plugins, {flags}; {s['sizeBytes']} bytes{checked}")
    else:
        lines.append("settings: none")
    p = m["permissions"]
    lines.append(f"permissions: {len(p['entries'])} entries, accessibility service {'on' if p['accessibilityService'] else 'off'}" if p else "permissions: none")
    f = m["files"]
    if f:
        lines.append(f"files: {len(f['entries'])} ({sum(e['sizeBytes'] for e in f['entries'])} bytes), policy hint {f['policyHint']}")
    else:
        lines.append("files: none")
    return lines


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("pack", type=pathlib.Path)
    parser.add_argument("--json", action="store_true", help="print the summary and the problems as JSON")
    args = parser.parse_args()
    inspector = PackInspector()
    inspector.inspect(args.pack)
    if args.json:
        m = inspector.manifest
        print(json.dumps({
            "pack": args.pack.name,
            "bytes": inspector.size,
            "entries": inspector.entries,
            "formatVersion": m["formatVersion"] if m else None,
            "plugins": [{"packageName": p["packageName"], "versionCode": p["versionCode"], "embedded": p["apk"] is not None} for p in m["plugins"]] if m else [],
            "settings": {k: m["settings"][k] for k in ("categories", "plugins", "sealed", "passwordSlot", "sizeBytes")} if m and m["settings"] else None,
            "permissions": len(m["permissions"]["entries"]) if m and m["permissions"] else 0,
            "files": len(m["files"]["entries"]) if m and m["files"] else 0,
            "warnings": [{"code": c, "message": msg} for c, msg in inspector.warnings],
            "problems": [{"code": c, "message": msg} for c, msg in inspector.problems],
            "structure": "FAIL" if inspector.problems else "PASS",
        }, ensure_ascii=False, indent=2))
    else:
        for line in summary_lines(args.pack, inspector):
            print(line)
        for code, message in inspector.warnings:
            print(f"WARN {code}: {message}")
        for code, message in inspector.problems:
            print(f"FAIL {code}: {message}")
        print(f"structure: {'FAIL' if inspector.problems else 'PASS'} ({len(inspector.problems)} problems)")
    return 1 if inspector.problems else 0


if __name__ == "__main__":
    sys.exit(main())
