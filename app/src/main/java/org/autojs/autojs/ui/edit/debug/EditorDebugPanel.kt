package org.autojs.autojs.ui.edit.debug

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ContextThemeWrapper
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.tabs.TabLayout
import org.autojs.autojs6.R
import kotlin.math.abs

/**
 * The debug panel at the bottom of the editor (3-Probe Debugger ROADMAP P8.1, D6): a header with the summary row (where the
 * script stopped, on which thread, why), and four tabs (variables, watch, call stack, breakpoints). It is shown only while the
 * editor debugs. The header drags the panel between three heights ([DebugPanelLevel]): the summary row, half and most of the
 * room of the editor column; a tap on it switches between the summary row and the last open height. The heights follow the
 * room (rotation, split screen, a tablet in landscape); while the soft keyboard shows, the panel folds to its summary row and
 * opens again when it hides. The content is filled by [EditorDebugPanelController].
 * zh-CN: 编辑器底部的调试面板 (3-Probe Debugger ROADMAP P8.1, D6): 顶部是摘要行 (脚本停在哪里, 哪个线程, 原因), 下面是四个标签 (变量, 监视, 调用栈, 断点).
 * 只在编辑器调试时显示. 拖动顶部可在三档高度 ([DebugPanelLevel]) 之间切换: 只有摘要行, 编辑器所在列的一半与大半; 点击顶部在摘要行与上次展开的高度之间切换.
 * 高度随可用空间变化 (旋转, 分屏, 平板横屏); 软键盘弹出时面板收为摘要行, 软键盘收起后恢复. 内容由 [EditorDebugPanelController] 填充.
 */
class EditorDebugPanel @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {

    enum class Tab { VARIABLES, WATCH, CALL_STACK, BREAKPOINTS }

    // The views are built again when the editor turns light or dark (P8.5, E4, T288). zh-CN: 编辑器在亮暗之间切换时重建视图 (P8.5, E4, T288).
    lateinit var header: View
        private set
    lateinit var title: TextView
        private set
    lateinit var subtitle: TextView
        private set
    lateinit var stateIcon: ImageView
        private set
    lateinit var executeButton: ImageView
        private set
    private lateinit var toggleButton: ImageView
    lateinit var tabs: TabLayout
        private set
    lateinit var variablesView: RecyclerView
        private set
    lateinit var watchPage: View
        private set
    lateinit var addWatchButton: View
        private set
    lateinit var watchesView: RecyclerView
        private set
    lateinit var threadsView: RecyclerView
        private set
    lateinit var breakpointsView: RecyclerView
        private set
    private lateinit var emptyView: TextView
    private val divider: Int = resources.displayMetrics.density.toInt().coerceAtLeast(1)

    /**
     * The context the content of the panel is built with: light or dark like the editor, not like the app (P8.5, E4, T288).
     * Colors of the panel come from it.
     * zh-CN: 构建面板内容所用的上下文: 亮暗跟随编辑器而不是应用 (P8.5, E4, T288). 面板的颜色从它取得.
     */
    var uiContext: Context = context
        private set

    // Null until the editor tells its look. zh-CN: 编辑器告知其外观之前为 null.
    private var dark: Boolean? = null

    /** Told after the views were built again: the caller sets its adapters and listeners again. zh-CN: 视图重建之后告知: 调用方重新设置适配器与监听器. */
    var onRebuilt: (() -> Unit)? = null

    /** The current height level. zh-CN: 当前的高度档位. */
    var level: DebugPanelLevel = DebugPanelLevel.SUMMARY
        private set

    /** The level a tap on the summary row opens. zh-CN: 点击摘要行时展开到的档位. */
    var openLevel: DebugPanelLevel = DebugPanelLevel.HALF
        set(value) {
            if (value != DebugPanelLevel.SUMMARY) field = value
        }

    var currentTab: Tab = Tab.VARIABLES
        private set

    /** Told when the tab changes. zh-CN: 标签变化时告知. */
    var onTabSelected: ((Tab) -> Unit)? = null

    /** Told when a drag or a tap settles on a level. zh-CN: 拖拽或点击停在某一档时告知. */
    var onLevelSettled: ((DebugPanelLevel) -> Unit)? = null

    private var foldedForKeyboard: DebugPanelLevel? = null
    private var animator: ValueAnimator? = null
    private var dragging = false
    private val emptyTexts = HashMap<Tab, CharSequence?>()

