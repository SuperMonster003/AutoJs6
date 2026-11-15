package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.os.SystemClock
import android.widget.LinearLayout
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import org.autojs.autojs.core.plugin.center.PluginCenterFragment.Sort
import org.autojs.autojs.core.plugin.center.category.PluginCenterCategoryChip
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory.IMAGE
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory.LIBRARY
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory.OTHERS
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory.RUNTIME
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory.TOOLS
import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Category chips of Plugin Center (plugin-center roadmap P4.2) on the real Activity, Fragment and adapter, with list
 * snapshots published directly to the list model (no index download, no installed plugin changes).
 *
 * zh-CN: 插件中心分类标签 (plugin-center roadmap P4.2) 在真实 Activity, Fragment 与 adapter 上的测试,
 * 列表快照直接发布到列表模型 (不下载索引, 不改变已安装的插件).
 */
@RunWith(AndroidJUnit4::class)
class PluginCenterCategoryDeviceTest {

    @Test
    fun choosingACategoryListsOnlyItsRowsAndAllListsThemAgain() = withCenter { fixture ->
        fixture.awaitChips(null to 8, RUNTIME to 2, LIBRARY to 1, IMAGE to 3, TOOLS to 1, OTHERS to 1)
        fixture.click(IMAGE)
        fixture.awaitTitles("mlkitocr", "opencv", "paddleocr")
        fixture.awaitSelected(IMAGE)
        fixture.click(OTHERS)
        fixture.awaitTitles("thirdparty")
        fixture.click(null)
        fixture.awaitTitles(*ALL_TITLES)
        fixture.awaitSelected(null)
    }

    @Test
    fun searchingChangesTheCountsAndKeepsAnEmptiedChoiceWithZero() = withCenter { fixture ->
        fixture.click(RUNTIME)
        fixture.awaitTitles("lua", "nodejs")
        fixture.onMain { it.fragment.setQuery("ocr") }
        fixture.awaitChips(null to 2, RUNTIME to 0, IMAGE to 2)
        fixture.awaitTitles()
        fixture.onMain { assertFalse("A narrowed empty list must not claim there are no plugins", it.emptyHintShown()) }
        fixture.click(IMAGE)
        fixture.awaitChips(null to 2, IMAGE to 2)
        fixture.awaitTitles("mlkitocr", "paddleocr")
        fixture.onMain { it.fragment.setQuery(null) }
        fixture.awaitChips(null to 8, RUNTIME to 2, LIBRARY to 1, IMAGE to 3, TOOLS to 1, OTHERS to 1)
        fixture.awaitTitles("mlkitocr", "opencv", "paddleocr")
    }

    @Test
    fun theChoiceSurvivesARotationAndANewVisitStartsFromAll() {
        withCenter { fixture ->
            fixture.click(TOOLS)
            fixture.awaitTitles("mcp")
            // Plugin Center replaces its list Fragment when the Activity is recreated for a configuration change.
            // zh-CN: Activity 因配置变化重建时, 插件中心会替换列表 Fragment.
            val before = fixture.fragment
            fixture.scenario.recreate()
            val rotated = Fixture(fixture.scenario)
            assertTrue(rotated.fragment !== before)
            rotated.onMain {
                it.stopDiscovery()
                it.publish(rows())
            }
            rotated.awaitSelected(TOOLS)
            rotated.awaitTitles("mcp")
        }
        // A new visit (a new Activity) starts from "All" (D14). zh-CN: 新的一次进入 (新的 Activity) 从 "全部" 开始 (D14).
        withCenter { fixture ->
            fixture.awaitSelected(null)
            fixture.awaitTitles(*ALL_TITLES)
        }
    }

    @Test
    fun leavingTheHomePluginPageResetsTheChoice() = withCenter { fixture ->
        fixture.click(IMAGE)
        fixture.awaitTitles("mlkitocr", "opencv", "paddleocr")
        // The home page reports leaving and returning to its plugin tab this way.
        // zh-CN: 主页以这种方式报告离开与返回插件标签.
        fixture.onMain {
            it.fragment.onAttentionSessionEnded()
            it.fragment.onAttentionSessionStarted()
        }
        fixture.awaitSelected(null)
        fixture.awaitTitles(*ALL_TITLES)
    }

