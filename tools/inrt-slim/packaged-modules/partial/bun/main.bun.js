"bun";
// Probe of docs/inrt-slim/ROADMAP.md P6.26 (Bun): the modules a packaged app can partly use. The recordings of host.video /
// host.audio and the batch rename journal keep their own answers, the host client (the facade shared with Node.js) maps
// isAvailable / cancelAll to Rhino's values (D65), the members that need 3-Slate Studio or Batch Rename reject with
// PACKAGED_APP_UNAVAILABLE, and host.ai.agent goes to the installed AutoJs6, so it never answers PACKAGED_APP_UNAVAILABLE.
// Every case prints one line `P626 {"id", "kind", "detail"}`; `P626 DONE` ends the run.
// zh-CN: docs/inrt-slim/ROADMAP.md P6.26 的探针 (Bun): 打包应用中能部分使用的模块. host.video / host.audio 的录制与批量重命名日志照常应答,
// 宿主客户端 (与 Node.js 共用的门面) 把 isAvailable / cancelAll 映射成 Rhino 的返回值 (D65), 需要 3-Slate Studio 或 Batch Rename 的成员以
// PACKAGED_APP_UNAVAILABLE 拒绝, host.ai.agent 交给已安装的 AutoJs6, 因此不会以 PACKAGED_APP_UNAVAILABLE 应答. 每个用例输出一行
// `P626 {"id", "kind", "detail"}`; `P626 DONE` 表示结束.

const TAG = 'P626';
const ASYNC_TIMEOUT = 20000;
const MP4 = '/sdcard/p626-missing.mp4';
const TXT = '/sdcard/p626-missing.txt';
const BATCH = 'b_' + '0'.repeat(32);

function text(value) {
  let s;
  try {
    s = JSON.stringify(value);
  } catch (error) {
    s = undefined;
  }
  return String(s === undefined ? String(value) : s).slice(0, 300);
}

function describe(error, errorClass) {
  const out = {};
  try { out.name = String(error && error.name); } catch (e) { /* ignored */ }
  try { out.message = String(error && error.message !== undefined ? error.message : error).slice(0, 300); } catch (e) { /* ignored */ }
  try { if (error && error.code !== undefined && error.code !== null) out.code = String(error.code); } catch (e) { /* ignored */ }
  if (errorClass) {
    try { out.isClass = error instanceof errorClass(); } catch (e) { out.isClass = 'error: ' + e; }
  }
  return out;
}

function emit(id, kind, detail, started) {
  console.log(TAG + ' ' + JSON.stringify({ id, kind, ms: Date.now() - started, detail }));
}

async function settle(value) {
  let timer;
  const timeout = new Promise(resolve => { timer = setTimeout(() => resolve({ kind: 'pending' }), ASYNC_TIMEOUT); });
  try {
    return await Promise.race([Promise.resolve(value).then(v => ({ kind: 'resolve', value: v }), e => ({ kind: 'reject', error: e })), timeout]);
  } finally {
    clearTimeout(timer);
  }
}

(async () => {
  console.log(TAG + ' START bun');
  const sdk = await import(process.env.AUTOJS6_HOST_CLIENT_MODULE);
  const host = await sdk.createHostClient();
  const { video, audio, files, ai } = host;
  const rename = files.batchRename;
  const videoError = () => video.MediaStudioError;
  const audioError = () => audio.MediaStudioError;
  const renameError = () => rename.BatchRenameError;

  // [id, call, error class (when the module defines one)]
  // zh-CN: [用例, 调用, 错误类 (模块有错误类时)]
  const CASES = [
    ['video.isAvailable', () => video.isAvailable()],
    ['video.cancelAll', () => video.cancelAll()],
    ['video.version', () => video.version(), videoError],
    ['video.tasks', () => video.tasks(), videoError],
    ['video.probe', () => video.probe(MP4), videoError],
    ['video.trimAsync', () => video.trimAsync(MP4, { start: 0, end: 1000 }), videoError],
    ['video.record', () => video.record(), videoError],

    ['audio.isAvailable', () => audio.isAvailable()],
    ['audio.cancelAll', () => audio.cancelAll()],
    ['audio.probe', () => audio.probe(MP4), audioError],
    ['audio.record', () => audio.record({ source: 'p626' }), audioError],

    ['files.batchRename.isAvailable', () => rename.isAvailable()],
    ['files.batchRename.history', () => rename.history()],
    ['files.batchRename.deleteHistory', () => rename.deleteHistory(BATCH)],
    ['files.batchRename.clearHistory', () => rename.clearHistory()],
    ['files.batchRename.undo', () => rename.undo(BATCH), renameError],
    ['files.batchRename.undoAsync', () => rename.undoAsync(BATCH), renameError],
    ['files.batchRename', () => rename([TXT], { pattern: 'p626-{n}' }), renameError],
    ['files.batchRename.plan', () => rename.plan([TXT], { pattern: 'p626-{n}' }), renameError],
    ['files.batchRename.previewAsync', () => rename.previewAsync([TXT], { pattern: 'p626-{n}' }), renameError],
    ['files.batchRename.presets', () => rename.presets(), renameError],

    ['ai.agent.status', () => ai.agent.status()],
    ['ai.agent.list', () => ai.agent.list()],
  ];

  for (const [id, call, errorClass] of CASES) {
    const started = Date.now();
    let value;
    try {
      value = call();
    } catch (error) {
      emit(id, 'throw', describe(error, errorClass), started);
      continue;
    }
    if (!value || typeof value.then !== 'function') {
      emit(id, 'return', text(value), started);
      continue;
    }
    const outcome = await settle(value);
    if (outcome.kind === 'resolve') emit(id, 'resolve', text(outcome.value), started);
    else if (outcome.kind === 'reject') emit(id, 'reject', describe(outcome.error, errorClass), started);
    else emit(id, 'pending', 'not settled within ' + ASYNC_TIMEOUT + ' ms', started);
  }
  console.log(TAG + ' DONE');
})().catch(error => console.log(TAG + ' ABORT ' + text(String(error && error.stack || error))));
