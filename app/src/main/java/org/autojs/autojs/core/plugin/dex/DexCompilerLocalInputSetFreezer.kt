package org.autojs.autojs.core.plugin.dex

import android.os.Looper
import android.system.Os
import org.autojs.autojs.app.GlobalAppContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.ArrayList
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Freezes the inputs of `runtime.loadJarWithClasspath(jar, ...classpath)` for the local D8 when no DEX compiler provider is
 * registered, as in a packaged application (docs/inrt-slim/ROADMAP.md P6.13, D39). It keeps what the provider client did
 * before it moved to the app flavor: the program and the ordered classpath are copied once into private read-only files
 * under the same directory, within the same limits as the provider protocol, and D8 compiles exactly those copies, keyed by
 * the same input-set fingerprint, so the cached local outputs stay valid. A test of the app flavor checks the limits and the
 * fingerprint against the provider contract.
 *
 * zh-CN: 没有注册 DEX 编译器 provider 时 (例如打包应用), 为本地 D8 冻结 `runtime.loadJarWithClasspath(jar, ...classpath)` 的输入
 * (docs/inrt-slim/ROADMAP.md P6.13, D39). 保持 provider 客户端移到 app 风味之前的做法: 程序与有序 classpath 各复制一次到同一目录下的私有
 * 只读文件, 上限与 provider 协议相同, D8 只编译这些副本, 缓存键用同一种输入集指纹, 因此已缓存的本地产物依然有效. app 风味的测试按 provider
 * 契约核对这些上限与指纹.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
internal object DexCompilerLocalInputSetFreezer {

    /** The private directory, shared with the provider client of the app flavor. zh-CN: 私有目录, 与 app 风味的 provider 客户端共用. */
    const val DIRECTORY_NAME = "dex-compiler-experimental"

    const val MAX_COMPRESSED_PROGRAM_BYTES = 128L * 1024L * 1024L
    const val MAX_CLASSPATH_JARS = 32
    const val MAX_COMPRESSED_CLASSPATH_JAR_BYTES = 64L * 1024L * 1024L
    const val MAX_TOTAL_COMPRESSED_CLASSPATH_BYTES = 128L * 1024L * 1024L

    private const val ROLE_PROGRAM = 1
    private const val ROLE_CLASSPATH = 2
    private const val READ_ONLY_MODE = 0x100
    private const val OWNER_READ_WRITE_MODE = 0x180
    private val FINGERPRINT_DOMAIN = "AutoJs6:DexCompilerInputSetFingerprint:v1\u0000".toByteArray(Charsets.UTF_8)
    private val LEFTOVER_INPUT = Regex("input-[0-9a-fA-F-]{36}\\.jar")

    private val leftoversRemoved = AtomicBoolean(false)

    /** One frozen input in the order of the fingerprint. zh-CN: 指纹顺序中的一个已冻结输入. */
    class Identity(val program: Boolean, val ordinal: Int, val sizeBytes: Long, val sha256: String)

    /**
     * Freezes [jar] and [orderedClasspath] and decides to compile them with the local D8; the inputs of a cancelled call are
     * removed. zh-CN: 冻结 [jar] 与 [orderedClasspath] 并决定用本地 D8 编译; 被取消的调用会删除其输入.
     */
    fun decide(jar: File, orderedClasspath: List<File>): DexCompilerRuntimeDecision {
        require(orderedClasspath.isNotEmpty()) { "Ordered classpath must not be empty" }
        require(orderedClasspath.size <= MAX_CLASSPATH_JARS) { "Ordered classpath exceeds the protocol JAR-count limit" }
        if (Thread.currentThread().isInterrupted) return DexCompilerRuntimeDecision.Cancelled
        val retained = try {
            freeze(rootDirectory(), jar, orderedClasspath) { Thread.currentThread().isInterrupted }
        } catch (_: DexCompilerStreamCancelledException) {
            return DexCompilerRuntimeDecision.Cancelled
        } catch (fatal: VirtualMachineError) {
            throw fatal
        } catch (error: Exception) {
            throw IOException("DEX compiler input set could not be frozen", error)
        }
        if (Thread.currentThread().isInterrupted) {
            retained.close()
            return DexCompilerRuntimeDecision.Cancelled
        }
        val reason = if (Looper.myLooper() == Looper.getMainLooper()) {
            DexCompilerLocalReason.MAIN_THREAD
        } else {
            DexCompilerLocalReason.OPT_IN_DISABLED
        }
        return DexCompilerRuntimeDecision.UseLocal(reason, retained)
    }

