package org.autojs.autojs.core.plugin.speech

import org.autojs.plugin.speech.api.SpeechContract
import org.autojs.plugin.speech.api.SpeechErrorCodes
import org.autojs.plugin.speech.api.SpeechLimits

/**
 * One keyword of a wake session (roadmap D18): the text as the script wrote it, with an optional score boost and
 * trigger threshold.
 * zh-CN: 唤醒会话的一个关键词 (路线图 D18): 脚本所写的原文, 可选的分数增益与触发阈值.
 */
data class SpeechKeyword(val keyword: String, val boost: Double? = null, val threshold: Double? = null)

/**
 * Options of a dictation session (`speech.listen`, the `thenListen` rounds of `speech.wake`), already validated by the
 * script layer (roadmap appendix B.2).
 * zh-CN: 听写会话的选项 (`speech.listen`, `speech.wake` 的 `thenListen` 轮次), 已由脚本层校验 (路线图附录 B.2).
 */
data class SpeechListenRequest(
    val model: String? = null,
    val language: String? = null,
    val source: String = SpeechContract.SOURCE_MIC,
    val sampleRate: Int = SpeechLimits.EXTERNAL_SAMPLE_RATE,
    val vad: Boolean = true,
    val silenceEndMillis: Long = SpeechLimits.DEFAULT_SILENCE_END_MILLIS,
    val maxDurationMillis: Long = SpeechLimits.DEFAULT_MAX_DURATION_MILLIS,
    val timeoutMillis: Long = SpeechLimits.DEFAULT_TIMEOUT_MILLIS,
    val hotwords: List<String> = emptyList(),
    val punctuation: Boolean = true,
    /**
     * `keepLoaded` (contract version 3, roadmap D184, D185): minutes the session's engines stay loaded after it ends,
     * [SpeechLimits.KEEP_LOADED_UNTIL_RELEASED] until the script releases them or exits, null for none. Only the top
     * session carries it, never a `thenListen` round.
     * zh-CN: `keepLoaded` (契约版本 3, 路线图 D184, D185): 会话结束后其引擎保持加载的分钟数, [SpeechLimits.KEEP_LOADED_UNTIL_RELEASED] 表示直到脚本
     * 归还或退出, null 表示不保留. 只有顶层会话携带, `thenListen` 轮次从不携带.
     */
    val keepLoaded: Int? = null,
    /**
     * `timestamps` (3-Macaw Speech roadmap D256, D263): word timestamps on every final result; sent to the plugin only
     * when it offers [SpeechContract.FEATURE_TIMESTAMPS] ([SpeechPeer.sendsTimestamps]).
     * zh-CN: `timestamps` (3-Macaw Speech 路线图 D256, D263): 每个最终结果带字词时间戳; 只在插件提供 [SpeechContract.FEATURE_TIMESTAMPS] 时才发给插件
     * ([SpeechPeer.sendsTimestamps]).
     */
    val timestamps: Boolean = false,
) {
    val isExternal: Boolean
        get() = source == SpeechContract.SOURCE_EXTERNAL
}

/** Options of a wake session (`speech.wake`). zh-CN: 唤醒会话 (`speech.wake`) 的选项. */
data class SpeechWakeRequest(
    val keywords: List<SpeechKeyword>,
    val model: String? = null,
    val minIntervalMillis: Long = SpeechLimits.DEFAULT_MIN_INTERVAL_MILLIS,
    val thenListen: SpeechListenRequest? = null,
    /** `keepLoaded` as in [SpeechListenRequest.keepLoaded] (contract version 3). zh-CN: 同 [SpeechListenRequest.keepLoaded] (契约版本 3). */
    val keepLoaded: Int? = null,
    /** `background: true` (contract version 3, roadmap D190): the wake session yields the microphone and resumes. zh-CN: 唤醒会话让出麦克风并在之后恢复. */
    val background: Boolean = false,
    /**
     * `autoYield` (contract version 3, 3-Macaw Speech roadmap D278, D279): whether the session yields the microphone
     * while another app records; null leaves it to the plugin (a background session follows the plugin's switch, a
     * foreground one does not yield). Sent only when the plugin offers [SpeechContract.FEATURE_AUTO_YIELD].
     * zh-CN: `autoYield` (契约版本 3, 3-Macaw Speech 路线图 D278, D279): 别的应用录音时会话是否让出麦克风; 为 null 时由插件决定 (后台会话跟随插件
     * 的开关, 前台会话不让出). 只在插件提供 [SpeechContract.FEATURE_AUTO_YIELD] 时发送.
     */
    val autoYield: Boolean? = null,
)

