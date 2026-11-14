package org.autojs.autojs.core.companion

import org.autojs.autojs.core.companion.CompanionPack.EntryKind
import org.autojs.autojs.core.companion.CompanionPackException.Reason
import org.autojs.autojs.core.pref.archive.SettingsArchiveException
import org.autojs.autojs.core.pref.archive.SettingsArchiveReader
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

/**
 * Reads a companion pack in order, without random access (ROADMAP T3, docs/companion/pack-format-v1.md section 4):
 * [open] gives a new stream of the pack for every pass (a document `Uri` or a file in the app), which is read with
 * `ZipInputStream` from the first byte to the last, so that the heap a read takes does not depend on the size of the
 * pack (R5).
 *
 * - [manifest] reads only the first entry, which must be `pack.json` of at most [CompanionPack.Limits.manifestBytes].
 * - [verify] is the first pass: it checks every entry name against the five shapes of T1, the order, duplicates, the
 *   compression, the sizes, the SHA-256 of the settings archive and of the files (and of the packages with
 *   `hashPackages`), entries that `pack.json` does not list or lists but are missing, and the end of central directory
 *   record; with `settingsTarget` it copies the embedded settings archive there (for the import, T4) and checks that it
 *   reads as a settings archive.
 * - [session] is the second pass: [Session.extract] streams one entry (a package to install, a file to write) to a
 *   file while computing its SHA-256, and deletes the file when the digest or the size differs, the pass is cancelled
 *   or fails (T3). A session keeps its stream open and moves forward, so packages extracted in the order of the pack
 *   take one pass in all; an entry behind the position reopens the pack. Every pass checks that `pack.json` is still
 *   the one read first ([Reason.SOURCE_CHANGED]).
 *
 * Every failure is a [CompanionPackException] with a [Reason] of section 6. Pure JVM (R9).
 *
 * zh-CN: 顺序读取伴生包, 不做随机访问 (ROADMAP T3, pack-format-v1.md 第 4 节): 每一遍都由 [open] 重新打开 (应用中为文档 `Uri` 或文件),
 * 以 `ZipInputStream` 从头读到尾, 因此读取占用的堆与包的大小无关 (R5). [manifest] 只读第一个条目 (必须是不超过 1 MiB 的 `pack.json`).
 * [verify] 是第一遍: 校验每个条目名 (T1 的五种形状), 顺序, 重复, 压缩方式, 大小, 设置归档与文件的 SHA-256 (`hashPackages` 时也校验
 * 安装包), 清单未列出与列出而缺少的条目, 以及中央目录结尾记录; 给出 `settingsTarget` 时把内嵌设置归档复制到该处 (供导入, T4) 并确认它
 * 能作为设置归档读取. [session] 是第二遍: [Session.extract] 把一个条目 (要安装的安装包, 要写入的文件) 流出到文件并同时计算 SHA-256,
 * 摘要或大小不符, 取消或失败时删除该文件 (T3). 会话保持流打开并向前推进, 按包内顺序流出时总共只读一遍; 要取的条目已在当前位置之后
 * 则重新打开. 每一遍都确认 `pack.json` 仍是最初读到的那份 (`SOURCE_CHANGED`). 失败一律抛 [CompanionPackException], 原因见第 6 节.
 * 纯 JVM (R9).
 */
