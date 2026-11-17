package org.autojs.autojs.app.tool

/**
 * A warning of the 3-Probe Debugger listener (`EVENT_WARNING` of the debug adapter contract), as the debug service entry
 * shows it (3-Probe Q148 A). The plugin sends English text; [DebugAdapterWarnings.parse] recognizes the kinds the host
 * knows, so AutoJs6 shows them in the language of the app, and keeps any other text as [Kind.OTHER].
 * zh-CN: 3-Probe Debugger 监听的一条警告 (调试适配器契约的 `EVENT_WARNING`), 即调试服务入口显示的内容 (3-Probe Q148 A). 插件发来的是英文
 * 文本; [DebugAdapterWarnings.parse] 识别宿主已知的种类, 使 AutoJs6 以应用的语言显示, 其余文本保留为 [Kind.OTHER].
 */
data class DebugAdapterWarning(
    val kind: Kind,
    /** The relay port of [Kind.RELAY_PORT_UNAVAILABLE]. zh-CN: [Kind.RELAY_PORT_UNAVAILABLE] 的中继端口. */
    val port: Int = 0,
    /** The blocked computer of [Kind.ADDRESS_BLOCKED]. zh-CN: [Kind.ADDRESS_BLOCKED] 中被封锁的电脑地址. */
    val address: String? = null,
    /** The block of [Kind.ADDRESS_BLOCKED] in seconds. zh-CN: [Kind.ADDRESS_BLOCKED] 的封锁秒数. */
    val seconds: Long = 0L,
    /** The text of the plugin for [Kind.OTHER]. zh-CN: [Kind.OTHER] 的插件原文. */
    val text: String? = null,
) {

    enum class Kind {
        /** Android restricts the background activity of the plugin (`ActivityManager.isBackgroundRestricted`). zh-CN: Android 限制了插件的后台活动. */
        BACKGROUND_RESTRICTED,

        /** The plugin could not start its foreground service. zh-CN: 插件未能启动前台服务. */
        FOREGROUND_SERVICE_NOT_STARTED,

        /** The Node.js Inspector relay cannot listen on its port; Rhino debugging still works. zh-CN: Node.js Inspector 中继无法监听其端口; Rhino 调试不受影响. */
        RELAY_PORT_UNAVAILABLE,

        /** A computer on the LAN is blocked for a while after repeated failed attempts. zh-CN: 局域网中的一台电脑多次尝试失败后被暂时封锁. */
        ADDRESS_BLOCKED,

        /** Any other text of the plugin, shown as it is. zh-CN: 插件的其他文本, 原样显示. */
        OTHER,
    }

    /**
     * True for a warning that holds while the listener runs, so the entry keeps showing it until the listener starts again
     * or stops; an [Kind.ADDRESS_BLOCKED] warning ends by itself and is only announced.
     * zh-CN: 监听运行期间一直成立的警告为 true, 入口一直显示它, 直到监听重新启动或停止; [Kind.ADDRESS_BLOCKED] 会自行结束, 只通知一次.
     */
    val lasting: Boolean get() = kind != Kind.ADDRESS_BLOCKED

    /**
     * True for a warning about Android stopping the listener in the background, which the app details of the plugin can
     * fix ("Go to Settings").
     * zh-CN: 关于 Android 在后台停止监听的警告为 true, 可在插件的应用信息中解决 ("去设置").
     */
    val aboutBackground: Boolean get() = kind == Kind.BACKGROUND_RESTRICTED || kind == Kind.FOREGROUND_SERVICE_NOT_STARTED

    /** Identity for showing a warning once. zh-CN: 用于只提示一次的标识. */
    val key: String get() = if (kind == Kind.OTHER) "${kind.name}:$text" else kind.name
}

/**
 * Reads the text of a warning event of 3-Probe Debugger. The texts come from the plugin (`ServiceForegroundHost` and
 * `DapTexts` of 3-Probe Debugger 1.0.0); one event may join several of them with "; ". Text the patterns do not cover
 * becomes one [DebugAdapterWarning.Kind.OTHER] warning, so a new or reworded warning is still shown.
 * zh-CN: 读取 3-Probe Debugger 警告事件的文本. 这些文本来自插件 (3-Probe Debugger 1.0.0 的 `ServiceForegroundHost` 与 `DapTexts`);
 * 一个事件可能以 "; " 连接其中几条. 模式未覆盖的文本成为一条 [DebugAdapterWarning.Kind.OTHER] 警告, 因此新增或改写的警告仍会显示.
 */
object DebugAdapterWarnings {

    private const val PLUGIN_PREFIX = "3-Probe Debugger:"

