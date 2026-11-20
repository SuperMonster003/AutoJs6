/**
 * 长表分页渲染 [v6.8.1+]
 *
 * xlsx 模块由 3-Tally Sheet 插件提供, 先在插件中心安装并启用.
 * 一张图片至多 16384 像素宽或高, 总像素至多 1600 万; 超出时报 LIMIT_EXCEEDED, 错误的 maxScale 属性给出能放下的最大 scale
 * (缩到 0.25 仍放不下时没有该属性; 较早的 AutoJs6 6.8.1 开发版本只在消息里给出).
 * 长表可以分页, 每页一个文件:
 * - pages: true 按上限自动分页; pages: { maxRows, maxHeight, repeatRows } 指定每页至多几行, 至多多高 (像素),
 *   以及每页顶部重复前几行 (默认重复冻结的行, 第 2 页起画在顶部). 切点不会落在合并单元格中间.
 * - 文件名为输出主名加 -1, -2 ... (如 report-1.png), 结果为 { paths, format, pages: [{ index, path, range, width, height, sizeBytes }], warnings }.
 * - 至多 200 页; 分页时必须给出输出路径.
 * 演示:
 * 1. 1000 行的表不分页直接画, 得到 LIMIT_EXCEEDED; 再按 maxScale 缩小, 画成一张图片.
 * 2. pages: { maxRows: 100 } 分成 10 页, 冻结的表头在每页重复.
 * 3. pages: { maxHeight: 1200, repeatRows: 2 } 按高度分页并重复前两行.
 * 4. xlsx.renderImageAsync 返回 Promise, onProgress 报告进度.
 * 可选参数 (engines.execScriptFile 的 arguments): rows 为表的行数 (默认 1000), outDir 为输出目录
 * (默认为 /sdcard/Documents/3-Tally Sheet/samples/render-pages), output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let base = files.join(files.getSdcardPath(), 'Documents', '3-Tally Sheet');
let outDir = args.outDir ? String(args.outDir) : files.join(base, 'samples', 'render-pages');
let total = args.rows ? Number(args.rows) : 1000;
let summary = { errors: [] };

function outPath(name) {
    return files.join(outDir, name);
}

function report(label, e) {
    console.error(label + ' 失败 [' + (e.code || e.name) + ']: ' + e.message);
    summary.errors.push(label + ': ' + (e.code || e.name));
}

/* LIMIT_EXCEEDED 时能放下的最大 scale, 没有时为 null. 没有 maxScale 属性的 AutoJs6 (较早的 6.8.1 开发版本) 从消息中读取. */
function maxScaleOf(e) {
    if (e.code !== 'LIMIT_EXCEEDED') return null;
    if (typeof e.maxScale === 'number') return e.maxScale;
    let m = /largest scale that fits is ([0-9.]+)/.exec(String(e.message));
    return m ? Number(m[1]) : null;
}

/* 分页结果的概要: 页数, 每页的范围, 最大的宽高. */
function pagesOf(res) {
    return {
        count: res.pages.length,
        ranges: res.pages.map(p => p.range),
        files: res.paths.map(p => files.getName(p)),
        maxWidth: Math.max.apply(null, res.pages.map(p => p.width)),
        maxHeight: Math.max.apply(null, res.pages.map(p => p.height)),
    };
}

if (!xlsx.isAvailable()) {
    summary.errors.push('PLUGIN_UNAVAILABLE');
    console.error('3-Tally Sheet 插件未安装或未启用, 请先在插件中心安装并启用.');
} else {
    files.ensureDir(outPath('.keep'));
    let book = outPath('ledger.xlsx');

    try {
        let rows = [];
        for (let i = 1; i <= total; i++) rows.push([i, '流水 ' + i, (i * 37) % 1000 / 10, i % 3 === 0 ? '支出' : '收入']);
        xlsx.write(book, rows, {
            sheet: '流水',
            header: ['序号', '摘要', '金额', '类型'],
            styles: { header: { font: { bold: true }, fill: '#E2EFDA' } },
            columnWidths: { A: 8, B: 14, C: 10, D: 8 },
            freeze: { rows: 1 },
        });
    } catch (e) {
        report('准备工作簿', e);
    }

    /* 1. 不分页: 超出单张图片的上限. */
    try {
        xlsx.renderImage(book, outPath('ledger.png'));
        summary.single = 'OK';
        console.log('不分页也画下了 (行数较少时)');
    } catch (e) {
        if (!(e instanceof xlsx.XlsxError)) throw e;
        summary.single = e.code;
        console.log('不分页 ->', e.code, '|', e.message);
        let scale = maxScaleOf(e);
        if (scale !== null) {
            /* 按能放下的最大 scale 画成一张图片. */
            try {
                let res = xlsx.renderImage(book, outPath('ledger-fit.png'), { scale: scale });
                summary.fit = { scale: scale, fromProperty: typeof e.maxScale === 'number', width: res.width, height: res.height };
                console.log('按 maxScale', scale, '画成一张:', res.width, 'x', res.height);
            } catch (e2) {
                report('按 maxScale 绘制', e2);
            }
        }
    }

    /* 2. 每页至多 100 行, 冻结的表头在每页重复. */
    try {
        let res = xlsx.renderImage(book, outPath('ledger.png'), { pages: { maxRows: 100 } });
        summary.byRows = pagesOf(res);
        console.log('按行数分页:', summary.byRows.count, '页 |', summary.byRows.ranges.slice(0, 3).join(', '), '...');
        console.log('文件:', summary.byRows.files.slice(0, 3).join(', '), '...');
    } catch (e) {
        report('按行数分页', e);
    }

    /* 3. 每页至多 1200 像素高, 重复前两行 (表头与第一条流水). */
    try {
        let res = xlsx.renderImage(book, outPath('ledger-tall.jpg'), { range: 'A1:D300', pages: { maxHeight: 1200, repeatRows: 2 }, quality: 80 });
        summary.byHeight = pagesOf(res);
        console.log('按高度分页:', summary.byHeight.count, '页 | 最高', summary.byHeight.maxHeight, '像素');
    } catch (e) {
        report('按高度分页', e);
    }
}

/* 4. 异步形式与进度. */
async function asyncPart(book) {
    let last = 0;
    try {
        let res = await xlsx.renderImageAsync(book, outPath('ledger-async.png'), {
            pages: true,
            scale: 0.5,
            onProgress: (p) => {
                last = p.percent;
            },
        });
        summary.async = { pages: res.pages.length, last: last };
        console.log('renderImageAsync:', res.pages.length, '页 | 最后进度', last + '%');
    } catch (e) {
        report('xlsx.renderImageAsync', e);
    }
}

function finish() {
    if (args.output) files.write(String(args.output), JSON.stringify(summary));
}

if (xlsx.isAvailable() && files.exists(outPath('ledger.xlsx'))) {
    asyncPart(outPath('ledger.xlsx')).catch(e => report('异步演示', e)).then(finish);
} else {
    finish();
}
