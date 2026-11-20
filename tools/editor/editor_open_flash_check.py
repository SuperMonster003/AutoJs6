"""Device check for flashes while the code editor opens.

Background (2026-11-20, Xiaomi Pad 968e9f18): with a dark editor theme and the system in day mode, a light rectangle showed in
the code area for one slow frame (about 40 ms) on every opening of a file. The Ace editor plugin had been reinstalled while
AutoJs6 was running; every editor opened afterwards took that old plugin change for a new one, dropped its fresh Ace session
and attached a second one, whose view kept the colors of the plugin (light unless the system is in night mode) until the
theme arrived one frame later. Devices in night mode reloaded as well and only hid it.

Usage:
  py -3.12 -I tools/editor/editor_open_flash_check.py SERIAL [--tests] [--file NAME | --tap X,Y] [--replace-plugin]
        [--ffmpeg PATH] [--seconds N] [--keep DIR]

--tests           runs `EditorEnginePresentationDeviceTest` (needs the debuggable app build and its instrumentation package,
                  `:app:assembleAppDebug` and `:app:assembleAppDebugAndroidTest`, installed): before every frame the view of
                  the engine has the color of the editor theme, an editor opened after a plugin replacement keeps its
                  session, and a session reloaded in an open editor is themed from its first frame. The run ends the app
                  process, as every instrumentation run does.
--file NAME       records the screen while the row NAME of the file list on screen is tapped (the file manager of AutoJs6
                  has to show it), and looks for frames of the code area that leave the final color after the editor
                  appeared. --tap X,Y taps a point instead. The editor is left with BACK afterwards.
--replace-plugin  before the recording, installs the Ace editor plugin over itself (same APK), which is the state the flash
                  needed: a plugin change while AutoJs6 is running. Not for devices that ask on screen before an install.
--ffmpeg PATH     ffmpeg for the frame analysis (default: ffmpeg on PATH, or the environment variable FFMPEG).
--seconds N       length of the recording (default 8).
--keep DIR        keeps the recording in DIR.

The recording check needs contrast to mean something: a dark editor theme on a device in day mode (or a light one in night
mode). It prints the brightness of the first frame and of the editor, PASS when no frame left the editor color, or FAIL
with the time and length of every flash. Never prints file contents.
"""
import argparse
import os
import re
import statistics
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ElementTree

PKG = 'org.autojs.autojs6'
ACE = 'io.github.supermonster003.autojs6.plugin.ace.editor'
RUNNER = f'{PKG}.test/androidx.test.runner.AndroidJUnitRunner'
TEST_CLASS = 'org.autojs.autojs.ui.edit.EditorEnginePresentationDeviceTest'
REMOTE_VIDEO = '/data/local/tmp/aj6-editor-open-flash.mp4'
REMOTE_APK = '/data/local/tmp/aj6-editor-open-flash-ace.apk'
REMOTE_DUMP = '/data/local/tmp/aj6-editor-open-flash-window.xml'
# The center of the screen is code in both orientations: below the toolbar and the status row, above the symbol bars.
# zh-CN: 屏幕中部在横竖屏下都是代码区: 在工具栏与状态行之下, 符号栏之上.
CROP = 'crop=iw*0.6:ih*0.4:iw*0.2:ih*0.3'
NEAR = 12.0
FAR = 40.0


def adb(serial, *args, check=True, timeout=180):
    result = subprocess.run(['adb', '-s', serial, *args], capture_output=True, timeout=timeout)
    out = (result.stdout or b'').decode('utf-8', 'replace').replace('\r', '')
    if check and result.returncode != 0:
        err = (result.stderr or b'').decode('utf-8', 'replace')
        raise SystemExit(f"adb {' '.join(args[:3])} failed: {(out + err).strip()[-400:]}")
    return out


def shell(serial, command, timeout=180):
    return adb(serial, 'shell', command, check=False, timeout=timeout)


def installed(serial, package):
    return f'package:{package}' in shell(serial, f'pm list packages {package}').split()


def top_activity(serial):
    match = re.search(r'topResumedActivity=ActivityRecord\{\S+ \S+ (\S+)', shell(serial, 'dumpsys activity activities'))
    return match.group(1) if match else ''


