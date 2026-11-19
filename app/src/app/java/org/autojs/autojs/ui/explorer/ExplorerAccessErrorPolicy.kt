package org.autojs.autojs.ui.explorer

/**
 * The state of the Explorer access error panel (docs/explorer/ROADMAP.md D1 c / D2 / T2), kept free of Android types
 * so the three states and the silent creation can be tested on the JVM.
 *
 * - [State.PERMISSION_REQUIRED]: the working directory in shared storage cannot be read and storage access is
 *   missing; the primary button grants the permission, after which the directory is created (D2).
 * - [State.MISSING]: the directory does not exist; refresh, or choose another access method.
 * - [State.FAILED]: any other failure; restricted Android/data or Android/obb paths get an extra hint.
 *
 * zh-CN: 文件管理器访问错误面板的状态 (docs/explorer/ROADMAP.md D1 c / D2 / T2), 不依赖 Android 类型, 以便在 JVM 上测试三态与静默创建.
 *
 * - [State.PERMISSION_REQUIRED]: 共享存储内的工作目录无法读取且缺少存储权限; 主按钮申请权限, 授权后创建目录 (D2).
 * - [State.MISSING]: 目录不存在; 可刷新或选择其他访问方式.
 * - [State.FAILED]: 其他失败; 受限的 Android/data 或 Android/obb 路径附加提示.
 */
internal object ExplorerAccessErrorPolicy {

    /** First Android level with scoped storage enforced for this app (Android 11, API 30). zh-CN: 本应用强制分区存储的首个 API 级别. */
    const val SCOPED_STORAGE_API = 30

    enum class State { PERMISSION_REQUIRED, MISSING, FAILED }

    /** Why the listing failed; [OTHER] is any exception that is not a directory access failure. zh-CN: 列目录失败的原因. */
    enum class Failure { NOT_FOUND, NOT_DIRECTORY, ACCESS_DENIED, READ_FAILED, OTHER }

    enum class Action { GRANT_PERMISSION, REFRESH, ACCESS_OPTIONS }

    data class Input(
        val failure: Failure,
        /** The page is the stored working directory, strictly inside shared storage and read with standard access. */
        val isWorkingDirectory: Boolean,
        val hasStoragePermission: Boolean,
        /** Android/data or Android/obb (or below), see `ExplorerStorageCatalog.isAndroidRestrictedPath`. */
        val isRestrictedPath: Boolean,
        val apiLevel: Int,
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
                restrictedHint = restricted,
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

    private val PERMISSION_FAILURES = setOf(Failure.NOT_FOUND, Failure.ACCESS_DENIED, Failure.READ_FAILED)
}
