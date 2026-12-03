package org.autojs.autojs.runtime.api.speech

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import org.autojs.autojs.core.plugin.speech.SpeechPluginException
import org.autojs.autojs.core.plugin.speech.SpeechResidentRule
import org.autojs.autojs.core.plugin.speech.SpeechResidentSet
import org.autojs.plugin.speech.api.SpeechErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The argument rules of microphone contention (3-Macaw Speech roadmap P15.4, D278, D279): `autoYield` of `speech.wake`
 * and the `{ rules?, autoYield? }` of `speech.resident.set`, where the array of rules still stands for `{ rules }`.
 * zh-CN: 麦克风占用的参数规则 (3-Macaw Speech 路线图 P15.4, D278, D279): `speech.wake` 的 `autoYield`, 以及 `speech.resident.set` 的
 * `{ rules?, autoYield? }`, 规则数组仍等同于 `{ rules }`.
 */
class SpeechScriptArgumentsMicrophoneTest {

    private fun json(text: String): JsonElement = JsonParser.parseString(text)

    private fun refused(block: () -> Unit): String {
        try {
            block()
            fail("expected ${SpeechErrorCodes.INVALID_OPTIONS}")
        } catch (e: SpeechPluginException) {
            assertEquals(SpeechErrorCodes.INVALID_OPTIONS, e.code)
            return e.error.message
        }
        throw AssertionError()
    }

    @Test
    fun wakeAutoYieldIsABooleanOrAbsent() {
        assertNull(SpeechScriptArguments.wake(json("\"hey\""), null).autoYield)
        assertNull(SpeechScriptArguments.wake(json("\"hey\""), json("{}")).autoYield)
        assertNull(SpeechScriptArguments.wake(json("\"hey\""), json("{\"autoYield\":null}")).autoYield)
        assertEquals(true, SpeechScriptArguments.wake(json("\"hey\""), json("{\"autoYield\":true}")).autoYield)
        assertEquals(false, SpeechScriptArguments.wake(json("\"hey\""), json("{\"background\":true,\"autoYield\":false}")).autoYield)
        assertTrue(refused { SpeechScriptArguments.wake(json("\"hey\""), json("{\"autoYield\":1}")) }.contains("options.autoYield"))
        refused { SpeechScriptArguments.wake(json("\"hey\""), json("{\"autoYield\":\"true\"}")) }
        // The listen options of thenListen do not take it: the session yields as a whole. zh-CN: thenListen 的听写选项不接受它, 让出的是整个会话.
        refused { SpeechScriptArguments.wake(json("\"hey\""), json("{\"thenListen\":{\"autoYield\":true}}")) }
    }

    @Test
    fun residentSetTakesRulesAutoYieldOrBoth() {
        val rules = listOf(SpeechResidentRule("hello"))
        assertEquals(SpeechResidentSet(rules = rules), SpeechScriptArguments.residentSet(json("[\"hello\"]")))
        assertEquals(SpeechResidentSet(rules = rules), SpeechScriptArguments.residentSet(json("{\"rules\":[\"hello\"]}")))
        assertEquals(SpeechResidentSet(autoYield = false), SpeechScriptArguments.residentSet(json("{\"autoYield\":false}")))
        assertEquals(SpeechResidentSet(rules = rules, autoYield = true), SpeechScriptArguments.residentSet(json("{\"rules\":[\"hello\"],\"autoYield\":true}")))
        assertEquals(SpeechResidentSet(rules = emptyList()), SpeechScriptArguments.residentSet(json("[]")))
        // rules: null keeps the rules (D279). zh-CN: rules 为 null 时保留原规则.
        assertEquals(SpeechResidentSet(autoYield = true), SpeechScriptArguments.residentSet(json("{\"rules\":null,\"autoYield\":true}")))
    }

    @Test
    fun residentSetRefusesEmptyAndBadConfigs() {
        assertTrue(refused { SpeechScriptArguments.residentSet(json("{}")) }.contains("autoYield"))
        refused { SpeechScriptArguments.residentSet(json("{\"rules\":null}")) }
        refused { SpeechScriptArguments.residentSet(null) }
        refused { SpeechScriptArguments.residentSet(json("\"hello\"")) }
        assertTrue(refused { SpeechScriptArguments.residentSet(json("{\"autoYield\":\"no\"}")) }.contains("config.autoYield"))
        refused { SpeechScriptArguments.residentSet(json("{\"rules\":\"hello\"}")) }
        // paused is not part of the configuration: it belongs to pause() / resume() (D277). zh-CN: paused 不属于配置, 由 pause() / resume() 管.
        refused { SpeechScriptArguments.residentSet(json("{\"paused\":true}")) }
        refused { SpeechScriptArguments.residentSet(json("{\"enabled\":true}")) }
        // residentRules keeps requiring the rules. zh-CN: residentRules 仍要求给出规则.
        refused { SpeechScriptArguments.residentRules(json("{\"autoYield\":true}")) }
    }
}
