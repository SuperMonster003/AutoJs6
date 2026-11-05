/**
 * 拍一张存文件 [v6.8.1+]
 *
 * camera 模块由 3-Prism Camera 插件提供: 先在插件中心安装并启用, 首次使用时按提示授予相机权限.
 * 本示例不显示取景页, 直接用相机拍一张照片存为 JPEG, 再显示照片的尺寸.
 *
 * 图像的生命周期: camera.capture 返回的图像不受连续帧 "回调返回即回收" 规则的限制,
 * 与 images.captureScreen 的返回值一样, 由脚本 recycle(), 或在脚本退出时由 AutoJs6 回收.
 * 可选参数 (engines.execScriptFile 的 arguments): file 为照片文件, facing 为 'back' 或 'front', output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let path = args.file ? String(args.file) : files.join(files.getSdcardPath(), 'Pictures', 'prism-capture.jpg');
let facing = args.facing ? String(args.facing) : 'back';

if (!camera.isAvailable()) {
    toastLog('3-Prism Camera 插件不可用, 请在插件中心安装或启用后重试');
    exit();
}
/* requestPermission: 已授权时立即返回 true; 否则打开插件的授权页, 等你返回后告知结果 (AutoJs6 须在前台). */
if (!camera.requestPermission()) {
    toastLog('3-Prism Camera 尚未获得相机权限');
    exit();
}

let img = null;
let summary = { ok: false, path: path, facing: facing };
try {
    /* path: 照片同时写入该文件 (目录不存在时自动创建); quality: JPEG 质量 (1 - 100); 返回的图像已按拍摄方向旋正. */
    img = camera.capture({ facing: facing, path: path, quality: 90 });
    summary.ok = true;
    summary.width = img.getWidth();
    summary.height = img.getHeight();
    console.log('照片尺寸:', summary.width + 'x' + summary.height, '| 文件:', path);
    toastLog('已保存到 ' + path);
} catch (e) {
    /* e 是 CameraError: code 为稳定的错误码 (例如 CAMERA_BUSY 表示相机正被占用, details.holder 为占用者). */
    summary.code = e.code;
    toastLog('拍照失败 [' + e.code + ']: ' + e.message);
} finally {
    /* 用完立即回收, 不必等到脚本退出. */
    img && img.recycle();
}

if (args.output) {
    files.write(String(args.output), JSON.stringify(summary));
}
