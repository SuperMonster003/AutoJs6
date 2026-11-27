package org.autojs.autojs.runtime.api.ai

import org.autojs.autojs.core.plugin.agent.ThreeStoveAgentControlException
import org.autojs.autojs.runtime.api.modules.ai.AiAgentJsErrors
import org.autojs.autojs.runtime.api.modules.differential.DifferentialRhino
import org.autojs.plugin.three.stove.agent.api.ThreeStoveAgentContract
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mozilla.javascript.JavaScriptException
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject

/**
 * The copies in main of the contract values of 3-Stove Agent (docs/inrt-slim/ROADMAP.md P6.26, D55) are those of the
 * plugin contract, in the same order, and a failure of the plugin client keeps its code and hint as a script error.
 *
 * zh-CN: main 中 3-Stove Agent 契约值的副本 (docs/inrt-slim/ROADMAP.md P6.26, D55) 与插件契约相同且顺序一致, 插件客户端的失败作为脚本错误时保留错误码与提示.
 */
class AiAgentContractValuesTest {

    private lateinit var rhino: DifferentialRhino

    @Before
    fun setUp() {
        rhino = DifferentialRhino()
    }

    @After
    fun tearDown() {
        rhino.close()
    }

    @Test
    fun theCopiesAreTheValuesOfTheContract() {
        assertEquals(ThreeStoveAgentContract.ERROR_CODES.toList(), AiAgentContractValues.ERROR_CODES.toList())
        assertEquals(ThreeStoveAgentContract.RUN_STATES.toList(), AiAgentContractValues.RUN_STATES.toList())
        assertEquals(ThreeStoveAgentContract.ERROR_INVALID_REQUEST, AiAgentContractValues.ERROR_INVALID_REQUEST)
        assertTrue(ThreeStoveAgentContract.TERMINAL_RUN_STATES.all { it in AiAgentContractValues.RUN_STATES })
    }

    @Test
    fun aFailureOfThePluginClientKeepsItsCodeAndHint() {
        val error = try {
            AiAgentJsErrors.raise(ThreeStoveAgentControlException("QUEUE_FULL", "h"))
        } catch (e: JavaScriptException) {
            e.value as Scriptable
        }
        assertEquals("QUEUE_FULL", ScriptableObject.getProperty(error, "code"))
        assertEquals("QUEUE_FULL", ScriptableObject.getProperty(error, "message"))
        assertEquals("h", ScriptableObject.getProperty(error, "hint"))
    }

    @Test
    fun aMessageThatIsACodeOfTheContractIsThatCode() {
        val codeOf = { error: Exception ->
            try {
                AiAgentJsErrors.raise(error)
            } catch (e: JavaScriptException) {
                ScriptableObject.getProperty(e.value as Scriptable, "code")
            }
        }
        ThreeStoveAgentContract.ERROR_CODES.forEach { assertEquals(it, codeOf(IllegalStateException(it))) }
        assertEquals(ThreeStoveAgentContract.ERROR_INVALID_REQUEST, codeOf(IllegalArgumentException("Agent goal must be a string")))
        assertEquals("JOIN_TIMEOUT", codeOf(java.util.concurrent.TimeoutException()))
    }

}
