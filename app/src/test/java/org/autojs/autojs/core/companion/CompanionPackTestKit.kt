package org.autojs.autojs.core.companion

import org.autojs.autojs.core.companion.CompanionPackManifest.Blob
import org.autojs.autojs.core.pref.TypedValue
import org.autojs.autojs.core.pref.archive.SettingsArchiveManifest
import org.autojs.autojs.core.pref.archive.SettingsArchiveWriter
import org.autojs.autojs.core.pref.archive.SettingsSnapshot
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Random
import java.util.zip.CRC32
import java.util.zip.Deflater

/**
 * Builders shared by the tests of the companion pack (docs/companion/ROADMAP.md P1.1 - P1.4): a raw zip writer that
 * can write what `ZipOutputStream` refuses (duplicate names, any name, any order, a cut end), and a standard pack whose
 * entries the tests change one at a time.
 *
 * zh-CN: 伴生包各测试共用的构造工具 (ROADMAP P1.1 - P1.4): 能写出 `ZipOutputStream` 拒绝的内容 (重复名称, 任意名称与顺序, 截断) 的
 * 原始 zip 写入器, 以及供各测试逐项改动的标准包.
 */
object CompanionPackTestKit {

    const val HOST = "org.autojs.autojs6"
    const val OFFICIAL = "31a681fcfffb3e428420cae280ded89292b12a3b0f59e19b7a73e32a8ae4c213"
    val OTHER_SIGNER = "2e64822e" + "0".repeat(56)
    const val ACE = "io.github.supermonster003.autojs6.plugin.ace.editor"
    const val PINYIN = "io.github.supermonster003.autojs6.plugin.pinyin4j"
    const val INSTALLER = CompanionPack.INSTALLER_PACKAGE
    const val TIME = "2026-11-14T21:00:00+08:00"

    /** A zip entry as [rawZip] writes it; [nameBytes] overrides the UTF-8 name (a name that is not UTF-8). */
    class RawEntry @JvmOverloads constructor(val name: String, val data: ByteArray, val stored: Boolean = true, val nameBytes: ByteArray? = null)

    fun stored(name: String, data: ByteArray) = RawEntry(name, data, stored = true)

    fun deflated(name: String, data: ByteArray) = RawEntry(name, data, stored = false)

    /** A zip of [entries] in this order with local headers, a central directory and an end record, sizes in the headers. */
    fun rawZip(entries: List<RawEntry>, comment: ByteArray = ByteArray(0)): ByteArray {
        val out = ByteArrayOutputStream()
        val central = ByteArrayOutputStream()
        entries.forEach { e ->
            val name = e.nameBytes ?: e.name.toByteArray(Charsets.UTF_8)
            val crc = CRC32().apply { update(e.data) }.value
            val body = if (e.stored) e.data else deflate(e.data)
            val offset = out.size()
            val method = if (e.stored) 0 else 8
            out.le32(0x04034b50).le16(20).le16(0x0800).le16(method).le16(0).le16(0x21)
                .le32(crc).le32(body.size.toLong()).le32(e.data.size.toLong()).le16(name.size).le16(0)
            out.write(name)
            out.write(body)
            central.le32(0x02014b50).le16(20).le16(20).le16(0x0800).le16(method).le16(0).le16(0x21)
                .le32(crc).le32(body.size.toLong()).le32(e.data.size.toLong()).le16(name.size).le16(0).le16(0)
                .le16(0).le16(0).le32(0).le32(offset.toLong())
            central.write(name)
        }
        val cenOffset = out.size()
        val cen = central.toByteArray()
        out.write(cen)
        out.le32(0x06054b50).le16(0).le16(0).le16(entries.size).le16(entries.size)
            .le32(cen.size.toLong()).le32(cenOffset.toLong()).le16(comment.size)
        out.write(comment)
        return out.toByteArray()
    }

    private fun deflate(data: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(data)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
        deflater.end()
        return out.toByteArray()
    }

    private fun ByteArrayOutputStream.le16(v: Int) = apply { write(v and 0xff); write((v shr 8) and 0xff) }

    private fun ByteArrayOutputStream.le32(v: Long) = apply { le16((v and 0xffff).toInt()); le16(((v shr 16) and 0xffff).toInt()) }

    private fun ByteArrayOutputStream.le32(v: Int) = le32(v.toLong() and 0xffffffffL)

