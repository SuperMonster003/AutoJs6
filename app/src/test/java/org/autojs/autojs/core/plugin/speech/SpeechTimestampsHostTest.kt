package org.autojs.autojs.core.plugin.speech

import com.google.gson.JsonParser
import org.autojs.autojs.runtime.api.speech.SpeechScriptArguments
import org.autojs.plugin.speech.api.SpeechContract
import org.autojs.plugin.speech.api.SpeechErrorCodes
import org.autojs.plugin.speech.api.SpeechResultKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The host side of word timestamps (3-Macaw Speech roadmap P15.3, D256 - D264): the option `timestamps` of `recognize`,
 * `listen` and `thenListen`, sent only to a plugin that offers `speechTimestamps`, the warning instead of a failure with
 * an older plugin, and the three arrays of a segment or final result turned into `words`.
 * zh-CN: 字词时间戳的宿主侧 (3-Macaw Speech 路线图 P15.3, D256 - D264): `recognize`, `listen` 与 `thenListen` 的选项 `timestamps`, 只发给提供
 * `speechTimestamps` 的插件, 插件较旧时给警告而不是失败, 以及段或最终结果的三个数组转换为 `words`.
 */
class SpeechTimestampsHostTest {

    private fun json(text: String) = JsonParser.parseString(text)

    private fun result(text: String, offsets: List<Int>?, starts: List<Int>?, ends: List<Int>?): Map<String, Any?> = linkedMapOf<String, Any?>(
        SpeechResultKeys.TEXT to text,
        SpeechResultKeys.START_MILLIS to 100,
        SpeechResultKeys.END_MILLIS to 2000,
    ).apply {
        offsets?.let { put(SpeechResultKeys.WORD_OFFSETS, it) }
        starts?.let { put(SpeechResultKeys.WORD_STARTS, it) }
        ends?.let { put(SpeechResultKeys.WORD_ENDS, it) }
    }

    private fun word(text: String, start: Int, end: Int) = mapOf(
        SpeechResultKeys.TEXT to text,
        SpeechResultKeys.START_MILLIS to start,
        SpeechResultKeys.END_MILLIS to end,
    )

    @Test
    fun arraysBecomeWordsAndAreDropped() {
        val reported = mutableListOf<String>()
        val plain = SpeechBundles.withWords(result("Hello, world.", listOf(0, 6), listOf(120, 640), listOf(640, 2000))) { reported += it }
        assertEquals(listOf(word("Hello,", 120, 640), word(" world.", 640, 2000)), plain[SpeechBundles.FIELD_WORDS])
        listOf(SpeechResultKeys.WORD_OFFSETS, SpeechResultKeys.WORD_STARTS, SpeechResultKeys.WORD_ENDS).forEach { assertFalse(it, plain.containsKey(it)) }
        assertEquals("Hello, world.", plain[SpeechResultKeys.TEXT])
        assertEquals(100, plain[SpeechResultKeys.START_MILLIS])
        assertEquals(emptyList<String>(), reported)
        // The elements joined give the text (D257). zh-CN: 各元素拼接后等于文本 (D257).
        @Suppress("UNCHECKED_CAST")
        val words = plain[SpeechBundles.FIELD_WORDS] as List<Map<String, Any?>>
        assertEquals("Hello, world.", words.joinToString("") { it[SpeechResultKeys.TEXT] as String })
    }

    @Test
    fun oneElementPerCjkCharacterAndEqualTimes() {
        val plain = SpeechBundles.withWords(result("你好.", listOf(0, 1), listOf(300, 300), listOf(300, 900)))
        assertEquals(listOf(word("你", 300, 300), word("好.", 300, 900)), plain[SpeechBundles.FIELD_WORDS])
        val single = SpeechBundles.withWords(result("...", listOf(0), listOf(100), listOf(2000)))
        assertEquals(listOf(word("...", 100, 2000)), single[SpeechBundles.FIELD_WORDS])
    }

    @Test
    fun arraysThatDoNotFitGiveNoWords() {
        val cases = mapOf(
            "lengths differ" to result("a b", listOf(0, 1), listOf(100, 200), listOf(200)),
            "first offset not 0" to result("a b", listOf(1), listOf(100), listOf(200)),
            "offsets not increasing" to result("a b", listOf(0, 0), listOf(100, 200), listOf(200, 300)),
            "offset past the text" to result("a b", listOf(0, 3), listOf(100, 200), listOf(200, 300)),
            "surrogate pair split" to result("a😀", listOf(0, 2), listOf(100, 200), listOf(200, 300)),
            "start after end" to result("a b", listOf(0, 1), listOf(100, 400), listOf(200, 300)),
            "starts decrease" to result("a b", listOf(0, 1), listOf(300, 200), listOf(300, 400)),
            "empty arrays" to result("a b", emptyList(), emptyList(), emptyList()),
            "one array missing" to result("a b", listOf(0), listOf(100), null),
            "empty text" to result("", listOf(0), listOf(100), listOf(200)),
        )
        cases.forEach { (case, given) ->
            val reported = mutableListOf<String>()
            val plain = SpeechBundles.withWords(given) { reported += it }
            assertFalse(case, plain.containsKey(SpeechBundles.FIELD_WORDS))
            assertFalse(case, plain.containsKey(SpeechResultKeys.WORD_OFFSETS))
            assertFalse(case, plain.containsKey(SpeechResultKeys.WORD_STARTS))
            assertEquals(case, 1, reported.size)
            assertEquals(case, given[SpeechResultKeys.TEXT], plain[SpeechResultKeys.TEXT])
        }
        val nonNumber = linkedMapOf<String, Any?>(
            SpeechResultKeys.TEXT to "ab",
            SpeechResultKeys.WORD_OFFSETS to listOf(0, "1"),
            SpeechResultKeys.WORD_STARTS to listOf(1, 2),
            SpeechResultKeys.WORD_ENDS to listOf(2, 3),
        )
        assertFalse(SpeechBundles.withWords(nonNumber).containsKey(SpeechBundles.FIELD_WORDS))
    }

