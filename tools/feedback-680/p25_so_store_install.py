"""feedback-680 P25.4 (1) / Q149: size and install time of a packed app with lib/<abi>/*.so deflated vs stored.

Usage:
  py -3.12 -I -X utf8 tools/feedback-680/p25_so_store_install.py SERIAL [--apk FILE] [--rounds 3]

Without --apk the host on the device packs the P25.1 test project (OpenCV, arm64-v8a, V1 + V2) through
p25_sign_timing.py --keep-output and the output is pulled. Two variants are made on the PC from the same APK and both
are signed with the debug keystore by apksigner (V1 + V2), so only the .so storage differs:
  A  as the template writes it today: .so deflated (zipalign -f 4);
  C  .so stored and 16 KB aligned (zipalign -P 16 -f 4); the manifest is unchanged, so extractNativeLibs stays as the
     Runtime Kit has it (option B would also set extractNativeLibs=false, which needs a template change).
On the device: `pm install` time of each variant (fresh install, A and C alternating, --rounds each, timed with the
device clock), the time to deflate the largest .so once with toybox gzip -6 and to hash it with sha256sum (a rough
stand-in for the extra work of compressing on the device and of digesting a bigger APK when signing).
Everything pushed or installed is removed afterwards.
"""
import argparse
import os
import re
import statistics
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import p25_sign_timing as base  # noqa: E402

