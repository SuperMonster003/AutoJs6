# Rhino 调试回调 spike (3-probe P0.1)

> 3-Probe Debugger ROADMAP P0.1 的 spike 报告 (2026-11-13, 子会话 probe-p0-host), 由 P1.1 入库. 正文保持 spike 时的结论; 之后的拍板与 P1.1 / P1.2 的落实见文末附记.

## 0. 范围与环境

- 被测接口: `org.mozilla.javascript.debug.{Debugger, DebugFrame, DebuggableScript}`.
- Rhino: 宿主 `libs/org-mozilla-rhino-2_0_0-SNAPSHOT.jar`, 宿主 HEAD 8868b863be, jar 最近一次更新在宿主提交 c2f57231aa (2026-11-12), md5 前 12 位 82b7698b27b7. fork 仓库 HEAD 为 66c8c4193.
- 运行模式与宿主 `RhinoJavaScriptEngine.setupContext` 一致: 解释器模式 (`Interpreter`, V1), `VERSION_ES6`, `generatingDebug` 为 true (fork 默认值, 宿主不改).
- 方法:
  - 第 1 项用 JVM 单测 (JDK 21 + JUnit 4.12). 在 Context 上挂一个记录器: `getFrame` 为每个脚本或函数返回一个 DebugFrame, 记录全部回调.
  - 每个用例都检查以下几点:
    - 每帧 `onEnter` 与 `onExit` 次数相等;
    - `onLineChange` 只来自栈顶帧;
    - 行号在 `DebuggableScript.getLineNumbers()` 里;
    - 结束时每个线程的帧栈为空.
  - 在此基础上, 再按场景断言期望的事件序列.
- 第 2, 3 项用真实引擎在真机上做, 见第 5, 6 节.
- 附件 (没有入库, 保存在 3-probe 的看板笔记目录 `debug-core-spike/`; 3 个 `defect*` 用例对应的缺陷已在 fork 里修复, 由 fork 的回归测试接替, 见附记):
  - `DebugCallbackSpikeTest.java`: 18 个用例. 其中 3 个 `defect*` 用例按正确行为断言, 当前失败, 用作缺陷的最小复现与回归测试.
  - `jvm-run-2026-11-13.txt`: 一次运行的完整输出 (Tests run: 18, Failures: 3, 失败的正是 3 个 defect 用例).

## 1. 结论总表

| 场景 | 结论 | 要点 |
|---|---|---|
| 普通函数 | 可用 | 每次进入函数先报一次声明行 (见 2.1); 局部变量通过 onEnter 给出的作用域可见 (非激活帧给的是 `DebugScope`) |
| 闭包 | 可用 | 闭包变量在内层激活对象的父作用域上可见 |
| class 方法, 构造函数, getter, static, 字段初始化, super 调用 | 可用 | 帧名分别为 `Dog` / `Animal` (构造函数), `speak`, `get title`, `create`, 字段初始化器为匿名帧; 没有显式构造函数的类, 隐式构造函数报类声明行 |
| 箭头函数 | 可用 | 赋给变量的箭头函数得到推断名 (`double`, `arrow`), 回调里的箭头函数函数名为空; 单行箭头函数每次调用报一次所在行 |
| generator | 可用 | `gen()` 本身是一对 enter / exit (没有行事件); 每次 `next()` 是一对 enter / exit, 首次恢复先报声明行; 局部变量跨恢复保留; `it.throw()` 在 yield 行报 onExceptionThrown; `it.return()` 以内部异常 `GeneratorClosedException` 报出 (见 4.2) |
| async / await | 可用 (有显示怪癖) | 每次恢复是一对 enter / exit, 行号正确, 局部变量可见; 被 reject 的 await 在等待帧里报 onExceptionThrown, 行号为 await 所在行. 首次调用时同一个 DebugFrame 嵌套进入两次 (见 2.3) |
| eval, `new Function` | 可用 | 每段 eval 文本是独立的顶层脚本, 源名 `<外层源名>#<行>(eval)`, 行号相对 eval 文本; `new Function` 源名 `#<行>(Function)`, 帧名 `anonymous`, 行号相对 Rhino 包装后的文本 (函数体从第 3 行起). 都会触发 `handleCompilationDone`, 带完整源文本 |
| require 的模块 | 可用 | 模块顶层是一帧 (源名为模块路径), 模块里的函数正常; 首次编译触发 `handleCompilationDone`. 宿主进程级编译缓存命中时不触发 (见 7) |
| 异常穿过多帧 | 可用 (有限制) | onExceptionThrown 只在抛出帧调一次, 之后展开的帧只收到 `onExit(byThrow=true)`; 回调里拿不到 "这个异常会不会被捕获" (见 4.1). Java 异常以 `WrappedException` 报出 |
| `debugger` 语句 | 有缺陷 | 缺陷 1: 报的是上一条语句的行号 (见 3.1) |
| 宿主协程 (续体捕获与恢复) | 有缺陷 | 缺陷 2: 恢复时不使用激活对象的帧与顶层脚本帧没有 onEnter, enter / exit 不成对 (见 3.2); 捕获时以 `ContinuationPending` 报 onExceptionThrown (见 4.2) |
| 未按调试信息编译 (`generatingDebug=false`) | 可用 (退化) | 唯一差别是开启尾调用: `return f()` 的调用帧先退出, 被调函数显示为由更外层调用. 宿主默认就按调试信息编译, 所以不受影响 |
| 多 Context: `threads.start`, 定时器, `ui.run` / `ui.post`, `events`, 控件监听 (真机) | 可用 (有两个宿主缺口) | 按引擎绑定挂调试器即可覆盖 (5.2). 缺口: 主线程被别的引擎占用时 `ui.run` / `ui.post` 回调落到别的引擎的调试器 (Q35); 脚本自建 Java 线程里的回调没有调试器 (Q36). 都是宿主 Context 绑定的问题, 与 fork 无关 |
| 运行中途附加 (真机) | 可用 (有限制) | 附加前已编译的函数在附加后的新调用里命中条件断点, 局部变量可见; 附加时在栈上的帧没有回调 (4.3, 6.2) |

