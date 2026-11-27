"ui";

// feedback-680 P33.1 / P33.2 device driver: formats every sample in <dir>/list.txt with the built-in editor's
// formatter (org.autojs.autojs.script.JsBeautifier, the class CodeEditor.beautifyCode uses) and appends one line per
// sample to <dir>/builtin-result.txt. Started by tools/feedback-680/p33_device_format.py with RunIntentActivity -e path.
// Works on release builds: the samples, the list and the results live on shared storage (all-files access is granted by
// the runner with appops). zh-CN: 用内置编辑器的格式化器 (JsBeautifier) 逐个格式化样本, 每个样本一行结果.

var DIR = '/sdcard/autojs6-p33';
var RESULT = DIR + '/builtin-result.txt';
var PROGRESS = DIR + '/builtin-progress.txt';
var OUT_DIR = DIR + '/out-builtin';
var TIMEOUT_MS = 15 * 60 * 1000;
var CHECK_LIMIT = 200 * 1024;

ui.layout(
    <frame id="root">
        <text id="status" text="p33 builtin" textSize="16sp" padding="16"/>
    </frame>
);

function append(line) {
    files.append(RESULT, line + '\n');
}

function strip(s) {
    return String(s).replace(/\s+/g, '');
}

function parses(src) {
    try {
        var env = new org.mozilla.javascript.CompilerEnvirons();
        env.setLanguageVersion(200);
        env.setRecordingComments(false);
        new org.mozilla.javascript.Parser(env).parse(src, 'p33', 1);
        return 'y';
    } catch (e) {
        return 'n';
    }
}

function describe(e) {
    var text;
    try {
        text = e.getClass().getName() + ': ' + e.getMessage();
        var frames = e.getStackTrace();
        var top = [];
        for (var i = 0; i < frames.length && top.length < 4; i++) {
            top.push(String(frames[i]));
        }
        var cause = e.getCause();
        if (cause && cause !== e) {
            text += ' | cause ' + cause.getClass().getName() + ': ' + cause.getMessage();
        }
        text += ' | at ' + top.join(' < ');
    } catch (err) {
        text = String(e);
    }
    return text.replace(/[\r\n\t]+/g, ' ').slice(0, 900);
}

var pm = context.getPackageManager();
var info = pm.getPackageInfo(context.getPackageName(), 0);
var names = files.read(DIR + '/list.txt').split('\n').map(function (s) {
    return s.trim();
}).filter(Boolean);

files.createWithDirs(OUT_DIR + '/.keep');
if (!files.exists(RESULT)) {
    files.write(RESULT, '');
    append('[env]');
    append('version: ' + info.versionName + ' (' + info.versionCode + ')');
    append('debuggable: ' + ((context.getApplicationInfo().flags & 2) !== 0));
    append('sdk: ' + android.os.Build.VERSION.SDK_INT);
    append('abi: ' + android.os.Build.SUPPORTED_ABIS[0]);
    append('max heap MB: ' + Math.round(java.lang.Runtime.getRuntime().maxMemory() / 1048576));
    append('[results]');
    append('# name\tstatus\tms\tin-bytes\tout-bytes\tnonws-same\tparse-before\tparse-after\tsame-text\terror');
}
append('[run] ' + new Date().toISOString() + ' samples ' + names.length);

var beautifier = new org.autojs.autojs.script.JsBeautifier(ui.root);
var watchdog = null;

function finish() {
    append('[done]');
    try {
        beautifier.shutdown();
    } catch (e) {
        // ignore
    }
    activity.finish();
    exit();
}

function runAt(index) {
    if (index >= names.length) {
        finish();
        return;
    }
    var name = names[index];
    var code = files.read(DIR + '/samples/' + name);
    var inBytes = new java.lang.String(code).getBytes('UTF-8').length;
    var t0 = Date.now();
    var settled = false;
    files.write(PROGRESS, name);
    ui.status.setText('p33 builtin ' + (index + 1) + '/' + names.length + ' ' + name);

    function settle(status, out, error) {
        if (settled) {
            return;
        }
        settled = true;
        clearTimeout(watchdog);
        var ms = Date.now() - t0;
        var cols = [name, status, ms, inBytes, '-', '-', '-', '-', '-', error || ''];
        if (out !== null && out !== undefined) {
            out = String(out);
            cols[4] = new java.lang.String(out).getBytes('UTF-8').length;
            cols[5] = strip(code) === strip(out);
            cols[8] = code === out;
            if (inBytes <= CHECK_LIMIT) {
                cols[6] = parses(code);
                cols[7] = parses(out);
                files.write(OUT_DIR + '/' + name, out);
            }
        }
        append(cols.join('\t'));
        if (status === 'timeout') {
            finish();
            return;
        }
        setTimeout(function () {
            runAt(index + 1);
        }, 50);
    }

    watchdog = setTimeout(function () {
        settle('timeout', null, 'no callback within ' + TIMEOUT_MS + ' ms');
    }, TIMEOUT_MS);

    beautifier.beautify(code, new org.autojs.autojs.script.JsBeautifier.Callback({
        onSuccess: function (result) {
            settle('ok', result, '');
        },
        onException: function (e) {
            settle('fail', null, describe(e));
        },
    }));
}

setTimeout(function () {
    runAt(0);
}, 300);
