# Memory gate XQ-AT72 (6640) 20261115

- Device: Sony XQ-AT72, API 31, serial QV710AF65F
- Host: org.autojs.autojs6 versionCode 6640 (6.8.1), debuggable
- Run: XQ-AT72-6640-20261115143205, label issue597-after, 2026-11-15T06:30:54.160891+00:00 -> 2026-11-15T06:33:04.229529+00:00
- Device state at start: {'batteryLevel': 96, 'powered': ['USB'], 'wakefulness': 'Awake'}
- Merged runs: XQ-AT72-6640-20261115143054 (all); XQ-AT72-6640-20261115143205 (S1)
- Warm-ups 2, iterations 20, poll 10000 ms, force delay 1000 ms, capture off, meminfo phases
- Cell: retained / Java heap MB / native heap MB / script threads / Rhino contexts / live engines (ROADMAP appendix A)
- Thresholds (T1): retained 0, Java <= 2 MB, native <= 4 MB (+1 frame for capture), threads and contexts back to start, engines back to start

| Scenario | Mode | Status | Cell | Reasons |
| --- | --- | --- | --- | --- |
| S1 empty script | N | pass | 0 / +0.07 / +0.02 / +0 / +0 / 0 |  |
| S1 empty script | F | pass | 0 / +0.05 / +0.01 / +0 / +0 / 0 |  |
| S17 a script sent with the v1 run command of the dev protocol | N | pass | 0 / +0.06 / +0.05 / +0 / +0 / 0 |  |
| S17 a script sent with the v1 run command of the dev protocol | F | pass | 0 / +0.04 / +0.02 / +0 / +0 / 0 |  |

## Native detail (ROADMAP P3.1)

- Peak: largest rise of the native heap inside a measured run (sampled every 20 ms, before the after-run GC)
- Meminfo: dumpsys meminfo deltas in MB from the end of the warm-ups to the end: Native Heap Pss / Native Heap Alloc / Graphics / Unknown Pss
- Counters: images not recycled (vs start) / open media images at the end / live Mats (vs end of warm-ups)
- Instances: VMDebug instance count deltas from the start: Bitmap / org.opencv.core.Mat / AccessibilityNodeInfo, then AccessibilityNodeInfo against the end of the warm-ups (S7 / S7b fail above +50, ROADMAP P3.4)
- Classes (ROADMAP P4.4), from the end of the warm-ups to the end: loaded classes (Debug.getLoadedClassCount; S8 fails when they grow in most measured runs, one-time steps do not count) / VMDebug java.lang.Class objects / VMDebug DexClassLoader / loaders registered by runtime.loadDex in the host / VMDebug WebView; `-` where unavailable (VMDebug only on API 24 / 28)

| Scenario | Mode | Peak MB | Meminfo MB | Counters | Instances | Classes | Script stats (max) |
| --- | --- | --- | --- | --- | --- | --- | --- |
| S1 | N | +4.47 | -11.07/+0.02/+0.00/+0.00 | +0 / 0 / +0 | -/-/- | +17 / - / - / +0 / - | - |
| S1 | F | +4.47 | +0.97/+0.01/+0.00/+0.00 | +0 / 0 / +0 | -/-/- | +0 / - / - / +0 / - | - |
| S17 | N | +0.09 | +0.23/+0.05/+0.00/+0.00 | +0 / 0 / +0 | -/-/- | +17 / - / - / +0 / - | - |
| S17 | F | +4.49 | +0.70/+0.02/+0.00/+0.00 | +0 / 0 / +0 | -/-/- | +0 / - / - / +0 / - | - |

Raw reports: the .json file with the same name (one report per line under `results`).
