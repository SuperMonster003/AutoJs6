package org.autojs.autojs.runtime.api.modules.pdf

import org.autojs.autojs.core.plugin.pdf.PdfError
import org.autojs.autojs.core.plugin.pdf.PdfPluginException
import org.autojs.autojs.rhino.TopLevelScope
import org.autojs.autojs.runtime.exception.WrappedIllegalArgumentException
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.EcmaError
import org.mozilla.javascript.JavaScriptException
import org.mozilla.javascript.NativeObject
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import java.io.FileNotFoundException
import java.util.concurrent.CancellationException

/**
 * Bare Rhino: the `PdfError` constructor (`{ code, message, cause }`, D38) and the Kotlin-to-JavaScript error mapping
 * without a ScriptRuntime (3-Paper PDF roadmap P1.3, E1 "error mapping").
 * zh-CN: 裸 Rhino: `PdfError` 构造函数 (`{ code, message, cause }`, D38) 以及不依赖 ScriptRuntime 的 Kotlin 到 JavaScript 错误映射 (3-Paper PDF 路线图 P1.3,
 * E1 "错误映射").
 */
class PdfJsErrorsTest {

    private lateinit var context: Context
    private lateinit var scope: TopLevelScope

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
    fun constructorIsCreatedOncePerScopeAndBehavesLikeAnErrorSubclass() {
        val constructor = PdfJsErrors.constructor(context, scope)
        assertSame(constructor, PdfJsErrors.constructor(context, scope))
        ScriptableObject.putProperty(scope, PdfJsErrors.NAME, constructor)
        val result = evaluate(
            """
            var e = new PdfError('boom', 'FILE_NOT_FOUND');
            var plain = PdfError('x');
            var caused = new PdfError('y', 'IO_ERROR', 'IOException: disk full');
            JSON.stringify({
                isError: e instanceof Error,
                isPdfError: e instanceof PdfError,
                plainIsPdfError: plain instanceof PdfError,
                name: e.name,
                message: e.message,
                code: e.code,
                text: String(e),
                keys: Object.keys(e),
                stack: typeof e.stack,
                defaults: [plain.code, plain.message],
                ownName: Object.prototype.hasOwnProperty.call(e, 'name'),
                hasCause: 'cause' in e,
                cause: caused.cause,
                causeKeys: Object.keys(caused),
            })
            """.trimIndent(),
        )
        assertEquals(
            """{"isError":true,"isPdfError":true,"plainIsPdfError":true,"name":"PdfError","message":"boom","code":"FILE_NOT_FOUND",""" +
                """"text":"PdfError [FILE_NOT_FOUND]: boom","keys":["code"],"stack":"string","defaults":["INTERNAL","x"],"ownName":false,""" +
                """"hasCause":false,"cause":"IOException: disk full","causeKeys":["code"]}""",
            result,
        )
    }

    @Test
    fun pluginFailuresBecomePdfErrorInstancesWithHiddenJavaExceptionAndTheirCause() {
        val plain = PdfPluginException(PdfError(PdfErrorCodes.PASSWORD_REQUIRED, "the document needs a password"))
        val value = PdfJsErrors.toJs(context, scope, plain) as Scriptable
        assertTrue(isPdfError(value))
        assertEquals(PdfErrorCodes.PASSWORD_REQUIRED, ScriptableObject.getProperty(value, "code"))
        assertEquals("the document needs a password", ScriptableObject.getProperty(value, "message"))
        assertSame(plain, Context.jsToJava(ScriptableObject.getProperty(value, "javaException"), Throwable::class.java))
        assertFalse("javaException stays hidden from enumeration", (value as ScriptableObject).ids.contains("javaException"))
        // A plugin failure without a Java cause has no `cause`. zh-CN: 没有 Java 原因的插件失败不带 `cause`.
        assertFalse(ScriptableObject.hasProperty(value, "cause"))

        val caused = PdfPluginException(PdfError(PdfErrorCodes.IO_ERROR, "cannot write"), FileNotFoundException("/x/out.pdf (Permission denied)"))
        val withCause = PdfJsErrors.toJs(context, scope, caused) as Scriptable
        assertEquals("FileNotFoundException: /x/out.pdf (Permission denied)", ScriptableObject.getProperty(withCause, "cause"))
        assertEquals("FileNotFoundException: /x/out.pdf (Permission denied)", PdfJsErrors.causeOf(caused))
        assertNull(PdfJsErrors.causeOf(null))
    }

