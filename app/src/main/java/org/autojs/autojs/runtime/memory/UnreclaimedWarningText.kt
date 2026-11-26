package org.autojs.autojs.runtime.memory

import androidx.annotation.StringRes
import org.autojs.autojs6.R

/**
 * The console warning for a finished script whose runtime was not reclaimed (docs/feedback-680/ROADMAP.md P29.3). AutoJs6 points
 * to its "Developer options > Memory diagnostics" page. A packaged app has no such page and no switch for the warning, so its
 * warning names no entry and suggests running the same script in AutoJs6 instead; the warning itself is kept, because it is
 * what tells the developer of the packaged app that a script keeps its runtime alive.
 *
 * zh-CN: 脚本结束后 runtime 未被回收时的控制台警告 (docs/feedback-680/ROADMAP.md P29.3). AutoJs6 中指向 "开发者选项 > 内存诊断" 页面. 打包应用
 * 没有这个页面, 也没有这条警告的开关, 所以它的警告不写入口, 改为建议在 AutoJs6 中运行同一脚本; 警告本身保留, 因为打包应用的开发者要靠它
 * 得知脚本让 runtime 一直无法回收.
 */
object UnreclaimedWarningText {

    /** The string resource of the warning in AutoJs6 ([isPackagedApp] false) or in a packaged app. */
    @JvmStatic
    @StringRes
    fun resource(isPackagedApp: Boolean): Int = when (isPackagedApp) {
        true -> R.string.text_memory_runtime_not_reclaimed_packaged_app
        else -> R.string.text_memory_runtime_not_reclaimed
    }

    /**
     * The warning for the script [source]: [string] formats a string resource with its arguments, and [entryPath] gives the
     * path of the memory diagnostics page, which is read only in AutoJs6.
     * zh-CN: 脚本 [source] 的警告: [string] 按参数格式化字符串资源, [entryPath] 给出内存诊断页面的路径, 只在 AutoJs6 中读取.
     */
    @JvmStatic
    fun format(isPackagedApp: Boolean, source: String, entryPath: () -> String, string: (Int, Array<out Any>) -> String): String = when (isPackagedApp) {
        true -> string(resource(true), arrayOf(source))
        else -> string(resource(false), arrayOf(source, entryPath()))
    }

}
