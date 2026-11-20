package org.autojs.autojs.core.plugin.javapackage

import org.autojs.autojs.core.plugin.javapackage.PluginJavaPackageState.Reason
import org.autojs.autojs6.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The guidance for a class of [PluginJavaPackageCatalog] that cannot be loaded: the messages in 10 languages
 * (`strings_plugin_java_packages.xml`) have the same names and placeholders and use ASCII punctuation, the English fallback
 * of the JVM equals the default resources, and the package is read from the messages Rhino gives where such a name fails.
 * zh-CN: [PluginJavaPackageCatalog] 中不能加载的类的指引: 10 种语言的消息名称与占位符一致, 只用 ASCII 标点, JVM 上的英文回退与默认资源
 * 一致, 并能从 Rhino 在这类名字失败处给出的消息中读出包名.
 */
class PluginJavaPackageMessagesTest {

    private val pinyin4j = PluginJavaPackageCatalog.ENTRIES.single { it.prefix == "net.sourceforge.pinyin4j" }

    private fun read(directory: File): Map<String, String> {
        val text = File(directory, FILE).readText()
        return ENTRY.findAll(text).associate { it.groupValues[1] to unescape(it.groupValues[2]) }
    }

    private fun unescape(value: String) = value.replace("\\'", "'").replace("\\\"", "\"").replace("&lt;", "<").replace("&amp;", "&")

    private fun unavailableAs(reason: Reason?): (String) -> Pair<PluginJavaPackageCatalog.Entry, Reason>? = { name ->
        PluginJavaPackageCatalog.entryOf(name)?.let { entry -> reason?.let { entry to it } }
    }

    @Test
    fun everyLanguageHasTheSameMessages() {
        val directories = File(RES).listFiles { file -> file.isDirectory && File(file, FILE).isFile }!!.sortedBy { it.name }
        assertEquals(
            listOf("values", "values-ar", "values-en", "values-es", "values-fr", "values-ja", "values-ko", "values-ru", "values-zh", "values-zh-rHK", "values-zh-rTW"),
            directories.map { it.name },
        )
        val default = read(File(RES, "values"))
        assertEquals(default.keys.sorted(), default.keys.toList())
        directories.forEach { directory ->
            val messages = read(directory)
            assertEquals(directory.name, default.keys, messages.keys)
            messages.forEach { (name, text) ->
                assertEquals("${directory.name} $name", PLACEHOLDER.findAll(default.getValue(name)).map { it.value }.toSet(), PLACEHOLDER.findAll(text).map { it.value }.toSet())
                val bad = text.filter { it.code > 0x7F && (Character.getType(it).let { type -> type in PUNCTUATION_TYPES } || it.code in 0x3000..0x303F || it.code in 0xFF00..0xFFEF) }
                assertTrue("${directory.name} $name: $bad", bad.isEmpty())
            }
        }
        assertEquals(default, read(File(RES, "values-en")))
    }

    @Test
    fun fallbackEqualsTheDefaultResources() {
        val default = read(File(RES, "values"))
        assertEquals(default["error_plugin_java_package_not_installed"], PluginJavaPackageMessages.NOT_INSTALLED)
        assertEquals(default["error_plugin_java_package_not_authorized"], PluginJavaPackageMessages.UNAUTHORIZED)
        assertEquals(default["error_plugin_java_package_plugin_disabled"], PluginJavaPackageMessages.PLUGIN_DISABLED)
        assertEquals(default["error_plugin_java_package_incompatible"], PluginJavaPackageMessages.INCOMPATIBLE)
        assertEquals(default["error_plugin_java_package_packaged"], PluginJavaPackageMessages.PACKAGED)
        assertEquals(
            "The Java class net.sourceforge.pinyin4j.PinyinHelper is provided by the official plugin \"Pinyin4j\", but the installed version does not export it. Update the plugin to 1.4.0 or later in AutoJs6 > Plugin center.",
            PluginJavaPackageMessages.unavailable("net.sourceforge.pinyin4j.PinyinHelper", pinyin4j, Reason.INCOMPATIBLE, packaged = false),
        )
        Reason.entries.forEach { reason ->
            assertEquals(
                reason.code,
                "The Java class net.sourceforge.pinyin4j.PinyinHelper is provided by the official plugin \"Pinyin4j\". Install and enable the plugin (1.4.0 or later) on this device.",
                PluginJavaPackageMessages.unavailable("net.sourceforge.pinyin4j.PinyinHelper", pinyin4j, reason, packaged = true),
            )
        }
        assertEquals(default["error_plugin_java_package_retired"], PluginJavaPackageMessages.RETIRED)
        assertEquals(default["error_plugin_java_package_retired_replaced"], PluginJavaPackageMessages.RETIRED_REPLACED)
        assertEquals(default["error_plugin_java_package_host_only"], PluginJavaPackageMessages.HOST_ONLY)
    }

