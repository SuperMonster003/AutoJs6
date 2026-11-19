package org.autojs.autojs.core.plugin.pdf

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import com.google.gson.JsonObject
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.autojs.autojs.core.plugin.ocr.OcrPluginHost
import org.autojs.autojs.runtime.api.pdf.PdfOcrMode
import org.autojs.autojs.runtime.api.pdf.PdfScriptArguments
import org.autojs.autojs.runtime.api.pdf.PdfScriptValues
import org.autojs.autojs.runtime.api.pdf.PdfTexts
import org.autojs.plugin.paddle.ocr.api.OcrOptions
import org.autojs.plugin.paddle.ocr.api.PaddleOcrOptionExtraKeys
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.autojs.plugin.pdf.api.PdfOps
import kotlin.coroutines.cancellation.CancellationException

/**
 * The OCR branch of `pdf.text` (3-Paper PDF roadmap P1.4, D19): `ocr: true` recognizes the pages whose text layer is
 * missing or blank, `ocr: 'always'` every page of the range. Each page is rendered at `ocrDpi` (Q6: 300 by default),
 * handed to the OCR engine and merged back in page order with `source: 'ocr'`; the other pages keep the text layer.
 * The engine is resolved only when a page needs it, so a document with a full text layer never asks for one; no engine
 * at all is `OCR_UNAVAILABLE`. Progress advances per recognized page with the stage [STAGE_OCR] (`opId` 0, a host-side
 * step). Rendering and the engine are interfaces, so the JVM tests run the merge with fakes.
 * zh-CN: `pdf.text` 的 OCR 分支 (3-Paper PDF 路线图 P1.4, D19): `ocr: true` 识别文本层缺失或为空白的页, `ocr: 'always'` 识别范围内的每一页. 每页以 `ocrDpi`
 * (Q6: 默认 300) 渲染, 交给 OCR 引擎, 按页序合并回结果并标 `source: 'ocr'`; 其他页保留文本层. 只有存在需要识别的页时才解析引擎, 文本层完整的文档从不请求引擎;
 * 完全没有引擎时为 `OCR_UNAVAILABLE`. 进度按识别的页推进, 阶段为 [STAGE_OCR] (`opId` 为 0, 属于宿主侧步骤). 渲染与引擎都是接口, JVM 测试用假实现覆盖合并逻辑.
 */
class PdfOcr<I : Any>(
    private val renderer: Renderer<I>,
    private val engine: suspend () -> Engine<I>,
) {

    /** Recognizes one rendered page; lines are joined with `\n`. zh-CN: 识别一张渲染好的页; 各行以 `\n` 连接. */
    fun interface Engine<I> {
        suspend fun recognize(image: I): String
    }

    /** Renders one page (1-based) at [dpi]; [release] frees the image after recognition. zh-CN: 以 [dpi] 渲染一页 (从 1 计); 识别后由 [release] 释放图像. */
    interface Renderer<I> {
        suspend fun render(page: Int, dpi: Int): I
        fun release(image: I)
    }

    /**
     * The texts of [pages] (the expanded range, ascending): [extract] reads the text layer (not called for
     * [PdfOcrMode.ALWAYS]); pages it left out or answered blank are recognized for [PdfOcrMode.MISSING].
     * zh-CN: [pages] (展开后的范围, 升序) 的文本: [extract] 读取文本层 ([PdfOcrMode.ALWAYS] 不调用); [PdfOcrMode.MISSING] 识别它遗漏或返回空白的页.
     */
    suspend fun text(mode: PdfOcrMode, pages: List<Int>, dpi: Int, extract: suspend () -> PdfTexts, onProgress: ((PdfProgress) -> Unit)?): PdfTexts {
        val known: Map<Int, String> = when (mode) {
            PdfOcrMode.OFF -> return extract()
            PdfOcrMode.ALWAYS -> emptyMap()
            PdfOcrMode.MISSING -> extract().let { texts -> texts.pages.indices.associate { texts.pages[it] to texts.texts[it] } }
        }
        val targets = pages.filter { page -> known[page].isNullOrBlank() }
        val recognized = HashMap<Int, String>()
        if (targets.isNotEmpty()) {
            val resolved = engine()
            val total = targets.size
            targets.forEachIndexed { index, page ->
                currentCoroutineContext().ensureActive()
                onProgress?.invoke(progress(index, total))
                val image = renderer.render(page, dpi)
                try {
                    recognized[page] = resolved.recognize(image)
                } finally {
                    renderer.release(image)
                }
            }
            onProgress?.invoke(progress(total, total))
        }
        return PdfTexts().apply {
            pages.forEach { page ->
                when (val text = recognized[page]) {
                    null -> add(page, known[page].orEmpty(), PdfScriptValues.SOURCE_TEXT)
                    else -> add(page, text, PdfScriptValues.SOURCE_OCR)
                }
            }
        }
    }

    companion object {

        /** The `stage` of OCR progress. zh-CN: OCR 进度的 `stage`. */
        const val STAGE_OCR = "ocr"

        /** The keys `ocrOptions` accepts. zh-CN: `ocrOptions` 接受的键. */
        val OPTION_KEYS: Set<String> = setOf(
            "mode",
            PaddleOcrOptionExtraKeys.ENGINE_ID,
            PaddleOcrOptionExtraKeys.ENGINE,
            PaddleOcrOptionExtraKeys.VARIANT,
            PaddleOcrOptionExtraKeys.PROFILE,
        )

        /** `ocrOptions.mode` values and the engines they name; `auto` picks any. zh-CN: `ocrOptions.mode` 的取值及其对应的引擎; `auto` 任选. */
        val MODE_ENGINES: Map<String, String?> = mapOf("mlkit" to "mlkit-ocr", "paddle" to "paddle-ocr", "rapid" to "rapid-ocr", "auto" to null)

        fun progress(current: Int, total: Int) = PdfProgress(
            op = PdfOps.TEXT,
            percent = if (total <= 0) 100 else current * 100 / total,
            stage = STAGE_OCR,
            current = current,
            total = total,
        )
    }
}

