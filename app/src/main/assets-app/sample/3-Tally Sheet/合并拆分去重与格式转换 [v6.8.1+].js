/**
 * 合并拆分去重与格式转换 [v6.8.1+]
 *
 * xlsx 模块由 3-Tally Sheet 插件提供, 先在插件中心安装并启用.
 * 这些工具与插件工具箱的向导相同, 每个都写出新文件, 不改动输入文件.
 * 演示:
 * 1. xlsx.convert 在 xlsx, xls, csv 与 tsv 之间转换 (输出格式按扩展名, format 选项可以覆盖).
 * 2. xlsx.merge 合并多个文件: 默认每个输入的每个 sheet 复制到输出 (sheetNames 为每个输入命名, 同一输入的其他 sheet 依次加 ' (2)' 等);
 *    mode 为 'rows' 时把所有行接到一个 sheet, header 为 true 时只保留第一个输入的表头; outputPassword 加密输出.
 * 3. xlsx.split 拆分: 默认每个 sheet 一个文件, by: { rows: n } 每 n 行一份 (每份重复表头), by: { column: 'D' } 按该列的值分组;
 *    namePattern 设定文件名 ({index} 为序号), 返回 { paths }.
 * 4. xlsx.dedupe 按指定列去掉重复行: keep 为 'first' (默认) 或 'last', 返回 { removed }.
 * 5. 每个方法都有 xxxAsync 形式, 返回 Promise, 可以 cancel(), onProgress 回调报告进度.
 * 可选参数 (engines.execScriptFile 的 arguments): outDir 为输出目录 (默认为 /sdcard/Documents/3-Tally Sheet/samples/tools),
 * output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let base = files.join(files.getSdcardPath(), 'Documents', '3-Tally Sheet');
let outDir = args.outDir ? String(args.outDir) : files.join(base, 'samples', 'tools');
let summary = { errors: [] };

const HEAD = ['名称', '数量', '单价', '产地'];
const ROWS = [['苹果', 3, 1.5, '山东'], ['香蕉', 12, 0.25, '海南'], ['樱桃', 7, 4, '山东'], ['芒果', 4, 6, '海南'], ['苹果', 9, 1.6, '陕西']];

function outPath(name) {
    return files.join(outDir, name);
}

function report(label, e) {
    console.error(label + ' 失败 [' + (e.code || e.name) + ']: ' + e.message);
    summary.errors.push(label + ': ' + (e.code || e.name));
}

function column(rows, index) {
    return rows.map(r => r[index]);
}

function syncPart(book, more) {
    /* 1. 格式转换. */
    try {
        let xls = xlsx.convert(book, outPath('fruits.xls'));
        let csv = xlsx.convert(outPath('fruits.xls'), outPath('fruits.csv'));
        summary.convert = { xls: xls.format, csv: csv.format, back: xlsx.read(outPath('fruits.csv')).length };
        console.log('xlsx -> xls:', xls.format, '| xls -> csv:', csv.format, '|', summary.convert.back, '行');
    } catch (e) {
        report('xlsx.convert', e);
    }

    /* 2. 合并. */
    try {
        let sheets = xlsx.merge([book, more], outPath('merged-sheets.xlsx'), { sheetNames: ['水果', '新到'] });
        let rows = xlsx.merge([book, more], outPath('merged-rows.xlsx'), { mode: 'rows', header: true });
        let locked = xlsx.merge([book, more], outPath('merged-locked.xlsx'), { outputPassword: 'merged' });
        summary.merge = {
            sheets: sheets.sheets.map(s => s.name),
            rows: xlsx.read(rows.path || outPath('merged-rows.xlsx')).length,
            locked: xlsx.info(outPath('merged-locked.xlsx'), { password: 'merged' }).encrypted,
            warnings: locked.warnings,
        };
        console.log('合并为多个 sheet:', summary.merge.sheets.join(', '), '| 合并到一个 sheet:', summary.merge.rows, '行 | 加密输出:', summary.merge.locked);
    } catch (e) {
        report('xlsx.merge', e);
    }

    /* 3. 拆分. */
    try {
        let bySheet = xlsx.split(book, outPath('split/by-sheet'));
        let byRows = xlsx.split(book, outPath('split/by-rows'), { sheet: '水果', by: { rows: 2 }, namePattern: 'part-{index}' });
        let byColumn = xlsx.split(book, outPath('split/by-origin'), { sheet: '水果', by: { column: 'D' } });
        summary.split = {
            bySheet: bySheet.paths.length,
            byRows: byRows.paths.map(p => files.getName(p)),
            header: xlsx.read(byRows.paths[1])[0],
            byColumn: byColumn.paths.map(p => files.getName(p)),
        };
        console.log('按 sheet:', bySheet.paths.length, '份 | 每 2 行:', summary.split.byRows.join(', '), '| 按产地:', summary.split.byColumn.join(', '));
    } catch (e) {
        report('xlsx.split', e);
    }

    /* 4. 去重. */
    try {
        let first = xlsx.dedupe(book, outPath('dedupe-first.xlsx'), { sheet: '水果', columns: 'A', header: true });
        let last = xlsx.dedupe(book, outPath('dedupe-last.xlsx'), { sheet: '水果', columns: 'A', keep: 'last', header: true });
        let both = xlsx.dedupe(book, outPath('dedupe-ad.xlsx'), { sheet: '水果', columns: ['A', 'D'], header: true });
        summary.dedupe = {
            removed: [first.removed, last.removed, both.removed],
            first: column(xlsx.read(outPath('dedupe-first.xlsx')), 0),
            last: column(xlsx.read(outPath('dedupe-last.xlsx')), 0),
        };
        console.log('按名称去重 (保留第一个):', summary.dedupe.first.join(', '), '| 保留最后一个:', summary.dedupe.last.join(', '),
            '| 按名称与产地:', 'removed', both.removed);
    } catch (e) {
        report('xlsx.dedupe', e);
    }
}

async function asyncPart(book, more) {
    /* 5. 异步合并并显示进度. */
    try {
        let stages = [];
        let res = await xlsx.mergeAsync([book, more, book], outPath('merged-async.xlsx'), {
            mode: 'rows',
            header: true,
            onProgress: (p) => {
                if (stages.indexOf(p.stage) < 0) stages.push(p.stage);
            },
        });
        summary.mergeAsync = { rows: res.sheets[0].rows, stages: stages };
        console.log('mergeAsync:', res.sheets[0].rows, '行 | 阶段', stages.join(', '));
    } catch (e) {
        report('xlsx.mergeAsync', e);
    }
}

if (!xlsx.isAvailable()) {
    summary.errors.push('PLUGIN_UNAVAILABLE');
    console.error('3-Tally Sheet 插件未安装或未启用, 请先在插件中心安装并启用.');
    if (args.output) files.write(String(args.output), JSON.stringify(summary));
} else {
    files.ensureDir(outPath('.keep'));
    let book = outPath('fruits.xlsx');
    let more = outPath('more.xlsx');
    try {
        xlsx.writeAll(book, { '水果': [HEAD].concat(ROWS), '说明': [['键', '值'], ['来源', '样例']] });
        xlsx.write(more, [HEAD, ['葡萄', 5, 2.8, '新疆'], ['橙子', 6, 3, '江西']]);
    } catch (e) {
        report('准备输入', e);
    }
    syncPart(book, more);
    asyncPart(book, more).catch(e => report('异步演示', e)).then(() => {
        if (args.output) files.write(String(args.output), JSON.stringify(summary));
    });
}
