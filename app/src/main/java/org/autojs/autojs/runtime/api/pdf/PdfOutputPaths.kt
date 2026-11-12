package org.autojs.autojs.runtime.api.pdf

import android.os.Environment
import android.os.ParcelFileDescriptor
import org.autojs.autojs.core.plugin.pdf.PdfErrorMapper
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Output path rules of the `pdf` script API (3-Paper PDF roadmap P1.3, D32): an omitted output of a convenience method
 * becomes `<Documents>/3-Paper PDF/<source>-<operation>-<yyyyMMdd-HHmmss>.<ext>` (`-1`, `-2`, ... when the name is
 * taken), directory outputs drop the extension, and the names of multi-file outputs come from a `namePattern` with
 * `{name}`, `{index}` and `{page}` (Q23). Every output is written to a hidden part file next to its final name and
 * renamed over it only after the plugin finished, so an output on the input's own path and a failed or cancelled write
 * never leave a partial file under the final name.
 *
 * zh-CN: `pdf` 脚本 API 的输出路径规则 (3-Paper PDF 路线图 P1.3, D32): 便捷方法省略的输出成为 `<Documents>/3-Paper PDF/<源名>-<操作>-<yyyyMMdd-HHmmss>.<扩展名>`
 * (重名时加 `-1`, `-2`, ...), 目录输出不带扩展名, 多文件输出的名称来自带 `{name}`, `{index}` 与 `{page}` 的 `namePattern` (Q23). 每个输出先写到最终名旁边的
 * 隐藏分段文件, 插件完成后才改名覆盖, 因此输出与输入同路径, 以及写入失败或被取消时, 最终名下都不会留下不完整的文件.
 */
object PdfOutputPaths {

    /** The folder of default outputs under the shared Documents folder. zh-CN: 共享 Documents 目录下默认输出的文件夹. */
    const val DIRECTORY_NAME = "3-Paper PDF"

    const val EXTENSION_PDF = "pdf"

    /** The default `namePattern` of `split` (`{index}` counts from 1). zh-CN: `split` 的默认 `namePattern` (`{index}` 从 1 计). */
    const val SPLIT_PATTERN = "{name}-{index}"

    /** The default `namePattern` of `extractImages` (`{index}` counts the images of a page from 1). zh-CN: `extractImages` 的默认 `namePattern` (`{index}` 从 1 计页内图片). */
    const val IMAGES_PATTERN = "{name}-p{page}-{index}"

    private const val PART_SUFFIX = ".part"
    private const val MAX_NAME_LENGTH = 120
    private val UNSAFE_NAME = Regex("[\\\\/:*?\"<>|\u0000-\u001f]")