/** One line an OCR engine found on a page image: its text and axis-aligned box in the image's pixels. zh-CN: OCR 引擎在页图像上找到的一行: 文本与图像像素中的轴对齐框. */
class PdfOcrLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int)

/** The lines found on one page image of [width] x [height] pixels. zh-CN: 在 [width] x [height] 像素的一张页图像上找到的行. */
class PdfOcrPage(val width: Int, val height: Int, val lines: List<PdfOcrLine>)

/**
 * The OCR stage of `pdf.makeSearchable` (3-Paper PDF roadmap P6.9 row 2, D63): picks the pages to recognize (those of
 * the range whose text layer is missing or blank, every page with `force`), renders each at `ocrDpi`, asks the engine
 * for its lines with their boxes ([Detector], `OcrPluginHost.detect`) and keeps one [PdfOcrPage] per page; the write
 * stage turns them into the `addTextLayer` payload. Like [PdfOcr], the engine is resolved only when a page needs it (no
 * engine at all is `OCR_UNAVAILABLE`), the image is released after each page, cancellation is checked before each page,
 * and progress advances per page with the stage [PdfOcr.STAGE_OCR] (`opId` 0). Lines with blank text or an empty box are
 * dropped; more than `MAX_TEXT_LAYER_LINES` lines in total is `LIMIT_EXCEEDED` as soon as a page crosses it.
 * zh-CN: `pdf.makeSearchable` 的 OCR 阶段 (3-Paper PDF 路线图 P6.9 第 2 行, D63): 选出要识别的页 (范围内文本层缺失或为空白的页, `force` 时为全部页), 以 `ocrDpi`
 * 逐页渲染, 向引擎取带框的行 ([Detector], `OcrPluginHost.detect`), 每页留一个 [PdfOcrPage]; 写入阶段再把它们变成 `addTextLayer` 的 payload. 与 [PdfOcr]
 * 相同: 只有存在需要识别的页时才解析引擎 (完全没有引擎为 `OCR_UNAVAILABLE`), 每页之后释放图像, 每页之前检查取消, 进度按页推进, 阶段为 [PdfOcr.STAGE_OCR]
 * (`opId` 为 0). 文本为空白或框为空的行被丢弃; 行数合计超过 `MAX_TEXT_LAYER_LINES` 时, 在越过上限的那一页即为 `LIMIT_EXCEEDED`.
 */
