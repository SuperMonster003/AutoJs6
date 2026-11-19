package org.autojs.autojs.project

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/inrt-slim/ROADMAP.md P1.5 / P3.3 (contract `build-options-contract.md` in the board notes): the service
 * declarations and `locales` of project.json. The defaults write no field, so an old project file stays as it is.
 * An instrumented test: `LaunchConfig` reads application resources when it is created. Parsed with the actual Gson of
 * `ProjectConfig`, without the validity check of `ProjectConfig.fromJson`.
 *
 * zh-CN: project.json 的服务声明与 `locales`. 保持默认值时不写字段, 旧项目文件因而不变. 这是设备测试: `LaunchConfig`
 * 创建时读取应用资源. 用 `ProjectConfig` 实际使用的 Gson 解析, 不做 `ProjectConfig.fromJson` 的有效性检查.
 */
class ProjectConfigApkContentsTest {

    private val gson = ProjectConfig::class.java.getDeclaredField("sGson").apply { isAccessible = true }.get(null) as Gson

    private fun parse(json: String): ProjectConfig = gson.fromJson(json, ProjectConfig::class.java)

    private fun written(config: ProjectConfig) = JsonParser.parseString(config.toJson(false)).asJsonObject

    private val oldProject = """{"name": "demo", "packageName": "org.example.demo", "versionName": "1.0", "versionCode": 1}"""

    @Test
    fun oldProjectDeclaresBothServicesAndKeepsEveryLanguage() {
        val config = parse(oldProject)
        assertTrue(config.isAccessibilityServiceDeclared)
        assertTrue(config.isNotificationListenerServiceDeclared)
        assertEquals(emptyList<String>(), config.locales)
        val json = written(config)
        assertFalse(json.has("accessibilityService"))
        assertFalse(json.has("notificationListenerService"))
        assertFalse(json.has("locales"))
    }

    @Test
    fun keepingTheDefaultsOnTheBuildPageWritesNoField() {
        val config = parse(oldProject)
            .setAccessibilityServiceDeclared(true)
            .setNotificationListenerServiceDeclared(true)
            .setLocales(emptyList())
        val json = written(config)
        assertFalse(json.has("accessibilityService"))
        assertFalse(json.has("notificationListenerService"))
        assertFalse(json.has("locales"))
    }

    @Test
    fun uncheckedServicesAndRetainedLanguagesRoundTrip() {
        val config = parse(oldProject)
            .setAccessibilityServiceDeclared(false)
            .setNotificationListenerServiceDeclared(false)
            .setLocales(listOf("zh-Hans", "en"))
        val json = written(config)
        assertEquals(false, json.get("accessibilityService").asBoolean)
        assertEquals(false, json.get("notificationListenerService").asBoolean)
        assertEquals(listOf("zh-Hans", "en"), json.getAsJsonArray("locales").map { it.asString })

        val reread = parse(json.toString())
        assertFalse(reread.isAccessibilityServiceDeclared)
        assertFalse(reread.isNotificationListenerServiceDeclared)
        assertEquals(listOf("zh-Hans", "en"), reread.locales)

        // Checking a service again removes its field. zh-CN: 重新勾选服务即去掉其字段.
        val json2 = written(reread.setAccessibilityServiceDeclared(true).setLocales(null))
        assertFalse(json2.has("accessibilityService"))
        assertEquals(false, json2.get("notificationListenerService").asBoolean)
        assertFalse(json2.has("locales"))
    }

    @Test
    fun handWrittenValuesAreRead() {
        val config = parse("""{"name": "demo", "accessibilityService": true, "notificationListenerService": false, "locales": ["ja"]}""")
        assertTrue(config.isAccessibilityServiceDeclared)
        assertFalse(config.isNotificationListenerServiceDeclared)
        assertEquals(listOf("ja"), config.locales)
        val nulls = parse("""{"name": "demo", "accessibilityService": null, "locales": null}""")
        assertTrue(nulls.isAccessibilityServiceDeclared)
        assertEquals(emptyList<String>(), nulls.locales)
    }
}
