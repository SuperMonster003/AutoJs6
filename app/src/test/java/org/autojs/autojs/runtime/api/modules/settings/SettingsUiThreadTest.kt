package org.autojs.autojs.runtime.api.modules.settings

import org.autojs.autojs.core.pref.PluginSettingsProvider
import org.autojs.autojs.core.pref.SettingsRegistry
import org.autojs.autojs.runtime.api.modules.differential.DifferentialRhino
import org.autojs.autojs.runtime.api.modules.settings.SettingsScriptExport.pluginId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * docs/settings/ROADMAP.md P17.2 (T28 / Q38): `settings.export` with a plugin category and `settings.categories` are
 * refused on the UI thread before any plugin is discovered or called, the arguments being checked first.
 * zh-CN: ROADMAP P17.2 (T28 / Q38): 含插件分类的 `settings.export` 与 `settings.categories` 在 UI 线程被拒绝, 先检查参数, 不发现也不调用任何插件.
 */
class SettingsUiThreadTest {

    private lateinit var rhino: DifferentialRhino

    private val previous = Settings.isUiThread

    private val previousMessage = Settings.uiThreadMessage

    private var discoveries = 0

    private val provider = object : PluginSettingsProvider {
        override val packageName = PLUGIN
        override val label = "Plugin"
        override fun exportSettings(): PluginSettingsProvider.Exported = error("A plugin is called on the UI thread")
        override fun exportSettings(purpose: String): PluginSettingsProvider.Exported = error("A plugin is called on the UI thread")
        override fun importSettings(text: String): PluginSettingsProvider.Imported = error("A plugin is called on the UI thread")
    }

    @Before
    fun setUp() {
        rhino = DifferentialRhino()
        Settings.isUiThread = { true }
        Settings.uiThreadMessage = { "$it is called on the UI thread" }
        SettingsRegistry.installPluginSettingsProviders(object : PluginSettingsProvider.Source {
            override fun providers(): List<PluginSettingsProvider> {
                discoveries++
                return listOf(provider)
            }
        })
    }

    @After
    fun tearDown() {
        SettingsRegistry.resetPluginSettingsProviders()
        Settings.isUiThread = previous
        Settings.uiThreadMessage = previousMessage
        rhino.close()
    }

    @Test
    fun exportWithAPluginIsRefusedOnTheUiThread() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            Settings.export(rhino.ktRuntime, arrayOf(null, listOf("appearance", pluginId(PLUGIN))))
        }
        assertTrue(error.message!!, error.message!!.contains("settings.export"))
        assertEquals(0, discoveries)
    }

    @Test
    fun categoriesAreRefusedOnTheUiThread() {
        val error = assertThrows(IllegalArgumentException::class.java) { Settings.categories(rhino.ktRuntime, emptyArray()) }
        assertTrue(error.message!!, error.message!!.contains("settings.categories"))
        assertEquals(0, discoveries)
    }

    @Test
    fun theArgumentsAreCheckedFirst() {
        // Categories that are no string or array of strings are reported as such, not as a call on the UI thread.
        val shape = assertThrows(IllegalArgumentException::class.java) { Settings.export(rhino.ktRuntime, arrayOf(null, 1)) }
        assertTrue(shape.message!!, shape.message!!.contains("categories must be a string"))
        assertEquals(0, discoveries)
    }

    private companion object {
        const val PLUGIN = "org.autojs.plugin.sample"
    }
}
