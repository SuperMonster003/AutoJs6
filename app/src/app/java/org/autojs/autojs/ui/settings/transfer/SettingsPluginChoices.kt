package org.autojs.autojs.ui.settings.transfer

import org.autojs.autojs.core.pref.archive.SettingsArchiveManifest
import org.autojs.autojs.core.pref.plugin.PluginSettingsCollector
import org.autojs.autojs.core.pref.plugin.PluginSettingsTransferIOException

/**
 * One plugin row of the category step (docs/settings/ROADMAP.md T26, P16.3 / P16.4), listed after the categories under
 * "Official plugins": the plugin [packageName], its application [label], the number of its [entries], whether its
 * document holds keys or tokens ([sensitive], D25) and whether it can be ticked ([state]). An export row that cannot be
 * ticked ([State.UNAVAILABLE]) gives the [failure] of its call; an import row of a plugin that has no settings provider
 * on this device now ([missing]) can be ticked, and the import offers to install or enable it (D29).
 *
 * zh-CN: 分类步骤中的一个插件行 (ROADMAP T26, P16.3 / P16.4), 列在各分类之后的 "官方插件" 分组下: 插件 [packageName], 应用
 * [label], 条目数 [entries], 文档是否含密钥或令牌 ([sensitive], D25), 以及能否勾选 ([state]). 导出时不可勾选的行
 * ([State.UNAVAILABLE]) 给出调用失败的原因 [failure]; 导入时本机当前没有设置提供方的插件 ([missing]) 仍可勾选, 导入时询问安装或启用
 * (D29).
 */
data class SettingsPluginChoice @JvmOverloads constructor(
    val packageName: String,
    val label: String,
    val entries: Int,
    val sensitive: Boolean = false,
    val state: State = State.SELECTABLE,
    val failure: PluginSettingsTransferIOException.Reason? = null,
    val missing: Boolean = false,
) {

    enum class State {
        SELECTABLE,

        /** The export call failed ([failure]): greyed out with its reason (T26). zh-CN: 导出调用失败: 灰显并注明原因 (T26). */
        UNAVAILABLE,

        /** Sealed for the key of another device without a password slot (D25 / D23). zh-CN: 以其他设备的密钥加密且没有口令槽. */
        LOCKED,

        /** Sealed for the key of another device with a password slot (P7.7). zh-CN: 以其他设备的密钥加密, 带口令槽. */
        PASSWORD,
    }

    val isSelectable: Boolean
        get() = state == State.SELECTABLE
}

/**
 * The plugin rows per wizard (T26): the export lists the plugins discovered now with what their `export` call gave
 * ([PluginSettingsCollector]), the import the plugins of the file with the entries its manifest counts. Rows are sorted
 * by label. Pure logic (R3).
 * zh-CN: 各向导的插件行 (T26): 导出列出当前发现的插件及其 `export` 调用的结果 ([PluginSettingsCollector]), 导入列出文件中的插件及其
 * manifest 记录的条目数. 行按 label 排序. 纯逻辑 (R3).
 */
object SettingsPluginChoices {

    private val ORDER = compareBy<SettingsPluginChoice, String>(String.CASE_INSENSITIVE_ORDER) { it.label }.thenBy { it.packageName }

    /** The rows of the export wizard: one per [results] of the collector. zh-CN: 导出向导的行, 收集器的每个结果一行. */
    @JvmStatic
    fun export(results: List<PluginSettingsCollector.Result>): List<SettingsPluginChoice> = results.map {
        when (it) {
            is PluginSettingsCollector.Collected -> SettingsPluginChoice(it.packageName, it.label, it.file.entries, it.file.sensitive)
            is PluginSettingsCollector.Failed -> SettingsPluginChoice(it.packageName, it.label, 0, state = SettingsPluginChoice.State.UNAVAILABLE, failure = it.reason)
        }
    }.sortedWith(ORDER)

