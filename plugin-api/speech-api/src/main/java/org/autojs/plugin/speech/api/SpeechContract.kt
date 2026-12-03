package org.autojs.plugin.speech.api

/**
 * Frozen vocabulary of the speech contract (versions 1 - 3, 3-Macaw Speech roadmap D21, D132, D136, D193): the version, the Bundle keys every
 * request and answer share, the closed value sets (events, end reasons, session states, audio sources, model kinds and
 * sources, features, formats) and the host-side call timeouts. The request, result and model keys live in
 * [SpeechOptionKeys], [SpeechResultKeys] and [SpeechModelKeys], the ceilings in [SpeechLimits] and the error codes in
 * [SpeechErrorCodes]. The operations are described in `docs/dev/speech-plugin-protocol-v1.md`.
 *
 * Every request carries the version of the call it belongs to ([CALL_VERSION_1] for the 14 methods of version 1,
 * [CALL_VERSION_2] for the methods appended by version 2, [CALL_VERSION_3] for those of version 3 and for a version 1
 * request that carries a key of version 3), never more than the version agreed with the plugin
 * ([negotiate]); a plugin answers requests whose version it supports, stamps its answer with the request's version, and
 * reports [SpeechErrorCodes.PLUGIN_INCOMPATIBLE] otherwise. A plugin keeps advertising `speechContractVersion` 1, which
 * every host since build 5456 accepts, and advertises the highest version it implements as
 * [SpeechCapabilityKeys.MAX_CONTRACT_VERSION] (roadmap D136). Later versions may only append keys, values and AIDL
 * transactions (`SpeechAidlOrderTest`).
 *
 * zh-CN: 语音契约 (版本 1 - 3, 3-Macaw Speech 路线图 D21, D132, D136, D193) 的冻结词汇: 版本号, 每个请求与应答共用的 Bundle 键, 闭合取值集合
 * (事件, 结束原因, 会话状态, 音频来源, 模型种类与来源, 功能, 格式) 与宿主侧调用超时. 请求, 结果与模型键见 [SpeechOptionKeys],
 * [SpeechResultKeys] 与 [SpeechModelKeys], 上限见 [SpeechLimits], 错误码见 [SpeechErrorCodes]. 操作说明见
 * `docs/dev/speech-plugin-protocol-v1.md`. 每个请求写入其所属调用的版本 (版本 1 的 14 个方法写 [CALL_VERSION_1], 版本 2 追加的方法写
 * [CALL_VERSION_2], 版本 3 追加的方法与带版本 3 键的版本 1 请求写 [CALL_VERSION_3]), 且不超过与插件商定的版本 ([negotiate]); 插件应答其支持的版本并以请求的版本标记应答, 否则报告
 * [SpeechErrorCodes.PLUGIN_INCOMPATIBLE]. 插件继续声明 `speechContractVersion` 1 (5456 起的宿主都接受), 并以
 * [SpeechCapabilityKeys.MAX_CONTRACT_VERSION] 声明其实现的最高版本 (路线图 D136). 后续版本只能追加键, 取值与 AIDL 事务.
 */
object SpeechContract {

    /** Highest version this build of the contract defines. */
    const val CONTRACT_VERSION = 3
    const val MIN_CONTRACT_VERSION = 1
    const val MAX_CONTRACT_VERSION = 3

    /** Version stamped on the requests of the 14 methods of version 1 (and their answers). */
    const val CALL_VERSION_1 = 1

    /** Version stamped on the requests of the methods version 2 appends (speakers, roadmap P8.4 analyses). */
    const val CALL_VERSION_2 = 2

    /**
     * Version stamped on the requests of the methods version 3 appends (prewarming leases, the resident wake words) and
     * on an `openSession` / `openWakeSession` request that carries [SpeechOptionKeys.KEEP_LOADED] or
     * [SpeechOptionKeys.BACKGROUND] (3-Macaw Speech roadmap D184 - D190); a plugin reads those keys only from requests
     * of this version or later.
     */
    const val CALL_VERSION_3 = 3

    fun supportsContractVersion(version: Int): Boolean = version in MIN_CONTRACT_VERSION..MAX_CONTRACT_VERSION

    /**
     * The version agreed with a plugin that advertises [baseVersion] as `speechContractVersion` and [maxVersion] as
     * [SpeechCapabilityKeys.MAX_CONTRACT_VERSION] (null when absent, a version 1 plugin): the highest version both
     * sides implement, or 0 when the base version is not supported.
     */
    fun negotiate(baseVersion: Int, maxVersion: Int?): Int {
        if (!supportsContractVersion(baseVersion)) return 0
        return minOf(CONTRACT_VERSION, maxOf(baseVersion, maxVersion ?: baseVersion))
    }

    // Bundle keys every request and answer share.

