package org.autojs.autojs.core.companion

import org.autojs.autojs.core.companion.CompanionPack.EntryKind
import org.autojs.autojs.core.companion.CompanionPackException.Reason
import org.autojs.autojs.core.companion.CompanionPackManifest.Blob
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes a companion pack (ROADMAP T1, P2.5, docs/companion/pack-format-v1.md section 5) in two steps that share one
 * progress: it first measures every source (size, CRC-32, SHA-256), then writes `pack.json` DEFLATED, the settings
 * archive and the packages STORED with the measured CRC and size, and the files DEFLATED, in the order of T1; while
 * writing it measures again and fails with [Reason.SOURCE_CHANGED] when a source changed in between.
 *
 * A pack that would reach 4 GiB ([CompanionPack.Limits.packBytes]) is refused before anything is written: from the
 * size hints of the sources before they are read, and again from the measured sizes ([Reason.TOO_LARGE]). The result
 * is a [Result]: [Result.Written], or [Result.Failed] with the reason and whether the output was written to at all, so
 * that the caller deletes the incomplete document ([Result.Failed.outputTouched]); [write] to a [File] deletes it
 * itself. Pure JVM (R9).
 *
 * zh-CN: 写出伴生包 (ROADMAP T1, P2.5, pack-format-v1.md 第 5 节), 分两步并共用一个进度: 先测量每个来源 (大小, CRC-32, SHA-256), 再按 T1 的
 * 顺序写出 DEFLATED 的 `pack.json`, 以测得的 CRC 与大小写出 STORED 的设置归档与安装包, 以及 DEFLATED 的文件; 写出时再次测量, 来源在两步
 * 之间发生变化即以 `SOURCE_CHANGED` 失败. 会达到 4 GiB 的包在写出任何内容之前拒绝: 读取来源前按大小提示判断一次, 测量后按实际大小再判断
 * 一次 (`TOO_LARGE`). 结果为 [Result]: [Result.Written], 或带原因与 "是否已写入输出" 的 [Result.Failed], 供调用方删除不完整的文档
 * ([Result.Failed.outputTouched]); 写到 [File] 的 [write] 自行删除. 纯 JVM (R9).
 */
class CompanionPackWriter @JvmOverloads constructor(private val limits: CompanionPack.Limits = CompanionPack.Limits()) {

    /**
     * A source of an entry: [fileName] names a package entry (`host/<fileName>`, `plugins/<packageName>/<fileName>`),
     * [sizeHint] is its size when known before reading (a file length), [open] gives a new stream each time.
     * zh-CN: 条目的来源: [fileName] 为安装包条目的文件名, [sizeHint] 为读取前已知的大小 (文件长度), 每次调用 [open] 得到新的流.
     */
    class Source @JvmOverloads constructor(val fileName: String, val sizeHint: Long? = null, private val opener: () -> InputStream) {

        fun open(): InputStream = opener()

        companion object {
            @JvmStatic
            @JvmOverloads
            fun of(file: File, fileName: String = file.name): Source = Source(fileName, file.length()) { FileInputStream(file) }
        }
    }

    /**
     * What to write: the descriptive parts of the manifest and the sources. The `apk` of [host] and of the plugins is
     * filled in by the writer (from [hostApk] and [Plugin.apk]); a plugin without a source is manifest-only (D3).
     * zh-CN: 要写出的内容: 清单的描述部分与各来源. [host] 与插件的 `apk` 由写入器填写 (来自 [hostApk] 与 [Plugin.apk]); 没有来源的插件为
     * 仅清单 (D3).
     */
    data class Draft @JvmOverloads constructor(
        val createdAt: String,
        val name: String,
        val host: CompanionPackManifest.Host,
        val device: CompanionPackManifest.Device,
        val plugins: List<Plugin>,
        val hostApk: Source? = null,
        val settings: Settings? = null,
        val permissions: CompanionPackManifest.Permissions? = null,
        val files: Files? = null,
    )

