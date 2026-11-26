package org.autojs.autojs.ui.widget

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.SeekBar
import androidx.annotation.IdRes
import androidx.appcompat.widget.TooltipCompat
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import org.autojs.autojs.theme.ThemeColor
import org.autojs.autojs.theme.ThemeColorHelper
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.theme.ThemeColorMutable
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.MultiColumnBarBinding
import kotlin.math.roundToInt

/**
 * The floating bar of a list that follows the multi-column settings (docs/multi-column/ROADMAP.md T9): at the bottom of
 * the list area (the host places it above the navigation bar, a Fab or a selection toolbar through [Host.bottomOffset]),
 * it shows the display mode as three segments (only where the page can split: with a single mode there is nothing to
 * pick, as in the dialog), the number of the current mode's scale group (MultiColumnMode.scaleGroup) for the current
 * orientation with a stepped slider (0 = "Auto" where the group allows it, then 1 up to the limit of the list at its
 * current width) and a button that opens the "Multi-column" dialog.
 *
 * A pinch shows the bar and moves its slider along ([onPinchStart], [onPinch], [onPinchEnd]). Dragging the slider lays
 * the list out with each step at once ([Host.preview]) and stores the number of the current orientation when the finger
 * lifts; a change without a drag (a keyboard, TalkBack) is stored at once. The bar hides after [TIMEOUT_MILLIS] without
 * use, or after the longer time the user asked for in the accessibility settings ([recommendedTimeoutMillis]); a touch on
 * the bar, a drag and a pinch hold the timer, and it starts again when they end.
 *
 * zh-CN: 跟随多栏显示设置的列表的浮动条 (docs/multi-column/ROADMAP.md T9): 位于列表区域底部 (宿主经 [Host.bottomOffset] 把它放在导航栏,
 * Fab 或多选工具栏之上), 显示三段式的显示模式 (仅在页面可以分栏时显示: 只有一种模式时无可选择, 与对话框相同), 当前模式的缩放组
 * (MultiColumnMode.scaleGroup) 在当前方向的数字与分档滑块 (该组允许时 0 = "自动", 然后是 1 至列表在当前宽度下的上限), 以及打开
 * "多栏显示" 对话框的按钮.
 *
 * 双指缩放会显示浮动条并同步移动滑块 ([onPinchStart], [onPinch], [onPinchEnd]). 拖动滑块时每到一档立即按该档排列列表 ([Host.preview]),
 * 手指抬起时写入当前方向的数字; 不经拖动的修改 (键盘, TalkBack) 立即写入. 浮动条在 [TIMEOUT_MILLIS] 无操作后隐藏, 用户在无障碍设置中
 * 要求更长时间时按该时间 ([recommendedTimeoutMillis]); 触摸浮动条, 拖动与缩放期间暂停计时, 结束后重新计时.
 */
