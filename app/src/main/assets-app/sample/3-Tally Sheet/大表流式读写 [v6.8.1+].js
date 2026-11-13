/**
 * 大表流式读写 [v6.8.1+]
 *
 * xlsx 模块由 3-Tally Sheet 插件提供, 先在插件中心安装并启用.
 * 几万行以上的表格用流式接口, 内存中只保留当前一批行:
 * 1. xlsx.createWriter 返回写入器: addRow / addRows 逐批写入 (行可以是数组或对象), rowCount 为已写行数,
 *    addSheet 开始下一个 sheet, close() 完成并返回结果, abort() 放弃并删除未写完的文件.
 *    选项 header 为表头行, columnWidths, freeze 与 autoFilter 设定版式.
 * 2. xlsx.open(path, { mode: 'stream' }) 以只读流式打开 (修改时报 READ_ONLY); sheet.eachRow(callback, options)
 *    按批回调 (rows, startRow), batch 为每批行数 (1 - 1000, 默认 1000), header 为 true 时以第一行为键给出对象;
 *    回调返回 false 时提前结束,
 *    返回值为已读行数.
 * 3. 每个方法都有 xxxAsync 形式, 返回 Promise, 调用 cancel() 可以取消 (以 CANCELLED 拒绝);
 *    onProgress 回调报告进度 { opId, stage, percent, current, total } (只用于异步形式).
 * 可选参数 (engines.execScriptFile 的 arguments): rows 为写入的行数 (默认 50000), outDir 为输出目录
 * (默认为 /sdcard/Documents/3-Tally Sheet/samples/stream), output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let base = files.join(files.getSdcardPath(), 'Documents', '3-Tally Sheet');
let outDir = args.outDir ? String(args.outDir) : files.join(base, 'samples', 'stream');
let total = args.rows ? Number(args.rows) : 50000;
let summary = { errors: [] };

function outPath(name) {
    return files.join(outDir, name);
}

function report(label, e) {
    console.error(label + ' 失败 [' + (e.code || e.name) + ']: ' + e.message);
    summary.errors.push(label + ': ' + (e.code || e.name));
}

/* 运行 body, 返回它抛出的 XlsxError 的 code; 没有抛出时返回 'OK'. */
function codeOf(body) {
    try {
        body();
        return 'OK';
    } catch (e) {
        if (e instanceof xlsx.XlsxError) return e.code;
        throw e;
    }
}

/* 第 i 行订单: 编号, 客户, 金额. */
function order(i) {
    return [i, '客户 ' + (i % 97 + 1), (i * 37 % 10000) / 100];
}

