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
    // P6.20: the rest of the members of the placeholder table and the `$` alias. zh-CN: P6.20: 占位表里其余的成员与 `$` 别名.
    ['camera.requestPermission', function () { return camera.requestPermission(); }, function () { return camera.CameraError; }],
    ['camera.capture', function () { return camera.capture(); }, function () { return camera.CameraError; }],
    ['$camera.open', function () { return $camera.open(); }, function () { return camera.CameraError; }],

    ['gallery.isAvailable', function () { return gallery.isAvailable(); }],
    ['gallery.isAvailableAsync', function () { return gallery.isAvailableAsync(); }],
    ['gallery.pick', function () { return gallery.pick(); }, function () { return gallery.GalleryError; }],
    ['gallery.convertAsync', function () { return gallery.convertAsync(PNG, { format: 'jpeg' }); }, function () { return gallery.GalleryError; }],
    ['gallery.pickAsync', function () { return gallery.pickAsync(); }, function () { return gallery.GalleryError; }],
    ['gallery.view', function () { return gallery.view(PNG); }, function () { return gallery.GalleryError; }],
    ['gallery.viewAsync', function () { return gallery.viewAsync(PNG); }, function () { return gallery.GalleryError; }],
    ['gallery.edit', function () { return gallery.edit(PNG); }, function () { return gallery.GalleryError; }],
    ['gallery.editAsync', function () { return gallery.editAsync(PNG); }, function () { return gallery.GalleryError; }],
    ['gallery.convert', function () { return gallery.convert(PNG, { format: 'jpeg' }); }, function () { return gallery.GalleryError; }],

    ['terminal.isAvailable', function () { return terminal.isAvailable(); }],
    ['terminal.isAvailableAsync', function () { return terminal.isAvailableAsync(); }],
    ['terminal.state', function () { return terminal.state(); }],
    ['terminal.sessions', function () { return terminal.sessions(); }, function () { return terminal.TerminalError; }],
    ['terminal.exec', function () { return terminal.exec('echo p625'); }, function () { return terminal.TerminalError; }],
    ['terminal.execAsync', function () { return terminal.execAsync('echo p625'); }, function () { return terminal.TerminalError; }],
    ['terminal.npm.run', function () { return terminal.npm.run('p625'); }, function () { return terminal.TerminalError; }],
    ['terminal.npm.runAsync', function () { return terminal.npm.runAsync('p625'); }, function () { return terminal.TerminalError; }],
    ['terminal.open', function () { return terminal.open(); }, function () { return terminal.TerminalError; }],
    ['terminal.openAsync', function () { return terminal.openAsync(); }, function () { return terminal.TerminalError; }],
    ['terminal.sessionsAsync', function () { return terminal.sessionsAsync(); }, function () { return terminal.TerminalError; }],
    ['terminal.session', function () { return terminal.session('p625'); }, function () { return terminal.TerminalError; }],
    ['terminal.close', function () { return terminal.close('p625'); }, function () { return terminal.TerminalError; }],
    ['terminal.closeAsync', function () { return terminal.closeAsync('p625'); }, function () { return terminal.TerminalError; }],
    ['terminal.closeAll', function () { return terminal.closeAll(); }, function () { return terminal.TerminalError; }],
    ['terminal.closeAllAsync', function () { return terminal.closeAllAsync(); }, function () { return terminal.TerminalError; }],
    ['terminal.show', function () { return terminal.show(); }, function () { return terminal.TerminalError; }],
    ['terminal.showAsync', function () { return terminal.showAsync(); }, function () { return terminal.TerminalError; }],
    ['terminal.env', function () { return terminal.env(); }, function () { return terminal.TerminalError; }],
    ['terminal.envAsync', function () { return terminal.envAsync(); }, function () { return terminal.TerminalError; }],

    ['yolo.load', function () { return yolo.load('/sdcard/p625-model'); }],

    ['installer.isAvailable', function () { return installer.isAvailable(); }],
    ['installer.status', function () { return installer.status; }],
    ['installer.authorizer.available', function () { return installer.authorizer.available; }],
    ['installer.isDefault', function () { return installer.isDefault(); }, function () { return installer.InstallerError; }],
    ['installer.install', function () { return installer.install(APK); }, function () { return installer.InstallerError; }],
    ['installer.installAsync', function () { return installer.installAsync(APK); }, function () { return installer.InstallerError; }],
    ['installer.authorizer.state', function () { return installer.authorizer.state(); }, function () { return installer.InstallerError; }],
    ['installer.session', function () { return installer.session(); }, function () { return installer.InstallerError; }],
    ['installer.uninstall', function () { return installer.uninstall('org.autojs.p625.missing'); }, function () { return installer.InstallerError; }],
    ['installer.uninstallAsync', function () { return installer.uninstallAsync('org.autojs.p625.missing'); }, function () { return installer.InstallerError; }],
    ['installer.inspect', function () { return installer.inspect(APK); }, function () { return installer.InstallerError; }],
    ['installer.inspectAsync', function () { return installer.inspectAsync(APK); }, function () { return installer.InstallerError; }],
    ['installer.setDefault', function () { return installer.setDefault('shizuku'); }, function () { return installer.InstallerError; }],
    ['installer.setDefaultAsync', function () { return installer.setDefaultAsync('shizuku'); }, function () { return installer.InstallerError; }],
    ['installer.users', function () { return installer.users(); }, function () { return installer.InstallerError; }],
    ['installer.usersAsync', function () { return installer.usersAsync(); }, function () { return installer.InstallerError; }],
    ['installer.authorizer.request', function () { return installer.authorizer.request('shizuku'); }, function () { return installer.InstallerError; }],
    ['installer.authorizer.requestAsync', function () { return installer.authorizer.requestAsync('shizuku'); }, function () { return installer.InstallerError; }],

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
