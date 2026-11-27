package org.autojs.autojs.runtime.api.modules

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.ai.AiAgentBackend
import org.autojs.autojs.runtime.api.modules.ai.PackagedAppAiAgent
import org.autojs.autojs.runtime.api.modules.alarms.AlarmsBackend
import org.autojs.autojs.runtime.api.modules.alarms.PackagedAppAlarms
import org.autojs.autojs.runtime.api.modules.files.BatchRenameBackend
import org.autojs.autojs.runtime.api.modules.files.PackagedAppBatchRename
import org.autojs.autojs.runtime.api.modules.mediastudio.AudioBackend
import org.autojs.autojs.runtime.api.modules.mediastudio.PackagedAppAudio
import org.autojs.autojs.runtime.api.modules.mediastudio.PackagedAppVideo
import org.autojs.autojs.runtime.api.modules.mediastudio.VideoBackend

/**
 * The plugin parts of the Rhino modules that also work in packaged apps (`alarms`, `video`, `audio`, `files.batchRename`
 * and `ai.agent`; docs/inrt-slim/ROADMAP.md P6.26, D55): the module shells stay in the shared code and take the backend of
 * their plugin members from the registered [Delegate]. Every default answers as a packaged application ([PACKAGED_APP]):
 * the members that need the plugin throw the module's own error type with the code `PACKAGED_APP_UNAVAILABLE`, the others
 * keep working. The app flavor's `FlavorRegistrations` registers the backends that talk to the plugins (app flavor source
 * set); a packaged application registers nothing and keeps [PACKAGED_APP].
 *
 * zh-CN: 打包应用中也能部分使用的 Rhino 模块 (`alarms`, `video`, `audio`, `files.batchRename` 与 `ai.agent`; docs/inrt-slim/ROADMAP.md P6.26, D55)
 * 的插件部分: 模块壳留在共用代码中, 插件成员的后端取自已登记的 [Delegate]. 每个默认实现都按打包应用应答 ([PACKAGED_APP]): 需要插件的成员抛出
 * 该模块原有的错误类型, 错误码为 `PACKAGED_APP_UNAVAILABLE`, 其余成员照常可用. app 风味的 `FlavorRegistrations` 登记与插件对接的后端
 * (在 app 风味源集中); 打包应用不登记, 沿用 [PACKAGED_APP].
 *
 * Created by Claude (Opus 5.5) on Nov 27, 2026.
 */
internal object ScriptPluginBackends {

    /**
     * The backend factories, one call per script runtime. Every default is the packaged application's, so a delegate
     * overrides the modules it has.
     * zh-CN: 后端工厂, 每个脚本运行时调用一次. 每个默认实现都是打包应用的实现, 因此委托只需覆盖它拥有的模块.
     */
    interface Delegate {

        /** `alarms` and its sub-modules. zh-CN: `alarms` 及其子模块. */
        fun alarms(runtime: ScriptRuntime): AlarmsBackend = PackagedAppAlarms(runtime)

        /** `video` (the members other than `record`). zh-CN: `video` (`record` 以外的成员). */
        fun video(runtime: ScriptRuntime): VideoBackend = PackagedAppVideo(runtime)

        /** `audio` (the members other than `record`). zh-CN: `audio` (`record` 以外的成员). */
        fun audio(runtime: ScriptRuntime): AudioBackend = PackagedAppAudio(runtime)

        /** `files.batchRename`. */
        fun batchRename(runtime: ScriptRuntime): BatchRenameBackend = PackagedAppBatchRename(runtime)

        /** The plugin members of `ai.agent`. zh-CN: `ai.agent` 的插件成员. */
        fun aiAgent(runtime: ScriptRuntime): AiAgentBackend = PackagedAppAiAgent(runtime)

    }

    /** A packaged application: the plugin members are unavailable. zh-CN: 打包应用: 插件成员不可用. */
    @JvmField
    val PACKAGED_APP: Delegate = object : Delegate {}

    @Volatile
    private var current: Delegate = PACKAGED_APP

    /** The registered backends, [PACKAGED_APP] until a flavor registers its own. zh-CN: 已登记的后端, 风味登记之前为 [PACKAGED_APP]. */
    @JvmStatic
    val delegate: Delegate
        get() = current

    /** Called by `FlavorRegistrations` with the backends of the flavor. zh-CN: 由 `FlavorRegistrations` 以本风味的后端调用. */
    @JvmStatic
    fun register(delegate: Delegate) {
        current = delegate
    }

}
