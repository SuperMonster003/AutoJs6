package org.autojs.autojs.ui.companion.apply

import org.autojs.autojs.core.companion.CompanionPackException
import org.autojs.autojs.core.companion.CompanionPackException.Reason

/**
 * Why a companion pack could not be opened, as the failure page tells it (docs/companion/ROADMAP.md P3.1): one
 * [Kind] per explanation the user can act on, the error code of pack-format-v1.md section 6 and the technical message
 * (shown folded, never a setting value: the reader names entries and fields only, R4). Pure JVM.
 *
 * zh-CN: 伴生包无法打开的原因, 即失败页的说明 (ROADMAP P3.1): 每个 [Kind] 对应一种用户能据以行动的说明, 另有 pack-format-v1.md 第 6 节
 * 的错误码与技术消息 (折叠显示, 从不含设置值: 读取器只写条目名与字段, R4). 纯 JVM.
 */
data class CompanionPackFailure(val kind: Kind, val code: String, val detail: String) {

    enum class Kind {
        /** Not a zip, or a zip whose first entry is not `pack.json`: another kind of file (T11). zh-CN: 不是伴生包. */
        NOT_A_PACK,

        /** The data ends early: not yet downloaded or copied completely. zh-CN: 文件不完整. */
        INCOMPLETE,

        /** Damaged or changed after export: the entries do not fit `pack.json`. zh-CN: 已损坏或被改动. */
        DAMAGED,

        /** `pack.json` is not valid. zh-CN: 清单无效. */
        INVALID_MANIFEST,

        /** A part exceeds its limit (pack-format-v1.md 2.4). zh-CN: 超过大小上限. */
        TOO_LARGE,

        /** The embedded settings archive is not readable. zh-CN: 内嵌设置归档不可读. */
        INVALID_SETTINGS,

        /** The file changed while it was read. zh-CN: 读取期间文件被改动. */
        CHANGED,

        /** The file could not be read (permission, removed, storage). zh-CN: 无法读取文件. */
        UNREADABLE,
    }

    /** Whether the file is no companion pack at all, which the entry of "Open with AutoJs6" only notes before it ends (P4.1). */
    val isNotAPack: Boolean
        get() = kind == Kind.NOT_A_PACK

    companion object {

        @JvmStatic
        fun kindOf(reason: Reason): Kind = when (reason) {
            Reason.NOT_A_ZIP, Reason.MANIFEST_NOT_FIRST -> Kind.NOT_A_PACK
            Reason.TRUNCATED -> Kind.INCOMPLETE
            Reason.CORRUPT, Reason.BAD_ENTRY_NAME, Reason.DUPLICATE_ENTRY, Reason.ENTRY_ORDER, Reason.BAD_COMPRESSION,
            Reason.UNLISTED_ENTRY, Reason.MISSING_ENTRY, Reason.SIZE_MISMATCH, Reason.HASH_MISMATCH -> Kind.DAMAGED
            Reason.INVALID_MANIFEST -> Kind.INVALID_MANIFEST
            Reason.TOO_LARGE -> Kind.TOO_LARGE
            Reason.INVALID_SETTINGS -> Kind.INVALID_SETTINGS
            Reason.SOURCE_CHANGED -> Kind.CHANGED
            Reason.IO_ERROR, Reason.CANCELLED -> Kind.UNREADABLE
        }

        /** The failure of [e]. zh-CN: [e] 对应的失败. */
        @JvmStatic
        fun of(e: CompanionPackException): CompanionPackFailure =
            CompanionPackFailure(kindOf(e.reason), e.reason.name, e.message ?: e.reason.name)

        /**
         * A failure that is not a [CompanionPackException] (the source could not be opened before the reader ran, a
         * runtime error of the reader); counted as [Kind.UNREADABLE] with the class of [e] as the code.
         * zh-CN: 不是 [CompanionPackException] 的失败 (读取器运行前来源就无法打开, 读取器的运行时错误), 计为 [Kind.UNREADABLE],
         * 错误码为 [e] 的类名.
         */
        @JvmStatic
        fun of(e: Throwable): CompanionPackFailure = if (e is CompanionPackException) of(e) else
            CompanionPackFailure(Kind.UNREADABLE, Reason.IO_ERROR.name, "${e.javaClass.simpleName}: ${e.message ?: ""}".trimEnd(' ', ':'))
    }
}
