package org.autojs.autojs.core.plugin.explorer

// Why an Explorer Action could not start (3-Tally Sheet Q254 (a)): the launch path keeps its exception types and English
// messages (logs and tests read them), and the host explorer shows a text in the interface language chosen by the reason
// (ExplorerActionFailureText in the app flavor).
// zh-CN: 文件管理器动作无法启动的原因 (3-Tally Sheet Q254 (a)): 启动链路的异常类型与英文 message 保持不变 (日志与测试读取它们),
// 宿主文件管理器按原因显示界面语言的文字 (app 风味的 ExplorerActionFailureText).
//
// Created by Claude (Opus 5.5) on Nov 21, 2026.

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
    generateSequence(this) { error -> error.cause?.takeUnless { it === error } }
        .take(MAX_CAUSE_DEPTH)
        .firstNotNullOfOrNull { error -> (error as? ExplorerActionFailure)?.reason }

private const val MAX_CAUSE_DEPTH = 8
