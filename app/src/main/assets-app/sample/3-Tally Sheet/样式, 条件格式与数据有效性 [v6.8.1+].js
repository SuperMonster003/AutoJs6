/**
 * 样式, 条件格式与数据有效性 [v6.8.1+]
 *
 * xlsx 模块由 3-Tally Sheet 插件提供, 先在插件中心安装并启用.
 * 样式写成对象: font ({ name, size, bold, italic, underline, strike, color }), fill (背景色, 例如 '#DDEBF7'),
 * border ('thin', 'medium' 等), align / valign (对齐), wrap (自动换行), numFmt (数字格式, 例如 '0.00'), indent, rotation.
 * 演示:
 * 1. xlsx.write 的版式选项: styles ({ header, body, columns }, header 样式需要 header 选项或 header: true 指明表头行),
 *    columnWidths ('auto' 或 { A: 18 }), rowHeights, merges, freeze ({ rows, cols }), autoFilter.
 * 2. 对象层: wb.createStyle 登记样式并返回编号, sheet.setStyle 应用到区域; set 的值写成 { v, style } 时同时设定样式;
 *    setColumnWidth, setRowHeight, merge / unmerge, freeze, autoFilter, setHyperlink, setComment.
 * 3. 条件格式: sheet.addConditionalFormat(区域, 规则), 规则类型有 cellIs, expression, top10, duplicateValues,
 *    colorScale, dataBar 与 iconSet; 数据有效性: sheet.addValidation(区域, 规则), 类型有 list, whole, decimal, custom 等.
 *    conditionalFormats() / validations() 列出已有规则, clearRules(区域) 删除区域内的规则.
 *    xls 只支持 cellIs 与 expression 两类条件格式.
 * 可选参数 (engines.execScriptFile 的 arguments): outDir 为输出目录 (默认为 /sdcard/Documents/3-Tally Sheet/samples/styles),
 * output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let base = files.join(files.getSdcardPath(), 'Documents', '3-Tally Sheet');
let outDir = args.outDir ? String(args.outDir) : files.join(base, 'samples', 'styles');
let summary = { errors: [] };

const HEAD = ['名称', '数量', '单价', '在售'];
const ROWS = [['苹果', 3, 1.5, true], ['香蕉', 12, 0.25, false], ['樱桃', 7, 4, true], ['苹果', 5, 2, false]];

function outPath(name) {
    return files.join(outDir, name);
}

function report(label, e) {
    console.error(label + ' 失败 [' + (e.code || e.name) + ']: ' + e.message);
    summary.errors.push(label + ': ' + (e.code || e.name));
}

/* 单元格的样式: cells: true 时单元格详情带 style (样式编号, 0 为默认样式) 与 text (按数字格式显示的文本). */
function styleOf(sheet, ref) {
    let detail = sheet.cell(ref, { cells: true });
    return { style: detail.style, text: detail.text };
}

