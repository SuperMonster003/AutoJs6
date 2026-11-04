package org.autojs.autojs.core.plugin.center

import android.content.Intent
import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.View
import android.view.ViewGroup
import android.view.Gravity
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.viewpager.widget.PagerAdapter
import org.autojs.autojs.ui.pager.ScrollControllableViewPager
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PluginIconGestureDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var activity: Activity
    private lateinit var icon: PluginIconView
    private var clicks = 0
    private var longClicks = 0
    private var downTime = 0L

    @Before
    fun attachIcon() {
        activity = instrumentation.startActivitySync(
            Intent().setClassName(instrumentation.targetContext, "org.autojs.autojs.engine.RuntimeCaptureFixtureActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        instrumentation.runOnMainSync {
            icon = PluginIconView(activity).apply {
                setImageDrawable(ColorDrawable(Color.BLUE))
                setOnClickListener { clicks++ }
                setOnLongClickListener { longClicks++; true }
            }
            activity.setContentView(FrameLayout(activity).apply {
                addView(icon, FrameLayout.LayoutParams(400, 400))
            })
        }
        instrumentation.waitForIdleSync()
    }

    @After
    fun finishActivity() {
        if (::activity.isInitialized) instrumentation.runOnMainSync { activity.finish() }
    }

    @Test
    fun stationaryPressStillLaunchesExactlyOneLongPress() {
        down()
        waitForLongPress()
        event(MotionEvent.ACTION_UP)
        instrumentation.waitForIdleSync()
        assertEquals(1, longClicks)
        assertEquals(0, clicks)
    }

    @Test
    fun shortTapAndSmallFingerJitterStillClick() {
        down()
        event(MotionEvent.ACTION_MOVE, 201f, 201f)
        event(MotionEvent.ACTION_UP, 201f, 201f)
        instrumentation.waitForIdleSync()
        assertEquals(1, clicks)
        assertEquals(0, longClicks)
    }

    @Test
    fun parentCancelOutsideTheCircleRemovesThePendingLongPress() {
        down()
        event(MotionEvent.ACTION_CANCEL, -100f, 200f)
        waitForLongPress()
        assertNoAction()
        instrumentation.runOnMainSync { assertFalse(icon.isPressed) }
    }

    @Test
    fun verticalDragOutsideTheIconDoesNotLongPressOrClickOnRelease() {
        down()
        event(MotionEvent.ACTION_MOVE, 200f, -100f)
        waitForLongPress()
        event(MotionEvent.ACTION_UP, 200f, -100f)
        assertNoAction()
    }

    @Test
    fun horizontalDragOutsideTheIconDoesNotLongPress() {
        down()
        event(MotionEvent.ACTION_MOVE, -100f, 200f)
        event(MotionEvent.ACTION_CANCEL, -100f, 200f)
        waitForLongPress()
        assertNoAction()
    }

    @Test
    fun leavingTheCircleNearItsEdgeAlsoCancelsBelowTouchSlop() {
        downTime = SystemClock.uptimeMillis()
        event(MotionEvent.ACTION_DOWN, 398f, 200f)
        event(MotionEvent.ACTION_MOVE, 402f, 200f)
        waitForLongPress()
        event(MotionEvent.ACTION_UP, 402f, 200f)
        assertNoAction()
    }

    @Test
    fun movementWithinTheCircleBeyondTouchSlopCancelsAndCannotRearmOnReturn() {
        down()
        val movement = ViewConfiguration.get(activity).scaledTouchSlop + 2f
        assertTrue(movement < 100)
        event(MotionEvent.ACTION_MOVE, 200f + movement, 200f)
        event(MotionEvent.ACTION_MOVE, 200f, 200f)
        waitForLongPress()
        event(MotionEvent.ACTION_UP)
        assertNoAction()
        // A later, independent tap remains usable.
        down()
        event(MotionEvent.ACTION_UP)
        instrumentation.waitForIdleSync()
        assertEquals(1, clicks)
    }

    @Test
    fun wizardLongPressHasNoActionEvenWhenTheFingerIsReleased() {
        instrumentation.runOnMainSync {
            icon.setOnLongClickListener(null)
            icon.isLongClickable = false
            icon.ignoreLongPress = true
        }
        down()
        waitForLongPress()
        event(MotionEvent.ACTION_UP)
        assertNoAction()
        down()
        event(MotionEvent.ACTION_UP)
        instrumentation.waitForIdleSync()
        assertEquals(1, clicks)
    }

    @Test
    fun recyclerViewCanTakeOverASwipeStartingOnTheIcon() {
        lateinit var recycler: RecyclerView
        instrumentation.runOnMainSync {
            (icon.parent as ViewGroup).removeView(icon)
            recycler = RecyclerView(activity).apply {
                layoutManager = LinearLayoutManager(activity)
                adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                    override fun getItemCount() = 1
                    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
                    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                        val row = FrameLayout(activity).apply {
                            layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 6000)
                            addView(icon, FrameLayout.LayoutParams(400, 400).apply { topMargin = 300 })
                        }
                        return object : RecyclerView.ViewHolder(row) {}
                    }
                }
            }
            activity.setContentView(recycler)
        }
        instrumentation.waitForIdleSync()
        downTime = SystemClock.uptimeMillis()
        dispatch(recycler, MotionEvent.ACTION_DOWN, 200f, 500f)
        dispatch(recycler, MotionEvent.ACTION_MOVE, 200f, 200f)
        dispatch(recycler, MotionEvent.ACTION_MOVE, 200f, 100f)
        waitForLongPress()
        dispatch(recycler, MotionEvent.ACTION_UP, 200f, 100f)
        assertNoAction()
        instrumentation.runOnMainSync { assertTrue("The list must scroll", recycler.computeVerticalScrollOffset() > 0) }
    }

    @Test
    fun homeViewPagerCanTakeOverASwipeStartingOnTheIcon() {
        lateinit var pager: ScrollControllableViewPager
        var x = 0f
        var y = 0f
        instrumentation.runOnMainSync {
            (icon.parent as ViewGroup).removeView(icon)
            ScrollControllableViewPager.setPageScrollEnabled(true)
            pager = ScrollControllableViewPager(activity).apply {
                adapter = object : PagerAdapter() {
                    override fun getCount() = 2
                    override fun isViewFromObject(view: View, obj: Any) = view === obj
                    override fun instantiateItem(container: ViewGroup, position: Int): Any {
                        return FrameLayout(activity).also { page ->
                            if (position == 0) page.addView(icon, FrameLayout.LayoutParams(400, 400, Gravity.CENTER))
                            container.addView(page)
                        }
                    }
                    override fun destroyItem(container: ViewGroup, position: Int, obj: Any) { container.removeView(obj as View) }
                }
            }
            activity.setContentView(pager)
        }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync { x = icon.left + 200f; y = icon.top + 200f }
        downTime = SystemClock.uptimeMillis()
        dispatch(pager, MotionEvent.ACTION_DOWN, x, y)
        dispatch(pager, MotionEvent.ACTION_MOVE, x - 250f, y)
        dispatch(pager, MotionEvent.ACTION_MOVE, x - pager.width * 0.8f, y)
        waitForLongPress()
        dispatch(pager, MotionEvent.ACTION_UP, x - pager.width * 0.8f, y)
        assertNoAction()
        instrumentation.runOnMainSync { assertEquals("The home tab must change", 1, pager.currentItem) }
    }

    private fun down() {
        downTime = SystemClock.uptimeMillis()
        event(MotionEvent.ACTION_DOWN)
    }

    private fun event(action: Int, x: Float = 200f, y: Float = 200f) {
        dispatch(icon, action, x, y)
    }

    private fun dispatch(view: View, action: Int, x: Float, y: Float) {
        instrumentation.runOnMainSync {
            val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0)
            try { view.dispatchTouchEvent(event) } finally { event.recycle() }
        }
    }

    private fun waitForLongPress() {
        SystemClock.sleep((ViewConfiguration.getLongPressTimeout() + ViewConfiguration.getTapTimeout() + 200).toLong())
        instrumentation.waitForIdleSync()
    }

    private fun assertNoAction() {
        instrumentation.waitForIdleSync()
        assertEquals(0, clicks)
        assertEquals(0, longClicks)
    }
}
