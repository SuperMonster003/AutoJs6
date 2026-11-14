# Alarm plugin protocol v1

## Purpose

The alarm plugin (`AutoJs6-Plugin-Three-Chime-Alarm`, display name 3-Chime Alarm) gives AutoJs6 its own alarms,
timers, a stopwatch, holiday-aware repetition, `beforeRing` decisions and dismiss challenges. AutoJs6 offers it as the
script module `alarms`; the system clock intents (`alarms.system`) need no plugin and are not part of this contract.

Division of work (plugin roadmap D20, T11 - T13, T15, T24, T25):

- The plugin owns the alarms (storage, scheduling with exact alarms, ringing, the notification and the full-screen
  screen, ringtones, holiday data). Alarms keep ringing when AutoJs6 is not running, force-stopped or uninstalled.
- The host discovers and binds the plugin, normalizes and checks every script argument first, opens the script's
  ringtone files itself, keeps the script bindings (alarm id -> script path) and starts bound scripts when the plugin
  reports an event. The plugin never learns a script path.
- Requests and answers are `Bundle`s keyed by `AlarmOptionKeys` / `AlarmResultKeys` / `AlarmEventKeys` (T24). Version 1
  declares every method of plugin 1.0.0 - 1.3.0 at once; the plugin lists the implemented ones in `alarmFeatures` (T25).

The contract lives in the host module `plugin-api/alarm-api` (package `org.autojs.plugin.alarm.api`); its literals are
frozen by `AlarmContractTest`, its transaction order by `AlarmAidlOrderTest`, and its codecs are checked by
`AlarmCodecTest`. The host client is `core/plugin/alarm` (`AlarmPluginHost`, `AlarmBindingStore`,
`AlarmTriggerReceiver`, `AlarmTriggerDispatcher`, `AlarmRemovalGrace`).

## Discovery and binding

| Item | Value |
| --- | --- |
| Capability service | action `org.autojs.plugin.ALARM`, category `alarm` |
| Info service | action `org.autojs.plugin.INFO`, category `three-chime-alarm` |
| Permission | `org.autojs.permission.PLUGIN` (signature) on every exported entry except the `OPEN` activity, the launcher entries and the clock intent activity (protected by `com.android.alarm.permission.SET_ALARM`, as the AOSP clock) |
| Identity | id `three-chime-alarm`, engine `alarm`, variant `default` |
| Package | `io.github.supermonster003.autojs6.plugin.three.chime.alarm` |
| Host trigger | broadcast action `org.autojs.autojs6.action.ALARM_TRIGGER`, receiver `AlarmTriggerReceiver` |
| Plugin screens | activity action `org.autojs.plugin.alarm.OPEN`, string extra `page`: `alarms` (default), `timers`, `stopwatch`, `permissions`, `settings` |

Any package that answers the capability query with engine `alarm` and variant `default` may be selected; the Plugin
Center lists the official package once, under its INFO identity, and probes it through the capability service.
Version 1 has no packaged (in-APK) entry: alarms must outlive the script process, so packaged apps use the installed
plugin like the host does (derived decision T26).

`PluginInfo.capabilities` carries:

| Key | Type | Meaning |
| --- | --- | --- |
| `requiresHostVersion` | Long | at least `AlarmPluginIds.REQUIRED_HOST_VERSION_CODE` (see Status) |
| `alarmContractVersion` | Int | 1 |
| `alarmFeatures` | String array | the features the build implements, a subset of the table below |

`getCapabilities` answers the same keys plus the live state:

| Key | Type | Meaning |
| --- | --- | --- |
| `alarmPermissions` | Bundle | Booleans `exactAlarm`, `notifications`, `fullScreen`: what the plugin holds right now |
| `alarmHolidayDataVersion` | String, optional | version of the holiday data (feature `holidays`) |
| `alarmWarnings` | String array, optional | conditions the user should see (for example a year without holiday data) |

| Feature | Plugin release | Unlocks |
| --- | --- | --- |
| `alarms` | 1.0.0 | `addAlarm` ... `preview`, `ringing`, `dismiss`, `snooze`, `listRingtones`, `importRingtone`, `registerEventCallback`, `unregisterEventCallback`, `setBindingHints` |
| `timers` | 1.1.0 | `startTimer`, `getTimer`, `listTimers`, `controlTimer` |
| `stopwatch` | 1.1.0 | `stopwatch` |
| `holidays` | 1.2.0 | `holidayRegions`, `checkDate`, `listHolidays`, `holidayInfo`, `refreshHolidays`, `cancelOperation`; the `holidays` alarm option |
| `beforeRing` | 1.2.0 | `decideBeforeRing`; `beforeRing` events and binding leads |
| `challenges` | 1.3.0 | the `dismiss` alarm option |

The host refuses a call whose feature the plugin does not advertise with `PLUGIN_INCOMPATIBLE` before any transaction
(`AlarmPluginHost.requireFeature`), and refuses a non-null alarm option of a missing feature (`holidays`, `dismiss`) the
same way; a null that clears it in a patch needs no feature. `getInfo` and `getCapabilities` need no feature. A plugin
that receives a call or a non-null option of a feature it does not implement answers `UNSUPPORTED`.

The host reports three degraded states before any call, with the same meaning as the other capability plugins:

| Code | When |
| --- | --- |
| `PLUGIN_UNAVAILABLE` | no installed package answers the capability query |
| `PLUGIN_DISABLED` | packages answer, but none is both authorized and enabled in the Plugin Center |
| `PLUGIN_INCOMPATIBLE` | an enabled package answers, but its engine, variant, contract version or `requiresHostVersion` does not match, its service is not exported behind the plugin permission, or it lacks the feature of the call |

Short calls use the pooled binding of `AidlPluginHost`, which idles out after 30 seconds. While at least one script
listens with `alarms.on`, the host keeps one dedicated binding for its event callback (see "Live listeners").

## Binder interfaces

