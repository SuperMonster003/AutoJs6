package org.autojs.autojs.runtime.api.speech

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import org.autojs.autojs.core.plugin.speech.SpeechPluginException
import org.autojs.autojs.core.plugin.speech.SpeechPrepareRequest
import org.autojs.autojs.core.plugin.speech.SpeechResidentRule
import org.autojs.plugin.speech.api.SpeechContract
import org.autojs.plugin.speech.api.SpeechErrorCodes
import org.autojs.plugin.speech.api.SpeechLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The argument rules contract version 3 adds to the `speech` script API (3-Macaw Speech roadmap P11.1.3, D184 - D188,
 * D196, D198): `keepLoaded` / `background` of `listen` / `wake`, the options of `speech.prepare`, the lease id of
 * `speech.release` and the configuration and events of `speech.resident`.
 * zh-CN: 契约版本 3 为 `speech` 脚本 API 增加的参数规则 (3-Macaw Speech 路线图 P11.1.3, D184 - D188, D196, D198): `listen` / `wake` 的
 * `keepLoaded` / `background`, `speech.prepare` 的选项, `speech.release` 的租约 id, 以及 `speech.resident` 的配置与事件.
 */
class SpeechScriptArgumentsV3Test {

    private fun json(text: String): JsonElement = JsonParser.parseString(text)

    private fun refused(code: String = SpeechErrorCodes.INVALID_OPTIONS, block: () -> Unit): String {
        try {
            block()
            fail("expected $code")
        } catch (e: SpeechPluginException) {
            assertEquals(code, e.code)
            return e.error.message
        }
        throw AssertionError()
    }

    @Test
    fun keepLoadedMapsTrueMinutesAndNothing() {
        assertEquals(SpeechLimits.KEEP_LOADED_UNTIL_RELEASED, SpeechScriptArguments.listen(json("{\"keepLoaded\":true}")).keepLoaded)
        assertEquals(30, SpeechScriptArguments.listen(json("{\"keepLoaded\":30}")).keepLoaded)
        assertEquals(SpeechLimits.MAX_KEEP_LOADED_MINUTES, SpeechScriptArguments.listen(json("{\"keepLoaded\":1440}")).keepLoaded)
        assertNull(SpeechScriptArguments.listen(json("{\"keepLoaded\":false}")).keepLoaded)
        assertNull(SpeechScriptArguments.listen(json("{\"keepLoaded\":0}")).keepLoaded)
        assertNull(SpeechScriptArguments.listen(json("{\"keepLoaded\":null}")).keepLoaded)
        assertNull(SpeechScriptArguments.listen(json("{}")).keepLoaded)
        assertNull(SpeechScriptArguments.listen(null).keepLoaded)
    }

    @Test
    fun keepLoadedRefusesOtherValues() {
        assertTrue(refused(SpeechErrorCodes.LIMIT_EXCEEDED) { SpeechScriptArguments.listen(json("{\"keepLoaded\":1441}")) }.contains("1440"))
        refused { SpeechScriptArguments.listen(json("{\"keepLoaded\":-1}")) }
        refused { SpeechScriptArguments.listen(json("{\"keepLoaded\":1.5}")) }
        assertTrue(refused { SpeechScriptArguments.listen(json("{\"keepLoaded\":\"yes\"}")) }.contains("options.keepLoaded"))
        refused { SpeechScriptArguments.listen(json("{\"keepLoaded\":{}}")) }
    }

    @Test
    fun keepLoadedBelongsToTheTopLevelOnly() {
        // A thenListen round never carries keepLoaded (D196). zh-CN: thenListen 轮次从不携带 keepLoaded (D196).
        val message = refused { SpeechScriptArguments.wake(json("\"hey\""), json("{\"thenListen\":{\"keepLoaded\":true}}")) }
        assertTrue(message, message.contains("keepLoaded"))
        val wake = SpeechScriptArguments.wake(json("\"hey\""), json("{\"keepLoaded\":5,\"thenListen\":true}"))
        assertEquals(5, wake.keepLoaded)
        assertNull(wake.thenListen!!.keepLoaded)
    }

    @Test
    fun wakeReadsBackground() {
        assertFalse(SpeechScriptArguments.wake(json("\"hey\""), null).background)
        assertNull(SpeechScriptArguments.wake(json("\"hey\""), null).keepLoaded)
        assertTrue(SpeechScriptArguments.wake(json("\"hey\""), json("{\"background\":true}")).background)
        assertFalse(SpeechScriptArguments.wake(json("\"hey\""), json("{\"background\":false}")).background)
        refused { SpeechScriptArguments.wake(json("\"hey\""), json("{\"background\":\"on\"}")) }
    }

