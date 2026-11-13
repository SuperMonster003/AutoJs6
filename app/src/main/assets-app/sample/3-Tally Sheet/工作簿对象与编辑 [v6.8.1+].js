/**
 * 工作簿对象与编辑 [v6.8.1+]
 *
 * xlsx 模块由 3-Tally Sheet 插件提供, 先在插件中心安装并启用.
 * xlsx.create 新建工作簿, xlsx.open 打开已有文件; 一次打开后可以多次读取和修改, 用 save 保存, 用完调用 close()
 * (每个脚本至多同时打开 16 个工作簿或写入器, 脚本结束时自动关闭).
 * 演示:
 * 1. 新建工作簿: sheet.setRows 从指定行起写入多行, sheet.set 写单元格, sheet.append 在末行之后追加,
 *    insertRows / deleteRows / insertColumns / deleteColumns 插入与删除行列, sort 按列排序 (hasHeader 为 true 时表头不参与).
 * 2. 管理 sheet: addSheet, renameSheet, copySheet, moveSheet (序号从 1 开始), setSheetHidden, removeSheet.
 * 3. 打开已有文件: wb.sheet(名称或序号) 返回 sheet 对象, 带 name, index, rows, cols, dimension 属性;
 *    sheet.cell 读单元格, sheet.find 查找文字并返回 [{ ref, ... }], sheet.read 读取区域; wb.save() 不给路径时写回原文件.
 * 4. 关闭后再调用会抛出 XlsxError.
 * 可选参数 (engines.execScriptFile 的 arguments): outDir 为输出目录 (默认为 /sdcard/Documents/3-Tally Sheet/samples/workbook),
 * output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let base = files.join(files.getSdcardPath(), 'Documents', '3-Tally Sheet');
let outDir = args.outDir ? String(args.outDir) : files.join(base, 'samples', 'workbook');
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
    let path = outPath('inventory.xlsx');

    /* 1 - 2. 新建工作簿, 编辑后另存. */
    try {
        let wb = xlsx.create({ sheet: '库存' });
        try {
            let s = wb.sheet('库存');
            s.setRows(1, [HEAD].concat(ROWS));
            s.append([['葡萄', 5, 2.8, true]]);
            s.insertRows(2, 1);
            s.setRows(2, [['梨', 9, 3.2, false]]);
            s.insertColumns(1, 1);
            s.set('A1', '序号');
            s.deleteColumns(1, 1);
            s.sort(2, { desc: true, hasHeader: true, range: s.dimension });
            s.set('E1', '更新于');
            s.set('E2', '2026-11-14');
            let order = column(s.read({ range: 'A2:A6' }), 0);
            let dimension = s.dimension;
            let kinds = s.rows - 1;

            wb.addSheet('临时');
            wb.renameSheet('临时', '汇总');
            wb.sheet('汇总').setRows(1, [['品种数', kinds]]);
            wb.copySheet('库存', '库存备份');
            wb.moveSheet('汇总', 1);
            wb.setSheetHidden('库存备份', true);
            wb.addSheet('草稿');
            wb.removeSheet('草稿');

            let res = wb.save(path);
            summary.create = { sheets: res.sheets.map(x => x.name), order: order, dimension: dimension };
            console.log('已保存:', path, '| sheet:', summary.create.sheets.join(', '));
            console.log('按数量降序:', summary.create.order.join(', '));
        } finally {
            wb.close();
        }
        summary.hidden = xlsx.info(path).sheets.filter(x => x.hidden).map(x => x.name);
        console.log('隐藏的 sheet:', summary.hidden.join(', '));
    } catch (e) {
        report('新建工作簿', e);
    }

    /* 3. 打开已有文件, 修改后写回. */
    let wb = null;
    try {
        wb = xlsx.open(path);
        let s = wb.sheet('库存');
        let found = s.find('香蕉');
        let row = Number(found[0].ref.replace(/[A-Z]+/, ''));
        s.set('B' + row, s.cell(row, 2) + 8);
        s.deleteRows(s.rows, 1);
        wb.save();
        summary.open = {
            sheet: { name: s.name, index: s.index, rows: s.rows, cols: s.cols },
            names: wb.sheetNames(),
            found: found.map(f => f.ref),
            first: wb.sheet(1).read(),
        };
        console.log('库存:', s.name, '| 第', s.index, '个 |', s.rows, '行', s.cols, '列 | 香蕉在', summary.open.found.join(', '));
    } catch (e) {
        report('打开与修改', e);
    } finally {
        if (wb) wb.close();
    }
    try {
        let rows = xlsx.read(path, { sheet: '库存', header: true });
        let banana = rows.filter(r => r['名称'] === '香蕉')[0];
        summary.after = { rows: rows.length, banana: banana ? banana['数量'] : null };
        console.log('写回后: 共', rows.length, '个品种 | 香蕉数量', summary.after.banana);
    } catch (e) {
        report('读回', e);
    }

    /* 4. 关闭后的工作簿. */
    try {
        summary.closed = { isClosed: wb ? wb.isClosed : null, code: codeOf(() => wb.sheetNames()) };
        console.log('关闭后再调用:', summary.closed.code);
    } catch (e) {
        report('关闭后', e);
    }
}

function column(rows, index) {
    return rows.map(r => r[index]);
}

if (args.output) {
    files.write(String(args.output), JSON.stringify(summary));
}
