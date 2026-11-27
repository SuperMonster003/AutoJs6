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
