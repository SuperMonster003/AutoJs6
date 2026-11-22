package org.autojs.autojs.ui.explorer

import android.content.Context
import androidx.annotation.StringRes
import androidx.core.os.ConfigurationCompat
import androidx.core.text.BidiFormatter
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.ACTION_OUTDATED
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.ACTION_UNAVAILABLE
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.ARCHIVE_BUSY
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.ARCHIVE_CHANGED
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.ARCHIVE_CONNECTION_LOST
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.ARCHIVE_INPUT_CHANGED
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.ARCHIVE_INPUT_TOO_LARGE
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.ARCHIVE_INPUT_UNREADABLE
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.ARCHIVE_INVALID_NAME
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.ARCHIVE_OPEN_FAILED
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.ARCHIVE_REQUEST_REJECTED
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.ARCHIVE_UNSUPPORTED
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.ARCHIVE_WRITE_FAILED
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.FOLDER_NOT_WRITABLE
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.INSUFFICIENT_STORAGE
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.PLUGIN_DISABLED
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.PLUGIN_NOT_AUTHORIZED
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.REQUEST_TOO_LARGE
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.SINGLE_TARGET_ONLY
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.TARGETS_IN_DIFFERENT_FOLDERS
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.TARGET_UNREADABLE
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.TOO_MANY_TARGETS
import org.autojs.autojs.core.plugin.explorer.ResolvedExplorerAction
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveOpenRemoteFailure
import org.autojs.autojs.core.plugin.explorer.explorerActionFailureReason
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.plugin.explorer.api.ExplorerActionProtocol
import java.util.Locale

/**
 * The toast shown when a plugin action of the file manager cannot start (3-Tally Sheet Q254 (a)), or when an operation in
 * the archive session an action opened fails (3-Tally Sheet Q286 (a)): a short text in the interface language chosen by
 * [ExplorerActionFailureReason] (with the plugin name where the remedy concerns the plugin); a failure without a reason gets
 * a general text instead of the English exception message (which stays in the log and for tests). The diagnostic a plugin
 * sends with a failure (`errorMessage`) is not shown either: the official archive plugin sends English diagnostics, which go
 * to the log. A plugin may also send one sentence for the user in the interface language (`errorUserMessage`, 3-Tally Sheet
 * Q288 (c)); when it does, an archive failure shows that sentence instead of the text of the reason.
 *
 * The directory access panel of a folder in such a session that cannot be listed names the cause the same way
 * (3-Tally Sheet Q287 (a)).
 *
 * zh-CN: 文件管理器的插件动作无法启动时 (3-Tally Sheet Q254 (a)), 以及动作打开的压缩包会话中操作失败时 (3-Tally Sheet Q286 (a)) 显示的提示:
 * 按 [ExplorerActionFailureReason] 选择的界面语言短句 (处理办法与插件有关时带插件名); 没有原因的失败显示通用句子, 不再显示英文异常信息
 * (它仍留在日志中供排查与测试使用). 插件随失败发来的诊断信息 (`errorMessage`) 同样不显示: 官方压缩包插件发来的是英文诊断信息, 只写进日志.
 * 插件还可以发来一句界面语言的给用户看的话 (`errorUserMessage`, 3-Tally Sheet Q288 (c)); 发来时压缩包失败显示这句话, 不显示按原因的文字.
 * 这类会话中的文件夹无法列出时, 目录访问面板以同样的方式写明原因 (3-Tally Sheet Q287 (a)).
 *
 * Created by Claude (Opus 5.5) on Nov 21, 2026.
 * Modified by Claude (Opus 5.5) on Nov 22, 2026.
 */
internal object ExplorerActionFailureText {

    /**
     * An operation in an archive session, for the general text of a failure without a reason, and the limit of the items
     * one request of it may carry. zh-CN: 压缩包会话中的操作, 用于没有原因的失败的通用文字, 以及该操作单次请求可带的项目上限.
     */
    enum class ArchiveOperation(val targetLimit: Int) {
        EXTRACT(ExplorerActionProtocol.MAX_ARCHIVE_EXTRACTION_TARGETS),
        MODIFY(ExplorerActionProtocol.MAX_ARCHIVE_MUTATION_TARGETS),
        REINDEX(ExplorerActionProtocol.MAX_TARGETS_PER_REQUEST),
    }

