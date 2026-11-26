package org.autojs.autojs.ui.main.scripts

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.marginBottom
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.tabs.TabLayout
import io.reactivex.android.schedulers.AndroidSchedulers
import kotlinx.coroutines.launch
import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.core.plugin.center.PluginStateChangeRegistry
import org.autojs.autojs.core.plugin.explorer.ExplorerActionRegistry
import org.autojs.autojs.core.plugin.explorer.ExplorerSurface
import org.autojs.autojs.external.fileprovider.AppFileProvider
import org.autojs.autojs.model.explorer.ExplorerItem
import org.autojs.autojs.model.script.Scripts
import org.autojs.autojs.tool.SimpleObserver
import org.autojs.autojs.ui.common.ScriptOperations
import org.autojs.autojs.ui.explorer.ExplorerFavoriteToggle
import org.autojs.autojs.ui.explorer.ExplorerPanes
import org.autojs.autojs.ui.explorer.ExplorerView
import org.autojs.autojs.ui.explorer.ExplorerViewStateLifecyclePolicy
import org.autojs.autojs.ui.fragment.BindingDelegates.viewBinding
import org.autojs.autojs.ui.main.FloatingActionMenu
import org.autojs.autojs.ui.main.FloatingActionMenu.OnFloatingActionButtonClickListener
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.ui.main.QueryEvent
import org.autojs.autojs.ui.main.ViewPagerFragment
import org.autojs.autojs.ui.main.ViewStatesManageable
import org.autojs.autojs.ui.project.ProjectConfigActivity
import org.autojs.autojs.ui.widget.ScrollAwareFABBehavior
import org.autojs.autojs.util.IntentUtils
import org.autojs.autojs.util.IntentUtils.SnackExceptionHolder
import org.autojs.autojs.util.IntentUtils.ToastExceptionHolder
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.FragmentExplorerBinding
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe

/**
 * Created by Stardust on Mar 13, 2017.
 * Modified by SuperMonster003 as of Mar 20, 2022.
 * Transformed by SuperMonster003 on Mar 31, 2023.
 */
class ExplorerFragment : ViewPagerFragment(0), OnFloatingActionButtonClickListener, ViewStatesManageable {

    private val binding by viewBinding(FragmentExplorerBinding::bind)

    // The panes of the page (docs/multi-column/ROADMAP.md P5.1, T11); the floating button, the search and the back key
    // act on the active one. zh-CN: 页面的各栏 (docs/multi-column/ROADMAP.md P5.1, T11); 悬浮按钮, 搜索与返回键作用于活动栏.
    private var mPanes: ExplorerPanes? = null

    // The pane the search of the toolbar filters (T28). zh-CN: 工具栏搜索正在筛选的栏 (T28).
    private var mFilteredPane: ExplorerView? = null

    private var mFloatingActionMenu: FloatingActionMenu? = null
    private var mIsCurrentPageFiles = false
    private var mSelectionToolbarShown = false
    private var mFabVisibilityBeforeSelectionToolbar = View.VISIBLE
    private var mFabTranslationYBeforeSelectionToolbar = 0f
    private var mFabStateSavedForSelectionToolbar = false
    private var mArchiveModeShown = false
    private var mFabVisibilityBeforeArchive = View.VISIBLE
    private var mFabTranslationYBeforeArchive = 0f
    private var mFabStateSavedForArchive = false
    private val mPluginStateChangedListener: (String) -> Unit = {
        GlobalAppContext.post {
            lifecycleScope.launch {
                refreshPluginActions()
            }
        }
    }

    private val mItemClickListener = object : ExplorerView.OnItemClickListener {
        override fun onItemClick(view: View?, item: ExplorerItem) {
            when {
                item.isTextEditable -> Scripts.edit(requireActivity(), item.toScriptFile())
                item.isInstallable -> ApkInfoDialogManager.showApkInfoDialog(requireActivity(), item.toScriptFile())
                item.type.isImageFile() -> ImageInfoDialogManager.showImageInfoDialog(requireActivity(), item.toScriptFile())
                item.isMediaMenu || item.isMediaPlayable -> MediaInfoDialogManager.showMediaInfoDialog(requireActivity(), item)
                else -> viewFile(item)
            }
        }
    }

    private val mSelectionToolbarStateChangeListener = object : ExplorerView.OnSelectionToolbarStateChangeListener {
        override fun onSelectionToolbarStateChanged(shown: Boolean) {
            // The floating button stays hidden while any pane selects. zh-CN: 任一栏处于多选时悬浮按钮保持隐藏.
            handleSelectionToolbarStateChanged(mPanes?.allPanes?.any { it.isSelectionToolbarShown } ?: shown)
        }
    }

