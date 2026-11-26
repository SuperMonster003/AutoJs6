package org.autojs.autojs.core.plugin.opencv

import org.autojs.autojs.core.plugin.opencv.OpenCvNativeLoadDiagnosis.Facts
import org.autojs.autojs.core.plugin.opencv.OpenCvNativeLoadDiagnosis.Hint
import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * Message of a failed OpenCV library load (docs/feedback-680/ROADMAP.md P27.3).
 *
 * zh-CN: OpenCV 库加载失败时的消息 (docs/feedback-680/ROADMAP.md P27.3).
 */
class OpenCvNativeLoadDiagnosisTest {

    private val res = File("src/main/res")

    private val localeDirs = listOf(
        "values", "values-en", "values-zh", "values-zh-rHK", "values-zh-rTW",
        "values-ja", "values-ko", "values-fr", "values-es", "values-ru", "values-ar",
    )

    private val messageKeys = listOf(
        "error_opencv_plugin_native_load_failed",
        "text_opencv_plugin_native_load_details",
        "hint_opencv_plugin_lacks_process_abi",
        "hint_opencv_plugin_host_abi_translated",
    )

    private val linkError = "java.lang.UnsatisfiedLinkError: dlopen failed: \"/data/user/0/org.autojs.autojs6/files/libopencv_java4.so\" " +
            "is for EM_AARCH64 (183) instead of EM_X86_64 (62)"

    /** AutoJs6 installed with `--abi arm64-v8a` on an x86_64 emulator: the translated process cannot load the library. */
    private val translatedHost = Facts(
        reason = linkError,
        processInstructionSet = "arm64",
        deviceAbis = listOf("x86_64", "arm64-v8a"),
        selectedAbi = "arm64-v8a",
        pluginAbis = listOf("arm64-v8a"),
        nativeAbi = "x86_64",
    )

    /** x86_64 AutoJs6 with an arm64-only OpenCV plugin: the loader fell back to the arm64-v8a library. */
    private val pluginLacksProcessAbi = Facts(
        reason = linkError,
        processInstructionSet = "x86_64",
        deviceAbis = listOf("x86_64", "arm64-v8a"),
        selectedAbi = "arm64-v8a",
        pluginAbis = listOf("arm64-v8a"),
        nativeAbi = "x86_64",
    )

    @Test
    fun `translated host gets the hint to install the native host package`() {
        assertEquals(listOf(Hint.HOST_ABI_TRANSLATED), OpenCvNativeLoadDiagnosis.hints(translatedHost))
        val lines = message("values", translatedHost).lines()
        assertEquals(3, lines.size)
        assertEquals("Unable to load the OpenCV plugin runtime (arm64-v8a): $linkError", lines[0])
        assertEquals(
            "Process ABI: arm64-v8a; device ABIs: x86_64, arm64-v8a; selected ABI: arm64-v8a; ABIs in the OpenCV plugin: arm64-v8a",
            lines[1],
        )
        assertTrue(lines[2], lines[2].startsWith("AutoJs6 runs as a translated arm64-v8a process, while the native ABI of this device is x86_64."))
        assertTrue(lines[2], lines[2].contains("Install the x86_64 package of AutoJs6"))
    }

    @Test
    fun `plugin without the process ABI gets the hint to reinstall the plugin`() {
        assertEquals(listOf(Hint.PLUGIN_LACKS_PROCESS_ABI), OpenCvNativeLoadDiagnosis.hints(pluginLacksProcessAbi))
        val lines = message("values", pluginLacksProcessAbi).lines()
        assertEquals(3, lines.size)
        assertEquals(
            "Process ABI: x86_64; device ABIs: x86_64, arm64-v8a; selected ABI: arm64-v8a; ABIs in the OpenCV plugin: arm64-v8a",
            lines[1],
        )
        assertTrue(lines[2], lines[2].startsWith("The OpenCV plugin has no runtime for the process ABI x86_64, so its arm64-v8a runtime was tried."))
    }

    @Test
    fun `both hints appear when a translated host also falls back to another ABI`() {
        val facts = translatedHost.copy(selectedAbi = "x86_64", pluginAbis = listOf("x86_64"))
        assertEquals(listOf(Hint.PLUGIN_LACKS_PROCESS_ABI, Hint.HOST_ABI_TRANSLATED), OpenCvNativeLoadDiagnosis.hints(facts))
        assertEquals(4, message("values", facts).lines().size)
    }

