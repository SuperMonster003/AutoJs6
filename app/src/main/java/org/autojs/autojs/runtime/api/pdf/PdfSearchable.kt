package org.autojs.autojs.runtime.api.pdf

import android.graphics.Bitmap
import com.google.gson.JsonObject
import org.autojs.autojs.core.plugin.pdf.PdfHostOcr
import org.autojs.autojs.core.plugin.pdf.PdfOcr
import org.autojs.autojs.core.plugin.pdf.PdfOcrLayers
import org.autojs.autojs.core.plugin.pdf.PdfOcrSelection
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfOps
import java.io.Closeable
import java.io.File

/**
 * The options of `pdf.makeSearchable(path, output?, { pages, force, ocrDpi, ocrOptions, password })` and of
 * `PdfDocument.makeSearchable(output?, options?)` (3-Paper PDF roadmap P6.9 row 2, D63, appendix B.6): the page range
 * (absent: every page), whether every page of it is recognized ([force]; else only pages without a text layer), the
 * render resolution of the OCR (`ocrDpi`, default 300 as for `pdf.text`, Q6), the engine selection (`ocrOptions`, as for
 * `pdf.text`, D19) and the `password` option (always null on `PdfDocument`).
 * zh-CN: `pdf.makeSearchable(path, output?, { pages, force, ocrDpi, ocrOptions, password })` 与 `PdfDocument.makeSearchable(output?, options?)` 的选项
 * (3-Paper PDF 路线图 P6.9 第 2 行, D63, 附录 B.6): 页码范围 (缺省为全部页), 是否识别范围内的每一页 ([force]; 否则只识别没有文本层的页), OCR 的渲染分辨率
 * (`ocrDpi`, 与 `pdf.text` 相同缺省 300, Q6), 引擎选择 (`ocrOptions`, 同 `pdf.text`, D19) 与 `password` 选项 (`PdfDocument` 上始终为 null).
 */
class PdfSearchableOptions(
    val pages: String?,
    val force: Boolean,
    val ocrDpi: Int,
    val ocrOptions: JsonObject?,
    val password: String?,
)

/**
 * What `makeSearchable` reads from its source document: the plugin's version gate, the page count, the text layer and
 * the OCR stage over its page images. The plugin document by default ([PdfSearchableSources.PLUGIN]); the JVM tests
 * put a fake here. [close] closes a document the call opened and leaves a script's `PdfDocument` open.
 * zh-CN: `makeSearchable` 从源文档读取的内容: 插件的版本门, 页数, 文本层, 以及基于其页图像的 OCR 阶段. 缺省为插件文档 ([PdfSearchableSources.PLUGIN]);
 * JVM 测试在此放入假实现. [close] 关闭本次调用打开的文档, 不关闭脚本的 `PdfDocument`.
 */
interface PdfSearchableSource : Closeable {

    /**
     * Ends with `UNSUPPORTED` and the upgrade hint when the plugin cannot write text layers (3-Paper PDF 1.0.x, D58), so
     * no page is recognized in vain.
     * zh-CN: 插件不能写文本层时 (3-Paper PDF 1.0.x, D58) 以 `UNSUPPORTED` 加升级提示结束, 不会白白识别任何页.
     */
    fun requireTextLayers()

    suspend fun pageCount(): Int

    /** The text layer of [pages] (null: every page). zh-CN: [pages] 的文本层 (null 为全部页). */
    suspend fun textLayer(pages: String?): PdfTexts

    /** The OCR stage over this document's pages with the engine of [selection]. zh-CN: 以 [selection] 的引擎对本文档各页执行的 OCR 阶段. */
    fun ocr(selection: PdfOcrSelection): PdfOcrLayers<*>
}

/**
 * Opens the [PdfSearchableSource] of a `makeSearchable` call: [open] for the convenience layer and the file manager
 * command (a document of its own, closed with the source), [of] for an open `PdfDocument`.
 * zh-CN: 打开一次 `makeSearchable` 调用的 [PdfSearchableSource]: 便捷层与文件管理器命令用 [open] (自有文档, 随源关闭), 已打开的 `PdfDocument` 用 [of].
 */
interface PdfSearchableSources {

    suspend fun open(service: PdfService, file: File, password: String?): PdfSearchableSource

    fun of(service: PdfService, document: PdfDocumentHandle): PdfSearchableSource

    companion object {

        /** The plugin document. zh-CN: 插件文档. */
        val PLUGIN = object : PdfSearchableSources {

            override suspend fun open(service: PdfService, file: File, password: String?): PdfSearchableSource =
                HandleSource(service, service.openFile(file, password), owned = true)

            override fun of(service: PdfService, document: PdfDocumentHandle): PdfSearchableSource =
                HandleSource(service, document, owned = false)
        }
    }
}

/** A [PdfSearchableSource] over a plugin document. zh-CN: 基于插件文档的 [PdfSearchableSource]. */
private class HandleSource(private val service: PdfService, private val document: PdfDocumentHandle, private val owned: Boolean) : PdfSearchableSource {

    override fun requireTextLayers() = document.requireSupported(PdfOps.ADD_TEXT_LAYER)

    override suspend fun pageCount(): Int = document.pageCount()

    override suspend fun textLayer(pages: String?): PdfTexts = document.textLayer(pages)

    override fun ocr(selection: PdfOcrSelection): PdfOcrLayers<Bitmap> = PdfOcrLayers(
        renderer = service.bitmapRenderer(document),
        detector = { PdfHostOcr.detector(service.appContext, selection, PdfSearchable.METHOD) },
    )

    override fun close() {
        if (owned) document.close()
    }
}

/** Names of `makeSearchable`. zh-CN: `makeSearchable` 的名称. */
object PdfSearchable {

    /** The script method, also the operation part of its default output names. zh-CN: 脚本方法名, 也是其默认输出名中的操作部分. */
    const val METHOD = "makeSearchable"

    /** The stage of the OCR progress (then the plugin's `processing` and `writing`). zh-CN: OCR 进度的阶段 (之后为插件的 `processing` 与 `writing`). */
    const val STAGE_OCR = PdfOcr.STAGE_OCR

    /** The keys `makeSearchable` adds to `PdfResult`. zh-CN: `makeSearchable` 在 `PdfResult` 上追加的键. */
    val RESULT_KEYS: List<String> = listOf("ocrPages", "layerPages", "skippedPages", "lines")

    /** Default `ocrDpi` (Q6, as `pdf.text`). zh-CN: `ocrDpi` 缺省值 (Q6, 同 `pdf.text`). */
    const val DEFAULT_OCR_DPI = PdfScriptArguments.DEFAULT_OCR_DPI

    /** The `ocrDpi` range (that of rendering). zh-CN: `ocrDpi` 的范围 (同渲染). */
    val OCR_DPI_RANGE: IntRange = PdfContract.MIN_DPI..PdfContract.MAX_DPI
}