## 2. 行为说明 (不是缺陷, 调试核心与文档要照顾)

### 2.1 进入函数先报声明行

- 现象: 每次进入函数, 第一条 `onLineChange` 是函数声明所在行, 然后才是函数体第一条语句. 适用于普通函数, 闭包, generator 首次恢复, async 函数, 模块函数, 附加后新建的帧. 该行在 `getLineNumbers()` 里.
- 对断点: 断在声明行的断点每次调用都命中. 前端在声明行下断点, 效果相当于 "函数入口断点".
- 对单步: "进入" 先停在声明行, 再按一次才到函数体第一行.
- 建议: P1.4 的 stepIn 可以在声明行不停, 直接停到下一行; 断点照常命中. 两种做法都要写进用户文档.

### 2.2 帧名

- 帧名来自 `getFunctionName()`.
- 匿名函数, 回调里的箭头函数, 类字段初始化器的帧名为空. 前端显示时建议写成 `<anonymous>`, 后面附上源名与声明行.

### 2.3 async 函数首次调用的重复帧

- 现象: 调用 async 函数时, 同一个 DebugFrame 对象收到两次嵌套的 onEnter: 一次是外层调用 (创建生成器), 一次是函数体首次运行. 到第一个 await 时再收到两次 onExit.
- 后果: Dim 式实现把 DebugFrame 压栈, 调用栈里会出现两条完全相同的帧.
- 建议: P1.5 构造调用栈时, 合并相邻的同一 DebugFrame. 判断依据是对象身份, 不是函数名.

## 3. 缺陷清单 (需要修 fork 才能完全消除)

### 3.1 缺陷 1: `debugger` 语句的行号

- 最小复现: 用例 `defect1_debuggerStatementLine`.

  ```js
  function f(v) {      // 1
      var w = v + 1;   // 2
      debugger;        // 3
      return w;        // 4
  }
  f(1);                // 6
  debugger;            // 7
  ```

  实际事件: `line f:2`, `debugger f:2`, `line f:4`, ..., `line main:6`, `debugger main:6`. 两处 debugger 前都没有行变化事件.
- 根因: `CodeGenerator.visitStatement` 处理 `Token.DEBUGGER` 时只发 `Icode.DEBUGGER`, 不调 `updateLineNumber(node)`. 上游 Rhino 的写法相同, 这是继承来的问题.
- 影响:
  - P1.3: `debugger` 语句的停止位置, 以及 DAP `stopped(reason: "debugger statement")` 的帧行号, 会指向上一行.
  - P1.4: 从 debugger 停下后单步, 第一步看起来 "原地不动": 下一条语句的行变化把位置从上一行跳到下一行, 跳过了 debugger 所在行.
