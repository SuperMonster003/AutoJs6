"""Checks the xlsx module on a device from Rhino, Node.js and Bun (3-Tally Sheet roadmap P1.4, appendix B.8, Q12 / Q16 / Q25 / Q30 / Q31 / Q35 / Q36).

Usage: py -3.12 -I tools/xlsx/device_xlsx_runtimes_check.py -s SERIAL [--parts rhino,node,bun] [--grant-storage]
       [--rows N] [--keep]

Preconditions: the host, 3-Tally Sheet and the runtimes under test are installed (this script installs nothing); the host
carries the plugin's signing certificate and is new enough for the plugin (requiresHostVersion). The host reads the
scripts and data under /sdcard/Download, so it needs all files access: --grant-storage sets the app op
MANAGE_EXTERNAL_STORAGE of the host to allow (meant for a read-only AVD, where nothing persists).

rhino: one host script (run through RunIntentActivity, the verdicts written to a JSON file) replays appendix B.8:
  the write example (header style, number formats, auto column widths, freeze, auto filter, formulas) and its read
  back (rows, object rows with header, cell details), the object layer example (append, conditional format, validation,
  merge, set, save, close) and its read back, the streaming writer with 200,000 rows and the stream read with eachRow
  (timings), a GB18030 csv with sniff, convert / toCsv / mergeAsync (3-Tally Sheet P2.8, a plugin without it rejects:
  reported as INFO with the code), encrypt and reading with no / a wrong / the right password, and writeAsync with
  onProgress. The viewer example is left to the viewer checks (P3.4). End to end checks of the host decisions:
  Q12 (b) header: false for csv writes and the writer (csv and xlsx), Q16 (a) save({ password: null | '' }) removing
  the encryption and save() keeping it, Q25 (b) append with layout options (styles reach only the appended rows) and
  an existing csv refusing them with INVALID_ARGUMENT, Q30 (b) split with header: false (row 1 not repeated) next to
  the default and a non-boolean header refused by the host, Q31 (c) merge with outputPassword (a string, null, '' or
  none, which keeps the password of input 1 with a warning) and a csv target with a password refused by the host,
  Q35 (a) selectable 'cell' and an invalid value refused before a viewer opens, Q36 (b) a second view taking over the
  visible viewer while AutoJs6 is behind it (the first session answers SESSION_CLOSED, its close event says replaced),
  then close({ finish: true }). The viewer steps run first, while AutoJs6 is surely in the foreground.
node / bun: the same script in a Node project (project.json declares files and files.write) and in a Bun project
  (project.json sets bun.timeoutMs; host.xlsx with the grant xlsx.control, set for the run and restored afterwards): write a sheet of 1,000 rows with dates
  (onProgress), read it back (equal values, Date round trip), write N rows (default 100,000) through createWriter /
  addRow / close({ onProgress }) (D106, Q40), stream them back with for await over sheet.eachRow (D107), and stop a
  callback eachRow after the third chunk, then split with header: false and merge with outputPassword (Q30 (b),
  Q31 (c)); Node also calls sheetNames from a Worker. Timings are reported.

A plugin older than versionCode 33 (split header, merge outputPassword) or 35 (viewer takeover) ignores those keys:
such checks are reported as INFO. Nothing answers a dialog or taps the screen (the viewer is opened and closed by the
script). Output: PASS / FAIL / INFO per check with the key values. The device directory is removed afterwards unless
--keep is given.

zh-CN: 在设备上从 Rhino, Node.js 与 Bun 检查 xlsx 模块 (3-Tally Sheet 路线图 P1.4, 附录 B.8, Q12 / Q16 / Q25 / Q30 / Q31 / Q35 / Q36). 前提: 宿主, 3-Tally Sheet 与
要测的运行时都已安装 (本脚本不安装任何包), 宿主带插件的签名证书且版本满足插件的 requiresHostVersion. 宿主从 /sdcard/Download 读取脚本与数据,
需要所有文件访问权限: --grant-storage 把宿主的 MANAGE_EXTERNAL_STORAGE 应用操作设为 allow (用于只读 AVD, 不留状态).
rhino: 一段宿主脚本 (经 RunIntentActivity 运行, 结论写入 JSON 文件) 重放附录 B.8: 写入示例 (表头样式, 数字格式, 自动列宽, 冻结, 自动筛选,
公式) 及读回 (行, 带表头的对象行, 单元格详情), 对象层示例 (append, 条件格式, 数据有效性, 合并, set, save, close) 及读回, 20 万行流式写与
eachRow 流式读 (计时), GB18030 csv 与 sniff, convert / toCsv / mergeAsync (3-Tally Sheet P2.8, 没有该阶段的插件会拒绝, 按 INFO 报告错误码),
encrypt 及不带密码 / 错误密码 / 正确密码读取, 带 onProgress 的 writeAsync. 查看器示例留给查看器检查 (P3.4). 宿主决定的端到端检查:
Q12 (b) 写 csv 与写入器 (csv 与 xlsx) 的 header: false, Q16 (a) save({ password: null | '' }) 去除加密与 save() 保留加密, Q25 (b) 带版式
选项的 append (样式只作用于追加的行) 与已有 csv 以 INVALID_ARGUMENT 拒绝版式选项, Q30 (b) header 为 false 的 split (第 1 行不重复) 与默认形态对照,
非布尔 header 由宿主拒绝, Q31 (c) 带 outputPassword 的 merge (字符串, null, '' 与不写; 不写时沿用输入 1 的密码并附警告), csv 目标带密码由宿主拒绝,
Q35 (a) selectable 为 'cell' 以及无效值在打开查看器之前被拒绝, Q36 (b) AutoJs6 位于查看器之后时第二个 view 接管可见的查看器 (第一个会话应答
SESSION_CLOSED, 其 close 事件的原因为 replaced), 最后 close({ finish: true }). 查看器步骤放在最前, 此时 AutoJs6 一定在前台.
node / bun: 同一段脚本在 Node 项目 (project.json 声明 files 与 files.write) 与 Bun 项目 (project.json 设置 bun.timeoutMs; host.xlsx, 授权
xlsx.control 只在本次运行期间设置, 结束后还原) 中运行: 写 1000 行带日期的工作表 (onProgress) 并读回 (值相等, Date 往返), 经 createWriter / addRow / close({ onProgress })
写 N 行 (默认 10 万, D106, Q40), 用 for await 遍历 sheet.eachRow 流式读回 (D107), 回调形态的 eachRow 在第三块后停止, 然后是 header 为 false 的
split 与带 outputPassword 的 merge (Q30 (b), Q31 (c)); Node 另从 Worker 调用 sheetNames. 报告各项耗时. 插件 versionCode 低于 33 (split header,
merge outputPassword) 或 35 (查看器接管) 时忽略这些键, 相应检查按 INFO 报告. 不点按, 不应答对话框 (查看器由脚本打开与关闭). 输出每项 PASS / FAIL /
INFO 与关键数值. 设备目录在结束后删除, 除非给出 --keep.
"""

