package org.autojs.autojs.core.plugin.speech

import android.os.Bundle
import android.os.IBinder
import android.util.Log
import org.autojs.plugin.speech.api.SpeechContract
import org.autojs.plugin.speech.api.SpeechErrorCodes
import org.autojs.plugin.speech.api.SpeechLimits
import org.autojs.plugin.speech.api.SpeechModelKeys
import org.autojs.plugin.speech.api.SpeechOptionKeys
import org.autojs.plugin.speech.api.SpeechResultKeys

/**
 * Bundle shapes of the speech contract as written and read by the host (roadmap D21, appendix C.1): every request
 * carries the host's contract version, answers are checked for their version and error code, and the answer, event and
 * model Bundles become plain JVM values (maps, lists, strings, booleans and numbers) before they leave the Binder
 * thread, so the script layer never touches a Bundle.
 * zh-CN: 宿主读写的语音契约 Bundle 形态 (路线图 D21, 附录 C.1): 每个请求带宿主的契约版本, 应答检查其版本与错误码, 应答, 事件与模型 Bundle
 * 在离开 Binder 线程前转换为普通 JVM 值 (map, list, 字符串, 布尔与数字), 因此脚本层从不接触 Bundle.
 */
object SpeechBundles {

    /**
     * The Bundle every request carries, stamped with the contract [version] of its call ([SpeechContract.CALL_VERSION_1]
     * for the methods of version 1, which every plugin answers; roadmap D136); [build] adds the request keys.
     * zh-CN: 每个请求携带的 Bundle, 带其调用所属的契约 [version] (版本 1 的方法为 [SpeechContract.CALL_VERSION_1], 所有插件都应答; 路线图
     * D136); [build] 添加请求键.
     */
    fun request(version: Int = SpeechContract.CALL_VERSION_1, build: Bundle.() -> Unit = {}): Bundle = Bundle().apply {
        putInt(SpeechContract.KEY_CONTRACT_VERSION, version)
        build()
    }

    /**
     * `openSession`: stamped [SpeechContract.CALL_VERSION_3] when the [agreed] contract version is 3 or later (3-Macaw
     * Speech roadmap D274: the plugin sends `MICROPHONE_BUSY` only to calls of version 3) or the request carries
     * `keepLoaded`, [SpeechContract.CALL_VERSION_1] otherwise, so a plugin of version 1 or 2 reads every dictation as
     * before. A plugin of version 3 reads a request of version 3 without the keys of version 3 as one of version 1.
     * zh-CN: `openSession`: 商定的契约版本 [agreed] 为 3 或更高 (3-Macaw Speech 路线图 D274: 插件只向版本 3 的调用发送 `MICROPHONE_BUSY`) 或请求携带
     * `keepLoaded` 时标为 [SpeechContract.CALL_VERSION_3], 否则为 [SpeechContract.CALL_VERSION_1], 因此版本 1 或 2 的插件照旧读取每个听写请求.
     * 版本 3 的插件把不含版本 3 键的版本 3 请求当作版本 1 的请求读取.
     */
    fun listen(request: SpeechListenRequest, agreed: Int = SpeechContract.CALL_VERSION_1): Bundle = request(callVersion(request.keepLoaded, false, agreed)) {
        putListen(request)
        putKeepLoaded(request.keepLoaded)
    }

    /**
     * `openWakeSession`: stamped like [listen], with `background` and `autoYield` (sent as given; the caller drops it for
     * a plugin without [SpeechContract.FEATURE_AUTO_YIELD], 3-Macaw Speech roadmap D279) as well.
     * zh-CN: `openWakeSession`: 标记方式同 [listen], 另含 `background` 与 `autoYield` (原样发送; 插件不提供 [SpeechContract.FEATURE_AUTO_YIELD] 时由
     * 调用方去掉, 3-Macaw Speech 路线图 D279).
     */
    fun wake(request: SpeechWakeRequest, agreed: Int = SpeechContract.CALL_VERSION_1): Bundle = request(callVersion(request.keepLoaded, request.background, agreed)) {
        putKeepLoaded(request.keepLoaded)
        if (request.background) putBoolean(SpeechOptionKeys.BACKGROUND, true)
        request.autoYield?.let { putBoolean(SpeechOptionKeys.AUTO_YIELD, it) }
        request.model?.let { putString(SpeechOptionKeys.MODEL, it) }
        putLong(SpeechOptionKeys.MIN_INTERVAL_MILLIS, request.minIntervalMillis)
        putParcelableArrayList(SpeechOptionKeys.KEYWORDS, ArrayList(request.keywords.map { keyword ->
            Bundle().apply {
                putString(SpeechOptionKeys.KEYWORD, keyword.keyword)
                keyword.boost?.let { putFloat(SpeechOptionKeys.BOOST, it.toFloat()) }
                keyword.threshold?.let { putFloat(SpeechOptionKeys.THRESHOLD, it.toFloat()) }
            }
        }))
        request.thenListen?.let { listen -> putBundle(SpeechOptionKeys.THEN_LISTEN, Bundle().apply { putListen(listen) }) }
    }

    fun recognize(request: SpeechRecognizeRequest, displayName: String?): Bundle = request {
        request.model?.let { putString(SpeechOptionKeys.MODEL, it) }
        request.language?.let { putString(SpeechOptionKeys.LANGUAGE, it) }
        if (request.hotwords.isNotEmpty()) putStringArray(SpeechOptionKeys.HOTWORDS, request.hotwords.toTypedArray())
        putBoolean(SpeechOptionKeys.PUNCTUATION, request.punctuation)
        putBoolean(SpeechOptionKeys.VAD, request.vad)
        if (request.timestamps) putBoolean(SpeechOptionKeys.TIMESTAMPS, true)
        displayName?.let { putString(SpeechOptionKeys.DISPLAY_NAME, it) }
    }

