/**
 * 关掉起床闹钟之后 [v6.8.1+]
 *
 * 由 "工作日起床闹钟" 示例以 alarm.bind 绑定在 dismiss 事件上: 关掉那个闹钟后, AutoJs6 运行本脚本.
 * alarms.currentEvent 返回启动本脚本的闹钟事件 (直接运行本脚本时为 null);
 * 同一事件的纯 JSON 也在 engines.myEngine().execArgv.alarm 中.
 * 事件的共同字段: type (事件名), kind ('alarm'), alarmId, label, scheduledAt (本次应响时刻), firedAt, occurrence (本次响铃的标识).
 */

let e = alarms.currentEvent();
if (!e) {
    toastLog('本脚本由闹钟事件启动, 请先运行 "工作日起床闹钟" 示例');
    exit();
}

console.log('闹钟事件:', e.type, '|', e.label, '| 预定', new Date(e.scheduledAt).toLocaleTimeString());
if (e.type === 'dismiss') {
    toastLog('早上好, "' + e.label + '" 已关闭');
    /* 在这里开灯, 播报今天的日程 ... */
}
