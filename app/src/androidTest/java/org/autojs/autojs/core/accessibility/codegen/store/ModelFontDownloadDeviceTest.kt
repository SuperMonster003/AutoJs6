package org.autojs.autojs.core.accessibility.codegen.store

import android.util.Base64
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.core.accessibility.codegen.model.ModelPackageReader
import org.autojs.autojs.ui.edit.editor.ace.font.FontArtifact
import org.autojs.autojs.ui.edit.editor.ace.font.FontCatalogFetcher
import org.autojs.autojs.ui.edit.editor.ace.font.FontCatalogSignatureVerifier
import org.autojs.autojs.ui.edit.editor.ace.font.FontDownloadConnection
import org.autojs.autojs.ui.edit.editor.ace.font.FontDownloadSource
import org.autojs.autojs.ui.edit.editor.ace.font.FontDownloader
import org.autojs.autojs.ui.edit.editor.ace.font.FontLicense
import org.autojs.autojs.ui.edit.editor.ace.font.FontSource
import org.autojs.autojs.ui.edit.editor.ace.font.FontStore
import org.autojs.autojs.ui.edit.editor.ace.font.OkHttpFontDownloadSource
import org.autojs.autojs.ui.edit.editor.ace.font.RemoteFont
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * plugin-center P12.3: the code generation model downloader and the Ace font downloader on the shared download kit, on a
 * device, against the HTTP server of `tools/plugin-center/p12_model_font_check.py` on the computer (adb reverse) as their
 * mirrors: a transfer cut at 40 % resumes on the same mirror, and a mirror that cuts and then fails hands over to the
 * second one, which continues the bytes already on disk. The real OkHttp source, file system, model store and font store
 * are used; the model catalog is the one of the unit tests with this server's package (signed with a test digest, its
 * GitHub URLs sent to the server by the source). The server logs every request (Range, status, bytes sent); the tool checks
 * that sequence. Opt-in: skipped without `-e p12Port`.
 *
 * zh-CN: plugin-center P12.3: 建立在共用下载库上的代码生成模型下载器与 Ace 字体下载器在设备上的场景, 以电脑上 `tools/plugin-center/p12_model_font_check.py`
 * 的 HTTP 服务 (adb reverse) 作镜像: 在 40 % 处被切断的传输在同一镜像上续传; 先切断后失败的镜像交给第二个镜像, 后者接着磁盘上已有的字节继续. 使用真实的
 * OkHttp 来源, 文件系统, 模型仓库与字体仓库; 模型目录是单测用的目录换上该服务的模型包 (以测试摘要签名, 其中的 GitHub 地址由来源转到该服务). 服务端记录每个
 * 请求 (Range, 状态码, 发送字节数), 由工具核对请求序列. 需显式开启: 没有 `-e p12Port` 时跳过.
 */