    @Test
    fun prepareTakesModelLanguageAndKind() {
        assertEquals(SpeechPrepareRequest(), SpeechScriptArguments.prepare(null))
        assertEquals(SpeechContract.KIND_ASR, SpeechScriptArguments.prepare(json("{}")).kind)
        assertEquals(
            SpeechPrepareRequest(model = "kws.zipformer.zh", kind = SpeechContract.KIND_KWS),
            SpeechScriptArguments.prepare(json("{\"model\":\"kws.zipformer.zh\",\"kind\":\"kws\"}")),
        )
        assertEquals("en", SpeechScriptArguments.prepare(json("{\"language\":\"en\"}")).language)
        assertTrue(refused { SpeechScriptArguments.prepare(json("{\"kind\":\"tts\"}")) }.contains("options.kind"))
        refused { SpeechScriptArguments.prepare(json("{\"keepLoaded\":true}")) }
        refused { SpeechScriptArguments.prepare(json("\"asr\"")) }
    }

    @Test
    fun releaseNeedsALeaseId() {
        assertEquals("lease-1", SpeechScriptArguments.leaseId(json("\"lease-1\"")))
        refused { SpeechScriptArguments.leaseId(null) }
        refused { SpeechScriptArguments.leaseId(json("3")) }
    }

    @Test
    fun residentRulesAcceptBothShapes() {
        val expected = listOf(
            SpeechResidentRule("hello"),
            SpeechResidentRule("run it", SpeechContract.RESIDENT_ACTION_SCRIPT, "a.js", "{\"x\":1}"),
            SpeechResidentRule("ping", SpeechContract.RESIDENT_ACTION_BROADCAST),
        )
        val rules = "[\"hello\",{\"keyword\":\"run it\",\"action\":\"Script\",\"script\":\"a.js\",\"arguments\":\"{\\\"x\\\":1}\"},{\"keyword\":\"ping\",\"action\":\"broadcast\"}]"
        assertEquals(expected, SpeechScriptArguments.residentRules(json(rules)))
        assertEquals(expected, SpeechScriptArguments.residentRules(json("{\"rules\":$rules}")))
        assertEquals(emptyList<SpeechResidentRule>(), SpeechScriptArguments.residentRules(json("[]")))
    }

    @Test
    fun residentRulesRefuseBadRules() {
        refused { SpeechScriptArguments.residentRules(null) }
        refused { SpeechScriptArguments.residentRules(json("{\"rules\":\"hello\"}")) }
        refused { SpeechScriptArguments.residentRules(json("{\"rules\":[],\"enabled\":true}")) }
        refused { SpeechScriptArguments.residentRules(json("[\"hello\",\" hello \"]")) }
        refused { SpeechScriptArguments.residentRules(json("[\"  \"]")) }
        refused { SpeechScriptArguments.residentRules(json("[{\"keyword\":\"a\",\"action\":\"launch\"}]")) }
        refused { SpeechScriptArguments.residentRules(json("[{\"keyword\":\"a\",\"action\":\"script\"}]")) }
        refused { SpeechScriptArguments.residentRules(json("[{\"keyword\":\"a\",\"script\":\"a.js\"}]")) }
        refused { SpeechScriptArguments.residentRules(json("[{\"keyword\":\"a\",\"arguments\":\"x\"}]")) }
        refused { SpeechScriptArguments.residentRules(json("[{\"keyword\":\"a\",\"when\":\"now\"}]")) }
        val many = (1..SpeechLimits.MAX_RESIDENT_RULES + 1).joinToString(",", "[", "]") { "\"k$it\"" }
        refused(SpeechErrorCodes.LIMIT_EXCEEDED) { SpeechScriptArguments.residentRules(json(many)) }
        val long = "\"" + "x".repeat(SpeechLimits.MAX_RESIDENT_KEYWORD_CHARS + 1) + "\""
        refused(SpeechErrorCodes.LIMIT_EXCEEDED) { SpeechScriptArguments.residentRules(json("[$long]")) }
        val arguments = "\"" + "x".repeat(SpeechLimits.MAX_RESIDENT_ARGUMENTS_CHARS + 1) + "\""
        refused(SpeechErrorCodes.LIMIT_EXCEEDED) {
            SpeechScriptArguments.residentRules(json("[{\"keyword\":\"a\",\"action\":\"script\",\"script\":\"a.js\",\"arguments\":$arguments}]"))
        }
    }

    @Test
    fun residentHasOnlyTheHitEvent() {
        assertEquals(SpeechScriptArguments.RESIDENT_EVENT_HIT, SpeechScriptArguments.residentEvent(json("\"hit\"")))
        assertTrue(refused { SpeechScriptArguments.residentEvent(json("\"miss\"")) }.contains("hit"))
        refused { SpeechScriptArguments.residentEvent(null) }
    }
}
