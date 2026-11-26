package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.graphics.Rect
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import org.autojs.autojs.core.pref.Pref
import org.autojs.autojs.core.plugin.center.PluginCenterFragment.Sort
import org.autojs.autojs.theme.preference.ThemeColorSwitchPreference
import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Exercises the real Fragment collector, row action and adapter without changing installed plugins; and, in the real
 * list, the two cells of the rows (plugin-center P8.1, P8.4, P8.5): "More" and the main action cell are at the same place
 * in every kind of row, and "More" shows the items that apply and runs them through the page.
 * zh-CN: 在不改动已安装插件的前提下验证真实的 Fragment 收集器, 行操作与适配器; 并在真实列表中验证行的两格 (plugin-center P8.1, P8.4, P8.5):
 * "更多" 与主操作格在每一种行中位置相同, "更多" 只显示适用的项并经由页面执行.
 */
@RunWith(AndroidJUnit4::class)
class PluginCenterActionPositionDeviceTest {

    @Test
    fun disablingKeepsTheRowWhileAutomaticSnapshotsUpdateAndSortOtherRows() = withCenter { fixture ->
        fixture.onMain { it.disableFirst() }
        fixture.awaitOrder("first", "second", "third")
        fixture.onMain {
            assertFalse(it.adapter.items().first().isEnabled)
            it.publish(it.current().map { row ->
                if (row.title == "third") row.copy(lastUpdateTime = 400, description = "automatic update") else row
            })
        }
        fixture.awaitOrder("first", "third", "second")
        fixture.onMain {
            assertEquals("automatic update", it.adapter.items()[1].description)
            it.fragment.setSort(Sort.STATUS)
        }
        fixture.awaitOrder("third", "second", "first")
    }

    @Test
    fun returningFromAnExternalActivityStillRefreshesWithoutLosingTheActionPosition() = withCenter { fixture ->
        fixture.onMain { it.disableFirst() }
        fixture.awaitOrder("first", "second", "third")
        var generation = 0L
        var snapshot = emptyList<PluginCenterItem>()
        fixture.onMain {
            generation = it.generation()
            snapshot = it.current()
        }
        fixture.scenario.moveToState(Lifecycle.State.CREATED)
        fixture.scenario.moveToState(Lifecycle.State.RESUMED)
        fixture.onMain {
            assertTrue("Returning must still trigger discovery", it.generation() > generation)
            it.stopDiscovery()
            it.publish(snapshot.map { row -> row.copy(description = "fresh after return") })
        }
        fixture.awaitOrder("first", "second", "third")
        fixture.awaitItems { rows -> rows.firstOrNull()?.description == "fresh after return" }
        fixture.onMain { assertEquals("fresh after return", it.adapter.items().first().description) }
    }