- 处置选项:
  - (a) 修 fork: 在 `case Token.DEBUGGER:` 里先调 `updateLineNumber(node)` (Parser 已给 KeywordLiteral 设了行号). 改一行, 加回归测试并登记 HOOKS. 约 0.5 天, 含 fork 构建与宿主更新 jar.
  - (b) 调试核心绕开: 在 onDebuggerStatement 里, 从当前行往后找第一个只含 `debugger` 的源码行, 把它当作停止行. 依赖源文本, 遇到同一行多条语句, 压缩代码, TypeScript 源映射时不可靠. 约 0.5 天, 另需写进文档的限制说明.
  - 推荐 (a).

### 3.2 缺陷 2: 续体恢复时 enter / exit 不成对

- 背景: 宿主用 `executeScriptWithContinuations` 运行脚本 (`RhinoJavaScriptEngine.kt:165`, `:216`). 协程 API 用 `captureContinuation` 挂起 (`rhino/continuation/Continuation.kt:60`), 之后用 `resumeContinuation` 恢复.
- 现象:
  - 捕获时, 栈上每一帧都收到 `onExit(byThrow=true)`.
  - 恢复时, `Interpreter` 的续体恢复分支只对 `x.useActivation` 为真的帧调 `enterFrame(..., continuationRestart=true)` (Interpreter.java 约 4376 行).
  - 不使用激活对象的帧 (没有闭包, eval, arguments 的普通函数) 以及顶层脚本帧, 恢复后没有 onEnter, 却照常收到 onLineChange 和 onExit.
- 最小复现:
  - 用例 `defect2_continuationWithoutActivation`: `inner` / `outer` / 脚本帧都不成对.
  - 用例 `defect2_continuationWithActivation`: 两个函数都用激活对象, 只有脚本帧不成对.
- 后果:
  - Dim 的 `ContextData.popFrame` 会下溢 (宿主现有编辑器调试器同样受影响).
  - 恢复后的调用栈缺帧, 这些帧里的断点判定用不到正确的栈顶.
  - 每线程的步进状态 (`stopAtFrameDepth`) 算错: step over / step out 在协程恢复后可能停错或不停.
- 影响: P1.2 的帧栈与线程模型, P1.4 的步进, P1.5 的调用栈.
- 处置选项:
  - (a) 修 fork: 恢复分支的条件改为 `x.useActivation || x.debuggerFrame != null`. `enterFrame` 本身已能处理非激活帧, 会传 `DebugScope`. 加回归测试 (即上面两个用例) 并登记 HOOKS. 约 0.5 天, 含 fork 构建与宿主更新 jar.
  - (b) 调试核心绕开: 收到 line 或 exit 事件, 而该帧不在本线程栈上时, 自动补压. 父帧顺序只能按事件到达顺序推断; 顶层脚本帧恢复后才有事件, 恢复后的第一段时间栈底缺帧. 约 1 天, 另需写进文档的限制说明 ("协程恢复后调用栈可能不完整").
  - 推荐 (a).

## 4. 限制 (接口语义如此, 调试核心按此设计)

### 4.1 "未捕获" 只能在最外层帧判定

- 现象: onExceptionThrown 每次抛出只调一次, 而且只在抛出帧调. 回调里没有 "是否有处理器" 的信息; 展开到有 catch 的帧时也没有回调, 只有该帧之后的 onLineChange (catch 子句所在行).
- 后果: D10 / P1.4 的 "未捕获" 过滤器在 ROADMAP 里定义为 "异常离开最外层脚本帧". 按这个定义, 只能在最外层帧的 `onExit(byThrow=true)` 时停下. 那时内层帧都已展开, 停下时看不到抛出点的局部变量, 调用栈只剩最外层帧.
- 处置选项:
  - (a) 修 fork: 抛出时沿帧链查找异常处理表, 判断是否会被捕获, 通过新的 DebugFrame 默认方法 (例如 `onExceptionThrown(cx, ex, boolean willBeCaught)`) 告诉调试器. 找处理器的逻辑在 `Interpreter.processThrowable` 附近已有雏形, 需要处理 finally, generator, 续体边界, Java 调用夹在中间的帧. 约 1 - 1.5 天, 含测试与 HOOKS 登记.
  - (b) 调试核心绕开, 并在文档说明: 抛出时把 (异常对象, 抛出帧快照: 行号, 帧名, 局部变量的字符串化) 记在线程状态上; 最外层帧 byThrow 退出时停下, 把快照作为异常详情发给前端. 前端看到的抛出位置正确, 但不能在抛出帧里展开变量或求值. 约 0.5 天.
  - 推荐 (b): ROADMAP P1.4 已把未捕获定义为 "离开最外层脚本帧", 停在最外层符合定义, 而 (a) 的处理器查找要覆盖的边界情况多, 风险落在 fork. 如果维护者希望 "未捕获" 停在抛出点 (与 Chrome DevTools 一致), 选 (a).