    /**
     * A library AutoJs6 includes and packaged apps do not (inrt-slim D43, D44, P6.10): a packaged app is told that it is only
     * available in AutoJs6, followed by the alternative when there is one; AutoJs6 itself has the library and gets nothing.
     */
    @Test
    fun hostOnlyTellsAPackagedAppAndNothingElse() {
        val hostOnly = { name: String -> PluginJavaPackageCatalog.hostOnlyOf(name)!! }
        assertEquals(
            "The Java class com.google.zxing.qrcode.QRCodeWriter belongs to ZXing, which is only available in AutoJs6, not in packaged applications. " +
                "To use ZXing, put its core jar (com.google.zxing:core) in the project and load it with runtime.loadJar: jars in the project are converted to DEX when the app is packaged.",
            PluginJavaPackageMessages.hostOnly("com.google.zxing.qrcode.QRCodeWriter", hostOnly("com.google.zxing.qrcode.QRCodeWriter"), packaged = true),
        )
        assertEquals(
            "The Java class de.psdev.licensesdialog.LicensesDialog belongs to LicensesDialog, which is only available in AutoJs6, not in packaged applications.",
            PluginJavaPackageMessages.hostOnly("de.psdev.licensesdialog.LicensesDialog", hostOnly("de.psdev.licensesdialog.LicensesDialog"), packaged = true),
        )
        assertEquals(
            "The Java class com.google.zxing.client.android.Intents belongs to ZXing Android Embedded, which is only available in AutoJs6, not in packaged applications.",
            PluginJavaPackageMessages.hostOnly("com.google.zxing.client.android.Intents", hostOnly("com.google.zxing.client.android.Intents"), packaged = true),
        )
        assertNull(PluginJavaPackageMessages.hostOnly("com.google.zxing.qrcode.QRCodeWriter", hostOnly("com.google.zxing.qrcode.QRCodeWriter"), packaged = false))
        // The Rhino messages of such a name: the notice in a packaged app (the inrt flavor), nothing in AutoJs6.
        val none = unavailableAs(null)
        mapOf(
            "TypeError: [JavaPackage com.google.zxing.qrcode.QRCodeWriter] is not a function, it is object." to "com.google.zxing.qrcode.QRCodeWriter",
            "Function importClass must be called with a class; had \"[JavaPackage de.psdev.licensesdialog.LicensesDialog]\" instead." to "de.psdev.licensesdialog.LicensesDialog",
            "ReferenceError: \"DeferredObject\" is not defined." to "org.jdeferred.impl.DeferredObject",
        ).forEach { (message, name) ->
            val expected = PluginJavaPackageMessages.hostOnly(name, hostOnly(name), packaged = BuildConfig.isInrt)
            assertEquals(message, expected, PluginJavaPackageMessages.forMessage(message, none) { listOf("org.jdeferred.impl.DeferredObject") })
        }
    }

