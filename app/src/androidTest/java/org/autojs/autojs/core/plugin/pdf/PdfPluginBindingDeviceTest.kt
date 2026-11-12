package org.autojs.autojs.core.plugin.pdf

import android.content.Context
import android.graphics.Paint
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.runtime.api.pdf.PdfService
import org.autojs.plugin.pdf.api.PdfCapabilityKeys
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import android.graphics.pdf.PdfDocument as AndroidPdfDocument

/**
 * Real cross-process binding with the installed 3-Paper PDF plugin (roadmap P1.2, run at P1.6): `pdf.isAvailable()`
 * ([PdfService.isAvailable]) answers true, the capabilities carry contract version 1, and `getInfo` of a document the
 * host opened through [PdfPluginHost.openDocument] answers the page count of a fixture this process writes. Without the
 * plugin `pdf.isAvailable()` answers false. The key values go to logcat under the tag `PaperPdfBinding`.
 *
 * The plugin's caller guard needs this host to be signed with the plugin's certificate, and the host refuses plugins
 * below its own floor of 6641 while the plugin requires 6641 (a local debug host needs `VERSION_BUILD` 6641). Run by
 * `tools/paper-pdf/device_check.py`.
 * zh-CN: 与已安装的 3-Paper PDF 插件真实跨进程绑定 (路线图 P1.2, 在 P1.6 执行): `pdf.isAvailable()` ([PdfService.isAvailable]) 为 true, 能力声明的契约版本为
 * 1, 宿主经 [PdfPluginHost.openDocument] 打开本进程写出的样例后, `getInfo` 返回其页数. 未安装插件时 `pdf.isAvailable()` 为 false. 关键值以标签
 * `PaperPdfBinding` 写入 logcat. 插件的调用方校验要求本宿主与插件使用相同证书签名; 宿主拒绝低于自身下限 6641 的插件, 插件也要求 6641 (本地 debug
 * 宿主需把 `VERSION_BUILD` 设为 6641). 由 `tools/paper-pdf/device_check.py` 运行.
 */
class PdfPluginBindingDeviceTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun getInfoAnswersThePageCountOverTheRealBinder(): Unit = runBlocking {
        assumeTrue("3-Paper PDF is not installed", isInstalled())
        val file = writeFixture(File(context.cacheDir, "pdf-binding/fixture.pdf"), PAGES)
        val service = PdfService(context, { it })
        try {
            assertTrue("pdf.isAvailable()", service.isAvailable())
            val capabilities = PdfPluginHost.getCapabilities(context)
            val contract = capabilities.getInt(PdfCapabilityKeys.CONTRACT_VERSION)
            assertEquals(PdfContract.CONTRACT_VERSION, contract)
            val info = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { source ->
                PdfPluginHost.openDocument(context, source) { putString(PdfContract.KEY_DISPLAY_NAME, file.name) }
            }.use { it.info() }
            val pageCount = info.getInt(PdfContract.KEY_PAGE_COUNT)
            Log.i(TAG, "RESULT available=true contract=$contract pageCount=$pageCount expected=$PAGES " +
                "hostVersionCode=${hostVersionCode()} requiresHostVersion=${capabilities.getLong(PdfCapabilityKeys.REQUIRES_HOST_VERSION)}")
            assertEquals(PAGES, pageCount)
        } finally {
            service.close()
            file.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun withoutThePluginIsAvailableAnswersFalse(): Unit = runBlocking {
        assumeTrue("3-Paper PDF is installed", !isInstalled())
        val service = PdfService(context, { it })
        try {
            val available = service.isAvailable()
            Log.i(TAG, "RESULT available=$available (plugin not installed)")
            assertFalse("pdf.isAvailable()", available)
        } finally {
            service.close()
        }
    }

    private fun isInstalled() =
        runCatching { context.packageManager.getApplicationInfo(PdfIds.OFFICIAL_PACKAGE, 0) }.isSuccess

    @Suppress("DEPRECATION")
    private fun hostVersionCode(): Int = context.packageManager.getPackageInfo(context.packageName, 0).versionCode

    private fun writeFixture(file: File, pages: Int): File {
        file.parentFile?.mkdirs()
        val document = AndroidPdfDocument()
        try {
            val paint = Paint().apply { textSize = 24f }
            repeat(pages) { index ->
                val page = document.startPage(AndroidPdfDocument.PageInfo.Builder(300, 400, index + 1).create())
                page.canvas.drawText("Page ${index + 1}", 40f, 60f, paint)
                document.finishPage(page)
            }
            file.outputStream().use { document.writeTo(it) }
        } finally {
            document.close()
        }
        return file
    }

    private companion object {
        const val TAG = "PaperPdfBinding"
        const val PAGES = 3
    }
}
