package org.autojs.autojs.core.accessibility.control

import android.content.Context
import android.os.Build

/**
 * Whether the system may hold the accessibility switch of this app behind "restricted settings" (Android 13+,
 * docs/feedback-680/ROADMAP.md F20). Apps installed or updated from a local or downloaded file through the package
 * installer get the app op `ACCESS_RESTRICTED_SETTINGS` denied (Android 13 / 14) or are guarded by
 * EnhancedConfirmationManager (Android 15+), and the system page keeps their switch disabled until the user allows
 * restricted settings on the app info page. A normal app can read neither state (both need privileged permissions,
 * docs/feedback-680/evidence/p8-reproduce.md), so [assess] only judges from the install source; with a shell identity
 * (Shizuku / Root) the app op itself is read ([probe]) and can be set to allow ([unlock], P8.4). Enabling the service by
 * writing the secure setting (ADB / Shizuku / Root) is not affected.
 *
 * zh-CN: 系统是否可能用 "受限设置" 拦住本应用的无障碍开关 (Android 13 起, docs/feedback-680/ROADMAP.md F20).
 * 经软件包安装程序从本地文件或下载文件安装 / 更新的应用, 其 appop `ACCESS_RESTRICTED_SETTINGS` 被设为拒绝 (Android 13 / 14),
 * 或受 EnhancedConfirmationManager 管控 (Android 15 起), 系统页会一直禁用其开关, 直到用户在应用信息页允许受限设置.
 * 普通应用读不到这两种状态 (都需要特权权限, docs/feedback-680/evidence/p8-reproduce.md), 因此 [assess] 只按安装来源判断;
 * 有 shell 身份 (Shizuku / Root) 时直接读取该 appop ([probe]), 并可将其设为允许 ([unlock], P8.4). 通过写安全设置 (ADB / Shizuku / Root)
 * 启用服务不受影响.
 */
object RestrictedSettings {

    /** Android 13, the first version with restricted settings. zh-CN: Android 13, 首个带受限设置的版本. */
    const val MIN_SDK = 33

    // The values of `PackageInstaller.PACKAGE_SOURCE_*` (API 33).
    // zh-CN: `PackageInstaller.PACKAGE_SOURCE_*` 的取值 (API 33).
    const val PACKAGE_SOURCE_UNSPECIFIED = 0
    const val PACKAGE_SOURCE_OTHER = 1
    const val PACKAGE_SOURCE_STORE = 2
    const val PACKAGE_SOURCE_LOCAL_FILE = 3
    const val PACKAGE_SOURCE_DOWNLOADED_FILE = 4

    enum class Verdict {

        /** Below Android 13. zh-CN: 低于 Android 13. */
        NOT_APPLICABLE,

        /** Installed by an app store, which the system exempts. zh-CN: 由应用商店安装, 系统不限制. */
        UNLIKELY,

        /**
         * The install source is unknown (adb, an installer that names no source, or unreadable). An adb update keeps a
         * restriction set by an earlier install from a file, so this is not taken as "not restricted".
         * zh-CN: 安装来源未知 (adb, 未注明来源的安装器, 或读取失败). adb 覆盖安装会保留此前从文件安装留下的限制, 所以不视为 "不受限".
         */
        POSSIBLE,

        /** Installed or updated from a local or downloaded file. zh-CN: 从本地文件或下载文件安装 / 更新. */
        LIKELY;

        val mayBeRestricted: Boolean
            get() = this == POSSIBLE || this == LIKELY
    }

    /** [packageSource] is null when it could not be read. zh-CN: 读取失败时 [packageSource] 为 null. */
    fun assess(sdkInt: Int, packageSource: Int?): Verdict = when {
        sdkInt < MIN_SDK -> Verdict.NOT_APPLICABLE
        packageSource == PACKAGE_SOURCE_STORE -> Verdict.UNLIKELY
        packageSource == PACKAGE_SOURCE_LOCAL_FILE || packageSource == PACKAGE_SOURCE_DOWNLOADED_FILE -> Verdict.LIKELY
        else -> Verdict.POSSIBLE
    }

