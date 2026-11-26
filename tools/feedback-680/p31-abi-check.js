/**
 * feedback-680 P31.4 / P31.5: which ABI the plugins that load native code into the AutoJs6 process use.
 *
 * Loads OpenCV (images.initOpenCvIfNeeded + a find-image round trip), ImageQuant (ImageQuantPluginHost.ensureLoaded +
 * images.quantize) and 3-Block Compose (ComposeUiPluginHost.load + its native library), and reports the ABI each one
 * picked, the native libraries mapped into the process and the first error of each step. Draws its own images, needs no
 * screen capture and reads no device identifiers. The result goes to p31-abi-check-result.txt next to this script.
 *
 * zh-CN: feedback-680 P31.4 / P31.5: 把原生代码加载进 AutoJs6 进程的插件各自使用哪个 ABI.
 * 加载 OpenCV (images.initOpenCvIfNeeded 加一次找图), ImageQuant (ImageQuantPluginHost.ensureLoaded 加 images.quantize)
 * 与 3-Block Compose (ComposeUiPluginHost.load 加其原生库), 报告各自选中的 ABI, 映射进进程的原生库与每步的首个错误.
 * 自己绘制图片, 不需要截图权限, 不读取设备标识. 结果写到脚本所在目录的 p31-abi-check-result.txt.
 */