    fun detectVoice(request: SpeechVadRequest, displayName: String?): Bundle = request {
        request.model?.let { putString(SpeechOptionKeys.MODEL, it) }
        request.threshold?.let { putFloat(SpeechOptionKeys.VAD_THRESHOLD, it.toFloat()) }
        request.minSpeechMillis?.let { putLong(SpeechOptionKeys.MIN_SPEECH_MILLIS, it) }
        request.minSilenceMillis?.let { putLong(SpeechOptionKeys.MIN_SILENCE_MILLIS, it) }
        displayName?.let { putString(SpeechOptionKeys.DISPLAY_NAME, it) }
    }

    fun synthesis(request: SpeechSynthesisRequest): Bundle = request {
        putString(SpeechOptionKeys.TEXT, request.text)
        request.model?.let { putString(SpeechOptionKeys.MODEL, it) }
        request.speaker?.let { putString(SpeechOptionKeys.SPEAKER, it) }
        request.speed?.let { putDouble(SpeechOptionKeys.SPEED, it) }
        putString(SpeechOptionKeys.FORMAT, request.format)
    }

    fun modelQuery(query: SpeechModelQuery): Bundle = request {
        query.kind?.let { putString(SpeechOptionKeys.KIND, it) }
        query.language?.let { putString(SpeechOptionKeys.LANGUAGE, it) }
        query.installed?.let { putBoolean(SpeechOptionKeys.INSTALLED, it) }
    }

    fun install(request: SpeechInstallRequest): Bundle = request {
        putString(SpeechOptionKeys.MODEL, request.id)
        putBoolean(SpeechOptionKeys.ACCEPT_LICENSE, request.acceptLicense)
    }

    fun importModel(request: SpeechImportRequest, displayName: String?): Bundle = request {
        request.id?.let { putString(SpeechOptionKeys.MODEL, it) }
        request.kind?.let { putString(SpeechOptionKeys.KIND, it) }
        request.modelType?.let { putString(SpeechOptionKeys.MODEL_TYPE, it) }
        request.name?.let { putString(SpeechOptionKeys.NAME, it) }
        if (request.languages.isNotEmpty()) putStringArray(SpeechOptionKeys.LANGUAGES, request.languages.toTypedArray())
        putBoolean(SpeechOptionKeys.ACCEPT_LICENSE, request.acceptLicense)
        displayName?.let { putString(SpeechOptionKeys.DISPLAY_NAME, it) }
    }

    fun modelRequest(id: String, kind: String? = null): Bundle = request {
        putString(SpeechOptionKeys.MODEL, id)
        kind?.let { putString(SpeechOptionKeys.KIND, it) }
    }

    // Leases and the resident wake words (contract version 3, roadmap D184 - D189, D194).

    fun prepare(request: SpeechPrepareRequest): Bundle = request(SpeechContract.CALL_VERSION_3) {
        request.model?.let { putString(SpeechOptionKeys.MODEL, it) }
        request.language?.let { putString(SpeechOptionKeys.LANGUAGE, it) }
        putString(SpeechOptionKeys.KIND, request.kind)
    }

    fun release(leaseId: String): Bundle = request(SpeechContract.CALL_VERSION_3) { putString(SpeechOptionKeys.LEASE_ID, leaseId) }

    fun residentQuery(): Bundle = request(SpeechContract.CALL_VERSION_3)

    fun resident(rules: List<SpeechResidentRule>): Bundle = resident(SpeechResidentSet(rules))

    /**
     * `setResident` with the rules and, for a plugin with [SpeechContract.FEATURE_AUTO_YIELD], the `autoYield` switch
     * (3-Macaw Speech roadmap D279); either may be absent, never both.
     * zh-CN: 带规则的 `setResident`, 插件提供 [SpeechContract.FEATURE_AUTO_YIELD] 时另带 `autoYield` 开关 (3-Macaw Speech 路线图 D279); 两者都可以
     * 缺省, 但不会同时缺省.
     */
    fun resident(set: SpeechResidentSet): Bundle = request(SpeechContract.CALL_VERSION_3) {
        set.rules?.let { rules ->
            putParcelableArrayList(SpeechOptionKeys.RULES, ArrayList(rules.map { rule ->
                Bundle().apply {
                    putString(SpeechOptionKeys.KEYWORD, rule.keyword)
                    putString(SpeechOptionKeys.ACTION, rule.action)
                    rule.script?.let { putString(SpeechOptionKeys.SCRIPT, it) }
                    rule.arguments?.let { putString(SpeechOptionKeys.ARGUMENTS, it) }
                }
            }))
        }
        set.autoYield?.let { putBoolean(SpeechOptionKeys.AUTO_YIELD, it) }
    }

    fun residentEnabled(enabled: Boolean): Bundle = request(SpeechContract.CALL_VERSION_3) { putBoolean(SpeechOptionKeys.ENABLED, enabled) }