/**
 * `speech.prepare(options)` (contract version 3, roadmap D184, D185): loads the engines of [model] (the default model of
 * [kind] when null, `asr` or `kws`) ahead of the first session.
 * zh-CN: `speech.prepare(options)` (契约版本 3, 路线图 D184, D185): 在首个会话之前加载 [model] 的引擎 (为 null 时用 [kind] 的默认模型, `asr` 或
 * `kws`).
 */
data class SpeechPrepareRequest(
    val model: String? = null,
    val language: String? = null,
    val kind: String = SpeechContract.KIND_ASR,
)

/**
 * One resident wake word of `speech.resident.set` (contract version 3, roadmap D186, D188): its [keyword], its
 * [action] (one of [SpeechContract.RESIDENT_ACTIONS]), with the script [script] and its [arguments] for
 * [SpeechContract.RESIDENT_ACTION_SCRIPT].
 * zh-CN: `speech.resident.set` 的一个常驻唤醒词 (契约版本 3, 路线图 D186, D188): [keyword], [action] ([SpeechContract.RESIDENT_ACTIONS] 之一),
 * 动作为 [SpeechContract.RESIDENT_ACTION_SCRIPT] 时另有脚本 [script] 与参数 [arguments].
 */
data class SpeechResidentRule(
    val keyword: String,
    val action: String = SpeechContract.RESIDENT_ACTION_OPEN,
    val script: String? = null,
    val arguments: String? = null,
)

/**
 * `speech.resident.set(config)`: the [rules] that replace every rule (null keeps them), and [autoYield], the switch
 * "yield the microphone while another app records" (contract version 3, 3-Macaw Speech roadmap D279; null keeps it).
 * At least one of the two is given.
 * zh-CN: `speech.resident.set(config)`: 替换全部规则的 [rules] (为 null 时保留原规则), 与 [autoYield], 即 "别的应用录音时让出麦克风" 开关
 * (契约版本 3, 3-Macaw Speech 路线图 D279; 为 null 时保留). 两者至少给出一个.
 */
data class SpeechResidentSet(
    val rules: List<SpeechResidentRule>? = null,
    val autoYield: Boolean? = null,
)

/** Options of a file or PCM recognition (`speech.recognize`). zh-CN: 文件或 PCM 识别 (`speech.recognize`) 的选项. */
data class SpeechRecognizeRequest(
    val model: String? = null,
    val language: String? = null,
    val hotwords: List<String> = emptyList(),
    val punctuation: Boolean = true,
    val vad: Boolean = true,
    /** `timestamps` as in [SpeechListenRequest.timestamps]. zh-CN: 同 [SpeechListenRequest.timestamps]. */
    val timestamps: Boolean = false,
)

/** Options of `speech.detectVoice`. zh-CN: `speech.detectVoice` 的选项. */
data class SpeechVadRequest(
    val model: String? = null,
    val threshold: Double? = null,
    val minSpeechMillis: Long? = null,
    val minSilenceMillis: Long? = null,
)

/** Options of `speech.synthesize` (the text travels in the request, the output as a staged descriptor). zh-CN: `speech.synthesize` 的选项 (文本随请求传输, 输出为暂存描述符). */
data class SpeechSynthesisRequest(
    val text: String,
    val model: String? = null,
    val speaker: String? = null,
    val speed: Double? = null,
    val format: String = SpeechContract.FORMAT_WAV,
)