    @Test
    fun resultsWithoutArraysStayAsTheyAre() {
        val plain = result("Hello", null, null, null)
        assertSame(plain, SpeechBundles.withWords(plain) { fail(it) })
    }

    @Test
    fun timestampsAreSentOnlyToAPluginThatOffersThem() {
        val current = SpeechPeer(3, setOf(SpeechContract.FEATURE_ASR, SpeechContract.FEATURE_TIMESTAMPS))
        assertTrue(current.sendsTimestamps(true))
        assertFalse(current.sendsTimestamps(false))
        assertNull(current.timestampsWarning(true))
        // 3-Macaw Speech 1.6.x: version 3 without the feature (D264). zh-CN: 3-Macaw Speech 1.6.x: 版本 3 但没有该功能 (D264).
        val old = SpeechPeer(3, setOf(SpeechContract.FEATURE_ASR, SpeechContract.FEATURE_PREPARE))
        assertFalse(old.sendsTimestamps(true))
        assertNull(old.timestampsWarning(false))
        val warning = old.timestampsWarning(true)!!
        assertEquals(SpeechErrorCodes.FEATURE_UNAVAILABLE, warning[SpeechBundles.FIELD_CODE])
        val message = warning[SpeechBundles.FIELD_MESSAGE] as String
        assertTrue(message, message.contains("3-Macaw Speech 1.7.0"))
        assertTrue(message, message.contains("does not declare \"${SpeechContract.FEATURE_TIMESTAMPS}\""))
        // A version 2 plugin that lists it does not offer it. zh-CN: 列出它的版本 2 插件并不提供.
        val v2 = SpeechPeer(2, setOf(SpeechContract.FEATURE_TIMESTAMPS))
        assertFalse(v2.sendsTimestamps(true))
        assertTrue(v2.timestampsWarning(true)!![SpeechBundles.FIELD_MESSAGE].toString().contains("version 2"))
        assertEquals(3, SpeechContract.featureVersion(SpeechContract.FEATURE_TIMESTAMPS))
        assertTrue(SpeechContract.FEATURE_TIMESTAMPS in SpeechContract.FEATURES_V3)
    }

    @Test
    fun theWarningGoesAfterThePluginWarnings() {
        val warning = SpeechPeer(3, emptySet()).timestampsWarning(true)!!
        val earlier = mapOf(SpeechBundles.FIELD_CODE to SpeechErrorCodes.FEATURE_UNAVAILABLE, SpeechBundles.FIELD_MESSAGE to "hotwords")
        val plain = linkedMapOf<String, Any?>(SpeechResultKeys.TEXT to "x", SpeechResultKeys.WARNINGS to listOf(earlier))
        assertEquals(listOf(earlier, warning), SpeechBundles.withWarning(plain, warning)[SpeechResultKeys.WARNINGS])
        assertEquals(listOf(warning), SpeechBundles.withWarning(mapOf(SpeechResultKeys.TEXT to "x"), warning)[SpeechResultKeys.WARNINGS])
        assertEquals(listOf(earlier), plain[SpeechResultKeys.WARNINGS])
    }

    @Test
    fun scriptsAskForTimestampsWithABoolean() {
        assertFalse(SpeechScriptArguments.recognize(null).request.timestamps)
        assertFalse(SpeechScriptArguments.recognize(json("{}")).request.timestamps)
        assertTrue(SpeechScriptArguments.recognize(json("{\"timestamps\":true}")).request.timestamps)
        assertFalse(SpeechScriptArguments.listen(json("{}")).timestamps)
        assertTrue(SpeechScriptArguments.listen(json("{\"timestamps\":true}")).timestamps)
        val wake = SpeechScriptArguments.wake(json("\"hey\""), json("{\"thenListen\":{\"timestamps\":true}}"))
        assertTrue(wake.thenListen!!.timestamps)
        assertFalse(SpeechScriptArguments.wake(json("\"hey\""), json("{\"thenListen\":true}")).thenListen!!.timestamps)
        try {
            SpeechScriptArguments.recognize(json("{\"timestamps\":\"yes\"}"))
            fail("a string is not a boolean")
        } catch (e: SpeechPluginException) {
            assertEquals(SpeechErrorCodes.INVALID_OPTIONS, e.code)
            assertTrue(e.error.message, e.error.message.contains("timestamps"))
        }
        // `timestamps` is not an option of the wake session itself. zh-CN: `timestamps` 不是唤醒会话本身的选项.
        try {
            SpeechScriptArguments.wake(json("\"hey\""), json("{\"timestamps\":true}"))
            fail("timestamps belongs to thenListen")
        } catch (e: SpeechPluginException) {
            assertEquals(SpeechErrorCodes.INVALID_OPTIONS, e.code)
        }
    }
}
