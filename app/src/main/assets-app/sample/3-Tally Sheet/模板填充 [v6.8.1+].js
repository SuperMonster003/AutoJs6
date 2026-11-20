/**
 * 模板填充 [v6.8.1+]
 *
 * xlsx 模块由 3-Tally Sheet 插件提供, 先在插件中心安装并启用.
 * xlsx.fill(模板, 输出, 数据, 选项) 把数据填进模板里的占位符并另存为输出文件 (模板本身不变),
 * 返回 { path, format, sheets, sizeBytes, warnings }. 模板可以是 xlsx, xlsm, xls 或 ods (csv 与 tsv 不行),
 * 输出格式按输出文件的扩展名, 可与模板不同.
 * 演示:
 * 1. 用对象层做一个 "发票" 模板: {{no}} 等标量占位符, {{#items}} ... {{/items}} 行块 (按数组每项复制一行).
 *    块下方的合计公式 SUM(D5:D5) 填充后自动扩为整段, 块内公式 B5*C5 的相对引用逐项平移.
 * 2. 单元格只有一个占位符时按值类型写入 (数字, 布尔, 日期); 与文字混排时转成文本, 其中的日期按 dateFormat 显示.
 * 3. {{image:logo}} 是图片占位符: 数据里的图片路径 (或 { path, width, height, fit }) 填进该单元格或其合并区域.
 *    这里先用 xlsx.renderImage 把两行文字画成一张小图, 当作要放进去的图片.
 * 4. 数据缺少某个路径时按 missing 处理: 'blank' (默认, 留空) 和 'keep' (保留占位符原文) 都会在 warnings 里列出
 *    (TEMPLATE_MISSING_VALUE); 'error' 则直接报 INVALID_ARGUMENT. 模板语法错误 (例如缺少 }}) 同样报 INVALID_ARGUMENT.
 * 5. xlsx.fillAsync 返回 Promise, onProgress 报告进度.
 * 可选参数 (engines.execScriptFile 的 arguments): outDir 为输出目录 (默认为 /sdcard/Documents/3-Tally Sheet/samples/fill),
 * output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let base = files.join(files.getSdcardPath(), 'Documents', '3-Tally Sheet');
let outDir = args.outDir ? String(args.outDir) : files.join(base, 'samples', 'fill');
let summary = { errors: [] };

const ITEMS = [
    { name: '钢笔', qty: 3, price: 12.5 },
    { name: '笔记本', qty: 5, price: 8 },
    { name: '墨水', qty: 2, price: 25 },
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

/* warnings 的每一条是 "代码: 详情" 形式的字符串, 这里只取代码. */
function codes(warnings) {
    return warnings.map(w => String(w).split(':')[0]);
}

/*
 * 发票模板:
 *   A1 标题 (混排), E1:F3 合并区域放图片, A2 开票日期与客户 (混排), B3 是否加急 (整格, 按布尔写入),
 *   第 4 行表头, 第 5 行是行块 (A5 开始标记, C5 结束标记, D5 是块内公式), 第 6 - 7 行是合计与税额.
 */
function makeTemplate(path) {
    let wb = xlsx.create({ sheet: '发票' });
    try {
        let s = wb.sheet('发票');
        s.setRows(1, [
            ['发票 {{no}}', '', '', '', '{{image:logo}}'],
            ['开票日期 {{when}}, 客户 {{customer.name}}'],
            ['加急', '{{urgent}}'],
            ['品名', '数量', '单价', '金额'],
            ['{{#items}}{{name}}', '{{qty}}', '{{price}}{{/items}}', { f: 'B5*C5' }],
            ['', '', '合计', { f: 'SUM(D5:D5)' }],
            ['', '', '税额 (10%)', { f: 'D6*0.1' }],
        ]);
        let bold = wb.createStyle({ font: { bold: true } });
        s.setStyle('A1', bold);
        s.setStyle('A4:D4', bold);
        s.setStyle('D5:D7', wb.createStyle({ numFmt: '0.00' }));
        s.merge('E1:F3');
        s.setColumnWidth('A', 16);
        s.setColumnWidth('E', 12);
        s.setColumnWidth('F', 12);
        wb.save(path);
    } finally {
        wb.close();
    }
}

