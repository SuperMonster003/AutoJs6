package org.autojs.autojs.ui.settings.transfer

import org.autojs.autojs.core.pref.DeploymentKind
import org.autojs.autojs.core.pref.SettingsJson
import org.autojs.autojs.core.pref.deploy.DeploymentException
import org.autojs.autojs.core.pref.deploy.DeploymentResult
import org.autojs.autojs.core.pref.archive.ImportPlan
import org.autojs.autojs.core.pref.archive.ImportPlan.SkipReason
import org.autojs.autojs.core.pref.archive.SettingsArchive
import org.autojs.autojs.core.pref.archive.SettingsEffects
import org.autojs.autojs.core.pref.archive.SettingsEffects.EffectException
import org.autojs.autojs.core.pref.plugin.PluginSettingsImports

/**
 * What an import or an undo did (docs/settings/ROADMAP.md T10, P7.5), as its result page shows it: the number of
 * categories of the plan, the entries written ([written], the plan's `puts`) and restored to their defaults
 * ([restored], `removes`), how many stored values really changed ([changed]), the skips per reason ([skips], D9: only
 * the reasons that occurred, in the order of [SkipReason]), the effect entries that failed ([failedEffects], T12) and
 * whether one of them needs the notification permission (appendix C Q13), whether a restart is needed (D10), the data
 * categories an undo leaves as they are ([dataNotUndone]: appendix C Q27 decided they are undone, which P10.3 does; the
 * result page tells about them only when there are any), whether the credentials of the file could not be decrypted
 * on this device ([credentialsLocked], D23), whether the internal backup left the touched credentials out for want of
 * the device key, so the undo does not restore them ([backupWithoutCredentials], appendix C Q39), why the operation
 * backup failed ([backupFailure], T20, P9.1; it does not block), whether the launcher icon changed, which the result page switches once it is closed
 * ([launcherIconPending]: switching it closes the task of the page), and whether the language was applied
 * ([languageChanged], the page is recreated in it when needed), what became of the deployment items ([deployments],
 * T18, P7.6; an item the user gave up in the plugin center counts as a `DECLINED` skip instead, P16.5), what the import
 * did to the data categories ([data], P10.2), and what each plugin did with its settings ([plugins], P16.4). Pure data
 * (R3), kept in the wizard state as JSON.
 *
 * zh-CN: 一次导入或撤销的结果 (ROADMAP T10, P7.5), 即结果页显示的内容: 计划中的分类数, 写入的条目 ([written], 计划的 `puts`) 与恢复
 * 默认的条目 ([restored], `removes`), 存储值真正变化的个数 ([changed]), 按原因的跳过数 ([skips], D9: 只含出现过的原因, 按
 * [SkipReason] 的顺序), 失败的生效入口 ([failedEffects], T12) 以及其中是否有需要通知权限的 (附录 C Q13), 是否需要重启 (D10), 撤销
 * 未处理的数据分类 ([dataNotUndone]: 附录 C Q27 已定为也要撤销, 由 P10.3 实现; 结果页只在有这类分类时提示), 以及文件中的凭据能否在
 * 本机解密 ([credentialsLocked], D23), 内部备份是否因取不到设备密钥而略去了触及的凭据, 撤销不恢复它们 ([backupWithoutCredentials], 附录 C
 * Q39), 操作后备份失败的原因 ([backupFailure], T20, P9.1; 不阻断), 以及启动图标是否变化, 由结果页在关闭后
 * 切换 ([launcherIconPending]: 切换会关闭本页所在的任务), 是否应用了语言 ([languageChanged], 需要时以新语言重建本页), 以及各部署项的
 * 结果 ([deployments], T18, P7.6; 用户在插件中心放弃的项改计为 `DECLINED` 跳过, P16.5), 导入对各数据分类的处理 ([data], P10.2), 以及各插件
 * 对其设置的处理 ([plugins], P16.4). 纯数据 (R3), 以 JSON 保存在向导状态中.
 */
