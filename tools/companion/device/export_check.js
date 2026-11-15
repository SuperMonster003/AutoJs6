// Device checks of the export of a companion pack (docs/companion/ROADMAP.md P2.1 / P2.2 / P2.3 / P2.5), run inside
// AutoJs6 by tools/companion/device_export_check.py, which prepends the configuration (PHASES, DEVICE_DIR, FIXTURE).
//   plugins      P2.1: the plugins CompanionExportSources offers and leaves out, one line each, for the comparison with
//                pm / dumpsys on the computer.
//   permissions  P2.2: the 13 rows of the permission wizard as the export reads them, compared with the helpers of the
//                drawer switches; the accessibility service as enabled and as running.
//   files        P2.3: a project folder made in the working directory (FIXTURE, with dot entries) resolved as the files
//                step resolves a ticked folder: count and bytes; the folder is removed afterwards.
//   export       P2.5: the pack of 3 embedded plugins + 1 manifest-only + a settings archive (non-sensitive categories)
//                + the permission profile + the project folder, written by CompanionPackExporter.write into DEVICE_DIR
//                for pack_inspect.py; then a write cancelled midway and one refused for space, each of which must leave
//                no document; the settings archive in the cache is deleted.
// Lines carry package names, ids and numbers only, never a setting value (R4).
// zh-CN: 伴生包导出的设备检查 (ROADMAP P2.1 / P2.2 / P2.3 / P2.5), 由 tools/companion/device_export_check.py 在前面加上配置后在 AutoJs6 内运行.
// plugins 输出导出提供与排除的插件; permissions 比较权限向导 13 行与抽屉开关所用的检查; files 在工作目录建项目文件夹 (含点开头的条目) 并按文件步骤
// 解析勾选的文件夹; export 写出 3 内嵌 + 1 仅清单 + 设置归档 + 权限配置 + 项目文件夹的伴生包, 再验证中途取消与空间不足都不留下文档. 只输出包名, id 与
// 数字, 不输出设置值 (R4).

var MARK = 'AJ6CMP';
var RESULT_FILE = files.join(files.cwd(), 'aj6cmp-result.txt');
var resultLines = [];

function out(line) {
    console.log(MARK + ' ' + line);
    resultLines.push(line);
}

function check(name, ok, detail) {
    out((ok ? 'PASS ' : 'FAIL ') + name + (detail ? ' ' + detail : ''));
}

var companion = Packages.org.autojs.autojs.core.companion;
var exportPkg = Packages.org.autojs.autojs.ui.companion.export;
var sources = exportPkg.CompanionExportSources;
var exporter = exportPkg.CompanionPackExporter;
var permission = Packages.org.autojs.autojs.permission;
var app = context.getApplicationContext();

function each(list, fn) {
    for (var i = 0; i < list.size(); i++) fn(list.get(i), i);
}

function fn0(f) {
    return new Packages.kotlin.jvm.functions.Function0({ invoke: f });
}

function progressOf(cancelWhen) {
    var state = { calls: 0, done: 0, total: 0 };
    state.progress = new companion.CompanionPackProgress({
        isCancelled: function () {
            return cancelWhen(state);
        },
        onProgress: function (done, total) {
            state.calls++;
            state.done = done;
            state.total = total;
        },
    });
    return state;
}

function pluginsPhase() {
    var result = sources.installedPlugins(app);
    each(result.getPlugins(), function (p) {
        var i = p.getInstalled();
        var block = p.getBlock();
        out('PLUGIN ' + p.getPackageName() + ' ' + i.getVersionCode() + ' ' + i.getSplitCount() + ' ' + i.getApkSizeBytes() + ' '
            + (block === null ? '-' : block.name()) + ' ' + (p.getEmbeddable() ? 'embed' : 'manifest') + ' ' + i.getMinSdk()
            + ' ' + (i.getAbis() === null ? '?' : i.getAbis().size()) + ' ' + (i.getApkPath() || '-'));
    });
    result.getExcluded().entrySet().forEach(function (entry) {
        out('EXCLUDED ' + entry.getKey() + ' ' + entry.getValue().name());
    });
    var host = sources.hostApk(app);
    out('HOSTAPK ' + host.getVersionCode() + ' ' + host.getSizeBytes() + ' ' + host.getSplit() + ' ' + host.getCarriable());
    check('plugins-installer-first', !result.getHasInstaller() || result.getPlugins().get(0).isInstaller());
}

