// ES5 baseline
var counter = 0;
function add(a, b) { return a + b; }
var obj = { name: 'demo', list: [1, 2, 3], nested: { ok: true } };
for (var i = 0; i < obj.list.length; i++) { counter += add(i, obj.list[i]); }
switch (counter) { case 0: log('zero'); break; default: log('n=' + counter); }
try { JSON.parse('{bad'); } catch (e) { log(e.message); } finally { counter = 0; }
var fn = function (x) { return x > 1 ? x * fn(x - 1) : 1; };
do { counter++; } while (counter < 3);
if (obj.nested.ok) log("ok"); else log("no");
outer: for (var j = 0; j < 3; j++) { for (var k = 0; k < 3; k++) { if (k === 1) continue outer; } }
var getterObj = { get v() { return 1; }, set v(x) { counter = x; } };
