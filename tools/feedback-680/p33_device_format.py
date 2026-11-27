"""feedback-680 P33.1 / P33.2 device runner: formats the P33 samples with the built-in editor's formatter (JsBeautifier)
or with the Ace editor plugin's formatter (ace/ext/beautify in a WebView) and prints one line per sample.

Usage:
  py -3.12 -I tools/feedback-680/p33_device_format.py SERIAL --label NAME [--engine builtin|ace]
      [--host-apk APK [--uninstall-first]] [--samples DIR] [--large DIR] [--only NAME,...]
      [--ace-repo DIR --ace-ref REF] [--out DIR] [--timeout SEC] [--keep]

  --host-apk APK      install this AutoJs6 APK first (adb install -r -d). Works with release builds: the driver, the
                      samples and the results go to /sdcard/autojs6-p33, all-files access is granted with appops.
  --uninstall-first   uninstall AutoJs6 before installing (emulators only; needed when the signature differs).
  --samples DIR       small samples (default tools/feedback-680/p33-samples, made by p33_format_samples.py).
  --large DIR         large samples made by p33_format_samples.py --large-out DIR (optional).
  --only LIST         run only these sample file names (comma separated).
  --engine            builtin (default): org.autojs.autojs.script.JsBeautifier, the class the built-in editor uses.
                      ace: ace.js, mode-javascript.js and ext-beautify.js taken from --ace-repo at --ace-ref (the
                      released tag of AutoJs6-Plugin-Ace-Editor), the same call as the plugin's bridge.
  --timeout SEC       overall time limit (default 3600).

When AutoJs6 dies during a sample (for example OutOfMemoryError on the formatter thread), the sample is recorded as
"crash" with the first lines of the crash log and the runner starts AutoJs6 again with the remaining samples. The full
result file and the formatted outputs of the small samples go to DIR/<label>-<engine>/. Nothing on the screen is tapped.

zh-CN: feedback-680 P33 设备脚本: 用内置编辑器的格式化器 (JsBeautifier) 或 Ace 编辑器插件的格式化器 (WebView 里的
ace/ext/beautify) 格式化 P33 样本, 每个样本输出一行. 支持 release 构建 (脚本, 样本与结果放在 /sdcard/autojs6-p33, 用
appops 授予所有文件访问权限). 某个样本让 AutoJs6 崩溃时记为 crash 并附崩溃日志开头, 然后用剩下的样本重新启动. 不点击屏幕.
"""
import argparse
import subprocess
import sys
import tempfile
import time
from pathlib import Path

PKG = 'org.autojs.autojs6'
RUN_INTENT = f'{PKG}/org.autojs.autojs.external.open.RunIntentActivity'
HERE = Path(__file__).resolve().parent
REMOTE = '/sdcard/autojs6-p33'
DRIVERS = {
    'builtin': ('p33-format-builtin.js', 'builtin-result.txt', 'builtin-progress.txt', 'out-builtin'),
    'ace': ('p33-format-ace.js', 'ace-result.txt', 'ace-progress.txt', 'out-ace'),
}
ACE_DIR = 'app/src/main/assets/editor/ace-builds-1.44.0/src-min-noconflict'
ACE_FILES = ['ace.js', 'mode-javascript.js', 'ext-beautify.js']


def adb(serial, *args, check=True, timeout=600):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, timeout=timeout)
    out = (result.stdout or b'').decode('utf-8', 'replace').replace('\r', '')
    if check and result.returncode != 0:
        err = (result.stderr or b'').decode('utf-8', 'replace')
        raise SystemExit(f"adb {' '.join(args[:3])} failed: {(out + err).strip()[-300:]}")
    return out


def shell(serial, command, timeout=120):
    return adb(serial, 'shell', command, check=False, timeout=timeout)


def install(serial, apk, uninstall_first):
    if uninstall_first:
        if not serial.startswith('emulator-'):
            raise SystemExit('--uninstall-first is for emulators only')
        print(f"uninstall {PKG}: {shell(serial, f'pm uninstall {PKG}').strip()}")
    out = adb(serial, 'install', '-r', '-d', str(apk), check=False)
    ok = 'Success' in out
    print(f"install {Path(apk).name}: {'PASS' if ok else 'FAIL'} {out.strip()[-160:]}")
    if not ok:
        raise SystemExit(1)


