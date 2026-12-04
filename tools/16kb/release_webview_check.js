"ui";
// Release device check (release_device_check.py, step "webview"): a script WebView loads the documentation site.
// Run through RunIntentActivity; the result goes to webview-result.json next to this file, then the page closes.
var out = '/sdcard/Download/autojs6-release-check/webview-result.json';
var url = 'https://docs.autojs6.com/';
var started = Date.now();
var r = { url: url, done: false };

ui.layout(
    <vertical>
        <webview id="web" layout_width="match_parent" layout_height="match_parent" />
    </vertical>
);

function finish(extra) {
    Object.keys(extra).forEach(function (k) { r[k] = extra[k]; });
    r.ms = Date.now() - started;
    r.done = true;
    files.write(out, JSON.stringify(r));
    setTimeout(function () { ui.finish(); }, 500);
}

function snapshot() {
    return { progress: ui.web.getProgress(), title: String(ui.web.getTitle()), finalUrl: String(ui.web.getUrl()) };
}

var busy = false;
var timer = setInterval(function () {
    var s = snapshot();
    if (Date.now() - started > 60000) {
        clearInterval(timer);
        s.timeout = true;
        finish(s);
        return;
    }
    if (busy || s.progress < 100) return;
    busy = true;
    // The documentation site renders its content with JavaScript after the page itself has loaded.
    ui.web.evaluateJavascript('document.body ? document.body.innerText.length : -1', new android.webkit.ValueCallback({
        onReceiveValue: function (v) {
            busy = false;
            var n = Number(v);
            if (n > 500) {
                clearInterval(timer);
                s.textLength = n;
                finish(s);
            }
        },
    }));
}, 500);

ui.web.loadUrl(url);