internal class MultiColumnBar(
    private val container: FrameLayout,
    private val store: MultiColumnStore,
    private val supportsSplit: Boolean,
    private val host: Host,
    private val timeoutMillis: () -> Long = { recommendedTimeoutMillis(container.context) },
) : ThemeColorMutable {

    interface Host {

        /** Whether the list is laid out as landscape now. zh-CN: 列表当前是否按横屏排列. */
        fun landscape(): Boolean

        /**
         * The number of [group] the list shows now (the actual count when the setting is "Auto").
         *
         * zh-CN: 列表当前显示的 [group] 的数字 ("自动" 时为实际数字).
         */
        fun current(group: MultiColumnGroup): Int

        /**
         * The most [group] allows for the list at its current width.
         *
         * zh-CN: 列表在当前宽度下 [group] 最多允许的数字.
         */
        fun limit(group: MultiColumnGroup): Int

        /**
         * Lays the list out with [setting] for [group] in place of the stored setting of the current orientation, or with
         * the stored one again when [setting] is null.
         *
         * zh-CN: 用 [setting] 代替 [group] 在当前方向已存储的设置排列列表; [setting] 为 null 时恢复使用已存储的设置.
         */
        fun preview(group: MultiColumnGroup, setting: Int?)

        /**
         * The bar stored a setting: lay the list out again and update what shows the settings.
         *
         * zh-CN: 浮动条写入了设置: 重新排列列表并更新显示这些设置的地方.
         */
        fun onChanged()

        /** Opens the "Multi-column" dialog. zh-CN: 打开 "多栏显示" 对话框. */
        fun openDialog()

        /**
         * The distance of the bar from the bottom of the container, apart from its own margin: the navigation bar, a Fab
         * or a selection toolbar below it.
         *
         * zh-CN: 浮动条与容器底部的距离 (不含其自身边距): 位于其下方的导航栏, Fab 或多选工具栏.
         */
        fun bottomOffset(): Int = 0
    }

    private val context: Context = container.context

    private val binding = MultiColumnBarBinding.inflate(LayoutInflater.from(context), container, false)

    private val handler = Handler(Looper.getMainLooper())

    private val hideRunnable = Runnable { hide() }

    private val margin = (MARGIN_DP * context.resources.displayMetrics.density).roundToInt()

    private val modeButtons: Map<MultiColumnMode, RadioButton> = mapOf(
        MultiColumnMode.TILED to binding.multiColumnBarModeTiled,
        MultiColumnMode.SPLIT to binding.multiColumnBarModeSplit,
        MultiColumnMode.SPLIT_TILED to binding.multiColumnBarModeSplitTiled,
    )

    private var shown = false

    private var touching = false

    private var tracking = false

    private var pinching = false

    // Set while the bar itself changes its views, whose listeners then do nothing.
    // zh-CN: 浮动条自行修改其视图期间置位, 此时各监听器不做任何事.
    private var updating = false

    /**
     * The group the slider adjusts: the scale group of the effective mode.
     *
     * zh-CN: 滑块调节的组: 生效模式的缩放组.
     */
    var group: MultiColumnGroup = MultiColumnGroup.COLUMNS
        private set

    /** The bar itself; tests read it. zh-CN: 浮动条本身; 供测试读取. */
    val view: MultiColumnBarLayout get() = binding.root

    /** Whether the bar shows (or slides in); tests read it. zh-CN: 浮动条是否显示 (或正在滑入); 供测试读取. */
    val isShown: Boolean get() = shown

    init {
        container.addView(
            binding.root,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL),
        )
        binding.root.onTouchStateChanged = { touching ->
            this.touching = touching
            if (touching) holdTimer() else restartTimer()
        }
        binding.multiColumnBarModes.isVisible = MultiColumnMode.available(supportsSplit).size > 1
        binding.multiColumnBarModes.setOnCheckedChangeListener { _, checkedId ->
            if (!updating) modeButtons.entries.firstOrNull { it.value.id == checkedId }?.let { onModePicked(it.key) }
        }
        binding.multiColumnBarSettings.setOnClickListener {
            hide()
            host.openDialog()
        }
        TooltipCompat.setTooltipText(binding.multiColumnBarSettings, binding.multiColumnBarSettings.contentDescription)
        binding.multiColumnBarSlider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {

            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (updating || !fromUser) return
                val setting = settingOf(progress)
                if (tracking) {
                    host.preview(group, setting)
                    showValue(setting)
                } else {
                    // A keyboard or TalkBack: there is no release to wait for. zh-CN: 键盘或 TalkBack: 没有松手可等.
                    write(setting)
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {
                tracking = true
                holdTimer()
            }

            override fun onStopTrackingTouch(seekBar: SeekBar) {
                tracking = false
                write(settingOf(seekBar.progress))
            }
        })
        ThemeColorManager.add(this)
    }

    override fun setThemeColor(color: ThemeColor) {
        val primary = color.colorPrimary
        val text = context.getColor(R.color.day_night)
        val checkedText = ViewUtils.getDayOrNightColorByLuminance(context, primary)
        val radius = SEGMENT_RADIUS_DP * context.resources.displayMetrics.density
        val stroke = context.resources.displayMetrics.density.roundToInt().coerceAtLeast(1)
        binding.root.background = GradientDrawable().apply {
            cornerRadius = BAR_RADIUS_DP * context.resources.displayMetrics.density
            setColor(context.getColor(R.color.window_background))
            setStroke(stroke, context.getColor(R.color.day_night_alpha_20))
        }
        modeButtons.values.forEach { button ->
            button.background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_checked), GradientDrawable().apply {
                    cornerRadius = radius
                    setColor(primary)
                })
                addState(intArrayOf(), GradientDrawable().apply {
                    cornerRadius = radius
                    setColor(Color.TRANSPARENT)
                    setStroke(stroke, context.getColor(R.color.day_night_alpha_20))
                })
            }
            button.setTextColor(ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(checkedText, text)))
        }
        binding.multiColumnBarTitle.setTextColor(text)
        binding.multiColumnBarValue.setTextColor(text)
        ImageViewCompat.setImageTintList(binding.multiColumnBarSettings, ColorStateList.valueOf(text))
        ThemeColorHelper.setColorPrimary(binding.multiColumnBarSlider, primary, true)
    }

    /**
     * Shows the bar with the current settings (or reads them again when it shows) and starts the timer.
     *
     * zh-CN: 按当前设置显示浮动条 (已显示时重新读取设置) 并开始计时.
     */
    fun show() {
        refresh()
        binding.root.updateBottomMargin()
        if (!shown) {
            shown = true
            val root = binding.root
            root.animate().cancel()
            root.isVisible = true
            root.alpha = 0f
            root.translationY = margin.toFloat()
            root.animate().alpha(1f).translationY(0f).setDuration(SHOW_MILLIS).setListener(null).start()
        }
        restartTimer()
    }

    /** Hides the bar. zh-CN: 隐藏浮动条. */
    fun hide() {
        handler.removeCallbacks(hideRunnable)
        if (!shown) return
        shown = false
        val root = binding.root
        root.animate().cancel()
        root.animate().alpha(0f).translationY(margin.toFloat()).setDuration(HIDE_MILLIS).withEndAction {
            if (!shown) root.isVisible = false
        }.start()
    }

    /**
     * Moves the bar above what now covers the bottom of the container ([Host.bottomOffset]) while it shows.
     *
     * zh-CN: 浮动条显示期间, 把它移到当前遮挡容器底部的内容 ([Host.bottomOffset]) 之上.
     */
    fun updatePosition() {
        if (shown) binding.root.updateBottomMargin()
    }

    /**
     * Reads the settings again: the mode, the group of the slider, its limit and its value.
     *
     * zh-CN: 重新读取设置: 模式, 滑块调节的组, 其上限与当前值.
     */
    fun refresh() {
        val landscape = host.landscape()
        val mode = MultiColumnMode.effective(store.mode(), supportsSplit)
        group = mode.scaleGroup
        val limit = host.limit(group).coerceAtLeast(1)
        val stored = store.read(group, landscape)
        val shownSetting = if (group.allowsAuto && stored == ColumnPolicy.AUTO) ColumnPolicy.AUTO else stored.coerceIn(1, limit)
        updating = true
        try {
            modeButtons[mode]?.let { binding.multiColumnBarModes.check(it.id) }
            val header = context.getString(ColumnsDialog.headerOf(group, landscape))
            binding.multiColumnBarTitle.text = header
            binding.multiColumnBarSlider.contentDescription = header
            binding.multiColumnBarSlider.max = if (group.allowsAuto) limit else limit - 1
            binding.multiColumnBarSlider.isEnabled = binding.multiColumnBarSlider.max > 0
            binding.multiColumnBarSlider.progress = progressOf(shownSetting)
        } finally {
            updating = false
        }
        showValue(shownSetting)
    }

    /**
     * A pinch began: shows the bar and holds the timer until [onPinchEnd].
     *
     * zh-CN: 缩放开始: 显示浮动条, 并暂停计时直到 [onPinchEnd].
     */
    fun onPinchStart() {
        pinching = true
        show()
        holdTimer()
    }

    /**
     * A pinch took a step to [value] (a fixed number): moves the slider along.
     *
     * zh-CN: 缩放变到 [value] (固定值) 一档: 同步移动滑块.
     */
    fun onPinch(value: Int) {
        if (!shown) onPinchStart()
        updating = true
        try {
            binding.multiColumnBarSlider.progress = progressOf(value)
        } finally {
            updating = false
        }
        showValue(value)
    }

    /**
     * The pinch ended (the host stored its number): shows the stored settings and starts the timer.
     *
     * zh-CN: 缩放结束 (宿主已写入其数字): 显示已存储的设置并开始计时.
     */
    fun onPinchEnd() {
        pinching = false
        if (!shown) return
        refresh()
        restartTimer()
    }

    /**
     * Removes the bar from the container (the host view is destroyed).
     *
     * zh-CN: 从容器中移除浮动条 (宿主视图被销毁时).
     */
    fun detach() {
        handler.removeCallbacks(hideRunnable)
        shown = false
        binding.root.animate().cancel()
        container.removeView(binding.root)
    }

    private fun onModePicked(mode: MultiColumnMode) {
        if (mode != store.mode()) {
            store.setMode(mode)
            host.onChanged()
        }
        refresh()
        restartTimer()
    }

    private fun write(setting: Int) {
        store.write(group, host.landscape(), setting)
        host.preview(group, null)
        host.onChanged()
        showValue(setting)
        restartTimer()
    }

    private fun progressOf(setting: Int): Int = if (group.allowsAuto) setting else setting - 1

    private fun settingOf(progress: Int): Int = if (group.allowsAuto) progress else progress + 1

    private fun showValue(setting: Int) {
        val text = when {
            group.allowsAuto && setting == ColumnPolicy.AUTO -> context.getString(R.string.text_multi_column_bar_auto, host.current(group))
            else -> {
                val plurals = if (group == MultiColumnGroup.PANES) R.plurals.text_n_panes else R.plurals.text_n_columns
                context.resources.getQuantityString(plurals, setting, setting)
            }
        }
        binding.multiColumnBarValue.text = text
        ViewCompat.setStateDescription(binding.multiColumnBarSlider, text)
    }

    private fun holdTimer() = handler.removeCallbacks(hideRunnable)

    private fun restartTimer() {
        handler.removeCallbacks(hideRunnable)
        if (!shown || touching || tracking || pinching) return
        handler.postDelayed(hideRunnable, timeoutMillis())
    }

    private fun MultiColumnBarLayout.updateBottomMargin() {
        val params = layoutParams as? FrameLayout.LayoutParams ?: return
        val bottom = margin + host.bottomOffset().coerceAtLeast(0)
        if (params.bottomMargin == bottom && params.leftMargin == margin && params.rightMargin == margin) return
        params.setMargins(margin, 0, margin, bottom)
        layoutParams = params
    }

    /** The id of the segment of [mode]; tests read it. zh-CN: [mode] 对应分段的 id; 供测试读取. */
    @IdRes
    fun modeButtonId(mode: MultiColumnMode): Int = modeButtons.getValue(mode).id

    companion object {

        /** The time without use after which the bar hides. zh-CN: 无操作多久后隐藏浮动条. */
        const val TIMEOUT_MILLIS = 3000L

        private const val SHOW_MILLIS = 120L

        private const val HIDE_MILLIS = 90L

        private const val MARGIN_DP = 12

        private const val BAR_RADIUS_DP = 16

        private const val SEGMENT_RADIUS_DP = 18

        /**
         * [TIMEOUT_MILLIS], or the longer time to take action that the user set in the accessibility settings
         * (`AccessibilityManager.getRecommendedTimeoutMillis`, Android 10 and above). The system setting applies whether
         * an accessibility service runs or not.
         *
         * zh-CN: [TIMEOUT_MILLIS], 或用户在无障碍设置中设定的更长的操作执行时长 (`AccessibilityManager.getRecommendedTimeoutMillis`, Android 10
         * 及以上). 该系统设置无论是否有无障碍服务运行都生效.
         */
        fun recommendedTimeoutMillis(context: Context): Long {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return TIMEOUT_MILLIS
            val manager = context.getSystemService(AccessibilityManager::class.java) ?: return TIMEOUT_MILLIS
            val flags = AccessibilityManager.FLAG_CONTENT_CONTROLS or AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_ICONS
            return manager.getRecommendedTimeoutMillis(TIMEOUT_MILLIS.toInt(), flags).toLong().coerceAtLeast(TIMEOUT_MILLIS)
        }
    }
}

