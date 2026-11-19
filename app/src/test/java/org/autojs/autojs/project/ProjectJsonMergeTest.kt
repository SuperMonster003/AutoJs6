package org.autojs.autojs.project

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * Saving the project edit page or the build page keeps what ProjectConfig does not model (maintainer, 2026-11-19).
 * The written texts stand for what ProjectConfig.toJson produces; ProjectConfig itself needs an Android context.
 *
 * zh-CN: 项目编辑页与打包页保存时保留 ProjectConfig 不认识的内容 (维护者, 2026-11-19). written 文本代表 ProjectConfig.toJson
 * 的输出; ProjectConfig 本身需要 Android 上下文.
 */
class ProjectJsonMergeTest {

    @Test
    fun unknownKeysStayWhereTheyWere() {
        val original = """{"name": "a", "entryMode": "module", "type": "python", "main": "app.py", "scripts": {"x": 1}}"""
        val written = """{"name": "b", "main": "app.py", "type": "python", "launchConfig": {"logsVisible": true}}"""

        val merged = merge(original, written)

        assertEquals(listOf("name", "entryMode", "type", "main", "scripts", "launchConfig"), merged.keySet().toList())
        assertEquals("b", merged["name"].asString)
        assertEquals("module", merged["entryMode"].asString)
        assertEquals(1, merged["scripts"].asJsonObject["x"].asInt)
    }

    @Test
    fun modelledKeysTheSaveNoLongerWritesAreRemoved() {
        // "locales" cleared to "every language", and "Version" a second spelling of versionName (an alias, any case).
        // zh-CN: "locales" 被清空为 "保留全部语言", "Version" 是 versionName 的另一种写法 (别名, 不区分大小写).
        val original = """{"name": "a", "locales": ["en"], "Version": "1.0", "versionName": "2.0", "ignoredDirs": ["build"]}"""
        val written = """{"name": "a", "versionName": "2.0", "ignoredDirs": ["build", "test"]}"""

        val merged = merge(original, written)

        assertEquals(listOf("name", "versionName", "ignoredDirs"), merged.keySet().toList())
        assertEquals(2, merged["ignoredDirs"].asJsonArray.size())
    }

    @Test
    fun nestedObjectsKeepTheirUnknownKeysAndDropStaleSpellings() {
        val original = """
            {
              "launchConfig": {"showLogs": false, "theme": "dark", "hideLogs": true},
              "node": {"backend": "auto", "note": "keep"},
              "agent": {"id": "tool", "vendorField": 1}
            }
        """.trimIndent()
        val written = """
            {
              "launchConfig": {"hideLogs": true, "splashVisible": true},
              "node": {"backend": "auto"},
              "agent": {"id": "tool"}
            }
        """.trimIndent()

        val merged = merge(original, written)

        val launchConfig = merged["launchConfig"].asJsonObject
        assertEquals(listOf("theme", "hideLogs", "splashVisible"), launchConfig.keySet().toList())
        assertFalse(launchConfig.has("showLogs"))
        assertEquals("keep", merged["node"].asJsonObject["note"].asString)
        assertEquals(1, merged["agent"].asJsonObject["vendorField"].asInt)
    }

    @Test
    fun aKeyWrittenWithItsCanonicalSpellingKeepsItsPlace() {
        // "Use canonical keys": package -> packageName, launch -> launchConfig, hideLogs -> logsVisible.
        // zh-CN: "改用规范键名": package -> packageName, launch -> launchConfig, hideLogs -> logsVisible.
        val original = """{"name": "a", "package": "x.y", "launch": {"hideLogs": true, "theme": "dark"}, "custom": 1}"""
        val written = """{"name": "a", "packageName": "x.y", "launchConfig": {"logsVisible": false}}"""

        val merged = merge(original, written)

        assertEquals(listOf("name", "packageName", "launchConfig", "custom"), merged.keySet().toList())
        assertEquals(listOf("logsVisible", "theme"), merged["launchConfig"].asJsonObject.keySet().toList())
        assertFalse(merged["launchConfig"].asJsonObject["logsVisible"].asBoolean)
    }

    @Test
    fun withoutAnOriginalObjectTheWrittenTextIsKept() {
        val written = """{"name": "a"}"""
        assertEquals(written, ProjectJsonMerge.merge(null, written))
        assertEquals(written, ProjectJsonMerge.merge("[1, 2]", written))
        assertEquals(written, ProjectJsonMerge.merge("", written))
    }

    private fun merge(original: String, written: String): JsonObject =
        JsonParser.parseString(ProjectJsonMerge.merge(original, written)).asJsonObject

}
