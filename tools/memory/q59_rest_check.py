"""Checks on a device the rest of docs/memory/ROADMAP.md Q59 and Q60: plugin sessions that open after their caller was cancelled
(MCP Server, 3-Stove Agent, archive browsing, APK build) and a pooled binding whose caller was cancelled before it connected.

Usage: py -3.12 -I -u tools/memory/q59_rest_check.py -s SERIAL --tag rest-before|rest-after
    [--cases mcp,stove,archive,apkbuild,q60] [--steps 24] [--owner-steps 40] [--owner-from 0] [--settle 40] [--archive-entries N]
    [--evidence DIR]

Each case starts from a cold host (am force-stop, MainActivity) and runs scripts in it the way q59_late_open_check.py does
(pushed to /sdcard/Download/aj6-q59 and started through RunIntentActivity). The scripts reach the host's own entry points:
- mcp: what McpServerTool.connect() runs after its inspection (McpServerOwner.connect(false), without the guide dialog of
  a failed opening) and McpServerTool.disconnect() on the main thread, the MCP switch of the drawer turned on and off again.
  A cancellation counts as "in the plugin call" when the owner's session controller was "starting" (it publishes that just
  before McpServerPluginHost.openServer) and never published the opened server. Before Q59 such an opening is dropped by the
  host while the plugin keeps serving it: its foreground service keeps listening, the host keeps the dedicated binding, and
  every later opening in that host process is refused (FAILED) until the host process ends;
- stove: ThreeStoveAgentConnectionOwner.connect() / disconnect() on the main thread, the 3-Stove Agent link and its disconnect;
- archive: ExplorerActionRegistry.openArchive() (the host-explorer action of the archive plugin, as the file list opens an
  archive) for a generated zip of --archive-entries entries, in runBlocking; the script engine is stopped to cancel it (leaving
  the archive view cancels the same boundary). The archive plugin is the one installed: 3-Stack Archive, or Archive Manager
  (the package it was renamed from) when only that is; the case reports SKIP when neither is installed;
- apkbuild: ApkBuilderTemplatePluginHost.openBuildSession() in runBlocking(Dispatchers.IO) as RemoteApkBuildClient does; the
  stop interrupts the waiting thread as aborting a build interrupts the build thread.
For these four a calibration script opens and closes twice and measures the second (warm) opening; then one script per delay
of a sweep from 0 to 1.2 times that opening time (--steps delays, --owner-steps for mcp and stove, whose plugin call is a
small part of a short opening; --owner-from starts their sweep later, at that fraction of the opening) cancels the opening
at that delay (an opening that completed first is closed normally, so only a cancellation inside the opening can leave
anything). After the sweep the script waits --settle seconds (the connection pool unbinds idle plugins after 30 s) and lists the connections the host still holds to each service of the
plugin (dumpsys activity services <plugin>). Connections are compared by their ConnectionRecord, not counted: a pooled binding
present at the baseline (the explorer action service the host binds at start, say) unbinds while the case settles, which would
hide a held one in a count. Every record left that the baseline did not have is a session that opened after its caller was
cancelled.
- q60: per trial a cold MCP Server plugin (am force-stop) and a cold host; McpServerPluginHost.getCapabilities() (the pooled
  binding) is cancelled at 0.70 to 1.00 of the measured cold call (the plugin process connects near its end). The host log
  (tag McpServerHost) tells where each cancellation landed: before the connection, the discovery swallows it ("getInfo failed")
  and invalidates the entry, which unbinds in both hosts; after the connection and before the call returned, the call's own
  awaitProxy is the one cancelled, which skipped the idle unbind before Q60 (the pooled connection stayed bound for as long as
  the host lived). After --settle seconds no connection may be left. MISSED: no trial landed after the connection.
The APK Builder Template plugin accepts only the host versionCodes its Runtime Kit was built for; when the host is outside that
range the host opens no build session, and the apkbuild case reports SKIP with the plugin's compatibility warning.

Nothing on the screen is tapped. After the MCP case a fresh host opens the server once to completion and stops it (a plugin
left serving a dropped session goes back to its normal stopped state, without its notification), then restores the
remembered switch state (MCP_SERVER_NORMALLY_CLOSED) it found.
Output: one line per case: HELD (connections left, the window reproduced), RELEASED (none left), MISSED (q60 only) or
FAIL / SKIP, with the
opening time, the cancellations that landed before the opening completed, the connection counts and the openings refused
before any cancellation. The evidence goes to --evidence (default docs/memory/evidence/) as
q59-<model>-<versionCode>-<tag>-<date>.md. Exit code 0 when no case fails.
"""
import argparse
import datetime
import io
import json
import pathlib
import subprocess
import sys
import time
import zipfile

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

