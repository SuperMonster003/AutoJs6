"""Checks the host side of 3-Slate Studio (3-Slate Studio roadmap P1.3 - P1.7) on a device.

Usage: py -3.12 -I tools/mediastudio/device_mediastudio_check.py -s SERIAL [--host-apk APK [--install-host]]
       [--src MP4] [--screenshot DIR] [--skip-api] [--skip-center] [--skip-create-script] [--skip-create-uri]
       [--measure-binder] [--runtimes node,bun] [--record [--record-size WxH]] [--keep]

1. host / plugin: the installed AutoJs6 versionCode (with --host-apk: whether base.apk is that file, SHA-256;
   --install-host installs it first) and the installed 3-Slate Studio versionCode. The shell resolves the INFO and the
   MEDIA_STUDIO service of the plugin.
2. api (a script run through RunIntentActivity after bringing the host launcher activity to the front):
   $video === video and $audio === audio, isAvailable, version; a synchronous call on the UI thread (ui.run) fails with
   INVALID_OPTIONS; trim without a range fails with INVALID_OPTIONS before any plugin call. Without the plugin: probe,
   trim, version, tasks and probeAsync fail with PLUGIN_UNAVAILABLE as MediaStudioError instances (the task table lives in
   the plugin), while cancelAll returns 0. With the plugin: the source
   (--src, pushed into the plugin's own external files directory, so no all files access is needed) is probed, trimmed
   to 1 s - 4 s with onProgress, the result is probed again, trimAsync cuts 2 s, then tasks() and cancelAll() are read.
3. center: the Plugin Center opens filtered by "Slate"; a screenshot goes to --screenshot (looked at by the person
   running the check, not parsed).
4. create-script: the shell sends CREATE_SCRIPT (refused: it lacks org.autojs.permission.PLUGIN). The host then sends
   itself requests (one script run each): multi-byte code over 512 KiB in UTF-8 (180000 chars, refused), ASCII code over
   200000 chars (refused), ASCII code just below 200000 chars and a small code with a suggested name (both opened by the
   editor as unsaved new documents, each in a new editor instance; no file appears in the working directory). Each
   attempt is judged from logcat (ActivityTaskManager START lines for CREATE_SCRIPT and EditActivity, and
   TransactionTooLargeException with the parcel size), the sender's exception and the EditActivity records in dumpsys
   activity activities (a START line also appears when an open editor task is only brought to the front). A screenshot of the editor goes to --screenshot. --measure-binder then sends
   multi-byte code of 260000 / 350000 chars, whose launch transaction does not fit the Binder buffer: the system kills the
   host process (and every running script) before the host can refuse, so it is off by default.
5. create-uri (URI mode, 3-Slate Studio roadmap P1.7): three files are pushed and looked up in MediaStore by a host
   script (content://media/external/file/<id>, a provider of another package); the host then sends itself codeUri
   requests: a small file with a suggested name and a 600 KiB file (both opened as unsaved new documents, the second in
   large file mode; the private copy under cache/create-script has the MD5 of the pushed file, read with run-as on a
   debuggable host), a 5 MiB file (CODE_TOO_LARGE), a DocumentsProvider URI without a grant and the host's own
   FileProvider, also with a "0@" user prefix (CODE_URI_DENIED), a missing MediaStore id (CODE_URI_UNREADABLE), a file://
   URI and a request with both code and codeUri (INVALID_REQUEST). Each attempt is judged from the CreateScriptActivity
   log line "CREATE_SCRIPT accepted" / "CREATE_SCRIPT refused: <error>" and the new EditActivity records; a refused
   request leaves no copy. A screenshot of the small document goes to --screenshot. The sender is the host itself, so
   the read grant of a real sender (ClipData + FLAG_GRANT_READ_URI_PERMISSION) is not exercised here.
6. runtimes (--runtimes node,bun, 3-Slate Studio roadmap P1.6): the same calls through the Node.js runtime (autojs6:video
   / autojs6:audio in a project whose project.json declares media, screen_capture and image) and the Bun runtime
   (host.video / host.audio with the grant mediastudio.control, plus screen.capture and screen.record for --record; the
   grants are set for the run and restored afterwards). Each run prints its steps to the console, read from the
   GlobalConsole logcat (so not on OPD2413, whose logd drops bursts of lines): isAvailable, version, trim without a range
   (INVALID_OPTIONS), probe, trim 1 s - 4 s with onProgress (the call answers a Promise), the trimmed file probed again,
   trimAsync 2 s, probeAsync, audio.probe, tasks and cancelAll. Without the plugin the plugin calls reject with
   PLUGIN_UNAVAILABLE as MediaStudioError instances and cancelAll answers 0. Bun also runs once with mediastudio.control
   off (isAvailable rejects with NOT_GRANTED). --record then records the screen for 5 s with video.record after
   images.requestScreenCapture (onStop runs once, the size of the file on the device matches the result): Android shows
   its screen capture dialog once per run, which the person running the check confirms on the device right away (a Node.js bridge call gives up after 30 s).
   --record-size WxH passes width and height to video.record instead of its default (the capture size fitted to the
   device's H.264 encoders, 3-Slate Studio Q33 (A)), to compare a size by hand.
   --record also runs Rhino video.record first (one more screen capture dialog): 5 s at the default size (or
   --record-size), then an explicit size 2 px narrower, which an encoder aligned to 16 rejects with INVALID_OPTIONS
   naming the nearest supported size (rhino.narrow; INFO when an encoder accepts it) and leaves no file.

Nothing here answers a dialog or taps the screen. Output: PASS / FAIL / INFO per check with the key values. The pushed
files are removed afterwards unless --keep is given. Restoring the previous host build is left to the caller.

zh-CN: 在设备上检查 3-Slate Studio 的宿主一侧 (3-Slate Studio 路线图 P1.3 - P1.7). 1. 宿主 / 插件: 已装 AutoJs6 的 versionCode (给出
--host-apk 时比对 base.apk 的 SHA-256, --install-host 先安装) 与已装 3-Slate Studio 的 versionCode; shell 解析插件的 INFO 与 MEDIA_STUDIO 服务.
2. api (先把宿主启动器活动切到前台, 再经 RunIntentActivity 运行脚本): $video === video, $audio === audio, isAvailable, version; 在 UI 线程上
(ui.run) 的同步调用报 INVALID_OPTIONS; 不带范围的 trim 在调用插件之前报 INVALID_OPTIONS. 未装插件时 probe, trim, version, tasks 与 probeAsync
报 PLUGIN_UNAVAILABLE, 错误是 MediaStudioError 实例 (任务表在插件里), cancelAll 返回 0. 装有插件时: 素材 (--src, 推到插件自己的外部文件目录, 不需要全部文件访问) 先 probe, 再用
onProgress 剪成 1 s - 4 s, 结果再 probe 一次, trimAsync 剪 2 s, 然后读取 tasks() 与 cancelAll(). 3. center: 打开按 "Slate" 过滤的插件中心,
截图存到 --screenshot (由运行检查的人查看, 不解析). 4. create-script: shell 发送 CREATE_SCRIPT (被拒: 没有 org.autojs.permission.PLUGIN).
然后宿主给自己发送请求 (每次单独运行一个脚本): UTF-8 超过 512 KiB 的多字节代码 (180000 个字符, 拒绝), 超过 200000 个字符的 ASCII 代码 (拒绝),
略低于 200000 个字符的 ASCII 代码与带建议文件名的小段代码 (编辑器都打开为未保存的新文档, 每次一个新的编辑器实例, 工作目录里不出现文件). 每次尝试按
logcat (CREATE_SCRIPT 与 EditActivity 的 ActivityTaskManager START 行, 带 parcel 大小的 TransactionTooLargeException), 发送方异常与 dumpsys
activity activities 中的 EditActivity 记录判断 (系统只把已打开的编辑器任务切到前台时也有 START 行). 编辑器截图存到 --screenshot.
--measure-binder 随后发送 260000 / 350000 个字符的多字节代码, 其启动事务放不进 Binder 缓冲区: 系统在宿主拒绝之前杀掉宿主进程 (连同所有运行中的
脚本), 所以默认不做. 5. create-uri (URI 模式, 3-Slate Studio 路线图 P1.7): 推送三个文件, 由宿主脚本在 MediaStore 中查到其 URI
(content://media/external/file/<id>, 属于其他包的 provider); 然后宿主给自己发送 codeUri 请求: 带建议文件名的小文件与 600 KiB 的文件 (都打开为未保存的
新文档, 后者进入大文件模式; cache/create-script 下私有副本的 MD5 与推送的文件一致, 在可调试的宿主上用 run-as 读取), 5 MiB 的文件 (CODE_TOO_LARGE),
没有授权的 DocumentsProvider URI 与宿主自己的 FileProvider, 以及带 "0@" 用户前缀的写法 (CODE_URI_DENIED), 不存在的 MediaStore id (CODE_URI_UNREADABLE),
file:// URI 与同时带 code 和 codeUri 的请求 (INVALID_REQUEST). 每次尝试按 CreateScriptActivity 的日志行 "CREATE_SCRIPT accepted" /
"CREATE_SCRIPT refused: <错误码>" 与新增的 EditActivity 记录判断; 被拒的请求不留副本. 小文件文档的截图存到 --screenshot. 发送方是宿主自己,
所以真实发送方的读取授权 (ClipData + FLAG_GRANT_READ_URI_PERMISSION) 不在这里验证. 6. runtimes (--runtimes node,bun, 3-Slate Studio 路线图 P1.6):
经 Node.js 运行时 (project.json 声明 media, screen_capture 与 image 的项目里的 autojs6:video / autojs6:audio) 与 Bun 运行时 (host.video /
host.audio, 授权 mediastudio.control, --record 另加 screen.capture 与 screen.record; 授权只在本次运行期间设置, 结束后还原) 做同样的调用.
每次运行把各步结果打印到控制台, 从 GlobalConsole logcat 读取 (所以不能用 OPD2413, 它的 logd 会丢弃连发的行): isAvailable, version, 不带范围的
trim (INVALID_OPTIONS), probe, 用 onProgress 剪成 1 s - 4 s (调用返回 Promise), 剪出的文件再 probe 一次, trimAsync 剪 2 s, probeAsync,
audio.probe, tasks 与 cancelAll. 未装插件时调用插件的方法以 PLUGIN_UNAVAILABLE 拒绝, 错误是 MediaStudioError 实例, cancelAll 返回 0. Bun 另在
mediastudio.control 关闭时运行一次 (isAvailable 以 NOT_GRANTED 拒绝). --record 随后在 images.requestScreenCapture 之后用 video.record 录屏 5 s
(onStop 执行一次, 设备上文件的大小与结果一致): Android 每次运行弹出一次屏幕录制对话框, 由运行检查的人立即在设备上确认 (Node.js 的桥接调用 30 s 后放弃).
--record-size WxH 把宽高传给 video.record, 代替默认值 (按设备 H.264 编码器能力对齐的截图尺寸, 3-Slate Studio Q33 (A)), 用于手动对比某个尺寸.
--record 另先跑 Rhino video.record (多一次屏幕录制对话框): 默认尺寸 (或 --record-size) 录 5 s, 再用窄 2 px 的显式尺寸, 对齐 16 的编码器以
INVALID_OPTIONS 拒绝并在消息里给出最近的可用尺寸 (rhino.narrow; 有编码器接受时为 INFO), 且不留文件.
不应答任何对话框, 不点按屏幕. 输出: 每项 PASS / FAIL / INFO 与关键数值. 推送的文件默认在结束后删除 (--keep 保留).
恢复原先的宿主构建由调用方负责.
"""
import argparse
import hashlib
import json
import re
import subprocess
import sys
import tempfile
import threading
import time
import uuid
from pathlib import Path

