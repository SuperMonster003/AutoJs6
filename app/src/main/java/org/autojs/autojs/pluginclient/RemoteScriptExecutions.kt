package org.autojs.autojs.pluginclient

import java.util.concurrent.ConcurrentHashMap

/**
 * The scripts started by the v1 `run` / `rerun` commands, by the view id the extension sends (its file path), so that
 * `stop` / `rerun` can end the one still running. Only the execution id is kept, never the execution: the table
 * belongs to the process-wide dev plugin service, and an execution holds its engine and `ScriptRuntime` after the
 * script ended, which made every script run this way "not reclaimed" until the next `run` with the same id, and kept
 * one runtime per distinct id for the life of the process (issue #597). [isRunning] and [stopRunning] look the id up
 * in `ScriptEngineService`, which forgets an execution when its engine is removed, so an id of a finished script
 * stops nothing.
 *
 * A second `run` with the same id while the first one still runs replaces the entry: `stop` then ends the second
 * one, the first keeps running (the behaviour before issue #597, kept).
 *
 * zh-CN: 由 v1 `run` / `rerun` 命令启动的脚本, 按扩展发送的 view id (其文件路径) 记录, 以便 `stop` / `rerun` 结束仍在运行的那一个.
 * 只记执行 id, 从不持有执行本身: 此表属于进程级的开发插件服务, 而执行在脚本结束后仍持有其引擎与 `ScriptRuntime`, 以前经此方式运行的
 * 脚本因此在同一 id 的下一次 `run` 之前一直 "未被回收", 不同 id 各留一个 runtime 直至进程结束 (issue #597). [isRunning] 与
 * [stopRunning] 到 `ScriptEngineService` 查找 id, 引擎移除时它会忘掉该执行, 因此已结束脚本的 id 不会停止任何脚本.
 * 同一 id 在第一个脚本仍运行时再次 `run` 会替换条目: 之后的 `stop` 结束第二个, 第一个继续运行 (issue #597 之前的行为, 保持不变).
 */
internal class RemoteScriptExecutions(
    private val isRunning: (executionId: Int) -> Boolean,
    private val stopRunning: (executionId: Int) -> Boolean,
) {

    private val ids = ConcurrentHashMap<String, Int>()

    /** Number of entries, for tests. zh-CN: 条目数, 供测试使用. */
    val size: Int
        get() = ids.size

    /** Records the execution started for [viewId]; ids of scripts that have ended are dropped first. */
    fun started(viewId: String, executionId: Int) {
        forgetFinished()
        ids[viewId] = executionId
    }

    /**
     * Stops the script started last for [viewId] if it still runs and forgets the id. Returns false when there was
     * none: never started here, already ended, or stopped before.
     * zh-CN: 若 [viewId] 最近启动的脚本仍在运行则停止它, 并忘掉该 id. 没有可停止的脚本时 (未经此处启动, 已结束或已停止) 返回 false.
     */
    fun stop(viewId: String): Boolean {
        val id = ids.remove(viewId) ?: return false
        return stopRunning(id)
    }

    /** Drops the ids of scripts that have ended, so ids that are never stopped do not pile up. */
    fun forgetFinished() {
        ids.entries.removeIf { !isRunning(it.value) }
    }
}
