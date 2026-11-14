package org.autojs.autojs.core.plugin.debug

import android.content.Context
import org.autojs.autojs.engine.NodeInspectorDebugLaunch
import org.autojs.autojs.engine.NodeInspectorLaunchInfo
import org.autojs.autojs.engine.NodeJsRuntimePluginBridge
import org.autojs.autojs.engine.NodePluginScriptRequest
import org.autojs.autojs.engine.NodePluginScriptResult
import org.autojs.autojs.engine.NodeProjectRunner
import org.autojs.autojs.engine.NodeRuntimeCapabilities
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * The real [DebugNodeLauncher] of `target.launch` engine `node` (3-Probe P2.6): one debug launch is one
 * `NodeJsRuntimePluginBridge.runScript` with `inspectorDebugLaunch` (port 0, the plugin's default frontend wait and
 * timeout action, first-line pause from `stopOnEntry`). No script timeout is sent (Q52 A), so the wait for the frontend
 * and breakpoint pauses never end the script; the execution ends when the script and the frontend are done (Q69 A).
 * zh-CN: `target.launch` 引擎 `node` 的真实 [DebugNodeLauncher] (3-Probe P2.6): 一次调试启动就是一次带 `inspectorDebugLaunch`
 * 的 `NodeJsRuntimePluginBridge.runScript` (端口 0, 插件默认的等前端时间与超时动作, 首行暂停取自 `stopOnEntry`). 不下发脚本
 * 超时 (Q52 A), 等前端与断点暂停都不会结束脚本; 脚本与前端都结束时执行才结束 (Q69 A).
 */
