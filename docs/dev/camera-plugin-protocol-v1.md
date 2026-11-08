# Camera plugin protocol v1

## Purpose

The camera plugin (`AutoJs6-Plugin-Three-Prism-Camera`, display name 3-Prism Camera) gives AutoJs6 still pictures,
continuous frame analysis and a camera preview through CameraX. AutoJs6 offers it as the script module `camera`
(plugin roadmap D4, D28; the script API is roadmap P1.4).

Division of work (plugin roadmap D3, D9, D13, D17, D19, D26, D27, D45):

- The plugin owns the camera: CameraX use cases (preview, image analysis, image capture), the camera foreground
  service, the camera permission, the frame buffers and its own viewfinder screen. One session holds the camera at a
  time, in the whole plugin.
- The host discovers and binds the plugin, checks every script argument first, turns frames into `ImageWrapper`s
  (rotated upright and mirrored as the script asked), writes or decodes the JPEG of a capture, keeps the `path` of a
  capture to itself and closes the sessions of a script when it ends.
- Requests and answers are `Bundle`s keyed by `CameraOptionKeys` / `CameraResultKeys` / `CameraFrameKeys`. Pixels never
  travel inside a Bundle: frames go through shared memory (API 27+) or a frame file descriptor (API 24 - 26), pictures
  through a read-only descriptor, the preview through a `Surface`.

The contract lives in the host module `plugin-api/camera-api` (package `org.autojs.plugin.camera.api`); its literals are
frozen by `CameraContractTest`, its transaction order by `CameraAidlOrderTest`. The host client is `core/plugin/camera`
(`CameraPluginHost`, `CameraSessionClient`, `CameraFrameTransport`, `CameraCaptureReceiver`, `CameraErrorMapper`).

## Discovery and binding

| Item | Value |
| --- | --- |
| Capability service | action `org.autojs.plugin.CAMERA`, category `camera` |
| Info service | action `org.autojs.plugin.INFO`, category `three-prism-camera` |
| Permission | `org.autojs.permission.PLUGIN` (signature) on the exported service |
| Identity | id `three-prism-camera`, engine `camera`, variant `default` |
| Package | `io.github.supermonster003.autojs6.plugin.three.prism.camera` |
| Binding flags | `BIND_AUTO_CREATE`, `BIND_INCLUDE_CAPABILITIES`, `BIND_IMPORTANT`, from API 34 `BIND_ALLOW_ACTIVITY_STARTS` (the same as the speech host, roadmap D10, D24) |

Any package that answers the capability query with engine `camera` and variant `default` may be selected; the Plugin
Center lists the official package once, under its INFO identity. There is no packaged (in-APK) entry in version 1.

`BIND_INCLUDE_CAPABILITIES` lets the plugin process use the camera while the host is in the foreground;
`BIND_ALLOW_ACTIVITY_STARTS` lets it start its transparent start activity (API 34+, to start the camera foreground
service from a visible state) and its viewfinder. Short calls use the pooled binding of `AidlPluginHost`; every open
session holds a dedicated binding lease until it is closed, so the plugin process stays bound while a script uses the
camera.

`PluginInfo.capabilities` carries:

| Key | Type | Meaning |
| --- | --- | --- |
| `requiresHostVersion` | Long | at least `CameraPluginIds.REQUIRED_HOST_VERSION_CODE` (see Status) |
| `cameraContractVersion` | Int | the highest contract version the plugin implements; it implements every version from 1 up to it (roadmap D16) |
| `cameraFeatures` | String array | features of `CameraContract.FEATURES` |

`getCapabilities` answers the same keys plus the live state:

| Key | Type | Meaning |
| --- | --- | --- |
| `cameraPermissionGranted` | Boolean | whether the plugin holds `android.permission.CAMERA` right now |
| `cameraEngineVersion` | String | CameraX version |
| `cameraCount` | Int | cameras the plugin can open |
| `cameraSharedMemory` | Boolean | whether frames use shared memory (API 27+) rather than frame files |

| Feature | Unlocks |
| --- | --- |
| `preview` | `startPreview`, `stopPreview` |
| `analysis` | `startAnalysis`, `stopAnalysis`, `releaseFrame` |
| `capture` | `capture` |
| `torch` / `flash` | `setTorch` / `setFlashMode` and the `flashMode` option |
| `zoom` / `exposure` / `focus` | `setZoom` / `setExposure` / `focusAt` |
| `captureUi` | `openCaptureUi` |
| `sharedMemory` | the shared memory frame path (absent below API 27) |

The host refuses a call whose feature the plugin does not advertise with `UNSUPPORTED` before any transaction. A plugin
that receives such a call answers `UNSUPPORTED` as well. A feature may also be missing on one camera only (torch without
a flash unit, focus regions on a fixed-focus front camera): the plugin answers `UNSUPPORTED` for that call.

