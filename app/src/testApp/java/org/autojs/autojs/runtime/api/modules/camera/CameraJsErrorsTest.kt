package org.autojs.autojs.runtime.api.modules.camera

import org.autojs.autojs.core.plugin.camera.CameraError
import org.autojs.autojs.core.plugin.camera.CameraErrorMapper
import org.autojs.autojs.core.plugin.camera.CameraPluginException
import org.autojs.autojs.rhino.TopLevelScope
import org.autojs.autojs.runtime.exception.WrappedIllegalArgumentException
import org.autojs.autojs6.R
import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraErrorCodes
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
 * Bare Rhino: the `CameraError` class, the fixed code and localized text of each failure (the degradation codes of
 * roadmap P1.4: plugin not installed / disabled, host too low, no permission, busy with its holder, no background
 * capability as `CAMERA_DISABLED`), and the value tree of `CameraScriptCalls.tree` (3-Prism Camera roadmap P1.4,
 * appendix A.4).
 *
 * zh-CN: 裸 Rhino: `CameraError` 类, 每种失败的固定错误码与本地化文案 (路线图 P1.4 的降级错误码: 插件未安装 / 已停用, 宿主过低, 无权限, 带持有者的占用,
 * 无后台能力即 `CAMERA_DISABLED`), 以及 `CameraScriptCalls.tree` 的值树 (3-Prism Camera 路线图 P1.4, 附录 A.4).
 */
class CameraJsErrorsTest {

    private lateinit var context: Context
    private lateinit var scope: TopLevelScope

    /** Texts named after the code, so the tests see which text a failure picked. zh-CN: 以错误码命名的文案, 以便测试看到失败选用了哪条文案. */
    private val texts = object : CameraJsErrors.Texts {
        override fun of(code: String, holder: String?): String = if (holder == null) "text:$code" else "text:$code:$holder"
    }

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
    fun constructorBehavesLikeAnErrorSubclass() {
        val constructor = CameraJsErrors.constructor(context, scope)
        assertSame(constructor, CameraJsErrors.constructor(context, scope))
        ScriptableObject.putProperty(scope, "CameraError", constructor)
        val result = evaluate(
            """
            var e = new CameraError('busy', 'CAMERA_BUSY', { holder: 'a.js', limit: 1 });
            var plain = CameraError('x');
            JSON.stringify({
                isError: e instanceof Error,
                isCameraError: e instanceof CameraError,
                plainIsCameraError: plain instanceof CameraError,
                name: e.name,
                message: e.message,
                code: e.code,
                details: e.details,
                text: String(e),
                keys: Object.keys(e),
                stack: typeof e.stack,
                defaults: [plain.code, plain.message, plain.details.holder],
            })
            """.trimIndent(),
        )
        assertEquals(
            """{"isError":true,"isCameraError":true,"plainIsCameraError":true,"name":"CameraError","message":"busy","code":"CAMERA_BUSY",""" +
                """"details":{"holder":"a.js","cameraId":null,"limit":1,"reason":null},"text":"CameraError [CAMERA_BUSY]: busy",""" +
                """"keys":["code","details"],"stack":"string","defaults":["INTERNAL","x",null]}""",
            result,
        )
    }

    @Test
    fun degradationFailuresKeepTheirCodeAndPickTheirText() {
        for (code in listOf(
            CameraErrorCodes.PLUGIN_NOT_INSTALLED,
            CameraErrorCodes.PLUGIN_DISABLED,
            CameraErrorCodes.HOST_VERSION_TOO_LOW,
            CameraErrorCodes.PERMISSION_DENIED,
            CameraErrorCodes.CAMERA_DISABLED,
            CameraErrorCodes.UI_REQUIRES_FOREGROUND,
        )) {
            val cause = CameraErrorMapper.failure(code, CameraErrorMapper.defaultMessage(code))
            val value = CameraJsErrors.toJs(context, scope, cause, texts) as Scriptable
            assertTrue(isCameraError(value))
            assertEquals(code, ScriptableObject.getProperty(value, "code"))
            // The English default adds nothing to the localized text. zh-CN: 英文默认文本不再附在本地化文案之后.
            assertEquals("text:$code", ScriptableObject.getProperty(value, "message"))
            assertSame(cause, Context.jsToJava(ScriptableObject.getProperty(value, "javaException"), Throwable::class.java))
            assertFalse((value as ScriptableObject).ids.contains("javaException"))
        }
    }

