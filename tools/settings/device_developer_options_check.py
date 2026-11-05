"""Checks the developer options entry, its page and the plugin center cache cleaning on a device.

Usage: py -3.12 -I tools/settings/device_developer_options_check.py -s SERIAL [--apk HOST_DEBUG_APK] [--out DIR]

One script started through RunIntentActivity drives the host from its own process (no taps on the pages):
  settings        "Settings" shows the "Developer" category right before "About", holding only "Developer options";
                  the entry is clicked in process and must open DeveloperOptionsActivity.
  developer       the categories of the developer options page, in order, end with "Cache and reset", which starts
                  with "Clear plugin center cache"; the AI, mail and GitHub token entries are gone.
  dialog          clicking "Clear plugin center cache" shows the confirmation (screenshot, then cancelled with the
                  back key, nothing is cleared by the dialog).
  cache           PluginCenterCache.measure / clear / measure with two planted files in plugin_dl: the old one is
                  deleted, the one written just now is kept, the online index and installed metadata are gone.
  plugin-settings "Plugin center settings" ends the "Online plugin sources" category with "GitHub Token".
  plugin-center   the plugin center opens after the cleaning; whether it fetched the index again is reported.

With --apk the installed host is pulled first (md5 recorded), the given debug host is installed over it, and the
original is installed back at the end and compared by md5. The plugin center caches of the device stay cleared (they
are rebuilt on demand). Screenshots go to --out (default: tools/settings/__pycache__/); only results and key values are
printed. The screen must be on and unlocked; the script only checks and reports it.
"""
import argparse
import hashlib
import json
import pathlib
import re
import subprocess
import sys
import time
import uuid

HERE = pathlib.Path(__file__).resolve().parent
PACKAGE = "org.autojs.autojs6"
RUN_ACTIVITY = "org.autojs.autojs.external.open.RunIntentActivity"
DEVICE_DIR = "/sdcard/Download/aj6-devopts-check"
MARK = "AJ6DEVOPTS"
SCREENSHOT_STEPS = ("settings", "developer", "dialog", "plugin-settings", "plugin-center")

