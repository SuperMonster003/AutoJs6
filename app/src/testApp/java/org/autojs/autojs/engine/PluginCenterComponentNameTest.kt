package org.autojs.autojs.engine

import org.autojs.autojs.core.plugin.center.PluginCenterActivity
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The bridge report names the plugin center page by class name, since the page lives in the app flavor
 * (docs/inrt-slim/ROADMAP.md P6.15, D35); the name stays equal to the class.
 * zh-CN: 桥接报告以类名指明插件中心页面, 因为该页面在 app 风味中 (docs/inrt-slim/ROADMAP.md P6.15, D35); 名称与类保持一致.
 */
class PluginCenterComponentNameTest {

    @Test
    fun theReportedNameIsThePluginCenterActivity() {
        assertEquals(PluginCenterActivity::class.java.name, NodeBridgePluginFamilyStatus.PLUGIN_CENTER_ACTIVITY)
    }

}
