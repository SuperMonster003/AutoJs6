package org.autojs.autojs.ui.explorer

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.plugin.center.PluginCenterActivity
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs.core.plugin.xlsx.XlsxOdsSupport
import org.autojs.autojs.external.fileprovider.AppFileProvider
import org.autojs.autojs.model.explorer.ExplorerItem
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.FileUtils
import org.autojs.autojs.util.IntentUtils
import org.autojs.autojs.util.IntentUtils.ToastExceptionHolder
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs6.R
import org.autojs.plugin.pdf.api.PdfIds
import org.autojs.plugin.xlsx.api.XlsxIds
import java.util.concurrent.atomic.AtomicBoolean

internal object ExplorerDocumentPreviewerPluginUi {

    private val dialogShowing = AtomicBoolean(false)

    fun showUnavailableDialog(context: Context, item: ExplorerItem) {
        val spec = specFor(item) ?: return
        if (!dialogShowing.compareAndSet(false, true)) return
        val applicationInfo = findApplicationInfo(context, spec.packageName)
        val displayName = applicationInfo
            ?.runCatching { loadLabel(context.packageManager).toString() }
            ?.getOrNull()
            ?.takeIf(String::isNotBlank)
            ?: context.getString(spec.nameRes)
        val content = when (availabilityOf(context, spec.packageName, applicationInfo)) {
            ExplorerDocumentPreviewerAvailability.MISSING -> context.getString(
                R.string.error_plugin_not_found_in_installed_apps,
                displayName,
            )
            ExplorerDocumentPreviewerAvailability.DISABLED -> context.getString(
                R.string.error_plugin_is_not_enabled_in_plugin_center,
                displayName,
            )
            ExplorerDocumentPreviewerAvailability.UNAUTHORIZED -> context.getString(
                R.string.error_plugin_is_not_authorized_in_plugin_center,
                displayName,
            )
            ExplorerDocumentPreviewerAvailability.UNAVAILABLE -> context.getString(
                R.string.hint_plugin_upgrade_required_due_to_protocol_mismatch,
            )
        }
        try {
            MaterialDialog.Builder(context)
                .title(displayName)
                .content(content)
                .negativeText(R.string.dialog_button_cancel)
                .negativeColorRes(R.color.dialog_button_default)
                .neutralText(R.string.text_open_by_other_apps)
                .neutralColorRes(R.color.dialog_button_hint)
                .positiveText(R.string.text_plugin_center)
                .positiveColorRes(R.color.dialog_button_attraction)
                .widgetThemeColor()
                .onNeutral { _, _ -> openWithOtherApps(context, item, spec.mimeType) }
                .onPositive { _, _ ->
                    PluginCenterActivity.launch(
                        context = context,
                        sourceScope = PluginIndexSource.OFFICIAL,
                        initialQuery = spec.packageName,
                    )
                }
                .dismissListener { dialogShowing.set(false) }
                .show()
        } catch (error: RuntimeException) {
            dialogShowing.set(false)
            throw error
        }
    }

    /**
     * Whether the host starts the previewer of [item] by itself instead of through an Explorer Action: the viewer of 3-Tally
     * Sheet for spreadsheets (roadmap D40 of the plugin).
     * zh-CN: [item] 的预览器是否由宿主直接启动而不经 Explorer Action: 表格由 3-Tally Sheet 的查看器打开 (插件路线图 D40).
     */
    fun launchesDirectly(item: ExplorerItem): Boolean = launchesDirectly(item.type.previewerType)

    internal fun launchesDirectly(previewerType: FileUtils.PreviewerType?): Boolean =
        previewerType == FileUtils.PreviewerType.SHEET

