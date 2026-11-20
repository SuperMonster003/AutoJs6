// Probe of docs/inrt-slim/ROADMAP.md P6.21: what each plugin client without a packaged channel does in a packaged app.
// Every case calls one script API of a module and records whether it returned, threw (with the message and code), or
// never settled; the receipt is <external files>/p621-result.json, rewritten after each case. The driver
// (plugin_clients_check.py) restarts the app when a case blocks the script thread; the script then skips the cases
// already recorded and the blocked one (written as `current` before each call).
// zh-CN: docs/inrt-slim/ROADMAP.md P6.21 的探针: 无打包通道的插件客户端在打包应用里的表现. 每个用例调用一个模块的一个脚本接口,
// 记录它是返回, 抛出 (含消息与错误码), 还是一直没有结果; 回执写在 <外部文件目录>/p621-result.json, 每个用例后重写. 某个用例阻塞
// 脚本线程时由驱动脚本 (plugin_clients_check.py) 重启应用; 脚本随后跳过已记录的用例与阻塞的用例 (每次调用前写入 `current`).

var ASYNC_TIMEOUT = 20000;
var dir = context.getExternalFilesDir(null);
var resultFile = new java.io.File(dir, 'p621-result.json');
var result = { sdk: android.os.Build.VERSION.SDK_INT, packageName: String(context.getPackageName()), runs: 0, items: {}, done: false };
try {
    if (resultFile.exists()) result = JSON.parse(files.read(resultFile.getAbsolutePath()));
} catch (e) {
    // A broken receipt starts over.
}
result.runs = (result.runs || 0) + 1;
if (result.current && !result.items[result.current]) {
    result.items[result.current] = { kind: 'blocked', detail: 'the call did not return; the driver restarted the app' };
}
result.current = null;

function save() {
    var writer = new java.io.OutputStreamWriter(new java.io.FileOutputStream(resultFile), 'UTF-8');
    try {
        writer.write(JSON.stringify(result));
    } finally {
        writer.close();
    }
}

function text(value, limit) {
    var s;
    try {
        s = typeof value === 'string' ? value : JSON.stringify(value);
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

function describe(error) {
    var out = {};
    try {
        if (error instanceof java.lang.Throwable) {
            out.java = String(error.getClass().getName());
            out.message = String(error.getMessage());
            var cause = error.getCause();
            if (cause) out.cause = String(cause.getClass().getName()) + ': ' + String(cause.getMessage());
            return out;
        }
    } catch (e) {
        // Not a Java object.
    }
    try { out.name = String(error && error.name); } catch (e) { /* ignored */ }
    try { out.message = text(error && error.message !== undefined ? error.message : error); } catch (e) { /* ignored */ }
    try { if (error && error.code !== undefined && error.code !== null) out.code = String(error.code); } catch (e) { /* ignored */ }
    try {
        var java = error && (error.javaException || error.rhinoException);
        if (java) out.java = String(java.getClass().getName()) + ': ' + text(java.getMessage(), 200);
    } catch (e) { /* ignored */ }
    return out;
}

function record(id, kind, detail, started) {
    result.items[id] = { kind: kind, ms: Date.now() - started, detail: detail };
    result.current = null;
    save();
}

function writeBytes(name, bytes) {
    var file = new java.io.File(dir, name);
    var out = new java.io.FileOutputStream(file);
    try {
        out.write(bytes);
    } finally {
        out.close();
    }
    return file.getAbsolutePath();
}

function wav() {
    var samples = 8000;
    var buffer = java.nio.ByteBuffer.allocate(44 + samples * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN);
    buffer.put(new java.lang.String('RIFF').getBytes('US-ASCII')).putInt(36 + samples * 2)
        .put(new java.lang.String('WAVEfmt ').getBytes('US-ASCII')).putInt(16).putShort(1).putShort(1)
        .putInt(8000).putInt(16000).putShort(2).putShort(16)
        .put(new java.lang.String('data').getBytes('US-ASCII')).putInt(samples * 2);
    return writeBytes('p621.wav', buffer.array());
}

function png() {
    var bitmap = android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888);
    bitmap.eraseColor(android.graphics.Color.RED);
    var stream = new java.io.ByteArrayOutputStream();
    bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, stream);
    return writeBytes('p621.png', stream.toByteArray());
}