    /** `/sdcard/Documents/3-Paper PDF`. zh-CN: `/sdcard/Documents/3-Paper PDF`. */
    fun defaultRoot(): File = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), DIRECTORY_NAME)

    /** The time stamp of default names. zh-CN: 默认名称的时间戳. */
    fun stamp(now: Date): String = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(now)

    /** The file name of [path] without its extension, safe as a name part; [fallback] when nothing is left. zh-CN: [path] 不带扩展名的文件名, 可安全用作名称片段; 为空时用 [fallback]. */
    fun sourceName(path: String?, fallback: String): String {
        val name = path?.substringAfterLast('/')?.substringAfterLast('\\')?.let { it.substringBeforeLast('.', it) }.orEmpty()
        return safeName(name).ifBlank { fallback }
    }

    /** The file extension of an image [format]: `jpg`, `png`, `webp`. zh-CN: 图片格式 [format] 的扩展名: `jpg`, `png`, `webp`. */
    fun extensionOf(format: String): String = if (format == PdfContract.FORMAT_JPEG) "jpg" else format

    /**
     * The default output in [root] for [operation] of [source]: a file with [extension], or a directory when [extension]
     * is null; [exists] decides whether a candidate is taken.
     * zh-CN: [root] 中 [source] 的 [operation] 的默认输出: 带 [extension] 的文件, [extension] 为 null 时为目录; [exists] 判断候选名是否已占用.
     */
    fun defaultOutput(root: File, source: String, operation: String, extension: String?, now: Date, exists: (File) -> Boolean = File::exists): File {
        val base = "$source-$operation-${stamp(now)}"
        var suffix = 0
        while (true) {
            val name = if (suffix == 0) base else "$base-$suffix"
            val candidate = File(root, if (extension == null) name else "$name.$extension")
            if (!exists(candidate)) return candidate
            suffix += 1
        }
    }

    /**
     * The file names [pattern] gives the entries of a multi-file output, each with [extension] added unless it already
     * ends with it; duplicates fail with `INVALID_ARGUMENT`.
     * zh-CN: [pattern] 为多文件输出的各条目给出的文件名, 未以 [extension] 结尾时补上; 重名以 `INVALID_ARGUMENT` 失败.
     */
    fun names(pattern: String, name: String, entries: List<Pair<Int, Int?>>, extensions: List<String>): List<String> {
        val seen = HashSet<String>()
        return entries.mapIndexed { position, (index, page) ->
            var expanded = pattern.replace("{name}", name).replace("{index}", index.toString()).replace("{page}", page?.toString() ?: "")
            expanded = safeName(expanded)
            val extension = extensions[position]
            if (!expanded.endsWith(".$extension", ignoreCase = true)) expanded = "$expanded.$extension"
            if (!seen.add(expanded.lowercase(Locale.ROOT))) {
                throw PdfErrorMapper.failure(PdfErrorCodes.INVALID_ARGUMENT, "namePattern '$pattern' gives the file name '$expanded' twice; add {index} or {page}")
            }
            expanded
        }
    }

    /** The hidden part file next to [target]. zh-CN: [target] 旁边的隐藏分段文件. */
    fun partFileOf(target: File, token: String = UUID.randomUUID().toString().take(8)): File =
        File(target.absoluteFile.parentFile, ".${target.name}.$token$PART_SUFFIX")

    /** Whether [file] is a part file of this class (left behind only by a crash). zh-CN: [file] 是否是本类的分段文件 (只有崩溃才会遗留). */
    fun isPartFile(file: File) = file.name.startsWith(".") && file.name.endsWith(PART_SUFFIX)

    private fun safeName(name: String) = name.replace(UNSAFE_NAME, "_").trim().take(MAX_NAME_LENGTH)
}

/**
 * One output file of a plugin call: [open] creates the parent directories and the empty part file and opens it for
 * writing; [commit] renames it over [target]; [abort] deletes it. A [target] that is a directory fails with
 * `INVALID_ARGUMENT` before anything is written.
 * A host that may not write there fails with `IO_ERROR` (`STORAGE_PERMISSION_DENIED` belongs to the plugin's own
 * screens, appendix C.3).
 * zh-CN: 插件调用的一个输出文件: [open] 创建父目录与空的分段文件并以写方式打开; [commit] 把它改名覆盖 [target]; [abort] 删除它. [target] 是目录时在写入前以
 * `INVALID_ARGUMENT` 失败. 宿主无权写入时以 `IO_ERROR` 失败 (`STORAGE_PERMISSION_DENIED` 只属于插件自己的界面, 附录 C.3).
 */
class PdfOutputFile(val target: File) {

    val part: File = PdfOutputPaths.partFileOf(target)

    @Volatile
    private var ended = false

    fun open(): ParcelFileDescriptor {
        if (target.isDirectory) throw PdfErrorMapper.failure(PdfErrorCodes.INVALID_ARGUMENT, "the output '${target.path}' is a directory")
        val parent = target.absoluteFile.parentFile
        if (parent != null && !parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) {
            throw PdfErrorMapper.failure(PdfErrorCodes.IO_ERROR, "AutoJs6 cannot create the folder '${parent.path}'; check its storage access")
        }
        return try {
            ParcelFileDescriptor.open(part, ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE)
        } catch (e: FileNotFoundException) {
            throw PdfErrorMapper.failure(PdfErrorCodes.IO_ERROR, "AutoJs6 cannot write '${target.path}'; check its storage access (${e.message.orEmpty()})", e)
        } catch (e: SecurityException) {
            throw PdfErrorMapper.failure(PdfErrorCodes.IO_ERROR, "AutoJs6 cannot write '${target.path}'; check its storage access (${e.message.orEmpty()})", e)
        }
    }

    /** Moves the finished part file to [target], replacing an existing file (the input itself included). zh-CN: 把完成的分段文件移到 [target], 覆盖已有文件 (包括输入本身). */
    fun commit(): File {
        ended = true
        if (!part.renameTo(target)) {
            if (target.exists() && !target.delete() || !part.renameTo(target)) {
                part.delete()
                throw PdfErrorMapper.failure(PdfErrorCodes.IO_ERROR, "cannot move the output to '${target.path}'", IOException(part.path))
            }
        }
        return target
    }

    fun abort() {
        ended = true
        part.delete()
    }

    val isEnded: Boolean get() = ended
}
