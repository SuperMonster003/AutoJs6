package org.autojs.plugin.speech.api

/**
 * Keys of the option and request Bundles of [ISpeechPlugin] (roadmap appendix B.2). The names follow the script
 * options of `speech`; a missing key takes the default documented here or in [SpeechLimits]. Unknown keys are ignored
 * so a newer host can add optional keys behind a capability.
 *
 * zh-CN: [ISpeechPlugin] 选项与请求 Bundle 的键 (路线图附录 B.2). 名称与 `speech` 的脚本选项一致; 缺省的键取这里或 [SpeechLimits]
 * 写明的默认值. 未知键被忽略, 便于较新的宿主在能力声明之后追加可选键.
 */
object SpeechOptionKeys {

    // Recognition (`openSession`, `recognizeFile`) and wake sessions.

    /** String: model id ([SpeechModelKeys.ID]); absent means the default model of the kind. */
    const val MODEL = "model"

    /** String: language hint (`zh`, `en`, `ja`, `ko`, `yue`); bilingual models ignore it. */
    const val LANGUAGE = "language"

    /** String: [SpeechContract.SOURCE_MIC] (default) or [SpeechContract.SOURCE_EXTERNAL]. */
    const val SOURCE = "source"

    /** Int: sample rate of external PCM; only [SpeechLimits.EXTERNAL_SAMPLE_RATE] in version 1. */
    const val SAMPLE_RATE = "sampleRate"

    /** Boolean: gate the microphone stream with VAD (default true). */
    const val VAD = "vad"

    /** Long: silence that ends an utterance (default [SpeechLimits.DEFAULT_SILENCE_END_MILLIS]). */
    const val SILENCE_END_MILLIS = "silenceEndMillis"

    /** Long: session ceiling (default [SpeechLimits.DEFAULT_MAX_DURATION_MILLIS], at most [SpeechLimits.MAX_AUDIO_MILLIS]). */
    const val MAX_DURATION_MILLIS = "maxDurationMillis"

    /** Long: end the session when no speech arrived (default [SpeechLimits.DEFAULT_TIMEOUT_MILLIS], 0 disables). */
    const val TIMEOUT_MILLIS = "timeoutMillis"

    /** String array: hotwords for transducer models (at most [SpeechLimits.MAX_HOTWORDS]); other models answer a warning. */
    const val HOTWORDS = "hotwords"

    /** Boolean: keep the punctuation the model emits (default true). */
    const val PUNCTUATION = "punctuation"

    /** String: file name of the audio input as the host knows it (`recognizeFile`, `detectVoice`). */
    const val DISPLAY_NAME = "displayName"

    // Wake sessions (`openWakeSession`).

    /** ArrayList of Bundle: keywords, each keyed by [KEYWORD], [BOOST] and [THRESHOLD] (at most [SpeechLimits.MAX_KEYWORDS]). */
    const val KEYWORDS = "keywords"

    /** String: the keyword as written by the script; the plugin converts it to model tokens (roadmap D18). */
    const val KEYWORD = "keyword"

    /** Float, optional: score boost of one keyword. */
    const val BOOST = "boost"

    /** Float, optional: trigger threshold of one keyword. */
    const val THRESHOLD = "threshold"

    /** Bundle, optional: dictation options (this object's recognition keys) applied after every hit; absent means hits only. */
    const val THEN_LISTEN = "thenListen"

    /** Long: smallest interval between two hits (default [SpeechLimits.DEFAULT_MIN_INTERVAL_MILLIS]). */
    const val MIN_INTERVAL_MILLIS = "minIntervalMillis"

    // Voice activity detection (`detectVoice`).

    /** Float, optional: speech probability threshold of the VAD model. */
    const val VAD_THRESHOLD = "vadThreshold"

    /** Long, optional: shortest speech kept as a segment. */
    const val MIN_SPEECH_MILLIS = "minSpeechMillis"

    /** Long, optional: shortest silence that splits two segments. */
    const val MIN_SILENCE_MILLIS = "minSilenceMillis"