    /**
     * `setResidentPaused` (3-Macaw Speech roadmap D277): [paused] for the script whose [holder] Binder the plugin keeps
     * while it pauses the resident wake words (it links to the holder's death).
     * zh-CN: `setResidentPaused` (3-Macaw Speech 路线图 D277): 由持有者 Binder [holder] 所属脚本给出的 [paused]; 暂停期间插件保留该持有者 (并监听其死亡).
     */
    fun residentPaused(paused: Boolean, holder: IBinder): Bundle = request(SpeechContract.CALL_VERSION_3) {
        putBoolean(SpeechOptionKeys.PAUSED, paused)
        putBinder(SpeechOptionKeys.HOLDER, holder)
    }

    /** `pause` / `resume` of a wake session (3-Macaw Speech roadmap D275). zh-CN: 唤醒会话的 `pause` / `resume` (3-Macaw Speech 路线图 D275). */
    fun sessionPause(): Bundle = request(SpeechContract.CALL_VERSION_3)

    /**
     * The script's `{ enabled, rules: [{ keyword, action, script?, arguments? }], paused?, autoYield? }` from the [plain]
     * answer of `getResident` / `setResident` (roadmap D186); a rule without an action reads as
     * [SpeechContract.RESIDENT_ACTION_OPEN]. `paused` and `autoYield` (3-Macaw Speech roadmap D277, D279) appear when the
     * plugin answers them (3-Macaw Speech 1.7.0 and later), so the answer of an older plugin keeps its shape.
     * zh-CN: 由 `getResident` / `setResident` 的 [plain] 应答构造脚本的 `{ enabled, rules, paused?, autoYield? }` (路线图 D186); 未带动作的规则视为
     * [SpeechContract.RESIDENT_ACTION_OPEN]. `paused` 与 `autoYield` (3-Macaw Speech 路线图 D277, D279) 在插件应答它们时出现 (3-Macaw Speech 1.7.0
     * 及更新), 因此较旧插件的应答保持原有形态.
     */
    fun residentConfig(plain: Map<String, Any?>): Map<String, Any?> = linkedMapOf(
        SpeechResultKeys.ENABLED to (plain[SpeechResultKeys.ENABLED] == true),
        SpeechResultKeys.RULES to entries(plain[SpeechResultKeys.RULES]).map { entry ->
            linkedMapOf<String, Any?>(
                SpeechResultKeys.KEYWORD to entry[SpeechResultKeys.KEYWORD],
                SpeechResultKeys.ACTION to (entry[SpeechResultKeys.ACTION] ?: SpeechContract.RESIDENT_ACTION_OPEN),
            ).apply {
                entry[SpeechResultKeys.SCRIPT]?.let { put(SpeechResultKeys.SCRIPT, it) }
                entry[SpeechResultKeys.ARGUMENTS]?.let { put(SpeechResultKeys.ARGUMENTS, it) }
            }
        },
    ).apply {
        if (plain.containsKey(SpeechResultKeys.PAUSED)) put(SpeechResultKeys.PAUSED, plain[SpeechResultKeys.PAUSED] == true)
        if (plain.containsKey(SpeechResultKeys.AUTO_YIELD)) put(SpeechResultKeys.AUTO_YIELD, plain[SpeechResultKeys.AUTO_YIELD] == true)
    }

    /** The script's `{ paused }` of `setResidentPaused` (3-Macaw Speech roadmap D277). zh-CN: `setResidentPaused` 的脚本结果 (3-Macaw Speech 路线图 D277). */
    fun residentPause(plain: Map<String, Any?>): Map<String, Any?> = linkedMapOf(SpeechResultKeys.PAUSED to (plain[SpeechResultKeys.PAUSED] == true))

    /** The script's `{ started, restartNeeded }` of `setResidentEnabled` (roadmap D189). zh-CN: `setResidentEnabled` 的脚本结果 (路线图 D189). */
    fun residentSwitch(plain: Map<String, Any?>): Map<String, Any?> = linkedMapOf(
        SpeechResultKeys.STARTED to (plain[SpeechResultKeys.STARTED] == true),
        SpeechResultKeys.RESTART_NEEDED to (plain[SpeechResultKeys.RESTART_NEEDED] == true),
    )

    /** The script's `{ keyword, matchedText?, action, timeMillis }` of one resident hit (roadmap D194). zh-CN: 一次常驻命中的脚本值 (路线图 D194). */
    fun residentHit(plain: Map<String, Any?>): Map<String, Any?> = linkedMapOf<String, Any?>(SpeechResultKeys.KEYWORD to plain[SpeechResultKeys.KEYWORD]).apply {
        plain[SpeechResultKeys.MATCHED_TEXT]?.let { put(SpeechResultKeys.MATCHED_TEXT, it) }
        put(SpeechResultKeys.ACTION, plain[SpeechResultKeys.ACTION] ?: SpeechContract.RESIDENT_ACTION_OPEN)
        put(SpeechResultKeys.TIME_MILLIS, plain[SpeechResultKeys.TIME_MILLIS])
    }

    /** The call version of `openSession` / `openWakeSession`, shown to the tests. zh-CN: `openSession` / `openWakeSession` 的调用版本, 对测试可见. */
    internal fun callVersion(keepLoaded: Int?, background: Boolean, agreed: Int): Int =
        if (agreed >= SpeechContract.CALL_VERSION_3 || keepLoaded != null || background) SpeechContract.CALL_VERSION_3 else SpeechContract.CALL_VERSION_1

    private fun Bundle.putKeepLoaded(keepLoaded: Int?) {
        keepLoaded?.let { putInt(SpeechOptionKeys.KEEP_LOADED, it) }
    }

    // Speakers (contract version 2, roadmap D132 - D134).

