package org.autojs.autojs.core.plugin.xlsx

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SharedMemory
import android.system.OsConstants
import androidx.annotation.RequiresApi
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

/**
 * Binds the row chunks of [RowTransport] to their Android carriers (3-Tally Sheet roadmap P1.2, D31): an
 * [SharedMemory] region under `chunkMemory` on API 27+ when the plugin advertises `xlsxSharedMemory`, otherwise an unlinked
 * temporary file of [chunkDir] (the `readRows` fallback output and the input of `writeRows` / `addRows` / viewer `update`)
 * or the `chunkFd` of a streamed chunk. Every carrier the host receives is closed after decoding or when the chunk is
 * dropped, and every carrier it creates is closed after the call returned.
 * zh-CN: 把 [RowTransport] 的行块对接到 Android 载体 (3-Tally Sheet 路线图 P1.2, D31): API 27+ 且插件声明 `xlsxSharedMemory` 时用 `chunkMemory` 下的
 * [SharedMemory] 区域, 否则用 [chunkDir] 中已解除链接的临时文件 (`readRows` 的回落输出, `writeRows` / `addRows` / 查看器 `update` 的输入), 或流式行块的
 * `chunkFd`. 宿主收到的每个载体在解码后或行块被丢弃时关闭, 宿主创建的每个载体在调用返回后关闭.
 */
class RowChunkCarrier(private val chunkDir: File) {

    /**
     * Whether chunks with [peer] travel through shared memory.
     * zh-CN: 与 [peer] 之间的行块是否经共享内存传递.
     */
    fun useSharedMemory(peer: XlsxPeer): Boolean = peer.sharedMemory && sharedMemoryAvailable

    /**
     * Prepares [chunk] for a write call: stamps `chunkIndex`, `rowCount` and `chunkBytes` (plus `rowStart` when given)
     * into [request] and puts the chunk under `chunkMemory` or into a read-only descriptor the call passes as its input.
     * zh-CN: 为写入调用准备 [chunk]: 把 `chunkIndex`, `rowCount`, `chunkBytes` (给出时还有 `rowStart`) 写进 [request], 并把行块放到 `chunkMemory`
     * 下, 或放进调用作为输入传递的只读描述符.
     */
    fun outgoing(chunk: RowChunk, request: Bundle, shared: Boolean, rowStart: Int? = null): OutgoingChunk {
        if (chunk.bytes.size > XlsxContract.MAX_CHUNK_BYTES) {
            throw XlsxErrorMapper.failure(XlsxErrorCodes.LIMIT_EXCEEDED, "a row chunk of ${chunk.bytes.size} bytes is above the ${XlsxContract.MAX_CHUNK_BYTES} bytes ceiling")
        }
        request.putInt(XlsxContract.KEY_CHUNK_INDEX, chunk.index)
        request.putInt(XlsxContract.KEY_ROW_COUNT, chunk.rowCount)
        request.putInt(XlsxContract.KEY_CHUNK_BYTES, chunk.bytes.size)
        rowStart?.let { request.putInt(XlsxContract.KEY_ROW_START, it) }
        if (shared && sharedMemoryAvailable) {
            val memory = writeSharedMemory(chunk.bytes)
            request.putParcelable(XlsxContract.KEY_CHUNK_MEMORY, memory)
            return OutgoingChunk(null, memory)
        }
        return OutgoingChunk(writeTemporary(chunk.bytes), null)
    }

