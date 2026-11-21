package org.autojs.autojs.engine

import org.autojs.autojs.core.plugin.bun.BunHostCapabilityGrants as Grants
import org.autojs.plugin.nodejs.api.NodeJsRuntimeContract
import org.autojs.plugin.pdf.api.PdfContract
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

/**
 * The argument file channel of the Node and Bun bridges (3-Paper PDF Q320 (c), board Q330 - Q332): the declarations and the
 * preflight on both sides of the inline and file ceilings, reading the descriptor, the permissions taken from the arguments
 * that were read, and the offers the runtimes negotiate with.
 * zh-CN: Node 与 Bun 桥的参数文件通道 (3-Paper PDF Q320 (c), 看板 Q330 - Q332): 声明与预检在内联上限与文件上限两侧的行为, 读取描述符,
 * 按读出的参数计算许可, 以及运行时据以协商的通道声明.
 */
class NodeBridgeArgsUploadTest {

    private val inline = NodeCapabilityBrokerPolicy.DEFAULT_MAX_ARGS_BYTES
    private val ceiling = NodeCapabilityBrokerPolicy.PDF_START_MAX_UPLOAD_ARGS_BYTES

    /** A JSON array of one string whose UTF-8 JSON text is exactly [bytes] bytes. */
    private fun argsOf(bytes: Int): String = "[\"" + "a".repeat(bytes - 4) + "\"]"

    private fun request(module: String, method: String, argsJson: String, uploaded: Boolean = false) =
        NodeBridgeRequest("call-1", module, method, argsJson, 10_000L, argsUploaded = uploaded)

    private fun upload(module: String, method: String) = NodeBridgeRequest.fromJson(
        JSONObject().put("id", "call-2").put("module", module).put("method", method).put("args", JSONArray())
            .put("timeoutMs", 10_000).put(NodeJsRuntimeContract.BRIDGE_REQUEST_ARGS_UPLOAD_FIELD, true).toString(),
    )

    /** An input stream that records whether it was opened, closed and how much was read. */
    private class Tracked(bytes: ByteArray) : InputStream() {
        private val input = ByteArrayInputStream(bytes)
        var closed = false
        var read = 0
        override fun read(): Int = input.read().also { if (it >= 0) read++ }
        override fun read(b: ByteArray, off: Int, len: Int): Int = input.read(b, off, len).also { if (it > 0) read += it }
        override fun close() { closed = true }
    }

    @Test fun onlyPdfStartTakesTheFileChannelAndItsCeilingFollowsThePdfContract() {
        assertEquals(16 * 1024 * 1024 + 64 * 1024, ceiling)
        assertEquals((PdfContract.MAX_PAYLOAD_BYTES + PdfContract.MAX_OPTIONS_BYTES).toInt(), ceiling)
        assertTrue(ceiling.toLong() >= PdfContract.MAX_TEXT_INPUT_BYTES)
        val declaration = NodeCapabilityBrokerPolicy.declarationFor("pdf", "start")!!
        assertEquals(inline, declaration.maxArgsBytes)
        assertEquals(ceiling, declaration.maxUploadArgsBytes)
        val others = NodeCapabilityBrokerPolicy.operationDeclarations.filter { it.maxUploadArgsBytes > 0 }
        assertEquals(listOf("pdf.start"), others.map { "${it.module}.${it.method}" })
        val summary = JSONObject(NodeCapabilityBrokerPolicy.declarationSummaryJson()).getJSONArray("operations")
        val pdfStart = (0 until summary.length()).map { summary.getJSONObject(it) }.single { it.getString("module") == "pdf" && it.getString("method") == "start" }
        assertEquals(ceiling, pdfStart.getInt("maxUploadArgsBytes"))
    }

    @Test fun theNodeOfferListsTheOperationsWithTheirInlineAndFileCeilings() {
        val offer = JSONObject(NodeCapabilityBrokerPolicy.argsUploadOfferJson())
        assertEquals(NodeJsRuntimeContract.BRIDGE_ARGS_UPLOAD_VERSION, offer.getInt("version"))
        assertEquals(ceiling, offer.getInt("maxBytes"))
        val operations = offer.getJSONObject("operations")
        assertEquals(listOf("pdf.start"), operations.keys().asSequence().toList())
        assertEquals(inline, operations.getJSONObject("pdf.start").getInt("inlineMaxBytes"))
        assertEquals(ceiling, operations.getJSONObject("pdf.start").getInt("maxBytes"))
    }

