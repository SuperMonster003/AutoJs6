package org.autojs.plugin.alarm.api

/**
 * Feature names of [AlarmCapabilityKeys.FEATURES] (roadmap T25). Contract version 1 defines the methods of plugin
 * 1.0.0 - 1.3.0 at once; each plugin release lists what it implements, and later releases only add names here.
 *
 * zh-CN: [AlarmCapabilityKeys.FEATURES] 的功能名 (路线图 T25). 契约版本 1 一次定义插件 1.0.0 - 1.3.0 的方法; 每个插件版本列出已实现的功能,
 * 后续版本只在这里追加名字.
 */
object AlarmFeatures {

    /** Alarms, ringing control, ringtones and events (plugin 1.0.0). */
    const val ALARMS = "alarms"

    /** Timers (plugin 1.1.0). */
    const val TIMERS = "timers"

    /** The stopwatch (plugin 1.1.0). */
    const val STOPWATCH = "stopwatch"

    /** Holiday data, holiday filters and refresh (plugin 1.2.0). */
    const val HOLIDAYS = "holidays"

    /** The `beforeRing` event and [IAlarmPlugin.decideBeforeRing] (plugin 1.2.0). */
    const val BEFORE_RING = "beforeRing"

    /** Dismiss challenges, including the script condition (plugin 1.3.0). */
    const val CHALLENGES = "challenges"

    val ALL: List<String> = listOf(ALARMS, TIMERS, STOPWATCH, HOLIDAYS, BEFORE_RING, CHALLENGES)

    fun isKnown(feature: String?): Boolean = feature != null && feature in ALL
}
