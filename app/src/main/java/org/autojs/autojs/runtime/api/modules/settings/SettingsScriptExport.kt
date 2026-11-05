package org.autojs.autojs.runtime.api.modules.settings

import org.autojs.autojs.core.pref.PluginSettingsProvider
import org.autojs.autojs.core.pref.SettingCategory
import org.autojs.autojs.core.pref.archive.SettingsArchive
import org.autojs.autojs.core.pref.archive.SettingsArchiveManifest
import org.autojs.autojs.core.pref.archive.SettingsArchiveWriter
import org.autojs.autojs.core.pref.archive.SettingsAutoBackup
import org.autojs.autojs.core.pref.archive.SettingsSnapshot
import org.autojs.autojs.core.pref.plugin.PluginSettingsTransferIOException
import org.autojs.autojs.ui.settings.transfer.SettingsExporter
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.Wrapper
import java.io.File
import java.io.IOException
import java.time.ZoneId

/**
 * The pure part of `settings.export(path?, categories?)` and `settings.categories()` (docs/settings/ROADMAP.md D12 / T15,
 * P12.1): the arguments, the file to write and the archive, written as the export wizard writes it
 * ([SettingsExporter.write], P6.4) so that it is the archive of appendix B. Scripts never export `credentials` (T15 /
 * R6): a request for it is reported in [Selection.skipped], and the archive holds no sealed file. A data category
 * without entries is left out as the wizard and the automatic backups leave it out ([SkipReason.EMPTY]). The settings
 * of an official plugin are the category `plugin:<package name>` (D30 / T28, P17.2): listed by [pluginCategories],
 * exported by [exportPlugins] only when requested, left out when sensitive or unavailable. Pure JVM (R3): the snapshot,
 * the data files, the plugin providers, the host and the clock come from [Settings].
 *
 * zh-CN: `settings.export(path?, categories?)` 与 `settings.categories()` 的纯逻辑部分 (ROADMAP D12 / T15, P12.1): 参数, 写入的文件与
 * 归档; 归档与导出向导 ([SettingsExporter.write], P6.4) 的写法相同, 即附录 B 的格式. 脚本不导出 `credentials` (T15 / R6): 请求它时记入
 * [Selection.skipped], 归档中没有加密文件. 没有条目的数据分类与向导和自动备份一样略去 ([SkipReason.EMPTY]). 官方插件的设置是分类
 * `plugin:<包名>` (D30 / T28, P17.2): 由 [pluginCategories] 列出, 只在请求时由 [exportPlugins] 导出, 敏感或不可用时略去. 纯 JVM (R3):
 * 快照, 数据文件, 插件提供方, 宿主与时钟由 [Settings] 提供.
 */
internal object SettingsScriptExport {

    /** Why a requested category is not in the archive. zh-CN: 请求的分类没有写入归档的原因. */
    enum class SkipReason(val label: String) {

        /**
         * `credentials` (T15 / R6), or a plugin whose settings are sensitive (T28): never exported by scripts.
         * zh-CN: `credentials`, 或设置为敏感的插件 (T28): 脚本从不导出.
         */
        SENSITIVE("sensitive"),

        /** A data category without entries now. zh-CN: 当前没有条目的数据分类. */
        EMPTY("empty"),

        /**
         * A plugin that is not discovered (not installed, not enabled, not official or without a provider) or whose
         * export failed (T28). zh-CN: 未发现的插件 (未安装, 未启用, 非官方或没有提供方), 或导出失败的插件 (T28).
         */
        UNAVAILABLE("unavailable"),
    }

    data class Skip(val id: String, val reason: SkipReason)

    /**
     * The categories to write, in page order, those requested but left out, and the package names of the plugins
     * requested as `plugin:<package name>` (T28), each once, sorted.
     * zh-CN: 要写入的分类 (页面顺序), 请求了但略去的分类, 以及以 `plugin:<包名>` 请求的插件包名 (T28, 去重, 排序).
     */
    data class Selection @JvmOverloads constructor(
        val categories: List<SettingCategory>,
        val skipped: List<Skip>,
        val plugins: List<String> = emptyList(),
    )

