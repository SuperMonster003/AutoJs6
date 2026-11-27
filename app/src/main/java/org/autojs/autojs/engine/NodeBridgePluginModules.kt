package org.autojs.autojs.engine

import android.content.Context
import android.graphics.Bitmap
import org.autojs.autojs.runtime.exception.PackagedAppUnavailable
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.File

/**
 * The Node / Bun bridge capabilities of the plugin modules that only AutoJs6 has (`camera`, `gallery`, `terminal`,
 * `plugin_tools`, `installer`, `yolo`; docs/inrt-slim/ROADMAP.md D54, D56, P6.24), and of the plugin parts of the modules
 * that packaged apps can partly use (`video` / `audio`, `batch_rename`, `ai.agent`; P6.26, D55): the bridges get the per-execution client
 * of each module from the registered [Delegate] instead of creating it, and the method tables the transport checks stay
 * here ([CAMERA_METHODS], [TERMINAL_METHODS]), so the shared code keeps answering requests when the implementations are not
 * there. The default [PACKAGED_APP] answers every request with the module's own error shape and the code
 * [PackagedAppUnavailable.CODE] ("only available in AutoJs6"), as the placeholder modules of Rhino do. The app flavor's
 * `FlavorRegistrations` registers `HostNodeBridgePluginModules` (app flavor source set, with the module implementations,
 * P6.25, D63); a packaged application registers nothing and keeps [PACKAGED_APP].
 *
 * zh-CN: 只有 AutoJs6 才有的插件模块 (`camera`, `gallery`, `terminal`, `plugin_tools`, `installer`, `yolo`; docs/inrt-slim/ROADMAP.md D54,
 * D56, P6.24), 以及打包应用中也能部分使用的模块 (`video` / `audio`, `batch_rename`, `ai.agent`; P6.26, D55) 的插件部分, 其 Node / Bun 桥能力: 各桥从已登记的 [Delegate] 取得每次执行的模块客户端, 不再自己创建; 传输层核对的方法表留在这里
 * ([CAMERA_METHODS], [TERMINAL_METHODS]), 因此实现不在时共用代码仍能应答请求. 默认值 [PACKAGED_APP] 以模块原有的错误形状与错误码
 * [PackagedAppUnavailable.CODE] ("只在 AutoJs6 中可用") 应答每个请求, 与 Rhino 的占位模块一致. app 风味的 `FlavorRegistrations` 登记
 * `HostNodeBridgePluginModules` (与各模块实现一起在 app 风味源集中, P6.25, D63); 打包应用不登记, 沿用 [PACKAGED_APP].
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
internal object NodeBridgePluginModules {

    /** The pull of a camera frame. zh-CN: 拉取一帧相机画面. */
    const val CAMERA_FRAME = "frame"

    /** The recycling of a camera frame or picture. zh-CN: 回收相机帧或照片. */
    const val CAMERA_RECYCLE = "recycle"

    /** The operations a camera client starts. zh-CN: 相机客户端可启动的操作. */
    @JvmField
    val CAMERA_OPERATIONS: Set<String> = setOf(
        "isAvailable", "capabilities", "list", "requestPermission", "capture", "openSession",
        "session.analyze", "session.stopAnalysis", "session.capture", "session.torch", "session.flashMode", "session.zoom",
        "session.zoomLinear", "session.exposure", "session.zoomState", "session.exposureState", "session.focusAt", "session.state",
        "session.close",
    )

    /** The camera bridge methods (transport level), all under the camera grant. zh-CN: 相机桥接方法 (传输层), 均属相机授权. */
    @JvmField
    val CAMERA_METHODS: Set<String> = RuntimeOperationClients.METHODS + CAMERA_FRAME + CAMERA_RECYCLE

    /**
     * The terminal bridge methods with their argument counts (api-coverage P3.3, Q227 (a)); see `RuntimeTerminalBridge`.
     * zh-CN: 终端桥接方法及其参数个数 (api-coverage P3.3, Q227 (a)); 见 `RuntimeTerminalBridge`.
     */
    @JvmField
    val TERMINAL_ARITY: Map<String, IntRange> = linkedMapOf(
        "state" to 0..0, "isAvailable" to 0..0, "open" to 0..1, "sessions" to 0..0, "session" to 1..1, "close" to 1..1,
        "closeAll" to 0..0, "show" to 0..1, "exec" to 1..2, "env" to 0..0, "npmRun" to 1..3, "write" to 2..2,
        "waitFor" to 2..4, "waitForStart" to 2..4, "waitForResult" to 1..1, "transcript" to 1..2, "isAlive" to 1..1,
    )

    /** The terminal bridge methods. zh-CN: 终端桥接方法. */
    @JvmField
    val TERMINAL_METHODS: Set<String> = TERMINAL_ARITY.keys

    /**
     * One execution's client of a plugin module that answers asynchronously (camera, gallery, terminal, plugin tools).
     * zh-CN: 一次执行的插件模块客户端, 异步应答 (camera, gallery, terminal, plugin tools).
     */
    interface Client : Closeable {

        /** Answers [request] through [reply], exactly once. zh-CN: 经 [reply] 应答 [request], 恰好一次. */
        fun dispatch(request: NodeBridgeRequest, reply: (NodeBridgeResponse) -> Unit)

        /**
         * Closes the operation client [id] of a script or worker that ended (the late replies of a cancelled `open`).
         * zh-CN: 关闭已结束的脚本或 Worker 的操作客户端 [id] (被取消的 `open` 迟到的应答).
         */
        fun closeClient(id: String) = Unit

    }

    /**
     * One execution's part of a synchronous family of the system or automation bridge (installer, yolo): the value of a
     * call, or a thrown failure.
     * zh-CN: 系统或自动化桥中同步族的一次执行部分 (installer, yolo): 调用的值, 或抛出的失败.
     */
    interface Invoker : Closeable {

        /** The value of [method] with [args]. zh-CN: [method] 以 [args] 调用的值. */
        fun invoke(method: String, args: JSONArray): Any?

    }

    /**
     * The image handles of the execution (those of the `images` bridge domain), as the camera client uses them.
     * zh-CN: 本次执行的图像句柄 (即 `images` 桥接域的句柄), 相机客户端按下列方式使用.
     */
    interface Images {

        /** Registers [bitmap] as a handle of the execution and answers it (`{id, __autojs6ImageHandle, ...}`). zh-CN: 把 [bitmap] 登记为本次执行的句柄并返回该句柄 (`{id, __autojs6ImageHandle, ...}`). */
        fun register(bitmap: Bitmap, source: String): JSONObject

        /** Whether [id] names an active handle of the execution. zh-CN: [id] 是否为本次执行的有效句柄. */
        fun isActive(id: String): Boolean

        /** Recycles the handle [id]; nothing happens when it is no longer active. zh-CN: 回收句柄 [id]; 已失效时不做任何事. */
        fun recycle(id: String)

    }

    /**
     * The factories of the module clients. Every default answers as a packaged application ([PACKAGED_APP]), so a delegate
     * overrides the modules it has.
     * zh-CN: 模块客户端的工厂. 每个默认实现都按打包应用应答 ([PACKAGED_APP]), 因此委托只需覆盖它拥有的模块.
     */
    interface Delegate {

        /** The camera client; [holder] names the script that holds the camera. zh-CN: 相机客户端; [holder] 给出持有相机的脚本. */
        fun camera(context: Context, resolveFile: (String) -> File?, holder: () -> String?, images: Images): Client =
            unavailableClient { request -> operationClientError("camera", "CAMERA", request) }

        /** The gallery client. zh-CN: 图库客户端. */
        fun gallery(context: Context, resolveFile: (String) -> File?): Client =
            unavailableClient { request -> operationClientError("gallery", "GALLERY", request) }

        /** The terminal client; [cwd] is the working directory of new sessions. zh-CN: 终端客户端; [cwd] 为新会话的工作目录. */
        fun terminal(context: Context, cwd: String?): Client = unavailableClient { request ->
            PackagedAppUnavailable.coded("terminal.${request.method}") { code, message ->
                NodeBridgeError(
                    name = "TerminalError", message = message, code = code, module = request.module, method = request.method,
                    category = NodeBridgeErrorCategory.UNAVAILABLE,
                )
            }
        }

        /**
         * The plugin tools client; [policy] scopes the paths of tool arguments, [engineName] names the consumer, and
         * [captureScreen] takes the screen for image parameters.
         * zh-CN: 插件工具客户端; [policy] 限定工具参数中的路径, [engineName] 决定调用方, [captureScreen] 为图像参数截取屏幕.
         */
        fun pluginTools(context: Context, policy: NodeBridgeModelPathPolicy, engineName: String, captureScreen: (Long) -> Bitmap): Client =
            unavailableClient { request ->
                PackagedAppUnavailable.coded("plugins.tools.${request.method}") { code, message ->
                    NodeBridgeError(
                        message = message, code = "ERR_AUTOJS6_PLUGIN_TOOLS_$code", module = request.module, method = request.method,
                        category = NodeBridgeErrorCategory.UNAVAILABLE,
                    )
                }
            }

        /**
         * The installer family of the system bridge; it answers `{value}` or `{error}` (the fields of `InstallerError`).
         * zh-CN: 系统桥的 installer 族; 应答 `{value}` 或 `{error}` (`InstallerError` 的字段).
         */
        fun installer(context: Context, resolveFile: (String) -> File?): Invoker = unavailableInvoker { method ->
            PackagedAppUnavailable.coded("installer.$method") { code, message ->
                JSONObject().put(
                    "error",
                    JSONObject().put("code", code).put("message", message).put("retryable", false).put("status", JSONObject.NULL)
                        .put("systemMessage", JSONObject.NULL).put("packageName", JSONObject.NULL).put("authorizer", JSONObject.NULL),
                )
            }
        }

        /**
         * The yolo family of the automation bridge; [bitmapOf] reads an image handle of the execution. It fails with a
         * [RuntimeAutomationBridge.CodedException] (`CODE: message`, the facades copy the code to `error.code`).
         * zh-CN: 自动化桥的 yolo 族; [bitmapOf] 读取本次执行的图像句柄. 以 [RuntimeAutomationBridge.CodedException] 失败 (`代码: 消息`,
         * 门面把代码复制到 `error.code`).
         */
        fun yolo(context: Context, resolveFile: (String) -> File?, bitmapOf: (String) -> Bitmap): Invoker = unavailableInvoker { method ->
            throw PackagedAppUnavailable.coded("yolo.$method") { code, message -> RuntimeAutomationBridge.CodedException(code, message) }
        }

        /** Whether the terminal provider is available (`NodeBridgeProviderRegistry`). zh-CN: 终端提供者是否可用 (`NodeBridgeProviderRegistry`). */
        fun terminalAvailable(context: Context): Boolean = false

        /**
         * The part of `video` / `audio` that needs the 3-Slate Studio plugin (P6.26, D55); [registerImage] registers a bitmap
         * as an image handle of the execution. The recording methods never reach it.
         * zh-CN: `video` / `audio` 中需要 3-Slate Studio 插件的部分 (P6.26, D55); [registerImage] 把位图登记为本次执行的图像句柄. 录制方法不经过它.
         */
        fun mediaStudioProcessing(context: Context, registerImage: (Bitmap, String) -> JSONObject): RuntimeMediaStudioProcessing =
            RuntimeMediaStudioProcessing.PACKAGED_APP

        /**
         * The `files.batchRename` client (P6.26, D55): a packaged app answers the history members with the empty journal and
         * the plugin members with `PACKAGED_APP_UNAVAILABLE` (Q222, [PackagedAppBatchRenameBridge]).
         * zh-CN: `files.batchRename` 客户端 (P6.26, D55): 打包应用以空日志应答历史成员, 以 `PACKAGED_APP_UNAVAILABLE` 应答插件成员 (Q222,
         * [PackagedAppBatchRenameBridge]).
         */
        fun batchRename(context: Context, resolveFile: (String) -> File?): Client = clientOf(PackagedAppBatchRenameBridge())

        /**
         * The `ai.agent` runs AutoJs6 owns for the clients of [RuntimeAgentBridge] (P6.26, D55). The bridge creates them only in
         * the host; a packaged app gives the calls to the installed AutoJs6 ([RuntimeAgentRemote]), so the default is never used.
         * zh-CN: AutoJs6 为 [RuntimeAgentBridge] 的客户端持有的 `ai.agent` 运行 (P6.26, D55). 桥接只在宿主中创建它们; 打包应用把调用交给已安装的 AutoJs6
         * ([RuntimeAgentRemote]), 因此默认实现不会被用到.
         */
        fun agentHostRuns(): RuntimeAgentHostRuns.Factory = RuntimeAgentHostRuns.Factory { _, _, _ ->
            throw IllegalStateException("The ai.agent runs are only owned by AutoJs6")
        }

    }

    /** A packaged application: none of these modules. zh-CN: 打包应用: 没有这些模块. */
    @JvmField
    val PACKAGED_APP: Delegate = object : Delegate {}

    @Volatile
    private var current: Delegate = PACKAGED_APP

    /** The registered modules, [PACKAGED_APP] until a flavor registers its own. zh-CN: 已登记的模块, 风味登记之前为 [PACKAGED_APP]. */
    @JvmStatic
    val delegate: Delegate
        get() = current

    /** Called by `FlavorRegistrations` with the modules of the flavor. zh-CN: 由 `FlavorRegistrations` 以本风味的模块调用. */
    @JvmStatic
    fun register(delegate: Delegate) {
        current = delegate
    }

    /**
     * The failure of an operation client family (`ERR_AUTOJS6_<PREFIX>_<code>`, as `RuntimeOperationClients` answers); the
     * title names the operation a `start` asks for.
     * zh-CN: 操作客户端族的失败 (`ERR_AUTOJS6_<前缀>_<代码>`, 与 `RuntimeOperationClients` 的应答一致); 标题为 `start` 所请求的操作.
     */
    private fun operationClientError(title: String, prefix: String, request: NodeBridgeRequest): NodeBridgeError {
        val operation = if (request.method == "start") runCatching { JSONArray(request.argsJson).optString(1) }.getOrDefault("") else ""
        return PackagedAppUnavailable.coded(if (operation.isNotBlank()) "$title.$operation" else title) { code, message ->
            NodeBridgeError(
                code = "ERR_AUTOJS6_${prefix}_$code", message = message, module = request.module, method = request.method,
                category = NodeBridgeErrorCategory.UNAVAILABLE,
            )
        }
    }

    /** The [Client] of an operation client family. zh-CN: 操作客户端族的 [Client]. */
    @JvmStatic
    fun clientOf(bridge: RuntimeOperationClients<*>): Client = object : Client {
        override fun dispatch(request: NodeBridgeRequest, reply: (NodeBridgeResponse) -> Unit) = bridge.dispatch(request, reply)
        override fun closeClient(id: String) {
            bridge.closeClient(id)
        }
        override fun close() = bridge.close()
    }

    private fun unavailableClient(error: (NodeBridgeRequest) -> NodeBridgeError): Client = object : Client {
        override fun dispatch(request: NodeBridgeRequest, reply: (NodeBridgeResponse) -> Unit) = reply(NodeBridgeResponse.failure(request.id, error(request)))
        override fun close() = Unit
    }

    private fun unavailableInvoker(answer: (String) -> Any?): Invoker = object : Invoker {
        override fun invoke(method: String, args: JSONArray): Any? = answer(method)
        override fun close() = Unit
    }

}
