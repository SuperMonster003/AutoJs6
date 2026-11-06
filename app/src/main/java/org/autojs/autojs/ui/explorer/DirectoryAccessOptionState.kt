package org.autojs.autojs.ui.explorer

import org.autojs.autojs.model.explorer.PrivilegedAccessMode

/**
 * Availability and status labels of the four rows of the "Directory access" dialog (docs/explorer/ROADMAP.md D3 / T4).
 * An unavailable row stays clickable: the dialog explains the [Option.unavailableReason] and then runs the original
 * callback, so the four callbacks keep their meaning.
 *
 * zh-CN: "目录访问" 对话框四行的可用性与状态标签 (docs/explorer/ROADMAP.md D3 / T4). 不可用的行仍可点击: 对话框先说明
 * [Option.unavailableReason], 再执行原回调, 四个回调的语义不变.
 */
internal object DirectoryAccessOptionState {

    enum class Kind { STANDARD, ALL_FILES, SHIZUKU, ROOT }

    enum class Label { CURRENT, GRANTED, NOT_GRANTED, AVAILABLE, SHIZUKU_MISSING, SHIZUKU_NOT_RUNNING, ROOT_UNAVAILABLE }

    enum class ShizukuState { NOT_INSTALLED, NOT_RUNNING, NOT_GRANTED, GRANTED }

    data class Input(
        /** The active access mode of the Explorer; null is standard access. zh-CN: 当前访问方式; null 为普通访问. */
        val currentMode: PrivilegedAccessMode?,
        val hasAllFilesAccess: Boolean,
        val shizuku: ShizukuState,
        /** `RootUtils.isRootAvailable()`: su found, or the root mode forced in settings. zh-CN: 检测到 su 或设置中强制 Root. */
        val rootAvailable: Boolean,
    )

    data class Option(
        val kind: Kind,
        /** Highlighted row: the access method the Explorer currently uses. zh-CN: 高亮行: 文件管理器当前使用的访问方式. */
        val current: Boolean,
        /** Greyed out but clickable. zh-CN: 灰显但可点击. */
        val available: Boolean,
        /** Status labels in display order; empty for none. zh-CN: 按显示顺序的状态标签. */
        val labels: List<Label>,
        /** The label that explains a click on an unavailable row. zh-CN: 点击不可用行时用于说明原因的标签. */
        val unavailableReason: Label?,
    )

    fun options(input: Input): List<Option> = Kind.entries.map { option(it, input) }

    fun option(kind: Kind, input: Input): Option {
        val current = isCurrent(kind, input)
        val status: Label? = when (kind) {
            Kind.STANDARD -> null
            Kind.ALL_FILES -> if (input.hasAllFilesAccess) Label.GRANTED else Label.NOT_GRANTED
            Kind.SHIZUKU -> when (input.shizuku) {
                ShizukuState.NOT_INSTALLED -> Label.SHIZUKU_MISSING
                ShizukuState.NOT_RUNNING -> Label.SHIZUKU_NOT_RUNNING
                ShizukuState.NOT_GRANTED -> Label.NOT_GRANTED
                ShizukuState.GRANTED -> Label.GRANTED
            }
            Kind.ROOT -> if (input.rootAvailable) Label.AVAILABLE else Label.ROOT_UNAVAILABLE
        }
        // Not granted yet is still available: choosing the row asks for the permission.
        // zh-CN: 尚未授权仍视为可用: 选择该行即申请权限.
        val unavailableReason = status?.takeIf { it in UNAVAILABLE_LABELS }
        return Option(
            kind = kind,
            current = current,
            available = unavailableReason == null,
            labels = listOfNotNull(Label.CURRENT.takeIf { current }, status),
            unavailableReason = unavailableReason,
        )
    }

    /**
     * Standard and all files access share the ordinary reader, so the all files row is current when that access is
     * granted and no privileged mode is active.
     *
     * zh-CN: 普通访问与全部文件访问使用同一个普通读取器, 因此已授予全部文件访问且未启用特权模式时, 全部文件访问行为当前项.
     */
    private fun isCurrent(kind: Kind, input: Input) = when (kind) {
        Kind.STANDARD -> input.currentMode == null && !input.hasAllFilesAccess
        Kind.ALL_FILES -> input.currentMode == null && input.hasAllFilesAccess
        Kind.SHIZUKU -> input.currentMode == PrivilegedAccessMode.SHIZUKU
        Kind.ROOT -> input.currentMode == PrivilegedAccessMode.ROOT
    }

    private val UNAVAILABLE_LABELS = setOf(Label.SHIZUKU_MISSING, Label.SHIZUKU_NOT_RUNNING, Label.ROOT_UNAVAILABLE)
}
