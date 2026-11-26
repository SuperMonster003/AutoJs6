package org.autojs.autojs.core.plugin.center.selection

import org.autojs.autojs.core.plugin.center.PluginCenterItem

/**
 * Runs a batch action on its plugins one after another (plugin-center P25, T126 - T128): the step of a plugin may ask
 * (a prompt, the system uninstall dialog) and tells its [Outcome] once it ends, then the next plugin starts, so prompts
 * never pile up. [cancel] (the page went away) stops before the next plugin; [onFinished] then does not run.
 * zh-CN: 逐个对插件执行批量操作 (plugin-center P25, T126 - T128): 一个插件的步骤可以询问 (提示框, 系统卸载对话框), 结束时告知其 [Outcome],
 * 然后开始下一个插件, 因此提示框不会叠在一起. [cancel] (页面已离开) 在下一个插件之前停止, 此时不调用 [onFinished].
 *
 * Created by Claude (Opus 5.5) on Nov 19, 2026.
 */
internal class PluginCenterBatchRun(
    private val targets: List<PluginCenterItem>,
    private val step: (item: PluginCenterItem, done: (Outcome) -> Unit) -> Unit,
    private val onFinished: (Summary) -> Unit,
) {

    enum class Outcome { DONE, SKIPPED, FAILED }

    /** [failed] lists the plugins whose step failed, in the order they ran. zh-CN: [failed] 按执行顺序列出步骤失败的插件. */
    data class Summary(val done: Int, val skipped: Int, val failed: List<PluginCenterItem>)

    private var index = -1
    private var done = 0
    private var skipped = 0
    private val failed = ArrayList<PluginCenterItem>()
    private var cancelled = false

    val isRunning: Boolean get() = !cancelled && index in 0 until targets.size

    fun start() {
        check(index == -1) { "A batch run starts once" }
        next()
    }

    fun cancel() {
        cancelled = true
    }

    private fun next() {
        if (cancelled) return
        index++
        if (index >= targets.size) {
            onFinished(Summary(done, skipped, failed.toList()))
            return
        }
        val current = index
        var told = false
        step(targets[current]) { outcome ->
            // A step tells once; a late or second call is ignored. zh-CN: 步骤只告知一次; 迟到或重复的调用被忽略.
            if (told || current != index) return@step
            told = true
            when (outcome) {
                Outcome.DONE -> done++
                Outcome.SKIPPED -> skipped++
                Outcome.FAILED -> failed += targets[current]
            }
            next()
        }
    }
}
