package org.autojs.autojs.engine

import android.content.ContextWrapper
import android.graphics.Bitmap
import org.autojs.autojs.runtime.exception.PackagedAppUnavailable
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * The plugin modules of the Node / Bun bridges as a packaged application answers them (docs/inrt-slim/ROADMAP.md D54, D56,
 * P6.24, Q179 A): [NodeBridgePluginModules.PACKAGED_APP] answers every method of camera, gallery, terminal and plugin tools
 * with a failure in the module's error shape, the code [PackagedAppUnavailable.CODE] (with the family prefix where the module
 * prefixes its codes) and the "only available in AutoJs6" text of the member; installer answers `{error}` and yolo throws a
 * coded exception, the shapes the facades already map; the terminal provider is unavailable. The method tables stay in main.
 *
 * zh-CN: 打包应用对 Node / Bun 桥插件模块的应答 (docs/inrt-slim/ROADMAP.md D54, D56, P6.24, Q179 A): [NodeBridgePluginModules.PACKAGED_APP] 对
 * camera, gallery, terminal 与 plugin tools 的每个方法都以模块自己的错误形状失败, 错误码为 [PackagedAppUnavailable.CODE] (模块给错误码加族前缀的照加),
 * 文字为该成员的 "只在 AutoJs6 中可用"; installer 应答 `{error}`, yolo 抛出带码异常, 均为门面已能映射的形状; 终端提供者不可用. 方法表留在 main.
 */
class NodeBridgePluginModulesTest {

    private val context = object : ContextWrapper(null) {
        override fun getApplicationContext() = this
    }

    private val modules = NodeBridgePluginModules.PACKAGED_APP

    private val noFile: (String) -> File? = { null }

    private fun request(module: String, method: String, vararg args: Any?) =
        NodeBridgeRequest(id = "r1", module = module, method = method, argsJson = JSONArray(args.toList()).toString(), timeoutMs = 1_000)

    private fun NodeBridgePluginModules.Client.answer(request: NodeBridgeRequest): NodeBridgeError {
        val replies = mutableListOf<NodeBridgeResponse>()
        dispatch(request) { replies += it }
        assertEquals("exactly one reply", 1, replies.size)
        val response = replies.single()
        assertEquals(request.id, response.id)
        assertFalse(response.ok)
        return response.error!!
    }

    private fun assertError(error: NodeBridgeError, name: String, code: String, module: String, method: String, title: String) {
        assertEquals(name, error.name)
        assertEquals(code, error.code)
        assertEquals(module, error.module)
        assertEquals(method, error.method)
        assertEquals(PackagedAppUnavailable.message(title), error.message)
        assertEquals(NodeBridgeErrorCategory.UNAVAILABLE, error.category)
    }

    @Test
    fun cameraAndGalleryFailEveryMethodWithTheirPrefix() {
        val camera = modules.camera(context, noFile, { null }, NoImages)
        val start = camera.answer(request(NodeBridgeModules.CAMERA, "start", "c1", "capture", JSONObject()))
        assertError(start, "Error", "ERR_AUTOJS6_CAMERA_${PackagedAppUnavailable.CODE}", NodeBridgeModules.CAMERA, "start", "camera.capture")
        NodeBridgePluginModules.CAMERA_METHODS.filter { it != "start" }.forEach { method ->
            assertError(camera.answer(request(NodeBridgeModules.CAMERA, method, "c1")), "Error", "ERR_AUTOJS6_CAMERA_${PackagedAppUnavailable.CODE}", NodeBridgeModules.CAMERA, method, "camera")
        }
        camera.closeClient("c1")
        camera.close()
        val gallery = modules.gallery(context, noFile)
        assertError(
            gallery.answer(request(NodeBridgeModules.GALLERY, "start", "g1", "pick", JSONObject())),
            "Error", "ERR_AUTOJS6_GALLERY_${PackagedAppUnavailable.CODE}", NodeBridgeModules.GALLERY, "start", "gallery.pick",
        )
        // A start without an operation names the module.
        assertError(gallery.answer(request(NodeBridgeModules.GALLERY, "start")), "Error", "ERR_AUTOJS6_GALLERY_${PackagedAppUnavailable.CODE}", NodeBridgeModules.GALLERY, "start", "gallery")
        assertError(gallery.answer(request(NodeBridgeModules.GALLERY, "poll", "g1")), "Error", "ERR_AUTOJS6_GALLERY_${PackagedAppUnavailable.CODE}", NodeBridgeModules.GALLERY, "poll", "gallery")
        gallery.close()
    }

