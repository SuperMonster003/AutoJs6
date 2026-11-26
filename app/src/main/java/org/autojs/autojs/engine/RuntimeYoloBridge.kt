package org.autojs.autojs.engine

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.yolo.YoloPluginHost
import org.autojs.autojs.core.plugin.yolo.YoloSessionOpenException
import org.autojs.plugin.yolo.api.YoloContract
import org.autojs.plugin.yolo.api.YoloDevice
import org.autojs.plugin.yolo.api.YoloErrorCode
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * The `yolo` family of [RuntimeAutomationBridge] (api-coverage P3.4), split out in docs/inrt-slim/ROADMAP.md P6.24 (D56) so
 * the automation bridge gets it from [NodeBridgePluginModules.Delegate.yolo]: YOLO detector sessions of `yolo.load`
 * ([YoloPluginHost], one session per handle, closed with the execution); failures are
 * [RuntimeAutomationBridge.CodedException]s with Rhino's YOLO codes.
 *
 * zh-CN: [RuntimeAutomationBridge] 的 `yolo` 族 (api-coverage P3.4), 在 docs/inrt-slim/ROADMAP.md P6.24 (D56) 中拆出, 自动化桥改由
 * [NodeBridgePluginModules.Delegate.yolo] 取得: yolo.load 的 YOLO 检测会话 ([YoloPluginHost], 每个句柄一个会话, 随执行关闭); 失败为带 Rhino
 * YOLO 错误码的 [RuntimeAutomationBridge.CodedException].
 */
