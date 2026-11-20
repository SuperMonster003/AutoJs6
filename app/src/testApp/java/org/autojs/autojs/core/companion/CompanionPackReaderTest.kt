package org.autojs.autojs.core.companion

import org.autojs.autojs.core.companion.CompanionPackException.Reason
import org.autojs.autojs.core.companion.CompanionPackTestKit.ACE
import org.autojs.autojs.core.companion.CompanionPackTestKit.INSTALLER
import org.autojs.autojs.core.companion.CompanionPackTestKit.RawEntry
import org.autojs.autojs.core.companion.CompanionPackTestKit.deflated
import org.autojs.autojs.core.companion.CompanionPackTestKit.rawZip
import org.autojs.autojs.core.companion.CompanionPackTestKit.readerOf
import org.autojs.autojs.core.companion.CompanionPackTestKit.reasonOf
import org.autojs.autojs.core.companion.CompanionPackTestKit.sha256
import org.autojs.autojs.core.companion.CompanionPackTestKit.standardPack
import org.autojs.autojs.core.companion.CompanionPackTestKit.stored
import org.autojs.autojs.core.companion.CompanionPackTestKit.tempDir
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * docs/companion/ROADMAP.md P1.2: [CompanionPackReader] (T3) on packs built entry by entry: the standard pack, `pack.json`
 * not first, duplicate entries, `..`, absolute names and backslashes, `pack.json` and the settings archive beyond their
 * limits, cut packs, entries listed but missing and entries not listed, packages whose SHA-256 differs when they are
 * extracted; every case gives one definite [Reason]. The heap of a 200 MB pack is measured in [CompanionPackHeapTest].
 *
 * zh-CN: ROADMAP P1.2: 用逐条目构造的包测试 [CompanionPackReader] (T3): 标准包, `pack.json` 不在第一个, 重复条目, `..`, 绝对路径与反斜杠,
 * 超限的 `pack.json` 与设置归档, 截断, 清单列出而缺少与清单未列出的条目, 流出时 SHA-256 不符的安装包; 每种情况给出确定的错误码. 200 MB
 * 包的堆占用见 [CompanionPackHeapTest].
 */
class CompanionPackReaderTest {

    private val pack = standardPack()

    private val bytes = pack.bytes()

    private val aceEntry = "plugins/$ACE/base.apk"

    private val installerEntry = "plugins/$INSTALLER/base.apk"

    @Test
    fun readsTheStandardPack() {
        val reader = readerOf(bytes)
        assertEquals(pack.manifest, reader.manifest())
        val dir = tempDir("reader-standard")
        val settings = File(dir, "settings.zip")
        val verified = reader.verify(settings, hashPackages = true)
        assertEquals(pack.manifest, verified.manifest)
        assertEquals(7, verified.entries)
        assertEquals(pack.data.values.sumOf { it.size.toLong() }, verified.bytes)
        assertEquals(settings, verified.settingsArchive)
        assertArrayEquals(pack.data.getValue(CompanionPack.SETTINGS), settings.readBytes())
        // Without a target the settings archive is checked but not kept.
        assertNull(reader.verify().settingsArchive)
    }

    @Test
    fun readsTheManifestFromTheFirstEntryOnly() {
        // Everything after pack.json is cut: the manifest still reads, the pack does not verify.
        val cut = bytes.copyOf(offsetOfData(bytes, CompanionPack.SETTINGS) + 10)
        assertEquals(pack.manifest, readerOf(cut).manifest())
        assertEquals(Reason.TRUNCATED, reasonOf { readerOf(cut).verify() })
    }

    @Test
    fun aPackWhoseFirstEntryIsNotPackJsonIsRefused() {
        val swapped = pack.entries().also { it.add(1, it.removeAt(0)) }
        assertEquals(Reason.MANIFEST_NOT_FIRST, reasonOf { readerOf(rawZip(swapped)).manifest() })
        assertEquals(Reason.MANIFEST_NOT_FIRST, reasonOf { readerOf(rawZip(swapped)).verify() })
        // A zip without pack.json, such as a settings archive.
        assertEquals(Reason.MANIFEST_NOT_FIRST, reasonOf { readerOf(pack.data.getValue(CompanionPack.SETTINGS)).manifest() })
    }

