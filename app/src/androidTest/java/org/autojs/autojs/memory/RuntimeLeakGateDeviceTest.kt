package org.autojs.autojs.memory

import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.os.Debug
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.util.Base64
import android.util.Log
import android.widget.Toast
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.JsonObject
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.accessibility.AccessibilityService
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs.core.plugin.speech.SpeechPluginHost
import org.autojs.autojs.core.debug.DebugAttachOptions
import org.autojs.autojs.core.debug.DebugCore
import org.autojs.autojs.core.debug.DebugEvent
import org.autojs.autojs.core.debug.DebugFrontend
import org.autojs.autojs.core.debug.DebugSession
import org.autojs.autojs.core.debug.EvaluateContext
import org.autojs.autojs.engine.JavaScriptEngine
import org.autojs.autojs.engine.ScriptEngine
import org.autojs.autojs.engine.ScriptEngineManager
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.ScriptExecutionListener
import org.autojs.autojs.execution.SimpleScriptExecutionListener
import org.autojs.autojs.memory.scenarios.GateEnvironment
import org.autojs.autojs.memory.scenarios.GateMode
import org.autojs.autojs.memory.scenarios.GateNativeProbe
import org.autojs.autojs.memory.scenarios.GateScenario
import org.autojs.autojs.memory.scenarios.GateScenarios
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.autojs.autojs.runtime.memory.StaticRegistries
import org.autojs.autojs.script.ScriptSource
import org.autojs.autojs.script.StringScriptSource
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.fail
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.lang.ref.WeakReference
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Runtime leak gate (docs/memory/ROADMAP.md D3, T1-T4). For every scenario and mode the runner
 * executes the script `warmups + iterations` times in this process, keeps only weak references to
 * each run's engines and ScriptRuntime (taken in EngineLifecycleCallback.onEngineRemove), forces
 * collection and checks that every runtime is gone, then compares the six measurements of T1.
 * A retained runtime triggers a heap dump and a shortest strong path analysis with shark.
 *
 * Results go to three places: an instrumentation status (key [STATUS_KEY]), logcat lines tagged
 * [LOG_TAG], and a JSON file in getExternalFilesDir("memory-gate"). Drive it with
 * tools/memory/run_gate.py, which starts one process per scenario and mode.
 *
 * Arguments (all optional): memoryGateRunId, memoryGateModes (normal,force), memoryGateWarmups (2),
 * memoryGateIterations (20), memoryGatePollMs (10000), memoryGateForceDelayMs (1000),
 * memoryGateKeepHprof (false), memoryGateAnalyze (true), memoryGateCapture (off), memoryGateAccessibilityWaitMs (0),
 * memoryGateMeminfo (phases: dumpsys meminfo at the start, after the warm-ups and at the end; runs: after every run too; off).
 *
 * zh-CN: 运行时泄漏门禁 (docs/memory/ROADMAP.md D3, T1-T4). 对每个场景与模式, 在本进程内执行脚本 `预热 + 计数` 次, 只保留每次运行的引擎与
 * ScriptRuntime 的弱引用 (在 EngineLifecycleCallback.onEngineRemove 中取得), 强制回收并确认 runtime 全部消失, 再比较 T1 的六项度量.
 * 有 runtime 残留时转储堆并用 shark 分析最短强引用链. 结果写到三处: instrumentation status, logcat 标记行与 memory-gate 目录的 JSON 文件.
 * 由 tools/memory/run_gate.py 驱动, 每个场景与模式各用一个进程.
 */
