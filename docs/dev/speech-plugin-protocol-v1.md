# Speech plugin protocol v1

## Purpose

The speech plugin (`AutoJs6-Plugin-Three-Macaw-Speech`, display name 3-Macaw Speech) gives AutoJs6 offline speech
recognition, voice activity detection, wake words and neural speech synthesis on top of sherpa-onnx. AutoJs6 offers it
as the global script object `speech` (alias `$speech`); the host keeps no recognition or synthesis of its own.

Division of work (plugin roadmap D3, D6, D20, D22):

- The plugin records the microphone itself, owns the models (download, import, storage, defaults) and the runtime.
  Audio never crosses Binder as a stream: microphone sessions report text events, files travel as descriptors.
- The host discovers and binds the plugin, checks every script argument and the contract ceilings first, opens the
  script's files itself (read-only inputs, staged outputs) and maps every failure to the script error codes.
- Synthesis for playback goes through the system TTS engine the plugin registers: `speech.speak` is the host `tts` with
  the engine fixed to the plugin package. The Binder contract adds synthesis to a file with progress and cancellation.

The contract lives in the host module `plugin-api/speech-api` (package `org.autojs.plugin.speech.api`); its literals
are frozen by `SpeechContractTest` and its transaction order by `SpeechAidlOrderTest`. The host client is
`core/plugin/speech` (`SpeechPluginHost`, `SpeechSessionProxy`, `SpeechErrorMapper`), the script object
`runtime/api/augment/speech` (`Speech`, `SpeechModels`, `SpeechSession`, `SpeechWakeSession`).

Contract version 2 (plugin roadmap P8.3 and P8.4, D132 - D136, D147 - D151) appends speaker recognition and three
offline analyses (diarization, language identification, audio tagging) without changing any version 1 call; see
"Contract version 2". Everything else in this document is version 1.

## Discovery and binding

| Item | Value |
| --- | --- |
| Capability service | action `org.autojs.plugin.SPEECH`, category `speech` |
| Info service | action `org.autojs.plugin.INFO`, category `three-macaw-speech` |
| Permission | `org.autojs.permission.PLUGIN` (signature) on every exported entry |
| Identity | id `three-macaw-speech`, engine `speech`, variant `default` |
| Package | `io.github.supermonster003.autojs6.plugin.three.macaw.speech` |

Any package that answers the capability query with engine `speech` and variant `default` may be selected; the Plugin
Center lists the official package once, under its INFO identity, and probes it through the capability service.

`PluginInfo.capabilities` carries:

| Key | Type | Meaning |
| --- | --- | --- |
| `requiresHostVersion` | Long | at least 5456 (`SpeechPluginIds.REQUIRED_HOST_VERSION_CODE`, see Status) |
| `speechContractVersion` | Int | 1, the base version; a plugin that implements version 2 keeps 1 here (see "Contract version 2") |
| `speechMaxContractVersion` | Int, optional | the highest version the build implements (2 from 3-Macaw Speech 1.3.0); absent means the base version |
| `speechFeatures` | String array | the features the build implements, a subset of the table below |
| `speechCatalogVersion` | Int | version of the bundled model catalog, 0 before one is bundled |
| `speechMaxPcmSessions` | Int, optional | external PCM sessions per caller, at most 4 |
| `speechTtsEnginePackage` | String, optional | package of the system TTS engine (`speech.speak`), with the feature `ttsSystemEngine` |

`getCapabilities` may add `speechEngineName`, `speechEngineVersion` (the runtime, `sherpa-onnx` / `1.13.8`) and
`speechMicrophoneGranted` (Boolean, the plugin holds `RECORD_AUDIO` right now). 3-Macaw Speech reports
`speechTtsEnginePackage` (its own package) in the `getCapabilities` answer only; `speech.capabilities()` merges both
Bundles and shows it as `ttsEnginePackage`.

| Feature | Unlocks |
| --- | --- |
| `asr` | `recognizeFile`, `openSession` with source `external` |
| `asrStreaming` | `openSession` with source `mic`, the `thenListen` rounds of wake sessions |
| `vad` | `detectVoice` |
| `kws` | `openWakeSession` |
| `tts` | `synthesizeToFile` |
| `ttsSystemEngine` | the system TTS engine of `speechTtsEnginePackage` (see "System TTS engine") |
| `models` | `installModel`, `importModel`, `removeModel`, `setDefaultModel`, `refreshCatalog` |
| `audioDecode` | inputs other than WAV (MP3, AAC, Ogg, FLAC, the audio of video files) for the file calls |
| `speaker` (version 2) | `enrollSpeaker`, `verifySpeaker`, `identifySpeaker`, `listSpeakers`, `removeSpeaker` |
| `diarization` (version 2) | `diarizeFile` |
| `languageId` (version 2) | `detectLanguage` |
| `audioTagging` (version 2) | `tagAudio` |

The host refuses a call whose feature the plugin does not advertise with `PLUGIN_INCOMPATIBLE` before any transaction
(a version 2 feature counts only when the agreed version is 2, `SpeechPeer.supports`);
`getInfo`, `getCapabilities`, `listModels` and `cancelOperation` need no feature. `ttsSystemEngine` guards no Binder
call: the engine is an ordinary Android `TextToSpeechService` that `tts` and `speech.speak` reach through
`TextToSpeech`.

Every binding to the capability service carries `BIND_AUTO_CREATE | BIND_ALLOW_ACTIVITY_STARTS |
BIND_INCLUDE_CAPABILITIES | BIND_IMPORTANT` (`BIND_INCLUDE_CAPABILITIES` from API 29, `BIND_ALLOW_ACTIVITY_STARTS` from
API 34; `AidlPluginHost.bindFlags`), so the plugin process inherits the host's while-in-use capabilities such as the
microphone (roadmap D22) and, while AutoJs6 is visible, may start an activity of its own to start its microphone
foreground service (plugin roadmap P3.1). Sessions and operations hold a dedicated binding for their whole life; short
calls use the pooled binding that idles out after 30 seconds. See "Background microphone" for what the two flags cover.

## Binder interfaces

```java
interface ISpeechPlugin {
    PluginInfo getInfo();
    Bundle getCapabilities();
    Bundle listModels(in Bundle query);
    int installModel(in Bundle request, ISpeechProgressCallback callback);
    void cancelOperation(int opId);
    Bundle removeModel(in Bundle request);
    Bundle recognizeFile(in ParcelFileDescriptor audio, in Bundle options);
    Bundle detectVoice(in ParcelFileDescriptor audio, in Bundle options);
    ISpeechSession openSession(in Bundle options, ISpeechSessionCallback callback);
    ISpeechSession openWakeSession(in Bundle options, ISpeechWakeCallback callback, ISpeechSessionCallback listenCallback);
    int synthesizeToFile(in Bundle request, in ParcelFileDescriptor output, ISpeechProgressCallback callback);
    int importModel(in ParcelFileDescriptor archive, in Bundle request, ISpeechProgressCallback callback);
    Bundle setDefaultModel(in Bundle request);
    int refreshCatalog(ISpeechProgressCallback callback);
    // Contract version 2 (transactions 15 to 22).
    Bundle enrollSpeaker(in ParcelFileDescriptor[] audio, in Bundle options);
    Bundle verifySpeaker(in ParcelFileDescriptor audio, in Bundle options);
    Bundle identifySpeaker(in ParcelFileDescriptor audio, in Bundle options);
    Bundle listSpeakers(in Bundle query);
    Bundle removeSpeaker(in Bundle request);
    int diarizeFile(in ParcelFileDescriptor audio, in Bundle options, ISpeechProgressCallback callback);
    int detectLanguage(in ParcelFileDescriptor audio, in Bundle options, ISpeechProgressCallback callback);
    int tagAudio(in ParcelFileDescriptor audio, in Bundle options, ISpeechProgressCallback callback);
}

interface ISpeechSession {
    void feed(in byte[] pcm16);
    void finish();
    void cancel();
    boolean isActive();
    Bundle snapshot();
    void finishRound(boolean discard);
}

oneway interface ISpeechSessionCallback {
    void onReady(in Bundle info);
    void onPartial(in Bundle result);
    void onFinal(in Bundle result);
    void onEndpoint();
    void onVoiceActivity(in Bundle activity);
    void onWarning(in Bundle warning);
    void onError(in Bundle error);
    void onEnd(in Bundle end);
}

oneway interface ISpeechWakeCallback {
    void onReady(in Bundle info);
    void onWake(in Bundle hit);
    void onWarning(in Bundle warning);
    void onError(in Bundle error);
    void onEnd(in Bundle end);
}

oneway interface ISpeechProgressCallback {
    void onProgress(int opId, long done, long total);
    void onCompleted(int opId, in Bundle result);
    void onFailed(int opId, in Bundle error);
}
```