HOST = "org.autojs.autojs6"
PLUGIN = "io.github.supermonster003.autojs6.plugin.three.slate.studio"
REMOTE = "/sdcard/Download/autojs6-mediastudio-check"
PLUGIN_WORK = f"/sdcard/Android/data/{PLUGIN}/files/mediastudio-check"
CENTER_CLASS = "org.autojs.autojs.core.plugin.center.PluginCenterActivity"
RUN_INTENT = f"{HOST}/org.autojs.autojs.external.open.RunIntentActivity"
SERVICES = (("org.autojs.plugin.INFO", "three-slate-studio"), ("org.autojs.plugin.MEDIA_STUDIO", "media-studio"))
ACTION_CREATE_SCRIPT = "org.autojs.autojs.action.CREATE_SCRIPT"
MAX_CODE_BYTES = 512 * 1024
CJK = 0x4E2D  # a three-byte UTF-8 character (U+4E2D); zh-CN: UTF-8 占三个字节的字符 (U+4E2D)
RUNTIMES = {"node": "io.github.supermonster003.autojs6.plugin.nodejs", "bun": "io.github.supermonster003.autojs6.plugin.bun.runtime"}
NODE_PERMISSIONS = ["media", "screen_capture", "image"]
BUN_GRANTS = ["mediastudio.control"]
BUN_RECORD_GRANTS = ["screen.capture", "screen.record"]
CONSOLE_PREFIX = re.compile(r"^\d\d:\d\d:\d\d\.\d{3}/[A-Z]: ")
RECORD_MILLIS = 5000

API_SCRIPT = """
var OUT = "@@OUT@@", SRC = "@@SRC@@", WORK = "@@WORK@@", TS = "@@TS@@", WITH_PLUGIN = @@PLUGIN@@;
var r = { steps: {} };
var written = false;
function brief(e) {
    if (e === null || e === undefined) return { thrown: String(e) };
    return {
        code: e.code !== undefined && e.code !== null ? String(e.code) : null,
        name: e.name ? String(e.name) : null,
        isMediaStudioError: e instanceof video.MediaStudioError,
        taskId: e.taskId !== undefined && e.taskId !== null ? Number(e.taskId) : null,
        message: String(e.message || e).slice(0, 200),
    };
}
function attempt(name, fn) {
    try { r.steps[name] = { ok: true, value: fn() }; } catch (e) { r.steps[name] = { ok: false, error: brief(e) }; }
}
function pick(o, keys) {
    var x = {};
    keys.forEach(function (k) { if (o && o[k] !== undefined) x[k] = o[k]; });
    return x;
}
var MEDIA_KEYS = ["path", "durationMillis", "width", "height", "hasVideo", "hasAudio", "videoCodec", "audioCodec", "sampleRate", "channels", "taskId"];
function finish() {
    if (written) return;
    written = true;
    files.write(OUT, JSON.stringify(r));
}
attempt("same", function () { return { video: $video === video, audio: $audio === audio }; });
attempt("available", function () { return { video: video.isAvailable(), audio: audio.isAvailable() }; });
attempt("version", function () { return JSON.stringify(video.version()).slice(0, 300); });
attempt("uiProbe", function () {
    return ui.run(function () { try { video.probe(SRC); return { thrown: "none" }; } catch (e) { return brief(e); } });
});
attempt("uiTrim", function () {
    return ui.run(function () { try { video.trim(SRC, WORK + "/ui-" + TS + ".mp4", { start: 0, end: 1000 }); return { thrown: "none" }; } catch (e) { return brief(e); } });
});
attempt("invalidTrim", function () { video.trim(SRC, WORK + "/invalid-" + TS + ".mp4", {}); return "no error"; });
attempt("probe", function () { return pick(video.probe(SRC), MEDIA_KEYS); });
var ticks = [];
attempt("trim", function () {
    var started = Date.now();
    var x = video.trim(SRC, WORK + "/trim-" + TS + ".mp4", {
        start: 1000, end: 4000,
        onProgress: function (p) { ticks.push({ percent: p.percent, stage: String(p.stage), eta: p.etaMillis, taskId: p.taskId }); },
    });
    var v = pick(x, MEDIA_KEYS);
    v.warnings = x.warnings ? x.warnings.length : 0;
    v.millis = Date.now() - started;
    v.ticks = ticks.length;
    v.lastPercent = ticks.length ? ticks[ticks.length - 1].percent : null;
    v.stages = ticks.map(function (t) { return t.stage; }).filter(function (s, i, a) { return a.indexOf(s) === i; });
    v.tickTaskIds = ticks.map(function (t) { return t.taskId; }).filter(function (s, i, a) { return a.indexOf(s) === i; });
    return v;
});
attempt("probeTrimmed", function () { return pick(video.probe(WORK + "/trim-" + TS + ".mp4"), MEDIA_KEYS); });
attempt("tasks", function () {
    var t = video.tasks();
    return { count: t.length, states: t.map(function (x) { return String(x.state); }), ops: t.map(function (x) { return String(x.op); }) };
});
attempt("cancelAll", function () { return video.cancelAll(); });
var keep = setInterval(function () {}, 500);
setTimeout(function () { r.timedOut = true; finish(); clearInterval(keep); }, 120000);
video.probeAsync(SRC).then(function (v) {
    r.steps.probeAsync = { ok: true, value: pick(v, MEDIA_KEYS) };
}, function (e) {
    r.steps.probeAsync = { ok: false, error: brief(e) };
}).then(function () {
    if (!WITH_PLUGIN) return null;
    return video.trimAsync(SRC, WORK + "/trim-async-" + TS + ".mp4", { start: 0, duration: 2000 }).then(function (v) {
        r.steps.trimAsync = { ok: true, value: pick(v, MEDIA_KEYS) };
    }, function (e) {
        r.steps.trimAsync = { ok: false, error: brief(e) };
    });
}).then(function () {
    finish();
    clearInterval(keep);
}, function (e) {
    r.chainError = String(e);
    finish();
    clearInterval(keep);
});
"""

CREATE_SCRIPT_JS = """
var OUT = "@@OUT@@";
var Intent = android.content.Intent;
var r = {};
try {
    var code;
    if (@@KIND@@ === 1) {
        code = new Array(@@COUNT@@ + 1).join(String.fromCharCode(@@CJK@@));
    } else if (@@KIND@@ === 2) {
        var line = "// " + new Array(97).join("a") + String.fromCharCode(10);
        code = new Array(Math.floor(@@COUNT@@ / line.length) + 1).join(line);
    } else {
        code = "// mediastudio-check @@TS@@" + String.fromCharCode(10) + "console.log(1);" + String.fromCharCode(10);
    }
    r.chars = code.length;
    var intent = new Intent("@@ACTION@@").setPackage(context.getPackageName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    intent.putExtra("code", code);
    if ("@@NAME@@") intent.putExtra("suggestedName", "@@NAME@@");
    intent.putExtra("source", "mediastudio-check");
    r.sentAt = Date.now();
    context.startActivity(intent);
    r.started = true;
} catch (e) {
    r.started = false;
    var j = e.javaException;
    r.exception = j ? String(j.getClass().getName()) : String(e.name);
    r.message = String(e.message || e).slice(0, 200);
}
try {
    var dir = String(Packages.org.autojs.autojs.core.pref.Pref.INSTANCE.getScriptDirPath());
    r.dir = dir;
    r.fileExists = "@@NAME@@" ? files.exists(files.join(dir, "@@NAME@@")) : null;
} catch (e) {
    r.dirError = String(e.message || e);
}
files.write(OUT, JSON.stringify(r));
"""

