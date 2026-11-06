package org.autojs.autojs.engine

import android.content.Context
import android.graphics.Bitmap
import org.autojs.autojs.core.plugin.camera.CameraCapture
import org.autojs.autojs.core.plugin.camera.CameraClose
import org.autojs.autojs.core.plugin.camera.CameraError
import org.autojs.autojs.core.plugin.camera.CameraErrorMapper
import org.autojs.autojs.core.plugin.camera.CameraFrameListener
import org.autojs.autojs.core.plugin.camera.CameraPluginException
import org.autojs.autojs.core.plugin.camera.CameraPluginHost
import org.autojs.autojs.core.plugin.camera.CameraSessionClient
import org.autojs.autojs.core.plugin.camera.CameraSessionListener
import org.autojs.autojs.core.plugin.concurrentSnapshot
import org.autojs.autojs.core.plugin.guide.MissingPluginGuide
import org.autojs.autojs.runtime.api.modules.camera.CameraPermissionWaiter
import org.autojs.autojs.runtime.api.modules.camera.CameraScriptCalls
import org.autojs.autojs.runtime.api.modules.camera.CameraScriptOptions
import org.autojs.autojs.runtime.api.modules.camera.CameraScriptValues
import org.autojs.autojs.runtime.api.modules.camera.CameraSessionDefaults
import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Host side of the `camera` script API for the JS runtimes (3-Prism Camera roadmap P1.5, appendix D Q21 (a)): the option
 * rules ([CameraScriptOptions]), values ([CameraScriptValues]) and error codes of Rhino's `camera`, Node and Bun sharing it.
 *
 * - Calls that reach the plugin are operations of a client ([RuntimeOperationClients]): `start` launches one, `poll`
 *   drains its `resolve` / `reject`. `openSession` resolves `{id, holder, features}`; the id then names the session in the
 *   `session.*` operations and in its event stream, which carries `error({code, message})` and the terminal `close(reason)`.
 * - Frames are pulled, not pushed: `frame(sessionId)` answers at once with the newest frame of the running analysis as an
 *   image handle of the execution plus the metadata of appendix A.3, or null when no frame waits. The host copies the frame
 *   and gives the buffer back to the plugin before it answers; frames that arrive between two pulls replace each other
 *   (`meta.dropped` counts them). The facade recycles the handle when the frame callback returns (D11). OCR, barcode and
 *   YOLO take the handle as it is, so no pixels cross the transport.
 * - Pictures (`capture`, `session.capture`) answer an image handle too, null when the user leaves the viewfinder.
 * - `recycle(image)` frees a frame or picture handle of this bridge with the camera grant alone (appendix D Q31 (b)): Bun's
 *   facade recycles every frame with it, so the frame loop needs no image grant ([CameraImageHandles]).
 * - There is no `preview` here: a JS runtime has no `SurfaceView` (the facade answers `UNSUPPORTED`).
 * - `close("pluginUi")` (the viewfinder of the plugin took the camera) is the facade's cue to end the script (Q7 = (a)).
 *
 * Closing a client (the script or Worker ended) closes the sessions it opened, as at Rhino's script exit.
 *
 * zh-CN: JS 运行时的 `camera` 脚本 API 宿主侧 (3-Prism Camera 路线图 P1.5, 附录 D Q21 (a)): 选项规则 ([CameraScriptOptions]), 值 ([CameraScriptValues]) 与错误码同
 * Rhino 的 `camera`, Node 与 Bun 共用.
 *
 * - 会调用插件的方法都是客户端的操作 ([RuntimeOperationClients]): `start` 启动, `poll` 取回其 `resolve` / `reject`. `openSession` 解析为 `{id, holder, features}`;
 *   此后该 id 在 `session.*` 操作与会话事件流中指代会话, 事件流携带 `error({code, message})` 与终结的 `close(reason)`.
 * - 帧由脚本拉取而非推送: `frame(sessionId)` 立即应答, 返回进行中分析的最新一帧 (本次执行的图像句柄加附录 A.3 的元数据), 没有等待中的帧时为 null. 宿主在应答前拷贝该帧并把缓冲
 *   还给插件; 两次拉取之间到达的帧相互替换 (`meta.dropped` 计入). 门面在帧回调返回时回收句柄 (D11). OCR, 条码与 YOLO 直接接受该句柄, 像素不经过传输.
 * - 拍照 (`capture`, `session.capture`) 同样返回图像句柄, 用户离开取景页时为 null.
 * - `recycle(image)` 只凭相机授权回收本桥发出的帧或照片句柄 (附录 D Q31 (b)): Bun 门面用它回收每一帧, 帧循环因此不需要图像授权 ([CameraImageHandles]).
 * - 这里没有 `preview`: JS 运行时没有 `SurfaceView` (门面应答 `UNSUPPORTED`).
 * - `close("pluginUi")` (插件取景页接管了相机) 时由门面结束脚本 (Q7 = (a)).
 *
 * 关闭客户端 (脚本或 Worker 结束) 时关闭它打开的会话, 同 Rhino 的脚本退出.
 */
