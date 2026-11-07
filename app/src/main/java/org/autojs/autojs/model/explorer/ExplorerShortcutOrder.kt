package org.autojs.autojs.model.explorer

/**
 * The order of the favorites and the recent items (docs/explorer/ROADMAP.md D17 / T20): pinned entries come first,
 * each group keeps the order the user gave it, and moving or inserting an entry never takes it into the other group
 * (an index past the edge of its group is clamped to that edge). Used by [ExplorerFavoriteList] and
 * [ExplorerRecentList]; plain Kotlin, not thread-safe.
 *
 * zh-CN: 收藏夹与最近访问的顺序 (ROADMAP D17 / T20): 置顶条目在前, 两组各自保持用户给出的顺序, 移动或插入条目时不会进入另一组
 * (越过本组边界的位置按边界处理). 供 [ExplorerFavoriteList] 与 [ExplorerRecentList] 使用; 纯 Kotlin, 非线程安全.
 */
internal object ExplorerShortcutOrder {

    /** [items] with the pinned ones first, both groups in their order. zh-CN: 置顶条目在前的 [items], 两组各保持原顺序. */
    fun <T> pinnedFirst(items: List<T>, pinned: (T) -> Boolean): List<T> = items.filter(pinned) + items.filterNot(pinned)

    /**
     * Inserts [item] at [index] of [items] clamped to its group (pinned: from the top to below the last pinned entry;
     * otherwise: from below the last pinned entry to the end); the index used comes back.
     * zh-CN: 把 [item] 插入 [items] 的 [index] 处, 位置限制在其所属组内 (置顶: 从顶部到最后一个置顶条目之后; 其他: 从最后一个置顶条目
     * 之后到末尾); 返回实际插入的位置.
     */
    fun <T> insert(items: MutableList<T>, item: T, index: Int, pinned: (T) -> Boolean): Int {
        val pinnedCount = items.count(pinned)
        val at = if (pinned(item)) index.coerceIn(0, pinnedCount) else index.coerceIn(pinnedCount, items.size)
        items.add(at, item)
        return at
    }

    /**
     * Moves the entry at [from] to [to] (positions of the list before the move, as a drag reports them), clamped to its
     * group; false when [from] is out of range or the entry stays where it was.
     * zh-CN: 把 [from] 处的条目移到 [to] (移动前列表中的位置, 与拖动回报的一致), 限制在其所属组内; [from] 越界或条目位置不变时返回
     * false.
     */
    fun <T> move(items: MutableList<T>, from: Int, to: Int, pinned: (T) -> Boolean): Boolean {
        if (from !in items.indices) return false
        val item = items.removeAt(from)
        return insert(items, item, to, pinned) != from
    }
}
