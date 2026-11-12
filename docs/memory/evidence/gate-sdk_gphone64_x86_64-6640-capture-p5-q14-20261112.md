# Memory gate sdk_gphone64_x86_64 (6640) 20261112

- Device: Google sdk_gphone64_x86_64, API 35, serial emulator-5612
- Host: org.autojs.autojs6 versionCode 6640 (6.8.1), debuggable
- Run: sdk_gphone64_x86_64-6640-20261112185740, label capture-p5-q14, 2026-11-12T10:57:40.024588+00:00 -> 2026-11-12T11:09:47.754023+00:00
- Device state at start: {'batteryLevel': 100, 'powered': ['none'], 'wakefulness': 'Awake'}
- PROJECT_MEDIA app-op (ROADMAP Q3): `allow` during S4a normal, S4a force, S4h normal, S4h force, before `default`, afterwards `default`
- Warm-ups 2, iterations 20, poll 10000 ms, force delay 1000 ms, capture on, meminfo phases
- Cell: retained / Java heap MB / native heap MB / script threads / Rhino contexts / live engines (ROADMAP appendix A)
- Thresholds (T1): retained 0, Java <= 2 MB, native <= 4 MB (+1 frame for capture), threads and contexts back to start, engines back to start

| Scenario | Mode | Status | Cell | Reasons |
| --- | --- | --- | --- | --- |
| S4a captureScreen x 20 | N | pass | 0 / +0.08 / +0.48 / +0 / +0 / 0 |  |
| S4a captureScreen x 20 | F | pass | 0 / +0.10 / -4.57 / +0 / +0 / 0 |  |
| S4h a script and its engines.execScript child capturing through one shared session | N | pass | 0 / +0.11 / +0.69 / +0 / +0 / 0 |  |
| S4h a script and its engines.execScript child capturing through one shared session | F | pass | 0 / +0.14 / -4.50 / +0 / +0 / 0 |  |

## Native detail (ROADMAP P3.1)

- Peak: largest rise of the native heap inside a measured run (sampled every 20 ms, before the after-run GC)
- Meminfo: dumpsys meminfo deltas in MB from the end of the warm-ups to the end: Native Heap Pss / Native Heap Alloc / Graphics / Unknown Pss
- Counters: images not recycled (vs start) / open media images at the end / live Mats (vs end of warm-ups)
- Instances: VMDebug instance count deltas from the start: Bitmap / org.opencv.core.Mat / AccessibilityNodeInfo, then AccessibilityNodeInfo against the end of the warm-ups (S7 / S7b fail above +50, ROADMAP P3.4)
- Classes (ROADMAP P4.4), from the end of the warm-ups to the end: loaded classes (Debug.getLoadedClassCount; S8 fails when they grow in most measured runs, one-time steps do not count) / VMDebug java.lang.Class objects / VMDebug DexClassLoader / loaders registered by runtime.loadDex in the host / VMDebug WebView; `-` where unavailable (VMDebug only on API 24 / 28)

| Scenario | Mode | Peak MB | Meminfo MB | Counters | Instances | Classes | Script stats (max) |
| --- | --- | --- | --- | --- | --- | --- | --- |
| S4a | N | +15.33 | +0.80/+0.48/+0.00/+0.01 | +0 / 0 / +0 | -/-/- | +0 / - / - / +0 / - | - |
| S4a | F | +15.14 | -3.63/-4.57/+0.00/+0.02 | +0 / 0 / +0 | -/-/- | +49 / - / - / +0 / - | - |
| S4h | N | +25.22 | +0.81/+0.70/+0.00/+0.02 | +0 / 0 / +0 | -/-/- | +0 / - / - / +0 / - | nullFrames 0, maxSessions 1, maxLeases 2, frames 20, extraSessions 0, childNotJoined 0, childFrames 10 |
| S4h | F | +25.07 | -3.57/-4.50/+0.00/+0.02 | +0 / 0 / +0 | -/-/- | +49 / - / - / +0 / - | nullFrames 0, maxSessions 1, maxLeases 2, frames 3, extraSessions 0, childNotJoined 0, childFrames 3 |

Raw reports: the .json file with the same name (one report per line under `results`).
