package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.preference.Preference
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import org.autojs.autojs.core.plugin.center.PluginCenterRowSheets.FakeDownloads
import org.autojs.autojs.core.plugin.center.PluginCenterRowSheets.Look
import org.autojs.autojs.core.plugin.center.PluginCenterRowSheets.RecordingListener
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardAdapter
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardItem
import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.autojs.autojs.ui.widget.ColumnGridDividers
import org.autojs.autojs.ui.widget.ColumnGridLayoutManager
import org.autojs.autojs.ui.widget.ColumnPolicy
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Columns of the plugin lists (docs/plugin-center/ROADMAP.md P9.2 - P9.5, D19 / D25, T26 - T29): the grid follows the
 * width, the settings and the orientation without binding its rows again, a download changes only the height of its
 * grid row, the cells of a grid row start at the top, narrow cells keep every control (appendix A Q50), the page, its
 * menu item and the settings page share the settings, and the install wizard splits its plugins into columns with
 * the headers across. Lists laid out by hand (as in [PluginCenterRowStateDeviceTest]) run at any size on one device;
 * the evidence sheets go to files/pc2-p9.
 *
 * zh-CN: 插件列表的多列 (docs/plugin-center/ROADMAP.md P9.2 - P9.5, D19 / D25, T26 - T29): 网格随宽度, 设置与横竖更新而不重新绑定行,
 * 下载只改变所在网格行的高度, 同一网格行的单元格顶对齐, 窄单元格保留全部控件 (附录 A Q50), 独立页, 菜单项与设置页共用设置, 安装向导
 * 把插件分列而分组标题占满整行. 手动布局的列表 (同 [PluginCenterRowStateDeviceTest]) 可以在一台设备上模拟任意尺寸; 证据图存到
 * files/pc2-p9.
 */
