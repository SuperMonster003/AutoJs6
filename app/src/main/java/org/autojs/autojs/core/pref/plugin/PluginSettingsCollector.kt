package org.autojs.autojs.core.pref.plugin

import org.autojs.autojs.core.pref.PluginSettingsProvider
import org.autojs.autojs.core.pref.archive.SettingsArchiveWriter
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicInteger

/**
 * Collects the settings of plugins for a settings archive (docs/settings/ROADMAP.md D30, T23 / T26 / T29): every
 * provider exports with the given purpose (`export` for the export wizard and the script API, `backup` for the
 * internal backup before an import and the periodic backup), several at a time, and each one gives one [Result] in the
 * order of the providers: the [SettingsArchiveWriter.PluginFile] to write ([Collected]) or the code of its failure
 * ([Failed]). A failed plugin never stops the others. The calls block on other processes: callers run [collect] off
 * the main thread. Values are never logged (R6).
 *
 * zh-CN: 为设置归档收集插件设置 (ROADMAP D30, T23 / T26 / T29): 每个提供方以给定用途导出 (导出向导与脚本 API 用 `export`, 导入前
 * 内部备份与周期备份用 `backup`), 同时进行若干个, 每个提供方按其顺序给出一个 [Result]: 要写入的 [SettingsArchiveWriter.PluginFile]
 * ([Collected]) 或失败码 ([Failed]). 单个插件失败不影响其他插件. 调用会阻塞于其他进程, 调用方在主线程之外调用 [collect]. 不记录任何值
 * (R6).
 */
object PluginSettingsCollector {

    /** At most this many plugins are called at a time. zh-CN: 同时调用的插件数上限. */
    const val MAX_PARALLELISM = 4

    /** What one plugin gave: [label] is the name the wizards show. zh-CN: 单个插件的结果, [label] 为向导显示的名称. */
    sealed interface Result {
        val packageName: String
        val label: String
    }

    /** The document of the plugin, ready to be written. zh-CN: 插件的文档, 可直接写入. */
    data class Collected(override val packageName: String, override val label: String, val file: SettingsArchiveWriter.PluginFile) : Result

    /**
     * The plugin gave no document: [code] is that of [PluginSettingsTransferIOException] (`FAILED` for any other
     * failure); [reason] is one of the four kinds the wizards show (T26).
     * zh-CN: 插件没有给出文档: [code] 为 [PluginSettingsTransferIOException] 的错误码 (其他失败为 `FAILED`); [reason] 为向导显示的四种原因之一 (T26).
     */
    data class Failed(override val packageName: String, override val label: String, val code: String, val detail: String? = null) : Result {
        val reason: PluginSettingsTransferIOException.Reason
            get() = PluginSettingsTransferIOException.reasonOf(code)
    }

    /**
     * The results of [providers] (each package once, the first provider of it) exported for [purpose], in their order;
     * at most [parallelism] calls at a time. When the calling thread is interrupted, the plugins not done yet fail with
     * `INTERRUPTED` and the interrupt flag stays set.
     * zh-CN: [providers] (每个包名只取第一个提供方) 以 [purpose] 导出的结果, 顺序不变; 同时最多 [parallelism] 个调用. 调用线程被中断时,
     * 尚未完成的插件以 `INTERRUPTED` 失败, 中断标记保持.
     */
    @JvmStatic
    @JvmOverloads
    fun collect(providers: List<PluginSettingsProvider>, purpose: String, parallelism: Int = MAX_PARALLELISM): List<Result> {
        require(purpose == Contract.PURPOSE_EXPORT || purpose == Contract.PURPOSE_BACKUP) { "Unknown purpose: $purpose" }
        require(parallelism > 0) { "parallelism must be positive" }
        val unique = providers.distinctBy { it.packageName }
        if (unique.size <= 1 || parallelism == 1) return unique.map { collect(it, purpose) }
        val counter = AtomicInteger()
        val executor = Executors.newFixedThreadPool(minOf(parallelism, unique.size)) { runnable ->
            Thread(runnable, "PluginSettingsCollector-${counter.incrementAndGet()}").apply { isDaemon = true }
        }
        try {
            val futures: List<Future<Result>> = unique.map { provider -> executor.submit(Callable { collect(provider, purpose) }) }
            var interrupted = false
            val results = unique.mapIndexed { index, provider ->
                val future = futures[index]
                if (interrupted) {
                    future.cancel(true)
                    return@mapIndexed failed(provider, PluginSettingsTransferIOException.INTERRUPTED, null)
                }
                try {
                    future.get()
                } catch (_: InterruptedException) {
                    interrupted = true
                    future.cancel(true)
                    failed(provider, PluginSettingsTransferIOException.INTERRUPTED, null)
                } catch (e: ExecutionException) {
                    failed(provider, Contract.ERROR_FAILED, (e.cause ?: e).toString())
                }
            }
            if (interrupted) Thread.currentThread().interrupt()
            return results
        } finally {
            executor.shutdownNow()
        }
    }

    /**
     * The result of [provider] exported for [purpose]. A document the archive cannot hold (an invalid package name or
     * count) fails with `FAILED` as well.
     * zh-CN: [provider] 以 [purpose] 导出的结果. 归档无法保存的文档 (包名或计数无效) 同样以 `FAILED` 失败.
     */
    @JvmStatic
    fun collect(provider: PluginSettingsProvider, purpose: String): Result {
        val packageName = provider.packageName
        val label = labelOf(provider)
        return try {
            val exported = provider.exportSettings(purpose)
            Collected(packageName, label, SettingsArchiveWriter.PluginFile(packageName, exported.entries, exported.text, exported.sensitive))
        } catch (e: PluginSettingsTransferIOException) {
            Failed(packageName, label, e.code, e.message)
        } catch (e: Exception) {
            Failed(packageName, label, Contract.ERROR_FAILED, e.toString())
        }
    }

    /** The files of the collected plugins, in order. zh-CN: 收集成功的插件文件, 顺序不变. */
    @JvmStatic
    fun files(results: List<Result>): List<SettingsArchiveWriter.PluginFile> = results.filterIsInstance<Collected>().map { it.file }

    /** The failed plugins, in order. zh-CN: 失败的插件, 顺序不变. */
    @JvmStatic
    fun failures(results: List<Result>): List<Failed> = results.filterIsInstance<Failed>()

    /** The application label of [provider], its package name when it has none. zh-CN: [provider] 的应用 label, 没有时为包名. */
    @JvmStatic
    fun labelOf(provider: PluginSettingsProvider): String =
        runCatching { provider.label }.getOrNull()?.takeIf { it.isNotBlank() } ?: provider.packageName

    private fun failed(provider: PluginSettingsProvider, code: String, detail: String?) = Failed(provider.packageName, labelOf(provider), code, detail)
}
