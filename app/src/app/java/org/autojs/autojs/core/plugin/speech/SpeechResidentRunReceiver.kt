package org.autojs.autojs.core.plugin.speech

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserManager
import android.util.Log
import org.autojs.autojs.external.ScriptIntents
import org.autojs.autojs.model.script.Scripts
import java.io.File

/**
 * Receives the `org.autojs.autojs6.action.SPEECH_RESIDENT_RUN` ordered broadcast of 3-Macaw Speech (its roadmap
 * P11.3.2, D187, D220): a resident wake word whose action is "Run script" was heard, and AutoJs6 runs that script now,
 * also from the background and on the lock screen. The manifest entry is exported behind the host's signature permission
 * `org.autojs.permission.PLUGIN`, like the alarm plugin's trigger receiver, so only a package signed like the host can
 * start a script this way; explicit broadcasts reach a manifest receiver from the background on every Android version,
 * which a started service would not (Android 8+). The started script reads `execArgv.keyword`, `execArgv.matchedText`,
 * `execArgv.arguments`, `execArgv.timeMillis` and `execArgv.source` (`resident-wake`), and the broadcast as its `intent`
 * argument. The result extras answer the plugin: `launched`, or `skipped` (`version`, `invalid`, `locked`, `missing`,
 * `failed`). The log never carries the keyword or the recognized text.
 *
 * zh-CN: 接收 3-Macaw Speech 的 `org.autojs.autojs6.action.SPEECH_RESIDENT_RUN` 有序广播 (其路线图 P11.3.2, D187, D220): 听到了动作为 "运行脚本"
 * 的常驻唤醒词, AutoJs6 立即运行该脚本, 在后台与锁屏下同样如此. 清单项与闹钟插件的触发接收器一样以宿主的签名权限 `org.autojs.permission.PLUGIN`
 * 导出, 只有与宿主同签名的包才能这样启动脚本; 显式广播在各 Android 版本上都能从后台到达清单接收器, 而启动服务在 Android 8+ 做不到. 被启动的脚本读取
 * `execArgv.keyword`, `execArgv.matchedText`, `execArgv.arguments`, `execArgv.timeMillis` 与 `execArgv.source` (`resident-wake`), 广播本身为其
 * `intent` 参数. 结果 extras 应答插件: `launched`, 或 `skipped` (`version`, `invalid`, `locked`, `missing`, `failed`). 日志从不包含唤醒词或识别文字.
 */
class SpeechResidentRunReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != SpeechResidentRun.ACTION) return
        val ordered = isOrderedBroadcast
        val request = SpeechResidentRun.request(
            version = intent.getIntExtra(SpeechResidentRun.EXTRA_CONTRACT_VERSION, 0),
            path = intent.getStringExtra(SpeechResidentRun.EXTRA_PATH),
            keyword = intent.getStringExtra(SpeechResidentRun.EXTRA_KEYWORD),
            matchedText = intent.getStringExtra(SpeechResidentRun.EXTRA_MATCHED_TEXT),
            arguments = intent.getStringExtra(SpeechResidentRun.EXTRA_ARGUMENTS),
            timeMillis = intent.getLongExtra(SpeechResidentRun.EXTRA_TIME_MILLIS, 0L),
        )
        val refused = when {
            request.skipped != null -> request.skipped
            !isUserUnlocked(context) -> SpeechResidentRun.SKIPPED_LOCKED
            !File(request.path!!).isFile -> SpeechResidentRun.SKIPPED_MISSING
            else -> null
        }
        if (refused != null) {
            Log.w(LOG_TAG, "resident wake script not started: $refused")
            if (ordered) setResult(Activity.RESULT_OK, null, SpeechResidentRun.result(null, refused))
            return
        }
        val appContext = context.applicationContext
        val argument = Intent(intent)
        val pending = if (ordered) goAsync() else null
        mainHandler.post {
            val launched = launch(appContext, argument, request)
            Log.d(LOG_TAG, "resident wake script ${if (launched) "started" else "failed"}")
            pending?.setResult(Activity.RESULT_OK, null, SpeechResidentRun.result(launched, if (launched) null else SpeechResidentRun.SKIPPED_FAILED))
            pending?.finish()
        }
    }

    companion object {

        private const val LOG_TAG = "SpeechResidentRun"

        private val mainHandler = Handler(Looper.getMainLooper())

        private fun isUserUnlocked(context: Context): Boolean =
            context.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true

        /**
         * Starts the script of [request] the way the alarm trigger does, with its values as execution arguments.
         * zh-CN: 像闹钟触发那样启动 [request] 的脚本, 其各值作为执行参数.
         */
        private fun launch(context: Context, argument: Intent, request: SpeechResidentRun.Request): Boolean = try {
            val launchIntent = Intent().putExtra(ScriptIntents.EXTRA_KEY_PATH, request.path)
            val prepared = ScriptIntents.prepareLaunch(context, launchIntent, argument)
            if (prepared == null) {
                false
            } else {
                request.arguments().forEach { (name, value) -> prepared.config.setArgument(name, value) }
                Scripts.executeLaunch(context, prepared.launch, prepared.config)
                true
            }
        } catch (e: Exception) {
            Log.w(LOG_TAG, "resident wake script failed: ${e.javaClass.simpleName}")
            false
        }
    }
}