    /**
     * The input-set fingerprint of [identities] (program first), the same as the provider contract computes.
     * zh-CN: [identities] (程序在前) 的输入集指纹, 与 provider 契约的计算结果相同.
     */
    fun inputSetSha256(identities: List<Identity>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(FINGERPRINT_DOMAIN)
        digest.update(intBytes(identities.size))
        identities.forEach { identity ->
            require(identity.sha256.length == 64 && identity.sha256.all { it in '0'..'9' || it in 'a'..'f' })
            digest.update(intBytes(if (identity.program) ROLE_PROGRAM else ROLE_CLASSPATH))
            digest.update(intBytes(identity.ordinal))
            digest.update(ByteBuffer.allocate(Long.SIZE_BYTES).order(ByteOrder.BIG_ENDIAN).putLong(identity.sizeBytes).array())
            digest.update(ByteArray(32) { index -> identity.sha256.substring(index * 2, index * 2 + 2).toInt(16).toByte() })
        }
        return digest.digest().toHex()
    }

    private fun rootDirectory(): File {
        val root = File(GlobalAppContext.get().noBackupFilesDir, DIRECTORY_NAME)
        if (!root.exists() && !root.mkdirs()) throw IOException("Unable to create the DEX compiler input directory")
        require(root.isDirectory)
        val canonical = root.canonicalFile
        if (leftoversRemoved.compareAndSet(false, true)) {
            canonical.listFiles().orEmpty().filter { it.isFile && LEFTOVER_INPUT.matches(it.name) }.forEach(File::delete)
        }
        return canonical
    }

    private fun freeze(root: File, jar: File, classpath: List<File>, isCancelled: () -> Boolean): DexCompilerRetainedInput {
        val frozen = ArrayList<Snapshot>(classpath.size + 1)
        try {
            frozen += copy(root, jar, MAX_COMPRESSED_PROGRAM_BYTES, "Program", isCancelled)
            var classpathBytes = 0L
            classpath.forEachIndexed { index, file ->
                val snapshot = copy(root, file, MAX_COMPRESSED_CLASSPATH_JAR_BYTES, "Classpath JAR $index", isCancelled)
                frozen += snapshot
                classpathBytes = Math.addExact(classpathBytes, snapshot.sizeBytes)
                require(classpathBytes <= MAX_TOTAL_COMPRESSED_CLASSPATH_BYTES) { "Ordered classpath exceeds the aggregate protocol limit" }
            }
            val identities = frozen.mapIndexed { index, snapshot ->
                Identity(program = index == 0, ordinal = if (index == 0) 0 else index - 1, sizeBytes = snapshot.sizeBytes, sha256 = snapshot.sha256)
            }
            return RetainedInputSet(frozen[0], frozen.drop(1), inputSetSha256(identities))
        } catch (error: Throwable) {
            frozen.asReversed().forEach(Snapshot::release)
            throw error
        }
    }

    private fun copy(root: File, source: File, maximumBytes: Long, label: String, isCancelled: () -> Boolean): Snapshot {
        if (isCancelled()) throw DexCompilerStreamCancelledException()
        val file = File(root, "input-${UUID.randomUUID()}.jar").canonicalFile
        require(file.parentFile == root) { "DEX compiler input escaped its private directory" }
        try {
            if (!file.createNewFile()) throw IOException("Unable to reserve a DEX compiler input file")
            Os.chmod(file.absolutePath, OWNER_READ_WRITE_MODE)
            val digest = MessageDigest.getInstance("SHA-256")
            val sizeBytes = FileInputStream(source).use { input ->
                FileOutputStream(file).use { output ->
                    val size = copyBounded(input, maximumBytes, isCancelled) { buffer, count ->
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                    }
                    output.fd.sync()
                    size
                }
            }
            if (sizeBytes <= 0L) throw IllegalArgumentException("$label snapshot is empty")
            Os.chmod(file.absolutePath, READ_ONLY_MODE)
            return Snapshot(file, sizeBytes, digest.digest().toHex())
        } catch (error: Throwable) {
            file.delete()
            throw error
        }
    }

