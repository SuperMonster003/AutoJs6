package org.autojs.autojs.core.plugin.center.selection

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.ImageView
import android.widget.PopupMenu
import androidx.annotation.VisibleForTesting
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.MenuCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.RecyclerView
import org.autojs.autojs.theme.ThemeColor
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.util.DisplayUtils
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.PluginCenterSelectionActionBinding
import org.autojs.autojs6.databinding.PluginCenterSelectionToolbarBinding
import kotlin.math.roundToInt

/**
 * What the selection toolbar shows: the count, whether every plugin of the list is selected, and how many of the
 * selected plugins each batch action applies to (0 = not applicable, shown dimmed).
 * zh-CN: 选择工具栏显示的内容: 已选数量, 列表中的插件是否已全部选中, 以及每项批量操作适用于多少个所选插件 (0 = 不适用, 显示为变淡).
 */
internal data class PluginCenterSelectionToolbarState(
    val selectedCount: Int,
    val allSelected: Boolean,
    val applicable: Map<PluginCenterBatchAction, Int>,
)

/**
 * The selection toolbar of a Plugin Center list (plugin-center P25, T120): at the bottom, in the theme color with the
 * navigation bar in the same color, sliding in and out, the count line with "Select all" at its end, then "Exit", up to
 * [MAX_ACTION_BUTTONS] buttons of the primary batch actions and "More" with the others, in groups. The same looks and
 * timing as the toolbar of the file explorer, whose classes move to the app flavor (inrt-slim P4.3) and therefore are not
 * shared. A long press on a cell holds the list still until the finger lifts, so starting a selection does not scroll.
 * zh-CN: 插件中心列表的选择工具栏 (plugin-center P25, T120): 位于底部, 主题色背景, 导航栏同色, 滑入滑出; 计数行末尾为 "全选", 然后是 "退出",
 * 最多 [MAX_ACTION_BUTTONS] 个主要批量操作按钮与列出其余操作 (分组) 的 "更多". 外观与时长同文件管理器的工具栏; 后者的类将移入 app 风味
 * (inrt-slim P4.3), 因此不共用. 长按单元格后列表保持不动直到抬起手指, 开始选择时不会滚动.
 */
