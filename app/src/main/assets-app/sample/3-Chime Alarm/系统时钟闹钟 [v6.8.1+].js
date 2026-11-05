/**
 * 系统时钟闹钟 [v6.8.1+]
 *
 * alarms.system 经 AlarmClock Intent 使用系统自带的时钟应用, 不需要 3-Chime Alarm 插件.
 * 演示:
 * 1. alarms.system.handlers 列出能接收 "建闹钟" 请求的应用;
 * 2. alarms.system.setAlarm 建一个一次性闹钟, skipUi 默认为 true, 即时钟应用不打开界面直接保存;
 * 3. alarms.system.next 读出系统中下一个闹钟的时刻与所属应用 (任何应用以 AlarmManager.setAlarmClock 排的闹钟都算).
 * 闹钟由时钟应用保存, 不需要时在时钟应用里删除. 时钟应用之间有差异: 有的忽略 skipUi 而显示确认界面, 有的不支持 days 或 ringtone,
 * 有的接收 dismissAlarm 后只打开闹钟列表而不关闭闹钟.
 * 可选参数 (engines.execScriptFile 的 arguments): hour / minute / label 替换默认的 6:50 "赶飞机",
 * package 指定时钟应用的包名 (不指定时交给系统解析, 有多个时钟应用时系统会让用户选择), output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let hour = args.hour !== undefined ? Number(args.hour) : 6;
let minute = args.minute !== undefined ? Number(args.minute) : 50;
let label = args.label ? String(args.label) : '赶飞机';
let options = { hour: hour, minute: minute, label: label };
if (args.package) options.package = String(args.package);
let summary = {};

try {
    summary.handlers = alarms.system.handlers();
    console.log('可以建闹钟的应用:', summary.handlers.join(', ') || '无');

    alarms.system.setAlarm(options);
    console.log('已交给时钟应用:', label, hour + ':' + (minute < 10 ? '0' : '') + minute);

    /* setAlarm 返回 true 只表示有应用接收了请求, 闹钟由时钟应用随后保存, 稍等再读. */
    sleep(2000);
    let next = alarms.system.next();
    if (next) {
        console.log('系统中下一个闹钟:', new Date(next.triggerTime).toLocaleString(), '| 来自', next.packageName);
    } else {
        console.log('系统中没有已排定的闹钟');
    }
    summary.next = next;
} catch (e) {
    if (!(e instanceof alarms.AlarmError)) throw e;
    summary.code = e.code;
    summary.message = e.message;
    /* NO_HANDLER: 没有应用能接收这个请求 (或指定的 package 没有对应界面); UNSUPPORTED: 系统版本过低. */
    console.error('系统时钟操作失败 [' + e.code + ']: ' + e.message);
}

if (args.output) files.write(String(args.output), JSON.stringify(summary));
