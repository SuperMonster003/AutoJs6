/**
 * OpenCV ABI selection with injected device ABI orders (feedback-680 P27.4).
 *
 * Feeds device ABI lists in both orders (arm64-v8a first, as on some emulators, and x86_64 first, as on the
 * official AVD images) into the OpenCvProcessAbiPolicy of the running AutoJs6 build, lets the real
 * OpenCvNativeLibraryStager stage the library it would load from the installed OpenCV plugin, and compares the
 * ELF machine of that library with the instruction set of this process. Works on 6.8.0 (old three-argument
 * policy) and on builds with the P27.2 fix. Reads no device identifiers. Result: p27-inject-result.txt next to
 * this script.
 *
 * zh-CN: 按注入的设备 ABI 顺序 (arm64-v8a 在前与 x86_64 在前) 调用当前 AutoJs6 的 OpenCvProcessAbiPolicy,
 * 由真实的 OpenCvNativeLibraryStager 从已安装的 OpenCV 插件暂存它会加载的库, 再比较该库的 ELF 机型与本进程的
 * 指令集. 6.8.0 (三参数的旧选择函数) 与含 P27.2 修复的构建都能运行. 不读取设备标识.
 */
(function () {
    var RESULT_NAME = 'p27-inject-result.txt';
    var OPENCV = 'io.github.supermonster003.autojs6.plugin.opencv';
    var LIBRARY = 'libopencv_java4.so';
    var MACHINES = { 3: 'x86', 40: 'arm', 62: 'x86_64', 183: 'arm64' };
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

    function list(values) {
        var result = new java.util.ArrayList();
        values.forEach(function (v) { result.add(String(v)); });
        return result;
    }

    function elfMachine(file) {
        var input = new java.io.RandomAccessFile(file, 'r');
        try {
            input.seek(18);
            var low = input.read(), high = input.read();
            return low | (high << 8);
        } finally {
            input.close();
        }
    }

    function removeTree(file) {
        if (!file.exists()) return;
        var children = file.listFiles();
        if (children !== null) {
            for (var i = 0; i < children.length; i++) removeTree(children[i]);
        }
        file.setWritable(true, true);
        file.delete();
    }

    var nativeLibraryDir = String(context.getApplicationInfo().nativeLibraryDir);
    var isa = nativeLibraryDir.replace(/\/+$/, '').split('/').pop();
    var is64 = android.os.Process.is64Bit();
    lines.push('process: is64Bit ' + is64 + ', nativeLibraryDir instruction set ' + isa);

    var plugin = context.getPackageManager().getApplicationInfo(OPENCV, 0);
    var codePaths = [String(plugin.sourceDir)];
    if (plugin.splitSourceDirs !== null) {
        for (var s = 0; s < plugin.splitSourceDirs.length; s++) codePaths.push(String(plugin.splitSourceDirs[s]));
    }

    var Policy = Packages.org.autojs.autojs.core.plugin.opencv.OpenCvProcessAbiPolicy.INSTANCE;
    var Stager = Packages.org.autojs.autojs.core.plugin.opencv.OpenCvNativeLibraryStager.INSTANCE;
    var root = new java.io.File(context.getCodeCacheDir(), 'p27-inject');
    var readOnly = new Packages.kotlin.jvm.functions.Function1({
        invoke: function (f) { return java.lang.Boolean.valueOf(f.setReadOnly()); },
    });
    var plugins32 = Array.prototype.slice.call(android.os.Build.SUPPORTED_32_BIT_ABIS).map(String);
    var orders = [['arm64-v8a', 'x86_64'], ['x86_64', 'arm64-v8a']];
    var mismatches = 0;

    orders.forEach(function (order, index) {
        var label = 'inject 64-bit [' + order.join(', ') + ']';
        try {
            var selected, signature;
            try {
                selected = Policy.select(is64, isa, list(plugins32), list(order));
                signature = 'with instruction set';
            } catch (e) {
                selected = Policy.select(is64, list(plugins32), list(order));
                signature = '6.8.0 (bitness only)';
            }
            removeTree(root);
            var staged = Stager.stage(list(codePaths), root, 'p27-inject-' + index, selected, LIBRARY, readOnly);
            var machine = MACHINES[elfMachine(staged.getFile())] || ('e_machine ' + elfMachine(staged.getFile()));
            var match = machine === isa;
            if (!match) mismatches++;
            lines.push(label + ': policy ' + signature + ' -> ' + selected + ', staged ' + staged.getAbi()
                + ' (ELF ' + machine + '), process ' + isa + ': ' + (match ? 'MATCH' : 'MISMATCH'));
        } catch (e) {
            mismatches++;
            lines.push(label + ': error');
            lines.push('  ' + describe(e));
        }
    });
    removeTree(root);
    lines.push('result: ' + (mismatches ? mismatches + ' mismatch(es)' : 'all match'));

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
