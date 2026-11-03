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
            "org.apache.commons.lang3.StringUtils" to "org.apache.commons.lang3",
            "javax.mail.internet.MimeMessage" to "javax.mail",
            "com.zqc.opencc.android.lib.ChineseConverter" to "com.zqc.opencc",
        ).forEach { (name, prefix) -> assertSame(name, retired(prefix), PluginJavaPackageCatalog.itemOf(name)) }
        listOf("com.google.mlkitx.Foo", "org.apache.commons.text.StringEscapeUtils", "javax.crypto.Cipher", "javax.mailx.Session").forEach {
            assertNull(it, PluginJavaPackageCatalog.itemOf(it))
        }
        assertNull(PluginJavaPackageCatalog.entryOf("org.apache.commons.lang3.StringUtils"))
        assertNull(PluginJavaPackageCatalog.retiredOf("net.sourceforge.pinyin4j.PinyinHelper"))
        assertSame(pinyin4j, PluginJavaPackageCatalog.itemOf("net.sourceforge.pinyin4j.PinyinHelper"))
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
    }

}
