package org.autojs.autojs.model.explorer

import org.autojs.autojs.core.pref.SettingsJson

/**
 * The recent items of the file manager (docs/explorer/ROADMAP.md D9 / T6): directories visited and files opened, newest
 * first, at most [LIMIT_PER_KIND] directories and [LIMIT_PER_KIND] files. Recording a path again moves it to the top;
 * a full kind drops its oldest entry. Paths are normalized like the favorites ([ExplorerFavoriteList.normalizePath])
 * and one path is in the list once (a path recorded as the other kind replaces the old entry).
 *
 * Pinned entries ([setPinned], D17 / T20) come first in the order the user gave them, stay where they are when they
 * are recorded again, and neither count toward the limits nor are dropped by them; the other entries can be dragged
 * ([move]), and a new visit still goes to the top of them.
 *
 * The switch "Record recent items" (`ExplorerKeys.EXPLORER_RECENT_HISTORY`) is passed to [record]: while it is off
 * nothing is recorded, and the entries recorded before stay (T6). Entries whose path no longer exists are removed by
 * [prune] with an `exists` function of the caller, on an IO thread, and the caller writes the list back.
 *
 * The list is stored as the JSON setting `ExplorerKeys.EXPLORER_RECENT_ITEMS` through [CODEC] (category "File
 * manager", exported with the settings). Decoding keeps the order of the document, drops entries without a usable path
 * and duplicates and the entries over the limit of each kind; a missing `directory` is true, a missing `at` 0 and a
 * missing `pinned` false (lists stored before P6.3), and pinned entries move to the top keeping their order. Plain
 * Kotlin without Android types; not thread-safe (`ExplorerKeys.editRecentItems` serializes the read-modify-write of
 * the stored list).
 *
 * zh-CN: 文件管理器的最近访问 (ROADMAP D9 / T6): 访问过的目录与打开过的文件, 最新的在前, 目录与文件各最多 [LIMIT_PER_KIND] 条.
 * 再次记录同一路径时移到最前; 某一类已满时淘汰其中最旧的一条. 路径与收藏一样规范化 ([ExplorerFavoriteList.normalizePath]), 同一
 * 路径只出现一次 (以另一类记录同一路径时替换旧条目). 置顶条目 ([setPinned], D17 / T20) 按用户给出的顺序排在最前, 再次记录时位置
 * 不变, 不计入上限也不会被淘汰; 其他条目可拖动排序 ([move]), 新的访问仍放到它们的最前. 开关 "记录最近访问"
 * (`ExplorerKeys.EXPLORER_RECENT_HISTORY`) 传给 [record]: 关闭期间不记录, 此前的记录保留 (T6). 路径已不存在的条目由 [prune] 用调用方给出的 `exists` 函数在 IO 线程剔除, 再由调用方写回.
 * 列表经 [CODEC] 存为 JSON 设置 `ExplorerKeys.EXPLORER_RECENT_ITEMS` (分类 "文件管理器", 随设置导出). 解码保持文档中的顺序,
 * 丢弃没有可用路径的条目, 重复条目以及每类超出上限的条目; 缺少 `directory` 时为 true, 缺少 `at` 时为 0, 缺少 `pinned` 时为 false
 * (P6.3 之前存储的列表), 置顶条目保持顺序移到最前. 纯 Kotlin, 不依赖 Android 类型; 非线程安全 (存储列表的读改写由
 * `ExplorerKeys.editRecentItems` 串行化).
 */
class ExplorerRecentList(entries: Iterable<Entry> = emptyList()) {

    /**
     * One recent item: the normalized absolute [path], whether it is a [directory], when it was last visited or
     * opened ([at], milliseconds) and whether it is [pinned] to the top.
     * zh-CN: 一条最近访问: 规范化后的绝对路径, 是否为目录, 最近一次访问或打开的时间 (毫秒), 是否置顶.
     */
    data class Entry(val path: String, val directory: Boolean, val at: Long, val pinned: Boolean = false)

    // Pinned first, then newest first (or as dragged); at most LIMIT_PER_KIND entries of each kind that are not pinned.
    // zh-CN: 置顶在前, 其余最新的在前 (或按拖动的顺序); 每类非置顶条目最多 LIMIT_PER_KIND 条.
    private val items = ArrayList<Entry>()

    init {
        reset(entries)
    }

