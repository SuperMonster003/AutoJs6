package org.autojs.autojs.core.plugin.center

import android.os.SystemClock
import android.widget.FrameLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardAdapter
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardItem
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardLoader
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs6.BuildConfig
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.PluginInstallWizardPluginItemBinding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Plugins that need a higher AutoJs6 version than this one (maintainer 2026-11-18, [PluginHostRequirementPolicy]): installing
 * one from Plugin Center asks first, with the plugin, the required and the current versionCode, and goes on only on
 * "Continue"; a plugin that is installed or whose requirement is met is not asked about; the plugin install wizard says
 * so in the row and does not let it be ticked.
 *
 * zh-CN: 需要比当前更高 AutoJs6 版本的插件 (维护者 2026-11-18, [PluginHostRequirementPolicy]): 在插件中心安装时先询问, 说明插件, 要求的与当前的 versionCode,
 * 只有点 "继续" 才往下进行; 已安装或要求已满足的插件不询问; 插件安装向导在行内说明且不允许勾选.
 */
class PluginHostVersionPromptDeviceTest {

    private val host = BuildConfig.VERSION_CODE.toLong()

    private fun item(requiresHostVersion: Long?, isInstalled: Boolean = false, hostVersionCode: Long? = host) = PluginCenterItem(
        title = "Host fixture", packageName = "example.host.fixture", versionName = "1.0.0", versionCode = 1L,
        isInstalled = isInstalled, installableApkUrl = "https://example.test/plugin.apk",
        requiresHostVersion = requiresHostVersion, hostVersionCode = hostVersionCode,
    )

    @Test
    fun installingAPluginThatNeedsAHigherHostVersionAsksFirst() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                var continued = 0
                val expected = activity.getString(
                    R.string.prompt_plugin_requires_higher_host_version_before_install, "Host fixture", host + 1, host,
                )
                assertTrue(expected, expected.contains("Host fixture") && expected.contains("${host + 1}") && expected.contains("$host"))

                val cancelled = PluginInstallCompatibilityPrompt.showHostVersionPrompt(activity, item(host + 1)) { continued++ }
                assertNotNull(cancelled)
                try {
                    assertTrue(cancelled!!.isShowing)
                    assertEquals(expected, cancelled.contentView?.text?.toString())
                    assertEquals(activity.getString(R.string.dialog_button_continue), cancelled.getActionButton(DialogAction.POSITIVE).text.toString())
                    assertEquals(activity.getString(R.string.dialog_button_cancel), cancelled.getActionButton(DialogAction.NEGATIVE).text.toString())
                    assertEquals(0, continued)
                    cancelled.getActionButton(DialogAction.NEGATIVE).performClick()
                    assertFalse(cancelled.isShowing)
                    assertEquals(0, continued)
                } finally {
                    cancelled?.dismiss()
                }

