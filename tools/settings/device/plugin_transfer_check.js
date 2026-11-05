// Device side of tools/settings/device_plugin_transfer_check.py (docs/settings/ROADMAP.md P19.1, smoke items 二期-1 to
// 二期-8 of section 6.5): the plugin settings of the three pilots (3-Macaw Speech, MCP Server, 3-Stove Agent) through the
// code the wizards run (SettingsExporter, SettingsImporter, SettingsOperations, the automatic backups) and through the
// contract itself (seed values, read them back, time a call). The Python side sets AJ6_PHASE and the other AJ6_*
// variables and judges the result lines. Lines carry package short names, counts, states, codes and the test values
// this check writes (speed, endpoint, port), never a token or another value of the user (R6).
// zh-CN: device_plugin_transfer_check.py 的设备端 (ROADMAP P19.1, 6.5 节冒烟清单 二期-1 至 二期-8): 经向导所用的代码 (SettingsExporter,
// SettingsImporter, SettingsOperations, 自动备份) 与契约本身 (写入测试值, 读回, 计时) 检查三个试点插件 (3-Macaw Speech, MCP Server,
// 3-Stove Agent) 的设置. Python 端设置 AJ6_PHASE 等 AJ6_* 变量并判定结果行. 只输出插件简称, 计数, 状态, 错误码与本检查写入的测试值
// (语速, 断句时长, 端口), 不输出令牌或用户的其他值 (R6).

var MARK = 'AJ6SET';
var RESULT_FILE = files.join(files.cwd(), 'aj6set-result.txt');
var resultLines = [];

function out(line) {
    console.log(MARK + ' ' + line);
    resultLines.push(line);
}

function check(name, ok, detail) {
    out((ok ? 'PASS ' : 'FAIL ') + name + (detail === undefined ? '' : ' ' + detail));
    return ok;
}

function info(name, value) {
    out('INFO ' + name + ' ' + value);
}

var MACAW = 'io.github.supermonster003.autojs6.plugin.three.macaw.speech';
var MCP = 'io.github.supermonster003.autojs6.plugin.mcp.server';
var STOVE = 'io.github.supermonster003.autojs6.plugin.three.stove.agent';
var PILOTS = [MACAW, MCP, STOVE];
var SHORT = {};
SHORT[MACAW] = 'macaw';
SHORT[MCP] = 'mcp';
SHORT[STOVE] = 'stove';

// The test values (二期-2): A is exported, B is set before the import of A; the MCP port of A is its default.
// zh-CN: 测试值 (二期-2): 导出 A, 导入 A 之前设为 B; A 的 MCP 端口即其默认值.
var VALUES = {
    A: { speed: 1.5, endpoint: 2000, port: 9637 },
    B: { speed: 0.75, endpoint: 600, port: 9638 },
};
var STOVE_PROFILE = 'aj6set_test';

var transfer = Packages.org.autojs.autojs.ui.settings.transfer;
var pref = Packages.org.autojs.autojs.core.pref;
var app = context.getApplicationContext();

function short(packageName) {
    return SHORT[packageName] || packageName;
}

// A member of a Kotlin object: its static method (@JvmStatic), or the one of INSTANCE / Companion.
// zh-CN: Kotlin object 的成员: 静态方法 (@JvmStatic), 或 INSTANCE / Companion 上的方法.
function call(cls, name) {
    var args = Array.prototype.slice.call(arguments, 2);
    // A Java class throws on a member it lacks instead of returning undefined. zh-CN: Java 类访问不存在的成员时会抛出而非返回 undefined.
    function get(target, member) {
        try {
            return target[member];
        } catch (e) {
            return undefined;
        }
    }
    var targets = [cls, get(cls, 'INSTANCE'), get(cls, 'Companion')];
    for (var i = 0; i < targets.length; i++) {
        var target = targets[i];
        if (target !== undefined && target !== null && typeof get(target, name) === 'function') return target[name].apply(target, args);
    }
    throw new Error('no ' + name + ' on ' + cls);
}

function jlist(array) {
    var list = new java.util.ArrayList();
    (array || []).forEach(function (item) { list.add(item); });
    return list;
}

