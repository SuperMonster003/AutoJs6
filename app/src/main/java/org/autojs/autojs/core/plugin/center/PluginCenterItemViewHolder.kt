package org.autojs.autojs.core.plugin.center

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.TransitionDrawable
import android.text.format.Formatter
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.TouchDelegate
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.appcompat.widget.ForwardingListener
import androidx.appcompat.widget.PopupMenu
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.ViewCompat
import androidx.core.view.children
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.CompoundButtonCompat
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.RequestBuilder
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import de.hdodenhof.circleimageview.CircleImageView
import me.zhanghai.android.materialprogressbar.MaterialProgressBar
import org.autojs.autojs.core.plugin.center.PluginCenterRowDownloadPolicy.Button
import org.autojs.autojs.core.plugin.center.PluginCenterRowDownloadPolicy.Presentation
import org.autojs.autojs.core.plugin.center.PluginCenterRowDownloadPolicy.Status
import org.autojs.autojs.core.plugin.center.PluginCenterRowCompaction.Width
import org.autojs.autojs.core.plugin.center.download.PluginDownloadFailure
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs.util.IntentUtils
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs.util.ViewUtils.colorFilterWithDesaturateOrNull
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.PluginCenterRecyclerViewItemBinding
import kotlin.math.roundToInt

/** The state icon at the end of the title of a narrow cell (T104). zh-CN: 窄单元格标题末尾的状态图标 (T104). */
internal enum class TitleStatus { NONE, DOWNLOAD, STOP, INSTALLING, INSTALL, FAILURE, ENABLE_FAILED }