### 4.2 内部控制流异常也会报给 onExceptionThrown

- `ContinuationPending`: 每次协程挂起都会报, 抛出帧是调用挂起函数的那一行, 随后整栈 byThrow 退出.
- `GeneratorClosedException`: `it.return()` 时报, 遇到 finally 后再报一次, generator 帧 byThrow 退出.
- 调试核心必须把这两类当作非异常: 不停, 不计入未捕获, 不作为异常详情. 宿主自己的控制流异常也同样处理, 例如脚本中断用的异常, 在 P1.4 实现时列全.
- 这一点不需要改 fork.

### 4.3 已在运行的帧不能补挂

- `ACallFrame.debuggerFrame` 在建帧时确定 (final). 运行中途给 Context 设调试器, 只对之后新建的帧生效, 已在栈上的帧 (包括顶层脚本帧和正在循环的函数) 永远没有回调. 详见第 6 节.

## 5. 多 Context 附加 (第 2 项, 真机)

### 5.1 宿主里 Context 的来路 (读码, 克隆 8868b863be)

- 引擎主 Context: `RhinoJavaScriptEngine` 构造时 `enterContext()` (`RhinoJavaScriptEngine.kt:80`), 之后 `init()` 与主脚本都在这个 Context 上跑.
- `threads.start`: `ThreadsModule.start` 把函数包成 `Runnable { RhinoUtils.callFunction(...) }`, 线程是 `TimerThread`, 循环开始时 `engine.enterContext()` (`TimerThread.kt:77`), 循环结束才退出. 子线程里的 setTimeout 回调也在这个 Context 上.
- 定时器, `ui.run` / `ui.post`, `events` 发射器与广播, 控件监听器: 回调都经 `RhinoUtils.callFunction` -> `withRhinoContext`, 当前线程已有 Context 就直接用, 没有才 `engine.enterContext()` (`RhinoUtils.kt` 约 1235 行, `ScriptBridges.useJsContext` 同理).
- `engine.enterContext()` -> `setupContext()` -> `AutoJsContext.bind(engine) { installBinding(cx) }`; 引擎结束时 `release(engine)` 把共用的 Context 重新绑定到本线程最新的另一个引擎 (`installBinding` 再跑一次), 没有引擎时 `clearBinding()`.
- 结论: 在 `installBinding` 末尾按 "该引擎是否被调试" 设置或清除调试器, 就能覆盖经引擎进入的全部 Context, 也能在共用 Context 换绑时跟着换. 探针就挂在这里 (另在 `init()` 开头登记, `clearBinding()` 里清除).
- 读码看出的两个缺口, 由下面的真机场景核实:
  - 主线程已有别的引擎的 Context 时 (例如另一个 ui 脚本正在运行), `withRhinoContext` 直接用它, 不经 `enterContext`, 回调跑在别的引擎的绑定 (和调试器) 下.
  - 脚本自己 `new java.lang.Thread(...)` 并在里面回调 JS (JavaAdapter / InterfaceAdapter) 时, Rhino 经 `ContextFactory.call` 进入, 工厂 `makeContext()` 新建的 AutoJsContext 没有引擎绑定.

### 5.2 真机结果

- 环境: Sony G8441 (Android 9, API 28), 隔离克隆 8868b863be 的 debug 构建, 加只在克隆里的临时探针 `SpikeProbe` (实现 `Debugger`, 挂点见附录 B). 运行器 `run_probe.py rec`, 场景脚本在笔记目录 `debug-core-spike/device/` (未入库). 最后一次运行: `rec: ctx=PASS ui=PASS attach=PASS ctx-shared=PASS hold=PASS`.
- 探针挂点: 在 `installBinding` 末尾按 "该引擎是否被调试" 设置或清除调试器, `clearBinding` 里清除; 引擎 `init()` 开头登记; `doExecution` 开头补登记 (UI 执行要靠这一处, 见下面第 2 条).

