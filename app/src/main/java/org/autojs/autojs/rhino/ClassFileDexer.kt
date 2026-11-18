package org.autojs.autojs.rhino

import android.os.Build
import android.util.Log
import androidx.annotation.VisibleForTesting
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import org.autojs.autojs.util.StringUtils.str
import org.autojs.autojs6.R
import java.io.File
import java.io.IOException
import kotlin.random.Random
import com.legacy.android.dx.command.dexer.Main as LegacyDxMain

/**
 * The single place where the app turns class files into DEX at runtime.
 *
 * Two converters: the repackaged legacy dx 1.7.0 (`com.legacy.android.dx`; the platform's own `com.android.dex` classes
 * shadow an unrepackaged dx on API 24 / 25), present in every build, and D8 (`com.android.tools.r8`, only referenced by
 * [D8Compiler]), present in the host and in packaged apps that selected "Runtime DEX compilation" (docs/inrt-slim/ROADMAP.md
 * D3). [isD8Available] tells which case this is.
 *
 * - Generated classes (`JavaAdapter`, `defineClass`, the subclasses of the Java bridge): legacy dx first on every API level,
 *   D8 only when dx fails (D12). Rhino writes these as class file version 48, which dx accepts, and the first dx run of a
 *   process is 2.8 - 8.2 times as fast as the first D8 run (docs/inrt-slim/evidence/p2.1-legacy-dx-generated-classes-20261118.md).
 * - Jars (`runtime.loadJar`, AAR loading): D8, on API 24 / 25 with its `java.nio.file` from `desugar_jdk_libs_nio` and
 *   legacy dx as its fallback (`docs/dev/evidence/loadjar-d8-api24-20261101.md`). Without D8 a jar of class files cannot be
 *   converted ([dexCompilationUnavailable]); jars that already hold `classes*.dex` ([JarContent.DEX], such as the project
 *   jars that packaging converted, P2.5) are loaded as they are by the callers.
 *
 * zh-CN: 应用运行时把 class 文件转成 DEX 的唯一入口.
 *
 * 两个转换器: 重打包的旧版 dx 1.7.0 (`com.legacy.android.dx`; API 24 / 25 上平台自带的 `com.android.dex` 类会遮蔽未重打包的 dx),
 * 所有构建都带; D8 (`com.android.tools.r8`, 只由 [D8Compiler] 引用), 宿主以及勾选了 "运行时 DEX 编译" 的打包应用才带
 * (docs/inrt-slim/ROADMAP.md D3). [isD8Available] 说明当前属于哪种情况.
 *
 * - 生成的类 (`JavaAdapter`, `defineClass`, Java 桥接生成的子类): 所有 API 级别都先用旧版 dx, dx 失败时才用 D8 (D12). Rhino 把这些
 *   类写成 class 文件版本 48, dx 可以接受; 进程内首次运行 dx 比首次运行 D8 快 2.8 - 8.2 倍
 *   (docs/inrt-slim/evidence/p2.1-legacy-dx-generated-classes-20261118.md).
 * - jar (`runtime.loadJar`, AAR 加载): D8; API 24 / 25 上 D8 的 `java.nio.file` 来自 `desugar_jdk_libs_nio`, 旧版 dx 作为其回退
 *   (`docs/dev/evidence/loadjar-d8-api24-20261101.md`). 没有 D8 时无法转换含 class 文件的 jar ([dexCompilationUnavailable]);
 *   已含 `classes*.dex` 的 jar ([JarContent.DEX], 例如打包时已转换的项目内 jar, P2.5) 由调用方直接加载.
 */
object ClassFileDexer {

    private const val TAG = "ClassFileDexer"

    private const val D8_CLASS_NAME = "com.android.tools.r8.D8"

    /**
     * API 24 / 25, where legacy dx is also the fallback of D8 for jars. zh-CN: API 24 / 25, 这两个级别上旧版 dx 也是 jar 转换时 D8 的回退.
     */
    private val legacyDxBacksUpJars: Boolean
        get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.O

    private val DEX_NAME = Regex("classes\\d*\\.dex")

    // Legacy dx keeps its state in static fields of its Main class (arguments, the dex being written, the error count), so two
    // runs at the same time would mix their outputs. zh-CN: 旧版 dx 把状态 (参数, 正在写的 dex, 错误计数) 放在 Main 类的静态字段里,
    // 两次同时运行会混淆彼此的输出.
    private val legacyDxLock = Any()