    /**
     * The rows of the import wizard for [manifest]: [labels] are the labels of the plugins with a settings provider on
     * this device now (the others are [SettingsPluginChoice.missing] and show the name [names] gives, the package name
     * by default: P16.4 passes the installed label or the title of the plugin index), [locked] the sealed plugins this
     * device cannot open now, [password] those of them a password opens (P7.7).
     * zh-CN: 导入向导对 [manifest] 的行: [labels] 为本机当前有设置提供方的插件的 label (其他插件为 [SettingsPluginChoice.missing], 显示
     * [names] 给出的名称, 默认为包名: P16.4 传入已安装应用的 label 或插件索引中的标题), [locked] 为本机当前无法打开的加密插件, [password]
     * 为其中可以用口令打开的插件 (P7.7).
     */
    @JvmStatic
    @JvmOverloads
    fun import(
        manifest: SettingsArchiveManifest,
        labels: Map<String, String>,
        locked: Collection<String> = emptyList(),
        password: Collection<String> = emptyList(),
        names: (String) -> String = { it },
    ): List<SettingsPluginChoice> = manifest.plugins.distinctBy { it.id }.map {
        val state = when {
            it.id in locked && it.id in password -> SettingsPluginChoice.State.PASSWORD
            it.id in locked -> SettingsPluginChoice.State.LOCKED
            else -> SettingsPluginChoice.State.SELECTABLE
        }
        SettingsPluginChoice(it.id, labels[it.id] ?: names(it.id), it.entries, it.sensitive, state, missing = it.id !in labels)
    }.sortedWith(ORDER)
}

/**
 * The selection rules of the plugin rows (T26, D2 / D25, appendix C Q28 / Q57). A selection holds package names in row
 * order and only rows that can be ticked. Plugins start ticked, sensitive ones unticked (their D2 warning comes when
 * they are ticked). The export remembers the plugins the user unticked, as [EXCLUDED_PREFIX] entries in the list of
 * `MiscStateKeys.SETTINGS_EXPORT_CATEGORIES` (category ids never hold a dot, package names always do, and
 * `SettingsCategorySelection.normalize` drops them), so a plugin installed later starts ticked; sensitive plugins are
 * never remembered (Q57). Pure logic (R3).
 *
 * zh-CN: 插件行的勾选规则 (T26, D2 / D25, 附录 C Q28 / Q57). 勾选为按行顺序排列的包名, 只含可勾选的行. 插件默认勾选, sensitive
 * 插件默认不勾选 (勾选时弹 D2 警告). 导出记住用户取消勾选的插件, 以 [EXCLUDED_PREFIX] 条目写在
 * `MiscStateKeys.SETTINGS_EXPORT_CATEGORIES` 的列表中 (分类 id 不含点而包名必含点, `SettingsCategorySelection.normalize` 会去掉
 * 它们), 因此以后安装的插件默认勾选; sensitive 插件从不记住 (Q57). 纯逻辑 (R3).
 */
object SettingsPluginSelection {

    /** The prefix of a remembered unticked plugin. zh-CN: 记住的未勾选插件的前缀. */
    const val EXCLUDED_PREFIX = "-plugin:"

    /**
     * The plugins the export starts with: those that can be ticked, are not sensitive and were not unticked in the
     * [remembered] list.
     * zh-CN: 导出的初始勾选: 可勾选, 非 sensitive, 且未在 [remembered] 中记为取消勾选的插件.
     */
    @JvmStatic
    fun initial(choices: List<SettingsPluginChoice>, remembered: List<String>?): List<String> {
        val excluded = excluded(remembered)
        return choices.filter { it.isSelectable && !it.sensitive && it.packageName !in excluded }.map { it.packageName }
    }

    /**
     * The plugins the import starts with: those that can be ticked and are not sensitive (like `credentials`, sensitive
     * plugins are ticked by the user).
     * zh-CN: 导入的初始勾选: 可勾选且非 sensitive 的插件 (与 `credentials` 一样, sensitive 插件由用户勾选).
     */
    @JvmStatic
    fun importSelection(choices: List<SettingsPluginChoice>): List<String> =
        choices.filter { it.isSelectable && !it.sensitive }.map { it.packageName }

