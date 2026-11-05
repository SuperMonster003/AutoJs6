// Checks the plugin categories of settings.categories and settings.export (docs/settings/ROADMAP.md P17.2, D30 / T28) as
// a script calls them. AJ6_PATH is the archive of the export that requests a host category and the plugin AJ6_PLUGIN
// (a plugin that takes part in the settings transfer protocol, 3-Macaw Speech on the pilot device), together with every
// plugin listed as sensitive or unavailable (they must be skipped) and a package that is not installed. AJ6_DEFAULTS is
// the archive of an export without categories, which holds no plugin (Q58). Lines carry ids, package names, counts and
// reasons only, never values (R6). Run by tools/settings/device_script_plugin_export_check.py.
// zh-CN: 以脚本调用的方式检查 settings.categories 与 settings.export 的插件分类 (ROADMAP P17.2, D30 / T28). AJ6_PATH 为同时请求一个宿主
// 分类与插件 AJ6_PLUGIN (参与设置迁移协议的插件, 试点设备上为 3-Macaw Speech) 的导出归档, 该次导出还请求了全部敏感或不可用的插件 (须被
// 略去) 与一个未安装的包. AJ6_DEFAULTS 为不带分类的导出归档, 不含插件 (Q58). 只输出 id, 包名, 计数与原因, 不输出值 (R6).

var MARK = 'AJ6SET';
var RESULT_FILE = files.join(files.cwd(), 'aj6set-result.txt');
var resultLines = [];

function out(line) {
    console.log(MARK + ' ' + line);
    resultLines.push(line);
}

function check(name, ok, detail) {
    out((ok ? 'PASS ' : 'FAIL ') + name + (detail === undefined ? '' : ' ' + detail));
}

function info(name, value) {
    out('INFO ' + name + ' ' + value);
}

function thrown(block) {
    try {
        block();
        return null;
    } catch (e) {
        return String(e);
    }
}

var PLUGIN_ID = /^plugin:[A-Za-z][A-Za-z0-9_]*([.][A-Za-z][A-Za-z0-9_]*)+$/;
var REASONS = ['timeout', 'denied', 'busy', 'failed'];
var MISSING = 'org.autojs.plugin.not.installed';

try {
    // settings.categories(): the host categories in page order, then one item per discovered plugin, sorted.
    var started = Date.now();
    var all = settings.categories();
    info('categories-millis', Date.now() - started);
    var hostCount = Packages.org.autojs.autojs.core.pref.SettingCategory.ALL.size();
    var hosts = all.slice(0, hostCount);
    var plugins = all.slice(hostCount);
    check('categories-host-first', hosts.every(function (c) { return c.kind !== 'plugin'; }) && plugins.every(function (c) { return c.kind === 'plugin'; }),
        hosts.length + ' host, ' + plugins.length + ' plugins');
    check('categories-plugin-shape', plugins.every(function (c) {
        return PLUGIN_ID.test(c.id) && typeof c.label === 'string' && c.label.length > 0 && c.title === c.label
            && typeof c.entries === 'number' && c.entries >= 0 && c.defaultSelected === false && typeof c.sensitive === 'boolean'
            && typeof c.available === 'boolean' && (c.available ? c.reason === undefined : REASONS.indexOf(c.reason) >= 0);
    }));
    var ids = plugins.map(function (c) { return c.id; });
    check('categories-plugin-sorted', ids.join(',') === ids.slice().sort().join(','));
    info('plugins', plugins.map(function (c) {
        return c.id.slice('plugin:'.length) + '=' + (c.available ? c.entries + (c.sensitive ? ':sensitive' : '') : 'unavailable:' + c.reason);
    }).join(',') || '-');
    var target = plugins.filter(function (c) { return c.id === 'plugin:' + AJ6_PLUGIN; })[0];
    check('categories-target', target !== undefined && target.available && !target.sensitive,
        target === undefined ? 'missing' : target.available ? target.entries + ' entries' + (target.sensitive ? ', sensitive' : '') : 'unavailable: ' + target.reason);
    info('target-entries', target === undefined ? -1 : target.entries);

    // No categories: the default categories, never a plugin (Q58).
    var d = settings.export(AJ6_DEFAULTS);
    check('defaults-no-plugin', d.categories.length > 0 && d.categories.every(function (id) { return id.indexOf('plugin:') !== 0; }),
        d.categories.length + ' categories');

    // A host category and the target, plus every plugin that must be skipped and a package that is not installed.
    var leftOut = plugins.filter(function (c) { return c.sensitive || !c.available; });
    var requested = ['appearance', 'plugin:' + AJ6_PLUGIN, 'plugin:' + MISSING].concat(leftOut.map(function (c) { return c.id; }));
    var r = settings.export(AJ6_PATH, requested);
    var skipped = {};
    r.skipped.forEach(function (s) { skipped[s.id] = s.reason; });
    check('export-categories', r.categories.join(',') === 'appearance,plugin:' + AJ6_PLUGIN, r.categories.join(','));
    check('export-missing-unavailable', skipped['plugin:' + MISSING] === 'unavailable', skipped['plugin:' + MISSING]);
    check('export-left-out', leftOut.every(function (c) { return skipped[c.id] === (c.available && c.sensitive ? 'sensitive' : 'unavailable'); }),
        leftOut.length + ' sensitive or unavailable');
    info('export-entries', r.entries);
    info('export-skipped', r.skipped.map(function (s) { return s.id + ':' + s.reason; }).join(',') || '-');

    // An unknown id that is no plugin id is refused; a plugin export is refused on the UI thread like any export.
    var unknown = thrown(function () { settings.export(null, ['plugin:']); });
    check('refuses-bad-plugin-id', unknown !== null && unknown.indexOf('plugin:<package name>') >= 0, unknown === null ? 'no error' : unknown.split(':')[0]);
    var onUi = ui.run(function () {
        return thrown(function () { settings.export(AJ6_DEFAULTS + '.ui.zip', ['plugin:' + AJ6_PLUGIN]); });
    });
    check('ui-thread-plugin-export', onUi !== null && onUi.indexOf('settings.export') >= 0 && !files.exists(AJ6_DEFAULTS + '.ui.zip'),
        onUi === null ? 'no error' : 'refused');
} catch (e) {
    out('FAIL script-plugin-export-check threw ' + e);
}
out('done');
files.write(RESULT_FILE, resultLines.join(String.fromCharCode(10)));