CENTER_JS = """
var Intent = android.content.Intent;
var intent = new Intent().setClassName(context.getPackageName(), "@@CENTER@@").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
intent.putExtra("extra_initial_query", "Slate");
context.startActivity(intent);
files.write("@@OUT@@", JSON.stringify({ started: true }));
"""

# The MediaStore content URIs of pushed files (scanned first; FUSE usually indexes them on close already).
# zh-CN: 推送文件的 MediaStore content URI (先扫描; FUSE 通常在关闭文件时已建立索引).
MEDIA_LOOKUP_JS = """
var OUT = "@@OUT@@", PATHS = @@PATHS@@;
var r = { uris: {} };
function strings(list) {
    var a = java.lang.reflect.Array.newInstance(java.lang.String, list.length);
    for (var i = 0; i < list.length; i++) a[i] = list[i];
    return a;
}
try {
    var base = android.provider.MediaStore.Files.getContentUri("external");
    android.media.MediaScannerConnection.scanFile(context, strings(PATHS), null, null);
    var deadline = Date.now() + 20000;
    while (Date.now() < deadline) {
        var missing = 0;
        PATHS.forEach(function (p) {
            if (r.uris[p]) return;
            var c = context.getContentResolver().query(base, strings(["_id"]), "_data=?", strings([p]), null);
            try {
                if (c !== null && c.moveToFirst()) r.uris[p] = String(android.content.ContentUris.withAppendedId(base, c.getLong(0)));
                else missing++;
            } finally {
                if (c !== null) c.close();
            }
        });
        if (!missing) break;
        sleep(500);
    }
} catch (e) {
    r.error = String(e.message || e).slice(0, 200);
}
files.write(OUT, JSON.stringify(r));
"""

CREATE_URI_JS = """
var OUT = "@@OUT@@";
var Intent = android.content.Intent;
var r = {};
try {
    var intent = new Intent("@@ACTION@@").setPackage(context.getPackageName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    intent.putExtra("codeUri", android.net.Uri.parse("@@URI@@"));
    if (@@BOTH@@) intent.putExtra("code", "console.log(1);");
    if ("@@NAME@@") intent.putExtra("suggestedName", "@@NAME@@");
    intent.putExtra("source", "mediastudio-check");
    context.startActivity(intent);
    r.started = true;
} catch (e) {
    r.started = false;
    var j = e.javaException;
    r.exception = j ? String(j.getClass().getName()) : String(e.name);
    r.message = String(e.message || e).slice(0, 200);
}
try {
    var dir = String(Packages.org.autojs.autojs.core.pref.Pref.INSTANCE.getScriptDirPath());
    r.fileExists = "@@NAME@@" ? files.exists(files.join(dir, "@@NAME@@")) : null;
} catch (e) {
    r.dirError = String(e.message || e);
}
files.write(OUT, JSON.stringify(r));
"""

# The video / audio facades of the Node.js and Bun runtimes (3-Slate Studio roadmap P1.6): one body, a prelude per runtime.
# Each step prints one console line "MSCHECK <token> <step> <JSON>"; the run ends with "done" (or "fatal").
# zh-CN: Node.js 与 Bun 运行时的 video / audio 门面 (3-Slate Studio 路线图 P1.6): 共用一个主体, 每个运行时一段前导.
# 每步打印一行控制台输出 "MSCHECK <令牌> <步骤> <JSON>"; 运行以 "done" (或 "fatal") 结束.
RUNTIME_JS = """
const TOKEN = "@@TOKEN@@", SRC = "@@SRC@@", WORK = "@@WORK@@", TS = "@@TS@@", RECORD_PATH = "@@RECORD_PATH@@";
const WITH_PLUGIN = @@PLUGIN@@, RECORD = @@RECORD@@, GRANT_CHECK = @@GRANT_CHECK@@, RECORD_MILLIS = @@RECORD_MILLIS@@;
const RECORD_OPTIONS = @@RECORD_OPTIONS@@;
const MEDIA_KEYS = ["durationMillis", "width", "height", "hasVideo", "hasAudio", "videoCodec", "audioCodec", "taskId"];
let video = null, audio = null, images = null;
function out(name, value) { console.log("MSCHECK " + TOKEN + " " + name + " " + JSON.stringify(value)); }
function brief(e) {
    if (e === null || e === undefined) return { thrown: String(e) };
    return {
        code: e.code !== undefined && e.code !== null ? String(e.code) : null,
        name: e.name ? String(e.name) : null,
        isMediaStudioError: Boolean(video && video.MediaStudioError && e instanceof video.MediaStudioError),
        taskId: typeof e.taskId === "number" ? e.taskId : null,
        message: String(e.message || e).slice(0, 200),
    };
}
function pick(o, keys) {
    const x = {};
    keys.forEach(k => { if (o && o[k] !== undefined) x[k] = o[k]; });
    return x;
}
const pause = ms => new Promise(resolve => setTimeout(resolve, ms));
async function attempt(name, fn) {
    try { out(name, { ok: true, value: await fn() }); } catch (e) { out(name, { ok: false, error: brief(e) }); }
}
async function main() {
@@PRELUDE@@
    await attempt("available", async () => ({ video: await video.isAvailable(), audio: await audio.isAvailable() }));
    if (GRANT_CHECK) return;
    await attempt("version", async () => JSON.stringify(await video.version()).slice(0, 200));
    await attempt("invalidTrim", async () => { await video.trim(SRC, WORK + "/invalid-" + TS + ".mp4", {}); return "no error"; });
    await attempt("probe", async () => pick(await video.probe(SRC), MEDIA_KEYS));
    await attempt("trim", async () => {
        const ticks = [], started = Date.now();
        const pending = video.trim(SRC, WORK + "/trim-" + TS + ".mp4", {
            start: 1000, end: 4000,
            onProgress: p => { ticks.push({ percent: p.percent, stage: String(p.stage), taskId: p.taskId }); },
        });
        const promise = pending instanceof Promise;
        const v = pick(await pending, MEDIA_KEYS);
        v.promise = promise;
        v.millis = Date.now() - started;
        v.ticks = ticks.length;
        v.lastPercent = ticks.length ? ticks[ticks.length - 1].percent : null;
        v.stages = [...new Set(ticks.map(t => t.stage))];
        v.tickTaskIds = [...new Set(ticks.map(t => t.taskId))];
        return v;
    });
    if (WITH_PLUGIN) {
        await attempt("probeTrimmed", async () => pick(await video.probe(WORK + "/trim-" + TS + ".mp4"), MEDIA_KEYS));
        await attempt("trimAsync", async () => {
            const pending = video.trimAsync(SRC, WORK + "/trim-async-" + TS + ".mp4", { start: 0, duration: 2000 });
            const promise = pending instanceof Promise;
            const v = pick(await pending, MEDIA_KEYS);
            v.promise = promise;
            return v;
        });
    }
    await attempt("probeAsync", async () => pick(await video.probeAsync(SRC), MEDIA_KEYS));
    await attempt("audioProbe", async () => pick(await audio.probe(SRC), MEDIA_KEYS.concat(["sampleRate", "channels"])));
    await attempt("tasks", async () => {
        const t = await video.tasks();
        return { count: t.length, states: t.map(x => String(x.state)) };
    });
    await attempt("cancelAll", async () => await video.cancelAll());
    if (!RECORD) return;
    out("waiting", "screen capture dialog");
    await attempt("requestScreenCapture", async () => await images.requestScreenCapture());
    await attempt("record", async () => {
        const stops = [];
        const recording = await video.record(RECORD_PATH, Object.assign({}, RECORD_OPTIONS, {
            onStop: info => { stops.push({ reason: String(info.reason), durationMillis: info.durationMillis }); },
        }));
        await pause(RECORD_MILLIS);
        const status = await recording.status();
        const result = await recording.stop();
        for (let i = 0; i < 50 && !stops.length; i++) await pause(100);
        return {
            state: String(status.state), elapsedMillis: status.elapsedMillis, width: status.width, height: status.height,
            reason: String(result.reason),
            durationMillis: result.durationMillis, sizeBytes: result.sizeBytes, mime: String(result.mime),
            samePath: result.path === recording.path && result.path === RECORD_PATH, stops,
        };
    });
}
"""

NODE_PRELUDE = """
    video = require("autojs6:video");
    audio = require("autojs6:audio");
    images = require("autojs6:images");
    out("same", { video: require("video") === video, audio: require("audio") === audio });
"""
NODE_TAIL = """
main().catch(e => out("fatal", String((e && e.stack) || e).slice(0, 300))).then(() => out("done", true));
"""
BUN_PRELUDE = """
    const sdk = process.env.AUTOJS6_HOST_CLIENT_MODULE;
    if (!sdk) throw new Error("AUTOJS6_HOST_CLIENT_MODULE is not set (Bun host capability bridge off)");
    const { createHostClient } = await import(sdk);
    const host = await createHostClient();
    video = host.video;
    audio = host.audio;
    images = host.images;
"""
BUN_TAIL = """
await main().catch(e => out("fatal", String((e && e.stack) || e).slice(0, 300)));
out("done", true);
"""

