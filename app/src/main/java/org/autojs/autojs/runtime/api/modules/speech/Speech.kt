package org.autojs.autojs.runtime.api.modules.speech

import com.google.gson.JsonPrimitive
import org.autojs.autojs.annotation.RhinoRuntimeFunctionInterface
import org.autojs.autojs.core.plugin.speech.SpeechEventSink
import org.autojs.autojs.core.plugin.speech.SpeechPluginHost
import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.speech.SpeechScriptArguments
import org.autojs.autojs.runtime.api.speech.SpeechScriptValues
import org.autojs.autojs.runtime.api.speech.SpeechService
import org.autojs.autojs.runtime.api.tts.TtsService
import org.autojs.plugin.speech.api.SpeechContract
import org.autojs.plugin.speech.api.SpeechErrorCodes
import org.autojs.plugin.speech.api.SpeechPluginIds
import org.autojs.plugin.speech.api.SpeechResultKeys
import java.io.File

/**
 * The global `speech` object, also `$speech` (3-Macaw Speech roadmap D4, P1.4, appendix B.1): offline speech
 * recognition, voice activity detection, wake words and neural speech synthesis provided by the 3-Macaw Speech plugin.
 * `isAvailable()`, `capabilities()`, `listen(options?)` -> `SpeechSession`, `recognize(source, options?)` /
 * `recognizeAsync`, `detectVoice(source, options?)`, `wake(keywords, options?)` -> `SpeechWakeSession`,
 * `synthesize(text, path, options?)` / `synthesizeAsync`, `speak(text, options?)` (the host `tts` with the plugin's
 * engine), `prepare(options?)` / `prepareAsync` and `release(leaseId?)` (contract version 3, roadmap D184, D185), `models`
 * ([SpeechModels]), `resident` ([SpeechResident]) and the `SpeechError` constructor. Paths follow the script's working-directory
 * rules; `content://` and other URIs are refused. Argument shapes are checked in [SpeechScriptArguments] (pure Kotlin);
 * only the Rhino conversion happens here. The host keeps no recognition or synthesis of its own: without the plugin
 * every call fails with `PLUGIN_UNAVAILABLE` and the localized missing-plugin message (roadmap D27).
 * zh-CN: 全局 `speech` 对象, 亦为 `$speech` (3-Macaw Speech 路线图 D4, P1.4, 附录 B.1): 由 3-Macaw Speech 插件提供的离线语音识别, 语音活动检测,
 * 唤醒词与神经网络语音合成. 路径遵循脚本工作目录规则; 拒绝 `content://` 等 URI. 参数形态在 [SpeechScriptArguments] (纯 Kotlin) 检查; 这里只做
 * Rhino 转换. 宿主不保留任何识别或合成实现: 缺少插件时每个调用都以 `PLUGIN_UNAVAILABLE` 与本地化的缺插件文案失败 (路线图 D27).
 */
