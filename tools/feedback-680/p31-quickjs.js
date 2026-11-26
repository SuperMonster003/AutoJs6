/**
 * feedback-680 P31.5: runs a QuickJS Runtime script (the plugin has its own process, so a hand-picked ARM package works
 * on an x86_64 emulator with ARM translation). p31_device_check.py looks for the "p31-quickjs" line in logcat.
 * zh-CN: feedback-680 P31.5: 运行一段 QuickJS Runtime 脚本 (该插件有自己的进程, 所以在带 ARM 转译的 x86_64 模拟器上手选的 ARM 安装包也能用).
 * p31_device_check.py 在 logcat 中查找 "p31-quickjs" 一行.
 */
(function () {
    var RESULT_NAME = 'p31-quickjs-result.txt';
    var token = 'p31-quickjs ' + java.lang.System.currentTimeMillis();
    var report;
    try {
        engines.execScript('p31-quickjs', '"quickjs";\nconsole.log("' + token + ' " + [6 * 7, typeof globalThis].join(" "));');
        report = 'started: ' + token + '\n';
    } catch (e) {
        report = 'failed: ' + e + '\n';
    }
    // Leave the QuickJS script time to print before this file is read. zh-CN: 读取本文件之前给 QuickJS 脚本留出输出的时间.
    sleep(8000);
    files.write(files.join(files.cwd(), RESULT_NAME), report);
})();