    @Test
    fun anythingButAZipIsRefused() {
        assertEquals(Reason.NOT_A_ZIP, reasonOf { readerOf(ByteArray(0)).manifest() })
        assertEquals(Reason.NOT_A_ZIP, reasonOf { readerOf("{\"format\": \"autojs6-companion-pack\"}".toByteArray()).verify() })
        // An empty zip: only an end record.
        assertEquals(Reason.NOT_A_ZIP, reasonOf { readerOf(rawZip(emptyList())).verify() })
    }

    @Test
    fun duplicateEntriesAreRefused() {
        assertEquals(Reason.DUPLICATE_ENTRY, reasonOf { verify(pack.entries().also { it.add(2, it[1]) }) })
        assertEquals(Reason.DUPLICATE_ENTRY, reasonOf { verify(pack.entries().also { it.add(it[it.lastIndex]) }) })
        // A second pack.json.
        assertEquals(Reason.DUPLICATE_ENTRY, reasonOf { verify(pack.entries().also { it.add(1, it[0]) }) })
    }

    @Test
    fun entryNamesOutsideTheFormatAreRefused() {
        val names = listOf(
            "files/../evil.js", "files/projects/../../evil.js", "../evil.js", "/etc/evil.js", "/files/evil.js", "files\\evil.js",
            "files/projects\\evil.js", "files/projects/", "files//evil.js", "extra/readme.txt", "host/autojs6.zip", "plugins/$ACE/lib/a.so",
        )
        names.forEach { name ->
            assertEquals(name, Reason.BAD_ENTRY_NAME, reasonOf { verify(pack.entries().also { it.add(deflated(name, "x".toByteArray())) }) })
            // As the first entry, the file is not a companion pack at all (section 4.1).
            assertEquals(name, Reason.MANIFEST_NOT_FIRST, reasonOf { readerOf(rawZip(listOf(deflated(name, "x".toByteArray())))).manifest() })
        }
        // A name that is not UTF-8.
        val latin = RawEntry("files/x.js", "x".toByteArray(), stored = false, nameBytes = byteArrayOf(0x66, 0x69, 0x6c, 0x65, 0x73, 0x2f, 0xe9.toByte(), 0x2e, 0x6a, 0x73))
        assertEquals(Reason.BAD_ENTRY_NAME, reasonOf { verify(pack.entries().also { it.add(latin) }) })
        assertEquals(Reason.MANIFEST_NOT_FIRST, reasonOf { readerOf(rawZip(listOf(latin) + pack.entries())).manifest() })
    }

    @Test
    fun entriesOutOfOrderAreRefused() {
        // A file before the packages.
        assertEquals(Reason.ENTRY_ORDER, reasonOf { verify(pack.entries().also { it.add(2, it.removeAt(it.lastIndex)) }) })
        // The AutoJs6 package after a plugin package.
        assertEquals(Reason.ENTRY_ORDER, reasonOf { verify(pack.entries().also { it.add(3, it.removeAt(2)) }) })
        // The settings archive last.
        assertEquals(Reason.ENTRY_ORDER, reasonOf { verify(pack.entries().also { it.add(it.removeAt(1)) }) })
        // Plugins in another order than pack.json lists them are fine.
        verify(pack.entries().also { it.add(3, it.removeAt(4)) })
    }

    @Test
    fun packagesAndTheSettingsArchiveMustBeStored() {
        listOf(aceEntry, CompanionPack.SETTINGS, "host/autojs6-v6.8.1-arm64-v8a.apk").forEach { name ->
            val entries = pack.entries().map { if (it.name == name) deflated(it.name, it.data) else it }
            assertEquals(name, Reason.BAD_COMPRESSION, reasonOf { verify(entries) })
        }
        // pack.json and files may be stored.
        verify(pack.entries().map { if (it.name.startsWith("files/") || it.name == CompanionPack.MANIFEST) stored(it.name, it.data) else it })
    }

    @Test
    fun aManifestBeyondItsLimitIsTooLarge() {
        // 1 MiB of name: deflates to a few KB, inflates beyond the limit.
        val big = pack.withManifest { it.copy(name = "x".repeat(CompanionPack.MAX_MANIFEST_BYTES.toInt())) }
        val e = assertThrows(CompanionPackException::class.java) { readerOf(big.bytes()).manifest() }
        assertEquals(Reason.TOO_LARGE, e.reason)
        assertEquals(CompanionPack.MANIFEST, e.entry)
        assertTrue(big.bytes().size < 64 * 1024)
        // The size in the local header is checked before inflating.
        assertEquals(Reason.TOO_LARGE, reasonOf { readerOf(bytes, CompanionPack.Limits(manifestBytes = 1000)).manifest() })
    }

