/**
 * 图表的添加, 修改与删除 [v6.8.1+]
 *
 * xlsx 模块由 3-Tally Sheet 插件提供, 先在插件中心安装并启用.
 * 已打开工作簿 (xlsx, xlsm 或 ods) 的 sheet 对象上:
 * - sheet.addChart(spec) 添加图表, 返回 { index, name } (index 从 1 开始).
 *   spec: type ('column' | 'bar' | 'line' | 'pie' | 'doughnut' | 'area' | 'scatter' | 'radar' | 'bubble'), title,
 *   categories (分类所在区域; scatter 与 bubble 改用系列的 x), series ([{ name, values, color, x, size }], name 可以是单元格引用或文字),
 *   anchor ('F2:M18' 或 { from, width, height }), stacked (false | true | 'percent'), legend ('right' | 'top' | 'bottom' | 'left' | false),
 *   dataLabels, axes ({ x: { title }, y: { title, min, max } }), smooth, holeSize, varyColors.
 * - sheet.charts() 列出图表: [{ index, name, type, title, anchor, series, supported }];
 *   插件不认识的图表类型 (例如股价图) 也列出, type 为 'other', supported 为 false, 保存时原样保留.
 * - sheet.updateChart(index, spec) 用 spec 里给出的键覆盖原值; sheet.removeChart(index) 删除.
 * - csv 没有图表, 调用这些方法报 UNSUPPORTED.
 * 演示:
 * 1. 添加柱形图 (两个系列, 坐标轴标题), 平滑折线图, 带数据标签的饼图, 散点图.
 * 2. 列出图表, 把柱形图改成堆积并换标题, 删除饼图, 保存后重新打开核对.
 * 3. csv 文件上调用 addChart.
 * 可选参数 (engines.execScriptFile 的 arguments): outDir 为输出目录 (默认为 /sdcard/Documents/3-Tally Sheet/samples/chart),
 * output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let base = files.join(files.getSdcardPath(), 'Documents', '3-Tally Sheet');
let outDir = args.outDir ? String(args.outDir) : files.join(base, 'samples', 'chart');
let summary = { errors: [] };

const HEAD = ['月份', '销售额', '目标', '广告费'];
const ROWS = [
    ['1 月', 120, 100, 18], ['2 月', 135, 110, 22], ['3 月', 98, 120, 15],
    ['4 月', 160, 130, 30], ['5 月', 172, 140, 28], ['6 月', 150, 150, 25],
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

/* 图表清单的概要: 序号, 类型, 标题与系列数. */
function brief(list) {
    return list.map(c => ({ index: c.index, type: c.type, title: c.title, series: c.series.length, supported: c.supported }));
}

function print(label, list) {
    console.log(label + ':', list.map(c => c.index + '.' + c.type + (c.title ? ' ' + c.title : '')).join(' | '));
}

if (!xlsx.isAvailable()) {
    summary.errors.push('PLUGIN_UNAVAILABLE');
    console.error('3-Tally Sheet 插件未安装或未启用, 请先在插件中心安装并启用.');
} else {
    files.ensureDir(outPath('.keep'));
    let book = outPath('sales-charts.xlsx');

    /* 1 - 2. 添加, 列出, 修改与删除. */
    try {
        xlsx.write(book, ROWS, { sheet: '销售', header: HEAD });
        let wb = xlsx.open(book);
        try {
            let s = wb.sheet('销售');
            let column = s.addChart({
                type: 'column',
                title: '销售额与目标',
                categories: 'A2:A7',
                series: [{ name: 'B1', values: 'B2:B7', color: '#4472C4' }, { name: 'C1', values: 'C2:C7', color: '#ED7D31' }],
                anchor: 'F2:M18',
                legend: 'bottom',
                axes: { x: { title: '月份' }, y: { title: '万元', min: 0 } },
            });
            s.addChart({
                type: 'line',
                title: '广告费',
                categories: 'A2:A7',
                series: [{ name: '广告费', values: 'D2:D7' }],
                anchor: { from: 'F20', width: 480, height: 280 },
                smooth: true,
            });
            let pie = s.addChart({
                type: 'pie',
                title: '各月销售额占比',
                categories: 'A2:A7',
                series: [{ values: 'B2:B7' }],
                anchor: 'O2:U18',
                dataLabels: true,
                varyColors: true,
            });
            s.addChart({
                type: 'scatter',
                title: '广告费与销售额',
                series: [{ name: '月度', x: 'D2:D7', values: 'B2:B7' }],
                anchor: 'O20:U36',
                legend: false,
            });
            summary.added = { column: column, pie: pie, list: brief(s.charts()) };
            console.log('添加的柱形图:', JSON.stringify(column));
            print('添加后', s.charts());

            s.updateChart(column.index, { title: '销售额与目标 (堆积)', stacked: true });
            s.removeChart(pie.index);
            print('修改并删除饼图后', s.charts());
            wb.save();
        } finally {
            wb.close();
        }

        let again = xlsx.open(book);
        try {
            let list = again.sheet('销售').charts();
            summary.saved = brief(list);
            summary.firstSeries = list[0].series.map(x => ({ name: x.name, values: x.values }));
            summary.anchor = list[0].anchor;
            print('重新打开后', list);
            console.log('柱形图的系列:', JSON.stringify(summary.firstSeries), '| 位置', summary.anchor);
        } finally {
            again.close();
        }
    } catch (e) {
        report('图表', e);
    }

    /* 3. csv 没有图表. */
    try {
        let csv = outPath('sales.csv');
        xlsx.write(csv, [HEAD].concat(ROWS));
        let wb = xlsx.open(csv);
        try {
            summary.csv = codeOf(() => wb.sheet(1).addChart({ type: 'column', categories: 'A2:A7', series: [{ values: 'B2:B7' }] }));
        } finally {
            wb.close();
        }
        console.log('csv 上添加图表 ->', summary.csv);
    } catch (e) {
        report('csv', e);
    }
}

if (args.output) {
    files.write(String(args.output), JSON.stringify(summary));
}
