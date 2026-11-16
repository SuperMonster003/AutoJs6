package org.autojs.autojs.core.plugin.center.download

import org.autojs.autojs.core.plugin.center.download.PluginPackageKey.toHex
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * The plugin package store (plugin-center T1, T2, P1.1): one directory per package under [root] (`cacheDir/plugin_dl/`)
 * named by its [PluginPackageKey], holding the finished package [PACKAGE_FILE], the unfinished download [PART_FILE] and
 * [META_FILE]. A finished package appears only by an atomic rename of its `.part`. Keys in use (downloading, verifying,
 * installing) are never deleted by [cleanup], [clear] or [measure]'s clearable part; the lock of this object orders
 * those against [markInUse]. A package whose metadata carries a reinstall plan ([PluginPackageMeta.reinstall]) counts as
 * in use in every process (Q33 B).
 *
 * zh-CN: 插件安装包仓库 (plugin-center T1, T2, P1.1): [root] (`cacheDir/plugin_dl/`) 下每个安装包一个以 [PluginPackageKey] 命名的目录,
 * 内含已完成的安装包 [PACKAGE_FILE], 未完成的下载 [PART_FILE] 与 [META_FILE]. 已完成的安装包只经 `.part` 的原子改名出现. 正在使用 (下载, 校验, 安装)
 * 的键不会被 [cleanup], [clear] 删除, 也不计入 [measure] 的可清理部分; 本对象的锁保证这些操作与 [markInUse] 的先后. 元数据带有重装计划
 * ([PluginPackageMeta.reinstall]) 的安装包在每个进程中都算作使用中 (Q33 B).
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 */
class PluginPackageStore(
    val root: File,
    private val clock: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit = {},
) {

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
    }

    /** The result of [checkSha256Hit]. zh-CN: [checkSha256Hit] 的结果. */
    sealed interface HitCheck {
        data class Hit(val file: File, val sha256: String, val sizeBytes: Long, val millis: Long) : HitCheck
        data class Miss(val reason: String) : HitCheck
    }

    /** Thrown by the hashing loops when the caller gave up. zh-CN: 调用方放弃时由哈希循环抛出. */
    class AbandonedException : IOException("abandoned")

    data class CleanupReport(val decisions: List<PluginPackageRetention.Decision>, val legacyBytes: Long, val freedBytes: Long)

    private val lock = Any()

    /** Key -> number of holders. Guarded by [lock]. zh-CN: 键 -> 持有者数量. 由 [lock] 保护. */
    private val inUse = HashMap<String, Int>()

    fun entryDir(key: String) = File(root, key)

    fun packageFile(key: String) = File(entryDir(key), PACKAGE_FILE)

    fun partFile(key: String) = File(entryDir(key), PART_FILE)

    private fun metaFile(key: String) = File(entryDir(key), META_FILE)

    // ---- in use ----

    fun markInUse(key: String) = synchronized(lock) { inUse[key] = (inUse[key] ?: 0) + 1 }

    fun releaseInUse(key: String) = synchronized(lock) {
        when (val count = inUse[key] ?: 0) {
            0, 1 -> inUse.remove(key)
            else -> inUse[key] = count - 1
        }
        Unit
    }

    /**
     * Whether [key] is held: by a holder in this process, or by a reinstall plan in its metadata (Q33 B).
     * zh-CN: [key] 是否被持有: 本进程中的持有者, 或其元数据中的重装计划 (Q33 B).
     */
    fun isInUse(key: String): Boolean = synchronized(lock) { key in inUse || metaOrNull(key)?.reinstall != null }

    private fun isHeld(entry: EntryInfo): Boolean = entry.key in inUse || entry.meta?.reinstall != null

    inline fun <T> usingKey(key: String, block: () -> T): T {
        markInUse(key)
        try {
            return block()
        } finally {
            releaseInUse(key)
        }
    }

    // ---- metadata ----

    fun readMeta(key: String): MetaState {
        val file = metaFile(key)
        if (!file.isFile) return MetaState.Missing
        return runCatching { PluginPackageMeta.decode(file.readText(Charsets.UTF_8)) }
            .map { meta -> if (meta.key == key && (!PluginPackageKey.isSha256Key(key) || meta.sha256 == key)) MetaState.Present(meta) else MetaState.Damaged }
            .getOrDefault(MetaState.Damaged)
    }

    fun metaOrNull(key: String): PluginPackageMeta? = (readMeta(key) as? MetaState.Present)?.meta

    /** Writes [meta] through a temporary file and a rename. zh-CN: 经临时文件与改名写入 [meta]. */
    fun writeMeta(meta: PluginPackageMeta) {
        val dir = entryDir(meta.key)
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Cannot create $dir")
        val temp = File(dir, "$META_FILE.tmp")
        temp.writeText(meta.encode(), Charsets.UTF_8)
        if (!temp.renameTo(metaFile(meta.key))) {
            // Some file systems do not replace on rename. zh-CN: 部分文件系统改名时不覆盖.
            metaFile(meta.key).delete()
            if (!temp.renameTo(metaFile(meta.key))) throw IOException("Cannot write ${metaFile(meta.key)}")
        }
    }

    /** Applies [transform] to the metadata of [key] when it has readable metadata. zh-CN: 条目有可读元数据时对其应用 [transform]. */
    fun updateMeta(key: String, transform: (PluginPackageMeta) -> PluginPackageMeta): PluginPackageMeta? = synchronized(lock) {
        val meta = metaOrNull(key) ?: return null
        transform(meta).also { runCatching { writeMeta(it) }.onFailure { e -> log("Plugin package store: cannot update $key: $e") } }
    }

    fun touch(key: String) {
        updateMeta(key) { it.copy(lastUsedAt = clock()) }
    }

    /** Records why the last installation of [key] did not finish, or clears it with null (D1). zh-CN: 记录 [key] 上次安装未完成的原因, null 为清除 (D1). */
    fun recordInstallFailure(key: String, reason: String?) {
        updateMeta(key) { it.copy(lastInstallFailure = reason, lastUsedAt = clock()) }
    }

    /**
     * Turns a prefetched entry into a user one once the user asks for its package (T13): prefetched packages are evicted
     * first. zh-CN: 用户请求某个预下载的安装包后将其条目改为用户来源 (T13): 预下载的安装包优先被驱逐.
     */
    fun claimForUser(key: String) = synchronized(lock) {
        val meta = metaOrNull(key) ?: return@synchronized
        if (meta.origin == PluginPackageMeta.Origin.USER) return@synchronized
        runCatching { writeMeta(meta.copy(origin = PluginPackageMeta.Origin.USER)) }.onFailure { e -> log("Plugin package store: cannot update $key: $e") }
        log("Plugin package store: prefetched ${key.take(12)} is now a user package.")
    }

    /**
     * Writes the reinstall plan [plan] into the metadata of [base]'s entry, creating the metadata from [base] when the entry
     * has none yet (the download has not started), or removes the plan with null (Q33 B). False when nothing was written.
     * zh-CN: 把重装计划 [plan] 写入 [base] 所在条目的元数据, 条目尚无元数据 (下载尚未开始) 时以 [base] 创建; [plan] 为 null 时移除计划 (Q33 B).
     * 没有写入任何内容时返回 false.
     */
    fun setReinstallPlan(base: PluginPackageMeta, plan: PluginPackageMeta.ReinstallPlan?): Boolean = synchronized(lock) {
        val key = base.key
        val next = when (val state = readMeta(key)) {
            is MetaState.Present -> if (state.meta.reinstall == plan) return@synchronized false else state.meta.copy(reinstall = plan)
            MetaState.Damaged, MetaState.Missing -> {
                if (plan == null) return@synchronized false
                // As in [prepare]: files without readable metadata did not come from this store version.
                // zh-CN: 与 [prepare] 相同: 没有可读元数据的文件不是本仓库版本写下的.
                if (entryDir(key).exists()) deleteEntryFiles(key)
                base.copy(reinstall = plan, lastUsedAt = clock())
            }
        }
        runCatching { writeMeta(next) }.onFailure { e -> log("Plugin package store: cannot write the reinstall plan of $key: $e") }.isSuccess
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
    fun prepare(request: PluginPackageFetcher.Request): PluginPackageMeta = synchronized(lock) {
        val key = request.key
        val existing = when (val state = readMeta(key)) {
            is MetaState.Present -> state.meta
            MetaState.Damaged -> {
                deleteEntryFiles(key)
                null
            }
            MetaState.Missing -> {
                // Files without metadata did not come from this store version. zh-CN: 没有元数据的文件不是本仓库版本写下的.
                deleteEntryFiles(key)
                null
            }
        }
        val origin = if (existing?.origin == PluginPackageMeta.Origin.USER) PluginPackageMeta.Origin.USER else request.origin
        val meta = (existing ?: PluginPackageMeta(key = key)).copy(
            url = request.url,
            packageName = request.packageName ?: existing?.packageName,
            versionCode = request.versionCode?.takeIf { it > 0 } ?: existing?.versionCode,
            sizeBytes = request.expectedSizeBytes?.takeIf { it > 0 } ?: existing?.sizeBytes,
            sha256 = if (PluginPackageKey.isSha256Key(key)) key else existing?.sha256,
            origin = origin,
            lastUsedAt = clock(),
        )
        writeMeta(meta)
        meta
    }

    // ---- queries ----

    /**
     * A cheap look without hashing, for space estimates: whether [key] has a finished package of [expectedSize] (any size when null).
     * zh-CN: 不计算哈希的快速查看, 用于空间估算: [key] 是否有大小为 [expectedSize] (null 时不限) 的已完成安装包.
     */
    fun hasFinishedPackage(key: String, expectedSize: Long? = null): Boolean {
        val file = packageFile(key)
        return file.isFile && metaOrNull(key) != null && (expectedSize == null || expectedSize <= 0 || file.length() == expectedSize)
    }

    /**
     * The cache check of a package with a known SHA-256 (T2, D12): the finished file exists, has [expectedSize] when given
     * and hashes to its key. A damaged entry and a finished file that fails are deleted; a `.part` stays for resuming.
     * [onProgress] reports hashed bytes; [isAbandoned] stops with [AbandonedException].
     *
     * zh-CN: 已知 SHA-256 安装包的缓存检查 (T2, D12): 已完成的文件存在, 大小等于 [expectedSize] (若给出), 且哈希等于其键. 损坏的条目与未通过检查的
     * 文件被删除; `.part` 保留以便续传. [onProgress] 报告已计算的字节数; [isAbandoned] 为真时以 [AbandonedException] 停止.
     */
    suspend fun checkSha256Hit(
        key: String,
        expectedSize: Long?,
        isAbandoned: () -> Boolean = { false },
        onProgress: suspend (hashed: Long, total: Long) -> Unit = { _, _ -> },
    ): HitCheck {
        require(PluginPackageKey.isSha256Key(key)) { "Not a SHA-256 key: $key" }
        val file = packageFile(key)
        when (readMeta(key)) {
            MetaState.Damaged -> {
                deleteEntryFiles(key)
                return HitCheck.Miss("damaged metadata")
            }
            MetaState.Missing -> {
                if (entryDir(key).exists()) deleteEntryFiles(key)
                return HitCheck.Miss("no entry")
            }
            is MetaState.Present -> Unit
        }
        if (!file.isFile) return HitCheck.Miss("no finished package")
        val length = file.length()
        if (expectedSize != null && expectedSize > 0 && length != expectedSize) {
            file.delete()
            return HitCheck.Miss("size $length instead of $expectedSize")
        }
        val start = clock()
        val actual = sha256Of(file, isAbandoned, onProgress)
        val millis = clock() - start
        if (actual != key) {
            file.delete()
            log("Plugin package store: cached $key hashed to $actual, deleted.")
            return HitCheck.Miss("sha256 mismatch")
        }
        touch(key)
        log("Plugin package store: hit $key ($length B) verified in $millis ms.")
        return HitCheck.Hit(file, actual, length, millis)
    }

    // ---- download support ----

    /**
     * Turns the `.part` of [key] into its finished package: the metadata is written first (completion time, the actual
     * SHA-256 and size), then the `.part` is renamed atomically.
     * zh-CN: 把 [key] 的 `.part` 变为已完成的安装包: 先写元数据 (完成时间, 实际 SHA-256 与大小), 再原子改名 `.part`.
     */
    fun commit(key: String, sha256: String, sizeBytes: Long): File = synchronized(lock) {
        val part = partFile(key)
        val target = packageFile(key)
        val meta = metaOrNull(key) ?: throw IOException("No metadata for $key")
        val now = clock()
        writeMeta(meta.copy(sha256 = sha256, sizeBytes = sizeBytes, completedAt = now, lastUsedAt = now, lastInstallFailure = null))
        if (target.exists() && !target.delete()) throw IOException("Cannot replace $target")
        if (!part.renameTo(target)) throw IOException("Cannot rename $part")
        target
    }

    fun discardPart(key: String) {
        partFile(key).delete()
    }

    fun discardPackage(key: String) {
        packageFile(key).delete()
    }

    /** Updates the validators of the bytes of [key] on disk. zh-CN: 更新 [key] 磁盘上字节的验证头. */
    fun setValidators(key: String, etag: String?, lastModified: String?, sizeBytes: Long?) {
        updateMeta(key) { it.copy(etag = etag, lastModified = lastModified, sizeBytes = sizeBytes?.takeIf { s -> s > 0 } ?: it.sizeBytes) }
    }

    /** Deletes the entry of [key], in use or not (its owner decides, e.g. after a successful installation). zh-CN: 删除 [key] 的条目, 无论是否在用 (由其持有者决定, 例如安装成功后). */
    fun remove(key: String): Long = synchronized(lock) { deleteEntryFiles(key) }

    // ---- listing, retention, measuring ----

    fun entries(): List<EntryInfo> {
        val dirs = root.listFiles()?.filter { it.isDirectory && PluginPackageKey.isValid(it.name) }.orEmpty()
        return dirs.map { dir -> entryInfo(dir.name) }
    }

    /** The entry of [key], null when the store has no directory for it. zh-CN: [key] 的条目, 仓库中没有其目录时为 null. */
    fun entry(key: String): EntryInfo? = if (PluginPackageKey.isValid(key) && entryDir(key).isDirectory) entryInfo(key) else null

    private fun entryInfo(key: String): EntryInfo {
        val pkg = packageFile(key)
        val part = partFile(key)
        val others = entryDir(key).walkTopDown().filter { it.isFile && it != pkg && it != part }.sumOf { it.length() }
        return EntryInfo(
            key = key,
            meta = metaOrNull(key),
            packageBytes = if (pkg.isFile) pkg.length() else 0L,
            partBytes = if (part.isFile) part.length() else 0L,
            otherBytes = others,
            packageModified = if (pkg.isFile) pkg.lastModified().coerceAtLeast(1L) else 0L,
            partModified = if (part.isFile) part.lastModified().coerceAtLeast(1L) else 0L,
        )
    }

    /**
     * Files and directories in [root] that are not entries: the flat `<name>.apk` downloads of earlier versions (T1) and
     * anything else unknown.
     * zh-CN: [root] 中不属于条目的文件与目录: 早期版本平铺的 `<文件名>.apk` 下载 (T1) 及其他未知内容.
     */
    fun foreignFiles(): List<File> = root.listFiles()?.filter { !(it.isDirectory && PluginPackageKey.isValid(it.name)) }.orEmpty()

    /**
     * Applies [PluginPackageRetention] and deletes the files of the old layout.
     * zh-CN: 执行 [PluginPackageRetention] 并删除旧布局的文件.
     */
    fun cleanup(
        installedVersionCode: (String) -> Long?,
        newestIndexVersionCode: (String) -> Long?,
        limits: PluginPackageRetention.Limits = PluginPackageRetention.Limits(),
    ): CleanupReport = synchronized(lock) {
        val now = clock()
        val legacy = foreignFiles().sumOf { deleteRecursively(it) }
        val entries = entries()
        val planned = entries.filter { it.meta?.reinstall != null }.mapTo(HashSet()) { it.key }
        val decisions = PluginPackageRetention.plan(entries, now, { it in inUse || it in planned }, installedVersionCode, newestIndexVersionCode, limits)
        var freed = legacy
        for (decision in decisions) {
            freed += if (decision.partOnly) deleteRecursively(partFile(decision.key)) else deleteEntryFiles(decision.key)
        }
        if (decisions.isNotEmpty() || legacy > 0) {
            log("Plugin package store cleanup: legacy=$legacy B, " + decisions.joinToString { "${it.key.take(12)}:${it.reason}${if (it.partOnly) "(part)" else ""}" } + ", freed=$freed B.")
        }
        CleanupReport(decisions, legacy, freed)
    }

    /**
     * The usage of the store: what [clear] would free, and what it keeps because it is in use or was used within [keepRecentMillis].
     * zh-CN: 仓库的占用: [clear] 能释放的字节, 以及因正在使用或在 [keepRecentMillis] 内用过而保留的字节.
     */
    fun measure(keepRecentMillis: Long): Pair<Long, Long> = synchronized(lock) {
        val now = clock()
        var clearable = foreignFiles().sumOf { sizeOf(it) }
        var kept = 0L
        for (entry in entries()) {
            if (isProtected(entry, now, keepRecentMillis)) kept += entry.totalBytes else clearable += entry.totalBytes
        }
        clearable to kept
    }

    /** Deletes everything that [measure] counts as clearable. Returns the freed bytes. zh-CN: 删除 [measure] 计为可清理的全部内容. 返回释放的字节数. */
    fun clear(keepRecentMillis: Long): Long = synchronized(lock) {
        val now = clock()
        var freed = foreignFiles().sumOf { deleteRecursively(it) }
        for (entry in entries()) {
            if (!isProtected(entry, now, keepRecentMillis)) freed += deleteEntryFiles(entry.key)
        }
        freed
    }

    private fun isProtected(entry: EntryInfo, now: Long, keepRecentMillis: Long) =
        isHeld(entry) || now - entry.lastUsedAt < keepRecentMillis

    private fun deleteEntryFiles(key: String): Long = deleteRecursively(entryDir(key))

    private fun deleteRecursively(file: File): Long {
        if (!file.exists()) return 0L
        var freed = 0L
        file.walkBottomUp().forEach { f ->
            val length = if (f.isFile) f.length() else 0L
            if (f.delete()) freed += length
        }
        return freed
    }

    private fun sizeOf(file: File): Long = if (file.isFile) file.length() else file.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    companion object {

        const val PACKAGE_FILE = "package.apk"
        const val PART_FILE = "package.apk.part"
        const val META_FILE = "meta.json"

        private const val HASH_BUFFER_BYTES = 256 * 1024
        private const val PROGRESS_INTERVAL_MILLIS = 80L

        /**
         * The SHA-256 of [file], or of its first [length] bytes into [digest] when given.
         * zh-CN: [file] 的 SHA-256; 给出 [digest] 时把前 [length] 个字节计入其中.
         */
        suspend fun sha256Of(
            file: File,
            isAbandoned: () -> Boolean = { false },
            onProgress: suspend (hashed: Long, total: Long) -> Unit = { _, _ -> },
        ): String {
            val digest = MessageDigest.getInstance("SHA-256")
            digestInto(digest, file, file.length(), isAbandoned, onProgress)
            return digest.digest().toHex()
        }

        suspend fun digestInto(
            digest: MessageDigest,
            file: File,
            length: Long,
            isAbandoned: () -> Boolean = { false },
            onProgress: suspend (hashed: Long, total: Long) -> Unit = { _, _ -> },
        ) {
            val buffer = ByteArray(HASH_BUFFER_BYTES)
            var done = 0L
            var lastReport = 0L
            onProgress(0L, length)
            file.inputStream().use { input ->
                while (done < length) {
                    if (isAbandoned()) throw AbandonedException()
                    val read = input.read(buffer, 0, minOf(buffer.size.toLong(), length - done).toInt())
                    if (read < 0) throw IOException("$file ended after $done of $length bytes")
                    digest.update(buffer, 0, read)
                    done += read
                    val now = System.currentTimeMillis()
                    if (now - lastReport >= PROGRESS_INTERVAL_MILLIS) {
                        onProgress(done, length)
                        lastReport = now
                    }
                }
            }
            onProgress(done, length)
        }

    }

}