@RunWith(AndroidJUnit4::class)
class RuntimeLeakGateDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val arguments: Bundle = InstrumentationRegistry.getArguments()
    private val service get() = AutoJs.instance.scriptEngineService
    private val tracker = EngineTracker()
    private var loopback: GateLoopbackServer? = null

    /** The global listener of the current S17 run (protocol run), removed when the run ends. */
    @Volatile
    private var protocolListener: ScriptExecutionListener? = null

    /** The lease and the frontend of the current S18 run (debugged), closed when the run ends. */
    @Volatile
    private var debugLease: AutoCloseable? = null

    @Volatile
    private var debugFrontend: GateDebugFrontend? = null

    private val runId by lazy {
        (arguments.getString("memoryGateRunId") ?: "manual-${System.currentTimeMillis()}").also {
            require(it.matches(Regex("[A-Za-z0-9_-]{1,80}"))) { "memoryGateRunId must be a plain label" }
        }
    }
    private val modes by lazy {
        (arguments.getString("memoryGateModes") ?: "normal,force").split(',').filter { it.isNotBlank() }.map(GateMode::of).distinct()
    }
    private val warmups by lazy { integer("memoryGateWarmups", 2, 0, 5) }
    private val iterations by lazy { integer("memoryGateIterations", 20, 1, 100) }
    private val pollMs by lazy { integer("memoryGatePollMs", 10_000, 500, 60_000).toLong() }
    private val forceDelayMs by lazy { integer("memoryGateForceDelayMs", 1_000, 0, 30_000).toLong() }
    private val keepHprof by lazy { arguments.getString("memoryGateKeepHprof") == "true" }
    private val analyzeHeap by lazy { arguments.getString("memoryGateAnalyze") != "false" }
    private val captureAllowed by lazy { arguments.getString("memoryGateCapture") == "on" }
    private val accessibilityWaitMs by lazy { integer("memoryGateAccessibilityWaitMs", 0, 0, 900_000).toLong() }
    private val meminfoMode by lazy {
        (arguments.getString("memoryGateMeminfo") ?: "phases").also { require(it in setOf("off", "phases", "runs")) { "memoryGateMeminfo must be off, phases or runs" } }
    }

    @Before
    fun register() {
        service.registerEngineLifecycleCallback(tracker)
    }

    @After
    fun unregister() {
        service.unregisterEngineLifecycleCallback(tracker)
        loopback?.close()
        loopback = null
    }

    @Test fun s01EmptyScript() = gate("S1")
    @Test fun s02ThreadsAndPool() = gate("S2")
    @Test fun s03NestedTimers() = gate("S3")
    @Test fun s04aCaptureScreen() = gate("S4a")
    @Test fun s04bReadAndFindImage() = gate("S4b")
    @Test fun s04cCopyClipResize() = gate("S4c")
    @Test fun s04dMatchTemplateOneShot() = gate("S4d")
    @Test fun s04eThreadedImages() = gate("S4e")
    @Test fun s04fCaptureScreenNoRecycle() = gate("S4f")
    @Test fun s04gIntervalCaptureOcr() = gate("S4g")
    @Test fun s04hSharedCaptureSession() = gate("S4h")
    @Test fun s05UiWithWebView() = gate("S5")
    @Test fun s06Floaty() = gate("S6")
    @Test fun s07EventsKeysSensors() = gate("S7")
    @Test fun s07bSelectorFindLoop() = gate("S7b")
    @Test fun s08JavaAdapterAndDex() = gate("S8")
    @Test fun s09ExecScriptFileChain() = gate("S9")
    @Test fun s10HttpAndWebSocket() = gate("S10")
    @Test fun s11DeviceReceivers() = gate("S11")
    @Test fun s12PluginBinding() = gate("S12")
    @Test fun s13SpeechSession() = gate("S13")
    @Test fun s14ConsoleWindow() = gate("S14")
    @Test fun s15InjectableWebView() = gate("S15")
    @Test fun s16NestedUiScripts() = gate("S16")
    @Test fun s17ProtocolRun() = gate("S17")
    @Test fun s18DebuggedOnce() = gate("S18")

    private fun gate(id: String) {
        val scenario = GateScenarios.byId(id)
        val reports = modes.map { mode -> runScenario(scenario, mode).also(::emit) }
        val skipped = reports.filter { it.optString("status") == "skipped" }
        assumeFalse("Skipped: " + skipped.joinToString("; ") { texts(it.optJSONArray("reasons")) },
            skipped.size == reports.size)
        val failed = reports.filter { it.optString("status") in setOf("fail", "error") }
        if (failed.isNotEmpty()) {
            fail(failed.joinToString("; ") { report ->
                "${report.optString("scenario")} ${report.optString("mode")} ${report.optString("status")}: " +
                    texts(report.optJSONArray("reasons"))
            })
        }
    }

    // region Scenario run

    private fun runScenario(scenario: GateScenario, mode: GateMode): JSONObject {
        val report = header(scenario, mode)
        skipReason(scenario)?.let { reason ->
            return report.put("status", "skipped").put("reasons", JSONArray().put(reason))
        }
        val environment = environment(scenario)
        report.put("environment", JSONObject().put("accessibilityRunning", environment.accessibilityRunning)
            .put("accessibilityEnabledInSettings", accessibilityEnabledInSettings())
            .put("keyguardLocked", context.getSystemService(KeyguardManager::class.java).isKeyguardLocked)
            .put("interactive", context.getSystemService(PowerManager::class.java).isInteractive))
        if (scenario.needsAccessibility && !environment.accessibilityRunning) {
            return report.put("status", "skipped").put("reasons", JSONArray().put("the host accessibility service is not bound to the test process " +
                "(run with memoryGateAccessibilityWaitMs and turn the service off and on, ROADMAP appendix C Q9)"))
        }
        val warmups = scenario.warmups ?: this.warmups
        val iterations = scenario.iterations ?: this.iterations
        report.put("warmups", warmups).put("iterations", iterations)
        // UiAutomation stays away from scenarios that need the accessibility service; its first call connects, so it
        // happens before the first sample.
        // zh-CN: 需要无障碍服务的场景不使用 UiAutomation; 首次调用会建立连接, 因此放在首个采样之前.
        val meminfo = meminfoMode != "off" && !scenario.needsAccessibility && scenario.id != "S7"
        if (meminfo) GateNativeProbe.meminfo(instrumentation)
        warmRenderPipeline()
        val start = GateMetrics.sample()
        val nativeStart = nativeSnapshot(meminfo, instances = true)
        var baseline = start
        var nativeBaseline = nativeStart
        var registriesBaseline = StaticRegistries.counts()
        val runs = mutableListOf<RunRecord>()
        val runCounters = mutableListOf<JSONObject>()
        val samples = JSONArray()
        var budget = pollMs
        var retainedWithinBudget = 0
        for (index in 0 until warmups + iterations) {
            val warmup = index < warmups
            val sampler = GateNativeProbe.PeakSampler().apply { start() }
            val record = runOnce(scenario, environment, mode, index, warmup)
            record.nativePeakBytes = sampler.stop()
            val references = record.runtimes + record.engines
            record.clearMs = GateMetrics.awaitCleared(references, budget)
            if (record.clearMs == null && ++retainedWithinBudget >= REDUCED_BUDGET_AFTER) budget = REDUCED_BUDGET_MS
            val sample = GateMetrics.sample()
            val every = meminfoMode == "runs"
            val native = if (index == warmups - 1) nativeSnapshot(meminfo, instances = true) else nativeSnapshot(meminfo && every, instances = every)
            if (index == warmups - 1) {
                baseline = sample
                nativeBaseline = native
                registriesBaseline = StaticRegistries.counts()
            }
            samples.put(record.json().put("after", sample.json()).put("native", native))
            if (!warmup) runCounters += native
            runs += record
        }
        val measured = runs.filter { !it.warmup }
        GateMetrics.awaitCleared(measured.flatMap { it.runtimes + it.engines }, pollMs)
        val final = GateMetrics.sample()
        val nativeFinal = nativeSnapshot(meminfo, instances = true)
        val registriesFinal = StaticRegistries.counts()
        val retainedRuns = measured.filter { it.retained() }
        val retainedWarmups = runs.filter { it.warmup && it.retained() }
        val frameBytes = if (scenario.capture) context.resources.displayMetrics.let { it.widthPixels.toLong() * it.heightPixels * 4 } else 0L
        val thresholds = JSONObject().put("retained", 0).put("javaHeapDeltaBytes", JAVA_HEAP_LIMIT)
            .put("nativeHeapDeltaBytes", NATIVE_HEAP_LIMIT + frameBytes).put("scriptThreadDelta", 0)
            .put("rhinoContextDelta", 0).put("engines", start.engines)
        val metrics = JSONObject()
            .put("retained", retainedRuns.size)
            .put("retainedWarmups", retainedWarmups.size)
            .put("javaHeapDeltaBytes", final.javaHeapBytes - baseline.javaHeapBytes)
            .put("nativeHeapDeltaBytes", final.nativeHeapBytes - baseline.nativeHeapBytes)
            .put("scriptThreadDelta", final.scriptThreads - start.scriptThreads)
            .put("allThreadDelta", final.allThreads - start.allThreads)
            .put("rhinoContextDelta", if (final.rhinoContexts < 0 || start.rhinoContexts < 0) JSONObject.NULL else final.rhinoContexts - start.rhinoContexts)
            .put("engines", final.engines)
            .put("enginesBefore", start.engines)
            .put("notRemovedEngines", measured.sumOf { it.notRemoved })
            .put("scriptThreadNames", JSONArray(GateMetrics.liveThreads().filter(GateMetrics::isScriptThread).map { it.name }.distinct().take(20)))
        val native = nativeMetrics(nativeStart, nativeBaseline, nativeFinal, measured)
        metrics.put("native", native)
        // Process-wide registries (ROADMAP T7 / P4.2): every count back where it was at the end of the warm-ups.
        // zh-CN: 进程级注册表 (ROADMAP T7 / P4.2): 每项计数回到预热结束时的值.
        val registriesDelta = JSONObject()
        registriesFinal.forEach { (name, count) ->
            val delta = count - (registriesBaseline[name] ?: 0)
            if (delta != 0) registriesDelta.put(name, delta)
        }
        metrics.put("registries", JSONObject(registriesFinal)).put("registriesDelta", registriesDelta)
        val reasons = JSONArray()
        if (retainedRuns.isNotEmpty()) reasons.put("retained runtimes ${retainedRuns.size}/${measured.size}")
        if (metrics.getLong("javaHeapDeltaBytes") > JAVA_HEAP_LIMIT) reasons.put("java heap +${mb(metrics.getLong("javaHeapDeltaBytes"))} MB")
        if (metrics.getLong("nativeHeapDeltaBytes") > NATIVE_HEAP_LIMIT + frameBytes) reasons.put("native heap +${mb(metrics.getLong("nativeHeapDeltaBytes"))} MB")
        if (metrics.getInt("scriptThreadDelta") > 0) reasons.put("script threads +${metrics.getInt("scriptThreadDelta")}")
        if (final.rhinoContexts >= 0 && start.rhinoContexts >= 0 && final.rhinoContexts > start.rhinoContexts) reasons.put("rhino contexts +${final.rhinoContexts - start.rhinoContexts}")
        if (final.engines > start.engines) reasons.put("live engines ${final.engines} (before ${start.engines})")
        if (native.getInt("imagesLiveDelta") > 0) reasons.put("images not recycled +${native.getInt("imagesLiveDelta")}")
        if (native.getInt("openMediaImages") > 0) reasons.put("open media images ${native.getInt("openMediaImages")}")
        if (native.getLong("matsLiveDelta") > 0) reasons.put("live mats +${native.getLong("matsLiveDelta")}")
        registriesDelta.keys().forEach { name -> registriesDelta.getInt(name).takeIf { it > 0 }?.let { reasons.put("registry $name +$it") } }
        val judgesNodes = scenario.needsAccessibility || scenario.id == "S7" && environment.accessibilityRunning
        val nodesDelta = native.optJSONObject("instanceDeltasFromBaseline")?.opt("accessibilityNode") as? Number
        if (judgesNodes && nodesDelta != null && nodesDelta.toLong() > ACCESSIBILITY_NODE_SLACK) {
            reasons.put("accessibility nodes +$nodesDelta (vs end of warm-ups)")
        }
        // ROADMAP P4.4: classes, DEX loaders and WebViews of the scenarios that create them, against the end of the warm-ups.
        // zh-CN: ROADMAP P4.4: 会创建类, DEX 加载器与 WebView 的场景, 相对预热结束时判定.
        val instancesFromBaseline = native.optJSONObject("instanceDeltasFromBaseline")
        scenario.instanceLimits.forEach { (key, limit) ->
            val value = instancesFromBaseline?.opt(key) as? Number ?: return@forEach
            if (value.toLong() > limit) reasons.put("$key instances +$value (vs end of warm-ups, limit +$limit)")
        }
        val countersFromBaseline = JSONObject()
        scenario.counterLimits.forEach { (key, limit) ->
            val before = nativeBaseline.optLong(key, -1)
            val after = nativeFinal.optLong(key, -1)
            if (before < 0 || after < 0) return@forEach
            countersFromBaseline.put(key, after - before)
            if (after - before > limit) reasons.put("$key +${after - before} (vs end of warm-ups, limit +$limit)")
        }
        if (countersFromBaseline.length() > 0) native.put("counterDeltasFromBaseline", countersFromBaseline)
        val perRun = JSONObject()
        scenario.perRunCounterLimits.forEach { (key, limit) ->
            val values = (listOf(nativeBaseline) + runCounters).map { it.optLong(key, -1) }
            if (values.size < 2 || values.any { it < 0 }) return@forEach
            val steps = values.zipWithNext { a, b -> b - a }.sorted()
            val median = steps[steps.size / 2]
            perRun.put(key, JSONObject().put("median", median).put("max", steps.last()).put("runsGrowing", steps.count { it > 0 }))
            if (median > limit) reasons.put("$key grew in most runs: median +$median per run (limit +$limit)")
        }
        if (perRun.length() > 0) native.put("perRunCounterGrowth", perRun)
        scenario.failingStats.forEach { name ->
            // In normal mode every run must reach the check; a forced stop may come first.
            // zh-CN: 正常结束模式下每次运行都必须执行到检查; 强制停止可能先于检查发生.
            val missing = measured.count { name !in it.stats }
            if (mode == GateMode.NORMAL && missing > 0) reasons.put("script stat $name missing in $missing run(s)")
            val worst = measured.mapNotNull { it.stats[name] }.maxOrNull() ?: return@forEach
            if (worst > 0) reasons.put("script stat $name ${worst.toLong()}")
        }
        val errors = runs.flatMap { it.errors }.distinct()
        val stopErrors = runs.flatMap { it.stopErrors }.distinct()
        val unstarted = runs.count { !it.started }
        val timedOut = runs.count { it.forcedCleanup }
        if (errors.isNotEmpty()) reasons.put("script errors: " + errors.take(3).joinToString(" | "))
        if (unstarted > 0) reasons.put("runs not started in time $unstarted")
        if (timedOut > 0) reasons.put("runs that did not end in time $timedOut")
        val status = when {
            errors.isNotEmpty() || unstarted > 0 -> "error"
            reasons.length() > 0 -> "fail"
            else -> "pass"
        }
        if (stopErrors.isNotEmpty()) report.put("stopErrors", JSONArray(stopErrors.take(5)))
        report.put("interruptedRuns", runs.count { it.interrupted > 0 })
        thresholds.put("imagesLiveDelta", 0).put("openMediaImages", 0).put("matsLiveDelta", 0).put("registriesDelta", 0)
        if (judgesNodes) thresholds.put("accessibilityNodeDelta", ACCESSIBILITY_NODE_SLACK)
        scenario.instanceLimits.forEach { (key, limit) -> thresholds.put("${key}InstanceDelta", limit) }
        scenario.counterLimits.forEach { (key, limit) -> thresholds.put("${key}Delta", limit) }
        scenario.perRunCounterLimits.forEach { (key, limit) -> thresholds.put("${key}MedianPerRun", limit) }
        scenario.failingStats.forEach { name -> thresholds.put("stat:$name", 0) }
        report.put("status", status).put("reasons", reasons).put("metrics", metrics).put("thresholds", thresholds)
            .put("start", start.json()).put("baseline", baseline.json()).put("final", final.json()).put("samples", samples)
            .put("nativeStart", nativeStart).put("nativeBaseline", nativeBaseline).put("nativeFinal", nativeFinal)
        if (retainedRuns.isNotEmpty() || retainedWarmups.isNotEmpty()) report.put("heap", heapEvidence(scenario, mode))
        return report
    }

    /**
     * The first window this process draws (a toast, an Activity, a floating window) initializes the render pipeline
     * (hwui / EGL) once, which costs 3-22 MB of native heap in the gate reports. Below API 30 the process draws its
     * text toasts itself, so the error toast that ScriptEngineService shows for a TimerCallbackRejectedException in a
     * force-stopped run used to appear as a one-time native step in a measured run (ROADMAP appendix A, P3 N1). One
     * toast before the first sample moves that cost out of the measurement; it changes nothing in the host.
     * zh-CN: 本进程首次绘制窗口 (Toast, Activity, 悬浮窗) 时会一次性初始化渲染管线 (hwui / EGL), 门禁报告中为 3-22 MB 原生堆.
     * API 30 以下文本 Toast 由本进程自行绘制, 因此强制停止的运行中 TimerCallbackRejectedException 触发 ScriptEngineService 弹出的错误 Toast,
     * 曾在计数运行中表现为一次性原生台阶 (路线图附录 A, P3 N1). 在首个采样前弹一次 Toast, 把这部分开销移出度量; 不改变宿主的任何行为.
     */
    private fun warmRenderPipeline() {
        if (renderPipelineWarmed) return
        renderPipelineWarmed = true
        instrumentation.runOnMainSync { Toast.makeText(context, RENDER_WARMUP_TEXT, Toast.LENGTH_SHORT).show() }
        SystemClock.sleep(RENDER_WARMUP_MS)
    }

    /**
     * Host counters after every run; dumpsys meminfo and instance counts only where asked (they take 0.1-1 s).
     * zh-CN: 每次运行后的宿主计数器; dumpsys meminfo 与实例数只在需要时采集 (各需 0.1-1 s).
     */
    private fun nativeSnapshot(meminfo: Boolean, instances: Boolean): JSONObject {
        val snapshot = GateNativeProbe.counters()
        if (meminfo) GateNativeProbe.meminfo(instrumentation)?.let { snapshot.put("meminfo", it) }
        if (instances) snapshot.put("instances", GateNativeProbe.instanceCounts())
        return snapshot
    }

    /**
     * Native detail of a scenario (ROADMAP P3.1): counters against the start (images, open media images) or the
     * sample after the warm-ups (Mats, meminfo categories), instance count deltas, the largest native peak inside a
     * measured run and the maximum of each script statistic.
     * zh-CN: 场景的原生明细 (路线图 P3.1): 计数器相对开始 (图像, 未关闭的 media image) 或预热后的采样 (Mat, meminfo 分类) 的增量,
     * 实例数增量, 计数运行内的最大原生峰值, 以及每项脚本统计的最大值.
     */
    private fun nativeMetrics(start: JSONObject, baseline: JSONObject, final: JSONObject, measured: List<RunRecord>): JSONObject {
        val result = JSONObject()
            .put("imagesLiveDelta", final.getInt("imagesLive") - start.getInt("imagesLive"))
            .put("openMediaImages", final.getInt("openMediaImages"))
            .put("matsLiveDelta", final.getLong("matsLive") - baseline.getLong("matsLive"))
            .put("matsCreated", final.getLong("matsCreated") - baseline.getLong("matsCreated"))
            .put("nativePeakMaxBytes", measured.maxOfOrNull { it.nativePeakBytes } ?: 0L)
        val before = baseline.optJSONObject("meminfo")
        val after = final.optJSONObject("meminfo")
        if (before != null && after != null) {
            val deltas = JSONObject()
            after.keys().forEach { key -> if (key.endsWith("Kb") && before.has(key)) deltas.put(key, after.getLong(key) - before.getLong(key)) }
            result.put("meminfoDeltaKb", deltas)
        }
        val last = final.optJSONObject("instances")
        instanceDeltas(start.optJSONObject("instances"), last)?.let { result.put("instanceDeltas", it) }
        instanceDeltas(baseline.optJSONObject("instances"), last)?.let { result.put("instanceDeltasFromBaseline", it) }
        val stats = JSONObject()
        measured.flatMap { it.stats.entries }.groupBy({ it.key }, { it.value }).forEach { (key, values) ->
            stats.put(key, values.maxOf { it })
        }
        if (stats.length() > 0) result.put("scriptStatsMax", stats)
        return result
    }

    /** Instance count deltas per class (null where VMDebug was unavailable). zh-CN: 每个类的实例数增量 (VMDebug 不可用时为 null). */
    private fun instanceDeltas(first: JSONObject?, last: JSONObject?): JSONObject? {
        if (first == null || last == null) return null
        val deltas = JSONObject()
        last.keys().forEach { key ->
            val a = first.optLong(key, -1)
            val b = last.optLong(key, -1)
            deltas.put(key, if (a < 0 || b < 0) JSONObject.NULL else b - a)
        }
        return deltas
    }

    private fun runOnce(scenario: GateScenario, environment: GateEnvironment, mode: GateMode, index: Int, warmup: Boolean): RunRecord {
        val window = IterationWindow()
        tracker.window = window
        val begun = SystemClock.elapsedRealtime()
        val ready = AtomicBoolean(false)
        val started = CountDownLatch(1)
        val outcome = RunOutcome()
        val errors = outcome.errors
        try {
            val marker = launch(scenario, environment, mode, index, ready, started, outcome)
            val startedInTime = started.await(START_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            var forceTriggered = false
            if (mode == GateMode.FORCE && startedInTime && errors.isEmpty()) {
                awaitCondition(READY_TIMEOUT_MS) { ready.get() && window.created() >= scenario.expectedEngines }
                SystemClock.sleep(forceDelayMs)
                outcome.stopping.set(true)
                if (scenario.protocolRun) protocolStop(marker) else window.forceStopAlive()
                forceTriggered = true
            }
            val timeout = if (mode == GateMode.FORCE) FORCE_END_TIMEOUT_MS else scenario.normalTimeoutMs
            var ended = awaitCondition(timeout) {
                window.allRemoved() && (window.created() >= scenario.expectedEngines || errors.isNotEmpty() || !startedInTime)
            }
            var forcedCleanup = false
            if (!ended) {
                forcedCleanup = true
                outcome.stopping.set(true)
                window.forceStopAlive()
                ended = awaitCondition(FORCE_END_TIMEOUT_MS) { window.allRemoved() }
            }
            if (scenario.debugged) endDebugging(mode, outcome)
            return RunRecord(
                index = index, warmup = warmup, started = startedInTime, forceTriggered = forceTriggered,
                forcedCleanup = forcedCleanup, ended = ended, durationMs = SystemClock.elapsedRealtime() - begun,
                created = window.created(), notRemoved = window.notRemoved(), errors = errors.toList(),
                stopErrors = outcome.stopErrors.toList(), interrupted = outcome.interrupted.get(),
                runtimes = window.runtimeReferences(), engines = window.engineReferences(),
                stats = outcome.stats.mapValues { (it.value as? Number)?.toDouble() ?: 0.0 },
            )
        } finally {
            tracker.window = null
            protocolListener?.let { service.unregisterGlobalScriptExecutionListener(it) }
            protocolListener = null
            debugLease?.let { runCatching { it.close() } }
            debugLease = null
            debugFrontend = null
        }
    }

    // S18: the run has ended; the lease closes and what the debug core still holds becomes script statistics (all must be 0).
    // zh-CN: S18: 运行已结束; 关闭租约, 调试核心仍持有的东西记为脚本统计 (都必须为 0).
    private fun endDebugging(mode: GateMode, outcome: RunOutcome) {
        val frontend = debugFrontend
        debugLease?.close()
        debugLease = null
        debugFrontend = null
        val core = DebugCore.instance
        outcome.stats["debugTargetsLeft"] = core.targets().size.toDouble()
        outcome.stats["debugEnabled"] = if (core.isEnabled) 1.0 else 0.0
        outcome.stats["debugUiThreadPaused"] = if (DebugCore.isUiThreadPaused) 1.0 else 0.0
        outcome.stats["debugInspectFailures"] = (frontend?.failures?.get() ?: 1).toDouble()
        val stops = frontend?.stops?.get() ?: 0
        outcome.stats["debugStops"] = stops.toDouble()
        outcome.stats["debugMissedStops"] = if (mode == GateMode.NORMAL) maxOf(0, DEBUG_STOPS - stops).toDouble() else 0.0
    }

    /**
     * The frontend of S18: inspects each stop on the stopped thread (frames, scopes, variables, an evaluation) and resumes it.
     * zh-CN: S18 的前端: 在停下的线程上检查每次停下 (帧, 作用域, 变量, 一次求值) 后继续.
     */
    class GateDebugFrontend : DebugFrontend {
        override val label = "memory-gate"
        val session = AtomicReference<DebugSession>()
        val stops = java.util.concurrent.atomic.AtomicInteger()
        val failures = java.util.concurrent.atomic.AtomicInteger()

        override fun onEvent(event: DebugEvent) {
            if (event !is DebugEvent.Stopped) return
            val session = session.get() ?: return
            stops.incrementAndGet()
            try {
                val frame = session.stackFrames(event.threadId, 0, 1).frames.first()
                session.scopes(frame.id).forEach { session.variables(it.variablesReference) }
                session.evaluate("typeof total", frame.id, EvaluateContext.WATCH)
            } catch (e: Exception) {
                failures.incrementAndGet()
            } finally {
                runCatching { session.resume() }
            }
        }
    }

    /** Kept in its own frame so that no local of the test method references the execution. Returns the run's marker. */
    private fun launch(
        scenario: GateScenario, environment: GateEnvironment, mode: GateMode, index: Int,
        ready: AtomicBoolean, started: CountDownLatch, outcome: RunOutcome,
    ): String {
        val marker = "memory-gate-${scenario.id}-${mode.label}-$index-${UUID.randomUUID()}"
        val listener = object : SimpleScriptExecutionListener() {
            override fun onStart(execution: ScriptExecution) {
                (execution.engine as? JavaScriptEngine)?.runtime?.apply {
                    putProperty(GateScenario.READY_PROPERTY, ready)
                    putProperty(GateScenario.STATS_PROPERTY, outcome.stats)
                }
                started.countDown()
            }

            override fun onException(execution: ScriptExecution, e: Throwable) {
                // An interrupt is how exit() and forceStop end a script; exceptions raised while the runner
                // is stopping the script are shutdown noise, kept apart from errors that invalidate the run.
                // zh-CN: 中断是 exit() 与 forceStop 结束脚本的方式; 运行器停止脚本期间抛出的异常属于停止过程的噪声, 与使本次运行无效的错误分开记录.
                val text = (e.javaClass.simpleName + ": " + e.message).take(300)
                when {
                    ScriptInterruptedException.causedByInterrupt(e) -> outcome.interrupted.incrementAndGet()
                    outcome.stopping.get() -> outcome.stopErrors += text
                    else -> outcome.errors += text
                }
                started.countDown()
            }
        }
        if (scenario.protocolRun) {
            // The handler starts the script itself (ExecutionConfig of a remote script), so the listener is global for the run
            // and only follows this run's source. zh-CN: 处理器自行启动脚本 (远程脚本的执行配置), 因此监听器在本次运行期间为全局, 只跟随本次的源.
            val relay = MarkerListener(marker, listener)
            protocolListener = relay
            service.registerGlobalScriptExecutionListener(relay)
            AutoJs.instance.devPluginService.responseHandler.handle(protocolCommand("run", marker, scenario.source(environment, mode, marker)))
            return marker
        }
        val config = ExecutionConfig().apply {
            workingDirectory = environment.workDir
            if (scenario.ui) intentFlags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        if (scenario.debugged) {
            // A launch request held until the frontend ends its configuration, as the editor starts its run (3-Probe P1.9).
            // zh-CN: 被持有到前端结束配置的 launch 请求, 与编辑器启动其运行的方式相同 (3-Probe P1.9).
            val core = DebugCore.instance
            val lease = core.enableDebugging()
            debugLease = lease
            val frontend = GateDebugFrontend()
            debugFrontend = frontend
            val request = core.launchRequest(frontend, DebugAttachOptions())
            config.debugRequest = request
            service.execute(StringScriptSource(marker, scenario.source(environment, mode, marker)), listener, config)
            val session = request.session
            if (session == null) {
                outcome.errors += "the run did not take the debug request"
            } else {
                frontend.session.set(session)
                session.configurationDone()
            }
            return marker
        }
        service.execute(StringScriptSource(marker, scenario.source(environment, mode, marker)), listener, config)
        return marker
    }

    /** A v1 command as the extension sends it; the file name carries the marker, which becomes the source name. */
    private fun protocolCommand(command: String, marker: String, script: String? = null) = JsonObject().apply {
        addProperty("type", "command")
        add("data", JsonObject().apply {
            addProperty("command", command)
            addProperty("id", "memory-gate/$marker.js")
            addProperty("name", "$marker.js")
            if (script != null) addProperty("script", script)
        })
    }

    private fun protocolStop(marker: String) {
        AutoJs.instance.devPluginService.responseHandler.handle(protocolCommand("stop", marker))
    }

    private class MarkerListener(private val marker: String, private val delegate: ScriptExecutionListener) : ScriptExecutionListener {
        private fun ours(execution: ScriptExecution) = runCatching { execution.source?.name }.getOrNull() == marker

        override fun onStart(execution: ScriptExecution) {
            if (ours(execution)) delegate.onStart(execution)
        }

        override fun onSuccess(execution: ScriptExecution, result: Any?) {
            if (ours(execution)) delegate.onSuccess(execution, result)
        }

        override fun onException(execution: ScriptExecution, e: Throwable) {
            if (ours(execution)) delegate.onException(execution, e)
        }
    }

    private fun awaitCondition(timeoutMs: Long, condition: () -> Boolean): Boolean {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            if (condition()) return true
            SystemClock.sleep(50)
        }
        return condition()
    }

    // endregion

    // region Scenario requirements and fixtures

    private fun skipReason(scenario: GateScenario): String? = when (scenario.id) {
        "S4a", "S4f", "S4h" -> captureSkipReason()
        "S4g" -> captureSkipReason() ?: pluginSkipReason(GateScenarios.MLKIT_OCR_PLUGIN_PACKAGE)
        "S6", "S14" -> if (Settings.canDrawOverlays(context)) null else "the host has no overlay permission"
        "S12" -> pluginSkipReason()
        "S13" -> speechSkipReason()
        else -> null
    }

    private fun captureSkipReason(): String? = if (captureAllowed) null else "screen capture needs MediaProjection consent for every run; " +
        "pass memoryGateCapture=on once the maintainer has agreed how consent is given"

    // S13 needs a speech plugin the host may use: 3-Macaw Speech or 3-Stone AI, installed, enabled and authorized (appendix C Q13).
    // zh-CN: S13 需要宿主可用的语音插件: 3-Macaw Speech 或 3-Stone AI, 已安装, 已启用且已授权 (附录 C Q13).
    private fun speechSkipReason(): String? {
        val available = runCatching { runBlocking { SpeechPluginHost.isAvailable(context) } }.getOrDefault(false)
        return if (available) null else "no speech plugin (3-Macaw Speech or 3-Stone AI) is installed, enabled and authorized"
    }

    private fun pluginSkipReason(name: String = GateScenarios.PLUGIN_PACKAGE): String? {
        try {
            context.packageManager.getPackageInfo(name, 0)
        } catch (_: Exception) {
            return "official plugin $name is not installed"
        }
        if (!PluginEnableStore.isEnabled(context, name, defaultEnabled = true)) return "plugin $name is disabled in Plugin Center"
        if (!PluginTrustManager.isAuthorized(context, name)) return "plugin $name is not authorized"
        return null
    }

    private fun environment(scenario: GateScenario): GateEnvironment {
        val dir = File(context.filesDir, "memory-gate").apply { mkdirs() }
        val big = File(dir, "big.png")
        val small = File(dir, "small.png")
        if (!big.isFile || !small.isFile) writeFixtureImages(big, small)
        val dex = File(dir, "probe.dex").apply { if (!isFile) writeBytes(Base64.decode(PROBE_DEX, Base64.DEFAULT)) }
        val chain = File(dir, "chain.js").apply { writeText(GateScenarios.chainScript(path)) }
        if (scenario.id == "S10" && loopback == null) loopback = GateLoopbackServer()
        return GateEnvironment(
            workDir = dir.path, bigImage = big.path, smallImage = small.path, dexFile = dex.path, chainScript = chain.path,
            httpUrl = loopback?.httpUrl, webSocketUrl = loopback?.webSocketUrl,
            accessibilityRunning = accessibilityRunning(scenario),
            pluginPackage = GateScenarios.PLUGIN_PACKAGE,
        )
    }

    /**
     * Instrumentation kills the host process when it starts and finishes, so the system lists the host
     * accessibility service as crashed and does not bind it to the instrumented process. With
     * memoryGateAccessibilityWaitMs set, S7 waits that long and shows a toast asking the maintainer to turn the
     * service off and on again on the phone (ROADMAP appendix C Q9); the test never changes the setting itself.
     * zh-CN: instrumentation 在启动和结束时会杀掉宿主进程, 系统因此把宿主无障碍服务记为崩溃, 不再绑定到被测进程.
     * 设置 memoryGateAccessibilityWaitMs 后, S7 等待该时长并弹出 Toast, 请维护者在手机上把服务关掉再打开 (ROADMAP 附录 C Q9); 测试本身从不改动该设置.
     */
    private fun accessibilityRunning(scenario: GateScenario): Boolean {
        fun bound() = runCatching { AccessibilityService.hasInstance() }.getOrDefault(false)
        if ((scenario.id != "S7" && !scenario.needsAccessibility) || accessibilityWaitMs <= 0 || bound()) return bound()
        val deadline = SystemClock.elapsedRealtime() + accessibilityWaitMs
        while (SystemClock.elapsedRealtime() < deadline) {
            instrumentation.runOnMainSync { Toast.makeText(context, ACCESSIBILITY_PROMPT, Toast.LENGTH_LONG).show() }
            if (awaitCondition(4_000) { bound() }) return true
        }
        return bound()
    }

    private fun accessibilityEnabledInSettings(): Boolean =
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':').any { it.startsWith(context.packageName + "/") }

    private fun writeFixtureImages(big: File, small: File) {
        val bitmap = Bitmap.createBitmap(480, 480, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint()
        for (y in 0 until 480 step 16) for (x in 0 until 480 step 16) {
            paint.color = Color.rgb((x * 7 + y) % 256, (y * 5 + x / 2) % 256, (x + y * 3) % 256)
            canvas.drawRect(x.toFloat(), y.toFloat(), x + 16f, y + 16f, paint)
        }
        val crop = Bitmap.createBitmap(bitmap, 208, 208, 48, 48)
        big.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        small.outputStream().use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
        crop.recycle()
        bitmap.recycle()
    }

    // endregion

    // region Heap evidence and output

    private fun heapEvidence(scenario: GateScenario, mode: GateMode): JSONObject {
        val result = JSONObject()
        val dir = outputDir()
        val hprof = File(dir, "$runId-${scenario.id}-${mode.label}.hprof")
        try {
            GateMetrics.forceGc()
            val dumpStarted = SystemClock.elapsedRealtime()
            Debug.dumpHprofData(hprof.path)
            result.put("dumpMs", SystemClock.elapsedRealtime() - dumpStarted).put("hprof", hprof.path)
            if (analyzeHeap) {
                result.put("analysis", GateHeapPathAnalyzer.analyze(hprof))
            } else {
                result.put("analysis", JSONObject().put("skipped", "memoryGateAnalyze=false"))
            }
        } catch (error: Throwable) {
            result.put("error", (error.javaClass.simpleName + ": " + error.message).take(600))
        } finally {
            if (!keepHprof) {
                hprof.delete()
                result.put("hprofKept", false)
            } else {
                result.put("hprofKept", hprof.isFile)
            }
        }
        return result
    }

    private fun header(scenario: GateScenario, mode: GateMode): JSONObject {
        val activityManager = context.getSystemService(ActivityManager::class.java)
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        @Suppress("DEPRECATION")
        val versionCode = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        return JSONObject()
            .put("schemaVersion", SCHEMA_VERSION)
            .put("suite", "memory-gate")
            .put("runId", runId)
            .put("scenario", scenario.id)
            .put("title", scenario.title)
            .put("hypotheses", scenario.hypotheses)
            .put("notes", scenario.notes)
            .put("mode", mode.label)
            .put("modeCode", mode.code)
            .put("warmups", warmups)
            .put("iterations", iterations)
            .put("pollMs", pollMs)
            .put("forceDelayMs", forceDelayMs)
            .put("device", JSONObject().put("manufacturer", Build.MANUFACTURER).put("model", Build.MODEL)
                .put("api", Build.VERSION.SDK_INT).put("release", Build.VERSION.RELEASE)
                .put("lowRam", activityManager.isLowRamDevice).put("memoryClassMb", activityManager.memoryClass)
                .put("largeMemoryClassMb", activityManager.largeMemoryClass).put("process64Bit", Process.is64Bit()))
            .put("host", JSONObject().put("package", context.packageName).put("versionName", info.versionName).put("versionCode", versionCode))
            .put("pid", Process.myPid())
            .put("recordedWallMs", System.currentTimeMillis())
            .put("methodology", METHODOLOGY)
    }

    private fun emit(report: JSONObject) {
        val text = report.toString()
        val id = "${report.optString("scenario")}-${report.optString("mode")}"
        instrumentation.sendStatus(STATUS_CODE, Bundle().apply { putString(STATUS_KEY, text) })
        val metrics = report.optJSONObject("metrics")
        Log.i(LOG_TAG, "SUMMARY $runId $id ${report.optString("status")} " + (metrics?.let {
            "retained=${it.opt("retained")} javaHeap=${it.opt("javaHeapDeltaBytes")} nativeHeap=${it.opt("nativeHeapDeltaBytes")} " +
                "threads=${it.opt("scriptThreadDelta")} contexts=${it.opt("rhinoContextDelta")} engines=${it.opt("engines")}"
        } ?: texts(report.optJSONArray("reasons"))))
        val chunks = text.chunked(LOG_CHUNK)
        chunks.forEachIndexed { i, chunk -> Log.i(LOG_TAG, "JSON $runId $id ${i + 1}/${chunks.size} $chunk") }
        runCatching { File(outputDir(), "$runId-$id.json").writeText(report.toString(2)) }
            .onFailure { Log.w(LOG_TAG, "Cannot write the report file", it) }
    }

    private fun outputDir(): File = (context.getExternalFilesDir("memory-gate") ?: File(context.filesDir, "memory-gate-out")).apply { mkdirs() }

    private fun integer(name: String, fallback: Int, minimum: Int, maximum: Int): Int =
        (arguments.getString(name)?.toIntOrNull() ?: fallback).also { require(it in minimum..maximum) { "$name is out of range" } }

    private fun texts(array: JSONArray?): String =
        if (array == null) "" else (0 until array.length()).joinToString(", ") { array.optString(it) }

    private fun mb(bytes: Long) = String.format(java.util.Locale.ROOT, "%.2f", bytes / 1048576.0)

    // endregion

    // region Engine tracking

    /** Receives engine lifecycle events for the run in progress; holds no strong reference to an engine. */
    private class EngineTracker : ScriptEngineManager.EngineLifecycleCallback {
        @Volatile
        var window: IterationWindow? = null

        override fun onEngineCreate(engine: ScriptEngine<out ScriptSource>) {
            window?.created(engine)
        }

        override fun onEngineRemove(engine: ScriptEngine<out ScriptSource>) {
            window?.removed(engine)
        }
    }

    private class IterationWindow {
        private class Tracked(engine: ScriptEngine<*>) {
            val engine = WeakReference<ScriptEngine<*>>(engine)

            @Volatile
            var removed = false

            @Volatile
            var runtime: WeakReference<ScriptRuntime>? = null
        }

        private val entries = CopyOnWriteArrayList<Tracked>()

        fun created(engine: ScriptEngine<*>) {
            entries += Tracked(engine)
        }

        fun removed(engine: ScriptEngine<*>) {
            val tracked = entries.firstOrNull { it.engine.get() === engine } ?: return
            tracked.runtime = (engine as? JavaScriptEngine)?.runtime?.let { WeakReference(it) }
            tracked.removed = true
        }

        fun created() = entries.size
        fun allRemoved() = entries.all { it.removed }
        fun notRemoved() = entries.count { !it.removed }
        fun runtimeReferences(): List<WeakReference<*>> = entries.mapNotNull { it.runtime }
        fun engineReferences(): List<WeakReference<*>> = entries.map { it.engine }

        /** Stops the engines still alive on the main thread, as the task list's stop button does. */
        fun forceStopAlive() {
            val alive = entries.filter { !it.removed }.map { it.engine }
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                alive.forEach { reference -> reference.get()?.let { runCatching { it.forceStop() } } }
            }
        }
    }

    private class RunOutcome {
        val errors = ConcurrentLinkedQueue<String>()
        val stopErrors = ConcurrentLinkedQueue<String>()
        val interrupted = java.util.concurrent.atomic.AtomicInteger()
        val stopping = AtomicBoolean(false)

        /** Values the script reports through gateStat(name, value). zh-CN: 脚本经 gateStat(name, value) 报告的数值. */
        val stats = ConcurrentHashMap<String, Any>()
    }

    private class RunRecord(
        val index: Int,
        val warmup: Boolean,
        val started: Boolean,
        val forceTriggered: Boolean,
        val forcedCleanup: Boolean,
        val ended: Boolean,
        val durationMs: Long,
        val created: Int,
        val notRemoved: Int,
        val errors: List<String>,
        val stopErrors: List<String>,
        val interrupted: Int,
        val runtimes: List<WeakReference<*>>,
        val engines: List<WeakReference<*>>,
        val stats: Map<String, Double>,
    ) {
        var clearMs: Long? = null
        var nativePeakBytes = 0L

        fun retained() = runtimes.any { it.get() != null } || engines.any { it.get() != null }

        fun json(): JSONObject = JSONObject()
            .put("index", index)
            .put("warmup", warmup)
            .put("started", started)
            .put("forceTriggered", forceTriggered)
            .put("forcedCleanup", forcedCleanup)
            .put("ended", ended)
            .put("durationMs", durationMs)
            .put("engines", created)
            .put("notRemoved", notRemoved)
            .put("clearedMs", clearMs ?: JSONObject.NULL)
            .put("errors", JSONArray(errors))
            .put("stopErrors", JSONArray(stopErrors))
            .put("interrupted", interrupted)
            .put("nativePeakBytes", nativePeakBytes)
            .put("stats", JSONObject(stats))
    }

    // endregion

    companion object {
        const val STATUS_KEY = "aj6mem_json"

        /** The debugger statements S18 passes in normal mode: four on the script thread, one on its worker. */
        private const val DEBUG_STOPS = 5
        const val STATUS_CODE = 2
        const val LOG_TAG = "AJ6MEM"
        private const val SCHEMA_VERSION = 2
        private const val LOG_CHUNK = 3000
        private const val JAVA_HEAP_LIMIT = 2L * 1024 * 1024
        private const val NATIVE_HEAP_LIMIT = 4L * 1024 * 1024

        // Reachable AccessibilityNodeInfo instances may move by a few dozen between two samples because the framework's
        // per-connection AccessibilityCache refills when the foreground window changes; a node leak grows by hundreds per run
        // (S7b touches several hundred nodes per run). ROADMAP P3.4, appendix C Q33.
        // zh-CN: 两次采样之间可达的 AccessibilityNodeInfo 实例数可能相差几十个, 因为框架按连接维护的 AccessibilityCache 会在前台窗口变化时重新填充;
        // 节点泄漏则每次运行增长数百个 (S7b 每次运行触及数百个节点). 路线图 P3.4, 附录 C Q33.
        private const val ACCESSIBILITY_NODE_SLACK = 50L
        private const val START_TIMEOUT_MS = 30_000L
        private const val READY_TIMEOUT_MS = 20_000L
        private const val ACCESSIBILITY_PROMPT = "AutoJs6 内存门禁 S7: 请在系统无障碍设置中把 AutoJs6 关闭后重新开启"
        private const val RENDER_WARMUP_TEXT = "AutoJs6 memory gate"
        private const val RENDER_WARMUP_MS = 2_000L

        @Volatile
        private var renderPipelineWarmed = false
        private const val FORCE_END_TIMEOUT_MS = 30_000L
        private const val REDUCED_BUDGET_AFTER = 3
        private const val REDUCED_BUDGET_MS = 1_000L

        private const val METHODOLOGY = "Same-process runs of real Rhino scripts. Each run's engines are tracked from " +
            "EngineLifecycleCallback.onEngineCreate to onEngineRemove through weak references only. After every run the " +
            "runner calls Runtime.gc and System.runFinalization 3 times and polls up to pollMs (1 s once 3 runs stayed " +
            "reachable); a final collection decides 'retained'. Heap deltas compare the sample after the last warm-up " +
            "with the final sample; thread, Rhino context and engine deltas compare with the sample before the first run. " +
            "Force mode waits for gateReady() (and all expected engines), sleeps forceDelayMs and calls forceStop on every " +
            "live engine of the run on the main thread. Measurements are the temporary test implementation of ROADMAP P0.2. " +
            "Native detail (ROADMAP P3.1): host counters of images, open media images and Mats after every run, the native " +
            "heap peak sampled every 20 ms inside each run, dumpsys meminfo of this process (through the UiAutomation shell) " +
            "and VMDebug instance counts at the start, after the warm-ups and at the end; images and open media images must " +
            "return to the start and live Mats to the value after the warm-ups. One toast before the first sample of the " +
            "process initializes the render pipeline (ROADMAP P3 N1). ROADMAP P4.4: scenarios may also limit the growth of " +
            "VMDebug instance counts and host counters after the warm-ups (classes, DEX loaders, WebViews) and require " +
            "script statistics to stay 0."

        // tools/sdk37/fixtures/DexProbe.java (org.autojs.sdk37.fixture.DexProbe.value() == "SDK37_DEX_OK"),
        // the same bytes as AndroidClassLoaderRawDexDeviceTest.
        private val PROBE_DEX = """
            ZGV4CjAzNwCmdjGtDCqEC/aJmOshGxRh7Qcummb5hhXkAgAAcAAAAHhWNBIAAAAAAAAAAFwCAAAKAAAAcAAAAAQAAACYAAAA
            AgAAAKgAAAAAAAAAAAAAAAMAAADAAAAAAQAAANgAAADsAQAA+AAAADABAAA4AQAARwEAAEoBAABeAQAAcgEAAJcBAAClAQAA
            qAEAAK8BAAADAAAABAAAAAUAAAAHAAAAAgAAAAEAAAAAAAAABwAAAAMAAAAAAAAAAAABAAAAAAACAAEAAAAAAAIAAAAIAAAA
            AgAAABEAAAAAAAAAAAAAAAEAAAAAAAAATgIAAAAAAAABAAAAAAAAACgBAAADAAAAGgAGABEAAAABAAEAAQAAACwBAAAEAAAA
            cBAAAAAADgAFAA4AAwAOAAY8aW5pdD4ADURleFByb2JlLmphdmEAAUwAEkxqYXZhL2xhbmcvT2JqZWN0OwASTGphdmEvbGFu
            Zy9TdHJpbmc7ACNMb3JnL2F1dG9qcy9zZGszNy9maXh0dXJlL0RleFByb2JlOwAMU0RLMzdfREVYX09LAAFWAAV2YWx1ZQCc
            AX5+RDh7ImJhY2tlbmQiOiJkZXgiLCJjb21waWxhdGlvbi1tb2RlIjoiZGVidWciLCJoYXMtY2hlY2tzdW1zIjpmYWxzZSwi
            bWluLWFwaSI6MjQsInNoYS0xIjoiMDg0YTg5MTI2YWUwNTk2YzU5OTE0M2RmNTdhNjU0NjQ2YWYyODMxMyIsInZlcnNpb24i
            OiI5LjIuNC1kZXYifQAAAAIAAYGABJACAQn4AQsAAAAAAAAAAQAAAAAAAAABAAAACgAAAHAAAAACAAAABAAAAJgAAAADAAAA
            AgAAAKgAAAAFAAAAAwAAAMAAAAAGAAAAAQAAANgAAAABIAAAAgAAAPgAAAADIAAAAgAAACgBAAACIAAACgAAADABAAAAIAAA
            AQAAAE4CAAAAEAAAAQAAAFwCAAA=
        """.trimIndent()
    }
}
