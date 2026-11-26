package org.autojs.autojs.network.update

import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Red line 13 (plugin-center P11.6): the release build ignores an update source override even when the file the debug build
 * reads is present and valid.
 * zh-CN: 红线 13 (plugin-center P11.6): 即使 debug 构建读取的文件存在且有效, release 构建也不采用更新源覆盖.
 */
class AppUpdateSourceOverrideReleaseTest {

    @Test
    fun releaseIgnoresAValidOverrideFile() {
        val dir = Files.createTempDirectory("files").toFile()
        try {
            File(dir, "app_update_source_override.json").writeText(
                """{"versionPropertiesUrl": "http://127.0.0.1:8767/version.properties", "apiBaseUrl": "http://127.0.0.1:8767", "owner": "o", "repo": "r"}""",
            )
            assertNull(AppUpdateSourceOverride.read(dir))
        } finally {
            dir.deleteRecursively()
        }
    }
}
