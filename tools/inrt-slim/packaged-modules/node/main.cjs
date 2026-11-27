"node";
// Probe of docs/inrt-slim/ROADMAP.md P6.25 (Node.js): the host bridge of a packaged app answers every call of camera, gallery,
// terminal, yolo, installer and plugins.tools with PACKAGED_APP_UNAVAILABLE (D65), and the Node.js facade maps the status
// queries to Rhino's placeholder values. Every case prints one line `P625 {"id", "kind", "detail"}`; `P625 DONE` ends the run.
// zh-CN: docs/inrt-slim/ROADMAP.md P6.25 的探针 (Node.js): 打包应用的宿主桥对 camera, gallery, terminal, yolo, installer 与
// plugins.tools 的每个调用都以 PACKAGED_APP_UNAVAILABLE 应答 (D65), Node.js 门面把状态查询映射成 Rhino 占位的返回值. 每个用例
// 输出一行 `P625 {"id", "kind", "detail"}`; `P625 DONE` 表示结束.

const ASYNC_TIMEOUT = 20000;
const APK = '/sdcard/p625-missing.apk';
const PNG = '/sdcard/p625-missing.png';
const YOLO_COMPONENT = 'io.github.supermonster003.autojs6.plugin.yolo.ncnn/.provider.YoloProviderService';

function load(name) {
  try {
    return require('autojs6:' + name);
  } catch (error) {
    return require(name);
  }
}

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
  console.log('P625 ' + JSON.stringify({ id, kind, ms: Date.now() - started, detail }));
}

const camera = load('camera');
const gallery = load('gallery');
const terminal = load('terminal');
const yolo = load('yolo');
const installer = load('installer');
const plugins = load('plugins');

// [id, call, error class (when the module defines one)]
// zh-CN: [用例, 调用, 错误类 (模块有错误类时)]
const CASES = [
  ['camera.isAvailable', () => camera.isAvailable()],
  ['camera.capabilities', () => camera.capabilities(), () => camera.CameraError],
  ['camera.list', () => camera.list(), () => camera.CameraError],
  ['camera.open', () => camera.open(), () => camera.CameraError],
  ['camera.captureAsync', () => camera.captureAsync(), () => camera.CameraError],

  ['gallery.isAvailable', () => gallery.isAvailable()],
  ['gallery.isAvailableAsync', () => gallery.isAvailableAsync()],
  ['gallery.pick', () => gallery.pick(), () => gallery.GalleryError],
  ['gallery.convertAsync', () => gallery.convertAsync(PNG, { format: 'jpeg' }), () => gallery.GalleryError],

  ['terminal.isAvailable', () => terminal.isAvailable()],
  ['terminal.isAvailableAsync', () => terminal.isAvailableAsync()],
  ['terminal.state', () => terminal.state()],
  ['terminal.sessions', () => terminal.sessions(), () => terminal.TerminalError],
  ['terminal.exec', () => terminal.exec('echo p625'), () => terminal.TerminalError],
  ['terminal.execAsync', () => terminal.execAsync('echo p625'), () => terminal.TerminalError],

  ['yolo.load', () => yolo.load('/sdcard/p625-model', { component: YOLO_COMPONENT })],

  ['installer.isAvailable', () => installer.isAvailable()],
  ['installer.status', () => installer.status],
  ['installer.authorizer.available', () => installer.authorizer.available],
  ['installer.isDefault', () => installer.isDefault(), () => installer.InstallerError],
  ['installer.install', () => installer.install(APK), () => installer.InstallerError],
  ['installer.installAsync', () => installer.installAsync(APK), () => installer.InstallerError],
  ['installer.authorizer.state', () => installer.authorizer.state(), () => installer.InstallerError],

  ['plugins.tools.list', () => plugins.tools.list()],
  ['plugins.tools.providers', () => plugins.tools.providers()],
  ['plugins.tools.call', () => plugins.tools.call('p625_missing', {})],
  ['plugins.tools.callAsync', () => plugins.tools.callAsync('p625_missing', {})],
];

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
  console.log('P625 START node');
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
  console.log('P625 DONE');
})().catch(error => console.log('P625 ABORT ' + text(String(error && error.stack || error))));
