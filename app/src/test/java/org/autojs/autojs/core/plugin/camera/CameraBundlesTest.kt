package org.autojs.autojs.core.plugin.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Whole numbers of plugin Bundles (`docs/dev/camera-plugin-protocol-v1.md`, "Frame transport"): zero and negative values
 * are kept, since frame block 0 and a negative exposure index are ordinary values, and every numeric type a Bundle can
 * carry is read; anything else reads as missing.
 * zh-CN: 插件 Bundle 中的整数 (协议文档 "Frame transport" 一节): 零与负数照常保留, 因为第 0 块的帧与负的曝光索引都是普通取值; Bundle 可携带的各种数字
 * 类型都能读取, 其他值视为缺失.
 */
class CameraBundlesTest {

    @Test
    fun zeroAndNegativeValuesAreKept() {
        assertEquals(0L, CameraBundles.wholeNumber(0))
        assertEquals(0L, CameraBundles.wholeNumber(0L))
        assertEquals(-2L, CameraBundles.wholeNumber(-2))
        assertEquals(-2L, CameraBundles.wholeNumber("-2"))
    }

    @Test
    fun everyNumericTypeOfABundleIsRead() {
        assertEquals(2L, CameraBundles.wholeNumber(2))
        assertEquals(1_700_000_000_123L, CameraBundles.wholeNumber(1_700_000_000_123L))
        assertEquals(3L, CameraBundles.wholeNumber(3.toShort()))
        assertEquals(4L, CameraBundles.wholeNumber(4.toByte()))
        assertEquals(5L, CameraBundles.wholeNumber(5.9))
        assertEquals(6L, CameraBundles.wholeNumber(6.0f))
        assertEquals(7L, CameraBundles.wholeNumber("7"))
    }

    @Test
    fun otherValuesReadAsMissing() {
        assertNull(CameraBundles.wholeNumber(null))
        assertNull(CameraBundles.wholeNumber("seven"))
        assertNull(CameraBundles.wholeNumber(""))
        assertNull(CameraBundles.wholeNumber(true))
        assertNull(CameraBundles.wholeNumber(intArrayOf(1)))
    }
}