| 回调 | 执行线程 | 进了本执行的调试器 | 计数 (enter = exit) |
|---|---|---|---|
| `threads.start` 函数体, 子线程里的 `setTimeout` | `ScriptThread-N[...] (Spawn-k)` | 是 | 各 1 |
| 主脚本 `setTimeout` / `setInterval` | 脚本线程 | 是 | 1 / 3 |
| `ui.run` / `ui.post` (非 ui 脚本) | 主线程 | 是, 前提是主线程的 Context 没被别的引擎占用 (见第 3 条) | 各 1 |
| `events.emitter()` 监听器 | 发射所在线程 (脚本线程与子线程各一次) | 是 | 2 |
| `events.broadcast` 监听器, `events.on('exit')` | 脚本线程 | 是 | 各 1 |
| `async` 函数, Promise executor, `then` 回调 | 脚本线程 | 是 | asyncFn 3 对 (首次调用 + 两次恢复), 行 56 / 57 / 58 / 61 |
| generator | 脚本线程 | 是 | 3 对 |
| ui 脚本: 控件点击监听, `ui.post`, 子线程里的 `ui.run`, `setTimeout`, 顶层脚本 | 主线程 (ui 脚本的脚本线程就是主线程); 子线程 `main (Spawn-0)` | 是 | 点击监听 3 次, 其余各 1 |
| 脚本自建 Java 线程: `new java.lang.Thread(new java.lang.Runnable({run: ...}))` 与 `new java.lang.Thread(function () {...})` | `Thread-N` | **否** (回调确实运行了, 标记文件有记录, 但没有任何帧) | 0 |

- 帧数: ctx 场景共 31 帧, 其中用户帧 30. 另一帧是 `<init>` 顶层脚本, 内置模块函数在运行期间几乎不建帧. 每个场景 problems=0: enter / exit 成对, 行事件只来自栈顶帧, 结束时各线程帧栈为空.

真机上新发现的三点:

1. **UI 执行的源在 `init()` 之后才设.** `ScriptExecuteActivity.prepare` 先调 `engine.init()`, 到 `doExecution` 才 `setTag(TAG_SOURCE, ...)`; 非 UI 执行 (`RunnableScriptExecution`) 在 init 之前就设了. 只在 init 时按源决定是否调试, 会漏掉全部 ui 脚本. 第一次运行时 ui 场景没有任何记录, 在 `doExecution` 开头补登记后 10 帧全部记录 (摘要首行 `armed_at=execute`), 代价是 ui 脚本的 init 前导不在调试器下, 对用户代码没有影响. P1.7 的 "登记为可附加目标" 要放在执行开始时, 或由 `ScriptExecution` 显式传入, 不能依赖 init 时的 `TAG_SOURCE`.
2. **宿主内部求值的辅助脚本也会建帧.** attach 场景的记录里出现源名 `batch-rename-error.js`: `BatchRenameJsErrors` 用 `cx.evaluateString(scope, SOURCE, "batch-rename-error.js", 1, null)` 在脚本作用域里懒求值一段辅助代码. 源名不是路径, 也不在内置模块目录下. justMyCode (P1.4) 与源登记 (P1.6) 要把这类非路径源名归为内部源.
3. **缺口 1 实测: 主线程共用 Context 时串台.**
   - 做法: 先运行 `hold.rec.js` (ui 脚本, 记录模式, 6 s 后退出), 2.5 s 后运行 `ctx-shared.rec.js` (内容同 ctx 场景).
   - 结果: `ctx-shared` 自己的记录里 `uiRunCb` / `uiPostCb` 为 0, 其余回调全部正常. `hold` 的记录里却出现了 `uiRunCb`, `uiPostCb` 和它们调用的 `threadBody`, 源名是 `ctx-shared.rec.js`.
   - 含义: 不只是丢失. 正在调试 B 的前端会收到 A 的帧, 可能在 A 的代码上停下; A 在界面回调里的断点不命中.
   - 原因: `withRhinoContext` 在主线程已有 Context 时直接用, Context 仍绑定着最近进入的引擎 B. 同一原因也让 A 的回调用 B 的 `WrapFactory` (包装 `View` 时用 B 的 runtime), 所以这是宿主已有的潜在问题, 不只关乎调试.
