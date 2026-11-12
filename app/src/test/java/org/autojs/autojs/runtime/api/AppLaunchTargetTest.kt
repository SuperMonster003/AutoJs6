package org.autojs.autojs.runtime.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The package `app.launchApp` starts among apps sharing a label (feedback-680 P16.6, Q102).
 * zh-CN: app.launchApp 在同名应用中启动的包 (feedback-680 P16.6, Q102).
 */
class AppLaunchTargetTest {

    private fun pick(candidates: List<String>, withEntry: Set<String>, asked: MutableList<String> = mutableListOf()) =
        AppLaunchTarget.pick(candidates.asSequence()) { asked += it; it in withEntry }

    @Test
    fun prefersTheAppWithALauncherEntry() {
        // MIUI: "Settings" is both com.xiaomi.misettings (no launcher entry, listed first) and com.android.settings.
        // zh-CN: MIUI 上 "Settings" 同时是 com.xiaomi.misettings (无启动入口, 排在前) 与 com.android.settings.
        val asked = mutableListOf<String>()
        assertEquals("com.android.settings", pick(listOf("com.xiaomi.misettings", "com.android.settings"), setOf("com.android.settings"), asked))
        assertEquals(listOf("com.xiaomi.misettings", "com.android.settings"), asked)
    }

    @Test
    fun keepsTheFirstMatchWhenItHasAnEntry() {
        val asked = mutableListOf<String>()
        assertEquals("a.first", pick(listOf("a.first", "b.second"), setOf("a.first", "b.second"), asked))
        assertEquals("the packages after the first one with an entry are not looked at", listOf("a.first"), asked)
    }

    @Test
    fun keepsTheFirstMatchWhenNoneHasAnEntry() {
        assertEquals("a.first", pick(listOf("a.first", "b.second", "c.third"), emptySet()))
    }

    @Test
    fun aSingleMatchIsChosenWithOrWithoutAnEntry() {
        assertEquals("only.one", pick(listOf("only.one"), setOf("only.one")))
        assertEquals("only.one", pick(listOf("only.one"), emptySet()))
    }

    @Test
    fun noMatchIsNull() {
        val asked = mutableListOf<String>()
        assertNull(pick(emptyList(), emptySet(), asked))
        assertEquals(emptyList<String>(), asked)
    }

}
