"""Write the sample companion packs of tools/companion/samples/ (docs/companion/pack-format-v1.md section 8.2, P1.5).

Usage: py -3.12 -I tools/companion/make_samples.py [--verify] [--out DIR]

Writes a valid pack with every part (settings archive, AutoJs6 package, an embedded installer and plugin, a
manifest-only plugin, permissions, files with an ASCII and a non-ASCII path), a minimal one, one of a newer format, and
one malformed pack per error of section 6 that a file can show, each a few KB with packages of a few hundred bytes
(small zips that stand in for packages), plus expected.json: the expected result of every sample, "PASS" or the error
code. The content is fixed (entry times, attributes and the order of keys), so the same Python and zlib write the same
bytes again.

--verify runs pack_inspect.py on every sample: a valid one must end with "structure: PASS" and exit with 0, a
malformed one must have the expected code in its first FAIL line and exit with a non-zero status. The host test
CompanionPackSamplesTest reads the same expected.json and checks CompanionPackReader against it, and the command line
tool (P7.2) tests with copies of these samples (T19).
"""
import argparse
import copy
import hashlib
import io
import json
import pathlib
import subprocess
import sys
import warnings
import zipfile

HERE = pathlib.Path(__file__).resolve().parent
TIME = "2026-11-14T21:00:00+08:00"
DATE_TIME = (2026, 11, 14, 21, 0, 0)
HOST = "org.autojs.autojs6"
OFFICIAL = "31a681fcfffb3e428420cae280ded89292b12a3b0f59e19b7a73e32a8ae4c213"
PREFIX = "io.github.supermonster003.autojs6.plugin."
INSTALLER = PREFIX + "three.setup.installer"
ACE = PREFIX + "ace.editor"
PINYIN = PREFIX + "pinyin4j"
MIB = 1024 * 1024