/** Filter of `speech.models.list`. zh-CN: `speech.models.list` 的过滤条件. */
data class SpeechModelQuery(
    val kind: String? = null,
    val language: String? = null,
    val installed: Boolean? = null,
)

/** `speech.models.install(id, options)`. zh-CN: `speech.models.install(id, options)`. */
data class SpeechInstallRequest(val id: String, val acceptLicense: Boolean = false)

/**
 * `speech.models.importFile(path, options)`: [id], [kind], [modelType], [name] and [languages] describe a model that is
 * not in the catalog.
 * zh-CN: `speech.models.importFile(path, options)`: [id], [kind], [modelType], [name] 与 [languages] 描述不在目录中的模型.
 */
data class SpeechImportRequest(
    val id: String? = null,
    val kind: String? = null,
    val modelType: String? = null,
    val name: String? = null,
    val languages: List<String> = emptyList(),
    val acceptLicense: Boolean = false,
)

/**
 * `speech.speaker.enroll(name, files, options)` (contract version 2, roadmap D125, D133, D134): [name] already trimmed and
 * checked, [replace] drops the speaker's earlier samples, [model] picks the embedding model (the default speaker model
 * when null).
 * zh-CN: `speech.speaker.enroll(name, files, options)` (契约版本 2, 路线图 D125, D133, D134): [name] 已去空白并校验, [replace] 丢弃该说话人
 * 之前的样本, [model] 选择嵌入模型 (为 null 时用默认说话人模型).
 */
data class SpeechEnrollRequest(val name: String, val replace: Boolean = false, val model: String? = null)

/** `speech.speaker.verify(name, file, options)`; a null [threshold] takes the plugin's value. zh-CN: [threshold] 为 null 时取插件的默认值. */
data class SpeechVerifyRequest(val name: String, val threshold: Double? = null)

/** `speech.speaker.identify(file, options)`. zh-CN: `speech.speaker.identify(file, options)`. */
data class SpeechIdentifyRequest(val threshold: Double? = null, val topK: Int = SpeechLimits.DEFAULT_IDENTIFY_CANDIDATES)

/**
 * `speech.diarize(file, options)` (contract version 2, roadmap D147): [model] the segmentation model, [speakerModel] the
 * embedding model, [speakers] the known speaker count (0 lets the plugin count them), [threshold] the clustering
 * threshold (null: the plugin's value), [identify] names the speakers after the enrolled voiceprints.
 * zh-CN: `speech.diarize(file, options)` (契约版本 2, 路线图 D147): [model] 为分割模型, [speakerModel] 为嵌入模型, [speakers] 为已知人数
 * (0 由插件计数), [threshold] 为聚类阈值 (null 取插件的值), [identify] 按已注册声纹为说话人取名.
 */
data class SpeechDiarizeRequest(
    val model: String? = null,
    val speakerModel: String? = null,
    val speakers: Int = 0,
    val threshold: Double? = null,
    val identify: Boolean = false,
)

/** `speech.detectLanguage(file, options)` (roadmap D148): a vote over the first [windows] speech windows. zh-CN: 对前 [windows] 个语音窗投票. */
data class SpeechLanguageRequest(val model: String? = null, val windows: Int = SpeechLimits.DEFAULT_LANGUAGE_WINDOWS)

/** `speech.tag(file, options)` (roadmap D149): the [topK] strongest labels, with [timeline] those of every window too. zh-CN: 最强的 [topK] 个标签, 带 [timeline] 时另给每个窗的标签. */
data class SpeechTagRequest(val model: String? = null, val topK: Int = SpeechLimits.DEFAULT_TAG_TOP_K, val timeline: Boolean = false)

/**
 * The capabilities the plugin advertises, as `speech.capabilities()` answers them (roadmap appendix B.1).
 * zh-CN: 插件声明的能力, 即 `speech.capabilities()` 的应答 (路线图附录 B.1).
 */
