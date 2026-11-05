package org.autojs.plugin.alarm.api

import org.autojs.plugin.common.api.PluginActions

/**
 * Discovery and wake-up contract of the alarm plugin family (the script module `alarms`, 3-Chime Alarm roadmap T11,
 * T19). The literals are frozen: the plugin Manifest, the host `<queries>` block, the host receiver and the Plugin
 * Center registration all repeat them. Version 1 has no separate entry for generated applications (roadmap T26); one
 * may be added later as a new action without touching the AIDL.
 *
 * zh-CN: 闹钟插件家族 (脚本模块 `alarms`, 3-Chime Alarm 路线图 T11, T19) 的发现与唤醒契约. 这些字面值已冻结: 插件 Manifest, 宿主 `<queries>`,
 * 宿主接收器与插件中心注册都重复使用它们. 版本 1 不为打包应用另设入口 (路线图 T26); 以后需要时只追加新的 action, 不改 AIDL.
 */
object AlarmPluginActions {

    /** Generic plugin-discovery action answered by the plugin's `IPluginInfoProvider` service. */
    const val INFO = PluginActions.INFO

    /** Action of the [IAlarmPlugin] service; always paired with [SERVICE_CATEGORY]. */
    const val ALARM = "org.autojs.plugin.ALARM"

    /** Intent category of the [ALARM] service, so unrelated `org.autojs.plugin.*` services never match. */
    const val SERVICE_CATEGORY = "alarm"

    /** Signature permission protecting the [ALARM] service and the host's [HOST_TRIGGER] receiver. */
    const val PLUGIN_PERMISSION = "org.autojs.permission.PLUGIN"

    /**
     * Explicit ordered broadcast the plugin sends to the host package when an event concerns an alarm the host has
     * bindings for (roadmap T11, T12), and when the user removes bindings on the plugin's screen. The host receiver is
     * declared in the Manifest only, exported behind [PLUGIN_PERMISSION]; no dynamic receiver ever registers this
     * action. Extras are listed in [AlarmEventKeys] (`EXTRA_*`), the answer in its `RESULT_*` keys.
     *
     * zh-CN: 当事件涉及宿主有绑定的闹钟时 (路线图 T11, T12), 以及用户在插件界面解除绑定时, 插件向宿主包发送的显式有序广播. 宿主接收器只在
     * Manifest 中声明, 以 [PLUGIN_PERMISSION] 保护导出; 任何动态接收器都不注册此 action. extras 见 [AlarmEventKeys] 的 `EXTRA_*`, 应答见其
     * `RESULT_*` 键.
     */
    const val HOST_TRIGGER = "org.autojs.autojs6.action.ALARM_TRIGGER"

    /**
     * Activity action the host starts (explicit package) for `alarms.openPlugin(page)`; the optional string extra
     * [EXTRA_PAGE] names one of [PAGES]. The activity is exported without a permission: it only shows the plugin's own
     * screens.
     *
     * zh-CN: 宿主为 `alarms.openPlugin(page)` 启动的 Activity action (显式包名); 可选字符串 extra [EXTRA_PAGE] 取 [PAGES] 之一. 该 Activity
     * 无权限导出: 它只显示插件自己的界面.
     */
    const val OPEN = "org.autojs.plugin.alarm.OPEN"

    /** String extra of [OPEN]; absent opens the alarm list. */
    const val EXTRA_PAGE = "page"

    const val PAGE_ALARMS = "alarms"
    const val PAGE_TIMERS = "timers"
    const val PAGE_STOPWATCH = "stopwatch"
    const val PAGE_PERMISSIONS = "permissions"
    const val PAGE_SETTINGS = "settings"
    val PAGES: Set<String> = linkedSetOf(PAGE_ALARMS, PAGE_TIMERS, PAGE_STOPWATCH, PAGE_PERMISSIONS, PAGE_SETTINGS)
}