    fun enrollSpeaker(request: SpeechEnrollRequest, displayNames: List<String>): Bundle = request(SpeechContract.CALL_VERSION_2) {
        putString(SpeechOptionKeys.NAME, request.name)
        putBoolean(SpeechOptionKeys.REPLACE, request.replace)
        request.model?.let { putString(SpeechOptionKeys.MODEL, it) }
        putStringArray(SpeechOptionKeys.DISPLAY_NAMES, displayNames.toTypedArray())
    }

    fun verifySpeaker(request: SpeechVerifyRequest, displayName: String?): Bundle = request(SpeechContract.CALL_VERSION_2) {
        putString(SpeechOptionKeys.NAME, request.name)
        request.threshold?.let { putDouble(SpeechOptionKeys.THRESHOLD, it) }
        displayName?.let { putString(SpeechOptionKeys.DISPLAY_NAME, it) }
    }

    fun identifySpeaker(request: SpeechIdentifyRequest, displayName: String?): Bundle = request(SpeechContract.CALL_VERSION_2) {
        request.threshold?.let { putDouble(SpeechOptionKeys.THRESHOLD, it) }
        putInt(SpeechOptionKeys.TOP_K, request.topK)
        displayName?.let { putString(SpeechOptionKeys.DISPLAY_NAME, it) }
    }

    /** `listSpeakers` (no [name]) and `removeSpeaker`. zh-CN: `listSpeakers` (无 [name]) 与 `removeSpeaker`. */
    fun speakerRequest(name: String? = null): Bundle = request(SpeechContract.CALL_VERSION_2) {
        name?.let { putString(SpeechOptionKeys.NAME, it) }
    }

    /**
     * The script's `{ name, score, matched, threshold }` of `verifySpeaker`, or with `candidates` of `identifySpeaker`
     * (`name` null when no score reached the threshold); scores and thresholds rounded to four decimals, never an
     * embedding (roadmap D125, D133).
     * zh-CN: 脚本得到的 `verifySpeaker` 结果 `{ name, score, matched, threshold }`, 或带 `candidates` 的 `identifySpeaker` 结果 (没有分数达到
     * 阈值时 `name` 为 null); 分数与阈值保留四位小数, 从不含嵌入向量 (路线图 D125, D133).
     */
    fun speakerMatch(answer: Bundle, identify: Boolean): Map<String, Any?> {
        val plain = plain(answer)
        val result = linkedMapOf<String, Any?>(
            SpeechResultKeys.NAME to plain[SpeechResultKeys.NAME],
            SpeechResultKeys.SCORE to score(plain[SpeechResultKeys.SCORE]),
            SpeechResultKeys.MATCHED to (plain[SpeechResultKeys.MATCHED] == true),
            SpeechResultKeys.THRESHOLD to score(plain[SpeechResultKeys.THRESHOLD]),
        )
        if (identify) {
            result[SpeechResultKeys.CANDIDATES] = (plain[SpeechResultKeys.CANDIDATES] as? List<*>).orEmpty().mapNotNull { item ->
                val candidate = item as? Map<*, *> ?: return@mapNotNull null
                linkedMapOf(SpeechResultKeys.NAME to candidate[SpeechResultKeys.NAME], SpeechResultKeys.SCORE to score(candidate[SpeechResultKeys.SCORE]))
            }
        }
        return result
    }

    /** The `enrollSpeaker` answer: `{ name, samples, durationMillis, modelId }`. zh-CN: `enrollSpeaker` 的应答. */
    fun speakerEnrollment(answer: Bundle): Map<String, Any?> {
        val plain = plain(answer)
        return linkedMapOf(
            SpeechResultKeys.NAME to plain[SpeechResultKeys.NAME],
            SpeechResultKeys.SAMPLES to plain[SpeechResultKeys.SAMPLES],
            SpeechResultKeys.DURATION_MILLIS to plain[SpeechResultKeys.DURATION_MILLIS],
            SpeechResultKeys.MODEL_ID to plain[SpeechResultKeys.MODEL_ID],
        )
    }

    /** The speakers of a `listSpeakers` answer: `{ name, samples, updatedAt, modelId }` each. zh-CN: `listSpeakers` 应答中的说话人. */
    fun speakers(answer: Bundle): List<Map<String, Any?>> {
        @Suppress("DEPRECATION")
        val list = answer.getParcelableArrayList<Bundle>(SpeechResultKeys.SPEAKERS).orEmpty()
        return list.take(SpeechLimits.MAX_SPEAKERS).map { bundle ->
            val plain = plain(bundle)
            linkedMapOf(
                SpeechResultKeys.NAME to plain[SpeechResultKeys.NAME],
                SpeechResultKeys.SAMPLES to plain[SpeechResultKeys.SAMPLES],
                SpeechResultKeys.UPDATED_AT to plain[SpeechResultKeys.UPDATED_AT],
                SpeechResultKeys.MODEL_ID to plain[SpeechResultKeys.MODEL_ID],
            )
        }
    }

    private fun score(value: Any?): Double? = (value as? Number)?.toDouble()?.let { Math.round(it * 10_000) / 10_000.0 }

