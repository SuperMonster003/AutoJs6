package org.autojs.autojs.ui.main

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.widget.SearchView
import androidx.core.view.forEach
import androidx.core.view.updateLayoutParams
import androidx.drawerlayout.widget.DrawerLayout
import androidx.fragment.app.Fragment
import androidx.viewpager.widget.ViewPager
import androidx.viewpager.widget.ViewPager.SimpleOnPageChangeListener
import com.google.android.material.tabs.TabLayout
import org.autojs.autojs.app.FragmentPagerAdapterBuilder
import org.autojs.autojs.app.FragmentPagerAdapterBuilder.StoredFragmentPagerAdapter
import org.autojs.autojs.app.OnActivityResultDelegate
import org.autojs.autojs.app.OnActivityResultDelegate.DelegateHost
import org.autojs.autojs.core.accessibility.AccessibilityTool
import org.autojs.autojs.core.permission.RequestPermissionCallbacks
import org.autojs.autojs.core.pref.Pref
import org.autojs.autojs.event.BackPressedHandler
import org.autojs.autojs.event.BackPressedHandler.DoublePressExit
import org.autojs.autojs.event.BackPressedHandler.HostActivity
import org.autojs.autojs.model.explorer.Explorers
import org.autojs.autojs.runtime.api.Permissions
import org.autojs.autojs.service.ForegroundService
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.theme.ThemeColorManager.addViewBackground
import org.autojs.autojs.theme.widget.ThemeColorFloatingActionButton
import org.autojs.autojs.theme.widget.ThemeColorToolbar
import org.autojs.autojs.ui.BaseActivity
import org.autojs.autojs.ui.doc.DocumentationFragment
import org.autojs.autojs.ui.error.HangNotice
import org.autojs.autojs.ui.explorer.ExplorerView
import org.autojs.autojs.ui.explorer.ExplorerViewStateLifecyclePolicy
import org.autojs.autojs.ui.floating.CircularMenuManager
import org.autojs.autojs.ui.log.LogActivity
import org.autojs.autojs.ui.main.drawer.DrawerFragment.Companion.Event.OnDrawerClosed
import org.autojs.autojs.ui.main.drawer.DrawerFragment.Companion.Event.OnDrawerOpened
import org.autojs.autojs.ui.main.plugin.PluginFragment
import org.autojs.autojs.ui.main.scripts.ExplorerFragment
import org.autojs.autojs.ui.main.task.TaskManagerFragment
import org.autojs.autojs.ui.settings.PreferencesActivity
import org.autojs.autojs.ui.shortcut.ShortcutBackupReconciler
import org.autojs.autojs.ui.widget.DrawerAutoClose
import org.autojs.autojs.ui.widget.SearchViewItem
import org.autojs.autojs.ui.wizard.SetupWizards
import org.autojs.autojs.util.IntentUtils
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs.util.StringUtils.key
import org.autojs.autojs.util.UpdateUtils
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs.util.ViewUtils.excludeFloatingActionButtonFromBottomNavigationBar
import org.autojs.autojs.util.ViewUtils.onceGlobalLayout
import org.autojs.autojs.util.ViewUtils.setMenuIconsColorByThemeColorLuminance
import org.autojs.autojs.util.ViewUtils.setNavigationIconColorByThemeColorLuminance
import org.autojs.autojs.util.ViewUtils.setOnTitleViewLongClickListener
import org.autojs.autojs.util.WorkingDirectoryUtils
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.ActivityMainBinding
import org.greenrobot.eventbus.EventBus
import kotlin.math.roundToInt

/**
 * Transformed by SuperMonster003 on May 11, 2023.
 * Modified by SuperMonster003 as of Jan 26, 2026.
 */
class MainActivity : BaseActivity(), DelegateHost, HostActivity, IntentUtils.App.ExitPreparation {

    override val handleStatusBarThemeColorAutomatically = false

