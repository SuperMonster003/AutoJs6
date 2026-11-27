package org.autojs.autojs.core.plugin.compile

import android.content.Context
import android.os.Build
import org.autojs.autojs.core.debug.DebugTarget
import org.autojs.autojs.core.debug.DebugTypeScriptSources
import org.autojs.autojs.core.plugin.dex.AndroidDexCompilerRuntime
import org.autojs.autojs.core.plugin.dex.DexCompilerRuntimeDecision
import org.autojs.autojs.core.plugin.r8.AndroidR8CompilerHost
import org.autojs.autojs.core.plugin.r8.R8CompilerExplicitRuntimeRoute
import org.autojs.autojs.core.plugin.r8.R8RetraceExplicitRuntimeRoute
import org.autojs.autojs.core.plugin.typescript.CompiledTypeScriptSource
import org.autojs.autojs.core.plugin.typescript.TypeScriptCompilerStartupPrewarm
import org.autojs.autojs.core.plugin.typescript.TypeScriptExecutionCompiler
import org.autojs.autojs.core.plugin.typescript.TypeScriptExecutionPerformance
import org.autojs.autojs.core.plugin.typescript.TypeScriptMaterializedRhinoProject
import org.autojs.autojs.core.plugin.typescript.TypeScriptRuntimeStackTraceFormatter
import org.autojs.autojs.engine.JavaScriptEngine
import org.autojs.autojs.engine.NodePluginJavaScriptEngine
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.engine.compile.CompileSupport
import org.autojs.autojs.engine.compile.NodeCompiledExecution
import org.autojs.autojs.engine.compile.RhinoCompiledExecution
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.script.JavaScriptSource
import org.autojs.autojs.script.ScriptSource
import org.autojs.plugin.typescript.api.TypeScriptCompilerContract
import java.io.File
import java.io.IOException
import java.net.URI

