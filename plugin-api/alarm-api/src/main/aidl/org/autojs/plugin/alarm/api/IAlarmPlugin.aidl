package org.autojs.plugin.alarm.api;

import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import org.autojs.plugin.common.api.PluginInfo;
import org.autojs.plugin.alarm.api.IAlarmEventCallback;
import org.autojs.plugin.alarm.api.IAlarmProgressCallback;

/**
 * Entry point of the alarm plugin (contract version 1, docs/dev/alarm-plugin-protocol-v1.md). Transaction codes follow
 * the declaration order, so methods may only ever be appended (AlarmAidlOrderTest). Version 1 declares every method of
 * plugin 1.0.0 - 1.3.0 at once (3-Chime Alarm roadmap T25); a plugin answers the methods of a feature it does not list
 * in AlarmCapabilityKeys.FEATURES with AlarmErrorCodes.UNSUPPORTED, and the host checks the feature before calling.
 *
 * Requests and answers are Bundles keyed by AlarmOptionKeys and AlarmResultKeys (roadmap T24); every request and answer
 * carries AlarmContract.KEY_CONTRACT_VERSION. A Bundle answer reports failure through AlarmContract.KEY_ERROR_CODE and
 * KEY_ERROR_MESSAGE; refreshHolidays throws IllegalArgumentException or IllegalStateException whose message starts with
 * an AlarmErrorCodes code followed by ": " (AlarmErrorCodes.encode). Files never cross Binder as paths: a ringtone
 * travels as a read-only descriptor the host opened for the script's own file.
 */
interface IAlarmPlugin {
    /** Identity, version and capabilities of the plugin; never null. */
    PluginInfo getInfo();

    /**
     * Live capability bundle keyed by AlarmCapabilityKeys: FEATURES, PERMISSIONS (exact alarm, notifications, full
     * screen), HOLIDAY_DATA_VERSION and WARNINGS.
     */
    Bundle getCapabilities();

    /** Creates an alarm from the alarm options of the request; the answer carries AlarmResultKeys.ALARM. */
    Bundle addAlarm(in Bundle request);

    /** AlarmOptionKeys.ID; the answer carries AlarmResultKeys.ALARM, or no ALARM key when the id is unknown. */
    Bundle getAlarm(in Bundle request);

    /** Optional AlarmOptionKeys.FILTER; the answer carries AlarmResultKeys.ALARMS in creation order. */
    Bundle listAlarms(in Bundle query);

    /**
     * AlarmOptionKeys.ID and PATCH; a key present with a null value clears that option, a group replaces the stored group
     * as a whole. The answer carries AlarmResultKeys.ALARM.
     */
    Bundle updateAlarm(in Bundle request);

    /** AlarmOptionKeys.ID; the answer carries AlarmResultKeys.REMOVED. */
    Bundle removeAlarm(in Bundle request);

    /** AlarmOptionKeys.ID and ENABLED; the answer carries AlarmResultKeys.ALARM. */
    Bundle setAlarmEnabled(in Bundle request);

    /** AlarmOptionKeys.ID; skips the next occurrence of a repeating alarm. The answer carries AlarmResultKeys.ALARM. */
    Bundle skipNext(in Bundle request);

    /** AlarmOptionKeys.ID; undoes skipNext. The answer carries AlarmResultKeys.ALARM. */
    Bundle cancelSkip(in Bundle request);

    /** Optional AlarmOptionKeys.COUNT and FILTER; the answer carries AlarmResultKeys.OCCURRENCES in time order. */
    Bundle upcoming(in Bundle request);

    /** AlarmOptionKeys.OPTIONS and optional COUNT; nothing is stored. The answer carries AlarmResultKeys.TIMES. */
    Bundle preview(in Bundle request);

    /** The answer carries AlarmResultKeys.RINGING (alarms and timers that ring or are snoozed). */
    Bundle ringing(in Bundle request);

    /** Optional AlarmOptionKeys.ID (absent: every ringing one); the answer carries AlarmResultKeys.HANDLED. */
    Bundle dismiss(in Bundle request);