    private val mBackPressedCallback = object : OnBackPressedCallback(true) {

        // override fun onBackPressed() {
        //     val fragment = mPagerAdapter.getStoredFragment(mViewPager.currentItem)
        //     if ((fragment as? BackPressedHandler)?.onBackPressed(this) == true) {
        //         return
        //     }
        //     if (!mBackPressObserver.onBackPressed(this)) {
        //         @Suppress("DEPRECATION")
        //         super.onBackPressed()
        //     }
        // }

        override fun handleOnBackPressed() {
            val fragment = mPagerAdapter.getStoredFragment(mViewPager.currentItem)

            // 1. First, let the current page Fragment handle it.
            // zh-CN: 先给当前页 Fragment 处理.
            if ((fragment as? BackPressedHandler)?.onBackPressed(this@MainActivity) == true) {
                return
            }

            // 2. Then, let the global Observer handle it (DrawerAutoClose / DoublePressExit).
            // zh-CN: 再给全局 Observer 处理 (DrawerAutoClose / DoublePressExit).
            if (mBackPressedObserver.onBackPressed(this@MainActivity)) {
                return
            }

            // 3. Return to the system default back behavior (finish / popBackStack, etc.).
            // zh-CN: 交还系统默认返回 (finish / popBackStack 等).
            isEnabled = false
            onBackPressedDispatcher.onBackPressed()
            isEnabled = true
        }
    }

    private lateinit var mViewPager: ViewPager
    private lateinit var mFab: ThemeColorFloatingActionButton
    private lateinit var mTab: TabLayout
    private lateinit var mToolbar: ThemeColorToolbar
    private lateinit var mPagerAdapter: StoredFragmentPagerAdapter
    private lateinit var mLogMenuItem: MenuItem
    private lateinit var mSearchMenuItem: MenuItem
    private lateinit var mActionBarDrawerToggle: ActionBarDrawerToggle

    private val mActivityResultMediator = OnActivityResultDelegate.Mediator()
    private val mRequestPermissionCallbacks = RequestPermissionCallbacks()
    private val mBackPressedObserver = BackPressedHandler.Observer()
    private val mForeGroundService = ForegroundService(this)
    private var mSearchViewItem: SearchViewItem? = null

    // The page that got onPageShow last, the one the next change of tabs hides (docs/multi-column/ROADMAP.md P9.2, T67).
    // zh-CN: 最近收到 onPageShow 的页面, 即下一次切换标签时要隐藏的页面 (docs/multi-column/ROADMAP.md P9.2, T67).
    private var mShownPage: ViewPagerFragment? = null
    private var mPendingSearchState: Bundle? = null
    private var threeStoveAgentGuide: org.autojs.autojs.ui.settings.ThreeStoveAgentGuide? = null
    private val mA11yTool = AccessibilityTool(this)
    private val shortcutBackup = ShortcutBackupReconciler(this)

    private val isCurrentPageDocs: Boolean
        get() {
            val pageTitle = mPagerAdapter.getPageTitle(mViewPager.currentItem)
            return pageTitle != null && getString(R.string.text_documentation).contentEquals(pageTitle)
        }

    val filesItemIndex: Int
        get() = findPageIndexByTitle(R.string.text_file)

    val docsItemIndex: Int
        get() = findPageIndexByTitle(R.string.text_documentation)

    val pluginsIndex: Int
        get() = findPageIndexByTitle(R.string.text_plugins)

