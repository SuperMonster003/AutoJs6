// Java direct access pilot (core/plugin/javapackage): the timing of the paths the change touches, next to Rhino references.
// Run by tools/augment/device_java_packages_check.py --bench. Prints "AJ6JP bench <case> <microseconds per operation>".
// Every lookup counted below is a first lookup in this script's scope: Rhino keeps what a package object found, and the
// names of the miss cases are new in each run.

var System = java.lang.System;
var tag = String(System.nanoTime());

function report(name, us) {
    console.log('AJ6JP bench ' + name + ' ' + us.toFixed(3));
}

function perOp(name, n, body) {
    body(Math.min(n, 50));
    var start = System.nanoTime();
    body(n);
    report(name, (System.nanoTime() - start) / 1000 / n);
}

function walk(name) {
    var value = Packages;
    name.split('.').forEach(function (segment) {
        value = value[segment];
    });
    return value;
}

// References: an empty loop, a Rhino TypeError.
perOp('ref-loop', 200000, function (n) {
    for (var i = 0; i < n; i++) {
    }
});
perOp('ref-type-error', 2000, function (n) {
    for (var i = 0; i < n; i++) {
        try {
            undefined.x;
        } catch (e) {
        }
    }
});

// Steady state: names Rhino resolved before, read from the package objects.
perOp('cached-class-field', 200000, function (n) {
    var x;
    for (var i = 0; i < n; i++) x = android.graphics.Color.RED;
});
perOp('cached-static-call', 100000, function (n) {
    var x;
    for (var i = 0; i < n; i++) x = java.lang.Math.abs(-1);
});

// First lookups of classes the host has, through a new package path each time (one success per class, misses for the
// packages along the way are cached after the first).
var REAL = [
    'java.util.ArrayList', 'java.util.HashMap', 'java.util.LinkedList', 'java.util.TreeMap', 'java.util.Locale',
    'java.util.regex.Pattern', 'java.util.concurrent.ConcurrentHashMap', 'java.util.concurrent.atomic.AtomicInteger',
    'java.io.File', 'java.io.StringReader', 'java.net.URL', 'java.text.SimpleDateFormat', 'java.math.BigDecimal',
    'android.graphics.Rect', 'android.graphics.Paint', 'android.os.Handler', 'android.os.Looper', 'android.util.Log',
    'android.widget.TextView', 'android.widget.Button', 'android.view.View', 'android.content.Intent',
];
(function () {
    var start = System.nanoTime();
    REAL.forEach(function (name) {
        if (typeof walk(name) !== 'function') throw Error('not a class: ' + name);
    });
    report('first-lookup-host-class', (System.nanoTime() - start) / 1000 / REAL.length);
})();

// Names nobody has: each is one failed class lookup, the path the pilot adds a catalog check to.
perOp('miss-new-name', 2000, function (n) {
    var p = Packages.aj6bench;
    for (var i = 0; i < n; i++) p['m' + tag + '_' + n + '_' + i];
});
// Names in the catalog package that the plugin does not have either (one more failed lookup in the plugin's loader).
perOp('miss-catalog-name', 500, function (n) {
    var p = net.sourceforge.pinyin4j;
    for (var i = 0; i < n; i++) p['M' + tag + '_' + n + '_' + i];
});

// The classes of the plugin (pilot hosts with the plugin available only).
(function () {
    var start = System.nanoTime();
    var Helper = net.sourceforge.pinyin4j.PinyinHelper;
    var first = (System.nanoTime() - start) / 1000;
    if (typeof Helper !== 'function') {
        console.log('AJ6JP bench-note plugin-class ' + String(Helper));
        return;
    }
    report('plugin-class-first-lookup', first);
    perOp('plugin-direct-call', 5000, function (n) {
        for (var i = 0; i < n; i++) Helper.toHanyuPinyinStringArray(27721 + i % 100);
    });
})();

// The same conversion through the pinyin4j module (a Binder call to the plugin process).
(function () {
    if (typeof pinyin4j === 'undefined') return;
    try {
        pinyin4j.of(String.fromCharCode(27721));
    } catch (e) {
        console.log('AJ6JP bench-note module ' + e);
        return;
    }
    perOp('module-call', 200, function (n) {
        for (var i = 0; i < n; i++) pinyin4j.of(String.fromCharCode(27721 + i % 100));
    });
})();

// The guidance read at the end of a failed script (pilot hosts only).
(function () {
    var Messages = org.autojs.autojs.core.plugin.javapackage.PluginJavaPackageMessages;
    if (typeof Messages.forError !== 'function') return;
    var plain = new java.lang.RuntimeException('TypeError: Cannot read property "x" from undefined');
    var marked = new java.lang.RuntimeException('TypeError: Cannot call property toHanyuPinyinStringArray in object [JavaPackage net.sourceforge.pinyin4j.PinyinHelper]. It is not a function, it is "object".');
    perOp('guidance-plain-message', 5000, function (n) {
        for (var i = 0; i < n; i++) Messages.forError(plain);
    });
    perOp('guidance-marked-message', 2000, function (n) {
        for (var i = 0; i < n; i++) Messages.forError(marked);
    });
    // A static call as the interpreter reports it: the method name, completed from the latest misses.
    var called = new java.lang.RuntimeException('TypeError: toHanyuPinyinStringArray is not a function, it is object.');
    perOp('guidance-called-message', 2000, function (n) {
        for (var i = 0; i < n; i++) Messages.forError(called);
    });
})();