# Sets Bun grants (name to "true" / "false" / "absent") in a host script and answers the values before and after.
# zh-CN: 在宿主脚本中设置 Bun 授权 (名称到 "true" / "false" / "absent"), 返回设置前后的值.
GRANT_JS = """
var OUT = "@@OUT@@", GRANTS = @@GRANTS@@;
var r = { before: {}, after: {} };
try {
    Object.keys(GRANTS).forEach(function (name) {
        var key = org.autojs.autojs.core.pref.keys.CredentialKeys.BUN_HOST_CAPABILITY_GRANT.key(name);
        var before = key.storedOrNull();
        r.before[name] = before === null ? "absent" : String(before);
        if (GRANTS[name] === "absent") key.set(null, true); else key.set(java.lang.Boolean.valueOf(GRANTS[name] === "true"), true);
        var after = key.storedOrNull();
        r.after[name] = after === null ? "absent" : String(after);
    });
} catch (e) {
    r.error = String(e.message || e).slice(0, 200);
}
files.write(OUT, JSON.stringify(r));
"""

# Rhino video.record (3-Slate Studio Q33 (A)): the default size, then an explicit size 2 px narrower than it, which an
# encoder aligned to 16 rejects with INVALID_OPTIONS naming the nearest supported size.
# zh-CN: Rhino video.record (3-Slate Studio Q33 (A)): 默认尺寸, 然后比它窄 2 px 的显式尺寸; 对齐 16 的编码器以 INVALID_OPTIONS
# 拒绝并在消息里给出最近的可用尺寸.
RHINO_RECORD_JS = """
var OUT = "@@OUT@@", RECORD_PATH = "@@RECORD_PATH@@", NARROW_PATH = "@@NARROW_PATH@@", RECORD_MILLIS = @@RECORD_MILLIS@@;
var RECORD_OPTIONS = @@RECORD_OPTIONS@@;
var r = { steps: {}, screen: { width: device.width, height: device.height } };
function brief(e) {
    return { code: e && e.code !== undefined && e.code !== null ? String(e.code) : null,
        isMediaStudioError: Boolean(e && e instanceof video.MediaStudioError), message: String((e && e.message) || e).slice(0, 400) };
}
function attempt(name, fn) {
    try { r.steps[name] = { ok: true, value: fn() }; } catch (e) { r.steps[name] = { ok: false, error: brief(e) }; }
}
try {
    attempt("requestScreenCapture", function () { return Boolean(images.requestScreenCapture()); });
    attempt("record", function () {
        var recording = video.record(RECORD_PATH, RECORD_OPTIONS);
        sleep(RECORD_MILLIS);
        var status = recording.status();
        var result = recording.stop();
        return { state: String(status.state), width: Number(status.width), height: Number(status.height),
            resultWidth: Number(result.width), resultHeight: Number(result.height), reason: String(result.reason),
            durationMillis: Number(result.durationMillis), sizeBytes: Number(result.sizeBytes), mime: String(result.mime),
            samePath: String(result.path) === RECORD_PATH };
    });
    var size = r.steps.record.ok ? r.steps.record.value : null;
    if (size && size.width > 2) {
        attempt("narrow", function () {
            var recording = video.record(NARROW_PATH, { width: size.width - 2, height: size.height });
            recording.cancel();
            return { accepted: true, width: size.width - 2, height: size.height };
        });
    }
} finally {
    files.write(OUT, JSON.stringify(r));
}
"""

CREATE_SCRIPT_TAG = "CreateScriptActivity"
CONTENT_DIRECTORY = "cache/create-script"
URI_SMALL_MARKER = "mediastudio-check uri"
URI_LARGE_BYTES = 600 * 1024
URI_OVER_BYTES = 5 * 1024 * 1024

results = []


def report(status, name, detail=""):
    results.append(status)
    print(f"{status} {name}" + (f": {detail}" if detail else ""), flush=True)


def adb(serial, *args, check=True, timeout=120):
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8", errors="replace",
                          check=check, timeout=timeout).stdout.strip()


def adb_all(serial, *args, timeout=120):
    out = subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8", errors="replace",
                         timeout=timeout)
    return (out.stdout + out.stderr).strip()


def sha256(path):
    digest = hashlib.sha256()
    with open(path, "rb") as stream:
        while chunk := stream.read(1024 * 1024):
            digest.update(chunk)
    return digest.hexdigest()


def installed_version(serial, package):
    match = re.search(r"versionCode=(\d+)", adb(serial, "shell", "dumpsys", "package", package, check=False))
    return int(match.group(1)) if match else None


def installed_sha256(serial, package):
    path = next((line[len("package:"):] for line in adb(serial, "shell", "pm", "path", package, check=False).splitlines()
                 if line.startswith("package:") and line.endswith("/base.apk")), None)
    if not path:
        return None
    return adb(serial, "shell", "sha256sum", path, check=False).split(" ")[0] or None


def launcher(serial):
    listed = adb(serial, "shell", "cmd", "package", "query-activities", "--brief", "-a", "android.intent.action.MAIN",
                 "-c", "android.intent.category.LAUNCHER", HOST)
    own = [line.strip() for line in listed.splitlines() if line.strip().startswith(HOST + "/") and "leakcanary" not in line]
    return own[0] if own else f"{HOST}/org.autojs.autojs.ui.splash.SplashActivity"


def query_services(serial, action, category):
    listed = adb(serial, "shell", "cmd", "package", "query-services", "--brief", "-a", action, "-c", category, check=False)
    return sorted({line.strip() for line in listed.splitlines() if line.strip().startswith(PLUGIN + "/")})


def device_epoch(serial):
    return float(adb(serial, "shell", "date", "+%s.%N", check=False) or time.time())


def run_script(serial, name, source, timeout=90, front=True):
    local = Path(tempfile.gettempdir()) / f"mediastudio-check-{serial.replace(':', '_')}-{name}.js"
    local.write_text(source, encoding="utf-8")
    adb(serial, "shell", "mkdir", "-p", REMOTE)
    adb(serial, "shell", "rm", "-f", f"{REMOTE}/{name}.json", check=False)
    adb(serial, "push", str(local), f"{REMOTE}/{name}.js")
    local.unlink(missing_ok=True)
    adb(serial, "shell", "input", "keyevent", "KEYCODE_WAKEUP")
    if front:
        adb(serial, "shell", "am", "start", "-n", launcher(serial))
        time.sleep(2)
    adb(serial, "shell", "am", "start", "-a", "android.intent.action.VIEW", "-t", "application/x-javascript",
        "-d", f"file://{REMOTE}/{name}.js", "-n", RUN_INTENT)
    deadline = time.time() + timeout
    while time.time() < deadline:
        raw = adb(serial, "shell", "cat", f"{REMOTE}/{name}.json", check=False)
        if raw.startswith("{"):
            return json.loads(raw)
        time.sleep(1)
    return None


def fill(template, **values):
    for key, value in values.items():
        template = template.replace(f"@@{key}@@", str(value))
    return template


def screenshot(serial, directory, name):
    if not directory:
        return None
    target = Path(directory) / f"{serial.replace(':', '_')}-{name}.png"
    target.parent.mkdir(parents=True, exist_ok=True)
    with open(target, "wb") as stream:
        subprocess.run(["adb", "-s", serial, "exec-out", "screencap", "-p"], stdout=stream, check=False, timeout=60)
    return target


def step(result, key):
    return (result or {}).get("steps", {}).get(key) or {}


def error_code(entry):
    return (entry.get("error") or {}).get("code") if not entry.get("ok") else None


def push_source(serial, src, with_plugin):
    """The device path of the source: pushed into the plugin's own external files directory, or a missing file."""
    if not with_plugin:
        return f"{REMOTE}/missing-src.mp4"
    adb(serial, "shell", "mkdir", "-p", PLUGIN_WORK, check=False)
    # A directory the shell creates there belongs to shell with mode 2770 on some devices (Redmi 22120RN86C, Android 13),
    # so the plugin could not enter it (IO_ERROR "input not found"). zh-CN: 有些设备上 shell 在此创建的目录属于 shell, 权限
    # 2770 (Redmi 22120RN86C, Android 13), 插件进不去 (IO_ERROR "input not found").
    adb(serial, "shell", "chmod", "777", PLUGIN_WORK, check=False)
    adb(serial, "push", str(src), f"{PLUGIN_WORK}/src.mp4")
    return f"{PLUGIN_WORK}/src.mp4"


