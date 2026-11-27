#!/usr/bin/env python3
"""feedback-680 P33.1: writes the code formatting samples (F48, "formatting fails on 6.8.0").

Small syntax samples go to tools/feedback-680/p33-samples/ (checked in); the large files (about 100 KB, 500 KB,
1 MB and 5 MB) are generated on demand into --large-out because they are only filler.
Backslashes and line endings are written through placeholders (~BS~, chr(13)) so that the samples survive editors
and tools that rewrite escape sequences.

zh-CN: feedback-680 P33.1: 写出代码格式化样本 (F48, "6.8.0 格式化失败").
小的语法样本写到 tools/feedback-680/p33-samples/ (入库); 大文件 (约 100 KB, 500 KB, 1 MB, 5 MB) 只是填充内容,
按需生成到 --large-out. 反斜杠与行尾经占位符 (~BS~, chr(13)) 写出, 免得样本被会改写转义序列的编辑器与工具弄坏.

Usage: py -3.12 -I tools/feedback-680/p33_format_samples.py [--out DIR] [--large-out DIR]
"""

import argparse
import os
import sys

NL = chr(10)
CR = chr(13)
BS = chr(92)
TAB = chr(9)

HERE = os.path.dirname(os.path.abspath(__file__))
DEFAULT_OUT = os.path.join(HERE, 'p33-samples')


def js(text):
    """Strips the leading newline of a triple-quoted block and expands the backslash placeholder."""
    if text.startswith(NL):
        text = text[1:]
    return text.replace('~BS~', BS)


SMALL = {}

SMALL['s01-es5.js'] = js('''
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
''')

SMALL['s02-es6-class-arrow-template.js'] = js('''
class Animal {
  constructor(name) { this.name = name; }
  get label() { return `Animal(${this.name})`; }
  static create(name) { return new Animal(name); }
  speak() { return `${this.name} makes a sound`; }
}
class Dog extends Animal { speak() { return super.speak() + ' (woof)'; } }
const square = x => x * x;
const sum = (...nums) => nums.reduce((a, b) => a + b, 0);
const { name, list: [first, ...rest] = [] } = { name: 'n', list: [1, 2, 3] };
const merged = { ...{ a: 1 }, b: 2 };
const arr = [...rest, ...[4, 5]];
let tpl = `line1
line2 ${square(2)} and ${`nested ${sum(1, 2)}`}`;
for (const [k, v] of Object.entries(merged)) { console.log(k, v); }
const key = 'dyn';
const o = { [key]: 1, method() { return this[key]; }, ['x' + 1]: 2 };
''')

SMALL['s03-async-generator.js'] = js('''
async function fetchAll(urls) {
  const results = [];
  for (const url of urls) {
    const r = await Promise.resolve(url);
    results.push(r);
  }
  return results;
}
const arrowAsync = async (x) => { await null; return x; };
function* range(start, end) { for (let i = start; i < end; i++) yield i; }
function* delegate() { yield* range(0, 3); }
class Q { async run() { return await arrowAsync(1); } *items() { yield 1; } async *stream() { yield 2; } }
(async () => { for await (const x of new Q().stream()) console.log(x); })();
''')

SMALL['s04-optional-nullish.js'] = js('''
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
''')

SMALL['s05-regex.js'] = js('''
const r1 = /ab+c/gi;
const r2 = /[/]/;
const r3 = /~BS~/~BS~*.*?~BS~*~BS~//g;
const r4 = /(?<year>~BS~d{4})-(?<month>~BS~d{2})/u;
const r5 = /~BS~p{Script=Han}+/u;
const a = 10, b = 2, g = 1;
const div = a / b / g;
const mixed = [1, 2].map(n => n / 2).filter(n => /1/.test(String(n)));
const s = 'a/b'.replace(/~BS~//g, '-');
if (/^~BS~s*$/.test('  ')) console.log('blank');
const after = (1) / 2 / /x/.source.length;
''')

