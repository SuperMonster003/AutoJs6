package org.autojs.autojs.core.companion

/**
 * What an apply of a companion pack did (docs/companion/ROADMAP.md P3.8, T9, T10), one part per section of the result
 * page: every plugin of the plan with its outcome, the permissions, the settings and every file. [cancelled] tells that
 * the user stopped the apply, so some parts did not run. Pure data (R9); [Settings.report] carries the report of the
 * settings import of the app (`SettingsTransferOutcome`) without this class knowing it.
 *
 * zh-CN: 一次应用伴生包的结果 (ROADMAP P3.8, T9, T10), 按结果页的分区: 计划中每个插件的结果, 权限, 设置与每个文件. [cancelled] 表示用户停止了应用,
 * 部分内容未运行. 纯数据 (R9); [Settings.report] 携带应用中设置导入的报告 (`SettingsTransferOutcome`), 本类不依赖它.
 */
data class CompanionApplyResult(
    val plugins: List<Plugin>,
    val permissions: Permissions,
    val settings: Settings,
    val files: List<CompanionFileWriter.Result>,
    val cancelled: Boolean,
) {

    /**
     * One plugin: its step of the plan, what became of it ([detail] explains a failure), whether a newly installed plugin
     * was found ready in time ([ready], null when nothing was installed for it), and whether it is enabled now
     * ([enabled], null when it is not installed or unknown).
     * zh-CN: 一个插件: 它在计划中的步骤, 结果 ([detail] 说明失败原因), 新装的插件是否按时就绪 ([ready], 本次未为它安装时为 null), 以及当前是否已启用
     * ([enabled], 未安装或未知时为 null).
     */
    data class Plugin @JvmOverloads constructor(
        val step: PluginStep,
        val outcome: PluginOutcome,
        val detail: String? = null,
        val ready: Boolean? = null,
        val enabled: Boolean? = null,
        val refused: Boolean = false,
    )

    enum class PluginOutcome(val installedNow: Boolean, val problem: Boolean) {
        /** Newly installed in this apply. zh-CN: 本次新装. */
        INSTALLED(true, false),

        /** An older installed version was updated in this apply. zh-CN: 本次更新了已装的旧版本. */
        UPDATED(true, false),

        /** The plan skipped it: the same or a newer version is installed. zh-CN: 计划跳过: 已装相同或更高版本. */
        SKIPPED(false, false),

        NOT_APPLICABLE(false, false),
        UNAVAILABLE(false, true),
        REJECTED(false, true),
        EXCLUDED(false, false),

        /** The installation failed or the package was refused before it ([Plugin.detail]). zh-CN: 安装失败或安装包在安装前被拒绝. */
        FAILED(false, true),

        CANCELLED(false, true),
    }

    /**
     * The permissions: [state] of the step, each asked entry before and after it, the entries this device does not
     * offer, and the accessibility service.
     * zh-CN: 权限: 本步骤的状态, 每个请求的条目在本步骤前后的授予情况, 本机不提供的条目, 以及无障碍服务.
     */
    data class Permissions @JvmOverloads constructor(
        val state: SectionState,
        val entries: List<Permission> = emptyList(),
        val unsupported: List<String> = emptyList(),
        val accessibility: Accessibility = Accessibility.NOT_WANTED,
        val detail: String? = null,
    ) {
        val missing: List<Permission>
            get() = entries.filter { !it.after }
    }

    /** A permission entry ([CompanionPack.isPermissionId]) before and after the step. zh-CN: 一个权限条目在本步骤前后的授予情况. */
    data class Permission(val id: String, val before: Boolean, val after: Boolean)

    enum class Accessibility {
        /** The pack does not ask for it, or the permissions were left out. zh-CN: 包内未要求, 或未选权限部分. */
        NOT_WANTED,

        ALREADY_ON,

        /** Turned on by AutoJs6 itself (with the secure settings access). zh-CN: 由 AutoJs6 自行开启 (有写入安全设置权限). */
        TURNED_ON,

        /** Needs the user in the system settings; the result page offers to open them. zh-CN: 需要用户在系统设置中开启, 结果页提供入口. */
        NEEDS_USER,
    }

    /** The settings: [state], [detail] of a failure and the [report] of the import. zh-CN: 设置: 状态, 失败说明与导入报告. */
    data class Settings @JvmOverloads constructor(val state: SectionState, val detail: String? = null, val report: Any? = null)

    /**
     * The state of a section. [DONE] ran (results may still hold problems), [SKIPPED] had nothing to do, [NOT_IN_PACK] /
     * [EXCLUDED] were not offered or left out.
     * zh-CN: 分区的状态. [DONE] 已运行 (结果中仍可能有问题), [SKIPPED] 没有要做的事, [NOT_IN_PACK] / [EXCLUDED] 包内没有或未选.
     */
    enum class SectionState { DONE, SKIPPED, NOT_IN_PACK, EXCLUDED, FAILED, CANCELLED }

    /** The plugins with a newer version in the index than the device has now (D11). zh-CN: 索引中有比本机现有版本更新的插件 (D11). */
    val updates: List<Plugin>
        get() = plugins.filter { it.step.latest != null && (it.outcome.installedNow || it.outcome == PluginOutcome.SKIPPED) }

    /** Plugins installed or updated now (they stay when the settings are undone, T10). zh-CN: 本次装上或更新的插件 (撤销设置时保留, T10). */
    val installedNow: List<Plugin>
        get() = plugins.filter { it.outcome.installedNow }

    /** Files whose old version went to the trash (T10). zh-CN: 旧版本已移入回收站的文件 (T10). */
    val overwritten: List<CompanionFileWriter.Result>
        get() = files.filter { it.outcome == CompanionFileWriter.Outcome.OVERWRITTEN }

    /** True when "Undo last import" undoes the settings of this apply (T10). zh-CN: "撤销上次导入" 可撤销本次的设置时为 true (T10). */
    val settingsUndoable: Boolean
        get() = settings.state == SectionState.DONE

    /**
     * True when something did not get done that another apply may do (T9): a cancel, a failed or cancelled plugin, a
     * failed section, a failed or cancelled file, or a permission still missing.
     * zh-CN: 有未完成且再次应用可能完成的内容时为 true (T9): 取消, 失败或取消的插件, 失败的分区, 失败或取消的文件, 仍缺少的权限.
     */
    val retryable: Boolean
        get() = cancelled ||
            plugins.any { it.outcome == PluginOutcome.FAILED || it.outcome == PluginOutcome.CANCELLED } ||
            settings.state == SectionState.FAILED || settings.state == SectionState.CANCELLED ||
            permissions.state == SectionState.FAILED || permissions.state == SectionState.CANCELLED || permissions.missing.isNotEmpty() ||
            files.any { it.outcome == CompanionFileWriter.Outcome.FAILED || it.outcome == CompanionFileWriter.Outcome.CANCELLED }

    /** True when every part that ran ended without a problem. zh-CN: 运行的每部分都没有问题时为 true. */
    val clean: Boolean
        get() = !retryable && plugins.none { it.outcome.problem } && files.none { it.outcome == CompanionFileWriter.Outcome.REFUSED || it.outcome == CompanionFileWriter.Outcome.CONFLICT }
}
