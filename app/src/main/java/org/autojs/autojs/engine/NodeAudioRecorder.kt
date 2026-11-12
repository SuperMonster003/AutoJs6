package org.autojs.autojs.engine

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import org.autojs.autojs.core.plugin.concurrentSnapshot
import org.autojs.autojs.core.record.AudioOutputFormat
import org.autojs.autojs.core.record.AudioRecorder
import org.autojs.autojs.core.record.AudioRecordingOptions
import org.autojs.autojs.core.record.AudioTrackOptions
import org.autojs.autojs.core.record.RecordingAudioSource
import org.autojs.autojs.core.record.RecordingForegroundLease
import org.autojs.autojs.core.record.RecordingStopReasons
import org.autojs.autojs.service.ForegroundServiceManifest
import org.autojs.autojs.service.ForegroundServicePermissionGuard
import org.autojs.autojs6.R
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit

/**
 * Node audio-only recording on the core/record kernel (AAC mono M4A); the recording state is accessed only on the audio
 * executor. The foreground lease is held from start, so "starting" covers the service startup.
 *
 * zh-CN: 基于 core/record 内核的 Node 纯录音 (AAC 单声道 M4A); 录音状态只在音频执行器上访问. 前台租约从 start 起持有,
 * 因此 "starting" 覆盖服务启动阶段.
 */
internal class NodeAudioRecorder(private val context: Context, private val resolveFile: (String) -> File?) {
    private val executor = Executors.newSingleThreadExecutor()
    @Volatile private var closed = false
    private var pending: Pending? = null
    private var active: Recording? = null
    private var lastResult: JSONObject? = null
    private var lastError: Throwable? = null

    private data class Pending(val id: String, val path: String, val file: File, val options: JSONObject,
        val callback: (Result<JSONObject?>) -> Unit)
    private data class Recording(val id: String, val path: String, val file: File, val recorder: AudioRecorder,
        val startedAt: Long, val maxDurationMs: Int)

    fun dispatch(method: String, options: JSONObject, callback: (Result<JSONObject?>) -> Unit) {
        if (closed) { callback(Result.failure(IllegalStateException("The script has ended."))); return }
        enqueue {
            try {
                when (method) {
                    "getStatus" -> callback(Result.success(status()))
                    "start" -> start(options, callback)
                    "stop" -> callback(stop("stopped"))
                }
            } catch (error: Throwable) { callback(Result.failure(error)) }
        }
    }

    private fun start(options: JSONObject, callback: (Result<JSONObject?>) -> Unit) {
        check(!closed) { "The script has ended." }
        check(active == null && pending == null) { "This script is already recording audio." }
        if (!hasPermission()) throw SecurityException("Grant AutoJs6 microphone permission in Android app settings before recording audio.")
        val path = options.optString("path", "recording.m4a")
        val file = resolveFile(path) ?: throw SecurityException("The audio output path must be a non-empty file path without NUL bytes.")
        require(options.optString("format", "m4a") in listOf("m4a", "mp4")) { "Audio recording supports m4a/mp4 with AAC audio." }
        require(options.optInt("maxDurationMs", 60_000) in 1000..300_000) { "maxDurationMs must be between 1000 and 300000." }
        require(options.optInt("sampleRate", 44_100) in 8000..192_000) { "sampleRate must be between 8000 and 192000." }
        require(options.optInt("bitRate", 128_000) in 16_000..320_000) { "bitRate must be between 16000 and 320000." }
        val request = Pending("recording-${UUID.randomUUID()}", path, file, options, callback)
        pending = request
        lastResult = null
        lastError = null
        NodeAudioRecordingService.acquire(context, request.id,
            onReady = { result -> enqueue { if (pending === request) result.fold({ begin(request) }, { failPending(request, it) }) } },
            onStop = { reason -> enqueue { if (pending?.id == request.id || active?.id == request.id) stop(reason) } })
    }

