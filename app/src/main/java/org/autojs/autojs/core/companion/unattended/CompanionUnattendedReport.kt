package org.autojs.autojs.core.companion.unattended

import org.autojs.autojs.core.companion.CompanionApplyResult
import org.autojs.autojs.core.companion.CompanionApplyResult.PluginOutcome
import org.autojs.autojs.core.companion.CompanionFileWriter
import org.autojs.autojs.ui.settings.transfer.SettingsTransferOutcome

/**
 * The result of an unattended apply as JSON (docs/dev/companion-unattended-contract-v1.md section 5, ROADMAP P6.3, R4):
 * one entry per plugin, permission, settings part and file, with states, codes, counts, ids, package names and the
 * relative paths of the pack's files, never a setting value, a password, a token or a message of an exception (a
 * message may quote a value). Pure JVM (R9).
 *
 * zh-CN: 无人值守应用的结果 JSON (契约文档第 5 节, ROADMAP P6.3, R4): 每个插件, 权限, 设置部分与文件各一项, 只含状态, 结果码, 计数, id, 包名与
 * 包内文件的相对路径, 从不包含设置值, 口令, 令牌或异常消息 (消息可能引用某个值). 纯 JVM (R9).
 */
object CompanionUnattendedReport {

    /** How the password file of the apply was used (T15). zh-CN: 本次应用的口令文件的使用情况 (T15). */
    enum class PasswordUse(val id: String) {
        /** No password file was given. zh-CN: 未提供口令文件. */
        NONE("none"),

        /**
         * The password opens the sealed parts of the archive, whether or not they were selected (P10.1).
         * zh-CN: 口令能打开归档中的加密部分, 与这些部分是否被勾选无关 (P10.1).
         */
        USED("used"),

        /** Nothing of the settings needs a password (or the settings were left out). zh-CN: 设置中没有需要口令的部分 (或未选设置). */
        UNUSED("unused"),
    }

    /**
     * What the unattended import chose and found, besides the import's own [outcome]: the [categories] and [plugins]
     * it selected, the sealed ones still [locked] / [lockedPlugins] (no or another password, D9), the requested
     * category ids it [ignored] (not in the archive or not selectable), the [password] use, whether "Undo last
     * import" can undo it now ([undoAvailable], T10), and the requested plugins it [ignoredPlugins] (Q38 B).
     * zh-CN: 无人值守导入的选择与发现 (导入自身的结果为 [outcome]): 勾选的分类 [categories] 与插件 [plugins], 仍锁定的加密分类 [locked] 与插件
     * [lockedPlugins] (没有口令或口令不对, D9), 被忽略的请求分类 [ignored] (归档中没有或不可勾选), 口令的使用情况, 现在能否 "撤销上次导入"
     * ([undoAvailable], T10), 以及被忽略的请求插件 [ignoredPlugins] (Q38 B).
     */
    data class SettingsDetails @JvmOverloads constructor(
        val categories: List<String>,
        val plugins: List<String>,
        val locked: List<String> = emptyList(),
        val lockedPlugins: List<String> = emptyList(),
        val ignored: List<String> = emptyList(),
        val leftOut: List<String> = emptyList(),
        val leftOutPlugins: List<String> = emptyList(),
        val password: PasswordUse = PasswordUse.NONE,
        val outcome: SettingsTransferOutcome? = null,
        val undoAvailable: Boolean = false,
        val ignoredPlugins: List<String> = emptyList(),
    )

    /**
     * The JSON of [result]: [notInstalled] are the plugins the plan wanted installed, which the unattended apply leaves
     * to adb (T33), [details] what the settings import chose, [welcomeMarked] whether the first welcome was marked done.
     * zh-CN: [result] 的 JSON: [notInstalled] 为计划要安装而无人值守应用交给 adb 的插件 (T33), [details] 为设置导入的选择, [welcomeMarked] 表示是否已
     * 把首次欢迎标记为完成.
     */
    @JvmStatic
    @JvmOverloads
    fun of(result: CompanionApplyResult, notInstalled: Set<String>, details: SettingsDetails?, welcomeMarked: Boolean = false): Map<String, Any?> = linkedMapOf(
        "clean" to (result.clean && notInstalled.isEmpty()),
        "retryable" to result.retryable,
        "cancelled" to result.cancelled,
        "plugins" to result.plugins.map { plugin(it, it.step.packageName in notInstalled) },
        "permissions" to permissions(result.permissions),
        "settings" to settings(result.settings, details),
        "files" to result.files.map(::file),
        "welcomeMarked" to welcomeMarked,
    )

