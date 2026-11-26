package org.autojs.autojs.core.image.capture

import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.core.image.capture.ScreenCaptureCompatibility.Notice
import org.autojs.autojs.core.image.capture.ScreenCaptureCompatibility.Reason
import org.autojs.autojs.core.image.capture.ScreenCaptureCompatibility.Spec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * docs/screen-capture/ROADMAP.md P4.2 / P4.4, appendix F: the texts of the shared screen capture session come from 14 resources of their
 * own (11 languages, same placeholders, ASCII punctuation only, values-en equal to the default resource); without an Android context
 * the English fallbacks of [ScreenCaptureMessages] are used and equal the default `values/strings.xml`. The logcat line of a notice
 * stays English. The options answered by `images.getScreenCaptureOptions` carry the sharing snapshot (T10).
 *
 * zh-CN: docs/screen-capture/ROADMAP.md P4.2 / P4.4, 附录 F: 共享屏幕捕获会话的文字来自 14 条自有资源 (11 种语言, 占位符相同, 只用 ASCII 标点, values-en 与默认资源相同);
 * 没有 Android Context 时使用 [ScreenCaptureMessages] 的英文后备文本, 且与默认 `values/strings.xml` 一致. 提示的 logcat 行保持英文.
 * `images.getScreenCaptureOptions` 返回的参数附带共享快照 (T10).
 */
class ScreenCaptureMessagesTest {

    private val res = File("src/main/res")

    private fun spec(orientation: Int = ScreenCapturer.ORIENTATION_AUTO, width: Int = -1, height: Int = -1, scope: String? = "entire_screen", isAsync: Boolean = false) =
        Spec(orientation, width, height, scope, isAsync)

    @Test
    fun fallbacksAreUsedWithoutAnApplicationContext() = withoutApplicationContext {
        val auto = spec()
        val landscape = Notice(Reason.ORIENTATION, spec(ScreenCapturer.ORIENTATION_LANDSCAPE), auto)
        assertEquals(
            "Another screen capture session is created and the current one will stop: orientation landscape differs from auto of the current session",
            ScreenCaptureMessages.separateSession(landscape),
        )
        assertEquals(landscape.message, ScreenCaptureMessages.separateSession(landscape))
        assertEquals(
            "size 540x1200 differs from 720x1280 of the current session",
            ScreenCaptureMessages.reason(Notice(Reason.SIZE, spec(ScreenCapturer.ORIENTATION_NONE, 540, 1200), spec(ScreenCapturer.ORIENTATION_NONE, 720, 1280))),
        )
        assertEquals(
            "size 540x1200 differs from the display size of the current session",
            ScreenCaptureMessages.reason(Notice(Reason.SIZE, spec(ScreenCapturer.ORIENTATION_NONE, 540, 1200), auto)),
        )
        assertEquals(
            "capture scope \"Choose when requesting (single app or entire screen)\" differs from \"Entire screen\" of the current session",
            ScreenCaptureMessages.reason(Notice(Reason.SCOPE, spec(scope = "user_choice"), auto)),
        )
        assertEquals("an asynchronous request (isAsync) does not share a session", ScreenCaptureMessages.reason(Notice(Reason.ASYNC_REQUEST, spec(isAsync = true), auto)))
        assertEquals("the current session is asynchronous (isAsync) and is not shared", ScreenCaptureMessages.reason(Notice(Reason.EXCLUSIVE_SESSION, auto, spec(isAsync = true))))
        assertEquals("the current session was created while screen capture session sharing was off", ScreenCaptureMessages.reason(Notice(Reason.PRIVATE_SESSION, auto, auto)))
        assertEquals("screen capture session sharing is off", ScreenCaptureMessages.reason(Notice(Reason.SHARING_DISABLED, auto, auto)))
        assertEquals("The screen capture session was replaced by a newer request, the next capture requests screen capture again", ScreenCaptureMessages.replaced())
        assertEquals(
            "The screen capture session gets no frames any more (a screen mirroring or recording such as scrcpy may have started, " +
                    "stopped or restarted after it), the next capture requests screen capture again",
            ScreenCaptureMessages.noFrames(),
        )
        assertEquals("Screen capture was stopped from its notification, the next capture requests screen capture again", ScreenCaptureMessages.stoppedByUser())
        assertEquals(
            "The shared screen capture session is already being recorded by runtime@1: one screen recording at a time, " +
                    "stop that recording first or turn off screen capture session sharing",
            ScreenCaptureRecordingBusyException("runtime@1").message,
        )
    }

