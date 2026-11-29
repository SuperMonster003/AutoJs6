package org.autojs.autojs.core.pref.keys

import org.autojs.autojs.core.pref.SettingKey
import org.autojs.autojs.ui.widget.ColumnPolicy
import org.autojs.autojs.ui.widget.MultiColumnGroup
import org.autojs.autojs.ui.widget.MultiColumnMode
import org.autojs.autojs.ui.widget.MultiColumnPinchDirection
import org.autojs.autojs.ui.widget.MultiColumnStore

/**
 * The multi-column settings of one page stored in its settings domain (docs/multi-column/ROADMAP.md T3): the display
 * [mode] (an Enum of the keys [modeValues] in the order of [MultiColumnMode]) and three groups of numbers, each for
 * portrait and landscape: "Columns" and "Columns per pane" as Enum keys of [columnValues] (index = value, 0 = "Auto"),
 * "Panes" as Int keys. Values that are no choice (old, hand-written or of another type) read as the defaults of
 * [MultiColumnGroup.normalize]; values above what the display holds stay and are tightened when laid out (D1).
 * [ExplorerKeys] and [PluginCenterKeys] each hold one ([ExplorerKeys.MULTI_COLUMN], [PluginCenterKeys.MULTI_COLUMN]);
 * the direction of the pinch ([pinchDirection], candidates in the order of [MultiColumnPinchDirection]) is the one key
 * both share ([ExplorerKeys.MULTI_COLUMN_PINCH_DIRECTION], docs/multi-column/ROADMAP.md P11.1, T80).
 *
 * zh-CN: 一个界面存在其设置领域中的多栏显示设置 (docs/multi-column/ROADMAP.md T3): 显示模式 [mode] (候选键为 [modeValues] 的
 * 枚举, 顺序同 [MultiColumnMode]) 与三组数字, 各分竖屏与横屏: "列数" 与 "每栏列数" 为 [columnValues] 的枚举键 (下标即取值, 0 =
 * "自动"), "分栏数" 为整数键. 不是候选值的存储值 (旧值, 手工写入或其他类型) 读作 [MultiColumnGroup.normalize] 的默认值; 超过
 * 显示屏能容纳的值照样保留, 排版时收紧 (D1). [ExplorerKeys] 与 [PluginCenterKeys] 各持有一份; 双指缩放方向 ([pinchDirection], 候选项
 * 顺序同 [MultiColumnPinchDirection]) 是两者共用的一个键 ([ExplorerKeys.MULTI_COLUMN_PINCH_DIRECTION], docs/multi-column/ROADMAP.md
 * P11.1, T80).
 */
internal class MultiColumnKeys(
    private val mode: SettingKey.Enum<String>,
    private val modeValues: IntArray,
    private val columnsPortrait: SettingKey.Enum<String>,
    private val columnsLandscape: SettingKey.Enum<String>,
    private val panesPortrait: SettingKey.Int,
    private val panesLandscape: SettingKey.Int,
    private val paneColumnsPortrait: SettingKey.Enum<String>,
    private val paneColumnsLandscape: SettingKey.Enum<String>,
    private val columnValues: IntArray,
    private val pinchDirection: SettingKey.Enum<String>,
) : MultiColumnStore {

    init {
        require(modeValues.size == MultiColumnMode.entries.size) { "One key per display mode" }
        require(columnValues.size == ColumnPolicy.STORED_MAX + 1) { "Auto and 1 to ${ColumnPolicy.STORED_MAX}" }
    }

    /** All keys of the page, without the shared [pinchDirection]. zh-CN: 本界面的全部键, 不含共用的 [pinchDirection]. */
    val keys: List<SettingKey<*>>
        get() = listOf(mode, columnsPortrait, columnsLandscape, panesPortrait, panesLandscape, paneColumnsPortrait, paneColumnsLandscape)

    override fun mode(): MultiColumnMode {
        val stored = try {
            mode.storedKeyOrDefault()
        } catch (_: ClassCastException) {
            return MultiColumnMode.TILED
        }
        return MultiColumnMode.entries.getOrNull(modeValues.indexOfFirst { keyOf(it) == stored }) ?: MultiColumnMode.TILED
    }

    override fun setMode(mode: MultiColumnMode) {
        this.mode.set(keyOf(modeValues[mode.ordinal]))
    }

    override fun read(group: MultiColumnGroup, landscape: Boolean): Int = when (group) {
        MultiColumnGroup.PANES -> {
            val key = if (landscape) panesLandscape else panesPortrait
            val stored = try {
                key.get()
            } catch (_: ClassCastException) {
                group.default
            }
            group.normalize(stored)
        }
        else -> {
            val key = columnKey(group, landscape)
            val stored = try {
                key.storedKeyOrDefault()
            } catch (_: ClassCastException) {
                null
            }
            columnValues.indexOfFirst { keyOf(it) == stored }.coerceAtLeast(ColumnPolicy.AUTO)
        }
    }

    override fun write(group: MultiColumnGroup, landscape: Boolean, value: Int) {
        val range = if (group.allowsAuto) ColumnPolicy.AUTO..ColumnPolicy.STORED_MAX else 1..ColumnPolicy.STORED_MAX
        require(value in range) { "Unsupported value $value of $group" }
        when (group) {
            MultiColumnGroup.PANES -> (if (landscape) panesLandscape else panesPortrait).set(value)
            else -> columnKey(group, landscape).set(keyOf(columnValues[value]))
        }
    }

    override fun pinchDirection(): MultiColumnPinchDirection {
        val stored = try {
            pinchDirection.storedKeyOrDefault()
        } catch (_: ClassCastException) {
            return MultiColumnPinchDirection.ENLARGE_ITEMS
        }
        return MultiColumnPinchDirection.entries.getOrNull(pinchDirection.candidates.indexOf(stored)) ?: MultiColumnPinchDirection.ENLARGE_ITEMS
    }

    override fun setPinchDirection(direction: MultiColumnPinchDirection) {
        pinchDirection.set(pinchDirection.candidates[direction.ordinal])
    }

    override fun restoreDefaults() {
        keys.forEach { it.remove() }
        pinchDirection.remove()
    }

    private fun columnKey(group: MultiColumnGroup, landscape: Boolean): SettingKey.Enum<String> = when (group) {
        MultiColumnGroup.COLUMNS -> if (landscape) columnsLandscape else columnsPortrait
        MultiColumnGroup.PANE_COLUMNS -> if (landscape) paneColumnsLandscape else paneColumnsPortrait
        MultiColumnGroup.PANES -> throw IllegalArgumentException("Panes are no column key")
    }
}