    @Test
    fun `matching ABIs give no hint`() {
        val phone = Facts(
            reason = "java.lang.UnsatisfiedLinkError: dlopen failed: cannot locate symbol \"__cxa_demangle\"",
            processInstructionSet = "arm64",
            deviceAbis = listOf("arm64-v8a", "armeabi-v7a", "armeabi"),
            selectedAbi = "arm64-v8a",
            pluginAbis = listOf("arm64-v8a"),
            nativeAbi = "arm64-v8a",
        )
        assertEquals(emptyList<Hint>(), OpenCvNativeLoadDiagnosis.hints(phone))
        val lines = message("values", phone).lines()
        assertEquals(2, lines.size)
        assertTrue(lines[0], lines[0].endsWith(phone.reason))

        val armProcess = phone.copy(processInstructionSet = "arm", deviceAbis = listOf("armeabi-v7a", "armeabi"), selectedAbi = "armeabi", nativeAbi = "armeabi-v7a")
        assertEquals(emptyList<Hint>(), OpenCvNativeLoadDiagnosis.hints(armProcess))
    }

    @Test
    fun `unknown facts are shown as unknown without hints`() {
        val facts = Facts(
            reason = "java.lang.SecurityException: denied",
            processInstructionSet = null,
            deviceAbis = emptyList(),
            selectedAbi = "x86_64",
            pluginAbis = emptyList(),
            nativeAbi = null,
        )
        assertEquals(emptyList<Hint>(), OpenCvNativeLoadDiagnosis.hints(facts))
        assertEquals(
            "Process ABI: Unknown; device ABIs: Unknown; selected ABI: x86_64; ABIs in the OpenCV plugin: Unknown",
            message("values", facts).lines()[1],
        )
    }

    @Test
    fun `every locale has the messages with the English placeholders`() {
        val english = stringsOf("values")
        assertEquals(english.filterKeys(messageKeys::contains), stringsOf("values-en").filterKeys(messageKeys::contains))
        localeDirs.forEach { dir ->
            val strings = stringsOf(dir)
            messageKeys.forEach { key ->
                val text = strings[key]
                assertTrue("$dir/$key is missing", text != null)
                assertEquals("$dir/$key placeholders", placeholders(english.getValue(key)), placeholders(text!!))
                assertFalse("$dir/$key has non-ASCII punctuation", text.any { it in fullWidthPunctuation })
            }
        }
    }

    @Test
    fun `every locale renders the reason and the ABIs`() {
        localeDirs.forEach { dir ->
            listOf(translatedHost, pluginLacksProcessAbi).forEach { facts ->
                val text = message(dir, facts)
                assertEquals(dir, 3, text.lines().size)
                assertTrue(dir, text.contains(linkError))
                assertTrue(dir, text.contains("x86_64") && text.contains("arm64-v8a"))
                assertFalse(dir, Regex("%\\d+\\\$s").containsMatchIn(text))
            }
        }
    }

    private fun message(dir: String, facts: Facts): String {
        val strings = stringsOf(dir)
        return OpenCvNativeLoadDiagnosis.message(facts) { resId, args ->
            val name = stringNames.getValue(resId)
            val template = strings[name] ?: stringsOf("values").getValue(name)
            String.format(Locale.ROOT, template, *args)
        }
    }

    private val fullWidthPunctuation = listOf(0xFF0C, 0x3002, 0xFF1A, 0xFF1B, 0xFF08, 0xFF09, 0x3001, 0x201C, 0x201D, 0x2018, 0x2019, 0x060C, 0x061B)
        .map(Int::toChar)

    private fun placeholders(text: String): List<String> = Regex("%\\d+\\\$s").findAll(text).map { it.value }.distinct().sorted().toList()

    private val stringNames: Map<Int, String> by lazy {
        R.string::class.java.fields.associate { field -> field.getInt(null) to field.name }
    }

    private fun stringsOf(dir: String): Map<String, String> =
        File(res, "$dir/strings.xml").takeIf { it.isFile }?.let(::resources).orEmpty()

    private fun resources(file: File): Map<String, String> =
        Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
            .findAll(file.readText())
            .associate { it.groupValues[1] to unescape(it.groupValues[2]) }

    private fun unescape(raw: String): String {
        val text = raw.trim().replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
        return buildString {
            var i = 0
            while (i < text.length) {
                val c = text[i]
                if (c == '\\' && i + 1 < text.length) {
                    append(text[i + 1])
                    i += 2
                } else {
                    append(c)
                    i++
                }
            }
        }
    }
}
