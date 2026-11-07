package org.autojs.autojs.model.explorer

import org.autojs.autojs.core.pref.SettingsJson

/**
 * The favorites of the file manager (docs/explorer/ROADMAP.md D4 / T5): directories and files added by hand, at most
 * [LIMIT], in the order the user keeps them (new ones at the end, dragged or moved up to reorder); pinned entries
 * ([setPinned], D17 / T20) come first. Adding to a full list pushes out the entry added first, a pinned one only when
 * all are pinned (appendix B Q6 (b)). Paths are absolute and
 * normalized ([normalizePath]: no trailing slash, no `.` or `..` segments), and one path is in the list once. The
 * working directory is never stored (the panel's "Home" button opens it). Entries whose
 * path no longer exists are kept (appendix B Q4 (a)), the menu greys them out.
 *
 * The list is stored as the JSON setting `ExplorerKeys.EXPLORER_FAVORITES` through [CODEC] (category "File manager",
 * exported with the settings). Decoding is lenient: entries without a usable path are dropped, a missing name falls
 * back to the file name, a missing `directory` to true and a missing `addedAt` to 0; duplicates and entries over the
 * limit are dropped, a missing `pinned` is false (lists stored before P6.3) and pinned entries move to the top keeping
 * their order. Plain Kotlin without Android types; not thread-safe (`ExplorerKeys.editFavorites` serializes the
 * read-modify-write of the stored list).
 *
 * zh-CN: 文件管理器的收藏 (ROADMAP D4 / T5): 手动加入的目录与文件, 最多 [LIMIT] 条, 按用户整理的顺序排列 (新条目在末尾, 拖动或
 * "上移" 调整顺序); 置顶的条目 ([setPinned], D17 / T20) 排在最前. 已满时再加入会挤掉最早加入的一条, 全部置顶时才会挤掉置顶条目
 * (附录 B Q6 (b)). 路径为规范化后的绝对路径 ([normalizePath]: 无尾部斜杠, 无 `.` 与 `..` 段), 同一路径只出现一次. 工作目录不存入列表
 * (由面板的 "首页" 按钮打开). 路径失效的条目保留 (附录 B Q4 (a)), 由菜单灰显. 列表经 [CODEC] 存为 JSON 设置
 * `ExplorerKeys.EXPLORER_FAVORITES` (分类 "文件管理器", 随设置导出). 解码是宽松的: 没有可用路径的条目丢弃, 缺少名称时取文件名,
 * 缺少 `directory` 时为 true, 缺少 `addedAt` 时为 0, 缺少 `pinned` 时为 false (P6.3 之前存储的列表), 置顶条目保持顺序移到最前;
 * 重复与超出上限的条目丢弃. 纯 Kotlin, 不依赖 Android 类型; 非线程安全 (存储列表的读改写由 `ExplorerKeys.editFavorites` 串行化).
 */
class ExplorerFavoriteList(entries: Iterable<Entry> = emptyList()) {

    /**
     * One favorite: the normalized absolute [path], the [name] shown in the menu (the file name unless renamed),
     * whether it is a [directory], when it was added ([addedAt], milliseconds) and whether it is [pinned] to the top.
     * zh-CN: 一条收藏: 规范化后的绝对路径, 菜单中显示的名称 (未重命名时为文件名), 是否为目录, 加入时间 (毫秒), 是否置顶.
     */
    data class Entry(val path: String, val name: String, val directory: Boolean, val addedAt: Long, val pinned: Boolean = false)

    /**
     * What [add] did; only [ADDED] and [REPLACED_OLDEST] change the list.
     * zh-CN: [add] 的结果; 只有 [ADDED] 与 [REPLACED_OLDEST] 会改变列表.
     */
    enum class AddResult {
        ADDED,

        /**
         * The list held [LIMIT] entries: the one added first (smallest `addedAt`) made room for the new one, which the
         * caller tells the user (appendix B Q6 (b)).
         * zh-CN: 列表已有 [LIMIT] 条: 最早加入的一条 (`addedAt` 最小) 被移除, 新条目加到末尾, 由调用方提示 (附录 B Q6 (b)).
         */
        REPLACED_OLDEST,