The agreed contract version is `min(cameraContractVersion, CameraContract.MAX_CONTRACT_VERSION)`; the host stamps it on
every request. The host reports degraded states before any call:

| Code | When |
| --- | --- |
| `PLUGIN_NOT_INSTALLED` | no installed package answers the capability query; the message is the host's localized missing plugin text for "3-Prism Camera" |
| `PLUGIN_DISABLED` | packages answer, but none is both authorized and enabled in the Plugin Center |
| `HOST_VERSION_TOO_LOW` | an enabled package answers, but its `requiresHostVersion` is above this host build |
| `UNSUPPORTED` | an enabled package answers, but its engine or variant does not match, its contract version is below `MIN_CONTRACT_VERSION`, its `requiresHostVersion` is below `REQUIRED_HOST_VERSION_CODE` (a plugin built for an older contract), its service is not exported behind the plugin permission, or it lacks the feature of the call |

## Binder interfaces

```java
interface ICameraPlugin {
    PluginInfo getInfo();
    Bundle getCapabilities();
    Bundle listCameras();
    Bundle openSession(in Bundle request, in ICameraSessionCallback callback);
    Bundle openCaptureUi(in Bundle request, in ICameraCaptureCallback callback);
    Bundle requestPermission(in Bundle request);
}

interface ICameraSession {
    Bundle startPreview(in Surface surface, in Bundle options);
    Bundle stopPreview();
    Bundle startAnalysis(in Bundle options, in ICameraFrameCallback callback);
    Bundle stopAnalysis();
    oneway void releaseFrame(int bufferIndex, long seq);
    Bundle capture(in Bundle options, in ICameraCaptureCallback callback);
    Bundle setTorch(boolean enabled);
    Bundle setFlashMode(String mode);
    Bundle setZoom(in Bundle request);
    Bundle setExposure(int index);
    Bundle focusAt(in Bundle request);
    Bundle getState();
    Bundle close();
}

oneway interface ICameraFrameCallback {
    void onFrame(in Bundle frame);
    void onDropped(in Bundle info);
}

oneway interface ICameraCaptureCallback {
    void onCaptured(in ParcelFileDescriptor jpeg, in Bundle meta);
    void onError(in Bundle error);
}

oneway interface ICameraSessionCallback {
    void onStateChanged(in Bundle state);
    void onError(in Bundle error);
    void onClosed(in Bundle reason);
}
```

### Common rules

- Transaction codes follow the declaration order; later versions may only append methods to the end of an interface
  (`CameraAidlOrderTest`). `getInfo` stays first, the generic plugin discovery reads it with transaction code 1.
- Every request carries `contractVersion` (Int, the agreed version). Every answer and every callback Bundle carries
  `contractVersion` as well, the version of its request; the host refuses an answer of a version it does not implement
  with `UNSUPPORTED`. The plugin accepts a request without the stamp as version 1.
- Bundle answers are never null; the host reports a null answer as `INTERNAL`. A failed call answers `errorCode` (one
  of `CameraErrorCodes.ALL` except the host-only ones) and `errorMessage` (English, at most 4 KiB of UTF-8, for logs) and
  no result keys; the host truncates longer messages and reports an unknown code as `INTERNAL` with the code in the
  message. No method throws across Binder; a plugin exception that reaches the host anyway is decoded as
  `CameraErrorCodes.encode` text (`CODE: detail`) or reported as `INTERNAL`.
- The plugin ignores option keys it does not know (a newer host may add optional keys behind a feature); readers ignore
  answer keys they do not know.
- Request Bundles stay below 16 KiB and answer Bundles below 64 KiB (parcel size); the lists of `listCameras` are bounded
  by `MAX_CAMERAS` and `MAX_RESOLUTIONS`.
- The host never calls the plugin on its main thread; it calls from its IO dispatcher. The plugin serializes the calls
  of one session and may block the calling Binder thread for the durations below.
- Callbacks are oneway: a slow or dead host never stalls the camera pipeline, and the calls of one callback object
  arrive in the order they were made. The host does no slow work on the Binder thread of a callback.

### Per method

