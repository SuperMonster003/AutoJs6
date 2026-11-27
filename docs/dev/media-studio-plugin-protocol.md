# Media studio plugin protocol v1

## Purpose

The media studio plugin (`AutoJs6-Plugin-Three-Slate-Studio`, display name 3-Slate Studio) processes video and audio
for AutoJs6: trim, concatenation, speed, transforms, overlays, frames and GIF, audio extraction, transcoding, timeline
composition, subtitles and the audio operations. AutoJs6 offers it as the script modules `video` and `audio`
(`$video` / `$audio` are the same objects; plugin roadmap D6, D8).

Division of work (plugin roadmap D6, D8, D14, D26 - D28):

- The host records the screen and audio itself on the `core/record` kernel (see "Recording"); `video.record` and
  `audio.record` need no plugin. For processing, the host checks the script arguments, fills the default output path
  and forwards the request through `IMediaStudioPlugin.submit`. The host keeps no media processing code of its own.
- The plugin owns the task queue, the codecs, the output files (unfinished outputs are deleted on failure and on
  cancel), the MediaStore registration, its "all files access" permission and its processing foreground service.
- Requests and answers are `Bundle`s keyed by `MediaStudioRequestKeys` / `MediaStudioResultKeys` /
  `MediaStudioProgressKeys`. Media never travels inside a Bundle: both sides read and write files by absolute path.

The contract lives in the host module `plugin-api/media-studio-api` (package `org.autojs.plugin.mediastudio.api`); its
literals are frozen by `MediaStudioContractTest`, its transaction order by `MediaStudioAidlOrderTest`. The host client
is `core/plugin/mediastudio` in the app flavor (`MediaStudioPluginHost`, `MediaStudioRequests`, `MediaStudioOptionRules`,
`MediaStudioBundles`, `MediaStudioScriptCapabilities`); the script layer is `runtime/api/modules/mediastudio`, whose
shared part (the module shells, the recordings, `MediaStudioOutputPaths`, `MediaStudioErrorMapper`,
`MediaStudioRecordingOptions`, `MediaStudioScriptPolicy`) packaged apps also have, while the processing members live in
the app flavor (`Video`, `Audio`, `MediaStudioCalls`; docs/inrt-slim/ROADMAP.md P6.26, D55).

## Discovery and binding

| Item | Value |
| --- | --- |
| Capability service | action `org.autojs.plugin.MEDIA_STUDIO`, category `media-studio` (`ThreeSlateStudioService`) |
| Info service | action `org.autojs.plugin.INFO`, category `three-slate-studio` (`ThreeSlateStudioInfoService`) |
| Permission | `org.autojs.permission.PLUGIN` (signature) on the exported capability service |
| Identity | id `three-slate-studio`, engine `media-studio`, variant `default` |
| Package | `io.github.supermonster003.autojs6.plugin.three.slate.studio` |
| Binding flags | `BIND_AUTO_CREATE`, `BIND_INCLUDE_CAPABILITIES`, `BIND_IMPORTANT`, from API 34 `BIND_ALLOW_ACTIVITY_STARTS` (the same as the camera and speech hosts, roadmap D27) |
| Plugin Center | enabled by default; the install wizard lists it under "Tools" (`official("three.slate.studio")`, fallback title `Three Slate Studio`, roadmap D38, appendix D Q4) once the official index lists it |

Any package that answers the capability query with engine `media-studio` and variant `default` may be selected; the
Plugin Center lists the official package once, under its INFO identity, and probes it through the MEDIA_STUDIO service
(both discovery tables of `InstalledPluginRepository`, the engine map of `PluginCenterViewModel`). The host manifest
queries the package and the MEDIA_STUDIO intent with its category. Before binding, the host checks that the service is
exported, enabled, protected by the plugin permission and declares the action with the category.

`BIND_INCLUDE_CAPABILITIES` and `BIND_IMPORTANT` keep the plugin process at the host's priority while it encodes;
`BIND_ALLOW_ACTIVITY_STARTS` lets it open its storage permission screen while the host is visible. Short calls
(`getCapabilities`, `probe`, `cancel`, `listTasks`) use the pooled binding of `AidlPluginHost`; every submitted task holds
a dedicated binding lease and its own callback relay until it ends.

The host reports degraded states before any transaction:

| Code | When |
| --- | --- |
| `PLUGIN_UNAVAILABLE` | no installed package answers the capability query, or binding fails; the message is the host's localized missing plugin text for "3-Slate Studio" and the error carries the install guide tag |
| `PLUGIN_DISABLED` | packages answer, but none is both authorized and enabled in the Plugin Center |
| `PLUGIN_INCOMPATIBLE` | an enabled package answers, but its `requiresHostVersion` is above this host build, its engine or variant does not match, its `mediaStudioContractVersion` is not 2, its `requiresHostVersion` is below `MediaStudioPluginIds.REQUIRED_HOST_VERSION_CODE` (a plugin built for an older contract), it gives no plugin information, or an answer carries another `contractVersion` |

## Capabilities

`PluginInfo.capabilities` carries the advertised keys; `getCapabilities` answers the same keys plus the live state. The
host merges them, preferring the live answer per key (`MediaStudioPluginHost.capabilities`); a failed `getCapabilities`
leaves the advertised keys.

| Key | Type | Where | Meaning |
| --- | --- | --- | --- |
| `requiresHostVersion` | Long | both | at least `MediaStudioPluginIds.REQUIRED_HOST_VERSION_CODE` (see "Status") |
| `mediaStudioContractVersion` | Int | both | the contract version the plugin implements (2) |
| `mediaStudioOps` | String[] | both | the `MediaStudioOps` names the plugin implements |
| `mediaStudioVideoEncoders` / `mediaStudioAudioEncoders` | String[] | both | encoders of the device (`h264`, `h265` / `aac`, `flac`, `opus`, `pcm`) |
| `mediaStudioVideoOutputFormats` / `mediaStudioAudioOutputFormats` | String[] | both | containers (`mp4` / `m4a`, `wav`, `flac`, `ogg`; plugin 1.1.0 adds more) |
| `mediaStudioFrameFormats` / `mediaStudioSubtitleFormats` / `mediaStudioTransitions` | String[] | both | image formats of frames, subtitle formats `subtitlesParse` reads, transition types of `compose` |
| `mediaStudioMaxConcurrentEncodes` / `mediaStudioMaxTasksPerToken` | Int | both | the queue ceilings (defaults 2 and 4) |
| `mediaStudioStoragePermission` | Boolean | live | whether the plugin holds "all files access" right now |
| `mediaStudioLibraryState` / `mediaStudioLibraryVersion` | String | live | plugin 1.1.0: FFmpeg library state (`notInstalled`, `installing`, `installed`) and version |
| `mediaStudioWarnings` | String[] | live | plugin state warnings (a missing encoder, low storage, a background restriction) |

