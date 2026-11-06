package org.autojs.autojs.external.open

import org.autojs.autojs.external.open.CreateScriptRequest.Outcome
import org.autojs.plugin.common.api.AutoJs6CreateScriptContract
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

/**
 * The URI mode of CREATE_SCRIPT (3-Slate Studio roadmap P1.7, board Q28 (C) / Q31): only `content://` URIs of a provider
 * other than the host's, at most 4 MiB copied byte for byte into a private file, and every refusal leaves no copy behind.
 *
 * zh-CN: CREATE_SCRIPT 的 URI 模式 (3-Slate Studio 路线图 P1.7, 看板 Q28 (C) / Q31): 只接受非宿主 provider 的 `content://` URI, 至多 4 MiB,
 * 逐字节复制为私有文件, 每种拒绝都不留下副本.
 */
class CreateScriptUriRequestTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val scripts = File("/storage/emulated/0/Scripts")

    private val hostAuthority = "org.autojs.autojs6.fileprovider"

    private class Stream(bytes: ByteArray, private val failAfter: Int = -1) : InputStream() {
        private val input = ByteArrayInputStream(bytes)
        var read = 0
        var closed = false
        override fun read(): Int {
            if (failAfter in 0..read) throw IOException("provider died")
            return input.read().also { if (it >= 0) read++ }
        }
        override fun close() {
            closed = true
        }
    }

    private fun contentDirectory() = File(temp.root, CreateScriptRequest.CONTENT_DIRECTORY)

    private fun leftovers() = contentDirectory().listFiles()?.toList().orEmpty()

    private fun resolve(
        scheme: String? = "content",
        authority: String? = "org.autojs.plugin.slate.fileprovider",
        hasCode: Boolean = false,
        suggestedName: String? = "clip.js",
        size: () -> Long? = { null },
        limit: Int = 1024,
        exists: (File) -> Boolean = { false },
        open: () -> InputStream?,
    ): Outcome = CreateScriptRequest.resolveUri(
        scheme = scheme,
        authority = authority,
        hasCode = hasCode,
        suggestedName = suggestedName,
        source = "  3-Slate\nStudio ",
        directory = scripts,
        contentDirectory = contentDirectory(),
        ownsAuthority = { it == hostAuthority },
        size = size,
        open = open,
        exists = exists,
        limit = limit,
        id = { "copy-1" },
    )

    @Test
    fun theContentIsCopiedByteForByteNextToANewUnsavedTarget() {
        // A BOM, a GBK pair and a lone 0xFF: the editor detects the charset, the host does not decode. zh-CN: BOM, 一对 GBK 字节与孤立的 0xFF: 字符集由编辑器检测, 宿主不解码.
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte(), 0x61, 0xD6.toByte(), 0xD0.toByte(), 0xFF.toByte())
        val stream = Stream(bytes)
        val outcome = resolve(exists = { it == File(scripts, "clip.js") }) { stream } as Outcome.AcceptedFile
        assertEquals(File(scripts, "clip (1).js"), outcome.target)
        assertEquals(File(contentDirectory(), "copy-1.js"), outcome.contentFile)
        assertEquals(bytes.size.toLong(), outcome.bytes)
        assertArrayEquals(bytes, outcome.contentFile.readBytes())
        assertEquals("3-Slate Studio", outcome.source)
        assertTrue(stream.closed)
    }

    @Test
    fun theLimitIsFourMebibytesAndInclusive() {
        assertEquals(4 * 1024 * 1024, AutoJs6CreateScriptContract.MAX_CODE_URI_BYTES)
        assertEquals(10_000L, AutoJs6CreateScriptContract.CODE_URI_TIMEOUT_MILLIS)
        val atLimit = resolve { Stream(ByteArray(1024) { 'a'.code.toByte() }) } as Outcome.AcceptedFile
        assertEquals(1024L, atLimit.bytes)
        atLimit.contentFile.delete()
        // One byte more, with no size reported: the copy stops at limit + 1 and is deleted.
        // zh-CN: 多一个字节且未报告大小: 复制止于上限 + 1 字节并被删除.
        val stream = Stream(ByteArray(4096))
        assertEquals(Outcome.UriTooLarge(1024), resolve { stream })
        assertEquals(1025, stream.read)
        assertTrue(stream.closed)
        assertEquals(emptyList<File>(), leftovers())
        // A size reported too small does not let more through. zh-CN: 报告的大小偏小也放不进更多内容.
        assertEquals(Outcome.UriTooLarge(1024), resolve(size = { 10 }) { Stream(ByteArray(2048)) })
        // A size reported over the limit refuses before the stream opens. zh-CN: 报告的大小超过上限时在打开流之前拒绝.
        var opened = false
        assertEquals(Outcome.TooLarge(5000, 1024), resolve(size = { 5000 }) { opened = true; Stream(ByteArray(1)) })
        assertFalse(opened)
        assertEquals(emptyList<File>(), leftovers())
    }

    @Test
    fun malformedRequestsAreInvalidAndNeverOpened() {
        var opened = false
        val open = { opened = true; Stream(ByteArray(1)) }
        fun invalid(outcome: Outcome) = assertTrue(outcome.toString(), outcome is Outcome.Invalid)
        invalid(resolve(hasCode = true, open = open))
        invalid(resolve(scheme = "file", open = open))
        invalid(resolve(scheme = null, open = open))
        invalid(resolve(authority = null, open = open))
        invalid(resolve(authority = "", open = open))
        invalid(resolve(authority = "10@", open = open))
        assertEquals("codeUri must be a content URI, got scheme file", (resolve(scheme = "file", open = open) as Outcome.Invalid).reason)
        assertEquals("code and codeUri are both set", (resolve(hasCode = true, open = open) as Outcome.Invalid).reason)
        assertFalse(opened)
        // The scheme is case-insensitive. zh-CN: scheme 不区分大小写.
        assertTrue(resolve(scheme = "CONTENT") { Stream(ByteArray(1)) } is Outcome.AcceptedFile)
    }

    @Test
    fun providersOfTheHostAndMissingGrantsAreDenied() {
        var opened = false
        val open = { opened = true; Stream(ByteArray(1)) }
        assertTrue(resolve(authority = hostAuthority, open = open) is Outcome.UriDenied)
        // The same provider addressed through another user. zh-CN: 经另一用户指向的同一 provider.
        assertTrue(resolve(authority = "0@$hostAuthority", open = open) is Outcome.UriDenied)
        assertFalse(opened)
        assertEquals(Outcome.UriDenied("Permission Denial: no grant"), resolve { throw SecurityException("Permission Denial: no grant") })
        assertEquals(Outcome.UriDenied("no grant"), resolve(size = { throw SecurityException("no grant") }, open = open))
        assertFalse(opened)
        assertEquals(emptyList<File>(), leftovers())
    }

    @Test
    fun readFailuresAreUnreadableAndLeaveNoCopy() {
        assertEquals(Outcome.UriUnreadable("gone"), resolve { throw FileNotFoundException("gone") })
        assertEquals(Outcome.UriUnreadable("the provider returned no stream"), resolve { null })
        assertEquals(Outcome.UriUnreadable("IllegalStateException"), resolve { throw IllegalStateException() })
        val dying = Stream(ByteArray(512), failAfter = 100)
        assertEquals(Outcome.UriUnreadable("provider died"), resolve { dying })
        assertTrue(dying.closed)
        assertEquals(emptyList<File>(), leftovers())
        // A size query that fails for another reason falls back to the cap. zh-CN: 大小查询因其他原因失败时退回到复制上限.
        assertTrue(resolve(size = { throw IllegalArgumentException("no size column") }) { Stream(ByteArray(8)) } is Outcome.AcceptedFile)
    }

    @Test
    fun copyAtMostStopsAtTheCap() {
        val output = ByteArrayOutputStream()
        assertEquals(70_000L, CreateScriptRequest.copyAtMost(ByteArrayInputStream(ByteArray(100_000)), output, 70_000))
        assertEquals(70_000, output.size())
        assertEquals(3L, CreateScriptRequest.copyAtMost(ByteArrayInputStream(ByteArray(3)), ByteArrayOutputStream(), 70_000))
    }

    @Test
    fun staleCopiesArePruned() {
        val directory = contentDirectory().apply { mkdirs() }
        val now = 1_793_926_923_000L
        val stale = File(directory, "old.js").apply { writeText("a"); setLastModified(now - CreateScriptRequest.STALE_CONTENT_MILLIS - 1000) }
        val fresh = File(directory, "new.js").apply { writeText("b"); setLastModified(now - 1000) }
        assertEquals(1, CreateScriptRequest.pruneStale(directory, now))
        assertFalse(stale.exists())
        assertTrue(fresh.exists())
        assertEquals(0, CreateScriptRequest.pruneStale(File(temp.root, "missing"), now))
    }
}
