package org.autojs.autojs.core.plugin.installer

import android.content.Context
import org.autojs.autojs6.R
import org.autojs.plugin.installer.api.InstallerErrorCodes
import java.util.Locale

/**
 * A reason a user can act on, behind an installer failure (feedback-680 T3).
 * zh-CN: 安装失败背后用户能据以处理的原因 (feedback-680 T3).
 */
enum class InstallFailureReason {
    SIGNATURE_MISMATCH,
    VERSION_DOWNGRADE,
    ABI_MISMATCH,
    SDK_TOO_LOW,
    INSUFFICIENT_STORAGE,
    USER_CANCELLED,
    BLOCKED,
    INVALID_PACKAGE,
    INCOMPATIBLE,
}

/**
 * Translates an [InstallerError] into a sentence about its cause, from the error code, the platform
 * `PackageInstaller.STATUS_*` value and the `INSTALL_FAILED_*` token of the platform message.
 *
 * zh-CN: 根据错误码, 平台 `PackageInstaller.STATUS_*` 值与平台消息中的 `INSTALL_FAILED_*` 标记, 把 [InstallerError] 翻译成原因说明.
 */
object InstallFailureReasons {

    // PackageInstaller.STATUS_* values, repeated so that [classify] stays a plain JVM function.
    // zh-CN: PackageInstaller.STATUS_* 的取值, 在此重复以便 [classify] 保持为纯 JVM 函数.
    private const val STATUS_FAILURE_BLOCKED = 2
    private const val STATUS_FAILURE_ABORTED = 3
    private const val STATUS_FAILURE_INVALID = 4
    private const val STATUS_FAILURE_STORAGE = 6
    private const val STATUS_FAILURE_INCOMPATIBLE = 7

    fun classify(code: String, status: Int?, systemMessage: String?): InstallFailureReason? {
        val text = systemMessage.orEmpty().uppercase(Locale.ROOT)
        return when {
            "UPDATE_INCOMPATIBLE" in text || "INCONSISTENT_CERTIFICATES" in text || "SHARED_USER_INCOMPATIBLE" in text ||
                    code == InstallerErrorCodes.SIGNATURE_MISMATCH -> InstallFailureReason.SIGNATURE_MISMATCH
            "VERSION_DOWNGRADE" in text -> InstallFailureReason.VERSION_DOWNGRADE
            "NO_MATCHING_ABIS" in text || "CPU_ABI_INCOMPATIBLE" in text -> InstallFailureReason.ABI_MISMATCH
            "OLDER_SDK" in text -> InstallFailureReason.SDK_TOO_LOW
            "INSUFFICIENT_STORAGE" in text || code == InstallerErrorCodes.INSUFFICIENT_STORAGE ||
                    status == STATUS_FAILURE_STORAGE -> InstallFailureReason.INSUFFICIENT_STORAGE
            code == InstallerErrorCodes.USER_CANCELLED || status == STATUS_FAILURE_ABORTED -> InstallFailureReason.USER_CANCELLED
            code == InstallerErrorCodes.BLOCKED_BY_POLICY || status == STATUS_FAILURE_BLOCKED -> InstallFailureReason.BLOCKED
            code == InstallerErrorCodes.INVALID_PACKAGE || status == STATUS_FAILURE_INVALID ||
                    "INVALID_APK" in text || "PARSE_FAILED" in text -> InstallFailureReason.INVALID_PACKAGE
            code == InstallerErrorCodes.INCOMPATIBLE_DEVICE || status == STATUS_FAILURE_INCOMPATIBLE -> InstallFailureReason.INCOMPATIBLE
            else -> null
        }
    }

    /**
     * The cause in the user's language, followed by the original message in parentheses unless it is only the
     * generic default of the code; the original message alone when no cause is recognized.
     *
     * zh-CN: 用户语言的原因说明, 原始消息不是该错误码的通用默认文字时附在括号中; 无法识别原因时只给原始消息.
     */
    fun describe(context: Context, error: InstallerError): String {
        val reason = classify(error.code, error.status, error.systemMessage) ?: return error.message
        val text = context.getString(stringRes(reason))
        val raw = error.systemMessage?.takeIf { it.isNotBlank() } ?: error.message
        return if (raw.isBlank() || raw == InstallerErrorMapper.defaultMessage(error.code)) text else "$text ($raw)"
    }

    private fun stringRes(reason: InstallFailureReason): Int = when (reason) {
        InstallFailureReason.SIGNATURE_MISMATCH -> R.string.text_install_failure_signature_mismatch
        InstallFailureReason.VERSION_DOWNGRADE -> R.string.text_install_failure_version_downgrade
        InstallFailureReason.ABI_MISMATCH -> R.string.text_install_failure_abi_mismatch
        InstallFailureReason.SDK_TOO_LOW -> R.string.text_install_failure_sdk_too_low
        InstallFailureReason.INSUFFICIENT_STORAGE -> R.string.text_install_failure_insufficient_storage
        InstallFailureReason.USER_CANCELLED -> R.string.text_install_failure_user_cancelled
        InstallFailureReason.BLOCKED -> R.string.text_install_failure_blocked
        InstallFailureReason.INVALID_PACKAGE -> R.string.text_install_failure_invalid_package
        InstallFailureReason.INCOMPATIBLE -> R.string.text_install_failure_incompatible
    }
}