import argparse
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
RUN_INTENT = f"{HOST}/org.autojs.autojs.external.open.RunIntentActivity"
REMOTE = "/sdcard/Download/autojs6-xlsx-runtimes-check"
DATA = f"{REMOTE}/data"
PLUGIN = "io.github.supermonster003.autojs6.plugin.three.tally.sheet"
RUNTIMES = {"node": "io.github.supermonster003.autojs6.plugin.nodejs", "bun": "io.github.supermonster003.autojs6.plugin.bun.runtime"}
BUN_GRANT = "xlsx.control"
CONSOLE_PREFIX = re.compile(r"^\d\d:\d\d:\d\d\.\d{3}/[A-Z]: ")
# Rejections of convert / toCsv / merge from a plugin before 3-Tally Sheet P2.8. zh-CN: P2.8 之前的插件对 convert / toCsv / merge 的拒绝.
NOT_YET = {"UNSUPPORTED", "UNSUPPORTED_OPERATION", "NOT_IMPLEMENTED", "FEATURE_UNAVAILABLE", "INTERNAL"}
# The first plugin versionCodes with split header / merge outputPassword (6459e4b) and the viewer takeover (01241be); an
# older plugin ignores the keys, which is reported as INFO. zh-CN: 首个支持 split header / merge outputPassword (6459e4b) 与查看器接管
# (01241be) 的插件 versionCode; 更早的插件忽略这些键, 按 INFO 报告.
PLUGIN_Q30_Q31 = 33
PLUGIN_Q36 = 35

