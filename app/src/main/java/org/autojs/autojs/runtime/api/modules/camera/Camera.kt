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
import org.autojs.plugin.camera.api.CameraErrorCodes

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

    /** Never shows the missing-plugin guide: a probe, not a use. zh-CN: 从不显示缺失插件引导: 这是探测, 不是使用. */
    @RhinoRuntimeFunctionInterface
    fun isAvailable(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) { calls.call { MissingPluginGuide.quietly { CameraPluginHost.isAvailable(calls.context) } } }
    }

    @RhinoRuntimeFunctionInterface
    fun capabilities(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) { calls.js(CameraScriptValues.capabilities(calls.call { CameraPluginHost.capabilities(calls.context) })) }
    }

    /**
     * `camera.requestPermission()`: true at once when the plugin holds the camera permission; otherwise opens the
     * permission screen of the plugin (the host has to be visible, `UI_REQUIRES_FOREGROUND`) and waits until the user
     * comes back, at most two minutes; whether the plugin holds the permission then.
     * zh-CN: `camera.requestPermission()`: 插件已持有相机权限时立即为 true; 否则打开插件的授权页 (宿主须可见, 否则 `UI_REQUIRES_FOREGROUND`) 并等待
     * 用户返回, 最多两分钟; 返回此时插件是否持有权限.
     */
    @RhinoRuntimeFunctionInterface
    fun requestPermission(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) {
            if (permissionGranted()) return@ensureArgumentsIsEmpty true
            calls.refuseUiThread("camera.requestPermission")
            calls.requireForeground("camera.requestPermission")
            val launched = calls.call { CameraPluginHost.requestPermission(calls.context) }
            if (!launched) return@ensureArgumentsIsEmpty true
            calls.call { CameraPermissionWaiter(visible = CameraScriptCalls::isHostVisible, granted = { grantedNow() }).await() }.granted
        }
    }

    @RhinoRuntimeFunctionInterface
    fun list(runtime: ScriptRuntime, args: Array<out Any?>): Any? = calls.guarded {
        ensureArgumentsIsEmpty(args) { calls.js(calls.call { CameraPluginHost.listCameras(calls.context) }.map(CameraScriptValues::cameraInfo)) }
    }

    // ------------------------------------------------------------------ sessions

    /** `camera.open(options?)` (appendix A.2). zh-CN: `camera.open(options?)` (附录 A.2). */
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
        val session = CameraSession(calls, defaults, label) { service.unregister(it) }
        val client = calls.call { CameraPluginHost.openSession(calls.context, request.copy(holderLabel = label), session.listener) }
        session.attach(client)
        service.register(session)
        return session
    }

    /** The script path, the `holderLabel` of the sessions of this script (roadmap appendix D Q7). zh-CN: 脚本路径, 即本脚本会话的 `holderLabel` (路线图附录 D Q7). */
    private fun holderLabel(): String? = runCatching { scriptRuntime.engines.myEngine().sourcePath }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun permissionGranted(): Boolean = calls.call { grantedNow() }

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
