package org.autojs.autojs.ui.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The text fields of the file manager dialogs follow the theme color (3-Paper PDF appendix D Q327 (a)): the dialog
 * layouts `dialog_explorer_*.xml` of the host use [ThemeColorTextInputLayout][org.autojs.autojs.theme.widget.ThemeColorTextInputLayout]
 * like the other host forms, never the plain Material `TextInputLayout`, whose label, underline and caret keep the
 * static colors of the theme. The form "Make searchable PDF" has its four fields so. The colors themselves are checked
 * on a device by `ExplorerPdfSearchableFormTintDeviceTest`.
 *
 * zh-CN: 文件管理器对话框的输入框跟随主题色 (3-Paper PDF 附录 D Q327 (a)): 宿主的对话框布局 `dialog_explorer_*.xml` 与宿主其他表单一样使用
 * [ThemeColorTextInputLayout][org.autojs.autojs.theme.widget.ThemeColorTextInputLayout], 不用普通的 Material `TextInputLayout`
 * (其标签, 下划线与光标保持主题里的固定颜色). 表单 "生成可搜索 PDF" 的 4 个输入框都是如此. 颜色本身由设备测试
 * `ExplorerPdfSearchableFormTintDeviceTest` 检查.
 */
class ExplorerDialogLayoutThemeColorTest {

    private val layouts = File("src/app/res/layout")

    private fun elements(file: File): List<Element> {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val all = factory.newDocumentBuilder().parse(file).getElementsByTagName("*")
        return (0 until all.length).map { all.item(it) as Element }
    }

    private fun Element.id(): String = getAttributeNS(ANDROID, "id").removePrefix("@+id/").removePrefix("@id/")

    @Test
    fun theExplorerDialogsUseOnlyThemeColorTextFields() {
        val dialogs = layouts.listFiles { file -> file.name.startsWith("dialog_explorer_") && file.name.endsWith(".xml") }.orEmpty().sortedBy { it.name }
        assertTrue("no explorer dialog layout found in ${layouts.absolutePath}", dialogs.isNotEmpty())
        val plain = dialogs.flatMap { file -> elements(file).filter { it.tagName == PLAIN }.map { "${file.name}: ${it.id()}" } }
        assertEquals("plain TextInputLayout in explorer dialogs", emptyList<String>(), plain)
    }

    @Test
    fun theSearchablePdfFormHasFourThemeColorFields() {
        val fields = elements(File(layouts, "dialog_explorer_pdf_searchable.xml")).filter { it.tagName == THEMED }.map { it.id() }
        assertEquals(
            listOf("pdf_searchable_password_layout", "pdf_searchable_name_layout", "pdf_searchable_pages_layout", "pdf_searchable_dpi_layout"),
            fields,
        )
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
        const val PLAIN = "com.google.android.material.textfield.TextInputLayout"
        const val THEMED = "org.autojs.autojs.theme.widget.ThemeColorTextInputLayout"
    }
}