    data class Plugin @JvmOverloads constructor(val info: CompanionPackManifest.Plugin, val apk: Source? = null)

    /** The settings archive written by `SettingsArchiveWriter` (T4) and its summary. zh-CN: `SettingsArchiveWriter` 写出的设置归档及其摘要. */
    data class Settings(val archive: Source, val categories: Int, val plugins: Int, val sealed: Boolean, val passwordSlot: Boolean)

    data class Files @JvmOverloads constructor(val entries: List<Entry>, val policyHint: CompanionPackManifest.FilePolicy = CompanionPackManifest.FilePolicy.SKIP) {
        /** A file at [path] relative to the working directory. zh-CN: 相对工作目录的路径 [path] 处的文件. */
        data class Entry(val path: String, val source: Source)
    }

    sealed class Result {
        /** The pack is complete: [manifest] as written and the [bytes] of the pack. zh-CN: 包已完整写出. */
        data class Written(val manifest: CompanionPackManifest, val bytes: Long) : Result()

        /**
         * The pack is not complete: the caller deletes the output it created (R5). [outputTouched] tells whether a
         * byte was written (false for failures before writing: invalid drafts, limits, sources that cannot be read).
         * zh-CN: 包没有完整写出: 调用方删除其建立的输出 (R5). [outputTouched] 表示是否已写入过字节 (写出之前的失败为 false: 不合法的
         * 待写内容, 超出上限, 读不到来源).
         */
        data class Failed(val reason: Reason, val message: String, val entry: String?, val outputTouched: Boolean, val cause: Throwable? = null) : Result()
    }

    /**
     * Writes [draft] to [target] and deletes [target] unless the pack is complete.
     * zh-CN: 把 [draft] 写到 [target]; 未完整写出时删除 [target].
     */
    @JvmOverloads
    fun write(draft: Draft, target: File, progress: CompanionPackProgress = CompanionPackProgress.NONE): Result {
        val result = try {
            FileOutputStream(target).use { write(draft, it, progress) }
        } catch (e: IOException) {
            Result.Failed(Reason.IO_ERROR, "$target cannot be written: ${e.message}", null, true, e)
        }
        if (result !is Result.Written) target.delete()
        return result
    }

    /**
     * Writes [draft] to [out], which stays open (it is finished, not closed). See [Result.Failed.outputTouched].
     * zh-CN: 把 [draft] 写到 [out]; [out] 保持打开 (只结束 zip, 不关闭). 见 [Result.Failed.outputTouched].
     */
    @JvmOverloads
    fun write(draft: Draft, out: OutputStream, progress: CompanionPackProgress = CompanionPackProgress.NONE): Result {
        val counting = CountingOutputStream(out)
        return try {
            Result.Written(writeOrThrow(draft, counting, progress), counting.count)
        } catch (e: CompanionPackException) {
            Result.Failed(e.reason, e.message ?: e.reason.name, e.entry, counting.count > 0, e)
        } catch (e: IOException) {
            Result.Failed(Reason.IO_ERROR, "Writing the pack failed: ${e.message}", null, counting.count > 0, e)
        }
    }

    private class Part(val name: String, val kind: EntryKind, val source: Source) {
        var size = 0L
        var crc = 0L
        var sha256 = ""
    }

