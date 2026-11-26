package org.autojs.autojs.core.plugin.typescript

import org.autojs.autojs.script.JavaScriptFileSource
import org.autojs.autojs.script.JavaScriptSource
import org.autojs.autojs.script.ScriptSource
import org.autojs.autojs.script.SequenceScriptSource
import org.autojs.autojs.script.TypeScriptStringSource

/**
 * Tells which sources need TypeScript compilation before an engine runs them. It stays in the main source set: packaged
 * apps do not compile TypeScript at runtime, and use it to report that error before an engine is created
 * (docs/inrt-slim/ROADMAP.md P6.13, D39).
 * zh-CN: 判断哪些源在交给引擎运行之前需要编译 TypeScript. 它留在 main 源集: 打包应用不在运行时编译 TypeScript, 用它在创建引擎之前
 * 报告该错误 (docs/inrt-slim/ROADMAP.md P6.13, D39).
 */
internal object TypeScriptPreparation {

    @JvmStatic
    fun requiresPreparation(source: ScriptSource): Boolean = candidate(source) != null

    fun candidate(source: ScriptSource): Candidate? {
        if (source is TypeScriptStringSource) {
            return Candidate(source).unlessBun()
        }
        if (source is JavaScriptFileSource && source.isCompilerBackedTypeScriptSource) {
            return Candidate(source).unlessBun()
        }
        if (source !is SequenceScriptSource) return null
        if (source.firstScriptSource.engineName == JavaScriptSource.ENGINE_BUN) {
            source.engineName
        }
        val typeScriptSource = when (val candidate = source.secondScriptSource) {
            is TypeScriptStringSource -> candidate
            is JavaScriptFileSource -> candidate.takeIf(JavaScriptFileSource::isCompilerBackedTypeScriptSource)
            else -> null
        } ?: return null
        return Candidate(
            source = typeScriptSource,
            preExecuteScript = source.firstScriptSource.script,
        ).unlessBun()
    }

    private fun Candidate.unlessBun(): Candidate? =
        takeUnless { source.engineName == JavaScriptSource.ENGINE_BUN }

    data class Candidate(
        val source: JavaScriptSource,
        val preExecuteScript: String? = null,
    )
}