    /**
     * The settings of the requested plugins (T28): the [files] to write and the plugins left out, as `plugin:<package
     * name>` with [SkipReason.SENSITIVE] or [SkipReason.UNAVAILABLE].
     * zh-CN: 请求的插件的设置 (T28): 要写入的 [files], 以及略去的插件 (`plugin:<包名>`, 原因为 [SkipReason.SENSITIVE] 或
     * [SkipReason.UNAVAILABLE]).
     */
    data class PluginExports @JvmOverloads constructor(
        val files: List<SettingsArchiveWriter.PluginFile>,
        val skipped: List<Skip>,
        val errors: Map<String, String> = emptyMap(),
    ) {
        companion object {
            @JvmField
            val NONE = PluginExports(emptyList(), emptyList())
        }
    }

    /**
     * A plugin item of `settings.categories()` (T28): [entries] and [sensitive] as its provider exported them now, or 0
     * and false with the [reason] when that failed ([available] false).
     * zh-CN: `settings.categories()` 的插件项 (T28): [entries] 与 [sensitive] 取自其提供方当前的导出; 导出失败时为 0 与 false, 并给出
     * [reason] ([available] 为 false).
     */
    data class PluginCategory(
        val packageName: String,
        val label: String,
        val entries: Int,
        val sensitive: Boolean,
        val error: String?,
    ) {
        val id: String
            get() = pluginId(packageName)

        val available: Boolean
            get() = error == null

        /** Why the plugin is unavailable (T26), null when it is available. zh-CN: 插件不可用的原因 (T26), 可用时为 null. */
        val reason: PluginSettingsTransferIOException.Reason?
            get() = error?.let(PluginSettingsTransferIOException::reasonOf)
    }

    /**
     * What was written: [categories] are the ids in the archive (settings and data, page order), [entries] their entries,
     * [unexportable] the stored values that have no type tag (as the done page of the wizard counts them).
     * zh-CN: 写入结果: [categories] 为归档中的分类 id (设置与数据, 页面顺序), [entries] 为其条目数, [unexportable] 为没有类型标签的
     * 存储值个数 (与向导完成页的计数相同).
     */
    data class Result(val file: File, val categories: List<String>, val entries: Int, val unexportable: Int, val skipped: List<Skip>)

    /**
     * The categories exported when the script names none: those selected by default in the export wizard (appendix A.1),
     * data categories included; never `credentials`, `developer` nor `other`.
     * zh-CN: 脚本未指定分类时导出的分类: 导出向导默认勾选的分类 (附录 A.1), 含数据分类; 不含 `credentials`, `developer` 与 `other`.
     */
    @JvmField
    val DEFAULT_CATEGORIES: List<SettingCategory> = SettingCategory.ALL.filter { it.defaultSelected }

    /**
     * The path of the script argument [value]: null when nullish (the default directory), else a string that is not
     * blank; anything else is an [IllegalArgumentException]. It is resolved against the script's directory by the caller.
     * zh-CN: 脚本参数 [value] 中的路径: null / undefined 时为 null (默认目录), 否则为非空白字符串; 其他值抛 [IllegalArgumentException].
     * 由调用方按脚本所在目录解析.
     */
    @JvmStatic
    fun pathOf(value: Any?): String? {
        val raw = unwrap(value)
        if (isNullish(raw)) return null
        val path = (raw as? CharSequence)?.toString() ?: throw IllegalArgumentException("settings.export: path must be a string")
        require(path.isNotBlank()) { "settings.export: path cannot be blank" }
        return path
    }

    /**
     * The category ids of the script argument [value]: null when nullish (the default categories), a string as one id,
     * an array (or a Java list or array) of strings as given. Anything else, a non-string element or an empty array is
     * an [IllegalArgumentException].
     * zh-CN: 脚本参数 [value] 中的分类 id: null / undefined 时为 null (默认分类), 字符串为一个 id, 字符串数组 (或 Java 列表, 数组) 按原样.
     * 其他值, 非字符串元素或空数组抛 [IllegalArgumentException].
     */
    @JvmStatic
    fun categoryIds(value: Any?): List<String>? {
        val raw = unwrap(value)
        if (isNullish(raw)) return null
        val elements: List<Any?> = when (raw) {
            is CharSequence -> return listOf(raw.toString())
            is NativeArray -> raw.toList()
            is List<*> -> raw
            is Array<*> -> raw.toList()
            else -> throw IllegalArgumentException("settings.export: categories must be a string or an array of strings")
        }
        require(elements.isNotEmpty()) { "settings.export: categories cannot be an empty array" }
        return elements.mapIndexed { index, element ->
            unwrap(element) as? CharSequence ?: throw IllegalArgumentException("settings.export: categories[$index] must be a string")
        }.map { it.toString() }
    }

