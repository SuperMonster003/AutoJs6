package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import me.zhanghai.android.materialprogressbar.MaterialProgressBar
import org.autojs.autojs.core.plugin.center.PluginCenterRowDownloadPolicy.Button
import org.autojs.autojs.core.plugin.center.PluginCenterRowMoreMenu.Entry
import org.autojs.autojs.core.plugin.center.PluginCenterRowSheets.FakeDownloads
import org.autojs.autojs.core.plugin.center.PluginCenterRowSheets.Look
import org.autojs.autojs.core.plugin.center.PluginCenterRowSheets.RecordingListener
import org.autojs.autojs.core.plugin.center.download.PluginDownloadFailure
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState
import org.autojs.autojs.core.plugin.center.download.PluginPackageFetcher
import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.math.abs

/**
 * plugin-center P3.2, P8.1 - P8.4 (D1, D7, D17, D18, T9, T25): a Plugin Center row driven through every download state by
 * a fake state source shows the button, ring, progress line and "Downloaded" badge of that state, for a plugin that is not
 * installed and for the update of an installed one, while its two cells (main action, "More") stay at the same place, the
 * ring is never clipped and the four state icons are drawn at the same size; "More" offers what applies and calls the row
 * callbacks; a recycled row drops the observation of its old plugin, and rows scrolled through a real RecyclerView never
 * show the state of another plugin. Rendered rows are saved for the evidence (files/pc2-p8/).
 *
 * zh-CN: plugin-center P3.2, P8.1 - P8.4 (D1, D7, D17, D18, T9, T25): 用假的状态来源驱动插件中心列表行经过每一种下载状态, 未安装插件与已安装插件的更新
 * 都显示该状态的按钮, 进度环, 进度行与 "已下载" 徽标, 同时两格 (主操作, "更多") 位置不变, 进度环从不被裁切, 四种状态图标的绘制尺寸相同; "更多" 只提供适用的项并调用行回调;
 * 被回收的行放弃对旧插件的观察, 在真实 RecyclerView 中滚动的行从不显示其他插件的状态. 渲染后的行保存为证据 (files/pc2-p8/).
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 * Modified by Claude (Opus 5.5) on Nov 16, 2026.
 */
class PluginCenterRowStateDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val themed = ContextThemeWrapper(context, context.applicationInfo.theme)
    private val density = context.resources.displayMetrics.density

    private val listener = RecordingListener()

    private fun sha(c: Char) = c.toString().repeat(64)

    private fun notInstalled(name: String, c: Char = 'a') = PluginCenterItem(
        title = "Fixture $name", packageName = "org.example.$name", versionName = "2.0.0", versionCode = 20L, isInstalled = false,
        description = "A plugin that is not installed", author = "Fixture",
        installableApkUrl = "https://example.com/$name-20.apk", installableApkSha256 = sha(c), installableApkSizeBytes = 3_000_000L,
    )

    private fun updatable(name: String) = PluginCenterItem(
        title = "Fixture $name", packageName = "org.example.$name", versionName = "1.0.0", versionCode = 10L, isInstalled = true,
        description = "An installed plugin with an update", author = "Fixture",
        updatableVersionName = "2.0.0", updatableVersionCode = 20L,
        updatableApkUrl = "https://example.com/$name-20.apk", updatableApkSha256 = sha('u'), updatableApkSizeBytes = 3_000_000L,
        settings = PluginCenterItemSettings(),
    )

    private fun target(item: PluginCenterItem) = PluginCenterRowSheets.target(item)

    private val View.downloadButton get() = findViewById<ImageButton>(R.id.download_button)
    private val View.ring get() = findViewById<MaterialProgressBar>(R.id.download_ring)
    private val View.status get() = findViewById<View>(R.id.download_status)
    private val View.statusText get() = findViewById<TextView>(R.id.download_status_text)
    private val View.statusBar get() = findViewById<MaterialProgressBar>(R.id.download_status_progress)
    private val View.badge get() = findViewById<TextView>(R.id.updatable_badge)
    private val View.updateButton get() = findViewById<TextView>(R.id.btn_update)

    private fun holderFor(downloads: PluginCenterRowDownloads, listener: PluginCenterItemAdapter.Listener = this.listener): PluginCenterItemViewHolder =
        PluginCenterItemAdapter(listener, downloads).onCreateViewHolder(FrameLayout(themed), 0)

    private val width get() = context.resources.displayMetrics.widthPixels

    private fun layout(row: View) = PluginCenterRowSheets.layout(row, width)

    private fun rectIn(root: View, child: View) = Rect(0, 0, child.width, child.height).also { (root as ViewGroup).offsetDescendantRectToMyCoords(child, it) }

    /** The left and right of "More" and the center x of the main action cell. zh-CN: "更多" 的左右边界与主操作格的中心 x. */
    private fun cellsOf(row: View): Triple<Int, Int, Int> {
        layout(row)
        val more = rectIn(row, row.findViewById(R.id.more))
        return Triple(more.left, more.right, rectIn(row, row.findViewById(R.id.primary_action)).centerX())
    }

    /** P8.2: the visible rect of the ring equals its bounds, so no parent clips it. zh-CN: P8.2: 进度环的可见矩形等于其边界, 即没有父容器裁切它. */
    private fun assertRingWhole(row: View, label: String) {
        layout(row)
        val ring = row.ring
        assertTrue("$label: the ring shows", ring.isVisible && ring.width > 0)
        assertTrue("$label: the ring is not wider than 36dp", ring.width <= (36 * density).toInt() + 1)
        val visible = Rect()
        assertTrue("$label: the ring is visible", ring.getGlobalVisibleRect(visible))
        assertEquals("$label: the ring is not clipped", rectIn(row, ring), visible)
    }

    /**
     * Q55: the "Update" pill is no higher than its text line plus 2dp, so the version lines keep one spacing, and the touch
     * delegate of the middle area takes taps up to 16dp from the center of the pill (a 32dp touch height), not further.
     * zh-CN: Q55: "更新" 胶囊不高于其文字行加 2dp, 版本各行间距一致; 中间区域的触摸代理接收距胶囊中心 16dp 以内的点按 (可点高度 32dp), 更远的不接收.
     */
    private fun assertUpdateTouchArea(row: View) {
        layout(row)
        val button = row.updateButton
        val line = row.findViewById<TextView>(R.id.version_info_for_update)
        val slack = (2 * density).toInt() + 1
        assertTrue("The pill (${button.height} px) is no higher than its text line (${line.height} px) + 2dp", button.height <= line.height + slack)
        val middle = row.findViewById<ViewGroup>(R.id.item_middle_area)
        val delegate = middle.touchDelegate
        assertTrue("The middle area has a touch delegate for the Update button", delegate != null)
        val pill = rectIn(middle, button)
        val half = (16 * density).toInt()
        fun down(y: Int): Boolean {
            val time = SystemClock.uptimeMillis()
            val event = MotionEvent.obtain(time, time, MotionEvent.ACTION_DOWN, pill.exactCenterX(), y.toFloat(), 0)
            val cancel = MotionEvent.obtain(time, time, MotionEvent.ACTION_CANCEL, pill.exactCenterX(), y.toFloat(), 0)
            return delegate!!.onTouchEvent(event).also { delegate.onTouchEvent(cancel); event.recycle(); cancel.recycle() }
        }
        assertTrue("A tap 15dp above the center of the pill reaches it", down(pill.centerY() - half + 2))
        assertTrue("A tap 15dp below the center of the pill reaches it", down(pill.centerY() + half - 2))
        assertFalse("A tap 18dp above the center of the pill does not", down(pill.centerY() - half - (2 * density).toInt()))
    }

    /** P8.2: the size the state icon is drawn at. zh-CN: P8.2: 状态图标的绘制尺寸. */
    private fun drawnIconSize(row: View): Pair<Float, Float> {
        layout(row)
        val button = row.downloadButton
        val drawable = requireNotNull(button.drawable) { "an icon" }
        val drawn = RectF(0f, 0f, drawable.intrinsicWidth.toFloat(), drawable.intrinsicHeight.toFloat())
        button.imageMatrix.mapRect(drawn)
        return drawn.width() to drawn.height()
    }

    @Test
    fun aRowThatIsNotInstalledShowsEachDownloadState() {
        val shots = mutableListOf<Pair<String, Bitmap>>()
        instrumentation.runOnMainSync {
            val downloads = FakeDownloads()
            val holder = holderFor(downloads)
            val item = notInstalled("states")
            val target = target(item)
            val row = holder.itemView
            holder.bind(item)
            val cells = cellsOf(row)
            val iconSizes = linkedMapOf<String, Pair<Float, Float>>()
            fun shot(label: String) {
                assertEquals("$label: the two cells stay in place", cells, cellsOf(row))
                shots += label to PluginCenterRowSheets.render(context, row, width)
            }

            // Idle: the download button, no ring, no line, no badge. zh-CN: 空闲: 下载按钮, 无进度环, 无进度行, 无徽标.
            assertEquals(Button.DOWNLOAD, holder.downloadPresentation.button)
            assertTrue(row.downloadButton.isVisible && row.downloadButton.isEnabled)
            assertEquals(context.getString(R.string.text_plugin_download_cd_download, item.title), row.downloadButton.contentDescription)
            assertNull("The ring is inflated on its first use only", row.ring)
            assertNull("The progress line is inflated on its first use only", row.status)
            assertFalse(row.badge.isVisible)
            iconSizes["download"] = drawnIconSize(row)
            shot("idle")

            downloads.push(item.packageName, PluginDownloadState.Queued(target))
            assertEquals(Button.CANCEL, holder.downloadPresentation.button)
            assertTrue(row.ring.isVisible && row.ring.isIndeterminate)
            assertEquals(context.getString(R.string.text_plugin_download_queued), row.statusText.text.toString())
            assertFalse("Queued has no bar", row.statusBar.isVisible)
            assertEquals(context.getString(R.string.text_plugin_download_cd_cancel, item.title), row.downloadButton.contentDescription)
            assertRingWhole(row, "queued")
            iconSizes["cancel"] = drawnIconSize(row)
            shot("queued")

            downloads.push(item.packageName, PluginDownloadState.Downloading(target, 1_200_000L, 3_000_000L))
            assertTrue(row.ring.isVisible && !row.ring.isIndeterminate)
            assertEquals(40, row.ring.progress)
            assertTrue(row.statusBar.isVisible)
            assertEquals(40, row.statusBar.progress)
            assertTrue("The line shows downloaded / total", row.statusText.text.contains(" / "))
            assertRingWhole(row, "downloading")
            shot("downloading-40")

            val failure = PluginPackageFetcher.Failure(PluginPackageFetcher.FailureKind.NETWORK, "Connection reset", target.url!!, "example.com")
            downloads.push(item.packageName, PluginDownloadState.Downloading(target, 1_200_000L, 3_000_000L, PluginDownloadState.Retry(1, 2, 2_000L, failure)))
            assertEquals(context.getString(R.string.text_download_retrying, 2, 1, 2), row.statusText.text.toString())

            downloads.push(item.packageName, PluginDownloadState.Verifying(target, 1_500_000L, 3_000_000L))
            assertEquals(Button.CANCEL, holder.downloadPresentation.button)
            assertEquals(50, row.statusBar.progress)
            assertTrue(row.statusText.text.startsWith(context.getString(R.string.text_plugin_download_verifying_progress, "", "").substringBefore(":")))
            assertRingWhole(row, "verifying")
            shot("verifying-50")

            downloads.push(item.packageName, PluginDownloadState.Partial(target, 900_000L, 3_000_000L))
            assertEquals(Button.DOWNLOAD, holder.downloadPresentation.button)
            assertFalse(row.ring.isVisible)
            assertTrue(row.statusBar.isVisible)
            assertEquals(30, row.statusBar.progress)
            shot("paused-30")

            downloads.push(item.packageName, PluginDownloadState.Downloaded(target))
            assertEquals(Button.INSTALL, holder.downloadPresentation.button)
            assertFalse(row.ring.isVisible)
            assertFalse("Downloaded without a failure has no line", row.status.isVisible)
            assertTrue(row.badge.isVisible)
            assertEquals(context.getString(R.string.text_plugin_downloaded), row.badge.text.toString())
            assertEquals(context.getString(R.string.text_plugin_download_cd_install, item.title), row.downloadButton.contentDescription)
            iconSizes["install"] = drawnIconSize(row)
            shot("downloaded")

            val reason = context.getString(R.string.text_install_failure_user_cancelled)
            downloads.push(item.packageName, PluginDownloadState.Downloaded(target, reason))
            assertTrue(row.status.isVisible)
            assertFalse(row.statusBar.isVisible)
            assertEquals(context.getString(R.string.text_plugin_download_not_installed_reason, reason), row.statusText.text.toString())
            assertEquals(context.getColor(R.color.dialog_button_caution), row.statusText.currentTextColor)
            shot("downloaded-not-installed")

            downloads.push(item.packageName, PluginDownloadState.Installing(target, waiting = false))
            assertEquals(Button.INSTALLING, holder.downloadPresentation.button)
            assertFalse("Nothing to tap while installing", row.downloadButton.isEnabled)
            assertNull("Only the ring shows while installing", row.downloadButton.drawable)
            assertTrue(row.ring.isVisible && row.ring.isIndeterminate)
            assertEquals(context.getString(R.string.text_plugin_download_installing), row.statusText.text.toString())
            assertRingWhole(row, "installing")
            shot("installing")

            downloads.push(item.packageName, PluginDownloadState.Failed(target, PluginDownloadFailure.Fetch(failure.copy(httpStatus = 503, message = "HTTP 503"))))
            assertEquals(Button.FAILURE, holder.downloadPresentation.button)
            assertTrue(row.downloadButton.isEnabled)
            assertFalse(row.ring.isVisible)
            assertEquals(context.getString(R.string.text_plugin_download_failed_reason, "HTTP 503"), row.statusText.text.toString())
            assertEquals(context.getString(R.string.text_plugin_download_cd_failure, item.title), row.downloadButton.contentDescription)
            iconSizes["failure"] = drawnIconSize(row)
            shot("failed")

            downloads.push(item.packageName, PluginDownloadState.Failed(target, PluginDownloadFailure.Package(PluginPackageProblem.NotAnApk)))
            assertEquals(context.getString(R.string.text_plugin_package_check_failed), row.statusText.text.toString())

            downloads.push(item.packageName, PluginDownloadState.Idle)
            assertEquals(Button.DOWNLOAD, holder.downloadPresentation.button)
            assertFalse(row.status.isVisible)
            assertFalse(row.ring.isVisible)
            assertFalse(row.badge.isVisible)

            // P8.2: the state icons are drawn at 24dp, but the stop icon of a download in an 18dp box inside the 28dp ring
            // (Q200, T100) and the filled install icon at 20dp (Q213).
            // zh-CN: P8.2: 状态图标的绘制尺寸为 24dp, 但下载中的停止图标位于 28dp 圆环内 18dp 的框中 (Q200, T100), 实心的安装图标为 20dp (Q213).
            iconSizes.forEach { (state, size) ->
                val expected = density * when (state) {
                    "cancel" -> 18
                    "install" -> 20
                    else -> 24
                }
                assertTrue("$state icon drawn at $size, expected $expected", abs(size.first - expected) <= 1.5f && abs(size.second - expected) <= 1.5f)
            }
            holder.recycle()
        }
        PluginCenterRowSheets.save(context, "p8.2-not-installed-states", shots)
    }

    @Test
    fun theUpdateButtonOfAnInstalledRowFollowsTheDownloadOfItsUpdate() {
        val shots = mutableListOf<Pair<String, Bitmap>>()
        val listener = RecordingListener()
        instrumentation.runOnMainSync {
            val downloads = FakeDownloads()
            val holder = holderFor(downloads, listener)
            val item = updatable("update")
            val target = target(item)
            val row = holder.itemView
            holder.bind(item)
            val cells = cellsOf(row)
            assertEquals("The cells are where they are in a row that is not installed",
                cells, cellsOf(holderFor(FakeDownloads()).also { it.bind(notInstalled("other")) }.itemView))
            assertTrue(row.updateButton.isVisible)
            assertUpdateTouchArea(row)
            assertEquals(context.getString(R.string.text_update), row.updateButton.text.toString())
            assertEquals(context.getString(R.string.text_updatable), row.badge.text.toString())
            assertFalse("An installed row keeps its switch on the right", row.downloadButton.isVisible)
            shots += "update" to PluginCenterRowSheets.render(context, row, width)

            downloads.push(item.packageName, PluginDownloadState.Downloading(target, 600_000L, 3_000_000L))
            assertEquals(context.getString(R.string.dialog_button_cancel_download), row.updateButton.text.toString())
            assertEquals(20, row.statusBar.progress)
            assertNull("No ring next to the switch", row.ring)
            assertEquals(cells, cellsOf(row))
            shots += "update-downloading-20" to PluginCenterRowSheets.render(context, row, width)

            downloads.push(item.packageName, PluginDownloadState.Downloaded(target))
            assertEquals(context.getString(R.string.text_install), row.updateButton.text.toString())
            assertEquals("The update marks itself downloaded", context.getString(R.string.text_plugin_downloaded), row.badge.text.toString())
            shots += "update-downloaded" to PluginCenterRowSheets.render(context, row, width)

            downloads.push(item.packageName, PluginDownloadState.Installing(target))
            assertFalse(row.updateButton.isEnabled)
            assertEquals(context.getString(R.string.text_plugin_download_installing), row.updateButton.text.toString())
            shots += "update-installing" to PluginCenterRowSheets.render(context, row, width)

            downloads.push(item.packageName, PluginDownloadState.Failed(target, PluginDownloadFailure.Package(PluginPackageProblem.NotAnApk)))
            assertEquals(context.getString(R.string.text_update), row.updateButton.text.toString())
            assertEquals(context.getColor(R.color.dialog_button_caution), row.updateButton.currentTextColor)
            assertEquals(context.getString(R.string.text_plugin_download_cd_failure, item.title), row.updateButton.contentDescription)
            // A tap reaches the page, which shows the failure details (actOnDownload). zh-CN: 点按交给页面, 由页面显示失败详情 (actOnDownload).
            assertTrue(row.updateButton.performClick())
            assertEquals(listOf("update ${item.packageName}"), listener.calls)
            assertEquals(cells, cellsOf(row))
            shots += "update-failed" to PluginCenterRowSheets.render(context, row, width)

            // A downloaded downgrade still says "Reinstall": it uninstalls first (P3.5). zh-CN: 已下载的降级仍显示 "重新安装": 需要先卸载 (P3.5).
            val downgrade = item.copy(requiresDowngradeReinstall = true)
            holder.bind(downgrade)
            downloads.push(item.packageName, PluginDownloadState.Downloaded(target))
            assertEquals(context.getString(R.string.text_reinstall), row.updateButton.text.toString())
            shots += "downgrade-downloaded" to PluginCenterRowSheets.render(context, row, width)
            holder.recycle()
        }
        PluginCenterRowSheets.save(context, "p8.3-update-states", shots)
    }

    /**
     * P8.4: "More" offers Settings (with a settings page), Update (with an update, appendix A Q92 / T49), Details and
     * Uninstall (installed), Details only for a plugin that is not installed (Q49 A); each item calls its row callback; the
     * text column opens the details; the accessibility stops come in the order text column, (with an update: the badge, the
     * version lines and the Update button where it shows,) main action, "More", and "More" names the plugin.
     * zh-CN: P8.4: "更多" 提供 设置 (有设置页时), 更新 (有更新时, 附录 A Q92 / T49), 详情与卸载 (已安装时), 未安装的插件只有 详情 (Q49 A);
     * 每一项调用其行回调; 文字列打开详情; 无障碍焦点顺序为 文字列, (有更新时: 提示文字, 版本两行与显示中的更新按钮,) 主操作, "更多", 且 "更多"
     * 的描述含插件名.
     */
    @Test
    fun moreOffersWhatAppliesAndTheStopsComeInOrder() {
        instrumentation.runOnMainSync {
            val plain = updatable("plain").copy(
                updatableVersionName = null, updatableVersionCode = null, updatableApkUrl = null, updatableApkSha256 = null, settings = null,
            )
            val cases = listOf(
                notInstalled("menu-a") to listOf(Entry.DETAILS),
                plain to listOf(Entry.DETAILS, Entry.UNINSTALL),
                updatable("menu-c") to listOf(Entry.SETTINGS, Entry.UPDATE, Entry.DETAILS, Entry.UNINSTALL),
            )
            cases.forEach { (item, expected) ->
                assertEquals(item.title, expected, PluginCenterRowMoreMenu.entriesOf(item))
                val listener = RecordingListener()
                val holder = holderFor(FakeDownloads(), listener)
                holder.bind(item)
                val row = holder.itemView
                layout(row)
                val more = row.findViewById<View>(R.id.more)
                assertTrue(more.isVisible)
                assertEquals(context.getString(R.string.text_plugin_more_cd, item.title), more.contentDescription)
                expected.forEach { PluginCenterRowMoreMenu.dispatch(it, item, listener) { error("Only a narrow cell has Enabled") } }
                assertEquals(
                    expected.map {
                        when (it) {
                            Entry.ENABLE, Entry.INSTALL -> error("Only a narrow cell has $it")
                            Entry.SETTINGS -> "settings"
                            Entry.UPDATE -> "update"
                            Entry.DETAILS -> "details"
                            Entry.UNINSTALL -> "uninstall"
                        } + " ${item.packageName}"
                    },
                    listener.calls,
                )
                listener.calls.clear()
                assertTrue(row.findViewById<View>(R.id.text_area).performClick())
                assertEquals(listOf("details ${item.packageName}"), listener.calls)

                val stops = accessibilityStops(row).map { it.id }
                val main = if (item.isInstalled) R.id.sw else R.id.download_button
                val update = item.isInstalled && item.isUpdatable
                val order = listOfNotNull(
                    R.id.text_area,
                    R.id.updatable_badge.takeIf { update },
                    R.id.version_lines.takeIf { update },
                    R.id.btn_update.takeIf { update && row.findViewById<View>(R.id.btn_update).isVisible },
                    main,
                    R.id.more,
                )
                assertEquals("${item.title}: stops ${stops.map { context.resources.getResourceEntryName(it) }}", order, stops.filter { it in order })
                assertEquals("No other stop between the text column and More", order, stops.dropWhile { it != R.id.text_area })
                holder.recycle()
            }
        }
    }

    /** The views TalkBack stops at, in tree order (the row has no traversal overrides). zh-CN: TalkBack 会停留的视图, 按树的顺序 (行没有遍历顺序的覆盖). */
    private fun accessibilityStops(root: View): List<View> {
        val stops = mutableListOf<View>()
        fun walk(view: View) {
            if (view.visibility != View.VISIBLE || view.importantForAccessibility == View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS) return
            if (view.importantForAccessibility != View.IMPORTANT_FOR_ACCESSIBILITY_NO && (view.isClickable || view.isFocusable)) stops += view
            if (view is ViewGroup) (0 until view.childCount).forEach { walk(view.getChildAt(it)) }
        }
        walk(root)
        return stops
    }

    @Test
    fun aRecycledRowDropsTheStateOfItsOldPlugin() {
        instrumentation.runOnMainSync {
            val downloads = FakeDownloads()
            val holder = holderFor(downloads)
            val a = notInstalled("a", 'a')
            val b = notInstalled("b", 'b')
            downloads.push(a.packageName, PluginDownloadState.Downloading(target(a), 400L, 1000L))
            holder.bind(a)
            assertEquals(Button.CANCEL, holder.downloadPresentation.button)
            holder.bind(a.copy(description = "rebound"))
            assertEquals("Binding the same plugin again keeps one observation", 1, downloads.observerCount(a.packageName))
            holder.recycle()
            assertEquals(0, downloads.observerCount(a.packageName))
            holder.bind(b)
            assertEquals(Button.DOWNLOAD, holder.downloadPresentation.button)
            assertFalse("The line of the old plugin is gone", holder.itemView.status.isVisible)
            downloads.push(a.packageName, PluginDownloadState.Downloading(target(a), 800L, 1000L))
            assertEquals("The old plugin's progress does not reach the row", Button.DOWNLOAD, holder.downloadPresentation.button)
            // Binding straight to another plugin (no recycle) moves the observation too. zh-CN: 不经回收直接绑定到其他插件同样转移观察.
            holder.bind(a)
            assertEquals(0, downloads.observerCount(b.packageName))
            assertEquals(1, downloads.observerCount(a.packageName))
            assertEquals(80, holder.itemView.statusBar.progress)
            holder.recycle()
        }
    }

    @Test
    fun scrolledRowsShowOnlyTheStatesOfTheirOwnPlugins() {
        instrumentation.runOnMainSync {
            val downloads = FakeDownloads()
            val items = (0 until 40).map { notInstalled("scroll$it", 'a' + (it % 20)) }
            items.forEachIndexed { index, item ->
                val target = target(item)
                when (index % 4) {
                    0 -> downloads.push(item.packageName, PluginDownloadState.Downloading(target, index * 10L, 1000L))
                    1 -> downloads.push(item.packageName, PluginDownloadState.Downloaded(target))
                    2 -> Unit
                    else -> downloads.push(item.packageName, PluginDownloadState.Failed(target, PluginDownloadFailure.Package(PluginPackageProblem.NotAnApk)))
                }
            }
            val adapter = PluginCenterItemAdapter(listener, downloads)
            // A list laid out by hand at a phone size: scrolling recycles its rows as on a screen.
            // zh-CN: 以手机尺寸手动布局的列表: 滚动时与屏幕上一样回收行.
            val list = RecyclerView(themed).apply {
                layoutManager = LinearLayoutManager(themed)
                itemAnimator = null
                this.adapter = adapter
            }
            adapter.submitList(items)
            val width = context.resources.displayMetrics.widthPixels
            val height = (640 * context.resources.displayMetrics.density).toInt()
            fun layout() {
                list.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                list.layout(0, 0, width, height)
            }
            layout()
            var checked = 0
            val seen = HashSet<String>()
            repeat(14) { step ->
                assertTrue("rows laid out at step $step", list.childCount > 0)
                for (i in 0 until list.childCount) {
                    val holder = list.getChildViewHolder(list.getChildAt(i)) as PluginCenterItemViewHolder
                    val item = adapter.items()[holder.bindingAdapterPosition]
                    val expected = PluginCenterRowDownloadPolicy.presentationOf(item, downloads.states[item.packageName] ?: PluginDownloadState.Idle)
                    assertEquals("step $step row ${item.packageName}", expected, holder.downloadPresentation)
                    seen += item.packageName
                    checked++
                }
                // A state of a plugin far away while scrolling: shown rows keep theirs. zh-CN: 滚动期间远处插件的状态变化: 显示中的行保持各自的状态.
                val far = items[(step * 7 + 20) % items.size]
                downloads.push(far.packageName, PluginDownloadState.Downloading(target(far), 999L, 1000L))
                list.scrollBy(0, if (step < 9) height / 2 else -height)
                layout()
            }
            assertTrue("rows checked: $checked, plugins seen: ${seen.size}", checked > 40 && seen.size >= 30)
            val observed = items.sumOf { downloads.observerCount(it.packageName) }
            assertTrue("Only bound rows observe ($observed)", observed <= list.childCount + 12)
        }
    }

    /**
     * Evidence of P8.1 / P8.2 (no assertion): the three kinds of rows and the download states at a phone width of 360dp,
     * light and dark, and at the font scales 0.85, 1.0 and 1.3 (files/pc2-p8/p8-rows-*.png).
     * zh-CN: P8.1 / P8.2 的证据 (不做断言): 三种行与下载各状态, 手机宽度 360dp, 浅色与深色, 以及字体缩放 0.85, 1.0, 1.3 (files/pc2-p8/p8-rows-*.png).
     */
    @Test
    fun captureEvidenceSheets() {
        val zh = Locale.SIMPLIFIED_CHINESE
        val looks = listOf(
            Look(locale = zh), Look(night = true, locale = zh), Look(locale = Locale.US),
            Look(fontScale = 0.85f, locale = zh), Look(fontScale = 1.3f, locale = zh),
        )
        instrumentation.runOnMainSync {
            looks.forEach { look ->
                val looked = PluginCenterRowSheets.themed(context, look)
                val width = PluginCenterRowSheets.widthPx(looked, 360)
                val downloads = FakeDownloads()
                val shots = mutableListOf<Pair<String, Bitmap>>()
                fun row(label: String, item: PluginCenterItem, state: PluginDownloadState? = null) {
                    state?.let { downloads.push(item.packageName, it) }
                    val holder = PluginCenterRowSheets.holder(looked, downloads)
                    holder.bind(item)
                    shots += label to PluginCenterRowSheets.render(looked, holder.itemView, width)
                    holder.recycle()
                }
                val a = { name: String, c: Char -> PluginCenterRowSheets.notInstalled(name, c) }
                val c = { name: String -> PluginCenterRowSheets.installedFull(name) }
                row("not installed", a("a1", 'a'))
                row("installed, no update, no settings", PluginCenterRowSheets.installedPlain("b1"))
                row("installed, off", PluginCenterRowSheets.installedPlain("b2").copy(isEnabled = false))
                row("installed, update and settings", c("c1"))
                a("a2", 'b').let { row("queued", it, PluginDownloadState.Queued(target(it))) }
                a("a3", 'c').let { row("downloading 40%", it, PluginDownloadState.Downloading(target(it), 16_720_058L, 41_800_144L)) }
                a("a4", 'd').let { row("paused 30%", it, PluginDownloadState.Partial(target(it), 12_540_043L, 41_800_144L)) }
                a("a5", 'e').let { row("downloaded", it, PluginDownloadState.Downloaded(target(it))) }
                a("a6", 'f').let { row("installing", it, PluginDownloadState.Installing(target(it), waiting = false)) }
                a("a7", 'g').let { row("failed", it, PluginDownloadState.Failed(target(it), PluginDownloadFailure.Package(PluginPackageProblem.NotAnApk))) }
                c("c2").let { row("update: downloading 40%", it, PluginDownloadState.Downloading(target(it), 4_920_000L, 12_300_000L)) }
                c("c3").let { row("update: downloaded", it, PluginDownloadState.Downloaded(target(it))) }
                c("c4").let { row("update: installing", it, PluginDownloadState.Installing(target(it), waiting = false)) }
                c("c5").let { row("update: failed", it, PluginDownloadState.Failed(target(it), PluginDownloadFailure.Package(PluginPackageProblem.NotAnApk))) }
                c("c6").copy(requiresDowngradeReinstall = true).let { row("downgrade", it) }
                val name = "p8-rows-" + listOfNotNull(if (look.night) "dark" else "light", "font${look.fontScale}", look.locale?.toLanguageTag()).joinToString("-")
                PluginCenterRowSheets.save(context, name, shots, "look: ${look.label}, width 360dp = $width px")
            }
        }
    }
}