    /** The reasons an operation in an archive session may fail with. zh-CN: 压缩包会话中的操作可能的失败原因. */
    val ARCHIVE_OPERATION_REASONS: Set<ExplorerActionFailureReason> = setOf(
        ACTION_OUTDATED,
        TOO_MANY_TARGETS,
        ARCHIVE_BUSY,
        ARCHIVE_CHANGED,
        ARCHIVE_CONNECTION_LOST,
        ARCHIVE_UNSUPPORTED,
        ARCHIVE_INVALID_NAME,
        ARCHIVE_REQUEST_REJECTED,
        ARCHIVE_WRITE_FAILED,
        ARCHIVE_INPUT_UNREADABLE,
        ARCHIVE_INPUT_TOO_LARGE,
        ARCHIVE_INPUT_CHANGED,
    )

    /**
     * The reasons a folder of an archive session may fail to list with that the directory access panel names (3-Tally
     * Sheet Q287 (a)); the panel shows no explanation for any other failure.
     * zh-CN: 压缩包会话中的文件夹无法列出时, 目录访问面板会写明的原因 (3-Tally Sheet Q287 (a)); 其他失败不显示说明.
     */
    val ARCHIVE_LISTING_REASONS: Set<ExplorerActionFailureReason> = setOf(
        ARCHIVE_BUSY,
        ARCHIVE_CHANGED,
        ARCHIVE_CONNECTION_LOST,
    )

    /** The text of each reason; null is a failure the launch path did not classify. zh-CN: 各原因的文字; null 为启动链路未归类的失败. */
    @StringRes
    fun stringRes(reason: ExplorerActionFailureReason?): Int = when (reason) {
        PLUGIN_DISABLED -> R.string.error_explorer_action_plugin_disabled
        PLUGIN_NOT_AUTHORIZED -> R.string.error_explorer_action_plugin_not_authorized
        ACTION_UNAVAILABLE -> R.string.error_explorer_action_unavailable
        ACTION_OUTDATED -> R.string.error_explorer_action_outdated
        SINGLE_TARGET_ONLY -> R.string.error_explorer_action_single_target_only
        TOO_MANY_TARGETS -> R.string.error_explorer_action_too_many_targets
        TARGETS_IN_DIFFERENT_FOLDERS -> R.string.error_explorer_action_targets_in_different_folders
        TARGET_UNREADABLE -> R.string.error_explorer_action_target_unreadable
        REQUEST_TOO_LARGE -> R.string.error_explorer_action_request_too_large
        INSUFFICIENT_STORAGE -> R.string.error_explorer_action_insufficient_storage
        FOLDER_NOT_WRITABLE -> R.string.error_explorer_action_folder_not_writable
        ARCHIVE_OPEN_FAILED -> R.string.error_explorer_action_archive_open_failed
        ARCHIVE_BUSY -> R.string.error_explorer_action_archive_busy
        ARCHIVE_CHANGED -> R.string.error_explorer_action_archive_changed
        ARCHIVE_CONNECTION_LOST -> R.string.error_explorer_action_archive_connection_lost
        ARCHIVE_UNSUPPORTED -> R.string.error_explorer_action_archive_unsupported
        ARCHIVE_INVALID_NAME -> R.string.error_explorer_action_archive_invalid_name
        ARCHIVE_REQUEST_REJECTED -> R.string.error_explorer_action_archive_request_rejected
        ARCHIVE_WRITE_FAILED -> R.string.error_explorer_action_archive_write_failed
        ARCHIVE_INPUT_UNREADABLE -> R.string.error_explorer_action_archive_input_unreadable
        ARCHIVE_INPUT_TOO_LARGE -> R.string.error_explorer_action_archive_input_too_large
        ARCHIVE_INPUT_CHANGED -> R.string.error_explorer_action_archive_input_changed
        null -> R.string.error_explorer_action_launch_failed
    }

    /**
     * The text of a failed [operation] in an archive session: the text of [reason] when it is one of
     * [ARCHIVE_OPERATION_REASONS], else the general text of the operation.
     * zh-CN: 压缩包会话中 [operation] 失败时的文字: [reason] 属于 [ARCHIVE_OPERATION_REASONS] 时用其文字, 否则用该操作的通用文字.
     */
    @StringRes
    fun archiveStringRes(reason: ExplorerActionFailureReason?, operation: ArchiveOperation): Int = when {
        reason != null && reason in ARCHIVE_OPERATION_REASONS -> stringRes(reason)
        else -> when (operation) {
            ArchiveOperation.EXTRACT -> R.string.error_explorer_action_archive_extract_failed
            ArchiveOperation.MODIFY -> R.string.error_explorer_action_archive_modify_failed
            ArchiveOperation.REINDEX -> R.string.error_explorer_action_archive_reindex_failed
        }
    }