                val confirmed = PluginInstallCompatibilityPrompt.showHostVersionPrompt(activity, item(host + 1)) { continued++ }
                assertNotNull(confirmed)
                try {
                    assertEquals(0, continued)
                    confirmed!!.getActionButton(DialogAction.POSITIVE).performClick()
                    assertFalse(confirmed.isShowing)
                    assertEquals(1, continued)
                } finally {
                    confirmed?.dismiss()
                }
            }
        }
    }

    /**
     * For the evidence only: with `-e hostPromptHoldMs <milliseconds>` the dialog stays on screen that long, so that a
     * screenshot can be taken from outside (`adb exec-out screencap -p`); skipped otherwise.
     * zh-CN: 仅用于取证: 带 `-e hostPromptHoldMs <毫秒>` 时对话框在屏幕上保持这么久, 以便从外部截图 (`adb exec-out screencap -p`); 否则跳过.
     */
    @Test
    fun holdsThePromptOnScreenForAScreenshot() {
        val holdMillis = InstrumentationRegistry.getArguments().getString("hostPromptHoldMs")?.toLongOrNull()
        assumeTrue("hostPromptHoldMs not given", holdMillis != null && holdMillis > 0L)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            var dialog: MaterialDialog? = null
            scenario.onActivity { activity ->
                dialog = PluginInstallCompatibilityPrompt.showHostVersionPrompt(activity, item(host + 1).copy(title = "3-Chime Alarm")) {}
            }
            try {
                assertNotNull(dialog)
                SystemClock.sleep(holdMillis!!)
            } finally {
                scenario.onActivity { dialog?.dismiss() }
            }
        }
    }

    @Test
    fun pluginsInstalledOrSupportedByThisHostAreNotAskedAbout() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                var continued = 0
                val silent = listOf(
                    item(requiresHostVersion = host),
                    item(requiresHostVersion = host - 1),
                    item(requiresHostVersion = null),
                    item(requiresHostVersion = host + 1, isInstalled = true),
                    // The item states the host version it was built for; without one the version of this build is used.
                    // zh-CN: 条目给出构建它时的宿主版本; 没有时使用当前构建的版本.
                    item(requiresHostVersion = host + 1, hostVersionCode = host + 1),
                    item(requiresHostVersion = host, hostVersionCode = null),
                )
                silent.forEachIndexed { index, item ->
                    assertNull("item $index", PluginInstallCompatibilityPrompt.showHostVersionPrompt(activity, item) { continued++ })
                    assertEquals("item $index", index + 1, continued)
                }
                val asked = PluginInstallCompatibilityPrompt.showHostVersionPrompt(activity, item(host + 1, hostVersionCode = null)) { continued++ }
                try {
                    assertNotNull(asked)
                    assertEquals(silent.size, continued)
                } finally {
                    asked?.dismiss()
                }
            }
        }
    }

    @Test
    fun wizardRowOfAPluginThatNeedsAHigherHostVersionSaysSoAndCannotBeTicked() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val entries = listOf(host + 1, host).map { requires ->
                    PluginIndexEntry(
                        packageName = "example.host.$requires", title = "Fixture $requires", requiresHostVersion = requires,
                        releases = listOf(PluginIndexRelease(versionName = "1.0.0", versionCode = 1L, apkUrl = "https://example.test/$requires.apk")),
                    )
                }
                val items = PluginInstallWizardLoader.buildItems(entries, { false }, listOf("arm64-v8a"), 4096L, hostVersionCode = host)
                val adapter = PluginInstallWizardAdapter(object : PluginInstallWizardAdapter.Listener {
                    override fun onSelectionChanged(selectedPackageNames: Set<String>) = Unit
                    override fun onDetails(item: PluginInstallWizardItem) = Unit
                })
                adapter.submit(items)
                val hint = activity.getString(R.string.text_plugin_install_wizard_incompatible_host_hint)
                val parent = FrameLayout(activity)
                fun bound(packageName: String): PluginInstallWizardPluginItemBinding {
                    val position = adapter.positionOf(packageName)
                    val holder = adapter.onCreateViewHolder(parent, adapter.getItemViewType(position))
                    adapter.onBindViewHolder(holder, position)
                    return PluginInstallWizardPluginItemBinding.bind(holder.itemView)
                }

                val tooLow = bound("example.host.${host + 1}")
                assertTrue(tooLow.pluginInstallWizardItemSubtitle.text.toString(), tooLow.pluginInstallWizardItemSubtitle.text.contains(hint))
                assertFalse(tooLow.pluginInstallWizardItemCheckbox.isEnabled)
                assertFalse(tooLow.pluginInstallWizardItemCheckbox.isChecked)
                assertFalse(tooLow.root.isEnabled)
                assertEquals(0.5f, tooLow.root.alpha)

                val supported = bound("example.host.$host")
                assertFalse(supported.pluginInstallWizardItemSubtitle.text.contains(hint))
                assertTrue(supported.pluginInstallWizardItemCheckbox.isEnabled)
                assertTrue(supported.root.isEnabled)
                assertEquals(1f, supported.root.alpha)

                // A preset or a request for the plugin does not tick it either. zh-CN: 预设配置或对该插件的请求同样不会勾选它.
                adapter.setSelection(items.map { it.packageName })
                assertEquals(setOf("example.host.$host"), adapter.selectedPackageNames)
            }
        }
    }
}
