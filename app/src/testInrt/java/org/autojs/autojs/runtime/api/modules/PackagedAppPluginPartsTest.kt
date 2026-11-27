package org.autojs.autojs.runtime.api.modules

import org.autojs.autojs.engine.NodeBridgePluginModules
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * The plugin parts of `alarms`, `video` / `audio`, `files.batchRename` and `ai.agent` in the packaged app template (the inrt
 * flavor; docs/inrt-slim/ROADMAP.md D55, P6.26): no backend is registered for the Rhino modules
 * ([ScriptPluginBackends.PACKAGED_APP]) or the Node / Bun bridge ([NodeBridgePluginModules.PACKAGED_APP]), and neither the
 * plugin clients nor the Batch Rename API stub are on the class path.
 *
 * zh-CN: 打包应用模板 (inrt 风味; docs/inrt-slim/ROADMAP.md D55, P6.26) 中 `alarms`, `video` / `audio`, `files.batchRename` 与 `ai.agent` 的插件部分:
 * Rhino 模块 ([ScriptPluginBackends.PACKAGED_APP]) 与 Node / Bun 桥 ([NodeBridgePluginModules.PACKAGED_APP]) 都没有登记后端, 类路径上既没有插件客户端,
 * 也没有 Batch Rename 的 API 存根.
 *
 * Created by Claude (Opus 5.5) on Nov 27, 2026.
 */
class PackagedAppPluginPartsTest {

    @Test
    fun noPluginBackendIsRegistered() {
        assertSame(ScriptPluginBackends.PACKAGED_APP, ScriptPluginBackends.delegate)
        assertSame(NodeBridgePluginModules.PACKAGED_APP, NodeBridgePluginModules.delegate)
    }

    @Test
    fun thePluginClientsAreNotPackaged() {
        listOf(
            "org.autojs.autojs.runtime.api.modules.HostScriptPluginBackends",
            "org.autojs.autojs.runtime.api.modules.alarms.Alarms",
            "org.autojs.autojs.runtime.api.modules.mediastudio.Video",
            "org.autojs.autojs.runtime.api.modules.mediastudio.Audio",
            "org.autojs.autojs.runtime.api.modules.files.BatchRename",
            "org.autojs.autojs.runtime.api.modules.ai.AiAgentPlugin",
            "org.autojs.autojs.core.plugin.alarm.AlarmPluginHost",
            "org.autojs.autojs.core.plugin.mediastudio.MediaStudioPluginHost",
            "org.autojs.autojs.core.plugin.batchrename.BatchRenameJournalStore",
            "org.autojs.autojs.core.plugin.agent.ThreeStoveAgentPluginHost",
            "org.autojs.autojs.engine.RuntimeMediaStudioPluginProcessing",
            "org.autojs.autojs.engine.RuntimeBatchRenameBridge",
            "org.autojs.autojs.engine.RuntimeAgentPluginRuns",
            "org.autojs.plugin.batchrename.api.BatchRenameContract",
        ).forEach { name ->
            assertThrows(name, ClassNotFoundException::class.java) { Class.forName(name, false, javaClass.classLoader) }
        }
    }

}
