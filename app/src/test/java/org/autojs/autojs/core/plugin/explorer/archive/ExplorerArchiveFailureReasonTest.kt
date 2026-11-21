package org.autojs.autojs.core.plugin.explorer.archive

import org.autojs.autojs.core.plugin.explorer.ExplorerActionArgumentException
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason
import org.autojs.autojs.core.plugin.explorer.ExplorerActionIOException
import org.autojs.autojs.core.plugin.explorer.ExplorerActionStateException
import org.autojs.autojs.core.plugin.explorer.explorerActionFailureReason
import org.autojs.autojs.core.plugin.explorer.explorerArchiveFailureReason
import org.autojs.plugin.explorer.api.ExplorerArchiveSessionValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.io.IOException

/**
 * 3-Tally Sheet Q286 (a): a failed operation in an archive session has a reason for the host explorer's text. The failure
 * codes the plugin reports map to reasons (unknown failures, cancellations and interactions have none), and the exceptions
 * of the host side carry reasons while keeping their types and English messages.
 *
 * zh-CN: 3-Tally Sheet Q286 (a): 压缩包会话中失败的操作带有原因, 供宿主文件管理器选择文字. 插件报告的错误码映射为原因 (未知失败, 取消与需要交互的没有原因),
 * 宿主侧的异常带上原因, 类型与英文 message 保持不变.
 */
class ExplorerArchiveFailureReasonTest {

    @Test
    fun mutationFailureCodesMapToReasons() {
        val expected = mapOf(
            ExplorerArchiveSessionValues.MUTATION_ERROR_CANCELLED to null,
            ExplorerArchiveSessionValues.MUTATION_ERROR_SOURCE_CHANGED to ExplorerActionFailureReason.ARCHIVE_CHANGED,
            ExplorerArchiveSessionValues.MUTATION_ERROR_UNSUPPORTED to ExplorerActionFailureReason.ARCHIVE_UNSUPPORTED,
            ExplorerArchiveSessionValues.MUTATION_ERROR_INVALID_REQUEST to ExplorerActionFailureReason.ARCHIVE_REQUEST_REJECTED,
            ExplorerArchiveSessionValues.MUTATION_ERROR_OUTPUT to ExplorerActionFailureReason.ARCHIVE_WRITE_FAILED,
            ExplorerArchiveSessionValues.MUTATION_ERROR_PLUGIN_UNAVAILABLE to ExplorerActionFailureReason.ARCHIVE_CONNECTION_LOST,
            ExplorerArchiveSessionValues.MUTATION_ERROR_UNKNOWN to null,
        )
        assertEquals((1..7).toSet(), expected.keys)
        expected.forEach { (code, reason) ->
            val failure = ExplorerArchiveMutationFailure(code, "SOURCE_CHANGED: Archive changed")
            assertEquals("code $code", reason, failure.reason)
            assertEquals("SOURCE_CHANGED: Archive changed", failure.message)
        }
        assertNull(ExplorerArchiveMutationFailure(99, "m").reason)
    }

    @Test
    fun extractionFailureCodesMapToReasons() {
        val expected = mapOf(
            ExplorerArchiveSessionValues.EXTRACTION_ERROR_CANCELLED to null,
            ExplorerArchiveSessionValues.EXTRACTION_ERROR_INTERACTION_REQUIRED to null,
            ExplorerArchiveSessionValues.EXTRACTION_ERROR_SOURCE_CHANGED to ExplorerActionFailureReason.ARCHIVE_CHANGED,
            ExplorerArchiveSessionValues.EXTRACTION_ERROR_UNSUPPORTED to ExplorerActionFailureReason.ARCHIVE_UNSUPPORTED,
            ExplorerArchiveSessionValues.EXTRACTION_ERROR_OUTPUT to ExplorerActionFailureReason.ARCHIVE_WRITE_FAILED,
            ExplorerArchiveSessionValues.EXTRACTION_ERROR_INVALID_REQUEST to ExplorerActionFailureReason.ARCHIVE_REQUEST_REJECTED,
            ExplorerArchiveSessionValues.EXTRACTION_ERROR_PLUGIN_UNAVAILABLE to ExplorerActionFailureReason.ARCHIVE_CONNECTION_LOST,
            ExplorerArchiveSessionValues.EXTRACTION_ERROR_UNKNOWN to null,
        )
        assertEquals((1..8).toSet(), expected.keys)
        expected.forEach { (code, reason) ->
            assertEquals("code $code", reason, ExplorerArchiveExtractionFailure(code, "m").reason)
        }
    }

    @Test
    fun hostSideExceptionsKeepTheirTypesAndMessages() {
        val cause = IOException("lstat failed")
        val io: IOException = ExplorerActionIOException(ExplorerActionFailureReason.ARCHIVE_INPUT_UNREADABLE, "Archive input identity is unavailable", cause)
        assertEquals("Archive input identity is unavailable", io.message)
        assertSame(cause, io.cause)
        assertEquals(ExplorerActionFailureReason.ARCHIVE_INPUT_UNREADABLE, io.explorerArchiveFailureReason())

        val wrapped = IllegalStateException("outer", ExplorerActionStateException(ExplorerActionFailureReason.ARCHIVE_BUSY, "Another archive operation is still running"))
        assertEquals(ExplorerActionFailureReason.ARCHIVE_BUSY, wrapped.explorerArchiveFailureReason())

        val name: IllegalArgumentException = ExplorerActionArgumentException(ExplorerActionFailureReason.ARCHIVE_INVALID_NAME, "Archive mutation entry name is invalid")
        assertEquals(ExplorerActionFailureReason.ARCHIVE_INVALID_NAME, name.explorerActionFailureReason())

        // A plugin exception that crossed Binder (here a plain IllegalArgumentException) has no reason.
        // zh-CN: 经 Binder 传回的插件异常 (此处为普通 IllegalArgumentException) 没有原因.
        assertNull(IllegalArgumentException("Unsupported charset: x").explorerArchiveFailureReason())
    }
}