function jsArray(list) {
    var array = [];
    if (list === null || list === undefined) return array;
    for (var i = 0; i < list.size(); i++) array.push(list.get(i));
    return array;
}

// Runs fn on the main thread and returns its value (SettingsOperations is @MainThread).
// zh-CN: 在主线程运行 fn 并返回其结果 (SettingsOperations 只在主线程调用).
function onMain(fn) {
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
    if (!latch.await(30, java.util.concurrent.TimeUnit.SECONDS)) throw new Error('the main thread did not run the call in 30 s');
    if (box.error !== undefined) throw box.error;
    return box.value;
}

// An operation of the wizards (import, undo) through SettingsOperations, as the result page runs it; work(continuation)
// calls the suspend function. Waits at most AJ6_WAIT seconds.
// zh-CN: 像结果页那样经 SettingsOperations 运行向导的操作 (导入, 撤销); work(continuation) 调用挂起函数. 最多等待 AJ6_WAIT 秒.
function operate(work) {
    var id = String(call(transfer.SettingsOperations, 'newId'));
    var fn = new Packages.kotlin.jvm.functions.Function1({ invoke: function (continuation) { return work(continuation); } });
    var deferred = onMain(function () { return call(transfer.SettingsOperations, 'start', id, fn); });
    var deadline = Date.now() + AJ6_WAIT * 1000;
    try {
        while (!deferred.isCompleted()) {
            if (Date.now() > deadline) throw new Error('the operation did not finish in ' + AJ6_WAIT + ' s');
            sleep(200);
        }
        var error = deferred.getCompletionExceptionOrNull();
        if (error !== null) throw error;
        return deferred.getCompleted();
    } finally {
        onMain(function () { call(transfer.SettingsOperations, 'forget', id); });
    }
}

function wizardState(fields) {
    var state = {
        kind: 'import', step: 'pick_categories', selected: [], credentialsConfirmed: false, locationRequested: true,
        document: null, fileName: null, categories: 0, entries: 0, unexportable: 0, failure: null, failureDetail: null,
        archive: null, deploy: null, operation: null, outcome: null, password: null, refine: {}, plugins: null,
        pluginsConfirmed: [], sealedPlugins: [], pluginExports: [],
    };
    Object.keys(fields).forEach(function (key) { state[key] = fields[key]; });
    var parsed = call(transfer.SettingsWizardState, 'fromText', JSON.stringify(state));
    if (parsed === null) throw new Error('the wizard state does not parse');
    return parsed;
}

function password(text) {
    return text ? call(pref.archive.SettingsPassword, 'of', text) : null;
}

// The local copy of AJ6_FILE, as the import wizard makes it when the user chooses the file.
// zh-CN: AJ6_FILE 的本地副本, 与用户在导入向导中选择文件时一样.
function copyArchive() {
    var pair = call(transfer.SettingsImporter, 'copyToCache', app, android.net.Uri.fromFile(new java.io.File(AJ6_FILE)));
    return { archive: String(pair.getFirst().getPath()), fileName: String(pair.getSecond()) };
}

function rowText(choice) {
    return String(choice.getState()) + (choice.getSensitive() ? ', sensitive' : '') + ', ' + choice.getEntries() + ' entries'
        + (choice.getFailure() !== null ? ', ' + choice.getFailure() : '') + (choice.getMissing() ? ', missing' : '');
}

function provider(packageName) {
    var found = call(pref.SettingsRegistry, 'pluginSettingsProvider', packageName);
    if (found === null) throw new Error('no settings provider for ' + short(packageName));
    return found;
}

// The document a plugin exports now (purpose export); never printed, it may hold a token.
// zh-CN: 插件当前导出的文档 (purpose export); 从不输出, 其中可能含令牌.
function documentOf(packageName) {
    return JSON.parse(String(provider(packageName).exportSettings('export').getText()));
}

