package org.autojs.autojs.network.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Red line 13 (plugin-center P11.6): the update source override is a debug-only entry. Its file name and the code that reads
 * it exist only in `src/appDebug` (`src/debug` before inrt-slim P6.16); the release source set has an override without any
 * file access, and no other source set names the file. `AppUpdateSourceOverrideReleaseTest` (testAppRelease) runs the
 * release override itself.
 *
 * zh-CN: 红线 13 (plugin-center P11.6): 更新源覆盖入口只在 debug 构建中. 其文件名与读取代码只出现在 `src/appDebug` (inrt-slim P6.16 之前为
 * `src/debug`); release 源码集中的覆盖入口不访问任何文件, 其他源码集中都没有该文件名. `AppUpdateSourceOverrideReleaseTest` (testAppRelease)
 * 直接运行 release 的覆盖入口.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
class AppUpdateSourceOverrideSourceTest {

    private val src = sequenceOf(File("src"), File("app/src")).first { File(it, "main/java").isDirectory }

    private fun sources(set: String) = File(src, set).walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java", "xml") }.toList()

    @Test
    fun theOverrideFileIsNamedOnlyInTheDebugSourceSet() {
        val name = "app_update_source_override.json"
        val debug = File(src, "appDebug/java/org/autojs/autojs/network/update/AppUpdateSourceOverride.kt")
        assertTrue(debug.readText().contains("const val FILE_NAME = \"$name\""))
        for (set in listOf("main", "debug", "release", "app", "appRelease", "inrt")) {
            val hits = sources(set).filter { it.readText().contains(name) }
            assertEquals("$set must not name $name", emptyList<File>(), hits)
        }
    }

    @Test
    fun theReleaseOverrideReadsNothing() {
        val release = File(src, "appRelease/java/org/autojs/autojs/network/update/AppUpdateSourceOverride.kt").readText()
        assertTrue(release.contains("fun read(filesDir: File): AppUpdateSource? = null"))
        for (word in listOf("readText", "JSONObject", "isFile", "exists(", "File(", "FileInputStream", "Log.")) {
            assertFalse("the release override must not contain $word", release.contains(word))
        }
    }
}
