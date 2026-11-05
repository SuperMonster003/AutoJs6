/**
 * 物体检测画框 [v6.8.1+]
 *
 * camera 模块由 3-Prism Camera 插件提供: 先在插件中心安装并启用, 首次使用时按提示授予相机权限.
 * 物体检测用 yolo 模块 (需要 YOLO NCNN 插件), 另需一个模型目录, 内含 model.json, model.ncnn.param 与 model.ncnn.bin (准备方法见 YOLO NCNN 插件的说明).
 * 本示例在悬浮窗里显示相机预览, 对每一帧做物体检测, 把检测框与标签画在预览上方; 60 秒后结束.
 * 需要悬浮窗权限.
 *
 * 帧的生命周期:
 * - 分析回调里的 img 只在回调执行期间有效. 回调返回后 AutoJs6 立即回收它并把缓冲还给插件, 之后再访问会抛 "图像已回收".
 * - 画框在另一个线程上进行, 所以回调里只保存检测结果 (普通数值), 不保存 img; 确需保留画面时用 img.clone(), 用完自己 recycle().
 * - 检测比帧间隔慢时, 新帧被丢弃而不是排队, 预览不受影响, 框总是对应较新的一帧. 丢帧数见 meta.dropped.
 * 可选参数 (engines.execScriptFile 的 arguments): model 为模型目录, seconds 为运行秒数, output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let modelDir = args.model ? String(args.model) : files.path('./models/yolo11n');
let seconds = args.seconds ? Number(args.seconds) : 60;
let yoloComponent = 'io.github.supermonster003.autojs6.plugin.yolo.ncnn/.provider.YoloProviderService';

if (!camera.isAvailable()) {
    toastLog('3-Prism Camera 插件不可用, 请在插件中心安装或启用后重试');
    exit();
}
if (!files.exists(files.join(modelDir, 'model.json'))) {
    toastLog('没有找到模型目录 ' + modelDir + ', 请按 YOLO NCNN 插件的说明准备模型');
    exit();
}
if (!floaty.checkPermission()) {
    floaty.requestPermission();
    toastLog('请授予悬浮窗权限后重新运行');
    exit();
}
if (!camera.requestPermission()) {
    toastLog('3-Prism Camera 尚未获得相机权限');
    exit();
}

let detector;
try {
    detector = yolo.load(modelDir, { component: yoloComponent });
} catch (e) {
    toastLog('无法加载 YOLO 模型: ' + e.message);
    exit();
}

/* 1. 悬浮窗: 下层是相机预览 (SurfaceView), 上层是画框的画布. 窗口取 3:4, 与下面 640x480 的分析帧比例一致, 框按比例缩放即可对齐预览. */
let window = floaty.rawWindow(
    <frame>
        <SurfaceView id="cam" w="*" h="*"/>
        <canvas id="boxes" w="*" h="*"/>
    </frame>
);
let windowWidth = Math.round(device.width * 0.75);
ui.post(() => {
    window.setSize(windowWidth, Math.round(windowWidth * 4 / 3));
    window.setPosition(Math.round((device.width - windowWidth) / 2), Math.round(device.height * 0.1));
    window.setTouchable(false);
});

/* 2. 会话: 后置相机, 分析帧 640x480, 帧按设备方向旋正 (竖屏时为 480x640).
 * 前置相机的预览默认镜像而分析帧不镜像; 改用前置相机时, 在 camera.open 中加 mirror: true 让帧也镜像, 框才能对齐预览. */
let session = camera.open({ facing: 'back', resolution: '640x480' });
session.preview(window.cam);

let running = true;
let latest = null;
let frames = 0;
let detections = 0;
let labels = {};
let finished = false;
let timer = null;

events.on('exit', () => {
    running = false;
    window.boxes.removeAllListeners();
    session.close();
    detector.close();
    finish('exit');
});
session.on('error', (e) => console.error('相机出错 [' + e.code + ']: ' + e.message));
session.on('close', (reason) => finish(reason));

/* 3. 分析回调: 检测同步执行, 回调返回前用完 img; 只把框的坐标与标签存进 latest. */
session.analyze((img, meta) => {
    frames += 1;
    let found = detector.detect(img, { confidence: 0.4, maxDetections: 20 });
    let boxes = [];
    for (let i = 0; i < found.length; i += 1) {
        let d = found[i];
        boxes.push({ label: String(d.label), confidence: d.confidence, left: d.bounds.left, top: d.bounds.top, right: d.bounds.right, bottom: d.bounds.bottom });
        labels[String(d.label)] = true;
    }
    detections += boxes.length;
    latest = { width: meta.width, height: meta.height, boxes: boxes };
});

/* 4. 画框: 画布按自己的节奏重绘, 读取最近一次的检测结果, 按帧尺寸与画布尺寸的比例换算坐标. */
let boxPaint = new android.graphics.Paint();
boxPaint.setStyle(android.graphics.Paint.Style.STROKE);
boxPaint.setStrokeWidth(4);
boxPaint.setColor(colors.parseColor('#00E676'));
boxPaint.setAntiAlias(true);
let textPaint = new android.graphics.Paint();
textPaint.setStyle(android.graphics.Paint.Style.FILL);
textPaint.setTextSize(32);
textPaint.setColor(colors.parseColor('#00E676'));
textPaint.setAntiAlias(true);

window.boxes.on('draw', (canvas) => {
    if (!running) return;
    canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR);
    let result = latest;
    if (!result) return;
    let sx = canvas.getWidth() / result.width;
    let sy = canvas.getHeight() / result.height;
    result.boxes.forEach((b) => {
        canvas.drawRect(b.left * sx, b.top * sy, b.right * sx, b.bottom * sy, boxPaint);
        canvas.drawText(b.label + ' ' + Math.round(b.confidence * 100) + '%', b.left * sx, Math.max(32, b.top * sy - 8), textPaint);
    });
});

toast('物体检测已开始, ' + seconds + ' 秒后结束');
timer = setTimeout(() => session.close(), seconds * 1000);

function finish(reason) {
    if (finished) return;
    finished = true;
    running = false;
    if (timer !== null) clearTimeout(timer);
    let names = Object.keys(labels);
    console.log('检测结束, 原因:', reason, '| 分析 ' + frames + ' 帧, 共 ' + detections + ' 个框, 标签:', names.join(', ') || '无');
    if (args.output) {
        files.write(String(args.output), JSON.stringify({ reason: reason, frames: frames, detections: detections, labels: names }));
    }
    /* 会话已结束: 关闭悬浮窗与检测器, 脚本随之退出. */
    ui.post(() => window.close());
    detector.close();
}
