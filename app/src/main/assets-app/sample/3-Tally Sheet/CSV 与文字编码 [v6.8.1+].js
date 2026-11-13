/**
 * CSV 与文字编码 [v6.8.1+]
 *
 * xlsx 模块由 3-Tally Sheet 插件提供, 先在插件中心安装并启用.
 * 扩展名为 .csv 时写 csv, 为 .tsv 时写 tsv (制表符分隔); 读取时按内容判断分隔符与编码.
 * 演示:
 * 1. 写 csv: encoding 指定编码 (例如 'UTF-8', 'GB18030', 'GBK'), bom 为 true 时写入 BOM (Excel 靠它识别 UTF-8),
 *    delimiter 指定分隔符. 脚本写 csv 默认用 UTF-8 并写 BOM.
 * 2. xlsx.sniff 推测编码, 分隔符与是否有 BOM (返回 { encoding, confidence, delimiter, hasBom, ... });
 *    读取时 encoding 可以直接指定; 推测不出结论时按插件设置页的 "读取默认编码" (出厂为 GB18030).
 * 3. 读取 csv 时数字默认转为数值 (parseNumbers 为 false 时保留文本), TRUE / FALSE 默认保留文本 (parseBooleans 为 true 时转为布尔).
 * 4. xlsx.convert 在 csv 与 xlsx / xls 之间转换, xlsx.toCsv 把一个 sheet 导出为 csv 并指定编码.
 * 可选参数 (engines.execScriptFile 的 arguments): outDir 为输出目录 (默认为 /sdcard/Documents/3-Tally Sheet/samples/csv),
 * output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let base = files.join(files.getSdcardPath(), 'Documents', '3-Tally Sheet');
let outDir = args.outDir ? String(args.outDir) : files.join(base, 'samples', 'csv');
let summary = { errors: [] };

const ROWS = [['名称', '数量', '在售'], ['苹果', 3, true], ['香蕉', 12, false], ['樱桃 (大)', 7, true]];

function outPath(name) {
    return files.join(outDir, name);
}

function report(label, e) {
    console.error(label + ' 失败 [' + (e.code || e.name) + ']: ' + e.message);
    summary.errors.push(label + ': ' + (e.code || e.name));
}

function size(path) {
    return files.exists(path) ? new java.io.File(path).length() : -1;
}

if (!xlsx.isAvailable()) {
    summary.errors.push('PLUGIN_UNAVAILABLE');
    console.error('3-Tally Sheet 插件未安装或未启用, 请先在插件中心安装并启用.');
} else {
    files.ensureDir(outPath('.keep'));
    let utf8 = outPath('fruits-utf8.csv');
    let gb = outPath('fruits-gb18030.csv');

    /* 1 - 2. 不同编码写入, 推测并读回. */
    try {
        xlsx.write(utf8, ROWS, { encoding: 'UTF-8', bom: true });
        xlsx.write(gb, ROWS, { encoding: 'GB18030' });
        xlsx.write(outPath('fruits.tsv'), ROWS);
        xlsx.write(outPath('fruits-semicolon.csv'), ROWS, { delimiter: ';' });
        let a = xlsx.sniff(utf8), b = xlsx.sniff(gb), c = xlsx.sniff(outPath('fruits-semicolon.csv'));
        summary.sniff = {
            utf8: { encoding: a.encoding, hasBom: a.hasBom, bytes: size(utf8) },
            gb18030: { encoding: b.encoding, confidence: b.confidence, bytes: size(gb) },
            semicolon: c.delimiter,
            tsv: xlsx.info(outPath('fruits.tsv')).format,
        };
        summary.read = {
            utf8: xlsx.read(utf8)[3][0],
            gb18030: xlsx.read(gb, { encoding: 'GB18030' })[3][0],
            semicolon: xlsx.read(outPath('fruits-semicolon.csv'))[1],
        };
        console.log('UTF-8:', a.encoding, '| BOM', a.hasBom, '|', summary.sniff.utf8.bytes, '字节');
        console.log('GB18030:', b.encoding, '| 可信度', b.confidence, '|', summary.sniff.gb18030.bytes, '字节');
        console.log('分号分隔:', JSON.stringify(c.delimiter), '| tsv 格式:', summary.sniff.tsv);
        console.log('读回:', summary.read.utf8, '/', summary.read.gb18030, '/', JSON.stringify(summary.read.semicolon));
    } catch (e) {
        report('编码', e);
    }

    /* 3. 数字与布尔的解析. */
    try {
        summary.parse = {
            byDefault: xlsx.read(utf8)[1],
            noNumbers: xlsx.read(utf8, { parseNumbers: false })[1],
            booleans: xlsx.read(utf8, { parseBooleans: true })[1],
        };
        console.log('默认:', JSON.stringify(summary.parse.byDefault), '| parseNumbers: false:', JSON.stringify(summary.parse.noNumbers),
            '| parseBooleans: true:', JSON.stringify(summary.parse.booleans));
    } catch (e) {
        report('解析选项', e);
    }

    /* 4. 格式转换. */
    try {
        let book = outPath('fruits.xlsx');
        let res = xlsx.convert(gb, book, { sourceEncoding: 'GB18030' });
        let gbk = outPath('fruits-gbk.csv');
        xlsx.toCsv(book, gbk, { encoding: 'GBK', bom: false });
        summary.convert = {
            format: res.format,
            first: xlsx.read(book)[1],
            gbk: xlsx.read(gbk, { encoding: 'GBK' })[2][0],
        };
        console.log('csv -> xlsx:', res.format, JSON.stringify(summary.convert.first), '| xlsx -> csv (GBK):', summary.convert.gbk);
    } catch (e) {
        report('格式转换', e);
    }
}

if (args.output) {
    files.write(String(args.output), JSON.stringify(summary));
}
