package org.autojs.autojs.ui.log

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.console.ConsoleView
import org.autojs.autojs.ui.ActivityRecreationSupport
import org.autojs.autojs.ui.ActivityRecreationSupport.Path
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList

/**
 * feedback-680 P4.2: the log page keeps its scroll position, its pinch-zoomed text size and the typed command
 * when it is recreated from saved state in the same process.
 *
 * zh-CN: feedback-680 P4.2: 日志页在同一进程内从保存状态重建时, 保留滚动位置, 双指缩放后的文字大小与已输入的命令.
 */
@RunWith(AndroidJUnit4::class)
class LogActivityStateRestoreDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val support = ActivityRecreationSupport(instrumentation)
    private val activities = CopyOnWriteArrayList<LogActivity>()

    @Before
    fun setUp() {
        val console = AutoJs.instance.globalConsole
        repeat(ENTRY_COUNT) { index ->
            console.println(Log.INFO, "p4 log page line ${index.toString().padStart(4, '0')}")
        }
    }

    @After
    fun tearDown() {
        support.onMain {
            activities.filterNot { it.isDestroyed }.forEach { it.finishAndRemoveTask() }
        }
        instrumentation.waitForIdleSync()
        SystemClock.sleep(ACTIVITY_FINISH_DELAY_MS)
    }

    @Test
    fun scrollTextSizeAndInputSurviveInProcessRecreation() = verifyRoundTrip(Path.RECREATE)

    @Test
    fun scrollTextSizeAndInputSurviveDontKeepActivities() = verifyRoundTrip(Path.DONT_KEEP_ACTIVITIES)

    @Test
    fun followingNewestStaysAtNewestAfterRecreation() {
        val first = launch()
        val console = consoleOf(first)
        awaitLoaded(console)
        val anchor = support.onMain { console.captureScrollAnchor() }
        assertNotNull(anchor)
        assertTrue("A freshly opened log page should follow the newest entry", anchor!!.followsNewest)

        val restored = consoleOf(support.recreate(Path.RECREATE, first, LogActivity::class.java).also { activities += it })
        awaitLoaded(restored)
        support.waitUntil("The recreated log page should still show the newest entry") {
            support.onMain { restored.captureScrollAnchor()?.followsNewest == true }
        }
    }

    /**
     * A state saved by an earlier process is not applied (entry ids restart), and since that process showed entries
     * that are gone now, a notice says so until the log is cleared (feedback-680 P4.1: an empty dark page otherwise).
     * zh-CN: 先前进程保存的状态不被应用 (条目 id 重新计数); 由于那个进程显示过的条目已经丢失, 显示一条说明直到日志被清空
     * (feedback-680 P4.1: 否则只剩一片深色空白).
     */
    @Test
    fun stateFromAnotherProcessShowsNoticeInsteadOfApplying() {
        val first = launch()
        val console = consoleOf(first)
        awaitLoaded(console)
        assertFalse("A freshly opened log page should not show the restart notice", support.onMain { noticeOf(console).isShown })
        val state = Bundle().also { bundle -> support.onMain { console.saveDisplayState(bundle) } }
        state.putString(STATE_CONSOLE_TOKEN, "another-process:0")
        state.putFloat(STATE_TEXT_SIZE, FOREIGN_TEXT_SIZE)
        support.onMain { console.restoreDisplayState(state) }
        assertFalse("A state saved by another process should not be applied", support.onMain { console.textSize } == FOREIGN_TEXT_SIZE)
        // Once the kept entries of earlier processes are read (P4.4), the notice says whether they came back.
        // zh-CN: 先前进程保留的条目读取完毕后 (P4.4), 说明行指出它们是否已恢复.
        support.waitUntil("A state saved by another process should show the restart notice") {
            support.onMain { noticeOf(console).isShown }
        }
        val restored = AutoJs.instance.globalConsole.restoredEntryCount ?: 0
        val expected = if (restored > 0) R.string.text_console_entries_restored_after_restart else R.string.text_console_entries_unavailable_after_restart
        assertEquals(context.getString(expected), support.onMain { (noticeOf(console) as TextView).text.toString() })

        AutoJs.instance.globalConsole.clear()
        support.waitUntil("Clearing the log should hide the restart notice") {
            support.onMain { !noticeOf(console).isShown }
        }
    }

    private fun verifyRoundTrip(path: Path) {
        val first = launch()
        val console = consoleOf(first)
        awaitLoaded(console)
        support.onMain {
            console.textSize = ZOOMED_TEXT_SIZE
            console.inputView.text = TYPED_COMMAND
        }
        val anchor = scrollToMiddle(console)

        val restoredActivity = support.recreate(path, first, LogActivity::class.java)
        activities += restoredActivity
        val restored = consoleOf(restoredActivity)
        awaitLoaded(restored)
        support.waitUntil("The recreated log page should scroll back to entry ${anchor.entryId} ($path)") {
            support.onMain { restored.captureScrollAnchor() } == anchor
        }
        assertEquals(ZOOMED_TEXT_SIZE, support.onMain { restored.textSize })
        assertEquals(TYPED_COMMAND, support.onMain { restored.inputView.text.toString() })
        assertFalse("Recreated in the same process, the log page keeps its entries and shows no restart notice ($path)",
            support.onMain { noticeOf(restored).isShown })
    }

    private fun noticeOf(console: ConsoleView): View = console.findViewById(R.id.restart_notice)

    private fun scrollToMiddle(console: ConsoleView): ConsoleView.ScrollAnchor {
        val list = console.logListView
        val middle = support.onMain { list.adapter!!.itemCount / 2 }
        support.onMain { (list.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(middle, 0) }
        support.waitUntil("The log list should settle in the middle") {
            support.onMain {
                (list.layoutManager as LinearLayoutManager).findFirstVisibleItemPosition() == middle &&
                    list.canScrollVertically(1)
            }
        }
        val anchor = support.onMain { console.captureScrollAnchor() }
        assertNotNull(anchor)
        assertFalse(anchor!!.followsNewest)
        return anchor
    }

    private fun launch(): LogActivity {
        val monitor = instrumentation.addMonitor(LogActivity::class.java.name, null, false)
        val launched = try {
            context.startActivity(Intent(context, LogActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            instrumentation.waitForMonitorWithTimeout(monitor, LAUNCH_TIMEOUT_MS) as? LogActivity
        } finally {
            instrumentation.removeMonitor(monitor)
        }
        assertNotNull("LogActivity should launch", launched)
        activities += launched!!
        return launched
    }

    private fun consoleOf(activity: LogActivity): ConsoleView =
        support.onMain { activity.findViewById<ConsoleView>(R.id.console) }

    private fun awaitLoaded(console: ConsoleView) {
        support.waitUntil("The log page should list the test entries") {
            support.onMain {
                val list = console.logListView
                (list.adapter?.itemCount ?: 0) >= ENTRY_COUNT && list.isLaidOut && list.childCount > 0
            }
        }
    }

    private companion object {
        private const val ENTRY_COUNT = 400
        private const val ZOOMED_TEXT_SIZE = 21f
        private const val FOREIGN_TEXT_SIZE = 30f
        private const val STATE_CONSOLE_TOKEN = "console_view_console_token"
        private const val STATE_TEXT_SIZE = "console_view_text_size"
        private const val TYPED_COMMAND = "p4.typed.command"
        private const val LAUNCH_TIMEOUT_MS = 30_000L
        private const val ACTIVITY_FINISH_DELAY_MS = 500L
    }

}
