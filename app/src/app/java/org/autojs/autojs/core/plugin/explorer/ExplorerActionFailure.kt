package org.autojs.autojs.core.plugin.explorer

import android.os.RemoteException
import java.io.IOException

// Why an Explorer Action could not start (3-Tally Sheet Q254 (a)), or why an operation in the archive session an action opened
// failed (3-Tally Sheet Q286 (a)): the launch path and the archive session keep their exception types and English messages
// (logs and tests read them), and the host explorer shows a text in the interface language chosen by the reason
// (ExplorerActionFailureText in the app flavor).
// zh-CN: 文件管理器动作无法启动的原因 (3-Tally Sheet Q254 (a)), 以及动作打开的压缩包会话中操作失败的原因 (3-Tally Sheet Q286 (a)):
// 启动链路与压缩包会话的异常类型与英文 message 保持不变 (日志与测试读取它们), 宿主文件管理器按原因显示界面语言的文字 (app 风味的 ExplorerActionFailureText).
//
// Created by Claude (Opus 5.5) on Nov 21, 2026.
// Modified by Claude (Opus 5.5) on Nov 22, 2026.

internal enum class ExplorerActionFailureReason {
    /** The plugin is disabled in Plugin Center. zh-CN: 插件已在插件中心停用. */
    PLUGIN_DISABLED,

    /** The plugin is not authorized in Plugin Center. zh-CN: 插件未在插件中心获得授权. */
    PLUGIN_NOT_AUTHORIZED,

    /**
     * The action cannot run as declared: its Activity is missing or invalid, it is not allowed at this entry point,
     * or its declaration does not fit the host. zh-CN: 动作无法按声明运行: Activity 缺失或无效, 不允许在此入口运行, 或声明与宿主不符.
     */
    ACTION_UNAVAILABLE,

    /**
     * The files or the plugin changed after the menu was built. zh-CN: 菜单生成后文件或插件发生了变化.
     */
    ACTION_OUTDATED,

    /** The action takes one target. zh-CN: 动作一次只接受一个目标. */
    SINGLE_TARGET_ONLY,

    /** More targets than one request may carry. zh-CN: 目标数超过单次请求的上限. */
    TOO_MANY_TARGETS,

    /** The targets are not in one directory. zh-CN: 目标不在同一目录中. */
    TARGETS_IN_DIFFERENT_FOLDERS,

    /** A target cannot be read. zh-CN: 目标无法读取. */
    TARGET_UNREADABLE,

    /** The request exceeds the Binder size the host allows. zh-CN: 请求超出宿主允许的 Binder 大小. */
    REQUEST_TOO_LARGE,

    /** Not enough storage for an output transaction. zh-CN: 输出事务所需的存储空间不足. */
    INSUFFICIENT_STORAGE,

    /** The output must be written next to the source, whose directory is not writable. zh-CN: 输出须写在源文件旁, 但其目录不可写. */
    FOLDER_NOT_WRITABLE,

    /** The plugin reported that it could not open the archive. zh-CN: 插件报告无法打开压缩包. */
    ARCHIVE_OPEN_FAILED,

    /** Another operation of the archive session is still running. zh-CN: 压缩包会话的另一项操作尚未结束. */
    ARCHIVE_BUSY,

    /** The archive file was changed, moved or deleted, or cannot be read any more. zh-CN: 压缩包文件已被修改, 移动或删除, 或已无法读取. */
    ARCHIVE_CHANGED,

    /** The archive session is closed: the connection to the plugin was lost. zh-CN: 压缩包会话已关闭: 与插件的连接已断开. */
    ARCHIVE_CONNECTION_LOST,

    /** The archive or the plugin does not support the operation. zh-CN: 压缩包或插件不支持该操作. */
    ARCHIVE_UNSUPPORTED,

    /** A new name for an archive entry is not allowed (`/`, `\`, control characters, `.` or `..`). zh-CN: 压缩包条目的新名称不允许使用. */
    ARCHIVE_INVALID_NAME,

    /**
     * The plugin rejected the request: the name exists or is invalid, or the selected entries are gone.
     * zh-CN: 插件拒绝了请求: 名称已存在或无效, 或所选条目已不存在.
     */
    ARCHIVE_REQUEST_REJECTED,