    private fun findPageIndexByTitle(titleRes: Int): Int {
        var i = 0
        while (i < mPagerAdapter.count) {
            val pageTitle = mPagerAdapter.getPageTitle(i)
            if (pageTitle != null && getString(titleRes).contentEquals(pageTitle)) {
                return i
            }
            i += 1
        }
        return -1
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mPendingSearchState = savedInstanceState?.getBundle(STATE_SEARCH)

        ActivityMainBinding.inflate(layoutInflater).also {
            val drawerLayout = it.drawerLayout
            setContentView(it.root)
            setUpDrawerWidth(it)
            mViewPager = it.viewpager
            mFab = it.fab.apply { excludeFloatingActionButtonFromBottomNavigationBar() }
            mTab = it.tab
            mToolbar = it.toolbar
            addViewBackground(it.appBar)
            setUpToolbar(drawerLayout)
            setUpTabViewPager(it)
            registerBackPressHandlers(drawerLayout)

            onBackPressedDispatcher.addCallback(this, mBackPressedCallback)
        }

        Pref.registerOnSharedPreferenceChangeListener { _, key ->
            if (key == key(R.string.key_keep_screen_on_when_in_foreground)) {
                ViewUtils.configKeepScreenOnWhenInForeground(this)
            }
        }

        Permissions.registerRequestMultiplePermissionsLauncher(this)

        WorkingDirectoryUtils.determineIfNeeded()
        // D1 a: create the working directory (IO thread) when storage access is already there.
        // zh-CN: D1 a: 已有存储权限时创建工作目录 (IO 线程).
        WorkingDirectoryUtils.ensureExists(this)
        if (ExplorerViewStateLifecyclePolicy.shouldClearOnCreate(savedInstanceState != null)) {
            ExplorerView.clearViewStates()
        }

        CircularMenuManager.refreshCircularMenuIfNeeded(this)

        // No permission is requested on startup: a welcome snackbar offers the setup wizards
        // until the user answers it, later launches only remind of missing permissions.
        // zh-CN: 启动时不主动申请权限: 欢迎 Snackbar 在用户作出选择前提供设置向导, 之后的启动仅提醒缺少的权限.
        SetupWizards.onHomeCreated(this, savedInstanceState)
        threeStoveAgentGuide = org.autojs.autojs.ui.settings.ThreeStoveAgentGuide(this).also { it.handleForegroundRequest(intent) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        threeStoveAgentGuide?.handleForegroundRequest(intent)
    }

    override fun onPostResume() {
        recreateIfNeeded()
        UpdateUtils.autoCheckForUpdatesIfNeededWithSnackbar(this)
        IntentUtils.App.runAfterRestartIfNeeded(this)
        HangNotice.showIfPending(this)
        super.onPostResume()
        shortcutBackup.reconcile()
    }

    override fun onStart() {
        super.onStart()
        // @Hint by SuperMonster003 on Dec 24, 2025.
        //  ! Avoid binding Shizuku user service on app start.
        //  ! It may spawn root user-service processes repeatedly during IDE "Run" (force-stop + relaunch).
        //  ! zh-CN:
        //  ! 避免在应用启动时绑定 Shizuku user service.
        //  ! IDE "Run" (force-stop + relaunch) 期间可能反复拉起 root user-service 进程.
        //  # WrappedShizuku.bindUserServiceIfNeeded()
    }

    private fun recreateIfNeeded() {
        if (shouldRecreateMainActivity) {
            shouldRecreateMainActivity = false
            recreate()
            Explorers.workspace().refreshAll()
        }
    }

    private fun registerBackPressHandlers(drawerLayout: DrawerLayout) {
        mBackPressedObserver.registerHandler(DrawerAutoClose(drawerLayout, Gravity.START))
        mBackPressedObserver.registerHandler(DoublePressExit(this, R.string.text_press_again_to_exit))
    }

    private fun setUpDrawerWidth(binding: ActivityMainBinding) {
        val drawer = binding.fragmentDrawer
        binding.drawerLayout.addOnLayoutChangeListener { layout, left, _, right, _, _, _, _, _ ->
            val availableWidth = right - left - layout.paddingLeft - layout.paddingRight
            if (availableWidth > 0) {
                val targetWidth = (288f * layout.resources.displayMetrics.density).coerceIn(
                    availableWidth * 0.4f,
                    availableWidth * 0.9f,
                ).roundToInt()
                // Size the direct drawer child so its content is not clipped by DrawerLayout's
                // minimum margin for wrap_content drawers. Recalculate when the window resizes.
                // zh-CN: 设置抽屉直接子视图的宽度, 避免其内容被 DrawerLayout 对 wrap_content 抽屉的
                // 最小边距裁切, 并在窗口尺寸变化时重新计算.
                if (drawer.layoutParams.width != targetWidth) {
                    drawer.updateLayoutParams { width = targetWidth }
                }
            }
        }
    }

    private fun setUpToolbar(drawerLayout: DrawerLayout) {
        val toolbar = mToolbar.also {
            setSupportActionBar(it)
            it.setTitle(R.string.app_name)
            it.setOnTitleViewLongClickListener { true.also { PreferencesActivity.launch(this) } }
        }

        mActionBarDrawerToggle = object : ActionBarDrawerToggle(
            this,
            drawerLayout,
            toolbar,
            R.string.text_drawer_open,
            R.string.text_drawer_close
        ) {
            override fun onDrawerSlide(drawerView: View, slideOffset: Float) {
                super.onDrawerSlide(drawerView, slideOffset)
                when {
                    // @Hint by SuperMonster003 on Mar 18, 2025.
                    //  ! Changing this to a middle value (e.g., `slideOffset < 0.5`) would provide
                    //  ! a better visual experience for the light/dark status bar transition,
                    //  ! but it may cause slight stuttering during the drawer view sliding.
                    //  ! zh-CN:
                    //  ! 此处改为中间值 (如 `slideOffset < 0.5`) 会带来更好的通知栏亮暗色转换视觉体验,
                    //  ! 但会造成抽屉视图滑动时出现些微卡顿.
                    slideOffset < 1 -> setUpStatusBarIconLightByThemeColor()
                    else -> setUpStatusBarIconLightByNightMode()
                }
            }

            override fun onDrawerOpened(drawerView: View) {
                super.onDrawerOpened(drawerView)
                sIsActionBarDrawerOpened = true
                EventBus.getDefault().post(object : OnDrawerOpened {})
            }

            override fun onDrawerClosed(drawerView: View) {
                super.onDrawerClosed(drawerView)
                sIsActionBarDrawerOpened = false
                EventBus.getDefault().post(object : OnDrawerClosed {})
            }
        }.also {
            it.syncState()
            drawerLayout.addDrawerListener(it)
        }
    }

    private fun setUpTabViewPager(binding: ActivityMainBinding) {
        mPagerAdapter = FragmentPagerAdapterBuilder(this)
            .add(ExplorerFragment(), R.string.text_file)
            .add(DocumentationFragment(), R.string.text_documentation)
            .add(PluginFragment(), R.string.text_plugins)
            .add(TaskManagerFragment(), R.string.text_task)
            .build()
            .apply {
                setOnFragmentInstantiateListener { pos: Int, fragment: Fragment ->
                    val viewPagerFragment = fragment as ViewPagerFragment
                    viewPagerFragment.fab = mFab
                    // A new page is not attached yet here (the pager adds it afterwards); its onPageShow must not need the
                    // host (docs/multi-column/ROADMAP.md P9.2, T66). The page shown here is the one the first change of tabs
                    // hides (T67).
                    // zh-CN: 新页面此时尚未 attach (ViewPager 随后才添加它); 其 onPageShow 不得依赖宿主 (docs/multi-column/
                    // ROADMAP.md P9.2, T66). 此处显示的页面就是第一次切换标签时要隐藏的页面 (T67).
                    if (pos == mViewPager.currentItem) {
                        mShownPage = viewPagerFragment
                        viewPagerFragment.onPageShow()
                        viewPagerFragment.onPageSettled()
                    }
                }
            }
        mViewPager.let {
            it.adapter = mPagerAdapter
            it.offscreenPageLimit = (mPagerAdapter.count - 1).coerceAtLeast(1)
            binding.tab.setupWithViewPager(it)
            it.addOnPageChangeListener(object : SimpleOnPageChangeListener() {
                override fun onPageSelected(position: Int) {
                    val fragment = mPagerAdapter.getStoredFragment(position) as? ViewPagerFragment ?: return
                    mShownPage?.onPageHide()
                    mShownPage = fragment
                    fragment.onPageShow()
                    if (mSearchViewItem?.isExpanded == true) {
                        mSearchViewItem?.collapse()
                    }
                }

                override fun onPageScrollStateChanged(state: Int) {
                    if (state != ViewPager.SCROLL_STATE_IDLE) return
                    (mPagerAdapter.getStoredFragment(mViewPager.currentItem) as? ViewPagerFragment)?.onPageSettled()
                }
            })
        }
    }

    override fun initThemeColors() {
        super.initThemeColors()
        setUpToolbarColors()
        setUpTabLayoutColors()
        setUpStatusBarIconLight()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            setUpStatusBarIconLight()
        }
    }

