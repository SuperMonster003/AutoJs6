package org.autojs.autojs.ui.explorer

/**
 * The state of the Explorer access error panel (docs/explorer/ROADMAP.md D1 c / D2 / T2), kept free of Android types
 * so the three states and the silent creation can be tested on the JVM.
 *
 * - [State.PERMISSION_REQUIRED]: the working directory in shared storage cannot be read and storage access is
 *   missing; the primary button grants the permission, after which the directory is created (D2).
 * - [State.MISSING]: the directory does not exist; refresh, or choose another access method.
 * - [State.FAILED]: any other failure; restricted Android/data or Android/obb paths get an extra hint.
 * - [State.ARCHIVE_FAILED]: a folder in an archive a plugin opened cannot be listed (3-Tally Sheet Q287 (a)); the panel
 *   names the location in the archive and the cause instead of the synthetic path and the English message, and offers to
 *   open the archive again or to go back.
 *
 * zh-CN: 文件管理器访问错误面板的状态 (docs/explorer/ROADMAP.md D1 c / D2 / T2), 不依赖 Android 类型, 以便在 JVM 上测试三态与静默创建.
 *
 * - [State.PERMISSION_REQUIRED]: 共享存储内的工作目录无法读取且缺少存储权限; 主按钮申请权限, 授权后创建目录 (D2).
 * - [State.MISSING]: 目录不存在; 可刷新或选择其他访问方式.
 * - [State.FAILED]: 其他失败; 受限的 Android/data 或 Android/obb 路径附加提示.
 * - [State.ARCHIVE_FAILED]: 插件打开的压缩包中的文件夹无法列出 (3-Tally Sheet Q287 (a)); 面板显示压缩包内的位置与原因, 不再显示合成路径与英文信息,
 *   并提供重新打开压缩包与返回两个按钮.
 *
 * Modified by Claude (Opus 5.5) on Nov 22, 2026.
 */
internal object ExplorerAccessErrorPolicy {

    /** First Android level with scoped storage enforced for this app (Android 11, API 30). zh-CN: 本应用强制分区存储的首个 API 级别. */
    const val SCOPED_STORAGE_API = 30

    enum class State { PERMISSION_REQUIRED, MISSING, FAILED, ARCHIVE_FAILED }

    /** Why the listing failed; [OTHER] is any exception that is not a directory access failure. zh-CN: 列目录失败的原因. */
    enum class Failure { NOT_FOUND, NOT_DIRECTORY, ACCESS_DENIED, READ_FAILED, OTHER }

    enum class Action {
        GRANT_PERMISSION,
        REFRESH,
        ACCESS_OPTIONS,

        /** Opens the archive of the page again and returns to the same folder (Q287 (a)). zh-CN: 重新打开页面所在的压缩包并回到同一文件夹. */
        REOPEN_ARCHIVE,

        /** Same as the Back key: the folder above, or out of the archive at its root. zh-CN: 与返回键相同: 回上一级, 在压缩包根目录时离开压缩包. */
        GO_BACK,
    }

    data class Input(
        val failure: Failure,
        /** The page is the stored working directory, strictly inside shared storage and read with standard access. */
        val isWorkingDirectory: Boolean,
        val hasStoragePermission: Boolean,
        /** Android/data or Android/obb (or below), see `ExplorerStorageCatalog.isAndroidRestrictedPath`. */
        val isRestrictedPath: Boolean,
        val apiLevel: Int,
        /** The page is a folder in an archive session a plugin opened (Q287 (a)). zh-CN: 页面是插件打开的压缩包会话中的文件夹. */
        val isArchivePage: Boolean = false,
        /**
         * Shizuku or Root read the page, so its failure (a refused request, for instance) is the reason, and the advice to
         * use them is of no help (docs/multi-column/ROADMAP.md P10.2).
         * zh-CN: 页面由 Shizuku 或 Root 读取, 因此其失败 (例如请求被拒绝) 就是原因, 改用它们的建议没有帮助 (docs/multi-column/ROADMAP.md P10.2).
         */
        val isPrivileged: Boolean = false,
    )

    data class Panel(
        val state: State,
        /** Android 10 and below ask for the legacy storage permissions, so the text names them (appendix B Q5 (a)). */
        val legacyStoragePermission: Boolean,
        val restrictedHint: Boolean,
        /** The exception message is shown for failures that are not directory access failures. */
        val showErrorDetail: Boolean,
        val primary: Action,
        val secondary: Action,
    )

    fun resolve(input: Input): Panel {
        val restricted = input.isRestrictedPath && input.apiLevel >= SCOPED_STORAGE_API
        val permissionRequired = input.isWorkingDirectory && !input.hasStoragePermission && !restricted &&
            input.failure in PERMISSION_FAILURES
        return when {
            // The access methods and the storage permission do not apply inside an archive, whose folders the plugin lists.
            // zh-CN: 访问方式与存储权限不适用于压缩包内部, 压缩包中的文件夹由插件列出.
            input.isArchivePage -> Panel(
                state = State.ARCHIVE_FAILED,
                legacyStoragePermission = false,
                restrictedHint = false,
                showErrorDetail = false,
                primary = Action.REOPEN_ARCHIVE,
                secondary = Action.GO_BACK,
            )
            permissionRequired -> Panel(
                state = State.PERMISSION_REQUIRED,
                legacyStoragePermission = input.apiLevel < SCOPED_STORAGE_API,
                restrictedHint = false,
                showErrorDetail = false,
                primary = Action.GRANT_PERMISSION,
                secondary = Action.ACCESS_OPTIONS,
            )
            input.failure == Failure.NOT_FOUND -> Panel(
                state = State.MISSING,
                legacyStoragePermission = false,
                restrictedHint = false,
                showErrorDetail = false,
                primary = Action.REFRESH,
                secondary = Action.ACCESS_OPTIONS,
            )
            else -> Panel(
                state = State.FAILED,
                legacyStoragePermission = false,
                restrictedHint = restricted && !input.isPrivileged,
                showErrorDetail = input.failure == Failure.OTHER,
                primary = Action.ACCESS_OPTIONS,
                secondary = Action.REFRESH,
            )
        }
    }

    /**
     * D1 c: a missing working directory is created silently and the page refreshed instead of showing a panel, once
     * per page and attempt, so a failed creation falls back to the [State.MISSING] panel instead of looping.
     *
     * zh-CN: D1 c: 工作目录缺失且有权限时静默创建并刷新, 不显示面板; 每个页面每次尝试一次, 创建失败时回落到
     * [State.MISSING] 面板而不是循环.
     */
    fun shouldCreateSilently(failure: Failure, isWorkingDirectory: Boolean, hasStoragePermission: Boolean, alreadyAttempted: Boolean) =
        failure == Failure.NOT_FOUND && isWorkingDirectory && hasStoragePermission && !alreadyAttempted

    /**
     * The location of a folder in an archive for the panel: the display name of the archive followed by the names of the
     * folders down to it, joined with `/` (the synthetic `archive-session://` path is not shown).
     * zh-CN: 面板中压缩包内文件夹的位置: 压缩包的显示名后接到该文件夹为止的各级文件夹名, 以 `/` 连接 (不显示合成的 `archive-session://` 路径).
     */
    fun archiveLocation(archiveName: String, folderNames: List<String>): String =
        (listOf(archiveName) + folderNames).joinToString("/")

    private val PERMISSION_FAILURES = setOf(Failure.NOT_FOUND, Failure.ACCESS_DENIED, Failure.READ_FAILED)
}