    private fun writeOrThrow(draft: Draft, out: CountingOutputStream, progress: CompanionPackProgress): CompanionPackManifest {
        val parts = parts(draft)
        // Before reading anything: the size hints alone may exceed the limits.
        val hinted = parts.sumOf { it.source.sizeHint ?: 0L }
        parts.forEach { part -> part.source.sizeHint?.let { checkSize(part, it) } }
        if (estimate(parts.map { it.name to (it.source.sizeHint ?: 0L) }, MANIFEST_ESTIMATE) > limits.packBytes) packTooLarge(hinted)

        val total = parts.sumOf { it.source.sizeHint ?: 0L } * 2
        val tracker = Tracker(progress, total)
        parts.forEach { part ->
            val crc = CRC32()
            val digest = CompanionPackReader.sha256()
            part.size = pump(part, null, crc, digest, tracker)
            part.crc = crc.value
            part.sha256 = CompanionPackReader.hex(digest)
            checkSize(part, part.size)
        }
        val manifest = manifestOf(draft, parts)
        val text = manifest.toText().toByteArray(Charsets.UTF_8)
        if (text.size > limits.manifestBytes) {
            throw CompanionPackException(Reason.TOO_LARGE, "pack.json would have ${text.size} bytes, more than ${limits.manifestBytes}", CompanionPack.MANIFEST)
        }
        val estimated = estimate(parts.map { it.name to it.size }, text.size.toLong())
        if (estimated > limits.packBytes) packTooLarge(parts.sumOf { it.size } + text.size)

        tracker.total = tracker.done + parts.sumOf { it.size }
        val zip = ZipOutputStream(out, Charsets.UTF_8)
        val time = System.currentTimeMillis()
        zip.putNextEntry(ZipEntry(CompanionPack.MANIFEST).apply { method = ZipEntry.DEFLATED; this.time = time })
        zip.write(text)
        zip.closeEntry()
        parts.forEach { part ->
            val entry = ZipEntry(part.name).apply {
                this.time = time
                if (part.kind.compressed) {
                    method = ZipEntry.DEFLATED
                } else {
                    method = ZipEntry.STORED
                    size = part.size
                    compressedSize = part.size
                    crc = part.crc
                }
            }
            zip.putNextEntry(entry)
            val crc = CRC32()
            val digest = CompanionPackReader.sha256()
            val n = pump(part, zip, crc, digest, tracker)
            if (n != part.size || crc.value != part.crc || CompanionPackReader.hex(digest) != part.sha256) {
                throw CompanionPackException(Reason.SOURCE_CHANGED, "${part.name} changed after it was measured", part.name)
            }
            zip.closeEntry()
        }
        zip.finish()
        zip.flush()
        if (out.count > limits.packBytes) packTooLarge(out.count)
        return manifest
    }

    /** The entries besides `pack.json` in the order of T1, checked against the format by building the manifest. */
    private fun parts(draft: Draft): List<Part> {
        val parts = ArrayList<Part>()
        try {
            draft.settings?.let { parts += Part(CompanionPack.SETTINGS, EntryKind.SETTINGS, it.archive) }
            draft.hostApk?.let { parts += Part(CompanionPack.hostApkEntry(it.fileName), EntryKind.HOST_APK, it) }
            draft.plugins.forEach { p -> p.apk?.let { parts += Part(CompanionPack.pluginApkEntry(p.info.packageName, it.fileName), EntryKind.PLUGIN_APK, it) } }
            draft.files?.entries?.forEach { parts += Part(CompanionPack.fileEntry(it.path), EntryKind.FILE, it.source) }
        } catch (e: IllegalArgumentException) {
            throw CompanionPackException(Reason.INVALID_MANIFEST, e.message ?: "Invalid entry", null, e)
        }
        // The manifest with placeholder digests: the same checks as a reader, before any source is read.
        manifestOf(draft, parts).validate()
        return parts
    }

