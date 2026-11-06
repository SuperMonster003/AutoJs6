package org.autojs.autojs.core.record

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.Log
import android.view.Surface
import org.autojs.autojs.core.image.capture.ScreenCapturer
import java.io.File
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Snapshot of a [ScreenRecorder]. [error] is the first capture or encoder failure.
 *
 * zh-CN: [ScreenRecorder] 的状态快照. [error] 为第一次采集或编码失败.
 */
data class ScreenRecordingStatus(
    val id: String,
    val state: String,
    val path: String,
    val width: Int,
    val height: Int,
    val frameRate: Int,
    val bitRate: Int,
    val audio: AudioTrackOptions?,
    val elapsedMillis: Long,
    val maxDurationMillis: Long,
    val error: String?,
)

/**
 * Saved screen recording. [durationMillis] is the container duration reported by MediaMetadataRetriever.
 *
 * zh-CN: 已保存的录屏. [durationMillis] 为 MediaMetadataRetriever 读出的容器时长.
 */
data class ScreenRecordingResult(
    val id: String,
    val path: String,
    val reason: String,
    val sizeBytes: Long,
    val durationMillis: Long,
    val width: Int,
    val height: Int,
    val frameRate: Int,
    val bitRate: Int,
    val audio: AudioTrackOptions?,
) {
    val mimeType: String get() = "video/mp4"
    val videoCodec: String get() = "h264"
    val audioCodec: String? get() = audio?.let { "aac" }
}

/**
 * Records the screen of [capturer]'s MediaProjection into one H.264 MP4, with an optional AAC track
 * ([ScreenRecordingOptions.audio]). Audio and video share a monotonic clock and one streaming muxer; the file is written
 * next to [output] under a temporary name and moved into place when the recording is saved. A cancelled or failed
 * recording leaves no file. Every method is thread-safe.
 *
 * - [start] returns once the encoder produced its first output; [capture] reads the current frame meanwhile.
 * - [stop] saves the file. [ScreenRecordingOptions.maxDurationMillis] stops and saves automatically, and the first capture
 *   or encoder failure ends the recording as failed; [stop] then returns the stored result or throws the stored error.
 * - Microphone sources hold [lease] while capturing; its stop action calls [onNotificationStop] when given, otherwise it
 *   stops and saves the recording.
 * - [onStop] is called once, whichever way the recording ends.
 *
 * The 3-Slate Studio plugin keeps a copy of this kernel (3-Slate Studio roadmap D41): keep the copy in sync when this
 * changes.
 *
 * zh-CN: 把 [capturer] 的 MediaProjection 屏幕录制为一个 H.264 MP4, 可带 AAC 音轨 ([ScreenRecordingOptions.audio]). 音视频共用
 * 单调时钟与同一个流式复用器; 文件先以临时名写在 [output] 旁边, 保存时再移到目标位置. 取消或失败的录制不留文件.
 * 所有方法线程安全.
 *
 * - [start] 在编码器给出第一次输出后返回; 录制期间可用 [capture] 读取当前画面.
 * - [stop] 保存文件. [ScreenRecordingOptions.maxDurationMillis] 到时自动停止并保存, 第一次采集或编码失败使录制以失败结束;
 *   之后 [stop] 返回已保存的结果或抛出已记录的错误.
 * - 麦克风来源在采集期间持有 [lease]; 其停止按钮在给出 [onNotificationStop] 时调用它, 否则停止并保存录制.
 * - 无论以哪种方式结束, [onStop] 都只调用一次.
 *
 * 3-Slate Studio 插件保留这份内核的副本 (3-Slate Studio 路线图 D41): 修改时同步副本.
 */
