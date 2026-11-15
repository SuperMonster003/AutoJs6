package org.autojs.autojs.core.companion

import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.util.Locale

/**
 * The scripts and project files of a companion pack (ROADMAP P2.3, D5): the user ticks files or folders of the working
 * directory (a folder takes everything under it), nothing at first. The selection is a list of paths relative to the
 * working directory where no path is under another ([toggle] keeps it so: unticking something under a ticked folder
 * ticks the rest of that folder instead); [check] gives the box of a row. Entries of `backups/settings/` (the automatic
 * backups of the settings, D13 of the settings roadmap) and entries whose name starts with `.` are neither listed
 * ([children]) nor carried. [resolve] turns the selection into the file list of the pack: symbolic links are not
 * followed and are refused, as are paths the format does not take (longer than 255 bytes per segment or 1024 bytes in
 * all, characters FAT does not accept, section 2.3 of pack-format-v1.md) and a second path that differs only in case.
 * Pure (R9) over [Node]; [FileNode] reads the file system.
 *
 * zh-CN: 伴生包里的脚本与项目文件 (ROADMAP P2.3, D5): 用户在工作目录下勾选文件或文件夹 (文件夹包含其下全部内容), 初始什么都不选. 选择是相对工作
 * 目录的路径列表, 其中没有路径位于另一个路径之下 ([toggle] 保持这一点: 在已勾选的文件夹下取消勾选某项时, 改为勾选该文件夹的其余内容);
 * [check] 给出一行的勾选状态. `backups/settings/` (设置的自动备份) 下的条目与以 `.` 开头的条目既不列出 ([children]) 也不携带. [resolve] 把选择转为
 * 伴生包的文件清单: 不跟随符号链接并拒绝之, 格式不接受的路径 (每段超过 255 字节或全长超过 1024 字节, 含 FAT 不接受的字符, 见格式文档 2.3) 与
 * 只有大小写不同的第二个路径同样拒绝. 基于 [Node] 的纯 JVM 逻辑 (R9); [FileNode] 读取文件系统.
 */
object CompanionFileSelection {

    /** The automatic backups of the settings, never carried. zh-CN: 设置的自动备份目录, 从不携带. */
    const val SETTINGS_BACKUPS = "backups/settings"

    /**
     * At most this many files: `pack.json` takes about 150 - 200 bytes per file and at most 1 MiB (section 2.4).
     * zh-CN: 文件数上限: 每个文件在 `pack.json` 中约占 150 - 200 字节, 而 `pack.json` 至多 1 MiB (格式文档 2.4).
     */
    const val MAX_FILES = 4000

    /** Bytes of `pack.json` a file entry takes besides its path. zh-CN: 文件条目在 `pack.json` 中除路径外所占的字节数. */
    private const val ENTRY_OVERHEAD = 140L

    /** Room for the file entries in `pack.json`; the rest is left to the other parts. zh-CN: `pack.json` 中留给文件条目的空间. */
    const val MAX_LISTED_BYTES = 896L * 1024

    /** A file or folder. zh-CN: 一个文件或文件夹. */
    interface Node {
        val name: String
        val isDirectory: Boolean

        /** A symbolic link (not followed). zh-CN: 符号链接 (不跟随). */
        val isSymlink: Boolean

        /** Size in bytes of a file. zh-CN: 文件的字节数. */
        val length: Long

        /** The entries of a folder, null when it cannot be read. zh-CN: 文件夹中的条目, 不可读时为 null. */
        fun list(): List<Node>?

        /** The content of a file. zh-CN: 文件的内容. */
        @Throws(IOException::class)
        fun open(): InputStream
    }

    /**
     * [Node] of the file system. [isSymlink] compares the canonical path with the path under the canonical parent, so
     * it also works before API 26 (no `java.nio.file`).
     * zh-CN: 文件系统的 [Node]. [isSymlink] 比较规范路径与规范父目录下的路径, 因此在 API 26 之前 (没有 `java.nio.file`) 同样可用.
     */
    class FileNode(val file: File) : Node {
        override val name: String get() = file.name
        override val isDirectory: Boolean by lazy { !isSymlink && file.isDirectory }
        override val isSymlink: Boolean by lazy {
            runCatching {
                val parent = file.absoluteFile.parentFile?.canonicalFile ?: return@runCatching false
                val inParent = File(parent, file.name)
                inParent.canonicalPath != inParent.absolutePath
            }.getOrDefault(true)
        }
        override val length: Long get() = file.length()
        override fun list(): List<Node>? = file.listFiles()?.map { FileNode(it) }
        override fun open(): InputStream = FileInputStream(file)
        override fun toString(): String = file.path
    }