    private val BACKGROUND_RESTRICTED = Regex(
        """Android restricts the background activity of 3-Probe Debugger[^;]*(?:; allow background activity for the plugin in the system settings)?""",
    )
    private val FOREGROUND_SERVICE = Regex(
        """the foreground service could not be started \([^)]*\)(?:; the listener runs until Android reclaims the process)?""",
    )
    private val RELAY_PORT = Regex(
        """the Node\.js Inspector relay cannot listen on port (\d+) \([^)]*\)(?:; Rhino debugging still works, Node\.js debugging needs a free relay port)?""",
    )
    private val ADDRESS_BLOCKED = Regex("""(\S+) is blocked for (\d+) s after repeated failed attempts""")

    /** What a rest of text consists of when nothing is left to show. zh-CN: 剩余文本中无需显示的部分. */
    private val FILLER = Regex("""[\s;.,]+""")

    fun parse(text: String?): List<DebugAdapterWarning> {
        if (text.isNullOrBlank()) return emptyList()
        val found = mutableListOf<Pair<Int, DebugAdapterWarning>>()
        var rest: String = text
        fun take(regex: Regex, warning: (MatchResult) -> DebugAdapterWarning?) {
            for (match in regex.findAll(rest)) {
                val parsed = warning(match) ?: continue
                found += match.range.first to parsed
                rest = rest.replaceRange(match.range, " ".repeat(match.value.length))
            }
        }
        take(BACKGROUND_RESTRICTED) { DebugAdapterWarning(DebugAdapterWarning.Kind.BACKGROUND_RESTRICTED) }
        take(FOREGROUND_SERVICE) { DebugAdapterWarning(DebugAdapterWarning.Kind.FOREGROUND_SERVICE_NOT_STARTED) }
        take(RELAY_PORT) { match ->
            match.groupValues[1].toIntOrNull()?.let { DebugAdapterWarning(DebugAdapterWarning.Kind.RELAY_PORT_UNAVAILABLE, port = it) }
        }
        take(ADDRESS_BLOCKED) { match ->
            match.groupValues[2].toLongOrNull()?.let {
                DebugAdapterWarning(DebugAdapterWarning.Kind.ADDRESS_BLOCKED, address = match.groupValues[1], seconds = it)
            }
        }
        val leftover = rest.replace(PLUGIN_PREFIX, " ")
        if (leftover.replace(FILLER, "").isNotEmpty()) {
            // Recognized parts leave blanks behind; what remains is shown once, in its original order and spacing.
            // zh-CN: 已识别的部分留下空白; 剩余内容按原有顺序与间隔显示一次.
            val other = if (found.isEmpty()) text.trim() else leftover.trim().trim(';').trim().replace(Regex("""\s{2,}"""), " ")
            found += leftover.indexOfFirst { !it.isWhitespace() && it != ';' } to DebugAdapterWarning(DebugAdapterWarning.Kind.OTHER, text = other)
        }
        return found.sortedBy { it.first }.map { it.second }.distinctBy { it.key }
    }

    /**
     * The lasting warnings of a listener after [incoming] arrived: new kinds are added after [current], a kind already
     * shown stays where it is.
     * zh-CN: [incoming] 到达后监听的持续警告: 新的种类排在 [current] 之后, 已显示的种类保持原位.
     */
    fun merge(current: List<DebugAdapterWarning>, incoming: List<DebugAdapterWarning>): List<DebugAdapterWarning> =
        (current + incoming.filter { it.lasting }).distinctBy { it.key }

    /**
     * Whether the entry keeps the warnings of a listener in [state]: only while the listener runs. A listener that starts
     * again reports them anew, a stopped one has none.
     * zh-CN: 监听处于 [state] 时入口是否保留其警告: 只在监听运行期间保留. 重新启动的监听会重新报告, 停止的监听没有警告.
     */
    fun keptIn(state: DebugAdapterUiState): Boolean = state == DebugAdapterUiState.RUNNING || state == DebugAdapterUiState.HOST_UNAVAILABLE
}

/**
 * Decides which warnings get a toast (3-Probe Q148 A): a lasting warning once per process until it goes away
 * ([forget]), so a listener that restarts with the same warning does not toast again; a warning that ends by itself
 * ([DebugAdapterWarning.lasting] false) each time the plugin reports it, which the plugin already limits.
 * zh-CN: 决定哪些警告弹出 toast (3-Probe Q148 A): 持续警告在每个进程中只提示一次, 直到它消失 ([forget]), 因此带着同一警告重新启动的
 * 监听不会再次提示; 会自行结束的警告 ([DebugAdapterWarning.lasting] 为 false) 在插件每次报告时提示, 插件本身已限制其频率.
 */
class DebugAdapterWarningAnnouncer {

    private val announced = mutableSetOf<String>()

    /** The warnings of [incoming] to toast now. zh-CN: [incoming] 中现在要提示的警告. */
    fun announce(incoming: List<DebugAdapterWarning>): List<DebugAdapterWarning> =
        incoming.filter { !it.lasting || announced.add(it.key) }

    /** A warning that went away is toasted again when it comes back. zh-CN: 已消失的警告再次出现时重新提示. */
    fun forget(warning: DebugAdapterWarning) {
        announced.remove(warning.key)
    }
}
