package org.autojs.autojs.ui.explorer

import android.content.Context
import androidx.annotation.StringRes
import androidx.core.os.ConfigurationCompat
import androidx.core.text.BidiFormatter
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.ACTION_OUTDATED
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.ACTION_UNAVAILABLE
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.ARCHIVE_OPEN_FAILED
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
 * The toast shown when a plugin action of the file manager cannot start (3-Tally Sheet Q254 (a)): a short text in the
 * interface language chosen by [ExplorerActionFailureReason] (with the plugin name where the remedy concerns the plugin);
 * a failure without a reason gets a general text instead of the English exception message (which stays in the log and
 * for tests).
 *
 * zh-CN: 文件管理器的插件动作无法启动时显示的提示 (3-Tally Sheet Q254 (a)): 按 [ExplorerActionFailureReason] 选择的界面语言短句
 * (处理办法与插件有关时带插件名); 没有原因的失败显示通用句子, 不再显示英文异常信息 (它仍留在日志中供排查与测试使用).
 *
 * Created by Claude (Opus 5.5) on Nov 21, 2026.
 */
internal object ExplorerActionFailureText {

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
        null -> R.string.error_explorer_action_launch_failed
    }

    /**
     * The text for [error] of an action of the plugin named [pluginTitle]. Every text is formatted with the plugin name as
     * the first argument and the target limit as the second ([R.string.error_explorer_action_archive_open_failed_with_detail]:
     * the text the plugin sent); a text uses only what it needs, and stays within two lines of a toast (Android 12+ cuts
     * the rest).
     * zh-CN: 插件 [pluginTitle] 的动作发生 [error] 时的文字. 每条文字都以插件名为第一个参数, 目标上限为第二个参数 (带插件原文的那条为插件发来的文字);
     * 文字只用自己需要的参数, 且不超过 toast 的两行 (Android 12 起超出部分会被截断).
     */
    fun message(context: Context, error: Throwable, pluginTitle: String): String {
        val bidi = BidiFormatter.getInstance(locale(context))
        val plugin = bidi.unicodeWrap(pluginTitle)
        val reason = error.explorerActionFailureReason()
        if (reason == ARCHIVE_OPEN_FAILED) {
            pluginDetail(error)?.let { detail ->
                return context.getString(R.string.error_explorer_action_archive_open_failed_with_detail, plugin, bidi.unicodeWrap(detail))
            }
        }
        return context.getString(stringRes(reason), plugin, ExplorerActionProtocol.MAX_TARGETS_PER_REQUEST)
    }

    fun showToast(context: Context, error: Throwable, action: ResolvedExplorerAction) {
        ViewUtils.showToast(context, message(context, error, action.pluginTitle), true)
    }

    /**
     * The text a plugin sent with its archive-open error, on one line and bounded; null when it sent none.
     * zh-CN: 插件随打开压缩包错误发来的文字 (单行, 有长度上限); 未发来时为 null.
     */
    internal fun pluginDetail(error: Throwable): String? =
        generateSequence(error) { current -> current.cause?.takeUnless { it === current } }
            .take(MAX_CAUSE_DEPTH)
            .filterIsInstance<ExplorerArchiveOpenRemoteFailure>()
            .firstOrNull()
            ?.pluginMessage
            ?.replace(CONTROL_CHARACTERS, " ")
            ?.trim()
            ?.take(ExplorerActionProtocol.MAX_ARCHIVE_OPERATION_MESSAGE_LENGTH)
            ?.takeIf(String::isNotEmpty)

    private fun locale(context: Context): Locale =
        ConfigurationCompat.getLocales(context.resources.configuration)[0] ?: Locale.getDefault()

    private val CONTROL_CHARACTERS = Regex("[\\p{Cc}\\p{Cf}]+")

    private const val MAX_CAUSE_DEPTH = 8
}
