/**
 * ODS 文件读写 [v6.8.1+]
 *
 * xlsx 模块由 3-Tally Sheet 插件提供, 先在插件中心安装并启用.
 * ods (LibreOffice / WPS 等使用的 OpenDocument 表格) 与 xlsx 用同一套方法: 路径以 .ods 结尾即可 (或 format: 'ods').
 * - 读写经格式桥转换, 值, 公式, 合并单元格, 冻结窗格, 常用样式, 图表等都会保留;
 *   桥接不了的内容 (例如数据有效性, 超链接, 批注的格式) 在读写时丢弃, 结果的 warnings 里给出 "ODS_LOSSY: 按种类计数".
 * - 加密: 写入时给出 password 即写出加密的 ods, 读取时同样用 password (LibreOffice 写出的三种加密方式都能读).
 * - 大文件: 超过整载上限时自动改为流式读取, 也可以用 xlsx.open(path, { mode: 'stream' }) 只读流式打开.
 * - 唯一的例外是 xlsx.createWriter: 不能流式写出 ods (报 UNSUPPORTED), 大表先写 xlsx 再 xlsx.convert.
 * 演示:
 * 1. 写入与读回, sheetNames, info.
 * 2. 对象层打开 ods, 修改后保存.
 * 3. 把带批注, 链接与数据有效性的 xlsx 转成 ods, 查看 ODS_LOSSY.
 * 4. 加密的 ods: 不给密码报 PASSWORD_REQUIRED, 用密码读回.
 * 5. 流式读取与 createWriter.
 * 可选参数 (engines.execScriptFile 的 arguments): outDir 为输出目录 (默认为 /sdcard/Documents/3-Tally Sheet/samples/ods),
 * output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let base = files.join(files.getSdcardPath(), 'Documents', '3-Tally Sheet');
let outDir = args.outDir ? String(args.outDir) : files.join(base, 'samples', 'ods');
let summary = { errors: [] };

const HEAD = ['编号', '品名', '单价', '上架日期'];
const ROWS = [
    [1, '钢笔', 12.5, new Date(2026, 0, 8)],
    [2, '笔记本', 8, new Date(2026, 1, 14)],
    [3, '墨水', 25, new Date(2026, 2, 20)],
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

if (!xlsx.isAvailable()) {
    summary.errors.push('PLUGIN_UNAVAILABLE');
    console.error('3-Tally Sheet 插件未安装或未启用, 请先在插件中心安装并启用.');
} else {
    files.ensureDir(outPath('.keep'));
    let ods = outPath('goods.ods');

    /* 1. 写入与读回. */
    try {
        let res = xlsx.writeAll(ods, {
            '商品': [HEAD].concat(ROWS),
            '汇总': [['品种数', 3], ['均价', { f: 'AVERAGE(商品!C2:C4)' }]],
        });
        let back = xlsx.read(ods, { sheet: '商品', header: true });
        summary.write = {
            format: res.format,
            names: xlsx.sheetNames(ods),
            first: back[0]['品名'],
            date: back[0]['上架日期'] instanceof Date,
            average: xlsx.read(ods, { sheet: '汇总' })[1][1],
            info: xlsx.info(ods).sheets.map(x => x.name + ':' + x.rows),
        };
        console.log('写入', res.format, '| sheet:', summary.write.names.join(', '), '| 均价', summary.write.average);
    } catch (e) {
        report('写入与读回', e);
    }

    /* 2. 对象层修改. */
    try {
        let wb = xlsx.open(ods);
        try {
            let s = wb.sheet('商品');
            s.append([[4, '橡皮', 2.5, new Date(2026, 3, 1)]]);
            s.merge('A6:D6');
            s.set('A6', '共 4 种商品');
            wb.save({ evaluate: true });
            summary.edit = { format: wb.format, rows: s.rows };
        } finally {
            wb.close();
        }
        console.log('修改后保存:', summary.edit.format, '|', summary.edit.rows, '行');
    } catch (e) {
        report('对象层修改', e);
    }

    /* 3. 转换时丢弃的内容. */
    try {
        let rich = outPath('rich.xlsx');
        let wb = xlsx.create({ sheet: '数据' });
        try {
            let s = wb.sheet('数据');
            s.setRows(1, [HEAD].concat(ROWS));
            s.setHyperlink('B2', 'https://supermonster003.github.io/AutoJs6-Documentation/#/xlsx', { label: '钢笔' });
            s.setComment('C3', '本月促销', { author: '样例' });
            s.addValidation('C2:C10', { type: 'decimal', operator: 'between', min: 0, max: 1000 });
            wb.save(rich);
        } finally {
            wb.close();
        }
        let res = xlsx.convert(rich, outPath('rich.ods'));
        summary.lossy = res.warnings.filter(w => String(w).indexOf('ODS_LOSSY') === 0).map(String);
        console.log('转换为 ods 的警告:', summary.lossy.join(' | ') || '(无)');
    } catch (e) {
        report('转换', e);
    }

    /* 4. 加密的 ods. */
    try {
        let secret = outPath('secret.ods');
        xlsx.write(secret, [['账号', '余额'], ['A', 100]], { password: 'tally-2026' });
        summary.encrypted = {
            noPassword: codeOf(() => xlsx.read(secret)),
            wrongPassword: codeOf(() => xlsx.read(secret, { password: 'wrong' })),
            back: xlsx.read(secret, { password: 'tally-2026' })[1],
        };
        console.log('加密 ods: 不给密码', summary.encrypted.noPassword, '| 密码错误', summary.encrypted.wrongPassword,
            '| 读回', JSON.stringify(summary.encrypted.back));
    } catch (e) {
        report('加密', e);
    }

    /* 5. 流式读取与 createWriter. */
    try {
        let wb = xlsx.open(ods, { mode: 'stream' });
        let names = [];
        try {
            wb.sheet('商品').eachRow((rows) => {
                rows.forEach(r => names.push(r['品名']));
            }, { header: true, batch: 2 });
        } finally {
            wb.close();
        }
        summary.stream = names.filter(x => x !== undefined && x !== null);
        summary.writer = codeOf(() => xlsx.createWriter(outPath('stream.ods')));
        console.log('流式读到:', summary.stream.join(', '), '| createWriter(ods) ->', summary.writer);
    } catch (e) {
        report('流式', e);
    }
}

if (args.output) {
    files.write(String(args.output), JSON.stringify(summary));
}
