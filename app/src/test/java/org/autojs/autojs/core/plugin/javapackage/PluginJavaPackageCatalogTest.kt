package org.autojs.autojs.core.plugin.javapackage

import org.autojs.autojs.core.plugin.javapackage.PluginJavaPackageState.Installed
import org.autojs.autojs.core.plugin.javapackage.PluginJavaPackageState.NotInstalled
import org.autojs.autojs.core.plugin.javapackage.PluginJavaPackageState.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The catalog of the Java packages that official plugins export and of the retired ones ([PluginJavaPackageCatalog]), and the
 * answer for an entry in each state ([PluginJavaPackageState]).
 * zh-CN: 官方插件导出的 Java 包与已不再内置的包的登记表 ([PluginJavaPackageCatalog]), 以及各状态下对登记项的回答 ([PluginJavaPackageState]).
 */
class PluginJavaPackageCatalogTest {

    private val pinyin4j = PluginJavaPackageCatalog.ENTRIES.single { it.prefix == "net.sourceforge.pinyin4j" }

    private val javaLibraries = JAVA_LIBRARIES_PREFIXES.map { prefix -> PluginJavaPackageCatalog.ENTRIES.single { it.prefix == prefix } }

    private fun installed(
        authorized: Boolean = true,
        pluginEnabled: Boolean = true,
        exports: Set<String> = setOf("net.sourceforge.pinyin4j"),
        codePaths: List<String> = listOf("/data/app/base.apk"),
    ) = Installed(versionCode = 1, lastUpdateTime = 2, authorized = authorized, pluginEnabled = pluginEnabled, exports = exports, codePaths = codePaths)

    @Test
    fun entryOfMatchesThePackageItsClassesAndSubpackages() {
        listOf(
            "net.sourceforge.pinyin4j",
            "net.sourceforge.pinyin4j.PinyinHelper",
            "net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat",
            "net.sourceforge.pinyin4j.format.exception.BadHanyuPinyinOutputFormatCombination",
            "net.sourceforge.pinyin4j.format.HanyuPinyinCaseType\$Inner",
        ).forEach { assertSame(it, pinyin4j, PluginJavaPackageCatalog.entryOf(it)) }
    }

    @Test
    fun entryOfIgnoresOtherNames() {
        listOf(
            "net", "net.sourceforge", "net.sourceforge.pinyin4jx", "net.sourceforge.pinyin4jx.PinyinHelper", "net.sourceforge.Pinyin4j",
            "java.lang.String", "android.widget.Toast", "com.stardust.pio.PFiles", "", ".",
        ).forEach { assertNull(it, PluginJavaPackageCatalog.entryOf(it)) }
    }

    @Test
    fun parseExportsSplitsOnCommas() {
        assertEquals(setOf("net.sourceforge.pinyin4j"), PluginJavaPackageCatalog.parseExports("net.sourceforge.pinyin4j"))
        assertEquals(setOf("a.b", "c.d"), PluginJavaPackageCatalog.parseExports(" a.b , c.d ,, "))
        assertEquals(emptySet<String>(), PluginJavaPackageCatalog.parseExports(null))
        assertEquals(emptySet<String>(), PluginJavaPackageCatalog.parseExports(""))
    }

    @Test
    fun everyEntryNamesAnOfficialPluginOnce() {
        val prefixes = PluginJavaPackageCatalog.ENTRIES.map { it.prefix }
        assertEquals(prefixes.distinct(), prefixes)
        PluginJavaPackageCatalog.ENTRIES.forEach { entry ->
            assertTrue(entry.packageName, entry.packageName.startsWith("io.github.supermonster003.autojs6.plugin."))
            assertTrue(entry.prefix, PROTECTED.none { entry.prefix == it || entry.prefix.startsWith("$it.") })
            assertTrue(entry.minVersionName, Regex("""\d+\.\d+\.\d+""").matches(entry.minVersionName))
        }
    }

