package org.autojs.autojs.engine.compile

import android.content.Context
import android.content.ContextWrapper
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.RuntimeModulesFixture
import org.autojs.autojs.runtime.exception.PackagedAppFeature
import org.autojs.autojs.runtime.exception.PackagedAppUnavailableException
import org.autojs.autojs.script.StringScriptSource
import org.autojs.autojs.script.TypeScriptStringSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File

/**
 * The compilation support of the packaged app template (docs/inrt-slim/ROADMAP.md P6.13, D39): the template includes neither
 * the TypeScript compiler plugin client nor the DEX / R8 compiler plugin clients, so [CompileSupport] keeps
 * [CompileSupport.PACKAGED_APP]. A TypeScript source throws the "only available in AutoJs6" error of
 * [PackagedAppFeature.TYPESCRIPT_COMPILATION] (TypeScript of a project is compiled when it is packaged) while JavaScript runs
 * as it is; `runtime.loadJarWithR8` and `runtime.retraceR8Stack` throw [PackagedAppFeature.R8_COMPILER]; `runtime.loadJar`
 * gets no provider decision and uses the local D8 of the "Runtime DEX compilation" add-on.
 *
 * zh-CN: 打包应用模板的编译支持 (docs/inrt-slim/ROADMAP.md P6.13, D39): 模板不包含 TypeScript 编译插件客户端, 也不包含 DEX / R8 编译插件客户端,
 * 所以 [CompileSupport] 保持 [CompileSupport.PACKAGED_APP]. TypeScript 源码抛出 [PackagedAppFeature.TYPESCRIPT_COMPILATION] 的
 * "只在 AutoJs6 中可用" 错误 (项目里的 TypeScript 在打包时编译), JavaScript 照常运行; `runtime.loadJarWithR8` 与
 * `runtime.retraceR8Stack` 抛出 [PackagedAppFeature.R8_COMPILER]; `runtime.loadJar` 没有 provider 决定, 使用 "运行时 DEX 编译" 附加件的本地 D8.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
class CompileSupportPackagedAppTest {

    private val context: Context = ContextWrapper(null)

    private val support = CompileSupport.delegate

    private fun assertUnavailable(feature: PackagedAppFeature, call: () -> Unit) {
        val error = assertThrows(PackagedAppUnavailableException::class.java) { call() }
        assertEquals(feature, error.feature)
    }

    @Test
    fun thePackagedAppTemplateRegistersNoCompilationSupport() {
        assertSame(CompileSupport.PACKAGED_APP, support)
    }

    @Test
    fun typeScriptThrowsAndJavaScriptRunsAsItIs() {
        assertUnavailable(PackagedAppFeature.TYPESCRIPT_COMPILATION) {
            support.prepare(context, TypeScriptStringSource("main.ts", "const answer: number = 42;"))
        }
        val javaScript = StringScriptSource("main.js", "var answer = 42;")
        assertSame(javaScript, support.prepare(context, javaScript))
    }

    @Test
    fun theR8RoutesThrow() {
        val runtime = RuntimeModulesFixture.allocate(ScriptRuntime::class.java)
        assertUnavailable(PackagedAppFeature.R8_COMPILER) {
            support.loadJarWithR8(runtime, "program.jar", arrayOf("keep.pro"), arrayOf("lib.jar"), emptyArray(), IntArray(0), null)
        }
        assertUnavailable(PackagedAppFeature.R8_COMPILER) {
            support.retraceR8Stack(runtime, "at a.a(SourceFile:1)", "mapping.txt", "retrace-metadata.json")
        }
    }

    @Test
    fun noProviderDecisionNoCompiledExecutionAndNoMappedStack() {
        assertNull(support.dexCompileDecision(File("build/tmp/compile-support-packaged/library.jar")))
        val engine = RuntimeModulesFixture.allocate(RhinoJavaScriptEngine::class.java)
        assertNull(support.formatRuntimeStackTrace(engine, IllegalStateException("boom")))
        val javaScript = StringScriptSource("main.js", "var answer = 42;")
        assertNull(support.rhinoExecution(engine, context, javaScript))
    }

}
