package org.autojs.autojs.ui.explorer

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.UiAutomation
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Display
import android.view.Gravity
import android.view.Surface
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerPage
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.model.explorer.Explorer
import org.autojs.autojs.model.explorer.ExplorerDirPage
import org.autojs.autojs.model.explorer.ExplorerFavoriteList
import org.autojs.autojs.model.explorer.ExplorerFileProvider
import org.autojs.autojs.ui.explorer.ExplorerPathMenuSections.FavoriteAction
import org.autojs.autojs.ui.main.FloatingActionMenu
import org.autojs.autojs.util.WorkingDirectoryUtils
import org.autojs.autojs6.R
import org.junit.After
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.text.BreakIterator
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * "Add to favorites" of the path menu and of the floating action menu (docs/multi-column/ROADMAP.md D5, P7.1): the
 * button adds the current directory and turns into "Remove from favorites", the favorites page follows, pages that
 * cannot be added disable both, and the five labels of the second row fit (no ellipsis, no word broken in the middle,
 * no overlap) in the 11 languages of the host, in both states, on the full-width panel of a phone in portrait and on
 * the 360dp panel of a wide window.
 * Screenshots: -e explorerAddFavorite.screenshots true (target app cache, explorer-add-favorite-screenshots).
 *
 * zh-CN: 路径菜单与浮动按钮菜单的 "添加收藏" (docs/multi-column/ROADMAP.md D5, P7.1): 按钮收藏当前目录后变为 "取消收藏", 收藏夹页随之
 * 变化, 不可收藏的页面两处都禁用; 第二排 5 个按钮的文字在宿主的 11 种语言下, 两种状态下, 在手机竖屏的全宽面板与宽窗口的 360dp 面板上
 * 都放得下 (不省略, 单词不从中间断开, 不重叠). 截图: -e explorerAddFavorite.screenshots true (目标应用缓存目录 explorer-add-favorite-screenshots).
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
@RunWith(AndroidJUnit4::class)
class ExplorerAddFavoriteDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val targetContext = instrumentation.targetContext
    private lateinit var activity: ExplorerPathMenuProbeActivity
    private lateinit var explorer: ExplorerView
    private lateinit var directory: File
    private var savedFavorites: List<ExplorerFavoriteList.Entry> = emptyList()
    private var previousAccessibilityFlags = 0

    @Before
    fun setUp() {
        savedFavorites = ExplorerKeys.favorites().entries
        ExplorerKeys.EXPLORER_FAVORITES.set(emptyList())
        directory = File(targetContext.cacheDir, "explorer-add-favorite-${UUID.randomUUID()}").apply { check(mkdir()) }
        instrumentation.uiAutomation.serviceInfo.let { info ->
            previousAccessibilityFlags = info.flags
            info.flags = info.flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            instrumentation.uiAutomation.serviceInfo = info
        }
        assertTrue(instrumentation.uiAutomation.setRotation(UiAutomation.ROTATION_FREEZE_0))
        awaitUpright()
        activity = startActivity()
    }

    @After
    fun tearDown() {
        if (::explorer.isInitialized && onMain { explorer.findViewById<View>(R.id.explorer_path_more).isSelected }) {
            instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }
        onMain { if (::activity.isInitialized) activity.finish() }
        instrumentation.uiAutomation.serviceInfo.let { info ->
            info.flags = previousAccessibilityFlags
            instrumentation.uiAutomation.serviceInfo = info
        }
        ExplorerKeys.EXPLORER_FAVORITES.set(savedFavorites)
        if (::directory.isInitialized) directory.deleteRecursively()
    }

    @Test
    fun pathMenuButtonAddsAndRemovesTheCurrentDirectoryAndTheFavoritesPageFollows() {
        installExplorer(Locale.ENGLISH)
        openMenu()
        assertAddFavoriteButton(FavoriteAction.ADD)
        screenshot("button-add")

        clickUntil(R.id.explorer_menu_add_favorite, "The button should add the current directory to the favorites") { favorited() }
        assertTrue("The panel should stay open after adding", onMain { explorer.findViewById<View>(R.id.explorer_path_more).isSelected })
        assertAddFavoriteButton(FavoriteAction.REMOVE)
        screenshot("button-remove")

        click(R.id.explorer_menu_favorites)
        awaitText(directory.name, present = true)
        screenshot("favorites-page-added")
        click(R.id.explorer_shortcut_back)
        awaitStableBounds(R.id.explorer_menu_add_favorite)

        clickUntil(R.id.explorer_menu_add_favorite, "The button should remove the current directory from the favorites") { !favorited() }
        assertAddFavoriteButton(FavoriteAction.ADD)

        click(R.id.explorer_menu_favorites)
        // No favorites left: the list gives way to the hint. zh-CN: 已无收藏: 列表换成提示.
        awaitStableBounds(R.id.explorer_shortcut_empty)
        awaitText(directory.name, present = false)
        screenshot("favorites-page-removed")
    }

    @Test
    fun workingDirectoryAndArchivePagesCannotBeAdded() {
        val workingDirectory = File(WorkingDirectoryUtils.path)
        installExplorer(Locale.ENGLISH, workingDirectory)
        openMenu()
        withNode(R.id.explorer_menu_add_favorite) { node ->
            assertFalse("The working directory always heads the favorites and cannot be added", node.isEnabled)
            assertEquals(string(R.string.text_explorer_favorite_current), node.contentDescription?.toString())
        }
        screenshot("button-working-directory")
        assertTrue(instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))

        val menu = installFloatingActionMenu()
        onMain {
            ExplorerFavoriteToggle.showOn(menu, explorer.currentPageState.page)
            menu.expand()
        }
        awaitFabsExpanded(menu)
        onMain {
            assertFalse(fabOf(menu, FloatingActionMenu.ITEM_FAVORITE).isEnabled)
            assertEquals(0.38f, containerOf(menu, FloatingActionMenu.ITEM_FAVORITE).alpha, 0.001f)
        }
        screenshot("fab-working-directory")

        val archive = ArchiveExplorerPage(
            entryId = "e", parentId = null, name = "a", parent = null, path = File(directory, "a.zip/b").path, modifiedTime = 0L,
            size = 0L, canExtract = false, canDelete = false, canRename = false, canCreateChildren = false, canAddChildren = false,
        )
        assertEquals(FavoriteAction.UNAVAILABLE, ExplorerFavoriteToggle.actionFor(archive))
        assertFalse(onMain { ExplorerFavoriteToggle.toggle(explorer, archive) })
        assertTrue(ExplorerKeys.favorites().entries.isEmpty())
    }

    @Test
    fun floatingActionMenuItemAddsAndRemovesTheCurrentDirectory() {
        installExplorer(Locale.ENGLISH)
        val menu = installFloatingActionMenu()
        // The item sits right above the toggle Fab, below "Folder".
        // zh-CN: 该项紧挨切换 Fab, 位于 "文件夹" 下方.
        listOf(FavoriteAction.ADD to true, FavoriteAction.REMOVE to false).forEach { (action, favoritedAfter) ->
            onMain {
                ExplorerFavoriteToggle.showOn(menu, explorer.currentPageState.page)
                menu.expand()
            }
            awaitFabsExpanded(menu)
            onMain {
                val label = containerOf(menu, FloatingActionMenu.ITEM_FAVORITE).findViewById<TextView>(R.id.label)
                assertEquals(string(ExplorerFavoriteToggle.labelOf(action)), label.text.toString())
                assertTrue(fabOf(menu, FloatingActionMenu.ITEM_FAVORITE).isEnabled)
                assertEquals(1f, containerOf(menu, FloatingActionMenu.ITEM_FAVORITE).alpha, 0.001f)
                assertEquals(string(R.string.text_folder), containerOf(menu, FloatingActionMenu.ITEM_FOLDER).findViewById<TextView>(R.id.label).text.toString())
                assertTrue(
                    "The favorite item should be the closest to the Fab",
                    screenRect(fabOf(menu, FloatingActionMenu.ITEM_FAVORITE)).top > screenRect(fabOf(menu, FloatingActionMenu.ITEM_FOLDER)).bottom,
                )
            }
            screenshot("fab-${action.name.lowercase(Locale.ROOT)}")
            val favoriteBounds = onMain { screenRect(fabOf(menu, FloatingActionMenu.ITEM_FAVORITE)) }
            clickNodeAt(R.id.floating_action_button, favoriteBounds)
            awaitMain("The Fab item should ${action.name.lowercase(Locale.ROOT)} the current directory") { favorited() == favoritedAfter && !menu.isExpanded }
        }
    }

    @Test
    fun secondRowLabelsFitInEveryLanguageOnAPhone() = assertSecondRowFits(wide = false)

    @Test
    fun secondRowLabelsFitInEveryLanguageInTheWidePanel() {
        rotateToLandscape()
        assertSecondRowFits(wide = true)
    }

    private fun assertSecondRowFits(wide: Boolean) {
        val problems = mutableListOf<String>()
        LOCALES.forEach { locale ->
            ExplorerKeys.EXPLORER_FAVORITES.set(emptyList())
            installExplorer(locale)
            // A tablet lays the panel out wide even upright, so the phone case has nothing to check there.
            // zh-CN: 平板竖屏时面板也是宽布局, 手机的用例在那里没有可检查的内容.
            if (!wide) assumeFalse("The window is wide upright (a tablet)", onMain { explorer.isWideLayout })
            assertEquals("The window should be ${if (wide) "wide" else "narrow"}", wide, onMain { explorer.isWideLayout })
            openMenu()
            val tag = "${if (wide) "wide" else "phone"}-${locale.toLanguageTag()}"
            if (wide) {
                val width = awaitStableBounds(R.id.explorer_menu_panel).width()
                assertTrue("The wide panel should be 360dp, not $width px", abs(width - dp(360)) <= dp(2))
            }
            problems += secondRowProblems("$tag add")
            screenshot("$tag-add")
            clickUntil(R.id.explorer_menu_add_favorite, "$tag: the button should add the directory") { favorited() }
            withNode(R.id.explorer_menu_add_favorite) { node ->
                assertEquals(localized(locale, R.string.text_explorer_unfavorite_current), node.contentDescription?.toString())
            }
            problems += secondRowProblems("$tag remove")
            screenshot("$tag-remove")
            assertTrue(instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
            awaitMain("$tag: the panel should dismiss") { !explorer.findViewById<View>(R.id.explorer_path_more).isSelected }
        }
        assertTrue("Labels of the second row that do not fit:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    /** Ellipsized, more than two lines, a word broken in the middle, overlapping or out of line with the first row. */
    private fun secondRowProblems(tag: String): List<String> = onMain {
        val panel = panelView()
        val problems = mutableListOf<String>()
        val firstCenters = FIRST_ROW.map { screenRect(panel.findViewById(it)).centerX() }
        val buttons = SECOND_ROW.map { panel.findViewById<View>(it) }
        val extents = buttons.mapIndexed { index, button ->
            val label = button.findViewById<TextView>(R.id.explorer_menu_button_text)
            val layout = checkNotNull(label.layout) { "$tag: ${resourceName(SECOND_ROW[index])} has no layout" }
            val name = "${resourceName(SECOND_ROW[index]).substringAfterLast('/')} \"${label.text}\""
            if (layout.lineCount > 2) problems += "$tag: $name takes ${layout.lineCount} lines"
            (0 until layout.lineCount).filter { layout.getEllipsisCount(it) > 0 }.forEach { problems += "$tag: $name is ellipsized on line ${it + 1}" }
            val breaks = BreakIterator.getLineInstance(label.textLocale).apply { setText(label.text.toString()) }
            (0 until layout.lineCount - 1).map(layout::getLineEnd).filterNot(breaks::isBoundary).forEach {
                problems += "$tag: $name is broken inside a word after \"${label.text.substring(0, it)}\""
            }
            val center = screenRect(button).centerX()
            if (abs(center - firstCenters[index]) > 2) problems += "$tag: $name is centered at $center, not under ${firstCenters[index]}"
            val left = IntArray(2).also(label::getLocationOnScreen)[0] + label.totalPaddingLeft
            val lines = 0 until layout.lineCount
            (left + lines.minOf { layout.getLineLeft(it) }).roundToInt() to (left + lines.maxOf { layout.getLineRight(it) }).roundToInt()
        }
        extents.sortedBy { it.first }.zipWithNext().forEach { (a, b) ->
            if (a.second > b.first) problems += "$tag: texts overlap at ${a.second} > ${b.first}"
        }
        buttons.map(::screenRect).sortedBy { it.left }.zipWithNext().forEach { (a, b) ->
            if (a.right > b.left) problems += "$tag: buttons overlap: $a and $b"
        }
        problems
    }

    private fun assertAddFavoriteButton(action: FavoriteAction) {
        withNode(R.id.explorer_menu_add_favorite) { node ->
            assertTrue(node.isEnabled)
            assertEquals(string(ExplorerFavoriteToggle.descriptionOf(action)), node.contentDescription?.toString())
        }
        onMain {
            val label = panelView().findViewById<View>(R.id.explorer_menu_add_favorite).findViewById<TextView>(R.id.explorer_menu_button_text)
            assertEquals(string(ExplorerFavoriteToggle.navigationLabelOf(action)), label.text.toString())
        }
    }

    private fun favorited() = ExplorerFavoriteList.normalizePath(directory.path) in ExplorerKeys.favorites().entries.map { it.path }

    /**
     * Waits until the display is upright: the rotation is asynchronous, and an activity started before it ends is
     * recreated under the test.
     * zh-CN: 等待屏幕处于竖直方向: 旋转是异步的, 在此之前启动的 Activity 会在测试进行中被重建.
     */
    private fun awaitUpright() {
        val display = targetContext.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        while (display.rotation != Surface.ROTATION_0 && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(100)
        assertEquals("The display should be upright", Surface.ROTATION_0, display.rotation)
    }

    private fun startActivity() = instrumentation.startActivitySync(
        Intent(targetContext, ExplorerPathMenuProbeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    ) as ExplorerPathMenuProbeActivity

    /**
     * Rotates while the probe is in front (the launcher keeps a phone upright) and takes the activity the system
     * recreates in landscape.
     * zh-CN: 在探针位于前台时旋转 (桌面会让手机保持竖屏), 并取得系统在横屏下重建的 Activity.
     */
    private fun rotateToLandscape() {
        val previous = activity
        assertTrue(instrumentation.uiAutomation.setRotation(UiAutomation.ROTATION_FREEZE_90))
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS * 3
        while (SystemClock.elapsedRealtime() < deadline) {
            val recreated = onMain {
                ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                    .filterIsInstance<ExplorerPathMenuProbeActivity>()
                    .firstOrNull { it !== previous && it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
            }
            if (recreated != null) {
                activity = recreated
                return
            }
            SystemClock.sleep(100)
        }
        throw AssertionError("The probe activity did not come back in landscape")
    }

    private fun installExplorer(locale: Locale, root: File = directory) {
        val configuration = Configuration(targetContext.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_NO
            setLocale(locale)
            setLayoutDirection(locale)
        }
        activity = probeInFront()
        onMain {
            val context = ContextThemeWrapper(activity, R.style.AppTheme).apply { applyOverrideConfiguration(configuration) }
            explorer = ExplorerView(context).apply {
                setExplorer(Explorer(ExplorerFileProvider(), 0), ExplorerDirPage.createRoot(root))
            }
            activity.showExplorer(explorer)
        }
        awaitMain("The Explorer should attach and finish its first directory load") {
            explorer.isAttachedToWindow && explorer.width > 0 && !explorer.isRefreshing
        }
    }

    /**
     * The probe activity in front: a slow emulator may still recreate the one the test started for a rotation that was
     * pending when the test froze the display.
     * zh-CN: 位于前台的探针 Activity: 测试冻结屏幕方向时若仍有未完成的旋转, 较慢的模拟器可能会重建测试启动的那一个.
     */
    private fun probeInFront(): ExplorerPathMenuProbeActivity {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            onMain {
                ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                    .filterIsInstance<ExplorerPathMenuProbeActivity>().firstOrNull { !it.isFinishing }
            }?.let { return it }
            SystemClock.sleep(100)
        }
        throw AssertionError("The probe activity should be in front")
    }

    /** The menu as ExplorerFragment shows it: bottom end, 16dp margin, its items wired to the same toggle. */
    private fun installFloatingActionMenu(): FloatingActionMenu = onMain {
        FloatingActionMenu(explorer.context).apply {
            clipChildren = false
            clipToPadding = false
            visibility = View.INVISIBLE
            setOnFloatingActionButtonClickListener { _, position ->
                if (position == FloatingActionMenu.ITEM_FAVORITE) ExplorerFavoriteToggle.toggle(explorer, explorer.currentPageState.page)
            }
            val margin = dp(16)
            (explorer.parent as FrameLayout).addView(this, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END,
            ).apply { setMargins(margin, margin, margin, margin) })
        }
    }

    private fun awaitFabsExpanded(menu: FloatingActionMenu) {
        // FloatingActionMenu.expand(): item i moves up by (height + 30) * (i + 1) and turns once.
        // zh-CN: FloatingActionMenu.expand(): 第 i 项上移 (高度 + 30) * (i + 1) 并旋转一周.
        awaitMain("The floating action menu should expand") {
            val height = fabOf(menu, 0).height
            menu.isExpanded && height > 0 && (0 until menu.childCount).all { index ->
                abs(containerOf(menu, index).translationY + (height + 30f) * (index + 1)) < 0.5f && fabOf(menu, index).rotation == 360f
            }
        }
    }

    private fun containerOf(menu: FloatingActionMenu, position: Int): View = menu.getChildAt(position)
    private fun fabOf(menu: FloatingActionMenu, position: Int): View = containerOf(menu, position).findViewById(R.id.floating_action_button)

    private fun panelView(): View {
        val pathMenu = ExplorerView::class.java.getDeclaredField("mPathMenu").apply { isAccessible = true }.get(explorer)
        val popup = checkNotNull(pathMenu).javaClass.getDeclaredField("popup").apply { isAccessible = true }.get(pathMenu) as PopupWindow
        return popup.contentView
    }

    private fun openMenu() {
        clickUntil(R.id.explorer_path_more, "The path menu should open") { explorer.findViewById<View>(R.id.explorer_path_more).isSelected }
        awaitStableBounds(R.id.explorer_menu_panel)
    }

    private fun awaitText(text: String, present: Boolean) {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            val found = instrumentation.uiAutomation.rootInActiveWindow?.let { root ->
                try {
                    root.findAccessibilityNodeInfosByText(text).let { nodes -> nodes.isNotEmpty().also { nodes.forEach(::release) } }
                } finally {
                    release(root)
                }
            }
            if (found == present) {
                if (!present) {
                    // Absent for a while, not only before the list loads.
                    // zh-CN: 持续一段时间都不存在, 而不只是列表加载之前.
                    SystemClock.sleep(500)
                    val still = instrumentation.uiAutomation.rootInActiveWindow?.let { root ->
                        try { root.findAccessibilityNodeInfosByText(text).also { it.forEach(::release) }.isEmpty() } finally { release(root) }
                    }
                    if (still == true) return
                } else return
            }
            SystemClock.sleep(80)
        }
        throw AssertionError("\"$text\" should ${if (present) "" else "not "}be listed")
    }

    private fun clickNodeAt(id: Int, bounds: Rect) {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        var seen = emptyList<String>()
        while (SystemClock.elapsedRealtime() < deadline) {
            val nodes = findNodes(id)
            try {
                seen = nodes.map { "${Rect().also(it::getBoundsInScreen).toShortString()} (window ${it.windowId})" }
                // The bounds of the node may differ from the view by a rounded pixel of the translation.
                // zh-CN: 节点范围与视图可能因平移取整相差一个像素.
                val node = nodes.firstOrNull { Rect().also(it::getBoundsInScreen).contains(bounds.centerX(), bounds.centerY()) }
                if (node != null && node.isEnabled && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
            } finally {
                nodes.forEach(::release)
            }
            SystemClock.sleep(40)
        }
        throw AssertionError("No accessible ${resourceName(id)} to click at $bounds; found: $seen")
    }

    /** Enabled with -e explorerAddFavorite.screenshots true. zh-CN: 加 -e explorerAddFavorite.screenshots true 时截图. */
    private fun screenshot(name: String) {
        if (InstrumentationRegistry.getArguments().getString("explorerAddFavorite.screenshots") != "true") return
        SystemClock.sleep(400)
        // A busy emulator sometimes returns no frame; the screenshots are evidence, not assertions.
        // zh-CN: 繁忙的模拟器偶尔取不到画面; 截图只作证据, 不作断言.
        val bitmap = (1..5).firstNotNullOfOrNull { attempt ->
            instrumentation.uiAutomation.takeScreenshot().also { if (it == null) SystemClock.sleep(300L * attempt) }
        }
        if (bitmap == null) {
            Log.w(TAG, "Could not capture $name")
            return
        }
        try {
            val screenshots = File(targetContext.cacheDir, "explorer-add-favorite-screenshots").apply { mkdirs() }
            File(screenshots, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Clicks the visible view with [id], again until it accepts: right after a recreation the old window can still answer.
     * zh-CN: 点击带有 [id] 的可见视图, 直到它接受为止: 刚重建之后, 旧窗口可能仍会应答.
     */
    private fun click(id: Int) {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        var problem = "Missing accessible view ${resourceName(id)}"
        while (SystemClock.elapsedRealtime() < deadline) {
            val nodes = findNodes(id)
            try {
                for (node in nodes) {
                    problem = when {
                        !node.isVisibleToUser -> "${resourceName(id)} should be visible"
                        !node.isEnabled -> "${resourceName(id)} should be enabled"
                        !node.performAction(AccessibilityNodeInfo.ACTION_CLICK) -> "${resourceName(id)} should accept clicks"
                        else -> return
                    }
                }
            } finally {
                nodes.forEach(::release)
            }
            SystemClock.sleep(40)
        }
        throw AssertionError(problem)
    }

    /**
     * Clicks [id] again until [condition] holds on the main thread: after a rotation or a locale switch the click can
     * reach a window that is going away, which accepts it and changes nothing. The condition is set synchronously by
     * the click, so an attempt waits [CLICK_EFFECT_MS] before clicking again.
     * zh-CN: 再次点击 [id], 直到主线程上的 [condition] 成立: 旋转或切换语言之后, 点击可能落到正在消失的窗口上, 它接受点击却
     * 什么也不改变. 条件由点击同步设置, 所以每次尝试等待 [CLICK_EFFECT_MS] 后才再次点击.
     */
    private fun clickUntil(id: Int, message: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            click(id)
            val attemptDeadline = SystemClock.elapsedRealtime() + CLICK_EFFECT_MS
            while (SystemClock.elapsedRealtime() < attemptDeadline) {
                if (onMain(condition)) return
                SystemClock.sleep(50)
            }
            Log.w(TAG, "A click on ${resourceName(id)} changed nothing; clicking again")
        }
        throw AssertionError(message)
    }

    private fun awaitStableBounds(id: Int): Rect {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        var previous: Rect? = null
        var stableSince = 0L
        while (SystemClock.elapsedRealtime() < deadline) {
            val bounds = findNode(id)?.let { node ->
                try { Rect().also(node::getBoundsInScreen).takeUnless(Rect::isEmpty) } finally { release(node) }
            }
            val now = SystemClock.elapsedRealtime()
            if (bounds != null && bounds == previous && now - stableSince >= 250) return bounds
            if (bounds != previous) {
                previous = bounds
                stableSince = now
            }
            SystemClock.sleep(40)
        }
        throw AssertionError("${resourceName(id)} did not settle into a visible position")
    }

    private fun <T> withNode(id: Int, block: (AccessibilityNodeInfo) -> T): T {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            findNode(id)?.let { node ->
                return try { block(node) } finally { release(node) }
            }
            SystemClock.sleep(40)
        }
        throw AssertionError("Missing accessible view ${resourceName(id)}")
    }

    /** The visible node with [id], else any. zh-CN: 带有 [id] 的可见节点, 没有时取任意一个. */
    private fun findNode(id: Int): AccessibilityNodeInfo? {
        val nodes = findNodes(id)
        val node = nodes.firstOrNull { it.isVisibleToUser } ?: nodes.firstOrNull()
        nodes.filter { it !== node }.forEach(::release)
        return node
    }

    /**
     * The nodes with [id] in the active window first, then in the other windows: right after an activity starts or is
     * recreated, the active window is not always its window yet.
     * zh-CN: 带有 [id] 的节点, 先找活动窗口, 再找其他窗口: Activity 刚启动或刚重建时, 活动窗口不一定已经是它的窗口.
     */
    private fun findNodes(id: Int): List<AccessibilityNodeInfo> {
        val automation = instrumentation.uiAutomation
        val roots = listOfNotNull(automation.rootInActiveWindow) + automation.windows.mapNotNull { it.root }
        return try {
            roots.flatMap { it.findAccessibilityNodeInfosByViewId(resourceName(id)) }
        } finally {
            roots.forEach(::release)
        }
    }

    @Suppress("DEPRECATION")
    private fun release(node: AccessibilityNodeInfo) = node.recycle()

    private fun awaitMain(message: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            if (onMain(condition)) return
            SystemClock.sleep(40)
        }
        throw AssertionError(message)
    }

    private fun <T> onMain(block: () -> T): T {
        val outcome = AtomicReference<Result<T>>()
        instrumentation.runOnMainSync { outcome.set(runCatching(block)) }
        return requireNotNull(outcome.get()).getOrThrow()
    }

    private fun screenRect(view: View): Rect {
        val position = IntArray(2).also(view::getLocationOnScreen)
        return Rect(position[0], position[1], position[0] + view.width, position[1] + view.height)
    }

    private fun string(id: Int): String = explorer.context.getString(id)

    private fun localized(locale: Locale, id: Int): String = targetContext.createConfigurationContext(
        Configuration(targetContext.resources.configuration).apply { setLocale(locale) },
    ).getString(id)

    private fun resourceName(id: Int) = targetContext.resources.getResourceName(id)
    private fun dp(value: Int) = (targetContext.resources.displayMetrics.density * value).roundToInt()

    companion object {

        private const val TAG = "ExplorerAddFavoriteTest"
        private const val TIMEOUT_MS = 30_000L
        private const val CLICK_EFFECT_MS = 3_000L

        private var savedAccelerometerRotation = 1
        private var savedUserRotation = Surface.ROTATION_0

        /**
         * Saves the rotation settings once for the class: every test freezes the display upright (an emulator may sit in
         * landscape with auto-rotation on), and putting them back between the tests would start a rotation that the next
         * test can only partly see.
         * zh-CN: 整个测试类只保存一次旋转设置: 每项测试都把屏幕冻结为竖屏 (模拟器可能在自动旋转开启时停在横屏),
         * 若在各项测试之间还原, 就会发起一次下一项测试只能看到一部分的旋转.
         */
        @JvmStatic
        @BeforeClass
        fun saveRotation() {
            val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
            savedAccelerometerRotation = Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 1)
            savedUserRotation = Settings.System.getInt(resolver, Settings.System.USER_ROTATION, Surface.ROTATION_0)
        }

        /** Puts back the rotation settings found by [saveRotation]. zh-CN: 还原 [saveRotation] 保存的旋转设置. */
        @JvmStatic
        @AfterClass
        fun restoreRotation() {
            val rotation = when {
                savedAccelerometerRotation != 0 -> UiAutomation.ROTATION_UNFREEZE
                savedUserRotation == Surface.ROTATION_90 -> UiAutomation.ROTATION_FREEZE_90
                savedUserRotation == Surface.ROTATION_180 -> UiAutomation.ROTATION_FREEZE_180
                savedUserRotation == Surface.ROTATION_270 -> UiAutomation.ROTATION_FREEZE_270
                else -> UiAutomation.ROTATION_FREEZE_0
            }
            InstrumentationRegistry.getInstrumentation().uiAutomation.setRotation(rotation)
        }

        private val FIRST_ROW = listOf(
            R.id.explorer_menu_back, R.id.explorer_menu_forward, R.id.explorer_menu_home, R.id.explorer_menu_up, R.id.explorer_menu_refresh,
        )
        private val SECOND_ROW = listOf(
            R.id.explorer_menu_copy_path, R.id.explorer_menu_set_home, R.id.explorer_menu_add_favorite,
            R.id.explorer_menu_favorites, R.id.explorer_menu_recent,
        )

        // The 11 string directories of the host: values (through German, which has none of its own), values-en,
        // values-zh, values-zh-rHK, values-zh-rTW, values-ja, values-ko, values-fr, values-es, values-ru, values-ar.
        // zh-CN: 宿主的 11 个字符串目录: values (经没有自己目录的德语), values-en, values-zh, values-zh-rHK, values-zh-rTW, values-ja,
        // values-ko, values-fr, values-es, values-ru, values-ar.
        private val LOCALES = listOf(
            Locale.GERMAN, Locale.ENGLISH, Locale.SIMPLIFIED_CHINESE, Locale.forLanguageTag("zh-HK"), Locale.TRADITIONAL_CHINESE,
            Locale.JAPANESE, Locale.KOREAN, Locale.FRENCH, Locale.forLanguageTag("es"), Locale.forLanguageTag("ru"),
            Locale.forLanguageTag("ar"),
        )
    }
}
