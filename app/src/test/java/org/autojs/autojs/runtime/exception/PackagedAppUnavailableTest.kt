package org.autojs.autojs.runtime.exception

import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.core.plugin.javapackage.PluginJavaPackageCatalog
import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The "only available in AutoJs6" messages (docs/inrt-slim/ROADMAP.md D49, P6.10): every text of [PackagedAppFeature] and of
 * the alternatives in `PluginJavaPackageCatalog.HOST_ONLY` exists in the 11 language directories with the placeholders of
 * the default resources and ASCII punctuation, the English fallbacks equal the default resources, a message is the feature
 * part followed by the alternative, each text falls back to the default English where the app has no text for it, and
 * [PackagedAppUnavailable.check] throws only in a packaged app.
 *
 * zh-CN: "只在 AutoJs6 中可用" 消息 (docs/inrt-slim/ROADMAP.md D49, P6.10): [PackagedAppFeature] 与 `PluginJavaPackageCatalog.HOST_ONLY`
 * 中替代建议的每段文字都在 11 个语言目录中存在, 占位符与默认资源相同, 只用 ASCII 标点; 英文回退与默认资源一致; 消息为功能一段加替代建议;
 * 应用没有某段文字时该段回退为默认英文; [PackagedAppUnavailable.check] 只在打包应用中抛出.
 */
class PackagedAppUnavailableTest {

    private val res = File("src/main/res")

    private val default by lazy { resources(File(res, "values/strings.xml")) }

    /** The texts with their resource names: the template, the feature titles and alternatives, the library alternatives. */
    private val texts: Map<String, String> by lazy {
        buildMap {
            put("error_packaged_app_unavailable", PackagedAppUnavailable.TEMPLATE)
            PackagedAppFeature.entries.forEach { feature ->
                listOfNotNull(feature.title, feature.alternative).forEach { put(nameOf(it.res), it.english) }
            }
            PluginJavaPackageCatalog.HOST_ONLY.mapNotNull { it.alternative }.forEach { put(nameOf(it.res), it.english) }
        }
    }

    @Test
    fun namesFollowTheConvention() {
        PackagedAppFeature.entries.forEach { feature ->
            val key = feature.name.lowercase()
            assertEquals(feature.name, "text_packaged_app_feature_$key", nameOf(feature.title.res))
            feature.alternative?.let { assertEquals(feature.name, "text_packaged_app_alternative_$key", nameOf(it.res)) }
        }
        PluginJavaPackageCatalog.HOST_ONLY.mapNotNull { it.alternative }.forEach {
            assertTrue(nameOf(it.res), nameOf(it.res).startsWith("text_packaged_app_alternative_"))
        }
    }

    @Test
    fun theBunWireCarriesTheCodeInTheMessage() {
        // inrt-slim D65, P6.25: the Bun host bridge has a fixed set of codes. zh-CN: Bun 宿主桥的错误码集合是固定的.
        val message = "camera.open: only available in AutoJs6, not in packaged applications."
        assertEquals("PACKAGED_APP_UNAVAILABLE: $message", PackagedAppUnavailable.carriedInMessage("ERR_AUTOJS6_CAMERA_PACKAGED_APP_UNAVAILABLE", message))
        assertEquals("PACKAGED_APP_UNAVAILABLE: $message", PackagedAppUnavailable.carriedInMessage("PACKAGED_APP_UNAVAILABLE", message))
        assertEquals("PACKAGED_APP_UNAVAILABLE: $message", PackagedAppUnavailable.carriedInMessage("PACKAGED_APP_UNAVAILABLE", "PACKAGED_APP_UNAVAILABLE: $message"))
        assertEquals(message, PackagedAppUnavailable.carriedInMessage("ERR_AUTOJS6_CAMERA_BUSY", message))
        assertEquals(message, PackagedAppUnavailable.carriedInMessage("NOT_PACKAGED_APP_UNAVAILABLE_X", message))
        assertEquals(message, PackagedAppUnavailable.carriedInMessage(null, message))
    }