    /** Writing the archive or the extracted files failed. zh-CN: 写入压缩包或解压出的文件失败. */
    ARCHIVE_WRITE_FAILED,

    /**
     * An item selected for adding to the archive cannot be read or added (a symbolic link, a special file, an invalid or
     * ambiguous name). zh-CN: 选择加入压缩包的项目无法读取或不能加入 (符号链接, 特殊文件, 无效或有歧义的名称).
     */
    ARCHIVE_INPUT_UNREADABLE,

    /** The items selected for adding exceed the count, depth or name limits. zh-CN: 选择加入的项目超出数量, 层级或名称长度上限. */
    ARCHIVE_INPUT_TOO_LARGE,

    /** The items selected for adding changed while they were read. zh-CN: 选择加入的项目在读取时发生了变化. */
    ARCHIVE_INPUT_CHANGED,
}

/** An exception of the Explorer Action launch path that knows its [reason]. zh-CN: 知道自身 [reason] 的文件管理器动作启动链路异常. */
internal interface ExplorerActionFailure {
    val reason: ExplorerActionFailureReason
}

internal class ExplorerActionStateException(
    override val reason: ExplorerActionFailureReason,
    message: String,
) : IllegalStateException(message), ExplorerActionFailure

internal class ExplorerActionArgumentException(
    override val reason: ExplorerActionFailureReason,
    message: String,
) : IllegalArgumentException(message), ExplorerActionFailure

internal class ExplorerActionIOException(
    override val reason: ExplorerActionFailureReason,
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause), ExplorerActionFailure

/** [require] with a [reason]: throws [ExplorerActionArgumentException]. zh-CN: 带 [reason] 的 [require]. */
internal inline fun requireExplorerAction(value: Boolean, reason: ExplorerActionFailureReason, lazyMessage: () -> Any) {
    if (!value) throw ExplorerActionArgumentException(reason, lazyMessage().toString())
}

/** [check] with a [reason]: throws [ExplorerActionStateException]. zh-CN: 带 [reason] 的 [check]. */
internal inline fun checkExplorerAction(value: Boolean, reason: ExplorerActionFailureReason, lazyMessage: () -> Any) {
    if (!value) throw ExplorerActionStateException(reason, lazyMessage().toString())
}

/** [error] with a [reason]: throws [ExplorerActionStateException]. zh-CN: 带 [reason] 的 [error]. */
internal fun explorerActionError(reason: ExplorerActionFailureReason, message: Any): Nothing =
    throw ExplorerActionStateException(reason, message.toString())

/**
 * The reason carried by this throwable or one of its causes, or null for a failure the launch path did not classify.
 * zh-CN: 本异常或其 cause 链上携带的原因; 启动链路没有归类的失败返回 null.
 */
internal fun Throwable.explorerActionFailureReason(): ExplorerActionFailureReason? =
    causes().firstNotNullOfOrNull { error -> (error as? ExplorerActionFailure)?.reason }

/**
 * The reason of a failed operation in an archive session: the reason this throwable or one of its causes carries, else
 * [ExplorerActionFailureReason.ARCHIVE_CONNECTION_LOST] for a failed Binder call to the plugin ([RemoteException], such as
 * a dead plugin process), else null.
 * zh-CN: 压缩包会话中操作失败的原因: 本异常或其 cause 链上携带的原因; 否则, 对插件的 Binder 调用失败 ([RemoteException], 如插件进程已退出)
 * 视为 [ExplorerActionFailureReason.ARCHIVE_CONNECTION_LOST]; 都不是时返回 null.
 */
internal fun Throwable.explorerArchiveFailureReason(): ExplorerActionFailureReason? =
    explorerActionFailureReason()
        ?: ExplorerActionFailureReason.ARCHIVE_CONNECTION_LOST.takeIf { causes().any { it is RemoteException } }

private fun Throwable.causes(): Sequence<Throwable> =
    generateSequence(this) { error -> error.cause?.takeUnless { it === error } }.take(MAX_CAUSE_DEPTH)

private const val MAX_CAUSE_DEPTH = 8
