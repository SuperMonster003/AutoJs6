package org.autojs.autojs.core.plugin.center

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.core.graphics.drawable.toBitmap
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * A plugin icon at the size it is shown in pixels, for the small icon before the title of a narrower Plugin Center cell
 * (docs/plugin-center/ROADMAP.md section 9, T112). The icons come as bitmaps of the large icon (192 px on a phone), and
 * the renderer shrinking one of them 3.5 times on its own draws thin strokes far too pale; halving the bitmap step by step
 * averages every pixel instead (each halving with filtering is a box filter), so the small icon keeps the weight of the
 * large one. Other drawables (vectors) are drawn at the size directly.
 * zh-CN: 按显示像素尺寸生成的插件图标, 用于较窄插件中心单元格标题前的小图标 (docs/plugin-center/ROADMAP.md 第 9 节, T112). 图标是大图标的位图
 * (手机上为 192 px), 由渲染器自行缩小约 3.5 倍时细笔画会显得过浅; 逐级减半 (每次带过滤的减半都是方框滤波) 会对每个像素取平均, 小图标因此与大图标
 * 的深浅一致. 其他图片 (矢量图) 直接按该尺寸绘制.
 */
internal object PluginIconScaling {

    /** [drawable] as a bitmap whose shorter side is [sizePx], or null when it cannot be drawn. zh-CN: 短边为 [sizePx] 的位图, 无法绘制时为 null. */
    fun scaledTo(drawable: Drawable, sizePx: Int): Bitmap? {
        if (sizePx <= 0) return null
        val source = (drawable as? BitmapDrawable)?.bitmap?.takeUnless { it.isRecycled }
            ?: return runCatching { drawable.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888) }.getOrNull()
        return runCatching { scaledTo(source, sizePx) }.getOrNull()
    }

    /** [source] with its shorter side at [sizePx], halved step by step first. zh-CN: 先逐级减半, 再缩放到短边为 [sizePx]. */
    fun scaledTo(source: Bitmap, sizePx: Int): Bitmap {
        val scale = sizePx.toFloat() / minOf(source.width, source.height)
        val targetWidth = max(1, (source.width * scale).roundToInt())
        val targetHeight = max(1, (source.height * scale).roundToInt())
        var current = if (source.config == Bitmap.Config.HARDWARE) source.copy(Bitmap.Config.ARGB_8888, false) else source
        while (current.width / 2 >= targetWidth && current.height / 2 >= targetHeight) {
            current = Bitmap.createScaledBitmap(current, current.width / 2, current.height / 2, true)
        }
        if (current.width != targetWidth || current.height != targetHeight) {
            current = Bitmap.createScaledBitmap(current, targetWidth, targetHeight, true)
        }
        // Never hand out the source itself: it may belong to the image loader. zh-CN: 不直接交出源位图: 它可能属于图片加载器.
        return if (current === source) source.copy(Bitmap.Config.ARGB_8888, false) else current
    }
}
