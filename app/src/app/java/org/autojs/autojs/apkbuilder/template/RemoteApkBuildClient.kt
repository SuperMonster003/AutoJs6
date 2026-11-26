package org.autojs.autojs.apkbuilder.template

import android.content.Context
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.autojs.autojs6.R
import org.autojs.autojs.project.ProjectConfig
import org.autojs.plugin.apkbuilder.template.ApkBuildProgress
import org.autojs.plugin.apkbuilder.template.ApkBuildResult
import org.autojs.plugin.apkbuilder.template.ApkBuilderTemplateProtocol
import org.autojs.plugin.apkbuilder.template.IApkBuildCallback
import java.io.File
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.nio.channels.ClosedByInterruptException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

object RemoteApkBuildClient {

    private const val TAG = "RemoteApkBuildClient"
    private const val WAIT_SLICE_MILLIS = 250L
    private const val MAX_CAUSE_DEPTH = 16
    private val SHA_256_HEX = Regex("^[0-9a-fA-F]{64}$")
    const val STATUS_NOT_AVAILABLE = 100

    fun interface ProgressListener {
        fun onProgress(progress: ApkBuildProgress)
    }

    /**
     * Reports how long the current remote step has gone without progress (docs/feedback-680/ROADMAP.md P10.2 (c)):
     * [waitedSeconds] once [RemoteBuildStallWatchdog.STALL_NOTICE_AFTER_MILLIS] has passed, then every second, and 0
     * when progress resumes. [stepTitle] is the plugin's last progress title (untranslated), null before any.
     * zh-CN: 报告当前远程步骤已多久没有进度 (docs/feedback-680/ROADMAP.md P10.2 (c)): 超过
     * [RemoteBuildStallWatchdog.STALL_NOTICE_AFTER_MILLIS] 后每秒报告 [waitedSeconds], 进度恢复时报告 0.
     * [stepTitle] 是插件最后一次进度的标题 (未翻译), 尚无进度时为 null.
     */
    fun interface StallListener {
        fun onStallChanged(stepTitle: String?, waitedSeconds: Long)
    }

    data class BuildOutcome(
        val status: Int,
        val warnings: List<String> = emptyList(),
        val errors: List<String> = emptyList(),
        val updatedProjectConfigJson: String? = null,
        /** The Bundled Libraries modules packaged or missing, for the success dialog (roadmap P7.1, Q186). */
        val notices: List<String> = emptyList(),
    ) {
        val isSuccess: Boolean
            get() = status == ApkBuildResult.STATUS_OK
    }

    internal fun outcomeForCaughtFailure(
        error: Throwable,
        cancelRequested: Boolean,
    ): BuildOutcome? =
        if (cancelRequested || isCausedByCancellation(error)) {
            BuildOutcome(status = ApkBuildResult.STATUS_CANCELLED)
        } else {
            null
        }

    /**
     * The failure lines for an output APK that could not be received or was rejected. When the output is signed with a
     * scheme its targetSdk no longer accepts (the build page's "V1" scheme alone, Q152 B), the localized reason from
     * [signatureSchemeTooOld] (given the targetSdk) comes first, so the build page tells the user to choose a scheme
     * with V2; the technical line always follows. zh-CN: 输出 APK 未能接收或被拒收时的失败说明. 输出所用的签名方案不被它的
     * targetSdk 接受时 (打包页单独的 "V1" 方案, Q152 B), 先给出 [signatureSchemeTooOld] (参数为 targetSdk) 的本地化原因,
     * 让打包页提示改选含 V2 的方案; 之后总是附上技术说明.
     */
    internal fun transferFailureMessages(
        error: Throwable,
        signatureSchemeTooOld: (targetSdkVersion: Int) -> String,
    ): List<String> {
        val technical = "Failed to receive remote output APK: ${error.message ?: error}"
        val tooOld = generateSequence(error) { current -> current.cause?.takeIf { it !== current } }
            .take(MAX_CAUSE_DEPTH)
            .filterIsInstance<RemoteBuildSignatureSchemeTooOldException>()
            .firstOrNull()
            ?: return listOf(technical)
        return listOf(signatureSchemeTooOld(tooOld.targetSdkVersion), technical)
    }

