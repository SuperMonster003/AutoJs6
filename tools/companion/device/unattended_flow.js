// Device side of tools/companion/device_unattended_check.py (docs/companion/ROADMAP.md P6.1 - P6.5). The Python side
// prepends "var AJ6 = {...};" (phase and parameters). Runs inside AutoJs6, as an ordinary app: it reads and sets what
// adb cannot (the plugin center switches, the first welcome, the operation "Undo last import" undoes), and calls the
// unattended entry from the uid of AutoJs6, which the entry must refuse (R2). One JSON result goes to
// files/companion-p6/result-<phase>.json of the host. No value of a setting and no password is written (R4).
// zh-CN: device_unattended_check.py 的设备端 (ROADMAP P6.1 - P6.5). 以普通应用的身份在 AutoJs6 中运行: 读取与设置 adb 做不到的内容 (插件中心开关,
// 首次欢迎, "撤销上次导入" 将撤销的操作), 并以 AutoJs6 的 uid 调用无人值守入口, 入口必须拒绝 (R2). 结果 JSON 写入宿主
// files/companion-p6/result-<phase>.json. 不写入任何设置值与口令 (R4).

var app = context.getApplicationContext();
var center = Packages.org.autojs.autojs.core.plugin.center;
var transfer = Packages.org.autojs.autojs.ui.settings.transfer;
var keys = Packages.org.autojs.autojs.core.pref.keys;
var OUT_DIR = new java.io.File(app.getFilesDir(), 'companion-p6');
OUT_DIR.mkdirs();
var result = { phase: AJ6.phase, checks: [], data: {} };

function check(name, ok, detail) {
    result.checks.push({ name: name, ok: !!ok, detail: detail == null ? '' : String(detail) });
}

function enabledOf(name) {
    var installed = Packages.org.autojs.autojs.core.plugin.installer.PackageChangeObserver.INSTANCE.isPackageInstalled(app, name);
    if (String(installed) !== 'true') return null;
    var byDefault = center.PluginDefaultEnabledPolicy.INSTANCE.isEnabledByDefault(app, null, name);
    return String(center.PluginEnableStore.INSTANCE.isEnabled(app, name, byDefault)) === 'true';
}

function lastOperation() {
    var op = transfer.SettingsImporter.lastOperation(app);
    return op == null ? null : { operation: String(op.getOperation().name()), time: Number(op.getTime()), categories: op.getCategories().size() };
}

var phases = {};

// The plugin center switch of AJ6.packages (PluginEnableStore), as a user turns it. zh-CN: 插件中心开关.
phases.enable = function () {
    AJ6.packages.forEach(function (name) {
        center.PluginEnableStore.INSTANCE.setEnabled(app, name, AJ6.enabled);
        check('enabled-' + name.substring(name.lastIndexOf('.') + 1), enabledOf(name) === AJ6.enabled, String(enabledOf(name)));
    });
};

// What the apply should have left: the switches of AJ6.packages, the first welcome, the operation to undo.
// zh-CN: 应用之后应有的状态: 各插件开关, 首次欢迎, 可撤销的操作.
phases.states = function () {
    var enabled = {};
    AJ6.packages.forEach(function (name) { enabled[name] = enabledOf(name); });
    result.data.enabled = enabled;
    result.data.welcomeDone = String(keys.MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.get()) === 'true';
    result.data.lastOperation = lastOperation();
};

// The unattended entry called from the uid of AutoJs6, an ordinary app: refused (R2). zh-CN: 以 AutoJs6 (普通应用) 的 uid 调用, 应被拒绝.
phases.reject = function () {
    var uri = android.net.Uri.parse('content://' + app.getPackageName() + '.companion');
    var outcome;
    try {
        var bundle = app.getContentResolver().call(uri, 'info', null, null);
        outcome = 'ACCEPTED';
    } catch (e) {
        var error = e.javaException || e.rhinoException || e;
        outcome = String(error.getClass ? error.getClass().getName() : error);
    }
    result.data.uid = android.os.Process.myUid();
    result.data.outcome = outcome;
    check('app-refused', outcome === 'java.lang.SecurityException', 'uid ' + android.os.Process.myUid() + ': ' + outcome);
};

try {
    phases[AJ6.phase]();
} catch (e) {
    check('phase-' + AJ6.phase, false, String(e).substring(0, 200));
}
files.write(new java.io.File(OUT_DIR, 'result-' + AJ6.phase + '.json').getPath(), JSON.stringify(result));
