package org.autojs.autojs.runtime.api.modules.files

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