    private val d8Present: Boolean by lazy {
        probeD8(ClassFileDexer::class.java.classLoader).also { present ->
            if (!present) log("D8 is not in this app: class jars cannot be converted at runtime", null)
        }
    }

    /** Test seam: forces [isD8Available]; null probes the app. zh-CN: 测试接缝: 强制 [isD8Available] 的值; null 表示探测应用本身. */
    @VisibleForTesting
    @Volatile
    @JvmStatic
    var d8AvailabilityOverride: Boolean? = null

    /**
     * Test seam: where the warnings go (`android.util.Log` throws in local unit tests).
     * zh-CN: 测试接缝: 警告的去处 (本地单元测试里 `android.util.Log` 会抛出异常).
     */
    @VisibleForTesting
    @JvmStatic
    var log: (String, Throwable?) -> Unit = { message, failure -> Log.w(TAG, message, failure) }

    /** The API level of this device, at least 24 (the minimum SDK). zh-CN: 本设备的 API 级别, 至少为 24 (最低 SDK). */
    private val runtimeApi: Int
        get() = Build.VERSION.SDK_INT.coerceAtLeast(Build.VERSION_CODES.N)

    /**
     * Whether D8 is in this app, probed once per process: true in the host, false in a packaged app built from a template
     * without R8 whose project did not select "Runtime DEX compilation".
     *
     * zh-CN: 应用里是否有 D8, 每个进程探测一次: 宿主里为 true; 由不带 R8 的模板打包且项目未勾选 "运行时 DEX 编译" 的应用里为 false.
     */
    @JvmStatic
    val isD8Available: Boolean
        get() = d8AvailabilityOverride ?: d8Present

    /** Whether [loader] can find D8, without initializing it. zh-CN: [loader] 能否找到 D8 (不初始化该类). */
    @JvmStatic
    fun probeD8(loader: ClassLoader?): Boolean = try {
        Class.forName(D8_CLASS_NAME, false, loader)
        true
    } catch (_: ClassNotFoundException) {
        false
    } catch (_: LinkageError) {
        false
    }

    /** What a jar holds, judged by its entry names. zh-CN: 按条目名判断 jar 的内容. */
    enum class JarContent {
        /** At least one top-level `classes*.dex`: `DexClassLoader` loads it as it is. zh-CN: 至少有一个顶层 `classes*.dex`, `DexClassLoader` 可直接加载. */
        DEX,

        /** `.class` entries and no top-level `classes*.dex`: needs a converter. zh-CN: 有 `.class` 条目而没有顶层 `classes*.dex`, 需要转换. */
        CLASSES,

        /** Neither (resources only, or empty). zh-CN: 两者都没有 (只有资源, 或为空). */
        OTHER,
    }

    /**
     * [JarContent] of [jar]. `module-info.class` and the class files of `META-INF/` (multi-release versions) do not count
     * as classes.
     *
     * zh-CN: [jar] 的 [JarContent]. `module-info.class` 与 `META-INF/` 下的 class 文件 (多版本 jar 的各版本) 不算作类.
     */
    @JvmStatic
    @Throws(IOException::class)
    fun jarContent(jar: File): JarContent = java.util.zip.ZipFile(jar).use { zip ->
        var classes = false
        for (entry in zip.entries()) {
            if (entry.isDirectory) continue
            val name = entry.name
            if (DEX_NAME.matches(name)) return@use JarContent.DEX
            if (!classes && isProgramClassEntry(name)) classes = true
        }
        if (classes) JarContent.CLASSES else JarContent.OTHER
    }

    /** A `.class` entry D8 would compile. zh-CN: D8 会编译的 `.class` 条目. */
    @JvmStatic
    fun isProgramClassEntry(name: String): Boolean {
        if (!name.endsWith(".class")) return false
        if (name.startsWith("META-INF/", ignoreCase = true)) return false
        return name.substringAfterLast('/') != "module-info.class"
    }