    @Test
    fun retiredNamesTheModulesThatReplaceTheLibrary() {
        val retired = { prefix: String -> PluginJavaPackageCatalog.RETIRED.single { it.prefix == prefix } }
        assertEquals(
            "The Java class com.ibm.icu.text.Transliterator belongs to ICU4J, which AutoJs6 no longer includes since 6.8.0.",
            PluginJavaPackageMessages.retired("com.ibm.icu.text.Transliterator", retired("com.ibm.icu"), packaged = false),
        )
        assertEquals(
            "The Java class javax.mail.Session belongs to JavaMail, which AutoJs6 no longer includes since 6.8.0. Use the mail module instead, provided by the plugin \"3-Stamp Mail\" (AutoJs6 > Plugin center).",
            PluginJavaPackageMessages.retired("javax.mail.Session", retired("javax.mail"), packaged = false),
        )
        assertEquals(
            "The Java class com.google.mlkit.vision.common.InputImage belongs to ML Kit, which AutoJs6 no longer includes since 6.8.0. Use the ocr / barcode module instead, provided by the plugin \"ML Kit OCR (Chinese)\" / \"ML Kit Barcode\" (AutoJs6 > Plugin center).",
            PluginJavaPackageMessages.retired("com.google.mlkit.vision.common.InputImage", retired("com.google.mlkit"), packaged = false),
        )
        // A packaged app has no Plugin center: only the first sentence.
        assertEquals(
            "The Java class javax.mail.Session belongs to JavaMail, which AutoJs6 no longer includes since 6.8.0.",
            PluginJavaPackageMessages.retired("javax.mail.Session", retired("javax.mail"), packaged = true),
        )
    }

    /**
     * The shapes of the Rhino messages where a name of a missing class fails, as the interpreter of Rhino-For-AutoJs6 gives
     * them on a device (tools/augment/device_java_packages_check.py states).
     */
    @Test
    fun forMessageReadsThePackageOfRhinoMessages() {
        val notInstalled = unavailableAs(Reason.NOT_INSTALLED)
        val expected = { name: String -> PluginJavaPackageMessages.unavailable(name, pinyin4j, Reason.NOT_INSTALLED) }
        mapOf(
            // msg.not.class: importClass.
            "Function importClass must be called with a class; had \"[JavaPackage net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat]\" instead." to
                "net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat",
            // msg.isnt.function: the class constructed with new.
            "TypeError: [JavaPackage net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat] is not a function, it is object." to
                "net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat",
            // A package of another library first, then the catalog one.
            "x [JavaPackage org.example.Foo] y [JavaPackage net.sourceforge.pinyin4j.PinyinHelper]" to "net.sourceforge.pinyin4j.PinyinHelper",
        ).forEach { (message, name) -> assertEquals(message, expected(name), PluginJavaPackageMessages.forMessage(message, notInstalled) { emptyList() }) }
    }

