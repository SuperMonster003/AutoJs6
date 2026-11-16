package org.autojs.autojs.network.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * The debug update source override (plugin-center P11.6) reads the file the device tool writes; nothing or a malformed file
 * leaves GitHub in place.
 * zh-CN: debug 的更新源覆盖 (plugin-center P11.6) 读取设备工具写入的文件; 没有文件或格式不对时仍使用 GitHub.
 */
class AppUpdateSourceOverrideDebugTest {

    @Test
    fun debugReadsTheOverrideFileAndIgnoresAMalformedOne() {
        val dir = Files.createTempDirectory("files").toFile()
        try {
            assertNull(AppUpdateSourceOverride.read(dir))
            val file = File(dir, AppUpdateSourceOverride.FILE_NAME)
            file.writeText("""{"versionPropertiesUrl": "http://127.0.0.1:8767/version.properties", "apiBaseUrl": "http://127.0.0.1:8767", "owner": "o", "repo": "r"}""")
            assertEquals(AppUpdateSource("http://127.0.0.1:8767/version.properties", "http://127.0.0.1:8767", "o", "r"), AppUpdateSourceOverride.read(dir))
            file.writeText("""{"apiBaseUrl": "http://127.0.0.1:8767"}""")
            assertNull(AppUpdateSourceOverride.read(dir))
            file.writeText("not json")
            assertNull(AppUpdateSourceOverride.read(dir))
        } finally {
            dir.deleteRecursively()
        }
    }
}