if (!xlsx.isAvailable()) {
    summary.errors.push('PLUGIN_UNAVAILABLE');
    console.error('3-Tally Sheet 插件未安装或未启用, 请先在插件中心安装并启用.');
} else {
    files.ensureDir(outPath('.keep'));
    let template = outPath('invoice-template.xlsx');
    let logo = outPath('logo.png');
    let filled = outPath('invoice.xlsx');

    try {
        makeTemplate(template);
        xlsx.renderImage([['3-Tally'], ['Sheet']], logo, { gridLines: false, scale: 2 });
    } catch (e) {
        report('准备模板与图片', e);
    }

    /* 1 - 3. 填充并读回. */
    try {
        let res = xlsx.fill(template, filled, {
            no: 'INV-2026-001',
            when: new Date(2026, 10, 20),
            customer: { name: '星河商贸' },
            urgent: true,
            logo: { path: logo, fit: 'contain' },
            items: ITEMS,
        }, { dateFormat: 'yyyy-mm-dd' });
        let rows = xlsx.read(filled);
        summary.fill = {
            format: res.format,
            sheets: res.sheets.map(x => x.name),
            title: rows[0][0],
            line: rows[1][0],
            urgent: rows[2][1],
            items: rows.slice(4, 4 + ITEMS.length).map(r => r[0]),
            total: rows[4 + ITEMS.length][3],
            tax: rows[5 + ITEMS.length][3],
            warnings: res.warnings,
        };
        console.log('已填充:', res.path, '|', res.sizeBytes, '字节');
        console.log(summary.fill.title, '|', summary.fill.line, '| 加急:', summary.fill.urgent);
        console.log('明细:', summary.fill.items.join(', '), '| 合计', summary.fill.total, '| 税额', summary.fill.tax);
    } catch (e) {
        report('xlsx.fill', e);
    }

    /* 4. 数据缺失的路径. 这次的数据没有 customer 与 logo. */
    let partial = { no: 'INV-2026-002', when: new Date(2026, 10, 21), urgent: false, items: ITEMS.slice(0, 1) };
    try {
        let blank = xlsx.fill(template, outPath('missing-blank.xlsx'), partial);
        let keep = xlsx.fill(template, outPath('missing-keep.xlsx'), partial, { missing: 'keep' });
        summary.missing = {
            blank: codes(blank.warnings),
            keepLine: xlsx.read(outPath('missing-keep.xlsx'))[1][0],
            error: codeOf(() => xlsx.fill(template, outPath('missing-error.xlsx'), partial, { missing: 'error' })),
        };
        console.log('missing: blank 的警告', summary.missing.blank.join(', '));
        console.log('missing: keep 保留占位符:', summary.missing.keepLine);
        console.log('missing: error ->', summary.missing.error);
    } catch (e) {
        report('缺失的路径', e);
    }
    try {
        xlsx.write(outPath('bad-template.xlsx'), [['发票 {{no']]);
        summary.syntax = codeOf(() => xlsx.fill(outPath('bad-template.xlsx'), outPath('bad.xlsx'), { no: 1 }));
        console.log('模板语法错误 ->', summary.syntax);
    } catch (e) {
        report('模板语法错误', e);
    }
}

/* 5. 异步形式与进度. */
async function asyncPart(template) {
    let stages = [];
    try {
        let many = [];
        for (let i = 1; i <= 200; i++) many.push({ name: '商品 ' + i, qty: i % 5 + 1, price: 2 });
        let res = await xlsx.fillAsync(template, outPath('invoice-async.xls'), { no: 'INV-2026-003', items: many }, {
            onProgress: (p) => {
                if (stages.indexOf(p.stage) < 0) stages.push(p.stage);
            },
        });
        let rows = xlsx.read(res.path);
        summary.async = { format: res.format, rows: rows.length, total: rows[4 + many.length][3], stages: stages };
        console.log('fillAsync 输出', res.format, '|', rows.length, '行 | 合计', summary.async.total, '| 阶段', stages.join(', '));
    } catch (e) {
        report('xlsx.fillAsync', e);
    }
}

function finish() {
    if (args.output) files.write(String(args.output), JSON.stringify(summary));
}

if (xlsx.isAvailable() && files.exists(outPath('invoice-template.xlsx'))) {
    asyncPart(outPath('invoice-template.xlsx')).catch(e => report('异步演示', e)).then(finish);
} else {
    finish();
}