internal class RuntimeYoloBridge(
    private val context: Context,
    private val resolveFile: (String) -> File?,
    private val bitmapOf: (String) -> Bitmap,
) : NodeBridgePluginModules.Invoker {

    private val detectors = ConcurrentHashMap<String, YoloPluginHost.Session>()

    override fun invoke(method: String, args: JSONArray): Any? = when (method) {
        "load" -> {
            val options = args.optJSONObject(1) ?: JSONObject()
            val component = options.optString("component").trim().takeIf { it.isNotEmpty() }
                ?: throw RuntimeAutomationBridge.CodedException(COMPONENT_REQUIRED, "yolo.load requires options.component; provider fallback is disabled")
            val name = ComponentName.unflattenFromString(component)
                ?: throw RuntimeAutomationBridge.CodedException(INVALID_ARGUMENT, "options.component must use the form package/class")
            val artifacts = modelArtifacts(args.optString(0))
            val openOptions = openOptions(options)
            val target = runCatching { runBlocking { YoloPluginHost.requireExactTarget(context, name) } }.getOrElse { error ->
                throw RuntimeAutomationBridge.CodedException(PROVIDER_UNAVAILABLE, error.message ?: "the explicit YOLO provider is unavailable")
            }
            val session = runCatching { runBlocking { YoloPluginHost.openSession(context, target, artifacts, openOptions) } }.getOrElse { error ->
                val code = when ((error as? YoloSessionOpenException)?.code) {
                    YoloErrorCode.MODEL_REJECTED -> MODEL_REJECTED
                    YoloErrorCode.UNSUPPORTED_CAPABILITY, YoloErrorCode.UNSUPPORTED_PROTOCOL -> UNSUPPORTED_CAPABILITY
                    else -> SESSION_OPEN_FAILED
                }
                throw RuntimeAutomationBridge.CodedException(code, error.message ?: "the YOLO session could not be opened")
            }
            val id = "yolo-${UUID.randomUUID()}"
            detectors[id] = session
            JSONObject().put("id", id).put("component", session.component.flattenToString())
        }
        "detect" -> {
            val session = detectors[args.getString(0)]?.takeUnless { it.isClosed }
                ?: throw RuntimeAutomationBridge.CodedException(SESSION_CLOSED, "the YOLO detector is closed; call yolo.load again")
            val bitmap = runCatching { bitmapOf(args.getString(1)) }.getOrElse { error ->
                throw RuntimeAutomationBridge.CodedException(INVALID_ARGUMENT, "detector.detect image is unavailable or recycled: ${error.message}")
            }
            val result = runCatching { runBlocking { session.detect(bitmap, detectOptions(args.optJSONObject(2) ?: JSONObject())) } }.getOrElse { error ->
                if (session.isClosed) throw RuntimeAutomationBridge.CodedException(SESSION_CLOSED, error.message ?: "the YOLO detector session is closed")
                throw RuntimeAutomationBridge.CodedException(DETECT_FAILED, error.message ?: "YOLO detection failed")
            }
            if (result.imageWidth != bitmap.width || result.imageHeight != bitmap.height) {
                throw RuntimeAutomationBridge.CodedException(DETECT_FAILED, "provider result image dimensions do not match the input image")
            }
            JSONArray(result.detections.map { detection ->
                JSONObject().put("classId", detection.classId).put("label", detection.label).put("confidence", detection.confidence)
                    .put("bounds", JSONObject().put("left", detection.bounds.left).put("top", detection.bounds.top)
                        .put("right", detection.bounds.right).put("bottom", detection.bounds.bottom))
            })
        }
        "close" -> detectors.remove(args.getString(0))?.let { runCatching { it.close() }; true } ?: false
        else -> throw IllegalArgumentException("Unknown yolo method: $method")
    }

    private fun modelArtifacts(path: String): List<YoloPluginHost.ModelArtifactFile> {
        if (path.isBlank()) throw RuntimeAutomationBridge.CodedException(MODEL_INVALID, "yolo.load modelDir must not be blank")
        val directory = resolveFile(path)?.canonicalFile ?: throw RuntimeAutomationBridge.CodedException(MODEL_INVALID, "modelDir could not be resolved")
        if (!directory.isDirectory) throw RuntimeAutomationBridge.CodedException(MODEL_INVALID, "modelDir is not a readable directory: ${directory.path}")
        return listOf("manifest" to "model.json", "ncnn-param" to "model.ncnn.param", "ncnn-bin" to "model.ncnn.bin").map { (role, name) ->
            val file = File(directory, name).canonicalFile
            if (file.parentFile != directory || !file.isFile || !file.canRead()) throw RuntimeAutomationBridge.CodedException(MODEL_INVALID, "modelDir must contain a readable $name")
            YoloPluginHost.ModelArtifactFile(role = role, logicalName = name, file = file)
        }
    }

    private fun openOptions(options: JSONObject): YoloPluginHost.OpenSessionOptions {
        val device = options.optString("device", "cpu").trim().lowercase()
        if (device != "cpu") throw RuntimeAutomationBridge.CodedException(UNSUPPORTED_CAPABILITY, "the current YOLO provider profile supports options.device=\"cpu\" only")
        val threads = options.optInt("threads", YoloPluginHost.DEFAULT_CPU_THREADS)
        val decoderId = options.optString("decoderId", YoloPluginHost.DEFAULT_DECODER_ID).trim()
        val timeout = options.optLong("timeoutMillis", YoloPluginHost.DEFAULT_OPEN_TIMEOUT_MILLIS)
        if (threads !in 1..YoloContract.MAX_CPU_THREADS) throw RuntimeAutomationBridge.CodedException(INVALID_ARGUMENT, "options.threads must be in 1..${YoloContract.MAX_CPU_THREADS}")
        if (decoderId.isBlank()) throw RuntimeAutomationBridge.CodedException(INVALID_ARGUMENT, "options.decoderId must not be blank")
        if (timeout !in 1..YoloContract.MAX_TIMEOUT_MILLIS) throw RuntimeAutomationBridge.CodedException(INVALID_ARGUMENT, "options.timeoutMillis must be in 1..${YoloContract.MAX_TIMEOUT_MILLIS}")
        return YoloPluginHost.OpenSessionOptions(device = YoloDevice.CPU, cpuThreads = threads, decoderId = decoderId, timeoutMillis = timeout)
    }

    private fun detectOptions(options: JSONObject): YoloPluginHost.DetectOptions {
        val confidence = options.optDouble("confidence", YoloPluginHost.DEFAULT_CONFIDENCE_THRESHOLD)
        val iou = options.optDouble("iouThreshold", YoloPluginHost.DEFAULT_IOU_THRESHOLD)
        val max = options.optInt("maxDetections", YoloPluginHost.DEFAULT_MAX_DETECTIONS)
        val timeout = options.optLong("timeoutMillis", YoloContract.DEFAULT_TIMEOUT_MILLIS)
        if (!confidence.isFinite() || confidence !in 0.0..1.0) throw RuntimeAutomationBridge.CodedException(INVALID_ARGUMENT, "options.confidence must be finite and in [0, 1]")
        if (!iou.isFinite() || iou !in 0.0..1.0) throw RuntimeAutomationBridge.CodedException(INVALID_ARGUMENT, "options.iouThreshold must be finite and in [0, 1]")
        if (max !in 1..YoloContract.MAX_DETECTIONS) throw RuntimeAutomationBridge.CodedException(INVALID_ARGUMENT, "options.maxDetections must be in 1..${YoloContract.MAX_DETECTIONS}")
        if (timeout !in 1..YoloContract.MAX_TIMEOUT_MILLIS) throw RuntimeAutomationBridge.CodedException(INVALID_ARGUMENT, "options.timeoutMillis must be in 1..${YoloContract.MAX_TIMEOUT_MILLIS}")
        return YoloPluginHost.DetectOptions(confidenceThreshold = confidence, iouThreshold = iou, maxDetections = max, timeoutMillis = timeout)
    }

    /** Closes the YOLO sessions of the execution (script end). zh-CN: 关闭本次执行的 YOLO 会话 (脚本结束时). */
    override fun close() {
        detectors.values.forEach { runCatching { it.close() } }
        detectors.clear()
    }

    companion object {

        private const val COMPONENT_REQUIRED = "YOLO_COMPONENT_REQUIRED"
        private const val INVALID_ARGUMENT = "YOLO_INVALID_ARGUMENT"
        private const val MODEL_INVALID = "YOLO_MODEL_INVALID"
        private const val MODEL_REJECTED = "YOLO_MODEL_REJECTED"
        private const val UNSUPPORTED_CAPABILITY = "YOLO_UNSUPPORTED_CAPABILITY"
        private const val PROVIDER_UNAVAILABLE = "YOLO_PROVIDER_UNAVAILABLE"
        private const val SESSION_OPEN_FAILED = "YOLO_SESSION_OPEN_FAILED"
        private const val DETECT_FAILED = "YOLO_DETECT_FAILED"
        private const val SESSION_CLOSED = "YOLO_SESSION_CLOSED"

    }

}