    /**
     * The text for [error] of an action of the plugin named [pluginTitle]. Every text is formatted with the plugin name as
     * the first argument and the target limit as the second; a text uses only what it needs, and stays within two lines of
     * a toast (Android 12+ cuts the rest).
     * zh-CN: 插件 [pluginTitle] 的动作发生 [error] 时的文字. 每条文字都以插件名为第一个参数, 目标上限为第二个参数; 文字只用自己需要的参数,
     * 且不超过 toast 的两行 (Android 12 起超出部分会被截断).
     */
    fun message(context: Context, error: Throwable, pluginTitle: String): String {
        userMessage(error)?.let { return it }
        val plugin = BidiFormatter.getInstance(locale(context)).unicodeWrap(pluginTitle)
        return context.getString(stringRes(error.explorerActionFailureReason()), plugin, ExplorerActionProtocol.MAX_TARGETS_PER_REQUEST)
    }

    /**
     * The sentence an archive plugin sent for the user with a failed opening (`errorUserMessage`, already sanitized and
     * checked to fit two toast lines; 3-Tally Sheet Q288 (c)), found in the cause chain of [error]; null when it sent none.
     * zh-CN: 压缩包插件随打开失败发来的给用户看的句子 (`errorUserMessage`, 已清洗并确认在 toast 两行以内; 3-Tally Sheet Q288 (c)),
     * 在 [error] 的原因链中查找; 插件未发送时为 null.
     */
    fun userMessage(error: Throwable): String? {
        val visited = HashSet<Throwable>()
        var current: Throwable? = error
        while (current != null && visited.add(current)) {
            (current as? ExplorerArchiveOpenRemoteFailure)?.userMessage?.let { return it }
            current = current.cause
        }
        return null
    }

    fun showToast(context: Context, error: Throwable, action: ResolvedExplorerAction) {
        ViewUtils.showToast(context, message(context, error, action.pluginTitle), true)
    }

    /**
     * The text of a failed [operation] in an archive session: the plugin's [userMessage] when it sent one (3-Tally Sheet
     * Q288 (c)), else [archiveStringRes] formatted like [message] with the operation's target limit; the texts it picks do
     * not name the plugin.
     * zh-CN: 压缩包会话中 [operation] 失败时的文字: 插件发来了 [userMessage] 时用它 (3-Tally Sheet Q288 (c)), 否则为 [archiveStringRes],
     * 与 [message] 一样格式化, 目标上限取该操作的上限; 选出的文字都不含插件名.
     */
    fun archiveMessage(
        context: Context,
        reason: ExplorerActionFailureReason?,
        operation: ArchiveOperation,
        userMessage: String? = null,
    ): String = userMessage ?: context.getString(archiveStringRes(reason, operation), "", operation.targetLimit)

    fun showArchiveToast(context: Context, reason: ExplorerActionFailureReason?, operation: ArchiveOperation) {
        ViewUtils.showToast(context, archiveMessage(context, reason, operation), true)
    }

    /**
     * The explanation of the directory access panel when a folder of an archive session cannot be listed: the text of
     * [reason] when it is one of [ARCHIVE_LISTING_REASONS], else null (no explanation; the exception message only goes
     * to the log). zh-CN: 压缩包会话中的文件夹无法列出时目录访问面板的说明: [reason] 属于 [ARCHIVE_LISTING_REASONS] 时用其文字,
     * 否则为 null (不显示说明; 异常信息只写进日志).
     */
    @StringRes
    fun archiveListingStringRes(reason: ExplorerActionFailureReason?): Int? =
        reason?.takeIf { it in ARCHIVE_LISTING_REASONS }?.let(::stringRes)

    fun archiveListingMessage(context: Context, reason: ExplorerActionFailureReason?): String? =
        archiveListingStringRes(reason)?.let { context.getString(it, "", ExplorerActionProtocol.MAX_TARGETS_PER_REQUEST) }

    private fun locale(context: Context): Locale =
        ConfigurationCompat.getLocales(context.resources.configuration)[0] ?: Locale.getDefault()
}