    /** Optional AlarmOptionKeys.ID and MINUTES; the answer carries AlarmResultKeys.HANDLED. */
    Bundle snooze(in Bundle request);

    /** The answer carries AlarmResultKeys.RINGTONES (system ringtones and imported files). */
    Bundle listRingtones(in Bundle query);

    /**
     * Copies a read-only audio file (at most AlarmLimits.MAX_RINGTONE_BYTES) into the plugin's storage, so the alarm
     * keeps ringing after the original is deleted; AlarmOptionKeys.DISPLAY_NAME and optional MIME_TYPE. The answer
     * carries AlarmResultKeys.RINGTONE, whose URI is usable as the sound source.
     */
    Bundle importRingtone(in ParcelFileDescriptor file, in Bundle request);

    /**
     * Registers a live event channel for AlarmOptionKeys.EVENTS (absent: every event). Registering the same callback
     * again replaces its event set. The plugin drops the callback when its process dies (linkToDeath).
     */
    Bundle registerEventCallback(IAlarmEventCallback callback, in Bundle options);

    /** Removes a callback registered with registerEventCallback; unknown callbacks are ignored. */
    void unregisterEventCallback(IAlarmEventCallback callback);

    /**
     * Replaces the binding-hint table with AlarmOptionKeys.HINTS (roadmap T12): the plugin sends the trigger broadcast
     * only for these alarms and events, and schedules beforeRing with the hinted lead. The answer carries
     * AlarmResultKeys.UNKNOWN_IDS.
     */
    Bundle setBindingHints(in Bundle hints);

    /**
     * Decision of a script for a beforeRing event (feature beforeRing): AlarmOptionKeys.OCCURRENCE, ALARM_ID, DECISION
     * and REASON or OVERRIDES. A decision that arrives after the event's deadline is ignored.
     */
    Bundle decideBeforeRing(in Bundle decision);

    /** AlarmOptionKeys.DURATION_MILLIS and the timer options (feature timers); the answer carries AlarmResultKeys.TIMER. */
    Bundle startTimer(in Bundle request);

    /** AlarmOptionKeys.ID; the answer carries AlarmResultKeys.TIMER, or no TIMER key when the id is unknown. */
    Bundle getTimer(in Bundle request);

    /** The answer carries AlarmResultKeys.TIMERS. */
    Bundle listTimers(in Bundle query);

    /**
     * AlarmOptionKeys.ID, ACTION (AlarmContract.TIMER_ACTIONS) and MILLIS for addTime; the answer carries
     * AlarmResultKeys.TIMER, or REMOVED for cancel.
     */
    Bundle controlTimer(in Bundle request);

    /**
     * AlarmOptionKeys.ACTION (AlarmContract.STOPWATCH_ACTIONS, feature stopwatch); the answer carries
     * AlarmResultKeys.STOPWATCH, and LAP for lap.
     */
    Bundle stopwatch(in Bundle request);

    /** The answer carries AlarmResultKeys.REGIONS (feature holidays). */
    Bundle holidayRegions(in Bundle query);

    /** AlarmOptionKeys.DATE and optional REGION; the answer carries AlarmResultKeys.IS_HOLIDAY, IS_WORKDAY and NAME. */
    Bundle checkDate(in Bundle request);

    /** AlarmOptionKeys.YEAR and optional REGION; the answer carries AlarmResultKeys.HOLIDAY_ENTRIES. */
    Bundle listHolidays(in Bundle request);

    /** The answer carries AlarmResultKeys.HOLIDAY_INFO. */
    Bundle holidayInfo(in Bundle query);

    /**
     * Refreshes the holiday data in the background (feature holidays). Returns the operation id reported to the
     * callback, whose completion carries AlarmResultKeys.HOLIDAY_INFO.
     */
    int refreshHolidays(in Bundle request, IAlarmProgressCallback callback);

    /** Cancels an operation started by refreshHolidays; unknown or finished ids are ignored. */
    void cancelOperation(int opId);
}
