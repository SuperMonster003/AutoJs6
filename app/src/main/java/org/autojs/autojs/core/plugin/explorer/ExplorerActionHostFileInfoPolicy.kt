package org.autojs.autojs.core.plugin.explorer

import android.os.Bundle
import org.autojs.plugin.explorer.api.ExplorerActionProtocol
import org.autojs.plugin.explorer.api.ExplorerHostFileInfoKeys
import org.autojs.plugin.explorer.api.ExplorerHostFileInfoValues
import java.util.Locale

// Formerly in ExplorerActionHostFileInfoLoader.kt; on their own so that these pure rules and their test stay in main
// when the loader moves to the app flavor (docs/inrt-slim/ROADMAP.md P4.2).
// zh-CN: 原先在 ExplorerActionHostFileInfoLoader.kt 中; 单独成文件, 加载器移到 app 变体后这些纯规则及其测试仍留在 main
// (docs/inrt-slim/ROADMAP.md P4.2).
//
// Created by Claude (Opus 5.5) on Nov 19, 2026.

internal data class ExplorerActionHostFileInfo(
    val title: String,
    val summary: String,
)

internal object ExplorerActionHostFileInfoPolicy {

    fun parse(
        result: Bundle,
        expectedSourceSha256: String,
    ): ExplorerActionHostFileInfo? = runCatching {
        if (
            result.getInt(
                ExplorerHostFileInfoKeys.ERROR_CODE,
                ExplorerHostFileInfoValues.ERROR_UNRECOVERABLE,
            ) != ExplorerHostFileInfoValues.ERROR_NONE
        ) {
            return@runCatching null
        }
        if (
            result.getInt(ExplorerHostFileInfoKeys.VERSION, 0) !=
            ExplorerActionProtocol.HOST_FILE_INFO_VERSION
        ) {
            return@runCatching null
        }
        val expectedSha256 = normalizeSha256(expectedSourceSha256) ?: return@runCatching null
        val actualSha256 = normalizeSha256(
            result.getString(ExplorerHostFileInfoKeys.SOURCE_SHA256),
        ) ?: return@runCatching null
        if (actualSha256 != expectedSha256) return@runCatching null
        val title = normalizeTitle(result.getString(ExplorerHostFileInfoKeys.TITLE))
            ?: return@runCatching null
        val summary = normalizeSummary(result.getString(ExplorerHostFileInfoKeys.SUMMARY))
            ?: return@runCatching null
        ExplorerActionHostFileInfo(title, summary)
    }.getOrNull()

    internal fun normalizeTitle(value: String?): String? {
        val raw = value ?: return null
        if (raw.length > ExplorerActionProtocol.MAX_HOST_FILE_INFO_TITLE_LENGTH) return null
        return raw
            .map { character -> if (isUnsafe(character)) ' ' else character }
            .joinToString("")
            .replace(HORIZONTAL_WHITESPACE, " ")
            .trim()
            .takeIf(String::isNotEmpty)
    }

    internal fun normalizeSummary(value: String?): String? {
        val raw = value ?: return null
        if (raw.length > ExplorerActionProtocol.MAX_HOST_FILE_INFO_SUMMARY_LENGTH) return null
        val lines = raw.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        if (lines.size > ExplorerActionProtocol.MAX_HOST_FILE_INFO_SUMMARY_LINES) return null
        val normalized = lines.map { line ->
            if (line.length > ExplorerActionProtocol.MAX_HOST_FILE_INFO_SUMMARY_LINE_LENGTH) {
                return null
            }
            line.map { character -> if (isUnsafe(character)) ' ' else character }
                .joinToString("")
                .replace(HORIZONTAL_WHITESPACE, " ")
                .trim()
        }.joinToString("\n").trim()
        return normalized.takeIf(String::isNotEmpty)
    }

    internal fun normalizeSha256(value: String?): String? = value
        ?.takeIf(SHA256_PATTERN::matches)
        ?.lowercase(Locale.ROOT)

    private fun isUnsafe(character: Char): Boolean =
        character.isISOControl() || Character.getType(character) == Character.FORMAT.toInt()

    private val HORIZONTAL_WHITESPACE = Regex("[\\t\\x0B\\f ]+")
    private val SHA256_PATTERN = Regex("[0-9A-Fa-f]{64}")
}
