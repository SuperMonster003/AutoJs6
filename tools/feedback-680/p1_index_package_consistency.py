"""PC check: the package facts in the plugin indexes agree with each other and with the published assets (feedback-680 T3).

Usage: py -3.12 -I tools/feedback-680/p1_index_package_consistency.py [--offline DIR] [--no-head] [--all-releases-head]

Before installing a download, Plugin Center compares the APK with what the index says it is: the size of the chosen
asset, then the package name of the entry and the versionCode of the release (PluginPackageVerifier). A wrong value in
the index would block a good download, so this script checks, for the official index and the third-party index:
  - every asset of every release: asset.packageName == entry.packageName, asset.versionCode == release.versionCode
    (both are measured from the APK by the index generator), size > 0
  - every asset of the latest release (all releases with --all-releases-head): the Content-Length of its download URL
    (HEAD, redirects followed) == asset.size
Indexes are fetched from raw.githubusercontent.com, or read from DIR/official.json and DIR/third.json with --offline.
Prints the counts and one line per mismatch (package name, version, field, values) and returns 1 when any is found.
zh-CN: PC 端检查: 插件索引里的包信息互相一致, 且与已发布的附件一致 (feedback-680 T3).
"""
import argparse
import hashlib
import json
import os
import pathlib
import re
import subprocess
import sys
import urllib.request

INDEXES = {
    'official': 'https://raw.githubusercontent.com/SuperMonster003/AutoJs6-Official-Plugins-Index/main/plugins.official.generated.json',
    'third': 'https://raw.githubusercontent.com/SuperMonster003/Auto.js-SDK-Plugins-Garage/main/plugins.generated.json',
}
USER_AGENT = 'AutoJs6-feedback-680-index-check'


def default_aapt2():
    sdk = os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT')
    props = pathlib.Path(__file__).resolve().parents[2] / 'local.properties'
    if not sdk and props.is_file():
        m = re.search(r'^sdk\.dir=(.*)$', props.read_text(encoding='utf-8'), re.M)
        sdk = m and m.group(1).strip().replace('\\:', ':').replace('\\\\', '\\')
    tools = sorted((pathlib.Path(sdk) / 'build-tools').iterdir(), key=lambda p: [int(x) for x in re.findall(r'\d+', p.name)]) if sdk else []
    for directory in reversed(tools):
        for exe in ('aapt2.exe', 'aapt2'):
            if (directory / exe).is_file():
                return directory / exe
    return None


def fetch_json(url):
    request = urllib.request.Request(url, headers={'User-Agent': USER_AGENT})
    with urllib.request.urlopen(request, timeout=60) as response:
        return json.loads(response.read().decode('utf-8'))


def head_length(url):
    request = urllib.request.Request(url, method='HEAD', headers={'User-Agent': USER_AGENT})
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            value = response.headers.get('Content-Length')
            return int(value) if value is not None else None, response.status
    except Exception as e:  # noqa: BLE001 - reported as a failure line
        return None, type(e).__name__


def items_of(index):
    if isinstance(index, list):
        return index
    return index.get('items') or index.get('plugins') or []


def latest(releases):
    return max(releases, key=lambda r: r.get('versionCode') or 0) if releases else None


