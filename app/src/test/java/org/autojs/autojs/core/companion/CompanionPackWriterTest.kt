package org.autojs.autojs.core.companion

import org.autojs.autojs.core.companion.CompanionPackException.Reason
import org.autojs.autojs.core.companion.CompanionPackTestKit.Pack
import org.autojs.autojs.core.companion.CompanionPackTestKit.readerOf
import org.autojs.autojs.core.companion.CompanionPackTestKit.sha256
import org.autojs.autojs.core.companion.CompanionPackTestKit.standardPack
import org.autojs.autojs.core.companion.CompanionPackTestKit.tempDir
import org.autojs.autojs.core.companion.CompanionPackWriter.Result
import org.autojs.autojs.core.companion.CompanionPackWriter.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * docs/companion/ROADMAP.md P1.3: [CompanionPackWriter] (T1): a pack written and read back, packages and the settings
 * archive STORED with the CRC, size and SHA-256 of the manifest, a definite [Result.Failed] on cancel and on errors so
 * that the caller deletes the incomplete output, and packs of 4 GiB refused before anything is written.
 *
 * zh-CN: ROADMAP P1.3: [CompanionPackWriter] (T1): 写出再读回; 安装包与设置归档为 STORED 且 CRC, 大小, SHA-256 与清单一致; 取消或出错时
 * 给出明确的 [Result.Failed] 供调用方删除半成品; 达到 4 GiB 的包在写出任何内容之前拒绝.
 */
class CompanionPackWriterTest {

    private val pack = standardPack()

    @Test
    fun aWrittenPackReadsBack() {
        val out = ByteArrayOutputStream()
        val result = CompanionPackWriter().write(draftOf(pack), out)
        result as Result.Written
        assertEquals(pack.manifest, result.manifest)
        assertEquals(out.size().toLong(), result.bytes)
        val verified = readerOf(out.toByteArray()).verify(File(tempDir("writer-roundtrip"), "settings.zip"), hashPackages = true)
        assertEquals(pack.manifest, verified.manifest)
        assertEquals(7, verified.entries)
        // The manifest-only plugin has no entry.
        assertEquals(null, result.manifest.plugins.single { it.packageName == CompanionPackTestKit.PINYIN }.apk)
        // A file target gives the same bytes.
        val file = File(tempDir("writer-file"), "pack.aj6pack")
        assertTrue(CompanionPackWriter().write(draftOf(pack), file) is Result.Written)
        readerOf(file.readBytes()).verify(hashPackages = true)
    }

    @Test
    fun packagesAndTheSettingsArchiveAreStoredWithTheDigestsOfTheManifest() {
        val file = File(tempDir("writer-stored"), "pack.aj6pack")
        val manifest = (CompanionPackWriter().write(draftOf(pack), file) as Result.Written).manifest
        ZipFile(file).use { zip ->
            val entries = zip.entries().toList()
            assertEquals(listOf(CompanionPack.MANIFEST) + manifest.listed.map { it.name }, entries.map { it.name })
            assertEquals(ZipEntry.DEFLATED, entries[0].method)
            manifest.listed.forEach { listed ->
                val entry = zip.getEntry(listed.name)
                val data = zip.getInputStream(entry).readBytes()
                assertEquals(listed.name, if (listed.kind.compressed) ZipEntry.DEFLATED else ZipEntry.STORED, entry.method)
                assertEquals(listed.name, listed.sizeBytes, entry.size)
                assertEquals(listed.name, listed.sizeBytes, data.size.toLong())
                assertEquals(listed.name, CRC32().apply { update(data) }.value, entry.crc)
                assertEquals(listed.name, listed.sha256, sha256(data))
                assertEquals(listed.name, sha256(pack.data.getValue(listed.name)), listed.sha256)
                if (!listed.kind.compressed) assertEquals(listed.name, entry.size, entry.compressedSize)
            }
        }
        // No zip64: the end record is the last 22 bytes.
        val bytes = file.readBytes()
        assertEquals(0x06054b50, java.nio.ByteBuffer.wrap(bytes, bytes.size - 22, 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).int)
    }