    /**
     * Whether [error], or one of its causes, comes from cancelling the build: a [CancellationException], or an error
     * that interrupting the build thread causes, such as the `ClosedByInterruptException` of the file channels that
     * apksig reads the received APK through (docs/feedback-680/ROADMAP.md P25.3, T11). A socket timeout is an
     * `InterruptedIOException` too, but no cancellation. zh-CN: [error] 或它的某个原因是否来自取消构建:
     * [CancellationException], 或中断构建线程引起的错误, 例如 apksig 读取收到的 APK 所用文件通道抛出的
     * `ClosedByInterruptException` (P25.3, T11). 套接字超时也是 `InterruptedIOException`, 但不是取消.
     */
    internal fun isCausedByCancellation(error: Throwable): Boolean =
        generateSequence(error) { current -> current.cause?.takeIf { it !== current } }
            .take(MAX_CAUSE_DEPTH)
            .any { cause ->
                cause is CancellationException
                        || cause is InterruptedException
                        || cause is ClosedByInterruptException
                        || (cause is InterruptedIOException && cause !is SocketTimeoutException)
            }

    @JvmStatic
    @Throws(Exception::class)
    fun buildBlocking(
        context: Context,
        projectConfig: ProjectConfig,
        outApk: File,
        cancelSignal: AtomicBoolean?,
        progressListener: ProgressListener? = null,
        preferredPluginPackageName: String? = null,
        stallListener: StallListener? = null,
    ): BuildOutcome {
        val buildStartedAtElapsedMillis = SystemClock.elapsedRealtime()
        val diagnosticTracker = DiagnosticTracker(buildStartedAtElapsedMillis)
        return try {
            buildBlockingInternal(
                context = context,
                projectConfig = projectConfig,
                outApk = outApk,
                cancelSignal = cancelSignal,
                progressListener = progressListener,
                preferredPluginPackageName = preferredPluginPackageName,
                buildStartedAtElapsedMillis = buildStartedAtElapsedMillis,
                diagnosticTracker = diagnosticTracker,
                stallListener = stallListener,
            ).also { outcome ->
                diagnosticTracker.record(outcome.status)
            }
        } catch (error: Throwable) {
            val cancellationOutcome = outcomeForCaughtFailure(
                error = error,
                cancelRequested = cancelSignal?.get() == true,
            )
            if (cancellationOutcome != null) {
                diagnosticTracker.mark(RemoteApkBuildErrorCategory.CANCELLED)
                diagnosticTracker.record(ApkBuildResult.STATUS_CANCELLED)
                cancellationOutcome
            } else {
                diagnosticTracker.markUnhandledFailure()
                diagnosticTracker.record(ApkBuildResult.STATUS_FAILED)
                throw error
            }
        }
    }

