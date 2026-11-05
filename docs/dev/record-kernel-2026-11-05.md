# Recording kernel (core/record)

Date: 2026-11-05 (Asia/Taipei). This is item P1.2 (D26) of the 3-Slate Studio
roadmap. The host's screen and audio recording engine moves out of the Node bridge
and becomes the shared kernel `org.autojs.autojs.core.record`. The host's Rhino
modules (P1.3) and the plugin's own copy of the kernel (D41) will build on it. No
Rhino API, plugin release or changelog entry is part of this step.

## Delivered behavior

- ScreenRecorder records H.264 MP4 with an optional AAC track. capture() returns
  the current frame during a recording, with the same size and orientation as the
  screenshot session. A RecordingForegroundLease handles the notification stop.
- AudioRecorder records microphone, playback or mixed audio, with or without a
  screen capture session. M4A uses AAC; WAV uses PCM16 through WavFileWriter. It
  writes a temporary file in the target directory and moves it to the target on
  stop, so nothing is left after a failure or cancel.
- RecordingOptions validates ranges and produces the error messages. channels
  accepts 1 or 2 (Q1 (a)). Playback and mixed tracks default to stereo 48 kHz at
  192 kbit/s; the microphone defaults to mono 48 kHz at 128 kbit/s. If a device
  rejects a stereo AudioRecord, capture falls back to mono and the samples are
  widened to two channels, so the output still has 2 channels.
- maxDuration (0 = no limit, at most 24 h) ends a recording by itself.
  RecordingStopListener receives the reason (stopped, max-duration, max-size,
  cancelled, failed or notification-stop) exactly once, outside the kernel lock.
  stop() is idempotent.
- The Node / Bun bridge keeps its options, messages, defaults (AAC 48 kHz mono at
  128 kbit/s) and result fields; NodeRecordingJson converts them. Node audio-only
  recording now uses AudioRecorder. Two consequences, registered as Q21:
  - The target file is no longer created and truncated at start.
  - A MediaRecorder error reports recorder-error instead of
    recorder-error-<what>-<extra>.

## Physical validation

`py -3.12 -I tools/record/device_recording_check.py -s SERIAL` runs the
following against the debug host and androidTest APKs, then restores
RECORD_AUDIO. With `--app` / `--test` it installs those APKs first; putting the
previous host back is left to the caller.

- The Node recording instrumentation of runtime-node-recording-2026-10-17.md.
- The separate RECORD_AUDIO-denied case.
- RecordingKernelDeviceTest.

Both APKs are debug builds from an isolated clone that contains this kernel
(versionCode 6640).

| Device / suite | Passed | Test time |
| --- | --- | --- |
| Sony XQ-AT72, Android 12/API 31, arm64: Node recording suite | 6 | 83.7 s |
| Sony XQ-DQ72, Android 13/API 33, arm64: Node recording suite | 6 | 85.5 s |
| XQ-AT72: separate RECORD_AUDIO-denied suite | 1 | 5.3 s |
| XQ-DQ72: separate RECORD_AUDIO-denied suite | 1 | 4.7 s |
| XQ-AT72: RecordingKernelDeviceTest | 1 | 13.5 s |
| XQ-DQ72: RecordingKernelDeviceTest | 1 | 15.5 s |

All **16 tests** pass. The test times include the wait for a person to tap each
consent dialog, so they cannot be compared with the October numbers. The XQ-DQ72
debug host did not hit the ART JIT ANR seen on that device before.

RecordingKernelDeviceTest plays a 660 Hz owned fixture tone and records it as
playback audio in three ways. MP4 is a screen recording with an AAC track; M4A
and WAV come from AudioRecorder. Each file is decoded and checked with
MediaExtractor. The peak660 column is the 660 Hz amplitude on the left/right
channel.

| Device | Output | Channels | Sample rate | peak660 L/R | Duration | Size |
| --- | --- | --- | --- | --- | --- | --- |
| XQ-AT72 | MP4 (decoded 2 ch) | 2 | 48000 | 12050 / 12050 | 2667 ms | - |
| XQ-AT72 | M4A | 2 | 48000 | 12050 / 12050 | 2000 ms | 50848 B |
| XQ-AT72 | WAV | 2 | 48000 | 12064 / 12064 | 2000 ms | 384044 B |
| XQ-DQ72 | MP4 (decoded 2 ch) | 2 | 48000 | 12050 / 12050 | 2688 ms | - |
| XQ-DQ72 | M4A | 2 | 48000 | 12050 / 12050 | 2000 ms | 52384 B |
| XQ-DQ72 | WAV | 2 | 48000 | 12064 / 12064 | 2000 ms | 384044 B |

The same test covers two more paths:

- **maxDuration 1500 ms:** onStop receives max-duration after 1555 ms (XQ-AT72)
  and 1538 ms (XQ-DQ72). The files are 1452 ms and 1470 ms long.
- **capture() during the MP4 recording:** returns a 1096x2560 bitmap containing
  the fixture's color on both devices.

### Consent dialogs

Device rule: consent dialogs are not clicked on the maintainer's behalf. The
script therefore passes the instrumentation argument manualConsent=true. The
harness then logs which button to tap and waits up to 120 s for the dialog to
close; it does not click it. The maintainer tapped all 7 dialogs on each device.

The first XQ-DQ72 run passed 1 of 8 tests. Its host had the PROJECT_MEDIA app op
set to allow (state before this session), so Android granted MediaProjection
without a dialog while the harness waited for one. The script now refuses to start
when PROJECT_MEDIA is allow. With `--reset-projection-appop` it sets the op to
default for the run and restores allow at the end. With the maintainer's consent
the rerun used that option and passed 8 of 8. The table above counts only the
rerun.

## Local checks

- The isolated clone builds `:app:assembleAppDebug` and the androidTest APK.
- 33 JVM tests pass:
  - RecordingOptionsTest: 10.
  - Pcm16Test: 5 (replaces ScreenRecordingAudioTest).
  - WavFileWriterTest: 3.
  - NodeRecordingJsonTest: 6.
  - StaticReferenceGuardTest: 9.
- The P1.1 media-studio-api AIDL interfaces are compiled into the APK (dex).

## Delivery and restoration

| Repository | Commit |
| --- | --- |
| Host: P1.1 contract module | `ddc91edf4f` |
| Host: P1.2 recording kernel | `3ef5cec633` |
| Host: device script consent check and this report | this commit |

Only the two named devices are operated. Each one has its original host APK put
back with a matching MD5:

- XQ-AT72: 5935, `b958b465`.
- XQ-DQ72: 6623, `ab53456e`.

The androidTest APK is uninstalled; neither device had it before. RECORD_AUDIO is
granted again on both. PROJECT_MEDIA is allow again on XQ-DQ72, and no
MediaProjection remains on either device. The script deletes the test recordings
and evidence files on the device. No temporary files are pushed. The isolated
clone and the APK copies are removed after this report.

No push, tag, changelog entry or release is made. The changelog is P1.5.
