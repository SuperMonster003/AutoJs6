// Probe of docs/inrt-slim/ROADMAP.md P6.26 (Rhino): the modules a packaged app can partly use. alarms.system, the
// recordings of video / audio and the batch rename journal (history, deleteHistory, clearHistory, undo) keep their own
// answers; the members that need 3-Chime Alarm, 3-Slate Studio, Batch Rename or 3-Stove Agent, and the alarms / video
// sub-module placeholders, throw (or reject with) the module's error with PACKAGED_APP_UNAVAILABLE. Every case calls one
// member and prints one logcat line `P626 {"id", "kind", "detail"}` (kind: return / resolve / throw / reject / pending); the
// driver (packaged_modules_check.py --set p626) compares it with the expected outcome. `P626 DONE` ends the run.
// zh-CN: docs/inrt-slim/ROADMAP.md P6.26 的探针 (Rhino): 打包应用中能部分使用的模块. alarms.system, video / audio 的录制与批量重命名日志
// (history, deleteHistory, clearHistory, undo) 照常应答; 需要 3-Chime Alarm, 3-Slate Studio, Batch Rename 或 3-Stove Agent 的成员, 以及
// alarms / video 的子模块占位, 以模块的错误与 PACKAGED_APP_UNAVAILABLE 抛出 (或拒绝). 每个用例调用一个成员并输出一行 logcat
// `P626 {"id", "kind", "detail"}` (kind: return / resolve / throw / reject / pending), 由驱动脚本 (packaged_modules_check.py --set p626)
// 与预期结果比较. `P626 DONE` 表示结束.

var TAG = 'P626';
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
            out.java = String(java.getClass().getName());
            if (!out.message || out.message === 'undefined') out.message = String(java.getMessage()).slice(0, 300);
            try { if (!out.code && java.code !== undefined && java.code !== null) out.code = String(java.code); } catch (e) { /* ignored */ }
        }
    } catch (e) { /* ignored */ }
    if (errorClass) {
        try { out.isClass = error instanceof errorClass(); } catch (e) { out.isClass = 'error: ' + e; }
    }
    return out;
}

function emit(id, kind, detail, started) {
    console.log(TAG + ' ' + JSON.stringify({ id: id, kind: kind, ms: Date.now() - started, detail: detail }));
}

var MP4 = '/sdcard/p626-missing.mp4';
var SRT = '/sdcard/p626-missing.srt';
var TXT = '/sdcard/p626-missing.txt';
var BATCH = 'b_00000000000000000000000000000000';

function alarmError() { return alarms.AlarmError; }
function videoError() { return video.MediaStudioError; }
function audioError() { return audio.MediaStudioError; }
function renameError() { return files.batchRename.BatchRenameError; }

