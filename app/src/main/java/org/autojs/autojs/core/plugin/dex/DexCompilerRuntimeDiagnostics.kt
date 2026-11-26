package org.autojs.autojs.core.plugin.dex

import java.util.concurrent.atomic.AtomicReference

internal enum class DexCompilerRuntimePath {
    PLUGIN,
    BUILTIN,
    CACHE_HIT,
}

internal enum class DexCompilerRuntimeHint {
    BUSY,
    TIMEOUT,
    FALLBACK,
}

/** Process-local description of the most recent successfully adopted raw-JAR load route. */
internal data class DexCompilerLastRoute(
    val path: DexCompilerRuntimePath,
    val hint: DexCompilerRuntimeHint? = null,
)

/**
 * The route of the most recent raw-JAR load. Failures reported by the DEX compiler provider are recorded by
 * [DexCompilerProviderFailureDiagnostics], which moves to the app flavor with the provider client
 * (docs/inrt-slim/ROADMAP.md P6.13, D39).
 * zh-CN: 最近一次加载原始 JAR 所走的路线. DEX 编译器 provider 报告的失败由 [DexCompilerProviderFailureDiagnostics] 记录,
 * 它随 provider 客户端移到 app 风味 (docs/inrt-slim/ROADMAP.md P6.13, D39).
 */
internal object DexCompilerRuntimeDiagnostics {
    private val lastRoute = AtomicReference<DexCompilerLastRoute?>()

    fun recordPublished(cacheHit: Boolean) {
        lastRoute.set(
            DexCompilerLastRoute(
                path = if (cacheHit) DexCompilerRuntimePath.CACHE_HIT else DexCompilerRuntimePath.PLUGIN,
            ),
        )
    }

    fun recordBuiltIn() {
        lastRoute.set(DexCompilerLastRoute(path = DexCompilerRuntimePath.BUILTIN))
    }

    fun recordFallback(decision: DexCompilerRuntimeDecision.UseLocal) {
        val remote = decision.remoteFailure
        val failure = decision.experimentalFailure
        val hint = when {
            failure == DexCompilerExperimentalFailure.BUSY || remote?.busy == true ->
                DexCompilerRuntimeHint.BUSY
            failure == DexCompilerExperimentalFailure.TIMEOUT -> DexCompilerRuntimeHint.TIMEOUT
            else -> DexCompilerRuntimeHint.FALLBACK
        }
        lastRoute.set(
            DexCompilerLastRoute(
                path = DexCompilerRuntimePath.BUILTIN,
                hint = hint,
            ),
        )
    }

    fun recordPublishedLoadFallback() {
        lastRoute.set(
            DexCompilerLastRoute(
                path = DexCompilerRuntimePath.BUILTIN,
                hint = DexCompilerRuntimeHint.FALLBACK,
            ),
        )
    }

    fun latest(): DexCompilerLastRoute? = lastRoute.get()

    internal fun resetForTest() {
        lastRoute.set(null)
    }
}
