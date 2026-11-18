# p72_dbp: data breakpoint hook benchmark of the P7.2 gate

Device side of the items `dbp` and `dbp hits` of `tools/debug/p72_gate.py` (3-Probe Debugger ROADMAP P10.2g). The gate
compiles these sources, dexes them and the two Rhino jars, pushes everything to `/data/local/tmp/p72-dbp`, runs it with
`app_process` and removes it afterwards. No APK is built or installed for it, and the second Rhino jar never goes into an
APK.

| File | Role |
| --- | --- |
| `src/P72DbpBench.java` | driver: one `PathClassLoader` per label over the dexed Rhino jar and the runner, rounds with the modes rotated, one line per run (`RUN <label> <mode> local=... prop=... elem=... closure=... fib=... r=... watched=...`) |
| `src/org/autojs/p72dbp/Runner.java` | runs the workloads once in one mode, configured like AutoJs6 (interpreter, ES6, debug info, instruction observer); m0 no debugger, m1 a minimal debugger without data breakpoints, h the same debugger with a watch on every written location |
| `src/org/autojs/p72dbp/Probe.java` | the minimal debugger (one frame per call on a per-thread stack, one breakpoint table lookup per line, as the probe of 3-Probe P0.2 / P10.1) |
| `src/org/autojs/p72dbp/Watches.java` | mode h: `DataWatches` on the register local `s` of `loopLocal`, property `x`, element 5 of the array and the closure variable `c` of `loopClosure`; the listeners only count. Loaded by name, so the original jar (without `DataWatches`) never links it |
| `workload.js` | local (register local), prop (own data property), elem (dense array), closure (variable of an activation), fib |

## Reading the report

- `B/A m0` of local, prop and elem is the gate: the jar of the checkout (`libs/`, B) against the original jar without the
  hooks (A), no debugger, at most 1 + `--dbp-tolerance` (0.05).
- `A/A` (A2, a second copy of the original jar, against A) is the noise of the method on that device and day. A ratio
  over the tolerance with a large A/A deviation calls for more processes (`--dbp-processes`, `--dbp-rounds`) before any
  conclusion; the control never relaxes the verdict.
- `B/A m1`, closure and fib, and the cost of a hit (`dbp hits`: (h - m1) / writes in us; elem counts every write to the
  watched array, which leaves the dense storage) are recorded only.
- One jar per process: two or three Rhino jars in one process do not compare. On the G8441 (2026-11-18) the jar of the
  second or third class loader ran 1.2x (prop) to 1.6x (all workloads) slower whatever its content, the first one
  never, which points at inline caches of boot classes shared between the loaders.
- Pinned CPUs: the processes run under `taskset` on the CPUs faster than the little cluster (`--dbp-cpus auto`, the
  mask is in the report). Unpinned, the XQ-AT72 ran whole processes on its 2.84 GHz or 2.42 GHz cores (per-process
  medians about 60 or 70 ms, A / A up to 1.14).
- closure and fib: per process the call-heavy loops land in one of a few speed levels (JIT outcome). On the XQ-AT72
  closure took about 110, 230 or 370 ms per process for every jar, the hook-free parent of the hooks included, and the
  level moved with the CPU mask, so their ratios say little about the hooks.

## Original jar

By default the last host jar without the hooks, read from this repository's git history by its blob id
(`libs/org-mozilla-rhino-2_0_0-SNAPSHOT.jar` of `ac71b91fd^`, Rhino fork 4a33ad867, sha256 checked): nothing is committed
for it. Besides the hooks of fork 687816a46 it lacks only the 10 lines of fork Q69 (the tail call branch of
`Interpreter.DoCallByteCode`; the gated loops make no call). Once a later jar swap brings other changes of the
interpreter or the slots, the item measures those too: then build a control from the fork commit of the new jar with the
hooks reverted (an isolated clone of the fork, `git revert` of 687816a46 and of later hook changes,
`gradlew :rhino-all:shadowJar`) and pass it with `--dbp-original-jar`.

## Running by hand

```bash
py -3.12 -I tools/debug/p72_gate.py -s SERIAL --dbp-only
```

`--dbp-only` runs nothing else and needs no host APK (report label `dbp`). Needs `javac` (`JAVA_HOME` first) and `d8` /
`android.jar` of the Android SDK (`sdk.dir` of `local.properties`). The extracted and dexed files are cached in
`build/p72-dbp/`. One run on the G8441 takes about 15 minutes.

---

zh-CN: P7.2 门禁 `dbp` / `dbp hits` 两项的设备端代码 (3-Probe P10.2g). 门禁编译这些源码, 把它们与两份 Rhino jar 转成 dex, 推到
`/data/local/tmp/p72-dbp` 后用 `app_process` 运行, 结束后删除; 不构建也不安装 APK, 第二份 Rhino 不进任何 APK. 读法: m0 下 local / prop / elem
的 B/A 是门槛 (<= 1 + 0.05); A/A 是该设备当天测法的噪声, 超过容差且 A/A 偏差也大时先加进程数或轮数再下结论, 对照不放宽判定; m1, closure, fib
与命中开销只记录. 每个进程只装一份 jar: 同一进程装两三份时, 第二, 第三个类加载器的 jar 无论内容都会慢 1.2 - 1.6 倍. 进程用 taskset 绑到比小核快的
CPU 上 (不绑时 XQ-AT72 的整个进程落在 2.84 或 2.42 GHz 核上, A / A 达 1.14). closure 与 fib 每个进程落在几档 JIT 结果之一 (XQ-AT72 上约
110 / 230 / 370 ms, 与 jar 无关), 不能用来判断钩子. 原 jar 默认按 blob id 从本仓库
git 历史读取 (ac71b91fd^ 的 jar, fork 4a33ad867, 核对 sha256), 与钩子 jar 除钩子外只差 fork Q69 的 10 行; 以后换 jar 带进解释器或槽的其他改动时,
在 fork 隔离克隆里对新 jar 的提交撤销钩子 (revert 687816a46 及之后的钩子改动) 构建对照 jar, 以 `--dbp-original-jar` 传入.
