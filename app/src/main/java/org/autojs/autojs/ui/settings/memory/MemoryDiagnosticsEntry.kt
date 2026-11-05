package org.autojs.autojs.ui.settings.memory

import android.app.Activity
import android.content.Context
import android.content.Intent
import org.autojs.autojs6.R

/**
 * Where the Memory diagnostics page lives, as cited by the unreclaimed-runtime console warning (docs/feedback-680/ROADMAP.md T8).
 * The console turns the cited path into a link that opens the page.
 * zh-CN: 内存诊断 页的入口, 供 "runtime 未被回收" 控制台警告引用 (docs/feedback-680/ROADMAP.md T8). 控制台把引用的路径变为打开该页的链接.
 */
object MemoryDiagnosticsEntry {

    /**
     * The entry path built from the page titles, e.g. "Settings > Developer > Developer options > Memory diagnostics".
     * zh-CN: 由各级页面标题组成的入口路径, 例如 "设置 > 开发者 > 开发者选项 > 内存诊断".
     */
    @JvmStatic
    fun path(context: Context): String = listOf(
        R.string.text_settings,
        R.string.text_developer,
        R.string.text_developer_options,
        R.string.text_memory_diagnostics,
    ).joinToString(" > ") { context.getString(it) }

    @JvmStatic
    fun open(context: Context) {
        val intent = Intent(context, MemoryDiagnosticsActivity::class.java)
        if (context !is Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

}
