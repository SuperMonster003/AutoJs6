package org.autojs.autojs.core.plugin.explorer.archive

import org.autojs.plugin.explorer.api.ExplorerActionProtocol
import org.autojs.plugin.explorer.api.ExplorerArchiveMutationKeys
import org.autojs.plugin.explorer.api.ExplorerArchiveOpenKeys
import org.autojs.plugin.explorer.api.ExplorerArchiveOperationKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 3-Tally Sheet Q288 (c): an archive plugin may send one sentence for the user with a failure (`errorUserMessage` in the open,
 * extraction and mutation failure Bundles). The host reads it whatever protocol version the plugin declares, cleans it and
 * ignores it when it is empty, longer than the protocol limit or more than two toast lines; the failure data carry it.
 * The JVM cannot build Bundles, so the three parse sites are checked in their source and on the emulator.
 *
 * zh-CN: 3-Tally Sheet Q288 (c): 压缩包插件可以随失败发来一句给用户看的话 (打开, 解压与变更失败 Bundle 中的 `errorUserMessage`).
 * 宿主不看插件声明的协议版本都会读取, 清洗后为空, 超过协议上限或在 toast 中超过两行时整句不用; 失败数据带上它.
 * JVM 无法构造 Bundle, 三处解析在源码中核对, 并在模拟器上验证.
 */
class ExplorerArchiveUserMessageTest {

    @Test
    fun theKeyHasOneNameInTheThreeFailureBundles() {
        assertEquals("errorUserMessage", ExplorerArchiveOpenKeys.ERROR_USER_MESSAGE)
        assertEquals(ExplorerArchiveOpenKeys.ERROR_USER_MESSAGE, ExplorerArchiveOperationKeys.ERROR_USER_MESSAGE)
        assertEquals(ExplorerArchiveOpenKeys.ERROR_USER_MESSAGE, ExplorerArchiveMutationKeys.ERROR_USER_MESSAGE)
        assertEquals(120, ExplorerActionProtocol.MAX_ARCHIVE_USER_MESSAGE_LENGTH)
        // The key is optional; reading it needs no new protocol version. zh-CN: 这个键是可选的, 读取它不需要新的协议版本.
        assertEquals(28, ExplorerActionProtocol.VERSION)
    }

    @Test
    fun sanitizingCleansTheSentenceAndRejectsWhatCannotBeShown() {
        assertNull(ExplorerArchiveUserMessage.sanitize(null))
        assertNull(ExplorerArchiveUserMessage.sanitize(""))
        assertNull(ExplorerArchiveUserMessage.sanitize(" \t\n \u0007 \u200B "))
        assertEquals("The archive is damaged.", ExplorerArchiveUserMessage.sanitize("  The archive is damaged.\n"))
        assertEquals(
            "Line one line two tab end.",
            ExplorerArchiveUserMessage.sanitize("Line\u0000one\r\nline\u2028two\u2029tab\tend.\u202E"),
        )
        assertEquals("压缩包已损坏或不完整.", ExplorerArchiveUserMessage.sanitize("\u200F压缩包已损坏或不完整.\u0085"))
    }

    @Test
    fun longSentencesAreIgnoredRatherThanCut() {
        val limit = ExplorerActionProtocol.MAX_ARCHIVE_USER_MESSAGE_LENGTH
        // Narrow letters keep a sentence at the code point limit within two lines. zh-CN: 窄字母使达到码点上限的句子仍在两行以内.
        val atLimit = "i".repeat(limit)
        assertEquals(atLimit, ExplorerArchiveUserMessage.sanitize(atLimit))
        assertNull(ExplorerArchiveUserMessage.sanitize(atLimit + "i"))
        // 34 wide letters take two lines, 35 three. zh-CN: 34 个宽字符占两行, 35 个占三行.
        assertEquals(2, ExplorerArchiveUserMessage.toastLines("压".repeat(34)))
        assertEquals("压".repeat(34), ExplorerArchiveUserMessage.sanitize("压".repeat(34)))
        assertEquals(3, ExplorerArchiveUserMessage.toastLines("压".repeat(35)))
        assertNull(ExplorerArchiveUserMessage.sanitize("压".repeat(35)))
        val threeLines = "The archive or the files being added have changed. Reopen the archive and try again."
        assertEquals(3, ExplorerArchiveUserMessage.toastLines(threeLines))
        assertNull(ExplorerArchiveUserMessage.sanitize(threeLines))
    }