PACKAGE = 'org.autojs.f680p25'
REMOTE_DIR = '/data/local/tmp'
SDK = Path(os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT') or 'E:/.android/sdk')


def build_tools():
    for version in sorted((p for p in (SDK / 'build-tools').iterdir() if p.is_dir()),
                          key=lambda p: [int(x) if x.isdigit() else 0 for x in re.split(r'[.\-]', p.name)], reverse=True):
        zipalign = version / ('zipalign.exe' if os.name == 'nt' else 'zipalign')
        apksigner = version / ('apksigner.bat' if os.name == 'nt' else 'apksigner')
        aapt2 = version / ('aapt2.exe' if os.name == 'nt' else 'aapt2')
        if zipalign.exists() and apksigner.exists() and aapt2.exists():
            return zipalign, apksigner, aapt2
    raise SystemExit('no build-tools with zipalign, apksigner and aapt2')


def run(*cmd):
    result = subprocess.run([str(c) for c in cmd], capture_output=True, text=True)
    if result.returncode != 0:
        raise SystemExit(f'{Path(str(cmd[0])).name} failed: {(result.stdout + result.stderr).strip()[-400:]}')


def restore(source, target, store_so):
    with zipfile.ZipFile(source) as src, zipfile.ZipFile(target, 'w') as dst:
        for info in src.infolist():
            if re.fullmatch(r'META-INF/[^/]+\.(SF|RSA|DSA|EC|MF)', info.filename):
                continue
            data = src.read(info.filename)
            stored = info.compress_type == zipfile.ZIP_STORED or (store_so and info.filename.endswith('.so'))
            out = zipfile.ZipInfo(info.filename, date_time=info.date_time)
            out.external_attr = info.external_attr
            dst.writestr(out, data, compress_type=zipfile.ZIP_STORED if stored else zipfile.ZIP_DEFLATED)


def make_variant(source, out, store_so, zipalign, apksigner, tmp):
    raw, aligned = Path(tmp) / f'{out.stem}-raw.apk', Path(tmp) / f'{out.stem}-aligned.apk'
    restore(source, raw, store_so)
    run(zipalign, *(['-P', '16'] if store_so else []), '-f', '4', raw, aligned)
    keystore = Path.home() / '.android' / 'debug.keystore'
    run(apksigner, 'sign', '--ks', keystore, '--ks-pass', 'pass:android', '--ks-key-alias', 'androiddebugkey',
        '--v1-signing-enabled', 'true', '--v2-signing-enabled', 'true', '--v3-signing-enabled', 'false',
        '--out', out, aligned)


def timed(serial, command):
    """Exit code and wall time of a device command, from /proc/uptime (10 ms steps; toybox date pads no %N)."""
    out = base.shell(serial, f"s=$(cut -d' ' -f1 /proc/uptime); {command} >/dev/null 2>&1; r=$?; "
                             f"e=$(cut -d' ' -f1 /proc/uptime); echo \"$r $s $e\"", timeout=300).strip().split()
    return int(out[0]), float(out[2]) - float(out[1])


def extract_native_libs(aapt2, apk):
    """extractNativeLibs as the manifest declares it ('not set' means the platform default, true)."""
    dump = subprocess.run([str(aapt2), 'dump', 'xmltree', '--file', 'AndroidManifest.xml', str(apk)],
                          capture_output=True, text=True).stdout
    match = re.search(r'extractNativeLibs\(0x[0-9a-f]+\)=\(type 0x12\)0x(\w+)', dump)
    return 'not set' if not match else ('false' if int(match.group(1), 16) == 0 else 'true')


def installed_lib_count(serial):
    """Number of .so the package manager extracted to <code dir>/lib/<abi> (0 when they stay in the APK)."""
    path = base.shell(serial, f'pm path {PACKAGE}').strip().splitlines()
    if not path:
        return -1
    code_dir = path[0].split(':', 1)[-1].rsplit('/', 1)[0]
    listing = base.shell(serial, f'ls {code_dir}/lib/*/ 2>/dev/null')
    return sum(1 for name in listing.split() if name.endswith('.so'))


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('serial')
    parser.add_argument('--apk')
    parser.add_argument('--rounds', type=int, default=3)
    args = parser.parse_args()
    serial = args.serial
    zipalign, apksigner, aapt2 = build_tools()
    with tempfile.TemporaryDirectory() as tmp:
        source = Path(args.apk) if args.apk else Path(tmp) / base.OUTPUT_NAME
        if not args.apk:
            subprocess.run([sys.executable, '-I', '-X', 'utf8', str(Path(__file__).with_name('p25_sign_timing.py')),
                            serial, '--schemes', 'V1 + V2', '--runs', '1', '--keep-output', '--label', 'q149'],
                           check=True)
            remote = f'{base.SDCARD_PROJECT}/build/{base.OUTPUT_NAME}'
            base.adb(serial, 'pull', remote, str(source))
            base.shell(serial, f"rm -f '{remote}'")
        with zipfile.ZipFile(source) as apk:
            libs = sorted((i for i in apk.infolist() if i.filename.endswith('.so')), key=lambda i: -i.file_size)
            largest = Path(tmp) / Path(libs[0].filename).name
            largest.write_bytes(apk.read(libs[0]))
        variants = {'A': Path(tmp) / 'f680_p25_so_a.apk', 'C': Path(tmp) / 'f680_p25_so_c.apk'}
        make_variant(source, variants['A'], False, zipalign, apksigner, tmp)
        make_variant(source, variants['C'], True, zipalign, apksigner, tmp)
        sizes = {k: v.stat().st_size / 1048576 for k, v in variants.items()}
        manifest_flag = extract_native_libs(aapt2, variants['A'])
        so_raw = sum(i.file_size for i in libs) / 1048576
        so_packed = sum(i.compress_size for i in libs) / 1048576
        print(f'.so in the APK: {len(libs)} files, {so_raw:.2f} MB raw, {so_packed:.2f} MB deflated; '
              f'largest {libs[0].filename} {libs[0].file_size / 1048576:.2f} MB')
        print(f"APK size: A (deflated) {sizes['A']:.2f} MB, C (stored, 16 KB aligned) {sizes['C']:.2f} MB, "
              f"+{sizes['C'] - sizes['A']:.2f} MB (+{(sizes['C'] / sizes['A'] - 1) * 100:.0f}%)")
        for key, path in variants.items():
            base.adb(serial, 'push', str(path), f'{REMOTE_DIR}/{path.name}')
        base.adb(serial, 'push', str(largest), f'{REMOTE_DIR}/f680_p25_so.bin')
    times, extracted = {'A': [], 'C': []}, {}
    try:
        for round_index in range(args.rounds):
            for key in (('A', 'C') if round_index % 2 == 0 else ('C', 'A')):
                base.shell(serial, f'pm uninstall {PACKAGE}')
                code, seconds = timed(serial, f'pm install {REMOTE_DIR}/{variants[key].name}')
                if code != 0:
                    raise SystemExit(f'pm install of variant {key} failed')
                times[key].append(seconds)
                extracted.setdefault(key, installed_lib_count(serial))
        gzip_s = [timed(serial, f'gzip -6 -c {REMOTE_DIR}/f680_p25_so.bin')[1] for _ in range(3)]
        sha_s = [timed(serial, f'sha256sum {REMOTE_DIR}/f680_p25_so.bin')[1] for _ in range(3)]
    finally:
        base.shell(serial, f'pm uninstall {PACKAGE}')
        base.shell(serial, f'rm -f {REMOTE_DIR}/f680_p25_so_a.apk {REMOTE_DIR}/f680_p25_so_c.apk {REMOTE_DIR}/f680_p25_so.bin')
    for key, label in (('A', 'deflated'), ('C', 'stored')):
        values = ', '.join(f'{v:.2f}' for v in times[key])
        print(f'pm install {key} ({label}): {values} s, median {statistics.median(times[key]):.2f} s')
    print(f'device, largest .so once: gzip -6 {statistics.median(gzip_s):.2f} s (runs {", ".join(f"{v:.2f}" for v in gzip_s)}), '
          f'sha256sum {statistics.median(sha_s):.2f} s (runs {", ".join(f"{v:.2f}" for v in sha_s)})')
    print(f'extractNativeLibs in the manifest: {manifest_flag}; .so extracted by the package manager: '
          f"A {extracted.get('A', '-')}, C {extracted.get('C', '-')} of {len(libs)}")
    return 0


if __name__ == '__main__':
    sys.exit(main())