import q59_late_open_check as q59  # noqa: E402
import ui_leak_walk as walk  # noqa: E402

REPO = HERE.parent.parent
DEVICE_DIR = q59.DEVICE_DIR
RESULT = q59.RESULT
CASES = ("mcp", "stove", "archive", "apkbuild", "q60")
PLUGINS = {
    "mcp": "io.github.supermonster003.autojs6.plugin.mcp.server",
    "stove": "io.github.supermonster003.autojs6.plugin.three.stove.agent",
    "apkbuild": "org.autojs.plugin.apkbuilder.template",
    "q60": "io.github.supermonster003.autojs6.plugin.mcp.server",
}
# The archive case drives the first of these that is installed: 3-Stack Archive, then Archive Manager, its package before
# the rename. zh-CN: archive 场景使用其中第一个已安装的插件: 3-Stack Archive, 其次是改名之前的 Archive Manager.
ARCHIVE_PLUGINS = ("io.github.supermonster003.autojs6.plugin.three.stack.archive",
                   "io.github.supermonster003.autojs6.plugin.archivemanager")
Q60_FRACTIONS = tuple(round(0.7 + 0.02 * i, 2) for i in range(16))
Q60_TAG = "McpServerHost"

PRELUDE = r'''let out = new java.io.File(context.getApplicationContext().getFilesDir(), "q59-result.json").getPath();
let delay = __DELAY__;
let state = { delay: delay };
let save = () => files.write(out, JSON.stringify(state));
let app = context.getApplicationContext();
let nano = () => java.lang.System.nanoTime();
let elapsed = (t0) => (nano() - t0) / 1e6;
let fail = (message) => { state.error = String(message); save(); exit(); };
'''

ON_MAIN = r'''let main = new android.os.Handler(android.os.Looper.getMainLooper());
let onMain = (f) => {
    let latch = new java.util.concurrent.CountDownLatch(1);
    let box = {};
    main.post(new java.lang.Runnable({ run: function () { try { box.value = f(); } catch (e) { box.error = String(e); } finally { latch.countDown(); } } }));
    latch.await();
    if (box.error !== undefined) throw new Error(box.error);
    return box.value;
};
let waitPhase = (pred, timeoutMs) => {
    let t0 = nano();
    let p = onMain(phase);
    while (!pred(p) && elapsed(t0) < timeoutMs) {
        java.lang.Thread.sleep(5);
        p = onMain(phase);
    }
    return p;
};
'''

# The MCP switch: what McpServerTool.connect() (turned on by hand) runs after its inspection, McpServerOwner.connect(false),
# reached through the tool's private field. Not tool.connect() itself: it shows a guide dialog when the opening ends in FAILED,
# which a stop can cause, and with the application context of a script that dialog crashes the host (MaterialDialog
# DialogException, bad window token). Not connectIfNotNormallyClosed() either: the automatic start honours the plugin's
# USER_STOPPED, which every stop sets, and stays STOPPED. detail() is the state of the owner's McpServerSessionController:
# "starting" from just before its plugin call (McpServerPluginHost.openServer) until the opening is published.
MCP_OWNER = r'''let tool = onMain(() => new org.autojs.autojs.app.tool.McpServerTool(app));
let ownerField = tool.getClass().getDeclaredField("owner");
ownerField.setAccessible(true);
let mcpOwner = ownerField.get(tool);
let ownerConnect = mcpOwner.getClass().getDeclaredMethod("connect", java.lang.Boolean.TYPE);
ownerConnect.setAccessible(true);
let controllerField = mcpOwner.getClass().getDeclaredField("controller");
controllerField.setAccessible(true);
let controller = controllerField.get(mcpOwner);
let manual = java.lang.reflect.Array.newInstance(java.lang.Object, 1);
manual[0] = java.lang.Boolean.FALSE;
let start = () => { ownerConnect.invoke(mcpOwner, manual); };
let stop = () => tool.disconnect();
let phase = () => String(tool.getState().getValue().getState().name());
let detail = () => String(controller.getStatus().getValue().getState());
let OPEN = "RUNNING";
let FAILED = ["FAILED", "INCOMPATIBLE", "HOST_UNAVAILABLE", "STOPPED"];
let idle = (p) => p === "STOPPED" || p === "FAILED";
'''

