package org.autojs.autojs.core.plugin.mediastudio

import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioPluginException
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioLimits
import org.autojs.plugin.mediastudio.api.MediaStudioOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

/**
 * The cues file of `subtitlesParse` (media studio contract version 2, 3-Slate Studio appendix D Q36 (b)): the JSON array
 * the plugin writes, read by the host with a size bound.
 *
 * zh-CN: `subtitlesParse` 的 cue 文件 (媒体工作室契约版本 2, 3-Slate Studio 附录 D Q36 (b)): 插件写出的 JSON 数组, 宿主限长读取.
 */
class MediaStudioCueFilesTest {

    private fun parse(json: String, limit: Long = MediaStudioLimits.MAX_CUES_FILE_BYTES): List<Map<String, Any?>> =
        MediaStudioCueFiles.parse(ByteArrayInputStream(json.toByteArray(Charsets.UTF_8)), limit, MediaStudioOps.SUBTITLES_PARSE, taskId = 9)

    private fun failure(json: String, limit: Long = MediaStudioLimits.MAX_CUES_FILE_BYTES) =
        assertThrows(MediaStudioPluginException::class.java) { parse(json, limit) }.error

    @Test
    fun cuesKeepOrderTypesAndText() {
        val cues = parse(
            """[{"start":0,"end":1500,"text":"Hello\nworld"},""" +
                """{"text":"中文 \"引号\" \\ 😀\t","end":4000,"start":2000,"layer":3,"extra":{"a":[1,2]}}]""",
        )
        assertEquals(2, cues.size)
        assertEquals(listOf("start", "end", "text"), cues[0].keys.toList())
        assertEquals(mapOf("start" to 0L, "end" to 1500L, "text" to "Hello\nworld"), cues[0])
        // Keys come out as {start, end, text} whatever their order in the file; unknown keys are skipped.
        // zh-CN: 无论文件中顺序如何, 键都按 {start, end, text} 输出; 未知键被跳过.
        assertEquals(listOf("start", "end", "text"), cues[1].keys.toList())
        assertEquals(2000L, cues[1]["start"])
        assertEquals(4000L, cues[1]["end"])
        assertEquals("中文 \"引号\" \\ 😀\t", cues[1]["text"])
        assertTrue(cues[1]["start"] is Long)
        assertEquals(emptyList<Any?>(), parse("[]"))
        assertEquals(emptyList<Any?>(), parse(" \n[ ]\n"))
    }

    @Test
    fun cuesBeyondTheEventLimitAndAnyCountAreRead() {
        // 6000 cues of about 120 bytes each: far more than the 256 KiB a contract event may carry (version 1 refused it).
        // zh-CN: 6000 条约 120 字节的 cue: 远超契约事件可携带的 256 KiB (版本 1 会拒绝).
        val text = "line of a long film subtitle, number "
        val json = (0 until 6000).joinToString(",", "[", "]") { i ->
            """{"start":${i * 1000L},"end":${i * 1000L + 900},"text":"$text$i\nsecond line $i"}"""
        }
        assertTrue(json.length > MediaStudioLimits.MAX_EVENT_BYTES * 2)
        val cues = parse(json)
        assertEquals(6000, cues.size)
        assertEquals(5_999_000L, cues.last()["start"])
        assertEquals("${text}5999\nsecond line 5999", cues.last()["text"])
    }

    @Test
    fun aFileAboveTheLimitIsLimitExceeded() {
        val json = """[{"start":0,"end":1,"text":"${"x".repeat(200)}"}]"""
        val error = failure(json, limit = 100)
        assertEquals(MediaStudioErrorCodes.LIMIT_EXCEEDED, error.code)
        assertEquals("the cues of subtitlesParse take more than 100 bytes; the host reads at most 100 bytes", error.message)
        assertEquals(9, error.taskId)
        // Exactly at the limit is fine. zh-CN: 恰好等于上限时正常.
        assertEquals(1, parse(json, limit = json.toByteArray().size.toLong()).size)
        assertEquals(67_108_864L, MediaStudioLimits.MAX_CUES_FILE_BYTES)
    }

    @Test
    fun malformedFilesAreInternalErrors() {
        mapOf(
            """{"cues":[]}""" to "Expected BEGIN_ARRAY",
            """[{"start":0,"end":1}]""" to "cue 0 lacks text",
            """[{"start":0,"end":1,"text":"a"},{"text":"b"}]""" to "cue 1 lacks start, end",
            """[{"start":"soon","end":1,"text":"a"}]""" to "soon",
            """[{"start":0.5,"end":1,"text":"a"}]""" to "0.5",
            """[{"start":0,"end":1,"text":"a"}""" to "End of input",
            """[{"start":0,"end":1,"text":"a"}] []""" to "",
            "" to "End of input",
            """[1]""" to "Expected BEGIN_OBJECT",
        ).forEach { (json, hint) ->
            val error = failure(json)
            assertEquals(json, MediaStudioErrorCodes.INTERNAL_ERROR, error.code)
            assertTrue("$json -> ${error.message}", error.message.startsWith("subtitlesParse answered an unreadable cuesFile"))
            assertTrue("$json -> ${error.message}", error.message.contains(hint))
            assertEquals(9, error.taskId)
        }
    }

    @Test
    fun aReadFailureIsAnIoError() {
        val broken = object : InputStream() {
            private var sent = false
            override fun read(): Int = throw IOException("pipe closed")
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (sent) throw IOException("pipe closed")
                sent = true
                b[off] = '['.code.toByte()
                return 1
            }
        }
        val error = assertThrows(MediaStudioPluginException::class.java) {
            MediaStudioCueFiles.parse(broken, 1024, MediaStudioOps.SUBTITLES_PARSE, taskId = 3)
        }.error
        assertEquals(MediaStudioErrorCodes.IO_ERROR, error.code)
        assertEquals("cannot read the cues of subtitlesParse: pipe closed", error.message)
    }

    @Test
    fun otherOperationsKeepTheirValues() {
        val values = mapOf("path" to "/sdcard/a.mp4", "warnings" to emptyList<String>())
        assertEquals(values, MediaStudioCueFiles.resolve(MediaStudioOps.TRIM, values, null, 1))
        val error = assertThrows(MediaStudioPluginException::class.java) {
            MediaStudioCueFiles.resolve(MediaStudioOps.SUBTITLES_PARSE, values, null, 4)
        }.error
        assertEquals(MediaStudioErrorCodes.INTERNAL_ERROR, error.code)
        assertEquals("subtitlesParse answered no cuesFile (media studio contract version 2)", error.message)
    }
}