// Hands a plugin a document with only [settings] in the envelope of its own export (keys left out keep their values),
// for [purpose] `import` (the default) or `undo` (appendix C Q70).
// zh-CN: 以插件自身导出的信封交给插件只含 [settings] 的文档 (未列出的键保持原值), purpose 为 `import` (缺省) 或 `undo` (附录 C Q70).
function importDocument(packageName, settingsObject, entries, purpose) {
    var own = documentOf(packageName);
    var document = {
        format: own.format, formatVersion: own.formatVersion, packageName: own.packageName, versionCode: own.versionCode,
        versionName: own.versionName, exportedAt: own.exportedAt, entries: entries, settings: settingsObject,
    };
    var result = provider(packageName).importSettings(JSON.stringify(document), purpose || 'import');
    return { written: Number(result.getWritten()), skipped: Number(result.getSkipped()), restart: String(result.getRestartNeeded()) === 'true' };
}

function outcomeLines(outcome) {
    var json = JSON.parse(String(call(pref.SettingsJson, 'stringify', outcome.toJson())));
    var plugins = json.plugins.map(function (p) {
        return {
            id: short(p.packageName), written: p.written, skipped: p.skipped, restartNeeded: p.restartNeeded,
            failure: p.failure, notBackedUp: p.notBackedUp, notUndone: p.notUndone,
        };
    });
    var deployments = json.deployments.map(function (d) { return { kind: d.kind, target: d.target, failure: d.failure }; });
    out('OUTCOME ' + JSON.stringify({
        categories: json.categories, written: json.written, skips: json.skips, plugins: plugins, deployments: deployments,
        backupFailure: json.backupFailure,
    }));
}

var phases = {};

// The plugin items of settings.categories and the rows of the export wizard (P16.3): the three pilots, the default
// ticks (sensitive ones unticked) and the D2 warning when a sensitive one is ticked.
// zh-CN: settings.categories 的插件项与导出向导的插件行 (P16.3): 三个试点, 默认勾选 (sensitive 不勾选), 勾选 sensitive 时的 D2 警告.
phases.status = function () {
    var started = Date.now();
    var all = settings.categories();
    info('categories-millis', Date.now() - started);
    var hostCount = Packages.org.autojs.autojs.core.pref.SettingCategory.ALL.size();
    var plugins = all.slice(hostCount);
    info('categories', hostCount + ' host, ' + plugins.length + ' plugins');
    PILOTS.forEach(function (packageName) {
        var item = plugins.filter(function (c) { return c.id === 'plugin:' + packageName; })[0];
        info('item-' + short(packageName), item === undefined ? 'missing'
            : item.available ? item.entries + ' entries' + (item.sensitive ? ', sensitive' : '') : 'unavailable: ' + item.reason);
    });
    started = Date.now();
    var collected = call(transfer.SettingsExporter, 'collectPlugins', jlist(PILOTS));
    info('collect-millis', Date.now() - started);
    var rows = call(transfer.SettingsPluginChoices, 'export', collected);
    jsArray(rows).forEach(function (row) { info('row-' + short(String(row.getPackageName())), rowText(row)); });
    var initial = jsArray(call(transfer.SettingsPluginSelection, 'initial', rows, null)).map(String);
    info('initial', initial.map(short).join(',') || '-');
    var warned = jsArray(call(transfer.SettingsPluginSelection, 'addsSensitive', jlist(initial), jlist(PILOTS), rows)).map(String);
    info('d2-warning', warned.map(short).join(',') || '-');
};

// Writes AJ6_FILE as the export wizard does (SettingsExporter.export): the default host categories and the three pilots,
// with AJ6_PASSWORD when set (the password slot of the sealed files, D25).
// zh-CN: 像导出向导那样写 AJ6_FILE (SettingsExporter.export): 默认的宿主分类与三个试点, 设了 AJ6_PASSWORD 时带口令槽 (D25).
phases.export = function () {
    var hosts = settings.categories().filter(function (c) { return c.kind !== 'plugin' && c.defaultSelected; }).map(function (c) { return c.id; });
    var file = new java.io.File(AJ6_FILE);
    file.getParentFile().mkdirs();
    var started = Date.now();
    var result = call(transfer.SettingsExporter, 'export', app, android.net.Uri.fromFile(file), jlist(hosts), Date.now(),
        password(AJ6_PASSWORD), new java.util.HashMap(), jlist(PILOTS));
    info('export-millis', Date.now() - started);
    info('export-host', result.getCategories() + ' categories, ' + result.getEntries() + ' entries');
    jsArray(result.getPlugins()).forEach(function (p) {
        info('export-' + short(String(p.getPackageName())), p.getCode() !== null ? 'code ' + p.getCode()
            : p.getEntries() + ' entries' + (p.getSensitive() ? ', sealed' : ''));
    });
};

