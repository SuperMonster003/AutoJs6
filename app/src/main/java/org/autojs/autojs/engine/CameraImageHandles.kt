package org.autojs.autojs.engine

import android.graphics.Bitmap
import org.autojs.autojs.runtime.api.modules.camera.CameraScriptOptions
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * The image handles [RuntimeCameraBridge] handed out (frames and pictures) and their `camera.recycle` (3-Prism Camera
 * appendix D Q31 (b)): Bun's facade frees every frame under the camera grant alone instead of the image grants.
 *
 * `recycle(image)` takes the handle object of `images.recycle` (`__autojs6ImageHandle` or `id`) and answers true:
 * - a handle this bridge issued is recycled;
 * - a handle that is no longer active (recycled before, by either domain, or unknown) is left alone, as `images.recycle`
 *   does, so recycling twice is harmless;
 * - an active handle of another domain (a screenshot, a decoded file, ...) fails with `INVALID_ARGUMENT`: the camera grant
 *   frees camera images only;
 * - a value that is not a handle object fails with `INVALID_ARGUMENT`.
 *
 * Handles recycled through `images.recycle` (Node frees frames that way) stay in [issued] until a pruning pass, which runs
 * whenever the set has doubled since the last one and keeps only the active ids, so the set stays within twice the active
 * camera handles of the execution.
 *
 * zh-CN: [RuntimeCameraBridge] 发出的图像句柄 (帧与照片) 及其 `camera.recycle` (3-Prism Camera 附录 D Q31 (b)): Bun 门面只凭相机授权回收每一帧, 不再需要图像授权.
 *
 * `recycle(image)` 接受与 `images.recycle` 相同的句柄对象 (`__autojs6ImageHandle` 或 `id`), 返回 true:
 * - 本桥发出的句柄被回收;
 * - 已失效的句柄 (此前已由任一域回收, 或未知) 不做处理, 同 `images.recycle`, 所以重复回收无害;
 * - 其他域的有效句柄 (截图, 解码的文件等) 以 `INVALID_ARGUMENT` 失败: 相机授权只回收相机的图像;
 * - 不是句柄对象的值以 `INVALID_ARGUMENT` 失败.
 *
 * 经 `images.recycle` 回收的句柄 (Node 这样回收帧) 留在 [issued] 中直到下一次清理; 集合自上次清理后翻倍时清理一次, 只保留有效的 id, 因此集合不超过本次执行有效相机句柄数的两倍.
 */
internal class CameraImageHandles(private val images: NodeBridgePluginModules.Images) {

    private val issued: MutableSet<String> = ConcurrentHashMap.newKeySet()

    @Volatile
    private var pruneAt = PRUNE_FLOOR

    /** Registers [bitmap] as a handle of the execution issued by this bridge. zh-CN: 把 [bitmap] 登记为本桥发出的本次执行句柄. */
    fun register(bitmap: Bitmap, source: String): JSONObject = issue(images.register(bitmap, source))

    /** Remembers [handle] as issued by this bridge and answers it. zh-CN: 记下 [handle] 为本桥发出并返回它. */
    fun issue(handle: JSONObject): JSONObject {
        idOf(handle)?.let { id ->
            issued += id
            if (issued.size > pruneAt) prune()
        }
        return handle
    }

    /** `camera.recycle(image)`, see the class comment. zh-CN: `camera.recycle(image)`, 见类注释. */
    fun recycle(value: Any?): Boolean {
        val id = idOf(value) ?: throw CameraScriptOptions.invalid("camera.recycle takes an image handle, got ${describe(value)}")
        if (issued.remove(id)) {
            images.recycle(id)
            return true
        }
        if (images.isActive(id)) {
            throw CameraScriptOptions.invalid("camera.recycle only frees the camera frames and pictures of this execution; recycle other images with images.recycle")
        }
        return true
    }

    /** The number of remembered ids (tests). zh-CN: 记下的 id 数 (测试用). */
    internal val size: Int get() = issued.size

    private fun prune() {
        issued.removeIf { !images.isActive(it) }
        pruneAt = maxOf(PRUNE_FLOOR, issued.size * 2)
    }

    companion object {
        /** The fewest ids kept before a pruning pass. zh-CN: 触发清理前至少保留的 id 数. */
        internal const val PRUNE_FLOOR = 64

        private fun idOf(value: Any?): String? {
            if (value !is JSONObject) return null
            return value.optString(HANDLE_KEY).takeIf { it.isNotBlank() && value.opt(HANDLE_KEY) is String }
                ?: value.optString(ID_KEY).takeIf { it.isNotBlank() && value.opt(ID_KEY) is String }
        }

        private fun describe(value: Any?): String = when (value) {
            null, JSONObject.NULL -> "null"
            is JSONObject -> "an object without an image handle id"
            is JSONArray -> "an array"
            is Number -> CameraScriptOptions.describe(value.toDouble())
            else -> CameraScriptOptions.describe(value)
        }

        private const val HANDLE_KEY = "__autojs6ImageHandle"
        private const val ID_KEY = "id"
    }
}