data class SpeechCapabilities(
    val contractVersion: Int,
    val features: List<String>,
    val catalogVersion: Int,
    val engineName: String?,
    val engineVersion: String?,
    val ttsEnginePackage: String?,
    val microphoneGranted: Boolean?,
    val packageName: String,
    val pluginVersionName: String?,
    val pluginVersionCode: Long,
)

/**
 * The contract version and features the host agreed with one plugin: [contractVersion] is [SpeechContract.negotiate] of
 * the plugin's `speechContractVersion` and `speechMaxContractVersion` (roadmap D136), [features] its `speechFeatures`
 * array. A feature counts only when the agreed version has it ([SpeechContract.offers]: version 2 features from version 2,
 * version 3 features from version 3), so the host never calls a method the plugin's contract does not have.
 * zh-CN: 宿主与一个插件商定的契约版本与功能: [contractVersion] 为插件 `speechContractVersion` 与 `speechMaxContractVersion` 的
 * [SpeechContract.negotiate] 结果 (路线图 D136), [features] 为其 `speechFeatures` 数组. 功能只在商定版本含有它时才算数
 * ([SpeechContract.offers]: 版本 2 的功能从版本 2 起, 版本 3 的功能从版本 3 起), 因此宿主从不调用插件契约中没有的方法.
 */
data class SpeechPeer(val contractVersion: Int, val features: Set<String>) {

    fun supports(feature: String): Boolean = feature in features && SpeechContract.offers(feature, contractVersion)

    /**
     * The features of [request] the plugin must offer beyond streaming dictation: [SpeechContract.FEATURE_PREPARE] for
     * `keepLoaded`, [SpeechContract.FEATURE_BACKGROUND_WAKE] for `background` (roadmap D193),
     * [SpeechContract.FEATURE_AUTO_YIELD] for `autoYield: true` (3-Macaw Speech roadmap D279).
     * zh-CN: [request] 在流式听写之外要求插件提供的功能: `keepLoaded` 需 [SpeechContract.FEATURE_PREPARE], `background` 需
     * [SpeechContract.FEATURE_BACKGROUND_WAKE] (路线图 D193), `autoYield: true` 需 [SpeechContract.FEATURE_AUTO_YIELD] (3-Macaw Speech 路线图 D279).
     */
    fun missingFeatures(keepLoaded: Int?, background: Boolean = false, autoYield: Boolean? = null): List<String> = listOfNotNull(
        SpeechContract.FEATURE_PREPARE.takeIf { keepLoaded != null && !supports(it) },
        SpeechContract.FEATURE_BACKGROUND_WAKE.takeIf { background && !supports(it) },
        // `autoYield: false` asks for what a plugin without the feature does anyway (3-Macaw Speech roadmap D279).
        // zh-CN: `autoYield: false` 要求的正是不提供该功能的插件本来的表现 (3-Macaw Speech 路线图 D279).
        SpeechContract.FEATURE_AUTO_YIELD.takeIf { autoYield == true && !supports(it) },
    )

    /**
     * The `autoYield` the host sends (3-Macaw Speech roadmap D279): the script's value when the plugin offers
     * [SpeechContract.FEATURE_AUTO_YIELD], null otherwise (`true` was refused before by [missingFeatures]).
     * zh-CN: 宿主发送的 `autoYield` (3-Macaw Speech 路线图 D279): 插件提供 [SpeechContract.FEATURE_AUTO_YIELD] 时为脚本的值, 否则为 null (`true` 已
     * 先由 [missingFeatures] 拒绝).
     */
    fun sentAutoYield(requested: Boolean?): Boolean? = requested?.takeIf { supports(SpeechContract.FEATURE_AUTO_YIELD) }