    // Synthesis (`synthesizeToFile`).

    /** String: the text (at most [SpeechLimits.MAX_SYNTH_TEXT_CHARS]). */
    const val TEXT = "text"

    /** String: speaker id or name of the model; absent means the model's first speaker. */
    const val SPEAKER = "speaker"

    /** Double: [SpeechLimits.MIN_SPEED] to [SpeechLimits.MAX_SPEED] (default 1.0). */
    const val SPEED = "speed"

    /** String: [SpeechContract.FORMAT_WAV] (the only value of version 1). */
    const val FORMAT = "format"

    // Model management (`listModels`, `installModel`, `importModel`, `removeModel`, `setDefaultModel`).

    /** String: one of [SpeechContract.KINDS] (filter or target kind). */
    const val KIND = "kind"

    /** Boolean: `listModels` filter on the installed state. */
    const val INSTALLED = "installed"

    /** Boolean: the script accepted the license of a non-commercial model (roadmap D11). */
    const val ACCEPT_LICENSE = "acceptLicense"

    /** String: model type of an imported model whose identity is not in the catalog (`vits`, `zipformer`, ...). */
    const val MODEL_TYPE = "modelType"

    /** String: display name of an imported model. */
    const val NAME = "name"

    /** String array: languages of an imported model. */
    const val LANGUAGES = "languages"

    // Speakers (contract version 2: `enrollSpeaker`, `verifySpeaker`, `identifySpeaker`, `removeSpeaker`). The speaker
    // name is [NAME] (at most [SpeechLimits.MAX_SPEAKER_NAME_CHARS]); [THRESHOLD] is a Float in 0.0 - 1.0 compared with
    // the cosine score; [MODEL] chooses the embedding model of an enrollment.

    /** Boolean: `enrollSpeaker` replaces the speaker's samples instead of adding to them (default false, roadmap D134). */
    const val REPLACE = "replace"

    /** Int: candidates `identifySpeaker` answers (default [SpeechLimits.DEFAULT_IDENTIFY_CANDIDATES]). */
    const val TOP_K = "topK"

    /** String array: file names of the `enrollSpeaker` recordings as the host knows them, in descriptor order. */
    const val DISPLAY_NAMES = "displayNames"

    // Offline analyses (contract version 2: `diarizeFile`, `detectLanguage`, `tagAudio`; 3-Macaw Speech roadmap D147 -
    // D149). [MODEL] chooses the model of the call's kind (`segment`, `langid`, `tagger`) and [DISPLAY_NAME] names the
    // file. `diarizeFile` takes [THRESHOLD] as the clustering threshold, a Float in 0.0 - 2.0 (a larger value merges more
    // voices into one speaker; absent means the plugin's value); `tagAudio` takes [TOP_K] (default
    // [SpeechLimits.DEFAULT_TAG_TOP_K], at most [SpeechLimits.MAX_TAG_TOP_K]).

    /** Int: speakers of `diarizeFile`, 1 to [SpeechLimits.MAX_DIARIZATION_SPEAKERS]; absent or 0 lets the plugin count them. */
    const val SPEAKER_COUNT = "speakers"

    /** String: speaker embedding model of `diarizeFile` (a model of kind `speaker`); absent means the default one. */
    const val SPEAKER_MODEL = "speakerModel"

    /** Boolean: `diarizeFile` also names each speaker after the closest enrolled voiceprint (default false, roadmap D147). */
    const val IDENTIFY = "identify"

    /** Int: speech windows of at most [SpeechLimits.LANGUAGE_WINDOW_MILLIS] `detectLanguage` votes on (default [SpeechLimits.DEFAULT_LANGUAGE_WINDOWS]). */
    const val WINDOWS = "windows"

    /** Boolean: `tagAudio` also answers the labels of every window (default false, roadmap D149). */
    const val TIMELINE = "timeline"

