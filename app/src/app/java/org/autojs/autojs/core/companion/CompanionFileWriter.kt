package org.autojs.autojs.core.companion

import org.autojs.autojs.core.companion.CompanionPackManifest.FilePolicy
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.UUID

/**
 * Writes the files of a companion pack into the working directory (docs/companion/ROADMAP.md P3.7, D13, R6, R7). The
 * plan of the selection page may be old by the time the files are written, so every file is judged again here:
 *
 * 1. The path must be one the format accepts ([CompanionPack.isFilePath]) and, once made canonical (symbolic links
 *    resolved), lie inside the working directory; otherwise [Outcome.REFUSED] (R6: an entry name never becomes a path
 *    as it is).
 * 2. A file where a directory of the path should be, or a directory at the path: [Outcome.CONFLICT], nothing written.
 * 3. An existing file with the content of the pack (size and SHA-256): [Outcome.UNCHANGED], so an apply after a cancel
 *    or a partial failure skips what it wrote before (T9).
 * 4. Another existing file: skipped with [FilePolicy.SKIP] ([Outcome.SKIPPED]); with [FilePolicy.OVERWRITE] the new
 *    content is written next to it first, then the old file goes to the trash and the new one takes its name
 *    ([Outcome.OVERWRITTEN], R7: a file is never deleted). When the trash refuses, the old file stays as it was.
 * 5. Otherwise the file is written through a temporary file in its directory ([Outcome.WRITTEN]).
 *
 * The content comes from [Extract], which checks size and SHA-256 against `pack.json` while it writes (the reader's
 * second pass, T3). Every file gets one [Result]; after a cancellation the rest are [Outcome.CANCELLED]. Pure JVM (R9).
 *
 * zh-CN: 把伴生包的文件写入工作目录 (ROADMAP P3.7, D13, R6, R7). 选择页的计划到写入时可能已过期, 因此每个文件在此重新判定:
 * 1. 路径必须是格式接受的路径 ([CompanionPack.isFilePath]), 规范化 (解析符号链接) 后必须位于工作目录内, 否则为 [Outcome.REFUSED] (R6: 条目名从不
 * 直接拼成路径). 2. 路径上的某一级目录是文件, 或该路径是目录: [Outcome.CONFLICT], 不写入. 3. 已有文件的内容与包内相同 (大小与 SHA-256):
 * [Outcome.UNCHANGED], 因此取消或部分失败后再次应用时跳过上次已写入的文件 (T9). 4. 已有其他内容的文件: [FilePolicy.SKIP] 时跳过
 * ([Outcome.SKIPPED]); [FilePolicy.OVERWRITE] 时先在旁边写出新内容, 再把旧文件移入回收站, 最后新文件改用原名 ([Outcome.OVERWRITTEN], R7: 从不删除
 * 文件); 回收站拒绝时旧文件保持原样. 5. 其余经同目录下的临时文件写入 ([Outcome.WRITTEN]). 内容由 [Extract] 提供, 它在写入时按 `pack.json` 校验大小与
 * SHA-256 (读取器的第二遍, T3). 每个文件一个 [Result]; 取消之后的其余文件为 [Outcome.CANCELLED]. 纯 JVM (R9).
 */
class CompanionFileWriter(private val root: File, private val trash: Trash) {

    /** Moves a file to the trash and returns the id of the trash item; throws when it cannot. zh-CN: 把文件移入回收站, 返回其 id; 失败时抛出. */
    fun interface Trash {
        @Throws(IOException::class)
        fun move(file: File): String
    }

    /**
     * Streams the pack entry [entry] to [target], checking it against `pack.json`; throws [CompanionPackException]
     * (a mismatch, [CompanionPackException.Reason.CANCELLED]) or [IOException], and leaves no [target] then.
     * zh-CN: 把包内条目 [entry] 流出到 [target] 并按 `pack.json` 校验; 失败时抛 [CompanionPackException] (不符, 取消) 或 [IOException], 且不留下 [target].
     */
    fun interface Extract {
        @Throws(IOException::class)
        fun extract(entry: String, target: File)
    }

