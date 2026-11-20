"""Checks the contract version 2 methods of the xlsx module on a device from Rhino, Node.js and Bun (3-Tally Sheet roadmap P11.2).

Usage: py -3.12 -I tools/xlsx/device_xlsx_contract2_check.py -s SERIAL [--parts rhino,node,bun] [--grant-storage] [--keep]

Preconditions as for device_xlsx_runtimes_check.py (whose helpers this script uses): the host, 3-Tally Sheet 1.1.0 (a
build of the main repository) and the runtimes under test are installed (this script installs nothing), the host carries
the plugin's signing certificate, the plugin is enabled in the plugin center, and the host can read /sdcard/Download
(--grant-storage sets the app op MANAGE_EXTERNAL_STORAGE of the host to allow, meant for a read-only AVD). Node.js and Bun
need the builds with the contract version 2 facade (Node.js 2.2.0, Bun 0.23.0). The installed versions and their update
times are printed first, so a stale host build shows up.

Each runtime runs the same scenario (Rhino through one host script writing its verdicts to a JSON file, Node.js and Bun
as projects whose console lines are read from logcat; Bun with the grant xlsx.control, set for the run and restored):
  fill: a template written by the runtime ({{title}}, a Date placeholder, a one-row block and a scalar after it) filled
    into xlsx and into ods and read back (values, the Date, the block rows, the marker cell cleared), and missing: 'error'
    rejecting a fill whose data lacks a path (the options reach the plugin), and the format option (Q224 (b)): format 'ods'
    into a file named .out (the option wins over the extension; read back as ods) and format 'csv' rejected with
    UNSUPPORTED_FORMAT;
  charts: addChart on an opened sheet (index 1), charts (type, title, series reference, supported), updateChart (title),
    a second addChart (index 2), save and reopen (2 charts), removeChart(1) (the pie moves to index 1, also after save),
    addChart on a csv sheet rejected with UNSUPPORTED, and Writer#addChart after four buffered rows (the rows are sent
    first: 4 rows and a line chart over them after close);
  ods: write, read back equal, sheetNames, open / set / save / read back, convert from xlsx, createWriter rejected with
    UNSUPPORTED (Q138 (a)), a chart added to an ods file and read back after save and reopen (P7.6);
  render: renderImage of the chart workbook into a png file and of a rows input into an Image without an output (P10;
    Node.js and Bun: a frozen object carrying its image handle), counted in the verdict since P13.4; maxScale (Q228 (a)):
    a 702-column range at scale 4 rejects with LIMIT_EXCEEDED whose XlsxError carries maxScale, a number equal to the
    scale the message names, at which the range then renders into one image, and a range too wide even at 0.25 rejects
    without maxScale.
Node.js and Bun use the Async names for part of the calls, Rhino the plain ones. Nothing answers a dialog or taps the
screen. Output: PASS / FAIL / INFO per check with the key values. The device directory is removed afterwards unless
--keep is given.

zh-CN: 在设备上从 Rhino, Node.js 与 Bun 检查 xlsx 模块契约版本 2 的方法 (3-Tally Sheet 路线图 P11.2). 前提同 device_xlsx_runtimes_check.py
(本脚本复用它的辅助函数): 宿主, 3-Tally Sheet 1.1.0 (主仓库构建) 与要测的运行时都已安装 (本脚本不安装任何包), 宿主带插件的签名证书, 插件在插件中心为启用,
宿主可读 /sdcard/Download (--grant-storage 把宿主的 MANAGE_EXTERNAL_STORAGE 应用操作设为 allow, 用于只读 AVD). Node.js 与 Bun 需要带契约版本 2 门面的
构建 (Node.js 2.2.0, Bun 0.23.0). 先打印已安装的版本与更新时间, 便于发现旧的宿主构建. 每个运行时跑同一组场景 (Rhino 经一段宿主脚本把结论写入 JSON 文件,
Node.js 与 Bun 作为项目运行, 从 logcat 读取控制台行; Bun 授权 xlsx.control 只在本次运行期间设置并还原): fill: 运行时写出的模板 ({{title}}, 日期占位符,
单行块与其后的标量) 填充为 xlsx 与 ods 并读回 (值, 日期, 块展开的行, 标记单元格已清除), 数据缺少路径时 missing: 'error' 拒绝 (选项到达插件),
以及 format 选项 (Q224 (b)): format 'ods' 写到扩展名为 .out 的文件 (选项优先于扩展名, 按 ods 读回), format 'csv' 以 UNSUPPORTED_FORMAT 拒绝;
图表: 打开的工作表上 addChart (序号 1), charts (类型, 标题, 系列引用, supported), updateChart (标题), 第二个 addChart (序号 2), 保存并重开 (2 个图表),
removeChart(1) (饼图移到序号 1, 保存后同样), csv 工作表上 addChart 以 UNSUPPORTED 拒绝, 缓冲 4 行之后的 Writer#addChart (先写出这些行: close 之后
4 行与其上的折线图); ods: 写入, 读回相等, sheetNames, 打开 / set / 保存 / 读回, 从 xlsx convert, createWriter 以 UNSUPPORTED 拒绝 (Q138 (a));
ods 文件上添加图表并在保存重开后读回 (P7.6); 转图片: 把图表工作簿画成 png 文件, 把行数组画成不给输出的 Image (P10; Node.js 与 Bun 为带图像句柄的冻结对象),
自 P13.4 起计入判定; maxScale (Q228 (a)): 702 列的范围按 scale 4 绘制时以 LIMIT_EXCEEDED 拒绝, XlsxError 带 maxScale (数字, 与消息里的比例相同),
按它绘制时该范围画成一张图片; 缩到 0.25 仍放不下的范围拒绝时不带 maxScale. Node.js 与 Bun
有一部分调用使用 Async 名称, Rhino 使用普通名称. 不点按, 不应答对话框. 输出: 每项 PASS / FAIL / INFO 与关键数值. 设备目录在结束后删除, 除非给出 --keep.
"""

