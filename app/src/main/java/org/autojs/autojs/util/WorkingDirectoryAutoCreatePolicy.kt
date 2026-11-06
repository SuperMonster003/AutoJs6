package org.autojs.autojs.util

/**
 * Decides whether the stored working directory may be created automatically (docs/explorer/ROADMAP.md D1 / T1) and
 * runs the creation through injected functions, so the decision can be tested without a device. Only a directory
 * strictly inside shared storage is created, only with storage access granted, and never the storage root itself.
 *
 * zh-CN: 判定存储的工作目录能否自动创建 (docs/explorer/ROADMAP.md D1 / T1), 并通过注入的函数执行创建, 以便脱离设备测试.
 * 只创建严格位于共享存储内的目录, 只在已授予存储权限时创建, 从不创建共享存储根目录本身.
 */
object WorkingDirectoryAutoCreatePolicy {

    enum class Outcome {

        /** The directory was missing and has been created. zh-CN: 目录原先缺失, 已创建. */
        CREATED,

        /** The directory exists already. zh-CN: 目录已存在. */
        ALREADY_EXISTS,

        /** The path is not strictly inside shared storage (or leaves it with `..`). zh-CN: 路径不严格位于共享存储内 (或经 `..` 离开). */
        NOT_IN_SHARED_STORAGE,

        /** Storage access (all files access, or the legacy storage permissions) is missing. zh-CN: 缺少存储权限. */
        NO_PERMISSION,

        /** Creating the directory failed; the caller only logs it. zh-CN: 创建失败; 调用方只记日志. */
        FAILED,
    }

    /**
     * Runs the decision for the decoded absolute [path]: [isDirectory] and [mkdirs] are only called when the path is
     * inside [storageRoot], and [mkdirs] only with [hasPermission].
     *
     * zh-CN: 对解码后的绝对路径 [path] 执行判定: 仅当路径位于 [storageRoot] 内时调用 [isDirectory] 与 [mkdirs], 且仅在
     * [hasPermission] 时调用 [mkdirs].
     */
    fun apply(
        path: String,
        storageRoot: String,
        hasPermission: Boolean,
        isDirectory: (String) -> Boolean,
        mkdirs: (String) -> Boolean,
    ): Outcome {
        val target = creatableTarget(path, storageRoot) ?: return Outcome.NOT_IN_SHARED_STORAGE
        if (isDirectory(target)) return Outcome.ALREADY_EXISTS
        if (!hasPermission) return Outcome.NO_PERMISSION
        val created = runCatching { mkdirs(target) }.getOrDefault(false)
        return if (created || runCatching { isDirectory(target) }.getOrDefault(false)) Outcome.CREATED else Outcome.FAILED
    }

    /**
     * The lexically normalized [path] when it lies strictly inside [storageRoot], otherwise null.
     *
     * zh-CN: [path] 严格位于 [storageRoot] 内时返回按字面规范化后的路径, 否则返回 null.
     */
    fun creatableTarget(path: String, storageRoot: String): String? {
        val normalized = normalize(path) ?: return null
        val root = normalize(storageRoot) ?: return null
        if (normalized == root) return null
        return normalized.takeIf { WorkingDirectoryPathPolicy.isWithinStorage(it, root) }
    }

    /** Collapses repeated slashes, `.` and `..` without touching the disk; null for a relative path or one above `/`. */
    internal fun normalize(path: String): String? {
        if (!path.startsWith('/') || '\u0000' in path) return null
        val segments = ArrayDeque<String>()
        for (segment in path.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> segments.removeLastOrNull() ?: return null
                else -> segments.addLast(segment)
            }
        }
        return segments.joinToString("/", prefix = "/")
    }
}