    @Test
    fun itemOfPrefersTheLongestPackage() {
        val retired = { prefix: String -> PluginJavaPackageCatalog.RETIRED.single { it.prefix == prefix } }
        mapOf(
            "com.google.mlkit.vision.barcode.BarcodeScanning" to "com.google.mlkit.vision.barcode",
            "com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions" to "com.google.mlkit.vision.text",
            "com.google.mlkit.vision.common.InputImage" to "com.google.mlkit",
            "com.ibm.icu.text.Transliterator" to "com.ibm.icu",
            "javax.mail.internet.MimeMessage" to "javax.mail",
            "com.zqc.opencc.android.lib.ChineseConverter" to "com.zqc.opencc",
        ).forEach { (name, prefix) -> assertSame(name, retired(prefix), PluginJavaPackageCatalog.itemOf(name)) }
        listOf("com.google.mlkitx.Foo", "org.apache.commons.text.StringEscapeUtils", "javax.crypto.Cipher", "javax.mailx.Session").forEach {
            assertNull(it, PluginJavaPackageCatalog.itemOf(it))
        }
        assertNull(PluginJavaPackageCatalog.entryOf("com.ibm.icu.text.Transliterator"))
        assertNull(PluginJavaPackageCatalog.retiredOf("net.sourceforge.pinyin4j.PinyinHelper"))
        assertSame(pinyin4j, PluginJavaPackageCatalog.itemOf("net.sourceforge.pinyin4j.PinyinHelper"))
    }

    /** Java Libraries 1.0.0 took over Commons Lang3, Commons IO and Jackson: exported entries now, no longer retired. */
    @Test
    fun javaLibrariesExportsCommonsLang3CommonsIoAndJackson() {
        javaLibraries.forEach { entry ->
            assertEquals(entry.prefix, JAVA_LIBRARIES, entry.packageName)
            assertEquals(entry.prefix, "java-libraries", entry.engine)
            assertEquals(entry.prefix, "Java Libraries", entry.title)
            assertEquals(entry.prefix, "1.0.0", entry.minVersionName)
            assertNull(entry.prefix, PluginJavaPackageCatalog.RETIRED.firstOrNull { it.prefix == entry.prefix })
        }
        // The representative classes of the plugin (its ROADMAP, appendix C), by package.
        mapOf(
            "org.apache.commons.lang3.StringUtils" to 0,
            "org.apache.commons.lang3.time.DateFormatUtils" to 0,
            "org.apache.commons.lang3.builder.ToStringBuilder" to 0,
            "org.apache.commons.lang3.tuple.Pair\$Inner" to 0,
            "org.apache.commons.io.IOUtils" to 1,
            "org.apache.commons.io.FileUtils" to 1,
            "org.apache.commons.io.FilenameUtils" to 1,
            "com.fasterxml.jackson.databind.ObjectMapper" to 2,
            "com.fasterxml.jackson.databind.JsonNode" to 2,
            "com.fasterxml.jackson.core.JsonFactory" to 2,
            "com.fasterxml.jackson.annotation.JsonProperty" to 2,
            "com.fasterxml.jackson" to 2,
        ).forEach { (name, index) ->
            assertSame(name, javaLibraries[index], PluginJavaPackageCatalog.entryOf(name))
            assertNull(name, PluginJavaPackageCatalog.retiredOf(name))
        }
        listOf(
            "org.apache", "org.apache.commons", "org.apache.commons.lang.StringUtils", "org.apache.commons.lang3x.StringUtils",
            "org.apache.commons.iox.IOUtils", "org.apache.commons.text.StringEscapeUtils", "org.apache.commons.collections4.ListUtils",
            "com.fasterxml", "com.fasterxml.jacksonx.Foo", "com.fasterxml.uuid.Generators",
        ).forEach { assertNull(it, PluginJavaPackageCatalog.itemOf(it)) }
        // One plugin, one package monitor entry.
        assertEquals(1, PluginJavaPackageCatalog.PACKAGE_NAMES.count { it == JAVA_LIBRARIES })
        assertTrue(PluginJavaPackageCatalog.PACKAGE_NAMES.contains(pinyin4j.packageName))
    }