    @Test
    fun fallbacksEqualTheDefaultResources() {
        val wrong = texts.filter { (name, english) -> default[name] != english }
        assertEquals(emptyMap<String, String>(), wrong)
    }

    @Test
    fun everyLanguageHasTheTexts() {
        val problems = LANGUAGES.flatMap { dir ->
            val strings = resources(File(res, "$dir/strings.xml"))
            texts.keys.mapNotNull { name ->
                val text = strings[name] ?: return@mapNotNull "$dir: $name is missing"
                when {
                    placeholders(text) != placeholders(default.getValue(name)) -> "$dir: $name has placeholders ${placeholders(text)}"
                    text.any { it.code > 0x7F && (Character.getType(it) in PUNCTUATION_TYPES || it.code in 0x3000..0x303F || it.code in 0xFF00..0xFFEF) } -> "$dir: $name uses non-ASCII punctuation"
                    text.isBlank() -> "$dir: $name is blank"
                    dir == "values-en" && text != default.getValue(name) -> "$dir: $name differs from the default resource"
                    else -> null
                }
            }
        }
        assertTrue(problems.joinToString(System.lineSeparator()), problems.isEmpty())
    }

    @Test
    fun messageIsTheFeatureFollowedByTheAlternative() {
        assertEquals(
            "Python scripts: only available in AutoJs6, not in packaged applications.",
            PackagedAppUnavailable.message(PackagedAppFeature.PYTHON) { null },
        )
        assertEquals(
            "Building APKs with ApkBuilder: only available in AutoJs6, not in packaged applications. Build the APK in AutoJs6 instead.",
            PackagedAppUnavailable.message(PackagedAppFeature.APK_BUILDER) { null },
        )
        assertEquals("a", PackagedAppUnavailable.join("a", null))
        assertEquals("a", PackagedAppUnavailable.join("a", " "))
        assertEquals("a b", PackagedAppUnavailable.join("a", "b"))
    }

    /** The texts of a language as the app has them, and the default English where it has none. */
    @Test
    fun languageAndFallback() {
        val zh = resources(File(res, "values-zh/strings.xml"))
        val inZh = { id: Int -> zh[nameOf(id)] }
        assertEquals("Python 脚本: 只在 AutoJs6 中可用, 打包应用不支持.", PackagedAppUnavailable.message(PackagedAppFeature.PYTHON, inZh))
        assertEquals(
            "用 ApkBuilder 构建 APK: 只在 AutoJs6 中可用, 打包应用不支持. 请改在 AutoJs6 中构建 APK.",
            PackagedAppUnavailable.message(PackagedAppFeature.APK_BUILDER, inZh),
        )
        // A text the app does not have falls back to the default English on its own; the others keep the language.
        val withoutAlternative = { id: Int -> if (id == R.string.text_packaged_app_alternative_apk_builder) null else inZh(id) }
        assertEquals(
            "用 ApkBuilder 构建 APK: 只在 AutoJs6 中可用, 打包应用不支持. Build the APK in AutoJs6 instead.",
            PackagedAppUnavailable.message(PackagedAppFeature.APK_BUILDER, withoutAlternative),
        )
        // Every language renders every feature with its own texts.
        LANGUAGES.forEach { dir ->
            val strings = resources(File(res, "$dir/strings.xml"))
            PackagedAppFeature.entries.forEach { feature ->
                val message = PackagedAppUnavailable.message(feature) { id -> strings[nameOf(id)] }
                assertTrue("$dir ${feature.name}: $message", message.startsWith(strings.getValue(nameOf(feature.title.res))))
                feature.alternative?.let { assertTrue("$dir ${feature.name}: $message", message.endsWith(" " + strings.getValue(nameOf(it.res)))) }
            }
        }
    }