| Method | Thread and duration | Host timeout | Input | Output | Errors |
| --- | --- | --- | --- | --- | --- |
| `getInfo` | immediate | 10 s | - | never null | - |
| `getCapabilities` | immediate | 10 s | - | the live capability keys | - |
| `listCameras` | immediate (reads CameraX camera infos) | 10 s | - | `cameras`: at most 16 camera Bundles (below) | `PERMISSION_DENIED` (CameraX needs the permission to enumerate on some devices) |
| `requestPermission` | returns at once | 10 s | - | `launched` (false when the permission is held already) | `UI_REQUIRES_FOREGROUND` |
| `openSession` | registers the session and returns; the camera opens on the plugin's own thread | 15 s | optional `facing` or `cameraId`, `width`, `height`, `fps` (defaults of a later `startAnalysis`), `flashMode`, `exposureIndex`, `holderLabel` | `session` (IBinder of `ICameraSession`) and the state keys with `state` `opening` or `ready` | `CAMERA_BUSY` (with `holder`), `PERMISSION_DENIED`, `CAMERA_UNAVAILABLE` (no such camera, or another application holds it), `CAMERA_DISABLED`, `INVALID_ARGUMENT`, `UNSUPPORTED` |
| `openCaptureUi` | starts the viewfinder and returns | 10 s for the answer, no limit for the result | optional `facing` or `cameraId`, `flashMode`, `quality`, `width`, `height`, `mirror` | acknowledgement; the result arrives through the callback | `UI_REQUIRES_FOREGROUND`, `CAMERA_BUSY`, `PERMISSION_DENIED`, `CAMERA_UNAVAILABLE` |
| `startPreview` | binds the `Preview` use case, up to 2 s | 10 s | non-null `Surface`; `surfaceWidth`, `surfaceHeight`, `surfaceRotation` | the state keys | `INVALID_ARGUMENT`, `SESSION_CLOSED`, `UNSUPPORTED` |
| `stopPreview` | immediate | 10 s | - | the state keys | `SESSION_CLOSED` |
| `startAnalysis` | binds `ImageAnalysis` and allocates the buffers, up to 2 s | 10 s | optional `width`, `height` (160x120 - 1920x1080), `fps` (1 - 60); `upright`, `mirror` (both informational); `outputUpright` (the plugin turns the frames upright, see "Frame transport") | `buffers` (API 27+), `width`, `height`, `rowStride`, `format`, `actualFps` (the size in the sensor orientation) | `INVALID_ARGUMENT`, `SESSION_CLOSED`, `UNSUPPORTED` |
| `stopAnalysis` | immediate; `onDropped` follows | 10 s | - | the state keys | `SESSION_CLOSED` |
| `releaseFrame` | oneway | - | `bufferIndex`, `seq` | - | ignored when (`bufferIndex`, `seq`) is not the frame in that block |
| `capture` | returns at once; the result arrives through the callback | 10 s for the answer, 15 s for the result | `quality` (1 - 100, default 95), `flashMode`, `width`, `height` (capture resolution, default the largest), `mirror` | acknowledgement | `SESSION_CLOSED`, `INVALID_ARGUMENT`, `UNSUPPORTED` |
| `setTorch` | immediate | 10 s | - | the state keys | `UNSUPPORTED` (no flash unit), `SESSION_CLOSED` |
| `setFlashMode` | immediate | 10 s | one of `auto`, `on`, `off` | the state keys | `INVALID_ARGUMENT`, `UNSUPPORTED` (`auto` / `on` without flash unit) |
| `setZoom` | immediate (the zoom applies asynchronously) | 10 s | exactly one of `zoomRatio` (clamped to the camera range) or `zoomLinear` (0 - 1) | `zoomRatio`, `zoomLinear`, `zoomMin`, `zoomMax` | `INVALID_ARGUMENT` |
| `setExposure` | immediate | 10 s | index within `exposureMin` - `exposureMax` | `exposureIndex`, `exposureMin`, `exposureMax`, `exposureStep` | `INVALID_ARGUMENT` (with `limit`), `UNSUPPORTED` |
| `focusAt` | blocks until focus locks or 5 s pass | 10 s | `focusX`, `focusY` (0 - 1, in the upright frame), `focusSize` (0 - 1, default 0.15), `autoCancelMillis` (0 - 60000, default 5000, 0 keeps the point) | `focused` | `INVALID_ARGUMENT`, `UNSUPPORTED` (no AF / AE / AWB regions) |
| `getState` | immediate | 10 s | - | the state keys | - |
| `close` | immediate, idempotent; `onClosed` follows unless sent already | 10 s | - | acknowledgement | - |

Camera Bundles of `listCameras`: `id`, `facing`, `hasFlash`, `sensorRotation`, `zoomMin`, `zoomMax`, `exposureMin`,
`exposureMax`, `exposureStep`, `analysisResolutions` and `captureResolutions` (`WIDTHxHEIGHT` strings, at most 64 each).