# An opening through a host entry point that owns its job (cancelled by stop() on the main thread).
OWNER_SCRIPT = PRELUDE + ON_MAIN + r'''__SETUP__
if (delay < 0) {
    state.calibration = [];
    for (let i = 0; i < 2; i++) {
        let t0 = nano();
        onMain(start);
        // start() may return before the state leaves idle (McpServerTool inspects the plugin first).
        waitPhase((p) => !idle(p), 10000);
        let p = waitPhase((p) => p === OPEN || FAILED.indexOf(p) >= 0, 60000);
        state.calibration.push({ phase: p, ms: elapsed(t0) });
        onMain(stop);
        waitPhase(idle, 20000);
        java.lang.Thread.sleep(1500);
    }
    let last = state.calibration[1];
    if (last.phase !== OPEN) fail("the opening ended in " + last.phase);
    state.openMs = last.ms;
    state.done = true;
} else {
    let box = {};
    onMain(() => { box.t0 = nano(); start(); });
    let wait = delay - elapsed(box.t0);
    if (wait > 0) java.lang.Thread.sleep(Math.round(wait));
    onMain(() => { box.phase = phase(); box.detail = detail(); state.stopMs = elapsed(box.t0); stop(); });
    state.phaseAtStop = box.phase;
    if (box.detail !== null) state.detailAtStop = box.detail;
    if (box.phase === OPEN) state.returnedMs = state.stopMs;
    // What the opening went through after the stop, until the owner is idle (it waits for the opening it cancelled).
    let seen = {};
    let t1 = nano();
    let p = onMain(phase);
    while (!idle(p) && elapsed(t1) < 20000) {
        seen[onMain(detail)] = true;
        java.lang.Thread.sleep(2);
        p = onMain(phase);
    }
    seen[onMain(detail)] = true;
    state.phaseAfter = p;
    if (box.detail !== null) state.detailsAfter = Object.keys(seen);
    java.lang.Thread.sleep(500);
    state.stopping = true;
}
__TEARDOWN__
save();
'''

# An opening the script calls itself; stopping the script engine interrupts its runBlocking (q59_late_open_check.py).
SESSION_SCRIPT = PRELUDE + r'''let suspending = (dispatcher, call) => Packages.kotlinx.coroutines.BuildersKt.runBlocking(dispatcher,
    new Packages.kotlin.jvm.functions.Function2({ invoke: function (scope, cont) { return call(cont); } }));
__SETUP__
if (delay < 0) {
    if (__COLD__) {
        let t0 = nano();
        close(open());
        state.openMs = elapsed(t0);
    } else {
        close(open());
        let t0 = nano();
        let second = open();
        state.openMs = elapsed(t0);
        close(second);
    }
    state.done = true;
    save();
} else {
    let engine = engines.myEngine();
    let t0 = nano();
    threads.start(function () {
        java.lang.Thread.sleep(delay);
        state.stopMs = elapsed(t0);
        state.stopping = true;
        save();
        engine.forceStop();
    });
    let it;
    try {
        it = open();
    } catch (e) {
        if (!state.stopping) {
            state.openError = String(e);
            save();
        }
        throw e;
    }
    state.returnedMs = elapsed(t0);
    close(it);
    save();
    sleep(30000);
}
'''

