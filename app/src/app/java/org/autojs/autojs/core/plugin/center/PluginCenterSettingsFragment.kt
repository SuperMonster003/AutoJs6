package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.os.Bundle
import android.text.format.Formatter
import android.view.View
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.center.download.PluginDownloads
import org.autojs.autojs.core.plugin.center.download.PluginPackageStores
import org.autojs.autojs.core.plugin.center.update.PluginUpdatePrefetchWorker
import org.autojs.autojs.theme.preference.MaterialPreference
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs.util.DialogUtils.toggleContentViewByItems
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs.util.ViewUtils.excludePaddingClippableViewFromBottomNavigationBar
import org.autojs.autojs6.R

class PluginCenterSettingsFragment : PreferenceFragmentCompat() {

    private var autoMountManagePreference: MaterialPreference? = null
    private var hiddenPluginManagePreference: MaterialPreference? = null
    private var packageCachePreference: MaterialPreference? = null

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.fragment_plugin_center_preferences, rootKey)
        findPreference<MaterialPreference>("agent_runtime_access")?.setOnPreferenceClickListener {
            startActivity(android.content.Intent(requireContext(), org.autojs.autojs.engine.RuntimeAgentAccessManagementActivity::class.java)); true
        }
        autoMountManagePreference = findPreference(KEY_PLUGIN_CENTER_AUTO_MOUNT_MANAGEMENT)
        hiddenPluginManagePreference = findPreference(KEY_PLUGIN_CENTER_HIDDEN_PLUGIN_MANAGEMENT)
        autoMountManagePreference?.onPreferenceClickListener = Preference.OnPreferenceClickListener {
            showAutoMountManagementDialog()
            true
        }
        hiddenPluginManagePreference?.onPreferenceClickListener = Preference.OnPreferenceClickListener {
            showHiddenPluginManagementDialog()
            true
        }
        // Prefetch update packages (plugin-center P6.1 / P6.2, D9): on schedules the daily index sync that enqueues the
        // prefetch, off cancels both.
        // zh-CN: 预下载更新包 (plugin-center P6.1 / P6.2, D9): 打开时安排每天一次的索引同步 (同步后入队预下载), 关闭时两者都取消.
        findPreference<Preference>(getString(R.string.key_plugin_center_prefetch_updates))?.onPreferenceChangeListener =
            Preference.OnPreferenceChangeListener { preference, newValue ->
                PluginUpdatePrefetchWorker.onSwitchChanged(preference.context, newValue == true)
                true
            }
        packageCachePreference = findPreference(KEY_PLUGIN_CENTER_PACKAGE_CACHE)
        packageCachePreference?.onPreferenceClickListener = Preference.OnPreferenceClickListener {
            onPackageCacheClicked()
            true
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        listView.excludePaddingClippableViewFromBottomNavigationBar()
        refreshAutoMountSummary()
        refreshHiddenPluginSummary()
    }

    override fun onResume() {
        super.onResume()
        refreshAutoMountSummary()
        refreshHiddenPluginSummary()
        refreshPackageCacheSummary()
    }

    /**
     * The usage of the package store (plugin-center P6.1, D3): everything it holds, in use or not.
     * zh-CN: 安装包仓库的占用 (plugin-center P6.1, D3): 其中的全部内容, 无论是否在用.
     */
    private fun refreshPackageCacheSummary() {
        val preference = packageCachePreference ?: return
        val app = context?.applicationContext ?: return
        lifecycleScope.launch {
            val usage = withContext(Dispatchers.IO) { PluginCenterCache.measureDownloads(PluginPackageStores.store(app)) }
            preference.summary = app.getString(R.string.summary_plugin_package_cache, Formatter.formatFileSize(app, usage.bytes + usage.keptBytes))
        }
    }

    /**
     * Clears the package store after a confirmation (plugin-center P6.1, D3). Packages that are downloading, installing,
     * held by a planned reinstall or used within the last minutes stay, as in Developer options > Clear Plugin Center cache.
     * zh-CN: 确认后清理安装包仓库 (plugin-center P6.1, D3). 正在下载, 安装, 被计划中的重新安装持有或最近几分钟内用过的安装包保留, 与 开发者选项 > 清理插件中心缓存 相同.
     */
    private fun onPackageCacheClicked() {
        val context = requireContext()
        val app = context.applicationContext
        lifecycleScope.launch {
            val usage = withContext(Dispatchers.IO) { PluginCenterCache.measureDownloads(PluginPackageStores.store(app)) }
            if (!isAdded) return@launch
            val kept = Formatter.formatFileSize(app, usage.keptBytes)
            if (usage.bytes <= 0L) {
                val text = if (usage.keptBytes > 0L) app.getString(R.string.text_plugin_package_cache_kept, kept) else app.getString(R.string.text_plugin_package_cache_empty)
                ViewUtils.showToast(context, text, true)
                refreshPackageCacheSummary()
                return@launch
            }
            val content = buildString {
                append(app.getString(R.string.content_plugin_package_cache_clear, Formatter.formatFileSize(app, usage.bytes)))
                if (usage.keptBytes > 0L) append("\n\n").append(app.getString(R.string.text_plugin_package_cache_kept, kept))
            }
            MaterialDialog.Builder(context)
                .title(R.string.text_plugin_package_cache)
                .content(content)
                .negativeText(R.string.dialog_button_cancel)
                .negativeColorRes(R.color.dialog_button_default)
                .positiveText(R.string.dialog_button_clear)
                .positiveColorRes(R.color.dialog_button_caution)
                .onPositive { _, _ -> clearPackageCache(app) }
                .widgetThemeColor()
                .showAdaptive()
        }
    }

    private fun clearPackageCache(app: Context) {
        lifecycleScope.launch {
            val freed = withContext(Dispatchers.IO) {
                PluginCenterCache.clearDownloads(PluginPackageStores.store(app)).also {
                    PluginPackageStores.log("Plugin package store cleared from the settings page: $it B.")
                }
            }
            // The rows follow what is left (T6). zh-CN: 列表行随剩余内容更新 (T6).
            PluginDownloads.refresh(app)
            ViewUtils.showToast(app, app.getString(R.string.text_plugin_package_cache_cleared, Formatter.formatFileSize(app, freed)))
            if (isAdded) refreshPackageCacheSummary()
        }
    }

    private fun refreshAutoMountSummary() {
        val count = PluginMountStore.listEnabledConfigs().size
        autoMountManagePreference?.summary = resources.getQuantityString(R.plurals.text_items_total_sum_with_colon, count, count)
    }

    private fun refreshHiddenPluginSummary() {
        val count = PluginVisibilityStore.hiddenCount(requireContext())
        hiddenPluginManagePreference?.summary = resources.getQuantityString(R.plurals.text_items_total_sum_with_colon, count, count)
    }

    private fun showAutoMountManagementDialog() {
        val context = requireContext()
        val enabledConfigs = PluginMountStore.listEnabledConfigs()

        val enabledConfigSummaries = enabledConfigs.map { config -> config.toSummary(context) }

        MaterialDialog.Builder(context)
            .title(R.string.text_plugin_auto_mount_manage)
            .content(R.string.text_no_auto_mount_plugins)
            .items(enabledConfigSummaries)
            .itemsCallback { d, _, _, text ->
                getConfigFromSummary(context, text)?.let {
                    showAutoMountPluginActions(it, d)
                }
            }
            .widgetThemeColor()
            .positiveText(R.string.dialog_button_dismiss)
            .positiveColorRes(R.color.dialog_button_default)
            .onPositive { d, _ -> d.dismiss() }
            .autoDismiss(false)
            .build()
            .apply {
                toggleContentViewByItems()
            }
            .showAdaptive()
    }

    private fun showHiddenPluginManagementDialog() {
        val context = requireContext()
        val hiddenPlugins = PluginVisibilityStore.listHidden(context)
        val summaries = hiddenPlugins.map { it.toSummary(context) }

        MaterialDialog.Builder(context)
            .title(R.string.text_plugin_hidden_manage)
            .content(R.string.text_no_hidden_plugins)
            .items(summaries)
            .itemsCallback { d, _, which, _ ->
                hiddenPlugins.getOrNull(which)?.let {
                    showHiddenPluginActions(it, d)
                }
            }
            .widgetThemeColor()
            .positiveText(R.string.dialog_button_dismiss)
            .positiveColorRes(R.color.dialog_button_default)
            .onPositive { d, _ -> d.dismiss() }
            .autoDismiss(false)
            .build()
            .apply {
                toggleContentViewByItems()
            }
            .showAdaptive()
    }

    private fun PluginMountStore.MountConfig.toSummary(context: Context): String {
        val config = this
        return listOf(
            context.getString(R.string.text_property_colon_value, context.getString(R.string.text_name), resolvePluginDisplayName(config.packageName)),
            context.getString(R.string.text_property_colon_value, context.getString(R.string.text_package_name), config.packageName),
            context.getString(R.string.text_property_colon_value, context.getString(R.string.text_mount_path), resolveMountPath(config)),
        ).joinToString("\n")
    }

    private fun PluginVisibilityStore.HiddenPlugin.toSummary(context: Context): String {
        val displayName = title?.takeIf { it.isNotBlank() } ?: resolvePluginDisplayName(packageName)
        val sourceText = when (source) {
            PluginIndexSource.OFFICIAL -> context.getString(R.string.text_plugin_library_official)
            PluginIndexSource.THIRD_PARTY -> context.getString(R.string.text_plugin_library_third_party)
            null -> context.getString(R.string.text_unknown)
        }
        return listOf(
            context.getString(R.string.text_property_colon_value, context.getString(R.string.text_name), displayName),
            context.getString(R.string.text_property_colon_value, context.getString(R.string.text_package_name), packageName),
            context.getString(R.string.text_property_colon_value, context.getString(R.string.text_source), sourceText),
        ).joinToString("\n")
    }

    private fun getConfigFromSummary(context: Context, summary: CharSequence): PluginMountStore.MountConfig? {
        val lines = summary.split("\n")
        val packageName = lines.getOrNull(1)?.substringAfter(context.getString(R.string.symbol_colon_with_blank))?.trim() ?: return null
        return PluginMountStore.getMountConfig(packageName)
    }

    private fun showAutoMountPluginActions(config: PluginMountStore.MountConfig, parentDialog: MaterialDialog? = null) {
        val context = requireContext()
        val displayName = resolvePluginDisplayName(config.packageName)
        val content = config.toSummary(context)

        MaterialDialog.Builder(context)
            .title(R.string.text_plugin_auto_mount_manage)
            .content(content)
            .neutralText(R.string.dialog_button_disable)
            .neutralColorRes(R.color.dialog_button_caution)
            .onNeutral { d, _ ->
                PluginMountStore.setEnabled(config.packageName, false)
                refreshAutoMountSummary()
                parentDialog?.items?.let {
                    it.remove(content)
                    parentDialog.notifyItemsChanged()
                    parentDialog.toggleContentViewByItems()
                }
                d.dismiss()
            }
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .onNegative { d, _ -> d.dismiss() }
            .positiveText(R.string.text_settings)
            .positiveColorRes(R.color.dialog_button_advanced_settings)
            .onPositive { _, _ ->
                PluginSettingsActivity.launch(
                    context = context,
                    packageName = config.packageName,
                    title = displayName,
                    source = PluginIndexSource.THIRD_PARTY,
                )
            }
            .autoDismiss(false)
            .show()
    }

    private fun showHiddenPluginActions(
        hiddenPlugin: PluginVisibilityStore.HiddenPlugin,
        parentDialog: MaterialDialog? = null,
    ) {
        val context = requireContext()
        val displayName = hiddenPlugin.title?.takeIf { it.isNotBlank() }
            ?: resolvePluginDisplayName(hiddenPlugin.packageName)
        val content = hiddenPlugin.toSummary(context)

        MaterialDialog.Builder(context)
            .title(R.string.text_plugin_hidden_manage)
            .content(content)
            .neutralText(R.string.text_show)
            .neutralColorRes(R.color.dialog_button_attraction)
            .onNeutral { d, _ ->
                PluginVisibilityStore.show(context, hiddenPlugin.packageName)
                refreshHiddenPluginSummary()
                parentDialog?.items?.let { items ->
                    items.remove(content)
                    parentDialog.notifyItemsChanged()
                    parentDialog.toggleContentViewByItems()
                }
                d.dismiss()
            }
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .onNegative { d, _ -> d.dismiss() }
            .positiveText(R.string.text_settings)
            .positiveColorRes(R.color.dialog_button_advanced_settings)
            .onPositive { _, _ ->
                PluginSettingsActivity.launch(
                    context = context,
                    packageName = hiddenPlugin.packageName,
                    title = displayName,
                    source = hiddenPlugin.source ?: PluginIndexSource.OFFICIAL,
                )
            }
            .autoDismiss(false)
            .show()
    }

    private fun resolveMountPath(config: PluginMountStore.MountConfig): String {
        val objectName = config.normalizedObjectName ?: PluginMountStore.defaultObjectName(config.packageName)
        val mountPoint = config.normalizedMountPoint
        return if (mountPoint.isNullOrBlank()) {
            "global.$objectName"
        } else {
            "$mountPoint.$objectName"
        }
    }

    private fun resolvePluginDisplayName(packageName: String): String {
        val pm = requireContext().packageManager
        return runCatching {
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        }.getOrNull().orEmpty().ifBlank { packageName }
    }

    companion object {
        private const val KEY_PLUGIN_CENTER_AUTO_MOUNT_MANAGEMENT = "plugin_center_auto_mount_management"
        private const val KEY_PLUGIN_CENTER_HIDDEN_PLUGIN_MANAGEMENT = "plugin_center_hidden_plugin_management"
        private const val KEY_PLUGIN_CENTER_PACKAGE_CACHE = "plugin_center_package_cache"
    }
}