    /** Copies at most [maximumBytes]; one more byte proves the overflow and is never written. zh-CN: 最多复制 [maximumBytes]; 多读一个字节用于判定超限, 不会写出. */
    private fun copyBounded(input: InputStream, maximumBytes: Long, isCancelled: () -> Boolean, write: (ByteArray, Int) -> Unit): Long {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (true) {
            if (isCancelled()) throw DexCompilerStreamCancelledException()
            val remaining = maximumBytes - total
            val requested = if (remaining >= buffer.size) buffer.size else (remaining + 1L).toInt()
            val count = input.read(buffer, 0, requested)
            if (count < 0) break
            if (count == 0) continue
            val accepted = minOf(count.toLong(), remaining).toInt()
            if (accepted > 0) {
                if (isCancelled()) throw DexCompilerStreamCancelledException()
                write(buffer, accepted)
                total = Math.addExact(total, accepted.toLong())
            }
            if (accepted != count) throw IllegalArgumentException("DEX compiler stream exceeds its $maximumBytes byte limit")
        }
        if (isCancelled()) throw DexCompilerStreamCancelledException()
        return total
    }

    private fun intBytes(value: Int): ByteArray = ByteBuffer.allocate(Int.SIZE_BYTES).order(ByteOrder.BIG_ENDIAN).putInt(value).array()

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun sha256(file: File, isCancelled: () -> Boolean): String = FileInputStream(file).use { input ->
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            if (isCancelled()) throw DexCompilerStreamCancelledException()
            val count = input.read(buffer)
            if (count < 0) break
            if (count > 0) digest.update(buffer, 0, count)
        }
        digest.digest().toHex()
    }

    /** A private read-only copy, deleted when the last holder releases it. zh-CN: 私有只读副本, 最后一个持有者释放时删除. */
    private class Snapshot(val file: File, val sizeBytes: Long, val sha256: String) {
        private val references = AtomicInteger(1)

        fun resolve(isCancelled: () -> Boolean): File? {
            if (isCancelled()) throw DexCompilerStreamCancelledException()
            if (references.get() <= 0 || !file.isFile || file.length() != sizeBytes) return null
            return file.takeIf { sha256(it, isCancelled) == sha256 }
        }

        fun release() {
            val remaining = references.decrementAndGet()
            check(remaining >= 0) { "DEX compiler input was released more than once" }
            if (remaining == 0) file.delete()
        }
    }

    private class RetainedInputSet(
        private val program: Snapshot,
        private val classpath: List<Snapshot>,
        override val inputSetSha256: String,
    ) : DexCompilerRetainedInput {
        private val closed = AtomicBoolean(false)

        override val sizeBytes: Long
            get() = program.sizeBytes

        override val sha256: String
            get() = program.sha256

        override fun resolve(): File? = if (closed.get()) null else program.resolve { false }

        override fun resolveInputSet(isCancelled: () -> Boolean): DexCompilerResolvedInputSet? {
            if (closed.get()) return null
            if (isCancelled()) throw DexCompilerStreamCancelledException()
            val resolvedProgram = program.resolve(isCancelled) ?: return null
            val resolvedClasspath = ArrayList<File>(classpath.size)
            classpath.forEach { item -> resolvedClasspath += item.resolve(isCancelled) ?: return null }
            return DexCompilerResolvedInputSet(resolvedProgram, resolvedClasspath)
        }

        override fun close() {
            if (closed.compareAndSet(false, true)) {
                classpath.asReversed().forEach(Snapshot::release)
                program.release()
            }
        }
    }

}
