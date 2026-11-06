/**
 * 实时扫码 [v6.8.1+]
 *
 * camera 模块由 3-Prism Camera 插件提供: 先在插件中心安装并启用, 首次使用时按提示授予相机权限.
 * 条码识别用 barcode 模块 (需要 ML Kit Barcode 插件).
 * 本示例打开相机做连续分析 (未指定 facing, 即插件设置页选定的相机, 默认为后置), 每一帧找一次条码或二维码: 命中即停并显示内容; 最长 60 秒.
 *
 * 帧的生命周期:
 * - 分析回调里的 img 只在回调执行期间有效. 回调返回后 AutoJs6 立即回收它并把缓冲还给插件, 之后再访问会抛 "图像已回收".
 * - 要在回调之外使用这一帧, 调 img.clone() 得到独立副本, 用完自己 recycle().
 * - 识别比帧间隔慢时, 新帧被丢弃而不是排队; 每次丢帧都会触发 "dropped" 事件, 参数为本次分析累计丢帧数与最后一帧的序号.
 * 可选参数 (engines.execScriptFile 的 arguments): output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let limitMillis = 60000;

if (!camera.isAvailable()) {
    toastLog('3-Prism Camera 插件不可用, 请在插件中心安装或启用后重试');
    exit();
}
if (!camera.requestPermission()) {
    toastLog('3-Prism Camera 尚未获得相机权限');
    exit();
}

let frames = 0;
let dropped = 0;
let value = null;
let failure = null;
let finished = false;
let started = Date.now();

/* 扫码用 1280x720 的分析帧, 15 fps 足够, 也更省电. */
let session = camera.open({ resolution: '1280x720', fps: 15 });

events.on('exit', () => {
    session.close();
    finish('exit');
});

session.on('error', (e) => console.error('相机出错 [' + e.code + ']: ' + e.message));
session.on('dropped', (total) => dropped = total);
session.on('close', (reason) => finish(reason));

toast('请把相机对准条码或二维码');

session.analyze((img, meta) => {
    frames += 1;
    try {
        /* recognizeText 返回第一个条码的内容, 没有条码时为 null. 识别同步执行, 回调返回前就用完了 img. */
        let text = barcode.recognizeText(img);
        value = text == null ? null : String(text);
    } catch (e) {
        failure = String(e.message || e);
        console.error('条码识别不可用:', failure);
        session.close();
        return;
    }
    if (value !== null) {
        console.log('第 ' + meta.seq + ' 帧命中:', value);
        session.close();
    } else if (Date.now() - started > limitMillis) {
        console.log('60 秒内没有扫到条码');
        session.close();
    }
});

function finish(reason) {
    if (finished) return;
    finished = true;
    console.log('扫码结束, 原因:', reason, '| 分析 ' + frames + ' 帧, 丢弃 ' + dropped + ' 帧');
    if (value !== null) {
        toastLog('扫码结果: ' + value);
    } else if (failure === null) {
        toastLog('没有扫到条码');
    }
    if (args.output) {
        files.write(String(args.output), JSON.stringify({ reason: reason, value: value, frames: frames, dropped: dropped, failure: failure }));
    }
}
