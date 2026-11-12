package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.core.plugin.alarm.AlarmErrorMapper
import org.autojs.autojs.core.plugin.alarm.AlarmPeer
import org.autojs.autojs.core.plugin.alarm.AlarmPluginException
import org.autojs.autojs.rhino.TopLevelScope
import org.autojs.autojs.runtime.exception.WrappedIllegalArgumentException
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmFeatures
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.EcmaError
import org.mozilla.javascript.JavaScriptException
import org.mozilla.javascript.NativeObject
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject

/**
 * Bare Rhino: the `AlarmError` class, the error-code mapping with `hint` (the three degradation codes point at the plugin
 * center / install wizard) and the script value tree of `AlarmCalls.tree` (3-Chime Alarm roadmap P1.4, appendix A 10).
 */
class AlarmsJsErrorsTest {

    private lateinit var context: Context
    private lateinit var scope: TopLevelScope

    private val hints: (String) -> String? = { AlarmScriptValues.hint(it, "Plugin Center", "Install Wizard") }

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
    fun hintsOfTheDegradationCodes() {
        assertEquals("Plugin Center > Install Wizard > 3-Chime Alarm", hints(AlarmErrorCodes.PLUGIN_UNAVAILABLE))
        assertEquals("Plugin Center > Install Wizard > 3-Chime Alarm", hints(AlarmErrorCodes.PLUGIN_INCOMPATIBLE))
        assertEquals("Plugin Center > 3-Chime Alarm", hints(AlarmErrorCodes.PLUGIN_DISABLED))
        assertEquals("alarms.openPlugin('permissions')", hints(AlarmErrorCodes.PERMISSION_REQUIRED))
        assertEquals("alarms.system.handlers()", hints(AlarmErrorCodes.NO_HANDLER))
        assertNull(hints(AlarmErrorCodes.INVALID_OPTIONS))
        assertNull(hints(AlarmErrorCodes.NOT_FOUND))
    }

    @Test
    fun constructorBehavesLikeAnErrorSubclass() {
        val constructor = AlarmsJsErrors.constructor(context, scope)
        assertSame(constructor, AlarmsJsErrors.constructor(context, scope))
        ScriptableObject.putProperty(scope, "AlarmError", constructor)
        val result = evaluate(
            """
            var e = new AlarmError('gone', 'PLUGIN_UNAVAILABLE', 'somewhere');
            var plain = AlarmError('x');
            JSON.stringify({
                isError: e instanceof Error,
                isAlarmError: e instanceof AlarmError,
                plainIsAlarmError: plain instanceof AlarmError,
                name: e.name,
                message: e.message,
                code: e.code,
                hint: e.hint,
                text: String(e),
                keys: Object.keys(e),
                stack: typeof e.stack,
                defaults: [plain.code, plain.message, plain.hint],
            })
            """.trimIndent(),
        )
        assertEquals(
            """{"isError":true,"isAlarmError":true,"plainIsAlarmError":true,"name":"AlarmError","message":"gone","code":"PLUGIN_UNAVAILABLE",""" +
                """"hint":"somewhere","text":"AlarmError [PLUGIN_UNAVAILABLE]: gone","keys":["code","hint"],"stack":"string","defaults":["INTERNAL","x",null]}""",
            result,
        )
    }

