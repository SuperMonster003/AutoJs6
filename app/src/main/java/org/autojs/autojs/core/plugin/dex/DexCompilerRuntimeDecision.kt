package org.autojs.autojs.core.plugin.dex

import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.autojs.autojs6.BuildConfig
import java.io.Closeable
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

// Stays in the main source set: the local D8 route of runtime.loadJar uses it in packaged apps too, while the DEX
// compiler provider client moves to the app flavor (docs/inrt-slim/ROADMAP.md P6.13, D39).
// zh-CN: 留在 main 源集: 打包应用里 runtime.loadJar 的本地 D8 路线也用到它, DEX 编译器 provider 客户端则移到 app 风味
// (docs/inrt-slim/ROADMAP.md P6.13, D39).

internal enum class DexCompilerLocalReason {
    MAIN_THREAD,
    OPT_IN_DISABLED,
    OPT_IN_UNAVAILABLE,
    OPT_IN_REJECTED,
    CIRCUIT_OPEN,
    SNAPSHOT_FAILED,
    ATTEMPT_SETUP_FAILED,
    REMOTE_ATTEMPT_FAILED,
}

internal sealed class DexCompilerRuntimeDecision {
    data class Published(
        val artifact: DexCompilerVerifiedArtifact,
        val fallbackInput: DexCompilerRetainedInput,
        val cacheHit: Boolean,
    ) : DexCompilerRuntimeDecision()

    data class UseLocal(
        val reason: DexCompilerLocalReason,
        val fallbackInput: DexCompilerRetainedInput? = null,
        val experimentalFailure: DexCompilerExperimentalFailure? = null,
        val remoteFailure: DexCompilerRemoteFailureInfo? = null,
    ) : DexCompilerRuntimeDecision()

    object Cancelled : DexCompilerRuntimeDecision()
}

/** Debug-only, process-scoped instrumentation seam for production-wiring Android tests. */
internal interface DexCompilerRuntimeAndroidTestProbe {
    /**
     * Debug-only fault seam at the exact production raw-JAR routing boundary.
     *
     * Returning null leaves the production coordinator untouched. A non-null decision is owned by
     * the normal [org.autojs.autojs.rhino.AndroidClassLoader] decision/cleanup path.
     */
    fun overrideCompileDecision(jar: File): DexCompilerRuntimeDecision? = null

    fun onLocalCompilerStarted(jar: File) = Unit
    fun onSingleFlightJoined(isLeader: Boolean) = Unit
    fun onSharedProducerStarted() = Unit
    fun onDispatchCommitted() = Unit
    fun onCallerCancelledAfterFallbackCloseAttempt() = Unit
    fun onFallbackCloseFailure() = Unit
}

internal object DexCompilerRuntimeAndroidTestInstrumentation {
    private val activeProbe = AtomicReference<DexCompilerRuntimeAndroidTestProbe?>()

    /** Release builds explicitly reject registration; concurrent/nested registrations fail closed. */
    fun installForAndroidTest(probe: DexCompilerRuntimeAndroidTestProbe): Closeable {
        check(BuildConfig.DEBUG) { "DEX compiler Android-test instrumentation is unavailable in release builds" }
        check(activeProbe.compareAndSet(null, probe)) { "DEX compiler Android-test instrumentation is already active" }
        val closed = AtomicBoolean(false)
        return Closeable {
            if (closed.compareAndSet(false, true)) {
                check(activeProbe.compareAndSet(probe, null)) {
                    "DEX compiler Android-test instrumentation ownership changed"
                }
            }
        }
    }

    fun singleFlightJoined(isLeader: Boolean) = notifyProbe { it.onSingleFlightJoined(isLeader) }
    fun compileDecisionOverrideOrNull(jar: File): DexCompilerRuntimeDecision? =
        queryProbe(
            action = { it.overrideCompileDecision(jar) },
            onDiscard = { decision ->
                when (decision) {
                    is DexCompilerRuntimeDecision.Published -> decision.fallbackInput.close()
                    is DexCompilerRuntimeDecision.UseLocal -> decision.fallbackInput?.close()
                    DexCompilerRuntimeDecision.Cancelled -> Unit
                }
            },
        )

    fun localCompilerStarted(jar: File) = notifyProbe { it.onLocalCompilerStarted(jar) }
    fun sharedProducerStarted() = notifyProbe { it.onSharedProducerStarted() }
    fun dispatchCommitted() = notifyProbe { it.onDispatchCommitted() }
    fun callerCancelledAfterFallbackCloseAttempt() =
        notifyProbe { it.onCallerCancelledAfterFallbackCloseAttempt() }
    fun fallbackCloseFailed() = notifyProbe { it.onFallbackCloseFailure() }

    private fun notifyProbe(action: (DexCompilerRuntimeAndroidTestProbe) -> Unit) {
        if (!BuildConfig.DEBUG) return
        val probe = activeProbe.get() ?: return
        val wasInterrupted = Thread.currentThread().isInterrupted
        var callbackWasInterrupted = false
        try {
            action(probe)
        } catch (error: Throwable) {
            callbackWasInterrupted = error is InterruptedException ||
                ScriptInterruptedException.causedByInterrupt(error)
            // Probe failures must never affect production ownership or terminal state.
        } finally {
            // A debug probe may wait on a latch. Preserve cancellation if that wait observes and
            // clears an interrupt; instrumentation must never turn cancellation into continuation.
            if (wasInterrupted || callbackWasInterrupted) Thread.currentThread().interrupt()
        }
    }

    private fun <T> queryProbe(
        action: (DexCompilerRuntimeAndroidTestProbe) -> T?,
        onDiscard: (T) -> Unit,
    ): T? {
        if (!BuildConfig.DEBUG) return null
        val probe = activeProbe.get() ?: return null
        if (Thread.currentThread().isInterrupted) return null
        var callbackWasInterrupted = false
        return try {
            action(probe)?.let { value ->
                if (Thread.currentThread().isInterrupted) {
                    callbackWasInterrupted = true
                    runCatching { onDiscard(value) }
                    null
                } else {
                    value
                }
            }
        } catch (error: Throwable) {
            callbackWasInterrupted = error is InterruptedException ||
                ScriptInterruptedException.causedByInterrupt(error)
            // A probe fault must fall through to the unmodified production coordinator.
            null
        } finally {
            if (callbackWasInterrupted) Thread.currentThread().interrupt()
        }
    }
}

/**
 * What the runtime route reads from a failure reported by the DEX compiler provider; the provider client implements it.
 * zh-CN: 运行时路线从 DEX 编译器 provider 报告的失败中读取的内容; 由 provider 客户端实现.
 */
internal interface DexCompilerRemoteFailureInfo {
    /** The provider reported that it is busy. zh-CN: provider 报告自己正忙. */
    val busy: Boolean
}
