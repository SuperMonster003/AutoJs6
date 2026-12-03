package org.autojs.plugin.speech.api

/**
 * Keys of the answer, event, progress and snapshot Bundles of [ISpeechPlugin] (roadmap appendix B.3). A failed call
 * carries [SpeechContract.KEY_ERROR_CODE] and [SpeechContract.KEY_ERROR_MESSAGE] only; a successful answer carries the
 * keys of its operation and never an error code.
 *
 * zh-CN: [ISpeechPlugin] 应答, 事件, 进度与快照 Bundle 的键 (路线图附录 B.3). 失败的调用只带 [SpeechContract.KEY_ERROR_CODE] 与
 * [SpeechContract.KEY_ERROR_MESSAGE]; 成功的应答带其操作的键, 且从不带错误码.
 */
object SpeechResultKeys {

    // Recognition results (`recognizeFile`, `partial` / `final` events).

    /** String: recognized text (a final result or the text so far). */
    const val TEXT = "text"

    /** ArrayList of Bundle: the utterances of a file, each keyed by [START_MILLIS], [END_MILLIS], [TEXT], [LANGUAGE] and [TAGS]. */
    const val SEGMENTS = "segments"

    /** Int: index of the utterance an event belongs to (0 based, per session). */
    const val SEGMENT_INDEX = "segmentIndex"

    /** Long: start of a segment in milliseconds from the beginning of the audio. */
    const val START_MILLIS = "startMillis"

    /** Long: end of a segment in milliseconds. */
    const val END_MILLIS = "endMillis"

    /** String: language the model reported for a result or segment. */
    const val LANGUAGE = "language"

    /** Bundle, optional: model tags of a segment ([TAG_EMOTION], [TAG_EVENT]; SenseVoice). */
    const val TAGS = "tags"
    const val TAG_EMOTION = "emotion"
    const val TAG_EVENT = "event"

    /** Long: duration of the processed audio in milliseconds. */
    const val DURATION_MILLIS = "durationMillis"

    /** String: id of the model that produced a result or serves a session. */
    const val MODEL_ID = "modelId"

    /** ArrayList of Bundle: warnings keyed by [SpeechContract.KEY_ERROR_CODE] and [SpeechContract.KEY_ERROR_MESSAGE]. */
    const val WARNINGS = "warnings"

    // Voice activity (`detectVoice`, `vad` events).

    /** Boolean: whether speech is active after a `vad` event. */
    const val ACTIVE = "active"

    // Wake hits (`wake` events).

    /** String: the keyword that fired, as the script wrote it. */
    const val KEYWORD = "keyword"

    /** Float: score of the hit. */
    const val SCORE = "score"

    /** Long: epoch milliseconds of the hit. */
    const val TIMESTAMP_MILLIS = "timestampMillis"

    // Session life cycle (`ready`, `end` events and `snapshot`).

    /** String: plugin-side session id (`ready` event, `snapshot`). */
    const val SESSION_ID = "sessionId"

    /** String: one of [SpeechContract.STATES] (`snapshot`). */
    const val STATE = "state"

    /** String: one of [SpeechContract.REASONS] (`end` event). */
    const val REASON = "reason"

    /** Int: index of the dictation round of a wake session (`ready` and `end` events of the listen callback). */
    const val ROUND = "round"

    // Synthesis (`synthesizeToFile` completion).

    /** Int: sample rate of the written WAV. */
    const val SAMPLE_RATE = "sampleRate"

    /** String: speaker that was used. */
    const val SPEAKER_ID = "speakerId"

    /** Long: bytes written. */
    const val SIZE_BYTES = "sizeBytes"

    // Model management answers.

    /** ArrayList of Bundle: models keyed by [SpeechModelKeys] (`listModels`). */
    const val MODELS = "models"

    /** Bundle: one model keyed by [SpeechModelKeys] (`installModel`, `importModel`, `setDefaultModel` completions). */
    const val MODEL = "model"

    /** Boolean: whether `removeModel` deleted anything. */
    const val REMOVED = "removed"

    /** Int: catalog version after `refreshCatalog`. */
    const val CATALOG_VERSION = "catalogVersion"