RHINO_JS = """
var OUT = "@@OUT@@", D = "@@DATA@@";
var r = {};
function brief(e) {
    return { code: e && e.code !== undefined && e.code !== null ? String(e.code) : null, message: String((e && e.message) || e).slice(0, 200) };
}
function save() { files.write(OUT + ".part", JSON.stringify(r)); }
function step(name, fn) {
    var t = Date.now();
    try { r[name] = { ok: true, value: fn(), ms: Date.now() - t }; } catch (e) { r[name] = { ok: false, error: brief(e), ms: Date.now() - t }; }
    save();
}
function styleOf(sheet, ref) { var d = sheet.cell(ref, { cells: true }); return d ? JSON.stringify(d.style === undefined ? null : d.style) : null; }
function withBook(path, options, fn) { var wb = xlsx.open(path, options || {}); try { return fn(wb, wb.sheet(1)); } finally { wb.close(); } }
files.ensureDir(D + "/x");

step("available", function () { return xlsx.isAvailable(); });

// Q35 (a) and Q36 (b) first, while AutoJs6 is surely in the foreground (MainActivity was just resumed): selectable values,
// then a second view taking over the visible viewer with AutoJs6 behind it. zh-CN: Q35 (a) 与 Q36 (b) 放在最前, 此时 AutoJs6
// 一定在前台 (刚恢复 MainActivity): selectable 的取值, 然后在 AutoJs6 位于查看器之后时由第二个 view 接管可见的查看器.
function visibleState(session) {
    for (var i = 0; i < 60; i++) { var s = session.state(); if (s.visible) return s; sleep(250); }
    return session.state();
}
var firstView = null, secondView = null;
step("q35Invalid", function () { return String(xlsx.view([['k', 'v'], ['a', 1]], { selectable: 'bogus' })); });
step("q35Cell", function () {
    firstView = xlsx.view([['k', 'v'], ['a', 1]], { title: 'Q35', selectable: 'cell' });
    firstView.on('close', function (e) { r.q36FirstClose = { ok: true, value: { reason: e.reason } }; save(); });
    var s = visibleState(firstView);
    return { visible: s.visible, rows: s.rows };
});
step("q36Replace", function () {
    if (!firstView) throw new Error('the first viewer session did not open');
    secondView = xlsx.view([['x'], [1], [2]], { title: 'Q36', selectable: 'row' });
    var s = visibleState(secondView), first = null;
    try { first = firstView.state().visible; } catch (e) { first = brief(e).code; }
    return { visible: s.visible, rows: s.rows, first: first };
});
step("q36Finish", function () {
    var closed = [];
    [secondView, firstView].forEach(function (session) {
        if (!session) return;
        try { session.close({ finish: true }); closed.push('ok'); } catch (e) { closed.push(brief(e).code); }
    });
    return closed;
});

var report = D + "/report.xlsx";
step("b8Write", function () {
    var res = xlsx.write(report, [
        ['Item', 'Qty', 'Price', 'Total'],
        ['Pen', 3, 1.5, { f: 'B2*C2' }],
        ['Book', 2, 12, { f: 'B3*C3' }],
    ], {
        styles: { header: { font: { bold: true }, fill: '#DDEBF7' }, columns: { C: { numFmt: '0.00' }, D: { numFmt: '0.00' } } },
        columnWidths: 'auto', freeze: { rows: 1 }, autoFilter: 'A1:D3',
    });
    return { rows: res.sheets[0].rows, cols: res.sheets[0].cols, sizeBytes: res.sizeBytes, warnings: res.warnings.length };
});
step("b8Read", function () {
    var rows = xlsx.read(report, { sheet: 'Sheet1' });
    var items = xlsx.read(report, { header: true, range: 'A1:D3' });
    return { rows: rows.length, first: rows[0], items: items.length, item0: items[0].Item, qty0: items[0].Qty };
});
step("b8Cells", function () {
    return withBook(report, null, function (wb, sh) {
        var d2 = sh.cell('D2', { cells: true });
        return { a1: styleOf(sh, 'A1'), a2: styleOf(sh, 'A2'), c2: styleOf(sh, 'C2'), d2f: d2.f, d2v: d2.v };
    });
});
// The same write with header: true, which makes the first array row the header row of styles.header (D64).
// zh-CN: 同样的写入加 header: true, 首个数组行才是 styles.header 的表头行 (D64).
step("b8HeaderTrue", function () {
    var path = D + "/report-header.xlsx";
    xlsx.write(path, [['Item', 'Qty', 'Price', 'Total'], ['Pen', 3, 1.5, { f: 'B2*C2' }], ['Book', 2, 12, { f: 'B3*C3' }]], {
        header: true,
        styles: { header: { font: { bold: true }, fill: '#DDEBF7' }, columns: { C: { numFmt: '0.00' }, D: { numFmt: '0.00' } } },
        columnWidths: 'auto', freeze: { rows: 1 }, autoFilter: 'A1:D3',
    });
    var rows = xlsx.read(path);
    return withBook(path, null, function (wb, sh) { return { rows: rows.length, a1: styleOf(sh, 'A1'), a2: styleOf(sh, 'A2'), b1: styleOf(sh, 'B1') }; });
});
step("b8Object", function () {
    var wb = xlsx.open(report);
    var sh = wb.sheet(1);
    sh.append([['Ink', 1, 4, { f: 'B4*C4' }]]);
    sh.addConditionalFormat('D2:D4', { type: 'cellIs', operator: 'gt', value: 10, style: { font: { color: '#C00000', bold: true } } });
    sh.addValidation('B2:B4', { type: 'whole', operator: 'between', min: 0, max: 999, error: { title: 'Qty', text: '0-999' } });
    sh.merge('A6:D6'); sh.set('A6', 'Generated by AutoJs6');
    var res = wb.save();
    wb.close();
    return { sizeBytes: res && res.sizeBytes };
});
step("b8ObjectRead", function () {
    var rows = xlsx.read(report);
    return withBook(report, null, function (wb, sh) {
        return { rows: rows.length, a4: sh.cell('A4'), a6: sh.cell('A6'), d4f: sh.cell('D4', { cells: true }).f,
            cf: sh.conditionalFormats().length, dv: sh.validations().length, merges: JSON.stringify(sh.merges()) };
    });
});

var big = D + "/big.xlsx", N = @@RHINO_ROWS@@;
step("streamWrite", function () {
    var w = xlsx.createWriter(big, { sheet: 'Data', header: ['id', 'value'] });
    for (var i = 1; i <= N; i++) w.addRow([i, Math.random()]);
    var res = w.close();
    return { rows: res.sheets[0].rows, sizeBytes: res.sizeBytes };
});
step("streamRead", function () {
    var src = xlsx.open(big, { mode: 'stream' });
    var batches = 0, lastStart = 0;
    try {
        var count = src.sheet(1).eachRow(function (batch, startRow) { batches++; lastStart = startRow; }, { batch: 1000 });
        return { count: count, batches: batches, lastStart: lastStart };
    } finally { src.close(); }
});

var legacy = D + "/legacy.csv";
step("csvWrite", function () {
    // Eight rows: juniversalchardet answers nothing for a sample of two rows (27 bytes). zh-CN: 八行: 两行 (27 字节) 的样本 juniversalchardet 不给结论.
    var fruits = ['苹果', '香蕉', '橙子', '西瓜', '葡萄', '草莓', '桃子', '樱桃'];
    var res = xlsx.write(legacy, [['名称', '数量']].concat(fruits.map(function (name, i) { return [name, i + 3]; })), { encoding: 'GB18030' });
    return { format: res.format, sizeBytes: res.sizeBytes };
});
step("sniff", function () { return xlsx.sniff(legacy); });
step("csvRead", function () { var rows = xlsx.read(legacy); return { rows: rows.length, a1: rows[0][0] }; });
step("convert", function () { var res = xlsx.convert(legacy, D + "/legacy-utf8.csv", { encoding: 'UTF-8', bom: true }); return { format: res.format }; });
step("toCsv", function () { var res = xlsx.toCsv(report, D + "/report.csv", { encoding: 'GBK', bom: false }); return { format: res.format }; });

var locked = D + "/report-locked.xlsx";
step("encrypt", function () { var res = xlsx.encrypt(report, locked, { password: 'open' }); return { sizeBytes: res.sizeBytes }; });
step("lockedNoPassword", function () { return xlsx.read(locked).length; });
step("lockedWrongPassword", function () { return xlsx.read(locked, { password: 'nope' }).length; });
step("lockedRead", function () { return xlsx.read(locked, { password: 'open' }).length; });

// Q12 (b): header false. zh-CN: Q12 (b): header 为 false.
var objects = [{ a: 1, b: 'x' }, { a: 2, b: 'y' }];
step("q12CsvNoHeader", function () { xlsx.write(D + "/q12.csv", objects, { header: false }); var rows = xlsx.read(D + "/q12.csv"); return { rows: rows.length, first: rows[0] }; });
step("q12CsvDefault", function () { xlsx.write(D + "/q12d.csv", objects); var rows = xlsx.read(D + "/q12d.csv"); return { rows: rows.length, first: rows[0] }; });
step("q12WriterCsv", function () {
    var w = xlsx.createWriter(D + "/q12w.csv", { header: false }); w.addRows(objects); w.close();
    var rows = xlsx.read(D + "/q12w.csv"); return { rows: rows.length, first: rows[0] };
});
step("q12WriterXlsx", function () {
    var w = xlsx.createWriter(D + "/q12w.xlsx", { header: false }); w.addRows(objects); w.close();
    var rows = xlsx.read(D + "/q12w.xlsx"); return { rows: rows.length, first: rows[0] };
});

// Q16 (a): save({ password: null | '' }) removes the encryption, save() keeps it. zh-CN: Q16 (a): 去除加密与保留加密.
var plain = [['k', 'v'], ['a', 1], ['b', 2]];
["q16Null", "q16Empty", "q16Keep"].forEach(function (name) {
    var path = D + "/" + name + ".xlsx";
    step(name + "Write", function () { xlsx.write(path, plain, { password: 'pw' }); try { xlsx.read(path); return 'readable'; } catch (e) { return brief(e).code; } });
    step(name, function () {
        var wb = xlsx.open(path, { password: 'pw' });
        if (name === "q16Null") wb.save({ password: null }); else if (name === "q16Empty") wb.save({ password: '' }); else wb.save();
        wb.close();
        var info = null, read = null;
        try { info = xlsx.info(path).encrypted; } catch (e) { info = brief(e).code; }
        try { read = xlsx.read(path).length; } catch (e) { read = brief(e).code; }
        return { encrypted: info, read: read, withPassword: name === "q16Keep" ? xlsx.read(path, { password: 'pw' }).length : null };
    });
});

// Q25 (b): append with layout options. zh-CN: Q25 (b): 带版式选项的 append.
var q25 = D + "/q25.xlsx";
step("q25Append", function () {
    xlsx.write(q25, [['name', 'n'], ['a', 1]]);
    var res = xlsx.append(q25, [['b', 2], ['c', 3]], { styles: { body: { font: { bold: true } } }, columnWidths: 'auto', freeze: { rows: 1 } });
    return { rows: res.sheets[0].rows };
});
step("q25Read", function () {
    var rows = xlsx.read(q25);
    return withBook(q25, null, function (wb, sh) { return { rows: rows.length, a2: styleOf(sh, 'A2'), a3: styleOf(sh, 'A3'), a4: styleOf(sh, 'A4') }; });
});
step("q25CsvLayout", function () {
    xlsx.write(D + "/q25.csv", [['name', 'n'], ['a', 1]]);
    return xlsx.append(D + "/q25.csv", [['b', 2]], { styles: { body: { font: { bold: true } } } }).sheets[0].rows;
});
step("q25CsvPlain", function () { xlsx.append(D + "/q25.csv", [['b', 2]]); return xlsx.read(D + "/q25.csv").length; });

// Q30 (b): split with header: false (row 1 is data). zh-CN: Q30 (b): header 为 false 的 split (第 1 行是数据).
var q30 = D + "/q30.xlsx";
function splitSummary(res) {
    var rows = [];
    for (var i = 0; i < res.paths.length; i++) rows.push(xlsx.read(res.paths[i]).length);
    return { outputs: res.paths.length, rows: rows, second: res.paths.length > 1 ? xlsx.read(res.paths[1])[0] : null };
}
step("q30Header", function () {
    xlsx.write(q30, [['k', 'v'], ['a', 1], ['b', 2], ['c', 3], ['d', 4]]);
    return splitSummary(xlsx.split(q30, D + "/q30h", { by: { rows: 2 } }));
});
step("q30NoHeader", function () { return splitSummary(xlsx.split(q30, D + "/q30n", { by: { rows: 2 }, header: false })); });
step("q30Type", function () { return xlsx.split(q30, D + "/q30t", { by: { rows: 2 }, header: 'no' }).paths.length; });

// Q31 (c): merge with outputPassword (input 1 is report-locked.xlsx, opened with 'open'). zh-CN: Q31 (c): 带 outputPassword 的 merge.
function readOrCode(path, options) { try { return xlsx.read(path, options || {}).length; } catch (e) { return brief(e).code; } }
[["q31Default", undefined], ["q31Own", 'pw2'], ["q31Null", null], ["q31Empty", '']].forEach(function (pair) {
    step(pair[0], function () {
        var out = D + "/" + pair[0] + ".xlsx", options = { passwords: ['open', null], sheetNames: ['L', 'P'] };
        if (pair[1] !== undefined) options.outputPassword = pair[1];
        var res = xlsx.merge([locked, q30], out, options);
        return { warnings: res.warnings.length, plain: readOrCode(out), open: readOrCode(out, { password: 'open' }), pw2: readOrCode(out, { password: 'pw2' }) };
    });
});
step("q31Csv", function () { return xlsx.merge([q30, q30], D + "/q31.csv", { mode: 'rows', outputPassword: 'pw2' }).format; });

// Async forms last: writeAsync with onProgress, then mergeAsync from B.8. zh-CN: 最后是 Async 形态.
var progress = 0, rowsAsync = [['id', 'value']];
for (var i = 1; i <= 1000; i++) rowsAsync.push([i, i * 2]);
var t0 = Date.now();
xlsx.writeAsync(D + "/async.xlsx", rowsAsync, { onProgress: function () { progress++; } })
    .then(function (v) { r.writeAsync = { ok: true, value: { rows: v.sheets[0].rows, progress: progress }, ms: Date.now() - t0 }; },
        function (e) { r.writeAsync = { ok: false, error: brief(e), ms: Date.now() - t0 }; })
    .then(function () {
        save();
        t0 = Date.now();
        return xlsx.mergeAsync([report, D + "/async.xlsx"], D + "/ab.xlsx", { mode: 'rows', header: true, onProgress: function () {} });
    })
    .then(function (v) { r.mergeAsync = { ok: true, value: { rows: v.sheets[0].rows }, ms: Date.now() - t0 }; },
        function (e) { r.mergeAsync = { ok: false, error: brief(e), ms: Date.now() - t0 }; })
    .then(function () { files.write(OUT, JSON.stringify(r)); });
"""

