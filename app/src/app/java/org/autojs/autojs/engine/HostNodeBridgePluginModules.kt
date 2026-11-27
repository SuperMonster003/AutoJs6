package org.autojs.autojs.engine

import android.content.Context
import android.graphics.Bitmap
import org.autojs.autojs.core.plugin.terminal.TerminalPluginInspector
import org.json.JSONObject
import java.io.File

/**
 * The Node / Bun bridge modules of AutoJs6 (docs/inrt-slim/ROADMAP.md D54, D56, P6.24): adapters over the existing bridges
 * ([RuntimeCameraBridge], [RuntimeGalleryBridge], [RuntimeTerminalBridge], [NodeBridgePluginToolsBridge],
 * [RuntimeInstallerBridge], [RuntimeYoloBridge]) and the plugin parts of `video` / `audio`, `batch_rename` and `ai.agent`
 * ([RuntimeMediaStudioPluginProcessing], [RuntimeBatchRenameBridge], [RuntimeAgentPluginRuns], P6.26, D55), registered by
 * `FlavorRegistrations.install`. In P6.24 it is in main and both
 * flavors register it, so nothing changes; P6.25 moves it with the bridges to the app flavor and the inrt registration goes,
 * which leaves a packaged app with [NodeBridgePluginModules.PACKAGED_APP].
 *
 * zh-CN: AutoJs6 的 Node / Bun 桥模块 (docs/inrt-slim/ROADMAP.md D54, D56, P6.24): 对现有各桥 ([RuntimeCameraBridge], [RuntimeGalleryBridge],
 * [RuntimeTerminalBridge], [NodeBridgePluginToolsBridge], [RuntimeInstallerBridge], [RuntimeYoloBridge]) 的适配, 以及 `video` / `audio`,
 * `batch_rename` 与 `ai.agent` 的插件部分 ([RuntimeMediaStudioPluginProcessing], [RuntimeBatchRenameBridge], [RuntimeAgentPluginRuns], P6.26, D55),
 * 由 `FlavorRegistrations.install` 登记. P6.24 中它在 main 且两个风味都登记, 因此行为不变; P6.25 把它连同各桥搬到 app 风味并删除 inrt 的登记, 打包应用随之使用
 * [NodeBridgePluginModules.PACKAGED_APP].
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
internal object HostNodeBridgePluginModules : NodeBridgePluginModules.Delegate {

    override fun camera(
        context: Context,
        resolveFile: (String) -> File?,
        holder: () -> String?,
        images: NodeBridgePluginModules.Images,
    ): NodeBridgePluginModules.Client {
        val bridge = RuntimeCameraBridge(context, resolveFile, holder, images)
        return object : NodeBridgePluginModules.Client {
            override fun dispatch(request: NodeBridgeRequest, reply: (NodeBridgeResponse) -> Unit) = bridge.route(request, reply)
            override fun closeClient(id: String) {
                bridge.closeClient(id)
            }
            override fun close() = bridge.close()
        }
    }

    override fun gallery(context: Context, resolveFile: (String) -> File?): NodeBridgePluginModules.Client {
        val bridge = RuntimeGalleryBridge(context, resolveFile)
        return object : NodeBridgePluginModules.Client {
            override fun dispatch(request: NodeBridgeRequest, reply: (NodeBridgeResponse) -> Unit) = bridge.dispatch(request, reply)
            override fun closeClient(id: String) {
                bridge.closeClient(id)
            }
            override fun close() = bridge.close()
        }
    }

    override fun terminal(context: Context, cwd: String?): NodeBridgePluginModules.Client {
        val bridge = RuntimeTerminalBridge(context, cwd)
        return object : NodeBridgePluginModules.Client {
            override fun dispatch(request: NodeBridgeRequest, reply: (NodeBridgeResponse) -> Unit) = bridge.dispatch(request, reply)
            override fun close() = bridge.close()
        }
    }

    override fun pluginTools(
        context: Context,
        policy: NodeBridgeModelPathPolicy,
        engineName: String,
        captureScreen: (Long) -> Bitmap,
    ): NodeBridgePluginModules.Client {
        val bridge = NodeBridgePluginToolsBridge(
            context = context,
            paths = PluginToolPaths.of(policy),
            consumer = NodeBridgePluginToolsBridge.consumerOf(engineName),
            captureScreen = captureScreen,
        )
        return object : NodeBridgePluginModules.Client {
            override fun dispatch(request: NodeBridgeRequest, reply: (NodeBridgeResponse) -> Unit) = bridge.dispatch(request, reply)
            override fun close() = bridge.destroy()
        }
    }

    override fun installer(context: Context, resolveFile: (String) -> File?): NodeBridgePluginModules.Invoker =
        RuntimeInstallerBridge(context, resolveFile)

    override fun yolo(context: Context, resolveFile: (String) -> File?, bitmapOf: (String) -> Bitmap): NodeBridgePluginModules.Invoker =
        RuntimeYoloBridge(context, resolveFile, bitmapOf)

    override fun terminalAvailable(context: Context): Boolean =
        runCatching { TerminalPluginInspector.inspect(context).available }.getOrDefault(false)

    override fun mediaStudioProcessing(context: Context, registerImage: (Bitmap, String) -> JSONObject): RuntimeMediaStudioProcessing =
        RuntimeMediaStudioPluginProcessing(context, registerImage)

    override fun batchRename(context: Context, resolveFile: (String) -> File?): NodeBridgePluginModules.Client =
        NodeBridgePluginModules.clientOf(RuntimeBatchRenameBridge(context, resolveFile))

    override fun agentHostRuns(): RuntimeAgentHostRuns.Factory = RuntimeAgentPluginRuns.FACTORY

}
