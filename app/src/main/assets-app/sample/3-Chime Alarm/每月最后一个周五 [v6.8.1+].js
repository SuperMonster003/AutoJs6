/**
 * 每月最后一个周五 [v6.8.1+]
 *
 * alarms 模块由 3-Chime Alarm 插件提供: 先在插件中心安装并启用, 再按插件首页的提示授予精确闹钟与通知权限.
 * 演示:
 * 1. repeat 写成 RRULE 字符串: "FREQ=MONTHLY;BYDAY=-1FR" 即每月最后一个星期五 (-1FR 表示倒数第一个星期五);
 * 2. alarms.preview 不建闹钟, 只按规则推算接下来的响铃时刻, 适合先检验规则;
 * 3. alarms.add 建闹钟, 再以 tag 删除上次运行建的同类闹钟.
 * 规则含不支持的部分时 (例如 FREQ=HOURLY 或 BYHOUR) 报 INVALID_RULE, 消息中写明是哪一部分.
 * 可选参数 (engines.execScriptFile 的 arguments): output 为写入结果摘要 (JSON) 的文件.
 */

const TAG = 'sample-monthly-report';
let args = engines.myEngine().execArgv;
let options = { time: '18:00', repeat: 'FREQ=MONTHLY;BYDAY=-1FR', label: '写月报', tag: TAG };
let summary = {};

try {
    let times = alarms.preview(options, 6);
    console.log('接下来 6 次:');
    times.forEach((t) => console.log('  ' + new Date(t).toLocaleString()));

    let alarm = alarms.add(options);
    alarms.list({ tag: TAG }).filter((x) => x.id !== alarm.id).forEach((x) => x.remove());
    console.log('已建闹钟:', alarm.label, alarm.time, '|', alarm.repeatText || alarm.repeat);
    summary = { id: alarm.id, repeat: alarm.repeat, preview: times };
} catch (e) {
    if (!(e instanceof alarms.AlarmError)) throw e;
    summary = { code: e.code, message: e.message };
    console.error('闹钟操作失败 [' + e.code + ']: ' + e.message);
    /* PLUGIN_UNAVAILABLE / PLUGIN_INCOMPATIBLE 时 hint 指向安装向导, PLUGIN_DISABLED 时指向插件中心. */
    if (e.hint) toastLog(e.hint);
}

if (args.output) files.write(String(args.output), JSON.stringify(summary));
