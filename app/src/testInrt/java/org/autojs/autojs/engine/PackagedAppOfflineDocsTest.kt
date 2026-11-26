package org.autojs.autojs.engine

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Node bridge of the packaged app template without the Offline Documentation plugin host (docs/inrt-slim/ROADMAP.md
 * P6.22, D52): [NodeBridgeOfflineDocs] keeps [NodeBridgeOfflineDocs.PACKAGED_APP], so `app.listDocs()` reports the plugin as
 * not installed with no entries and `app.readDoc()` fails as "not available", as a packaged application answered before the
 * move once the monitor settled; `app.listSamples()` still reports no samples (the template ships none).
 *
 * zh-CN: 不含离线文档插件宿主的打包应用模板中的 Node 桥 (docs/inrt-slim/ROADMAP.md P6.22, D52): [NodeBridgeOfflineDocs] 保持
 * [NodeBridgeOfflineDocs.PACKAGED_APP], 所以 `app.listDocs()` 报告插件未安装且没有条目, `app.readDoc()` 以 "不可用" 失败, 与搬迁前
 * 打包应用在监视器稳定后的回答相同; `app.listSamples()` 照旧报告没有示例 (模板不含示例).
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
class PackagedAppOfflineDocsTest {

    private val context: Context = object : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this
        override fun getAssets(): AssetManager? = null
    }

    @Test
    fun packagedAppHasNoDocumentationPlugin() {
        val docs = NodeBridgeOfflineDocs.delegate
        assertSame(NodeBridgeOfflineDocs.PACKAGED_APP, docs)
        val state = docs.state(context)
        assertEquals(NodeBridgeOfflineDocs.Status.NOT_INSTALLED, state.status)
        assertNull(state.errorCode)
        assertFalse(docs.isAvailable(context))
        assertNull(docs.source(context))
    }

    @Test
    fun listDocsReportsTheDocumentationPluginAsNotInstalled() {
        val response = NodeBridgeSamplesBridge(context).dispatch(request("listDocs"))
        assertTrue(response.ok)
        val result = JSONObject(response.resultJson!!)
        assertFalse(result.getBoolean("available"))
        assertEquals("not_installed", result.getString("status"))
        assertFalse(result.has("errorCode"))
        assertFalse(result.has("packageName"))
        assertEquals(0, result.getInt("count"))
    }

    @Test
    fun readDocFailsAsNotAvailable() {
        val response = NodeBridgeSamplesBridge(context).dispatch(request("readDoc", "[\"index.html\"]"))
        assertFalse(response.ok)
        assertTrue(response.error!!.message, response.error!!.message.contains("offline documentation is not available"))
    }

    @Test
    fun listSamplesReportsNoSamples() {
        val response = NodeBridgeSamplesBridge(context).dispatch(request("listSamples"))
        assertTrue(response.ok)
        val result = JSONObject(response.resultJson!!)
        assertFalse(result.getBoolean("available"))
        assertEquals(0, result.getInt("count"))
    }

    private fun request(method: String, argsJson: String = "[]") = NodeBridgeRequest("1", "app", method, argsJson, 1_000L)

}