RUNTIME_JS = """
const TOKEN = "@@TOKEN@@", D = "@@DATA@@", N = @@ROWS@@;
const pause = ms => new Promise(resolve => setTimeout(resolve, ms));
const steps = {};
let xlsx, closeHost = null;
async function out(name, value) {
    steps[name] = value;
    console.log("XLRT " + TOKEN + " " + name + " " + JSON.stringify(value));
    await pause(250);
}
function brief(e) {
    if (e === null || e === undefined) return { thrown: String(e) };
    return {
        code: e.code !== undefined && e.code !== null ? String(e.code) : null,
        name: e.name ? String(e.name) : null,
        isXlsxError: !!(xlsx && xlsx.XlsxError && e instanceof xlsx.XlsxError),
        message: String(e.message || e).slice(0, 160),
    };
}
async function attempt(name, fn) {
    const started = Date.now();
    try {
        const value = await fn();
        await out(name, { ok: true, ms: Date.now() - started, value });
    } catch (e) {
        await out(name, { ok: false, ms: Date.now() - started, error: brief(e) });
    }
}
const BASE = new Date(2026, 10, 13, 8, 0, 0, 0).getTime();
async function main() {
@@PRELUDE@@
    const names = ["isAvailable", "info", "sheetNames", "read", "readAll", "write", "writeAll", "append", "convert", "toCsv", "merge",
        "split", "dedupe", "recalc", "encrypt", "decrypt", "sniff", "open", "create", "createWriter", "view"];
    await out("members", {
        functions: names.filter(n => typeof xlsx[n] === "function").length,
        async: names.filter(n => n !== "isAvailable" && typeof xlsx[n + "Async"] === "function").length,
        error: typeof xlsx.XlsxError,
    });
    await attempt("available", async () => await xlsx.isAvailable());
    const small = D + "/rt-small.xlsx";
    const rows = [["id", "name", "value", "when"]];
    for (let i = 1; i <= 1000; i++) rows.push([i, "row " + i, i * 1.25, new Date(BASE + i * 60000)]);
    let progress = 0;
    await attempt("writeSheet", async () => {
        const r = await xlsx.write(small, rows, { sheet: "Data", onProgress: () => { progress++; } });
        return { rows: r.sheets[0].rows, cols: r.sheets[0].cols, sizeBytes: r.sizeBytes, progress };
    });
    await attempt("readSheet", async () => {
        const back = await xlsx.read(small, { sheet: "Data" });
        let same = back.length === rows.length, dates = 0, maxSkew = 0, firstDiff = null;
        for (let i = 1; i < rows.length && same; i++) {
            const a = rows[i], b = back[i];
            if (b[0] !== a[0] || b[1] !== a[1] || b[2] !== a[2]) { same = false; firstDiff = [i, b.slice(0, 3)]; break; }
            if (b[3] instanceof Date) { dates++; maxSkew = Math.max(maxSkew, Math.abs(b[3].getTime() - a[3].getTime())); }
        }
        return { rows: back.length, header: back[0], same, firstDiff, dates, maxSkewMs: maxSkew };
    });
    const big = D + "/rt-big.xlsx";
    await attempt("writeStream", async () => {
        const writer = await xlsx.createWriter(big, { sheet: "Data", header: ["id", "value", "label"] });
        for (let i = 1; i <= N; i++) await writer.addRow([i, i * 0.5, "r" + i]);
        const counted = writer.rowCount;
        let closing = 0;
        const r = await writer.close({ onProgress: () => { closing++; } });
        return { rows: r.sheets[0].rows, rowCount: counted, sizeBytes: r.sizeBytes, closeProgress: closing };
    });
    await attempt("readStream", async () => {
        const book = await xlsx.open(big, { mode: "stream" });
        try {
            const sheet = await book.sheet(1);
            let total = 0, chunks = 0, last = null;
            for await (const { rows: part, startRow } of sheet.eachRow({ batch: 1000 })) {
                total += part.length; chunks++; last = [startRow, part[part.length - 1][0]];
            }
            return { total, chunks, last };
        } finally {
            await book.close();
        }
    });
    await attempt("eachRowStop", async () => {
        const book = await xlsx.open(big, { mode: "stream" });
        try {
            const sheet = await book.sheet(1);
            let calls = 0;
            const delivered = await sheet.eachRow(() => { calls++; return calls < 3 ? undefined : false; }, { batch: 1000 });
            return { delivered, calls };
        } finally {
            await book.close();
        }
    });
    // Q30 (b) and Q31 (c) through the facade. zh-CN: 经门面的 Q30 (b) 与 Q31 (c).
    const q30 = D + "/rt-q30.xlsx";
    await attempt("splitNoHeader", async () => {
        await xlsx.write(q30, [["k", "v"], ["a", 1], ["b", 2], ["c", 3], ["d", 4]]);
        const r = await xlsx.split(q30, D + "/rt-q30", { by: { rows: 2 }, header: false });
        const counts = [];
        for (const p of r.paths) counts.push((await xlsx.read(p)).length);
        return { outputs: r.paths.length, rows: counts, second: r.paths.length > 1 ? (await xlsx.read(r.paths[1]))[0] : null };
    });
    await attempt("mergeOutputPassword", async () => {
        const out = D + "/rt-q31.xlsx";
        const r = await xlsx.merge([q30, q30], out, { sheetNames: ["A", "B"], outputPassword: "pw2" });
        let plain;
        try { plain = (await xlsx.read(out)).length; } catch (e) { plain = brief(e).code; }
        return { warnings: r.warnings.length, plain, pw2: (await xlsx.read(out, { password: "pw2" })).length };
    });
}
"""