    private fun Bundle.putListen(request: SpeechListenRequest) {
        request.model?.let { putString(SpeechOptionKeys.MODEL, it) }
        request.language?.let { putString(SpeechOptionKeys.LANGUAGE, it) }
        putString(SpeechOptionKeys.SOURCE, request.source)
        putInt(SpeechOptionKeys.SAMPLE_RATE, request.sampleRate)
        putBoolean(SpeechOptionKeys.VAD, request.vad)
        putLong(SpeechOptionKeys.SILENCE_END_MILLIS, request.silenceEndMillis)
        putLong(SpeechOptionKeys.MAX_DURATION_MILLIS, request.maxDurationMillis)
        putLong(SpeechOptionKeys.TIMEOUT_MILLIS, request.timeoutMillis)
        if (request.hotwords.isNotEmpty()) putStringArray(SpeechOptionKeys.HOTWORDS, request.hotwords.toTypedArray())
        putBoolean(SpeechOptionKeys.PUNCTUATION, request.punctuation)
        if (request.timestamps) putBoolean(SpeechOptionKeys.TIMESTAMPS, true)
    }

    // Offline analyses (contract version 2, roadmap D147 - D151).

    fun diarize(request: SpeechDiarizeRequest, displayName: String?): Bundle = request(SpeechContract.CALL_VERSION_2) {
        request.model?.let { putString(SpeechOptionKeys.MODEL, it) }
        request.speakerModel?.let { putString(SpeechOptionKeys.SPEAKER_MODEL, it) }
        putInt(SpeechOptionKeys.SPEAKER_COUNT, request.speakers)
        request.threshold?.let { putFloat(SpeechOptionKeys.THRESHOLD, it.toFloat()) }
        putBoolean(SpeechOptionKeys.IDENTIFY, request.identify)
        displayName?.let { putString(SpeechOptionKeys.DISPLAY_NAME, it) }
    }

    fun detectLanguage(request: SpeechLanguageRequest, displayName: String?): Bundle = request(SpeechContract.CALL_VERSION_2) {
        request.model?.let { putString(SpeechOptionKeys.MODEL, it) }
        putInt(SpeechOptionKeys.WINDOWS, request.windows)
        displayName?.let { putString(SpeechOptionKeys.DISPLAY_NAME, it) }
    }

    fun tag(request: SpeechTagRequest, displayName: String?): Bundle = request(SpeechContract.CALL_VERSION_2) {
        request.model?.let { putString(SpeechOptionKeys.MODEL, it) }
        putInt(SpeechOptionKeys.TOP_K, request.topK)
        putBoolean(SpeechOptionKeys.TIMELINE, request.timeline)
        displayName?.let { putString(SpeechOptionKeys.DISPLAY_NAME, it) }
    }

    /**
     * The script's `{ segments: [{ startMillis, endMillis, speaker }], speakers, durationMillis, modelId }` of
     * `diarizeFile` from its [plain] completion, with `names: [{ speaker, name, score }]` when the plugin identified the
     * speakers (roadmap D147); the parallel arrays of the answer (D151) must have one length.
     * zh-CN: 由 `diarizeFile` 的 [plain] 完成值构造脚本结果, 插件辨认了说话人时另有 `names: [{ speaker, name, score }]` (路线图 D147); 应答中的
     * 并列数组 (D151) 须等长.
     */
    fun diarization(plain: Map<String, Any?>): Map<String, Any?> {
        val starts = numbers(plain[SpeechResultKeys.SEGMENT_STARTS])
        val ends = numbers(plain[SpeechResultKeys.SEGMENT_ENDS])
        val speakers = numbers(plain[SpeechResultKeys.SEGMENT_SPEAKERS]).map { it.toInt() }
        if (ends.size != starts.size || speakers.size != starts.size) {
            throw SpeechErrorMapper.failure(SpeechErrorCodes.INTERNAL, "diarizeFile answered ${starts.size} starts, ${ends.size} ends and ${speakers.size} speakers")
        }
        val result = linkedMapOf<String, Any?>(
            SpeechResultKeys.SEGMENTS to starts.indices.map { i ->
                linkedMapOf(
                    SpeechResultKeys.START_MILLIS to SpeechValues.number(starts[i]),
                    SpeechResultKeys.END_MILLIS to SpeechValues.number(ends[i]),
                    SpeechResultKeys.SPEAKER to speakers[i],
                )
            },
            FIELD_SPEAKERS to (plain[SpeechResultKeys.SPEAKER_COUNT] ?: (speakers.maxOrNull()?.plus(1) ?: 0)),
            SpeechResultKeys.DURATION_MILLIS to plain[SpeechResultKeys.DURATION_MILLIS],
            SpeechResultKeys.MODEL_ID to plain[SpeechResultKeys.MODEL_ID],
        )
        (plain[SpeechResultKeys.NAMES] as? List<*>)?.let { names ->
            result[SpeechResultKeys.NAMES] = names.mapNotNull { item ->
                val entry = item as? Map<*, *> ?: return@mapNotNull null
                linkedMapOf(
                    SpeechResultKeys.SPEAKER to entry[SpeechResultKeys.SPEAKER],
                    SpeechResultKeys.NAME to entry[SpeechResultKeys.NAME],
                    SpeechResultKeys.SCORE to score(entry[SpeechResultKeys.SCORE]),
                )
            }
        }
        return result
    }

