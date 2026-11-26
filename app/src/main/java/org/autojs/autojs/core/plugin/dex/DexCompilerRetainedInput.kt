package org.autojs.autojs.core.plugin.dex

import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.util.ArrayList
import java.util.Collections

// Stays in the main source set: the local D8 route of runtime.loadJar uses it in packaged apps too, while the DEX
// compiler provider client moves to the app flavor (docs/inrt-slim/ROADMAP.md P6.13, D39).
// zh-CN: 留在 main 源集: 打包应用里 runtime.loadJar 的本地 D8 路线也用到它, DEX 编译器 provider 客户端则移到 app 风味
// (docs/inrt-slim/ROADMAP.md P6.13, D39).

internal interface DexCompilerRetainedInput : Closeable {
    val sizeBytes: Long
    val sha256: String

    /** Present only for an ordered V1.1 input set. */
    val inputSetSha256: String?
        get() = null

    /** Resolves only this still-live host-private snapshot, after size and digest revalidation. */
    fun resolve(): File?

    /** Resolves the exact frozen program/classpath set used to build the remote request. */
    fun resolveInputSet(isCancelled: () -> Boolean = { false }): DexCompilerResolvedInputSet? {
        if (isCancelled()) throw DexCompilerStreamCancelledException()
        return resolve()?.let { program ->
            DexCompilerResolvedInputSet(program, emptyList())
        }
    }
}

internal class DexCompilerResolvedInputSet(
    val program: File,
    classpath: Collection<File>,
) {
    val classpath: List<File> = Collections.unmodifiableList(ArrayList(classpath))
}

/**
 * An in-process capability for one verified publication generation.
 *
 * It is deliberately not parcelable or serializable. Callers cannot resolve arbitrary cache keys,
 * and a stale handle cannot invalidate a newer publication of the same semantic key.
 */
internal interface DexCompilerVerifiedArtifact {
    val cacheKeySha256: String
    val outputSha256: String
    val sizeBytes: Long

    /** Opens this exact publication generation before the store releases its generation lock. */
    fun openRead(): InputStream?
    fun invalidate(): Boolean
}

internal class DexCompilerStreamCancelledException : IllegalStateException("DEX compiler stream transfer was cancelled")