    @Test
    fun theRefusedAutomaticRequestAndTheCapturersHaveEnglishFallbacks() = withoutApplicationContext {
        // docs/issues/ROADMAP.md P23, D22: the message says denied or timed out and how to request again.
        // zh-CN: docs/issues/ROADMAP.md P23, D22: 消息说明是被拒绝还是超时, 以及如何重新申请.
        assertEquals(
            "Screen capture was denied, so this execution does not request it automatically again: call requestScreenCapture() to request it again",
            ScreenCaptureMessages.autoRequestRefused(ScreenCaptureAutoRequestGate.Refusal.DENIED),
        )
        assertEquals(
            "The screen capture request timed out, so this execution does not request it automatically again: call requestScreenCapture() to request it again",
            ScreenCaptureMessages.autoRequestRefused(ScreenCaptureAutoRequestGate.Refusal.TIMED_OUT),
        )
        // D23: one capturer, the first one of several and how many in all, none.
        // zh-CN: D23: 单个捕获者, 多个时的第一个与总数, 没有捕获者.
        assertEquals("Capturing for: main.js", ScreenCaptureMessages.capturers(listOf("main.js")))
        assertEquals("Capturing for: Claude Desktop (MCP Server)", ScreenCaptureMessages.capturers(listOf("Claude Desktop (MCP Server)")))
        assertEquals("Capturing for: 3-Stove Agent", ScreenCaptureMessages.capturers(listOf("3-Stove Agent")))
        assertEquals("Capturing for: main.js and others (2 in total)", ScreenCaptureMessages.capturers(listOf("main.js", "tool.mjs")))
        assertEquals("Capturing for: main.js and others (3 in total)", ScreenCaptureMessages.capturers(listOf("main.js", "main.js", "MCP Server")))
        assertEquals(null, ScreenCaptureMessages.capturers(emptyList()))
    }

    @Test
    fun everyReasonHasAText() = withoutApplicationContext {
        val texts = Reason.entries.map { ScreenCaptureMessages.reason(Notice(it, spec(ScreenCapturer.ORIENTATION_NONE, 1, 2), spec())) }
        assertEquals(texts.toString(), Reason.entries.size, texts.toSet().size)
    }

    @Test
    fun fallbacksMatchTheDefaultResources() {
        val default = stringsOf("values")
        val calls = RESOURCE_CALL.findAll(File(SOURCE).readText()).map { it.groupValues[1] to unescapeKotlin(it.groupValues[2]) }.toList()
        assertEquals(calls.toString(), NEW.count { it.startsWith("text_screen_capture_session_") } + 2, calls.size)
        val wrong = calls.filter { (name, fallback) -> default[name] != fallback }
        assertEquals(emptyList<Pair<String, String>>(), wrong)
        val used = calls.map { it.first }.toSet()
        assertTrue(NEW.filter { it.startsWith("text_screen_capture_session_") }.all { it in used })
    }

    @Test
    fun newMessagesExistInEveryLanguage() {
        val default = stringsOf("values")
        val problems = LANGUAGES.flatMap { dir ->
            val strings = stringsOf(dir)
            NEW.mapNotNull { name ->
                val text = strings[name] ?: return@mapNotNull "$dir: $name is missing"
                when {
                    placeholders(text) != placeholders(default.getValue(name)) -> "$dir: $name has placeholders ${placeholders(text)}"
                    text.any { it in FULL_WIDTH_PUNCTUATION } -> "$dir: $name uses full-width punctuation"
                    dir == "values-en" && text != default.getValue(name) -> "$dir: $name differs from the default resource"
                    else -> null
                }
            }
        }
        assertTrue(problems.joinToString(System.lineSeparator()), problems.isEmpty())
    }

    @Test
    fun theSettingsPageHasTheSharingSwitchAfterTheCaptureScope() {
        val page = File("src/app/res/xml/fragment_preferences.xml").readText()
        val scope = page.indexOf("@string/key_screen_capture_scope\"")
        val sharing = page.indexOf("@string/key_screen_capture_sharing\"")
        assertTrue("the switch follows the capture scope", scope in 0 until sharing)
        val element = page.substring(page.lastIndexOf('<', sharing), page.indexOf("/>", sharing))
        assertTrue(element, element.contains("ThemeColorSwitchPreference") && element.contains("app:defaultValue=\"true\""))
        assertTrue(element, element.contains("@string/description_screen_capture_sharing") && element.contains("@string/summary_screen_capture_sharing"))
    }