    /**
     * Whether the host sends `timestamps` to the plugin (3-Macaw Speech roadmap D263): only when the script asked for
     * them and the plugin offers [SpeechContract.FEATURE_TIMESTAMPS]; the call version of the request stays as it is.
     * zh-CN: 宿主是否向插件发送 `timestamps` (3-Macaw Speech 路线图 D263): 只在脚本要求且插件提供 [SpeechContract.FEATURE_TIMESTAMPS] 时发送;
     * 请求的调用版本不变.
     */
    fun sendsTimestamps(requested: Boolean): Boolean = requested && supports(SpeechContract.FEATURE_TIMESTAMPS)

    /**
     * The `{ code, message }` warning the host adds when the script asked for `timestamps` and the plugin does not offer
     * them (3-Macaw Speech roadmap D264): the call runs without word timestamps instead of failing. Null otherwise.
     * zh-CN: 脚本要求 `timestamps` 而插件不提供时宿主添加的 `{ code, message }` 警告 (3-Macaw Speech 路线图 D264): 调用照常进行, 只是没有字词
     * 时间戳, 而不是失败. 其他情况为 null.
     */
    fun timestampsWarning(requested: Boolean): Map<String, Any?>? {
        val feature = SpeechContract.FEATURE_TIMESTAMPS
        if (!requested || supports(feature)) return null
        val reason = if (contractVersion < SpeechContract.featureVersion(feature)) {
            "it speaks speech contract version $contractVersion"
        } else {
            "it does not declare \"$feature\""
        }
        return linkedMapOf(
            SpeechBundles.FIELD_CODE to SpeechErrorCodes.FEATURE_UNAVAILABLE,
            SpeechBundles.FIELD_MESSAGE to "timestamps: the installed speech plugin gives no word timestamps ($reason); they need $TIMESTAMPS_PLUGIN or later",
        )
    }

    /**
     * The `FEATURE_UNAVAILABLE` failure of [api] when the plugin does not offer [feature] (roadmap D193): the agreed
     * contract version is older than the feature, or the plugin does not declare it.
     * zh-CN: 插件不提供 [feature] 时 [api] 的 `FEATURE_UNAVAILABLE` 失败 (路线图 D193): 商定的契约版本早于该功能, 或插件未声明它.
     */
    fun unavailable(feature: String, api: String): SpeechPluginException {
        val needed = SpeechContract.featureVersion(feature)
        val reason = if (contractVersion < needed) {
            "it speaks speech contract version $contractVersion, \"$feature\" needs version $needed"
        } else {
            "it does not declare \"$feature\""
        }
        val plugin = FIRST_PLUGINS[feature]?.let { "; it needs $it or later" }.orEmpty()
        return SpeechErrorMapper.failure(SpeechErrorCodes.FEATURE_UNAVAILABLE, "$api is not available with the installed speech plugin: $reason$plugin")
    }

    companion object {
        val LEGACY = SpeechPeer(SpeechContract.MIN_CONTRACT_VERSION, emptySet())

        /** The first plugin with [SpeechContract.FEATURE_TIMESTAMPS], named by [timestampsWarning]. zh-CN: 首个提供该功能的插件版本. */
        const val TIMESTAMPS_PLUGIN = "3-Macaw Speech 1.7.0"

        /**
         * The first plugin with [SpeechContract.FEATURE_PAUSE] and [SpeechContract.FEATURE_AUTO_YIELD] (3-Macaw Speech
         * roadmap D281), named by [unavailable].
         * zh-CN: 首个提供 [SpeechContract.FEATURE_PAUSE] 与 [SpeechContract.FEATURE_AUTO_YIELD] 的插件版本 (3-Macaw Speech 路线图 D281), 由 [unavailable] 写明.
         */
        const val MICROPHONE_PLUGIN = "3-Macaw Speech 1.7.0"

        private val FIRST_PLUGINS = mapOf(
            SpeechContract.FEATURE_PAUSE to MICROPHONE_PLUGIN,
            SpeechContract.FEATURE_AUTO_YIELD to MICROPHONE_PLUGIN,
        )
    }
}
