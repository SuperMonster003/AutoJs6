// 3-Probe Debugger P10.2g / P7.2 gate item dbp: the workloads of the data breakpoint hooks (same as 3-Probe P10.1 / P10.2a).
// The runner times each function from Java; nothing here touches Java.
// zh-CN: 数据断点钩子门禁项 dbp 的负载 (与 3-Probe P10.1 / P10.2a 相同). 由 runner 在 Java 侧计时, 这里不访问 Java.

// Register local: a function without nested functions keeps its variables in registers (SETVAR / VAR_INC_DEC).
// zh-CN: 寄存器局部变量: 没有嵌套函数的函数把变量放在寄存器里.
function loopLocal(n) {
    var t = 0;
    var s = 0;
    for (var i = 0; i < n; i++) {
        s += i % 7;
    }
    return s + t;
}

// Own data property of an object (StandardSlot.setValue). zh-CN: 对象的自有数据属性.
function loopProp(o, n) {
    for (var i = 0; i < n; i++) {
        o.x = i;
    }
    return o.x;
}

// Elements of a dense array; a watch on one element moves the array out of the dense storage.
// zh-CN: 密集数组的元素; 监视其中一个元素会让数组离开密集存储.
function loopElem(a, n) {
    for (var i = 0; i < n; i++) {
        a[i & 1023] = i;
    }
    return a[5];
}

// Closure variable: the nested function writes a variable of the activation (NativeCall).
// zh-CN: 闭包变量: 嵌套函数写外层激活对象里的变量.
function loopClosure(n) {
    var other = 0;
    var c = 0;
    function inc() {
        c++;
    }
    for (var i = 0; i < n; i++) {
        inc();
    }
    return c + other;
}

function fib(n) {
    return n < 2 ? n : fib(n - 1) + fib(n - 2);
}

function makeObject() {
    return {x: 0, y: 0};
}

function denseArray() {
    var a = [];
    for (var k = 0; k < 1024; k++) {
        a.push(0);
    }
    return a;
}
