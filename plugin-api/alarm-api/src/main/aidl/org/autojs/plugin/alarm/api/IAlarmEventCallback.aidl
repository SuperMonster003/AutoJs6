package org.autojs.plugin.alarm.api;

import android.os.Bundle;

/**
 * Live event channel registered with IAlarmPlugin.registerEventCallback (roadmap T13). The plugin calls onEvent once per
 * event whose type is in the registered set; the Bundle is keyed by AlarmEventKeys (AlarmEvent is the typed view) and
 * stays below AlarmLimits.MAX_EVENT_JSON_BYTES. Calls are oneway, so a slow host never delays a ringing alarm.
 */
oneway interface IAlarmEventCallback {
    void onEvent(in Bundle event);
}