    @Test fun theInlineCeilingIsUnchangedOnBothSidesOfTheThreshold() {
        assertNull(NodeCapabilityBrokerPolicy.preflight(request("pdf", "start", argsOf(inline))))
        val error = NodeCapabilityBrokerPolicy.preflight(request("pdf", "start", argsOf(inline + 1)))!!
        assertEquals(NodeRuntimeErrorCodes.BRIDGE_RESOURCE_LIMIT, error.code)
        assertTrue(error.message, error.message.contains("is ${inline + 1} bytes, limit $inline."))
        // An old runtime learns that a newer one carries more.
        assertTrue(error.message, error.message.contains("send up to $ceiling bytes"))
        // Operations without the channel keep the plain message.
        val toast = NodeCapabilityBrokerPolicy.preflight(request("toast", "show", argsOf(inline + 1)))!!
        assertFalse(toast.message, toast.message.contains("file channel"))
    }

    @Test fun uploadedArgumentsHaveTheFileCeilingOnBothSidesOfIt() {
        assertNull(NodeCapabilityBrokerPolicy.preflight(request("pdf", "start", argsOf(inline + 1), uploaded = true)))
        assertNull(NodeCapabilityBrokerPolicy.preflight(request("pdf", "start", argsOf(ceiling), uploaded = true)))
        val error = NodeCapabilityBrokerPolicy.preflight(request("pdf", "start", argsOf(ceiling + 1), uploaded = true))!!
        assertEquals(NodeRuntimeErrorCodes.BRIDGE_RESOURCE_LIMIT, error.code)
        assertTrue(error.message, error.message.contains("through the file channel is ${ceiling + 1} bytes, limit $ceiling."))
    }

    @Test fun uploadedArgumentsOfAnOperationWithoutTheChannelAreRejected() {
        val error = NodeCapabilityBrokerPolicy.preflight(request("files", "write", argsOf(100), uploaded = true))!!
        assertEquals(NodeRuntimeErrorCodes.BRIDGE_INVALID_REQUEST, error.code)
        assertTrue(error.message, error.message.contains("does not take arguments through the file channel"))
    }

    @Test fun theRequestJsonCannotClaimUploadedArguments() {
        val claimed = NodeBridgeRequest.fromJson(
            JSONObject().put("id", "x").put("module", "pdf").put("method", "start").put("args", JSONArray(argsOf(inline + 1)))
                .put("timeoutMs", 1000).put("argsUploaded", true).toString(),
        )
        assertFalse(claimed.argsUploaded)
        assertFalse(claimed.argsUploadRequested)
        assertEquals(NodeRuntimeErrorCodes.BRIDGE_RESOURCE_LIMIT, NodeCapabilityBrokerPolicy.preflight(claimed)!!.code)
        assertTrue(upload("pdf", "start").argsUploadRequested)
        assertFalse(upload("pdf", "start").argsUploaded)
    }

    @Test fun materializeReadsExactlyTheDeclaredBytesAndTheCallerClosesTheDescriptor() {
        val args = JSONArray().put("client").put("setOutline").put(JSONArray().put("/sdcard/a.pdf").put(JSONArray())).toString()
        val bytes = args.toByteArray(Charsets.UTF_8)
        val stream = Tracked(bytes + "trailing".toByteArray())
        val result = NodeBridgeArgsUpload.materialize(upload("pdf", "start"), bytes.size.toLong()) { stream }
        assertEquals(args, result.argsJson)
        assertTrue(result.argsUploaded)
        assertNull(result.upload)
        assertEquals(bytes.size, stream.read)
        assertTrue(stream.closed)
        assertNull(NodeCapabilityBrokerPolicy.preflight(result))
    }

    @Test fun materializeRejectsBeforeReadingWhenTheCallCannotUseTheChannel() {
        var opened = false
        val open = { opened = true; Tracked(ByteArray(8)) as InputStream }
        // No descriptor.
        assertThrows(IllegalArgumentException::class.java) { NodeBridgeArgsUpload.materialize(upload("pdf", "start"), 8, null) }
        // Inline arguments beside the upload.
        val mixed = upload("pdf", "start").copy(argsJson = "[1]")
        assertThrows(IllegalArgumentException::class.java) { NodeBridgeArgsUpload.materialize(mixed, 8, open) }
        // An operation without the channel.
        val toast = assertThrows(IllegalArgumentException::class.java) { NodeBridgeArgsUpload.materialize(upload("toast", "show"), 8, open) }
        assertTrue(toast.message!!, toast.message!!.contains("toast.show"))
        assertFalse(opened)
    }

