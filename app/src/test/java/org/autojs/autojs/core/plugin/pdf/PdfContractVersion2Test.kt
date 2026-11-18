package org.autojs.autojs.core.plugin.pdf

import android.os.IBinder
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.autojs.core.plugin.ServiceBindingLease
import org.autojs.plugin.pdf.api.IPdfDocument
import org.autojs.plugin.pdf.api.IPdfPlugin
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.autojs.plugin.pdf.api.PdfOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Contract version 2 on the host side (3-Paper PDF roadmap P6.1, D58, D59): a version-1 plugin (3-Paper PDF 1.0.0) is
 * never sent a version-2 request; the call ends with `UNSUPPORTED` whose message starts with the upgrade hint, and the
 * fake Binder objects record no call. The version-1 PDF tests of this package stay as they are. Bundles cannot be built
 * on the JVM (the mockable android.jar), so the fakes only prove what does not reach them.
 * zh-CN: 宿主侧的契约版本 2 (3-Paper PDF 路线图 P6.1, D58, D59): 版本 1 的插件 (3-Paper PDF 1.0.0) 永远收不到版本 2 的请求; 调用以 `UNSUPPORTED` 结束,
 * 消息以升级提示开头, 假 Binder 对象没有记录到任何调用. 本包版本 1 的 PDF 测试保持不变. JVM 上无法构造 Bundle (mockable android.jar), 所以假对象只证明
 * 哪些调用没有到达它们.
 */
class PdfContractVersion2Test {

    private val v1 = PdfPeer(PdfPeer.negotiate(1, null), setOf(PdfContract.FEATURE_VIEWER))
    private val v2 = PdfPeer(PdfPeer.negotiate(1, 2), setOf(PdfContract.FEATURE_VIEWER))

    private val hints = mutableListOf<Int>()
    private val hint: (Int) -> String = { version ->
        hints += version
        "需要 3-Paper PDF ${PdfPeer.pluginVersionFor(version)} 或更高版本. 请在插件中心更新后重试."
    }

    /** Every method called on the fakes, `asBinder` and the binder's own methods left out. zh-CN: 在假对象上调用过的方法, 不含 `asBinder` 与 binder 自身的方法. */
    private val calls = CopyOnWriteArrayList<String>()

    /** Answers the methods of [Object] for a proxy, or null for any other method. zh-CN: 为代理应答 [Object] 的方法, 其他方法返回 null. */
    private fun objectMethod(proxy: Any, method: Method, args: Array<out Any?>?): Any? = when (method.name) {
        "hashCode" -> System.identityHashCode(proxy)
        "equals" -> proxy === args?.firstOrNull()
        "toString" -> "fake ${method.declaringClass.simpleName}"
        else -> null
    }

