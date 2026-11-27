// Probe of docs/inrt-slim/ROADMAP.md P6.25 (Rhino): the camera, gallery, terminal, yolo, installer and plugins.tools
// modules of a packaged app are the placeholders of ScriptModulePlaceholders. Every case calls one member and prints one
// logcat line `P625 {"id", "kind", "detail"}` (kind: return / resolve / throw / reject / pending); the driver
// (packaged_modules_check.py) compares it with the expected outcome. `P625 DONE` ends the run.
// zh-CN: docs/inrt-slim/ROADMAP.md P6.25 的探针 (Rhino): 打包应用里的 camera, gallery, terminal, yolo, installer 与 plugins.tools
// 模块是 ScriptModulePlaceholders 的占位. 每个用例调用一个成员并输出一行 logcat `P625 {"id", "kind", "detail"}` (kind: return /
// resolve / throw / reject / pending), 由驱动脚本 (packaged_modules_check.py) 与预期结果比较. `P625 DONE` 表示结束.

var ASYNC_TIMEOUT = 20000;

function text(value, limit) {
    var s;
    try {
        s = JSON.stringify(value);
    } catch (e) {
        s = undefined;
    }
    if (s === undefined) {
        try {
            s = String(value);
        } catch (e) {
            s = '<unprintable>';
        }
    }
    return String(s).slice(0, limit || 300);
}

function describe(error, errorClass) {
    var out = {};
    try {
        if (error instanceof java.lang.Throwable) {
            out.java = String(error.getClass().getName());
            out.message = String(error.getMessage()).slice(0, 300);
            try { if (error.code !== undefined && error.code !== null) out.code = String(error.code); } catch (e) { /* ignored */ }
            return out;
        }
    } catch (e) {
        // Not a Java object.
    }
    try { out.name = String(error && error.name); } catch (e) { /* ignored */ }
    try { out.message = String(error && error.message !== undefined ? error.message : error).slice(0, 300); } catch (e) { /* ignored */ }
    try { if (error && error.code !== undefined && error.code !== null) out.code = String(error.code); } catch (e) { /* ignored */ }
    try {
        var java = error && (error.javaException || error.rhinoException);
        if (java) {
            // A Kotlin exception thrown by a placeholder (yolo, plugins.tools) carries the code as a field.
            // zh-CN: 占位 (yolo, plugins.tools) 抛出的 Kotlin 异常以字段携带错误码.
            out.java = String(java.getClass().getName());
            out.message = String(java.getMessage()).slice(0, 300);
            try { if (!out.code && java.code !== undefined && java.code !== null) out.code = String(java.code); } catch (e) { /* ignored */ }
        }
    } catch (e) { /* ignored */ }
    if (errorClass) {
        try { out.isClass = error instanceof errorClass(); } catch (e) { out.isClass = 'error: ' + e; }
    }
    return out;
}

function emit(id, kind, detail, started) {
    console.log('P625 ' + JSON.stringify({ id: id, kind: kind, ms: Date.now() - started, detail: detail }));
}

var APK = '/sdcard/p625-missing.apk';
var PNG = '/sdcard/p625-missing.png';

// [id, call, error class (when the module defines one)]
// zh-CN: [用例, 调用, 错误类 (模块有错误类时)]
var CASES = [
    ['camera.isAvailable', function () { return camera.isAvailable(); }],
    ['camera.capabilities', function () { return camera.capabilities(); }, function () { return camera.CameraError; }],
    ['camera.list', function () { return camera.list(); }, function () { return camera.CameraError; }],
    ['camera.open', function () { return camera.open(); }, function () { return camera.CameraError; }],
    ['camera.captureAsync', function () { return camera.captureAsync(); }, function () { return camera.CameraError; }],

    ['gallery.isAvailable', function () { return gallery.isAvailable(); }],
    ['gallery.isAvailableAsync', function () { return gallery.isAvailableAsync(); }],
    ['gallery.pick', function () { return gallery.pick(); }, function () { return gallery.GalleryError; }],
    ['gallery.convertAsync', function () { return gallery.convertAsync(PNG, { format: 'jpeg' }); }, function () { return gallery.GalleryError; }],

    ['terminal.isAvailable', function () { return terminal.isAvailable(); }],
    ['terminal.isAvailableAsync', function () { return terminal.isAvailableAsync(); }],
    ['terminal.state', function () { return terminal.state(); }],
    ['terminal.sessions', function () { return terminal.sessions(); }, function () { return terminal.TerminalError; }],
    ['terminal.exec', function () { return terminal.exec('echo p625'); }, function () { return terminal.TerminalError; }],
    ['terminal.execAsync', function () { return terminal.execAsync('echo p625'); }, function () { return terminal.TerminalError; }],
    ['terminal.npm.run', function () { return terminal.npm.run('p625'); }, function () { return terminal.TerminalError; }],

    ['yolo.load', function () { return yolo.load('/sdcard/p625-model'); }],

    ['installer.isAvailable', function () { return installer.isAvailable(); }],
    ['installer.status', function () { return installer.status; }],
    ['installer.authorizer.available', function () { return installer.authorizer.available; }],
    ['installer.isDefault', function () { return installer.isDefault(); }, function () { return installer.InstallerError; }],
    ['installer.install', function () { return installer.install(APK); }, function () { return installer.InstallerError; }],
    ['installer.installAsync', function () { return installer.installAsync(APK); }, function () { return installer.InstallerError; }],
    ['installer.authorizer.state', function () { return installer.authorizer.state(); }, function () { return installer.InstallerError; }],

    ['plugins.tools.list', function () { return plugins.tools.list(); }],
    ['plugins.tools.providers', function () { return plugins.tools.providers(); }],
    ['plugins.tools.call', function () { return plugins.tools.call('p625_missing', {}); }],
    ['plugins.tools.callAsync', function () { return plugins.tools.callAsync('p625_missing', {}); }],
];

function next(index) {
    if (index >= CASES.length) {
        console.log('P625 DONE');
        setTimeout(function () { exit(); }, 1500);
        return;
    }
    var id = CASES[index][0];
    var errorClass = CASES[index][2];
    var started = Date.now();
    var value;
    try {
        value = CASES[index][1]();
    } catch (e) {
        emit(id, 'throw', describe(e, errorClass), started);
        setTimeout(function () { next(index + 1); }, 0);
        return;
    }
    if (value && typeof value.then === 'function') {
        var settled = false;
        var timer = setTimeout(function () {
            if (settled) return;
            settled = true;
            emit(id, 'pending', 'not settled within ' + ASYNC_TIMEOUT + ' ms', started);
            next(index + 1);
        }, ASYNC_TIMEOUT);
        value.then(function (resolved) {
            if (settled) return;
            settled = true;
            clearTimeout(timer);
            emit(id, 'resolve', text(resolved), started);
            setTimeout(function () { next(index + 1); }, 0);
        }, function (error) {
            if (settled) return;
            settled = true;
            clearTimeout(timer);
            emit(id, 'reject', describe(error, errorClass), started);
            setTimeout(function () { next(index + 1); }, 0);
        });
        return;
    }
    emit(id, 'return', text(value), started);
    setTimeout(function () { next(index + 1); }, 0);
}

console.log('P625 START rhino');
next(0);