    @Test fun materializeChecksTheSizeAndTheText() {
        val over = Tracked(ByteArray(0))
        val limit = assertThrows(NodeBridgeArgsUpload.LimitExceeded::class.java) {
            NodeBridgeArgsUpload.materialize(upload("pdf", "start"), ceiling + 1L) { over }
        }
        assertTrue(limit.message!!, limit.message!!.contains("${ceiling + 1} bytes, limit $ceiling"))
        assertEquals(0, over.read)
        assertTrue(over.closed)
        for (count in listOf(0L, -1L)) {
            assertThrows(IllegalArgumentException::class.java) { NodeBridgeArgsUpload.materialize(upload("pdf", "start"), count) { Tracked(ByteArray(4)) } }
        }
        val short = Tracked("[1]".toByteArray())
        assertThrows(IllegalArgumentException::class.java) { NodeBridgeArgsUpload.materialize(upload("pdf", "start"), 10) { short } }
        assertTrue(short.closed)
        val invalid = byteArrayOf('['.code.toByte(), '"'.code.toByte(), 0xC3.toByte(), '"'.code.toByte(), ']'.code.toByte())
        assertThrows(IllegalArgumentException::class.java) { NodeBridgeArgsUpload.materialize(upload("pdf", "start"), invalid.size.toLong()) { Tracked(invalid) } }
    }

    @Test fun permissionsComeFromTheArgumentsThatWereRead() {
        // pdf.text with ocr: true needs ocr (Node) and ocr.control (Bun) whether the arguments came inline or uploaded.
        val args = JSONArray().put("client").put("text").put(JSONArray().put("/sdcard/a.pdf").put(JSONObject().put("ocr", true))).toString()
        val read = NodeBridgeArgsUpload.materialize(upload("pdf", "start"), args.toByteArray().size.toLong()) { Tracked(args.toByteArray()) }
        assertEquals(
            NodeBridgePermissionManifest.requiredCapabilitiesFor("pdf", "start", args),
            NodeBridgePermissionManifest.requiredCapabilitiesFor("pdf", "start", read.argsJson),
        )
        assertTrue(NodeBridgePermissionManifest.OCR in NodeBridgePermissionManifest.requiredCapabilitiesFor("pdf", "start", read.argsJson))
        assertThrows(SecurityException::class.java) { BunAutomationBridge.checkPdf(listOf(Grants.PDF_CONTROL), JSONArray(read.argsJson)) }
        BunAutomationBridge.checkPdf(listOf(Grants.PDF_CONTROL, Grants.OCR_CONTROL), JSONArray(read.argsJson))
    }

    @Test fun theBunOfferCoversOnlyGrantedCapabilitiesWithTheChannel() {
        val operations = BunAutomationBridge.uploadOperations(listOf(Grants.PDF_CONTROL, Grants.XLSX_CONTROL, Grants.FILES_CONTROL, Grants.PDF_CONTROL))
        assertEquals(mapOf(Grants.PDF_CONTROL to mapOf("start" to BunAutomationBridge.UploadLimits(inline, ceiling))), operations)
        assertTrue(BunAutomationBridge.uploadOperations(listOf(Grants.XLSX_CONTROL, Grants.FILES_CONTROL)).isEmpty())
        val maxRequest = ceiling.toLong() + NodeCapabilityBrokerPolicy.REQUEST_ENVELOPE_BYTES
        assertEquals(maxRequest, BunAutomationBridge.uploadRequestMaxBytes(operations))
        assertEquals(0L, BunAutomationBridge.uploadRequestMaxBytes(emptyMap()))
        assertTrue(maxRequest <= org.autojs.plugin.bun.runtime.api.BunRuntimeContract.MAX_HOST_CALL_UPLOAD_BYTES)
        val offer = JSONObject(BunAutomationBridge.uploadOfferJson(operations))
        assertEquals(maxRequest, offer.getLong("maxBytes"))
        val start = offer.getJSONObject("operations").getJSONObject(Grants.PDF_CONTROL).getJSONObject("start")
        assertEquals(inline, start.getInt("inlineMaxBytes"))
        assertEquals(ceiling, start.getInt("maxBytes"))
        assertTrue(offer.toString().toByteArray().size <= org.autojs.plugin.bun.runtime.api.BunRuntimeContract.MAX_HOST_CALL_UPLOAD_OFFER_BYTES)
    }

    @Test fun requestBytesOfUploadedArgumentsMatchTheSerializedRequest() {
        val args = JSONArray().put("client").put("setOutline").put(JSONArray().put("/sdcard/a.pdf").put(JSONArray().put(JSONObject().put("title", "第一章").put("page", 1)))).toString()
        val uploaded = request("pdf", "start", args, uploaded = true)
        assertEquals(NodeCapabilityBrokerPolicy.utf8Bytes(uploaded.toJson()), NodeCapabilityBrokerPolicy.requestBytes(uploaded))
    }

    @Test fun utf8BytesCountsWithoutEncoding() {
        for (text in listOf("", "abc", "é", "第一", "😀", "aé第😀z")) {
            assertEquals(text, text.toByteArray(Charsets.UTF_8).size, NodeCapabilityBrokerPolicy.utf8Bytes(text))
        }
        assertEquals(3, NodeCapabilityBrokerPolicy.utf8Bytes("\ud83d"))
    }
}