/**
 * The root of the floating bar ([MultiColumnBar]): at most [MAX_WIDTH_DP] wide (it stays a bar on a tablet), and it
 * reports touches (any of its children) so that the bar holds its timer while a finger is down.
 *
 * zh-CN: 浮动条 ([MultiColumnBar]) 的根视图: 宽度至多 [MAX_WIDTH_DP] (在平板上仍是一条浮动条), 并报告触摸 (包括其子视图), 使浮动条在手指
 * 按下期间暂停计时.
 */
internal class MultiColumnBarLayout @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {

    private val maxWidthPx = (MAX_WIDTH_DP * resources.displayMetrics.density).roundToInt()

    var onTouchStateChanged: ((touching: Boolean) -> Unit)? = null

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = MeasureSpec.getSize(widthMeasureSpec)
        val spec = when {
            MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED && size > maxWidthPx -> MeasureSpec.makeMeasureSpec(maxWidthPx, MeasureSpec.EXACTLY)
            else -> widthMeasureSpec
        }
        super.onMeasure(spec, heightMeasureSpec)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> onTouchStateChanged?.invoke(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> onTouchStateChanged?.invoke(false)
        }
        return super.dispatchTouchEvent(ev)
    }

    companion object {

        const val MAX_WIDTH_DP = 480
    }
}
