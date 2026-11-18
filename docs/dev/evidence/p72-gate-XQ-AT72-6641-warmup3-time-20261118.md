# P7.2 debug gate XQ-AT72 6641: time item after 3 warm-up runs, repeated

- Date: 20261118, device XQ-AT72 (QV710AF65F, API 31), host 6.8.1 (6641, debuggable True), the same install for every round
- Why: 3-Probe Debugger ROADMAP Q214 A (warm-up 1 -> 3 runs, `DebugOffGateDeviceTest.WARM_UP`); with one warm-up run the first gate of P10.2g on this device failed (fib(20) before 73.4, 31.5, 26.4, 26.6, 22.3 ms, after 21.0 ms, x0.79 against the tolerance 0.15)
- Rounds: the full gate (`p72-gate-XQ-AT72-6641-warmup3-20261118.md`), then three runs in a row of `tools/debug/p72_gate.py -s QV710AF65F --skip-jvm --skip-dbp` (guard, hooks, residue, time; their own reports were not kept)
- Verdict: medians after the session against before, tolerance 0.15 (unchanged); no baseline is recorded for this device

| Round | Items | loop(200000) before -> after (ms) | ratio | fib(20) before -> after (ms) | ratio |
| --- | --- | --- | --- | --- | --- |
| full gate | all PASS | 44.9 -> 43.9 | x0.98 | 22.5 -> 21.3 | x0.95 |
| time 1 | all PASS | 43.9 -> 43.7 | x1.00 | 21.8 -> 21.1 | x0.97 |
| time 2 | all PASS | 44.1 -> 43.7 | x0.99 | 38.9 -> 37.4 | x0.96 |
| time 3 | all PASS | 44.0 -> 44.9 | x1.02 | 22.4 -> 21.4 | x0.96 |

## Off runs (ms, after 3 warm-up runs)

| Round | loop before | loop after | fib before | fib after |
| --- | --- | --- | --- | --- |
| full gate | 44.9, 44.0, 45.2, 45.3, 43.8 | 43.6, 46.1, 43.9, 43.5, 43.9 | 28.0, 24.1, 22.5, 20.9, 21.1 | 21.3, 21.5, 21.1, 21.0, 21.5 |
| time 1 | 43.3, 46.1, 45.0, 43.9, 43.3 | 43.4, 47.5, 44.4, 43.7, 43.3 | 27.1, 25.0, 21.8, 21.3, 21.1 | 20.9, 20.9, 21.1, 21.2, 21.1 |
| time 2 | 44.1, 43.6, 44.1, 43.6, 44.9 | 43.7, 43.7, 43.6, 43.5, 43.7 | 43.8, 39.7, 38.9, 37.0, 37.6 | 36.6, 38.1, 37.4, 37.4, 37.5 |
| time 3 | 44.0, 43.7, 43.6, 46.2, 48.3 | 47.1, 43.8, 44.9, 43.7, 45.0 | 27.2, 24.6, 22.4, 21.3, 21.1 | 21.0, 21.6, 21.2, 21.4, 21.5 |

fib(20) of round "time 2" sits at about 38 ms on both sides of the session: the debug host lands on one of a few JIT results per process (as closure / fib of the dbp item, T277); the gate compares within one process, so the ratio stays inside the tolerance.