import argparse
import json
import re
import sys
import time
import uuid
from pathlib import Path

# -I leaves the script directory off sys.path. zh-CN: -I 不把脚本目录放进 sys.path.
sys.path.insert(0, str(Path(__file__).resolve().parent))
import device_xlsx_runtimes_check as base  # noqa: E402

REMOTE = "/sdcard/Download/autojs6-xlsx-contract2-check"
base.REMOTE = REMOTE  # set_bun_grant writes its answer under base.REMOTE

COMMON_JS = """
var WHEN = new Date(2026, 10, 20, 8, 30, 0, 0);
var TEMPLATE_ROWS = [
    ['{{title}}', '{{when}}'],
    ['{{#items}}', '{{name}}', '{{qty}}', '{{/items}}'],
    ['Total', '{{count}}'],
];
var FILL_DATA = { title: 'Report', when: WHEN, items: [{ name: 'Pen', qty: 3 }, { name: 'Ink', qty: 5 }], count: 2 };
var CHART_ROWS = [['m', 'v'], ['a', 1], ['b', 2], ['c', 3]];
var SPEC = { type: 'column', title: 'T1', categories: 'A2:A4', series: [{ name: 'B1', values: 'B2:B4' }] };
var PIE = { type: 'pie', categories: 'A2:A4', series: [{ values: 'B2:B4' }], anchor: 'E20:K34' };
var LINE = { type: 'line', categories: 'A2:A4', series: [{ values: 'B2:B4' }] };
var ODS_ROWS = [['id', 'name', 'value'], [1, 'one', 1.5], [2, 'two', 2.5], [3, '\\u4e09', 3.5]];
function serial(d) {
    return (Date.UTC(d.getFullYear(), d.getMonth(), d.getDate(), d.getHours(), d.getMinutes(), d.getSeconds()) - Date.UTC(1899, 11, 30)) / 86400000;
}
// A date cell reads back as a Date; a cell without a date format as its serial number. zh-CN: 日期单元格读回 Date, 没有日期格式时读回序列号.
function dateOk(v) {
    if (v !== null && v !== undefined && typeof v.getTime === 'function') return Math.abs(v.getTime() - WHEN.getTime()) <= 1000;
    if (typeof v === 'number') return Math.abs(v - serial(WHEN)) < 1e-5;
    return false;
}
function filledRows(rows) {
    var row = function (i) { return rows[i] || []; };
    return { rows: rows.length, title: row(0)[0], date: dateOk(row(0)[1]), a: [row(1)[1], row(1)[2]], b: [row(2)[1], row(2)[2]],
        total: [row(3)[0], row(3)[1]], marker: row(1)[0] === undefined ? null : row(1)[0] };
}
// A render beyond the ceilings of one image (Q228 (a)): WIDE fits at a smaller scale, HOPELESS not even at 0.25.
var WIDE = 'A1:ZZ4', HOPELESS = 'B1:XFD4';
function scaleOf(e) {
    if (!e) return { code: null };
    var hint = /largest scale that fits is ([0-9.]+)/.exec(String(e.message));
    return { code: e.code === undefined || e.code === null ? null : String(e.code), type: typeof e.maxScale, has: 'maxScale' in e,
        maxScale: e.maxScale === undefined ? null : e.maxScale, hint: hint ? Number(hint[1]) : null };
}
function chartInfo(list) {
    return list.map(function (c) {
        return { index: c.index, type: c.type, title: c.title, series: c.series.length, values: c.series.length ? c.series[0].values : null,
            supported: c.supported };
    });
}
"""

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
function withBook(path, fn) { var wb = xlsx.open(path); try { return fn(wb, wb.sheet(1)); } finally { wb.close(); } }
@@COMMON@@
files.ensureDir(D + "/x");
step("members", function () {
    return ["fill", "fillAsync", "renderImage", "renderImageAsync"].filter(function (n) { return typeof xlsx[n] === 'function'; }).length;
});
var TPL = D + "/tpl.xlsx";
step("template", function () { return xlsx.write(TPL, TEMPLATE_ROWS, { sheet: 'S' }).sheets[0].rows; });
step("fillXlsx", function () {
    var res = xlsx.fill(TPL, D + "/filled.xlsx", FILL_DATA);
    var v = filledRows(xlsx.read(D + "/filled.xlsx"));
    v.format = res.format; v.warnings = res.warnings.length;
    return v;
});
step("fillOds", function () {
    var res = xlsx.fill(TPL, D + "/filled.ods", FILL_DATA);
    var v = filledRows(xlsx.read(D + "/filled.ods"));
    v.format = res.format; v.warnings = res.warnings.length;
    return v;
});
step("fillMissing", function () { return xlsx.fill(TPL, D + "/missing.xlsx", { title: 'x' }, { missing: 'error' }).warnings.length; });
step("fillFormat", function () {
    var res = xlsx.fill(TPL, D + "/filled-format.out", FILL_DATA, { format: 'ods' });
    var v = filledRows(xlsx.read(D + "/filled-format.out", { format: 'ods' }));
    v.format = res.format;
    return v;
});
step("fillFormatCsv", function () { return xlsx.fill(TPL, D + "/x-format.xlsx", FILL_DATA, { format: 'csv' }).format; });

