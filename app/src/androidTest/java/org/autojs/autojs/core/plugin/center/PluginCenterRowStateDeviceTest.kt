package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import me.zhanghai.android.materialprogressbar.MaterialProgressBar
import org.autojs.autojs.core.plugin.center.PluginCenterRowDownloadPolicy.Button
import org.autojs.autojs.core.plugin.center.download.PluginDownloadFailure
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState
import org.autojs.autojs.core.plugin.center.download.PluginDownloadTarget
import org.autojs.autojs.core.plugin.center.download.PluginPackageFetcher
import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream

/**
 * plugin-center P3.2 (D1, D7, T9): a Plugin Center row driven through every download state by a fake state source shows
 * the button, ring, progress line and "Downloaded" badge of that state, for a plugin that is not installed and for the
 * update of an installed one; a recycled row drops the observation of its old plugin, and rows scrolled through a real
 * RecyclerView never show the state of another plugin. Rendered rows are saved for the evidence (files/pc-p3/).
 *
 * zh-CN: plugin-center P3.2 (D1, D7, T9): 用假的状态来源驱动插件中心列表行经过每一种下载状态, 未安装插件与已安装插件的更新都显示该状态的按钮, 进度环,
 * 进度行与 "已下载" 徽标; 被回收的行放弃对旧插件的观察, 在真实 RecyclerView 中滚动的行从不显示其他插件的状态. 渲染后的行保存为证据 (files/pc-p3/).
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 */
class PluginCenterRowStateDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val themed = ContextThemeWrapper(context, context.applicationInfo.theme)

    /** A state source the test drives. zh-CN: 由测试驱动的状态来源. */
    private class FakeDownloads : PluginCenterRowDownloads {
        val states = HashMap<String, PluginDownloadState>()
        val observers = HashMap<String, MutableList<(PluginDownloadState) -> Unit>>()

        override fun observe(packageName: String, onState: (PluginDownloadState) -> Unit): AutoCloseable {
            observers.getOrPut(packageName) { mutableListOf() } += onState
            onState(states[packageName] ?: PluginDownloadState.Idle)
            return AutoCloseable { observers[packageName]?.remove(onState) }
        }

        fun push(packageName: String, state: PluginDownloadState) {
            states[packageName] = state
            observers[packageName]?.toList()?.forEach { it(state) }
        }

        fun observerCount(packageName: String) = observers[packageName]?.size ?: 0
    }

    private val listener = object : PluginCenterItemAdapter.Listener {
        override fun onInstall(item: PluginCenterItem) = Unit
        override fun onToggleEnable(item: PluginCenterItem, enabled: Boolean) = Unit
        override fun onUninstall(item: PluginCenterItem) = Unit
        override fun onDetails(item: PluginCenterItem) = Unit
        override fun onUpdate(item: PluginCenterItem) = Unit
        override fun onSettings(item: PluginCenterItem) = Unit
    }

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
    )

    private fun target(item: PluginCenterItem) = PluginCenterRowDownloadPolicy.releaseOf(item)!!.let {
        PluginDownloadTarget(item.packageName, it.key, it.versionCode, it.sizeBytes, it.url)
    }

    private val View.downloadButton get() = findViewById<ImageButton>(R.id.download_button)
    private val View.ring get() = findViewById<MaterialProgressBar>(R.id.download_ring)
    private val View.status get() = findViewById<View>(R.id.download_status)
    private val View.statusText get() = findViewById<TextView>(R.id.download_status_text)
    private val View.statusBar get() = findViewById<MaterialProgressBar>(R.id.download_status_progress)
    private val View.badge get() = findViewById<TextView>(R.id.updatable_badge)
    private val View.updateButton get() = findViewById<TextView>(R.id.btn_update)

    private fun holderFor(downloads: PluginCenterRowDownloads): PluginCenterItemViewHolder =
        PluginCenterItemAdapter(listener, downloads).onCreateViewHolder(FrameLayout(themed), 0)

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
            fun shot(label: String) {
                shots += label to render(row)
            }

            // Idle: the download button, no ring, no line, no badge. zh-CN: 空闲: 下载按钮, 无进度环, 无进度行, 无徽标.
            assertEquals(Button.DOWNLOAD, holder.downloadPresentation.button)
            assertTrue(row.downloadButton.isVisible && row.downloadButton.isEnabled)
            assertEquals(context.getString(R.string.text_plugin_download_cd_download, item.title), row.downloadButton.contentDescription)
            assertNull("The ring is inflated on its first use only", row.ring)
            assertNull("The progress line is inflated on its first use only", row.status)
            assertFalse(row.badge.isVisible)
            shot("idle")

            downloads.push(item.packageName, PluginDownloadState.Queued(target))
            assertEquals(Button.CANCEL, holder.downloadPresentation.button)
            assertTrue(row.ring.isVisible && row.ring.isIndeterminate)
            assertEquals(context.getString(R.string.text_plugin_download_queued), row.statusText.text.toString())
            assertFalse("Queued has no bar", row.statusBar.isVisible)
            assertEquals(context.getString(R.string.text_plugin_download_cd_cancel, item.title), row.downloadButton.contentDescription)

            downloads.push(item.packageName, PluginDownloadState.Downloading(target, 1_200_000L, 3_000_000L))
            assertTrue(row.ring.isVisible && !row.ring.isIndeterminate)
            assertEquals(40, row.ring.progress)
            assertTrue(row.statusBar.isVisible)
            assertEquals(40, row.statusBar.progress)
            assertTrue("The line shows downloaded / total", row.statusText.text.contains(" / "))
            shot("downloading-40")

            val failure = PluginPackageFetcher.Failure(PluginPackageFetcher.FailureKind.NETWORK, "Connection reset", target.url!!, "example.com")
            downloads.push(item.packageName, PluginDownloadState.Downloading(target, 1_200_000L, 3_000_000L, PluginDownloadState.Retry(1, 2, 2_000L, failure)))
            assertEquals(context.getString(R.string.text_download_retrying, 2, 1, 2), row.statusText.text.toString())

            downloads.push(item.packageName, PluginDownloadState.Verifying(target, 1_500_000L, 3_000_000L))
            assertEquals(Button.CANCEL, holder.downloadPresentation.button)
            assertEquals(50, row.statusBar.progress)
            assertTrue(row.statusText.text.startsWith(context.getString(R.string.text_plugin_download_verifying_progress, "", "").substringBefore(":")))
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
            assertTrue(row.ring.isVisible && row.ring.isIndeterminate)
            assertEquals(context.getString(R.string.text_plugin_download_installing), row.statusText.text.toString())
            shot("installing")

            downloads.push(item.packageName, PluginDownloadState.Failed(target, PluginDownloadFailure.Fetch(failure.copy(httpStatus = 503, message = "HTTP 503"))))
            assertEquals(Button.FAILURE, holder.downloadPresentation.button)
            assertTrue(row.downloadButton.isEnabled)
            assertFalse(row.ring.isVisible)
            assertEquals(context.getString(R.string.text_plugin_download_failed_reason, "HTTP 503"), row.statusText.text.toString())
            assertEquals(context.getString(R.string.text_plugin_download_cd_failure, item.title), row.downloadButton.contentDescription)
            shot("failed")

            downloads.push(item.packageName, PluginDownloadState.Failed(target, PluginDownloadFailure.Package(PluginPackageProblem.NotAnApk)))
            assertEquals(context.getString(R.string.text_plugin_package_check_failed), row.statusText.text.toString())

            downloads.push(item.packageName, PluginDownloadState.Idle)
            assertEquals(Button.DOWNLOAD, holder.downloadPresentation.button)
            assertFalse(row.status.isVisible)
            assertFalse(row.ring.isVisible)
            assertFalse(row.badge.isVisible)
            holder.recycle()
        }
        save("p3.2-not-installed-states", shots)
    }

    @Test
    fun theUpdateButtonOfAnInstalledRowFollowsTheDownloadOfItsUpdate() {
        val shots = mutableListOf<Pair<String, Bitmap>>()
        instrumentation.runOnMainSync {
            val downloads = FakeDownloads()
            val holder = holderFor(downloads)
            val item = updatable("update")
            val target = target(item)
            val row = holder.itemView
            holder.bind(item)
            assertTrue(row.updateButton.isVisible)
            assertEquals(context.getString(R.string.text_update), row.updateButton.text.toString())
            assertEquals(context.getString(R.string.text_updatable), row.badge.text.toString())
            assertFalse("An installed row keeps its switch on the right", row.downloadButton.isVisible)

            downloads.push(item.packageName, PluginDownloadState.Downloading(target, 600_000L, 3_000_000L))
            assertEquals(context.getString(R.string.dialog_button_cancel_download), row.updateButton.text.toString())
            assertEquals(20, row.statusBar.progress)
            assertNull("No ring next to the switch", row.ring)
            shots += "update-downloading-20" to render(row)

            downloads.push(item.packageName, PluginDownloadState.Downloaded(target))
            assertEquals(context.getString(R.string.text_install), row.updateButton.text.toString())
            assertEquals("The update marks itself downloaded", context.getString(R.string.text_plugin_downloaded), row.badge.text.toString())
            shots += "update-downloaded" to render(row)

            downloads.push(item.packageName, PluginDownloadState.Installing(target))
            assertFalse(row.updateButton.isEnabled)
            assertEquals(context.getString(R.string.text_plugin_download_installing), row.updateButton.text.toString())

            downloads.push(item.packageName, PluginDownloadState.Failed(target, PluginDownloadFailure.Package(PluginPackageProblem.NotAnApk)))
            assertEquals(context.getString(R.string.text_update), row.updateButton.text.toString())
            assertEquals(context.getColor(R.color.dialog_button_caution), row.updateButton.currentTextColor)

            // A downloaded downgrade still says "Reinstall": it uninstalls first (P3.5). zh-CN: 已下载的降级仍显示 "重新安装": 需要先卸载 (P3.5).
            val downgrade = item.copy(requiresDowngradeReinstall = true)
            holder.bind(downgrade)
            downloads.push(item.packageName, PluginDownloadState.Downloaded(target))
            assertEquals(context.getString(R.string.text_reinstall), row.updateButton.text.toString())
            holder.recycle()
        }
        save("p3.2-update-states", shots)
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

    private fun render(view: View): Bitmap {
        val width = context.resources.displayMetrics.widthPixels
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        return Bitmap.createBitmap(view.measuredWidth, view.measuredHeight, Bitmap.Config.ARGB_8888).also {
            Canvas(it).apply {
                drawColor(context.getColor(R.color.window_background))
                view.draw(this)
            }
        }
    }

    /** Stacks the rendered rows into one PNG under files/pc-p3/ for the evidence. zh-CN: 把渲染的行竖排成一张 PNG 存到 files/pc-p3/ 作为证据. */
    private fun save(name: String, shots: List<Pair<String, Bitmap>>) {
        if (shots.isEmpty()) return
        val gap = 6
        val width = shots.maxOf { it.second.width }
        val height = shots.sumOf { it.second.height + gap }
        val sheet = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(sheet).apply {
            drawColor(Color.GRAY)
            var y = 0
            shots.forEach { (_, bitmap) ->
                drawBitmap(bitmap, 0f, y.toFloat(), null)
                y += bitmap.height + gap
            }
        }
        val dir = File(context.filesDir, "pc-p3").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(dir, "$name.txt").writeText(shots.joinToString("\n") { it.first })
    }
}
