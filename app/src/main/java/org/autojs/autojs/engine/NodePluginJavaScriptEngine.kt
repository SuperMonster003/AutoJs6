package org.autojs.autojs.engine

import android.content.Context
import android.util.Log
import org.autojs.autojs.core.console.ConsoleImpl
import org.autojs.autojs.core.plugin.guide.MissingPluginGuide
import org.autojs.autojs.core.looper.LooperHelper
import org.autojs.autojs.core.plugin.center.PluginStorageAccess
import org.autojs.autojs.engine.compile.CompileSupport
import org.autojs.autojs.engine.encryption.ScriptEncryption
import org.autojs.autojs.script.EncryptedScriptFileHeader
import org.autojs.autojs.script.JavaScriptFileSource
import org.autojs.autojs.script.JavaScriptSource
import org.autojs.autojs.script.NodeProjectLaunchSource
import org.autojs.plugin.nodejs.api.NodeJsRuntimeContract
import java.io.File
import java.io.IOException
import java.util.UUID

/** JavaScript engine whose only Node.js execution backend is the external runtime plugin. */
class NodePluginJavaScriptEngine(
    private val androidContext: Context,
) : RhinoJavaScriptEngine(androidContext) {

    @Volatile
    private var activeExecutionId: String? = null
    private val storagePrompt by lazy { PluginStorageAccess.Prompt(androidContext, PluginStorageAccess.NODE_PACKAGE) }

    @Volatile
    var lastPluginScriptResult: NodePluginScriptResult? = null
        private set

    @Volatile
    private var scriptThread: Thread? = null

    override fun doExecution(source: JavaScriptSource): Any? {
        val preparingAt = android.os.SystemClock.elapsedRealtime()
        // TypeScript compiled for Node.js is set up by the compilation support of the app flavor (P6.13, D39); a packaged app
        // does not compile TypeScript at runtime, so it has none.
        // zh-CN: 面向 Node.js 编译的 TypeScript 由 app 风味的编译支持准备 (P6.13, D39); 打包应用不在运行时编译 TypeScript, 因此没有.
        val compiled = CompileSupport.delegate.nodeExecution(this, androidContext, source)
        // A 3-Probe debug launch runs as this execution with its own runtime execution id and no timeout (P2.6, Q79).
        // zh-CN: 3-Probe 调试启动作为本执行运行, 使用其自己的运行时执行 id, 且不带超时 (P2.6, Q79).
        val debugLaunch = executionConfig()?.nodeDebugLaunch
        val executionId = debugLaunch?.executionId ?: newExecutionId()
        // A debug launch puts the project bootstrap in front of the first line of the entry (Q102 B / Q101 C).
        // zh-CN: 调试启动把项目引导代码放在入口第一行之前的同一行 (Q102 B / Q101 C).
        val baseRequest = (
            compiled?.buildRequest(debugPrologue = debugLaunch != null)
                ?: buildRequest(source, debugPrologue = debugLaunch != null)
            ).let { request ->
            debugLaunch?.requestOf(request) ?: request.copy(executionId = executionId)
        }
        // Compiled TypeScript adds the source maps of a debug launch, the module provider of a project, the source maps of
        // the engine and the diagnostics.
        // zh-CN: 编译后的 TypeScript 再加上调试启动的源映射, 项目的模块提供者, 引擎的源映射与诊断.
        val request = compiled?.prepare(baseRequest, executionId, debugLaunch = debugLaunch != null) ?: baseRequest
        debugLaunch?.checkNotStopped()
        activeExecutionId = executionId
        val input = NodeRuntimeConsoleInput(runtime.console) { message ->
            NodeJsRuntimePluginBridge.postMessage(executionId, message)
        }
        val rawResult = try {
            NodeJsRuntimePluginBridge.runScript(
                context = androidContext,
                request = request,
                startupTimings = (getTag(org.autojs.autojs.execution.ExecutionConfig.tag) as? org.autojs.autojs.execution.ExecutionConfig)?.let { config ->
                    mapOf(
                        "launchStartedAtMs" to config.nodeLaunchStartedAtMs,
                        "timing.host.typescript_prepare.ms" to config.nodeTypeScriptPrepareMs,
                        "timing.host.engine_prepare.ms" to (preparingAt - config.nodeLaunchStartedAtMs - config.nodeTypeScriptPrepareMs).coerceAtLeast(0L),
                        "timing.host.request_prepare.ms" to (android.os.SystemClock.elapsedRealtime() - preparingAt),
                    )
                }.orEmpty(),
                stdinListener = input::onState,
                console = runtime.console,
                agentExecutionState = (getTag(org.autojs.autojs.execution.ExecutionConfig.tag) as? org.autojs.autojs.execution.ExecutionConfig)?.agentExecutionState,
                outputListener = { type, text ->
                    printScriptOutput(
                        if (type == NodeJsRuntimeContract.EVENT_STDERR) {
                            Log.ERROR
                        } else {
                            Log.DEBUG
                        },
                        text,
                    )
                },
                resources = runtime.resourceScope,
                inspectorListener = debugLaunch?.let { launch ->
                    { info: NodeInspectorLaunchInfo ->
                        launch.inspectorWaiting(info) { id -> NodeJsRuntimePluginBridge.cancelScript(androidContext, id) }
                    }
                },
            )
        } finally {
            input.close()
            if (activeExecutionId == executionId) {
                activeExecutionId = null
            }
        }
        val result = compiled?.mapResult(rawResult) ?: rawResult
        lastPluginScriptResult = result
        debugLaunch?.finished(result)
        return finishExecution(request, result)
    }

    override fun forceStop() {
        executionConfig()?.nodeDebugLaunch?.requestStop()
        activeExecutionId?.let { executionId ->
            NodeJsRuntimePluginBridge.cancelScript(androidContext, executionId)
        }
        super.forceStop()
    }

    override fun init() {
        scriptThread = Thread.currentThread()
        super.init()
    }

    @Synchronized
    override fun destroy() {
        super.destroy()
        // The runtime prologue prepared a looper on the script thread, and nothing loops it after the plugin returns:
        // quit it and recycle what is still queued, which would otherwise keep the thread reachable (docs/memory-phase2/ROADMAP.md C34).
        // zh-CN: 运行时序幕在脚本线程上准备了 Looper, 插件返回后不会有人再循环它: 退出它并回收队列中剩余的消息,
        // 否则这些消息会让该线程保持可达 (docs/memory-phase2/ROADMAP.md C34).
        scriptThread?.let(LooperHelper::discardForThread)
        scriptThread = null
    }

    override fun toString(): String {
        return "NodePluginJavaScriptEngine@" + Integer.toHexString(hashCode()) +
                "{id=" + id + ",source='" + getTag(TAG_SOURCE) + "',cwd='" + cwd() + "'}"
    }

    private fun buildRequest(source: JavaScriptSource, debugPrologue: Boolean = false): NodePluginScriptRequest {
        val launchSource = source as? NodeProjectLaunchSource
        if (launchSource != null) {
            val plan = NodeProjectRunner
                .resolveProjectLaunchPlanWithDescriptor(
                    NodeProjectRunner.buildProjectRequest(launchSource),
                )
                .let { resolved ->
                    resolved.copy(entrySource = readSource(resolved.entryFile))
                }
            return NodeProjectRunner
                .buildResolvedProjectLaunchRequest(plan, debugPrologue)
                .copy(spawnDepth = currentSpawnDepth())
        }

        val fileSource = source as? JavaScriptFileSource
        val sourceFile = fileSource?.file?.normalizedCanonicalFile()
        val projectRoot = sourceFile?.let { fileSource.nodeProjectRoot?.normalizedCanonicalFile() }
        val workingDirectory = projectRoot
            ?: sourceFile?.parentFile?.normalizedCanonicalFile()
            ?: cwd()?.takeIf(String::isNotBlank)?.let(::File)?.normalizedCanonicalFile()
            ?: androidContext.cacheDir.normalizedCanonicalFile()
        return NodePluginScriptRequest(
            source = normalizeSource(sourceFile?.let(::readSource) ?: source.script),
            sourceName = sourceFile?.path
                ?: source.overriddenFullPath?.takeIf(String::isNotBlank)
                ?: source.fullPath.takeIf(String::isNotBlank)
                ?: DEFAULT_SOURCE_NAME,
            workingDirectory = workingDirectory.path,
            sandboxRoot = (projectRoot ?: workingDirectory).path,
            spawnDepth = currentSpawnDepth(),
        )
    }

    private fun finishExecution(
        request: NodePluginScriptRequest,
        result: NodePluginScriptResult,
    ): Any? {
        val streamedOutput = result.nativeValues[
            "embedded_script.runtime_plugin.streamed_output_events"
        ]?.toIntOrNull()?.let { it > 0 } == true
        if (!streamedOutput) {
            printScriptOutput(Log.DEBUG, result.stdout)
            printScriptOutput(Log.ERROR, result.stderr)
        }
        if (result.succeeded) {
            return result.exitCode ?: 0
        }
        result.errorStack?.takeIf(String::isNotBlank)?.let { printScriptOutput(Log.ERROR, it) }
        val message = result.errorMessage ?: result.errorName ?: "Node.js runtime plugin execution failed."
        val errorCode = result.errorCode?.let { " errorCode=$it" }.orEmpty()
        Log.e(
            TAG,
            "Node plugin execution failed sourceName=${request.sourceName} " +
                    "exitCode=${result.exitCode ?: 1}$errorCode message=$message",
        )
        val error = NodePluginScriptExecutionException(
            "Node.js runtime plugin execution failed with exitCode=${result.exitCode ?: 1}$errorCode: $message",
        )
        // No usable Node.js runtime plugin: guides to install it (docs/feedback-680/ROADMAP.md P5.1).
        // zh-CN: 没有可用的 Node.js 运行时插件: 引导安装 (docs/feedback-680/ROADMAP.md P5.1).
        if (result.errorName == NodeRuntimePluginUnavailableException::class.java.simpleName &&
            result.errorMessage == NodeJsRuntimePluginHost.NO_RUNTIME_PLUGIN_MESSAGE
        ) {
            throw MissingPluginGuide.missing(error, MissingPluginGuide.plugin(PluginStorageAccess.NODE_PACKAGE))
        }
        throw error
    }

    private fun printScriptOutput(level: Int, text: String) {
        if (text.isEmpty()) return
        if (level == Log.ERROR) storagePrompt.onErrorOutput(text)
        val console = runCatching { runtime.console }.getOrNull()
        nodePluginConsoleOutputLines(text).forEach { line ->
            if (line.isEmpty()) {
                printScriptOutputChunk(level, line, console)
            } else {
                var start = 0
                while (start < line.length) {
                    val end = outputChunkEnd(line, start)
                    printScriptOutputChunk(level, line.substring(start, end), console)
                    start = end
                }
            }
        }
    }

    private fun printScriptOutputChunk(level: Int, chunk: String, console: ConsoleImpl?) {
        if (console == null) {
            Log.println(level, TAG, chunk)
        } else {
            console.println(level, chunk)
        }
    }

    private fun outputChunkEnd(line: String, start: Int): Int {
        val maxEnd = (start + SCRIPT_OUTPUT_LOG_LINE_MAX_CHARS).coerceAtMost(line.length)
        if (maxEnd >= line.length) return line.length
        for (index in maxEnd - 1 downTo start + 1) {
            if (line[index].isWhitespace()) return index + 1
        }
        return maxEnd
    }

    private fun readSource(file: File): String {
        val maximumStoredBytes = NodeRuntimeCapabilities.RUNTIME_SCRIPT_SOURCE_MAX_BYTES.toLong() +
                EncryptedScriptFileHeader.BLOCK_SIZE + ENCRYPTED_BLOCK_BYTES
        if (!file.isFile || file.length() > maximumStoredBytes) {
            throw IOException("Node.js plugin source is missing or exceeds its size limit: ${file.path}")
        }
        val bytes = file.readBytes()
        val cleartext = if (
            bytes.size >= EncryptedScriptFileHeader.BLOCK_SIZE &&
            EncryptedScriptFileHeader.isValidFile(bytes)
        ) {
            ScriptEncryption.decrypt(bytes, EncryptedScriptFileHeader.BLOCK_SIZE)
        } else {
            bytes
        }
        if (cleartext.size > NodeRuntimeCapabilities.RUNTIME_SCRIPT_SOURCE_MAX_BYTES) {
            throw IOException("Node.js plugin source exceeds its cleartext size limit: ${file.path}")
        }
        return normalizeSource(cleartext.toString(Charsets.UTF_8))
    }

    internal fun normalizeSource(source: String): String = when {
        source.startsWith(BOM_SHEBANG_PREFIX) -> BOM + SHEBANG_COMMENT_PREFIX + source.substring(BOM_SHEBANG_PREFIX.length)
        source.startsWith(SHEBANG_PREFIX) -> SHEBANG_COMMENT_PREFIX + source.substring(SHEBANG_PREFIX.length)
        else -> source
    }

    private fun executionConfig(): org.autojs.autojs.execution.ExecutionConfig? =
        getTag(org.autojs.autojs.execution.ExecutionConfig.tag) as? org.autojs.autojs.execution.ExecutionConfig

    internal fun currentSpawnDepth(): Int {
        val config = getTag(org.autojs.autojs.execution.ExecutionConfig.tag)
            as? org.autojs.autojs.execution.ExecutionConfig
            ?: return 0
        return (config.getArgument(NodeBridgeEngineInfo.SPAWN_DEPTH_ARGUMENT) as? Number)
            ?.toInt()
            ?.coerceIn(0, NodeBridgeEngineInfo.MAX_SPAWN_DEPTH)
            ?: 0
    }

    private fun newExecutionId(): String {
        val engineId = id.takeIf { it != org.autojs.autojs.execution.ScriptExecution.NO_ID }
            ?.toString()
            ?: "no-id"
        return "node-plugin-engine-$engineId-${UUID.randomUUID()}"
    }

    private fun File.normalizedCanonicalFile(): File =
        runCatching { canonicalFile }.getOrElse { absoluteFile }

    private companion object {
        private const val TAG = "NodePluginJavaScriptEngine"
        private const val DEFAULT_SOURCE_NAME = "<node-plugin-user-script.js>"
        private const val SCRIPT_OUTPUT_LOG_LINE_MAX_CHARS = 1800
        private const val ENCRYPTED_BLOCK_BYTES = 16L
        private const val BOM = "\uFEFF"
        private const val SHEBANG_PREFIX = "#!"
        private const val BOM_SHEBANG_PREFIX = "$BOM$SHEBANG_PREFIX"
        private const val SHEBANG_COMMENT_PREFIX = "//!"
    }
}

class NodePluginScriptExecutionException(message: String) : IllegalStateException(message)

internal fun nodePluginConsoleOutputLines(text: String): Sequence<String> {
    if (text.isEmpty()) return emptySequence()
    val output = when {
        text.endsWith("\r\n") -> text.dropLast(2)
        text.endsWith('\n') || text.endsWith('\r') -> text.dropLast(1)
        else -> text
    }
    if (output.isEmpty()) return sequenceOf("")
    return sequence {
        var start = 0
        var index = 0
        while (index < output.length) {
            val character = output[index]
            if (character == '\n' || character == '\r') {
                yield(output.substring(start, index))
                index += if (
                    character == '\r' && index + 1 < output.length && output[index + 1] == '\n'
                ) 2 else 1
                start = index
            } else {
                index += 1
            }
        }
        yield(output.substring(start))
    }
}
