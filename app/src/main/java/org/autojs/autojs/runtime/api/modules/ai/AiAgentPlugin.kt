package org.autojs.autojs.runtime.api.modules.ai

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.autojs.autojs.annotation.RhinoRuntimeFunctionInterface
import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.rhino.extension.AnyExtensions.isJsNullish
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.ai.AiAgentArguments
import org.autojs.autojs.runtime.api.ai.AiAgentService
import org.autojs.autojs.runtime.api.modules.AugmentMembers
import org.autojs.autojs.runtime.api.modules.toJsPromise
import org.autojs.autojs.util.RhinoUtils
import org.autojs.autojs.util.RhinoUtils.js_json_parse
import org.autojs.autojs.util.RhinoUtils.js_json_stringify
import org.mozilla.javascript.NativeObject
import org.mozilla.javascript.ScriptableObject

/**
 * The `ai.agent` members of AutoJs6 that need the 3-Stove Agent plugin (docs/inrt-slim/ROADMAP.md P6.26, D55): runs are
 * started and followed through the plugin link of [AiAgentService], which is made on the first call that passes the
 * argument checks. Each member fails as the old augment layer's functions did (`AugmentMembers.asCurrent`, the old key
 * `aiAgent`).
 *
 * zh-CN: AutoJs6 中需要 3-Stove Agent 插件的 `ai.agent` 成员 (docs/inrt-slim/ROADMAP.md P6.26, D55): 经 [AiAgentService] 的插件链路启动并跟踪任务,
 * 它在第一次通过参数检查的调用时创建. 每个成员的失败方式与旧 augment 层的函数相同 (`AugmentMembers.asCurrent`, 旧键 `aiAgent`).
 */
internal class AiAgentPlugin(
    private val runtime: ScriptRuntime,
    serviceFactory: () -> AiAgentService = { AiAgentService(runtime) },
) : ArgumentGuards(), AiAgentBackend {

    private val serviceDelegate = lazy(serviceFactory)

    private val service by serviceDelegate

    @RhinoRuntimeFunctionInterface
    override fun run(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any? = current("run") {
        ensureArgumentsLengthInRange(args, 1..2) {
            check(scriptRuntime === runtime)
            service.run(goal(it[0]), options(it.getOrNull(1)))
        }
    }

    @RhinoRuntimeFunctionInterface
    override fun create(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any? = current("create") {
        ensureArgumentsLengthInRange(args, 1..1) {
            check(scriptRuntime === runtime)
            val base = options(it[0])
            NativeObject().apply {
                RhinoUtils.initNativeObjectPrototype(runtime.topLevelScope, this)
                defineProperty("options", { js_json_parse(base.toString()) }, null, ScriptableObject.READONLY or ScriptableObject.PERMANENT)
                defineProperty("run", RhinoUtils.newBaseFunction(runtime.topLevelScope, "run", { values ->
                    AiAgentJsErrors.guard {
                        require(values.size in 1..2)
                        service.run(goal(values[0]), AiAgentArguments.merge(base, options(values.getOrNull(1))))
                    }
                }, RhinoUtils.NOT_CONSTRUCTABLE), ScriptableObject.READONLY or ScriptableObject.PERMANENT)
            }
        }
    }

    @RhinoRuntimeFunctionInterface
    override fun get(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any? = current("get") {
        ensureArgumentsLengthInRange(args, 1..1) {
            check(scriptRuntime === runtime); require(it[0] is CharSequence)
            AiAgentJsErrors.guard { service.get(it[0].toString()) }
        }
    }

    @RhinoRuntimeFunctionInterface
    override fun list(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any? = current("list") {
        ensureArgumentsLengthInRange(args, 0..1) {
            check(scriptRuntime === runtime)
            service.list(objectArgument(it.getOrNull(0), setOf("state", "preset", "since", "until", "limit"))).toJsPromise(runtime)
        }
    }

    @RhinoRuntimeFunctionInterface
    override fun catalog(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any? = current("catalog") {
        ensureArgumentsLengthInRange(args, 0..1) {
            check(scriptRuntime === runtime)
            val query = it.getOrNull(0).takeUnless { value -> value.isJsNullish() }
            require(query == null || query is CharSequence)
            service.catalog(query?.toString()).toJsPromise(runtime)
        }
    }

    @RhinoRuntimeFunctionInterface
    override fun presets(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any? = current("presets") {
        ensureArgumentsLengthInRange(args, 0..0) {
            check(scriptRuntime === runtime); service.presets().toJsPromise(runtime)
        }
    }

    @RhinoRuntimeFunctionInterface
    override fun status(scriptRuntime: ScriptRuntime, args: Array<out Any?>): Any? = current("status") {
        ensureArgumentsLengthInRange(args, 0..0) {
            check(scriptRuntime === runtime); js_json_parse(service.status().toString())
        }
    }

    override fun close() {
        if (serviceDelegate.isInitialized()) serviceDelegate.value.close()
    }

    /** [call] as the function [name] of the old augment layer, its value as a script value. zh-CN: 按旧 augment 层的函数 [name] 运行 [call], 值转为脚本值. */
    private fun current(name: String, call: () -> Any?): Any? = AugmentMembers.asCurrent("aiAgent", name) {
        RhinoUtils.toJsValue(runtime.topLevelScope, call())
    }

    companion object {
        private fun goal(value: Any?): String {
            require(value is CharSequence) { "Agent goal must be a string" }
            return AiAgentArguments.goal(value.toString())
        }
        internal fun options(value: Any?) = AiAgentArguments.options(objectArgument(value, AiAgentArguments.optionKeys))
        private fun objectArgument(value: Any?, keys: Set<String>): JsonObject {
            if (value.isJsNullish()) return JsonObject()
            require(value is NativeObject) { "Agent options must be an object" }
            // Check the original keys before JSON.stringify can omit undefined/function values.
            require(value.ids.all { it is String && it in keys }) { "Unknown Agent option" }
            for (id in value.ids) require(!value.get(id.toString(), value).isJsNullish()) { "Agent option cannot be null or undefined" }
            val json = js_json_stringify(value) as? String ?: throw IllegalArgumentException("Agent options must be JSON")
            val parsed = JsonParser.parseString(json).asJsonObject
            require(parsed.keySet() == value.ids.map { it.toString() }.toSet()) { "Agent options must be JSON" }
            return parsed
        }
    }

}
