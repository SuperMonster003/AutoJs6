package org.autojs.autojs.core.plugin.debug

import android.content.Context
import org.autojs.autojs.engine.NodeDebugLaunch
import org.autojs.autojs.engine.NodeInspectorDebugLaunch
import org.autojs.autojs.engine.NodeInspectorLaunchInfo
import org.autojs.autojs.engine.NodePluginScriptResult
import org.autojs.autojs.engine.NodeProjectRunner
import org.autojs.autojs.engine.NodeRuntimeCapabilities
import org.autojs.autojs.engine.NodeRuntimeErrorCodes
import org.autojs.autojs.engine.ScriptEngineService
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.ScriptExecutionListener
import org.autojs.autojs.project.ProjectLauncher
import org.autojs.autojs.runtime.exception.ScriptCompilationException
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.autojs.autojs.script.JavaScriptFileSource
import org.autojs.autojs.script.JavaScriptSource
import org.autojs.autojs.script.NodeProjectScriptSourceFactory
import org.autojs.autojs.script.StringScriptSource
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The real [DebugNodeLauncher] of `target.launch` engine `node` (3-Probe P2.6, Q79): a debug launch is a normal execution
 * of the script execution service, on the same engine path as a normal run, whose config carries a [NodeDebugLaunch] (the
 * runtime execution id, the inspector launch with port 0 and the first-line pause from `stopOnEntry`). So the script is
 * listed in the task list and the floating window and can be stopped there; a stop from either side goes through the
 * engine's `forceStop`, which cancels the runtime execution. TypeScript entries are compiled before the launch like a
 * normal run (Q80). No script timeout is sent (Q52 A); the execution ends when the script and the frontend are done (Q69 A).
 * zh-CN: `target.launch` 引擎 `node` 的真实 [DebugNodeLauncher] (3-Probe P2.6, Q79): 一次调试启动就是脚本执行服务的一次普通执行,
 * 与普通运行走同一引擎路径, 其配置携带 [NodeDebugLaunch] (运行时执行 id, 端口 0 的 Inspector 启动参数, 首行暂停取自 `stopOnEntry`).
 * 因此脚本出现在任务列表与悬浮窗中并可在那里停止; 任一侧的停止都经引擎的 `forceStop` 取消运行时执行. TypeScript 入口像普通运行一样
 * 先编译 (Q80). 不下发脚本超时 (Q52 A); 脚本与前端都结束时执行才结束 (Q69 A).
 */
