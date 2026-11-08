package org.autojs.autojs.core.plugin.center

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.text.format.Formatter
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.installer.PackageInstallRouter
import org.autojs.autojs.runtime.api.Mime
import org.autojs.autojs.ui.main.scripts.ApkInfoDialogManager
import org.autojs.autojs.util.ClipboardUtils
import org.autojs.autojs.util.DialogUtils.applyProgressThemeColorTintLists
import org.autojs.autojs.util.DialogUtils.setProgressNumberFormatByBytes
import org.autojs.autojs.util.FileUtils
import org.autojs.autojs.util.FileUtils.toCacheFile
import org.autojs.autojs.util.IntentUtils
import org.autojs.autojs.util.IntentUtils.SnackExceptionHolder
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/**
 * Installer:
 * - Local file: Uri installation
 * - URL: Install after downloading to cache
 *
 * zh-CN:
 *
 * 安装器:
 * - 本地文件: Uri 安装
 * - URL: 下载到缓存后安装
 */
object PluginInstaller {

    /**
     * Back-off before each automatic retry of a failed download (feedback-680 T2): two retries, 2 s then 5 s.
     * zh-CN: 下载失败后每次自动重试前的等待 (feedback-680 T2): 重试两次, 先 2 s 后 5 s.
     */
    internal val RETRY_DELAYS_MILLIS = longArrayOf(2_000L, 5_000L)

    private const val SYSTEM_DOWNLOAD_POLL_MILLIS = 500L

    suspend fun installFromFileUriWithPrompt(context: Context, uri: Uri) = runCatching {
        val packageFile = uri.toCacheFile(context)
        ApkInfoDialogManager.showApkInfoDialog(context, packageFile) {
            onPositive { dialog, _ ->
                dialog.dismiss()
                if (FileUtils.isLikelyApk(packageFile)) {
                    PackageInstallRouter.install(context, packageFile)
                    return@onPositive
                }
                MaterialDialog.Builder(context)
                    .title(R.string.text_prompt)
                    .content(context.getString(R.string.prompt_file_may_not_be_a_valid_plugin_package_with_uri, "$uri"))
                    .negativeText(R.string.dialog_button_abandon)
                    .negativeColorRes(R.color.dialog_button_default)
                    .onNegative { d, _ -> d.dismiss() }
                    .positiveText(R.string.dialog_button_continue)
                    .positiveColorRes(R.color.dialog_button_not_recommended)
                    .onPositive { d, _ ->
                        d.dismiss()
                        PackageInstallRouter.install(context, packageFile)
                    }
                    .autoDismiss(false)
                    .cancelable(false)
                    .show()
            }
        }
    }.onFailure { e ->
        MaterialDialog.Builder(context)
            .title(R.string.text_failed_to_install)
            .content(e.message ?: e.toString())
            .positiveText(R.string.dialog_button_dismiss)
            .show()
    }

    fun installFromFileUri(context: Context, uri: Uri) {
        PackageInstallRouter.install(context, uri)
    }

    suspend fun installFromUrlWithPrompt(context: Context, url: String, expectedSha256: String? = null) {
        installFromUrl(context, url, expectedSha256, prompt = true)
    }

    suspend fun installFromUrl(context: Context, url: String, expectedSha256: String? = null) {
        installFromUrl(context, url, expectedSha256, prompt = false)
    }

