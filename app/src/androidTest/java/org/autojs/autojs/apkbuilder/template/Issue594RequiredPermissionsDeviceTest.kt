package org.autojs.autojs.apkbuilder.template

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.project.ProjectConfig
import org.autojs.autojs.project.RuntimeRequiredPermissions
import org.autojs.autojs.ui.project.BuildActivity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Packaged apps always keep the 2 foreground service permissions (issue #594, docs/issues/ROADMAP.md P2.2 / P2.3):
 * the remote build request adds them to a custom `permissions` list without rewriting `project.json`,
 * leaves the default list as it is, and the build screen keeps their checkboxes checked and locked.
 *
 * zh-CN:
 *
 * 打包应用始终保留 2 项前台服务权限 (issue #594, docs/issues/ROADMAP.md P2.2 / P2.3): 远程打包请求把它们并入自定义的
 * `permissions` 清单, 不改写 `project.json`, 默认清单保持原样; 打包页让这 2 个复选框恒为选中且锁定.
 */
@RunWith(AndroidJUnit4::class)
class Issue594RequiredPermissionsDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun remoteRequestKeepsForegroundServicePermissions() {
        val root = File(context.cacheDir, "issue594-required-permissions").apply { deleteRecursively(); check(mkdirs()) }
        try {
            val custom = config(File(root, "custom"), "custom").setPermissions(CUSTOM_PERMISSIONS)
            assertEquals(CUSTOM_PERMISSIONS + RuntimeRequiredPermissions.PERMISSIONS, requestPermissions(custom))

            // The default list (no permissions in project.json) already has both and stays the same.
            // zh-CN: 默认清单 (project.json 未写 permissions) 已含这 2 项, 保持不变.
            val default = config(File(root, "default"), "default")
            assertEquals(ProjectConfig.DEFAULT_PERMISSIONS, requestPermissions(default))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun buildScreenLocksForegroundServicePermissions() {
        val root = File(context.cacheDir, "issue594-build-screen").apply { deleteRecursively(); check(mkdirs()) }
        try {
            // config() writes project.json before setPermissions(), so write it again with the 4 permissions.
            // zh-CN: config() 在 setPermissions() 之前写入 project.json, 因此带上 4 项权限重新写入.
            config(root, "screen").setPermissions(CUSTOM_PERMISSIONS).let { config ->
                File(root, ProjectConfig.CONFIG_FILE_NAME).writeText(config.toJson(false), Charsets.UTF_8)
            }
            val intent = Intent(context, BuildActivity::class.java)
                .putExtra(BuildActivity.EXTRA_SOURCE, root.path)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ActivityScenario.launch<BuildActivity>(intent).use { scenario ->
                scenario.onActivity { activity ->
                    val boxes = permissionCheckBoxes(activity.window.decorView)
                    RuntimeRequiredPermissions.PERMISSIONS.forEach { permission ->
                        val box = requireNotNull(boxes[permission]) { "No checkbox for $permission in ${boxes.keys}" }
                        assertTrue("$permission must be checked after loading a project.json without it", box.isChecked)
                        assertFalse("$permission must not be enabled", box.isEnabled)
                        box.isChecked = false
                        box.performClick()
                        box.toggle()
                        assertTrue("$permission must stay checked", box.isChecked)
                    }
                    val internet = requireNotNull(boxes["android.permission.INTERNET"])
                    assertFalse("Other permissions follow project.json", internet.isChecked)
                    assertTrue("Other permissions stay enabled", internet.isEnabled)

                    // What the build screen saves: the state of the controls turned into a project config.
                    // zh-CN: 打包页保存的内容: 控件状态转换成的项目配置.
                    val saved = BuildActivity::class.java.getDeclaredMethod("determineProjectConfig")
                        .apply { isAccessible = true }.invoke(activity) as ProjectConfig
                    val permissions = JSONObject(saved.toJson(true)).getJSONArray("permissions").let { a -> List(a.length()) { a.getString(it) } }
                    assertTrue("Saved permissions $permissions", permissions.containsAll(CUSTOM_PERMISSIONS + RuntimeRequiredPermissions.PERMISSIONS))
                }
            }
        } finally {
            root.deleteRecursively()
        }
    }

    private fun config(source: File, name: String): ProjectConfig {
        source.mkdirs()
        File(source, "main.js").writeText("console.log('issue594');\n", Charsets.UTF_8)
        return ProjectConfig()
            .setName("Issue594 $name")
            .setPackageName("org.autojs.autojs6.issue594$name")
            .setVersionName("1.0.0")
            .setVersionCode(1)
            .setMainScriptFileName("main.js")
            .setProjectType("rhino")
            .setSourcePath(source.absolutePath)
            .also { config -> source.resolve(ProjectConfig.CONFIG_FILE_NAME).writeText(config.toJson(false), Charsets.UTF_8) }
    }

    private fun requestPermissions(config: ProjectConfig): List<String> {
        // Rewrite project.json after the last setter, then check that preparing the request leaves it and the config alone.
        // zh-CN: 在最后一次设置后重写 project.json, 再确认准备请求不改动它和配置对象.
        val projectFile = File(config.sourcePath, ProjectConfig.CONFIG_FILE_NAME).apply { writeText(config.toJson(false), Charsets.UTF_8) }
        val before = projectFile.readBytes()
        val permissionsBefore = config.permissions.toList()
        val prepared = RemoteApkBuildRequestPreparer.prepare(context, config, "issue594.apk")
        try {
            val array = JSONObject(prepared.request.projectConfigJson).getJSONArray("permissions")
            assertTrue("project.json must not be rewritten", before.contentEquals(projectFile.readBytes()))
            assertEquals("The project config must not change", permissionsBefore, config.permissions)
            return List(array.length()) { array.getString(it) }
        } finally {
            prepared.cleanup()
        }
    }

    private fun permissionCheckBoxes(view: View, out: MutableMap<String, CheckBox> = linkedMapOf()): Map<String, CheckBox> {
        if (view is CheckBox) {
            view.text?.toString()?.substringBefore('\n')?.trim()?.takeIf { it.startsWith("android.permission.") }?.let { out[it] = view }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) permissionCheckBoxes(view.getChildAt(i), out)
        }
        return out
    }

    private companion object {

        // The 4 permissions of the report. zh-CN: 报告里的 4 项权限.
        val CUSTOM_PERMISSIONS = listOf(
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.WRITE_EXTERNAL_STORAGE",
            "android.permission.MANAGE_EXTERNAL_STORAGE",
            "android.permission.SYSTEM_ALERT_WINDOW",
        )

    }

}
