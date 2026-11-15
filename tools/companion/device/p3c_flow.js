// Device side of tools/companion/p3c_device_check.py (docs/companion/ROADMAP.md P3.2, P3.3, P3.6 - P3.8). The Python side
// prepends "var AJ6 = {...};" (phase and parameters). The script drives the page "Apply companion pack" through its view
// models, the way its buttons do (CompanionPackApplyModel, CompanionApplyFlowModel), reads the texts of the page from
// its views, and writes one JSON result into files/companion-p3c/result-<phase>.json of the host. Nothing is tapped:
// the system install confirmations, the permission requests and the grant of Shizuku are left to a person. No value of
// a setting and no password is written to the result or the log (R4); settings are compared by digests only.
// zh-CN: p3c_device_check.py 的设备端 (ROADMAP P3.2, P3.3, P3.6 - P3.8). 按页面按钮的方式经视图模型驱动 "应用伴生包", 从页面视图读取文字, 结果写入宿主
// files/companion-p3c/result-<phase>.json. 不代点任何界面; 系统安装确认, 权限申请与 Shizuku 授权由人操作. 结果与日志不含设置值与口令 (R4), 设置只比较摘要.

var app = context.getApplicationContext();
var R = Packages.org.autojs.autojs6.R;
var companion = Packages.org.autojs.autojs.core.companion;
var applyPkg = Packages.org.autojs.autojs.ui.companion.apply;
var exportPkg = Packages.org.autojs.autojs.ui.companion.export;
var transfer = Packages.org.autojs.autojs.ui.settings.transfer;
var pref = Packages.org.autojs.autojs.core.pref;
var archive = pref.archive;
var OUT_DIR = new java.io.File(app.getFilesDir(), 'companion-p3c');
OUT_DIR.mkdirs();
var APPLY_ACTIVITY = 'org.autojs.autojs.ui.companion.apply.CompanionPackApplyActivity';
var result = { phase: AJ6.phase, checks: [], data: {} };

function check(name, ok, detail) {
    result.checks.push({ name: name, ok: !!ok, detail: detail == null ? '' : String(detail) });
}

function each(list, fn) {
    for (var i = 0; i < list.size(); i++) fn(list.get(i), i);
}

function listOf(list, fn) {
    var out = [];
    if (list != null) each(list, function (v, i) { out.push(fn ? fn(v, i) : v); });
    return out;
}

function classOf(name) {
    return java.lang.Class.forName(name, true, app.getClassLoader());
}

function waitFor(what, timeoutMs, fn) {
    var end = Date.now() + timeoutMs;
    while (Date.now() < end) {
        var value = fn();
        if (value) return value;
        sleep(250);
    }
    throw new Error('timed out waiting for ' + what);
}

function onUi(fn) {
    var latch = new java.util.concurrent.CountDownLatch(1);
    var box = {};
    new android.os.Handler(android.os.Looper.getMainLooper()).post(new java.lang.Runnable({
        run: function () {
            try {
                box.value = fn();
            } catch (e) {
                box.error = e;
            } finally {
                latch.countDown();
            }
        },
    }));
    if (!latch.await(30, java.util.concurrent.TimeUnit.SECONDS)) throw new Error('main thread did not run the call');
    if (box.error) throw box.error;
    return box.value;
}

function sha256(bytes) {
    var digest = java.security.MessageDigest.getInstance('SHA-256');
    var hash = digest.digest(bytes);
    var hex = '';
    for (var i = 0; i < hash.length; i++) hex += ('0' + (hash[i] & 0xff).toString(16)).slice(-2);
    return hex;
}

function textDigest(text) {
    return sha256(new java.lang.String(String(text)).getBytes('UTF-8'));
}

function fileDigest(file) {
    return file.isFile() ? sha256(java.nio.file.Files.readAllBytes(file.toPath())) : null;
}

/* The page and its models. zh-CN: 页面与视图模型. */

function applyActivity() {
    var a = runtime.app.getCurrentActivity();
    return a != null && String(a.getClass().getName()) == APPLY_ACTIVITY && !a.isFinishing() ? a : null;
}

function models() {
    var act = waitFor('the page "Apply companion pack"', 30000, applyActivity);
    return onUi(function () {
        var provider = new Packages.androidx.lifecycle.ViewModelProvider(act);
        return {
            act: act,
            model: provider.get(classOf('org.autojs.autojs.ui.companion.apply.CompanionPackApplyModel')),
            flow: provider.get(classOf('org.autojs.autojs.ui.companion.apply.CompanionApplyFlowModel')),
        };
    });
}