    /**
     * The script's `{ language, candidates: [{ language, score }], segments: [{ startMillis, endMillis, language }],
     * durationMillis, modelId }` from the [plain] completion of `detectLanguage` (roadmap D148).
     * zh-CN: 由 `detectLanguage` 的 [plain] 完成值构造脚本结果 (路线图 D148).
     */
    fun languageResult(plain: Map<String, Any?>): Map<String, Any?> = linkedMapOf(
        SpeechResultKeys.LANGUAGE to plain[SpeechResultKeys.LANGUAGE],
        SpeechResultKeys.CANDIDATES to entries(plain[SpeechResultKeys.CANDIDATES]).map { entry ->
            linkedMapOf(SpeechResultKeys.LANGUAGE to entry[SpeechResultKeys.LANGUAGE], SpeechResultKeys.SCORE to score(entry[SpeechResultKeys.SCORE]))
        },
        SpeechResultKeys.SEGMENTS to entries(plain[SpeechResultKeys.SEGMENTS]).map { entry ->
            linkedMapOf(
                SpeechResultKeys.START_MILLIS to entry[SpeechResultKeys.START_MILLIS],
                SpeechResultKeys.END_MILLIS to entry[SpeechResultKeys.END_MILLIS],
                SpeechResultKeys.LANGUAGE to entry[SpeechResultKeys.LANGUAGE],
            )
        },
        SpeechResultKeys.DURATION_MILLIS to plain[SpeechResultKeys.DURATION_MILLIS],
        SpeechResultKeys.MODEL_ID to plain[SpeechResultKeys.MODEL_ID],
    )

    /**
     * The script's `{ labels: [{ label, mid, score, startMillis, endMillis }], durationMillis, modelId }` from the [plain]
     * completion of `tagAudio`, with `timeline: [{ startMillis, endMillis, labels: [{ label, mid, score }] }]` rebuilt
     * from the parallel arrays when the plugin sent them (roadmap D149, D151).
     * zh-CN: 由 `tagAudio` 的 [plain] 完成值构造脚本结果; 插件发送了并列数组时由其还原 `timeline` (路线图 D149, D151).
     */
    fun tagResult(plain: Map<String, Any?>): Map<String, Any?> {
        val result = linkedMapOf<String, Any?>(
            SpeechResultKeys.LABELS to entries(plain[SpeechResultKeys.LABELS]).map { entry ->
                linkedMapOf(
                    SpeechResultKeys.LABEL to entry[SpeechResultKeys.LABEL],
                    SpeechResultKeys.MID to entry[SpeechResultKeys.MID],
                    SpeechResultKeys.SCORE to score(entry[SpeechResultKeys.SCORE]),
                    SpeechResultKeys.START_MILLIS to entry[SpeechResultKeys.START_MILLIS],
                    SpeechResultKeys.END_MILLIS to entry[SpeechResultKeys.END_MILLIS],
                )
            },
            SpeechResultKeys.DURATION_MILLIS to plain[SpeechResultKeys.DURATION_MILLIS],
            SpeechResultKeys.MODEL_ID to plain[SpeechResultKeys.MODEL_ID],
        )
        if (plain[SpeechResultKeys.TIMELINE_STARTS] == null) return result
        val starts = numbers(plain[SpeechResultKeys.TIMELINE_STARTS])
        val ends = numbers(plain[SpeechResultKeys.TIMELINE_ENDS])
        val positions = numbers(plain[SpeechResultKeys.TIMELINE_LABELS]).map { it.toInt() }
        val scores = numbers(plain[SpeechResultKeys.TIMELINE_SCORES])
        val names = (plain[SpeechResultKeys.LABEL_NAMES] as? List<*>).orEmpty().map { it?.toString() }
        val mids = (plain[SpeechResultKeys.LABEL_MIDS] as? List<*>).orEmpty().map { it?.toString() }
        val topK = (plain[SpeechResultKeys.TIMELINE_TOP_K] as? Number)?.toInt() ?: 0
        if (ends.size != starts.size || topK < 0 || positions.size != starts.size * topK || scores.size != positions.size ||
            mids.size != names.size || positions.any { it !in names.indices }
        ) {
            throw SpeechErrorMapper.failure(SpeechErrorCodes.INTERNAL, "tagAudio answered a timeline whose arrays do not match")
        }
        result[FIELD_TIMELINE] = starts.indices.map { i ->
            linkedMapOf(
                SpeechResultKeys.START_MILLIS to SpeechValues.number(starts[i]),
                SpeechResultKeys.END_MILLIS to SpeechValues.number(ends[i]),
                SpeechResultKeys.LABELS to (0 until topK).map { j ->
                    val p = positions[i * topK + j]
                    linkedMapOf(SpeechResultKeys.LABEL to names[p], SpeechResultKeys.MID to mids[p], SpeechResultKeys.SCORE to score(scores[i * topK + j]))
                },
            )
        }
        return result
    }

    private fun numbers(value: Any?): List<Number> = (value as? List<*>).orEmpty().map { it as? Number ?: 0 }

