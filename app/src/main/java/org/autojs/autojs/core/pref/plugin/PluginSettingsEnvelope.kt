package org.autojs.autojs.core.pref.plugin

import org.autojs.autojs.core.pref.SettingsJson
import org.autojs.autojs.core.pref.archive.ImportPlan.SkipReason
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract

/**
 * The outer check of a plugin settings document before the host hands it to the plugin (docs/settings/ROADMAP.md P16.4,
 * `docs/dev/plugin-settings-transfer-protocol-v1.md` "Import", archive-format-v1 6.3): a text that is not one JSON
 * object, of another `format` or another `packageName`, or without a valid `formatVersion` is `INVALID_VALUE`; a
 * `formatVersion` above the one the host reads is `NEWER_FORMAT`. What the document holds under `settings` is the
 * plugin's to check. Pure JVM (R3).
 * zh-CN: 宿主把插件设置文档交给插件之前的外层校验 (ROADMAP P16.4, 契约文档 "Import", 归档格式 6.3): 不是一个 JSON 对象, `format` 或
 * `packageName` 不符, 或没有有效的 `formatVersion` 时为 `INVALID_VALUE`; `formatVersion` 高于宿主所读时为 `NEWER_FORMAT`. `settings`
 * 中的内容由插件校验. 纯 JVM (R3).
 */
object PluginSettingsEnvelope {

    /** Why a document is skipped, with a detail for the log (never a value, R6). zh-CN: 文档被跳过的原因及供日志使用的附注 (不含值). */
    data class Rejection(val reason: SkipReason, val detail: String)

    /** The rejection of the document [text] of the plugin [packageName], or null when it may be handed over. */
    @JvmStatic
    fun check(packageName: String, text: String): Rejection? {
        val root = try {
            SettingsJson.parse(text)
        } catch (_: SettingsJson.SettingsJsonException) {
            null
        } as? Map<*, *> ?: return Rejection(SkipReason.INVALID_VALUE, "not one JSON object")
        if (root[Contract.PAYLOAD_KEY_FORMAT] != Contract.PAYLOAD_FORMAT) return Rejection(SkipReason.INVALID_VALUE, "another format")
        if (root[Contract.PAYLOAD_KEY_PACKAGE_NAME] != packageName) return Rejection(SkipReason.INVALID_VALUE, "another package")
        val version = formatVersionOf(root[Contract.PAYLOAD_KEY_FORMAT_VERSION]) ?: return Rejection(SkipReason.INVALID_VALUE, "no valid formatVersion")
        if (version > Contract.PAYLOAD_FORMAT_VERSION) return Rejection(SkipReason.NEWER_FORMAT, "formatVersion $version")
        return null
    }

    /** A positive whole number, as JSON gives it (a Long, or a Double without a fraction). */
    private fun formatVersionOf(value: Any?): Long? {
        val number = when (value) {
            is Int -> value.toLong()
            is Long -> value
            is Double -> value.takeIf { it % 1.0 == 0.0 && it >= 1.0 && it <= Long.MAX_VALUE.toDouble() }?.toLong()
            is Number -> value.toLong().takeIf { it.toDouble() == value.toDouble() }
            else -> null
        }
        return number?.takeIf { it >= 1 }
    }
}
