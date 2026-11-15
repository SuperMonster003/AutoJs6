package org.autojs.autojs.ui.companion.export

import org.autojs.autojs.core.companion.CompanionPack
import org.autojs.autojs.core.pref.SettingsJson
import org.autojs.autojs.ui.settings.transfer.SettingsWizardState

/**
 * The state of the export wizard of a companion pack (ROADMAP P2.4): the step it shows and every choice made so far.
 * Pure data (R9): the page saves it with its instance state as JSON text ([toText] / [fromText]), so after the page is
 * recreated (rotation, process death) the wizard continues at the same step with the same choices. Steps publish the
 * state whenever a choice changes, not only when they are left.
 *
 * [plugins] are the ticked plugins (package name to [Mode]) in display order, null until the plugin step sets the
 * selection it starts with (every plugin, embedded when it can be, D3). [settings] is the state of the settings steps
 * (the category and password steps of the settings export, reused as they are, T4), [settingsPart] the settings archive
 * written to the cache once they are left forward. [permissions] are the ticked entries of the permission wizard, null
 * until the permission step ticks the granted ones (D14), [accessibility] the switch of the accessibility service.
 * [files] are the ticked paths of the working directory (P2.3, none at first) with the count and bytes they came to
 * ([filesCount] / [filesBytes]); [includeHost] ticks the AutoJs6 package (T18, off at first). [name] is the name shown
 * by the pack, [document] the content URI the user created ([locationRequested] once the system page was opened),
 * [written] what the write produced, [failure] why it failed and [incompleteDeleted] whether the incomplete document is
 * gone.
 *
 * zh-CN: 伴生包导出向导的状态 (ROADMAP P2.4): 当前步骤与到目前为止的全部选择. 纯数据 (R9): 页面把它作为 JSON 文本 ([toText] / [fromText]) 保存在
 * 实例状态中, 因此页面重建 (旋转屏幕, 进程被回收) 后向导停留在同一步骤, 选择不变. 步骤在选择每次变化时都写入状态, 而不只是在离开时.
 *
 * [plugins] 为按显示顺序排列的已勾选插件 (包名到 [Mode]), 插件步骤设定初始勾选 (全部插件, 能内嵌的内嵌, D3) 之前为 null. [settings] 为设置步骤
 * 的状态 (原样复用设置导出的分类与口令步骤, T4), [settingsPart] 为向前离开设置步骤时写到缓存的设置归档. [permissions] 为勾选的权限向导条目,
 * 权限步骤预选已授予的条目 (D14) 之前为 null, [accessibility] 为无障碍服务开关. [files] 为勾选的工作目录路径 (P2.3, 初始不选), 以及它们对应的
 * 文件数与字节数 ([filesCount] / [filesBytes]); [includeHost] 勾选 AutoJs6 安装包 (T18, 初始不勾选). [name] 为伴生包显示的名称, [document] 为
 * 用户创建的 content URI (打开系统页面后 [locationRequested] 为 true), [written] 为写出结果, [failure] 为失败原因, [incompleteDeleted] 表示不完整的文档是否已删除.
 */