// The helpers the drawer switches use (ui/main/drawer/DrawerFragment.kt), one per row.
function drawerState(id) {
    switch (id) {
        case 'post_notifications': return new permission.PostNotificationsPermission(app).has();
        case 'notification_access': return new Packages.org.autojs.autojs.service.NotificationService(app).isRunning();
        case 'local_network': return new permission.LocalNetworkPermission(app).has();
        case 'all_files_access': return new permission.AllFilesAccessPermission(app).has();
        case 'usage_stats': return new permission.UsageStatsPermission(app).has();
        case 'ignore_battery_optimizations': return new permission.IgnoreBatteryOptimizationsPermission(app).has();
        case 'display_over_other_apps': return new permission.DisplayOverOtherAppsPermission(app).has();
        case 'xiaomi_background_popup': return new permission.XiaomiBackgroundPopupPermission(app).has();
        case 'vivo_background_popup': return new permission.VivoBackgroundPopupPermission(app).has();
        case 'write_system_settings': return new permission.WriteSystemSettingsPermission(app).has();
        case 'write_secure_settings': return new permission.WriteSecureSettingsPermission(app).has();
        case 'project_media': return new permission.MediaProjectionPermission(app).has();
        case 'shizuku': return new permission.ShizukuPermission(app).has();
    }
    return null;
}

function permissionsPhase() {
    var rows = sources.permissionRows(app);
    check('permission-rows', rows.size() === 13, rows.size() + ' rows');
    var differ = 0;
    each(rows, function (row) {
        var id = String(row.getId());
        var drawer;
        try {
            drawer = drawerState(id);
        } catch (e) {
            drawer = 'error';
        }
        var same = drawer === null || drawer === 'error' ? false : Boolean(drawer) === Boolean(row.getGranted());
        if (!same) differ++;
        out('PERM ' + id + ' ' + (row.getVisible() ? 'visible' : 'hidden') + ' ' + (row.getGranted() ? 'granted' : 'missing') + ' drawer=' + drawer);
    });
    check('permission-rows-match-drawer', differ === 0, differ + ' differ');
    var tool = new Packages.org.autojs.autojs.core.accessibility.AccessibilityTool(app);
    var enabled = sources.accessibilityEnabled(app);
    out('A11Y enabled=' + enabled + ' running=' + tool.isRunning());
    var preselect = companion.CompanionPermissionCollector.INSTANCE.preselect(rows);
    out('PRESELECT ' + preselect.size());
}

function makeFixture(root) {
    var dir = new java.io.File(root, FIXTURE);
    var sizes = { 'main.js': 3000, 'project.json': 120, 'res/icon.png': 4096, 'lib/util/str.js': 777, '.git/HEAD': 23, 'res/.nomedia': 0 };
    Object.keys(sizes).forEach(function (path) {
        var file = new java.io.File(dir, path);
        file.getParentFile().mkdirs();
        var bytes = java.lang.reflect.Array.newInstance(java.lang.Byte.TYPE, sizes[path]);
        for (var i = 0; i < bytes.length; i++) bytes[i] = (i * 31 + path.length) % 120;
        var stream = new java.io.FileOutputStream(file);
        try {
            stream.write(bytes);
        } finally {
            stream.close();
        }
    });
    // Counted: every file but the dot entries.
    return { dir: dir, count: 4, bytes: 3000 + 120 + 4096 + 777 };
}

function deleteTree(file) {
    if (file.isDirectory()) {
        var children = file.listFiles();
        if (children !== null) for (var i = 0; i < children.length; i++) deleteTree(children[i]);
    }
    file.delete();
}

function resolveFixture() {
    var root = sources.workingDirectory();
    var fixture = makeFixture(root.getFile());
    var selection = java.util.Collections.singletonList(FIXTURE);
    var resolved = companion.CompanionFileSelection.INSTANCE.resolve(root, selection, companion.CompanionFileSelection.MAX_FILES, companion.CompanionFileSelection.MAX_LISTED_BYTES);
    return { fixture: fixture, resolved: resolved, root: root };
}

