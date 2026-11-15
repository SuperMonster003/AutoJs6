package org.autojs.autojs.ui.companion.apply

import org.autojs.autojs.core.companion.CompanionPack
import java.io.File
import java.io.IOException
import java.util.Locale

/**
 * Finds companion packs in the agreed folders for the first launch (docs/companion/ROADMAP.md T12, D8): each folder
 * is listed without descending into subfolders, a file counts by its suffix `.aj6pack` alone (any case; the content
 * is read only when the user opens it), the same file reached through two folders counts once (the working directory
 * may be the storage root or the download folder), and only the [MAX_RESULTS] newest by modification time are kept;
 * of those, the files the user already dismissed ([Found.key]: path, size and modification time) are left out, so a
 * pack prompted once is not prompted again, while a replaced file with the same name is. Pure JVM.
 *
 * zh-CN: 首次启动时在约定目录中查找伴生包 (ROADMAP T12, D8): 每个目录只列出本层, 不进入子目录; 只按后缀 `.aj6pack` 判断 (不分大小写;
 * 用户打开时才读取内容); 经两个目录到达的同一文件只算一次 (工作目录可能就是存储根目录或下载目录); 按修改时间只保留最新的
 * [MAX_RESULTS] 个, 其中用户已关掉的文件 ([Found.key]: 路径, 大小与修改时间) 不再列出. 因此提示过一次的伴生包不会再次提示,
 * 但同名的新文件会. 纯 JVM.
 */
object CompanionPackScanner {

    /** At most this many packs are kept, the newest first (T12). zh-CN: 至多保留的个数, 最新的在前 (T12). */
    const val MAX_RESULTS = 5

    /** The suffix of a pack with its dot, compared ignoring case. zh-CN: 带点的后缀, 比较时不分大小写. */
    private val SUFFIX = ".${CompanionPack.EXTENSION}".lowercase(Locale.ROOT)

    /**
     * A file found in [folder] (the folder as passed to [scan], to tell where it is).
     * zh-CN: 在 [folder] 中找到的文件 ([scan] 收到的目录, 用于说明位置).
     */
    data class Found(val path: String, val sizeBytes: Long, val lastModified: Long, val folder: String) {

        val name: String
            get() = path.substringAfterLast('/').substringAfterLast(File.separatorChar)

        /** What a dismissal remembers: a changed size or time makes it another file. zh-CN: 关掉时记住的键, 大小或时间变化即视为另一个文件. */
        val key: String
            get() = keyOf(path, sizeBytes, lastModified)
    }

    @JvmStatic
    fun keyOf(path: String, sizeBytes: Long, lastModified: Long): String = "$path|$sizeBytes|$lastModified"

    /** Whether [name] has the suffix of a pack. zh-CN: [name] 是否带伴生包后缀. */
    @JvmStatic
    fun hasPackSuffix(name: String): Boolean = name.length > SUFFIX.length && name.lowercase(Locale.ROOT).endsWith(SUFFIX)

    /**
     * The packs directly in [folders] (missing or unreadable folders give none), the newest [limit] of them in order
     * of modification time (newest first, then by path), without those whose [Found.key] is in [dismissed].
     * zh-CN: [folders] 本层中的伴生包 (不存在或不可读的目录没有结果), 按修改时间取最新的 [limit] 个 (最新在前, 时间相同按路径),
     * 再去掉 [Found.key] 在 [dismissed] 中的文件.
     */
    @JvmStatic
    @JvmOverloads
    fun scan(folders: List<File>, dismissed: Set<String> = emptySet(), limit: Int = MAX_RESULTS): List<Found> {
        val byPath = LinkedHashMap<String, Found>()
        folders.forEach { folder ->
            val children = try {
                folder.listFiles()
            } catch (_: SecurityException) {
                null
            } ?: return@forEach
            children.forEach { file ->
                if (!hasPackSuffix(file.name) || !file.isFile) return@forEach
                val path = canonical(file)
                if (path !in byPath) byPath[path] = Found(path, file.length(), file.lastModified(), folder.path)
            }
        }
        return byPath.values
            .sortedWith(compareByDescending<Found> { it.lastModified }.thenBy { it.path })
            .take(limit)
            .filter { it.key !in dismissed }
    }

    private fun canonical(file: File): String = try {
        file.canonicalPath
    } catch (_: IOException) {
        file.absolutePath
    }
}