// The plugin rows of the import wizard for AJ6_FILE (P16.4): SELECTABLE, LOCKED (sealed for another device only) or
// PASSWORD; with AJ6_PASSWORD the password is checked (and a wrong one), then the rows of the unlocked file.
// zh-CN: 导入向导对 AJ6_FILE 的插件行 (P16.4): SELECTABLE, LOCKED (只有其他设备槽) 或 PASSWORD; 给了 AJ6_PASSWORD 时核对口令 (及错误口令),
// 再列出解锁后的行.
phases.choices = function () {
    var copy = copyArchive();
    var state = wizardState({ archive: copy.archive, fileName: copy.fileName });
    var rows = jsArray(call(transfer.SettingsImporter, 'pluginChoices', app, state));
    rows.forEach(function (row) { info('row-' + short(String(row.getPackageName())), rowText(row)); });
    if (!AJ6_PASSWORD) return;
    var right = password(AJ6_PASSWORD);
    var wrong = password(AJ6_PASSWORD + '-wrong');
    var rejected = 0;
    rows.filter(function (row) { return String(row.getState()) === 'PASSWORD'; }).forEach(function (row) {
        var packageName = row.getPackageName();
        var started = Date.now();
        var opens = call(transfer.SettingsImporter, 'checkPluginPassword', app, state, packageName, right);
        if (!opens) rejected++;
        info('password-' + short(String(packageName)), 'right ' + opens + ', wrong '
            + call(transfer.SettingsImporter, 'checkPluginPassword', app, state, packageName, wrong) + ', ' + (Date.now() - started) + ' ms');
    });
    // The wizard keeps a password only after it opened the file, so the unlocked rows are listed for an accepted one only.
    // zh-CN: 向导只在口令能打开文件后才保留它, 因此只为被接受的口令列出解锁后的行.
    if (rejected) return info('unlocked', 'not listed, password rejected by ' + rejected);
    var token = call(transfer.SettingsPasswords, 'remember', right);
    try {
        var unlocked = wizardState({ archive: copy.archive, fileName: copy.fileName, password: String(token) });
        jsArray(call(transfer.SettingsImporter, 'pluginChoices', app, unlocked)).forEach(function (row) {
            info('unlocked-' + short(String(row.getPackageName())), rowText(row));
        });
    } finally {
        call(transfer.SettingsPasswords, 'forget', token);
    }
};

// Imports the plugins AJ6_PLUGINS of AJ6_FILE (no host category) as the import wizard does after its last step
// (SettingsImporter.importArchive through SettingsOperations), with AJ6_PASSWORD when set; the deployment items are
// listed and, with AJ6_DEPLOY, confirmed (the plugin center opens for each, the maintainer acts there).
// zh-CN: 像导入向导最后一步那样导入 AJ6_FILE 中的插件 AJ6_PLUGINS (不含宿主分类; 经 SettingsOperations 调用
// SettingsImporter.importArchive), 设了 AJ6_PASSWORD 时带口令; 列出部署项, AJ6_DEPLOY 时确认它们 (逐个打开插件中心, 由维护者操作).
phases['import'] = function () {
    var copy = copyArchive();
    var token = AJ6_PASSWORD ? String(call(transfer.SettingsPasswords, 'remember', password(AJ6_PASSWORD))) : null;
    try {
        var fields = { step: 'apply', archive: copy.archive, fileName: copy.fileName, password: token, plugins: AJ6_PLUGINS, pluginsConfirmed: AJ6_PLUGINS };
        var pending = jsArray(call(transfer.SettingsImporter, 'pendingDeployments', app, wizardState(fields)));
        pending.forEach(function (p) {
            var description = p.getDescription();
            var blocked = p.getPending().getBlocked();
            info('pending', String(description.getKind()) + ' ' + String(description.getTarget())
                + (blocked !== null && String(blocked) !== 'false' ? ', blocked ' + String(blocked) : ''));
        });
        info('pending-count', pending.length);
        if (AJ6_PENDING_ONLY) return;
        fields.deploy = AJ6_DEPLOY ? pending.map(function (p) { return String(p.getPending().getKey()); }) : [];
        var state = wizardState(fields);
        var started = Date.now();
        var outcome = operate(function (continuation) { return call(transfer.SettingsImporter, 'importArchive', app, state, continuation); });
        info('import-millis', Date.now() - started);
        outcomeLines(outcome);
    } finally {
        if (token !== null) call(transfer.SettingsPasswords, 'forget', token);
        call(transfer.SettingsImporter, 'clearCache', app);
    }
};

