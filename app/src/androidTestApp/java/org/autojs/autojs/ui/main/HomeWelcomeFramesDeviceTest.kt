package org.autojs.autojs.ui.main

import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.TextView
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.floatingactionbutton.FloatingActionButton
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.ui.wizard.WizardUi
import org.autojs.autojs6.R
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/**
 * The welcome snackbar of the setup wizards stays on the home screen until the user acts on it, and the screen must
 * stop drawing once it has slid in. The floating button used to be anchored to the pager while it also dodged the
 * snackbar: in every pre-draw CoordinatorLayout moved it back to the anchor and then up again by an inset offset that
 * grew by the snackbar height each time, so the button looked still while the activity drew about 60 frames a second
 * and waitForIdleSync never returned.
 *
 * Only runOnMainSync is used after the launch, so that a regression fails here instead of blocking in waitForIdleSync.
 *
 * zh-CN: 设置向导的欢迎提示条在用户操作前一直显示, 滑入完成后主页必须停止出帧. 悬浮按钮曾经既锚定在分页上又躲避提示条:
 * CoordinatorLayout 在每次 pre-draw 中先把它移回锚点, 再按每次增加一个提示条高度的偏移量上移, 按钮看似静止, 活动却以约
 * 60 帧/秒持续绘制, waitForIdleSync 永不返回. 启动后只用 runOnMainSync, 使回归在此失败而不是卡在 waitForIdleSync.
 */
class HomeWelcomeFramesDeviceTest {

    @Test
    fun welcomeSnackbarLetsTheHomeScreenStopDrawingAndKeepsTheButtonAboveIt() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val previous = MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.storedOrNull()
        MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.set(false, commit = true)
        try {
            // A new instance, since the welcome is only shown when the home screen is created.
            val activity = ResumedMainActivity.launch(Intent.FLAG_ACTIVITY_CLEAR_TASK)
            val welcome = activity.getString(R.string.text_welcome_to_app, activity.getString(R.string.app_name))
            var coordinator: CoordinatorLayout? = null
            var bar: View? = null
            val deadline = SystemClock.elapsedRealtime() + WELCOME_TIMEOUT_MS
            while (bar == null && SystemClock.elapsedRealtime() < deadline) {
                instrumentation.runOnMainSync {
                    coordinator = WizardUi.findSnackbarAnchor(activity) as? CoordinatorLayout
                    bar = coordinator?.let { findWelcome(it, welcome) }
                }
                if (bar == null) SystemClock.sleep(POLL_MS)
            }
            val parent = checkNotNull(coordinator) { "The home screen has no CoordinatorLayout for snackbars" }
            val welcomeBar = checkNotNull(bar) { "The welcome snackbar did not show within $WELCOME_TIMEOUT_MS ms" }
            // The file tab hides the button without access to the working directory; only a shown button dodges.
            instrumentation.runOnMainSync { parent.findViewById<FloatingActionButton>(R.id.fab).show() }

            // Slide-in (250 ms) and the content fade, the button showing, the first listing of the working directory.
            SystemClock.sleep(SETTLE_MS)
            val draws = AtomicInteger()
            val listener = ViewTreeObserver.OnDrawListener { draws.incrementAndGet() }
            instrumentation.runOnMainSync { activity.window.decorView.viewTreeObserver.addOnDrawListener(listener) }
            SystemClock.sleep(MEASURE_MS)
            var fabBottom = 0
            var fabShown = false
            var barTop = 0
            instrumentation.runOnMainSync {
                activity.window.decorView.viewTreeObserver.removeOnDrawListener(listener)
                val fab = parent.findViewById<View>(R.id.fab)
                fabShown = fab.isShown
                fabBottom = fab.bottom + fab.translationY.toInt()
                barTop = welcomeBar.top + welcomeBar.translationY.toInt()
            }
            val count = draws.get()
            assertTrue("The floating button is not shown, so nothing dodges the welcome snackbar", fabShown)
            assertTrue("The home screen drew $count times in $MEASURE_MS ms while the welcome snackbar stood still", count <= MAX_DRAWS)
            assertTrue("The floating button (bottom $fabBottom) overlaps the welcome snackbar (top $barTop)", fabBottom <= barTop)
            instrumentation.runOnMainSync { activity.finish() }
        } finally {
            MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.set(previous, commit = true)
        }
    }

    /** The direct child of [parent] (the snackbar layout) whose text starts with [welcome]. */
    private fun findWelcome(parent: ViewGroup, welcome: String): View? = (0 until parent.childCount)
        .map { parent.getChildAt(it) }
        .firstOrNull { child ->
            val text = child.findViewById<TextView>(R.id.snackbar_text)?.text
            child.isShown && text != null && text.startsWith(welcome)
        }

    private companion object {
        const val WELCOME_TIMEOUT_MS = 30_000L
        const val POLL_MS = 100L
        const val SETTLE_MS = 1_500L
        const val MEASURE_MS = 3_000L

        /** The looping layout drew about 180 times in [MEASURE_MS]; a still screen draws none. */
        const val MAX_DRAWS = 10
    }
}
