package org.autojs.autojs.runtime.api.modules.ai

import org.autojs.autojs.runtime.ScriptRuntime
import java.io.Closeable

/**
 * The members of the `ai.agent` object that need the 3-Stove Agent plugin, which [AiAgent] hands its arguments to
 * (docs/inrt-slim/ROADMAP.md P6.26, D55): [AiAgentPlugin] in AutoJs6, which starts and follows the runs through the plugin
 * link, and [PackagedAppAiAgent] in packaged apps, which cannot bind the plugin. Each member takes the script arguments as
 * they are and returns the script value, failing as the script sees it. `result()` and `context()` do not need the plugin
 * and stay in [AiAgent]. The script runtime closes it with the `ai` module.
 *
 * zh-CN: `ai.agent` 对象中需要 3-Stove Agent 插件的成员, [AiAgent] 把参数交给它 (docs/inrt-slim/ROADMAP.md P6.26, D55): AutoJs6 中为
 * [AiAgentPlugin], 经插件链路启动并跟踪任务; 打包应用中为 [PackagedAppAiAgent], 它绑定不了插件. 每个成员原样接收脚本参数, 返回脚本值, 以脚本看到的
 * 方式失败. `result()` 与 `context()` 不需要插件, 留在 [AiAgent] 中. 脚本运行时随 `ai` 模块关闭它.
 */
internal interface AiAgentBackend : Closeable {

    /** `ai.agent.run(goal, options?)`: an `AgentRun`. */
    fun run(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any?

    /** `ai.agent.create(options)`: an object with `options` and `run(goal, overrides?)`. */
    fun create(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any?

    /** `ai.agent.get(id)`: the `AgentRun` or null. */
    fun get(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any?

    /** `ai.agent.list(filter?)`: a Promise of the run summaries. */
    fun list(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any?

    /** `ai.agent.catalog(query?)`: a Promise of the registered scripts. */
    fun catalog(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any?

    /** `ai.agent.presets()`: a Promise of the preset IDs. */
    fun presets(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any?

    /** `ai.agent.status()`: the link state snapshot. */
    fun status(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any?

}
