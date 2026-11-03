// Java direct access pilot: failed class lookups after runtime.loadDex, the path whose stack trace printing the pilot
// removed (AndroidClassLoader.loadClass). Run by tools/augment/device_java_packages_check.py --bench, which pushes the
// file it loads (any APK with a dex). Prints "AJ6JP bench <case> <microseconds per operation>".

var System = java.lang.System;
var tag = String(System.nanoTime());

runtime.loadDex('/sdcard/Download/aj6-augment-bench/java-packages/probe.apk');

function lookups(n) {
    var p = Packages.aj6bench;
    for (var i = 0; i < n; i++) p['d' + tag + '_' + n + '_' + i];
}

lookups(50);
var n = 500;
var start = System.nanoTime();
lookups(n);
console.log('AJ6JP bench miss-new-name-with-dex ' + ((System.nanoTime() - start) / 1000 / n).toFixed(3));