if (!xlsx.isAvailable()) {
    summary.errors.push('PLUGIN_UNAVAILABLE');
    console.error('3-Tally Sheet 插件未安装或未启用, 请先在插件中心安装并启用.');
} else {
    files.ensureDir(outPath('.keep'));
    let report1 = outPath('report.xlsx');

    /* 1. 写入时设定版式. */
    try {
        let res = xlsx.write(report1, ROWS, {
            header: HEAD,
            styles: {
                header: { font: { bold: true, color: '#FFFFFF' }, fill: '#4472C4', align: 'center' },
                body: { border: 'thin' },
                columns: { C: { numFmt: '0.00' } },
            },
            columnWidths: 'auto',
            rowHeights: { 1: 24 },
            merges: ['F1:G1'],
            freeze: { rows: 1 },
            autoFilter: 'A1:D5',
        });
        let wb = xlsx.open(report1);
        try {
            let s = wb.sheet(1);
            summary.write = { warnings: res.warnings, header: styleOf(s, 'A1'), price: styleOf(s, 'C2'), merges: s.merges() };
        } finally {
            wb.close();
        }
        console.log('表头样式:', JSON.stringify(summary.write.header));
        console.log('单价列样式:', JSON.stringify(summary.write.price), '| 合并区域:', summary.write.merges.join(', '));
    } catch (e) {
        report('写入版式', e);
    }

    /* 2 - 3. 对象层的样式, 链接, 批注, 条件格式与数据有效性. */
    try {
        let wb = xlsx.open(report1);
        try {
            let s = wb.sheet(1);
            let total = wb.createStyle({ font: { bold: true }, fill: '#FFF2CC', border: 'medium', numFmt: '0.00' });
            s.set('A7', '合计');
            s.set('B7', { v: 27, style: { font: { bold: true, color: '#C00000' } } });
            s.setStyle('A7:D7', total);
            s.setColumnWidth('A', 14);
            s.setRowHeight(7, 22);
            s.merge('C7:D7');
            s.setHyperlink('A9', 'https://supermonster003.github.io/AutoJs6-Documentation/#/xlsx', { label: 'xlsx 文档' });
            s.setComment('B3', '本周到货', { author: '样例' });

            s.addConditionalFormat('B2:B5', { type: 'cellIs', operator: 'gt', value: 6, style: { font: { color: '#C00000', bold: true } } });
            s.addConditionalFormat('A2:A5', { type: 'expression', formula: '$D2=FALSE', style: { font: { italic: true } } });
            s.addConditionalFormat('A2:A5', { type: 'duplicateValues', style: { fill: '#FFC7CE' } });
            s.addConditionalFormat('C2:C5', { type: 'top10', rank: 1, style: { fill: '#C6EFCE' } });
            s.addConditionalFormat('B2:B5', { type: 'dataBar', color: '#638EC6' });
            s.addConditionalFormat('C2:C5', { type: 'colorScale', colors: ['#F8696B', '#FFEB84', '#63BE7B'] });
            s.addValidation('A2:A20', { type: 'list', values: ['苹果', '香蕉', '樱桃'], showDropdown: true });
            s.addValidation('B2:B20', { type: 'whole', operator: 'between', min: 0, max: 999, error: { title: '数量', text: '请输入 0 - 999 的整数', style: 'stop' } });
            s.addValidation('C2:C20', { type: 'decimal', operator: 'ge', min: 0, prompt: { title: '单价', text: '不小于 0' } });
            s.addValidation('E2:E20', { type: 'custom', formula: 'LEN(E2)<20' });
            let removed = s.clearRules('E2:E20');
            wb.save(outPath('report-rules.xlsx'));
            summary.rules = {
                formats: s.conditionalFormats().map(r => r.rule.type),
                validations: s.validations().length,
                removed: removed,
                total: styleOf(s, 'A7'),
                merges: s.merges(),
            };
            console.log('条件格式:', summary.rules.formats.join(', '), '| 数据有效性', summary.rules.validations, '条 | 删除', removed, '条');
            console.log('合计行样式:', JSON.stringify(summary.rules.total));
        } finally {
            wb.close();
        }
    } catch (e) {
        report('样式与规则', e);
    }

    /* xls 只支持 cellIs 与 expression 两类条件格式. */
    try {
        let xls = outPath('report.xls');
        xlsx.write(xls, [HEAD].concat(ROWS));
        let wb = xlsx.open(xls);
        try {
            let s = wb.sheet(1);
            s.addConditionalFormat('B2:B5', { type: 'cellIs', operator: 'gt', value: 6, style: { font: { bold: true } } });
            let code = 'OK';
            try {
                s.addConditionalFormat('C2:C5', { type: 'dataBar', color: '#638EC6' });
            } catch (e) {
                if (!(e instanceof xlsx.XlsxError)) throw e;
                code = e.code;
            }
            wb.save();
            summary.xls = { formats: s.conditionalFormats().length, dataBar: code };
            console.log('xls 上的 dataBar:', code);
        } finally {
            wb.close();
        }
    } catch (e) {
        report('xls 条件格式', e);
    }
}

if (args.output) {
    files.write(String(args.output), JSON.stringify(summary));
}
