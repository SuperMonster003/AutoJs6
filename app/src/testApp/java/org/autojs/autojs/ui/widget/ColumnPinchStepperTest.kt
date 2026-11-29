package org.autojs.autojs.ui.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The step logic of a pinch (docs/multi-column/ROADMAP.md T8, P3.1, P11.1): the threshold, starting from the actual count
 * of "Auto", the bounds, what a gesture stores, and the two directions of the setting.
 *
 * zh-CN: 双指缩放的分档逻辑 (docs/multi-column/ROADMAP.md T8, P3.1, P11.1): 阈值, 从 "自动" 的实际列数出发, 上下限, 手势写入什么, 以及
 * 设置的两个方向.
 */
class ColumnPinchStepperTest {

    private val t = ColumnPinchStepper.DEFAULT_THRESHOLD

    @Test
    fun aStepIsTakenOnlyOnceTheScaleCrossesTheThreshold() {
        val stepper = ColumnPinchStepper(start = 3, max = 6)
        // Pinching in by less than the threshold, in several moves, keeps the count.
        assertFalse(stepper.onScale(0.9f))
        assertFalse(stepper.onScale(0.95f))
        assertEquals(3, stepper.value)
        // Crossing 1 / threshold in total (0.9 * 0.95 * 0.9 < 0.8) takes one step up.
        assertTrue(stepper.onScale(0.9f))
        assertEquals(4, stepper.value)
        // The scale counts from that step: spreading back to where the last step was taken is not yet a step down.
        assertFalse(stepper.onScale(1.2f))
        assertEquals(4, stepper.value)
        assertTrue(stepper.onScale(1.1f))
        assertEquals(3, stepper.value)
    }

    @Test
    fun spreadingTakesStepsDownAndPinchingStepsUp() {
        val stepper = ColumnPinchStepper(start = 4, max = 8)
        assertTrue(stepper.onScale(t))
        assertEquals(3, stepper.value)
        assertTrue(stepper.onScale(t))
        assertEquals(2, stepper.value)
        assertTrue(stepper.onScale(1f / t))
        assertTrue(stepper.onScale(1f / t))
        assertTrue(stepper.onScale(1f / t))
        assertEquals(5, stepper.value)
    }

    @Test
    fun aLargeFactorTakesSeveralStepsAtOnce() {
        val stepper = ColumnPinchStepper(start = 2, max = 10)
        assertTrue(stepper.onScale(1f / (t * t * t * 1.01f)))
        assertEquals(5, stepper.value)
        assertTrue(stepper.onScale(t * t * 1.05f))
        assertEquals(3, stepper.value)
    }

    @Test
    fun startingFromAutoCountsFromTheActualCountAndStoresOnlyAChange() {
        // "Auto" lays the list out in 3 columns: the gesture starts from 3, and only a change becomes a fixed count.
        val stepper = ColumnPinchStepper(start = 3, max = 4)
        assertFalse(stepper.changed)
        assertTrue(stepper.onScale(1f / t))
        assertEquals(4, stepper.value)
        assertTrue(stepper.changed)
        // Back to where it started: nothing to store, so "Auto" stays.
        assertTrue(stepper.onScale(t))
        assertEquals(3, stepper.value)
        assertFalse(stepper.changed)
    }

    @Test
    fun theCountStaysWithinTheBoundsAndTurningBackReactsAfterOneThreshold() {
        val stepper = ColumnPinchStepper(start = 2, max = 3)
        // Up to the limit of the orientation, then no further however far the fingers pinch.
        assertTrue(stepper.onScale(1f / t))
        assertEquals(3, stepper.value)
        repeat(5) { assertFalse(stepper.onScale(1f / t)) }
        assertEquals(3, stepper.value)
        // Turning back takes a step after one threshold, the overshoot is not undone first.
        assertTrue(stepper.onScale(t))
        assertEquals(2, stepper.value)
        // Down to 1 at most, the same at the lower bound.
        assertTrue(stepper.onScale(t))
        assertEquals(1, stepper.value)
        repeat(5) { assertFalse(stepper.onScale(t * t)) }
        assertEquals(1, stepper.value)
        assertTrue(stepper.onScale(1f / t))
        assertEquals(2, stepper.value)
    }

    @Test
    fun aStartBeyondTheLimitIsTightenedFirst() {
        // A stored 6 shows as 4 on this display: the gesture starts from 4, and 4 is not a change.
        val stepper = ColumnPinchStepper(start = 6, max = 4)
        assertEquals(4, stepper.value)
        assertFalse(stepper.changed)
        assertFalse(stepper.onScale(1f / t))
        assertFalse(stepper.changed)
        assertTrue(stepper.onScale(t))
        assertEquals(3, stepper.value)
        assertTrue(stepper.changed)
    }

    @Test
    fun aSingleChoiceNeverChanges() {
        val stepper = ColumnPinchStepper(start = 1, max = 1)
        assertFalse(stepper.onScale(t * t))
        assertFalse(stepper.onScale(1f / (t * t)))
        assertEquals(1, stepper.value)
        assertFalse(stepper.changed)
        // A limit below the lower bound is read as the lower bound.
        assertEquals(1, ColumnPinchStepper(start = 3, max = 0).value)
    }