    private val roomListener = OnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
        if (bottom - top != oldBottom - oldTop && visibility == VISIBLE && !dragging) post { applyLevel(level, animate = false) }
    }

    init {
        orientation = VERTICAL
        isClickable = true
        build()
        selectTab(Tab.VARIABLES, fromUser = false)
        updateToggle()
    }

    /**
     * The editor is [dark] or light now: the panel takes the same look, whatever the theme of the app (P8.5, E4, T288).
     * zh-CN: 编辑器现在是暗色 ([dark]) 或亮色: 面板采用同样的外观, 与应用的主题无关 (P8.5, E4, T288).
     */
    fun setDark(dark: Boolean) {
        if (this.dark == dark) return
        this.dark = dark
        uiContext = themed(dark)
        removeAllViews()
        build()
        selectTab(currentTab, fromUser = false)
        updateToggle()
        if (visibility == VISIBLE) applyLevel(level, animate = false)
        onRebuilt?.invoke()
    }

    private fun themed(dark: Boolean): Context {
        val configuration = Configuration(context.resources.configuration)
        val night = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        configuration.uiMode = (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        return ContextThemeWrapper(context, R.style.EditorTheme).apply { applyOverrideConfiguration(configuration) }
    }

    private fun build() {
        setBackgroundColor(ContextCompat.getColor(uiContext, R.color.editor_debug_panel_background))
        LayoutInflater.from(uiContext).inflate(R.layout.view_editor_debug_panel, this, true)
        header = findViewById(R.id.debug_panel_header)
        title = findViewById(R.id.debug_panel_title)
        subtitle = findViewById(R.id.debug_panel_subtitle)
        stateIcon = findViewById(R.id.debug_panel_state_icon)
        executeButton = findViewById(R.id.debug_panel_execute)
        toggleButton = findViewById(R.id.debug_panel_toggle)
        tabs = findViewById(R.id.debug_panel_tabs)
        variablesView = findViewById(R.id.debug_panel_variables)
        watchPage = findViewById(R.id.debug_panel_watch_page)
        addWatchButton = findViewById(R.id.debug_panel_add_watch)
        watchesView = findViewById(R.id.debug_panel_watches)
        threadsView = findViewById(R.id.debug_panel_threads)
        breakpointsView = findViewById(R.id.debug_panel_breakpoints)
        emptyView = findViewById(R.id.debug_panel_empty)
        listOf(variablesView, watchesView, threadsView, breakpointsView).forEach {
            it.layoutManager = LinearLayoutManager(uiContext)
            it.itemAnimator = null
        }
        listOf(
            R.string.text_editor_debug_panel_tab_variables,
            R.string.text_editor_debug_panel_tab_watch,
            R.string.text_editor_debug_panel_tab_call_stack,
            R.string.text_editor_debug_panel_tab_breakpoints,
        ).forEach { tabs.addTab(tabs.newTab().setText(it)) }
        tabs.getTabAt(currentTab.ordinal)?.select()
        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) = selectTab(Tab.entries[tab.position], fromUser = true)
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) {
                if (level == DebugPanelLevel.SUMMARY) settle(openLevel)
            }
        })
        header.setOnClickListener { toggle() }
        toggleButton.setOnClickListener { toggle() }
        setUpDrag()
    }

    /** Shows the panel at [initial] (the summary row by default). zh-CN: 以 [initial] 档 (默认摘要行) 显示面板. */
    fun showPanel(initial: DebugPanelLevel = DebugPanelLevel.SUMMARY) {
        foldedForKeyboard = null
        visibility = VISIBLE
        (parent as? View)?.removeOnLayoutChangeListener(roomListener)
        (parent as? View)?.addOnLayoutChangeListener(roomListener)
        post { applyLevel(initial, animate = false) }
        applyLevel(initial, animate = false)
    }

    fun hidePanel() {
        animator?.cancel()
        (parent as? View)?.removeOnLayoutChangeListener(roomListener)
        visibility = GONE
    }

    /** Opens the panel at [target] (a drag, a tap, or a page asked for). zh-CN: 把面板展开到 [target] 档 (拖拽, 点击, 或要求显示某页). */
    fun settle(target: DebugPanelLevel) {
        foldedForKeyboard = null
        applyLevel(target, animate = true)
        onLevelSettled?.invoke(target)
    }

    /** Shows [tab], opening the panel when it shows only the summary row. zh-CN: 显示 [tab]; 面板只显示摘要行时将其展开. */
    fun showTab(tab: Tab, open: Boolean = true) {
        tabs.getTabAt(tab.ordinal)?.takeIf { !it.isSelected }?.select() ?: selectTab(tab, fromUser = false)
        if (open && level == DebugPanelLevel.SUMMARY) settle(openLevel)
    }

    /** The text of an empty [tab], null when it has content. zh-CN: [tab] 为空时显示的文字, 有内容时为 null. */
    fun setEmptyText(tab: Tab, text: CharSequence?) {
        emptyTexts[tab] = text
        if (tab == currentTab) updateEmpty()
    }

    /**
     * The soft keyboard shows or hides: the panel folds to its summary row while it shows (the editor or a dialog needs the
     * room) and opens again when it hides.
     * zh-CN: 软键盘显示或隐藏: 显示期间面板收为摘要行 (编辑器或对话框需要空间), 隐藏后重新展开.
     */
    fun onKeyboardVisibilityChanged(visible: Boolean) {
        if (visibility != VISIBLE) return
        if (visible) {
            if (level != DebugPanelLevel.SUMMARY && foldedForKeyboard == null) {
                foldedForKeyboard = level
                applyLevel(DebugPanelLevel.SUMMARY, animate = false)
            }
        } else {
            val back = foldedForKeyboard ?: return
            foldedForKeyboard = null
            applyLevel(back, animate = false)
        }
    }

    private fun toggle() {
        settle(if (level == DebugPanelLevel.SUMMARY) openLevel else DebugPanelLevel.SUMMARY)
    }

    private fun selectTab(tab: Tab, fromUser: Boolean) {
        currentTab = tab
        variablesView.visibility = if (tab == Tab.VARIABLES) VISIBLE else GONE
        watchPage.visibility = if (tab == Tab.WATCH) VISIBLE else GONE
        threadsView.visibility = if (tab == Tab.CALL_STACK) VISIBLE else GONE
        breakpointsView.visibility = if (tab == Tab.BREAKPOINTS) VISIBLE else GONE
        updateEmpty()
        if (fromUser) {
            if (level == DebugPanelLevel.SUMMARY) settle(openLevel)
            onTabSelected?.invoke(tab)
        }
    }

    private fun updateEmpty() {
        val text = emptyTexts[currentTab]
        emptyView.text = text
        emptyView.visibility = if (text.isNullOrEmpty()) GONE else VISIBLE
    }

    /** The height of the summary row with its divider. zh-CN: 摘要行连同分隔线的高度. */
    fun summaryHeight(): Int {
        val headerHeight = header.height.takeIf { it > 0 } ?: run {
            header.measure(MeasureSpec.makeMeasureSpec(width.coerceAtLeast(1), MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED)
            header.measuredHeight
        }
        return headerHeight + divider
    }

    /**
     * The room of the panel: the height of the column it shares with the editor, without the other bars of that column.
     * zh-CN: 面板的可用空间: 它与编辑器共用的那一列的高度, 减去该列中的其他栏.
     */
    fun room(): Int {
        val column = parent as? ViewGroup ?: return 0
        var others = 0
        for (i in 0 until column.childCount) {
            val child = column.getChildAt(i)
            if (child === this || child.id == R.id.editor_split || child.visibility == GONE) continue
            others += child.height
        }
        return (column.height - column.paddingTop - column.paddingBottom - others).coerceAtLeast(0)
    }

    private fun applyLevel(target: DebugPanelLevel, animate: Boolean) {
        level = target
        if (target != DebugPanelLevel.SUMMARY) openLevel = target
        updateToggle()
        val room = room()
        if (room <= 0) {
            // Not laid out yet: the summary row for now, the layout listener of the parent applies the level later.
            // zh-CN: 尚未布局: 先显示摘要行, 父容器的布局监听器稍后应用档位.
            summaryHeight().takeIf { it > 0 }?.let(::setPanelHeight)
            return
        }
        val height = DebugPanelHeights.heightOf(target, room, summaryHeight())
        animator?.cancel()
        val from = currentHeight()
        if (!animate || from == height) {
            setPanelHeight(height)
            return
        }
        animator = ValueAnimator.ofInt(from, height).apply {
            duration = ANIMATION_MS
            addUpdateListener { setPanelHeight(it.animatedValue as Int) }
            start()
        }
    }

    private fun currentHeight() = layoutParams?.height?.takeIf { it > 0 } ?: height

    private fun setPanelHeight(height: Int) {
        val params = layoutParams ?: return
        if (params.height == height) return
        params.height = height
        layoutParams = params
    }

    private fun updateToggle() {
        val folded = level == DebugPanelLevel.SUMMARY
        toggleButton.setImageResource(if (folded) R.drawable.ic_expand_less_black_48dp else R.drawable.ic_expand_more_black_48dp)
        toggleButton.contentDescription = context.getString(
            if (folded) R.string.text_editor_debug_panel_expand else R.string.text_editor_debug_panel_collapse,
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setUpDrag() {
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        val fling = ViewConfiguration.get(context).scaledMinimumFlingVelocity * FLING_FACTOR
        var downY = 0f
        var startHeight = 0
        var tracker: VelocityTracker? = null
        header.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = event.rawY
                    startHeight = currentHeight()
                    dragging = false
                    tracker?.recycle()
                    tracker = VelocityTracker.obtain().also { it.addMovement(event) }
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(event)
                    val dy = event.rawY - downY
                    if (!dragging && abs(dy) > slop) {
                        dragging = true
                        animator?.cancel()
                        foldedForKeyboard = null
                        view.isPressed = false
                        parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    if (dragging) {
                        setPanelHeight(DebugPanelHeights.clamp((startHeight - dy).toInt(), room(), summaryHeight()))
                        true
                    } else false
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val wasDragging = dragging
                    dragging = false
                    val velocity = tracker?.let {
                        it.addMovement(event)
                        it.computeCurrentVelocity(1000)
                        -it.yVelocity
                    } ?: 0f
                    tracker?.recycle()
                    tracker = null
                    if (wasDragging) {
                        settle(DebugPanelHeights.settle(currentHeight(), velocity, fling, room(), summaryHeight()))
                        true
                    } else false
                }
                else -> false
            }
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        (parent as? View)?.removeOnLayoutChangeListener(roomListener)
        super.onDetachedFromWindow()
    }

    private companion object {
        const val ANIMATION_MS = 180L
        const val FLING_FACTOR = 8f
    }

}
