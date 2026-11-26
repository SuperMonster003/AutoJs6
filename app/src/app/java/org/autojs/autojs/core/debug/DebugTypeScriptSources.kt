package org.autojs.autojs.core.debug

import org.autojs.autojs.core.plugin.typescript.CompiledTypeScriptSource
import org.autojs.autojs.core.plugin.typescript.TypeScriptSourceMapBinding
import org.autojs.autojs.core.plugin.typescript.TypeScriptSourceMapBindings
import java.io.File

/**
 * The generated sources of a TypeScript execution for [DebugTarget.useSourceMaps] (3-Probe Debugger P1.6): one per emitted
 * module, named as Rhino compiles it and mapped to its `.ts` file by the source map binding of the execution.
 * zh-CN: TypeScript 执行的生成源, 交给 [DebugTarget.useSourceMaps] (3-Probe Debugger P1.6): 每个输出模块一个, 名称与 Rhino 编译它时相同,
 * 由本次执行的源映射绑定映射到其 `.ts` 文件.
 */
internal object DebugTypeScriptSources {

    fun of(source: CompiledTypeScriptSource, bindings: TypeScriptSourceMapBindings): List<DebugMappedSource> {
        val compiled = source.executable
        // The bindings follow the order of the modules (TypeScriptExecutableSource.sourceMapBindings).
        // zh-CN: 绑定与模块顺序一致 (TypeScriptExecutableSource.sourceMapBindings).
        if (bindings.bindings.size != compiled.modules.size) return emptyList()
        return compiled.modules.zip(bindings.bindings) { module, binding ->
            val entry = module.javaScriptPath == compiled.entryModulePath
            val originalFile = module.source.originalFile
            val originalName = when {
                entry && compiled.projectRoot == null -> source.originalSource.fullPath
                originalFile != null -> originalFile.path
                compiled.projectRoot != null -> File(compiled.projectRoot, module.source.projectRelativePath).path
                else -> binding.originalSourceName
            }
            val text: () -> String? = when {
                entry && compiled.projectRoot == null -> { -> source.originalSource.script }
                originalFile != null -> { -> originalFile.takeIf { it.isFile }?.readText() }
                else -> { -> null }
            }
            DebugMappedSource(binding.generatedSourceName, originalName, lineMapOf(binding), DebugSourceLanguage.TYPESCRIPT, text)
        }
    }

    /** The line map of [binding]. zh-CN: [binding] 的行映射. */
    fun lineMapOf(binding: TypeScriptSourceMapBinding): DebugSourceMap = object : DebugSourceMap {
        override fun originalLineOf(line: Int) = binding.originalLineFor(line) ?: -1
        override fun generatedLinesOf(line: Int) = binding.generatedLinesFor(line)
    }

}