function stateOf(flow) {
    var s = flow.getState().getValue();
    return s == null ? 'Overview' : String(s.getClass().getSimpleName());
}

function viewOf(flow) {
    var s = flow.getState().getValue();
    return s == null ? null : applyPkg.CompanionApplyFlowModel.Companion.viewOf(s);
}

function waitState(m, names, timeoutMs) {
    return waitFor('state ' + names.join('/'), timeoutMs, function () {
        var name = stateOf(m.flow);
        if (name == 'Failed') throw new Error('the flow failed: ' + m.flow.getState().getValue().getMessage());
        return names.indexOf(name) >= 0 ? name : null;
    });
}

function choicesOf(view) {
    var json = JSON.parse(String(view.getChoices().toText()));
    var settings = json.settings;
    json.settings = settings == null ? null : { selected: (settings.selected || []).length, plugins: (settings.plugins || []).length, password: settings.password != null };
    return json;
}

function summary(view) {
    var plan = view.getPlan();
    var facts = view.getFacts();
    var installer = facts.getInstaller();
    var settings = view.getSettings();
    return {
        plugins: listOf(plan.getPlugins(), function (p) {
            return {
                pkg: String(p.getPackageName()), action: String(p.getAction().name()), reason: String(p.getReason().name()),
                target: p.getTarget() == null ? null : String(p.getTarget().getVersionName()),
                latest: p.getLatest() == null ? null : String(p.getLatest().getVersionName()),
                replacement: p.getReplacement() == null ? null : String(p.getReplacement()),
            };
        }),
        installs: plan.getInstalls().size(),
        confirmations: plan.getSystemConfirmations(),
        settings: String(plan.getSettings().getAction().name()),
        settingsState: settings == null ? null : { selected: settings.getState().getSelected().size(), plugins: settings.getState().getSelectedPlugins().size() },
        permissions: { included: plan.getPermissions().getIncluded(), preselect: listOf(plan.getPermissions().getPreselect(), String), a11y: plan.getPermissions().getAccessibilityService() },
        files: listOf(plan.getFiles(), function (f) { return { path: String(f.getPath()), action: String(f.getAction().name()) }; }),
        choices: choicesOf(view),
        cacheNeeded: Number(view.getCacheNeeded()),
        cacheFree: Number(facts.getCacheFreeBytes()),
        cacheEnough: view.getCacheEnough(),
        hasWork: view.getHasWork(),
        indexBusy: view.getIndexBusy(),
        indexFailure: view.getIndexFailure() != null,
        installer: {
            installed: installer.getInstalled(), available: installer.getAvailable(), privileged: installer.getPrivileged(),
            usable: listOf(installer.getAuthorizers()).filter(function (a) { return a.getUsable(); }).map(function (a) { return String(a.getName()); }),
            authorizers: listOf(installer.getAuthorizers(), function (a) { return String(a.getName()) + ':' + (a.getAvailable() ? 'a' : '-') + (a.getRunning() ? 'r' : '-') + (a.getGranted() ? 'g' : '-'); }),
        },
    };
}

/** The texts of the content of the page and its buttons. zh-CN: 页面内容与按钮的文字. */
function screen(act) {
    return onUi(function () {
        var texts = [];
        function walk(v) {
            if (v.getVisibility() != android.view.View.VISIBLE) return;
            if (v instanceof android.widget.TextView && v.getText() != null && String(v.getText()).length > 0) texts.push(String(v.getText()));
            if (v instanceof android.view.ViewGroup) for (var i = 0; i < v.getChildCount(); i++) walk(v.getChildAt(i));
        }
        walk(act.findViewById(R.id.companion_content));
        function button(id) {
            var b = act.findViewById(id);
            return b.getVisibility() == android.view.View.VISIBLE ? { text: String(b.getText()), enabled: b.isEnabled() } : null;
        }
        return {
            texts: texts,
            neutral: button(R.id.companion_button_neutral),
            negative: button(R.id.companion_button_negative),
            positive: button(R.id.companion_button_positive),
        };
    });
}

function hasText(shown, text) {
    return shown.texts.some(function (t) { return t.indexOf(text) >= 0; });
}

function str(res) {
    var args = Array.prototype.slice.call(arguments, 1);
    return String(app.getString.apply(app, [res].concat(args.map(function (a) { return typeof a === 'number' ? java.lang.Integer.valueOf(a) : a; }))));
}

function fn1(f) {
    return new Packages.kotlin.jvm.functions.Function1({ invoke: f });
}

