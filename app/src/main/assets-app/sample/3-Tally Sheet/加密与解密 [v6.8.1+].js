/**
 * 加密与解密 [v6.8.1+]
 *
 * xlsx 模块由 3-Tally Sheet 插件提供, 先在插件中心安装并启用.
 * 打开密码 (password) 加密整个文件 (xlsx 使用 Agile AES-256, xls 使用 RC4 CryptoAPI); csv 没有加密, 给出 password 时报 INVALID_ARGUMENT.
 * 演示:
 * 1. xlsx.encrypt 为已有文件加密并另存; xlsx.write 的 password 选项直接写出加密文件.
 * 2. 读取加密文件: 不给密码时报 PASSWORD_REQUIRED, 密码不对时报 WRONG_PASSWORD; 读取类方法都接受 password 选项.
 * 3. xlsx.decrypt 写出不加密的副本.
 * 4. 用 password 打开的工作簿, save() 保持原密码; save({ password: null }) 去掉密码, save({ password: '新密码' }) 更换密码.
 * 可选参数 (engines.execScriptFile 的 arguments): outDir 为输出目录 (默认为 /sdcard/Documents/3-Tally Sheet/samples/encrypt),
 * output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let base = files.join(files.getSdcardPath(), 'Documents', '3-Tally Sheet');
let outDir = args.outDir ? String(args.outDir) : files.join(base, 'samples', 'encrypt');
let summary = { errors: [] };

const ROWS = [['姓名', '工资'], ['张三', 8000], ['李四', 9500]];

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
    let plain = outPath('salary.xlsx');
    let locked = outPath('salary-locked.xlsx');

    /* 1. 加密. */
    try {
        xlsx.write(plain, ROWS);
        xlsx.encrypt(plain, locked, { password: 'open-me' });
        xlsx.write(outPath('written-locked.xlsx'), ROWS, { password: 'open-me' });
        summary.encrypt = {
            encrypted: xlsx.info(locked, { password: 'open-me' }).encrypted,
            written: xlsx.info(outPath('written-locked.xlsx'), { password: 'open-me' }).encrypted,
            noPassword: codeOf(() => xlsx.encrypt(plain, outPath('x.xlsx'))),
            csv: codeOf(() => xlsx.write(outPath('x.csv'), ROWS, { password: 'open-me' })),
        };
        console.log('已加密:', locked, '| write 直接加密:', summary.encrypt.written, '| csv 加密:', summary.encrypt.csv);
    } catch (e) {
        report('加密', e);
    }

    /* 2. 读取加密文件. */
    try {
        summary.open = {
            withoutPassword: codeOf(() => xlsx.read(locked)),
            wrongPassword: codeOf(() => xlsx.read(locked, { password: 'guess' })),
            rows: xlsx.read(locked, { password: 'open-me' }),
        };
        console.log('不给密码:', summary.open.withoutPassword, '| 密码不对:', summary.open.wrongPassword);
        console.log('用密码读取:', JSON.stringify(summary.open.rows));
    } catch (e) {
        report('读取加密文件', e);
    }

    /* 3. 解密. */
    try {
        let copy = outPath('salary-decrypted.xlsx');
        xlsx.decrypt(locked, copy, { password: 'open-me' });
        summary.decrypt = { encrypted: xlsx.info(copy).encrypted, rows: xlsx.read(copy).length };
        console.log('解密后仍加密:', summary.decrypt.encrypted);
    } catch (e) {
        report('xlsx.decrypt', e);
    }

    /* 4. 保存时保持, 更换或去掉密码. */
    try {
        let wb = xlsx.open(locked, { password: 'open-me' });
        try {
            wb.sheet(1).set('B2', 8800);
            wb.save();
            wb.save(outPath('salary-new-password.xlsx'), { password: 'new-secret' });
            wb.save(outPath('salary-open.xlsx'), { password: null });
        } finally {
            wb.close();
        }
        summary.save = {
            kept: codeOf(() => xlsx.read(locked)),
            changed: codeOf(() => xlsx.read(outPath('salary-new-password.xlsx'), { password: 'new-secret' })),
            removed: xlsx.read(outPath('salary-open.xlsx'))[1],
        };
        console.log('save() 之后不给密码:', summary.save.kept, '| 新密码读取:', summary.save.changed, '| 去掉密码后:', JSON.stringify(summary.save.removed));
    } catch (e) {
        report('保存与密码', e);
    }
}

if (args.output) {
    files.write(String(args.output), JSON.stringify(summary));
}