NODE_PRELUDE = """
    xlsx = require("autojs6:xlsx");
    await out("same", require("xlsx") === xlsx);
"""
NODE_TAIL = """
const WORKER = "const {parentPort,workerData}=require('node:worker_threads'),x=require('xlsx');"
    + "x.sheetNames(workerData).then(v=>parentPort.postMessage({ok:true,v}),e=>parentPort.postMessage({ok:false,code:e.code}));";
function workerProbe() {
    const { Worker } = require("node:worker_threads");
    return new Promise((resolve, reject) => {
        const worker = new Worker(WORKER, { eval: true, workerData: D + "/rt-small.xlsx" });
        const timer = setTimeout(() => { worker.terminate(); reject(new Error("worker timeout")); }, 60000);
        worker.once("message", value => { clearTimeout(timer); worker.terminate(); resolve(value); });
        worker.once("error", e => { clearTimeout(timer); reject(e); });
    });
}
main().then(() => attempt("worker", workerProbe)).catch(e => out("fatal", String((e && e.stack) || e).slice(0, 300)))
    .then(() => out("summary", Object.keys(steps).map(k => k + "=" + (steps[k] && steps[k].ok === false ? (steps[k].error || {}).code : "ok")).join(",")))
    .then(() => out("done", true));
"""
BUN_PRELUDE = """
    const sdk = process.env.AUTOJS6_HOST_CLIENT_MODULE;
    if (!sdk) throw new Error("AUTOJS6_HOST_CLIENT_MODULE is not set (Bun host capability bridge off)");
    const { createHostClient } = await import(sdk);
    const host = await createHostClient();
    xlsx = host.xlsx;
    closeHost = typeof host.close === "function" ? () => host.close() : null;
"""
BUN_TAIL = """
await main().catch(e => out("fatal", String((e && e.stack) || e).slice(0, 300)));
await out("summary", Object.keys(steps).map(k => k + "=" + (steps[k] && steps[k].ok === false ? (steps[k].error || {}).code : "ok")).join(","));
await out("done", true);
if (closeHost) await Promise.resolve(closeHost()).catch(() => {});
"""

# Sets the Bun grant (name to "true" / "false" / "absent") in a host script and answers the values before and after.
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

results = []


def report(status, name, detail=""):
    results.append(status)
    print(f"{status} {name}" + (f": {detail}" if detail else ""), flush=True)


def adb(serial, *args, check=True, timeout=120):
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, encoding="utf-8", errors="replace",
                          check=check, timeout=timeout).stdout.strip()


def installed_version(serial, package):
    match = re.search(r"versionCode=(\d+)", adb(serial, "shell", "dumpsys", "package", package, check=False))
    return int(match.group(1)) if match else None


def launcher(serial):
    listed = adb(serial, "shell", "cmd", "package", "query-activities", "--brief", "-a", "android.intent.action.MAIN",
                 "-c", "android.intent.category.LAUNCHER", HOST)
    own = [line.strip() for line in listed.splitlines() if line.strip().startswith(HOST + "/") and "leakcanary" not in line]
    return own[0] if own else f"{HOST}/org.autojs.autojs.ui.splash.SplashActivity"


def push_text(serial, text, remote):
    local = Path(tempfile.gettempdir()) / f"xlsx-runtimes-check-{uuid.uuid4().hex[:8]}"
    local.write_text(text, encoding="utf-8", newline=chr(10))
    try:
        adb(serial, "push", str(local), remote)
    finally:
        local.unlink(missing_ok=True)


def fill(template, **values):
    for key, value in values.items():
        template = template.replace(f"@@{key}@@", str(value))
    return template


def foreground(serial, stop=False):
    adb(serial, "shell", "input", "keyevent", "KEYCODE_WAKEUP", check=False)
    if stop:
        adb(serial, "shell", "am", "force-stop", HOST, check=False)
    adb(serial, "shell", "am", "start", "-n", launcher(serial), check=False)
    # A cold start may take longer than a fixed pause; the splash then starts MainActivity, and a RunIntentActivity sent
    # before that was dropped without running (2026-11-13). Wait until MainActivity is resumed.
    # zh-CN: 冷启动可能超过固定的等待; 闪屏随后启动 MainActivity, 在那之前发出的 RunIntentActivity 曾被丢弃而不运行 (2026-11-13). 等到 MainActivity 进入 resumed.
    deadline = time.time() + 30
    while time.time() < deadline:
        resumed = adb(serial, "shell", "dumpsys activity activities | grep -E 'topResumedActivity|ResumedActivity:'", check=False)
        if f"{HOST}/org.autojs.autojs.ui.main.MainActivity" in resumed:
            break
        time.sleep(0.5)
    time.sleep(1.5)