The state keys: `state` (`opening`, `ready`, `closed`), `id`, `facing`, `previewing`, `analyzing`, `width`, `height` and
`actualFps` of the analysis (absent while not analyzing), `torch`, `flashMode`, `hasFlash`, `zoomRatio`, `zoomLinear`,
`zoomMin`, `zoomMax`, `exposureIndex`, `exposureMin`, `exposureMax`, `exposureStep`, `frames`, `dropped` (frames the
plugin dropped), `holder` (the `holderLabel` of the session) and `previewMirrored`
(`CameraResultKeys.STATE_PREVIEW_MIRRORED`: whether the bound preview shows a mirrored image, from
`SurfaceRequest.TransformationInfo.isMirroring`; plugin roadmap D19, appendix D Q11 = (b)). The host treats a missing
`previewMirrored` as `false`.

#### Open: keys left out

A key left out means "the plugin fills it in from its own settings, and the `STATE_*` keys of the answer return the
actual value" (plugin roadmap appendix D Q41 = (b)). The host sends only what the script gave, for `camera.open()` and
`camera.capture()` of Rhino and of Node.js / Bun alike:

- `openSession` and `openCaptureUi` without `facing` and `cameraId` open the camera chosen on the settings page of the
  plugin (the back camera unless the user changed it).
- `openSession` without `width` / `height` or `fps` takes the analysis size and frame rate of the settings page
  (640x480 and the camera's own rate unless the user changed them).
- `startAnalysis` without `width` / `height` or `fps` takes those of `openSession`, which fall back to the settings page
  in turn.
- `facing`, `id`, `width`, `height` and `actualFps` of the state keys (`CameraResultKeys.STATE_*`) and the `width` /
  `height` of the `startAnalysis` answer return the values in effect: a script reads them from `session.state()` or
  from the frames instead of assuming a default.

#### Open: on the UI thread

The binding of the plugin answers on the host's main thread, so the main thread never waits for `openSession` (plugin
roadmap appendix D Q44 (b)). The protocol stays as it is: the host still calls `openSession` from its IO dispatcher.
What changes is the script layer of Rhino:

- `camera.open()` called on the UI thread (a ui script) checks its options at once, returns the session and binds the
  plugin and opens the session in the background. Called on any other thread it returns once the session is open, as
  before.
- While that session connects, `session.state().open` is false. `preview`, `stopPreview`, `analyze`, `stopAnalysis`,
  `torch`, `flashMode`, `zoom`, `zoomLinear` and `exposure` called on the UI thread check their arguments at once, wait
  in call order and run once the session is open;
  called on another thread they wait for the open. A queued call that fails, and an open that fails, are reported as the
  session's `error` event (or printed to the console when the script listens to none); a failed open then closes the
  session with reason `error`.