    @Test
    fun cancellingGivesAResultToDeleteTheIncompleteOutput() {
        // While measuring: nothing written yet.
        val measuring = cancelAfter(1)
        val early = CompanionPackWriter().write(draftOf(pack), ByteArrayOutputStream(), measuring) as Result.Failed
        assertEquals(Reason.CANCELLED, early.reason)
        assertFalse(early.outputTouched)
        // While writing: the output has bytes.
        val total = pack.data.values.sumOf { it.size }
        val writing = cancelAfter(pack.data.size + 2)
        val late = CompanionPackWriter().write(draftOf(pack), ByteArrayOutputStream(), writing) as Result.Failed
        assertEquals(Reason.CANCELLED, late.reason)
        assertTrue(late.outputTouched)
        assertTrue(writing.lastDone > total)
        // A file target is deleted.
        val file = File(tempDir("writer-cancel"), "pack.aj6pack")
        assertEquals(Reason.CANCELLED, (CompanionPackWriter().write(draftOf(pack), file, cancelAfter(pack.data.size + 2)) as Result.Failed).reason)
        assertFalse(file.exists())
    }

    @Test
    fun errorsGiveAResultToDeleteTheIncompleteOutput() {
        // A source that cannot be read.
        val unreadable = draftOf(pack).let { d -> d.copy(hostApk = Source("autojs6.apk", 10) { throw IOException("gone") }) }
        val e1 = CompanionPackWriter().write(unreadable, ByteArrayOutputStream()) as Result.Failed
        assertEquals(Reason.IO_ERROR, e1.reason)
        assertEquals("host/autojs6.apk", e1.entry)
        assertFalse(e1.outputTouched)
        // An output that fails after some bytes.
        val failing = object : OutputStream() {
            var n = 0
            override fun write(b: Int) {
                if (++n > 2000) throw IOException("no space left on device")
            }
        }
        val e2 = CompanionPackWriter().write(draftOf(pack), failing) as Result.Failed
        assertEquals(Reason.IO_ERROR, e2.reason)
        assertTrue(e2.outputTouched)
        // A source that changes between measuring and writing.
        var opens = 0
        val changing = draftOf(pack).let { d ->
            d.copy(hostApk = Source("autojs6-v6.8.1-arm64-v8a.apk", 700) { ByteArrayInputStream(CompanionPackTestKit.fakeApk(if (opens++ == 0) 1 else 2, 700)) })
        }
        val e3 = CompanionPackWriter().write(changing, ByteArrayOutputStream()) as Result.Failed
        assertEquals(Reason.SOURCE_CHANGED, e3.reason)
        assertEquals("host/autojs6-v6.8.1-arm64-v8a.apk", e3.entry)
        assertTrue(e3.outputTouched)
    }

    @Test
    fun packsOf4GiBAreRefusedBeforeWriting() {
        val neverRead = { throw AssertionError("A source of a pack that is too large must not be read") }
        val gib = 1L shl 30
        // One package of 5 GiB.
        val one = draftOf(pack).let { d -> d.copy(hostApk = Source("autojs6.apk", 5 * gib, neverRead)) }
        val e1 = CompanionPackWriter().write(one, ByteArrayOutputStream()) as Result.Failed
        assertEquals(Reason.TOO_LARGE, e1.reason)
        assertEquals("host/autojs6.apk", e1.entry)
        assertFalse(e1.outputTouched)
        // Two packages of 2.1 GiB, each below the limit.
        val two = draftOf(pack).let { d ->
            d.copy(
                hostApk = Source("autojs6.apk", 2 * gib + gib / 10, neverRead),
                plugins = d.plugins.map { if (it.apk != null) it.copy(apk = Source("base.apk", 2 * gib + gib / 10, neverRead)) else it },
            )
        }
        val e2 = CompanionPackWriter().write(two, ByteArrayOutputStream()) as Result.Failed
        assertEquals(Reason.TOO_LARGE, e2.reason)
        assertFalse(e2.outputTouched)
        // Just below 4 GiB counting the headers is refused as well.
        val edge = draftOf(pack).let { d -> d.copy(hostApk = Source("autojs6.apk", CompanionPack.MAX_PACK_BYTES - 100, neverRead)) }
        assertEquals(Reason.TOO_LARGE, (CompanionPackWriter().write(edge, ByteArrayOutputStream()) as Result.Failed).reason)
        // A settings archive of more than 16 MiB.
        val settings = draftOf(pack).let { d -> d.copy(settings = d.settings!!.copy(archive = Source("archive.zip", CompanionPack.MAX_SETTINGS_BYTES + 1, neverRead))) }
        assertEquals(Reason.TOO_LARGE, (CompanionPackWriter().write(settings, ByteArrayOutputStream()) as Result.Failed).reason)
        // Without size hints: refused after measuring, still before writing.
        val large = CompanionPackTestKit.fakeApk(5, 100_000)
        val unhinted = draftOf(pack, hints = false).copy(hostApk = Source("autojs6.apk") { ByteArrayInputStream(large) })
        val e3 = CompanionPackWriter(CompanionPack.Limits(packBytes = 100_000)).write(unhinted, ByteArrayOutputStream()) as Result.Failed
        assertEquals(Reason.TOO_LARGE, e3.reason)
        assertFalse(e3.outputTouched)
        // pack.json beyond its limit.
        val e4 = CompanionPackWriter(CompanionPack.Limits(manifestBytes = 1000)).write(draftOf(pack), ByteArrayOutputStream()) as Result.Failed
        assertEquals(Reason.TOO_LARGE, e4.reason)
        assertEquals(CompanionPack.MANIFEST, e4.entry)
        assertFalse(e4.outputTouched)
    }

