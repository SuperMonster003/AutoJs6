package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import org.autojs.autojs.core.plugin.center.PluginCenterRowCompaction.Width
import org.autojs.autojs.core.plugin.center.PluginCenterRowSheets.FakeDownloads
import org.autojs.autojs.core.plugin.center.PluginCenterRowSheets.Look
import org.autojs.autojs.core.plugin.center.PluginCenterRowSheets.RecordingListener
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState
import org.autojs.autojs.core.plugin.center.selection.PluginCenterSelectionToolbar
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.autojs.autojs.ui.widget.ColumnGridDividers
import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The extra requests 2 and 3 of 2026-11-18 and the narrow cells of 2026-11-19 (docs/plugin-center/ROADMAP.md section 9):
 * the ring of a row that downloads or installs (Q200, T100), the lines of the columns (Q202, T101), the press of the
 * whole cell (Q201, T102), the three widths with the small title icon (Q209, Q214, Q215, T111, T112), the state icons of
 * a narrow cell (T104) and the smaller install icon (Q213); plus screenshots of the real pages for the evidence.
 *
 * zh-CN: 2026-11-18 追加需求第 2, 3 项与 2026-11-19 的窄单元格 (docs/plugin-center/ROADMAP.md 第 9 节): 下载或安装中行的圆环 (Q200, T100),
 * 多列的线条 (Q202, T101), 整个单元格的按压 (Q201, T102), 三档宽度与标题前的小图标 (Q209, Q214, Q215, T111, T112), 窄单元格的状态图标 (T104)
 * 与缩小的安装图标 (Q213); 另有供证据使用的真实页面截图.
 *
 * Created by Claude (Opus 5.5) on Nov 18, 2026.
 */