Transaction codes follow the declaration order: a later version may only append methods and optional keys. Compared
with roadmap appendix C.1, version 1 adds `importModel`, `setDefaultModel`, `refreshCatalog`, the listen callback of
`openWakeSession` and `ISpeechSession.finishRound` (the `thenListen` rounds of roadmap D16). Version 2 appends the
eight methods after `refreshCatalog`; `SpeechAidlOrderTest` freezes all 22.

### Common rules

- Every request Bundle carries `contractVersion` (Int): 1 for the methods of version 1, 2 for the methods of version 2.
  Every answer Bundle and every completion of `ISpeechProgressCallback` carries `contractVersion` as well, the version
  of its request; the host refuses an answer of a version it does not implement with `PLUGIN_INCOMPATIBLE`.
- Bundle answers never are null. A failed call answers `errorCode` and `errorMessage` only (no result keys); the host
  throws the carried error.
- Methods that answer a session or an operation id throw `IllegalArgumentException`, `IllegalStateException` or
  `SecurityException` whose message is `CODE: detail` (`SpeechErrorCodes.encode`); the host decodes it. A message
  without a known code becomes `INTERNAL`.
- Error messages are English and at most 4 KiB of UTF-8; the host truncates longer ones.
- Every request and event Bundle stays below 64 KiB (requests) and 256 KiB (events), measured as the parcel size.
- The Binder main path never loads a model (roadmap D30): `openSession` and `openWakeSession` return at once, the model
  loads on the plugin's own thread and `onReady` (or `onError` + `onEnd`) follows. File calls may load a model and block
  the calling Binder thread; the host calls them from its IO dispatcher.
- Unknown option keys are ignored by the plugin, so a newer host can add optional keys behind a feature.

### Per method

| Method | Thread and duration | Host timeout | Input ceilings | Output | Errors |
| --- | --- | --- | --- | --- | --- |
| `getInfo` | any Binder thread, immediate | 30 s | - | never null | - |
| `getCapabilities` | immediate | 30 s | - | Bundle or null | - |
| `listModels` | immediate (reads the catalog) | 30 s | query keys `kind`, `language`, `installed` | `models` (at most 512 model Bundles) | `INVALID_OPTIONS` |
| `installModel` | returns the operation id at once | none (downloads may take long) | `model`, `acceptLicense` | completion `model` | `MODEL_MISSING` (unknown id), `MODEL_LICENSE_NOT_ACCEPTED`, `MODEL_DOWNLOAD_FAILED`, `MODEL_CHECKSUM_MISMATCH`, `IO_FAILED`, `SESSION_CANCELLED` |
| `cancelOperation` | immediate, unknown ids ignored | 30 s | - | - | - |
| `removeModel` | immediate | 30 s | `model` | `removed` | `MODEL_MISSING`, `SESSION_BUSY` (model in use) |
| `recognizeFile` | blocks until done | 10 min | WAV, 200 MiB, 30 min; `hotwords` 200 | `text`, `segments`, `language`, `durationMillis`, `modelId`, `warnings` | `MODEL_MISSING`, `UNSUPPORTED_FORMAT`, `LIMIT_EXCEEDED`, `ENGINE_FAILED`, `IO_FAILED` |
| `detectVoice` | blocks until done | 10 min | as `recognizeFile` | `segments` (`startMillis`, `endMillis`), `durationMillis` | `UNSUPPORTED_FORMAT`, `LIMIT_EXCEEDED`, `ENGINE_FAILED`, `IO_FAILED` |
| `openSession` | returns at once | 30 s | `maxDurationMillis` 30 min, `hotwords` 200, `feed` 1 MiB | session, events | `SESSION_BUSY`, `PERMISSION_DENIED` (no microphone permission), `MODEL_MISSING` (also as `error` event) |
| `openWakeSession` | returns at once | 30 s | `keywords` 50 | session, events | as `openSession` |
| `synthesizeToFile` | returns the operation id at once | 10 min to each progress and to completion, no limit in total | `text` 8000 characters; output 100 MiB | completion `sampleRate`, `durationMillis`, `modelId`, `speakerId`, `sizeBytes`, `warnings` | `MODEL_MISSING`, `INVALID_OPTIONS`, `LIMIT_EXCEEDED`, `ENGINE_FAILED`, `IO_FAILED`, `SESSION_CANCELLED` |
| `importModel` | returns the operation id at once | none | archive (`tar.bz2` or `zip`) | completion `model` | `INVALID_OPTIONS`, `UNSUPPORTED_FORMAT`, `MODEL_CHECKSUM_MISMATCH`, `IO_FAILED` |
| `setDefaultModel` | immediate | 30 s | `model`, `kind` | `model` | `MODEL_MISSING`, `INVALID_OPTIONS` |
| `refreshCatalog` | returns the operation id at once | 2 min to completion | - | completion `catalogVersion`, `updated` | `IO_FAILED`, `MODEL_CHECKSUM_MISMATCH` (signature) |
| `enrollSpeaker` (v2) | blocks until done | 10 min | 1 to 10 files as `recognizeFile`, 60 s of audio each; `name` 64 | `name`, `samples`, `durationMillis`, `modelId` | `MODEL_MISSING`, `AUDIO_TOO_SHORT`, `UNSUPPORTED_FORMAT`, `LIMIT_EXCEEDED` (also the 51st speaker), `INVALID_OPTIONS`, `ENGINE_FAILED`, `IO_FAILED` |
| `verifySpeaker` (v2) | blocks until done | 10 min | one file, 60 s | `name`, `score`, `matched`, `threshold`, `modelId` | `SPEAKER_NOT_FOUND`, `MODEL_MISSING`, `AUDIO_TOO_SHORT`, `UNSUPPORTED_FORMAT`, `LIMIT_EXCEEDED`, `ENGINE_FAILED`, `IO_FAILED` |
| `identifySpeaker` (v2) | blocks until done | 10 min | one file, 60 s; `topK` 1 to 10 | `name` (absent below the threshold), `score`, `matched`, `threshold`, `candidates`, `modelId` | as `verifySpeaker` except `SPEAKER_NOT_FOUND` |
| `listSpeakers` (v2) | immediate | 30 s | - | `speakers` (at most 50) | - |
| `removeSpeaker` (v2) | immediate | 30 s | `name` | `removed` | `INVALID_OPTIONS` |
| `diarizeFile` (v2) | returns the operation id at once | 10 min to the first progress, between two and to the completion | one file as `recognizeFile`; `speakers` 0 to 20 | completion `segmentStarts`, `segmentEnds`, `segmentSpeakers`, `speakerCount`, `names`, `durationMillis`, `modelId` | `MODEL_MISSING` (also the speaker model), `UNSUPPORTED_FORMAT`, `LIMIT_EXCEEDED` (more than 10000 turns), `INVALID_OPTIONS`, `ENGINE_FAILED`, `IO_FAILED`, `SESSION_CANCELLED` |
| `detectLanguage` (v2) | returns the operation id at once | as `diarizeFile` | one file; `windows` 1 to 60 | completion `language`, `candidates`, `segments`, `durationMillis`, `modelId` | `MODEL_MISSING`, `AUDIO_TOO_SHORT` (no speech), `UNSUPPORTED_FORMAT`, `INVALID_OPTIONS`, `ENGINE_FAILED`, `IO_FAILED`, `SESSION_CANCELLED` |
| `tagAudio` (v2) | returns the operation id at once | as `diarizeFile` | one file; `topK` 1 to 20 | completion `labels`, the timeline arrays with `timeline`, `durationMillis`, `modelId` | `MODEL_MISSING`, `UNSUPPORTED_FORMAT`, `INVALID_OPTIONS`, `ENGINE_FAILED`, `IO_FAILED`, `SESSION_CANCELLED` |

### Resource ownership

- Input descriptors (`recognizeFile`, `detectVoice`, `importModel`) are read-only descriptors of regular files the
  host opened from the script's own paths; the host owns and closes them after the call returns, the plugin duplicates
  what it keeps. The host checks existence, readability, the 200 MiB ceiling and the `RIFF` / `WAVE` header before the
  call, so the plugin never sees a path or a URI. Script PCM (`speech.recognize(int16Array)`) is wrapped into a
  temporary WAV in the host cache and deleted after the call.