SMALL['s06-tagged-template.js'] = js('''
function tag(strings, ...values) { return strings.raw.join('|') + values.join(','); }
const who = 'world';
const t1 = tag`hello ${who} and ${1 + 2}`;
const t2 = String.raw`C:~BS~path~BS~to~BS~${who}`;
const html = tag`
  <div class="${who}">
    ${[1, 2].map(i => tag`<span>${i}</span>`).join('')}
  </div>`;
''')

SMALL['s07-bigint.js'] = js('''
const a = 10n;
const b = 0x1Fn + 0o17n + 0b101n;
const c = BigInt(9007199254740991) * 2n;
const d = a ** 3n;
console.log(typeof a, (a + b).toString(), c > d);
''')

SMALL['s08-private-fields.js'] = js('''
class Counter {
  #count = 0;
  static #instances = 0;
  static { Counter.#instances = 0; }
  constructor() { Counter.#instances++; }
  #log(msg) { console.log(msg); }
  inc() { this.#count++; this.#log(this.#count); return this; }
  get value() { return this.#count; }
  static has(o) { return #count in o; }
}
new Counter().inc().inc();
''')

SMALL['s09-e4x.js'] = js('''
var doc = <root attr="1"><item id="a">first</item><item id="b">{1 + 1}</item></root>;
var items = doc.item;
var x = <a>text &amp; more</a>;
log(doc.item.(@id == 'b').toString());
log(doc..item.length());
''')

SMALL['s10-ui-layout.js'] = js('''
"ui";
ui.layout(
    <vertical padding="16">
        <text id="title" text="标题" textSize="18sp" textColor="#ff0000"/>
        <input id="name" hint="请输入名字" w="*"/>
        <horizontal>
            <button id="ok" text="确定" style="Widget.AppCompat.Button.Colored"/>
            <button id="cancel" text="取消"/>
        </horizontal>
        <list id="list"><text text="{{this.name}}"/></list>
    </vertical>
);
ui.ok.on('click', () => {
    let name = ui.name.text();
    if (name.length < 2 && name !== '') toast('太短');
    else toast(`你好, ${name}`);
});
let n = 1 < 2 ? 1 : 2;
''')

SMALL['s11-unicode-emoji.js'] = js('''
// 中文注释与 emoji 😀🎉
var 名字 = '张三';
const greet = `你好, ${名字}! 🚀`;
const map = { '键': '值', emoji: '👨‍👩‍👧‍👦', flag: '🇨🇳' };
const esc = '~BS~u4F60~BS~u597D ~BS~u{1F600}';
const rtl = 'مرحبا';
toast(greet + map.emoji);
''')

SMALL['s14-syntax-error.js'] = js('''
function broken( {
  var s = 'unterminated;
  if (x {
    return [1, 2;
}
''')

SMALL['s15-unclosed-comment.js'] = js('''
var a = 1;
/* this comment is never closed
var b = 2;
''')

SMALL['s16-unclosed-template.js'] = js('''
const name = 'x';
const t = `abc ${name
const after = 1;
''')

SMALL['s17-modules-hashbang.js'] = js('''
#!/usr/bin/env node
import fs, { readFileSync as read } from 'fs';
import * as path from 'path';
export const k = 1;
export default class Main { run() { return read(path.join('a', 'b')); } }
export * from './other.js';
export { k as key };
const meta = import.meta.url;
const lazy = await import('./lazy.js');
''')

SMALL['s18-asi-misc.js'] = js('''
const a = 1
const b = a
++b
const c = (function () { return new.target })()
let d = void 0, e = typeof d === 'undefined'
const f = 'x' in { x: 1 } && [] instanceof Array
let g = a
;[1, 2].forEach(n => console.log(n))
const h = a
  ? 'yes'
  : 'no'
''')


