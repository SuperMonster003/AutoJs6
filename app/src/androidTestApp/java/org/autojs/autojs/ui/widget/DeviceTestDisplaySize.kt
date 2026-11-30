package org.autojs.autojs.ui.widget

import android.os.ParcelFileDescriptor
import android.util.Log
import android.view.Surface
import androidx.test.platform.app.InstrumentationRegistry

/**
 * The size of the display as `wm size` sets it, for tests that resize the window (docs/multi-column/ROADMAP.md P10.1):
 * [width] and [height] are those of the current rotation. [restore] puts the size of before back.
 *
 * zh-CN: `wm size` 所设的显示屏尺寸, 供改变窗口尺寸的测试使用 (docs/multi-column/ROADMAP.md P10.1): [width] 与 [height] 为当前旋转方向的值.
 * [restore] 恢复原来的尺寸.
 */
internal class DeviceTestDisplaySize private constructor(
    val width: Int,
    val height: Int,
    private val swapped: Boolean,
    private val override: String?,
) {

    private var changed = false

    fun set(width: Int, height: Int = this.height) {
        changed = true
        val size = if (swapped) "${height}x$width" else "${width}x$height"
        Log.i("DeviceTestDisplaySize", "wm size $size ${shell("wm size $size")}")
    }

    fun restore() {
        if (!changed) return
        changed = false
        shell(if (override != null) "wm size $override" else "wm size reset")
    }

    companion object {

        // `wm size` takes the size of the natural rotation. zh-CN: `wm size` 取自然旋转方向的尺寸.
        fun read(): DeviceTestDisplaySize {
            val sizes = Regex("(Physical|Override) size: (\\d+x\\d+)").findAll(shell("wm size")).associate { it.groupValues[1] to it.groupValues[2] }
            val override = sizes["Override"]
            val (a, b) = (override ?: sizes.getValue("Physical")).split('x').map { it.toInt() }
            val rotation = shell("settings get system user_rotation").trim().toIntOrNull() ?: Surface.ROTATION_0
            val swapped = rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270
            return if (swapped) DeviceTestDisplaySize(b, a, true, override) else DeviceTestDisplaySize(a, b, false, override)
        }

        private fun shell(command: String): String {
            val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
            return ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes().toString(Charsets.UTF_8) }
        }
    }
}