    private val binder: IBinder = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(IBinder::class.java)) { proxy, method, args ->
        when {
            method.declaringClass == Any::class.java -> objectMethod(proxy, method, args)
            method.returnType == java.lang.Boolean.TYPE -> true
            else -> null
        }
    } as IBinder

    private inline fun <reified T> fake(): T = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(T::class.java)) { proxy, method, args ->
        if (method.declaringClass == Any::class.java) return@newProxyInstance objectMethod(proxy, method, args)
        if (method.name == "asBinder") return@newProxyInstance binder
        calls += "${T::class.java.simpleName}.${method.name}"
        when (method.returnType) {
            java.lang.Boolean.TYPE -> false
            Integer.TYPE -> 1
            else -> null
        }
    } as T

    private fun client(peer: PdfPeer): PdfDocumentClient {
        val leased = AidlPluginHost.LeasedCall(PdfOpened(fake<IPdfPlugin>(), fake<IPdfDocument>()), ServiceBindingLease { calls += "unbind" })
        return PdfDocumentClient(leased, peer, hint)
    }

    private fun expectCode(code: String, block: () -> Unit): PdfPluginException {
        try {
            block()
        } catch (e: PdfPluginException) {
            assertEquals(e.message, code, e.code)
            return e
        }
        fail("expected $code")
        throw AssertionError()
    }

    private val listener = object : PdfOperationListener {
        override fun onComplete(result: android.os.Bundle) = fail("completed")
        override fun onError(error: PdfError) = fail("failed: $error")
    }

    @Test
    fun negotiationGivesOneToAVersionOnePluginAndTwoToAPluginThatAlsoDeclaresTwo() {
        assertEquals(1, v1.contractVersion)
        assertEquals(2, v2.contractVersion)
        assertEquals("1.0.0", PdfPeer.pluginVersionFor(1))
        assertEquals("1.1.0", PdfPeer.pluginVersionFor(2))
        assertNull(PdfPeer.pluginVersionFor(3))
    }

    @Test
    fun aVersionOnePeerSupportsExactlyTheVersionOneOperations() {
        PdfOps.V1.forEach { op ->
            assertTrue(op, v1.supports(op))
            assertNull(op, v1.refusal(op, hint))
        }
        PdfOps.V2.forEach { op ->
            assertFalse(op, v1.supports(op))
            assertTrue(op, v2.supports(op))
            assertNull(op, v2.refusal(op, hint))
        }
        PdfOps.ALL.forEach { op -> assertTrue(op, v2.supports(op)) }
        // The hint is only built for a refusal. zh-CN: 只有拒绝时才生成提示.
        assertEquals(emptyList<Int>(), hints)
    }

    @Test
    fun aVersionTwoOperationOfAVersionOnePeerIsUnsupportedWithTheUpgradeHintFirst() {
        PdfOps.V2.forEach { op ->
            val error = checkNotNull(v1.refusal(op, hint))
            assertEquals(op, PdfErrorCodes.UNSUPPORTED, error.code)
            assertTrue(error.message, error.message.startsWith("需要 3-Paper PDF 1.1.0 或更高版本."))
            assertTrue(error.message, error.message.endsWith("($op needs PDF contract version 2, the PDF plugin speaks version 1)"))
        }
        assertEquals(List(PdfOps.V2.size) { 2 }, hints)
        // Without the host's resources the English hint leads. zh-CN: 没有宿主资源时以英文提示开头.
        val english = checkNotNull(v1.refusal(PdfOps.COMPRESS, PdfPeer::defaultUpgradeHint))
        assertEquals("Requires 3-Paper PDF 1.1.0 or later (compress needs PDF contract version 2, the PDF plugin speaks version 1)", english.message)
        // A name no version knows is a wrong argument, not an upgrade. zh-CN: 任何版本都不认识的名称是参数错误, 不是需要升级.
        assertEquals(PdfErrorCodes.INVALID_ARGUMENT, v2.refusal("watermark", hint)?.code)
        assertEquals(List(PdfOps.V2.size) { 2 }, hints)
    }

    @Test
    fun formFieldsOfAVersionOneDocumentNeverReachTheFakeBinder() {
        val document = client(v1)
        assertFalse(document.supports(PdfOps.FORM_FIELDS))
        val error = expectCode(PdfErrorCodes.UNSUPPORTED) { document.formFields { fail("the request must not be built") } }
        assertTrue(error.error.message, error.error.message.startsWith("需要 3-Paper PDF 1.1.0 或更高版本."))
        assertEquals(emptyList<String>(), calls)
        // The refusal leaves the document usable and open. zh-CN: 拒绝后文档仍然打开可用.
        assertFalse(document.isClosed)
        document.close()
        assertEquals(listOf("IPdfDocument.close"), calls)
    }

    @Test
    fun aVersionTwoRunOperationOfAVersionOnePeerNeverStartsTheBinding() {
        var starts = 0
        PdfOps.RUN_OPS_V2.forEach { op ->
            val error = expectCode(PdfErrorCodes.UNSUPPORTED) {
                runBlocking {
                    PdfRuns.launch(v1, op, hint, listener, { fail("the request must not be built") }) { _, _ ->
                        starts += 1
                        fail("the plugin must not be bound")
                        throw AssertionError()
                    }
                }
            }
            assertTrue(error.error.message, error.error.message.startsWith("需要 3-Paper PDF 1.1.0 或更高版本."))
        }
        assertEquals(0, starts)
        assertEquals(emptyList<String>(), calls)
        // Not a run operation at all, for either version. zh-CN: 根本不是 run 操作, 两个版本都一样.
        listOf(v1, v2).forEach { peer ->
            listOf(PdfOps.FORM_FIELDS, PdfOps.SPLIT, "watermark").forEach { op ->
                expectCode(PdfErrorCodes.INVALID_ARGUMENT) {
                    runBlocking { PdfRuns.launch(peer, op, hint, listener, {}) { _, _ -> fail("started $op"); throw AssertionError() } }
                }
            }
        }
        assertEquals(0, starts)
    }

    @Test
    fun payloadInputsFollowTheProtocolOrder() {
        PdfOps.PAYLOAD_OPS.filter { it != PdfOps.STAMP }.forEach { op ->
            val layout = PdfRuns.arrange(op, "source", "payload", 10L)
            assertEquals(op, listOf("source", "payload"), layout.inputs)
            assertNull(layout.imageCount)
            assertNull(layout.hasFont)
        }
        val stamp = PdfRuns.arrange(PdfOps.STAMP, "source", "payload", -1L, listOf("image 0", "image 1"), "font")
        assertEquals(listOf("source", "payload", "image 0", "image 1", "font"), stamp.inputs)
        assertEquals(2, stamp.imageCount)
        assertEquals(true, stamp.hasFont)
        assertEquals(PdfContract.PAYLOAD_INPUT_INDEX, stamp.inputs.indexOf("payload"))
        val bare = PdfRuns.arrange(PdfOps.STAMP, "source", "payload", PdfContract.MAX_PAYLOAD_BYTES)
        assertEquals(listOf("source", "payload"), bare.inputs)
        assertEquals(0, bare.imageCount)
        assertEquals(false, bare.hasFont)
        val most = PdfRuns.arrange(PdfOps.STAMP, "source", "payload", 1L, List(PdfContract.MAX_STAMP_IMAGES) { "image $it" })
        assertEquals(2 + PdfContract.MAX_STAMP_IMAGES, most.inputs.size)
    }

    @Test
    fun payloadInputsAreCheckedBeforeAnyCall() {
        // compress and the version-1 operations take no payload. zh-CN: compress 与版本 1 的操作没有 payload.
        listOf(PdfOps.COMPRESS, PdfOps.MERGE, PdfOps.FORM_FIELDS, "watermark").forEach { op ->
            expectCode(PdfErrorCodes.INVALID_ARGUMENT) { PdfRuns.arrange(op, "source", "payload", 1L) }
        }
        expectCode(PdfErrorCodes.INVALID_ARGUMENT) { PdfRuns.arrange(PdfOps.SET_INFO, "source", "payload", 1L, listOf("image")) }
        expectCode(PdfErrorCodes.INVALID_ARGUMENT) { PdfRuns.arrange(PdfOps.FILL_FORM, "source", "payload", 1L, font = "font") }
        expectCode(PdfErrorCodes.LIMIT_EXCEEDED) {
            PdfRuns.arrange(PdfOps.STAMP, "source", "payload", 1L, List(PdfContract.MAX_STAMP_IMAGES + 1) { "image $it" })
        }
        val tooLarge = expectCode(PdfErrorCodes.LIMIT_EXCEEDED) {
            PdfRuns.arrange(PdfOps.ADD_TEXT_LAYER, "source", "payload", PdfContract.MAX_PAYLOAD_BYTES + 1)
        }
        assertEquals("the addTextLayer payload takes at most 16777216 bytes of UTF-8 JSON, got 16777217", tooLarge.error.message)
    }
}