    // Contract version 3 (3-Macaw Speech roadmap D184 - D190, D194). A plugin reads these keys only from requests stamped
    // with [SpeechContract.CALL_VERSION_3] or later and ignores them in earlier ones. `prepare` takes [MODEL], [LANGUAGE]
    // and [KIND] (`asr` by default, or `kws`); a resident rule is keyed by [KEYWORD] (1 to
    // [SpeechLimits.MAX_RESIDENT_KEYWORD_CHARS] characters), [ACTION], [SCRIPT] and [ARGUMENTS].

    /**
     * Int: `openSession` / `openWakeSession` keep the session's engines loaded after it ends, as a lease of the caller
     * (feature [SpeechContract.FEATURE_PREPARE], roadmap D184, D185): minutes from 1 to
     * [SpeechLimits.MAX_KEEP_LOADED_MINUTES], or [SpeechLimits.KEEP_LOADED_UNTIL_RELEASED]; absent or 0 keeps nothing.
     * The ready event then carries [SpeechResultKeys.LEASE_ID].
     */
    const val KEEP_LOADED = "keepLoaded"

    /**
     * Boolean: `openWakeSession` runs in the background: it yields the microphone to every other microphone session and
     * resumes after it, reporting paused and resumed events (feature [SpeechContract.FEATURE_BACKGROUND_WAKE], roadmap
     * D190).
     */
    const val BACKGROUND = "background"

    /** String: the lease `release` returns ([SpeechResultKeys.LEASE_ID] of a `prepare` completion or a ready event). */
    const val LEASE_ID = "leaseId"

    /** Boolean: `setResidentEnabled` switches the resident wake words on or off. */
    const val ENABLED = "enabled"

    /** ArrayList of Bundle: the resident rules `setResident` stores, replacing all of them (at most [SpeechLimits.MAX_RESIDENT_RULES]). */
    const val RULES = "rules"

    /** String: the action of a resident rule, one of [SpeechContract.RESIDENT_ACTIONS] (default [SpeechContract.RESIDENT_ACTION_OPEN]). */
    const val ACTION = "action"

    /** String: absolute path of the script of [SpeechContract.RESIDENT_ACTION_SCRIPT]. */
    const val SCRIPT = "script"

    /** String: the argument string passed to that script (at most [SpeechLimits.MAX_RESIDENT_ARGUMENTS_CHARS]). */
    const val ARGUMENTS = "arguments"

    /**
     * Boolean: `openSession`, `recognizeFile` and the `thenListen` rounds of `openWakeSession` add word timestamps to
     * every final result ([SpeechResultKeys.WORD_OFFSETS], [SpeechResultKeys.WORD_STARTS], [SpeechResultKeys.WORD_ENDS];
     * feature [SpeechContract.FEATURE_TIMESTAMPS], 3-Macaw Speech roadmap D256, D263). The host sends it only as `true`
     * and only to a plugin that lists the feature, without changing the call version of the request; a plugin reads it in
     * requests of any version.
     */
    const val TIMESTAMPS = "timestamps"

    // 3-Macaw Speech roadmap P15.4 (D273 - D279, 3-Macaw Speech 1.7.0): added to version 3 before its first release. The
    // host sends them only to a plugin that lists their feature, in requests stamped [SpeechContract.CALL_VERSION_3].

    /**
     * Boolean: `openWakeSession` yields the microphone while another app records and listens again 2 seconds after the
     * last recording of another app ended, with paused / resumed events of the reason [SpeechContract.PAUSE_REASON_APP]
     * (feature [SpeechContract.FEATURE_AUTO_YIELD], D278); in `setResident` the switch of the resident wake words
     * (D279), and with it [RULES] may be absent (the rules are kept).
     */
    const val AUTO_YIELD = "autoYield"

    /** Boolean: `setResidentPaused`, whether [HOLDER] keeps the resident wake words paused (feature [SpeechContract.FEATURE_PAUSE], D277). */
    const val PAUSED = "paused"

    /**
     * IBinder ([android.os.Bundle.putBinder]): `setResidentPaused`, a token of the caller. The resident wake words stay
     * paused while any token holds a pause; the pause of a token ends when it is cleared or its process dies (D277).
     */
    const val HOLDER = "holder"
}
