package org.autojs.autojs.runtime.api.modules.ai

import org.autojs.autojs.runtime.api.modules.AugmentMembers
import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.annotation.RhinoRuntimeFunctionInterface
import org.autojs.autojs.execution.AgentScriptExecutionState
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.util.RhinoUtils
import org.mozilla.javascript.ScriptableObject
import org.autojs.autojs.util.RhinoUtils.js_json_parse
import org.autojs.autojs.util.RhinoUtils.js_json_stringify

/**
 * Script task controls and the registered-script result channel share the existing ai object.
 *
 * The members that need the 3-Stove Agent plugin go to an [AiAgentBackend] (docs/inrt-slim/ROADMAP.md P6.26, D55):
 * [AiAgentPlugin] in AutoJs6, [PackagedAppAiAgent] in packaged apps. `result()` and `context()` answer from the
 * registered-script context of the engine and stay here.
 *
 * zh-CN: 需要 3-Stove Agent 插件的成员交给 [AiAgentBackend] (docs/inrt-slim/ROADMAP.md P6.26, D55): AutoJs6 中为 [AiAgentPlugin], 打包应用中为
 * [PackagedAppAiAgent]. `result()` 与 `context()` 按引擎的已登记脚本上下文应答, 留在这里.
 */
class AiAgent internal constructor(private val runtime: ScriptRuntime, backendFactory: () -> AiAgentBackend) : ArgumentGuards() {
    private val backend by lazy(backendFactory)

    /**
     * The `ai.agent` object: these functions in their order, PERMANENT, failing as the old augment layer's functions did
     * (`AugmentMembers.asCurrent`, the old key `aiAgent`; the backend does so for its members).
     */
    fun createObject(): ScriptableObject = RhinoUtils.newObject(runtime.topLevelScope.globalThis).also { agent ->
        listOf<Pair<String, (Array<out Any?>) -> Any?>>(
            "run" to { args -> backend.run(runtime, args) },
            "create" to { args -> backend.create(runtime, args) },
            "get" to { args -> backend.get(runtime, args) },
            "list" to { args -> backend.list(runtime, args) },
            "catalog" to { args -> backend.catalog(runtime, args) },
            "presets" to { args -> backend.presets(runtime, args) },
            "status" to { args -> backend.status(runtime, args) },
            "result" to { args -> current("result") { result(runtime, args) } },
            "context" to { args -> current("context") { context(runtime, args) } },
        ).forEach { (name, function) ->
            val f = RhinoUtils.newBaseFunction(runtime.topLevelScope, name, function, RhinoUtils.NOT_CONSTRUCTABLE)
            agent.defineProperty(name, f, ScriptableObject.PERMANENT)
        }
    }

    private fun current(name: String, call: () -> Any?): Any? = AugmentMembers.asCurrent("aiAgent", name) {
        RhinoUtils.toJsValue(runtime.topLevelScope, call())
    }

    @RhinoRuntimeFunctionInterface
    fun result(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Boolean = ensureArgumentsLengthInRange(args, 1..1) {
        check(scriptRuntime === runtime)
        val state = AgentScriptExecutionState.fromEngine(runtime.engines.myEngine())
        if (state == null) {
            runtime.console.warn("ai.agent.result: no registered-script context")
            false
        } else {
            val json = js_json_stringify(it[0])
            require(json is String) { "Agent result must be JSON serializable" }
            state.reportResult(json)
        }
    }

    @RhinoRuntimeFunctionInterface
    fun context(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any? = ensureArgumentsLengthInRange(args, 0..0) {
        check(scriptRuntime === runtime)
        AgentScriptExecutionState.contextJson(runtime.engines.myEngine())?.let(::js_json_parse)
    }
}
