package org.autojs.autojs.ui.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.app.tool.McpServerTool
import org.autojs.autojs.core.plugin.center.PluginAuthorizedState
import org.autojs.autojs.core.plugin.center.PluginDefaultEnabledPolicy
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.center.PluginSettingsActivity
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs6.R
import org.autojs.plugin.mcp.server.api.McpServerActions
import org.autojs.plugin.mcp.server.api.McpServerIds

/** Both host entry points use the same explicit, permission-checked activity contract. */
object McpServerSettingsLauncher {
    @Suppress("DEPRECATION")
    fun launch(context: Context) {
        if (runCatching { context.packageManager.getPackageInfo(McpServerIds.DEFAULT_PACKAGE_NAME, 0) }.isFailure) {
            McpServerTool.openPluginCenter(context)
            return
        }
        val authorizedState = runCatching { PluginTrustManager.resolveTrustInfo(context, McpServerIds.DEFAULT_PACKAGE_NAME).authorizedState }.getOrNull()
        if (!opensPluginSettings(authorizedState) { PluginEnableStore.isEnabled(context, McpServerIds.DEFAULT_PACKAGE_NAME, it) }) {
            PluginSettingsActivity.launch(context, McpServerIds.DEFAULT_PACKAGE_NAME, "MCP Server", source = PluginIndexSource.OFFICIAL)
            return
        }
        val query = Intent(McpServerActions.OPEN_SETTINGS).addCategory(Intent.CATEGORY_DEFAULT).setPackage(McpServerIds.DEFAULT_PACKAGE_NAME)
        val entries = context.packageManager.queryIntentActivities(query, PackageManager.MATCH_DEFAULT_ONLY)
            .mapNotNull { it.activityInfo }
            .filter { it.packageName == McpServerIds.DEFAULT_PACKAGE_NAME && it.exported && it.enabled &&
                it.applicationInfo.enabled && it.permission == McpServerActions.PLUGIN_PERMISSION }
            .map { ComponentName(it.packageName, it.name) }.distinct()
        val launched = entries.singleOrNull()?.let { query.setComponent(it).startSafely(context, true) } == true
        if (!launched) MaterialDialog.Builder(context)
            .title(R.string.text_mcp_server)
            .content(R.string.prompt_mcp_server_settings_unavailable)
            .negativeText(R.string.dialog_button_cancel)
            .positiveText(R.string.text_plugin_center)
            .onPositive { _, _ -> McpServerTool.openPluginCenter(context) }
            .show()
    }

    /**
     * Whether the settings entry opens the plugin's own settings page rather than the host's generic plugin page: the
     * plugin is authorized and enabled in Plugin Center. Without a saved record, "enabled" follows
     * [PluginDefaultEnabledPolicy] like the drawer switch and the MCP Server inspection, so an official MCP Server counts
     * as enabled. A fixed default of false sent every user who never touched the Plugin Center switch to the generic page
     * (MCP Server issue #3, issues P20). [isEnabled] receives that default and returns the effective state.
     * zh-CN: 设置入口是否打开插件自己的设置页而不是宿主的通用插件页: 插件已授权且在插件中心已启用. 没有已保存的记录时, "已启用"
     * 与抽屉开关及 MCP Server 检查一样按 [PluginDefaultEnabledPolicy] 判断, 因此官方 MCP Server 视为已启用. 此前固定的默认值 false
     * 让从未动过插件中心开关的用户一律落到通用页 (MCP Server issue #3, issues P20). [isEnabled] 接收该默认值并返回实际状态.
     */
    internal fun opensPluginSettings(authorizedState: PluginAuthorizedState?, isEnabled: (defaultEnabled: Boolean) -> Boolean): Boolean {
        if (authorizedState == null || authorizedState == PluginAuthorizedState.REQUIRED) return false
        return isEnabled(PluginDefaultEnabledPolicy.isEnabledByDefault(McpServerIds.ENGINE, authorizedState))
    }
}