function updateChoices(m, change) {
    onUi(function () {
        m.flow.update(fn1(function (c) {
            var json = JSON.parse(String(c.toText()));
            change(json);
            return applyPkg.CompanionApplyChoices.fromText(JSON.stringify(json));
        }));
    });
}

/* Phases. zh-CN: 各阶段. */

function openPhase() {
    var file = new java.io.File(AJ6.pack);
    check('pack-present', file.isFile(), file.length() + ' bytes');
    if (applyActivity() == null) {
        var intent = applyPkg.CompanionPackApplyActivity.intent(app, file);
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        app.startActivity(intent);
    }
    var m = models();
    var passed = waitFor('the integrity check', 120000, function () {
        var page = m.model.getPage().getValue();
        if (page == null) return null;
        var name = String(page.getClass().getSimpleName());
        if (name == 'Failed') throw new Error('the pack failed: ' + page.getFailure().getCode());
        return name == 'Overview' && String(page.getCheck().getClass().getSimpleName()) == 'Passed' ? page : null;
    });
    check('overview-passed', true);
    if (AJ6.restart && stateOf(m.flow) != 'Overview') onUi(function () { m.flow.close(); });
    check('continue-offered', screen(m.act).positive != null);
    if (stateOf(m.flow) == 'Overview') {
        var verified = passed.getCheck().getVerified();
        onUi(function () { m.flow.start(passed.getSource(), passed.getDescription().getName(), verified.getManifest(), verified.getSettingsArchive(), null); });
    }
    waitState(m, ['Select', 'Confirm'], 60000);
    result.data.select = summary(viewOf(m.flow));
    check('select-shown', stateOf(m.flow) == 'Select', stateOf(m.flow));
}

function selectPhase() {
    var m = models();
    waitState(m, ['Select'], 30000);
    var before = summary(viewOf(m.flow));
    result.data.before = before;

    onUi(function () { m.flow.setUseLatest(true); });
    waitFor('the plugin index', 60000, function () { var v = viewOf(m.flow); return v != null && !v.getIndexBusy(); });
    var latest = summary(viewOf(m.flow));
    result.data.latest = latest;
    var changed = latest.plugins.filter(function (p, i) { return p.action != before.plugins[i].action || p.reason != before.plugins[i].reason || p.target != before.plugins[i].target; });
    if (latest.indexFailure) {
        check('use-latest-index', latest.choices.useLatest === false, 'index unavailable: switch stays off, versions of the pack kept');
    } else {
        check('use-latest-on', latest.choices.useLatest === true);
        check('use-latest-changes-plan', changed.length > 0 && changed.every(function (p) { return p.reason == 'LATEST'; }),
            changed.map(function (p) { return p.pkg.replace(/^.*\.plugin\./, '') + ' ' + p.reason + ' ' + p.target; }).join(', '));
    }
    onUi(function () { m.flow.setUseLatest(false); });
    waitFor('the switch off', 10000, function () { var v = viewOf(m.flow); return v != null && !v.getChoices().getUseLatest(); });
    var off = summary(viewOf(m.flow));
    // The index fetched meanwhile may add "newer version available" (latest); the plan itself is what must come back.
    function planOf(s) { return JSON.stringify(s.plugins.map(function (p) { return [p.pkg, p.action, p.reason, p.target]; })); }
    check('use-latest-off-restores', planOf(off) == planOf(before), off.plugins.filter(function (p) { return p.latest != null; }).length + ' with a newer version known');

    if (AJ6.exclude) {
        updateChoices(m, function (c) { c.excludedPlugins = [AJ6.exclude]; });
        var excluded = summary(viewOf(m.flow));
        var row = excluded.plugins.filter(function (p) { return p.pkg == AJ6.exclude; })[0];
        check('exclude-plugin', row && row.action == 'EXCLUDED' && excluded.installs == before.installs - 1, row ? row.action + ', installs ' + excluded.installs : 'no row');
    }
    if (AJ6.policy) {
        updateChoices(m, function (c) { c.filePolicy = AJ6.policy; });
        check('file-policy', summary(viewOf(m.flow)).choices.filePolicy == AJ6.policy);
    }
    var shown = screen(m.act);
    check('select-texts', hasText(shown, str(R.string.companion_pack_apply_use_latest)) && shown.positive != null && shown.positive.enabled,
        shown.texts.length + ' texts, next ' + (shown.positive && shown.positive.enabled));
    result.data.choices = summary(viewOf(m.flow)).choices;
}