class CompanionPackReader @JvmOverloads constructor(
    private val open: () -> InputStream,
    private val limits: CompanionPack.Limits = CompanionPack.Limits(),
) {

    /**
     * The result of [verify]: the manifest, the copy of the settings archive when one was asked for and the pack has
     * one, the number of entries and the bytes of entry data read.
     * zh-CN: [verify] 的结果: 清单, 要求复制且包内有设置归档时的副本, 条目数与读取的条目数据字节数.
     */
    data class Verified(val manifest: CompanionPackManifest, val settingsArchive: File?, val entries: Int, val bytes: Long)

    /** SHA-256 of the bytes of `pack.json` as first read, to tell a changed source (T3). */
    @Volatile
    private var manifestDigest: String? = null

    /**
     * `pack.json`, from the first entry only; throws [CompanionPackException].
     * zh-CN: 只读第一个条目得到 `pack.json`; 失败时抛 [CompanionPackException].
     */
    fun manifest(): CompanionPackManifest = Pass().use { it.readManifest() }

    /**
     * The first pass (T3): checks the whole pack and copies the settings archive to [settingsTarget] when given;
     * [settingsTarget] is deleted when the pass fails. Throws [CompanionPackException].
     * zh-CN: 第一遍 (T3): 校验整个包, 给出 [settingsTarget] 时把设置归档复制到该处; 失败时删除 [settingsTarget]. 失败时抛
     * [CompanionPackException].
     */
    @JvmOverloads
    fun verify(settingsTarget: File? = null, hashPackages: Boolean = false, progress: CompanionPackProgress = CompanionPackProgress.NONE): Verified {
        settingsTarget?.delete()
        var success = false
        try {
            return Pass().use { it.verify(settingsTarget, hashPackages, progress) }.also { success = true }
        } finally {
            if (!success) settingsTarget?.delete()
        }
    }

    /** The second pass (T3), see [Session]. zh-CN: 第二遍 (T3), 见 [Session]. */
    fun session(): Session = Session()

    /**
     * Extracts entries in one forward pass where it can (T3); close it when done.
     * zh-CN: 尽量以一遍向前读取流出条目 (T3); 用完后关闭.
     */
    inner class Session internal constructor() : Closeable {

        private var pass: Pass? = null

        /** The manifest the session works with (read on first use). zh-CN: 会话所用的清单 (首次使用时读取). */
        var manifest: CompanionPackManifest? = null
            private set

        /**
         * Streams the entry [entry] that `pack.json` lists to [target] and returns its size; checks its size and SHA-256
         * against `pack.json` while writing and deletes [target] when they differ ([Reason.SIZE_MISMATCH],
         * [Reason.HASH_MISMATCH]), the work is cancelled ([Reason.CANCELLED]) or fails. Throws [CompanionPackException].
         * zh-CN: 把 `pack.json` 列出的条目 [entry] 流出到 [target] 并返回其大小; 写入时按 `pack.json` 校验大小与 SHA-256, 不符
         * (`SIZE_MISMATCH`, `HASH_MISMATCH`), 取消 (`CANCELLED`) 或失败时删除 [target]. 失败时抛 [CompanionPackException].
         */
        @JvmOverloads
        fun extract(entry: String, target: File, progress: CompanionPackProgress = CompanionPackProgress.NONE): Long {
            target.delete()
            var success = false
            try {
                return find(entry).let { (p, listed) -> p.extractCurrent(listed, target, progress) }.also { success = true }
            } catch (e: CompanionPackException) {
                if (e.reason != Reason.MISSING_ENTRY) closePass()
                throw e
            } catch (e: Throwable) {
                closePass()
                throw e
            } finally {
                if (!success) target.delete()
            }
        }

        /** Moves to [entry]: forward from the current position, else once more from the start. */
        private fun find(entry: String): Pair<Pass, CompanionPackManifest.Listed> {
            var fresh = false
            while (true) {
                val p = pass ?: Pass().also { pass = it; fresh = true; manifest = it.readManifest() }
                val listed = manifest!!.listed.firstOrNull { it.name == entry }
                    ?: throw IllegalArgumentException("pack.json does not list \"$entry\"")
                if (p.moveTo(entry)) return p to listed
                closePass()
                if (fresh) throw CompanionPackException(Reason.MISSING_ENTRY, "$entry is listed but missing", entry)
            }
        }

        private fun closePass() {
            pass?.close()
            pass = null
        }

        override fun close() = closePass()
    }

    /** One pass over the pack: a tracked stream, the zip stream on it and the checks of every entry. */
    private inner class Pass : Closeable {

        private val tracker = try {
            Tracker(open())
        } catch (e: IOException) {
            throw CompanionPackException(Reason.IO_ERROR, "The pack cannot be opened: ${e.message}", null, e)
        }

        private val zip = ZipInputStream(tracker, Charsets.UTF_8)

        private val buffer = ByteArray(BUFFER_SIZE)

        private val seen = HashSet<String>()

        private var entries = 0

        private var lastKind = EntryKind.MANIFEST

        private var current: ZipEntry? = null

        /** Reads the first entry, which must be `pack.json`, and checks it against the digest of the first read. */
        fun readManifest(): CompanionPackManifest {
            // next() refuses a first entry other than pack.json.
            val first = next() ?: throw CompanionPackException(Reason.NOT_A_ZIP, "Not a zip, or a zip without any entry")
            if (first.size > limits.manifestBytes) tooLarge(first.name, limits.manifestBytes)
            val digest = sha256()
            val out = ByteArrayOutputStream()
            guard(first.name) {
                copy(zip, out, digest, first.name, limits.manifestBytes, CompanionPackProgress.NONE, 0, 0) { tooLarge(first.name, limits.manifestBytes) }
            }
            val hex = hex(digest)
            val known = manifestDigest
            if (known == null) {
                manifestDigest = hex
            } else if (known != hex) {
                throw CompanionPackException(Reason.SOURCE_CHANGED, "pack.json differs from the one read before", first.name)
            }
            return CompanionPackManifest.fromText(decodeUtf8(out.toByteArray()))
        }

        fun verify(settingsTarget: File?, hashPackages: Boolean, progress: CompanionPackProgress): Verified {
            val manifest = readManifest()
            val listed = manifest.listed.associateBy { it.name }
            val total = listed.values.sumOf { it.sizeBytes }
            var done = 0L
            var settingsCopy: File? = null
            while (true) {
                val entry = next() ?: break
                val name = entry.name
                val expected = listed[name] ?: throw CompanionPackException(Reason.UNLISTED_ENTRY, "pack.json does not list $name", name)
                val kind = expected.kind
                if (kind == EntryKind.SETTINGS && entry.size > limits.settingsBytes) tooLarge(name, limits.settingsBytes)
                if (entry.size >= 0 && entry.size != expected.sizeBytes) sizeMismatch(name, entry.size, expected.sizeBytes)
                val isPackage = kind == EntryKind.HOST_APK || kind == EntryKind.PLUGIN_APK
                val digest = if (!isPackage || hashPackages) sha256() else null
                val sink: OutputStream? = if (kind == EntryKind.SETTINGS && settingsTarget != null) openTarget(settingsTarget) else null
                val n = try {
                    guard(name) { copy(zip, sink, digest, name, expected.sizeBytes, progress, done, total) { sizeMismatch(name, -1, expected.sizeBytes) } }
                } finally {
                    sink?.close()
                }
                if (n != expected.sizeBytes) sizeMismatch(name, n, expected.sizeBytes)
                if (digest != null && hex(digest) != expected.sha256) {
                    throw CompanionPackException(Reason.HASH_MISMATCH, "$name has another SHA-256 than pack.json lists", name)
                }
                done += n
                if (sink != null) settingsCopy = settingsTarget!!.also { checkSettings(it, manifest) }
            }
            checkEnd()
            listed.keys.firstOrNull { it !in seen }?.let { throw CompanionPackException(Reason.MISSING_ENTRY, "$it is listed but missing", it) }
            return Verified(manifest, settingsCopy, entries, done)
        }

        /** Moves forward to [entry]; false when the pack ends before it. */
        fun moveTo(entry: String): Boolean {
            while (true) {
                val e = next() ?: return false
                if (e.name == entry) return true
            }
        }

        fun extractCurrent(listed: CompanionPackManifest.Listed, target: File, progress: CompanionPackProgress): Long {
            val entry = current!!
            val name = entry.name
            if (!listed.kind.compressed && entry.method != ZipEntry.STORED) badCompression(name)
            if (entry.size >= 0 && entry.size != listed.sizeBytes) sizeMismatch(name, entry.size, listed.sizeBytes)
            val digest = sha256()
            val n = openTarget(target).use { out ->
                guard(name) { copy(zip, out, digest, name, listed.sizeBytes, progress, 0, listed.sizeBytes) { sizeMismatch(name, -1, listed.sizeBytes) } }
            }
            if (n != listed.sizeBytes) sizeMismatch(name, n, listed.sizeBytes)
            if (hex(digest) != listed.sha256) throw CompanionPackException(Reason.HASH_MISMATCH, "$name has another SHA-256 than pack.json lists", name)
            return n
        }

        /**
         * The next entry with the checks every pass makes: the name (T1), duplicates, the order and the compression;
         * null at the end of the local entries.
         */
        fun next(): ZipEntry? {
            val entry = guard(current?.name) {
                try {
                    zip.nextEntry
                } catch (e: IllegalArgumentException) {
                    // An entry name that is not UTF-8.
                    if (entries == 0) notFirst("an entry whose name is not UTF-8", null, e)
                    throw CompanionPackException(Reason.BAD_ENTRY_NAME, "An entry name is not UTF-8", null, e)
                } catch (e: ZipException) {
                    // Android 14 refuses names with ".." or a leading "/" for apps that target API 34 (ZipPathValidator).
                    if (e.message?.startsWith("Invalid zip entry path") == true) {
                        if (entries == 0) notFirst("an entry whose name has \"..\" or a leading \"/\"", null, e)
                        throw CompanionPackException(Reason.BAD_ENTRY_NAME, e.message!!, null, e)
                    }
                    throw e
                }
            }
            current = entry
            if (entry == null) return null
            entries++
            val name = entry.name
            // Whatever else the first entry is, it is not pack.json: the file is not a companion pack (section 4.1).
            if (entries == 1 && name != CompanionPack.MANIFEST) notFirst(name, name, null)
            val kind = CompanionPack.kindOf(name) ?: throw CompanionPackException(Reason.BAD_ENTRY_NAME, "$name is not an entry name of the format", name)
            if (entries > 1 || kind != EntryKind.MANIFEST) {
                if (!seen.add(name)) throw CompanionPackException(Reason.DUPLICATE_ENTRY, "$name is in the pack more than once", name)
                if (entries > 1 && kind.ordinal < lastKind.ordinal) {
                    throw CompanionPackException(Reason.ENTRY_ORDER, "$name comes after an entry of ${lastKind.name.lowercase()} (section 2.1)", name)
                }
            } else {
                seen.add(name)
            }
            lastKind = kind
            if (!kind.compressed && entry.method != ZipEntry.STORED) badCompression(name)
            return entry
        }

        /** Reads the central directory and the end record after the last local entry (T1: no zip64). */
        fun checkEnd() {
            guard(null) { tracker.drain() }
            val tail = tracker.tail()
            var at = -1
            for (i in tail.size - EOCD_SIZE downTo 0) {
                if (isEocd(tail, i) && i + EOCD_SIZE + le16(tail, i + 20) == tail.size) {
                    at = i
                    break
                }
            }
            if (at < 0) {
                // An end record of this pack (its central directory right before it, as many entries) that is not at
                // the end: data was appended. Packages are zips with end records of their own, which never fit.
                val appended = (tail.size - EOCD_SIZE downTo 0).any { i ->
                    isEocd(tail, i) && le16(tail, i + 10) == entries && le32(tail, i + 16) + le32(tail, i + 12) == tracker.position - (tail.size - i)
                }
                if (appended) throw CompanionPackException(Reason.CORRUPT, "Data follows the end of central directory record")
                throw CompanionPackException(Reason.TRUNCATED, "The pack ends before its end of central directory record")
            }
            val onDisk = le16(tail, at + 8)
            val total = le16(tail, at + 10)
            val size = le32(tail, at + 12)
            val offset = le32(tail, at + 16)
            if (onDisk == 0xFFFF || total == 0xFFFF || size == 0xFFFFFFFFL || offset == 0xFFFFFFFFL) {
                throw CompanionPackException(Reason.CORRUPT, "The pack is a zip64 archive (section 2.1)")
            }
            if (le16(tail, at + 4) != 0 || le16(tail, at + 6) != 0 || onDisk != total) throw CompanionPackException(Reason.CORRUPT, "The pack spans disks")
            if (total != entries) throw CompanionPackException(Reason.CORRUPT, "The central directory lists $total entries, the pack holds $entries")
            val end = tracker.position - (tail.size - at)
            if (offset + size != end) throw CompanionPackException(Reason.CORRUPT, "The central directory is not where the end record says")
        }

        private fun checkSettings(file: File, manifest: CompanionPackManifest) {
            val archive = try {
                SettingsArchiveReader({ FileInputStream(file) }).manifest()
            } catch (e: SettingsArchiveException) {
                throw CompanionPackException(Reason.INVALID_SETTINGS, "${CompanionPack.SETTINGS} is not a settings archive: ${e.message}", CompanionPack.SETTINGS, e)
            }
            val listed = manifest.settings!!
            if (archive.categories.size != listed.categories || archive.plugins.size != listed.plugins) {
                throw CompanionPackException(
                    Reason.INVALID_SETTINGS,
                    "pack.json lists ${listed.categories} categories and ${listed.plugins} plugins, the settings archive has ${archive.categories.size} and ${archive.plugins.size}",
                    CompanionPack.SETTINGS,
                )
            }
        }

        /** Maps the errors of the zip stream: an early end is [Reason.TRUNCATED], other damage [Reason.CORRUPT]. */
        private inline fun <T> guard(entry: String?, block: () -> T): T = try {
            block()
        } catch (e: CompanionPackException) {
            throw e
        } catch (e: ZipException) {
            throw damaged(entry, e)
        } catch (e: EOFException) {
            throw damaged(entry, e)
        } catch (e: IOException) {
            throw CompanionPackException(Reason.IO_ERROR, "Reading the pack failed: ${e.message}", entry, e)
        }

        private fun notFirst(what: String, entry: String?, cause: Throwable?): Nothing = throw CompanionPackException(
            Reason.MANIFEST_NOT_FIRST, "The first entry is $what, not ${CompanionPack.MANIFEST}: the file is not a companion pack", entry, cause,
        )

        private fun damaged(entry: String?, e: IOException): CompanionPackException = if (tracker.ended || e is EOFException) {
            CompanionPackException(Reason.TRUNCATED, "The pack ends early" + (entry?.let { " in $it" } ?: ""), entry, e)
        } else {
            CompanionPackException(Reason.CORRUPT, "Damaged zip data" + (entry?.let { " in $it" } ?: "") + ": ${e.message}", entry, e)
        }

        /** Copies the current entry to [sink] (when given) and [digest]; calls [over] once more than [max] bytes are read. */
        private inline fun copy(
            input: InputStream, sink: OutputStream?, digest: MessageDigest?, entry: String, max: Long,
            progress: CompanionPackProgress, base: Long, total: Long, over: () -> Nothing,
        ): Long {
            var n = 0L
            while (true) {
                if (progress.isCancelled()) throw CompanionPackException(Reason.CANCELLED, "Cancelled", entry)
                val r = input.read(buffer)
                if (r < 0) return n
                n += r
                if (n > max) over()
                digest?.update(buffer, 0, r)
                if (sink != null) {
                    try {
                        sink.write(buffer, 0, r)
                    } catch (e: IOException) {
                        throw CompanionPackException(Reason.IO_ERROR, "Writing $entry failed: ${e.message}", entry, e)
                    }
                }
                progress.onProgress(base + n, total)
            }
        }

        override fun close() {
            try {
                zip.close()
            } catch (_: IOException) {
                // Nothing to keep from a stream that is read only.
            }
        }
    }

    /**
     * Counts what the zip stream reads, tells whether the source has ended, and keeps the last bytes for the end of
     * central directory record.
     */
    private class Tracker(input: InputStream) : FilterInputStream(input) {

        var position = 0L
            private set

        var ended = false
            private set

        private val ring = ByteArray(TAIL_SIZE)

        override fun read(): Int = super.read().also { if (it < 0) ended = true else record(byteArrayOf(it.toByte()), 0, 1) }

        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also {
            if (it < 0) ended = true else if (it > 0) record(b, off, it)
        }

        override fun skip(n: Long): Long {
            val scratch = ByteArray(minOf(n, 8192L).toInt().coerceAtLeast(1))
            var left = n
            while (left > 0) {
                val r = read(scratch, 0, minOf(left, scratch.size.toLong()).toInt())
                if (r < 0) break
                left -= r
            }
            return n - left
        }

        override fun markSupported(): Boolean = false

        fun drain() {
            val scratch = ByteArray(8192)
            while (true) if (read(scratch, 0, scratch.size) < 0) break
        }

        /** The last bytes read, at most [TAIL_SIZE], in order. */
        fun tail(): ByteArray {
            val size = minOf(position, TAIL_SIZE.toLong()).toInt()
            val start = ((position - size) % TAIL_SIZE).toInt()
            return ByteArray(size).also { out ->
                val first = minOf(size, TAIL_SIZE - start)
                System.arraycopy(ring, start, out, 0, first)
                System.arraycopy(ring, 0, out, first, size - first)
            }
        }

        private fun record(b: ByteArray, off: Int, len: Int) {
            var from = off
            var count = len
            if (count > TAIL_SIZE) {
                from += count - TAIL_SIZE
                position += count - TAIL_SIZE
                count = TAIL_SIZE
            }
            val at = (position % TAIL_SIZE).toInt()
            val first = minOf(count, TAIL_SIZE - at)
            System.arraycopy(b, from, ring, at, first)
            System.arraycopy(b, from + first, ring, 0, count - first)
            position += count
        }
    }

    internal companion object {

        private const val BUFFER_SIZE = 64 * 1024

        private const val EOCD_SIZE = 22

        /** The end of central directory record with the longest comment. */
        private const val TAIL_SIZE = EOCD_SIZE + 0xFFFF

        fun sha256(): MessageDigest = MessageDigest.getInstance("SHA-256")

        fun hex(digest: MessageDigest): String = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }

        private fun isEocd(b: ByteArray, i: Int) = b[i] == 0x50.toByte() && b[i + 1] == 0x4b.toByte() && b[i + 2] == 0x05.toByte() && b[i + 3] == 0x06.toByte()

        private fun le16(b: ByteArray, i: Int): Int = (b[i].toInt() and 0xff) or ((b[i + 1].toInt() and 0xff) shl 8)

        private fun le32(b: ByteArray, i: Int): Long = le16(b, i).toLong() or (le16(b, i + 2).toLong() shl 16)

        private fun tooLarge(entry: String, limit: Long): Nothing =
            throw CompanionPackException(Reason.TOO_LARGE, "$entry is larger than $limit bytes", entry)

        private fun sizeMismatch(entry: String, actual: Long, listed: Long): Nothing = throw CompanionPackException(
            Reason.SIZE_MISMATCH,
            if (actual < 0) "$entry has more than the $listed bytes pack.json lists" else "$entry has $actual bytes, pack.json lists $listed",
            entry,
        )

        private fun badCompression(entry: String): Nothing =
            throw CompanionPackException(Reason.BAD_COMPRESSION, "$entry is compressed, the format stores it (section 2.1)", entry)

        private fun openTarget(file: File): FileOutputStream = try {
            file.parentFile?.mkdirs()
            FileOutputStream(file)
        } catch (e: IOException) {
            throw CompanionPackException(Reason.IO_ERROR, "$file cannot be written: ${e.message}", null, e)
        }

        private fun decodeUtf8(bytes: ByteArray): String = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (e: CharacterCodingException) {
            throw CompanionPackException(Reason.INVALID_MANIFEST, "pack.json is not UTF-8", CompanionPack.MANIFEST, e)
        }
    }
}
