package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState
import org.autojs.autojs.core.plugin.center.download.PluginDownloadTarget
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.PluginCenterRecyclerViewItemBinding
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * Renders Plugin Center rows for the evidence of plugin-center P8 (pc2-p8-rows): rows of a given width (dp), night mode,
 * font scale and locale, stacked with a label into one PNG under files/pc2-p8/. Shared by the device tests of the rows.
 *
 * zh-CN: 为 plugin-center P8 (pc2-p8-rows) 的证据渲染插件中心列表行: 按给定宽度 (dp), 夜间模式, 字体缩放与语言渲染行, 连同标签竖排成一张 PNG,
 * 存到 files/pc2-p8/. 列表行的各设备测试共用.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
internal object PluginCenterRowSheets {

    /** A state source the test drives. zh-CN: 由测试驱动的状态来源. */
    class FakeDownloads : PluginCenterRowDownloads {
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

    /** Records the row callbacks. zh-CN: 记录行回调. */
    class RecordingListener : PluginCenterItemAdapter.Listener {
        val calls = mutableListOf<String>()
        override fun onInstall(item: PluginCenterItem) = record("install", item)
        override fun onToggleEnable(item: PluginCenterItem, enabled: Boolean) = record("toggle:$enabled", item)
        override fun onUninstall(item: PluginCenterItem) = record("uninstall", item)
        override fun onDetails(item: PluginCenterItem) = record("details", item)
        override fun onUpdate(item: PluginCenterItem) = record("update", item)
        override fun onSettings(item: PluginCenterItem) = record("settings", item)
        private fun record(name: String, item: PluginCenterItem) {
            calls += "$name ${item.packageName}"
        }
    }

    data class Look(val night: Boolean = false, val fontScale: Float = 1f, val locale: Locale? = null) {
        val label: String
            get() = listOfNotNull(if (night) "dark" else "light", "font $fontScale", locale?.toLanguageTag()).joinToString(", ")
    }

    fun themed(base: Context, look: Look): Context {
        val config = Configuration(base.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    (if (look.night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
            fontScale = look.fontScale
            look.locale?.let { setLocale(it) }
        }
        val configured = base.createConfigurationContext(config)
        return ContextThemeWrapper(configured, base.applicationInfo.theme)
    }

    fun sha(c: Char) = c.toString().repeat(64)

    fun target(item: PluginCenterItem) = PluginCenterRowDownloadPolicy.releaseOf(item)!!.let {
        PluginDownloadTarget(item.packageName, it.key, it.versionCode, it.sizeBytes, it.url)
    }

    /** A plugin that is not installed, with a long title. zh-CN: 未安装的插件, 标题较长. */
    fun notInstalled(name: String = "ocr", c: Char = 'a') = PluginCenterItem(
        title = "Paddle OCR (PP-OCRv6 Medium)", packageName = "org.example.p8.$name", versionName = "1.2.0", versionCode = 12L,
        versionDate = "2026/11/16", isInstalled = false, author = "SuperMonster003",
        description = "Optical character recognition with PP-OCRv6 models, for Chinese, English and 80 more languages",
        installableApkUrl = "https://example.com/$name-12.apk", installableApkSha256 = sha(c), installableApkSizeBytes = 41_800_144L,
    )

    /** An installed plugin without an update or a settings page. zh-CN: 已安装, 无更新也无设置页的插件. */
    fun installedPlain(name: String = "pinyin") = PluginCenterItem(
        title = "Pinyin4j", packageName = "org.example.p8.$name", versionName = "1.4.0", versionCode = 40L, versionDate = "2026/10/28",
        isInstalled = true, isEnabled = true, author = "SuperMonster003",
        description = "Converts Chinese characters to Pinyin for scripts",
    )

    /** An installed plugin with an update and a settings page. zh-CN: 已安装, 有更新且有设置页的插件. */
    fun installedFull(name: String = "macaw") = PluginCenterItem(
        title = "3-Macaw Speech", packageName = "org.example.p8.$name", versionName = "1.5.0", versionCode = 180L, versionDate = "2026/10/30",
        isInstalled = true, isEnabled = true, author = "SuperMonster003",
        description = "Speech recognition and synthesis on the device, with downloadable voice models",
        updatableVersionName = "1.6.0", updatableVersionCode = 191L, updatableVersionDate = "2026/11/07",
        updatableApkUrl = "https://example.com/$name-191.apk", updatableApkSha256 = sha('u'), updatableApkSizeBytes = 12_300_000L,
        settings = PluginCenterItemSettings(),
    )

    /** Inflates [layout] (the row or a variant with the same ids) into a holder. zh-CN: 把 [layout] (行或 id 相同的变体) inflate 为 holder. */
    fun holder(
        context: Context,
        downloads: PluginCenterRowDownloads,
        listener: PluginCenterItemAdapter.Listener = RecordingListener(),
        layout: Int = R.layout.plugin_center_recycler_view_item,
    ): PluginCenterItemViewHolder {
        val view = LayoutInflater.from(context).inflate(layout, FrameLayout(context), false)
        return PluginCenterItemViewHolder(PluginCenterRecyclerViewItemBinding.bind(view), listener, downloads)
    }

    fun layout(view: View, widthPx: Int) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
    }

    fun render(context: Context, view: View, widthPx: Int): Bitmap {
        layout(view, widthPx)
        return Bitmap.createBitmap(view.measuredWidth, view.measuredHeight, Bitmap.Config.ARGB_8888).also {
            Canvas(it).apply {
                drawColor(context.getColor(R.color.window_background))
                view.draw(this)
            }
        }
    }

    fun widthPx(context: Context, widthDp: Int) = (widthDp * context.resources.displayMetrics.density).toInt()

    /** Stacks labeled shots into files/pc2-p8/[name].png and the labels into [name].txt. zh-CN: 把带标签的图竖排存为 files/pc2-p8/[name].png, 标签存为 [name].txt. */
    fun save(context: Context, name: String, shots: List<Pair<String, Bitmap>>, notes: String = ""): File {
        val density = context.resources.displayMetrics.density
        val labelHeight = (18 * density).toInt()
        val gap = (2 * density).toInt().coerceAtLeast(2)
        val width = shots.maxOf { it.second.width }
        val height = shots.sumOf { it.second.height + labelHeight + gap }
        val sheet = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 12 * density }
        Canvas(sheet).apply {
            drawColor(Color.DKGRAY)
            var y = 0
            shots.forEach { (label, bitmap) ->
                drawText(label, 6 * density, y + labelHeight - 5 * density, paint)
                y += labelHeight
                drawBitmap(bitmap, 0f, y.toFloat(), null)
                y += bitmap.height + gap
            }
        }
        val dir = File(context.filesDir, "pc2-p8").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(dir, "$name.txt").writeText(shots.joinToString("\n") { "${it.first}: ${it.second.width} x ${it.second.height} px" } + "\n" + notes)
        return File(dir, "$name.png")
    }
}
