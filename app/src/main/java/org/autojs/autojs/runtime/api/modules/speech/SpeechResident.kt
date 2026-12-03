package org.autojs.autojs.runtime.api.modules.speech

import kotlinx.coroutines.runBlocking
import org.autojs.autojs.annotation.RhinoRuntimeFunctionInterface
import org.autojs.autojs.core.eventloop.EventEmitter
import org.autojs.autojs.core.plugin.speech.SpeechPluginHost
import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.rhino.extension.AnyExtensions.isJsNullish
import org.autojs.autojs.rhino.extension.AnyExtensions.jsBrief
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.speech.SpeechScriptArguments
import org.autojs.autojs.runtime.api.speech.SpeechService
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.autojs.plugin.speech.api.SpeechResultKeys
import org.mozilla.javascript.Function
import org.mozilla.javascript.Undefined

/**
 * `speech.resident` (contract version 3, 3-Macaw Speech roadmap D186 - D189, D194, D198): the resident wake words the
 * plugin listens for while no script runs. `get()` answers `{ enabled, rules }`, `set(config)` (`{ rules }` or an array
 * of up to 10 rules: a keyword, or `{ keyword, action?, script?, arguments? }`; script paths resolve against the working
 * directory) replaces every rule and answers the stored configuration, `enable()` / `disable()` answer
 * `{ started, restartNeeded }`, the `enabled` property answers whether the wake words are on (false when the plugin
 * cannot tell, never an error), and `on('hit', listener)` / `off('hit', listener?)` watch the hits
 * (`{ keyword, matchedText?, action, timeMillis }`): the script stays alive while a listener exists, and its exit ends the watch (D185). A
 * plugin that does not offer `speechResident` (3-Macaw Speech 1.5.0 and earlier, or one that does not implement it)
 * refuses every call with `FEATURE_UNAVAILABLE` before anything reaches it (D193). With 3-Macaw Speech 1.7.0 or later
 * (`speechPause` / `speechAutoYield`, D277 - D279) `pause()` / `resume()` hold and lift this script's pause of the wake
 * words and answer `{ paused }`, the `paused` property answers whether any script holds them paused (false when the
 * plugin cannot tell), `get()` adds `paused` and `autoYield`, and `set({ autoYield })` changes whether they yield to
 * other apps that record; neither touches the switch of the plugin's settings page, and the pause is not stored.
 * zh-CN: `speech.resident` (契约版本 3, 3-Macaw Speech 路线图 D186 - D189, D194, D198): 没有脚本运行时插件监听的常驻唤醒词. `get()` 应答
 * `{ enabled, rules }`, `set(config)` (`{ rules }` 或至多 10 条规则的数组: 关键词, 或 `{ keyword, action?, script?, arguments? }`; 脚本路径相对
 * 工作目录解析) 替换全部规则并应答存储后的配置, `enable()` / `disable()` 应答 `{ started, restartNeeded }`, `enabled` 属性应答唤醒词是否开启
 * (插件无法回答时为 false, 从不报错), `on('hit', listener)` / `off('hit', listener?)` 观察命中 (`{ keyword, matchedText?, action, timeMillis }`): 存在监听器期间脚本
 * 保持存活, 脚本退出时结束观察 (D185). 不提供 `speechResident` 的插件 (3-Macaw Speech 1.5.0 及更早, 或未实现它的插件) 在任何东西到达它之前
 * 以 `FEATURE_UNAVAILABLE` 拒绝每个调用 (D193). 配合 3-Macaw Speech 1.7.0 及以上 (`speechPause` / `speechAutoYield`, D277 - D279), `pause()` /
 * `resume()` 持有与解除本脚本对唤醒词的暂停并应答 `{ paused }`, `paused` 属性应答是否有脚本让它们保持暂停 (插件无法回答时为 false), `get()` 多出
 * `paused` 与 `autoYield`, `set({ autoYield })` 改变别的应用录音时是否让出; 两者都不改动插件设置页的开关, 暂停也不存盘.
 */