class BridgeDebugNodeLauncher internal constructor(
    private val scratchDirectory: () -> File,
    private val executions: Executions,
    private val pollMs: Long = POLL_MS,
) : DebugNodeLauncher {

    constructor(context: Context) : this({ context.cacheDir }, ServiceExecutions)

    /** What one launch starts, checked before anything runs. zh-CN: 一次启动要运行的内容, 在运行之前已检查. */
    internal sealed class Start {
        /**
         * A script file: the source of a normal run when that runs on Node.js (a project entry starts its project), else
         * the file forced onto Node.js. zh-CN: 脚本文件: 普通运行的源在 Node.js 上运行时用它 (项目入口启动其项目), 否则把文件强制放到 Node.js 上.
         */
        data class Script(val file: File, val workingDirectory: File, val temporary: Boolean = false) : Start()

        /** A script text named [name], run in [directory]. zh-CN: 名为 [name] 的脚本文本, 在 [directory] 中运行. */
        data class Text(val name: String, val content: String, val directory: File) : Start()

        /** A Node.js project, started like a normal project run. zh-CN: Node.js 项目, 像普通项目运行一样启动. */
        data class Project(val root: File) : Start()
    }

    /**
     * Where the launcher starts and stops executions: the script execution service; JVM tests use a fake.
     * zh-CN: 启动器启动与停止执行之处: 脚本执行服务; JVM 测试用假实现.
     */
    internal interface Executions {

        /**
         * Starts [start] as a Node.js execution whose config carries [launch], [listener] hearing its start and end; returns
         * the id of the execution. zh-CN: 把 [start] 作为配置携带 [launch] 的 Node.js 执行启动, [listener] 获知其开始与结束; 返回执行 id.
         */
        fun execute(start: Start, launch: NodeDebugLaunch, listener: ScriptExecutionListener): Int

        /** Whether the execution [id] is still listed among the running scripts. zh-CN: 执行 [id] 是否仍在运行中脚本之列. */
        fun isRegistered(id: Int): Boolean

        /**
         * Stops the execution [id] the way the task list does; false when it has no engine yet.
         * zh-CN: 像任务列表那样停止执行 [id]; 尚无引擎时返回 false.
         */
        fun stop(id: Int): Boolean
    }

    private val launches = ConcurrentHashMap<String, Launch>()

    override fun run(program: DebugBrokerProgram, stopOnEntry: Boolean, onStarted: (String) -> Unit, onWaiting: (DebugNodeWaiting) -> Unit): DebugNodeOutcome {
        val start = try {
            startOf(program)
        } catch (e: Exception) {
            // A bad program never reaches the service; the broker answers launch_failed with this message.
            // zh-CN: 有问题的程序不会到达执行服务; broker 以此消息答 launch_failed.
            return DebugNodeOutcome(false, errorMessage = e.message ?: e.javaClass.simpleName)
        }
        val launch = Launch(EXECUTION_PREFIX + UUID.randomUUID())
        val debugLaunch = NodeDebugLaunch(
            executionId = launch.executionId,
            inspector = NodeInspectorDebugLaunch(port = 0, breakOnStart = stopOnEntry),
            onInspector = { info -> onWaiting(waitingOf(info)) },
            onResult = launch::finished,
        )
        launches[launch.executionId] = launch
        try {
            onStarted(launch.executionId)
            val id = try {
                executions.execute(start, debugLaunch, launch)
            } catch (e: Exception) {
                return outcomeOf(e)
            }
            launch.started(id)
            launch.await()
            return launch.outcome()
        } finally {
            launches.remove(launch.executionId)
            if (start is Start.Script && start.temporary) start.file.parentFile?.deleteRecursively()
        }
    }

    override fun cancel(executionId: String): Boolean = launches[executionId]?.cancel() ?: false

    internal fun startOf(program: DebugBrokerProgram): Start = when (program) {
        is DebugBrokerProgram.File -> {
            val file = File(program.path).canonicalFile
            require(file.isFile) { "no such Node.js script: ${program.path}" }
            Start.Script(file, projectRootOf(file.parentFile) ?: file.parentFile ?: scratchDirectory().canonicalFile)
        }
        is DebugBrokerProgram.Text -> {
            require(DebugBrokerText.utf8Length(program.content) <= NodeRuntimeCapabilities.RUNTIME_SCRIPT_SOURCE_MAX_BYTES) {
                "the script text exceeds ${NodeRuntimeCapabilities.RUNTIME_SCRIPT_SOURCE_MAX_BYTES} bytes"
            }
            val name = program.name?.trim()?.takeIf { it.isNotEmpty() && '/' !in it && '\\' !in it } ?: DEFAULT_TEXT_NAME
            if (isTypeScriptName(name)) {
                // A TypeScript text becomes a file of its own name in a directory of its own, then takes the path of a file
                // (compilation, source map whose source is that name); the directory goes when the launch ends (Q98 B, T131).
                // zh-CN: TypeScript 文本先写成同名文件, 放在单独的目录里, 再走文件的路径 (编译, 以该名字为源的源映射); 启动结束时删除该目录 (Q98 B, T131).
                val directory = File(scratchDirectory(), TEXT_DIRECTORY_PREFIX + UUID.randomUUID()).canonicalFile
                require(directory.mkdirs()) { "cannot write the script text: ${directory.path}" }
                val file = File(directory, name)
                file.writeText(program.content, Charsets.UTF_8)
                Start.Script(file, directory, temporary = true)
            } else {
                Start.Text(name, program.content, scratchDirectory().canonicalFile)
            }
        }
        is DebugBrokerProgram.Project -> {
            val root = File(program.path).canonicalFile
            require(root.isDirectory) { "no such Node.js project: ${program.path}" }
            require(NodeProjectRunner.isNodeProjectRoot(root)) { "not a Node.js project (no project.json of type node): ${program.path}" }
            Start.Project(root)
        }
    }

    /**
     * One running launch, also the listener of its execution. A cancel that comes before the execution has an engine stops
     * it once the engine starts ([onStart]).
     * zh-CN: 一次运行中的启动, 同时是其执行的监听器. 在执行有引擎之前到来的取消, 会在引擎开始时停止它 ([onStart]).
     */
    private inner class Launch(val executionId: String) : ScriptExecutionListener {

        private val ended = CountDownLatch(1)

        @Volatile
        private var id = ScriptExecution.NO_ID

        @Volatile
        private var cancelled = false

        @Volatile
        private var result: NodePluginScriptResult? = null

        @Volatile
        private var error: Throwable? = null

        fun finished(result: NodePluginScriptResult) {
            this.result = result
        }

        fun started(id: Int) {
            this.id = id
            if (cancelled) executions.stop(id)
        }

        fun cancel(): Boolean {
            cancelled = true
            val known = id
            if (known != ScriptExecution.NO_ID) executions.stop(known)
            return true
        }

        // The engine exists from here on (a TypeScript entry has compiled). zh-CN: 此后引擎已存在 (TypeScript 入口已编译完成).
        override fun onStart(execution: ScriptExecution) {
            if (cancelled) executions.stop(execution.id)
        }

        override fun onSuccess(execution: ScriptExecution, result: Any?) {
            ended.countDown()
        }

        override fun onException(execution: ScriptExecution, e: Throwable) {
            error = e
            ended.countDown()
        }

        // Ends with the execution; one removed without an end (never started) gets one more poll for its listener call.
        // zh-CN: 随执行结束; 未经结束回调就被移除的执行 (从未开始) 再给监听器一个轮询周期.
        fun await() {
            while (!ended.await(pollMs, TimeUnit.MILLISECONDS)) {
                if (!executions.isRegistered(id)) {
                    ended.await(pollMs, TimeUnit.MILLISECONDS)
                    return
                }
            }
        }

        fun outcome(): DebugNodeOutcome {
            result?.let { return DebugNodeOutcome(it.succeeded, it.errorCode, it.errorMessage ?: it.errorName, it.exitCode) }
            error?.let { return outcomeOf(it) }
            return DebugNodeOutcome(false, errorMessage = if (ended.count == 0L) MESSAGE_NO_RESULT else MESSAGE_NOT_STARTED)
        }
    }

    /** The script execution service of this process. zh-CN: 本进程的脚本执行服务. */
    private object ServiceExecutions : Executions {

        private val service: ScriptEngineService
            get() = ScriptEngineService.getInstance() ?: throw IllegalStateException("no script service")

        override fun execute(start: Start, launch: NodeDebugLaunch, listener: ScriptExecutionListener): Int = when (start) {
            is Start.Script -> {
                val normal = NodeProjectScriptSourceFactory.create(start.file)
                val source = if (normal.engineName == JavaScriptSource.ENGINE_NODEJS) normal else NodeDebugFileSource(start.file)
                service.execute(source, listener, configOf(start.workingDirectory, launch)).id
            }
            is Start.Text -> service.execute(NodeDebugTextSource(start.name, start.content), listener, configOf(start.directory, launch)).id
            is Start.Project -> ProjectLauncher(start.root.path).launch(service, listener) { source, config ->
                require(source.engineName == JavaScriptSource.ENGINE_NODEJS) { "not a Node.js project: ${start.root.path}" }
                config.nodeDebugLaunch = launch
            }.id
        }

        override fun isRegistered(id: Int): Boolean = ScriptEngineService.getInstance()?.getScriptExecution(id) != null

        override fun stop(id: Int): Boolean {
            val engine = ScriptEngineService.getInstance()?.getScriptExecution(id)?.engine ?: return false
            engine.forceStop()
            return true
        }

        private fun configOf(workingDirectory: File, launch: NodeDebugLaunch) = ExecutionConfig(workingDirectory = workingDirectory.path).also {
            it.nodeDebugLaunch = launch
        }
    }

    /** A script file run on Node.js wherever it lies. zh-CN: 无论位置都在 Node.js 上运行的脚本文件. */
    private class NodeDebugFileSource(file: File) : JavaScriptFileSource(file) {
        override val engineName: String
            get() = JavaScriptSource.ENGINE_NODEJS
    }

    /** A script text run on Node.js under its own name. zh-CN: 以自身名称在 Node.js 上运行的脚本文本. */
    private class NodeDebugTextSource(name: String, content: String) : StringScriptSource(name, content) {
        init {
            overriddenFullPath = name
        }

        override val engineName: String
            get() = JavaScriptSource.ENGINE_NODEJS
    }

    companion object {

        /** Debug launches carry no script timeout (Q52 A). zh-CN: 调试启动不带脚本超时 (Q52 A). */
        const val NO_TIMEOUT_MS = NodeDebugLaunch.NO_TIMEOUT_MS

        const val EXECUTION_PREFIX = "probe-debug-"
        const val DEFAULT_TEXT_NAME = "<debug-launch.js>"

        /** The directory prefix of a TypeScript text written as a file (Q98 B). zh-CN: 写成文件的 TypeScript 文本所在目录的前缀 (Q98 B). */
        const val TEXT_DIRECTORY_PREFIX = "probe-text-"

        /** Whether [name] names a TypeScript script (`.ts`, `.mts`, `.cts`). zh-CN: [name] 是否是 TypeScript 脚本名 (`.ts`, `.mts`, `.cts`). */
        internal fun isTypeScriptName(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in TYPESCRIPT_EXTENSIONS

        private val TYPESCRIPT_EXTENSIONS = setOf("ts", "mts", "cts")

        const val MESSAGE_TYPESCRIPT_FAILED = "the TypeScript entry did not compile"
        const val MESSAGE_STOPPED = "the Node.js debug launch was stopped before the runtime started it"
        const val MESSAGE_NOT_STARTED = "the Node.js debug launch did not start"
        const val MESSAGE_NO_RESULT = "the Node.js script ended without a result from the runtime"

        private const val POLL_MS = 500L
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
         * The outcome of a launch that ended with [e] instead of a plugin result: a TypeScript entry that did not compile
         * lists its compiler errors, a launch stopped before the runtime started it answers like a cancelled request.
         * zh-CN: 以 [e] 而非插件结果结束的启动的结果: 未能编译的 TypeScript 入口列出编译错误, 在运行时开始之前被停止的启动按已取消的请求作答.
         */
        internal fun outcomeOf(e: Throwable): DebugNodeOutcome {
            val compilation = generateSequence(e) { it.cause }.take(8).filterIsInstance<ScriptCompilationException>().firstOrNull()
            if (compilation != null) {
                val lines = compilation.diagnostics.map { it.consoleLine }.filter { it.isNotBlank() }
                val message = if (lines.isEmpty()) "$MESSAGE_TYPESCRIPT_FAILED: ${compilation.message}" else "$MESSAGE_TYPESCRIPT_FAILED:\n" + lines.joinToString("\n")
                return DebugNodeOutcome(false, errorMessage = message)
            }
            if (generateSequence(e) { it.cause }.take(8).any { it is ScriptInterruptedException || it is InterruptedException }) {
                return DebugNodeOutcome(false, NodeRuntimeErrorCodes.NODE_QUEUE_CANCELLED, MESSAGE_STOPPED)
            }
            return DebugNodeOutcome(false, errorMessage = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName)
        }

        /**
         * The nearest directory at or above [start] that is a Node.js project, so a file inside a project works in it like a
         * normal run. zh-CN: [start] 及其上层最近的 Node.js 项目目录, 让项目内的文件像普通运行一样在项目中工作.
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

    }
}
