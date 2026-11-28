package org.autojs.autojs.ui.main

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.viewpager.widget.ViewPager
import com.google.android.material.floatingactionbutton.FloatingActionButton
import org.autojs.autojs.core.plugin.center.PluginCenterFragment
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.ui.doc.DocumentationFragment
import org.autojs.autojs.ui.main.plugin.PluginFragment
import org.autojs.autojs.ui.main.scripts.ExplorerFragment
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The page events of the tabs of the home page (docs/multi-column/ROADMAP.md P9.2, appendix A Q8, T66, T67).
 *
 * - The home page opening on the "Plugins" tab before its first layout, as a script that switches the tab right after the
 *   page opens does (tools/plugin-center/p9_columns_check.py tab): the pager instantiates a new PluginFragment as the shown
 *   page and the page gets onPageShow before it is attached. Before T66 its onPageShow asked the child fragment manager and
 *   the app crashed ("has not been attached yet"); the case reproduces that start every time by moving the pager in
 *   onActivityStarted, and then checks that the page shows Plugin Center.
 * - The first change of tabs hides the page the home page opened on, also after the activity is recreated on the
 *   "Plugins" tab (T67): before, the page shown as the pager instantiated it was never hidden, so it still took the
 *   search of the toolbar and kept its long press on the floating button.
 *
 * zh-CN: 主页各标签页的页面事件 (docs/multi-column/ROADMAP.md P9.2, 附录 A Q8, T66, T67).
 *
 * - 主页在第一次布局之前就落在 "插件" 标签 (如同在页面打开后立即切换标签的脚本, tools/plugin-center/p9_columns_check.py tab): ViewPager
 *   把新建的 PluginFragment 作为显示中的页面实例化, 页面在 attach 之前就收到 onPageShow. T66 之前其 onPageShow 访问子 FragmentManager,
 *   应用崩溃 ("has not been attached yet"); 本用例在 onActivityStarted 中移动 ViewPager, 每次都重现这种启动, 然后核对页面显示插件中心.
 * - 第一次切换标签时隐藏主页打开时所在的页面, Activity 在 "插件" 标签重建之后也是如此 (T67): 此前 ViewPager 实例化时显示的页面从未被隐藏,
 *   因此仍会响应工具栏的搜索, 并保留其对悬浮按钮长按的处理.
 */