    private fun manifestOf(draft: Draft, parts: List<Part>): CompanionPackManifest {
        val byName = parts.associateBy { it.name }
        fun blob(name: String) = byName.getValue(name).let { Blob(name, it.sha256.ifEmpty { PLACEHOLDER_SHA_256 }, it.size) }
        return CompanionPackManifest(
            createdAt = draft.createdAt,
            name = draft.name,
            host = draft.host.copy(apk = draft.hostApk?.let { blob(CompanionPack.hostApkEntry(it.fileName)) }),
            device = draft.device,
            plugins = draft.plugins.map { p -> p.info.copy(apk = p.apk?.let { blob(CompanionPack.pluginApkEntry(p.info.packageName, it.fileName)) }) },
            settings = draft.settings?.let { CompanionPackManifest.Settings(blob(CompanionPack.SETTINGS), it.categories, it.plugins, it.sealed, it.passwordSlot) },
            permissions = draft.permissions,
            files = draft.files?.let { f ->
                CompanionPackManifest.Files(
                    f.entries.map { e -> blob(CompanionPack.fileEntry(e.path)).let { CompanionPackManifest.FileEntry(e.path, it.sizeBytes, it.sha256) } },
                    f.policyHint,
                )
            },
        )
    }

    private fun checkSize(part: Part, size: Long) {
        val limit = if (part.kind == EntryKind.SETTINGS) limits.settingsBytes else limits.packBytes
        if (size > limit) throw CompanionPackException(Reason.TOO_LARGE, "${part.name} has $size bytes, more than $limit", part.name)
    }

    private fun packTooLarge(bytes: Long): Nothing = throw CompanionPackException(
        Reason.TOO_LARGE,
        "The pack would have about $bytes bytes, which reaches ${limits.packBytes} (section 2.4); embed fewer packages",
    )

    /** Copies a source to [sink] (when given) while measuring it; the source is closed. */
    private fun pump(part: Part, sink: OutputStream?, crc: CRC32, digest: MessageDigest, tracker: Tracker): Long {
        val buffer = ByteArray(BUFFER_SIZE)
        val input = try {
            part.source.open()
        } catch (e: IOException) {
            throw CompanionPackException(Reason.IO_ERROR, "${part.name} cannot be read: ${e.message}", part.name, e)
        }
        input.use {
            var n = 0L
            while (true) {
                tracker.checkCancelled(part.name)
                val r = try {
                    it.read(buffer)
                } catch (e: IOException) {
                    throw CompanionPackException(Reason.IO_ERROR, "${part.name} cannot be read: ${e.message}", part.name, e)
                }
                if (r < 0) return n
                n += r
                crc.update(buffer, 0, r)
                digest.update(buffer, 0, r)
                sink?.write(buffer, 0, r)
                tracker.add(r.toLong())
            }
        }
    }

    private class Tracker(private val progress: CompanionPackProgress, var total: Long) {
        var done = 0L
            private set

        fun checkCancelled(entry: String) {
            if (progress.isCancelled()) throw CompanionPackException(Reason.CANCELLED, "Cancelled", entry)
        }

        fun add(n: Long) {
            done += n
            if (done > total) total = done
            progress.onProgress(done, total)
        }
    }

    private class CountingOutputStream(out: OutputStream) : FilterOutputStream(out) {
        var count = 0L
            private set

        override fun write(b: Int) {
            out.write(b)
            count++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            count += len
        }
    }

    internal companion object {

        private const val BUFFER_SIZE = 64 * 1024

        /** What `pack.json` is assumed to take before it is written. */
        private const val MANIFEST_ESTIMATE = 64L * 1024

        private val PLACEHOLDER_SHA_256 = "0".repeat(64)

        /**
         * An upper bound of the size of a pack with entries of these names and sizes: local header, data (deflate may
         * add 5 bytes per 16 KiB block and a little more), data descriptor and central directory record per entry, and
         * the end record.
         */
        fun estimate(entries: List<Pair<String, Long>>, manifestBytes: Long): Long {
            fun entry(name: String, size: Long): Long {
                val nameBytes = name.toByteArray(Charsets.UTF_8).size
                return 30L + nameBytes + size + size / 16384 * 5 + 64 + 24 + 46 + nameBytes
            }
            return entry(CompanionPack.MANIFEST, manifestBytes) + entries.sumOf { (name, size) -> entry(name, size) } + 22
        }
    }
}
