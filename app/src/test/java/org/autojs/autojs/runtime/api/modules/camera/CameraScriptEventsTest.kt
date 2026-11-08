package org.autojs.autojs.runtime.api.modules.camera

import org.autojs.autojs.runtime.api.modules.ScriptAsyncDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The end of a camera session on the script thread (3-Prism Camera roadmap appendix A.4, appendix D Q62 (a)): while the
 * thread is blocked (`camera.open()` and then `sleep()`), the plugin reports `CAMERA_DISABLED` and closes the session;
 * once the thread runs again it sees `error` before `close`, and the `dropped` events queued meanwhile are gone. An error
 * delivered before the end is not repeated, errors keep their order, a throwing listener loses neither the later events
 * nor its failure, nothing runs after the end, and the end of the script drops the backlog.
 *
 * zh-CN: 相机会话在脚本线程上的结束 (3-Prism Camera 路线图附录 A.4, 附录 D Q62 (a)): 线程阻塞期间 (`camera.open()` 之后 `sleep()`), 插件报告
 * `CAMERA_DISABLED` 并关闭会话; 线程恢复运行后先看到 `error` 再看到 `close`, 期间排队的 `dropped` 事件被丢弃. 结束之前已派发的 error 不重复, 多个 error
 * 保持顺序, 抛出的监听器既不丢失后续事件也不丢失其失败, 结束之后不再运行任何事件, 脚本结束时丢弃积压的 error.
 */
class CameraScriptEventsTest {

    /** The drains posted to the script thread; they run only when the test lets the thread run. zh-CN: 投递到脚本线程的排空; 只在测试让线程运行时才执行. */
    private val scriptThread = ArrayDeque<() -> Unit>()

    private val seen = ArrayList<String>()

    private val events = CameraScriptEvents(
        ScriptAsyncDispatcher(
            valueMapper = { it },
            scheduler = { drain -> scriptThread.addLast(drain) },
            releaseWait = {},
        ),
    )

    /** The script thread returns to its looper (for instance `sleep()` ends). zh-CN: 脚本线程回到 Looper (例如 `sleep()` 结束). */
    private fun runScriptThread() {
        var failure: Throwable? = null
        while (scriptThread.isNotEmpty()) {
            try {
                scriptThread.removeFirst().invoke()
            } catch (t: Throwable) {
                if (failure == null) failure = t
            }
        }
        failure?.let { throw it }
    }

    @Test
    fun aBlockedScriptThreadSeesTheErrorBeforeTheClose() {
        // The script thread sleeps after camera.open(); the plugin reports, then closes 15 - 50 ms later.
        // zh-CN: camera.open() 之后脚本线程在休眠; 插件先报告, 15 - 50 ms 后关闭.
        events.post { seen += "dropped" }
        events.postError { seen += "error:CAMERA_DISABLED" }
        assertTrue(events.end { seen += "close:policy" })
        assertTrue("nothing runs while the thread sleeps", seen.isEmpty())
        runScriptThread()
        assertEquals(listOf("error:CAMERA_DISABLED", "close:policy"), seen)
    }

    @Test
    fun aFreeScriptThreadSeesTheSameOrderOnce() {
        events.postError { seen += "error" }
        runScriptThread()
        assertTrue(events.end { seen += "close" })
        runScriptThread()
        assertEquals(listOf("error", "close"), seen)
    }

    @Test
    fun errorsKeepTheirOrderAcrossTheEnd() {
        events.postError { seen += "error 1" }
        events.post { seen += "dropped" }
        events.postError { seen += "error 2" }
        events.end { seen += "close" }
        events.postError { seen += "error after the close" }
        runScriptThread()
        assertEquals(listOf("error 1", "error 2", "close"), seen)
    }

    @Test
    fun aThrowingListenerLosesNeitherTheCloseNorItsFailure() {
        val failure = IllegalStateException("listener")
        events.postError { seen += "error 1"; throw failure }
        events.postError { seen += "error 2" }
        events.end { seen += "close" }
        try {
            runScriptThread()
            fail("expected the listener failure")
        } catch (t: Throwable) {
            assertSame(failure, t)
        }
        assertEquals(listOf("error 1", "error 2", "close"), seen)
    }

    @Test
    fun theSessionEndsOnce() {
        assertTrue(events.end { seen += "close" })
        assertFalse(events.end { seen += "second close" })
        events.post { seen += "dropped after the close" }
        runScriptThread()
        assertEquals(listOf("close"), seen)
    }

    @Test
    fun theEndOfTheScriptDropsTheBacklog() {
        events.postError { seen += "error" }
        events.cancelSilently()
        assertFalse(events.end { seen += "close" })
        runScriptThread()
        assertTrue(seen.isEmpty())
    }
}
