package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.content.ContextWrapper
import org.autojs.autojs.core.pref.InMemorySettingsStore
import org.autojs.autojs.core.pref.SettingsTestResources
import org.autojs.autojs.core.pref.keys.NamedStores
import org.autojs.autojs.core.pref.store.SettingsStore
import org.autojs.autojs.core.pref.store.SettingsStores
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * docs/feedback-680/ROADMAP.md P9.2: the enable store writes at once (W5: an asynchronous write was lost when the host
 * process ended within about 100 ms), and a script call that finds a plugin switched off names a suspension apart from
 * the user's own off.
 *
 * zh-CN: ROADMAP P9.2: 启用状态立即写入 (W5: 宿主进程约 100 ms 内结束时异步写入会丢失), 脚本调用发现插件已关闭时,
 * 挂起与用户自己的关闭使用不同的消息.
 */
class PluginEnableStoreWriteTest {

    /** Records the `commit` flag of every write of the enable store. zh-CN: 记录启用状态存储每次写入的 `commit` 标志. */
    private class RecordingStore(private val inner: InMemorySettingsStore) : SettingsStore by inner {
        val commits = mutableListOf<Boolean>()
        override fun edit(commit: Boolean, block: SettingsStore.Editor.() -> Unit): Set<String> {
            commits += commit
            return inner.edit(commit, block)
        }
    }

    private val context: Context = ContextWrapper(null)
    private val packageName = "org.example.p"
    private lateinit var resources: AutoCloseable
    private lateinit var enable: RecordingStore

    @Before
    fun installStores() {
        resources = SettingsTestResources.install()
        enable = RecordingStore(InMemorySettingsStore(NamedStores.PLUGIN_CENTER_ENABLE_STATE.name))
        SettingsStores.install { id -> if (id == NamedStores.PLUGIN_CENTER_ENABLE_STATE) enable else InMemorySettingsStore(id.name) }
    }

    @After
    fun resetStores() {
        SettingsStores.reset()
        resources.close()
    }

    @Test
    fun everyChangeOfTheSwitchIsWrittenAtOnce() {
        PluginEnableStore.setEnabled(context, packageName, true)
        PluginEnableStore.suspend(context, packageName, defaultEnabled = true)
        assertTrue(PluginEnableStore.isSuspended(context, packageName))
        assertTrue(PluginEnableStore.restoreIfSuspended(context, packageName))
        PluginEnableStore.setEnabled(context, packageName, false)
        assertFalse(PluginEnableStore.isEnabled(context, packageName))
        assertEquals("on, suspended, restored, off", listOf(true, true, true, true), enable.commits)
        // Unchanged states write nothing.
        PluginEnableStore.setEnabled(context, packageName, false)
        PluginEnableStore.suspend(context, packageName, defaultEnabled = true)
        assertEquals(4, enable.commits.size)
    }

    @Test
    fun aSuspensionHasItsOwnMessage() {
        PluginEnableStore.setEnabled(context, packageName, true)
        PluginEnableStore.suspend(context, packageName, defaultEnabled = true)
        assertEquals(R.string.error_plugin_is_suspended_in_plugin_center, PluginEnableStore.notEnabledMessageId(context, packageName))
        // The user's own off says the plugin is switched off in Plugin Center (P9.4, Q30 B).
        PluginEnableStore.setEnabled(context, packageName, false)
        assertEquals(R.string.error_plugin_is_switched_off_in_plugin_center, PluginEnableStore.notEnabledMessageId(context, packageName))
        val text = SettingsTestResources.value("string", "error_plugin_is_suspended_in_plugin_center")
        assertTrue(text, text.contains("%1\$s") && text.contains("Plugin Center"))
        val off = SettingsTestResources.value("string", "error_plugin_is_switched_off_in_plugin_center")
        assertTrue(off, off.contains("%1\$s") && off.contains("switched off in Plugin Center"))
    }
}
