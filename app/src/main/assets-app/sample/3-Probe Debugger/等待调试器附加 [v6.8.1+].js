/**
 * 等待调试器附加 [v6.8.1+]
 *
 * debugging 模块让脚本得知自身是否正被调试, 适合排查只在设备上出现的问题: 脚本先等待调试器附加, 再执行要观察的代码.
 * 演示:
 * 1. debugging.on 监听附加, 分离, 暂停与继续 (监听器在脚本线程上调用, 脚本停在断点时推迟到继续之后);
 * 2. debugging.waitForAttach 最多等待 30 秒, 调试器附加并结束配置 (断点已设好) 后返回 true, 超时返回 false;
 * 3. debugging.breakpoint 在已附加时像 debugger 语句一样在此停下, 未附加时不做任何事.
 * 远程调试: 安装并启用 3-Probe Debugger 插件, 在主页抽屉开启 "调试服务", 运行本脚本后在 VS Code 等调试器中选择附加到它.
 * 未安装插件或调试服务未开启时, 本脚本等待超时后照常运行. 在编辑器中用 "调试" 运行本脚本时, 脚本开始时即已附加.
 */

let events = [];

debugging.on('attach', function (info) {
    events.push('attach');
    console.log('调试器已附加:', info.frontend === 'editor' ? '编辑器' : '远程调试器');
});
debugging.on('pause', function (e) {
    events.push('pause');
    console.log('曾在 ' + e.threadName + ' 上暂停, 原因:', e.reason);
});
debugging.once('resume', function () {
    console.log('脚本已继续运行');
});
debugging.on('detach', function () {
    console.log('调试器已分离');
});

console.log('等待调试器附加 (最多 30 秒) ...');
if (debugging.waitForAttach(30000)) {
    console.log('已附加, 在下一行停下');
    debugging.breakpoint();
} else {
    console.log('未附加调试器, 照常运行');
}

let total = 0;
for (let i = 1; i <= 10; i++) {
    total += i;
}
console.log('1 到 10 之和:', total);

setTimeout(function () {
    console.log('收到的事件:', events.join(', ') || '无');
    debugging.off();
}, 200);