        /** The path is in the list already. zh-CN: 路径已在列表中. */
        ALREADY_ADDED,

        /** The path is the working directory, which the menu shows anyway. zh-CN: 路径为工作目录, 菜单本就固定显示. */
        WORKING_DIRECTORY,

        /** The path is blank, relative or contains a NUL character. zh-CN: 路径为空, 是相对路径或含 NUL 字符. */
        INVALID_PATH,
    }

    private val items = ArrayList<Entry>()

    init {
        reset(entries)
    }

    /**
     * Replaces the entries with [entries] read as the constructor reads them (normalized, without duplicates, at most
     * [LIMIT], pinned first); used to undo a change with a copy of the entries taken before it.
     * zh-CN: 以构造函数的读法 (规范化, 去重, 最多 [LIMIT] 条, 置顶在前) 用 [entries] 替换全部条目; 撤销时传入变更前取得的条目副本.
     */
    fun reset(entries: Iterable<Entry>) {
        val read = ArrayList<Entry>()
        entries.forEach { entry ->
            if (read.size >= LIMIT) return@forEach
            val path = normalizePath(entry.path) ?: return@forEach
            if (read.any { it.path == path }) return@forEach
            read.add(Entry(path, displayNameOf(path, entry.name), entry.directory, entry.addedAt, entry.pinned))
        }
        items.clear()
        items.addAll(ExplorerShortcutOrder.pinnedFirst(read) { it.pinned })
    }

    /** A copy of the entries in their order. zh-CN: 按顺序排列的条目副本. */
    val entries: List<Entry>
        get() = items.toList()

    val size: Int
        get() = items.size

    val isFull: Boolean
        get() = items.size >= LIMIT

    /** The entry of [path] (normalized before the lookup), or null. zh-CN: [path] (先规范化) 对应的条目, 没有时为 null. */
    fun find(path: String): Entry? = normalizePath(path)?.let { normalized -> items.firstOrNull { it.path == normalized } }

    operator fun contains(path: String): Boolean = find(path) != null

    /**
     * Adds [path] at the end with [name] (blank or null: the file name), unless it is invalid, the [workingDirectory]
     * or in the list already; the reason comes back as the result. A full list first drops the entry added first
     * (smallest `addedAt`, the first in the list among equal ones; pinned entries only when all are pinned) and reports
     * [AddResult.REPLACED_OLDEST] (appendix B Q6 (b)).
     * zh-CN: 把 [path] 以 [name] (为空或 null 时取文件名) 加到末尾; 路径无效, 是 [workingDirectory] 或已在列表中时不加入, 原因由
     * 返回值给出. 列表已满时先移除最早加入的一条 (`addedAt` 最小, 相同时取列表中靠前的; 全部置顶时才移除置顶条目), 返回
     * [AddResult.REPLACED_OLDEST] (附录 B Q6 (b)).
     */
    @JvmOverloads
    fun add(path: String, directory: Boolean, workingDirectory: String?, name: String? = null, at: Long = System.currentTimeMillis()): AddResult {
        val normalized = normalizePath(path) ?: return AddResult.INVALID_PATH
        if (workingDirectory != null && normalizePath(workingDirectory) == normalized) return AddResult.WORKING_DIRECTORY
        if (items.any { it.path == normalized }) return AddResult.ALREADY_ADDED
        val replaced = isFull
        if (replaced) items.remove(items.filterNot { it.pinned }.ifEmpty { items }.minBy { it.addedAt })
        items.add(Entry(normalized, displayNameOf(normalized, name), directory, at))
        return if (replaced) AddResult.REPLACED_OLDEST else AddResult.ADDED
    }

    /** Removes the entry of [path]; false when there is none. zh-CN: 删除 [path] 的条目; 没有时返回 false. */
    fun remove(path: String): Boolean {
        val normalized = normalizePath(path) ?: return false
        return items.removeAll { it.path == normalized }
    }

