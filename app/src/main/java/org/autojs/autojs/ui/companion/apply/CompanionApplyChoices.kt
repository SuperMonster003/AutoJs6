package org.autojs.autojs.ui.companion.apply

import org.autojs.autojs.core.companion.CompanionPackManifest.FilePolicy
import org.autojs.autojs.core.companion.CompanionPackPlanner
import org.autojs.autojs.core.pref.SettingsJson
import org.autojs.autojs.ui.settings.transfer.SettingsWizardState

/**
 * The choices of the selection page of "Apply companion pack" (docs/companion/ROADMAP.md P3.2) and the page they are on,
 * kept with the instance state of the page as JSON ([toText] / [fromText]), so a recreated page (also after its process
 * ended) comes back to the same page with the same choices once the pack is checked again. [settings] holds the state
 * of the nested category step of the settings import (categories, plugin folders, the token of a password that opened
 * sealed parts, P7.7: the password itself is never kept); [settingsImportedBefore] marks an "Apply again" after an apply
 * that imported the settings already (T9), whose settings start left out. Pure data.
 *
 * zh-CN: "应用伴生包" 选择页的选择 (ROADMAP P3.2) 及其所在页面, 以 JSON ([toText] / [fromText]) 保存在页面实例状态中, 因此页面重建 (包括进程结束后) 重新
 * 校验伴生包后回到同一页面, 选择不变. [settings] 为嵌套的设置导入分类步骤的状态 (分类, 插件目录, 打开加密部分的口令的令牌, P7.7: 口令本身从不保存);
 * [settingsImportedBefore] 表示上次应用已导入设置后的 "再次应用" (T9), 此时设置默认不选. 纯数据.
 */
data class CompanionApplyChoices(
    val page: Page = Page.SELECT,
    val useLatest: Boolean = false,
    val filePolicy: FilePolicy = FilePolicy.SKIP,
    val excludedPlugins: Set<String> = emptySet(),
    val settingsOn: Boolean = true,
    val permissionsOn: Boolean = true,
    val filesOn: Boolean = true,
    val settings: SettingsWizardState? = null,
    val settingsImportedBefore: Boolean = false,
) {

    /** The pages after the overview. zh-CN: 概览之后的页面. */
    enum class Page(val id: String) { SELECT("select"), CONFIRM("confirm") }

    /** The choices as the planner takes them (T23). zh-CN: 计划器所需的选项 (T23). */
    fun plannerChoices(): CompanionPackPlanner.Choices = CompanionPackPlanner.Choices(
        useLatest = useLatest,
        filePolicy = filePolicy,
        excludedPlugins = excludedPlugins,
        settings = settingsOn && settings?.let { it.selected.isNotEmpty() || it.selectedPlugins.isNotEmpty() } != false,
        permissions = permissionsOn,
        files = filesOn,
    )

    fun toJson(): Map<String, Any?> = linkedMapOf(
        "page" to page.id,
        "useLatest" to useLatest,
        "filePolicy" to filePolicy.id,
        "excludedPlugins" to excludedPlugins.sorted(),
        "settingsOn" to settingsOn,
        "permissionsOn" to permissionsOn,
        "filesOn" to filesOn,
        "settings" to settings?.toJson(),
        "settingsImportedBefore" to settingsImportedBefore,
    )

    fun toText(): String = SettingsJson.stringify(toJson())

    companion object {

        /**
         * The first choices for a pack: the policy the pack suggests (D13: skip unless it says overwrite), every part on,
         * except the settings after an apply that imported them ([importedBefore], T9).
         * zh-CN: 伴生包的初始选择: 采用包建议的策略 (D13: 除非包建议覆盖, 否则跳过), 全部部分都选, 但上次应用已导入设置时 ([importedBefore], T9) 不选设置.
         */
        @JvmStatic
        @JvmOverloads
        fun initial(policyHint: FilePolicy?, importedBefore: Boolean = false): CompanionApplyChoices =
            CompanionApplyChoices(filePolicy = policyHint ?: FilePolicy.SKIP, settingsOn = !importedBefore, settingsImportedBefore = importedBefore)

        /** The choices of [text], or null for none or a malformed one. zh-CN: 由文本解码, 无效时为 null. */
        @JvmStatic
        fun fromText(text: String?): CompanionApplyChoices? {
            if (text.isNullOrEmpty()) return null
            val root = try {
                SettingsJson.parse(text) as? Map<*, *>
            } catch (_: SettingsJson.SettingsJsonException) {
                null
            } ?: return null
            return CompanionApplyChoices(
                page = Page.entries.firstOrNull { it.id == root["page"] } ?: Page.SELECT,
                useLatest = root["useLatest"] == true,
                filePolicy = FilePolicy.of(root["filePolicy"] as? String),
                excludedPlugins = (root["excludedPlugins"] as? List<*>)?.filterIsInstance<String>()?.toSet().orEmpty(),
                settingsOn = root["settingsOn"] != false,
                permissionsOn = root["permissionsOn"] != false,
                filesOn = root["filesOn"] != false,
                settings = SettingsWizardState.fromJson(root["settings"]),
                settingsImportedBefore = root["settingsImportedBefore"] == true,
            )
        }
    }
}
