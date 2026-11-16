package org.autojs.autojs.core.plugin.center.wizard

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.center.PluginInstalledFacts
import org.autojs.autojs.core.plugin.center.PluginPackageExpectation
import org.autojs.autojs.core.plugin.center.PluginPackageProblem
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The steps of the batch installer that need no Android framework, so they are unit tested (companion P3.5, R9): getting
 * and checking the package of a [PluginInstallSource.Local], and the cache a run needs.
 *
 * zh-CN: 批量安装器中不依赖 Android 框架的步骤, 以便单元测试 (companion P3.5, R9): 取得并检查 [PluginInstallSource.Local] 的安装包,
 * 以及一次运行所需的缓存.
 */
internal object PluginInstallSteps {

    /** Kept free on top of the packages (feedback-680). zh-CN: 安装包之外保留的空间. */
    const val CACHE_RESERVE_BYTES = 128L * 1024L * 1024L

    private const val PROGRESS_INTERVAL_MILLIS = 80L

    /** What getting a local package ended with. zh-CN: 取得本地安装包的结果. */
    sealed interface Acquired {
        /** The package passed every check and may go to an installer. zh-CN: 安装包通过全部检查, 可以交给安装器. */
        data class Ready(val file: File) : Acquired

        /** The provider threw or returned no file; [message] is the message of the exception, if any. zh-CN: 提供方抛出异常或未返回文件. */
        data class ProviderFailed(val message: String?) : Acquired

        /** The SHA-256 of the file is not the expected one (lower case hex). zh-CN: 文件的 SHA-256 与预期不符 (小写十六进制). */
        data class HashMismatch(val expected: String, val actual: String) : Acquired

        /** The package check refused the package, for example [PluginPackageProblem.UnofficialSigner] (T6, R3). zh-CN: 安装包检查拒绝了它. */
        data class Refused(val problem: PluginPackageProblem) : Acquired

        /** The run was stopped. zh-CN: 运行已停止. */
        data object Cancelled : Acquired
    }

    /**
     * Asks [source] for the package of [target] at [file], then checks the SHA-256 of the result against the source and
     * runs [verify] with the expectation of [target], which requires the official certificate (T6, D4). The file is
     * deleted unless the result is [Acquired.Ready]. [onVerifying] reports the hashing; [onProgress] is handed to the
     * provider. A cancellation of the calling coroutine is rethrown after the file is deleted.
     *
     * zh-CN: 向 [source] 请求 [target] 的安装包 (写到 [file]), 然后按来源校验结果的 SHA-256, 并以 [target] 的预期 (要求官方证书, T6, D4)
     * 执行 [verify]. 结果不是 [Acquired.Ready] 时删除文件. [onVerifying] 报告哈希计算进度; [onProgress] 交给提供方. 调用方协程被取消时
     * 删除文件后重新抛出.
     */
    suspend fun acquireLocal(
        target: PluginInstallTarget,
        source: PluginInstallSource.Local,
        file: File,
        cancelFlag: AtomicBoolean,
        onProgress: (done: Long, total: Long) -> Unit,
        onVerifying: suspend (checked: Long, total: Long) -> Unit,
        verify: suspend (File, PluginPackageExpectation) -> PluginPackageProblem?,
    ): Acquired {
        var provided: File? = null
        var ready = false
        try {
            provided = try {
                source.provide(PluginInstallSource.LocalRequest(target.packageName, file, cancelFlag::get, onProgress))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                return if (cancelFlag.get()) Acquired.Cancelled else Acquired.ProviderFailed(e.message?.takeIf { it.isNotBlank() })
            }
            if (cancelFlag.get()) return Acquired.Cancelled
            if (!provided.isFile) return Acquired.ProviderFailed(null)
            source.sha256?.takeIf { it.isNotBlank() }?.let { expected ->
                val actual = sha256(provided, cancelFlag, onVerifying) ?: return Acquired.Cancelled
                if (!actual.equals(expected, ignoreCase = true)) return Acquired.HashMismatch(expected.lowercase(), actual)
            }
            verify(provided, target.expectation)?.let { return Acquired.Refused(it) }
            if (cancelFlag.get()) return Acquired.Cancelled
            ready = true
            return Acquired.Ready(provided)
        } finally {
            if (!ready) {
                provided?.delete()
                file.delete()
            }
        }
    }

    /**
     * SHA-256 of [file] in lower case hex, or null when [cancelFlag] was set meanwhile; [onVerifying] gets the bytes read
     * at most every 80 ms and once at the end.
     * zh-CN: [file] 的 SHA-256 (小写十六进制); 期间 [cancelFlag] 被置位时为 null. [onVerifying] 最多每 80 ms 报告一次已读字节, 结束时再报告一次.
     */
    suspend fun sha256(file: File, cancelFlag: AtomicBoolean, onVerifying: suspend (checked: Long, total: Long) -> Unit): String? =
        withContext(Dispatchers.IO) {
            val digest = MessageDigest.getInstance("SHA-256")
            val total = file.length()
            var checked = 0L
            var reported = 0L
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    if (cancelFlag.get()) return@withContext null
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                    checked += n
                    val now = System.nanoTime() / 1_000_000L
                    if (now - reported >= PROGRESS_INTERVAL_MILLIS) {
                        reported = now
                        onVerifying(checked, total)
                    }
                }
            }
            onVerifying(checked, total)
            digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
        }

    /**
     * The cache a run needs for packages of [sizes] when at most [packagesInCache] of them are in the cache at once: the
     * largest that can be there together, one more copy of the largest (the installer stages it) and a reserve. The
     * plugin install wizard has no limit, so it needs the sum of all of them.
     * zh-CN: 缓存中最多同时有 [packagesInCache] 个安装包时, [sizes] 这些安装包所需的缓存: 可能同时存在的最大几个之和, 再加最大者的一份副本
     * (安装器会暂存一份) 与保留空间. 插件安装向导不限个数, 因此需要全部之和.
     */
    fun requiredCacheBytes(sizes: List<Long>, packagesInCache: Int): Long {
        if (sizes.isEmpty()) return 0L
        return sizes.sortedDescending().take(packagesInCache.coerceAtLeast(1)).sum() + sizes.max() + CACHE_RESERVE_BYTES
    }

    /**
     * Whether the cancelled installation of [target] landed anyway: "Stop installing" stops the wait for the result, so
     * when it comes while the installation is finishing, the package is on the device although its wait was cancelled.
     * It counts as installed when [installed], read after the stop, carries an official certificate and is at least at the
     * version of the target; a target without a known version stays cancelled (companion Q21 B).
     * zh-CN: [target] 被取消的安装是否仍已装上: "停止安装" 取消的是对安装结果的等待, 恰在安装收尾时按下, 安装包已在设备上而等待被取消.
     * 停止后读取的 [installed] 带官方证书且不低于目标版本时记为已安装; 目标版本未知时仍记为已取消 (companion Q21 B).
     */
    fun installedDespiteCancel(
        target: PluginInstallTarget,
        installed: PluginInstalledFacts?,
        officialSignerSha256: Set<String> = PluginTrustManager.OFFICIAL_SHA_256,
    ): Boolean {
        val version = target.versionCode ?: return false
        if (installed == null) return false
        return installed.signerSha256.any { it in officialSignerSha256 } && installed.versionCode >= version
    }
}