internal class RuntimeCameraBridge(
    private val context: Context,
    resolve: (String) -> File?,
    private val holder: () -> String?,
    images: Images,
) : RuntimeOperationClients<RuntimeCameraBridge.Owned>(MODULE, ERROR_PREFIX) {

    /**
     * The image handles of the execution (those of the `images` bridge domain), as this bridge uses them.
     * zh-CN: 本次执行的图像句柄 (即 `images` 桥接域的句柄), 本桥按下列方式使用.
     */
    interface Images {
        /** Registers [bitmap] as a handle of the execution and answers it (`{id, __autojs6ImageHandle, ...}`). zh-CN: 把 [bitmap] 登记为本次执行的句柄并返回该句柄 (`{id, __autojs6ImageHandle, ...}`). */
        fun register(bitmap: Bitmap, source: String): JSONObject

        /** Whether [id] names an active handle of the execution. zh-CN: [id] 是否为本次执行的有效句柄. */
        fun isActive(id: String): Boolean

        /** Recycles the handle [id]; nothing happens when it is no longer active. zh-CN: 回收句柄 [id]; 已失效时不做任何事. */
        fun recycle(id: String)
    }

    private val options = CameraScriptOptions { path -> resolve(path)?.path ?: path }

    private val images = CameraImageHandles(images)

    /** The open sessions of this execution by id (the id of their `openSession` operation). zh-CN: 本次执行打开的会话, 以 id (其 `openSession` 操作的 id) 为键. */
    private val sessions = ConcurrentHashMap<String, Session>()

    override val operations = OPERATIONS

    override fun newSession() = Owned()

    override fun errorOf(error: Throwable): Pair<String, String> =
        CameraErrorMapper.fromThrowable(error, CameraErrorMapper.Phase.CALL).let { it.code to it.message }

    /** Cancelling the `openSession` operation ends the session it opened. zh-CN: 取消 `openSession` 操作即结束它打开的会话. */
    override fun onCancel(client: Client, id: String) {
        sessions[id]?.close()
    }

    /**
     * The bridge methods: those of the clients, the pull of a frame and the recycling of a frame or picture.
     * zh-CN: 桥接方法: 客户端的方法, 拉取一帧, 回收帧或照片.
     */
    fun route(request: NodeBridgeRequest, reply: (NodeBridgeResponse) -> Unit) {
        if (request.method != FRAME && request.method != RECYCLE) return dispatch(request, reply)
        try {
            val args = JSONArray(request.argsJson)
            val value: Any? = if (request.method == FRAME) {
                require(args.length() == 1) { "camera.frame takes (sessionId)" }
                session(args.getString(0), FRAME).frame()
            } else {
                if (args.length() != 1) throw CameraScriptOptions.invalid("camera.recycle takes (image), got ${args.length()} arguments")
                images.recycle(args.opt(0))
            }
            reply(NodeBridgeResponse.success(request.id, NodeBridgeJson.valueToJson(JSONObject.wrap(value))))
        } catch (error: Throwable) {
            val (code, message) = errorOf(error)
            reply(NodeBridgeResponse.failure(request.id, NodeBridgeError(code = "ERR_AUTOJS6_${ERROR_PREFIX}_$code", message = message, module = MODULE, method = request.method)))
        }
    }

    /** What one client owns: the ids of the sessions it opened. zh-CN: 一个客户端拥有的对象: 它打开的会话的 id. */
    inner class Owned : java.io.Closeable {
        val ids: MutableSet<String> = ConcurrentHashMap.newKeySet()

        override fun close() {
            ids.concurrentSnapshot().forEach { sessions[it]?.close() }
            ids.clear()
        }
    }

    override suspend fun invoke(client: Client, id: String, method: String, args: JSONArray): Any? = when (method) {
        "isAvailable" -> MissingPluginGuide.quietly { CameraPluginHost.isAvailable(context) }
        "capabilities" -> CameraScriptValues.capabilities(CameraPluginHost.capabilities(context))
        "list" -> CameraPluginHost.listCameras(context).map(CameraScriptValues::cameraInfo)
        "requestPermission" -> requestPermission()
        "capture" -> capture(args)
        "openSession" -> openSession(client, id, args)
        else -> {
            val session = session(args.getString(0), method)
            when (method) {
                "session.analyze" -> session.analyze(options.analyze(tree(args, 1), session.defaults))
                "session.stopAnalysis" -> session.stopAnalysis()
                "session.capture" -> image(session.open(method).capture(options.sessionCapture(tree(args, 1)), decode = true), method)
                "session.torch" -> session.control(method) { it.setTorch(options.booleanValue(tree(args, 1), "torch")) }
                "session.flashMode" -> session.control(method) { it.setFlashMode(options.flashModeValue(tree(args, 1), "flashMode")) }
                "session.zoom" -> session.control(method) { it.setZoom(ratio = options.numberValue(tree(args, 1), "zoom").toFloat()) }
                "session.zoomLinear" -> session.control(method) { it.setZoom(linear = options.numberValue(tree(args, 1), "zoomLinear").toFloat()) }
                "session.exposure" -> session.control(method) { it.setExposure(options.intValue(tree(args, 1), "exposure")) }
                "session.zoomState" -> CameraScriptValues.zoomState(session.open(method).getState())
                "session.exposureState" -> CameraScriptValues.exposureState(session.open(method).getState())
                "session.focusAt" -> session.open(method).focusAt(options.focus(tree(args, 1), tree(args, 2), tree(args, 3)))
                "session.state" -> session.state()
                "session.close" -> session.close().let { true }
                else -> throw IllegalArgumentException("Unknown camera operation: $method")
            }
        }
    }

    private suspend fun requestPermission(): Boolean {
        if (granted()) return true
        if (!CameraScriptCalls.isHostVisible()) {
            throw CameraErrorMapper.failure(CameraErrorCodes.UI_REQUIRES_FOREGROUND, "camera.requestPermission needs AutoJs6 in the foreground")
        }
        if (!CameraPluginHost.requestPermission(context)) return true
        return CameraPermissionWaiter(visible = CameraScriptCalls::isHostVisible, granted = ::granted).await().granted
    }

    private suspend fun granted(): Boolean = CameraPluginHost.capabilities(context).permissionGranted == true

    /** `camera.capture(options?)`: the same three routes as Rhino's (appendix A.1, Q22). zh-CN: `camera.capture(options?)`: 与 Rhino 相同的三条路径 (附录 A.1, Q22). */
    private suspend fun capture(args: JSONArray): Any? {
        val parsed = options.moduleCapture(tree(args, 0))
        val held = sessions.values.concurrentSnapshot().firstOrNull { !it.isClosed }
        if (parsed.ui) {
            if (!CameraScriptCalls.isHostVisible()) {
                throw CameraErrorMapper.failure(CameraErrorCodes.UI_REQUIRES_FOREGROUND, "camera.capture needs AutoJs6 in the foreground")
            }
            if (held != null) {
                throw CameraPluginException(CameraError(CameraErrorCodes.CAMERA_BUSY, "this script holds a camera session; close it before the viewfinder of the plugin", holder = held.holder))
            }
            return image(CameraPluginHost.openCaptureUi(context, parsed.capture, decode = true), "camera.capture")
        }
        if (held != null) {
            if (parsed.lensGiven) {
                throw CameraScriptOptions.invalid("camera.capture: facing / id cannot be chosen while this script holds a camera session; use the capture of that session")
            }
            return image(held.open("camera.capture").capture(parsed.capture, decode = true), "camera.capture")
        }
        val client = CameraPluginHost.openSession(context, parsed.open.copy(holderLabel = holder()), QUIET_LISTENER)
        return try {
            image(client.capture(parsed.capture, decode = true), "camera.capture")
        } finally {
            client.close()
        }
    }

    private suspend fun openSession(client: Client, id: String, args: JSONArray): Any? {
        val parsed = options.open(tree(args, 0))
        val label = holder()
        val session = Session(client, id, parsed.defaults, label)
        sessions[id] = session
        client.session.ids += id
        try {
            session.attach(CameraPluginHost.openSession(context, parsed.request.copy(holderLabel = label), session.listener))
        } catch (error: Throwable) {
            session.forget()
            throw error
        }
        return mapOf("id" to id, "holder" to label, "features" to session.open("openSession").features.sorted())
    }

    private fun session(id: String, label: String): Session = sessions[id]
        ?: throw CameraErrorMapper.failure(CameraErrorCodes.SESSION_CLOSED, "$label: the camera session is closed or belongs to another execution")

    /** A picture as an image handle of the execution, null when there is none. zh-CN: 以本次执行的图像句柄返回照片, 没有照片时为 null. */
    private fun image(capture: CameraCapture?, source: String): JSONObject? = capture?.bitmap?.let { images.register(it, source) }

    /**
     * One camera session of a client. Its events (`error`, `close`) go to the event stream of the `openSession` operation; a
     * script that stops draining them gets no more `error` events, the terminal `close` always comes.
     * zh-CN: 客户端的一个相机会话. 其事件 (`error`, `close`) 进入 `openSession` 操作的事件流; 脚本不再取事件时不再追加 `error` 事件, 终结的 `close` 总会追加.
     */
    private inner class Session(private val client: RuntimeOperationClients<Owned>.Client, private val id: String, val defaults: CameraSessionDefaults, val holder: String?) {

        private val ended = AtomicBoolean(false)

        @Volatile
        private var plugin: CameraSessionClient? = null

        @Volatile
        private var analyzing = false

        @Volatile
        private var lastDropped = 0L

        val isClosed: Boolean get() = ended.get() || plugin?.isClosed != false

        val listener = object : CameraSessionListener {
            override fun onStateChanged(state: Map<String, Any?>) = Unit

            override fun onError(error: CameraError) {
                if (!ended.get() && client.pending(id) < MAX_PENDING_EVENTS) client.emit(id, EVENT_ERROR, mapOf("code" to error.code, "message" to error.message))
            }

            override fun onClosed(close: CameraClose) = ended(close)
        }

        fun attach(value: CameraSessionClient) {
            plugin = value
            if (value.isClosed) value.closeInfo?.let(::ended)
        }

        fun open(label: String): CameraSessionClient {
            val value = plugin
            if (value == null || isClosed) throw CameraErrorMapper.failure(CameraErrorCodes.SESSION_CLOSED, "$label: the camera session is closed")
            return value
        }

        suspend fun analyze(request: org.autojs.autojs.core.plugin.camera.CameraAnalysisRequest): Boolean {
            val value = open("session.analyze")
            analyzing = true
            try {
                value.startAnalysis(request, PULLED_FRAMES)
            } catch (error: Throwable) {
                analyzing = false
                throw error
            }
            return true
        }

        suspend fun stopAnalysis(): Boolean {
            val value = plugin ?: return false
            if (analyzing) lastDropped = value.dropped
            analyzing = false
            if (!value.isClosed) value.stopAnalysis()
            return true
        }

        suspend fun control(label: String, block: suspend (CameraSessionClient) -> Unit): Boolean {
            block(open(label))
            return true
        }

        /** The newest frame as `{image, meta}`, or null (see the class comment). zh-CN: 最新一帧 `{image, meta}`, 或 null (见类注释). */
        fun frame(): Map<String, Any?>? {
            val frame = open(FRAME).takeFrame() ?: return null
            frame.use {
                val image = images.register(it.bitmap, "camera.frame")
                return mapOf(
                    "image" to image,
                    "meta" to CameraScriptValues.frameMeta(
                        seq = it.seq,
                        width = it.width,
                        height = it.height,
                        rotationDegrees = it.rotationDegrees,
                        upright = it.upright,
                        mirrored = it.mirrored,
                        timestampNanos = it.timestampNanos,
                        facing = it.facing,
                        dropped = it.dropped,
                    ),
                )
            }
        }

        suspend fun state(): Map<String, Any?> {
            val value = plugin
            val raw = when {
                value == null -> emptyMap()
                isClosed -> value.lastState
                else -> try {
                    value.getState()
                } catch (e: CameraPluginException) {
                    if (e.code != CameraErrorCodes.SESSION_CLOSED) throw e
                    value.lastState
                }
            }
            return CameraScriptValues.state(raw, isClosed, dropped(), holder)
        }

        private fun dropped(): Long {
            val value = plugin
            return if (analyzing && value != null && !value.isClosed) value.dropped else lastDropped
        }

        /** Ends the session (reason `script`); idempotent. zh-CN: 结束会话 (原因 `script`); 幂等. */
        fun close() {
            val value = plugin
            if (value == null) ended(CameraClose(CameraContract.CLOSE_REASON_SCRIPT, holder)) else value.close()
        }

        /** The opening failed: the session never existed for the script. zh-CN: 打开失败: 对脚本而言该会话从未存在. */
        fun forget() {
            ended.set(true)
            sessions.remove(id, this)
            client.session.ids -= id
        }

        private fun ended(close: CameraClose) {
            if (!ended.compareAndSet(false, true)) return
            plugin?.let { if (analyzing) lastDropped = it.dropped }
            analyzing = false
            sessions.remove(id, this)
            client.session.ids -= id
            client.emit(id, EVENT_CLOSE, close.reason)
        }
    }

    companion object {
        const val MODULE = "camera"
        private const val ERROR_PREFIX = "CAMERA"
        private const val FRAME = "frame"
        private const val RECYCLE = "recycle"
        private const val EVENT_ERROR = "error"
        private const val EVENT_CLOSE = "close"
        private const val MAX_DEPTH = 16

        val OPERATIONS = setOf(
            "isAvailable", "capabilities", "list", "requestPermission", "capture", "openSession",
            "session.analyze", "session.stopAnalysis", "session.capture", "session.torch", "session.flashMode", "session.zoom",
            "session.zoomLinear", "session.exposure", "session.zoomState", "session.exposureState", "session.focusAt", "session.state",
            "session.close",
        )

        /** The bridge methods (transport level), all under the camera grant. zh-CN: 桥接方法 (传输层), 均属相机授权. */
        val methods = METHODS + FRAME + RECYCLE

        /** Frames are pulled with `frame`, so the listener only has to exist. zh-CN: 帧经 `frame` 拉取, 监听器只需存在. */
        private val PULLED_FRAMES = object : CameraFrameListener {
            override fun onFrameAvailable() = Unit
        }

        private val QUIET_LISTENER = object : CameraSessionListener {
            override fun onStateChanged(state: Map<String, Any?>) = Unit
            override fun onError(error: CameraError) = Unit
            override fun onClosed(close: CameraClose) = Unit
        }

        /**
         * Argument [index] as the value tree [CameraScriptOptions] reads (that of a Rhino argument): objects as maps, arrays as
         * lists, numbers as doubles, JSON null as null.
         * zh-CN: 第 [index] 个参数转为 [CameraScriptOptions] 读取的值树 (同 Rhino 参数): 对象为 map, 数组为 list, 数字为 double, JSON null 为 null.
         */
        internal fun tree(args: JSONArray, index: Int): Any? = if (index >= args.length()) null else tree(args.opt(index), 0)

        private fun tree(value: Any?, depth: Int): Any? {
            if (depth > MAX_DEPTH) throw CameraScriptOptions.invalid("camera options nest deeper than $MAX_DEPTH levels")
            return when (value) {
                null, JSONObject.NULL -> null
                is JSONObject -> LinkedHashMap<String, Any?>().also { map -> value.keys().forEach { key -> map[key] = tree(value.opt(key), depth + 1) } }
                is JSONArray -> (0 until value.length()).map { tree(value.opt(it), depth + 1) }
                is Number -> value.toDouble()
                else -> value
            }
        }
    }
}