@Suppress("unused", "UNUSED_PARAMETER")
class Speech internal constructor(
    private val scriptRuntime: ScriptRuntime,
    private val service: SpeechService,
    private val tts: TtsService,
) : ArgumentGuards() {

    /**
     * The data properties the `speech` script module defines on its module object, in their order (its install hook
     * defines them, roadmap P5.2).
     * zh-CN: `speech` 脚本模块在模块对象上定义的数据属性, 按顺序 (由其 install 钩子定义, P5.2).
     */
    val scriptProperties: List<Pair<Any, Any?>> by lazy {
        listOf<Pair<Any, Any?>>(SpeechJsErrors.NAME to SpeechJsErrors.constructor(scriptRuntime))
    }

    /** Whether a compatible, enabled speech plugin answers right now; never throws. zh-CN: 当前是否有兼容且启用的语音插件应答; 从不抛出. */
    @RhinoRuntimeFunctionInterface
    fun isAvailable(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsIsEmpty(args) {
            SpeechCalls.syncOf(scriptRuntime) { { service.isAvailable() } }
        }
    }

    /** `{ contractVersion, features, catalogVersion, engineName, ... }` of the selected plugin. zh-CN: 选中插件的 `{ contractVersion, features, catalogVersion, engineName, ... }`. */
    @RhinoRuntimeFunctionInterface
    fun capabilities(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsIsEmpty(args) {
            SpeechCalls.syncOf(scriptRuntime) {
                { SpeechScriptValues.capabilities(service.host { context -> SpeechPluginHost.capabilities(context) }) }
            }
        }
    }

    /** `speech.listen(options?)`: a dictation session that keeps the script alive until its `end` event. zh-CN: `speech.listen(options?)`: 让脚本活到 `end` 事件的听写会话. */
    @RhinoRuntimeFunctionInterface
    fun listen(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsAtMost(args, 1) { a ->
            SpeechCalls.syncOf(scriptRuntime) { listenWork(a.getOrNull(0)) }
        }
    }

    /** `speech.recognize(source, options?)`: a WAV path or PCM (`ArrayBuffer`, `Int16Array`, `byte[]`). zh-CN: `speech.recognize(source, options?)`: WAV 路径或 PCM. */
    @RhinoRuntimeFunctionInterface
    fun recognize(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a ->
            SpeechCalls.blockingOf(scriptRuntime, "speech.recognize") { recognizeWork(a[0], a.getOrNull(1)) }
        }
    }

    @RhinoRuntimeFunctionInterface
    fun recognizeAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a ->
            SpeechCalls.asyncOf(scriptRuntime) { recognizeWork(a[0], a.getOrNull(1)) }
        }
    }

    /** `speech.detectVoice(source, options?)`: `{ segments: [{ startMillis, endMillis }], durationMillis }`. zh-CN: `speech.detectVoice(source, options?)`: 语音段. */
    @RhinoRuntimeFunctionInterface
    fun detectVoice(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a ->
            SpeechCalls.blockingOf(scriptRuntime, "speech.detectVoice") { detectVoiceWork(a[0], a.getOrNull(1)) }
        }
    }

    /** `speech.wake(keywords, options?)`: a wake session that keeps the script alive until its `end` event. zh-CN: `speech.wake(keywords, options?)`: 让脚本活到 `end` 事件的唤醒会话. */
    @RhinoRuntimeFunctionInterface
    fun wake(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a ->
            SpeechCalls.syncOf(scriptRuntime) { wakeWork(a[0], a.getOrNull(1)) }
        }
    }

    /**
     * `speech.prepare(options?)` (contract version 3, roadmap D184, D185): loads the engines of a model ahead of the first
     * session and holds them with a lease of this script; answers `{ leaseId, modelId, loadMillis }`. A plugin that does
     * not offer `speechPrepare` refuses with `FEATURE_UNAVAILABLE` before anything loads (D193).
     * zh-CN: `speech.prepare(options?)` (契约版本 3, 路线图 D184, D185): 在首个会话之前加载某模型的引擎, 并以本脚本的租约持有; 应答
     * `{ leaseId, modelId, loadMillis }`. 不提供 `speechPrepare` 的插件在加载任何东西之前以 `FEATURE_UNAVAILABLE` 拒绝 (D193).
     */
    @RhinoRuntimeFunctionInterface
    fun prepare(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsAtMost(args, 1) { a ->
            SpeechCalls.blockingOf(scriptRuntime, "speech.prepare") { prepareWork(a.getOrNull(0)) }
        }
    }

    @RhinoRuntimeFunctionInterface
    fun prepareAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsAtMost(args, 1) { a ->
            SpeechCalls.asyncOf(scriptRuntime) { prepareWork(a.getOrNull(0)) }
        }
    }

    /**
     * `speech.release(leaseId?)` (roadmap D185, D197): returns the lease [leaseId] of this script (`prepare`, or the
     * `leaseId` of a `keepLoaded` session's ready event) and answers whether the plugin still held it; without an id it
     * returns every lease of this script and answers how many the plugin still held.
     * zh-CN: `speech.release(leaseId?)` (路线图 D185, D197): 归还本脚本的租约 (`prepare` 的, 或 `keepLoaded` 会话 ready 事件给出的 `leaseId`),
     * 应答插件是否仍持有; 不给 id 时归还本脚本的全部租约, 应答插件仍持有的个数.
     */
    @RhinoRuntimeFunctionInterface
    fun release(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsAtMost(args, 1) { a ->
            SpeechCalls.syncOf(scriptRuntime) { releaseWork(a.getOrNull(0)) }
        }
    }

    /** `speech.synthesize(text, path, options?)`: a WAV file written by the plugin and published by the host. zh-CN: `speech.synthesize(text, path, options?)`: 由插件写出, 宿主发布的 WAV 文件. */
    @RhinoRuntimeFunctionInterface
    fun synthesize(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 2..3) { a ->
            SpeechCalls.blockingOf(scriptRuntime, "speech.synthesize") { synthesizeWork(a[0], a[1], a.getOrNull(2)) }
        }
    }

    @RhinoRuntimeFunctionInterface
    fun synthesizeAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 2..3) { a ->
            SpeechCalls.asyncOf(scriptRuntime) { synthesizeWork(a[0], a[1], a.getOrNull(2)) }
        }
    }

    /**
     * `speech.diarize(file, options?)` (contract version 2, 3-Macaw Speech roadmap D147): who spoke when,
     * `{ segments: [{ startMillis, endMillis, speaker }], speakers, durationMillis, modelId }` with speakers numbered from
     * 0, plus `names` with `identify: true`; `onProgress(done, total)` reports milliseconds of audio.
     * zh-CN: `speech.diarize(file, options?)` (契约版本 2, 3-Macaw Speech 路线图 D147): 谁在何时说话, 说话人从 0 编号, `identify: true` 时另有
     * `names`; `onProgress(done, total)` 报告音频毫秒.
     */
    @RhinoRuntimeFunctionInterface
    fun diarize(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a ->
            SpeechCalls.blockingWithProgress(scriptRuntime, "speech.diarize", SpeechCalls.progressOf(a.getOrNull(1))) { diarizeWork(a[0], a.getOrNull(1)) }
        }
    }

    @RhinoRuntimeFunctionInterface
    fun diarizeAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a ->
            SpeechCalls.asyncWithProgress(scriptRuntime, SpeechCalls.progressOf(a.getOrNull(1))) { diarizeWork(a[0], a.getOrNull(1)) }
        }
    }

    /**
     * `speech.detectLanguage(file, options?)` (roadmap D148): `{ language, candidates: [{ language, score }], segments,
     * durationMillis, modelId }` from a vote over the first speech windows.
     * zh-CN: `speech.detectLanguage(file, options?)` (路线图 D148): 对前几个语音窗投票得到的语种.
     */
    @RhinoRuntimeFunctionInterface
    fun detectLanguage(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a ->
            SpeechCalls.blockingWithProgress(scriptRuntime, "speech.detectLanguage", SpeechCalls.progressOf(a.getOrNull(1))) { detectLanguageWork(a[0], a.getOrNull(1)) }
        }
    }

    @RhinoRuntimeFunctionInterface
    fun detectLanguageAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a ->
            SpeechCalls.asyncWithProgress(scriptRuntime, SpeechCalls.progressOf(a.getOrNull(1))) { detectLanguageWork(a[0], a.getOrNull(1)) }
        }
    }

    /**
     * `speech.tag(file, options?)` (roadmap D149): the strongest AudioSet labels,
     * `{ labels: [{ label, mid, score, startMillis, endMillis }], durationMillis, modelId }`, plus `timeline` with
     * `timeline: true`.
     * zh-CN: `speech.tag(file, options?)` (路线图 D149): 最强的 AudioSet 标签, `timeline: true` 时另有 `timeline`.
     */
    @RhinoRuntimeFunctionInterface
    fun tag(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a ->
            SpeechCalls.blockingWithProgress(scriptRuntime, "speech.tag", SpeechCalls.progressOf(a.getOrNull(1))) { tagWork(a[0], a.getOrNull(1)) }
        }
    }

    @RhinoRuntimeFunctionInterface
    fun tagAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a ->
            SpeechCalls.asyncWithProgress(scriptRuntime, SpeechCalls.progressOf(a.getOrNull(1))) { tagWork(a[0], a.getOrNull(1)) }
        }
    }

    /**
     * `speech.speak(text, options?)`: the host `tts(text, options)` with the engine fixed to the plugin (roadmap D20);
     * `model` / `speaker` choose the voice `<model>/<speaker>` (roadmap D19; a speaker name is resolved by the engine,
     * a model without `speaker` gets its speaker for the language of the text, no model the engine's voice for that
     * language) and `speed` the rate. Returns what `tts()` returns, a Promise; without the plugin the Promise is
     * rejected with `PLUGIN_UNAVAILABLE` like every other speech call, instead of the `tts` initialization error.
     * zh-CN: `speech.speak(text, options?)`: engine 固定为本插件的宿主 `tts(text, options)` (路线图 D20); `model` / `speaker` 选择语音
     * `<model>/<speaker>` (路线图 D19; 说话人名字由引擎解析, 只给 `model` 时取该模型适合文本语言的说话人, 不给 `model` 时取引擎在该语言下的语音),
     * `speed` 选择语速. 返回值与 `tts()` 相同, 为 Promise; 缺少插件时该 Promise 与其他语音调用一样以 `PLUGIN_UNAVAILABLE` 拒绝, 而不是 `tts` 的
     * 初始化错误.
     */
    @RhinoRuntimeFunctionInterface
    fun speak(runtime: ScriptRuntime, args: Array<out Any?>): Any = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a ->
            val text = SpeechCalls.text(a[0], "text")
            val speak = SpeechScriptArguments.speak(SpeechCalls.json(a.getOrNull(1)), text)
            val options = speak.ttsOptions.deepCopy().apply {
                addProperty(SpeechScriptArguments.ENGINE, SpeechPluginIds.OFFICIAL_PACKAGE_NAME)
                speak.speed?.let { addProperty(SpeechScriptArguments.RATE, it) }
            }
            if (!SpeechPluginHost.isTtsEngineInstalled(service.appContext, SpeechPluginIds.OFFICIAL_PACKAGE_NAME)) {
                return@ensureArgumentsLengthInRange SpeechCalls.asyncOf(scriptRuntime) { throw SpeechPluginHost.missingPlugin(service.appContext) }
            }
            tts.speech(text, options, selection = speak.selection).result
        }
    }

    /** Host failures and argument guards leave as `SpeechError`; script values pass unchanged. zh-CN: 宿主失败与参数守卫以 `SpeechError` 离开; 脚本值原样通过. */
    private fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (t: Throwable) {
        SpeechJsErrors.throwInto(scriptRuntime, t)
    }

    // ------------------------------------------------------------------ internals

    /** A WAV path or PCM bytes. zh-CN: WAV 路径或 PCM 字节. */
    private sealed interface Source {
        class Path(val file: File) : Source
        class Pcm(val bytes: ByteArray) : Source
    }

    private fun sourceOf(value: Any?): Source {
        if (value is CharSequence) {
            return Source.Path(service.resolveFile(SpeechScriptArguments.path(JsonPrimitive(value.toString()), "source")))
        }
        val bytes = SpeechCalls.pcmBytes(value)
            ?: throw SpeechJsErrors.failure(SpeechErrorCodes.INVALID_OPTIONS, "'source' must be a WAV file path, an ArrayBuffer, an Int16Array or a byte[]")
        return Source.Pcm(bytes)
    }

    /**
     * `speech.listen`: the dispatcher and the emitter are created on the script thread, the plugin session opens in the
     * coroutine, and a failed open releases the emitter silently.
     * zh-CN: `speech.listen`: 分发器与发射器在脚本线程上创建, 插件会话在协程里打开, 打开失败时静默释放发射器.
     */
    private fun listenWork(options: Any?): SpeechWork {
        val request = SpeechScriptArguments.listen(SpeechCalls.json(options))
        service.ensureOpen()
        val controller = SpeechSession.Controller(
            dispatcher = SpeechAsyncDispatcher(scriptRuntime),
            bridges = scriptRuntime.bridges,
            source = request.source,
            scriptRuntime = scriptRuntime,
        )
        val runner = SpeechSessionRunner(
            controller,
            convertError = { error -> SpeechJsErrors.newSpeechError(scriptRuntime, error) },
            onFinished = { finished -> service.untrack(finished) },
        )
        try {
            service.track(runner)
        } catch (t: Throwable) {
            runner.cancelSilently()
            throw t
        }
        return {
            try {
                val sink = if (request.keepLoaded == null) runner else leaseCapturing(runner)
                val proxy = service.host { context -> SpeechPluginHost.openSession(context, request, sink) }
                runner.attach(proxy)
            } catch (t: Throwable) {
                service.untrack(runner)
                runner.cancelSilently()
                throw t
            }
            controller.session
        }
    }

    /** `speech.wake`: like [listenWork]; the rounds of `thenListen` share the wake session's dispatcher. zh-CN: `speech.wake`: 同 [listenWork]; `thenListen` 的各轮次共用唤醒会话的分发器. */
    private fun wakeWork(keywords: Any?, options: Any?): SpeechWork {
        val request = SpeechScriptArguments.wake(SpeechCalls.json(keywords), SpeechCalls.json(options))
        service.ensureOpen()
        val controller = SpeechWakeSession.Controller(
            dispatcher = SpeechAsyncDispatcher(scriptRuntime),
            bridges = scriptRuntime.bridges,
            keywords = request.keywords.map { it.keyword },
            scriptRuntime = scriptRuntime,
            convertValue = { value -> org.autojs.autojs.util.RhinoUtils.toJsValue(scriptRuntime.topLevelScope, value) },
        )
        val convertError: (org.autojs.autojs.core.plugin.speech.SpeechError) -> Any? = { error -> SpeechJsErrors.newSpeechError(scriptRuntime, error) }
        val runner = SpeechWakeRunner(
            controller,
            thenListen = request.thenListen != null,
            newRound = { index ->
                SpeechSession.Controller(
                    dispatcher = controller.dispatcher,
                    bridges = scriptRuntime.bridges,
                    source = SpeechContract.SOURCE_MIC,
                    round = index,
                    ownsDispatcher = false,
                    scriptRuntime = scriptRuntime,
                )
            },
            convertError = convertError,
            onFinished = { finished -> service.untrack(finished) },
        )
        try {
            service.track(runner)
        } catch (t: Throwable) {
            runner.cancelSilently()
            throw t
        }
        return {
            try {
                val wakeSink = if (request.keepLoaded == null) runner.wakeSink else leaseCapturing(runner.wakeSink)
                val proxy = service.host { context -> SpeechPluginHost.openWakeSession(context, request, wakeSink, runner.listenSink) }
                runner.attach(proxy)
            } catch (t: Throwable) {
                service.untrack(runner)
                runner.cancelSilently()
                throw t
            }
            controller.session
        }
    }

    /**
     * The sink of a `keepLoaded` session: the lease id its ready event names becomes a lease of this script before the
     * script sees the event (roadmap D185).
     * zh-CN: `keepLoaded` 会话的 sink: 其 ready 事件给出的租约 id 在脚本看到该事件之前成为本脚本的租约 (路线图 D185).
     */
    private fun leaseCapturing(sink: SpeechEventSink) = SpeechEventSink { event ->
        if (event.type == SpeechContract.EVENT_READY && event.round == null) {
            (event.payload[SpeechResultKeys.LEASE_ID] as? String)?.takeIf { it.isNotBlank() }?.let { service.adoptSessionLease(it) }
        }
        sink.onEvent(event)
    }

    private fun releaseWork(leaseId: Any?): SpeechWork {
        val given = SpeechCalls.json(leaseId)
        if (given == null || given.isJsonNull) return { service.releaseAllLeases() }
        val id = SpeechScriptArguments.leaseId(given)
        return { service.releaseLease(id) }
    }

    private fun prepareWork(options: Any?): SpeechWork {
        val request = SpeechScriptArguments.prepare(SpeechCalls.json(options))
        service.ensureOpen()
        return {
            val lease = service.host { context -> SpeechPluginHost.prepare(context, request) }
            service.adoptLease(lease)
            lease.result()
        }
    }

    private fun recognizeWork(source: Any?, options: Any?): SpeechWork {
        val parsed = SpeechScriptArguments.recognize(SpeechCalls.json(options))
        val input = sourceOf(source)
        service.ensureOpen()
        return {
            service.host { context ->
                when (input) {
                    is Source.Path -> SpeechPluginHost.recognizeFile(context, input.file, parsed.request)
                    is Source.Pcm -> SpeechPluginHost.recognizePcm(context, input.bytes, parsed.sampleRate, parsed.request)
                }
            }
        }
    }

    private fun detectVoiceWork(source: Any?, options: Any?): SpeechWork {
        val parsed = SpeechScriptArguments.detectVoice(SpeechCalls.json(options))
        val input = sourceOf(source)
        service.ensureOpen()
        return {
            service.host { context ->
                when (input) {
                    is Source.Path -> SpeechPluginHost.detectVoiceFile(context, input.file, parsed.request)
                    is Source.Pcm -> SpeechPluginHost.detectVoicePcm(context, input.bytes, parsed.sampleRate, parsed.request)
                }
            }
        }
    }

    private fun diarizeWork(file: Any?, options: Any?): SpeechProgressWork {
        val request = SpeechScriptArguments.diarize(SpeechCalls.json(options))
        val input = service.resolveFile(SpeechScriptArguments.path(SpeechCalls.json(file), "file"))
        service.ensureOpen()
        return { emit -> service.host { context -> SpeechPluginHost.diarizeFile(context, input, request, emit) } }
    }

    private fun detectLanguageWork(file: Any?, options: Any?): SpeechProgressWork {
        val request = SpeechScriptArguments.detectLanguage(SpeechCalls.json(options))
        val input = service.resolveFile(SpeechScriptArguments.path(SpeechCalls.json(file), "file"))
        service.ensureOpen()
        return { emit -> service.host { context -> SpeechPluginHost.detectLanguage(context, input, request, emit) } }
    }

    private fun tagWork(file: Any?, options: Any?): SpeechProgressWork {
        val request = SpeechScriptArguments.tag(SpeechCalls.json(options))
        val input = service.resolveFile(SpeechScriptArguments.path(SpeechCalls.json(file), "file"))
        service.ensureOpen()
        return { emit -> service.host { context -> SpeechPluginHost.tagAudio(context, input, request, emit) } }
    }

    private fun synthesizeWork(text: Any?, path: Any?, options: Any?): SpeechWork {
        val request = SpeechScriptArguments.synthesize(SpeechCalls.json(text?.let { if (it is CharSequence) it.toString() else it }), SpeechCalls.json(options))
        val target = service.resolveFile(SpeechScriptArguments.path(SpeechCalls.json(path), "path"))
        service.ensureOpen()
        return { service.host { context -> SpeechPluginHost.synthesizeToFile(context, request, target) } }
    }
}