    private suspend fun installFromUrl(context: Context, url: String, expectedSha256: String?, prompt: Boolean) {
        // Index releases carry the expected package; a URL the user typed has none.
        // zh-CN: 索引中的发布带有预期的安装包信息; 用户自己输入的 URL 没有.
        val expectation = PluginPackageExpectation.lookup(context, url)
        var result = downloadWithProgress(context, url, expectedSha256, expectation?.sizeBytes)
        while (true) {
            when (val current = result) {
                is DownloadResult.Success -> {
                    installDownloaded(context, current, expectation, prompt)
                    return
                }
                is DownloadResult.Cancelled -> {
                    // User cancelled, no need to prompt.
                    // zh-CN: 用户取消, 无需提示.
                    return
                }
                is DownloadResult.Failure -> {
                    // Wait for user action in the failure dialog (retry / other download methods / quit).
                    // zh-CN: 等待用户在失败对话框中的操作 (重试 / 其他下载方式 / 放弃).
                    result = when (showFailureDialogAndAwaitDecision(context, current, url)) {
                        FailureDecision.RETRY -> downloadWithProgress(context, url, expectedSha256, expectation?.sizeBytes)
                        FailureDecision.SYSTEM_DOWNLOAD_MANAGER -> downloadWithSystemManager(context, url, expectedSha256, expectation?.sizeBytes)
                        FailureDecision.ABANDON -> return
                    }
                }
            }
        }
    }

    /**
     * Checks a finished download (feedback-680 T3) and hands it to the installer only when nothing is wrong.
     * zh-CN: 检查已完成的下载 (feedback-680 T3), 没有问题时才交给安装器.
     */
    internal suspend fun installDownloaded(context: Context, download: DownloadResult.Success, expectation: PluginPackageExpectation?, prompt: Boolean) {
        val problem = download.file?.let { PluginPackageVerifier.verify(context, it, expectation) }
        if (problem != null) {
            download.file.delete()
            showPackageProblemDialog(context, PluginPackageVerifier.describe(context, problem))
            return
        }
        if (prompt) installFromFileUriWithPrompt(context, download.uri) else installFromFileUri(context, download.uri)
    }