SCRIPT = r"""
var MARK = '__MARK__', RUN = '__RUN__', DIR = '__DIR__';
var R = Packages.org.autojs.autojs6.R;
var File = java.io.File;
var TimeUnit = java.util.concurrent.TimeUnit;
var app = context.getApplicationContext();
var resumed = new java.util.concurrent.ConcurrentHashMap();
var opened = [];
var allOk = true;

function say(obj) { console.log(MARK + ' ' + RUN + ' ' + JSON.stringify(obj)); }
function str(id) { return String(app.getString(id)); }

function waitGo(name) {
    var file = new File(DIR + '/go-' + name), end = Date.now() + 60000;
    while (Date.now() < end) {
        if (file.exists()) { file['delete'](); return; }
        sleep(200);
    }
    throw new Error('no go signal for ' + name);
}

function onUi(fn) {
    var box = { value: null, error: null }, latch = new java.util.concurrent.CountDownLatch(1);
    new android.os.Handler(android.os.Looper.getMainLooper()).post(new java.lang.Runnable({
        run: function () {
            try { box.value = fn(); } catch (e) { box.error = e; } finally { latch.countDown(); }
        },
    }));
    if (!latch.await(10, TimeUnit.SECONDS)) throw new Error('main thread timeout');
    if (box.error) throw box.error;
    return box.value;
}

function awaitResumed(simpleName) {
    var end = Date.now() + 10000;
    while (Date.now() < end) {
        var activity = resumed.get(simpleName);
        if (activity) { opened.push(activity); sleep(800); return activity; }
        sleep(100);
    }
    throw new Error(simpleName + ' was not resumed');
}

function open(className) {
    var simpleName = className.substring(className.lastIndexOf('.') + 1);
    resumed.remove(simpleName);
    var intent = new android.content.Intent();
    intent.setClassName(app.getPackageName(), className);
    intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP);
    app.startActivity(intent);
    return awaitResumed(simpleName);
}

function categories(screen) {
    var list = [];
    for (var i = 0; i < screen.getPreferenceCount(); i++) {
        var group = screen.getPreference(i), children = [];
        if (group instanceof androidx.preference.PreferenceGroup) {
            for (var j = 0; j < group.getPreferenceCount(); j++) {
                var child = group.getPreference(j);
                children.push({ key: String(child.getKey()), cls: String(child.getClass().getSimpleName()), visible: child.isVisible() });
            }
        }
        list.push({ title: String(group.getTitle()), visible: group.isVisible(), children: children });
    }
    return list;
}

function fragmentOf(activity, id) { return activity.getSupportFragmentManager().findFragmentById(id); }

function report(step, ok, values) {
    values.step = step;
    values.ok = !!ok;
    if (!ok) allOk = false;
    say(values);
}

function usage(list) {
    var result = {};
    for (var i = 0; i < list.size(); i++) {
        var item = list.get(i);
        result[String(item.getPart().name())] = { bytes: Number(item.getBytes()), kept: Number(item.getKeptBytes()) };
    }
    return result;
}

function plant(dir, name, size, ageMillis) {
    dir.mkdirs();
    var file = new File(dir, name), out = new java.io.FileOutputStream(file);
    try { out.write(java.lang.reflect.Array.newInstance(java.lang.Byte.TYPE, size)); } finally { out.close(); }
    file.setLastModified(java.lang.System.currentTimeMillis() - ageMillis);
    return file;
}

var callbacks = new android.app.Application.ActivityLifecycleCallbacks({
    onActivityCreated: function (activity, state) {},
    onActivityStarted: function (activity) {},
    onActivityResumed: function (activity) { resumed.put(String(activity.getClass().getSimpleName()), activity); },
    onActivityPaused: function (activity) {},
    onActivityStopped: function (activity) {},
    onActivitySaveInstanceState: function (activity, state) {},
    onActivityDestroyed: function (activity) {},
});
app.registerActivityLifecycleCallbacks(callbacks);

var downloads = new File(app.getCacheDir(), 'plugin_dl');
var oldFile = null, newFile = null;
try {
    oldFile = plant(downloads, 'aj6-devopts-old.bin', 1000, 10 * 60 * 1000);
    newFile = plant(downloads, 'aj6-devopts-new.bin', 500, 0);

    var settings = open('org.autojs.autojs.ui.settings.PreferencesActivity');
    var entry = onUi(function () {
        var fragment = fragmentOf(settings, R.id.fragment_preferences);
        var cats = categories(fragment.getPreferenceScreen());
        var key = str(R.string.key_developer_options), devIndex = -1, aboutIndex = -1;
        for (var i = 0; i < cats.length; i++) {
            if (cats[i].title === str(R.string.text_about)) aboutIndex = i;
            for (var j = 0; j < cats[i].children.length; j++) if (cats[i].children[j].key === key) devIndex = i;
        }
        var pref = fragment.findPreference(key);
        if (pref) fragment.scrollToPreference(pref);
        var dev = devIndex >= 0 ? cats[devIndex] : null;
        return {
            ok: !!pref && dev !== null && devIndex + 1 === aboutIndex && dev.title === str(R.string.text_developer)
                && dev.children.length === 1 && dev.visible && dev.children[0].visible,
            devIndex: devIndex, aboutIndex: aboutIndex, categories: cats.length,
            entryTitle: pref ? String(pref.getTitle()) : null,
        };
    });
    report('settings', entry.ok, { devIndex: entry.devIndex, aboutIndex: entry.aboutIndex, categories: entry.categories });
    waitGo('settings');

    resumed.remove('DeveloperOptionsActivity');
    onUi(function () { fragmentOf(settings, R.id.fragment_preferences).findPreference(str(R.string.key_developer_options)).performClick(); });
    var developer = awaitResumed('DeveloperOptionsActivity');
    var page = onUi(function () {
        var fragment = fragmentOf(developer, R.id.fragment_developer_options);
        var cats = categories(fragment.getPreferenceScreen());
        var expected = ['text_script_debugging', 'text_memory_diagnostics', 'text_diagnostic_reports', 'text_jar_compilation', 'text_updates', 'text_cache_and_reset']
            .map(function (name) { return str(R.string[name]); });
        var titles = cats.map(function (c) { return c.title; });
        var removed = ['AiSettingsPreference', 'MailSettingsPreference', 'GitHubTokenPreference'], leftovers = [];
        cats.forEach(function (c) { c.children.forEach(function (p) { if (removed.indexOf(p.cls) >= 0) leftovers.push(p.cls); }); });
        var last = cats[cats.length - 1];
        var clearKey = str(R.string.key_clear_plugin_center_cache);
        var pref = fragment.findPreference(clearKey);
        if (pref) fragment.scrollToPreference(pref);
        return {
            ok: titles.join('|') === expected.join('|') && leftovers.length === 0 && last.children.length > 0 && last.children[0].key === clearKey && !!pref,
            categories: cats.length, matched: titles.join('|') === expected.join('|'), leftovers: leftovers.length,
            lastFirst: last.children.length ? last.children[0].cls : null,
        };
    });
    report('developer', page.ok, { categories: page.categories, titlesMatch: page.matched, removedLeft: page.leftovers, cacheFirst: page.lastFirst });
    waitGo('developer');

    onUi(function () { fragmentOf(developer, R.id.fragment_developer_options).findPreference(str(R.string.key_clear_plugin_center_cache)).performClick(); });
    sleep(2500);
    report('dialog', oldFile.exists() && newFile.exists(), { plantedIntact: oldFile.exists() && newFile.exists() });
    waitGo('dialog');
    sleep(800);
    var intactAfterCancel = oldFile.exists() && newFile.exists();

    var Cache = org.autojs.autojs.core.plugin.center.PluginCenterCache.INSTANCE;
    var before = usage(Cache.measure(app, java.lang.System.currentTimeMillis()));
    var freed = Number(Cache.clear(app, java.lang.System.currentTimeMillis()));
    var after = usage(Cache.measure(app, java.lang.System.currentTimeMillis()));
    var cacheOk = intactAfterCancel && !oldFile.exists() && newFile.exists() && freed >= 1000
        && after.ONLINE_INDEX.bytes === 0 && after.INSTALLED_METADATA.bytes === 0 && after.DOWNLOADS.bytes === 0 && after.DOWNLOADS.kept >= 500;
    report('cache', cacheOk, {
        intactAfterCancel: intactAfterCancel, freed: freed,
        before: [before.ONLINE_INDEX.bytes, before.INSTALLED_METADATA.bytes, before.DOWNLOADS.bytes, before.DOWNLOADS.kept, before.IMAGES.bytes],
        after: [after.ONLINE_INDEX.bytes, after.INSTALLED_METADATA.bytes, after.DOWNLOADS.bytes, after.DOWNLOADS.kept, after.IMAGES.bytes],
        oldDeleted: !oldFile.exists(), newKept: newFile.exists(),
    });

    var pluginSettings = open('org.autojs.autojs.core.plugin.center.PluginCenterSettingsActivity');
    var source = onUi(function () {
        var fragment = fragmentOf(pluginSettings, R.id.fragment_plugin_center_settings);
        var cats = categories(fragment.getPreferenceScreen());
        var first = cats[0], lastChild = first.children[first.children.length - 1];
        var pref = fragment.findPreference(str(R.string.key_github_token));
        if (pref) fragment.scrollToPreference(pref);
        return { ok: first.title === str(R.string.text_plugin_online_source) && lastChild.cls === 'GitHubTokenPreference' && lastChild.visible, children: first.children.length, last: lastChild.cls };
    });
    report('plugin-settings', source.ok, { onlineSourceItems: source.children, last: source.last });
    waitGo('plugin-settings');

    open('org.autojs.autojs.core.plugin.center.PluginCenterActivity');
    sleep(6000);
    var reloaded = usage(Cache.measure(app, java.lang.System.currentTimeMillis()));
    report('plugin-center', true, { indexBytes: reloaded.ONLINE_INDEX.bytes, metadataBytes: reloaded.INSTALLED_METADATA.bytes });
    waitGo('plugin-center');
} catch (e) {
    allOk = false;
    say({ step: 'error', ok: false, message: String(e) });
} finally {
    app.unregisterActivityLifecycleCallbacks(callbacks);
    if (oldFile) oldFile['delete']();
    if (newFile) newFile['delete']();
    try { onUi(function () { opened.forEach(function (a) { if (!a.isFinishing()) a.finish(); }); }); } catch (ignored) {}
    say({ step: 'done', ok: allOk });
}
"""