var CH = D + "/chart.xlsx", book = null, sheet = null;
function reopen() { if (book) book.close(); book = xlsx.open(CH); sheet = book.sheet(1); }
step("chartData", function () { return xlsx.write(CH, CHART_ROWS, { sheet: 'S' }).sheets[0].rows; });
step("chartAdd", function () {
    reopen();
    var members = ["renderImage", "addChart", "charts", "removeChart", "updateChart"].filter(function (n) {
        return typeof sheet[n] === 'function' && typeof sheet[n + 'Async'] === 'function';
    }).length;
    var ref = sheet.addChart(SPEC);
    return { index: ref.index, name: ref.name, members: members };
});
step("chartList", function () { return chartInfo(sheet.charts()); });
step("chartUpdate", function () { var ref = sheet.updateChart(1, { title: 'T2' }); return { index: ref.index, after: chartInfo(sheet.charts()) }; });
step("chartSecond", function () { return sheet.addChart(PIE).index; });
step("chartSaved", function () { book.save(); reopen(); return chartInfo(sheet.charts()); });
step("chartRemove", function () {
    sheet.removeChart(1);
    var now = chartInfo(sheet.charts());
    book.save(); reopen();
    return { now: now, saved: chartInfo(sheet.charts()) };
});
if (book) { try { book.close(); } catch (e) {} book = null; }
step("chartCsv", function () {
    xlsx.write(D + "/c.csv", CHART_ROWS);
    return withBook(D + "/c.csv", function (wb, s) { return s.addChart(SPEC).index; });
});
step("writerChart", function () {
    var w = xlsx.createWriter(D + "/wchart.xlsx", { sheet: 'W' });
    CHART_ROWS.forEach(function (row) { w.addRow(row); });
    var ref = w.addChart(LINE);
    var res = w.close();
    var back = withBook(D + "/wchart.xlsx", function (wb, s) { return { charts: chartInfo(s.charts()), rows: s.read().length }; });
    return { index: ref.index, rows: res.sheets[0].rows, charts: back.charts, readRows: back.rows };
});