    enum class Outcome(val done: Boolean) {
        /** A new file. zh-CN: 新文件. */
        WRITTEN(true),

        /** The old file went to the trash ([Result.trashId]), the new one took its name. zh-CN: 旧文件已移入回收站, 新文件使用原名. */
        OVERWRITTEN(true),

        /** The file already has the content of the pack. zh-CN: 文件已是包内的内容. */
        UNCHANGED(true),

        /** Another file of that path exists and the policy is skip. zh-CN: 已有同名的其他文件, 策略为跳过. */
        SKIPPED(false),

        /** A directory at the path, or a file where one of its directories should be. zh-CN: 路径被目录占用, 或某一级目录是文件. */
        CONFLICT(false),

        /** Not a path of the format, or outside the working directory (R6). zh-CN: 不是格式接受的路径, 或位于工作目录之外 (R6). */
        REFUSED(false),

        /** The files were left out. zh-CN: 文件部分未选. */
        EXCLUDED(false),

        /** Reading the pack, writing the file or the trash failed ([Result.failure]). zh-CN: 读取, 写入或移入回收站失败. */
        FAILED(false),

        CANCELLED(false),
    }

    enum class Failure {
        /** The entry could not be read from the pack or did not match `pack.json`. zh-CN: 无法从包内读取条目, 或与 `pack.json` 不符. */
        READ,

        /** The file or its directory could not be written. zh-CN: 无法写入文件或建立目录. */
        WRITE,

        /** The old file could not be moved to the trash; it stays as it was. zh-CN: 无法把旧文件移入回收站, 旧文件保持原样. */
        TRASH,

        /** No access to the working directory (the app reports it before writing). zh-CN: 无权访问工作目录 (由应用在写入前报告). */
        ACCESS,
    }

    /** What became of one file; [detail] is the message of a failure, never a value of the file. zh-CN: 一个文件的结果; [detail] 为失败消息. */
    data class Result @JvmOverloads constructor(
        val path: String,
        val sizeBytes: Long,
        val outcome: Outcome,
        val failure: Failure? = null,
        val detail: String? = null,
        val trashId: String? = null,
        val reason: CompanionPackException.Reason? = null,
    )

    /**
     * Writes [entries] in their order with [policy]; [isCancelled] is asked before every file, [onFile] tells which
     * file starts (index, count).
     * zh-CN: 按顺序以 [policy] 写入 [entries]; 每个文件之前询问 [isCancelled], [onFile] 报告开始处理的文件 (序号, 总数).
     */
    @JvmOverloads
    fun write(
        entries: List<CompanionPackManifest.FileEntry>,
        policy: FilePolicy,
        extract: Extract,
        isCancelled: () -> Boolean = { false },
        onFile: (index: Int, count: Int) -> Unit = { _, _ -> },
    ): List<Result> {
        val results = ArrayList<Result>(entries.size)
        var cancelled = false
        entries.forEachIndexed { index, entry ->
            if (cancelled || isCancelled()) {
                cancelled = true
                results += Result(entry.path, entry.sizeBytes, Outcome.CANCELLED)
                return@forEachIndexed
            }
            onFile(index, entries.size)
            val result = writeOne(entry, policy, extract)
            if (result.outcome == Outcome.CANCELLED) cancelled = true
            results += result
        }
        return results
    }

    /**
     * The file [path] resolves to inside the working directory, or null when it is no path of the format or lies
     * outside once made canonical (R6).
     * zh-CN: [path] 在工作目录内对应的文件; 不是格式接受的路径, 或规范化后位于工作目录之外时为 null (R6).
     */
    fun resolve(path: String): File? {
        if (!CompanionPack.isFilePath(path)) return null
        val base = try {
            root.canonicalFile
        } catch (_: IOException) {
            return null
        }
        val target = try {
            File(base, path.replace('/', File.separatorChar)).canonicalFile
        } catch (_: IOException) {
            return null
        }
        return target.takeIf { it.path.startsWith(base.path.trimEnd(File.separatorChar) + File.separator) }
    }