def sha256_of(path):
    digest = hashlib.sha256()
    with open(path, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            digest.update(chunk)
    return digest.hexdigest()


def find_local_apks(directory):
    return {sha256_of(p): p for p in directory.rglob('*.apk')} if directory else {}


def badging(aapt2, apk):
    out = subprocess.run([str(aapt2), 'dump', 'badging', str(apk)], capture_output=True, text=True, encoding='utf-8',
                         errors='replace').stdout
    m = re.search(r"^package: name='([^']+)' versionCode='(\d+)'", out, re.M)
    return (m.group(1), int(m.group(2))) if m else (None, None)


def check(name, index, do_head, all_releases_head, local_apks, aapt2):
    problems = []
    unmeasured = []
    entries = items_of(index)
    assets_checked = heads = measured = 0
    for entry in entries:
        pkg = entry.get('packageName')
        releases = [r for r in entry.get('releases') or [] if isinstance(r, dict)]
        newest = latest(releases)
        for release in releases:
            vc = release.get('versionCode')
            label = '%s %s (%s)' % (pkg, release.get('versionName'), vc)
            for asset in release.get('assets') or []:
                if not str(asset.get('name', '')).lower().endswith('.apk'):
                    continue
                assets_checked += 1
                where = '%s %s' % (label, asset.get('name'))
                if asset.get('packageName') not in (None, pkg):
                    problems.append('%s packageName %s != entry %s' % (where, asset.get('packageName'), pkg))
                if asset.get('versionCode') not in (None, vc):
                    problems.append('%s versionCode %s != release %s' % (where, asset.get('versionCode'), vc))
                size = asset.get('size') or 0
                if size <= 0:
                    problems.append('%s size missing' % where)
                if do_head and (release is newest or all_releases_head) and size > 0:
                    url = asset.get('browser_download_url') or asset.get('downloadUrl') or asset.get('apkUrl')
                    length, status = head_length(url)
                    heads += 1
                    if length != size:
                        problems.append('%s Content-Length %s (status %s) != size %s' % (where, length, status, size))
            if not release.get('assets') and release.get('apkUrl'):
                # Hand-written releases (third-party index): apkUrl / apkSizeBytes / apkSha256, nothing measured.
                # zh-CN: 手写的发行版 (第三方索引): 只有 apkUrl / apkSizeBytes / apkSha256, 没有实测值.
                assets_checked += 1
                size = release.get('apkSizeBytes') or 0
                if size <= 0:
                    problems.append('%s apkSizeBytes missing' % label)
                local = local_apks.get(str(release.get('apkSha256', '')).lower())
                if local is None:
                    unmeasured.append(label)
                else:
                    measured += 1
                    actual_pkg, actual_vc = badging(aapt2, local)
                    if actual_pkg != pkg:
                        problems.append('%s APK packageName %s != entry %s' % (label, actual_pkg, pkg))
                    if actual_vc != vc:
                        problems.append('%s APK versionCode %s != release %s' % (label, actual_vc, vc))
                    if local.stat().st_size != size:
                        problems.append('%s local APK size %s != apkSizeBytes %s' % (label, local.stat().st_size, size))
                if do_head and (release is newest or all_releases_head) and size > 0:
                    length, status = head_length(release['apkUrl'])
                    heads += 1
                    if length != size:
                        problems.append('%s Content-Length %s (status %s) != apkSizeBytes %s' % (label, length, status, size))
    print('%s: entries=%d assets=%d head=%d measured-local=%d mismatches=%d' % (
        name, len(entries), assets_checked, heads, measured, len(problems)))
    for label in unmeasured:
        print('  NOTE %s: no local APK with the same sha256, packageName / versionCode not measured' % label)
    for line in problems:
        print('  FAIL %s' % line)
    return not problems


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--offline', type=pathlib.Path)
    parser.add_argument('--no-head', action='store_true')
    parser.add_argument('--all-releases-head', action='store_true')
    parser.add_argument('--local-apks', type=pathlib.Path,
                        help='directory searched (recursively) for APKs of hand-written releases, matched by sha256')
    parser.add_argument('--aapt2', type=pathlib.Path, help='aapt2 executable (default: newest build-tools of the SDK)')
    args = parser.parse_args()
    aapt2 = args.aapt2 or default_aapt2()
    local_apks = find_local_apks(args.local_apks)
    ok = True
    for name, url in INDEXES.items():
        if args.offline:
            index = json.loads((args.offline / ('%s.json' % name)).read_text(encoding='utf-8'))
        else:
            index = fetch_json(url)
        ok = check(name, index, not args.no_head, args.all_releases_head, local_apks, aapt2) and ok
    print('RESULT', 'PASS' if ok else 'FAIL')
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
