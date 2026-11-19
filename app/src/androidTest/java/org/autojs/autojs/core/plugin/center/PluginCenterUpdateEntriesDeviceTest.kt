package org.autojs.autojs.core.plugin.center

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import org.autojs.autojs.core.plugin.center.PluginCenterRowSheets.FakeDownloads
import org.autojs.autojs.core.plugin.center.PluginCenterRowSheets.Look
import org.autojs.autojs.core.plugin.center.PluginCenterRowSheets.RecordingListener
import org.autojs.autojs.core.plugin.center.download.PluginDownloadFailure
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState
import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.PluginCenterRecyclerViewItemBinding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The update entries of a Plugin Center row and the "Update" button that shows only where it fits (docs/plugin-center/
 * ROADMAP.md appendix A Q92, T49): the button is left out unless it fits beside the whole new version text; while an
 * installed plugin has an update, the two version lines, the "Updatable" badge (with a 32dp touch height, not in a narrow
 * cell) and the item of "More" between Settings and Details run the button's callback with its name in each download state,
 * and none of them can be tapped while the update installs. A narrow cell moves its main action into "More" and colors its
 * title instead of the badges. One case holds the real Plugin Center on screen for the screenshots of the evidence.
 *
 * zh-CN: 插件中心列表行的更新入口与只在放得下时显示的 "更新" 按钮 (docs/plugin-center/ROADMAP.md 附录 A Q92, T49): 按钮只在完整的新版本
 * 文字之后放得下时显示; 已安装插件有更新时, 版本两行, "可更新" 提示 (可点高度 32dp, 窄单元格中没有) 与 "更多" 中设置与详情之间的项在各下载状态下
 * 以按钮的名称执行其回调, 安装进行中都不可点. 窄单元格把主操作移入 "更多", 以标题颜色代替提示文字. 另有一个用例把真实的插件中心保持在屏幕上,
 * 供取证截图.
 *
 * Created by Claude (Opus 5.5) on Nov 18, 2026.
 */