@RunWith(AndroidJUnit4::class)
class PluginCenterRowPolishDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val density get() = context.resources.displayMetrics.density

    private fun px(dp: Float) = (dp * density).roundToInt()

    /** Visible up to [root] (rows are laid out without a window). zh-CN: 到 [root] 为止各层可见 (行在没有窗口的情况下布局). */
    private fun View.shownIn(root: View): Boolean {
        var view: View? = this
        while (view != null) {
            if (view.visibility != View.VISIBLE) return false
            if (view === root) return true
            view = view.parent as? View
        }
        return false
    }

    private fun View.boxIn(root: View): Rect = Rect(0, 0, width, height).also { (root as ViewGroup).offsetDescendantRectToMyCoords(this, it) }

    /** Where the image of [button] is drawn, in [root]. zh-CN: [button] 的图片在 [root] 中的绘制位置. */
    private fun imageIn(button: ImageButton, root: View): RectF {
        val bounds = RectF(button.drawable.bounds)
        button.imageMatrix.mapRect(bounds)
        val box = button.boxIn(root)
        bounds.offset((box.left + button.paddingLeft).toFloat(), (box.top + button.paddingTop).toFloat())
        return bounds
    }

    private fun near(label: String, expected: Float, actual: Float, tolerance: Float = 1.5f) =
        assertTrue("$label: expected $expected, got $actual", abs(expected - actual) <= tolerance)

    /**
     * Q200, T100 and Q213: in a row the ring is 28dp, inside the 36dp button and the cell, the stop icon a 9dp square in the
     * center (an 18dp box), the install icon 20dp and the download icon 24dp; in a narrow cell (T104) the state icon at the
     * end of the title is 20dp (the ring too, the stop icon in a 12dp box, the install icon 15dp), centered above "More",
     * and leaves the height of the title line as it is.
     * zh-CN: Q200, T100 与 Q213: 行中的圆环为 28dp, 位于 36dp 按钮与单元格之内, 停止图标为居中的 9dp 方块 (18dp 的框), 安装图标 20dp, 下载图标 24dp;
     * 窄单元格中 (T104) 标题末尾的状态图标为 20dp (圆环同样, 停止图标在 12dp 的框中, 安装图标 15dp), 位于 "更多" 的正上方, 不改变标题行的高度.
     */
    @Test
    fun theRingsAndIconsKeepTheirSizesAndCenters() {
        instrumentation.runOnMainSync {
            listOf(Look(locale = Locale.SIMPLIFIED_CHINESE), Look(night = true, locale = Locale.US)).forEach { look ->
                val looked = PluginCenterRowSheets.themed(context, look)
                val items = listOf(
                    PluginCenterRowSheets.notInstalled("ring-a", 'a'),
                    PluginCenterRowSheets.notInstalled("ring-b", 'b'),
                    PluginCenterRowSheets.notInstalled("ring-c", 'c'),
                    PluginCenterRowSheets.notInstalled("ring-d", 'd'),
                    PluginCenterRowSheets.notInstalled("ring-e", 'e'),
                )
                val downloads = FakeDownloads().apply {
                    push(items[1].packageName, PluginDownloadState.Downloading(PluginCenterRowSheets.target(items[1]), 16_720_000L, 41_800_144L))
                    push(items[2].packageName, PluginDownloadState.Installing(PluginCenterRowSheets.target(items[2])))
                    push(items[3].packageName, PluginDownloadState.Queued(PluginCenterRowSheets.target(items[3])))
                    push(items[4].packageName, PluginDownloadState.Downloaded(PluginCenterRowSheets.target(items[4])))
                }
                val labels = listOf("download", "downloading", "installing", "queued", "downloaded")
                items.forEachIndexed { index, item ->
                    // A row of 360dp. zh-CN: 360dp 的行.
                    val holder = PluginCenterRowSheets.holder(looked, downloads)
                    holder.bind(item)
                    val row = holder.itemView
                    PluginCenterRowSheets.layout(row, PluginCenterRowSheets.widthPx(looked, 360))
                    val label = "${look.locale?.language} 360dp ${labels[index]}"
                    val button = row.findViewById<ImageButton>(R.id.download_button)
                    val buttonBox = button.boxIn(row)
                    near("$label: button 36dp", px(36f).toFloat(), buttonBox.width().toFloat())
                    val ring = row.findViewById<View?>(R.id.download_ring)?.takeIf { it.isVisible }
                    assertEquals("$label: ring shown", labels[index] in listOf("downloading", "installing", "queued"), ring != null)
                    ring?.boxIn(row)?.let { box ->
                        near("$label: ring 28dp", px(28f).toFloat(), box.width().toFloat())
                        near("$label: ring centered x", buttonBox.exactCenterX(), box.exactCenterX())
                        near("$label: ring centered y", buttonBox.exactCenterY(), box.exactCenterY())
                        assertTrue("$label: ring inside the cell", Rect(0, 0, row.width, row.height).contains(box))
                    }
                    if (button.drawable != null) {
                        val image = imageIn(button, row)
                        val expected = when (labels[index]) {
                            "downloading", "queued" -> 18f
                            "downloaded" -> 20f
                            else -> 24f
                        }
                        near("$label: icon ${expected}dp", px(expected).toFloat(), image.width())
                        near("$label: icon centered x", buttonBox.exactCenterX(), image.centerX())
                        near("$label: icon centered y", buttonBox.exactCenterY(), image.centerY())
                    }
                    holder.recycle()

                    // A narrow cell of 180dp. zh-CN: 180dp 的窄单元格.
                    val narrow = PluginCenterRowSheets.holder(looked, downloads)
                    narrow.bind(item)
                    val cell = narrow.itemView
                    PluginCenterRowSheets.layout(cell, PluginCenterRowSheets.widthPx(looked, 180))
                    val narrowLabel = "${look.locale?.language} 180dp ${labels[index]}"
                    assertTrue(narrow.isNarrow)
                    val status = cell.findViewById<View>(R.id.title_status)
                    assertTrue("$narrowLabel: state icon shown", status.isVisible)
                    val statusButton = cell.findViewById<ImageButton>(R.id.title_status_button)
                    val more = cell.findViewById<View>(R.id.more).boxIn(cell)
                    val statusBox = statusButton.boxIn(cell)
                    near("$narrowLabel: state icon above the center of More", more.exactCenterX(), statusBox.exactCenterX())
                    near("$narrowLabel: state icon 20dp high", px(20f).toFloat(), statusBox.height().toFloat())
                    val titleRow = cell.findViewById<View>(R.id.title_row)
                    val title = cell.findViewById<View>(R.id.title)
                    val titleIcon = cell.findViewById<View>(R.id.title_icon)
                    assertEquals("$narrowLabel: the title line keeps its height", maxOf(title.height, if (titleIcon.isVisible) titleIcon.height else 0), titleRow.height)
                    val titleRing = cell.findViewById<View?>(R.id.title_ring)?.takeIf { it.isVisible }
                    assertEquals("$narrowLabel: ring shown", labels[index] in listOf("downloading", "installing", "queued"), titleRing != null)
                    titleRing?.boxIn(cell)?.let { box ->
                        near("$narrowLabel: ring 20dp", px(20f).toFloat(), box.width().toFloat())
                        near("$narrowLabel: ring centered", statusBox.exactCenterX(), box.exactCenterX())
                    }
                    if (statusButton.drawable != null) {
                        val image = imageIn(statusButton, cell)
                        val expected = when (labels[index]) {
                            "downloading", "queued" -> 12f
                            "downloaded" -> 15f
                            else -> 20f
                        }
                        near("$narrowLabel: icon ${expected}dp high", px(expected).toFloat(), image.height())
                        near("$narrowLabel: icon centered x", statusBox.exactCenterX(), image.centerX())
                        near("$narrowLabel: icon centered y", statusBox.exactCenterY(), image.centerY())
                    }
                    assertNull("$narrowLabel: no progress or state line", cell.findViewById<View?>(R.id.download_status)?.takeIf { it.isVisible })
                    assertFalse("$narrowLabel: no Downloaded badge", cell.findViewById<View>(R.id.updatable_badge).isVisible)
                    narrow.recycle()
                }
            }
        }
    }

    /**
     * Q201, T102: a tap anywhere in the cell that no button takes opens the details, and the cell shows the press of the
     * text column over its whole area; the text column stays the accessibility stop.
     * zh-CN: Q201, T102: 点按单元格中没有按钮接收的任何位置都打开详情, 文字列被按下时整个单元格显示按压效果; 文字列仍是无障碍焦点.
     */
    @Test
    fun theWholeCellOpensTheDetailsAndShowsThePress() {
        instrumentation.runOnMainSync {
            val looked = PluginCenterRowSheets.themed(context, Look())
            val listener = RecordingListener()
            val holder = PluginCenterRowSheets.holder(looked, FakeDownloads(), listener)
            val item = PluginCenterRowSheets.installedPlain("press")
            holder.bind(item)
            val row = holder.itemView
            PluginCenterRowSheets.layout(row, PluginCenterRowSheets.widthPx(looked, 360))
            val textArea = row.findViewById<View>(R.id.text_area)
            assertNotNull("The cell has the press foreground", row.foreground)
            assertNull("The text column has no press of its own", textArea.background)
            assertEquals("The cell is no accessibility stop", View.IMPORTANT_FOR_ACCESSIBILITY_NO, row.importantForAccessibility)
            assertTrue(row.performClick())
            assertTrue(textArea.performClick())
            assertEquals(listOf("details ${item.packageName}", "details ${item.packageName}"), listener.calls)
            assertFalse(android.R.attr.state_pressed in row.drawableState)
            textArea.isPressed = true
            assertTrue("The cell takes on the press of the text column", android.R.attr.state_pressed in row.drawableState)
            textArea.isPressed = false
            assertFalse(android.R.attr.state_pressed in row.drawableState)
            // A button keeps its press to itself. zh-CN: 按钮的按下状态只属于它自己.
            row.findViewById<View>(R.id.more).isPressed = true
            assertFalse("More does not press the cell", android.R.attr.state_pressed in row.drawableState)
            holder.recycle()
        }
    }

    /**
     * Q202, T101: in two or more columns the line under a cell leaves 16dp free at both ends and the line between columns
     * 12dp at the top and the bottom; a single column keeps the full lines.
     * zh-CN: Q202, T101: 两列及以上时单元格下方的横线两端各留 16dp, 列间竖线上下各留 12dp; 单列保持通栏的线.
     */
    @Test
    fun theLinesOfColumnsStopShortOfTheCellEdges() {
        instrumentation.runOnMainSync {
            listOf(2, 1).forEach { columns ->
                val list = RecyclerView(context).apply {
                    layoutManager = GridLayoutManager(context, columns)
                    itemAnimator = null
                    adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = object : RecyclerView.ViewHolder(
                            View(parent.context).apply { layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(100f)) },
                        ) {}

                        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
                        override fun getItemCount() = 4
                    }
                }
                val decoration = ColumnGridDividers(context, R.style.AppTheme, insetInColumns = true)
                list.addItemDecoration(decoration)
                val width = px(600f)
                list.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(px(500f), View.MeasureSpec.EXACTLY))
                list.layout(0, 0, width, px(500f))
                val bitmap = Bitmap.createBitmap(width, px(500f), Bitmap.Config.ARGB_8888)
                decoration.onDraw(Canvas(bitmap), list, RecyclerView.State())
                val first = list.getChildAt(0)
                val bounds = Rect().also { list.getDecoratedBoundsWithMargins(first, it) }
                val lineY = bounds.bottom - 1
                fun drawn(x: Int, y: Int) = Color.alpha(bitmap.getPixel(x, y)) > 0
                if (columns == 2) {
                    assertFalse("No line within 16dp of the start", drawn(bounds.left + px(15f), lineY))
                    assertTrue("A line after 16dp", drawn(bounds.left + px(17f), lineY))
                    assertFalse("No line within 16dp of the end", drawn(bounds.right - px(15f), lineY))
                    val lineX = bounds.right - 1
                    assertFalse("No line between columns within 12dp of the top", drawn(lineX, bounds.top + px(11f)))
                    assertTrue("A line between columns after 12dp", drawn(lineX, bounds.top + px(13f)))
                    assertFalse("No line between columns within 12dp of the bottom", drawn(lineX, bounds.bottom - px(11f)))
                } else {
                    assertTrue("A single column: the line from the start", drawn(bounds.left + 1, lineY))
                    assertTrue("A single column: the line to the end", drawn(bounds.right - 2, lineY))
                }
                bitmap.recycle()
            }
        }
    }

    /**
     * Maintainer, 2026-11-22: the last cell of a row that is not full has the line on its end side as the cells above it
     * (9 cells in 4 columns: the ninth), a cell in the last column has none, and RTL draws the line on the left.
     * zh-CN: 维护者 2026-11-22: 没有排满的一行里, 最后一个单元格与上方的单元格一样在末端一侧有竖线 (4 列 9 个单元格时为第 9 个), 最后一列的
     * 单元格没有, RTL 下竖线在左侧.
     */
    @Test
    fun theLastCellOfARowThatIsNotFullHasTheLineAtItsEnd() {
        instrumentation.runOnMainSync {
            listOf(false, true).forEach { rtl ->
                val list = RecyclerView(context).apply {
                    layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
                    layoutManager = GridLayoutManager(context, 4)
                    itemAnimator = null
                    adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = object : RecyclerView.ViewHolder(
                            View(parent.context).apply { layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(100f)) },
                        ) {}

                        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
                        override fun getItemCount() = 9
                    }
                }
                val decoration = ColumnGridDividers(context, R.style.AppTheme, insetInColumns = true)
                list.addItemDecoration(decoration)
                val width = px(800f)
                val height = px(500f)
                list.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                list.layout(0, 0, width, height)
                assertEquals("All nine cells are laid out", 9, list.childCount)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                decoration.onDraw(Canvas(bitmap), list, RecyclerView.State())
                fun lineAtEnd(position: Int): Boolean {
                    val cell = list.findViewHolderForAdapterPosition(position)!!.itemView
                    val bounds = Rect().also { list.getDecoratedBoundsWithMargins(cell, it) }
                    val x = if (rtl) bounds.left else bounds.right - 1
                    return Color.alpha(bitmap.getPixel(x.coerceIn(0, width - 1), bounds.centerY())) > 0
                }
                val label = if (rtl) "RTL" else "LTR"
                assertTrue("$label: a cell with a neighbour has the line", lineAtEnd(4))
                assertTrue("$label: the ninth cell, alone in its row, has the line", lineAtEnd(8))
                assertFalse("$label: a cell of the last column has no line", lineAtEnd(3))
                assertFalse("$label: nor the one above the empty part of the last row", lineAtEnd(7))
                bitmap.recycle()
            }
        }
    }

    /**
     * Q209, Q214, Q215, T111, T112: a cell of 360dp shows the large icon, 320 and 300dp a 22dp icon before the title, 180dp
     * an 18dp one; the small icon starts 2dp before the texts, takes no taps, shows the image of the large one and is
     * desaturated with it while the plugin is off; a narrow cell ends 4dp closer to its edge and keeps "More" centered on
     * the version and author lines as every cell does (T110).
     * zh-CN: Q209, Q214, Q215, T111, T112: 360dp 的单元格显示大图标, 320 与 300dp 在标题前显示 22dp 的小图标, 180dp 为 18dp; 小图标比文字靠前 2dp,
     * 不接收点按, 显示大图标的图片, 插件关闭时与之一同去色; 窄单元格末端向边缘靠近 4dp, 与所有单元格一样让 "更多" 相对版本与作者行垂直居中 (T110).
     */
    @Test
    fun theThreeWidthsAndTheSmallTitleIcon() {
        instrumentation.runOnMainSync {
            val looked = PluginCenterRowSheets.themed(context, Look())
            listOf(
                PluginCenterRowSheets.installedPlain("width-a"),
                PluginCenterRowSheets.installedFull("width-b"),
                PluginCenterRowSheets.installedPlain("width-c").copy(isEnabled = false),
            ).forEach { item ->
                listOf(360 to Width.WIDE, 320 to Width.COMPACT, 300 to Width.COMPACT, 180 to Width.NARROW).forEach { (widthDp, expected) ->
                    val holder = PluginCenterRowSheets.holder(looked, FakeDownloads())
                    holder.bind(item)
                    val row = holder.itemView
                    PluginCenterRowSheets.layout(row, PluginCenterRowSheets.widthPx(looked, widthDp))
                    val label = "${item.packageName} ${widthDp}dp"
                    assertEquals(label, expected, holder.widthClass)
                    val icon = row.findViewById<View>(R.id.icon)
                    val small = row.findViewById<PluginIconView>(R.id.title_icon)
                    assertEquals("$label: large icon", expected == Width.WIDE, icon.isVisible)
                    assertEquals("$label: small icon", expected != Width.WIDE, small.isVisible)
                    val textArea = row.findViewById<View>(R.id.text_area)
                    if (expected != Width.WIDE) {
                        near("$label: small icon size", px(if (expected == Width.NARROW) 18f else 22f).toFloat(), small.width.toFloat())
                        val version = row.findViewById<View>(R.id.version_info).boxIn(row)
                        near("$label: small icon 2dp before the texts", (version.left - px(2f)).toFloat(), small.boxIn(row).left.toFloat())
                        assertFalse("$label: the small icon takes no taps", small.isClickable)
                        assertNotNull("$label: the small icon shows the image", small.drawable)
                        assertEquals("$label: the texts start at the inset of the row", row.paddingStart, textArea.left)
                    }
                    assertEquals("$label: end padding", px(if (expected == Width.NARROW) 4f else 8f), row.paddingEnd)
                    val more = row.findViewById<View>(R.id.more).boxIn(row)
                    val middle = row.findViewById<View>(R.id.item_middle_area).boxIn(row)
                    near("$label: More centered on the version and author lines", middle.exactCenterY(), more.exactCenterY())
                    val versionText = row.findViewById<TextView>(R.id.version_info).text.toString()
                    assertEquals("$label: a date only outside a narrow cell ($versionText)", expected != Width.NARROW, " | " in versionText)
                    val off = item.isInstalled && !item.isEnabled
                    val alpha = row.findViewById<View>(R.id.item_middle_area).alpha
                    assertEquals("$label: the lines below the title dimmed while off", if (off && expected == Width.NARROW) 0.6f else 1f, alpha, 0.01f)
                    holder.recycle()
                }
            }
        }
    }

    /**
     * T112, maintainer 2026-11-19: the small title icon is drawn whole (the 2dp it stands out before the texts are not
     * clipped at the edge of the title row: a solid image keeps its color just inside the border at the start edge) and
     * gets the image of the large icon at the size it is shown in pixels, so the renderer does not shrink the 192 px image
     * itself (which drew the strokes far too pale, a disabled plugin almost white).
     * zh-CN: T112, 维护者 2026-11-19: 标题前的小图标完整绘制 (比文字靠前的 2dp 不会被标题行的边缘裁掉: 纯色图片在起始边缘的描边内侧仍是原色),
     * 并且取得按其显示像素尺寸生成的大图标图片, 不由渲染器自行缩小 192 px 的图片 (那样笔画过浅, 停用的插件几乎是白色).
     */
    @Test
    fun theSmallTitleIconIsWholeAndAtItsSize() {
        instrumentation.runOnMainSync {
            val looked = PluginCenterRowSheets.themed(context, Look())
            val solid = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
            listOf(320 to Width.COMPACT, 300 to Width.COMPACT, 180 to Width.NARROW).forEach { (widthDp, expected) ->
                listOf(true, false).forEach { enabled ->
                    val holder = PluginCenterRowSheets.holder(looked, FakeDownloads())
                    holder.bind(PluginCenterRowSheets.installedPlain("whole-$widthDp").copy(isEnabled = enabled))
                    val row = holder.itemView
                    val large = row.findViewById<PluginIconView>(R.id.icon)
                    large.setImageDrawable(android.graphics.drawable.BitmapDrawable(looked.resources, solid))
                    PluginCenterRowSheets.layout(row, PluginCenterRowSheets.widthPx(looked, widthDp))
                    val label = "${widthDp}dp ${if (enabled) "on" else "off"}"
                    assertEquals(label, expected, holder.widthClass)
                    val small = row.findViewById<PluginIconView>(R.id.title_icon)
                    val image = (small.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                    assertNotNull("$label: the small icon shows a bitmap", image)
                    assertEquals("$label: the image is as wide as the small icon", small.width, image!!.width)
                    assertEquals("$label: the image is as high as the small icon", small.height, image.height)
                    assertTrue("$label: not the bitmap of the large icon", image !== solid)
                    val box = small.boxIn(row)
                    val version = row.findViewById<View>(R.id.version_info).boxIn(row)
                    near("$label: small icon 2dp before the texts", (version.left - px(2f)).toFloat(), box.left.toFloat())
                    val shot = Bitmap.createBitmap(row.width, row.height, Bitmap.Config.ARGB_8888)
                    row.draw(Canvas(shot))
                    val pixel = shot.getPixel(box.left + px(1f) + 2, box.centerY())
                    val firstDrawn = (0 until shot.width).firstOrNull { Color.alpha(shot.getPixel(it, box.centerY())) > 0 }
                    shot.recycle()
                    assertTrue("$label: the circle is drawn from its start edge on ($box, first drawn at $firstDrawn)", firstDrawn != null && firstDrawn in box.left..box.left + 2)
                    assertTrue(
                        "$label: the start edge of the small icon is drawn (${Integer.toHexString(pixel)})",
                        if (enabled) Color.red(pixel) > 200 && Color.green(pixel) < 80 && Color.blue(pixel) < 80
                        else abs(Color.red(pixel) - Color.green(pixel)) < 24 && Color.red(pixel) < 235,
                    )
                    holder.recycle()
                }
            }
            solid.recycle()
        }
    }

    /**
     * T104: the state of a narrow cell. An update colors the title in the theme color and has no icon; enabling that failed
     * shows an outlined warning in the color of the title, whose tap shows the error; a plugin that is off has no icon; the
     * download icon installs. No badge, no "Update" button.
     * zh-CN: T104: 窄单元格的状态. 有更新时标题取主题色, 没有图标; 启用失败时显示与标题同色的描边警告, 点按显示错误; 关闭的插件没有图标; 下载图标点按即安装.
     * 不显示提示文字与 "更新" 按钮.
     */
    @Test
    fun theStatesOfANarrowCell() {
        instrumentation.runOnMainSync {
            val looked = PluginCenterRowSheets.themed(context, Look())
            val listener = object : PluginCenterItemAdapter.Listener by RecordingListener() {
                val calls = mutableListOf<String>()
                override fun onEnableFailure(item: PluginCenterItem) {
                    calls += "failure ${item.packageName}"
                }

                override fun onInstall(item: PluginCenterItem) {
                    calls += "install ${item.packageName}"
                }
            }
            val cases = listOf(
                PluginCenterRowSheets.installedFull("state-update") to TitleStatus.NONE,
                PluginCenterRowSheets.installedPlain("state-failed").copy(isEnabled = false, attention = PluginCenterAttention.ENABLE_FAILED) to TitleStatus.ENABLE_FAILED,
                PluginCenterRowSheets.installedPlain("state-off").copy(isEnabled = false) to TitleStatus.NONE,
                PluginCenterRowSheets.installedPlain("state-plain") to TitleStatus.NONE,
                PluginCenterRowSheets.notInstalled("state-absent") to TitleStatus.DOWNLOAD,
            )
            cases.forEach { (item, expected) ->
                val holder = PluginCenterRowSheets.holder(looked, FakeDownloads(), listener)
                holder.bind(item)
                val row = holder.itemView
                PluginCenterRowSheets.layout(row, PluginCenterRowSheets.widthPx(looked, 180))
                val label = item.packageName
                assertEquals(label, expected, holder.titleStatus)
                assertEquals("$label: state icon shown", expected != TitleStatus.NONE, row.findViewById<View>(R.id.title_status).isVisible)
                listOf(R.id.attention_badge, R.id.updatable_badge, R.id.btn_update).forEach { id ->
                    assertFalse("$label: ${row.resources.getResourceEntryName(id)} left out", row.findViewById<View>(id).shownIn(row))
                }
                if (item.isUpdatable) {
                    val theme = org.autojs.autojs.util.ColorUtils.adjustColorForContrast(
                        row.context.getColor(R.color.window_background), org.autojs.autojs.theme.ThemeColorManager.colorPrimary, 4.5,
                    )
                    assertEquals("$label: an update colors the title", theme, row.findViewById<TextView>(R.id.title).currentTextColor)
                }
                if (expected != TitleStatus.NONE) {
                    listener.calls.clear()
                    assertTrue(row.findViewById<View>(R.id.title_status_button).performClick())
                    assertEquals(listOf(if (expected == TitleStatus.ENABLE_FAILED) "failure $label" else "install $label"), listener.calls)
                }
                if (expected == TitleStatus.ENABLE_FAILED) {
                    val tint = androidx.core.widget.ImageViewCompat.getImageTintList(row.findViewById(R.id.title_status_button))?.defaultColor
                    assertEquals("$label: the warning takes the color of the title", row.findViewById<TextView>(R.id.title).currentTextColor, tint)
                }
                holder.recycle()
            }
        }
    }

    /**
     * A screenshot of the screen; a busy emulator sometimes gives none, so it tries again a few times.
     * zh-CN: 屏幕截图; 繁忙的模拟器有时拿不到截图, 因此重试几次.
     */
    private fun screenshot(): Bitmap {
        repeat(5) {
            instrumentation.uiAutomation.takeScreenshot()?.let { return it }
            SystemClock.sleep(1000L)
        }
        return checkNotNull(instrumentation.uiAutomation.takeScreenshot()) { "No screenshot after 6 tries" }
    }

    /**
     * Screenshots of the real pages: run with `-e rpShots <dir>` (under the external files directory) and `-e rpTag <prefix>`;
     * `-e rpPages center,official,deferred,tab` (default: all four), `-e rpColumns auto|1-4` (both orientations, default auto),
     * `-e rpMenu 1` (also a shot with "More" open on the second cell), `-e rpKinds` (the installed kinds of the first rows,
     * see [showcase]), `-e rpInstalled 0` (none installed), `-e rpFrames N` (N shots 150 ms apart), `-e rpSelect 1,3,4` (also
     * a shot of a selection: a long press on the cell of the first index, taps on the others; plugin-center P25) with
     * `-e rpSelMore 1` ("More" of the selection toolbar open). The rows of Plugin Center, the official library and the "Plugins" tab are the index with some plugins shown as installed, with updates
     * and in download states; the "Deferred plugins" page lists the index as it is. The driver
     * (tools/plugin-center/p24_row_polish_check.py) sets the language, the theme, the size and the rotation before each run.
     * zh-CN: 真实页面的截图: 以 `-e rpShots <目录>` (位于外部文件目录下) 与 `-e rpTag <前缀>` 运行; `-e rpPages center,official,deferred,tab`
     * (默认四个都拍), `-e rpColumns auto|1-4` (两个方向, 默认自动), `-e rpMenu 1` (另拍一张第二个单元格 "更多" 打开时的图), `-e rpKinds` (前几行的
     * 已安装类型, 见 [showcase]), `-e rpInstalled 0` (都不显示为已安装), `-e rpFrames N` (间隔 150 ms 拍 N 张), `-e rpSelect 1,3,4` (另拍选择状态:
     * 长按第一个序号的单元格, 点按其余的; plugin-center P25), 配合 `-e rpSelMore 1` (另拍一张打开选择工具栏 "更多" 的图). 插件中心, 官方插件库与 "插件" 标签页的行
     * 取自索引, 部分显示为已安装, 有更新与各下载状态; "暂缓的插件" 页面按索引原样列出. 驱动脚本 (tools/plugin-center/p24_row_polish_check.py) 在每次
     * 运行前设置语言, 主题, 尺寸与旋转方向.
     */
    @Test
    fun captureScreens() {
        val arguments = InstrumentationRegistry.getArguments()
        val dir = arguments.getString("rpShots")
        assumeTrue("Only with -e rpShots <dir>", !dir.isNullOrBlank())
        val tag = arguments.getString("rpTag").orEmpty().ifBlank { "shot" }
        val pages = arguments.getString("rpPages")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: listOf("center", "official", "deferred", "tab")
        val columns = arguments.getString("rpColumns")?.let { if (it == "auto") 0 else it.toInt() } ?: 0
        val menu = arguments.getString("rpMenu") == "1"
        val kinds = if (arguments.getString("rpInstalled") == "0") "" else arguments.getString("rpKinds") ?: KINDS
        val frames = arguments.getString("rpFrames")?.toIntOrNull()?.coerceIn(1, 6) ?: 1
        val selectionShots = SelectionShots(
            cells = arguments.getString("rpSelect")?.split(',')?.mapNotNull { it.trim().toIntOrNull() }.orEmpty(),
            more = arguments.getString("rpSelMore") == "1",
        )
        val output = File(context.getExternalFilesDir(null), dir!!).apply { mkdirs() }
        fun shot(name: String) {
            SystemClock.sleep(1500L)
            val bitmap = screenshot()
            File(output, "$tag-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        PluginCenterKeys.setColumnsSetting(false, columns)
        PluginCenterKeys.setColumnsSetting(true, columns)
        try {
            pages.forEach { page ->
                when (page) {
                    "tab" -> {
                        // The first-launch welcome would cover the selection toolbar (plugin-center P25): it is taken as done
                        // while the tab shows, and the short permission reminder that may show instead has gone before the shots.
                        // zh-CN: 首次启动的欢迎提示会盖住选择工具栏 (plugin-center P25): 标签页显示期间视为已完成, 可能改为出现的短暂权限提醒在截图前已消失.
                        val welcomeDone = MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.storedOrNull()
                        MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.set(true, commit = true)
                        try {
                            ActivityScenario.launch(org.autojs.autojs.ui.main.MainActivity::class.java).use { scenario ->
                                scenario.onActivity { activity ->
                                    activity.findViewById<org.autojs.autojs.ui.pager.ScrollControllableViewPager>(R.id.viewpager).setCurrentItem(2, false)
                                }
                                SystemClock.sleep(4500L)
                                showList(scenario, page, menu, kinds, frames, output, tag, ::shot, selectionShots)
                            }
                        } finally {
                            MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.set(welcomeDone, commit = true)
                        }
                    }
                    else -> ActivityScenario.launch<PluginCenterActivity>(intentOf(page)).use { scenario ->
                        showList(scenario, page, menu, kinds, frames, output, tag, ::shot, selectionShots)
                    }
                }
            }
        } finally {
            File(output, "$tag-states.txt").writeText(lastPushed.entries.joinToString(System.lineSeparator()) { (page, lines) -> "$page: ${lines.joinToString("; ")}" })
            PluginCenterKeys.PLUGIN_CENTER_COLUMNS_PORTRAIT.remove(commit = true)
            PluginCenterKeys.PLUGIN_CENTER_COLUMNS_LANDSCAPE.remove(commit = true)
        }
    }

    private fun intentOf(page: String): Intent = when (page) {
        "official" -> Intent(context, PluginCenterActivity::class.java).putExtra("extra_source_scope", PluginIndexSource.OFFICIAL.name)
        "deferred" -> PluginCenterActivity.deferredIntent(context)
        else -> Intent(context, PluginCenterActivity::class.java)
    }

    /** The selection shots of [captureScreens] (plugin-center P25). zh-CN: [captureScreens] 的选择状态截图 (plugin-center P25). */
    private data class SelectionShots(val cells: List<Int>, val more: Boolean)

    private fun <A : FragmentActivity> showList(
        scenario: ActivityScenario<A>, page: String, menu: Boolean, kinds: String, frames: Int, output: File, tag: String, shot: (String) -> Unit,
        selectionShots: SelectionShots,
    ) {
        // Rings and progress keep the main thread busy, and ActivityScenario.onActivity waits for it to be idle first: take
        // the activity once and run on the main thread without waiting.
        // zh-CN: 圆环与进度会让主线程一直忙碌, 而 ActivityScenario.onActivity 会先等它空闲: 只取一次 Activity, 之后在主线程上执行而不等待空闲.
        lateinit var activity: FragmentActivity
        scenario.onActivity { activity = it }
        fun onMain(block: () -> Unit) = instrumentation.runOnMainSync(block)
        var found: PluginCenterFragment? = null
        val deadline = SystemClock.uptimeMillis() + 20_000L
        while (found == null && SystemClock.uptimeMillis() < deadline) {
            onMain { found = findFragment(activity.supportFragmentManager.fragments) }
            if (found == null) SystemClock.sleep(200L)
        }
        val fragment = requireNotNull(found) { "No Plugin Center list on $page" }
        lateinit var model: PluginCenterViewModel
        onMain { model = ViewModelProvider(fragment)[PluginCenterViewModel::class.java] }
        var loaded = emptyList<PluginCenterItem>()
        val loadDeadline = SystemClock.uptimeMillis() + 30_000L
        while (SystemClock.uptimeMillis() < loadDeadline) {
            var indexLoaded = false
            onMain { loaded = model.items.value; indexLoaded = model.indexLoaded.value }
            if (page == "deferred" && indexLoaded && loaded.isNotEmpty()) break
            if (indexLoaded && loaded.count { !it.isInstalled && it.installableApkUrl != null } >= 8) break
            SystemClock.sleep(250L)
        }
        val downloads = FakeDownloads()
        fun list() = fragment.requireView().findViewById<RecyclerView>(R.id.plugin_center_recycler_view)
        onMain {
            val list = list()
            if (page != "deferred") {
                (field(model, "loadJob") as? Job)?.cancel()
                fragment.setFilterState(PluginFilterStore.defaultFilterState())
                val adapter = field(fragment, "adapter") as PluginCenterItemAdapter
                PluginCenterItemAdapter::class.java.getDeclaredField("downloads").apply { isAccessible = true }.set(adapter, downloads)
                // The preloaded rows observe the real downloads. zh-CN: 预加载的行观察的是真实的下载.
                adapter.clearPreloadedItemViews()
                @Suppress("UNCHECKED_CAST")
                (field(model, "_items") as MutableStateFlow<List<PluginCenterItem>>).value = showcase(loaded, kinds)
                list.adapter = adapter
            }
            fragment.reloadColumnSettings()
        }
        val pushed = mutableListOf<String>()
        if (page != "deferred") {
            SystemClock.sleep(1500L)
            onMain {
                val order = (list().adapter as PluginCenterItemAdapter).items().filter { !it.isInstalled }
                order.zip(STATES.toList()).forEach { (item, kind) ->
                    val target = releaseTarget(item) ?: return@forEach
                    val size = item.installableApkSizeBytes ?: 1_000_000L
                    downloads.push(
                        item.packageName, when (kind) {
                            'D' -> PluginDownloadState.Downloading(target, size * 2 / 5, size)
                            'I' -> PluginDownloadState.Installing(target)
                            'Q' -> PluginDownloadState.Queued(target)
                            else -> PluginDownloadState.Downloaded(target)
                        },
                    )
                    pushed += "$kind ${item.packageName} observers ${downloads.observerCount(item.packageName)}"
                }
            }
        }
        shot(page)
        // More frames of the indeterminate rings, whose arcs grow and shrink. zh-CN: 无限循环圆环的弧长时长时短, 多拍几帧.
        repeat(frames - 1) { frame ->
            SystemClock.sleep(150L)
            val bitmap = screenshot()
            File(output, "$tag-$page-frame${frame + 2}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        if (menu) {
            onMain {
                val list = list()
                val cells = (0 until list.childCount).map(list::getChildAt).sortedBy { list.getChildAdapterPosition(it) }
                cells.getOrNull(1)?.findViewById<View>(R.id.more)?.performClick()
            }
            shot("$page-menu")
            instrumentation.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            SystemClock.sleep(500L)
        }
        if (selectionShots.cells.isNotEmpty() && page != "deferred") {
            fun toolbar() = field(fragment, "selectionToolbar") as PluginCenterSelectionToolbar
            fun select() = onMain {
                val list = list()
                val cells = (0 until list.childCount).map(list::getChildAt).sortedBy { list.getChildAdapterPosition(it) }
                selectionShots.cells.forEachIndexed { i, index ->
                    val cell = cells.getOrNull(index) ?: return@forEachIndexed
                    if (i == 0) cell.performLongClick() else cell.performClick()
                }
            }

            // A loaded emulator may miss the long press while the list still settles: wait for the toolbar, else select again.
            // zh-CN: 负载高的模拟器可能在列表尚未稳定时漏掉长按: 等待工具栏出现, 否则重新选择.
            fun awaitSelection(): Boolean {
                val deadline = SystemClock.uptimeMillis() + 8000L
                var shown = false
                while (!shown && SystemClock.uptimeMillis() < deadline) {
                    onMain { shown = fragment.isSelecting && toolbar().isShown }
                    if (!shown) SystemClock.sleep(200L)
                }
                return shown
            }
            select()
            if (!awaitSelection()) {
                onMain { fragment.exitSelection() }
                SystemClock.sleep(1000L)
                select()
                check(awaitSelection()) { "No selection for the shot of $page" }
            }
            // The toolbar slides in and every cell binds again: a slow emulator needs longer than the other shots.
            // zh-CN: 工具栏滑入且每个单元格重新绑定: 较慢的模拟器需要比其他截图更长的时间.
            SystemClock.sleep(1500L)
            shot("$page-sel")
            if (selectionShots.more) {
                onMain { toolbar().showMoreForTest() }
                SystemClock.sleep(1500L)
                shot("$page-sel-more")
                onMain { toolbar().shownMoreMenu?.dismiss() }
            }
            onMain { fragment.exitSelection() }
            SystemClock.sleep(500L)
        }
        // Stop the rings before the scenario closes (it waits for an idle main thread).
        // zh-CN: 关闭 scenario 之前停止圆环 (它会等主线程空闲).
        onMain { downloads.states.keys.toList().forEach { downloads.push(it, PluginDownloadState.Idle) } }
        lastPushed[page] = pushed
    }

    private val lastPushed = LinkedHashMap<String, List<String>>()

    private fun findFragment(fragments: List<Fragment>): PluginCenterFragment? {
        fragments.forEach { fragment ->
            if (fragment is PluginCenterFragment && fragment.view != null) return fragment
            if (fragment.isAdded) findFragment(fragment.childFragmentManager.fragments)?.let { return it }
        }
        return null
    }

    /**
     * The rows of the screenshots: the first plugins of the index as [kinds] gives, the rest not installed; the first
     * four plugins shown that are not installed then get the download states of [STATES].
     * zh-CN: 截图用的行: 索引的前几个插件按 [kinds] 显示, 其余为未安装; 之后显示出的前四个未安装插件依次处于 [STATES] 的下载状态.
     */
    private fun showcase(loaded: List<PluginCenterItem>, kinds: String): List<PluginCenterItem> =
        loaded.filter { !it.isInstalled && it.installableApkUrl != null }.mapIndexed { index, item ->
            when (kinds.getOrNull(index)) {
                'U' -> item.copy(
                    isInstalled = true, isEnabled = true,
                    versionName = olderName(item.versionName), versionCode = (item.versionCode ?: 10L) - 3L, versionDate = "2026/10/02",
                    updatableVersionName = item.versionName, updatableVersionCode = item.versionCode ?: 10L, updatableVersionDate = item.versionDate,
                    updatableApkUrl = item.installableApkUrl, updatableApkSha256 = item.installableApkSha256, updatableApkSizeBytes = item.installableApkSizeBytes,
                    settings = PluginCenterItemSettings(),
                )
                'P' -> item.copy(isInstalled = true, isEnabled = true)
                'N' -> item.copy(isInstalled = true, isEnabled = true, attention = PluginCenterAttention.NEW_INSTALL)
                'O' -> item.copy(isInstalled = true, isEnabled = false)
                'F' -> item.copy(isInstalled = true, isEnabled = false, attention = PluginCenterAttention.ENABLE_FAILED)
                else -> item
            }
        }

    private fun releaseTarget(item: PluginCenterItem) = PluginCenterRowDownloadPolicy.releaseOf(item)?.let {
        org.autojs.autojs.core.plugin.center.download.PluginDownloadTarget(item.packageName, it.key, it.versionCode, it.sizeBytes, it.url)
    }

    private fun olderName(name: String): String {
        val parts = name.split('.').mapNotNull { it.toIntOrNull() }
        if (parts.size < 2) return "1.0.0"
        return if (parts[1] > 0) "${parts[0]}.${parts[1] - 1}.0" else "${(parts[0] - 1).coerceAtLeast(0)}.9.0"
    }

    private fun field(owner: Any, name: String): Any? = owner.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(owner)

    private companion object {
        /**
         * The installed rows (U with an update, N newly installed, F enabling failed, O off, P installed).
         * zh-CN: 已安装的行 (U 有更新, N 新安装, F 启用失败, O 已关闭, P 已安装).
         */
        const val KINDS = "UNFOU"

        /** Downloading (40 %), installing, queued, downloaded. zh-CN: 下载中 (40 %), 安装中, 排队, 已下载. */
        const val STATES = "DIQR"
    }
}