    /** Boolean: whether `refreshCatalog` installed a newer catalog. */
    const val UPDATED = "updated"

    // Speakers (contract version 2). Scores are cosine similarities of embeddings in -1.0 - 1.0 ([SCORE]); no answer
    // ever carries an embedding (roadmap D125).

    /** String: speaker name (`enrollSpeaker`, `verifySpeaker`, the best match of `identifySpeaker`, entries of [SPEAKERS] and [CANDIDATES]). */
    const val NAME = "name"

    /** Boolean: whether [SCORE] reached [THRESHOLD]. */
    const val MATCHED = "matched"

    /** Float: the threshold the score was compared with. */
    const val THRESHOLD = "threshold"

    /** ArrayList of Bundle: the closest speakers of `identifySpeaker`, each keyed by [NAME] and [SCORE], best first. */
    const val CANDIDATES = "candidates"

    /** ArrayList of Bundle: `listSpeakers`, each keyed by [NAME], [SAMPLES], [UPDATED_AT] and [MODEL_ID]. */
    const val SPEAKERS = "speakers"

    /** Int: recordings averaged into a speaker's voiceprint. */
    const val SAMPLES = "samples"

    /** Long: epoch milliseconds of a speaker's last enrollment. */
    const val UPDATED_AT = "updatedAt"

    // Offline analyses (contract version 2, roadmap D147 - D151). Every completion carries [DURATION_MILLIS] and
    // [MODEL_ID]. Lists that may grow long travel as parallel primitive arrays of equal length (roadmap D151), so a 30
    // minute file stays inside [SpeechLimits.MAX_EVENT_BYTES].

    /** long[]: `diarizeFile`, start of each speaker turn in milliseconds, ascending. */
    const val SEGMENT_STARTS = "segmentStarts"

    /** long[]: `diarizeFile`, end of each speaker turn in milliseconds. */
    const val SEGMENT_ENDS = "segmentEnds"

    /** int[]: `diarizeFile`, speaker of each turn, numbered from 0 in order of first appearance. */
    const val SEGMENT_SPEAKERS = "segmentSpeakers"

    /** Int: `diarizeFile`, speakers found. */
    const val SPEAKER_COUNT = "speakerCount"

    /** ArrayList of Bundle: `diarizeFile` with `identify`, one per speaker keyed by [SPEAKER], [NAME] (absent below the threshold) and [SCORE]. */
    const val NAMES = "names"

    /** Int: speaker number of an entry of [NAMES]. */
    const val SPEAKER = "speaker"

    // `detectLanguage` answers [LANGUAGE] (the most voted whisper language code), [CANDIDATES] (each keyed by [LANGUAGE]
    // and [SCORE], the share of the windows, most voted first) and [SEGMENTS] (one per window, each keyed by
    // [START_MILLIS], [END_MILLIS] and [LANGUAGE]).

    /** ArrayList of Bundle: `tagAudio`, the strongest labels keyed by [LABEL], [MID], [SCORE], [START_MILLIS] and [END_MILLIS] (its best window). */
    const val LABELS = "labels"

    /** String: AudioSet display name of a label (English). */
    const val LABEL = "label"

    /** String: AudioSet ontology id of a label, such as `/m/0bt9lr`. */
    const val MID = "mid"

    /** long[]: `tagAudio` with `timeline`, start of each window in milliseconds. */
    const val TIMELINE_STARTS = "timelineStarts"

    /** long[]: `tagAudio` with `timeline`, end of each window. */
    const val TIMELINE_ENDS = "timelineEnds"

    /** int[]: `tagAudio` with `timeline`, [TIMELINE_TOP_K] positions into [LABEL_NAMES] / [LABEL_MIDS] per window, window by window. */
    const val TIMELINE_LABELS = "timelineLabels"

    /** float[]: `tagAudio` with `timeline`, the scores of [TIMELINE_LABELS]. */
    const val TIMELINE_SCORES = "timelineScores"

    /** Int: `tagAudio` with `timeline`, labels per window. */
    const val TIMELINE_TOP_K = "timelineTopK"

