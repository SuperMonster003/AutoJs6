/**
 * 嵌套模板, 交叉表与每项一个 sheet [v6.8.1+]
 *
 * xlsx 模块由 3-Tally Sheet 插件提供, 先在插件中心安装并启用.
 * 模板语法 (写在单元格文字里):
 * - {{#path}} ... {{/path}} 行块, 可以嵌套 (至多 4 层); 块里的路径先在当前项里找, 再逐层向外找.
 * - {{>path}} ... {{/path}} 列块, 两个标记在同一行, 按数组每项横向复制列; 放在行块里组成交叉表.
 * - {{?path}} ... {{/path}} 条件块: 两个标记在不同单元格时, 值为假 (false, null, 0, 空串, 空数组, 缺失) 就删除这几行;
 *   两个标记在同一单元格里时只删这段文字. {{^path}} 是反向.
 * - sheet 名写成 {{#path}}名称模板 时按数组每项复制一个 sheet, 表内以该项为作用域.
 * - 循环变量 {{$index}} (0 起), {{$number}} (1 起), {{$first}}, {{$last}}, {{.}} (当前项本身).
 * 演示:
 * 1. 订单含明细: 两层行块, 每张订单有可选的备注行 (行条件) 和小计, 最后用 SUMIF 汇总.
 * 2. 月度交叉表: 表头是列块 (月份), 每行是行块 (产品) 里的列块 (各月销量), 行合计与列合计随展开扩区.
 * 3. 每人一张工资条: 模板 sheet 名为 {{#staff}}工资条 {{name}}, 单元格里的条件片段显示 "已发放" 或 "待发放".
 * 4. 跨格式输出: 同一个模板输出为带密码的 ods (outputPassword), 再用密码读回.
 * 可选参数 (engines.execScriptFile 的 arguments): outDir 为输出目录 (默认为 /sdcard/Documents/3-Tally Sheet/samples/fill-report),
 * output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let base = files.join(files.getSdcardPath(), 'Documents', '3-Tally Sheet');
let outDir = args.outDir ? String(args.outDir) : files.join(base, 'samples', 'fill-report');
let summary = { errors: [] };

const ORDERS = [
    { id: 'A-01', note: '礼品包装', lines: [{ sku: '钢笔', qty: 2 }, { sku: '墨水', qty: 3 }] },
    { id: 'A-02', lines: [{ sku: '笔记本', qty: 5 }] },
];
const MONTHS = ['1 月', '2 月', '3 月'];
const PRODUCTS = [
    { name: '钢笔', sales: [12, 15, 9] },
    { name: '笔记本', sales: [30, 28, 35] },
    { name: '墨水', sales: [7, 6, 11] },
];
const STAFF = [
    { name: '张三', paid: true, items: [{ label: '基本工资', amount: 8000 }, { label: '绩效', amount: 1200 }] },
    { name: '李四', paid: false, items: [{ label: '基本工资', amount: 9500 }] },
];

function outPath(name) {
    return files.join(outDir, name);
}

function report(label, e) {
    console.error(label + ' 失败 [' + (e.code || e.name) + ']: ' + e.message);
    summary.errors.push(label + ': ' + (e.code || e.name));
}

/* 新建一个只有一个 sheet 的模板, build(sheet) 写入内容. */
function template(path, sheetName, build) {
    let wb = xlsx.create({ sheet: sheetName });
    try {
        build(wb.sheet(1));
        wb.save(path);
    } finally {
        wb.close();
    }
}

/* 第一列的文字 (跳过空行). */
function firstColumn(rows) {
    return rows.map(r => r[0]).filter(v => v !== undefined && v !== null && v !== '');
}

