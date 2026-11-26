package org.autojs.autojs.ui.main

import android.animation.ValueAnimator
import android.content.Context
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.ui.main.plugin.PluginFloatingActionMenu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicReference

/**
 * The floating action menus of the home "File" tab (FloatingActionMenu) and "Plugins" tab (PluginFloatingActionMenu) stay
 * open when they are expanded again while the collapse animation runs. Starting the expand animation cancels the running
 * collapse, and ViewPropertyAnimator calls the end callback of the collapse at once; it hid the menu that had just been
 * expanded, which then could not be seen or tapped until the next expand. Covered: an expand right after the collapse
 * (in the same main thread task, so the collapse always runs) and one in the middle of it; a collapse left to finish still
 * hides the menu. Needs animations on (animator duration scale above 0).
 *
 * zh-CN: 主页 "文件" 标签页 (FloatingActionMenu) 与 "插件" 标签页 (PluginFloatingActionMenu) 的浮动按钮菜单, 在收起动画进行中再次展开时保持打开.
 * 启动展开动画会取消进行中的收起动画, ViewPropertyAnimator 随即调用收起动画的结束回调; 此前它会把刚展开的菜单隐藏, 菜单在下次展开之前看不见也点不到.
 * 覆盖: 收起后立即展开 (在同一个主线程任务中, 因此收起动画一定在进行) 与收起动画中途展开; 让收起动画完成时仍会隐藏菜单. 需要开启动画 (动画时长缩放大于 0).
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
@RunWith(AndroidJUnit4::class)
class FloatingActionMenuCollapseRaceDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext

    private class Menu(val name: String, val view: View, val expand: () -> Unit, val collapse: () -> Unit, val isExpanded: () -> Boolean)

    @Before
    fun animationsOn() {
        assumeTrue("Animations are off (animator duration scale 0)", ValueAnimator.areAnimatorsEnabled())
    }

    @Test
    fun fileTabMenuStaysOpenWhenExpandedDuringTheCollapse() = checkRace {
        FloatingActionMenu(themed()).let { Menu("FloatingActionMenu", it, it::expand, it::collapse, it::isExpanded) }
    }

    @Test
    fun pluginsTabMenuStaysOpenWhenExpandedDuringTheCollapse() = checkRace {
        PluginFloatingActionMenu(themed()).let { Menu("PluginFloatingActionMenu", it, it::expand, it::collapse, it::isExpanded) }
    }

    private fun checkRace(create: () -> Menu) {
        val menu = onMain { create().also { it.view.visibility = View.INVISIBLE } }
        val name = menu.name

        onMain { menu.expand() }
        SystemClock.sleep(SETTLE_MS)
        onMain {
            menu.collapse()
            menu.expand()
            checkOpen("$name, expanded right after the collapse", menu)
        }
        SystemClock.sleep(SETTLE_MS)
        onMain { checkOpen("$name, once the animations of that expand ended", menu) }

        onMain { menu.collapse() }
        SystemClock.sleep(MID_COLLAPSE_MS)
        onMain {
            assertFalse("$name: collapsing", menu.isExpanded())
            menu.expand()
            checkOpen("$name, expanded in the middle of the collapse", menu)
        }
        SystemClock.sleep(SETTLE_MS)
        onMain { checkOpen("$name, once the animations of that expand ended", menu) }

        onMain { menu.collapse() }
        SystemClock.sleep(SETTLE_MS)
        onMain {
            assertFalse("$name: collapsed", menu.isExpanded())
            assertEquals("$name: a collapse left to finish hides the menu", View.INVISIBLE, menu.view.visibility)
        }
    }

    private fun checkOpen(case: String, menu: Menu) {
        assertTrue("$case: the menu should be expanded", menu.isExpanded())
        assertEquals("$case: the menu should be visible", View.VISIBLE, menu.view.visibility)
    }

    private fun themed(): Context = ContextThemeWrapper(context, context.applicationInfo.theme)

    private fun <T> onMain(block: () -> T): T {
        val outcome = AtomicReference<Result<T>>()
        instrumentation.runOnMainSync { outcome.set(runCatching(block)) }
        return requireNotNull(outcome.get()).getOrThrow()
    }

    companion object {

        /** Longer than the animations of the menus (250 ms). zh-CN: 长于菜单的动画 (250 毫秒). */
        private const val SETTLE_MS = 800L

        /** Within the collapse animation (250 ms). zh-CN: 在收起动画 (250 毫秒) 之内. */
        private const val MID_COLLAPSE_MS = 100L
    }
}