    @Test
    fun theToastModelMatchesTheEmulator() {
        // The samples of ExplorerActionFailureTextTest, measured on an API 33 emulator. zh-CN: 与 ExplorerActionFailureTextTest 相同的样本.
        assertEquals(1, ExplorerArchiveUserMessage.toastLines("The files or the plugin have changed."))
        assertEquals(2, ExplorerArchiveUserMessage.toastLines("The files or the plugin have changed. Refresh the list and try again."))
        assertEquals(2, ExplorerArchiveUserMessage.toastLines("The files or the plugin have changed. Refresh"))
        val outdated = "The files or the plugin have changed. Refresh the list and try again."
        assertEquals(4, ExplorerArchiveUserMessage.toastLines("$outdated $outdated"))
        listOf(
            "The archive is damaged or incomplete.",
            "Not enough storage space. Free up space and try again.",
            "压缩包或要添加的文件已发生变化. 请重新打开压缩包后再试.",
            "Не удается прочитать имена в этой кодировке. Выберите другую.",
            "تغير الأرشيف أو الملفات المضافة. أعد فتح الأرشيف.",
        ).forEach { sentence -> assertEquals(sentence, ExplorerArchiveUserMessage.sanitize(sentence)) }
    }

    @Test
    fun theThreeParseSitesReadTheKeyWithoutAVersionGate() {
        // Working copies may use CRLF (core.autocrlf). zh-CN: 工作副本可能是 CRLF 换行 (core.autocrlf).
        val host = File("src/main/java/org/autojs/autojs/core/plugin/explorer/ExplorerActionPluginHost.kt").readText().replace("\r\n", "\n")
        assertTrue(host.contains("userMessage = ExplorerArchiveUserMessage.sanitize(\n"))
        assertTrue(host.contains("result.getString(ExplorerArchiveOpenKeys.ERROR_USER_MESSAGE)"))
        val connection = File("src/main/java/org/autojs/autojs/core/plugin/explorer/archive/ExplorerArchiveSessionConnection.kt").readText()
            .replace("\r\n", "\n")
        assertTrue(connection.contains("userMessageOf(bundle, ExplorerArchiveMutationKeys.ERROR_USER_MESSAGE)"))
        assertTrue(connection.contains("userMessageOf(bundle, ExplorerArchiveOperationKeys.ERROR_USER_MESSAGE)"))
        val reader = connection.substringAfter("private fun userMessageOf(").substringBefore("\n\n")
        assertTrue(reader, reader.contains("ExplorerArchiveUserMessage.sanitize(bundle.getString(key))"))
        assertTrue(reader, !reader.contains("protocolVersion"))
        // Cancellations and required interactions keep the host's own handling. zh-CN: 取消与需要交互仍由宿主自己处理.
        assertTrue(connection.contains(".takeUnless { code == ExplorerArchiveSessionValues.MUTATION_ERROR_CANCELLED }"))
        assertTrue(connection.contains("code != ExplorerArchiveSessionValues.EXTRACTION_ERROR_CANCELLED &&"))
        assertTrue(connection.contains("code != ExplorerArchiveSessionValues.EXTRACTION_ERROR_INTERACTION_REQUIRED"))
    }

    @Test
    fun theFailureDataCarryTheSentence() {
        assertNull(ExplorerArchiveMutationFailure(1, "m").userMessage)
        assertEquals("Name taken.", ExplorerArchiveMutationFailure(1, "m", "Name taken.").userMessage)
        assertNull(ExplorerArchiveExtractionFailure(1, "m").userMessage)
        assertEquals("Damaged.", ExplorerArchiveExtractionFailure(1, "m", userMessage = "Damaged.").userMessage)
        val open = ExplorerArchiveOpenRemoteFailure(errorCode = 11_000, message = "diagnostic", userMessage = "Damaged.")
        assertEquals("diagnostic", open.message)
        assertEquals("Damaged.", open.userMessage)
    }
}
