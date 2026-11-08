package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import androidx.annotation.StringRes
import org.autojs.autojs.core.plugin.terminal.ThreeShellTerminalOfficialPlugin
import org.autojs.autojs6.R
import org.autojs.plugin.mcp.server.api.McpServerActions
import org.autojs.plugin.mcp.server.api.McpServerIds
import org.autojs.plugin.terminal.api.TerminalActions
import org.autojs.plugin.three.stove.agent.api.ThreeStoveAgentIds

/** An activity of a plugin package, without the Android types, so that resolution runs on the JVM. */
internal data class PluginEntryComponent(val packageName: String, val className: String)

/** One activity answering a settings action, as the package manager reports it. */
internal data class PluginEntryCandidate(
    val component: PluginEntryComponent,
    val exported: Boolean,
    val enabled: Boolean,
    val permission: String?,
)

/** What the plugin settings page asks the package manager; [AndroidPluginEntryQueries] in the app, fakes in tests. */
internal interface PluginEntryQueries {
    /** The value of the `org.autojs.plugin.SETTINGS_ACTION` application meta-data, or null. */
    fun settingsActionMetaData(packageName: String): String?

    /** The enabled activities of [packageName] answering [action] with the default category. */
    fun activitiesFor(packageName: String, action: String): List<PluginEntryCandidate>

    /** The activity `getLaunchIntentForPackage` starts, or null when the plugin has no launcher entry. */
    fun launcher(packageName: String): PluginEntryComponent?
}

internal enum class PluginSettingsEntryOrigin {
    /** Declared by the plugin through the `org.autojs.plugin.SETTINGS_ACTION` meta-data. */
    META_DATA,

    /** The settings contract of an official plugin released before the meta-data existed. */
    OFFICIAL,
}

internal data class PluginSettingsEntry(
    val component: PluginEntryComponent,
    val action: String,
    val origin: PluginSettingsEntryOrigin,
)

/**
 * The two rows of the "Launch" group of the plugin settings page: the plugin's own settings page
 * (shown only when one resolves) and its launch page.
 */
internal data class PluginEntryResolution(
    val settings: PluginSettingsEntry?,
    val launcher: PluginEntryComponent?,
) {
    val showsSettingsRow: Boolean get() = settings != null

    /** A launcher that is the settings activity itself is not listed twice. */
    val showsLaunchRow: Boolean get() = settings == null || launcher != null && launcher != settings.component

    /** Without either entry the launch row stays as a disabled "No launch page for current plugin" row. */
    val launchRowEnabled: Boolean get() = launcher != null
}

/**
 * Resolves the settings page of a plugin for the plugin settings page of Plugin Center
 * (feedback-680 P12, D15): (1) the action named by the `org.autojs.plugin.SETTINGS_ACTION`
 * meta-data, (2) the settings contract of MCP Server and 3-Shell Terminal by package name, for
 * versions without the meta-data (3-Stove Agent's existing entry is its launcher, which the launch
 * row already opens), (3) the launcher entry, listed as the launch row.
 *
 * An action resolves when exactly one exported, enabled activity of the plugin package answers it
 * with the default category; a meta-data entry may be unprotected or protected by
 * `org.autojs.permission.PLUGIN`, an official one must be protected by it.
 */
internal object PluginSettingsEntryResolver {

    const val META_DATA_SETTINGS_ACTION = "org.autojs.plugin.SETTINGS_ACTION"

    const val PLUGIN_PERMISSION = "org.autojs.permission.PLUGIN"

    internal data class OfficialSettingsContract(val action: String, val permission: String)

    /** Official plugins whose settings page answered a fixed action before the meta-data existed. */
    internal val officialContracts: Map<String, OfficialSettingsContract> = mapOf(
        McpServerIds.DEFAULT_PACKAGE_NAME to OfficialSettingsContract(McpServerActions.OPEN_SETTINGS, McpServerActions.PLUGIN_PERMISSION),
        ThreeShellTerminalOfficialPlugin.PACKAGE_NAME to OfficialSettingsContract(TerminalActions.OPEN_SETTINGS, TerminalActions.PLUGIN_PERMISSION),
    )