// The switch of the plugins AJ6_PLUGINS in the plugin center (PluginEnableStore), set to AJ6_ENABLED when it is not
// null; prints the state before and after.
// zh-CN: 插件中心中插件 AJ6_PLUGINS 的开关 (PluginEnableStore), AJ6_ENABLED 不为 null 时设为该值; 输出前后状态.
phases.enable = function () {
    var store = Packages.org.autojs.autojs.core.plugin.center.PluginEnableStore;
    AJ6_PLUGINS.forEach(function (packageName) {
        var before = String(call(store, 'isEnabled', app, packageName, true)) === 'true';
        if (AJ6_ENABLED !== null) call(store, 'setEnabled', app, packageName, AJ6_ENABLED);
        info('enabled-' + short(packageName), before + ' -> ' + (String(call(store, 'isEnabled', app, packageName, true)) === 'true'));
    });
};

// "Undo last import" (SettingsImporter.undo through SettingsOperations). zh-CN: "撤销上次导入".
phases.undo = function () {
    var started = Date.now();
    var outcome = operate(function (continuation) { return call(transfer.SettingsImporter, 'undo', app, continuation); });
    info('undo-millis', Date.now() - started);
    outcomeLines(outcome);
};

// Sets the test values AJ6_VALUES through the contract: two settings of 3-Macaw Speech and the MCP port; with
// AJ6_STOVE_PROFILE also an MCP server profile of 3-Stove Agent with a placeholder bearer token (so that its document
// is sensitive). AJ6_PLUGINS limits the plugins.
// zh-CN: 经契约写入测试值 AJ6_VALUES: 3-Macaw Speech 的两项设置与 MCP 端口; AJ6_STOVE_PROFILE 时另给 3-Stove Agent 写一个带占位 Bearer
// 令牌的 MCP 服务器档案 (使其文档为 sensitive). AJ6_PLUGINS 限定插件.
phases.seed = function () {
    var values = VALUES[AJ6_VALUES];
    if (AJ6_PLUGINS.indexOf(MACAW) >= 0) {
        var macaw = importDocument(MACAW, { 'speech-preferences': { speed: { t: 'float', v: values.speed }, endpointMillis: { t: 'long', v: values.endpoint } } }, 2);
        check('seed-macaw', macaw.written === 2 && macaw.skipped === 0, 'written ' + macaw.written + ', skipped ' + macaw.skipped);
    }
    if (AJ6_PLUGINS.indexOf(MCP) >= 0) {
        var mcp = importDocument(MCP, { server: { port: { t: 'int', v: values.port } } }, 1);
        check('seed-mcp', mcp.skipped === 0, 'written ' + mcp.written + ', skipped ' + mcp.skipped + (mcp.restart ? ', restartNeeded' : ''));
    }
    if (AJ6_STOVE_PROFILE) {
        var profiles = {};
        profiles[STOVE_PROFILE] = {
            t: 'json',
            v: { name: 'aj6set test', endpoint: 'http://127.0.0.1:9637/mcp', enabled: false, selectedTools: [], bearerToken: 'aj6set-placeholder-token' },
        };
        var stove = importDocument(STOVE, { mcp: profiles }, 1);
        check('seed-stove-profile', stove.written === 1 && stove.skipped === 0, 'written ' + stove.written + ', skipped ' + stove.skipped);
    }
    if (AJ6_STOVE_ACCESS) {
        // A stand-in for the backup of a device whose user turned that access mode on in 3-Stove Agent: only purpose
        // `undo` brings `full` in (D94 / D97, appendix C Q70), so that no one has to tap the settings page of the plugin.
        // zh-CN: 代替 "用户在 3-Stove Agent 中开启了该访问模式的本机备份": 只有 purpose `undo` 能写入 `full` (D94 / D97, 附录 C Q70), 不必在插件设置页点按.
        var access = importDocument(STOVE, { settings: { accessMode: { t: 'string', v: AJ6_STOVE_ACCESS } } }, 1, 'undo');
        check('seed-stove-access', access.written === 1 && access.skipped === 0, AJ6_STOVE_ACCESS + ', written ' + access.written + ', skipped ' + access.skipped);
    }
    if (AJ6_MCP_TOKEN) {
        // A random test token in the format of BearerTokens (43 characters of [A-Za-z0-9_-]), for a device whose server
        // never issued one (a fresh AVD), so that the MCP document is sealed too; it replaces the current token (keep /
        // restore put the old one back) and is never printed.
        // zh-CN: 符合 BearerTokens 格式的随机测试令牌 (43 个 [A-Za-z0-9_-] 字符), 用于服务从未签发令牌的设备 (新建的 AVD), 使 MCP 文档也被加密;
        // 它替换当前令牌 (keep / restore 会放回旧令牌), 从不输出.
        var alphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_';
        var random = new java.security.SecureRandom();
        var generated = '';
        for (var i = 0; i < 43; i++) generated += alphabet.charAt(random.nextInt(alphabet.length));
        var bearer = importDocument(MCP, { token: { bearer: { t: 'string', v: generated } } }, 1);
        check('seed-mcp-token', bearer.written === 1 && bearer.skipped === 0, 'written ' + bearer.written + ', skipped ' + bearer.skipped);
    }
};