def adb(serial, *args, check=False, timeout=120):
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8",
                          errors="replace", check=check, timeout=timeout)


def md5_local(path):
    return hashlib.md5(path.read_bytes()).hexdigest()


def md5_device(serial, path):
    out = adb(serial, "shell", "md5sum", path).stdout.split()
    return out[0] if out else ""


def installed_apk(serial):
    paths = [line[len("package:"):].strip() for line in adb(serial, "shell", "pm", "path", PACKAGE).stdout.splitlines()
             if line.startswith("package:")]
    if len(paths) != 1:
        sys.exit(f"expected one base.apk for {PACKAGE}, found {len(paths)}")
    return paths[0]


def version_code(serial):
    match = re.search(r"versionCode=(\d+)", adb(serial, "shell", "dumpsys", "package", PACKAGE).stdout)
    return match.group(1) if match else "?"


def install(serial, apk):
    result = adb(serial, "install", "-r", "-d", str(apk), timeout=300)
    if "Success" not in result.stdout:
        sys.exit(f"install failed: {(result.stdout + result.stderr).strip().splitlines()[-1:]}")


def screen_state(serial):
    power = adb(serial, "shell", "dumpsys", "power").stdout
    window = adb(serial, "shell", "dumpsys", "window").stdout
    awake = "mWakefulness=Awake" in power
    locked = bool(re.search(r"(mDreamingLockscreen=true|isKeyguardShowing=true|mShowingLockscreen=true|showing=true)", window))
    return awake, locked