def long_line_json(target):
    parts = []
    size = 0
    n = 0
    while size < target:
        item = '{"id":%d,"name":"item %d","tags":["a","b"],"ok":true}' % (n, n)
        parts.append(item)
        size += len(item) + 1
        n += 1
    return 'var data=[' + ','.join(parts) + '];' + NL


def minified(target):
    unit = ('!function(){var a=@N@,b="s@N@";function c(d){return d?d*a:b}for(var e=0;e<3;e++)a+=c(e);'
            'if(a>1e3){a=0}else{b+=a}try{JSON.parse(b)}catch(f){a=-1}}();')
    out = []
    size = 0
    n = 0
    while size < target:
        piece = unit.replace('@N@', str(n))
        out.append(piece)
        size += len(piece)
        n += 1
    return ''.join(out) + NL


def crlf_mixed_indent():
    lines = [
        'function mixed(a) {',
        TAB + 'if (a) {',
        '    ' + TAB + 'return a;',
        TAB + '  }',
        '  ' + TAB + 'var list = [',
        TAB + TAB + '1,',
        '        2',
        '  ];',
        TAB + 'return list;',
        '}',
    ]
    # CRLF for the first half, LF for the rest, one lone CR inside a comment line.
    # zh-CN: 前半 CRLF, 后半 LF, 注释行里有一个单独的 CR.
    text = ''
    for i, line in enumerate(lines):
        text += line + (CR + NL if i < 5 else NL)
    text += '// lone' + CR + 'cr' + NL
    return text


CHUNK = js('''
// chunk @N@
var cfg@N@ = { id: @N@, name: 'chunk @N@', tags: ['a', 'b'], nested: { ok: true, n: @N@ } };
function work@N@(items, options) {
    var total = 0;
    for (var i = 0; i < items.length; i++) {
        if (items[i] % 2 === 0) { total += items[i]; } else { total -= 1; }
    }
    switch (options && options.mode) {
        case 'a': total *= 2; break;
        case 'b': total /= 2; break;
        default: total = total || 0;
    }
    return total;
}
class Item@N@ {
    constructor(v) { this.v = v ?? @N@; }
    get label() { return `item ${this.v} of @N@`; }
    async load() { const r = await Promise.resolve(this.v); return r?.toString(); }
}
const pick@N@ = ({ a, b }, ...rest) => [a, b, ...rest];
const re@N@ = /^item~BS~s(~BS~d+)$/i;
if (re@N@.test(new Item@N@(1).label)) { log(work@N@([1, 2, 3], { mode: 'a' })); }
''')


def large(target):
    out = []
    size = 0
    n = 0
    while size < target:
        piece = CHUNK.replace('@N@', str(n))
        out.append(piece)
        size += len(piece.encode('utf-8'))
        n += 1
    return ''.join(out)


LARGE = {
    'l1-100k.js': 100 * 1024,
    'l2-500k.js': 500 * 1024,
    'l3-1m.js': 1024 * 1024,
    'l4-5m.js': 5 * 1024 * 1024,
}


def write(path, text):
    with open(path, 'w', encoding='utf-8', newline='') as f:
        f.write(text)
    return os.path.getsize(path)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--out', default=DEFAULT_OUT, help='directory for the small samples')
    ap.add_argument('--large-out', help='directory for the large samples (skipped when omitted)')
    args = ap.parse_args()
    os.makedirs(args.out, exist_ok=True)
    small = dict(SMALL)
    small['s12a-long-line-json.js'] = long_line_json(64 * 1024)
    small['s12b-long-line-minified.js'] = minified(64 * 1024)
    small['s13-crlf-mixed-indent.js'] = crlf_mixed_indent()
    for name in sorted(small):
        size = write(os.path.join(args.out, name), small[name])
        print('%-32s %8d' % (name, size))
    if args.large_out:
        os.makedirs(args.large_out, exist_ok=True)
        for name, target in LARGE.items():
            size = write(os.path.join(args.large_out, name), large(target))
            print('%-32s %8d' % (name, size))
    return 0


if __name__ == '__main__':
    sys.exit(main())
