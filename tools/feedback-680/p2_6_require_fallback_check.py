"""feedback-680 P2.6 (Q17 = B) device check: a relative require from the top level of a project's main script is looked
up under the project root (require.root) first, then under the directory of the main script. The project has a
project.json with only name and main "/src/main.js", as in the report of F5.

Usage:
  py -3.12 -I tools/feedback-680/p2_6_require_fallback_check.py SERIAL [--keep-server]

Cases, each through the VS Code path (a project sent the way the extension sends it, run_project) and through a
local project run (the project folder in the host's files directory, started with ProjectLauncher like the run
button of the file manager):
  a. only src/core/Core.js: require('./core/Core.js') loads it (fallback) and require.resolve gives that file;
  b. both core/Core.js and src/core/Core.js: the project root wins;
  c. neither: the "Cannot find module" error lists both directories.

Prints PASS / FAIL per case and the key value (paths shown relative to the project directory).
Needs a debuggable host (run-as) and reuses devplugin_project_run.py (P2.1) for server mode and the extension peer.
"""
import argparse
import io
import json
import os
import re
import sys
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import devplugin_project_run as dev  # noqa: E402

PKG = dev.PKG
MARKER = 'AJ6P26'
LOCAL_DIR = 'files/f680-p26-local'
LOCAL_HELPER = 'files/f680-p26-launch.js'
REMOTE_IDS = {'a': 'feedback-680-p26-a', 'b': 'feedback-680-p26-b', 'c': 'feedback-680-p26-c'}

MAIN_SCRIPT = f"""
let tag = '{MARKER} %CASE%';
try {{
    let core = require('./core/Core.js');
    console.log(tag + ' loaded=' + core.where + ' resolved=' + require.resolve('./core/Core.js'));
}} catch (e) {{
    console.log(tag + ' error=' + e.message);
}}
"""

LAUNCH_SCRIPT = """
let dir = '/data/user/0/%PKG%/%DIR%';
new org.autojs.autojs.project.ProjectLauncher(dir).launch(org.autojs.autojs.AutoJs.getInstance().getScriptEngineService());
"""


def case_files(case):
    files = {
        'project.json': json.dumps({'name': f'p26-{case}', 'main': '/src/main.js'}),
        'src/main.js': MAIN_SCRIPT.replace('%CASE%', case),
    }
    if case in ('a', 'b'):
        files['src/core/Core.js'] = "module.exports = { where: 'main-dir' };\n"
    if case == 'b':
        files['core/Core.js'] = "module.exports = { where: 'root' };\n"
    return files


def archive(files):
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, 'w', zipfile.ZIP_DEFLATED) as zipped:
        for name, text in files.items():
            zipped.writestr(name, text)
    return buffer.getvalue()


def relative(text, project_dir):
    for prefix in (f'/data/user/0/{PKG}/', f'/data/data/{PKG}/'):
        text = text.replace(prefix + project_dir, '<proj>')
    return text


def verdict(case, line, project_dir):
    """PASS / FAIL and the shown value of one case. zh-CN: 单个用例的结论与显示值."""
    if not line:
        return False, 'no output'
    shown = relative(line.split(MARKER + f' {case} ', 1)[-1].strip(), project_dir)
    if case == 'a':
        ok = shown.startswith('loaded=main-dir ') and shown.endswith('resolved=<proj>/src/core/Core.js')
    elif case == 'b':
        ok = shown.startswith('loaded=root ') and shown.endswith('resolved=<proj>/core/Core.js')
    else:
        ok = "Cannot find module './core/Core.js' (from <proj> or <proj>/src)" in shown
    return ok, shown


def logcat_line(serial, case):
    lines = [l for l in dev.adb(serial, 'logcat', '-d', check=False).splitlines() if f'{MARKER} {case} ' in l]
    return lines[-1] if lines else None


def run_remote(serial, peer, failures):
    for case, project_id in REMOTE_IDS.items():
        peer.logs.clear()
        dev.adb(serial, 'logcat', '-c', check=False)
        dev.send_project(peer, project_id, f'p26-{case}', archive(case_files(case)))
        line = peer.wait_log(re.compile(MARKER + f' {case} '), 30) or logcat_line(serial, case)
        ok, shown = verdict(case, line, f'cache/remote_project/{dev.md5_of(project_id)}')
        print(f'VS Code run_project case {case}: {"PASS" if ok else "FAIL"} ({shown})')
        failures += not ok
    return failures