    /** The category id of the plugin [packageName] (T28): `plugin:<package name>`. zh-CN: 插件 [packageName] 的分类 id (T28). */
    @JvmStatic
    fun pluginId(packageName: String): String = PLUGIN_PREFIX + packageName

    /**
     * The package name of the plugin category [id] (`plugin:<package name>`, T28), or null when [id] is no plugin id.
     * zh-CN: 插件分类 [id] (`plugin:<包名>`, T28) 中的包名; [id] 不是插件分类 id 时为 null.
     */
    @JvmStatic
    fun pluginPackageOf(id: String): String? = id.takeIf { it.startsWith(PLUGIN_PREFIX) }
        ?.substring(PLUGIN_PREFIX.length)
        ?.takeIf(SettingsArchive::isPackageName)

    /**
     * Whether [id] names a category of [all] or a plugin (`plugin:<package name>`, T28). Whether the plugin is discovered
     * is decided by the export (T28: [SkipReason.UNAVAILABLE]).
     * zh-CN: [id] 是否为 [all] 中的分类或插件 (`plugin:<包名>`, T28). 插件是否已发现由导出时判断 (T28: [SkipReason.UNAVAILABLE]).
     */
    @JvmStatic
    @JvmOverloads
    fun isKnownId(id: String, all: List<SettingCategory> = SettingCategory.ALL): Boolean =
        all.any { it.id == id } || pluginPackageOf(id) != null

