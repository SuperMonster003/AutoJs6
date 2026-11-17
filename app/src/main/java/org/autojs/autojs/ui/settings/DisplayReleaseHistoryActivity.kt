@file:Suppress("EnumValuesSoftDeprecate")

package org.autojs.autojs.ui.settings

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.util.Linkify
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.ScrollView
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DefaultItemAnimator
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.afollestad.materialdialogs.MaterialDialog
import io.noties.markwon.Markwon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.pref.Language
import org.autojs.autojs.core.pref.Language.Companion.getPrefLanguageOrNull
import org.autojs.autojs.theme.widget.ThemeColorToolbar
import org.autojs.autojs.ui.BaseActivity
import org.autojs.autojs.ui.settings.ReleaseHistoryRepository.Companion.Category
import org.autojs.autojs.ui.settings.ReleaseHistoryRepository.Companion.DEFAULT_FILTER
import org.autojs.autojs.ui.settings.ReleaseHistoryRepository.Companion.DEFAULT_VERSION_NAME
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs.util.DialogUtils.choiceWidgetThemeColor
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.ProcessLogger
import org.autojs.autojs.util.ViewUtils.excludePaddingClippableViewFromBottomNavigationBar
import org.autojs.autojs.util.ViewUtils.setMenuIconsColorByThemeColorLuminance
import org.autojs.autojs.util.ViewUtils.setNavigationIconColorByThemeColorLuminance
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.ActivityDisplayReleaseHistoryBinding

class DisplayReleaseHistoryActivity : BaseActivity() {

    private val repo by lazy { ReleaseHistoryRepository() }

    private lateinit var binding: ActivityDisplayReleaseHistoryBinding

    private lateinit var mAdapter: ReleaseHistoryAdapter
    private lateinit var mToolbar: ThemeColorToolbar

    private var mAllDataHandled = false
    private val mSelectedCategories = MutableStateFlow<Set<Category>>(DEFAULT_FILTER)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val binding = ActivityDisplayReleaseHistoryBinding.inflate(layoutInflater).also {
            binding = it
            mToolbar = binding.toolbar
            setContentView(it.root)
        }

        val adapter = ReleaseHistoryAdapter(this, Markwon.create(this)).also {
            mAdapter = it
        }

        binding.recycler.also {
            it.layoutManager = LinearLayoutManager(this)
            it.adapter = adapter
            it.itemAnimator = NoFadeItemAnimator().apply {
                addDuration = 200
                supportsChangeAnimations = false
            }
            it.excludePaddingClippableViewFromBottomNavigationBar()
        }

        lifecycleScope.launch {
            val pluginPackageName = intent.getStringExtra(EXTRA_PLUGIN_PACKAGE_NAME)
            if (!pluginPackageName.isNullOrBlank()) {
                loadInstalledPluginReleaseHistory(
                    packageName = pluginPackageName,
                    source = intent.getStringExtra(EXTRA_PLUGIN_SOURCE)
                        ?.let { name -> PluginIndexSource.entries.firstOrNull { it.name == name } },
                )
                return@launch
            }
            val pluginTitle = intent.getStringExtra(EXTRA_PLUGIN_TITLE)
            if (!pluginTitle.isNullOrBlank()) {
                loadPluginReleaseHistory(
                    version = intent.getStringExtra(EXTRA_PLUGIN_VERSION).orEmpty(),
                    changelogText = intent.getStringExtra(EXTRA_PLUGIN_CHANGELOG_TEXT).orEmpty(),
                    changelogUrl = intent.getStringExtra(EXTRA_PLUGIN_CHANGELOG_URL).orEmpty(),
                )
                return@launch
            }
            val language = getPrefLanguageOrNull() ?: Language.EN
            val languageTag = language.getLocalCompatibleLanguageTag()
            val urlSuffix = "app/src/main/assets-app/doc/CHANGELOG-$languageTag.md"
            val urlRaw = "https://raw.githubusercontent.com/SuperMonster003/AutoJs6/master/$urlSuffix"
            val urlBlob = "https://github.com/SuperMonster003/AutoJs6/blob/master/$urlSuffix"

            val localItems = withContext(Dispatchers.IO) {
                ReleaseHistoryRepository.readBestLocalSample(
                    context = this@DisplayReleaseHistoryActivity,
                    languageTag = languageTag,
                )
            }
            if (localItems.isNotEmpty()) {
                ProcessLogger.i("${getString(R.string.logger_ver_history_load_local_data)} (${resources.getQuantityString(R.plurals.text_items_total_sum, localItems.size, localItems.size).lowercase(Language.getPrefLanguage().locale)})")
                hideLoadingTextContainerIfNeeded()
                mAdapter.submit(localItems.toMutableList())
            } else {
                ProcessLogger.i(getString(R.string.logger_ver_history_local_data_empty))
            }

            val localItemLatestVersion = localItems.firstOrNull()?.version ?: DEFAULT_VERSION_NAME
            var onlineItemLatestVersion: String? = null
            var shouldContinueCollect = true

            repo.loadReleaseHistoryFlow(
                context = this@DisplayReleaseHistoryActivity,
                languageTag = languageTag,
                urlRaw = urlRaw,
                urlBlob = urlBlob
            ).collect { onlineItem ->
                hideLoadingTextContainerIfNeeded()
                if (!shouldContinueCollect) {
                    return@collect
                }
                if (onlineItemLatestVersion == null) {
                    onlineItemLatestVersion = onlineItem.version
                    if (ReleaseHistoryRepository.compareVersion(localItemLatestVersion, onlineItemLatestVersion) > 0) {
                        shouldContinueCollect = false
                        ProcessLogger.i(getString(R.string.logger_ver_history_local_data_newer_stop_online))
                        return@collect
                    }
                }
                mAdapter.addOrUpdate(onlineItem)
            }

            ProcessLogger.i(getString(R.string.logger_ver_history_data_loaded))
            mAllDataHandled = true
        }