    private fun entries(value: Any?): List<Map<*, *>> = (value as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()

    /**
     * A Bundle answer of the contract: refuses a missing answer or an unsupported contract version, throws the carried
     * error, otherwise returns the Bundle for its result keys.
     * zh-CN: 契约的 Bundle 应答: 拒绝缺失的应答或不支持的契约版本, 抛出携带的错误, 否则返回 Bundle 以读取结果键.
     */
    fun answer(bundle: Bundle?, label: String): Bundle {
        if (bundle == null) throw SpeechErrorMapper.failure(SpeechErrorCodes.INTERNAL, "$label returned no answer")
        SpeechErrorMapper.fromBundle(bundle)?.let { throw SpeechPluginException(it) }
        val version = bundle.getInt(SpeechContract.KEY_CONTRACT_VERSION, 0)
        if (!SpeechContract.supportsContractVersion(version)) {
            throw SpeechErrorMapper.failure(SpeechErrorCodes.PLUGIN_INCOMPATIBLE, "$label answered with contract version $version")
        }
        return bundle
    }

    /** One warning or error Bundle as the script sees it: `{ code, message }`. zh-CN: 脚本看到的单个警告或错误 Bundle: `{ code, message }`. */
    fun problem(bundle: Bundle?): Map<String, Any?> {
        val error = SpeechErrorMapper.fromBundle(bundle) ?: SpeechErrorMapper.normalize(SpeechErrorCodes.INTERNAL, null)
        return linkedMapOf(FIELD_CODE to error.code, FIELD_MESSAGE to error.message)
    }

    /**
     * A result or event Bundle as plain JVM values; the contract keys `contractVersion`, `errorCode` and `errorMessage`
     * are left out, `warnings` become `{ code, message }` objects, and integral numbers become script-friendly numbers
     * ([SpeechValues.number]).
     * zh-CN: 把结果或事件 Bundle 转为普通 JVM 值; 契约键 `contractVersion`, `errorCode` 与 `errorMessage` 被省略, `warnings` 成为
     * `{ code, message }` 对象, 整数转为适合脚本的数字 ([SpeechValues.number]).
     */
    fun plain(bundle: Bundle?): Map<String, Any?> {
        if (bundle == null) return emptyMap()
        val result = LinkedHashMap<String, Any?>()
        bundle.keySet().sorted().forEach { key ->
            if (key in TRANSPORT_KEYS) return@forEach
            @Suppress("DEPRECATION")
            val value = bundle.get(key)
            result[key] = if (key == SpeechResultKeys.WARNINGS) {
                (value as? List<*>).orEmpty().map { problem(it as? Bundle) }
            } else {
                plainValue(value)
            }
        }
        return withWords(result) { Log.w(TAG, it) }
    }

    /**
     * [plain] with the word timestamps of a segment or final result (3-Macaw Speech roadmap D256, D262): the three arrays
     * [SpeechResultKeys.WORD_OFFSETS], [SpeechResultKeys.WORD_STARTS] and [SpeechResultKeys.WORD_ENDS] become
     * [FIELD_WORDS] (`[{ text, startMillis, endMillis }]`) and are dropped. Arrays that do not fit the result's `text`
     * (lengths differ, the first offset is not 0, the offsets do not increase strictly, leave the text or split a
     * surrogate pair, a start after its end or before the start before it) give no [FIELD_WORDS] and a line to
     * [onInvalid], never an error. A map without the arrays comes back unchanged.
     * zh-CN: 为段或最终结果的 [plain] 值加上字词时间戳 (3-Macaw Speech 路线图 D256, D262): 三个数组 [SpeechResultKeys.WORD_OFFSETS],
     * [SpeechResultKeys.WORD_STARTS] 与 [SpeechResultKeys.WORD_ENDS] 转为 [FIELD_WORDS] (`[{ text, startMillis, endMillis }]`) 并删除.
     * 与结果的 `text` 不符的数组 (长度不同, 首个偏移不为 0, 偏移不严格递增, 超出文本或拆开代理对, 开始晚于结束或早于前一个开始) 不产生 [FIELD_WORDS],
     * 只向 [onInvalid] 报一行, 从不报错. 不带这些数组的 map 原样返回.
     */
    fun withWords(plain: Map<String, Any?>, onInvalid: (String) -> Unit = {}): Map<String, Any?> {
        if (WORD_KEYS.none(plain::containsKey)) return plain
        val result = LinkedHashMap(plain)
        val offsets = result.remove(SpeechResultKeys.WORD_OFFSETS)
        val starts = result.remove(SpeechResultKeys.WORD_STARTS)
        val ends = result.remove(SpeechResultKeys.WORD_ENDS)
        val text = result[SpeechResultKeys.TEXT] as? String
        val words = words(text, longs(offsets), longs(starts), longs(ends))
        if (words == null) {
            onInvalid("word timestamps that do not fit the text dropped (${text?.length} chars, offsets ${brief(offsets)}, starts ${brief(starts)}, ends ${brief(ends)})")
        } else {
            result[FIELD_WORDS] = words
        }
        return result
    }

    private fun words(text: String?, offsets: List<Long>?, starts: List<Long>?, ends: List<Long>?): List<Map<String, Any?>>? {
        if (text == null || offsets == null || starts == null || ends == null) return null
        val n = offsets.size
        if (n == 0 || starts.size != n || ends.size != n || offsets[0] != 0L) return null
        for (i in 0 until n) {
            val offset = offsets[i]
            if (offset >= text.length || (i > 0 && offset <= offsets[i - 1])) return null
            if (Character.isLowSurrogate(text[offset.toInt()])) return null
            if (starts[i] > ends[i] || (i > 0 && starts[i] < starts[i - 1])) return null
        }
        return (0 until n).map { i ->
            val to = if (i + 1 < n) offsets[i + 1].toInt() else text.length
            linkedMapOf(
                SpeechResultKeys.TEXT to text.substring(offsets[i].toInt(), to),
                SpeechResultKeys.START_MILLIS to SpeechValues.number(starts[i]),
                SpeechResultKeys.END_MILLIS to SpeechValues.number(ends[i]),
            )
        }
    }

    private fun longs(value: Any?): List<Long>? = (value as? List<*>)?.map { (it as? Number)?.toLong() ?: return null }

    private fun brief(value: Any?): String = (value as? List<*>)?.let { "${it.size} values" } ?: "missing"

    /**
     * [plain] with one more `{ code, message }` [warning] at the end of its `warnings` (3-Macaw Speech roadmap D264).
     * zh-CN: 在 [plain] 的 `warnings` 末尾再加一个 `{ code, message }` [warning] (3-Macaw Speech 路线图 D264).
     */
    fun withWarning(plain: Map<String, Any?>, warning: Map<String, Any?>): Map<String, Any?> = LinkedHashMap(plain).apply {
        put(SpeechResultKeys.WARNINGS, (plain[SpeechResultKeys.WARNINGS] as? List<*>).orEmpty() + warning)
    }

    /**
     * The script's `SpeechSynthesisResult` from the [plain] completion of `synthesizeToFile`: the published [path], the
     * plugin's `sampleRate`, `durationMillis`, `modelId`, `speakerId` and `warnings` (an empty list when it sent none,
     * like recognition results), and the [size] the host published.
     * zh-CN: 由 `synthesizeToFile` 的 [plain] 完成值构造脚本的 `SpeechSynthesisResult`: 发布后的 [path], 插件给出的 `sampleRate`,
     * `durationMillis`, `modelId`, `speakerId` 与 `warnings` (未给出时为空列表, 与识别结果一致), 以及宿主发布的 [size].
     */
    fun synthesisResult(path: String, plain: Map<String, Any?>, size: Long): Map<String, Any?> = linkedMapOf(
        SpeechPluginHost.FIELD_PATH to path,
        SpeechResultKeys.SAMPLE_RATE to plain[SpeechResultKeys.SAMPLE_RATE],
        SpeechResultKeys.DURATION_MILLIS to plain[SpeechResultKeys.DURATION_MILLIS],
        SpeechResultKeys.MODEL_ID to plain[SpeechResultKeys.MODEL_ID],
        SpeechResultKeys.SPEAKER_ID to plain[SpeechResultKeys.SPEAKER_ID],
        SpeechResultKeys.SIZE_BYTES to SpeechValues.number(size),
        SpeechResultKeys.WARNINGS to (plain[SpeechResultKeys.WARNINGS] as? List<*> ?: emptyList<Any?>()),
    )

    /** One model Bundle as the script's `SpeechModelInfo`. zh-CN: 单个模型 Bundle 转为脚本的 `SpeechModelInfo`. */
    fun model(bundle: Bundle?): Map<String, Any?> = plain(bundle)

    /** The models of a `listModels` answer. zh-CN: `listModels` 应答中的模型. */
    fun models(answer: Bundle): List<Map<String, Any?>> {
        @Suppress("DEPRECATION")
        val list = answer.getParcelableArrayList<Bundle>(SpeechResultKeys.MODELS).orEmpty()
        return list.map(::model)
    }

    /** Whether a plain model value is the default of its kind. zh-CN: 普通模型值是否为其种类的默认模型. */
    fun isDefault(model: Map<String, Any?>): Boolean = model[SpeechModelKeys.IS_DEFAULT] == true

    private fun plainValue(value: Any?): Any? = when (value) {
        null -> null
        is Bundle -> plain(value)
        is String, is Boolean -> value
        is Number -> SpeechValues.number(value)
        is CharSequence -> value.toString()
        is Array<*> -> value.map(::plainValue)
        is IntArray -> value.map { it }
        is LongArray -> value.map { SpeechValues.number(it) }
        is FloatArray -> value.map { it.toDouble() }
        is DoubleArray -> value.toList()
        is BooleanArray -> value.toList()
        is List<*> -> value.map(::plainValue)
        else -> value.toString()
    }

    const val FIELD_CODE = "code"
    const val FIELD_MESSAGE = "message"

    /** `speakers` (a count) and `timeline` of the analysis results, rebuilt by the host (roadmap D147, D149). zh-CN: 分析结果中由宿主还原的 `speakers` (人数) 与 `timeline`. */
    const val FIELD_SPEAKERS = "speakers"
    const val FIELD_TIMELINE = "timeline"

    /** `words` of the segments and final results, rebuilt by the host ([withWords], 3-Macaw Speech roadmap D256). zh-CN: 段与最终结果中由宿主还原的 `words`. */
    const val FIELD_WORDS = "words"

    private const val TAG = "SpeechBundles"

    private val TRANSPORT_KEYS = setOf(SpeechContract.KEY_CONTRACT_VERSION, SpeechContract.KEY_ERROR_CODE, SpeechContract.KEY_ERROR_MESSAGE)

    private val WORD_KEYS = listOf(SpeechResultKeys.WORD_OFFSETS, SpeechResultKeys.WORD_STARTS, SpeechResultKeys.WORD_ENDS)
}

/**
 * Number conversion shared by the Bundle decoding and the script values: integral values that fit a script integer stay
 * `Int`, larger ones become `Double`, floats become `Double`, so `typeof` and `===` behave like for any script number.
 * Pure Kotlin.
 * zh-CN: Bundle 解码与脚本值共用的数字转换: 能放进脚本整数的整值保持 `Int`, 更大的转为 `Double`, 浮点转为 `Double`, 因此 `typeof` 与
 * `===` 的行为与普通脚本数字一致. 纯 Kotlin.
 */
object SpeechValues {

    fun number(value: Number): Number = when (value) {
        is Int, is Short, is Byte -> value.toInt()
        is Long -> if (value in Int.MIN_VALUE..Int.MAX_VALUE) value.toInt() else value.toDouble()
        else -> value.toDouble()
    }
}
