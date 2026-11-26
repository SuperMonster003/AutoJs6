/**
 * AutoJs6 最小找图用例 (feedback-680 P27.4).
 *
 * 用 Android 绘图接口画一张 320x200 的图, 从中裁出 48x36 的模板, 再用 images.findImage 找回它的位置.
 * 不需要截图权限, 也不读取任何设备信息. 结果写到脚本所在目录的 p27-find-image-result.txt.
 */
(function () {
    var RESULT_NAME = 'p27-find-image-result.txt';
    var W = 320, H = 200, X = 173, Y = 91, TW = 48, TH = 36;
    var lines = [];

    function describe(e) {
        var t = e && (e.javaException || e.rhinoException);
        if (!t) return String(e);
        var out = [];
        for (var depth = 0; t !== null && depth < 6; depth++, t = t.getCause()) {
            out.push((depth ? 'Caused by: ' : '') + t.getClass().getName() + ': ' + t.getMessage());
        }
        return out.join('\n  ');
    }

    var seed = 20261126;

    function next(bound) {
        seed = (seed * 16807) % 2147483647;
        return seed % bound;
    }

    var Bitmap = android.graphics.Bitmap;
    var bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
    var canvas = new android.graphics.Canvas(bitmap);
    var paint = new android.graphics.Paint();
    // drawColor / setColor also have long (color space) overloads since API 29; the ARGB forms are unambiguous.
    canvas.drawARGB(255, 240, 240, 240);
    for (var i = 0; i < 80; i++) {
        paint.setARGB(255, next(256), next(256), next(256));
        var left = next(W - 8), top = next(H - 8);
        canvas.drawRect(left, top, left + 6 + next(40), top + 6 + next(30), paint);
    }

    var started = java.lang.System.currentTimeMillis();
    try {
        images.initOpenCvIfNeeded();
        lines.push('init: ok (' + (java.lang.System.currentTimeMillis() - started) + ' ms)');
    } catch (e) {
        lines.push('init: failed (' + (java.lang.System.currentTimeMillis() - started) + ' ms)');
        lines.push('  ' + describe(e));
    }

    var image = null, template = null;
    started = java.lang.System.currentTimeMillis();
    try {
        image = org.autojs.autojs.core.image.ImageWrapper.ofBitmap(bitmap);
        template = images.clip(image, X, Y, TW, TH);
        var point = images.findImage(image, template, { threshold: 0.9 });
        var cost = java.lang.System.currentTimeMillis() - started;
        if (point === null) {
            lines.push('find-image: failed, not found, expected (' + X + ', ' + Y + '), ' + cost + ' ms');
        } else {
            var ok = Math.round(point.x) === X && Math.round(point.y) === Y;
            lines.push('find-image: ' + (ok ? 'ok' : 'failed') + ' (' + Math.round(point.x) + ', ' + Math.round(point.y) + ')'
                + ' expected (' + X + ', ' + Y + '), ' + cost + ' ms');
        }
    } catch (e) {
        lines.push('find-image: failed (' + (java.lang.System.currentTimeMillis() - started) + ' ms)');
        lines.push('  ' + describe(e));
    } finally {
        if (template !== null) template.recycle();
        if (image !== null) image.recycle();
    }

    var report = lines.join('\n') + '\n';
    console.log(report);
    try {
        var path = files.join(files.cwd(), RESULT_NAME);
        files.write(path, report);
        console.log('结果已写入: ' + path);
    } catch (e) {
        console.log('结果写入文件失败: ' + e);
    }
})();
