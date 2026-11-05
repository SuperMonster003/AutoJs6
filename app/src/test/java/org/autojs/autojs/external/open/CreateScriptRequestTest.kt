package org.autojs.autojs.external.open

import org.autojs.plugin.common.api.AutoJs6CreateScriptContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * CREATE_SCRIPT requests (3-Slate Studio roadmap D19, P1.4): the code is limited to 512 KB of UTF-8 and to 200000 chars
 * (the Binder bound measured on a device), suggested names are reduced to a safe file name with `.js` added when there
 * is no extension, and a taken name gets a sequence number.
 *
 * zh-CN: CREATE_SCRIPT 请求 (3-Slate Studio 路线图 D19, P1.4): 代码限 512 KB UTF-8 与 200000 个字符 (真机实测的 Binder 上限),
 * 建议文件名清理为安全的文件名并在无扩展名时补 `.js`, 重名时加序号.
 */
class CreateScriptRequestTest {

    private val dir = File("scripts")

    private fun accepted(outcome: CreateScriptRequest.Outcome) = outcome as CreateScriptRequest.Outcome.Accepted

    @Test
    fun codeAtTheCharLimitIsAcceptedAndOneCharMoreIsRefused() {
        val limit = AutoJs6CreateScriptContract.MAX_CODE_CHARS
        assertEquals(200_000, limit)
        val atLimit = CreateScriptRequest.resolve("a".repeat(limit), "x.js", null, dir) { false }
        assertEquals(limit, accepted(atLimit).code.length)
        val over = CreateScriptRequest.resolve("a".repeat(limit + 1), "x.js", null, dir) { false }
        assertEquals(CreateScriptRequest.Outcome.TooLong(limit + 1, limit), over)
    }

    @Test
    fun codeAtTheByteLimitIsAcceptedAndOneByteMoreIsRefused() {
        val limit = AutoJs6CreateScriptContract.MAX_CODE_BYTES
        assertEquals(524_288, limit)
        // 174762 chars of a 3-byte character and 2 ASCII chars are exactly 524288 bytes, well below the char limit.
        // zh-CN: 174762 个 3 字节字符加 2 个 ASCII 字符正好 524288 字节, 字符数远低于字符上限.
        val code = "中".repeat(limit / 3) + "aa"
        assertEquals(limit.toLong(), CreateScriptRequest.utf8Length(code))
        assertEquals(code, accepted(CreateScriptRequest.resolve(code, "x.js", null, dir) { false }).code)
        val over = CreateScriptRequest.resolve(code + "a", "x.js", null, dir) { false }
        assertEquals(CreateScriptRequest.Outcome.TooLarge((limit + 1).toLong(), limit), over)
    }

    @Test
    fun limitCountsUtf8BytesNotChars() {
        // 174763 chars of a 3-byte character are 524289 bytes, over the limit although far fewer chars.
        // zh-CN: 174763 个 3 字节字符共 524289 字节, 字符数远少于上限也超限.
        val chars = AutoJs6CreateScriptContract.MAX_CODE_BYTES / 3 + 1
        val outcome = CreateScriptRequest.resolve("中".repeat(chars), null, null, dir) { false }
        assertEquals(CreateScriptRequest.Outcome.TooLarge(chars * 3L, AutoJs6CreateScriptContract.MAX_CODE_BYTES), outcome)
    }

    @Test
    fun theCharLimitIsCheckedFirst() {
        val chars = AutoJs6CreateScriptContract.MAX_CODE_CHARS + 1
        val outcome = CreateScriptRequest.resolve("中".repeat(chars), null, null, dir) { false }
        assertEquals(CreateScriptRequest.Outcome.TooLong(chars, AutoJs6CreateScriptContract.MAX_CODE_CHARS), outcome)
    }

    @Test
    fun utf8LengthOfEachEncodingWidth() {
        assertEquals(1, CreateScriptRequest.utf8Length("a"))
        assertEquals(2, CreateScriptRequest.utf8Length("é"))
        assertEquals(3, CreateScriptRequest.utf8Length("中"))
        assertEquals(4, CreateScriptRequest.utf8Length("😀"))
        assertEquals(3, CreateScriptRequest.utf8Length("\uD83D"))
        assertEquals(3, CreateScriptRequest.utf8Length("\uDE00"))
        val mixed = "aé中😀"
        assertEquals(mixed.toByteArray(Charsets.UTF_8).size.toLong(), CreateScriptRequest.utf8Length(mixed))
    }

