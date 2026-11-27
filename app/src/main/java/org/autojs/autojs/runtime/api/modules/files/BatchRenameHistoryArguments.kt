package org.autojs.autojs.runtime.api.modules.files

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive

/**
 * What the rename journal keeps and how its batches are named, here so that the packaged app part of `files.batchRename`
 * and the File Manager settings need neither the journal nor the Batch Rename plugin client (docs/inrt-slim/ROADMAP.md
 * P6.26, D55, Q216). `BatchRenameJournalStore` reads them from here; [SOURCES] is a copy of the values of
 * `BatchRenameSource`, kept equal by `PackagedAppBatchRenameParityTest`.
 *
 * zh-CN: 改名日志保留多少批次以及批次如何命名, 放在这里是为了让 `files.batchRename` 的打包应用部分与文件管理器设置既不需要日志也不需要 Batch
 * Rename 插件客户端 (docs/inrt-slim/ROADMAP.md P6.26, D55, Q216). `BatchRenameJournalStore` 从这里读取; [SOURCES] 是 `BatchRenameSource`
 * 各值的拷贝, 由 `PackagedAppBatchRenameParityTest` 保持一致.
 */
object BatchRenameJournalLimits {

    /** Batches kept for scripts and for each plugin by default (Explorer Action `MAX_RENAME_BATCH_RESULTS`). */
    const val MAX_BATCHES = 20

    /** Retention choices of the rename history page (plugin roadmap D39). zh-CN: 重命名历史页面可选的保留批数. */
    val RETENTION_CHOICES: List<Int> = listOf(20, 50, 100)

    /** The values of `BatchRenameSource`, in its order. zh-CN: `BatchRenameSource` 的各值, 顺序相同. */
    val SOURCES: List<String> = listOf("script", "explorer")

    private val BATCH_ID = Regex("b_[0-9a-f]{32}")

    fun isValidBatchId(batchId: String?): Boolean = batchId != null && BATCH_ID.matches(batchId)

}

/**
 * The argument checks of the history members of `files.batchRename` (`undo`, `history`, `deleteHistory`, `clearHistory`),
 * which the packaged app part makes as AutoJs6 does before it answers (docs/inrt-slim/ROADMAP.md P6.26, Q216);
 * `BatchRenameScriptArguments` hands its own checks to these.
 *
 * zh-CN: `files.batchRename` 历史成员 (`undo`, `history`, `deleteHistory`, `clearHistory`) 的参数检查, 打包应用部分在应答之前与 AutoJs6 一样
 * 做这些检查 (docs/inrt-slim/ROADMAP.md P6.26, Q216); `BatchRenameScriptArguments` 的同名检查交给这里.
 */
object BatchRenameHistoryArguments {

    /** `undo(result | batchId)`: the batch ID. zh-CN: `undo(result | batchId)` 中的批次 ID. */
    fun batchId(value: JsonElement?): String {
        val element = (value as? JsonObject)?.get("batchId") ?: value
        val text = (element as? JsonPrimitive)?.takeIf { it.isString }?.asString
        return text?.takeIf(BatchRenameJournalLimits::isValidBatchId)
            ?: batchRenameFailure(BatchRenameScriptCodes.UNDO_UNAVAILABLE, "undo needs a batch ID or the result of apply, got $value")
    }

    /**
     * `deleteHistory(result | batchId)`: the batch ID; an ID that is not one is `INVALID_OPTIONS`.
     * zh-CN: `deleteHistory(result | batchId)` 中的批次 ID; 格式不对时为 `INVALID_OPTIONS`.
     */
    fun historyBatchId(value: JsonElement?): String {
        val element = (value as? JsonObject)?.get("batchId") ?: value
        val text = (element as? JsonPrimitive)?.takeIf { it.isString }?.asString
        return text?.takeIf(BatchRenameJournalLimits::isValidBatchId)
            ?: invalidOptions("deleteHistory needs a batch ID or the result of apply, got $value")
    }

    /**
     * `clearHistory({ source })`: one of [BatchRenameJournalLimits.SOURCES] (`script`, `explorer` for the file manager), or
     * null for every source.
     * zh-CN: `clearHistory({ source })`: [BatchRenameJournalLimits.SOURCES] 之一 (`script`, 文件管理器为 `explorer`), 或表示全部来源的 null.
     */
    fun historySource(value: JsonElement?): String? {
        val json = value?.takeUnless { it.isJsonNull }?.let {
            it as? JsonObject ?: invalidOptions("clearHistory options must be an object")
        } ?: return null
        val element = json.get("source")?.takeUnless { it.isJsonNull } ?: return null
        val text = (element as? JsonPrimitive)?.takeIf { it.isString }?.asString
        return BatchRenameJournalLimits.SOURCES.firstOrNull { it == text }
            ?: invalidOptions("source must be one of ${BatchRenameJournalLimits.SOURCES.joinToString { "\"$it\"" }}, got $element")
    }

    /** `history(limit?)`: 1 to [maxLimit], all of them when omitted. zh-CN: `history(limit?)`: 1 到 [maxLimit], 省略时为全部. */
    fun historyLimit(value: JsonElement?, maxLimit: Int): Int {
        if (value == null || value.isJsonNull) return maxLimit
        val number = (value as? JsonPrimitive)?.takeIf { it.isNumber }?.asDouble
        if (number == null || number != Math.floor(number) || number < 0) {
            invalidOptions("history limit must be a non-negative integer, got $value")
        }
        return number.coerceAtMost(maxLimit.toDouble()).toInt()
    }

    /**
     * The failure of `undo(batchId)` for a batch the journal does not keep, as in AutoJs6 once the batch is gone; in a
     * packaged app, where no batch can be journaled, for every batch.
     * zh-CN: 日志中没有保留该批次时 `undo(batchId)` 的失败, 与 AutoJs6 中批次已不在时相同; 在打包应用中, 因为不会记录任何批次, 对每个批次都是如此.
     */
    fun notKept(batchId: String): BatchRenameScriptException =
        BatchRenameScriptException(BatchRenameScriptCodes.UNDO_UNAVAILABLE, "no rename batch $batchId is kept (the journal keeps the newest batches of each source)")

    private fun invalidOptions(message: String): Nothing = batchRenameFailure(BatchRenameScriptCodes.INVALID_OPTIONS, message)

}