    /** Int: contract version of the writer (every request and answer). */
    const val KEY_CONTRACT_VERSION = "contractVersion"

    /** String: a [SpeechErrorCodes] code; present in a Bundle answer or an error event only on failure. */
    const val KEY_ERROR_CODE = "errorCode"

    /** String: human-readable detail of [KEY_ERROR_CODE] (at most [SpeechLimits.MAX_ERROR_MESSAGE_BYTES]). */
    const val KEY_ERROR_MESSAGE = "errorMessage"

    // Session events (ISpeechSessionCallback / ISpeechWakeCallback); the script sees them under the same names.

    const val EVENT_READY = "ready"
    const val EVENT_PARTIAL = "partial"
    const val EVENT_FINAL = "final"
    const val EVENT_ENDPOINT = "endpoint"
    const val EVENT_VAD = "vad"
    const val EVENT_WAKE = "wake"
    const val EVENT_WARNING = "warning"
    const val EVENT_ERROR = "error"
    const val EVENT_END = "end"

    /**
     * Version 3: a wake session stopped listening: a background session yielded the microphone to another session
     * (roadmap D190), its script paused it (D275) or it yielded to another app (D278). [SpeechResultKeys.REASON] is one
     * of [PAUSE_REASONS].
     */
    const val EVENT_PAUSED = "paused"

    /** Version 3: a wake session listens again; [SpeechResultKeys.REASON] names the pause that ended. */
    const val EVENT_RESUMED = "resumed"
    val EVENTS: Set<String> = setOf(EVENT_READY, EVENT_PARTIAL, EVENT_FINAL, EVENT_ENDPOINT, EVENT_VAD, EVENT_WAKE, EVENT_WARNING, EVENT_ERROR, EVENT_END, EVENT_PAUSED, EVENT_RESUMED)

    // End reasons ([SpeechResultKeys.REASON] of the end event).

    /** `finish()` flushed the session, or a dictation round of a wake session ended on its endpoint. */
    const val REASON_STOPPED = "stopped"

    /** No speech arrived within `timeoutMillis`. */
    const val REASON_TIMEOUT = "timeout"

    /** `maxDurationMillis` elapsed. */
    const val REASON_MAX_DURATION = "maxDuration"

    /** `cancel()` discarded the session. */
    const val REASON_CANCELLED = "cancelled"

    /** The session ended after its error event. */
    const val REASON_ERROR = "error"
    val REASONS: Set<String> = setOf(REASON_STOPPED, REASON_TIMEOUT, REASON_MAX_DURATION, REASON_CANCELLED, REASON_ERROR)

    // Reasons of the paused / resumed events of version 3 ([SpeechResultKeys.REASON]; 3-Macaw Speech roadmap D190, D275,
    // D278). A paused event only follows a change from listening to not listening, and a resumed event the change back.

    /** A background wake session yielded the microphone to a dictation (`openSession`, or a round of another wake session). */
    const val PAUSE_REASON_LISTEN = "listen"

    /** A background wake session yielded the microphone to a foreground wake session. */
    const val PAUSE_REASON_WAKE = "wake"

    /** A background wake session yielded the microphone to an entry of the plugin itself (its overlay, its pages). */
    const val PAUSE_REASON_PLUGIN = "plugin"

    /** `ISpeechSession.pause` (feature [FEATURE_PAUSE], D275). */
    const val PAUSE_REASON_SCRIPT = "script"

    /** Another app records (option [SpeechOptionKeys.AUTO_YIELD], feature [FEATURE_AUTO_YIELD], D278). */
    const val PAUSE_REASON_APP = "app"
    val PAUSE_REASONS: Set<String> = setOf(PAUSE_REASON_LISTEN, PAUSE_REASON_WAKE, PAUSE_REASON_PLUGIN, PAUSE_REASON_SCRIPT, PAUSE_REASON_APP)

    // Session states ([SpeechResultKeys.STATE] of `snapshot`).

    /** The model is loading; no audio is consumed yet. */
    const val STATE_PENDING = "pending"

    /** Audio is consumed (microphone or `feed`). */
    const val STATE_ACTIVE = "active"

    /** The end event was sent. */
    const val STATE_ENDED = "ended"
    val STATES: Set<String> = setOf(STATE_PENDING, STATE_ACTIVE, STATE_ENDED)

    // Audio sources ([SpeechOptionKeys.SOURCE]).

    /** The plugin records the microphone itself (roadmap D6). */
    const val SOURCE_MIC = "mic"

    /** The host feeds 16 kHz mono PCM16 LE through `ISpeechSession.feed`. */
    const val SOURCE_EXTERNAL = "external"
    val SOURCES: Set<String> = setOf(SOURCE_MIC, SOURCE_EXTERNAL)

    // Model kinds ([SpeechModelKeys.KIND]).