function restorePhase() {
    var m = models();
    var name = waitState(m, ['Select', 'Confirm'], 120000);
    var now = summary(viewOf(m.flow)).choices;
    result.data.choices = now;
    var expected = AJ6.expectChoices;
    var same = ['page', 'useLatest', 'filePolicy', 'excludedPlugins', 'settingsOn', 'permissionsOn', 'filesOn'].every(function (k) {
        return JSON.stringify(now[k]) == JSON.stringify(expected[k]);
    });
    check('choices-restored', same, name + ', excluded ' + now.excludedPlugins.length + ', policy ' + now.filePolicy);
}

function passwordPhase() {
    var m = models();
    waitState(m, ['Select'], 30000);
    var view = viewOf(m.flow);
    var settings = view.getSettings();
    check('settings-readable', settings != null);
    if (settings == null) return;
    var inspection = settings.getInspection();
    var sealedBefore = inspection.getPassword().size() + inspection.getPasswordPlugins().size();
    var state = JSON.parse(String(settings.getState().toText()));
    var token = transfer.SettingsPasswords.INSTANCE.remember(archive.SettingsPassword.of(AJ6.password));
    state.password = String(token);
    state.selected = listOf(inspection.getManifest().getCategories(), function (c) { return String(c.getId()); });
    state.plugins = listOf(inspection.getManifest().getPlugins(), function (p) { return String(p.getId()); });
    onUi(function () { m.flow.updateSettings(transfer.SettingsWizardState.fromText(JSON.stringify(state))); });
    var after = waitFor('the settings with the password', 30000, function () {
        var s = viewOf(m.flow).getSettings();
        return s != null && String(s.getState().getPassword()) == String(token) ? s : null;
    });
    var unlockedPlugins = listOf(after.getInspection().getPasswordPlugins()).length;
    check('password-opens', sealedBefore > 0, sealedBefore + ' sealed parts, selected ' + after.getState().getSelected().size() + ' categories and '
        + after.getState().getSelectedPlugins().size() + ' plugins');
    result.data.settings = { sealed: sealedBefore, selected: after.getState().getSelected().size(), plugins: after.getState().getSelectedPlugins().size(), passwordPlugins: unlockedPlugins };
}

function confirmPhase() {
    var m = models();
    if (waitState(m, ['Select', 'Confirm'], 30000) == 'Confirm') {
        // From the selection again, so the install capability is probed now.
        onUi(function () { m.flow.backToSelect(); });
        waitState(m, ['Select'], 30000);
    }
    onUi(function () { m.flow.toConfirm(); });
    waitState(m, ['Confirm'], 30000);
    sleep(500);
    var view = viewOf(m.flow);
    var s = summary(view);
    result.data.confirm = s;
    var shown = screen(m.act);
    var n = s.confirmations;
    var labels = { shizuku: 'Shizuku', root: 'Root', dhizuku: 'Dhizuku' };
    var silent = Object.keys(labels).map(function (k) { return str(R.string.companion_pack_apply_install_silent, s.installs, labels[k]); });
    var noPrivilege = str(R.string.companion_pack_apply_install_confirm_no_privilege, n);
    var system = str(R.string.companion_pack_apply_install_confirm_system, n);
    var tips = [str(s.installer.installed ? R.string.companion_pack_apply_tip_authorize : R.string.companion_pack_apply_tip_installer), str(R.string.companion_pack_apply_tip_adb)];
    var has = {
        silent: silent.some(function (t) { return hasText(shown, t); }),
        noPrivilege: hasText(shown, noPrivilege),
        system: hasText(shown, system),
        tips: tips.every(function (t) { return hasText(shown, t); }),
        cache: hasText(shown, str(R.string.companion_pack_apply_cache_needed)) && hasText(shown, android.text.format.Formatter.formatFileSize(app, s.cacheNeeded)),
    };
    result.data.shown = has;
    var expect = AJ6.expect;
    var ok = expect == 'privileged' ? has.silent && !has.noPrivilege && !has.system && !has.tips
        : expect == 'installer' ? has.noPrivilege && !has.silent && !has.system && has.tips
            : has.system && !has.silent && !has.noPrivilege && has.tips;
    check('install-text-' + expect, ok, s.installs + ' installs, ' + n + ' confirmations; shown ' + JSON.stringify(has) + '; facts ' + JSON.stringify(s.installer));
    check('cache-shown', has.cache, 'needed ' + s.cacheNeeded + ', free ' + s.cacheFree);
    check('apply-enabled-by-cache', shown.positive != null && shown.positive.enabled == (s.cacheEnough && s.hasWork), 'enough ' + s.cacheEnough);
}

