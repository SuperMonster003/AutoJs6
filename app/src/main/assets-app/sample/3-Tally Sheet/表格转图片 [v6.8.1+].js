/**
 * 表格转图片 [v6.8.1+]
 *
 * xlsx 模块由 3-Tally Sheet 插件提供, 先在插件中心安装并启用.
 * 把表格画成图片, 样式, 合并单元格, 图片和图表都按查看器的样子画出:
 * - xlsx.renderImage(文件路径, 输出, 选项): 画工作簿 (或 csv / tsv / ods) 的一个 sheet;
 *   选项 sheet, range (不给时从 A1 画到最后一个有内容的单元格), password.
 * - xlsx.renderImage(行数组, 输出, 选项): 画脚本里的数据; 选项 title, columns, header 的含义与 xlsx.view 相同
 *   (columns 里的 width 为列宽, 单位 dp).
 * - sheet.renderImage(输出, 选项): 画已打开工作簿的当前状态, 包括还没保存的修改.
 * - 通用选项: scale (0.25 - 4, 默认 1), headers (是否画行号列标), gridLines (默认 true), background ('#RRGGBB'),
 *   format ('png' | 'jpg' | 'webp', 默认按输出扩展名), quality (jpg 与 webp 的质量, 0 - 100).
 * - 结果为 { path, format, range, width, height, sizeBytes, warnings }.
 * - 不给输出路径时返回 Image 对象 (只能是单页 png), 可以交给 images 模块处理, 用完调用 recycle().
 * 演示:
 * 1. 画文件的指定区域, 带行号列标, 放大 2 倍.
 * 2. 画行数组 (带标题与列定义), 输出 jpg.
 * 3. 打开工作簿改一个单元格后, 不保存直接画出修改后的样子 (webp).
 * 4. 不给输出路径, 得到 Image 对象.
 * 可选参数 (engines.execScriptFile 的 arguments): outDir 为输出目录 (默认为 /sdcard/Documents/3-Tally Sheet/samples/render),
 * output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let base = files.join(files.getSdcardPath(), 'Documents', '3-Tally Sheet');
let outDir = args.outDir ? String(args.outDir) : files.join(base, 'samples', 'render');
let summary = { errors: [] };

const HEAD = ['月份', '收入', '支出', '结余'];
const MONTHS = [['1 月', 5200, 3100], ['2 月', 4800, 3600], ['3 月', 6100, 2900], ['4 月', 5900, 4200]];

function outPath(name) {
    return files.join(outDir, name);
}

function report(label, e) {
    console.error(label + ' 失败 [' + (e.code || e.name) + ']: ' + e.message);
    summary.errors.push(label + ': ' + (e.code || e.name));
}

/* 结果里与图片有关的字段. */
function brief(res) {
    return { format: res.format, range: res.range, width: res.width, height: res.height, sizeBytes: res.sizeBytes };
}

if (!xlsx.isAvailable()) {
    summary.errors.push('PLUGIN_UNAVAILABLE');
    console.error('3-Tally Sheet 插件未安装或未启用, 请先在插件中心安装并启用.');
} else {
    files.ensureDir(outPath('.keep'));
    let book = outPath('budget.xlsx');

    /* 准备一个带表头样式, 合计公式与合并单元格的工作簿. */
    try {
        let rows = MONTHS.map((m, i) => [m[0], m[1], m[2], { f: 'B' + (i + 2) + '-C' + (i + 2) }]);
        rows.push(['合计', { f: 'SUM(B2:B5)' }, { f: 'SUM(C2:C5)' }, { f: 'SUM(D2:D5)' }]);
        rows.push(['2026 年第一季度, 数据仅供演示']);
        xlsx.write(book, rows, {
            sheet: '收支',
            header: HEAD,
            styles: { header: { font: { bold: true }, fill: '#DDEBF7', align: 'center' }, body: { border: 'thin' } },
            columnWidths: { A: 10, B: 12, C: 12, D: 12 },
            merges: ['A7:D7'],
        });
    } catch (e) {
        report('准备工作簿', e);
    }

    /* 1. 画文件的指定区域. */
    try {
        let res = xlsx.renderImage(book, outPath('budget.png'), { range: 'A1:D6', scale: 2, headers: true });
        summary.file = brief(res);
        console.log('文件 ->', res.path, '|', res.range, '|', res.width + 'x' + res.height, '|', res.sizeBytes, '字节');
        let whole = xlsx.renderImage(book, outPath('budget-used.png'));
        summary.used = brief(whole);
        console.log('不给 range 时画到最后一个有内容的单元格:', whole.range);
    } catch (e) {
        report('画文件', e);
    }

    /* 2. 画行数组. */
    try {
        let orders = [
            { id: 1, customer: '张三', amount: 128.5 },
            { id: 2, customer: '李四', amount: 64 },
            { id: 3, customer: '王五', amount: 302.25 },
        ];
        let res = xlsx.renderImage(orders, outPath('orders.jpg'), {
            title: '今日订单',
            columns: [
                { key: 'id', title: '编号', width: 60 },
                { key: 'customer', title: '客户', width: 100 },
                { key: 'amount', title: '金额', width: 100, align: 'right' },
            ],
            quality: 85,
        });
        summary.rows = brief(res);
        console.log('行数组 ->', res.path, '|', res.format, '|', res.width + 'x' + res.height);
    } catch (e) {
        report('画行数组', e);
    }

    /* 3. 画工作簿的当前状态 (未保存的修改也画出来). */
    try {
        let wb = xlsx.open(book);
        try {
            let s = wb.sheet('收支');
            s.set('B5', 9900);
            let res = s.renderImage(outPath('budget-edited.webp'), { range: 'A1:D6', gridLines: false, background: '#FFFDF5' });
            summary.workbook = brief(res);
            summary.workbook.unsaved = xlsx.read(book, { range: 'B5:B5' })[0][0];
            console.log('工作簿 ->', res.path, '|', res.format, '| 文件里的 B5 仍是', summary.workbook.unsaved);
        } finally {
            wb.close();
        }
    } catch (e) {
        report('画工作簿', e);
    }

    /* 4. 不给输出路径, 得到 Image 对象. */
    try {
        let img = xlsx.renderImage([HEAD].concat(MONTHS), { scale: 1.5 });
        try {
            summary.image = { width: img.getWidth(), height: img.getHeight() };
            images.save(img, outPath('image.png'));
            console.log('Image 对象:', summary.image.width + 'x' + summary.image.height);
        } finally {
            img.recycle();
        }
    } catch (e) {
        report('Image 对象', e);
    }
}

if (args.output) {
    files.write(String(args.output), JSON.stringify(summary));
}