// The values the plugins export now: the test settings of 3-Macaw Speech, the MCP port, the test profile of 3-Stove
// Agent (present, with a bearer token) and its access mode.
// zh-CN: 插件当前导出的值: 3-Macaw Speech 的测试设置, MCP 端口, 3-Stove Agent 的测试档案 (是否存在, 是否带 Bearer 令牌) 与访问模式.
phases.values = function () {
    var speech = documentOf(MACAW).settings['speech-preferences'] || {};
    info('macaw-speed', speech.speed ? speech.speed.v : '-');
    info('macaw-endpoint', speech.endpointMillis ? speech.endpointMillis.v : '-');
    var server = documentOf(MCP).settings.server || {};
    info('mcp-port', server.port ? server.port.v : '-');
    var mcpToken = documentOf(MCP).settings.token;
    info('mcp-token', mcpToken && mcpToken.bearer ? 'present' : 'absent');
    var stove = documentOf(STOVE).settings;
    var profile = stove.mcp && stove.mcp[STOVE_PROFILE];
    info('stove-profile', profile ? 'present' + (profile.v && profile.v.bearerToken ? ', bearer' : '') : 'absent');
    info('stove-profiles', stove.mcp ? Object.keys(stove.mcp).length : 0);
    info('stove-access', stove.settings && stove.settings.accessMode ? stove.settings.accessMode.v : '-');
};

// The time of one exportSettings call per pilot as the host makes it (10 s timeout), cold (the Python side stopped
// the plugins) and warm.
// zh-CN: 宿主对每个试点的一次 exportSettings 调用耗时 (超时 10 s), 冷 (Python 端已结束插件进程) 与热各一次.
phases.timing = function () {
    PILOTS.forEach(function (packageName) {
        var times = [];
        var entries = -1;
        var failure = null;
        for (var round = 0; round < 2; round++) {
            var started = Date.now();
            try {
                entries = Number(provider(packageName).exportSettings('export').getEntries());
            } catch (e) {
                failure = String(e);
            }
            times.push(Date.now() - started);
        }
        info('timing-' + short(packageName), 'cold ' + times[0] + ' ms, warm ' + times[1] + ' ms, ' + entries + ' entries'
            + (failure !== null ? ', failed: ' + failure.slice(0, 120) : ''));
    });
};

