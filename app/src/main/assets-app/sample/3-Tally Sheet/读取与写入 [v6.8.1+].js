/**
 * 读取与写入 [v6.8.1+]
 *
 * xlsx 模块由 3-Tally Sheet 插件提供, 先在插件中心安装并启用.
 * 支持 xlsx, xlsm, xls, csv 与 tsv; 读取时按文件内容判断格式, 写入时按扩展名决定格式.
 * 行列编号与 sheet 序号都从 1 开始; 单元格引用写作 'A1', 区域写作 'A1:D4'.
 * 演示:
 * 1. xlsx.write 把二维数组写成一个 sheet (第一行即表头); xlsx.writeAll 一次写多个 sheet; 写入对象数组时键名成为表头行.
 * 2. xlsx.info 返回格式, 是否加密与每个 sheet 的名称, 行列数和区域; xlsx.sheetNames 只返回名称.
 * 3. xlsx.read 读取一个 sheet (默认第一个): header 为 true 时以第一行为键返回对象数组, range 限定区域,
 *    from / to 限定行号, limit 限定行数, cells 为 true 时返回单元格详情 { t, v, ref, ... }, formatted 为 true 时返回显示文本;
 *    xlsx.readAll 读取全部 sheet, 返回以 sheet 名称为键的对象.
 * 4. xlsx.append 在末行之后追加行; createIfMissing 为 true 时文件不存在就新建.
 * 5. 出错时抛出 xlsx.XlsxError, code 为错误码 (例如 FILE_NOT_FOUND, SHEET_NOT_FOUND, INVALID_ARGUMENT).
 * 输出路径可以只写文件名 (例如 xlsx.write('report.xlsx', rows)), 此时写到 /sdcard/Documents/3-Tally Sheet/ 下.
 * 可选参数 (engines.execScriptFile 的 arguments): outDir 为输出目录 (默认为 /sdcard/Documents/3-Tally Sheet/samples/read-write),
 * output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let base = files.join(files.getSdcardPath(), 'Documents', '3-Tally Sheet');
let outDir = args.outDir ? String(args.outDir) : files.join(base, 'samples', 'read-write');
let summary = { errors: [] };

const HEAD = ['名称', '数量', '单价', '在售'];
const ROWS = [['苹果', 3, 1.5, true], ['香蕉', 12, 0.25, false], ['樱桃', 7, 4, true]];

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

if (!xlsx.isAvailable()) {
    summary.errors.push('PLUGIN_UNAVAILABLE');
    console.error('3-Tally Sheet 插件未安装或未启用, 请先在插件中心安装并启用.');
} else {
    files.ensureDir(outPath('.keep'));
    let book = outPath('fruits.xlsx');
    let multi = outPath('two-sheets.xlsx');

    /* 1. 写入. */
    try {
        let res = xlsx.write(book, [HEAD].concat(ROWS));
        let all = xlsx.writeAll(multi, {
            '水果': [HEAD].concat(ROWS),
            '备注': [['键', '值'], ['来源', '样例'], ['日期', '2026-11-14']],
        });
        xlsx.write(outPath('objects.xlsx'), [{ name: 'Apple', qty: 3 }, { name: 'Banana', qty: 12 }]);
        summary.write = {
            rows: res.sheets[0].rows,
            cols: res.sheets[0].cols,
            sheets: all.sheets.map(s => s.name),
            objects: xlsx.read(outPath('objects.xlsx'))[0],
        };
        console.log('已写入:', book, '|', res.sheets[0].rows, '行', res.sheets[0].cols, '列');
        console.log('多个 sheet:', summary.write.sheets.join(', '), '| 对象数组的表头:', summary.write.objects.join(', '));
    } catch (e) {
        report('xlsx.write', e);
    }

    /* 2. 文件信息. */
    try {
        let info = xlsx.info(multi);
        summary.info = {
            format: info.format,
            encrypted: info.encrypted,
            sheets: info.sheets.map(s => s.name + ' ' + s.rows + 'x' + s.cols + ' ' + s.dimension),
            names: xlsx.sheetNames(multi),
        };
        console.log('格式:', info.format, '| 加密:', info.encrypted, '| sheet:', summary.info.sheets.join('; '));
    } catch (e) {
        report('xlsx.info', e);
    }

    /* 3. 读取. */
    try {
        let rows = xlsx.read(book);
        let objects = xlsx.read(book, { header: true });
        let cell = xlsx.read(book, { range: 'C2:C2', cells: true })[0][0];
        let all = xlsx.readAll(multi);
        summary.read = {
            rows: rows.length,
            first: objects[0],
            range: xlsx.read(book, { range: 'A2:B3' }),
            fromTo: xlsx.read(book, { from: 3, to: 4 }).map(r => r[0]),
            limit: xlsx.read(book, { limit: 2 }).length,
            cell: { t: cell.t, v: cell.v, ref: cell.ref },
            formatted: xlsx.read(book, { range: 'C2:C2', formatted: true })[0][0],
            bySheet: xlsx.read(multi, { sheet: '备注' })[1],
            readAll: Object.keys(all),
        };
        console.log('二维数组:', JSON.stringify(rows));
        console.log('对象数组的第一项:', JSON.stringify(objects[0]));
        console.log('A2:B3:', JSON.stringify(summary.read.range), '| 第 3 - 4 行:', summary.read.fromTo.join(', '));
        console.log('C2 详情:', JSON.stringify(summary.read.cell), '| 显示文本:', summary.read.formatted);
        console.log('readAll 的键:', summary.read.readAll.join(', '));
    } catch (e) {
        report('xlsx.read', e);
    }

    /* 4. 追加. */
    try {
        let res = xlsx.append(book, [['葡萄', 5, 2.8, true]]);
        let log = outPath('log.csv');
        if (files.exists(log)) files.remove(log);
        let missing = codeOf(() => xlsx.append(log, [['时间', '事件']]));
        xlsx.append(log, [['时间', '事件'], ['09:00', '开始']], { createIfMissing: true });
        xlsx.append(log, [['09:30', '结束']]);
        summary.append = { rows: res.sheets[0].rows, last: xlsx.read(book)[4], missing: missing, log: xlsx.read(log).length };
        console.log('追加后共', res.sheets[0].rows, '行 | 文件不存在时:', missing, '| 新建后的日志行数:', summary.append.log);
    } catch (e) {
        report('xlsx.append', e);
    }

    /* 5. 错误码. */
    try {
        summary.codes = {
            missingFile: codeOf(() => xlsx.read(outPath('missing.xlsx'))),
            missingSheet: codeOf(() => xlsx.read(book, { sheet: '不存在' })),
            badOption: codeOf(() => xlsx.read(book, { bogus: 1 })),
        };
        console.log('错误码:', JSON.stringify(summary.codes));
    } catch (e) {
        report('错误码', e);
    }
}

if (args.output) {
    files.write(String(args.output), JSON.stringify(summary));
}