    /**
     * Renames the entry of [path] to [name] trimmed; a blank or null name restores the file name. False when there is
     * no such entry or the name stays the same.
     * zh-CN: 把 [path] 的条目重命名为去掉首尾空白的 [name]; 名称为空或 null 时恢复为文件名. 没有该条目或名称不变时返回 false.
     */
    fun rename(path: String, name: String?): Boolean {
        val index = indexOf(path).takeIf { it >= 0 } ?: return false
        val entry = items[index]
        val renamed = displayNameOf(entry.path, name)
        if (renamed == entry.name) return false
        items[index] = entry.copy(name = renamed)
        return true
    }

    /**
     * Moves the entry of [path] one place up within its group (pinned or not); false when there is none or it is the
     * first of its group.
     * zh-CN: 把 [path] 的条目在其所属组 (置顶或非置顶) 内上移一位; 没有该条目或已是本组首位时返回 false.
     */
    fun moveUp(path: String): Boolean {
        val index = indexOf(path).takeIf { it > 0 } ?: return false
        return ExplorerShortcutOrder.move(items, index, index - 1) { it.pinned }
    }

    /**
     * Moves the entry at [from] to [to] (positions before the move, as a drag reports them) within its group (D17:
     * dragging reorders); false when nothing moved.
     * zh-CN: 把 [from] 处的条目移到 [to] (移动前的位置, 与拖动回报的一致), 限制在其所属组内 (D17: 拖动排序); 没有移动时返回 false.
     */
    fun move(from: Int, to: Int): Boolean = ExplorerShortcutOrder.move(items, from, to) { it.pinned }

    /**
     * Pins the entry of [path] to the top ([pinned] true, D17: swiping toward the end) or unpins it to the top of the
     * other entries; false when there is none or it already is so.
     * zh-CN: 把 [path] 的条目置顶 ([pinned] 为 true, D17: 向结尾方向滑动), 或取消置顶并放到非置顶条目的最前; 没有该条目或状态不变时
     * 返回 false.
     */
    fun setPinned(path: String, pinned: Boolean): Boolean {
        val index = indexOf(path).takeIf { it >= 0 } ?: return false
        if (items[index].pinned == pinned) return false
        val entry = items.removeAt(index).copy(pinned = pinned)
        ExplorerShortcutOrder.insert(items, entry, if (pinned) 0 else items.count { it.pinned }) { it.pinned }
        return true
    }

    /** Removes every entry; false when the list was empty. zh-CN: 删除全部条目; 原本为空时返回 false. */
    fun clear(): Boolean {
        if (items.isEmpty()) return false
        items.clear()
        return true
    }

    /** The plain JSON value of the entries ([CODEC]). zh-CN: 条目的普通 JSON 值 ([CODEC]). */
    fun toJson(): Any? = CODEC.encode(entries)

    override fun equals(other: Any?): Boolean = other is ExplorerFavoriteList && other.items == items

    override fun hashCode(): Int = items.hashCode()

    override fun toString(): String = "ExplorerFavoriteList($items)"

    private fun indexOf(path: String): Int {
        val normalized = normalizePath(path) ?: return -1
        return items.indexOfFirst { it.path == normalized }
    }

