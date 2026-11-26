package org.autojs.autojs.core.plugin.compile

import android.content.Context
import org.autojs.autojs.core.plugin.typescript.CompiledTypeScriptSource
import org.autojs.autojs.core.plugin.typescript.TypeScriptExecutionCompiler
import org.autojs.autojs.core.plugin.typescript.TypeScriptNodeRuntimeProjectBuilder
import org.autojs.autojs.core.plugin.typescript.TypeScriptNodeStackTraceFormatter
import org.autojs.autojs.core.plugin.typescript.TypeScriptSourceMapBindings
import org.autojs.autojs.engine.NodeDebugSourceMap
import org.autojs.autojs.engine.NodeJsTypeScriptModuleSourceProvider
import org.autojs.autojs.engine.NodePluginJavaScriptEngine
import org.autojs.autojs.engine.NodePluginScriptRequest
import org.autojs.autojs.engine.NodePluginScriptResult
import org.autojs.autojs.engine.NodeProjectRunner
import org.autojs.autojs.engine.compile.NodeCompiledExecution
import org.autojs.autojs.script.JavaScriptFileSource
import org.autojs.autojs.script.NodeProjectLaunchSource
import org.autojs.plugin.nodejs.api.NodeJsRuntimeContract
import java.io.File

/**
 * TypeScript compiled for Node.js as the Node.js engine ([engine]) runs it (moved from `NodePluginJavaScriptEngine`,
 * docs/inrt-slim/ROADMAP.md P6.13, D39): the request of the compiled entry or project, the inline source maps of a 3-Probe
 * debug launch (P2.6, Q80 B), the on-demand module provider of a project, the source maps of the engine, the diagnostics, and
 * the error stack mapped back to the TypeScript sources.
 *
 * zh-CN: Node.js 引擎 ([engine]) 所运行的面向 Node.js 编译的 TypeScript (从 `NodePluginJavaScriptEngine` 移来,
 * docs/inrt-slim/ROADMAP.md P6.13, D39): 编译后入口或项目的请求, 3-Probe 调试启动的内联源映射 (P2.6, Q80 B), 项目的按需模块提供者,
 * 引擎的源映射, 诊断, 以及映射回 TypeScript 源码的错误堆栈.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
internal class HostNodeCompiledExecution(
    private val engine: NodePluginJavaScriptEngine,
    private val context: Context,
    private val compiled: CompiledTypeScriptSource,
) : NodeCompiledExecution {

    private val executable = compiled.executable

    private var onDemandProvider: NodeJsTypeScriptModuleSourceProvider? = null

    private var sourceMapBindings: TypeScriptSourceMapBindings? = null

    override fun buildRequest(debugPrologue: Boolean): NodePluginScriptRequest {
        val original = compiled.originalSource
        if (executable.isProjectCompilation) {
            val projectRoot = requireNotNull(executable.projectRoot).normalizedCanonicalFile()
            val fileSource = requireNotNull(original as? JavaScriptFileSource)
            val sourceFile = fileSource.file.normalizedCanonicalFile()
            require(sourceFile.path.startsWith(projectRoot.path + File.separator)) {
                "Compiled Node TypeScript entry escapes its project root."
            }
            val runtimeProject = TypeScriptNodeRuntimeProjectBuilder.build(executable)
            val launchSource = fileSource as? NodeProjectLaunchSource
            val projectRequest = if (launchSource == null) {
                NodeProjectRunner.buildResolvedEntryRequest(
                    NodeProjectRunner.Request(
                        projectRoot = projectRoot,
                        entryFile = sourceFile,
                        workingDirectory = projectRoot,
                        entrySource = compiled.prefixedEntrySource(executable.javaScript),
                        moduleSources = runtimeProject.moduleSources,
                    ),
                    debugPrologue,
                )
            } else {
                val plan = NodeProjectRunner.resolveProjectLaunchPlanWithDescriptor(
                    NodeProjectRunner.buildProjectRequest(launchSource),
                )
                require(plan.entryFile.normalizedCanonicalFile().path == sourceFile.path) {
                    "Compiled Node TypeScript launch resolved a different project entry."
                }
                NodeProjectRunner.buildResolvedProjectLaunchRequest(
                    plan.copy(
                        entrySource = compiled.prefixedEntrySource(executable.javaScript),
                        moduleSources = plan.moduleSources + runtimeProject.moduleSources,
                    ),
                    debugPrologue,
                )
            }
            // A project budget leaves room for the compilation; no budget (0) stays without a limit.
            // zh-CN: 项目的时间预算为编译留出余量; 没有预算 (0) 时仍不设上限.
            val timeoutMs = if (launchSource?.nodeProjectTimeoutMs == null && projectRequest.timeoutMs > 0L) {
                maxOf(projectRequest.timeoutMs, DEFAULT_TYPESCRIPT_PROJECT_TIMEOUT_MS)
            } else {
                projectRequest.timeoutMs
            }
            return projectRequest.copy(
                sourceLineOffset = Math.addExact(projectRequest.sourceLineOffset, compiled.entryGeneratedLineOffset),
                sourceName = runtimeProject.entryGeneratedSourceName,
                timeoutMs = timeoutMs,
                typeScriptPrecompiledSnapshot = true,
                typeScriptPrecompiledSourceNames = runtimeProject.precompiledSourceNames,
                workspaceModuleSources = runtimeProject.workspaceModuleSources,
                spawnDepth = engine.currentSpawnDepth(),
            )
        }
        val sourceFile = (original as? JavaScriptFileSource)?.file?.normalizedCanonicalFile()
        val workingDirectory = sourceFile?.parentFile?.normalizedCanonicalFile()
            ?: engine.cwd()?.takeIf(String::isNotBlank)?.let(::File)?.normalizedCanonicalFile()
            ?: context.cacheDir.normalizedCanonicalFile()
        return NodePluginScriptRequest(
            source = engine.normalizeSource(compiled.prefixedEntrySource(executable.javaScript)),
            sourceName = executable.generatedSourceName,
            sourceLineOffset = compiled.entryGeneratedLineOffset,
            workingDirectory = workingDirectory.path,
            sandboxRoot = workingDirectory.path,
            typeScriptPrecompiledSnapshot = true,
            spawnDepth = engine.currentSpawnDepth(),
        )
    }

    override fun prepare(request: NodePluginScriptRequest, executionId: String, debugLaunch: Boolean): NodePluginScriptRequest {
        // The frontend of a debug launch maps the compiled TypeScript by inline source maps (P2.6, Q80 B); before the on-demand
        // provider below, which counts the module sources.
        // zh-CN: 调试启动的前端依据内联源映射换算编译后的 TypeScript (P2.6, Q80 B); 放在下面按需提供者之前, 它要计入模块源码的大小.
        val baseRequest = if (debugLaunch) withDebugSourceMaps(request) else request
        val provider = if (executable.isProjectCompilation) {
            NodeJsTypeScriptModuleSourceProvider(
                context = context,
                rootDirectory = requireNotNull(executable.projectRoot),
                entryFile = requireNotNull(compiled.originalSource as? JavaScriptFileSource).file,
                executionId = executionId,
                timeoutMs = baseRequest.timeoutMs,
                initialSourceCount = baseRequest.moduleSources.size,
                initialSourceBytes = baseRequest.moduleSources.values.sumOf { moduleSource ->
                    moduleSource.toByteArray(Charsets.UTF_8).size.toLong()
                },
            )
        } else {
            null
        }
        onDemandProvider = provider
        val sentRequest = if (provider == null) {
            baseRequest
        } else {
            baseRequest.copy(
                moduleSourceProvider = provider,
                moduleSourceProviderVersion = NodeJsRuntimeContract.MODULE_SOURCE_PROVIDER_CONTRACT_VERSION,
            )
        }
        val generatedNames = if (executable.isProjectCompilation) {
            val root = requireNotNull(executable.projectRoot).normalizedCanonicalFile()
            executable.modules.associate { module ->
                module.javaScriptPath to File(root, executable.runtimeRelativeGeneratedPath(module)).absoluteFile.normalize().path
            }
        } else {
            mapOf(executable.entryModulePath to sentRequest.sourceName)
        }
        val bindings = executable.sourceMapBindings(
            generatedSourceNames = generatedNames,
            entryGeneratedLineOffset = sentRequest.sourceLineOffset,
        )
        sourceMapBindings = bindings
        engine.setTag(TypeScriptExecutionCompiler.SOURCE_MAP_ENGINE_TAG, bindings)
        engine.setTag(TypeScriptExecutionCompiler.GENERATED_SOURCE_ENGINE_TAG, sentRequest.sourceName)
        executable.diagnostics.forEach { diagnostic ->
            engine.runtime.console.warn(TypeScriptExecutionCompiler.formatDiagnostic(executable.sourceName, diagnostic))
        }
        return sentRequest
    }

    override fun mapResult(result: NodePluginScriptResult): NodePluginScriptResult {
        val initial = sourceMapBindings ?: return result
        val dynamic = onDemandProvider?.sourceMapBindings().orEmpty()
        val effective = if (dynamic.isEmpty()) {
            initial
        } else {
            TypeScriptSourceMapBindings.of(initial.bindings + dynamic).also { combined ->
                engine.setTag(TypeScriptExecutionCompiler.SOURCE_MAP_ENGINE_TAG, combined)
            }
        }
        val stack = result.errorStack
        if (stack.isNullOrBlank()) return result
        val mappedStack = TypeScriptNodeStackTraceFormatter.format(bindings = effective, stack = stack)
        return if (mappedStack == null) result else result.copy(errorStack = mappedStack)
    }

    /**
     * [request] with the source maps of the compilation inlined for the frontend of a debug launch (3-Probe P2.6, Q80 B): the
     * entry in the main script and, for a project, every precompiled module in `moduleSources`. Modules a project compiles on
     * demand keep the comments of the compiler.
     * zh-CN: 为调试启动的前端内联了编译结果源映射的 [request] (3-Probe P2.6, Q80 B): 主脚本里的入口, 项目还包括 `moduleSources` 里每个预编译模块.
     * 项目按需编译的模块保留编译器原来的注释.
     */
    private fun withDebugSourceMaps(request: NodePluginScriptRequest): NodePluginScriptRequest {
        if (executable.isProjectCompilation) {
            val root = requireNotNull(executable.projectRoot).normalizedCanonicalFile()
            val modules = executable.modules.map { module ->
                NodeDebugSourceMap.Module(
                    sourceMap = module.sourceMap,
                    generatedPath = File(root, executable.runtimeRelativeGeneratedPath(module)).absoluteFile.normalize().path,
                    originalFile = File(root, module.source.projectRelativePath).absoluteFile.normalize(),
                )
            }
            val entry = modules[executable.modules.indexOf(executable.entryModule)].copy(generatedPath = request.sourceName)
            return NodeDebugSourceMap.apply(request, entry, modules)
        }
        val original = (compiled.originalSource as? JavaScriptFileSource)?.file?.normalizedCanonicalFile()
            ?: executable.entryModule.source.originalFile
            ?: return request
        val name = File(request.sourceName)
        val generated = when {
            name.isAbsolute -> name
            else -> File(request.workingDirectory ?: request.sandboxRoot ?: return request, request.sourceName)
        }
        val entry = NodeDebugSourceMap.Module(executable.entryModule.sourceMap, generated.absoluteFile.normalize().path, original)
        return NodeDebugSourceMap.apply(request, entry, emptyList())
    }

    private fun File.normalizedCanonicalFile(): File = runCatching { canonicalFile }.getOrElse { absoluteFile }

    private companion object {
        private const val DEFAULT_TYPESCRIPT_PROJECT_TIMEOUT_MS = 30_000L
    }

}