SETUPS = {
    "mcp": r'''let inspection = String(org.autojs.autojs.core.plugin.mcp.McpServerPluginInspector.INSTANCE.inspect(app).getState().name());
if (inspection !== "AVAILABLE") fail("MCP Server inspection: " + inspection);
''' + MCP_OWNER + r'''state.normallyClosed = !!tool.isNormallyClosed();
if (phase() === OPEN || phase() === "STARTING") fail("the MCP Server is already running");
''',
    "stove": r'''let inspection = String(org.autojs.autojs.core.plugin.agent.ThreeStoveAgentPluginInspector.INSTANCE.inspect(app).getState().name());
if (inspection !== "AVAILABLE") fail("3-Stove Agent inspection: " + inspection);
let owner = org.autojs.autojs.core.plugin.agent.ThreeStoveAgentConnectionOwner.Companion.get(app);
let start = () => { owner.connect(null); };
let stop = () => owner.disconnect();
let phase = () => String(owner.getState().getValue().getStatus().getState());
let OPEN = "attached";
let FAILED = ["failed"];
let idle = (p) => p === "detached" || p === "failed";
let detail = () => null;
if (phase() === OPEN) fail("the 3-Stove Agent link is already attached");
''',
    "archive": r'''let Registry = org.autojs.autojs.core.plugin.explorer.ExplorerActionRegistry.INSTANCE;
let Values = Packages.org.autojs.plugin.explorer.api.ExplorerActionValues;
let EntryPoint = org.autojs.autojs.core.plugin.explorer.ExplorerActionEntryPoint;
let surface = org.autojs.autojs.core.plugin.explorer.ExplorerSurface.MAIN_FILES;
let item = new org.autojs.autojs.model.explorer.ExplorerFileItem(__ARCHIVE__, null);
let entryPoint = null;
let action = null;
let entryPoints = [EntryPoint.DEFAULT_CLICK, EntryPoint.OVERFLOW_MENU];
for (let i = 0; i < entryPoints.length && action == null; i++) {
    let actions = Registry.actionsFor(surface, entryPoints[i], java.util.Collections.singletonList(item));
    for (let j = 0; j < actions.size(); j++) {
        let a = actions.get(j);
        if (a.getDescriptor().getPresentation() == Values.PRESENTATION_HOST_EXPLORER && String(a.getPackageName()) === __PLUGIN__) {
            entryPoint = entryPoints[i];
            action = a;
            break;
        }
    }
}
if (action == null) fail("no host-explorer archive action of " + __PLUGIN__ + " matches the archive");
let open = () => suspending(Packages.kotlin.coroutines.EmptyCoroutineContext.INSTANCE, (cont) => Registry.openArchive(app, surface, entryPoint, item, action,
    new org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveOpenRequestOptions(null), cont));
let close = (it) => { try { it.close(); } catch (e) { state.closeError = String(e); } };
''',
    "apkbuild": r'''let Host = org.autojs.autojs.apkbuilder.template.ApkBuilderTemplatePluginHost.INSTANCE;
let warnings = suspending(Packages.kotlinx.coroutines.Dispatchers.getIO(), (cont) => Host.unavailableWarnings(app, cont));
if (warnings.size() > 0) { state.skip = String(warnings.get(0)); save(); exit(); }
let open = () => {
    let opened = suspending(Packages.kotlinx.coroutines.Dispatchers.getIO(),
        (cont) => Host.openBuildSession(app, new Packages.org.autojs.plugin.apkbuilder.template.ApkBuildRequest(), null, null, cont));
    if (opened == null) fail("no APK Builder Template plugin opened a build session");
    return opened;
};
let close = (it) => {
    try { it.getSession().close(); } catch (e) { state.closeError = String(e); } finally { it.getBindingLease().close(); }
};
''',
    "q60": r'''let Host = org.autojs.autojs.core.plugin.mcp.McpServerPluginHost.INSTANCE;
// Warm what the call runs before its bindService (the host object, the inspection, runBlocking), so the cold part left is the
// plugin process starting: the window between bindService and the connection.
org.autojs.autojs.core.plugin.mcp.McpServerPluginInspector.INSTANCE.inspect(app);
suspending(Packages.kotlinx.coroutines.Dispatchers.getIO(), (cont) => 0);
let open = () => suspending(Packages.kotlinx.coroutines.Dispatchers.getIO(), (cont) => Host.getCapabilities(app, cont));
let close = (it) => {};
''',
}
TEARDOWNS = {
    "mcp": "onMain(() => tool.dispose());",
}

# Run in a fresh host after the mcp case: one opening that completes and its stop, so a plugin still serving a session the
# host dropped (a host before Q59 leaves its server listening, and a notification after the host died) is back in its normal
# stopped state; then the remembered switch state.
# MCP_OWNER stays at the top level: its let bindings inside a block would be out of reach of waitPhase.
RESTORE_MCP = PRELUDE + ON_MAIN + MCP_OWNER + r'''try {
    if (!idle(onMain(phase))) { onMain(stop); waitPhase(idle, 20000); }
    onMain(start);
    waitPhase((p) => !idle(p), 10000);
    state.reset = waitPhase((p) => p === OPEN || FAILED.indexOf(p) >= 0, 60000);
    onMain(stop);
    waitPhase(idle, 20000);
    onMain(() => { tool.setNormallyClosed(__VALUE__); state.normallyClosed = !!tool.isNormallyClosed(); tool.dispose(); });
} catch (e) {
    state.error = String(e);
}
state.done = true;
save();
'''


def log(text=""):
    print(text, flush=True)


def js(value):
    return json.dumps(value)


