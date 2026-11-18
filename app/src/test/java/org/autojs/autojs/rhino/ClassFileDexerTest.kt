package org.autojs.autojs.rhino

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import java.util.zip.ZipFile

/**
 * [ClassFileDexer] on a plain JVM: the same legacy dx and, in the app flavor, the same `com.android.tools.r8` the host
 * bundles. Covers the D8 probe and the jar classification of docs/inrt-slim/ROADMAP.md P2.2, the order of the converters
 * for generated classes (D12: legacy dx first, D8 only when dx refuses the input), the error of an app without D8, and the
 * D8 half (runD8, packDexJar), which is skipped where R8 is not on the classpath (the inrt flavor). Device behavior is in
 * `ClassFileDexerDeviceTest` and `tools/inrt-slim/runtime-dex/`.
 *
 * zh-CN: 在纯 JVM 上测试 [ClassFileDexer]: 与宿主相同的旧版 dx, 以及 (app 风味中) 与宿主相同的 `com.android.tools.r8`. 覆盖
 * docs/inrt-slim/ROADMAP.md P2.2 的 D8 探测与 jar 分类, 生成类的转换顺序 (D12: 先用旧版 dx, dx 拒绝输入时才用 D8), 不带 D8 的应用
 * 给出的错误, 以及 D8 部分 (runD8, packDexJar; classpath 上没有 R8 时跳过, 即 inrt 风味). 设备上的行为见
 * `ClassFileDexerDeviceTest` 与 `tools/inrt-slim/runtime-dex/`.
 */
class ClassFileDexerTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val warnings = mutableListOf<String>()
    private lateinit var originalLog: (String, Throwable?) -> Unit

    class Probe {
        fun value(): String = "P5_PROBE_OK"
    }

    class First {
        fun value(): Int = 1
    }

    class Second {
        fun value(): Int = 2
    }

    class Third {
        fun value(): Int = 3
    }

    class Fourth {
        fun value(): Int = 4
    }

    @Before
    fun captureWarnings() {
        originalLog = ClassFileDexer.log
        ClassFileDexer.log = { message, _ -> synchronized(warnings) { warnings += message } }
    }

    @After
    fun restore() {
        ClassFileDexer.log = originalLog
        ClassFileDexer.d8AvailabilityOverride = null
    }

    @Test
    fun `probeD8 finds D8 only through a loader that has it`() {
        val onClasspath = runCatching { Class.forName(D8_CLASS, false, javaClass.classLoader) }.isSuccess

        assertEquals(onClasspath, ClassFileDexer.probeD8(javaClass.classLoader))
        assertEquals(onClasspath, ClassFileDexer.isD8Available)
        assertFalse(ClassFileDexer.probeD8(object : ClassLoader(null) {}))
    }

    @Test
    fun `the override decides isD8Available`() {
        ClassFileDexer.d8AvailabilityOverride = false
        assertFalse(ClassFileDexer.isD8Available)
        ClassFileDexer.d8AvailabilityOverride = null
        assertEquals(ClassFileDexer.probeD8(ClassFileDexer::class.java.classLoader), ClassFileDexer.isD8Available)
    }

    @Test
    fun `jarContent tells dex jars, class jars and the rest apart`() {
        fun jar(vararg names: String) = zip(names.associateWith { byteArrayOf(1, 2, 3) })

        assertEquals(ClassFileDexer.JarContent.DEX, ClassFileDexer.jarContent(jar("classes.dex")))
        assertEquals(ClassFileDexer.JarContent.DEX, ClassFileDexer.jarContent(jar("res.txt", "classes2.dex", "classes.dex")))
        // A jar of both is loaded as DEX: DexClassLoader reads the top-level dex only.
        assertEquals(ClassFileDexer.JarContent.DEX, ClassFileDexer.jarContent(jar("a/B.class", "classes.dex")))
        assertEquals(ClassFileDexer.JarContent.CLASSES, ClassFileDexer.jarContent(jar("META-INF/MANIFEST.MF", "a/B.class")))
        assertEquals(ClassFileDexer.JarContent.CLASSES, ClassFileDexer.jarContent(jar("B.class", "lib/classes.dex")))
        assertEquals(
            ClassFileDexer.JarContent.OTHER,
            ClassFileDexer.jarContent(jar("module-info.class", "META-INF/versions/9/a/B.class", "a/b.properties")),
        )
        assertEquals(ClassFileDexer.JarContent.OTHER, ClassFileDexer.jarContent(jar("lib/classes.dex", "classes.dex.txt")))
        assertThrows(IOException::class.java) {
            ClassFileDexer.jarContent(temporaryFolder.newFile("not-a-zip.jar").apply { writeText("text") })
        }
    }

    @Test
    fun `isProgramClassEntry skips module-info and META-INF`() {
        assertTrue(ClassFileDexer.isProgramClassEntry("a/b/C.class"))
        assertTrue(ClassFileDexer.isProgramClassEntry("C.class"))
        assertFalse(ClassFileDexer.isProgramClassEntry("module-info.class"))
        assertFalse(ClassFileDexer.isProgramClassEntry("META-INF/versions/11/module-info.class"))
        assertFalse(ClassFileDexer.isProgramClassEntry("META-INF/versions/11/a/C.class"))
        assertFalse(ClassFileDexer.isProgramClassEntry("a/C.class.txt"))
    }

    @Test
    fun `generated classes go through legacy dx first`() {
        val output = File(temporaryFolder.root, "generated.jar")

        ClassFileDexer.convertGeneratedToDexJar(classJar(48, Probe::class.java), output, temporaryFolder.newFolder("work"))

        val dex = singleDex(output)
        assertTrue(String(dex, Charsets.ISO_8859_1).contains(PROBE_DESCRIPTOR))
        assertFalse("D8 converted a class legacy dx accepts", isD8Output(dex))
        assertEquals(emptyList<String>(), warnings)
    }

    @Test
    fun `generated classes that legacy dx refuses fall back to D8`() {
        assumeTrue("R8 is not on the classpath of this flavor", ClassFileDexer.isD8Available)
        val output = File(temporaryFolder.root, "generated.jar")

        // Class file version 52: legacy dx 1.7.0 refuses it with an error status.
        ClassFileDexer.convertGeneratedToDexJar(classJar(52, Probe::class.java), output, temporaryFolder.newFolder("work"))

        val dex = singleDex(output)
        assertTrue(String(dex, Charsets.ISO_8859_1).contains(PROBE_DESCRIPTOR))
        assertTrue("the fallback did not run D8", isD8Output(dex))
        assertEquals(1, warnings.count { it.startsWith("Legacy dx failed, trying D8") })
    }

    @Test
    fun `without D8 a generated class that legacy dx refuses fails with the error of dx`() {
        ClassFileDexer.d8AvailabilityOverride = false
        val output = File(temporaryFolder.root, "generated.jar")

        val failure = assertThrows(IOException::class.java) {
            ClassFileDexer.convertGeneratedToDexJar(classJar(52, Probe::class.java), output, temporaryFolder.newFolder("work"))
        }

        assertTrue(failure.message.orEmpty(), failure.message.orEmpty().startsWith("Legacy dx failed (status"))
        assertFalse(failure is RuntimeDexCompilationUnavailableException)
        assertEquals(emptyList<String>(), warnings)
    }

    @Test
    fun `without D8 class jars are refused with the error of runtime DEX compilation`() {
        ClassFileDexer.d8AvailabilityOverride = false
        val input = classJar(52, Probe::class.java)
        val work = temporaryFolder.newFolder("work")

        val converted = assertThrows(RuntimeDexCompilationUnavailableException::class.java) {
            ClassFileDexer.convertToDexJar(input, File(work, "out.jar"), work, minApi = 24)
        }
        val compiled = assertThrows(RuntimeDexCompilationUnavailableException::class.java) {
            ClassFileDexer.runD8(input, temporaryFolder.newFolder("d8"), minApi = 24, runtimeLibraries = emptyList())
        }

        for (failure in listOf(converted, compiled)) {
            assertEquals(input, failure.input)
            assertTrue(failure.message.orEmpty(), failure.message.orEmpty().contains(input.path))
            assertTrue(failure.message.orEmpty(), failure.message.orEmpty().contains("Runtime DEX compilation"))
        }
        assertFalse(File(work, "out.jar").exists())
    }

    @Test
    fun `legacy dx runs one conversion at a time`() {
        val classes = listOf(First::class.java, Second::class.java, Third::class.java, Fourth::class.java)
        val inputs = classes.map { classJar(48, it) }
        val pool = Executors.newFixedThreadPool(classes.size)
        try {
            repeat(3) { round ->
                val outputs = classes.indices.map { File(temporaryFolder.root, "parallel-$round-$it.jar") }
                pool.invokeAll(classes.indices.map { index ->
                    Callable { ClassFileDexer.convertWithLegacyDx(inputs[index], outputs[index]) }
                }).forEach { it.get(60, TimeUnit.SECONDS) }
                classes.forEachIndexed { index, type ->
                    val text = String(singleDex(outputs[index]), Charsets.ISO_8859_1)
                    classes.forEach { other ->
                        assertEquals("round $round, ${type.simpleName} has ${other.simpleName}", other == type, text.contains(descriptor(other)))
                    }
                }
            }
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun `runD8 turns a class jar into classes dex`() {
        assumeTrue("R8 is not on the classpath of this flavor", ClassFileDexer.isD8Available)
        val output = temporaryFolder.newFolder("d8")

        val dexFiles = ClassFileDexer.runD8(classJar(null, Probe::class.java), output, minApi = 24, runtimeLibraries = emptyList())

        assertEquals(listOf("classes.dex"), dexFiles.map { it.name })
        val bytes = dexFiles.single().readBytes()
        assertEquals("dex\n", String(bytes, 0, 4, Charsets.US_ASCII))
        assertTrue(String(bytes, Charsets.ISO_8859_1).contains(PROBE_DESCRIPTOR))
        assertEquals(dexFiles, ClassFileDexer.dexOutputs(output))
    }

    @Test
    fun `convertToDexJar writes a dex jar that jarContent recognizes`() {
        assumeTrue("R8 is not on the classpath of this flavor", ClassFileDexer.isD8Available)
        val input = classJar(null, Probe::class.java)
        val output = File(temporaryFolder.root, "converted.jar")

        assertEquals(ClassFileDexer.JarContent.CLASSES, ClassFileDexer.jarContent(input))
        ClassFileDexer.convertToDexJar(input, output, temporaryFolder.newFolder("work"), minApi = 24)

        assertEquals(ClassFileDexer.JarContent.DEX, ClassFileDexer.jarContent(output))
        assertTrue(isD8Output(singleDex(output)))
    }

    @Test
    fun `packDexJar writes the DexClassLoader layout`() {
        assumeTrue("R8 is not on the classpath of this flavor", ClassFileDexer.isD8Available)
        val output = temporaryFolder.newFolder("d8")
        val dexFiles = ClassFileDexer.runD8(classJar(null, Probe::class.java), output, minApi = 24, runtimeLibraries = emptyList())
        val dexJar = File(temporaryFolder.root, "out.jar")

        ClassFileDexer.packDexJar(dexFiles, dexJar)

        ZipFile(dexJar).use { zip ->
            val entries = zip.entries().toList()
            assertEquals(listOf("classes.dex"), entries.map { it.name })
            zip.getInputStream(entries.single()).use { input ->
                assertEquals("dex\n", String(input.readNBytes(4), Charsets.US_ASCII))
            }
        }
    }

    @Test
    fun `packDexJar replaces an existing file and rejects an empty list`() {
        val dexJar = temporaryFolder.newFile("stale.jar").apply { writeText("stale") }
        val dex = temporaryFolder.newFile("classes.dex").apply { writeBytes(byteArrayOf(0x64, 0x65, 0x78, 0x0a)) }

        ClassFileDexer.packDexJar(listOf(dex), dexJar)
        ZipFile(dexJar).use { zip -> assertEquals(listOf("classes.dex"), zip.entries().toList().map { it.name }) }

        assertThrows(IOException::class.java) { ClassFileDexer.packDexJar(emptyList(), dexJar) }
    }

    @Test
    fun `runD8 reports broken input as an exception instead of exiting`() {
        assumeTrue("R8 is not on the classpath of this flavor", ClassFileDexer.isD8Available)
        val broken = File(temporaryFolder.root, "broken.jar")
        JarOutputStream(FileOutputStream(broken)).use { jar ->
            jar.putNextEntry(JarEntry("org/autojs/Broken.class"))
            jar.write(ByteArray(64) { 0x42 })
            jar.closeEntry()
        }
        val output = temporaryFolder.newFolder("d8")

        val failure = assertThrows(Exception::class.java) {
            ClassFileDexer.runD8(broken, output, minApi = 24, runtimeLibraries = emptyList())
        }
        assertEquals("com.android.tools.r8.CompilationFailedException", failure.javaClass.name)
        assertEquals(emptyList<File>(), ClassFileDexer.dexOutputs(output))
    }

    /** A jar of [classes]; [version] replaces the major version of each class file (null keeps the compiled one). */
    private fun classJar(version: Int?, vararg classes: Class<*>): File {
        val jar = File(temporaryFolder.root, "input-${System.nanoTime()}.jar")
        JarOutputStream(FileOutputStream(jar)).use { out ->
            classes.forEach { type ->
                val entry = type.name.replace('.', '/') + ".class"
                val bytes = checkNotNull(type.classLoader).getResourceAsStream(entry)?.use { it.readBytes() }
                    ?: error("Missing class file $entry")
                if (version != null) {
                    bytes[4] = 0
                    bytes[5] = 0
                    bytes[6] = (version shr 8).toByte()
                    bytes[7] = version.toByte()
                }
                out.putNextEntry(JarEntry(entry))
                out.write(bytes)
                out.closeEntry()
            }
        }
        return jar
    }

    private fun zip(entries: Map<String, ByteArray>): File {
        val file = File(temporaryFolder.root, "zip-${System.nanoTime()}.jar")
        JarOutputStream(FileOutputStream(file)).use { out ->
            entries.forEach { (name, bytes) ->
                out.putNextEntry(JarEntry(name))
                out.write(bytes)
                out.closeEntry()
            }
        }
        return file
    }

    private fun singleDex(jar: File): ByteArray = ZipFile(jar).use { zip ->
        val entries = zip.entries().toList().filter { it.name.endsWith(".dex") }
        assertEquals(listOf("classes.dex"), entries.map { it.name })
        zip.getInputStream(entries.single()).use { it.readBytes() }
    }

    /** D8 leaves its marker (`~~D8{...}`) in the string pool; dx does not. zh-CN: D8 在字符串池里留下标记, dx 不会. */
    private fun isD8Output(dex: ByteArray) = String(dex, Charsets.ISO_8859_1).contains("~~D8{")

    private fun descriptor(type: Class<*>) = "L" + type.name.replace('.', '/') + ";"

    private companion object {
        const val D8_CLASS = "com.android.tools.r8.D8"
        const val PROBE_DESCRIPTOR = "Lorg/autojs/autojs/rhino/ClassFileDexerTest\$Probe;"
    }

}
