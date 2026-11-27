package org.autojs.autojs.core.plugin.camera

/**
 * A clockwise rotation by a multiple of 90 degrees followed by an optional horizontal mirror of the rotated image, as
 * the affine matrix that `android.graphics.Matrix.setValues` takes (3-Prism Camera roadmap D19, D45). Frames rotate
 * upright by their `rotationDegrees` and mirror as the user sees them; JPEG captures follow their EXIF orientation
 * ([fromExifOrientation]). Pure Kotlin: the JVM tests apply [matrixValues] to the pixel centers of fake frames.
 * zh-CN: 按 90 度整数倍顺时针旋转, 之后可选对旋转后的图像做水平镜像, 以 `android.graphics.Matrix.setValues` 接受的仿射矩阵表示 (3-Prism Camera 路线图
 * D19, D45). 帧按其 `rotationDegrees` 旋正并按用户所见镜像; JPEG 照片按其 EXIF 方向处理 ([fromExifOrientation]). 纯 Kotlin 实现: JVM 测试把
 * [matrixValues] 应用到假帧的像素中心.
 */
data class CameraPixelTransform(
    val rotationDegrees: Int,
    val mirror: Boolean,
) {

    init {
        require(CameraFrameGeometry.isRotation(rotationDegrees)) { "rotation $rotationDegrees is not one of ${CameraFrameGeometry.ROTATION_NAMES}" }
    }

    val isIdentity: Boolean get() = rotationDegrees == 0 && !mirror

    /** Whether the output swaps width and height. zh-CN: 输出是否交换宽高. */
    val swapsSides: Boolean get() = rotationDegrees == 90 || rotationDegrees == 270

    fun outputWidth(width: Int, height: Int): Int = if (swapsSides) height else width

    fun outputHeight(width: Int, height: Int): Int = if (swapsSides) width else height

    /**
     * The 3 x 3 matrix in the order of `Matrix.setValues` (`MSCALE_X`, `MSKEW_X`, `MTRANS_X`, `MSKEW_Y`, `MSCALE_Y`,
     * `MTRANS_Y`, `MPERSP_0`, `MPERSP_1`, `MPERSP_2`) that maps the source rectangle `width x height` onto the output
     * rectangle at the origin.
     * zh-CN: 按 `Matrix.setValues` 顺序排列的 3 x 3 矩阵, 把 `width x height` 的源矩形映射到原点处的输出矩形.
     */
    fun matrixValues(width: Int, height: Int): FloatArray {
        val w = width.toFloat()
        val h = height.toFloat()
        // x' = a * x + b * y + c, y' = d * x + e * y + f (y grows downwards, so a positive angle turns clockwise).
        // zh-CN: x' = a * x + b * y + c, y' = d * x + e * y + f (y 轴向下, 正角度即顺时针).
        var a: Float
        var b: Float
        var c: Float
        val d: Float
        val e: Float
        val f: Float
        when (rotationDegrees) {
            90 -> { a = 0f; b = -1f; c = h; d = 1f; e = 0f; f = 0f }
            180 -> { a = -1f; b = 0f; c = w; d = 0f; e = -1f; f = h }
            270 -> { a = 0f; b = 1f; c = 0f; d = -1f; e = 0f; f = w }
            else -> { a = 1f; b = 0f; c = 0f; d = 0f; e = 1f; f = 0f }
        }
        if (mirror) {
            val outW = outputWidth(width, height).toFloat()
            a = -a
            b = -b
            c = outW - c
        }
        return floatArrayOf(a, b, c, d, e, f, 0f, 0f, 1f)
    }

    /** Where the source pixel ([x], [y]) lands in the output (a discrete reading of [matrixValues]). zh-CN: 源像素 ([x], [y]) 在输出中的位置 ([matrixValues] 的离散形式). */
    fun map(x: Int, y: Int, width: Int, height: Int): Pair<Int, Int> {
        val m = matrixValues(width, height)
        val cx = x + 0.5f
        val cy = y + 0.5f
        val ox = m[0] * cx + m[1] * cy + m[2]
        val oy = m[3] * cx + m[4] * cy + m[5]
        return kotlin.math.floor(ox).toInt() to kotlin.math.floor(oy).toInt()
    }

    companion object {

        val IDENTITY = CameraPixelTransform(0, false)

        /**
         * The transform of an analysis frame: upright by [rotationDegrees] (the turn the frame in the block still needs,
         * 0 once the plugin turned it) unless [upright] is false (roadmap D19), then mirrored when [mirror] is true, so a
         * mirrored frame is mirrored as the user sees it. With [upright] false a frame the plugin turned by
         * [appliedRotationDegrees] turns back to the sensor orientation (the host asks the plugin to turn frames only
         * for upright ones, roadmap appendix D Q66 (a)).
         * zh-CN: 分析帧的变换: 除非 [upright] 为 false, 否则按 [rotationDegrees] (块内帧还需的旋转, 插件旋正后为 0) 旋正 (路线图 D19); [mirror] 为 true
         * 时再镜像, 因此镜像的帧与用户所见一致. [upright] 为 false 时, 插件已旋转 [appliedRotationDegrees] 的帧转回传感器方向 (宿主只在要旋正时请插件
         * 旋转, 路线图附录 D Q66 (a)).
         */
        fun forFrame(rotationDegrees: Int, upright: Boolean, mirror: Boolean, appliedRotationDegrees: Int? = null): CameraPixelTransform =
            CameraPixelTransform(if (upright) rotationDegrees else (360 - (appliedRotationDegrees ?: 0)) % 360, mirror)

        /**
         * The transform that shows a JPEG of EXIF [orientation] (1 - 8) as intended; any other value is 1. The EXIF
         * definitions (row 0 and column 0 of the stored image) become a clockwise rotation and a mirror of the result:
         * 2 mirror, 3 rotate 180, 4 rotate 180 + mirror, 5 rotate 90 + mirror, 6 rotate 90, 7 rotate 270 + mirror,
         * 8 rotate 270.
         * zh-CN: 让 EXIF 方向 [orientation] (1 - 8) 的 JPEG 按原意显示的变换; 其他值按 1 处理. EXIF 的定义 (存储图像第 0 行与第 0 列的位置) 换算为
         * 顺时针旋转加结果镜像: 2 镜像, 3 旋转 180, 4 旋转 180 + 镜像, 5 旋转 90 + 镜像, 6 旋转 90, 7 旋转 270 + 镜像, 8 旋转 270.
         */
        fun fromExifOrientation(orientation: Int): CameraPixelTransform = when (orientation) {
            2 -> CameraPixelTransform(0, true)
            3 -> CameraPixelTransform(180, false)
            4 -> CameraPixelTransform(180, true)
            5 -> CameraPixelTransform(90, true)
            6 -> CameraPixelTransform(90, false)
            7 -> CameraPixelTransform(270, true)
            8 -> CameraPixelTransform(270, false)
            else -> IDENTITY
        }
    }
}