    @Test
    fun aSettingsArchiveBeyondItsLimitIsTooLarge() {
        // pack.json lists more than 16 MiB.
        assertEquals(Reason.TOO_LARGE, reasonOf { readerOf(manifestOnly(pack.withManifest { m -> m.copy(settings = m.settings!!.copy(archive = m.settings.archive.copy(sizeBytes = CompanionPack.MAX_SETTINGS_BYTES + 1))) })).verify() })
        // pack.json lists a valid size, the entry has 16 MiB + 1.
        val huge = ByteArray((CompanionPack.MAX_SETTINGS_BYTES + 1).toInt())
        val entries = pack.entries().map { if (it.name == CompanionPack.SETTINGS) stored(it.name, huge) else it }
        val e = assertThrows(CompanionPackException::class.java) { readerOf(rawZip(entries)).verify() }
        assertEquals(Reason.TOO_LARGE, e.reason)
        assertEquals(CompanionPack.SETTINGS, e.entry)
        // A smaller limit of the reader.
        assertEquals(Reason.TOO_LARGE, reasonOf { readerOf(bytes, CompanionPack.Limits(settingsBytes = 100)).verify() })
    }

    @Test
    fun cutPacksAreTruncated() {
        val inPackage = offsetOfData(bytes, aceEntry) + 100
        val inManifest = offsetOfData(bytes, CompanionPack.MANIFEST) + 20
        val inHeader = offsetOfData(bytes, installerEntry) - installerEntry.length - 10
        val cenStart = endOfLocalEntries(bytes)
        listOf(
            "in a package" to inPackage,
            "in pack.json" to inManifest,
            "in a local header" to inHeader,
            "at the start of the central directory" to cenStart,
            "in the central directory" to cenStart + 30,
            "in the end record" to bytes.size - 5,
        ).forEach { (where, at) -> assertEquals(where, Reason.TRUNCATED, reasonOf { readerOf(bytes.copyOf(at)).verify() }) }
        // Extracting from a cut pack.
        assertEquals(Reason.TRUNCATED, reasonOf { readerOf(bytes.copyOf(inPackage)).session().use { it.extract(aceEntry, File(tempDir("reader-cut"), "a.apk")) } })
    }

    @Test
    fun damagedPacksAreCorrupt() {
        // A byte of a stored package: its CRC no longer fits.
        val flipped = bytes.copyOf().also { it[offsetOfData(bytes, aceEntry) + 5] = (it[offsetOfData(bytes, aceEntry) + 5].toInt() xor 0x5a).toByte() }
        assertEquals(Reason.CORRUPT, reasonOf { readerOf(flipped).verify() })
        // Data after the end record.
        assertEquals(Reason.CORRUPT, reasonOf { readerOf(bytes + "junk".toByteArray()).verify() })
        // The end record counts another number of entries.
        val count = bytes.copyOf().also { it[it.size - 22 + 8] = 8; it[it.size - 22 + 10] = 8 }
        assertEquals(Reason.CORRUPT, reasonOf { readerOf(count).verify() })
        // The end record points elsewhere.
        val offset = bytes.copyOf().also { it[it.size - 22 + 16] = (it[it.size - 22 + 16] + 1).toByte() }
        assertEquals(Reason.CORRUPT, reasonOf { readerOf(offset).verify() })
        // A zip comment is fine.
        readerOf(rawZip(pack.entries(), "made by hand".toByteArray())).verify()
    }

    @Test
    fun listedEntriesThatAreMissingAreRefused() {
        listOf(aceEntry, CompanionPack.SETTINGS, "files/projects/demo/project.json").forEach { name ->
            val e = assertThrows(CompanionPackException::class.java) { verify(pack.entries().filter { it.name != name }) }
            assertEquals(name, Reason.MISSING_ENTRY, e.reason)
            assertEquals(name, e.entry)
        }
        // Extracting a missing entry.
        val withoutAce = rawZip(pack.entries().filter { it.name != aceEntry })
        assertEquals(Reason.MISSING_ENTRY, reasonOf { readerOf(withoutAce).session().use { it.extract(aceEntry, File(tempDir("reader-missing"), "a.apk")) } })
    }