def check_api(serial, remote_src, with_plugin):
    ts = time.strftime("%Y%m%d%H%M%S")
    work = PLUGIN_WORK if with_plugin else REMOTE
    result = run_script(serial, "api", fill(API_SCRIPT, OUT=f"{REMOTE}/api.json", SRC=remote_src, WORK=work, TS=ts,
                                            PLUGIN="true" if with_plugin else "false"), timeout=180)
    if result is None:
        report("FAIL", "api", "no result within 180 s")
        return
    if result.get("timedOut"):
        report("FAIL", "api", "the async chain did not settle within 120 s")
    same = step(result, "same").get("value") or {}
    report("PASS" if same.get("video") is True and same.get("audio") is True else "FAIL", "api.same",
           f"$video === video {same.get('video')}, $audio === audio {same.get('audio')}")
    available = step(result, "available").get("value") or {}
    report("PASS" if available.get("video") is with_plugin and available.get("audio") is with_plugin else "FAIL",
           "api.isAvailable", f"video {available.get('video')}, audio {available.get('audio')}")
    version = step(result, "version")
    if with_plugin:
        report("PASS" if version.get("ok") else "FAIL", "api.version", version.get("value") or error_code(version))
    else:
        report("PASS" if error_code(version) == "PLUGIN_UNAVAILABLE" else "FAIL", "api.version", f"code {error_code(version)}")
    for key in ("uiProbe", "uiTrim"):
        value = step(result, key).get("value") or {}
        report("PASS" if value.get("code") == "INVALID_OPTIONS" and value.get("isMediaStudioError") else "FAIL",
               f"api.{key}", f"code {value.get('code')}, message {value.get('message', '')[:90]}")
    invalid = step(result, "invalidTrim")
    report("PASS" if error_code(invalid) == "INVALID_OPTIONS" else "FAIL", "api.trimWithoutRange", f"code {error_code(invalid)}")
    probe = step(result, "probe")
    probe_async = step(result, "probeAsync")
    trim = step(result, "trim")
    if not with_plugin:
        for key, entry in (("probe", probe), ("trim", trim), ("probeAsync", probe_async)):
            error = entry.get("error") or {}
            ok = error.get("code") == "PLUGIN_UNAVAILABLE" and error.get("isMediaStudioError") and error.get("name") == "MediaStudioError"
            report("PASS" if ok else "FAIL", f"api.{key}.missingPlugin",
                   f"code {error.get('code')}, name {error.get('name')}, instanceof {error.get('isMediaStudioError')}, taskId {error.get('taskId')}")
    else:
        value = probe.get("value") or {}
        ok = probe.get("ok") and abs((value.get("durationMillis") or 0) - 8000) <= 300 and value.get("hasAudio") is True
        report("PASS" if ok else "FAIL", "api.probe",
               f"{value.get('durationMillis')} ms, {value.get('width')}x{value.get('height')}, audio {value.get('hasAudio')}, "
               f"{value.get('videoCodec')} / {value.get('audioCodec')}" if probe.get("ok") else f"code {error_code(probe)}")
        value = trim.get("value") or {}
        ok = trim.get("ok") and value.get("ticks", 0) >= 1 and isinstance(value.get("taskId"), (int, float))
        report("PASS" if ok else "FAIL", "api.trim",
               f"{value.get('durationMillis')} ms in {value.get('millis')} ms, warnings {value.get('warnings')}, "
               f"progress {value.get('ticks')} (last {value.get('lastPercent')}, stages {value.get('stages')}, "
               f"task {value.get('tickTaskIds')} / result {value.get('taskId')})" if trim.get("ok") else
               f"code {error_code(trim)}, message {(trim.get('error') or {}).get('message', '')[:120]}")
        trimmed = step(result, "probeTrimmed")
        value = trimmed.get("value") or {}
        ok = trimmed.get("ok") and abs((value.get("durationMillis") or 0) - 3000) <= 400
        report("PASS" if ok else "FAIL", "api.probeTrimmed",
               f"{value.get('durationMillis')} ms, {value.get('width')}x{value.get('height')}, audio {value.get('hasAudio')}"
               if trimmed.get("ok") else f"code {error_code(trimmed)}")
        value = probe_async.get("value") or {}
        report("PASS" if probe_async.get("ok") and value.get("durationMillis") else "FAIL", "api.probeAsync",
               f"{value.get('durationMillis')} ms" if probe_async.get("ok") else f"code {error_code(probe_async)}")
        trim_async = step(result, "trimAsync")
        value = trim_async.get("value") or {}
        ok = trim_async.get("ok") and abs((value.get("durationMillis") or 0) - 2000) <= 400
        report("PASS" if ok else "FAIL", "api.trimAsync",
               f"{value.get('durationMillis')} ms, task {value.get('taskId')}" if trim_async.get("ok") else
               f"code {error_code(trim_async)}, message {(trim_async.get('error') or {}).get('message', '')[:120]}")
    tasks = step(result, "tasks")
    if with_plugin:
        report("PASS" if tasks.get("ok") else "FAIL", "api.tasks",
               json.dumps(tasks.get("value")) if tasks.get("ok") else f"code {error_code(tasks)}")
    else:
        report("PASS" if error_code(tasks) == "PLUGIN_UNAVAILABLE" else "FAIL", "api.tasks.missingPlugin",
               f"code {error_code(tasks)}")
    cancel = step(result, "cancelAll")
    report("PASS" if cancel.get("ok") and (with_plugin or cancel.get("value") == 0) else "FAIL", "api.cancelAll",
           json.dumps(cancel.get("value")) if cancel.get("ok") else f"code {error_code(cancel)}")
    if result.get("chainError"):
        report("FAIL", "api.asyncChain", result["chainError"][:160])


class ConsoleLines:
    """The GlobalConsole lines of one run (time prefix removed), collected until [done] matches a line."""

    def __init__(self, serial, done):
        self.lines = []
        self.done = done
        self.finished = threading.Event()
        adb(serial, "logcat", "-c", check=False)
        self.process = subprocess.Popen(["adb", "-s", serial, "logcat", "-v", "raw", "-s", "GlobalConsole:*"],
                                        stdout=subprocess.PIPE, text=True, encoding="utf-8", errors="replace")
        threading.Thread(target=self.read, daemon=True).start()

    def read(self):
        for line in self.process.stdout:
            line = CONSOLE_PREFIX.sub("", line.rstrip(chr(13) + chr(10)))
            self.lines.append(line)
            if self.done(line):
                self.finished.set()

    def close(self):
        self.process.kill()


def run_runtime(serial, runtime, files, main, token, wait):
    """Pushes [files] (name to text) into a fresh device directory, runs [main] through RunIntentActivity with the host
    launcher activity in the foreground and answers the steps the run printed (name to value)."""
    directory = f"{REMOTE}/{runtime}"
    adb(serial, "shell", f"rm -rf '{directory}'; mkdir -p '{directory}'", check=False)
    for name, text in files.items():
        local = Path(tempfile.gettempdir()) / f"mediastudio-check-{serial.replace(':', '_')}-{runtime}-{name}"
        local.write_text(text, encoding="utf-8", newline=chr(10))
        try:
            adb(serial, "push", str(local), f"{directory}/{name}")
        finally:
            local.unlink(missing_ok=True)
    adb(serial, "shell", "input", "keyevent", "KEYCODE_WAKEUP", check=False)
    adb(serial, "shell", "am", "force-stop", HOST, check=False)
    adb(serial, "shell", "am", "start", "-n", launcher(serial), check=False)
    time.sleep(4)
    marker = f"MSCHECK {token} "
    console = ConsoleLines(serial, lambda line: line.startswith(marker + "done ") or line.startswith(marker + "fatal "))
    announced = False
    try:
        time.sleep(0.5)
        adb(serial, "shell", "am", "start", "-n", RUN_INTENT, "-e", "path", f"{directory}/{main}")
        deadline = time.time() + wait
        while time.time() < deadline and not console.finished.wait(1):
            if not announced and any(line.startswith(marker + "waiting ") for line in list(console.lines)):
                announced = True
                print(f"WAIT {runtime}.record: confirm the screen capture dialog on the device now (Node.js gives up after 30 s)", flush=True)
        time.sleep(1)
    finally:
        console.close()
    steps = {}
    for line in console.lines:
        if line.startswith(marker):
            name, _, raw = line[len(marker):].partition(" ")
            try:
                steps[name] = json.loads(raw)
            except ValueError:
                steps[name] = {"unparsed": raw[:200]}
    return steps


def runtime_files(runtime, **values):
    """The files of one run and the name of the one to start."""
    body = fill(RUNTIME_JS, **values)
    if runtime == "node":
        project = {"name": "mediastudio-check", "type": "node", "main": "main.cjs",
                   "node": {"timeoutMs": 300000, "permissions": NODE_PERMISSIONS}}
        return {"project.json": json.dumps(project, indent=2), "main.cjs": body.replace("@@PRELUDE@@", NODE_PRELUDE) + NODE_TAIL}, "main.cjs"
    return {"mediastudio-check.js": '"bun";' + body.replace("@@PRELUDE@@", BUN_PRELUDE) + BUN_TAIL}, "mediastudio-check.js"


def set_bun_grants(serial, values):
    """Sets the Bun grants [values] (name to "true" / "false" / "absent") and answers their previous values."""
    result = run_script(serial, "grants", fill(GRANT_JS, OUT=f"{REMOTE}/grants.json", GRANTS=json.dumps(values)), timeout=60)
    if not result or result.get("error"):
        report("FAIL", "bun.grants", (result or {}).get("error") or "no answer from the host script")
        return None
    report("INFO", "bun.grants", ", ".join(f"{name} {result['before'].get(name)} -> {result['after'].get(name)}" for name in values))
    return result["before"]


def judge_missing(prefix, key, entry):
    error = entry.get("error") or {}
    ok = error.get("code") == "PLUGIN_UNAVAILABLE" and error.get("isMediaStudioError") and error.get("name") == "MediaStudioError"
    report("PASS" if ok else "FAIL", f"{prefix}.{key}.missingPlugin",
           f"code {error.get('code')}, name {error.get('name')}, instanceof {error.get('isMediaStudioError')}, taskId {error.get('taskId')}")


