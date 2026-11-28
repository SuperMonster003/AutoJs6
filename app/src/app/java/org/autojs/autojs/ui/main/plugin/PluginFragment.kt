package org.autojs.autojs.ui.main.plugin

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.app.Activity
import android.content.SharedPreferences
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.marginBottom
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.commit
import androidx.lifecycle.lifecycleScope
import com.afollestad.materialdialogs.MaterialDialog
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.tabs.TabLayout
import io.reactivex.android.schedulers.AndroidSchedulers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.autojs.autojs.core.pref.Pref
import org.autojs.autojs.core.plugin.center.PluginCenterActivity
import org.autojs.autojs.core.plugin.center.PluginCenterColumns
import org.autojs.autojs.core.plugin.center.PluginCenterDialogs
import org.autojs.autojs.core.plugin.center.PluginCenterFragment
import org.autojs.autojs.core.plugin.center.PluginCenterSettingsActivity
import org.autojs.autojs.core.plugin.center.PluginDeferredPage
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.center.PluginInstallActions
import org.autojs.autojs.core.plugin.center.PluginInstaller
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardDialog
import org.autojs.autojs.tool.SimpleObserver
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.ui.main.QueryEvent
import org.autojs.autojs.ui.main.ViewPagerFragment
import org.autojs.autojs.ui.main.plugin.PluginFloatingActionMenu.OnFloatingActionButtonClickListener
import org.autojs.autojs.ui.widget.ScrollAwareFABBehavior
import org.autojs.autojs6.R
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe

/**
 * Created by SuperMonster003 on Jan 17, 2026.
 */
class PluginFragment : ViewPagerFragment(0), OnFloatingActionButtonClickListener {

