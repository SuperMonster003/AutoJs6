package org.autojs.autojs.core.plugin.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/**
 * The run request of 3-Macaw Speech's resident wake words (its roadmap P11.3.2, D220): the checks before a script starts,
 * the execution arguments, and the manifest entry behind the plugin permission.
 * zh-CN: 3-Macaw Speech 常驻唤醒词的运行请求 (其路线图 P11.3.2, D220): 脚本启动前的检查, 执行参数, 以及受插件权限保护的清单项.
 */
class SpeechResidentRunTest {

    private fun request(
        version: Int = SpeechResidentRun.VERSION,
        path: String? = "/storage/emulated/0/Scripts/run.js",
        keyword: String? = "Run it",
        matchedText: String? = "Run it",
        arguments: String? = "--quick",
    ) = SpeechResidentRun.request(version, path, keyword, matchedText, arguments, 1_700_000_000_000L)

    @Test
    fun `a valid request passes and carries its execution arguments`() {
        val request = request()
        assertNull(request.skipped)
        assertEquals(
            mapOf("keyword" to "Run it", "matchedText" to "Run it", "arguments" to "--quick", "timeMillis" to 1.7e12, "source" to "resident-wake"),
            request.arguments(),
        )
        assertEquals(mapOf("keyword" to "a", "timeMillis" to 1.7e12, "source" to "resident-wake"), request(keyword = "a", matchedText = null, arguments = null).arguments())
    }

    @Test
    fun `other versions and malformed extras are refused before any file is looked at`() {
        assertEquals(SpeechResidentRun.SKIPPED_VERSION, request(version = 0).skipped)
        assertEquals(SpeechResidentRun.SKIPPED_VERSION, request(version = 2).skipped)
        assertEquals(SpeechResidentRun.SKIPPED_INVALID, request(path = null).skipped)
        assertEquals(SpeechResidentRun.SKIPPED_INVALID, request(path = "Scripts/run.js").skipped)
        assertEquals(SpeechResidentRun.SKIPPED_INVALID, request(path = "/a.js" + Char(10) + "/b.js").skipped)
        assertEquals(SpeechResidentRun.SKIPPED_INVALID, request(path = "/" + "a".repeat(1024)).skipped)
        assertEquals(SpeechResidentRun.SKIPPED_INVALID, request(keyword = " ").skipped)
        assertEquals(SpeechResidentRun.SKIPPED_INVALID, request(keyword = null).skipped)
        assertEquals(SpeechResidentRun.SKIPPED_INVALID, request(arguments = "a".repeat(1025)).skipped)
        assertNull(request(arguments = "a".repeat(1024)).skipped)
    }

    @Test
    fun `the receiver is exported behind the plugin permission for its action only`() {
        // Declared in the app flavor manifest: packaged apps have no caller for it (docs/inrt-slim/ROADMAP.md P1.3, P1.4).
        // zh-CN: 声明在 app 风味清单中: 打包应用中没有它的调用方 (docs/inrt-slim/ROADMAP.md P1.3, P1.4).
        val manifest = listOf(File("src/app/AndroidManifest.xml"), File("app/src/app/AndroidManifest.xml")).first { it.isFile }.readText()
        val entry = Regex("""<receiver\s+android:name="org\.autojs\.autojs\.core\.plugin\.speech\.SpeechResidentRunReceiver"(.*?)</receiver>""", RegexOption.DOT_MATCHES_ALL)
            .find(manifest)?.groupValues?.get(1) ?: error("SpeechResidentRunReceiver is not in the manifest")
        assertEquals(true, entry.contains("""android:exported="true""""))
        assertEquals(true, entry.contains("""android:permission="org.autojs.permission.PLUGIN""""))
        assertEquals(listOf(SpeechResidentRun.ACTION), Regex("""<action android:name="([^"]+)"""").findAll(entry).map { it.groupValues[1] }.toList())
    }
}