// Whether the MCP Server accepts the bearer token its settings document holds now (P18.2: a token imported from another
// device is wrapped again with the key of this one and must still open the server). One ping without and one with the
// token; a ping is no gated method, so no pairing is asked for. Only the status codes are listed, never the token.
// zh-CN: MCP Server 是否接受其设置文档当前所含的 Bearer 令牌 (P18.2: 从其他设备导入的令牌以本机密钥重新封装后仍须能打开服务器).
// 不带与带令牌各发一次 ping; ping 不是受配对限制的方法, 因此不会请求配对. 只输出状态码, 从不输出令牌.
phases.bearer = function () {
    var stores = documentOf(MCP).settings || {};
    var token = stores.token && stores.token.bearer && stores.token.bearer.v;
    if (!check('bearer present', typeof token === 'string' && token.length > 0)) return;
    // The first 8 hex digits of its SHA-256, to tell an imported token from the one before (not the token).
    // zh-CN: 其 SHA-256 的前 8 位十六进制, 用于区分导入的令牌与之前的令牌 (不是令牌本身).
    info('token-id', String(crypto.digest(token, 'SHA-256')).toLowerCase().slice(0, 8));
    var url = 'http://127.0.0.1:' + AJ6_PORT + '/mcp';
    function status(headers) {
        try {
            return String(http.postJson(url, { jsonrpc: '2.0', id: 1, method: 'ping' }, { headers: headers }).statusCode);
        } catch (e) {
            return 'error ' + String(e).replace(token, '***').slice(0, 80);
        }
    }
    var accept = 'application/json, text/event-stream';
    info('without-token', status({ Accept: accept }));
    info('with-token', status({ Accept: accept, Authorization: 'Bearer ' + token }));
};

// A periodic and a change backup now (the code their workers run), each switch on for the call and put back:
// the plugins of each backup (D30 / T29) and the name of the file, which the Python side inspects and deletes.
// zh-CN: 立即写一份周期备份与一份变更后备份 (与其任务运行的代码相同), 调用期间打开开关并在之后还原: 列出每份备份的插件结果
// (D30 / T29) 与文件名, 由 Python 端检查并删除.
phases.backups = function () {
    var archive = pref.archive;
    var auto = archive.AndroidSettingsAutoBackup;
    var Mechanism = archive.SettingsAutoBackup.Mechanism;
    var General = pref.keys.GeneralKeys;
    var stores = pref.store.SettingsStores.INSTANCE;
    [[Mechanism.PERIODIC, General.SETTINGS_AUTO_BACKUP_PERIODIC, 'periodic'], [Mechanism.CHANGE, General.SETTINGS_AUTO_BACKUP_CHANGE, 'change']].forEach(function (item) {
        var key = item[1];
        var store = stores.get(key.getStore());
        var was = String(key.get()) === 'true';
        if (!was) store.put(key.getName(), java.lang.Boolean.TRUE, true);
        try {
            var started = Date.now();
            var plugins = item[0] === Mechanism.PERIODIC ? call(archive.SettingsAutoBackup, 'pluginsFor', item[0], new Packages.kotlin.jvm.functions.Function0({
                invoke: function () { return call(pref.SettingsRegistry, 'getPluginSettingsProviders'); },
            })) : null;
            if (plugins !== null) {
                jsArray(plugins.getOutcomes()).forEach(function (o) { info(item[2] + '-plugin', String(o.getLogText()).replace(/^plugin /, '').replace(MACAW, 'macaw').replace(MCP, 'mcp').replace(STOVE, 'stove')); });
            }
            var outcome = auto.write(app, item[0]);
            var backup = outcome.getBackup ? outcome.getBackup() : null;
            info(item[2] + '-backup', backup !== null ? String(backup.getFile().getPath()) + ', ' + (Date.now() - started) + ' ms' : String(outcome));
        } finally {
            if (!was) store.put(key.getName(), java.lang.Boolean.FALSE, true);
        }
    });
};

try {
    var phase = phases[AJ6_PHASE];
    if (phase === undefined) throw new Error('unknown phase ' + AJ6_PHASE);
    phase();
} catch (e) {
    check(AJ6_PHASE, false, 'threw ' + String(e).slice(0, 300) + (e.lineNumber ? ' (line ' + e.lineNumber + ')' : ''));
}
out('done');
files.write(RESULT_FILE, resultLines.join('\n'));
