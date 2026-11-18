package org.autojs.autojs.runtime.api

import android.app.Activity
import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.inrt.LogActivity
import org.autojs.autojs.inrt.SettingsActivity
import org.autojs.autojs.runtime.api.AppUtils.Companion.ActivityShortForm
import org.autojs.autojs.runtime.exception.WrappedIllegalArgumentException
import org.autojs.autojs6.R

/**
 * Pages behind the activity short forms of app.startActivity, app.startDualActivity and the `intent` option of notices
 * (docs/inrt-slim/ROADMAP.md D6, S2). The shared source set knows only the pages of a packaged application ([PACKAGED_APP]):
 * settings / preferences / pref open its settings page, console / log its log page, the other short forms are not
 * available there. The app flavor registers the host pages at start-up ([register], called from `FlavorRegistrations`
 * before any script runs), so no host page is referenced from the main source set.
 *
 * zh-CN: app.startActivity, app.startDualActivity 与通知 `intent` 选项所用页面简称对应的页面 (docs/inrt-slim/ROADMAP.md D6, S2).
 * 共用源集只认识打包应用的页面 ([PACKAGED_APP]): settings / preferences / pref 打开其设置页, console / log 打开其日志页,
 * 其余简称在打包应用中不可用. app 风味在启动时注册宿主页面 ([register], 由 `FlavorRegistrations` 在任何脚本运行之前调用),
 * 因此 main 源集不引用任何宿主页面.
 */
object ActivityShortForms {

    /** The page of a short form, or null when the short form is not available. zh-CN: 简称对应的页面, 不可用时为 null. */
    fun interface Table {
        fun targetOf(form: ActivityShortForm): Class<out Activity>?
    }

    /** The result of [lookup]. zh-CN: [lookup] 的结果. */
    sealed interface Lookup {
        data class Page(val target: Class<out Activity>) : Lookup
        data class Unavailable(val form: ActivityShortForm) : Lookup
        data object Unknown : Lookup
    }

    /** Pages of a packaged application (D6). zh-CN: 打包应用的页面 (D6). */
    @JvmField
    val PACKAGED_APP = Table { form ->
        when (form) {
            ActivityShortForm.SETTINGS, ActivityShortForm.PREFERENCES, ActivityShortForm.PREF -> SettingsActivity::class.java
            ActivityShortForm.CONSOLE, ActivityShortForm.LOG -> LogActivity::class.java
            else -> null
        }
    }

    @Volatile
    private var table: Table = PACKAGED_APP

    /** Called by the app flavor with the host pages. zh-CN: 由 app 风味以宿主页面调用. */
    @JvmStatic
    fun register(table: Table) {
        this.table = table
    }

    @JvmStatic
    fun targetOf(form: ActivityShortForm): Class<out Activity>? = table.targetOf(form)

    /** The short form named [name], ignoring case as app.startActivity always did. zh-CN: 名为 [name] 的简称, 与 app.startActivity 一贯的做法相同, 不区分大小写. */
    @JvmStatic
    fun forName(name: String): ActivityShortForm? = ActivityShortForm.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }

    @JvmStatic
    fun lookup(name: String): Lookup {
        val form = forName(name) ?: return Lookup.Unknown
        return targetOf(form)?.let { Lookup.Page(it) } ?: Lookup.Unavailable(form)
    }

    /**
     * The page of [name]; an unknown short form, or one a packaged application does not have, throws an error naming it.
     * zh-CN: [name] 对应的页面; 未知的简称, 或打包应用没有的简称, 抛出带该名字的错误.
     */
    @JvmStatic
    fun resolve(name: String): Class<out Activity> = when (val result = lookup(name)) {
        is Lookup.Page -> result.target
        is Lookup.Unavailable -> throw WrappedIllegalArgumentException(
            GlobalAppContext.get().getString(R.string.error_activity_short_form_unavailable_in_packaged_app, name),
        )
        Lookup.Unknown -> throw WrappedIllegalArgumentException("Activity short form $name cannot be found")
    }

}
