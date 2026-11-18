package org.autojs.autojs.rhino

import com.android.tools.r8.CompilationMode
import com.android.tools.r8.D8
import com.android.tools.r8.D8Command
import com.android.tools.r8.OutputMode
import java.io.File

/**
 * The only class that references D8 (`com.android.tools.r8`). The packaged app template leaves R8 out unless the project
 * selects "Runtime DEX compilation" (docs/inrt-slim/ROADMAP.md D3, P2.2 / P2.3), so the references are kept here: in an
 * app without R8 only this class fails to resolve, and [ClassFileDexer] and [AndroidClassLoader] verify and run as usual.
 * Call it only when [ClassFileDexer.isD8Available] is true.
 *
 * zh-CN: 唯一引用 D8 (`com.android.tools.r8`) 的类. 除非项目勾选 "运行时 DEX 编译", 打包应用的模板不带 R8
 * (docs/inrt-slim/ROADMAP.md D3, P2.2 / P2.3), 因此这些引用集中在这里: 在不带 R8 的应用里只有本类无法解析,
 * [ClassFileDexer] 与 [AndroidClassLoader] 照常通过校验并运行. 只在 [ClassFileDexer.isD8Available] 为 true 时调用.
 */
internal object D8Compiler {

    /**
     * Runs D8 on [program] (a jar, zip or class file) and writes `classes*.dex` into [outputDir]. [classpath] entries are
     * compile-time inputs only; [runtimeLibraries] are library inputs. Failures surface as exceptions
     * (`CompilationFailedException` and friends); nothing here calls `System.exit`.
     *
     * zh-CN: 对 [program] (jar, zip 或 class 文件) 运行 D8, 把 `classes*.dex` 写入 [outputDir]. [classpath] 只作编译期输入,
     * [runtimeLibraries] 作 library 输入. 失败以异常抛出 (`CompilationFailedException` 等), 这里不会调用 `System.exit`.
     */
    fun compile(
        program: File,
        outputDir: File,
        minApi: Int,
        runtimeLibraries: List<File>,
        classpath: List<File>,
    ) {
        val builder = D8Command.builder()
            .addProgramFiles(program.toPath())
            .setOutput(outputDir.toPath(), OutputMode.DexIndexed)
            .setMode(CompilationMode.RELEASE)
            .setMinApiLevel(minApi)
        classpath.forEach { builder.addClasspathFiles(it.toPath()) }
        runtimeLibraries.forEach { builder.addLibraryFiles(it.toPath()) }
        D8.run(builder.build())
    }

}