    @Test
    fun invalidFactorsAreIgnored() {
        val stepper = ColumnPinchStepper(start = 2, max = 5)
        listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY).forEach { assertFalse(stepper.onScale(it)) }
        assertEquals(2, stepper.value)
        // They leave the scale as it was: the next moves count from 1.
        assertFalse(stepper.onScale(0.9f))
        assertTrue(stepper.onScale(0.88f))
        assertEquals(3, stepper.value)
    }

    private fun moreColumns(start: Int, max: Int) = ColumnPinchStepper(start = start, max = max, direction = MultiColumnPinchDirection.MORE_COLUMNS)

    @Test
    fun theDefaultDirectionEnlargesTheItems() {
        assertEquals(MultiColumnPinchDirection.ENLARGE_ITEMS, ColumnPinchStepper(start = 2, max = 4).direction)
        // Both directions from the middle: one step for one threshold, the opposite one for its inverse.
        mapOf(MultiColumnPinchDirection.ENLARGE_ITEMS to -1, MultiColumnPinchDirection.MORE_COLUMNS to 1).forEach { (direction, spread) ->
            val spreading = ColumnPinchStepper(start = 4, max = 8, direction = direction)
            assertTrue("$direction", spreading.onScale(t))
            assertEquals("$direction, spreading", 4 + spread, spreading.value)
            val pinching = ColumnPinchStepper(start = 4, max = 8, direction = direction)
            assertTrue("$direction", pinching.onScale(1f / t))
            assertEquals("$direction, pinching", 4 - spread, pinching.value)
        }
    }

    @Test
    fun withMoreColumnsSpreadingTakesStepsUpAndPinchingStepsDown() {
        val stepper = moreColumns(start = 4, max = 8)
        assertTrue(stepper.onScale(t))
        assertEquals(5, stepper.value)
        assertTrue(stepper.onScale(t))
        assertEquals(6, stepper.value)
        assertTrue(stepper.onScale(1f / t))
        assertTrue(stepper.onScale(1f / t))
        assertTrue(stepper.onScale(1f / t))
        assertEquals(3, stepper.value)
        assertTrue(stepper.changed)
        // A large factor takes several steps at once, the same threshold each.
        assertTrue(stepper.onScale(t * t * t * 1.01f))
        assertEquals(6, stepper.value)
        assertTrue(stepper.onScale(1f / (t * t * 1.05f)))
        assertEquals(4, stepper.value)
        // Back at the start: nothing to store.
        assertFalse(stepper.changed)
    }

    @Test
    fun withMoreColumnsTheThresholdIsTheSame() {
        val stepper = moreColumns(start = 3, max = 6)
        // Spreading by less than the threshold, in several moves, keeps the count; crossing it takes one step up.
        assertFalse(stepper.onScale(1.1f))
        assertFalse(stepper.onScale(1.1f))
        assertEquals(3, stepper.value)
        assertTrue(stepper.onScale(1.1f))
        assertEquals(4, stepper.value)
        // The scale counts from that step: pinching back to where the last step was taken is not yet a step down.
        assertFalse(stepper.onScale(0.85f))
        assertEquals(4, stepper.value)
        assertTrue(stepper.onScale(0.85f))
        assertEquals(3, stepper.value)
    }

    @Test
    fun withMoreColumnsTheBlockedDirectionDoesNotBuildUpAtTheBounds() {
        val stepper = moreColumns(start = 2, max = 3)
        // Up to the limit by spreading, then no further however far the fingers spread.
        assertTrue(stepper.onScale(t))
        assertEquals(3, stepper.value)
        repeat(5) { assertFalse(stepper.onScale(t)) }
        assertEquals(3, stepper.value)
        // Turning back takes a step after one threshold, the overshoot is not undone first.
        assertTrue(stepper.onScale(1f / t))
        assertEquals(2, stepper.value)
        // Down to 1 at most by pinching, the same at the lower bound.
        assertTrue(stepper.onScale(1f / t))
        assertEquals(1, stepper.value)
        repeat(5) { assertFalse(stepper.onScale(1f / (t * t))) }
        assertEquals(1, stepper.value)
        assertTrue(stepper.onScale(t))
        assertEquals(2, stepper.value)
    }

    @Test
    fun withMoreColumnsASingleChoiceNeverChangesAndInvalidFactorsAreIgnored() {
        val single = moreColumns(start = 1, max = 1)
        assertFalse(single.onScale(t * t))
        assertFalse(single.onScale(1f / (t * t)))
        assertEquals(1, single.value)
        assertFalse(single.changed)
        // A stored 6 shows as 4 on this display: the gesture starts from 4, spreading further is no change.
        val tightened = moreColumns(start = 6, max = 4)
        assertEquals(4, tightened.value)
        assertFalse(tightened.onScale(t))
        assertFalse(tightened.changed)
        assertTrue(tightened.onScale(1f / t))
        assertEquals(3, tightened.value)
        val stepper = moreColumns(start = 2, max = 5)
        listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY).forEach { assertFalse(stepper.onScale(it)) }
        assertEquals(2, stepper.value)
        assertFalse(stepper.onScale(1.12f))
        assertTrue(stepper.onScale(1.12f))
        assertEquals(3, stepper.value)
    }

    @Test
    fun theThresholdMustBeAboveOne() {
        assertThrows(IllegalArgumentException::class.java) { ColumnPinchStepper(start = 1, max = 2, threshold = 1f) }
    }

}
