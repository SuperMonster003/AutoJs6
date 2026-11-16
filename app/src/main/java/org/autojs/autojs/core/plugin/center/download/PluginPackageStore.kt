package org.autojs.autojs.core.plugin.center.download

import org.autojs.plugin.downloadkit.DownloadMeta
import org.autojs.plugin.downloadkit.DownloadStore
import java.io.File
import java.security.MessageDigest

/**
 * The plugin package store (plugin-center T1, T2, P1.1): one directory per package under [root] (`cacheDir/plugin_dl/`)
 * named by its [PluginPackageKey], holding the finished package [PACKAGE_FILE], the unfinished download [PART_FILE] and
 * [META_FILE]. A finished package appears only by an atomic rename of its `.part`. Keys in use (downloading, verifying,
 * installing) are never deleted by [cleanup], [clear] or [measure]'s clearable part; the lock of the store orders those
 * against [markInUse]. A package whose metadata carries a reinstall plan ([PluginPackageMeta.reinstall]) counts as in use
 * in every process (Q33 B).
 *
 * Since plugin-center P10.1 (T18) it is a thin layer over the [DownloadStore] of the shared download kit ([core]): the
 * plugin fields of the metadata are extras of [DownloadMeta], the plugin rules (INSTALLED, SUPERSEDED) are a
 * [org.autojs.plugin.downloadkit.DownloadRetention.Rule], and the behaviour is that of P1.
 *
 * zh-CN: 插件安装包仓库 (plugin-center T1, T2, P1.1): [root] (`cacheDir/plugin_dl/`) 下每个安装包一个以 [PluginPackageKey] 命名的目录,
 * 内含已完成的安装包 [PACKAGE_FILE], 未完成的下载 [PART_FILE] 与 [META_FILE]. 已完成的安装包只经 `.part` 的原子改名出现. 正在使用 (下载, 校验, 安装)
 * 的键不会被 [cleanup], [clear] 删除, 也不计入 [measure] 的可清理部分; 仓库的锁保证这些操作与 [markInUse] 的先后. 元数据带有重装计划
 * ([PluginPackageMeta.reinstall]) 的安装包在每个进程中都算作使用中 (Q33 B). plugin-center P10.1 (T18) 起它是共用下载库 [DownloadStore] ([core]) 之上的
 * 薄封装: 元数据的插件字段是 [DownloadMeta] 的 extras, 插件规则 (INSTALLED, SUPERSEDED) 是一条保留规则, 行为与 P1 相同.
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 * Modified by Claude (Opus 5.5) as of Nov 16, 2026.
 */