    @Test
    fun busyNamesItsHolderAndDetailsFollowTheText() {
        val busy = CameraPluginException(CameraError(CameraErrorCodes.CAMERA_BUSY, "held", holder = "/sdcard/Scripts/a.js", cameraId = "0"))
        val value = CameraJsErrors.toJs(context, scope, busy, texts) as Scriptable
        assertEquals("text:CAMERA_BUSY:/sdcard/Scripts/a.js (held)", ScriptableObject.getProperty(value, "message"))
        val details = ScriptableObject.getProperty(value, "details") as Scriptable
        assertEquals("/sdcard/Scripts/a.js", ScriptableObject.getProperty(details, "holder"))
        assertEquals("0", ScriptableObject.getProperty(details, "cameraId"))
        assertEquals("held", ScriptableObject.getProperty(details, "reason"))
        assertNull(ScriptableObject.getProperty(details, "limit"))

        val limited = CameraErrorMapper.failure(CameraErrorCodes.INVALID_ARGUMENT, "fps 61 is outside 1 - 60", limit = 60)
        val limitedValue = CameraJsErrors.toJs(context, scope, limited, texts) as Scriptable
        assertEquals("text:INVALID_ARGUMENT (fps 61 is outside 1 - 60)", ScriptableObject.getProperty(limitedValue, "message"))
        assertEquals(60.0, ScriptableObject.getProperty(ScriptableObject.getProperty(limitedValue, "details") as Scriptable, "limit"))
    }

    @Test
    fun everyCodeHasAString() {
        val named = mapOf(
            CameraErrorCodes.PLUGIN_NOT_INSTALLED to R.string.error_camera_plugin_not_installed,
            CameraErrorCodes.PLUGIN_DISABLED to R.string.error_camera_plugin_disabled,
            CameraErrorCodes.HOST_VERSION_TOO_LOW to R.string.error_camera_host_version_too_low,
            CameraErrorCodes.PERMISSION_DENIED to R.string.error_camera_permission_denied,
            CameraErrorCodes.CAMERA_BUSY to R.string.error_camera_busy_no_holder,
            CameraErrorCodes.CAMERA_UNAVAILABLE to R.string.error_camera_unavailable,
            CameraErrorCodes.CAMERA_DISABLED to R.string.error_camera_disabled,
            CameraErrorCodes.UI_REQUIRES_FOREGROUND to R.string.error_camera_ui_requires_foreground,
            CameraErrorCodes.UNSUPPORTED to R.string.error_camera_unsupported,
            CameraErrorCodes.INVALID_ARGUMENT to R.string.error_camera_invalid_argument,
            CameraErrorCodes.SESSION_CLOSED to R.string.error_camera_session_closed,
            CameraErrorCodes.TIMEOUT to R.string.error_camera_timeout,
            CameraErrorCodes.LIMIT_EXCEEDED to R.string.error_camera_limit_exceeded,
        )
        for (code in CameraErrorCodes.ALL) {
            assertEquals(code, named[code] ?: R.string.error_camera_internal, CameraJsErrors.messageResource(code))
        }
        assertEquals(R.string.error_camera_internal, CameraJsErrors.messageResource("SOMETHING_NEW"))
    }

    @Test
    fun theViewfinderAsHolderIsNamedByTheTexts() {
        val busy = CameraPluginException(CameraError(CameraErrorCodes.CAMERA_BUSY, "", holder = CameraContract.HOLDER_PLUGIN_UI))
        val value = CameraJsErrors.toJs(context, scope, busy, texts) as Scriptable
        assertEquals("text:CAMERA_BUSY:${CameraContract.HOLDER_PLUGIN_UI}", ScriptableObject.getProperty(value, "message"))
    }