/**
 * The compilation support of AutoJs6 (docs/inrt-slim/ROADMAP.md S2, P6.13, D39): the TypeScript compiler plugin client with its
 * start-up prewarm, source maps and diagnostics, the DEX compiler provider of `runtime.loadJar`, and the R8 compiler plugin
 * routes. Registered at start-up by `FlavorRegistrations`; packaged applications keep [CompileSupport.PACKAGED_APP].
 *
 * zh-CN: AutoJs6 的编译支持 (docs/inrt-slim/ROADMAP.md S2, P6.13, D39): TypeScript 编译插件客户端及其启动预热, 源映射与诊断,
 * `runtime.loadJar` 的 DEX 编译器 provider, 以及 R8 编译插件路线. 由 `FlavorRegistrations` 在启动时注册; 打包应用保持
 * [CompileSupport.PACKAGED_APP].
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
internal object HostCompileSupport : CompileSupport.Delegate {

    override fun prepare(context: Context, source: ScriptSource): ScriptSource =
        TypeScriptExecutionCompiler.prepare(context, source)

    override fun reportPreparation(entry: String, prepareMs: Long, engineCreateMs: Long, dispatchMs: Long) {
        TypeScriptExecutionPerformance.report(entry, prepareMs, engineCreateMs, dispatchMs)
    }

    override fun rhinoExecution(engine: RhinoJavaScriptEngine, context: Context, source: JavaScriptSource): RhinoCompiledExecution? {
        val compiledSource = source as? CompiledTypeScriptSource ?: return null
        return HostRhinoCompiledExecution.create(engine, context, compiledSource)
    }

    override fun nodeExecution(engine: NodePluginJavaScriptEngine, context: Context, source: JavaScriptSource): NodeCompiledExecution? {
        val compiledSource = source as? CompiledTypeScriptSource ?: return null
        if (compiledSource.executable.targetProfile != TypeScriptCompilerContract.PROFILE_NODE) return null
        return HostNodeCompiledExecution(engine, context, compiledSource)
    }

    override fun formatRuntimeStackTrace(engine: JavaScriptEngine, error: Throwable): String? =
        TypeScriptRuntimeStackTraceFormatter.format(engine, error)

    override fun requestStartupPrewarm(context: Context, reason: String) {
        TypeScriptCompilerStartupPrewarm.requestAsync(context, reason)
    }

    override fun releaseStartupPrewarm(reason: String) {
        TypeScriptCompilerStartupPrewarm.release(reason)
    }

    override fun initializeDexCompiler(context: Context, eligibleProcess: Boolean) {
        AndroidDexCompilerRuntime.initialize(context, eligibleProcess)
    }

    override fun dexCompileDecision(jar: File): DexCompilerRuntimeDecision? =
        AndroidDexCompilerRuntime.coordinatorOrNull()?.compile(jar)

    override fun dexCompileWithClasspath(jar: File, orderedClasspath: List<File>): DexCompilerRuntimeDecision {
        val coordinator = AndroidDexCompilerRuntime.coordinatorOrNull()
            ?: throw IOException("DEX compiler input snapshot store is unavailable")
        return coordinator.compileWithClasspath(jar, orderedClasspath)
    }

    override fun loadJarWithR8(
        runtime: ScriptRuntime,
        program: String,
        keepRules: Array<String>,
        orderedClasspath: Array<String>,
        consumerRules: Array<String>,
        consumerRuleClasspathOrdinals: IntArray,
        exportDirectory: String?,
    ) {
        R8CompilerExplicitRuntimeRoute.dispatch(
            programPath = program,
            keepRulePaths = keepRules,
            orderedClasspathPaths = orderedClasspath,
            consumerRulePaths = consumerRules,
            consumerRuleClasspathOrdinals = consumerRuleClasspathOrdinals,
            minApi = Build.VERSION.SDK_INT,
            exportDirectoryPath = exportDirectory,
            resolvePath = runtime.files::nonNullPath,
            compile = { spec ->
                AndroidR8CompilerHost.runtimeDispatcher(ScriptRuntime.applicationContext).compile(spec)
            },
            loadPublished = { artifact ->
                runtime.loadR8CompilerDexZip(artifact.sha256, artifact.sizeBytes, artifact::openRead)
            },
        )
    }

    override fun retraceR8Stack(runtime: ScriptRuntime, obfuscatedStackTrace: String, mapping: String, retraceMetadata: String): String =
        R8RetraceExplicitRuntimeRoute.dispatch(
            obfuscatedStackTrace = obfuscatedStackTrace,
            mappingPath = mapping,
            retraceMetadataPath = retraceMetadata,
            resolvePath = runtime.files::nonNullPath,
            retrace = { spec ->
                AndroidR8CompilerHost.runtimeRetraceDispatcher(ScriptRuntime.applicationContext).retrace(spec)
            },
        )

}

/**
 * Compiled TypeScript as a Rhino engine runs it: a project compilation is materialized as files and run from its entry with
 * `require`; a single source runs as its generated code. Sets the source maps of the engine (and of a debugged execution,
 * 3-Probe Debugger P1.6) and prints the diagnostics when it is created.
 *
 * zh-CN: Rhino 引擎所运行的编译后的 TypeScript: 项目编译落盘为文件并以 `require` 从入口运行; 单个源码以其生成代码运行. 创建时设置引擎
 * (以及被调试的执行, 3-Probe Debugger P1.6) 的源映射并打印诊断.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
internal class HostRhinoCompiledExecution private constructor(
    private val project: TypeScriptMaterializedRhinoProject?,
    override val generatedSourceName: String,
) : RhinoCompiledExecution {

    override val projectEntryFile: File?
        get() = project?.entryFile

    override fun resolveCommonJsDependency(specifier: String, parentUri: URI?): File? =
        project?.resolveCommonJsDependency(specifier, parentUri)

    override fun close() {
        project?.close()
    }

    companion object {

        fun create(engine: RhinoJavaScriptEngine, context: Context, compiledSource: CompiledTypeScriptSource): HostRhinoCompiledExecution {
            val compiled = compiledSource.executable
            val project = if (compiled.isProjectCompilation) {
                TypeScriptMaterializedRhinoProject.create(context, compiled, compiledSource.preExecutePrefix)
            } else {
                null
            }
            try {
                val bindings = if (project != null) {
                    compiled.sourceMapBindings(
                        generatedSourceNames = project.generatedSourceNames,
                        entryGeneratedLineOffset = compiledSource.entryGeneratedLineOffset,
                    )
                } else {
                    compiled.sourceMapBindings(
                        generatedSourceNames = mapOf(compiled.entryModulePath to compiled.generatedSourceName),
                        entryGeneratedLineOffset = compiledSource.entryGeneratedLineOffset,
                    )
                }
                val generatedSourceName = project?.entryFile?.canonicalPath ?: compiled.generatedSourceName
                engine.setTag(TypeScriptExecutionCompiler.SOURCE_MAP_ENGINE_TAG, bindings)
                engine.setTag(TypeScriptExecutionCompiler.GENERATED_SOURCE_ENGINE_TAG, generatedSourceName)
                // A debugged execution maps its generated code back to the .ts files (3-Probe Debugger P1.6).
                // zh-CN: 被调试的执行把生成代码映射回 .ts 文件 (3-Probe Debugger P1.6).
                (engine.debugTarget as? DebugTarget)?.useSourceMaps(DebugTypeScriptSources.of(compiledSource, bindings))
                compiled.diagnostics.forEach { diagnostic ->
                    engine.runtime.console.warn(TypeScriptExecutionCompiler.formatDiagnostic(compiled.sourceName, diagnostic))
                }
                return HostRhinoCompiledExecution(project, generatedSourceName)
            } catch (error: Throwable) {
                project?.close()
                throw error
            }
        }

    }

}