class PdfOcrLayers<I : Any>(
    private val renderer: PdfOcr.Renderer<I>,
    private val detector: suspend () -> Detector<I>,
) {

    /** Finds the lines of one rendered page. zh-CN: 找出一张渲染好的页上的行. */
    fun interface Detector<I> {
        suspend fun detect(image: I): PdfOcrPage
    }

    /**
     * The pages recognized ([targets], ascending) and the lines kept per page ([layers], pages without a line left out).
     * zh-CN: 识别过的页 ([targets], 升序) 与每页保留的行 ([layers], 没有行的页不列出).
     */
    class Detected(val targets: List<Int>, val layers: Map<Int, PdfOcrPage>)

    /**
     * Recognizes [pages] (the expanded range, ascending): every one with [force], else those that [textLayer] left out or
     * answered blank.
     * zh-CN: 识别 [pages] (展开后的范围, 升序): [force] 时全部识别, 否则只识别 [textLayer] 遗漏或返回空白的页.
     */
    suspend fun detect(force: Boolean, pages: List<Int>, dpi: Int, textLayer: suspend () -> PdfTexts, onProgress: ((PdfProgress) -> Unit)?): Detected {
        val targets = if (force) pages else textLayer().let { texts ->
            val known = texts.pages.indices.associate { texts.pages[it] to texts.texts[it] }
            pages.filter { page -> known[page].isNullOrBlank() }
        }
        val layers = LinkedHashMap<Int, PdfOcrPage>()
        if (targets.isEmpty()) return Detected(targets, layers)
        val resolved = detector()
        val total = targets.size
        var lines = 0L
        targets.forEachIndexed { index, page ->
            currentCoroutineContext().ensureActive()
            onProgress?.invoke(progress(index, total))
            val image = renderer.render(page, dpi)
            val found = try {
                resolved.detect(image)
            } finally {
                renderer.release(image)
            }
            val kept = found.lines.filter { it.text.isNotBlank() && it.right > it.left && it.bottom > it.top }
            lines += kept.size
            if (lines > PdfContract.MAX_TEXT_LAYER_LINES) {
                throw PdfErrorMapper.failure(PdfErrorCodes.LIMIT_EXCEEDED, "OCR found more than ${PdfContract.MAX_TEXT_LAYER_LINES} lines by page $page; recognize fewer pages per call")
            }
            if (kept.isNotEmpty()) layers[page] = PdfOcrPage(found.width, found.height, kept)
        }
        currentCoroutineContext().ensureActive()
        onProgress?.invoke(progress(total, total))
        return Detected(targets, layers)
    }

    companion object {

        /** Progress of the OCR stage (`op` addTextLayer, the operation the write stage runs). zh-CN: OCR 阶段的进度. */
        fun progress(current: Int, total: Int) = PdfProgress(
            op = PdfOps.ADD_TEXT_LAYER,
            percent = if (total <= 0) 100 else current * 100 / total,
            stage = PdfOcr.STAGE_OCR,
            current = current,
            total = total,
        )
    }
}

/**
 * The engine selection of `ocrOptions` (`mode`, `engineId`, `engine`, `variant`, `profile`); unknown keys and values are
 * `INVALID_ARGUMENT`. [engine] falls back to [defaultEngine] (Rhino: the engine of `ocr.mode` unless it is `auto`).
 * zh-CN: `ocrOptions` 的引擎选择 (`mode`, `engineId`, `engine`, `variant`, `profile`); 未知的键与取值为 `INVALID_ARGUMENT`. [engine] 缺省时回落到
 * [defaultEngine] (Rhino: `ocr.mode` 不为 `auto` 时它对应的引擎).
 */
class PdfOcrSelection(val engineId: String?, val engine: String?, val variant: String?, val profile: String?) {