    /**
     * The error for a jar or AAR ([input]) whose class files would have to be converted without D8 (an IOException, so
     * the callers report it like any other loading failure).
     *
     * zh-CN: 在没有 D8 的情况下需要转换 class 文件时, 针对 jar 或 AAR ([input]) 的错误 (IOException, 调用方像其他加载失败一样报告).
     */
    @JvmStatic
    fun dexCompilationUnavailable(input: File): RuntimeDexCompilationUnavailableException {
        val message = runCatching { str(R.string.error_runtime_dex_compilation_unavailable, input.path) }.getOrElse {
            "Cannot convert the class files in \"${input.path}\" to DEX at runtime: " +
                "\"Runtime DEX compilation\" was not selected when this app was packaged"
        }
        return RuntimeDexCompilationUnavailableException(input, message)
    }

    /**
     * Runs D8 on [program] (a jar, zip or class file) and writes `classes*.dex` into [outputDir]. Failures surface as
     * exceptions (`CompilationFailedException` and friends); nothing here calls `System.exit`. Without D8 it throws
     * [dexCompilationUnavailable].
     *
     * zh-CN: 对 [program] (jar, zip 或 class 文件) 运行 D8, 把 `classes*.dex` 写入 [outputDir]. 失败以异常抛出
     * (`CompilationFailedException` 等), 这里不会调用 `System.exit`. 没有 D8 时抛出 [dexCompilationUnavailable].
     */
    @JvmStatic
    @JvmOverloads
    @Throws(IOException::class)
    fun runD8(
        program: File,
        outputDir: File,
        minApi: Int = runtimeApi,
        runtimeLibraries: List<File> = collectRuntimeLibraries(),
        classpath: List<File> = emptyList(),
    ): List<File> {
        if (!isD8Available) throw dexCompilationUnavailable(program)
        D8Compiler.compile(program, outputDir, minApi, runtimeLibraries, classpath)
        return dexOutputs(outputDir)
    }

    /** The `classes*.dex` files D8 left in [outputDir], in `classes.dex`, `classes2.dex`, ... order. */
    @JvmStatic
    fun dexOutputs(outputDir: File): List<File> =
        outputDir.listFiles { _, name -> DEX_NAME.matches(name) }?.sortedBy { it.name } ?: emptyList()

    /**
     * Packs [dexFiles] into [outputJar] as top-level `classes*.dex` entries, the layout `DexClassLoader` reads and
     * the one dx produced with `jarOutput`.
     *
     * zh-CN: 把 [dexFiles] 作为顶层 `classes*.dex` 条目打包进 [outputJar], 即 `DexClassLoader` 读取的布局, 也是 dx
     * 以 `jarOutput` 写出的布局.
     */
    @JvmStatic
    @Throws(IOException::class)
    fun packDexJar(dexFiles: List<File>, outputJar: File) {
        if (dexFiles.isEmpty()) throw IOException("No classes*.dex to pack into ${outputJar.path}")
        if (outputJar.exists() && !outputJar.delete()) throw IOException("Failed to replace ${outputJar.path}")
        val zip = ZipFile(outputJar)
        dexFiles.forEach { dex ->
            dex.inputStream().use { input ->
                zip.addStream(input, ZipParameters().apply { fileNameInZip = dex.name })
            }
        }
    }

    /**
     * Converts the classes in [input] (a jar of `.class` entries) into [outputJar] (a jar of `classes*.dex`) with D8,
     * for API level [minApi]. On API 24 / 25 legacy dx takes over when D8 fails, and the failure of D8 is the one
     * reported when dx fails as well. [workDir] receives a temporary D8 output directory. Without D8 it throws
     * [dexCompilationUnavailable]: legacy dx does not stand in for D8 there, since it refuses class file version 52 and
     * later and the result would depend on how the jar was compiled.
     *
     * zh-CN: 用 D8 把 [input] (含 `.class` 条目的 jar) 转成 [outputJar] (含 `classes*.dex` 的 jar), 目标 API 级别为 [minApi].
     * API 24 / 25 上 D8 失败时由旧版 dx 接手, dx 也失败时报告 D8 的失败. [workDir] 用于存放临时的 D8 输出目录. 没有 D8 时抛出
     * [dexCompilationUnavailable]: 那时旧版 dx 不代替 D8, 因为它拒绝 class 文件版本 52 及以上, 结果会取决于 jar 的编译方式.
     */
    @JvmStatic
    @JvmOverloads
    @Throws(IOException::class)
    fun convertToDexJar(input: File, outputJar: File, workDir: File, minApi: Int = runtimeApi) {
        if (!isD8Available) throw dexCompilationUnavailable(input)
        try {
            convertWithD8(input, outputJar, workDir, minApi)
        } catch (failure: Throwable) {
            if (failure is VirtualMachineError || !legacyDxBacksUpJars) throw failure
            log("D8 failed, trying legacy dx: ${input.path}", failure)
            try {
                convertWithLegacyDx(input, outputJar)
            } catch (legacyFailure: IOException) {
                failure.addSuppressed(legacyFailure)
                throw failure
            }
        }
    }

