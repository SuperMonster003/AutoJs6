package org.autojs.autojs.core.plugin.r8

// Stays in the main source set: settings import (SettingsImportTargets) reads the selected component in packaged apps
// too, while the R8 compiler provider client moves to the app flavor (docs/inrt-slim/ROADMAP.md P6.13, D39).
// zh-CN: 留在 main 源集: 打包应用里的设置导入 (SettingsImportTargets) 也读取所选组件, R8 编译器 provider 客户端则移到
// app 风味 (docs/inrt-slim/ROADMAP.md P6.13, D39).

/** A fully qualified service component; no package-only or implicit selection is representable. */
internal data class R8CompilerComponent(
    val packageName: String,
    val className: String,
) {
    init {
        require(isValidComponentPart(packageName)) { "R8 compiler package name is invalid" }
        require(isValidComponentPart(className)) { "R8 compiler class name is invalid" }
    }
}

internal object R8CompilerComponentCodec {
    private const val FORMAT = "r8-v1"
    private const val MAX_NAME_CHARS = 4_096
    private const val MAX_LENGTH_DIGITS = 4
    private const val MAX_ENCODED_CHARS = MAX_NAME_CHARS * 2 + 24

    fun encode(component: R8CompilerComponent): String =
        "$FORMAT:${component.packageName.length}:${component.className.length}:" +
            component.packageName + component.className

    fun decodeOrNull(encoded: String?): R8CompilerComponent? {
        if (encoded == null || encoded.length > MAX_ENCODED_CHARS) return null
        val fields = encoded.split(':', limit = 4)
        if (fields.size != 4 || fields[0] != FORMAT) return null
        val packageLength = canonicalLength(fields[1]) ?: return null
        val classLength = canonicalLength(fields[2]) ?: return null
        val payload = fields[3]
        if (packageLength.toLong() + classLength.toLong() != payload.length.toLong()) return null
        return runCatching {
            R8CompilerComponent(
                payload.substring(0, packageLength),
                payload.substring(packageLength),
            )
        }.getOrNull()
    }

    private fun canonicalLength(value: String): Int? {
        if (value.isEmpty() || value.length > MAX_LENGTH_DIGITS) return null
        if (value.length > 1 && value.startsWith('0')) return null
        return value.toIntOrNull()?.takeIf { it in 1..MAX_NAME_CHARS }
    }
}

private fun isValidComponentPart(value: String): Boolean = value.isNotBlank() &&
    value.length <= 4_096 && value == value.trim() && value.none(Character::isISOControl)
