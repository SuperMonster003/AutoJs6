package org.autojs.autojs.runtime.api.modules.camera

import org.autojs.autojs.core.plugin.camera.CameraAnalysisRequest
import org.autojs.autojs.core.plugin.camera.CameraCaptureRequest
import org.autojs.autojs.core.plugin.camera.CameraErrorMapper
import org.autojs.autojs.core.plugin.camera.CameraFocusRequest
import org.autojs.autojs.core.plugin.camera.CameraOpenRequest
import org.autojs.autojs.core.plugin.camera.CameraPluginException
import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.autojs.plugin.camera.api.CameraLimits
import java.io.File

/** A script value that is neither a primitive nor a plain object (a function, a Java object). zh-CN: 既非原始值也非普通对象的脚本值 (函数, Java 对象). */
internal class CameraScriptOpaque(val description: String) {
    override fun toString() = description
}

/**
 * The analysis settings a session starts [CameraSession.analyze] with, from the options of `camera.open` (roadmap
 * appendix A.2): `analyze` options override them one by one. A size or frame rate the script left out stays null and is
 * not sent, so the plugin fills it in from the session and its own settings (3-Prism Camera roadmap Q41 (b)).
 * zh-CN: 会话执行 [CameraSession.analyze] 时的分析设置, 来自 `camera.open` 的选项 (路线图附录 A.2): `analyze` 的选项逐项覆盖它们. 脚本未给出的尺寸或帧率
 * 保持为 null 且不发送, 由插件按会话与自身设置补齐 (3-Prism Camera 路线图 Q41 (b)).
 */
internal data class CameraSessionDefaults(
    val width: Int? = null,
    val height: Int? = null,
    val fps: Int? = null,
    val upright: Boolean = true,
    val mirror: Boolean = false,
)

internal data class CameraOpenOptions(val request: CameraOpenRequest, val defaults: CameraSessionDefaults)

/**
 * `camera.capture(options)` (roadmap appendix A.1): with [ui] the viewfinder of the plugin takes the picture ([capture]
 * carries `facing` / `cameraId`), otherwise a session of [open] takes it and closes again (unless the script holds one).
 * zh-CN: `camera.capture(options)` (路线图附录 A.1): [ui] 为 true 时由插件的取景页拍照 ([capture] 带 `facing` / `cameraId`), 否则由 [open] 打开的会话
 * 拍照后关闭 (脚本持有会话时除外).
 */
internal data class CameraModuleCapture(val ui: Boolean, val open: CameraOpenRequest, val capture: CameraCaptureRequest, val lensGiven: Boolean)

/**
 * Checks the options of the `camera` scripting API (3-Prism Camera roadmap appendix A.1 - A.3) on the host before any
 * plugin call: an option tree (see [CameraScriptCalls.tree]) becomes the request types of [org.autojs.autojs.core.plugin.camera].
 * Unknown keys, wrong types and values out of [CameraLimits] are `INVALID_ARGUMENT`; `resolution` is `"WIDTHxHEIGHT"`;
 * `path` is resolved against the working directory of the script by [resolvePath]. Pure Kotlin for the JVM tests.
 *
 * zh-CN: 在任何插件调用之前于宿主检查 `camera` 脚本 API 的选项 (3-Prism Camera 路线图附录 A.1 - A.3): 选项树 (见 [CameraScriptCalls.tree]) 转为
 * [org.autojs.autojs.core.plugin.camera] 的请求类型. 未知键, 类型错误与超出 [CameraLimits] 的值为 `INVALID_ARGUMENT`; `resolution` 为
 * `"WIDTHxHEIGHT"`; `path` 由 [resolvePath] 按脚本工作目录解析. 纯 Kotlin 实现, 供 JVM 测试使用.
 */
internal class CameraScriptOptions(private val resolvePath: (String) -> String = { it }) {

    fun open(tree: Any?): CameraOpenOptions {
        val options = objectOf(tree, "camera.open", OPEN_KEYS)
        val lens = lens(options, "camera.open")
        val size = resolution(options, "camera.open")
        val fps = int(options, KEY_FPS, "camera.open")
        val request = CameraOpenRequest(
            facing = lens.first,
            cameraId = lens.second,
            width = size?.first,
            height = size?.second,
            fps = fps,
            flashMode = flashMode(options, "camera.open"),
        )
        request.validated()
        val defaults = CameraSessionDefaults(
            width = size?.first,
            height = size?.second,
            fps = fps,
            upright = bool(options, KEY_UPRIGHT, "camera.open") ?: true,
            mirror = bool(options, KEY_MIRROR, "camera.open") ?: false,
        )
        return CameraOpenOptions(request, defaults)
    }

    fun analyze(tree: Any?, defaults: CameraSessionDefaults): CameraAnalysisRequest {
        val options = objectOf(tree, "analyze", ANALYZE_KEYS)
        val size = resolution(options, "analyze")
        val request = CameraAnalysisRequest(
            width = size?.first ?: defaults.width,
            height = size?.second ?: defaults.height,
            fps = int(options, KEY_FPS, "analyze") ?: defaults.fps,
            upright = bool(options, KEY_UPRIGHT, "analyze") ?: defaults.upright,
            mirror = bool(options, KEY_MIRROR, "analyze") ?: defaults.mirror,
        )
        return request.validated()
    }