    /** The outcome of a plugin: [PluginOutcome] by name, or `NOT_INSTALLED` (T33). zh-CN: 插件的结果: [PluginOutcome] 的名称, 或 `NOT_INSTALLED` (T33). */
    const val NOT_INSTALLED = "NOT_INSTALLED"

    private fun plugin(plugin: CompanionApplyResult.Plugin, notInstalled: Boolean): Map<String, Any?> = linkedMapOf(
        "packageName" to plugin.step.packageName,
        "action" to plugin.step.action.name,
        "reason" to plugin.step.reason.name,
        "outcome" to if (notInstalled && plugin.outcome == PluginOutcome.FAILED) NOT_INSTALLED else plugin.outcome.name,
        "packVersionCode" to plugin.step.packVersionCode,
        "installedVersionCode" to plugin.step.installedVersionCode,
        "ready" to plugin.ready,
        "enabled" to plugin.enabled,
        "replacement" to plugin.step.replacement,
    )

    private fun permissions(p: CompanionApplyResult.Permissions): Map<String, Any?> = linkedMapOf(
        "state" to p.state.name,
        "entries" to p.entries.map { linkedMapOf("id" to it.id, "before" to it.before, "after" to it.after) },
        "missing" to p.missing.map { it.id },
        "unsupported" to p.unsupported,
        "accessibility" to p.accessibility.name,
    )

    private fun settings(s: CompanionApplyResult.Settings, details: SettingsDetails?): Map<String, Any?> = linkedMapOf<String, Any?>(
        "state" to s.state.name,
    ).apply {
        if (details == null) return@apply
        put("categories", details.categories)
        put("plugins", details.plugins)
        put("locked", details.locked)
        put("lockedPlugins", details.lockedPlugins)
        put("ignoredCategories", details.ignored)
        put("ignoredPlugins", details.ignoredPlugins)
        put("leftOut", details.leftOut)
        put("leftOutPlugins", details.leftOutPlugins)
        put("password", details.password.id)
        put("imported", details.outcome?.let(::imported))
        put("undoAvailable", details.undoAvailable)
    }

    /**
     * What the import did, by counts and codes only (R4): the deployment items by kind and failure (their targets name
     * values: a directory, a font), the data categories by id and counts, the plugins by package name and counts.
     * zh-CN: 导入的结果, 只含计数与结果码 (R4): 部署项只给种类与失败原因 (其目标是某个值: 目录, 字体), 数据分类只给 id 与计数, 插件只给包名与计数.
     */
    @JvmStatic
    fun imported(o: SettingsTransferOutcome): Map<String, Any?> = linkedMapOf(
        "categories" to o.categories,
        "written" to o.written,
        "restored" to o.restored,
        "changed" to o.changed,
        "skips" to o.skips.entries.associateTo(LinkedHashMap()) { (reason, count) -> reason.name to count },
        "failedEffects" to o.failedEffects.map { it.name },
        "restartNeeded" to o.restartNeeded,
        "languageChanged" to o.languageChanged,
        "credentialsLocked" to o.credentialsLocked,
        "backupFailed" to (o.backupFailure != null),
        "deployments" to o.deployments.map { linkedMapOf("kind" to it.kind.name, "failure" to it.failure?.name) },
        "data" to o.data.map { linkedMapOf("id" to it.id, "entries" to it.entries, "added" to it.added, "failed" to (it.failure != null)) },
        "plugins" to o.plugins.map { linkedMapOf("packageName" to it.packageName, "written" to it.written, "skipped" to it.skipped, "failed" to (it.failure != null)) },
    )

    private fun file(f: CompanionFileWriter.Result): Map<String, Any?> = linkedMapOf(
        "path" to f.path,
        "outcome" to f.outcome.name,
        "failure" to f.failure?.name,
        "trashed" to (f.outcome == CompanionFileWriter.Outcome.OVERWRITTEN),
    )
}