def check_runtime(serial, runtime, remote_src, with_plugin, record, record_size=None):
    version = installed_version(serial, RUNTIMES[runtime])
    if version is None:
        report("FAIL", f"{runtime}.runtime", "not installed")
        return
    report("INFO", f"{runtime}.runtime", f"versionCode {version}")
    ts = time.strftime("%Y%m%d%H%M%S")
    work = PLUGIN_WORK if with_plugin else REMOTE
    record_path = f"{REMOTE}/record-{runtime}-{ts}.mp4"
    adb(serial, "shell", "mkdir", "-p", REMOTE, check=False)

    def run(grant_check):
        token = uuid.uuid4().hex[:8]
        files, main = runtime_files(runtime, TOKEN=token, SRC=remote_src, WORK=work, TS=ts, RECORD_PATH=record_path,
                                    PLUGIN=str(with_plugin).lower(), RECORD=str(record and not grant_check).lower(),
                                    GRANT_CHECK=str(grant_check).lower(), RECORD_MILLIS=RECORD_MILLIS,
                                    RECORD_OPTIONS=json.dumps(dict(zip(("width", "height"), record_size)) if record_size else {}))
        wait = 60 if grant_check else 180 + (150 if record else 0)
        return run_runtime(serial, runtime, files, main, token, wait), wait

    saved = None
    try:
        if runtime == "bun":
            names = BUN_GRANTS + (BUN_RECORD_GRANTS if record else [])
            saved = set_bun_grants(serial, {name: "false" if name in BUN_GRANTS else "true" for name in names})
            if saved is None:
                return
            steps, wait = run(grant_check=True)
            error = (steps.get("available") or {}).get("error") or {}
            report("PASS" if error.get("code") == "NOT_GRANTED" and error.get("isMediaStudioError") else "FAIL", "bun.notGranted",
                   f"code {error.get('code')}, instanceof {error.get('isMediaStudioError')}" if steps else f"no output within {wait} s")
            if set_bun_grants(serial, {name: "true" for name in BUN_GRANTS}) is None:
                return
        steps, wait = run(grant_check=False)
    finally:
        if saved:
            set_bun_grants(serial, saved)
    p = runtime
    if "fatal" in steps:
        report("FAIL", f"{p}.fatal", str(steps["fatal"])[:200])
    if "done" not in steps:
        report("FAIL", f"{p}.finished", f"no done line within {wait} s ({len(steps)} steps seen)")
    if runtime == "node":
        same = (steps.get("same") or {})
        report("PASS" if same.get("video") is True and same.get("audio") is True else "FAIL", f"{p}.modules",
               f"require('video') === require('autojs6:video') {same.get('video')}, audio {same.get('audio')}")
    available = (steps.get("available") or {}).get("value") or {}
    report("PASS" if available.get("video") is with_plugin and available.get("audio") is with_plugin else "FAIL",
           f"{p}.isAvailable", f"video {available.get('video')}, audio {available.get('audio')}")
    version = steps.get("version") or {}
    if with_plugin:
        report("PASS" if version.get("ok") else "FAIL", f"{p}.version", version.get("value") or error_code(version))
    else:
        report("PASS" if error_code(version) == "PLUGIN_UNAVAILABLE" else "FAIL", f"{p}.version", f"code {error_code(version)}")
    invalid = steps.get("invalidTrim") or {}
    report("PASS" if error_code(invalid) == "INVALID_OPTIONS" else "FAIL", f"{p}.trimWithoutRange", f"code {error_code(invalid)}")
    probe, trim = steps.get("probe") or {}, steps.get("trim") or {}
    probe_async, audio_probe = steps.get("probeAsync") or {}, steps.get("audioProbe") or {}
    tasks, cancel = steps.get("tasks") or {}, steps.get("cancelAll") or {}
    if not with_plugin:
        for key, entry in (("probe", probe), ("trim", trim), ("probeAsync", probe_async), ("audioProbe", audio_probe), ("tasks", tasks)):
            judge_missing(p, key, entry)
    else:
        value = probe.get("value") or {}
        ok = probe.get("ok") and abs((value.get("durationMillis") or 0) - 8000) <= 300 and value.get("hasAudio") is True
        report("PASS" if ok else "FAIL", f"{p}.probe",
               f"{value.get('durationMillis')} ms, {value.get('width')}x{value.get('height')}, audio {value.get('hasAudio')}, "
               f"{value.get('videoCodec')} / {value.get('audioCodec')}" if probe.get("ok") else f"code {error_code(probe)}")
        value = trim.get("value") or {}
        ok = trim.get("ok") and value.get("promise") is True and value.get("ticks", 0) >= 1 and isinstance(value.get("taskId"), (int, float))
        report("PASS" if ok else "FAIL", f"{p}.trim",
               f"Promise {value.get('promise')}, {value.get('durationMillis')} ms in {value.get('millis')} ms, progress "
               f"{value.get('ticks')} (last {value.get('lastPercent')}, stages {value.get('stages')}, task {value.get('tickTaskIds')} / "
               f"result {value.get('taskId')})" if trim.get("ok") else
               f"code {error_code(trim)}, message {(trim.get('error') or {}).get('message', '')[:120]}")
        trimmed = steps.get("probeTrimmed") or {}
        value = trimmed.get("value") or {}
        report("PASS" if trimmed.get("ok") and abs((value.get("durationMillis") or 0) - 3000) <= 400 else "FAIL", f"{p}.probeTrimmed",
               f"{value.get('durationMillis')} ms, audio {value.get('hasAudio')}" if trimmed.get("ok") else f"code {error_code(trimmed)}")
        trim_async = steps.get("trimAsync") or {}
        value = trim_async.get("value") or {}
        ok = trim_async.get("ok") and value.get("promise") is True and abs((value.get("durationMillis") or 0) - 2000) <= 400
        report("PASS" if ok else "FAIL", f"{p}.trimAsync",
               f"Promise {value.get('promise')}, {value.get('durationMillis')} ms, task {value.get('taskId')}" if trim_async.get("ok") else
               f"code {error_code(trim_async)}, message {(trim_async.get('error') or {}).get('message', '')[:120]}")
        value = probe_async.get("value") or {}
        report("PASS" if probe_async.get("ok") and value.get("durationMillis") else "FAIL", f"{p}.probeAsync",
               f"{value.get('durationMillis')} ms" if probe_async.get("ok") else f"code {error_code(probe_async)}")
        value = audio_probe.get("value") or {}
        report("PASS" if audio_probe.get("ok") and abs((value.get("durationMillis") or 0) - 8000) <= 300 else "FAIL", f"{p}.audioProbe",
               f"{value.get('durationMillis')} ms, {value.get('audioCodec')}, {value.get('sampleRate')} Hz, {value.get('channels')} ch"
               if audio_probe.get("ok") else f"code {error_code(audio_probe)}")
        report("PASS" if tasks.get("ok") else "FAIL", f"{p}.tasks",
               json.dumps(tasks.get("value")) if tasks.get("ok") else f"code {error_code(tasks)}")
    report("PASS" if cancel.get("ok") and (with_plugin or cancel.get("value") == 0) else "FAIL", f"{p}.cancelAll",
           json.dumps(cancel.get("value")) if cancel.get("ok") else f"code {error_code(cancel)}")
    if not record:
        return
    request = steps.get("requestScreenCapture") or {}
    report("PASS" if request.get("ok") and request.get("value") is True else "FAIL", f"{p}.requestScreenCapture",
           str(request.get("value")) if request.get("ok") else f"code {error_code(request)}, message {(request.get('error') or {}).get('message', '')[:120]}")
    entry = steps.get("record") or {}
    value = entry.get("value") or {}
    if not entry.get("ok"):
        report("FAIL", f"{p}.record", f"code {error_code(entry)}, message {(entry.get('error') or {}).get('message', '')[:160]}")
        return
    size = adb(serial, "shell", "stat", "-c", "%s", record_path, check=False)
    stops = value.get("stops") or []
    ok = (abs((value.get("durationMillis") or 0) - RECORD_MILLIS) <= 1500 and (value.get("sizeBytes") or 0) > 0
          and size == str(value.get("sizeBytes")) and len(stops) == 1 and "mp4" in value.get("mime", "") and value.get("samePath"))
    report("PASS" if ok else "FAIL", f"{p}.record",
           f"state {value.get('state')} at {value.get('elapsedMillis')} ms, {value.get('width')}x{value.get('height')}, "
           f"reason {value.get('reason')}, {value.get('durationMillis')} ms, "
           f"{value.get('sizeBytes')} B (device {size}), {value.get('mime')}, same path {value.get('samePath')}, onStop {stops}")


