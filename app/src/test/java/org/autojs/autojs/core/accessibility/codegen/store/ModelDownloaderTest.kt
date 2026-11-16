package org.autojs.autojs.core.accessibility.codegen.store

import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.autojs.autojs.core.accessibility.codegen.model.ModelPackageReader
import org.autojs.autojs.ui.edit.editor.ace.font.FontCatalogFetcher
import org.autojs.autojs.ui.edit.editor.ace.font.FontDownloadConnection
import org.autojs.autojs.core.plugin.center.download.TinyHttpServer
import org.autojs.autojs.ui.edit.editor.ace.font.FontDownloadSource
import org.autojs.autojs.ui.edit.editor.ace.font.OkHttpFontDownloadSource
import org.autojs.plugin.downloadkit.DownloadFetcher
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ModelDownloaderTest {
    @get:Rule val temporary = TemporaryFolder()
    private val workers = ArrayList<ExecutorService>()
    private val downloaders = ArrayList<ModelDownloader>()

    @After fun stopWorkers() {
        downloaders.forEach(ModelDownloader::close)
        workers.forEach { it.shutdown(); assertTrue(it.awaitTermination(5, TimeUnit.SECONDS)) }
    }

    @Test fun installsExactBytesAsOfficialAndLimitsMonotonicProgress() {
        val fixture = Fixture()
        val seen = Events()
        val download = downloader(fixture, FontDownloadSource { BytesConnection(fixture.bytes, chunk = 31) })
        val result = download.enqueue(fixture.modelId, fixture.version(), seen).future.get(5, TimeUnit.SECONDS)
        seen.await()
        assertEquals(ModelSource.OFFICIAL, result.source)
        assertEquals("catalog:1", result.origin)
        assertArrayEquals(fixture.bytes, requireNotNull(fixture.store.installedFile(result.key)).readBytes())
        val progress = seen.values.filterIsInstance<ModelDownloadEvent.Progress>()
        assertEquals(0L, progress.first().bytesDownloaded)
        assertEquals(fixture.bytes.size.toLong(), progress.last().bytesDownloaded)
        assertTrue(progress.size <= 102)
        assertEquals(progress.map { it.bytesDownloaded }.sorted(), progress.map { it.bytesDownloaded })
        assertTrue(seen.values.first() is ModelDownloadEvent.Queued)
        assertTrue(seen.values.last() is ModelDownloadEvent.Success)
        fixture.assertNoStaging()
    }

    @Test fun aPartialFirstMirrorFallsBackWithoutRegressingProgress() {
        val fixture = Fixture { root ->
            root.addProperty("catalogVersion", 2)
            root.addProperty("releaseTag", "codegen-models-v2")
            val artifact = jsonVersion(root).getAsJsonObject("artifact")
            artifact.getAsJsonArray("urls").add(artifact["url"].asString.replace("codegen-models-v1/", "codegen-models-v2/"))
        }
        val opened = CopyOnWriteArrayList<String>()
        val urls = fixture.version().artifact.urls
        // P12 (T19): the first mirror keeps cutting the package in half, so the second one takes over after its two
        // automatic retries (immediate here), not after the first cut.
        // zh-CN: P12 (T19): 第一个镜像总是只给出一半, 因此第二个镜像在它的两次自动重试 (此处不等待) 之后接手, 而不是第一次中断后.
        val download = downloader(fixture, FontDownloadSource { url ->
            opened += url
            BytesConnection(if (url == urls.first()) fixture.bytes.copyOf(fixture.bytes.size / 2) else fixture.bytes,
                declared = -1, chunk = 157)
        }, retryDelays = longArrayOf(0L, 0L))
        val events = Events()
        download.enqueue(fixture.modelId, fixture.version(), events).future.get(5, TimeUnit.SECONDS)
        events.await()
        assertEquals(listOf(urls[0], urls[0], urls[0], urls[1]), opened)
        val progress = events.values.filterIsInstance<ModelDownloadEvent.Progress>().map { it.bytesDownloaded }
        assertEquals(progress.sorted(), progress)
        assertEquals(fixture.bytes.size.toLong(), progress.last())
        fixture.assertNoStaging()
    }

    @Test fun cancellationInterruptsTheConnectionAndCleansBeforeTerminalEvent() {
        val fixture = Fixture()
        val blocked = BlockingConnection(fixture.bytes)
        val download = downloader(fixture, FontDownloadSource { blocked })
        val events = Events()
        val subscription = download.enqueue(fixture.modelId, fixture.version(), events)
        assertTrue(blocked.entered.await(5, TimeUnit.SECONDS))
        assertTrue(subscription.cancel())
        events.await()
        assertTrue(blocked.cancelled.get())
        assertTrue(subscription.future.isCancelled)
        assertTrue(events.values.last() is ModelDownloadEvent.Cancelled)
        assertEquals(1, events.values.count { it is ModelDownloadEvent.Cancelled })
        assertTrue(fixture.store.listInstalled().isEmpty())
        fixture.assertNoStaging()
    }

    @Test fun exactDuplicateRequestsShareSubscriptionAndOneTransfer() {
        val fixture = Fixture()
        val blocked = BlockingConnection(fixture.bytes)
        val opens = AtomicInteger()
        val download = downloader(fixture, FontDownloadSource { opens.incrementAndGet(); blocked })
        val firstEvents = Events()
        val secondEvents = Events()
        val first = download.enqueue(fixture.modelId, fixture.version(), firstEvents)
        assertTrue(blocked.entered.await(5, TimeUnit.SECONDS))
        val second = download.enqueue(fixture.modelId, fixture.version(), secondEvents)
        assertSame(first, second)
        blocked.proceed.countDown()
        first.future.get(5, TimeUnit.SECONDS)
        firstEvents.await(); secondEvents.await()
        assertEquals(1, opens.get())
        assertEquals(1, fixture.store.listInstalled().size)
        assertTrue(secondEvents.values.first() is ModelDownloadEvent.Queued)
    }

    @Test fun deprecationDuringTransferStillSharesTheSameExplicitDownload() {
        val fixture = Fixture()
        val blocked = BlockingConnection(fixture.bytes)
        val download = downloader(fixture, FontDownloadSource { blocked })
        val first = download.enqueue(fixture.modelId, fixture.version())
        assertTrue(blocked.entered.await(5, TimeUnit.SECONDS))
        fixture.changeStatus(deprecated = true)
        val second = download.enqueue(fixture.modelId, fixture.version())
        assertSame(first, second)
        blocked.proceed.countDown()
        first.future.get(5, TimeUnit.SECONDS)
    }

    @Test fun revocationDuringTransferPreventsDurableInstallation() {
        val fixture = Fixture()
        val blocked = BlockingConnection(fixture.bytes)
        val download = downloader(fixture, FontDownloadSource { blocked })
        val events = Events()
        val task = download.enqueue(fixture.modelId, fixture.version(), events)
        assertTrue(blocked.entered.await(5, TimeUnit.SECONDS))
        fixture.changeStatus(revoked = true)
        blocked.proceed.countDown()
        assertTrue(assertThrows(ExecutionException::class.java) { task.future.get(5, TimeUnit.SECONDS) }.cause is ModelDownloadAuthorizationException)
        events.await()
        assertTrue(fixture.store.listInstalled().isEmpty())
        fixture.assertNoStaging()
    }

    @Test fun declaredOversizeIsRejectedBeforeReadingTheBody() {
        val fixture = Fixture()
        val bodyOpened = AtomicBoolean()
        val connection = object : BytesConnection(fixture.bytes, declared = fixture.bytes.size + 1L) {
            override val inputStream: InputStream get() { bodyOpened.set(true); return super.inputStream }
        }
        val events = Events()
        val task = downloader(fixture, FontDownloadSource { connection }).enqueue(fixture.modelId, fixture.version(), events)
        assertThrows(ExecutionException::class.java) { task.future.get(5, TimeUnit.SECONDS) }
        events.await()
        assertFalse(bodyOpened.get())
        fixture.assertNoStaging()
    }

    @Test fun actualOversizeAndWrongHashLeaveNoInstalledOrTemporaryPackage() {
        for (oversize in listOf(true, false)) {
            val fixture = Fixture()
            val bytes = if (oversize) fixture.bytes + byteArrayOf(1) else fixture.bytes.clone().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
            val events = Events()
            val task = downloader(fixture, FontDownloadSource { BytesConnection(bytes, declared = -1) })
                .enqueue(fixture.modelId, fixture.version(), events)
            val failure = assertThrows(ExecutionException::class.java) { task.future.get(5, TimeUnit.SECONDS) }
            events.await()
            assertTrue(failure.cause is ModelMirrorsExhaustedException)
            assertTrue(fixture.store.listInstalled().isEmpty())
            fixture.assertNoStaging()
        }
    }

    @Test fun forgedArtifactCannotReuseAnOtherwiseValidFingerprint() {
        val fixture = Fixture()
        val opened = AtomicBoolean()
        val forged = fixture.version().let { it.copy(artifact = it.artifact.copy(urls = listOf("https://untrusted.invalid/model.ajcgm"))) }
        val task = downloader(fixture, FontDownloadSource { opened.set(true); BytesConnection(fixture.bytes) })
            .enqueue(fixture.modelId, forged)
        assertTrue(assertThrows(ExecutionException::class.java) { task.future.get(5, TimeUnit.SECONDS) }.cause is ModelDownloadAuthorizationException)
        assertFalse(opened.get())
    }

    @Test fun aSignedBootstrapAloneCannotAuthorizeNetworkAccess() {
        val fixture = Fixture(activate = false)
        val opened = AtomicBoolean()
        val task = downloader(fixture, FontDownloadSource { opened.set(true); BytesConnection(fixture.bytes) })
            .enqueue(fixture.modelId, fixture.version())
        assertTrue(assertThrows(ExecutionException::class.java) { task.future.get(5, TimeUnit.SECONDS) }.cause is ModelDownloadAuthorizationException)
        assertFalse(opened.get())
    }

    @Test fun packageMetadataMustAlsoMatchTheSignedCatalog() {
        val fixture = Fixture { jsonVersion(it).addProperty("datasetId", "different-reviewed-dataset") }
        val events = Events()
        val task = downloader(fixture, FontDownloadSource { BytesConnection(fixture.bytes) })
            .enqueue(fixture.modelId, fixture.version(), events)
        assertThrows(ExecutionException::class.java) { task.future.get(5, TimeUnit.SECONDS) }
        events.await()
        assertTrue(fixture.store.listInstalled().isEmpty())
        fixture.assertNoStaging()
    }

    @Test fun negativeZeroInPackageMetricsMatchesTheNormalizedCatalogValue() {
        val fixture = Fixture(packageTransform = ::withNegativeZeroMetric) {
            jsonVersion(it).getAsJsonObject("metrics").getAsJsonObject("test").addProperty("regret", 0.0)
        }
        val task = downloader(fixture, FontDownloadSource { BytesConnection(fixture.bytes) })
            .enqueue(fixture.modelId, fixture.version())
        val installed = task.future.get(5, TimeUnit.SECONDS)
        assertEquals(ModelSource.OFFICIAL, installed.source)
        assertEquals((-0.0).toRawBits(), requireNotNull(installed.manifest.metrics.test.regret).toRawBits())
    }

    @Test fun callbackFailureAndParallelExecutorPreserveEventOrderAndResult() {
        val fixture = Fixture()
        val callbacks = Executors.newFixedThreadPool(3).also(workers::add)
        val events = Events(throwOnProgress = true)
        val task = downloader(fixture, FontDownloadSource { BytesConnection(fixture.bytes, chunk = 29) }, callbacks)
            .enqueue(fixture.modelId, fixture.version(), events)
        task.future.get(5, TimeUnit.SECONDS)
        events.await()
        assertTrue(events.values.first() is ModelDownloadEvent.Queued)
        assertTrue(events.values.last() is ModelDownloadEvent.Success)
        val progress = events.values.filterIsInstance<ModelDownloadEvent.Progress>().map { it.bytesDownloaded }
        assertEquals(progress.sorted(), progress)
    }

    @Test fun listenerCanCancelReentrantlyWithoutHoldingTheTransferLock() {
        val fixture = Fixture()
        val blocked = BlockingConnection(fixture.bytes)
        val download = downloader(fixture, FontDownloadSource { blocked })
        val events = Events()
        val task = download.enqueue(fixture.modelId, fixture.version(), ModelDownloadListener { event ->
            events.onEvent(event)
            if (event == ModelDownloadEvent.Queued) download.close()
        })
        events.await()
        assertTrue(task.future.isCancelled)
        fixture.assertNoStaging()
    }

    // ---- plugin-center P12.1: the transfer of the shared download kit over HTTP (OkHttp source, server in the test process) ----
    // ---- zh-CN: plugin-center P12.1: 经 HTTP 的共用下载库传输 (OkHttp 来源, 测试进程内的服务器) ----

    @Test fun p12_aCutTransferIsRetriedAndAsksOnlyForTheRemainingBytes(): Unit = TinyHttpServer().use { server ->
        val fixture = Fixture()
        val cut = fixture.bytes.size / 3
        val first = AtomicBoolean(true)
        server.handler = { r -> TinyHttpServer.file(r, fixture.bytes, etag = "\"m1\"", cutAfter = if (first.getAndSet(false)) cut else null) }
        val events = Events()
        val download = downloader(fixture, mirrored(server), retryDelays = longArrayOf(0L, 0L))

        val installed = download.enqueue(fixture.modelId, fixture.version(), events).future.get(5, TimeUnit.SECONDS)

        events.await()
        assertArrayEquals(fixture.bytes, requireNotNull(fixture.store.installedFile(installed.key)).readBytes())
        val gets = server.gets
        assertEquals(2, gets.size)
        assertNull(gets[0].request.header("Range"))
        assertEquals(cut, gets[0].sentBytes)
        assertEquals("bytes=$cut-", gets[1].request.header("Range"))
        assertEquals("\"m1\"", gets[1].request.header("If-Range"))
        assertEquals(206, gets[1].status)
        assertEquals(fixture.bytes.size - cut, gets[1].sentBytes)
        val progress = events.values.filterIsInstance<ModelDownloadEvent.Progress>().map { it.bytesDownloaded }
        assertEquals(progress.sorted(), progress)
        assertEquals(fixture.bytes.size.toLong(), progress.last())
        fixture.assertNoStaging()
        assertTrue(download.downloads.entries().isEmpty())
    }

    @Test fun p12_aServerErrorIsRetriedOnTheSameMirror(): Unit = TinyHttpServer().use { server ->
        val fixture = Fixture()
        val count = AtomicInteger()
        server.handler = { r -> if (count.getAndIncrement() == 0) TinyHttpServer.Response(503) else TinyHttpServer.file(r, fixture.bytes) }

        val installed = downloader(fixture, mirrored(server), retryDelays = longArrayOf(0L, 0L))
            .enqueue(fixture.modelId, fixture.version()).future.get(5, TimeUnit.SECONDS)

        assertEquals(fixture.version().artifact.sha256, installed.sha256)
        assertEquals(listOf(503, 200), server.gets.map { it.status })
        assertEquals(1, server.gets.map { it.request.path }.distinct().size)
    }

    @Test fun p12_theNextMirrorContinuesTheBytesTheFirstOneSent(): Unit = TinyHttpServer().use { server ->
        val fixture = Fixture(mutate = ::addSecondMirror)
        val cut = fixture.bytes.size / 2
        val first = AtomicBoolean(true)
        server.handler = { r ->
            when {
                !r.path.startsWith("/m1/") -> TinyHttpServer.file(r, fixture.bytes, etag = "\"m2\"")
                first.getAndSet(false) -> TinyHttpServer.file(r, fixture.bytes, etag = "\"m1\"", cutAfter = cut)
                else -> TinyHttpServer.Response(503)
            }
        }
        val events = Events()

        downloader(fixture, mirrored(server), retryDelays = longArrayOf(0L, 0L))
            .enqueue(fixture.modelId, fixture.version(), events).future.get(5, TimeUnit.SECONDS)

        events.await()
        val gets = server.gets
        assertEquals(listOf("m1" to 200, "m1" to 503, "m1" to 503, "m2" to 206), gets.map { it.request.path.split('/')[1] to it.status })
        assertEquals(cut, gets[0].sentBytes)
        // Another server: Range without If-Range, the final SHA-256 decides. zh-CN: 另一台服务器: 带 Range 不带 If-Range, 由最终 SHA-256 判定.
        assertEquals("bytes=$cut-", gets[3].request.header("Range"))
        assertNull(gets[3].request.header("If-Range"))
        assertEquals(fixture.bytes.size - cut, gets[3].sentBytes)
        val progress = events.values.filterIsInstance<ModelDownloadEvent.Progress>().map { it.bytesDownloaded }
        assertEquals(progress.sorted(), progress)
        fixture.assertNoStaging()
    }

    @Test fun p12_aCancelledDownloadContinuesFromWhereItStopped(): Unit = TinyHttpServer().use { server ->
        val fixture = Fixture()
        val sha = fixture.version().artifact.sha256
        val cut = fixture.bytes.size / 4
        val first = AtomicBoolean(true)
        server.handler = { r -> TinyHttpServer.file(r, fixture.bytes, etag = "\"m1\"", cutAfter = if (first.getAndSet(false)) cut else null) }
        // The cut transfer waits a minute for its retry; it is cancelled while it waits.
        // zh-CN: 中断的传输等待一分钟后才重试; 在等待期间取消它.
        val download = downloader(fixture, mirrored(server), retryDelays = longArrayOf(60_000L))
        val cancelledEvents = Events()
        val cancelled = download.enqueue(fixture.modelId, fixture.version(), cancelledEvents)
        waitUntil("the part holds the bytes before the cut") { download.downloads.partFile(sha).length() == cut.toLong() }

        assertTrue(cancelled.cancel())
        cancelledEvents.await()
        assertTrue(cancelledEvents.values.last() is ModelDownloadEvent.Cancelled)
        waitUntil("the transfer has stopped") { !download.downloads.isInUse(sha) }
        assertEquals(cut.toLong(), download.downloads.partFile(sha).length())
        val events = Events()
        val installed = download.enqueue(fixture.modelId, fixture.version(), events).future.get(5, TimeUnit.SECONDS)

        events.await()
        assertArrayEquals(fixture.bytes, requireNotNull(fixture.store.installedFile(installed.key)).readBytes())
        val gets = server.gets
        assertEquals(2, gets.size)
        assertEquals("bytes=$cut-", gets[1].request.header("Range"))
        assertEquals(206, gets[1].status)
        assertEquals(fixture.bytes.size - cut, gets[1].sentBytes)
        // The new download starts at the bytes already on disk. zh-CN: 新的下载从磁盘上已有的字节数起步.
        assertEquals(cut.toLong(), events.values.filterIsInstance<ModelDownloadEvent.Progress>().first().bytesDownloaded)
        fixture.assertNoStaging()
        assertTrue(download.downloads.entries().isEmpty())
    }

    @Test fun p12_aPackageWithAnotherHashIsRejectedAndNothingIsInstalled(): Unit = TinyHttpServer().use { server ->
        val fixture = Fixture()
        val sha = fixture.version().artifact.sha256
        val other = fixture.bytes.clone().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
        server.handler = { r -> TinyHttpServer.file(r, other) }
        val download = downloader(fixture, mirrored(server), retryDelays = longArrayOf(0L, 0L))

        val failure = assertThrows(ExecutionException::class.java) {
            download.enqueue(fixture.modelId, fixture.version()).future.get(5, TimeUnit.SECONDS)
        }.cause

        assertTrue("$failure", failure is ModelMirrorsExhaustedException)
        assertTrue("${failure?.cause}", failure?.cause is ModelDownloadIntegrityException)
        // A wrong SHA-256 is not retried. zh-CN: SHA-256 不符不重试.
        assertEquals(1, server.gets.size)
        assertTrue(fixture.store.listInstalled().isEmpty())
        fixture.assertNoStaging()
        assertFalse(download.downloads.partFile(sha).exists())
        assertFalse(download.downloads.file(sha).exists())
    }

    /** Sends the GitHub URLs of the catalog to the test server: release tag v1 -> /m1/, v2 -> /m2/. */
    private fun mirrored(server: TinyHttpServer) = object : FontDownloadSource {
        private val http = OkHttpFontDownloadSource()
        override fun open(url: String): FontDownloadConnection = open(url, emptyMap())
        override fun open(url: String, headers: Map<String, String>): FontDownloadConnection =
            http.open(server.url("/${if ("codegen-models-v2/" in url) "m2" else "m1"}/${url.substringAfterLast('/')}"), headers)
    }

    private fun addSecondMirror(root: JsonObject) {
        root.addProperty("catalogVersion", 2)
        root.addProperty("releaseTag", "codegen-models-v2")
        val artifact = jsonVersion(root).getAsJsonObject("artifact")
        artifact.getAsJsonArray("urls").add(artifact["url"].asString.replace("codegen-models-v1/", "codegen-models-v2/"))
    }

    private fun waitUntil(what: String, check: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (!check()) {
            if (System.currentTimeMillis() > deadline) fail("Timed out: $what")
            Thread.sleep(10)
        }
    }

    private fun downloader(
        fixture: Fixture,
        source: FontDownloadSource,
        callbacks: Executor = Executor(Runnable::run),
        retryDelays: LongArray = DownloadFetcher.DEFAULT_RETRY_DELAYS_MILLIS,
    ): ModelDownloader {
        val worker = Executors.newSingleThreadExecutor().also(workers::add)
        return ModelDownloader(fixture.store, fixture.repository, source, worker, callbacks, clockMillis = { 0L },
            retryDelaysMillis = retryDelays).also(downloaders::add)
    }

    private inner class Fixture(activate: Boolean = true, packageTransform: (ByteArray) -> ByteArray = { it }, mutate: (JsonObject) -> Unit = {}) {
        val bytes = packageTransform(resource("models/tiny-test-v1.ajcgm"))
        val json = JsonParser.parseString(Base64.getDecoder().decode(
            JsonParser.parseString(resource("catalog/codegen_model_catalog_v1.json").toString(Charsets.UTF_8)).asJsonObject["catalogBase64"].asString
        ).toString(Charsets.UTF_8)).asJsonObject.apply {
            val artifact = jsonVersion(this).getAsJsonObject("artifact")
            val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
            val oldName = artifact["fileName"].asString
            val newName = oldName.replace(artifact["sha256"].asString.take(8), hash.take(8))
            artifact.addProperty("fileName", newName)
            artifact.addProperty("size", bytes.size)
            artifact.addProperty("sha256", hash)
            artifact.addProperty("url", artifact["url"].asString.replace(oldName, newName))
            artifact.add("urls", com.google.gson.JsonArray().apply { add(artifact["url"].asString) })
            mutate(this)
        }
        val modelId = json.getAsJsonArray("models")[0].asJsonObject["modelId"].asString
        val repository = ModelCatalogRepository(temporary.newFolder(), hostVersionCode = Int.MAX_VALUE,
            signatureVerifier = ModelCatalogTestFixtures.verifier,
            expectedRepository = json["repository"].asString,
            bootstrapEnvelopeBytes = ModelCatalogTestFixtures.bootstrap(raw()),
            fetcher = FontCatalogFetcher { url, _ -> if (url.endsWith(".sig.json")) ModelCatalogTestFixtures.signature(raw()) else raw() })
        val selection = object : CurrentModelSelection { override var currentKey: String? = null }
        val store = ModelStore(temporary.newFolder(), ModelPackageReader(Int.MAX_VALUE, temporary.newFolder()),
            verifiedCatalogs = { listOfNotNull(repository.loadBestAvailable(), repository.bootstrap()) }, selection = selection)
        init { if (activate) repository.refresh(force = true) }
        fun version() = requireNotNull(repository.current()).models.single().versions.single()
        fun raw() = json.toString().toByteArray(Charsets.UTF_8)
        fun changeStatus(revoked: Boolean = false, deprecated: Boolean = false) {
            json.addProperty("catalogVersion", json["catalogVersion"].asInt + 1)
            json.addProperty("releaseTag", "codegen-models-v${json["catalogVersion"].asInt}")
            jsonVersion(json).apply { addProperty("revoked", revoked); addProperty("deprecated", deprecated) }
            json.getAsJsonArray("models")[0].asJsonObject.add("recommendedVersionCode", JsonNull.INSTANCE)
            repository.refresh(force = true)
        }
        fun assertNoStaging() { assertTrue(fileTreeFiles(store.rootDirectory.resolve("staging")).isEmpty()) }
    }

    private class Events(private val throwOnProgress: Boolean = false) : ModelDownloadListener {
        val values = CopyOnWriteArrayList<ModelDownloadEvent>()
        private val finished = CountDownLatch(1)
        override fun onEvent(event: ModelDownloadEvent) {
            values += event
            if (event is ModelDownloadEvent.Success || event is ModelDownloadEvent.Failure || event is ModelDownloadEvent.Cancelled) finished.countDown()
            if (throwOnProgress && event is ModelDownloadEvent.Progress) throw IllegalStateException("Observer failure")
        }
        fun await() { assertTrue("No terminal event: $values", finished.await(5, TimeUnit.SECONDS)) }
    }

    private open class BytesConnection(bytes: ByteArray, private val declared: Long = bytes.size.toLong(), chunk: Int = Int.MAX_VALUE) : FontDownloadConnection {
        private val stream = object : ByteArrayInputStream(bytes) {
            override fun read(target: ByteArray, offset: Int, length: Int): Int = super.read(target, offset, minOf(length, chunk))
        }
        override val contentLength: Long get() = declared
        override val inputStream: InputStream get() = stream
        override fun cancel() { stream.close() }
        override fun close() { stream.close() }
    }

    private class BlockingConnection(bytes: ByteArray) : FontDownloadConnection {
        val entered = CountDownLatch(1)
        val proceed = CountDownLatch(1)
        val cancelled = AtomicBoolean()
        private val stream = object : ByteArrayInputStream(bytes) {
            override fun read(target: ByteArray, offset: Int, length: Int): Int {
                entered.countDown()
                if (!proceed.await(5, TimeUnit.SECONDS)) throw IOException("Test body was not released")
                if (cancelled.get()) throw IOException("Connection cancelled")
                return super.read(target, offset, length)
            }
        }
        override val contentLength = bytes.size.toLong()
        override val inputStream: InputStream get() = stream
        override fun cancel() { cancelled.set(true); proceed.countDown() }
        override fun close() { proceed.countDown(); stream.close() }
    }

    companion object {
        private fun jsonVersion(root: JsonObject) = root.getAsJsonArray("models")[0].asJsonObject.getAsJsonArray("versions")[0].asJsonObject
        private fun resource(name: String) = requireNotNull(ModelDownloaderTest::class.java.getResourceAsStream("/codegen/$name")).use { it.readBytes() }
        private fun fileTreeFiles(root: java.io.File) = if (root.exists()) root.walkTopDown().filter { it.isFile }.toList() else emptyList()
        private fun withNegativeZeroMetric(original: ByteArray): ByteArray {
            val result = ByteArrayOutputStream()
            ZipOutputStream(result).use { output ->
                ZipInputStream(original.inputStream()).use { input ->
                    while (true) {
                        val entry = input.nextEntry ?: break
                        var content = input.readBytes()
                        if (entry.name == "manifest.json") {
                            val manifest = JsonParser.parseString(content.toString(Charsets.UTF_8)).asJsonObject
                            manifest.getAsJsonObject("metrics").getAsJsonObject("test").addProperty("regret", -0.0)
                            content = manifest.toString().toByteArray(Charsets.UTF_8)
                        }
                        output.putNextEntry(ZipEntry(entry.name))
                        output.write(content)
                        output.closeEntry()
                    }
                }
            }
            return result.toByteArray()
        }
    }
}