    private fun buildBlockingInternal(
        context: Context,
        projectConfig: ProjectConfig,
        outApk: File,
        cancelSignal: AtomicBoolean?,
        progressListener: ProgressListener?,
        preferredPluginPackageName: String?,
        buildStartedAtElapsedMillis: Long,
        diagnosticTracker: DiagnosticTracker,
        stallListener: StallListener?,
    ): BuildOutcome {
        val appContext = context.applicationContext
        diagnosticTracker.moveTo(RemoteApkBuildDiagnosticPhase.DISCOVERY)
        val hasRemoteBuildPlugin = runBlocking(Dispatchers.IO) {
            ApkBuilderTemplatePluginHost.hasRemoteBuildPlugin(
                appContext,
                preferredPackageName = preferredPluginPackageName,
            )
        }
        if (!hasRemoteBuildPlugin) {
            diagnosticTracker.mark(RemoteApkBuildErrorCategory.PROVIDER_NOT_AVAILABLE)
            return BuildOutcome(
                status = STATUS_NOT_AVAILABLE,
                warnings = unavailableWarningsBlocking(appContext),
            )
        }

        diagnosticTracker.moveTo(RemoteApkBuildDiagnosticPhase.PREPARE)
        progressListener?.onProgress(
            ApkBuildProgress(
                step = ApkBuildProgress.STEP_PREPARE,
                title = context.getString(org.autojs.autojs6.R.string.text_preparing_workspace),
                detail = projectConfig.sourcePath,
            )
        )
        val prepared = RemoteApkBuildRequestPreparer.prepare(
            context = appContext,
            projectConfig = projectConfig,
            outputFileName = outApk.name,
            cancelSignal = cancelSignal,
            progressListener = progressListener?.let { listener ->
                { progress: ApkBuildProgress -> listener.onProgress(progress) }
            },
        )
        try {
            val callback = Callback(progressListener, SystemClock::elapsedRealtime)
            diagnosticTracker.moveTo(RemoteApkBuildDiagnosticPhase.OPEN_SESSION)
            val opened = runBlocking(Dispatchers.IO) {
                ApkBuilderTemplatePluginHost.openBuildSession(
                    appContext,
                    prepared.request,
                    callback,
                    preferredPluginPackageName,
                )
            }
            if (opened == null) {
                diagnosticTracker.mark(RemoteApkBuildErrorCategory.PROVIDER_NOT_AVAILABLE)
                return BuildOutcome(
                    status = STATUS_NOT_AVAILABLE,
                    warnings = unavailableWarningsBlocking(appContext),
                )
            }

            val session = opened.session
            val sessionBinder = session.asBinder()
            val binderLost = AtomicBoolean(!sessionBinder.isBinderAlive)
            val deathRecipient = IBinder.DeathRecipient {
                binderLost.set(true)
                callback.wakeWaiter()
            }
            var deathRecipientLinked = false
            try {
                if (!binderLost.get()) {
                    try {
                        sessionBinder.linkToDeath(deathRecipient, 0)
                        deathRecipientLinked = true
                        if (!sessionBinder.isBinderAlive) {
                            binderLost.set(true)
                        }
                    } catch (error: RemoteException) {
                        Log.w(TAG, "Remote build session binder is already dead.", error)
                        binderLost.set(true)
                    }
                }
                if (binderLost.get()) {
                    diagnosticTracker.mark(RemoteApkBuildErrorCategory.BINDER_LOST)
                    return failedSessionOutcome(
                        "Remote APK build session was lost before it could start.",
                        opened.hostCompatibilityWarnings,
                    )
                }
                runCatching { session.start() }.onFailure { error ->
                    Log.w(TAG, "Failed to start remote APK build session.", error)
                    if (error is RemoteException || !sessionBinder.isBinderAlive) {
                        binderLost.set(true)
                    }
                }.exceptionOrNull()?.let { error ->
                    diagnosticTracker.mark(
                        if (binderLost.get()) {
                            RemoteApkBuildErrorCategory.BINDER_LOST
                        } else {
                            RemoteApkBuildErrorCategory.SESSION_OPEN_FAILED
                        }
                    )
                    return failedSessionOutcome(
                        if (binderLost.get()) {
                            "Remote APK build session was lost while starting."
                        } else {
                            "Failed to start remote APK build session: ${error.message ?: error}"
                        },
                        opened.hostCompatibilityWarnings,
                    )
                }

                diagnosticTracker.moveTo(RemoteApkBuildDiagnosticPhase.WAIT)
                val stallWatchdog = RemoteBuildStallWatchdog()
                while (true) {
                    val terminalCallbackReceived = try {
                        callback.await(WAIT_SLICE_MILLIS)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        runCatching { session.cancel() }
                            .onFailure { Log.w(TAG, "Failed to cancel interrupted remote build session", it) }
                        diagnosticTracker.mark(RemoteApkBuildErrorCategory.CANCELLED)
                        return BuildOutcome(status = ApkBuildResult.STATUS_CANCELLED)
                    }
                    if (terminalCallbackReceived) {
                        break
                    }
                    if (cancelSignal?.get() == true || Thread.currentThread().isInterrupted) {
                        runCatching { session.cancel() }
                            .onFailure { Log.w(TAG, "Failed to cancel remote build session", it) }
                        diagnosticTracker.mark(RemoteApkBuildErrorCategory.CANCELLED)
                        return BuildOutcome(status = ApkBuildResult.STATUS_CANCELLED)
                    }
                    stallWatchdog.poll(SystemClock.elapsedRealtime(), callback.lastActivityElapsedMillis())?.let { waited ->
                        if (waited > 0L && (waited * 1_000L - RemoteBuildStallWatchdog.STALL_NOTICE_AFTER_MILLIS) % 60_000L < 1_000L) {
                            Log.w(TAG, "Remote build step \"${callback.lastProgressTitle}\" has made no progress for $waited s.")
                        }
                        runCatching { stallListener?.onStallChanged(callback.lastProgressTitle, waited) }
                            .onFailure { Log.w(TAG, "Failed to report a stalled remote build step.", it) }
                    }
                    when (
                        RemoteBuildWaitPolicy.evaluate(
                            nowElapsedMillis = SystemClock.elapsedRealtime(),
                            startedAtElapsedMillis = buildStartedAtElapsedMillis,
                            lastActivityElapsedMillis = callback.lastActivityElapsedMillis(),
                            binderAlive = !binderLost.get() && sessionBinder.isBinderAlive,
                        )
                    ) {
                        RemoteBuildWaitPolicy.Decision.CONTINUE -> Unit
                        RemoteBuildWaitPolicy.Decision.BINDER_LOST -> {
                            diagnosticTracker.mark(RemoteApkBuildErrorCategory.BINDER_LOST)
                            return failedSessionOutcome(
                                "Remote APK build session was lost before completion.",
                                opened.hostCompatibilityWarnings,
                            )
                        }
                        RemoteBuildWaitPolicy.Decision.NO_PROGRESS_TIMEOUT -> {
                            runCatching { session.cancel() }
                                .onFailure { Log.w(TAG, "Failed to cancel stalled remote build session", it) }
                            diagnosticTracker.mark(RemoteApkBuildErrorCategory.NO_PROGRESS_TIMEOUT)
                            return failedSessionOutcome(
                                "Remote APK build made no progress for 12 minutes and was cancelled.",
                                opened.hostCompatibilityWarnings,
                            )
                        }
                        RemoteBuildWaitPolicy.Decision.TOTAL_TIMEOUT -> {
                            runCatching { session.cancel() }
                                .onFailure { Log.w(TAG, "Failed to cancel timed-out remote build session", it) }
                            diagnosticTracker.mark(RemoteApkBuildErrorCategory.TOTAL_TIMEOUT)
                            return failedSessionOutcome(
                                "Remote APK build exceeded the 30-minute total time limit and was cancelled.",
                                opened.hostCompatibilityWarnings,
                            )
                        }
                    }
                }
                val result = callback.result ?: return if (binderLost.get() || !sessionBinder.isBinderAlive) {
                    diagnosticTracker.mark(RemoteApkBuildErrorCategory.BINDER_LOST)
                    failedSessionOutcome(
                        "Remote APK build session was lost before returning a result.",
                        opened.hostCompatibilityWarnings,
                    )
                } else {
                    diagnosticTracker.mark(RemoteApkBuildErrorCategory.REMOTE_FAILED)
                    failedSessionOutcome(
                        "Remote APK build finished without a result.",
                        opened.hostCompatibilityWarnings,
                    )
                }
                return handleResult(
                    context = context,
                    result = result,
                    outApk = outApk,
                    expectedIdentity = RemoteBuildExpectedApkIdentity(
                        packageName = projectConfig.packageName,
                        versionName = projectConfig.versionName,
                        versionCode = projectConfig.versionCode.toLong(),
                        signerCertificateSha256 = prepared.expectedSignerCertificateSha256,
                    ),
                    cancelSignal = cancelSignal,
                    progressListener = progressListener,
                    hostCompatibilityWarnings = opened.hostCompatibilityWarnings + prepared.warnings,
                    diagnosticTracker = diagnosticTracker,
                ).let { outcome ->
                    if (!outcome.isSuccess) return@let outcome.copy(notices = prepared.notices)
                    if (result.warnings.isNotEmpty()) Log.i(TAG, "Remote build warnings: ${result.warnings}")
                    outcome.copy(notices = prepared.notices + RemoteBuildResultNotices.notices(context, result.extras))
                }
            } finally {
                if (deathRecipientLinked) {
                    runCatching {
                        sessionBinder.unlinkToDeath(deathRecipient, 0)
                    }.onFailure {
                        Log.d(TAG, "Remote build death recipient was already unlinked.", it)
                    }
                }
                runCatching {
                    callback.result?.takeIf { it.status == ApkBuildResult.STATUS_OK }?.let {
                        progressListener?.onProgress(
                            ApkBuildProgress(
                                step = ApkBuildProgress.STEP_CLEAN,
                                title = context.getString(org.autojs.autojs6.R.string.text_cleaning_workspace),
                                detail = null,
                            )
                        )
                    }
                }.onFailure { Log.w(TAG, "Failed to report remote build cleanup progress.", it) }
                runCatching { session.close() }
                    .onFailure { Log.w(TAG, "Failed to close remote build session.", it) }
                runCatching { opened.bindingLease.close() }
                    .onFailure { Log.w(TAG, "Failed to release remote build plugin binding lease.", it) }
            }
        } finally {
            prepared.cleanup()
        }
    }