    /** `session.capture(options)`: the camera is that of the session. zh-CN: `session.capture(options)`: 相机为会话的相机. */
    fun sessionCapture(tree: Any?): CameraCaptureRequest {
        val options = objectOf(tree, "capture", SESSION_CAPTURE_KEYS)
        return captureRequest(options, "capture", facing = null, cameraId = null)
    }

    fun moduleCapture(tree: Any?): CameraModuleCapture {
        val options = objectOf(tree, "camera.capture", MODULE_CAPTURE_KEYS)
        val ui = bool(options, KEY_UI, "camera.capture") ?: false
        val lens = lens(options, "camera.capture")
        val lensGiven = options.containsKey(KEY_FACING) || options.containsKey(KEY_ID)
        val capture = if (ui) {
            captureRequest(options, "camera.capture", lens.first, lens.second)
        } else {
            captureRequest(options, "camera.capture", facing = null, cameraId = null)
        }
        val open = CameraOpenRequest(facing = lens.first, cameraId = lens.second)
        open.validated()
        return CameraModuleCapture(ui, open, capture, lensGiven)
    }

    fun focus(x: Any?, y: Any?, tree: Any?): CameraFocusRequest {
        val options = objectOf(tree, "focusAt", FOCUS_KEYS)
        val request = CameraFocusRequest(
            x = coordinate(x, "x"),
            y = coordinate(y, "y"),
            size = number(options, KEY_SIZE, "focusAt")?.toFloat() ?: CameraLimits.DEFAULT_FOCUS_SIZE,
            autoCancelMillis = long(options, KEY_AUTO_CANCEL_MILLIS, "focusAt") ?: CameraLimits.DEFAULT_FOCUS_AUTO_CANCEL_MILLIS,
        )
        return request.validated()
    }

    /** `preview(view, options)` takes no option yet; the object is accepted for later keys. zh-CN: `preview(view, options)` 暂无选项; 接受对象以备将来的键. */
    fun preview(tree: Any?) {
        objectOf(tree, "preview", emptySet())
    }

    // ------------------------------------------------------------------ values

    fun flashModeValue(value: Any?, label: String): String {
        val mode = value as? String ?: throw invalid("$label must be one of ${CameraContract.FLASH_MODES.joinToString()}, got ${describe(value)}")
        if (mode !in CameraContract.FLASH_MODES) throw invalid("$label \"$mode\" is not one of ${CameraContract.FLASH_MODES.joinToString()}")
        return mode
    }

    fun booleanValue(value: Any?, label: String): Boolean = value as? Boolean ?: throw invalid("$label must be a boolean, got ${describe(value)}")

    fun numberValue(value: Any?, label: String): Double {
        val number = value as? Double ?: throw invalid("$label must be a number, got ${describe(value)}")
        if (!number.isFinite()) throw invalid("$label must be a finite number, got $number")
        return number
    }

    fun intValue(value: Any?, label: String): Int {
        val number = numberValue(value, label)
        if (number != Math.floor(number) || number < Int.MIN_VALUE || number > Int.MAX_VALUE) throw invalid("$label must be an integer, got ${describe(value)}")
        return number.toInt()
    }

    // ------------------------------------------------------------------ plumbing

    private fun captureRequest(options: Map<String, Any?>, label: String, facing: String?, cameraId: String?): CameraCaptureRequest {
        val size = resolution(options, label)
        val path = options[KEY_PATH]?.let { value ->
            val text = value as? String ?: throw invalid("$label: path must be a string, got ${describe(value)}")
            if (text.isBlank()) throw invalid("$label: path is blank")
            File(resolvePath(text))
        }
        val request = CameraCaptureRequest(
            quality = int(options, KEY_QUALITY, label) ?: CameraLimits.DEFAULT_QUALITY,
            flashMode = flashMode(options, label),
            width = size?.first,
            height = size?.second,
            mirror = bool(options, KEY_MIRROR, label) ?: false,
            path = path,
            facing = facing,
            cameraId = cameraId,
        )
        return request.validated()
    }

    private fun lens(options: Map<String, Any?>, label: String): Pair<String?, String?> {
        val facing = options[KEY_FACING]?.let { value ->
            val text = value as? String ?: throw invalid("$label: facing must be a string, got ${describe(value)}")
            if (text !in SCRIPT_FACINGS) throw invalid("$label: facing \"$text\" is not one of ${SCRIPT_FACINGS.joinToString()}")
            text
        }
        val id = options[KEY_ID]?.let { value ->
            val text = value as? String ?: throw invalid("$label: id must be a string, got ${describe(value)}")
            if (text.isBlank()) throw invalid("$label: id is blank")
            text
        }
        if (facing != null && id != null) throw invalid("$label: facing and id exclude each other")
        // Neither given: no key is sent and the plugin opens the camera of its settings (3-Prism Camera roadmap Q41 (b)).
        // zh-CN: 两者都未给出时不发送键, 由插件打开其设置中的相机 (3-Prism Camera 路线图 Q41 (b)).
        return facing to id
    }