```java
interface IAlarmPlugin {
    PluginInfo getInfo();
    Bundle getCapabilities();
    // feature alarms
    Bundle addAlarm(in Bundle request);
    Bundle getAlarm(in Bundle request);
    Bundle listAlarms(in Bundle query);
    Bundle updateAlarm(in Bundle request);
    Bundle removeAlarm(in Bundle request);
    Bundle setAlarmEnabled(in Bundle request);
    Bundle skipNext(in Bundle request);
    Bundle cancelSkip(in Bundle request);
    Bundle upcoming(in Bundle request);
    Bundle preview(in Bundle request);
    Bundle ringing(in Bundle request);
    Bundle dismiss(in Bundle request);
    Bundle snooze(in Bundle request);
    Bundle listRingtones(in Bundle query);
    Bundle importRingtone(in ParcelFileDescriptor file, in Bundle request);
    Bundle registerEventCallback(IAlarmEventCallback callback, in Bundle options);
    void unregisterEventCallback(IAlarmEventCallback callback);
    Bundle setBindingHints(in Bundle hints);
    // feature beforeRing
    Bundle decideBeforeRing(in Bundle decision);
    // features timers and stopwatch
    Bundle startTimer(in Bundle request);
    Bundle getTimer(in Bundle request);
    Bundle listTimers(in Bundle query);
    Bundle controlTimer(in Bundle request);
    Bundle stopwatch(in Bundle request);
    // feature holidays
    Bundle holidayRegions(in Bundle query);
    Bundle checkDate(in Bundle request);
    Bundle listHolidays(in Bundle request);
    Bundle holidayInfo(in Bundle query);
    int refreshHolidays(in Bundle request, IAlarmProgressCallback callback);
    void cancelOperation(int opId);
}

oneway interface IAlarmEventCallback {
    void onEvent(in Bundle event);
}

oneway interface IAlarmProgressCallback {
    void onProgress(int opId, long done, long total);
    void onCompleted(int opId, in Bundle result);
    void onFailed(int opId, in Bundle error);
}
```

### Common rules

- Transaction codes follow the declaration order; later versions may only append methods (`AlarmAidlOrderTest`).
- Every request and answer carries `contractVersion` (Int, 1). `AlarmBundles.of` stamps it. The plugin accepts a request
  without the stamp and answers `UNSUPPORTED` for another version; the host reports an answer without the stamp or with
  another version as `PLUGIN_INCOMPATIBLE`.
- A Bundle answer reports failure with `errorCode` (one of the error codes below) and `errorMessage` (at most 1024 UTF-8
  bytes, `AlarmBundles.error`); a successful answer has no `errorCode`. `refreshHolidays` answers an operation id; it
  throws `IllegalArgumentException` or `IllegalStateException` whose message is `AlarmErrorCodes.encode(code, detail)`
  (`CODE: detail`) only for a request it cannot start. A plugin without the feature answers an id and reports
  `UNSUPPORTED` through `onFailed` at once; `cancelOperation` ignores an unknown id (derived decision T78). An unknown
  code, a null answer or any other exception is reported to scripts as `INTERNAL`.
- The plugin rejects unknown keys at the top level of a request and inside the groups with `INVALID_OPTIONS`, so a
  typo never passes silently; answers may carry keys the reader does not know, and readers ignore them.
- Host timeouts: 15 s for plain calls, 60 s for `importRingtone`, 120 s for a holiday refresh (`AlarmContract`). A call
  that times out reports `TIMEOUT`; a binder that dies during the call reports `SESSION_CLOSED`.
- The callbacks are oneway: a slow or dead host never delays a ringing alarm.

### Value tree

Every Bundle maps to one value tree (`AlarmValues`): `String`, `Boolean`, `Int`, `Long`, `Double`, `long[]`, a string
array, a nested Bundle, a parcelable array list of Bundles, or a present key with a null value. `AlarmBundles` converts
the tree to and from a Bundle and `AlarmJson` to and from JSON, so the snapshots (`AlarmSnapshot`, `TimerSnapshot`,
`RingingSnapshot`, `OccurrenceSnapshot`, `StopwatchSnapshot`, `RingtoneSnapshot`, `AlarmEvent`, `BindingHint`) read the
same from a Binder answer and from a trigger broadcast (derived decision T30). Readers accept `Int` for `Long` and
integral numbers for `Int`, because JSON does not keep the two apart.

## Requests

### Alarm options

The host normalizes script options into this form before the call; the plugin validates them again and is the
authority on limits. `AlarmSpec` is the typed view.