    @Test
    fun degradationFailuresCarryCodeAndHint() {
        for ((code, hint) in listOf(
            AlarmErrorCodes.PLUGIN_UNAVAILABLE to "Plugin Center > Install Wizard > 3-Chime Alarm",
            AlarmErrorCodes.PLUGIN_DISABLED to "Plugin Center > 3-Chime Alarm",
            AlarmErrorCodes.PLUGIN_INCOMPATIBLE to "Plugin Center > Install Wizard > 3-Chime Alarm",
        )) {
            val cause = AlarmErrorMapper.failure(code, "x")
            val value = AlarmsJsErrors.toJs(context, scope, cause, hints) as Scriptable
            assertTrue(isAlarmError(value))
            assertEquals(code, ScriptableObject.getProperty(value, "code"))
            assertEquals(hint, ScriptableObject.getProperty(value, "hint"))
            assertSame(cause, Context.jsToJava(ScriptableObject.getProperty(value, "javaException"), Throwable::class.java))
            assertFalse((value as ScriptableObject).ids.contains("javaException"))
        }
        // A discovery failure of the binder becomes PLUGIN_UNAVAILABLE before it reaches the script.
        val discovery = AlarmErrorMapper.fromThrowable(IllegalStateException("no plugin"), AlarmErrorMapper.Phase.DISCOVERY)
        assertEquals(AlarmErrorCodes.PLUGIN_UNAVAILABLE, discovery.code)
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

    @Test
    fun guardAndHostFailuresMapToCodesWhileScriptValuesPassThrough() {
        val guard = AlarmsJsErrors.toJs(context, scope, WrappedIllegalArgumentException("alarms.add expects one argument"), hints) as Scriptable
        assertTrue(isAlarmError(guard))
        assertEquals(AlarmErrorCodes.INVALID_OPTIONS, ScriptableObject.getProperty(guard, "code"))
        assertTrue(ScriptableObject.getProperty(guard, "message").toString().contains("expects one argument"))
        assertNull(ScriptableObject.getProperty(guard, "hint"))

        val options = AlarmsJsErrors.toJs(context, scope, AlarmErrorMapper.failure(AlarmErrorCodes.INVALID_OPTIONS, "unknown option lable"), hints) as Scriptable
        assertEquals("unknown option lable", ScriptableObject.getProperty(options, "message"))

        val internal = AlarmsJsErrors.toJs(context, scope, IllegalStateException("broken"), hints) as Scriptable
        assertTrue(isAlarmError(internal))
        assertTrue(ScriptableObject.getProperty(internal, "code").toString().isNotEmpty())

        val thrown = NativeObject()
        assertSame(thrown, AlarmsJsErrors.toJs(context, scope, JavaScriptException(thrown, "script.js", 1), hints))

        val ecma = try {
            evaluate("noSuchVariable.x")
            throw AssertionError("ReferenceError expected")
        } catch (e: EcmaError) {
            e
        }
        val wrapped = AlarmsJsErrors.toJs(context, scope, ecma, hints) as Scriptable
        assertFalse("script errors keep their own class", isAlarmError(wrapped))
        assertEquals("ReferenceError", ScriptableObject.getProperty(wrapped, "name"))
    }

    @Test
    fun valueTreeOfScriptArguments() {
        val value = context.evaluateString(
            scope,
            "({ s: 'x', n: 2, b: true, nil: null, u: undefined, list: [1, undefined, 'y'], date: new Date(5), re: /^wake/i, f: function () {}, nested: { a: { b: 1 } } })",
            "tree.js", 1, null,
        )
        val tree = AlarmCalls.tree(value) as Map<*, *>
        assertEquals(listOf("s", "n", "b", "nil", "list", "date", "re", "f", "nested"), tree.keys.toList())
        assertEquals("x", tree["s"])
        assertEquals(2.0, tree["n"])
        assertEquals(true, tree["b"])
        assertNull(tree["nil"])
        assertEquals(listOf(1.0, null, "y"), tree["list"])
        assertEquals(5.0, tree["date"])
        val regex = tree["re"] as AlarmScriptRegex
        assertTrue(regex.pattern.matcher("Wake up").find())
        assertFalse(regex.pattern.matcher("awake").find())
        assertTrue(tree["f"] is AlarmScriptOpaque)
        assertEquals(mapOf("a" to mapOf("b" to 1.0)), tree["nested"])
        assertNull(AlarmCalls.tree(org.mozilla.javascript.Undefined.instance))
        assertEquals("weekly", AlarmCalls.tree(context.evaluateString(scope, "'week' + 'ly'", "tree.js", 1, null)))

        val deep = context.evaluateString(scope, "var o = {}; var p = o; for (var i = 0; i < 40; i++) { p.x = {}; p = p.x; } o", "tree.js", 1, null)
        try {
            AlarmCalls.tree(deep)
            fail("INVALID_OPTIONS expected")
        } catch (e: AlarmPluginException) {
            assertEquals(AlarmErrorCodes.INVALID_OPTIONS, e.code)
        }
    }

    private fun isAlarmError(value: Scriptable): Boolean {
        ScriptableObject.putProperty(scope, "__probe", value)
        ScriptableObject.putProperty(scope, "AlarmError", AlarmsJsErrors.constructor(context, scope))
        return evaluate("__probe instanceof AlarmError && __probe instanceof Error") == "true"
    }

    private fun evaluate(source: String): String = Context.toString(context.evaluateString(scope, source, "test.js", 1, null))
}