    private val mPickApkLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        lifecycleScope.launch {
            PluginInstaller.installFromFileUriWithPrompt(requireContext(), uri)
        }
    }

    private var mFloatingActionMenu: PluginFloatingActionMenu? = null
    private var mIsCurrentPagePlugins = false
    private var mPluginCenterInitJob: Job? = null
    private var mPluginCenterCreationRequested = false
    private var mNightModeRefreshJob: Job? = null

    // Whether a selection of the list hid the floating button, which shows again when it ends (plugin-center P25, T125).
    // zh-CN: 列表的选择是否隐藏了悬浮按钮, 选择结束时重新显示 (plugin-center P25, T125).
    private var mFabHiddenBySelection = false

    private val mNightModePrefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (!isAdded || view == null) return@OnSharedPreferenceChangeListener
        val context = requireContext()
        val nightModeKeys = setOf(
            context.getString(R.string.key_night_mode),
            context.getString(R.string.key_night_mode_enabled),
            context.getString(R.string.key_auto_night_mode_enabled),
        )
        if (key in nightModeKeys) {
            schedulePluginCenterNightModeRefresh()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        EventBus.getDefault().register(this)
        childFragmentManager.registerFragmentLifecycleCallbacks(object : FragmentManager.FragmentLifecycleCallbacks() {
            override fun onFragmentViewCreated(fm: FragmentManager, f: Fragment, v: View, savedInstanceState: Bundle?) {
                (f as? PluginCenterFragment)?.onSelectionActiveChanged = ::onPluginSelectionActiveChanged
                // The floating bar of the multi-column settings stays above the floating button (docs/multi-column/ROADMAP.md T9).
                // zh-CN: 多栏显示浮动条位于悬浮按钮之上 (docs/multi-column/ROADMAP.md T9).
                (f as? PluginCenterFragment)?.multiColumnObstacles = { listOf(fab) }
                // The search box of the toolbar shows the query of the active pane (docs/multi-column/ROADMAP.md T45).
                // zh-CN: 工具栏的搜索框显示活动栏的搜索词 (docs/multi-column/ROADMAP.md T45).
                (f as? PluginCenterFragment)?.onActiveQueryChanged = { query ->
                    if (isShown) (activity as? MainActivity)?.showSearchQuerySilently(query)
                }
            }
        }, false)
    }

    private fun onPluginSelectionActiveChanged(active: Boolean) {
        if (view == null) return
        if (active) {
            mFloatingActionMenu?.let { if (it.isExpanded) it.collapse() }
            if (fab.isOrWillBeShown) {
                fab.hide()
                mFabHiddenBySelection = true
            }
        } else if (mFabHiddenBySelection) {
            mFabHiddenBySelection = false
            if (mIsCurrentPagePlugins) fab.show()
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return inflater.inflate(R.layout.fragment_plugin, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        (activity as? MainActivity)?.apply {
            val tabLayout: TabLayout = findViewById(R.id.tab)
            val pluginsTag = tabLayout.getTabAt(pluginsIndex)
            pluginsTag?.view?.let { setTabViewClickListeners(it) }
        }

        if (mIsCurrentPagePlugins) {
            schedulePluginCenterInitialization()
        }
    }

    private fun setTabViewClickListeners(tabView: TabLayout.TabView) {
        tabView.setOnLongClickListener { if (mIsCurrentPagePlugins) true.also { toggleFabVisibility() } else false }
    }

    private fun toggleFabVisibility() {
        val behavior = (fab.layoutParams as? CoordinatorLayout.LayoutParams)?.behavior as? ScrollAwareFABBehavior

        when {
            behavior == null || fab.translationY == 0f -> {
                if (fab.isShown) fab.hide() else fab.show()
            }
            else -> fab.animate()
                .translationY(0f)
                .setDuration(ScrollAwareFABBehavior.DURATION)
                .setListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        behavior.setHidden(false)
                    }
                })
                .start()
        }
    }

    override fun onFabClick(fab: FloatingActionButton) {
        initFloatingActionMenuIfNeeded(fab).run { if (isExpanded) collapse() else expand() }
    }

    // Back ends a selection of the list first (plugin-center P25, T124). zh-CN: 返回键先结束列表的选择 (plugin-center P25, T124).
    override fun onBackPressed(activity: Activity) = findPluginCenterFragment()?.exitSelection() == true

    private fun initFloatingActionMenuIfNeeded(fab: FloatingActionButton): PluginFloatingActionMenu {
        return mFloatingActionMenu ?: requireActivity().findViewById<PluginFloatingActionMenu>(R.id.plugin_floating_action_menu).also { menu ->
            val locFab = IntArray(2)
            fab.getLocationOnScreen(locFab)
            menu.state
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(object : SimpleObserver<Boolean?>() {
                    override fun onNext(expanding: Boolean) {
                        fab.animate()
                            .rotation((if (expanding) 45 else 0).toFloat())
                            .setDuration(300)
                            .start()
                    }
                })
            menu.setOnFloatingActionButtonClickListener(this)
            menu.layoutParams.runCatching {
                javaClass.getField("bottomMargin").setInt(this, fab.marginBottom)
            }
            menu.setToggleFab(fab, locFab)
            mFloatingActionMenu = menu
        }
    }

    override fun onPageShow() {
        super.onPageShow()
        mIsCurrentPagePlugins = true
        findPluginCenterFragment()?.onAttentionSessionStarted()
        fab.setOnLongClickListener {
            mFloatingActionMenu?.let { menu -> if (menu.isExpanded) menu.collapse() }
            PluginCenterActivity.launch(requireContext())
            true
        }
        schedulePluginCenterInitialization()
    }

    override fun onPageHide() {
        super.onPageHide()
        clearSearch()
        mFloatingActionMenu?.let { if (it.isExpanded) it.collapse() }
        fab.setOnLongClickListener(null)
        mIsCurrentPagePlugins = false
        // Leaving the tab ends the selection (T124). zh-CN: 离开标签即结束选择 (T124).
        findPluginCenterFragment()?.exitSelection()
        findPluginCenterFragment()?.onAttentionSessionEnded()
        cancelPluginCenterInitialization()
        cancelPluginCenterNightModeRefresh()
    }

    override fun onPageSettled() {
        super.onPageSettled()
        if (mIsCurrentPagePlugins) {
            schedulePluginCenterInitialization()
        }
    }

    @Subscribe
    fun onQuerySummit(event: QueryEvent) {
        // Tab selection can hide this page before the toolbar sends its collapse event.
        // zh-CN: 标签切换可能先隐藏本页, 再由工具栏发送搜索收起事件.
        if (event === QueryEvent.CLEAR) {
            clearSearch()
            return
        }
        if (!isShown) {
            return
        }

        val child = findPluginCenterFragment() ?: return

        if (event === QueryEvent.FIND_FORWARD) {
            return
        }
        if (event === QueryEvent.FIND_BACKWARD) {
            return
        }

        child.setQuery(event.query)
    }

    private fun clearSearch() {
        findPluginCenterFragment()?.setQuery(null)
    }

    override fun onStart() {
        super.onStart()
        Pref.registerOnSharedPreferenceChangeListener(mNightModePrefListener)
    }

    override fun onStop() {
        super.onStop()
        Pref.get().unregisterOnSharedPreferenceChangeListener(mNightModePrefListener)
        cancelPluginCenterInitialization()
        cancelPluginCenterNightModeRefresh()
    }

    private fun schedulePluginCenterInitialization() {
        if (!mIsCurrentPagePlugins || !isAdded || view == null) return
        mPluginCenterInitJob?.cancel()
        mPluginCenterInitJob = viewLifecycleOwner.lifecycleScope.launch {
            if (!mIsCurrentPagePlugins || !isAdded || view == null) return@launch
            when (ensurePluginCenterFragment()) {
                PluginCenterEnsureResult.EXISTS -> schedulePluginCenterNightModeRefresh()
                PluginCenterEnsureResult.CREATED,
                PluginCenterEnsureResult.PENDING,
                    -> Unit
            }
        }
    }

    private fun ensurePluginCenterFragment(): PluginCenterEnsureResult {
        if (findPluginCenterFragment() != null) return PluginCenterEnsureResult.EXISTS
        if (mPluginCenterCreationRequested) return PluginCenterEnsureResult.PENDING

        mPluginCenterCreationRequested = true
        childFragmentManager.commit {
            setReorderingAllowed(true)
            replace(R.id.plugin_center_container, PluginCenterFragment(), TAG_PLUGIN_CENTER)
            runOnCommit {
                mPluginCenterCreationRequested = false
            }
        }
        return PluginCenterEnsureResult.CREATED
    }

    // Null until this page is attached: the home page shows the page it opens on as the pager instantiates it, before the
    // pager adds it (docs/multi-column/ROADMAP.md P9.2, T66), and Plugin Center is created after the view of this page.
    // zh-CN: 本页 attach 之前为 null: 主页在 ViewPager 实例化页面时 (添加之前) 就显示打开时所在的页面 (docs/multi-column/ROADMAP.md
    // P9.2, T66), 插件中心在本页的视图创建之后才创建.
    private fun findPluginCenterFragment(): PluginCenterFragment? {
        if (host == null) return null
        return childFragmentManager.findFragmentByTag(TAG_PLUGIN_CENTER) as? PluginCenterFragment
    }

    private fun cancelPluginCenterInitialization() {
        mPluginCenterInitJob?.cancel()
        mPluginCenterInitJob = null
    }

    private fun schedulePluginCenterNightModeRefresh() {
        if (!mIsCurrentPagePlugins || !isAdded || view == null) return
        mNightModeRefreshJob?.cancel()
        mNightModeRefreshJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(PLUGIN_CENTER_NIGHT_MODE_REFRESH_DELAY_MS)
            if (!mIsCurrentPagePlugins || !isAdded || view == null) return@launch
            val child = findPluginCenterFragment() ?: return@launch
            child.refreshPluginIconsForNightModeChange(force = false)
        }
    }

    private fun cancelPluginCenterNightModeRefresh() {
        mNightModeRefreshJob?.cancel()
        mNightModeRefreshJob = null
    }

    override fun onDestroy() {
        super.onDestroy()
        EventBus.getDefault().unregister(this)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        cancelPluginCenterInitialization()
        cancelPluginCenterNightModeRefresh()
        mFloatingActionMenu = null
    }

    override fun onDetach() {
        super.onDetach()
        mFloatingActionMenu?.setOnFloatingActionButtonClickListener(null)
    }

    override fun onClick(button: FloatingActionButton, pos: Int) {
        val context = requireContext()
        when (pos) {
            4 -> {
                PluginInstallWizardDialog.show(requireActivity(), lifecycleScope)
            }
            3 -> {
                PluginCenterActivity.launch(context, PluginIndexSource.OFFICIAL)
            }
            2 -> {
                PluginCenterActivity.launch(context, PluginIndexSource.THIRD_PARTY)
            }
            1 -> {
                PluginCenterActivity.launch(context)
            }
            0 -> {
                showMoreActions()
            }
            else -> Unit
        }
    }

    private fun showMoreActions() {
        val context = requireContext()
        val actions = listOf(
            R.string.text_install_from_url,
            R.string.text_install_from_local_file,
            R.string.text_sort,
            R.string.text_filter,
            R.string.text_multi_column,
            R.string.text_plugin_additional_variants,
            R.string.text_plugin_deferred_plugins,
            R.string.text_process_log,
            R.string.text_global_settings,
        )
        // "Deferred plugins (N)" as in the menu of Plugin Center, disabled while there are none (plugin-center P23.2).
        // zh-CN: "暂缓的插件 (N)" 与插件中心的菜单项相同, 没有暂缓插件时禁用 (plugin-center P23.2).
        val deferredCount = findPluginCenterFragment()?.deferredCount
        MaterialDialog.Builder(context)
            .title(R.string.text_more)
            .items(actions.map { if (it == R.string.text_plugin_deferred_plugins) PluginDeferredPage.menuTitle(context, deferredCount) else getString(it) })
            .apply {
                if (!PluginDeferredPage.isMenuEnabled(deferredCount)) itemsDisabledIndices(actions.indexOf(R.string.text_plugin_deferred_plugins))
            }
            .itemsCallback { dialog, _, which, _ ->
                dialog.dismiss()
                when (actions[which]) {
                    R.string.text_install_from_url -> PluginInstallActions.showInstallFromUrlDialog(context, lifecycleScope)
                    R.string.text_install_from_local_file -> PluginInstallActions.installFromLocalFile(mPickApkLauncher)
                    R.string.text_sort -> PluginCenterDialogs(requireActivity()).showSortDialog(findPluginCenterFragment())
                    R.string.text_filter -> PluginCenterDialogs(requireActivity()).showFilterDialog(findPluginCenterFragment())
                    R.string.text_multi_column -> findPluginCenterFragment()?.showColumnsDialog() ?: PluginCenterColumns.showDialog(context) {}
                    R.string.text_plugin_additional_variants -> PluginCenterActivity.launchAdditionalVariants(context)
                    R.string.text_plugin_deferred_plugins -> PluginCenterActivity.launchDeferred(context)
                    R.string.text_process_log -> PluginCenterDialogs(requireActivity()).showProcessLogs()
                    R.string.text_global_settings -> PluginCenterSettingsActivity.launch(context)
                }
            }
            .negativeText(R.string.dialog_button_dismiss)
            .negativeColorRes(R.color.dialog_button_default)
            .show()
    }

    companion object {
        private const val TAG_PLUGIN_CENTER = "plugin_center"
        private const val PLUGIN_CENTER_NIGHT_MODE_REFRESH_DELAY_MS = 180L
    }

    private enum class PluginCenterEnsureResult {
        CREATED,
        EXISTS,
        PENDING,
    }

}
