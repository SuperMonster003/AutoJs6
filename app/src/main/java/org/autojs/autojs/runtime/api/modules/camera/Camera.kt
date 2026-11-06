package org.autojs.autojs.runtime.api.modules.camera

import org.autojs.autojs.annotation.RhinoRuntimeFunctionInterface
import org.autojs.autojs.core.plugin.camera.CameraClose
import org.autojs.autojs.core.plugin.camera.CameraError
import org.autojs.autojs.core.plugin.camera.CameraOpenRequest
import org.autojs.autojs.core.plugin.camera.CameraPluginException
import org.autojs.autojs.core.plugin.camera.CameraPluginHost
import org.autojs.autojs.core.plugin.camera.CameraSessionListener
import org.autojs.autojs.core.plugin.guide.MissingPluginGuide
import org.autojs.autojs.rhino.ArgumentGuards
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.util.RhinoUtils
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.mozilla.javascript.Undefined

/**
 * The `camera` global of 3-Prism Camera (roadmap P1.4, appendix A.1): synchronous wrappers of [CameraPluginHost] whose
 * options are checked on the host first ([CameraScriptOptions]); `open` answers a [CameraSession] that the script's exit
 * closes ([CameraService]); `capture` takes one picture through a short session, the session the script holds, or the
 * viewfinder of the plugin (`{ui: true}`, null when the user cancels). Every failure is a `CameraError` ([CameraJsErrors]).
 *
 * zh-CN: 3-Prism Camera 的 `camera` 全局对象 (路线图 P1.4, 附录 A.1): [CameraPluginHost] 的同步包装, 选项先在宿主侧检查 ([CameraScriptOptions]); `open`
 * 返回 [CameraSession], 脚本退出时关闭 ([CameraService]); `capture` 通过临时会话, 脚本持有的会话或插件取景页 (`{ui: true}`, 用户取消时为 null) 拍一张照片.
 * 所有失败都是 `CameraError` ([CameraJsErrors]).
 */
@Suppress("unused", "UNUSED_PARAMETER")
class Camera internal constructor(private val scriptRuntime: ScriptRuntime) : ArgumentGuards() {

    private val calls = CameraScriptCalls(scriptRuntime)

    private val options get() = calls.options

    private val service = CameraService(scriptRuntime)

    val scriptProperties: List<Pair<Any, Any?>> by lazy {
        listOf<Pair<Any, Any?>>(CameraJsErrors.NAME to CameraJsErrors.constructor(scriptRuntime))
    }

    // ------------------------------------------------------------------ discovery
    //
    // The four discovery calls bind the plugin, whose binding answers on the main thread, so the UI thread cannot wait for
    // them (roadmap appendix D Q51 (b) / Q53 A, the convention of `dialogs` in ui scripts): with a callback as the only
    // argument they return at once and call it on the calling script thread, `callback(value, null)` or
    // `callback(null, error)` like `http`; on the UI thread without a callback they answer a Promise; elsewhere they return
    // the value. zh-CN: 四个发现类调用都要绑定插件, 而插件绑定在主线程上应答, 因此 UI 线程不能等待它们 (路线图附录 D Q51 (b) / Q53 A, 沿用 ui 脚本中
    // `dialogs` 的惯例): 唯一参数为回调时立即返回, 并在调用它的脚本线程上调用回调, 与 `http` 一样为 `callback(value, null)` 或 `callback(null, error)`;
    // 在 UI 线程上不传回调时返回 Promise; 其他情况返回值本身.

    /** Never shows the missing-plugin guide: a probe, not a use. zh-CN: 从不显示缺失插件引导: 这是探测, 不是使用. */
    @RhinoRuntimeFunctionInterface
    fun isAvailable(runtime: ScriptRuntime, args: Array<out Any?>): Any? = discovery("camera.isAvailable", args) {
        MissingPluginGuide.quietly { CameraPluginHost.isAvailable(calls.context) }
    }

    @RhinoRuntimeFunctionInterface
    fun capabilities(runtime: ScriptRuntime, args: Array<out Any?>): Any? = discovery("camera.capabilities", args) {
        CameraScriptValues.capabilities(CameraPluginHost.capabilities(calls.context))
    }

    /**
     * `camera.requestPermission()`: true at once when the plugin holds the camera permission; otherwise opens the
     * permission screen of the plugin (the host has to be visible, `UI_REQUIRES_FOREGROUND`) and waits until the user
     * comes back, at most two minutes; whether the plugin holds the permission then.
     * zh-CN: `camera.requestPermission()`: 插件已持有相机权限时立即为 true; 否则打开插件的授权页 (宿主须可见, 否则 `UI_REQUIRES_FOREGROUND`) 并等待
     * 用户返回, 最多两分钟; 返回此时插件是否持有权限.
     */
    @RhinoRuntimeFunctionInterface
    fun requestPermission(runtime: ScriptRuntime, args: Array<out Any?>): Any? = discovery("camera.requestPermission", args) {
        if (grantedNow()) return@discovery true
        calls.requireForeground("camera.requestPermission")
        if (!CameraPluginHost.requestPermission(calls.context)) return@discovery true
        CameraPermissionWaiter(visible = CameraScriptCalls::isHostVisible, granted = { grantedNow() }).await().granted
    }

    @RhinoRuntimeFunctionInterface
    fun list(runtime: ScriptRuntime, args: Array<out Any?>): Any? = discovery("camera.list", args) {
        CameraPluginHost.listCameras(calls.context).map(CameraScriptValues::cameraInfo)
    }

