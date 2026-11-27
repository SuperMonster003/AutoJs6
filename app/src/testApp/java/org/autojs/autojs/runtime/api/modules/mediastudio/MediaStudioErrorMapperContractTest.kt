package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The copies that [MediaStudioErrorMapper] keeps in main (P6.26: the media studio contract is compile-only there) against
 * the contract itself: the known codes in their order, `isKnown` and `decode`.
 *
 * zh-CN: [MediaStudioErrorMapper] 留在 main 的拷贝 (P6.26: 媒体加工契约在 main 里只参与编译) 与契约本身对照: 已知错误码及其顺序, `isKnown` 与 `decode`.
 */
class MediaStudioErrorMapperContractTest {

    @Test
    fun theKnownCodesAreThoseOfTheContract() {
        assertEquals(MediaStudioErrorCodes.ALL, MediaStudioErrorMapper.KNOWN_CODES)
        (MediaStudioErrorCodes.ALL + listOf(null, "", "PACKAGED_APP_UNAVAILABLE", "internal_error", "UNKNOWN")).forEach {
            assertEquals(it.toString(), MediaStudioErrorCodes.isKnown(it), MediaStudioErrorMapper.isKnown(it))
        }
    }

    @Test
    fun decodeAsTheContract() {
        listOf(
            null, "", "   ", "IO_ERROR", "IO_ERROR: cannot read a.mp4", "  TASK_CANCELLED: task 3  ", "CODEC_ERROR:", "CODEC_ERROR: ",
            "IO_ERROR:x", "BOGUS: detail", "PACKAGED_APP_UNAVAILABLE: video.trim", "INVALID_OPTIONS: a: b: c",
        ).forEach { assertEquals(it.toString(), MediaStudioErrorCodes.decode(it), MediaStudioErrorMapper.decode(it)) }
    }

}