var ODS = D + "/a.ods";
step("odsWrite", function () { var res = xlsx.write(ODS, ODS_ROWS, { sheet: 'Data' }); return { format: res.format, rows: res.sheets[0].rows }; });
step("odsRead", function () { var back = xlsx.read(ODS); return { same: JSON.stringify(back) === JSON.stringify(ODS_ROWS), rows: back.length, last: back[3] }; });
step("odsNames", function () { return xlsx.sheetNames(ODS); });
step("odsObject", function () { return withBook(ODS, function (wb, s) { s.set('D1', 'sum'); s.set('D2', 42); wb.save(); return wb.format; }); });
step("odsObjectRead", function () { var back = xlsx.read(ODS); return { d1: back[0][3], d2: back[1][3], rows: back.length }; });
step("odsConvert", function () {
    xlsx.write(D + "/plain.xlsx", ODS_ROWS);
    var res = xlsx.convert(D + "/plain.xlsx", D + "/conv.ods");
    var back = xlsx.read(D + "/conv.ods");
    return { format: res.format, same: JSON.stringify(back) === JSON.stringify(ODS_ROWS) };
});
step("odsWriter", function () { var w = xlsx.createWriter(D + "/w.ods"); try { w.abort(); } catch (e) {} return 'opened'; });
step("odsChart", function () {
    xlsx.write(D + "/chart.ods", CHART_ROWS);
    var index = withBook(D + "/chart.ods", function (wb, s) { var ref = s.addChart(SPEC); wb.save(); return ref.index; });
    return { index: index, back: withBook(D + "/chart.ods", function (wb, s) { return chartInfo(s.charts()); }) };
});
step("renderFile", function () { var res = xlsx.renderImage(CH, D + "/r.png"); return { format: res.format, width: res.width, height: res.height }; });
step("renderImage", function () {
    var img = xlsx.renderImage([['a', 1], ['b', 2]]);
    var v = { width: img.getWidth(), height: img.getHeight() };
    img.recycle();
    return v;
});
step("renderMaxScale", function () {
    var e = null;
    try { xlsx.renderImage(CH, D + "/wide.png", { range: WIDE, scale: 4 }); } catch (x) { e = x; }
    var v = scaleOf(e);
    if (typeof v.maxScale === 'number') { var res = xlsx.renderImage(CH, D + "/wide-fit.png", { range: WIDE, scale: v.maxScale }); v.fit = [res.width, res.height]; }
    return v;
});
step("renderNoScale", function () {
    var e = null;
    try { xlsx.renderImage(CH, D + "/hopeless.png", { range: HOPELESS }); } catch (x) { e = x; }
    return scaleOf(e);
});
files.write(OUT, JSON.stringify(r));
"""

RUNTIME_JS = """
const TOKEN = "@@TOKEN@@", D = "@@DATA@@";
const pause = ms => new Promise(resolve => setTimeout(resolve, ms));
const steps = {};
let xlsx, images, closeHost = null;
async function out(name, value) {
    steps[name] = value;
    console.log("XLC2 " + TOKEN + " " + name + " " + JSON.stringify(value));
    await pause(250);
}
function brief(e) {
    if (e === null || e === undefined) return { thrown: String(e) };
    return { code: e.code !== undefined && e.code !== null ? String(e.code) : null, message: String(e.message || e).slice(0, 160) };
}
async function step(name, fn) {
    const started = Date.now();
    try {
        const value = await fn();
        await out(name, { ok: true, ms: Date.now() - started, value });
    } catch (e) {
        await out(name, { ok: false, ms: Date.now() - started, error: brief(e) });
    }
}
@@COMMON@@
async function withBook(path, fn) {
    const wb = await xlsx.open(path);
    try { return await fn(wb, await wb.sheet(1)); } finally { await wb.close(); }
}
async function main() {
@@PRELUDE@@
    await step("members", async () => ["fill", "fillAsync", "renderImage", "renderImageAsync"].filter(n => typeof xlsx[n] === "function").length);
    const TPL = D + "/tpl.xlsx";
    await step("template", async () => (await xlsx.write(TPL, TEMPLATE_ROWS, { sheet: "S" })).sheets[0].rows);
    await step("fillXlsx", async () => {
        const res = await xlsx.fill(TPL, D + "/filled.xlsx", FILL_DATA);
        return Object.assign(filledRows(await xlsx.read(D + "/filled.xlsx")), { format: res.format, warnings: res.warnings.length });
    });
    await step("fillOds", async () => {
        const res = await xlsx.fillAsync(TPL, D + "/filled.ods", FILL_DATA);
        return Object.assign(filledRows(await xlsx.read(D + "/filled.ods")), { format: res.format, warnings: res.warnings.length });
    });
    await step("fillMissing", async () => (await xlsx.fill(TPL, D + "/missing.xlsx", { title: "x" }, { missing: "error" })).warnings.length);
    await step("fillFormat", async () => {
        const res = await xlsx.fillAsync(TPL, D + "/filled-format.out", FILL_DATA, { format: "ods" });
        return Object.assign(filledRows(await xlsx.read(D + "/filled-format.out", { format: "ods" })), { format: res.format });
    });
    await step("fillFormatCsv", async () => (await xlsx.fill(TPL, D + "/x-format.xlsx", FILL_DATA, { format: "csv" })).format);

    const CH = D + "/chart.xlsx";
    let book = null, sheet = null;
    const reopen = async () => { if (book) await book.close(); book = await xlsx.open(CH); sheet = await book.sheet(1); };
    await step("chartData", async () => (await xlsx.write(CH, CHART_ROWS, { sheet: "S" })).sheets[0].rows);
    await step("chartAdd", async () => {
        await reopen();
        const members = ["renderImage", "addChart", "charts", "removeChart", "updateChart"]
            .filter(n => typeof sheet[n] === "function" && typeof sheet[n + "Async"] === "function").length;
        const ref = await sheet.addChart(SPEC);
        return { index: ref.index, name: ref.name, members };
    });
    await step("chartList", async () => chartInfo(await sheet.chartsAsync()));
    await step("chartUpdate", async () => {
        const ref = await sheet.updateChartAsync(1, { title: "T2" });
        return { index: ref.index, after: chartInfo(await sheet.charts()) };
    });
    await step("chartSecond", async () => (await sheet.addChartAsync(PIE)).index);
    await step("chartSaved", async () => { await book.save(); await reopen(); return chartInfo(await sheet.charts()); });
    await step("chartRemove", async () => {
        await sheet.removeChartAsync(1);
        const now = chartInfo(await sheet.charts());
        await book.save(); await reopen();
        return { now, saved: chartInfo(await sheet.charts()) };
    });
    if (book) { await book.close().catch(() => {}); book = null; }
    await step("chartCsv", async () => {
        await xlsx.write(D + "/c.csv", CHART_ROWS);
        return await withBook(D + "/c.csv", async (wb, s) => (await s.addChart(SPEC)).index);
    });
    await step("writerChart", async () => {
        const w = await xlsx.createWriter(D + "/wchart.xlsx", { sheet: "W" });
        for (const row of CHART_ROWS) await w.addRow(row);
        const ref = await w.addChartAsync(LINE);
        const res = await w.close();
        const back = await withBook(D + "/wchart.xlsx", async (wb, s) => ({ charts: chartInfo(await s.charts()), rows: (await s.read()).length }));
        return { index: ref.index, rows: res.sheets[0].rows, charts: back.charts, readRows: back.rows };
    });

    const ODS = D + "/a.ods";
    await step("odsWrite", async () => { const res = await xlsx.write(ODS, ODS_ROWS, { sheet: "Data" }); return { format: res.format, rows: res.sheets[0].rows }; });
    await step("odsRead", async () => { const back = await xlsx.read(ODS); return { same: JSON.stringify(back) === JSON.stringify(ODS_ROWS), rows: back.length, last: back[3] }; });
    await step("odsNames", async () => await xlsx.sheetNames(ODS));
    await step("odsObject", async () => await withBook(ODS, async (wb, s) => { await s.set("D1", "sum"); await s.set("D2", 42); await wb.save(); return wb.format; }));
    await step("odsObjectRead", async () => { const back = await xlsx.read(ODS); return { d1: back[0][3], d2: back[1][3], rows: back.length }; });
    await step("odsConvert", async () => {
        await xlsx.write(D + "/plain.xlsx", ODS_ROWS);
        const res = await xlsx.convert(D + "/plain.xlsx", D + "/conv.ods");
        const back = await xlsx.read(D + "/conv.ods");
        return { format: res.format, same: JSON.stringify(back) === JSON.stringify(ODS_ROWS) };
    });
    await step("odsWriter", async () => { const w = await xlsx.createWriter(D + "/w.ods"); await w.abort().catch(() => {}); return "opened"; });
    await step("odsChart", async () => {
        await xlsx.write(D + "/chart.ods", CHART_ROWS);
        const index = await withBook(D + "/chart.ods", async (wb, s) => { const ref = await s.addChart(SPEC); await wb.save(); return ref.index; });
        return { index, back: await withBook(D + "/chart.ods", async (wb, s) => chartInfo(await s.charts())) };
    });
    await step("renderFile", async () => { const res = await xlsx.renderImage(CH, D + "/r.png"); return { format: res.format, width: res.width, height: res.height }; });
    await step("renderImage", async () => {
        const img = await xlsx.renderImageAsync([["a", 1], ["b", 2]]);
        const v = { width: img.width, height: img.height, frozen: Object.isFrozen(img), handle: typeof img.__autojs6ImageHandle };
        await images.recycle(img);
        return v;
    });
    await step("renderMaxScale", async () => {
        let e = null;
        try { await xlsx.renderImage(CH, D + "/wide.png", { range: WIDE, scale: 4 }); } catch (x) { e = x; }
        const v = scaleOf(e);
        if (typeof v.maxScale === "number") { const res = await xlsx.renderImageAsync(CH, D + "/wide-fit.png", { range: WIDE, scale: v.maxScale }); v.fit = [res.width, res.height]; }
        return v;
    });
    await step("renderNoScale", async () => {
        let e = null;
        try { await xlsx.renderImage(CH, D + "/hopeless.png", { range: HOPELESS }); } catch (x) { e = x; }
        return scaleOf(e);
    });
}
"""

NODE_PRELUDE = """
    xlsx = require("autojs6:xlsx");
    images = require("autojs6:images");