@RunWith(AndroidJUnit4::class)
class PluginCenterUpdateEntriesDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val density = context.resources.displayMetrics.density

    private fun px(dp: Int) = (dp * density).roundToInt()

    private fun string(id: Int) = context.getString(id)

    @Test
    fun theUpdateButtonShowsOnlyBesideTheWholeNewVersion() {
        val report = StringBuilder()
        instrumentation.runOnMainSync {
            listOf(Locale.SIMPLIFIED_CHINESE to "zh", Locale.US to "en").forEach { (locale, tag) ->
                val looked = PluginCenterRowSheets.themed(context, Look(locale = locale))
                val dated = PluginCenterRowSheets.installedFull("fit-dated")
                val short = dated.copy(packageName = "org.example.p8.fit-short", updatableVersionDate = null, updatableVersionCode = 2L, updatableVersionName = "1.6")
                val shown = mutableSetOf<Boolean>()
                listOf(dated, short).forEach { item ->
                    listOf(180, 300, 360, 393, 457, 600).forEach { widthDp ->
                        val holder = PluginCenterRowSheets.holder(looked, FakeDownloads())
                        holder.bind(item)
                        val row = holder.itemView
                        PluginCenterRowSheets.layout(row, (widthDp * looked.resources.displayMetrics.density).toInt())
                        val line = row.findViewById<PluginCenterUpdateLine>(R.id.update_line)
                        val text = row.findViewById<TextView>(R.id.version_info_for_update)
                        val button = row.findViewById<TextView>(R.id.btn_update)
                        val label = "$tag ${widthDp}dp ${item.updatableVersionSummary}"
                        val gap = (text.layoutParams as ViewGroup.MarginLayoutParams).marginEnd
                        val whole = kotlin.math.ceil(text.paint.measureText(text.text.toString())).toInt() + text.paddingLeft + text.paddingRight
                        // A narrow cell shows no "Update" button at all (T104). zh-CN: 窄单元格完全不显示 "更新" 按钮 (T104).
                        val fits = !holder.isNarrow && whole + gap + button.measuredWidth <= line.width - line.paddingLeft - line.paddingRight
                        report.append("$label: line ${line.width} px, text $whole px, button ${button.measuredWidth} px, shown ${line.buttonFits}\n")
                        assertEquals("$label: the button shows exactly when it fits", fits, line.buttonFits)
                        assertEquals("$label: visibility", line.buttonFits, button.visibility == View.VISIBLE)
                        shown += line.buttonFits
                        if (line.buttonFits) {
                            assertEquals("$label: the version text is whole beside the button", 0, text.layout?.getEllipsisCount(0) ?: 0)
                            assertTrue("$label: on the same line", button.left >= text.right && button.top >= 0 && button.bottom <= line.height)
                        }
                        assertTrue("$label: one line, no wrap (${line.height} px)", line.height <= maxOf(text.height, button.height))
                        holder.recycle()
                    }
                }
                assertEquals("$tag: some widths show the button, some leave it out: $report", setOf(true, false), shown)
            }
        }
        java.io.File(java.io.File(context.filesDir, "pc2-q92").apply { mkdirs() }, "q92-button-fit.txt").writeText(report.toString())
    }

    /**
     * Rows of 180dp (narrow) and 360dp in a window. The narrow row of a plugin with an update: no icon, no main action cell,
     * no button and no "Updatable" badge; its version lines run the button's callback; "More" lists Enabled (checked as the
     * switch, a tap toggles it), Settings, Update, Details, Uninstall, and its Update item follows the download while the
     * menu shows; nothing can be tapped while installing. The narrow row of a plugin that is not installed lists Install
     * (named after its download button in each state) and Details. The wide row keeps the badge as an entry with a touch
     * height of 32dp beside the title, which still opens the details, and lists Update second, between Settings and
     * Details. A narrow row that becomes wide gets its icon, main action cell and badge back.
     * zh-CN: 窗口中 180dp (窄) 与 360dp 宽的行. 有更新的插件的窄行: 没有图标, 主操作格, 按钮与 "可更新" 提示; 版本两行执行按钮的回调; "更多" 列出
     * 已启用 (勾选状态同开关, 点按即切换), 设置, 更新, 详情, 卸载, 更新项在菜单显示期间随下载变化; 安装中都不可点. 未安装插件的窄行列出安装 (各状态下
     * 文字同其下载按钮) 与详情. 宽行保留提示文字作为入口, 可点高度 32dp, 其旁的标题仍打开详情, "更新" 排第二, 在设置与详情之间. 窄行变宽后恢复图标,
     * 主操作格与提示文字.
     */
    @Test
    fun theEntriesOfANarrowRowFollowTheButton() {
        ActivityScenario.launch(PluginCenterSettingsActivity::class.java).use { scenario ->
            val downloads = FakeDownloads()
            val listener = RecordingListener()
            val item = PluginCenterRowSheets.installedFull("entries")
            val absent = PluginCenterRowSheets.notInstalled("entries-absent", 'e')
            val target = PluginCenterRowSheets.target(item)
            val absentTarget = PluginCenterRowSheets.target(absent)
            lateinit var narrow: PluginCenterItemViewHolder
            lateinit var wide: PluginCenterItemViewHolder
            lateinit var narrowAbsent: PluginCenterItemViewHolder
            scenario.onActivity { activity ->
                val container = android.widget.LinearLayout(activity).apply {
                    orientation = android.widget.LinearLayout.VERTICAL
                    setBackgroundColor(activity.getColor(R.color.window_background))
                }
                fun add(widthDp: Int, bound: PluginCenterItem) = PluginCenterRowSheets.holder(activity, downloads, listener).also { holder ->
                    holder.bind(bound)
                    container.addView(holder.itemView, android.widget.LinearLayout.LayoutParams(px(widthDp), ViewGroup.LayoutParams.WRAP_CONTENT))
                }
                narrow = add(180, item)
                wide = add(360, item.copy(packageName = "org.example.p8.entries-wide"))
                narrowAbsent = add(180, absent)
                activity.addContentView(container, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
            instrumentation.waitForIdleSync()
            fun <T : View> PluginCenterItemViewHolder.view(id: Int): T = itemView.findViewById(id)
            fun PluginCenterItemViewHolder.clickLabel(id: Int): CharSequence? {
                val info = AccessibilityNodeInfo()
                view<View>(id).onInitializeAccessibilityNodeInfo(info)
                return info.actionList.firstOrNull { it.id == AccessibilityNodeInfo.ACTION_CLICK }?.label
            }
            fun PluginCenterItemViewHolder.menu() = requireNotNull(shownMoreMenu).menu
            fun PluginCenterItemViewHolder.menuIds() = menu().let { menu -> (0 until menu.size()).map { menu.getItem(it).itemId } }
            fun PluginCenterItemViewHolder.menuItem(id: Int) = requireNotNull(menu().findItem(id))
            fun PluginCenterItemViewHolder.openMenu() = assertTrue(view<View>(R.id.more).performClick())
            fun PluginCenterItemViewHolder.shown(id: Int) = view<View>(id).visibility == View.VISIBLE
            val versionLines = R.id.version_lines
            val badge = R.id.updatable_badge

            scenario.onActivity {
                // The narrow row of a plugin with an update. zh-CN: 有更新的插件的窄行.
                assertTrue(narrow.isNarrow)
                listOf(R.id.icon, R.id.primary_action, R.id.btn_update, badge).forEach { id ->
                    assertFalse("180dp: ${context.resources.getResourceEntryName(id)} left out", narrow.shown(id))
                }
                assertTrue(narrow.hasUpdateEntries)
                assertTrue(narrow.view<View>(versionLines).isClickable && narrow.view<View>(versionLines).isEnabled)
                assertEquals("Accessibility: the action is named as the button", string(R.string.text_update), narrow.clickLabel(versionLines)?.toString())
                listener.calls.clear()
                assertTrue(narrow.view<View>(versionLines).performClick())
                narrow.openMenu()
                assertEquals(
                    "More of a narrow row: Enabled, Settings, Update, Details, Uninstall",
                    listOf(
                        R.id.action_plugin_center_item_enable, R.id.action_plugin_center_item_settings, R.id.action_plugin_center_item_update,
                        R.id.action_plugin_center_item_details, R.id.action_plugin_center_item_uninstall,
                    ),
                    narrow.menuIds(),
                )
                val enable = narrow.menuItem(R.id.action_plugin_center_item_enable)
                assertEquals(string(R.string.text_enabled), enable.title.toString())
                assertTrue("Enabled is checkable and checked as the switch", enable.isCheckable && enable.isChecked)
                assertEquals(string(R.string.text_update), narrow.menuItem(R.id.action_plugin_center_item_update).title.toString())
                assertTrue(narrow.menu().performIdentifierAction(R.id.action_plugin_center_item_update, 0))
                assertEquals("Version lines and More: one callback", List(2) { "update ${item.packageName}" }, listener.calls)
                listener.calls.clear()

                // Enabled toggles the hidden switch, which reports and dims the title. zh-CN: 已启用切换隐藏的开关, 由开关上报并使标题变淡.
                narrow.openMenu()
                assertTrue(narrow.menu().performIdentifierAction(R.id.action_plugin_center_item_enable, 0))
                assertEquals(listOf("toggle:false ${item.packageName}"), listener.calls)
                assertFalse(narrow.view<android.widget.CompoundButton>(R.id.sw).isChecked)
                assertEquals("Off: the title is dimmed", context.getColor(R.color.text_color_primary_alpha_60), narrow.view<TextView>(R.id.title).currentTextColor)
                narrow.openMenu()
                assertFalse("Off: Enabled unchecked", narrow.menuItem(R.id.action_plugin_center_item_enable).isChecked)
                assertTrue(narrow.menu().performIdentifierAction(R.id.action_plugin_center_item_enable, 0))
                assertEquals(listOf("toggle:false ${item.packageName}", "toggle:true ${item.packageName}"), listener.calls)
                // A narrow row colors the title of an update in the theme color (T104). zh-CN: 窄行有更新时标题取主题色 (T104).
                val updateTitle = org.autojs.autojs.util.ColorUtils.adjustColorForContrast(
                    narrow.itemView.context.getColor(R.color.window_background), org.autojs.autojs.theme.ThemeColorManager.colorPrimary, 4.5,
                )
                assertEquals("On again", updateTitle, narrow.view<TextView>(R.id.title).currentTextColor)
                listener.calls.clear()

                // The menu follows the download while it shows. zh-CN: 菜单显示期间随下载变化.
                narrow.openMenu()
                fun update() = narrow.menuItem(R.id.action_plugin_center_item_update)
                downloads.push(item.packageName, PluginDownloadState.Downloading(target, 600_000L, 12_300_000L))
                assertEquals("Cancel download in full", string(R.string.text_cancel_download), update().title.toString())
                assertEquals(string(R.string.text_cancel_download), narrow.clickLabel(versionLines)?.toString())
                downloads.push(item.packageName, PluginDownloadState.Downloaded(target))
                assertEquals(string(R.string.text_install), update().title.toString())
                // A narrow row says it with the install icon at the end of the title, not the badge (T104).
                // zh-CN: 窄行以标题末尾的安装图标表示, 不显示提示文字 (T104).
                assertFalse("Downloaded: no badge in a narrow row", narrow.shown(badge))
                assertEquals("Downloaded: the install icon", TitleStatus.INSTALL, narrow.titleStatus)
                assertTrue("Downloaded: tappable", narrow.view<View>(versionLines).isEnabled)
                downloads.push(item.packageName, PluginDownloadState.Installing(target, waiting = false))
                assertEquals(string(R.string.text_plugin_download_installing), update().title.toString())
                assertFalse("Installing: the item cannot be tapped", update().isEnabled)
                assertFalse("Installing: the version lines cannot be tapped", narrow.view<View>(versionLines).isEnabled)
                narrow.shownMoreMenu?.dismiss()
                downloads.push(item.packageName, PluginDownloadState.Idle)
                assertTrue(narrow.view<View>(versionLines).isEnabled)
                assertFalse("Idle: no Updatable badge in a narrow row", narrow.shown(badge))

                // The narrow row of a plugin that is not installed. zh-CN: 未安装插件的窄行.
                assertTrue(narrowAbsent.isNarrow)
                assertFalse(narrowAbsent.shown(R.id.primary_action))
                narrowAbsent.openMenu()
                assertEquals(listOf(R.id.action_plugin_center_item_install, R.id.action_plugin_center_item_details), narrowAbsent.menuIds())
                fun install() = narrowAbsent.menuItem(R.id.action_plugin_center_item_install)
                assertEquals(string(R.string.text_install), install().title.toString())
                downloads.push(absent.packageName, PluginDownloadState.Downloading(absentTarget, 600_000L, 12_300_000L))
                assertEquals(string(R.string.text_cancel_download), install().title.toString())
                downloads.push(absent.packageName, PluginDownloadState.Downloaded(absentTarget))
                assertEquals(string(R.string.text_install), install().title.toString())
                downloads.push(absent.packageName, PluginDownloadState.Installing(absentTarget, waiting = false))
                assertFalse("Installing: Install cannot be tapped", install().isEnabled)
                downloads.push(absent.packageName, PluginDownloadState.Failed(absentTarget, PluginDownloadFailure.Package(PluginPackageProblem.NotAnApk)))
                assertEquals(string(R.string.text_plugin_download_failed_show_reason), install().title.toString())
                assertTrue(install().isEnabled)
                listener.calls.clear()
                assertTrue(narrowAbsent.menu().performIdentifierAction(R.id.action_plugin_center_item_install, 0))
                assertEquals("Install runs the download button's callback", listOf("install ${absent.packageName}"), listener.calls)
                downloads.push(absent.packageName, PluginDownloadState.Idle)

                // The wide row keeps the badge and lists Update second. zh-CN: 宽行保留提示文字, "更新" 排第二.
                assertFalse(wide.isNarrow)
                listOf(R.id.icon, R.id.primary_action, badge).forEach { id ->
                    assertTrue("360dp: ${context.resources.getResourceEntryName(id)} shown", wide.shown(id))
                }
                assertTrue(wide.view<View>(badge).isClickable && wide.view<View>(badge).isEnabled)
                assertEquals(string(R.string.text_update), wide.clickLabel(badge)?.toString())
                wide.openMenu()
                assertEquals(
                    "More of a wide row: Settings, Update, Details, Uninstall",
                    listOf(R.id.action_plugin_center_item_settings, R.id.action_plugin_center_item_update, R.id.action_plugin_center_item_details, R.id.action_plugin_center_item_uninstall),
                    wide.menuIds(),
                )
                wide.shownMoreMenu?.dismiss()
                // A touch on the badge starts the update, the title beside it still opens the details; the badge has a touch
                // delegate on the text column for its 32dp touch height.
                // zh-CN: 触摸提示文字发起更新, 其旁的标题仍打开详情; 提示文字在文字列上有触摸代理, 可点高度为 32dp.
                val textArea = wide.view<View>(R.id.text_area)
                val badgeView = wide.view<View>(badge)
                val badgeRect = android.graphics.Rect(0, 0, badgeView.width, badgeView.height).also { (textArea as ViewGroup).offsetDescendantRectToMyCoords(badgeView, it) }
                assertNotNull("The badge has a touch delegate", textArea.touchDelegate)
                listener.calls.clear()
                tap(textArea, badgeRect.centerX().toFloat(), badgeRect.centerY().toFloat())
                tap(textArea, px(4).toFloat(), badgeRect.centerY().toFloat())
                // The check mark of Enabled, read once the menu list is laid out. zh-CN: 已启用的勾选标记, 待菜单列表布局后读取.
                narrow.openMenu()
            }
            // A click of a touch runs after the event (posted). zh-CN: 触摸产生的点击在事件之后执行 (post).
            instrumentation.waitForIdleSync()
            scenario.onActivity {
                assertEquals("On the badge: update; on the title: details", listOf("update org.example.p8.entries-wide", "details org.example.p8.entries-wide"), listener.calls)
                listener.calls.clear()

                // The check mark of Enabled takes the theme color (T49). zh-CN: 已启用的勾选标记取主题色 (T49).
                val list = requireNotNull(narrow.menuListView(requireNotNull(narrow.shownMoreMenu)))
                fun compoundButtons(view: View): List<android.widget.CompoundButton> = when (view) {
                    is android.widget.CompoundButton -> listOf(view)
                    is ViewGroup -> (0 until view.childCount).flatMap { compoundButtons(view.getChildAt(it)) }
                    else -> emptyList()
                }
                val checks = compoundButtons(list)
                assertEquals("One check box in the menu: Enabled", 1, checks.size)
                assertTrue(checks.single().isChecked)
                val themed = org.autojs.autojs.util.ColorUtils.adjustColorForContrast(
                    narrow.itemView.context.getColor(R.color.window_background), org.autojs.autojs.theme.ThemeColorManager.colorPrimary, 2.3,
                )
                val tint = androidx.core.widget.CompoundButtonCompat.getButtonTintList(checks.single())
                assertEquals("Checked: the theme color", Integer.toHexString(themed), Integer.toHexString(tint?.getColorForState(intArrayOf(android.R.attr.state_checked), 0) ?: 0))
                narrow.shownMoreMenu?.dismiss()

                // A narrow row that becomes wide gets its cells back; an open menu closes. zh-CN: 窄行变宽后恢复各格; 打开的菜单随之关闭.
                narrow.openMenu()
                narrow.itemView.updateLayoutParams<ViewGroup.LayoutParams> { width = px(360) }
            }
            instrumentation.waitForIdleSync()
            scenario.onActivity {
                assertFalse(narrow.isNarrow)
                assertEquals("The menu of the other width closed", null, narrow.shownMoreMenu)
                listOf(R.id.icon, R.id.primary_action, badge).forEach { id ->
                    assertTrue("Wider: ${context.resources.getResourceEntryName(id)} shown", narrow.shown(id))
                }

                // Without an update the lines and the badge are texts of the column again. zh-CN: 没有更新时版本两行与提示文字回到文字列的普通文字.
                narrow.bind(PluginCenterRowSheets.installedPlain("entries-plain"))
                assertFalse(narrow.hasUpdateEntries)
                listOf(versionLines, badge).forEach { id ->
                    assertFalse(narrow.view<View>(id).isClickable)
                    assertEquals(null, narrow.view<View>(id).background)
                    assertEquals(null, narrow.clickLabel(id))
                }
                assertTrue(narrow.view<View>(R.id.text_area).performClick())
                assertEquals(listOf("details org.example.p8.entries-plain"), listener.calls)
                listOf(narrow, wide, narrowAbsent).forEach { it.recycle() }
            }
        }
    }

    /**
     * A narrow row that cannot install (the "Deferred plugins" page, P23.2): Install in "More" is greyed out as the button
     * is and runs nothing, and the download icon at the end of the title (T104) is greyed out and cannot be tapped too; a
     * narrow row that can install keeps both.
     * zh-CN: 不能安装的窄行 ("暂缓的插件" 页面, P23.2): "更多" 中的安装项与按钮一样置灰, 不执行任何操作, 标题末尾的下载图标 (T104) 也置灰且不可点;
     * 能安装的窄行两者保持不变.
     */
    @Test
    fun aNarrowRowThatCannotInstallGreysOutInstall() {
        ActivityScenario.launch(PluginCenterSettingsActivity::class.java).use { scenario ->
            val downloads = FakeDownloads()
            val listener = RecordingListener()
            val absent = PluginCenterRowSheets.notInstalled("entries-locked", 'l')
            val lock = PluginCenterRowLock { "Requires AutoJs6 versionCode: 9999" }
            lateinit var locked: PluginCenterItemViewHolder
            lateinit var free: PluginCenterItemViewHolder
            scenario.onActivity { activity ->
                val container = android.widget.LinearLayout(activity).apply {
                    orientation = android.widget.LinearLayout.VERTICAL
                    setBackgroundColor(activity.getColor(R.color.window_background))
                }
                fun add(rowLock: PluginCenterRowLock?, bound: PluginCenterItem) = PluginCenterItemViewHolder(
                    PluginCenterRecyclerViewItemBinding.inflate(LayoutInflater.from(activity), FrameLayout(activity), false),
                    listener, downloads, rowLock,
                ).also { holder ->
                    holder.bind(bound)
                    container.addView(holder.itemView, android.widget.LinearLayout.LayoutParams(px(180), ViewGroup.LayoutParams.WRAP_CONTENT))
                }
                locked = add(lock, absent)
                free = add(null, absent.copy(packageName = "org.example.p8.entries-free"))
                activity.addContentView(container, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
            instrumentation.waitForIdleSync()
            scenario.onActivity {
                // The tint of the download icon at the end of the title. zh-CN: 标题末尾下载图标的着色.
                fun markColor(holder: PluginCenterItemViewHolder): Int {
                    assertEquals(TitleStatus.DOWNLOAD, holder.titleStatus)
                    val button = holder.itemView.findViewById<android.widget.ImageButton>(R.id.title_status_button)
                    return requireNotNull(androidx.core.widget.ImageViewCompat.getImageTintList(button)) { "no tint" }.defaultColor
                }
                fun near(a: Int, b: Int) = kotlin.math.abs(a - b) <= 6
                val grey = context.getColor(R.color.text_color_primary_alpha_30)
                val lockedMark = markColor(locked)
                assertTrue(
                    "locked: the mark is greyed out (%08x, expected %08x)".format(lockedMark, grey),
                    near(Color.alpha(lockedMark), Color.alpha(grey)) && near(Color.red(lockedMark), Color.red(grey)) &&
                        near(Color.green(lockedMark), Color.green(grey)) && near(Color.blue(lockedMark), Color.blue(grey)),
                )
                assertTrue("free: the mark is opaque (%08x)".format(markColor(free)), Color.alpha(markColor(free)) > 200)
                assertFalse("locked: the icon cannot be tapped", locked.itemView.findViewById<View>(R.id.title_status_button).isEnabled)
                assertTrue("free: the icon can be tapped", free.itemView.findViewById<View>(R.id.title_status_button).isEnabled)

                listOf(locked to false, free to true).forEach { (holder, installable) ->
                    assertTrue(holder.isNarrow)
                    assertTrue(holder.itemView.findViewById<View>(R.id.more).performClick())
                    val menu = requireNotNull(holder.shownMoreMenu).menu
                    assertEquals(listOf(R.id.action_plugin_center_item_install, R.id.action_plugin_center_item_details), (0 until menu.size()).map { menu.getItem(it).itemId })
                    assertEquals("Install enabled", installable, requireNotNull(menu.findItem(R.id.action_plugin_center_item_install)).isEnabled)
                    listener.calls.clear()
                    assertEquals(installable, menu.performIdentifierAction(R.id.action_plugin_center_item_install, 0))
                    assertEquals(if (installable) listOf("install ${holder.boundItem.packageName}") else emptyList<String>(), listener.calls)
                    holder.shownMoreMenu?.dismiss()
                }
                listOf(locked, free).forEach { it.recycle() }
            }
        }
    }

    /**
     * Evidence sheets: a phone of 360dp with 2 fixed columns (cells of 180dp) and with 1 column, in Chinese and English,
     * light and dark, with plugins that have an update, are installed without one, are not installed or download an update;
     * files/pc2-q92/q92-grid-<lang>-<light|dark>-<columns>col.png.
     * zh-CN: 证据图: 360dp 宽的手机固定 2 列 (单元格 180dp) 与 1 列, 中文与英文, 浅色与深色, 包含有更新, 已安装无更新, 未安装与正在下载更新的插件;
     * files/pc2-q92/q92-grid-<语言>-<light|dark>-<列数>col.png.
     */
    @Test
    fun evidenceSheetsOfAPhoneWithFixedColumns() {
        val report = StringBuilder()
        val dir = java.io.File(context.filesDir, "pc2-q92").apply { mkdirs() }
        instrumentation.runOnMainSync {
            listOf(Locale.SIMPLIFIED_CHINESE to "zh", Locale.US to "en").forEach { (locale, tag) ->
                listOf(false, true).forEach { night ->
                    val looked = PluginCenterRowSheets.themed(context, Look(night = night, locale = locale))
                    val zh = tag == "zh"
                    val items = listOf(
                        PluginCenterRowSheets.installedFull("sheet-macaw").copy(title = if (zh) "3-Macaw Speech 语音" else "3-Macaw Speech"),
                        PluginCenterRowSheets.installedPlain("sheet-pinyin"),
                        PluginCenterRowSheets.notInstalled("sheet-ocr", 'o').copy(title = "Paddle OCR (PP-OCRv5)"),
                        PluginCenterRowSheets.installedFull("sheet-stone").copy(
                            title = "3-Stone AI", versionName = "1.7.0", versionCode = 353L, versionDate = "2026/11/14",
                            updatableVersionName = "1.7.1", updatableVersionCode = 359L, updatableVersionDate = "2026/11/17",
                        ),
                        PluginCenterRowSheets.notInstalled("sheet-yolo", 'y').copy(title = "Pytorch-AjPlugin (YOLOv8)"),
                        PluginCenterRowSheets.installedPlain("sheet-ace").copy(title = "Ace Editor", versionName = "2.50.0", versionCode = 423L, versionDate = "2026/11/17"),
                        PluginCenterRowSheets.installedPlain("sheet-chime").copy(title = "3-Chime Alarm", attention = PluginCenterAttention.NEW_INSTALL),
                        PluginCenterRowSheets.installedPlain("sheet-lua").copy(title = "Lua Runtime", isEnabled = false),
                    )
                    listOf(2, 1).forEach { columns ->
                        val downloads = FakeDownloads()
                        downloads.push(items[3].packageName, PluginDownloadState.Downloading(PluginCenterRowSheets.target(items[3]), 4_100_000L, 12_300_000L))
                        val adapter = PluginCenterItemAdapter(RecordingListener(), downloads)
                        val list = RecyclerView(looked).apply {
                            layoutManager = org.autojs.autojs.ui.widget.ColumnGridLayoutManager(looked, PluginCenterColumns.policy, { _ -> columns })
                            itemAnimator = null
                            addItemDecoration(org.autojs.autojs.ui.widget.ColumnGridDividers(looked))
                            this.adapter = adapter
                        }
                        adapter.submitList(items)
                        val metrics = looked.resources.displayMetrics
                        val width = (360 * metrics.density).toInt()
                        val height = (1400 * metrics.density).toInt()
                        list.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                        list.layout(0, 0, width, height)
                        val bottom = (0 until list.childCount).maxOf { list.getChildAt(it).bottom } + (1 * metrics.density).toInt()
                        val bitmap = android.graphics.Bitmap.createBitmap(width, bottom, android.graphics.Bitmap.Config.ARGB_8888)
                        android.graphics.Canvas(bitmap).apply {
                            drawColor(looked.getColor(R.color.window_background))
                            list.draw(this)
                        }
                        val name = "q92-grid-$tag-${if (night) "dark" else "light"}-${columns}col"
                        java.io.FileOutputStream(java.io.File(dir, "$name.png")).use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                        val cells = (0 until list.childCount).map { list.getChildAt(it) }
                        report.append("$name: ${bitmap.width} x ${bitmap.height} px; cells ${cells.map { it.width / metrics.density }.distinct()} dp; ")
                            .append("icons shown ${cells.count { it.findViewById<View>(R.id.icon).visibility == View.VISIBLE }} of ${cells.size}; ")
                            .append("main action cells shown ${cells.count { it.findViewById<View>(R.id.primary_action).visibility == View.VISIBLE }}; ")
                            .append("badges shown ${cells.count { it.findViewById<View>(R.id.updatable_badge).visibility == View.VISIBLE || it.findViewById<View>(R.id.attention_badge).visibility == View.VISIBLE }}; ")
                            .append("Update buttons shown ${cells.count { it.findViewById<View>(R.id.update_line).visibility == View.VISIBLE && it.findViewById<View>(R.id.btn_update).visibility == View.VISIBLE }}\n")
                        fun shown(id: Int) = cells.count { it.findViewById<View>(id).visibility == View.VISIBLE }
                        if (columns == 2) {
                            listOf(R.id.icon, R.id.primary_action, R.id.updatable_badge, R.id.attention_badge).forEach { id ->
                                assertEquals("$name: no ${context.resources.getResourceEntryName(id)} in 180dp cells", 0, shown(id))
                            }
                        } else {
                            assertEquals("$name: icons in a single column", cells.size, shown(R.id.icon))
                            assertEquals("$name: main action cells in a single column", cells.size, shown(R.id.primary_action))
                            assertEquals("$name: badges in a single column (2 updates, 1 new)", listOf(2, 1), listOf(shown(R.id.updatable_badge), shown(R.id.attention_badge)))
                        }
                        list.adapter = null
                    }
                }
            }
        }
        java.io.File(dir, "q92-grid-report.txt").writeText(report.toString())
    }

    private fun tap(view: View, x: Float, y: Float) {
        val down = SystemClock.uptimeMillis()
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
            MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0).also { view.dispatchTouchEvent(it) }.recycle()
        }
    }

    /**
     * For the evidence only: with `-e q92HoldMs <milliseconds>` the real Plugin Center stays on screen that long with the
     * rows of the index (some of them shown as installed, with or without an update) in `-e q92Columns` fixed columns
     * (default 2), with `-e q92ThemeColor RRGGBB` in that theme color, and with `-e q92Menu 1` the "More" menu of the first row with an update open (`2`: of the first plugin that
     * is not installed, `3`: of the first installed one without an update), so that screenshots can be taken from outside
     * (`adb exec-out screencap -p`); skipped otherwise. Without an index (no network) the rows of [PluginCenterRowSheets]
     * are used.
     * zh-CN: 仅用于取证: 带 `-e q92HoldMs <毫秒>` 时真实的插件中心在屏幕上保持这么久: 索引中的行 (部分显示为已安装, 有或无更新), 固定为
     * `-e q92Columns` 列 (默认 2); 带 `-e q92Menu 1` 时打开第一个有更新的行的 "更多" 菜单 (`2`: 第一个未安装插件的, `3`: 第一个无更新的已安装插件的),
     * 以便从外部截图 (`adb exec-out screencap -p`); 否则跳过. 没有索引 (无网络) 时使用 [PluginCenterRowSheets] 的行.
     */
    @Test
    fun holdsThePluginCenterOnScreenForScreenshots() {
        val arguments = InstrumentationRegistry.getArguments()
        val holdMillis = arguments.getString("q92HoldMs")?.toLongOrNull()
        assumeTrue("q92HoldMs not given", holdMillis != null && holdMillis > 0L)
        val columns = arguments.getString("q92Columns")?.toIntOrNull() ?: 2
        val menuOf: ((PluginCenterItem) -> Boolean)? = when (arguments.getString("q92Menu")) {
            "1" -> { item -> item.isInstalled && item.isUpdatable }
            "2" -> { item -> !item.isInstalled }
            "3" -> { item -> item.isInstalled && !item.isUpdatable }
            else -> null
        }
        PluginCenterKeys.setColumnsSetting(false, columns)
        PluginCenterKeys.setColumnsSetting(true, columns)
        // `-e q92ThemeColor RRGGBB` shows the page in another theme color (restored afterwards).
        // zh-CN: `-e q92ThemeColor RRGGBB` 以另一种主题色显示页面 (之后恢复).
        val previousTheme = org.autojs.autojs.theme.ThemeColorManager.currentThemeColor.let {
            org.autojs.autojs.theme.ThemeColor(it.colorPrimary, it.colorPrimaryDark, it.colorAccent)
        }
        val theme = arguments.getString("q92ThemeColor")?.toLongOrNull(16)?.let { (0xFF000000 or it).toInt() }
        theme?.let { instrumentation.runOnMainSync { org.autojs.autojs.theme.ThemeColorManager.setThemeColor(it) } }
        try {
            ActivityScenario.launch(PluginCenterActivity::class.java).use { scenario ->
                lateinit var fragment: PluginCenterFragment
                lateinit var model: PluginCenterViewModel
                scenario.onActivity { activity ->
                    activity.supportFragmentManager.executePendingTransactions()
                    fragment = activity.supportFragmentManager.findFragmentById(R.id.fragment_plugin_center) as PluginCenterFragment
                    model = androidx.lifecycle.ViewModelProvider(fragment)[PluginCenterViewModel::class.java]
                }
                val deadline = SystemClock.uptimeMillis() + 30_000L
                var loaded = emptyList<PluginCenterItem>()
                while (SystemClock.uptimeMillis() < deadline) {
                    scenario.onActivity { loaded = model.items.value }
                    if (loaded.count { !it.isInstalled && it.installableApkUrl != null } >= 6) break
                    SystemClock.sleep(250L)
                }
                val shown = showcase(loaded)
                scenario.onActivity {
                    (field(model, "loadJob") as? Job)?.cancel()
                    fragment.setFilterState(PluginFilterStore.defaultFilterState())
                    @Suppress("UNCHECKED_CAST")
                    (field(model, "_items") as MutableStateFlow<List<PluginCenterItem>>).value = shown
                    fragment.reloadColumnSettings()
                }
                SystemClock.sleep(2_500L)
                if (menuOf != null) {
                    scenario.onActivity {
                        val list = fragment.requireView().findViewById<RecyclerView>(R.id.plugin_center_recycler_view)
                        val holder = (0 until list.childCount)
                            .sortedBy { list.getChildAdapterPosition(list.getChildAt(it)) }
                            .map { list.getChildViewHolder(list.getChildAt(it)) as PluginCenterItemViewHolder }
                            .firstOrNull { menuOf(it.boundItem) }
                        assertNotNull("A row for the menu is shown", holder)
                        holder!!.itemView.findViewById<View>(R.id.more).performClick()
                    }
                }
                SystemClock.sleep(holdMillis!!)
            }
        } finally {
            PluginCenterKeys.PLUGIN_CENTER_COLUMNS_PORTRAIT.remove(commit = true)
            PluginCenterKeys.PLUGIN_CENTER_COLUMNS_LANDSCAPE.remove(commit = true)
            if (theme != null) {
                instrumentation.runOnMainSync { org.autojs.autojs.theme.ThemeColorManager.setThemeColor(previousTheme) }
                // The theme color is saved with apply(), which is lost when the process ends with the test: commit it.
                // zh-CN: 主题色以 apply() 保存, 进程随测试结束时会丢失: 改为同步提交.
                org.autojs.autojs.core.pref.keys.AppearanceKeys.THEME_COLOR_PRIMARY.set(previousTheme.colorPrimary, commit = true)
                org.autojs.autojs.core.pref.keys.AppearanceKeys.THEME_COLOR_PRIMARY_DARK.set(previousTheme.colorPrimaryDark, commit = true)
                org.autojs.autojs.core.pref.keys.AppearanceKeys.THEME_COLOR_ACCENT.set(previousTheme.colorAccent, commit = true)
            }
        }
    }

    /**
     * The rows of the screenshots: of every four plugins of the index, the first shows as installed with an update (and a
     * settings page), the second as installed without one (the first of them newly installed, the second off, the third
     * failed to enable), the other two as not installed.
     * zh-CN: 截图用的行: 索引中每四个插件里, 第一个显示为已安装且有更新 (并有设置页), 第二个为已安装无更新 (其中第一个为新安装, 第二个已关闭, 第三个
     * 启用失败), 其余两个为未安装.
     */
    private fun showcase(loaded: List<PluginCenterItem>): List<PluginCenterItem> {
        val source = loaded.filter { !it.isInstalled && it.installableApkUrl != null }.takeIf { it.size >= 6 }
            ?: return List(12) { index ->
                when (index % 4) {
                    0 -> PluginCenterRowSheets.installedFull("showcase$index")
                    1 -> PluginCenterRowSheets.installedPlain("showcase$index")
                    else -> PluginCenterRowSheets.notInstalled("showcase$index", 'a' + index)
                }
            }
        return source.take(16).mapIndexed { index, item ->
            when (index % 4) {
                0 -> item.copy(
                    isInstalled = true, isEnabled = true,
                    versionName = olderName(item.versionName), versionCode = (item.versionCode ?: 10L) - 3L, versionDate = "2026/10/02",
                    updatableVersionName = item.versionName, updatableVersionCode = item.versionCode ?: 10L, updatableVersionDate = item.versionDate,
                    updatableApkUrl = item.installableApkUrl, updatableApkSha256 = item.installableApkSha256, updatableApkSizeBytes = item.installableApkSizeBytes,
                    settings = PluginCenterItemSettings(),
                )
                1 -> item.copy(
                    isInstalled = true, isEnabled = index != 5 && index != 9,
                    attention = when (index) {
                        1 -> PluginCenterAttention.NEW_INSTALL
                        9 -> PluginCenterAttention.ENABLE_FAILED
                        else -> null
                    },
                )
                else -> item
            }
        }
    }

    private fun olderName(name: String): String {
        val parts = name.split('.').mapNotNull { it.toIntOrNull() }
        if (parts.size < 2) return "1.0.0"
        return if (parts[1] > 0) "${parts[0]}.${parts[1] - 1}.0" else "${(parts[0] - 1).coerceAtLeast(0)}.9.0"
    }

    private fun field(owner: Any, name: String): Any? = owner.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(owner)
}