def script_for(case, delay, subs):
    if case in ("mcp", "stove"):
        source = OWNER_SCRIPT.replace("__TEARDOWN__", TEARDOWNS.get(case, ""))
    else:
        source = SESSION_SCRIPT.replace("__COLD__", "true" if case == "q60" else "false")
    source = source.replace("__SETUP__", SETUPS[case]).replace("__DELAY__", str(delay))
    for key, value in subs.items():
        source = source.replace(key, value)
    return source


def sweep_delays(open_ms, steps, start=0.0):
    """[steps] delays from [start] to 1.2 times [open_ms]; from 0 this is the sweep of q59_late_open_check.py."""
    if start <= 0:
        return q59.sweep_delays(open_ms, steps)
    top = max(1.0, open_ms * 1.2)
    low = min(top, open_ms * start)
    return sorted({round(low + (top - low) * i / max(1, steps - 1)) for i in range(steps)})


def q60_delays(cold_ms):
    """Cancellations across the cold pooled call; the ones after its bindService and before the plugin process connects count."""
    return sorted({max(1, round(cold_ms * f)) for f in Q60_FRACTIONS})


def large_zip(entries):
    """A zip of [entries] small stored files: the plugin reads its central directory while the opening call waits."""
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w", zipfile.ZIP_STORED) as z:
        for i in range(entries):
            z.writestr(f"d{i // 500:03d}/f{i:06d}.txt", f"{i}\n")
    return buffer.getvalue()


def records(dev, package):
    """The host's ConnectionRecords to each service of [package], as {simple service name: set of record ids}; parsed the
    way q59_late_open_check.connections() counts them."""
    found = {}
    service = None
    in_host = False
    for line in dev.shell(f"dumpsys activity services {package}").splitlines():
        text = line.strip()
        if text.startswith("* ServiceRecord{"):
            service = text.rstrip("}").split("/")[-1].rsplit(".", 1)[-1]
            in_host = False
        elif text.startswith("* Client AppBindRecord"):
            in_host = f":{walk.PACKAGE}/" in text
        elif text.startswith("* IntentBindRecord") or text.startswith("All Connections") or text.startswith("Connection bindings"):
            in_host = False
        elif in_host and service and text.startswith("ConnectionRecord{"):
            found.setdefault(service, set()).add(text[len("ConnectionRecord{"):].split()[0])
    return found


def services(dev, package):
    """The services of [package] the system keeps, as {simple service name: (in the foreground, start requested)}."""
    found = {}
    service = None
    for line in dev.shell(f"dumpsys activity services {package}").splitlines():
        text = line.strip()
        if text.startswith("* ServiceRecord{"):
            service = text.rstrip("}").split("/")[-1].rsplit(".", 1)[-1]
            found[service] = (False, False)
        elif text.startswith("* ") or text.startswith("Connection bindings"):
            service = None
        elif service and text.startswith("isForeground="):
            found[service] = (text.startswith("isForeground=true"), found[service][1])
        elif service and text.startswith("startRequested="):
            found[service] = (found[service][0], text.startswith("startRequested=true"))
    return found


def in_plugin_call(state):
    """Whether an mcp cancellation landed while the opening was in the plugin: its session controller was "starting" (from just
    before McpServerPluginHost.openServer) and never published the opened server afterwards. An opening the plugin refused
    (failed before the stop) does not count."""
    return (state.get("detailAtStop") == "starting" and "running" not in state.get("detailsAfter", ())
            and state.get("phaseAtStop") not in ("FAILED", "failed"))


def counts(found):
    return {name: len(ids) for name, ids in found.items()}


def new_records(baseline, settled):
    """Records left that the baseline did not have, service by service (a baseline record that went away offsets nothing)."""
    return sum(len(ids - baseline.get(name, set())) for name, ids in settled.items())


def verdict(baseline, settled):
    left = new_records(baseline, settled)
    return ("HELD" if left > 0 else "RELEASED"), left


class CaseResult(q59.CaseResult):
    @property
    def inside(self):
        return sum(1 for run in self.runs if run.get("inside"))

    @property
    def refused(self):
        return sum(1 for run in self.runs if run.get("openError") or run.get("phaseAtStop") in ("FAILED", "failed"))


def plugin_for(dev, case):
    """The plugin package [case] drives on [dev]: for the archive case the first of ARCHIVE_PLUGINS that is installed, or
    None when neither is; PLUGINS[case] for the others."""
    if case == "archive":
        return next((package for package in ARCHIVE_PLUGINS if q59.installed_version(dev, package) is not None), None)
    return PLUGINS[case]