    @Test
    fun draftsTheFormatRefusesAreInvalid() {
        val base = draftOf(pack)
        val files = base.files!!
        val cases = listOf(
            base.copy(hostApk = Source("autojs6.zip", 10) { ByteArrayInputStream(ByteArray(10)) }),
            base.copy(files = files.copy(entries = files.entries + CompanionPackWriter.Files.Entry("../evil.js", files.entries[0].source))),
            base.copy(files = files.copy(entries = files.entries + CompanionPackWriter.Files.Entry("Projects/Demo/Main.js", files.entries[0].source))),
            base.copy(plugins = base.plugins + base.plugins[1]),
            base.copy(createdAt = "yesterday"),
        )
        cases.forEach { draft ->
            val result = CompanionPackWriter().write(draft, ByteArrayOutputStream()) as Result.Failed
            assertEquals(Reason.INVALID_MANIFEST, result.reason)
            assertFalse(result.outputTouched)
        }
    }

    @Test
    fun progressCoversMeasuringAndWriting() {
        var last = 0L to 0L
        CompanionPackWriter().write(draftOf(pack), ByteArrayOutputStream(), object : CompanionPackProgress {
            override fun onProgress(done: Long, total: Long) {
                assertTrue(done >= last.first && done <= total)
                last = done to total
            }
        }) as Result.Written
        val sum = pack.data.values.sumOf { it.size.toLong() }
        assertEquals(2 * sum to 2 * sum, last)
    }

    // ----------------------------------------------------------------------------------------------------- helpers

    private class CancelAfter(private val calls: Int) : CompanionPackProgress {
        var seen = 0
        var lastDone = 0L
        override fun isCancelled(): Boolean = seen >= calls
        override fun onProgress(done: Long, total: Long) {
            seen++
            lastDone = done
        }
    }

    /** Cancels once [calls] buffers were reported (each source of the standard pack fits in one buffer). */
    private fun cancelAfter(calls: Int) = CancelAfter(calls)

    companion object {

        /** The draft that writes the standard pack again. */
        fun draftOf(pack: Pack, hints: Boolean = true): CompanionPackWriter.Draft {
            val m = pack.manifest
            fun source(name: String): Source {
                val data = pack.data.getValue(name)
                return Source(name.substringAfterLast('/'), if (hints) data.size.toLong() else null) { ByteArrayInputStream(data) }
            }
            return CompanionPackWriter.Draft(
                createdAt = m.createdAt,
                name = m.name,
                host = m.host.copy(apk = null),
                device = m.device,
                plugins = m.plugins.map { p -> CompanionPackWriter.Plugin(p.copy(apk = null), p.apk?.let { source(it.file) }) },
                hostApk = m.host.apk?.let { source(it.file) },
                settings = m.settings?.let { CompanionPackWriter.Settings(source(it.archive.file), it.categories, it.plugins, it.sealed, it.passwordSlot) },
                permissions = m.permissions,
                files = m.files?.let { f -> CompanionPackWriter.Files(f.entries.map { CompanionPackWriter.Files.Entry(it.path, source(it.entry)) }, f.policyHint) },
            )
        }
    }
}