    /**
     * Replaces the entries with [entries] read as the constructor reads them (normalized, without duplicates, within
     * the limits, pinned first); used to undo a change with a copy of the entries taken before it.
     * zh-CN: 以构造函数的读法 (规范化, 去重, 不超过上限, 置顶在前) 用 [entries] 替换全部条目; 撤销时传入变更前取得的条目副本.
     */
    fun reset(entries: Iterable<Entry>) {
        val read = ArrayList<Entry>()
        entries.forEach { entry ->
            val path = ExplorerFavoriteList.normalizePath(entry.path) ?: return@forEach
            if (read.any { it.path == path }) return@forEach
            if (!entry.pinned && read.count { !it.pinned && it.directory == entry.directory } >= LIMIT_PER_KIND) return@forEach
            read.add(entry.copy(path = path))
        }
        items.clear()
        items.addAll(ExplorerShortcutOrder.pinnedFirst(read) { it.pinned })
    }

    /** All entries, newest first. zh-CN: 全部条目, 最新的在前. */
    val entries: List<Entry>
        get() = items.toList()

    /** The recent directories, newest first. zh-CN: 最近访问的目录, 最新的在前. */
    val directories: List<Entry>
        get() = items.filter { it.directory }

    /** The recent files, newest first. zh-CN: 最近打开的文件, 最新的在前. */
    val files: List<Entry>
        get() = items.filter { !it.directory }

    val isEmpty: Boolean
        get() = items.isEmpty()

    val size: Int
        get() = items.size

    /**
     * Records a visit of [path] at [at] when [enabled] (the switch "Record recent items"): the entry moves to the top
     * of the entries that are not pinned (a pinned entry stays where it is and only takes the new time), and the oldest
     * entry of its kind goes when the kind holds more than [LIMIT_PER_KIND] entries that are not pinned. False when
     * nothing changed (switched off, an invalid path or the same visit again), so that the caller writes only after a
     * change.
     * zh-CN: [enabled] (开关 "记录最近访问") 为 true 时记录 [path] 在 [at] 的一次访问: 条目移到非置顶条目的最前 (置顶条目位置不变, 只
     * 更新时间), 该类非置顶条目超过 [LIMIT_PER_KIND] 条时淘汰其中最旧的一条. 没有变化时 (开关关闭, 路径无效或重复同一次访问) 返回
     * false, 调用方只在有变化时写入.
     */
    @JvmOverloads
    fun record(path: String, directory: Boolean, enabled: Boolean, at: Long = System.currentTimeMillis()): Boolean {
        if (!enabled) return false
        val normalized = ExplorerFavoriteList.normalizePath(path) ?: return false
        val index = items.indexOfFirst { it.path == normalized }
        if (index >= 0 && items[index].pinned) {
            val updated = items[index].copy(directory = directory, at = at)
            if (updated == items[index]) return false
            items[index] = updated
            return true
        }
        val entry = Entry(normalized, directory, at)
        val top = items.count { it.pinned }
        if (items.getOrNull(top) == entry) return false
        if (index >= 0) items.removeAt(index)
        items.add(top, entry)
        // The kind of the new entry may now hold one entry too many; its oldest is the last one that is not pinned.
        if (countOf(directory) > LIMIT_PER_KIND) items.removeAt(items.indexOfLast { !it.pinned && it.directory == directory })
        return true
    }

    /**
     * Moves the entry at [from] to [to] (positions before the move, as a drag reports them) within its group (D17:
     * dragging reorders); false when nothing moved.
     * zh-CN: 把 [from] 处的条目移到 [to] (移动前的位置, 与拖动回报的一致), 限制在其所属组内 (D17: 拖动排序); 没有移动时返回 false.
     */
    fun move(from: Int, to: Int): Boolean = ExplorerShortcutOrder.move(items, from, to) { it.pinned }

    /**
     * Pins the entry of [path] to the top ([pinned] true) or unpins it to the top of the other entries, where it counts
     * toward the limit of its kind again (the oldest entry of the kind goes when there are too many); false when there
     * is none or it already is so.
     * zh-CN: 把 [path] 的条目置顶 ([pinned] 为 true), 或取消置顶并放到非置顶条目的最前, 此时重新计入该类上限 (超出时淘汰该类最旧的
     * 一条); 没有该条目或状态不变时返回 false.
     */
    fun setPinned(path: String, pinned: Boolean): Boolean {
        val normalized = ExplorerFavoriteList.normalizePath(path) ?: return false
        val index = items.indexOfFirst { it.path == normalized }.takeIf { it >= 0 } ?: return false
        if (items[index].pinned == pinned) return false
        val entry = items.removeAt(index).copy(pinned = pinned)
        ExplorerShortcutOrder.insert(items, entry, if (pinned) 0 else items.count { it.pinned }) { it.pinned }
        if (!pinned && countOf(entry.directory) > LIMIT_PER_KIND) items.removeAt(items.indexOfLast { !it.pinned && it.directory == entry.directory })
        return true
    }