    fun resolve(packageName: String, queries: PluginEntryQueries): PluginEntryResolution {
        val settings = metaDataEntry(packageName, queries) ?: officialEntry(packageName, queries)
        val launcher = runCatching { queries.launcher(packageName) }.getOrNull()
        return PluginEntryResolution(settings, launcher)
    }

    @StringRes
    fun summaryOf(packageName: String): Int = when (packageName) {
        McpServerIds.DEFAULT_PACKAGE_NAME -> R.string.summary_plugin_settings_page_mcp_server
        ThreeShellTerminalOfficialPlugin.PACKAGE_NAME -> R.string.summary_plugin_settings_page_terminal
        ThreeStoveAgentIds.DEFAULT_PACKAGE_NAME -> R.string.summary_plugin_settings_page_three_stove_agent
        else -> R.string.summary_plugin_settings_page_default
    }

    private fun metaDataEntry(packageName: String, queries: PluginEntryQueries): PluginSettingsEntry? {
        val action = runCatching { queries.settingsActionMetaData(packageName) }.getOrNull()
            ?.trim()?.takeIf(String::isNotEmpty) ?: return null
        val component = single(packageName, action, queries) { it == null || it == PLUGIN_PERMISSION } ?: return null
        return PluginSettingsEntry(component, action, PluginSettingsEntryOrigin.META_DATA)
    }

    private fun officialEntry(packageName: String, queries: PluginEntryQueries): PluginSettingsEntry? {
        val contract = officialContracts[packageName] ?: return null
        val component = single(packageName, contract.action, queries) { it == contract.permission } ?: return null
        return PluginSettingsEntry(component, contract.action, PluginSettingsEntryOrigin.OFFICIAL)
    }

    private fun single(
        packageName: String,
        action: String,
        queries: PluginEntryQueries,
        acceptsPermission: (String?) -> Boolean,
    ): PluginEntryComponent? = runCatching { queries.activitiesFor(packageName, action) }.getOrDefault(emptyList())
        .filter { it.component.packageName == packageName && it.exported && it.enabled && acceptsPermission(it.permission) }
        .map { it.component }
        .distinct()
        .singleOrNull()
}

/** The package manager behind [PluginEntryQueries]. */
internal class AndroidPluginEntryQueries(context: Context) : PluginEntryQueries {

    private val packageManager: PackageManager = context.packageManager

    override fun settingsActionMetaData(packageName: String): String? {
        val info: ApplicationInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong()))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA)
        }
        @Suppress("DEPRECATION")
        return info.metaData?.get(PluginSettingsEntryResolver.META_DATA_SETTINGS_ACTION) as? String
    }

    override fun activitiesFor(packageName: String, action: String): List<PluginEntryCandidate> {
        val intent = Intent(action).addCategory(Intent.CATEGORY_DEFAULT).setPackage(packageName)
        val resolved: List<ResolveInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        return resolved.mapNotNull { it.activityInfo }.map { activity ->
            PluginEntryCandidate(
                component = PluginEntryComponent(activity.packageName, activity.name),
                exported = activity.exported,
                enabled = activity.enabled && activity.applicationInfo.enabled,
                permission = activity.permission,
            )
        }
    }

    override fun launcher(packageName: String): PluginEntryComponent? =
        packageManager.getLaunchIntentForPackage(packageName)?.component?.let { PluginEntryComponent(it.packageName, it.className) }
}

/** The explicit intent that opens [PluginSettingsEntry]. */
internal fun PluginSettingsEntry.toIntent(): Intent = Intent(action)
    .addCategory(Intent.CATEGORY_DEFAULT)
    .setClassName(component.packageName, component.className)