def run_host_script(serial, script, remote, out, wait):
    """Runs a Rhino script through RunIntentActivity and answers the JSON it writes to [out] (or its .part file)."""
    adb(serial, "shell", "rm", "-f", out, out + ".part", check=False)
    push_text(serial, script, remote)
    foreground(serial)
    adb(serial, "shell", "am", "start", "-a", "android.intent.action.VIEW", "-t", "application/x-javascript",
        "-d", f"file://{remote}", "-n", RUN_INTENT, check=False)
    deadline = time.time() + wait
    while time.time() < deadline:
        raw = adb(serial, "shell", "cat", out, check=False)
        if raw.startswith("{"):
            return json.loads(raw), True
        time.sleep(1)
    raw = adb(serial, "shell", "cat", out + ".part", check=False)
    return (json.loads(raw) if raw.startswith("{") else {}), False


def set_bun_grant(serial, value):
    """Sets the Bun grant xlsx.control to [value] and answers its previous value (None when the host script fails)."""
    out = f"{REMOTE}/grants.json"
    result, _ = run_host_script(serial, fill(GRANT_JS, OUT=out, GRANTS=json.dumps({BUN_GRANT: value})), f"{REMOTE}/grants.js", out, 60)
    if result and not result.get("error"):
        report("INFO", "bun.grant", f"{BUN_GRANT} {result['before'][BUN_GRANT]} -> {result['after'][BUN_GRANT]}")
        return result["before"][BUN_GRANT]
    report("FAIL", "bun.grant", (result or {}).get("error") or "no answer from the host script")
    return None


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


def run_runtime(serial, runtime, token, rows, wait):
    body = fill(RUNTIME_JS, TOKEN=token, DATA=DATA, ROWS=rows)
    directory = f"{REMOTE}/{runtime}"
    adb(serial, "shell", f"rm -rf '{directory}'; mkdir -p '{directory}'", check=False)
    if runtime == "node":
        project = {"name": "xlsx-runtimes-check", "type": "node", "main": "main.cjs",
                   "node": {"timeoutMs": wait * 1000, "permissions": ["files", "files.write"]}}
        push_text(serial, json.dumps(project, indent=2), f"{directory}/project.json")
        push_text(serial, body.replace("@@PRELUDE@@", NODE_PRELUDE) + NODE_TAIL, f"{directory}/main.cjs")
        main = "main.cjs"
    else:
        # Bun ends an execution after 60 s unless the project sets bun.timeoutMs (at most 600000 ms).
        project = {"name": "xlsx-runtimes-check", "main": "xlsx-check.js", "bun": {"timeoutMs": min(wait * 1000, 600000)}}
        push_text(serial, json.dumps(project, indent=2), f"{directory}/project.json")
        push_text(serial, '"bun";' + body.replace("@@PRELUDE@@", BUN_PRELUDE) + BUN_TAIL, f"{directory}/xlsx-check.js")
        main = "xlsx-check.js"
    foreground(serial, stop=True)
    marker = f"XLRT {token} "
    console = ConsoleLines(serial, lambda line: line.startswith(marker + "done "))
    try:
        time.sleep(0.5)
        adb(serial, "shell", "am", "start", "-n", RUN_INTENT, "-e", "path", f"{directory}/{main}")
        # Send the run again once when no step line shows up (a dropped start would otherwise wait the whole part).
        # zh-CN: 没有任何步骤行时重发一次运行请求 (启动被丢弃时否则要等满整个部分).
        started = time.time() + 90
        while time.time() < started and not any(line.startswith(marker) for line in console.lines):
            time.sleep(1)
        if not any(line.startswith(marker) for line in console.lines):
            report("INFO", f"{runtime}.start", "no step line within 90 s, the run is sent again")
            foreground(serial)
            adb(serial, "shell", "am", "start", "-n", RUN_INTENT, "-e", "path", f"{directory}/{main}")
        console.finished.wait(wait)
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


def code_of(entry):
    return ((entry or {}).get("error") or {}).get("code")


def value_of(entry):
    return (entry or {}).get("value") if (entry or {}).get("ok") else None


def brief(entry, limit=220):
    if not entry:
        return "missing"
    took = f" ({entry.get('ms')} ms)" if entry.get("ms") is not None else ""
    if entry.get("ok"):
        return f"{json.dumps(entry.get('value'), ensure_ascii=False)[:limit]}{took}"
    error = entry.get("error") or {}
    return f"rejected {error.get('code')}: {str(error.get('message'))[:120]}{took}"


def check(name, condition, entry, extra=""):
    report("PASS" if condition else "FAIL", name, (extra + "; " if extra else "") + brief(entry))