    // Probe URL size (HEAD).
    // zh-CN: 探测 URL 大小 (HEAD).
    suspend fun probeContentLength(url: String): Long? = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
            connectTimeout = 12_000
            readTimeout = 12_000
        }
        runCatching {
            conn.connect()
            val code = conn.responseCode
            if (code in 200..299) {
                val len = conn.getHeaderFieldLong("Content-Length", -1L)
                if (len > 0) len else null
            } else null
        }.onFailure { conn.disconnect() }
            .also { conn.disconnect() }
            .getOrNull()
    }

    private suspend fun downloadWithProgress(
        context: Context,
        url: String,
        expectedSha256: String?,
        expectedSizeBytes: Long?,
    ): DownloadResult {
        val cancelFlag = AtomicBoolean(false)
        val dialog = MaterialDialog.Builder(context)
            .title(R.string.text_downloading)
            .content(url)
            .progress(false, 100, true)
            .neutralText(R.string.dialog_button_download_with_browser)
            .neutralColorRes(R.color.dialog_button_hint)
            .onNeutral { d, _ ->
                MaterialDialog.Builder(context)
                    .title(R.string.text_prompt)
                    .content(R.string.text_download_interruption_warning)
                    .negativeText(R.string.dialog_button_back)
                    .negativeColorRes(R.color.dialog_button_hint)
                    .positiveText(R.string.dialog_button_continue)
                    .positiveColorRes(R.color.dialog_button_caution)
                    .onPositive { _, _ ->
                        d.getActionButton(DialogAction.POSITIVE).performClick()
                        IntentUtils.browse(context, url, SnackExceptionHolder(d.view))
                    }
                    .cancelable(false)
                    .build()
                    .show()
            }
            .positiveText(R.string.dialog_button_cancel_download)
            .positiveColorRes(R.color.dialog_button_caution)
            .onPositive { d, _ ->
                cancelFlag.set(true)
                d.getActionButton(DialogAction.POSITIVE).isEnabled = false
            }
            .cancelable(false)
            .autoDismiss(false)
            .show()

        dialog.contentView?.setTextIsSelectable(true)
        dialog.applyProgressThemeColorTintLists()
        dialog.setProgressNumberFormat(context.getString(R.string.text_half_ellipsis))
        dialog.setProgress(0)

        try {
            return downloadToCache(
                context, url, expectedSha256, cancelFlag, expectedSizeBytes,
                onRetry = { retry, delayMillis, reason ->
                    withContext(Dispatchers.Main) {
                        dialog.setContent("$url\n\n${retryText(context, retry, delayMillis, reason)}")
                        dialog.setProgress(0)
                    }
                },
            ) { downloaded, total ->
                withContext(Dispatchers.Main) {
                    when {
                        total > 0 -> {
                            val pct = ((downloaded * 100f) / total).coerceIn(0f, 100f)
                            dialog.setProgressNumberFormatByBytes(downloaded, total, true)
                            dialog.setProgress(pct.roundToInt())
                        }
                        downloaded == 0L -> dialog.setProgressNumberFormatByBytes(0, total, true)
                        else -> dialog.setProgress((dialog.currentProgress + 1).coerceAtMost(99))
                    }
                    if (downloaded == 0L) dialog.setContent(url)
                }
            }
        } finally {
            dialog.dismiss()
        }
    }

    /** "Download failed, retrying in 2 s (1/2)" plus the reason. zh-CN: "下载失败, 2 秒后重试 (1/2)" 及原因. */
    internal fun retryText(context: Context, retry: Int, delayMillis: Long, reason: String): String =
        context.getString(R.string.text_download_retrying, (delayMillis / 1000L).toInt(), retry, RETRY_DELAYS_MILLIS.size) + "\n" + reason

    /**
     * Downloads [url] into the plugin download cache and verifies [expectedSizeBytes] and [expectedSha256] when given.
     * A network failure, HTTP 408 / 429 or 5xx is retried automatically with the back-off of [RETRY_DELAYS_MILLIS];
     * [onRetry] runs before each wait. [onProgress] runs on the IO dispatcher: once right after the connection is
     * established (0 bytes, total may be -1 when unknown), then at most every 80 ms for a known size and every 300 ms
     * for an unknown size. Setting [cancelFlag] aborts with [DownloadResult.Cancelled].
     *
     * zh-CN: 将 [url] 下载到插件下载缓存并按需校验 [expectedSizeBytes] 与 [expectedSha256]. 网络故障, HTTP 408 / 429 或 5xx
     * 按 [RETRY_DELAYS_MILLIS] 的退避自动重试, 每次等待前回调 [onRetry]. [onProgress] 在 IO 调度器上回调:
     * 连接建立后立即回调一次 (0 字节, 未知大小时 total 为 -1), 之后已知大小最多每 80 ms,
     * 未知大小最多每 300 ms 回调一次. 置位 [cancelFlag] 以 [DownloadResult.Cancelled] 中止.
     */
    internal suspend fun downloadToCache(
        context: Context,
        url: String,
        expectedSha256: String?,
        cancelFlag: AtomicBoolean,
        expectedSizeBytes: Long? = null,
        onRetry: suspend (retry: Int, delayMillis: Long, reason: String) -> Unit = { _, _, _ -> },
        onProgress: suspend (downloaded: Long, total: Long) -> Unit,
    ): DownloadResult {
        var retries = 0
        while (true) {
            val result = downloadOnce(context, url, expectedSha256, expectedSizeBytes, cancelFlag, onProgress)
            if (result !is DownloadResult.Failure) return result
            if (!result.retryable || retries >= RETRY_DELAYS_MILLIS.size || cancelFlag.get()) {
                return result.copy(details = result.details?.copy(retries = retries))
            }
            val wait = RETRY_DELAYS_MILLIS[retries]
            retries += 1
            PluginCenterProcessLogger.i("Plugin download retry $retries/${RETRY_DELAYS_MILLIS.size} in $wait ms: ${result.details?.host}: ${result.message}")
            onRetry(retries, wait, result.message)
            if (!waitUnlessCancelled(wait, cancelFlag)) return DownloadResult.Cancelled
        }
    }

    private suspend fun waitUnlessCancelled(millis: Long, cancelFlag: AtomicBoolean): Boolean {
        var left = millis
        while (left > 0) {
            if (cancelFlag.get()) return false
            val step = left.coerceAtMost(100L)
            delay(step)
            left -= step
        }
        return !cancelFlag.get()
    }

    private suspend fun downloadOnce(
        context: Context,
        url: String,
        expectedSha256: String?,
        expectedSizeBytes: Long?,
        cancelFlag: AtomicBoolean,
        onProgress: suspend (downloaded: Long, total: Long) -> Unit,
    ): DownloadResult {
        val facts = AttemptFacts(url, hostOf(url))
        try {
            val cache = downloadCacheDir(context).apply { if (!exists()) mkdirs() }
            val out = File(cache, guessFileName(url))

            val sha256Hex = withContext(Dispatchers.IO) {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                }
                try {
                    conn.connect()
                    val code = conn.responseCode
                    facts.httpStatus = code
                    // The final host after redirects, e.g. the release asset storage of GitHub.
                    // zh-CN: 重定向之后的最终域名, 例如 GitHub 的发布资产存储.
                    facts.host = conn.url?.host ?: facts.host
                    if (code !in 200..299) throw HttpStatusException(code, conn.responseMessage ?: "HTTP error")
                    val total = conn.contentLengthLong.takeIf { it > 0 } ?: -1L
                    facts.total = total

                    onProgress(0L, total)

                    conn.inputStream.use { input -> copyWithDigest(input, out, total, facts, cancelFlag, onProgress) }
                } finally {
                    conn.disconnect()
                }
            }
            return finishDownload(context, out, sha256Hex, expectedSha256, expectedSizeBytes, facts)
        } catch (_: CancellationException) {
            return DownloadResult.Cancelled
        } catch (he: HttpStatusException) {
            facts.httpStatus = he.code
            val retryable = he.code == 408 || he.code == 429 || he.code in 500..599
            return facts.failure(R.string.text_failed_to_retrieve, "HTTP ${he.code}: ${he.message}", retryable)
        } catch (me: ChecksumMismatchException) {
            return facts.failure(
                R.string.text_integrity_verification_failed,
                context.getString(R.string.text_sha256_mismatch_multiline_expected_actual, me.expected, me.actual),
                retryable = false,
            )
        } catch (se: SizeMismatchException) {
            // A shorter file is most likely a cut connection, so it is retried; a longer one is a different file.
            // zh-CN: 文件偏小多半是连接中断, 因此重试; 偏大说明是另一个文件.
            return facts.failure(
                R.string.text_integrity_verification_failed,
                PluginPackageVerifier.describe(context, PluginPackageProblem.SizeMismatch(se.expected, se.actual)),
                retryable = se.actual < se.expected,
            )
        } catch (ioe: IOException) {
            return facts.failure(R.string.text_failed_to_retrieve, describe(ioe), retryable = true)
        } catch (e: SecurityException) {
            return facts.failure(R.string.text_failed_to_install, describe(e), retryable = false)
        } catch (e: Throwable) {
            return facts.failure(R.string.text_failed_to_retrieve, describe(e), retryable = false)
        }
    }

    private suspend fun copyWithDigest(
        input: InputStream,
        out: File,
        total: Long,
        facts: AttemptFacts,
        cancelFlag: AtomicBoolean,
        onProgress: suspend (downloaded: Long, total: Long) -> Unit,
    ): String {
        val md = MessageDigest.getInstance("SHA-256")
        DigestInputStream(input, md).use { din ->
            out.outputStream().use { fos ->
                val buf = ByteArray(DEFAULT_BUFFER_SIZE)
                var read: Int
                var lastUpdateTs = 0L
                while (true) {
                    if (cancelFlag.get()) throw CancellationException("User cancelled")
                    read = din.read(buf)
                    if (read == -1) break
                    fos.write(buf, 0, read)
                    facts.downloaded += read
                    val now = System.currentTimeMillis()
                    if ((total > 0 && now - lastUpdateTs > 80) || (total <= 0 && now - lastUpdateTs > 300)) {
                        onProgress(facts.downloaded, total)
                        lastUpdateTs = now
                    }
                }
                fos.flush()
            }
        }
        if (total > 0 && facts.downloaded < total) {
            throw EOFException("connection closed after ${facts.downloaded} of $total bytes")
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun finishDownload(
        context: Context,
        out: File,
        sha256Hex: String,
        expectedSha256: String?,
        expectedSizeBytes: Long?,
        facts: AttemptFacts,
    ): DownloadResult {
        // Size first, so a cut download reads as one instead of as a checksum mismatch (feedback-680 T3).
        // zh-CN: 先比较大小, 下载不完整时如实说明, 而不是报校验和不符 (feedback-680 T3).
        val length = out.length()
        if (expectedSizeBytes != null && expectedSizeBytes > 0 && length != expectedSizeBytes) {
            throw SizeMismatchException(expectedSizeBytes, length)
        }
        if (expectedSha256 != null && !expectedSha256.equals(sha256Hex, ignoreCase = true)) {
            throw ChecksumMismatchException(expectedSha256, sha256Hex)
        }
        facts.downloaded = length
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", out)
        return DownloadResult.Success(uri, length, sha256Hex, out)
    }

    /**
     * Downloads [url] through the system download manager, which survives flaky connections better than a single
     * HTTP request, then continues like a normal download: the file is copied into the plugin download cache and
     * checked against [expectedSizeBytes] and [expectedSha256]. A progress dialog polls the download until it ends.
     *
     * zh-CN: 用系统下载管理器下载 [url] (对不稳定的连接更耐受), 之后按普通下载继续: 复制到插件下载缓存, 校验 [expectedSizeBytes] 与
     * [expectedSha256]. 进度对话框轮询下载状态直到结束.
     */
    internal suspend fun downloadWithSystemManager(
        context: Context,
        url: String,
        expectedSha256: String?,
        expectedSizeBytes: Long?,
    ): DownloadResult {
        val facts = AttemptFacts(url, hostOf(url))
        val manager = context.getSystemService(DownloadManager::class.java)
        val directory = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        if (manager == null || directory == null) {
            return facts.failure(
                R.string.text_failed_to_retrieve,
                context.getString(R.string.text_system_download_manager_unavailable, if (manager == null) "DownloadManager" else "external files"),
                retryable = false,
            )
        }
        val name = guessFileName(url)
        val target = File(directory, name)
        withContext(Dispatchers.IO) { target.delete() }
        val id = runCatching {
            val request = DownloadManager.Request(url.toUri())
                .setTitle(name)
                .setDescription(facts.host ?: url)
                .setMimeType(Mime.APPLICATION_VND_ANDROID_PACKAGE_ARCHIVE)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, name)
            manager.enqueue(request)
        }.getOrElse { e ->
            // A disabled download manager throws IllegalArgumentException here, so does a URL that is not HTTP(S).
            // zh-CN: 系统下载管理器被停用或 URL 不是 HTTP(S) 时这里抛出 IllegalArgumentException.
            return facts.failure(R.string.text_failed_to_retrieve, context.getString(R.string.text_system_download_manager_unavailable, describe(e)), retryable = false)
        }
        PluginCenterProcessLogger.i("Plugin download handed to the system download manager: id=$id, host=${facts.host}.")

        val cancelFlag = AtomicBoolean(false)
        val dialog = withContext(Dispatchers.Main) {
            MaterialDialog.Builder(context)
                .title(R.string.text_downloading)
                .content(context.getString(R.string.text_system_download_manager_downloading) + "\n\n" + url)
                .progress(false, 100, true)
                .positiveText(R.string.dialog_button_cancel_download)
                .positiveColorRes(R.color.dialog_button_caution)
                .onPositive { d, _ ->
                    cancelFlag.set(true)
                    d.getActionButton(DialogAction.POSITIVE).isEnabled = false
                }
                .cancelable(false)
                .autoDismiss(false)
                .show()
                .also {
                    it.contentView?.setTextIsSelectable(true)
                    it.applyProgressThemeColorTintLists()
                    it.setProgressNumberFormat(context.getString(R.string.text_half_ellipsis))
                }
        }
        var finished = false
        try {
            while (true) {
                if (cancelFlag.get()) return DownloadResult.Cancelled
                val state = withContext(Dispatchers.IO) { querySystemDownload(manager, id) } ?: return DownloadResult.Cancelled
                facts.downloaded = state.downloaded
                facts.total = state.total
                when (state.status) {
                    DownloadManager.STATUS_SUCCESSFUL -> break
                    DownloadManager.STATUS_FAILED -> {
                        // Reasons in the HTTP range are status codes, the rest are DownloadManager.ERROR_* values.
                        // zh-CN: 位于 HTTP 范围的原因是状态码, 其余为 DownloadManager.ERROR_* 常量.
                        val reason = if (state.reason in 100..599) {
                            facts.httpStatus = state.reason
                            "HTTP ${state.reason}"
                        } else "DownloadManager error ${state.reason}"
                        return facts.failure(R.string.text_failed_to_retrieve, context.getString(R.string.text_system_download_manager_failed, reason), retryable = false)
                    }
                }
                withContext(Dispatchers.Main) {
                    if (state.total > 0) {
                        dialog.setProgressNumberFormatByBytes(state.downloaded, state.total, true)
                        dialog.setProgress(((state.downloaded * 100f) / state.total).coerceIn(0f, 100f).roundToInt())
                    }
                }
                delay(SYSTEM_DOWNLOAD_POLL_MILLIS)
            }
            val out = File(downloadCacheDir(context).apply { if (!exists()) mkdirs() }, name)
            return try {
                val sha256Hex = withContext(Dispatchers.IO) {
                    val md = MessageDigest.getInstance("SHA-256")
                    DigestInputStream(target.inputStream(), md).use { input -> out.outputStream().use { input.copyTo(it) } }
                    md.digest().joinToString("") { "%02x".format(it) }
                }
                finished = true
                finishDownload(context, out, sha256Hex, expectedSha256, expectedSizeBytes, facts)
            } catch (me: ChecksumMismatchException) {
                facts.failure(
                    R.string.text_integrity_verification_failed,
                    context.getString(R.string.text_sha256_mismatch_multiline_expected_actual, me.expected, me.actual),
                    retryable = false,
                )
            } catch (se: SizeMismatchException) {
                facts.failure(
                    R.string.text_integrity_verification_failed,
                    PluginPackageVerifier.describe(context, PluginPackageProblem.SizeMismatch(se.expected, se.actual)),
                    retryable = false,
                )
            } catch (ioe: IOException) {
                facts.failure(R.string.text_failed_to_retrieve, describe(ioe), retryable = false)
            }
        } finally {
            // The copy in the plugin cache is what gets installed; the system download entry and its file go away.
            // zh-CN: 安装用的是插件缓存中的副本; 系统下载记录及其文件随即移除.
            if (!finished) PluginCenterProcessLogger.i("Plugin download through the system download manager ended without a package: id=$id.")
            runCatching { manager.remove(id) }
            withContext(NonCancellable + Dispatchers.Main) { runCatching { dialog.dismiss() } }
        }
    }

    private class SystemDownloadState(val status: Int, val reason: Int, val downloaded: Long, val total: Long)

    private fun querySystemDownload(manager: DownloadManager, id: Long): SystemDownloadState? =
        manager.query(DownloadManager.Query().setFilterById(id))?.use { cursor ->
            if (!cursor.moveToFirst()) return null
            SystemDownloadState(
                status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)),
                downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
            )
        }

    /**
     * The plugin download cache of [downloadToCache]; developer options > clear plugin center cache empties it.
     * zh-CN: [downloadToCache] 的插件下载缓存; 开发者选项 > 清理插件中心缓存 会清空它.
     */
    internal fun downloadCacheDir(context: Context): File = File(context.cacheDir, "plugin_dl")

    private fun guessFileName(url: String): String {
        val last = url.substringAfterLast('/').substringBefore('?')
        require(last.isNotBlank()) { "Invalid url: $url" }
        return if (last.endsWith(".apk", ignoreCase = true)) last else "$last.apk"
    }

    private fun hostOf(url: String): String? = runCatching { url.toUri().host }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun describe(e: Throwable): String = e.javaClass.simpleName + (e.message?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")

    /**
     * The failure text with the details of feedback-680 T2: domain, HTTP status, bytes downloaded and automatic retries.
     * [multiline] puts each fact on its own line for a dialog; otherwise they join into one line for a summary.
     *
     * zh-CN: 带有 feedback-680 T2 细节的失败说明: 域名, HTTP 状态码, 已下载字节与自动重试次数. [multiline] 为对话框逐行排列, 否则连成一行用于汇总.
     */
    fun describeFailure(context: Context, failure: DownloadResult.Failure, multiline: Boolean): String {
        val details = failure.details ?: return failure.message
        val facts = buildList {
            details.host?.let { add(context.getString(R.string.text_download_failure_host, it)) }
            // A cut transfer still has the status of its response; an HTTP error already names it in the message.
            // zh-CN: 传输中断时仍有响应的状态码; HTTP 错误的说明里已经写明, 不再重复.
            details.httpStatus?.takeUnless { failure.message.contains("HTTP $it") }?.let {
                add(context.getString(R.string.text_download_failure_http_status, it))
            }
            if (details.downloadedBytes > 0 || details.totalBytes > 0) {
                val total = details.totalBytes.takeIf { it > 0 }?.let { Formatter.formatFileSize(context, it) } ?: context.getString(R.string.text_unknown)
                add(context.getString(R.string.text_download_failure_downloaded, Formatter.formatFileSize(context, details.downloadedBytes), total))
            }
            if (details.retries > 0) add(context.getString(R.string.text_download_failure_retries, details.retries))
        }
        return if (multiline) (listOf(failure.message, "") + facts).joinToString("\n").trimEnd()
        else (listOf(failure.message) + facts).joinToString(", ")
    }

    private enum class FailureDecision { RETRY, SYSTEM_DOWNLOAD_MANAGER, ABANDON }

    private suspend fun showFailureDialogAndAwaitDecision(
        context: Context,
        result: DownloadResult.Failure,
        url: String,
    ): FailureDecision = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            var resumed = false

            fun tryResume(value: FailureDecision) {
                if (resumed) return
                resumed = true
                if (cont.isActive) {
                    cont.resume(value) { _, _, _ -> }
                }
            }

            val message = describeFailure(context, result, multiline = true)
            MaterialDialog.Builder(context)
                .title(result.titleRes)
                .content(message)
                .items(alternativeDownloadLabels(context))
                .itemsCallback { d, _, which, _ ->
                    when (AlternativeDownload.entries.getOrNull(which)) {
                        AlternativeDownload.COPY_LINK -> copyDownloadLink(context, url, d)
                        AlternativeDownload.BROWSER -> {
                            d.dismiss()
                            IntentUtils.browse(context, url)
                            tryResume(FailureDecision.ABANDON)
                        }
                        AlternativeDownload.SYSTEM_DOWNLOAD_MANAGER -> {
                            d.dismiss()
                            tryResume(FailureDecision.SYSTEM_DOWNLOAD_MANAGER)
                        }
                        null -> Unit
                    }
                }
                .neutralText(R.string.text_copy_all)
                .neutralColorRes(R.color.dialog_button_hint)
                .onNeutral { d, _ ->
                    ClipboardUtils.setClip(context, "$message\n\n$url")
                    ViewUtils.showSnack(d.view, R.string.text_already_copied_to_clip, false)
                }
                .negativeText(R.string.dialog_button_abandon)
                .negativeColorRes(R.color.dialog_button_default)
                .onNegative { d, _ ->
                    d.dismiss()
                    tryResume(FailureDecision.ABANDON)
                }
                .positiveText(R.string.dialog_button_retry)
                .positiveColorRes(R.color.dialog_button_attraction)
                .onPositive { d, _ ->
                    d.dismiss()
                    tryResume(FailureDecision.RETRY)
                }
                .cancelable(false)
                .autoDismiss(false)
                .show()
        }
    }

    /**
     * The other ways to get a package when the built-in download failed (feedback-680 T2), in list order.
     * zh-CN: 内置下载失败后获取安装包的其他方式 (feedback-680 T2), 按列表顺序.
     */
    internal enum class AlternativeDownload { COPY_LINK, BROWSER, SYSTEM_DOWNLOAD_MANAGER }

    internal fun alternativeDownloadLabels(context: Context): List<String> = AlternativeDownload.entries.map {
        when (it) {
            AlternativeDownload.COPY_LINK -> context.getString(R.string.text_copy_download_link)
            AlternativeDownload.BROWSER -> context.getString(R.string.text_download_with_browser)
            AlternativeDownload.SYSTEM_DOWNLOAD_MANAGER -> context.getString(R.string.text_download_with_system_download_manager)
        }
    }

    internal fun copyDownloadLink(context: Context, url: String, dialog: MaterialDialog? = null) {
        ClipboardUtils.setClip(context, url)
        dialog?.let { ViewUtils.showSnack(it.view, R.string.text_already_copied_to_clip, false) }
            ?: ViewUtils.showToast(context, R.string.text_already_copied_to_clip)
    }

    private suspend fun showPackageProblemDialog(context: Context, reason: String) = withContext(Dispatchers.Main) {
        val message = reason + "\n\n" + context.getString(R.string.text_plugin_package_check_install_not_started)
        MaterialDialog.Builder(context)
            .title(R.string.text_plugin_package_check_failed)
            .content(message)
            .neutralText(R.string.text_copy_all)
            .neutralColorRes(R.color.dialog_button_hint)
            .onNeutral { d, _ ->
                ClipboardUtils.setClip(context, message)
                ViewUtils.showSnack(d.view, R.string.text_already_copied_to_clip, false)
            }
            .positiveText(R.string.dialog_button_dismiss)
            .positiveColorRes(R.color.dialog_button_default)
            .onPositive { d, _ -> d.dismiss() }
            .autoDismiss(false)
            .show()
    }

    /** What one download attempt observed, for the failure details. zh-CN: 一次下载尝试观察到的情况, 用于失败详情. */
    private class AttemptFacts(val url: String, var host: String?) {
        var httpStatus: Int? = null
        var downloaded = 0L
        var total = -1L

        fun failure(titleRes: Int, message: String, retryable: Boolean) = DownloadResult.Failure(
            titleRes, message,
            DownloadFailureDetails(url, host, httpStatus, downloaded, total),
            retryable,
        )
    }

    private data class HttpStatusException(val code: Int, override val message: String) : RuntimeException(message)

    private data class ChecksumMismatchException(val expected: String, val actual: String) : RuntimeException("sha256 mismatch")

    private data class SizeMismatchException(val expected: Long, val actual: Long) : RuntimeException("size mismatch")

    /**
     * Facts of a failed download for the failure dialog (feedback-680 T2). [host] is the final host after redirects.
     * zh-CN: 下载失败的细节, 用于失败对话框 (feedback-680 T2). [host] 为重定向后的最终域名.
     */
    data class DownloadFailureDetails(
        val url: String,
        val host: String?,
        val httpStatus: Int? = null,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = -1L,
        val retries: Int = 0,
    )

    sealed interface DownloadResult {
        data class Success(val uri: Uri, val length: Long, val sha256: String, val file: File? = null) : DownloadResult
        data class Failure(
            val titleRes: Int,
            val message: String,
            val details: DownloadFailureDetails? = null,
            val retryable: Boolean = false,
        ) : DownloadResult
        data object Cancelled : DownloadResult
    }

}
