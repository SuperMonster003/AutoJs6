// inrt-slim P2.1 (docs/inrt-slim/ROADMAP.md): the classes a script makes Rhino generate at runtime. Each case must send
// at least one class through the converter of LegacyDxHarness (legacy dx or D8) and call it from Java, not only from
// the script. The cases run in this order in every process, so the first conversion of a process is always the same class.
// zh-CN: inrt-slim P2.1: 脚本让 Rhino 在运行时生成的类. 每个用例至少有一个类经过 LegacyDxHarness 的转换器 (旧版 dx 或 D8), 并由
// Java 一侧调用, 不只是脚本调用. 每个进程按同一顺序运行, 所以进程内的首次转换总是同一个类.

var cases = [];

function add(name, expected, fn) {
    cases.push({ name: name, expected: expected, fn: fn });
}

add('abstractClass', '3|v1|[v0, v1, v2]|true', function () {
    var list = new JavaAdapter(java.util.AbstractList, {
        get: function (i) { return 'v' + i; },
        size: function () { return 3; },
    });
    // AbstractCollection.toString (Java) walks the list through the generated get / size.
    return [list.size(), list.get(1), String(list.toString()), list instanceof java.util.List].join('|');
});

add('multipleInterfaces', 'ran 1|called|7|true|true|true', function () {
    var state = { ran: 0 };
    var value = new JavaAdapter(java.lang.Runnable, java.util.concurrent.Callable, java.lang.Comparable, {
        run: function () { state.ran++; },
        call: function () { return 'called'; },
        compareTo: function (other) { return 7; },
    });
    var thread = new java.lang.Thread(value);
    thread.start();
    thread.join();
    var task = new java.util.concurrent.FutureTask(value);
    task.run();
    return ['ran ' + state.ran, String(task.get()), value.compareTo(value),
        value instanceof java.lang.Runnable, value instanceof java.util.concurrent.Callable, value instanceof java.lang.Comparable].join('|');
});

add('abstractClassWithInterfaces', '2|[a0, a1]|ran|true|true', function () {
    var state = {};
    var list = new JavaAdapter(java.util.AbstractList, java.util.RandomAccess, java.lang.Runnable, {
        get: function (i) { return 'a' + i; },
        size: function () { return 2; },
        run: function () { state.ran = 'ran'; },
    });
    var thread = new java.lang.Thread(list);
    thread.start();
    thread.join();
    return [list.size(), String(new java.util.ArrayList(list).toString()), state.ran,
        list instanceof java.util.RandomAccess, list instanceof java.lang.Runnable].join('|');
});

add('interfaceWithDefaultMethods', '[1, 2, 3]|[3, 2, 1]', function () {
    var comparator = new JavaAdapter(java.util.Comparator, {
        compare: function (a, b) { return Number(a) - Number(b); },
    });
    var list = new java.util.ArrayList();
    [3, 1, 2].forEach(function (x) { list.add(java.lang.Integer.valueOf(x)); });
    java.util.Collections.sort(list, comparator);
    var ascending = String(list.toString());
    // Comparator.reversed is a default method the adapter inherits.
    java.util.Collections.sort(list, comparator.reversed());
    return [ascending, String(list.toString())].join('|');
});

add('largeInterface', '5|false|true', function () {
    var map = new JavaAdapter(java.util.NavigableMap, java.util.concurrent.ConcurrentMap, {
        size: function () { return 5; },
        isEmpty: function () { return false; },
    });
    return [map.size(), map.isEmpty(), map instanceof java.util.concurrent.ConcurrentMap].join('|');
});

add('webViewClient', 'true|false|https://example.com/|true', function () {
    var state = {};
    var client = new JavaAdapter(android.webkit.WebViewClient, {
        shouldOverrideUrlLoading: function (view, url) { return String(url).indexOf('autojs:') === 0; },
        onPageFinished: function (view, url) { state.finished = String(url); },
    });
    var a = client.shouldOverrideUrlLoading(null, 'autojs://run');
    var b = client.shouldOverrideUrlLoading(null, 'https://example.com/');
    client.onPageFinished(null, 'https://example.com/');
    return [a, b, state.finished, client instanceof android.webkit.WebViewClient].join('|');
});

add('broadcastReceiver', 'org.autojs.inrtslim.TEST|hello|false|true', function () {
    var state = {};
    var receiver = new JavaAdapter(android.content.BroadcastReceiver, {
        onReceive: function (context, intent) {
            state.action = String(intent.getAction());
            state.extra = String(intent.getStringExtra('s'));
        },
    });
    var intent = new android.content.Intent('org.autojs.inrtslim.TEST');
    intent.putExtra('s', 'hello');
    receiver.onReceive(null, intent);
    return [state.action, state.extra, receiver.isOrderedBroadcast(), receiver instanceof android.content.BroadcastReceiver].join('|');
});

add('classExtendsJavaClass', '2|6|true|w:ran', function () {
    class Doubled extends java.util.ArrayList {
        add(value) { return super.add(value * 2); }
    }
    class Worker extends java.lang.Thread {
        run() { this.log = 'w:ran'; }
    }
    var d = new Doubled();
    d.add(2);
    d.add(3);
    var w = new Worker();
    w.start();
    w.join();
    return [d.size(), Number(d.get(1)), d instanceof java.util.List, w.log].join('|');
});

// long / double parameters take two registers; the streams call the generated methods from Java.
// zh-CN: long / double 参数占两个寄存器; 由 Java 的流调用生成的方法.
add('primitiveSignatures', '6|3|2', function () {
    var op = new JavaAdapter(java.util.function.LongBinaryOperator, java.util.function.DoubleUnaryOperator, java.util.function.IntPredicate, {
        applyAsLong: function (a, b) { return a + b; },
        applyAsDouble: function (x) { return x * 2; },
        test: function (i) { return i > 0; },
    });
    return [java.util.stream.LongStream.of(1, 2, 3).reduce(0, op), java.util.stream.DoubleStream.of(1.5).map(op).sum(),
        java.util.stream.IntStream.range(-2, 3).filter(op).count()].join('|');
});

add('objectMethods', 'custom|1234|ran', function () {
    var state = {};
    var value = new JavaAdapter(java.lang.Object, java.lang.Runnable, {
        run: function () { state.ran = 'ran'; },
        toString: function () { return 'custom'; },
        hashCode: function () { return 1234; },
    });
    var thread = new java.lang.Thread(value);
    thread.start();
    thread.join();
    return [String(java.lang.String.valueOf(value)), java.util.Objects.hashCode(value), state.ran].join('|');
});

for (var i = 0; i < cases.length; i++) {
    var c = cases[i];
    harness.begin(c.name);
    try {
        var actual = String(c.fn());
        if (actual === c.expected) harness.pass(c.name, actual);
        else harness.fail(c.name, 'expected ' + c.expected + ', got ' + actual);
    } catch (e) {
        harness.fail(c.name, String(e && e.javaException ? e.javaException : e));
    }
}