    fun sha256(data: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it.toInt() and 0xff) }

    /**
     * A package stand-in of exactly [size] bytes: like a real package a zip (with an end record of its own, which a
     * reader of the pack must not take for the pack's), holding bytes that do not compress.
     */
    fun fakeApk(seed: Long, size: Int): ByteArray {
        require(size > FAKE_APK_OVERHEAD) { "A fake package has at least $FAKE_APK_OVERHEAD bytes" }
        val content = ByteArray(size - FAKE_APK_OVERHEAD).also { Random(seed).nextBytes(it) }
        return rawZip(listOf(stored("AndroidManifest.xml", content))).also { check(it.size == size) }
    }

    /** Local header, central record (both with the 19-byte name) and end record of [fakeApk]. */
    private const val FAKE_APK_OVERHEAD = 30 + 19 + 46 + 19 + 22

    /** A settings archive v1 written by [SettingsArchiveWriter], with [categories] categories of one entry each. */
    fun settingsArchive(categories: Int = 2): ByteArray {
        val ids = listOf("general", "console", "editor", "explorer").take(categories)
        val snapshot = SettingsSnapshot(ids.map { SettingsSnapshot.Category(it, linkedMapOf("default" to linkedMapOf("k_$it" to TypedValue("bool", true)))) })
        return ByteArrayOutputStream().also {
            SettingsArchiveWriter.write(it, snapshot, TIME, SettingsArchiveManifest.Host(HOST, 6641, "6.8.1"), SettingsArchiveManifest.Device("XQ-AT72", 31))
        }.toByteArray()
    }

    /**
     * The standard pack: a settings archive, the AutoJs6 package, 3-Setup Installer and Ace Editor embedded, Pinyin4j
     * manifest-only, a permission profile and two files. [manifest] lists [data] by entry name.
     */
    class Pack(val manifest: CompanionPackManifest, val data: Map<String, ByteArray>) {

        /** `pack.json` then the listed entries in the order of T1. */
        fun entries(manifestText: String = manifest.toText()): MutableList<RawEntry> = mutableListOf<RawEntry>().apply {
            add(deflated(CompanionPack.MANIFEST, manifestText.toByteArray(Charsets.UTF_8)))
            manifest.listed.forEach { add(RawEntry(it.name, data.getValue(it.name), stored = !it.kind.compressed)) }
        }

        fun bytes(): ByteArray = rawZip(entries())

        fun withManifest(change: (CompanionPackManifest) -> CompanionPackManifest) = Pack(change(manifest), data)
    }

    fun standardPack(): Pack {
        val settings = settingsArchive()
        val hostApk = fakeApk(1, 700)
        val installerApk = fakeApk(2, 500)
        val aceApk = fakeApk(3, 900)
        val main = "console.log('hello');\n".repeat(20).toByteArray()
        val project = """{"name": "demo"}""".toByteArray()
        val data = linkedMapOf(
            CompanionPack.SETTINGS to settings,
            "host/autojs6-v6.8.1-arm64-v8a.apk" to hostApk,
            "plugins/$INSTALLER/base.apk" to installerApk,
            "plugins/$ACE/base.apk" to aceApk,
            "files/projects/demo/main.js" to main,
            "files/projects/demo/project.json" to project,
        )
        fun blob(name: String) = Blob(name, sha256(data.getValue(name)), data.getValue(name).size.toLong())
        val manifest = CompanionPackManifest(
            createdAt = TIME,
            name = "standard",
            host = CompanionPackManifest.Host(HOST, 6641, "6.8.1", listOf("arm64-v8a"), listOf(OFFICIAL), blob("host/autojs6-v6.8.1-arm64-v8a.apk")),
            device = CompanionPackManifest.Device("XQ-AT72", 31, listOf("arm64-v8a", "armeabi-v7a", "armeabi")),
            plugins = listOf(
                CompanionPackManifest.Plugin(INSTALLER, "3-Setup Installer", 149, "1.2.2", emptyList(), 24, null, listOf(OFFICIAL), blob("plugins/$INSTALLER/base.apk")),
                CompanionPackManifest.Plugin(ACE, "Ace Editor", 393, "2.49.0", listOf("arm64-v8a"), 24, 5352, listOf(OFFICIAL), blob("plugins/$ACE/base.apk")),
                CompanionPackManifest.Plugin(PINYIN, "Pinyin4j", 40, "1.4.0", signerSha256 = listOf(OFFICIAL)),
            ),
            settings = CompanionPackManifest.Settings(blob(CompanionPack.SETTINGS), 2, 0, sealed = false, passwordSlot = false),
            permissions = CompanionPackManifest.Permissions(listOf("post_notifications", "all_files_access"), accessibilityService = true),
            files = CompanionPackManifest.Files(
                listOf(
                    CompanionPackManifest.FileEntry("projects/demo/main.js", main.size.toLong(), sha256(main)),
                    CompanionPackManifest.FileEntry("projects/demo/project.json", project.size.toLong(), sha256(project)),
                ),
            ),
        )
        return Pack(manifest, data)
    }

    fun readerOf(bytes: ByteArray, limits: CompanionPack.Limits = CompanionPack.Limits()) = CompanionPackReader({ ByteArrayInputStream(bytes) }, limits)

    /** The reason [block] fails with; fails the test when it does not. */
    fun reasonOf(block: () -> Unit): CompanionPackException.Reason = try {
        block()
        throw AssertionError("Expected a CompanionPackException")
    } catch (e: CompanionPackException) {
        e.reason
    }

    /** A fresh directory under the build directory of the module (the working directory of the JVM tests). */
    fun tempDir(name: String): File = File("build/tmp/companion-tests/$name").apply {
        deleteRecursively()
        mkdirs()
    }
}