    @Test
    fun anOperatedRowSurvivesItsCategoryUntilTheUserPicksTheCategoryAgain() = withCenter { fixture ->
        fixture.click(IMAGE)
        fixture.awaitTitles("mlkitocr", "opencv", "paddleocr")
        fixture.onMain { it.disable("opencv") }
        // A later snapshot moves the operated row out of the category (the index now lists it as third-party).
        // zh-CN: 之后的快照把被操作的条目移出该分类 (索引改为将其列为第三方).
        fixture.onMain {
            it.publish(it.current().map { row ->
                if (row.title == "opencv") row.copy(source = PluginIndexSource.THIRD_PARTY, isEnabled = false) else row
            })
        }
        fixture.awaitItems { rows -> rows.map { it.title } == listOf("mlkitocr", "opencv", "paddleocr") && rows[1].source == PluginIndexSource.THIRD_PARTY }
        fixture.awaitChips(null to 8, RUNTIME to 2, LIBRARY to 1, IMAGE to 2, TOOLS to 1, OTHERS to 2)
        fixture.click(IMAGE)
        fixture.awaitTitles("mlkitocr", "paddleocr")
    }

    @Test
    fun pinnedRowsAreHoistedOnlyWithinTheChosenCategory() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pinned = listOf(PREFIX + "mcp.server", PREFIX + "mlkitocr")
        try {
            withCenter { fixture ->
                fixture.onMain {
                    pinned.forEach { packageName -> PluginCenterAttentionStore.recordFreshInstall(context, packageName) }
                    // Render again with the same rows. zh-CN: 以相同的条目重新渲染.
                    it.fragment.setQuery(null)
                }
                fixture.awaitItems { rows -> rows.take(2).map { it.title }.toSet() == setOf("mcp", "mlkitocr") }
                fixture.click(IMAGE)
                fixture.awaitItems { rows ->
                    rows.map { it.title } == listOf("mlkitocr", "opencv", "paddleocr") &&
                            rows.first().attention == PluginCenterAttention.NEW_INSTALL
                }
                fixture.click(TOOLS)
                fixture.awaitItems { rows -> rows.map { it.title } == listOf("mcp") && rows.single().attention != null }
            }
        } finally {
            pinned.forEach { packageName -> PluginCenterAttentionStore.forget(context, packageName) }
        }
    }

    @Test
    fun theThirdPartyLibraryAndTheAdditionalVariantsShowNoChips() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pages = listOf(
            pageIntent(context, PluginIndexSource.THIRD_PARTY),
            pageIntent(context, PluginIndexSource.OFFICIAL, PluginVariantDisplayMode.ADDITIONAL_ONLY),
            pageIntent(context, PluginIndexSource.OFFICIAL),
        )
        val shown = pages.map { intent ->
            ActivityScenario.launch<PluginCenterActivity>(intent).use { scenario ->
                val fixture = Fixture(scenario)
                var visible = false
                fixture.onMain {
                    it.stopDiscovery()
                    visible = it.fragment.requireView().findViewById<android.view.View>(R.id.plugin_center_category_bar).isVisible
                }
                visible
            }
        }
        assertEquals(listOf(false, false, true), shown)
    }

    /**
     * Screenshots for the evidence file, with the real index: run with `-e pc_category_shots <device dir>`.
     * zh-CN: 证据文件用的截图, 使用真实索引: 以 `-e pc_category_shots <设备目录>` 运行.
     */
    @Test
    fun captureEvidenceScreenshots() {
        val dir = InstrumentationRegistry.getArguments().getString("pc_category_shots")
        assumeTrue("Only with -e pc_category_shots <dir>", !dir.isNullOrBlank())
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        // A relative directory lives in the host's external files directory, which adb can read without root.
        // zh-CN: 相对目录位于宿主的外部文件目录中, adb 无需 root 即可读取.
        val output = File(dir!!).let { if (it.isAbsolute) it else File(context.getExternalFilesDir(null), dir) }.apply { mkdirs() }
        ActivityScenario.launch<PluginCenterActivity>(pageIntent(context, PluginIndexSource.OFFICIAL)).use { scenario ->
            val fixture = Fixture(scenario)
            fixture.awaitIndexRows(minimum = 40)
            fun shot(name: String) {
                instrumentation.waitForIdleSync()
                SystemClock.sleep(600L)
                val bitmap = instrumentation.uiAutomation.takeScreenshot()
                File(output, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
            }
            shot("p4-official-all")
            fixture.click(IMAGE)
            fixture.awaitSelected(IMAGE)
            shot("p4-official-image")
            fixture.onMain { it.fragment.setQuery("ocr") }
            fixture.awaitItems { rows -> rows.isNotEmpty() && rows.all { "ocr" in it.title.lowercase() || "ocr" in it.packageName.lowercase() || "ocr" in (it.description ?: "").lowercase() } }
            shot("p4-official-image-search-ocr")
            fixture.onMain { it.fragment.setQuery(null) }
            fixture.click(LIBRARY)
            fixture.awaitSelected(LIBRARY)
            shot("p4-official-library")
            fixture.click(RUNTIME)
            fixture.awaitSelected(RUNTIME)
            shot("p4-official-runtime")
            val chips = fixture.chips()
            File(output, "p4-official-chips.txt").writeText(chips.joinToString("\n") { "${it.category?.name ?: "ALL"}\t${it.count}\t${it.isSelected}" })
            // A real rotation: the recreated page keeps the choice (D14). zh-CN: 真实旋转: 重建后的页面保留所选分类 (D14).
            scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            try {
                val rotated = awaitRecreated(scenario, fixture.fragment)
                rotated.awaitIndexRows(minimum = 1)
                rotated.awaitSelected(RUNTIME)
                shot("p4-official-runtime-landscape")
            } finally {
                scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
            }
        }
    }

    private fun awaitRecreated(scenario: ActivityScenario<PluginCenterActivity>, before: PluginCenterFragment): Fixture {
        val deadline = SystemClock.uptimeMillis() + 10_000L
        while (SystemClock.uptimeMillis() < deadline) {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            val fixture = runCatching { Fixture(scenario) }.getOrNull()
            if (fixture != null && fixture.fragment !== before && fixture.fragment.view != null) return fixture
            SystemClock.sleep(100L)
        }
        throw AssertionError("The page was not recreated")
    }

    /** The extras [PluginCenterActivity] reads (private there). zh-CN: [PluginCenterActivity] 读取的 extra (在其中为私有). */
    private fun pageIntent(
        context: Context,
        sourceScope: PluginIndexSource?,
        variantDisplayMode: PluginVariantDisplayMode = PluginVariantDisplayMode.STANDARD,
    ) = Intent(context, PluginCenterActivity::class.java).apply {
        sourceScope?.let { putExtra("extra_source_scope", it.name) }
        putExtra("extra_variant_display_mode", variantDisplayMode.name)
    }

    private fun withCenter(block: (Fixture) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sortPreferences = context.getSharedPreferences("plugin_center_sort_state", Context.MODE_PRIVATE)
        val sortKeys = listOf(
            "key_\$_plugin_center_sort_state", "key_\$_plugin_center_sort_state_secondary_TITLE_ASC",
            "key_\$_plugin_center_sort_state_ascending_TITLE_ASC", "key_\$_plugin_center_sort_state_ascending_LAST_UPDATE_DESC",
        )
        val savedSort = sortKeys.associateWith { sortPreferences.all[it] }
        val enablePreferences = context.getSharedPreferences("plugin_center_enable_state", Context.MODE_PRIVATE)
        val enableKeys = rows().map { "key_\$_enabled_plugin_\$_${it.packageName}" }
        val savedEnabled = enableKeys.associateWith { enablePreferences.all[it] as? Boolean }
        try {
            PluginSortStore.setSort(context, Sort.TITLE_ASC)
            PluginSortStore.setSecondarySort(context, Sort.TITLE_ASC, Sort.LAST_UPDATE_DESC)
            PluginSortStore.setAscending(context, Sort.TITLE_ASC, true)
            ActivityScenario.launch(PluginCenterActivity::class.java).use { scenario ->
                val fixture = Fixture(scenario)
                fixture.onMain {
                    it.stopDiscovery()
                    it.fragment.setSort(Sort.TITLE_ASC)
                    it.fragment.setFilterState(PluginFilterStore.defaultFilterState())
                    it.publish(rows())
                }
                fixture.awaitTitles(*ALL_TITLES)
                block(fixture)
            }
        } finally {
            sortPreferences.edit().apply {
                savedSort.forEach { (key, value) ->
                    when (value) {
                        is Boolean -> putBoolean(key, value)
                        is Int -> putInt(key, value)
                        else -> remove(key)
                    }
                }
            }.commit()
            enablePreferences.edit().apply {
                savedEnabled.forEach { (key, value) -> if (value == null) remove(key) else putBoolean(key, value) }
            }.commit()
        }
    }

    private class Fixture(val scenario: ActivityScenario<PluginCenterActivity>) {
        lateinit var fragment: PluginCenterFragment
        lateinit var model: PluginCenterViewModel
        val adapter: PluginCenterItemAdapter
            get() = fragment.requireView().findViewById<RecyclerView>(R.id.plugin_center_recycler_view).adapter as PluginCenterItemAdapter

        init {
            scenario.onActivity { activity ->
                activity.supportFragmentManager.executePendingTransactions()
                fragment = activity.supportFragmentManager.findFragmentById(R.id.fragment_plugin_center) as PluginCenterFragment
                model = ViewModelProvider(fragment)[PluginCenterViewModel::class.java]
            }
        }

        fun onMain(block: (Fixture) -> Unit) = scenario.onActivity { block(this) }

        fun stopDiscovery() {
            (field(model, "loadJob") as? Job)?.cancel()
        }

        fun current(): List<PluginCenterItem> = model.items.value

        @Suppress("UNCHECKED_CAST")
        fun publish(items: List<PluginCenterItem>) {
            (field(model, "_items") as MutableStateFlow<List<PluginCenterItem>>).value = items
        }

        fun disable(title: String) {
            val listener = field(adapter, "listener") as PluginCenterItemAdapter.Listener
            listener.onToggleEnable(adapter.items().first { it.title == title }, false)
        }

        fun emptyHintShown(): Boolean = fragment.requireView().findViewById<android.view.View>(R.id.plugin_center_empty_hint).isVisible

        fun chips(): List<PluginCenterCategoryChip> {
            var chips = emptyList<PluginCenterCategoryChip>()
            onMain { chips = chipsOnMain() }
            return chips
        }

        /** Chips as shown, read on the main thread. zh-CN: 当前显示的标签, 在主线程读取. */
        private fun chipsOnMain(): List<PluginCenterCategoryChip> {
            val container = fragment.requireView().findViewById<LinearLayout>(R.id.plugin_center_category_chips)
            return container.children.filter { it.isVisible }.mapNotNull { it.tag as? PluginCenterCategoryChip }.toList()
        }

        fun click(category: PluginInstallWizardCategory?) {
            onMain {
                val container = fragment.requireView().findViewById<LinearLayout>(R.id.plugin_center_category_chips)
                val chip = container.children.firstOrNull { view ->
                    view.isVisible && (view.tag as? PluginCenterCategoryChip)?.category == category
                } ?: throw AssertionError("No chip for $category in ${chipsOnMain()}")
                assertTrue(chip.performClick())
            }
        }

        fun awaitChips(vararg expected: Pair<PluginInstallWizardCategory?, Int>) {
            awaitCondition({ "Unexpected chips: ${chips()}" }) { chipsOnMain().map { it.category to it.count } == expected.toList() }
        }

        fun awaitSelected(category: PluginInstallWizardCategory?) {
            awaitCondition({ "Unexpected selection: ${chips()}" }) { chipsOnMain().singleOrNull { it.isSelected }?.category == category }
        }

        fun awaitTitles(vararg expected: String) {
            awaitItems { rows -> rows.map { it.title } == expected.toList() }
        }

        fun awaitIndexRows(minimum: Int) {
            awaitCondition({ "The official index did not load" }, timeoutMs = 60_000L) { model.indexLoaded.value && adapter.items().size >= minimum }
        }

        fun awaitItems(matches: (List<PluginCenterItem>) -> Boolean) {
            var actual = emptyList<PluginCenterItem>()
            awaitCondition({ "Unexpected rows: ${actual.map { it.title to it.source }}" }) {
                actual = adapter.items()
                matches(actual)
            }
        }

        /** Polls [condition] on the main thread. zh-CN: 在主线程轮询 [condition]. */
        private fun awaitCondition(message: () -> String, timeoutMs: Long = 10_000L, condition: () -> Boolean) {
            val deadline = SystemClock.uptimeMillis() + timeoutMs
            do {
                var met = false
                onMain { met = condition() }
                if (met) return
                SystemClock.sleep(50L)
            } while (SystemClock.uptimeMillis() < deadline)
            var met = false
            onMain { met = condition() }
            assertTrue(message(), met)
        }

        private fun field(owner: Any, name: String): Any? = owner.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(owner)
    }

    private companion object {

        const val PREFIX = "io.github.supermonster003.autojs6.plugin."

        /** Titles in title order. zh-CN: 按标题排序的标题. */
        val ALL_TITLES = arrayOf("javalibs", "lua", "mcp", "mlkitocr", "nodejs", "opencv", "paddleocr", "thirdparty")

        fun rows() = listOf(
            row("mcp", PREFIX + "mcp.server"), // TOOLS
            row("opencv", PREFIX + "opencv"), // IMAGE
            row("nodejs", PREFIX + "nodejs"), // RUNTIME
            row("mlkitocr", PREFIX + "mlkitocr"), // IMAGE
            row("thirdparty", "org.autojs.autojs6.test.category.thirdparty", PluginIndexSource.THIRD_PARTY), // OTHERS
            row("lua", PREFIX + "lua.runtime"), // RUNTIME
            row("paddleocr", PREFIX + "paddleocr.v5"), // IMAGE
            row("javalibs", PREFIX + "java.libraries"), // LIBRARY (Q31 B)
        )

        private fun row(title: String, packageName: String, source: PluginIndexSource = PluginIndexSource.OFFICIAL) = PluginCenterItem(
            title = title, packageName = packageName, versionName = "1.0", isInstalled = true, isEnabled = true,
            lastUpdateTime = 100, source = source,
        )

    }

}