    private fun resolution(options: Map<String, Any?>, label: String): Pair<Int, Int>? {
        val value = options[KEY_RESOLUTION] ?: return null
        val text = value as? String ?: throw invalid("$label: resolution must be a string like \"640x480\", got ${describe(value)}")
        return parseResolution(text) ?: throw invalid("$label: resolution \"$text\" is not of the form \"WIDTHxHEIGHT\"")
    }

    private fun flashMode(options: Map<String, Any?>, label: String): String? =
        options[KEY_FLASH_MODE]?.let { flashModeValue(it, "$label: flashMode") }

    private fun bool(options: Map<String, Any?>, key: String, label: String): Boolean? =
        options[key]?.let { booleanValue(it, "$label: $key") }

    private fun number(options: Map<String, Any?>, key: String, label: String): Double? =
        options[key]?.let { numberValue(it, "$label: $key") }

    private fun int(options: Map<String, Any?>, key: String, label: String): Int? =
        options[key]?.let { intValue(it, "$label: $key") }

    private fun long(options: Map<String, Any?>, key: String, label: String): Long? = options[key]?.let { value ->
        val number = numberValue(value, "$label: $key")
        if (number != Math.floor(number)) throw invalid("$label: $key must be an integer, got ${describe(value)}")
        number.toLong()
    }

    private fun coordinate(value: Any?, label: String): Float = numberValue(value, "focusAt: $label").toFloat()

    private fun objectOf(tree: Any?, label: String, keys: Set<String>): Map<String, Any?> {
        val options = when (tree) {
            null -> return emptyMap()
            is Map<*, *> -> tree.entries.associate { (key, value) -> key.toString() to value }
            else -> throw invalid("$label: options must be an object, got ${describe(tree)}")
        }
        val unknown = options.keys.filter { it !in keys }
        if (unknown.isNotEmpty()) {
            val known = if (keys.isEmpty()) "none" else keys.sorted().joinToString()
            throw invalid("$label: unknown option${if (unknown.size > 1) "s" else ""} ${unknown.joinToString()} (known: $known)")
        }
        return options.filterValues { it != null }
    }

    companion object {

        const val KEY_FACING = "facing"
        const val KEY_ID = "id"
        const val KEY_RESOLUTION = "resolution"
        const val KEY_FPS = "fps"
        const val KEY_UPRIGHT = "upright"
        const val KEY_MIRROR = "mirror"
        const val KEY_FLASH_MODE = "flashMode"
        const val KEY_PATH = "path"
        const val KEY_QUALITY = "quality"
        const val KEY_UI = "ui"
        const val KEY_SIZE = "size"
        const val KEY_AUTO_CANCEL_MILLIS = "autoCancelMillis"

        /** The facings a script may ask for; `external` cameras are opened by `id` (roadmap appendix A.2). zh-CN: 脚本可请求的朝向; `external` 相机按 `id` 打开 (路线图附录 A.2). */
        val SCRIPT_FACINGS = listOf(CameraContract.FACING_BACK, CameraContract.FACING_FRONT)

        val OPEN_KEYS = setOf(KEY_FACING, KEY_ID, KEY_RESOLUTION, KEY_FPS, KEY_UPRIGHT, KEY_MIRROR, KEY_FLASH_MODE)
        val ANALYZE_KEYS = setOf(KEY_RESOLUTION, KEY_FPS, KEY_UPRIGHT, KEY_MIRROR)
        val SESSION_CAPTURE_KEYS = setOf(KEY_PATH, KEY_QUALITY, KEY_FLASH_MODE, KEY_RESOLUTION, KEY_MIRROR)
        val MODULE_CAPTURE_KEYS = SESSION_CAPTURE_KEYS + setOf(KEY_UI, KEY_FACING, KEY_ID)
        val FOCUS_KEYS = setOf(KEY_SIZE, KEY_AUTO_CANCEL_MILLIS)

        private val RESOLUTION = Regex("""^\s*(\d{1,5})\s*[xX]\s*(\d{1,5})\s*$""")

        fun parseResolution(text: String): Pair<Int, Int>? {
            val match = RESOLUTION.matchEntire(text) ?: return null
            val width = match.groupValues[1].toInt()
            val height = match.groupValues[2].toInt()
            return if (width > 0 && height > 0) width to height else null
        }

        fun invalid(message: String, limit: Long? = null): CameraPluginException =
            CameraErrorMapper.failure(CameraErrorCodes.INVALID_ARGUMENT, message, limit = limit)

        fun describe(value: Any?): String = when (value) {
            null -> "null"
            is String -> "\"$value\""
            is Double -> if (value == Math.floor(value) && value.isFinite()) value.toLong().toString() else value.toString()
            is Boolean -> value.toString()
            is Map<*, *> -> "an object"
            is List<*> -> "an array"
            is CameraScriptOpaque -> value.description
            else -> value.javaClass.simpleName
        }
    }
}
