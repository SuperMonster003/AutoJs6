package org.autojs.autojs.core.plugin.pdf

import org.autojs.autojs.engine.NodeBridgePermissionManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Per-method capabilities of the `pdf` module (3-Paper PDF roadmap P1.2, Q20, D19).
 * zh-CN: `pdf` 模块按方法的能力声明 (3-Paper PDF 路线图 P1.2, Q20, D19).
 */
class PdfScriptCapabilitiesTest {

    private val files = NodeBridgePermissionManifest.FILES
    private val write = NodeBridgePermissionManifest.FILES_WRITE
    private val ui = NodeBridgePermissionManifest.UI
    private val ocr = NodeBridgePermissionManifest.OCR

    @Test
    fun theCapabilityNamesAreThoseOfTheBridgeManifest() {
        assertEquals("files", files)
        assertEquals("files.write", write)
        assertEquals("ui", ui)
        assertEquals("ocr", ocr)
        assertEquals(listOf(files, write, ui, ocr), PdfScriptCapabilities.ALL_CAPABILITIES)
    }

    @Test
    fun readingMethodsNeedFilesOnly() {
        listOf("pdf.info", "pdf.text", "pdf.outline", "pdf.search", "pdf.render", "pdf.images", "pdf.open", "pdf.isAvailable").forEach {
            assertEquals(it, listOf(files), PdfScriptCapabilities.requiredFor(it))
        }
        listOf("PdfDocument.pageCount", "PdfDocument.pageSize", "PdfDocument.render", "PdfDocument.close").forEach {
            assertEquals(it, listOf(files), PdfScriptCapabilities.requiredFor(it))
        }
    }

    @Test
    fun methodsWritingAnOutputAddFilesWrite() {
        (PdfScriptCapabilities.MODULE_WRITE_METHODS - PdfScriptCapabilities.OCR_METHODS.toSet()).forEach {
            assertEquals(it, listOf(files, write), PdfScriptCapabilities.requiredFor("pdf.$it"))
        }
        (PdfScriptCapabilities.DOCUMENT_WRITE_METHODS - PdfScriptCapabilities.OCR_METHODS.toSet()).forEach {
            assertEquals(it, listOf(files, write), PdfScriptCapabilities.requiredFor("PdfDocument.$it"))
        }
        assertTrue("save" in PdfScriptCapabilities.DOCUMENT_WRITE_METHODS)
        assertTrue("merge" in PdfScriptCapabilities.MODULE_WRITE_METHODS)
    }

    @Test
    fun theViewerAddsUi() {
        assertEquals(listOf(files, ui), PdfScriptCapabilities.requiredFor("pdf.view"))
        PdfScriptCapabilities.VIEW_SESSION_METHODS.forEach {
            assertEquals(it, listOf(files, ui), PdfScriptCapabilities.requiredFor("PdfViewSession.$it"))
        }
    }

    @Test
    fun asyncVariantsNeedTheSameCapabilities() {
        assertEquals(PdfScriptCapabilities.requiredFor("pdf.merge"), PdfScriptCapabilities.requiredFor("pdf.mergeAsync"))
        assertEquals(PdfScriptCapabilities.requiredFor("pdf.render"), PdfScriptCapabilities.requiredFor("pdf.renderAsync"))
        assertEquals(PdfScriptCapabilities.requiredFor("PdfDocument.save"), PdfScriptCapabilities.requiredFor("PdfDocument.saveAsync"))
        assertEquals(listOf(files, ocr), PdfScriptCapabilities.requiredFor("pdf.textAsync", ocr = true))
    }