    @Test
    fun missingCodeIsAnEmptyScript() {
        val outcome = accepted(CreateScriptRequest.resolve(null, null, null, dir) { false })
        assertEquals("", outcome.code)
        assertEquals(File(dir, "script.js"), outcome.target)
    }

    @Test
    fun suggestedNamesAreSanitized() {
        assertEquals("trim-and-concat.js", CreateScriptRequest.fileName("trim-and-concat.js"))
        assertEquals("demo.js", CreateScriptRequest.fileName("demo"))
        assertEquals("notes.txt", CreateScriptRequest.fileName("notes.txt"))
        assertEquals("evil.js", CreateScriptRequest.fileName("../../data/evil.js"))
        assertEquals("evil.js", CreateScriptRequest.fileName("..\\..\\evil.js"))
        assertEquals("a_b_c_.js", CreateScriptRequest.fileName("a:b*c?.js"))
        assertEquals("tab_name.js", CreateScriptRequest.fileName("tab\tname"))
        assertEquals("trailing.js", CreateScriptRequest.fileName("  trailing...  "))
        assertEquals(".hidden.js", CreateScriptRequest.fileName(".hidden"))
        assertEquals("script.js", CreateScriptRequest.fileName(null))
        assertEquals("script.js", CreateScriptRequest.fileName("   "))
        assertEquals("script.js", CreateScriptRequest.fileName("dir/"))
        assertEquals("script.js", CreateScriptRequest.fileName("..."))
        // A leading dot is part of the base name, as for ".hidden".
        // zh-CN: 开头的点属于文件名主体, 与 ".hidden" 相同.
        assertEquals(".ts.js", CreateScriptRequest.fileName(".ts"))
    }

    @Test
    fun longNamesKeepTheExtensionAndNeverSplitASurrogatePair() {
        val long = CreateScriptRequest.fileName("x".repeat(300) + ".js")
        assertEquals("x".repeat(CreateScriptRequest.MAX_BASE_CHARS) + ".js", long)
        val emoji = CreateScriptRequest.fileName("x".repeat(CreateScriptRequest.MAX_BASE_CHARS - 1) + "😀tail")
        assertEquals("x".repeat(CreateScriptRequest.MAX_BASE_CHARS - 1) + ".js", emoji)
    }

    @Test
    fun takenNamesGetASequenceNumber() {
        val taken = setOf(File(dir, "a.js"), File(dir, "a (1).js"))
        assertEquals(File(dir, "b.js"), CreateScriptRequest.uniqueFile(dir, "b.js") { it in taken })
        assertEquals(File(dir, "a (2).js"), CreateScriptRequest.uniqueFile(dir, "a.js") { it in taken })
        val outcome = accepted(CreateScriptRequest.resolve("1", "a", null, dir) { it in taken })
        assertEquals(File(dir, "a (2).js"), outcome.target)
        assertEquals(File(dir, "noext (1)"), CreateScriptRequest.uniqueFile(dir, "noext") { it == File(dir, "noext") })
    }

    @Test
    fun exhaustedSequenceFallsBackToATimestamp() {
        val target = CreateScriptRequest.uniqueFile(dir, "a.js") { true }
        assertTrue(target.name, Regex("""a-\d+\.js""").matches(target.name))
    }

    @Test
    fun sourceLabelIsOneShortLine() {
        assertEquals("3-Slate Studio", CreateScriptRequest.sourceLabel("  3-Slate\n Studio  "))
        assertNull(CreateScriptRequest.sourceLabel(null))
        assertNull(CreateScriptRequest.sourceLabel(" \t\n "))
        assertEquals(CreateScriptRequest.MAX_SOURCE_CHARS, CreateScriptRequest.sourceLabel("s".repeat(200))!!.length)
        val outcome = accepted(CreateScriptRequest.resolve("1", null, "Plugin", dir) { false })
        assertEquals("Plugin", outcome.source)
    }
}