    private fun begin(request: Pending) {
        if (closed) { failPending(request, IllegalStateException("The script has ended.")); return }
        var recorder: AudioRecorder? = null
        try {
            request.file.parentFile?.mkdirs()
            val maxDurationMs = request.options.optInt("maxDurationMs", 60_000)
            val track = AudioTrackOptions(RecordingAudioSource.MICROPHONE, request.options.optInt("sampleRate", 44_100), 1,
                request.options.optInt("bitRate", 128_000))
            // The service lease is already held for request.id, so the kernel takes none of its own.
            // zh-CN: request.id 已持有服务租约, 内核不再另取.
            recorder = AudioRecorder(context, request.file,
                AudioRecordingOptions(track, AudioOutputFormat.M4A, maxDurationMs.toLong(), overwrite = true),
                onStop = { reason, _, error ->
                    val automatic = when {
                        error != null -> "recorder-error"
                        reason == RecordingStopReasons.MAX_DURATION -> "max-duration"
                        else -> null
                    }
                    if (automatic != null) enqueue { if (active?.id == request.id) stop(automatic) }
                })
            recorder.start()
            active = Recording(request.id, request.path, request.file, recorder, SystemClock.elapsedRealtime(), maxDurationMs)
            pending = null
        } catch (error: Throwable) {
            runCatching { recorder?.cancel() }
            failPending(request, error)
            return
        }
        request.callback(Result.success(recordingInfo(active!!)))
    }

    private fun failPending(request: Pending, error: Throwable) {
        if (pending !== request) return
        pending = null
        NodeAudioRecordingService.release(request.id)
        request.callback(Result.failure(error))
    }

    private fun stop(reason: String): Result<JSONObject?> {
        pending?.let { failPending(it, IllegalStateException("Audio recording was cancelled before it started.")) }
        val current = active ?: return lastError?.let { Result.failure(it) } ?: Result.success(lastResult)
        active = null
        var failure: Throwable? = null
        try { current.recorder.stop() } catch (error: Exception) { failure = error }
        finally { NodeAudioRecordingService.release(current.id) }
        lastResult = recordingInfo(current).put("recording", false).put("reason", reason)
            .put("durationMs", SystemClock.elapsedRealtime() - current.startedAt).put("byteCount", current.file.length())
        lastError = failure
        return failure?.let { Result.failure(it) } ?: Result.success(lastResult)
    }

    private fun hasPermission() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    private fun status(): JSONObject = JSONObject().put("schema", "autojs6-node-recorder-status-v1")
        .put("recording", active != null).put("starting", pending != null).put("providerAvailable", true)
        .put("microphonePermissionRequired", true).put("microphonePermissionGranted", hasPermission())
        .put("foregroundDisclosureRequired", true).put("reason", if (hasPermission()) "available" else "microphone-permission-required")
        .put("active", active?.let(::recordingInfo) ?: JSONObject.NULL).put("lastRecording", lastResult ?: JSONObject.NULL)

    private fun recordingInfo(value: Recording): JSONObject = JSONObject().put("id", value.id).put("path", value.path)
        .put("recording", true).put("format", "m4a").put("mimeType", "audio/mp4").put("maxDurationMs", value.maxDurationMs)

    private fun enqueue(action: () -> Unit) {
        try { executor.execute(action) } catch (_: RejectedExecutionException) { /* Already closed; pending callbacks were completed by close. */ }
    }

