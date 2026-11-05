package org.autojs.plugin.alarm.api

import org.autojs.plugin.common.api.PluginCapabilityKeys

/**
 * Keys of the `PluginInfo.capabilities` Bundle of the INFO and [IAlarmPlugin] services, and of the live
 * [IAlarmPlugin.getCapabilities] answer (roadmap 4.3, T25). Every value is readable without a call that changes state,
 * so the Plugin Center and `alarms.capabilities()` can show compatibility up front.
 *
 * zh-CN: INFO 服务与 [IAlarmPlugin] 服务的 `PluginInfo.capabilities` Bundle 键, 以及 [IAlarmPlugin.getCapabilities] 实时应答的键
 * (路线图 4.3, T25). 每个值都无需改变状态的调用即可读取, 因此插件中心与 `alarms.capabilities()` 能提前显示兼容性.
 */
object AlarmCapabilityKeys {

    /** Long: host `versionCode` the plugin requires (read type-agnostically by the host). */
    const val REQUIRES_HOST_VERSION = PluginCapabilityKeys.REQUIRES_HOST_VERSION

    /** Int: contract version the plugin answers ([AlarmContract.CONTRACT_VERSION]). */
    const val CONTRACT_VERSION = "alarmContractVersion"

    /**
     * String array: the features the build implements, a subset of [AlarmFeatures.ALL]. The host never calls a method
     * whose feature is missing (`requireFeature`); the plugin answers such a call with [AlarmErrorCodes.UNSUPPORTED].
     */
    const val FEATURES = "alarmFeatures"

    /**
     * Bundle: the permission state of the plugin right now, keyed by [AlarmContract.PERMISSION_EXACT_ALARM],
     * [AlarmContract.PERMISSION_NOTIFICATIONS] and [AlarmContract.PERMISSION_FULL_SCREEN] with Boolean values; live
     * answer only (the INFO snapshot may omit it).
     */
    const val PERMISSIONS = "alarmPermissions"

    /** String: version of the bundled holiday data (feature `holidays`); live answer only. */
    const val HOLIDAY_DATA_VERSION = "alarmHolidayDataVersion"

    /** String array: warnings the user should see in `capabilities()` (for example a year without holiday data). */
    const val WARNINGS = "alarmWarnings"
}
