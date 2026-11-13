package org.autojs.autojs.core.accessibility.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionRestoreStateTest {

    private val a = AccessibilityCompanionPolicy.companionOf("io.example.a", "io.example.a/io.example.a.Service", "follow-host")!!
    private val b = AccessibilityCompanionPolicy.companionOf("io.example.b", "io.example.b/io.example.b.Service", "follow-host")!!

    @Test
    fun nothingIsKnownBeforeTheFirstDiscovery() {
        val state = CompanionRestoreState()
        assertNull(state.known())
        assertFalse(state.isSeen(a.packageName))
        assertEquals(emptyList<AccessibilityCompanionPolicy.Companion>(), state.update(emptyMap(), emptyList()))
        assertEquals(emptyList<AccessibilityCompanionPolicy.Companion>(), state.known())
    }

    @Test
    fun anUnreachablePackageKeepsWhatAnEarlierDiscoveryFound() {
        val state = CompanionRestoreState()
        state.update(mapOf(a.packageName to a, b.packageName to b, "io.example.plain" to null), emptyList())
        assertTrue(state.isSeen("io.example.plain"))

        // a cannot be bound this time (stopped), b no longer describes a companion, the plain package is gone.
        assertEquals(listOf(a), state.update(mapOf(b.packageName to null), listOf(a.packageName)))
        assertTrue(state.isSeen(b.packageName))
        assertFalse(state.isSeen("io.example.plain"))

        // Unreachable on the very first discovery: nothing to fall back on.
        assertEquals(emptyList<AccessibilityCompanionPolicy.Companion>(), CompanionRestoreState().update(emptyMap(), listOf(a.packageName)))
    }

    @Test
    fun anUnreachablePackageWithoutAnEarlierReadStaysUnseenUntilItIsRead() {
        // AutoJs6 starts while a is stopped (its INFO service cannot be bound) and b is running.
        val state = CompanionRestoreState()
        assertEquals(listOf(b), state.update(mapOf(b.packageName to b), listOf(a.packageName)))
        assertFalse("a is discovered again later", state.isSeen(a.packageName))
        assertTrue(state.isSeen(b.packageName))

        // Still unreachable on the next discovery: still unseen, nothing made up for it.
        assertEquals(listOf(b), state.update(mapOf(b.packageName to b), listOf(a.packageName)))
        assertFalse(state.isSeen(a.packageName))

        // a runs again and is read; from now on an unreachable a keeps this read.
        assertEquals(listOf(a, b), state.update(mapOf(a.packageName to a, b.packageName to b), emptyList()))
        assertTrue(state.isSeen(a.packageName))
        assertEquals(setOf(a, b), state.update(mapOf(b.packageName to b), listOf(a.packageName)).toSet())
        assertTrue(state.isSeen(a.packageName))
    }

    @Test
    fun aRefreshReplacesOrForgetsOneCompanion() {
        val state = CompanionRestoreState()
        state.update(mapOf(a.packageName to a, b.packageName to b), emptyList())
        val disabled = AccessibilityCompanionPolicy.companionOf(a.packageName, a.serviceComponent, "disabled")!!
        state.refresh(a.packageName, disabled)
        assertEquals(listOf(disabled, b), state.known())
        state.refresh(b.packageName, null)
        assertEquals(listOf(disabled), state.known())
        state.refresh("io.example.new", null)
        assertTrue(state.isSeen("io.example.new"))
    }

    @Test
    fun restoresAreLimitedPerPackageWithinTheWindow() {
        val state = CompanionRestoreState(maxRestores = 2, windowMillis = 1_000L)
        assertTrue(state.tryAcquireRestore(a.packageName, 0L))
        assertTrue(state.tryAcquireRestore(a.packageName, 400L))
        assertFalse(state.tryAcquireRestore(a.packageName, 900L))
        assertTrue("another package has its own budget", state.tryAcquireRestore(b.packageName, 900L))
        assertTrue("the first restore left the window", state.tryAcquireRestore(a.packageName, 1_000L))
        assertFalse(state.tryAcquireRestore(a.packageName, 1_300L))
        assertTrue(state.tryAcquireRestore(a.packageName, 2_000L))
    }

    @Test
    fun theDefaultBudgetAllowsAFewRestoresEveryTenMinutes() {
        assertEquals(5, CompanionRestoreState.MAX_RESTORES)
        assertEquals(600_000L, CompanionRestoreState.RESTORE_WINDOW_MILLIS)
        val state = CompanionRestoreState()
        repeat(5) { assertTrue(state.tryAcquireRestore(a.packageName, it * 1_000L)) }
        assertFalse(state.tryAcquireRestore(a.packageName, 5_000L))
    }

    @Test
    fun aShownNoticeIsRememberedAcrossDiscoveriesUntilCleared() {
        val state = CompanionRestoreState()
        assertFalse(state.isNoticed(a.packageName))
        state.markNoticed(a.packageName)
        state.markNoticed(b.packageName)
        // a cannot be bound while it is stopped and was never discovered before: its notice is still remembered.
        state.update(mapOf(b.packageName to b), listOf(a.packageName))
        assertTrue(state.isNoticed(a.packageName))
        assertEquals(listOf(a.packageName, b.packageName), state.noticed())
        state.clearNoticed(a.packageName)
        assertFalse(state.isNoticed(a.packageName))
        assertEquals(listOf(b.packageName), state.noticed())
    }

    @Test
    fun onlyTheLatestNoticeCheckOfAPackageRunsAndOnlyOnce() {
        val state = CompanionRestoreState()
        val first = state.armNoticeCheck(a.packageName)
        val second = state.armNoticeCheck(a.packageName)
        val other = state.armNoticeCheck(b.packageName)
        assertFalse("superseded by a newer stop", state.takeNoticeCheck(a.packageName, first))
        assertTrue(state.takeNoticeCheck(a.packageName, second))
        assertFalse("consumed", state.takeNoticeCheck(a.packageName, second))
        assertTrue("other packages are independent", state.takeNoticeCheck(b.packageName, other))
    }

    @Test
    fun aNoticeCheckIsDroppedOnceTheServiceIsSeenRunningAgain() {
        val state = CompanionRestoreState()
        val stale = state.armNoticeCheck(a.packageName)
        val other = state.armNoticeCheck(b.packageName)
        state.cancelNoticeCheck(a.packageName)
        assertFalse("the stop ended with the service running again", state.takeNoticeCheck(a.packageName, stale))
        assertTrue("other packages keep their check", state.takeNoticeCheck(b.packageName, other))
        val next = state.armNoticeCheck(a.packageName)
        assertTrue("a later stop arms a new check", state.takeNoticeCheck(a.packageName, next))
    }

}