    /**
     * The [Selection] of [ids] (null for [DEFAULT_CATEGORIES], no plugin): known ids and plugin ids (`plugin:<package
     * name>`, T28) only, each once, categories in page order and plugins sorted; `credentials` is skipped as
     * [SkipReason.SENSITIVE]. An unknown id, or nothing left to export, is an [IllegalArgumentException]; a plugin is left
     * to the export ([exportPlugins]).
     * zh-CN: [ids] 的 [Selection] (为 null 时为 [DEFAULT_CATEGORIES], 不含插件): 只接受已知 id 与插件 id (`plugin:<包名>`, T28), 去重,
     * 分类按页面顺序, 插件排序; `credentials` 以 [SkipReason.SENSITIVE] 略去. 未知 id 或没有可导出的分类时抛
     * [IllegalArgumentException]; 插件留给导出时处理 ([exportPlugins]).
     */
    @JvmStatic
    @JvmOverloads
    fun select(ids: List<String>?, all: List<SettingCategory> = SettingCategory.ALL): Selection {
        if (ids == null) return Selection(DEFAULT_CATEGORIES.filter { it in all }, emptyList())
        val unknown = ids.filterNot { isKnownId(it, all) }
        require(unknown.isEmpty()) {
            "settings.export: unknown categories ${unknown.joinToString { "\"$it\"" }}; known: ${all.joinToString { it.id }}, $PLUGIN_PREFIX<package name>"
        }
        val requested = ids.toSet()
        val chosen = all.filter { it.id in requested }
        val plugins = ids.mapNotNull(::pluginPackageOf).distinct().sorted()
        val (sensitive, categories) = chosen.partition { it.sensitive }
        require(categories.isNotEmpty() || plugins.isNotEmpty()) {
            "settings.export: scripts cannot export ${sensitive.joinToString { it.id }}, nothing else is requested"
        }
        return Selection(categories, sensitive.map { Skip(it.id, SkipReason.SENSITIVE) }, plugins)
    }

    /**
     * Exports the settings of the plugins [packages] for `settings.export` (T28) with the purpose `export`: a plugin
     * without a provider ([providerOf] returns null) or whose export fails is left out as [SkipReason.UNAVAILABLE], one
     * whose settings are sensitive as [SkipReason.SENSITIVE] (scripts never write sealed files, T15 / Q37); one plugin
     * never stops the others. Blocks for up to the call timeout of each plugin.
     * zh-CN: 为 `settings.export` 以用途 `export` 导出插件 [packages] 的设置 (T28): 没有提供方 ([providerOf] 返回 null) 或导出失败的插件以
     * [SkipReason.UNAVAILABLE] 略去, 设置为敏感的插件以 [SkipReason.SENSITIVE] 略去 (脚本不写加密文件, T15 / Q37); 单个插件不影响其他插件.
     * 每个插件最多阻塞一次调用超时.
     */
    @JvmStatic
    fun exportPlugins(packages: List<String>, providerOf: (String) -> PluginSettingsProvider?): PluginExports {
        if (packages.isEmpty()) return PluginExports.NONE
        val files = mutableListOf<SettingsArchiveWriter.PluginFile>()
        val skipped = mutableListOf<Skip>()
        val errors = linkedMapOf<String, String>()
        packages.forEach { packageName ->
            val provider = providerOf(packageName)
            val exported = provider?.let {
                runCatchingTransfer(it) { error -> errors[packageName] = error }
            }
            when {
                provider == null -> {
                    errors[packageName] = PluginSettingsTransferIOException.UNAVAILABLE
                    skipped += Skip(pluginId(packageName), SkipReason.UNAVAILABLE)
                }
                exported == null -> skipped += Skip(pluginId(packageName), SkipReason.UNAVAILABLE)
                exported.sensitive -> skipped += Skip(pluginId(packageName), SkipReason.SENSITIVE)
                else -> files += SettingsArchiveWriter.PluginFile(packageName, exported.entries, exported.text)
            }
        }
        return PluginExports(files, skipped, errors)
    }

    /**
     * The plugin items of `settings.categories()` (T28) for the discovered [providers], sorted by package name: each
     * provider exports once (purpose `export`) for its entries and its sensitive flag; a failure makes the item
     * unavailable with its reason (T26) instead of failing the call.
     * zh-CN: 已发现的 [providers] 对应的 `settings.categories()` 插件项 (T28), 按包名排序: 每个提供方导出一次 (用途 `export`) 以得到条目数与
     * 敏感标记; 失败时该项不可用并给出原因 (T26), 不使整个调用失败.
     */
    @JvmStatic
    fun pluginCategories(providers: List<PluginSettingsProvider>): List<PluginCategory> =
        providers.sortedBy { it.packageName }.map { provider ->
            var error: String? = null
            val exported = runCatchingTransfer(provider) { error = it }
            PluginCategory(provider.packageName, provider.label, exported?.entries ?: 0, exported?.sensitive ?: false, error)
        }

    /**
     * The export of [provider] for a script (purpose `export`), or null with the error code given to [onError]: the code of
     * a [PluginSettingsTransferIOException], `FAILED` for any other failure. Nothing of the settings is logged (R6).
     * zh-CN: [provider] 为脚本导出的结果 (用途 `export`); 失败时为 null 并把错误码交给 [onError]: [PluginSettingsTransferIOException]
     * 取其错误码, 其他失败为 `FAILED`. 不记录任何设置内容 (R6).
     */
    private fun runCatchingTransfer(provider: PluginSettingsProvider, onError: (String) -> Unit): PluginSettingsProvider.Exported? = try {
        provider.exportSettings(Contract.PURPOSE_EXPORT)
    } catch (e: PluginSettingsTransferIOException) {
        onError(e.code)
        null
    } catch (e: IOException) {
        onError(Contract.ERROR_FAILED)
        null
    } catch (e: RuntimeException) {
        onError(Contract.ERROR_FAILED)
        null
    }

    /**
     * The archive file for [path], already resolved against the script's directory (`files.path`): null writes to
     * `<working directory>/backups/settings/` ([workingDirectory], T15 / T20), a directory (an existing one, or a path
     * ending with "/") gets the default file name of D5 there; both add `-1`, `-2`, ... instead of replacing a file of the
     * same second. Any other path is the file itself, replaced if it exists.
     * zh-CN: [path] 对应的归档文件 ([path] 已按脚本所在目录解析): 为 null 时写入 `<工作目录>/backups/settings/` (T15 / T20); 目录 (已存在,
     * 或以 "/" 结尾) 在其中使用 D5 的默认文件名; 这两种情况遇到同一秒的同名文件时追加 `-1`, `-2` 等而不替换. 其他路径即文件本身, 已存在时
     * 替换.
     */
    @JvmStatic
    @JvmOverloads
    fun target(path: String?, workingDirectory: File, now: Long, zone: ZoneId = ZoneId.systemDefault()): File {
        val directory = when {
            path == null -> SettingsAutoBackup.directoryIn(workingDirectory)
            path.endsWith('/') || File(path).isDirectory -> File(path)
            else -> return File(path)
        }
        val name = SettingsArchive.defaultFileName(now, zone).removeSuffix(ZIP)
        return generateSequence(0) { it + 1 }
            .map { File(directory, if (it == 0) "$name$ZIP" else "$name-$it$ZIP") }
            .first { !it.exists() }
    }

    /**
     * Writes the settings of [snapshot] (`SettingsSnapshot.capture(selection.categories)`), the [data] files of the data
     * categories of [selection] and the plugin files of [plugins] ([exportPlugins], T28) to [file] as exported at [now],
     * through a temporary file next to it, so that no partial archive is left behind; the data categories of [selection]
     * without a data file are skipped as [SkipReason.EMPTY], the plugins left out keep the reason of [plugins]. The
     * archive is written even when every requested plugin is left out. Throws [IOException] (or
     * `SettingsArchiveException.TOO_LARGE`) when that fails.
     * zh-CN: 把 [snapshot] 的设置, [selection] 中数据分类的数据文件 [data] 与 [plugins] 中的插件文件 ([exportPlugins], T28) 以导出时间
     * [now] 写入 [file], 先写同目录的临时文件, 不留下不完整的归档; [selection] 中没有数据文件的数据分类记为 [SkipReason.EMPTY], 略去的插件沿用
     * [plugins] 中的原因. 请求的插件全部略去时仍写出归档. 失败时抛 [IOException] (或 `SettingsArchiveException` 的 `TOO_LARGE`).
     */
    @JvmStatic
    @JvmOverloads
    fun write(
        file: File,
        selection: Selection,
        snapshot: SettingsSnapshot,
        data: List<SettingsArchiveWriter.DataFile>,
        now: Long,
        host: SettingsArchiveManifest.Host,
        device: SettingsArchiveManifest.Device,
        plugins: PluginExports = PluginExports.NONE,
    ): Result {
        val wanted = selection.categories.map { it.id }.toSet()
        val settings = SettingsSnapshot(snapshot.categories.filter { it.id in wanted }, snapshot.unexportable)
        val files = data.filter { it.id in wanted }
        val target = file.absoluteFile
        val directory = target.parentFile ?: throw IOException("No directory for $target")
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create $directory")
        val temp = File.createTempFile(".autojs6-settings-", ".tmp", directory)
        try {
            temp.outputStream().use {
                SettingsArchiveWriter.write(it, settings, SettingsArchive.exportTime(now), host, device, files, plugins = plugins.files)
            }
            if (target.exists() && !target.delete()) throw IOException("Cannot replace $target")
            if (!temp.renameTo(target)) throw IOException("Cannot rename $temp to $target")
        } finally {
            temp.delete()
        }
        val written = settings.categories.map { it.id }.toSet() + files.map { it.id }
        val empty = selection.categories.filter { it.isData && it.id !in written }.map { Skip(it.id, SkipReason.EMPTY) }
        return Result(
            target,
            selection.categories.map { it.id }.filter { it in written } + plugins.files.map { pluginId(it.packageName) },
            settings.categories.sumOf { it.entries } + files.sumOf { it.entries } + plugins.files.sumOf { it.entries },
            settings.unexportable.size,
            selection.skipped + empty + plugins.skipped,
        )
    }

    /**
     * The entries of every category for `settings.categories()`, in page order: those of [snapshot] (all settings
     * categories) and of [data] (the data categories with entries); 0 for the rest.
     * zh-CN: `settings.categories()` 中每个分类的条目数, 按页面顺序: 取自 [snapshot] (全部设置分类) 与 [data] (有条目的数据分类), 其余为 0.
     */
    @JvmStatic
    @JvmOverloads
    fun entries(
        snapshot: SettingsSnapshot,
        data: List<SettingsArchiveWriter.DataFile>,
        all: List<SettingCategory> = SettingCategory.ALL,
    ): List<Pair<SettingCategory, Int>> {
        val counts = snapshot.categories.associate { it.id to it.entries } + data.associate { it.id to it.entries }
        return all.map { it to (counts[it.id] ?: 0) }
    }

    /** The start of a plugin category id (T28). zh-CN: 插件分类 id 的前缀 (T28). */
    const val PLUGIN_PREFIX = "plugin:"

    private const val ZIP = ".zip"

    private fun unwrap(value: Any?): Any? = if (value is Wrapper) value.unwrap() else value

    private fun isNullish(value: Any?): Boolean = value == null || Undefined.isUndefined(value)
}
