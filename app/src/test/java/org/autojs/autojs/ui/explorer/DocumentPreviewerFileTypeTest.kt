package org.autojs.autojs.ui.explorer

import org.autojs.autojs.util.FileUtils
import org.autojs.autojs6.R
import org.autojs.plugin.pdf.api.PdfIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DocumentPreviewerFileTypeTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun markdownAliasesArePreviewableAsMarkdown() {
        val aliases = listOf(
            "md",
            "markdown",
            "mdown",
            "mkd",
            "mkdn",
            "mdwn",
            "mdtext",
            "mdtxt",
            "rmd",
            "qmd",
        )

        aliases.forEach { extension ->
            val type = determine("sample.$extension", "# Preview\n\nMarkdown content.")

            assertTrue("$extension should be previewable", type.isPreviewable())
            assertSame(
                "$extension should target the Markdown Previewer",
                FileUtils.PreviewerType.MARKDOWN,
                type.previewerType,
            )
        }
    }

    @Test
    fun htmlWhitelistIsPreviewableAsHtml() {
        val extensions = listOf("html", "htm", "shtm", "shtml", "xht", "xhtml")

        extensions.forEach { extension ->
            val type = determine("sample.$extension", "<!doctype html><title>Preview</title>")

            assertTrue("$extension should be previewable", type.isPreviewable())
            assertSame(
                "$extension should target the HTML Previewer",
                FileUtils.PreviewerType.HTML,
                type.previewerType,
            )
        }
    }

    @Test
    fun epubIsPreviewableAsEpubByExtensionRegardlessOfContent() {
        val zipLike = temporaryFolder.newFile("novel.epub")
        zipLike.writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04) + "mimetypeapplication/epub+zip".toByteArray(Charsets.US_ASCII))
        val plain = determine("notes.EPUB", "not a zip at all")

        listOf(FileUtils.TYPE.determineBy(zipLike), plain).forEach { type ->
            assertSame(FileUtils.TYPE.EPUB, type)
            assertTrue("epub should be previewable", type.isPreviewable())
            assertSame(FileUtils.PreviewerType.EPUB, type.previewerType)
            assertFalse("epub is a binary container", type.isTextEditable())
        }
        assertSame(ExplorerPrimaryAction.DOCUMENT_PREVIEWER, ExplorerPrimaryActionResolver.resolve(plain))
    }

    @Test
    fun spreadsheetsArePreviewableAsSheetByExtension() {
        val expected = linkedMapOf(
            "table.csv" to FileUtils.TYPE.CSV,
            "table.TSV" to FileUtils.TYPE.TSV,
            "book.xls" to FileUtils.TYPE.XLS,
            "book.Xlsx" to FileUtils.TYPE.XLSX,
            "book.xlsm" to FileUtils.TYPE.XLSM,
        )

        expected.forEach { (name, expectedType) ->
            val type = determine(name, "a,b\n1,2\n")

            assertSame(expectedType, type)
            assertTrue("$name should be previewable", type.isPreviewable())
            assertSame("$name should target the spreadsheet viewer", FileUtils.PreviewerType.SHEET, type.previewerType)
            assertSame(ExplorerPrimaryAction.DOCUMENT_PREVIEWER, ExplorerPrimaryActionResolver.resolve(type))
            assertTrue(ExplorerDocumentPreviewerPluginUi.launchesDirectly(type.previewerType))
        }
        // ods is previewable since 3-Tally Sheet 1.1.0 (plugin roadmap P7.5); a 1.0.0 plugin is checked when the viewer starts.
        val ods = determine("book.ods", "not a zip")
        assertSame(FileUtils.TYPE.ODS, ods)
        assertTrue("ods should be previewable", ods.isPreviewable())
        assertSame(FileUtils.PreviewerType.SHEET, ods.previewerType)
        assertSame(ExplorerPrimaryAction.DOCUMENT_PREVIEWER, ExplorerPrimaryActionResolver.resolve(ods))
    }

    @Test
    fun odsOpensWithOtherAppsUntilThePluginDeclaresIt() {
        assertTrue(ExplorerDocumentPreviewerPluginUi.opensWithOtherApps(FileUtils.TYPE.ODS, odsDeclared = false))
        assertFalse(ExplorerDocumentPreviewerPluginUi.opensWithOtherApps(FileUtils.TYPE.ODS, odsDeclared = true))
        assertFalse(ExplorerDocumentPreviewerPluginUi.opensWithOtherApps(FileUtils.TYPE.XLSX, odsDeclared = false))
        assertFalse(ExplorerDocumentPreviewerPluginUi.opensWithOtherApps(FileUtils.TYPE.CSV, odsDeclared = false))
    }

    @Test
    fun spreadsheetViewerIsStartedWithTheMimeTypeOfTheRoadmap() {
        assertEquals("text/csv", ExplorerDocumentPreviewerPluginUi.sheetMimeType(FileUtils.TYPE.CSV))
        assertEquals("text/tab-separated-values", ExplorerDocumentPreviewerPluginUi.sheetMimeType(FileUtils.TYPE.TSV))
        assertEquals("application/vnd.ms-excel", ExplorerDocumentPreviewerPluginUi.sheetMimeType(FileUtils.TYPE.XLS))
        assertEquals(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            ExplorerDocumentPreviewerPluginUi.sheetMimeType(FileUtils.TYPE.XLSX),
        )
        // Lower case, as the plugin manifest declares it (plugin roadmap D51).
        assertEquals("application/vnd.ms-excel.sheet.macroenabled.12", ExplorerDocumentPreviewerPluginUi.sheetMimeType(FileUtils.TYPE.XLSM))
        assertEquals("application/vnd.oasis.opendocument.spreadsheet", ExplorerDocumentPreviewerPluginUi.sheetMimeType(FileUtils.TYPE.ODS))
    }

    @Test
    fun onlySpreadsheetsStartTheirViewerDirectly() {
        assertFalse(ExplorerDocumentPreviewerPluginUi.launchesDirectly(FileUtils.PreviewerType.EPUB))
        assertFalse(ExplorerDocumentPreviewerPluginUi.launchesDirectly(FileUtils.PreviewerType.HTML))
        assertFalse(ExplorerDocumentPreviewerPluginUi.launchesDirectly(FileUtils.PreviewerType.MARKDOWN))
        assertFalse(ExplorerDocumentPreviewerPluginUi.launchesDirectly(FileUtils.PreviewerType.PDF))
        assertFalse(ExplorerDocumentPreviewerPluginUi.launchesDirectly(null))
    }

    @Test
    fun archiveCopiesAreGrantedReadAccessOnly() {
        val read = 0x00000001 // Intent.FLAG_GRANT_READ_URI_PERMISSION
        val write = 0x00000002 // Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        assertEquals(read, ExplorerDocumentPreviewerPluginUi.viewerGrantFlags(readOnly = true))
        assertEquals(read or write, ExplorerDocumentPreviewerPluginUi.viewerGrantFlags(readOnly = false))
    }

    @Test
    fun pdfIsPreviewableAsPdfByExtensionRegardlessOfContent() {
        val pdf = temporaryFolder.newFile("report.pdf")
        pdf.writeBytes("%PDF-1.7".toByteArray(Charsets.US_ASCII) + byteArrayOf(0x0A, 0x25, 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), 0x0A))
        val plain = determine("scan.PDF", "not a pdf at all")

        listOf(FileUtils.TYPE.determineBy(pdf), plain).forEach { type ->
            assertSame(FileUtils.TYPE.PDF, type)
            assertTrue("pdf should be previewable", type.isPreviewable())
            assertSame(FileUtils.PreviewerType.PDF, type.previewerType)
            assertFalse("pdf is a binary document", type.isTextEditable())
            assertFalse("pdf opens in the viewer, not an external editor", type.isExternalEditable())
            assertSame(ExplorerPrimaryAction.DOCUMENT_PREVIEWER, ExplorerPrimaryActionResolver.resolve(type))
        }
    }

    @Test
    fun pdfPreviewerSpecPointsToThreePaperPdf() {
        val spec = requireNotNull(ExplorerDocumentPreviewerPluginUi.specFor(FileUtils.TYPE.PDF))

        assertEquals("io.github.supermonster003.autojs6.plugin.three.paper.pdf", spec.packageName)
        assertEquals(PdfIds.OFFICIAL_PACKAGE, spec.packageName)
        assertEquals(R.string.plugin_three_paper_pdf_name, spec.nameRes)
        assertEquals("application/pdf", spec.mimeType)
    }

    @Test
    fun previewerSpecsKeepOtherTypesAndNull() {
        assertEquals(
            "io.github.supermonster003.autojs6.plugin.three.folio.epub",
            ExplorerDocumentPreviewerPluginUi.specFor(FileUtils.TYPE.EPUB)?.packageName,
        )
        assertEquals("text/html", ExplorerDocumentPreviewerPluginUi.specFor(FileUtils.TYPE.HTML)?.mimeType)
        assertEquals("text/markdown", ExplorerDocumentPreviewerPluginUi.specFor(FileUtils.TYPE.MARKDOWN)?.mimeType)
        assertEquals("text/tab-separated-values", ExplorerDocumentPreviewerPluginUi.specFor(FileUtils.TYPE.TSV)?.mimeType)
        assertNull(ExplorerDocumentPreviewerPluginUi.specFor(FileUtils.TYPE.TEXT))
        FileUtils.TYPE.entries.filter { it.previewerType != null }.forEach { type ->
            assertTrue("$type needs a previewer spec", ExplorerDocumentPreviewerPluginUi.specFor(type) != null)
        }
    }

    @Test
    fun missingPdfPluginFallsBackToGuidance() {
        // A click on a .pdf without the plugin shows the guide dialog (Plugin Center searches the spec package,
        // "open by other apps" uses the spec MIME type) instead of launching anything.
        assertSame(
            ExplorerDocumentPreviewerAvailability.MISSING,
            ExplorerDocumentPreviewerAvailabilityPolicy.resolve(installed = false, enabled = false, authorized = false),
        )
        assertSame(
            ExplorerDocumentPreviewerAvailability.DISABLED,
            ExplorerDocumentPreviewerAvailabilityPolicy.resolve(installed = true, enabled = false, authorized = true),
        )
        assertSame(
            ExplorerDocumentPreviewerAvailability.UNAUTHORIZED,
            ExplorerDocumentPreviewerAvailabilityPolicy.resolve(installed = true, enabled = true, authorized = false),
        )
        assertSame(
            ExplorerDocumentPreviewerAvailability.UNAVAILABLE,
            ExplorerDocumentPreviewerAvailabilityPolicy.resolve(installed = true, enabled = true, authorized = true),
        )
    }

    @Test
    fun archiveDocumentLimitIsPerPreviewerType() {
        assertEquals(256L * 1024L * 1024L, ExplorerDocumentPreviewerPluginUi.maximumArchiveDocumentBytes(FileUtils.PreviewerType.SHEET))
        assertEquals(256L * 1024L * 1024L, ExplorerDocumentPreviewerPluginUi.maximumArchiveDocumentBytes(FileUtils.PreviewerType.EPUB))
        assertEquals(512L * 1024L * 1024L, ExplorerDocumentPreviewerPluginUi.maximumArchiveDocumentBytes(FileUtils.PreviewerType.PDF))
        assertEquals(8L * 1024L * 1024L, ExplorerDocumentPreviewerPluginUi.maximumArchiveDocumentBytes(FileUtils.PreviewerType.HTML))
        assertEquals(8L * 1024L * 1024L, ExplorerDocumentPreviewerPluginUi.maximumArchiveDocumentBytes(FileUtils.PreviewerType.MARKDOWN))
        assertEquals(8L * 1024L * 1024L, ExplorerDocumentPreviewerPluginUi.maximumArchiveDocumentBytes(null))
    }

    @Test
    fun encapsulatedExecutableAndDataFormatsAreNotPreviewable() {
        val excluded = mapOf(
            "sample.mht" to FileUtils.TYPE.MHT,
            "sample.mhtml" to FileUtils.TYPE.HMTML,
            "sample.hta" to FileUtils.TYPE.HTA,
            "sample.json" to FileUtils.TYPE.JSON,
        )

        excluded.forEach { (name, expectedType) ->
            val type = determine(name, "{}")

            assertSame(expectedType, type)
            assertFalse("$name must not be document-previewable", type.isPreviewable())
            assertSame(null, type.previewerType)
        }
    }

    @Test
    fun segaHeaderWinsOverMarkdownExtensionAndDisablesPreviewerEntry() {
        val file = temporaryFolder.newFile("game.md")
        val bytes = ByteArray(512)
        "SEGA".toByteArray(Charsets.US_ASCII).copyInto(bytes)
        file.writeBytes(bytes)

        val type = FileUtils.TYPE.determineBy(file)

        assertSame(FileUtils.TYPE.SEGA_MD, type)
        assertFalse(type.isPreviewable())
        assertSame(null, type.previewerType)
    }

    private fun determine(name: String, content: String): FileUtils.TYPE {
        val file = temporaryFolder.newFile(name)
        file.writeText(content)
        return FileUtils.TYPE.determineBy(file)
    }
}
