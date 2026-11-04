package org.autojs.autojs.ui.settings

import android.text.Spanned
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.center.PluginCenterItem
import org.autojs.autojs.core.plugin.center.PluginInfoDialogManager
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.util.ProcessLogger
import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class PluginReleaseHistoryDeviceTest {
    @Test
    @SdkSuppress(minSdkVersion = 29)
    fun updateDialogRendersInlineMarkdownWhenNoOnlineChangelogExists() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            var cancelText = ""
            scenario.onActivity { activity ->
                cancelText = activity.getString(R.string.dialog_button_cancel)
                PluginInfoDialogManager.showUpdatablePluginInfoDialog(activity, PluginInfoDialogManager.PluginInfoUpdatable(
                    PluginCenterItem(
                        title = "Markdown fixture", packageName = "example.markdown.fixture", versionName = "1.2.3", isInstalled = true,
                        updatableVersionName = "1.2.4", updatableVersionCode = 35L,
                        updatableApkUrl = "https://example.test/plugin.apk",
                        updatableChangelogText = "**Formatted release**\n\n- Keep `Markdown` and [links](https://example.test)",
                    ),
                ))
            }
            var content: TextView? = null
            val deadline = SystemClock.uptimeMillis() + 5_000
            while (content == null && SystemClock.uptimeMillis() < deadline) {
                instrumentation.runOnMainSync {
                    content = WindowInspector.getGlobalWindowViews().asSequence().flatMap(::descendants)
                        .filterIsInstance<TextView>().firstOrNull { it.text.contains("Formatted release") }
                }
                if (content == null) SystemClock.sleep(50)
            }
            instrumentation.runOnMainSync {
                val view = checkNotNull(content) { "Markdown update dialog did not appear" }
                val text = view.text
                assertTrue(text is Spanned)
                assertFalse(text.contains("**"))
                assertFalse(text.contains("`"))
                assertTrue(text.contains("Markdown"))
                assertTrue((text as Spanned).getSpans(0, text.length, Any::class.java).isNotEmpty())
                descendants(view.rootView).filterIsInstance<TextView>().first { it.text.toString() == cancelText }.performClick()
            }
        }
    }

    /** Explicit live check against the plugin reported on QV770340J7; ordinary device runs stay offline. */
    @Test
    fun markdownPreviewer124And123HaveLocalizedContentInThePublishedChangelog() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("livePluginChangelog") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repo = ReleaseHistoryRepository()
        val url = "https://github.com/SuperMonster003/AutoJs6-Plugin-Markdown-Previewer/releases/tag/v1.2.4"
        for ((language, expectedText) in listOf("zh-Hans" to "图标", "en" to "Android")) {
            val history = repo.loadPluginReleaseHistoryFlow(context, url, language).toList()
            assertTrue("$language has v1.2.3", history.any { it.version == "v1.2.3" && it.lines.isNotEmpty() })
            val latest = history.single { it.version == "v1.2.4" }
            assertTrue(latest.lines.joinToString("\n").contains(expectedText))
            assertEquals(latest.lines.joinToString("\n"), repo.loadPluginReleaseNotes(url, language, "1.2.4", "Wrong inline fallback"))
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    fun localizedUpdateDialogOpensCompleteReleaseHistory() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("livePluginChangelog") == "true")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        var history: DisplayReleaseHistoryActivity? = null
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            var historyButtonText = ""
            var expectedText = ""
            var content: TextView? = null
            scenario.onActivity { activity ->
                historyButtonText = activity.getString(R.string.dialog_button_release_history)
                expectedText = if (ReleaseHistoryRepository.pluginLanguageTag(activity) == "zh-Hans") "图标" else "Android"
                PluginInfoDialogManager.showUpdatablePluginInfoDialog(activity, PluginInfoDialogManager.PluginInfoUpdatable(
                    PluginCenterItem(
                        title = "Markdown Previewer", packageName = "io.github.supermonster003.autojs6.plugin.markdownpreviewer",
                        versionName = "1.2.3", versionCode = 20L, isInstalled = true,
                        updatableVersionName = "1.2.4", updatableVersionCode = 35L,
                        updatableApkUrl = "https://example.test/unused.apk",
                        updatableChangelogUrl = "https://github.com/SuperMonster003/AutoJs6-Plugin-Markdown-Previewer/releases/tag/v1.2.4",
                        updatableChangelogText = "English inline fallback must not override localized notes",
                    ),
                ))
            }
            try {
                awaitMain("Localized update notes") {
                    content = WindowInspector.getGlobalWindowViews().asSequence().flatMap(::descendants)
                        .filterIsInstance<TextView>().firstOrNull { it.text.contains(expectedText) && it.text.contains("Android") }
                    content != null
                }
                instrumentation.runOnMainSync {
                    val view = checkNotNull(content)
                    assertTrue(view.text is Spanned)
                    assertFalse(view.text.contains("* `"))
                    saveView(view.rootView, "update-details.png")
                    descendants(view.rootView).filterIsInstance<TextView>()
                        .first { it.text.toString() == historyButtonText }.performClick()
                }
                awaitMain("Release history activity with multiple versions") {
                    history = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                        .filterIsInstance<DisplayReleaseHistoryActivity>().firstOrNull()
                    val recycler = history?.findViewById<RecyclerView>(R.id.recycler)
                    (recycler?.adapter?.itemCount ?: 0) >= 2 && recycler?.findViewHolderForAdapterPosition(1) != null
                }
                instrumentation.runOnMainSync {
                    val recycler = checkNotNull(history).findViewById<RecyclerView>(R.id.recycler)
                    val first = checkNotNull(recycler.findViewHolderForAdapterPosition(0)).itemView
                    val second = checkNotNull(recycler.findViewHolderForAdapterPosition(1)).itemView
                    assertEquals("v1.2.4", first.findViewById<TextView>(R.id.tvTitle).text.toString())
                    assertEquals("v1.2.3", second.findViewById<TextView>(R.id.tvTitle).text.toString())
                    assertTrue(first.findViewById<TextView>(R.id.tvLines).text.contains(expectedText))
                    assertTrue(second.findViewById<TextView>(R.id.tvLines).text.isNotBlank())
                    (recycler.adapter as ReleaseHistoryAdapter).expandAll()
                }
                awaitMain("Expanded release rows finish layout and animation") {
                    val recycler = history?.findViewById<RecyclerView>(R.id.recycler)
                    val text = recycler?.findViewHolderForAdapterPosition(0)?.itemView?.findViewById<TextView>(R.id.tvLines)
                    text != null && text.visibility == View.VISIBLE && text.height >= (text.layout?.height ?: Int.MAX_VALUE) &&
                        !recycler.isLayoutRequested && recycler.itemAnimator?.isRunning != true
                }
                instrumentation.runOnMainSync { saveView(checkNotNull(history).window.decorView, "release-history.png") }
            } finally {
                instrumentation.runOnMainSync { history?.finish() }
            }
        }
    }

    private fun awaitMain(label: String, condition: () -> Boolean) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val deadline = SystemClock.uptimeMillis() + 45_000
        var ready = false
        while (!ready && SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync { ready = condition() }
            if (!ready) SystemClock.sleep(100)
        }
        if (!ready) instrumentation.runOnMainSync {
            println(ProcessLogger.dump())
            WindowInspector.getGlobalWindowViews().lastOrNull()?.let { root ->
                val recycler = root.findViewById<RecyclerView>(R.id.recycler)
                println("$label: items=${recycler?.adapter?.itemCount}, children=${recycler?.childCount}")
                saveView(root, "release-history-diagnostic.png")
            }
        }
        assertTrue(label, ready)
    }

    private fun saveView(view: View, name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val output = File(context.getExternalFilesDir(null), "plugin-fixes-verification").apply { mkdirs() }
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        try {
            view.draw(Canvas(bitmap))
            File(output, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
    }

    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (i in 0 until view.childCount) yieldAll(descendants(view.getChildAt(i)))
    }
}