def bring_host_to_front(serial):
    out = shell(serial, 'cmd package query-activities --brief -a android.intent.action.MAIN '
                        f'-c android.intent.category.LAUNCHER {PKG}')
    lines = [line.strip() for line in out.splitlines()
             if line.strip().startswith(f'{PKG}/') and 'leakcanary' not in line]
    shell(serial, f'am start -W -n {lines[-1]}' if lines else f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1')
    time.sleep(3)


def host_version(serial):
    out = shell(serial, f'dumpsys package {PKG}')
    name = next((line.split('=', 1)[1] for line in out.split() if line.startswith('versionName=')), '-')
    code = next((line.split('=', 1)[1] for line in out.split() if line.startswith('versionCode=')), '-')
    return f'{name} ({code})'


def crash_summary(serial):
    log = shell(serial, 'logcat -d -b crash')
    lines = [line.strip() for line in log.splitlines() if line.strip()]
    picked = []
    for i, line in enumerate(lines):
        if 'FATAL EXCEPTION' in line:
            picked = [l.split(': ', 1)[-1] for l in lines[i:i + 4]]
    return ' | '.join(picked)[:900] if picked else 'process died (no crash log)'


def alive(serial):
    return bool(shell(serial, f'pidof {PKG}').strip())


def parse_results(text):
    done = {}
    for line in text.splitlines():
        if line and not line.startswith(('#', '[')) and '\t' in line:
            cols = line.split('\t')
            done[cols[0]] = cols
    return done


def stage_ace(repo, ref, target):
    commit = subprocess.run(['git', '-C', str(repo), 'rev-parse', '--short', f'{ref}^{{commit}}'],
                            capture_output=True, text=True, check=True).stdout.strip()
    for name in ACE_FILES:
        data = subprocess.run(['git', '-C', str(repo), 'show', f'{ref}:{ACE_DIR}/{name}'],
                              capture_output=True, check=True).stdout
        (target / name).write_bytes(data)
    (target / 'VERSION.txt').write_text(f'AutoJs6-Plugin-Ace-Editor {ref} ({commit}), ace-builds 1.44.0\n',
                                        encoding='utf-8')
    return commit


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('serial')
    ap.add_argument('--label', required=True)
    ap.add_argument('--engine', choices=sorted(DRIVERS), default='builtin')
    ap.add_argument('--host-apk')
    ap.add_argument('--uninstall-first', action='store_true')
    ap.add_argument('--samples', default=str(HERE / 'p33-samples'))
    ap.add_argument('--large')
    ap.add_argument('--only')
    ap.add_argument('--ace-repo', default='D:/idea-projects/AutoJs6-Plugin-Ace-Editor')
    ap.add_argument('--ace-ref', default='v2.50.0')
    ap.add_argument('--out', default='.')
    ap.add_argument('--timeout', type=int, default=3600)
    ap.add_argument('--keep', action='store_true')
    args = ap.parse_args()
    serial = args.serial
    driver, result_name, progress_name, out_name = DRIVERS[args.engine]

    if args.host_apk:
        install(serial, args.host_apk, args.uninstall_first)
    shell(serial, f'appops set --uid {PKG} MANAGE_EXTERNAL_STORAGE allow')
    for permission in ('READ_EXTERNAL_STORAGE', 'WRITE_EXTERNAL_STORAGE'):
        shell(serial, f'pm grant {PKG} android.permission.{permission}')
    print(f'host: {host_version(serial)}')

    sample_files = sorted(Path(args.samples).glob('*.js'))
    if args.large:
        sample_files += sorted(Path(args.large).glob('*.js'))
    if args.only:
        wanted = [s.strip() for s in args.only.split(',') if s.strip()]
        sample_files = [p for p in sample_files if p.name in wanted]
    names = [p.name for p in sample_files]
    if not names:
        raise SystemExit('no samples')

    shell(serial, f'rm -rf {REMOTE} && mkdir -p {REMOTE}/samples')
    for p in sample_files:
        adb(serial, 'push', str(p), f'{REMOTE}/samples/{p.name}')
    adb(serial, 'push', str(HERE / driver), f'{REMOTE}/{driver}')
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        if args.engine == 'ace':
            ace_dir = tmp / 'ace'
            ace_dir.mkdir()
            commit = stage_ace(args.ace_repo, args.ace_ref, ace_dir)
            print(f'ace: {args.ace_ref} ({commit})')
            shell(serial, f'mkdir -p {REMOTE}/ace')
            for f in ace_dir.iterdir():
                adb(serial, 'push', str(f), f'{REMOTE}/ace/{f.name}')

        deadline = time.time() + args.timeout
        crashes = {}
        while True:
            done = parse_results(shell(serial, f'cat {REMOTE}/{result_name} 2>/dev/null'))
            remaining = [n for n in names if n not in done and n not in crashes]
            if not remaining or time.time() > deadline:
                break
            list_file = tmp / 'list.txt'
            list_file.write_text('\n'.join(remaining) + '\n', encoding='utf-8')
            adb(serial, 'push', str(list_file), f'{REMOTE}/list.txt')
            shell(serial, f'rm -f {REMOTE}/{progress_name}')
            shell(serial, f'am force-stop {PKG}')
            shell(serial, 'logcat -b crash -c')
            bring_host_to_front(serial)
            shell(serial, f'am start -n {RUN_INTENT} -e path {REMOTE}/{driver}')
            dead_checks = 0
            while time.time() < deadline:
                time.sleep(3)
                text = shell(serial, f'cat {REMOTE}/{result_name} 2>/dev/null')
                if text.rstrip().endswith('[done]') and text.count('[done]') >= text.count('[run]') > 0:
                    break
                if alive(serial):
                    dead_checks = 0
                    continue
                dead_checks += 1
                if dead_checks >= 2:
                    current = shell(serial, f'cat {REMOTE}/{progress_name} 2>/dev/null').strip()
                    summary = crash_summary(serial)
                    if current and current not in parse_results(text):
                        crashes[current] = summary
                        size = next((p.stat().st_size for p in sample_files if p.name == current), '-')
                        shell(serial, f"echo '{current}\tcrash\t-\t{size}\t-\t-\t-\t-\t-\t"
                                      f"{summary.replace(chr(39), '')}' >> {REMOTE}/{result_name}")
                    else:
                        crashes['?'] = summary
                    break
            if '?' in crashes:
                print(f"AutoJs6 died before the driver started: {crashes['?']}")
                break

        local = Path(args.out) / f'{args.label}-{args.engine}'
        local.mkdir(parents=True, exist_ok=True)
        adb(serial, 'pull', f'{REMOTE}/{result_name}', str(local / result_name), check=False)
        adb(serial, 'pull', f'{REMOTE}/{out_name}/.', str(local / out_name), check=False)

    text = (local / result_name).read_text(encoding='utf-8') if (local / result_name).exists() else ''
    results = parse_results(text)
    for line in text.splitlines():
        if line.startswith(('version:', 'debuggable:', 'sdk:', 'max heap MB:', 'webview:', 'ace:', 'ace loaded:')):
            print(f'  {line}')
    failed = 0
    for name in names:
        cols = results.get(name)
        if not cols:
            print(f'{name}: MISSING')
            failed += 1
            continue
        status, ms, in_bytes, out_bytes, nonws, before, after = cols[1:8]
        error = cols[9] if len(cols) > 9 else ''
        broken = status == 'ok' and (nonws == 'false' or (before == 'y' and after == 'n'))
        failed += status != 'ok' or broken
        detail = f'nonws-same={nonws} parse {before}->{after}' if status == 'ok' else error[:220]
        print(f"{name}: {status.upper()}{' (output breaks the code)' if broken else ''} {ms} ms "
              f"in={in_bytes} out={out_bytes} {detail}")
    print(f'samples: {len(names)}, not ok or broken output: {failed}, results in {local}')
    if not args.keep:
        shell(serial, f'rm -rf {REMOTE}')
    return 0


if __name__ == '__main__':
    sys.exit(main())