    private fun writeOne(entry: CompanionPackManifest.FileEntry, policy: FilePolicy, extract: Extract): Result {
        fun result(outcome: Outcome, failure: Failure? = null, detail: String? = null, trashId: String? = null, reason: CompanionPackException.Reason? = null) =
            Result(entry.path, entry.sizeBytes, outcome, failure, detail, trashId, reason)

        val target = resolve(entry.path) ?: return result(Outcome.REFUSED)
        if (blockedByFile(target)) return result(Outcome.CONFLICT)
        if (target.isDirectory) return result(Outcome.CONFLICT)
        val exists = target.isFile
        if (exists) {
            if (sameContent(target, entry)) return result(Outcome.UNCHANGED)
            if (policy != FilePolicy.OVERWRITE) return result(Outcome.SKIPPED)
        }
        val directory = target.parentFile ?: return result(Outcome.FAILED, Failure.WRITE, "No directory")
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
            return result(Outcome.FAILED, Failure.WRITE, "Cannot create the directory")
        }
        val temporary = File(directory, ".${target.name}.${UUID.randomUUID().toString().take(8)}$TEMPORARY_SUFFIX")
        try {
            extract.extract(CompanionPack.fileEntry(entry.path), temporary)
        } catch (e: CompanionPackException) {
            temporary.delete()
            return if (e.reason == CompanionPackException.Reason.CANCELLED) result(Outcome.CANCELLED) else result(Outcome.FAILED, Failure.READ, e.message, reason = e.reason)
        } catch (e: IOException) {
            temporary.delete()
            return result(Outcome.FAILED, Failure.WRITE, e.message ?: e.javaClass.simpleName)
        }
        if (!exists) {
            if (target.exists()) {
                // Written by someone else meanwhile: judged like an existing file, without overwriting it here.
                temporary.delete()
                return result(if (sameContent(target, entry)) Outcome.UNCHANGED else Outcome.SKIPPED)
            }
            return if (temporary.renameTo(target)) result(Outcome.WRITTEN) else {
                temporary.delete()
                result(Outcome.FAILED, Failure.WRITE, "Cannot rename the written file")
            }
        }
        val trashId = try {
            trash.move(target)
        } catch (e: Exception) {
            temporary.delete()
            return result(Outcome.FAILED, Failure.TRASH, e.message ?: e.javaClass.simpleName)
        }
        if (target.exists()) {
            temporary.delete()
            return result(Outcome.FAILED, Failure.TRASH, "The old file is still there", trashId = trashId)
        }
        return if (temporary.renameTo(target)) result(Outcome.OVERWRITTEN, trashId = trashId) else {
            temporary.delete()
            result(Outcome.FAILED, Failure.WRITE, "Cannot rename the written file", trashId = trashId)
        }
    }

    /** A file where a directory between the working directory and [target] should be. */
    private fun blockedByFile(target: File): Boolean {
        val base = root.canonicalFile
        var parent = target.parentFile
        while (parent != null && parent.path.length > base.path.length) {
            if (parent.isFile) return true
            parent = parent.parentFile
        }
        return false
    }

    private fun sameContent(file: File, entry: CompanionPackManifest.FileEntry): Boolean {
        if (file.length() != entry.sizeBytes) return false
        return try {
            val digest = CompanionPackReader.sha256()
            FileInputStream(file).use { input ->
                val buffer = ByteArray(BUFFER_BYTES)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
            CompanionPackReader.hex(digest) == entry.sha256
        } catch (_: IOException) {
            false
        }
    }

    companion object {

        /** The suffix of the temporary files written next to their targets. zh-CN: 写在目标旁的临时文件的后缀. */
        const val TEMPORARY_SUFFIX = ".aj6pack-part"

        private const val BUFFER_BYTES = 64 * 1024
    }
}
