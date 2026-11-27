package org.autojs.autojs.runtime.api.modules

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.ai.AiAgentBackend
import org.autojs.autojs.runtime.api.modules.ai.AiAgentPlugin
import org.autojs.autojs.runtime.api.modules.alarms.Alarms
import org.autojs.autojs.runtime.api.modules.alarms.AlarmsBackend
import org.autojs.autojs.runtime.api.modules.files.BatchRename
import org.autojs.autojs.runtime.api.modules.files.BatchRenameBackend
import org.autojs.autojs.runtime.api.modules.mediastudio.Audio
import org.autojs.autojs.runtime.api.modules.mediastudio.AudioBackend
import org.autojs.autojs.runtime.api.modules.mediastudio.Video
import org.autojs.autojs.runtime.api.modules.mediastudio.VideoBackend

/**
 * The plugin backends of AutoJs6 for the Rhino modules that also work in packaged apps (docs/inrt-slim/ROADMAP.md P6.26,
 * D55): 3-Chime Alarm ([Alarms]), 3-Slate Studio ([Video], [Audio]), Batch Rename ([BatchRename]) and 3-Stove Agent
 * ([AiAgentPlugin]), registered by `FlavorRegistrations.install`.
 *
 * zh-CN: AutoJs6 为打包应用中也能部分使用的 Rhino 模块提供的插件后端 (docs/inrt-slim/ROADMAP.md P6.26, D55): 3-Chime Alarm ([Alarms]),
 * 3-Slate Studio ([Video], [Audio]), Batch Rename ([BatchRename]) 与 3-Stove Agent ([AiAgentPlugin]), 由 `FlavorRegistrations.install` 登记.
 *
 * Created by Claude (Opus 5.5) on Nov 27, 2026.
 */
internal object HostScriptPluginBackends : ScriptPluginBackends.Delegate {

    override fun alarms(runtime: ScriptRuntime): AlarmsBackend = Alarms(runtime)

    override fun video(runtime: ScriptRuntime): VideoBackend = Video(runtime)

    override fun audio(runtime: ScriptRuntime): AudioBackend = Audio(runtime)

    override fun batchRename(runtime: ScriptRuntime): BatchRenameBackend = BatchRename(runtime)

    override fun aiAgent(runtime: ScriptRuntime): AiAgentBackend = AiAgentPlugin(runtime)

}
