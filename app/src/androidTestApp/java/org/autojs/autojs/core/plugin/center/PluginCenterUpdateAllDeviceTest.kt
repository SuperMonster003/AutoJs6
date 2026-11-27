package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.text.format.Formatter
import android.view.MenuItem
import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import org.autojs.autojs.core.plugin.center.update.PluginUpdateAllDialog
import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * "Update all" of Plugin Center (plugin-center P5.3, D8, D15) on the real Activity and Fragment, with list snapshots
 * published directly to the list model (no index download, no installed plugin changes): the banner and the menu item show
 * the same count, nothing to update hides the banner and disables the menu item, and both open the same checklist, which
 * ticks the updates that fit (a plugin that is off included, marked) and keeps the one that may not fit apart, unticked.
 *
 * zh-CN: 插件中心 "全部更新" (plugin-center P5.3, D8, D15) 在真实 Activity 与 Fragment 上的测试, 列表快照直接发布到列表模型 (不下载索引, 不改变已安装的插件):
 * 横幅与菜单项显示相同的数量, 没有可更新的插件时横幅隐藏且菜单项禁用, 两者打开同一个清单; 清单勾选适用本机的更新 (包括已关闭的插件, 并标出),
 * 可能不适用的更新单独列出且不勾选.
 */
@RunWith(AndroidJUnit4::class)
class PluginCenterUpdateAllDeviceTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun theBannerAndTheMenuItemShowTheSameCount() = withCenter(rows()) { fixture ->
        fixture.awaitCounts(3)
        fixture.onMain { assertEquals(bannerText(3, 7_000_000L), it.bannerText()) }
    }

    @Test
    fun withoutUpdatesTheBannerIsHiddenAndTheMenuItemDisabled() = withCenter(rows().map { it.withoutUpdate() }) { fixture ->
        fixture.awaitCounts(0)
        fixture.onMain { it.publish(rows()) }
        fixture.awaitCounts(3)
        fixture.onMain { it.publish(rows().map { row -> row.withoutUpdate() }) }
        fixture.awaitCounts(0)
    }

    // The "check for updates" switch of the test plugins is a stored setting: an apply() still pending when the
    // instrumentation process ends is lost, which left alpha switched off for the next run of the class (P8.5, appendix B).
    // Each test starts and ends with the switches of the fixture removed, written at once.
    // zh-CN: 测试插件的 "检查更新" 开关是已保存的设置: 仪器进程结束时尚未落盘的 apply() 会丢失, 曾使 alpha 在下一次运行整类时保持关闭
    // (P8.5, 附录 B). 每个用例开始与结束时都同步删除测试插件的开关.
    @Before
    @After
    fun removeTheUpdateChecksOfTheFixture() {
        rows().forEach { PluginCenterKeys.UPDATE_CHECK.key(it.packageName).remove(commit = true) }
    }

    @Test
    fun aSearchDoesNotChangeTheCountButASwitchedOffUpdateCheckDoes() {
        val packageName = PREFIX + "alpha"
        try {
            withCenter(rows()) { fixture ->
                fixture.awaitCounts(3)
                fixture.onMain { it.fragment.setQuery("delta") }
                fixture.awaitCounts(3)
                fixture.onMain {
                    PluginUpdateCheckStore.setEnabled(packageName, false)
                    it.fragment.setQuery(null)
                }
                fixture.awaitCounts(2)
            }
        } finally {
            PluginCenterKeys.UPDATE_CHECK.key(packageName).remove(commit = true)
        }
    }

    @Test
    fun theBannerAndTheMenuItemOpenTheSameChecklist() = withCenter(rows()) { fixture ->
        fixture.awaitCounts(3)
        fixture.onMain { assertTrue(it.bannerButton().performClick()) }
        var shown = fixture.awaitChecklist().shown()
        assertEquals(listOf("alpha", "bravo", "charlie"), shown.rows.map { it.packageName.removePrefix(PREFIX) })
        assertEquals(listOf(true, true, false), shown.rows.map { it.ticked })
        assertEquals("The group that may not fit starts collapsed", listOf(true, true, false), shown.rows.map { it.shown })
        val off = context.getString(R.string.text_plugin_update_all_switched_off)
        assertTrue("The plugin that is off is marked: ${shown.rows[1].versions}", shown.rows[1].versions.endsWith(off))
        assertFalse(shown.rows[0].versions.contains(off))
        assertEquals("1.0 -> 2.0  $off", shown.rows[1].versions)
        assertTrue("The note that it stays off shows (D15)", shown.stayOffNoteShown)
        assertEquals(selectedText(2, 3_000_000L), shown.total.toString())
        assertEquals(updateText(2), shown.positive.toString().lowercase())
        assertTrue(shown.positiveEnabled)
        assertNull("No remembered ABI fell back: no summary (feedback-680 P31.7)", shown.abiFallbackSummary)
        assertEquals(listOf(null, null), listOf("alpha", "bravo").map { shown.reasons[PREFIX + it] })

        fixture.onMain { assertTrue(it.checklist()!!.tap(PREFIX + "bravo")) }
        shown = fixture.checklistShown()
        assertFalse(shown.stayOffNoteShown)
        assertEquals(updateText(1), shown.positive.toString().lowercase())
        fixture.onMain {
            val checklist = it.checklist()!!
            assertTrue(checklist.tapIncompatibleGroup())
            assertTrue(checklist.tap(PREFIX + "charlie"))
            assertTrue(checklist.tap(PREFIX + "alpha"))
        }
        shown = fixture.checklistShown()
        assertEquals(listOf(true, true, true), shown.rows.map { it.shown })
        assertEquals(listOf(false, false, true), shown.rows.map { it.ticked })
        assertEquals(selectedText(1, 4_000_000L), shown.total.toString())
        fixture.onMain {
            it.checklist()!!.apply {
                tap(PREFIX + "charlie")
            }
        }
        shown = fixture.checklistShown()
        assertEquals("Nothing ticked: no update to start", updateText(0), shown.positive.toString().lowercase())
        assertFalse(shown.positiveEnabled)
        fixture.onMain { it.checklist()!!.dismiss() }

        // The menu item opens the same checklist. zh-CN: 菜单项打开同一个清单.
        fixture.onMain { assertTrue(it.activity.onOptionsItemSelected(it.menuItem()!!)) }
        shown = fixture.awaitChecklist().shown()
        assertEquals(listOf("alpha", "bravo", "charlie"), shown.rows.map { it.packageName.removePrefix(PREFIX) })
        assertEquals(listOf(true, true, false), shown.rows.map { it.ticked })
        fixture.onMain { it.checklist()!!.dismiss() }
    }

    @Test
    fun theFallbacksOfRememberedAbisAreSummedUpAtTheTopAndKeptOnTheirRows() {
        // feedback-680 P31.7 (Q179 = C): "alpha" and "charlie" (the group that may not fit) have no package of their remembered
        // ABI in the update; the summary lists both, the rows keep their own notice, "bravo" has neither.
        // zh-CN: feedback-680 P31.7 (Q179 = C): "alpha" 与 "charlie" (可能不适用的组) 的更新中没有记住的 ABI 的安装包; 汇总列出两者,
        // 各行保留自己的说明, "bravo" 两者都没有.
        val items = rows().map { item ->
            if (item.title in setOf("alpha", "charlie")) item.copy(abiChoiceRelease = fallbackOf(item)) else item
        }
        withCenter(items) { fixture ->
            fixture.awaitCounts(3)
            fixture.onMain { assertTrue(it.bannerButton().performClick()) }
            val shown = fixture.awaitChecklist().shown()
            assertEquals(context.getString(R.string.text_plugin_update_all_abi_fallback_summary, "alpha, charlie"), shown.abiFallbackSummary.toString())
            val alpha = items.first { it.title == "alpha" }
            val charlie = items.first { it.title == "charlie" }
            val notice = { item: PluginCenterItem -> PluginAbiChooserDialog.fallbackNotice(context, item.abiChoiceRelease!!)!! }
            assertTrue("The notice names the missing ABI: ${notice(alpha)}", notice(alpha).contains(MISSING_ABI))
            assertEquals(notice(alpha), shown.reasons[alpha.packageName].toString())
            val charlieReason = shown.reasons[charlie.packageName].toString()
            assertTrue("The row that may not fit keeps both lines: $charlieReason", charlieReason.endsWith('\n' + notice(charlie)))
            assertTrue(charlieReason.startsWith(context.getString(R.string.text_plugin_update_all_reason_abi)))
            assertNull(shown.reasons[PREFIX + "bravo"])
            // The summary only informs: the ticks are those of every checklist. zh-CN: 汇总只作说明: 勾选与平常的清单相同.
            assertEquals(listOf(true, true, false), shown.rows.map { it.ticked })
            fixture.onMain { it.checklist()!!.dismiss() }
        }
    }

    private fun bannerText(count: Int, bytes: Long) =
        context.resources.getQuantityString(R.plurals.text_plugin_update_all_banner, count, count, Formatter.formatShortFileSize(context, bytes))

    private fun selectedText(count: Int, bytes: Long) =
        context.getString(R.string.text_plugin_update_all_selected, count, Formatter.formatShortFileSize(context, bytes))

    private fun updateText(count: Int) = context.getString(R.string.text_plugin_update_all_update_with_count, count).lowercase()

    private fun withCenter(items: List<PluginCenterItem>, block: (Fixture) -> Unit) {
        val enablePreferences = context.getSharedPreferences("plugin_center_enable_state", Context.MODE_PRIVATE)
        val enableKeys = rows().map { "key_\$_enabled_plugin_\$_${it.packageName}" }
        val savedEnabled = enableKeys.associateWith { enablePreferences.all[it] as? Boolean }
        try {
            ActivityScenario.launch(PluginCenterActivity::class.java).use { scenario ->
                val fixture = Fixture(scenario)
                fixture.onMain {
                    it.stopDiscovery()
                    it.fragment.setFilterState(PluginFilterStore.defaultFilterState())
                    it.publish(items)
                }
                block(fixture)
            }
        } finally {
            enablePreferences.edit().apply {
                savedEnabled.forEach { (key, value) -> if (value == null) remove(key) else putBoolean(key, value) }
            }.commit()
        }
    }

    private class Fixture(val scenario: ActivityScenario<PluginCenterActivity>) {
        lateinit var activity: PluginCenterActivity
        lateinit var fragment: PluginCenterFragment
        lateinit var model: PluginCenterViewModel

        init {
            scenario.onActivity { activity ->
                activity.supportFragmentManager.executePendingTransactions()
                this.activity = activity
                fragment = activity.supportFragmentManager.findFragmentById(R.id.fragment_plugin_center) as PluginCenterFragment
                model = ViewModelProvider(fragment)[PluginCenterViewModel::class.java]
            }
        }

        fun onMain(block: (Fixture) -> Unit) = scenario.onActivity { block(this) }

        fun stopDiscovery() {
            (field(model, "loadJob") as? Job)?.cancel()
        }

        @Suppress("UNCHECKED_CAST")
        fun publish(items: List<PluginCenterItem>) {
            (field(model, "_items") as MutableStateFlow<List<PluginCenterItem>>).value = items
        }

        /** The banner, or null while it was never inflated. zh-CN: 横幅; 从未展开时为 null. */
        fun banner(): View? = fragment.requireView().findViewById(R.id.plugin_center_update_all_banner)

        fun bannerShown(): Boolean = banner()?.isVisible == true

        fun bannerText(): String = banner()!!.findViewById<TextView>(R.id.plugin_center_update_all_banner_text).text.toString()

        fun bannerButton(): View = banner()!!.findViewById(R.id.plugin_center_update_all_banner_button)

        fun menuItem(): MenuItem? = field(activity, "updateAllMenuItem") as? MenuItem

        fun checklist(): PluginUpdateAllDialog? = field(fragment, "updateAllChecklist") as? PluginUpdateAllDialog

        /** The banner shows [count] (hidden for 0), the menu item says the same and is enabled only with updates. */
        fun awaitCounts(count: Int) {
            val expectedTitle = activity.getString(R.string.text_plugin_update_all_with_count, count)
            awaitCondition({
                "Expected $count: fragment ${fragment.updatableCount}, banner shown ${bannerShown()}, " +
                        "menu ${menuItem()?.title} enabled ${menuItem()?.isEnabled}"
            }) {
                val item = menuItem()
                fragment.updatableCount == count && bannerShown() == (count > 0) &&
                        item != null && item.isVisible && item.title.toString() == expectedTitle && item.isEnabled == (count > 0)
            }
        }

        fun awaitChecklist(): PluginUpdateAllDialog {
            awaitCondition({ "The checklist did not open" }) { checklist()?.isShowing == true }
            return checklist()!!
        }

        fun checklistShown(): PluginUpdateAllDialog.Shown {
            var shown: PluginUpdateAllDialog.Shown? = null
            onMain { shown = checklist()!!.shown() }
            return shown!!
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
            var text = ""
            onMain {
                met = condition()
                text = message()
            }
            assertTrue(text, met)
        }

        private fun field(owner: Any, name: String): Any? = owner.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(owner)
    }

    private companion object {

        const val PREFIX = "org.autojs.autojs6.test.updateall."

        /** An ABI the device does not have, so the update of "charlie" may not fit. zh-CN: 本机没有的 ABI, 使 "charlie" 的更新可能不适用. */
        val foreignAbi: String = listOf("arm64-v8a", "x86_64", "armeabi-v7a", "x86").first { it !in Build.SUPPORTED_ABIS }

        fun rows() = listOf(
            updatable("alpha", 1_000_000L),
            updatable("bravo", 2_000_000L, enabled = false),
            updatable("charlie", 4_000_000L, abis = listOf(foreignAbi)),
            installed("delta"),
            PluginCenterItem(title = "echo", packageName = PREFIX + "echo", versionName = "1.0", isInstalled = false, lastUpdateTime = 100),
        )

        private fun installed(name: String) = PluginCenterItem(
            title = name, packageName = PREFIX + name, versionName = "1.0", versionCode = 10L, isInstalled = true, isEnabled = true,
            lastUpdateTime = 100, source = PluginIndexSource.OFFICIAL,
        )

        private fun updatable(name: String, size: Long, enabled: Boolean = true, abis: List<String>? = null) = installed(name).copy(
            isEnabled = enabled, supportedAbis = abis,
            updatableVersionName = "2.0", updatableVersionCode = 20L, updatableApkUrl = "https://example.com/$name-2.0.apk",
            updatableApkSha256 = "a".repeat(64), updatableApkSizeBytes = size,
        )

        /** An ABI the update has no package of. zh-CN: 更新中没有其安装包的 ABI. */
        const val MISSING_ABI = "x86"

        /**
         * The update of [item] as the ABI selector sees it, its remembered [MISSING_ABI] fallen back (Q176).
         * zh-CN: 选择器眼中 [item] 的更新, 记住的 [MISSING_ABI] 已回落 (Q176).
         */
        fun fallbackOf(item: PluginCenterItem) = PluginIndexRelease(
            versionName = item.updatableVersionName!!, versionCode = item.updatableVersionCode!!, apkUrl = item.updatableApkUrl,
            apkSha256 = item.updatableApkSha256, apkSizeBytes = item.updatableApkSizeBytes, abiChoiceMissing = MISSING_ABI,
        )

        fun PluginCenterItem.withoutUpdate() = copy(
            updatableVersionName = null, updatableVersionCode = null, updatableApkUrl = null, updatableApkSha256 = null, updatableApkSizeBytes = null,
        )
    }
}
