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
`AlarmTriggerReceiver`, `AlarmTriggerDispatcher`).

## Discovery and binding

| Item | Value |
| --- | --- |
| Capability service | action `org.autojs.plugin.ALARM`, category `alarm` |
| Info service | action `org.autojs.plugin.INFO`, category `three-chime-alarm` |
| Permission | `org.autojs.permission.PLUGIN` (signature) on every exported entry except the `OPEN` activity |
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
(`AlarmPluginHost.requireFeature`), and refuses an alarm option of a missing feature (`holidays`, `dismiss`) the same
way. `getInfo` and `getCapabilities` need no feature. A plugin that receives a call of a feature it does not implement
answers `UNSUPPORTED`.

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
- Every request and answer carries `contractVersion` (Int, 1). `AlarmBundles.of` stamps it.
- A Bundle answer reports failure with `errorCode` (one of the error codes below) and `errorMessage` (at most 1024 UTF-8
  bytes, `AlarmBundles.error`); a successful answer has no `errorCode`. `refreshHolidays` throws
  `IllegalArgumentException` or `IllegalStateException` whose message is `AlarmErrorCodes.encode(code, detail)`
  (`CODE: detail`). An unknown code, a null answer or any other exception is reported to scripts as `INTERNAL`.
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
| `hour`, `minute`, `second` | Int | wall-clock time; exclusive with `at` |
| `date` | String `YYYY-MM-DD` | date of a one-shot alarm, or the first date of a recurrence |
| `at` | Long | absolute epoch milliseconds of a one-shot alarm |
| `repeat` | String | normalized RRULE without the `RRULE:` prefix; absent means one-shot |
| `exclude` | String array | excluded dates `YYYY-MM-DD` (at most 366) |
| `timeZone` | String | IANA zone id; absent follows the device |
| `holidays` | Bundle | `region` (optional, ISO 3166-1 code with optional subdivision) and `mode` (`skip`, `only`, `workdays`); feature `holidays` |
| `label` | String | at most 100 characters |
| `enabled` | Boolean | default true |
| `tag` | String | free grouping text, at most 100 characters |
| `sound` | Bundle | `source` (`default`, `silent` or a ringtone uri), `volume` (Double 0 - 1), `rampSeconds` (Int 0 - 300) |
| `vibrate` | Boolean | vibrate with the default pattern |
| `vibratePattern` | long[] | custom pattern (wait, vibrate, ...), at most 64 entries; implies `vibrate` |
| `speak` | Bundle | `text` (at most 500 characters), `engine`, `language`, `rate`, `pitch`, `mode` (`before`, `after`, `interleave`, `only`), `repeatInterval` (seconds) |
| `snooze` | Bundle | `enabled` (false is the script's `snooze: false`), `minutes` (1 - 60, default 10), `max` (default 3) |
| `autoSilenceMinutes` | Int | 1 - 60, default 10 (30 with a challenge) |
| `dismiss` | Bundle | `challenge` (`none`, `math`, `shake`, `type`, `script`), `mathDifficulty` (1 - 3), `mathCount`, `shakeCount`, `typeText`, `scriptFallback`, `allowSnooze`; feature `challenges` |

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
| `dismiss` / `snooze` | optional `id` (absent: every ringing one); `snooze` optional `minutes` | `handled` |
| `listRingtones` | none | `ringtones` |
| `importRingtone` | descriptor, `displayName`, optional `mimeType` | `ringtone` |
| `registerEventCallback` | callback, optional `events` | empty answer |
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

The filter Bundle has `sources` (String array), `tag`, `enabled` and `label` (exact match). A RegExp label filter of
the script is applied by the host on the answer. The timer options are `label`, `sound`, `vibrate`, `vibratePattern`,
`speak` and `autoSilenceMinutes`.

### Patch semantics (`updateAlarm`)

- A key that is absent keeps the stored value.
- A key present with a null value clears the option back to the plugin default (`label`, `tag`, `repeat`, `exclude`,
  `timeZone`, `holidays`, `sound`, `vibratePattern`, `speak`, `snooze`, `autoSilenceMinutes`, `dismiss`).
- A group (`sound`, `speak`, `snooze`, `dismiss`, `holidays`) replaces the stored group as a whole; the host merges a
  partial script group with the snapshot before sending it.
- `at` and `hour` / `minute` replace each other: a patch with `at` drops the stored time, a patch with `hour` and
  `minute` drops the stored `at`.
- The answer is the snapshot after the change (derived decision T29).

### Ringtones

A script ringtone file never crosses Binder as a path (T15). The host opens the file read-only and calls
`importRingtone`; the plugin copies it into its own storage (at most 20 MiB, decodable audio, otherwise `IO_FAILED`) and
answers a ringtone whose `uri` is then used as `sound.source`. The alarm keeps ringing after the original file is
deleted. `listRingtones` lists the system alarm ringtones (`source` `system`, one of them `default`) and the imported
ones (`source` `imported`).

## Results

An alarm snapshot carries `id` plus the alarm option keys and the read-only keys `source` and `updatedBy` (`user`,
`script`, `tool`, `intent`, T18), `createdAt`, `updatedAt`, `repeatText` (readable recurrence), `nextTrigger` (absent
when the alarm will not ring again; holidays, skips and exclusions applied), `skipping` and `hasBindings`.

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
| `ring` | ringing starts, including after a snooze | `snoozeCount` |
| `snooze` | snoozed | `by`, `minutes`, `snoozeCount` |
| `dismiss` | dismissed | `by` (`user`, `script`, `tool`, `challenge`), `challenge` |
| `silence` | nobody reacted for `autoSilenceMinutes` | `ringMillis` |
| `miss` | the trigger time passed beyond the 5 minute catch-up window | `reason` (`off`, `late`) |
| `skip` | this instance does not ring | `reason` (`skipNext`, `holiday`, `script`), `detail` for `script` |
| `change` | an alarm was added, updated or removed, by any source | `action` (`add`, `update`, `remove`), `source` |

Common fields: `type`, `kind`, `alarmId` (the timer id for timer events), `label`, `scheduledAt` (when the instance
was due, the end time for a timer; absent on `change`), `firedAt`, `occurrence`, and `scriptSkipped` when bound scripts
could not run (`locked`, `unavailable`). Timers send `ring`, `snooze`, `dismiss` and `silence` with `kind` `timer`.

### Occurrence and dedup

`occurrence` is an opaque string of at most 128 characters chosen by the plugin; it names one ringing round:

- `beforeRing`, `skip`, `miss` and the first `ring` of a scheduled instance share one value.
- A `ring` after a snooze starts a new round with a new value; `snooze`, `dismiss` and `silence` carry the value of the
  round they end.
- A `change` event carries a value of its own.

The host starts each bound script at most once per (`occurrence`, event type, script path), so a broadcast the plugin
sends twice (for example after its process restarted) starts nothing new, while a ring after a snooze starts the bound
scripts again. The host remembers the last 512 keys of this process; a key is remembered only when its script is
started, so a script that was missing, or a broadcast that arrived before the first unlock, does not block a later
start.

## Bindings and the trigger broadcast

### Binding hints

The bindings (alarm id -> absolute script path, event set, `leadSeconds`) live in the host (D20, T12), at most 5 per
alarm. The plugin only receives the hint table through `setBindingHints`: one row per alarm with at least one binding,
with the union of the bound events and the smallest `beforeRing` lead (`BindingHint`). The call replaces the whole
table. Every change of the host's table raises its revision; the host sends the table after every bind and unbind,
after a binding is dropped, and inside the first call (on the same binding, before the call itself) whose plugin Binder
or table revision differs from the last successful send, so a failed send is retried by the next call and a restarted
or newly bound plugin gets the table again. Rows whose alarm the plugin does not know come back in `unknownIds`; the
host drops their bindings and sends the shorter table once more. A bind of such an alarm answers `NOT_FOUND` and keeps
no binding; any other failure of the bind's send restores the previous row. `leadSeconds` is only accepted together
with the `beforeRing` event (`INVALID_OPTIONS` otherwise, derived decision T32). The plugin stores the table, sends trigger broadcasts only for hinted alarms and events, and schedules
`beforeRing` wake-ups with the hinted lead. Hints are not shown to plugin tools (T17).

The plugin always sends a trigger broadcast for a `change` event with action `remove` of a hinted alarm, and the host
then deletes its bindings, so bindings never outlive their alarm.

### `ALARM_TRIGGER`

The plugin sends an explicit ordered broadcast to the host package (`sendOrderedBroadcast` with receiver permission
`org.autojs.permission.PLUGIN`). The host declares `AlarmTriggerReceiver` in its Manifest only, exported and protected
by the same signature permission; no dynamic receiver ever registers the action (T11, as `MailTriggerReceiver`).

| Extra | Type | Meaning |
| --- | --- | --- |
| `contractVersion` | Int | 1; the host ignores other versions |
| `request` | String | `event` (default) or `unbind` |
| `eventJson` | String | the event as JSON (`AlarmEvent.toJson`), at most 16 KiB; `event` only |
| `occurrence` | String | the event's `occurrence`, repeated for a cheap duplicate check |
| `alarmId` | String | the alarm whose bindings the user removed on the plugin's screen; `unbind` only |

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
4. A `change` event with action `remove` then deletes the bindings of that alarm (`removed`), so the scripts bound to
   `change` still see the removal; the host then sends the new hint table.

Request `unbind` deletes every binding of `alarmId` and answers `removed`; the host then sends the new hint table.

### When the host cannot answer

- The host receiver is not direct-boot aware, so before the first unlock the broadcast is not delivered. The plugin
  sees no result (result code unchanged) and records `scriptSkipped` itself: `locked` while its own `UserManager`
  reports the user locked, `unavailable` otherwise (host not installed, force-stopped, disabled or too old).
- In every case the alarm rings normally; a `beforeRing` without a decision by its `deadline` rings as configured.
- The plugin does not retry an unanswered broadcast; the event still reaches live listeners once the host binds again
  only if it happens later.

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
| Ringtones listed / event callbacks | 500 / 8 |

All values are in `AlarmLimits`; both sides check them and the plugin's answer is authoritative.

## Error codes

| Code | Raised by | Meaning |
| --- | --- | --- |
| `PLUGIN_UNAVAILABLE` / `PLUGIN_DISABLED` / `PLUGIN_INCOMPATIBLE` | host | degraded states, see "Discovery and binding" |
| `PERMISSION_REQUIRED` | plugin | the plugin lacks the exact alarm, notification or full-screen permission; the script hint opens `alarms.openPlugin('permissions')` |
| `INVALID_OPTIONS` | host, plugin | an option is unknown, mistyped or out of range; the message names the key |
| `INVALID_RULE` | host, plugin | the recurrence rule is malformed or uses an unsupported part |
| `NOT_FOUND` | plugin | no alarm, timer, ringtone or operation has the id |
| `LIMIT_EXCEEDED` | host, plugin | a ceiling above would be exceeded |
| `NO_HANDLER` | host | no application handles a system clock intent (`alarms.system` only) |
| `UNSUPPORTED` | host, plugin | the plugin build does not implement the feature, or the API level is too low (`alarms.system`) |
| `IO_FAILED` | plugin | a ringtone file cannot be read or decoded |
| `HOLIDAY_DATA_MISSING` | plugin | the region has no holiday data |
| `TIMEOUT` / `SESSION_CLOSED` / `INTERNAL` | host | call timeout, binder death or cancelled operation, anything else |

## Status

- Contract version 1, plugin 3-Chime Alarm 1.0.0 - 1.3.0 (roadmap P1.1).
- `AlarmPluginIds.REQUIRED_HOST_VERSION_CODE` is the first host build with the contract, the host client and the
  trigger receiver (roadmap P1.3 temporary value); roadmap P6.4 replaces it with the build that carries every host
  change of the plugin. The temporary value is 6641: host `VERSION_BUILD` was 6640 when the P1.1 - P1.3 commits
  landed, and 6640 is also the baseline build without them, so the first build that can carry them is 6641.
- Host registration (roadmap P1.3): both discovery tables of `InstalledPluginRepository`, the engine map of the Plugin
  Center, the install wizard (tools), the manifest queries of the package, the ALARM service and the system clock
  intents of `alarms.system`, and the `AlarmTriggerReceiver` entry behind `org.autojs.permission.PLUGIN`.
- The release AAR (`plugin-api/alarm-api/build/outputs/aar/alarm-api-release.aar`) is copied to the plugin's
  `libs/alarm-api.aar` and locked in `locks/host-api-aars.lock` (roadmap P2).