def parse_instrument(output):
    """Results of `am instrument -r`: [(test, passed or None when skipped, first line of the failure)]."""
    results, current, stack = [], {}, []
    for line in output.split('\n'):
        if line.startswith('INSTRUMENTATION_STATUS: test='):
            current['test'] = line.split('=', 1)[1].strip()
        elif line.startswith('INSTRUMENTATION_STATUS: stack='):
            stack = [line.split('=', 1)[1].strip()]
        elif line.startswith('INSTRUMENTATION_STATUS_CODE:'):
            code = int(line.split(':', 1)[1].strip())
            test = current.get('test')
            if code in (0, -2, -3, -4) and test:
                detail = stack[0] if stack else ''
                if code in (-3, -4):
                    results.append((test, None, 'ignored' if code == -3 else 'assumption failed: ' + detail[:160]))
                else:
                    results.append((test, code == 0, detail[:400]))
                stack = []
            current = {} if code != 1 else current
    return results


def run_tests(serial):
    for package in (PKG, PKG + '.test'):
        if not installed(serial, package):
            print(f'FAIL {package} is not installed')
            return 1
    output = adb(serial, 'shell', f'am instrument -w -r -e class {TEST_CLASS} {RUNNER}', check=False, timeout=900)
    results = parse_instrument(output)
    failed = 0
    for test, ok, detail in results:
        if ok is None:
            print(f'SKIP {test}: {detail}')
        elif ok:
            print(f'PASS {test}')
        else:
            failed += 1
            print(f'FAIL {test}: {detail}')
    if not results:
        print('FAIL no test result: ' + output.strip()[-300:])
        failed += 1
    return failed


def replace_plugin(serial):
    """Installs the Ace editor plugin over itself, as an update would, while AutoJs6 keeps running."""
    paths = [line[len('package:'):] for line in shell(serial, f'pm path {ACE}').split() if line.startswith('package:')]
    if len(paths) != 1:
        print(f'FAIL the Ace editor plugin is not installed as one APK ({len(paths)} paths)')
        return False
    before = shell(serial, f'pidof {PKG}').strip()
    if not before:
        print('FAIL AutoJs6 is not running: start it and show the file list first')
        return False
    shell(serial, f'cp {paths[0]} {REMOTE_APK}')
    output = shell(serial, f'pm install -r {REMOTE_APK}', timeout=300)
    shell(serial, f'rm -f {REMOTE_APK}')
    if 'Success' not in output:
        print('FAIL the plugin was not installed over itself: ' + output.strip()[-200:])
        return False
    time.sleep(3)
    after = shell(serial, f'pidof {PKG}').strip()
    print(f"INFO plugin installed over itself, AutoJs6 process {'kept' if after == before else 'restarted (' + before + ' -> ' + after + ')'}")
    return after == before


def find_row(serial, name):
    shell(serial, f'uiautomator dump {REMOTE_DUMP}')
    xml = shell(serial, f'cat {REMOTE_DUMP}')
    shell(serial, f'rm -f {REMOTE_DUMP}')
    try:
        root = ElementTree.fromstring(xml[xml.index('<?xml'):])
    except (ValueError, ElementTree.ParseError):
        return None
    for node in root.iter('node'):
        if node.get('text') == name and node.get('package') == PKG:
            left, top, right, bottom = map(int, re.findall(r'-?\d+', node.get('bounds', '')))
            return (left + right) // 2, (top + bottom) // 2
    return None


def record_open(serial, point, seconds, video):
    shell(serial, f'rm -f {REMOTE_VIDEO}')
    recorder = subprocess.Popen(
        ['adb', '-s', serial, 'shell', f'screenrecord --bit-rate 24000000 --time-limit {seconds} {REMOTE_VIDEO}'],
        stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
    )
    time.sleep(3.0)
    shell(serial, f'input tap {point[0]} {point[1]}')
    recorder.wait(timeout=seconds + 30)
    time.sleep(0.5)
    pulled = subprocess.run(['adb', '-s', serial, 'pull', REMOTE_VIDEO, video], capture_output=True).returncode == 0
    shell(serial, f'rm -f {REMOTE_VIDEO}')
    return pulled