    /**
     * The entries of one plugin agree on its engine, title and minimum version: PluginJavaPackages reads the engine of the
     * first one for the Plugin Center default switch, and the guidance names the title and version of each.
     */
    @Test
    fun entriesOfOnePluginAgree() {
        PluginJavaPackageCatalog.ENTRIES.groupBy { it.packageName }.forEach { (packageName, entries) ->
            assertEquals(packageName, 1, entries.map { Triple(it.engine, it.title, it.minVersionName) }.distinct().size)
        }
    }

    /** One plugin with several packages: each entry is answered by its own export, the switches apply to all of them. */
    @Test
    fun unavailableReasonOfEachPackageOfOnePlugin() {
        val (lang3, io, jackson) = javaLibraries
        val all = installed(exports = JAVA_LIBRARIES_PREFIXES.toSet())
        javaLibraries.forEach { assertNull(it.prefix, all.unavailableReason(it)) }
        // A version that exports only one of them.
        val lang3Only = installed(exports = setOf("org.apache.commons.lang3"))
        assertNull(lang3Only.unavailableReason(lang3))
        assertEquals(Reason.INCOMPATIBLE, lang3Only.unavailableReason(io))
        assertEquals(Reason.INCOMPATIBLE, lang3Only.unavailableReason(jackson))
        // A subpackage or a parent package in the declaration is not the registered package.
        val nearMisses = installed(exports = setOf("org.apache.commons", "com.fasterxml.jackson.databind", "org.apache.commons.io"))
        assertEquals(Reason.INCOMPATIBLE, nearMisses.unavailableReason(lang3))
        assertNull(nearMisses.unavailableReason(io))
        assertEquals(Reason.INCOMPATIBLE, nearMisses.unavailableReason(jackson))
        // The switches answer only the packages the version exports; an unexported one is reported as such first.
        val disabled = installed(pluginEnabled = false, exports = setOf("org.apache.commons.lang3", "com.fasterxml.jackson"))
        assertEquals(Reason.PLUGIN_DISABLED, disabled.unavailableReason(lang3))
        assertEquals(Reason.INCOMPATIBLE, disabled.unavailableReason(io))
        assertEquals(Reason.PLUGIN_DISABLED, disabled.unavailableReason(jackson))
        assertEquals(Reason.UNAUTHORIZED, installed(authorized = false, exports = setOf("org.apache.commons.io")).unavailableReason(io))
        javaLibraries.forEach { assertEquals(it.prefix, Reason.NOT_INSTALLED, NotInstalled.unavailableReason(it)) }
        // The exports of another plugin answer nothing here.
        assertEquals(Reason.INCOMPATIBLE, installed().unavailableReason(lang3))
        assertEquals(Reason.INCOMPATIBLE, all.unavailableReason(pinyin4j))
    }

    @Test
    fun everyRetiredPackageIsDistinctAndNamesExistingModules() {
        val retired = PluginJavaPackageCatalog.RETIRED
        val all = (PluginJavaPackageCatalog.ENTRIES + retired).map { it.prefix }
        assertEquals(all.distinct(), all)
        // A retired package never covers an exported one or the other way round: itemOf would hide one of them.
        PluginJavaPackageCatalog.ENTRIES.forEach { entry ->
            retired.forEach { assertTrue("${entry.prefix} ${it.prefix}", !entry.prefix.startsWith("${it.prefix}.") && !it.prefix.startsWith("${entry.prefix}.")) }
        }
        retired.forEach { item ->
            // Only libraries outside the platform: javax.mail and javax.activation are not part of Android.
            assertTrue(item.prefix, PROTECTED.none { item.prefix == it || item.prefix.startsWith("$it.") && it != "javax" })
            assertTrue(item.prefix, item.library.isNotBlank())
            assertEquals(item.prefix, item.modules.size, item.plugins.size)
            item.modules.forEach { module -> assertTrue("${item.prefix}: $module", java.io.File(MODULES, module).isDirectory) }
        }
    }

