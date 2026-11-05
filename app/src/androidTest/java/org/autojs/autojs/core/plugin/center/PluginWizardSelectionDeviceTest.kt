package org.autojs.autojs.core.plugin.center

import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.core.view.isVisible
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardAdapter
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardItem
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardProfileStore
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.ui.wizard.WizardProfile
import org.autojs.autojs.ui.wizard.WizardProfileController
import org.autojs.autojs.ui.wizard.WizardSelectionPolicy
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.DialogWizardBinding
import org.autojs.autojs6.databinding.PluginInstallWizardPluginItemBinding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginWizardSelectionDeviceTest {

    private val items = listOf(
        item("minimal", standard = true, minimal = true),
        item("standard", standard = true),
        item("extra"),
        item("installed.standard", standard = true, installed = true),
        item("installed.extra", installed = true),
        item("unavailable", apkUrl = null),
    )
    private val candidates = items.map { it.toCandidate() }

    @Test
    fun allProfilesShowCheckboxesAndOnlyUninstalledAvailablePluginsCanChange() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val adapter = PluginInstallWizardAdapter(listener())
                adapter.submit(items)
                val parent = FrameLayout(activity)
                val holder = adapter.onCreateViewHolder(parent, adapter.getItemViewType(1))
                val binding = PluginInstallWizardPluginItemBinding.bind(holder.itemView)

                for (profile in WizardProfile.builtIns + WizardProfile.custom("saved", setOf("extra"))) {
                    adapter.setSelection(WizardSelectionPolicy.resolveSelection(profile, candidates))
                    items.forEachIndexed { index, item ->
                        adapter.onBindViewHolder(holder, index + 1)
                        assertTrue(binding.pluginInstallWizardItemCheckbox.isVisible)
                        assertEquals(item.isSelectable, binding.pluginInstallWizardItemCheckbox.isEnabled)
                        assertEquals(item.isInstalled || item.packageName in adapter.selectedPackageNames, binding.pluginInstallWizardItemCheckbox.isChecked)
                        val before = adapter.selectedPackageNames
                        binding.root.performClick()
                        assertEquals(if (item.isSelectable) before xor setOf(item.packageName) else before, adapter.selectedPackageNames)
                    }
                }

                adapter.selectAll()
                assertEquals(setOf("minimal", "standard", "extra"), adapter.selectedPackageNames)
                adapter.clearSelection()
                assertTrue(adapter.selectedItems().isEmpty())
                items.forEachIndexed { index, item ->
                    adapter.onBindViewHolder(holder, index + 1)
                    assertEquals(item.isInstalled, binding.pluginInstallWizardItemCheckbox.isChecked)
                }
                val header = adapter.onCreateViewHolder(parent, adapter.getItemViewType(0))
                adapter.onBindViewHolder(header, 0)
                header.itemView.performClick()
                assertEquals(setOf("minimal", "standard", "extra"), adapter.selectedPackageNames)
                header.itemView.performClick()
                assertTrue(adapter.selectedItems().isEmpty())
                adapter.setShowInstalled(false)
                assertEquals(5, adapter.itemCount)
                adapter.setShowInstalled(true)
                assertEquals(7, adapter.itemCount)
                adapter.onViewRecycled(holder)
            }
        }
    }

    @Test
    fun manualSelectionShowsTransientCustomAndTheSamePresetCanBeReapplied() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val store = PluginInstallWizardProfileStore.store
        val previousId = store.getLastProfileId(context)
        val savedProfiles = store.getCustomProfiles(context)
        store.setLastProfileId(context, WizardProfile.ID_STANDARD)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                lateinit var controller: WizardProfileController
                lateinit var adapter: PluginInstallWizardAdapter
                lateinit var binding: DialogWizardBinding
                lateinit var dialog: MaterialDialog
                scenario.onActivity { activity ->
                    binding = DialogWizardBinding.inflate(LayoutInflater.from(activity))
                    adapter = PluginInstallWizardAdapter(listener { selected ->
                        controller.setSelectionModified(selected != WizardSelectionPolicy.resolveSelection(controller.current, candidates))
                    })
                    controller = WizardProfileController(activity, store, binding.wizardProfileSpinner, object : WizardProfileController.Callbacks {
                        override fun membersToSave(profile: WizardProfile) =
                            WizardSelectionPolicy.membersToSave(profile, candidates, adapter.selectedPackageNames, includeAllDone = true)

                        override fun onProfileApplied(profile: WizardProfile) {
                            adapter.setSelection(WizardSelectionPolicy.resolveSelection(profile, candidates))
                        }

                        override fun onProfilesChanged() = Unit
                    })
                    controller.setUp()
                    adapter.submit(items)
                    adapter.setSelection(WizardSelectionPolicy.resolveSelection(controller.current, candidates))
                    dialog = MaterialDialog.Builder(activity).customView(binding.root, false).show()
                }
                try {
                    instrumentation.waitForIdleSync()
                    scenario.onActivity { activity ->
                        assertEquals(activity.getString(R.string.text_wizard_profile_standard), binding.wizardProfileSpinner.selectedItem)
                        adapter.setSelection(setOf("minimal", "standard", "extra"))
                    }
                    instrumentation.waitForIdleSync()
                    scenario.onActivity { activity ->
                        assertEquals(activity.getString(R.string.text_custom), binding.wizardProfileSpinner.selectedItem)
                        assertEquals(WizardProfile.STANDARD, controller.current)
                        assertEquals(WizardProfile.ID_STANDARD, store.getLastProfileId(context))
                        assertEquals(savedProfiles, store.getCustomProfiles(context))
                        adapter.setSelection(setOf("minimal", "standard"))
                    }
                    instrumentation.waitForIdleSync()
                    scenario.onActivity { activity ->
                        assertEquals(activity.getString(R.string.text_wizard_profile_standard), binding.wizardProfileSpinner.selectedItem)
                        adapter.selectAll()
                    }
                    instrumentation.waitForIdleSync()
                    scenario.onActivity {
                        binding.wizardProfileSpinner.setSelection(controller.profiles.indexOf(WizardProfile.STANDARD))
                    }
                    instrumentation.waitForIdleSync()
                    scenario.onActivity { activity ->
                        assertEquals(activity.getString(R.string.text_wizard_profile_standard), binding.wizardProfileSpinner.selectedItem)
                        assertEquals(setOf("minimal", "standard"), adapter.selectedPackageNames)
                        binding.wizardProfileSpinner.setSelection(controller.profiles.indexOf(WizardProfile.MINIMAL))
                    }
                    instrumentation.waitForIdleSync()
                    scenario.onActivity { activity ->
                        assertEquals(activity.getString(R.string.text_wizard_profile_minimal), binding.wizardProfileSpinner.selectedItem)
                        assertEquals(setOf("minimal"), adapter.selectedPackageNames)
                        adapter.clearSelection()
                    }
                    instrumentation.waitForIdleSync()
                    scenario.onActivity { activity ->
                        assertEquals(activity.getString(R.string.text_custom), binding.wizardProfileSpinner.selectedItem)
                        assertTrue(adapter.selectedItems().isEmpty())
                    }
                } finally {
                    scenario.onActivity { dialog.dismiss() }
                }
            }
        } finally {
            store.setLastProfileId(context, previousId)
        }
    }

    private fun listener(onSelection: (Set<String>) -> Unit = {}) = object : PluginInstallWizardAdapter.Listener {
        override fun onSelectionChanged(selectedPackageNames: Set<String>) = onSelection(selectedPackageNames)
        override fun onDetails(item: PluginInstallWizardItem) = Unit
    }

    private infix fun Set<String>.xor(other: Set<String>) = (this - other) + (other - this)

    private fun item(
        name: String,
        standard: Boolean = false,
        minimal: Boolean = false,
        installed: Boolean = false,
        apkUrl: String? = "https://example.test/plugin.apk",
    ) = PluginInstallWizardItem(
        packageName = name, title = name, category = PluginInstallWizardCategory.TOOLS,
        inStandard = standard, inMinimal = minimal, isInstalled = installed, apkUrl = apkUrl,
        apkSha256 = null, apkSizeBytes = null, iconUrl = null, nightIconUrl = null,
    )
}