class BridgeDebugNodeLauncher internal constructor(
    private val scratchDirectory: () -> File,
    private val runtime: Runtime,
) : DebugNodeLauncher {

    constructor(context: Context) : this({ context.cacheDir }, BridgeRuntime(context.applicationContext))

    /** The two bridge calls the launcher makes; JVM tests use a fake. zh-CN: 启动器用到的两个桥接调用; JVM 测试用假实现. */
    internal interface Runtime {
        fun run(request: NodePluginScriptRequest, onInspector: (NodeInspectorLaunchInfo) -> Unit): NodePluginScriptResult
        fun cancel(executionId: String): Boolean
    }

    override fun run(program: DebugBrokerProgram, stopOnEntry: Boolean, onStarted: (String) -> Unit, onWaiting: (DebugNodeWaiting) -> Unit): DebugNodeOutcome {
        val request = try {
            requestOf(program, stopOnEntry)
        } catch (e: Exception) {
            // A bad program never reaches the plugin; the broker answers launch_failed with this message.
            // zh-CN: 有问题的程序不会到达插件; broker 以此消息答 launch_failed.
            return DebugNodeOutcome(false, errorMessage = e.message ?: e.javaClass.simpleName)
        }
        onStarted(request.executionId!!)
        val result = runtime.run(request) { info -> onWaiting(waitingOf(info)) }
        return DebugNodeOutcome(
            ok = result.succeeded,
            errorCode = result.errorCode,
            errorMessage = result.errorMessage ?: result.errorName,
            exitCode = result.exitCode,
        )
    }

    override fun cancel(executionId: String): Boolean = runtime.cancel(executionId)

    internal fun requestOf(program: DebugBrokerProgram, stopOnEntry: Boolean): NodePluginScriptRequest {
        val base = when (program) {
            is DebugBrokerProgram.File -> fileRequest(File(program.path))
            is DebugBrokerProgram.Text -> textRequest(program.content, program.name)
            is DebugBrokerProgram.Project -> projectRequest(File(program.path))
        }
        return base.copy(
            executionId = EXECUTION_PREFIX + UUID.randomUUID(),
            timeoutMs = NO_TIMEOUT_MS,
            idleExitMs = 0L,
            inspectorDebugLaunch = NodeInspectorDebugLaunch(port = 0, breakOnStart = stopOnEntry),
        )
    }

    private fun fileRequest(path: File): NodePluginScriptRequest {
        val file = path.canonicalFile
        require(file.isFile) { "no such Node.js script: ${path.path}" }
        require(file.extension.lowercase() !in TYPESCRIPT_EXTENSIONS) { "$MESSAGE_TYPESCRIPT: ${file.name}" }
        val root = projectRootOf(file.parentFile)
        val workingDirectory = root ?: file.parentFile ?: scratchDirectory().canonicalFile
        return NodePluginScriptRequest(
            source = readSource(file),
            sourceName = file.path,
            workingDirectory = workingDirectory.path,
            sandboxRoot = workingDirectory.path,
        )
    }

    private fun textRequest(content: String, name: String?): NodePluginScriptRequest {
        require(DebugBrokerText.utf8Length(content) <= NodeRuntimeCapabilities.RUNTIME_SCRIPT_SOURCE_MAX_BYTES) {
            "the script text exceeds ${NodeRuntimeCapabilities.RUNTIME_SCRIPT_SOURCE_MAX_BYTES} bytes"
        }
        val directory = scratchDirectory().canonicalFile
        val sourceName = name?.trim()?.takeIf { it.isNotEmpty() && '/' !in it && '\\' !in it } ?: DEFAULT_TEXT_NAME
        return NodePluginScriptRequest(
            source = normalizeSource(content),
            sourceName = sourceName,
            workingDirectory = directory.path,
            sandboxRoot = directory.path,
        )
    }

    private fun projectRequest(path: File): NodePluginScriptRequest {
        val root = path.canonicalFile
        require(root.isDirectory) { "no such Node.js project: ${path.path}" }
        require(NodeProjectRunner.isNodeProjectRoot(root)) { "not a Node.js project (no project.json of type node): ${path.path}" }
        val plan = NodeProjectRunner.resolveProjectLaunchPlanWithDescriptor(NodeProjectRunner.ProjectRequest(projectRoot = root))
        require(plan.entryFile.extension.lowercase() !in TYPESCRIPT_EXTENSIONS) { "$MESSAGE_TYPESCRIPT: ${plan.entryFile.name}" }
        return NodeProjectRunner.buildResolvedProjectLaunchRequest(plan.copy(entrySource = readSource(plan.entryFile)))
    }

    private class BridgeRuntime(private val context: Context) : Runtime {
        override fun run(request: NodePluginScriptRequest, onInspector: (NodeInspectorLaunchInfo) -> Unit): NodePluginScriptResult =
            NodeJsRuntimePluginBridge.runScript(context, request, inspectorListener = onInspector)

        override fun cancel(executionId: String): Boolean = NodeJsRuntimePluginBridge.cancelScript(context, executionId)
    }

    companion object {

        /** Debug launches carry no script timeout (Q52 A). zh-CN: 调试启动不带脚本超时 (Q52 A). */
        const val NO_TIMEOUT_MS = 0L

        const val EXECUTION_PREFIX = "probe-debug-"
        const val DEFAULT_TEXT_NAME = "<debug-launch.js>"
        const val MESSAGE_TYPESCRIPT = "TypeScript entries are not supported by Node.js debug launches yet; launch the compiled JavaScript"

        private val TYPESCRIPT_EXTENSIONS = setOf("ts", "mts", "cts", "tsx")
        private const val MAX_PROJECT_DEPTH = 32

        internal fun waitingOf(info: NodeInspectorLaunchInfo) = DebugNodeWaiting(
            executionId = info.executionId,
            host = info.host,
            port = info.port,
            entryUrl = info.entryUrl,
            remoteRoot = info.remoteRoot,
            waitForFrontendTimeoutMs = info.waitForFrontendTimeoutMs,
            waitTimeoutAction = info.waitTimeoutAction,
        )

        /**
         * The nearest directory at or above [start] that is a Node.js project, so a file inside a project resolves its
         * modules like a normal run. zh-CN: [start] 及其上层最近的 Node.js 项目目录, 让项目内的文件像普通运行一样解析模块.
         */
        internal fun projectRootOf(start: File?): File? {
            var dir = start
            var depth = 0
            while (dir != null && depth < MAX_PROJECT_DEPTH) {
                if (runCatching { NodeProjectRunner.isNodeProjectRoot(dir!!) }.getOrDefault(false)) return dir
                dir = dir.parentFile
                depth++
            }
            return null
        }

        internal fun readSource(file: File): String {
            val limit = NodeRuntimeCapabilities.RUNTIME_SCRIPT_SOURCE_MAX_BYTES
            if (!file.isFile || file.length() > limit) throw IOException("the Node.js script is missing or exceeds $limit bytes: ${file.path}")
            return normalizeSource(file.readBytes().toString(Charsets.UTF_8))
        }

        /**
         * Turns a leading shebang into a comment of the same length, as the Node.js engine does, so line numbers stay.
         * zh-CN: 与 Node.js 引擎一样把开头的 shebang 改成同长度的注释, 行号不变.
         */
        internal fun normalizeSource(source: String): String = when {
            source.startsWith("\uFEFF#!") -> "\uFEFF//!" + source.substring(3)
            source.startsWith("#!") -> "//!" + source.substring(2)
            else -> source
        }
    }
}
