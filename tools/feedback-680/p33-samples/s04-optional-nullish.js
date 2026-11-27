const cfg = { a: { b: null } };
const v1 = cfg?.a?.b ?? 'default';
const v2 = cfg.a?.["b"]?.c;
const v3 = cfg.fn?.(1, 2);
let x = null;
x ??= 5;
x ||= 6;
x &&= 7;
const exp = 2 ** 10;
let e = 2; e **= 3;
const big = 1_000_000;
try { throw new Error('x'); } catch { console.log('optional catch binding'); }
const t = cfg?.a ? 1 : 2;
