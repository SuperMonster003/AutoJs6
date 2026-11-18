package org.autojs.autojs.apkbuilder.template

import org.autojs.autojs.rhino.ClassFileDexer
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Converts the class files of the jars and AARs inside a project to DEX while the project archive is written
 * (docs/inrt-slim/ROADMAP.md D3, P2.5), so that a packaged app without D8 loads them with `runtime.loadJar` / `loadAar` as
 * they are (`AndroidClassLoader`, P2.2). Each converted file keeps its path and name, so scripts do not change.
 *
 * - A `.jar` with class entries and no top-level `classes*.dex` ([ClassFileDexer.JarContent.CLASSES]) becomes a jar of
 *   `classes*.dex` plus its other entries (resources; signature files are dropped, the content changed).
 * - An `.aar` whose `classes.jar` and jars under `libs/` hold class files gets one `classes.jar` with the DEX of all of them (the
 *   entries merged the way `AndroidClassLoader.mergeAarToJar` merges them at runtime, the first of duplicate names wins) and
 *   loses the jars under `libs/`; its other entries (manifest, resources, native libraries) stay as they are. An AAR that already
 *   holds a DEX jar is left alone.
 * - Everything else, and files that are not valid zip archives, are archived unchanged.
 *
 * The DEX targets [minApi], the minimum SDK of the packaged app, since the build device is not the device that runs it. A
 * failed conversion fails the build with an [IOException] that names the file (its path in the project).
 *
 * zh-CN: 写项目归档时把项目内 jar 与 AAR 中的 class 文件转换为 DEX (docs/inrt-slim/ROADMAP.md D3, P2.5), 使不带 D8 的打包应用可以直接用
 * `runtime.loadJar` / `loadAar` 加载它们 (`AndroidClassLoader`, P2.2). 转换后的文件路径与文件名不变, 脚本无需修改.
 *
 * - 含 class 条目且没有顶层 `classes*.dex` 的 `.jar` ([ClassFileDexer.JarContent.CLASSES]) 变为含 `classes*.dex` 与其余条目 (资源;
 *   内容已改变, 签名文件去掉) 的 jar.
 * - `classes.jar` 与 `libs/` 下的 jar 含 class 文件的 `.aar`: 得到一个包含它们全部 DEX 的 `classes.jar` (按 `AndroidClassLoader.mergeAarToJar`
 *   运行时的合并方式合并条目, 重名时保留第一个), 去掉 `libs/` 下的 jar; 其他条目 (清单, 资源, 原生库) 不变. 已含 DEX jar 的 AAR 不处理.
 * - 其他文件, 以及不是有效 zip 的文件, 原样归档.
 *
 * DEX 的目标 API 级别为 [minApi], 即打包应用的最低 SDK, 因为构建所在的设备不是运行它的设备. 转换失败时构建以 [IOException] 失败,
 * 并给出文件 (在项目中的路径).
 */
