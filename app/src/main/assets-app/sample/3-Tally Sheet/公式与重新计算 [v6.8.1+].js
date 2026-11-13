/**
 * 公式与重新计算 [v6.8.1+]
 *
 * xlsx 模块由 3-Tally Sheet 插件提供, 先在插件中心安装并启用.
 * 公式写成 { f: '公式' } (不带等号); 以 '=' 开头的字符串默认按文本写入, 选项 formulas 为 true 时才当作公式.
 * 演示:
 * 1. 写入公式: 默认 (evaluate 不为 false) 保存前计算一遍并缓存结果, 读取时得到计算结果;
 *    cells 为 true 时单元格详情的 f 为公式文本.
 * 2. evaluate 为 false 时不计算 (写大表更快), 之后用 xlsx.recalc 重新计算并另存 (output) 或写回原文件.
 * 3. 对象层修改单元格后, wb.recalc() 重新计算整个工作簿, wb.save() 保存时同样会计算.
 * 4. 无法解析的公式报 FORMULA_ERROR (或 INVALID_ARGUMENT).
 * 可选参数 (engines.execScriptFile 的 arguments): outDir 为输出目录 (默认为 /sdcard/Documents/3-Tally Sheet/samples/formula),
 * output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let base = files.join(files.getSdcardPath(), 'Documents', '3-Tally Sheet');
let outDir = args.outDir ? String(args.outDir) : files.join(base, 'samples', 'formula');
let summary = { errors: [] };

const ROWS = [
    ['商品', '数量', '单价', '小计'],
    ['钢笔', 3, 1.5, { f: 'B2*C2' }],
    ['笔记本', 2, 12, { f: 'B3*C3' }],
    ['合计', { f: 'SUM(B2:B3)' }, '', { f: 'SUM(D2:D3)' }],
];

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

function column(rows, index) {
    return rows.map(r => r[index]);
}

if (!xlsx.isAvailable()) {
    summary.errors.push('PLUGIN_UNAVAILABLE');
    console.error('3-Tally Sheet 插件未安装或未启用, 请先在插件中心安装并启用.');
} else {
    files.ensureDir(outPath('.keep'));
    let path = outPath('invoice.xlsx');

    /* 1. 写入公式并读取结果. */
    try {
        xlsx.write(path, ROWS);
        let wb = xlsx.open(path);
        try {
            summary.evaluate = {
                totals: column(xlsx.read(path, { range: 'D2:D4' }), 0),
                formula: wb.sheet(1).cell('D4', { cells: true }).f,
            };
        } finally {
            wb.close();
        }
        let text = outPath('text.xlsx');
        xlsx.write(text, [[1, 2, '=A1+B1']]);
        let asText = xlsx.read(text)[0][2];
        xlsx.write(text, [[1, 2, '=A1+B1']], { formulas: true });
        summary.formulasOption = { asText: asText, asFormula: xlsx.read(text)[0][2] };
        console.log('小计:', summary.evaluate.totals.join(', '), '| D4 的公式:', summary.evaluate.formula);
        console.log("'=A1+B1' 默认按文本:", asText, '| formulas: true 时:', summary.formulasOption.asFormula);
    } catch (e) {
        report('写入公式', e);
    }

    /* 2. 先不计算, 再用 xlsx.recalc 重新计算. */
    try {
        let deferred = outPath('deferred.xlsx');
        xlsx.write(deferred, ROWS, { evaluate: false });
        let res = xlsx.recalc(deferred, { output: outPath('recalculated.xlsx') });
        summary.recalc = {
            sheets: res.sheets.length,
            totals: column(xlsx.read(outPath('recalculated.xlsx'), { range: 'D2:D4' }), 0),
        };
        console.log('recalc 之后的小计:', summary.recalc.totals.join(', '));
    } catch (e) {
        report('xlsx.recalc', e);
    }

    /* 3. 修改单元格后重新计算. */
    try {
        let wb = xlsx.open(path);
        try {
            let s = wb.sheet(1);
            s.set('B2', 10);
            wb.recalc();
            let afterRecalc = s.cell('D2');
            s.set('C3', 15);
            wb.save();
            summary.edit = { afterRecalc: afterRecalc, total: xlsx.read(path, { range: 'D4:D4' })[0][0] };
        } finally {
            wb.close();
        }
        console.log('数量改为 10 后的小计:', summary.edit.afterRecalc, '| 保存后的合计:', summary.edit.total);
    } catch (e) {
        report('修改后重新计算', e);
    }

    /* 4. 无法解析的公式. */
    try {
        summary.bad = codeOf(() => xlsx.write(outPath('bad.xlsx'), [[{ f: 'SUM(' }]]));
        console.log("公式 'SUM(':", summary.bad);
    } catch (e) {
        report('错误公式', e);
    }
}

if (args.output) {
    files.write(String(args.output), JSON.stringify(summary));
}