function filesPhase() {
    var r = resolveFixture();
    try {
        check('files-fixture-count', r.resolved.getCount() === r.fixture.count, r.resolved.getCount() + ' files (expected ' + r.fixture.count + ')');
        check('files-fixture-bytes', r.resolved.getBytes() === r.fixture.bytes, r.resolved.getBytes() + ' bytes (expected ' + r.fixture.bytes + ')');
        check('files-fixture-clean', r.resolved.getRejected().isEmpty() && !r.resolved.getOverLimit(), r.resolved.getRejected().size() + ' rejected');
        var dotted = 0;
        each(r.resolved.getPaths(), function (p) { if (String(p).indexOf('/.') >= 0) dotted++; });
        check('files-no-dot-entries', dotted === 0, dotted + ' dot paths');
        var children = companion.CompanionFileSelection.INSTANCE.children(r.root, '');
        var listed = [];
        each(children, function (c) { listed.push(String(c.getName())); });
        check('files-root-lists-fixture', listed.indexOf(FIXTURE) >= 0, listed.length + ' entries at the root');
        var hidden = listed.filter(function (n) { return n.charAt(0) === '.'; }).length;
        check('files-root-hides-dot-entries', hidden === 0, hidden + ' dot entries listed');
        if (typeof REAL_FOLDER === 'string' && REAL_FOLDER) {
            var real = companion.CompanionFileSelection.INSTANCE.resolve(r.root, java.util.Collections.singletonList(REAL_FOLDER),
                companion.CompanionFileSelection.MAX_FILES, companion.CompanionFileSelection.MAX_LISTED_BYTES);
            out('REAL ' + real.getCount() + ' ' + real.getBytes() + ' ' + real.getRejected().size() + ' ' + real.getOverLimit());
        }
        out('WORKDIR ' + r.root.getFile().getAbsolutePath());
    } finally {
        deleteTree(r.fixture.dir);
    }
    check('files-fixture-removed', !r.fixture.dir.exists());
}

function stateText(obj) {
    return JSON.stringify(obj);
}

