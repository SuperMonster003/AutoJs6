package org.autojs.autojs.core.plugin.docs

import org.autojs.autojs.core.plugin.hostbroker.HostCapabilityBrokerCore
import org.autojs.autojs.core.plugin.mcp.McpHostCapabilityBroker
import org.autojs.autojs.engine.NodeBridgeOfflineDocs
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The registration points of the shared Node bridge for the plugin hosts that moved to the app flavor
 * (docs/inrt-slim/ROADMAP.md P6.22, D52) stay in step with them: the statuses of [NodeBridgeOfflineDocs] carry the names of
 * the statuses of [OfflineDocsPluginStateMonitor] (the bridge reports them in lower case, as before the move), and the MCP
 * engine name of the shared code is the engine name of [McpHostCapabilityBroker].
 * zh-CN: 共用 Node 桥为移到 app 风味的插件宿主设的登记点与它们保持一致 (docs/inrt-slim/ROADMAP.md P6.22, D52): [NodeBridgeOfflineDocs]
 * 的状态与 [OfflineDocsPluginStateMonitor] 的状态同名 (桥以小写报告它们, 与搬迁前相同), 共用代码中的 MCP 引擎名就是
 * [McpHostCapabilityBroker] 的引擎名.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
class OfflineDocsNodeBridgeProviderTest {

    @Test
    fun statusesOfTheBridgeAreTheStatusesOfTheMonitor() {
        assertEquals(
            OfflineDocsPluginStateMonitor.Status.entries.map { it.name },
            NodeBridgeOfflineDocs.Status.entries.map { it.name },
        )
        OfflineDocsPluginStateMonitor.Status.entries.forEach { status ->
            assertEquals(status.name, OfflineDocsNodeBridgeProvider.status(status).name)
        }
    }

    @Test
    fun mcpEngineNameOfTheSharedCodeIsTheEngineNameOfTheBroker() {
        assertEquals(McpHostCapabilityBroker.ENGINE_NAME, HostCapabilityBrokerCore.MCP_ENGINE_NAME)
    }

}
