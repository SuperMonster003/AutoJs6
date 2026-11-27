package org.autojs.autojs.ui.explorer

import androidx.annotation.StringRes
import org.autojs.autojs.model.explorer.PrivilegedAccessMode
import org.autojs.autojs6.R
import java.io.File
import java.io.IOException

/**
 * Rules of "Copy to other pane" and "Move to other pane" on the main file page (docs/multi-column/ROADMAP.md P6.1, D4,
 * T13, derived T50 - T53).
 *
 * Each other pane offers its current directory as a [Target]. A target is restricted ([Restriction]) while its pane is
 * still opening a directory, failed to open it, browses an archive, stands in the read-only sample folder, or stands
 * in a folder that normal access cannot write to (T52); the earlier reason in that list wins. A pane with privileged
 * access (Root or Shizuku) is not restricted, the transfer then runs through the privileged operations instead (T53).
 * With two panes the action goes straight to the other pane ([Plan.Direct]) or explains why it cannot ([Plan.Unavailable]);
 * with three or more panes the user picks one from all the other panes, restricted ones shown with their reason
 * ([Plan.Choose]).
 *
 * zh-CN: 主界面文件页 "复制到另一栏" 与 "移动到另一栏" 的规则 (docs/multi-column/ROADMAP.md P6.1, D4, T13, 派生 T50 - T53).
 *
 * 每个其他栏以其当前目录作为 [Target]. 目标栏正在打开目录, 目录打开失败, 正在浏览压缩包, 位于只读的示例目录, 或位于普通访问
 * 无法写入的目录 (T52) 时受限 ([Restriction]), 多个原因同时成立时取上述顺序中靠前的一个. 使用特权访问 (Root 或 Shizuku) 的栏不算受限,
 * 此时改经特权操作执行 (T53). 两栏时动作直接做到另一栏 ([Plan.Direct]) 或说明为何不能 ([Plan.Unavailable]); 三栏及以上时由用户
 * 从其他各栏中选择, 受限的栏连同原因一并列出 ([Plan.Choose]).
 */
internal object ExplorerCrossPane {

    enum class Restriction(@StringRes val reasonRes: Int) {
        NAVIGATING(R.string.text_explorer_cross_pane_reason_navigating),
        LOAD_FAILED(R.string.text_explorer_cross_pane_reason_load_failed),
        ARCHIVE(R.string.text_explorer_cross_pane_reason_archive),
        SAMPLE(R.string.text_explorer_cross_pane_reason_sample),
        NOT_WRITABLE(R.string.text_explorer_cross_pane_reason_not_writable),
    }

    /**
     * The current directory of another pane; [paneIndex] counts from 0, [accessMode] is set for privileged access.
     * zh-CN: 另一栏的当前目录; [paneIndex] 从 0 开始, 使用特权访问时 [accessMode] 非空.
     */
    data class Target(
        val paneIndex: Int,
        val directory: String,
        val accessMode: PrivilegedAccessMode?,
        val restriction: Restriction?,
    ) {
        val isAvailable: Boolean
            get() = restriction == null
    }

    sealed interface Plan {
        /** No other pane: the actions are not offered. zh-CN: 没有其他栏: 不提供这两个动作. */
        data object None : Plan

        data class Direct(val target: Target) : Plan

        data class Unavailable(val restriction: Restriction) : Plan

        data class Choose(val targets: List<Target>) : Plan
    }

    sealed interface Route {
        data object Normal : Route

        /**
         * Through the privileged operations: [sourceMode] checks the sources, [operationMode] performs the transfer.
         * zh-CN: 经特权操作执行: [sourceMode] 用于核对源条目, [operationMode] 用于执行传输.
         */
        data class Privileged(val sourceMode: PrivilegedAccessMode, val operationMode: PrivilegedAccessMode) : Route
    }

    @JvmStatic
    fun restrictionOf(
        navigating: Boolean,
        loadFailed: Boolean,
        inArchive: Boolean,
        inSampleFolder: Boolean,
        privileged: Boolean,
        writable: Boolean,
    ): Restriction? = when {
        navigating -> Restriction.NAVIGATING
        loadFailed -> Restriction.LOAD_FAILED
        inArchive -> Restriction.ARCHIVE
        inSampleFolder -> Restriction.SAMPLE
        !privileged && !writable -> Restriction.NOT_WRITABLE
        else -> null
    }

    @JvmStatic
    fun plan(targets: List<Target>): Plan = when (targets.size) {
        0 -> Plan.None
        1 -> targets.single().let { target -> target.restriction?.let { Plan.Unavailable(it) } ?: Plan.Direct(target) }
        else -> Plan.Choose(targets)
    }

    /**
     * Whether the actions can run now; otherwise they stay visible but dimmed, and tapping one explains why (T50).
     * zh-CN: 动作当前能否执行; 不能时仍然显示但变暗, 点按时说明原因 (T50).
     */
    @JvmStatic
    fun isEnabled(targets: List<Target>): Boolean = targets.any { it.isAvailable }

    /**
     * The privileged operations take over when a source or the target uses privileged access; the target's mode wins
     * for the transfer, as with the folder chooser of "Copy to" (T53).
     * zh-CN: 源条目或目标使用特权访问时改经特权操作执行; 传输按目标的模式进行, 与 "复制到" 的目录选择一致 (T53).
     */
    @JvmStatic
    fun route(sourceMode: PrivilegedAccessMode?, targetMode: PrivilegedAccessMode?): Route {
        val source = sourceMode ?: targetMode ?: return Route.Normal
        return Route.Privileged(source, targetMode ?: source)
    }

    /**
     * Whether [directory] is the folder [source] itself or lies inside it, so that copying or moving [source] there
     * would never end (T51). Plain files never match.
     * zh-CN: [directory] 是否就是文件夹 [source] 本身或位于其中, 此时把 [source] 复制或移动过去会无限递归 (T51). 普通文件总是不匹配.
     */
    @JvmStatic
    fun isSameOrInside(directory: File, source: File): Boolean =
        source.isDirectory && isSameOrInside(directory.path, source.path, ::canonical)

    @JvmStatic
    fun isSameOrInside(directory: String, source: String, normalize: (String) -> String = { it }): Boolean {
        val dir = normalize(directory).trimEnd('/')
        val src = normalize(source).trimEnd('/')
        // The file system root holds every directory.
        // zh-CN: 文件系统根目录包含所有目录.
        if (src.isEmpty()) return true
        return dir == src || dir.startsWith("$src/")
    }

    /**
     * Sources listed through normal access carry modification times in milliseconds, while the privileged engine
     * reports whole seconds; both describe the same file when the seconds agree (T53).
     * zh-CN: 经普通访问列出的条目修改时间精确到毫秒, 特权引擎只报告整秒; 两者的秒数相同即视为同一状态 (T53).
     */
    @JvmStatic
    fun sameSecond(listedMillis: Long, reportedMillis: Long): Boolean =
        Math.floorDiv(listedMillis, 1000L) == Math.floorDiv(reportedMillis, 1000L)

    // Separators as on Android, so that the same comparison holds where the unit tests run.
    // zh-CN: 统一为 Android 的分隔符, 使单元测试所在的平台上同样成立.
    private fun canonical(path: String): String = try {
        File(path).canonicalPath
    } catch (_: IOException) {
        File(path).absolutePath
    }.replace(File.separatorChar, '/')
}
