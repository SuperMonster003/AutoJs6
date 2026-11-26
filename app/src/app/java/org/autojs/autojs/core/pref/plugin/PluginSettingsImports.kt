package org.autojs.autojs.core.pref.plugin

import org.autojs.autojs.core.pref.PluginSettingsProvider
import org.autojs.autojs.core.pref.archive.ImportPlan.SkipReason
import org.autojs.autojs.core.pref.archive.SettingsArchiveException
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract

/**
 * Hands plugin settings documents to their plugins (docs/settings/ROADMAP.md P16.4 / P16.5, D29 / D32, T29): the
 * plugins of an import plan (`ImportPlan.plugins`), of a deployment that just enabled a plugin, or of an undo, one after
 * another. Each document is read, checked again like the planner checks it ([PluginSettingsEnvelope]: a document read
 * anew after a deployment was not checked before), and imported by the provider of its plugin; each plugin gives one
 * [Result] in the order of the packages, and a failed plugin never stops the others. A plugin whose `backup` call failed
 * before the import is not imported ([notBackedUp], T29: the undo could not hand its settings back). The calls block on
 * other processes: callers run [run] off the main thread. Values are never logged (R6). Pure JVM (R3).
 *
 * zh-CN: 把插件设置文档交给各自的插件 (ROADMAP P16.4 / P16.5, D29 / D32, T29): 导入计划中的插件 (`ImportPlan.plugins`), 部署项刚启用的
 * 插件, 或撤销交还的插件, 逐个进行. 每个文档读出后再按计划的方式校验一次 ([PluginSettingsEnvelope]: 部署之后重新读取的文档此前未经
 * 校验), 再由其插件的提供方导入; 每个插件按包名顺序给出一个 [Result], 单个插件失败不影响其他插件. 导入前 `backup` 调用失败的插件不导入
 * ([notBackedUp], T29: 撤销无法交还其设置). 调用会阻塞于其他进程, 调用方在主线程之外调用 [run]. 不记录任何值 (R6). 纯 JVM (R3).
 */
object PluginSettingsImports {

    /** What one plugin did with its document; [label] is the name the result page shows. zh-CN: 单个插件的结果. */
    sealed interface Result {
        val packageName: String
        val label: String
    }

    /**
     * The plugin imported its document: [written] entries written, [skipped] left out, and whether some of them take
     * effect after the plugin restarts ([restartNeeded], D32).
     * zh-CN: 插件导入了文档: 写入 [written] 项, 跳过 [skipped] 项, 以及是否有设置需要插件重启后生效 ([restartNeeded], D32).
     */
    data class Imported(
        override val packageName: String,
        override val label: String,
        val written: Int,
        val skipped: Int,
        val restartNeeded: Boolean = false,
    ) : Result

    /**
     * The plugin did not import its document: [code] is that of [PluginSettingsTransferIOException] or of the contract
     * (`INVALID_PAYLOAD` / `NEWER_FORMAT` for a document the host refuses, `FAILED` for any other failure); [notBackedUp]
     * when it was not called because its `backup` call failed (T29).
     * zh-CN: 插件未导入文档: [code] 为 [PluginSettingsTransferIOException] 或契约的错误码 (宿主拒绝的文档为 `INVALID_PAYLOAD` /
     * `NEWER_FORMAT`, 其他失败为 `FAILED`); 因 `backup` 调用失败而未调用时 [notBackedUp] 为 true (T29).
     */
    data class Failed @JvmOverloads constructor(
        override val packageName: String,
        override val label: String,
        val code: String,
        val detail: String? = null,
        val notBackedUp: Boolean = false,
    ) : Result {
        val reason: PluginSettingsTransferIOException.Reason
            get() = PluginSettingsTransferIOException.reasonOf(code)
    }

    /**
     * Imports the documents of [packages] (each once, in order): [provider] gives the settings provider of a package
     * (null: no provider on this device now, `UNAVAILABLE`), [documents] its document (the archive reader's `plugin`);
     * a package of [notBackedUp] (its failed `backup` call, T29) is not imported and keeps the code of that call;
     * [purpose] is `import`, or `undo` for "Undo last import" (appendix C Q70). When the calling thread is interrupted,
     * the plugins not done yet fail with `INTERRUPTED` and the interrupt flag stays set.
     * zh-CN: 逐个导入 [packages] 的文档 (每个包名一次, 顺序不变): [provider] 给出包名的设置提供方 (null 表示本机当前没有提供方, 计
     * `UNAVAILABLE`), [documents] 给出其文档 (归档读取方的 `plugin`); [notBackedUp] 中的包名 (`backup` 调用失败, T29) 不导入, 沿用该调用的
     * 错误码; [purpose] 为 `import`, "撤销上次导入" 时为 `undo` (附录 C Q70). 调用线程被中断时, 尚未完成的插件以 `INTERRUPTED` 失败,
     * 中断标记保持.
     */
    @JvmStatic
    @JvmOverloads
    fun run(
        packages: List<String>,
        provider: (String) -> PluginSettingsProvider?,
        documents: (String) -> String,
        notBackedUp: Map<String, PluginSettingsCollector.Failed> = emptyMap(),
        purpose: String = Contract.PURPOSE_IMPORT,
    ): List<Result> = packages.distinct().map { packageName ->
        notBackedUp[packageName]?.let { return@map Failed(packageName, it.label, it.code, it.detail, notBackedUp = true) }
        if (Thread.currentThread().isInterrupted) return@map Failed(packageName, packageName, PluginSettingsTransferIOException.INTERRUPTED)
        val target = provider(packageName) ?: return@map Failed(packageName, packageName, PluginSettingsTransferIOException.UNAVAILABLE, "no settings provider")
        import(target, documents, purpose)
    }

    /** The result of [provider] importing its document of [documents]. zh-CN: [provider] 导入 [documents] 中其文档的结果. */
    private fun import(provider: PluginSettingsProvider, documents: (String) -> String, purpose: String): Result {
        val packageName = provider.packageName
        val label = PluginSettingsCollector.labelOf(provider)
        val text = try {
            documents(packageName)
        } catch (e: SettingsArchiveException) {
            return Failed(packageName, label, Contract.ERROR_INVALID_PAYLOAD, e.reason.name)
        }
        PluginSettingsEnvelope.check(packageName, text)?.let { rejection ->
            val code = if (rejection.reason == SkipReason.NEWER_FORMAT) Contract.ERROR_NEWER_FORMAT else Contract.ERROR_INVALID_PAYLOAD
            return Failed(packageName, label, code, rejection.detail)
        }
        return try {
            val imported = provider.importSettings(text, purpose)
            Imported(packageName, label, imported.written, imported.skipped, imported.restartNeeded)
        } catch (e: PluginSettingsTransferIOException) {
            if (e.code == PluginSettingsTransferIOException.INTERRUPTED) Thread.currentThread().interrupt()
            Failed(packageName, label, e.code, e.message)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            Failed(packageName, label, PluginSettingsTransferIOException.INTERRUPTED, e.toString())
        } catch (e: Exception) {
            Failed(packageName, label, Contract.ERROR_FAILED, e.toString())
        }
    }

    /** The plugins that imported their documents, in order. zh-CN: 导入成功的插件, 顺序不变. */
    @JvmStatic
    fun imported(results: List<Result>): List<Imported> = results.filterIsInstance<Imported>()
}
