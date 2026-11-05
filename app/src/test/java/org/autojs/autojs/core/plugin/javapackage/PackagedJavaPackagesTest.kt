package org.autojs.autojs.core.plugin.javapackage

import org.autojs.autojs.core.plugin.javapackage.PluginJavaPackageState.Installed
import org.autojs.autojs.core.plugin.javapackage.PluginJavaPackageState.NotInstalled
import org.autojs.autojs.core.plugin.javapackage.PluginJavaPackageState.Reason
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Java Libraries roadmap P2.1 (D13 / D15 / D16): the plugins a packaged app takes along for the Java packages its scripts
 * use or for "Java Libraries", the payload taken from the plugin APK, and the packages reported as not packaged.
 * zh-CN: Java Libraries ROADMAP P2.1 (D13 / D15 / D16): 打包应用为脚本用到的 Java 包或 "Java Libraries" 带上的插件, 从插件 APK 取得的载荷,
 * 以及报告为未打包的包.
 */
class PackagedJavaPackagesTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun entry(prefix: String) = PluginJavaPackageCatalog.ENTRIES.single { it.prefix == prefix }

    private val pinyin4j = entry("net.sourceforge.pinyin4j")
    private val lang3 = entry("org.apache.commons.lang3")
    private val io = entry("org.apache.commons.io")
    private val jackson = entry("com.fasterxml.jackson")

    private fun installed(
        exports: Set<String>,
        authorized: Boolean = true,
        pluginEnabled: Boolean = true,
        codePaths: List<String> = listOf("/data/app/base.apk"),
    ) = Installed(
        versionCode = 7,
        lastUpdateTime = 8,
        authorized = authorized,
        pluginEnabled = pluginEnabled,
        exports = exports,
        codePaths = codePaths,
        versionName = "1.0.0",
    )

    private fun apk(name: String, entries: Map<String, String>): File = temporaryFolder.newFile(name).also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (path, text) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
    }

    private fun unzip(bytes: ByteArray): Map<String, String> = LinkedHashMap<String, String>().also { files ->
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            generateSequence { zip.nextEntry }.forEach { files[it.name] = zip.readBytes().decodeToString() }
        }
    }

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun selectionAndScanAreMerged() {
        val libraries = lang3.packageName
        assertEquals(mapOf(pinyin4j.packageName to listOf(pinyin4j), libraries to listOf(lang3, io, jackson)), PackagedJavaPackages.wanted(setOf(pinyin4j), true))
        assertEquals(mapOf(libraries to listOf(lang3, io, jackson)), PackagedJavaPackages.wanted(setOf(jackson), true))
        assertEquals(mapOf(libraries to listOf(io, jackson)), PackagedJavaPackages.wanted(setOf(jackson, io), false))
        assertEquals(mapOf(libraries to listOf(lang3, io, jackson)), PackagedJavaPackages.wanted(emptySet(), true))
        assertTrue(PackagedJavaPackages.wanted(emptySet(), false).isEmpty())
    }

    @Test
    fun payloadTakesTheDexFilesAndJavaResourcesOnly() {
        val base = apk(
            "base.apk",
            linkedMapOf(
                "AndroidManifest.xml" to "manifest",
                "resources.arsc" to "arsc",
                "classes2.dex" to "dex2",
                "classes.dex" to "dex1",
                "res/layout/main.xml" to "layout",
                "assets/plugin-info.json" to "{}",
                "lib/arm64-v8a/libx.so" to "so",
                "META-INF/MANIFEST.MF" to "mf",
                "META-INF/CERT.SF" to "sf",
                "META-INF/CERT.RSA" to "rsa",
                "META-INF/SIG-ANDROID" to "sig",
                "META-INF/com/android/build/gradle/app-metadata.properties" to "agp",
                "META-INF/version-control-info.textproto" to "vcs",
                "META-INF/services/com.fasterxml.jackson.core.JsonFactory" to "com.fasterxml.jackson.core.JsonFactory",
                "pinyindb/unicode_to_hanyu_pinyin.txt" to "pinyin",
                "kotlin/kotlin.kotlin_builtins" to "builtins",
                "stamp-cert-sha256" to "stamp",
            ),
        )
        val split = apk("split.apk", linkedMapOf("classes.dex" to "split dex", "extra/resource.txt" to "extra", "AndroidManifest.xml" to "split manifest"))
        val bytes = PackagedJavaPackages.payloadZip(listOf(base, split))
        assertEquals(
            linkedMapOf(
                "META-INF/services/com.fasterxml.jackson.core.JsonFactory" to "com.fasterxml.jackson.core.JsonFactory",
                "classes.dex" to "dex1",
                "classes2.dex" to "dex2",
                "kotlin/kotlin.kotlin_builtins" to "builtins",
                "pinyindb/unicode_to_hanyu_pinyin.txt" to "pinyin",
                "extra/resource.txt" to "extra",
            ).toList(),
            unzip(bytes).toList(),
        )
        // The same APKs give the same bytes, so the same SHA-256.
        // zh-CN: 相同的 APK 得到相同的字节, 因此 SHA-256 相同.
        assertArrayEquals(bytes, PackagedJavaPackages.payloadZip(listOf(base, split)))
    }

    @Test
    fun unsafeEntryNamesStayOut() {
        listOf("../classes.dex", "/classes.dex", "a//b.txt", "a/./b.txt", "a\\b.txt", "dir/", "").forEach {
            assertFalse(it, PackagedJavaPackages.isPayloadEntry(it))
        }
        assertTrue(PackagedJavaPackages.isPayloadEntry("classes12.dex"))
        assertTrue(PackagedJavaPackages.isPayloadEntry("META-INF/services/x.Y"))
        assertTrue(PackagedJavaPackages.isPayloadEntry("META-INF/androidx.core_core.version"))
    }

    @Test
    fun descriptorCarriesTheSha256OfThePayload() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", PackagedJavaPackages.sha256("abc".toByteArray()))
        val zip = PackagedJavaPackages.payloadZip(listOf(apk("plugin.apk", mapOf("classes.dex" to "dex"))))
        val state = installed(exports = linkedSetOf("org.apache.commons.lang3", "org.apache.commons.io", "com.fasterxml.jackson"))
        val plan = PackagedJavaPackages.plan(PackagedJavaPackages.wanted(setOf(io), false), { state }) { zip }
        val payload = plan.payloads.single()
        assertEquals(listOf("org.apache.commons.io"), payload.prefixes)
        assertEquals(sha256(zip), payload.descriptor.sha256)
        assertEquals(zip.size.toLong(), payload.descriptor.size)
        assertTrue(plan.missing.isEmpty())

        val files = plan.files
        assertEquals(listOf("${lang3.packageName}.zip", "${lang3.packageName}.json"), files.keys.toList())
        assertArrayEquals(zip, files.getValue("${lang3.packageName}.zip"))
        val parsed = checkNotNull(PackagedJavaPackages.Descriptor.parse(files.getValue("${lang3.packageName}.json").decodeToString()))
        assertEquals(lang3.packageName, parsed.packageName)
        assertEquals("Java Libraries", parsed.title)
        assertEquals(state.exports, parsed.exports)
        assertEquals("1.0.0", parsed.versionName)
        assertEquals(7L, parsed.versionCode)
        assertEquals(sha256(zip), parsed.sha256)
        assertEquals(zip.size.toLong(), parsed.size)

        assertNull(PackagedJavaPackages.Descriptor.parse("{}"))
        assertNull(PackagedJavaPackages.Descriptor.parse("not json"))
        assertNull(PackagedJavaPackages.Descriptor.parse(parsedJson(sha256 = "xyz")))
        assertNull(PackagedJavaPackages.Descriptor.parse(parsedJson(format = 2)))
    }

    private fun parsedJson(format: Int = 1, sha256: String = "0".repeat(64)) =
        """{"format":$format,"packageName":"p","title":"t","exports":["a"],"versionName":"1","versionCode":1,"sha256":"$sha256","size":1}"""

    @Test
    fun pluginsThatCannotBeUsedAreReportedWithTheReason() {
        val calls = ArrayList<Installed>()
        val payloadOf: (Installed) -> ByteArray? = { calls += it; "zip".toByteArray() }
        val wanted = PackagedJavaPackages.wanted(setOf(pinyin4j), true)

        // Not installed / unauthorized / disabled: nothing is read, every package in use is reported.
        // zh-CN: 未安装 / 未授权 / 已禁用: 不读取任何文件, 报告每个用到的包.
        val absent = PackagedJavaPackages.plan(wanted, { NotInstalled }, payloadOf)
        assertTrue(absent.payloads.isEmpty())
        assertEquals(
            listOf(
                PackagedJavaPackages.Missing(pinyin4j.packageName, "Pinyin4j", listOf("net.sourceforge.pinyin4j"), Reason.NOT_INSTALLED, "1.4.0"),
                PackagedJavaPackages.Missing(lang3.packageName, "Java Libraries", listOf("org.apache.commons.lang3", "org.apache.commons.io", "com.fasterxml.jackson"), Reason.NOT_INSTALLED, "1.0.0"),
            ),
            absent.missing,
        )
        val allExports = setOf("net.sourceforge.pinyin4j", "org.apache.commons.lang3", "org.apache.commons.io", "com.fasterxml.jackson")
        assertEquals(
            listOf(Reason.UNAUTHORIZED, Reason.UNAUTHORIZED),
            PackagedJavaPackages.plan(wanted, { installed(allExports, authorized = false) }, payloadOf).missing.map { it.reason },
        )
        assertEquals(
            listOf(Reason.PLUGIN_DISABLED, Reason.PLUGIN_DISABLED),
            PackagedJavaPackages.plan(wanted, { installed(allExports, pluginEnabled = false) }, payloadOf).missing.map { it.reason },
        )
        assertTrue(calls.isEmpty())

        // A version that exports part of the packages is taken along for those, the others are reported as incompatible.
        // zh-CN: 只导出部分包的版本为这些包带上, 其余的包报告为不兼容.
        val partial = PackagedJavaPackages.plan(wanted, { name -> if (name == pinyin4j.packageName) NotInstalled else installed(setOf("org.apache.commons.lang3")) }, payloadOf)
        assertEquals(listOf(lang3.packageName), partial.payloads.map { it.descriptor.packageName })
        assertEquals(listOf("org.apache.commons.lang3"), partial.payloads.single().prefixes)
        assertEquals(
            listOf(
                PackagedJavaPackages.Missing(pinyin4j.packageName, "Pinyin4j", listOf("net.sourceforge.pinyin4j"), Reason.NOT_INSTALLED, "1.4.0"),
                PackagedJavaPackages.Missing(lang3.packageName, "Java Libraries", listOf("org.apache.commons.io", "com.fasterxml.jackson"), Reason.INCOMPATIBLE, "1.0.0"),
            ),
            partial.missing,
        )
        assertEquals(1, calls.size)

        // APKs that cannot be read: reported as incompatible, the build goes on.
        // zh-CN: 无法读取的 APK: 报告为不兼容, 构建照常进行.
        val unreadable = PackagedJavaPackages.plan(mapOf(pinyin4j.packageName to listOf(pinyin4j)), { installed(allExports) }) { null }
        assertTrue(unreadable.payloads.isEmpty())
        assertEquals(listOf(Reason.INCOMPATIBLE), unreadable.missing.map { it.reason })
        assertTrue(PackagedJavaPackages.Plan.EMPTY.files.isEmpty())
    }

}