def plugin_label(dev, case):
    """The case and the version of its plugin for the evidence header; the archive case also names the plugin it found."""
    package = plugin_for(dev, case)
    version = q59.installed_version(dev, package) if package else None
    if version is None:
        return f"{case} not installed"
    return f"{case} {version}" + (f" ({package})" if case == "archive" else "")


def prepare(dev, case, args, package):
    if case == "archive":
        local = HERE / "__pycache__" / "q59r.zip"
        local.parent.mkdir(exist_ok=True)
        local.write_bytes(large_zip(args.archive_entries))
        dev.adb("push", str(local), f"{DEVICE_DIR}/q59r.zip", check=True)
        local.unlink()
        return {"__ARCHIVE__": js(f"{DEVICE_DIR}/q59r.zip"), "__PLUGIN__": js(package)}
    return {}


class Skip(Exception):
    pass


def ready_after_stop(state):
    return state.get("stopping") or state.get("openError") or state.get("error")


def stopped(dev, package):
    """Whether Android keeps [package] in the stopped state (am force-stop) for user 0."""
    line = next((text for text in dev.shell(f"dumpsys package {package}").splitlines() if text.strip().startswith("User 0:")), "")
    return "stopped=true" in line


def run_sweep(case, dev, app, args, result, package):
    if case not in ("mcp", "stove"):
        # A cold plugin process. The owner cases leave the plugin as it is: their inspections report a force-stopped package
        # as not activated (ACTIVATION_REQUIRED) until something binds it again.
        dev.shell(f"am force-stop {package}")
    app.start_main(cold=True)
    subs = prepare(dev, case, args, package)
    baseline = records(dev, package)
    result.baseline = counts(baseline)
    calibration = q59.run_and_read(dev, app, f"q59r-{case}-calibrate.js", script_for(case, -1, subs),
                                   lambda s: s.get("done") or s.get("error") or s.get("skip"), timeout=180.0)
    if calibration.get("skip"):
        raise Skip(calibration["skip"])
    if calibration.get("error"):
        raise walk.WalkError(calibration["error"])
    if "closeError" in calibration:
        raise walk.WalkError(f"closing the calibration session failed: {calibration['closeError']}")
    result.open_ms = calibration["openMs"]
    result.normally_closed = calibration.get("normallyClosed")
    owner = case in ("mcp", "stove")
    for delay in sweep_delays(result.open_ms, args.owner_steps if owner else args.steps, args.owner_from if owner else 0.0):
        state = q59.run_and_read(dev, app, f"q59r-{case}-{delay}.js", script_for(case, delay, subs), ready_after_stop, timeout=90.0)
        if state.get("error"):
            raise walk.WalkError(f"delay {delay}: {state['error']}")
        time.sleep(2.5)
        state["inside"] = "returnedMs" not in state and "openError" not in state
        if case == "mcp":
            state["inPluginCall"] = in_plugin_call(state)
        now = records(dev, package)
        state["connections"] = counts(now)
        state["new"] = new_records(baseline, now)
        result.runs.append(state)
    result.after_runs = counts(records(dev, package))
    time.sleep(args.settle)
    settled = records(dev, package)
    result.settled = counts(settled)
    if case == "mcp":
        # A server opened for a cancelled caller keeps listening in the plugin (its foreground service) while the host lives.
        foreground = sorted(name for name, (fg, _) in services(dev, package).items() if fg)
        result.note = (f"cancelled while the opening was in the plugin in {sum(1 for run in result.runs if run.get('inPluginCall'))} "
                       f"of {len(result.runs)} runs; plugin services in the foreground after settling: "
                       f"{', '.join(foreground) or 'none'}; ")
    return baseline, settled


