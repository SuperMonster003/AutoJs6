package org.autojs.autojs.engine

import org.autojs.autojs.runtime.exception.PackagedAppFeature
import org.autojs.autojs.runtime.exception.PackagedAppUnavailable
import org.autojs.autojs.runtime.exception.PackagedAppUnavailableException
import org.autojs.autojs.script.JavaScriptSource
import org.autojs.autojs.script.LuaScriptSource
import org.autojs.autojs.script.PythonScriptSource
import org.autojs.autojs.script.ScriptLaunchSourceFactory
import org.autojs.autojs.script.ScriptSource
import org.autojs.autojs.script.StringScriptSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * The script engines only AutoJs6 has, in the packaged app template (the inrt flavor; docs/inrt-slim/ROADMAP.md D40, D53,
 * P6.10, P6.12, P6.23): none is registered ([HostEngines.PACKAGED_APP]), and a `.lua` file, a script with the `"quickjs"`
 * directive and a `.py` file each end with the "only available in AutoJs6" error of their feature instead of "engine not
 * found" or the Python launch boundary.
 *
 * zh-CN: 打包应用模板 (inrt 风味; docs/inrt-slim/ROADMAP.md D40, D53, P6.10, P6.12, P6.23) 中只有 AutoJs6 才有的脚本引擎: 一个也没有登记
 * ([HostEngines.PACKAGED_APP]), `.lua` 文件, 带 `"quickjs"` 指令的脚本与 `.py` 文件都以其功能的 "只在 AutoJs6 中可用" 错误结束,
 * 而不是 "找不到引擎" 或 Python 启动边界.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
class PackagedAppEnginesTest {

    private lateinit var directory: File

    @Before
    fun createDirectory() {
        directory = Files.createTempDirectory("packaged-app-engines").toFile()
    }

    @After
    fun deleteDirectory() {
        directory.deleteRecursively()
    }

    @Test
    fun noEngineOnlyAutoJs6HasIsRegistered() {
        assertSame(HostEngines.PACKAGED_APP, HostEngines.delegate)
    }

    @Test
    fun aLuaFileGivesTheOnlyInAutoJs6Error() {
        val source = fileSource("main.lua", "print('hello')\n")
        assertEquals(LuaScriptSource.ENGINE, source.engineName)
        assertUnavailable(PackagedAppFeature.LUA) { ScriptEngineManager(null).createEngineOfSourceOrThrow(source) }
    }

    @Test
    fun theQuickJsDirectiveGivesTheOnlyInAutoJs6Error() {
        val file = fileSource("main.js", "\"quickjs\";\nconsole.log('hello');\n")
        val string = StringScriptSource("main", "\"quickjs\";\nconsole.log('hello');\n")
        listOf(file, string).forEach { source ->
            assertEquals(JavaScriptSource.ENGINE_QUICKJS, source.engineName)
            assertUnavailable(PackagedAppFeature.QUICKJS) { ScriptEngineManager(null).createEngineOfSourceOrThrow(source) }
        }
    }

    @Test
    fun aPythonFileGivesTheOnlyInAutoJs6Error() {
        assertUnavailable(PackagedAppFeature.PYTHON) { fileSource("main.py", "print('hello')\n") }
        assertUnavailable(PackagedAppFeature.PYTHON) { PackagedAppUnavailable.checkEngine(PythonScriptSource.ENGINE) }
    }

    /** The other engines keep "engine not found". zh-CN: 其他引擎仍是 "找不到引擎". */
    @Test
    fun otherEnginesAreNotNamed() {
        PackagedAppUnavailable.checkEngine(JavaScriptSource.ENGINE)
        PackagedAppUnavailable.checkEngine("future")
        PackagedAppUnavailable.checkEngine(null)
    }

    private fun fileSource(name: String, text: String): ScriptSource {
        val file = File(directory, name).apply { writeText(text) }
        return ScriptLaunchSourceFactory.createFileLaunchForPythonPreview(
            file = file,
            defaultWorkingDirectory = directory.path,
            pythonPreviewEnabled = false,
        ).source
    }

    private fun assertUnavailable(feature: PackagedAppFeature, block: () -> Unit) {
        val error = assertThrows(PackagedAppUnavailableException::class.java) { block() }
        assertEquals(feature, error.feature)
        assertEquals(PackagedAppUnavailable.message(feature), error.details())
        assertTrue(error.details(), error.details().contains(PackagedAppUnavailable.text(feature.title)))
    }

}