def check_rhino_record(serial, record_size):
    """Rhino video.record with the default size (or --record-size), and an explicit size the encoder may reject."""
    ts = time.strftime("%Y%m%d%H%M%S")
    record_path, narrow_path = f"{REMOTE}/record-rhino-{ts}.mp4", f"{REMOTE}/record-rhino-narrow-{ts}.mp4"
    options = json.dumps(dict(zip(("width", "height"), record_size)) if record_size else {})
    report("INFO", "rhino.record", "waiting for the screen capture dialog on the device")
    result = run_script(serial, "rhino-record", fill(RHINO_RECORD_JS, OUT=f"{REMOTE}/rhino-record.json", RECORD_PATH=record_path,
                                                     NARROW_PATH=narrow_path, RECORD_MILLIS=RECORD_MILLIS, RECORD_OPTIONS=options),
                        timeout=240)
    if result is None:
        report("FAIL", "rhino.record", "no result within 240 s")
        return
    request = step(result, "requestScreenCapture")
    report("PASS" if request.get("ok") and request.get("value") is True else "FAIL", "rhino.requestScreenCapture",
           str(request.get("value")) if request.get("ok") else f"code {error_code(request)}")
    entry = step(result, "record")
    screen = result.get("screen") or {}
    if not entry.get("ok"):
        report("FAIL", "rhino.record", f"screen {screen.get('width')}x{screen.get('height')}, code {error_code(entry)}, "
                                       f"message {(entry.get('error') or {}).get('message', '')[:200]}")
        return
    value = entry.get("value") or {}
    size = adb(serial, "shell", "stat", "-c", "%s", record_path, check=False)
    ok = (abs((value.get("durationMillis") or 0) - RECORD_MILLIS) <= 1500 and (value.get("sizeBytes") or 0) > 0
          and size == str(int(value.get("sizeBytes") or 0)) and "mp4" in value.get("mime", "") and value.get("samePath")
          and value.get("width") == value.get("resultWidth") and value.get("height") == value.get("resultHeight"))
    report("PASS" if ok else "FAIL", "rhino.record",
           f"screen {screen.get('width')}x{screen.get('height')} -> {value.get('width')}x{value.get('height')} "
           f"({'--record-size' if record_size else 'default'}), state {value.get('state')}, reason {value.get('reason')}, "
           f"{value.get('durationMillis')} ms, {value.get('sizeBytes')} B (device {size}), {value.get('mime')}")
    narrow = step(result, "narrow")
    if not narrow:
        return
    if narrow.get("ok"):
        report("INFO", "rhino.narrow", f"{(narrow.get('value') or {}).get('width')}x{value.get('height')} accepted by an encoder")
        return
    error = narrow.get("error") or {}
    message = error.get("message", "")
    ok = error.get("code") == "INVALID_OPTIONS" and error.get("isMediaStudioError") and (
        "nearest supported size:" in message or "; supported:" in message)
    report("PASS" if ok else "FAIL", "rhino.narrow", f"code {error.get('code')}, message {message[:300]}")
    exists = adb(serial, "shell", "ls", narrow_path, check=False)
    report("PASS" if "No such file" in exists or not exists.strip() else "FAIL", "rhino.narrowNoFile", exists.strip()[:120] or "absent")


def starts_since(serial, since):
    """ActivityTaskManager events since [since] (device epoch seconds), as (seconds, kind, parcel size or None)."""
    raw = adb(serial, "logcat", "-d", "-v", "epoch", "-T", f"{since:.3f}", "-s", "ActivityTaskManager:I", check=False, timeout=60)
    found = []
    for line in raw.splitlines():
        match = re.match(r"\s*(\d+\.\d+)", line)
        if not match:
            continue
        at = float(match.group(1))
        failed = re.search(r"TransactionTooLargeException: data parcel size (\d+) bytes", line)
        if failed:
            found.append((at, "failed", int(failed.group(1))))
        elif "START u" not in line:
            continue
        elif f"act={ACTION_CREATE_SCRIPT}" in line:
            found.append((at, "create", None))
        elif "org.autojs.autojs.ui.edit.EditActivity" in line:
            found.append((at, "editor", None))
    return found


def editor_instances(serial):
    """The EditActivity records of all tasks (dumpsys activity activities), as a set of record ids."""
    raw = adb(serial, "shell", "dumpsys", "activity", "activities", check=False, timeout=60)
    return set(re.findall(r"ActivityRecord\{(\w+) u\d+ \S+?ui\.edit\.EditActivity\b", raw))


def create_attempt(serial, label, kind, count, suggested, ts, timeout=60):
    """
    Sends one request from a script in the host; returns (detail, sent, creates, editor STARTs, opened, failed parcel
    sizes, result), where opened counts the new editor instances (an EditActivity START alone also appears when the system only brings
    an existing editor task to the front).
    """
    before = editor_instances(serial)
    since = device_epoch(serial)
    result = run_script(serial, f"create-{label}", fill(CREATE_SCRIPT_JS, OUT=f"{REMOTE}/create-{label}.json", KIND=kind,
                                                        COUNT=count, CJK=CJK, TS=ts, ACTION=ACTION_CREATE_SCRIPT, NAME=suggested), timeout=timeout)
    time.sleep(4)
    alive = bool(adb(serial, "shell", "pidof", HOST, check=False))
    events = starts_since(serial, since)
    creates = [t for t, k, _ in events if k == "create"]
    editors = [t for t, k, _ in events if k == "editor" and creates and t >= creates[0]]
    opened = len(editor_instances(serial) - before) if alive else 0
    failed = sorted({size for _, k, size in events if k == "failed"})
    chars = count if kind == 1 else (result or {}).get("chars", 0)
    utf8 = chars * 3 if kind == 1 else chars
    sent = (result or {}).get("started")
    if failed:
        outcome = f"launch transaction failed (parcel {'/'.join(map(str, failed))} B), host process killed"
    elif result is None:
        outcome = "no script result (host process gone?)"
    elif not sent:
        outcome = f"sender threw {result.get('exception')}"
    elif not creates:
        outcome = "no CREATE_SCRIPT START in logcat"
    elif editors and opened:
        outcome = f"editor opened (+{opened} editor instance)"
    elif editors:
        outcome = "editor START without a new editor instance (an existing editor task was brought to the front)"
    else:
        outcome = "refused by the host (no editor START)"
    detail = (f"{chars} chars, {utf8} B UTF-8: {outcome}; host process alive {alive}"
              + (f", file exists {result.get('fileExists')}" if result and suggested else ""))
    return detail, sent, creates, editors, opened, failed, result


def check_create_script(serial, screenshot_dir, measure_binder):
    denied = adb_all(serial, "shell", "am", "start", "-a", ACTION_CREATE_SCRIPT, "-p", HOST, "--es", "code", "1")
    ok = "Permission Denial" in denied or "SecurityException" in denied
    report("PASS" if ok else "FAIL", "createScript.shellCaller",
           "refused (Permission Denial)" if ok else denied.splitlines()[-1][:160] if denied else "no output")
    ts = time.strftime("%Y%m%d%H%M%S")
    name = f"mediastudio-check-{ts}.js"
    attempts = [
        ("utf8-over-512k", 1, 180000, "", "refuse"),
        ("ascii-over-200k", 2, 210000, "", "refuse"),
        ("ascii-199k", 2, 199000, "", "accept"),
        ("small", 3, 0, name, "accept"),
    ]
    for label, kind, count, suggested, expected in attempts:
        detail, sent, creates, editors, opened, failed, result = create_attempt(serial, label, kind, count, suggested, ts)
        if expected == "refuse":
            ok = sent and creates and not editors and opened == 0 and not failed
        else:
            ok = sent and creates and opened == 1 and not failed and (not suggested or result.get("fileExists") is False)
        report("PASS" if ok else "FAIL", f"createScript.{label}", detail)
    shot = screenshot(serial, screenshot_dir, "editor")
    if shot:
        report("INFO", "createScript.screenshot", str(shot))
    if measure_binder:
        smallest = None
        for label, count in (("binder-520k", 260000), ("binder-700k", 350000)):
            detail, _, _, _, _, failed, _ = create_attempt(serial, label, 1, count, "", ts, timeout=90)
            report("INFO", f"createScript.{label}", detail)
            if failed:
                smallest = min([smallest or failed[0]] + failed)
        report("INFO", "createScript.binderBound",
               f"smallest failed launch parcel {smallest} B" if smallest else "no launch transaction failed")


def verdicts_since(serial, since):
    """The CREATE_SCRIPT verdicts logged since [since] (device epoch seconds): "accepted" or the error code of a refusal."""
    raw = adb(serial, "logcat", "-d", "-v", "epoch", "-T", f"{since:.3f}", "-s", f"{CREATE_SCRIPT_TAG}:I", check=False, timeout=60)
    return [match.group(2) or "accepted" for match in re.finditer(r"CREATE_SCRIPT (accepted|refused: (\w+))", raw)]


def content_copies(serial):
    """The URI mode copies of the host as {file name: MD5}, or None when run-as is refused (a host that is not debuggable)."""
    raw = adb_all(serial, "shell", f"run-as {HOST} sh -c 'cd {CONTENT_DIRECTORY} 2>/dev/null && md5sum * 2>/dev/null; echo run-as-ok'")
    if "run-as-ok" not in raw:
        return None
    return {parts[1]: parts[0] for parts in (line.split() for line in raw.splitlines()) if len(parts) == 2 and len(parts[0]) == 32}


def md5(path):
    digest = hashlib.md5()
    digest.update(Path(path).read_bytes())
    return digest.hexdigest()