    /** [packages] in row order, without rows that cannot be ticked and duplicates. zh-CN: 按行顺序整理, 去掉不可勾选与重复的包名. */
    @JvmStatic
    fun normalize(packages: Collection<String>, choices: List<SettingsPluginChoice>): List<String> =
        choices.filter { it.isSelectable && it.packageName in packages }.map { it.packageName }.distinct()

    @JvmStatic
    fun all(choices: List<SettingsPluginChoice>): List<String> = normalize(choices.map { it.packageName }, choices)

    @JvmStatic
    fun inverted(current: Collection<String>, choices: List<SettingsPluginChoice>): List<String> =
        choices.filter { it.isSelectable && it.packageName !in current }.map { it.packageName }

    /** [packageName] added to or removed from [current]. zh-CN: 在 [current] 中加入或去掉 [packageName]. */
    @JvmStatic
    fun toggled(current: Collection<String>, packageName: String, choices: List<SettingsPluginChoice>): List<String> =
        normalize(if (packageName in current) current - packageName else current + packageName, choices)

    /** The sensitive plugins [next] ticks that [current] does not (D2). zh-CN: [next] 勾选而 [current] 未勾选的 sensitive 插件 (D2). */
    @JvmStatic
    fun addsSensitive(current: Collection<String>, next: Collection<String>, choices: List<SettingsPluginChoice>): List<String> =
        choices.filter { it.sensitive && it.packageName in next && it.packageName !in current }.map { it.packageName }

    /** The sensitive plugins of [selected], whose files are sealed (D25). zh-CN: [selected] 中的 sensitive 插件, 其文件加密 (D25). */
    @JvmStatic
    fun sensitive(selected: Collection<String>, choices: List<SettingsPluginChoice>): List<String> =
        choices.filter { it.sensitive && it.packageName in selected }.map { it.packageName }

    /** The plugins [remembered] holds as unticked. zh-CN: [remembered] 中记为取消勾选的插件. */
    @JvmStatic
    fun excluded(remembered: List<String>?): Set<String> =
        remembered.orEmpty().filter { it.startsWith(EXCLUDED_PREFIX) }.map { it.removePrefix(EXCLUDED_PREFIX) }.filter { it.isNotEmpty() }.toSet()

    /**
     * What "Next" of the export remembers (Q28 / Q57): the categories of [categories] without `credentials`, then the
     * unticked plugins: the rows that can be ticked, are not sensitive and are not in [plugins], and the plugins
     * [previous] remembered as unticked that have no such row now (unavailable or not discovered this time), so their
     * choice is kept. Without plugin rows ([choices] null, not loaded) the earlier plugin choices stay as they were.
     * zh-CN: 导出的 "下一步" 记住的内容 (Q28 / Q57): [categories] 中除 `credentials` 外的分类, 然后是取消勾选的插件: 可勾选, 非
     * sensitive 且不在 [plugins] 中的行, 以及 [previous] 记为取消勾选而本次没有这样一行的插件 (本次不可用或未被发现), 其选择予以保留.
     * 没有插件行 ([choices] 为 null, 尚未加载) 时保留之前的插件选择.
     */
    @JvmStatic
    fun toRemember(categories: List<String>, plugins: Collection<String>, choices: List<SettingsPluginChoice>?, previous: List<String>?): List<String> {
        val earlier = excluded(previous)
        val excluded = if (choices == null) {
            earlier.toList()
        } else {
            val listed = choices.filter { it.isSelectable && !it.sensitive }.map { it.packageName }.toSet()
            val sensitive = choices.filter { it.sensitive }.map { it.packageName }.toSet()
            earlier.filter { it !in listed && it !in sensitive } + listed.filter { it !in plugins }
        }
        return SettingsCategorySelection.toRemember(categories) + excluded.distinct().sorted().map { EXCLUDED_PREFIX + it }
    }
}