    /** Q179 A: the state queries fail too at the transport level; the facades map them in P6.26. */
    @Test
    fun terminalAndPluginToolsFailEveryMethod() {
        val terminal = modules.terminal(context, null)
        NodeBridgePluginModules.TERMINAL_METHODS.forEach { method ->
            assertError(terminal.answer(request(NodeBridgeModules.TERMINAL, method)), "TerminalError", PackagedAppUnavailable.CODE, NodeBridgeModules.TERMINAL, method, "terminal.$method")
        }
        terminal.close()
        val work = Files.createTempDirectory("plugin-modules").toFile()
        try {
            val tools = modules.pluginTools(context, NodeBridgeModelPathPolicy(work, null) { false }, "node") { error("no capture") }
            listOf("list", "providers", "call").forEach { method ->
                assertError(tools.answer(request(NodeBridgeModules.PLUGIN_TOOLS, method)), "Error", "ERR_AUTOJS6_PLUGIN_TOOLS_${PackagedAppUnavailable.CODE}", NodeBridgeModules.PLUGIN_TOOLS, method, "plugins.tools.$method")
            }
            tools.close()
        } finally {
            work.deleteRecursively()
        }
        assertFalse(modules.terminalAvailable(context))
    }

    @Test
    fun installerAnswersAnInstallerError() {
        val installer = modules.installer(context, noFile)
        listOf("install", "status", "authorizerAvailable").forEach { method ->
            val answer = installer.invoke(method, JSONArray()) as JSONObject
            assertFalse(answer.has("value"))
            val error = answer.getJSONObject("error")
            assertEquals(PackagedAppUnavailable.CODE, error.getString("code"))
            assertEquals(PackagedAppUnavailable.message("installer.$method"), error.getString("message"))
            assertFalse(error.getBoolean("retryable"))
            listOf("status", "systemMessage", "packageName", "authorizer").forEach { key -> assertTrue("$method $key", error.isNull(key)) }
        }
        installer.close()
    }

    @Test
    fun yoloThrowsACodedException() {
        val yolo = modules.yolo(context, noFile) { error("no image") }
        listOf("load", "detect", "close").forEach { method ->
            val error = assertThrows(RuntimeAutomationBridge.CodedException::class.java) { yolo.invoke(method, JSONArray()) }
            assertEquals("${PackagedAppUnavailable.CODE}: ${PackagedAppUnavailable.message("yolo.$method")}", error.message)
        }
        yolo.close()
    }

    /**
     * The plugin parts of the modules packaged apps can partly use (P6.26, D55): the processing of `video` / `audio` is the
     * packaged app's, `batch_rename` opens clients (its history members answer the empty journal, Q222,
     * PackagedAppBatchRenameBridgeTest) and the `ai.agent` runs are never created outside AutoJs6.
     * zh-CN: 打包应用中也能部分使用的模块的插件部分 (P6.26, D55): `video` / `audio` 的加工是打包应用的实现, `batch_rename` 照常打开客户端 (历史成员按空日志应答, Q222,
     * 见 PackagedAppBatchRenameBridgeTest), `ai.agent` 的运行在 AutoJs6 之外不会被创建.
     */
    @Test
    fun partiallyUsableModulesAnswerAsPackagedApps() {
        assertSame(RuntimeMediaStudioProcessing.PACKAGED_APP, modules.mediaStudioProcessing(context) { _, _ -> JSONObject() })
        val batchRename = modules.batchRename(context, noFile)
        val replies = mutableListOf<NodeBridgeResponse>()
        batchRename.dispatch(request("batch_rename", "open")) { replies += it }
        assertTrue(replies.single().ok)
        batchRename.close()
        assertThrows(IllegalStateException::class.java) { modules.agentHostRuns().create(context, "/sdcard", null) }
    }

    @Test
    fun theRegisteredDelegateReplacesTheDefault() {
        val previous = NodeBridgePluginModules.delegate
        val host = object : NodeBridgePluginModules.Delegate {
            override fun terminalAvailable(context: android.content.Context) = true
        }
        try {
            NodeBridgePluginModules.register(host)
            assertSame(host, NodeBridgePluginModules.delegate)
            assertTrue(NodeBridgePluginModules.delegate.terminalAvailable(context))
            // What a delegate leaves out still answers as a packaged application.
            val error = NodeBridgePluginModules.delegate.terminal(context, null).answer(request(NodeBridgeModules.TERMINAL, "state"))
            assertEquals(PackagedAppUnavailable.CODE, error.code)
        } finally {
            NodeBridgePluginModules.register(previous)
        }
    }

    /** The method tables stay in main for both flavors; the app flavor's bridges use them (NodeBridgePluginMethodTablesTest). */
    @Test
    fun methodTablesStayInMain() {
        assertEquals(setOf("open", "start", "poll", "cancel", "close", "frame", "recycle"), NodeBridgePluginModules.CAMERA_METHODS)
        assertEquals(19, NodeBridgePluginModules.CAMERA_OPERATIONS.size)
        assertEquals(17, NodeBridgePluginModules.TERMINAL_METHODS.size)
    }

    private object NoImages : NodeBridgePluginModules.Images {
        override fun register(bitmap: Bitmap, source: String): JSONObject = error("not used")
        override fun isActive(id: String) = false
        override fun recycle(id: String) = Unit
    }

}