@RunWith(AndroidJUnit4::class)
class MainActivityTabPagesDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private var welcomeDone: Boolean? = null

    @Before
    fun noWelcome() {
        welcomeDone = MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.storedOrNull()
        MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.set(true, commit = true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    @After
    fun restoreWelcome() {
        MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.set(welcomeDone, commit = true)
    }

    @Test
    fun theHomePageOpensOnThePluginsTabBeforeItsFirstLayout() {
        var movedBeforeTheFirstPopulate: Boolean? = null
        val callbacks = object : SimpleLifecycleCallbacks() {
            override fun onActivityStarted(activity: Activity) {
                if (activity !is MainActivity || movedBeforeTheFirstPopulate != null) return
                val pager = activity.findViewById<ViewPager>(R.id.viewpager)
                // No page instantiated yet: the first populate comes with the first measure.
                // zh-CN: 尚未实例化任何页面: 第一次 populate 随第一次测量进行.
                movedBeforeTheFirstPopulate = pager.childCount == 0 && pager.adapter != null
                pager.setCurrentItem(activity.pluginsIndex, false)
            }
        }
        val application = context.applicationContext as Application
        application.registerActivityLifecycleCallbacks(callbacks)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                application.unregisterActivityLifecycleCallbacks(callbacks)
                val home = Home(scenario)
                assertEquals("The pager moved to \"Plugins\" before it populated", true, movedBeforeTheFirstPopulate)
                assertEquals("Resumed", Lifecycle.State.RESUMED, scenario.state)
                home.awaitShown(PluginFragment::class.java)
                // The page goes on as it does when opened by a tap: Plugin Center comes with its list.
                // zh-CN: 页面照常继续, 与点按打开时一样: 插件中心及其列表出现.
                home.await({ "Plugin Center shows its list on the \"Plugins\" tab" }, 30_000L) {
                    val page = home.page(PluginFragment::class.java)
                    val center = page.childFragmentManager.fragments.filterIsInstance<PluginCenterFragment>().firstOrNull()
                    center != null && center.isAdded && center.view?.findViewById<View>(R.id.plugin_center_recycler_view)?.isShown == true
                }
                home.switchTo(home.activity.filesItemIndex)
                home.awaitShown(ExplorerFragment::class.java)
            }
        } finally {
            application.unregisterActivityLifecycleCallbacks(callbacks)
        }
    }

    @Test
    fun theFirstChangeOfTabsHidesThePageTheHomePageOpenedOn() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val home = Home(scenario)
            home.switchTo(home.activity.filesItemIndex)
            home.awaitShown(ExplorerFragment::class.java)
            home.switchTo(home.activity.pluginsIndex)
            home.awaitShown(PluginFragment::class.java)
            home.switchTo(home.activity.docsItemIndex)
            home.awaitShown(DocumentationFragment::class.java)
            home.switchTo(home.activity.filesItemIndex)
            home.awaitShown(ExplorerFragment::class.java)
        }
    }

    @Test
    fun afterARecreationOnThePluginsTabTheFirstChangeOfTabsHidesIt() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            Home(scenario).run {
                switchTo(activity.pluginsIndex)
                awaitShown(PluginFragment::class.java)
            }
            scenario.recreate()
            val home = Home(scenario)
            home.awaitShown(PluginFragment::class.java)
            home.switchTo(home.activity.filesItemIndex)
            home.awaitShown(ExplorerFragment::class.java)
            // The long press that opens Plugin Center left the floating button with the page.
            // zh-CN: 打开插件中心的长按随页面一起离开了悬浮按钮.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) home.main {
                assertFalse("No long press on the floating button of \"Files\"", home.activity.findViewById<FloatingActionButton>(R.id.fab).hasOnLongClickListeners())
            }
        }
    }

    private inner class Home(scenario: ActivityScenario<MainActivity>) {

        lateinit var activity: MainActivity
            private set

        init {
            scenario.onActivity { activity = it }
        }

        fun <T> main(block: () -> T): T {
            var result: Any? = null
            instrumentation.runOnMainSync { result = block() }
            @Suppress("UNCHECKED_CAST")
            return result as T
        }

        fun await(message: () -> String, timeoutMs: Long = 15_000L, condition: () -> Boolean) {
            val deadline = SystemClock.uptimeMillis() + timeoutMs
            do {
                if (main { runCatching(condition).getOrDefault(false) }) return
                SystemClock.sleep(50L)
            } while (SystemClock.uptimeMillis() < deadline)
            assertTrue(main(message), main(condition))
        }

        fun switchTo(index: Int) {
            main { activity.findViewById<ViewPager>(R.id.viewpager).setCurrentItem(index, false) }
            instrumentation.waitForIdleSync()
        }

        fun pages(): List<ViewPagerFragment> = activity.supportFragmentManager.fragments.filterIsInstance<ViewPagerFragment>()

        fun page(type: Class<out ViewPagerFragment>): ViewPagerFragment = pages().first { type.isInstance(it) }

        /** Only the page of [type] counts as shown. zh-CN: 只有 [type] 的页面处于显示状态. */
        fun awaitShown(type: Class<out ViewPagerFragment>) = await({
            "Only ${type.simpleName} is shown: " + pages().joinToString { "${it.javaClass.simpleName}=${it.isShown}" }
        }) {
            val pages = pages()
            pages.size == PAGES && pages.all { it.isShown == type.isInstance(it) }
        }
    }

    private open class SimpleLifecycleCallbacks : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    private companion object {
        // Files, Documentation, Plugins, Tasks. zh-CN: 文件, 文档, 插件, 任务.
        const val PAGES = 4
    }
}