    /** The box of a row. zh-CN: 一行的勾选状态. */
    enum class Check { NONE, PARTIAL, ALL }

    /** Why a file is not carried. zh-CN: 文件不被携带的原因. */
    enum class Problem {
        /** A symbolic link. zh-CN: 符号链接. */
        SYMLINK,

        /** A segment longer than 255 bytes or a path longer than 1024 bytes. zh-CN: 某段超过 255 字节或全长超过 1024 字节. */
        TOO_LONG,

        /** A character the format does not take. zh-CN: 含格式不接受的字符. */
        BAD_NAME,

        /** Differs only in case from another file, or is a folder of another file. zh-CN: 与另一文件只有大小写不同, 或与之互为上级目录. */
        CONFLICT,

        /** A folder that cannot be read, or a ticked path that is gone. zh-CN: 不可读的文件夹, 或已不存在的勾选路径. */
        UNREADABLE,
    }

    data class Entry(val path: String, val sizeBytes: Long, val node: Node)

    data class Rejected(val path: String, val problem: Problem)

    /**
     * The files of a selection in pack order, the paths refused, and [overLimit] when the walk stopped because the files
     * exceed [MAX_FILES] or the room of `pack.json` ([MAX_LISTED_BYTES]).
     * zh-CN: 选择对应的文件 (按包内顺序), 被拒绝的路径, 以及文件数超过 [MAX_FILES] 或超出 `pack.json` 的空间 ([MAX_LISTED_BYTES]) 而停止遍历时的
     * [overLimit].
     */
    data class Result(val entries: List<Entry>, val rejected: List<Rejected>, val overLimit: Boolean) {
        val count: Int get() = entries.size
        val bytes: Long get() = entries.sumOf { it.sizeBytes }
        val paths: List<String> get() = entries.map { it.path }
    }

    /**
     * Whether [path] (relative, `/` separated) is never listed nor carried: under `backups/settings` (in any case, shared
     * storage ignores case) or with a segment starting with `.`.
     * zh-CN: [path] (相对路径, 以 `/` 分隔) 是否从不列出也不携带: 位于 `backups/settings` 之下 (不区分大小写, 共享存储不区分大小写), 或某一段以 `.` 开头.
     */
    @JvmStatic
    fun isExcluded(path: String): Boolean {
        val key = path.lowercase(Locale.ROOT)
        return key == SETTINGS_BACKUPS || key.startsWith("$SETTINGS_BACKUPS/") || path.split('/').any { it.startsWith(".") }
    }

    /** [parent] joined with [name]; [parent] is "" for the working directory. zh-CN: 拼接路径; 工作目录为 "". */
    @JvmStatic
    fun join(parent: String, name: String): String = if (parent.isEmpty()) name else "$parent/$name"

