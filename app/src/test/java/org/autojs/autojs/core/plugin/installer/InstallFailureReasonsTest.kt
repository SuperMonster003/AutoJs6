package org.autojs.autojs.core.plugin.installer

import org.autojs.plugin.installer.api.InstallerErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * feedback-680 P1.3: installer failures are translated into the cause a user can act on.
 * zh-CN: 安装失败被翻译成用户能据以处理的原因.
 */
class InstallFailureReasonsTest {

    private fun classify(code: String, status: Int? = null, message: String? = null) = InstallFailureReasons.classify(code, status, message)

    @Test fun platformTokensDecideFirst() {
        assertEquals(
            InstallFailureReason.SIGNATURE_MISMATCH,
            classify(InstallerErrorCodes.INSTALL_FAILED, 5, "INSTALL_FAILED_UPDATE_INCOMPATIBLE: Existing package signatures do not match"),
        )
        assertEquals(InstallFailureReason.SIGNATURE_MISMATCH, classify(InstallerErrorCodes.INSTALL_FAILED, 4, "INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES"))
        assertEquals(InstallFailureReason.VERSION_DOWNGRADE, classify(InstallerErrorCodes.INSTALL_FAILED, 5, "INSTALL_FAILED_VERSION_DOWNGRADE"))
        assertEquals(InstallFailureReason.ABI_MISMATCH, classify(InstallerErrorCodes.INCOMPATIBLE_DEVICE, 7, "INSTALL_FAILED_NO_MATCHING_ABIS: Failed to extract native libraries, res=-113"))
        assertEquals(InstallFailureReason.SDK_TOO_LOW, classify(InstallerErrorCodes.INCOMPATIBLE_DEVICE, 7, "INSTALL_FAILED_OLDER_SDK"))
        assertEquals(InstallFailureReason.INSUFFICIENT_STORAGE, classify(InstallerErrorCodes.INSTALL_FAILED, null, "INSTALL_FAILED_INSUFFICIENT_STORAGE"))
    }

    @Test fun codesAndStatusesCoverTheRest() {
        assertEquals(InstallFailureReason.SIGNATURE_MISMATCH, classify(InstallerErrorCodes.SIGNATURE_MISMATCH))
        assertEquals(InstallFailureReason.INSUFFICIENT_STORAGE, classify(InstallerErrorCodes.INSTALL_FAILED, status = 6))
        assertEquals(InstallFailureReason.USER_CANCELLED, classify(InstallerErrorCodes.USER_CANCELLED))
        assertEquals(InstallFailureReason.USER_CANCELLED, classify(InstallerErrorCodes.INSTALL_FAILED, status = 3))
        assertEquals(InstallFailureReason.BLOCKED, classify(InstallerErrorCodes.BLOCKED_BY_POLICY))
        assertEquals(InstallFailureReason.INVALID_PACKAGE, classify(InstallerErrorCodes.INVALID_PACKAGE))
        assertEquals(InstallFailureReason.INCOMPATIBLE, classify(InstallerErrorCodes.INSTALL_FAILED, status = 7))
    }

    @Test fun unrelatedFailuresKeepTheirOwnMessage() {
        assertNull(classify(InstallerErrorCodes.TIMEOUT))
        assertNull(classify(InstallerErrorCodes.PLUGIN_UNAVAILABLE))
        assertNull(classify(InstallerErrorCodes.INSTALL_FAILED, status = 1, message = "INSTALL_FAILED_INTERNAL_ERROR"))
    }
}