function exportPhase() {
    var facts = new exportPkg.CompanionExportFacts(sources.installedPlugins(app), sources.hostApk(app), sources.permissionRows(app), sources.accessibilityEnabled(app));
    var offered = [];
    each(facts.getPlugins().getPlugins(), function (p) {
        offered.push({ name: String(p.getPackageName()), size: Number(p.getInstalled().getApkSizeBytes()), embeddable: p.getEmbeddable() });
    });
    var embeddable = offered.filter(function (p) { return p.embeddable; }).sort(function (a, b) { return a.size - b.size; });
    if (embeddable.length < 3 || offered.length < 4) {
        check('export-plugins-available', false, embeddable.length + ' embeddable of ' + offered.length + ' (need 3 + 1)');
        return;
    }
    var embedded = embeddable.slice(0, 3).map(function (p) { return p.name; });
    var manifestOnly = offered.filter(function (p) { return embedded.indexOf(p.name) < 0; })[0].name;
    var plugins = embedded.map(function (n) { return [n, 'embed']; }).concat([[manifestOnly, 'manifest']]);

    var categories = [];
    Packages.org.autojs.autojs.core.pref.SettingCategory.ALL.forEach(function (c) {
        if (!c.getSensitive()) categories.push(String(c.getId()));
    });
    var settingsState = Packages.org.autojs.autojs.ui.settings.transfer.SettingsWizardState.fromText(
        stateText({ kind: 'export', step: 'pick_categories', selected: categories }));
    var cacheDir = exportPkg.CompanionPackExportFragment.Companion.cacheDir(app);
    var archive = new java.io.File(cacheDir, 'settings.zip');
    var part = exportPkg.CompanionPackExportWizard.writeSettingsArchive(app, archive, settingsState, null);
    check('export-settings-archive', archive.length() > 0 && !part.getSealed(), part.getCategories() + ' categories, ' + part.getBytes() + ' bytes, sealed=' + part.getSealed());

    var r = resolveFixture();
    var rows = facts.getPermissionRows();
    var permissions = companion.CompanionPermissionCollector.INSTANCE.preselect(rows);
    var permissionIds = [];
    each(permissions, function (id) { permissionIds.push(String(id)); });
    var state = exportPkg.CompanionPackExportState.fromText(stateText({
        step: 'write',
        plugins: plugins,
        settings: JSON.parse(String(settingsState.toText())),
        settingsPart: JSON.parse(String(Packages.org.autojs.autojs.core.pref.SettingsJson.stringify(part.toJson()))),
        permissions: permissionIds,
        accessibility: Boolean(facts.getAccessibility()),
        files: [FIXTURE],
        filesCount: Number(r.resolved.getCount()),
        filesBytes: Number(r.resolved.getBytes()),
        includeHost: false,
        name: 'device check',
    }));
    check('export-state', state !== null);
    var created = java.time.OffsetDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx"));
    var draft = exporter.draft(state, facts, created, sources.device(), r.resolved);
    var estimate = facts.estimate(state);
    var dir = new java.io.File(DEVICE_DIR);
    dir.mkdirs();
    var stamp = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern('yyyyMMdd-HHmmss'));
    var target = new java.io.File(dir, exportPkg.CompanionPackExportState.Companion.defaultFileName(stamp));
    try {
        var p = progressOf(function () { return false; });
        var started = Date.now();
        var outcome = exporter.write(app, android.net.Uri.fromFile(target), draft, estimate, p.progress, fn0(function () { return true; }));
        var ms = Date.now() - started;
        var ok = outcome instanceof exporter.Outcome.Written;
        check('export-write', ok, ok ? outcome.getBytes() + ' bytes in ' + ms + ' ms, estimate ' + estimate + ', ' + p.calls + ' progress calls, last ' + p.done + '/' + p.total
            : 'failed ' + outcome.getFailure() + ' ' + outcome.getDetail());
        if (ok) {
            var written = exporter.written(target.getName(), outcome.getBytes(), outcome.getManifest());
            check('export-counts', written.getEmbedded() === 3 && written.getManifestOnly() === 1 && written.getFiles() === r.fixture.count
                && written.getCategories() === part.getCategories() && written.getPermissions() === permissionIds.length,
                written.getEmbedded() + ' embedded, ' + written.getManifestOnly() + ' manifest-only, ' + written.getCategories() + ' categories, '
                + written.getPermissions() + ' permissions, accessibility ' + written.getAccessibility() + ', ' + written.getFiles() + ' files');
            check('export-estimate-close', estimate >= outcome.getBytes() && estimate - outcome.getBytes() < 64 * 1024, (estimate - outcome.getBytes()) + ' bytes above');
            check('export-progress-complete', p.total > 0 && p.done === p.total);
            out('PACK ' + target.getName() + ' ' + target.length());
        }

        // Cancelled midway: when half of the measuring is done.
        var cancelled = new java.io.File(dir, 'cancelled.aj6pack');
        cancelled.createNewFile();
        var c = progressOf(function (s) { return s.total > 0 && s.done * 4 >= s.total; });
        var co = exporter.write(app, android.net.Uri.fromFile(cancelled), draft, estimate, c.progress, fn0(function () { return true; }));
        check('cancel-failure', co instanceof exporter.Outcome.Failed && co.getFailure().name() === 'CANCELLED', co instanceof exporter.Outcome.Failed ? co.getFailure() + ' after ' + c.done + '/' + c.total : 'written');
        check('cancel-no-residue', !cancelled.exists() && co.getDeleted());

        // Refused for space before writing.
        var full = new java.io.File(dir, 'full.aj6pack');
        full.createNewFile();
        var f = progressOf(function () { return false; });
        var fo = exporter.write(app, android.net.Uri.fromFile(full), draft, java.lang.Long.MAX_VALUE / 4, f.progress, fn0(function () { return true; }));
        check('no-space-failure', fo instanceof exporter.Outcome.Failed && fo.getFailure().name() === 'NO_SPACE' && f.calls === 0, fo instanceof exporter.Outcome.Failed ? fo.getFailure() + ', free ' + fo.getFree() : 'written');
        check('no-space-no-residue', !full.exists());
    } finally {
        deleteTree(r.fixture.dir);
        archive.delete();
    }
    check('export-cache-clean', !archive.exists() && !r.fixture.dir.exists());
}

try {
    PHASES.forEach(function (phase) {
        try {
            ({ plugins: pluginsPhase, permissions: permissionsPhase, files: filesPhase, export: exportPhase })[phase]();
        } catch (e) {
            out('FAIL ' + phase + ' threw ' + (e.javaException || e));
        }
    });
} finally {
    out('done');
    files.write(RESULT_FILE, resultLines.join(String.fromCharCode(10)));
}
