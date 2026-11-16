package org.autojs.plugin.downloadkit

import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * A store of verified downloads (plugin-center T1, T2, P1.1, T18, T20): one directory per file under [root], named by its
 * [DownloadKey], holding the finished file [fileName], the unfinished download `<fileName>.part` ([PART_SUFFIX]) and
 * [META_FILE]. A finished file appears only by an atomic rename of its `.part`. Keys in use (downloading, verifying, or
 * held by the caller with [markInUse]) are never deleted by [cleanup], [clear] or [measure]'s clearable part; the lock of
 * this object orders those against [markInUse]. The caller decides the root and the retention rules (T20): each kind of
 * download uses its own root, and two stores on different roots never touch each other's files.
 *
 * [policy] lets the caller check its own metadata fields, hold entries across processes through their metadata (Plugin
 * Center: a planned reinstall), and adjust the metadata of a finished download. [logName] starts the log messages.
 *
 * zh-CN: 已校验下载的仓库 (plugin-center T1, T2, P1.1, T18, T20): [root] 下每个文件一个以 [DownloadKey] 命名的目录, 内含已完成的文件 [fileName], 未完成的下载
 * `<fileName>.part` ([PART_SUFFIX]) 与 [META_FILE]. 已完成的文件只经 `.part` 的原子改名出现. 正在使用 (下载, 校验, 或调用方以 [markInUse] 持有) 的键不会被
 * [cleanup], [clear] 删除, 也不计入 [measure] 的可清理部分; 本对象的锁保证这些操作与 [markInUse] 的先后. 根目录与保留规则由调用方决定 (T20): 每类下载用
 * 各自的根目录, 不同根目录上的两个仓库互不触及对方的文件. [policy] 让调用方校验自己的元数据字段, 经元数据跨进程持有条目 (插件中心: 计划中的重装), 以及调整
 * 下载完成时的元数据. [logName] 是日志消息的开头.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
