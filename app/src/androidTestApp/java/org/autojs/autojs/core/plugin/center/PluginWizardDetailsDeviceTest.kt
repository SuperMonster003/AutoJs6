package org.autojs.autojs.core.plugin.center

import android.widget.FrameLayout
import androidx.core.view.isVisible
import androidx.test.core.app.ActivityScenario
import com.afollestad.materialdialogs.DialogAction
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardAdapter
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardItem
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardLoader
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs6.databinding.PluginInstallWizardPluginItemBinding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginWizardDetailsDeviceTest {
    @Test
    fun installedAndInstallableIconsOpenDetailsWithoutChangingSelectionAndDescriptionsToggle() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val entries = listOf(false, true).map { installed ->
                    PluginIndexEntry(
                        packageName = "example.plugin.$installed", title = "Fixture $installed", description = "Description $installed",
                        releases = listOf(PluginIndexRelease(versionName = "1.0.0", versionCode = 1L, apkUrl = "https://example.test/plugin.apk")),
                    )
                }
                val items = PluginInstallWizardLoader.buildItems(entries, { it.endsWith("true") }, listOf("arm64-v8a"), 4096L)
                val opened = mutableListOf<PluginInstallWizardItem>()
                val adapter = PluginInstallWizardAdapter(object : PluginInstallWizardAdapter.Listener {
                    override fun onSelectionChanged(selectedPackageNames: Set<String>) = Unit
                    override fun onDetails(item: PluginInstallWizardItem) { opened += item }
                })
                adapter.submit(items)
                val parent = FrameLayout(activity)
                for (position in 1..2) {
                    val holder = adapter.onCreateViewHolder(parent, adapter.getItemViewType(position))
                    adapter.onBindViewHolder(holder, position)
                    val binding = PluginInstallWizardPluginItemBinding.bind(holder.itemView)
                    assertTrue(binding.pluginInstallWizardItemDescription.isVisible)
                    assertFalse(binding.pluginInstallWizardItemIcon.isLongClickable)
                    binding.pluginInstallWizardItemIcon.performClick()
                    assertTrue(adapter.selectedPackageNames.isEmpty())
                    assertEquals(items[position - 1], opened.last())
                    adapter.setShowDescriptions(false)
                    adapter.onBindViewHolder(holder, position)
                    assertFalse(binding.pluginInstallWizardItemDescription.isVisible)
                    adapter.setShowDescriptions(true)
                    adapter.onBindViewHolder(holder, position)
                    assertTrue(binding.pluginInstallWizardItemDescription.isVisible)
                    adapter.onViewRecycled(holder)
                }
            }
        }
    }

    @Test
    fun readOnlyDetailsKeepOnlyCloseAfterAnInstalledStateRefresh() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val item = PluginCenterItem(
                    title = "Wizard details", packageName = "example.readonly", versionName = "1.0.0",
                    description = "Readable description", author = "Author", isInstalled = false,
                    installableApkSizeBytes = 1024L, installableApkUrl = "https://example.test/plugin.apk",
                )
                val info = PluginInfoDialogManager.showPluginInfoDialog(activity, item, readOnly = true)
                try {
                    fun assertOnlyClose() {
                        assertTrue(info.dialog.getActionButton(DialogAction.NEGATIVE).isVisible)
                        assertFalse(info.dialog.getActionButton(DialogAction.NEUTRAL).isVisible)
                        assertFalse(info.dialog.getActionButton(DialogAction.POSITIVE).isVisible)
                        assertFalse(info.dialog.iconView.isClickable)
                        assertFalse(info.dialog.iconView.isLongClickable)
                    }
                    assertOnlyClose()
                    val originalView = info.dialog.view
                    PluginInfoDialogManager.refreshIfShowing(activity, listOf(item.copy(isInstalled = true, packageSize = 1024L)))
                    assertTrue(info.dialog.isShowing)
                    assertSame(originalView, info.dialog.view)
                    assertOnlyClose()
                } finally {
                    info.dialog.dismiss()
                }
            }
        }
    }
}
