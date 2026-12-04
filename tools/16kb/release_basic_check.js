// Release device check (release_device_check.py, step "basic"): basic script items on the installed host.
// Run through RunIntentActivity; the result goes to basic-result.json next to this file.
var dir = '/sdcard/Download/autojs6-release-check';
var out = dir + '/basic-result.json';
var r = { items: {} };
function item(name, fn) {
    try {
        var v = fn();
        r.items[name] = { ok: true, value: v };
    } catch (e) {
        r.items[name] = { ok: false, error: String(e).slice(0, 300) };
    }
}
item('device', function () { return device.sdkInt + ' ' + device.brand + ' ' + device.model; });
item('app', function () { return app.versionName + ' (' + app.versionCode + ')'; });
item('files', function () {
    var p = dir + '/tmp.txt';
    files.write(p, 'hello release');
    var t = files.read(p);
    files.remove(p);
    if (t !== 'hello release') throw new Error('read back ' + t);
    return t.length;
});
item('es6-class', function () {
    class A { constructor(x) { this.x = x; } get twice() { return this.x * 2; } }
    class B extends A { get twice() { return super.twice + 1; } }
    var v = new B(3).twice;
    if (v !== 7) throw new Error('got ' + v);
    return v;
});
item('template-destructure', function () {
    var { a, b: [c, d] } = { a: 1, b: [2, 3] };
    var s = `${a}-${c}-${d}`;
    if (s !== '1-2-3') throw new Error('got ' + s);
    return s;
});
item('java-interop', function () {
    var s = String(new java.lang.StringBuilder('ab').reverse());
    if (s !== 'ba') throw new Error('got ' + s);
    return s;
});
item('https-github-raw', function () {
    var res = http.get('https://raw.githubusercontent.com/SuperMonster003/AutoJs6/master/version.properties');
    var body = res.body.string();
    if (res.statusCode !== 200) throw new Error('status ' + res.statusCode);
    var m = /VERSION_BUILD=(\d+)/.exec(body);
    return 'status 200, VERSION_BUILD ' + (m ? m[1] : '?');
});
item('https-github-io', function () {
    var res = http.get('https://supermonster003.github.io/AutoJs6-Documentation/');
    if (res.statusCode !== 200) throw new Error('status ' + res.statusCode);
    return 'status 200';
});
async function later() { await new Promise(function (resolve) { setTimeout(resolve, 200); }); return 'async ok'; }
later().then(function (v) {
    r.items['async-await'] = { ok: v === 'async ok', value: v };
}, function (e) {
    r.items['async-await'] = { ok: false, error: String(e).slice(0, 300) };
}).then(function () {
    r.failed = Object.keys(r.items).filter(function (k) { return !r.items[k].ok; });
    r.done = true;
    files.write(out, JSON.stringify(r));
});
