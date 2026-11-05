package org.autojs.autojs.core.plugin.guide

import org.autojs.autojs.core.plugin.guide.MissingPluginGuideLedger.Offer
import org.autojs.autojs.core.plugin.guide.MissingPluginGuideLedger.Phase
import org.autojs.autojs.core.plugin.guide.MissingPluginGuideLedger.Plugin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.lang.ref.WeakReference

/** docs/feedback-680/ROADMAP.md P5.1: one guide per script run, merged reports, and "not again until restart". */
class MissingPluginGuideLedgerTest {

    private val openCv = Plugin("pkg.opencv", "OpenCV")
    private val pinyin = Plugin("pkg.pinyin", "Pinyin")

    @Test
    fun firstReportPresentsAndRepeatsAreDropped() {
        val ledger = MissingPluginGuideLedger()
        val run = Any()
        val (state, offer) = ledger.offer(run, listOf(openCv))!!
        assertEquals(Offer.PRESENT, offer)
        assertEquals(Phase.PENDING, state.phase)
        repeat(3) { assertEquals(Offer.NONE, ledger.offer(run, listOf(openCv))!!.second) }
        assertEquals(listOf(openCv), ledger.pluginsOf(state))
    }

    @Test
    fun newPluginsJoinPendingOrShownGuide() {
        val ledger = MissingPluginGuideLedger()
        val run = Any()
        val (state, _) = ledger.offer(run, listOf(openCv))!!
        assertEquals(Offer.REFRESH, ledger.offer(run, listOf(pinyin))!!.second)
        ledger.markShowing(state)
        assertEquals(Offer.NONE, ledger.offer(run, listOf(openCv, pinyin))!!.second)
        assertEquals(listOf(openCv, pinyin), ledger.pluginsOf(state))
    }

    @Test
    fun noGuideAfterTheRunWasGuided() {
        val ledger = MissingPluginGuideLedger()
        val run = Any()
        val (state, _) = ledger.offer(run, listOf(openCv))!!
        ledger.markShowing(state)
        ledger.finish(state)
        assertEquals(Offer.NONE, ledger.offer(run, listOf(pinyin))!!.second)
        ledger.markShowing(state)
        assertEquals(Phase.DONE, state.phase)
    }

    @Test
    fun otherRunsAreGuidedOnTheirOwn() {
        val ledger = MissingPluginGuideLedger()
        val (first, _) = ledger.offer(Any(), listOf(openCv))!!
        ledger.finish(first)
        assertEquals(Offer.PRESENT, ledger.offer(Any(), listOf(openCv))!!.second)
    }

    @Test
    fun suppressedPluginsAreDroppedForEveryRun() {
        val ledger = MissingPluginGuideLedger()
        val run = Any()
        val (state, _) = ledger.offer(run, listOf(openCv, pinyin))!!
        ledger.suppress(listOf(openCv.packageName))
        assertEquals(listOf(pinyin), ledger.pluginsOf(state))
        assertNull(ledger.offer(Any(), listOf(openCv)))
        assertEquals(Offer.PRESENT, ledger.offer(Any(), listOf(openCv, pinyin))!!.second)
    }

    @Test
    fun runsAreHeldWeakly() {
        val ledger = MissingPluginGuideLedger()
        var run: Any? = Any()
        val ref = WeakReference(run)
        val (state, _) = ledger.offer(run!!, listOf(openCv))!!
        assertSame(state, ledger.offer(run, listOf(openCv))!!.first)
        @Suppress("UNUSED_VALUE")
        run = null
        repeat(20) {
            if (ref.get() == null) return
            System.gc()
            Thread.sleep(20)
        }
        assertNull("the ledger keeps the run alive", ref.get())
    }

}
