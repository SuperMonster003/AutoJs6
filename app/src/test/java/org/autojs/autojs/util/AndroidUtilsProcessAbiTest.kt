package org.autojs.autojs.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Process ABI helpers for the OpenCV loader and the plugin center (docs/feedback-680/ROADMAP.md P27.2, Q161).
 *
 * zh-CN: OpenCV 加载器与插件中心使用的进程 ABI 辅助函数 (docs/feedback-680/ROADMAP.md P27.2, Q161).
 */
class AndroidUtilsProcessAbiTest {

    @Test
    fun `instruction set comes from the last segment of the native library directory`() {
        assertEquals("x86_64", AndroidUtils.processInstructionSet("/data/app/~~abc==/org.autojs.autojs6-def==/lib/x86_64"))
        assertEquals("arm64", AndroidUtils.processInstructionSet("/data/app/~~abc==/org.autojs.autojs6-def==/lib/arm64/"))
        assertEquals("arm", AndroidUtils.processInstructionSet("/data/app/org.autojs.autojs6-1/lib/arm"))
        assertEquals("x86", AndroidUtils.processInstructionSet("/data/app/org.autojs.autojs6-1/lib/x86"))
    }

    @Test
    fun `directories that do not name an instruction set give null`() {
        listOf(null, "", "/", "/system/lib64", "/system/lib", "/data/app/org.autojs.autojs6-1/lib/arm64-v8a").forEach { dir ->
            assertNull(dir.toString(), AndroidUtils.processInstructionSet(dir))
        }
    }

    @Test
    fun `process ABIs move to the front of a device ABI list`() {
        assertEquals(listOf("x86_64", "arm64-v8a", "x86", "armeabi-v7a"), AndroidUtils.preferProcessAbis(listOf("arm64-v8a", "x86_64", "x86", "armeabi-v7a"), "x86_64"))
        assertEquals(listOf("arm64-v8a", "x86_64"), AndroidUtils.preferProcessAbis(listOf("x86_64", "arm64-v8a"), "arm64"))
        assertEquals(listOf("armeabi-v7a", "armeabi", "x86"), AndroidUtils.preferProcessAbis(listOf("x86", "armeabi", "armeabi-v7a"), "arm"))
        assertEquals(listOf("arm64-v8a", "armeabi-v7a"), AndroidUtils.preferProcessAbis(listOf("arm64-v8a", "armeabi-v7a"), "arm64"))
        assertEquals(listOf("arm64-v8a", "x86_64"), AndroidUtils.preferProcessAbis(listOf("arm64-v8a", "x86_64"), null))
        assertEquals(listOf("arm64-v8a"), AndroidUtils.preferProcessAbis(listOf("arm64-v8a"), "x86_64"))
    }

    @Test
    fun `machine names map to ABIs`() {
        assertEquals("x86_64", AndroidUtils.abiOfMachine("x86_64"))
        assertEquals("x86_64", AndroidUtils.abiOfMachine("amd64"))
        assertEquals("x86", AndroidUtils.abiOfMachine("i686"))
        assertEquals("arm64-v8a", AndroidUtils.abiOfMachine("aarch64"))
        assertEquals("armeabi-v7a", AndroidUtils.abiOfMachine("armv8l"))
        assertEquals("armeabi-v7a", AndroidUtils.abiOfMachine("armv7l"))
        assertNull(AndroidUtils.abiOfMachine(null))
        assertNull(AndroidUtils.abiOfMachine("sparc64"))
    }

    @Test
    fun `ABI families separate ARM from x86`() {
        assertTrue(AndroidUtils.isDifferentAbiFamily("arm64-v8a", "x86_64"))
        assertTrue(AndroidUtils.isDifferentAbiFamily("armeabi-v7a", "x86"))
        assertFalse(AndroidUtils.isDifferentAbiFamily("arm64-v8a", "armeabi-v7a"))
        assertFalse(AndroidUtils.isDifferentAbiFamily("x86_64", "x86"))
    }
}