    /**
     * The messages without a package, completed by the names the lookups missed (in the order Rhino looks them up), for an
     * exported package and for a retired one.
     */
    @Test
    fun forMessageCompletesTheNameFromTheMisses() {
        val notInstalled = unavailableAs(Reason.NOT_INSTALLED)
        val expected = { name: String -> PluginJavaPackageMessages.unavailable(name, pinyin4j, Reason.NOT_INSTALLED) }
        val misses = listOf(
            "net.sourceforge.pinyin4j",
            "net.sourceforge.pinyin4j.PinyinHelper",
            "net.sourceforge.pinyin4j.PinyinHelper.toHanyuPinyinStringArray",
        )
        mapOf(
            // msg.isnt.function: a static method called on the class, directly or through a variable.
            "TypeError: toHanyuPinyinStringArray is not a function, it is object. (/sdcard/a.js#1)" to "net.sourceforge.pinyin4j.PinyinHelper",
            // The same with the reference compiled into the name.
            "TypeError: PinyinHelper.toHanyuPinyinStringArray is not a function, it is object." to "net.sourceforge.pinyin4j.PinyinHelper",
            // msg.is.not.defined: a class looked up after importPackage(net.sourceforge.pinyin4j).
            "ReferenceError: \"PinyinHelper\" is not defined. (/sdcard/a.js#2)" to "net.sourceforge.pinyin4j.PinyinHelper",
        ).forEach { (message, name) -> assertEquals(message, expected(name), PluginJavaPackageMessages.forMessage(message, notInstalled) { misses }) }
        // A retired package gets its notice in each of the shapes.
        val none = unavailableAs(null)
        val retired = { name: String -> PluginJavaPackageMessages.retired(name, PluginJavaPackageCatalog.retiredOf(name)!!) }
        mapOf(
            "Function importClass must be called with a class; had \"[JavaPackage javax.mail.Session]\" instead." to "javax.mail.Session",
            "TypeError: getInstance is not a function, it is object." to "com.ibm.icu.text.Transliterator",
            "ReferenceError: \"ChineseConverter\" is not defined." to "com.zqc.opencc.android.lib.ChineseConverter",
        ).forEach { (message, name) ->
            val retiredMisses = listOf("com.ibm.icu.text.Transliterator.getInstance", "com.zqc.opencc.android.lib.ChineseConverter")
            assertEquals(message, retired(name), PluginJavaPackageMessages.forMessage(message, none) { retiredMisses })
        }
        // The newest miss that completes the name wins.
        assertEquals(
            expected("net.sourceforge.pinyin4j.format.Other"),
            PluginJavaPackageMessages.forMessage("TypeError: of is not a function, it is object.", notInstalled) {
                listOf("net.sourceforge.pinyin4j.PinyinHelper.of", "net.sourceforge.pinyin4j.format.Other.of")
            },
        )
    }

    /**
     * Commons Lang3, Commons IO and Jackson get the guidance of Java Libraries instead of the retired notice, and each of its
     * packages is answered by its own export: a version that exports only Commons Lang3 leaves Lang3 names alone and asks to
     * update for the others.
     */
    @Test
    fun javaLibrariesGetsTheGuidanceOfEachPackage() {
        val lang3 = PluginJavaPackageCatalog.entryOf("org.apache.commons.lang3.StringUtils")!!
        assertEquals(
            "The Java class org.apache.commons.lang3.StringUtils is provided by the official plugin \"Java Libraries\", which is not installed. Install the plugin in AutoJs6 > Plugin center.",
            PluginJavaPackageMessages.unavailable("org.apache.commons.lang3.StringUtils", lang3, Reason.NOT_INSTALLED, packaged = false),
        )
        assertEquals(
            "The Java class org.apache.commons.lang3.StringUtils is provided by the official plugin \"Java Libraries\". Install and enable the plugin (1.0.0 or later) on this device.",
            PluginJavaPackageMessages.unavailable("org.apache.commons.lang3.StringUtils", lang3, Reason.NOT_INSTALLED, packaged = true),
        )
        val lang3Only = PluginJavaPackageState.Installed(
            versionCode = 1, lastUpdateTime = 2, authorized = true, pluginEnabled = true,
            exports = setOf("org.apache.commons.lang3"), codePaths = listOf("/data/app/base.apk"),
        )
        val unavailable: (String) -> Pair<PluginJavaPackageCatalog.Entry, Reason>? = { name ->
            PluginJavaPackageCatalog.entryOf(name)?.let { entry -> lang3Only.unavailableReason(entry)?.let { entry to it } }
        }
        // forMessage answers with the message of this flavor: a packaged app has no Plugin center.
        val incompatible = { name: String ->
            when (BuildConfig.isInrt) {
                true -> "The Java class $name is provided by the official plugin \"Java Libraries\". Install and enable the plugin (1.0.0 or later) on this device."
                else -> "The Java class $name is provided by the official plugin \"Java Libraries\", but the installed version does not export it. Update the plugin to 1.0.0 or later in AutoJs6 > Plugin center."
            }
        }
        val misses = listOf(
            "org.apache.commons.lang3.StringUtils.isBlank",
            "org.apache.commons.io.IOUtils",
            "org.apache.commons.io.IOUtils.toString",
            "com.fasterxml.jackson.databind.ObjectMapper",
        )
        mapOf(
            "TypeError: toString is not a function, it is object." to incompatible("org.apache.commons.io.IOUtils"),
            "TypeError: [JavaPackage com.fasterxml.jackson.databind.ObjectMapper] is not a function, it is object." to incompatible("com.fasterxml.jackson.databind.ObjectMapper"),
            "ReferenceError: \"ObjectMapper\" is not defined." to incompatible("com.fasterxml.jackson.databind.ObjectMapper"),
            // The plugin exports Commons Lang3: a Lang3 name that still fails is not a class of it.
            "TypeError: isBlank is not a function, it is object." to null,
            "Function importClass must be called with a class; had \"[JavaPackage org.apache.commons.lang3.Typo]\" instead." to null,
        ).forEach { (message, guidance) ->
            assertEquals(message, guidance, PluginJavaPackageMessages.forMessage(message, unavailable) { misses })
        }
    }