4. **缺口 2 实测: 脚本自建 Java 线程里的回调没有调试器.** 两种写法的回调都运行了, 但没有任何帧. Rhino 经 `ContextFactory.call` 进入, `makeContext()` 新建的 AutoJsContext 没有引擎绑定, 所以也没有调试器 (`WrapFactory` 用的是工厂默认值).

两个缺口的共同挂点 (读码, 供 Q35 / Q36 参考):

- 两种入口最终都经过 `ContextFactory.doTopCall`: fork 的 `JSFunction.call` / `JSScript.exec` 在当前线程没有顶层调用时调用 `ScriptRuntime.doTopCall`, 再到工厂的 `doTopCall` (`JSFunction.java:152`, `JSScript.java:34`). JavaAdapter / InterfaceAdapter 的回调与主线程上的 `ui.run` 回调都是这条路.
- 宿主 `EventLoopContextFactory` 已重写 `doTopCall` 做微任务检查点, 并用 `ScriptEventLoop.of(scope)` 从 `TopLevelScope` 找到所属执行. 同样可以从 `scope` 找到所属引擎: Context 的当前绑定不是它时, 在调用期间临时 `bind(engine)`, 返回后 `release(engine)`. 这一个挂点同时修好两个缺口, 也修正 `WrapFactory` 串用.

## 6. 运行中途附加 (第 3 项)

### 6.1 JVM 结果

- 用例 `attachWhileRunning`: 先运行不挂调试器、`generatingDebug=false` 的脚本, 在 `loop()` 的第二轮迭代里挂调试器.
- 结果:
  - 已在运行的 `loop` 帧与顶层脚本帧: 之后没有任何事件. 断在这两帧里的断点 (例如循环体) 永远不命中.
  - 附加后新建的 `work` 帧 (函数在附加前就已编译): 每次都有 enter / line / exit, 行号正确 (含声明行), 局部变量通过 onEnter 的作用域可见.
  - 附加前编译的代码没有 `handleCompilationDone`. 调试核心拿不到这些源的文本, 要按源名自己读文件或资产.
  - 未按调试信息编译的唯一退化是尾调用 (见第 1 节最后一行).

### 6.2 真机结果

- 场景 `attach.js`:
  - 不挂调试器开始运行. `work(a)` 在附加前已编译, 也已执行过一次.
  - `runningFn` 循环的第二轮调用 `SpikeProbe.attachNow`: 给当前 Context 设调试器, 并把引擎登记为被调试, 之后新进入的 Context 由 `installBinding` 挂上.
  - `work` 第 9 行设条件断点 `typeof b === 'number' && b > 0 && c === undefined`, 只有局部变量可见时才为真.
- 结果:
  - `runningFn` (附加时在栈上) 与顶层脚本帧: 0 帧, 与 4.3 一致.
  - `work`: 附加后进入 7 次. 来源: runningFn 剩下的 2 次, `loop(3)` 3 次, 附加后新建的子线程 1 次, 定时器 1 次. 每次行号 [7, 8, 9, 10]; 条件求值 7 次全为真 (cond=7 cond_true=7 cond_err=0). 已编译函数的断点在附加后命中, 局部变量 (包括尚未赋值的 `c`) 可见.
  - 附加后才开始的调用 (`loop`) 与附加后新进入的 Context (`attachedThread` 所在子线程, `attachedTimer` 所在的定时器回调) 都挂上了.
- 没有覆盖的情况: 附加时其他线程上已进入的 Context (例如已在循环的 `threads.start` 子线程). 那些 Context 不经 `installBinding`, 要由附加方逐个设调试器. Rhino 的 Context 字段不是 volatile, 跨线程设置不保证立即可见. 因此第 7 节第 4 条建议在可调试模式下从建 Context 起挂一个转发调试器, 附加时只切换它指向的会话 (volatile 字段).

## 7. 对 P1.2 及后续条目的建议

1. 源登记要懒: 在 `getFrame(cx, DebuggableScript)` 时按 `getSourceName()` 登记源, 不能只靠 `handleCompilationDone`. 原因:
   - 宿主的 `ProcessWideAssetModuleScriptProvider` 在进程内只编译一次内置模块 (缓存键含 `generatingDebug`).
   - 中途附加前编译的代码也不会再通知.
   - 拿不到源文本时, 按源名读设备文件或资产.