@RunWith(AndroidJUnit4::class)
class ModelFontDownloadDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val arguments = InstrumentationRegistry.getArguments()
    private val port: Int? = arguments.getString(ARG_PORT)?.toIntOrNull()

    @Test
    fun modelResumesACutTransfer() = model("model-resume", listOf("cut1", "ok"))

    @Test
    fun modelNextMirrorContinuesTheBytes() = model("model-mirror", listOf("cutdead", "ok"))

    @Test
    fun fontResumesACutTransfer() = font("font-resume", listOf("cut1"))

    @Test
    fun fontNextMirrorContinuesTheBytes() = font("font-mirror", listOf("cutdead", "ok"))

    private fun model(scenario: String, routes: List<String>) = inRoot(scenario) { root ->
        val catalogRaw = raw("catalog.json")
        val packageBytes = raw("model.ajcgm")
        val signature = JSONObject()
            .put("algorithm", "ECDSA_P256_SHA256")
            .put("catalog", "catalog-v1.json")
            .put("keyId", "test-only")
            .put("signature", ModelCatalogJson.digest(catalogRaw))
            .toString().toByteArray(Charsets.UTF_8)
        val bootstrap = JSONObject()
            .put("format", 1)
            .put("catalogBase64", Base64.encodeToString(catalogRaw, Base64.NO_WRAP))
            .put("signature", JSONObject(signature.toString(Charsets.UTF_8)))
            .toString().toByteArray(Charsets.UTF_8)
        val repository = ModelCatalogRepository(
            directory = File(root, "catalog").apply { mkdirs() },
            hostVersionCode = Int.MAX_VALUE,
            signatureVerifier = FontCatalogSignatureVerifier { raw, sig ->
                check(JSONObject(sig.toString(Charsets.UTF_8)).getString("signature") == ModelCatalogJson.digest(raw)) { "Test signature mismatch" }
            },
            fetcher = FontCatalogFetcher { url, _ -> if (url.endsWith(".sig.json")) signature else catalogRaw },
            bootstrapEnvelopeBytes = bootstrap,
            expectedRepository = JSONObject(catalogRaw.toString(Charsets.UTF_8)).getString("repository"),
        )
        repository.refresh(force = true)
        val selection = object : CurrentModelSelection {
            override var currentKey: String? = null
        }
        val store = ModelStore(File(root, "models"), ModelPackageReader(Int.MAX_VALUE, File(root, "reader").apply { mkdirs() }),
            verifiedCatalogs = { listOfNotNull(repository.current(), repository.bootstrap()) }, selection = selection)
        val model = requireNotNull(repository.current()).models.single()
        val version = model.versions.single()
        // The GitHub URLs of the catalog go to the routes of this scenario. zh-CN: 目录中的 GitHub 地址转到本场景的路由.
        val urls = version.artifact.urls
        val source = redirecting(urls.mapIndexed { i, url -> url to serverUrl(routes[i], scenario, "model.ajcgm") }.toMap())
        ModelDownloader(store, repository, source, log = { Log.i(TAG, it) }).use { downloader ->
            val started = System.nanoTime()
            val installed = downloader.enqueue(model.modelId, version).future.get(60, TimeUnit.SECONDS)
            val millis = (System.nanoTime() - started) / 1_000_000
            assertEquals(version.artifact.sha256, installed.sha256)
            assertArrayEquals(packageBytes, requireNotNull(store.installedFile(installed.key)).readBytes())
            assertTrue("download store emptied", downloader.downloads.entries().isEmpty())
            Log.i(TAG, "P12 $scenario PASS sha256=${installed.sha256.take(12)} size=${installed.sizeBytes} ms=$millis")
        }
    }

    private fun font(scenario: String, routes: List<String>) = inRoot(scenario) { root ->
        val sha256 = requireNotNull(arguments.getString(ARG_FONT_SHA256)) { "-e $ARG_FONT_SHA256" }
        val size = requireNotNull(arguments.getString(ARG_FONT_SIZE)?.toLongOrNull()) { "-e $ARG_FONT_SIZE" }
        val font = RemoteFont(
            id = "p12_test_font",
            displayName = "P12 Test Font",
            family = "P12 Test Font",
            order = 10,
            author = "Test",
            license = FontLicense("OFL-1.1", "OFL-1.1", emptyList()),
            source = FontSource("https://example.test/font", null, null),
            artifact = FontArtifact(
                version = "1",
                fileName = "p12_test_font-1.woff2",
                format = "woff2",
                mimeType = "font/woff2",
                weight = 400,
                style = "normal",
                sizeBytes = size,
                sha256 = sha256,
                urls = routes.map { serverUrl(it, scenario, "font.woff2") },
                revoked = false,
            ),
        )
        val store = FontStore(File(root, "fonts"))
        val downloader = FontDownloader(store, OkHttpFontDownloadSource(), log = { Log.i(TAG, it) })
        try {
            val started = System.nanoTime()
            val installed = downloader.enqueue(font).future.get(60, TimeUnit.SECONDS)
            val millis = (System.nanoTime() - started) / 1_000_000
            assertEquals(sha256, installed.sha256)
            assertEquals(size, installed.file.length())
            assertEquals(installed.file, store.installedFile(font.id, sha256))
            assertTrue("download store emptied", downloader.downloads.entries().isEmpty())
            Log.i(TAG, "P12 $scenario PASS sha256=${installed.sha256.take(12)} size=${installed.sizeBytes} ms=$millis")
        } finally {
            downloader.close()
        }
    }

    private fun inRoot(scenario: String, block: (File) -> Unit) {
        assumeTrue("Opt-in; pass -e $ARG_PORT <port> (tools/plugin-center/p12_model_font_check.py)", port != null)
        val root = File(context.cacheDir, "p12-device-test/$scenario-${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            block(root)
        } finally {
            root.deleteRecursively()
        }
    }

    private fun serverUrl(route: String, scenario: String, name: String) = "http://127.0.0.1:$port/$route/$scenario/$name"

    private fun raw(name: String): ByteArray {
        val connection = URL("http://127.0.0.1:$port/raw/$name").openConnection() as HttpURLConnection
        try {
            check(connection.responseCode == 200) { "raw/$name: HTTP ${connection.responseCode}" }
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    /** The OkHttp source, with [targets] replacing the URLs of the catalog. zh-CN: OkHttp 来源, 以 [targets] 替换目录中的地址. */
    private fun redirecting(targets: Map<String, String>) = object : FontDownloadSource {
        private val http = OkHttpFontDownloadSource()
        override fun open(url: String): FontDownloadConnection = open(url, emptyMap())
        override fun open(url: String, headers: Map<String, String>): FontDownloadConnection =
            http.open(requireNotNull(targets[url]) { "No route for $url" }, headers)
    }

    private companion object {
        const val TAG = "P12ModelFontDownload"
        const val ARG_PORT = "p12Port"
        const val ARG_FONT_SHA256 = "p12FontSha256"
        const val ARG_FONT_SIZE = "p12FontSize"
    }
}