@Suppress("unused", "UNUSED_PARAMETER")
class SpeechResident(
    private val scriptRuntime: ScriptRuntime,
    private val service: SpeechService,
) : ArgumentGuards() {

    /** The `hit` listeners, created on the script thread with the first one. zh-CN: `hit` 监听器, 随第一个监听器在脚本线程上创建. */
    private var emitter: EventEmitter? = null

    /** The watch's delivery while a listener exists. zh-CN: 存在监听器期间观察的投递. */
    private var delivery: Delivery? = null

    /**
     * Delivers the hits on the script thread and keeps the script alive (D198); the service cancels it on script exit.
     * zh-CN: 在脚本线程上投递命中并保持脚本存活 (D198); 脚本退出时由服务取消.
     */
    private class Delivery(val dispatcher: SpeechAsyncDispatcher) : SpeechService.Task {
        override fun cancelSilently() {
            dispatcher.cancelSilently()
        }
    }

    @RhinoRuntimeFunctionInterface
    fun get(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsIsEmpty(args) {
            SpeechCalls.syncOf(scriptRuntime) { { service.host { context -> SpeechPluginHost.getResident(context) } } }
        }
    }

    @RhinoRuntimeFunctionInterface
    fun set(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsOnlyOne(args) { config ->
            SpeechCalls.syncOf(scriptRuntime) { setWork(config) }
        }
    }

    /** Holds this script's pause of the resident wake words (D277). zh-CN: 持有本脚本对常驻唤醒词的暂停 (D277). */
    @RhinoRuntimeFunctionInterface
    fun pause(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsIsEmpty(args) { hold(true) }
    }

    /** Lifts this script's pause; another script's pause still holds (D277). zh-CN: 解除本脚本的暂停; 其他脚本的暂停仍然有效 (D277). */
    @RhinoRuntimeFunctionInterface
    fun resume(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsIsEmpty(args) { hold(false) }
    }

    @RhinoRuntimeFunctionInterface
    fun enable(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsIsEmpty(args) { switch(true) }
    }

    @RhinoRuntimeFunctionInterface
    fun disable(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsIsEmpty(args) { switch(false) }
    }

    /**
     * Whether the resident wake words are on; false when no plugin answers, the plugin does not offer them or the call
     * fails, so reading the property never throws (D198).
     * zh-CN: 常驻唤醒词是否开启; 没有插件应答, 插件不提供或调用失败时为 false, 因此读取该属性从不抛出 (D198).
     */
    fun enabled(): Boolean = answers(SpeechResultKeys.ENABLED)

    /**
     * Whether any script holds the resident wake words paused (D277); false under the same conditions as [enabled], and
     * with a plugin older than 3-Macaw Speech 1.7.0.
     * zh-CN: 是否有脚本让常驻唤醒词保持暂停 (D277); 在与 [enabled] 相同的条件下, 以及插件早于 3-Macaw Speech 1.7.0 时为 false.
     */
    fun paused(): Boolean = answers(SpeechResultKeys.PAUSED)

    private fun answers(key: String): Boolean = try {
        runBlocking(scriptRuntime.coroutineContext) { service.host { context -> SpeechPluginHost.getResident(context) } }[key] == true
    } catch (t: Throwable) {
        if (ScriptInterruptedException.causedByInterrupt(t)) throw t
        false
    }

    /**
     * `on('hit', listener)`: the first listener registers the watch on its own binding before the call returns, so a
     * plugin without the feature refuses here; later listeners join it. Answers `undefined` (D198).
     * zh-CN: `on('hit', listener)`: 第一个监听器在调用返回之前于专用绑定上注册观察, 因此不提供该功能的插件在此拒绝; 之后的监听器加入同一观察.
     * 应答 `undefined` (D198).
     */
    @RhinoRuntimeFunctionInterface
    fun on(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLength(args, 2) { a ->
            val event = SpeechScriptArguments.residentEvent(SpeechCalls.json(a[0]))
            val listener = listenerOf(a[1]) ?: throw SpeechScriptArguments.invalid("'listener' must be a function, got ${a[1].jsBrief()}")
            service.ensureOpen()
            val emitter = emitter ?: EventEmitter(scriptRuntime.bridges).also { emitter = it }
            if (delivery == null) start(emitter)
            emitter.on(event, listener)
            Undefined.instance
        }
    }

    /**
     * `off('hit', listener?)`: removes the listener, or every listener without one; the last one ends the watch and
     * lets the script exit. Answers `undefined` (D198).
     * zh-CN: `off('hit', listener?)`: 移除该监听器, 不给时移除全部; 最后一个移除后结束观察, 脚本得以退出. 应答 `undefined` (D198).
     */
    @RhinoRuntimeFunctionInterface
    fun off(runtime: ScriptRuntime, args: Array<out Any?>): Any? = guarded {
        ensureArgumentsLengthInRange(args, 1..2) { a ->
            val event = SpeechScriptArguments.residentEvent(SpeechCalls.json(a[0]))
            val given = a.getOrNull(1)
            val listener = if (given.isJsNullish()) null else listenerOf(given) ?: throw SpeechScriptArguments.invalid("'listener' must be a function, got ${given.jsBrief()}")
            emitter?.let { emitter ->
                if (listener == null) emitter.removeAllListeners(event) else emitter.removeListener(event, listener)
                if (emitter.listenerCount(event) == 0) stop()
            }
            Undefined.instance
        }
    }

    private fun setWork(config: Any?): SpeechWork {
        val parsed = SpeechScriptArguments.residentSet(SpeechCalls.json(config))
        val set = parsed.copy(rules = parsed.rules?.map { rule -> rule.script?.let { rule.copy(script = service.resolvePath(it)) } ?: rule })
        service.ensureOpen()
        return { service.host { context -> SpeechPluginHost.setResident(context, set) } }
    }

    private fun hold(paused: Boolean): Any? = SpeechCalls.syncOf(scriptRuntime) {
        { service.holdResidentPause(paused) }
    }

    private fun switch(enabled: Boolean): Any? = SpeechCalls.syncOf(scriptRuntime) {
        { service.host { context -> SpeechPluginHost.setResidentEnabled(context, enabled) } }
    }

    private fun start(emitter: EventEmitter) {
        val dispatcher = SpeechAsyncDispatcher(scriptRuntime)
        val started = Delivery(dispatcher)
        try {
            service.track(started)
            SpeechCalls.sync(scriptRuntime) {
                service.watchResident { context ->
                    SpeechPluginHost.watchResident(context) { hit ->
                        dispatcher.dispatchValues(arrayOf(hit)) { mapped -> emitter.emit(SpeechScriptArguments.RESIDENT_EVENT_HIT, mapped[0]) }
                    }
                }
            }
        } catch (t: Throwable) {
            service.untrack(started)
            dispatcher.cancelSilently()
            throw t
        }
        delivery = started
    }

    private fun stop() {
        val stopped = delivery ?: return
        delivery = null
        service.untrack(stopped)
        service.stopResidentWatch()
        stopped.dispatcher.cancelSilently()
    }

    private fun listenerOf(value: Any?): Function? = value as? Function

    private fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (t: Throwable) {
        SpeechJsErrors.throwInto(scriptRuntime, t)
    }
}
