package org.autojs.autojs.core.plugin.center

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.PreferenceGroupAdapter
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.ui.settings.DisplayReleaseHistoryActivity
import org.autojs.autojs.ui.settings.PluginReleaseHistorySources
import org.autojs.autojs6.R
import org.autojs.plugin.common.api.AutoJs6PluginSettingsPageContract
import org.autojs.plugin.mcp.server.api.McpServerIds
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * The wiring of the plugin settings page and the bridge between it and a plugin's own settings page (plugin-center P17):
 * the "Release history" and "About plugin and developer" rows (P17.1, P17.2), no overflow menu (P17.3, Q119), the exported
 * entry (P17.4, T58, red line 16) and every row from both ways of opening the page (P17.5).
 *
 * Needs installed plugins: `-e p17Plugin <package>` with a settings page of its own (MCP Server by default) and
 * `-e p17Plain <package>` without one (the first other installed plugin by default); cases needing one are skipped
 * without it. `-e p17Shots <suffix>` saves screenshots as `p17-<case>-<suffix>.png` in the external files directory of
 * the host (`plugin-center-p17/`).
 */
@SdkSuppress(minSdkVersion = 29)
class PluginSettingsBridgeDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val arguments = InstrumentationRegistry.getArguments()
    private val shots = arguments.getString("p17Shots")

    private val items: List<PluginCenterItem> by lazy {
        runBlocking { PluginCenterViewModel().snapshotItems(context, includeHidden = true, includeLegacy = true) }
    }

    private fun installed(packageName: String?): PluginCenterItem? =
        packageName?.let { name -> items.firstOrNull { it.packageName == name && it.isInstalled } }

    /** A plugin with a settings page of its own. zh-CN: 有自定义设置页的插件. */
    private val withOwnPage: PluginCenterItem? by lazy {
        installed(arguments.getString("p17Plugin") ?: McpServerIds.DEFAULT_PACKAGE_NAME)
            ?.takeIf { PluginSettingsNavigation.ownSettingsIntent(context, it.packageName) != null }
    }

    /** A plugin without one. zh-CN: 没有自定义设置页的插件. */
    private val plain: PluginCenterItem? by lazy {
        arguments.getString("p17Plain")?.let(::installed)
            ?: items.firstOrNull { it.isInstalled && PluginSettingsNavigation.ownSettingsIntent(context, it.packageName) == null }
    }

    private fun bridgeIntent(packageName: String?) = Intent(AutoJs6PluginSettingsPageContract.ACTION_PLUGIN_SETTINGS)
        .setPackage(context.packageName)
        .apply { packageName?.let { putExtra(AutoJs6PluginSettingsPageContract.EXTRA_PACKAGE_NAME, it) } }

    @After
    fun closeHostPages() {
        // A plugin page left in the host's task would become the base of the next test's task.
        withOwnPage?.let { shellOutput("am force-stop ${it.packageName}") }
        instrumentation.runOnMainSync {
            Stage.values().flatMap { ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(it) }.forEach { it.finish() }
        }
        instrumentation.waitForIdleSync()
        SystemClock.sleep(300)
    }

    // ---- P17.4 (T58): the exported entry ----

    @Test
    fun theActionResolvesToTheProtectedBridgeOnly() {
        @Suppress("DEPRECATION")
        val resolved = context.packageManager.queryIntentActivities(bridgeIntent(null), PackageManager.MATCH_DEFAULT_ONLY)
        val activity = resolved.single().activityInfo
        assertEquals(PluginSettingsBridgeActivity::class.java.name, activity.name)
        assertTrue(activity.exported)
        assertEquals(AutoJs6PluginSettingsPageContract.PLUGIN_PERMISSION, activity.permission)
        // Red line 16: the pages behind it stay private.
        listOf(PluginSettingsActivity::class.java, PluginAboutActivity::class.java, PluginInstructionActivity::class.java, DisplayReleaseHistoryActivity::class.java)
            .forEach { assertFalse(it.name, activityInfo(ComponentName(context, it)).exported) }
    }

    @Test
    fun aRecognizedPluginOpensItsSettingsPage() {
        val plugin = plain ?: withOwnPage
        assumeTrue("No plugin installed", plugin != null)
        ActivityScenario.launchActivityForResult<PluginSettingsBridgeActivity>(bridgeIntent(plugin!!.packageName)).use { scenario ->
            val page = awaitResumed<PluginSettingsActivity>("settings page of ${plugin.packageName}") {
                it.intent.getStringExtra(PluginSettingsActivity.EXTRA_PACKAGE_NAME) == plugin.packageName
            }
            // Title and source come from the host's own item, not from the request.
            assertEquals(plugin.title, page.intent.getStringExtra(PluginSettingsActivity.EXTRA_TITLE))
            assertEquals(plugin.source.name, page.intent.getStringExtra(PluginSettingsActivity.EXTRA_SOURCE))
            shot("bridge-opened")
            // The result reaches the caller when it comes back to the front.
            instrumentation.runOnMainSync { page.finish() }
            assertEquals(Activity.RESULT_OK, scenario.result.resultCode)
        }
    }

    /** Not installed, installed but not a plugin, the host itself, a component name, a wrong type, no extra: refused. */
    @Test
    fun anythingButAnInstalledPluginIsRefused() {
        val requests = listOf(
            "absent" to bridgeIntent("org.autojs.plugin.p17.absent"),
            "not-a-plugin" to bridgeIntent("com.android.shell"),
            "host" to bridgeIntent(context.packageName),
            "component" to bridgeIntent("${(plain ?: withOwnPage)?.packageName ?: "org.example.p"}/.Main"),
            "wrong-type" to bridgeIntent(null).putExtra(AutoJs6PluginSettingsPageContract.EXTRA_PACKAGE_NAME, 42),
            "no-extra" to bridgeIntent(null),
        )
        for ((label, intent) in requests) {
            ActivityScenario.launchActivityForResult<PluginSettingsBridgeActivity>(intent).use { scenario ->
                val result = scenario.result
                assertEquals(label, Activity.RESULT_CANCELED, result.resultCode)
                val expected = when (label) {
                    "absent", "not-a-plugin", "host" -> AutoJs6PluginSettingsPageContract.ERROR_NOT_A_PLUGIN
                    else -> AutoJs6PluginSettingsPageContract.ERROR_INVALID_REQUEST
                }
                assertEquals(label, expected, result.resultData?.getStringExtra(AutoJs6PluginSettingsPageContract.EXTRA_ERROR))
                assertNull(label, resumed<PluginSettingsActivity>())
            }
        }
    }

    /** The shell holds no `org.autojs.permission.PLUGIN`: the system refuses before the host sees the request. */
    @Test
    fun aCallerWithoutThePluginPermissionIsRefusedBySystem() {
        val plugin = plain ?: withOwnPage
        assumeTrue("No plugin installed", plugin != null)
        val output = shellOutput(
            "am start -W -a ${AutoJs6PluginSettingsPageContract.ACTION_PLUGIN_SETTINGS} -p ${context.packageName} " +
                "--es ${AutoJs6PluginSettingsPageContract.EXTRA_PACKAGE_NAME} ${plugin!!.packageName}",
        )
        assertTrue(output, output.contains("Permission Denial") && output.contains(AutoJs6PluginSettingsPageContract.PLUGIN_PERMISSION))
        SystemClock.sleep(1500)
        assertNull(resumed<PluginSettingsActivity>())
    }

    // ---- P17.3 (T59 as revised by Q119): no overflow menu, the row, and no stacking ----

    /**
     * Q119: the page has no overflow menu, with or without a settings page of the plugin's own; "Launch > Open plugin
     * settings" is the way to it (Q101 A).
     */
    @Test
    fun theRowIsTheOnlyWayToThePluginPage() {
        val own = withOwnPage
        val other = plain
        assumeTrue("No plugin installed", own != null || other != null)
        for (item in listOfNotNull(own, other)) {
            onPage(PluginSettingsActivity.intentFor(context, item)) { scenario ->
                var overflow = true
                scenario.onActivity { activity -> overflow = hasOverflowButton(activity.findViewById(R.id.toolbar)) }
                assertFalse("no overflow button", overflow)
                val row = preference<Preference>(scenario, "plugin_settings_page")
                assertEquals(item === own, row.isVisible)
                if (item === own) assertEquals(context.getString(R.string.text_plugin_open_settings_page), row.title.toString())
                shot("page-${item.packageName.substringAfterLast('.')}")
            }
        }
    }

    /**
     * Settings page -> its row -> the plugin page -> the bridge: back to the same settings page, the plugin page closed.
     * The bridge request comes in a new task of the host's affinity, which is the task of the settings page, as when the
     * plugin page starts it.
     */
    @Test
    fun backFromThePluginPageReturnsToTheSameSettingsPage() {
        val item = withOwnPage
        assumeTrue("No plugin with a settings page of its own", item != null)
        val own = requireNotNull(PluginSettingsNavigation.ownSettingsIntent(context, item!!.packageName)).component!!
        instrumentation.startActivitySync(PluginSettingsActivity.intentFor(context, item).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val page = awaitResumed<PluginSettingsActivity>("settings page") { true }
        val task = page.taskId
        clickRowOf(page, "plugin_settings_page")
        awaitTask(task, "plugin page on top") { it.lastOrNull() == own.flattenToShortString() }
        val before = taskRecords(task)
        shot("before-bridge")

        context.startActivity(bridgeIntent(item.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        awaitTask(task, "back to the settings page") { it == listOf(component(PluginSettingsActivity::class.java)) }
        val after = taskRecords(task)
        // The very same instance (its record) came back, and nothing was stacked.
        assertEquals(before.first().second, after.single().second)
        assertEquals(page, resumed<PluginSettingsActivity>())
        assertFalse(page.isFinishing)
    }

    /** Another page -> the plugin page -> the bridge -> the row of the settings page: back to the same plugin page. */
    @Test
    fun theRowReturnsToThePluginPageItCameFrom() {
        val item = withOwnPage
        assumeTrue("No plugin with a settings page of its own", item != null)
        val ownIntent = requireNotNull(PluginSettingsNavigation.ownSettingsIntent(context, item!!.packageName))
        val own = ownIntent.component!!.flattenToShortString()
        // Any page of the host below the plugin page: the about page.
        instrumentation.startActivitySync(
            Intent(context, PluginAboutActivity::class.java)
                .putExtra("extra_package_name", item.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        val about = awaitResumed<PluginAboutActivity>("about page") { true }
        val task = about.taskId
        instrumentation.runOnMainSync { about.startActivity(Intent(ownIntent).setFlags(0)) }
        awaitTask(task, "plugin page on top") { it.lastOrNull() == own }
        val pluginRecord = taskRecords(task).last().second

        context.startActivity(bridgeIntent(item.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val page = awaitResumed<PluginSettingsActivity>("settings page over the plugin page") { true }
        assertEquals(task, page.taskId)
        awaitTask(task, "about, plugin page, settings page") {
            it == listOf(component(PluginAboutActivity::class.java), own, component(PluginSettingsActivity::class.java))
        }
        clickRowOf(page, "plugin_settings_page")
        awaitTask(task, "back to about and the plugin page") { it == listOf(component(PluginAboutActivity::class.java), own) }
        assertEquals(pluginRecord, taskRecords(task).last().second)
        awaitMain("settings page closed") { page.isFinishing || page.isDestroyed }
    }

    // ---- P17.1, P17.2, P17.5: the rows from both entries ----

    @Test
    fun everyRowWorksFromBothEntries() {
        val candidates = listOfNotNull(withOwnPage, plain)
        assumeTrue("No plugin installed", candidates.isNotEmpty())
        for (item in candidates) {
            val entries = listOf(
                "item" to PluginSettingsActivity.intentFor(context, item),
                "package" to Intent(context, PluginSettingsActivity::class.java)
                    .putExtra(PluginSettingsActivity.EXTRA_PACKAGE_NAME, item.packageName)
                    .putExtra(PluginSettingsActivity.EXTRA_TITLE, item.title)
                    .putExtra(PluginSettingsActivity.EXTRA_SOURCE, item.source.name)
                    .putExtra(PluginSettingsActivity.EXTRA_IS_INSTALLED, true)
                    .putExtra(PluginSettingsActivity.EXTRA_ENGINE_INSTALLED_COUNT, 0),
            )
            val historyAvailable = runBlocking { PluginReleaseHistorySources.isAvailable(context, item.packageName, item.source) }
            for ((entry, intent) in entries) {
                val label = "${item.packageName} ($entry)"
                onPage(intent) { scenario ->
                    // P17.1: below "Manage ignored updates", greyed with the reason when there is nothing to show.
                    val history = preference<Preference>(scenario, PluginSettingsFragment.KEY_PLUGIN_RELEASE_HISTORY)
                    awaitMain("$label history row checked") {
                        history.summary.toString() == context.getString(
                            if (historyAvailable) R.string.summary_plugin_release_history else R.string.text_plugin_release_history_unavailable,
                        )
                    }
                    if (historyAvailable) {
                        clickRow(scenario, PluginSettingsFragment.KEY_PLUGIN_RELEASE_HISTORY)
                        val opened = awaitResumed<DisplayReleaseHistoryActivity>("$label release history") { true }
                        if (entry == "item") shot("history-${item.packageName.substringAfterLast('.')}")
                        instrumentation.runOnMainSync { opened.finish() }
                        awaitResumed<PluginSettingsActivity>("$label back") { true }
                    }
                    // P17.2: the about page.
                    clickRow(scenario, PluginSettingsFragment.KEY_PLUGIN_ABOUT)
                    val about = awaitResumed<PluginAboutActivity>("$label about") { true }
                    instrumentation.runOnMainSync { about.finish() }
                    awaitResumed<PluginSettingsActivity>("$label back") { true }
                    // The instruction page.
                    clickRow(scenario, "plugin_instruction_view")
                    val instruction = awaitResumed<PluginInstructionActivity>("$label instruction") { true }
                    instrumentation.runOnMainSync { instruction.finish() }
                    awaitResumed<PluginSettingsActivity>("$label back") { true }
                    // Manage ignored updates.
                    clickRow(scenario, "plugin_ignored_versions")
                    val dialogTitle = context.getString(R.string.text_ignored_updates)
                    awaitText { it == dialogTitle }
                    // Back goes to the focused window: wait until the dialog has the focus, retry if it was still opening.
                    val closedBy = SystemClock.uptimeMillis() + 8_000
                    while (windowTexts().any { it.text.toString() == dialogTitle } && SystemClock.uptimeMillis() < closedBy) {
                        if (windowTexts().any { it.text.toString() == dialogTitle && it.hasWindowFocus() }) pressBack()
                        SystemClock.sleep(400)
                    }
                    assertTrue("$label ignored updates dialog closed", windowTexts().none { it.text.toString() == dialogTitle })
                    assertNotNull("$label page still there", resumed<PluginSettingsActivity>())
                    if (entry == "item") {
                        fragment(scenario) { it.scrollToPreference(PluginSettingsFragment.KEY_PLUGIN_ABOUT) }
                        SystemClock.sleep(500)
                        shot("rows-${item.packageName.substringAfterLast('.')}")
                    }
                }
            }
        }
    }

    // ---- helpers ----

    private fun activityInfo(component: ComponentName): ActivityInfo =
        context.packageManager.getActivityInfo(component, PackageManager.GET_META_DATA)

    private fun component(type: Class<*>) = ComponentName(context, type).flattenToShortString()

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

    private fun <P : Preference> preference(scenario: ActivityScenario<PluginSettingsActivity>, key: String): P =
        fragment(scenario) { f -> requireNotNull(f.findPreference<P>(key)) { key } }

    private fun hasOverflowButton(view: View): Boolean = when {
        view.javaClass.simpleName.contains("OverflowMenuButton") && view.isShown -> true
        view is ViewGroup -> (0 until view.childCount).any { hasOverflowButton(view.getChildAt(it)) }
        else -> false
    }

    /** [clickRow] on a page started without a scenario. */
    private fun clickRowOf(page: PluginSettingsActivity, key: String) {
        val fragment = { page.supportFragmentManager.findFragmentById(R.id.fragment_plugin_settings) as PluginSettingsFragment }
        var position = -1
        instrumentation.runOnMainSync {
            val f = fragment()
            position = (f.listView.adapter as PreferenceGroupAdapter).getPreferenceAdapterPosition(key)
            f.listView.scrollToPosition(position)
        }
        awaitMain("row $key on screen") { fragment().listView.findViewHolderForAdapterPosition(position) != null }
        instrumentation.runOnMainSync { fragment().listView.findViewHolderForAdapterPosition(position)!!.itemView.performClick() }
    }

    private fun clickRow(scenario: ActivityScenario<PluginSettingsActivity>, key: String) {
        val position = fragment(scenario) { f ->
            val position = (f.listView.adapter as PreferenceGroupAdapter).getPreferenceAdapterPosition(key)
            f.listView.scrollToPosition(position)
            position
        }
        awaitMain("row $key on screen") { fragment(scenario) { it.listView.findViewHolderForAdapterPosition(position) != null } }
        fragment(scenario) { it.listView.findViewHolderForAdapterPosition(position)!!.itemView.performClick() }
    }

    private inline fun <reified A : Activity> resumed(): A? {
        var found: A? = null
        instrumentation.runOnMainSync {
            found = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).filterIsInstance<A>().lastOrNull()
        }
        return found
    }

    private inline fun <reified A : Activity> awaitResumed(label: String, crossinline match: (A) -> Boolean): A {
        var found: A? = null
        awaitMain(label) {
            found = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).filterIsInstance<A>().lastOrNull(match)
            found != null
        }
        return found!!
    }

    /** The activities of task [taskId] from bottom to top, with their record ids, from `dumpsys activity activities`. */
    private fun taskRecords(taskId: Int): List<Pair<String, String>> {
        val pattern = Regex("""Hist\s+#\d+: ActivityRecord\{(\S+) u\d+ (\S+) t(\d+)""")
        return shellOutput("dumpsys activity activities").lineSequence()
            .mapNotNull { pattern.find(it) }
            .filter { it.groupValues[3].toInt() == taskId }
            .map { it.groupValues[2] to it.groupValues[1] }
            .toList()
            .reversed()
    }

    private fun awaitTask(taskId: Int, label: String, condition: (List<String>) -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 15_000
        var last: List<String> = emptyList()
        while (SystemClock.uptimeMillis() < deadline) {
            last = taskRecords(taskId).map { it.first }
            if (condition(last)) return
            SystemClock.sleep(200)
        }
        throw AssertionError("$label: task $taskId is $last")
    }

    private fun shellOutput(command: String): String {
        if (android.os.Build.VERSION.SDK_INT < 31) {
            return ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
                .bufferedReader().use { it.readText() }
        }
        // Standard output and standard error ("Permission Denial" goes to the latter).
        val (stdout, stdin, stderr) = instrumentation.uiAutomation.executeShellCommandRwe(command)
        ParcelFileDescriptor.AutoCloseOutputStream(stdin).close()
        val error = StringBuilder()
        val reader = Thread { error.append(ParcelFileDescriptor.AutoCloseInputStream(stderr).bufferedReader().use { it.readText() }) }.apply { start() }
        val output = ParcelFileDescriptor.AutoCloseInputStream(stdout).bufferedReader().use { it.readText() }
        reader.join(30_000)
        return output + error
    }

    /** Back key to the focused window (closes a dialog without finishing the page under it). */
    private fun pressBack() {
        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        instrumentation.waitForIdleSync()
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

    private fun awaitMain(label: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 15_000
        var ready = false
        while (!ready && SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync { ready = runCatching(condition).getOrDefault(false) }
            if (!ready) SystemClock.sleep(100)
        }
        assertTrue(label, ready)
    }

    /** A screenshot of the windows of the host (pages, menus and dialogs) when `p17Shots` is given. */
    private fun shot(name: String) {
        val suffix = shots ?: return
        instrumentation.waitForIdleSync()
        SystemClock.sleep(700)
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