    companion object {

        /** At most 50 favorites (D4). zh-CN: 最多 50 条收藏 (D4). */
        const val LIMIT = 50

        private const val KEY_PATH = "path"
        private const val KEY_NAME = "name"
        private const val KEY_DIRECTORY = "directory"
        private const val KEY_ADDED_AT = "addedAt"
        private const val KEY_PINNED = "pinned"

        /**
         * The JSON form of the entries: an array of objects {"path", "name", "directory", "addedAt"}, plus "pinned": true
         * for a pinned entry (left out otherwise, so that lists without pinned entries keep their form). Decoding throws
         * [SettingsJson.SettingsJsonException] only when the value is no array (the settings import counts that as an
         * invalid value); within the array it is lenient as described at [ExplorerFavoriteList], and a string element
         * is taken as the path of a directory.
         * zh-CN: 条目的 JSON 形式: 对象 {"path", "name", "directory", "addedAt"} 组成的数组, 置顶条目另有 "pinned": true (其他条目省略,
         * 没有置顶条目的列表保持原有形式). 只有值不是数组时解码才抛
         * [SettingsJson.SettingsJsonException] (设置导入计为无效值); 数组内按 [ExplorerFavoriteList] 所述宽松处理, 字符串元素视为
         * 目录的路径.
         */
        @JvmField
        val CODEC: SettingsJson.Codec<List<Entry>> = object : SettingsJson.Codec<List<Entry>> {

            override fun encode(value: List<Entry>): Any = value.map { entry ->
                linkedMapOf<String, Any?>(KEY_PATH to entry.path, KEY_NAME to entry.name, KEY_DIRECTORY to entry.directory, KEY_ADDED_AT to entry.addedAt).apply {
                    if (entry.pinned) put(KEY_PINNED, true)
                }
            }

            override fun decode(json: Any?): List<Entry> {
                if (json !is List<*>) throw SettingsJson.SettingsJsonException("Expected an array of favorites, got ${json?.javaClass?.name}")
                val entries = json.mapNotNull { element ->
                    when (element) {
                        is String -> Entry(element, "", true, 0L)
                        is Map<*, *> -> (element[KEY_PATH] as? String)?.let { path ->
                            Entry(
                                path = path,
                                name = element[KEY_NAME] as? String ?: "",
                                directory = element[KEY_DIRECTORY] as? Boolean ?: true,
                                addedAt = SettingsJson.toLong(element[KEY_ADDED_AT]) ?: 0L,
                                pinned = element[KEY_PINNED] as? Boolean ?: false,
                            )
                        }
                        else -> null
                    }
                }
                // Normalization, duplicates and the limit (init).
                return ExplorerFavoriteList(entries).entries
            }
        }

        /**
         * [CODEC] of a plain JSON value, or an empty list when it is no array.
         * zh-CN: 由普通 JSON 值经 [CODEC] 解码; 不是数组时为空列表.
         */
        @JvmStatic
        fun fromJson(json: Any?): ExplorerFavoriteList = try {
            ExplorerFavoriteList(CODEC.decode(json))
        } catch (_: SettingsJson.SettingsJsonException) {
            ExplorerFavoriteList()
        }

        /**
         * [path] as the favorites and the recent items ([ExplorerRecentList]) store it: absolute, segments separated by
         * one `/`, `.` segments dropped, `..` segments applied (never above the root), no trailing slash except for the
         * root itself. The file system is not consulted, so symbolic links (such as `/sdcard`) stay as they are. Null
         * for a blank or relative path and for one with a NUL character.
         * zh-CN: 收藏与最近访问 ([ExplorerRecentList]) 存储路径的形式: 绝对路径, 段之间只有一个 `/`, 去掉 `.` 段, 应用 `..` 段 (不越过
         * 根目录), 除根目录外没有尾部斜杠. 不访问文件系统, 因此符号链接 (如 `/sdcard`) 保持原样. 路径为空, 是相对路径或含 NUL
         * 字符时返回 null.
         */
        @JvmStatic
        fun normalizePath(path: String?): String? {
            if (path.isNullOrEmpty() || !path.startsWith("/") || path.indexOf('\u0000') >= 0) return null
            val segments = ArrayList<String>()
            path.split('/').forEach { segment ->
                when (segment) {
                    "", "." -> Unit
                    ".." -> if (segments.isNotEmpty()) segments.removeAt(segments.size - 1)
                    else -> segments.add(segment)
                }
            }
            return segments.joinToString("/", prefix = "/")
        }

        /**
         * The last segment of a normalized [path], or "/" for the root.
         * zh-CN: 规范化路径 [path] 的最后一段; 根目录为 "/".
         */
        @JvmStatic
        fun fileNameOf(path: String): String = path.substringAfterLast('/').ifEmpty { "/" }

        private fun displayNameOf(path: String, name: String?): String = name?.trim()?.takeIf { it.isNotEmpty() } ?: fileNameOf(path)
    }
}