// [id, call, error class (when the module defines one)]
// zh-CN: [用例, 调用, 错误类 (模块有错误类时)]
var CASES = [
    ['alarms.isAvailable', function () { return alarms.isAvailable(); }],
    ['alarms.off', function () { return alarms.off(); }],
    ['alarms.currentEvent', function () { return alarms.currentEvent(); }],
    ['alarms.capabilities', function () { return alarms.capabilities(); }, alarmError],
    ['alarms.add', function () { return alarms.add({ hour: 7, minute: 30 }); }, alarmError],
    ['alarms.list', function () { return alarms.list(); }, alarmError],
    ['alarms.upcoming', function () { return alarms.upcoming(); }, alarmError],
    ['alarms.on', function () { return alarms.on('ring', function () { /* never called */ }); }, alarmError],
    ['alarms.bind', function () { return alarms.bind('p626', {}); }, alarmError],
    ['alarms.timers.list', function () { return alarms.timers.list(); }, alarmError],
    ['alarms.stopwatch.state', function () { return alarms.stopwatch.state(); }, alarmError],
    ['alarms.holidays.regions', function () { return alarms.holidays.regions(); }, alarmError],
    ['alarms.ringtones.list', function () { return alarms.ringtones.list(); }, alarmError],
    // P6.20: the rest of the members of the sub-module placeholders. zh-CN: P6.20: 子模块占位的其余成员.
    ['alarms.ringtones.getDefault', function () { return alarms.ringtones.getDefault(); }, alarmError],
    ['alarms.timers.start', function () { return alarms.timers.start({ duration: 60000 }); }, alarmError],
    ['alarms.timers.get', function () { return alarms.timers.get('p626'); }, alarmError],
    ['alarms.timers.pause', function () { return alarms.timers.pause('p626'); }, alarmError],
    ['alarms.timers.resume', function () { return alarms.timers.resume('p626'); }, alarmError],
    ['alarms.timers.addTime', function () { return alarms.timers.addTime('p626', 1000); }, alarmError],
    ['alarms.timers.reset', function () { return alarms.timers.reset('p626'); }, alarmError],
    ['alarms.timers.cancel', function () { return alarms.timers.cancel('p626'); }, alarmError],
    ['alarms.stopwatch.start', function () { return alarms.stopwatch.start(); }, alarmError],
    ['alarms.stopwatch.pause', function () { return alarms.stopwatch.pause(); }, alarmError],
    ['alarms.stopwatch.resume', function () { return alarms.stopwatch.resume(); }, alarmError],
    ['alarms.stopwatch.lap', function () { return alarms.stopwatch.lap(); }, alarmError],
    ['alarms.stopwatch.reset', function () { return alarms.stopwatch.reset(); }, alarmError],
    ['alarms.holidays.isHoliday', function () { return alarms.holidays.isHoliday('2026-10-01', 'CN'); }, alarmError],
    ['alarms.holidays.isWorkday', function () { return alarms.holidays.isWorkday('2026-10-01', 'CN'); }, alarmError],
    ['alarms.holidays.list', function () { return alarms.holidays.list('CN', 2026); }, alarmError],
    ['alarms.holidays.info', function () { return alarms.holidays.info('CN'); }, alarmError],
    ['alarms.holidays.refresh', function () { return alarms.holidays.refresh('CN'); }, alarmError],
    ['alarms.holidays.refreshAsync', function () { return alarms.holidays.refreshAsync('CN'); }, alarmError],
    ['alarms.system.next', function () { return alarms.system.next(); }],
    ['alarms.system.handlers', function () { return alarms.system.handlers('setAlarm'); }],

    ['video.isAvailable', function () { return video.isAvailable(); }],
    ['video.cancelAll', function () { return video.cancelAll(); }],
    ['video.version', function () { return video.version(); }, videoError],
    ['video.tasks', function () { return video.tasks(); }, videoError],
    ['video.probe', function () { return video.probe(MP4); }, videoError],
    ['video.trimAsync', function () { return video.trimAsync(MP4, { start: 0, end: 1000 }); }, videoError],
    ['video.subtitles.parse', function () { return video.subtitles.parse(SRT); }, videoError],
    ['video.subtitles.parseAsync', function () { return video.subtitles.parseAsync(SRT); }, videoError],
    ['video.subtitles.write', function () { return video.subtitles.write([], SRT); }, videoError],
    ['video.subtitles.writeAsync', function () { return video.subtitles.writeAsync([], SRT); }, videoError],
    ['video.record', function () { return video.record(); }, videoError],

    ['audio.isAvailable', function () { return audio.isAvailable(); }],
    ['audio.cancelAll', function () { return audio.cancelAll(); }],
    ['audio.probe', function () { return audio.probe(MP4); }, audioError],
    ['audio.record', function () { return audio.record({ source: 'p626' }); }, audioError],

    ['files.batchRename.isAvailable', function () { return files.batchRename.isAvailable(); }],
    ['files.batchRename.history', function () { return files.batchRename.history(); }],
    ['files.batchRename.deleteHistory', function () { return files.batchRename.deleteHistory(BATCH); }],
    ['files.batchRename.clearHistory', function () { return files.batchRename.clearHistory(); }],
    ['files.batchRename.undo', function () { return files.batchRename.undo(BATCH); }, renameError],
    ['files.batchRename.undoAsync', function () { return files.batchRename.undoAsync(BATCH); }, renameError],
    ['files.batchRename', function () { return files.batchRename([TXT], { pattern: 'p626-{n}' }); }, renameError],
    ['files.batchRename.plan', function () { return files.batchRename.plan([TXT], { pattern: 'p626-{n}' }); }, renameError],
    ['files.batchRename.previewAsync', function () { return files.batchRename.previewAsync([TXT], { pattern: 'p626-{n}' }); }, renameError],
    ['files.batchRename.presets', function () { return files.batchRename.presets(); }, renameError],

    ['ai.agent.run', function () { return ai.agent.run('p626'); }],
    ['ai.agent.create', function () { return ai.agent.create({}); }],
    ['ai.agent.get', function () { return ai.agent.get('p626'); }],
    ['ai.agent.list', function () { return ai.agent.list(); }],
    ['ai.agent.catalog', function () { return ai.agent.catalog(); }],
    ['ai.agent.presets', function () { return ai.agent.presets(); }],
    ['ai.agent.status', function () { return ai.agent.status(); }],
];

function next(index) {
    if (index >= CASES.length) {
        console.log(TAG + ' DONE');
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

console.log(TAG + ' START rhino');
next(0);
