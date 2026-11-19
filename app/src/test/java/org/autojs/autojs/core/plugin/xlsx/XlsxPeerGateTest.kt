package org.autojs.autojs.core.plugin.xlsx

import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.autojs.plugin.xlsx.api.XlsxIds
import org.autojs.plugin.xlsx.api.XlsxOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The gate of contract version 2 against fake plugin peers (3-Tally Sheet roadmap P11.1, D243): a plugin of contract version 1
 * (3-Tally Sheet 1.0.0), one that negotiated version 1, or one that lacks the feature or the ods format fails every new method
 * with `UNSUPPORTED` naming 3-Tally Sheet 1.1.0 before any plugin call; a 1.1.0 peer passes. Each method of
 * [XlsxScriptCapabilities.VERSION_2_METHODS] gets one passing and one refused peer.
 * zh-CN: 以伪造的插件对端检查契约版本 2 的门控 (3-Tally Sheet 路线图 P11.1, D243): 契约版本 1 的插件 (3-Tally Sheet 1.0.0), 协商结果为版本 1 的插件, 或缺少
 * 特性 / ods 格式的插件, 在任何插件调用之前就以 `UNSUPPORTED` 拒绝每个新方法, 并写明 3-Tally Sheet 1.1.0; 1.1.0 的对端通过. [XlsxScriptCapabilities.VERSION_2_METHODS]
 * 的每个方法各有一个通过和一个被拒绝的对端.
 */
class XlsxPeerGateTest {

    private val legacyFormats = setOf("xlsx", "xlsm", "xls", "csv", "tsv")

    /** A 3-Tally Sheet 1.0.0 peer. zh-CN: 3-Tally Sheet 1.0.0 的对端. */
    private val version1 = XlsxPeer(1, features = setOf(XlsxContract.FEATURE_STREAM_WRITE), formatsRead = legacyFormats, formatsWrite = legacyFormats)

    /** A 3-Tally Sheet 1.1.0 peer. zh-CN: 3-Tally Sheet 1.1.0 的对端. */
    private val version2 = XlsxPeer(
        2,
        features = XlsxContract.FEATURES.toSet(),
        formatsRead = legacyFormats + XlsxContract.FORMAT_ODS,
        formatsWrite = legacyFormats + XlsxContract.FORMAT_ODS,
    )