def judge_rhino(steps, finished, rows, plugin):
    p = "rhino"
    if not steps:
        report("FAIL", f"{p}.run", "no result file")
        return
    if not finished:
        report("FAIL", f"{p}.finished", "the script did not write its final result (the partial result is judged)")
    g = steps.get
    check(f"{p}.available", value_of(g("available")) is True, g("available"))
    check(f"{p}.b8.write", (value_of(g("b8Write")) or {}).get("rows") == 3, g("b8Write"))
    v = value_of(g("b8Read")) or {}
    check(f"{p}.b8.read", v.get("rows") == 3 and v.get("items") == 2 and v.get("item0") == "Pen" and v.get("qty0") == 3, g("b8Read"))
    v = value_of(g("b8Cells")) or {}
    check(f"{p}.b8.cells", v.get("d2f") == "B2*C2" and v.get("c2") != v.get("a2"), g("b8Cells"), "D2 formula, column C number format")
    report("INFO", f"{p}.b8.headerStyle", f"style ids A1 {v.get('a1')} / A2 {v.get('a2')}: without header: true the first array row "
           "is not a header row, so styles.header is not applied (D64)")
    v = value_of(g("b8HeaderTrue")) or {}
    check(f"{p}.b8.headerTrue", v.get("rows") == 3 and v.get("a1") is not None and v.get("a1") != v.get("a2") and v.get("a1") == v.get("b1"),
          g("b8HeaderTrue"), "header: true applies styles.header to row 1")
    check(f"{p}.b8.object", bool(g("b8Object", {}).get("ok")), g("b8Object"))
    v = value_of(g("b8ObjectRead")) or {}
    check(f"{p}.b8.objectRead", v.get("a4") == "Ink" and v.get("a6") == "Generated by AutoJs6" and v.get("d4f") == "B4*C4"
          and v.get("cf") == 1 and v.get("dv") == 1 and "A6:D6" in str(v.get("merges")), g("b8ObjectRead"))
    check(f"{p}.b8.streamWrite", (value_of(g("streamWrite")) or {}).get("rows") == rows + 1, g("streamWrite"), f"{rows} rows + header")
    check(f"{p}.b8.streamRead", (value_of(g("streamRead")) or {}).get("count") == rows + 1, g("streamRead"))
    check(f"{p}.csv.write", bool(g("csvWrite", {}).get("ok")), g("csvWrite"), "GB18030")
    sniffed = value_of(g("sniff")) or {}
    check(f"{p}.csv.sniff", str(sniffed.get("encoding", "")).upper() in {"GB18030", "GBK", "GB2312"} and sniffed.get("delimiter") == ",", g("sniff"))
    v = value_of(g("csvRead")) or {}
    check(f"{p}.csv.read", v.get("rows") == 9 and v.get("a1") == "名称", g("csvRead"))
    for name in ("convert", "toCsv", "mergeAsync"):
        entry = g(name)
        if entry and entry.get("ok"):
            report("PASS", f"{p}.b8.{name}", brief(entry))
        elif code_of(entry) in NOT_YET:
            report("INFO", f"{p}.b8.{name}", "not in this plugin build (3-Tally Sheet P2.8); " + brief(entry))
        else:
            report("FAIL", f"{p}.b8.{name}", brief(entry))
    check(f"{p}.encrypt", bool(g("encrypt", {}).get("ok")), g("encrypt"))
    check(f"{p}.encrypt.noPassword", code_of(g("lockedNoPassword")) == "PASSWORD_REQUIRED", g("lockedNoPassword"))
    check(f"{p}.encrypt.wrongPassword", code_of(g("lockedWrongPassword")) == "WRONG_PASSWORD", g("lockedWrongPassword"))
    expected_rows = (value_of(g("b8ObjectRead")) or {}).get("rows")
    check(f"{p}.encrypt.read", value_of(g("lockedRead")) == expected_rows and expected_rows, g("lockedRead"), f"rows of report.xlsx {expected_rows}")
    v = value_of(g("writeAsync")) or {}
    # The contract allows zero progress events (plugin-xlsx-contract.md, "Progress, Completion And Cancellation"); a save
    # without a format change sends none. zh-CN: 契约允许零个进度事件; 不换格式的保存不发进度.
    check(f"{p}.writeAsync", v.get("rows") == 1001, g("writeAsync"), "onProgress accepted, the count is the plugin's")
    # Q12 (b)
    v = value_of(g("q12CsvNoHeader")) or {}
    check(f"{p}.q12.csvNoHeader", v.get("rows") == 2 and (v.get("first") or [None])[0] != "a", g("q12CsvNoHeader"))
    v = value_of(g("q12CsvDefault")) or {}
    check(f"{p}.q12.csvDefault", v.get("rows") == 3 and (v.get("first") or [None])[0] == "a", g("q12CsvDefault"), "keys become the header row")
    for name in ("q12WriterCsv", "q12WriterXlsx"):
        v = value_of(g(name)) or {}
        check(f"{p}.q12.{name[3:]}", v.get("rows") == 2 and (v.get("first") or [None])[0] != "a", g(name))
    # Q16 (a)
    for name in ("q16Null", "q16Empty", "q16Keep"):
        check(f"{p}.q16.{name[3:].lower()}Write", value_of(g(name + "Write")) == "PASSWORD_REQUIRED", g(name + "Write"), "encrypted on write")
    for name in ("q16Null", "q16Empty"):
        v = value_of(g(name)) or {}
        check(f"{p}.q16.{name[3:].lower()}", v.get("encrypted") is False and v.get("read") == 3, g(name), "encryption removed")
    v = value_of(g("q16Keep")) or {}
    check(f"{p}.q16.keep", v.get("read") == "PASSWORD_REQUIRED" and v.get("withPassword") == 3, g("q16Keep"), "save() keeps the password")
    # Q25 (b)
    check(f"{p}.q25.append", (value_of(g("q25Append")) or {}).get("rows") == 4, g("q25Append"))
    v = value_of(g("q25Read")) or {}
    check(f"{p}.q25.styles", v.get("rows") == 4 and v.get("a3") == v.get("a4") and v.get("a3") != v.get("a2"), g("q25Read"),
          "styles.body only on the appended rows (style ids)")
    check(f"{p}.q25.csvLayout", code_of(g("q25CsvLayout")) == "INVALID_ARGUMENT", g("q25CsvLayout"))
    check(f"{p}.q25.csvPlain", value_of(g("q25CsvPlain")) == 3, g("q25CsvPlain"))
    # Host argument checks need no plugin support. zh-CN: 宿主的参数检查不依赖插件.
    check(f"{p}.q35.invalid", code_of(g("q35Invalid")) == "INVALID_ARGUMENT", g("q35Invalid"), "selectable 'bogus' rejected before a viewer opens")
    check(f"{p}.q30.type", code_of(g("q30Type")) == "INVALID_ARGUMENT", g("q30Type"), "header: 'no' rejected by the host")
    check(f"{p}.q31.csv", code_of(g("q31Csv")) == "INVALID_ARGUMENT", g("q31Csv"), "csv target with outputPassword rejected by the host")
    # Viewer: Q35 (a) 'cell', Q36 (b) takeover. zh-CN: 查看器: Q35 (a) 'cell', Q36 (b) 接管.
    v = value_of(g("q35Cell")) or {}
    check(f"{p}.q35.cell", v.get("visible") is True and v.get("rows") == 2, g("q35Cell"), "selectable 'cell' accepted, the viewer shows 2 rows")
    v = value_of(g("q36Replace")) or {}
    taken = v.get("visible") is True and v.get("rows") == 3 and v.get("first") == "SESSION_CLOSED"
    gated(f"{p}.q36.replace", taken, g("q36Replace"), plugin, PLUGIN_Q36,
          "the second view took over the visible viewer (3 rows), the first session answers SESSION_CLOSED")
    reason = (value_of(g("q36FirstClose")) or {}).get("reason")
    gated(f"{p}.q36.closeEvent", reason == "replaced", g("q36FirstClose"), plugin, PLUGIN_Q36, "close event of the first session")
    check(f"{p}.q36.finish", bool(value_of(g("q36Finish"))) and value_of(g("q36Finish"))[0] == "ok", g("q36Finish"), "close({ finish: true })")
    # Q30 (b)
    v = value_of(g("q30Header")) or {}
    check(f"{p}.q30.header", v.get("outputs") == 2 and v.get("rows") == [3, 3] and (v.get("second") or [None])[0] == "k", g("q30Header"),
          "row 1 repeated on every output (Q30 (a))")
    v = value_of(g("q30NoHeader")) or {}
    gated(f"{p}.q30.noHeader", v.get("outputs") == 3 and v.get("rows") == [2, 2, 1] and (v.get("second") or [None])[0] == "b",
          g("q30NoHeader"), plugin, PLUGIN_Q30_Q31, "header: false, ceil(5 / 2) outputs, row 1 not repeated")
    # Q31 (c)
    v = value_of(g("q31Default")) or {}
    check(f"{p}.q31.default", v.get("warnings", 0) >= 1 and v.get("plain") == "PASSWORD_REQUIRED" and isinstance(v.get("open"), int),
          g("q31Default"), "no outputPassword: the password of input 1 with a warning (Q31 (a))")
    v = value_of(g("q31Own")) or {}
    gated(f"{p}.q31.own", v.get("warnings") == 0 and v.get("plain") == "PASSWORD_REQUIRED" and v.get("open") == "WRONG_PASSWORD"
          and isinstance(v.get("pw2"), int), g("q31Own"), plugin, PLUGIN_Q30_Q31, "outputPassword 'pw2' encrypts without a warning")
    for name in ("q31Null", "q31Empty"):
        v = value_of(g(name)) or {}
        gated(f"{p}.q31.{name[3:].lower()}", v.get("warnings") == 0 and isinstance(v.get("plain"), int), g(name), plugin, PLUGIN_Q30_Q31,
              "plain output without a warning")