def bring_host_to_front(serial):
    adb(serial, "shell", "am", "force-stop", PACKAGE)
    launcher = adb(serial, "shell", "cmd", "package", "resolve-activity", "--brief", PACKAGE).stdout.strip().splitlines()
    if launcher and "/" in launcher[-1]:
        adb(serial, "shell", "am", "start", "-n", launcher[-1].strip())
        time.sleep(3)


def marked(serial, run):
    out = adb(serial, "logcat", "-d", "-s", "GlobalConsole").stdout
    token = f"{MARK} {run} "
    return [line[line.find(token) + len(token):] for line in out.splitlines() if token in line]


def screenshot(serial, out_dir, step):
    out_dir.mkdir(parents=True, exist_ok=True)
    shot = out_dir / f"devopts-{serial}-{step}-{time.strftime('%H%M%S')}.png"
    with shot.open("wb") as f:
        subprocess.run(["adb", "-s", serial, "exec-out", "screencap", "-p"], stdout=f, check=True)
    return shot


def run_checks(serial, out_dir):
    run = uuid.uuid4().hex[:8]
    local = HERE / "__pycache__" / "aj6_devopts_check.js"
    local.parent.mkdir(exist_ok=True)
    local.write_text(SCRIPT.replace("__MARK__", MARK).replace("__RUN__", run).replace("__DIR__", DEVICE_DIR), encoding="utf-8")
    remote = f"{DEVICE_DIR}/aj6_devopts_check.js"
    adb(serial, "shell", "rm", "-rf", DEVICE_DIR)
    adb(serial, "shell", "mkdir", "-p", DEVICE_DIR, check=True)
    adb(serial, "push", str(local), remote, check=True)
    bring_host_to_front(serial)
    adb(serial, "shell", "am", "start", "-n", f"{PACKAGE}/{RUN_ACTIVITY}", "-e", "path", remote, check=True)

    seen, results, deadline = 0, {}, time.time() + 240
    try:
        while time.time() < deadline:
            time.sleep(0.5)
            lines = marked(serial, run)
            for line in lines[seen:]:
                data = json.loads(line)
                step = data.pop("step")
                ok = data.pop("ok")
                results[step] = ok
                if step == "done":
                    return all(results.values())
                print(f"{step}: {'PASS' if ok else 'FAIL'} {json.dumps(data, ensure_ascii=True)}")
                if step in SCREENSHOT_STEPS:
                    print(f"  screenshot: {screenshot(serial, out_dir, step)}")
                    if step == "dialog":
                        adb(serial, "shell", "input", "keyevent", "4")
                    adb(serial, "shell", "touch", f"{DEVICE_DIR}/go-{step}")
            seen = len(lines)
        print("timeout: no done mark")
        return False
    finally:
        adb(serial, "shell", "rm", "-rf", DEVICE_DIR)
        local.unlink(missing_ok=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--apk", type=pathlib.Path, help="debug host to install for the checks; the original is restored")
    parser.add_argument("--out", type=pathlib.Path, default=HERE / "__pycache__")
    args = parser.parse_args()
    s = args.serial

    awake, locked = screen_state(s)
    if not awake or locked:
        sys.exit(f"the screen is {'off' if not awake else 'locked'}; turn it on and unlock it, then run again")

    backup = None
    if args.apk:
        original = installed_apk(s)
        backup = args.out / f"host-backup-{s}-{version_code(s)}.apk"
        args.out.mkdir(parents=True, exist_ok=True)
        adb(s, "pull", original, str(backup), check=True, timeout=300)
        backup_md5 = md5_local(backup)
        if backup_md5 != md5_device(s, original):
            sys.exit("backup md5 differs from the installed host")
        print(f"backup: versionCode {version_code(s)}, md5 {backup_md5[:8]}")
        install(s, args.apk)
        print(f"installed: versionCode {version_code(s)}")
    try:
        ok = run_checks(s, args.out)
    finally:
        if backup:
            install(s, backup)
            restored = md5_device(s, installed_apk(s))
            print(f"restore: versionCode {version_code(s)}, md5 {'match' if restored == backup_md5 else 'MISMATCH'}")
            if restored == backup_md5:
                backup.unlink()
    print("result: PASS" if ok else "result: FAIL")
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