data class SettingsTransferOutcome(
    val categories: Int,
    val written: Int,
    val restored: Int,
    val changed: Int,
    val skips: Map<SkipReason, Int> = emptyMap(),
    val failedEffects: List<SettingsEffects.Entry> = emptyList(),
    val notificationPermission: Boolean = false,
    val restartNeeded: Boolean = false,
    val dataNotUndone: List<String> = emptyList(),
    val credentialsLocked: Boolean = false,
    val backupWithoutCredentials: Boolean = false,
    val backupFailure: String? = null,
    val launcherIconPending: Boolean = false,
    val languageChanged: Boolean = false,
    val deployments: List<DeploymentResult> = emptyList(),
    val data: List<DataOutcome> = emptyList(),
    val plugins: List<PluginOutcome> = emptyList(),
) {

    /**
     * What the plugin [packageName] ([label]) did with its settings (P16.4, D32): [written] and [skipped] entries and
     * whether some of them take effect after the plugin restarts ([restartNeeded]), or the code of its failure
     * ([failure], `PluginSettingsTransferIOException.code` or a contract error); [notBackedUp] when it was not imported
     * because its `backup` call failed first (T29), [notUndone] when it was imported but its settings are not in the
     * internal backup (no device key for a sensitive plugin, appendix C Q59, or a plugin a deployment item just enabled,
     * Q58), so undoing the import does not hand them back.
     * zh-CN: 插件 [packageName] ([label]) 对其设置的处理 (P16.4, D32): 写入 [written] 项, 跳过 [skipped] 项, 以及是否有设置需要插件重启
     * 后生效 ([restartNeeded]); 或其失败码 ([failure], `PluginSettingsTransferIOException.code` 或契约错误码). [notBackedUp] 表示因导入前的
     * `backup` 调用失败而未导入 (T29); [notUndone] 表示已导入但其设置不在内部备份中 (sensitive 插件取不到设备密钥, 附录 C Q59; 或部署项刚启用
     * 的插件, Q58), 撤销导入不会交还.
     */
    data class PluginOutcome @JvmOverloads constructor(
        val packageName: String,
        val label: String,
        val written: Int = 0,
        val skipped: Int = 0,
        val restartNeeded: Boolean = false,
        val failure: String? = null,
        val notBackedUp: Boolean = false,
        val notUndone: Boolean = false,
    ) {

        fun toJson(): Map<String, Any?> = linkedMapOf(
            "packageName" to packageName,
            "label" to label,
            "written" to written,
            "skipped" to skipped,
            "restartNeeded" to restartNeeded,
            "failure" to failure,
            "notBackedUp" to notBackedUp,
            "notUndone" to notUndone,
        )

        companion object {

            /**
             * The outcome of [result]; [undone] tells whether the internal backup holds the settings of the plugin.
             * zh-CN: [result] 对应的插件结果; [undone] 表示内部备份中是否有该插件的设置.
             */
            @JvmStatic
            fun of(result: PluginSettingsImports.Result, undone: Boolean): PluginOutcome = when (result) {
                is PluginSettingsImports.Imported ->
                    PluginOutcome(result.packageName, result.label, result.written, result.skipped, result.restartNeeded, notUndone = !undone)
                is PluginSettingsImports.Failed ->
                    PluginOutcome(result.packageName, result.label, failure = result.code, notBackedUp = result.notBackedUp)
            }

            /** The plugin outcome of [json], or null when it is none. zh-CN: [json] 对应的插件结果, 不是时为 null. */
            @JvmStatic
            fun fromJson(json: Any?): PluginOutcome? {
                val map = json as? Map<*, *> ?: return null
                val packageName = (map["packageName"] as? String)?.takeIf(SettingsArchive::isPackageName) ?: return null
                return PluginOutcome(
                    packageName,
                    map["label"] as? String ?: packageName,
                    SettingsJson.toInt(map["written"]) ?: 0,
                    SettingsJson.toInt(map["skipped"]) ?: 0,
                    map["restartNeeded"] == true,
                    map["failure"] as? String,
                    map["notBackedUp"] == true,
                    map["notUndone"] == true,
                )
            }
        }
    }

    /**
     * What the import did to the data category [id] (P10.2): the [entries] it imported, [added] of them new to this
     * device, the shortcuts the result page offers restoring to the desktop ([restorable]) and whether one of them
     * lacks its icon ([iconsMissing]), or why it failed ([failure]). For the undo (P10.3) [entries] are the entries the
     * import added, [removed] of them deleted and [kept] left on the desktop.
     * zh-CN: 导入对数据分类 [id] 的处理 (P10.2): 导入的条目数 [entries], 其中本机新增 [added] 项, 结果页提供恢复到桌面的快捷方式
     * ([restorable]) 及其中是否有缺少图标的 ([iconsMissing]), 或失败原因 ([failure]). 撤销时 (P10.3) [entries] 为导入新增的条目数, 其中
     * 删除 [removed] 项, [kept] 项因在桌面上而保留.
     */
    data class DataOutcome @JvmOverloads constructor(
        val id: String,
        val entries: Int,
        val added: Int,
        val restorable: List<String> = emptyList(),
        val iconsMissing: Boolean = false,
        val failure: String? = null,
        val removed: Int? = null,
        val kept: Int = 0,
    ) {

        fun toJson(): Map<String, Any?> = linkedMapOf(
            "id" to id,
            "entries" to entries,
            "added" to added,
            "restorable" to restorable,
            "iconsMissing" to iconsMissing,
            "failure" to failure,
            "removed" to removed,
            "kept" to kept,
        )

        companion object {

            /** The data outcome of [json], or null when it is none. zh-CN: [json] 对应的数据分类结果, 不是时为 null. */
            @JvmStatic
            fun fromJson(json: Any?): DataOutcome? {
                val map = json as? Map<*, *> ?: return null
                return DataOutcome(
                    (map["id"] as? String)?.takeIf(SettingsArchive::isCategoryId) ?: return null,
                    SettingsJson.toInt(map["entries"]) ?: return null,
                    SettingsJson.toInt(map["added"]) ?: return null,
                    (map["restorable"] as? List<*>).orEmpty().filterIsInstance<String>(),
                    map["iconsMissing"] == true,
                    map["failure"] as? String,
                    SettingsJson.toInt(map["removed"]),
                    SettingsJson.toInt(map["kept"]) ?: 0,
                )
            }
        }
    }

    /** The shortcuts the result page offers restoring to the desktop. zh-CN: 结果页提供恢复到桌面的快捷方式. */
    val restorableShortcuts: List<String>
        get() = data.flatMap { it.restorable }

    /** The number of skipped entries. zh-CN: 跳过的条目总数. */
    val skipped: Int
        get() = skips.values.sum()

    fun toJson(): Map<String, Any?> = linkedMapOf(
        "categories" to categories,
        "written" to written,
        "restored" to restored,
        "changed" to changed,
        "skips" to skips.entries.associateTo(LinkedHashMap()) { (reason, count) -> reason.name to count },
        "failedEffects" to failedEffects.map { it.name },
        "notificationPermission" to notificationPermission,
        "restartNeeded" to restartNeeded,
        "dataNotUndone" to dataNotUndone,
        "credentialsLocked" to credentialsLocked,
        "backupWithoutCredentials" to backupWithoutCredentials,
        "backupFailure" to backupFailure,
        "launcherIconPending" to launcherIconPending,
        "languageChanged" to languageChanged,
        "deployments" to deployments.map {
            linkedMapOf("kind" to it.kind.name, "store" to it.store, "name" to it.name, "target" to it.target, "failure" to it.failure?.name, "detail" to it.detail)
        },
        "data" to data.map { it.toJson() },
        "plugins" to plugins.map { it.toJson() },
    )

    companion object {

        /**
         * The outcome of [plan], of which [changes] changed and [report] is what its effects did; [dataNotUndone],
         * [credentialsLocked] and [backupWithoutCredentials] as the undo, the import and the reset know them, [data]
         * the data categories the import handled (they count among the [SettingsTransferOutcome.categories]), [plugins]
         * what the plugins did. A deployment item the user gave up in the plugin center ([DeploymentException.Reason.DECLINED],
         * D29) leaves [deployments] and counts as a `DECLINED` skip, like an item unticked in step 3 (P16.5).
         * zh-CN: [plan] 的结果: [changes] 为发生的变化, [report] 为生效报告; [dataNotUndone], [credentialsLocked] 与
         * [backupWithoutCredentials] 由撤销, 导入与恢复默认给出, [data] 为导入处理的数据分类 (计入 [SettingsTransferOutcome.categories]),
         * [plugins] 为各插件的处理结果. 用户在插件中心放弃的部署项 ([DeploymentException.Reason.DECLINED], D29) 从 [deployments] 移出, 与第 3 步
         * 取消勾选的项一样计为 `DECLINED` 跳过 (P16.5).
         */
        @JvmStatic
        @JvmOverloads
        fun of(
            plan: ImportPlan,
            changes: List<SettingsEffects.Change>,
            report: SettingsEffects.Report,
            dataNotUndone: List<String> = emptyList(),
            credentialsLocked: Boolean = false,
            backupWithoutCredentials: Boolean = false,
            backupFailure: String? = null,
            launcherIconPending: Boolean = false,
            deployments: List<DeploymentResult> = emptyList(),
            data: List<DataOutcome> = emptyList(),
            plugins: List<PluginOutcome> = emptyList(),
        ): SettingsTransferOutcome {
            val declined = deployments.filter { it.failure == DeploymentException.Reason.DECLINED }
            val skips = plan.skipCounts.mapValuesTo(LinkedHashMap()) { (reason, count) -> if (reason == SkipReason.DECLINED) count + declined.size else count }
            return of(plan, changes, report, dataNotUndone, credentialsLocked, backupWithoutCredentials, backupFailure, launcherIconPending, deployments - declined.toSet(), data, plugins, skips)
        }

        private fun of(
            plan: ImportPlan,
            changes: List<SettingsEffects.Change>,
            report: SettingsEffects.Report,
            dataNotUndone: List<String>,
            credentialsLocked: Boolean,
            backupWithoutCredentials: Boolean,
            backupFailure: String?,
            launcherIconPending: Boolean,
            deployments: List<DeploymentResult>,
            data: List<DataOutcome>,
            plugins: List<PluginOutcome>,
            skips: Map<SkipReason, Int>,
        ) = SettingsTransferOutcome(
            categories = plan.categories.size + data.size,
            written = plan.puts.size,
            restored = plan.removes.size,
            changed = changes.size,
            skips = skips.filterValues { it > 0 },
            failedEffects = report.failures.keys.toList(),
            notificationPermission = report.failures.values.any { (it as? EffectException)?.reason == EffectException.Reason.NOTIFICATION_PERMISSION },
            restartNeeded = report.restartNeeded,
            dataNotUndone = dataNotUndone,
            credentialsLocked = credentialsLocked,
            backupWithoutCredentials = backupWithoutCredentials,
            backupFailure = backupFailure,
            launcherIconPending = launcherIconPending,
            languageChanged = SettingsEffects.Entry.LANGUAGE in report.applied,
            deployments = deployments,
            data = data,
            plugins = plugins,
        )

        /**
         * The outcome of the JSON document [json], or null when it is none; unknown reasons and entries (of a newer
         * version) are left out.
         * zh-CN: JSON 文档 [json] 对应的结果, 不是结果时为 null; 未知的原因与入口 (更新的版本) 被略去.
         */
        private fun deploymentOf(json: Any?): DeploymentResult? {
            val map = json as? Map<*, *> ?: return null
            val kind = DeploymentKind.entries.firstOrNull { it.name == map["kind"] } ?: return null
            return DeploymentResult(
                kind,
                map["store"] as? String ?: return null,
                map["name"] as? String ?: return null,
                map["target"] as? String ?: return null,
                DeploymentException.Reason.entries.firstOrNull { it.name == map["failure"] },
                map["detail"] as? String,
            )
        }

        @JvmStatic
        fun fromJson(json: Any?): SettingsTransferOutcome? {
            val root = json as? Map<*, *> ?: return null
            val skips = LinkedHashMap<SkipReason, Int>()
            (root["skips"] as? Map<*, *>)?.let { map ->
                SkipReason.entries.forEach { reason -> SettingsJson.toInt(map[reason.name])?.takeIf { it > 0 }?.let { skips[reason] = it } }
            }
            return SettingsTransferOutcome(
                categories = SettingsJson.toInt(root["categories"]) ?: return null,
                written = SettingsJson.toInt(root["written"]) ?: return null,
                restored = SettingsJson.toInt(root["restored"]) ?: return null,
                changed = SettingsJson.toInt(root["changed"]) ?: return null,
                skips = skips,
                failedEffects = (root["failedEffects"] as? List<*>).orEmpty().mapNotNull { name -> SettingsEffects.Entry.entries.firstOrNull { it.name == name } },
                notificationPermission = root["notificationPermission"] == true,
                restartNeeded = root["restartNeeded"] == true,
                dataNotUndone = (root["dataNotUndone"] as? List<*>).orEmpty().filterIsInstance<String>().filter(SettingsArchive::isCategoryId),
                credentialsLocked = root["credentialsLocked"] == true,
                backupWithoutCredentials = root["backupWithoutCredentials"] == true,
                backupFailure = root["backupFailure"] as? String,
                launcherIconPending = root["launcherIconPending"] == true,
                languageChanged = root["languageChanged"] == true,
                deployments = (root["deployments"] as? List<*>).orEmpty().mapNotNull(::deploymentOf),
                data = (root["data"] as? List<*>).orEmpty().mapNotNull(DataOutcome::fromJson),
                plugins = (root["plugins"] as? List<*>).orEmpty().mapNotNull(PluginOutcome::fromJson),
            )
        }
    }
}
