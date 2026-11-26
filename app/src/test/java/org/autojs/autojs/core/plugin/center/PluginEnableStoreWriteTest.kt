package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.content.ContextWrapper
import org.autojs.autojs.core.pref.InMemorySettingsStore
import org.autojs.autojs.core.pref.SettingsTestResources
import org.autojs.autojs.core.pref.keys.NamedStores
import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.autojs.autojs.core.pref.store.SettingsStore
import org.autojs.autojs.core.pref.store.SettingsStores
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    private val blocked = PluginSuspensionReason(PluginErrorCode.BIND_SECURITY_EXCEPTION, "java.lang.SecurityException: Not allowed to bind to service")

    private fun storedReasons() = PluginCenterKeys.PLUGIN_SUSPENDED_REASON.storedNames()

    /**
     * docs/issues/ROADMAP.md P25, D25: the reason goes in the same write as the suspension, and a later failure while the
     * plugin is suspended keeps the first reason.
     * zh-CN: 原因与挂起在同一次写入中写入, 插件已挂起时之后的失败保留最初的原因.
     */
    @Test
    fun theReasonIsWrittenWithTheSuspension() {
        PluginEnableStore.setEnabled(context, packageName, true)
        assertNull(PluginEnableStore.suspensionReason(context, packageName))
        PluginEnableStore.suspend(context, packageName, defaultEnabled = true, reason = blocked)
        assertEquals("on, suspended with its reason", listOf(true, true), enable.commits)
        assertEquals(blocked, PluginEnableStore.suspensionReason(context, packageName))
        assertEquals(listOf("key_\$_suspended_plugin_reason_\$_$packageName"), storedReasons())
        // The suspended flag family does not take in the reason key.
        assertEquals(listOf("key_\$_suspended_plugin_\$_$packageName"), PluginCenterKeys.PLUGIN_SUSPENDED.storedNames())

        PluginEnableStore.suspend(context, packageName, defaultEnabled = true, reason = PluginSuspensionReason(PluginErrorCode.BIND_FAILED, "later"))
        assertEquals(2, enable.commits.size)
        assertEquals(blocked, PluginEnableStore.suspensionReason(context, packageName))
    }

    /** The reason is still there in a new host process. zh-CN: 在新的宿主进程中原因仍在. */
    @Test
    fun theReasonStaysAfterTheProcessIsRecreated() {
        PluginEnableStore.setEnabled(context, packageName, true)
        PluginEnableStore.suspend(context, packageName, defaultEnabled = true, reason = blocked)
        val persisted = enable
        // The new process reads the same stored values through new stores.
        SettingsStores.reset()
        SettingsStores.install { id -> if (id == NamedStores.PLUGIN_CENTER_ENABLE_STATE) persisted else InMemorySettingsStore(id.name) }
        assertTrue(PluginEnableStore.isSuspended(context, packageName))
        assertFalse(PluginEnableStore.isEnabled(context, packageName))
        assertEquals(blocked, PluginEnableStore.suspensionReason(context, packageName))
    }

    /**
     * Switching the plugin on or off, a reconnection and a fresh installation clear the reason.
     * zh-CN: 打开或关闭插件, 重新连上与全新安装都会清除原因.
     */
    @Test
    fun theReasonLeavesWithTheSuspension() {
        listOf(true, false).forEach { on ->
            PluginEnableStore.setEnabled(context, packageName, true)
            PluginEnableStore.suspend(context, packageName, defaultEnabled = true, reason = blocked)
            PluginEnableStore.setEnabled(context, packageName, on)
            assertNull("switched ${if (on) "on" else "off"}", PluginEnableStore.suspensionReason(context, packageName))
            assertEquals(emptyList<String>(), storedReasons())
        }

        PluginEnableStore.setEnabled(context, packageName, true)
        PluginEnableStore.suspend(context, packageName, defaultEnabled = true, reason = blocked)
        assertTrue(PluginEnableStore.restoreIfSuspended(context, packageName))
        assertNull(PluginEnableStore.suspensionReason(context, packageName))
        assertEquals(emptyList<String>(), storedReasons())

        PluginEnableStore.suspend(context, packageName, defaultEnabled = true, reason = blocked)
        assertTrue(PluginEnableStore.onFreshInstall(context, packageName, eligible = true))
        assertNull(PluginEnableStore.suspensionReason(context, packageName))
        assertEquals(emptyList<String>(), storedReasons())
    }

    /** A plugin the user switched off is not marked. zh-CN: 用户自己关闭的插件不被标记. */
    @Test
    fun aManualOffHasNoReason() {
        PluginEnableStore.setEnabled(context, packageName, false)
        assertNull(PluginEnableStore.suspensionReason(context, packageName))
        // A failure afterwards leaves the off alone.
        PluginEnableStore.suspend(context, packageName, defaultEnabled = true, reason = blocked)
        assertFalse(PluginEnableStore.isSuspended(context, packageName))
        assertNull(PluginEnableStore.suspensionReason(context, packageName))
        assertEquals(emptyList<String>(), storedReasons())
        // No record at all.
        assertNull(PluginEnableStore.suspensionReason(context, "org.example.none"))
    }

    /**
     * A suspension stored without a reason (before P25, or a caller that has none) is still told apart from an off.
     * zh-CN: 没有存储原因的挂起 (P25 之前的, 或调用方没有原因) 仍与关闭区分开.
     */
    @Test
    fun aSuspensionWithoutReasonIsUnknown() {
        PluginEnableStore.setEnabled(context, packageName, true)
        PluginEnableStore.suspend(context, packageName, defaultEnabled = true)
        assertEquals(PluginSuspensionReason.UNKNOWN, PluginEnableStore.suspensionReason(context, packageName))
        assertEquals(emptyList<String>(), storedReasons())
    }
}