    /**
     * Starts the previewer of [item] that the host starts by itself ([launchesDirectly]) and answers whether it started;
     * false (missing, off, unauthorized, or a plugin without the viewer) leaves the guidance to [showUnavailableDialog].
     * The viewer gets the content URI with read access, plus write access unless [readOnly] (a copy taken out of an archive),
     * so its editor can save the file in place (roadmap D39 of the plugin). An ods file goes to "open by other apps" instead
     * while the plugin does not serve ods ([XlsxOdsSupport], plugin 1.0.0; roadmap P7.5 of the plugin) and the answer is true.
     * zh-CN: 启动 [item] 的由宿主直接启动的预览器 ([launchesDirectly]), 返回是否已启动; 返回 false (未安装, 已关闭, 未授权, 或插件没有该查看器)
     * 时由 [showUnavailableDialog] 引导. 查看器获得 content URI 的读权限, 不是 [readOnly] (从压缩包取出的副本) 时另有写权限, 以便编辑器原位保存
     * (插件路线图 D39). 插件不支持 ods 时 ([XlsxOdsSupport], 插件 1.0.0; 插件路线图 P7.5), ods 文件改走 "用其他应用打开", 并返回 true.
     */
    fun launchDirectly(context: Context, item: ExplorerItem, readOnly: Boolean): Boolean {
        if (!launchesDirectly(item)) return false
        val spec = specFor(item) ?: return false
        val applicationInfo = findApplicationInfo(context, spec.packageName) ?: return false
        if (availabilityOf(context, spec.packageName, applicationInfo) != ExplorerDocumentPreviewerAvailability.UNAVAILABLE) {
            return false
        }
        if (opensWithOtherApps(item.type, XlsxOdsSupport.declared(context, spec.packageName))) {
            return openWithOtherApps(context, item, spec.mimeType)
        }
        return runCatching {
            val uri = IntentUtils.getUriOfFile(context, item.path, AppFileProvider.AUTHORITY)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, spec.mimeType)
                setPackage(spec.packageName)
                clipData = ClipData.newRawUri(item.name, uri)
                addFlags(viewerGrantFlags(readOnly))
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) == null) return false
            context.startActivity(intent)
        }.onFailure { error ->
            Log.w(LOG_TAG, "Failed to start the previewer of ${spec.packageName}", error)
        }.isSuccess
    }

    /**
     * Whether a file of [type] skips the viewer for "open by other apps": an ods file while the plugin does not serve ods.
     * zh-CN: [type] 类型的文件是否跳过查看器改为 "用其他应用打开": 插件不支持 ods 时的 ods 文件.
     */
    internal fun opensWithOtherApps(type: FileUtils.TYPE, odsDeclared: Boolean): Boolean =
        type == FileUtils.TYPE.ODS && !odsDeclared

    internal fun viewerGrantFlags(readOnly: Boolean): Int = when {
        readOnly -> Intent.FLAG_GRANT_READ_URI_PERMISSION
        else -> Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }

    /**
     * Per-type limit for opening a document straight out of an archive: EPUB books are large containers, the
     * spreadsheet viewer reads large csv files and workbooks in a streaming way, and PDF files are often scanned pages.
     * zh-CN: 直接从压缩包打开文档时的分类型上限: EPUB 图书是大型容器, 表格查看器以流式读取大型 csv 与工作簿, PDF 文件常是扫描页.
     */
    fun maximumArchiveDocumentBytes(previewerType: FileUtils.PreviewerType?): Long = when (previewerType) {
        FileUtils.PreviewerType.EPUB -> MAX_ARCHIVE_EPUB_BYTES
        FileUtils.PreviewerType.SHEET -> MAX_ARCHIVE_SHEET_BYTES
        FileUtils.PreviewerType.PDF -> MAX_ARCHIVE_PDF_BYTES
        FileUtils.PreviewerType.HTML, FileUtils.PreviewerType.MARKDOWN, null -> MAX_ARCHIVE_DOCUMENT_BYTES
    }

    /**
     * The MIME type a spreadsheet of [type] is sent with, the types the viewer of 3-Tally Sheet filters on (roadmap 5.5 of
     * the plugin; the script constants of `mime` hold the same types); xlsm goes in lower case because intent filters compare
     * types case-sensitively (roadmap D51).
     * zh-CN: [type] 表格发送时的 MIME 类型, 即 3-Tally Sheet 查看器过滤的类型 (插件路线图 5.5 节; 脚本 `mime` 的常量与之相同); xlsm 用小写, 因为
     * intent filter 区分大小写比较类型 (路线图 D51).
     */
    internal fun sheetMimeType(type: FileUtils.TYPE): String = when (type) {
        FileUtils.TYPE.TSV -> MIME_TSV
        FileUtils.TYPE.XLS -> MIME_XLS
        FileUtils.TYPE.XLSX -> MIME_XLSX
        FileUtils.TYPE.XLSM -> MIME_XLSM
        FileUtils.TYPE.ODS -> XlsxOdsSupport.MIME_ODS
        else -> MIME_CSV
    }

    private fun availabilityOf(
        context: Context,
        packageName: String,
        applicationInfo: ApplicationInfo?,
    ): ExplorerDocumentPreviewerAvailability = ExplorerDocumentPreviewerAvailabilityPolicy.resolve(
        installed = applicationInfo != null,
        enabled = applicationInfo?.enabled == true &&
            PluginEnableStore.isEnabled(
                context.applicationContext,
                packageName,
                true,
            ),
        authorized = applicationInfo != null &&
            PluginTrustManager.isAuthorized(context.applicationContext, packageName),
    )

    private fun specFor(item: ExplorerItem): PreviewerSpec? = specFor(item.type)

    /**
     * The official plugin, its fallback name and the MIME type of the "open by other apps" chooser for a file of [type].
     * zh-CN: [type] 类型文件对应的官方插件, 其后备名称, 以及 "用其他应用打开" 选择器使用的 MIME 类型.
     */
    internal fun specFor(type: FileUtils.TYPE): PreviewerSpec? = when (type.previewerType) {
        FileUtils.PreviewerType.HTML -> PreviewerSpec(
            packageName = HTML_PREVIEWER_PACKAGE,
            nameRes = R.string.plugin_html_previewer_name,
            mimeType = MIME_HTML,
        )
        FileUtils.PreviewerType.MARKDOWN -> PreviewerSpec(
            packageName = MARKDOWN_PREVIEWER_PACKAGE,
            nameRes = R.string.plugin_markdown_previewer_name,
            mimeType = MIME_MARKDOWN,
        )
        FileUtils.PreviewerType.EPUB -> PreviewerSpec(
            packageName = THREE_FOLIO_EPUB_PACKAGE,
            nameRes = R.string.plugin_three_folio_epub_name,
            mimeType = MIME_EPUB,
        )
        FileUtils.PreviewerType.SHEET -> PreviewerSpec(
            packageName = THREE_TALLY_SHEET_PACKAGE,
            nameRes = R.string.plugin_three_tally_sheet_name,
            mimeType = sheetMimeType(type),
        )
        FileUtils.PreviewerType.PDF -> PreviewerSpec(
            packageName = THREE_PAPER_PDF_PACKAGE,
            nameRes = R.string.plugin_three_paper_pdf_name,
            mimeType = MIME_PDF,
        )
        null -> null
    }

    private fun openWithOtherApps(context: Context, item: ExplorerItem, mimeType: String): Boolean {
        val uri = IntentUtils.getUriOfFile(context, item.path, AppFileProvider.AUTHORITY)
        val target = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            clipData = ClipData.newRawUri(item.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(target, context.getString(R.string.text_open_by_other_apps))
            .startSafely(context, true) {
                ToastExceptionHolder(
                    context,
                    R.string.error_no_applications_available_for_viewing_this_file,
                ).show()
            }
    }

    private fun findApplicationInfo(context: Context, packageName: String): ApplicationInfo? =
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getApplicationInfo(
                    packageName,
                    PackageManager.ApplicationInfoFlags.of(
                        PackageManager.MATCH_DISABLED_COMPONENTS.toLong(),
                    ),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getApplicationInfo(
                    packageName,
                    PackageManager.MATCH_DISABLED_COMPONENTS,
                )
            }
        }.getOrNull()

    internal data class PreviewerSpec(
        val packageName: String,
        val nameRes: Int,
        val mimeType: String,
    )

    private const val HTML_PREVIEWER_PACKAGE =
        "io.github.supermonster003.autojs6.plugin.htmlpreviewer"
    private const val MARKDOWN_PREVIEWER_PACKAGE =
        "io.github.supermonster003.autojs6.plugin.markdownpreviewer"
    private const val THREE_FOLIO_EPUB_PACKAGE =
        "io.github.supermonster003.autojs6.plugin.three.folio.epub"
    private const val THREE_TALLY_SHEET_PACKAGE = XlsxIds.DEFAULT_PACKAGE_NAME
    private const val THREE_PAPER_PDF_PACKAGE = PdfIds.OFFICIAL_PACKAGE
    private const val MIME_HTML = "text/html"
    private const val MIME_MARKDOWN = "text/markdown"
    private const val MIME_EPUB = "application/epub+zip"
    private const val MIME_CSV = "text/csv"
    private const val MIME_TSV = "text/tab-separated-values"
    private const val MIME_XLS = "application/vnd.ms-excel"
    private const val MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    private const val MIME_XLSM = "application/vnd.ms-excel.sheet.macroenabled.12"
    private const val MIME_PDF = "application/pdf"
    private const val MAX_ARCHIVE_DOCUMENT_BYTES = 8L * 1024L * 1024L
    private const val MAX_ARCHIVE_EPUB_BYTES = 256L * 1024L * 1024L
    private const val MAX_ARCHIVE_SHEET_BYTES = 256L * 1024L * 1024L
    private const val MAX_ARCHIVE_PDF_BYTES = 512L * 1024L * 1024L
    private const val LOG_TAG = "ExplorerDocPreviewer"
}

internal enum class ExplorerDocumentPreviewerAvailability {
    MISSING,
    DISABLED,
    UNAUTHORIZED,
    UNAVAILABLE,
}

internal object ExplorerDocumentPreviewerAvailabilityPolicy {

    fun resolve(
        installed: Boolean,
        enabled: Boolean,
        authorized: Boolean,
    ): ExplorerDocumentPreviewerAvailability = when {
        !installed -> ExplorerDocumentPreviewerAvailability.MISSING
        !enabled -> ExplorerDocumentPreviewerAvailability.DISABLED
        !authorized -> ExplorerDocumentPreviewerAvailability.UNAUTHORIZED
        else -> ExplorerDocumentPreviewerAvailability.UNAVAILABLE
    }
}
