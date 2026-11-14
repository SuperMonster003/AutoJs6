package org.autojs.autojs.runtime.api.xlsx

import android.content.Context
import android.os.Environment
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.CancellationException
import org.autojs.autojs.core.plugin.guide.MissingPluginGuide
import org.autojs.autojs.core.plugin.xlsx.XlsxError
import org.autojs.autojs.core.plugin.xlsx.XlsxErrorMapper
import org.autojs.autojs.core.plugin.xlsx.XlsxHandleRegistry
import org.autojs.autojs.core.plugin.xlsx.XlsxPluginException
import org.autojs.autojs.core.plugin.xlsx.XlsxPluginHost
import org.autojs.autojs6.R
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import java.io.Closeable
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The per-script state of the `xlsx` API (3-Tally Sheet roadmap P1.3, P1.4), shared by the Rhino module and the Node / Bun
 * bridge: the handle registry of the script (D22, closed with the script through `RuntimeResourceScope`), the staged outputs
 * not committed yet (discarded when the script stops, D47), path resolution and the localized hint of availability failures.
 * zh-CN: `xlsx` API 的每脚本状态 (3-Tally Sheet 路线图 P1.3, P1.4), 由 Rhino 模块与 Node / Bun 桥接共用: 脚本的句柄注册表 (D22, 经 `RuntimeResourceScope`
 * 随脚本关闭), 尚未提交的暂存输出 (脚本停止时丢弃, D47), 路径解析与可用性失败的本地化提示.
 */
internal class XlsxService(
    context: Context,
    private val pathResolver: (String) -> String,
    private val directory: () -> File = { File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), XlsxOutputPaths.DIRECTORY_NAME) },
) : Closeable {

    val appContext: Context = context.applicationContext

    val registry = XlsxHandleRegistry()

    private val staged: MutableSet<XlsxStagedOutput> = ConcurrentHashMap.newKeySet()
    private val closed = AtomicBoolean(false)

    val isClosed: Boolean get() = closed.get()

    /** Staged outputs not committed or discarded yet. zh-CN: 尚未提交或丢弃的暂存输出数. */
    val stagedCount: Int get() = staged.size

    /** A script path resolved against the script's working directory; absolute paths pass through. zh-CN: 相对脚本工作目录解析的脚本路径; 绝对路径原样通过. */
    fun resolvePath(path: String): String = pathResolver(path)

    /** The directory of default outputs (`/sdcard/Documents/3-Tally Sheet`). zh-CN: 默认输出目录 (`/sdcard/Documents/3-Tally Sheet`). */
    fun defaultDirectory(): File = directory()

    fun ensureOpen() {
        if (closed.get()) throw XlsxErrorMapper.failure(XlsxErrorCodes.SESSION_CLOSED, "the script is exiting")
    }

    /** Whether a compatible, enabled XLSX plugin answers right now; never throws. zh-CN: 当前是否有兼容且启用的 XLSX 插件应答; 从不抛出. */
    suspend fun isAvailable(): Boolean = try {
        MissingPluginGuide.quietly { XlsxPluginHost.getCapabilities(appContext) }
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        false
    }

    /**
     * Runs one script call: availability failures get the localized hint of the plugin center in front of the technical
     * message, every other failure passes unchanged.
     * zh-CN: 执行一次脚本调用: 可用性失败在技术信息前加上插件中心的本地化提示, 其他失败原样通过.
     */
    suspend fun <T> call(block: suspend () -> T): T {
        ensureOpen()
        return try {
            block()
        } catch (e: XlsxPluginException) {
            throw localized(e)
        }
    }

    /** The plugin-availability failures with the localized hint in front (script-facing). zh-CN: 带本地化提示前缀的插件可用性失败 (面向脚本). */
    fun localized(e: XlsxPluginException): XlsxPluginException {
        if (e.error.code !in AVAILABILITY_CODES) return e
        val hint = appContext.getString(R.string.error_xlsx_plugin_unavailable)
        if (e.error.message.startsWith(hint)) return e
        val error = e.error.copy(message = XlsxErrorMapper.truncate("$hint (${e.error.message})", XlsxContract.MAX_ERROR_MESSAGE_BYTES))
        // Keeps the rows a `Writer` call had sent (Q100 (a)). zh-CN: 保留 `Writer` 调用已发出的行数 (Q100 (a)).
        return if (e is XlsxRowsFailure) XlsxRowsFailure(error, e.acceptedRows, e) else XlsxPluginException(error, e)
    }

    /**
     * An existing regular file of the script: `FILE_NOT_FOUND` otherwise; `content://` is refused (appendix B).
     * zh-CN: 脚本给出的已有普通文件: 否则为 `FILE_NOT_FOUND`; 拒绝 `content://` (附录 B).
     */
    fun input(value: Any?, label: String): XlsxInput {
        val path = path(value, label)
        val file = File(path)
        if (!file.exists() || !file.isFile) throw XlsxErrorMapper.failure(XlsxErrorCodes.FILE_NOT_FOUND, "'$label' is not an existing file: $path")
        return XlsxInput(file)
    }

    /** A script path resolved against the working directory. zh-CN: 相对工作目录解析的脚本路径. */
    fun path(value: Any?, label: String): String {
        val text = XlsxValues.string(value, label)
        if (text.startsWith("content://", ignoreCase = true)) throw XlsxValues.invalid("'$label' must be a file path; content:// URIs are not accepted")
        return resolvePath(text)
    }

    /**
     * A target written through a temporary file next to it and moved into place only on success (D39: the source of an
     * operation may be its own target); tracked until committed or discarded.
     * zh-CN: 先写入同目录临时文件, 成功后才移动到位的目标 (D39: 操作的源可以就是其目标); 跟踪到提交或丢弃为止.
     */
    fun stage(target: File, label: String): XlsxStagedOutput {
        ensureOpen()
        if (target.isDirectory) throw XlsxValues.invalid("'$label' is a directory: ${target.path}")
        val parent = target.absoluteFile.parentFile ?: throw XlsxValues.invalid("'$label' has no parent directory: ${target.path}")
        if (!parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) {
            throw XlsxErrorMapper.failure(XlsxErrorCodes.IO_ERROR, "cannot create the directory ${parent.path}")
        }
        val output = XlsxStagedOutput(target.absoluteFile, File(parent, ".${target.name}.${System.nanoTime()}.tmp")) { staged.remove(it) }
        staged.add(output)
        if (closed.get()) {
            output.discard()
            ensureOpen()
        }
        return output
    }

    /** Releases every handle and discards every staged output; idempotent. zh-CN: 释放全部句柄并丢弃全部暂存输出; 可重复调用. */
    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        registry.closeAll()
        staged.toList().forEach { it.discard() }
    }

    companion object {
        val AVAILABILITY_CODES = setOf(XlsxErrorCodes.PLUGIN_UNAVAILABLE, XlsxErrorCodes.PLUGIN_DISABLED, XlsxErrorCodes.PLUGIN_INCOMPATIBLE)

        /** Maps a failure to open a local file onto the contract codes. zh-CN: 把打开本地文件的失败映射为契约错误码. */
        fun fileFailure(e: IOException, path: String): XlsxPluginException {
            val text = e.message.orEmpty()
            val code = when {
                text.contains("EACCES") || text.contains("Permission denied", ignoreCase = true) -> XlsxErrorCodes.STORAGE_PERMISSION_DENIED
                e is FileNotFoundException && text.contains("ENOENT") -> XlsxErrorCodes.FILE_NOT_FOUND
                else -> XlsxErrorCodes.IO_ERROR
            }
            return XlsxErrorMapper.failure(code, "$path: ${text.ifBlank { e.javaClass.simpleName }}", e)
        }
    }
}

