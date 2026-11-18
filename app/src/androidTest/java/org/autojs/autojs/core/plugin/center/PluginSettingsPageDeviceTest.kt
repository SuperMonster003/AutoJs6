package org.autojs.autojs.core.plugin.center

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.edit
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceGroupAdapter
import androidx.preference.TwoStatePreference
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.accessibility.AdvancedProtectionNotice
import org.autojs.autojs.core.pref.keys.DialogStateKeys
import org.autojs.autojs6.R
import org.autojs.plugin.bun.runtime.api.BunRuntimeContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * The plugin settings page (plugin-center P15): the order of its sections (T50), the launcher icon row (T51), the
 * "Show plugin" switch (T52) and the "Security" section of 3-Adapt A11y (T53).
 *
 * Run with `-e p15Shots <suffix>` to save screenshots of each case as `p15-<case>-<suffix>.png` in the external files
 * directory of the host (`plugin-center-p15/`).
 */
@SdkSuppress(minSdkVersion = 29)
class PluginSettingsPageDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val fixture = instrumentation.context.packageName
    private val arguments = InstrumentationRegistry.getArguments()
    private val shots = arguments.getString("p15Shots")

    /** The label of an installed package, as Plugin Center shows it in the title of the page. */
    private fun label(packageName: String): String = runCatching {
        context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(packageName, 0)).toString()
    }.getOrDefault(packageName)

    private fun intent(packageName: String, source: PluginIndexSource, engine: String? = null, engineCount: Int = 0) =
        Intent(context, PluginSettingsActivity::class.java)
            .putExtra(PluginSettingsActivity.EXTRA_PACKAGE_NAME, packageName)
            .putExtra(PluginSettingsActivity.EXTRA_TITLE, label(packageName))
            .putExtra(PluginSettingsActivity.EXTRA_SOURCE, source.name)
            .putExtra(PluginSettingsActivity.EXTRA_ENGINE, engine)
            .putExtra(PluginSettingsActivity.EXTRA_ENGINE_INSTALLED_COUNT, engineCount)
            .putExtra(PluginSettingsActivity.EXTRA_IS_INSTALLED, true)

    private fun <T> onPage(intent: Intent, block: (ActivityScenario<PluginSettingsActivity>) -> T): T =
        ActivityScenario.launch<PluginSettingsActivity>(intent).use { scenario ->
            awaitMain("settings page") { fragment(scenario) { it.listView?.adapter != null } }
            block(scenario)
        }

    private fun <R> fragment(scenario: ActivityScenario<PluginSettingsActivity>, read: (PluginSettingsFragment) -> R): R {
        var result: Result<R>? = null
        scenario.onActivity { activity ->
            val fragment = activity.supportFragmentManager.findFragmentById(R.id.fragment_plugin_settings) as PluginSettingsFragment
            result = runCatching { read(fragment) }
        }
        return checkNotNull(result).getOrThrow()
    }

    private fun sections(scenario: ActivityScenario<PluginSettingsActivity>): List<String> = fragment(scenario) { f ->
        val screen = f.preferenceScreen
        (0 until screen.preferenceCount).map(screen::getPreference)
            .filter { it is PreferenceCategory && it.isVisible }.map { it.key }
    }

    private fun <P : Preference> preference(scenario: ActivityScenario<PluginSettingsActivity>, key: String): P =
        fragment(scenario) { f -> requireNotNull(f.findPreference<P>(key)) { key } }

    /** Clicks the row of [key] as a person would: the item view of the list, scrolled into view first. */
    private fun clickRow(scenario: ActivityScenario<PluginSettingsActivity>, key: String) {
        val position = fragment(scenario) { f ->
            val position = (f.listView.adapter as PreferenceGroupAdapter).getPreferenceAdapterPosition(key)
            f.listView.scrollToPosition(position)
            position
        }
        awaitMain("row $key on screen") { fragment(scenario) { it.listView.findViewHolderForAdapterPosition(position) != null } }
        fragment(scenario) { it.listView.findViewHolderForAdapterPosition(position)!!.itemView.performClick() }
    }

    private val official = listOf(PluginSettingsFragment.KEY_CATEGORY_LAUNCH, PluginSettingsFragment.KEY_CATEGORY_SHOW)
    private val last = listOf(PluginSettingsFragment.KEY_CATEGORY_UPDATES, PluginSettingsFragment.KEY_CATEGORY_ABOUT)

    @Test
    fun anOrdinaryOfficialPluginHasUpdatesAndAboutLast() = onPage(intent(fixture, PluginIndexSource.OFFICIAL)) { scenario ->
        assertEquals(official + last, sections(scenario))
        shot("official")
    }

    @Test
    fun variantPriorityComesBeforeUpdates() = onPage(intent(fixture, PluginIndexSource.OFFICIAL, "p15-engine", 2)) { scenario ->
        assertEquals(official + "category_variant_priority" + last, sections(scenario))
        shot("variant-priority")
    }

    @Test
    fun bunHostCapabilitiesComeBeforeUpdates() {
        @Suppress("DEPRECATION")
        val bun = context.packageManager.queryIntentServices(Intent(BunRuntimeContract.SERVICE_ACTION), PackageManager.MATCH_DISABLED_COMPONENTS)
            .firstNotNullOfOrNull { it.serviceInfo?.packageName }
        assumeTrue("Bun Runtime is not installed", bun != null)
        onPage(intent(bun!!, PluginIndexSource.OFFICIAL)) { scenario ->
            assertEquals(official + "category_bun_host_capabilities" + last, sections(scenario))
            fragment(scenario) { it.scrollToPreference(PluginSettingsFragment.KEY_CATEGORY_UPDATES) }
            SystemClock.sleep(500)
            shot("bun-runtime")
        }
    }

    @Test
    fun aThirdPartyPluginHasMountBeforeUpdates() = onPage(intent(fixture, PluginIndexSource.THIRD_PARTY)) { scenario ->
        assertEquals(official + "category_auto_mount" + last, sections(scenario))
        shot("third-party")
    }

    /** API 37 and later: "Security" with one row whose summary is the current status, the dialog has the status and the explanation; before: none. */
    @Test
    fun securityAppearsFor3AdaptA11yFromAndroid17Only() = onPage(intent(AdvancedProtectionNotice.PACKAGE_NAME, PluginIndexSource.OFFICIAL)) { scenario ->
        if (Build.VERSION.SDK_INT < 37) {
            assertEquals(official + last, sections(scenario))
            shot("a11y-no-security")
            return@onPage
        }
        assertEquals(official + PluginSettingsFragment.KEY_CATEGORY_SECURITY + last, sections(scenario))
        val row = preference<Preference>(scenario, PluginSettingsFragment.KEY_ADVANCED_PROTECTION)
        assertEquals(context.getString(R.string.a11y_advanced_protection_title_android_17), row.title.toString())
        // The summary is the status itself ("On", "Off" or "Unavailable"), read again on every refresh (maintainer 2026-11-18).
        assertEquals(AdvancedProtectionNotice.statusText(context), row.summary.toString())
        shot("a11y-security")
        clickRow(scenario, PluginSettingsFragment.KEY_ADVANCED_PROTECTION)
        val explanation = context.getString(R.string.a11y_advanced_protection_explanation)
        val content = awaitText { it.contains(explanation) }
        val status = AdvancedProtectionNotice.details(context).substringBefore("\n")
        assertTrue(content.startsWith(status))
        shot("a11y-security-dialog")
        clickText(context.getString(R.string.dialog_button_dismiss))
    }

    @Test
    fun aPluginWithoutLauncherEntryHasAnUnavailableSwitch() {
        // The shell package declares no launcher activity: as a plugin without an icon.
        val noEntry = arguments.getString("p15NoEntry") ?: "com.android.shell"
        assertFalse(PluginLauncherIconController.hasLauncherEntry(context, noEntry))
        onPage(intent(noEntry, PluginIndexSource.OFFICIAL)) { scenario ->
            val row = preference<TwoStatePreference>(scenario, "plugin_launcher_icon")
            // T68 (Q120): colored as unavailable like "Jump to launch page" rather than disabled; a change is refused.
            var refused = false
            scenario.onActivity { refused = !row.callChangeListener(true) }
            assertTrue(refused)
            assertFalse(row.isChecked)
            assertEquals(context.getString(R.string.summary_plugin_launcher_icon_unavailable), row.summary.toString())
            shot("launcher-no-entry")
        }
    }

    @Test
    fun aPluginWithAShownLauncherEntryKeepsItsSwitch() = withLauncherState(show = true) {
        // An installed plugin with a shown icon may be named for the screenshot; the fixture otherwise.
        val withEntry = arguments.getString("p15WithEntry")?.takeIf {
            PluginLauncherIconController.hasLauncherEntry(context, it) && PluginLauncherIconController.isShown(context, it)
        } ?: fixture
        onPage(intent(withEntry, PluginIndexSource.OFFICIAL)) { scenario ->
            val row = preference<TwoStatePreference>(scenario, "plugin_launcher_icon")
            assertTrue(row.isEnabled)
            assertTrue(row.isChecked)
            assertEquals(context.getString(R.string.summary_plugin_launcher_icon_shown), row.summary.toString())
            shot("launcher-shown")
        }
    }

    @Test
    fun aPluginWithAHiddenLauncherEntryCanShowItAgain() = withLauncherState(show = false) {
        assertTrue(PluginLauncherIconController.hasLauncherEntry(context, fixture))
        onPage(intent(fixture, PluginIndexSource.OFFICIAL)) { scenario ->
            val row = preference<TwoStatePreference>(scenario, "plugin_launcher_icon")
            assertTrue(row.isEnabled)
            assertFalse(row.isChecked)
            assertEquals(context.getString(R.string.summary_plugin_launcher_icon_hidden), row.summary.toString())
            shot("launcher-hidden")
        }
    }

    /** Closing "Show plugin" asks first and hides the plugin in Plugin Center; opening it shows the plugin again. */
    @Test
    fun showPluginOffHidesAndOnRestores() = withVisibility(hidden = false) {
        val prompt = DialogStateKeys.PLUGIN_HIDE_CONFIRM_PROMPT
        val askedBefore = prompt.get()
        prompt.set(true)
        try {
            onPage(intent(fixture, PluginIndexSource.OFFICIAL)) { scenario ->
                val row = preference<TwoStatePreference>(scenario, "plugin_visibility")
                assertEquals(context.getString(R.string.text_show_plugin), row.title.toString())
                assertTrue(row.isChecked)
                assertEquals(context.getString(R.string.summary_plugin_visibility_shown), row.summary.toString())
                shot("show-plugin-on")
                clickRow(scenario, "plugin_visibility")
                awaitText { it == context.getString(R.string.prompt_plugin_hide_from_center) }
                assertFalse(PluginVisibilityStore.isHidden(context, fixture))
                shot("show-plugin-confirm")
                clickText(context.getString(R.string.text_hide))
                awaitMain("hidden after confirmation") { PluginVisibilityStore.isHidden(context, fixture) && !row.isChecked }
                assertEquals(context.getString(R.string.summary_plugin_visibility_hidden), row.summary.toString())
                assertTrue(PluginVisibilityStore.listHidden(context).any { it.packageName == fixture })
                shot("show-plugin-off")
                clickRow(scenario, "plugin_visibility")
                awaitMain("shown again") { !PluginVisibilityStore.isHidden(context, fixture) && row.isChecked }
                assertEquals(context.getString(R.string.summary_plugin_visibility_shown), row.summary.toString())
                assertFalse(PluginVisibilityStore.listHidden(context).any { it.packageName == fixture })
            }
        } finally {
            prompt.set(askedBefore)
        }
    }

    /** Data written before 6.8.1 ("Hide plugin" on) is the same store: the page opens with "Show plugin" off. */
    @Test
    fun aPluginHiddenBeforeOpensWithShowPluginOff() = withVisibility(hidden = true) {
        onPage(intent(fixture, PluginIndexSource.OFFICIAL)) { scenario ->
            val row = preference<TwoStatePreference>(scenario, "plugin_visibility")
            assertFalse(row.isChecked)
            assertEquals(context.getString(R.string.summary_plugin_visibility_hidden), row.summary.toString())
        }
    }

    private fun withVisibility(hidden: Boolean, block: () -> Unit) {
        val before = PluginVisibilityStore.listHidden(context).firstOrNull { it.packageName == fixture }
        PluginVisibilityStore.setHidden(context, fixture, hidden, "P15 fixture", PluginIndexSource.OFFICIAL)
        try {
            block()
        } finally {
            if (before == null) PluginVisibilityStore.show(context, fixture)
            else PluginVisibilityStore.hide(context, fixture, before.title, before.source)
        }
    }

    // The launcher icon of the fixture (the test APK, three aliases, "Auto" enabled) changed as the host does it.
    // Hiding changes components of another package: the same Root-capable AVD as PluginLauncherIconDeviceTest.
    private fun withLauncherState(show: Boolean, block: () -> Unit) {
        val aliases = listOf("Auto", "Light", "Dark").map { "$fixture.launcher.$it" }
        val prefs = context.getSharedPreferences("plugin_launcher_icons", 0)
        val originalPreference = prefs.getString(fixture, null)
        val original = aliases.associateWith { context.packageManager.getComponentEnabledSetting(ComponentName(fixture, it)) }
        if (!show) assumeTrue("Hiding needs a Root-capable AVD or device", rootAvailable())
        prefs.edit(commit = true) { remove(fixture) }
        try {
            if (!show) runBlocking {
                val result = PluginLauncherIconController.setShown(context, fixture, false) { executeAsRoot(it) }
                assertTrue(result.message, result.success)
            }
            block()
        } finally {
            prefs.edit(commit = true) { remove(fixture) }
            if (!show) executeAsRoot(PluginLauncherIconController.command(context, fixture, original))
            prefs.edit(commit = true) { if (originalPreference != null) putString(fixture, originalPreference) }
        }
    }

    private fun shellOutput(command: String): String {
        val script = File(requireNotNull(context.externalCacheDir), "p15-settings-device-test.sh")
        script.writeText("$command 2>&1\n")
        try {
            return ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("/system/bin/sh ${script.absolutePath}"))
                .bufferedReader().use { it.readText() }
        } finally {
            script.delete()
        }
    }

    private fun rootAvailable() = shellOutput("timeout 3 su 0 id").contains("uid=0")

    private fun executeAsRoot(command: String) {
        val script = File(requireNotNull(context.externalCacheDir), "p15-launcher-component.sh")
        script.writeText("$command 2>&1\n")
        try {
            val output = shellOutput("su 0 /system/bin/sh ${script.absolutePath}")
            assertTrue(output, output.contains("AUTOJS_LAUNCHER_OK"))
        } finally {
            script.delete()
        }
    }

    private fun windowTexts(): List<TextView> {
        val views = mutableListOf<TextView>()
        instrumentation.runOnMainSync {
            android.view.inspector.WindowInspector.getGlobalWindowViews().forEach { root -> collect(root, views) }
        }
        return views
    }

    private fun collect(view: View, into: MutableList<TextView>) {
        if (view is TextView && view.isShown) into += view
        if (view is ViewGroup) for (i in 0 until view.childCount) collect(view.getChildAt(i), into)
    }

    private fun awaitText(match: (String) -> Boolean): String {
        var found: String? = null
        val deadline = SystemClock.uptimeMillis() + 10_000
        while (found == null && SystemClock.uptimeMillis() < deadline) {
            found = windowTexts().map { it.text.toString() }.firstOrNull(match)
            if (found == null) SystemClock.sleep(100)
        }
        assertNotNull("text on screen", found)
        return found!!
    }

    private fun clickText(text: String) {
        awaitText { it == text }
        instrumentation.runOnMainSync {
            val views = mutableListOf<TextView>()
            android.view.inspector.WindowInspector.getGlobalWindowViews().forEach { collect(it, views) }
            views.last { it.text.toString() == text }.performClick()
        }
        instrumentation.waitForIdleSync()
    }

    private fun awaitMain(label: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 15_000
        var ready = false
        while (!ready && SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync { ready = runCatching(condition).getOrDefault(false) }
            if (!ready) SystemClock.sleep(100)
        }
        assertTrue(label, ready)
    }

    /**
     * A screenshot of the windows of the host (the page and its dialogs, dimmed as on screen) when `p15Shots` is given.
     * Windows of other processes (system bars, a "not responding" dialog of a busy emulator) are left out.
     */
    private fun shot(name: String) {
        val suffix = shots ?: return
        instrumentation.waitForIdleSync()
        SystemClock.sleep(700) // Ripples and the dialog animation settle.
        var bitmap: Bitmap? = null
        instrumentation.runOnMainSync {
            val roots = android.view.inspector.WindowInspector.getGlobalWindowViews().filter { it.isShown && it.width > 0 }
            val metrics = context.resources.displayMetrics
            val first = roots.firstOrNull() ?: return@runOnMainSync
            val size = android.graphics.Point(first.rootView.width, first.rootView.height)
            roots.forEach { size.x = maxOf(size.x, it.width); size.y = maxOf(size.y, it.height) }
            val out = Bitmap.createBitmap(maxOf(size.x, metrics.widthPixels), maxOf(size.y, metrics.heightPixels), Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(out)
            roots.forEach { root ->
                val params = root.layoutParams as? android.view.WindowManager.LayoutParams
                if (params != null && params.flags and android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0) {
                    canvas.drawColor(android.graphics.Color.argb((params.dimAmount * 255).toInt(), 0, 0, 0))
                }
                val location = IntArray(2).also(root::getLocationOnScreen)
                canvas.save()
                canvas.translate(location[0].toFloat(), location[1].toFloat())
                root.draw(canvas)
                canvas.restore()
            }
            bitmap = out
        }
        val image = bitmap ?: return
        try {
            val dir = File(context.getExternalFilesDir(null), "plugin-center-p15").apply { mkdirs() }
            File(dir, "p15-$name-$suffix.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            image.recycle()
        }
    }
}
