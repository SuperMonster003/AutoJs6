package org.autojs.autojs.testing

import org.junit.Assume.assumeTrue
import java.nio.file.Files

/**
 * JUnit assumptions for tests whose code under test detects symbolic links through [java.io.File.getCanonicalFile].
 *
 * Android and Linux resolve symbolic links while canonicalizing, but the Windows JDKs (11 / 17 / 21 measured) keep the
 * link path, so a link that leads outside an approved root looks like an ordinary file inside it. Such tests are skipped
 * on those JVMs instead of failing, and still run where canonicalization resolves links (Linux CI).
 *
 * zh-CN:
 *
 * 被测代码靠 [java.io.File.getCanonicalFile] 识别符号链接的测试所用的 JUnit 前置条件.
 *
 * Android 与 Linux 在求规范路径时会解析符号链接, 而 Windows 上的 JDK (实测 11 / 17 / 21) 保留链接本身的路径, 指向根目录之外的链接看起来就像根目录里的普通文件.
 * 这类测试在这样的 JVM 上跳过而不是失败, 在会解析链接的平台 (Linux CI) 上照常运行.
 */
object SymbolicLinkAssumptions {

    /** `null` when canonicalization resolves both file and directory links, otherwise why it cannot be relied on. */
    private val canonicalFileLimitation: String? by lazy { probeCanonicalFileLimitation() }

    /**
     * Skips the calling test unless symbolic links can be created here and [java.io.File.getCanonicalFile] resolves them.
     * Call it after the test has created its own link, so a failed creation keeps its existing skip.
     *
     * zh-CN: 除非这里能创建符号链接且 [java.io.File.getCanonicalFile] 会解析它们, 否则跳过当前测试. 在测试创建自己的链接之后调用, 链接建不出来时仍按原有逻辑跳过.
     */
    @JvmStatic
    fun assumeCanonicalFileResolvesSymbolicLinks() {
        val limitation = canonicalFileLimitation
        assumeTrue(limitation.orEmpty(), limitation == null)
    }

    private fun probeCanonicalFileLimitation(): String? {
        val directory = Files.createTempDirectory("canonical-symlink-probe")
        val targetFile = Files.createFile(directory.resolve("target.txt"))
        val targetDirectory = Files.createDirectory(directory.resolve("target-dir"))
        val fileLink = directory.resolve("link.txt")
        val directoryLink = directory.resolve("link-dir")
        try {
            try {
                Files.createSymbolicLink(fileLink, targetFile)
                Files.createSymbolicLink(directoryLink, targetDirectory)
            } catch (failure: Exception) {
                return "Symbolic links cannot be created on this host (${failure.javaClass.simpleName}: ${failure.message})"
            }
            val resolvesFileLink = fileLink.toFile().canonicalFile == targetFile.toFile().canonicalFile
            val resolvesDirectoryLink = directoryLink.toFile().canonicalFile == targetDirectory.toFile().canonicalFile
            return if (resolvesFileLink && resolvesDirectoryLink) null else {
                "File.canonicalFile does not resolve symbolic links on this JVM (${System.getProperty("os.name")}, " +
                    "Java ${System.getProperty("java.version")}; Windows JDKs keep the link path), " +
                    "so link containment that relies on it cannot be exercised here"
            }
        } finally {
            listOf(fileLink, directoryLink, targetFile, targetDirectory, directory).forEach { path ->
                runCatching { Files.deleteIfExists(path) }
            }
        }
    }
}