internal class ProjectJarDexer(
    private val workDir: File,
    private val minApi: Int,
    private val failureMessage: (relativePath: String, cause: Throwable) -> String,
) {

    enum class Conversion { JAR, AAR }

    private var sequence = 0

    /**
     * The converted copy of [file] (a project file at [relativePath]) under [workDir], or null when it is archived as it
     * is. zh-CN: [file] (项目中位于 [relativePath] 的文件) 在 [workDir] 下的转换副本; 原样归档时为 null.
     */
    @Throws(IOException::class)
    fun convertedOrNull(file: File, relativePath: String): File? {
        val conversion = conversionOf(file) ?: return null
        val target = File(workDir, "${sequence++}-${file.name}")
        val work = File(workDir, "${sequence++}-work").apply { mkdirs() }
        try {
            when (conversion) {
                Conversion.JAR -> convertJar(file, target, work)
                Conversion.AAR -> convertAar(file, target, work)
            }
        } catch (failure: VirtualMachineError) {
            throw failure
        } catch (failure: Throwable) {
            target.delete()
            throw IOException(failureMessage(relativePath, failure), failure)
        } finally {
            work.deleteRecursively()
        }
        return target
    }

    private fun convertJar(file: File, target: File, work: File) {
        val program = File(work, "program.jar")
        val resources = ZipFile(file).use { zip ->
            val entries = zip.entries().toList().filter { !it.isDirectory }
            writeEntries(program, entries.filter { ClassFileDexer.isProgramClassEntry(it.name) }.map { it.name to zip.getInputStream(it).use(InputStream::readBytes) })
            entries.filter { isKeptResource(it.name) }.map { it.name to zip.getInputStream(it).use(InputStream::readBytes) }
        }
        writeDexJar(program, resources, target, work)
    }

    private fun convertAar(file: File, target: File, work: File) {
        val program = File(work, "program.jar")
        val classes = LinkedHashMap<String, ByteArray>()
        val resources = LinkedHashMap<String, ByteArray>()
        ZipFile(file).use { aar ->
            aar.entries().toList().filter { !it.isDirectory && isAarJarEntry(it.name) }.forEach { nested ->
                aar.getInputStream(nested).use { readNestedJar(it) }.forEach { (name, bytes) ->
                    when {
                        ClassFileDexer.isProgramClassEntry(name) -> classes.putIfAbsent(name, bytes)
                        isKeptResource(name) -> resources.putIfAbsent(name, bytes)
                    }
                }
            }
        }
        writeEntries(program, classes.toList())
        val classesJar = File(work, "classes.jar")
        writeDexJar(program, resources.toList(), classesJar, work)
        ZipFile(file).use { aar ->
            ZipOutputStream(target.outputStream().buffered()).use { out ->
                aar.entries().toList().forEach { entry ->
                    if (isAarJarEntry(entry.name)) return@forEach
                    out.putNextEntry(ZipEntry(entry.name))
                    if (!entry.isDirectory) aar.getInputStream(entry).use { it.copyTo(out) }
                    out.closeEntry()
                }
                out.putNextEntry(ZipEntry(AAR_CLASSES_JAR))
                classesJar.inputStream().use { it.copyTo(out) }
                out.closeEntry()
            }
        }
    }

    private fun writeDexJar(program: File, resources: List<Pair<String, ByteArray>>, target: File, work: File) {
        val output = File(work, "d8").apply { mkdirs() }
        val dexFiles = ClassFileDexer.runD8(program, output, minApi)
        if (dexFiles.isEmpty()) throw IOException("D8 did not produce any classes*.dex")
        writeEntries(target, dexFiles.map { it.name to it.readBytes() } + resources)
    }

    private fun writeEntries(target: File, entries: List<Pair<String, ByteArray>>) {
        ZipOutputStream(target.outputStream().buffered()).use { out ->
            entries.forEach { (name, bytes) ->
                out.putNextEntry(ZipEntry(name))
                out.write(bytes)
                out.closeEntry()
            }
        }
    }

    companion object {

        private const val AAR_CLASSES_JAR = "classes.jar"
        private const val AAR_LIBS_PREFIX = "libs/"
        private val DEX_NAME = Regex("classes\\d*\\.dex")

        /**
         * The conversion [file] needs, by its name and content, or null. zh-CN: 按文件名与内容判断 [file] 需要的转换, 不需要时为 null.
         */
        @JvmStatic
        fun conversionOf(file: File): Conversion? {
            val name = file.name.lowercase()
            return when {
                name.endsWith(".jar") -> Conversion.JAR.takeIf {
                    runCatching { ClassFileDexer.jarContent(file) }.getOrNull() == ClassFileDexer.JarContent.CLASSES
                }
                name.endsWith(".aar") -> Conversion.AAR.takeIf { runCatching { aarNeedsConversion(file) }.getOrDefault(false) }
                else -> null
            }
        }

        /** Same rule as `AndroidClassLoader.isAarJarEntry`. zh-CN: 与 `AndroidClassLoader.isAarJarEntry` 的规则相同. */
        @JvmStatic
        fun isAarJarEntry(name: String): Boolean {
            val normalized = name.lowercase()
            return normalized == AAR_CLASSES_JAR || normalized.startsWith(AAR_LIBS_PREFIX) && normalized.endsWith(".jar")
        }

        /**
         * An entry kept next to the DEX: not a class file, not a DEX, not the manifest or a signature file (the rule of
         * `AndroidClassLoader.isLoadableJarEntry`). zh-CN: 与 DEX 一起保留的条目: 不是 class 文件, 不是 DEX, 也不是清单或签名文件
         * (`AndroidClassLoader.isLoadableJarEntry` 的规则).
         */
        @JvmStatic
        fun isKeptResource(name: String): Boolean {
            if (name.endsWith(".class") || DEX_NAME.matches(name)) return false
            val normalized = name.lowercase()
            if (!normalized.startsWith("meta-inf/")) return true
            return normalized != "meta-inf/manifest.mf" &&
                !normalized.endsWith(".sf") && !normalized.endsWith(".rsa") && !normalized.endsWith(".dsa")
        }

        private fun aarNeedsConversion(aar: File): Boolean = ZipFile(aar).use { zip ->
            var classes = false
            for (entry in zip.entries()) {
                if (entry.isDirectory || !isAarJarEntry(entry.name)) continue
                val names = zip.getInputStream(entry).use { readNestedJar(it) }.map { it.first }
                if (names.any { DEX_NAME.matches(it) }) return@use false
                if (names.any(ClassFileDexer::isProgramClassEntry)) classes = true
            }
            classes
        }

        private fun readNestedJar(input: InputStream): List<Pair<String, ByteArray>> = buildList {
            ZipInputStream(input).use { jar ->
                generateSequence { jar.nextEntry }.forEach { entry ->
                    if (!entry.isDirectory) add(entry.name to jar.readBytes())
                }
            }
        }

    }

}
