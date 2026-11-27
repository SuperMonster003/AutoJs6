function tag(strings, ...values) { return strings.raw.join('|') + values.join(','); }
const who = 'world';
const t1 = tag`hello ${who} and ${1 + 2}`;
const t2 = String.raw`C:\path\to\${who}`;
const html = tag`
  <div class="${who}">
    ${[1, 2].map(i => tag`<span>${i}</span>`).join('')}
  </div>`;
