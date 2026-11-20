package org.autojs.autojs.inrt

import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The text of the shared storage request of a packaged app by API level (docs/inrt-slim/ROADMAP.md D34): only Android 11
 * and above have "All files access", so API 24 - 29 get a text that does not name it.
 * zh-CN: 打包应用共享存储申请的说明文字按 API 级别选择 (docs/inrt-slim/ROADMAP.md D34): 只有 Android 11 起才有 "所有文件访问权限",
 * zh-CN: 所以 API 24 - 29 用不提它的文字.
 */
class InrtStorageAccessTest {

    @Test
    fun apiThirtyAndAboveNameAllFilesAccess() {
        assertEquals(R.string.text_inrt_shared_storage_required, InrtStorageAccess.explanationRes(declared = true, sdk = 30))
        assertEquals(R.string.text_inrt_shared_storage_required, InrtStorageAccess.explanationRes(declared = true, sdk = 37))
    }

    @Test
    fun apiTwentyFourToTwentyNineUseTheStoragePermissionText() {
        for (sdk in 24..29) {
            assertEquals(R.string.text_inrt_shared_storage_required_legacy, InrtStorageAccess.explanationRes(declared = true, sdk = sdk))
        }
    }

    @Test
    fun anUndeclaredPermissionGivesTheMissingNoticeOnEveryLevel() {
        for (sdk in listOf(24, 29, 30, 37)) {
            assertEquals(R.string.text_inrt_storage_permission_missing, InrtStorageAccess.explanationRes(declared = false, sdk = sdk))
        }
    }
}