What the host does with them in version 2:

- Encoders: before submit, an operation that encodes (`concat`, `speed`, `transform`, `transcode`, `overlay`: `codec`
  h264 by default, h265 optional, appendix D Q7; `extractAudio` and the `audio` operations to m4a / flac / ogg, wav needs
  none) is refused with `UNSUPPORTED_FORMAT` when the advertised encoder lists lack the encoder. When the plugin
  advertises neither list, the plugin alone judges. An ogg output needs Android 10 (API 29) or later for the Ogg muxer;
  the host refuses it on older devices whatever the lists say.
- `mediaStudioOps`: shown by `video.version()` / `audio.version()` (`{packageName, versionName, versionCode,
  contractVersion, ops}`). The host does not gate on it; the plugin refuses an operation it does not implement yet with
  `INVALID_OPTIONS` (`NOT_IMPLEMENTED: <op>`).
- The other keys are kept for the Studio screens and later host releases; scripts do not see them in version 2.

## Binder interfaces

```java
interface IMediaStudioPlugin {
    PluginInfo getInfo();
    Bundle getCapabilities();
    int submit(in Bundle request, IMediaStudioCallback callback);
    boolean cancel(int taskId);
    Bundle probe(in Bundle request);
    Bundle listTasks(in Bundle query);
}

oneway interface IMediaStudioCallback {
    void onProgress(int taskId, in Bundle progress);
    void onComplete(int taskId, in Bundle result);
    void onError(int taskId, in Bundle error);
}
```

### Common rules

- Transaction codes follow the declaration order; later versions may only append methods to the end of an interface
  (`MediaStudioAidlOrderTest`). `getInfo` stays first, the generic plugin discovery reads it with transaction code 1.
- Every request carries `contractVersion` (Int, 2). Answers and callback Bundles may carry it as well; the host refuses
  an answer whose `contractVersion` it does not implement with `PLUGIN_INCOMPATIBLE`. The plugin accepts a request
  without the stamp as version 2.
- Version 2 (2026-11-07, plugin appendix D Q36 (b)) replaced version 1 before either side was published: the only
  difference is the answer of `subtitlesParse` (`cuesFile` instead of inline `cues`, see "Subtitles"). Neither side
  speaks version 1 any more; a plugin that declares it is `PLUGIN_INCOMPATIBLE`.
- Bundle answers are never null; the host reports a null answer as `INTERNAL_ERROR`. A failed `probe` or `listTasks`
  answers `errorCode` (one of `MediaStudioErrorCodes.ALL` except the host-only ones) and `errorMessage` (English, at
  most 4096 characters) and no result keys; the host cuts longer messages and reports an unknown code as
  `INTERNAL_ERROR` with the code kept in the message.
- `submit` is the only method that throws across Binder: a refused request throws with the message
  `MediaStudioErrorCodes.encode(code, detail)` (`CODE: detail`; `IllegalArgumentException` for `INVALID_OPTIONS`,
  `UNSUPPORTED_FORMAT` and `LIMIT_EXCEEDED`, `IllegalStateException` otherwise). The host decodes the code with
  `MediaStudioErrorCodes.decode`; an exception without a code maps by its type (see "Errors").
- Values: numbers may arrive as Long or Double (Rhino numbers are Double); integer options need an integral value; number
  arrays may arrive as long[] or double[] and both sides accept either (3-Slate Studio Q53 (a)); a null value counts as
  absent; unknown option keys are `INVALID_OPTIONS` on both sides (version 2 has no optional keys behind a feature).
  Readers ignore answer keys they do not know.
- The host never calls the plugin on its main thread; it calls from its IO dispatcher with the timeouts below. A late
  `submit` answer (after the timeout or after the caller was cancelled) is cancelled right away and its binding released.
- Callbacks are oneway: the calls of one callback object arrive in order, and the host does no slow work on the Binder
  thread of a callback. Each task has its own callback stub, which holds its receiver only through an `AtomicReference`
  emptied when the task ends (C30); later events are dropped.

### Per method

| Method | Host timeout | Input | Output | Errors |
| --- | --- | --- | --- | --- |
| `getInfo` | 10 s | - | identity, version and the advertised capabilities | - |
| `getCapabilities` | 10 s | - | the live capability keys | - |
| `submit` | 10 s (to accept; the task itself has no host timeout) | see "submit" | task id (> 0) | thrown: `INVALID_OPTIONS`, `LIMIT_EXCEEDED`, `UNSUPPORTED_FORMAT`, `STORAGE_PERMISSION_DENIED`, `IO_ERROR`, `TASK_LIMIT`, `LIBRARY_MISSING` (1.1.0) |
| `cancel` | 10 s | task id | true when a queued or running task was cancelled; false for an unknown or finished id | - |
| `probe` | 30 s | `op` (`probe` or `audioProbe`), `path` | the probe keys of `MediaStudioResultKeys` (`path`, `durationMillis`, `sizeBytes`, `mime`, `width`, `height`, `rotation`, `frameRate`, `bitRate`, `codec`, `videoCodec`, `audioCodec`, `sampleRate`, `channels`, `hasVideo`, `hasAudio`, `tracks`) | answered: `INVALID_OPTIONS`, `STORAGE_PERMISSION_DENIED`, `IO_ERROR`, `UNSUPPORTED_FORMAT` |
| `listTasks` | 10 s | `hostToken` | `tasks`: one Bundle per task in submit order (`taskId`, `op`, `state`, `percent`, `stage`, `output`, `origin`, `submittedAt`); the plugin keeps the last 16 finished tasks of each token | answered: `INVALID_OPTIONS` |

### submit

Request keys (`MediaStudioRequestKeys`):

