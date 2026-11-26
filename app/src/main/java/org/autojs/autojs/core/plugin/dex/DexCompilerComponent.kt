package org.autojs.autojs.core.plugin.dex

// Stays in the main source set: settings import (SettingsImportTargets) reads the selected component in packaged apps
// too, while the DEX compiler provider client moves to the app flavor (docs/inrt-slim/ROADMAP.md P6.13, D39).
// zh-CN: 留在 main 源集: 打包应用里的设置导入 (SettingsImportTargets) 也读取所选组件, DEX 编译器 provider 客户端则移到
// app 风味 (docs/inrt-slim/ROADMAP.md P6.13, D39).

internal data class DexCompilerComponent(
    val packageName: String,
    val className: String,
) {
    init {
        require(packageName.isNotBlank())
        require(className.isNotBlank())
    }
}

internal object DexCompilerComponentCodec {

    private const val FORMAT = "v1"
    private const val MAX_NAME_CHARS = 4_096

    fun encode(component: DexCompilerComponent): String {
        requireValidName(component.packageName, "package")
        requireValidName(component.className, "class")
        return "$FORMAT:${component.packageName.length}:${component.className.length}:" +
            component.packageName + component.className
    }

    fun decodeOrNull(encoded: String?): DexCompilerComponent? {
        if (encoded == null || encoded.length > MAX_ENCODED_CHARS) return null
        val fields = encoded.split(':', limit = 4)
        if (fields.size != 4 || fields[0] != FORMAT) return null
        val packageLength = canonicalLength(fields[1]) ?: return null
        val classLength = canonicalLength(fields[2]) ?: return null
        val payload = fields[3]
        if (packageLength.toLong() + classLength.toLong() != payload.length.toLong()) return null
        val packageName = payload.substring(0, packageLength)
        val className = payload.substring(packageLength)
        if (!isValidName(packageName) || !isValidName(className)) return null
        return runCatching { DexCompilerComponent(packageName, className) }.getOrNull()
    }

    private fun canonicalLength(value: String): Int? {
        if (value.isEmpty() || value.length > MAX_LENGTH_DIGITS) return null
        if (value.length > 1 && value[0] == '0') return null
        return value.toIntOrNull()?.takeIf { it in 1..MAX_NAME_CHARS }
    }

    private fun requireValidName(value: String, label: String) {
        require(isValidName(value)) { "DEX compiler component $label name is invalid" }
    }

    private fun isValidName(value: String): Boolean =
        value.isNotBlank() &&
            value.length <= MAX_NAME_CHARS &&
            value == value.trim() &&
            value.none(Character::isISOControl)

    private const val MAX_LENGTH_DIGITS = 4
    private const val MAX_ENCODED_CHARS = MAX_NAME_CHARS * 2 + 16
}
