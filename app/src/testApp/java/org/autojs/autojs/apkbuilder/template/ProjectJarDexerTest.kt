package org.autojs.autojs.apkbuilder.template

import org.autojs.autojs.rhino.ClassFileDexer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * [ProjectJarDexer], the conversion of the project jars and AARs while the project archive is written
 * (docs/inrt-slim/ROADMAP.md P2.5): which files it converts, what a converted jar and AAR hold, and the error that names the
 * file. The conversions need D8 and are skipped where R8 is not on the classpath (the inrt flavor, which does not package).
 *
 * zh-CN: [ProjectJarDexer], 即写项目归档时对项目内 jar 与 AAR 的转换 (docs/inrt-slim/ROADMAP.md P2.5): 转换哪些文件, 转换后的 jar 与 AAR
 * 包含什么, 以及给出文件名的错误. 转换需要 D8, classpath 上没有 R8 时跳过 (inrt 风味, 它不负责打包).
 */
class ProjectJarDexerTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    class Probe {
        fun value(): String = "probe"
    }

    class Extra {
        fun value(): Int = 2
    }

    @Test
    fun `conversionOf picks class jars and the AARs whose jars hold classes`() {
        val classJar = zip("a.jar", classEntries(Probe::class.java))
        val dexJar = zip("b.jar", mapOf("classes.dex" to DEX_BYTES))

        assertEquals(ProjectJarDexer.Conversion.JAR, ProjectJarDexer.conversionOf(classJar))
        assertEquals(ProjectJarDexer.Conversion.JAR, ProjectJarDexer.conversionOf(zip("UPPER.JAR", classEntries(Probe::class.java))))
        assertNull(ProjectJarDexer.conversionOf(dexJar))
        assertNull(ProjectJarDexer.conversionOf(zip("resources.jar", mapOf("a.txt" to byteArrayOf(1), "module-info.class" to byteArrayOf(2)))))
        assertNull(ProjectJarDexer.conversionOf(zip("classes.zip", classEntries(Probe::class.java))))
        assertNull(ProjectJarDexer.conversionOf(temporaryFolder.newFile("text.jar").apply { writeText("not a zip") }))

        assertEquals(ProjectJarDexer.Conversion.AAR, ProjectJarDexer.conversionOf(zip("a.aar", mapOf("classes.jar" to classJar.readBytes()))))
        assertEquals(ProjectJarDexer.Conversion.AAR, ProjectJarDexer.conversionOf(zip("b.aar", mapOf("libs/x.jar" to classJar.readBytes()))))
        assertNull(ProjectJarDexer.conversionOf(zip("c.aar", mapOf("classes.jar" to dexJar.readBytes()))))
        assertNull(ProjectJarDexer.conversionOf(zip("d.aar", mapOf("classes.jar" to classJar.readBytes(), "libs/y.jar" to dexJar.readBytes()))))
        assertNull(ProjectJarDexer.conversionOf(zip("e.aar", mapOf("AndroidManifest.xml" to byteArrayOf(1), "res/raw/x.jar" to classJar.readBytes()))))
    }

    @Test
    fun `resources next to the DEX leave out class files, DEX, the manifest and signatures`() {
        assertTrue(ProjectJarDexer.isKeptResource("res/a.txt"))
        assertTrue(ProjectJarDexer.isKeptResource("META-INF/services/java.sql.Driver"))
        assertFalse(ProjectJarDexer.isKeptResource("a/B.class"))
        assertFalse(ProjectJarDexer.isKeptResource("classes2.dex"))
        assertFalse(ProjectJarDexer.isKeptResource("META-INF/MANIFEST.MF"))
        assertFalse(ProjectJarDexer.isKeptResource("META-INF/CERT.SF"))
        assertFalse(ProjectJarDexer.isKeptResource("META-INF/CERT.RSA"))
        assertTrue(ProjectJarDexer.isAarJarEntry("classes.jar"))
        assertTrue(ProjectJarDexer.isAarJarEntry("libs/a.JAR"))
        assertFalse(ProjectJarDexer.isAarJarEntry("res/raw/a.jar"))
    }

    @Test
    fun `a converted jar holds DEX and keeps its resources`() {
        assumeD8()
        val jar = zip(
            "lib.jar",
            classEntries(Probe::class.java) + mapOf(
                "res/a.txt" to "text".toByteArray(),
                "META-INF/MANIFEST.MF" to "Manifest-Version: 1.0\n".toByteArray(),
                "META-INF/CERT.SF" to byteArrayOf(1),
                "META-INF/services/x.Y" to "x.Z".toByteArray(),
            ),
        )

        val converted = checkNotNull(dexer().convertedOrNull(jar, "libs/lib.jar"))

        val entries = entries(converted)
        assertEquals(listOf("classes.dex", "res/a.txt", "META-INF/services/x.Y"), entries.keys.toList())
        assertTrue(String(entries.getValue("classes.dex"), Charsets.ISO_8859_1).contains(descriptor(Probe::class.java)))
        assertEquals("text", String(entries.getValue("res/a.txt")))
        assertEquals(ClassFileDexer.JarContent.DEX, ClassFileDexer.jarContent(converted))
        assertEquals("lib.jar", converted.name.substringAfter('-'))
    }

    @Test
    fun `a converted AAR has one classes jar of DEX and no libs jars`() {
        assumeD8()
        val classesJar = zip("classes.jar", classEntries(Probe::class.java) + mapOf("res-in-jar.txt" to "jar".toByteArray()))
        val extraJar = zip("extra.jar", classEntries(Extra::class.java) + classEntries(Probe::class.java))
        val aar = zip(
            "lib.aar",
            mapOf(
                "AndroidManifest.xml" to "<manifest/>".toByteArray(),
                "classes.jar" to classesJar.readBytes(),
                "libs/extra.jar" to extraJar.readBytes(),
                "res/values/values.xml" to "<resources/>".toByteArray(),
                "jni/arm64-v8a/libx.so" to byteArrayOf(0x7f, 0x45),
            ),
        )

        val converted = checkNotNull(dexer().convertedOrNull(aar, "lib.aar"))

        val entries = entries(converted)
        assertEquals(
            listOf("AndroidManifest.xml", "res/values/values.xml", "jni/arm64-v8a/libx.so", "classes.jar"),
            entries.keys.toList(),
        )
        assertEquals("<manifest/>", String(entries.getValue("AndroidManifest.xml")))
        val nested = nestedEntries(entries.getValue("classes.jar"))
        assertEquals(listOf("classes.dex", "res-in-jar.txt"), nested.keys.toList())
        val dex = String(nested.getValue("classes.dex"), Charsets.ISO_8859_1)
        assertTrue(dex.contains(descriptor(Probe::class.java)))
        assertTrue(dex.contains(descriptor(Extra::class.java)))
        assertNull(ProjectJarDexer.conversionOf(converted))
    }

    /**
     * The alternative the packaged-app notice gives for ZXing (docs/inrt-slim/ROADMAP.md P6.9, `ZXING_ALTERNATIVE` of
     * PluginJavaPackageCatalog): its core jar, put in a project, becomes a jar of DEX that runtime.loadJar loads in a packaged
     * app, and the call of the documentation example gives a 240 x 240 matrix. The jar is the one the host flavor resolves
     * (through ZXing Android Embedded); the inrt flavor has neither ZXing nor D8 and skips this.
     *
     * zh-CN: 打包应用的说明给 ZXing 的替代办法 (docs/inrt-slim/ROADMAP.md P6.9, PluginJavaPackageCatalog 的 `ZXING_ALTERNATIVE`): 把它的核心
     * jar 放进项目, 打包时转换为 DEX jar, 打包应用中由 runtime.loadJar 加载; 文档示例的调用得到 240 x 240 的矩阵. jar 取自宿主风味解析到的
     * 版本 (经 ZXing Android Embedded 引入); inrt 风味既没有 ZXing 也没有 D8, 跳过本用例.
     */
    @Test
    fun `the core jar of ZXing converts for a packaged app`() {
        assumeD8()
        val writer = runCatching { Class.forName("com.google.zxing.MultiFormatWriter", true, javaClass.classLoader) }.getOrNull()
        assumeTrue("ZXing is not on the classpath of this flavor", writer != null)
        val jar = File(checkNotNull(writer!!.protectionDomain?.codeSource).location.toURI())
        assertTrue(jar.path, jar.isFile)
        assertEquals(ProjectJarDexer.Conversion.JAR, ProjectJarDexer.conversionOf(jar))

        val converted = checkNotNull(dexer().convertedOrNull(jar, "libs/${jar.name}"))

        assertEquals(ClassFileDexer.JarContent.DEX, ClassFileDexer.jarContent(converted))
        val dex = entries(converted).filterKeys { it.matches(Regex("classes\\d*\\.dex")) }.values
            .joinToString("") { String(it, Charsets.ISO_8859_1) }
        assertTrue(dex.contains("Lcom/google/zxing/MultiFormatWriter;"))
        assertTrue(dex.contains("Lcom/google/zxing/qrcode/QRCodeWriter;"))

        val qrCode = Class.forName("com.google.zxing.BarcodeFormat", true, javaClass.classLoader).getField("QR_CODE").get(null)
        val encode = writer.getMethod("encode", String::class.java, qrCode.javaClass, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
        val matrix = encode.invoke(writer.getDeclaredConstructor().newInstance(), "AutoJs6", qrCode, 240, 240)
        assertEquals(240, matrix.javaClass.getMethod("getWidth").invoke(matrix))
        println("ZXing core jar converted for a packaged app: ${jar.name} (${jar.length()} bytes) -> ${converted.length()} bytes")
    }

    @Test
    fun `files that need no conversion are archived as they are`() {
        assertNull(dexer().convertedOrNull(zip("b.jar", mapOf("classes.dex" to DEX_BYTES)), "b.jar"))
        assertNull(dexer().convertedOrNull(temporaryFolder.newFile("main.js").apply { writeText("1") }, "main.js"))
    }

    @Test
    fun `a failed conversion names the file`() {
        assumeD8()
        val broken = zip("broken.jar", mapOf("org/autojs/Broken.class" to ByteArray(64) { 0x42 }))

        val failure = assertThrows(IOException::class.java) { dexer().convertedOrNull(broken, "lib/broken.jar") }

        assertTrue(failure.message.orEmpty(), failure.message.orEmpty().startsWith("lib/broken.jar: "))
        assertEquals("com.android.tools.r8.CompilationFailedException", failure.cause?.javaClass?.name)
    }

    // probeD8 rather than isD8Available: the latter warns through android.util.Log when D8 is absent, which throws here.
    private fun assumeD8() = assumeTrue("R8 is not on the classpath of this flavor", ClassFileDexer.probeD8(ClassFileDexer::class.java.classLoader))

    private fun dexer() = ProjectJarDexer(temporaryFolder.newFolder(), minApi = 24) { path, cause -> "$path: ${cause.message}" }

    private fun classEntries(type: Class<*>): Map<String, ByteArray> {
        val entry = type.name.replace('.', '/') + ".class"
        val bytes = checkNotNull(type.classLoader).getResourceAsStream(entry)?.use { it.readBytes() } ?: error("Missing class file $entry")
        return mapOf(entry to bytes)
    }

    private fun zip(name: String, entries: Map<String, ByteArray>): File {
        val file = File(temporaryFolder.newFolder(), name)
        ZipOutputStream(file.outputStream()).use { out ->
            entries.forEach { (entryName, bytes) ->
                out.putNextEntry(ZipEntry(entryName))
                out.write(bytes)
                out.closeEntry()
            }
        }
        return file
    }

    private fun entries(file: File): LinkedHashMap<String, ByteArray> = ZipFile(file).use { zip ->
        zip.entries().toList().associateTo(LinkedHashMap()) { it.name to zip.getInputStream(it).use { input -> input.readBytes() } }
    }

    private fun nestedEntries(bytes: ByteArray): LinkedHashMap<String, ByteArray> = LinkedHashMap<String, ByteArray>().apply {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            generateSequence { zip.nextEntry }.forEach { put(it.name, zip.readBytes()) }
        }
    }

    private fun descriptor(type: Class<*>) = "L" + type.name.replace('.', '/') + ";"

    private companion object {
        val DEX_BYTES = byteArrayOf(0x64, 0x65, 0x78, 0x0a)
    }

}
