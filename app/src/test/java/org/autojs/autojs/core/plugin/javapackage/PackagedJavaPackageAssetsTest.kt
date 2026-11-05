package org.autojs.autojs.core.plugin.javapackage

import org.autojs.autojs.core.plugin.javapackage.PluginJavaPackageState.Packaged
import org.autojs.autojs.core.plugin.javapackage.PluginJavaPackageState.Reason
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.InputStream

/**
 * Java Libraries roadmap P2.2 (D14): a packaged app extracts the payload it carries on first use, verifies it by SHA-256 and
 * size, keeps it read-only and extracts it again when the copy no longer matches.
 * zh-CN: Java Libraries ROADMAP P2.2 (D14): 打包应用在首次使用时解出带入的载荷, 按 SHA-256 与大小校验, 保持只读, 副本不再匹配时重新解出.
 */
class PackagedJavaPackageAssetsTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val packageName = "io.github.supermonster003.autojs6.plugin.java.libraries"

    private val dir by lazy { File(temporaryFolder.root, "no_backup/java-packages") }

    @After
    fun makeWritable() {
        // Read-only files cannot be deleted on Windows.
        // zh-CN: Windows 上无法删除只读文件.
        temporaryFolder.root.walkTopDown().forEach { it.setWritable(true) }
    }

    private fun descriptor(bytes: ByteArray, sha256: String = PackagedJavaPackages.sha256(bytes)) = PackagedJavaPackages.Descriptor(
        packageName = packageName,
        title = "Java Libraries",
        exports = setOf("org.apache.commons.lang3", "org.apache.commons.io"),
        versionName = "1.0.0",
        versionCode = 7L,
        sha256 = sha256,
        size = bytes.size.toLong(),
    )

    private fun payload(seed: Int) = ByteArray(100_000) { (it * 31 + seed).toByte() }

    private fun leftovers() = dir.listFiles().orEmpty().map { it.name }.filter { it.endsWith(".tmp") }

    @Test
    fun extractsOnFirstUseAndReusesTheVerifiedCopy() {
        val bytes = payload(1)
        val descriptor = descriptor(bytes)
        var opened = 0
        val file = PackagedJavaPackageAssets.extract(dir, descriptor) { opened++; bytes.inputStream() }!!
        assertEquals(File(dir, "$packageName.zip"), file)
        assertArrayEquals(bytes, file.readBytes())
        assertFalse(file.canWrite())
        assertTrue(PackagedJavaPackageAssets.matches(file, descriptor))
        assertEquals(1, opened)

        val again = PackagedJavaPackageAssets.extract(dir, descriptor) { error("the verified copy is reused") }
        assertEquals(file, again)
        assertFalse(file.canWrite())
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun extractsAgainWhenTheCopyNoLongerMatches() {
        val bytes = payload(2)
        val descriptor = descriptor(bytes)
        val file = PackagedJavaPackageAssets.extract(dir, descriptor) { bytes.inputStream() }!!

        // A damaged copy of the same size.
        // zh-CN: 大小相同但已损坏的副本.
        file.setWritable(true)
        file.writeBytes(bytes.copyOf().also { it[50_000] = (it[50_000] + 1).toByte() })
        file.setReadOnly()
        assertFalse(PackagedJavaPackageAssets.matches(file, descriptor))
        assertArrayEquals(bytes, PackagedJavaPackageAssets.extract(dir, descriptor) { bytes.inputStream() }!!.readBytes())
        assertFalse(file.canWrite())

        // An updated app carries another payload.
        // zh-CN: 更新后的应用带入了另一份载荷.
        val updated = payload(3) + byteArrayOf(1, 2, 3)
        val replaced = PackagedJavaPackageAssets.extract(dir, descriptor(updated)) { updated.inputStream() }!!
        assertEquals(file, replaced)
        assertArrayEquals(updated, replaced.readBytes())
        assertFalse(replaced.canWrite())
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun anAssetThatDoesNotMatchItsDescriptorIsRejected() {
        val bytes = payload(4)
        val wrongSha = descriptor(bytes, sha256 = PackagedJavaPackages.sha256(payload(5)))
        assertNull(PackagedJavaPackageAssets.extract(dir, wrongSha) { bytes.inputStream() })
        assertFalse(File(dir, "$packageName.zip").exists())

        // Longer and shorter than the descriptor says; reading stops once the size is passed.
        // zh-CN: 比说明中更长与更短; 超过大小后停止读取.
        var read = 0L
        val endless = object : InputStream() {
            override fun read(): Int = 0.also { read++ }
            override fun read(b: ByteArray, off: Int, len: Int): Int = len.also { read += it }
        }
        assertNull(PackagedJavaPackageAssets.extract(dir, descriptor(bytes)) { endless })
        assertTrue(read <= bytes.size + DEFAULT_BUFFER_SIZE)
        assertNull(PackagedJavaPackageAssets.extract(dir, descriptor(bytes)) { bytes.copyOf(bytes.size - 1).inputStream() })
        assertFalse(File(dir, "$packageName.zip").exists())
        assertEquals(emptyList<String>(), leftovers())

        // A verified copy stays when a later asset does not match.
        // zh-CN: 之后的资源不匹配时, 已校验的副本保持不变.
        val file = PackagedJavaPackageAssets.extract(dir, descriptor(bytes)) { bytes.inputStream() }!!
        file.setWritable(true)
        file.writeBytes(payload(6))
        assertNull(PackagedJavaPackageAssets.extract(dir, descriptor(bytes)) { payload(7).inputStream() })
        assertArrayEquals(payload(6), file.readBytes())
    }

    @Test
    fun aPackagedCopyServesTheEntriesItExports() {
        val packaged = Packaged(versionCode = 7L, versionName = "1.0.0", exports = setOf("org.apache.commons.lang3"), sha256 = "0".repeat(64))
        val entries = PluginJavaPackageCatalog.ENTRIES.filter { it.packageName == packageName }.associateBy { it.prefix }
        assertNull(packaged.unavailableReason(entries.getValue("org.apache.commons.lang3")))
        assertEquals(Reason.INCOMPATIBLE, packaged.unavailableReason(entries.getValue("org.apache.commons.io")))
        assertNotEquals(packaged, packaged.copy(sha256 = "1".repeat(64)))
    }

}