def run_q60(dev, app, args, result):
    package = PLUGINS["q60"]

    def cold():
        dev.shell(f"am force-stop {walk.PACKAGE}")
        dev.shell(f"am force-stop {package}")
        time.sleep(1)
        app.start_main(cold=True)
        time.sleep(2)

    cold()
    calibration = q59.run_and_read(dev, app, "q59r-q60-calibrate.js", script_for("q60", -1, {}),
                                   lambda s: s.get("done") or s.get("error"), timeout=120.0)
    if calibration.get("error"):
        raise walk.WalkError(calibration["error"])
    result.open_ms = calibration["openMs"]
    result.baseline, result.after_runs, result.settled = {}, {}, {}
    for delay in q60_delays(result.open_ms):
        cold()
        baseline = records(dev, package)
        dev.adb("logcat", "-c")
        state = q59.run_and_read(dev, app, f"q59r-q60-{delay}.js", script_for("q60", delay, {}), ready_after_stop, timeout=90.0)
        if state.get("error"):
            raise walk.WalkError(f"delay {delay}: {state['error']}")
        time.sleep(2.5)
        state["inside"] = "returnedMs" not in state and "openError" not in state
        after = records(dev, package)
        host_log = dev.adb("logcat", "-d", "-s", f"{Q60_TAG}:*").stdout
        if "getInfo failed" in host_log:
            state["landed"] = "before the connection"
        elif "onServiceConnected" in host_log and not state["inside"]:
            state["landed"] = "after the call returned"
        elif "onServiceConnected" in host_log:
            state["landed"] = "after the connection"
        else:
            state["landed"] = "before bindService" if "bindService" not in host_log else "unknown"
        time.sleep(args.settle)
        settled = records(dev, package)
        state["connections"] = counts(settled)
        state["bound"] = new_records(baseline, after) > 0
        state["phaseAtStop"] = state["landed"] + (", bound after it" if state["bound"] else "")
        state["new"] = new_records(baseline, settled)
        result.runs.append(state)
        for target, found in ((result.baseline, baseline), (result.after_runs, after), (result.settled, settled)):
            for name, n in counts(found).items():
                target[name] = target.get(name, 0) + n


def run_case(case, dev, app, args):
    result = CaseResult(case)
    result.normally_closed = None
    package = plugin_for(dev, case)
    if package is None:
        result.verdict = "SKIP"
        result.note = f"no archive plugin is installed (none of {', '.join(ARCHIVE_PLUGINS)})"
        return result
    if q59.installed_version(dev, package) is None:
        result.verdict = "SKIP"
        result.note = f"{package} is not installed"
        return result
    if case == "archive":
        result.note = f"plugin {package}; "
    was_stopped = stopped(dev, package)
    try:
        if case == "q60":
            run_q60(dev, app, args, result)
            left = sum(run["new"] for run in result.runs)
            window = sum(1 for run in result.runs if run["landed"] == "after the connection")
            result.verdict = "HELD" if left > 0 else ("RELEASED" if window else "MISSED")
            result.note = f"cancelled after the connection and before the call returned in {window} of {len(result.runs)} trials; "
        else:
            result.verdict, left = verdict(*run_sweep(case, dev, app, args, result, package))
        result.note = (result.note or "") + f"held={left}" + (f" refused={result.refused}" if result.refused else "")
    except Skip as e:
        result.verdict = "SKIP"
        result.note += str(e)
    except (walk.WalkError, subprocess.CalledProcessError, KeyError, ValueError) as e:
        result.verdict = "FAIL"
        result.note += str(e)
    finally:
        dev.shell(f"am force-stop {walk.PACKAGE}")
        time.sleep(1)
        if stopped(dev, package) and not was_stopped:
            result.note += " (the plugin was left in the stopped state)"
    return result


def restore_mcp(dev, app, value):
    app.start_main(cold=True)
    try:
        state = q59.run_and_read(dev, app, "q59r-mcp-restore.js",
                                 RESTORE_MCP.replace("__DELAY__", "0").replace("__VALUE__", js(bool(value))),
                                 lambda s: s.get("done"), timeout=90.0)
    except walk.WalkError as e:
        state = {"error": str(e)}
    dev.shell(f"am force-stop {walk.PACKAGE}")
    time.sleep(3)
    left = sorted(name for name, (_, started) in services(dev, PLUGINS["mcp"]).items() if started)
    restored = state.get("normallyClosed") == bool(value) and "error" not in state
    return restored, (f"reset opening {state.get('reset', '-')}" + (f", error {state['error']}" if "error" in state else "")
                      + f"; plugin services still started after the host stopped: {', '.join(left) or 'none'}")


def cleanup(dev, app):
    app.run_as(f"rm -f {RESULT}")
    dev.shell(f"rm -rf {DEVICE_DIR}")


def state_at_cancel(run):
    text = run.get("phaseAtStop", "-")
    if "detailAtStop" in run:
        text += f" (controller {run['detailAtStop']}{', in the plugin call' if run.get('inPluginCall') else ''})"
    return text


