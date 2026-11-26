package org.autojs.autojs.core.plugin.center

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.SearchView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.autojs.autojs.ui.BaseActivity
import org.autojs.autojs.ui.widget.SearchViewItem
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs.util.ViewUtils.onceGlobalLayout
import org.autojs.autojs.core.plugin.guide.UpgradeGuideDocs
import org.autojs.autojs.HostUi
import org.autojs.autojs.util.ViewUtils.setMenuIconsColorByThemeColorLuminance
import org.autojs.autojs.util.ViewUtils.setNavigationIconColorByThemeColorLuminance
import org.autojs.autojs.util.ViewUtils.setTitlesTextColorByThemeColorLuminance
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.ActivityPluginCenterBinding

@SuppressLint("NotifyDataSetChanged")
class PluginCenterActivity : BaseActivity() {

    private lateinit var binding: ActivityPluginCenterBinding

    private var searchViewItem: SearchViewItem? = null
    private var initialQuery: String? = null
    private var sourceScope: PluginIndexSource? = null
    private var variantDisplayMode: PluginVariantDisplayMode = PluginVariantDisplayMode.STANDARD

    // "Update all (N)" of the overflow menu (plugin-center P5.3, D8), kept in step with the banner by the list Fragment.
    // zh-CN: 溢出菜单的 "全部更新 (N)" (plugin-center P5.3, D8), 由列表 Fragment 与横幅保持一致.
    private var updateAllMenuItem: MenuItem? = null

    // "Deferred plugins (N)" of the overflow menu (plugin-center P23.2), kept in step by the list Fragment.
    // zh-CN: 溢出菜单的 "暂缓的插件 (N)" (plugin-center P23.2), 由列表 Fragment 保持同步.
    private var deferredMenuItem: MenuItem? = null