    /**
     * A writable unlinked temporary file for the fallback output of one `readRows` call.
     * zh-CN: 一次 `readRows` 调用回落输出所用的可写, 已解除链接的临时文件.
     */
    fun fallbackOutput(): ParcelFileDescriptor = io("create the row chunk file") {
        val file = newTemporaryFile()
        try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_WRITE)
        } finally {
            file.delete()
        }
    }

    /**
     * The rows of a `readRows` answer: from `chunkMemory` when the plugin answered through shared memory, else from
     * [fallback]. The caller still closes [fallback].
     * zh-CN: `readRows` 应答中的行: 插件经共享内存应答时取自 `chunkMemory`, 否则取自 [fallback]. [fallback] 仍由调用方关闭.
     */
    fun readAnswer(answer: Bundle, fallback: ParcelFileDescriptor, factory: RowValueFactory): DecodedRows {
        val memory = sharedMemoryOf(answer)
        return if (memory != null) {
            decodeChecked(answer) { bytes -> decodeSharedMemory(memory, bytes, factory) }
        } else {
            decodeChecked(answer) { bytes -> decodeDescriptor(fallback, bytes, factory) }
        }
    }

    /**
     * The rows of a streamed chunk bundle (`chunkMemory` or `chunkFd`); the carriers are closed afterwards.
     * zh-CN: 流式行块 Bundle (`chunkMemory` 或 `chunkFd`) 中的行; 之后关闭载体.
     */
    fun readIncoming(chunk: Bundle, factory: RowValueFactory): DecodedRows = try {
        val memory = sharedMemoryOf(chunk)
        if (memory != null) {
            decodeChecked(chunk) { bytes -> decodeSharedMemory(memory, bytes, factory) }
        } else {
            val descriptor = descriptorOf(chunk)
                ?: throw XlsxErrorMapper.failure(XlsxErrorCodes.INTERNAL, "the row chunk carries neither ${XlsxContract.KEY_CHUNK_MEMORY} nor ${XlsxContract.KEY_CHUNK_FD}")
            decodeChecked(chunk) { bytes -> decodeDescriptor(descriptor, bytes, factory) }
        }
    } finally {
        release(chunk)
    }

    private inline fun decodeChecked(meta: Bundle, decode: (Int) -> DecodedRows): DecodedRows {
        val bytes = meta.getInt(XlsxContract.KEY_CHUNK_BYTES, -1)
        val decoded = decode(bytes)
        if (meta.containsKey(XlsxContract.KEY_ROW_COUNT)) {
            val declared = meta.getInt(XlsxContract.KEY_ROW_COUNT)
            if (declared != decoded.rowCount) {
                throw XlsxErrorMapper.failure(XlsxErrorCodes.INTERNAL, "the row chunk declares $declared rows but carries ${decoded.rowCount}")
            }
        }
        return decoded
    }

    private fun decodeDescriptor(descriptor: ParcelFileDescriptor, chunkBytes: Int, factory: RowValueFactory): DecodedRows {
        RowTransport.requireChunkBytes(chunkBytes)
        // The stream shares the descriptor; positional reads leave its offset alone, and the caller closes it.
        // zh-CN: 流与描述符共享; 定位读取不改变其偏移, 由调用方关闭.
        val channel = FileInputStream(descriptor.fileDescriptor).channel
        return RowTransport.decode(channel, chunkBytes, factory)
    }

    private fun writeTemporary(bytes: ByteArray): ParcelFileDescriptor = io("write the row chunk file") {
        val file = newTemporaryFile()
        try {
            FileOutputStream(file).use { output -> RowTransport.write(output.channel, bytes) }
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        } finally {
            file.delete()
        }
    }

    private fun newTemporaryFile(): File {
        if (!chunkDir.isDirectory && !chunkDir.mkdirs() && !chunkDir.isDirectory) throw IOException("cannot create $chunkDir")
        return File.createTempFile("chunk-", ".json", chunkDir)
    }

    private inline fun <T> io(action: String, block: () -> T): T = try {
        block()
    } catch (e: XlsxPluginException) {
        throw e
    } catch (e: IOException) {
        throw XlsxErrorMapper.failure(XlsxErrorCodes.IO_ERROR, "cannot $action: ${e.message}", e)
    }

    /**
     * The carrier a write call created; [descriptor] is its input (null with shared memory). Close it after the call.
     * zh-CN: 写入调用创建的载体; [descriptor] 是调用的输入 (共享内存时为 null). 调用返回后关闭.
     */
    class OutgoingChunk internal constructor(val descriptor: ParcelFileDescriptor?, private val memory: Closeable?) : Closeable {
        override fun close() {
            runCatching { descriptor?.close() }
            runCatching { memory?.close() }
        }
    }

    companion object {

        /** Directory of the temporary chunk files. zh-CN: 临时行块文件所在目录. */
        const val CHUNK_DIR_NAME = "xlsx-chunks"

        val sharedMemoryAvailable: Boolean
            get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1

        fun of(context: Context): RowChunkCarrier = RowChunkCarrier(File(context.applicationContext.cacheDir, CHUNK_DIR_NAME))

        /**
         * Closes the carriers of a chunk bundle the host received and will not decode.
         * zh-CN: 关闭宿主收到但不再解码的行块 Bundle 中的载体.
         */
        fun release(chunk: Bundle?) {
            if (chunk == null) return
            runCatching { descriptorOf(chunk)?.close() }
            if (sharedMemoryAvailable) runCatching { (sharedMemoryOf(chunk) as Closeable?)?.close() }
        }

        @Suppress("DEPRECATION")
        private fun descriptorOf(bundle: Bundle): ParcelFileDescriptor? =
            runCatching { bundle.getParcelable<ParcelFileDescriptor>(XlsxContract.KEY_CHUNK_FD) }.getOrNull()

        @Suppress("DEPRECATION")
        private fun sharedMemoryOf(bundle: Bundle): Any? {
            if (!sharedMemoryAvailable) return null
            return runCatching { bundle.getParcelable<android.os.Parcelable>(XlsxContract.KEY_CHUNK_MEMORY) }.getOrNull()
                ?.takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && it is SharedMemory }
        }

        @RequiresApi(Build.VERSION_CODES.O_MR1)
        private fun writeSharedMemory(bytes: ByteArray): SharedMemory {
            val memory = try {
                SharedMemory.create("xlsx-chunk", maxOf(bytes.size, 1))
            } catch (e: Exception) {
                throw XlsxErrorMapper.failure(XlsxErrorCodes.IO_ERROR, "cannot create shared memory for the row chunk: ${e.message}", e)
            }
            try {
                val buffer = memory.mapReadWrite()
                try {
                    RowTransport.write(buffer, bytes)
                } finally {
                    SharedMemory.unmap(buffer)
                }
                memory.setProtect(OsConstants.PROT_READ)
                return memory
            } catch (t: Throwable) {
                memory.close()
                throw t as? XlsxPluginException ?: XlsxErrorMapper.failure(XlsxErrorCodes.IO_ERROR, "cannot fill the row chunk memory: ${t.message}", t)
            }
        }

        private fun decodeSharedMemory(memory: Any, chunkBytes: Int, factory: RowValueFactory): DecodedRows {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
                throw XlsxErrorMapper.failure(XlsxErrorCodes.INTERNAL, "shared memory row chunks need API 27")
            }
            return decodeSharedMemory27(memory as SharedMemory, chunkBytes, factory)
        }

        @RequiresApi(Build.VERSION_CODES.O_MR1)
        private fun decodeSharedMemory27(memory: SharedMemory, chunkBytes: Int, factory: RowValueFactory): DecodedRows {
            RowTransport.requireChunkBytes(chunkBytes)
            try {
                val buffer = try {
                    memory.mapReadOnly()
                } catch (e: Exception) {
                    throw XlsxErrorMapper.failure(XlsxErrorCodes.IO_ERROR, "cannot map the row chunk memory: ${e.message}", e)
                }
                try {
                    return RowTransport.decode(buffer, chunkBytes, factory)
                } finally {
                    SharedMemory.unmap(buffer)
                }
            } finally {
                memory.close()
            }
        }
    }
}