(function () {
    var RESULT_NAME = 'p31-abi-check-result.txt';
    var Build = android.os.Build;
    var lines = [];

    function add(key, value) {
        lines.push(key + ': ' + value);
    }

    function section(name) {
        lines.push('[' + name + ']');
    }

    function describe(e) {
        var t = e && (e.javaException || e.rhinoException);
        if (!t) return String(e);
        if (t instanceof java.util.concurrent.ExecutionException && t.getCause() !== null) t = t.getCause();
        var out = [];
        for (var depth = 0; t !== null && depth < 6; depth++, t = t.getCause()) {
            out.push((depth ? 'Caused by: ' : '') + t.getClass().getName() + ': ' + t.getMessage());
        }
        return out.join('\n    ');
    }

    function guarded(fn) {
        // Rhino does not catch java.lang.Error (an UnsatisfiedLinkError from a native library of the wrong ABI, for one),
        // so it would end the script before the result is written; FutureTask turns any Throwable into an exception.
        // zh-CN: Rhino 捕获不到 java.lang.Error (例如 ABI 不符的原生库抛出的 UnsatisfiedLinkError), 脚本会在写出结果前
        // 结束; FutureTask 把任何 Throwable 转成可捕获的异常.
        var task = new java.util.concurrent.FutureTask(new java.util.concurrent.Callable({
            call: function () {
                fn();
                return null;
            },
        }));
        task.run();
        task.get();
    }

    function safe(fn) {
        try {
            var value = fn();
            return value === undefined || value === null ? '(null)' : String(value);
        } catch (e) {
            return 'error: ' + describe(e);
        }
    }

    function redact(text) {
        // Install paths carry random tokens only; shorten them so that results compare across installs.
        // zh-CN: 安装路径只含随机串; 缩短后不同安装之间的结果可以对比.
        return String(text).replace(/~~[^/]+\//g, '~~*/').replace(/-[A-Za-z0-9_=-]{16,}(?=\/)/g, '-*');
    }

    function javaList(array) {
        var out = [];
        for (var i = 0; i < array.length; i++) out.push(String(array[i]));
        return out.join(', ');
    }

    function getprop(key) {
        var process = java.lang.Runtime.getRuntime().exec(['getprop', key]);
        var reader = new java.io.BufferedReader(new java.io.InputStreamReader(process.getInputStream()));
        var line = reader.readLine();
        reader.close();
        process.waitFor();
        return line === null ? '' : String(line);
    }

    function mappedLibraries() {
        var pattern = /opencv|imagequant|pngquant|graphics\.path|c\+\+_shared|houdini|ndk_translation|libnb\.so/i;
        var paths = {};
        var reader = new java.io.BufferedReader(new java.io.FileReader('/proc/self/maps'));
        var line;
        while ((line = reader.readLine()) !== null) {
            var path = String(line).replace(/^\S+\s+\S+\s+\S+\s+\S+\s+\S+\s*/, '');
            if (path && pattern.test(path)) paths[redact(path)] = true;
        }
        reader.close();
        return Object.keys(paths).sort();
    }

    function drawnImage(width, height) {
        var Bitmap = android.graphics.Bitmap;
        var bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        var canvas = new android.graphics.Canvas(bitmap);
        var paint = new android.graphics.Paint();
        var seed = 20261126;
        canvas.drawARGB(255, 240, 240, 240);
        for (var i = 0; i < 80; i++) {
            seed = (seed * 16807) % 2147483647;
            paint.setARGB(255, seed % 256, (seed >> 8) % 256, (seed >> 16) % 256);
            var left = seed % (width - 8), top = (seed >> 4) % (height - 8);
            canvas.drawRect(left, top, left + 6 + seed % 40, top + 6 + (seed >> 12) % 30, paint);
        }
        return org.autojs.autojs.core.image.ImageWrapper.ofBitmap(bitmap);
    }

    var info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
    section('autojs6');
    add('version', info.versionName + ' (' + info.versionCode + ')');
    add('Process.is64Bit()', safe(function () { return android.os.Process.is64Bit(); }));
    add('VMRuntime instruction set', safe(function () {
        return java.lang.Class.forName('dalvik.system.VMRuntime').getMethod('getCurrentInstructionSet').invoke(null);
    }));
    add('Build.SUPPORTED_64_BIT_ABIS', safe(function () { return javaList(Build.SUPPORTED_64_BIT_ABIS); }));
    add('ro.dalvik.vm.native.bridge', safe(function () { return getprop('ro.dalvik.vm.native.bridge'); }));
    add('process ABIs', safe(function () {
        // 6.8.1+ (feedback-680 P31.2). zh-CN: 6.8.1+ (feedback-680 P31.2).
        return org.autojs.autojs.util.AndroidUtils.getProcessAbiList();
    }));
    add('plugin center ABI order', safe(function () {
        return org.autojs.autojs.util.AndroidUtils.getProcessPreferredAbiList();
    }));

    section('opencv');
    var image = null, template = null;
    var started = java.lang.System.currentTimeMillis();
    try {
        guarded(function () {
            images.initOpenCvIfNeeded();
            add('init', 'ok (' + (java.lang.System.currentTimeMillis() - started) + ' ms)');
            image = drawnImage(320, 200);
            template = images.clip(image, 173, 91, 48, 36);
            var point = images.findImage(image, template, { threshold: 0.9 });
            add('find-image', point !== null && Math.round(point.x) === 173 && Math.round(point.y) === 91
                ? 'ok (173, 91)' : 'failed ' + point);
        });
    } catch (e) {
        add('init / find-image', 'failed (' + (java.lang.System.currentTimeMillis() - started) + ' ms)\n    ' + describe(e));
    } finally {
        if (template !== null) template.recycle();
        if (image !== null) image.recycle();
    }

    section('imagequant');
    try {
        guarded(function () {
            var runtime = org.autojs.autojs.core.plugin.imagequant.ImageQuantPluginHost.ensureLoaded(context);
            add('origin', runtime.getOrigin());
            add('plugin version code', runtime.getPackageVersionCode());
            add('abi', runtime.getAbi());
            add('native library', redact(runtime.getNativeLibraryPath()));
            var source = drawnImage(96, 64);
            try {
                var result = images.quantize(source);
                add('quantize', 'ok (' + result.size + ' bytes)');
            } finally {
                source.recycle();
            }
        });
    } catch (e) {
        add('load / quantize', 'failed\n    ' + describe(e));
    }

    section('compose');
    var host = null, loaded = null;
    try {
        guarded(function () {
            host = new org.autojs.autojs.core.plugin.compose.ComposeUiPluginHost(context);
            loaded = host.load();
            add('native path', redact(loaded.getNativePath()));
            var library = loaded.getLoader().findLibrary('androidx.graphics.path');
            add('findLibrary', library === null ? '(null)' : redact(library));
        });
        try {
            guarded(function () {
                // Its static initializer loads libandroidx.graphics.path.so. zh-CN: 它的静态初始化会加载 libandroidx.graphics.path.so.
                java.lang.Class.forName('androidx.graphics.path.PathIteratorPreApi34Impl', true, loaded.getLoader());
            });
            add('native library load', 'ok');
        } catch (e) {
            add('native library load', 'failed\n    ' + describe(e));
        }
    } catch (e) {
        add('load', 'failed\n    ' + describe(e));
    } finally {
        if (host !== null) {
            try {
                host.close();
            } catch (e) { /* Ignored. */ }
        }
    }

    section('maps');
    var maps = safe(function () { return mappedLibraries().join('\n  '); });
    lines.push('  ' + (maps || '(none)'));

    var report = lines.join('\n') + '\n';
    console.log(report);
    files.write(files.join(files.cwd(), RESULT_NAME), report);
})();
