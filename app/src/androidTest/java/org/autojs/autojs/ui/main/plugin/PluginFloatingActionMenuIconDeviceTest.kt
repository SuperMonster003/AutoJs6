package org.autojs.autojs.ui.main.plugin

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs6.R
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

/**
 * plugin-center P8.6 (R5, T30): the five items of the floating action menu of the home "Plugins" tab, built as the menu
 * builds them, have glyphs of about the same height: the bounding boxes of the drawn glyphs differ by 2dp at most, in the
 * light and the dark theme. Rendered menus and the measured heights are saved for the evidence (files/pc2-p8/).
 *
 * zh-CN: plugin-center P8.6 (R5, T30): 主页 "插件" 标签页浮动按钮菜单的五项按菜单自身的方式构建, 其图形高度基本一致: 绘制出的图形外接框高度相差不超过 2dp,
 * 浅色与深色主题均如此. 渲染的菜单与测得的高度保存为证据 (files/pc2-p8/).
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
class PluginFloatingActionMenuIconDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext

    private val labels = intArrayOf(
        R.string.text_more,
        R.string.text_plugin_center,
        R.string.text_install_from_third_party_plugin_library,
        R.string.text_install_from_official_plugin_library,
        R.string.text_plugin_install_wizard,
    )

    @Test
    fun theFiveMenuIconsLookTheSameSizeInBothThemes() {
        val report = StringBuilder()
        listOf(false, true).forEach { night ->
            instrumentation.runOnMainSync {
                val themed = themed(night)
                val density = themed.resources.displayMetrics.density
                val shots = mutableListOf<Pair<String, Bitmap>>()
                val heights = PluginFloatingActionMenu.ICONS.mapIndexed { index, icon ->
                    val item = LayoutInflater.from(themed).inflate(R.layout.item_floating_action_menu, FrameLayout(themed), false)
                    val fab = item.findViewById<ImageView>(R.id.floating_action_button)
                    fab.setImageResource(icon)
                    item.findViewById<TextView>(R.id.label).setText(labels[index])
                    val width = (360 * density).toInt()
                    item.measure(
                        View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                    )
                    item.layout(0, 0, item.measuredWidth, item.measuredHeight)
                    val bitmap = Bitmap.createBitmap(item.measuredWidth, item.measuredHeight, Bitmap.Config.ARGB_8888)
                    Canvas(bitmap).apply {
                        drawColor(themed.getColor(R.color.window_background))
                        item.draw(this)
                    }
                    val fabRect = Rect(0, 0, fab.width, fab.height).also { (item as ViewGroup).offsetDescendantRectToMyCoords(fab, it) }
                    val height = glyphHeight(bitmap, fabRect, density) / density
                    shots += "%s: glyph %.1f dp".format(themed.getString(labels[index]), height) to bitmap
                    height
                }
                val spread = heights.max() - heights.min()
                report.append(if (night) "dark" else "light").append(": ")
                    .append(heights.joinToString { "%.2f".format(it) }).append(" dp, spread %.2f dp\n".format(spread))
                save(themed, "p8.6-fab-menu-${if (night) "dark" else "light"}", shots, report.toString())
                assertTrue("The glyph heights differ by 2dp at most: $report", spread <= 2f)
                assertTrue("The plug is no longer the small one (about 12dp): $report", heights[1] >= 16f)
            }
        }
    }

    /**
     * The height of the glyph drawn in the 24dp icon box at the center of [fab]: the rows whose pixels differ from the
     * button color sampled above the box.
     * zh-CN: 绘制在 [fab] 中心 24dp 图标框内的图形高度: 像素与图标框上方取样的按钮颜色不同的行.
     */
    private fun glyphHeight(bitmap: Bitmap, fab: Rect, density: Float): Float {
        val half = (12 * density).toInt() + 2
        val background = bitmap.getPixel(fab.centerX(), fab.centerY() - half - (4 * density).toInt())
        var top = Int.MAX_VALUE
        var bottom = Int.MIN_VALUE
        for (y in fab.centerY() - half..fab.centerY() + half) {
            for (x in fab.centerX() - half..fab.centerX() + half) {
                if (differs(bitmap.getPixel(x, y), background)) {
                    top = minOf(top, y)
                    bottom = maxOf(bottom, y)
                }
            }
        }
        return if (top > bottom) 0f else (bottom - top + 1).toFloat()
    }

    private fun differs(a: Int, b: Int): Boolean =
        abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b)) > 96

    private fun themed(night: Boolean): Context {
        val config = Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    (if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
        }
        return ContextThemeWrapper(context.createConfigurationContext(config), context.applicationInfo.theme)
    }

    private fun save(context: Context, name: String, shots: List<Pair<String, Bitmap>>, notes: String) {
        val density = context.resources.displayMetrics.density
        val labelHeight = (18 * density).toInt()
        val width = shots.maxOf { it.second.width }
        val sheet = Bitmap.createBitmap(width, shots.sumOf { it.second.height + labelHeight }, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 12 * density }
        Canvas(sheet).apply {
            drawColor(Color.DKGRAY)
            var y = 0
            shots.forEach { (label, bitmap) ->
                drawText(label, 6 * density, y + labelHeight - 5 * density, paint)
                y += labelHeight
                drawBitmap(bitmap, 0f, y.toFloat(), null)
                y += bitmap.height
            }
        }
        val dir = File(this.context.filesDir, "pc2-p8").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(dir, "$name.txt").writeText(notes)
    }
}