def write_evidence(path, header, results):
    lines = ["# Q59 (rest) and Q60 late plugin openings", ""]
    lines += [f"- {key}: {value}" for key, value in header.items()]
    lines += ["", "Connections are ConnectionRecords of the host to each plugin service; a case is HELD when records the baseline did "
              "not have are left after settling.", "",
              "| Case | Verdict | Opening (ms) | Cancellations | Before the opening completed | Baseline | After the cancellations | After settling |",
              "| --- | --- | --- | --- | --- | --- | --- | --- |"]
    for r in results:
        open_ms = "-" if r.open_ms is None else f"{r.open_ms:.0f}"
        lines.append(f"| {r.name} | {r.verdict} | {open_ms} | {len(r.runs)} | {r.inside} | {q59.describe(r.baseline)} | "
                     f"{q59.describe(r.after_runs)} | {q59.describe(r.settled)} |")
    for r in results:
        lines += ["", f"## {r.name}", "", r.note or "-"]
        if r.runs:
            lines += ["", "| Delay (ms) | Cancelled at (ms) | Opening completed at (ms) | Before completion | State at cancel | Connections | "
                      "New since baseline | Opening failed |",
                      "| --- | --- | --- | --- | --- | --- | --- | --- |"]
            for run in r.runs:
                stop = run.get("stopMs")
                returned = run.get("returnedMs")
                lines.append(f"| {run['delay']} | {'-' if stop is None else f'{stop:.0f}'} | "
                             f"{'-' if returned is None else f'{returned:.0f}'} | {'yes' if run.get('inside') else 'no'} | "
                             f"{state_at_cancel(run)} | {q59.describe(run['connections'])} | {run.get('new', '-')} | "
                             f"{run.get('openError', '-')} |")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("-s", "--serial", required=True)
    parser.add_argument("--tag", required=True)
    parser.add_argument("--cases", default=",".join(CASES))
    parser.add_argument("--steps", type=int, default=24)
    parser.add_argument("--owner-steps", type=int, default=40)
    parser.add_argument("--owner-from", type=float, default=0.0,
                        help="start the mcp / stove sweep at this fraction of the opening (its plugin calls come last)")
    parser.add_argument("--settle", type=float, default=40.0)
    parser.add_argument("--archive-entries", type=int, default=20000)
    parser.add_argument("--evidence", default=str(REPO / "docs" / "memory" / "evidence"))
    args = parser.parse_args()
    cases = [c.strip() for c in args.cases.split(",") if c.strip()]
    unknown = [c for c in cases if c not in CASES]
    if unknown:
        parser.error(f"unknown cases: {unknown}")

    dev = walk.Device(args.serial)
    app = walk.App(dev, None)
    dev.shell(f"mkdir -p {DEVICE_DIR}")
    model = dev.prop("ro.product.model")
    version_code = q59.installed_version(dev, walk.PACKAGE)
    header = {
        "Device": f"{model} ({args.serial}), Android {dev.prop('ro.build.version.release')}",
        "Host": version_code,
        "Tag": args.tag,
        "Date": datetime.datetime.now().strftime("%Y-%m-%d %H:%M"),
        "Plugins": ", ".join(plugin_label(dev, c) for c in cases),
        "Sweep": f"{args.steps} delays ({args.owner_steps} for mcp / stove, from {args.owner_from:g}) from 0 to 1.2 x the warm "
                 f"opening; q60: cold call "
                 f"cancelled at {Q60_FRACTIONS[0]:.2f} to {Q60_FRACTIONS[-1]:.2f} x its duration ({len(Q60_FRACTIONS)} trials); "
                 f"settle {args.settle:.0f} s",
        "Archive": f"generated zip, {args.archive_entries} stored entries",
    }
    log(f"device {header['Device']}, host {version_code}, tag {args.tag}")
    results = []
    normally_closed = None
    try:
        for case in cases:
            result = run_case(case, dev, app, args)
            results.append(result)
            if case == "mcp" and result.normally_closed is not None:
                normally_closed = result.normally_closed
            log(result.line())
    finally:
        if normally_closed is not None:
            restored, reset = restore_mcp(dev, app, normally_closed)
            header["MCP switch"] = f"remembered state normallyClosed={normally_closed} restored: {'yes' if restored else 'NO'} ({reset})"
            log(f"mcp switch state normallyClosed={normally_closed} restored={restored} ({reset})")
        cleanup(dev, app)
    code = version_code.split("(")[-1].rstrip(")") if version_code else "unknown"
    path = q59.evidence_path(args.evidence, model.replace(" ", "_"), code, args.tag)
    write_evidence(path, header, results)
    log(f"evidence: {path.relative_to(REPO) if path.is_relative_to(REPO) else path}")
    return 1 if any(r.verdict == "FAIL" for r in results) else 0


if __name__ == "__main__":
    sys.exit(main())