    /**
     * The listed entries of the folder [node] at [path]: excluded ones left out, folders first, then by name
     * (case-insensitive). Null when the folder cannot be read.
     * zh-CN: 位于 [path] 的文件夹 [node] 中列出的条目: 略去排除项, 文件夹在前, 再按名称排序 (不区分大小写). 文件夹不可读时为 null.
     */
    @JvmStatic
    fun children(node: Node, path: String): List<Node>? = node.list()
        ?.filterNot { isExcluded(join(path, it.name)) }
        ?.sortedWith(compareBy<Node> { !it.isDirectory }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.name })

    /** The node at [path] under [root] ("" is the root), null when it is not there. zh-CN: [root] 下 [path] 处的节点. */
    @JvmStatic
    fun find(root: Node, path: String): Node? {
        if (path.isEmpty()) return root
        var node = root
        for (segment in path.split('/')) {
            if (!node.isDirectory) return null
            node = node.list()?.firstOrNull { it.name == segment } ?: return null
        }
        return node
    }

    private fun isUnder(path: String, folder: String): Boolean = path.startsWith("$folder/")

    /** The box of [path] for [selection]. zh-CN: [path] 在 [selection] 下的勾选状态. */
    @JvmStatic
    fun check(selection: Collection<String>, path: String): Check = when {
        selection.any { it == path || isUnder(path, it) } -> Check.ALL
        selection.any { isUnder(it, path) } -> Check.PARTIAL
        else -> Check.NONE
    }

    /**
     * [selection] with [path] toggled: a row that is not fully ticked becomes ticked (replacing what was ticked under
     * it); a ticked row becomes unticked, and when it was ticked through a folder above it, the rest of that folder is
     * ticked instead (listed through [root], excluded entries left out).
     * zh-CN: 切换 [path] 之后的 [selection]: 未全部勾选的行变为勾选 (取代其下已勾选的项); 已勾选的行取消勾选, 若它是经上级文件夹勾选的, 则改为
     * 勾选该文件夹的其余内容 (经 [root] 列出, 略去排除项).
     */
    @JvmStatic
    fun toggle(root: Node, selection: List<String>, path: String): List<String> {
        if (check(selection, path) != Check.ALL) {
            return selection.filterNot { it == path || isUnder(it, path) } + path
        }
        if (path in selection) return selection - path
        val folder = selection.first { isUnder(path, it) }
        val result = (selection - folder).toMutableList()
        var dir = folder
        for (segment in path.removePrefix("$folder/").split('/')) {
            val next = join(dir, segment)
            val node = find(root, dir) ?: break
            children(node, dir).orEmpty().map { join(dir, it.name) }.filter { it != next }.forEach { result += it }
            dir = next
        }
        return result
    }

    /**
     * The files of [selection] under [root]: a ticked file itself, a ticked folder walked (folders first, then by
     * name), excluded entries skipped, symbolic links refused without being followed, paths the format does not take
     * refused, a second path equal to an earlier one ignoring case (or a folder of it) refused. Stops with
     * [Result.overLimit] past [maxFiles] files or [maxListedBytes] of `pack.json`.
     * zh-CN: [root] 下 [selection] 对应的文件: 勾选的文件即其本身, 勾选的文件夹逐层遍历 (文件夹在前, 再按名称), 跳过排除项, 拒绝符号链接且不跟随,
     * 拒绝格式不接受的路径, 拒绝与之前路径只有大小写不同 (或互为上级目录) 的路径. 超过 [maxFiles] 个文件或 `pack.json` 的 [maxListedBytes] 时停止
     * 并给出 [Result.overLimit].
     */
    @JvmStatic
    @JvmOverloads
    fun resolve(root: Node, selection: List<String>, maxFiles: Int = MAX_FILES, maxListedBytes: Long = MAX_LISTED_BYTES): Result {
        val entries = ArrayList<Entry>()
        val rejected = ArrayList<Rejected>()
        val fileKeys = HashSet<String>()
        val folderKeys = HashSet<String>()
        var listed = 0L
        var over = false

        fun accept(path: String, node: Node) {
            val problem = problemOf(path)
            if (problem != null) {
                rejected += Rejected(path, problem)
                return
            }
            val key = CompanionPack.pathKey(path)
            val folders = key.split('/').dropLast(1).runningReduce { a, b -> "$a/$b" }
            if (key in fileKeys || key in folderKeys || folders.any { it in fileKeys }) {
                rejected += Rejected(path, Problem.CONFLICT)
                return
            }
            val bytes = path.toByteArray(Charsets.UTF_8).size + ENTRY_OVERHEAD
            if (entries.size >= maxFiles || listed + bytes > maxListedBytes) {
                over = true
                return
            }
            listed += bytes
            fileKeys += key
            folderKeys += folders
            entries += Entry(path, node.length, node)
        }

        fun walk(path: String, node: Node) {
            if (over) return
            when {
                node.isSymlink -> rejected += Rejected(path, Problem.SYMLINK)
                node.isDirectory -> {
                    val children = children(node, path)
                    if (children == null) {
                        rejected += Rejected(path, Problem.UNREADABLE)
                        return
                    }
                    for (child in children) {
                        walk(join(path, child.name), child)
                        if (over) return
                    }
                }
                else -> accept(path, node)
            }
        }

        for (path in selection.distinct()) {
            if (over) break
            if (isExcluded(path)) continue
            val node = find(root, path)
            if (node == null) {
                rejected += Rejected(path, Problem.UNREADABLE)
                continue
            }
            walk(path, node)
        }
        return Result(entries, rejected, over)
    }

    /** Why the format does not take [path], or null. zh-CN: 格式不接受 [path] 的原因, 接受时为 null. */
    @JvmStatic
    fun problemOf(path: String): Problem? {
        if (CompanionPack.isFilePath(path)) return null
        val tooLong = path.toByteArray(Charsets.UTF_8).size > CompanionPack.MAX_PATH_BYTES ||
            path.split('/').any { it.toByteArray(Charsets.UTF_8).size > CompanionPack.MAX_SEGMENT_BYTES }
        return if (tooLong) Problem.TOO_LONG else Problem.BAD_NAME
    }
}