    @Test
    fun hostAndGuardFailuresMapToCodesWhileScriptValuesPassThrough() {
        val guard = PdfJsErrors.toJs(context, scope, WrappedIllegalArgumentException("pdf.info expects 1 to 2 arguments")) as Scriptable
        assertTrue(isPdfError(guard))
        assertEquals(PdfErrorCodes.INVALID_ARGUMENT, ScriptableObject.getProperty(guard, "code"))
        assertTrue(ScriptableObject.getProperty(guard, "message").toString().contains("expects 1 to 2 arguments"))

        val internal = PdfJsErrors.toJs(context, scope, IllegalStateException("broken")) as Scriptable
        assertEquals(PdfErrorCodes.INTERNAL, ScriptableObject.getProperty(internal, "code"))
        assertEquals("IllegalStateException: broken", ScriptableObject.getProperty(internal, "cause"))
        val argument = PdfJsErrors.toJs(context, scope, IllegalArgumentException("bad")) as Scriptable
        assertEquals(PdfErrorCodes.INVALID_ARGUMENT, ScriptableObject.getProperty(argument, "code"))
        val missing = PdfJsErrors.toJs(context, scope, FileNotFoundException("/sdcard/a.pdf")) as Scriptable
        assertEquals(PdfErrorCodes.FILE_NOT_FOUND, ScriptableObject.getProperty(missing, "code"))
        val cancelled = PdfJsErrors.toJs(context, scope, CancellationException("stopped")) as Scriptable
        assertEquals(PdfErrorCodes.CANCELLED, ScriptableObject.getProperty(cancelled, "code"))

        val thrown = NativeObject()
        assertSame(thrown, PdfJsErrors.toJs(context, scope, JavaScriptException(thrown, "script.js", 1)))

        val ecma = try {
            evaluate("noSuchVariable.x")
            throw AssertionError("ReferenceError expected")
        } catch (e: EcmaError) {
            e
        }
        val wrapped = PdfJsErrors.toJs(context, scope, ecma) as Scriptable
        assertFalse("script errors keep their own class", isPdfError(wrapped))
        assertEquals("ReferenceError", ScriptableObject.getProperty(wrapped, "name"))
    }

    @Test
    fun jsExceptionCarriesThePdfErrorAndKeepsScriptExceptions() {
        val failure = PdfJsErrors.failure(PdfErrorCodes.SESSION_CLOSED, "the document is closed")
        assertEquals(PdfErrorCodes.SESSION_CLOSED, failure.code)
        val exception = PdfJsErrors.jsException(context, scope, failure)
        val value = exception.value as Scriptable
        assertTrue(isPdfError(value))
        assertEquals("the document is closed", ScriptableObject.getProperty(value, "message"))
        assertNotNull(exception.message)

        val own = JavaScriptException("text", "script.js", 3)
        assertSame(own, PdfJsErrors.jsException(context, scope, own))

        val unknown = PdfJsErrors.failure("NOPE", "odd")
        assertEquals(PdfErrorCodes.INTERNAL, unknown.code)
        assertTrue(unknown.error.message.contains("unknown error code NOPE"))
    }

    private fun isPdfError(value: Scriptable): Boolean =
        PdfJsErrors.constructor(context, scope).hasInstance(value)

    private fun evaluate(source: String): Any? = context.evaluateString(scope, source, "test.js", 1, null)
}