    @Synchronized fun close() {
        if (closed) return
        closed = true
        val finished = executor.submit { stop("script-ended") }
        executor.shutdown()
        try { finished.get(5, TimeUnit.SECONDS) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
        catch (_: Exception) { /* Recorder cleanup continues on its executor. */ }
    }
}

/** A shared foreground lease keeps the microphone disclosure visible until all recordings stop. */
class NodeAudioRecordingService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        instance = this
        if (intent?.action == ACTION_STOP) {
            entries.values.concurrentSnapshot().forEach { it.onStop("notification-stop") }
            stopIfIdle()
            return START_NOT_STICKY
        }
        val id = intent?.getStringExtra(EXTRA_ID).orEmpty()
        val entry = entries[id]
        if (entry == null) { stopIfIdle(); return START_NOT_STICKY }
        try {
            val manager = getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(CHANNEL,
                getString(R.string.text_node_audio_recording_channel), NotificationManager.IMPORTANCE_LOW))
            val stop = PendingIntent.getService(this, 0, Intent(this, NodeAudioRecordingService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle(getString(R.string.text_node_audio_recording_channel))
                .setContentText(getString(R.string.text_node_audio_recording)).setOngoing(true).setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .addAction(android.R.drawable.ic_media_pause, getString(R.string.text_stop), stop).build()
            if (Build.VERSION.SDK_INT >= 30) startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            else startForeground(NOTIFICATION_ID, notification)
            entry.onReady(Result.success(Unit))
        } catch (error: RuntimeException) {
            entries.remove(id)
            entry.onReady(Result.failure(error))
            stopIfIdle()
        }
        return START_NOT_STICKY
    }

    private fun stopIfIdle() { if (entries.isEmpty()) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() } }
    override fun onDestroy() {
        instance = null
        val remaining = entries.values.concurrentSnapshot()
        entries.clear()
        remaining.forEach { it.onStop("service-destroyed") }
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "node_audio_recording"
        private const val NOTIFICATION_ID = 0xC9
        private const val EXTRA_ID = "recordingId"
        private const val ACTION_STOP = "org.autojs.autojs6.STOP_NODE_AUDIO_RECORDING"
        private const val FOREGROUND_SERVICE_SUBJECT = "Audio recording foreground service"
        private val MICROPHONE_TYPE_PERMISSIONS = listOf(ForegroundServicePermissionGuard.FOREGROUND_SERVICE_MICROPHONE)
        private data class Entry(val onReady: (Result<Unit>) -> Unit, val onStop: (String) -> Unit)
        private val entries = ConcurrentHashMap<String, Entry>()
        private val main = Handler(Looper.getMainLooper())
        @Volatile private var instance: NodeAudioRecordingService? = null

        /** Recordings held, for the bridge leak gate (docs/memory-phase2/ROADMAP.md T1 (h)). zh-CN: 持有的录音数, 供桥接泄漏门禁使用 (docs/memory-phase2/ROADMAP.md T1 (h)). */
        internal fun entryCount(): Int = entries.size
        internal fun acquire(context: Context, id: String, onReady: (Result<Unit>) -> Unit, onStop: (String) -> Unit) {
            // Checked before startForegroundService(): a service that cannot call startForeground() makes the system
            // kill the process, which the try / catch of onStartCommand cannot prevent (Q8).
            // zh-CN: 在 startForegroundService() 之前检查: 无法调用 startForeground() 的服务会让系统结束进程,
            // zh-CN: onStartCommand 里的 try / catch 防不住 (Q8).
            val missing = ForegroundServiceManifest.missingPermissions(context, MICROPHONE_TYPE_PERMISSIONS)
            if (missing.isNotEmpty()) {
                onReady(Result.failure(SecurityException(ForegroundServicePermissionGuard.missingPermissionsMessage(FOREGROUND_SERVICE_SUBJECT, missing))))
                return
            }
            entries[id] = Entry(onReady, onStop)
            try {
                val intent = Intent(context, NodeAudioRecordingService::class.java).putExtra(EXTRA_ID, id)
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent)
            } catch (error: RuntimeException) { entries.remove(id); onReady(Result.failure(error)) }
        }
        internal fun release(id: String) { entries.remove(id); main.post { instance?.stopIfIdle() } }
    }

    /** The service as the kernel's microphone foreground lease. zh-CN: 作为内核麦克风前台租约的本服务. */
    internal object Lease : RecordingForegroundLease {
        override fun acquire(context: Context, id: String, onReady: (Result<Unit>) -> Unit, onStop: (String) -> Unit) =
            NodeAudioRecordingService.acquire(context, id, onReady, onStop)

        override fun release(id: String) = NodeAudioRecordingService.release(id)
    }
}