    @Test
    fun everyContract2MethodHasItsOperation() {
        assertEquals(XlsxScriptCapabilities.VERSION_2_METHODS.toSet(), XlsxNeeds.VERSION_2_OPS.keys)
        XlsxNeeds.VERSION_2_OPS.forEach { (method, entry) ->
            assertEquals(method, 2, XlsxOps.contractVersionOf(entry.first))
            assertNotNull(method, XlsxOps.featureOf(entry.first, entry.second))
        }
        assertEquals(XlsxContract.FEATURE_WRITER_CHARTS, XlsxOps.featureOf(XlsxNeeds.forMethod("Writer.addChart").op!!, onWriter = true))
        assertTrue(XlsxNeeds.forMethod("Writer.addChart").onWriter)
        assertFalse(XlsxNeeds.forMethod("Sheet.addChart").onWriter)
        try {
            XlsxNeeds.forMethod("xlsx.read")
            fail("xlsx.read is a contract 1 method")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test
    fun aVersion2PeerServesEveryNewMethod() {
        XlsxScriptCapabilities.VERSION_2_METHODS.forEach { method ->
            assertNull(method, XlsxPeerGate.refusal(version2, XlsxNeeds.forMethod(method)))
            XlsxPeerGate.check(version2, XlsxNeeds.forMethod(method))
        }
    }

    @Test
    fun aVersion1PeerFailsEveryNewMethodWithUnsupportedNamingTheNewPlugin() {
        XlsxScriptCapabilities.VERSION_2_METHODS.forEach { method ->
            val error = refused(version1, XlsxNeeds.forMethod(method))
            assertTrue(error.message, error.message!!.contains(method))
            assertTrue(error.message, error.message!!.contains("3-Tally Sheet ${XlsxIds.CONTRACT_2_PLUGIN_VERSION_NAME}"))
            assertTrue(error.message, error.message!!.contains("contract version 1"))
        }
    }

    @Test
    fun aPluginThatNegotiatedVersion1IsTreatedAsVersion1() {
        // A 1.1.0 plugin talking to a host that negotiated version 1 offers the features but not the operations.
        // zh-CN: 1.1.0 插件与协商为版本 1 的宿主通信时, 即使声明了特性也不提供这些操作.
        val negotiated = version2.copy(contractVersion = 1)
        XlsxScriptCapabilities.VERSION_2_METHODS.forEach { method ->
            assertTrue(method, refused(negotiated, XlsxNeeds.forMethod(method)).message!!.contains("contract version 1"))
        }
        assertFalse(XlsxPeerGate.reads(negotiated, XlsxContract.FORMAT_ODS))
        assertFalse(XlsxScriptCapabilities.supportsFormat(negotiated, "ods"))
        assertTrue(XlsxScriptCapabilities.supportsFormat(negotiated, "xlsx"))
    }

    @Test
    fun aMissingFeatureFailsOnlyTheMethodsOfThatFeature() {
        val noWriterCharts = version2.copy(features = version2.features - XlsxContract.FEATURE_WRITER_CHARTS)
        val error = refused(noWriterCharts, XlsxNeeds.forMethod("Writer.addChart"))
        assertTrue(error.message, error.message!!.contains("'${XlsxContract.FEATURE_WRITER_CHARTS}'"))
        assertNull(XlsxPeerGate.refusal(noWriterCharts, XlsxNeeds.forMethod("Sheet.addChart")))

        val noRender = version2.copy(features = version2.features - XlsxContract.FEATURE_RENDER_IMAGE)
        refused(noRender, XlsxNeeds.forMethod("xlsx.renderImage"))
        refused(noRender, XlsxNeeds.forMethod("Sheet.renderImage"))
        assertNull(XlsxPeerGate.refusal(noRender, XlsxNeeds.forMethod("xlsx.fill")))

        val noFill = version2.copy(features = version2.features - XlsxContract.FEATURE_FILL)
        refused(noFill, XlsxNeeds.forMethod("xlsx.fill"))

        val noCharts = version2.copy(features = version2.features - XlsxContract.FEATURE_CHARTS)
        listOf("Sheet.addChart", "Sheet.charts", "Sheet.removeChart", "Sheet.updateChart").forEach { refused(noCharts, XlsxNeeds.forMethod(it)) }
        assertNull(XlsxPeerGate.refusal(noCharts, XlsxNeeds.forMethod("Writer.addChart")))
    }

    @Test
    fun odsNeedsContract2AndTheDeclaredFormat() {
        val readOds = XlsxNeeds.formats("xlsx.read", reads = listOf("ods"))
        val writeOds = XlsxNeeds.formats("xlsx.convert", reads = listOf("xlsx"), writes = listOf("ods"))
        assertNull(XlsxPeerGate.refusal(version2, readOds))
        assertNull(XlsxPeerGate.refusal(version2, writeOds))

        assertTrue(refused(version1, readOds).message!!.contains("xlsx.read with an ods file"))
        assertTrue(refused(version1, writeOds).message!!.contains("3-Tally Sheet ${XlsxIds.CONTRACT_2_PLUGIN_VERSION_NAME}"))
        assertTrue(refused(version2.copy(formatsRead = legacyFormats), readOds).message!!.contains("does not read ods"))
        assertTrue(refused(version2.copy(formatsWrite = legacyFormats), writeOds).message!!.contains("does not write ods"))
        // Other formats are not gated. zh-CN: 其他格式不受门控.
        XlsxPeerGate.check(version1, XlsxNeeds.formats("xlsx.convert", reads = listOf("csv"), writes = listOf("xlsx")))
        assertTrue(XlsxNeeds.formats("xlsx.read", reads = listOf(null)).isEmpty)
    }

    @Test
    fun aPasswordProtectedOdsFileNeedsOdsEncryption() {
        val encrypted = XlsxNeeds.formats("xlsx.encrypt", reads = listOf("ods"), writes = listOf("ods"), encrypted = true)
        assertNull(XlsxPeerGate.refusal(version2, encrypted))
        val error = refused(version2.copy(features = version2.features - XlsxContract.FEATURE_ODS_ENCRYPTION), encrypted)
        assertTrue(error.message, error.message!!.contains("password-protected ods file"))
        // A password on an xlsx file needs nothing new. zh-CN: xlsx 文件带密码不需要新能力.
        XlsxPeerGate.check(version1, XlsxNeeds.formats("xlsx.encrypt", reads = listOf("xlsx"), writes = listOf("xlsx"), encrypted = true))
    }

    @Test
    fun neededOperationsAndFormatsCombine() {
        val needs = XlsxNeeds.forMethod("xlsx.fill") + XlsxNeeds.formats("xlsx.fill", reads = listOf("ods"), writes = listOf("xlsx"))
        assertEquals("xlsx.fill", needs.method)
        assertEquals(XlsxOps.FILL, needs.op)
        assertEquals(setOf("ods"), needs.reads)
        assertNull(XlsxPeerGate.refusal(version2, needs))
        // The operation is checked first. zh-CN: 先检查操作.
        assertTrue(refused(version2.copy(formatsRead = legacyFormats), needs).message!!.contains("does not read ods"))
        assertTrue(refused(version1, needs).message!!.contains("xlsx.fill needs"))
        assertTrue(XlsxNeeds.NONE.isEmpty)
        XlsxPeerGate.check(version1, XlsxNeeds.NONE)
    }

    @Test
    fun theFileManagerOffersOdsOnlyWhenTheViewerAndAKnownPeerAgree() {
        assertTrue(XlsxOdsSupport.decide(viewerAccepts = true, peer = null))
        assertTrue(XlsxOdsSupport.decide(viewerAccepts = true, peer = version2))
        assertFalse(XlsxOdsSupport.decide(viewerAccepts = false, peer = version2))
        assertFalse(XlsxOdsSupport.decide(viewerAccepts = false, peer = null))
        assertFalse(XlsxOdsSupport.decide(viewerAccepts = true, peer = version1))
        assertFalse(XlsxOdsSupport.decide(viewerAccepts = true, peer = version2.copy(formatsRead = legacyFormats)))
        assertEquals("application/vnd.oasis.opendocument.spreadsheet", XlsxOdsSupport.MIME_ODS)
    }

    @Test
    fun scriptFormatsFollowThePeer() {
        assertTrue(XlsxScriptCapabilities.supportsFormat(version2, "ODS"))
        assertTrue(XlsxScriptCapabilities.supportsFormat(version2, "ods", write = true))
        assertFalse(XlsxScriptCapabilities.supportsFormat(version1, "ods"))
        assertFalse(XlsxScriptCapabilities.supportsFormat(version2.copy(formatsWrite = legacyFormats), "ods", write = true))
        assertTrue(XlsxScriptCapabilities.supportsFormat(version1, "xlsm", write = true))
        assertFalse(XlsxScriptCapabilities.supportsFormat(version2, "numbers"))
    }

    private fun refused(peer: XlsxPeer, needs: XlsxNeeds): XlsxPluginException {
        try {
            XlsxPeerGate.check(peer, needs)
        } catch (e: XlsxPluginException) {
            assertEquals(XlsxErrorCodes.UNSUPPORTED, e.code)
            return e
        }
        fail("${needs.method} should be refused for $peer")
        throw AssertionError()
    }
}
