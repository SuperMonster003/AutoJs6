"""feedback-680 P2.4 (F8) device check: tapping the text area of the code editor shows the soft keyboard, also after
the editor was left and opened again.

Usage:
  py -3.12 -I tools/feedback-680/f8_soft_keyboard_check.py SERIAL [--install DIR] [--engine native|ace ...]
      [--rounds N] [--ime-with-hard-keyboard]

Steps, per engine (default: native, then ace):
  1. switch the editor engine with a host script started through RunIntentActivity (the host keeps its preferences in
     memory, so the preference file cannot be edited from outside while a host process lives);
  2. open a probe script through EditIntentActivity, wait for the editor, and if the keyboard is already shown (Ace
     focuses itself), hide it with Back first;
  3. tap the middle of the text area and wait up to 5 s for the input method to be shown;
  4. Back (hides the keyboard), Back (leaves the editor), and repeat from 2 for --rounds rounds (default 2), so the
     second round is the "exit and enter again" case of the report.
At the end the engine preferences are set back to what they were and the probe files are removed.

  --install DIR             install the host APK for the device ABI from DIR/app/build/outputs/apk/app/debug first
                            (install -r -d; the installed host must accept the same signature).
  --ime-with-hard-keyboard  emulators with a hardware keyboard hide the soft keyboard unless the secure setting
                            show_ime_with_hard_keyboard is 1; set it for the run and put the old value back afterwards.

Needs a debuggable host (run-as is used for the probe files). Prints PASS / FAIL per step and the editor view that
was shown (CodeEditText for the native engine, Ace for the Ace engine).
"""
import argparse
import re
import subprocess
import sys
import time
from pathlib import Path

PKG = 'org.autojs.autojs6'
RUN_INTENT = f'{PKG}/org.autojs.autojs.external.open.RunIntentActivity'
EDIT_INTENT = f'{PKG}/org.autojs.autojs.external.open.EditIntentActivity'
EDIT_ACTIVITY = f'{PKG}/org.autojs.autojs.ui.edit.EditActivity'
PREFS = f'shared_prefs/{PKG}_preferences.xml'
ENGINE_KEY = 'key_$_editor_engine'
SELECTION_KEY = 'key_$_editor_engine_selection_mode'
ENGINE_SCRIPT = 'files/f8-engine.js'
PROBE_SCRIPT = 'files/f8-probe.js'
MARKER = 'AJ6F8'


def adb(serial, *args, check=True, timeout=300, stdin=None):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, input=stdin, timeout=timeout)
    out = (result.stdout or b'').decode('utf-8', 'replace').replace('\r', '')
    if check and result.returncode != 0:
        err = (result.stderr or b'').decode('utf-8', 'replace')
        raise SystemExit(f"adb {' '.join(args[:3])} failed: {(out + err).strip()[-400:]}")
    return out


def shell(serial, command):
    return adb(serial, 'shell', command, check=False)


def wait_for(predicate, timeout, interval=0.25):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        value = predicate()
        if value:
            return value
        time.sleep(interval)
    return None


def write_private(serial, path, text):
    adb(serial, 'shell', f'run-as {PKG} sh -c "mkdir -p files && cat > {path}"', stdin=text.encode(), check=False)


def launcher_activity(serial):
    out = shell(serial, f'cmd package resolve-activity --brief -a android.intent.action.MAIN '
                        f'-c android.intent.category.LAUNCHER {PKG}')
    lines = [line.strip() for line in out.splitlines() if '/' in line]
    return lines[-1] if lines else None