    companion object {

        fun of(options: JsonObject?, defaultEngine: String?): PdfOcrSelection {
            if (options == null) return PdfOcrSelection(null, defaultEngine, null, null)
            options.keySet().firstOrNull { it !in PdfOcr.OPTION_KEYS }?.let { key ->
                throw PdfScriptArguments.invalid("unknown option 'options.ocrOptions.$key'")
            }
            fun string(key: String): String? = options.get(key)?.takeUnless { it.isJsonNull }?.let { value ->
                if (!value.isJsonPrimitive || !value.asJsonPrimitive.isString) {
                    throw PdfScriptArguments.invalid("'options.ocrOptions.$key' must be a string, got ${PdfScriptArguments.brief(value)}")
                }
                value.asString.takeIf { it.isNotBlank() }
            }
            val mode = string("mode")?.lowercase()
            if (mode != null && mode !in PdfOcr.MODE_ENGINES) {
                throw PdfScriptArguments.invalid("'options.ocrOptions.mode' must be one of ${PdfOcr.MODE_ENGINES.keys.joinToString()}, got \"${mode.take(40)}\"")
            }
            val engine = string(PaddleOcrOptionExtraKeys.ENGINE) ?: if (mode != null) PdfOcr.MODE_ENGINES[mode] else defaultEngine
            return PdfOcrSelection(string(PaddleOcrOptionExtraKeys.ENGINE_ID), engine, string(PaddleOcrOptionExtraKeys.VARIANT), string(PaddleOcrOptionExtraKeys.PROFILE))
        }
    }
}

/**
 * The OCR engine of the host: an installed OCR plugin chosen like `ocr.recognizeText` in automatic mode. No matching
 * plugin is `OCR_UNAVAILABLE` with the selection failure as message; a failing recognition maps like any other failure.
 * zh-CN: 宿主的 OCR 引擎: 像自动模式的 `ocr.recognizeText` 那样选择已安装的 OCR 插件. 没有匹配的插件时为 `OCR_UNAVAILABLE`, 消息为选择失败的原因;
 * 识别本身失败时与其他失败一样映射.
 */
object PdfHostOcr {

    private const val MODULE_LABEL = "PDF OCR"

    suspend fun engine(context: Context, selection: PdfOcrSelection): PdfOcr.Engine<Bitmap> {
        val target = target(context, selection, "pdf.text")
        val options = options(selection)
        return PdfOcr.Engine { bitmap -> OcrPluginHost.recognizeText(context, target, bitmap, options).joinToString("\n") }
    }

    /**
     * The line detector of `makeSearchable` (D63): `OcrPluginHost.detect` on the rendered page, the boxes in its pixels.
     * zh-CN: `makeSearchable` 的行检测器 (D63): 对渲染好的页调用 `OcrPluginHost.detect`, 框为该图像的像素.
     */
    suspend fun detector(context: Context, selection: PdfOcrSelection, method: String): PdfOcrLayers.Detector<Bitmap> {
        val target = target(context, selection, method)
        val options = options(selection)
        return PdfOcrLayers.Detector { bitmap ->
            val lines = OcrPluginHost.detect(context, target, bitmap, options).mapNotNull { result ->
                val bounds = result.bounds ?: return@mapNotNull null
                PdfOcrLine(result.text.orEmpty(), bounds.left, bounds.top, bounds.right, bounds.bottom)
            }
            PdfOcrPage(bitmap.width, bitmap.height, lines)
        }
    }

    private suspend fun target(context: Context, selection: PdfOcrSelection, method: String): OcrPluginHost.Discovered {
        return try {
            OcrPluginHost.selectOrThrow(
                context = context,
                engineId = selection.engineId,
                engine = selection.engine,
                variant = selection.variant,
                profile = selection.profile,
                moduleLabel = MODULE_LABEL,
                automatic = true,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            throw PdfErrorMapper.failure(PdfErrorCodes.OCR_UNAVAILABLE, "no OCR engine is available for $method: ${t.message.orEmpty()}", t)
        }
    }

    private fun options(selection: PdfOcrSelection): OcrOptions {
        return OcrOptions().apply {
            extras = Bundle().apply {
                selection.engineId?.let { putString(PaddleOcrOptionExtraKeys.ENGINE_ID, it) }
                selection.engine?.let { putString(PaddleOcrOptionExtraKeys.ENGINE, it) }
                selection.variant?.let { putString(PaddleOcrOptionExtraKeys.VARIANT, it) }
                selection.profile?.let { putString(PaddleOcrOptionExtraKeys.PROFILE, it) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) putBoolean(PaddleOcrOptionExtraKeys.RAW_IMAGE, true)
            }
        }
    }
}