class PluginPackageStore(
    val root: File,
    private val clock: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit = {},
) {

    /** The store of the shared download kit underneath. zh-CN: 底层的共用下载库仓库. */
    val core = DownloadStore(root, PACKAGE_FILE, clock, log, PluginMetaPolicy, LOG_NAME)

    /** The state of the `meta.json` of an entry. zh-CN: 条目 `meta.json` 的状态. */
    sealed interface MetaState {
        data object Missing : MetaState
        data object Damaged : MetaState
        data class Present(val meta: PluginPackageMeta) : MetaState
    }

    /** One entry as found on disk. zh-CN: 磁盘上找到的一个条目. */
    data class EntryInfo(
        val key: String,
        /** Null for a damaged entry: no readable `meta.json`. zh-CN: 损坏的条目 (没有可读的 `meta.json`) 为 null. */
        val meta: PluginPackageMeta?,
        val packageBytes: Long,
        val partBytes: Long,
        val otherBytes: Long = 0L,
        val packageModified: Long = 0L,
        val partModified: Long = 0L,
    ) {
        val hasPackage: Boolean get() = packageModified > 0L
        val hasPart: Boolean get() = partModified > 0L
        val totalBytes: Long get() = packageBytes + partBytes + otherBytes

        /** The last use from the metadata, otherwise the last change of the files. zh-CN: 元数据中的最近使用时间, 否则为文件的最近修改时间. */
        val lastUsedAt: Long get() = meta?.lastUsedAt?.takeIf { it > 0L } ?: maxOf(packageModified, partModified)

        internal fun toCore() = DownloadStore.EntryInfo(key, meta?.toDownloadMeta(), packageBytes, partBytes, otherBytes, packageModified, partModified)

        internal companion object {
            fun of(entry: DownloadStore.EntryInfo) = EntryInfo(
                entry.key, entry.meta?.let(PluginPackageMeta::from), entry.fileBytes, entry.partBytes, entry.otherBytes, entry.fileModified, entry.partModified,
            )
        }
    }

    /** The result of [checkSha256Hit]. zh-CN: [checkSha256Hit] 的结果. */
    sealed interface HitCheck {
        data class Hit(val file: File, val sha256: String, val sizeBytes: Long, val millis: Long) : HitCheck
        data class Miss(val reason: String) : HitCheck
    }

    data class CleanupReport(val decisions: List<PluginPackageRetention.Decision>, val legacyBytes: Long, val freedBytes: Long)

    /**
     * The plugin fields of the metadata (T18): readable plugin fields, a reinstall plan holds the package (Q33 B), and a
     * finished download clears the last install failure.
     * zh-CN: 元数据的插件字段 (T18): 插件字段须可读, 重装计划持有安装包 (Q33 B), 下载完成时清除上次安装失败.
     */
    private object PluginMetaPolicy : DownloadStore.MetaPolicy {
        override fun accepts(meta: DownloadMeta): Boolean = runCatching { PluginPackageMeta.from(meta) }.isSuccess
        override fun holds(meta: DownloadMeta): Boolean = meta.extras[PluginPackageMeta.REINSTALL] != null
        override fun onCommit(meta: DownloadMeta): DownloadMeta = meta.withExtra(PluginPackageMeta.LAST_INSTALL_FAILURE, null)
    }

    fun entryDir(key: String) = core.entryDir(key)

    fun packageFile(key: String) = core.file(key)

    fun partFile(key: String) = core.partFile(key)

    // ---- in use ----

    fun markInUse(key: String) = core.markInUse(key)

    fun releaseInUse(key: String) = core.releaseInUse(key)

    /**
     * Whether [key] is held: by a holder in this process, or by a reinstall plan in its metadata (Q33 B).
     * zh-CN: [key] 是否被持有: 本进程中的持有者, 或其元数据中的重装计划 (Q33 B).
     */
    fun isInUse(key: String): Boolean = core.isInUse(key)

    inline fun <T> usingKey(key: String, block: () -> T): T {
        markInUse(key)
        try {
            return block()
        } finally {
            releaseInUse(key)
        }
    }

    // ---- metadata ----

    fun readMeta(key: String): MetaState = when (val state = core.readMeta(key)) {
        DownloadStore.MetaState.Missing -> MetaState.Missing
        DownloadStore.MetaState.Damaged -> MetaState.Damaged
        is DownloadStore.MetaState.Present -> runCatching { MetaState.Present(PluginPackageMeta.from(state.meta)) }.getOrDefault(MetaState.Damaged)
    }

    fun metaOrNull(key: String): PluginPackageMeta? = (readMeta(key) as? MetaState.Present)?.meta

    /** Writes [meta] through a temporary file and a rename, keeping members it does not know. zh-CN: 经临时文件与改名写入 [meta], 保留它不认识的成员. */
    fun writeMeta(meta: PluginPackageMeta) = core.locked {
        core.writeMeta(meta.toDownloadMeta(core.metaOrNull(meta.key)))
    }

    /** Applies [transform] to the metadata of [key] when it has readable metadata. zh-CN: 条目有可读元数据时对其应用 [transform]. */
    fun updateMeta(key: String, transform: (PluginPackageMeta) -> PluginPackageMeta): PluginPackageMeta? {
        var result: PluginPackageMeta? = null
        core.updateMeta(key) { base -> transform(PluginPackageMeta.from(base)).also { result = it }.toDownloadMeta(base) }
        return result
    }

    fun touch(key: String) = core.touch(key)

    /** Records why the last installation of [key] did not finish, or clears it with null (D1). zh-CN: 记录 [key] 上次安装未完成的原因, null 为清除 (D1). */
    fun recordInstallFailure(key: String, reason: String?) {
        updateMeta(key) { it.copy(lastInstallFailure = reason, lastUsedAt = clock()) }
    }

    /**
     * Turns a prefetched entry into a user one once the user asks for its package (T13): prefetched packages are evicted
     * first. zh-CN: 用户请求某个预下载的安装包后将其条目改为用户来源 (T13): 预下载的安装包优先被驱逐.
     */
    fun claimForUser(key: String) = core.claimForUser(key)

    /**
     * Writes the reinstall plan [plan] into the metadata of [base]'s entry, creating the metadata from [base] when the entry
     * has none yet (the download has not started), or removes the plan with null (Q33 B). False when nothing was written.
     * zh-CN: 把重装计划 [plan] 写入 [base] 所在条目的元数据, 条目尚无元数据 (下载尚未开始) 时以 [base] 创建; [plan] 为 null 时移除计划 (Q33 B).
     * 没有写入任何内容时返回 false.
     */
    fun setReinstallPlan(base: PluginPackageMeta, plan: PluginPackageMeta.ReinstallPlan?): Boolean = core.locked {
        val key = base.key
        val existing = core.readMeta(key)
        val next = when (val state = readMeta(key)) {
            is MetaState.Present -> if (state.meta.reinstall == plan) return@locked false else state.meta.copy(reinstall = plan).toDownloadMeta((existing as DownloadStore.MetaState.Present).meta)
            MetaState.Damaged, MetaState.Missing -> {
                if (plan == null) return@locked false
                // As in [prepare]: files without readable metadata did not come from this store version.
                // zh-CN: 与 [prepare] 相同: 没有可读元数据的文件不是本仓库版本写下的.
                if (entryDir(key).exists()) core.remove(key)
                base.copy(reinstall = plan, lastUsedAt = clock()).toDownloadMeta()
            }
        }
        runCatching { core.writeMeta(next) }.onFailure { e -> log("$LOG_NAME: cannot write the reinstall plan of $key: $e") }.isSuccess
    }

    /** The metadata of the entries that carry a reinstall plan (Q33 B). zh-CN: 带有重装计划的条目的元数据 (Q33 B). */
    fun reinstallPlans(): List<PluginPackageMeta> = entries().mapNotNull { entry -> entry.meta?.takeIf { it.reinstall != null } }

    /** Adds what the package itself says to a URL package, for the retention rules. zh-CN: 为 URL 安装包补上包自身的信息, 供保留规则使用. */
    fun annotate(key: String, packageName: String?, versionCode: Long?) {
        if (packageName == null) return
        updateMeta(key) { it.copy(packageName = it.packageName ?: packageName, versionCode = it.versionCode ?: versionCode?.takeIf { v -> v > 0 }) }
    }

    /**
     * Creates or completes the metadata of [request] before a download writes into its entry. The facts of the request win over
     * stored ones, except that a user download turns a prefetched entry into a user one and never the other way round.
     * zh-CN: 下载写入条目之前创建或补全 [request] 的元数据. 以请求的信息为准, 但用户下载会把预下载的条目改为用户来源, 反之不会.
     */
    fun prepare(request: PluginPackageFetcher.Request): PluginPackageMeta = PluginPackageMeta.from(core.prepare(request.toCore()))

    // ---- queries ----

    /**
     * A cheap look without hashing, for space estimates: whether [key] has a finished package of [expectedSize] (any size when null).
     * zh-CN: 不计算哈希的快速查看, 用于空间估算: [key] 是否有大小为 [expectedSize] (null 时不限) 的已完成安装包.
     */
    fun hasFinishedPackage(key: String, expectedSize: Long? = null): Boolean = core.hasFinishedFile(key, expectedSize)

    /**
     * The cache check of a package with a known SHA-256 (T2, D12): the finished file exists, has [expectedSize] when given
     * and hashes to its key. A damaged entry and a finished file that fails are deleted; a `.part` stays for resuming.
     * [onProgress] reports hashed bytes; [isAbandoned] stops with [DownloadStore.AbandonedException].
     *
     * zh-CN: 已知 SHA-256 安装包的缓存检查 (T2, D12): 已完成的文件存在, 大小等于 [expectedSize] (若给出), 且哈希等于其键. 损坏的条目与未通过检查的
     * 文件被删除; `.part` 保留以便续传. [onProgress] 报告已计算的字节数; [isAbandoned] 为真时以 [DownloadStore.AbandonedException] 停止.
     */
    suspend fun checkSha256Hit(
        key: String,
        expectedSize: Long?,
        isAbandoned: () -> Boolean = { false },
        onProgress: suspend (hashed: Long, total: Long) -> Unit = { _, _ -> },
    ): HitCheck = when (val hit = core.checkSha256Hit(key, expectedSize, isAbandoned, onProgress)) {
        is DownloadStore.HitCheck.Hit -> HitCheck.Hit(hit.file, hit.sha256, hit.sizeBytes, hit.millis)
        is DownloadStore.HitCheck.Miss -> HitCheck.Miss(hit.reason)
    }

    // ---- download support ----

    /**
     * Turns the `.part` of [key] into its finished package: the metadata is written first (completion time, the actual
     * SHA-256 and size, no last install failure), then the `.part` is renamed atomically.
     * zh-CN: 把 [key] 的 `.part` 变为已完成的安装包: 先写元数据 (完成时间, 实际 SHA-256 与大小, 清除上次安装失败), 再原子改名 `.part`.
     */
    fun commit(key: String, sha256: String, sizeBytes: Long): File = core.commit(key, sha256, sizeBytes)

    fun discardPart(key: String) = core.discardPart(key)

    fun discardPackage(key: String) = core.discardFile(key)

    /** Updates the validators of the bytes of [key] on disk. zh-CN: 更新 [key] 磁盘上字节的验证头. */
    fun setValidators(key: String, etag: String?, lastModified: String?, sizeBytes: Long?) {
        core.updateMeta(key) { it.copy(etag = etag, lastModified = lastModified, sizeBytes = sizeBytes?.takeIf { s -> s > 0 } ?: it.sizeBytes) }
    }

    /** Deletes the entry of [key], in use or not (its owner decides, e.g. after a successful installation). zh-CN: 删除 [key] 的条目, 无论是否在用 (由其持有者决定, 例如安装成功后). */
    fun remove(key: String): Long = core.remove(key)

    // ---- listing, retention, measuring ----

    fun entries(): List<EntryInfo> = core.entries().map(EntryInfo::of)

    /** The entry of [key], null when the store has no directory for it. zh-CN: [key] 的条目, 仓库中没有其目录时为 null. */
    fun entry(key: String): EntryInfo? = core.entry(key)?.let(EntryInfo::of)

    /**
     * Files and directories in [root] that are not entries: the flat `<name>.apk` downloads of earlier versions (T1) and
     * anything else unknown.
     * zh-CN: [root] 中不属于条目的文件与目录: 早期版本平铺的 `<文件名>.apk` 下载 (T1) 及其他未知内容.
     */
    fun foreignFiles(): List<File> = core.foreignFiles()

    /**
     * Applies [PluginPackageRetention] and deletes the files of the old layout.
     * zh-CN: 执行 [PluginPackageRetention] 并删除旧布局的文件.
     */
    fun cleanup(
        installedVersionCode: (String) -> Long?,
        newestIndexVersionCode: (String) -> Long?,
        limits: PluginPackageRetention.Limits = PluginPackageRetention.Limits(),
    ): CleanupReport {
        val report = core.cleanup(limits.toCore(), PluginPackageRetention.rule(installedVersionCode, newestIndexVersionCode))
        return CleanupReport(report.decisions.map(PluginPackageRetention::decisionOf), report.foreignBytes, report.freedBytes)
    }

    /**
     * The usage of the store: what [clear] would free, and what it keeps because it is in use or was used within [keepRecentMillis].
     * zh-CN: 仓库的占用: [clear] 能释放的字节, 以及因正在使用或在 [keepRecentMillis] 内用过而保留的字节.
     */
    fun measure(keepRecentMillis: Long): Pair<Long, Long> = core.measure(keepRecentMillis)

    /** Deletes everything that [measure] counts as clearable. Returns the freed bytes. zh-CN: 删除 [measure] 计为可清理的全部内容. 返回释放的字节数. */
    fun clear(keepRecentMillis: Long): Long = core.clear(keepRecentMillis)

    companion object {

        const val PACKAGE_FILE = "package.apk"
        const val PART_FILE = PACKAGE_FILE + DownloadStore.PART_SUFFIX
        const val META_FILE = DownloadStore.META_FILE

        /** The start of the log messages; the device tools match them (tools/plugin-center). zh-CN: 日志消息的开头; 设备工具按它匹配 (tools/plugin-center). */
        internal const val LOG_NAME = "Plugin package store"

        /** The SHA-256 of [file]. zh-CN: [file] 的 SHA-256. */
        suspend fun sha256Of(
            file: File,
            isAbandoned: () -> Boolean = { false },
            onProgress: suspend (hashed: Long, total: Long) -> Unit = { _, _ -> },
        ): String = DownloadStore.sha256Of(file, isAbandoned, onProgress)

        /** Adds the first [length] bytes of [file] to [digest]. zh-CN: 把 [file] 的前 [length] 个字节计入 [digest]. */
        suspend fun digestInto(
            digest: MessageDigest,
            file: File,
            length: Long,
            isAbandoned: () -> Boolean = { false },
            onProgress: suspend (hashed: Long, total: Long) -> Unit = { _, _ -> },
        ) = DownloadStore.digestInto(digest, file, length, isAbandoned, onProgress)

    }

}