/**
 * The request of [SpeechResidentRunReceiver] (3-Macaw Speech roadmap D220), shared with the plugin as plain strings:
 * the action, the extras and the result keys. Pure Kotlin except [result].
 * zh-CN: [SpeechResidentRunReceiver] 的请求 (3-Macaw Speech 路线图 D220), 以普通字符串与插件共用: action, extras 与结果键. 除 [result] 外为纯 Kotlin.
 */
object SpeechResidentRun {

    const val ACTION = "org.autojs.autojs6.action.SPEECH_RESIDENT_RUN"
    const val VERSION = 1

    const val EXTRA_CONTRACT_VERSION = "contractVersion"
    const val EXTRA_PATH = "path"
    const val EXTRA_KEYWORD = "keyword"
    const val EXTRA_MATCHED_TEXT = "matchedText"
    const val EXTRA_ARGUMENTS = "arguments"
    const val EXTRA_TIME_MILLIS = "timeMillis"

    const val RESULT_LAUNCHED = "launched"
    const val RESULT_SKIPPED = "skipped"

    const val SKIPPED_VERSION = "version"
    const val SKIPPED_INVALID = "invalid"
    const val SKIPPED_LOCKED = "locked"
    const val SKIPPED_MISSING = "missing"
    const val SKIPPED_FAILED = "failed"

    /** `execArgv.source` of the started script. zh-CN: 被启动脚本的 `execArgv.source`. */
    const val SOURCE = "resident-wake"

    const val ARGUMENT_KEYWORD = "keyword"
    const val ARGUMENT_MATCHED_TEXT = "matchedText"
    const val ARGUMENT_ARGUMENTS = "arguments"
    const val ARGUMENT_TIME_MILLIS = "timeMillis"
    const val ARGUMENT_SOURCE = "source"

    /** The plugin's limits (its `ResidentRules`). zh-CN: 插件的上限 (其 `ResidentRules`). */
    const val MAX_PATH_CHARS = 1024
    const val MAX_KEYWORD_CHARS = 64
    const val MAX_ARGUMENTS_CHARS = 1024

    data class Request(
        val path: String?,
        val keyword: String?,
        val matchedText: String?,
        val arguments: String?,
        val timeMillis: Long,
        val skipped: String? = null,
    ) {
        /** The execution arguments, by `execArgv` name. zh-CN: 执行参数, 按 `execArgv` 名称. */
        fun arguments(): Map<String, Any> = linkedMapOf<String, Any>().apply {
            keyword?.let { put(ARGUMENT_KEYWORD, it) }
            matchedText?.let { put(ARGUMENT_MATCHED_TEXT, it) }
            arguments?.let { put(ARGUMENT_ARGUMENTS, it) }
            put(ARGUMENT_TIME_MILLIS, timeMillis.toDouble())
            put(ARGUMENT_SOURCE, SOURCE)
        }
    }

    /**
     * Checks the extras: version [VERSION], an absolute path in one line, a keyword; anything else is refused before a
     * file is looked at.
     * zh-CN: 检查 extras: 版本 [VERSION], 单行的绝对路径, 唤醒词; 其他情况在查看文件之前即拒绝.
     */
    fun request(version: Int, path: String?, keyword: String?, matchedText: String?, arguments: String?, timeMillis: Long): Request {
        val base = Request(path, keyword, matchedText, arguments, timeMillis)
        if (version != VERSION) return base.copy(skipped = SKIPPED_VERSION)
        val validPath = path != null && path.startsWith("/") && path.length <= MAX_PATH_CHARS && path.none { Character.isISOControl(it) }
        val validKeyword = !keyword.isNullOrBlank() && keyword.length <= MAX_KEYWORD_CHARS
        val validText = matchedText == null || matchedText.length <= MAX_KEYWORD_CHARS
        val validArguments = arguments == null || arguments.length <= MAX_ARGUMENTS_CHARS
        return if (validPath && validKeyword && validText && validArguments) base else base.copy(skipped = SKIPPED_INVALID)
    }

    /** The ordered broadcast's result extras. zh-CN: 有序广播的结果 extras. */
    fun result(launched: Boolean?, skipped: String?): Bundle = Bundle().apply {
        putBoolean(RESULT_LAUNCHED, launched == true)
        skipped?.let { putString(RESULT_SKIPPED, it) }
    }
}
