package org.autojs.autojs.core.plugin.pdf

import android.os.Bundle
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.plugin.pdf.api.IPdfProgressCallback
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.autojs.plugin.pdf.api.PdfOps

/**
 * The inputs of one version-2 run operation that takes the JSON payload, in the order of the protocol (3-Paper PDF
 * roadmap D59, appendix C.4): `[source, payload]`, and for `stamp` `[source, payload, images..., font]` with
 * [imageCount] and [hasFont] describing the tail. Generic so the JVM tests use plain values instead of descriptors.
 * zh-CN: 一次带 JSON payload 的版本 2 run 操作的输入, 按协议顺序排列 (3-Paper PDF 路线图 D59, 附录 C.4): `[源, payload]`, `stamp` 为
 * `[源, payload, 图片..., 字体]`, 由 [imageCount] 与 [hasFont] 说明其后的输入. 泛型以便 JVM 测试用普通值代替描述符.
 */
internal class PdfRunLayout<T>(val inputs: List<T>, val imageCount: Int?, val hasFont: Boolean?) {

    /** Writes the `stamp` keys that describe the inputs (nothing for the other operations). zh-CN: 写入说明输入的 `stamp` 键 (其他操作不写). */
    fun writeTo(bundle: Bundle) {
        imageCount?.let { bundle.putInt(PdfContract.KEY_IMAGE_COUNT, it) }
        hasFont?.let { bundle.putBoolean(PdfContract.KEY_HAS_FONT, it) }
    }
}

/**
 * Version gate, request and input layout of the `run` operations (3-Paper PDF roadmap P1.2, D58, D59), apart from
 * discovery and binding so the JVM tests cover them.
 * zh-CN: `run` 操作的版本门, 请求与输入排列 (3-Paper PDF 路线图 P1.2, D58, D59), 与发现和绑定分开, 便于 JVM 测试覆盖.
 */
internal object PdfRuns {

    /**
     * Checks [op] against [peer] (`UNSUPPORTED` with [upgradeHint] for an operation of a version the plugin did not
     * negotiate, `INVALID_ARGUMENT` for a name that is not a run operation), then builds the request stamped with the
     * negotiated version, the `op` key and [request], and calls [start], which binds and calls `IPdfPlugin.run` with the
     * request and the operation's callback. [start] is never invoked for a refused operation, so the plugin receives
     * nothing (roadmap D58).
     * zh-CN: 先按 [peer] 检查 [op] (插件未协商到所属版本的操作为 `UNSUPPORTED` 加 [upgradeHint], 不是 run 操作的名称为 `INVALID_ARGUMENT`), 再构造带协商版本,
     * `op` 键与 [request] 的请求并调用 [start]; [start] 负责绑定并以该请求和操作的回调调用 `IPdfPlugin.run`. 被拒绝的操作不会调用 [start], 插件收不到任何
     * 请求 (路线图 D58).
     */
    suspend fun launch(
        peer: PdfPeer,
        op: String,
        upgradeHint: (contractVersion: Int) -> String,
        listener: PdfOperationListener,
        request: Bundle.() -> Unit,
        start: suspend (request: Bundle, callback: IPdfProgressCallback) -> AidlPluginHost.LeasedCall<PdfOpened<Int>>,
    ): PdfOperation {
        if (op !in PdfOps.RUN_OPS) throw PdfErrorMapper.failure(PdfErrorCodes.INVALID_ARGUMENT, "not a run operation: $op")
        peer.requireSupported(op, upgradeHint)
        val operation = PdfOperation(listener)
        val bundle = PdfBundles.request(peer.contractVersion) {
            putString(PdfContract.KEY_OP, op)
            request()
        }
        return PdfRunBinding(start(bundle, operation.callback), operation).start()
    }

    /**
     * The inputs of the payload operation [op] (`PdfOps.PAYLOAD_OPS`) in protocol order. [payloadBytes] is the size of
     * the payload file (-1 when unknown): above `MAX_PAYLOAD_BYTES` it is `LIMIT_EXCEEDED`. Images and a font are only
     * inputs of `stamp` (else `INVALID_ARGUMENT`), at most `MAX_STAMP_IMAGES` images (else `LIMIT_EXCEEDED`); an
     * operation without a payload (`compress` and the version-1 operations) is `INVALID_ARGUMENT`.
     * zh-CN: 按协议顺序排列 payload 操作 [op] (`PdfOps.PAYLOAD_OPS`) 的输入. [payloadBytes] 为 payload 文件大小 (未知为 -1): 超过 `MAX_PAYLOAD_BYTES`
     * 为 `LIMIT_EXCEEDED`. 只有 `stamp` 有图片与字体输入 (否则为 `INVALID_ARGUMENT`), 图片至多 `MAX_STAMP_IMAGES` 张 (否则为 `LIMIT_EXCEEDED`);
     * 不带 payload 的操作 (`compress` 与版本 1 的操作) 为 `INVALID_ARGUMENT`.
     */
    fun <T> arrange(op: String, source: T, payload: T, payloadBytes: Long, images: List<T> = emptyList(), font: T? = null): PdfRunLayout<T> {
        if (!PdfOps.isPayloadOp(op)) throw PdfErrorMapper.failure(PdfErrorCodes.INVALID_ARGUMENT, "$op takes no payload input")
        if (payloadBytes > PdfContract.MAX_PAYLOAD_BYTES) {
            throw PdfErrorMapper.failure(
                PdfErrorCodes.LIMIT_EXCEEDED,
                "the $op payload takes at most ${PdfContract.MAX_PAYLOAD_BYTES} bytes of UTF-8 JSON, got $payloadBytes",
            )
        }
        if (op != PdfOps.STAMP) {
            if (images.isNotEmpty() || font != null) throw PdfErrorMapper.failure(PdfErrorCodes.INVALID_ARGUMENT, "$op takes no image or font input")
            return PdfRunLayout(listOf(source, payload), imageCount = null, hasFont = null)
        }
        if (images.size > PdfContract.MAX_STAMP_IMAGES) {
            throw PdfErrorMapper.failure(PdfErrorCodes.LIMIT_EXCEEDED, "stamp takes at most ${PdfContract.MAX_STAMP_IMAGES} images, got ${images.size}")
        }
        return PdfRunLayout(listOf(source, payload) + images + listOfNotNull(font), imageCount = images.size, hasFont = font != null)
    }
}
