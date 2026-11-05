/**
 * 工作日起床闹钟 [v6.8.1+]
 *
 * alarms 模块由 3-Chime Alarm 插件提供: 先在插件中心安装并启用, 再按插件首页的提示授予精确闹钟与通知权限.
 * 演示:
 * 1. alarms.add 建一个周一至周五 7:30 的闹钟: repeat 的星期数组 [1, 2, 3, 4, 5] (0 为星期日) 会转为 RRULE "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR";
 * 2. 铃声在 30 秒内渐强到 80% 音量, 振动模式 [等待, 振动, 等待, 振动] (毫秒), 贪睡 9 分钟, 最多 3 次;
 * 3. alarm.bind 让同目录的 after-wake.js 在关掉闹钟 (dismiss 事件) 后运行, 相对路径按本脚本所在目录解析;
 * 4. 以 tag 找出上次运行建的闹钟并删除, 重复运行不会堆积闹钟.
 * 闹钟由插件保存, 本脚本结束后照常响铃; 不再需要时在插件界面删除, 或调用 alarms.remove(id).
 * 可选参数 (engines.execScriptFile 的 arguments): output 为写入结果摘要 (JSON) 的文件.
 */

const TAG = 'sample-wake-up';
let args = engines.myEngine().execArgv;
let summary = {};

try {
    /* 先建新闹钟再删旧的: 选项有误时 add 直接报 INVALID_OPTIONS / INVALID_RULE, 旧闹钟保持原样. */
    let alarm = alarms.add({
        time: '07:30',
        repeat: [1, 2, 3, 4, 5],
        label: '起床',
        tag: TAG,
        sound: { source: 'default', volume: 0.8, rampSeconds: 30 },
        vibrate: [0, 500, 500, 500],
        snooze: { minutes: 9, max: 3 }
    });
    alarms.list({ tag: TAG }).filter((x) => x.id !== alarm.id).forEach((x) => x.remove());

    /* bind 的 events 默认为 ['ring'] (响铃时运行); 这里改为关掉闹钟之后. */
    let binding = alarm.bind('./after-wake.js', { events: ['dismiss'] });

    console.log('已建闹钟:', alarm.label, alarm.time, '|', alarm.repeatText || alarm.repeat);
    console.log('下次响铃:', alarm.nextTrigger ? new Date(alarm.nextTrigger).toLocaleString() : '无');
    console.log('关掉闹钟后运行:', binding.script, '| 事件:', binding.events.join(', '));
    summary = { id: alarm.id, repeat: alarm.repeat, nextTrigger: alarm.nextTrigger, script: binding.script };
} catch (e) {
    if (!(e instanceof alarms.AlarmError)) throw e;
    summary = { code: e.code, message: e.message };
    console.error('闹钟操作失败 [' + e.code + ']: ' + e.message);
    /* PLUGIN_UNAVAILABLE / PLUGIN_INCOMPATIBLE 时 hint 指向安装向导, PLUGIN_DISABLED 时指向插件中心. */
    if (e.hint) toastLog(e.hint);
}

if (args.output) files.write(String(args.output), JSON.stringify(summary));
