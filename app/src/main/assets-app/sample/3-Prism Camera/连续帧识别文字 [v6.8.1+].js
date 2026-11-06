/**
 * 连续帧识别文字 [v6.8.1+]
 *
 * camera 模块由 3-Prism Camera 插件提供: 先在插件中心安装并启用, 首次使用时按提示授予相机权限. 文字识别用 ocr 模块.
 * 本示例打开相机做连续分析 (未指定 facing, 即插件设置页选定的相机, 默认为后置), 每一帧识别一次文字: 识别到目标文本 (默认 "AutoJs6") 即停, 并把命中的那一帧存为 PNG; 最长 60 秒.
 *
 * 帧的生命周期:
 * - 分析回调里的 img 只在回调执行期间有效. 回调返回后 AutoJs6 立即回收它并把缓冲还给插件, 之后再访问会抛 "图像已回收".
 * - 要在回调之外使用这一帧, 调 img.clone() 得到独立副本, 用完自己 recycle().
 * - 识别比帧间隔慢时, 新帧被丢弃而不是排队, 所以总能拿到较新的画面. 丢帧数见 meta.dropped 与 session.state().dropped.
 * 可选参数 (engines.execScriptFile 的 arguments): text 为目标文本, file 为命中帧的 PNG 文件, output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let target = args.text ? String(args.text) : 'AutoJs6';
let path = args.file ? String(args.file) : files.join(files.getSdcardPath(), 'Pictures', 'prism-ocr-hit.png');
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
let found = null;
let finished = false;
let started = Date.now();

/* resolution: 分析帧的尺寸, 识别文字用 1280x720 足够; 帧默认按设备方向旋正 (upright: true). */
let session = camera.open({ resolution: '1280x720' });

/* 脚本因任何原因结束时都关闭会话, 把相机还给其他应用 (AutoJs6 在脚本退出时也会代为关闭). */
events.on('exit', () => {
    session.close();
    finish('exit');
});

session.on('error', (e) => console.error('相机出错 [' + e.code + ']: ' + e.message));

/* close: 会话结束的唯一事件, 参数为原因: script (脚本关闭), host, pluginUi (插件取景页接管了相机, 脚本随之停止), cameraDisconnected, policy, error. */
session.on('close', (reason) => finish(reason));

console.log('开始识别, 目标文本:', target);
toast('请把相机对准含有 "' + target + '" 的文字');

session.analyze((img, meta) => {
    frames += 1;
    /* ocr.recognizeText 同步执行, 回调返回前就用完了 img. */
    let texts = ocr.recognizeText(img);
    for (let i = 0; i < texts.length; i += 1) {
        let text = String(texts[i]);
        if (text.indexOf(target) >= 0) {
            found = text;
            break;
        }
    }
    if (found !== null) {
        /* 命中的这一帧要在回调之外使用 (这里是存图), 所以先 clone 出独立副本. */
        let kept = img.clone();
        try {
            images.save(kept, path);
        } finally {
            kept.recycle();
        }
        console.log('第 ' + meta.seq + ' 帧命中:', found, '| 已丢帧 ' + meta.dropped);
        session.close();
    } else if (Date.now() - started > limitMillis) {
        console.log('60 秒内没有识别到目标文本');
        session.close();
    }
});

function finish(reason) {
    if (finished) return;
    finished = true;
    let dropped = session.state().dropped;
    console.log('识别结束, 原因:', reason, '| 分析 ' + frames + ' 帧, 丢弃 ' + dropped + ' 帧');
    toastLog(found !== null ? '识别到: ' + found + ', 已存为 ' + path : '没有识别到 "' + target + '"');
    if (args.output) {
        files.write(String(args.output), JSON.stringify({ reason: reason, found: found, frames: frames, dropped: dropped }));
    }
}