class PluginCenterItemViewHolder(
    private val itemViewBinding: PluginCenterRecyclerViewItemBinding,
    private val listener: PluginCenterItemAdapter.Listener,
    private val downloads: PluginCenterRowDownloads = PluginCenterRowDownloads.NONE,
    // Set on a page whose rows cannot install (plugin-center P23.2). zh-CN: 行不能安装的页面设置此项 (plugin-center P23.2).
    private val lock: PluginCenterRowLock? = null,
    // The selection of the list, none on a page without one (plugin-center P25). zh-CN: 列表的选择, 没有选择的页面不传入 (plugin-center P25).
    private val selection: PluginCenterRowSelection? = null,
) : RecyclerView.ViewHolder(itemViewBinding.root) {

    private val context = itemViewBinding.root.context

    private val themeColor = ThemeColorManager.colorPrimary
    private val adjustedTextContrastColor =
        ColorUtils.adjustColorForContrast(context.getColor(R.color.window_background), themeColor, 3.2)
    private val adjustedImageContrastColor =
        ColorUtils.adjustColorForContrast(context.getColor(R.color.window_background), themeColor, 2.3)
    private val colorPrimary = context.getColor(R.color.text_color_primary)
    private val colorPrimaryA30 = context.getColor(R.color.text_color_primary_alpha_30)
    private val colorPrimaryA20 = context.getColor(R.color.text_color_primary_alpha_20)
    private val colorPrimaryA70 = context.getColor(R.color.text_color_primary_alpha_70)
    private val colorCaution = context.getColor(R.color.dialog_button_caution)

    // The title says the state of the plugin in every cell (T49): the theme color for a new installation, the caution color
    // after enabling failed (another one near red when the theme color is close to it), both at a contrast of 4.5 for the
    // text; dimmed while off. The "New" and "Enabling failed" badges of a wider cell take the same colors.
    // zh-CN: 标题在每种单元格中都表达插件的状态 (T49): 新安装取主题色, 启用失败取警示色 (主题色与之接近时改用另一种近红色), 二者都按文字对比度
    // 4.5 调整; 停用时变淡. 较宽单元格中的 "新安装" 与 "启用失败" 提示取同样的颜色.
    private val newInstallTitleColor =
        ColorUtils.adjustColorForContrast(context.getColor(R.color.window_background), themeColor, 4.5)
    private val enableFailedTitleColor = PluginCenterTitleColors.caution(
        newInstallTitleColor,
        (listOf(colorCaution) + PluginCenterTitleColors.CAUTION_ALTERNATIVES.toList())
            .map { ColorUtils.adjustColorForContrast(context.getColor(R.color.window_background), it, 4.5) },
    )
    private val colorPrimaryA60 = context.getColor(R.color.text_color_primary_alpha_60)

    // The check mark of "Enabled" in "More" takes the theme color, as ThemeColorMenuCheckBox does.
    // zh-CN: "更多" 中 "已启用" 的勾选标记取主题色, 与 ThemeColorMenuCheckBox 一致.
    private val menuCheckTint = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
        intArrayOf(adjustedImageContrastColor, context.getColor(R.color.day_night_alpha_40)),
    )

    private val iconView: CircleImageView = itemViewBinding.icon

    private val titleView = itemViewBinding.title
    private val versionInfoView = itemViewBinding.versionInfo
    private val authorView = itemViewBinding.author
    private val descriptionView = itemViewBinding.description

    private val switchView = itemViewBinding.sw
    private val downloadButton = itemViewBinding.downloadButton
    private val moreButton = itemViewBinding.more

    private val updatableBadgeView = itemViewBinding.updatableBadge
    private val attentionBadgeView = itemViewBinding.attentionBadge
    private val versionInfoForUpdateView = itemViewBinding.versionInfoForUpdate
    private val updateLineView = itemViewBinding.updateLine
    private val btnUpdateView = itemViewBinding.btnUpdate
    private val middleAreaView = itemViewBinding.itemMiddleArea
    private val versionLinesView = itemViewBinding.versionLines
    private val textAreaView = itemViewBinding.textArea
    private val updateButtonTouchHeight = itemViewBinding.root.resources.getDimensionPixelSize(R.dimen.plugin_center_update_button_touch_height)
    private val updateButtonTouchRect = Rect()
    private val badgeTouchRect = Rect()
    private val density = context.resources.displayMetrics.density
    private val textAreaStartMargin = (textAreaView.layoutParams as ViewGroup.MarginLayoutParams).marginStart

    // Press feedback of the update entries, set only while they can be tapped: a background of a view that cannot be
    // tapped would also show the press of the whole text column (T49).
    // zh-CN: 更新入口的按压反馈, 只在可点时设置: 不可点的视图若有背景, 按下整个文字列时也会随之显示按压效果 (T49).
    private val versionLinesPress = selectableBackground()
    private val badgePress = selectableBackground()

    /** Whether the row shows the update entries now; tests read it. zh-CN: 行当前是否显示更新入口; 供测试读取. */
    internal var hasUpdateEntries = false
        private set

    /**
     * The width class of the cell ([PluginCenterRowCompaction.Width]); set before each measure, tests read it.
     * zh-CN: 单元格的宽度档 ([PluginCenterRowCompaction.Width]); 每次测量前设置, 供测试读取.
     */
    internal var widthClass = Width.WIDE
        private set

    /** Whether the cell is narrow; tests read it. zh-CN: 单元格是否为窄单元格; 供测试读取. */
    internal val isNarrow: Boolean get() = widthClass == Width.NARROW

    /** The state icon at the end of the title of a narrow cell (T104); tests read it. zh-CN: 窄单元格标题末尾的状态图标 (T104); 供测试读取. */
    internal var titleStatus = TitleStatus.NONE
        private set

    // Whether the row looks enabled (an installed plugin that is off does not). zh-CN: 行是否显示为启用 (已安装且关闭的插件不是).
    private var visualEnabled = true
    private var boundAttention: PluginCenterAttention? = null

    /** The "More" menu while it shows; tests read it. zh-CN: 正在显示的 "更多" 菜单; 供测试读取. */
    internal var shownMoreMenu: PopupMenu? = null
        private set

    private var lastBoundPackageName: String? = null
    private var hasRemoteIconRequest = false
    private lateinit var currentItem: PluginCenterItem

    /** The item bound now; tests read it. zh-CN: 当前绑定的条目; 供测试读取. */
    internal val boundItem: PluginCenterItem get() = currentItem

    // The download state of the bound plugin, observed from bind to recycle (plugin-center T9).
    // zh-CN: 已绑定插件的下载状态, 从绑定到回收期间观察 (plugin-center T9).
    private var downloadObservation: AutoCloseable? = null
    private var observedPackageName: String? = null
    private var downloadState: PluginDownloadState = PluginDownloadState.Idle

    /** What the row shows for its download now; tests read it. zh-CN: 行当前针对其下载显示的内容; 供测试读取. */
    internal var downloadPresentation: Presentation = PluginCenterRowDownloadPolicy.IDLE
        private set

    private val iconPadding = context.resources.getDimensionPixelSize(R.dimen.plugin_center_row_icon_padding)
    private val stopIconPadding = context.resources.getDimensionPixelSize(R.dimen.plugin_center_download_stop_padding)

    private val titleRowView = itemViewBinding.titleRow
    private val titleIconView = itemViewBinding.titleIcon
    private val titleStatusView = itemViewBinding.titleStatus
    private val titleStatusButton = itemViewBinding.titleStatusButton
    private var titleRing: MaterialProgressBar? = null
    private val titleStopPadding = context.resources.getDimensionPixelSize(R.dimen.plugin_center_title_stop_padding)
    private val titleInstallPadding = context.resources.getDimensionPixelSize(R.dimen.plugin_center_title_install_padding)
    private val installIconPadding = context.resources.getDimensionPixelSize(R.dimen.plugin_center_install_icon_padding)
    private val titleIconSize = context.resources.getDimensionPixelSize(R.dimen.plugin_center_title_icon_size)
    private val titleIconSizeNarrow = context.resources.getDimensionPixelSize(R.dimen.plugin_center_title_icon_size_narrow)
    private val titleIconShift = context.resources.getDimensionPixelSize(R.dimen.plugin_center_title_icon_shift)

    // The image of the large icon the small one was made from, and its size. zh-CN: 小图标所取自的大图标图片及其尺寸.
    private var smallIconSource: Drawable? = null
    private var smallIconSourceBitmap: Bitmap? = null
    private var smallIconSizePx = 0
    private val titleStatusTouchSize = context.resources.getDimensionPixelSize(R.dimen.plugin_center_title_status_touch_size)
    private val titleStatusTouchRect = Rect()
    private val rowEndPadding = itemViewBinding.root.paddingEnd
    private val narrowRowEndPadding = context.resources.getDimensionPixelSize(R.dimen.plugin_center_row_narrow_end_padding)
    private val titleRowEndPadding = titleRowView.paddingEnd

    // The selection state the cell shows (plugin-center P25): while plugins are selected, the whole cell toggles its own
    // selection, except a long press on the large icon, which keeps its shortcut.
    // zh-CN: 单元格显示的选择状态 (plugin-center P25): 有插件被选中时, 整个单元格切换自身的选择, 只有长按大图标仍是原来的快捷操作.
    private var selectionActive = false
    private var selected = false
    private var interceptingGesture = false
    private val moreIconTint = ImageViewCompat.getImageTintList(moreButton)
    private val selectedBackgroundColor = context.getColor(R.color.window_background_selected)
    private val selectionCheckedTint = ColorStateList.valueOf(adjustedImageContrastColor)
    private val selectionUncheckedTint = ColorStateList.valueOf(context.getColor(R.color.day_night_alpha_40))

    /** Whether the cell shows the selection state and is selected; tests read them. zh-CN: 单元格是否显示选择状态及是否被选中; 供测试读取. */
    internal val isSelectionShown: Boolean get() = selectionActive
    internal val isShownSelected: Boolean get() = selected

    private var downloadRing: MaterialProgressBar? = null
    private var downloadStatusView: View? = null
    private var downloadStatusProgress: MaterialProgressBar? = null
    private var downloadStatusText: TextView? = null

    init {
        // The main action cell is as wide as the wider of the switch and the download button in every row, so its center and
        // the "More" cell stay at the same x whichever of the two a row shows (plugin-center T25).
        // zh-CN: 主操作格在每一行都取开关与下载按钮中较宽者的宽度, 因此无论行显示哪一个, 其中心与 "更多" 格的 x 都相同 (plugin-center T25).
        itemViewBinding.primaryAction.updateLayoutParams { width = primaryActionWidth(switchView) }
        // The text column is one accessibility stop and opens the details (D17); the buttons inside keep their own taps.
        // The whole cell opens them too and shows the press, also where a grid row leaves it empty below its content
        // (Q201, T102): the cell takes on the pressed state of the text column and its touch point.
        // zh-CN: 文字列是一个无障碍焦点, 点按打开详情 (D17); 其中的按钮仍各自响应点按. 整个单元格同样打开详情并显示按压效果, 包括网格行中
        // 内容下方的空白 (Q201, T102): 单元格取用文字列的按下状态与触点.
        itemViewBinding.textArea.setOnClickListener { onCellClick() }
        itemViewBinding.root.setOnClickListener { onCellClick() }
        itemViewBinding.root.pressSource = itemViewBinding.textArea
        // A long press on the cell starts the selection (plugin-center P25); the large icon keeps its own long press.
        // zh-CN: 长按单元格开始选择 (plugin-center P25); 大图标保留自己的长按.
        if (selection != null) {
            itemViewBinding.textArea.setOnLongClickListener { onCellLongClick() }
            itemViewBinding.root.setOnLongClickListener { onCellLongClick() }
            itemViewBinding.root.interceptTouch = ::interceptWhileSelecting
        }
        @Suppress("ClickableViewAccessibility")
        itemViewBinding.textArea.setOnTouchListener { view, event ->
            itemViewBinding.root.drawableHotspotChanged(event.x + view.left, event.y + view.top)
            false
        }
        btnUpdateView.setOnClickListener { listener.onUpdate(currentItem) }
        // While there is an update, the two version lines and the "Updatable" badge act as the "Update" button (T49).
        // zh-CN: 有更新时, 新旧版本两行与 "可更新" 提示的作用同 "更新" 按钮 (T49).
        versionLinesView.setOnClickListener { listener.onUpdate(currentItem) }
        updatableBadgeView.setOnClickListener { listener.onUpdate(currentItem) }
        moreButton.setOnClickListener { showMoreMenu() }
        // The state icon of a narrow cell acts as the button it stands for, the warning shows the error (T104).
        // zh-CN: 窄单元格的状态图标与其代表的按钮作用相同, 警告图标显示错误 (T104).
        titleStatusButton.setOnClickListener {
            when {
                titleStatus == TitleStatus.ENABLE_FAILED -> listener.onEnableFailure(currentItem)
                currentItem.isInstalled -> listener.onUpdate(currentItem)
                else -> listener.onInstall(currentItem)
            }
        }
        // The small icon before the title shows what the large one shows, also an image a request loads later (T112).
        // zh-CN: 标题前的小图标显示大图标所显示的图片, 包括稍后由请求加载的图片 (T112).
        itemViewBinding.icon.onImageChanged = { drawable -> showSmallIcon(drawable) }
        // A narrow cell leaves out the icon, the main action cell and the badges before it is measured (appendix A Q92, T49).
        // zh-CN: 窄单元格在测量前省略图标, 主操作格与提示文字 (附录 A Q92, T49).
        itemViewBinding.root.beforeMeasure = ::compactRow
        // The "Update" pill is only as high as its text line, so the version lines keep one spacing; a touch delegate on the
        // middle area gives it a touch height of 32dp (appendix A Q55). The badge gets the same height from the text column.
        // zh-CN: "更新" 胶囊只与其文字行同高, 版本各行保持同一间距; 中间区域上的触摸代理使其可点高度为 32dp (附录 A Q55). 提示文字由文字列取得同样的高度.
        val relayout = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateUpdateButtonTouchArea() }
        middleAreaView.addOnLayoutChangeListener(relayout)
        versionLinesView.addOnLayoutChangeListener(relayout)
        btnUpdateView.addOnLayoutChangeListener(relayout)
        val badgeRelayout = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateBadgeTouchArea() }
        textAreaView.addOnLayoutChangeListener(badgeRelayout)
        updatableBadgeView.addOnLayoutChangeListener(badgeRelayout)
        titleStatusButton.addOnLayoutChangeListener(badgeRelayout)
    }

    /**
     * The small title icon shows [drawable], the image of the large icon (T112): the last layer of a cross-fade (its first
     * layer is the placeholder), as a bitmap at the size the small icon is shown in pixels ([PluginIconScaling]: the
     * renderer shrinking the 192 px image of the large icon on its own drew the strokes far too pale, maintainer
     * 2026-11-19); the same image at the same size is not scaled again.
     * zh-CN: 标题前的小图标显示 [drawable], 即大图标的图片 (T112): 取淡入淡出的最后一层 (第一层是占位图), 按小图标显示的像素尺寸生成位图
     * ([PluginIconScaling]: 由渲染器自行缩小大图标 192 px 的图片时笔画过浅, 维护者 2026-11-19); 同一图片同一尺寸不重复缩放.
     */
    private fun showSmallIcon(drawable: Drawable?) {
        val image = (drawable as? TransitionDrawable)?.let { it.getDrawable(it.numberOfLayers - 1) } ?: drawable
        val size = if (isNarrow) titleIconSizeNarrow else titleIconSize
        val bitmap = (image as? BitmapDrawable)?.bitmap
        if (image != null && size == smallIconSizePx && (image === smallIconSource || (bitmap != null && bitmap === smallIconSourceBitmap))) return
        smallIconSource = image
        smallIconSourceBitmap = bitmap
        smallIconSizePx = size
        val scaled = image?.let { PluginIconScaling.scaledTo(it, size) }
        titleIconView.setImageDrawable(
            when {
                scaled != null -> BitmapDrawable(context.resources, scaled)
                else -> image?.constantState?.newDrawable(context.resources)?.mutate()?.apply { alpha = 255 } ?: image
            }
        )
    }

    /**
     * The three widths of [PluginCenterRowCompaction]: a compact or narrow cell shows a small icon before the title in
     * place of the large one (the texts then start at the inset of the row, Q209, T111, T112); a narrow one also hides the
     * main action cell, whose action moves into "More", and every state text, shows the state as an icon at the end of the
     * title and ends 4dp closer to its edge, "More" with it (T49, T104, T110).
     * zh-CN: [PluginCenterRowCompaction] 的三档宽度: 紧凑与窄单元格以标题前的小图标代替大图标 (文字随即从行的内边距处开始, Q209, T111, T112);
     * 窄单元格还隐藏主操作格 (其操作移入 "更多") 与所有状态文字, 在标题末尾以图标表示状态, 并且末端 (连同 "更多") 向边缘靠近 4dp (T49, T104, T110).
     */
    private fun compactRow(widthPx: Int) {
        val width = PluginCenterRowCompaction.widthOf(widthPx, density)
        if (width == widthClass) return
        val wasNarrow = isNarrow
        widthClass = width
        val narrow = width == Width.NARROW
        iconView.isVisible = width == Width.WIDE
        titleIconView.isVisible = width != Width.WIDE
        titleIconView.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            val size = if (narrow) titleIconSizeNarrow else titleIconSize
            this.width = size
            height = size
        }
        // The title row, not the icon, moves 2dp to the start: inside the padding of the text column, so the icon is not
        // clipped at its edge (maintainer 2026-11-19); the title keeps its place after the icon.
        // zh-CN: 向起始方向移 2dp 的是标题行而不是图标: 位于文字列的内边距之内, 图标边缘因此不会被裁掉 (维护者 2026-11-19); 标题在图标之后的位置不变.
        titleRowView.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginStart = if (width == Width.WIDE) 0 else -titleIconShift }
        if (width != Width.WIDE) showSmallIcon(iconView.drawable)
        applySelectionLook()
        textAreaView.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginStart = if (width == Width.WIDE) textAreaStartMargin else 0 }
        itemViewBinding.root.run { setPaddingRelative(paddingStart, paddingTop, if (narrow) narrowRowEndPadding else rowEndPadding, paddingBottom) }
        titleRowView.run { setPaddingRelative(paddingStart, paddingTop, if (narrow) 0 else titleRowEndPadding, paddingBottom) }
        updateLineView.buttonAllowed = !narrow
        // The items of a menu that shows belong to the other width. zh-CN: 正在显示的菜单的项属于另一种宽度.
        if (narrow != wasNarrow) shownMoreMenu?.dismiss()
        // A cell may be measured before its first bind. zh-CN: 单元格可能在首次绑定前就被测量.
        if (!::currentItem.isInitialized) return
        bindAttentionBadge(boundAttention)
        renderVersionLines(currentItem)
        renderDownload()
        applyNarrowDimming()
    }

    /**
     * The current and the new version; a narrow cell leaves out the dates (Q203, T103).
     * zh-CN: 当前版本与新版本; 窄单元格不带日期 (Q203, T103).
     */
    private fun renderVersionLines(item: PluginCenterItem) {
        versionInfoView.text = PluginCenterRowCompaction.versionSummary(item.versionName, item.versionCode, item.versionDate, isNarrow)
            .takeUnless { it.isBlank() }
            ?: "[ ${context.getString(R.string.text_unknown_version_for_plugin)} ]"
        if (PluginCenterRowUpdateEntries.applies(item)) {
            versionInfoForUpdateView.text = item.updatableVersionCode?.let { code ->
                PluginCenterRowCompaction.versionSummary(item.updatableVersionName ?: item.versionName, code, item.updatableVersionDate, isNarrow)
            }
        }
    }

    private fun updateUpdateButtonTouchArea() {
        if (!updateLineView.isVisible || !btnUpdateView.isVisible || btnUpdateView.height == 0) {
            if (middleAreaView.touchDelegate != null) middleAreaView.touchDelegate = null
            updateButtonTouchRect.setEmpty()
            return
        }
        val rect = Rect(0, 0, btnUpdateView.width, btnUpdateView.height)
        middleAreaView.offsetDescendantRectToMyCoords(btnUpdateView, rect)
        val extra = (updateButtonTouchHeight - rect.height()).coerceAtLeast(0)
        rect.top -= extra / 2
        rect.bottom += extra - extra / 2
        if (rect == updateButtonTouchRect && middleAreaView.touchDelegate != null) return
        updateButtonTouchRect.set(rect)
        middleAreaView.touchDelegate = TouchDelegate(rect, btnUpdateView)
    }

    /**
     * The touch delegate of the text column: the state icon of a narrow cell, else the "Updatable" badge (Q55).
     * zh-CN: 文字列的触摸代理: 窄单元格的状态图标, 否则为 "可更新" 提示 (Q55).
     */
    private fun updateBadgeTouchArea() {
        if (titleStatusView.isVisible && titleStatusButton.height > 0) {
            val rect = Rect(0, 0, titleStatusButton.width, titleStatusButton.height)
            textAreaView.offsetDescendantRectToMyCoords(titleStatusButton, rect)
            val extraHeight = (titleStatusTouchSize - rect.height()).coerceAtLeast(0)
            val extraWidth = (titleStatusTouchSize - rect.width()).coerceAtLeast(0)
            rect.top -= extraHeight / 2
            rect.bottom += extraHeight - extraHeight / 2
            rect.left -= extraWidth / 2
            rect.right += extraWidth - extraWidth / 2
            badgeTouchRect.setEmpty()
            if (rect == titleStatusTouchRect && textAreaView.touchDelegate != null) return
            titleStatusTouchRect.set(rect)
            textAreaView.touchDelegate = TouchDelegate(rect, titleStatusButton)
            return
        }
        titleStatusTouchRect.setEmpty()
        if (!hasUpdateEntries || !updatableBadgeView.isVisible || updatableBadgeView.height == 0) {
            if (textAreaView.touchDelegate != null) textAreaView.touchDelegate = null
            badgeTouchRect.setEmpty()
            return
        }
        val rect = Rect(0, 0, updatableBadgeView.width, updatableBadgeView.height)
        textAreaView.offsetDescendantRectToMyCoords(updatableBadgeView, rect)
        val extra = (updateButtonTouchHeight - rect.height()).coerceAtLeast(0)
        rect.top -= extra / 2
        rect.bottom += extra - extra / 2
        if (rect == badgeTouchRect && textAreaView.touchDelegate != null) return
        badgeTouchRect.set(rect)
        textAreaView.touchDelegate = TouchDelegate(rect, updatableBadgeView)
    }

    private fun selectableBackground(): Drawable? {
        val value = TypedValue()
        if (!context.theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true) || value.resourceId == 0) return null
        return AppCompatResources.getDrawable(context, value.resourceId)?.mutate()
    }

    private fun bindAttentionBadge(attention: PluginCenterAttention?) {
        boundAttention = attention
        // A narrow cell colors the title instead (T49). zh-CN: 窄单元格改为给标题着色 (T49).
        attentionBadgeView.isVisible = attention != null && !isNarrow
        applyTitleColor()
        when (attention) {
            null -> Unit
            PluginCenterAttention.NEW_INSTALL -> {
                attentionBadgeView.setText(R.string.text_plugin_attention_new_install)
                attentionBadgeView.setTextColor(newInstallTitleColor)
            }
            PluginCenterAttention.ENABLE_FAILED -> {
                attentionBadgeView.setText(R.string.text_plugin_attention_enable_failed)
                attentionBadgeView.setTextColor(enableFailedTitleColor)
            }
        }
    }

    /**
     * The title in every cell (T49): the theme color for a new installation, the caution color after enabling failed,
     * dimmed while the plugin is off; in a narrow cell, which shows no "Updatable" badge, the theme color for an update too
     * (T104); otherwise the text color. A narrow cell has no badges, switch or icon to say these.
     * zh-CN: 每种单元格中的标题 (T49): 新安装取主题色, 启用失败取警示色, 插件关闭时变淡; 窄单元格不显示 "可更新" 提示, 有更新时也取主题色 (T104);
     * 其余情况取文字色. 窄单元格没有提示文字, 开关与图标表达这些状态.
     */
    private fun applyTitleColor() {
        val color = when {
            boundAttention == PluginCenterAttention.NEW_INSTALL -> newInstallTitleColor
            boundAttention == PluginCenterAttention.ENABLE_FAILED -> enableFailedTitleColor
            !visualEnabled -> colorPrimaryA60
            isNarrow && ::currentItem.isInitialized && PluginCenterRowUpdateEntries.applies(currentItem) -> newInstallTitleColor
            else -> colorPrimary
        }
        if (titleView.currentTextColor != color) titleView.setTextColor(color)
    }

    /**
     * A narrow cell dims the version, author and description lines of a plugin that is off, as it dims the title (T104).
     * zh-CN: 窄单元格中关闭的插件的版本, 作者与描述各行变淡, 与标题一样 (T104).
     */
    private fun applyNarrowDimming() {
        val dim = isNarrow && ::currentItem.isInitialized && currentItem.isInstalled && !visualEnabled
        val alpha = if (dim) NARROW_OFF_ALPHA else 1f
        if (middleAreaView.alpha != alpha) middleAreaView.alpha = alpha
        if (descriptionView.alpha != alpha) descriptionView.alpha = alpha
    }

    fun bind(item: PluginCenterItem) {
        currentItem = item
        val iconBackground = PluginIconBackgroundPolicy.resolve(
            item.packageName, ViewUtils.isNightModeEnabled, item.iconBackgroundColor,
            item.nightIconBackgroundColor, item.icon?.let(PluginInstalledIconResolver::backgroundForCurrentMode),
        )
        iconView.circleBackgroundColor = iconBackground
        titleIconView.circleBackgroundColor = iconBackground
        itemView.findViewById<android.widget.TextView>(R.id.native_alignment_badge).isVisible =
            PluginNativeAlignmentPolicy.needsWarning(item.nativePageAlignment, org.autojs.autojs.core.plugin.nativealign.NativePageSize.current())
        val previousPackageName = lastBoundPackageName
        lastBoundPackageName = item.packageName

        val cachedPackageIcon = getCachedRemotePackageIcon(item.packageName)
            ?: getCachedRemotePackageIcon(item.packageName, isNightModeEnabled = !ViewUtils.isNightModeEnabled)
        item.icon?.let {
            clearRemoteIconRequest()
            iconView.setImageDrawable(PluginInstalledIconResolver.forCurrentMode(it))
        } ?: item.remoteIconUrl?.takeIf { it.isNotBlank() }?.let { url ->
            val preferredUrl = PluginIconUrlResolver.resolveForCurrentMode(context, url, item.remoteNightIconUrl) ?: url
            val fallbackUrl = listOfNotNull(url, item.remoteNightIconUrl)
                .firstOrNull { it.isNotBlank() && it != preferredUrl }
            val fallback = getCachedRemoteIcon(preferredUrl)
                ?: cachedPackageIcon
                ?: fallbackUrl?.let(::getCachedRemoteIcon)
                ?: iconView.drawable
                    ?.takeIf { previousPackageName == item.packageName }
                    ?.let(::copyDrawableForIconCache)
                ?: buildFallbackIconDrawable()
            val packageCacheKey = packageIconCacheKey(item.packageName)
            var request = buildRemoteIconRequest(
                url = preferredUrl,
                fallback = fallback,
                cacheKeys = listOf(remoteIconCacheKey(preferredUrl), packageCacheKey),
            )
            if (fallbackUrl != null) {
                request = request.error(
                    buildRemoteIconRequest(
                        url = fallbackUrl,
                        fallback = fallback,
                        cacheKeys = listOf(remoteIconCacheKey(fallbackUrl), packageCacheKey),
                    )
                )
            }
            request.into(iconView)
            hasRemoteIconRequest = true
        } ?: run {
            clearRemoteIconRequest()
            iconView.setImageDrawable(
                cachedPackageIcon
                    ?: iconView.drawable?.takeIf { previousPackageName == item.packageName }
                    ?: buildFallbackIconDrawable()
            )
        }

        iconView.setOnClickListener {
            if (selectionActive) {
                selection?.onToggle(currentItem)
            } else if (currentItem.isInstalled) {
                IntentUtils.launchAppDetailsSettings(context, currentItem.packageName)
            } else {
                listener.onDetails(currentItem)
            }
        }
        iconView.setOnLongClickListener {
            if (currentItem.isInstalled) {
                val launchIntent = context.packageManager.getLaunchIntentForPackage(currentItem.packageName)
                if (launchIntent == null) {
                    ViewUtils.showToast(context, R.string.summary_plugin_no_launch_page, true)
                } else {
                    launchIntent.startSafely(context, true) { error ->
                        ViewUtils.showToast(context, error.message ?: context.getString(R.string.text_unavailable), true)
                    }
                }
            } else if (lock != null) {
                listener.onDetails(currentItem)
            } else {
                listener.onInstall(currentItem)
            }
            true
        }

        switchView.setOnCheckedChangeListener(null)
        switchView.isChecked = item.isEnabled
        val showInstallAction = !item.isInstalled
        switchView.isVisible = !showInstallAction
        downloadButton.isVisible = showInstallAction
        if (showInstallAction) {
            // The tap acts on the download state at tap time (D7). zh-CN: 点按时按当时的下载状态执行 (D7).
            downloadButton.setOnClickListener { listener.onInstall(currentItem) }
        } else {
            downloadButton.setOnClickListener(null)
        }

        bindAttentionBadge(item.attention)
        titleView.text = item.title.takeUnless { it.isBlank() }
            ?: "[ ${context.getString(R.string.text_unknown_title_for_plugin)} ]"
        renderVersionLines(item)
        authorView.text = item.author.takeUnless { it.isNullOrBlank() }
            ?: "[ ${context.getString(R.string.text_unknown_author_for_plugin)} ]"
        descriptionView.text = item.description.takeUnless { it.isNullOrBlank() }
            ?: if (item.isUnindexedLegacySdkPlugin()) {
                "[ ${context.getString(R.string.text_plugin_legacy_sdk_not_in_index)} ]"
            } else {
                "[ ${context.getString(R.string.text_unknown_description_for_plugin)} ]"
            }

        // D17: every row has the same two cells on the right, [main action][More]; the update of an installed plugin is the
        // "Update" button at the end of its new version line (when it fits there, T49), the version lines, the badge and an
        // item of "More"; the other actions are in "More" (T25, appendix A Q49).
        // zh-CN: D17: 每行右侧都是同样的两格 [主操作][更多]; 已安装插件的更新是新版本行末尾的 "更新" 按钮 (放得下时, T49), 版本两行, 提示文字
        // 与 "更多" 中的一项; 其余操作在 "更多" 中 (T25, 附录 A Q49).
        updateLineView.isVisible = PluginCenterRowUpdateEntries.applies(item)
        moreButton.contentDescription = context.getString(R.string.text_plugin_more_cd, item.displayTitle())
        if (previousPackageName != item.packageName) shownMoreMenu?.dismiss()

        val visualEnabled = if (item.isInstalled) switchView.isChecked else true
        observeDownload(item)
        applyUiBySwitch(visualEnabled, item)

        if (item.isInstalled) {
            switchView.setOnCheckedChangeListener { _, isChecked ->
                listener.onToggleEnable(currentItem, isChecked)
                applyUiBySwitch(isChecked, item)
            }
        } else {
            switchView.setOnCheckedChangeListener(null)
        }
        bindSelection()
    }

    private fun onCellClick() {
        val selection = selection
        if (selection != null && selection.isActive) selection.onToggle(currentItem) else listener.onDetails(currentItem)
    }

    private fun onCellLongClick(): Boolean {
        val selection = selection ?: return false
        if (selection.isActive) selection.onToggle(currentItem) else selection.onLongPress(currentItem)
        return true
    }

    /**
     * While plugins are selected, the cell takes every gesture from its buttons, so a tap anywhere toggles it; a gesture
     * that starts on the large icon stays with the icon (its tap toggles, its long press keeps the shortcut).
     * zh-CN: 有插件被选中时, 单元格从其按钮手中接管所有手势, 点按任意位置都切换选择; 从大图标开始的手势仍交给图标 (点按切换, 长按保留快捷操作).
     */
    private fun interceptWhileSelecting(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            interceptingGesture = selectionActive && !(iconView.isVisible && event.x >= iconView.left && event.x < iconView.right &&
                    event.y >= iconView.top && event.y < iconView.bottom)
        }
        return interceptingGesture
    }

    /**
     * Shows whether plugins are selected and whether this one is (plugin-center P25); a change of the selection binds only
     * this ([PluginCenterItemAdapter.PAYLOAD_SELECTION]).
     * zh-CN: 显示是否有插件被选中以及本插件是否被选中 (plugin-center P25); 选择变化时只绑定这一部分 ([PluginCenterItemAdapter.PAYLOAD_SELECTION]).
     */
    internal fun bindSelection() {
        val selection = selection
        selectionActive = selection != null && selection.isActive
        selected = selectionActive && selection!!.isSelected(currentItem.packageName)
        if (selectionActive) shownMoreMenu?.dismiss()
        itemViewBinding.root.setBackgroundColor(if (selected) selectedBackgroundColor else Color.TRANSPARENT)
        applySelectionLook()
    }

    /**
     * While plugins are selected, a check circle takes the place of "More" (empty while not selected) and the main action
     * hides (Q220 A); [bindSelection] highlights a selected cell.
     * zh-CN: 有插件被选中时, "更多" 的位置显示勾选圆 (未选中为空心), 主操作隐藏 (Q220 A); [bindSelection] 高亮选中的单元格.
     */
    private fun applySelectionLook() {
        updateLineView.buttonHidden = selectionActive
        itemViewBinding.primaryAction.visibility = when {
            isNarrow -> View.GONE
            selectionActive -> View.INVISIBLE
            else -> View.VISIBLE
        }
        when {
            !selectionActive -> {
                moreButton.visibility = View.VISIBLE
                moreButton.setImageResource(R.drawable.ic_more_vert_24dp)
                ImageViewCompat.setImageTintList(moreButton, moreIconTint)
            }
            else -> {
                moreButton.visibility = View.VISIBLE
                moreButton.setImageResource(if (selected) R.drawable.ic_plugin_selection_checked else R.drawable.ic_plugin_selection_unchecked)
                ImageViewCompat.setImageTintList(moreButton, if (selected) selectionCheckedTint else selectionUncheckedTint)
            }
        }
    }

    fun recycle() {
        iconView.cancelPendingInputEvents()
        clearRemoteIconRequest()
        lastBoundPackageName = null
        stopObservingDownload()
        shownMoreMenu?.dismiss()
    }

    /**
     * Shows the "More" menu of the bound plugin: the action of the main action cell in a narrow cell (T49), Settings (with
     * a settings page), Update (with an update, T49), Details, Uninstall (installed); the items are read again at tap time
     * from the item bound then (P8.4, [PluginCenterRowMoreMenu]). The update and install items say what their buttons say
     * and follow the download while the menu shows.
     * zh-CN: 显示已绑定插件的 "更多" 菜单: 窄单元格中主操作格的操作 (T49), 设置 (有设置页时), 更新 (有更新时, T49), 详情, 卸载 (已安装时);
     * 菜单项在点按时按当时绑定的条目重新读取 (P8.4, [PluginCenterRowMoreMenu]). 更新项与安装项的文字同其按钮, 菜单显示期间随下载状态变化.
     */
    private fun showMoreMenu() {
        val item = currentItem
        shownMoreMenu?.dismiss()
        val popup = PopupMenu(moreButton.context, moreButton, Gravity.END)
        popup.inflate(R.menu.menu_plugin_center_item)
        val entries = PluginCenterRowMoreMenu.entriesOf(item, isNarrow)
        PluginCenterRowMoreMenu.Entry.entries.filterNot { it in entries }.forEach { popup.menu.removeItem(it.menuItemId) }
        applyMenuItems(popup.menu)
        popup.setOnMenuItemClickListener { menuItem ->
            PluginCenterRowMoreMenu.Entry.entries.firstOrNull { it.menuItemId == menuItem.itemId }?.let { entry ->
                // The switch is hidden but still bound: toggling it runs what a tap on it runs.
                // zh-CN: 开关虽隐藏但仍已绑定: 切换它即执行点按开关时执行的操作.
                PluginCenterRowMoreMenu.dispatch(entry, currentItem, listener) { switchView.toggle() }
                true
            } ?: false
        }
        popup.setOnDismissListener { if (shownMoreMenu === popup) shownMoreMenu = null }
        shownMoreMenu = popup
        popup.show()
        tintMenuChecks(popup)
    }

    /**
     * The list of a shown "More" menu; tests read it too.
     * zh-CN: 正在显示的 "更多" 菜单的列表; 也供测试读取.
     */
    @SuppressLint("RestrictedApi")
    internal fun menuListView(popup: PopupMenu): ListView? = (popup.dragToOpenListener as? ForwardingListener)?.popup?.listView

    /**
     * Gives the check mark of "Enabled" the theme color: the rows of the menu list are tinted as they are added.
     * zh-CN: 为 "已启用" 的勾选标记着主题色: 菜单列表的各行在加入时着色.
     */
    private fun tintMenuChecks(popup: PopupMenu) {
        val list = menuListView(popup) ?: return
        fun tint(view: View) {
            when (view) {
                is CompoundButton -> CompoundButtonCompat.setButtonTintList(view, menuCheckTint)
                is ViewGroup -> view.children.forEach(::tint)
            }
        }
        list.children.forEach(::tint)
        list.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
            override fun onChildViewAdded(parent: View, child: View) = tint(child)
            override fun onChildViewRemoved(parent: View, child: View) = Unit
        })
    }

    /**
     * Observes the download state of [item]'s plugin; a holder bound again to the same plugin keeps its observation and
     * renders the new item with the state it has. A state of another plugin never reaches the row: the observation of the
     * previous plugin is closed first and late callbacks of it are dropped.
     * zh-CN: 观察 [item] 所属插件的下载状态; 再次绑定到同一插件时保留观察, 以已有的状态渲染新条目. 其他插件的状态不会到达本行: 先关闭前一个插件的观察,
     * 其迟到的回调一律丢弃.
     */
    private fun observeDownload(item: PluginCenterItem) {
        val packageName = item.packageName
        if (observedPackageName == packageName && downloadObservation != null) {
            renderDownload()
            return
        }
        stopObservingDownload()
        observedPackageName = packageName
        renderDownload()
        downloadObservation = downloads.observe(packageName) { state ->
            if (observedPackageName != packageName) return@observe
            downloadState = state
            renderDownload()
        }
    }

    private fun stopObservingDownload() {
        downloadObservation?.close()
        downloadObservation = null
        observedPackageName = null
        downloadState = PluginDownloadState.Idle
    }

    private fun renderDownload() {
        val item = currentItem
        val presentation = PluginCenterRowDownloadPolicy.presentationOf(item, downloadState)
        downloadPresentation = presentation
        renderBadge(item, presentation)
        if (item.isInstalled) {
            renderUpdateButton(item, presentation)
            downloadRing?.isVisible = false
        } else {
            renderInstallButton(item, presentation)
        }
        renderUpdateEntries(item, presentation)
        renderStatus(presentation)
        renderTitleStatus(item, presentation)
    }

    /**
     * The state icon of a narrow cell (T104), at the end of the title above "More": the button of a plugin that is not
     * installed (download, the ring with stop while downloading, the ring alone while installing, install when downloaded,
     * an outlined warning after a failure), the same for the update of an installed plugin while it is not idle, else an
     * outlined warning after enabling failed; nothing for a plugin that is installed and well. A tap acts as the button,
     * the warning of enabling shows the error.
     * zh-CN: 窄单元格的状态图标 (T104), 位于标题末尾 "更多" 的上方: 未安装插件的按钮 (下载, 下载中为带停止的圆环, 安装中只有圆环, 已下载为安装, 失败后为描边警告),
     * 已安装插件的更新不空闲时同样显示, 否则启用失败后为描边警告; 已安装且正常的插件不显示. 点按与按钮作用相同, 启用失败的警告显示错误.
     */
    private fun renderTitleStatus(item: PluginCenterItem, presentation: Presentation) {
        val status = titleStatusOf(item, presentation)
        titleStatus = status
        if (titleStatusView.isVisible != (status != TitleStatus.NONE)) titleStatusView.isVisible = status != TitleStatus.NONE
        if (status == TitleStatus.NONE) {
            titleRing?.isVisible = false
            updateBadgeTouchArea()
            return
        }
        val padding = when (status) {
            TitleStatus.STOP -> titleStopPadding
            TitleStatus.INSTALL -> titleInstallPadding
            else -> 0
        }
        val paddingChanged = titleStatusButton.paddingTop != padding
        if (paddingChanged) titleStatusButton.setPadding(padding, padding, padding, padding)
        val icon = when (status) {
            TitleStatus.DOWNLOAD -> R.drawable.ic_download_thicker
            TitleStatus.STOP -> R.drawable.ic_stop_24dp
            TitleStatus.INSTALL -> R.drawable.ic_install
            TitleStatus.FAILURE, TitleStatus.ENABLE_FAILED -> R.drawable.ic_warning_outline_24dp
            else -> NO_ICON
        }
        if (titleStatusButton.tag != icon) {
            if (icon == NO_ICON) titleStatusButton.setImageDrawable(null) else titleStatusButton.setImageResource(icon)
            titleStatusButton.tag = icon
        } else if (paddingChanged) {
            titleStatusButton.drawable?.let { drawable ->
                titleStatusButton.setImageDrawable(null)
                titleStatusButton.setImageDrawable(drawable)
            }
        }
        val tint = when {
            lock != null -> colorPrimaryA30
            status == TitleStatus.FAILURE -> colorCaution
            status == TitleStatus.ENABLE_FAILED -> enableFailedTitleColor
            else -> adjustedImageContrastColor
        }
        ImageViewCompat.setImageTintList(titleStatusButton, ColorStateList.valueOf(tint))
        titleStatusButton.isEnabled = lock == null && status != TitleStatus.INSTALLING
        titleStatusButton.contentDescription = when {
            lock != null -> context.getString(R.string.text_plugin_download_cd_deferred, item.displayTitle())
            status == TitleStatus.ENABLE_FAILED -> "${item.displayTitle()}: ${context.getString(item.suspension?.lineText(item.authorizedState) ?: R.string.text_plugin_attention_enable_failed)}"
            else -> context.getString(
                when (status) {
                    TitleStatus.STOP -> R.string.text_plugin_download_cd_cancel
                    TitleStatus.INSTALL -> R.string.text_plugin_download_cd_install
                    TitleStatus.INSTALLING -> R.string.text_plugin_download_cd_installing
                    TitleStatus.FAILURE -> R.string.text_plugin_download_cd_failure
                    else -> R.string.text_plugin_download_cd_download
                },
                item.displayTitle(),
            )
        }
        if (status == TitleStatus.STOP || status == TitleStatus.INSTALLING) {
            val ring = ensureTitleRing()
            ring.isVisible = true
            applyProgress(ring, presentation.progress)
        } else {
            titleRing?.isVisible = false
        }
        updateBadgeTouchArea()
    }

    private fun titleStatusOf(item: PluginCenterItem, presentation: Presentation): TitleStatus {
        if (!isNarrow) return TitleStatus.NONE
        val button = presentation.button
        if (!item.isInstalled || (item.isUpdatable && button != Button.DOWNLOAD)) {
            when (button) {
                Button.CANCEL -> return TitleStatus.STOP
                Button.INSTALLING -> return TitleStatus.INSTALLING
                Button.INSTALL -> return TitleStatus.INSTALL
                Button.FAILURE -> return TitleStatus.FAILURE
                Button.DOWNLOAD -> if (!item.isInstalled) return TitleStatus.DOWNLOAD
            }
        }
        // A plugin Plugin Center suspended keeps the warning until it is switched on again (docs/issues/ROADMAP.md P25, D25).
        // zh-CN: 被插件中心挂起的插件在重新打开之前一直显示警告图标 (docs/issues/ROADMAP.md P25, D25).
        val failed = boundAttention == PluginCenterAttention.ENABLE_FAILED || item.suspension != null
        return if (failed) TitleStatus.ENABLE_FAILED else TitleStatus.NONE
    }

    private fun ensureTitleRing(): MaterialProgressBar = titleRing ?: (itemViewBinding.titleRingStub.inflate() as MaterialProgressBar).also { ring ->
        ring.supportProgressTintList = ColorStateList.valueOf(adjustedImageContrastColor)
        ring.supportIndeterminateTintList = ColorStateList.valueOf(adjustedImageContrastColor)
        ring.supportProgressBackgroundTintList = ColorStateList.valueOf(colorPrimaryA20)
        titleRing = ring
    }

    /**
     * The version lines, the badge and the item of "More" as entries of the update (T49): tappable with press feedback and
     * an accessibility action named as the "Update" button while the plugin has an update, not tappable while it installs.
     * Without an update they are plain texts of the text column, whose tap opens the details.
     * zh-CN: 版本两行, 提示文字与 "更多" 菜单项作为更新入口 (T49): 插件有更新时可点, 带按压反馈, 无障碍操作名称同 "更新" 按钮; 安装期间不可点.
     * 没有更新时它们是文字列中的普通文字, 点按打开详情.
     */
    private fun renderUpdateEntries(item: PluginCenterItem, presentation: Presentation) {
        val applies = PluginCenterRowUpdateEntries.applies(item)
        val label = if (applies) context.getString(PluginCenterRowUpdateEntries.actionLabelOf(item, presentation.button)) else null
        val enabled = PluginCenterRowUpdateEntries.enabled(presentation.button)
        hasUpdateEntries = applies
        bindUpdateEntry(versionLinesView, versionLinesPress, applies, enabled, label)
        bindUpdateEntry(updatableBadgeView, badgePress, applies, enabled, label)
        shownMoreMenu?.let { applyMenuItems(it.menu) }
        updateBadgeTouchArea()
    }

    private fun bindUpdateEntry(view: View, press: Drawable?, applies: Boolean, enabled: Boolean, label: String?) {
        if (view.isClickable != applies) view.isClickable = applies
        view.isFocusable = applies
        view.isEnabled = !applies || enabled
        val background = if (applies) press else null
        if (view.background !== background) view.background = background
        // Progress updates render the row often: the action is replaced only when its name changes.
        // zh-CN: 进度更新会频繁渲染行: 只在名称变化时替换无障碍操作.
        if (updateEntryLabels.containsKey(view) && updateEntryLabels[view] == label) return
        updateEntryLabels[view] = label
        ViewCompat.replaceAccessibilityAction(view, AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK, label, null)
    }

    // The accessibility action names last given to the update entries. zh-CN: 最近一次给更新入口设置的无障碍操作名称.
    private val updateEntryLabels = HashMap<View, String?>(2)

    /**
     * The items of "More" that follow the row: Update and Install say what their buttons say and cannot be tapped while
     * installing (Install neither on a row that cannot install), Enabled is checked as the switch is.
     * zh-CN: "更多" 中跟随行状态的项: 更新与安装的文字同其按钮, 安装期间不可点 (不能安装的行中安装项也不可点); 已启用的勾选状态同开关.
     */
    private fun applyMenuItems(menu: android.view.Menu) {
        val button = downloadPresentation.button
        menu.findItem(PluginCenterRowMoreMenu.Entry.UPDATE.menuItemId)?.let { menuItem ->
            menuItem.title = context.getString(PluginCenterRowUpdateEntries.actionLabelOf(currentItem, button))
            menuItem.isEnabled = PluginCenterRowUpdateEntries.enabled(button)
        }
        menu.findItem(PluginCenterRowMoreMenu.Entry.INSTALL.menuItemId)?.let { menuItem ->
            menuItem.title = context.getString(PluginCenterRowUpdateEntries.installLabelOf(button))
            // A row that cannot install greys it out as it does the button (P23.2). zh-CN: 不能安装的行像按钮一样将其置灰 (P23.2).
            menuItem.isEnabled = lock == null && PluginCenterRowUpdateEntries.enabled(button)
        }
        menu.findItem(PluginCenterRowMoreMenu.Entry.ENABLE.menuItemId)?.isChecked = switchView.isChecked
    }

    /**
     * The badge slot after the title: "Downloaded" (D1) before "Updatable" / "Reinstall required". A narrow cell shows no
     * badge: its version lines and the title say the update, its state icon the download (T49, T104).
     * zh-CN: 标题后的徽标位置: "已下载" (D1) 优先于 "可更新" / "需要重新安装". 窄单元格不显示提示: 更新由版本两行与标题表达, 下载由状态图标表达 (T49, T104).
     */
    private fun renderBadge(item: PluginCenterItem, presentation: Presentation) {
        val showUpdate = item.isInstalled && item.isUpdatable
        updatableBadgeView.isVisible = !isNarrow && (presentation.downloaded || showUpdate)
        updatableBadgeView.setText(
            when {
                presentation.downloaded -> R.string.text_plugin_downloaded
                item.requiresDowngradeReinstall -> R.string.text_reinstall_required
                else -> R.string.text_updatable
            },
        )
    }

    private fun renderInstallButton(item: PluginCenterItem, presentation: Presentation) {
        // All the icons are drawn in the same 24dp box of the 36dp button (T25), but the stop icon of a download sits in an
        // 18dp box inside the 28dp ring (Q200, T100) and the filled install icon in a 20dp box (Q213); while installing only
        // the ring shows.
        // zh-CN: 所有图标都绘制在 36dp 按钮内同一个 24dp 的框中 (T25), 但下载中的停止图标位于 28dp 圆环内 18dp 的框中 (Q200, T100), 实心的安装图标位于
        // 20dp 的框中 (Q213); 安装期间只显示进度环.
        val padding = when (presentation.button) {
            Button.CANCEL -> stopIconPadding
            Button.INSTALL -> installIconPadding
            else -> iconPadding
        }
        val paddingChanged = downloadButton.paddingStart != padding
        if (paddingChanged) downloadButton.setPaddingRelative(padding, padding, padding, padding)
        val (icon, descriptionRes) = when (presentation.button) {
            Button.DOWNLOAD -> R.drawable.ic_download_thicker to R.string.text_plugin_download_cd_download
            Button.CANCEL -> R.drawable.ic_stop_24dp to R.string.text_plugin_download_cd_cancel
            Button.INSTALL -> R.drawable.ic_install to R.string.text_plugin_download_cd_install
            Button.INSTALLING -> NO_ICON to R.string.text_plugin_download_cd_installing
            Button.FAILURE -> R.drawable.ic_warning_black_48dp to R.string.text_plugin_download_cd_failure
        }
        if (downloadButton.tag != icon) {
            if (icon == NO_ICON) downloadButton.setImageDrawable(null) else downloadButton.setImageResource(icon)
            downloadButton.tag = icon
        } else if (paddingChanged) {
            // ImageView fits its image to the padding only when the image or its size changes.
            // zh-CN: ImageView 只在图片或自身尺寸变化时按内边距重新适配图片.
            downloadButton.drawable?.let { drawable ->
                downloadButton.setImageDrawable(null)
                downloadButton.setImageDrawable(drawable)
            }
        }
        val tint = when {
            lock != null -> colorPrimaryA30
            presentation.button == Button.FAILURE -> colorCaution
            presentation.button == Button.INSTALLING -> colorPrimaryA20
            else -> adjustedImageContrastColor
        }
        ImageViewCompat.setImageTintList(downloadButton, ColorStateList.valueOf(tint))
        downloadButton.isEnabled = lock == null && presentation.button != Button.INSTALLING
        downloadButton.contentDescription = when (lock) {
            null -> context.getString(descriptionRes, item.displayTitle())
            else -> context.getString(R.string.text_plugin_download_cd_deferred, item.displayTitle())
        }
        if (presentation.showsRing) {
            val ring = ensureRing()
            ring.isVisible = true
            applyProgress(ring, presentation.progress)
        } else {
            downloadRing?.isVisible = false
        }
    }

    private fun renderUpdateButton(item: PluginCenterItem, presentation: Presentation) {
        if (!item.isUpdatable) return
        btnUpdateView.setText(PluginCenterRowUpdateEntries.labelOf(item, presentation.button))
        btnUpdateView.isEnabled = PluginCenterRowUpdateEntries.enabled(presentation.button)
        btnUpdateView.contentDescription = when (presentation.button) {
            Button.CANCEL -> context.getString(R.string.text_plugin_download_cd_cancel, item.displayTitle())
            Button.INSTALL -> context.getString(R.string.text_plugin_download_cd_install, item.displayTitle())
            Button.INSTALLING -> context.getString(R.string.text_plugin_download_cd_installing, item.displayTitle())
            Button.FAILURE -> context.getString(R.string.text_plugin_download_cd_failure, item.displayTitle())
            Button.DOWNLOAD -> null
        }
        applyUpdateButtonColors(switchView.isChecked)
    }

    private fun renderStatus(presentation: Presentation) {
        if (lock != null) {
            renderLockNote()
            return
        }
        val status = presentation.status
        // A narrow cell shows no progress or state line, its state icon says it (T104).
        // zh-CN: 窄单元格不显示进度与状态行, 由状态图标表达 (T104).
        if (isNarrow) {
            downloadStatusView?.isVisible = false
            return
        }
        if (status == null) {
            renderSuspension()
            return
        }
        ensureStatusViews()
        setStatusLineTappable(false)
        downloadStatusView?.isVisible = true
        downloadStatusProgress?.let { bar ->
            bar.isVisible = presentation.showsBar
            if (presentation.showsBar) applyProgress(bar, presentation.progress)
        }
        downloadStatusText?.let { text ->
            text.text = statusText(status)
            text.setTextColor(if (status is Status.Failed || status is Status.LastInstallFailure) colorCaution else colorPrimaryA70)
        }
    }

    /** The note of a row that cannot install, in place of the download state (P23.2). zh-CN: 不能安装的行的说明, 取代下载状态 (P23.2). */
    private fun renderLockNote() {
        val note = lock?.noteOf(currentItem)
        if (note.isNullOrEmpty()) {
            downloadStatusView?.isVisible = false
            return
        }
        ensureStatusViews()
        setStatusLineTappable(false)
        downloadStatusView?.isVisible = true
        downloadStatusProgress?.isVisible = false
        downloadStatusText?.let { text ->
            text.text = note
            text.setTextColor(colorPrimaryA70)
        }
    }

    /**
     * The reason line of a plugin Plugin Center suspended, while there is no download state to show (docs/issues/ROADMAP.md
     * P25, D25): it stays until the plugin is switched on again, a tap shows the details. A plugin the user switched off
     * has no line. A narrow cell shows the warning icon instead ([titleStatusOf]).
     * zh-CN: 被插件中心挂起的插件的原因行, 在没有下载状态可显示时出现 (docs/issues/ROADMAP.md P25, D25): 插件重新打开之前一直显示, 点按显示详情.
     * 用户自己关闭的插件没有这一行. 窄单元格改为显示警告图标 ([titleStatusOf]).
     */
    private fun renderSuspension() {
        val suspension = currentItem.suspension
        if (suspension == null) {
            downloadStatusView?.isVisible = false
            return
        }
        ensureStatusViews()
        setStatusLineTappable(true)
        downloadStatusView?.isVisible = true
        downloadStatusProgress?.isVisible = false
        downloadStatusText?.let { text ->
            text.text = context.getString(suspension.lineText(currentItem.authorizedState))
            text.setTextColor(colorCaution)
        }
    }

    /**
     * Whether a tap on the state line shows why the plugin was suspended; otherwise the tap belongs to the text column.
     * zh-CN: 点按状态行是否显示插件被挂起的原因; 否则点按归文字列处理.
     */
    private fun setStatusLineTappable(tappable: Boolean) {
        val text = downloadStatusText ?: return
        if (tappable) {
            text.setOnClickListener { listener.onEnableFailure(currentItem) }
        } else if (text.hasOnClickListeners()) {
            text.setOnClickListener(null)
            text.isClickable = false
        }
    }

    private fun statusText(status: Status): String = when (status) {
        Status.Queued -> context.getString(R.string.text_plugin_download_queued)
        is Status.Verifying -> context.getString(R.string.text_plugin_download_verifying_progress, bytes(status.checkedBytes), totalBytes(status.totalBytes))
        is Status.Downloading -> status.retry?.let { retry ->
            context.getString(R.string.text_download_retrying, (retry.delayMillis / 1000L).toInt(), retry.retry, retry.of)
        } ?: if (status.totalBytes > 0) "${bytes(status.downloadedBytes)} / ${bytes(status.totalBytes)}" else bytes(status.downloadedBytes)
        is Status.Paused -> context.getString(R.string.text_plugin_download_paused, bytes(status.downloadedBytes), totalBytes(status.totalBytes))
        is Status.Installing -> context.getString(if (status.waiting) R.string.text_plugin_download_waiting_to_install else R.string.text_plugin_download_installing)
        is Status.LastInstallFailure -> context.getString(R.string.text_plugin_download_not_installed_reason, status.reason)
        is Status.Failed -> when (val failure = status.failure) {
            is PluginDownloadFailure.Fetch -> context.getString(
                R.string.text_plugin_download_failed_reason, PluginInstaller.toFailure(context, failure.failure).message.lineSequence().first(),
            )
            is PluginDownloadFailure.Package -> context.getString(R.string.text_plugin_package_check_failed)
        }
    }

    private fun bytes(value: Long) = Formatter.formatFileSize(context, value.coerceAtLeast(0L))

    private fun totalBytes(value: Long) = if (value > 0) bytes(value) else context.getString(R.string.text_unknown)

    private fun applyProgress(bar: MaterialProgressBar, progress: Int?) {
        if (progress == null) {
            if (!bar.isIndeterminate) bar.isIndeterminate = true
        } else {
            if (bar.isIndeterminate) bar.isIndeterminate = false
            bar.progress = progress
        }
    }

    private fun ensureRing(): MaterialProgressBar = downloadRing ?: (itemViewBinding.downloadRingStub.inflate() as MaterialProgressBar).also { ring ->
        ring.supportProgressTintList = ColorStateList.valueOf(adjustedImageContrastColor)
        ring.supportIndeterminateTintList = ColorStateList.valueOf(adjustedImageContrastColor)
        ring.supportProgressBackgroundTintList = ColorStateList.valueOf(colorPrimaryA20)
        downloadRing = ring
    }

    private fun ensureStatusViews() {
        if (downloadStatusView != null) return
        val view = itemViewBinding.downloadStatusStub.inflate()
        downloadStatusView = view
        downloadStatusProgress = view.findViewById<MaterialProgressBar>(R.id.download_status_progress).also { bar ->
            bar.supportProgressTintList = ColorStateList.valueOf(adjustedImageContrastColor)
            bar.supportIndeterminateTintList = ColorStateList.valueOf(adjustedImageContrastColor)
            bar.supportProgressBackgroundTintList = ColorStateList.valueOf(colorPrimaryA20)
        }
        // The line belongs to the text column, whose tap opens the details. zh-CN: 该行属于文字列, 点按文字列打开详情.
        downloadStatusText = view.findViewById(R.id.download_status_text)
    }

    private fun PluginCenterItem.displayTitle(): String = title.takeUnless { it.isBlank() } ?: packageName

    private fun clearRemoteIconRequest() {
        if (!hasRemoteIconRequest) return
        Glide.with(iconView).clear(iconView)
        hasRemoteIconRequest = false
    }

    private fun applyUiBySwitch(isOn: Boolean, item: PluginCenterItem) {
        visualEnabled = isOn
        applyTitleColor()
        shownMoreMenu?.menu?.findItem(PluginCenterRowMoreMenu.Entry.ENABLE.menuItemId)?.isChecked = switchView.isChecked
        applyUpdateButtonColors(isOn)

        // A row that is not installed has no switch, its colors follow the theme.
        // zh-CN: 未安装的行没有开关, 颜色跟随主题.
        if (isOn || !item.isInstalled) {
            versionInfoForUpdateView.setTextColor(adjustedTextContrastColor)
            updatableBadgeView.setTextColor(adjustedTextContrastColor)
        } else {
            versionInfoForUpdateView.setTextColor(colorPrimary)
            updatableBadgeView.setTextColor(colorPrimary)
        }

        val offIconAlpha = offIconAlpha(iconView.context)
        iconView.colorFilterWithDesaturateOrNull(isOn, offIconAlpha)
        titleIconView.colorFilterWithDesaturateOrNull(isOn, offIconAlpha)
        applyNarrowDimming()
    }

    /**
     * The "Update" button takes the color of its state: the theme color (gray when the plugin is off), the caution color
     * after a failure (a tap shows its details), faded while installing; its outline follows the text (P8.3).
     * zh-CN: "更新" 按钮按状态取色: 主题色 (插件关闭时为灰色), 失败后为警告色 (点按查看详情), 安装中变淡; 描边与文字同色 (P8.3).
     */
    private fun applyUpdateButtonColors(isOn: Boolean) {
        val color = when {
            !btnUpdateView.isEnabled -> colorPrimaryA30
            downloadPresentation.button == Button.FAILURE -> colorCaution
            isOn -> adjustedTextContrastColor
            else -> colorPrimary
        }
        btnUpdateView.setTextColor(color)
        updateButtonPill?.setStroke(updateButtonStrokeWidth, color)
    }

    private val updateButtonStrokeWidth = (context.resources.displayMetrics.density).roundToInt().coerceAtLeast(1)

    private val updateButtonPill: GradientDrawable? by lazy {
        (btnUpdateView.background?.mutate() as? LayerDrawable)
            ?.findDrawableByLayerId(R.id.plugin_center_update_button_pill) as? GradientDrawable
    }

    private fun buildFallbackIconDrawable() =
        AppCompatResources.getDrawable(iconView.context, R.drawable.ic_plugin_center_default)
            ?.mutate()
            ?.also { d ->
                DrawableCompat.setTint(d, adjustedImageContrastColor)
                DrawableCompat.setTintMode(d, PorterDuff.Mode.SRC_IN)
            }
            ?: AppCompatResources.getDrawable(iconView.context, R.mipmap.ic_app_shortcut_plugin_center_adaptive_round)

    private fun buildRemoteIconRequest(
        url: String,
        fallback: Drawable?,
        cacheKeys: List<String>,
    ): RequestBuilder<Drawable> =
        Glide.with(iconView)
            .load(url)
            .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
            .skipMemoryCache(false)
            .placeholder(fallback)
            .error(fallback)
            .listener(
                object : RequestListener<Drawable> {
                    override fun onLoadFailed(
                        e: GlideException?,
                        model: Any?,
                        target: Target<Drawable>,
                        isFirstResource: Boolean,
                    ): Boolean = false

                    override fun onResourceReady(
                        resource: Drawable,
                        model: Any,
                        target: Target<Drawable>?,
                        dataSource: com.bumptech.glide.load.DataSource,
                        isFirstResource: Boolean,
                    ): Boolean {
                        cacheRemoteItemIcon(cacheKeys, resource)
                        return false
                    }
                },
            )

    private fun getCachedRemoteIcon(url: String): Drawable? =
        getCachedRemoteItemIcon(remoteIconCacheKey(url))

    private fun getCachedRemotePackageIcon(
        packageName: String,
        isNightModeEnabled: Boolean = ViewUtils.isNightModeEnabled,
    ): Drawable? =
        getCachedRemoteItemIcon(packageIconCacheKey(packageName, isNightModeEnabled))

    private fun getCachedRemoteItemIcon(cacheKey: String): Drawable? =
        remoteItemIconCache.get(cacheKey)?.takeUnless { bitmap ->
            bitmap.isRecycled.also { isRecycled ->
                if (isRecycled) {
                    remoteItemIconCache.remove(cacheKey)
                }
            }
        }?.let { bitmap ->
            BitmapDrawable(context.resources, bitmap).mutate()
        }

    private fun cacheRemoteItemIcon(cacheKeys: List<String>, drawable: Drawable) {
        val bitmap = copyBitmapForIconCache(drawable) ?: return
        cacheKeys.distinct().forEach { cacheKey ->
            remoteItemIconCache.put(cacheKey, bitmap)
        }
    }

    private fun copyDrawableForIconCache(drawable: Drawable): Drawable? =
        copyBitmapForIconCache(drawable)?.let { bitmap ->
            BitmapDrawable(context.resources, bitmap).mutate()
        }

    private fun copyBitmapForIconCache(drawable: Drawable): Bitmap? {
        val size = iconCacheSizePx()
        val source = runCatching { drawable.toBitmap(size, size) }.getOrNull()
            ?.takeUnless { it.isRecycled }
            ?: return null
        return runCatching {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }.getOrNull()
            ?.takeUnless { it.isRecycled }
    }

    private fun iconCacheSizePx(): Int =
        iconView.width.takeIf { it > 0 }
            ?: context.resources.getDimensionPixelSize(R.dimen.plugin_center_item_side_length)

    private fun remoteIconCacheKey(url: String) = "url:$url"

    private fun packageIconCacheKey(
        packageName: String,
        isNightModeEnabled: Boolean = ViewUtils.isNightModeEnabled,
    ) = "package:${if (isNightModeEnabled) "night" else "day"}:$packageName"

    /**
     * An installed SDK plugin that no plugin index lists, such as an Auto.js Pro era plugin: it brings no description
     * of its own, so the row says where it comes from instead of "unknown description" (feedback-680 F16, Q14).
     * Without an index entry the item has neither an installable release nor a remote icon.
     *
     * zh-CN: 本机安装但没有任何插件索引收录的 SDK 插件, 例如 Auto.js Pro 时期的插件: 它自身不带描述, 条目改为说明其来源,
     * 不再显示 "未知描述" (feedback-680 F16, Q14). 没有索引条目时, 条目既没有可安装的发行版, 也没有远程图标.
     */
    private fun PluginCenterItem.isUnindexedLegacySdkPlugin() =
        isInstalled && mechanism == PluginMechanism.SDK && installableApkUrl == null && remoteIconUrl == null

    companion object {
        private const val REMOTE_ICON_CACHE_SIZE_KB = 32 * 1024

        /** The download button shows no icon while installing (only the ring). zh-CN: 安装期间下载按钮不显示图标 (只显示进度环). */
        private const val NO_ICON = 0

        /** The size of the not installed mark to the text size (Q95). zh-CN: 未安装标记与文字大小之比 (Q95). */
        /** The alpha of the lines below the title of a plugin that is off in a narrow cell (T104). zh-CN: 窄单元格中关闭的插件标题下方各行的透明度 (T104). */
        internal const val NARROW_OFF_ALPHA = 0.6f

        /**
         * The alpha of the gray icon of a plugin that is off: 0.5 left too little contrast on the light background, so the
         * light theme takes 0.75 (plugin-center P25.9, T134).
         * zh-CN: 关闭的插件的灰色图标的透明度: 0.5 在亮色背景上对比度不足, 亮色主题改为 0.75 (plugin-center P25.9, T134).
         */
        internal const val OFF_ICON_ALPHA_DAY = 0.75f

        /** The same in the dark theme, unchanged. zh-CN: 暗色主题中的同一透明度, 保持不变. */
        internal const val OFF_ICON_ALPHA_NIGHT = 0.5f

        /** Also used by the plugin info dialog. zh-CN: 插件信息对话框也使用. */
        internal fun offIconAlpha(context: Context) = if (ViewUtils.isNightModeYes(context)) OFF_ICON_ALPHA_NIGHT else OFF_ICON_ALPHA_DAY

        /**
         * The width of the main action cell: the wider of the switch (measured once per holder, without text it does not
         * depend on the font scale) and the download button (T25).
         * zh-CN: 主操作格的宽度: 开关 (每个 holder 测量一次, 没有文字, 与字体缩放无关) 与下载按钮中较宽者 (T25).
         */
        internal fun primaryActionWidth(switchView: View): Int {
            val buttonSize = switchView.resources.getDimensionPixelSize(R.dimen.plugin_center_download_button_size)
            val unspecified = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            switchView.measure(unspecified, unspecified)
            return maxOf(buttonSize, switchView.measuredWidth)
        }

        private val remoteItemIconCache = object : android.util.LruCache<String, Bitmap>(REMOTE_ICON_CACHE_SIZE_KB) {
            override fun sizeOf(key: String, value: Bitmap): Int =
                if (value.isRecycled) 1 else (value.byteCount / 1024).coerceAtLeast(1)
        }

        /**
         * Drops the remote icons of the list items; developer options > clear plugin center cache calls it.
         * zh-CN: 丢弃列表条目的远程图标; 开发者选项 > 清理插件中心缓存 会调用它.
         */
        internal fun clearRemoteIconCache() = remoteItemIconCache.evictAll()
    }

}