    /** String[]: `tagAudio` with `timeline`, the labels [TIMELINE_LABELS] refers to. */
    const val LABEL_NAMES = "labelNames"

    /** String[]: `tagAudio` with `timeline`, the AudioSet ids of [LABEL_NAMES]. */
    const val LABEL_MIDS = "labelMids"

    // Contract version 3 (3-Macaw Speech roadmap D184 - D190, D194): leases, the resident wake words and their hits.
    // A resident rule is keyed by [KEYWORD], [ACTION], [SCRIPT] and [ARGUMENTS]; a hit by [KEYWORD], [MATCHED_TEXT],
    // [ACTION] and [TIME_MILLIS]; paused and resumed events by [REASON].

    /** String: the lease of a `prepare` completion, and of the ready event of a session opened with `keepLoaded`. */
    const val LEASE_ID = "leaseId"

    /** Long: milliseconds the engines of a `prepare` took to load (0 when they were loaded already). */
    const val LOAD_MILLIS = "loadMillis"

    /** Boolean: `getResident` / `setResidentEnabled`, whether the resident wake words are switched on. */
    const val ENABLED = "enabled"

    /** Boolean: `setResidentEnabled(true)`, whether the resident wake words listen now. */
    const val STARTED = "started"

    /**
     * Boolean: `setResidentEnabled(true)` was kept but the system refused to start the plugin's foreground service from
     * the background; it takes effect when the plugin is next opened (roadmap D189).
     */
    const val RESTART_NEEDED = "restartNeeded"

    /** ArrayList of Bundle: `getResident` / `setResident`, the resident rules in their order. */
    const val RULES = "rules"

    /** String: one of [SpeechContract.RESIDENT_ACTIONS]. */
    const val ACTION = "action"

    /** String: absolute path of the script of [SpeechContract.RESIDENT_ACTION_SCRIPT]. */
    const val SCRIPT = "script"

    /** String: the argument string passed to that script. */
    const val ARGUMENTS = "arguments"

    /** String: what was heard when a resident hit matched more than its keyword (absent otherwise). */
    const val MATCHED_TEXT = "matchedText"

    /** Long: epoch milliseconds of a resident hit (roadmap D194). */
    const val TIME_MILLIS = "timeMillis"

    // Word timestamps (feature [SpeechContract.FEATURE_TIMESTAMPS], 3-Macaw Speech roadmap D256 - D262): with
    // [SpeechOptionKeys.TIMESTAMPS] every [SEGMENTS] Bundle of `recognizeFile` and every final event carries the three
    // arrays below, of the same length n >= 1. Element i is [TEXT] from [WORD_OFFSETS] i to [WORD_OFFSETS] i + 1 (the
    // last to the end), so the elements joined give [TEXT]; an element keeps the space in front of it. The host turns
    // them into the `words` of the script results.

    /** int[]: where each element starts in [TEXT], in UTF-16 units; the first is 0 and they increase strictly. */
    const val WORD_OFFSETS = "wordOffsets"

    /**
     * long[]: start of each element in milliseconds, on the time axis of [START_MILLIS] / [END_MILLIS], within them and
     * never decreasing (the engine's timestamp of the token with the element's first letter or digit, D259).
     */
    const val WORD_STARTS = "wordStarts"

    /** long[]: end of each element in milliseconds, inferred: the next element's start, [END_MILLIS] for the last (D259). */
    const val WORD_ENDS = "wordEnds"

    // 3-Macaw Speech roadmap P15.4 (D273 - D279, 3-Macaw Speech 1.7.0).

    /**
     * Boolean: `getResident`, `setResident` and `setResidentPaused`, whether any holder keeps the resident wake words
     * paused (feature [SpeechContract.FEATURE_PAUSE], D277); `ISpeechSession.pause` / `resume`, whether the session is
     * paused by its script afterwards (D275).
     */
    const val PAUSED = "paused"

    /** Boolean: `getResident` / `setResident`, the switch of yielding to other apps (feature [SpeechContract.FEATURE_AUTO_YIELD], D279). */
    const val AUTO_YIELD = "autoYield"
}