- `zoomState()` and `exposureState()` on the UI thread before the session is open fail with `INVALID_ARGUMENT` (they
  need the camera's answer; plugin roadmap appendix D Q52 (a)): read them once `state().open` is true. `capture()` and
  `focusAt()` stay refused on the UI thread, connected or not.
- `close()` while the session connects closes it with reason `script` and gives up the waiting calls; a session the
  plugin answers afterwards is closed at once.

#### Discovery calls: on the UI thread and with a callback

`camera.list()`, `camera.capabilities()`, `camera.isAvailable()` and `camera.requestPermission()` bind the plugin too, so
the UI thread cannot wait for them either (plugin roadmap appendix D Q51 (b) / Q53 A). They follow the convention of
`dialogs` in ui scripts, and the protocol stays as it is:

- On the UI thread without a callback each of them returns a Promise, whether the binding is connected or not: it
  resolves with the value the call returns elsewhere and rejects with a `CameraError` (`isAvailable` only resolves).
- With a function as the only argument, on any thread, the call returns `undefined` at once and calls it on the calling
  script thread like `http` does: `callback(value, null)`, or `callback(null, error)` with a `CameraError`.
- On any other thread without a callback the call returns the value once the plugin answers, as before. `undefined` or
  null as the argument means no callback; any other argument fails with `INVALID_ARGUMENT`.
- `camera.requestPermission()` in the Promise or callback form also works on the UI thread: when the permission is
  missing it opens the permission screen of the plugin (the host has to be visible) and settles once the user comes back.

### Callbacks

- `ICameraSessionCallback`: `onStateChanged` after every change of the state keys (`ready` once the camera is open, then
  preview, analysis, torch, zoom, exposure); `onError` for a failure that does not end the session, and for the
  failure that explains a close with reason `policy` (see below); `onClosed` exactly once and last, with `reason`
  (`CameraContract.CLOSE_REASONS`), `holder` and, for `error`, `errorCode` and `errorMessage`. After
  `ICameraSession.close` the plugin answers `onClosed` with reason `script`; the reasons it raises by itself are
  `pluginUi`, `cameraDisconnected`, `policy` and `error`. `host` is never sent by the plugin: the host uses it when it
  ends a session itself (plugin disabled, host shutting down).
- When CameraX reports the camera disabled (`CameraState.ERROR_CAMERA_DISABLED`, also
  `ERROR_DO_NOT_DISTURB_MODE_ENABLED`), the plugin sends `onError` with `CAMERA_DISABLED` first and then `onClosed`
  with reason `policy`. On API 30+ this is what a session opened while the host is in the background or the phone is at
  the lock screen gets: `openSession` answers normally, the foreground service started then has no camera access, and
  no frame arrives. A session opened while the host is visible keeps delivering after the host leaves the screen.
- Order on the script side: the host delivers an `error` event the script has not received yet before the `close` of
  that session. A Rhino script thread that was busy or asleep when `onError` and `onClosed` arrived (`camera.open()`
  and then `sleep()`) therefore still sees `error` (`CAMERA_DISABLED`) and then `close` (`policy`); the end of the
  session drops only the other queued events (such as `dropped`). Node and Bun deliver the bridge events in order.
- `ICameraFrameCallback`: `onFrame` per frame and `onDropped` (see "Frame transport"). The plugin stops calling it when
  `stopAnalysis` or `close` returns.
- `ICameraCaptureCallback`: exactly one of `onCaptured` or `onError`, once. A session that closes while a capture is
  pending answers `onError` (`SESSION_CLOSED`). Captures of one session run in call order.

### Resource ownership

- The session Binder belongs to the host that opened it; the host must `close` it. The plugin links to the death of the
  session callback Binder and closes the session, releases the camera and stops its foreground service when the host
  process dies (roadmap D30). The host links to the death of the session Binder and turns the death of the plugin
  process into one `onClosed` with reason `error` and `SESSION_CLOSED`, delivered locally; pending captures fail with
  `SESSION_CLOSED`.
- The host passes its callback objects as relay Binders whose target it clears when the session ends, so a plugin that
  keeps a stale reference reaches nothing of the script runtime.
- `buffers`: the host maps each `SharedMemory` with `mapReadOnly`, and unmaps and closes all of them on `stopAnalysis`,
  `close`, a new `startAnalysis` and binder death. The plugin keeps its own copies and closes them on the same events.
- `frameFd` (API 24 - 26): a read-only descriptor of `cacheDir/frames/<bufferIndex>.rgba`, opened by the plugin for one
  frame. The host owns it and closes it once it read the frame, replaced it or dropped it.
- The `Surface` of `startPreview` stays owned by the host's `SurfaceView`; the plugin releases its parcelled copy on
  `stopPreview`, on another `startPreview` and on `close`. The host calls `stopPreview` from `surfaceDestroyed`.
- The `jpeg` descriptor of `onCaptured` is a read-only descriptor of an already deleted file (roadmap D45); the host owns
  it and closes it on every path, also after a late or unwanted result.

## Frame transport

Plugin roadmap D9, D26, appendix C. One frame is RGBA_8888, rows packed (`rowStride = width * 4`), so a block holds
`width * height * 4` bytes (at most 8 294 400 for 1920x1080).

1. The host calls `startAnalysis(options, callback)`. The plugin binds `ImageAnalysis` with
   `OUTPUT_IMAGE_FORMAT_RGBA_8888` and `STRATEGY_KEEP_ONLY_LATEST` (plus `setOutputImageRotationEnabled(true)` when
   the options carry `outputUpright: true`), learns the actual size `W x H` in the sensor orientation, allocates 3
   `SharedMemory` blocks named `prism-frame-<i>` of `W * 4 * H` bytes and answers `buffers`, `width`, `height`,
   `rowStride = W * 4`, `format = RGBA_8888` and `actualFps`.
2. The host maps every block with `mapReadOnly()` and keeps the `ByteBuffer`s. Below API 27 the answer has no
   `buffers`, and every frame carries `frameFd` instead.
3. The plugin analyzer receives an `ImageProxy`: it takes a free block (none free: it closes the proxy and counts a
   drop), copies the RGBA plane row by row without the row stride padding, marks the block in use and sends
   `onFrame({seq, bufferIndex, width, height, rotationDegrees, timestampNanos, facing})`, plus
   `appliedRotationDegrees` for a frame it turned upright (see "Upright frames from the plugin" below). Below API 27
   it writes the frame to `cacheDir/frames/<bufferIndex>.rgba` and adds a read-only `frameFd`.
4. The host keeps at most one frame waiting while the script handles another (queue depth 1). A new frame replaces the
   waiting one, which the host releases at once and counts as a host drop. The host copies a frame into a `Bitmap`
   only when it hands it to the script, rotates it upright by `rotationDegrees` unless the script asked
   `upright: false` (a frame the plugin turned has `rotationDegrees` 0 and needs no turn), mirrors it horizontally
   when the script asked `mirror: true`, and wraps it into a one-shot
   `ImageWrapper`. Rotation and mirror happen in the same pass as the copy (the pixels move from the block into a
   reused array, which `copyPixelsFromBuffer` puts into the one `Bitmap` of the frame); a frame that needs neither is
   copied from the block directly. A replaced frame therefore costs no copy.
5. When the script callback returns, the host recycles the image and calls `releaseFrame(bufferIndex, seq)`; the plugin
   marks the block free. A release whose `seq` does not match the frame in the block (a late release) is ignored.
6. The plugin reports its drops with `onDropped({droppedCount, lastSeq})` every 30 drops and at `stopAnalysis`;
   `droppedCount` counts from `startAnalysis`. The script sees `dropped` as the plugin's drops plus the host's drops.
7. `stopAnalysis`, `close` and host death: the plugin unbinds `ImageAnalysis` and closes the blocks; the host unmaps
   them, closes the waiting frame and forgets the mappings. A new `startAnalysis` allocates new blocks (the size may
   differ) and starts `seq` at 1 again with a new callback object; frames that reach an old callback are ignored.
8. Timing: the host never reads a block after releasing it; the plugin never writes a block before receiving its
   release. Both check (`bufferIndex`, `seq`).

Host checks per frame (`CameraFrameTransport`): `bufferIndex` within 0 - 2, `width` and `height` equal to the
`startAnalysis` answer (swapped when `appliedRotationDegrees` is 90 or 270), `appliedRotationDegrees`, when present, one
of 0 / 90 / 180 / 270, `seq` above the last one, the block not held by the host already, and a block (or frame file)
of at least `width * height * 4` bytes. A frame that fails a check is released (when its block is valid) and ignored;
the host reports a malformed `startAnalysis` answer (a block count other than 3, a `rowStride` other than `width * 4`,
a size outside the limits, a format other than `RGBA_8888`) as `INTERNAL` and stops the analysis.

`rotationDegrees` is the clockwise rotation that still makes the frame in the block upright for the current display
rotation (`ImageInfo.getRotationDegrees`; 0 for a frame the plugin turned). The camera's rotation from upright is
`appliedRotationDegrees + rotationDegrees` (modulo 360); the script's frame `rotationDegrees` is that sum, whoever
turned the frame. Rotation comes before mirroring, so a mirrored frame is mirrored as the user sees it.
Frames and captures of the front camera are not mirrored by default; `mirror: true` mirrors both. The preview of the
front camera is mirrored, the way the system camera shows it (the plugin's `Preview` uses `MIRROR_MODE_ON_FRONT_ONLY`),
and `mirror` does not change it; back and external cameras are never mirrored (roadmap D19, appendix D Q6 = (b)). A
script that draws on top of a front preview passes `mirror: true` so that its frames match what the user sees.

### Upright frames from the plugin

Plugin roadmap appendix D Q66 (a). Turning a frame upright on the host is a second pass over its pixels on the host's
frame thread, which the system often runs on a slow core between frames: at 640x480 it took 9.5 - 17.4 ms (P95) on
API 28 / 31 devices against 3.3 - 3.6 ms without the turn. CameraX turns the frame during its native YUV to RGBA
conversion at almost no cost, so the host asks the plugin for upright frames:

- Request: `startAnalysis` carries `outputUpright: true` whenever the script wants upright frames (`upright` true, the
  default); with `upright: false` it is false. The key is optional, and a plugin that does not know it ignores it.
- Plugin: with `outputUpright: true` it sets `setOutputImageRotationEnabled(true)` and writes every frame turned
  clockwise by the camera's rotation for the current display rotation. The header carries `appliedRotationDegrees`
  (that rotation, 0 included), `rotationDegrees` 0, and `width` / `height` of the turned frame: the answered size, or
  its sides swapped after a quarter turn. The block keeps `W * H * 4` bytes and its rows stay packed, so a row of a
  swapped frame holds `H * 4` bytes. The size may change during a run when the display turns; the blocks do not.
  Without the key the plugin behaves as before (no `appliedRotationDegrees`, the answered size).
- Host: a frame with `appliedRotationDegrees` is copied at its own size and only mirrored (`mirror: true`); with
  `upright: false` the host turns it back by `360 - appliedRotationDegrees`. A frame without the key is turned and
  mirrored by the host as before. `seq`, the queue, the release protocol (appendix D Q31 / Q33) and the mirror rule of
  D19 are the same either way.

Compatibility (the contract version stays 1, the keys are additions):

| Host | Plugin | Result |
| --- | --- | --- |
| sends `outputUpright` | knows it | the plugin turns, the host mirrors |
| sends `outputUpright` | does not know it | frames in the sensor orientation without `appliedRotationDegrees`; the host turns and mirrors (as before) |
| does not send it | knows it | the plugin does not turn, frames carry no `appliedRotationDegrees`; the host turns and mirrors (as before) |

## Capture

- `capture` answers at once; the plugin takes the picture (`ImageCapture.takePicture` with an in-memory callback),
  writes the JPEG to `cacheDir/captures/<id>.jpg`, opens it read-only, deletes the file and sends
  `onCaptured(jpeg, {byteCount, width, height, rotationDegrees, mirrored, facing})` (roadmap D45).
- The JPEG keeps its EXIF orientation. With `mirror: true` the plugin flips the EXIF orientation horizontally (1 <-> 2,
  3 <-> 4, 5 <-> 6, 7 <-> 8 after rotation) instead of re-encoding, so the decoded image and the written file agree.
  The host always honors EXIF; `rotationDegrees` and `mirrored` of the meta are informational. Where the camera ignores
  `JPEG_ORIENTATION` (seen on the API 24 emulator) the JPEG arrives unrotated with orientation 1: when the capture
  needs a 90 or 270 degree turn and the pixels still have the sensor's shape, the plugin writes that orientation
  before mirroring. A missing 180 degree turn does not change the shape and cannot be told apart (plugin roadmap
  appendix D Q14 = (b)).
- The host reads at most `MAX_CAPTURE_BYTES` (64 MiB): a `byteCount` above it, or more bytes than that behind the
  descriptor, fail with `LIMIT_EXCEEDED` (`limit` = 67108864) before any decoding.
- With the script option `path` (never sent to the plugin, roadmap D13) the host writes the bytes as they are,
  EXIF included, to a hidden file next to the target and renames it over the target; the picture is also decoded for
  the script (plugin roadmap D13, appendix A.5). Without it the host only decodes. Decoding is `BitmapFactory` plus the EXIF transform of orientations
  1 - 8, the result is an ordinary `ImageWrapper` that the script recycles (it is not one-shot).
- `openCaptureUi` (roadmap D15, D31) starts the plugin viewfinder (`FLAG_ACTIVITY_NEW_TASK`; needs the host visible and
  `BIND_ALLOW_ACTIVITY_STARTS`). The result arrives through the same callback: `onCaptured` as above, or `onError` with
  `CANCELLED` when the user closed the viewfinder, which the host turns into a `null` result and never shows to
  scripts. There is no host timeout for the result.

## The viewfinder and `CAMERA_BUSY`

Plugin roadmap D17, D31, appendix D Q7 (a), decided 2026-11-05.

- `holderLabel` of `openSession` (at most 512 characters) names who holds the session; the host sends the path of the
  script. The plugin answers it as `holder` of `CAMERA_BUSY` and of the state keys, and shows it on its viewfinder. It
  is informational only: nothing is looked up by it.
- When the viewfinder holds the camera, `openSession` fails with `CAMERA_BUSY` and `holder` = `pluginUi`
  (`CameraContract.HOLDER_PLUGIN_UI`); the host shows its localized name of the viewfinder.
- When a script session holds the camera, the viewfinder shows "the script `<holder>` is using the camera" with a
  "stop this script" button. Pressing it, the plugin closes the holding session (releases the use cases and the
  buffers), sends `onClosed({reason: pluginUi, holder})` to that session's callback and then opens the camera for the
  viewfinder.
- The host closes the session object (death link, binding lease, mappings, waiting frame) and hands the reason and the
  holder to the script layer unchanged (`CameraSessionClient`). The script layer (roadmap P1.4) delivers the script a
  `close` event with reason `pluginUi` and then stops the script that opened the session. The host finds that script by
  the session it owns, not by the label.

## Limits

| Item | Limit |
| --- | --- |
| Sessions | 1 in the whole plugin (a script session or the viewfinder) |
| Analysis size | 160x120 - 1920x1080 (left out: the settings page of the plugin, 640x480 unless changed) |
| Analysis frame rate | 1 - 60 (left out: the settings page of the plugin, the camera's own rate unless changed) |
| Frame blocks | 3, `width * 4 * height` bytes each, at most 8 294 400 |
| Capture JPEG | 64 MiB |
| `quality` | 1 - 100 (default 95) |
| `focusAt` | 5 s to lock; `focusSize` 0 - 1 (default 0.15); `autoCancelMillis` 0 - 60000 (default 5000) |
| `capture` result / `openSession` answer / other calls | 15 s / 15 s / 10 s |
| Viewfinder result | no limit (the user decides) |
| `holderLabel` | 512 characters |
| `listCameras` | 16 cameras, 64 resolutions per list |
| Error message | 4 KiB of UTF-8 |
| `onDropped` | every 30 plugin drops and at `stopAnalysis` |

All values are in `CameraLimits`; both sides check them and the plugin's answer is authoritative.

## Error codes

| Code | Raised by | Meaning |
| --- | --- | --- |
| `PLUGIN_NOT_INSTALLED` / `PLUGIN_DISABLED` / `HOST_VERSION_TOO_LOW` | host | degraded states, see "Discovery and binding" |
| `PERMISSION_DENIED` | plugin | the plugin lacks `android.permission.CAMERA`; `camera.requestPermission()` opens its permission screen |
| `CAMERA_BUSY` | plugin | another session or the viewfinder holds the camera; `holder` names it |
| `CAMERA_UNAVAILABLE` | plugin | no camera matches `facing` / `cameraId`, or another application holds the camera (`cameraId` names it) |
| `CAMERA_DISABLED` | plugin | the camera may not be used now: no background capability (a session opened while the host is in the background or at the lock screen gets `onError`, then `onClosed` with `policy`), a device policy or the privacy toggle |
| `UI_REQUIRES_FOREGROUND` | plugin, host | `openCaptureUi` or `requestPermission` while the host is not visible |
| `UNSUPPORTED` | host, plugin | the plugin or the camera lacks the feature, the plugin does not speak this contract (see "Discovery and binding"), or the answer carries another `contractVersion` |
| `INVALID_ARGUMENT` | host, plugin | an option is missing, mistyped or outside its range; `limit` carries the bound where one applies |
| `SESSION_CLOSED` | host, plugin | the session was closed, the plugin process died or the binding was lost |
| `TIMEOUT` | host | a call or a capture result did not arrive in time |
| `LIMIT_EXCEEDED` | host, plugin | a result exceeds `CameraLimits` (a JPEG above 64 MiB); `limit` carries the limit |
| `INTERNAL` | host, plugin | anything else, including an unknown code and a malformed answer |
| `CANCELLED` | plugin | the user closed the viewfinder; the host answers `null` and never raises it to scripts |

The host reads `holder`, `cameraId` and `limit` from the error Bundle into `CameraError` (`CameraErrorMapper`); the
script layer exposes them as `details` (roadmap appendix A.4). Inside the host, failures travel as
`CameraPluginException`; `CameraErrorCodes.encode` / `decode` give the `CODE: detail` text of exception messages.

## Status

- Contract version 1, plugin 3-Prism Camera 1.0.0 (roadmap P1.1, 2026-11-05; `STATE_PREVIEW_MIRRORED` added on
  2026-11-06, plugin roadmap appendix D Q11 = (b)). `CameraContractTest` (8 tests) and `CameraAidlOrderTest` (2 tests)
  freeze the literals and the transaction order.
- Host client (roadmap P1.2): `CameraPluginHost`, `CameraSessionClient`, `CameraFrameTransport`,
  `CameraCaptureReceiver` and `CameraErrorMapper` under `core/plugin/camera`, with JVM tests for the frame checks, the
  queue, the pixel transforms and the EXIF orientations. The cross-process mapping of `SharedMemory[]` and the
  temporary-file transport are verified with the plugin's debug build in roadmap P2.2 (`CameraPluginSessionDeviceTest`
  on API 24, 26 and 35 emulators).
- Script API (roadmap P1.4): the module `camera` under `runtime/api/modules/camera` (sessions owned by the
  `RuntimeResourceScope` stage `CAMERA`, `holderLabel` = script path, the stop action of `pluginUi`); Node / Bun
  (roadmap P1.5, host side): `RuntimeCameraBridge` behind the `CAMERA` domain of `NodeBridgeProtocol` and the Bun grant
  `camera.control`. Besides the operation clients the domain answers `frame(sessionId)` and `recycle(image)`, which frees
  a frame or picture this bridge handed out under the camera grant alone (plugin roadmap appendix D Q31 (b),
  `CameraImageHandles`). The runtime facades and the device runs of plugin roadmap appendix A.5 are pending.
- `CameraPluginIds.REQUIRED_HOST_VERSION_CODE` is the first host build with this contract (roadmap D39, P1.3 temporary
  value); roadmap P5.4 replaces it with the build the release depends on. The temporary value is 6641: host
  `VERSION_BUILD` was 6640 when the P1.1 - P1.3 commits landed, and 6640 is also the public 6.8.0 build without them,
  so the first build that can carry them is 6641 (the precedent of the alarm and Java Libraries modules). A local
  debug host stays at 6640 until `VERSION_BUILD` is raised, so device tests of the plugin need a host build with
  `VERSION_BUILD` 6641 (plugin roadmap appendix D Q9).
- Host registration (roadmap P1.3): both discovery tables of `InstalledPluginRepository`, the engine map of the Plugin
  Center, the install wizard (image), the manifest queries of the package and of the CAMERA service.
- The release AAR (`plugin-api/camera-api/build/outputs/aar/camera-api-release.aar`) is copied to the plugin's
  `libs/camera-api.aar` in roadmap P2.1.
