package org.autojs.autojs.ui.companion.apply

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.core.view.isVisible
import me.zhanghai.android.materialprogressbar.MaterialProgressBar
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.theme.widget.ThemeColorSwitch
import org.autojs.autojs.ui.wizard.WizardUi
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs6.R

/**
 * The blocks the pages of "Apply companion pack" are made of, after the dialog preferences of the maintainer: a header
 * with an icon, sections with a title, facts whose labels form one aligned column, notes in a tinted box, folds for
 * what is seldom needed (closed, with the count in the title) and a status line. Spacing: 8 - 12 dp between blocks,
 * 16 sp main text, 14 sp secondary text.
 *
 * zh-CN: "应用伴生包" 各页面的组成块, 按维护者对对话框的偏好: 带图标的标题区, 带标题的分区, 标签对齐成一列的键值信息, 着色框中的说明,
 * 折叠不常用的内容 (默认收起, 标题带数量), 以及状态行. 间距: 块之间 8 - 12 dp, 主文字 16 sp, 次文字 14 sp.
 */
internal class CompanionPackViews(private val context: Context, private val parent: ViewGroup) {

    private val density = context.resources.displayMetrics.density

    @ColorInt
    private val primaryText = context.getColor(R.color.text_color_primary)

    @ColorInt
    private val secondaryText = context.getColor(R.color.text_color_secondary)

    /** The theme color, kept readable on the page background. zh-CN: 主题色, 保持在页面背景上可读. */
    @ColorInt
    val accent: Int = ColorUtils.adjustColorForContrast(context.getColor(R.color.window_background), ThemeColorManager.colorPrimary, 3.0)

    fun dp(value: Int): Int = (value * density + 0.5f).toInt()

    /** The labels of every fact block of the page, so their columns share one width. */
    private val factLabels = mutableListOf<TextView>()

    /**
     * Gives the label column of every fact block the width of the widest label, at most 45 % of the page, so the
     * values of all blocks start in one column.
     * zh-CN: 使各键值块的标签列取最宽标签的宽度 (至多页面宽度的 45 %), 因此所有块的值从同一列开始.
     */
    private fun alignFacts() {
        val max = (context.resources.displayMetrics.widthPixels * 0.45f).toInt()
        val width = factLabels.maxOfOrNull { (it.paint.measureText(it.text.toString()) + it.paddingStart + it.paddingEnd).toInt() + 1 } ?: return
        factLabels.forEach {
            it.minWidth = width.coerceAtMost(max)
            it.maxWidth = max
        }
    }