function syncPart(path) {
    /* 1. 写入器. */
    try {
        let started = Date.now();
        let w = xlsx.createWriter(path, { sheet: '订单', header: ['编号', '客户', '金额'], columnWidths: { A: 10, B: 14 }, freeze: { rows: 1 } });
        try {
            let batch = [];
            for (let i = 1; i <= total; i++) {
                batch.push(order(i));
                if (batch.length === 1000) {
                    w.addRows(batch);
                    batch = [];
                }
            }
            if (batch.length) w.addRows(batch);
            w.addSheet('说明', { header: ['键', '值'] });
            w.addRow({ '键': '行数', '值': total });
            let res = w.close();
            summary.writer = { sheets: res.sheets.map(s => s.name + ':' + s.rows), ms: Date.now() - started, sizeBytes: files.exists(path) ? new java.io.File(path).length() : -1 };
            console.log('写入', total, '行用时', summary.writer.ms, 'ms | sheet:', summary.writer.sheets.join(', '));
        } catch (e) {
            w.abort();
            throw e;
        }
        let aborted = outPath('aborted.xlsx');
        let a = xlsx.createWriter(aborted);
        a.addRow(['不会保存']);
        a.abort();
        summary.abort = files.exists(aborted);
        console.log('abort() 之后文件存在:', summary.abort);
    } catch (e) {
        report('写入器', e);
    }

    /* 2. 流式读取. */
    let wb = null;
    try {
        let started = Date.now();
        wb = xlsx.open(path, { mode: 'stream' });
        let s = wb.sheet('订单');
        let sum = 0, batches = 0;
        let count = s.eachRow((rows, start) => {
            batches++;
            for (let i = 0; i < rows.length; i++) sum += rows[i]['金额'];
        }, { header: true, batch: 1000 });
        let first = null;
        let scanned = s.eachRow((rows) => {
            for (let i = 0; i < rows.length; i++) {
                if (rows[i]['金额'] > 99.9) {
                    first = rows[i];
                    return false;
                }
            }
        }, { header: true, batch: 500 });
        summary.stream = {
            mode: wb.mode,
            count: count,
            batches: batches,
            sum: Math.round(sum * 100) / 100,
            first: first,
            scanned: scanned,
            readOnly: codeOf(() => s.set('A1', 'x')),
            ms: Date.now() - started,
        };
        console.log('流式读取', count, '行, 分', batches, '批, 金额合计', summary.stream.sum, '| 用时', summary.stream.ms, 'ms');
        console.log('第一笔金额超过 99.9 的订单:', JSON.stringify(first), '| 提前结束时已读', scanned, '行');
        console.log('流式打开时修改:', summary.stream.readOnly);
    } catch (e) {
        report('流式读取', e);
    } finally {
        if (wb) wb.close();
    }
}

async function asyncPart(path) {
    /* 3. 异步写入并显示进度, 然后异步逐批读取. */
    try {
        let stages = [], last = 0;
        let rows = [['编号', '客户', '金额']];
        for (let i = 1; i <= 20000; i++) rows.push(order(i));
        let res = await xlsx.writeAsync(outPath('async.xlsx'), rows, {
            onProgress: (p) => {
                if (stages.indexOf(p.stage) < 0) stages.push(p.stage);
                last = p.percent;
            },
        });
        let wb = xlsx.open(outPath('async.xlsx'), { mode: 'stream' });
        let seen = 0;
        try {
            await wb.sheet(1).eachRowAsync((batch) => {
                seen += batch.length;
            }, { batch: 1000 });
        } finally {
            wb.close();
        }
        summary.async = { rows: res.sheets[0].rows, stages: stages, last: last, seen: seen };
        console.log('writeAsync:', res.sheets[0].rows, '行 | 阶段', stages.join(', '), '| 最后进度', last + '% | eachRowAsync 读到', seen, '行');
    } catch (e) {
        report('异步读写', e);
    }

    /* 取消: cancel() 返回 true 表示已发出取消; 操作已经完成时返回 false, Promise 照常给出结果. */
    let rows = [];
    for (let i = 1; i <= 100000; i++) rows.push(order(i));
    let task = xlsx.writeAsync(outPath('cancelled.xlsx'), rows);
    await new Promise(resolve => setTimeout(resolve, 200));
    let cancelled = task.cancel();
    try {
        await task;
        summary.cancel = 'finished';
        console.log('取消前已经完成');
    } catch (e) {
        if (e instanceof xlsx.XlsxError && e.code === 'CANCELLED') {
            summary.cancel = 'CANCELLED';
            console.log('cancel() =', cancelled, '| 已取消, 输出文件存在:', files.exists(outPath('cancelled.xlsx')));
        } else {
            report('取消', e);
        }
    }
}

if (!xlsx.isAvailable()) {
    summary.errors.push('PLUGIN_UNAVAILABLE');
    console.error('3-Tally Sheet 插件未安装或未启用, 请先在插件中心安装并启用.');
    if (args.output) files.write(String(args.output), JSON.stringify(summary));
} else {
    files.ensureDir(outPath('.keep'));
    let path = outPath('orders.xlsx');
    syncPart(path);
    asyncPart(path).catch(e => report('异步演示', e)).then(() => {
        if (args.output) files.write(String(args.output), JSON.stringify(summary));
    });
}