/** A source file of the script. zh-CN: 脚本的源文件. */
internal class XlsxInput(val file: File) {

    val path: String get() = file.path

    val displayName: String get() = file.name

    /** A new read-only descriptor; the plugin call that receives it closes it. zh-CN: 新的只读描述符; 接收它的插件调用负责关闭. */
    fun descriptor(): ParcelFileDescriptor = try {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    } catch (e: IOException) {
        throw XlsxService.fileFailure(e, file.path)
    }
}

/**
 * One output written to [temp] and moved to [target] by [commit]; [discard] deletes the temporary file. Both are idempotent
 * and end the tracking.
 * zh-CN: 写入 [temp] 并由 [commit] 移动到 [target] 的一个输出; [discard] 删除临时文件. 两者都可重复调用并结束跟踪.
 */
internal class XlsxStagedOutput(val target: File, val temp: File, private val onEnded: (XlsxStagedOutput) -> Unit) {

    private val ended = AtomicBoolean(false)

    val isEnded: Boolean get() = ended.get()

    /** A new write-only descriptor of [temp] (created, truncated). zh-CN: [temp] 的新只写描述符 (创建并截断). */
    fun descriptor(): ParcelFileDescriptor = try {
        ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE)
    } catch (e: IOException) {
        throw XlsxService.fileFailure(e, temp.path)
    }

    /** Moves the finished output into place (copying when a rename is refused). zh-CN: 把完成的输出移动到位 (改名被拒时复制). */
    fun commit(): String {
        if (!ended.compareAndSet(false, true)) throw XlsxErrorMapper.failure(XlsxErrorCodes.SESSION_CLOSED, "the output ${target.path} was already discarded")
        try {
            if (!temp.renameTo(target)) {
                if (target.exists() && !target.delete()) throw IOException("cannot replace ${target.path}")
                if (!temp.renameTo(target)) {
                    temp.inputStream().use { input -> target.outputStream().use { input.copyTo(it) } }
                }
            }
            return target.path
        } catch (e: IOException) {
            throw XlsxService.fileFailure(e, target.path)
        } finally {
            temp.delete()
            onEnded(this)
        }
    }

    fun discard() {
        if (!ended.compareAndSet(false, true)) return
        temp.delete()
        onEnded(this)
    }
}

/** The error of [t] for scripts. zh-CN: [t] 面向脚本的错误. */
internal fun xlsxErrorOf(t: Throwable): XlsxError = (t as? XlsxPluginException)?.error ?: XlsxErrorMapper.fromThrowable(t, XlsxErrorMapper.Phase.CALL)