    /** [assess] for this app on this device (a binder call). zh-CN: 针对本机上的本应用的 [assess] (一次 binder 调用). */
    fun assess(context: Context): Verdict = assess(Build.VERSION.SDK_INT, packageSourceOf(context))

    /** The install source of this app; null below Android 13 or when unreadable. zh-CN: 本应用的安装来源; 低于 Android 13 或读取失败时为 null. */
    fun packageSourceOf(context: Context): Int? = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU -> null
        else -> runCatching { context.packageManager.getInstallSourceInfo(context.packageName).packageSource }.getOrNull()
    }

    /**
     * The current restriction period, i.e. the last update time of this app; null when unreadable.
     * zh-CN: 当前受限期, 即本应用的最后更新时间; 读取失败时为 null.
     */
    @Suppress("DEPRECATION")
    fun periodOf(context: Context): Long? = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }.getOrNull()

    /**
     * Whether to show the guide once the user is back from the system settings page: the service is still not enabled,
     * a restriction is possible, and the guide has not been shown in this restriction period. [period] identifies the
     * period (the last update time of the package: every install or update may restrict the switch again), and
     * [shownForPeriod] is the period the guide was last shown for.
     *
     * zh-CN: 用户从系统设置页返回后是否显示引导: 服务仍未启用, 可能受限, 且本次受限期内尚未显示过. [period] 标识受限期
     * (本应用的最后更新时间: 每次安装或更新都可能重新受限), [shownForPeriod] 为上次显示时的受限期.
     */
    fun shouldGuide(verdict: Verdict, serviceEnabled: Boolean, period: Long, shownForPeriod: Long): Boolean =
        shouldGuide(verdict.mayBeRestricted, serviceEnabled, period, shownForPeriod)

    /** [shouldGuide] for a judgment that is already a yes / no (a [Probe]). zh-CN: 判断结果已是是 / 否 (例如 [Probe]) 时的 [shouldGuide]. */
    fun shouldGuide(restricted: Boolean, serviceEnabled: Boolean, period: Long, shownForPeriod: Long): Boolean =
        restricted && !serviceEnabled && period != shownForPeriod

    // Precise state through a shell identity (docs/feedback-680/ROADMAP.md P8.4). The shell user (Shizuku started by
    // adb) and root can read and set the app op, while the app itself cannot.
    // zh-CN: 经 shell 身份获取的精确状态 (docs/feedback-680/ROADMAP.md P8.4). shell 用户 (经 adb 启动的 Shizuku) 与 root
    // 可以读取并设置该 appop, 应用自身不能.

    /** The app op behind the switch. zh-CN: 拦住开关的 appop. */
    const val OP_NAME = "ACCESS_RESTRICTED_SETTINGS"

    /** Android 15, from which EnhancedConfirmationManager decides when the mode is default. zh-CN: Android 15 起, 模式为 default 时由 EnhancedConfirmationManager 决定. */
    const val ECM_SDK = 35

    fun readCommand(packageName: String, userId: Int? = null) = "cmd appops get ${target(packageName, userId)} $OP_NAME"

    fun allowCommand(packageName: String, userId: Int? = null) = "cmd appops set ${target(packageName, userId)} $OP_NAME allow"

    private fun target(packageName: String, userId: Int?): String {
        require(packageName.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")))
        require(userId == null || userId >= 0)
        return (userId?.let { "--user $it " } ?: "") + packageName
    }

    /** A mode as `cmd appops` prints it. zh-CN: `cmd appops` 输出的模式名. */
    enum class OpMode(val text: String) {
        ALLOW("allow"), IGNORE("ignore"), DENY("deny"), DEFAULT("default"), FOREGROUND("foreground");

        companion object {
            fun of(text: String): OpMode? = entries.firstOrNull { it.text == text }
        }
    }

    /**
     * The state read by [readCommand]: [mode] is the mode in effect, [explicit] whether the package has an entry of its
     * own (otherwise the default mode of the op applies, printed as "No operations." and "Default mode: ...").
     * zh-CN: 经 [readCommand] 读到的状态: [mode] 为生效的模式, [explicit] 为本应用是否有自己的条目
     * (否则沿用该 appop 的默认模式, 输出为 "No operations." 与 "Default mode: ...").
     */
    data class OpState(val mode: OpMode, val explicit: Boolean)

    private val OP_LINE = Regex("""^\s*(Uid mode:\s*)?$OP_NAME:\s*(\w+)""", RegexOption.MULTILINE)
    private val DEFAULT_MODE_LINE = Regex("""^\s*Default mode:\s*(\w+)""", RegexOption.MULTILINE)
    private val NO_OPERATIONS_LINE = Regex("""^\s*No operations\.""", RegexOption.MULTILINE)

    /**
     * Parses the output of [readCommand]; null when it is not an app op listing (an error message, nothing, a mode name
     * not known here). An explicit UID mode wins over the package mode, including ALLOW.
     * zh-CN: 解析 [readCommand] 的输出; 不是 appop 列表时 (错误信息, 空输出, 未知的模式名) 返回 null. 显式 UID 模式优先于包模式, 包括允许.
     */
    fun parseOpState(output: String?): OpState? {
        if (output.isNullOrBlank()) return null
        val lines = OP_LINE.findAll(output).toList()
        if (lines.isNotEmpty()) {
            val modes = lines.map { (it.groupValues[1].isNotEmpty()) to (OpMode.of(it.groupValues[2]) ?: return null) }
            val uid = modes.firstOrNull { it.first }?.second
            return OpState(uid ?: modes.firstOrNull { !it.first }?.second ?: return null, explicit = true)
        }
        if (!NO_OPERATIONS_LINE.containsMatchIn(output)) return null
        val defaultMode = DEFAULT_MODE_LINE.find(output)?.let { OpMode.of(it.groupValues[1]) ?: return null }
        return OpState(defaultMode ?: OpMode.DEFAULT, explicit = false)
    }

    /**
     * Whether [state] holds the switch; null when it does not decide (foreground mode, or a non-allow mode on Android 15+
     * without an ECM query). Observed on AVD API 33 and 36 (docs/feedback-680/evidence/p8.4-*.md): allow is
     * free; on Android 13 / 14 deny, ignore and an explicit default are restricted, while the default mode of the op
     * there is allow. On Android 15+ ECM also checks system allowlists before interpreting the app-op, so only allow
     * can establish an unrestricted state without querying ECM.
     * zh-CN: [state] 是否拦住开关; 无法判定时 (foreground 模式, 或 Android 15+ 上模式非 allow 而未查询 ECM) 返回 null.
     * allow 不受限; Android 13 / 14 上 deny, ignore 与显式 default 受限. Android 15+ 的 ECM 先检查系统允许列表,
     * 只有 allow 可以免查询确认为未受限, 其余模式需要 ECM 实际判定.
     */
    fun isRestricted(sdkInt: Int, state: OpState, packageSource: Int?): Boolean? = when (state.mode) {
        OpMode.ALLOW -> false
        OpMode.DENY, OpMode.IGNORE -> if (sdkInt < ECM_SDK) true else null
        OpMode.FOREGROUND -> null
        OpMode.DEFAULT -> when {
            sdkInt < ECM_SDK -> state.explicit
            else -> null
        }
    }

    /** A shell that runs one command; [Output.stdout] is null when the command could not run. zh-CN: 执行单条命令的 shell; 命令无法执行时 [Output.stdout] 为 null. */
    fun interface Shell {
        fun run(command: String): Output
    }

    data class Output(val stdout: String?, val stderr: String?)

    /** [label] is shown to the user. zh-CN: [label] 展示给用户. */
    enum class ChannelKind(val label: String) { SHIZUKU("Shizuku"), ROOT("Root") }

    /** A way to run commands as shell or root. zh-CN: 以 shell 或 root 身份执行命令的通道. */
    class Channel(val kind: ChannelKind, val shell: Shell, val queryEcm: (() -> Boolean?)? = null)

    /** The result of a precise read. zh-CN: 一次精确读取的结果. */
    data class Probe(val channel: Channel, val state: OpState, val restricted: Boolean)

    /**
     * Reads the state through the first of [channels] that answers with a listing; null below Android 13, when none
     * answers, or when the answer does not decide ([isRestricted]).
     * zh-CN: 依次经 [channels] 读取状态, 取第一个给出列表的通道; 低于 Android 13, 都没有给出列表, 或结果无法判定 ([isRestricted]) 时返回 null.
     */
    fun probe(sdkInt: Int, packageName: String, packageSource: Int?, channels: List<Channel>, userId: Int? = null): Probe? {
        if (sdkInt < MIN_SDK) return null
        for (channel in channels) {
            if (Thread.currentThread().isInterrupted) return null
            val state = parseOpState(runCatching { channel.shell.run(readCommand(packageName, userId)).stdout }.getOrNull()) ?: continue
            val restricted = isRestricted(sdkInt, state, packageSource)
                ?: if (sdkInt >= ECM_SDK && state.mode != OpMode.FOREGROUND) runCatching { channel.queryEcm?.invoke() }.getOrNull() else null
            if (restricted == null) continue
            return Probe(channel, state, restricted)
        }
        return null
    }

    sealed class UnlockResult {
        data class Unlocked(val state: OpState) : UnlockResult()

        /** [reason] is the error output of the command, or the state read back. zh-CN: [reason] 为命令的错误输出或读回的状态. */
        data class Failed(val reason: String) : UnlockResult()
    }

    /**
     * Sets the app op to allow through [channel] and reads it back; only a state read back as not restricted counts as
     * success (the output of the set command alone is not trusted: through Shizuku any stderr makes the exit code 1).
     * zh-CN: 经 [channel] 把该 appop 设为 allow 并读回; 只有读回为不受限才算成功 (不单看设置命令的输出: 经 Shizuku 时只要有 stderr 退出码就是 1).
     */
    fun unlock(sdkInt: Int, packageName: String, packageSource: Int?, channel: Channel, userId: Int? = null): UnlockResult {
        if (sdkInt < MIN_SDK || Thread.currentThread().isInterrupted) return UnlockResult.Failed("Not applicable or cancelled")
        val set = runCatching { channel.shell.run(allowCommand(packageName, userId)) }.getOrElse { return UnlockResult.Failed(it.message ?: it.toString()) }
        val read = runCatching { channel.shell.run(readCommand(packageName, userId)) }.getOrElse { return UnlockResult.Failed(it.message ?: it.toString()) }
        val state = parseOpState(read.stdout)
            ?: return UnlockResult.Failed(listOf(set.stderr, read.stderr, read.stdout).firstNotNullOfOrNull { it?.trim()?.takeIf(String::isNotEmpty) } ?: "no output")
        return when (isRestricted(sdkInt, state, packageSource)) {
            false -> UnlockResult.Unlocked(state)
            else -> UnlockResult.Failed(set.stderr?.trim()?.takeIf(String::isNotEmpty) ?: "$OP_NAME: ${state.mode.text}")
        }
    }

    data class CheckResult(val probe: Probe?, val unlocked: Boolean = false)

    /** Freshly checks each channel, modifies only a confirmed restriction, and verifies the write. */
    fun checkAndUnlock(sdkInt: Int, packageName: String, packageSource: Int?, channels: List<Channel>, userId: Int? = null): CheckResult {
        var confirmed: Probe? = null
        for (channel in channels) {
            if (Thread.currentThread().isInterrupted) break
            val current = probe(sdkInt, packageName, packageSource, listOf(channel), userId) ?: continue
            if (!current.restricted) return CheckResult(current)
            confirmed = current
            when (val result = unlock(sdkInt, packageName, packageSource, channel, userId)) {
                is UnlockResult.Unlocked -> return CheckResult(Probe(channel, result.state, false), unlocked = true)
                is UnlockResult.Failed -> {
                    // A failed read-back must not leave a previously observed restriction looking current.
                    confirmed = probe(sdkInt, packageName, packageSource, listOf(channel), userId)
                    if (confirmed?.restricted == false) return CheckResult(confirmed)
                }
            }
        }
        return CheckResult(confirmed)
    }

}