    private val mPaneCallbacks = object : ExplorerPanes.Callbacks {
        override fun configure(view: ExplorerView) = configurePane(view)

        override fun release(view: ExplorerView) {
            if (mFilteredPane === view) mFilteredPane = null
            releasePane(view)
        }

        override fun onPanesChanged() = refreshPaneStates()

        // The floating bar of the multi-column settings stays above the floating button (docs/multi-column/ROADMAP.md T9).
        // zh-CN: 多栏显示浮动条位于悬浮按钮之上 (docs/multi-column/ROADMAP.md T9).
        override fun obstacles(): List<View?> = listOf(fab)
    }

    private val activeExplorer: ExplorerView?
        get() = mPanes?.active

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        EventBus.getDefault().register(this)
        PluginStateChangeRegistry.addListener(mPluginStateChangedListener)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return FragmentExplorerBinding.inflate(inflater, container, false).root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val panes = ExplorerPanes(binding.explorerPanes, binding.root, mPaneCallbacks)
        mPanes = panes
        configurePane(panes.first)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                refreshPluginActions()
            }
        }
        (activity as? MainActivity)?.apply {
            val tabLayout: TabLayout = findViewById(R.id.tab)
            val filesTab = tabLayout.getTabAt(filesItemIndex)
            filesTab?.view?.let { setTabViewLongClickListener(it) }
        }
        restoreViewStates()
    }

    /**
     * Sets up a pane of the main file page; every pane is set up alike (P5.1).
     * zh-CN: 设置主界面文件页的一栏; 每一栏的设置都相同 (P5.1).
     */
    private fun configurePane(explorerView: ExplorerView) {
        explorerView.setPluginActionProvider(ExplorerSurface.MAIN_FILES, ExplorerActionRegistry)
        // The main file page records recent items and lists file shortcuts in the path menu (ROADMAP T7).
        // zh-CN: 主界面文件页记录最近访问, 路径菜单列出文件条目 (ROADMAP T7).
        explorerView.recordsRecentItems = true
        explorerView.pathMenuListsFiles = true
        // Only the main file page follows the column settings for portrait and landscape (ROADMAP D13 / T17).
        // zh-CN: 仅主界面文件页读取竖屏 / 横屏列数设置 (ROADMAP D13 / T17).
        explorerView.followsColumnSettings = true
        explorerView.setOnItemClickListener(mItemClickListener)
        explorerView.excludeListPaddingFromBottomNavigationBar()
        explorerView.setOnSelectionToolbarStateChangeListener(mSelectionToolbarStateChangeListener)
        // The floating button follows the directory of the active pane. zh-CN: 悬浮按钮跟随活动栏的目录.
        explorerView.setOnDirectoryOperationsStateChangeListener { blocked ->
            if (mPanes?.active === explorerView) handleArchiveModeStateChanged(blocked)
        }
    }

    private fun releasePane(explorerView: ExplorerView) {
        explorerView.setOnSelectionToolbarStateChangeListener(null)
        explorerView.setPluginActionProvider(ExplorerSurface.UNSPECIFIED, null)
        explorerView.releasePluginResources()
    }

    /**
     * Reads the state of the floating button again after the active pane or the panes changed.
     * zh-CN: 活动栏或栏变化后重新读取悬浮按钮的状态.
     */
    private fun refreshPaneStates() {
        val panes = mPanes ?: return
        val selecting = panes.allPanes.any { it.isSelectionToolbarShown }
        if (selecting != mSelectionToolbarShown) handleSelectionToolbarStateChanged(selecting)
        val blocked = panes.active.isDirectoryOperationsBlocked
        if (blocked != mArchiveModeShown) handleArchiveModeStateChanged(blocked)
    }

    private fun setTabViewLongClickListener(tabView: TabLayout.TabView) {
        tabView.setOnLongClickListener {
            when {
                !mIsCurrentPageFiles -> false
                mSelectionToolbarShown -> true
                else -> true.also { toggleFabVisibility() }
            }
        }
    }

    private fun toggleFabVisibility() {
        val behavior = (fab.layoutParams as? CoordinatorLayout.LayoutParams)?.behavior as? ScrollAwareFABBehavior

        if (mSelectionToolbarShown || mArchiveModeShown) {
            hideFabForSelectionToolbar()
            return
        }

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

    private fun handleSelectionToolbarStateChanged(shown: Boolean) {
        val wasShown = mSelectionToolbarShown
        mSelectionToolbarShown = shown

        if (shown) {
            if (!wasShown) saveFabStateForSelectionToolbarIfNeeded()
            hideFabForSelectionToolbar()
            return
        }

        restoreFabAfterSelectionToolbar()
    }

    private fun saveFabStateForSelectionToolbarIfNeeded() {
        if (mFabStateSavedForSelectionToolbar) {
            return
        }
        mFabVisibilityBeforeSelectionToolbar = fab.visibility
        mFabTranslationYBeforeSelectionToolbar = fab.translationY
        mFabStateSavedForSelectionToolbar = true
    }

    private fun hideFabForSelectionToolbar() {
        mFloatingActionMenu?.let { if (it.isExpanded) it.collapse() }
        val behavior = (fab.layoutParams as? CoordinatorLayout.LayoutParams)?.behavior as? ScrollAwareFABBehavior
        behavior?.setScrollAware(false)
        fab.animate().cancel()
        mFloatingActionMenu?.translationY = 0f
        if (fab.visibility == View.VISIBLE || fab.isShown) {
            fab.hide()
        }
    }

    private fun restoreFabAfterSelectionToolbar() {
        if (!mFabStateSavedForSelectionToolbar) {
            return
        }
        mFabStateSavedForSelectionToolbar = false
        mFloatingActionMenu?.translationY = 0f
        val behavior = (fab.layoutParams as? CoordinatorLayout.LayoutParams)?.behavior as? ScrollAwareFABBehavior
        behavior?.setScrollAware(true)
        fab.animate().cancel()
        fab.translationY = mFabTranslationYBeforeSelectionToolbar
        if (mFabVisibilityBeforeSelectionToolbar == View.VISIBLE) {
            fab.show()
        } else {
            fab.hide()
        }
    }

    private fun handleArchiveModeStateChanged(shown: Boolean) {
        mArchiveModeShown = shown
        // Directory loads may finish after the shared FAB has moved to another tab.
        if (!mIsCurrentPageFiles) return
        if (shown) {
            if (!mFabStateSavedForArchive) {
                mFabVisibilityBeforeArchive = fab.visibility
                mFabTranslationYBeforeArchive = fab.translationY
                mFabStateSavedForArchive = true
            }
            mFloatingActionMenu?.let { if (it.isExpanded) it.collapse() }
            val behavior = (fab.layoutParams as? CoordinatorLayout.LayoutParams)?.behavior as? ScrollAwareFABBehavior
            behavior?.setScrollAware(false)
            fab.animate().cancel()
            mFloatingActionMenu?.translationY = 0f
            fab.hide()
            return
        }
        restoreFabAfterArchive()
    }

    private fun restoreFabAfterArchive() {
        if (!mFabStateSavedForArchive) return
        mFabStateSavedForArchive = false
        mFloatingActionMenu?.translationY = 0f
        val behavior = (fab.layoutParams as? CoordinatorLayout.LayoutParams)?.behavior as? ScrollAwareFABBehavior
        behavior?.setScrollAware(true)
        fab.animate().cancel()
        fab.translationY = mFabTranslationYBeforeArchive
        if (mFabVisibilityBeforeArchive == View.VISIBLE) fab.show() else fab.hide()
    }

    private fun viewFile(item: ExplorerItem): Boolean {
        val context = context ?: GlobalAppContext.get()
        val exceptionHolder = view?.let { SnackExceptionHolder(it) } ?: ToastExceptionHolder(context)
        return IntentUtils.viewFile(
            context = context,
            path = item.path,
            mimeType = null,
            fileProviderAuthority = AppFileProvider.AUTHORITY,
            exceptionHolder = exceptionHolder,
        )
    }

    override fun onFabClick(fab: FloatingActionButton) {
        if (mArchiveModeShown) return
        initFloatingActionMenuIfNeeded(fab).run {
            if (isExpanded) collapse() else {
                // multi-column D5 / P7.1: "Add to favorites" shows the state of the current directory.
                // zh-CN: multi-column D5 / P7.1: "添加收藏" 显示当前目录的状态.
                ExplorerFavoriteToggle.showOn(this, activeExplorer?.currentPageState?.page)
                expand()
            }
        }
    }

    private fun initFloatingActionMenuIfNeeded(fab: FloatingActionButton): FloatingActionMenu {
        return mFloatingActionMenu ?: requireActivity().findViewById<FloatingActionMenu>(R.id.floating_action_menu).also { menu ->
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

    override fun onBackPressed(activity: Activity): Boolean {
        mFloatingActionMenu?.let {
            if (it.isExpanded) {
                it.collapse()
                return@onBackPressed true
            }
        }
        // The selection toolbar spans the page while panes show side by side, so the back key ends a selection in any
        // pane before the active pane goes back (T31). zh-CN: 多栏并排时多选工具栏横跨整页, 因此返回键先结束任一栏的多选,
        // 之后才由活动栏后退 (T31).
        mPanes?.allPanes?.firstOrNull { it.isSelecting }?.let {
            it.exitSelectionMode()
            return@onBackPressed true
        }
        activeExplorer?.let {
            if (it.canGoBack()) {
                it.goBack()
                return@onBackPressed true
            }
        }
        return false
    }

    override fun onPageShow() {
        super.onPageShow()
        mIsCurrentPageFiles = true
        if (mSelectionToolbarShown) {
            saveFabStateForSelectionToolbarIfNeeded()
            hideFabForSelectionToolbar()
        }
        if (mArchiveModeShown) handleArchiveModeStateChanged(true)
    }

    override fun onPageHide() {
        super.onPageHide()
        mFloatingActionMenu?.let { if (it.isExpanded) it.collapse() }
        if (mSelectionToolbarShown) {
            restoreFabAfterSelectionToolbar()
        }
        if (mArchiveModeShown) restoreFabAfterArchive()
        mIsCurrentPageFiles = false
    }

    @Subscribe
    fun onQuerySummit(event: QueryEvent) {
        if (!isShown) {
            return
        }
        if (event === QueryEvent.CLEAR) {
            (mFilteredPane ?: activeExplorer)?.setFilter(null)
            mFilteredPane = null
            return
        }
        if (event === QueryEvent.FIND_FORWARD) {
            return
        }
        if (event === QueryEvent.FIND_BACKWARD) {
            return
        }
        val explorer = activeExplorer ?: return
        // The search filters the active pane; a pane it filtered before shows all its items again (T28).
        // zh-CN: 搜索筛选活动栏; 之前被筛选的栏恢复显示全部条目 (T28).
        mFilteredPane?.takeIf { it !== explorer }?.setFilter(null)
        mFilteredPane = explorer
        explorer.setFilter { item: ExplorerItem -> item.name.contains(event.query, true) }
    }

    override fun onResume() {
        super.onResume()
        // Column settings changed in Settings > File manager apply to every pane when coming back (ROADMAP D13, P5.1).
        // zh-CN: 在设置页 "文件管理器" 修改的列数设置在返回时作用于每一栏 (ROADMAP D13, P5.1).
        mPanes?.reloadColumnSettings()
    }

    override fun onStop() {
        super.onStop()
        if (activity?.isFinishing == false) {
            saveViewStates()
        }
    }

    override fun onDestroy() {
        PluginStateChangeRegistry.removeListener(mPluginStateChangedListener)
        val shouldClearViewStates = activity?.let { hostActivity ->
            ExplorerViewStateLifecyclePolicy.shouldClearOnDestroy(
                isActivityFinishing = hostActivity.isFinishing,
                isChangingConfigurations = hostActivity.isChangingConfigurations,
            )
        } == true
        super.onDestroy()
        if (shouldClearViewStates) {
            ExplorerView.clearViewStates()
        }
        EventBus.getDefault().unregister(this)
    }

    private suspend fun refreshPluginActions() {
        val currentContext = context ?: return
        if (ExplorerActionRegistry.refresh(currentContext)) {
            mPanes?.allPanes?.forEach { it.notifyPluginActionsChanged() }
        }
    }

    override fun onDestroyView() {
        mPanes?.let { panes ->
            panes.allPanes.forEach(::releasePane)
            panes.release()
        }
        restoreFabAfterSelectionToolbar()
        restoreFabAfterArchive()
        mPanes = null
        mFilteredPane = null
        mFloatingActionMenu = null
        super.onDestroyView()
    }

    override fun onDetach() {
        super.onDetach()
        mFloatingActionMenu?.setOnFloatingActionButtonClickListener(null)
    }

    override fun onClick(button: FloatingActionButton, pos: Int) {
        if (mArchiveModeShown) return
        // Files and directories are created in the active pane (P5.1). zh-CN: 在活动栏中新建文件与目录 (P5.1).
        activeExplorer?.let { view ->
            val ctx = context ?: return@let
            when (pos) {
                FloatingActionMenu.ITEM_PROJECT -> Intent(ctx, ProjectConfigActivity::class.java)
                    .putExtra(ProjectConfigActivity.EXTRA_PARENT_DIRECTORY, view.currentPage.path)
                    .putExtra(ProjectConfigActivity.EXTRA_NEW_PROJECT, true)
                    .startSafely(ctx)
                FloatingActionMenu.ITEM_IMPORT -> ScriptOperations(ctx, view, view.currentPage)
                    .importFile()
                FloatingActionMenu.ITEM_FILE -> ScriptOperations(ctx, view, view.currentPage)
                    .newFile()
                FloatingActionMenu.ITEM_FOLDER -> ScriptOperations(ctx, view, view.currentPage)
                    .newDirectory()
                FloatingActionMenu.ITEM_FAVORITE -> ExplorerFavoriteToggle.toggle(view, view.currentPageState.page)
                else -> Unit
            }
        }
    }

    override fun saveViewStates() {
        mPanes?.allPanes?.forEach { it.saveViewStates() }
    }

    override fun restoreViewStates() {
        mPanes?.allPanes?.forEach { it.restoreViewStates() }
    }

}