| Key | Type | Meaning |
| --- | --- | --- |
| `op` | String | a `MediaStudioOps` name (case-sensitive); `probe` / `audioProbe` go to `probe`, not `submit` |
| `inputs` | String[] | absolute input paths in order, at most 256 (for `compose` the files its timeline clips read, in first use order; empty for `subtitlesWrite`) |
| `output` | String | absolute output path; the host always sends one for the operations it checks (default per D14, see "Default outputs"); `frames` takes a folder |
| `options` | Bundle | operation options (appendix B); nested objects as Bundles, arrays of objects as Bundle lists, string arrays as String[], number arrays as long[] when every element is integral and double[] otherwise (`frames` `times`) |
| `timeline` | Bundle | `compose` only: the timeline object of appendix B.4 |
| `hostToken` | String | `script:<salt>:<ownerId>`, one per script run, shared by `video` and `audio`; at most 128 characters |
| `origin` | String | `script` (host) or `studio` (the plugin's own screens) |
| `registerMedia` | Boolean | register the output in MediaStore after success (default true; false for `frame` and the subtitle operations) |

Checks, in the plugin's order and with the plugin's messages (`MediaStudioRequests`, `MediaStudioOptionRules`):

1. `op` present and known (`INVALID_OPTIONS`).
2. At most 256 inputs (`LIMIT_EXCEEDED`), none blank, `hostToken` at most 128 characters.
3. The plugin: an operation not implemented yet, or a probe operation sent to `submit`; an unknown `origin`.
4. Inputs are absolute paths.
5. An explicit output is an absolute file path, or for `frames` an absolute folder path (a trailing `/` is dropped,
   `/` stays). Video outputs end with `.mp4`; `extractAudio` and the `audio` operations with `.m4a` / `.wav` / `.flac` /
   `.ogg`; `frame` and `thumbnail` with `.png` / `.jpg` / `.jpeg`; `toGif` with `.gif` (`UNSUPPORTED_FORMAT`, any case).
   An audio or image extension fills `options.format` when it is absent, and an explicit `options.format` must match
   the extension (`jpeg` and `jpg` match).
6. The options of the operation: unknown keys, types, ranges, input counts.
7. The default output when none is given (D14).
8. The plugin: storage access (`STORAGE_PERMISSION_DENIED`, the plugin opens its storage screen at most once a minute),
   readable inputs and a free output (`IO_ERROR`).
9. Encoders (`UNSUPPORTED_FORMAT`, see "Capabilities"; an ogg output on Android 9 or earlier first; `trim` and
   `removeAudio` copy samples and need none, the image and GIF operations use the platform image encoders).
10. The plugin: the queue (`TASK_LIMIT` when the token already has 4 unfinished tasks).

The host runs 1, 2, 4 - 7 and 9 before any Binder call for the 20 operations whose options the plugin has frozen
(`trim`, `concat`, `speed`, `transform`, `transcode`, `removeAudio`, `extractAudio`, plugin P2.1 / P2.2; `overlay`,
`frames`, `frame`, `thumbnail`, `toGif`, P2.3 / P2.4; `audioTrim`, `audioConcat`, `audioMix`, `audioVolume`,
`audioConvert`, `audioSpeed`, P2.5; `compose`, P3.1 / P3.2; `burnSubtitles`, P3.3); `subtitlesParse` and
`subtitlesWrite` go to the plugin with only the envelope checked (1, 2, 4 and the output path form of 5), since they
have no default output and their extension is a subtitle one (board Q24, plugin appendix D Q35). Each new operation
card copies its rules into `MediaStudioOptionRules`.

Subtitles (plugin P3.3, `core/SubtitleOptions.kt`): `burnSubtitles` takes `options.subtitles` (an absolute SRT / ASS
path) or `options.cues`, exactly one (`burnSubtitles needs options.subtitles or options.cues`, `... are exclusive`),
and `options.style`, which also carries the output `codec` / `bitRate` (the script passes one object after the
subtitles). `timeline.subtitles` takes `src` or `cues` and `style` without encoding keys. A cue is `{start, end, text}`
(integral milliseconds, `end` greater than `start`, text 1 - 1000 characters, not blank, SRT markup allowed), 1 - 10000
cues per array (more is `LIMIT_EXCEEDED`). The style keys are those of a text overlay (`font`, `fontSize`, `bold`,
`italic`, `color`, `stroke`, `strokeWidth`, `shadow`, `shadowRadius`, `shadowDx`, `shadowDy`) plus `background` (a box
behind each line), `align` (an overlay anchor, `bottom` by default) and `marginV` / `marginH` (pixels 0 - 4096 or
0 - 50 %). `subtitlesWrite` needs an output ending with `.srt` or `.ass` (the extension fills `options.format`) and no
inputs; `subtitlesParse` takes one input, no options and no output, and answers the cues of the file with their plain
text (markup removed) through a file descriptor, so neither the 256 KiB event limit nor a number of cues bounds it.

Cues of `subtitlesParse` (contract version 2, plugin appendix D Q36 (b), `MediaStudioResultKeys.CUES_FILE`):

- The result Bundle carries `path`, `mime`, `sizeBytes` and `warnings` of the subtitle file and `cuesFile`, a read-only
  `ParcelFileDescriptor` of a UTF-8 JSON array, one object per cue in file order: `{"start": 1000, "end": 2500, "text":
  "plain text"}` (integral milliseconds, `end` after `start`). Readers skip keys they do not know.
- The plugin writes the array to its own cache directory, opens the descriptor, deletes the file at once (the open
  descriptor keeps it readable) and closes its copy after `onComplete`, so no file is left in either process. A
  descriptor crosses Binder as a handle: it does not count toward the event size and needs no storage permission on
  either side (the host cannot read the plugin's private folders on Android 11+, plugin appendix D Q39).
- The host takes the descriptor off the callback Bundle, reads it on its IO dispatcher (not on the Binder thread), at
  most `MediaStudioLimits.MAX_CUES_FILE_BYTES` (64 MiB; the plugin reads subtitle files of at most 16 MiB) and closes
  it in every case: a completion the caller no longer waits for, a second `onComplete` and a result arriving after the
  task ended close it as well (`MediaStudioCueFiles`). The script gets `cues`, an array of `{start, end, text}`.
- Failures: a larger file is `LIMIT_EXCEEDED`, an unreadable array (not an array, a cue without `start` / `end` /
  `text`, a non-integral time, truncated JSON) or a missing `cuesFile` is `INTERNAL_ERROR`, a read error `IO_ERROR`.

For `compose`, check 6 covers the timeline before the two options (`codec`, `bitRate`): every message names the field
path from `timeline.` (for example `timeline.video[0].clips[1].transition.duration`); unknown keys, types and ranges
of the timeline, its clips, transforms, transitions (a `direction` only for `slide` and `wipe`) and overlays, at least
one video clip, and the limits below. Rules that need the media (source durations, clips of one track overlapping
outside a transition, a transition longer than the previous clip) are the plugin's, after it probes the sources.

Task lifetime:

- After `submit`, the callback receives zero or more `onProgress` and exactly one `onComplete` or `onError`.
- `onProgress` (`MediaStudioProgressKeys`): `percent` (0 - 100), `stage` (`queued`, `probing`, `decoding`, `encoding`,
  `muxing`, `writing`), `etaMillis` (-1 when unknown), `taskId`; at most one call per 200 ms per task. The host clamps
  `percent`, maps an unknown stage to `encoding` and a negative `etaMillis` to -1.
- `onComplete` (`MediaStudioResultKeys`): `path` (or `paths` for `frames`), `durationMillis`, `width` / `height` (video
  and images, display orientation), `sizeBytes`, `mime`, `codec`, `warnings` (String[]: `OUTPUT_LARGE` above 2 GiB,
  `DURATION_LONG` above 60 minutes, plus free-text notes); `cuesFile` for `subtitlesParse` (see "Subtitles"). The host
  passes every value to the script as received, `warnings` included, and adds `taskId`; it replaces `cuesFile` with the
  `cues` it read.
- `onError`: `errorCode`, `errorMessage`. A cancel (`cancel`, `cancelAll`, the end of the script) ends with `onError`
  `TASK_CANCELLED`, and the plugin deletes the unfinished output.
- The host links to the plugin's Binder death for each task: a dead plugin process ends the task with `INTERNAL_ERROR`.
  When the host's callback Binder dies, the plugin cancels every task of that host token.
- No event Bundle exceeds 256 KiB; a file descriptor in it (`cuesFile`) does not count.

## Script API and operations

Every processing method of `video` / `audio` maps to exactly one operation (`MediaStudioOps.SCRIPT_METHODS`); its
`xxxAsync` form sends the same operation and returns a Promise. `record`, `isAvailable`, `version`, `tasks` and
`cancelAll` are host methods without an operation.

Arguments after the required ones map by type (board Q27): a string is the output path, null or undefined stands for
the default output, an object is the options (its `onProgress` function is taken out). A second string or a second
object is `INVALID_OPTIONS`. Version 2 has no `ffmpeg` method (plugin 1.1.0).

The methods whose extra arguments do not fit that rule map into the request as follows; the plugin's option schemas of
these operations must use the same keys:

| Script call | Request |
| --- | --- |
| `video.overlay(src, overlays, [output], [options])` | `inputs` [src], `options.overlays` = the array |
| `video.frames(src, [options], [outputDir])` | `inputs` [src], `output` = the folder; answers `paths` |
| `video.frame(src, at, [options])` | `inputs` [src], `options.at` (milliseconds), `output` = a hidden temporary image `.frame-<uuid>.<format>` in `Movies/3-Slate Studio/`, `registerMedia` false; the host decodes it into an `Image` and deletes the file (board Q25). An `options.format` other than png / jpg / jpeg is refused before the request with `UNSUPPORTED_FORMAT` naming the option (`video.frame writes png, jpg or jpeg images, got options.format webp`), never the temporary file |
| `video.burnSubtitles(src, subtitles, [style], [output])` | `inputs` [src]; a subtitle file path goes to `options.subtitles`, an array of cues to `options.cues`; the style object to `options.style` |
| `video.compose(timeline, [output], [options])` | `timeline` = the timeline object with each clip `src` resolved like other input paths; `inputs` = the files the clips read |
| `video.subtitles.parse(path)` | `op` `subtitlesParse`, `inputs` [path], `registerMedia` false; the plugin answers `cuesFile`, the host reads it into `cues` (any number of `{start, end, text}`, contract version 2) |
| `video.subtitles.write(path, cues, [format])` | `op` `subtitlesWrite`, `inputs` empty, `output` = path, `options.cues`, `options.format` (a string, or an options object `{format, onProgress}`) |
| `audio.mix(inputs, [output], [options])` | each input is a path or `{src, volume?, at?}`: the paths become `inputs`, the per-input settings `options.tracks` (one object per input, in order, without `src`; left out when every input is a plain path) |

Threads, async and cancellation (`MediaStudioScriptPolicy`, `MediaStudioCalls`):

- Synchronous processing methods, `probe`, `record`, `tasks` and `version` refuse the UI thread with `INVALID_OPTIONS`
  (the localized "called in UI thread" text) before they read any argument. `isAvailable`, `cancelAll` and every
  `Async` form may run there.
- A synchronous call blocks the calling thread and runs `onProgress` on it; an `Async` call settles its Promise and runs
  `onProgress` on the script thread. `onProgress` receives `{percent, stage, etaMillis, taskId}`.
- Every call that reaches the plugin stays in a table of the module until it ends: `cancelAll()` and the end of the
  script cancel it (which cancels the plugin task); `tasks()` answers `listTasks` for the script's host token.
- Every failure is a `MediaStudioError` (`name` `MediaStudioError`, `code`, `message`, `taskId` when the failure
  belongs to a task); `video.MediaStudioError` / `audio.MediaStudioError` is its constructor for `instanceof`.

Script capability declarations (`MediaStudioScriptCapabilities`, the same names as the Node bridge manifest
`NodeBridgePermissionManifest`, so a project declares one set for Rhino, Node and the MCP tools):

| Methods | Capabilities |
| --- | --- |
| `video.record` without sound | `screen_capture` |
| `video.record` with sound | `screen_capture`, `media`, `media.recording` (`RECORD_AUDIO`, the microphone foreground service) |
| `audio.record` | `media`, `media.recording` (playback and mixed capture also need the screen capture consent, as `video.record` does) |
| processing methods, `tasks`, `cancelAll` | `media` |

Rhino does not enforce the declarations; the packager and this document read the table. Node / Bun scripts reach the
same methods through the host bridge module `media_studio` (`RuntimeMediaStudioBridge`, roadmap P1.6, board Q22 (B)),
whose arguments are mapped by the rules of the Rhino modules (`MediaStudioScriptArgs`); the Node bridge manifest asks
the capabilities of this table per call, and a Bun script needs the grant `mediastudio.control` (off by default,
setting "Bun video and audio"), for `video.record` also `screen.capture` + `screen.record`, with the microphone
`screen.record.microphone`, with playback `screen.capture` + `screen.record.playback` (board Q32 (a)). The `video` /
`audio` facades of the Node Runtime and Bun Runtime plugins follow in a later card (board Q30); their
`screen_recorder` / `recorder` bridges stay as they are.

## Default outputs

Roadmap D14, the same on both sides (`MediaStudioOutputPaths`, copied from the plugin's `core/OutputPaths.kt`; change
both together):

- Processing: videos to `<external storage>/Movies/3-Slate Studio/`, audio (`extractAudio`, the `audio` operations) to
  `<external storage>/Music/3-Slate Studio/`, images (`frame`, `thumbnail`), GIF (`toGif`) and frame folders (`frames`)
  to `<external storage>/Pictures/3-Slate Studio/` (appendix D Q14), named `<source>-<op>-<yyyyMMdd-HHmmss>.<ext>`
  (folders without an extension); without a single source (`concat`, `compose`, `audioMix`) the source part is `slate`.
  The extension is `options.format` when given, else `.png` for `frame`, `.jpg` for `thumbnail`, `.m4a` for the `audio`
  operations (appendix D Q16) and `extractAudio`, `.gif` for `toGif` and `.mp4` for videos. A taken name (an
  existing file or folder, or the output of an unfinished task of this script) gets `-1`, `-2`, ... up to `-9999`,
  after the whole folder name for folders.
- Recording: `Movies/AutoJs6/screen-<yyyyMMdd-HHmmss>.mp4` and `Music/AutoJs6/audio-<yyyyMMdd-HHmmss>.<ext>`.
- Default outputs need the plugin's "all files access"; without it `submit` fails with `STORAGE_PERMISSION_DENIED`, and
  an explicit output in a folder the plugin owns (`Android/data/<plugin package>/`) works without it (not registered in
  MediaStore).

## Recording

`video.record` and `audio.record` run on the host's `core/record` kernel, generalized in roadmap P1.2 (D26) from the
Node screen recording (`ScreenRecorder`, `AudioRecorder`, `RecordingMuxer`, `RecordingOptions`, `RecordingFrames`,
`Pcm16`, `WavFileWriter`, `RecordingForegroundLease`); the Node / Bun bridges `screen_recorder` and `recorder` call the
same kernel with their options, messages and results unchanged (evidence `docs/dev/record-kernel-2026-11-05.md`).

- `video.record([output], [options])` needs a screen capture session: call `images.requestScreenCapture()` first
  (board Q23), otherwise `PERMISSION_DENIED`. One screen recording per script at a time (`LIMIT_EXCEEDED`). Options:
  `width` / `height` (together; default the capture size fitted to the H.264 encoders, see "Recording size"),
  `frameRate` (default 30),
  `bitRate` (default 8 Mbit/s), `audio`, `maxDuration`, `onStop`. Output `.mp4`, H.264 + AAC.
- `audio.record([output], [options])`: `source` (`mic` / `microphone`, `playback`, `mixed`), `format` (`m4a` or `wav`;
  follows the extension when omitted), `sampleRate`, `channels`, `bitRate`, `maxDuration`, `overwrite`, `onStop`.
- `audio` of `video.record`: `"none"` / false / null (default), `"mic"` / `"microphone"`, `"playback"`, `"mixed"`, or
  `{source, sampleRate?, channels?, bitRate?}`. Defaults (appendix D Q1): playback and mixed are stereo 48 kHz at
  192 kbit/s, the microphone mono 48 kHz at 128 kbit/s. Playback capture needs Android 10 and the screen capture
  session.
- `maxDuration` is in milliseconds, 0 (default) for no limit up to the kernel's 24 hours; at the limit the recording
  stops and saves by itself.
- The method returns once recording has started, with a handle `{id, path, stop(), cancel(), status()}`;
  `video.record` adds `capture()` (the current frame), and `images.captureScreen()` reads frames from the recording
  while it runs. `stop()` saves and answers the result (`path`, `durationMillis`, `sizeBytes`, `mime`, size and audio
  details); `cancel()` discards.
- The file is written under a temporary name next to the target and moved in when it is saved, so a cancelled or
  failed recording leaves no file and an existing target is never half-overwritten (board Q21; the Node pure audio
  recording behaves the same since P1.2).
- `options.onStop(info)` runs once on the script thread however the recording ends; `info` is the result, or
  `{id, path, reason, ...}` with `reason` `stopped`, `cancelled`, `max-duration`, `max-size` or `recorder-error` (a
  recorder failure, the same reason for Rhino and the Node bridges).
- Microphone permission (roadmap appendix D Q123 (b), Q130 (a)): `audio.record` (every source, playback included) and
  `video.record` with sound need AutoJs6's `RECORD_AUDIO`. Without it the host asks Android before any part of the
  recording exists (`core/record/MicrophonePermissionGate.kt` through the transparent `PermissionRequestActivity`, shared
  by Rhino and the Node / Bun bridge): the request must open within 5 s (as the screen capture request), the answer has
  no time limit, and the end of the script or execution, or a cancelled Node / Bun operation, ends the wait. Granted,
  recording starts as usual; denied, not opened (no foreground window, or Android blocks starts from the background) or
  awaited on the main thread, the call fails with `PERMISSION_DENIED` and a message that asks to grant AutoJs6 the
  microphone permission in Android settings. The kernel itself never asks; the older Node / Bun `screen_recorder` /
  `recorder` bridges keep refusing at once, and the plugin's Studio recording page (D41) asks on its own page.
- Kernel failures are `MediaStudioError`s: `INVALID_OPTIONS` (options), `IO_ERROR` (an existing output, a folder),
  `PERMISSION_DENIED` (no capture session, a microphone permission denied or not asked), `INTERNAL_ERROR`
  (`recording failed: ...`).
- The end of the script stops and saves every recording it started.

### Recording size

Board Q33 (A): the default size follows what the device's encoders accept, so a 720 x 1650 screen records at 720 x 1648
on an encoder aligned to 16 x 16 instead of failing. The rule lives once in `core/record/RecordingVideoSizes.kt` and
serves Rhino `video.record`, the Node / Bun `video.record` bridge and the older Node / Bun `screen.record`; the plugin's
kernel copy (roadmap D41) copies the file unchanged.

- Encoders (`VideoEncoderCatalog`): every encoder of the type in `MediaCodecList(REGULAR_CODECS)`, in list order, whose
  `VideoCapabilities.bitrateRange` contains the bit rate and whose `supportedFrameRates` contains the frame rate. Each
  gives `widthAlignment` / `heightAlignment`, `supportedWidths` / `supportedHeights` and
  `areSizeAndRateSupported(w, h, frameRate)`. That answer is the authority: Android also accepts a size whose rotation
  fits the ranges (on the Redmi 22120RN86C `c2.mtk.avc.encoder` reports widths 128 - 2560 and heights 128 - 1440, yet
  accepts 720 x 1648 and 1648 x 720). The kernel records H.264 (`video/avc`); the rule takes the type, so an H.265
  (`video/hevc`) recorder uses it as is.
- One encoder, screen W x H, alignments a_w / a_h raised to multiples of 2 (1 -> 2, 3 -> 6), upper bounds maxW / maxH:
  1. The aligned screen size (W and H each rounded down to its alignment) when the encoder supports it.
  2. Otherwise s = min(1, max(min(maxW / W, maxH / H), min(maxH / W, maxW / H))): the bounds in either orientation,
     shrinking only when both are exceeded and keeping the aspect ratio; first candidate floor(W * s) x floor(H * s),
     each rounded down to its alignment.
  3. While the encoder rejects the candidate, the width drops by a_w and the height becomes floor(H * w / W) rounded
     down to a_h; at most 512 steps (`MAX_SHRINK_STEPS`), and none once a side drops below the smaller lower bound.
- Several encoders: the largest area wins, the first in list order on a tie (on the Redmi 22120RN86C the 16 x 16
  `c2.mtk.avc.encoder` gives 720 x 1648; the software `c2.android.avc.encoder` (1620 macroblocks, 2 Mbit/s) is left
  out at the default 8 Mbit/s).
- No encoder accepts the frame rate and bit rate (or no list, as in the JVM tests): the default falls back to the capture
  size rounded down to even numbers, and starting the recorder reports the failure below.
- Explicit `width` / `height` are used as given (even, 2 - 8192). When `MediaCodecList.findEncoderForFormat` finds no
  encoder for them, the recording fails with `INVALID_OPTIONS` (the Node / Bun `screen.record` bridge keeps its own
  error mapping) and the message names the size the same rule gives for the requested size:
  `No H.264 encoder supports 721x1280 at 30 fps and 8000000 bit/s; nearest supported size: 720x1280 (c2.mtk.avc.encoder: widths 128 - 2048 in steps of 16, heights 128 - 2048 in steps of 16).`
  When no encoder fits it at all, the message lists every encoder (`; supported: <encoder>; <encoder>.`); when none
  accepts the frame rate and bit rate, it ends with `; no H.264 encoder accepts this frame rate and bit rate.`
- `status()` and the result report the size actually recorded.

## CREATE_SCRIPT entry

Official plugins open generated code in the AutoJs6 editor (roadmap D19, P1.4; the 3-Slate Studio code generator in
P4.4). The constants are in `org.autojs.plugin.common.api.AutoJs6CreateScriptContract` (`common-plugin-api`).

| Item | Value |
| --- | --- |
| Activity | `org.autojs.autojs.external.open.CreateScriptActivity` (exported, no history, transparent) |
| Action | `org.autojs.autojs.action.CREATE_SCRIPT`, category `android.intent.category.DEFAULT` |
| Permission | `org.autojs.permission.PLUGIN` (signature): callers without it are refused by the system (`SecurityException`) |
| Extras | `code` (String, the source) or `codeUri` (`android.net.Uri`, see "URI mode"), `suggestedName` (String, optional), `source` (String, optional label shown to the user, e.g. "3-Slate Studio") |
| Result | `RESULT_OK`, or `RESULT_CANCELED` with extra `error`: `CODE_TOO_LARGE`, `CODE_URI_DENIED`, `CODE_URI_UNREADABLE`, `INVALID_REQUEST` or `EDITOR_UNAVAILABLE` |

- The editor opens the code as a new, unsaved file in the scripts folder; nothing is written until the user saves. The
  file name is the last path segment of `suggestedName` with unsafe characters replaced by `_`, `.js` added when it has
  no extension, the base cut to 96 characters (`script.js` when blank); a name taken in the scripts folder becomes
  `name (1).js`, `name (2).js`, ... and after 9999 `name-<millis>.js`.
- Every accepted request opens the editor in a new task of its own (`FLAG_ACTIVITY_NEW_TASK` with
  `FLAG_ACTIVITY_MULTIPLE_TASK`), so code sent while an earlier unsaved script is still open gets its own editor. With
  `FLAG_ACTIVITY_NEW_TASK` alone the system only brought the open editor task to the front and the new code was lost.
- `code` above 512 KiB of UTF-8 (`MAX_CODE_BYTES`) or above 200000 chars (`MAX_CODE_CHARS`, UTF-16 code units) is
  refused with a message and `CODE_TOO_LARGE`. The char limit exists because Intent extras travel as UTF-16 (2 bytes
  per char) and the system hands the Intent to the host in a oneway launch transaction that must fit the Binder buffer:
  when it does not, the sender's `startActivity` still succeeds, but the system kills the host process (with every
  running script) and gives up the launch before the host can refuse. Mostly ASCII code reaches the char limit long
  before 512 KiB. Callers check both limits before sending and copy larger code to the clipboard instead (see "Status"
  for the measured bound). The host passes accepted code on to the editor in a second launch transaction of about the
  same size, which the char limit also keeps inside the buffer.
- A toast tells the user the script is new and not saved yet, with the `source` label when given.

### URI mode

Code over the inline limits goes through a content URI (roadmap P1.7, board Q28 (C)); the inline `code` keeps its limits.

| Item | Value |
| --- | --- |
| Extra | `codeUri` (`EXTRA_CODE_URI`), an `android.net.Uri` Parcelable; not together with `code` |
| URI | `content://` of the caller's own provider, usually its `androidx.core.content.FileProvider`; the host refuses `file://`, other schemes and providers of the host itself (also when addressed as `<userId>@<authority>`) |
| Grant | the same URI in the Intent's ClipData (`ClipData.newRawUri(null, uri)`) and `Intent.FLAG_GRANT_READ_URI_PERMISSION`: the system grants the data and ClipData URIs of an Intent, not its extras |
| Content | text of at most 4 MiB (`MAX_CODE_URI_BYTES` = 4194304 bytes, board Q31), UTF-8 recommended; the host copies the bytes as they are and the editor detects the charset as for any file |
| Deadline | 10 s for the whole read (`CODE_URI_TIMEOUT_MILLIS`) |

- The host reads the URI off the main thread before the editor opens: it asks the provider for `OpenableColumns.SIZE`
  and refuses a size over the limit without opening the stream, then copies at most limit + 1 bytes into
  `<cache>/create-script/<uuid>.js`, so a missing or wrong size cannot let more through. The editor opens that copy as the
  same unsaved new file as inline code (file name, clash numbering, own task, toast); files over 512 KiB open in the
  editor's large file mode. The copy is deleted when the document gets its file (first save or Save As) or the editor
  closes; copies older than 7 days left by a killed process are deleted by the next request.
- The grant only has to last until the result arrives: the host holds no reference to the URI after the copy.
- Refusals: `INVALID_REQUEST` for `codeUri` that is not a Uri, together with `code`, not `content://` or without an
  authority; `CODE_URI_DENIED` for a provider of the host or a `SecurityException` (no grant); `CODE_TOO_LARGE` when
  the reported size or the copy goes over the limit; `CODE_URI_UNREADABLE` when the provider returns no stream, the
  read fails or misses the deadline; `EDITOR_UNAVAILABLE` when the editor does not start. Each shows a toast and leaves
  no copy behind.
- Sender sketch (Kotlin, plugin side):

  ```kotlin
  val file = File(cacheDir, "create-script/clip.js").apply { parentFile?.mkdirs(); writeText(code) }
  val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
  val intent = Intent(AutoJs6CreateScriptContract.ACTION_CREATE_SCRIPT)
      .setPackage(AutoJs6CreateScriptContract.HOST_PACKAGE_NAME)
      .putExtra(AutoJs6CreateScriptContract.EXTRA_CODE_URI, uri)
      .putExtra(AutoJs6CreateScriptContract.EXTRA_SUGGESTED_NAME, "clip.js")
      .putExtra(AutoJs6CreateScriptContract.EXTRA_SOURCE, "3-Slate Studio")
      .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
  intent.clipData = ClipData.newRawUri(null, uri)
  startActivityForResult(intent, REQUEST_CREATE_SCRIPT) // or startActivity
  ```

  The provider's `<paths>` should expose only the directory of these files (`<cache-path name="create-script"
  path="create-script/" />`), and the sender deletes the file after the result.

## Limits

| Item | Limit |
| --- | --- |
| Concurrent encodes | 2 in the whole plugin (`mediaStudioMaxConcurrentEncodes`, settable on the plugin's settings screen) |
| Unfinished tasks per host token | 4, the next is `TASK_LIMIT` |
| Inputs per request | 256 |
| Size and duration warnings | 2 GiB, 60 minutes (`warnings`, not errors) |
| GIF | 600 frames, 1 - 50 fps (default 10), default 480 px wide, `loop` 0 - 65535 |
| `frames` | 1000 images per call (`count` and `times` checked before submit, `every` by the plugin once the input duration is known) |
| Overlays | 64 per `overlay` call, 1000 characters of text each |
| Subtitles | 10000 cues per array, 1000 characters per cue, subtitle files up to 16 MiB; `subtitlesParse` answers any number of cues through `cuesFile` (at most 64 MiB of JSON, contract version 2) |
| `audioMix` | 2 - 16 inputs, one decoder each (appendix D Q18); a mix whose peak would clip is scaled as a whole to -1 dBFS in a second pass (appendix D Q17 (c), reported in `warnings`), the same for the audio of `compose` |
| `compose` timeline | 8 video tracks, 16 audio tracks (appendix D Q34 (c); up to 32 sources decode together), 256 clips, at least one video clip; `frameRate` 1 - 120 (default 30). Measured (plugin appendix F, 2026-11-07): on Sony G8441 (API 28), XQ-AT72 (API 31) and XQ-DQ72 (API 33) 6 video tracks with overlapping transitions plus 16 audio tracks pass and 8 + 16 fail when an encoder or decoder cannot be created; that failure is `CODEC_ERROR` with a message naming the estimated concurrent decoders (a video track with overlapping transitions counts 2, plus the audio tracks) and suggesting fewer video tracks or overlapping transitions (plugin appendix D Q37 (a)) |
| Gain | `audioVolume` `gain` and `audioMix` `tracks[].volume` 0 - 16 (linear, appendix D Q19), `normalize` -60 - 0 dBFS |
| Image quality | `quality` 1 - 100, jpg only |
| Speed factor | 0.25 - 8.0 |
| Transition | 100 - 3000 ms, default 500 |
| Width and height | 16 - 8192, rounded down to even numbers |
| Video bit rate / audio bit rate / frame rate | 100 kbit/s - 200 Mbit/s / 8 - 512 kbit/s / 1 - 120 |
| Times | integral milliseconds, 0 - 2^53 |
| `hostToken` / error message | 128 / 4096 characters |
| Event Bundle | 256 KiB (file descriptors excluded) |
| `subtitlesParse` cues file | 64 MiB of JSON (`MediaStudioLimits.MAX_CUES_FILE_BYTES`) |
| Progress interval | 200 ms |
| Timeouts | `probe` 30 s, other calls 10 s |
| `CREATE_SCRIPT` code | 512 KiB of UTF-8 and 200000 chars inline, 4 MiB through `codeUri` |

All values are in `MediaStudioLimits` / `MediaStudioOptionRules` / `MediaStudioContract`; both sides check them and the
plugin's answer is authoritative.

## Errors

| Code | Raised by | Meaning |
| --- | --- | --- |
| `PLUGIN_UNAVAILABLE` / `PLUGIN_DISABLED` / `PLUGIN_INCOMPATIBLE` | host | degraded states, see "Discovery and binding" |
| `INVALID_OPTIONS` | host, plugin | an option is unknown, mistyped or out of range, an argument is missing, the operation is not implemented yet, or a blocking method was called on the UI thread; the message names the key |
| `LIMIT_EXCEEDED` | host, plugin | a ceiling of "Limits" (inputs, GIF frames, `frames` images, `audioMix` inputs), a second screen recording of one script, or a request too large for one Binder transaction |
| `TASK_LIMIT` | plugin | the host token already has 4 unfinished tasks |
| `UNSUPPORTED_FORMAT` | host, plugin | the container, codec or subtitle format of an input or the output is not supported, or the device lacks the encoder |
| `CODEC_ERROR` | plugin | a MediaCodec, MediaExtractor or MediaMuxer call failed |
| `IO_ERROR` | host, plugin | an input cannot be read or the output cannot be written (missing file, existing output, output used by another task, full storage) |
| `STORAGE_PERMISSION_DENIED` | plugin | the plugin lacks "all files access"; the user grants it on the plugin's storage screen (roadmap D9) |
| `TASK_CANCELLED` | plugin, host | `cancel`, `cancelAll`, the end of the script or the death of the host Binder |
| `TASK_NOT_FOUND` | plugin | no task has the id |
| `LIBRARY_MISSING` | plugin | plugin 1.1.0: the FFmpeg library is not installed |
| `PERMISSION_DENIED` | host, plugin | host recording without a capture session, or without the microphone permission after the request (denied, or no window to ask; see "Recording"); plugin 1.2.0: a refused projection or overlay permission |
| `INTERNAL_ERROR` | host, plugin | anything else, including an unknown code, a null or malformed answer, a timeout and a dead plugin process |

Mapping on the host (`MediaStudioErrorMapper`): an answer's `errorCode` is kept when known (a `CODE: ` prefix repeated in
the message is dropped), an unknown code becomes `INTERNAL_ERROR` with the code in the message; a thrown `CODE: detail`
message is decoded first. Exceptions without a code map by type: `TransactionTooLargeException` and `OutOfMemoryError`
to `LIMIT_EXCEEDED`, `IllegalArgumentException` to `INVALID_OPTIONS`, `SecurityException` and
`UnsupportedOperationException` to `PLUGIN_INCOMPATIBLE`, `IOException` to `IO_ERROR`, cancellation and interruption to
`TASK_CANCELLED`, a timeout to `INTERNAL_ERROR`; `DeadObjectException`, `RemoteException` and `IllegalStateException`
are `PLUGIN_UNAVAILABLE` while discovering and `INTERNAL_ERROR` afterwards. Inside the host, failures travel as
`MediaStudioPluginException` and never cross Binder; the script layer throws them as `MediaStudioError`.

## Status

- Contract version 2 (plugin appendix D Q36 (b), 2026-11-07): `subtitlesParse` answers `cuesFile`; the host reads it
  in `MediaStudioCueFiles` (JVM test `MediaStudioCueFilesTest`). It replaced version 1 (roadmap P1.1, host commit
  `ddc91edf4f`, 2026-11-05), which was never published. `MediaStudioContractTest` and `MediaStudioAidlOrderTest` freeze
  the literals and the transaction order. Recording kernel (P1.2): `3ef5cec633`,
  `a92372b65c`.
- Host client, script modules `video` / `audio` / `video.subtitles`, `CREATE_SCRIPT` and the Plugin Center registration
  (roadmap P1.3 - P1.5): JVM tests `MediaStudioRequestsTest`, `MediaStudioErrorMapperTest`,
  `MediaStudioRecordingOptionsTest`, `MediaStudioScriptPolicyTest`, `CreateScriptRequestTest`,
  `PluginCenterMediaStudioRegistrationTest`. The host checks the options of the 20 operations of plugin P2.1 - P2.5
  and P3.1 - P3.3 (`MediaStudioOptionRulesTest`, `compose` with its timeline and subtitles, `burnSubtitles`);
  `subtitlesParse` and `subtitlesWrite` are checked by the plugin alone (board Q24, plugin appendix D Q35).
- `MediaStudioPluginIds.REQUIRED_HOST_VERSION_CODE` and the plugin's `REQUIRES_HOST_VERSION` are the temporary value
  6641: host `VERSION_BUILD` was 6640 when the P1 commits landed, and 6640 is also the public 6.8.0 build without them,
  so the first build that can carry them is 6641 (the precedent of the camera and alarm modules). A local debug host
  stays at 6640 until `VERSION_BUILD` is raised, so device tests need a host built with `VERSION_BUILD` 6641. Roadmap
  P5.4 replaces both with the build the 1.0.0 release depends on (D23).
- The documentation site, the d.ts declarations and the Ace completions of `video` / `audio` follow in plugin roadmap
  P5.1 / P5.2 (D40, board Q26).
- Device check `tools/mediastudio/device_mediastudio_check.py` (2026-11-06, host 6641 debug). Xiaomi Pad 23046RP50C
  (968e9f18, Android 15, plugin 1.0.0 (4)): `$video` / `$audio`, `isAvailable`, `version`, the UI thread refusal,
  `probe` / `trim` with `onProgress`, `probeAsync` / `trimAsync`, `tasks` / `cancelAll` and the Plugin Center entry
  (description, icon, enabled) pass. Sony XQ-AT72 (Android 12, no plugin): `probe` / `trim` / `probeAsync` / `version` /
  `tasks` answer `PLUGIN_UNAVAILABLE` as `MediaStudioError`, `cancelAll` answers 0. On both: `CREATE_SCRIPT` refuses the
  shell caller, 180000 CJK chars (540000 B) and 210000 ASCII chars; 199000 ASCII chars and a small code with a suggested
  name each open a new editor instance, and no file appears before saving. Binder bound of the launch transaction on
  968e9f18: a 503988 B parcel (250000 ASCII chars) arrived, 523988 / 703988 / 903988 B (260000 / 350000 / 450000 chars)
  failed with `TransactionTooLargeException` and the system killed the host process twice per attempt, hence
  `MAX_CODE_CHARS` = 200000 (about 404 KB). `--measure-binder` repeats the measurement.
- Node / Bun bridge (roadmap P1.6): JVM tests `MediaStudioScriptArgsTest`, `RuntimeMediaStudioBridgeTest`,
  `RuntimePluginFamilyGrantTest`, `BunAutomationPolicyTest`. The api-coverage runtime policy no longer limits `video` /
  `audio` to Rhino: their 60 exports are pending in the Node main, Node Worker and Bun columns of the matrix until the
  facades land (board Q30). No device check yet: Node and Bun scripts cannot call the bridge before the facades exist.
- `CREATE_SCRIPT` URI mode (roadmap P1.7): JVM test `CreateScriptUriRequestTest`; device check step 5 (create-uri) on
  968e9f18 (host 6641 debug, 2026-11-06), the host sending itself the requests from a script: a small MediaStore file
  with a suggested name and a 600 KiB one each open a new editor instance (the second in large file mode, both shown
  as unsaved new documents), and the private copy has the MD5 of the pushed file; 5 MiB answers `CODE_TOO_LARGE`, a
  DocumentsProvider URI without a grant and the host's own FileProvider (also as `0@<authority>`) `CODE_URI_DENIED`, a
  missing MediaStore id `CODE_URI_UNREADABLE`, `file://` and `code` with `codeUri` `INVALID_REQUEST`, and no refusal
  leaves a copy. The inline cases of step 4 still pass on the same build. The read grant of a real sender (ClipData +
  `FLAG_GRANT_READ_URI_PERMISSION`) is left to the plugin's sender (plugin roadmap P4.4).
