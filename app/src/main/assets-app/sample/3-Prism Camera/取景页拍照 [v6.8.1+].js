/**
 * 取景页拍照 [v6.8.1+]
 *
 * camera 模块由 3-Prism Camera 插件提供: 先在插件中心安装并启用, 首次使用时按提示授予相机权限.
 * 本示例打开插件的取景页, 由你自己对焦, 切换前后相机与闪光灯后按下快门; 返回的照片存为 JPEG.
 * 打开取景页时 AutoJs6 须在前台 (例如从编辑器或文件列表运行本脚本), 否则报 UI_REQUIRES_FOREGROUND.
 * 脚本自己持有相机会话 (camera.open) 时不能打开取景页, 会报 CAMERA_BUSY: 先关闭会话.
 *
 * 图像的生命周期: 返回的照片不受连续帧 "回调返回即回收" 规则的限制, 由脚本 recycle(), 或在脚本退出时由 AutoJs6 回收.
 * 可选参数 (engines.execScriptFile 的 arguments): file 为照片文件, output 为写入结果摘要 (JSON) 的文件.
 */

let args = engines.myEngine().execArgv;
let path = args.file ? String(args.file) : files.join(files.getSdcardPath(), 'Pictures', 'prism-viewfinder.jpg');

if (!camera.isAvailable()) {
    toastLog('3-Prism Camera 插件不可用, 请在插件中心安装或启用后重试');
    exit();
}
if (!camera.requestPermission()) {
    toastLog('3-Prism Camera 尚未获得相机权限');
    exit();
}

let shot = null;
let summary = { taken: false, path: path };
try {
    /* ui: true 打开取景页并等待你拍照或返回; 取消 (按返回键) 时结果为 null. path 与 quality 同 camera.capture. */
    shot = camera.capture({ ui: true, path: path, quality: 90 });
    if (shot == null) {
        toastLog('已取消');
    } else {
        summary.taken = true;
        summary.width = shot.getWidth();
        summary.height = shot.getHeight();
        console.log('照片尺寸:', summary.width + 'x' + summary.height, '| 文件:', path);
        toastLog('已保存到 ' + path);
    }
} catch (e) {
    summary.code = e.code;
    toastLog('无法拍照 [' + e.code + ']: ' + e.message);
} finally {
    shot && shot.recycle();
}

if (args.output) {
    files.write(String(args.output), JSON.stringify(summary));
}