data class CompanionPackExportState(
    val step: Step = Step.PLUGINS,
    val plugins: Map<String, Mode>? = null,
    val settings: SettingsWizardState = SettingsWizardState(SettingsWizardState.Kind.EXPORT, SettingsWizardState.Step.PICK_CATEGORIES),
    val settingsPart: SettingsPart? = null,
    val permissions: List<String>? = null,
    val accessibility: Boolean? = null,
    val files: List<String> = emptyList(),
    val filesCount: Int = 0,
    val filesBytes: Long = 0,
    val includeHost: Boolean = false,
    val name: String = "",
    val locationRequested: Boolean = false,
    val document: String? = null,
    val written: Written? = null,
    val failure: Failure? = null,
    val failureDetail: String? = null,
    val incompleteDeleted: Boolean = true,
) {

    /** How a ticked plugin goes into the pack (D3). zh-CN: 已勾选插件进入伴生包的方式 (D3). */
    enum class Mode(val id: String) {
        /** With its APK. zh-CN: 带上安装包. */
        EMBED("embed"),

        /** Package name and version only, downloaded from the official index when applied. zh-CN: 只记包名与版本, 应用时从官方索引下载. */
        MANIFEST("manifest"),
        ;

        companion object {
            @JvmStatic
            fun of(id: Any?): Mode? = entries.firstOrNull { it.id == id }
        }
    }

    /**
     * The steps in order; [PLUGINS] to [NAME] are the pages the user goes through ([number] of [PAGES]), the others
     * follow from them.
     * zh-CN: 按顺序排列的步骤; [PLUGINS] 至 [NAME] 是用户逐页经过的页面 (第 [number] 页, 共 [PAGES] 页), 其余步骤由它们引出.
     */
    enum class Step(val id: String) {
        PLUGINS("plugins"),
        SETTINGS("settings"),
        PERMISSIONS("permissions"),
        FILES("files"),
        HOST("host"),
        NAME("name"),
        LOCATION("location"),
        WRITE("write"),
        DONE("done"),
        FAILED("failed"),
        ;

        /** 1-based page number, 0 for the steps after the pages. zh-CN: 从 1 开始的页码, 页面之后的步骤为 0. */
        val number: Int get() = if (ordinal <= NAME.ordinal) ordinal + 1 else 0

        /**
         * The step after this one: the pages in order, then [LOCATION] and [WRITE]; null after [WRITE] and for the
         * pages after the work ([DONE], [FAILED]).
         * zh-CN: 下一步骤: 依次为各页面, 然后是 [LOCATION] 与 [WRITE]; [WRITE] 之后与结果页 ([DONE], [FAILED]) 为 null.
         */
        val next: Step?
            get() = when (this) {
                WRITE, DONE, FAILED -> null
                else -> entries[ordinal + 1]
            }

        /**
         * The step "Back" returns to: the page before; [NAME] for [LOCATION], [WRITE] and [FAILED] (choose another
         * location); null for the first page and [DONE].
         * zh-CN: "上一步" 返回的步骤: 前一页; [LOCATION], [WRITE] 与 [FAILED] 返回 [NAME] (重新选择保存位置); 第一页与 [DONE] 为 null.
         */
        val previous: Step?
            get() = when (this) {
                PLUGINS, DONE -> null
                LOCATION, WRITE, FAILED -> NAME
                else -> entries[ordinal - 1]
            }

        companion object {
            const val PAGES = 6

            @JvmStatic
            fun of(id: Any?): Step? = entries.firstOrNull { it.id == id }
        }
    }

    /**
     * The settings archive written to the cache ([file]) and its summary for `pack.json` (pack-format-v1.md 3.2).
     * zh-CN: 写到缓存的设置归档 ([file]) 及其在 `pack.json` 中的摘要.
     */
    data class SettingsPart(
        val file: String,
        val bytes: Long,
        val categories: Int,
        val plugins: Int,
        val sealed: Boolean,
        val passwordSlot: Boolean,
    ) {
        fun toJson(): Map<String, Any?> = linkedMapOf(
            "file" to file, "bytes" to bytes, "categories" to categories, "plugins" to plugins, "sealed" to sealed, "passwordSlot" to passwordSlot,
        )

        companion object {
            @JvmStatic
            fun fromJson(json: Any?): SettingsPart? {
                val root = json as? Map<*, *> ?: return null
                return SettingsPart(
                    root["file"] as? String ?: return null,
                    SettingsJson.toLong(root["bytes"]) ?: return null,
                    SettingsJson.toInt(root["categories"]) ?: return null,
                    SettingsJson.toInt(root["plugins"]) ?: return null,
                    root["sealed"] == true,
                    root["passwordSlot"] == true,
                )
            }
        }
    }

    /**
     * What the write produced, for the done page: the document name, the bytes of the pack and the count of each part.
     * zh-CN: 写出结果, 供完成页显示: 文档名, 伴生包字节数与各部分的数量.
     */
    data class Written(
        val fileName: String,
        val bytes: Long,
        val embedded: Int,
        val manifestOnly: Int,
        val categories: Int,
        val pluginSettings: Int,
        val permissions: Int,
        val accessibility: Boolean,
        val files: Int,
        val filesBytes: Long,
        val host: Boolean,
    ) {
        fun toJson(): Map<String, Any?> = linkedMapOf(
            "fileName" to fileName, "bytes" to bytes, "embedded" to embedded, "manifestOnly" to manifestOnly, "categories" to categories,
            "pluginSettings" to pluginSettings, "permissions" to permissions, "accessibility" to accessibility, "files" to files,
            "filesBytes" to filesBytes, "host" to host,
        )

        companion object {
            @JvmStatic
            fun fromJson(json: Any?): Written? {
                val root = json as? Map<*, *> ?: return null
                fun int(name: String) = SettingsJson.toInt(root[name]) ?: 0
                return Written(
                    root["fileName"] as? String ?: return null,
                    SettingsJson.toLong(root["bytes"]) ?: return null,
                    int("embedded"), int("manifestOnly"), int("categories"), int("pluginSettings"), int("permissions"),
                    root["accessibility"] == true, int("files"), SettingsJson.toLong(root["filesBytes"]) ?: 0, root["host"] == true,
                )
            }
        }
    }

    /**
     * Why the write failed: the user cancelled it, the storage was full, the pack would reach 4 GiB, a source changed
     * meanwhile, the settings archive could not be written, the content did not fit the format, or any other I/O error
     * (whose message is [failureDetail]).
     * zh-CN: 写出失败的原因: 用户取消, 存储空间不足, 伴生包会达到 4 GiB, 期间来源发生变化, 设置归档写不出, 内容不符合格式, 或其他 I/O 错误
     * (消息在 [failureDetail]).
     */
    enum class Failure { CANCELLED, NO_SPACE, TOO_LARGE, SOURCE_CHANGED, SETTINGS, INVALID, IO }

    /** The ticked plugins that are embedded. zh-CN: 已勾选且内嵌的插件. */
    val embedded: List<String> get() = plugins.orEmpty().filterValues { it == Mode.EMBED }.keys.toList()

    /** The ticked plugins listed manifest-only. zh-CN: 已勾选且仅清单的插件. */
    val manifestOnly: List<String> get() = plugins.orEmpty().filterValues { it == Mode.MANIFEST }.keys.toList()

    fun toJson(): Map<String, Any?> = linkedMapOf(
        "step" to step.id,
        "plugins" to plugins?.let { map -> map.entries.map { listOf(it.key, it.value.id) } },
        "settings" to settings.toJson(),
        "settingsPart" to settingsPart?.toJson(),
        "permissions" to permissions,
        "accessibility" to accessibility,
        "files" to files,
        "filesCount" to filesCount,
        "filesBytes" to filesBytes,
        "includeHost" to includeHost,
        "name" to name,
        "locationRequested" to locationRequested,
        "document" to document,
        "written" to written?.toJson(),
        "failure" to failure?.name,
        "failureDetail" to failureDetail,
        "incompleteDeleted" to incompleteDeleted,
    )

    fun toText(): String = SettingsJson.stringify(toJson())

    companion object {

        /** Longest [name] the page takes. zh-CN: 名称的最大长度. */
        const val MAX_NAME_LENGTH = 100

        /**
         * The state of [json], or null when it is none (unknown step, missing settings state): the page then does not
         * resume the wizard.
         * zh-CN: JSON [json] 对应的状态; 不是向导状态 (未知步骤, 缺少设置状态) 时为 null, 页面随之不恢复向导.
         */
        @JvmStatic
        fun fromJson(json: Any?): CompanionPackExportState? {
            val root = json as? Map<*, *> ?: return null
            val step = Step.of(root["step"]) ?: return null
            val settings = SettingsWizardState.fromJson(root["settings"]) ?: return null
            val plugins = (root["plugins"] as? List<*>)?.mapNotNull { pair ->
                val list = pair as? List<*> ?: return@mapNotNull null
                val packageName = list.getOrNull(0) as? String ?: return@mapNotNull null
                val mode = Mode.of(list.getOrNull(1)) ?: return@mapNotNull null
                packageName to mode
            }?.toMap(LinkedHashMap())
            return CompanionPackExportState(
                step = step,
                plugins = plugins,
                settings = settings,
                settingsPart = SettingsPart.fromJson(root["settingsPart"]),
                permissions = (root["permissions"] as? List<*>)?.filterIsInstance<String>(),
                accessibility = root["accessibility"] as? Boolean,
                files = (root["files"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
                filesCount = SettingsJson.toInt(root["filesCount"]) ?: 0,
                filesBytes = SettingsJson.toLong(root["filesBytes"]) ?: 0,
                includeHost = root["includeHost"] == true,
                name = (root["name"] as? String).orEmpty().take(MAX_NAME_LENGTH),
                locationRequested = root["locationRequested"] == true,
                document = root["document"] as? String,
                written = Written.fromJson(root["written"]),
                failure = (root["failure"] as? String)?.let { name -> Failure.entries.firstOrNull { it.name == name } },
                failureDetail = root["failureDetail"] as? String,
                incompleteDeleted = root["incompleteDeleted"] != false,
            )
        }

        /** [fromJson] of [text]; null for null or malformed text. zh-CN: 由文本解码; 文本为 null 或格式错误时为 null. */
        @JvmStatic
        fun fromText(text: String?): CompanionPackExportState? = text?.let {
            try {
                fromJson(SettingsJson.parse(it))
            } catch (_: SettingsJson.SettingsJsonException) {
                null
            }
        }

        /**
         * The selection the plugin step starts with (D3): every offered plugin, embedded when [embeddable] says it can
         * be, manifest-only otherwise; in the order of [offered].
         * zh-CN: 插件步骤的初始勾选 (D3): 提供的全部插件, [embeddable] 为 true 的内嵌, 其余仅清单; 按 [offered] 的顺序.
         */
        @JvmStatic
        fun initialPlugins(offered: List<String>, embeddable: (String) -> Boolean): Map<String, Mode> =
            offered.associateWithTo(LinkedHashMap()) { if (embeddable(it)) Mode.EMBED else Mode.MANIFEST }

        /**
         * [plugins] kept to what is [offered] now (a plugin uninstalled meanwhile is dropped), in the order of [offered],
         * an embedded plugin that cannot be embedded any more turned manifest-only.
         * zh-CN: 把 [plugins] 限制在当前 [offered] 之内 (期间卸载的插件略去), 按 [offered] 的顺序, 已不能内嵌的插件改为仅清单.
         */
        @JvmStatic
        fun normalizePlugins(plugins: Map<String, Mode>, offered: List<String>, embeddable: (String) -> Boolean): Map<String, Mode> =
            offered.filter { it in plugins }.associateWithTo(LinkedHashMap()) { name ->
                plugins.getValue(name).let { if (it == Mode.EMBED && !embeddable(name)) Mode.MANIFEST else it }
            }

        /**
         * The estimated bytes of the pack: the embedded packages ([embeddedBytes], [hostBytes] when the AutoJs6 package
         * is ticked), the settings archive, the files with the zip records of every entry and `pack.json`. Files are
         * counted uncompressed, so the estimate errs upwards for them.
         * zh-CN: 伴生包的预计字节数: 内嵌的安装包 ([embeddedBytes], 勾选 AutoJs6 安装包时另加 [hostBytes]), 设置归档, 文件, 以及每个条目的 zip
         * 记录与 `pack.json`. 文件按未压缩大小计算, 因此对文件的估计偏大.
         */
        @JvmStatic
        fun estimate(embeddedBytes: List<Long>, hostBytes: Long?, settingsBytes: Long?, filesCount: Int, filesBytes: Long, manifestOnly: Int): Long {
            val entries = embeddedBytes.size + (if (hostBytes != null) 1 else 0) + (if (settingsBytes != null) 1 else 0) + filesCount + 1
            val manifest = 1024L + (embeddedBytes.size + manifestOnly) * 600L + filesCount * 160L
            return embeddedBytes.sum() + (hostBytes ?: 0) + (settingsBytes ?: 0) + filesBytes + manifest + entries * ENTRY_OVERHEAD + 22
        }

        /** zip local header, central record and a typical name per entry. zh-CN: 每个条目的本地文件头, 中央目录记录与典型名称. */
        private const val ENTRY_OVERHEAD = 30L + 46L + 2 * 96L

        /** The default file name for [stamp] (`yyyyMMdd-HHmmss`). zh-CN: [stamp] 对应的默认文件名. */
        @JvmStatic
        fun defaultFileName(stamp: String): String = CompanionPack.defaultFileName(stamp)
    }
}