| Key | Type | Meaning |
| --- | --- | --- |
| `hour`, `minute`, `second` | Int | wall-clock time; `hour` and `minute` together, `second` 0 - 59 (default 0); exactly one of the time and `at` is required |
| `date` | String `YYYY-MM-DD` | date of a one-shot alarm, or the first date of a recurrence. When absent the plugin fills it (derived decision T48): a recurrence starts today, a one-shot alarm takes the next day its time is reached, in the alarm's zone (else the device zone). A filled date follows later time, `repeat` and `timeZone` patches until `date` is given; enabling a one-shot alarm whose time has passed moves it to the next such day. The snapshot shows the filled date |
| `at` | Long | absolute epoch milliseconds (>= 0) of a one-shot alarm; not combined with `date` or `repeat` |
| `repeat` | String | normalized RRULE without the `RRULE:` prefix; absent means one-shot, a blank rule is `INVALID_RULE` |
| `exclude` | String array | excluded dates `YYYY-MM-DD` (at most 366) |
| `timeZone` | String | IANA zone id (at most 128 characters); absent follows the device |
| `holidays` | Bundle | `region` (optional, ISO 3166-1 code with optional subdivision) and `mode` (`skip`, `only`, `workdays`); feature `holidays` |
| `label` | String | at most 100 characters |
| `enabled` | Boolean | default true |
| `tag` | String | free grouping text, at most 100 characters |
| `sound` | Bundle | `source` (`default`, `silent` or a ringtone uri with a scheme, at most 2048 characters), `volume` (Double 0 - 1), `rampSeconds` (Int 0 - 300) |
| `vibrate` | Boolean | vibrate with the default pattern |
| `vibratePattern` | long[] | custom pattern (wait, vibrate, ...), 1 - 64 entries, each >= 0, not all zero; implies `vibrate`, so `vibrate` false with a pattern is `INVALID_OPTIONS` |
| `speak` | Bundle | `text` (1 - 500 characters, not blank), `engine` and `language` (at most 128 characters), `rate` and `pitch` (> 0), `mode` (`before`, `after`, `interleave`, `only`), `repeatInterval` (0 - 3600 seconds) |
| `snooze` | Bundle | `enabled` (false is the script's `snooze: false`), `minutes` (1 - 60, default 10), `max` (1 - 10, default 3) |
| `autoSilenceMinutes` | Int | 1 - 60, default 10 (30 with a challenge) |
| `dismiss` | Bundle | `challenge` (`none`, `math`, `shake`, `type`, `script`), `mathDifficulty` (1 - 3), `mathCount`, `shakeCount`, `typeText`, `scriptFallback`, `allowSnooze`; feature `challenges` |

The defaults above are the plugin's factory values. When an alarm leaves out `sound.source`, `vibrate`, `snooze`
(or only its `minutes` or `max`) or `autoSilenceMinutes`, the plugin applies the default set on its settings page when
the alarm starts ringing (derived decision T84; read again when ringing resumes after a process restart). The alarm
itself stores no default, so `getAlarm` / `listAlarms` still report those keys as absent, and a settings change only
affects later rings.

### Methods

| Method | Request | Answer |
| --- | --- | --- |
| `addAlarm` | the alarm options | `alarm` |
| `getAlarm` | `id` | `alarm`, absent when the id is unknown |
| `listAlarms` | optional `filter` | `alarms` (creation order) |
| `updateAlarm` | `id`, `patch` | `alarm` |
| `removeAlarm` | `id` | `removed` |
| `setAlarmEnabled` | `id`, `enabled` | `alarm` |
| `skipNext` / `cancelSkip` | `id` | `alarm` |
| `upcoming` | optional `count` (1 - 100, default 1), `filter` | `occurrences` |
| `preview` | `options`, optional `count` (1 - 366, default 10) | `times` (long[]) |
| `ringing` | none | `ringing` |
| `dismiss` / `snooze` | optional `id` (absent: every sounding or waiting alarm; `dismiss` also ends running snoozes); `snooze` optional `minutes` (1 - 60, default the alarm's `snooze.minutes`) | `handled` (false when nothing matched or every match refused: snooze disabled, `max` reached, already snoozed; derived decision T65) |
| `listRingtones` | none | `ringtones` |
| `importRingtone` | descriptor, `displayName`, optional `mimeType` | `ringtone` |
| `registerEventCallback` | callback, optional `events` (absent: every event; empty: none; an unknown name is `INVALID_OPTIONS`) | empty answer; registering the same callback again replaces its events, a 9th callback is `LIMIT_EXCEEDED` (derived decision T77) |
| `setBindingHints` | `hints` | `unknownIds` |
| `decideBeforeRing` | `occurrence`, `alarmId`, `decision`, `reason` or `overrides` | empty answer |
| `startTimer` | `durationMillis` (1 s - 100 h), timer options | `timer` |
| `getTimer` | `id` | `timer`, absent when the id is unknown |
| `listTimers` | none | `timers` |
| `controlTimer` | `id`, `action` (`pause`, `resume`, `addTime`, `reset`, `cancel`), `millis` for `addTime` | `timer`, or `removed` for `cancel` |
| `stopwatch` | `action` (`state`, `start`, `pause`, `resume`, `lap`, `reset`) | `stopwatch`, plus `lap` for `lap` |
| `holidayRegions` | none | `regions` |
| `checkDate` | `date`, optional `region` | `isHoliday`, `isWorkday`, optional `name` |
| `listHolidays` | `year`, optional `region` | `entries` |
| `holidayInfo` | none | `info` |
| `refreshHolidays` | optional `region` | operation id; completion carries `info` |

The filter Bundle has `sources` (String array of `user`, `script`, `tool`, `intent`; matches the creating `source`, not
`updatedBy`), `tag`, `enabled` and `label` (exact match). A RegExp label filter of the script is applied by the host on
the answer. The timer options are `label`, `sound`, `vibrate`, `vibratePattern`, `speak` and `autoSilenceMinutes`.

An unknown alarm id is `NOT_FOUND` for `updateAlarm`, `setAlarmEnabled`, `skipNext` and `cancelSkip`; `getAlarm`
answers no `alarm`, `removeAlarm` answers `removed` false, and `dismiss` / `snooze` answer `handled` false (derived
decision T75).

- `setAlarmEnabled` with the current state answers the snapshot unchanged and sends no `change`; disabling also clears
  a pending skip and a running snooze (derived decisions T55, T58).
- `skipNext` on a one-shot alarm disables it; on a disabled, already skipping or finished alarm it answers the snapshot
  unchanged. The `skip` event (`reason` `skipNext`) is sent when the skipped time comes; changing the time or rule
  clears the skip without an event. `cancelSkip` without a pending skip answers the snapshot unchanged.
- `upcoming` lists the next instances of enabled alarms matching `filter` in time order (ties in creation order); a
  running snooze is listed at its end, a skipped instance is left out. `preview` lists the next future times of
  `options` without storing them; an absent `date` is filled as for `addAlarm` (derived decision T54).

### Patch semantics (`updateAlarm`)

- A key that is absent keeps the stored value.
- A key present with a null value clears the option back to the plugin default (`label`, `tag`, `repeat`, `exclude`,
  `timeZone`, `holidays`, `sound`, `vibratePattern`, `speak`, `snooze`, `autoSilenceMinutes`, `dismiss`).
- A group (`sound`, `speak`, `snooze`, `dismiss`, `holidays`) replaces the stored group as a whole; the host merges a
  partial script group with the snapshot before sending it.
- `hour` and `minute` come together (`second` defaults to 0). A patch with a time drops the stored `at` and keeps
  `date`. A patch with `at` drops the stored time and `date`; on a repeating alarm the same patch must set `repeat` to
  null, otherwise `INVALID_OPTIONS` (derived decision T50).
- A null `hour`, `minute`, `second`, `date`, `at`, `enabled` or `vibrate`, or an empty patch, is `INVALID_OPTIONS`.
- `vibrate` false without `vibratePattern` drops the stored pattern; the host sends `vibratePattern` null with every
  Boolean `vibrate` of a script patch.
- The answer is the snapshot after the change (derived decision T29).

### Ringtones

A script ringtone file never crosses Binder as a path (T15). The host opens the file read-only and calls
`importRingtone`; the plugin copies it into its own storage and answers a ringtone whose `uri` is then used as
`sound.source`. A file above 20 MiB is `LIMIT_EXCEEDED` (the host checks the size before the call too, derived decision
T72); a file that is missing, empty, cannot be read or has no decodable audio track is `IO_FAILED`; a 501st imported
file is `LIMIT_EXCEEDED`. The title is the last segment of `displayName` without its extension, at most 100 characters
(`ringtone` when empty). Importing identical content again answers the stored ringtone with its first title.
`mimeType` is only a hint. The alarm keeps ringing after the original file is deleted. `listRingtones` lists the system alarm ringtones (`source` `system`, one of them `default`) and the imported
ones (`source` `imported`).

## Results

An alarm snapshot carries `id` plus the alarm option keys and the read-only keys `source` and `updatedBy` (`user`,
`script`, `tool`, `intent`, T18), `createdAt`, `updatedAt`, `repeatText` (readable recurrence), `nextTrigger` (the next
time the alarm sounds: the end of a running snooze, otherwise the next instance with holidays, skips and exclusions
applied; absent when disabled or when it will not ring again), `skipping` (the next instance is skipped; false while
disabled) and `hasBindings` (the host sets it from its own bindings).

| Snapshot | Keys |
| --- | --- |
| Occurrence | `alarmId`, `label`, `at` |
| Ringing | `id`, `kind` (`alarm`, `timer`), `label`, `since`, `snoozed`, `snoozeCount`, `challenge` |
| Timer | `id`, the timer options, `durationMillis`, `remainingMillis`, `state` (`running`, `paused`, `ringing`), `endsAt` |
| Stopwatch | `state` (`idle`, `running`, `paused`), `elapsedMillis`, `laps` (each `index` from 1, `lapMillis`, `totalMillis`) |
| Ringtone | `uri`, `title`, `source`, `default` |
| Holiday region | `code`, `name`, `firstYear`, `lastYear`, `hasMakeupWorkdays` |
| Holiday entry | `date`, `name`, `type` (`holiday`, `workday`) |
| Holiday info | `version`, `source`, `updatedAt` |

Alarm ids start with `a_` and timer ids with `t_` (D24); they survive backup and restore.

## Events

| Event | When | Fields besides the common ones |
| --- | --- | --- |
| `beforeRing` | `leadSeconds` before the alarm rings (feature `beforeRing`) | `deadline` |
| `ring` | ringing starts, including after a snooze | `snoozeCount`, `challenge` (plugin 1.3.0: the challenge of the alarm, absent without one) |
| `snooze` | snoozed | `by`, `minutes`, `snoozeCount` |
| `dismiss` | dismissed, or the alarm was removed or disabled while ringing, waiting or snoozed (`by` follows the source of that change; a clock intent counts as `user`, derived decision T66) | `by` (`user`, `script`, `tool`, `challenge`), `challenge` (the challenge in effect, see "Dismiss challenges") |
| `silence` | nobody reacted for `autoSilenceMinutes` | `ringMillis` |
| `miss` | the trigger time passed beyond the 5 minute catch-up window | `reason` (`off`, `late`) |
| `skip` | this instance does not ring | `reason` (`skipNext`, `holiday`, `script`), `detail` for `script` |
| `change` | an alarm was added, updated or removed by a call, a plugin screen, a tool or a clock intent; a call that changes nothing and the plugin retiring a one-shot alarm after its round send none (derived decisions T57, T73) | `action` (`add`, `update`, `remove`), `source`; a `remove` carries the label the alarm had |

Common fields: `type`, `kind`, `alarmId` (the timer id for timer events), `label`, `scheduledAt` (when the instance
was due, the end time for a timer; absent on `change`), `firedAt` and `occurrence`. Timers send `ring`, `snooze`,
`dismiss` and `silence` with `kind` `timer`. The event key `scriptSkipped` is reserved: events do not carry it (derived
decision T76, see "When the host cannot answer").

### Occurrence and dedup

`occurrence` is an opaque string of at most 128 characters chosen by the plugin; it names one ringing round:

- `beforeRing`, `skip`, `miss` and the first `ring` of a scheduled instance share one value.
- A `ring` after a snooze starts a new round with a new value; `snooze`, `dismiss` and `silence` carry the value of the
  round they end.
- A `change` event carries a value of its own.
- A `ring` after a snooze has `scheduledAt` set to the snooze end. After a plugin process restart a sounding round
  sends `ring` again with the same `occurrence`.
- `miss` is sent at most once per alarm per catch-up pass, `reason` `off` after a reboot and `late` otherwise; a snooze
  whose end passed beyond the catch-up window ends without an event (derived decisions T57, T59, T67).

The host starts each bound script at most once per (`occurrence`, event type, script path), so a broadcast the plugin
sends twice (for example after its process restarted) starts nothing new, while a ring after a snooze starts the bound
scripts again. The host remembers the last 512 keys of this process; a key is remembered only when its script is
started, so a script that was missing, or a broadcast that arrived before the first unlock, does not block a later
start.

## Bindings and the trigger broadcast

### Binding hints

The bindings (alarm id -> absolute script path, event set, `leadSeconds`) live in the host (D20, T12), at most 5 per
alarm. The plugin only receives the hint table through `setBindingHints`: one row per alarm with at least one binding,
with the union of the bound events and the smallest `beforeRing` lead (`BindingHint`). The plugin keeps one table per
host package (the first sorted package name of the calling uid) and the call replaces that table whole; an empty table
deletes it. A malformed row (unknown key or event, duplicate alarm, `leadSeconds` without `beforeRing` or outside
15 - 300) fails the whole call with `INVALID_OPTIONS` and keeps the old table; more than 1000 rows is `LIMIT_EXCEEDED`.
`unknownIds` lists every row id that is not a known alarm, timer ids and malformed ids included (derived decision
T71); from plugin 1.1.0 the ids of existing timers stay out of it (see "Timers and the stopwatch"). Every change of the host's table raises its revision; the host sends the table after every bind and unbind,
after a binding is dropped, and inside the first call (on the same binding, before the call itself) whose plugin Binder
or table revision differs from the last successful send, so a failed send is retried by the next call and a restarted
or newly bound plugin gets the table again. Rows whose alarm the plugin does not know come back in `unknownIds`; the
host drops their bindings and sends the shorter table once more, except for an alarm that this host removed and whose
bindings still wait for the `remove` event (see "`ALARM_TRIGGER`", step 4). A bind of such an alarm answers `NOT_FOUND`
and keeps no binding; any other failure of the bind's send restores the previous row. `leadSeconds` is only accepted together
with the `beforeRing` event (`INVALID_OPTIONS` otherwise, derived decision T32). The plugin stores the table, sends trigger broadcasts only for hinted alarms and events, and schedules
`beforeRing` wake-ups with the hinted lead. Hints are not shown to plugin tools (T17).

The plugin always sends a trigger broadcast for a `change` event with action `remove` of a hinted alarm (before
`removeAlarm` answers when a host removes it) and then forgets the alarm's rows. The host deletes the bindings when it
handles that broadcast, and 10 seconds after its own `removeAlarm` at the latest, so bindings never outlive their
alarm.

### `ALARM_TRIGGER`

The plugin sends an explicit ordered broadcast to the host package (`sendOrderedBroadcast` with receiver permission
`org.autojs.permission.PLUGIN`). The host declares `AlarmTriggerReceiver` in its Manifest only, exported and protected
by the same signature permission; no dynamic receiver ever registers the action (T11, as `MailTriggerReceiver`).

| Extra | Type | Meaning |
| --- | --- | --- |
| `contractVersion` | Int | 1; the host ignores other versions |
| `request` | String | `event` (default), `unbind`, or `scriptStatus` (plugin 1.3.0, see "Dismiss challenges") |
| `eventJson` | String | the event as JSON (`AlarmEvent.toJson`), at most 16 KiB; `event` only |
| `occurrence` | String | the event's `occurrence`, repeated for a cheap duplicate check; the polled round for `scriptStatus` |
| `alarmId` | String | the alarm whose bindings the user removed on the plugin's screen for `unbind`; the polled alarm for `scriptStatus` |

The host answers through the ordered broadcast result: result code `Activity.RESULT_OK` and the result extras
`launched`, `duplicates`, `missing`, `removed` (Int) and `scriptSkipped` (String, `locked` when the host could not run
scripts at all) (derived decision T28). The host finishes the broadcast within the receiver's time budget; scripts
start asynchronously.

Host behavior for request `event`:

1. Parse `eventJson`; a malformed or oversized document is ignored (no result).
2. If the user has not unlocked the device since boot (`UserManager.isUserUnlocked` false), no script starts and no
   binding changes; the answer carries `scriptSkipped` `locked`. Scripts are not started later; the bindings of an
   alarm removed meanwhile are dropped through `unknownIds` at the next hint send.
3. Otherwise every binding of the alarm whose event set contains the event type is checked: a key already seen counts
   as a duplicate, a script file that no longer exists is skipped and logged (`missing`), every other script starts with
   the event's value tree as `engines.myEngine().execArgv.alarm`.
4. A `change` event with action `remove`, or a timer's `dismiss` / `silence` (the timer is deleted once it closes,
   derived decision T132), then deletes the bindings of that alarm or timer (`removed`), so the scripts bound to that
   event still see it; the host then sends the new hint table. This holds for every source, a removal through this
   host's own `removeAlarm` or `controlTimer` `cancel` included (decision Q14 (b) of the plugin roadmap): after `removed`
   true the host keeps the bindings for this broadcast instead of deleting them on the answer. Meanwhile a hint send
   that reports the alarm in `unknownIds` does not drop them, and `alarms.bindings` no longer lists them. If the
   broadcast has not been handled 10 seconds after the removal (the plugin process was killed, the broadcast was not
   delivered), the host deletes the bindings itself and sends the new hint table; whichever of the two comes second
   finds no binding, so a late broadcast starts nothing and removes nothing.

Request `unbind` deletes every binding of `alarmId` and answers `removed`; the host then sends the new hint table.

Request `scriptStatus` answers the plugin's poll of a `script` dismiss challenge, see "Dismiss challenges". A host
without it (6.8.0 and the 6.8.1 builds before roadmap P9.2) logs an unknown request and leaves the result code
unchanged.

### When the host cannot answer

- The host receiver is not direct-boot aware, so before the first unlock the broadcast is not delivered. The plugin
  sees no result (result code unchanged) and logs the reason under `ChimeTrigger`: `locked` while its own
  `UserManager` reports the user locked, `unavailable` otherwise (host not installed, force-stopped, disabled or too
  old). Events are not delayed for the answer and do not carry the reason (derived decision T76).
- In every case the alarm rings normally; a `beforeRing` without a decision by its `deadline` rings as configured.
- The plugin neither retries nor queues a broadcast. An event whose JSON exceeds 16 KiB is not broadcast (logged under
  `ChimeTrigger`). Live listeners get every event independently of the broadcast.

## Live listeners

When the first script of the host process calls `alarms.on`, the host registers one `IAlarmEventCallback` for the
union of the listened events (T13); further listeners only change the event set (the plugin replaces it on a repeated
registration). When the last listener leaves (the script stops listening or exits), the host unregisters the callback
and releases its dedicated binding. If the plugin process dies while listeners remain, the host registers again after
1, 5 and 30 seconds and after the next successful call of any method. The first listener's registration completes
before `alarms.on` returns, so the degraded codes reach the script. The plugin holds at most 8 callbacks, drops dead ones through `linkToDeath`, and never
assumes a single host process.

Live delivery and the trigger broadcast are independent: a running script sees the event through its listener, a
bound script is started by the broadcast, and a script that is both bound and listening sees both.

## `beforeRing` (feature `beforeRing`)

The plugin wakes `leadSeconds` (15 - 300, default 60) before `scheduledAt` and sends `beforeRing` with `deadline`
(default `scheduledAt - 5 s`) to live listeners and, for hinted alarms, through the trigger broadcast. Scripts answer
through `decideBeforeRing`:

- `decision` `skip` with an optional `reason` (at most 100 characters): any skip wins; the instance does not ring and a
  `skip` event with `reason` `script` follows.
- `decision` `ring` with optional `overrides` limited to `label`, `sound`, `speak`, `vibrate` and `vibratePattern`;
  several overrides merge in arrival order and apply to this instance only.
- Decisions after the deadline, for an unknown `occurrence`, or for an instance already decided by a skip are ignored.
- No decision by the deadline, an unavailable host, a locked device or a failing script all ring as configured.
- An instance filtered out by holidays sends no `beforeRing`, only `skip` with `reason` `holiday`.

Host side (script API `AlarmEvent.skip` / `ring`, roadmap P8.4, derived decisions T207 - T209):

- A `beforeRing` event object, from a listener or from `alarms.currentEvent()` of a bound script, carries the
  non-enumerable methods `skip(reason?)` and `ring(overrides?)`; `execArgv.alarm` stays plain JSON and other events stay
  plain objects. The host checks the arguments first: `reason` is trimmed, at most 100 characters (`LIMIT_EXCEEDED`
  above, a blank reason sends none); `overrides` take `label`, `sound`, `vibrate` and `speak` as the timer options do
  (unknown keys `INVALID_OPTIONS`), and a local sound file is imported first.
- Each script runtime sends only its first decision for an occurrence; later calls answer false without a transaction.
  The deadline is the event's `deadline`, else `scheduledAt - 5 s`; at or after it the host sends nothing and answers
  false. The call timeout is the plain 15 s cut to the time left (measured again after the sound import); a `TIMEOUT`
  at or after the deadline answers false, any other failure throws an `AlarmError` and leaves the occurrence open for
  another try.
- `true` only means the plugin took the call: the answer carries no outcome, so the decision may still be ignored (for
  example after another script's skip). The host neither stops a bound script at the deadline nor decides for a script
  that fails or never answers: the alarm then rings as configured.

## Holidays (feature `holidays`)

The script API is `alarms.holidays` (roadmap P8.5, appendix A section 7) and the `holidays` alarm option; every call
asks for the feature first (T133). Host-side rules (derived decisions T200 - T206):

- Regions: an ISO 3166-1 alpha-2 code, upper-cased, optionally followed by `-` and a subdivision code of the holiday
  data, which the host keeps as written (`US-CA`, `AU-NSW Western`, `BE-Flemish`): subdivision codes come from the
  upstream data unchanged, so the host only checks their shape (1 - 64 characters, no control characters, no
  surrounding spaces) and the plugin answers an unknown region. An omitted region uses the plugin's default region.
- `isHoliday` / `isWorkday` send `checkDate` with a `YYYY-MM-DD` date: omitted means today in the device zone, a Date
  or a timestamp gives its local date in the device zone; they answer the boolean only. `list(region, year)` sends
  `listHolidays` (year 1 - 9999, the plugin answers the years it has).
- `regions()` maps `firstYear` / `lastYear` to `years: [first, last]`; other keys of regions, entries and the info
  (for example `estimatedFrom`) pass through to scripts unchanged.
- `info()` answers the data info or null; `refresh()` blocks for up to 120 s, `refreshAsync()` answers a Promise
  (argument errors reject it as well) and stopping the script cancels the refresh.
- How accurate holidays and makeup workdays are depends entirely on the upstream data (D17); years from a region's
  `estimatedFrom` on are computed from the rules and may lack announced changes (Q47 (a)).

## Dismiss challenges (feature `challenges`)

Plugin 1.3.0 declares the feature `challenges` (roadmap P9, appendix A section 8, protocol draft of chime-p9-plugin and
chime-p9-host, derived decisions T310 - T314 of the host side).

Options and the feature gate:

- Scripts write `dismiss: { challenge, math: { difficulty, count }, shake: { count }, type: { text }, script: { fallback },
  allowSnooze }`; the host sends the flat `dismiss` Bundle of "Alarm options" and reads it back in the nested form.
  Every group is accepted whatever `challenge` is (T310); a patch merges over the stored groups, `null` removes one.
- The plugin applies the defaults: `challenge` `none`, `math` difficulty 2 with 3 problems, `shake` 30 shakes, `type`
  without `text` a random sentence of the plugin's list in its display language, `script.fallback` `none`,
  `allowSnooze` true. With a challenge, an omitted `autoSilenceMinutes` is the larger of the settings default and 30;
  an explicit value stays 1 - 60.
- A peer without the feature refuses every non-null `dismiss` (`{ challenge: 'none' }` and `{}` included) with
  `PLUGIN_INCOMPATIBLE`, the message ending in "update 3-Chime Alarm to 1.3.0 or later"; `dismiss: null` (clearing)
  and calls without the key are not affected (T311, as `holidays` under T133).
- Plugin tools take `dismiss` without `script` (T17): `challenge` `script` from a tool is `INVALID_OPTIONS`.

Events and `ringing()`:

- `challenge` means the challenge in effect: the alarm's challenge, or after a `script` challenge fell back, the
  fallback (`math`, `shake`, `type`; a fallback to `none` means no challenge). Without a challenge the key is absent.
  `ring` carries the alarm's challenge at the start of the round; `snooze` and `silence` carry none.
- `dismiss` `by` and `challenge`: no challenge, from a plugin screen, the notification or a clock intent: `user`,
  absent. A finished `math` / `shake` / `type` (also after a fallback): `challenge`, the finished challenge.
  `alarms.dismiss(id)` (allowed under any challenge): `script`, the challenge in effect (`script` while waiting).
  `alarm_dismiss`: `tool`, the challenge in effect. The emergency exit: `user`, the challenge in effect.
- `Ringing.challenge` is the challenge in effect of the sounding round, the alarm's challenge for waiting and snoozed
  rounds, null without one. The host passes these values through without a feature check.
- Under a challenge the notification's dismiss action and the clock intent `DISMISS_ALARM` open the challenge screen
  instead of dismissing. With `allowSnooze` false the screen, the notification and `SNOOZE_ALARM` cannot snooze; the
  script and tool `snooze` still can. A ring after a snooze is a new round and starts the challenge again.

Safety exits (every challenge, the `script` wait included): auto silence (default 30 minutes under a challenge, at most
60, the challenge screen shows the time left) and the emergency exit (5 presses of a volume key within 4 seconds while
the ringing screen is in front, lock screen included; a switch on the plugin's settings page, on by default; while a
challenge is in effect the volume keys only count and do not change the volume).

### The `script` challenge

The alarm is dismissed when a script calls `alarms.dismiss(id)`: a script bound to the alarm's `ring` event, or a live
listener of `ring`, or any other script. The plugin falls back to `script.fallback` for the rest of the round when it
can tell that no script will do so; the fallback takes effect on the ringing screen at once and `ring` is not sent
again. While a live callback listens to `ring`, the plugin keeps waiting instead of falling back for `unavailable`,
`launchFailed` or `ended`, and checks again when the last one leaves. Reasons (plugin log `script challenge
<occurrence> fell back to <fallback>: <reason>`, not part of any event):

| Reason | When |
| --- | --- |
| `locked` | the device has not been unlocked since boot (the plugin's own check, or a host answer `scriptSkipped` `locked`) |
| `noScript` | the hint table names no host for this `ring` and no live callback listens to `ring`, or the last live `ring` listener left while the round only waited for listeners, or the hosts answered all zeros (stale hints) |
| `unavailable` | no host answers the `ring` broadcast or a later poll (not installed, disabled, force-stopped, or an old host that ignores `scriptStatus`, which falls back about 5 seconds after the ring) |
| `launchFailed` | the hosts started nothing: the `ring` answer has `launched + duplicates` 0 with `missing` above 0, or a poll finds no running script and none started |
| `ended` | every bound script that started has ended (stopped included) and the alarm still rings |

Poll: while a round of a `script` challenge sounds, the plugin sends every 5 seconds an ordered broadcast like the
trigger broadcast (same action, permission, explicit package, foreground flag, initial code `RESULT_CANCELED`) to each
host whose `ring` answer had `launched + duplicates` above 0, with the extras `contractVersion` 1, `request`
`scriptStatus`, `occurrence` and `alarmId`. The request value and the answer keys are literals, not contract constants
(T25, T178). The host answers with result code `RESULT_OK` and:

| Result extra | Type | Meaning |
| --- | --- | --- |
| `tracked` | Boolean | the host has a round for this `occurrence` and `alarmId` |
| `running` | Int | starts of the round handed to the main thread and not yet tried, plus started scripts that have not ended |
| `started` | Int | scripts of the round that started, ended ones included |
| `failed` | Int | starts that failed on the main thread, plus the `missing` scripts of the round's `ring` answers |

The plugin sums the answering hosts (a host that does not answer is left out; none answering is `unavailable`): a
`running` sum of the `tracked` hosts above 0 keeps polling; otherwise the round falls back with `launchFailed` when
every answering host is `tracked` and nothing started, else `ended` (a `tracked` false host lost its scripts with its
process). Polling stops when the round ends (dismiss,
snooze, auto silence) or has fallen back.

Host side (`AlarmScriptChallengeTracker`, roadmap P9.2, derived decisions T312 - T314):

- Only a `ring` whose `challenge` is `script` opens a round, keyed by `occurrence`; later `ring` broadcasts of the same
  occurrence (resent after a plugin process restart) add to it. Nothing is opened before the first unlock. The 64 most
  recent rounds are kept; a round of another alarm than the polled `alarmId` answers as unknown (`tracked` false and
  zeros).
- A start is counted before it is posted to the main thread; a start fails when the launch preparation or
  `Scripts.executeLaunch` returns null or throws. A script ends when the one process-wide execution listener (registered
  with the first such round) hears `onSuccess` or `onException`; only execution ids are kept. The host does not watch
  for `alarms.dismiss(id)`: the plugin stops polling a dismissed round.
- The answer reads memory only and is given in `onReceive`; a host process that died with its scripts answers
  `tracked` false from the new process, and auto silence covers a host that cannot be started at all.

## Timers and the stopwatch

Features `timers` and `stopwatch` (plugin 1.1.0, roadmap P7, appendix A section 6); the script API is `alarms.timers`
and `alarms.stopwatch`, with the `Timer` snapshot object.

- Feature gate: the host asks for the feature on every timer and stopwatch call, and on `bind` of a timer id. A plugin
  that does not offer it fails with `PLUGIN_INCOMPATIBLE`; the message names the feature, the features the plugin
  offers and the release to update to (`update 3-Chime Alarm to 1.1.0 or later`; `holidays` / `beforeRing` name 1.2.0,
  `challenges` 1.3.0), and the script hint points at the install wizard (derived decision T133). A missing or disabled
  plugin stays `PLUGIN_UNAVAILABLE` / `PLUGIN_DISABLED`.
- Durations (T130): the host takes integral milliseconds or a string of whole hours, minutes and seconds, each unit at
  most once and in this order (`"25m"`, `"1h30m"`, `"90s"`, `"1h 30m 15s"`, case-insensitive), and sends
  `durationMillis` / `millis` as a long. `startTimer` needs 1 s - 100 h. The `addTime` amount may be negative; the host
  accepts -(100 h - 1 s) to 100 h, the only amounts that can leave the remaining time within 1 s - 100 h, and the plugin
  answers `INVALID_OPTIONS` when the result would not. Fractions, bare digits and other units are `INVALID_OPTIONS`.
- Timer options: `label`, `sound`, `vibrate` (with `vibratePattern` on the wire), `speak` and `autoSilenceMinutes`, with
  the ranges of the alarm options; any other key is `INVALID_OPTIONS` on the host. A local ringtone file goes through
  `importRingtone` first, and the host checks the `timers` feature before it imports, so a 1.0.x plugin imports nothing
  (T135).
- Snapshot (T134): the script sees `id`, `label`, `durationMillis`, `remainingMillis`, `state`, `endsAt` (the end
  time while running), `sound`, `vibrate` (the pattern when there is one, otherwise the boolean), `speak` and
  `autoSilenceMinutes`; keys the host does not know pass through. The stopwatch answers `{ state, elapsedMillis, laps }`
  and `lap` the new lap `{ index, lapMillis, totalMillis }`. `alarms.capabilities().limits` adds `minTimerMillis`,
  `maxTimerMillis` and `maxStopwatchLaps`.
- A timer is deleted once it closes (appendix A section 6): after its `dismiss` or `silence`, or after `cancel`, the
  id is unknown.
- Bindings (T131, T132): a timer id binds only `ring`, `snooze`, `dismiss` and `silence` (others are `INVALID_OPTIONS`,
  so `leadSeconds` never applies). When the host handles a timer's `dismiss` or `silence` trigger broadcast it starts
  the bound scripts first and then drops the timer's bindings, as for an alarm's `change` / `remove`. After `cancel`
  answers `removed` the bindings wait for a closing event at most 10 s, as for a removed alarm (see "`ALARM_TRIGGER`",
  step 4); a cancel that sends no event leaves them to that fallback.
- Hint rows of timers: from 1.1.0 the plugin keeps the hint rows of timers that exist and leaves them out of
  `unknownIds` (T71 lists every timer id, which made the host drop the bindings of a 1.0.x plugin's timers at once;
  such a plugin has no timers, so nothing is lost). The plugin sends the trigger broadcast for hinted timers and events
  like for alarms and forgets a timer's row once the timer is deleted.

## Limits

| Item | Limit |
| --- | --- |
| Alarms | 300, of which 200 enabled |
| Timers | 20 running at once |
| Stopwatch laps | 100 |
| Bindings per alarm | 5 |
| `label` / `tag` / `speak.text` | 100 / 100 / 500 characters |
| Ringtone file | 20 MiB |
| `preview` / `upcoming` entries | 366 / 100 (defaults 10 / 1) |
| `exclude` dates / `vibratePattern` entries | 366 / 64 |
| `autoSilenceMinutes` | 1 - 60 (default 10, 30 with a challenge) |
| Snooze | `minutes` 1 - 60 (default 10), `max` up to 10 (default 3) |
| `sound.rampSeconds` / `sound.volume` | 0 - 300 / 0 - 1 |
| `beforeRing` lead / deadline margin | 15 - 300 s (default 60) / 5 s |
| Timer duration | 1 s - 100 h |
| Missed alarm catch-up window | 5 minutes |
| Math challenge | difficulty 1 - 3 (default 2), 1 - 20 problems (default 3) |
| Shake challenge / type challenge | 1 - 300 shakes (default 30) / 200 characters |
| `occurrence` / event JSON / error message | 128 characters / 16 KiB / 1024 bytes |
| Imported ringtones (and ringtones listed) / event callbacks | 500 / 8 |
| Binding hint rows per host | 1000 |

All values are in `AlarmLimits`; both sides check them and the plugin's answer is authoritative.

## Error codes

| Code | Raised by | Meaning |
| --- | --- | --- |
| `PLUGIN_UNAVAILABLE` / `PLUGIN_DISABLED` / `PLUGIN_INCOMPATIBLE` | host | degraded states, see "Discovery and binding" |
| `PERMISSION_REQUIRED` | plugin | `addAlarm`, `updateAlarm` or `setAlarmEnabled` would leave an alarm enabled while the exact alarm permission is missing (Android 12 - 12L, derived decisions T60, T69). Missing notification or full-screen permission fails no call and the alarm still rings; `getCapabilities` reports all three under `alarmPermissions`. The script hint opens `alarms.openPlugin('permissions')` |
| `INVALID_OPTIONS` | host, plugin | an option is unknown, mistyped, missing, outside its value range or below a minimum count; the message names the key |
| `INVALID_RULE` | host, plugin | the recurrence rule is malformed or uses an unsupported part |
| `NOT_FOUND` | plugin, host | no alarm, timer, ringtone or operation has the id; the host also for a bind to an alarm the plugin does not know |
| `LIMIT_EXCEEDED` | host, plugin | a length, size or count ceiling of the limits table would be exceeded (text lengths, list entries, `count` above its maximum, ringtone size, stored or enabled alarms, imported ringtones, bindings, hint rows, event callbacks), or a request or answer is too large for Binder |
| `NO_HANDLER` | host | no application handles a system clock intent (`alarms.system` only) |
| `UNSUPPORTED` | host, plugin | the plugin build does not implement the feature, the plugin has no screens (`openPlugin`), the request carries another `contractVersion`, or the API level is too low (`alarms.system`) |
| `IO_FAILED` | host, plugin | a ringtone file cannot be found, opened, read or decoded, or the plugin cannot save its data |
| `HOLIDAY_DATA_MISSING` | plugin | the region has no holiday data |
| `TIMEOUT` / `SESSION_CLOSED` | host | call timeout, binder death or cancelled operation |
| `INTERNAL` | host, plugin | anything else |

## Status

- Contract version 1, plugin 3-Chime Alarm 1.0.0 - 1.3.0 (roadmap P1.1).
- Checked against both implementations in roadmap P2.7. The plugin's list screen (roadmap P3) brings the `unbind`
  request and the `OPEN` activity; until then `alarms.openPlugin` and the `PERMISSION_REQUIRED` hint answer
  `UNSUPPORTED`.
- `AlarmPluginIds.REQUIRED_HOST_VERSION_CODE` is the first host build with the contract, the host client and the
  trigger receiver (roadmap P1.3 temporary value); roadmap P6.4 replaces it with the build that carries every host
  change of the plugin. The temporary value is 6641: host `VERSION_BUILD` was 6640 when the P1.1 - P1.3 commits
  landed, and 6640 is also the baseline build without them, so the first build that can carry them is 6641.
- Host registration (roadmap P1.3): both discovery tables of `InstalledPluginRepository`, the engine map of the Plugin
  Center, the install wizard (tools), the manifest queries of the package, the ALARM service and the system clock
  intents of `alarms.system`, and the `AlarmTriggerReceiver` entry behind `org.autojs.permission.PLUGIN`.
- The release AAR (`plugin-api/alarm-api/build/outputs/aar/alarm-api-release.aar`) is copied to the plugin's
  `libs/alarm-api.aar` and locked in `locks/host-api-aars.lock` (roadmap P2).
- Dismiss challenges (roadmap P9): the host parts (the `dismiss` option and its feature gate, `Ringing.challenge`, the
  `scriptStatus` answer of `AlarmScriptChallengeTracker`) are in host 6.8.1; the `ring` event carries `challenge` from
  plugin 1.3.0. Older hosts never answer `scriptStatus`, so a `script` challenge there falls back as `unavailable`.