    @Test
    fun optionsCarryTheSharingSnapshot() {
        val created = ScreenCapturer.Options(720, 1280, ScreenCapturer.ORIENTATION_NONE, 320, false)
        assertFalse(created.isShared)
        assertEquals(0, created.participants())
        assertEquals(ScreenCapturer.Options(720, 1280, ScreenCapturer.ORIENTATION_NONE, 320, false, false, 0), created)
        val answered = ScreenCapturer.Options(720, 1280, ScreenCapturer.ORIENTATION_NONE, 320, false, true, 2)
        assertTrue(answered.toString(), answered.toString().endsWith("isAsync=false, isShared=true, participants=2}"))
        // Public methods of the record are members of the object scripts get: only the seven accessors, no helper.
        // zh-CN: 记录的公开方法都是脚本所得对象的成员: 只有七个访问器, 没有辅助方法.
        val members = ScreenCapturer.Options::class.java.declaredMethods.filter { java.lang.reflect.Modifier.isPublic(it.modifiers) }.map { it.name }.toSet()
        assertEquals(setOf("width", "height", "orientation", "density", "isAsync", "isShared", "participants", "equals", "hashCode", "toString"), members)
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

    /** The value of a Kotlin string literal's body: a backslash escapes the next character. */
    private fun unescapeKotlin(body: String): String = Regex("""\\(.)""").replace(body) { it.groupValues[1] }

    private fun placeholders(text: String) = Regex("%(\\d+\\$)?[sd]").findAll(text).map { it.value }.toList().sorted()

    /** `<string name="x">...</string>` entries of one file, with the Android escapes resolved. */
    /**
     * The strings of [dir] in the shared and the app resources (P4.5 moved the strings only the app flavor uses to src/app/res).
     * zh-CN: [dir] 在共用与 app 资源中的字符串 (P4.5 把只有 app 风味用到的字符串移到了 src/app/res).
     */
    private fun stringsOf(dir: String): Map<String, String> =
        listOf(res, File("src/app/res")).map { File(it, "$dir/strings.xml") }.filter { it.isFile }.fold(emptyMap()) { all, file -> all + resources(file) }

    private fun resources(file: File): Map<String, String> =
        Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL).findAll(file.readText()).associate { it.groupValues[1] to unescape(it.groupValues[2]) }

    private fun unescape(raw: String): String {
        val text = raw.trim().removePrefix("<![CDATA[").removeSuffix("]]>")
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

    private companion object {

        const val SOURCE = "src/main/java/org/autojs/autojs/core/image/capture/ScreenCaptureMessages.kt"

        /**
         * The 14 resources of appendix F (P4.1 / P4.2), the no-frames notice of P5.0, the notice of the notification's stop (P5.5),
         * and the refused automatic request and the capturers of the notification (docs/issues/ROADMAP.md P23, D22 / D23).
         * zh-CN: 附录 F 的 14 条资源 (P4.1 / P4.2), P5.0 的停帧提示, 通知 "停止" 的提示 (P5.5), 以及自动申请被拒的提示与通知中的捕获者
         * (docs/issues/ROADMAP.md P23, D22 / D23).
         */
        val NEW = listOf(
            "description_screen_capture_sharing", "summary_screen_capture_sharing", "text_screen_capture_sharing",
            "text_screen_capture_session_separate", "text_screen_capture_session_replaced", "text_screen_capture_session_recording_busy",
            "text_screen_capture_session_no_frames", "text_screen_capture_session_stopped_by_user",
            "text_screen_capture_session_reason_async_request", "text_screen_capture_session_reason_async_session",
            "text_screen_capture_session_reason_private_session", "text_screen_capture_session_reason_orientation",
            "text_screen_capture_session_reason_size", "text_screen_capture_session_reason_size_display",
            "text_screen_capture_session_reason_scope", "text_screen_capture_session_reason_sharing_disabled",
            "text_screen_capture_session_auto_request_denied", "text_screen_capture_session_auto_request_timed_out",
            "text_screen_capture_session_capturer", "text_screen_capture_session_capturers",
        )

        val LANGUAGES = listOf("values", "values-en", "values-ar", "values-es", "values-fr", "values-ja", "values-ko", "values-ru", "values-zh", "values-zh-rHK", "values-zh-rTW")

        /** `resource(R.string.<name>, "<fallback>"`: the resource name and the fallback literal. */
        val RESOURCE_CALL = Regex("""resource\(\s*R\.string\.(\w+),\s*"((?:[^"\\]|\\.)*)"""")

        /** Full-width comma, full stop, colon, semicolon, marks, brackets, quotes, enumeration comma and the Arabic comma. */
        val FULL_WIDTH_PUNCTUATION = listOf(0xFF0C, 0x3002, 0xFF1A, 0xFF1B, 0xFF01, 0xFF1F, 0xFF08, 0xFF09, 0x201C, 0x201D, 0x2018, 0x2019, 0x3001, 0x060C).map { it.toChar() }.toSet()
    }

}