    @Test
    fun entriesThatAreNotListedAreRefused() {
        val e = assertThrows(CompanionPackException::class.java) { verify(pack.entries().also { it.add(deflated("files/projects/demo/extra.js", "x".toByteArray())) }) }
        assertEquals(Reason.UNLISTED_ENTRY, e.reason)
        assertEquals("files/projects/demo/extra.js", e.entry)
        // A package of a manifest-only plugin.
        assertEquals(Reason.UNLISTED_ENTRY, reasonOf { verify(pack.entries().also { it.add(5, stored("plugins/${CompanionPackTestKit.PINYIN}/base.apk", ByteArray(10))) }) })
        // A settings archive pack.json does not mention.
        assertEquals(Reason.UNLISTED_ENTRY, reasonOf { verify(pack.withManifest { it.copy(settings = null) }.entries().also { it.add(1, stored(CompanionPack.SETTINGS, ByteArray(10))) }) })
    }

    @Test
    fun sizesAndDigestsAreChecked() {
        val main = "files/projects/demo/main.js"
        fun replaced(name: String, data: ByteArray) = pack.entries(pack.manifest.toText()).map { if (it.name == name) RawEntry(name, data, it.stored) else it }
        val mainData = pack.data.getValue(main)
        // Same size, other content.
        assertEquals(Reason.HASH_MISMATCH, reasonOf { verify(replaced(main, mainData.copyOf().also { it[0] = 'C'.code.toByte() })) })
        // Other size, deflated and stored.
        assertEquals(Reason.SIZE_MISMATCH, reasonOf { verify(replaced(main, mainData + byteArrayOf(1))) })
        assertEquals(Reason.SIZE_MISMATCH, reasonOf { verify(replaced(main, mainData.copyOf(10))) })
        assertEquals(Reason.SIZE_MISMATCH, reasonOf { verify(replaced(aceEntry, ByteArray(901))) })
        // A package with the same size and another digest: the first pass checks its CRC and size, the digest with
        // hashPackages, and extracting it always does (T3).
        val otherAce = rawZip(replaced(aceEntry, CompanionPackTestKit.fakeApk(99, 900)))
        readerOf(otherAce).verify()
        assertEquals(Reason.HASH_MISMATCH, reasonOf { readerOf(otherAce).verify(hashPackages = true) })
        val target = File(tempDir("reader-hash"), "ace.apk")
        val e = assertThrows(CompanionPackException::class.java) { readerOf(otherAce).session().use { it.extract(aceEntry, target) } }
        assertEquals(Reason.HASH_MISMATCH, e.reason)
        assertEquals(aceEntry, e.entry)
        assertFalse(target.exists())
        // The settings archive is always hashed.
        val settings = pack.data.getValue(CompanionPack.SETTINGS)
        assertEquals(Reason.HASH_MISMATCH, reasonOf { verify(replaced(CompanionPack.SETTINGS, settings.copyOf().also { it[it.size - 1] = 1 })) })
    }

    @Test
    fun theSettingsArchiveMustReadAsOne() {
        val dir = tempDir("reader-settings")
        val noise = CompanionPackTestKit.fakeApk(7, 600)
        val notAnArchive = pack.withManifest { m -> m.copy(settings = m.settings!!.copy(archive = m.settings.archive.copy(sha256 = sha256(noise), sizeBytes = 600))) }
        val entries = notAnArchive.entries().map { if (it.name == CompanionPack.SETTINGS) stored(it.name, noise) else it }
        val target = File(dir, "settings.zip")
        assertEquals(Reason.INVALID_SETTINGS, reasonOf { readerOf(rawZip(entries)).verify(target) })
        assertFalse(target.exists())
        // Without a copy it is only hashed.
        readerOf(rawZip(entries)).verify()
        // pack.json counts another number of categories.
        val counts = pack.withManifest { m -> m.copy(settings = m.settings!!.copy(categories = 3)) }
        assertEquals(Reason.INVALID_SETTINGS, reasonOf { readerOf(counts.bytes()).verify(target) })
    }