@RunWith(AndroidJUnit4::class)
class PluginCenterColumnsDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val density = context.resources.displayMetrics.density

    private fun px(dp: Int) = (dp * density).roundToInt()

    // The settings of the plugin lists are stored settings: each test starts and ends with them removed (auto), written
    // at once so nothing is left for the next run.
    // zh-CN: 插件列表的列数是已保存的设置: 每个用例开始与结束时都同步删除 (即自动), 不给下一次运行留下状态.
    @Before
    @After
    fun removeTheColumnSettings() {
        PluginCenterKeys.PLUGIN_CENTER_COLUMNS_PORTRAIT.remove(commit = true)
        PluginCenterKeys.PLUGIN_CENTER_COLUMNS_LANDSCAPE.remove(commit = true)
    }

    /** A list laid out by hand with the grid and the dividers of the Plugin Center. zh-CN: 手动布局的列表, 网格与分隔线同插件中心. */
    private class Grid(context: Context, items: List<PluginCenterItem>, setting: (Boolean) -> Int, rtl: Boolean = false) {
        val downloads = FakeDownloads()
        val adapter = PluginCenterItemAdapter(RecordingListener(), downloads)
        val manager = ColumnGridLayoutManager(context, PluginCenterColumns.policy, setting)
        val list = RecyclerView(context).apply {
            layoutManager = manager
            itemAnimator = null
            addItemDecoration(ColumnGridDividers(context))
            if (rtl) layoutDirection = View.LAYOUT_DIRECTION_RTL
            adapter = this@Grid.adapter
        }

        // Adapter notifications and recycled rows after start(). zh-CN: start() 之后的适配器通知与被回收的行.
        val events = mutableListOf<String>()

        init {
            adapter.submitList(items)
        }

        fun start() {
            events.clear()
            adapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
                override fun onChanged() {
                    events += "changed"
                }

                override fun onItemRangeChanged(positionStart: Int, itemCount: Int) {
                    events += "range changed $positionStart+$itemCount"
                }

                override fun onItemRangeChanged(positionStart: Int, itemCount: Int, payload: Any?) {
                    events += "range changed $positionStart+$itemCount"
                }

                override fun onItemRangeInserted(positionStart: Int, itemCount: Int) {
                    events += "inserted"
                }

                override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) {
                    events += "removed"
                }

                override fun onItemRangeMoved(fromPosition: Int, toPosition: Int, itemCount: Int) {
                    events += "moved"
                }
            })
        }

        fun layout(widthPx: Int, heightPx: Int) {
            list.measure(View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY))
            list.layout(0, 0, widthPx, heightPx)
        }

        fun cells(): List<View> = (0 until list.childCount).map(list::getChildAt)

        /** Shown positions and their holders. zh-CN: 显示中的位置及其 holder. */
        fun holders(): Map<Int, RecyclerView.ViewHolder> = cells().map(list::getChildViewHolder).associateBy { it.bindingAdapterPosition }

        fun columnsShown(): Int = cells().map { it.left }.distinct().size

        fun render(): Bitmap = Bitmap.createBitmap(list.width, list.height, Bitmap.Config.ARGB_8888).also { bitmap ->
            Canvas(bitmap).apply {
                drawColor(list.context.getColor(R.color.window_background))
                list.draw(this)
            }
        }
    }

    private fun items(count: Int) = (0 until count).map { index ->
        when (index % 3) {
            0 -> PluginCenterRowSheets.notInstalled("grid$index", 'a' + index % 20)
            1 -> PluginCenterRowSheets.installedPlain("grid$index")
            else -> PluginCenterRowSheets.installedFull("grid$index")
        }
    }

    @Test
    fun theGridFollowsTheWidthTheSettingsAndTheOrientationWithoutBindingAgain() {
        instrumentation.runOnMainSync {
            val themed = PluginCenterRowSheets.themed(context, Look())
            var portrait = ColumnPolicy.AUTO
            var landscape = ColumnPolicy.AUTO
            val grid = Grid(themed, items(30), { if (it) landscape else portrait })
            // Phone and tablet windows in both orientations (dp). zh-CN: 手机与平板窗口的两个方向 (dp).
            val sizes = listOf(393 to 829, 829 to 393, 914 to 1292, 1292 to 914)
            val report = StringBuilder()
            fun check(label: String, expected: (Int, Int) -> Int) = sizes.forEach { (w, h) ->
                grid.layout(px(w), px(h))
                val count = expected(w, h)
                report.append("$label ${w}x${h}dp: ${grid.manager.columns} columns, ${grid.columnsShown()} shown\n")
                assertEquals("$label ${w}x${h}dp: $report", count, grid.manager.columns)
                assertEquals("$label ${w}x${h}dp spans: $report", count, grid.manager.spanCount)
                assertEquals("$label ${w}x${h}dp columns shown: $report", count, grid.columnsShown())
            }
            grid.layout(px(393), px(829))
            grid.start()
            check("auto") { w, _ -> PluginCenterColumns.policy.columns(w.toFloat()) }
            assertEquals("phone 1, phone landscape 2, tablet portrait 2, tablet landscape 4: $report",
                listOf(1, 2, 2, 4), sizes.map { (w, _) -> PluginCenterColumns.policy.columns(w.toFloat()) })
            (1..4).forEach { fixed ->
                portrait = fixed
                landscape = 5 - fixed
                // The same rows stay bound when only the count changes. zh-CN: 只改列数时同样的行保持绑定.
                grid.layout(px(393), px(829))
                val before = grid.holders()
                grid.manager.reload()
                grid.layout(px(393), px(829))
                grid.holders().forEach { (position, holder) -> before[position]?.let { assertSame("position $position kept its holder", it, holder) } }
                // Fixed counts keep 180dp per column (docs/multi-column/ROADMAP.md D1): the phone in portrait holds 2.
                // zh-CN: 固定列数每列至少 180dp (docs/multi-column/ROADMAP.md D1): 手机竖屏最多 2 列.
                check("portrait $fixed, landscape ${5 - fixed}") { w, h ->
                    PluginCenterColumns.policy.columns(w.toFloat(), if (w > h) 5 - fixed else fixed)
                }
            }
            assertEquals("No adapter notification while the columns changed: ${grid.events}", emptyList<String>(), grid.events)
        }
    }

    @Test
    fun aFixedCountIsAtMostWhatTheScreenAndTheListHold() {
        // docs/multi-column/ROADMAP.md P1.4 (D1, T2): one plugin column is 180dp at least, so XQ-AT72 (418 x 975dp) holds 2
        // in portrait and 5 in landscape, the Xiaomi pad (847 x 1356dp) 4 and 7; a stored 4 shows 2 on the phone in
        // portrait, 5 takes effect in its landscape, and a list narrower than the screen (split screen) holds fewer.
        // zh-CN: docs/multi-column/ROADMAP.md P1.4 (D1, T2): 插件每列至少 180dp, XQ-AT72 (418 x 975dp) 竖屏 2 列, 横屏 5 列, 小米平板
        // (847 x 1356dp) 4 与 7; 手机竖屏存 4 显示 2 列, 横屏设 5 生效, 列表比屏幕窄 (分屏) 时列数相应减少.
        assertEquals(ColumnPolicy.Limits(portrait = 2, landscape = 5), PluginCenterColumns.policy.limits(418f, 975f))
        assertEquals(ColumnPolicy.Limits(portrait = 4, landscape = 7), PluginCenterColumns.policy.limits(847f, 1356f))
        instrumentation.runOnMainSync {
            val themed = PluginCenterRowSheets.themed(context, Look())
            var portrait = ColumnPolicy.AUTO
            var landscape = ColumnPolicy.AUTO
            val grid = Grid(themed, items(30), { if (it) landscape else portrait })
            grid.layout(px(418), px(900))
            grid.start()
            // label, stored portrait / landscape, list width x height (dp), expected columns.
            // zh-CN: 名称, 存储的竖屏 / 横屏值, 列表宽 x 高 (dp), 预期列数.
            val cases = listOf(
                Triple("phone portrait, stored 4", 4 to 5, Triple(418, 900, 2)),
                Triple("phone landscape, navigation bar at the side, 5", 4 to 5, Triple(927, 380, 5)),
                Triple("phone landscape, 5", 4 to 5, Triple(975, 380, 5)),
                Triple("phone landscape, stored 16", 4 to 16, Triple(975, 380, 5)),
                Triple("phone split screen in landscape (half width), 5", 4 to 5, Triple(470, 380, 2)),
                Triple("phone split screen in portrait (top half), stored 4", 4 to 5, Triple(418, 430, 2)),
                Triple("tablet portrait, 4", 4 to 7, Triple(847, 1300, 4)),
                Triple("tablet landscape, 7", 4 to 7, Triple(1356, 800, 7)),
                Triple("tablet split screen in landscape (half width), stored 4", 4 to 7, Triple(670, 800, 3)),
                Triple("tablet split screen in portrait (top half), 7", 4 to 7, Triple(847, 640, 4)),
            )
            val report = StringBuilder()
            cases.forEach { (label, settings, size) ->
                val (w, h, expected) = size
                portrait = settings.first
                landscape = settings.second
                grid.manager.reload()
                grid.layout(px(w), px(h))
                report.append("$label ${w}x${h}dp: ${grid.manager.columns} columns, ${grid.columnsShown()} shown\n")
                assertEquals("$label: $report", expected, grid.manager.columns)
                assertEquals("$label spans: $report", expected, grid.manager.spanCount)
                assertEquals("$label columns shown: $report", expected, grid.columnsShown())
            }
        }
    }

    @Test
    fun aDownloadChangesOnlyTheHeightOfItsGridRow() {
        instrumentation.runOnMainSync {
            val themed = PluginCenterRowSheets.themed(context, Look())
            val items = (0 until 12).map { PluginCenterRowSheets.notInstalled("download$it", 'a' + it) }
            val grid = Grid(themed, items, { 3 })
            val width = px(1100)
            val height = px(1600)
            grid.layout(width, height)
            grid.start()
            fun heights() = grid.cells().associate { grid.list.getChildAdapterPosition(it) to it.height }
            val before = heights()
            val target = PluginCenterRowSheets.target(items[4])
            grid.downloads.push(items[4].packageName, PluginDownloadState.Downloading(target, 300_000L, 41_800_144L))
            grid.layout(width, height)
            val during = heights()
            listOf(3, 4, 5).forEach { assertTrue("Grid row 1 grew: $before -> $during", during.getValue(it) > before.getValue(it)) }
            assertEquals("The cells of grid row 1 stay equally high: $during", 1, listOf(3, 4, 5).map(during::getValue).distinct().size)
            (before.keys - setOf(3, 4, 5)).forEach { assertEquals("Position $it kept its height", before[it], during[it]) }
            grid.downloads.push(items[4].packageName, PluginDownloadState.Idle)
            grid.layout(width, height)
            assertEquals("Back to the heights before the download", before, heights())
            assertEquals("No adapter notification for a download: ${grid.events}", emptyList<String>(), grid.events)
        }
    }

    @Test
    fun theCellsOfAGridRowStartAtTheTopAsInASingleColumn() {
        instrumentation.runOnMainSync {
            val themed = PluginCenterRowSheets.themed(context, Look())
            val items = listOf(
                PluginCenterRowSheets.installedPlain("top0").copy(description = "Short"),
                PluginCenterRowSheets.notInstalled("top1"),
                PluginCenterRowSheets.installedFull("top2"),
            )
            val grid = Grid(themed, items, { 3 })
            val width = px(1100)
            grid.layout(width, px(800))
            val cells = grid.cells().sortedBy { grid.list.getChildAdapterPosition(it) }
            assertEquals(3, cells.size)
            assertEquals("The cells of a grid row are equally high", 1, cells.map { it.height }.distinct().size)
            val natural = items.map { item ->
                val holder = PluginCenterRowSheets.holder(themed, grid.downloads)
                holder.bind(item)
                PluginCenterRowSheets.layout(holder.itemView, cells[0].width)
                Triple(holder.itemView.height, holder.itemView.findViewById<View>(R.id.icon).top, holder.itemView.findViewById<View>(R.id.text_area).top).also { holder.recycle() }
            }
            assertTrue("The rows differ in height on their own: $natural", natural.map { it.first }.distinct().size > 1)
            cells.forEachIndexed { index, cell ->
                assertEquals("Cell $index: the icon where it is in a single column", natural[index].second, cell.findViewById<View>(R.id.icon).top)
                assertEquals("Cell $index: the texts where they are in a single column", natural[index].third, cell.findViewById<View>(R.id.text_area).top)
            }
        }
    }

    /**
     * P9.4 and appendix A Q50: rows of 300, 320 and 360dp with long titles in Chinese and English keep the title line,
     * the badges, the "Update" pill and the two cells inside the cell without overlapping; the sheets go to
     * files/pc2-p9/p9-cells-*.png, and an Arabic grid of 3 columns (RTL) to p9-grid-ar-rtl.png. Appendix A Q92 A (T49) and
     * section 9 (T104, T111, T112): a cell of 180dp (a phone of 360dp with 2 fixed columns) hides the icon and every state
     * text, shows a small icon before the title and the state as an icon at its end, its texts start at the inset of the
     * row, the version and author lines show shortened, the "Update" button is left out and the version lines of an update
     * still start it; cells of 300 and 320dp show the small icon in place of the large one, 360dp the large one.
     * zh-CN: P9.4 与附录 A Q50: 300, 320, 360dp 宽, 中文与英文长标题的行, 标题行, 角标, "更新" 胶囊与两格都在单元格内且不重叠; 证据图
     * 存到 files/pc2-p9/p9-cells-*.png, 另有阿拉伯语 3 列网格 (RTL) p9-grid-ar-rtl.png. 附录 A Q92 A (T49): 180dp 的单元格 (360dp 宽的手机
     * 固定 2 列) 隐藏图标与所有状态文字, 在标题前显示小图标, 在标题末尾以图标表示状态 (第 9 节 T104, T111, T112), 文字从行的内边距处开始,
     * 版本行与作者行截断显示, "更新" 按钮不显示, 有更新时版本两行仍可发起更新; 300 与 320dp 的单元格以小图标代替大图标, 360dp 显示大图标.
     */
    @Test
    fun narrowCellsKeepEveryControlAndTheEvidenceSheets() {
        val zh = Locale.SIMPLIFIED_CHINESE
        val report = StringBuilder()
        instrumentation.runOnMainSync {
            listOf(zh to "zh", Locale.US to "en").forEach { (locale, tag) ->
                val looked = PluginCenterRowSheets.themed(context, Look(locale = locale))
                val downloads = FakeDownloads()
                val listener = RecordingListener()
                val long = if (tag == "zh") "3-Macaw Speech 语音识别与合成 (离线模型)" else "3-Macaw Speech Recognition and Synthesis"
                val rows = listOf(
                    "not installed" to PluginCenterRowSheets.notInstalled("narrow-a").copy(title = "Paddle OCR (PP-OCRv6 Medium) " + if (tag == "zh") "文字识别" else "Text Recognition"),
                    "downloading" to PluginCenterRowSheets.notInstalled("narrow-b", 'b').copy(title = "Pytorch-AjPlugin (YOLOv8 " + if (tag == "zh") "目标检测)" else "Object Detection)"),
                    "installed" to PluginCenterRowSheets.installedPlain("narrow-c").copy(title = if (tag == "zh") "Pinyin4j 汉字转拼音工具库" else "Pinyin4j Chinese to Pinyin Library"),
                    "updatable with settings" to PluginCenterRowSheets.installedFull("narrow-d").copy(title = long),
                    "new installation" to PluginCenterRowSheets.installedPlain("narrow-e").copy(title = "3-Chime Alarm", attention = PluginCenterAttention.NEW_INSTALL),
                    "enabling failed" to PluginCenterRowSheets.installedPlain("narrow-f").copy(title = "Lua Runtime", isEnabled = false, attention = PluginCenterAttention.ENABLE_FAILED),
                    "off" to PluginCenterRowSheets.installedPlain("narrow-g").copy(title = "Java Libraries", isEnabled = false),
                )
                downloads.push(rows[1].second.packageName, PluginDownloadState.Downloading(PluginCenterRowSheets.target(rows[1].second), 12_300_000L, 41_800_144L))
                val shots = mutableListOf<Pair<String, Bitmap>>()
                listOf(180, 300, 320, 360).forEach { widthDp ->
                    rows.forEach { (kind, item) ->
                        val holder = PluginCenterRowSheets.holder(looked, downloads, listener)
                        holder.bind(item)
                        val view = holder.itemView
                        val width = (widthDp * looked.resources.displayMetrics.density).toInt()
                        val bitmap = PluginCenterRowSheets.render(looked, view, width)
                        val label = "$tag ${widthDp}dp $kind"
                        assertControlsInside(label, view)
                        assertNarrowCell(label, holder, widthDp, item, listener)
                        val title = view.findViewById<TextView>(R.id.title)
                        val ellipsized = (title.layout?.getEllipsisCount(0) ?: 0) > 0
                        report.append("$label: ${bitmap.width} x ${bitmap.height} px, title ${if (ellipsized) "shortened" else "whole"}\n")
                        shots += "$label (title ${if (ellipsized) "shortened" else "whole"})" to bitmap
                        holder.recycle()
                    }
                }
                PluginCenterRowSheets.save(context, "p9-cells-$tag", shots, report.toString()).also { move(it, "p9-cells-$tag") }
            }

            // Arabic, 3 columns, mirrored. zh-CN: 阿拉伯语, 3 列, 镜像.
            val arabic = PluginCenterRowSheets.themed(context, Look(locale = Locale.forLanguageTag("ar")))
            val grid = Grid(arabic, items(9), { 3 }, rtl = true)
            val width = (1000 * arabic.resources.displayMetrics.density).toInt()
            grid.layout(width, (700 * arabic.resources.displayMetrics.density).toInt())
            val first = grid.cells().first { grid.list.getChildAdapterPosition(it) == 0 }
            assertTrue("RTL: the first plugin is on the right", first.right == grid.list.width - grid.list.paddingRight)
            report.append("ar rtl: first cell ${first.left}..${first.right} of ${grid.list.width}\n")
            saveBitmap("p9-grid-ar-rtl", grid.render())
        }
        File(File(context.filesDir, "pc2-p9").apply { mkdirs() }, "p9-cells-report.txt").writeText(report.toString())
    }

    private fun assertControlsInside(label: String, root: View) {
        // The row is laid out without a window, where View.isShown() is always false: visible up to the row.
        // zh-CN: 行在没有窗口的情况下布局, 此时 View.isShown() 总为 false: 改为判断到行为止的各层是否可见.
        fun shown(child: View): Boolean {
            var view: View? = child
            while (view != null) {
                if (view.visibility != View.VISIBLE) return false
                if (view === root) return true
                view = view.parent as? View
            }
            return false
        }
        fun rectOf(id: Int): Rect? {
            val child = root.findViewById<View>(id) ?: return null
            if (!shown(child)) return null
            return Rect(0, 0, child.width, child.height).also { (root as ViewGroup).offsetDescendantRectToMyCoords(child, it) }
        }
        val cell = Rect(0, 0, root.width, root.height)
        listOf(R.id.icon, R.id.title_icon, R.id.text_area, R.id.title, R.id.title_status, R.id.attention_badge, R.id.updatable_badge, R.id.primary_action, R.id.more, R.id.btn_update, R.id.version_info, R.id.author, R.id.description)
            .forEach { id -> rectOf(id)?.let { assertTrue("$label: ${root.resources.getResourceEntryName(id)} $it inside $cell", cell.contains(it)) } }
        val middle = rectOf(R.id.item_middle_area)!!
        val primary = rectOf(R.id.primary_action)
        val more = rectOf(R.id.more)!!
        if (primary != null) {
            assertTrue("$label: the texts end before the main action ($middle, $primary)", middle.right <= primary.left)
            assertTrue("$label: the main action ends before \"More\" ($primary, $more)", primary.right <= more.left)
        } else {
            // A narrow cell (T49). zh-CN: 窄单元格 (T49).
            assertTrue("$label: the texts end before \"More\" ($middle, $more)", middle.right <= more.left)
        }
        assertTrue("$label: \"More\" is 36dp wide", kotlin.math.abs(more.width() - 36 * root.resources.displayMetrics.density) <= 1.5f)
        rectOf(R.id.btn_update)?.let { update ->
            val line = rectOf(R.id.update_line)!!
            assertTrue("$label: the \"Update\" pill inside its line ($update, $line)", line.contains(update))
            val pill = root.findViewById<TextView>(R.id.btn_update)
            assertEquals("$label: the pill text is whole", 0, pill.layout?.getEllipsisCount(0) ?: 0)
        }
        listOf(R.id.attention_badge, R.id.updatable_badge).forEach { id ->
            val badge = root.findViewById<TextView>(id)
            if (shown(badge)) assertEquals("$label: badge text whole", 0, badge.layout?.getEllipsisCount(0) ?: 0)
        }
    }

    /**
     * Appendix A Q92 (T49) and section 9 (T104, T111, T112): what a cell of [widthDp] shows of [item]: a compact one (below
     * 340dp) a small icon before the title in place of the large one; a narrow one (below 260dp) also leaves out the main
     * action cell and every state text (the badges, the progress and state line, the "Update" button), colors its title
     * instead (theme color for a new installation or an update, caution color at a contrast of at least 4.5, dimmed while
     * off), shows the state as an icon at the end of the title and still offers the update through its version lines.
     * zh-CN: 附录 A Q92 (T49) 与第 9 节 (T104, T111, T112): 宽 [widthDp] 的单元格显示 [item] 的哪些部分: 紧凑单元格 (窄于 340dp) 以标题前的小图标代替
     * 大图标; 窄单元格 (窄于 260dp) 还省略主操作格与所有状态文字 (提示, 进度与状态行, "更新" 按钮), 改为给标题着色 (新安装或有更新取主题色,
     * 警示色对比度至少 4.5; 关闭时变淡), 在标题末尾以图标表示状态, 仍可通过版本两行发起更新.
     */
    private fun assertNarrowCell(label: String, holder: PluginCenterItemViewHolder, widthDp: Int, item: PluginCenterItem, listener: RecordingListener) {
        val row = holder.itemView
        val icon = row.findViewById<View>(R.id.icon)
        val textArea = row.findViewById<View>(R.id.text_area)
        val narrow = widthDp < PluginCenterRowCompaction.NARROW_BELOW_DP
        val compact = !narrow && widthDp < PluginCenterRowCompaction.COMPACT_BELOW_DP
        assertEquals("$label: narrow", narrow, holder.isNarrow)
        assertEquals("$label: icon shown", !narrow && !compact, icon.visibility == View.VISIBLE)
        assertEquals("$label: small icon shown", narrow || compact, row.findViewById<View>(R.id.title_icon).visibility == View.VISIBLE)
        assertEquals("$label: main action cell shown", !narrow, row.findViewById<View>(R.id.primary_action).visibility == View.VISIBLE)
        if (narrow || compact) assertEquals("$label: the texts start at the inset of the row", row.paddingStart, textArea.left)
        val attention = row.findViewById<View>(R.id.attention_badge)
        assertEquals("$label: attention badge shown", item.attention != null && !narrow, attention.visibility == View.VISIBLE)
        // The title says the state in every cell (T49); the badge of a wider cell takes its color.
        // zh-CN: 标题在每种单元格中都表达状态 (T49); 较宽单元格的提示文字取同样的颜色.
        val title = row.findViewById<TextView>(R.id.title).currentTextColor
        val windowBackground = row.context.getColor(R.color.window_background)
        fun adjusted(color: Int) = org.autojs.autojs.util.ColorUtils.adjustColorForContrast(windowBackground, color, 4.5)
        val newInstall = adjusted(org.autojs.autojs.theme.ThemeColorManager.colorPrimary)
        val caution = PluginCenterTitleColors.caution(
            newInstall, (listOf(row.context.getColor(R.color.dialog_button_caution)) + PluginCenterTitleColors.CAUTION_ALTERNATIVES.toList()).map(::adjusted),
        )
        val expectedTitle = when {
            item.attention == PluginCenterAttention.NEW_INSTALL -> newInstall
            item.attention == PluginCenterAttention.ENABLE_FAILED -> caution
            item.isInstalled && !item.isEnabled -> row.context.getColor(R.color.text_color_primary_alpha_60)
            narrow && item.isInstalled && item.isUpdatable -> newInstall
            else -> row.context.getColor(R.color.text_color_primary)
        }
        assertEquals("$label: title color", Integer.toHexString(expectedTitle), Integer.toHexString(title))
        if (item.attention != null) {
            val contrast = androidx.core.graphics.ColorUtils.calculateContrast(title, windowBackground)
            assertTrue("$label: title contrast $contrast >= 4.5", contrast >= 4.5)
            assertTrue("$label: the two title colors stay apart", PluginCenterTitleColors.distance(newInstall, caution) >= PluginCenterTitleColors.MIN_DISTANCE)
            if (!narrow) assertEquals("$label: the badge takes the title color", title, (attention as TextView).currentTextColor)
        }
        // T104: a narrow cell shows the state as an icon at the end of the title (the download of a plugin that is not
        // installed, the ring while downloading, the warning after enabling failed) in place of the download mark of Q95
        // and every state text. zh-CN: T104: 窄单元格在标题末尾以图标表示状态 (未安装插件的下载, 下载中的圆环, 启用失败后的警告), 取代 Q95
        // 的下载标记与所有状态文字.
        val version = row.findViewById<TextView>(R.id.version_info)
        assertEquals("$label: no mark before the version", null, version.compoundDrawablesRelative[0])
        val expectedStatus = when {
            !narrow -> TitleStatus.NONE
            !item.isInstalled -> if (holder.downloadPresentation.button == PluginCenterRowDownloadPolicy.Button.CANCEL) TitleStatus.STOP else TitleStatus.DOWNLOAD
            item.attention == PluginCenterAttention.ENABLE_FAILED -> TitleStatus.ENABLE_FAILED
            else -> TitleStatus.NONE
        }
        assertEquals("$label: state icon", expectedStatus, holder.titleStatus)
        assertEquals("$label: state icon shown", expectedStatus != TitleStatus.NONE, row.findViewById<View>(R.id.title_status).visibility == View.VISIBLE)
        if (narrow) {
            listOf(R.id.attention_badge, R.id.updatable_badge).forEach { id ->
                assertTrue("$label: no ${row.resources.getResourceEntryName(id)}", row.findViewById<View>(id).visibility != View.VISIBLE)
            }
            row.findViewById<View?>(R.id.download_status)?.let { assertTrue("$label: no progress or state line", it.visibility != View.VISIBLE) }
            assertFalse("$label: no date in the version line", " | " in version.text)
        }
        // Without the main action cell the version lines of a 180dp cell get about 125dp instead of about 70dp.
        // zh-CN: 没有主操作格后, 180dp 单元格的版本行由约 70dp 增至约 125dp.
        val middle = row.findViewById<View>(R.id.item_middle_area)
        if (widthDp == 180) assertTrue("$label: the version lines have room (${middle.width / density} dp)", middle.width >= px(100))
        listOf(R.id.version_info, R.id.author).forEach { id ->
            val line = row.findViewById<TextView>(id)
            val name = row.resources.getResourceEntryName(id)
            assertEquals("$label: $name shown", View.VISIBLE, line.visibility)
            assertTrue("$label: $name has room (${line.width} px)", line.width >= px(40))
            val needed = kotlin.math.ceil(line.paint.measureText(line.text.toString())).toInt() + line.compoundPaddingLeft + line.compoundPaddingRight
            val ellipsized = (line.layout?.getEllipsisCount(0) ?: 0) > 0
            assertEquals("$label: $name shortened exactly when it does not fit ($needed px in ${middle.width} px)", needed > middle.width, ellipsized)
        }
        if (!item.isInstalled || !item.isUpdatable) return
        val update = row.findViewById<View>(R.id.btn_update)
        val line = row.findViewById<PluginCenterUpdateLine>(R.id.update_line)
        assertEquals("$label: the button shows where it fits", line.buttonFits, update.visibility == View.VISIBLE)
        if (widthDp == 180) assertFalse("$label: no Update button in 180dp", line.buttonFits)
        assertEquals("$label: Updatable badge shown", !narrow, row.findViewById<View>(R.id.updatable_badge).visibility == View.VISIBLE)
        val entries = if (narrow) listOf(R.id.version_lines) else listOf(R.id.version_lines, R.id.updatable_badge)
        listener.calls.clear()
        entries.forEach { id ->
            val entry = row.findViewById<View>(id)
            val name = row.resources.getResourceEntryName(id)
            assertTrue("$label: $name can be tapped", entry.isClickable && entry.isEnabled)
            assertNotNull("$label: $name shows its press", entry.background)
            assertTrue(entry.performClick())
        }
        assertEquals("$label: the version lines (and the badge) start the update", List(entries.size) { "update ${item.packageName}" }, listener.calls)
        listener.calls.clear()
    }

    private fun move(file: File, name: String) {
        val dir = File(context.filesDir, "pc2-p9").apply { mkdirs() }
        file.copyTo(File(dir, "$name.png"), overwrite = true)
        File(file.parentFile, "$name.txt").takeIf { it.exists() }?.copyTo(File(dir, "$name.txt"), overwrite = true)
    }

    private fun saveBitmap(name: String, bitmap: Bitmap) {
        val dir = File(context.filesDir, "pc2-p9").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun thePageItsMenuItemAndTheSettingsPageShareTheColumnSettings() {
        ActivityScenario.launch(PluginCenterActivity::class.java).use { scenario ->
            lateinit var fragment: PluginCenterFragment
            lateinit var model: PluginCenterViewModel
            scenario.onActivity { activity ->
                activity.supportFragmentManager.executePendingTransactions()
                fragment = activity.supportFragmentManager.findFragmentById(R.id.fragment_plugin_center) as PluginCenterFragment
                model = androidx.lifecycle.ViewModelProvider(fragment)[PluginCenterViewModel::class.java]
                (field(model, "loadJob") as? Job)?.cancel()
                fragment.setFilterState(PluginFilterStore.defaultFilterState())
                @Suppress("UNCHECKED_CAST")
                (field(model, "_items") as MutableStateFlow<List<PluginCenterItem>>).value = items(12)
            }
            fun list(): RecyclerView {
                lateinit var view: RecyclerView
                scenario.onActivity { view = fragment.requireView().findViewById(R.id.plugin_center_recycler_view) }
                return view
            }
            fun awaitColumns(expected: Int, message: String) {
                val deadline = SystemClock.uptimeMillis() + 10_000L
                var shown = -1
                var columns = -1
                while (SystemClock.uptimeMillis() < deadline) {
                    scenario.onActivity {
                        val view = list()
                        columns = (view.layoutManager as ColumnGridLayoutManager).columns
                        shown = (0 until view.childCount).map { view.getChildAt(it).left }.distinct().size
                    }
                    if (columns == expected && shown == expected) return
                    SystemClock.sleep(50L)
                }
                assertEquals("$message: columns", expected, columns)
                assertEquals("$message: columns shown", expected, shown)
            }
            var landscapeNow = false
            var autoCount = 0
            val fixedCounts = IntArray(5)
            scenario.onActivity {
                val view = list()
                landscapeNow = ColumnPolicy.isLandscape(view.width, view.height)
                autoCount = PluginCenterColumns.policy.columns(view.width, view.paddingLeft, view.paddingRight, density)
                // A fixed count up to the limit of the list (docs/multi-column/ROADMAP.md T2): a phone in portrait shows 2 of 3 or 4.
                // zh-CN: 固定列数不超过列表的上限 (docs/multi-column/ROADMAP.md T2): 手机竖屏设 3 或 4 时显示 2 列.
                (1..4).forEach { fixedCounts[it] = PluginCenterColumns.policy.columns(view.width, view.paddingLeft, view.paddingRight, density, it) }
            }
            awaitColumns(autoCount, "auto")
            (1..4).forEach { fixed ->
                scenario.onActivity {
                    PluginCenterKeys.setColumnsSetting(landscapeNow, fixed)
                    fragment.reloadColumnSettings()
                }
                awaitColumns(fixedCounts[fixed], "setting $fixed")
                // A tightened count leaves the stored value as it is (docs/multi-column/ROADMAP.md T2).
                // zh-CN: 收紧后的列数不改写存储值 (docs/multi-column/ROADMAP.md T2).
                scenario.onActivity { assertEquals("setting $fixed stays stored", fixed, PluginCenterKeys.columnsSetting(landscapeNow)) }
            }
            // Appendix A Q58 A: the standalone page (settings theme) draws the lines of the home tab under every cell.
            // zh-CN: 附录 A Q58 A: 独立页 (设置页主题) 在每个单元格下方画出主页标签的线.
            scenario.onActivity {
                val view = list()
                val first = view.getChildAt(0)
                assertTrue("A line under the cells", view.layoutManager!!.getBottomDecorationHeight(first) > 0)
            }
            // A row inserted above the top (a newly installed plugin pinned first) shows at the top-left cell of the grid.
            // zh-CN: 插入到顶部之上的行 (置顶的新安装插件) 显示在网格左上角的单元格.
            val pinned = PluginCenterRowSheets.installedPlain("pinned").copy(title = "Pinned first")
            // The list of the page may still be loading: its first rows come in chunks over frames and a refresh replaces
            // them, superseding a list submitted in between (the callbacks of a superseded submission never run). So the row
            // is inserted once the list has not changed for 500ms, and again when a later refresh replaces the rows.
            // zh-CN: 页面的列表可能仍在加载: 首批行分帧提交, 刷新时整体替换, 并取代其间提交的列表 (被取代的提交不再回调).
            // 因此等列表 500ms 不变后再插入, 之后的刷新替换各行时再插入一次.
            @Suppress("UNCHECKED_CAST")
            val pageAdapter = { field(fragment, "adapter") as PluginCenterItemAdapter }
            var shownList: List<PluginCenterItem>? = null
            var unchangedSince = SystemClock.uptimeMillis()
            val settleDeadline = SystemClock.uptimeMillis() + 10_000L
            while (SystemClock.uptimeMillis() < settleDeadline) {
                var current: List<PluginCenterItem>? = null
                scenario.onActivity { current = pageAdapter().items() }
                if (current !== shownList) {
                    shownList = current
                    unchangedSince = SystemClock.uptimeMillis()
                } else if (SystemClock.uptimeMillis() - unchangedSince >= 500L) {
                    break
                }
                SystemClock.sleep(50L)
            }
            var pinnedAt = 0L
            val pin = {
                val adapter = pageAdapter()
                val now = SystemClock.uptimeMillis()
                if (adapter.items().firstOrNull()?.title != pinned.title && now - pinnedAt >= 300L) {
                    pinnedAt = now
                    list().scrollToPosition(0)
                    adapter.updateData(listOf(pinned) + adapter.items().filter { it.title != pinned.title })
                }
            }
            scenario.onActivity { pin() }
            val pinDeadline = SystemClock.uptimeMillis() + 10_000L
            var firstTitle: String? = null
            var firstPosition = -1
            while (SystemClock.uptimeMillis() < pinDeadline) {
                scenario.onActivity {
                    pin()
                    val view = list()
                    val grid = view.layoutManager as ColumnGridLayoutManager
                    firstPosition = grid.findFirstVisibleItemPosition()
                    firstTitle = grid.findViewByPosition(0)?.findViewById<TextView>(R.id.title)?.text?.toString()
                }
                if (firstPosition == 0 && firstTitle == pinned.title) break
                SystemClock.sleep(50L)
            }
            assertEquals("The pinned row is the first shown", 0, firstPosition)
            assertEquals(pinned.title, firstTitle)
            // The menu item opens the dialog; a choice applies at once. zh-CN: 菜单项打开对话框; 选择后立即生效.
            var dialog: MaterialDialog? = null
            scenario.onActivity { activity ->
                val toolbar = activity.findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
                val item = toolbar.menu.findItem(R.id.action_columns)
                assertNotNull("The menu item \"Columns\"", item)
                assertEquals(activity.getString(R.string.text_explorer_columns), item.title.toString())
                assertTrue(activity.onOptionsItemSelected(item))
            }
            scenario.onActivity { dialog = fragment.showColumnsDialog() }
            scenario.onActivity {
                val group = dialog!!.customView!!.findViewById<RadioGroup>(if (landscapeNow) R.id.explorer_columns_landscape else R.id.explorer_columns_portrait)
                group.findViewWithTag<RadioButton>(2).performClick()
            }
            awaitColumns(2, "dialog 2")
            scenario.onActivity {
                assertEquals(2, PluginCenterKeys.columnsSetting(landscapeNow))
                dialog!!.dismiss()
            }
        }
        // The settings page: one item "Columns" with a summary of both orientations and the long-click text.
        // zh-CN: 设置页: 一个 "列数" 项, 副标题含两个方向, 长按说明.
        ActivityScenario.launch(PluginCenterSettingsActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.supportFragmentManager.executePendingTransactions()
                val settings = activity.supportFragmentManager.fragments.filterIsInstance<PluginCenterSettingsFragment>().first()
                val preference = settings.findPreference<Preference>("plugin_center_columns")
                assertNotNull("The settings item \"Columns\"", preference)
                assertEquals(activity.getString(R.string.text_explorer_columns), preference!!.title.toString())
                assertTrue("Summary: ${preference.summary}", preference.summary.toString().isNotBlank())
                assertEquals(PluginCenterColumns.summary(activity), preference.summary.toString())
            }
        }
    }

    @Test
    fun theWizardSplitsItsPluginsIntoColumnsWithTheHeadersAcross() {
        val selections = mutableListOf<Set<String>>()
        instrumentation.runOnMainSync {
            val themed = PluginCenterRowSheets.themed(context, Look())
            val adapter = PluginInstallWizardAdapter(object : PluginInstallWizardAdapter.Listener {
                override fun onSelectionChanged(selectedPackageNames: Set<String>) {
                    selections += selectedPackageNames
                }

                override fun onDetails(item: PluginInstallWizardItem) = Unit
            })
            val wizardItems = (0 until 5).map { wizardItem("image$it", PluginInstallWizardCategory.IMAGE) } +
                    (0 until 4).map { wizardItem("tool$it", PluginInstallWizardCategory.TOOLS) }
            adapter.submit(wizardItems)
            val manager = adapter.gridLayoutManager(themed)
            val list = RecyclerView(themed).apply {
                layoutManager = manager
                itemAnimator = null
                this.adapter = adapter
            }
            fun layout(widthDp: Int) {
                list.measure(View.MeasureSpec.makeMeasureSpec(px(widthDp), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(px(2000), View.MeasureSpec.EXACTLY))
                list.layout(0, 0, px(widthDp), px(2000))
            }
            // "Auto": a 560dp dialog keeps one column, a 1000dp wide one gets 3. zh-CN: "自动": 560dp 的对话框为单列, 1000dp 宽时为 3 列.
            layout(560)
            assertEquals(1, manager.columns)
            layout(1000)
            assertEquals(3, manager.columns)
            PluginCenterKeys.setColumnsSetting(false, 2)
            PluginCenterKeys.setColumnsSetting(true, 2)
            manager.reload()
            layout(1000)
            assertEquals(2, manager.columns)
            val children = (0 until list.childCount).map(list::getChildAt)
            children.forEach { child ->
                val position = list.getChildAdapterPosition(child)
                if (adapter.isHeader(position)) {
                    assertEquals("Header $position takes the whole row", list.width, child.width)
                } else {
                    assertTrue("Plugin $position takes one of 2 columns (${child.width} of ${list.width})", child.width <= list.width / 2 + 1)
                }
            }
            val headers = children.filter { adapter.isHeader(list.getChildAdapterPosition(it)) }
            assertEquals("Two category headers", 2, headers.size)
            headers.forEach { assertEquals("A header starts at the left", 0, it.left) }
            // Ticking still works in the grid: a category header ticks its plugins, a cell of the other category one more.
            // zh-CN: 网格中勾选照常: 分类标题勾选其中的插件, 另一分类的单元格再勾选一个.
            fun categoryAfter(header: View): Set<String> {
                val start = list.getChildAdapterPosition(header) + 1
                return (start until adapter.itemCount).takeWhile { !adapter.isHeader(it) }.map { position ->
                    val child = children.first { list.getChildAdapterPosition(it) == position }
                    child.findViewById<TextView>(R.id.plugin_install_wizard_item_title).text.toString()
                }.toSet()
            }
            val firstCategory = categoryAfter(headers.first())
            val lastCategory = categoryAfter(headers.last())
            assertTrue(headers.first().performClick())
            assertEquals(firstCategory, adapter.selectedPackageNames)
            val lastCell = children.last { !adapter.isHeader(list.getChildAdapterPosition(it)) }
            assertTrue(lastCell.performClick())
            assertEquals(firstCategory + lastCategory.last(), adapter.selectedPackageNames)
            assertFalse(selections.isEmpty())
            list.adapter = null
        }
    }

    private fun wizardItem(name: String, category: PluginInstallWizardCategory) = PluginInstallWizardItem(
        packageName = name, title = name, category = category,
        inStandard = false, inMinimal = false, isInstalled = false, apkUrl = "https://example.test/$name.apk",
        apkSha256 = null, apkSizeBytes = null, iconUrl = null, nightIconUrl = null,
    )

    private fun field(owner: Any, name: String): Any? = owner.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(owner)
}