def run_local(serial, failures):
    for case in ('a', 'b', 'c'):
        dev.shell(serial, f'run-as {PKG} rm -rf {LOCAL_DIR}')
        for name, text in case_files(case).items():
            folder = os.path.dirname(name)
            target = f'{LOCAL_DIR}/{name}'
            mkdir = f'mkdir -p {LOCAL_DIR}/{folder} && ' if folder else f'mkdir -p {LOCAL_DIR} && '
            dev.adb(serial, 'shell', f'run-as {PKG} sh -c "{mkdir}cat > {target}"', stdin=text.encode(), check=False)
        script = LAUNCH_SCRIPT.replace('%PKG%', PKG).replace('%DIR%', LOCAL_DIR)
        dev.adb(serial, 'shell', f'run-as {PKG} sh -c "cat > {LOCAL_HELPER}"', stdin=script.encode(), check=False)
        dev.adb(serial, 'logcat', '-c', check=False)
        dev.shell(serial, f'am start -n {dev.RUN_INTENT} -e path /data/user/0/{PKG}/{LOCAL_HELPER}')
        line = dev.wait_for(lambda: logcat_line(serial, case), 20, 0.5)
        ok, shown = verdict(case, line, LOCAL_DIR)
        print(f'local project run case {case}: {"PASS" if ok else "FAIL"} ({shown})')
        failures += not ok
    return failures


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('serial')
    parser.add_argument('--keep-server', action='store_true')
    args = parser.parse_args()
    serial = args.serial
    failures = 0
    match = re.search(r'versionCode=(\d+)', dev.shell(serial, f'dumpsys package {PKG}'))
    print(f"device {serial}: API {dev.shell(serial, 'getprop ro.build.version.sdk').strip()}, "
          f"host versionCode {match.group(1) if match else '?'}")
    dev.shell(serial, f'am force-stop {PKG}')
    dev.bring_host_to_front(serial)
    try:
        failures = run_local(serial, failures)
    finally:
        dev.shell(serial, f'run-as {PKG} rm -rf {LOCAL_DIR} {LOCAL_HELPER}')

    started = dev.run_helper(serial, 'start')
    if not started or started.group(5) or started.group(2) != 'true':
        print(f"start server mode: FAIL {started.group(0) if started else 'no answer from the helper script'}")
        return 1
    started_here = started.group(1) == 'false'
    local_port = dev.adb(serial, 'forward', 'tcp:0', f'tcp:{dev.SERVER_PORT}').strip()
    peer = None
    try:
        peer = dev.Peer(int(local_port))
        peer.pump(3)
        if peer.hello is None:
            print('host hello: FAIL')
            failures += 1
        peer.send_json({'type': 'hello', 'data': {'extensionVersion': '0.0.0-p26-check', 'protocolVersion': 2,
                                                  'features': [], 'name': 'feedback-680 P2.6 check', 'platform': 'python'}})
        peer.pump(1)
        failures = run_remote(serial, peer, failures)
    finally:
        if peer is not None:
            peer.close()
        dev.adb(serial, 'forward', '--remove', f'tcp:{local_port}', check=False)
        if started_here and not args.keep_server:
            stopped = dev.run_helper(serial, 'stop', started.group(3))
            if not stopped or stopped.group(4) != 'false':
                print('stop server mode again: FAIL')
                failures += 1
        dirs = ' '.join(f'cache/remote_project/{dev.md5_of(i)}' for i in REMOTE_IDS.values())
        dev.shell(serial, f'run-as {PKG} rm -rf {dirs} {dev.HELPER_SCRIPT}')
        dev.shell(serial, 'input keyevent KEYCODE_HOME')
    print(f"P2.6 relative require fallback: {'PASS' if failures == 0 else f'FAIL ({failures})'}")
    return 0 if failures == 0 else 1


if __name__ == '__main__':
    sys.exit(main())
