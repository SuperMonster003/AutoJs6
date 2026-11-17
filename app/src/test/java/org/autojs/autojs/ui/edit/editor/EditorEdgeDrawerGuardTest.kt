package org.autojs.autojs.ui.edit.editor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 3-Probe Debugger P8.6, Q198 A: a finger resting at the left edge of the code stays with the editor; a move to the right
 * gives it back to the drawer once.
 * zh-CN: 3-Probe Debugger P8.6, Q198 A: 停在代码左缘的手指留给编辑器; 向右移动时交还给抽屉 (仅一次).
 */
class EditorEdgeDrawerGuardTest {

    private val guard = EditorEdgeDrawerGuard(touchSlop = 24f)

    @Test
    fun aTouchAwayFromTheEdgeIsNotGuarded() {
        assertFalse(guard.onDown(300f, 500f, nearEditorEdge = false))
        assertFalse(guard.onMove(400f, 500f))
        assertFalse(guard.isGuarding)
    }

    @Test
    fun aRestingFingerStaysGuarded() {
        assertTrue(guard.onDown(20f, 500f, nearEditorEdge = true))
        assertFalse(guard.onMove(22f, 503f))
        assertFalse(guard.onMove(18f, 497f))
        assertTrue(guard.isGuarding)
        guard.onEnd()
        assertFalse(guard.isGuarding)
    }

    @Test
    fun aMoveToTheRightGivesTheGestureBackOnce() {
        guard.onDown(20f, 500f, nearEditorEdge = true)
        assertFalse(guard.onMove(31f, 500f))
        assertTrue(guard.onMove(33f, 502f))
        assertFalse(guard.isGuarding)
        assertFalse(guard.onMove(80f, 502f))
    }

    @Test
    fun verticalAndLeftwardMovesKeepTheGuard() {
        guard.onDown(20f, 500f, nearEditorEdge = true)
        assertFalse(guard.onMove(34f, 540f))
        assertFalse(guard.onMove(2f, 500f))
        assertTrue(guard.isGuarding)
    }

    @Test
    fun aNewTouchStartsAgain() {
        guard.onDown(20f, 500f, nearEditorEdge = true)
        guard.onMove(60f, 500f)
        assertTrue(guard.onDown(25f, 300f, nearEditorEdge = true))
        assertTrue(guard.isGuarding)
    }
}
