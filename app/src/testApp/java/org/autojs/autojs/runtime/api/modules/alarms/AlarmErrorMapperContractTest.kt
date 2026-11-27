package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.plugin.alarm.api.AlarmBundles
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The copies that [AlarmErrorMapper] keeps in main (P6.26: the alarm contract is compile-only there) against the contract
 * itself: the known codes in their order, `isKnown`, `decode` and `truncateUtf8`.
 *
 * zh-CN: [AlarmErrorMapper] 留在 main 的拷贝 (P6.26: 闹钟契约在 main 里只参与编译) 与契约本身对照: 已知错误码及其顺序, `isKnown`, `decode` 与 `truncateUtf8`.
 */
class AlarmErrorMapperContractTest {

    @Test
    fun theKnownCodesAreThoseOfTheContract() {
        assertEquals(AlarmErrorCodes.ALL, AlarmErrorMapper.KNOWN_CODES)
        (AlarmErrorCodes.ALL + listOf(null, "", "PACKAGED_APP_UNAVAILABLE", "internal", "UNKNOWN")).forEach {
            assertEquals(it.toString(), AlarmErrorCodes.isKnown(it), AlarmErrorMapper.isKnown(it))
        }
    }

    @Test
    fun decodeAsTheContract() {
        listOf(
            null, "", "   ", "NOT_FOUND", "NOT_FOUND: no alarm 3", "  TIMEOUT: late  ", "INTERNAL:", "INTERNAL: ", "NOT_FOUND:x",
            "BOGUS: detail", "PACKAGED_APP_UNAVAILABLE: alarms.add", "INVALID_OPTIONS: a: b: c",
        ).forEach { assertEquals(it.toString(), AlarmErrorCodes.decode(it), AlarmErrorMapper.decode(it)) }
    }

    @Test
    fun truncateUtf8AsTheContract() {
        val texts = listOf("", "abc", "\u4E2D\u6587\u6587\u672C", "a\uD83D\uDE00b\uD83D\uDE00c", "\u00E9\u00E8\u00EA".repeat(10))
        texts.forEach { text ->
            (0..text.toByteArray(Charsets.UTF_8).size + 1).forEach { max ->
                assertEquals("$text / $max", AlarmBundles.truncateUtf8(text, max), AlarmErrorMapper.truncateUtf8(text, max))
            }
        }
    }

}
