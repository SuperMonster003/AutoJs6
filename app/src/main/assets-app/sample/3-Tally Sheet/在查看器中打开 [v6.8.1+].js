/**
 * 在查看器中打开 [v6.8.1+]
 *
 * xlsx 模块由 3-Tally Sheet 插件提供, 先在插件中心安装并启用.
 * xlsx.view(数据, 选项) 用 3-Tally Sheet 的查看器显示表格, 返回查看器会话:
 * - 数据: 二维数组, 对象数组, 或文件路径 (路径时可用 sheet, header, password, encoding 等选项).
 * - 选项: title 为标题, columns 为列定义 [{ key, title, width, align }] (对象数组时 key 对应对象的键),
 *   selectable 为 'row' 时用户点按一行触发 'select' 事件.
 * - 事件: 'select' ({ sheet, row, col, values }), 'close' ({ reason }, 会话结束时触发, 也是最后一个事件).
 * - 方法: state() 返回 { rows, cols, visible, token, sheet, row, col }, update(数据) 替换显示的内容,
 *   select(行号) 选中一行 (不触发 'select'), close() 只断开会话 (查看器留给用户, 不发 'close' 事件), close({ finish: true }) 同时关闭查看器 (reason 为 'finished').
 * 查看器可见时再次调用 xlsx.view 会接管它, 原会话以 reason 'replaced' 结束.
 * 会话打开期间脚本保持运行; 脚本先结束时会话随之结束, 查看器留给用户.
 * 可选参数 (engines.execScriptFile 的 arguments): path 为要查看的文件 (默认显示脚本生成的数据),
 * autoCloseMs 为自动关闭的毫秒数 (默认 0, 表示等用户关闭查看器), output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let autoCloseMs = args.autoCloseMs ? Number(args.autoCloseMs) : 0;
let summary = { errors: [], selected: [] };
let ended = false;

const ORDERS = [
    { id: 1, customer: '张三', amount: 128.5 },
    { id: 2, customer: '李四', amount: 64 },
    { id: 3, customer: '王五', amount: 302.25 },
];

function finish() {
    if (args.output) files.write(String(args.output), JSON.stringify(summary));
}

if (!xlsx.isAvailable()) {
    summary.errors.push('PLUGIN_UNAVAILABLE');
    console.error('3-Tally Sheet 插件未安装或未启用, 请先在插件中心安装并启用.');
    finish();
} else {
    let session = args.path
        ? xlsx.view(String(args.path), { title: files.getName(String(args.path)) })
        : xlsx.view(ORDERS, {
            title: '今日订单',
            columns: [
                { key: 'id', title: '编号', width: 80 },
                { key: 'customer', title: '客户', width: 160 },
                { key: 'amount', title: '金额', align: 'right' },
            ],
            selectable: 'row',
        });
    console.log('已打开查看器');

    session.on('select', (e) => {
        summary.selected.push(e.row);
        console.log('选中第', e.row, '行:', JSON.stringify(e.values));
    });
    session.on('close', (e) => {
        ended = true;
        summary.reason = e.reason;
        console.log('查看器会话结束:', e.reason);
        finish();
    });

    /* 2 秒后追加一行并选中它, 再读取一次状态. */
    setTimeout(() => {
        if (ended || args.path) return;
        session.update(ORDERS.concat([{ id: 4, customer: '赵六', amount: 18 }]));
        setTimeout(() => {
            if (ended) return;
            session.select(4);
            setTimeout(() => {
                if (ended) return;
                let state = session.state();
                summary.state = { rows: state.rows, cols: state.cols, row: state.row, visible: state.visible };
                console.log('当前状态:', state.rows, '行', state.cols, '列 | 选中第', state.row, '行 | 可见', state.visible);
            }, 1000);
        }, 1000);
    }, 2000);

    if (autoCloseMs > 0) {
        setTimeout(() => {
            if (!ended) session.close({ finish: true });
        }, autoCloseMs);
    } else {
        console.log('关闭查看器即可结束脚本');
    }
}
