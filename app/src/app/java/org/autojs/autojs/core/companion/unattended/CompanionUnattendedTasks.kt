package org.autojs.autojs.core.companion.unattended

import org.autojs.autojs.core.companion.unattended.CompanionUnattendedContract.Code
import org.autojs.autojs.core.companion.unattended.CompanionUnattendedContract.TaskState
import org.autojs.autojs.core.pref.SettingsJson
import java.io.File
import java.io.IOException

/**
 * The records of the unattended tasks (docs/companion/ROADMAP.md P6.3): one JSON file per task in [directory]
 * (`filesDir/companion/unattended`), written whenever the task changes phase or ends, so `status` still answers after
 * the process was ended by the system: a record left [TaskState.RUNNING] that no task of this process owns is
 * [interrupted]. Only the [KEEP] newest records stay. A record holds the request without secrets, phases, codes and the
 * result JSON of [CompanionUnattendedReport] (R4). Pure JVM (R9).
 *
 * zh-CN: 无人值守任务的记录 (ROADMAP P6.3): 每个任务在 [directory] (`filesDir/companion/unattended`) 中一个 JSON 文件, 任务切换阶段或结束时写入,
 * 因此进程被系统结束后 `status` 仍能应答: 停留在 [TaskState.RUNNING] 而本进程中没有对应任务的记录视为 [interrupted]. 只保留最新的 [KEEP] 条.
 * 记录只含不带秘密的请求, 阶段, 结果码与 [CompanionUnattendedReport] 的结果 JSON (R4). 纯 JVM (R9).
 */
class CompanionUnattendedTasks(private val directory: File) {

    /**
     * One task: [phase] is the part running now (`verify`, `plan`, `prepare`, then the sections of the engine in
     * lower case, `finish`), [progress] the phases of the engine's sections, [code] / [detail] why it failed or was
     * cancelled, [result] what it did once it ended.
     * zh-CN: 一个任务: [phase] 为当前运行的部分 (`verify`, `plan`, `prepare`, 然后是引擎各部分的小写名, `finish`), [progress] 为引擎各部分的阶段,
     * [code] / [detail] 为失败或取消的原因, [result] 为结束后的结果.
     */
    data class Record @JvmOverloads constructor(
        val id: String,
        val state: TaskState,
        val phase: String,
        val createdAt: Long,
        val updatedAt: Long,
        val request: Map<String, Any?>,
        val code: Code? = null,
        val detail: String? = null,
        val progress: Map<String, Any?> = emptyMap(),
        val result: Map<String, Any?>? = null,
    ) {
        fun toJson(): Map<String, Any?> = linkedMapOf(
            "id" to id,
            "state" to state.id,
            "phase" to phase,
            "code" to code?.name,
            "detail" to detail,
            "createdAt" to createdAt,
            "updatedAt" to updatedAt,
            "request" to request,
            "progress" to progress,
            "result" to result,
        )

        companion object {
            @JvmStatic
            @Suppress("UNCHECKED_CAST")
            fun fromJson(json: Any?): Record? {
                val map = json as? Map<String, Any?> ?: return null
                val id = (map["id"] as? String)?.takeIf(CompanionUnattendedContract::isTaskId) ?: return null
                return Record(
                    id = id,
                    state = TaskState.of(map["state"] as? String) ?: return null,
                    phase = map["phase"] as? String ?: return null,
                    createdAt = SettingsJson.toLong(map["createdAt"]) ?: return null,
                    updatedAt = SettingsJson.toLong(map["updatedAt"]) ?: return null,
                    request = map["request"] as? Map<String, Any?> ?: emptyMap(),
                    code = (map["code"] as? String)?.let { name -> Code.entries.firstOrNull { it.name == name } },
                    detail = map["detail"] as? String,
                    progress = map["progress"] as? Map<String, Any?> ?: emptyMap(),
                    result = map["result"] as? Map<String, Any?>,
                )
            }
        }
    }

    /** Writes [record] (through a temporary file, so a reader never sees half of it), then drops old records. */
    @Synchronized
    @Throws(IOException::class)
    fun save(record: Record) {
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create the task directory")
        val target = fileOf(record.id)
        val temporary = File(directory, "${record.id}$TEMPORARY_SUFFIX")
        temporary.writeText(SettingsJson.stringify(record.toJson()), Charsets.UTF_8)
        if (!temporary.renameTo(target)) {
            target.delete()
            if (!temporary.renameTo(target)) {
                temporary.delete()
                throw IOException("Cannot write the task record")
            }
        }
        prune()
    }

    /** The record of [id], or null. zh-CN: [id] 的记录, 没有时为 null. */
    @Synchronized
    fun load(id: String): Record? {
        if (!CompanionUnattendedContract.isTaskId(id)) return null
        val file = fileOf(id)
        if (!file.isFile) return null
        return try {
            Record.fromJson(SettingsJson.parse(file.readText(Charsets.UTF_8)))
        } catch (_: Exception) {
            null
        }
    }

    /** The newest record, or null. zh-CN: 最新的记录, 没有时为 null. */
    @Synchronized
    fun latest(): Record? = all().maxByOrNull { it.createdAt }

    /** Every readable record, the newest first. zh-CN: 全部可读的记录, 最新的在前. */
    @Synchronized
    fun all(): List<Record> = (directory.listFiles { f -> f.isFile && f.name.endsWith(SUFFIX) } ?: emptyArray())
        .mapNotNull { load(it.name.removeSuffix(SUFFIX)) }
        .sortedByDescending { it.createdAt }

    /**
     * [record] marked as interrupted (the process ended while it ran), saved; a finished record is returned as it is.
     * zh-CN: 把 [record] 标记为被中断 (运行时进程结束) 并保存; 已结束的记录原样返回.
     */
    @Synchronized
    fun interrupted(record: Record, now: Long): Record {
        if (record.state.finished) return record
        val ended = record.copy(state = TaskState.FAILED, code = Code.INTERRUPTED, detail = "The process of AutoJs6 ended during ${record.phase}", updatedAt = now)
        runCatching { save(ended) }
        return ended
    }

    private fun prune() {
        val records = (directory.listFiles { f -> f.isFile && f.name.endsWith(SUFFIX) } ?: emptyArray()).sortedByDescending { it.lastModified() }
        records.drop(KEEP).forEach { it.delete() }
        directory.listFiles { f -> f.name.endsWith(TEMPORARY_SUFFIX) && System.currentTimeMillis() - f.lastModified() > STALE_TEMPORARY_MILLIS }?.forEach { it.delete() }
    }

    private fun fileOf(id: String) = File(directory, "$id$SUFFIX")

    companion object {

        /** How many records stay. zh-CN: 保留的记录数. */
        const val KEEP = 10

        private const val SUFFIX = ".json"

        private const val TEMPORARY_SUFFIX = ".json.tmp"

        private const val STALE_TEMPORARY_MILLIS = 60_000L
    }
}
