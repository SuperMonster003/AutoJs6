package org.autojs.autojs.apkbuilder.template

import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.project.LaunchConfig
import org.autojs.autojs.project.ProjectConfig
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * The project config cloned for a remote build request keeps the visibility of reversed aliases
 * (issue #596, docs/issues/ROADMAP.md P1.3). The clone goes through `toJson(false)` and `fromJson`,
 * so it decides whether the first packaging of a project with reversed aliases is already affected.
 *
 * zh-CN:
 *
 * 为远程打包请求克隆的项目配置保留反向别名的可见性 (issue #596, docs/issues/ROADMAP.md P1.3).
 * 克隆经过 `toJson(false)` 与 `fromJson`, 因此它决定含反向别名的项目在首次打包时是否已受影响.
 */
class RemoteProjectConfigCloneReversedAliasTest {

    @Test
    fun cloneForRemoteRequestKeepsReversedAliasVisibility() {
        // Ensure the target Application (and GlobalAppContext used by LaunchConfig) is ready.
        // zh-CN: 确保目标 Application (以及 LaunchConfig 使用的 GlobalAppContext) 已就绪.
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext

        val input = """
            {
              "name": "Issue 596",
              "packageName": "org.autojs.test.issue596",
              "versionName": "1.0.0",
              "versionCode": 1,
              "main": "main.js",
              "launchConfig": {
                "hideLogs": true,
                "hideSplash": false,
                "hideLauncher": true,
                "hideLogShortcut": false,
                "hideSettingsShortcut": true
              }
            }
        """.trimIndent()
        val original = ProjectConfig.fromJson(input)
        assertNotNull(original)
        original!!

        val method = RemoteApkBuildRequestPreparer::class.java.getDeclaredMethod("cloneForRemoteRequest", ProjectConfig::class.java)
        method.isAccessible = true
        val clone = method.invoke(RemoteApkBuildRequestPreparer, original) as ProjectConfig

        val remoteLaunch = JSONObject(RemoteApkBuildRequestPreparer.serializeProjectConfigForRemoteRequest(clone))
            .getJSONObject("launchConfig")

        val mismatches = VISIBILITY.mapNotNull { (canonicalKey, getter) ->
            val expected = getter(original.launchConfig)
            val cloned = getter(clone.launchConfig)
            val remote = remoteLaunch.getBoolean(canonicalKey)
            "$canonicalKey: original=$expected, clone=$cloned, remote=$remote".takeIf { cloned != expected || remote != expected }
        }
        assertEquals("fields changed by cloneForRemoteRequest: $mismatches", emptyList<String>(), mismatches)
    }

    companion object {

        private val VISIBILITY: Map<String, (LaunchConfig) -> Boolean> = linkedMapOf(
            "logsVisible" to { it.isLogsVisible },
            "splashVisible" to { it.isSplashVisible },
            "launcherVisible" to { it.isLauncherVisible },
            "logShortcutVisible" to { it.isLogShortcutVisible },
            "settingsShortcutVisible" to { it.isSettingsShortcutVisible },
        )

    }

}