internal class PluginCenterSelectionToolbar(
    private val context: Context,
    private val binding: PluginCenterSelectionToolbarBinding,
    recyclerView: RecyclerView,
    private val isSelectionActive: () -> Boolean,
    private val setRefreshEnabled: (Boolean) -> Unit,
    private val onAction: (PluginCenterBatchAction) -> Unit,
    private val onSelectAll: (select: Boolean) -> Unit,
    private val onClose: () -> Unit,
) {

    private val toolbar = binding.root

    private var shown = false
    private var navigationBarColorApplied = false
    private var blockListScrollUntilTouchRelease = false
    private var navigationBarInsetBottom = 0
    private var extraListPaddingBottom = 0
    private var listClipToPadding = false
    private var foregroundColor = Color.BLACK
    private var allSelected = false

    private val actionButtons = LinkedHashMap<String, PluginCenterSelectionActionBinding>()
    private var overflowActions: List<PluginCenterBatchAction> = emptyList()
    private var applicable: Map<PluginCenterBatchAction, Int> = emptyMap()

    // The lists the toolbar keeps clear of the navigation bar and of itself, one per pane (docs/multi-column/ROADMAP.md P4.2);
    // the first is the one given to the constructor.
    // zh-CN: 工具栏让其避开导航栏与工具栏自身的列表, 每栏一个 (docs/multi-column/ROADMAP.md P4.2); 第一个是构造时给出的列表.
    private val lists = ArrayList<RecyclerView>()
    private var listPaddingConfigured = false

    // Holds a list still from a long press until the finger lifts; one listener serves every list.
    // zh-CN: 从长按到抬起手指期间让列表保持不动; 所有列表共用一个监听器.
    private val touchBlocker = object : RecyclerView.SimpleOnItemTouchListener() {
        override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
            if (!blockListScrollUntilTouchRelease) return false
            if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
                unblockListScroll()
            }
            return true
        }

        override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) {
            if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
                unblockListScroll()
            }
        }
    }

    /** The menu of "More" while it shows; tests read it. zh-CN: 正在显示的 "更多" 菜单; 供测试读取. */
    @VisibleForTesting
    internal var shownMoreMenu: PopupMenu? = null
        private set

    init {
        setupActions()
        attachList(recyclerView)
        applyTheme()
    }

    /**
     * Adds the list of a pane: it keeps clear of the navigation bar and of the toolbar, and holds still after a long press.
     * zh-CN: 加入一栏的列表: 它避开导航栏与工具栏, 长按后保持不动.
     */
    fun attachList(list: RecyclerView) {
        if (list in lists) return
        lists += list
        list.addOnItemTouchListener(touchBlocker)
        if (listPaddingConfigured) applyListInsets(list)
    }

    /** Lets go of the list of a pane that leaves. zh-CN: 放开离开的栏的列表. */
    fun detachList(list: RecyclerView) {
        if (!lists.remove(list)) return
        list.removeOnItemTouchListener(touchBlocker)
        ViewCompat.setOnApplyWindowInsetsListener(list, null)
    }

    fun render(state: PluginCenterSelectionToolbarState) {
        // An empty selection keeps the last buttons, so the row does not reflow while the toolbar slides away.
        // zh-CN: 选择为空时保留上一次的按钮, 避免工具栏滑出期间按钮行重新排布.
        if (state.selectedCount > 0) {
            allSelected = state.allSelected
            applicable = state.applicable
            binding.pluginSelectionCount.text = context.getString(R.string.text_selected_items, state.selectedCount)
            binding.pluginSelectionSelectAll.setText(if (allSelected) R.string.text_deselect_all else R.string.text_select_all)
            val primary = PluginCenterBatchAction.entries.filter { it.primary }
            renderButtons(primary.take(MAX_ACTION_BUTTONS).map { it.name })
            overflowActions = primary.drop(MAX_ACTION_BUTTONS) + PluginCenterBatchAction.entries.filterNot { it.primary }
            binding.pluginSelectionMore.isVisible = overflowActions.isNotEmpty()
        } else {
            shownMoreMenu?.dismiss()
        }
        setShown(state.selectedCount > 0)
    }

    /** Buttons of the action row between "Exit" and "More", in display order. zh-CN: "退出" 与 "更多" 之间的按钮, 按显示顺序. */
    @VisibleForTesting
    internal val actionButtonViews: List<View>
        get() = actionButtons.values.map { it.root }

    /** The button of [action] in the action row, or null when it is under "More". zh-CN: [action] 在按钮行中的按钮; 位于 "更多" 中时为 null. */
    @VisibleForTesting
    internal fun actionButtonView(action: PluginCenterBatchAction): View? = actionButtons[action.name]?.root

    /** "Select all" or "Deselect all" at the end of the count line (Q221 A). zh-CN: 计数行末尾的 "全选" 或 "取消全选" (Q221 A). */
    @VisibleForTesting
    internal val selectAllView: View
        get() = binding.pluginSelectionSelectAll

    /** "Exit". zh-CN: "退出". */
    @VisibleForTesting
    internal val closeView: View
        get() = binding.pluginSelectionClose

    private fun renderButtons(keys: List<String>) {
        val container = binding.pluginSelectionActions
        if (keys != actionButtons.keys.toList()) {
            // Reattach in the new order; buttons whose keys remain keep their views (and accessibility focus).
            // zh-CN: 按新顺序重新挂载; 仍然存在的按键沿用原视图 (及无障碍焦点).
            val previous = LinkedHashMap(actionButtons)
            actionButtons.clear()
            previous.values.forEach { container.removeView(it.root) }
            val insertAt = container.indexOfChild(binding.pluginSelectionClose) + 1
            keys.forEachIndexed { index, key ->
                val button = previous[key] ?: createActionButton(container)
                actionButtons[key] = button
                container.addView(button.root, insertAt + index)
            }
        }
        actionButtons.forEach { (key, button) ->
            val action = PluginCenterBatchAction.valueOf(key)
            bindButton(button, action.iconRes, context.getString(action.labelRes), enabled = (applicable[action] ?: 0) > 0) { onAction(action) }
        }
    }

    private fun createActionButton(container: ViewGroup): PluginCenterSelectionActionBinding {
        return PluginCenterSelectionActionBinding.inflate(LayoutInflater.from(context), container, false).also { button ->
            applyButtonAccessibilityRole(button.root)
            button.pluginSelectionActionText.setTextColor(foregroundColor)
            ImageViewCompat.setImageTintList(button.pluginSelectionActionIcon, ColorStateList.valueOf(foregroundColor))
        }
    }

    private fun bindButton(button: PluginCenterSelectionActionBinding, iconRes: Int, label: String, enabled: Boolean, onClick: () -> Unit) {
        button.pluginSelectionActionIcon.setImageResource(iconRes)
        button.pluginSelectionActionText.text = label
        button.root.contentDescription = label
        button.root.setOnClickListener { onClick() }
        button.root.isEnabled = enabled
        button.root.alpha = if (enabled) 1.0f else DISABLED_ALPHA
    }

    private fun showOverflowActions() {
        val actions = overflowActions
        if (actions.isEmpty()) return
        shownMoreMenu?.dismiss()
        val popupMenu = PopupMenu(context, binding.pluginSelectionMore)
        actions.forEachIndexed { index, action ->
            popupMenu.menu.add(action.group, index, index, action.labelRes).isEnabled = (applicable[action] ?: 0) > 0
        }
        MenuCompat.setGroupDividerEnabled(popupMenu.menu, true)
        popupMenu.setOnMenuItemClickListener { item ->
            actions.getOrNull(item.itemId)?.takeIf { (applicable[it] ?: 0) > 0 }?.let(onAction)
            true
        }
        popupMenu.setOnDismissListener { if (shownMoreMenu === it) shownMoreMenu = null }
        shownMoreMenu = popupMenu
        popupMenu.show()
    }

    /** Opens "More" (tests and screenshots). zh-CN: 打开 "更多" (测试与截图用). */
    @VisibleForTesting
    internal fun showMoreForTest() = showOverflowActions()

    /**
     * The list keeps [extraPaddingBottomDp] below its rows, plus the navigation bar, or the toolbar while it shows, in
     * place of ViewUtils.excludePaddingClippableViewFromBottomNavigationBar.
     * zh-CN: 列表在行下方保留 [extraPaddingBottomDp], 再加上导航栏, 或工具栏显示期间的工具栏高度; 代替 ViewUtils.excludePaddingClippableViewFromBottomNavigationBar.
     */
    fun configureListBottomPadding(extraPaddingBottomDp: Float, clipToPadding: Boolean) {
        extraListPaddingBottom = DisplayUtils.dpToPx(extraPaddingBottomDp).roundToInt()
        listClipToPadding = clipToPadding
        listPaddingConfigured = true
        lists.forEach(::applyListInsets)
    }

    private fun applyListInsets(list: RecyclerView) {
        list.clipToPadding = listClipToPadding
        ViewCompat.setOnApplyWindowInsetsListener(list) { _, insets ->
            navigationBarInsetBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            list.clipToPadding = listClipToPadding
            updateToolbarBottomInset()
            updateListBottomPadding()
            insets
        }
        ViewCompat.requestApplyInsets(list)
        list.post { ViewCompat.requestApplyInsets(list) }
    }

    fun blockListScroll() {
        blockListScrollUntilTouchRelease = true
        setRefreshEnabled(false)
        lists.forEach { list ->
            list.stopScroll()
            list.parent?.requestDisallowInterceptTouchEvent(true)
        }
    }

    fun unblockListScroll() {
        if (!blockListScrollUntilTouchRelease) return
        blockListScrollUntilTouchRelease = false
        setRefreshEnabled(!isSelectionActive())
        lists.forEach { it.parent?.requestDisallowInterceptTouchEvent(false) }
    }

    fun applyTheme(themeColor: ThemeColor = ThemeColorManager.currentThemeColor) {
        val backgroundColor = themeColor.colorPrimary
        val foregroundColor = ViewUtils.getDayOrNightColorByLuminance(context, backgroundColor)
        val foregroundTint = ColorStateList.valueOf(foregroundColor)
        this.foregroundColor = foregroundColor
        toolbar.setBackgroundColor(backgroundColor)
        listOf(
            binding.pluginSelectionCount,
            binding.pluginSelectionSelectAll,
            binding.pluginSelectionCloseText,
            binding.pluginSelectionMoreText,
        ).forEach { it.setTextColor(foregroundColor) }
        listOf<ImageView>(
            binding.pluginSelectionCloseIcon,
            binding.pluginSelectionMoreIcon,
        ).forEach { ImageViewCompat.setImageTintList(it, foregroundTint) }
        actionButtons.values.forEach { button ->
            button.pluginSelectionActionText.setTextColor(foregroundColor)
            ImageViewCompat.setImageTintList(button.pluginSelectionActionIcon, foregroundTint)
        }
        if (shown) applyNavigationBarColor(themeColor)
    }

    fun detach() {
        shownMoreMenu?.dismiss()
        unblockListScroll()
        restoreNavigationBarColor()
    }

    private fun setupActions() {
        listOf(
            binding.pluginSelectionClose,
            binding.pluginSelectionMore,
            binding.pluginSelectionSelectAll,
        ).forEach(::applyButtonAccessibilityRole)
        ViewCompat.setAccessibilityHeading(binding.pluginSelectionCount, true)
        binding.pluginSelectionClose.setOnClickListener { onClose() }
        binding.pluginSelectionMore.setOnClickListener { showOverflowActions() }
        binding.pluginSelectionSelectAll.setOnClickListener { onSelectAll(!allSelected) }
    }

    private fun applyButtonAccessibilityRole(view: View) {
        ViewCompat.setAccessibilityDelegate(view, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = Button::class.java.name
            }
        })
    }

    /** Whether the toolbar shows (or slides in); tests read it. zh-CN: 工具栏是否显示 (或正在滑入); 供测试读取. */
    internal val isShown: Boolean get() = shown

    private fun setShown(shouldShow: Boolean) {
        toolbar.animate().cancel()
        if (shouldShow) {
            applyTheme()
            applyNavigationBarColor()
            if (shown && toolbar.isVisible) {
                toolbar.translationY = 0F
                updateListBottomPadding()
                ViewUtils.refreshSnackbarAnchors()
                return
            }
            shown = true
            toolbar.isVisible = true
            toolbar.translationY = toolbarHeight().toFloat()
            toolbar.animate()
                .translationY(0F)
                .setDuration(SHOW_DURATION)
                .setInterpolator(DecelerateInterpolator())
                .withEndAction {
                    updateListBottomPadding()
                    // In place: snackbars move above it (docs/multi-column/ROADMAP.md P9.1, T64).
                    // zh-CN: 已到位: snackbar 移到其上方 (docs/multi-column/ROADMAP.md P9.1, T64).
                    ViewUtils.refreshSnackbarAnchors()
                }
                .start()
            updateListBottomPadding()
            toolbar.post(::updateListBottomPadding)
            return
        }
        if (!shown && !toolbar.isVisible) {
            restoreNavigationBarColor()
            updateListBottomPadding()
            return
        }
        shown = false
        // Snackbars stay where they are while it goes, and go back to the bottom once it has gone (T65).
        // zh-CN: 收起期间 snackbar 留在原处, 收起后回到底部 (T65).
        ViewUtils.refreshSnackbarAnchors()
        toolbar.animate()
            .translationY(toolbarHeight().toFloat())
            .setDuration(HIDE_DURATION)
            .setInterpolator(AccelerateInterpolator())
            .withEndAction {
                if (!isSelectionActive()) {
                    toolbar.isVisible = false
                    toolbar.translationY = 0F
                    restoreNavigationBarColor()
                    updateListBottomPadding()
                    ViewUtils.refreshSnackbarAnchors()
                }
            }
            .start()
    }

    private fun updateToolbarBottomInset() {
        toolbar.updatePadding(bottom = navigationBarInsetBottom)
    }

    private fun updateListBottomPadding() {
        val bottomPadding = if (isSelectionActive() || shown) toolbarHeight() else navigationBarInsetBottom
        lists.forEach { it.updatePadding(bottom = extraListPaddingBottom + bottomPadding) }
    }

    private fun toolbarHeight(): Int {
        val fallbackHeight = DisplayUtils.dpToPx(CONTENT_HEIGHT_DP).roundToInt() + navigationBarInsetBottom
        return toolbar.height.takeIf { it > 0 } ?: fallbackHeight
    }

    private fun applyNavigationBarColor(themeColor: ThemeColor = ThemeColorManager.currentThemeColor) {
        val activity = context.findActivity() ?: return
        ViewUtils.setNavigationBarBackgroundColor(activity, themeColor.colorPrimary)
        ViewUtils.setNavigationBarIconLightByColorLuminance(activity, themeColor.colorPrimary)
        navigationBarColorApplied = true
    }

    private fun restoreNavigationBarColor() {
        if (!navigationBarColorApplied) return
        context.findActivity()?.let { activity ->
            ViewUtils.setNavigationBarBackgroundColor(activity, Color.TRANSPARENT)
            ViewUtils.setNavigationBarIconLight(activity, ViewUtils.isNightModeEnabled)
        }
        navigationBarColorApplied = false
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    internal companion object {
        /**
         * Buttons between "Exit" and "More": six slots of at least 53dp fit a 320dp screen, as in the file explorer.
         * zh-CN: "退出" 与 "更多" 之间的按钮数: 六个不小于 53dp 的按钮位可放入 320dp 宽的屏幕, 同文件管理器.
         */
        const val MAX_ACTION_BUTTONS = 4

        private const val DISABLED_ALPHA = 0.38f
        private const val CONTENT_HEIGHT_DP = 81F
        private const val SHOW_DURATION = 120L
        private const val HIDE_DURATION = 90L
    }
}