    fun header(@DrawableRes icon: Int, @ColorInt iconColor: Int, title: CharSequence, subtitle: CharSequence?): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(ImageView(context).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(iconColor)
        }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(16) })
        val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(title, 20f, primaryText).apply { setTypeface(typeface, Typeface.BOLD) })
        if (!subtitle.isNullOrEmpty()) {
            texts.addView(text(subtitle, 14f, secondaryText).apply { setPadding(0, dp(2), 0, 0) })
        }
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return add(row, top = 0)
    }

    fun section(title: CharSequence): View = add(text(title, 14f, accent).apply { setTypeface(typeface, Typeface.BOLD) }, top = 24)

    /**
     * Facts as a table whose first column (the labels) takes the width of the longest label, so the values start in
     * one column; a null value shows [none] in the secondary color.
     * zh-CN: 以表格显示键值信息, 第一列 (标签) 取最长标签的宽度, 因此各值从同一列开始; 值为 null 时以次要颜色显示 [none].
     */
    fun facts(rows: List<Pair<CharSequence, CharSequence?>>, none: CharSequence? = null): View {
        val labels = mutableListOf<TextView>()
        val table = TableLayout(context).apply {
            isShrinkAllColumns = false
            setColumnShrinkable(1, true)
            setColumnStretchable(1, true)
        }
        rows.forEach { (label, value) ->
            val row = TableRow(context)
            row.addView(text(label, 14f, secondaryText).apply { setPadding(0, dp(6), dp(16), dp(6)) }.also(labels::add))
            row.addView(text(value ?: none ?: "", 16f, if (value == null) secondaryText else primaryText).apply { setPadding(0, dp(4), 0, dp(4)) })
            table.addView(row)
        }
        factLabels += labels
        alignFacts()
        return add(table, top = 8)
    }

    /** A note in a box tinted with [color] (warnings, the failure reason). zh-CN: 以 [color] 着色的框中的说明 (警告, 失败原因). */
    fun note(@DrawableRes icon: Int?, @ColorInt color: Int, text: CharSequence): View {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(ColorUtils.applyAlpha(color, 0.12))
            }
        }
        if (icon != null) {
            box.addView(ImageView(context).apply {
                setImageResource(icon)
                imageTintList = ColorStateList.valueOf(color)
            }, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(10); topMargin = dp(1) })
        }
        box.addView(text(text, 14f, primaryText).apply { setLineSpacing(dp(2).toFloat(), 1f) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return add(box, top = 12)
    }

    fun paragraph(text: CharSequence, secondary: Boolean = false): View =
        add(text(text, if (secondary) 14f else 16f, if (secondary) secondaryText else primaryText).apply { setLineSpacing(dp(3).toFloat(), 1f) }, top = 12)

    /**
     * A fold: a row with [title] and a chevron, closed at first; [fill] adds the content the first time it opens.
     * zh-CN: 折叠区: 带 [title] 与箭头的一行, 初始收起; 首次展开时由 [fill] 填入内容.
     */
    fun fold(title: CharSequence, fill: CompanionPackViews.() -> Unit): View {
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val chevron = ImageView(context).apply {
            setImageResource(R.drawable.ic_explorer_chevron)
            imageTintList = ColorStateList.valueOf(secondaryText)
        }
        val head = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            isClickable = true
            isFocusable = true
            val attrs = context.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
            background = attrs.getDrawable(0)
            attrs.recycle()
        }
        head.addView(chevron, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(8) })
        head.addView(text(title, 14f, accent).apply { setTypeface(typeface, Typeface.BOLD) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            isVisible = false
            setPadding(dp(28), 0, 0, dp(4))
        }
        var filled = false
        head.setOnClickListener {
            if (!filled) {
                filled = true
                CompanionPackViews(context, body).fill()
            }
            body.isVisible = !body.isVisible
            chevron.rotation = if (body.isVisible) 90f else 0f
        }
        box.addView(head)
        box.addView(body)
        return add(box, top = 16)
    }

    /** A line with a title and a secondary line, for lists in folds. zh-CN: 带标题与次要行的一项, 用于折叠区中的列表. */
    fun item(title: CharSequence, detail: CharSequence?): View {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, dp(6))
        }
        box.addView(text(title, 16f, primaryText))
        if (!detail.isNullOrEmpty()) box.addView(text(detail, 14f, secondaryText).apply { setPadding(0, dp(2), 0, 0) })
        return add(box, top = 0)
    }

    /**
     * A status line: a spinner (when [busy]) or [icon], then [text]; returns the views so the caller updates them.
     * zh-CN: 状态行: [busy] 时为转圈, 否则为 [icon], 后接 [text]; 返回各视图供调用方更新.
     */
    fun status(): Status {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(40)
        }
        val progress = MaterialProgressBar(context).apply { WizardUi.tintLoadingProgress(this) }
        val icon = ImageView(context)
        val label = text("", 14f, secondaryText)
        row.addView(progress, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(10) })
        row.addView(icon, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(10) })
        row.addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        add(row, top = 12)
        return Status(progress, icon, label)
    }

    class Status(private val progress: View, private val icon: ImageView, private val label: TextView) {
        fun busy(text: CharSequence) {
            progress.isVisible = true
            icon.isVisible = false
            label.text = text
        }

        fun done(@DrawableRes iconRes: Int, @ColorInt color: Int, text: CharSequence) {
            progress.isVisible = false
            icon.isVisible = true
            icon.setImageResource(iconRes)
            icon.imageTintList = ColorStateList.valueOf(color)
            label.text = text
        }
    }

    /**
     * A row with a box ([switch] false) or a switch at its end ([switch] true), a title and a secondary line; the whole
     * row toggles. A disabled row keeps its texts readable and only dims the control.
     * zh-CN: 带勾选框 ([switch] 为 false) 或行尾开关 ([switch] 为 true) 的一行, 含标题与次要行; 点整行即切换. 禁用时文字保持可读, 只淡化控件.
     */
    fun toggle(
        title: CharSequence,
        detail: CharSequence?,
        checked: Boolean,
        enabled: Boolean = true,
        switch: Boolean = false,
        onChange: (Boolean) -> Unit,
    ): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            setPadding(0, dp(4), 0, dp(4))
            isClickable = enabled
            isFocusable = enabled
            if (enabled) {
                val attrs = context.obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
                background = attrs.getDrawable(0)
                attrs.recycle()
            }
        }
        // A switch takes the theme color like the other switches of AutoJs6 (P5.2: it kept the default color).
        // zh-CN: 开关与 AutoJs6 其他开关一样跟随主题色 (P5.2: 此前是默认颜色).
        val control: android.widget.CompoundButton = if (switch) ThemeColorSwitch(context) else androidx.appcompat.widget.AppCompatCheckBox(context)
        control.isChecked = checked
        control.isEnabled = enabled
        control.isClickable = false
        control.isFocusable = false
        control.buttonTintList = ColorStateList.valueOf(accent).takeIf { !switch }
        if (!enabled) control.alpha = WizardUi.LOCKED_CHECK_BOX_ALPHA
        val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(title, 16f, primaryText))
        if (!detail.isNullOrEmpty()) texts.addView(text(detail, 14f, secondaryText).apply { setPadding(0, dp(2), 0, 0); setLineSpacing(dp(2).toFloat(), 1f) })
        if (switch) {
            row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(12) })
            row.addView(control)
        } else {
            row.addView(control, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
            row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        if (enabled) {
            row.setOnClickListener {
                control.isChecked = !control.isChecked
                onChange(control.isChecked)
            }
        }
        return add(row, top = 0)
    }

    /**
     * Mutually exclusive [options] in one row of radio buttons, [selected] checked.
     * zh-CN: 一行单选按钮表示的互斥选项 [options], 选中 [selected].
     */
    fun choice(options: List<CharSequence>, selected: Int, enabled: Boolean = true, onSelect: (Int) -> Unit): View {
        val group = android.widget.RadioGroup(context).apply { orientation = LinearLayout.HORIZONTAL }
        options.forEachIndexed { index, label ->
            group.addView(androidx.appcompat.widget.AppCompatRadioButton(context).apply {
                id = View.generateViewId()
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setTextColor(primaryText)
                buttonTintList = ColorStateList.valueOf(accent)
                isChecked = index == selected
                isEnabled = enabled
                setPadding(dp(4), 0, dp(16), 0)
                setOnCheckedChangeListener { _, isChecked -> if (isChecked) onSelect(index) }
            })
        }
        return add(group, top = 4)
    }

    /** A text button in the accent color, aligned with the content. zh-CN: 主题色的文字按钮, 与内容对齐. */
    fun action(label: CharSequence, enabled: Boolean = true, onClick: () -> Unit): View {
        val button = android.widget.Button(context, null, android.R.attr.borderlessButtonStyle).apply {
            text = label
            isAllCaps = false
            setTextColor(accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            isEnabled = enabled
            alpha = if (enabled) 1f else WizardUi.LOCKED_CHECK_BOX_ALPHA
            setOnClickListener { onClick() }
            minWidth = 0
            setPadding(0, dp(4), dp(12), dp(4))
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
        }
        parent.addView(button, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2) })
        return button
    }

    /**
     * A step of a run: a spinner or an icon, the [title] and a secondary line; returns the views to update.
     * zh-CN: 运行中的一个步骤: 转圈或图标, 标题 [title] 与次要行; 返回各视图供更新.
     */
    fun step(title: CharSequence): Step {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
        }
        val progress = MaterialProgressBar(context).apply { WizardUi.tintLoadingProgress(this) }
        val icon = ImageView(context)
        val box = android.widget.FrameLayout(context)
        box.addView(progress, android.widget.FrameLayout.LayoutParams(dp(22), dp(22)))
        box.addView(icon, android.widget.FrameLayout.LayoutParams(dp(22), dp(22)))
        row.addView(box, LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(14) })
        val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val label = text(title, 16f, primaryText)
        val detail = text("", 14f, secondaryText).apply { setPadding(0, dp(2), 0, 0); isVisible = false }
        texts.addView(label)
        texts.addView(detail)
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        add(row, top = 4)
        return Step(progress, icon, label, detail, secondaryText)
    }

    class Step(private val progress: View, private val icon: ImageView, private val label: TextView, private val detail: TextView, @ColorInt private val secondary: Int) {
        fun waiting(text: CharSequence? = null) = show(busy = false, iconRes = null, color = secondary, text = text, dim = true)

        fun busy(text: CharSequence? = null) = show(busy = true, iconRes = null, color = secondary, text = text, dim = false)

        fun done(@DrawableRes iconRes: Int, @ColorInt color: Int, text: CharSequence? = null) = show(busy = false, iconRes = iconRes, color = color, text = text, dim = false)

        private fun show(busy: Boolean, @DrawableRes iconRes: Int?, @ColorInt color: Int, text: CharSequence?, dim: Boolean) {
            progress.isVisible = busy
            icon.isVisible = iconRes != null
            if (iconRes != null) {
                icon.setImageResource(iconRes)
                icon.imageTintList = ColorStateList.valueOf(color)
            }
            label.alpha = if (dim) 0.6f else 1f
            detail.isVisible = !text.isNullOrEmpty()
            detail.text = text
        }
    }

    private fun text(value: CharSequence, sizeSp: Float, @ColorInt color: Int) = TextView(context).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(color)
        textDirection = View.TEXT_DIRECTION_LOCALE
    }

    private fun <V : View> add(view: V, top: Int): V {
        parent.addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) })
        return view
    }
}