    private fun failedSessionOutcome(message: String, warnings: List<String>): BuildOutcome {
        return BuildOutcome(
            status = ApkBuildResult.STATUS_FAILED,
            warnings = warnings,
            errors = listOf(message),
        )
    }

    private fun handleResult(
        context: Context,
        result: ApkBuildResult,
        outApk: File,
        expectedIdentity: RemoteBuildExpectedApkIdentity,
        cancelSignal: AtomicBoolean?,
        progressListener: ProgressListener?,
        hostCompatibilityWarnings: List<String>,
        diagnosticTracker: DiagnosticTracker,
    ): BuildOutcome {
        val warnings = (hostCompatibilityWarnings + result.warnings).filter { it.isNotBlank() }.distinct()
        if (result.status != ApkBuildResult.STATUS_OK) {
            result.outputApkFd?.let { outputFd ->
                runCatching(outputFd::close)
                    .onFailure { Log.w(TAG, "Failed to close unexpected remote build output fd.", it) }
            }
            diagnosticTracker.moveTo(RemoteApkBuildDiagnosticPhase.COMPLETE)
            diagnosticTracker.mark(
                when (result.status) {
                    ApkBuildResult.STATUS_CANCELLED -> RemoteApkBuildErrorCategory.CANCELLED
                    ApkBuildResult.STATUS_UNSUPPORTED -> RemoteApkBuildErrorCategory.REMOTE_UNSUPPORTED
                    else -> RemoteApkBuildErrorCategory.REMOTE_FAILED
                }
            )
            return BuildOutcome(
                status = result.status,
                warnings = warnings,
                errors = result.errors,
                updatedProjectConfigJson = result.updatedProjectConfigJson,
            )
        }

        val outputFd = result.outputApkFd
        if (outputFd == null) {
            diagnosticTracker.mark(RemoteApkBuildErrorCategory.OUTPUT_METADATA_INVALID)
            return BuildOutcome(
                status = ApkBuildResult.STATUS_FAILED,
                warnings = warnings,
                errors = result.errors + "Remote APK build completed without an output APK.",
                updatedProjectConfigJson = result.updatedProjectConfigJson,
            )
        }
        val expectedSha256 = result.outputSha256
        if (expectedSha256 == null || !SHA_256_HEX.matches(expectedSha256)) {
            runCatching(outputFd::close)
                .onFailure { Log.w(TAG, "Failed to close remote output with an invalid SHA-256.", it) }
            diagnosticTracker.mark(RemoteApkBuildErrorCategory.OUTPUT_METADATA_INVALID)
            return BuildOutcome(
                status = ApkBuildResult.STATUS_FAILED,
                warnings = warnings,
                errors = result.errors + "Remote APK build returned a missing or invalid output SHA-256.",
                updatedProjectConfigJson = result.updatedProjectConfigJson,
            )
        }

        diagnosticTracker.moveTo(RemoteApkBuildDiagnosticPhase.TRANSFER)
        diagnosticTracker.setOutputSizeBytes(result.outputSizeBytes)
        val transferError = try {
            progressListener?.onProgress(
                ApkBuildProgress(
                    step = ApkBuildProgress.STEP_SIGN,
                    title = context.getString(org.autojs.autojs6.R.string.text_writing_signed_apk),
                    detail = outApk.path,
                )
            )
            copyOutput(
                outputFd = outputFd,
                outApk = outApk,
                declaredSizeBytes = result.outputSizeBytes,
                expectedSha256 = expectedSha256,
                context = context,
                expectedIdentity = expectedIdentity,
                cancelSignal = cancelSignal,
            )
            null
        } catch (error: Throwable) {
            error
        } finally {
            runCatching(outputFd::close)
                .onFailure { Log.w(TAG, "Failed to close remote build output fd.", it) }
        }
        if (transferError != null && outcomeForCaughtFailure(transferError, cancelSignal?.get() == true) != null) {
            diagnosticTracker.mark(RemoteApkBuildErrorCategory.CANCELLED)
            return BuildOutcome(
                status = ApkBuildResult.STATUS_CANCELLED,
                warnings = warnings,
                errors = result.errors,
                updatedProjectConfigJson = result.updatedProjectConfigJson,
            )
        }
        transferError?.let { error ->
            diagnosticTracker.mark(RemoteApkBuildErrorCategory.OUTPUT_REJECTED)
            return BuildOutcome(
                status = ApkBuildResult.STATUS_FAILED,
                warnings = warnings,
                errors = result.errors + transferFailureMessages(error) { targetSdkVersion ->
                    context.getString(R.string.error_apk_signature_scheme_v1_only_not_installable, targetSdkVersion)
                },
                updatedProjectConfigJson = result.updatedProjectConfigJson,
            )
        }

        progressListener?.onProgress(
            ApkBuildProgress(
                step = ApkBuildProgress.STEP_SIGN,
                title = context.getString(org.autojs.autojs6.R.string.text_sign_completed),
                detail = outApk.path,
            )
        )

        diagnosticTracker.moveTo(RemoteApkBuildDiagnosticPhase.COMPLETE)
        return BuildOutcome(
            status = ApkBuildResult.STATUS_OK,
            warnings = warnings,
            errors = result.errors,
            updatedProjectConfigJson = result.updatedProjectConfigJson,
        )
    }