"""
NODE_TAIL = """
main().catch(e => out("fatal", String((e && e.stack) || e).slice(0, 300))).then(() => out("done", true));
"""
BUN_PRELUDE = """
    const sdk = process.env.AUTOJS6_HOST_CLIENT_MODULE;
    if (!sdk) throw new Error("AUTOJS6_HOST_CLIENT_MODULE is not set (Bun host capability bridge off)");
    const { createHostClient } = await import(sdk);
    const host = await createHostClient();
    xlsx = host.xlsx;
    images = host.images;
    closeHost = typeof host.close === "function" ? () => host.close() : null;
"""
BUN_TAIL = """
await main().catch(e => out("fatal", String((e && e.stack) || e).slice(0, 300)));
await out("done", true);
if (closeHost) await Promise.resolve(closeHost()).catch(() => {});
"""

SERIES = re.compile(r"B\$?2:\$?B\$?4")


def package_times(serial, package):
    dump = base.adb(serial, "shell", "dumpsys", "package", package, check=False)
    version = re.search(r"versionCode=(\d+)", dump)
    updated = re.search(r"lastUpdateTime=([0-9 :-]+)", dump)
    return (int(version.group(1)) if version else None), (updated.group(1).strip() if updated else None)


def run_runtime(serial, runtime, token, data, wait):
    body = base.fill(RUNTIME_JS, TOKEN=token, DATA=data).replace("@@COMMON@@", COMMON_JS)
    directory = f"{REMOTE}/{runtime}"
    base.adb(serial, "shell", f"rm -rf '{directory}'; mkdir -p '{directory}'", check=False)
    if runtime == "node":
        project = {"name": "xlsx-contract2-check", "type": "node", "main": "main.cjs",
                   "node": {"timeoutMs": wait * 1000, "permissions": ["files", "files.write", "image"]}}
        base.push_text(serial, json.dumps(project, indent=2), f"{directory}/project.json")
        base.push_text(serial, body.replace("@@PRELUDE@@", NODE_PRELUDE) + NODE_TAIL, f"{directory}/main.cjs")
        main = "main.cjs"
    else:
        project = {"name": "xlsx-contract2-check", "main": "xlsx-check.js", "bun": {"timeoutMs": min(wait * 1000, 600000)}}
        base.push_text(serial, json.dumps(project, indent=2), f"{directory}/project.json")
        base.push_text(serial, '"bun";' + body.replace("@@PRELUDE@@", BUN_PRELUDE) + BUN_TAIL, f"{directory}/xlsx-check.js")
        main = "xlsx-check.js"
    base.foreground(serial, stop=True)
    marker = f"XLC2 {token} "
    console = base.ConsoleLines(serial, lambda line: line.startswith(marker + "done "))
    try:
        time.sleep(0.5)
        base.adb(serial, "shell", "am", "start", "-n", base.RUN_INTENT, "-e", "path", f"{directory}/{main}")
        started = time.time() + 90
        while time.time() < started and not any(line.startswith(marker) for line in console.lines):
            time.sleep(1)
        if not any(line.startswith(marker) for line in console.lines):
            base.report("INFO", f"{runtime}.start", "no step line within 90 s, the run is sent again")
            base.foreground(serial)
            base.adb(serial, "shell", "am", "start", "-n", base.RUN_INTENT, "-e", "path", f"{directory}/{main}")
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


def judge(p, steps):
    g = steps.get
    value = base.value_of
    check = base.check
    report = base.report
    report("PASS" if value(g("members")) == 4 else "FAIL", f"{p}.members", f"fill / renderImage and Async forms: {value(g('members'))}")
    check(f"{p}.template", value(g("template")) == 3, g("template"))
    for name, fmt in (("fillXlsx", "xlsx"), ("fillOds", "ods")):
        v = value(g(name)) or {}
        check(f"{p}.{name}", v.get("rows") == 4 and v.get("title") == "Report" and v.get("date") is True and v.get("a") == ["Pen", 3]
              and v.get("b") == ["Ink", 5] and v.get("total") == ["Total", 2] and not v.get("marker") and v.get("format") == fmt,
              g(name), "title, Date, two block rows, total, marker cleared")
    entry = g("fillMissing")
    check(f"{p}.fillMissing", bool(entry) and entry.get("ok") is False, entry, "missing: 'error' rejects")
    v = value(g("fillFormat")) or {}
    check(f"{p}.fillFormat", v.get("rows") == 4 and v.get("title") == "Report" and v.get("a") == ["Pen", 3] and not v.get("marker")
          and v.get("format") == "ods", g("fillFormat"), "format 'ods' wins over the extension .out (Q224 (b))")
    check(f"{p}.fillFormatCsv", base.code_of(g("fillFormatCsv")) == "UNSUPPORTED_FORMAT", g("fillFormatCsv"), "format 'csv' is refused")
    check(f"{p}.chartData", value(g("chartData")) == 4, g("chartData"))
    v = value(g("chartAdd")) or {}
    check(f"{p}.chartAdd", v.get("index") == 1 and v.get("members") == 5, g("chartAdd"), "index 1, Sheet has the 5 methods and their Async forms")
    charts = value(g("chartList")) or []
    first = charts[0] if charts else {}
    check(f"{p}.charts", len(charts) == 1 and first.get("type") == "column" and first.get("title") == "T1" and first.get("series") == 1
          and first.get("supported") is True and bool(SERIES.search(str(first.get("values")))), g("chartList"))
    v = value(g("chartUpdate")) or {}
    after = (v.get("after") or [{}])[0]
    check(f"{p}.updateChart", v.get("index") == 1 and after.get("title") == "T2" and after.get("type") == "column", g("chartUpdate"))
    check(f"{p}.addChart2", value(g("chartSecond")) == 2, g("chartSecond"))
    saved = value(g("chartSaved")) or []
    check(f"{p}.chartSaved", [c.get("type") for c in saved] == ["column", "pie"] and saved[0].get("title") == "T2", g("chartSaved"),
          "2 charts after save and reopen")
    v = value(g("chartRemove")) or {}
    now, kept = v.get("now") or [], v.get("saved") or []
    check(f"{p}.removeChart", len(now) == 1 and now[0].get("type") == "pie" and now[0].get("index") == 1 and len(kept) == 1
          and kept[0].get("type") == "pie", g("chartRemove"), "the pie moves to index 1, also after save")
    check(f"{p}.chartCsv", base.code_of(g("chartCsv")) == "UNSUPPORTED", g("chartCsv"), "csv rejects charts")
    v = value(g("writerChart")) or {}
    wc = (v.get("charts") or [{}])[0]
    check(f"{p}.writerChart", v.get("index") == 1 and v.get("rows") == 4 and v.get("readRows") == 4 and len(v.get("charts") or []) == 1
          and wc.get("type") == "line" and bool(SERIES.search(str(wc.get("values")))), g("writerChart"), "buffered rows sent first")
    v = value(g("odsWrite")) or {}
    check(f"{p}.odsWrite", v.get("format") == "ods" and v.get("rows") == 4, g("odsWrite"))
    check(f"{p}.odsRead", (value(g("odsRead")) or {}).get("same") is True, g("odsRead"))
    check(f"{p}.odsNames", value(g("odsNames")) == ["Data"], g("odsNames"))
    check(f"{p}.odsObject", value(g("odsObject")) == "ods", g("odsObject"))
    v = value(g("odsObjectRead")) or {}
    check(f"{p}.odsObjectRead", v.get("d1") == "sum" and v.get("d2") == 42 and v.get("rows") == 4, g("odsObjectRead"))
    v = value(g("odsConvert")) or {}
    check(f"{p}.odsConvert", v.get("format") == "ods" and v.get("same") is True, g("odsConvert"))
    check(f"{p}.odsWriter", base.code_of(g("odsWriter")) == "UNSUPPORTED", g("odsWriter"), "createWriter refuses ods (Q138 (a))")
    v = value(g("odsChart")) or {}
    back = v.get("back") or []
    oc = back[0] if back else {}
    check(f"{p}.odsChart", v.get("index") == 1 and len(back) == 1 and oc.get("type") == "column" and oc.get("title") == "T1"
          and oc.get("series") == 1 and oc.get("supported") is True and bool(SERIES.search(str(oc.get("values")))), g("odsChart"),
          "the chart of an ods file survives save and reopen (P7.6)")
    v = value(g("renderFile")) or {}
    check(f"{p}.renderFile", v.get("format") == "png" and (v.get("width") or 0) > 0 and (v.get("height") or 0) > 0, g("renderFile"),
          "a sheet with a chart drawn into a png file (P10)")
    v = value(g("renderImage")) or {}
    check(f"{p}.renderImage", (v.get("width") or 0) > 0 and (v.get("height") or 0) > 0
          and (p == "rhino" or (v.get("frozen") is True and v.get("handle") == "string")), g("renderImage"),
          "rows drawn into an Image without an output (P10)")
    v = value(g("renderMaxScale")) or {}
    scale, fit = v.get("maxScale"), v.get("fit") or [0, 0]
    check(f"{p}.maxScale", v.get("code") == "LIMIT_EXCEEDED" and v.get("type") == "number" and isinstance(scale, (int, float))
          and 0.25 <= scale < 4 and scale == v.get("hint") and 0 < fit[0] <= 16384 and 0 < fit[1] <= 16384, g("renderMaxScale"),
          "XlsxError.maxScale equals the scale of the message and renders into one image (Q228 (a))")
    v = value(g("renderNoScale")) or {}
    check(f"{p}.maxScaleAbsent", v.get("code") == "LIMIT_EXCEEDED" and v.get("has") is False, g("renderNoScale"),
          "no maxScale when even 0.25 does not fit")


def main():
    sys.stdout.reconfigure(encoding="utf-8", errors="backslashreplace")
    parser = argparse.ArgumentParser(description=__doc__.split(chr(10))[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--parts", default="rhino,node,bun")
    parser.add_argument("--grant-storage", action="store_true", help="set MANAGE_EXTERNAL_STORAGE of the host to allow (read-only AVD)")
    parser.add_argument("--wait", type=int, default=600, help="seconds to wait for each part")
    parser.add_argument("--keep", action="store_true")
    args = parser.parse_args()
    serial = args.serial
    for label, package in (("host", base.HOST), ("plugin", base.PLUGIN)):
        version, updated = package_times(serial, package)
        base.report("INFO", label, f"versionCode {version}, lastUpdateTime {updated}")
    if args.grant_storage:
        base.adb(serial, "shell", "appops", "set", base.HOST, "MANAGE_EXTERNAL_STORAGE", "allow", check=False)
    base.adb(serial, "shell", f"rm -rf '{REMOTE}'; mkdir -p '{REMOTE}/data'", check=False)
    try:
        for part in [name.strip() for name in args.parts.split(",") if name.strip()]:
            data = f"{REMOTE}/data/{part}"
            base.adb(serial, "shell", "mkdir", "-p", data, check=False)
            if part == "rhino":
                out = f"{REMOTE}/rhino.json"
                script = base.fill(RHINO_JS, OUT=out, DATA=data).replace("@@COMMON@@", COMMON_JS)
                base.foreground(serial, stop=True)
                steps, finished = base.run_host_script(serial, script, f"{REMOTE}/rhino-check.js", out, args.wait)
                if not steps:
                    base.report("FAIL", "rhino.run", "no result file")
                    continue
                if not finished:
                    base.report("FAIL", "rhino.finished", "the script did not write its final result (the partial result is judged)")
                judge("rhino", steps)
                continue
            version, updated = package_times(serial, base.RUNTIMES[part])
            if version is None:
                base.report("FAIL", f"{part}.runtime", "not installed")
                continue
            base.report("INFO", f"{part}.runtime", f"versionCode {version}, lastUpdateTime {updated}")
            saved = base.set_bun_grant(serial, "true") if part == "bun" else None
            if part == "bun" and saved is None:
                continue
            try:
                steps = run_runtime(serial, part, uuid.uuid4().hex[:8], data, args.wait)
            finally:
                if saved is not None:
                    base.set_bun_grant(serial, saved)
            if not steps:
                base.report("FAIL", f"{part}.run", "no console output")
                continue
            if "fatal" in steps:
                base.report("FAIL", f"{part}.fatal", str(steps["fatal"])[:300])
            if "done" not in steps:
                base.report("FAIL", f"{part}.done", "the script did not finish in time")
            judge(part, steps)
    finally:
        if not args.keep:
            base.adb(serial, "shell", "rm", "-rf", REMOTE, check=False)
    failed = base.results.count("FAIL")
    print(f"SUMMARY pass={base.results.count('PASS')} fail={failed} info={base.results.count('INFO')}", flush=True)
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