        // Plugin mode: "Release history" with the plugin name below, as the usage instruction page (T54);
        // the release history of AutoJs6 itself keeps its title.
        // zh-CN: 插件模式: 标题 "发行历史", 子标题为插件名, 与使用说明页一致 (T54); AutoJs6 自己的发行历史标题不变.
        intent.getStringExtra(EXTRA_PLUGIN_TITLE)?.takeIf(String::isNotBlank)?.let { mToolbar.subtitle = it }
        setToolbarAsBack(getString(R.string.text_release_history))
    }

    /**
     * The release history of an installed plugin opened by its package name (T55): the changelog bundled in its APK is
     * shown at once (offline too), then the online changelog adds the versions the APK does not have; a version both
     * have is updated in place, never listed twice.
     * zh-CN: 按包名打开的已安装插件的发行历史 (T55): 先立即显示其 APK 内置的更新日志 (离线可用), 再由在线更新日志补上 APK 中没有的版本; 两者都有的版本
     * 原地更新, 不会重复列出.
     */
    private suspend fun loadInstalledPluginReleaseHistory(packageName: String, source: PluginIndexSource?) {
        val languageTag = ReleaseHistoryRepository.pluginLanguageTag(this)
        val bundled = withContext(Dispatchers.IO) {
            ReleaseHistoryRepository.readPluginBundledReleaseHistory(languageTag) { path ->
                PluginReleaseHistorySources.readBundled(this@DisplayReleaseHistoryActivity, packageName, path)
            }
        }
        if (bundled != null) {
            ProcessLogger.i("${getString(R.string.logger_ver_history_load_local_data)}: $packageName/assets/${bundled.first}")
            hideLoadingTextContainerIfNeeded()
            mAdapter.submit(bundled.second.toMutableList())
        } else {
            ProcessLogger.i(getString(R.string.logger_ver_history_local_data_empty))
        }
        val onlineUrls = PluginReleaseHistorySources.resolve(this, packageName, source).onlineUrls
        if (onlineUrls.isNotEmpty()) {
            repo.loadPluginReleaseHistoryFlow(this, onlineUrls).collect { item ->
                hideLoadingTextContainerIfNeeded()
                mAdapter.addOrUpdate(item)
            }
        }
        showEmptyTextIfNeeded()
        ProcessLogger.i(getString(R.string.logger_ver_history_data_loaded))
        mAllDataHandled = true
    }

    /** Keeps the loading text area with a note when nothing could be loaded. zh-CN: 什么都没有加载到时, 保留加载文本区并显示说明. */
    private fun showEmptyTextIfNeeded() {
        if (mAdapter.itemCount > 0) return
        binding.loadingText.setText(R.string.text_plugin_release_history_unavailable)
        binding.loadingContainer.isVisible = true
    }

    private suspend fun loadPluginReleaseHistory(
        version: String,
        changelogText: String,
        changelogUrl: String,
    ) {
        var targetLoaded = false
        if (changelogUrl.isNotBlank()) {
            val languageTag = ReleaseHistoryRepository.pluginLanguageTag(this)
            // Each emission is a version, not a replaceable snapshot. collectLatest cancels earlier
            // versions while hiding the loading view suspends, leaving only the last release.
            // zh-CN: 每次发送的是一个版本, 并非整份快照. 隐藏加载视图发生挂起时,
            // collectLatest 会取消之前版本的处理, 使列表只剩最后一个版本.
            repo.loadPluginReleaseHistoryFlow(this, changelogUrl, languageTag).collect { item ->
                if (ReleaseHistoryRepository.normalizeVersion(item.version) == ReleaseHistoryRepository.normalizeVersion(version) &&
                    item.lines.any(String::isNotBlank)
                ) {
                    targetLoaded = true
                }
                hideLoadingTextContainerIfNeeded()
                mAdapter.addOrUpdate(item)
            }
        }
        if (!targetLoaded && changelogText.isNotBlank()) {
            hideLoadingTextContainerIfNeeded()
            mAdapter.addOrUpdate(ReleaseHistoryRepository.inlinePluginRelease(version, changelogText))
        }
        showEmptyTextIfNeeded()
        ProcessLogger.i(getString(R.string.logger_ver_history_data_loaded))
        mAllDataHandled = true
    }

    private suspend fun hideLoadingTextContainerIfNeeded() {
        if (!binding.loadingContainer.isVisible) return
        withContext(Dispatchers.Main) {
            binding.loadingContainer.isVisible = false
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        ProcessLogger.clear()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_display_release_history, menu)
        setUpToolbarColors()
        return super.onCreateOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_expand_all -> mAdapter.expandAll()
            R.id.action_collapse_all -> mAdapter.collapseAll()
            R.id.action_filter_category -> showCategoryFilterDialog()
            R.id.action_show_logs -> showProcessLogs()
        }
        return super.onOptionsItemSelected(item)
    }

    private fun showCategoryFilterDialog() {
        if (!mAllDataHandled) {
            val dialog = MaterialDialog.Builder(this)
                .title(R.string.text_please_wait)
                .content(R.string.text_waiting_for_all_data_processing_to_complete)
                .positiveText(R.string.dialog_button_cancel)
                .positiveColorRes(R.color.dialog_button_default)
                .showAdaptive()

            lifecycleScope.launch {
                while (!mAllDataHandled && dialog.isShowing) {
                    delay(100)
                }
                dialog.dismiss()
                if (mAllDataHandled && !isFinishing) {
                    showCategoryFilterDialog()
                }
            }
            return
        }
        val categories = Category.values()
        val totalItems = categories.map { getString(it.labelRes) }
        val checkedItemsIndices = categories.indices.filter { categories[it] in mSelectedCategories.value }.toTypedArray()
        MaterialDialog.Builder(this)
            .options(
                listOf(
                    MaterialDialog.OptionMenuItemSpec(getString(R.string.dialog_button_use_default)) { dialog ->
                        dialog.setSelectedIndices(categories.indices.filter { categories[it] in DEFAULT_FILTER }.toTypedArray())
                    },
                ),
            )
            .title(R.string.text_category_filter)
            .items(totalItems)
            .itemsCallbackMultiChoice(checkedItemsIndices) { _, which, _ ->
                lifecycleScope.launch {
                    mSelectedCategories.value = which.map { categories[it] }.toSet()
                    repeatOnLifecycle(Lifecycle.State.STARTED) {
                        mSelectedCategories.collect { newFilter ->
                            mAdapter.updateFilter(newFilter)
                        }
                    }
                }
                true
            }
            .widgetThemeColor()
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .onNegative { dialog, _ -> dialog.dismiss() }
            .positiveText(R.string.dialog_button_confirm)
            .positiveColorRes(R.color.dialog_button_attraction)
            .onPositive { dialog, _ -> dialog.dismiss() }
            .autoDismiss(false)
            .showAdaptive()
    }

    private fun showProcessLogs() {
        val dialog = MaterialDialog.Builder(this)
            .title(R.string.text_process_log)
            .content(ProcessLogger.dump())
            .positiveText(R.string.dialog_button_dismiss)
            .positiveColorRes(R.color.dialog_button_default)
            .showAdaptive()

        val tv = dialog.contentView?.apply {
            autoLinkMask = Linkify.WEB_URLS
            text = text
        } ?: return

        val job = lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                ProcessLogger.flow.collect { newLine ->
                    if (!dialog.isShowing) {
                        this@repeatOnLifecycle.cancel()
                        return@collect
                    }
                    tv.append(newLine)

                    (tv.parent as? ScrollView)?.post {
                        (tv.parent as ScrollView).fullScroll(View.FOCUS_DOWN)
                    }
                }
            }
        }
        dialog.setOnDismissListener { job.cancel() }
    }

    private fun setUpToolbarColors() {
        mToolbar.setMenuIconsColorByThemeColorLuminance(this)
        mToolbar.setNavigationIconColorByThemeColorLuminance(this)
    }

    companion object {

        @JvmStatic
        fun launch(context: Context) {
            Intent(context, DisplayReleaseHistoryActivity::class.java)
                .startSafely(context)
        }

        @JvmStatic
        fun launchPlugin(
            context: Context,
            title: String,
            version: String?,
            changelogText: String?,
            changelogUrl: String?,
        ) {
            Intent(context, DisplayReleaseHistoryActivity::class.java)
                .putExtra(EXTRA_PLUGIN_TITLE, title)
                .putExtra(EXTRA_PLUGIN_VERSION, version)
                .putExtra(EXTRA_PLUGIN_CHANGELOG_TEXT, changelogText)
                .putExtra(EXTRA_PLUGIN_CHANGELOG_URL, changelogUrl)
                .startSafely(context)
        }

        /**
         * Opens the release history of the plugin [packageName] (plugin-center T55, the "Release history" entries of the
         * plugin settings page and the about page): the changelog bundled in the installed APK, then the online one.
         * [title] is the plugin name shown below the page title; [source] picks the index entry when the package is in
         * both indexes. Check [PluginReleaseHistorySources.isAvailable] first to grey an entry out.
         *
         * zh-CN: 打开插件 [packageName] 的发行历史 (plugin-center T55, 插件设置页与关于页的 "发行历史" 入口): 先内置后在线. [title] 为页面标题下方显示的插件名;
         * 该包同时在两个索引中时由 [source] 选择索引条目. 置灰入口前先用 [PluginReleaseHistorySources.isAvailable] 查询.
         */
        @JvmStatic
        fun launchPluginPackage(
            context: Context,
            packageName: String,
            title: String,
            source: PluginIndexSource?,
        ) {
            Intent(context, DisplayReleaseHistoryActivity::class.java)
                .putExtra(EXTRA_PLUGIN_PACKAGE_NAME, packageName)
                .putExtra(EXTRA_PLUGIN_TITLE, title.ifBlank { packageName })
                .putExtra(EXTRA_PLUGIN_SOURCE, source?.name)
                .startSafely(context)
        }

        private const val EXTRA_PLUGIN_PACKAGE_NAME =
            "org.autojs.autojs.ui.settings.extra.PLUGIN_PACKAGE_NAME"
        private const val EXTRA_PLUGIN_SOURCE =
            "org.autojs.autojs.ui.settings.extra.PLUGIN_SOURCE"
        private const val EXTRA_PLUGIN_TITLE =
            "org.autojs.autojs.ui.settings.extra.PLUGIN_TITLE"
        private const val EXTRA_PLUGIN_VERSION =
            "org.autojs.autojs.ui.settings.extra.PLUGIN_VERSION"
        private const val EXTRA_PLUGIN_CHANGELOG_TEXT =
            "org.autojs.autojs.ui.settings.extra.PLUGIN_CHANGELOG_TEXT"
        private const val EXTRA_PLUGIN_CHANGELOG_URL =
            "org.autojs.autojs.ui.settings.extra.PLUGIN_CHANGELOG_URL"

        class NoFadeItemAnimator : DefaultItemAnimator() {
            override fun animateAdd(holder: RecyclerView.ViewHolder): Boolean {
                // 透明度始终为 1
                holder.itemView.alpha = 1f
                // 立即回调, 结束动画
                dispatchAddFinished(holder)
                // 无需后续动画
                return false
            }
        }

    }

}
