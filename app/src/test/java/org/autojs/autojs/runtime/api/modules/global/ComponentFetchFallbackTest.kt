package org.autojs.autojs.runtime.api.modules.global

import android.os.DeadObjectException
import org.autojs.autojs.runtime.api.modules.global.ComponentFetchFallback.LogThrottle
import org.autojs.autojs.runtime.api.modules.global.ComponentFetchFallback.Source
import org.autojs.autojs.runtime.api.modules.global.GlobalValues.ComponentFetchMode
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * feedback-680 P28.1 (F46, T9): the automatic mode of currentPackage / currentActivity / currentComponent falls through a
 * source that throws, returns "" when every source fails, and the explicit modes keep the exception of their source.
 * zh-CN: feedback-680 P28.1 (F46, T9): currentPackage / currentActivity / currentComponent 的自动模式越过抛异常的来源, 全部失败时返回 "",
 * 显式模式保留其来源的异常.
 */
class ComponentFetchFallbackTest {

    private class Recorder : ComponentFetchFallback.DebugSink {
        val entries = mutableListOf<Triple<Source, Exception, Int>>()
        override fun log(function: String, source: Source, e: Exception, unlogged: Int) {
            assertEquals("currentPackage", function)
            entries += Triple(source, e, unlogged)
        }
    }

    private val calls = mutableListOf<Source>()

    private fun source(source: Source, read: () -> String): () -> String = { calls += source; read() }

    private fun fetch(
        mode: ComponentFetchMode,
        shizuku: () -> String,
        root: () -> String,
        accessibility: () -> String,
        sink: Recorder = Recorder(),
        throttle: LogThrottle = LogThrottle(Long.MAX_VALUE),
    ) = ComponentFetchFallback.fetch(
        "currentPackage",
        mode,
        source(Source.SHIZUKU, shizuku),
        source(Source.ROOT, root),
        source(Source.ACCESSIBILITY, accessibility),
        sink,
        throttle,
    )

    @Test
    fun deadShizukuFallsThroughToTheNextSourceWithValue() {
        val dead = DeadObjectException()
        val sink = Recorder()
        val value = fetch(ComponentFetchMode.AUTOMATISM, { throw dead }, { "" }, { "org.example.app" }, sink)
        assertEquals("org.example.app", value)
        assertEquals(listOf(Source.SHIZUKU, Source.ROOT, Source.ACCESSIBILITY), calls)
        assertEquals(1, sink.entries.size)
        assertEquals(Source.SHIZUKU, sink.entries[0].first)
        assertSame(dead, sink.entries[0].second)
        assertEquals(0, sink.entries[0].third)
    }

    @Test
    fun deadShizukuUsesTheRootValueWhenItHasOne() {
        val value = fetch(ComponentFetchMode.AUTOMATISM, { throw DeadObjectException() }, { "com.android.settings" }, { "org.example.app" })
        assertEquals("com.android.settings", value)
        assertEquals(listOf(Source.SHIZUKU, Source.ROOT), calls)
    }

    @Test
    fun everySourceFailingGivesTheEmptyStringWithoutThrowing() {
        val sink = Recorder()
        val value = fetch(
            ComponentFetchMode.AUTOMATISM,
            { throw DeadObjectException() },
            { throw IllegalStateException("su exited") },
            { throw IllegalStateException("no accessibility") },
            sink,
        )
        assertEquals("", value)
        assertEquals(listOf(Source.SHIZUKU, Source.ROOT, Source.ACCESSIBILITY), sink.entries.map { it.first })
    }

    @Test
    fun emptySourcesGiveTheEmptyStringAsBefore() {
        val sink = Recorder()
        assertEquals("", fetch(ComponentFetchMode.AUTOMATISM, { "" }, { "" }, { "" }, sink))
        assertTrue(sink.entries.isEmpty())
    }

    @Test
    fun firstValueStopsTheAutomaticMode() {
        assertEquals("org.example.app", fetch(ComponentFetchMode.AUTOMATISM, { "org.example.app" }, { error("not read") }, { error("not read") }))
        assertEquals(listOf(Source.SHIZUKU), calls)
    }

    @Test
    fun explicitModesKeepTheExceptionOfTheirSource() {
        val cases = listOf(
            ComponentFetchMode.SHIZUKU to Source.SHIZUKU,
            ComponentFetchMode.ROOT to Source.ROOT,
            ComponentFetchMode.ACCESSIBILITY to Source.ACCESSIBILITY,
        )
        for ((mode, failing) in cases) {
            calls.clear()
            val sink = Recorder()
            val read = { s: Source -> { if (s == failing) throw DeadObjectException() else "org.example.app" } }
            assertThrows(DeadObjectException::class.java) {
                fetch(mode, read(Source.SHIZUKU), read(Source.ROOT), read(Source.ACCESSIBILITY), sink)
            }
            assertEquals(mode.name, listOf(failing), calls)
            assertTrue(mode.name, sink.entries.isEmpty())
        }
    }

    @Test
    fun interruptingTheScriptIsNotSwallowed() {
        assertThrows(ScriptInterruptedException::class.java) {
            fetch(ComponentFetchMode.AUTOMATISM, { throw ScriptInterruptedException() }, { "com.android.settings" }, { "org.example.app" })
        }
        assertThrows(RuntimeException::class.java) {
            fetch(ComponentFetchMode.AUTOMATISM, { throw RuntimeException(InterruptedException()) }, { "" }, { "" })
        }
        assertEquals(listOf(Source.SHIZUKU, Source.SHIZUKU), calls)
    }

    @Test
    fun repeatedFailuresAreLoggedOncePerIntervalWithTheHeldBackCount() {
        var now = 0L
        val throttle = LogThrottle(1_000L) { now }
        val sink = Recorder()
        repeat(5) {
            assertEquals("org.example.app", fetch(ComponentFetchMode.AUTOMATISM, { throw DeadObjectException() }, { "" }, { "org.example.app" }, sink, throttle))
            now += 100L
        }
        assertEquals(listOf(0), sink.entries.map { it.third })
        now = 1_000L
        fetch(ComponentFetchMode.AUTOMATISM, { throw DeadObjectException() }, { throw IllegalStateException() }, { "org.example.app" }, sink, throttle)
        assertEquals(listOf(Source.SHIZUKU to 0, Source.SHIZUKU to 4, Source.ROOT to 0), sink.entries.map { it.first to it.third })
    }

}