    @Test
    fun textAddsOcrOnlyForTrueAndAlways() {
        assertEquals(listOf(files, ocr), PdfScriptCapabilities.requiredFor("pdf.text", ocr = true))
        assertEquals(listOf(files, ocr), PdfScriptCapabilities.requiredFor("pdf.text", ocr = "always"))
        assertEquals(listOf(files, ocr), PdfScriptCapabilities.requiredFor("PdfDocument.text", ocr = true))
        assertEquals(listOf(files), PdfScriptCapabilities.requiredFor("pdf.text", ocr = false))
        assertEquals(listOf(files), PdfScriptCapabilities.requiredFor("pdf.text", ocr = "auto"))
        assertEquals(listOf(files), PdfScriptCapabilities.requiredFor("pdf.text", ocr = null))
        assertEquals(listOf(files), PdfScriptCapabilities.requiredFor("pdf.text", ocr = 1))
        // `ocr` only concerns `text`. zh-CN: `ocr` 只作用于 `text`.
        assertEquals(listOf(files), PdfScriptCapabilities.requiredFor("pdf.search", ocr = true))
        assertTrue(PdfScriptCapabilities.wantsOcr(StringBuilder("always")))
        assertFalse(PdfScriptCapabilities.wantsOcr("ALWAYS"))
    }

    @Test
    fun theMethodsOfContractVersion2ReadFormsAndWriteTheRest() {
        // 3-Paper PDF roadmap P6.9: forms only reads; the write methods need files.write (Q20), on pdf and PdfDocument;
        // makeSearchable also runs OCR (D63).
        // zh-CN: 3-Paper PDF 路线图 P6.9: forms 只读; 写出方法需要 files.write (Q20), pdf 与 PdfDocument 相同; makeSearchable 另运行 OCR (D63).
        assertEquals(
            listOf("forms", "fillForm", "watermark", "stamp", "addTextLayer", "compress", "setInfo", "setOutline", "makeSearchable"),
            PdfScriptCapabilities.VERSION_2_METHODS,
        )
        assertEquals(listOf("makeSearchable"), PdfScriptCapabilities.OCR_METHODS)
        listOf("pdf.makeSearchable", "pdf.makeSearchableAsync", "PdfDocument.makeSearchable", "PdfDocument.makeSearchableAsync").forEach {
            assertEquals(it, listOf(files, write, ocr), PdfScriptCapabilities.requiredFor(it))
        }
        listOf("pdf.forms", "pdf.formsAsync", "PdfDocument.forms", "PdfDocument.formsAsync").forEach {
            assertEquals(it, listOf(files), PdfScriptCapabilities.requiredFor(it))
        }
        (PdfScriptCapabilities.VERSION_2_METHODS - "forms" - "makeSearchable").forEach { name ->
            listOf("pdf.$name", "pdf.${name}Async", "PdfDocument.$name", "PdfDocument.${name}Async").forEach {
                assertEquals(it, listOf(files, write), PdfScriptCapabilities.requiredFor(it))
            }
        }
        PdfScriptCapabilities.VERSION_2_METHODS.forEach { name ->
            assertTrue(name, "pdf.$name" in PdfScriptCapabilities.ALL_METHODS)
            assertTrue(name, "PdfDocument.$name" in PdfScriptCapabilities.ALL_METHODS)
        }
    }

    @Test
    fun everyListedMethodResolves() {
        assertEquals(
            PdfScriptCapabilities.MODULE_READ_METHODS.size + PdfScriptCapabilities.MODULE_WRITE_METHODS.size + 1 +
                PdfScriptCapabilities.DOCUMENT_READ_METHODS.size + PdfScriptCapabilities.DOCUMENT_WRITE_METHODS.size +
                PdfScriptCapabilities.VIEW_SESSION_METHODS.size,
            PdfScriptCapabilities.ALL_METHODS.toSet().size,
        )
        PdfScriptCapabilities.ALL_METHODS.forEach { method ->
            val capabilities = PdfScriptCapabilities.requiredFor(method)
            assertEquals(method, files, capabilities.first())
            assertTrue(method, PdfScriptCapabilities.ALL_CAPABILITIES.containsAll(capabilities))
        }
    }

    @Test
    fun unknownMethodsAreRejected() {
        listOf("pdf.print", "PdfDocument.view", "PdfViewSession.save", "epub.open", "open", "", "pdf.", "PdfDocument.Async").forEach {
            try {
                PdfScriptCapabilities.requiredFor(it)
                fail("accepted $it")
            } catch (e: IllegalArgumentException) {
                assertEquals("unknown PDF method: $it", e.message)
            }
        }
    }
}
