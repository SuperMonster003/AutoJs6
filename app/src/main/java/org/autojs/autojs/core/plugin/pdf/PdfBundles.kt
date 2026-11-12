package org.autojs.autojs.core.plugin.pdf

import android.os.Bundle
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes

/**
 * The contract version and features the host agreed with one plugin (3-Paper PDF roadmap P1.2, protocol
 * "Versioning"): [contractVersion] is the newest version both sides implement and travels in every request of the
 * documents, operations and viewer sessions opened with it; [features] is the plugin's `pdfFeatures` array.
 * zh-CN: 宿主与某个插件协商出的契约版本与特性 (3-Paper PDF 路线图 P1.2, 协议 "Versioning" 一节): [contractVersion] 为双方都实现的最新版本, 随用它打开的
 * 文档, 操作与查看器会话的每个请求发送; [features] 为插件的 `pdfFeatures` 数组.
 */
data class PdfPeer(val contractVersion: Int, val features: Set<String>) {

    /** Whether `render` may answer through SharedMemory. zh-CN: `render` 是否可能经 SharedMemory 应答. */
    val supportsSharedMemory: Boolean
        get() = PdfContract.FEATURE_RENDER_SHARED_MEMORY in features

    companion object {
        /** The version-1 peer without optional features. zh-CN: 不带可选特性的版本 1 对端. */
        val BASELINE = PdfPeer(PdfContract.MIN_CONTRACT_VERSION, emptySet())

        /**
         * The negotiated version for a plugin advertising [base] (`pdfContractVersion`) and [max]
         * (`pdfMaxContractVersion`, null when absent): the plugin's newest version bounded by the host's own, never below
         * [base]. Pure so the JVM tests cover the table.
         * zh-CN: 声明 [base] (`pdfContractVersion`) 与 [max] (`pdfMaxContractVersion`, 缺失为 null) 的插件的协商版本: 插件最新版本与宿主最新版本取小,
         * 且不低于 [base]. 纯函数, 便于 JVM 测试覆盖.
         */
        fun negotiate(base: Int, max: Int?): Int {
            val newest = maxOf(base, max ?: base)
            return maxOf(base, minOf(newest, PdfContract.MAX_CONTRACT_VERSION))
        }
    }
}

/**
 * One `onProgress` of a cancellable operation (protocol "Progress, Completion And Cancellation").
 * zh-CN: 可取消操作的一次 `onProgress` (协议 "Progress, Completion And Cancellation" 一节).
 */
data class PdfProgress(val op: String?, val percent: Int, val stage: String?, val current: Int, val total: Int)

/**
 * Bundle shapes of the PDF contract as written and read by the host (3-Paper PDF roadmap P1.2).
 * zh-CN: 宿主写出与读取的 PDF 契约 Bundle 形态 (3-Paper PDF 路线图 P1.2).
 */
object PdfBundles {

    /**
     * The Bundle every request carries, stamped with the negotiated [version]; [build] adds the request keys.
     * zh-CN: 每个请求都带的 Bundle, 写入协商版本 [version]; [build] 追加请求键.
     */
    fun request(version: Int, build: Bundle.() -> Unit = {}): Bundle = Bundle().apply {
        putInt(PdfContract.KEY_CONTRACT_VERSION, version)
        build()
    }

    /**
     * Checks the envelope of one answer: a missing answer is `INTERNAL`, a contract version the host does not speak is
     * `PLUGIN_INCOMPATIBLE`, a carried error is thrown as it is. Pure so the JVM tests cover it.
     * zh-CN: 检查一个应答的外层: 应答缺失为 `INTERNAL`, 宿主不支持的契约版本为 `PLUGIN_INCOMPATIBLE`, 携带的错误原样抛出. 纯函数, 便于 JVM 测试覆盖.
     */
    fun checkAnswer(present: Boolean, version: Int, errorCode: String?, errorMessage: String?, label: String) {
        if (!present) throw PdfErrorMapper.failure(PdfErrorCodes.INTERNAL, "$label returned no answer")
        PdfErrorMapper.fromAnswer(errorCode, errorMessage)?.let { throw PdfPluginException(it) }
        if (!PdfContract.supportsContractVersion(version)) {
            throw PdfErrorMapper.failure(PdfErrorCodes.PLUGIN_INCOMPATIBLE, "$label answered with contract version $version")
        }
    }

    /**
     * A Bundle answer of the contract after [checkAnswer], returned for its result keys.
     * zh-CN: 经 [checkAnswer] 检查后的契约 Bundle 应答, 返回以读取结果键.
     */
    fun answer(bundle: Bundle?, label: String): Bundle {
        checkAnswer(
            present = bundle != null,
            version = bundle?.getInt(PdfContract.KEY_CONTRACT_VERSION, 0) ?: 0,
            errorCode = bundle?.getString(PdfContract.KEY_ERROR_CODE),
            errorMessage = bundle?.getString(PdfContract.KEY_ERROR_MESSAGE),
            label = label,
        )
        return checkNotNull(bundle)
    }

    fun decodeProgress(bundle: Bundle?): PdfProgress = PdfProgress(
        op = bundle?.getString(PdfContract.KEY_OP),
        percent = (bundle?.getInt(PdfContract.KEY_PERCENT) ?: 0).coerceIn(0, 100),
        stage = bundle?.getString(PdfContract.KEY_STAGE),
        current = bundle?.getInt(PdfContract.KEY_CURRENT) ?: 0,
        total = bundle?.getInt(PdfContract.KEY_TOTAL) ?: 0,
    )

    /**
     * The error of `onError`; an `onError` without a code is `INTERNAL` (the plugin broke the contract).
     * zh-CN: `onError` 的错误; 不带错误码的 `onError` 为 `INTERNAL` (插件违反了契约).
     */
    fun decodeError(bundle: Bundle?): PdfError =
        PdfErrorMapper.fromBundle(bundle) ?: PdfErrorMapper.normalize(PdfErrorCodes.INTERNAL, "onError carried no error code")
}