var WAV = wav();
var PNG = png();
var SRT = writeBytes('p621.srt', new java.lang.String('1\n00:00:00,000 --> 00:00:01,000\np621\n').getBytes('UTF-8'));
var LUA = writeBytes('p621.lua', new java.lang.String('return 621\n').getBytes('UTF-8'));
var RENAME_DIR = new java.io.File(dir, 'p621-rename');
RENAME_DIR.mkdirs();
new java.io.File(RENAME_DIR, 'a1.txt').createNewFile();

// Lifecycle events of an engine started here, matched by the source path or name.
// zh-CN: 这里启动的引擎的生命周期事件, 按源路径或名称匹配.
function engineOutcome(marker, start) {
    return new Promise(function (resolve, reject) {
        var settled = false;
        function matches(engine) {
            try {
                return String(engine.getSource()).indexOf(marker) >= 0;
            } catch (e) {
                return false;
            }
        }
        engines.on('exception', function (engine, error) {
            if (settled || !matches(engine)) return;
            settled = true;
            reject(error);
        });
        engines.on('finish', function (engine) {
            if (settled || !matches(engine)) return;
            settled = true;
            resolve('finished: ' + String(engine.getSource()));
        });
        try {
            start();
        } catch (e) {
            settled = true;
            reject(e);
        }
    });
}