function resultOf(r) {
    var settings = r.getSettings();
    var outcome = settings.getReport();
    return {
        cancelled: r.getCancelled(), clean: r.getClean(), retryable: r.getRetryable(),
        plugins: listOf(r.getPlugins(), function (p) {
            return {
                pkg: String(p.getStep().getPackageName()), outcome: String(p.getOutcome().name()), detail: p.getDetail() == null ? null : String(p.getDetail()),
                ready: p.getReady() == null ? null : String(p.getReady()) == 'true', enabled: p.getEnabled() == null ? null : String(p.getEnabled()) == 'true',
            };
        }),
        updates: listOf(r.getUpdates(), function (p) { return String(p.getStep().getPackageName()); }),
        permissions: {
            state: String(r.getPermissions().getState().name()), entries: r.getPermissions().getEntries().size(),
            missing: listOf(r.getPermissions().getMissing(), function (p) { return String(p.getId()); }), a11y: String(r.getPermissions().getAccessibility().name()),
        },
        settings: {
            state: String(settings.getState().name()), detail: settings.getDetail() == null ? null : String(settings.getDetail()),
            categories: outcome == null ? null : outcome.getCategories(), written: outcome == null ? null : outcome.getWritten(),
            changed: outcome == null ? null : outcome.getChanged(), plugins: outcome == null ? null : outcome.getPlugins().size(),
            restartNeeded: outcome == null ? null : outcome.getRestartNeeded(), failedEffects: outcome == null ? null : outcome.getFailedEffects().size(),
        },
        files: listOf(r.getFiles(), function (f) {
            return { path: String(f.getPath()), outcome: String(f.getOutcome().name()), failure: f.getFailure() == null ? null : String(f.getFailure().name()), trashId: f.getTrashId() == null ? null : String(f.getTrashId()) };
        }),
    };
}

function runToResult(m) {
    var cancelAt = AJ6.cancelAfterPlugins;
    var cancelled = false;
    var started = Date.now();
    waitFor('the result', (AJ6.timeout || 600) * 1000, function () {
        var s = m.flow.getState().getValue();
        var name = stateOf(m.flow);
        if (name == 'Failed') throw new Error('the flow failed: ' + s.getMessage());
        if (name == 'Running' && cancelAt != null && !cancelled) {
            var p = s.getProgress().get(companion.CompanionApplyEngine.Section.PLUGINS);
            if (p != null && p.getDone() >= cancelAt) {
                onUi(function () { m.flow.cancel(); });
                cancelled = true;
                result.data.cancelledAt = { section: 'PLUGINS', done: p.getDone(), total: p.getTotal() };
            }
        }
        return name == 'Result';
    });
    result.data.seconds = Math.round((Date.now() - started) / 1000);
    var r = resultOf(m.flow.getState().getValue().getResult());
    result.data.result = r;
    sleep(500);
    var shown = screen(m.act);
    result.data.resultTexts = {
        again: shown.neutral != null && shown.neutral.text == str(R.string.companion_pack_apply_again),
        undo: hasText(shown, str(R.string.companion_pack_apply_section_undo)),
        done: shown.positive != null && shown.positive.text == str(R.string.text_done),
    };
    check('again-offered-when-retryable', result.data.resultTexts.again == r.retryable, 'retryable ' + r.retryable);
    return r;
}

/**
 * Presses "Cancel remaining" of the installer's progress dialog once [n] of the plugins to install are installed, as a
 * person stopping a long installation would (the page's own "Stop" is behind that dialog meanwhile). The button is found
 * among the windows of this process (WindowInspector, API 29+) by its text; nothing outside the host is touched.
 * zh-CN: 待装插件中有 [n] 个装好后, 按安装器进度对话框的 "取消其余", 如同用户中途停止较长的安装 (此时页面自己的 "停止" 在对话框之后).
 * 按文字在本进程的窗口中 (WindowInspector, API 29+) 找该按钮; 不触碰宿主之外的任何界面.
 */