    @Test
    fun returningFromPluginSettingsRetainsPositionAndRefreshesChangedState() = withCenter { fixture ->
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val monitor = instrumentation.addMonitor(PluginSettingsActivity::class.java.name, null, false)
        val updateCheckKey = "key_\$_plugin_update_check_\$_${PACKAGE_PREFIX}first"
        val savedUpdateCheck = Pref.get().all[updateCheckKey] as? Boolean
        var settings: PluginSettingsActivity? = null
        try {
            var generation = 0L
            var snapshot = emptyList<PluginCenterItem>()
            fixture.onMain {
                generation = it.generation()
                snapshot = it.current()
                it.openFirstSettings()
            }
            val opened = instrumentation.waitForMonitorWithTimeout(monitor, 10_000) as? PluginSettingsActivity
                ?: throw AssertionError("Plugin settings did not open")
            settings = opened
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals("${PACKAGE_PREFIX}first", opened.intent.getStringExtra(PluginSettingsActivity.EXTRA_PACKAGE_NAME))
                opened.supportFragmentManager.executePendingTransactions()
                val settingsFragment = opened.supportFragmentManager.findFragmentById(R.id.fragment_plugin_settings) as PluginSettingsFragment
                val autoCheck = requireNotNull(settingsFragment.findPreference<ThemeColorSwitchPreference>("plugin_auto_check_updates"))
                assertTrue(autoCheck.callChangeListener(false))
                assertFalse(PluginUpdateCheckStore.isEnabled("${PACKAGE_PREFIX}first"))
                opened.finish()
            }
            instrumentation.waitForIdleSync()
            val refreshDeadline = SystemClock.uptimeMillis() + 5_000L
            var refreshed = false
            do {
                fixture.onMain { refreshed = it.generation() > generation }
                if (!refreshed) SystemClock.sleep(50L)
            } while (!refreshed && SystemClock.uptimeMillis() < refreshDeadline)
            assertTrue("Returning from settings must still trigger discovery", refreshed)
            fixture.onMain {
                it.stopDiscovery()
                // A fresh discovery may also change enablement or metadata after settings were edited.
                // zh-CN: 修改设置后的重新发现也可能更新启用状态或元数据.
                it.publish(snapshot.map { row ->
                    if (row.title == "first") row.copy(isEnabled = false, description = "refreshed after settings") else row
                })
            }
            fixture.awaitItems { rows -> rows.firstOrNull()?.description == "refreshed after settings" }
            fixture.awaitOrder("first", "second", "third")
            fixture.onMain {
                assertFalse(it.adapter.items().first().isEnabled)
                it.fragment.setSort(Sort.STATUS)
            }
            fixture.awaitOrder("second", "third", "first")
        } finally {
            instrumentation.runOnMainSync { settings?.takeUnless { it.isFinishing || it.isDestroyed }?.finish() }
            instrumentation.removeMonitor(monitor)
            Pref.get().edit().apply {
                if (savedUpdateCheck == null) remove(updateCheckKey) else putBoolean(updateCheckKey, savedUpdateCheck)
            }.commit()
        }
    }

    @Test
    fun anOperatedRowSurvivesItsStateFilterUntilTheUserAppliesTheFilterAgain() = withCenter { fixture ->
        val enabledOnly = PluginFilterStore.FilterState(enabledState = PluginFilterStore.EnabledState.ENABLED)
        fixture.onMain {
            it.fragment.setFilterState(enabledOnly)
            it.disableFirst()
        }
        fixture.awaitOrder("first", "second", "third")
        fixture.onMain {
            it.publish(it.current().map { row -> if (row.title == "second") row.copy(isEnabled = false) else row })
        }
        fixture.awaitOrder("first", "third")
        fixture.onMain { it.fragment.setFilterState(enabledOnly) }
        fixture.awaitOrder("third")
    }

    @Test
    fun everyKindOfRowKeepsTheTwoCellsInPlaceAndMoreShowsWhatApplies() = withCenter { fixture ->
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val updatable = item("second", 200).copy(
            updatableVersionName = "1.1", updatableVersionCode = 2L, updatableApkUrl = "https://example.com/second.apk",
            updatableApkSha256 = "e".repeat(64), settings = PluginCenterItemSettings(),
        )
        val notInstalled = item("third", 100).copy(
            isInstalled = false, isEnabled = false, installableApkUrl = "https://example.com/third.apk", installableApkSha256 = "f".repeat(64),
        )
        fixture.onMain { it.publish(listOf(item("first", 300), updatable, notInstalled)) }
        fixture.awaitItems { rows -> rows.size == 3 && rows.any { !it.isInstalled } && rows.any { it.isUpdatable } }
        instrumentation.waitForIdleSync()
        val expected = mapOf(
            "first" to listOf(R.id.action_plugin_center_item_details, R.id.action_plugin_center_item_uninstall),
            // An update is the second item, between Settings and Details (appendix A Q92, T49). zh-CN: 更新是第二项, 在设置与详情之间 (附录 A Q92, T49).
            "second" to listOf(
                R.id.action_plugin_center_item_settings, R.id.action_plugin_center_item_update,
                R.id.action_plugin_center_item_details, R.id.action_plugin_center_item_uninstall,
            ),
            "third" to listOf(R.id.action_plugin_center_item_details),
        )
        fixture.onMain {
            val list = it.list
            assertEquals("The three rows are laid out", 3, list.childCount)
            val cells = (0 until list.childCount).associate { index ->
                val row = list.getChildAt(index)
                val holder = list.getChildViewHolder(row) as PluginCenterItemViewHolder
                val title = it.adapter.items()[holder.bindingAdapterPosition].title
                // In the coordinates of the row: rows in other columns of the grid sit elsewhere (docs/multi-column/ROADMAP.md P4.1).
                // zh-CN: 使用行内坐标: 网格中其他列的行位于别处 (docs/multi-column/ROADMAP.md P4.1).
                fun rect(id: Int): Rect = row.findViewById<View>(id).let { child ->
                    Rect(0, 0, child.width, child.height).also { r -> (row as ViewGroup).offsetDescendantRectToMyCoords(child, r) }
                }
                assertTrue("$title: More shows", row.findViewById<View>(R.id.more).isShown)
                // The menu of the row, as shown on the screen. zh-CN: 行的菜单, 与屏幕上显示的一致.
                assertTrue(row.findViewById<View>(R.id.more).performClick())
                val menu = requireNotNull(holder.shownMoreMenu) { "$title: the menu shows" }.menu
                assertEquals(title, expected.getValue(title), (0 until menu.size()).map { i -> menu.getItem(i).itemId })
                holder.shownMoreMenu?.dismiss()
                title to Triple(rect(R.id.more).left, rect(R.id.more).right, rect(R.id.primary_action).centerX())
            }
            assertEquals("More and the main action cell are at the same x in every row: $cells", 1, cells.values.toSet().size)
            assertEquals("The action row is gone", 0, it.fragment.resources.getIdentifier("ll_actions", "id", it.fragment.requireContext().packageName))
        }

        // "Settings" in More opens the settings page of that plugin. zh-CN: "更多" 中的 "设置" 打开该插件的设置页.
        val monitor = instrumentation.addMonitor(PluginSettingsActivity::class.java.name, null, false)
        try {
            fixture.onMain {
                val list = it.list
                val row = (0 until list.childCount).map { i -> list.getChildAt(i) }.first { row ->
                    it.adapter.items()[(list.getChildViewHolder(row)).bindingAdapterPosition].title == "second"
                }
                val holder = list.getChildViewHolder(row) as PluginCenterItemViewHolder
                row.findViewById<View>(R.id.more).performClick()
                assertTrue(requireNotNull(holder.shownMoreMenu).menu.performIdentifierAction(R.id.action_plugin_center_item_settings, 0))
            }
            val opened = instrumentation.waitForMonitorWithTimeout(monitor, 10_000) as? PluginSettingsActivity
                ?: throw AssertionError("Plugin settings did not open from More")
            instrumentation.runOnMainSync {
                assertEquals("${PACKAGE_PREFIX}second", opened.intent.getStringExtra(PluginSettingsActivity.EXTRA_PACKAGE_NAME))
                opened.finish()
            }
            instrumentation.waitForIdleSync()
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    private fun withCenter(block: (Fixture) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sortPreferences = context.getSharedPreferences("plugin_center_sort_state", Context.MODE_PRIVATE)
        val keys = listOf(
            "key_\$_plugin_center_sort_state", "key_\$_plugin_center_sort_state_secondary_STATUS",
            "key_\$_plugin_center_sort_state_ascending_STATUS", "key_\$_plugin_center_sort_state_ascending_LAST_UPDATE_DESC",
        )
        val saved = keys.associateWith { sortPreferences.all[it] }
        val enablePreferences = context.getSharedPreferences("plugin_center_enable_state", Context.MODE_PRIVATE)
        val enableKey = "key_\$_enabled_plugin_\$_${PACKAGE_PREFIX}first"
        val savedEnabled = enablePreferences.all[enableKey] as? Boolean
        try {
            PluginSortStore.setSort(context, Sort.STATUS)
            PluginSortStore.setSecondarySort(context, Sort.STATUS, Sort.LAST_UPDATE_DESC)
            PluginSortStore.setAscending(context, Sort.STATUS, true)
            PluginSortStore.setAscending(context, Sort.LAST_UPDATE_DESC, false)
            ActivityScenario.launch(PluginCenterActivity::class.java).use { scenario ->
                val fixture = Fixture(scenario)
                fixture.onMain {
                    it.stopDiscovery()
                    it.fragment.setSort(Sort.STATUS)
                    it.fragment.setFilterState(PluginFilterStore.defaultFilterState())
                    it.publish(listOf(item("first", 300), item("second", 200), item("third", 100)))
                }
                fixture.awaitOrder("first", "second", "third")
                block(fixture)
            }
        } finally {
            sortPreferences.edit().apply {
                saved.forEach { (key, value) ->
                    when (value) {
                        is Boolean -> putBoolean(key, value)
                        is Int -> putInt(key, value)
                        else -> remove(key)
                    }
                }
            }.commit()
            enablePreferences.edit().apply {
                if (savedEnabled == null) remove(enableKey) else putBoolean(enableKey, savedEnabled)
            }.commit()
        }
    }

    private class Fixture(val scenario: ActivityScenario<PluginCenterActivity>) {
        lateinit var fragment: PluginCenterFragment
        lateinit var model: PluginCenterViewModel
        val list: RecyclerView
            get() = fragment.requireView().findViewById(R.id.plugin_center_recycler_view)
        val adapter: PluginCenterItemAdapter
            get() = list.adapter as PluginCenterItemAdapter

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

        fun generation(): Long = field(model, "loadGeneration") as Long
        fun current(): List<PluginCenterItem> = model.items.value

        @Suppress("UNCHECKED_CAST")
        fun publish(items: List<PluginCenterItem>) {
            (field(model, "_items") as MutableStateFlow<List<PluginCenterItem>>).value = items
        }

        fun disableFirst() {
            val listener = field(adapter, "listener") as PluginCenterItemAdapter.Listener
            listener.onToggleEnable(adapter.items().first { it.title == "first" }, false)
        }

        fun openFirstSettings() {
            val listener = field(adapter, "listener") as PluginCenterItemAdapter.Listener
            listener.onSettings(adapter.items().first { it.title == "first" })
        }

        fun awaitOrder(vararg expected: String) {
            awaitItems { rows -> rows.map { it.title } == expected.toList() }
        }

        fun awaitItems(matches: (List<PluginCenterItem>) -> Boolean) {
            val deadline = SystemClock.uptimeMillis() + 10_000L
            var actual = emptyList<PluginCenterItem>()
            do {
                onMain { actual = adapter.items() }
                if (matches(actual)) return
                SystemClock.sleep(50L)
            } while (SystemClock.uptimeMillis() < deadline)
            assertTrue("Unexpected rows: ${actual.map { it.title to it.description }}", matches(actual))
        }

        private fun field(owner: Any, name: String): Any? = owner.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(owner)
    }

    private fun item(name: String, updated: Long) = PluginCenterItem(
        title = name, packageName = "$PACKAGE_PREFIX$name", versionName = "1.0",
        isInstalled = true, isEnabled = true, lastUpdateTime = updated,
    )

    private companion object {
        const val PACKAGE_PREFIX = "org.autojs.autojs6.test.position."
    }
}