    const val KIND_ASR = "asr"
    const val KIND_TTS = "tts"
    const val KIND_KWS = "kws"
    const val KIND_VAD = "vad"

    /** Speaker embedding models (version 2, roadmap D125). */
    const val KIND_SPEAKER = "speaker"

    /** Speaker segmentation models of diarization (version 2, roadmap D126). */
    const val KIND_SEGMENT = "segment"

    /** Spoken language identification models (version 2, roadmap D126). */
    const val KIND_LANGID = "langid"

    /** Audio event tagging models (version 2, roadmap D126). */
    const val KIND_TAGGER = "tagger"
    val KINDS: Set<String> = setOf(KIND_ASR, KIND_TTS, KIND_KWS, KIND_VAD, KIND_SPEAKER, KIND_SEGMENT, KIND_LANGID, KIND_TAGGER)

    // Model sources ([SpeechModelKeys.SOURCE]).

    /** Listed in the signed catalog (downloaded or not). */
    const val MODEL_SOURCE_CATALOG = "catalog"

    /** Imported by the user from a local archive or directory. */
    const val MODEL_SOURCE_IMPORTED = "imported"
    val MODEL_SOURCES: Set<String> = setOf(MODEL_SOURCE_CATALOG, MODEL_SOURCE_IMPORTED)

    // Features ([SpeechCapabilityKeys.FEATURES], roadmap D28).

    /** File and external PCM recognition (`recognizeFile`, `openSession` with [SOURCE_EXTERNAL]). */
    const val FEATURE_ASR = "asr"

    /** Microphone dictation (`openSession` with [SOURCE_MIC]). */
    const val FEATURE_ASR_STREAMING = "asrStreaming"

    /** `detectVoice` and VAD gating. */
    const val FEATURE_VAD = "vad"

    /** Wake sessions (`openWakeSession`). */
    const val FEATURE_KWS = "kws"

    /** `synthesizeToFile`. */
    const val FEATURE_TTS = "tts"

    /** The system TTS engine of [SpeechCapabilityKeys.TTS_ENGINE_PACKAGE]. */
    const val FEATURE_TTS_SYSTEM_ENGINE = "ttsSystemEngine"

    /** Model management beyond listing: `installModel`, `importModel`, `removeModel`, `setDefaultModel`, `refreshCatalog`. */
    const val FEATURE_MODELS = "models"

    /**
     * Audio files beyond WAV for `recognizeFile` / `detectVoice` (MP3, AAC, Ogg, FLAC and the audio track of a video file;
     * 3-Macaw Speech roadmap D84): the host hands a non-WAV file only to a plugin that declares it.
     */
    const val FEATURE_AUDIO_DECODE = "audioDecode"

    /** Version 2: `enrollSpeaker`, `verifySpeaker`, `identifySpeaker`, `listSpeakers`, `removeSpeaker` (roadmap D125, D132). */
    const val FEATURE_SPEAKER = "speaker"

    /** Version 2: `diarizeFile` (roadmap D126). */
    const val FEATURE_DIARIZATION = "diarization"

    /** Version 2: `detectLanguage` (roadmap D126). */
    const val FEATURE_LANGUAGE_ID = "languageId"

    /** Version 2: `tagAudio` (roadmap D126). */
    const val FEATURE_AUDIO_TAGGING = "audioTagging"

    /** Version 3: `prepare`, `release` and the [SpeechOptionKeys.KEEP_LOADED] option of listen and wake sessions (roadmap D184, D185). */
    const val FEATURE_PREPARE = "speechPrepare"

    /** Version 3: `getResident`, `setResident`, `setResidentEnabled` and the resident observers (roadmap D186 - D189, D194). */
    const val FEATURE_RESIDENT = "speechResident"

    /** Version 3: the [SpeechOptionKeys.BACKGROUND] option of wake sessions and their paused / resumed events (roadmap D190). */
    const val FEATURE_BACKGROUND_WAKE = "speechBackgroundWake"

    /**
     * Version 3: the [SpeechOptionKeys.TIMESTAMPS] option of `openSession`, `recognizeFile` and `thenListen` and the word
     * timestamps of their final results ([SpeechResultKeys.WORD_OFFSETS], [SpeechResultKeys.WORD_STARTS],
     * [SpeechResultKeys.WORD_ENDS]; 3-Macaw Speech roadmap D256 - D265, 3-Macaw Speech 1.7.0). Unlike the other version 3
     * features, a host never fails a call for it: without it the call runs without timestamps and the host adds a
     * [SpeechErrorCodes.FEATURE_UNAVAILABLE] warning (D264).
     */
    const val FEATURE_TIMESTAMPS = "speechTimestamps"