    @Test
    fun aSessionExtractsInOrderInOnePass() {
        var opens = 0
        val reader = CompanionPackReader({ opens++; ByteArrayInputStream(bytes) })
        val dir = tempDir("reader-session")
        reader.session().use { session ->
            listOf(installerEntry, aceEntry, "files/projects/demo/main.js", "files/projects/demo/project.json").forEach { name ->
                val target = File(dir, name.substringAfterLast('/'))
                assertEquals(pack.data.getValue(name).size.toLong(), session.extract(name, target))
                assertArrayEquals(name, pack.data.getValue(name), target.readBytes())
            }
            assertEquals(1, opens)
            // An entry behind the position opens the pack again.
            session.extract(CompanionPack.SETTINGS, File(dir, "settings.zip"))
            assertEquals(2, opens)
            assertEquals(pack.manifest, session.manifest)
            assertThrows(IllegalArgumentException::class.java) { session.extract("files/none.js", File(dir, "none.js")) }
        }
    }

    @Test
    fun aChangedSourceIsNoticed() {
        var current = bytes
        val reader = CompanionPackReader({ ByteArrayInputStream(current) })
        reader.manifest()
        current = pack.withManifest { it.copy(name = "changed") }.bytes()
        assertEquals(Reason.SOURCE_CHANGED, reasonOf { reader.session().use { it.extract(aceEntry, File(tempDir("reader-changed"), "a.apk")) } })
        assertEquals(Reason.SOURCE_CHANGED, reasonOf { reader.verify() })
    }

    @Test
    fun cancellingDeletesWhatWasWritten() {
        val dir = tempDir("reader-cancel")
        val target = File(dir, "ace.apk")
        val cancelOnFirstProgress = object : CompanionPackProgress {
            var cancelled = false
            override fun isCancelled() = cancelled
            override fun onProgress(done: Long, total: Long) {
                cancelled = true
            }
        }
        val e = assertThrows(CompanionPackException::class.java) { readerOf(bytes).session().use { it.extract(aceEntry, target, cancelOnFirstProgress) } }
        assertEquals(Reason.CANCELLED, e.reason)
        assertFalse(target.exists())
        val settings = File(dir, "settings.zip")
        cancelOnFirstProgress.cancelled = false
        assertEquals(Reason.CANCELLED, reasonOf { readerOf(bytes).verify(settings, progress = cancelOnFirstProgress) })
        assertFalse(settings.exists())
    }

    @Test
    fun progressCountsTheListedBytes() {
        var last = 0L to 0L
        readerOf(bytes).verify(progress = object : CompanionPackProgress {
            override fun onProgress(done: Long, total: Long) {
                assertTrue(done >= last.first)
                last = done to total
            }
        })
        val total = pack.data.values.sumOf { it.size.toLong() }
        assertEquals(total to total, last)
    }

    @Test
    fun aSourceThatFailsIsAnIoError() {
        assertEquals(Reason.IO_ERROR, reasonOf { CompanionPackReader({ throw IOException("gone") }).manifest() })
        val failing = CompanionPackReader({
            object : InputStream() {
                val inner = ByteArrayInputStream(bytes)
                var read = 0
                override fun read(): Int = if (read++ > 3000) throw IOException("broken pipe") else inner.read()
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    if (read > 3000) throw IOException("broken pipe")
                    return inner.read(b, off, minOf(len, 100)).also { if (it > 0) read += it }
                }
            }
        })
        assertEquals(Reason.IO_ERROR, reasonOf { failing.verify() })
    }

    // ----------------------------------------------------------------------------------------------------- helpers

    private fun verify(entries: List<RawEntry>) = readerOf(rawZip(entries)).verify(File(tempDir("reader-verify"), "settings.zip"))

    /** A zip of the encoded manifest only (for manifests whose entries would not be read). */
    private fun manifestOnly(p: CompanionPackTestKit.Pack): ByteArray = rawZip(p.entries())

    /** The offset of the data of the local entry [name] (no extra field in [rawZip]). */
    private fun offsetOfData(zip: ByteArray, name: String): Int {
        val needle = name.toByteArray(Charsets.UTF_8)
        val text = String(zip, Charsets.ISO_8859_1)
        val at = text.indexOf(String(needle, Charsets.ISO_8859_1))
        require(at > 0) { "$name not found" }
        return at + needle.size
    }

    /** Where the central directory starts, from the end record. */
    private fun endOfLocalEntries(zip: ByteArray): Int {
        val at = zip.size - 22 + 16
        return (zip[at].toInt() and 0xff) or ((zip[at + 1].toInt() and 0xff) shl 8) or ((zip[at + 2].toInt() and 0xff) shl 16) or ((zip[at + 3].toInt() and 0xff) shl 24)
    }
}