    /** Removes the entry of [path]; false when there is none. zh-CN: 删除 [path] 的条目; 没有时返回 false. */
    fun remove(path: String): Boolean {
        val normalized = ExplorerFavoriteList.normalizePath(path) ?: return false
        return items.removeAll { it.path == normalized }
    }

    /** Removes every entry; false when the list was empty. zh-CN: 删除全部条目; 原本为空时返回 false. */
    fun clear(): Boolean {
        if (items.isEmpty()) return false
        items.clear()
        return true
    }

    /**
     * Removes the entries for which [exists] is false (D9: a path that no longer exists is dropped before the menu
     * shows the list); true when any was removed and the list needs to be written back. [exists] usually touches the
     * file system, so call this on an IO thread (ROADMAP red line 3).
     * zh-CN: 删除 [exists] 为 false 的条目 (D9: 菜单显示前剔除已不存在的路径); 有条目被删除时返回 true, 调用方需写回. [exists]
     * 通常访问文件系统, 因此在 IO 线程调用 (ROADMAP 红线 3).
     */
    fun prune(exists: (Entry) -> Boolean): Boolean = items.removeAll { !exists(it) }

    /** The plain JSON value of the entries ([CODEC]). zh-CN: 条目的普通 JSON 值 ([CODEC]). */
    fun toJson(): Any? = CODEC.encode(entries)

    override fun equals(other: Any?): Boolean = other is ExplorerRecentList && other.items == items

    override fun hashCode(): Int = items.hashCode()

    override fun toString(): String = "ExplorerRecentList($items)"

    // Entries of a kind that count toward its limit: the ones not pinned.
    // zh-CN: 计入某类上限的条目: 该类的非置顶条目.
    private fun countOf(directory: Boolean): Int = items.count { !it.pinned && it.directory == directory }

    companion object {

        /** At most 10 directories and 10 files (D9). zh-CN: 目录与文件各最多 10 条 (D9). */
        const val LIMIT_PER_KIND = 10

        private const val KEY_PATH = "path"
        private const val KEY_DIRECTORY = "directory"
        private const val KEY_AT = "at"
        private const val KEY_PINNED = "pinned"

        /**
         * The JSON form of the entries: an array of objects {"path", "directory", "at"}, plus "pinned": true for a pinned
         * entry (left out otherwise), pinned first, then newest first. Decoding throws
         * [SettingsJson.SettingsJsonException] only when the value is no array (the settings import counts that as an
         * invalid value); within the array it is lenient as described at [ExplorerRecentList], and a string element is
         * taken as the path of a directory.
         * zh-CN: 条目的 JSON 形式: 对象 {"path", "directory", "at"} 组成的数组, 置顶条目另有 "pinned": true (其他条目省略), 置顶在前,
         * 其余最新的在前. 只有值不是数组时解码才抛
         * [SettingsJson.SettingsJsonException] (设置导入计为无效值); 数组内按 [ExplorerRecentList] 所述宽松处理, 字符串元素视为
         * 目录的路径.
         */
        @JvmField
        val CODEC: SettingsJson.Codec<List<Entry>> = object : SettingsJson.Codec<List<Entry>> {

            override fun encode(value: List<Entry>): Any = value.map { entry ->
                linkedMapOf<String, Any?>(KEY_PATH to entry.path, KEY_DIRECTORY to entry.directory, KEY_AT to entry.at).apply {
                    if (entry.pinned) put(KEY_PINNED, true)
                }
            }

            override fun decode(json: Any?): List<Entry> {
                if (json !is List<*>) throw SettingsJson.SettingsJsonException("Expected an array of recent items, got ${json?.javaClass?.name}")
                val entries = json.mapNotNull { element ->
                    when (element) {
                        is String -> Entry(element, true, 0L)
                        is Map<*, *> -> (element[KEY_PATH] as? String)?.let { path ->
                            Entry(path, element[KEY_DIRECTORY] as? Boolean ?: true, SettingsJson.toLong(element[KEY_AT]) ?: 0L, element[KEY_PINNED] as? Boolean ?: false)
                        }
                        else -> null
                    }
                }
                // Normalization, duplicates and the limits (init).
                return ExplorerRecentList(entries).entries
            }
        }

        /**
         * [CODEC] of a plain JSON value, or an empty list when it is no array.
         * zh-CN: 由普通 JSON 值经 [CODEC] 解码; 不是数组时为空列表.
         */
        @JvmStatic
        fun fromJson(json: Any?): ExplorerRecentList = try {
            ExplorerRecentList(CODEC.decode(json))
        } catch (_: SettingsJson.SettingsJsonException) {
            ExplorerRecentList()
        }
    }
}
