const a = 10n;
const b = 0x1Fn + 0o17n + 0b101n;
const c = BigInt(9007199254740991) * 2n;
const d = a ** 3n;
console.log(typeof a, (a + b).toString(), c > d);