- The output descriptor of `synthesizeToFile` is a read-write descriptor of an empty hidden file the host staged next
  to the target (`.speech-<uuid>.wav.part`). The plugin writes a complete WAV (PCM16 at the model's rate) and reports
  completion; the host checks the size and header and renames the file over the target. A failed or cancelled synthesis
  leaves no file at the script's path.
- A session belongs to the host that opened it. The plugin links to the death of the callback Binder and ends the
  session (releasing the microphone and its foreground service) when the host process dies; 3-Macaw Speech stopped
  recording within 0.32 to 0.48 seconds of a killed AutoJs6 (plugin roadmap P3.1). The host links to the death of the
  session Binder and turns the death of the plugin process into one `error` (`SESSION_CLOSED`) and `end` (`error`).
- The plugin has one microphone: at most one microphone session (dictation or wake) runs in the whole plugin, whichever
  host opened it, and a second one fails with `SESSION_BUSY` instead of waiting. External PCM sessions do not use the
  microphone and are counted per calling uid.
- An operation id belongs to the host that started it; the plugin completes or fails it exactly once. The host cancels
  the operation when the script exits or the host timeout elapses, and fails it with `SESSION_CLOSED` when the plugin
  process dies.

## Requests

Recognition and dictation options (`openSession`, `recognizeFile`, `thenListen`):

| Key | Type | Default | Notes |
| --- | --- | --- | --- |
| `model` | String | default model of the kind | id from `listModels` |
| `language` | String | - | hint (`zh`, `en`, `ja`, `ko`, `yue`); bilingual models ignore it |
| `source` | `mic`, `external` | `mic` | sessions only |
| `sampleRate` | Int | 16000 | external PCM is 16 kHz mono PCM16 LE only |
| `vad` | Boolean | true | VAD gating (microphone) or VAD segmentation (offline models) |
| `silenceEndMillis` | Long | 1200 | silence that ends an utterance |
| `maxDurationMillis` | Long | 300000 | at most 1800000; audio time |
| `timeoutMillis` | Long | 15000 | no speech or new text within it ends the session; audio time from the last speech or new text; 0 disables |
| `hotwords` | String array | - | transducer models only; others answer a `warning` |
| `punctuation` | Boolean | true | keep the punctuation the model emits |
| `displayName` | String | - | file name of the input, for diagnostics |
| `timestamps` | Boolean | false | word timestamps on every final segment; version 3 feature `speechTimestamps`, see "Word timestamps" |

`timeoutMillis` and `maxDurationMillis` count the audio the plugin consumed, not the wall clock: a microphone session
runs in real time, an external session times out by the PCM fed to it (a paused feeder never times out), and a busy
recognizer does not shorten a session. Their ends are `end` with reason `timeout` / `maxDuration`.

Wake options (`openWakeSession`): `keywords` (ArrayList of Bundle with `keyword`, optional Float `boost` and
`threshold`; the plugin converts the text to model tokens, roadmap D18), `model`, `minIntervalMillis` (Long, default
1500) and `thenListen` (Bundle of dictation options; absent means hits only).

Voice activity (`detectVoice`): `model`, `vadThreshold` (Float), `minSpeechMillis`, `minSilenceMillis` (Long).

Synthesis (`synthesizeToFile`): `text`, `model`, `speaker` (String: a speaker id or name), `speed` (Double, 0.5 to
2.0), `format` (`wav`). Without `speaker` the plugin uses the model's default speaker (3-Macaw Speech: speaker 3 of
Kokoro multi-lang v1.1, whose speakers 0 to 2 speak English, and speaker 0 of the other models).

Models: `listModels` takes `kind`, `language`, `installed`; `installModel` takes `model` and `acceptLicense`;
`importModel` takes `model` (the id for a model outside the catalog), `kind`, `modelType`, `name`, `languages`,
`acceptLicense` and `displayName`; `removeModel` takes `model`; `setDefaultModel` takes `model` and `kind`.

## Results and events

A recognition result carries `text`, `segments` (ArrayList of Bundle: `startMillis`, `endMillis`, `text`, optional
`language` and `tags` with `emotion` / `event`), `language`, `durationMillis`, `modelId` and `warnings` (ArrayList of
Bundle with `errorCode` / `errorMessage`). With `timestamps` every segment Bundle, and every `onFinal` event, also
carries `wordOffsets`, `wordStarts` and `wordEnds` (see "Word timestamps").

The completion of `synthesizeToFile` carries `sampleRate`, `durationMillis`, `modelId`, `speakerId`, `sizeBytes` and
`warnings` like a recognition result; 3-Macaw Speech warns with `INVALID_OPTIONS` when a model with a single speaker
ignores the requested one. The host reports its own published size as `sizeBytes`.

A model Bundle carries `id`, `kind` (`asr`, `tts`, `kws`, `vad`), `modelType`, `name`, `languages`, `sizeBytes`,
optional `installedBytes`, `installed`, `isDefault`, `recommended`, `version`, `license` (Bundle: `spdx`,
`commercialUse`, optional `noticeUrl`), optional `speakers` and `sampleRate`, and `source` (`catalog`, `imported`).

Session events, in order:

| Callback | Keys |
| --- | --- |
| `onReady` | `sessionId`, `modelId`; `round` on the listen callback |
| `onPartial` | `text` (the current utterance so far), `segmentIndex` |
| `onFinal` | `text`, `segmentIndex`, `startMillis`, `endMillis`, optional `language`, `tags`; `wordOffsets`, `wordStarts`, `wordEnds` with `timestamps` |
| `onEndpoint` | - (an utterance closed; after its `onFinal`, for streaming and offline models alike) |
| `onVoiceActivity` | `active` |
| `onWarning` | `errorCode`, `errorMessage`; the session goes on |
| `onError` | `errorCode`, `errorMessage`; `onEnd` follows with reason `error` |
| `onEnd` | `reason` (`stopped`, `timeout`, `maxDuration`, `cancelled`, `error`), `text` (the whole session); `round` on the listen callback |

Exactly one `onEnd` ends a session; nothing follows it. Offline models (SenseVoice) report `onPartial` per segment,
not per word, and close every segment with `onFinal` + `onEndpoint` like streaming models, so both kinds send the same
events. 3-Macaw Speech closes an utterance after `silenceEndMillis` of silence detected by its VAD or after 20 seconds
of speech. `snapshot` answers `sessionId`, `state` (`pending`, `active`, `ended`), `modelId` and the accumulated
`text`. `finish` flushes the recognizer (a last `onFinal` when text is pending) and ends with `stopped`; `cancel` ends
at once with `cancelled`; both are idempotent. `feed` on a microphone session throws `INVALID_OPTIONS`.

`onWarning` never ends a session. Besides `hotwords` a model ignores, it reports with `PERMISSION_DENIED` that the
microphone is silenced (Android hands the plugin all zero samples) or that the microphone foreground service was refused
(see "Background microphone"). The session keeps running: the audio comes back when the plugin holds the microphone
capability again, for instance when AutoJs6 returns to the foreground, and `timeoutMillis` may end the session in the
meantime. A missing `RECORD_AUDIO` permission is not a warning: `openSession` and `openWakeSession` fail with
`PERMISSION_DENIED` (see "Error codes").

Wake sessions report `onReady`, one `onWake` per hit (`keyword` as the script wrote it, `score`, `timestampMillis`) and
one `onEnd` (`reason`). sherpa-onnx 1.13.8 reports no confidence, so the `score` of 3-Macaw Speech is the trigger
threshold of the keyword that fired (its `threshold`, or the model default). With `thenListen` every hit carries `round`
(0 based) and is followed by one dictation round on the listen callback (`onReady` .. `onEnd` with the same `round`; the
events in between belong to the round of the last `onReady`), after which keyword spotting resumes. The wake and listen
callbacks are separate oneway Binders, so a round's `onReady` may arrive before its hit; the host matches them by
`round`. `finishRound(discard)` ends the current round (a last `onFinal` unless `discard`), `finish` ends the whole wake
session. A wake session, rounds included, is the plugin's one microphone session.

Progress: installs and imports report bytes, synthesis reports characters; `total` may be 0 when unknown. A cancelled
operation fails with `SESSION_CANCELLED`. The host gives a synthesis `SYNTHESIS_TIMEOUT_MS` (10 minutes) from the call
to the first progress, between two progress callbacks and from the last one to the completion, and no limit in total:
3-Macaw Speech reports once per sentence (at most 120 characters), and 8000 characters of AISHELL-3 took 405 seconds on
a Sony G8441 (API 28), where MeloTTS and Kokoro run slower than real time: 1598 characters of Kokoro took 1182 seconds
there (324 seconds of audio, 2026-10-16), past the earlier fixed limit of 10 minutes. Ten minutes without progress
cancel the operation and fail the call with `TIMEOUT`.

## System TTS engine

A plugin with the feature `ttsSystemEngine` registers an Android TTS engine (`TextToSpeechService`) in the package
`speechTtsEnginePackage`. The host neither binds it through the speech contract nor checks its feature: `tts(text,
{ engine })` and `speech.speak` use it through `TextToSpeech` like any engine (plugin roadmap D3, D20).

Voice names (plugin roadmap D19, appendix D Q6 (c)): every installed TTS model contributes one voice per speaker and
language.

- In the speaker's first language the voice is `<modelId>/<speakerId>`, for example `tts.vits.icefall.zh-aishell3/10`;
  this is the name `speech.speak({ model, speaker })` asks for.
- In the model's other languages the same speaker is `<modelId>/<speakerId>/<languageTag>`, for example
  `tts.vits.melo.zh-en/0/en-US`, so every name is unique (Android requires it) and an app that asks for a language by
  locale finds a voice of a bilingual model.