class ScreenRecorder(
    private val context: Context,
    private val capturer: ScreenCapturer,
    private val output: File,
    val options: ScreenRecordingOptions,
    private val lease: RecordingForegroundLease? = null,
    private val onNotificationStop: (() -> Unit)? = null,
    private val onStop: RecordingStopListener<ScreenRecordingResult>? = null,
) : AutoCloseable {

    val id = "recording-${UUID.randomUUID()}"

    private val lock = Any()
    private val autoStopping = AtomicBoolean(false)
    private val timerStop = CountDownLatch(1)
    private var state = RecordingStates.IDLE
    private var video: MediaCodec? = null
    private var videoSurface: Surface? = null
    private var videoThread: Thread? = null
    private val videoReady = CompletableFuture<Unit>()
    private val videoDone = CompletableFuture<Unit>()
    @Volatile private var draining = false
    private var frames: RecordingFrames? = null
    private var audio: AudioCapture? = null
    private var muxer: RecordingMuxer? = null
    private var temporary: File? = null
    private var originNs = 0L
    private var endNs = 0L
    @Volatile private var recordingError: Throwable? = null
    private var result: ScreenRecordingResult? = null
    private var failure: Throwable? = null

    init {
        RecordingOptions.checkScreenOutput(output)
    }

    fun start(): ScreenRecordingStatus = synchronized(lock) {
        check(state == RecordingStates.IDLE) { "This screen recording was already started." }
        val width = options.width
        val height = options.height
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_FRAME_RATE, options.frameRate)
            setInteger(MediaFormat.KEY_BIT_RATE, options.bitRate)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            if (Build.VERSION.SDK_INT >= 29) setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
        }
        val codecName = MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format)
        require(codecName != null) {
            RecordingVideoSizes.unsupportedMessage(MediaFormat.MIMETYPE_VIDEO_AVC, width, height, options.frameRate, options.bitRate,
                VideoEncoderCatalog.encoders(MediaFormat.MIMETYPE_VIDEO_AVC, options.frameRate, options.bitRate))
        }
        val parent = requireNotNull(output.absoluteFile.parentFile) { "Recording output requires a parent directory." }
        require(parent.isDirectory || parent.mkdirs()) { "Cannot create recording output directory." }
        try {
            val temp = File.createTempFile(".autojs6-recording-", ".partial", parent).also { temporary = it }
            originNs = System.nanoTime()
            val track = options.audio
            val outputMuxer = RecordingMuxer(temp, hasVideo = true, hasAudio = track != null).also { muxer = it }
            val encoder = MediaCodec.createByCodecName(codecName).also { video = it }
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            videoSurface = encoder.createInputSurface()
            encoder.start()
            draining = true
            videoThread = Thread({ drainVideo(encoder, outputMuxer) }, "ScreenRecording-AVC").also { it.start() }
            // Assign before start(): the frame source owns a HandlerThread from construction, so a start() that
            // throws must still leave it for the cleanup below (C8).
            // zh-CN: 先赋值再 start(): 帧源构造时就已启动 HandlerThread, start() 抛出时也要交给下面的清理关闭 (C8).
            if (track != null) {
                AudioCapture(
                    context = context,
                    capturer = capturer,
                    track = track,
                    id = id,
                    sink = AacSink(track, outputMuxer),
                    originNs = originNs,
                    maxFrames = Long.MAX_VALUE,
                    lease = lease,
                    threadName = "ScreenRecording-AAC",
                    onLeaseStop = { reason ->
                        val notificationStop = onNotificationStop
                        if (notificationStop != null) notificationStop() else endLater(reason, null)
                    },
                    onEnd = { _, error -> if (error != null) recordFailure(error) },
                ).also { audio = it }.start()
            }
            RecordingFrames(context, capturer, checkNotNull(videoSurface), width, height, options.frameRate,
                originNs, ::recordFailure).also { frames = it }.start()
            await(videoReady)
            state = RecordingStates.RECORDING
            startTimer()
            status()
        } catch (error: Throwable) {
            state = RecordingStates.FAILED
            failure = error
            endNs = System.nanoTime()
            cleanup()
            throw error
        }
    }

    fun status(): ScreenRecordingStatus = synchronized(lock) {
        val now = if (state == RecordingStates.RECORDING) System.nanoTime() else endNs
        ScreenRecordingStatus(
            id = id,
            state = state,
            path = output.absolutePath,
            width = options.width,
            height = options.height,
            frameRate = options.frameRate,
            bitRate = options.bitRate,
            audio = options.audio,
            elapsedMillis = if (originNs == 0L) 0 else ((now - originNs) / 1_000_000).coerceAtLeast(0),
            maxDurationMillis = options.maxDurationMillis,
            error = (recordingError ?: failure)?.let { it.message ?: it.javaClass.name },
        )
    }

    /** Current frame of the running recording, at the capture size and orientation. zh-CN: 录制中的当前画面, 尺寸与方向同截图会话. */
    fun capture(): Bitmap = synchronized(lock) {
        recordingError?.let { throw it }
        checkNotNull(frames) { "Recording frame source is unavailable." }.snapshot()
    }

    /** Saves the recording, or returns the stored result of an earlier stop. zh-CN: 保存录制, 或返回之前停止时保存的结果. */
    fun stop(): ScreenRecordingResult {
        end(RecordingStopReasons.STOPPED, null, save = true)
        synchronized(lock) {
            result?.let { return it }
            failure?.let { throw it }
            throw IllegalStateException(if (state == RecordingStates.IDLE) "Screen recording has not started." else "Screen recording was cancelled.")
        }
    }

    /** Discards the recording; false when it had already ended or never started. zh-CN: 丢弃录制; 已结束或未开始时返回 false. */
    fun cancel(): Boolean = end(RecordingStopReasons.CANCELLED, null, save = false)

    override fun close() {
        cancel()
    }

    private fun recordFailure(error: Throwable) {
        if (recordingError == null) recordingError = error
        endLater(RecordingStopReasons.FAILED, error)
    }

    private fun drainVideo(encoder: MediaCodec, output: RecordingMuxer) {
        val info = MediaCodec.BufferInfo()
        var track = -1
        try {
            while (draining) {
                val index = encoder.dequeueOutputBuffer(info, 10_000)
                when {
                    index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = output.addTrack(encoder.outputFormat)
                        videoReady.complete(Unit)
                    }
                    index >= 0 -> {
                        try {
                            if (info.size > 0) {
                                check(track >= 0)
                                output.write(track, checkNotNull(encoder.getOutputBuffer(index)), info, true)
                            }
                        } finally {
                            encoder.releaseOutputBuffer(index, false)
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    }
                }
            }
            videoDone.complete(Unit)
        } catch (error: Throwable) {
            videoReady.completeExceptionally(error)
            videoDone.completeExceptionally(error)
            recordFailure(error)
        } finally {
            draining = false
        }
    }

    private fun startTimer() {
        val limit = options.maxDurationMillis
        if (limit <= 0) return
        Thread({
            val remaining = limit - (System.nanoTime() - originNs) / 1_000_000
            if (!timerStop.await(remaining.coerceAtLeast(0), TimeUnit.MILLISECONDS)) autoEnd(RecordingStopReasons.MAX_DURATION, null)
        }, "ScreenRecording-timer").apply { isDaemon = true }.start()
    }

    /** Ends from a thread that may not hold [lock] (callbacks of encoder, capture and lease threads). */
    private fun endLater(reason: String, error: Throwable?) {
        if (autoStopping.get()) return
        Thread({ autoEnd(reason, error) }, "ScreenRecording-stop").start()
    }

    private fun autoEnd(reason: String, error: Throwable?) {
        if (autoStopping.compareAndSet(false, true)) end(reason, error, save = error == null)
    }

    private fun end(reason: String, cause: Throwable?, save: Boolean): Boolean {
        val saved: ScreenRecordingResult?
        val error: Throwable?
        synchronized(lock) {
            if (state != RecordingStates.RECORDING) return false
            timerStop.countDown()
            var file: ScreenRecordingResult? = null
            var problem = cause ?: if (save) recordingError else null
            try {
                if (save && problem == null) file = saveFile(reason)
            } catch (e: Throwable) {
                problem = e
            } finally {
                endNs = System.nanoTime()
                cleanup()
            }
            state = when {
                file != null -> RecordingStates.STOPPED
                problem != null -> RecordingStates.FAILED
                else -> RecordingStates.CANCELLED
            }
            result = file
            failure = problem
            saved = file
            error = problem
        }
        try {
            onStop?.onStop(reason, saved, error)
        } catch (e: Throwable) {
            Log.w(TAG, "Screen recording stop listener failed.", e)
        }
        return true
    }

    private fun saveFile(reason: String): ScreenRecordingResult {
        frames?.close()
        frames = null
        audio?.finish()
        audio = null
        checkNotNull(video).signalEndOfInputStream()
        await(videoDone)
        recordingError?.let { throw it }
        checkNotNull(muxer).finish()
        muxer = null
        capturer.restoreCaptureSurface()
        val temp = checkNotNull(temporary)
        val duration = MediaMetadataRetriever().let { metadata ->
            try {
                metadata.setDataSource(temp.absolutePath)
                check(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes") { "Recording has no video track." }
                metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
            } finally {
                metadata.release()
            }
        }
        check(duration > 0 && temp.length() > 0) { "Recording contains no playable frames." }
        // No REPLACE_EXISTING: preserve files created by another caller while recording.
        Files.move(temp.toPath(), output.toPath())
        temporary = null
        return ScreenRecordingResult(
            id = id,
            path = output.absolutePath,
            reason = reason,
            sizeBytes = output.length(),
            durationMillis = duration,
            width = options.width,
            height = options.height,
            frameRate = options.frameRate,
            bitRate = options.bitRate,
            audio = options.audio,
        )
    }

    private fun cleanup() {
        timerStop.countDown()
        runCatching { frames?.close() }
        frames = null
        runCatching { audio?.close() }
        audio = null
        draining = false
        runCatching { videoThread?.join(1000) }
        videoThread = null
        runCatching { video?.stop() }
        runCatching { video?.release() }
        video = null
        runCatching { videoSurface?.release() }
        videoSurface = null
        runCatching { muxer?.close() }
        muxer = null
        runCatching { capturer.restoreCaptureSurface() }
        temporary?.delete()
        temporary = null
    }

    private fun await(future: CompletableFuture<Unit>) {
        try {
            future.get(3, TimeUnit.SECONDS)
        } catch (error: ExecutionException) {
            throw error.cause ?: error
        }
    }

    private companion object {
        const val TAG = "ScreenRecorder"
    }
}