def bring_host_to_front(serial):
    activity = launcher_activity(serial)
    if activity:
        shell(serial, f'am start -W -n {activity}')
    else:
        shell(serial, f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1')
    time.sleep(2)


def resumed(serial):
    out = shell(serial, 'dumpsys activity activities')
    match = re.search(r'[Rr]esumedActivity[:=] ?ActivityRecord\{\S+ \S+ ([^\s}]+)', out)
    return match.group(1) if match else None


def ime_shown(serial):
    match = re.search(r'mInputShown=(\w+)', shell(serial, 'dumpsys input_method'))
    return bool(match) and match.group(1) == 'true'


def editor_view(serial):
    """The visible editor: CodeEditText (native engine) or Ace (its input bar is shown). zh-CN: 可见的编辑器视图."""
    top = shell(serial, 'dumpsys activity top')
    if re.search(r'\.CodeEditText\{\w+ V', top):
        return 'CodeEditText'
    if re.search(r'\{\w+ V\S* \S+ \S+ #\w+ app:id/ace_input_method_enhance_content\}', top):
        return 'Ace'
    return None


def read_engine_prefs(serial):
    xml = shell(serial, f'run-as {PKG} cat {PREFS}')
    values = {}
    for key in (ENGINE_KEY, SELECTION_KEY):
        match = re.search(r'<string name="' + re.escape(key) + r'">([^<]*)</string>', xml)
        values[key] = match.group(1) if match else None
    return values


def set_engine_prefs(serial, engine, selection, tag):
    def put(key, value):
        return f".remove('{key}')" if value is None else f".putString('{key}', '{value}')"
    script = (
        "let sp = android.preference.PreferenceManager.getDefaultSharedPreferences(context);\n"
        f"sp.edit(){put(ENGINE_KEY, engine)}{put(SELECTION_KEY, selection)}.commit();\n"
        f"console.log('{MARKER} {tag} ' + sp.getString('{ENGINE_KEY}', 'none'));\n"
    )
    write_private(serial, ENGINE_SCRIPT, script)
    adb(serial, 'logcat', '-c', check=False)
    shell(serial, f'am start -n {RUN_INTENT} -e path /data/user/0/{PKG}/{ENGINE_SCRIPT}')
    expected = f'{MARKER} {tag} {engine or "none"}'
    return bool(wait_for(lambda: expected in adb(serial, 'logcat', '-d', check=False), 20, 0.5))


def screen_size(serial):
    out = shell(serial, 'wm size')
    sizes = re.findall(r'(\d+)x(\d+)', out)
    width, height = map(int, sizes[-1])
    return width, height


def open_editor(serial):
    shell(serial, f'am start -W -a android.intent.action.VIEW -t application/x-javascript '
                  f'-d file:///data/user/0/{PKG}/{PROBE_SCRIPT} -n {EDIT_INTENT}')
    if not wait_for(lambda: resumed(serial) == EDIT_ACTIVITY, 20):
        return None
    return wait_for(lambda: editor_view(serial), 20, 0.5)


def leave_editor(serial):
    if ime_shown(serial):
        shell(serial, 'input keyevent KEYCODE_BACK')
        wait_for(lambda: not ime_shown(serial), 5)
    shell(serial, 'input keyevent KEYCODE_BACK')
    return bool(wait_for(lambda: resumed(serial) != EDIT_ACTIVITY, 10))


def check_engine(serial, engine, rounds, size):
    failures = 0
    selection = 'auto_ace' if engine == 'ace' else 'native_explicit'
    shell(serial, f'am force-stop {PKG}')
    bring_host_to_front(serial)
    if not set_engine_prefs(serial, engine, selection, 'engine'):
        print(f'[{engine}] set engine: FAIL (no confirmation from the host script)')
        return 1
    print(f'[{engine}] set engine: PASS')
    shell(serial, 'input keyevent KEYCODE_HOME')
    for index in range(1, rounds + 1):
        label = f'[{engine}] round {index}'
        view = open_editor(serial)
        if view is None:
            print(f'{label} open editor: FAIL')
            failures += 1
            break
        if engine == 'ace' and view != 'Ace':
            print(f'{label} open editor: SKIP, the editor shows {view} (Ace Editor plugin missing or disabled)')
            leave_editor(serial)
            return failures
        time.sleep(3 if view == 'Ace' else 1.5)
        shown_on_open = ime_shown(serial)
        if shown_on_open:
            shell(serial, 'input keyevent KEYCODE_BACK')
            wait_for(lambda: not ime_shown(serial), 5)
            time.sleep(0.5)
        top = resumed(serial)
        if top != EDIT_ACTIVITY:
            print(f'{label} keep editor after hiding the keyboard: FAIL (shown on open {shown_on_open}, resumed {top})')
            failures += 1
            break
        shell(serial, f'input tap {size[0] // 2} {int(size[1] * 0.4)}')
        shown = bool(wait_for(lambda: ime_shown(serial), 5))
        failures += 0 if shown else 1
        print(f"{label} tap shows keyboard: {'PASS' if shown else 'FAIL'} (view {view}, shown on open {shown_on_open})")
        left = leave_editor(serial)
        if not left:
            print(f'{label} leave editor: FAIL')
            failures += 1
            break
        time.sleep(1)
    return failures


def install(serial, root):
    app_dir = Path(root) / 'app/build/outputs/apk/app/debug'
    abi = shell(serial, 'getprop ro.product.cpu.abi').strip()
    apks = sorted(app_dir.glob(f'autojs6-v*-{abi}.apk')) or sorted(app_dir.glob('autojs6-v*-universal.apk'))
    if not apks:
        raise SystemExit(f'No host APK in {app_dir}')
    out = adb(serial, 'install', '-r', '-d', str(apks[-1]), check=False)
    print(f"install host ({apks[-1].name}): {'PASS' if 'Success' in out else 'FAIL ' + out.strip()[-200:]}")
    return 'Success' in out


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('serial')
    parser.add_argument('--install')
    parser.add_argument('--engine', action='append', choices=['native', 'ace'])
    parser.add_argument('--rounds', type=int, default=2)
    parser.add_argument('--ime-with-hard-keyboard', action='store_true')
    args = parser.parse_args()
    serial = args.serial
    if args.install and not install(serial, args.install):
        return 1
    match = re.search(r'versionCode=(\d+)', shell(serial, f'dumpsys package {PKG}'))
    sdk = shell(serial, 'getprop ro.build.version.sdk').strip()
    print(f"device {serial}: API {sdk}, host versionCode {match.group(1) if match else '?'}")
    if 'mWakefulness=Awake' not in shell(serial, 'dumpsys power'):
        shell(serial, 'input keyevent KEYCODE_WAKEUP')
    if 'isKeyguardShowing=true' in shell(serial, 'dumpsys window'):
        print('STOP: the device is locked; unlock it and run again')
        return 1
    hard_keyboard_before = shell(serial, 'settings get secure show_ime_with_hard_keyboard').strip()
    if args.ime_with_hard_keyboard:
        shell(serial, 'settings put secure show_ime_with_hard_keyboard 1')
    original = read_engine_prefs(serial)
    write_private(serial, PROBE_SCRIPT, ''.join(f'let line{i} = {i};\n' for i in range(40)))
    size = screen_size(serial)
    failures = 0
    try:
        for engine in args.engine or ['native', 'ace']:
            failures += check_engine(serial, engine, args.rounds, size)
    finally:
        shell(serial, f'am force-stop {PKG}')
        bring_host_to_front(serial)
        restored = set_engine_prefs(serial, original[ENGINE_KEY], original[SELECTION_KEY], 'restore')
        print(f"restore engine preferences ({original[ENGINE_KEY]} / {original[SELECTION_KEY]}): "
              f"{'PASS' if restored else 'FAIL'}")
        shell(serial, f'run-as {PKG} rm -f {ENGINE_SCRIPT} {PROBE_SCRIPT}')
        shell(serial, 'input keyevent KEYCODE_HOME')
        if args.ime_with_hard_keyboard:
            value = hard_keyboard_before if hard_keyboard_before not in ('', 'null') else None
            shell(serial, f'settings put secure show_ime_with_hard_keyboard {value}' if value
                  else 'settings delete secure show_ime_with_hard_keyboard')
    print(f"F8 soft keyboard: {'PASS' if failures == 0 else f'FAIL ({failures})'}")
    return 0 if failures == 0 else 1


if __name__ == '__main__':
    sys.exit(main())