def frame_brightness(ffmpeg, video):
    """[(seconds, mean luma of the code area)] of every frame of the recording."""
    command = [
        ffmpeg, '-hide_banner', '-i', video,
        '-vf', f'{CROP},signalstats,metadata=print:key=lavfi.signalstats.YAVG:file=-',
        '-vsync', '0', '-f', 'null', '-',
    ]
    output = subprocess.run(command, capture_output=True, timeout=300).stdout.decode('utf-8', 'replace')
    frames, at = [], None
    for line in output.split('\n'):
        stamp = re.search(r'pts_time:([0-9.]+)', line)
        if stamp:
            at = float(stamp.group(1))
        value = re.search(r'YAVG=([0-9.]+)', line)
        if value and at is not None:
            frames.append((at, float(value.group(1))))
            at = None
    return frames


def find_flashes(frames, seconds):
    """The time the editor color first shows, that color, and the runs of frames that leave it afterwards.
    zh-CN: 编辑器颜色首次出现的时间, 该颜色, 以及此后离开该颜色的各段帧."""
    final = statistics.median(value for at, value in frames if at >= frames[-1][0] - 0.5)
    arrived = next((index for index, (_, value) in enumerate(frames) if abs(value - final) <= NEAR), None)
    if arrived is None:
        return None, final, []
    flashes, run = [], None
    for index in range(arrived, len(frames)):
        at, value = frames[index]
        until = frames[index + 1][0] if index + 1 < len(frames) else seconds
        if abs(value - final) > FAR:
            run = run or {'start': at, 'values': []}
            run['values'].append(value)
            run['end'] = until
        elif run:
            flashes.append(run)
            run = None
    if run:
        flashes.append(run)
    return frames[arrived][0], final, flashes


def run_recording(serial, args):
    ffmpeg = args.ffmpeg or os.environ.get('FFMPEG') or 'ffmpeg'
    if top_activity(serial) != f'{PKG}/org.autojs.autojs.ui.main.MainActivity':
        print('FAIL the file list of AutoJs6 is not on screen: ' + (top_activity(serial) or 'unknown'))
        return 1
    if args.replace_plugin and not replace_plugin(serial):
        return 1
    if args.tap:
        point = tuple(int(part) for part in args.tap.split(','))
    else:
        point = find_row(serial, args.file)
        if not point:
            print('FAIL the file list on screen has no row with that name')
            return 1
    with tempfile.TemporaryDirectory() as temporary:
        video = os.path.join(args.keep or temporary, f'editor-open-{serial}-{time.strftime("%H%M%S")}.mp4')
        if args.keep:
            os.makedirs(args.keep, exist_ok=True)
        pulled = record_open(serial, point, args.seconds, video)
        opened = top_activity(serial).endswith('.ui.edit.EditActivity')
        if opened:
            shell(serial, 'input keyevent BACK')
        if not pulled or not opened:
            print('FAIL ' + ('the tap did not open the editor' if pulled else 'no recording'))
            return 1
        frames = frame_brightness(ffmpeg, video)
    if len(frames) < 10:
        print(f'FAIL the recording has {len(frames)} frames (ffmpeg: {ffmpeg})')
        return 1
    arrived, final, flashes = find_flashes(frames, float(args.seconds))
    print(f'INFO brightness: first frame {frames[0][1]:.0f}, editor {final:.0f}; {len(frames)} frames')
    if arrived is None:
        print('FAIL the code area never reached its final color')
        return 1
    if not flashes:
        print(f'PASS no flash after the editor appeared at {arrived:.2f} s')
        return 0
    for flash in flashes:
        print(
            f"FAIL flash {1000 * (flash['start'] - arrived):.0f} ms after the editor appeared, "
            f"{1000 * (flash['end'] - flash['start']):.0f} ms long, brightness {statistics.mean(flash['values']):.0f}"
        )
    return 1


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('serial')
    parser.add_argument('--tests', action='store_true')
    parser.add_argument('--file')
    parser.add_argument('--tap')
    parser.add_argument('--replace-plugin', action='store_true')
    parser.add_argument('--ffmpeg')
    parser.add_argument('--seconds', type=int, default=8)
    parser.add_argument('--keep')
    args = parser.parse_args()
    if args.tap and not re.fullmatch(r'\d+,\d+', args.tap):
        raise SystemExit('--tap: X,Y in pixels')
    if not (args.tests or args.file or args.tap):
        raise SystemExit('nothing to do: give --tests, --file NAME or --tap X,Y')
    failed = 0
    if args.file or args.tap:
        failed += run_recording(args.serial, args)
    if args.tests:
        failed += run_tests(args.serial)
    return 1 if failed else 0


if __name__ == '__main__':
    sys.exit(main())