- Locales come from the catalog languages (`zh` -> `zh-CN`, `en` -> `en-US`). A speaker's first language is the
  model's first catalog language, except where 3-Macaw Speech knows better: Kokoro multi-lang v1.1 speakers 0 to 2 are
  English (`en-US` first, with `/0/zh-CN`), speakers 3 to 102 Chinese.
- `getVoices` lists numbered speakers only. `onIsValidVoiceName`, `onLoadVoice` and synthesis also accept a speaker by
  its `speakers.txt` name (`<modelId>/<speakerName>`, AISHELL-3 has names such as `SSB0005`).
- No voice needs the network; quality follows the sample rate (22.05 kHz and more high, 16 kHz normal, less low).

`speech.speak` picks the voice from that list (`TtsSelection.ModelVoice`, `resolveTtsModelVoice`):

| Script options | Voice |
| --- | --- |
| no `model`, `language` (or `locale` / `lang`) | `tts` selects the engine's voice for that language |
| no `model`, no language | the engine's default voice for the language of the text (below) when the engine has it (`TtsSelection.PreferredLanguage`), else the engine's default voice |
| `model`, numeric `speaker` | `<model>/<speaker>`, which must be listed |
| `model`, `speaker` name | `<model>/<name>` set directly; the engine resolves the name or refuses it |
| `model` only | the lowest numbered `<model>/<n>` whose language is `language` (or `locale` / `lang`) when given, else the language of the text (kana `ja`, Hangul `ko`, other Han text `zh`, Latin letters only `en`); the lowest numbered voice when none matches |

So Chinese or mixed Chinese and English text without a speaker reads with Kokoro speaker 3, English text with speaker
0, and the other catalog models use speaker 0. Without a model, Chinese text on a device set to English no longer falls
to the engine's `en-US` default voice: 3-Macaw Speech answers the language with its default voice for it (the default
TTS model first, then the voices in their first language, then the installed order, then the model's default speaker).
Text in a language the engine lacks (Japanese with the 1.0.0 catalog) keeps the engine's default voice instead of
failing. A model the engine lists no voice for fails the `tts` promise (`CONFIGURATION`, "is the model installed?").

## Limits

| Limit | Value |
| --- | --- |
| Microphone sessions (dictation or wake) in the whole plugin | 1 |
| External PCM sessions per calling uid | 4 |
| Bytes of one `feed` | 1 MiB |
| Audio file | 200 MiB, 30 minutes |
| Session length (`maxDurationMillis`) | 30 minutes |
| Synthesis text | 8000 UTF-16 units |
| Synthesized file | 100 MiB |
| Keywords per wake session | 50 |
| Hotwords | 200 |
| Characters of a keyword, hotword, model id or speaker | 128 |
| Models of one `listModels` answer | 512 |
| Error message | 4 KiB UTF-8 |
| Enrolled speakers (version 2) | 50 |
| Recordings of one `enrollSpeaker` | 10 |
| Audio of one speaker recording | 60 seconds, at least 1 second of speech |
| Characters of a speaker name | 64 |
| `identifySpeaker` candidates | 10 (default 3) |
| Request Bundle / event Bundle | 64 KiB / 256 KiB |

The host checks the session length, hotwords, keywords, text length, file size and `feed` size before any transaction
(`LIMIT_EXCEEDED`); the plugin enforces the same ceilings. `SpeechLimits.MAX_MIC_SESSIONS_PER_TOKEN` and
`MAX_PCM_SESSIONS_PER_TOKEN` keep their version 1 names; the plugin counts microphone sessions for the whole plugin and
external sessions per calling uid, as the table says.

## Error codes

`PLUGIN_UNAVAILABLE`, `PLUGIN_DISABLED`, `PLUGIN_INCOMPATIBLE` (host only), `PERMISSION_DENIED` (the plugin has no
microphone permission; as a `warning`, the microphone is silenced or its foreground service was refused),
`MODEL_MISSING`, `MODEL_DOWNLOAD_FAILED`, `MODEL_CHECKSUM_MISMATCH`, `MODEL_LICENSE_NOT_ACCEPTED`, `INVALID_OPTIONS`,
`UNSUPPORTED_FORMAT`, `LIMIT_EXCEEDED`, `SESSION_BUSY` (the plugin's microphone is held by another session of any
host, or the caller already runs 4 external sessions), `SESSION_CLOSED`, `SESSION_CANCELLED`, `ENGINE_FAILED`,
`IO_FAILED`, `TIMEOUT`, `INTERNAL`; version 2 adds `SPEAKER_NOT_FOUND` (the name has no voiceprint) and
`AUDIO_TOO_SHORT` (less than 1 second of speech after voice activity detection); version 3 adds the codes of "Contract
version 3", `MICROPHONE_BUSY` (another app records) among them. The script sees the same codes on `speech.SpeechError`
(roadmap D27).

The user grants the microphone permission in the plugin. Until its home screen does (plugin roadmap P5.1), 3-Macaw
Speech opens the system dialog from `MicrophonePermissionActivity`
(`io.github.supermonster003.autojs6.plugin.three.macaw.speech/.service.MicrophonePermissionActivity`, exported behind
`org.autojs.permission.PLUGIN`, which AutoJs6 holds and adb does not), and the message of `PERMISSION_DENIED` names that
component. A script opens it with `app.startActivity`, for instance:

```js
app.startActivity({
    packageName: 'io.github.supermonster003.autojs6.plugin.three.macaw.speech',
    className: 'io.github.supermonster003.autojs6.plugin.three.macaw.speech.service.MicrophonePermissionActivity',
});
```

The host has no helper of its own for it: the activity is an interim entry of one plugin, not part of contract version
1, and `speech.capabilities().microphoneGranted` already tells a script whether it is needed.

## Background microphone

The plugin records in its own process. Android lets a process record only while it holds the microphone capability:
when it is the top app, when it runs a foreground service of type `microphone`, or when a client that holds the
capability binds it with `BIND_INCLUDE_CAPABILITIES` (API 29+). A process without it reads silenced audio (all zero
samples; `AudioRecordingConfiguration.isClientSilenced()` from API 29). The host binds with
`BIND_INCLUDE_CAPABILITIES`, so the plugin records whenever AutoJs6 itself may: while AutoJs6 is visible, and while it
holds a microphone capability of its own (a bound accessibility service or a foreground service of type `microphone`).

Measured on 2026-10-16 with `test-apps/speech-provider-conformance/run_microphone_probe.py` (AutoJs6 without a
foreground service; `procState/capability` of host and plugin process in brackets):

| Device | AutoJs6 accessibility service | Foreground | Background (HOME) | Screen off |
| --- | --- | --- | --- | --- |
| Sony XQ-AT72, API 31 | bound | audio | audio (both `5/LCMN`) | audio (both `6/LCMN`) |
| OnePlus OPD2413, API 35 | off | audio (`2` / `3`, `LCMNFUA`) | silenced (both `15`, none) | silenced |
| Xiaomi Pad 23046RP50C, API 35 | enabled, never bound | audio (`2` / `3`, `LCMNFUA`) | silenced (both `15`, none) | silenced |

The plugin process always carried the host's capability, and nothing more. API 33 and 36 were not measured.

### The plugin's microphone foreground service

The inherited capability ends when AutoJs6 leaves the foreground. 3-Macaw Speech therefore starts a foreground service
of type `microphone` (with a recording notification) when a microphone session opens and stops it when the session
ends (plugin roadmap P3.1, appendix D Q5 (a)). Android lends that service the microphone only if it starts while the
plugin may record, that is while AutoJs6 is visible or holds the capability itself; from then on the session keeps
recording with AutoJs6 in the background or the screen off.

- Up to API 33 the plugin starts the service from its bound process.
- From API 34 Android refuses a `microphone` foreground service to a process that is only bound by the visible host
  (`SecurityException`; such a process is `BOUND_TOP`, not `TOP`). The plugin opens its transparent, unexported
  `MicrophoneStartActivity` instead, is visible for a moment and starts the service from there (directly, if the
  activity did not come up within 1.5 seconds). Android lets a process in the background open an activity only for a
  visible client that bound it with `BIND_ALLOW_ACTIVITY_STARTS`, so the host binds with that flag from API 34;
  without it the activity is blocked (`BAL_BLOCK`) and the session is silenced as soon as AutoJs6 leaves the foreground.
- A session opened while AutoJs6 is already in the background without a capability cannot gain one: the service starts
  without the microphone (API 33) or is refused (API 34+). The session opens all the same and reports `warning`
  `PERMISSION_DENIED`. Scripts that listen in the background therefore open the session while AutoJs6 is visible, or
  while the AutoJs6 accessibility service is bound.

