"ui";

// feedback-680 P33.1 device driver for the Ace editor plugin's formatter: loads the plugin's Ace build (ace.js,
// mode-javascript.js, ext-beautify.js, pushed to <dir>/ace by tools/feedback-680/p33_device_format.py from the plugin's
// release tag) into a WebView and runs the same call the plugin's bridge makes (autojs6_ace_bridge.js beautify():
// ace.require("ace/ext/beautify").beautify(session)) on every sample in <dir>/list.txt. One line per sample goes to
// <dir>/ace-result.txt. zh-CN: 在 WebView 里用 Ace 插件的 ext/beautify 逐个格式化样本, 每个样本一行结果.

var DIR = '/sdcard/autojs6-p33';
var RESULT = DIR + '/ace-result.txt';
var PROGRESS = DIR + '/ace-progress.txt';
var OUT_DIR = DIR + '/out-ace';
var TIMEOUT_MS = 15 * 60 * 1000;
var CHECK_LIMIT = 200 * 1024;

ui.layout(
    <vertical id="root">
        <text id="status" text="p33 ace" textSize="16sp" padding="16"/>
        <frame id="holder" layout_weight="1"/>
    </vertical>
);

function append(line) {
    files.append(RESULT, line + '\n');
}

var web = new android.webkit.WebView(activity);
web.getSettings().setJavaScriptEnabled(true);
ui.holder.addView(web, new android.widget.FrameLayout.LayoutParams(-1, -1));
web.loadDataWithBaseURL('https://p33.invalid/', '<!doctype html><html><body><div id="e"></div></body></html>',
    'text/html', 'utf-8', null);

var names = files.read(DIR + '/list.txt').split('\n').map(function (s) {
    return s.trim();
}).filter(Boolean);
files.createWithDirs(OUT_DIR + '/.keep');

if (!files.exists(RESULT)) {
    files.write(RESULT, '');
    var webViewPackage = android.webkit.WebView.getCurrentWebViewPackage();
    append('[env]');
    append('webview: ' + (webViewPackage ? webViewPackage.packageName + ' ' + webViewPackage.versionName : '-'));
    append('ace: ' + files.read(DIR + '/ace/VERSION.txt').trim());
    append('sdk: ' + android.os.Build.VERSION.SDK_INT);
    append('[results]');
    append('# name\tstatus\tms\tin-bytes\tout-bytes\tnonws-same\tparse-before\tparse-after\tsame-text\terror');
}
append('[run] ' + new Date().toISOString() + ' samples ' + names.length);

// Runs inside the WebView. %CODE% is replaced with a JSON string literal of the sample.
var PROBE = [
    '(function () {',
    '  var code = %CODE%;',
    '  var limit = %LIMIT%;',
    '  function strip(s) { return String(s).replace(/\\s+/g, ""); }',
    '  function parses(s) { try { new Function(s); return "y"; } catch (e) { return "n"; } }',
    '  var t0 = performance.now();',
    '  try {',
    '    var EditSession = ace.require("ace/edit_session").EditSession;',
    '    var Mode = ace.require("ace/mode/javascript").Mode;',
    '    var session = new EditSession(code);',
    '    session.setUseWorker(false);',
    '    session.setMode(new Mode());',
    '    session.setTabSize(4);',
    '    session.setUseSoftTabs(true);',
    '    ace.require("ace/ext/beautify").beautify(session);',
    '    var out = session.getValue();',
    '    var ms = Math.round(performance.now() - t0);',
    '    var r = { status: "ok", ms: ms, outBytes: new Blob([out]).size, nonws: strip(code) === strip(out),',
    '      same: code === out };',
    '    if (code.length <= limit) { r.before = parses(code); r.after = parses(out); r.out = out; }',
    '    return JSON.stringify(r);',
    '  } catch (e) {',
    '    return JSON.stringify({ status: "fail", ms: Math.round(performance.now() - t0),',
    '      error: String(e && e.stack ? e.stack : e).slice(0, 900) });',
    '  }',
    '})()',
].join('\n');

function evaluate(script, callback) {
    web.evaluateJavascript(script, new android.webkit.ValueCallback({
        onReceiveValue: function (value) {
            callback(value === null ? null : String(value));
        },
    }));
}

var watchdog = null;

function finish() {
    append('[done]');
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
    var settled = false;
    var t0 = Date.now();
    files.write(PROGRESS, name);
    ui.status.setText('p33 ace ' + (index + 1) + '/' + names.length + ' ' + name);

    function settle(cols) {
        if (settled) {
            return;
        }
        settled = true;
        clearTimeout(watchdog);
        append(cols.join('\t'));
        if (cols[1] === 'timeout') {
            finish();
            return;
        }
        setTimeout(function () {
            runAt(index + 1);
        }, 50);
    }

    watchdog = setTimeout(function () {
        settle([name, 'timeout', Date.now() - t0, inBytes, '-', '-', '-', '-', '-', 'no result within ' + TIMEOUT_MS + ' ms']);
    }, TIMEOUT_MS);

    var script = PROBE.replace('%LIMIT%', String(CHECK_LIMIT)).replace('%CODE%', function () {
        return JSON.stringify(code);
    });
    evaluate(script, function (value) {
        var r;
        try {
            r = JSON.parse(JSON.parse(value));
        } catch (e) {
            settle([name, 'fail', Date.now() - t0, inBytes, '-', '-', '-', '-', '-',
                'unreadable result: ' + String(value).slice(0, 200)]);
            return;
        }
        if (r.out !== undefined) {
            files.write(OUT_DIR + '/' + name, r.out);
        }
        settle([name, r.status, r.ms, inBytes, r.outBytes === undefined ? '-' : r.outBytes,
            r.nonws === undefined ? '-' : r.nonws, r.before || '-', r.after || '-',
            r.same === undefined ? '-' : r.same, (r.error || '').replace(/[\r\n\t]+/g, ' ')]);
    });
}

setTimeout(function () {
    var lib = ['ace.js', 'mode-javascript.js', 'ext-beautify.js'].map(function (f) {
        return files.read(DIR + '/ace/' + f);
    }).join('\n;\n');
    evaluate(lib + '\n;typeof ace === "object" && typeof ace.require("ace/ext/beautify").beautify', function (value) {
        append('ace loaded: ' + value);
        if (value !== '"function"') {
            finish();
            return;
        }
        runAt(0);
    });
}, 1500);
