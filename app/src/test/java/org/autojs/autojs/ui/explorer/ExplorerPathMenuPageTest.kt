package org.autojs.autojs.ui.explorer

import org.autojs.autojs.ui.explorer.ExplorerPathMenuPage.Action
import org.autojs.autojs.ui.explorer.ExplorerPathMenuPage.Outcome
import org.autojs.autojs.ui.explorer.ExplorerPathMenuPage.Page
import org.autojs.autojs.ui.explorer.ExplorerPathMenuPage.Scroll
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ExplorerPathMenuPage] (docs/explorer/ROADMAP.md P6.2 / P6.3, D14 / D16 / D17, T19): what each kind of action does to
 * the panel, the scroll after "More", the pages with their scroll positions, a suspension for an input dialog, and the
 * direction of a swipe in LTR and RTL.
 *
 * zh-CN: [ExplorerPathMenuPage] (ROADMAP P6.2 / P6.3, D14 / D16 / D17, T19): 各类操作对面板的影响, "更多" 之后的滚动, 各页及其滚动
 * 位置, 为输入对话框暂时收起, 以及 LTR / RTL 下滑动的方向.
 */
class ExplorerPathMenuPageTest {

    @Test
    fun actionsThatChangeThePathCloseThePanelAndDialogsKeepIt() {
        val state = ExplorerPathMenuPage()
        assertEquals(Outcome.DISMISS, state.outcomeOf(Action.NAVIGATE))
        assertEquals(Outcome.DISMISS, state.outcomeOf(Action.OPEN_FILE))
        assertEquals(Outcome.DISMISS, state.outcomeOf(Action.COPY_PATH))
        // Access method, privileged edit backups, file manager settings, columns, extensions, set as working directory.
        assertEquals(Outcome.KEEP, state.outcomeOf(Action.DIALOG))
        assertEquals(Outcome.KEEP, state.outcomeOf(Action.SETTINGS))
        assertEquals(Outcome.KEEP, state.outcomeOf(Action.IN_PANEL))
        assertEquals(Outcome.SUSPEND, state.outcomeOf(Action.INPUT_DIALOG))
    }

    @Test
    fun expandingMoreScrollsToTheEnd() {
        val state = ExplorerPathMenuPage()
        assertEquals(Scroll.END, state.scrollAfterMore(expanded = true))
        assertEquals(Scroll.KEEP, state.scrollAfterMore(expanded = false))
    }

    @Test
    fun pagesKeepTheHomeScrollAndStartAtTheTop() {
        val state = ExplorerPathMenuPage()
        assertEquals(Page.HOME, state.page)
        state.saveScroll(240)
        assertTrue(state.open(Page.FAVORITES))
        assertFalse(state.open(Page.FAVORITES))
        assertEquals(0, state.scrollY)
        state.saveScroll(90)
        assertEquals(90, state.scrollY)
        // Back to the home page at its position; the second-level page starts afresh next time.
        assertTrue(state.back())
        assertEquals(Page.HOME, state.page)
        assertEquals(240, state.scrollY)
        assertFalse(state.back())
        assertTrue(state.open(Page.RECENT))
        assertEquals(0, state.scrollY)
        state.saveScroll(-5)
        assertEquals(0, state.pageScrollY)
    }

    @Test
    fun aDialogKeepsTheStateAndAClosedPanelStartsAfresh() {
        val state = ExplorerPathMenuPage()
        state.saveScroll(120)
        state.open(Page.RECENT)
        state.saveScroll(30)
        // Closed for an input dialog: the state stays for the panel opened again.
        state.onDismissed(Outcome.SUSPEND)
        assertTrue(state.isSuspended)
        assertTrue(state.resume())
        assertFalse(state.resume())
        assertEquals(Page.RECENT, state.page)
        assertEquals(30, state.scrollY)
        assertEquals(120, state.homeScrollY)
        // Closed otherwise (a path change, Back, a touch outside): the next panel is the home page at the top.
        state.onDismissed(Outcome.DISMISS)
        assertFalse(state.isSuspended)
        assertEquals(Page.HOME, state.page)
        assertEquals(0, state.scrollY)
        assertEquals(0, state.pageScrollY)
    }

    @Test
    fun swipingTowardTheEndPinsAndIsMirroredInRtl() {
        assertTrue(ExplorerPathMenuPage.isTowardEnd(40f, rtl = false))
        assertFalse(ExplorerPathMenuPage.isTowardEnd(-40f, rtl = false))
        assertTrue(ExplorerPathMenuPage.isTowardEnd(-40f, rtl = true))
        assertFalse(ExplorerPathMenuPage.isTowardEnd(40f, rtl = true))
        assertFalse(ExplorerPathMenuPage.isTowardEnd(0f, rtl = false))
        assertFalse(ExplorerPathMenuPage.isTowardEnd(0f, rtl = true))
    }
}
