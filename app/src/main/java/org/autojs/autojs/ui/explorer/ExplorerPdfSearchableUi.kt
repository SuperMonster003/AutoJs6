package org.autojs.autojs.ui.explorer

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import android.util.Log
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.afollestad.materialdialogs.MaterialDialog
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.center.PluginCenterActivity
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.ocr.OcrPluginHost
import org.autojs.autojs.core.plugin.pdf.PdfPluginException
import org.autojs.autojs.external.fileprovider.AppFileProvider
import org.autojs.autojs.model.explorer.ExplorerDirPage
import org.autojs.autojs.model.explorer.ExplorerFileItem
import org.autojs.autojs.model.explorer.Explorers
import org.autojs.autojs.runtime.api.pdf.PdfProgressSink
import org.autojs.autojs.runtime.api.pdf.PdfSearchableOptions
import org.autojs.autojs.runtime.api.pdf.PdfService
import org.autojs.autojs.ui.explorer.ExplorerPdfSearchablePlan.NameCheck
import org.autojs.autojs.ui.explorer.ExplorerPdfSearchablePlan.PagesCheck
import org.autojs.autojs.ui.explorer.ExplorerPdfSearchablePlan.Step
import org.autojs.autojs.util.ContextUtils.findActivity
import org.autojs.autojs.util.DialogUtils.applyProgressThemeColorTintLists
import org.autojs.autojs.util.DialogUtils.makeTextCopyable
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.IntentUtils
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.DialogExplorerPdfSearchableBinding
import org.autojs.plugin.pdf.api.PdfIds
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The file manager command "Make searchable PDF" (3-Paper PDF roadmap D67, P6.11), declared by the official 3-Paper
 * PDF plugin as a host engine action ([ExplorerHostEngineActionPolicy][org.autojs.autojs.core.plugin.explorer.ExplorerHostEngineActionPolicy])
 * and run by the host with `pdf.makeSearchable`: a form (what it does, the source and the folder as a key-value block,
 * the output name `<source name>-searchable.pdf` numbered when taken; page range, DPI, engine and "also pages with
 * text" folded under "Advanced", "Automatic" naming the engine it uses), then a progress dialog per recognized page
 * that cancels the run and deletes the unfinished output when closed, then the result with "Open". Without an OCR
 * engine the command guides to Plugin Center instead. The logic the JVM tests reach is in [ExplorerPdfSearchablePlan].
 *
 * zh-CN: 文件管理器命令 "生成可搜索 PDF" (3-Paper PDF 路线图 D67, P6.11), 由官方 3-Paper PDF 插件声明为宿主引擎动作, 宿主用 `pdf.makeSearchable` 执行:
 * 表单 (用途说明, 源文件与保存位置的键值信息块, 输出文件名 `<源名>-searchable.pdf`, 重名时编号; 页范围, DPI, 引擎与 "也识别已有文字的页面" 折叠在 "高级" 中,
 * "自动" 写出实际使用的引擎), 然后是逐页的进度对话框 (关闭即取消运行并删除未完成的输出), 最后是带 "打开" 的结果. 没有 OCR 引擎时改为引导去插件中心.
 * JVM 测试覆盖的逻辑在 [ExplorerPdfSearchablePlan] 中.
 */
class ExplorerPdfSearchableUi private constructor(
    private val context: Context,
    private val source: File,
    private val engines: List<String>,
) {

    private val applicationContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var form: MaterialDialog? = null
    private var progress: MaterialDialog? = null
    private var job: Job? = null
    private var run: ExplorerPdfSearchablePlan.Run? = null
    private var stage = Stage.FORM

    /** null: "Automatic". zh-CN: null 表示 "自动". */
    private var engine: String? = null

    /** The Activity of the file manager: its end closes the command (and cancels a run). zh-CN: 文件管理器的 Activity: 其结束会关闭命令 (并取消运行). */
    private val owner: LifecycleOwner? = context.findActivity() as? LifecycleOwner

    private val lifecycle = object : DefaultLifecycleObserver {
        override fun onDestroy(owner: LifecycleOwner) = close()
    }

    /** Which dialog is up: closing it by hand ends the command only in [FORM] and [RUNNING]. zh-CN: 当前对话框; 只有 [FORM] 与 [RUNNING] 时手动关闭才结束命令. */
    private enum class Stage { FORM, RUNNING, ENDED, CLOSED }

    private fun showForm() {
        val binding = DialogExplorerPdfSearchableBinding.inflate(LayoutInflater.from(context))
        val directory = source.absoluteFile.parentFile ?: return
        facts(
            binding.pdfSearchableFacts,
            listOf(
                context.getString(R.string.text_explorer_pdf_searchable_source) to source.name,
                context.getString(R.string.text_explorer_pdf_searchable_location) to directory.path,
            ),
        )
        binding.pdfSearchableName.setText(ExplorerPdfSearchablePlan.defaultOutputName(source.name) { File(directory, it).exists() })
        binding.pdfSearchableDpi.setText(ExplorerPdfSearchablePlan.DEFAULT_DPI.toString())
        binding.pdfSearchableEngine.text = engineLabel(engine)
        binding.pdfSearchableAdvancedToggle.setOnClickListener { setAdvancedShown(binding, binding.pdfSearchableAdvanced.visibility != View.VISIBLE) }
        binding.pdfSearchableForceRow.setOnClickListener { binding.pdfSearchableForce.toggle() }
        binding.pdfSearchableEngineRow.setOnClickListener { chooseEngine(binding) }
        form = MaterialDialog.Builder(context)
            .title(R.string.text_explorer_pdf_searchable)
            .customView(binding.root, true)
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .positiveText(R.string.text_explorer_pdf_searchable_start)
            .positiveColorRes(R.color.dialog_button_attraction)
            .widgetThemeColor()
            .autoDismiss(false)
            .onNegative { dialog, _ -> dialog.dismiss() }
            .onPositive { _, _ -> submit(binding, directory) }
            .dismissListener { if (stage == Stage.FORM) close() }
            .showAdaptive()
            .also(ExplorerDialogWidth::apply)
        owner?.lifecycle?.addObserver(lifecycle)
    }

    private fun setAdvancedShown(binding: DialogExplorerPdfSearchableBinding, shown: Boolean) {
        binding.pdfSearchableAdvanced.visibility = if (shown) View.VISIBLE else View.GONE
        binding.pdfSearchableAdvancedArrow.rotation = if (shown) ARROW_EXPANDED else ARROW_COLLAPSED
    }

    private fun chooseEngine(binding: DialogExplorerPdfSearchableBinding) {
        val choices = listOf<String?>(null) + engines
        MaterialDialog.Builder(context)
            .title(R.string.text_explorer_pdf_searchable_engine)
            .items(choices.map(::engineLabel))
            .itemsCallbackSingleChoice(choices.indexOf(engine)) { _, _, which, _ ->
                engine = choices[which]
                binding.pdfSearchableEngine.text = engineLabel(engine)
                true
            }
            .negativeText(R.string.dialog_button_cancel)
            .widgetThemeColor()
            .showAdaptive()
    }

    private fun engineLabel(engine: String?): String = when (engine) {
        null -> context.getString(
            R.string.text_explorer_pdf_searchable_engine_auto,
            ExplorerPdfSearchablePlan.automaticEngine(engines)?.let(ExplorerPdfSearchablePlan::engineName).orEmpty(),
        )
        else -> ExplorerPdfSearchablePlan.engineName(engine)
    }

    private fun submit(binding: DialogExplorerPdfSearchableBinding, directory: File) {
        if (stage != Stage.FORM) return
        binding.pdfSearchableNameLayout.error = null
        binding.pdfSearchablePagesLayout.error = null
        binding.pdfSearchableDpiLayout.error = null
        val name = when (val check = ExplorerPdfSearchablePlan.checkOutputName(binding.pdfSearchableName.text?.toString().orEmpty(), source.name) { File(directory, it).exists() }) {
            is NameCheck.Valid -> check.fileName
            NameCheck.Invalid.BLANK -> null.also { binding.pdfSearchableNameLayout.error = context.getString(R.string.text_explorer_pdf_searchable_name_blank) }
            NameCheck.Invalid.BAD_CHARACTER, NameCheck.Invalid.TOO_LONG -> null.also { binding.pdfSearchableNameLayout.error = context.getString(R.string.text_explorer_pdf_searchable_name_invalid) }
            NameCheck.Invalid.SAME_AS_SOURCE -> null.also { binding.pdfSearchableNameLayout.error = context.getString(R.string.text_explorer_pdf_searchable_name_same) }
            NameCheck.Invalid.EXISTS -> null.also { binding.pdfSearchableNameLayout.error = context.getString(R.string.text_explorer_pdf_searchable_name_exists) }
        }
        val pages = when (val check = ExplorerPdfSearchablePlan.checkPages(binding.pdfSearchablePages.text?.toString().orEmpty())) {
            is PagesCheck.Valid -> check
            PagesCheck.Invalid -> null.also { binding.pdfSearchablePagesLayout.error = context.getString(R.string.text_explorer_pdf_searchable_pages_invalid) }
        }
        val dpi = ExplorerPdfSearchablePlan.checkDpi(binding.pdfSearchableDpi.text?.toString().orEmpty())
        if (dpi == null) binding.pdfSearchableDpiLayout.error = context.getString(R.string.text_explorer_pdf_searchable_dpi_invalid)
        if (pages == null || dpi == null) setAdvancedShown(binding, true)
        if (name == null || pages == null || dpi == null) return
        val ocrOptions = engine?.let { JsonObject().apply { addProperty(OCR_OPTION_ENGINE, it) } }
        start(File(directory, name), PdfSearchableOptions(pages.range, binding.pdfSearchableForce.isChecked, dpi, ocrOptions, null))
    }

    private fun start(target: File, options: PdfSearchableOptions) {
        stage = Stage.RUNNING
        val service = PdfService(applicationContext, { it })
        val sink = PdfProgressSink { value -> scope.launch { show(ExplorerPdfSearchablePlan.stepOf(value)) } }
        val current = ExplorerPdfSearchablePlan.Run(target) {
            withContext(Dispatchers.IO) { service.makeSearchable(null, source, null, options, target, sink) }
        }
        run = current
        progress = MaterialDialog.Builder(context)
            .title(R.string.text_explorer_pdf_searchable)
            .content(R.string.text_explorer_pdf_searchable_preparing)
            .progress(false, PROGRESS_MAX, false)
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_caution)
            .onNegative { dialog, _ -> dialog.dismiss() }
            .widgetThemeColor()
            .cancelable(true)
            .canceledOnTouchOutside(false)
            // D67: closing the progress cancels the run and deletes the unfinished output. zh-CN: D67: 关闭进度即取消运行并删除未完成的输出.
            .dismissListener { if (stage == Stage.RUNNING) close() }
            .showAdaptive()
            .also { it.applyProgressThemeColorTintLists() }
            .also(ExplorerDialogWidth::apply)
        form?.dismiss()
        form = null
        job = scope.launch {
            try {
                val result = current.execute()
                stage = Stage.ENDED
                notifyCreated(target)
                progress?.dismiss()
                showResult(target, result)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(TAG, "Make searchable PDF failed for ${source.path}", t)
                stage = Stage.ENDED
                progress?.dismiss()
                showFailure(t)
            } finally {
                withContext(NonCancellable) { service.close() }
            }
        }
    }

    private fun show(step: Step) {
        val dialog = progress ?: return
        if (stage != Stage.RUNNING) return
        when (step) {
            is Step.Recognizing -> {
                dialog.setContent(context.getString(R.string.text_explorer_pdf_searchable_recognizing, (step.current + 1).coerceAtMost(step.total), step.total))
                dialog.setProgress(if (step.total <= 0) 0 else step.current * PROGRESS_MAX / step.total)
            }
            is Step.Writing -> {
                dialog.setContent(R.string.text_explorer_pdf_searchable_writing)
                dialog.setProgress(step.percent * PROGRESS_MAX / 100)
            }
        }
    }

    private fun showResult(target: File, result: Map<String, Any?>) {
        if (stage == Stage.CLOSED) return
        fun int(key: String) = (result[key] as? Number)?.toInt() ?: 0
        val recognized = int("ocrPages")
        val view = column()
        val table = TableLayout(context).apply { setShrinkAllColumns(false); setColumnShrinkable(1, true); setColumnStretchable(1, true) }
        facts(
            table,
            listOf(
                context.getString(R.string.text_explorer_pdf_searchable_output) to target.name,
                context.getString(R.string.text_explorer_pdf_searchable_location) to target.parent.orEmpty(),
                context.getString(R.string.text_explorer_pdf_searchable_recognized_pages) to recognized.toString(),
                context.getString(R.string.text_explorer_pdf_searchable_skipped_pages) to int("skippedPages").toString(),
                context.getString(R.string.text_explorer_pdf_searchable_lines) to int("lines").toString(),
                context.getString(R.string.text_explorer_pdf_searchable_size) to Formatter.formatFileSize(context, (result["sizeBytes"] as? Number)?.toLong() ?: target.length()),
            ),
        )
        view.addView(table)
        if (recognized == 0) {
            view.addView(TextView(context).apply {
                text = context.getString(R.string.text_explorer_pdf_searchable_nothing_recognized)
                setTextColor(context.getColor(R.color.text_color_secondary))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setLineSpacing(dp(2).toFloat(), 1f)
                setPadding(0, dp(12), 0, 0)
            })
        }
        MaterialDialog.Builder(context)
            .title(R.string.text_explorer_pdf_searchable_done)
            .customView(view, true)
            .negativeText(R.string.dialog_button_close)
            .negativeColorRes(R.color.dialog_button_default)
            .positiveText(R.string.text_open)
            .positiveColorRes(R.color.dialog_button_attraction)
            .onPositive { _, _ -> open(target) }
            .widgetThemeColor()
            .dismissListener { close() }
            .showAdaptive()
            .also(ExplorerDialogWidth::apply)
    }

    private fun showFailure(error: Throwable) {
        if (stage == Stage.CLOSED) return
        when (ExplorerPdfSearchablePlan.failureOf(error)) {
            ExplorerPdfSearchablePlan.Failure.NO_ENGINE -> {
                close()
                showNoEngine(context)
            }
            ExplorerPdfSearchablePlan.Failure.ENCRYPTED -> failure(context.getString(R.string.text_explorer_pdf_searchable_encrypted))
            ExplorerPdfSearchablePlan.Failure.OTHER -> failure((error as? PdfPluginException)?.error?.message ?: error.message ?: error.toString())
        }
    }

    private fun failure(message: String) {
        MaterialDialog.Builder(context)
            .title(R.string.text_explorer_pdf_searchable_failed)
            .content(message)
            .positiveText(R.string.dialog_button_close)
            .widgetThemeColor()
            .dismissListener { close() }
            .showAdaptive()
            .apply { makeTextCopyable(contentView) }
    }

    /** Opens [target] in the viewer of the official PDF plugin. zh-CN: 用官方 PDF 插件的查看器打开 [target]. */
    private fun open(target: File) {
        runCatching {
            val uri = IntentUtils.getUriOfFile(context, target.path, AppFileProvider.AUTHORITY)
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, PDF_MIME_TYPE)
                .setPackage(PdfIds.OFFICIAL_PACKAGE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .apply { clipData = ClipData.newRawUri(target.name, uri) }
                .startSafely(context)
        }.onFailure { Log.w(TAG, "Cannot open ${target.path}", it) }
    }

    private fun notifyCreated(file: File) {
        runCatching { Explorers.workspace().notifyItemCreated(ExplorerFileItem(file, ExplorerDirPage(file.parentFile, null))) }
    }

    /** Ends the command: cancels a running job, which deletes the unfinished output ([ExplorerPdfSearchablePlan.Run]). zh-CN: 结束命令. */
    private fun close() {
        if (stage == Stage.CLOSED) return
        stage = Stage.CLOSED
        owner?.lifecycle?.removeObserver(lifecycle)
        scope.cancel()
        // The run may still be leaving the plugin call; its own cleanup deletes the output too.
        // zh-CN: 运行可能仍在退出插件调用; 它自己的清理也会删除输出.
        run?.discard()
        showing.set(false)
        runCatching { form?.dismiss() }
        runCatching { progress?.dismiss() }
        form = null
        progress = null
    }

    private fun column() = android.widget.LinearLayout(context).apply { orientation = android.widget.LinearLayout.VERTICAL }

    private fun dp(value: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), context.resources.displayMetrics).toInt()

    /** Label / value rows, the labels in one column (a key-value block). zh-CN: "标签 / 值" 行, 标签占一列 (键值信息块). */
    private fun facts(table: TableLayout, rows: List<Pair<CharSequence, CharSequence>>) {
        table.removeAllViews()
        rows.forEach { (label, value) ->
            table.addView(TableRow(context).apply {
                setPadding(0, dp(5), 0, dp(5))
                addView(TextView(context).apply {
                    text = label
                    setTextColor(context.getColor(R.color.text_color_secondary))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setPadding(0, 0, dp(16), 0)
                })
                addView(TextView(context).apply {
                    text = value
                    setTextColor(context.getColor(R.color.text_color_primary))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setLineSpacing(dp(2).toFloat(), 1f)
                })
            })
        }
    }

    companion object {

        private const val TAG = "ExplorerPdfSearchable"
        private const val PDF_MIME_TYPE = "application/pdf"
        private const val PROGRESS_MAX = 1000
        private const val ARROW_COLLAPSED = 90f
        private const val ARROW_EXPANDED = 270f

        /** The `ocrOptions` key that names the engine (`PaddleOcrOptionExtraKeys.ENGINE`). zh-CN: 指定引擎的 `ocrOptions` 键. */
        private const val OCR_OPTION_ENGINE = "engine"

        /** One command at a time: a second tap while one runs does nothing. zh-CN: 同一时间只运行一个命令. */
        private val showing = AtomicBoolean(false)

        /**
         * Starts the command for [source] from the file menu: the form when an OCR engine is installed, else the guide
         * to Plugin Center (D67).
         * zh-CN: 从文件菜单启动 [source] 的命令: 已安装 OCR 引擎时为表单, 否则为去插件中心的引导 (D67).
         */
        @JvmStatic
        fun show(context: Context, source: File) {
            val engines = OcrPluginHost.availableEngines(context.applicationContext)
            when (ExplorerPdfSearchablePlan.entry(engines)) {
                ExplorerPdfSearchablePlan.Entry.NO_ENGINE -> showNoEngine(context)
                ExplorerPdfSearchablePlan.Entry.FORM -> {
                    if (!showing.compareAndSet(false, true)) return
                    try {
                        ExplorerPdfSearchableUi(context, source, engines).showForm()
                    } catch (e: RuntimeException) {
                        showing.set(false)
                        throw e
                    }
                }
            }
        }

        private fun showNoEngine(context: Context) {
            MaterialDialog.Builder(context)
                .title(R.string.text_explorer_pdf_searchable)
                .content(R.string.text_explorer_pdf_searchable_no_engine)
                .negativeText(R.string.dialog_button_cancel)
                .negativeColorRes(R.color.dialog_button_default)
                .positiveText(R.string.text_plugin_center)
                .positiveColorRes(R.color.dialog_button_attraction)
                .widgetThemeColor()
                .onPositive { _, _ -> PluginCenterActivity.launch(context, PluginIndexSource.OFFICIAL, OCR_QUERY) }
                .showAdaptive()
        }

        /** The Plugin Center search that lists the OCR plugins. zh-CN: 列出 OCR 插件的插件中心搜索词. */
        private const val OCR_QUERY = "OCR"
    }
}