    private fun copyOutput(
        outputFd: ParcelFileDescriptor,
        outApk: File,
        declaredSizeBytes: Long,
        expectedSha256: String?,
        context: Context,
        expectedIdentity: RemoteBuildExpectedApkIdentity,
        cancelSignal: AtomicBoolean?,
    ) {
        ParcelFileDescriptor.AutoCloseInputStream(outputFd).use { input ->
            RemoteBuildOutputTransport.copyToFile(
                input = input,
                outputFile = outApk,
                declaredSizeBytes = declaredSizeBytes,
                expectedSha256 = expectedSha256,
                isCancelled = { cancelSignal?.get() == true },
                validateTemporaryFile = { temporaryFile ->
                    RemoteBuildApkValidator.validate(context, temporaryFile, expectedIdentity)
                },
            )
        }
    }

    private class DiagnosticTracker(
        private val startedAtElapsedMillis: Long,
    ) {
        private var phase = RemoteApkBuildDiagnosticPhase.DISCOVERY
        private var errorCategory = RemoteApkBuildErrorCategory.NONE
        private var outputSizeBytes = -1L
        private val recorded = AtomicBoolean(false)

        fun moveTo(nextPhase: RemoteApkBuildDiagnosticPhase) {
            phase = nextPhase
        }

        fun mark(category: RemoteApkBuildErrorCategory) {
            errorCategory = category
        }

        fun setOutputSizeBytes(sizeBytes: Long) {
            outputSizeBytes = sizeBytes
        }

        fun markUnhandledFailure() {
            if (errorCategory != RemoteApkBuildErrorCategory.NONE) {
                return
            }
            errorCategory = when (phase) {
                RemoteApkBuildDiagnosticPhase.DISCOVERY -> RemoteApkBuildErrorCategory.DISCOVERY_FAILED
                RemoteApkBuildDiagnosticPhase.PREPARE -> RemoteApkBuildErrorCategory.PREPARATION_FAILED
                RemoteApkBuildDiagnosticPhase.OPEN_SESSION -> RemoteApkBuildErrorCategory.SESSION_OPEN_FAILED
                RemoteApkBuildDiagnosticPhase.WAIT,
                RemoteApkBuildDiagnosticPhase.COMPLETE -> RemoteApkBuildErrorCategory.REMOTE_FAILED
                RemoteApkBuildDiagnosticPhase.TRANSFER -> RemoteApkBuildErrorCategory.OUTPUT_REJECTED
            }
        }

        fun record(status: Int) {
            if (!recorded.compareAndSet(false, true)) {
                return
            }
            val diagnosticStatus = when (status) {
                STATUS_NOT_AVAILABLE -> RemoteApkBuildDiagnosticStatus.NOT_AVAILABLE
                ApkBuildResult.STATUS_OK -> RemoteApkBuildDiagnosticStatus.SUCCEEDED
                ApkBuildResult.STATUS_FAILED -> RemoteApkBuildDiagnosticStatus.FAILED
                ApkBuildResult.STATUS_CANCELLED -> RemoteApkBuildDiagnosticStatus.CANCELLED
                ApkBuildResult.STATUS_UNSUPPORTED -> RemoteApkBuildDiagnosticStatus.UNSUPPORTED
                else -> RemoteApkBuildDiagnosticStatus.OTHER
            }
            if (errorCategory == RemoteApkBuildErrorCategory.NONE) {
                errorCategory = when (diagnosticStatus) {
                    RemoteApkBuildDiagnosticStatus.NOT_AVAILABLE ->
                        RemoteApkBuildErrorCategory.PROVIDER_NOT_AVAILABLE
                    RemoteApkBuildDiagnosticStatus.FAILED,
                    RemoteApkBuildDiagnosticStatus.OTHER -> RemoteApkBuildErrorCategory.REMOTE_FAILED
                    RemoteApkBuildDiagnosticStatus.CANCELLED -> RemoteApkBuildErrorCategory.CANCELLED
                    RemoteApkBuildDiagnosticStatus.UNSUPPORTED -> RemoteApkBuildErrorCategory.REMOTE_UNSUPPORTED
                    RemoteApkBuildDiagnosticStatus.SUCCEEDED -> RemoteApkBuildErrorCategory.NONE
                }
            }
            if (diagnosticStatus == RemoteApkBuildDiagnosticStatus.SUCCEEDED) {
                phase = RemoteApkBuildDiagnosticPhase.COMPLETE
            }
            val event = RemoteApkBuildDiagnostics.record(
                protocolVersion = ApkBuilderTemplateProtocol.REMOTE_BUILD_VERSION,
                status = diagnosticStatus,
                phase = phase,
                elapsedMillis = SystemClock.elapsedRealtime() - startedAtElapsedMillis,
                outputSizeBytes = outputSizeBytes,
                errorCategory = errorCategory,
            )
            Log.i(TAG, event.safeLogLine())
        }
    }