if (!xlsx.isAvailable()) {
    summary.errors.push('PLUGIN_UNAVAILABLE');
    console.error('3-Tally Sheet 插件未安装或未启用, 请先在插件中心安装并启用.');
} else {
    files.ensureDir(outPath('.keep'));

    /* 1. 订单含明细: 第 3 - 6 行是外层块 (订单), 第 5 行是内层块 (明细), 第 4 行是备注的行条件. */
    try {
        let tpl = outPath('orders-template.xlsx');
        template(tpl, '订单', (s) => {
            s.setRows(1, [
                ['订单汇总'],
                [],
                ['{{#orders}}订单 {{id}}'],
                ['{{?note}}备注: {{note}}', '{{/note}}'],
                ['{{#lines}}{{sku}}', '{{qty}}{{/lines}}'],
                ['小计', { f: 'SUM(B5:B5)' }, '{{/orders}}'],
                ['总计', { f: 'SUMIF(A3:A6,"小计",B3:B6)' }],
            ]);
        });
        let res = xlsx.fill(tpl, outPath('orders.xlsx'), { orders: ORDERS });
        let rows = xlsx.read(res.path);
        summary.orders = { labels: firstColumn(rows), total: rows[rows.length - 1][1] };
        console.log('订单:', summary.orders.labels.join(' / '));
        console.log('总计:', summary.orders.total);
    } catch (e) {
        report('订单含明细', e);
    }

    /* 2. 月度交叉表: B1 是表头的列块, B2 是行块里的列块; C 列与第 3 行是合计. */
    try {
        let tpl = outPath('cross-template.xlsx');
        template(tpl, '销量', (s) => {
            s.setRows(1, [
                ['产品', '{{>months}}{{.}}{{/months}}', '合计'],
                ['{{#products}}{{name}}', '{{>sales}}{{.}}{{/sales}}{{/products}}', { f: 'SUM(B2:B2)' }],
                ['合计', { f: 'SUM(B2:B2)' }, { f: 'SUM(C2:C2)' }],
            ]);
        });
        let res = xlsx.fill(tpl, outPath('cross.xlsx'), { months: MONTHS, products: PRODUCTS });
        let rows = xlsx.read(res.path);
        summary.cross = { header: rows[0], rows: rows.length, cols: rows[0].length, grand: rows[rows.length - 1][MONTHS.length + 1] };
        console.log('交叉表表头:', summary.cross.header.join(' | '));
        rows.slice(1).forEach(r => console.log('  ', r.join(' | ')));
    } catch (e) {
        report('月度交叉表', e);
    }

    /* 3. 每人一张工资条. */
    let payslip = outPath('payslip-template.xlsx');
    try {
        template(payslip, '{{#staff}}工资条 {{name}}', (s) => {
            s.setRows(1, [
                ['姓名', '{{name}}'],
                ['状态', '{{?paid}}已发放{{/paid}}{{^paid}}待发放{{/paid}}'],
                ['{{#items}}{{label}}', '{{amount}}{{/items}}'],
                ['实发', { f: 'SUM(B3:B3)' }],
            ]);
        });
        let res = xlsx.fill(payslip, outPath('payslips.xlsx'), { staff: STAFF });
        summary.payslips = res.sheets.map(x => {
            let rows = xlsx.read(res.path, { sheet: x.name });
            return { sheet: x.name, status: rows[1][1], net: rows[rows.length - 1][1] };
        });
        summary.payslips.forEach(p => console.log(p.sheet, '|', p.status, '| 实发', p.net));
    } catch (e) {
        report('每人一张工资条', e);
    }

    /* 4. 跨格式输出: 输出为带密码的 ods. */
    try {
        let res = xlsx.fill(payslip, outPath('payslips.ods'), { staff: STAFF }, { outputPassword: 'tally-2026' });
        let names = xlsx.sheetNames(res.path, { password: 'tally-2026' });
        summary.ods = { format: res.format, sheets: names, warnings: res.warnings.map(w => String(w).split(':')[0]) };
        console.log('输出 ods:', res.format, '| sheet:', names.join(', '));
    } catch (e) {
        report('输出为 ods', e);
    }
}

if (args.output) {
    files.write(String(args.output), JSON.stringify(summary));
}