    @Test
    fun guardAndHostFailuresMapToCodesWhileScriptValuesPassThrough() {
        val guard = CameraJsErrors.toJs(context, scope, WrappedIllegalArgumentException("camera.open expects at most one argument"), texts) as Scriptable
        assertTrue(isCameraError(guard))
        assertEquals(CameraErrorCodes.INVALID_ARGUMENT, ScriptableObject.getProperty(guard, "code"))
        assertTrue(ScriptableObject.getProperty(guard, "message").toString().contains("expects at most one argument"))

        val internal = CameraJsErrors.toJs(context, scope, IllegalStateException("broken"), texts) as Scriptable
        assertTrue(isCameraError(internal))
        assertTrue(ScriptableObject.getProperty(internal, "code").toString().isNotEmpty())

        val thrown = NativeObject()
        assertSame(thrown, CameraJsErrors.toJs(context, scope, JavaScriptException(thrown, "script.js", 1), texts))

        val ecma = try {
            evaluate("noSuchVariable.x")
            throw AssertionError("ReferenceError expected")
        } catch (e: EcmaError) {
            e
        }
        val wrapped = CameraJsErrors.toJs(context, scope, ecma, texts) as Scriptable
        assertFalse("script errors keep their own class", isCameraError(wrapped))
        assertEquals("ReferenceError", ScriptableObject.getProperty(wrapped, "name"))
    }

    @Test
    fun valueTreeOfScriptArguments() {
        val value = context.evaluateString(
            scope,
            "({ s: 'x', n: 2, b: true, nil: null, u: undefined, list: [1, undefined, 'y'], f: function () {}, nested: { a: { b: 1 } } })",
            "tree.js", 1, null,
        )
        val tree = CameraScriptCalls.tree(value) as Map<*, *>
        assertEquals(listOf("s", "n", "b", "nil", "list", "f", "nested"), tree.keys.toList())
        assertEquals("x", tree["s"])
        assertEquals(2.0, tree["n"])
        assertEquals(true, tree["b"])
        assertNull(tree["nil"])
        assertEquals(listOf(1.0, null, "y"), tree["list"])
        assertTrue(tree["f"] is CameraScriptOpaque)
        assertEquals(mapOf("a" to mapOf("b" to 1.0)), tree["nested"])
        assertNull(CameraScriptCalls.tree(org.mozilla.javascript.Undefined.instance))
        assertEquals("1280x720", CameraScriptCalls.tree(context.evaluateString(scope, "'1280' + 'x720'", "tree.js", 1, null)))
        // Rhino hands a Java method "undefined" for an undefined argument. zh-CN: Rhino 把 undefined 参数以 "undefined" 交给 Java 方法.
        assertNull(CameraScriptCalls.optionArg("undefined"))
        assertNull(CameraScriptCalls.functionArg("undefined"))
        assertNull(CameraScriptCalls.functionArg(NativeObject()))

        val deep = context.evaluateString(scope, "var o = {}; var p = o; for (var i = 0; i < 40; i++) { p.x = {}; p = p.x; } o", "tree.js", 1, null)
        try {
            CameraScriptCalls.tree(deep)
            fail("INVALID_ARGUMENT expected")
        } catch (e: CameraPluginException) {
            assertEquals(CameraErrorCodes.INVALID_ARGUMENT, e.code)
        }
    }

    private fun isCameraError(value: Scriptable): Boolean {
        ScriptableObject.putProperty(scope, "__probe", value)
        ScriptableObject.putProperty(scope, "CameraError", CameraJsErrors.constructor(context, scope))
        return evaluate("__probe instanceof CameraError && __probe instanceof Error") == "true"
    }

    private fun evaluate(source: String): String = Context.toString(context.evaluateString(scope, source, "test.js", 1, null))
}