    private class Callback(
        private val progressListener: ProgressListener?,
        private val elapsedRealtime: () -> Long,
    ) : IApkBuildCallback.Stub() {

        private val latch = CountDownLatch(1)
        private val completed = AtomicBoolean(false)
        private val activity = RemoteBuildActivityTracker(elapsedRealtime)

        @Volatile
        var result: ApkBuildResult? = null
            private set

        val lastProgressTitle: String?
            get() = activity.lastStepTitle

        fun await(timeoutMillis: Long): Boolean = latch.await(timeoutMillis, TimeUnit.MILLISECONDS)

        fun lastActivityElapsedMillis(): Long = activity.lastActivityElapsedMillis()

        fun wakeWaiter() {
            latch.countDown()
        }

        override fun onStarted(progress: ApkBuildProgress) {
            notifyProgress(progress)
        }

        override fun onProgress(progress: ApkBuildProgress) {
            notifyProgress(progress)
        }

        override fun onCompleted(result: ApkBuildResult) {
            complete(result)
        }

        override fun onFailed(result: ApkBuildResult) {
            complete(result.apply {
                if (status == ApkBuildResult.STATUS_OK) {
                    status = ApkBuildResult.STATUS_FAILED
                }
            })
        }

        override fun onCancelled(result: ApkBuildResult) {
            complete(result.apply {
                if (status == ApkBuildResult.STATUS_OK) {
                    status = ApkBuildResult.STATUS_CANCELLED
                }
            })
        }

        private fun notifyProgress(progress: ApkBuildProgress) {
            if (!completed.get()) {
                activity.onProgress(progress.title)
                progressListener?.onProgress(progress)
            }
        }

        private fun complete(result: ApkBuildResult) {
            if (completed.compareAndSet(false, true)) {
                activity.onCompleted()
                this.result = result
                latch.countDown()
            }
        }
    }

    private fun unavailableWarningsBlocking(context: Context): List<String> {
        return runBlocking(Dispatchers.IO) {
            ApkBuilderTemplatePluginHost.unavailableWarnings(context)
        }
    }
}
