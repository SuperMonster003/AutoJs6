package org.autojs.autojs.project

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Covers docs/feedback-680/ROADMAP.md P2.1 (F5): projects sent by the VS Code extension may omit packaging metadata.
 * zh-CN: 覆盖 docs/feedback-680/ROADMAP.md P2.1 (F5): VS Code 扩展发来的项目可以不写打包字段.
 */
class ProjectLauncherInstrumentationTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun projectWithoutPackageNameResolvesLeadingSlashMainScript() {
        val root = project(
            """{"name":"Remote","main":"/src/main.js","useFeatures":["continuation"]}""",
            "src/main.js",
            "src/core/Core.js",
        )

        assertNull(ProjectConfig.fromProjectDir(root.path))

        val launcher = ProjectLauncher(root.path)

        assertEquals(File(root, "src/main.js").canonicalFile, launcher.mainScriptFile.canonicalFile)
        assertEquals(listOf("continuation"), requireNotNull(launcher.projectConfig).features)
    }

    @Test
    fun completeProjectKeepsStrictConfig() {
        val root = project(
            """{"name":"Complete","packageName":"org.autojs.complete","versionName":"1.0.0","versionCode":1,"main":"src/main.js"}""",
            "src/main.js",
        )

        val launcher = ProjectLauncher(root.path)

        assertEquals(File(root, "src/main.js").canonicalFile, launcher.mainScriptFile.canonicalFile)
        assertEquals("org.autojs.complete", requireNotNull(launcher.projectConfig).packageName)
    }

    @Test
    fun malformedProjectJsonStillUsesStrictRepair() {
        val root = project(
            """{"name":"Repaired","packageName":"org.autojs.repaired","versionName":"1.0.0","versionCode":1,"main":"src/main.js",}""",
            "src/main.js",
        )

        val launcher = ProjectLauncher(root.path)

        assertNotNull(launcher.projectConfig)
        assertEquals(File(root, "src/main.js").canonicalFile, launcher.mainScriptFile.canonicalFile)
    }

    @Test
    fun projectWithoutDescriptorFallsBackToRootMainScript() {
        val root = temporaryFolder.newFolder()
        File(root, "main.js").writeText("// entry")

        val launcher = ProjectLauncher(root.path)

        assertNull(launcher.projectConfig)
        assertEquals(File(root, "main.js").canonicalFile, launcher.mainScriptFile.canonicalFile)
    }

    private fun project(config: String, vararg files: String): File {
        val root = temporaryFolder.newFolder()
        File(root, "project.json").writeText(config)
        files.forEach { path ->
            File(root, path).apply {
                parentFile?.mkdirs()
                writeText("// $path")
            }
        }
        return root
    }
}