Measured with `py .python/device_host_scripts.py listen <serial>` of the plugin repository (an AutoJs6 script opens
`speech.listen` while AutoJs6 is visible, a speaker plays speech, 10 seconds each in the foreground, in the background
(HOME) and with the screen off; `procState/capability` of the plugin process in brackets):

| Device | Foreground | Background (HOME) | Screen off |
| --- | --- | --- | --- |
| Sony G8441, API 28 | audio | audio | audio |
| Sony XQ-AT72, API 31 | audio | audio (`4/--MN`) | audio |
| Sony XQ-DQ72, API 33 | audio | audio (`4/--MN`) | audio |
| OnePlus OPD2413, API 35, binding without `BIND_ALLOW_ACTIVITY_STARTS` | audio | silenced (`4/---NFUA`), `warning` | silenced |
| OnePlus OPD2413, API 35 | audio | audio (`4/--MNFUA`) | audio (`4/--MNFUA`) |
| Xiaomi Pad 23046RP50C, API 35 | audio | audio (`4/--MNFUA`) | audio (`4/--MNFUA`) |

The two API 35 rows ran on 2026-10-16 with the host build 5456 that binds with `BIND_ALLOW_ACTIVITY_STARTS`: the
microphone foreground service was in the foreground in all three phases, no activity start of the plugin was blocked
and no `warning` arrived. Before the flag the activity was blocked (`BAL_BLOCK`, caller `BOUND_TOP`) on both. A session
the OnePlus opened 6 seconds after AutoJs6 went HOME (`device_host_scripts.py late`) still had its activity blocked and
its service refused; it reported `warning` `PERMISSION_DENIED` for the refusal and for the silenced audio and ran
silenced until `maxDuration`.

## Script path

`speech` (`runtime/api/augment/speech/Speech.kt`, with the Rhino-free rules in `runtime/api/speech/SpeechScriptArguments.kt`):

- `isAvailable()`, `capabilities()` (`{ contractVersion, features, catalogVersion, engineName, engineVersion,
  ttsEnginePackage, microphoneGranted, packageName, versionName, versionCode }`).
- `listen(options?)` answers a `SpeechSession` as soon as the plugin opened it (events `ready`, `partial`, `final`,
  `endpoint`, `vad`, `warning`, `error`, `end`; properties `id`, `modelId`, `source`, `round`, `startedAt`, `state`,
  `reason`, `isEnded`; methods `stop()`, `cancel()`, `feed(pcm)`, `isActive()`, `result()`). The session keeps the
  script alive until its `end`; the script's exit cancels it silently. `warning` carries `{ code, message }` and leaves
  the session running (`PERMISSION_DENIED` for silenced audio or a refused microphone foreground service).
- `wake(keywords, options?)` answers a `SpeechWakeSession` (`ready`, `wake`, `warning`, `error`, `end`; `stop()`,
  `isActive()`); `wake` carries `keyword`, `score` (the trigger threshold with 3-Macaw Speech) and `timestampMillis`.
  With `thenListen` every `wake` event carries `listen`, the `SpeechSession` of that round, whose `stop()` and
  `cancel()` end the round only.
- `recognize(source, options?)` / `recognizeAsync` take a WAV path or PCM (`ArrayBuffer`, `Int16Array`, `byte[]`, with
  `options.sampleRate`, default 16000); `detectVoice(source, options?)` likewise.
- `synthesize(text, path, options?)` / `synthesizeAsync` answer `{ path, sampleRate, durationMillis, modelId,
  speakerId, sizeBytes, warnings }` (`warnings`: `[{ code, message }]`, empty when the plugin sent none).
- `speak(text, options?)` is `tts(text, options)` with `engine` set to the plugin package, the voice chosen from
  `model` / `speaker` as "System TTS engine" describes and `rate` set to `speed`; `engine`, `voice` and `rate`
  themselves are refused, and with `model` the language keys only steer the speaker choice. It returns the Promise of
  `tts()`. When the plugin package has no TTS engine service (not installed), the Promise is rejected with
  `PLUGIN_UNAVAILABLE` and the missing-plugin message below instead of the `tts` initialization error; the check is a
  package query, the Plugin Center's enabled state does not apply to the system engine.
- `models.list(filter?)`, `models.install(id, { acceptLicense, onProgress })` / `installAsync`,
  `models.importFile(path, options?)`, `models.remove(id)`, `models.setDefault(kind, id)`, `models.getDefault(kind)`,
  `models.refreshCatalog()`.
- `speaker` (version 2, `runtime/api/modules/speech/SpeechSpeaker.kt`): `enroll(name, files, { replace, model }?)` /
  `enrollAsync`, `verify(name, file, { threshold }?)` / `verifyAsync`, `identify(file, { threshold, topK }?)` /
  `identifyAsync`, `list()`, `remove(name)`; see "Contract version 2".

Paths resolve against the script's working directory; URIs are refused. Synchronous forms that may wait (recognition,
synthesis, downloads) refuse the UI thread. Recognized text is never written to the host log (roadmap appendix D Q8).
Without the plugin every call fails with `PLUGIN_UNAVAILABLE` and the localized message
`error_missing_required_plugin_for_module_label` for "3-Macaw Speech".

## Contract version 2

Plugin roadmap P8.3 (D132 - D136) and P8.4 (D147 - D151). Version 2 only appends: the 14 methods of version 1, their
keys and their events stay as they are.

### Negotiation

The host takes the agreed version as `SpeechContract.negotiate(speechContractVersion, speechMaxContractVersion)`: the
smaller of the host's `CONTRACT_VERSION` and the plugin's highest version, or 0 (incompatible) when the base version is
not one the host implements. A plugin that implements version 2 still advertises `speechContractVersion` 1 and adds
`speechMaxContractVersion` 2, stamps each answer with the version of its request and accepts requests of version 1 and
2. Each pairing keeps what it had:

| Host | Plugin | Result |
| --- | --- | --- |
| before version 2 (5456 up to the 6.8.0 development builds without it) | 1.3.0 | the base version 1: every script API of version 1 works, there is no `speech.speaker` |
| version 2 | 1.2.0 and earlier | agreed version 1: the host never calls a version 2 method, `speech.speaker.*` fails with `PLUGIN_INCOMPATIBLE` |
| version 2 | 1.3.0 | agreed version 2 |

Advertising `speechContractVersion` 2 directly would have locked 1.3.0 out of the earlier hosts, whose plugin
validation accepts 1 only.

### Speakers

A voiceprint is the mean of the speaker embeddings of a name's recordings, kept in the plugin's private storage. Only
names, scores, thresholds and counts cross Binder; no call takes or answers an embedding (plugin roadmap D125).

- `enrollSpeaker(audio[], options)`: `name` (String, trimmed, 1 to 64 characters without control characters), `replace`
  (Boolean, default false), `model` (a speaker model id, default the default model of kind `speaker`), `displayNames`
  (String array, the file names, for diagnostics). The plugin embeds every recording (at most 60 seconds each, at least
  1 second of speech) and writes the speaker atomically: all recordings or none. Without `replace` the recordings join
  the name's earlier ones (the mean is weighted by the sample count), with `replace` they take their place. The answer
  carries `name`, `samples` (the name's recordings in total), `durationMillis` (the speech of this call) and `modelId`.
  A 51st name fails with `LIMIT_EXCEEDED`; adding to a name enrolled with another model needs `replace`
  (`INVALID_OPTIONS`).
- `verifySpeaker(audio, options)`: `name`, optional `threshold` (Double, 0 to 1), `displayName`. The answer carries
  `name`, `score` (the cosine similarity of the recording and the voiceprint, -1 to 1), `matched` (`score >=
  threshold`), `threshold` (the one applied: the request's, or the model's default) and `modelId`. An unknown name fails
  with `SPEAKER_NOT_FOUND`.
- `identifySpeaker(audio, options)`: optional `threshold`, `topK` (Int, 1 to 10, default 3), `displayName`. The plugin
  scores the recording against every voiceprint of the default speaker model. The answer carries `candidates`
  (ArrayList of Bundle with `name` and `score`, best first, at most `topK`), `score` (the best one), `matched`, `name`
  (the best candidate, only when it reached the threshold), `threshold` and `modelId`. Without any voiceprint the answer
  has empty `candidates`, no `score` and `matched` false.
- `listSpeakers(query)`: `speakers` (ArrayList of Bundle with `name`, `samples`, `updatedAt` (Long, epoch milliseconds)
  and `modelId`), sorted by name. The query has no keys yet.
- `removeSpeaker(request)`: `name`; the answer's `removed` tells whether a voiceprint was deleted (an unknown name is
  not an error).

The host checks names, file counts, thresholds and `topK` before any transaction (`SpeechScriptArguments`), opens every
recording read-only as for `recognizeFile` and calls the file methods from its IO dispatcher with the file timeout.
Scores reach the script rounded to four decimals.

### Offline analyses