    @Test
    fun forMessageAddsNothingElsewhere() {
        val notInstalled = unavailableAs(Reason.NOT_INSTALLED)
        val misses = listOf("net.sourceforge.pinyin4j.PinyinHelper", "net.sourceforge.pinyin4j.PinyinHelper.toHanyuPinyinStringArray")
        listOf(
            "TypeError: Cannot read property \"x\" from undefined",
            "TypeError: Cannot call property foo in object [JavaPackage org.example.Foo]. It is not a function, it is \"object\".",
            "[JavaPackage net.sourceforge.pinyin4j.PinyinHelper",
            // Names no lookup missed, or a value that is not a package.
            "TypeError: f is not a function, it is object.",
            "ReferenceError: \"Helper\" is not defined.",
            "TypeError: toHanyuPinyinStringArray is not a function, it is undefined.",
            "",
        ).forEach { assertNull(it, PluginJavaPackageMessages.forMessage(it, notInstalled) { misses }) }
        assertNull(PluginJavaPackageMessages.forMessage("TypeError: toHanyuPinyinStringArray is not a function, it is object.", notInstalled) { emptyList() })
        // The plugin exports the package: a name that still fails is not a class of it, and gets no guidance.
        assertNull(PluginJavaPackageMessages.forMessage("[JavaPackage net.sourceforge.pinyin4j.Typo] is not a function, it is object.", unavailableAs(null)) { misses })
        assertNull(PluginJavaPackageMessages.forMessage("TypeError: toHanyuPinyinStringArray is not a function, it is object.", unavailableAs(null)) { misses })
    }

    @Test
    fun forErrorReadsTheCauses() {
        val disabled = unavailableAs(Reason.PLUGIN_DISABLED)
        val cause = RuntimeException("TypeError: Cannot call property of in object [JavaPackage net.sourceforge.pinyin4j.PinyinHelper]. It is not a function, it is \"object\".")
        assertEquals(
            PluginJavaPackageMessages.unavailable("net.sourceforge.pinyin4j.PinyinHelper", pinyin4j, Reason.PLUGIN_DISABLED),
            PluginJavaPackageMessages.forError(RuntimeException(null, RuntimeException("Wrapped", cause)), disabled) { emptyList() },
        )
        val selfCaused = object : RuntimeException("no package") {
            override val cause: Throwable get() = this
        }
        assertNull(PluginJavaPackageMessages.forError(selfCaused, disabled) { emptyList() })
        // Without an Android context (the default lookup) the plugin state is unknown: no guidance, and no failure.
        assertNull(PluginJavaPackageMessages.forError(RuntimeException("Wrapped", cause)))
    }

    companion object {
        const val RES = "src/main/res"
        const val FILE = "strings_plugin_java_packages.xml"
        val ENTRY = Regex("""<string name="([a-z0-9_]+)">(.*?)</string>""")
        val PLACEHOLDER = Regex("""%\d[$]s""")
        val PUNCTUATION_TYPES = setOf(
            Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION, Character.END_PUNCTUATION,
            Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION, Character.OTHER_PUNCTUATION,
        ).map { it.toInt() }.toSet()
    }

}