    /**
     * [convertToDexJar] for the classes the app generates at runtime (D12): legacy dx first on every API level, which
     * spares the script the first D8 run of the process; when dx fails (it returns an error status for what it refuses,
     * such as class file version 52 and later, or throws), D8 takes over if the app has it, and the failure of dx is
     * attached to that of D8. Without D8 the failure of dx is thrown.
     *
     * zh-CN: 用于应用运行时生成的类的 [convertToDexJar] (D12): 所有 API 级别都先用旧版 dx, 免去脚本等待进程内首次运行 D8; dx 失败时
     * (对拒绝的输入返回错误状态, 例如 class 文件版本 52 及以上, 或抛出异常), 应用带 D8 则由 D8 接手, dx 的失败附在 D8 的失败上.
     * 没有 D8 时抛出 dx 的失败.
     */
    @JvmStatic
    @Throws(IOException::class)
    fun convertGeneratedToDexJar(input: File, outputJar: File, workDir: File) {
        val legacyFailure = try {
            convertWithLegacyDx(input, outputJar)
            return
        } catch (failure: VirtualMachineError) {
            throw failure
        } catch (failure: Throwable) {
            failure
        }
        if (!isD8Available) throw legacyFailure as? IOException ?: IOException(legacyFailure.toString(), legacyFailure)
        log("Legacy dx failed, trying D8: ${input.path}", legacyFailure)
        try {
            convertWithD8(input, outputJar, workDir, runtimeApi)
        } catch (failure: Throwable) {
            if (failure !is VirtualMachineError) failure.addSuppressed(legacyFailure)
            throw failure
        }
    }

    private fun convertWithD8(input: File, outputJar: File, workDir: File, minApi: Int) {
        val tmpOut = File(workDir, "${outputJar.nameWithoutExtension}_d8_${System.currentTimeMillis()}_${Random.nextInt(1000, 9999)}")
        if (!tmpOut.mkdirs()) throw IOException("Failed to create temp output directory: ${tmpOut.path}")
        try {
            packDexJar(runD8(input, tmpOut, minApi), outputJar)
        } finally {
            tmpOut.deleteRecursively()
        }
    }

    /**
     * Legacy dx 1.7.0 with `jarOutput`: [input] (a jar of class files up to version 51) into [outputJar]. Runs are
     * serialized (dx keeps its state in static fields). A refused input is reported as an IOException.
     *
     * zh-CN: 以 `jarOutput` 运行旧版 dx 1.7.0: 把 [input] (class 文件版本不超过 51 的 jar) 转成 [outputJar]. 各次运行串行进行
     * (dx 把状态放在静态字段里). 被拒绝的输入以 IOException 报告.
     */
    @JvmStatic
    @Throws(IOException::class)
    fun convertWithLegacyDx(input: File, outputJar: File) {
        val status = synchronized(legacyDxLock) {
            LegacyDxMain.run(LegacyDxMain.Arguments().apply {
                fileNames = arrayOf(input.path)
                outName = outputJar.path
                jarOutput = true
            })
        }
        if (status != 0 || !outputJar.isFile) {
            throw IOException("Legacy dx failed (status $status) for ${input.path}")
        }
    }

    /**
     * Boot class path jars readable by the app, handed to D8 as library input.
     * zh-CN: 应用可读的引导类路径 jar, 作为 D8 的 library 输入.
     */
    @JvmStatic
    fun collectRuntimeLibraries(): List<File> = buildList {
        System.getProperty("java.boot.class.path")?.let(::add)
        System.getenv("BOOTCLASSPATH")?.let(::add)
        System.getenv("DEX2OATBOOTCLASSPATH")?.let(::add)
    }.asSequence()
        .flatMap { it.split(File.pathSeparator).asSequence() }
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map(::File)
        .filter { it.exists() && it.canRead() }
        .distinctBy { it.path }
        .toList()

}