def zip_bytes(entries):
    """A zip of (name, data, compressed) in this order with fixed times and attributes; any name, duplicates too."""
    out = io.BytesIO()
    with warnings.catch_warnings():
        warnings.simplefilter("ignore")  # duplicate names are written on purpose
        with zipfile.ZipFile(out, "w") as zf:
            for name, data, compressed in entries:
                info = zipfile.ZipInfo("placeholder", date_time=DATE_TIME)
                info.filename = name  # set afterwards: the constructor would turn backslashes into slashes on Windows
                info.compress_type = zipfile.ZIP_DEFLATED if compressed else zipfile.ZIP_STORED
                info.create_system = 0
                info.external_attr = 0
                zf.writestr(info, data)
    return out.getvalue()


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def fake_apk(package, size):
    """A small zip that stands in for the package of [package], padded to about [size] bytes."""
    text = f"fake package {package}\n".encode()
    body = (text * (size // len(text) + 1))[:max(size - 120, 16)]
    return zip_bytes([("AndroidManifest.xml", body, False)])


def settings_archive(format_name="autojs6-settings"):
    """A settings archive v1 with two categories of one entry each (docs/settings/archive-format-v1.md)."""
    ids = ["general", "console"]
    manifest = {
        "format": format_name,
        "formatVersion": 1,
        "exportedAt": TIME,
        "host": {"packageName": HOST, "versionCode": 6641, "versionName": "6.8.1"},
        "device": {"model": "XQ-AT72", "sdk": 31},
        "categories": [{"id": cid, "entries": 1, "sensitive": False} for cid in ids],
        "data": [],
        "plugins": [],
    }
    entries = [("manifest.json", dumps(manifest), True)]
    for cid in ids:
        entries.append((f"categories/{cid}.json", dumps({"id": cid, "stores": {"default": {f"k_{cid}": {"t": "bool", "v": True}}}}), True))
    return zip_bytes(entries)


def dumps(value):
    """JSON as SettingsJson writes it: indent 2, ": " after keys, literal non-ASCII, no final line break."""
    return json.dumps(value, indent=2, ensure_ascii=False).encode("utf-8")


class Pack:
    """The valid pack, whose parts the malformed samples change one at a time."""

    def __init__(self):
        self.settings = settings_archive()
        self.host_apk = fake_apk(HOST, 420)
        self.installer_apk = fake_apk(INSTALLER, 300)
        self.ace_apk = fake_apk(ACE, 360)
        self.files = [
            ("projects/demo/main.js", b"console.log('hello from a companion pack');\n" * 6),
            ("项目/说明.txt", "伴生包样本, 用于校验工具与读取器的测试.\n".encode("utf-8")),
        ]
        self.manifest = self.build_manifest()

    def blob(self, file, data):
        return {"file": file, "sha256": sha256(data), "sizeBytes": len(data)}

    def build_manifest(self):
        return {
            "format": "autojs6-companion-pack",
            "formatVersion": 1,
            "createdAt": TIME,
            "name": "sample",
            "host": {
                "packageName": HOST, "versionCode": 6641, "versionName": "6.8.1", "abis": ["arm64-v8a"], "signerSha256": [OFFICIAL],
                "apk": self.blob("host/autojs6-v6.8.1-arm64-v8a.apk", self.host_apk),
            },
            "device": {"model": "XQ-AT72", "sdk": 31, "abis": ["arm64-v8a", "armeabi-v7a", "armeabi"]},
            "plugins": [
                {
                    "packageName": INSTALLER, "title": "3-Setup Installer", "versionCode": 149, "versionName": "1.2.2", "abis": [], "minSdk": 24,
                    "requiresHostVersion": None, "signerSha256": [OFFICIAL], "apk": self.blob(f"plugins/{INSTALLER}/base.apk", self.installer_apk),
                },
                {
                    "packageName": ACE, "title": "Ace Editor", "versionCode": 393, "versionName": "2.49.0", "abis": ["arm64-v8a"], "minSdk": 24,
                    "requiresHostVersion": 5352, "signerSha256": [OFFICIAL], "apk": self.blob(f"plugins/{ACE}/base.apk", self.ace_apk),
                },
                {
                    "packageName": PINYIN, "title": "Pinyin4j", "versionCode": 40, "versionName": "1.4.0", "abis": [], "minSdk": None,
                    "requiresHostVersion": None, "signerSha256": [OFFICIAL], "apk": None,
                },
            ],
            "settings": dict(self.blob("settings/archive.zip", self.settings), categories=2, plugins=0, sealed=False, passwordSlot=False),
            "permissions": {"entries": ["post_notifications", "all_files_access"], "accessibilityService": True},
            "files": {"policyHint": "skip", "entries": [{"path": p, "sizeBytes": len(d), "sha256": sha256(d)} for p, d in self.files]},
        }

    def entries(self, manifest=None):
        m = self.manifest if manifest is None else manifest
        result = [("pack.json", dumps(m), True), ("settings/archive.zip", self.settings, False), ("host/autojs6-v6.8.1-arm64-v8a.apk", self.host_apk, False)]
        result.append((f"plugins/{INSTALLER}/base.apk", self.installer_apk, False))
        result.append((f"plugins/{ACE}/base.apk", self.ace_apk, False))
        result += [("files/" + p, d, True) for p, d in self.files]
        return result


def data_offset(zipped, name):
    """The offset of the data of the local entry [name] in [zipped]."""
    with zipfile.ZipFile(io.BytesIO(zipped)) as zf:
        info = zf.getinfo(name)
    at = info.header_offset
    name_length = int.from_bytes(zipped[at + 26:at + 28], "little")
    extra_length = int.from_bytes(zipped[at + 28:at + 30], "little")
    return at + 30 + name_length + extra_length


def samples():
    """(file name, expected result, description, bytes) of every sample."""
    p = Pack()
    ace = f"plugins/{ACE}/base.apk"
    result = []

    def add(name, expect, description, data):
        result.append((name, expect, description, data))

    def changed(change):
        m = copy.deepcopy(p.manifest)
        change(m)
        return m

    def replaced(entries, name, data=None, compressed=None):
        return [(n, data if n == name and data is not None else d, compressed if n == name and compressed is not None else c) for n, d, c in entries]

    valid = zip_bytes(p.entries())
    add("valid-full.aj6pack", "PASS", "every part: settings archive, AutoJs6 package, installer and plugin embedded, a manifest-only plugin, permissions, two files", valid)
    minimal = {
        "format": "autojs6-companion-pack", "formatVersion": 1, "createdAt": TIME, "name": "",
        "host": {"packageName": HOST, "versionCode": 6641, "versionName": "6.8.1", "abis": [], "signerSha256": [], "apk": None},
        "device": {"model": "XQ-AT72", "sdk": 31, "abis": ["arm64-v8a"]},
        "plugins": [], "settings": None, "permissions": None, "files": None,
    }
    add("valid-minimal.aj6pack", "PASS", "pack.json only: no plugin, settings, permissions or files", zip_bytes([("pack.json", dumps(minimal), True)]))

    def newer(m):
        m["formatVersion"] = 2
        m["signature"] = {"algorithm": "future"}
        m["plugins"][1]["category"] = "editor"
    add("valid-newer-format.aj6pack", "PASS", "formatVersion 2 with unknown fields: read with the warning NEWER_FORMAT", zip_bytes(p.entries(changed(newer))))

    # No line break: line ending conversions of checkouts (core.autocrlf) do not change the sample.
    add("bad-not-a-zip.aj6pack", "NOT_A_ZIP", "a text file", b"This is not a companion pack.")
    entries = p.entries()
    add("bad-manifest-not-first.aj6pack", "MANIFEST_NOT_FIRST", "the settings archive comes before pack.json", zip_bytes([entries[1], entries[0]] + entries[2:]))
    add("bad-settings-archive-only.aj6pack", "MANIFEST_NOT_FIRST", "a settings archive (.aj6settings) renamed, not a companion pack", p.settings)
    add("bad-manifest-too-large.aj6pack", "TOO_LARGE", "pack.json inflates to more than 1 MiB",
        zip_bytes(p.entries(changed(lambda m: m.update(name="x" * MIB)))))
    add("bad-invalid-manifest.aj6pack", "INVALID_MANIFEST", "host.versionCode is missing",
        zip_bytes(p.entries(changed(lambda m: m["host"].pop("versionCode")))))
    text = dumps(p.manifest).replace(b'"name": "sample",', b'"name": "sample",\n  "name": "again",', 1)
    add("bad-duplicate-key.aj6pack", "INVALID_MANIFEST", "pack.json has the key name twice", zip_bytes([("pack.json", text, True)] + p.entries()[1:]))
    add("bad-dotdot.aj6pack", "BAD_ENTRY_NAME", "an entry files/../evil.js", zip_bytes(p.entries() + [("files/../evil.js", b"evil();\n", True)]))
    add("bad-absolute.aj6pack", "BAD_ENTRY_NAME", "an entry /etc/evil.js", zip_bytes(p.entries() + [("/etc/evil.js", b"evil();\n", True)]))
    add("bad-backslash.aj6pack", "BAD_ENTRY_NAME", "an entry with a backslash: files" + chr(92) + "evil.js",
        zip_bytes(p.entries() + [("files" + chr(92) + "evil.js", b"evil();\n", True)]))
    add("bad-duplicate-entry.aj6pack", "DUPLICATE_ENTRY", "settings/archive.zip twice", zip_bytes(entries[:2] + [entries[1]] + entries[2:]))
    add("bad-entry-order.aj6pack", "ENTRY_ORDER", "a file before the plugin packages", zip_bytes(entries[:3] + [entries[-1]] + entries[3:-1]))
    add("bad-compression.aj6pack", "BAD_COMPRESSION", "a plugin package is DEFLATED", zip_bytes(replaced(entries, ace, compressed=True)))
    add("bad-unlisted-entry.aj6pack", "UNLISTED_ENTRY", "files/projects/demo/extra.js is not listed",
        zip_bytes(p.entries() + [("files/projects/demo/extra.js", b"extra();\n", True)]))
    add("bad-missing-entry.aj6pack", "MISSING_ENTRY", "the package of Ace Editor is listed but missing", zip_bytes([e for e in entries if e[0] != ace]))
    add("bad-settings-too-large.aj6pack", "TOO_LARGE", "pack.json lists a settings archive of 16 MiB + 1",
        zip_bytes(p.entries(changed(lambda m: m["settings"].update(sizeBytes=16 * MIB + 1)))))
    main_name, main_data = p.files[0]
    add("bad-size-mismatch.aj6pack", "SIZE_MISMATCH", "a file has more bytes than listed", zip_bytes(replaced(entries, "files/" + main_name, main_data + b"//\n")))
    add("bad-file-hash.aj6pack", "HASH_MISMATCH", "a file has the listed size and another content",
        zip_bytes(replaced(entries, "files/" + main_name, b"C" + main_data[1:])))
    add("bad-apk-hash.aj6pack", "HASH_MISMATCH", "the package of Ace Editor has the listed size and another content",
        zip_bytes(replaced(entries, ace, p.ace_apk[:-1] + bytes([p.ace_apk[-1] ^ 0x01]))))
    other = settings_archive("other-format")
    with_other = changed(lambda m: m["settings"].update(sha256=sha256(other), sizeBytes=len(other)))
    add("bad-settings-archive.aj6pack", "INVALID_SETTINGS", "the embedded settings archive has another format",
        zip_bytes(replaced(p.entries(with_other), "settings/archive.zip", other)))
    add("bad-truncated.aj6pack", "TRUNCATED", "the pack is cut in the middle of a package", valid[:data_offset(valid, ace) + 100])
    flipped = bytearray(valid)
    flipped[data_offset(valid, ace) + 50] ^= 0x5A
    add("bad-crc.aj6pack", "CORRUPT", "a byte of a stored package changed: its CRC-32 no longer fits", bytes(flipped))
    return result


def verify(out):
    expected = json.loads((out / "expected.json").read_text(encoding="utf-8"))
    inspect = HERE / "pack_inspect.py"
    bad = 0
    for sample in expected["samples"]:
        path = out / sample["file"]
        run = subprocess.run([sys.executable, "-I", str(inspect), str(path)], capture_output=True, text=True, encoding="utf-8")
        lines = run.stdout.splitlines()
        fails = [line for line in lines if line.startswith("FAIL ")]
        last = lines[-1] if lines else ""
        if sample["expect"] == "PASS":
            ok = run.returncode == 0 and last.startswith("structure: PASS") and not fails
            got = last
        else:
            ok = run.returncode != 0 and bool(fails) and fails[0].startswith(f"FAIL {sample['expect']}:") and last.startswith("structure: FAIL")
            got = fails[0] if fails else last
        bad += 0 if ok else 1
        print(f"{'ok  ' if ok else 'BAD '} {sample['file']:<34} expect {sample['expect']:<18} exit {run.returncode}  {got}")
        if run.stderr.strip():
            print("     stderr: " + run.stderr.strip().splitlines()[-1])
    print(f"samples: {len(expected['samples'])} checked, {'all as expected' if bad == 0 else f'{bad} not as expected'}")
    return 1 if bad else 0


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--out", type=pathlib.Path, default=HERE / "samples", help="output directory (default: tools/companion/samples)")
    parser.add_argument("--verify", action="store_true", help="only check the samples in --out with pack_inspect.py")
    args = parser.parse_args()
    if args.verify:
        return verify(args.out)
    args.out.mkdir(parents=True, exist_ok=True)
    listed = []
    for name, expect, description, data in samples():
        (args.out / name).write_bytes(data)
        listed.append({"file": name, "expect": expect, "description": description})
        print(f"wrote {name} ({len(data)} bytes, expect {expect})")
    doc = {"schemaVersion": 1, "note": "Written by tools/companion/make_samples.py; checked by --verify and CompanionPackSamplesTest.", "samples": listed}
    (args.out / "expected.json").write_bytes(dumps(doc) + b"\n")
    print(f"wrote expected.json ({len(listed)} samples)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