2. 调用栈: 合并相邻的同一 DebugFrame (2.3); 帧名为空时显示 `<anonymous>`.
3. 异常断点: 过滤 `ContinuationPending` / `GeneratorClosedException` 等内部异常 (4.2); "未捕获" 的实现方式按 Q31 的结论.
4. 附加 (P1.7): 已在运行的帧无法补挂 (4.3). 建议在可调试模式 (T8) 下, 新执行从建 Context 起就挂上调试器, 没有前端附加时直接返回. 这样 "附加" 只是把前端接到已在记录的目标上, 正在运行的循环里的断点也能命中. 这种做法的开销就是 P0.2 的 "挂调试器无断点" 状态 (纯 JS 函数调用密集 +50% - 57%, 自动化 API 脚本 5% 以内); 未附加时不建帧则接近 0, 但附加后已在执行的函数里的断点不命中. 两者的取舍登记为 Q37. 挂上的应是一个转发调试器: 附加 / 分离只改它指向的会话 (volatile 字段), 不再跨线程调 `setDebugger` (6.2 最后一条).
5. `setGeneratingDebug(true)` 与 `setOptimizationLevel(-1)` 对宿主是空操作: 前者已是默认值, 只影响尾调用; 后者宿主本来就只用解释器. 可调试模式不需要另外的编译开关, T8 的 "按调试信息编译" 实际只是 "挂调试器".
6. 多 Context (P1.2, T6): 按 "引擎绑定" 挂调试器 (`installBinding` 设置, `clearBinding` 清除, `release` 换绑时跟着换) 就能覆盖 `threads.start`, 定时器, `ui.run` / `ui.post`, `events`, 控件监听, async / generator 的全部 Context (5.2 实测), 不需要在每个回调入口单独挂. 剩下两个缺口 (主线程共用 Context 串台, 脚本自建 Java 线程) 按 Q35 / Q36 的结论处理; 两题都选 (a) 时, 由 `doTopCall` 的临时换绑一并解决.
7. 登记时机 (P1.7): 被调试执行在执行开始时登记 (`doExecution` 或 `ScriptExecution` 传入), 不依赖 `init()` 时的 `TAG_SOURCE` (5.2 第 1 条).
8. 内部源 (P1.4 justMyCode, P1.6): 除内置模块目录外, 非路径的源名 (例如 `batch-rename-error.js`, `<init>`) 也归为内部 (5.2 第 2 条).
9. 线程角色 (P1.2): ui 脚本的 "脚本线程" 就是主线程, `events.emitter()` 监听器在发射线程上同步执行, `events.broadcast` 监听器在脚本线程上. 线程名加角色时按实际线程判断, 不按回调种类推断.

## 附录 A: 复现方法

```bash
# 在宿主仓库 (或隔离克隆) 根目录, 测试源码放回 app/src/test/java/org/autojs/autojs/rhino/debug/
CP="spike-build;libs/org-mozilla-rhino-2_0_0-SNAPSHOT.jar;<junit-4.12.jar>;<hamcrest-core-1.3.jar>"
javac -encoding UTF-8 -d spike-build -cp "$CP" app/src/test/java/org/autojs/autojs/rhino/debug/DebugCallbackSpikeTest.java
java -cp "$CP" org.junit.runner.JUnitCore org.autojs.autojs.rhino.debug.DebugCallbackSpikeTest
```

- 在 Windows 的 Git Bash 下要先 `export MSYS_NO_PATHCONV=1`, 类路径用绝对路径, 否则会报 `NoClassDefFoundError: org/hamcrest/SelfDescribing`.
- fork 修复后, 3 个 `defect*` 用例应全部通过. 也可以把它们移进 fork 的 `rhino/src/test/java/.../tests/` 作为回归测试.

## 附录 B: 真机复现方法