def gated(name, condition, entry, plugin, needed, extra=""):
    """A check of a plugin feature: INFO instead of FAIL when the installed plugin predates it (versionCode below [needed])."""
    if not condition and plugin is not None and plugin < needed:
        report("INFO", name, f"plugin versionCode {plugin} < {needed}, not in this build; " + brief(entry))
    else:
        check(name, condition, entry, extra)


def judge_runtime(runtime, steps, rows, plugin):
    p = runtime
    if not steps:
        report("FAIL", f"{p}.run", "no console output")
        return
    if "fatal" in steps:
        report("FAIL", f"{p}.fatal", str(steps["fatal"])[:300])
    if "done" not in steps:
        report("FAIL", f"{p}.done", "the script did not finish in time")
    g = steps.get
    if runtime == "node":
        report("PASS" if g("same") is True else "FAIL", f"{p}.sameModule", f"require('xlsx') === autojs6:xlsx: {g('same')}")
    members = g("members") or {}
    report("PASS" if members.get("functions") == 21 and members.get("async") == 20 and members.get("error") == "function" else "FAIL",
           f"{p}.members", json.dumps(members))
    check(f"{p}.available", value_of(g("available")) is True, g("available"))
    v = value_of(g("writeSheet")) or {}
    check(f"{p}.writeSheet", v.get("rows") == 1001, g("writeSheet"), "1000 rows + header, onProgress accepted, staged above 24 KiB (Q41 (a))")
    v = value_of(g("readSheet")) or {}
    check(f"{p}.readSheet", v.get("rows") == 1001 and v.get("same") is True and v.get("dates") == 1000 and (v.get("maxSkewMs") or 0) <= 1000,
          g("readSheet"), "values equal, Date round trip")
    v = value_of(g("writeStream")) or {}
    check(f"{p}.writeStream", v.get("rows") == rows + 1 and v.get("rowCount") == rows, g("writeStream"), f"{rows} rows by addRow, close(onProgress)")
    v = value_of(g("readStream")) or {}
    check(f"{p}.readStream", v.get("total") == rows + 1, g("readStream"), "for await over eachRow")
    v = value_of(g("eachRowStop")) or {}
    check(f"{p}.eachRowStop", v.get("calls") == 3 and v.get("delivered") == 3000, g("eachRowStop"), "callback returns false on the third chunk")
    v = value_of(g("splitNoHeader")) or {}
    gated(f"{p}.q30.noHeader", v.get("outputs") == 3 and v.get("rows") == [2, 2, 1] and (v.get("second") or [None])[0] == "b",
          g("splitNoHeader"), plugin, PLUGIN_Q30_Q31, "split header: false through the facade")
    v = value_of(g("mergeOutputPassword")) or {}
    gated(f"{p}.q31.own", v.get("warnings") == 0 and v.get("plain") == "PASSWORD_REQUIRED" and v.get("pw2") == 5,
          g("mergeOutputPassword"), plugin, PLUGIN_Q30_Q31, "merge outputPassword through the facade")
    if runtime == "node":
        v = value_of(g("worker")) or {}
        check(f"{p}.worker", v.get("ok") is True and v.get("v") == ["Data"], g("worker"), "sheetNames from a Worker")


def main():
    # A redirected stdout on Windows defaults to the ANSI code page. zh-CN: Windows 上重定向的 stdout 默认是 ANSI 代码页.
    sys.stdout.reconfigure(encoding="utf-8", errors="backslashreplace")
    parser = argparse.ArgumentParser(description=__doc__.split(chr(10))[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--parts", default="rhino,node,bun")
    parser.add_argument("--grant-storage", action="store_true", help="set MANAGE_EXTERNAL_STORAGE of the host to allow (read-only AVD)")
    parser.add_argument("--rows", type=int, default=100000, help="rows of the Node / Bun streaming write and read")
    parser.add_argument("--rhino-rows", type=int, default=200000, help="rows of the Rhino streaming write (appendix B.8)")
    parser.add_argument("--wait", type=int, default=1200, help="seconds to wait for each part")
    parser.add_argument("--keep", action="store_true")
    args = parser.parse_args()
    serial = args.serial
    report("INFO", "host", f"versionCode {installed_version(serial, HOST)}")
    plugin = installed_version(serial, PLUGIN)
    report("INFO", "plugin", f"versionCode {plugin}")
    if args.grant_storage:
        adb(serial, "shell", "appops", "set", HOST, "MANAGE_EXTERNAL_STORAGE", "allow", check=False)
    adb(serial, "shell", f"rm -rf '{REMOTE}'; mkdir -p '{DATA}'", check=False)
    try:
        for part in [name.strip() for name in args.parts.split(",") if name.strip()]:
            if part == "rhino":
                out = f"{REMOTE}/rhino.json"
                script = fill(RHINO_JS, OUT=out, DATA=f"{DATA}/rhino", RHINO_ROWS=args.rhino_rows)
                foreground(serial, stop=True)
                steps, finished = run_host_script(serial, script, f"{REMOTE}/rhino-check.js", out, args.wait)
                judge_rhino(steps, finished, args.rhino_rows, plugin)
                continue
            version = installed_version(serial, RUNTIMES[part])
            if version is None:
                report("FAIL", f"{part}.runtime", "not installed")
                continue
            report("INFO", f"{part}.runtime", f"versionCode {version}")
            saved = set_bun_grant(serial, "true") if part == "bun" else None
            if part == "bun" and saved is None:
                continue
            try:
                adb(serial, "shell", "mkdir", "-p", DATA, check=False)
                judge_runtime(part, run_runtime(serial, part, uuid.uuid4().hex[:8], args.rows, args.wait), args.rows, plugin)
            finally:
                if saved is not None:
                    set_bun_grant(serial, saved)
    finally:
        if not args.keep:
            adb(serial, "shell", "rm", "-rf", REMOTE, check=False)
    failed = results.count("FAIL")
    print(f"SUMMARY pass={results.count('PASS')} fail={failed} info={results.count('INFO')}", flush=True)
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