function stopInstallerAfter(m, plan, n) {
    var pm = app.getPackageManager();
    var names = plan.plugins.filter(function (p) { return p.action == 'INSTALL' || p.action == 'DOWNLOAD'; }).map(function (p) { return p.pkg; });
    var label = str(R.string.text_plugin_install_wizard_cancel_remaining);
    function installed() {
        return names.filter(function (name) {
            try { pm.getPackageInfo(name, 0); return true; } catch (e) { return false; }
        }).length;
    }
    function findButton() {
        var found = null;
        var roots = android.view.inspector.WindowInspector.getGlobalWindowViews();
        for (var i = 0; i < roots.size() && found == null; i++) {
            (function walk(v) {
                if (found != null) return;
                if (v instanceof android.widget.TextView && String(v.getText()) == label && v.isShown() && v.isEnabled()) found = v;
                if (v instanceof android.view.ViewGroup) for (var j = 0; j < v.getChildCount(); j++) walk(v.getChildAt(j));
            })(roots.get(i));
        }
        return found;
    }
    var end = Date.now() + (AJ6.timeout || 600) * 1000;
    while (Date.now() < end && stateOf(m.flow) == 'Running') {
        var count = installed();
        if (count >= n) {
            var pressed = onUi(function () { var b = findButton(); return b != null && b.performClick(); });
            result.data.stoppedInInstaller = { installed: count, of: names.length, pressed: String(pressed) == 'true' };
            return;
        }
        sleep(100);
    }
    result.data.stoppedInInstaller = { installed: installed(), of: names.length, pressed: false };
}

function applyPhase() {
    var m = models();
    if (waitState(m, ['Select', 'Confirm'], 30000) == 'Confirm') {
        // From the selection again, so the plan sees the files made since (files-setup).
        // zh-CN: 先回到选择页, 让计划看到此后 (files-setup) 新建的文件.
        onUi(function () { m.flow.backToSelect(); });
        waitState(m, ['Select'], 30000);
    }
    if (AJ6.policy) {
        updateChoices(m, function (c) { c.filePolicy = AJ6.policy; });
        check('file-policy', summary(viewOf(m.flow)).choices.filePolicy == AJ6.policy);
    }
    onUi(function () { m.flow.toConfirm(); });
    waitState(m, ['Confirm'], 30000);
    result.data.plan = summary(viewOf(m.flow));
    onUi(function () { m.flow.apply(); });
    waitState(m, ['Running', 'Result'], 30000);
    if (AJ6.stopInstallerAfter != null) stopInstallerAfter(m, result.data.plan, AJ6.stopInstallerAfter);
    runToResult(m);
}

function againPhase() {
    var m = models();
    waitState(m, ['Result'], 30000);
    onUi(function () { m.flow.applyAgain(); });
    waitState(m, ['Select'], 60000);
    result.data.plan = summary(viewOf(m.flow));
    onUi(function () { m.flow.toConfirm(); });
    waitState(m, ['Confirm'], 30000);
    onUi(function () { m.flow.apply(); });
    waitState(m, ['Running', 'Result'], 30000);
    runToResult(m);
}

/* Files (P3.7) and the trash. zh-CN: 文件与回收站. */

function workingDirectory() {
    return exportPkg.CompanionExportSources.workingDirectory().getFile();
}

function writeText(file, text) {
    file.getParentFile().mkdirs();
    java.nio.file.Files.write(file.toPath(), new java.lang.String(text).getBytes('UTF-8'));
}

function filesSetupPhase() {
    var root = workingDirectory();
    var made = {};
    (AJ6.conflicts || []).forEach(function (path) {
        var file = new java.io.File(root, path);
        writeText(file, 'p3c old content of ' + path + ' ' + java.util.UUID.randomUUID());
        made[path] = fileDigest(file);
    });
    result.data.made = made;
    check('conflicts-made', Object.keys(made).length == (AJ6.conflicts || []).length, Object.keys(made).length + ' files');
}

function filesCheckPhase() {
    var root = workingDirectory();
    var repository = new Packages.org.autojs.autojs.storage.history.TrashRepository(app);
    var out = {};
    Object.keys(AJ6.files || {}).forEach(function (path) {
        var info = AJ6.files[path];
        var file = new java.io.File(root, path);
        var entry = { digest: fileDigest(file) };
        if (info.trashId) {
            var item = repository.findTrashItem(info.trashId);
            entry.trashPath = item == null ? null : String(item.getOriginalPath());
            entry.trashDigest = item == null ? null : fileDigest(repository.blobFileOf(item));
        }
        out[path] = entry;
    });
    result.data.files = out;
}

/* Settings digests (R4: digests only). zh-CN: 设置摘要 (R4: 只有摘要). */

function readerOf(file, password) {
    var opener = new Packages.kotlin.jvm.functions.Function0({ invoke: function () { return new java.io.FileInputStream(file); } });
    return new archive.SettingsArchiveReader(opener, archive.SettingsArchive.MAX_BYTES, archive.AndroidSettingsKeys.device(app), password);
}

/**
 * The digest of each leaf of a JSON document by its path (names only leave the device, never values; R4), or null when
 * the text is not JSON.
 * zh-CN: JSON 文档每个叶子按路径的摘要 (离开设备的只有名称, 不含值; R4); 文本不是 JSON 时为 null.
 */