    // Back ends a selection of the list first (plugin-center P25, T124); the callback is enabled only meanwhile.
    // zh-CN: 返回键先结束列表的选择 (plugin-center P25, T124); 回调只在选择期间启用.
    private val selectionBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (centerFragment()?.exitSelection() == true) return
            isEnabled = false
            onBackPressedDispatcher.onBackPressed()
        }
    }

    private val pickApkLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        lifecycleScope.launch {
            PluginInstaller.installFromFileUriWithPrompt(this@PluginCenterActivity, uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        org.autojs.autojs.ui.settings.ThreeStoveAgentGuide(this)

        variantDisplayMode = intent.getStringExtra(EXTRA_VARIANT_DISPLAY_MODE)
            ?.runCatching { PluginVariantDisplayMode.valueOf(this) }
            ?.getOrNull()
            ?: PluginVariantDisplayMode.STANDARD
        initialQuery = intent.getStringExtra(EXTRA_INITIAL_QUERY)?.takeIf { it.isNotBlank() }
        sourceScope = intent.getStringExtra(EXTRA_SOURCE_SCOPE)
            ?.runCatching { PluginIndexSource.valueOf(this) }
            ?.getOrNull()
        if (variantDisplayMode == PluginVariantDisplayMode.ADDITIONAL_ONLY || variantDisplayMode == PluginVariantDisplayMode.DEFERRED) {
            sourceScope = PluginIndexSource.OFFICIAL
        }

        binding = ActivityPluginCenterBinding.inflate(layoutInflater).also {
            setContentView(it.root)
        }

        onBackPressedDispatcher.addCallback(this, selectionBackCallback)
        supportFragmentManager.registerFragmentLifecycleCallbacks(object : FragmentManager.FragmentLifecycleCallbacks() {
            override fun onFragmentViewCreated(fm: FragmentManager, f: Fragment, v: View, savedInstanceState: Bundle?) {
                (f as? PluginCenterFragment)?.onSelectionActiveChanged = { active -> selectionBackCallback.isEnabled = active }
                // The search box shows the query of the active pane (docs/multi-column/ROADMAP.md T45).
                // zh-CN: 搜索框显示活动栏的搜索词 (docs/multi-column/ROADMAP.md T45).
                (f as? PluginCenterFragment)?.onActiveQueryChanged = { query -> searchViewItem?.showQuerySilently(query) }
            }
        }, false)

        // A recreated page (rotation, a restored process) keeps the list Fragment its FragmentManager restored; replacing it
        // would build that one's view, load once more and end its pin session when removed, which consumed the pins (Q32).
        // zh-CN: 重建的页面 (旋转, 恢复的进程) 沿用 FragmentManager 恢复的列表 Fragment; 若替换它, 被恢复的实例会建立视图, 多加载一次,
        // 并在被移除时结束其置顶会话, 从而消耗置顶 (Q32).
        if (supportFragmentManager.findFragmentById(R.id.fragment_plugin_center) == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(
                    R.id.fragment_plugin_center,
                    PluginCenterFragment.newInstance(sourceScope, variantDisplayMode, initialQuery),
                )
                .commit()
        }

        val titleRes = when {
            variantDisplayMode == PluginVariantDisplayMode.ADDITIONAL_ONLY -> R.string.text_plugin_additional_variants
            variantDisplayMode == PluginVariantDisplayMode.DEFERRED -> R.string.text_plugin_deferred_plugins
            sourceScope == PluginIndexSource.OFFICIAL -> R.string.text_plugin_library_official
            sourceScope == PluginIndexSource.THIRD_PARTY -> R.string.text_plugin_library_third_party
            else -> R.string.text_plugin_center
        }

        setToolbarAsBack(titleRes)

        if (savedInstanceState == null) {
            intent.getStringArrayExtra(EXTRA_WIZARD_PRESELECT)?.toSet()?.takeIf { it.isNotEmpty() }?.let { preselect ->
                HostUi.delegate.showPluginInstallWizard(this, lifecycleScope, preselect)
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.menu_plugin_center, menu)
        val scopedMode = sourceScope != null
        menu?.findItem(R.id.action_add)?.isVisible = !scopedMode
        menu?.findItem(R.id.action_filter)?.isVisible = !scopedMode
        menu?.findItem(R.id.action_global_settings)?.isVisible = !scopedMode
        updateAllMenuItem = menu?.findItem(R.id.action_update_all)?.also { it.isVisible = !scopedMode }
        renderUpdateAllMenuItem(centerFragment()?.updatableCount ?: 0)
        // "Other plugin variants" and "Deferred plugins" on the pages of the whole list and of the official library, not on
        // the pages they open themselves (plugin-center P23.2).
        // zh-CN: "其他插件变体" 与 "暂缓的插件" 显示在完整列表与官方插件库的页面上, 不显示在它们各自打开的页面上 (plugin-center P23.2).
        val showsSubPages = variantDisplayMode == PluginVariantDisplayMode.STANDARD && sourceScope != PluginIndexSource.THIRD_PARTY
        menu?.findItem(R.id.action_additional_plugin_variants)?.isVisible = showsSubPages
        deferredMenuItem = menu?.findItem(R.id.action_deferred_plugins)?.also { it.isVisible = showsSubPages }
        renderDeferredMenuItem(centerFragment()?.deferredCount)
        setUpSearchMenuItem(menu)
        setUpToolbarColors()
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        val center = supportFragmentManager.findFragmentById(R.id.fragment_plugin_center) as? PluginCenterFragment

        return when (item.itemId) {
            R.id.action_plugin_install_wizard -> {
                HostUi.delegate.showPluginInstallWizard(this, lifecycleScope, emptySet())
                true
            }
            R.id.action_install_from_official_library -> {
                launch(this, PluginIndexSource.OFFICIAL)
                true
            }
            R.id.action_install_from_third_party_library -> {
                launch(this, PluginIndexSource.THIRD_PARTY)
                true
            }
            R.id.action_install_from_local_file -> {
                PluginInstallActions.installFromLocalFile(pickApkLauncher)
                true
            }
            R.id.action_install_from_url -> {
                PluginInstallActions.showInstallFromUrlDialog(this, lifecycleScope)
                true
            }
            R.id.action_search -> {
                // Handled by SearchViewItem.
                // zh-CN: 由 SearchViewItem 处理.
                super.onOptionsItemSelected(item)
            }
            R.id.action_update_all -> {
                center?.showUpdateAll()
                true
            }
            R.id.action_sort -> {
                PluginCenterDialogs(this).showSortDialog(center)
                true
            }
            R.id.action_filter -> {
                PluginCenterDialogs(this).showFilterDialog(center)
                true
            }
            R.id.action_columns -> {
                center?.showColumnsDialog() ?: PluginCenterColumns.showDialog(this) {}
                true
            }
            R.id.action_additional_plugin_variants -> {
                launchAdditionalVariants(this)
                true
            }
            R.id.action_deferred_plugins -> {
                launchDeferred(this)
                true
            }
            R.id.action_show_logs -> {
                PluginCenterDialogs(this).showProcessLogs()
                true
            }
            R.id.action_global_settings -> {
                PluginCenterSettingsActivity.launch(this)
                true
            }
            R.id.action_upgrade_guide -> {
                UpgradeGuideDocs.open(this)
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    /**
     * "Update all (N)", disabled while nothing can be updated (D8); the menu is not rebuilt, so an open search stays open.
     * zh-CN: "全部更新 (N)", 没有可更新的插件时禁用 (D8); 不重建菜单, 因此展开的搜索保持展开.
     */
    fun renderUpdateAllMenuItem(count: Int) {
        val item = updateAllMenuItem ?: return
        item.title = getString(R.string.text_plugin_update_all_with_count, count)
        item.isEnabled = count > 0
    }

    /**
     * "Deferred plugins (N)", disabled while there are none, without a number while unknown (plugin-center P23.2, Q205).
     * zh-CN: "暂缓的插件 (N)", 没有暂缓插件时禁用, 数量未知时不带数字 (plugin-center P23.2, Q205).
     */
    fun renderDeferredMenuItem(count: Int?) {
        val item = deferredMenuItem ?: return
        item.title = PluginDeferredPage.menuTitle(this, count)
        item.isEnabled = PluginDeferredPage.isMenuEnabled(count)
    }

    private fun centerFragment(): PluginCenterFragment? = supportFragmentManager.findFragmentById(R.id.fragment_plugin_center) as? PluginCenterFragment

    private fun setUpSearchMenuItem(menu: Menu?) {
        val m = menu ?: return
        val searchMenuItem = m.findItem(R.id.action_search) ?: return

        searchViewItem = object : SearchViewItem(this, searchMenuItem) {
            override fun onMenuItemActionExpand(item: MenuItem?): Boolean {
                binding.toolbar.onceGlobalLayout { setUpToolbarColors() }
                return super.onMenuItemActionExpand(item)
            }
        }.apply {
            setQueryCallback(object : SearchView.OnQueryTextListener {
                override fun onQueryTextSubmit(query: String?) = true.also { submitQueryToFragment(query) }
                override fun onQueryTextChange(newText: String?) = true.also { submitQueryToFragment(newText) }
            })
        }
    }

    private fun submitQueryToFragment(query: String?) {
        val center = supportFragmentManager.findFragmentById(R.id.fragment_plugin_center) as? PluginCenterFragment ?: return
        center.setQuery(query)
    }

    private fun setUpToolbarColors() {
        binding.toolbar.setMenuIconsColorByThemeColorLuminance(this)
        binding.toolbar.setNavigationIconColorByThemeColorLuminance(this)
        binding.toolbar.setTitlesTextColorByThemeColorLuminance(this)
        searchViewItem?.setColorsByThemeColorLuminance()
    }

    override fun onDestroy() {
        super.onDestroy()
        searchViewItem = null
    }

    companion object {
        private const val EXTRA_SOURCE_SCOPE = "extra_source_scope"
        private const val EXTRA_VARIANT_DISPLAY_MODE = "extra_variant_display_mode"
        private const val EXTRA_INITIAL_QUERY = "extra_initial_query"
        private const val EXTRA_WIZARD_PRESELECT = "extra_wizard_preselect"

        @JvmOverloads
        fun launch(
            context: Context,
            sourceScope: PluginIndexSource? = null,
            initialQuery: String? = null,
        ) {
            Intent(context, PluginCenterActivity::class.java).apply {
                if (sourceScope != null) {
                    putExtra(EXTRA_SOURCE_SCOPE, sourceScope.name)
                }
                initialQuery?.takeIf { it.isNotBlank() }?.let {
                    putExtra(EXTRA_INITIAL_QUERY, it)
                }
            }.startSafely(context)
        }

        /**
         * Opens the Plugin center with the plugin install wizard on top, [packageNames] selected
         * (docs/feedback-680/ROADMAP.md T7). Adds FLAG_ACTIVITY_NEW_TASK for a non-activity [context].
         * zh-CN: 打开插件中心并在其上打开插件安装向导, 预选 [packageNames] (docs/feedback-680/ROADMAP.md T7). [context] 不是 Activity 时加 FLAG_ACTIVITY_NEW_TASK.
         */
        @JvmStatic
        fun launchInstallWizard(context: Context, packageNames: Collection<String>) {
            installWizardIntent(context, packageNames)
                .apply { if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                .startSafely(context)
        }

        /** The intent of [launchInstallWizard], also used by notifications. zh-CN: [launchInstallWizard] 的 Intent, 通知也用它. */
        @JvmStatic
        fun installWizardIntent(context: Context, packageNames: Collection<String>): Intent =
            Intent(context, PluginCenterActivity::class.java)
                .putExtra(EXTRA_WIZARD_PRESELECT, packageNames.distinct().toTypedArray())

        fun launchAdditionalVariants(context: Context) {
            Intent(context, PluginCenterActivity::class.java)
                .putExtra(EXTRA_SOURCE_SCOPE, PluginIndexSource.OFFICIAL.name)
                .putExtra(EXTRA_VARIANT_DISPLAY_MODE, PluginVariantDisplayMode.ADDITIONAL_ONLY.name)
                .startSafely(context)
        }

        /**
         * Opens the "Deferred plugins" page (plugin-center P23.2): the deferred entries of the official index, which cannot
         * be installed.
         * zh-CN: 打开 "暂缓的插件" 页面 (plugin-center P23.2): 官方索引的暂缓条目, 不能安装.
         */
        fun launchDeferred(context: Context) {
            deferredIntent(context).startSafely(context)
        }

        /** The intent of [launchDeferred]; tests start it. zh-CN: [launchDeferred] 的 Intent; 测试用它启动. */
        @JvmStatic
        fun deferredIntent(context: Context): Intent =
            Intent(context, PluginCenterActivity::class.java)
                .putExtra(EXTRA_SOURCE_SCOPE, PluginIndexSource.OFFICIAL.name)
                .putExtra(EXTRA_VARIANT_DISPLAY_MODE, PluginVariantDisplayMode.DEFERRED.name)
    }
}
