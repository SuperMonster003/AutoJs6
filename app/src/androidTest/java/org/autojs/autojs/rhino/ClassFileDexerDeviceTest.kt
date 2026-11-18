package org.autojs.autojs.rhino

import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * The converters of [ClassFileDexer] on a device. Generated classes go through legacy dx first on every API level and D8
 * takes over what dx refuses (D12); on API 24 / 25 D8 runs on the `java.nio.file` of `desugar_jdk_libs_nio` and legacy dx
 * is also its fallback for jars. The cases named `withoutD8...` force the state of a packaged app without R8
 * (docs/inrt-slim/ROADMAP.md P2.2), which is the real state of the inrt flavor once R8 is left out (P2.3); the cases that
 * need D8 are skipped there. The jars are the fixtures of `assets/rhino/class-syntax-cases.js`
 * (tools/rhino/build_class_fixtures.py): FIXTURE_JAR is class file version 51, FIXTURE_JAR_JAVA8 version 52.
 *
 * zh-CN: 设备上的 [ClassFileDexer] 转换器. 生成的类在所有 API 级别都先走旧版 dx, dx 拒绝的由 D8 接手 (D12); API 24 / 25 上 D8 依靠
 * `desugar_jdk_libs_nio` 的 `java.nio.file` 运行, 旧版 dx 也是 jar 转换时 D8 的回退. 名为 `withoutD8...` 的用例强制模拟不带 R8 的
 * 打包应用 (docs/inrt-slim/ROADMAP.md P2.2), 去掉 R8 之后 (P2.3) 这也是 inrt 风味的真实状态; 需要 D8 的用例在那里跳过. 所用 jar 是
 * `assets/rhino/class-syntax-cases.js` 的夹具 (tools/rhino/build_class_fixtures.py): FIXTURE_JAR 是 class 文件版本 51,
 * FIXTURE_JAR_JAVA8 是版本 52.
 */
class ClassFileDexerDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val root = File(instrumentation.targetContext.cacheDir, "class-file-dexer-${System.nanoTime()}").apply { mkdirs() }

    @After
    fun deleteFiles() {
        ClassFileDexer.d8AvailabilityOverride = null
        root.deleteRecursively()
    }

    @Test
    fun loadJarRunsJava8Classes() {
        assumeD8()
        val jar = fixture("FIXTURE_JAR_JAVA8")
        val loader = newLoader()
        repeat(2) { // The second load comes from the cache of the conversion.
            val type = loader.loadJar(jar).loadClass(JAVA8_CLASS)
            val instance = type.getConstructor(String::class.java).newInstance("java8")
            assertEquals("[hello java8]", type.getMethod("describe").invoke(instance))
        }
    }

    @Test
    fun convertToDexJarConvertsBothClassFileVersions() {
        assumeD8()
        for (name in listOf("FIXTURE_JAR", "FIXTURE_JAR_JAVA8")) {
            val output = File(root, "$name-out.jar")
            ClassFileDexer.convertToDexJar(fixture(name), output, root)
            assertTrue(name, "classes.dex" in entries(output))
            assertEquals(name, ClassFileDexer.JarContent.DEX, ClassFileDexer.jarContent(output))
        }
    }

    @Test
    fun generatedClassesGoThroughLegacyDxFirst() {
        val output = File(root, "generated.jar")
        ClassFileDexer.convertGeneratedToDexJar(fixture("FIXTURE_JAR"), output, root)
        assertFalse("D8 converted a class legacy dx accepts", isD8Output(entries(output).getValue("classes.dex")))
    }

    @Test
    fun generatedJava8ClassesFallBackToD8() {
        assumeD8()
        val output = File(root, "generated-java8.jar")
        ClassFileDexer.convertGeneratedToDexJar(fixture("FIXTURE_JAR_JAVA8"), output, root)
        assertTrue("the fallback did not run D8", isD8Output(entries(output).getValue("classes.dex")))
    }

    @Test
    fun defineClassAcceptsJava8Classes() {
        assumeD8() // Version 52: legacy dx refuses it and D8 takes over.
        val classes = entries(fixture("FIXTURE_JAR_JAVA8"))
        val bytes = classes.getValue("${NAMED_INTERFACE.replace('.', '/')}.class")
        val type = newLoader().defineClass(NAMED_INTERFACE, bytes)
        assertEquals("[text]", type.getMethod("wrap", String::class.java).invoke(null, "text"))
    }

    @Test
    fun orderedClasspathCompilesWithD8() {
        assumeD8()
        val dex = newLoader().loadJarWithExperimentalCompilerClasspath(fixture("FIXTURE_JAR_JAVA8"), listOf(fixture("FIXTURE_JAR")))
        val type = dex.loadClass(JAVA8_CLASS)
        val instance = type.getConstructor(String::class.java).newInstance("classpath")
        assertEquals("[hello classpath]", type.getMethod("describe").invoke(instance))
    }

    @Test
    fun brokenJarFailsWithoutEndingTheProcess() {
        val jar = File(root, "broken.jar")
        ZipOutputStream(jar.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("org/autojs/Broken.class"))
            out.write(ByteArray(64) { 0x42 })
            out.closeEntry()
        }
        val failure = runCatching { newLoader().loadJar(jar) }.exceptionOrNull()
        assertTrue("the broken jar loaded", failure != null)
        assertFalse("legacy dx hid the failure of D8", failure!!.message.orEmpty().contains("Legacy dx failed"))
    }

    @Test
    fun legacyDxAcceptsVersion51AndRefusesVersion52() {
        val output = File(root, "legacy.jar")
        ClassFileDexer.convertWithLegacyDx(fixture("FIXTURE_JAR"), output)
        assertTrue("classes.dex" in entries(output))
        val failure = runCatching { ClassFileDexer.convertWithLegacyDx(fixture("FIXTURE_JAR_JAVA8"), output) }.exceptionOrNull()
        assertTrue(failure.toString(), failure is java.io.IOException)
    }

    @Test
    fun withoutD8DexJarsLoadAsTheyAre() {
        val dexJar = File(root, "fixture-dex.jar")
        ClassFileDexer.convertWithLegacyDx(fixture("FIXTURE_JAR"), dexJar)
        ClassFileDexer.d8AvailabilityOverride = false
        val type = newLoader().loadJar(dexJar).loadClass(JAR_CLASS)
        val instance = type.getConstructor(String::class.java).newInstance("dex")
        assertEquals("[hello dex]", type.getMethod("describe").invoke(instance))
    }

    @Test
    fun withoutD8ClassJarsFailWithTheHint() {
        ClassFileDexer.d8AvailabilityOverride = false
        val loader = newLoader()
        for (name in listOf("FIXTURE_JAR", "FIXTURE_JAR_JAVA8")) {
            val jar = fixture(name)
            val failure = runCatching { loader.loadJar(jar) }.exceptionOrNull()
            assertTrue("$name: $failure", failure is RuntimeDexCompilationUnavailableException)
            assertEquals(name, hint(jar), failure!!.message)
            val classpathFailure = runCatching { loader.loadJarWithExperimentalCompilerClasspath(jar, listOf(fixture("FIXTURE_JAR"))) }.exceptionOrNull()
            assertTrue("$name with a classpath: $classpathFailure", classpathFailure is RuntimeDexCompilationUnavailableException)
        }
    }

    @Test
    fun withoutD8AarsLoadOnlyWhenTheirJarsAreDex() {
        val dexJar = File(root, "classes-dex.jar")
        ClassFileDexer.convertWithLegacyDx(fixture("FIXTURE_JAR"), dexJar)
        val dexAar = aar("dex.aar", dexJar.readBytes())
        val classAar = aar("class.aar", fixture("FIXTURE_JAR").readBytes())
        ClassFileDexer.d8AvailabilityOverride = false
        val loader = newLoader()

        val type = loader.loadAar(dexAar).loadClass(JAR_CLASS)
        assertEquals("[hello aar]", type.getMethod("describe").invoke(type.getConstructor(String::class.java).newInstance("aar")))

        val failure = runCatching { loader.loadAar(classAar) }.exceptionOrNull()
        assertTrue(failure.toString(), failure is RuntimeDexCompilationUnavailableException)
        assertEquals(hint(classAar), failure!!.message)
    }

    @Test
    fun withoutD8GeneratedClassesStillConvert() {
        ClassFileDexer.d8AvailabilityOverride = false
        val output = File(root, "generated.jar")
        ClassFileDexer.convertGeneratedToDexJar(fixture("FIXTURE_JAR"), output, root)
        assertTrue("classes.dex" in entries(output))
        val failure = runCatching {
            ClassFileDexer.convertGeneratedToDexJar(fixture("FIXTURE_JAR_JAVA8"), File(root, "generated-java8.jar"), root)
        }.exceptionOrNull()
        assertTrue(failure.toString(), failure is java.io.IOException && failure.message.orEmpty().startsWith("Legacy dx failed"))
    }

    private fun assumeD8() = assumeTrue("no D8 in this app (inrt without R8)", ClassFileDexer.isD8Available)

    private fun newLoader() = AndroidClassLoader(instrumentation.targetContext.classLoader, File(root, "loader-${System.nanoTime()}"))

    private fun hint(file: File) = instrumentation.targetContext.getString(R.string.error_runtime_dex_compilation_unavailable, file.path)

    /** An AAR whose classes.jar has [classesJar]; the rest of an AAR (manifest, resources) is not read by loadAar. */
    private fun aar(name: String, classesJar: ByteArray): File = File(root, name).apply {
        ZipOutputStream(outputStream()).use { out ->
            out.putNextEntry(ZipEntry("AndroidManifest.xml"))
            out.write("<manifest package=\"org.autojs.rhino.fixture\"/>".toByteArray())
            out.closeEntry()
            out.putNextEntry(ZipEntry("classes.jar"))
            out.write(classesJar)
            out.closeEntry()
        }
    }

    private fun fixture(name: String): File {
        val cases = instrumentation.context.assets.open(CASES).bufferedReader().use { it.readText() }
        val base64 = checkNotNull(Regex("var $name = '([^']+)'").find(cases)) { "no $name in $CASES" }.groupValues[1]
        return File(root, "$name-${System.nanoTime()}.jar").apply { writeBytes(Base64.decode(base64, Base64.DEFAULT)) }
    }

    private fun entries(jar: File): Map<String, ByteArray> = buildMap {
        ZipInputStream(ByteArrayInputStream(jar.readBytes())).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entry -> put(entry.name, zip.readBytes()) }
        }
    }

    /** D8 leaves its marker (`~~D8{...}`) in the string pool; dx does not. zh-CN: D8 在字符串池里留下标记, dx 不会. */
    private fun isD8Output(dex: ByteArray) = String(dex, Charsets.ISO_8859_1).contains("~~D8{")

    private companion object {
        const val CASES = "rhino/class-syntax-cases.js"
        const val JAR_CLASS = "org.autojs.rhino.fixture.RhinoClassJarFixture"
        const val JAVA8_CLASS = "org.autojs.rhino.fixture.RhinoClassJava8Fixture"
        const val NAMED_INTERFACE = "org.autojs.rhino.fixture.RhinoClassJava8FixtureNamed"
    }
}
