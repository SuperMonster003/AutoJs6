package org.autojs.autojs.core.plugin.center

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.autojs.autojs.ui.edit.EditActivity
import org.autojs.autojs.ui.edit.EditorView
import org.autojs.autojs.ui.log.LogActivity
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Disabled items of toolbar overflow menus look disabled (plugin-center Q107): `AppTheme.PopupOverlay` gives the light
 * theme a text color with a disabled state (38 %), the dark theme keeps the AppCompat one. Pages whose toolbar uses
 * another popup theme (the main page, the editor) are opened for screenshots only.
 *
 * `-e p17Shots <suffix>` saves `p17-menu-<page>-<suffix>.png` in the external files directory of the host
 * (`plugin-center-p17/`).
 */
@SdkSuppress(minSdkVersion = 29)
class PopupOverlayDisabledItemsDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val shots = InstrumentationRegistry.getArguments().getString("p17Shots")

    @After
    fun closeHostPages() {
        instrumentation.runOnMainSync {
            Stage.values().flatMap { ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(it) }.forEach { it.finish() }
        }
        instrumentation.waitForIdleSync()
        SystemClock.sleep(300)
    }

    /** The instruction page without code blocks: "Copy code" is disabled and greyed, the other two are not. */
    @Test
    fun theInstructionPageGreysCopyCode() {
        val page = start(
            Intent(context, PluginInstructionActivity::class.java)
                .putExtra("extra_package_name", context.packageName)
                .putExtra("extra_title", "Q107")
                .putExtra("extra_instruction_hard_coded", "# Q107\n\nA page without code blocks.\n"),
        )
        val since = SystemClock.uptimeMillis()
        // awaitMain runs the condition on the main thread already. zh-CN: awaitMain 已在主线程上执行条件.
        val toolbar = page.findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        runCatching { awaitMain("content loaded", 30_000) { toolbar.menu.findItem(R.id.action_copy_content)?.isEnabled == true } }
            .onFailure { throw AssertionError("content loaded: ${menuStates(page)}", it) }
        android.util.Log.i("P17", "instruction content loaded after ${SystemClock.uptimeMillis() - since} ms")
        val colors = openMenu(page, "instruction")
        val content = colors.getValue(context.getString(R.string.text_copy_content))
        val code = colors.getValue(context.getString(R.string.text_copy_code))
        assertEquals(0xFF, Color.alpha(content))
        assertEquals(Color.rgb(Color.red(content), Color.green(content), Color.blue(content)), Color.rgb(Color.red(code), Color.green(code), Color.blue(code)))
        if (!ViewUtils.isNightModeYes(page)) {
            // 38 % of the enabled color. zh-CN: 可用颜色的 38 %.
            assertEquals(0x61, Color.alpha(code))
        } else {
            assertTrue("dark: ${Integer.toHexString(code)}", Color.alpha(code) < 0xFF)
        }
    }

    /** Plugin Center: "Update all" is disabled while nothing can be updated, and then greyed. */
    @Test
    fun pluginCenterGreysUpdateAllWhenDisabled() {
        val page = start(Intent(context, PluginCenterActivity::class.java))
        SystemClock.sleep(1500)
        val colors = openMenu(page, "plugin-center")
        val enabled = menuItemEnabled(page, R.id.action_update_all)
        val updateAll = colors.entries.firstOrNull { it.key.startsWith(context.getString(R.string.text_plugin_update_all_with_count, 0).substringBefore('(').trim()) }
        assertNotNull("Update all in the menu: ${colors.keys}", updateAll)
        if (enabled == false) assertTrue(Integer.toHexString(updateAll!!.value), Color.alpha(updateAll.value) < 0xFF)
        else assertEquals(0xFF, Color.alpha(updateAll!!.value))
    }

    /** The log page: every item enabled, at full color. */
    @Test
    fun logPageMenu() {
        val page = start(Intent(context, LogActivity::class.java))
        val colors = openMenu(page, "log")
        assertTrue(colors.isNotEmpty())
        colors.values.forEach { assertEquals(0xFF, Color.alpha(it)) }
    }

    /**
     * The main page has no overflow menu (log and search are always shown as icons), so nothing there is affected.
     * openOptionsMenu would fall back to an empty panel of the platform window, so it is not called.
     */
    @Test
    fun mainPageHasNoOverflowMenu() {
        val page = start(Intent(context, MainActivity::class.java))
        SystemClock.sleep(1500)
        var overflow = true
        instrumentation.runOnMainSync { overflow = hasOverflowButton(page.findViewById(R.id.toolbar)) }
        assertTrue("no overflow button on the main page", !overflow)
        shot("menu-main")
    }

    private fun hasOverflowButton(view: View): Boolean = when {
        view.javaClass.simpleName.contains("OverflowMenuButton") && view.isShown -> true
        view is ViewGroup -> (0 until view.childCount).any { hasOverflowButton(view.getChildAt(it)) }
        else -> false
    }

    /** The editor (popup theme EditorPopupMenuTheme): screenshot only. */
    @Test
    fun editorMenu() {
        val file = File(context.cacheDir, "q107-menu.js").apply { writeText("console.log('Q107');\n") }
        try {
            val page = start(
                Intent(context, EditActivity::class.java)
                    .putExtra(EditorView.EXTRA_PATH, file.canonicalPath)
                    .putExtra(EditorView.EXTRA_NAME, file.nameWithoutExtension),
            )
            SystemClock.sleep(2000)
            openMenu(page, "editor")
        } finally {
            file.delete()
        }
    }

    private fun start(intent: Intent): Activity =
        instrumentation.startActivitySync(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)).also { instrumentation.waitForIdleSync() }

    private fun menuStates(page: Activity): String {
        var states = ""
        instrumentation.runOnMainSync {
            val toolbar = page.findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
            val menu = toolbar?.menu
            states = "toolbar=${toolbar != null} items=" + (0 until (menu?.size() ?: 0)).joinToString { i -> menu!!.getItem(i).let { "${it.title}:${it.isEnabled}" } }
        }
        return states
    }

    private fun menuItemEnabled(page: Activity, id: Int): Boolean? {
        var enabled: Boolean? = null
        instrumentation.runOnMainSync {
            val toolbar = page.findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
            enabled = toolbar?.menu?.findItem(id)?.isEnabled
        }
        return enabled
    }

    /** Opens the overflow menu, takes the screenshot and returns the text color of each title in it. */
    private fun openMenu(page: Activity, name: String): Map<String, Int> {
        val before = mutableSetOf<View>()
        instrumentation.runOnMainSync { before += android.view.inspector.WindowInspector.getGlobalWindowViews() }
        instrumentation.runOnMainSync { page.openOptionsMenu() }
        var popup: View? = null
        awaitMain("$name menu open") {
            popup = android.view.inspector.WindowInspector.getGlobalWindowViews().lastOrNull { it !in before && it.isShown && it.width > 0 }
            popup != null
        }
        SystemClock.sleep(600)
        val colors = linkedMapOf<String, Int>()
        instrumentation.runOnMainSync {
            val texts = mutableListOf<TextView>()
            collect(popup!!, texts)
            texts.forEach { colors[it.text.toString()] = it.currentTextColor }
        }
        shot("menu-$name")
        // Back closes the popup (closeOptionsMenu crashes on a page whose menu is not the options panel).
        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        instrumentation.waitForIdleSync()
        return colors
    }

    private fun collect(view: View, into: MutableList<TextView>) {
        if (view is TextView && view.isShown && view.text.isNotEmpty()) into += view
        if (view is ViewGroup) for (i in 0 until view.childCount) collect(view.getChildAt(i), into)
    }

    private fun awaitMain(label: String, timeout: Long = 15_000, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeout
        var ready = false
        while (!ready && SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync { ready = runCatching(condition).getOrDefault(false) }
            if (!ready) SystemClock.sleep(100)
        }
        assertTrue(label, ready)
    }

    private fun shot(name: String) {
        val suffix = shots ?: return
        instrumentation.waitForIdleSync()
        SystemClock.sleep(500)
        // What the screen shows, popups and their shadows included. zh-CN: 屏幕上实际显示的内容, 含弹出菜单与阴影.
        val bitmap: Bitmap? = instrumentation.uiAutomation.takeScreenshot()
        val image = bitmap ?: return
        try {
            val dir = File(context.getExternalFilesDir(null), "plugin-center-p17").apply { mkdirs() }
            File(dir, "p17-$name-$suffix.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            image.recycle()
        }
    }
}