function pathDigests(text) {
    var doc;
    try {
        doc = JSON.parse(text);
    } catch (e) {
        return null;
    }
    var out = {};
    (function walk(v, path) {
        if (v !== null && typeof v === 'object') {
            var keys = Object.keys(v);
            if (keys.length == 0) out[path] = textDigest(JSON.stringify(v));
            keys.forEach(function (k) { walk(v[k], path + '/' + k); });
        } else {
            out[path] = textDigest(JSON.stringify(v));
        }
    })(doc, '');
    return out;
}

function digestsOf(file, password) {
    var reader = readerOf(file, password);
    var manifest = reader.manifest();
    var codec = archive.SettingsSnapshotCodec.INSTANCE;
    var out = { categories: {}, sealed: {}, plugins: {}, locked: [] };
    each(manifest.getCategories(), function (entry) {
        var id = String(entry.getId());
        if (reader.isLocked(id)) {
            out.locked.push(id);
            return;
        }
        var category = reader.category(id).getCategory();
        if (entry.getSensitive()) {
            out.sealed[id] = textDigest(codec.categoryText(category));
            return;
        }
        var keys = {};
        category.getStores().entrySet().forEach(function (store) {
            store.getValue().entrySet().forEach(function (e) {
                keys[store.getKey() + ':' + e.getKey()] = textDigest(pref.SettingsJson.stringify(codec.encodeValue(e.getValue())));
            });
        });
        out.categories[id] = keys;
    });
    each(manifest.getPlugins(), function (entry) {
        var id = String(entry.getId());
        if (reader.isPluginLocked(id)) {
            out.locked.push(id);
            return;
        }
        var text = String(reader.plugin(id));
        out.plugins[id] = { digest: textDigest(text), sensitive: entry.getSensitive(), paths: pathDigests(text) };
    });
    return out;
}

function digestPhase() {
    var password = AJ6.password ? archive.SettingsPassword.of(AJ6.password) : null;
    var file;
    if (AJ6.archive) {
        file = new java.io.File(AJ6.archive);
    } else {
        file = new java.io.File(OUT_DIR, 'digest-archive.zip');
        var state = transfer.SettingsWizardState.fromText(JSON.stringify({ kind: 'export', step: 'pick_categories', selected: AJ6.categories, plugins: AJ6.plugins }));
        exportPkg.CompanionPackExportWizard.writeSettingsArchive(app, file, state, password);
    }
    try {
        result.data.digests = digestsOf(file, password);
        check('digests-read', result.data.digests.locked.length == 0, Object.keys(result.data.digests.categories).length + ' categories, '
            + Object.keys(result.data.digests.sealed).length + ' sealed, ' + Object.keys(result.data.digests.plugins).length + ' plugins, locked ' + result.data.digests.locked.length);
    } finally {
        if (!AJ6.archive) file.delete();
    }
}

/* The sample pack (on the source device). zh-CN: 样本包 (在源设备上). */

