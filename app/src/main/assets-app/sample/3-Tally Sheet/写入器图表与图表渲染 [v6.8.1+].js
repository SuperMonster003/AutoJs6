/**
 * 写入器图表与图表渲染 [v6.8.1+]
 *
 * xlsx 模块由 3-Tally Sheet 插件提供, 先在插件中心安装并启用.
 * - writer.addChart(spec) 在流式写入器的当前 sheet 上添加图表, spec 与 sheet.addChart 相同 (见 "图表的添加, 修改与删除"),
 *   通常在写完图表引用的行之后调用; 返回 { index, name }. 写入器不能写 ods (报 UNSUPPORTED).
 * - 表格转图片 (xlsx.renderImage, sheet.renderImage) 会把图表按查看器的样子画出来; 画不了的对象 (例如 emf 图片,
 *   插件不认识的图表类型) 画成占位框, warnings 里给出 RENDER_PLACEHOLDER.
 * 演示:
 * 1. 写入器写两个 sheet: 第一个 sheet 是每日访问量与折线图, 第二个 sheet 是各渠道占比的堆积百分比条形图与圆环图.
 * 2. 打开写出的文件列出两个 sheet 的图表.
 * 3. 把带图表的区域画成图片.
 * 4. 用对象层给 ods 文件添加雷达图, 保存后读回 (ods 经格式桥保存, 结果的 warnings 里可能有 ODS_LOSSY).
 * 可选参数 (engines.execScriptFile 的 arguments): outDir 为输出目录 (默认为 /sdcard/Documents/3-Tally Sheet/samples/chart-writer),
 * output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let base = files.join(files.getSdcardPath(), 'Documents', '3-Tally Sheet');
let outDir = args.outDir ? String(args.outDir) : files.join(base, 'samples', 'chart-writer');
let summary = { errors: [] };

const CHANNELS = [['渠道', '一季度', '二季度', '三季度'], ['搜索', 420, 380, 450], ['社交', 260, 310, 330], ['直接访问', 180, 200, 170]];
const SKILLS = [['能力', '甲', '乙'], ['速度', 8, 6], ['耐力', 6, 9], ['力量', 7, 5], ['技巧', 9, 7], ['配合', 5, 8]];

function outPath(name) {
    return files.join(outDir, name);
}

function report(label, e) {
    console.error(label + ' 失败 [' + (e.code || e.name) + ']: ' + e.message);
    summary.errors.push(label + ': ' + (e.code || e.name));
}

function brief(list) {
    return list.map(c => ({ index: c.index, type: c.type, title: c.title, series: c.series.length }));
}

if (!xlsx.isAvailable()) {
    summary.errors.push('PLUGIN_UNAVAILABLE');
    console.error('3-Tally Sheet 插件未安装或未启用, 请先在插件中心安装并启用.');
} else {
    files.ensureDir(outPath('.keep'));
    let book = outPath('traffic.xlsx');

    /* 1. 写入器写数据与图表. */
    try {
        let w = xlsx.createWriter(book, { sheet: '访问量', header: ['日期', '访问量'], columnWidths: { A: 12 } });
        for (let day = 1; day <= 30; day++) {
            w.addRow(['11 月 ' + day + ' 日', 800 + Math.round(300 * Math.sin(day / 4)) + day * 5]);
        }
        let line = w.addChart({
            type: 'line',
            title: '30 天访问量',
            categories: 'A2:A31',
            series: [{ name: 'B1', values: 'B2:B31' }],
            anchor: 'D2:L18',
            legend: false,
        });
        w.addSheet('渠道');
        w.addRows(CHANNELS);
        let bar = w.addChart({
            type: 'bar',
            title: '各渠道占比',
            categories: 'A2:A4',
            series: [{ name: 'B1', values: 'B2:B4' }, { name: 'C1', values: 'C2:C4' }, { name: 'D1', values: 'D2:D4' }],
            stacked: 'percent',
            anchor: 'F2:M16',
        });
        let doughnut = w.addChart({
            type: 'doughnut',
            title: '三季度',
            categories: 'A2:A4',
            series: [{ values: 'D2:D4' }],
            holeSize: 60,
            anchor: 'F18:M32',
        });
        let res = w.close();
        summary.writer = { line: line.index, bar: bar.index, doughnut: doughnut.index, sheets: res.sheets.map(x => x.name + ':' + x.rows) };
        console.log('写入器:', summary.writer.sheets.join(', '), '| 图表序号', line.index, bar.index, doughnut.index);
    } catch (e) {
        report('写入器图表', e);
    }

    /* 2. 列出两个 sheet 的图表. */
    try {
        let wb = xlsx.open(book);
        try {
            summary.charts = wb.sheetNames().map(name => ({ sheet: name, charts: brief(wb.sheet(name).charts()) }));
        } finally {
            wb.close();
        }
        summary.charts.forEach(x => console.log(x.sheet + ':', x.charts.map(c => c.type + ' ' + c.title).join(' | ')));
    } catch (e) {
        report('列出图表', e);
    }

    /* 3. 把带图表的区域画成图片. */
    try {
        let res = xlsx.renderImage(book, outPath('channels.png'), { sheet: '渠道', range: 'A1:N33' });
        summary.render = { width: res.width, height: res.height, warnings: res.warnings };
        console.log('渲染:', res.path, '|', res.width + 'x' + res.height, '| 警告', res.warnings.length);
    } catch (e) {
        report('渲染图表', e);
    }

    /* 4. ods 上的图表. */
    try {
        let ods = outPath('skills.ods');
        xlsx.write(ods, SKILLS, { sheet: '能力' });
        let wb = xlsx.open(ods);
        try {
            wb.sheet('能力').addChart({
                type: 'radar',
                title: '能力对比',
                categories: 'A2:A6',
                series: [{ name: 'B1', values: 'B2:B6' }, { name: 'C1', values: 'C2:C6' }],
                anchor: 'E2:L18',
            });
            let saved = wb.save();
            summary.odsWarnings = saved.warnings.map(x => String(x).split(':')[0]);
        } finally {
            wb.close();
        }
        let back = xlsx.open(ods);
        try {
            summary.ods = brief(back.sheet('能力').charts());
        } finally {
            back.close();
        }
        console.log('ods 读回的图表:', summary.ods.map(c => c.type + ' ' + c.title).join(' | '));
    } catch (e) {
        report('ods 图表', e);
    }
}

if (args.output) {
    files.write(String(args.output), JSON.stringify(summary));
}