    /**
     * Runs a discovery call [work] (a plain value, converted on the script thread) in the form its arguments and thread ask
     * for, see above. zh-CN: 按参数与线程选择的形式运行发现类调用 [work] (普通值, 在脚本线程上转换), 见上文.
     */
    private fun discovery(function: String, args: Array<out Any?>, work: suspend () -> Any?): Any? = calls.guarded {
        val callback = CameraScriptCalls.callbackArg(function, args)
        when {
            callback != null -> calls.callback(callback, work).let { Undefined.instance }
            RhinoUtils.isUiThread() -> calls.async(work)
            else -> calls.js(calls.call(work))
        }
    }

    // ------------------------------------------------------------------ sessions

    /**
     * `camera.open(options?)` (appendix A.2). On the UI thread (a ui script) it returns at once and the session connects in
     * the background (roadmap appendix D Q44 (b), see [CameraSession]); elsewhere it returns once the session is open.
     * zh-CN: `camera.open(options?)` (附录 A.2). 在 UI 线程上 (ui 脚本) 立即返回, 会话在后台连接 (路线图附录 D Q44 (b), 见 [CameraSession]); 在其他线程上
     * 会话打开后才返回.
     */
    @RhinoRuntimeFunctionInterface
    fun open(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsAtMost(args, 1) { a ->
            val parsed = options.open(CameraScriptCalls.tree(a.getOrNull(0)))
            openSession(parsed.request, parsed.defaults)
        }
    }

    // ------------------------------------------------------------------ capture

    /** `camera.capture(options?)` (appendix A.1). zh-CN: `camera.capture(options?)` (附录 A.1). */
    @RhinoRuntimeFunctionInterface
    fun capture(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsAtMost(args, 1) { a ->
            val parsed = options.moduleCapture(CameraScriptCalls.tree(a.getOrNull(0)))
            calls.refuseUiThread("camera.capture")
            if (parsed.ui) calls.requireForeground("camera.capture")
            calls.call { capture(parsed) }
        }
    }

    /** `camera.captureAsync(options?)`: the Promise of [capture]. zh-CN: `camera.captureAsync(options?)`: [capture] 的 Promise. */
    @RhinoRuntimeFunctionInterface
    fun captureAsync(runtime: ScriptRuntime, args: Array<out Any?>): Any? {
        val parsed = try {
            ensureArgumentsAtMost(args, 1) { a -> options.moduleCapture(CameraScriptCalls.tree(a.getOrNull(0))) }.also {
                if (it.ui) calls.requireForeground("camera.captureAsync")
            }
        } catch (t: Throwable) {
            return calls.rejected(t)
        }
        return calls.async { capture(parsed) }
    }

    private suspend fun capture(parsed: CameraModuleCapture): Any? {
        val held = service.holding
        if (parsed.ui) {
            // The viewfinder would take the camera from the session of this very script (and stop it, Q7): refused (Q22).
            // zh-CN: 取景页会从本脚本自己的会话手中接管相机 (并因此停止脚本, Q7): 拒绝 (Q22).
            if (held != null) throw busy(held.holder)
            return CameraPluginHost.openCaptureUi(calls.context, parsed.capture, decode = true)?.toImage(scriptRuntime)
        }
        if (held != null) {
            if (parsed.lensGiven) {
                throw CameraScriptOptions.invalid("camera.capture: facing / id cannot be chosen while this script holds a camera session; use the capture of that session")
            }
            return held.captureWith(parsed.capture)
        }
        val client = CameraPluginHost.openSession(calls.context, parsed.open.copy(holderLabel = holderLabel()), QUIET_LISTENER)
        return try {
            client.capture(parsed.capture, decode = true).toImage(scriptRuntime)
        } finally {
            client.close()
        }
    }

    private fun openSession(request: CameraOpenRequest, defaults: CameraSessionDefaults): CameraSession {
        val label = holderLabel()
        val checked = request.copy(holderLabel = label).validated()
        val session = CameraSession(calls, defaults, label) { service.unregister(it) }
        if (RhinoUtils.isUiThread()) {
            // The binding of the plugin answers on the main thread, so the main thread must not wait for the open (Q44 (b)).
            // zh-CN: 插件绑定在主线程上应答, 因此主线程不能等待打开 (Q44 (b)).
            session.connectInBackground { CameraPluginHost.openSession(calls.context, checked, session.listener) }
            service.register(session)
            return session
        }
        session.attach(calls.call { CameraPluginHost.openSession(calls.context, checked, session.listener) })
        service.register(session)
        return session
    }

    /** The script path, the `holderLabel` of the sessions of this script (roadmap appendix D Q7). zh-CN: 脚本路径, 即本脚本会话的 `holderLabel` (路线图附录 D Q7). */
    private fun holderLabel(): String? = runCatching { scriptRuntime.engines.myEngine().sourcePath }.getOrNull()?.takeIf { it.isNotBlank() }


    private suspend fun grantedNow(): Boolean = CameraPluginHost.capabilities(calls.context).permissionGranted == true

    private fun busy(holder: String?): CameraPluginException = CameraPluginException(
        CameraError(CameraErrorCodes.CAMERA_BUSY, "this script holds a camera session; close it before the viewfinder of the plugin", holder = holder),
    )

    private companion object {
        /** The listener of the short session of `capture`: its events have no script listener. zh-CN: `capture` 临时会话的监听器: 其事件没有脚本监听器. */
        val QUIET_LISTENER = object : CameraSessionListener {
            override fun onStateChanged(state: Map<String, Any?>) = Unit
            override fun onError(error: CameraError) = Unit
            override fun onClosed(close: CameraClose) = Unit
        }
    }
}