def create_uri_attempt(serial, label, uri, name="", both=False):
    """Sends one codeUri request from a script in the host; returns (script result, verdicts, new editor instances, new copies or None)."""
    editors = editor_instances(serial)
    copies = content_copies(serial)
    since = device_epoch(serial)
    result = run_script(serial, f"uri-{label}", fill(CREATE_URI_JS, OUT=f"{REMOTE}/uri-{label}.json", ACTION=ACTION_CREATE_SCRIPT, URI=uri,
                                                     BOTH="true" if both else "false", NAME=name), timeout=60)
    verdicts = []
    deadline = time.time() + 15
    while time.time() < deadline and not verdicts:
        time.sleep(1)
        verdicts = verdicts_since(serial, since)
    time.sleep(3)
    opened = len(editor_instances(serial) - editors)
    after = content_copies(serial)
    added = None if copies is None or after is None else {k: v for k, v in after.items() if k not in copies}
    return result, verdicts, opened, added


def check_create_uri(serial, screenshot_dir):
    ts = time.strftime("%Y%m%d%H%M%S")
    storage = REMOTE.replace("/sdcard/", "/storage/emulated/0/", 1)
    line = "// " + "a" * 96 + "\n"
    contents = {
        "small": f"// {URI_SMALL_MARKER} {ts}\n// 中文 UTF-8\nconsole.log(\"{URI_SMALL_MARKER}\");\n".encode("utf-8"),
        "large": (line * (URI_LARGE_BYTES // len(line))).encode("ascii"),
        "over": (line * (URI_OVER_BYTES // len(line))).encode("ascii"),
    }
    names = {key: f"uri-{key}-{ts}.js" for key in contents}
    digests = {}
    adb(serial, "shell", "mkdir", "-p", REMOTE)
    for key, data in contents.items():
        local = Path(tempfile.gettempdir()) / f"mediastudio-check-{serial.replace(':', '_')}-{names[key]}"
        local.write_bytes(data)
        digests[key] = md5(local)
        adb(serial, "push", str(local), f"{REMOTE}/{names[key]}")
        local.unlink(missing_ok=True)
    paths = {key: f"{storage}/{names[key]}" for key in contents}
    found = run_script(serial, "uri-lookup", fill(MEDIA_LOOKUP_JS, OUT=f"{REMOTE}/uri-lookup.json", PATHS=json.dumps(list(paths.values()))), timeout=60)
    uris = {key: ((found or {}).get("uris") or {}).get(path) for key, path in paths.items()}
    ok = all(uris.values())
    report("PASS" if ok else "FAIL", "createUri.mediaStore",
           ", ".join(f"{key} {uri}" for key, uri in uris.items()) if ok else f"not indexed: {(found or {}).get('error') or uris}")
    if not ok:
        return
    debuggable = content_copies(serial) is not None
    report("INFO", "createUri.copies", "read with run-as" if debuggable else "run-as refused (host not debuggable): copy MD5 not checked")
    suggested = f"mediastudio-check-uri-{ts}.js"
    documents = "content://com.android.externalstorage.documents/document/primary%3ADownload%2F" + \
                REMOTE.rsplit("/", 1)[-1] + "%2F" + names["small"]
    attempts = [
        ("small", uris["small"], suggested, False, "accepted", "small"),
        ("large", uris["large"], "", False, "accepted", "large"),
        ("over-4m", uris["over"], "", False, "CODE_TOO_LARGE", None),
        ("documents-without-grant", documents, "", False, "CODE_URI_DENIED", None),
        ("own-provider", f"content://{HOST}.fileprovider/cache/{names['small']}", "", False, "CODE_URI_DENIED", None),
        ("own-provider-user-prefix", f"content://0@{HOST}.fileprovider/cache/{names['small']}", "", False, "CODE_URI_DENIED", None),
        ("missing-id", "content://media/external/file/2147480000", "", False, "CODE_URI_UNREADABLE", None),
        ("file-scheme", f"file://{paths['small']}", "", False, "INVALID_REQUEST", None),
        ("code-and-uri", uris["small"], "", True, "INVALID_REQUEST", None),
    ]
    for label, uri, name, both, expected, content in attempts:
        result, verdicts, opened, added = create_uri_attempt(serial, label, uri, name, both)
        sent = (result or {}).get("started")
        detail = f"verdict {'/'.join(verdicts) or 'none'}, +{opened} editor instance"
        if not sent:
            detail += f", sender threw {(result or {}).get('exception')}"
        if expected == "accepted":
            copy_ok = True
            if added is not None:
                copy_ok = list(added.values()) == [digests[content]]
                detail += f", copy MD5 {'matches' if copy_ok else 'differs from'} the pushed file ({len(added)} new)"
            if name:
                detail += f", file exists {(result or {}).get('fileExists')}"
            ok = sent and verdicts == ["accepted"] and opened == 1 and copy_ok and (not name or (result or {}).get("fileExists") is False)
        else:
            left = bool(added)
            if added is not None:
                detail += f", copy left {left}"
            ok = sent and verdicts == [expected] and opened == 0 and not left
        report("PASS" if ok else "FAIL", f"createUri.{label}", detail)
        if content:
            shot = screenshot(serial, screenshot_dir, f"editor-uri-{content}")
            if shot:
                report("INFO", f"createUri.{label}.screenshot", str(shot))
    left = content_copies(serial)
    if left is not None:
        report("INFO", "createUri.copiesHeld", f"{len(left)} copies under {CONTENT_DIRECTORY} (kept while their editors are open)")


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--host-apk", type=Path)
    parser.add_argument("--install-host", action="store_true")
    parser.add_argument("--src", type=Path, help="an MP4 of about 8 s with an audio track, for the plugin chain")
    parser.add_argument("--screenshot", type=Path, help="a directory for the Plugin Center and editor screenshots")
    parser.add_argument("--skip-api", action="store_true")
    parser.add_argument("--skip-center", action="store_true")
    parser.add_argument("--skip-create-script", action="store_true")
    parser.add_argument("--skip-create-uri", action="store_true")
    parser.add_argument("--measure-binder", action="store_true", help="also send requests over the Binder bound (kills the host process)")
    parser.add_argument("--runtimes", default="", help="node, bun or node,bun: the facades of the Node.js / Bun runtimes")
    parser.add_argument("--record", action="store_true",
                        help="also record the screen for 5 s with Rhino and each of --runtimes (someone confirms the screen capture dialog on the device)")
    parser.add_argument("--record-size", default="", help="with --record: WxH passed to video.record instead of the default size")
    parser.add_argument("--keep", action="store_true")
    args = parser.parse_args()
    serial = args.serial
    runtimes = [name.strip() for name in args.runtimes.split(",") if name.strip()]
    unknown = [name for name in runtimes if name not in RUNTIMES]
    if unknown:
        parser.error(f"unknown runtime {', '.join(unknown)} (node, bun)")
    record_size = None
    if args.record_size:
        match = re.fullmatch(r"(\d+)x(\d+)", args.record_size)
        if not match:
            parser.error("--record-size must look like 720x1648")
        record_size = (int(match.group(1)), int(match.group(2)))

    if args.install_host and args.host_apk:
        out = subprocess.run(["adb", "-s", serial, "install", "-r", "-d", str(args.host_apk)], capture_output=True, text=True, timeout=600)
        report("PASS" if out.returncode == 0 and "Success" in out.stdout else "FAIL", "host.install",
               ((out.stdout + out.stderr).strip().splitlines() or ["no output"])[-1])
    version = installed_version(serial, HOST)
    sdk = adb(serial, "shell", "getprop", "ro.build.version.sdk", check=False)
    report("INFO", "host", f"versionCode {version}, API {sdk}")
    if args.host_apk:
        same = installed_sha256(serial, HOST) == sha256(args.host_apk)
        report("PASS" if same else "FAIL", "host.apk", "installed base.apk matches --host-apk" if same else "base.apk differs from --host-apk")
    plugin_version = installed_version(serial, PLUGIN)
    with_plugin = plugin_version is not None
    report("INFO", "plugin", f"versionCode {plugin_version}" if with_plugin else "not installed")
    if with_plugin:
        for action, category in SERVICES:
            found = query_services(serial, action, category)
            report("PASS" if found else "FAIL", f"plugin.service {action.rsplit('.', 1)[-1]}", ", ".join(found) or "not resolved")

    remote_src = None
    if not args.skip_api or runtimes:
        if with_plugin and not (args.src and args.src.is_file()):
            report("FAIL", "api", "--src is required when the plugin is installed")
        else:
            remote_src = push_source(serial, args.src, with_plugin)
    if remote_src and not args.skip_api:
        check_api(serial, remote_src, with_plugin)
    if args.record:
        check_rhino_record(serial, record_size)
    if remote_src:
        for runtime in runtimes:
            check_runtime(serial, runtime, remote_src, with_plugin, args.record, record_size)
    if with_plugin and not args.keep:
        adb(serial, "shell", "rm", "-rf", PLUGIN_WORK, check=False)
    if not args.skip_center:
        result = run_script(serial, "center", fill(CENTER_JS, CENTER=CENTER_CLASS, OUT=f"{REMOTE}/center.json"), timeout=60)
        time.sleep(5)
        shot = screenshot(serial, args.screenshot, "plugin-center")
        report("PASS" if result and result.get("started") else "FAIL", "center.open", str(shot) if shot else "no screenshot directory")
    if not args.skip_create_script:
        check_create_script(serial, args.screenshot, args.measure_binder)
    if not args.skip_create_uri:
        check_create_uri(serial, args.screenshot)
    if not args.keep:
        adb(serial, "shell", "rm", "-rf", REMOTE, check=False)

    failed = results.count("FAIL")
    print(f"SUMMARY: {results.count('PASS')} passed, {failed} failed, {results.count('INFO')} info")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