class DownloadStore @JvmOverloads constructor(
    val root: File,
    val fileName: String = DEFAULT_FILE_NAME,
    private val clock: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit = {},
    private val policy: MetaPolicy = MetaPolicy.DEFAULT,
    private val logName: String = "Download store",
) {

    init {
        require(fileName.isNotEmpty() && fileName == File(fileName).name && fileName != META_FILE && !fileName.endsWith(PART_SUFFIX)) { "Invalid file name: $fileName" }
    }

    /**
     * Hooks of the caller on the metadata. zh-CN: 调用方对元数据的钩子.
     */
    interface MetaPolicy {

        /** Extra checks of the caller's fields; false makes the metadata damaged (a miss). zh-CN: 对调用方字段的额外检查; 返回 false 时元数据算作损坏 (未命中). */
        fun accepts(meta: DownloadMeta): Boolean = true

        /** Whether the metadata holds its entry in every process, like [markInUse] within one. zh-CN: 元数据是否在每个进程中持有其条目, 与进程内的 [markInUse] 相同. */
        fun holds(meta: DownloadMeta): Boolean = false

        /** Adjusts the metadata written when a download completes. zh-CN: 调整下载完成时写入的元数据. */
        fun onCommit(meta: DownloadMeta): DownloadMeta = meta

        companion object {
            @JvmField
            val DEFAULT: MetaPolicy = object : MetaPolicy {}
        }
    }

    /** The state of the `meta.json` of an entry. zh-CN: 条目 `meta.json` 的状态. */
    sealed interface MetaState {
        data object Missing : MetaState
        data object Damaged : MetaState
        data class Present(val meta: DownloadMeta) : MetaState
    }

    /** One entry as found on disk. zh-CN: 磁盘上找到的一个条目. */
    data class EntryInfo(
        val key: String,
        /** Null for a damaged entry: no readable `meta.json`. zh-CN: 损坏的条目 (没有可读的 `meta.json`) 为 null. */
        val meta: DownloadMeta?,
        val fileBytes: Long,
        val partBytes: Long,
        val otherBytes: Long = 0L,
        val fileModified: Long = 0L,
        val partModified: Long = 0L,
    ) {
        val hasFile: Boolean get() = fileModified > 0L
        val hasPart: Boolean get() = partModified > 0L
        val totalBytes: Long get() = fileBytes + partBytes + otherBytes

        /** The last use from the metadata, otherwise the last change of the files. zh-CN: 元数据中的最近使用时间, 否则为文件的最近修改时间. */
        val lastUsedAt: Long get() = meta?.lastUsedAt?.takeIf { it > 0L } ?: maxOf(fileModified, partModified)
    }

    /** The result of [checkSha256Hit]. zh-CN: [checkSha256Hit] 的结果. */
    sealed interface HitCheck {
        data class Hit(val file: File, val sha256: String, val sizeBytes: Long, val millis: Long) : HitCheck
        data class Miss(val reason: String) : HitCheck
    }

    /** The result of [importPartial] (Q51). zh-CN: [importPartial] 的结果 (Q51). */
    enum class PartialImport {
        /** The file is now the `.part` of the entry; a fetch continues it. zh-CN: 文件已成为条目的 `.part`; 获取时从它继续. */
        IMPORTED,

        /** The entry already has a finished file or a `.part` at least as long; the given file was left alone. zh-CN: 条目已有已完成的文件或不短于它的 `.part`; 给出的文件未动. */
        KEPT_EXISTING,

        /** The file cannot be continued (longer than expected, or no SHA-256 and no validator); it was left alone. zh-CN: 文件无法续传 (比预期长, 或既无 SHA-256 也无验证头); 未动. */
        REJECTED,

        /** The key is in use (a fetch is running); nothing was done. zh-CN: 键正在使用 (正在获取); 未做任何事. */
        BUSY,
    }

    /** Thrown by the hashing loops when the caller gave up. zh-CN: 调用方放弃时由哈希循环抛出. */
    class AbandonedException : IOException("abandoned")

    /** [foreignBytes]: files in [root] that are not entries, deleted by the cleanup. zh-CN: [foreignBytes]: [root] 中不属于条目的文件, 由清理删除. */
    data class CleanupReport(val decisions: List<DownloadRetention.Decision>, val foreignBytes: Long, val freedBytes: Long)

    private val lock = Any()

    /** Key -> number of holders. Guarded by [lock]. zh-CN: 键 -> 持有者数量. 由 [lock] 保护. */
    private val inUse = HashMap<String, Int>()

    val partFileName: String get() = fileName + PART_SUFFIX

    fun entryDir(key: String) = File(root, key)

    fun file(key: String) = File(entryDir(key), fileName)

    fun partFile(key: String) = File(entryDir(key), partFileName)

    private fun metaFile(key: String) = File(entryDir(key), META_FILE)

    /** Runs [block] under the lock of the store, for compound updates of a caller. zh-CN: 在仓库的锁内运行 [block], 供调用方做复合更新. */
    fun <T> locked(block: () -> T): T = synchronized(lock) { block() }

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
     * Whether [key] is held: by a holder in this process, or by its metadata ([MetaPolicy.holds]).
     * zh-CN: [key] 是否被持有: 本进程中的持有者, 或其元数据 ([MetaPolicy.holds]).
     */
    fun isInUse(key: String): Boolean = synchronized(lock) { key in inUse || metaOrNull(key)?.let(policy::holds) == true }

    private fun isHeld(entry: EntryInfo): Boolean = entry.key in inUse || entry.meta?.let(policy::holds) == true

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
        return runCatching { DownloadMeta.decode(file.readText(Charsets.UTF_8)) }
            .map { meta ->
                val consistent = meta.key == key && (!DownloadKey.isSha256Key(key) || meta.sha256 == key)
                if (consistent && runCatching { policy.accepts(meta) }.getOrDefault(false)) MetaState.Present(meta) else MetaState.Damaged
            }
            .getOrDefault(MetaState.Damaged)
    }

    fun metaOrNull(key: String): DownloadMeta? = (readMeta(key) as? MetaState.Present)?.meta

    /** Writes [meta] through a temporary file and a rename. zh-CN: 经临时文件与改名写入 [meta]. */
    fun writeMeta(meta: DownloadMeta) {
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
    fun updateMeta(key: String, transform: (DownloadMeta) -> DownloadMeta): DownloadMeta? = synchronized(lock) {
        val meta = metaOrNull(key) ?: return null
        transform(meta).also { runCatching { writeMeta(it) }.onFailure { e -> log("$logName: cannot update $key: $e") } }
    }

    fun touch(key: String) {
        updateMeta(key) { it.copy(lastUsedAt = clock()) }
    }

    /**
     * Turns a prefetched entry into a user one once the user asks for its file (T13): prefetched files are evicted first.
     * zh-CN: 用户请求某个预下载的文件后将其条目改为用户来源 (T13): 预下载的文件优先被驱逐.
     */
    fun claimForUser(key: String) = synchronized(lock) {
        val meta = metaOrNull(key) ?: return@synchronized
        if (meta.origin == DownloadMeta.Origin.USER) return@synchronized
        runCatching { writeMeta(meta.copy(origin = DownloadMeta.Origin.USER)) }.onFailure { e -> log("$logName: cannot update $key: $e") }
        log("$logName: prefetched ${key.take(12)} is now a user file.")
    }

    /**
     * Creates or completes the metadata of [request] before a download writes into its entry. The facts of the request win
     * over stored ones (its non-null [DownloadRequest.extras] too), except that a user download turns a prefetched entry
     * into a user one and never the other way round. Files of an entry without readable metadata are deleted first.
     * zh-CN: 下载写入条目之前创建或补全 [request] 的元数据. 以请求的信息为准 (包括其非 null 的 [DownloadRequest.extras]), 但用户下载会把预下载的条目改为
     * 用户来源, 反之不会. 没有可读元数据的条目先删除其文件.
     */
    fun prepare(request: DownloadRequest): DownloadMeta = synchronized(lock) {
        val key = request.key
        val existing = when (val state = readMeta(key)) {
            is MetaState.Present -> state.meta
            MetaState.Damaged, MetaState.Missing -> {
                // Files without readable metadata did not come from this store version. zh-CN: 没有可读元数据的文件不是本仓库版本写下的.
                deleteRecursively(entryDir(key))
                null
            }
        }
        val origin = if (existing?.origin == DownloadMeta.Origin.USER) DownloadMeta.Origin.USER else request.origin
        val extras = LinkedHashMap(existing?.extras.orEmpty())
        request.extras.forEach { (name, value) -> if (value != null) extras[name] = value }
        val meta = (existing ?: DownloadMeta(key = key)).copy(
            url = request.url,
            sizeBytes = request.expectedSize ?: existing?.sizeBytes,
            sha256 = if (DownloadKey.isSha256Key(key)) key else existing?.sha256,
            origin = origin,
            lastUsedAt = clock(),
            extras = extras,
        )
        writeMeta(meta)
        meta
    }

    // ---- queries ----

    /**
     * A cheap look without hashing, for space estimates: whether [key] has a finished file of [expectedSize] (any size when null).
     * zh-CN: 不计算哈希的快速查看, 用于空间估算: [key] 是否有大小为 [expectedSize] (null 时不限) 的已完成文件.
     */
    @JvmOverloads
    fun hasFinishedFile(key: String, expectedSize: Long? = null): Boolean {
        val file = file(key)
        return file.isFile && metaOrNull(key) != null && (expectedSize == null || expectedSize <= 0 || file.length() == expectedSize)
    }

    /**
     * The cache check of a file with a known SHA-256 (T2, D12): the finished file exists, has [expectedSize] when given and
     * hashes to its key. A damaged entry and a finished file that fails are deleted; a `.part` stays for resuming.
     * [onProgress] reports hashed bytes; [isAbandoned] stops with [AbandonedException].
     *
     * zh-CN: 已知 SHA-256 文件的缓存检查 (T2, D12): 已完成的文件存在, 大小等于 [expectedSize] (若给出), 且哈希等于其键. 损坏的条目与未通过检查的文件被删除;
     * `.part` 保留以便续传. [onProgress] 报告已计算的字节数; [isAbandoned] 为真时以 [AbandonedException] 停止.
     */
    suspend fun checkSha256Hit(
        key: String,
        expectedSize: Long?,
        isAbandoned: () -> Boolean = { false },
        onProgress: suspend (hashed: Long, total: Long) -> Unit = { _, _ -> },
    ): HitCheck {
        require(DownloadKey.isSha256Key(key)) { "Not a SHA-256 key: $key" }
        val file = file(key)
        when (readMeta(key)) {
            MetaState.Damaged -> {
                deleteRecursively(entryDir(key))
                return HitCheck.Miss("damaged metadata")
            }
            MetaState.Missing -> {
                if (entryDir(key).exists()) deleteRecursively(entryDir(key))
                return HitCheck.Miss("no entry")
            }
            is MetaState.Present -> Unit
        }
        if (!file.isFile) return HitCheck.Miss("no finished file")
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
            log("$logName: cached $key hashed to $actual, deleted.")
            return HitCheck.Miss("sha256 mismatch")
        }
        touch(key)
        log("$logName: hit $key ($length B) verified in $millis ms.")
        return HitCheck.Hit(file, actual, length, millis)
    }

    // ---- download support ----

    /**
     * Turns the `.part` of [key] into its finished file: the metadata is written first (completion time, the actual SHA-256
     * and size, then [MetaPolicy.onCommit]), then the `.part` is renamed atomically.
     * zh-CN: 把 [key] 的 `.part` 变为已完成的文件: 先写元数据 (完成时间, 实际 SHA-256 与大小, 再经 [MetaPolicy.onCommit]), 再原子改名 `.part`.
     */
    fun commit(key: String, sha256: String, sizeBytes: Long): File = synchronized(lock) {
        val part = partFile(key)
        val target = file(key)
        val meta = metaOrNull(key) ?: throw IOException("No metadata for $key")
        val now = clock()
        writeMeta(policy.onCommit(meta.copy(sha256 = sha256, sizeBytes = sizeBytes, completedAt = now, lastUsedAt = now)))
        if (target.exists() && !target.delete()) throw IOException("Cannot replace $target")
        if (!part.renameTo(target)) throw IOException("Cannot rename $part")
        target
    }

    fun discardPart(key: String) {
        partFile(key).delete()
    }

    fun discardFile(key: String) {
        file(key).delete()
    }

    /**
     * Updates the validators of the bytes of [key] on disk and the URL they came from.
     * zh-CN: 更新 [key] 磁盘上字节的验证头及其来源 URL.
     */
    @JvmOverloads
    fun setValidators(key: String, etag: String?, lastModified: String?, sizeBytes: Long?, sourceUrl: String? = null) {
        updateMeta(key) { it.copy(etag = etag, lastModified = lastModified, sourceUrl = sourceUrl, sizeBytes = sizeBytes?.takeIf { s -> s > 0 } ?: it.sizeBytes) }
    }

    /**
     * Imports an unfinished download made by an older downloader of the caller (Q51) as the `.part` of [request], with the
     * validators of its server when known, so that the next fetch of [request] continues it: with a known SHA-256 from any
     * mirror (the final hash decides), otherwise only on [sourceUrl] (or the first URL) with a matching validator. The
     * file is moved (renamed, or copied and deleted across file systems) only when the result is [PartialImport.IMPORTED].
     *
     * zh-CN: 把调用方旧下载器留下的未完成下载 (Q51) 导入为 [request] 的 `.part`, 已知时一并带上服务器的验证头, 使下次获取 [request] 时从它继续: 已知
     * SHA-256 时可在任一镜像上继续 (由最终哈希判定), 否则只在 [sourceUrl] (或第一个 URL) 上且验证头一致时继续. 只有结果为 [PartialImport.IMPORTED] 时
     * 文件才被移动 (改名, 跨文件系统时复制后删除).
     */
    @JvmOverloads
    fun importPartial(request: DownloadRequest, partial: File, etag: String? = null, lastModified: String? = null, sourceUrl: String? = null): PartialImport = synchronized(lock) {
        val key = request.key
        if (key in inUse) return@synchronized PartialImport.BUSY
        if (!partial.isFile) return@synchronized PartialImport.REJECTED
        val length = partial.length()
        val expected = request.expectedSize
        if (length <= 0L || (expected != null && length > expected)) return@synchronized PartialImport.REJECTED
        if (!request.hasSha256 && etag == null && lastModified == null) return@synchronized PartialImport.REJECTED
        prepare(request)
        val part = partFile(key)
        if (file(key).isFile || (part.isFile && part.length() >= length)) return@synchronized PartialImport.KEPT_EXISTING
        part.delete()
        if (!partial.renameTo(part)) {
            partial.copyTo(part, overwrite = true)
            partial.delete()
        }
        setValidators(key, etag, lastModified, null, sourceUrl ?: request.url)
        log("$logName: imported an unfinished download of ${key.take(12)} ($length B).")
        PartialImport.IMPORTED
    }

    /** Deletes the entry of [key], in use or not (its owner decides). zh-CN: 删除 [key] 的条目, 无论是否在用 (由其持有者决定). */
    fun remove(key: String): Long = synchronized(lock) { deleteRecursively(entryDir(key)) }

    // ---- listing, retention, measuring ----

    fun entries(): List<EntryInfo> {
        val dirs = root.listFiles()?.filter { it.isDirectory && DownloadKey.isValid(it.name) }.orEmpty()
        return dirs.map { dir -> entryInfo(dir.name) }
    }

    /** The entry of [key], null when the store has no directory for it. zh-CN: [key] 的条目, 仓库中没有其目录时为 null. */
    fun entry(key: String): EntryInfo? = if (DownloadKey.isValid(key) && entryDir(key).isDirectory) entryInfo(key) else null

    private fun entryInfo(key: String): EntryInfo {
        val file = file(key)
        val part = partFile(key)
        val others = entryDir(key).walkTopDown().filter { it.isFile && it != file && it != part }.sumOf { it.length() }
        return EntryInfo(
            key = key,
            meta = metaOrNull(key),
            fileBytes = if (file.isFile) file.length() else 0L,
            partBytes = if (part.isFile) part.length() else 0L,
            otherBytes = others,
            fileModified = if (file.isFile) file.lastModified().coerceAtLeast(1L) else 0L,
            partModified = if (part.isFile) part.lastModified().coerceAtLeast(1L) else 0L,
        )
    }

    /**
     * Files and directories in [root] that are not entries (e.g. the flat downloads of an earlier layout).
     * zh-CN: [root] 中不属于条目的文件与目录 (例如早期布局平铺的下载).
     */
    fun foreignFiles(): List<File> = root.listFiles()?.filter { !(it.isDirectory && DownloadKey.isValid(it.name)) }.orEmpty()

    /**
     * Applies [DownloadRetention] with [limits] and [rule], and deletes the foreign files.
     * zh-CN: 以 [limits] 与 [rule] 执行 [DownloadRetention], 并删除不属于条目的文件.
     */
    @JvmOverloads
    fun cleanup(limits: DownloadRetention.Limits = DownloadRetention.Limits(), rule: DownloadRetention.Rule = DownloadRetention.Rule.NONE): CleanupReport = synchronized(lock) {
        val now = clock()
        val foreign = foreignFiles().sumOf { deleteRecursively(it) }
        val entries = entries()
        val held = entries.filter { it.meta?.let(policy::holds) == true }.mapTo(HashSet()) { it.key }
        val decisions = DownloadRetention.plan(entries, now, { it in inUse || it in held }, limits, rule)
        var freed = foreign
        for (decision in decisions) {
            freed += if (decision.partOnly) deleteRecursively(partFile(decision.key)) else deleteRecursively(entryDir(decision.key))
        }
        if (decisions.isNotEmpty() || foreign > 0) {
            log("$logName cleanup: legacy=$foreign B, " + decisions.joinToString { "${it.key.take(12)}:${it.rule ?: it.reason}${if (it.partOnly) "(part)" else ""}" } + ", freed=$freed B.")
        }
        CleanupReport(decisions, foreign, freed)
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
            if (!isProtected(entry, now, keepRecentMillis)) freed += deleteRecursively(entryDir(entry.key))
        }
        freed
    }

    private fun isProtected(entry: EntryInfo, now: Long, keepRecentMillis: Long) =
        isHeld(entry) || now - entry.lastUsedAt < keepRecentMillis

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

        const val DEFAULT_FILE_NAME = "file"
        const val PART_SUFFIX = ".part"
        const val META_FILE = "meta.json"

        private const val HASH_BUFFER_BYTES = 256 * 1024
        private const val PROGRESS_INTERVAL_MILLIS = 80L

        /** The SHA-256 of [file]. zh-CN: [file] 的 SHA-256. */
        @JvmStatic
        suspend fun sha256Of(
            file: File,
            isAbandoned: () -> Boolean = { false },
            onProgress: suspend (hashed: Long, total: Long) -> Unit = { _, _ -> },
        ): String {
            val digest = MessageDigest.getInstance("SHA-256")
            digestInto(digest, file, file.length(), isAbandoned, onProgress)
            return DownloadKey.toHex(digest.digest())
        }

        /** Adds the first [length] bytes of [file] to [digest]. zh-CN: 把 [file] 的前 [length] 个字节计入 [digest]. */
        @JvmStatic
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
