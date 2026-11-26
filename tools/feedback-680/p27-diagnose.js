/**
 * AutoJs6 OpenCV 运行库诊断脚本 (feedback-680 P27.1).
 *
 * 适用: AutoJs6 6.8.0 及以后, 手机与模拟器都可以运行.
 * 读取: 设备与进程的 ABI, 指令转译相关的系统属性, AutoJs6 与 OpenCV 插件的原生库目录,
 *       以及 images.initOpenCvIfNeeded() 的结果与完整异常链.
 * 不读取: 设备序列号, IMEI, Android ID 之类的设备标识, 账号, 已安装应用列表.
 * 用法: 在 AutoJs6 里新建一个脚本, 粘贴本文件的全部内容并运行.
 *       结果写到脚本所在目录的 p27-diagnose-result.txt (写不了时改写到其他位置), 控制台会给出路径.
 *       把这个文件 (或控制台里的全部输出) 发回群里即可.
 */
(function () {
    var SCRIPT_VERSION = '2026-11-26';
    var OPENCV_PACKAGE = 'io.github.supermonster003.autojs6.plugin.opencv';
    var OPENCV_LIBRARY = 'libopencv_java4.so';
    var CXX_LIBRARY = 'libc++_shared.so';
    var RESULT_NAME = 'p27-diagnose-result.txt';

    var lines = [];

    function add(key, value) {
        lines.push(key + ': ' + value);
    }

    function section(title) {
        lines.push('');
        lines.push('[' + title + ']');
    }

    // Package paths of Android 11+ contain random segments; they are masked so the report stays comparable.
    function redact(text) {
        return String(text)
            .replace(/\/data\/app\/~~[^\/\s]+/g, '/data/app/~~*')
            .replace(/([A-Za-z0-9_.]+)-[A-Za-z0-9_=+-]{8,}(?=\/)/g, '$1-*');
    }

    function brief(error) {
        if (error === null || error === undefined) return String(error);
        var t = error.javaException || error.rhinoException;
        if (t) return String(t);
        return String(error);
    }

    function safe(fn) {
        try {
            var value = fn();
            return value === undefined || value === null ? '(null)' : redact(value);
        } catch (e) {
            return '(error: ' + redact(brief(e)) + ')';
        }
    }

    function javaList(array) {
        if (array === null || array === undefined) return '(null)';
        var out = [];
        for (var i = 0; i < array.length; i++) out.push(String(array[i]));
        return '[' + out.join(', ') + ']';
    }

    function readStream(stream) {
        var reader = new java.io.BufferedReader(new java.io.InputStreamReader(stream, 'UTF-8'));
        var out = [];
        var line;
        while ((line = reader.readLine()) !== null) out.push(String(line));
        reader.close();
        return out;
    }

    function exec(args) {
        var command = java.lang.reflect.Array.newInstance(java.lang.String, args.length);
        for (var i = 0; i < args.length; i++) command[i] = args[i];
        var process = java.lang.Runtime.getRuntime().exec(command);
        process.getOutputStream().close();
        var out = readStream(process.getInputStream());
        readStream(process.getErrorStream());
        process.waitFor();
        return out;
    }

    function getprop(key) {
        var value = exec(['getprop', key]).join('').trim();
        return value === '' ? '(empty)' : value;
    }

    function exists(path) {
        return new java.io.File(path).exists() ? 'yes' : 'no';
    }

    // ABI directories under lib/ of an APK, each with the libraries this report cares about.
    function apkAbis(apkPath) {
        var zip = new java.util.zip.ZipFile(apkPath);
        var abis = {};
        try {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                var name = String(entries.nextElement().getName());
                var match = /^lib\/([^\/]+)\/([^\/]+)$/.exec(name);
                if (!match) continue;
                var abi = match[1];
                abis[abi] = abis[abi] || [];
                if (match[2] === OPENCV_LIBRARY || match[2] === CXX_LIBRARY) abis[abi].push(match[2]);
            }
        } finally {
            zip.close();
        }
        var out = [];
        for (var key in abis) out.push(key + (abis[key].length ? ' (' + abis[key].join(', ') + ')' : ''));
        out.sort();
        return out.length ? out.join('; ') : '(no lib/ entries)';
    }

    function dirListing(path) {
        var dir = new java.io.File(path);
        if (!dir.isDirectory()) return '(not a directory)';
        var names = dir.list();
        if (names === null) return '(not readable)';
        var out = [];
        for (var i = 0; i < names.length; i++) {
            var n = String(names[i]);
            if (n === OPENCV_LIBRARY || n === CXX_LIBRARY) out.push(n);
        }
        return names.length + ' files' + (out.length ? ', including ' + out.join(', ') : ', no ' + CXX_LIBRARY);
    }

    function instructionSetOf(nativeLibraryDir) {
        var dir = String(nativeLibraryDir || '').replace(/\/+$/, '');
        return dir.substring(dir.lastIndexOf('/') + 1);
    }

    function hiddenField(object, name) {
        var field = object.getClass().getField(name);
        return field.get(object);
    }

    function applicationInfo(packageName) {
        return context.getPackageManager().getApplicationInfo(packageName, 0);
    }

    function packageInfo(packageName) {
        return context.getPackageManager().getPackageInfo(packageName, 0);
    }

    function describeThrowable(t, depth) {
        var prefix = depth === 0 ? '' : 'Caused by: ';
        lines.push('  ' + prefix + redact(t.getClass().getName() + ': ' + t.getMessage()));
        var frames = t.getStackTrace();
        var limit = depth === 0 ? 12 : 4;
        for (var i = 0; i < frames.length && i < limit; i++) lines.push('      at ' + redact(frames[i]));
        if (frames.length > limit) lines.push('      ... ' + (frames.length - limit) + ' more');
    }

    function describeError(e) {
        var t = e && (e.javaException || e.rhinoException);
        if (!t && e instanceof java.lang.Throwable) t = e;
        if (!t) {
            lines.push('  ' + redact(String(e)));
            if (e && e.stack) lines.push('  ' + redact(String(e.stack)).split('\n').slice(0, 8).join('\n  '));
            return;
        }
        var seen = 0;
        while (t !== null && seen < 8) {
            describeThrowable(t, seen);
            t = t.getCause();
            seen++;
        }
    }

    function relevantMaps() {
        var pattern = /opencv|c\+\+_shared|houdini|ndk_translation|native_?bridge|libnb\.so/i;
        var paths = {};
        readStream(new java.io.FileInputStream('/proc/self/maps')).forEach(function (line) {
            var path = line.replace(/^\S+\s+\S+\s+\S+\s+\S+\s+\S+\s*/, '');
            if (path && pattern.test(path)) paths[redact(path)] = true;
        });
        return Object.keys(paths).sort();
    }

    function relevantLogcat() {
        var pid = android.os.Process.myPid();
        var pattern = /OpenCvPluginHost|opencv|c\+\+_shared|nativeloader|native_?bridge|houdini|ndk_translation|linker/i;
        return exec(['logcat', '-d', '-v', 'brief', '--pid=' + pid])
            .filter(function (line) {
                return pattern.test(line);
            })
            .slice(-60)
            .map(redact);
    }

    function writeReport(text) {
        var candidates = [];
        try {
            candidates.push(files.join(files.cwd(), RESULT_NAME));
        } catch (e) { /* Ignored. */ }
        try {
            candidates.push(files.join(files.getSdcardPath(), 'Download', RESULT_NAME));
        } catch (e) { /* Ignored. */ }
        try {
            candidates.push(new java.io.File(context.getExternalFilesDir(null), RESULT_NAME).getAbsolutePath());
        } catch (e) { /* Ignored. */ }
        candidates.push(new java.io.File(context.getFilesDir(), RESULT_NAME).getAbsolutePath());
        for (var i = 0; i < candidates.length; i++) {
            try {
                var file = new java.io.File(candidates[i]);
                if (file.getParentFile()) file.getParentFile().mkdirs();
                var writer = new java.io.OutputStreamWriter(new java.io.FileOutputStream(file, false), 'UTF-8');
                writer.write(text);
                writer.close();
                return String(file.getAbsolutePath());
            } catch (e) { /* Next candidate. */ }
        }
        return null;
    }

    var Build = android.os.Build;

    lines.push('AutoJs6 OpenCV runtime diagnosis (feedback-680 P27.1), script ' + SCRIPT_VERSION);
    add('time', safe(function () {
        return new java.text.SimpleDateFormat('yyyy-MM-dd HH:mm', java.util.Locale.ROOT).format(new java.util.Date());
    }));
    add('android', safe(function () {
        return Build.VERSION.RELEASE + ' (API ' + Build.VERSION.SDK_INT + ')';
    }));
    add('autojs6', safe(function () {
        var info = packageInfo(context.getPackageName());
        return info.versionName + ' (' + info.versionCode + ')';
    }));

    section('abi');
    add('Build.SUPPORTED_ABIS', safe(function () { return javaList(Build.SUPPORTED_ABIS); }));
    add('Build.SUPPORTED_64_BIT_ABIS', safe(function () { return javaList(Build.SUPPORTED_64_BIT_ABIS); }));
    add('Build.SUPPORTED_32_BIT_ABIS', safe(function () { return javaList(Build.SUPPORTED_32_BIT_ABIS); }));
    [
        'ro.product.cpu.abi',
        'ro.product.cpu.abilist',
        'ro.product.cpu.abilist64',
        'ro.product.cpu.abilist32',
        'ro.system.product.cpu.abilist',
        'ro.vendor.product.cpu.abilist',
        'ro.dalvik.vm.native.bridge',
        'ro.enable.native.bridge.exec',
        'ro.enable.native.bridge.exec64',
        'ro.dalvik.vm.isa.arm',
        'ro.dalvik.vm.isa.arm64',
        'ro.zygote',
    ].forEach(function (key) {
        add(key, safe(function () { return getprop(key); }));
    });
    add('Os.uname().machine', safe(function () { return android.system.Os.uname().machine; }));
    add('os.arch', safe(function () { return java.lang.System.getProperty('os.arch'); }));
    add('Process.is64Bit()', safe(function () { return android.os.Process.is64Bit(); }));
    add('VMRuntime instruction set', safe(function () {
        var VMRuntime = java.lang.Class.forName('dalvik.system.VMRuntime');
        return VMRuntime.getMethod('getCurrentInstructionSet').invoke(null);
    }));
    add('plugin center ABI order', safe(function () {
        var utils = org.autojs.autojs.util.AndroidUtils;
        try {
            // 6.8.1+: process ABI first (feedback-680 P27, Q161).
            return utils.getProcessPreferredAbiList() + ' (process ABI first)';
        } catch (e) {
            // 6.8.0 has no such method and picks plugin packages in device order.
            return utils.getDeviceFilteredAbiList() + ' (device order)';
        }
    }));

    section('autojs6');
    add('nativeLibraryDir', safe(function () { return context.getApplicationInfo().nativeLibraryDir; }));
    add('nativeLibraryDir instruction set', safe(function () {
        return instructionSetOf(context.getApplicationInfo().nativeLibraryDir);
    }));
    add('primaryCpuAbi', safe(function () { return hiddenField(context.getApplicationInfo(), 'primaryCpuAbi'); }));
    add('nativeLibraryDir files', safe(function () { return dirListing(context.getApplicationInfo().nativeLibraryDir); }));
    add('apk lib ABIs', safe(function () { return apkAbis(context.getApplicationInfo().sourceDir); }));
    add('split apks', safe(function () {
        var splits = context.getApplicationInfo().splitSourceDirs;
        return splits === null ? 0 : splits.length;
    }));

    section('opencv-plugin');
    var pluginInfo = null;
    try {
        pluginInfo = applicationInfo(OPENCV_PACKAGE);
    } catch (e) {
        add('installed', 'no (' + redact(brief(e)) + ')');
    }
    if (pluginInfo !== null) {
        add('installed', 'yes');
        add('version', safe(function () {
            var info = packageInfo(OPENCV_PACKAGE);
            return info.versionName + ' (' + info.versionCode + ')';
        }));
        add('enabled', safe(function () { return pluginInfo.enabled; }));
        add('nativeLibraryDir', safe(function () { return pluginInfo.nativeLibraryDir; }));
        add('primaryCpuAbi', safe(function () { return hiddenField(pluginInfo, 'primaryCpuAbi'); }));
        add('apk lib ABIs', safe(function () { return apkAbis(pluginInfo.sourceDir); }));
    }

    section('translation');
    [
        '/system/lib64/libhoudini.so',
        '/system/lib/libhoudini.so',
        '/system/lib64/libndk_translation.so',
        '/system/lib/libndk_translation.so',
        '/system/lib64/arm64',
        '/system/lib/arm',
        '/system/lib64/arm64/libc++_shared.so',
        '/system/lib/arm/libc++_shared.so',
    ].forEach(function (path) {
        add(path, safe(function () { return exists(path); }));
    });

    section('init');
    var started = java.lang.System.currentTimeMillis();
    try {
        images.initOpenCvIfNeeded();
        add('images.initOpenCvIfNeeded()', 'ok (' + (java.lang.System.currentTimeMillis() - started) + ' ms)');
        add('Core.getVersionString()', safe(function () { return org.opencv.core.Core.getVersionString(); }));
        add('Mat smoke', safe(function () {
            var mat = new org.opencv.core.Mat(2, 3, org.opencv.core.CvType.CV_8UC1, new org.opencv.core.Scalar(7));
            try {
                return mat.rows() + 'x' + mat.cols() + ', mean ' + org.opencv.core.Core.mean(mat).val[0];
            } finally {
                mat.release();
            }
        }));
    } catch (e) {
        add('images.initOpenCvIfNeeded()', 'failed (' + (java.lang.System.currentTimeMillis() - started) + ' ms)');
        describeError(e);
    }

    section('maps');
    try {
        var maps = relevantMaps();
        if (maps.length === 0) lines.push('  (none)');
        maps.forEach(function (path) { lines.push('  ' + path); });
    } catch (e) {
        lines.push('  (error: ' + redact(brief(e)) + ')');
    }

    section('logcat');
    try {
        var logs = relevantLogcat();
        if (logs.length === 0) lines.push('  (none)');
        logs.forEach(function (line) { lines.push('  ' + line); });
    } catch (e) {
        lines.push('  (error: ' + redact(brief(e)) + ')');
    }

    var report = lines.join('\n') + '\n';
    var path = writeReport(report);
    console.log(report);
    if (path !== null) {
        console.log('诊断结果已写入: ' + path);
        toast('诊断结果已写入: ' + path);
    } else {
        console.log('诊断结果写入文件失败, 请复制上面的全部输出');
        toast('诊断结果写入文件失败, 请复制控制台输出');
    }
})();