    /**
     * The packages packaged apps do not include (inrt-slim D43, D44): distinct, outside the platform and the host, never
     * covering an exported or retired package or covered by one, and each answered by itself (the longest package first).
     */
    @Test
    fun everyHostOnlyPackageIsDistinctAndAnsweredByItself() {
        val hostOnly = PluginJavaPackageCatalog.HOST_ONLY
        val all = (PluginJavaPackageCatalog.ENTRIES + PluginJavaPackageCatalog.RETIRED + hostOnly).map { it.prefix }
        assertEquals(all.distinct(), all)
        val others = (PluginJavaPackageCatalog.ENTRIES + PluginJavaPackageCatalog.RETIRED).map { it.prefix }
        hostOnly.forEach { item ->
            others.forEach { assertTrue("${item.prefix} $it", !item.prefix.startsWith("$it.") && !it.startsWith("${item.prefix}.")) }
            assertTrue(item.prefix, PROTECTED.none { item.prefix == it || item.prefix.startsWith("$it.") })
            assertTrue(item.prefix, item.library.isNotBlank())
            assertSame(item.prefix, item, PluginJavaPackageCatalog.itemOf(item.prefix + ".Sample"))
            assertNull(item.prefix, PluginJavaPackageCatalog.retiredOf(item.prefix + ".Sample"))
            assertNull(item.prefix, PluginJavaPackageCatalog.entryOf(item.prefix + ".Sample"))
        }
        assertEquals("ZXing", PluginJavaPackageCatalog.hostOnlyOf("com.google.zxing.common.BitMatrix")?.library)
        assertEquals("ZXing Android Embedded", PluginJavaPackageCatalog.hostOnlyOf("com.google.zxing.client.android.Intents\$Scan")?.library)
        assertEquals("Android Device Names", PluginJavaPackageCatalog.retiredOf("com.jaredrummler.android.device.DeviceName")?.library)
        assertEquals("ColorPicker", PluginJavaPackageCatalog.hostOnlyOf("com.jaredrummler.android.colorpicker.ColorPickerDialog")?.library)
        listOf("com.google", "com.google.zxingx.Foo", "org.jdeferredx.Foo", "com.jaredrummler.android").forEach { assertNull(it, PluginJavaPackageCatalog.itemOf(it)) }
    }

    @Test
    fun unavailableReasonInEachState() {
        assertEquals(Reason.NOT_INSTALLED, NotInstalled.unavailableReason(pinyin4j))
        assertNull(installed().unavailableReason(pinyin4j))
        assertEquals(Reason.INCOMPATIBLE, installed(exports = emptySet()).unavailableReason(pinyin4j))
        assertEquals(Reason.INCOMPATIBLE, installed(exports = setOf("net.sourceforge")).unavailableReason(pinyin4j))
        assertEquals(Reason.INCOMPATIBLE, installed(codePaths = emptyList()).unavailableReason(pinyin4j))
        assertEquals(Reason.UNAUTHORIZED, installed(authorized = false).unavailableReason(pinyin4j))
        assertEquals(Reason.PLUGIN_DISABLED, installed(pluginEnabled = false).unavailableReason(pinyin4j))
        // An old version is reported as such before the switches: updating it is the first step.
        assertEquals(Reason.INCOMPATIBLE, installed(authorized = false, pluginEnabled = false, exports = emptySet()).unavailableReason(pinyin4j))
        assertEquals(Reason.UNAUTHORIZED, installed(authorized = false, pluginEnabled = false).unavailableReason(pinyin4j))
    }

    private companion object {
        // Names a plugin must never take over from the host or the platform.
        val PROTECTED = listOf("java", "javax", "android", "androidx", "kotlin", "kotlinx", "dalvik", "org.mozilla", "org.autojs", "com.stardust")

        // The script modules of the host, one directory each.
        const val MODULES = "src/main/java/org/autojs/autojs/runtime/api/modules"

        const val JAVA_LIBRARIES = "io.github.supermonster003.autojs6.plugin.java.libraries"

        // The packages Java Libraries exports (its meta-data, in this order).
        val JAVA_LIBRARIES_PREFIXES = listOf("org.apache.commons.lang3", "org.apache.commons.io", "com.fasterxml.jackson")
    }

}