var CASES = [
    ['agent.status', function () { return ai.agent.status(); }],
    ['agent.list', function () { return ai.agent.list({ limit: 1 }); }],
    ['agent.run', function () { return ai.agent.run('p621 probe', { tools: [] }); }],

    ['alarm.isAvailable', function () { return alarms.isAvailable(); }],
    ['alarm.capabilities', function () { return alarms.capabilities(); }],
    ['alarm.list', function () { return alarms.list(); }],
    ['alarm.timers.list', function () { return alarms.timers.list(); }],
    ['alarm.stopwatch.state', function () { return alarms.stopwatch.state(); }],
    ['alarm.holidays.regions', function () { return alarms.holidays.regions(); }],
    ['alarm.holidays.isHoliday', function () { return alarms.holidays.isHoliday(); }],
    ['alarm.ringtones.list', function () { return alarms.ringtones.list(); }],
    ['alarm.system.next', function () { return alarms.system.next(); }],
    ['alarm.system.handlers', function () { return alarms.system.handlers(); }],

    ['mediastudio.video.isAvailable', function () { return video.isAvailable(); }],
    ['mediastudio.video.version', function () { return video.version(); }],
    ['mediastudio.video.probe', function () { return video.probe(WAV); }],
    ['mediastudio.video.tasks', function () { return video.tasks(); }],
    ['mediastudio.video.subtitles.parse', function () { return video.subtitles.parse(SRT); }],
    ['mediastudio.audio.isAvailable', function () { return audio.isAvailable(); }],
    ['mediastudio.audio.probe', function () { return audio.probe(WAV); }],
    ['mediastudio.video.record', function () {
        var recording = video.record(new java.io.File(dir, 'p621.mp4').getAbsolutePath(), { audio: 'none' });
        try { recording.stop(); } catch (e) { /* ignored */ }
        return recording;
    }],

    ['installer.isAvailable', function () { return installer.isAvailable(); }],
    ['installer.isDefault', function () { return installer.isDefault(); }],
    ['installer.users', function () { return installer.users(); }],
    ['installer.inspect', function () { return installer.inspect(String(context.getPackageCodePath())); }],
    ['installer.install', function () { return installer.install(new java.io.File(dir, 'p621-missing.apk').getAbsolutePath()); }],

    ['batchrename.isAvailable', function () { return files.batchRename.isAvailable(); }],
    ['batchrename.presets', function () { return files.batchRename.presets(); }],
    ['batchrename.history', function () { return files.batchRename.history(); }],
    ['batchrename.plan', function () { return files.batchRename.plan(RENAME_DIR.getAbsolutePath(), { search: 'a', replace: 'b' }); }],

    ['camera.isAvailable', function () { return camera.isAvailable(); }],
    ['camera.capabilities', function () { return camera.capabilities(); }],
    ['camera.list', function () { return camera.list(); }],
    ['camera.open', function () {
        var session = camera.open();
        try { session.close(); } catch (e) { /* ignored */ }
        return session;
    }],

    ['gallery.isAvailable', function () { return gallery.isAvailable(); }],
    ['gallery.convert', function () { return gallery.convert(PNG, { format: 'jpg', output: new java.io.File(dir, 'p621.jpg').getAbsolutePath() }); }],

    ['tool.list', function () { return plugins.tools.list(); }],
    ['tool.call', function () { return plugins.tools.call('yolo_detect', { image: PNG, model: new java.io.File(dir, 'p621-model').getAbsolutePath() }); }],

    ['lua.execScriptFile', function () { return engineOutcome('p621.lua', function () { engines.execScriptFile(LUA); }); }],

    ['yolo.load', function () {
        var model = new java.io.File(dir, 'p621-model');
        model.mkdirs();
        ['model.json', 'model.ncnn.param', 'model.ncnn.bin'].forEach(function (name) {
            files.write(new java.io.File(model, name).getAbsolutePath(), name === 'model.json' ? '{}' : 'p621');
        });
        return yolo.load(model.getAbsolutePath(), { component: 'io.github.supermonster003.autojs6.plugin.yolo.ncnn/.provider.YoloProviderService' });
    }],

    ['quickjs.execScript', function () { return engineOutcome('p621-quickjs', function () { engines.execScript('p621-quickjs', '"quickjs";\nconsole.log("p621 quickjs");\n'); }); }],

    ['terminal.isAvailable', function () { return terminal.isAvailable(); }],
    ['terminal.state', function () { return terminal.state(); }],
    ['terminal.sessions', function () { return terminal.sessions(); }],
    ['terminal.exec', function () { return terminal.exec('echo p621'); }],
];

function next(index) {
    if (index >= CASES.length) {
        result.done = true;
        result.finished = Date.now();
        save();
        setTimeout(function () { exit(); }, 500);
        return;
    }
    var id = CASES[index][0];
    if (result.items[id]) {
        setTimeout(function () { next(index + 1); }, 0);
        return;
    }
    result.current = id;
    save();
    var started = Date.now();
    var value;
    try {
        value = CASES[index][1]();
    } catch (e) {
        record(id, 'throw', describe(e), started);
        setTimeout(function () { next(index + 1); }, 0);
        return;
    }
    if (value && typeof value.then === 'function') {
        var settled = false;
        var timer = setTimeout(function () {
            if (settled) return;
            settled = true;
            record(id, 'pending', 'not settled within ' + ASYNC_TIMEOUT + ' ms', started);
            next(index + 1);
        }, ASYNC_TIMEOUT);
        value.then(function (resolved) {
            if (settled) return;
            settled = true;
            clearTimeout(timer);
            record(id, 'resolve', text(resolved), started);
            setTimeout(function () { next(index + 1); }, 0);
        }, function (error) {
            if (settled) return;
            settled = true;
            clearTimeout(timer);
            record(id, 'reject', describe(error), started);
            setTimeout(function () { next(index + 1); }, 0);
        });
        return;
    }
    record(id, 'return', text(value), started);
    setTimeout(function () { next(index + 1); }, 0);
}

save();
next(0);