`diarizeFile`, `detectLanguage` and `tagAudio` (features `diarization`, `languageId`, `audioTagging`; plugin roadmap
D147 - D151) take one audio file like `recognizeFile` (at most 200 MiB and 30 minutes; formats other than WAV need
`audioDecode`), return an operation id at once and report through `ISpeechProgressCallback` like `synthesizeToFile`:
`onProgress(opId, done, total)` counts milliseconds of audio and comes at least once every
`SpeechContract.ANALYSIS_TIMEOUT_MS` (10 minutes), the time the host waits for each progress and for the completion; the
whole call has no limit. `cancelOperation` makes the plugin answer `SESSION_CANCELLED` at once; work a native engine
cannot stop finishes in the background and is dropped. Every completion carries `durationMillis` (the decoded audio)
and `modelId` (the model of the call's kind). Lists that may grow long travel as parallel primitive arrays of one length
(D151), which keeps 10000 speaker turns or a 30 minute timeline far below `MAX_EVENT_BYTES`.

- `diarizeFile(audio, options, callback)`: `model` (a `segment` model, default the default one), `speakerModel` (a
  `speaker` model, default the default one; a missing one fails with `MODEL_MISSING`), `speakers` (Int, 0 to 20, 0
  counts them), `threshold` (Float, 0 to 2: the clustering distance, a larger one merges more voices; default the
  plugin's value), `identify` (Boolean, default false), `displayName`. The completion carries `segmentStarts` and
  `segmentEnds` (long[], milliseconds, ascending), `segmentSpeakers` (int[], speakers numbered from 0 in order of first
  appearance), `speakerCount` and, with `identify`, `names` (ArrayList of Bundle with `speaker`, `name` when the closest
  enrolled voiceprint reached its threshold, and `score`; the plugin embeds at most 10 seconds of each speaker's longest
  turns). More than 10000 turns fail with `LIMIT_EXCEEDED`.
- `detectLanguage(audio, options, callback)`: `model` (a `langid` model), `windows` (Int, 1 to 60, default 3),
  `displayName`. The plugin cuts the speech (VAD) into windows of at most 30 seconds and identifies the first `windows`
  of them; the completion carries `language` (the most voted whisper language code; a tie goes to the earliest window),
  `candidates` (ArrayList of Bundle with `language` and `score`, the share of the windows, most voted first) and
  `segments` (one Bundle per window with `startMillis`, `endMillis` and `language`). A file without speech fails with
  `AUDIO_TOO_SHORT`.
- `tagAudio(audio, options, callback)`: `model` (a `tagger` model), `topK` (Int, 1 to 20, default 5), `timeline`
  (Boolean, default false), `displayName`. The plugin scores windows of 10 seconds against the 527 AudioSet labels; the
  completion carries `labels` (ArrayList of Bundle with `label`, `mid`, `score` and the `startMillis` / `endMillis` of
  the label's best window: the `topK` labels with the best scores). With `timeline` it adds `timelineStarts` and
  `timelineEnds` (long[], one per window), `timelineTopK` (the labels per window), `timelineLabels` (int[], `timelineTopK`
  positions per window into `labelNames` / `labelMids`, String[]) and `timelineScores` (float[], their scores).

The host checks the options (`SpeechScriptArguments`) and opens the file read-only before any transaction, refuses a
call whose feature the plugin does not advertise, checks that the parallel arrays have one length and rebuilds the
lists: `segments: [{ startMillis, endMillis, speaker }]` and `timeline: [{ startMillis, endMillis, labels: [{ label,
mid, score }] }]`. Scores reach the script rounded to four decimals.

### Script API

`speech.speaker` (`SpeechSpeaker` on the old layer, `SpeechSpeakerModule` on the module layer):

- `enroll(name, files, options?)` / `enrollAsync`: `files` is a path or an array of 1 to 10 paths (formats as
  `speech.recognize`), `options` `{ replace, model }`; answers `{ name, samples, durationMillis, modelId }`.
- `verify(name, file, options?)` / `verifyAsync`: `options` `{ threshold }`; answers `{ name, score, matched,
  threshold }`.
- `identify(file, options?)` / `identifyAsync`: `options` `{ threshold, topK }`; answers `{ name, score, matched,
  threshold, candidates: [{ name, score }] }`, `name` null below the threshold.
- `list()` answers `[{ name, samples, updatedAt, modelId }]`, `remove(name)` a boolean.

The analyses are functions of `speech` itself, each with an `Async` form and an optional `onProgress(done, total)` in
`options` (milliseconds of audio, on the script thread):

- `diarize(file, options?)` / `diarizeAsync`: `options` `{ model, speakerModel, speakers, threshold, identify }`; answers
  `{ segments: [{ startMillis, endMillis, speaker }], speakers, durationMillis, modelId }`, with `identify` also
  `names: [{ speaker, name, score }]` (`name` null below the threshold).
- `detectLanguage(file, options?)` / `detectLanguageAsync`: `options` `{ model, windows }`; answers `{ language,
  candidates: [{ language, score }], segments: [{ startMillis, endMillis, language }], durationMillis, modelId }`.
- `tag(file, options?)` / `tagAsync`: `options` `{ model, topK, timeline }`; answers `{ labels: [{ label, mid, score,
  startMillis, endMillis }], durationMillis, modelId }`, with `timeline` also `timeline: [{ startMillis, endMillis,
  labels: [{ label, mid, score }] }]`.

The synchronous forms refuse the UI thread like `speech.recognize`; the `Async` forms answer a Promise. A plugin
without the feature of a call (`speaker`, `diarization`, `languageId`, `audioTagging`; 3-Macaw Speech 1.2.0 and earlier,
or a host that agreed on version 1) fails it with `PLUGIN_INCOMPATIBLE`.

## Contract version 3

Plugin roadmap P11.1 (D183 - D195). Version 3 only appends: the methods, keys and events of versions 1 and 2 stay as they
are.

### Negotiation

A plugin that implements version 3 still advertises `speechContractVersion` 1 and raises `speechMaxContractVersion` to
3; the agreed version is negotiated as for version 2. Unlike the features of version 2, a version 3 feature that the
agreed version or the plugin's `speechFeatures` lacks makes the host fail the call with `FEATURE_UNAVAILABLE` at once,
before any transaction (D193): a script never waits for a plugin that cannot answer. The plugin answers the version 3
methods and options it does not implement with the same code, and reads `keepLoaded` and `background` only from
requests stamped with `SpeechContract.CALL_VERSION_3` or later. Host builds before plugin roadmap P15.4 stamped
`openSession` / `openWakeSession` with version 3 only when the request carried one of them; since P15.4 (D274) the host
stamps them with version 3 whenever the agreed version is 3, so the plugin may answer `MICROPHONE_BUSY` to every
dictation and wake session, and with version 1 otherwise. A version 3 request without the version 3 keys reads like
one of version 1. `recognizeFile` keeps its version.

| Host | Plugin | Result |
| --- | --- | --- |
| version 2 (6.8.0) | 1.6.0 | agreed version 2: the host never calls a version 3 method or sends a version 3 key |
| version 3 (6.8.1) | 1.5.0 and earlier | agreed version 2: `speech.prepare`, `speech.release`, `speech.resident.*`, `keepLoaded` and `background` fail with `FEATURE_UNAVAILABLE` |
| version 3 | 1.6.0 builds of P11.1 | agreed version 3 without any version 3 feature: the same `FEATURE_UNAVAILABLE` |
| version 3 | 1.6.0 with the features | agreed version 3: each call works when the plugin lists its feature |
| version 3 | 1.6.x and earlier (no `speechTimestamps`) | the option `timestamps` answers without word timestamps and with a `FEATURE_UNAVAILABLE` warning instead of failing (see "Word timestamps") |
| version 3 | 1.7.0 | agreed version 3 with `speechTimestamps` |
| version 2 (6.8.0) | 1.7.0 | no `pause()` / `resume()` and no `speech.resident.pause()`; `autoYield` fails with `INVALID_OPTIONS`; a busy microphone stays `ENGINE_FAILED` / `PERMISSION_DENIED`, with a message that another app records; the resident wake words still yield to other apps (plugin only) (see "Microphone contention") |
| version 3 | 1.6.x and earlier (no `speechPause` / `speechAutoYield`) | `pause()` / `resume()`, `speech.resident.pause()` / `resume()` and `autoYield: true` fail with `FEATURE_UNAVAILABLE` naming 3-Macaw Speech 1.7.0; `autoYield: false` is not sent; `speech.resident.paused` is false; `get()` has no `paused` / `autoYield`; a busy microphone gives the codes of 1.6.x |
| version 3 | 1.7.0 | agreed version 3 with `speechPause`, `speechAutoYield` and `MICROPHONE_BUSY` |

The three features are `speechPrepare` (`prepare`, `release` and the `keepLoaded` option), `speechResident` (the
resident wake words and their observers) and `speechBackgroundWake` (the `background` option of wake sessions and their
`paused` / `resumed` events). They are not part of the features version 1 or 2 hosts read (D193), and version 3 adds
three error codes: `FEATURE_UNAVAILABLE`, `RESIDENT_UNAVAILABLE` (the resident wake words cannot start: no microphone
permission, no wake model, or the system refused the plugin's foreground service) and `LEASE_NOT_FOUND` (a lease the
caller does not hold). A version 2 host reports them as `INTERNAL`; the plugin sends them only in answers to calls of
version 3.

A fourth feature, `speechTimestamps` (the option `timestamps`, plugin roadmap P15.3, 3-Macaw Speech 1.7.0), came later
without a new contract version (D263). It is the one version 3 feature the host never fails a call for: without it the
call runs as before and only warns (see "Word timestamps"). Plugin roadmap P15.4 (3-Macaw Speech 1.7.0) appends
`speechPause` and `speechAutoYield`, three methods and the code `MICROPHONE_BUSY` to version 3 as well (D273, see
"Microphone contention"), since version 3 had not been released yet. Only host builds of the 6.8.1 development line
between P11.1 and P15.4 report `MICROPHONE_BUSY` as `INTERNAL`.

### Prewarming leases

Loading the engines dominates the start of a dictation or wake session that follows a long idle period or a killed
plugin process (plugin roadmap appendix F, "F9 startup baseline"). A lease keeps the engines of one model loaded past
the idle release of the plugin's settings, until it is released, it expires or the process of its holder dies (D184,
D185); leases of the same engines are counted, and the engines unload when the last one ends and the idle time has
passed.

- `prepare(request, callback)`: `model` (a model id), or the default model of `kind` (`asr` by default, or `kws`) and
  `language`. The plugin loads the engines on its loader thread and answers an operation id at once; the completion of
  `ISpeechProgressCallback` carries `leaseId`, `modelId` and `loadMillis` (0 when the engines were loaded already).
  `cancelOperation` stops the load. The host waits `SpeechContract.PREPARE_TIMEOUT_MS` (2 minutes) for the completion.
  A host Binder token holds at most `SpeechLimits.MAX_LEASES_PER_TOKEN` (16) leases (`LIMIT_EXCEEDED` otherwise).
- `release(request)`: `leaseId`; `LEASE_NOT_FOUND` when the caller does not hold it.
- `keepLoaded` (Int) on `openSession` / `openWakeSession`: minutes from 1 to `SpeechLimits.MAX_KEEP_LOADED_MINUTES`
  (1440), or `SpeechLimits.KEEP_LOADED_UNTIL_RELEASED` (-1); absent or 0 keeps nothing. The session's engines become a
  lease of the caller when it starts, and its `ready` event carries the `leaseId`.

### Resident wake words

The resident wake words are the plugin's own foreground service that listens for a few keywords while no script runs
(plugin roadmap D70, D186 - D189). Version 3 lets the host read and change them:

- `getResident(query)`: `enabled` (Boolean) and `rules` (ArrayList of Bundle in their order, each with `keyword`,
  `action` (`open`, `script`, `broadcast` or `notify`), and for `script` the absolute `script` path and the optional
  `arguments` string).
- `setResident(config)`: `rules` replaces every rule (at most `SpeechLimits.MAX_RESIDENT_RULES` (10); keywords of 1 to
  32 characters, unique after trimming; arguments of at most 1024 characters) and answers like `getResident`. A rule the
  plugin's settings page would refuse fails with `INVALID_OPTIONS`.
- `setResidentEnabled(request)`: `enabled`. Switching on runs the checks of the settings page first
  (`RESIDENT_UNAVAILABLE` or `PERMISSION_DENIED`) and answers `enabled`, `started` and `restartNeeded` (the system
  refused to start the foreground service from the background; the switch is kept and takes effect when the plugin is
  next opened). Switching off stops at once.
- `registerResidentObserver(request, observer)` / `unregisterResidentObserver(observer)`: the plugin calls the oneway
  `ISpeechResidentObserver.onHit(hit)` once per hit, whatever the hit's action (D194), with `keyword`, `matchedText`
  (when more than the keyword was heard), `action` and `timeMillis` (epoch milliseconds), until the observer is
  unregistered or the host process dies. Unregistering an unknown observer is not an error.

A wake session opened with `background: true` (Boolean) yields the microphone to every other microphone session and
resumes after it (D190), reporting `paused` and `resumed` events with a `reason`.

### Word timestamps

Plugin roadmap P15.3 (D256 - D265; what the engines give: `docs/development/asr-timestamps.md` of the plugin). The
option `timestamps` (Boolean, default false) of `openSession`, `recognizeFile` and the `thenListen` rounds of
`openWakeSession` asks for the time of every word of the final results. With it, every segment Bundle of
`recognizeFile` and every `onFinal` event carries three arrays of the same length n >= 1:

- `wordOffsets` (int[]): where each element starts in the Bundle's `text`, in UTF-16 units; the first is 0 and they
  increase strictly. Element i is `text` from its offset to the next one (the last to the end), so the elements joined
  give `text` exactly. An element keeps the space in front of it (D257): `"Hello, world."` gives `"Hello,"` and
  `" world."`.
- `wordStarts` and `wordEnds` (long[]): milliseconds on the time axis of the segment's `startMillis` / `endMillis`,
  within them and never decreasing. A start is the engine's timestamp of the token that carries the element's first
  letter or digit (D259). The engines give start times only, so an end is inferred: the next element's start, the
  segment's `endMillis` for the last one. Times are good to about 0.3 s, enough for subtitles, not for cutting audio at
  a word.

Elements (D258): one per character for CJK ideographs and kana; split at the token boundaries for Thai, Lao, Khmer and
Myanmar; otherwise one per run of letters and digits between spaces (Korean included). A punctuation mark belongs to
the element before it; opening marks, and marks in front of the first letter or digit of a run (`¿`, `¡`), to the one
after it. A run of marks alone between spaces joins the element before it (after it at the start of a segment). A
text without letters or digits is one element with the times of the segment. The plugin aligns the elements with the
engine's tokens by letters and digits (D260: NFKC, case ignored), because the final text may differ from the tokens
(trimmed white space, `punctuation: false`, a punctuation model). `onPartial` carries no timestamps, and a request
without the option answers as before.

Warnings (D261), `FEATURE_UNAVAILABLE`, at most one per cause per result or session: the model gives no timestamps;
a segment's text could not be aligned with its tokens (that segment has no arrays). `recognizeFile` lists them in
`warnings`, sessions send `onWarning`. When a transcript is over `SpeechLimits.MAX_EVENT_BYTES` the plugin drops the
arrays of every segment before it drops segment texts (`LIMIT_EXCEEDED`).

The host (D262, D263) sends `timestamps` only as `true`, only when the agreed version is 3 and the plugin lists
`speechTimestamps`, and without changing the call version of the request; the plugin reads it in requests of any
version. `SpeechBundles` turns the three arrays into `words` (`[{ text, startMillis, endMillis }]`) and drops them;
arrays that do not fit `text` give no `words` and a log line, never an error. With a plugin that lacks the feature
(3-Macaw Speech 1.6.x and earlier) the call runs without `words`, and the host adds a `FEATURE_UNAVAILABLE` warning
that names 3-Macaw Speech 1.7.0: in `warnings` of the transcript, or as a `warning` event when the session starts
(D264). A 6.8.0 host refuses the option before any call (`INVALID_OPTIONS`, `unknown option 'options.timestamps'`).

### Microphone contention

Plugin roadmap P15.4 (D270 - D281; measurements in `docs/development/mic-contention.md` of the plugin). Android lets
several apps record at once: from Android 10 the system silences one of them (the plugin, when it is not the app in
front), and up to Android 9 the second `AudioRecord` fails to start. The plugin tells another app from its own
microphone sessions by the `clientAudioSessionId` of `AudioManager.getActiveRecordingConfigurations()` (it registers
every `AudioRecord` it opens).

- `MICROPHONE_BUSY` (D272): the microphone fails to open, or the plugin is silenced, while a recording session of
  another app is active. Failing to open fails the session (`onError`, then the end); silencing sends one `onWarning`
  per silencing (the session keeps running, and reports again after the next silencing). Without another app the
  plugin keeps `ENGINE_FAILED` / `PERMISSION_DENIED`. The plugin sends the code only to requests stamped with version
  3; to an earlier request it sends the former codes with a message that another app records, because a 6.8.0 host
  shows an unknown code as `INTERNAL`. `SESSION_BUSY` still means a session of the plugin itself.
- `ISpeechSession.pause(request)` / `resume(request)` (feature `speechPause`, D275; appended after the earlier methods,
  locked by `SpeechAidlOrderTest`): only wake sessions answer them, with an empty Bundle or an error Bundle (dictation
  sessions answer `INVALID_OPTIONS`). A paused wake session stops its `AudioRecord` and releases the microphone while
  the plugin's microphone foreground service stays; a running `thenListen` round ends first as by `finishRound(false)`.
  Both are idempotent and do nothing once the session ended. The plugin keeps these holds apart from the arbitration of
  D57 / D190: each wake session has a set of reasons {`script`, `app`}, and it records only while no arbitration pauses
  it and the set is empty. `onPaused` / `onResumed` follow each change between recording and not recording, with the
  reason that caused it: `script` and `app` are new, and a foreground wake session sends them for these two only. A
  session held by `script` yields the microphone to any new session (the script may `speech.listen` after pausing),
  and only its own `resume()` lifts that hold. Keyword spotting restarts after a resume, so audio from before the pause
  never joins a keyword.
- `ISpeechPlugin.setResidentPaused(request)` (feature `speechPause`, D277; appended after `unregisterResidentObserver`):
  `paused` (Boolean) and `holder` (a Binder of the host, one per script); answers `paused`, true while any holder
  pauses. The plugin keeps a set of holders and links to their death, so a dead host lifts its pauses, and the host
  lifts the pause of a script when the script ends. The pause is neither stored nor written to the plugin's switch: it
  ends with the plugin process, and the resident wake words may be paused while they are off (they then start paused).
  `getResident` / `setResident` answer `paused` and `autoYield` as well.
- `autoYield` (Boolean, feature `speechAutoYield`, D278, D279): on `openWakeSession`, whether the session yields the
  microphone while another app records; absent, a background session follows the plugin's switch "Yield the
  microphone while another app records" (on by default) and a foreground one does not yield. On `setResident` it sets
  that switch, which the resident wake words follow. While any wake session yields, the plugin registers an
  `AudioRecordingCallback` (no polling while idle). A session of another app adds the hold `app`, which is lifted 2000
  ms after the last such session ended if none came back. A session that starts or resumes while another app records
  yields at once instead of failing. Dictation (`openSession`), `thenListen` rounds and the plugin's own entries never
  yield. Up to Android 9 the other app cannot even start while the plugin records, so there a session yields only when
  it starts or resumes (D271).

The host (D274, D279, D281) calls the three methods and sends `autoYield: true` only when the plugin lists the feature,
and otherwise fails the call with `FEATURE_UNAVAILABLE`, naming 3-Macaw Speech 1.7.0, before any transaction.
`autoYield: false` asks for what a plugin without the feature does anyway, so the host then leaves the key out instead
of failing; `setResident` with `autoYield` is refused for either value, because the switch would not be stored. The
message of `MICROPHONE_BUSY` is English like every speech message of the host (D280).

### Script API

- `speech.prepare(options?)` / `prepareAsync`: `options` `{ model, language, kind }`; answers `{ leaseId, modelId,
  loadMillis }`. The synchronous form refuses the UI thread like `speech.recognize`.
- `speech.release(leaseId?)`: returns one lease of this script and answers whether the plugin still held it; without an
  id it returns every lease of this script and answers how many the plugin still held (D197).
- `speech.listen` / `speech.wake` take `keepLoaded`: `true` (until released), minutes from 1 to 1440, or `false` / 0 /
  absent (none), at the top level of the options only (a `thenListen` round refuses it, D196); the `ready` event then
  carries `leaseId`. `speech.wake` also takes `background` (Boolean).
- `speech.resident`: `get()` answers `{ enabled, rules }`; `set(config)` takes `{ rules }` or the array of rules (a
  keyword, or `{ keyword, action?, script?, arguments? }`; script paths resolve against the working directory) and
  answers the stored configuration; `enable()` / `disable()` answer `{ started, restartNeeded }`; the `enabled` property
  answers whether the wake words are on and is false, never an error, when the plugin cannot tell; `on('hit', listener)`
  / `off('hit', listener?)` watch the hits `{ keyword, matchedText?, action, timeMillis }` and answer `undefined`, and
  the script stays alive while a listener exists (D198).
- `speech.recognize` / `recognizeAsync`, `speech.listen` and the `thenListen` rounds of `speech.wake` take `timestamps`
  (Boolean): every segment of the transcript, and every `final` event, then carries `words` (`[{ text, startMillis,
  endMillis }]`, see "Word timestamps").
- `speech.wake` takes `autoYield` (Boolean), and its session has `pause()` / `resume()` (reason `script`), which answer
  the session and do nothing once it ended. `speech.resident` has `pause()` / `resume()`, which answer `{ paused }`, and
  the property `paused`, false, never an error, when the plugin cannot tell; `set(config)` also takes `{ autoYield }`
  (alone or with `rules`), and `get()` answers `paused` and `autoYield` with 3-Macaw Speech 1.7.0. The pauses are Rhino
  only: Node.js, Bun and Worker scripts reach `autoYield` but not the pauses (3-Macaw Speech Q202). Another app
  recording reaches scripts as `MICROPHONE_BUSY` (see "Microphone contention").

When a script ends, the host returns every lease it holds, unregisters its observers (D185) and lifts its pause of the
resident wake words (D277). Every call above fails
with `FEATURE_UNAVAILABLE` and a message naming the missing feature or version when the plugin does not offer it, except
`timestamps`, which answers without `words` and with a `FEATURE_UNAVAILABLE` warning.

## Status

Contract version 1, the host client with `BIND_INCLUDE_CAPABILITIES` (and `BIND_ALLOW_ACTIVITY_STARTS` since plugin
roadmap P3.1), the Plugin Center registration (install wizard category Tools) and the script object `speech` are in
place (plugin roadmap P1). `SpeechContractTest`, `SpeechAidlOrderTest`, `AidlPluginHostBindFlagsTest` and the
`Speech*Test` JVM tests cover them, and `SpeechScriptApiTest` runs scripts on devices against the fake provider of
`test-apps/speech-provider-conformance`. 3-Macaw Speech answers the contract with the features `models`, `asr`,
`asrStreaming`, `vad` and `kws` since plugin roadmap P3 and `tts` and `ttsSystemEngine` (with `speechTtsEnginePackage`)
since P4 (not released yet); its `device_host_scripts.py` and `device_tts_run.py` run the host scripts against the real
plugin.
`SpeechPluginIds.REQUIRED_HOST_VERSION_CODE` (5456) is the value of plugin roadmap D28 written in P6.4: the first host
build with every host change of the speech plugin, up to commit `11f75efbe` (`VERSION_BUILD` 3804 + 1652; the P1.3
temporary value was 5451, the build that first shipped this module).
Contract version 2 (plugin roadmap P8.3) adds the eight methods, `speechMaxContractVersion` and `speech.speaker` to the
host for AutoJs6 6.8.0; `SpeechContractTest`, `SpeechAidlOrderTest`, `SpeechScriptArgumentsTest` and
`AugmentDelegatingModulesTest` cover them. 3-Macaw Speech 1.3.0 implements the feature `speaker`; the minimum host stays
5456 (plugin roadmap D122), since the negotiation above keeps every other pairing working.
Plugin roadmap P8.4 defines the keys of `diarizeFile`, `detectLanguage` and `tagAudio` and adds `speech.diarize`,
`speech.detectLanguage` and `speech.tag` (with their `Async` forms); `SpeechContractTest`, `SpeechScriptArgumentsTest`
and `SpeechAnalysisHostTest` cover them, and 3-Macaw Speech 1.3.0 implements the three features.
Contract version 3 (plugin roadmap P11.1) adds the seven methods, `ISpeechResidentObserver`, the options `keepLoaded`
and `background`, the three error codes, `speech.prepare`, `speech.release` and `speech.resident` to the host for AutoJs6
6.8.1; `SpeechContractTest`, `SpeechAidlOrderTest`, `SpeechContractV3HostTest` and `SpeechScriptArgumentsV3Test` cover
them. 3-Macaw Speech 1.6.0 speaks version 3 from P11.1 on and declares the features as P11.2 and P11.3 implement them;
until then it answers the new methods and options with `FEATURE_UNAVAILABLE`.
Plugin roadmap P15.3 adds the feature `speechTimestamps`, the option `timestamps` and the keys `wordOffsets`,
`wordStarts` and `wordEnds` (with the `words` of the script results) to the host for AutoJs6 6.8.1 and to 3-Macaw
Speech 1.7.0.
Plugin roadmap P15.4 adds the code `MICROPHONE_BUSY`, the features `speechPause` and `speechAutoYield`, the methods
`ISpeechSession.pause` / `resume` and `ISpeechPlugin.setResidentPaused`, the keys `autoYield`, `paused` and `holder`, the
pause reasons `script` and `app`, `SpeechWakeSession.pause()` / `resume()` and `speech.resident.pause()` / `resume()` /
`paused` to the host for AutoJs6 6.8.1 and to 3-Macaw Speech 1.7.0; `SpeechContractTest`, `SpeechAidlOrderTest`,
`SpeechMicrophoneHostTest` and `SpeechScriptArgumentsMicrophoneTest` cover the host side. The minimum host stays as it
is (D281).
