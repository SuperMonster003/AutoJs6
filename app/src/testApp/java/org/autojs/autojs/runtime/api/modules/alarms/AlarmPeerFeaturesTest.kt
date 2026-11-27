package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.core.plugin.alarm.AlarmPeer
import org.autojs.autojs.rhino.TopLevelScope
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmFeatures
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject

/**
 * Bare Rhino: a feature the bound 3-Chime Alarm plugin does not offer fails with `PLUGIN_INCOMPATIBLE`, the hint to the
 * install wizard and the release to update to (3-Chime Alarm roadmap P7.3). The plugin peer is the plugin part, so the
 * test runs in the app flavor (docs/inrt-slim/ROADMAP.md P6.26); the rest of the error mapping is in `AlarmsJsErrorsTest`.
 *
 * zh-CN: 裸 Rhino: 已绑定的 3-Chime Alarm 插件不提供的功能以 `PLUGIN_INCOMPATIBLE` 失败, 带指向安装向导的提示与应更新到的版本 (3-Chime Alarm
 * 路线图 P7.3). 插件对端属于插件部分, 所以用例在 app 风味中运行 (docs/inrt-slim/ROADMAP.md P6.26); 错误映射的其余部分在 `AlarmsJsErrorsTest` 中.
 */
class AlarmPeerFeaturesTest {

    private lateinit var context: Context
    private lateinit var scope: TopLevelScope

    private val hints: (String) -> String? = { AlarmsJsErrors.hint(it, "Plugin Center", "Install Wizard") }

    @Before
    fun enterContext() {
        context = Context.enter().apply {
            languageVersion = Context.VERSION_ES6
            isInterpretedMode = true
        }
        scope = TopLevelScope().apply { initStandardObjects(context, false) }
    }

    @After
    fun exitContext() {
        Context.exit()
    }

    @Test
    fun aMissingFeatureIsIncompatibleAndNamesTheReleaseToUpdateTo() {
        // 3-Chime Alarm 1.0.x offers alarms only; alarms.timers / alarms.stopwatch need 1.1.0 (P7.3, derived decision T133).
        val cause = try {
            AlarmPeer(1, setOf(AlarmFeatures.ALARMS)).requireFeature(AlarmFeatures.TIMERS)
            throw AssertionError("PLUGIN_INCOMPATIBLE expected")
        } catch (e: AlarmPluginException) {
            e
        }
        val value = AlarmsJsErrors.toJs(context, scope, cause, hints) as Scriptable
        assertTrue(isAlarmError(value))
        assertEquals(AlarmErrorCodes.PLUGIN_INCOMPATIBLE, ScriptableObject.getProperty(value, "code"))
        assertEquals("Plugin Center > Install Wizard > 3-Chime Alarm", ScriptableObject.getProperty(value, "hint"))
        val message = ScriptableObject.getProperty(value, "message").toString()
        assertTrue(message, message.contains("does not offer \"timers\""))
        assertTrue(message, message.endsWith("update 3-Chime Alarm to 1.1.0 or later"))
    }

    private fun isAlarmError(value: Scriptable): Boolean {
        ScriptableObject.putProperty(scope, "__probe", value)
        ScriptableObject.putProperty(scope, "AlarmError", AlarmsJsErrors.constructor(context, scope))
        return evaluate("__probe instanceof AlarmError && __probe instanceof Error") == "true"
    }

    private fun evaluate(source: String): String = Context.toString(context.evaluateString(scope, source, "test.js", 1, null))
}
