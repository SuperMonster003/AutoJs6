package org.autojs.autojs.app.tool

import org.autojs.plugin.debug.adapter.api.DebugAdapterContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rules of the debug service entry (3-Probe P2.3, T20): what an unavailable plugin needs first, how the listener state
 * reads in the drawer, and the `reason` of `debug.info`.
 * zh-CN: 调试服务入口的规则 (3-Probe P2.3, T20): 不可用的插件先需要什么, 监听状态在抽屉中如何显示, 以及 `debug.info` 的 `reason`.
 */
class DebugAdapterUiPolicyTest {

    private val ready = DebugAdapterPluginFacts(installed = true, pluginEnabled = true, authorized = true)

    @Test
    fun availabilityNamesTheFirstThingTheUserHasToDo() {
        assertEquals(DebugAdapterUiState.NOT_INSTALLED, DebugAdapterUiPolicy.availability(DebugAdapterPluginFacts(installed = false)))
        assertEquals(DebugAdapterUiState.APPLICATION_DISABLED, DebugAdapterUiPolicy.availability(ready.copy(applicationEnabled = false, compatible = false)))
        assertEquals(DebugAdapterUiState.INCOMPATIBLE, DebugAdapterUiPolicy.availability(ready.copy(compatible = false, authorized = false)))
        assertEquals(DebugAdapterUiState.AUTHORIZATION_REQUIRED, DebugAdapterUiPolicy.availability(ready.copy(authorized = false, stopped = true)))
        assertEquals(DebugAdapterUiState.ACTIVATION_REQUIRED, DebugAdapterUiPolicy.availability(ready.copy(stopped = true, pluginEnabled = false)))
        assertEquals(DebugAdapterUiState.PLUGIN_DISABLED, DebugAdapterUiPolicy.availability(ready.copy(pluginEnabled = false)))
        assertEquals(DebugAdapterUiState.AVAILABLE, DebugAdapterUiPolicy.availability(ready))
    }

    @Test
    fun aFreshFactsObjectIsOffUntilTheUserEnablesThePlugin() {
        // T15 / T103: an installed plugin is not enabled on its own. zh-CN: 已安装的插件不会自行启用.
        assertEquals(DebugAdapterUiState.AUTHORIZATION_REQUIRED, DebugAdapterUiPolicy.availability(DebugAdapterPluginFacts(installed = true)))
        assertEquals(DebugAdapterUiState.PLUGIN_DISABLED, DebugAdapterUiPolicy.availability(DebugAdapterPluginFacts(installed = true, authorized = true)))
    }

    @Test
    fun listenerStatesMapToEntryStates() {
        assertEquals(DebugAdapterUiState.STARTING, DebugAdapterUiPolicy.state(DebugAdapterContract.STATE_STARTING, true))
        assertEquals(DebugAdapterUiState.RUNNING, DebugAdapterUiPolicy.state(DebugAdapterContract.STATE_RUNNING, true))
        assertEquals(DebugAdapterUiState.HOST_UNAVAILABLE, DebugAdapterUiPolicy.state(DebugAdapterContract.STATE_RUNNING, false))
        assertEquals(DebugAdapterUiState.STOPPING, DebugAdapterUiPolicy.state(DebugAdapterContract.STATE_STOPPING, true))
        assertEquals(DebugAdapterUiState.FAILED, DebugAdapterUiPolicy.state(DebugAdapterContract.STATE_FAILED, true))
        assertEquals(DebugAdapterUiState.STOPPED, DebugAdapterUiPolicy.state(DebugAdapterContract.STATE_STOPPED, true))
        assertEquals(DebugAdapterUiState.STOPPED, DebugAdapterUiPolicy.state(null, true))
    }

    @Test
    fun theSwitchIsOnWhileTheListenerIsWantedOrServing() {
        val on = DebugAdapterUiState.entries.filter(DebugAdapterUiPolicy::checked).toSet()
        assertEquals(setOf(DebugAdapterUiState.CHECKING, DebugAdapterUiState.STARTING, DebugAdapterUiState.RUNNING, DebugAdapterUiState.HOST_UNAVAILABLE), on)
        assertTrue(DebugAdapterUiPolicy.progress(DebugAdapterUiState.STOPPING))
        assertFalse(DebugAdapterUiPolicy.progress(DebugAdapterUiState.RUNNING))
        assertFalse(DebugAdapterUiPolicy.guidance(DebugAdapterUiState.FAILED))
    }

    @Test
    fun guidanceIsRefreshedWhenThePluginChanges() {
        // Installed and enabled after a refused attempt: back to plain "stopped". zh-CN: 被拒绝之后安装并启用: 回到普通的 "已停止".
        assertEquals(DebugAdapterUiState.STOPPED, DebugAdapterUiPolicy.refreshedGuidance(DebugAdapterUiState.NOT_INSTALLED, DebugAdapterUiState.AVAILABLE))
        assertEquals(DebugAdapterUiState.PLUGIN_DISABLED, DebugAdapterUiPolicy.refreshedGuidance(DebugAdapterUiState.NOT_INSTALLED, DebugAdapterUiState.PLUGIN_DISABLED))
        assertNull(DebugAdapterUiPolicy.refreshedGuidance(DebugAdapterUiState.PLUGIN_DISABLED, DebugAdapterUiState.PLUGIN_DISABLED))
        // Only activation is shown without a start attempt. zh-CN: 只有激活会在没有开启尝试时显示.
        assertEquals(DebugAdapterUiState.ACTIVATION_REQUIRED, DebugAdapterUiPolicy.refreshedGuidance(DebugAdapterUiState.STOPPED, DebugAdapterUiState.ACTIVATION_REQUIRED))
        assertNull(DebugAdapterUiPolicy.refreshedGuidance(DebugAdapterUiState.STOPPED, DebugAdapterUiState.NOT_INSTALLED))
        assertNull(DebugAdapterUiPolicy.refreshedGuidance(DebugAdapterUiState.RUNNING, DebugAdapterUiState.AVAILABLE))
    }

    @Test
    fun debugInfoReasonsAreLowerCaseCodes() {
        assertNull(DebugAdapterUiPolicy.reasonOf(DebugAdapterUiState.AVAILABLE))
        assertEquals("not_installed", DebugAdapterUiPolicy.reasonOf(DebugAdapterUiState.NOT_INSTALLED))
        assertEquals("plugin_disabled", DebugAdapterUiPolicy.reasonOf(DebugAdapterUiState.PLUGIN_DISABLED))
        assertEquals("unavailable", DebugAdapterUiPolicy.reasonOf(DebugAdapterUiState.FAILED))
        DebugAdapterUiState.entries.mapNotNull(DebugAdapterUiPolicy::reasonOf).forEach { assertTrue(it, it.matches(Regex("[a-z_]+"))) }
    }
}
