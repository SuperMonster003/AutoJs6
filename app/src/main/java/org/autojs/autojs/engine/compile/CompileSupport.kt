package org.autojs.autojs.engine.compile

import android.content.Context
import org.autojs.autojs.core.plugin.dex.DexCompilerLocalInputSetFreezer
import org.autojs.autojs.core.plugin.dex.DexCompilerRuntimeDecision
import org.autojs.autojs.core.plugin.typescript.TypeScriptPreparation
import org.autojs.autojs.engine.JavaScriptEngine
import org.autojs.autojs.engine.NodePluginJavaScriptEngine
import org.autojs.autojs.engine.NodePluginScriptRequest
import org.autojs.autojs.engine.NodePluginScriptResult
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.exception.PackagedAppFeature
import org.autojs.autojs.runtime.exception.PackagedAppUnavailableException
import org.autojs.autojs.script.JavaScriptSource
import org.autojs.autojs.script.ScriptSource
import java.io.Closeable
import java.io.File
import java.net.URI

/**
 * The compilation support of script execution as the code shared with packaged applications reaches it
 * (docs/inrt-slim/ROADMAP.md S2, P6.13, D39): TypeScript compilation before an engine runs a source, the source maps and
 * diagnostics of the compiled code, the start-up prewarm of the compiler, the DEX compiler provider of `runtime.loadJar`,
 * and the explicit R8 routes (`runtime.loadJarWithR8`, `runtime.retraceR8Stack`). The shared source set holds only
 * [Delegate], whose defaults ([PACKAGED_APP]) are what a packaged application does: it does not compile TypeScript at runtime
 * (TypeScript in a project is compiled when the project is packaged), reports that and the R8 routes with the message of
 * [PackagedAppUnavailableException], and loads jars with the local D8 of "Runtime DEX compilation". The app flavor registers
 * the compiler plugin clients at start-up ([register], called from `FlavorRegistrations`), so none of them is referenced from
 * the main source set.
 *
 * zh-CN: 打包应用与宿主共用的代码所用到的脚本执行编译支持 (docs/inrt-slim/ROADMAP.md S2, P6.13, D39): 引擎运行源码之前的 TypeScript 编译,
 * 编译结果的源映射与诊断, 编译器的启动预热, `runtime.loadJar` 的 DEX 编译器 provider, 以及显式 R8 路线 (`runtime.loadJarWithR8`,
 * `runtime.retraceR8Stack`). 共用源集只有 [Delegate], 其默认值 ([PACKAGED_APP]) 即打包应用的行为: 不在运行时编译 TypeScript (项目里的
 * TypeScript 在打包时编译), 对此以及 R8 路线给出 [PackagedAppUnavailableException] 的消息, 用 "运行时 DEX 编译" 的本地 D8 加载 jar.
 * app 风味在启动时注册编译器插件的客户端 ([register], 由 `FlavorRegistrations` 调用), 因此 main 源集不引用它们.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
internal object CompileSupport {

    /** [Delegate.reportPreparation] for a script thread. zh-CN: 脚本线程的 [Delegate.reportPreparation]. */
    const val PREPARATION_ENTRY_THREAD = "thread"

    /** [Delegate.reportPreparation] for a UI script activity. zh-CN: UI 脚本活动的 [Delegate.reportPreparation]. */
    const val PREPARATION_ENTRY_ACTIVITY = "activity"

    interface Delegate {

        /**
         * The source an engine runs for [source]: the compiled TypeScript when [source] needs compilation, else [source]
         * itself. Runs on the script thread before the engine is created. A packaged application throws for a source that
         * needs compilation.
         * zh-CN: 引擎为 [source] 运行的源码: [source] 需要编译时是编译后的 TypeScript, 否则就是 [source]. 在创建引擎之前于脚本线程上运行.
         * 打包应用对需要编译的源码抛出异常.
         */
        fun prepare(context: Context, source: ScriptSource): ScriptSource {
            if (TypeScriptPreparation.requiresPreparation(source)) {
                throw PackagedAppUnavailableException(PackagedAppFeature.TYPESCRIPT_COMPILATION)
            }
            return source
        }

        /**
         * Logs the timing of one TypeScript preparation ([PREPARATION_ENTRY_THREAD] or [PREPARATION_ENTRY_ACTIVITY]).
         * zh-CN: 记录一次 TypeScript 准备的耗时 ([PREPARATION_ENTRY_THREAD] 或 [PREPARATION_ENTRY_ACTIVITY]).
         */
        fun reportPreparation(entry: String, prepareMs: Long, engineCreateMs: Long, dispatchMs: Long) = Unit

        /**
         * What a Rhino engine needs to run [source] when it is compiled TypeScript, after setting its source maps and printing
         * its diagnostics; null for any other source.
         * zh-CN: [source] 为编译后的 TypeScript 时, Rhino 引擎运行它所需的内容 (已设置源映射并打印诊断); 其他源码为 null.
         */
        fun rhinoExecution(engine: RhinoJavaScriptEngine, context: Context, source: JavaScriptSource): RhinoCompiledExecution? = null

        /**
         * The Node.js request of [source] when it is TypeScript compiled for Node.js; null for any other source.
         * zh-CN: [source] 为面向 Node.js 编译的 TypeScript 时其 Node.js 请求; 其他源码为 null.
         */
        fun nodeExecution(engine: NodePluginJavaScriptEngine, context: Context, source: JavaScriptSource): NodeCompiledExecution? = null

        /**
         * The stack trace of [error] mapped to the TypeScript sources [engine] ran, or null to print [error] as it is.
         * zh-CN: 映射回 [engine] 所运行 TypeScript 源码的 [error] 堆栈, 为 null 时按原样打印 [error].
         */
        fun formatRuntimeStackTrace(engine: JavaScriptEngine, error: Throwable): String? = null

        /** Prewarms the TypeScript compiler after start-up. zh-CN: 启动后预热 TypeScript 编译器. */
        fun requestStartupPrewarm(context: Context, reason: String) = Unit

        /** Releases what [requestStartupPrewarm] holds. zh-CN: 释放 [requestStartupPrewarm] 所持有的内容. */
        fun releaseStartupPrewarm(reason: String) = Unit

        /** Sets up the DEX compiler provider in the process of the application. zh-CN: 在应用进程中初始化 DEX 编译器 provider. */
        fun initializeDexCompiler(context: Context, eligibleProcess: Boolean) = Unit

        /**
         * The DEX compiler provider's decision for `runtime.loadJar(jar)`; null loads it with the local D8.
         * zh-CN: DEX 编译器 provider 对 `runtime.loadJar(jar)` 的决定; 为 null 时用本地 D8 加载.
         */
        fun dexCompileDecision(jar: File): DexCompilerRuntimeDecision? = null

        /**
         * The decision for `runtime.loadJarWithClasspath(jar, ...orderedClasspath)`, whose inputs are frozen first. A packaged
         * application freezes them itself and compiles them with the local D8 ([DexCompilerLocalInputSetFreezer]).
         * zh-CN: `runtime.loadJarWithClasspath(jar, ...orderedClasspath)` 的决定, 其输入先被冻结. 打包应用自己冻结输入并用本地 D8 编译
         * ([DexCompilerLocalInputSetFreezer]).
         */
        fun dexCompileWithClasspath(jar: File, orderedClasspath: List<File>): DexCompilerRuntimeDecision =
            DexCompilerLocalInputSetFreezer.decide(jar, orderedClasspath)

        /**
         * `runtime.loadJarWithR8(...)` of [runtime]; [exportDirectory] is null when nothing is exported.
         * zh-CN: [runtime] 的 `runtime.loadJarWithR8(...)`; 不导出时 [exportDirectory] 为 null.
         */
        fun loadJarWithR8(
            runtime: ScriptRuntime,
            program: String,
            keepRules: Array<String>,
            orderedClasspath: Array<String>,
            consumerRules: Array<String>,
            consumerRuleClasspathOrdinals: IntArray,
            exportDirectory: String?,
        ): Unit = throw PackagedAppUnavailableException(PackagedAppFeature.R8_COMPILER)

        /** `runtime.retraceR8Stack(...)` of [runtime]. zh-CN: [runtime] 的 `runtime.retraceR8Stack(...)`. */
        fun retraceR8Stack(runtime: ScriptRuntime, obfuscatedStackTrace: String, mapping: String, retraceMetadata: String): String =
            throw PackagedAppUnavailableException(PackagedAppFeature.R8_COMPILER)

    }

    /** A packaged application: no runtime compilation. zh-CN: 打包应用: 没有运行时编译. */
    @JvmField
    val PACKAGED_APP: Delegate = object : Delegate {}

    @Volatile
    private var current: Delegate = PACKAGED_APP

    /** The registered compilation support, [PACKAGED_APP] in a packaged application. zh-CN: 已注册的编译支持, 打包应用中为 [PACKAGED_APP]. */
    @JvmStatic
    val delegate: Delegate
        get() = current

    /** Called by the app flavor with the compiler plugin clients. zh-CN: 由 app 风味以编译器插件的客户端调用. */
    @JvmStatic
    fun register(delegate: Delegate) {
        current = delegate
    }

}

