package org.autojs.autojs.core.companion

import org.autojs.autojs.core.companion.CompanionPackTestKit.ACE
import org.autojs.autojs.core.companion.CompanionPackTestKit.standardPack
import org.autojs.autojs.core.companion.CompanionPackTestKit.tempDir
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.lang.management.ManagementFactory
import java.lang.management.MemoryType

/**
 * docs/companion/ROADMAP.md P1.2 / P1.3, R5: the heap a read takes does not depend on the size of the pack. A pack
 * with a sparse package of 200 MB is written to the build directory (not kept), verified with every digest and its
 * package extracted; the bytes the test thread allocates meanwhile are compared with those of the same pack with a
 * package of 2 MB, and the peak of the heap is reported.
 *
 * zh-CN: ROADMAP P1.2 / P1.3, R5: 读取占用的堆与包的大小无关. 在构建目录写出含 200 MB 稀疏安装包的伴生包 (不保留), 校验全部摘要并流出该
 * 安装包; 比较测试线程在此期间分配的字节数与安装包为 2 MB 时的差别, 并报告堆的峰值.
 */
class CompanionPackHeapTest {

    @Test
    fun theHeapOfAReadDoesNotGrowWithThePack() {
        val dir = tempDir("heap")
        try {
            val big = measure(dir, "big", 200L * 1024 * 1024)
            val small = measure(dir, "small", 2L * 1024 * 1024)
            println(
                "companion heap: pack ${big.packBytes} bytes; write allocated ${big.writeAllocated}, read allocated ${big.readAllocated} " +
                    "(2 MB package: ${small.writeAllocated} / ${small.readAllocated}); heap peak above the baseline while reading ${big.readPeak} bytes",
            )
            if (big.readAllocated >= 0) {
                assertTrue("read allocated ${big.readAllocated}", big.readAllocated < 8L * 1024 * 1024)
                assertTrue("read ${big.readAllocated} vs ${small.readAllocated}", big.readAllocated - small.readAllocated < 1024L * 1024)
                // Writing measures and then copies every source, a few bytes of garbage per 64 KiB chunk; the package is never on the heap.
                assertTrue("write allocated ${big.writeAllocated}", big.writeAllocated < 8L * 1024 * 1024)
            }
            assertTrue("peak ${big.readPeak}", big.readPeak < 64L * 1024 * 1024)
        } finally {
            dir.deleteRecursively()
        }
    }

    private class Measured(val packBytes: Long, val writeAllocated: Long, val readAllocated: Long, val readPeak: Long)

    private fun measure(dir: File, name: String, apkBytes: Long): Measured {
        val apk = File(dir, "$name.apk")
        RandomAccessFile(apk, "rw").use { it.setLength(apkBytes) }
        val base = CompanionPackWriterTest.draftOf(standardPack())
        val draft = base.copy(plugins = base.plugins.map { if (it.info.packageName == ACE) it.copy(apk = CompanionPackWriter.Source.of(apk, "base.apk")) else it })
        val pack = File(dir, "$name.aj6pack")
        val writeAllocated = allocatedDuring {
            assertTrue(CompanionPackWriter().write(draft, pack) is CompanionPackWriter.Result.Written)
        }
        apk.delete()
        val reader = CompanionPackReader({ FileInputStream(pack) })
        val extracted = File(dir, "$name-extracted.apk")
        val settings = File(dir, "$name-settings.zip")
        System.gc()
        val pools = ManagementFactory.getMemoryPoolMXBeans().filter { it.type == MemoryType.HEAP && it.isValid }
        val baseline = pools.sumOf { it.usage.used }
        pools.forEach { it.resetPeakUsage() }
        val readAllocated = allocatedDuring {
            reader.verify(settings, hashPackages = true)
            reader.session().use { assertEquals(apkBytes, it.extract("plugins/$ACE/base.apk", extracted)) }
        }
        val peak = pools.sumOf { it.peakUsage.used } - baseline
        assertEquals(apkBytes, extracted.length())
        val packBytes = pack.length()
        listOf(pack, extracted, settings).forEach { it.delete() }
        return Measured(packBytes, writeAllocated, readAllocated, peak)
    }

    /** The bytes the current thread allocates in [block], or -1 when the JVM does not tell (HotSpot does). */
    private fun allocatedDuring(block: () -> Unit): Long {
        val bean = ManagementFactory.getThreadMXBean()
        val method = runCatching {
            Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
        }.getOrNull()
        @Suppress("DEPRECATION")
        val id = Thread.currentThread().id
        fun allocated(): Long = method?.let { runCatching { it.invoke(bean, id) as Long }.getOrNull() } ?: -1L
        val before = allocated()
        block()
        val after = allocated()
        return if (before < 0 || after < 0) -1 else after - before
    }
}
