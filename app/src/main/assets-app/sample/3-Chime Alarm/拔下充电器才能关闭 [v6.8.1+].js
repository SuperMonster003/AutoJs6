/**
 * 拔下充电器才能关闭 [v6.8.1+]
 *
 * alarms 模块由 3-Chime Alarm 插件提供, 关闭挑战需要插件 1.3.0 及以上版本 (更早的版本报 PLUGIN_INCOMPATIBLE).
 * 演示关闭挑战的脚本条件 (dismiss 选项的 challenge 为 'script'):
 * 1. 直接运行本脚本时, 建一个每天 6:30 的闹钟: 响铃界面没有关闭按钮, 只能由脚本调用 alarms.dismiss 关闭, 也不能贪睡;
 * 2. script.fallback 为 'math': 脚本无法执行时 (例如本脚本被删除, AutoJs6 被强行停止), 这一轮改为答对算术题才能关闭;
 * 3. 以 alarm.bind 把本脚本自身登记在该闹钟的 ring 事件上, 闹钟响起时 AutoJs6 启动本脚本;
 * 4. 由闹钟启动时, 若手机正在充电, 每 2 秒检查一次, 拔下充电器即关闭闹钟 (起床去拔线);
 *    手机没在充电, 或 20 分钟内没有拔下时, 本脚本直接结束, 插件约 5 秒内改用算术题 (退回原因 ended);
 * 5. 以 tag 找出上次运行建的闹钟并删除, 重复运行不会堆积闹钟.
 * 无论设置了哪种挑战, 响铃界面在前台时 4 秒内连按 5 次音量键都能紧急关闭; 无人处理时至少 30 分钟后自动停止.
 * 可选参数 (engines.execScriptFile 的 arguments): output 为写入结果摘要 (JSON) 的文件.
 */

const TAG = 'sample-unplug-to-dismiss';
let args = engines.myEngine().execArgv;
let summary = {};

try {
    let e = alarms.currentEvent();
    if (e === null) {
        createAlarm();
    } else if (e.type === 'ring' && e.challenge === 'script') {
        waitForUnplug(e);
    } else {
        /* 闹钟改成了其他挑战, 或本脚本登记在了其他事件上: 不做处理. */
        summary = { alarmId: e.alarmId, type: e.type, challenge: e.challenge || null };
        console.log('不处理的闹钟事件:', e.type, '| 挑战:', e.challenge || '无');
    }
} catch (err) {
    if (!(err instanceof alarms.AlarmError)) throw err;
    summary = { code: err.code, message: err.message };
    console.error('闹钟操作失败 [' + err.code + ']: ' + err.message);
    /* PLUGIN_UNAVAILABLE / PLUGIN_INCOMPATIBLE 时 hint 指向安装向导, PLUGIN_DISABLED 时指向插件中心. */
    if (err.hint) toastLog(err.hint);
}

if (args.output) files.write(String(args.output), JSON.stringify(summary));

function createAlarm() {
    /* 先建新闹钟再删旧的: 选项有误时 add 直接报错, 旧闹钟保持原样. */
    let alarm = alarms.add({
        time: '06:30',
        repeat: { freq: 'daily' },
        label: '拔下充电器才能关闭',
        tag: TAG,
        dismiss: { challenge: 'script', script: { fallback: 'math' }, allowSnooze: false }
    });
    alarms.list({ tag: TAG }).filter((x) => x.id !== alarm.id).forEach((x) => x.remove());

    /* bind 的 events 默认为 ['ring'] (响铃时运行); 登记的是本脚本的绝对路径. */
    let binding = alarm.bind(engines.myEngine().getSourcePath());

    console.log('已建闹钟:', alarm.label, alarm.time, '| 挑战:', alarm.dismiss.challenge, '| 备选:', alarm.dismiss.script.fallback);
    console.log('下次响铃:', alarm.nextTrigger ? new Date(alarm.nextTrigger).toLocaleString() : '无');
    console.log('响铃时运行:', binding.script);
    summary = { id: alarm.id, dismiss: alarm.dismiss, nextTrigger: alarm.nextTrigger, script: binding.script };
}

function waitForUnplug(e) {
    if (!device.isCharging()) {
        /* 没在充电, 拔线的条件无从满足: 直接结束, 闹钟仍在响, 插件改用算术题. */
        toastLog('手机没在充电, 请答题关闭闹钟');
        summary = { alarmId: e.alarmId, dismissed: false, reason: 'notCharging' };
        return;
    }
    toastLog('拔下充电器即可关闭闹钟');
    let until = Date.now() + 20 * 60 * 1000;
    while (Date.now() < until) {
        /* 闹钟已由其他方式结束 (紧急关闭, 自动停止, 插件工具) 时不再等待. */
        if (!alarms.ringing().some((r) => r.id === e.alarmId)) {
            summary = { alarmId: e.alarmId, dismissed: false, reason: 'notRinging' };
            return;
        }
        if (!device.isCharging()) {
            let dismissed = alarms.dismiss(e.alarmId);
            summary = { alarmId: e.alarmId, dismissed: dismissed };
            if (dismissed) toastLog('早上好, "' + (e.label || '闹钟') + '" 已关闭');
            return;
        }
        sleep(2000);
    }
    summary = { alarmId: e.alarmId, dismissed: false, reason: 'timeout' };
}
