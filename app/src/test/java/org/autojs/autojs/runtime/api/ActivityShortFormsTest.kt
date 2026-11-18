package org.autojs.autojs.runtime.api

import org.autojs.autojs.inrt.LogActivity
import org.autojs.autojs.inrt.SettingsActivity
import org.autojs.autojs.runtime.api.AppUtils.Companion.ActivityShortForm
import org.autojs.autojs.runtime.api.ActivityShortForms.Lookup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * The packaged application's table of activity short forms (docs/inrt-slim/ROADMAP.md D6, P1.2); the host table is
 * checked by `HostActivityShortFormsTest` in the app flavor tests.
 * zh-CN: 打包应用的页面简称表 (docs/inrt-slim/ROADMAP.md D6, P1.2); 宿主表由 app 风味测试中的 `HostActivityShortFormsTest` 检查.
 */
class ActivityShortFormsTest {

    @Test
    fun packagedAppOpensItsOwnSettingsAndLogPages() {
        listOf(ActivityShortForm.SETTINGS, ActivityShortForm.PREFERENCES, ActivityShortForm.PREF).forEach {
            assertSame(it.name, SettingsActivity::class.java, ActivityShortForms.PACKAGED_APP.targetOf(it))
        }
        listOf(ActivityShortForm.CONSOLE, ActivityShortForm.LOG).forEach {
            assertSame(it.name, LogActivity::class.java, ActivityShortForms.PACKAGED_APP.targetOf(it))
        }
    }

    @Test
    fun packagedAppHasNoHostPages() {
        val hostOnly = listOf(
            ActivityShortForm.HOMEPAGE, ActivityShortForm.HOME,
            ActivityShortForm.DOCUMENTATION, ActivityShortForm.DOCS, ActivityShortForm.DOC,
            ActivityShortForm.ABOUT, ActivityShortForm.BUILD,
        )
        hostOnly.forEach { assertNull(it.name, ActivityShortForms.PACKAGED_APP.targetOf(it)) }
        assertEquals(ActivityShortForm.entries.size, hostOnly.size + 5)
    }

    @Test
    fun namesIgnoreCaseAndUnknownNamesStayUnknown() {
        assertSame(ActivityShortForm.SETTINGS, ActivityShortForms.forName("Settings"))
        assertSame(ActivityShortForm.LOG, ActivityShortForms.forName("LOG"))
        assertNull(ActivityShortForms.forName("inspect_layout_bounds"))
        assertNull(ActivityShortForms.forName(""))
    }

    @Test
    fun lookupWithoutRegistrationIsThePackagedTable() {
        // JVM tests run no Application, so nothing is registered (the app flavor registers in App.onCreate).
        // zh-CN: JVM 测试不运行 Application, 因此没有注册 (app 风味在 App.onCreate 中注册).
        assertEquals(Lookup.Page(SettingsActivity::class.java), ActivityShortForms.lookup("pref"))
        assertEquals(Lookup.Page(LogActivity::class.java), ActivityShortForms.lookup("console"))
        assertEquals(Lookup.Unavailable(ActivityShortForm.HOME), ActivityShortForms.lookup("home"))
        assertEquals(Lookup.Unavailable(ActivityShortForm.BUILD), ActivityShortForms.lookup("build"))
        assertEquals(Lookup.Unknown, ActivityShortForms.lookup("nothing"))
    }

}