- 文件 (笔记目录 `debug-core-spike/device/`, 未入库):
  - `SpikeProbe.java`: 临时探针, 放到克隆的 `app/src/main/java/org/autojs/autojs/rhino/debug/`. 只对路径含 `/probe-p0/` 的脚本生效: `.rec.js` 记录全部回调, `.m1.js` 挂调试器无断点, `.m2.js` 在 `/*@bp 条件*/` 所在行设条件断点, `.m3.js` 挂调试器但 `getFrame` 总返回 null (Q37 选项 b); `attach.js` 由脚本自己调 `attachNow`.
  - `host-hooks.diff`: 宿主里的 5 行挂点 (`init`, `doExecution`, `installBinding`, `destroy`, `clearBinding`).
  - `scenarios/`: `ctx.rec.js` (第 2 项, 非 ui 脚本), `ui.rec.js` (第 2 项, ui 脚本), `attach.js` (第 3 项), `hold.rec.js` (共用主线程 Context 场景的占用方).
  - `perf/`: P0.2 的三类脚本, 见 `debug-perf-baseline.md`.
  - `run_probe.py`: 推送, 运行, 取回摘要并核对期望. 子命令 `rec`, `perf`, `summarize`, `clean`, `a11y-on`, `a11y-restore`.
- 步骤: 在隔离克隆里放入探针并打上挂点, `assembleAppDebug` 后装到测试机, 然后:

```bash
export MSYS_NO_PATHCONV=1
py -3 run_probe.py --serial <serial> --timeout 60 rec
```

- P0.2: `py -3 run_probe.py --serial <serial> --rounds 5 perf` (默认状态 m0, m1, m2); 补测 m3 用 `--scripts compute --modes m0,m1,m3`.
- 结果文件写在 `/sdcard/Download/probe-p0/` 下 (`*.probe.txt`), 运行器取回到 `out/` 再核对, 不依赖 logcat.


## 附记: 2026-11-13 的拍板与 P1.1 / P1.2 的落实

本节由 P1.1 入库时补写 (子会话 probe-p1-core), 正文各节保持 spike 时的结论. 拍板全文见插件 ROADMAP 附录 F, 派生决策见其第 2 节.

- 缺陷 1 - 3 (第 3 节, 第 4.1 节): 维护者选 Q31.1 (a), Q31.2 (a), Q31.3 (a) 修 fork. 修复由子会话 probe-rhino-fix 在 fork 中完成并换宿主 jar (宿主 jar 8a8faef3b9, fork 4a33ad867); 调试核心按修好后的语义写, 不加绕开代码. 新回调 `DebugFrame.onExceptionThrown(cx, ex, willBeCaught)` 的接入归 P1.4.
- 第 5 节的 Q35 (共用主线程 Context 时回调落到最新 UI 脚本) 与 Q36 (脚本自建 Java 线程的 Context 没有绑定引擎): 维护者选 (a), 在宿主修复, 单独提交 d56f29c444. 做法见 ROADMAP T52: `TopLevelScope` 记下创建它的引擎, `EventLoopContextFactory.doTopCall` 与当前绑定不同时临时绑定该引擎, 调用后恢复. 顶层调用耗时 (G8441, 每次调用的纳秒数, 5 轮中位数): 修前从未绑定该引擎的线程调用 5002, 已绑定的线程 4990; 修后分别为 6365 与 5384, 未绑定线程多出的约 1.4 us 是临时绑定的开销. 设备用例 `TopCallOwnerDeviceTest` 4 例修后全部通过, 修前构建失败 3 例 (回调落到别的引擎, 异常结束了错误的脚本, Java 线程的异常没有结束脚本).
- Q37 (第 4.3 节与 P0.2 基线): 维护者选 (a) 总是建帧. 转发调试器的 `getFrame` 总是返回帧, 未附加时帧回调立即返回; 附加后正在运行的循环里的断点也能命中.
- 调试核心 (与本报告同一提交): 挂点按 ROADMAP T41 (引擎绑定) 实现, 登记时机按 T42, 附加 / 分离按 T44 (每个 Context 一个转发调试器, 只改它指向的会话), 调用栈整理按 T45 的前两项. P1.1 / P1.2 新增的派生决策: T46 (调试开关是租约), T47 (线程角色与名称), T48 (线程 id 与线程列表), T49 (全部暂停与跟随线程), T50 (事件投递), T51 (与编辑器调试器并存). 接口说明写在调研笔记 `debug-core-interfaces.md` (未入库), 设备验收在 `DebugThreadsDeviceTest`.
- 修复后的 jar 在调试核心层面的复核: JVM 用例 `DebugTargetThreadTest` 断言 `debugger` 语句停在它自己的行 (Q31.1), 续体恢复后调用栈仍有被恢复的函数帧, 结束后不留残余帧 (Q31.2).