/**
 * Compiled TypeScript as a Rhino engine runs it ([CompileSupport.Delegate.rhinoExecution]): a project materialized as files and
 * run from [projectEntryFile] with `require`, or one generated source named [generatedSourceName]. [close] removes the
 * materialized files.
 * zh-CN: Rhino 引擎所运行的编译后的 TypeScript ([CompileSupport.Delegate.rhinoExecution]): 落盘为文件并以 `require` 从 [projectEntryFile]
 * 运行的项目, 或名为 [generatedSourceName] 的单个生成源码. [close] 删除落盘的文件.
 */
internal interface RhinoCompiledExecution : Closeable {

    /** The entry of a materialized project, null for a single source. zh-CN: 落盘项目的入口, 单个源码时为 null. */
    val projectEntryFile: File?

    /** The source name of the generated code. zh-CN: 生成代码的源码名. */
    val generatedSourceName: String

    /**
     * The materialized file of the project module [specifier] that the module at [parentUri] requires, or null when it is not
     * one. zh-CN: 位于 [parentUri] 的模块所 require 的项目模块 [specifier] 的落盘文件, 不是项目模块时为 null.
     */
    fun resolveCommonJsDependency(specifier: String, parentUri: URI?): File?

}

/**
 * TypeScript compiled for Node.js as the Node.js engine runs it ([CompileSupport.Delegate.nodeExecution]).
 * zh-CN: Node.js 引擎所运行的面向 Node.js 编译的 TypeScript ([CompileSupport.Delegate.nodeExecution]).
 */
internal interface NodeCompiledExecution {

    /**
     * The request of the compiled source; [debugPrologue] puts the project bootstrap in front of the first line of the entry.
     * zh-CN: 编译后源码的请求; [debugPrologue] 把项目引导代码放在入口第一行之前.
     */
    fun buildRequest(debugPrologue: Boolean): NodePluginScriptRequest

    /**
     * [request] (with its execution id [executionId]) as it is sent: the source maps of a debug launch ([debugLaunch]) and the
     * module provider of a project; sets the source maps of the engine and prints the diagnostics.
     * zh-CN: 发送时的 [request] (执行 id 为 [executionId]): 调试启动 ([debugLaunch]) 的源映射与项目的模块提供者; 设置引擎的源映射并打印诊断.
     */
    fun prepare(request: NodePluginScriptRequest, executionId: String, debugLaunch: Boolean): NodePluginScriptRequest

    /** [result] with its error stack mapped to the TypeScript sources. zh-CN: 错误堆栈已映射回 TypeScript 源码的 [result]. */
    fun mapResult(result: NodePluginScriptResult): NodePluginScriptResult

}