function exportPhase() {
    var sources = exportPkg.CompanionExportSources;
    var exporter = exportPkg.CompanionPackExporter;
    var facts = new exportPkg.CompanionExportFacts(sources.installedPlugins(app), sources.hostApk(app), sources.permissionRows(app), sources.accessibilityEnabled(app));
    var offered = {};
    each(facts.getPlugins().getPlugins(), function (p) { offered[String(p.getPackageName())] = p.getEmbeddable(); });
    var missing = AJ6.embed.filter(function (n) { return offered[n] !== true; });
    check('export-plugins-embeddable', missing.length == 0, missing.length ? 'not embeddable: ' + missing.join(', ') : AJ6.embed.length + ' plugins');
    if (missing.length) return;

    var settingsState = transfer.SettingsWizardState.fromText(JSON.stringify({ kind: 'export', step: 'pick_categories', selected: AJ6.categories, plugins: AJ6.plugins }));
    var cacheDir = exportPkg.CompanionPackExportFragment.Companion.cacheDir(app);
    var settingsFile = new java.io.File(cacheDir, 'settings.zip');
    var part = exportPkg.CompanionPackExportWizard.writeSettingsArchive(app, settingsFile, settingsState, archive.SettingsPassword.of(AJ6.password));
    check('export-settings', settingsFile.length() > 0 && part.getSealed() && part.getPasswordSlot(), part.getCategories() + ' categories, ' + part.getPlugins() + ' plugins, sealed ' + part.getSealed());

    var root = sources.workingDirectory();
    var fixture = new java.io.File(root.getFile(), AJ6.fixture);
    Object.keys(AJ6.fixtureFiles).forEach(function (path) { writeText(new java.io.File(fixture, path), AJ6.fixtureFiles[path]); });
    var resolved = companion.CompanionFileSelection.INSTANCE.resolve(root, java.util.Collections.singletonList(AJ6.fixture), companion.CompanionFileSelection.MAX_FILES, companion.CompanionFileSelection.MAX_LISTED_BYTES);
    var permissionIds = listOf(companion.CompanionPermissionCollector.INSTANCE.preselect(facts.getPermissionRows()), String);
    var state = exportPkg.CompanionPackExportState.fromText(JSON.stringify({
        step: 'write',
        plugins: AJ6.embed.map(function (n) { return [n, 'embed']; }),
        settings: JSON.parse(String(settingsState.toText())),
        settingsPart: JSON.parse(String(pref.SettingsJson.stringify(part.toJson()))),
        permissions: permissionIds,
        accessibility: Boolean(facts.getAccessibility()),
        files: [AJ6.fixture],
        filesCount: Number(resolved.getCount()),
        filesBytes: Number(resolved.getBytes()),
        includeHost: false,
        name: 'p3c sample',
    }));
    var created = java.time.OffsetDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx"));
    var draft = exporter.draft(state, facts, created, sources.device(), resolved);
    var estimate = facts.estimate(state);
    var target = new java.io.File(AJ6.pack);
    target.getParentFile().mkdirs();
    target.delete();
    var progress = new companion.CompanionPackProgress({ isCancelled: function () { return false; }, onProgress: function () {} });
    var outcome = exporter.write(app, android.net.Uri.fromFile(target), draft, estimate, progress, new Packages.kotlin.jvm.functions.Function0({ invoke: function () { return true; } }));
    var ok = outcome instanceof exporter.Outcome.Written;
    check('export-pack', ok, ok ? outcome.getBytes() + ' bytes, ' + permissionIds.length + ' permissions, ' + resolved.getCount() + ' files' : 'failed ' + outcome.getFailure());
    result.data.pack = { bytes: ok ? Number(outcome.getBytes()) : 0, permissions: permissionIds };
}

function authorizePhase() {
    var m = models();
    if (waitState(m, ['Select', 'Confirm'], 30000) == 'Select') {
        onUi(function () { m.flow.toConfirm(); });
        waitState(m, ['Confirm'], 30000);
    }
    var shown = screen(m.act);
    var label = { shizuku: 'Shizuku', root: 'Root', dhizuku: 'Dhizuku' }[AJ6.authorizer];
    check('authorize-offered', hasText(shown, str(R.string.companion_pack_apply_authorize, label)), label);
    var answer = null;
    onUi(function () {
        m.flow.requestAuthorizer(AJ6.authorizer, new Packages.kotlin.jvm.functions.Function2({
            invoke: function (granted, failure) {
                answer = { granted: String(granted) == 'true', failure: failure == null ? null : String(failure) };
                return Packages.kotlin.Unit.INSTANCE;
            },
        }));
    });
    waitFor('the answer of ' + label, (AJ6.timeout || 300) * 1000, function () { return answer != null; });
    sleep(1000);
    var after = summary(viewOf(m.flow));
    check('authorize-granted', answer.granted && after.installer.privileged, JSON.stringify(answer) + ', ' + JSON.stringify(after.installer.authorizers));
}

function textsPhase() {
    var m = models();
    var view = viewOf(m.flow);
    result.data.state = stateOf(m.flow);
    result.data.texts = screen(m.act).texts;
    if (view != null && view.getSettings() != null) {
        var inspection = view.getSettings().getInspection();
        result.data.settings = { password: view.getSettings().getState().getPassword() != null, passwordCategories: inspection.getPassword().size(), passwordPlugins: inspection.getPasswordPlugins().size(), locked: inspection.getLocked().size(), lockedPlugins: inspection.getLockedPlugins().size() };
    }
}

try {
    ({
        texts: textsPhase, authorize: authorizePhase,
        open: openPhase, select: selectPhase, restore: restorePhase, password: passwordPhase, confirm: confirmPhase, apply: applyPhase,
        again: againPhase, 'files-setup': filesSetupPhase, 'files-check': filesCheckPhase, digest: digestPhase, export: exportPhase,
    })[AJ6.phase]();
} catch (e) {
    check('phase-' + AJ6.phase, false, 'threw ' + (e.javaException || e));
} finally {
    files.write(new java.io.File(OUT_DIR, 'result-' + AJ6.phase + '.json').getPath(), JSON.stringify(result));
    console.log('AJ6P3C done ' + AJ6.phase);
}
