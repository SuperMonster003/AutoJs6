package org.autojs.autojs.core.plugin.pdf

import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Version negotiation and the answer envelope of the PDF host client (3-Paper PDF roadmap P1.2, protocol "Versioning").
 * zh-CN: PDF 宿主客户端的版本协商与应答外层 (3-Paper PDF 路线图 P1.2, 协议 "Versioning" 一节).
 */
class PdfPeerTest {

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

    @Test
    fun theNegotiatedVersionIsBoundedByTheHostAndNeverBelowTheBase() {
        assertEquals(2, PdfContract.MAX_CONTRACT_VERSION)
        // 3-Paper PDF 1.0.0 declares only pdfContractVersion 1. zh-CN: 3-Paper PDF 1.0.0 只声明 pdfContractVersion 1.
        assertEquals(1, PdfPeer.negotiate(1, null))
        assertEquals(1, PdfPeer.negotiate(1, 1))
        // 3-Paper PDF 1.1.0 declares pdfContractVersion 1 and pdfMaxContractVersion 2 (D58). zh-CN: 1.1.0 声明 1 加最大 2.
        assertEquals(2, PdfPeer.negotiate(1, 2))
        // A newer plugin speaks the host's newest version. zh-CN: 更新的插件使用宿主的最新版本.
        assertEquals(PdfContract.MAX_CONTRACT_VERSION, PdfPeer.negotiate(1, 5))
        // A max below the base is ignored. zh-CN: 低于 base 的 max 被忽略.
        assertEquals(1, PdfPeer.negotiate(1, 0))
        assertEquals(2, PdfPeer.negotiate(2, null))
    }

    @Test
    fun theBaselinePeerHasNoOptionalFeatures() {
        assertEquals(PdfContract.MIN_CONTRACT_VERSION, PdfPeer.BASELINE.contractVersion)
        assertFalse(PdfPeer.BASELINE.supportsSharedMemory)
        assertTrue(PdfPeer(1, setOf(PdfContract.FEATURE_VIEWER, PdfContract.FEATURE_RENDER_SHARED_MEMORY)).supportsSharedMemory)
        assertFalse(PdfPeer(1, setOf(PdfContract.FEATURE_VIEWER)).supportsSharedMemory)
    }

    @Test
    fun aMissingAnswerIsInternal() {
        val error = expectCode(PdfErrorCodes.INTERNAL) { PdfBundles.checkAnswer(false, 1, null, null, "getText") }
        assertEquals("getText returned no answer", error.error.message)
    }

    @Test
    fun aCarriedErrorIsThrownAsItIs() {
        val error = expectCode(PdfErrorCodes.WRONG_PASSWORD) { PdfBundles.checkAnswer(true, 1, PdfErrorCodes.WRONG_PASSWORD, "try again", "open") }
        assertEquals("try again", error.error.message)
        // The carried error wins over a version the host does not speak. zh-CN: 携带的错误优先于宿主不支持的版本.
        expectCode(PdfErrorCodes.PAGE_OUT_OF_RANGE) { PdfBundles.checkAnswer(true, 0, PdfErrorCodes.PAGE_OUT_OF_RANGE, null, "render") }
    }

    @Test
    fun anUnspokenContractVersionIsPluginIncompatible() {
        expectCode(PdfErrorCodes.PLUGIN_INCOMPATIBLE) { PdfBundles.checkAnswer(true, 0, null, null, "search") }
        val error = expectCode(PdfErrorCodes.PLUGIN_INCOMPATIBLE) { PdfBundles.checkAnswer(true, 3, null, null, "search") }
        assertEquals("search answered with contract version 3", error.error.message)
    }

    @Test
    fun aWellFormedAnswerPasses() {
        PdfBundles.checkAnswer(true, 1, null, null, "getInfo")
        PdfBundles.checkAnswer(true, 1, null, "a message without a code is ignored", "getInfo")
        PdfBundles.checkAnswer(true, 2, null, null, "getFormFields")
    }
}