    @Test
    fun checkThrowsOnlyInAPackagedApp() = withoutApplicationContext {
        PackagedAppFeature.entries.forEach { feature ->
            PackagedAppUnavailable.check(feature, packaged = false)
            val error = assertThrows(PackagedAppUnavailableException::class.java) { PackagedAppUnavailable.check(feature, packaged = true) }
            assertSame(feature, error.feature)
            // No Android context here: the default English.
            assertEquals(PackagedAppUnavailable.message(feature) { null }, error.details())
            assertFalse(error.message.orEmpty(), error.message.orEmpty().contains(PackagedAppUnavailableException::class.java.name))
        }
    }

    /**
     * The coded form of P6.24 (D54): the code `PACKAGED_APP_UNAVAILABLE` and the P6.10 text with a member as the title, in
     * every language; the placeholder modules and the Node / Bun bridges build their errors from it.
     */
    @Test
    fun codedFormForMembers() = withoutApplicationContext {
        assertEquals("PACKAGED_APP_UNAVAILABLE", PackagedAppUnavailable.CODE)
        assertEquals("camera.capture: only available in AutoJs6, not in packaged applications.", PackagedAppUnavailable.message("camera.capture") { null })
        // No Android context here: the default English.
        assertEquals(PackagedAppUnavailable.message("camera.capture") { null }, PackagedAppUnavailable.message("camera.capture"))
        val zh = resources(File(res, "values-zh/strings.xml"))
        assertEquals("camera.capture: 只在 AutoJs6 中可用, 打包应用不支持.", PackagedAppUnavailable.message("camera.capture") { id -> zh[nameOf(id)] })
        LANGUAGES.forEach { dir ->
            val strings = resources(File(res, "$dir/strings.xml"))
            val template = strings.getValue(nameOf(R.string.error_packaged_app_unavailable))
            assertEquals(dir, template.replace("%1\$s", "terminal.open"), PackagedAppUnavailable.message("terminal.open") { id -> strings[nameOf(id)] })
        }
        assertEquals(
            "${PackagedAppUnavailable.CODE}|${PackagedAppUnavailable.message("gallery.pick")}",
            PackagedAppUnavailable.coded("gallery.pick") { code, message -> "$code|$message" },
        )
        val error = PackagedAppModuleUnavailableException("yolo.load")
        assertTrue(error is IllegalStateException)
        assertEquals("yolo.load", error.member)
        assertEquals(PackagedAppUnavailable.CODE, error.code)
        assertEquals("${PackagedAppUnavailable.CODE}: ${PackagedAppUnavailable.message("yolo.load")}", error.message)
    }

    private fun withoutApplicationContext(block: () -> Unit) {
        val field = GlobalAppContext::class.java.getDeclaredField("sApplicationContext").apply { isAccessible = true }
        val previous = field.get(null)
        field.set(null, null)
        try {
            block()
        } finally {
            field.set(null, previous)
        }
    }

    private fun nameOf(id: Int): String = R.string::class.java.fields.first { it.getInt(null) == id }.name

    private fun placeholders(text: String) = Regex("%(\\d+\\$)?[sd]").findAll(text).map { it.value }.toList().sorted()

    /** `<string name="x">...</string>` entries of one file, with the Android escapes resolved. */
    private fun resources(file: File): Map<String, String> =
        Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL).findAll(file.readText()).associate { it.groupValues[1] to unescape(it.groupValues[2]) }

    private fun unescape(raw: String): String = buildString {
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length) {
                append(raw[i + 1])
                i += 2
            } else {
                append(c)
                i++
            }
        }
    }

    private companion object {

        val LANGUAGES = listOf("values", "values-en", "values-ar", "values-es", "values-fr", "values-ja", "values-ko", "values-ru", "values-zh", "values-zh-rHK", "values-zh-rTW")

        val PUNCTUATION_TYPES = setOf(
            Character.CONNECTOR_PUNCTUATION.toInt(), Character.DASH_PUNCTUATION.toInt(), Character.START_PUNCTUATION.toInt(),
            Character.END_PUNCTUATION.toInt(), Character.INITIAL_QUOTE_PUNCTUATION.toInt(), Character.FINAL_QUOTE_PUNCTUATION.toInt(),
            Character.OTHER_PUNCTUATION.toInt(),
        )
    }

}