    /**
     * Version 3: `ISpeechSession.pause` / `resume` of wake sessions and `setResidentPaused`, with the
     * [SpeechResultKeys.PAUSED] of `getResident` (3-Macaw Speech roadmap D273, D275, D277, P15.4.3, 3-Macaw Speech
     * 1.7.0). Added to version 3 before its first release, like [FEATURE_TIMESTAMPS].
     */
    const val FEATURE_PAUSE = "speechPause"

    /**
     * Version 3: the option [SpeechOptionKeys.AUTO_YIELD] of `openWakeSession` and `setResident` and the
     * [SpeechResultKeys.AUTO_YIELD] of `getResident`: wake sessions yield the microphone while another app records
     * (3-Macaw Speech roadmap D278, D279, P15.4.4, 3-Macaw Speech 1.7.0).
     */
    const val FEATURE_AUTO_YIELD = "speechAutoYield"

    /** Features of version 1; a plugin that agreed on version 1 offers only these. */
    val FEATURES_V1: Set<String> = setOf(FEATURE_ASR, FEATURE_ASR_STREAMING, FEATURE_VAD, FEATURE_KWS, FEATURE_TTS, FEATURE_TTS_SYSTEM_ENGINE, FEATURE_MODELS, FEATURE_AUDIO_DECODE)

    /** Features version 2 appends; they count only when the agreed version is at least 2. */
    val FEATURES_V2: Set<String> = setOf(FEATURE_SPEAKER, FEATURE_DIARIZATION, FEATURE_LANGUAGE_ID, FEATURE_AUDIO_TAGGING)

    /** Features version 3 appends; they count only when the agreed version is at least 3. */
    val FEATURES_V3: Set<String> = setOf(FEATURE_PREPARE, FEATURE_RESIDENT, FEATURE_BACKGROUND_WAKE, FEATURE_TIMESTAMPS, FEATURE_PAUSE, FEATURE_AUTO_YIELD)
    val FEATURES: Set<String> = FEATURES_V1 + FEATURES_V2 + FEATURES_V3

    /** The contract version that defines [feature] (1 - 3), or 0 for an unknown feature. */
    fun featureVersion(feature: String): Int = when (feature) {
        in FEATURES_V1 -> CALL_VERSION_1
        in FEATURES_V2 -> CALL_VERSION_2
        in FEATURES_V3 -> CALL_VERSION_3
        else -> 0
    }

    /** Whether a plugin that agreed on [agreedVersion] and lists [feature] offers it. */
    fun offers(feature: String, agreedVersion: Int): Boolean = featureVersion(feature).let { it > 0 && agreedVersion >= it }

    // Actions of a resident wake word (version 3, [SpeechResultKeys.ACTION], roadmap D186).

    /** Open the plugin's sheet (the action of every word kept from 1.5.0 and earlier). */
    const val RESIDENT_ACTION_OPEN = "open"

    /** Run an AutoJs6 script: [SpeechOptionKeys.SCRIPT] with the optional [SpeechOptionKeys.ARGUMENTS] (roadmap D187). */
    const val RESIDENT_ACTION_SCRIPT = "script"

    /** Send the broadcast of roadmap D194 to the host. */
    const val RESIDENT_ACTION_BROADCAST = "broadcast"

    /** Post a notification only. */
    const val RESIDENT_ACTION_NOTIFY = "notify"
    val RESIDENT_ACTIONS: Set<String> = setOf(RESIDENT_ACTION_OPEN, RESIDENT_ACTION_SCRIPT, RESIDENT_ACTION_BROADCAST, RESIDENT_ACTION_NOTIFY)

    // Output formats ([SpeechOptionKeys.FORMAT]).

    const val FORMAT_WAV = "wav"
    val FORMATS: Set<String> = setOf(FORMAT_WAV)

    // Host-side call timeouts.

    /** `getInfo`, `getCapabilities`, `listModels`, `removeModel`, `setDefaultModel`, opening a session and the session calls. */
    const val CALL_TIMEOUT_MS = 30_000L

    /** One `recognizeFile`, `detectVoice` or speaker call (a 30 minute file on a slow device). */
    const val FILE_CALL_TIMEOUT_MS = 600_000L

    /** From `synthesizeToFile` to its first progress, between two progress callbacks and from the last one to the completion; the whole synthesis has no limit. */
    const val SYNTHESIS_TIMEOUT_MS = 600_000L

    /** From `refreshCatalog` to its completion callback. */
    const val CATALOG_TIMEOUT_MS = 120_000L

    /**
     * From `diarizeFile`, `detectLanguage` or `tagAudio` to its first progress, between two progress callbacks and from
     * the last one to the completion; the whole analysis has no limit (roadmap D150).
     */
    const val ANALYSIS_TIMEOUT_MS = 600_000L

    /** From `prepare` to its completion callback (the engines of the largest catalog model on a slow device, roadmap D184). */
    const val PREPARE_TIMEOUT_MS = 120_000L
}
