/**
 * 轮班每 3 天 [v6.8.1+]
 *
 * alarms 模块由 3-Chime Alarm 插件提供: 先在插件中心安装并启用, 再按插件首页的提示授予精确闹钟与通知权限.
 * 演示:
 * 1. date 是规则的起点 (第一个班), repeat 写成结构化规则 { freq: 'daily', interval: 3 }, 即 RRULE "FREQ=DAILY;INTERVAL=3";
 * 2. exclude 排除个别日期 (例如调班的那天), 之后的班次照常按周期推算;
 * 3. alarms.preview 推算接下来的班次, 再 alarms.add 建闹钟, 并以 tag 删除上次运行建的同类闹钟.
 * 把 FIRST_SHIFT 改成自己第一个班的日期; 起点在过去时, 闹钟从下一个班次开始响.
 * 可选参数 (engines.execScriptFile 的 arguments): output 为写入结果摘要 (JSON) 的文件.
 */

const TAG = 'sample-shift';
const FIRST_SHIFT = '2026-11-04';
let args = engines.myEngine().execArgv;
let options = {
    time: '06:10',
    date: FIRST_SHIFT,
    repeat: { freq: 'daily', interval: 3 },
    exclude: ['2026-11-16'],
    label: '上早班',
    tag: TAG
};
let summary = {};

try {
    let times = alarms.preview(options, 5);
    console.log('接下来 5 个班次:');
    times.forEach((t) => console.log('  ' + new Date(t).toLocaleDateString()));

    let alarm = alarms.add(options);
    alarms.list({ tag: TAG }).filter((x) => x.id !== alarm.id).forEach((x) => x.remove());
    console.log('已建闹钟:', alarm.label, alarm.time, '|', alarm.repeatText || alarm.repeat, '| 起点', alarm.date);
    summary = { id: alarm.id, repeat: alarm.repeat, date: alarm.date, preview: times };
} catch (e) {
    if (!(e instanceof alarms.AlarmError)) throw e;
    summary = { code: e.code, message: e.message };
    console.error('闹钟操作失败 [' + e.code + ']: ' + e.message);
    /* PLUGIN_UNAVAILABLE / PLUGIN_INCOMPATIBLE 时 hint 指向安装向导, PLUGIN_DISABLED 时指向插件中心. */
    if (e.hint) toastLog(e.hint);
}

if (args.output) files.write(String(args.output), JSON.stringify(summary));
