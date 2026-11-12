package org.autojs.autojs.core.plugin.center

import android.widget.FrameLayout
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardAdapter
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardItem
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardLoader
import org.autojs.autojs.ui.main.ResumedMainActivity
import org.autojs.autojs6.databinding.PluginInstallWizardHeaderItemBinding
import org.autojs.autojs6.databinding.PluginInstallWizardPluginItemBinding
import org.autojs.plugin.pdf.api.PdfIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The install wizard row of 3-Paper PDF (roadmap P1.6): once the official index lists the plugin, the file manager
 * category shows it after 3-Folio EPUB, and it can be selected for installation.
 * The activity is started through [ResumedMainActivity]: `ActivityScenario` waits for an idle main thread, which a
 * software-rendered emulator may never reach while the home page animates. The views are bound on the main thread and
 * checked on the test thread.
 * zh-CN: 安装向导中的 3-Paper PDF 行 (路线图 P1.6): 官方索引列出插件后, 文件管理器分类在 3-Folio EPUB 之后显示它, 且可选中安装. Activity 经 [ResumedMainActivity] 启动: `ActivityScenario` 要等主线程空闲, 软件渲染的模拟器在主页动画期间可能永远等不到. 视图在主线程绑定, 在测试线程断言.
 */
class PluginWizardPdfDeviceTest {

    @Test
    fun theFileManagerCategoryListsThePdfPluginAfterTheEpubReader() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val activity = ResumedMainActivity.launch()
        val epub = "io.github.supermonster003.autojs6.plugin.three.folio.epub"
        val entries = listOf(PdfIds.OFFICIAL_PACKAGE, epub).map { packageName ->
            PluginIndexEntry(
                packageName = packageName, title = "", source = PluginIndexSource.OFFICIAL,
                releases = listOf(PluginIndexRelease(versionName = "1.0.0", versionCode = 1L, apkUrl = "https://example.test/$packageName.apk")),
            )
        }
        val items = PluginInstallWizardLoader.buildItems(entries, { false }, listOf("arm64-v8a"), 4096L)
        val adapter = PluginInstallWizardAdapter(object : PluginInstallWizardAdapter.Listener {
            override fun onSelectionChanged(selectedPackageNames: Set<String>) = Unit
            override fun onDetails(item: PluginInstallWizardItem) = Unit
        })
        var headerTitle = ""
        var rowTitle = ""
        var checkboxEnabled = false
        var selected = emptySet<String>()
        try {
            instrumentation.runOnMainSync {
                adapter.submit(items)
                val parent = FrameLayout(activity)
                val header = adapter.onCreateViewHolder(parent, adapter.getItemViewType(0))
                adapter.onBindViewHolder(header, 0)
                headerTitle = PluginInstallWizardHeaderItemBinding.bind(header.itemView).pluginInstallWizardHeaderTitle.text.toString()
                val holder = adapter.onCreateViewHolder(parent, adapter.getItemViewType(2))
                adapter.onBindViewHolder(holder, 2)
                val binding = PluginInstallWizardPluginItemBinding.bind(holder.itemView)
                rowTitle = binding.pluginInstallWizardItemTitle.text.toString()
                checkboxEnabled = binding.pluginInstallWizardItemCheckbox.isEnabled
                binding.root.performClick()
                selected = adapter.selectedPackageNames
                adapter.onViewRecycled(holder)
            }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
        assertEquals(3, adapter.itemCount)
        assertEquals(1, adapter.positionOf(epub))
        assertEquals(2, adapter.positionOf(PdfIds.OFFICIAL_PACKAGE))
        assertEquals(activity.getString(PluginInstallWizardCategory.FILE_MANAGER.titleRes), headerTitle)
        assertEquals("Three Paper PDF", rowTitle)
        assertTrue(checkboxEnabled)
        assertEquals(setOf(PdfIds.OFFICIAL_PACKAGE), selected)
    }
}