    // MainActivity handles rotation-like changes itself (see manifest configChanges), so that
    // returning from a landscape plugin activity (e.g. a video player) no longer recreates
    // the whole main UI and the Explorer page keeps its state without any reload.
    // zh-CN: MainActivity 自行处理旋转类配置变更 (见清单文件 configChanges 声明),
    // 从横屏插件页面 (如视频播放器) 返回时不再重建主界面, 文件管理器状态得以原样保留.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        mActionBarDrawerToggle.onConfigurationChanged(newConfig)
    }

    private fun setUpToolbarColors() {
        mToolbar.setMenuIconsColorByThemeColorLuminance(this)
        mToolbar.setNavigationIconColorByThemeColorLuminance(this)
        mSearchViewItem?.setColorsByThemeColorLuminance()
    }

    private fun setUpTabLayoutColors() {
        val tabNormalColor: Int
        val tabSelectedColor: Int
        val tabSelectedIndicatorColor: Int
        when {
            ThemeColorManager.isLuminanceLight() -> {
                tabNormalColor = getColor(R.color.tab_text_dark)
                tabSelectedColor = getColor(R.color.tab_selected_text_dark)
                tabSelectedIndicatorColor = getColor(R.color.tab_indicator_dark)
            }
            else -> {
                tabNormalColor = getColor(R.color.tab_text_light)
                tabSelectedColor = getColor(R.color.tab_selected_text_light)
                tabSelectedIndicatorColor = getColor(R.color.tab_indicator_light)
            }
        }
        mTab.setTabTextColors(tabNormalColor, tabSelectedColor)
        mTab.setSelectedTabIndicatorColor(tabSelectedIndicatorColor)
    }

    private fun setUpStatusBarIconLight() {
        when (sIsActionBarDrawerOpened) {
            true -> setUpStatusBarIconLightByNightMode()
            else -> setUpStatusBarIconLightByThemeColor()
        }
    }

    override fun beforeExit() {
        mA11yTool.stopService(false)
        mForeGroundService.stopIfNeeded()
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        mActivityResultMediator.onActivityResult(requestCode, resultCode, data)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (mRequestPermissionCallbacks.onRequestPermissionsResult(requestCode, permissions, grantResults)) {
            return
        }
        if (getReadExternalStoragePermissionResult(permissions, grantResults) == PackageManager.PERMISSION_GRANTED) {
            Explorers.workspace().refreshAll()
        }
    }

    private fun getReadExternalStoragePermissionResult(permissions: Array<String>, grantResults: IntArray): Int {
        val i = permissions.indexOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        return if (i > -1) grantResults[i] else PackageManager.PERMISSION_DENIED
    }

    override fun getOnActivityResultDelegateMediator() = mActivityResultMediator

    override fun getBackPressedObserver() = mBackPressedObserver

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        mLogMenuItem = menu.findItem(R.id.action_log)
        setUpSearchMenuItem(menu)
        mPendingSearchState?.let { state ->
            mPendingSearchState = null
            if (state.getBoolean(STATE_SEARCH_EXPANDED)) {
                mSearchViewItem?.expand()
                (mSearchMenuItem.actionView as? SearchView)?.apply {
                    setQuery(state.getString(STATE_SEARCH_QUERY).orEmpty(), false)
                    if (!state.getBoolean(STATE_SEARCH_FOCUSED)) clearFocus()
                }
            }
        }
        setUpToolbarColors()
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_log) {
            LogActivity.launch(this)
            return true
        }
        if (item.itemId == R.id.action_search_next) {
            submitForwardQuery()
            return true
        }
        if (item.itemId == R.id.action_search_prev) {
            submitBackwardQuery()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun setUpSearchMenuItem(menu: Menu) {
        mSearchMenuItem = menu.findItem(R.id.action_search)
        mSearchViewItem = object : SearchViewItem(this, mSearchMenuItem) {
            override fun onMenuItemActionExpand(item: MenuItem): Boolean {
                menu.forEach {
                    when (it.itemId) {
                        R.id.action_search_next, R.id.action_search_prev -> {
                            it.isVisible = isCurrentPageDocs
                        }
                        else -> it.isVisible = false
                    }
                }
                mToolbar.onceGlobalLayout { setUpToolbarColors() }
                return super.onMenuItemActionExpand(item)
            }

            override fun onMenuItemActionCollapse(item: MenuItem): Boolean {
                menu.forEach {
                    when (it.itemId) {
                        R.id.action_search_next, R.id.action_search_prev -> {
                            it.isVisible = false
                        }
                        else -> it.isVisible = true
                    }
                }
                mToolbar.onceGlobalLayout { setUpToolbarColors() }
                return super.onMenuItemActionCollapse(item)
            }
        }.apply {
            setQueryCallback(object : SearchView.OnQueryTextListener {
                override fun onQueryTextSubmit(query: String?) = true.also { submitQuery(query) }
                override fun onQueryTextChange(newText: String?) = true.also { submitQuery(newText) }
            })
        }
    }

    private fun submitQuery(query: String?) {
        if (query == null) {
            EventBus.getDefault().post(QueryEvent.CLEAR)
            return
        }
        val event = QueryEvent(query)
        EventBus.getDefault().post(event)
        if (event.shouldCollapseSearchView()) {
            mSearchViewItem!!.collapse()
        }
    }

    /**
     * Shows [query] in the open search box without searching (the active pane of the Plugins tab changed, docs/multi-column/ROADMAP.md P4.2).
     * zh-CN: 在已打开的搜索框中显示 [query], 不执行搜索 (插件标签的活动栏发生变化, docs/multi-column/ROADMAP.md P4.2).
     */
    fun showSearchQuerySilently(query: String?) {
        mSearchViewItem?.showQuerySilently(query)
    }

    private fun submitForwardQuery() {
        val event = QueryEvent.FIND_FORWARD
        EventBus.getDefault().post(event)
    }

    private fun submitBackwardQuery() {
        val event = QueryEvent.FIND_BACKWARD
        EventBus.getDefault().post(event)
    }

    override fun onResume() {
        super.onResume()
        ViewUtils.configKeepScreenOnWhenInForeground(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        val search = if (::mSearchMenuItem.isInitialized) mSearchMenuItem.actionView as? SearchView else null
        outState.putBundle(STATE_SEARCH, mPendingSearchState ?: Bundle().apply {
            putBoolean(STATE_SEARCH_EXPANDED, mSearchViewItem?.isExpanded == true)
            putString(STATE_SEARCH_QUERY, search?.query?.toString())
            putBoolean(STATE_SEARCH_FOCUSED, search?.hasFocus() == true)
        })
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        super.onDestroy()
        mSearchViewItem = null
    }

    companion object {

        private const val STATE_SEARCH = "main_search"
        private const val STATE_SEARCH_EXPANDED = "expanded"
        private const val STATE_SEARCH_QUERY = "query"
        private const val STATE_SEARCH_FOCUSED = "focused"

        private var sIsActionBarDrawerOpened = false

        var shouldRecreateMainActivity = false

        @JvmStatic
        fun launch(context: Context) = getIntent(context).startSafely(context)

        @JvmStatic
        fun getIntent(context: Context?) = Intent(context, MainActivity::class.java)

    }

}
