# 数据断点评估 (3-Probe P10.1)

> 3-Probe Debugger ROADMAP P10.1 (固定决策 D10) 的评估报告 (2026-11-17, 子会话 probe-data-bp). 只评估, spike 不进 Rhino fork 与宿主; 补丁, 基准脚本与原始结果在 `D:/idea-projects/.claude/boards/notes/3-probe/data-bp-spike/`. 是否实现由维护者在 Q34 拍板 (插件 ROADMAP 附录 F), 本文第 7 节给出选项.

## 0. 范围与环境

- 要回答的问题: 数据断点 ("变量或属性被改写时暂停") 在 fork 的 Rhino 里能不能做, 钩在哪里, 没有用到时慢多少, 被监视的东西怎么标识, DAP 与各层要做什么, 上游有没有, 建议做到什么程度.
- Rhino: 宿主 `libs/org-mozilla-rhino-2_0_0-SNAPSHOT.jar` (sha256 前 16 位 cc9bdd7ad8bcc679, 宿主 8a8faef3b 换入), 来源 fork 提交 4a33ad867. spike 在 fork 的克隆 `E:/.cache/probe-data-bp-rhino` 里做: 改动的类用 javac (JDK 21, `--release 17`) 针对原 jar 编译后覆盖进 jar; 对照组 A 用同一命令重编原始源码, 只差钩子本身.
- 运行模式与宿主一致: 解释器 (V1), `VERSION_ES6`, 指令观察阈值 10000. 宿主只在调试服务开启时 `generatingDebug` 为 true (应用内测量时为 false); 它在解释器里只影响尾调用, 不影响下面的负载.
- 设备: Sony G8441 (BH900ASK9E, Android 9, Snapdragon 845), 与 P0.2 / P7.2 是同一台. 本机 JVM: JDK 21 (HotSpot), 只作参考.

## 1. 结论总表

| 问题 | 结论 |
|---|---|
| 1 钩子位置 | 能做. 所有 JS 数据写入都落在两类地方: 槽 (`StandardSlot.setValue`, 对象属性, 激活对象里的闭包变量, `globalThis` 上的全局变量, 块作用域与顶层的 `let` / `const`) 与解释器寄存器 (不需要激活对象的函数的局部变量, 由 `SETVAR` / `SETVAR1` / `VAR_INC_DEC` 写). 另有三处旁路: `Object.defineProperty` 带 value (`ScriptableObject.setSlotValue` 直接写槽), 数组的密集存储 (`NativeArray.dense`), 常量初始化. Java 对象字段, 类型化数组元素, Map / Set 条目, 访问器属性, 内建属性不能监视 |
| 2 开关与开销 | 推荐写法 (方案 C2): 槽上加一个隐藏属性位 `WATCHED`, 与原有的 `READONLY` 判断合并成一次位测试, 命中后走单独的慢路径; 寄存器在帧上加一个字段, 三条写变量指令各多一次空值判断. G8441 上同进程交替测量, 未开调试与开调试未设数据断点两档相对原 jar 都在 0.96 - 1.04 之间 (测量噪声约 5%), 用过数据断点之后再测也一样. 设了数据断点但不命中: 与开调试持平 (闭包负载 1.10, 其余 0.97 - 1.08). 命中 (每次写都命中, 监听只计数): 寄存器局部变量每次 0.10 - 0.12 us, 对象属性 0.48 - 0.89 us, 闭包变量 1.1 - 1.6 us (前者 app_process, 后者可调试的 debug 宿主内); 被监视的数组离开密集存储, 对它的每次写多 0.5 - 0.6 us. debug 宿主内 (P0.2 的方法) 未启用时与原宿主比 0.97 - 1.00. 两个淘汰写法: 槽的子类替换 (方案 B) 在类加载后即使不设监视也让属性写入慢 18% - 24%, 慢路径内联在 `setValue` 里 (方案 C) 在用过一次之后让属性写入慢约 24% |
| 3 标识与失效 | 对象属性 = 对象 (弱引用) + 键; 寄存器局部变量 = 帧 + 寄存器下标, 帧退出即失效; 闭包变量 = 激活对象 + 名字, 外层函数返回后仍有效; 全局变量 = `globalThis` + 名字; 块作用域 `let` 每次迭代复制作用域时监视跟着复制. 属性被删除, 变成访问器, 对象被回收时失效. 条件与命中次数都适用 (命中次数按写入次数计). 访问类型只建议 write; read / readWrite 要在读路径加钩子 (属性读与 `GETVAR` 比写更热), 不建议做 |
| 4 DAP 与各层 | 契约 v1 已预留全部方法, 特性, 停止原因与字段 (`breakpoints.dataInfo` / `breakpoints.setData`, `data_breakpoints`, `data_breakpoint`), 实现时在 v1 内追加, 不升契约版本, 不改 AIDL. 工作量在 Rhino fork (钩子与测试), 宿主调试核心 (数据断点表, 由变量句柄解析 dataId, 延到下一行事件停下), 调试代理 (宣告特性, 两个方法), 插件 (`supportsDataBreakpoints`, 两个请求, 停止原因 "data breakpoint"), 宿主编辑器调试面板 (P8 的变量树与断点标签). VS Code 扩展不用改代码 (通用调试界面自带 "值更改时中断"), 只改说明 |
| 5 上游 | 上游 (upstream/master 82e0fa065, 2026-11-01) 没有数据断点或 watchpoint 机制, 也没有讨论; 自带 Swing 调试器的 "Watch" 是监视表达式. 钩子全在 fork 里: 约 30 行, 分在 6 个上游文件 (近一年上游改动次数: `Interpreter` 37, `ScriptableObject` 21, `NativeArray` 18, `AInterpreter` 4, `ACallFrame` 3, `StandardSlot` 2), 另有 fork 自己的新文件. 同步负担比 class / async 定制小一个数量级 (HOOKS 合计约 1177 行) |
| 6 建议 | 实现 (推荐): 写入监视覆盖对象数据属性, 数组元素与全部 JS 变量, 1.1.0 阶段, 7 条 (见第 7 节); Q34 的四个选项与数字见第 7.2 节 |

## 2. 钩子位置 (问题 1)

### 2.1 写入路径

读码对象: fork 4a33ad867 (`rhino/src/main/java/org/mozilla/javascript/`). Rhino 2.0 把作用域 (`VarScope`: `ScopeObject`, `DeclarationScope` / `NativeCall`, `LocalScope`, `TopLevel`) 与对象 (`Scriptable`: `ScriptableObject`) 分开, 两者共用槽表 (`SlotMapOwner`).

| 写入种类 | 解释器指令 / 入口 | 落点 | spike 覆盖 |
|---|---|---|---|
| 对象属性 `o.x = v`, `o[k] = v`, `+=`, `++`, 解构目标, `Object.assign`, `Reflect.set` | `SETPROP`, `SETELEM`, `PROP_INC_DEC`, `ELEM_INC_DEC` -> `ScriptRuntime.setObjectProp` / `setObjectElem` -> `ScriptableObject.putImpl` | `slot.setValue` (`StandardSlot.setValue`) | 是 |
| `Object.defineProperty(o, k, {value})`, 类字段定义 | `ScriptableObject.defineOwnProperty` -> `setSlotValue` | 直接写 `slot.value` (在槽表的 compute 里) | 否, 实现时加 1 处 (只记命中, 不在锁内停) |
| 数组元素 | `NativeArray.put(int)` 与 `push` / `fill` / `reverse` / `sort` 等内建 | `dense[]` (有密集存储时), 否则 `super.put` -> 槽 | 是: 设监视时把这个数组转出密集存储 (`dense = null`), 之后都走槽 |
| 不需要激活对象的函数的 `var` / `let` / 参数 (最常见的局部变量) | `SETVAR`, `SETVAR1`, `VAR_INC_DEC` (另有 `SETCONSTVAR*` / `INITCONSTVAR` / `RESETVAR`, 只用于常量与循环里的重置) | 帧的寄存器 `varSource.stack[i]` / `doubleStack[i]` | 是 |
| 闭包变量 (外层函数有内层函数, `arguments`, `eval`, `with` 时整帧用激活对象) | `SETNAME` / `NAME_INC_DEC` -> `ScriptRuntime.setName` | 激活对象 (`NativeCall`) 的槽 | 是 |
| 全局 `var` / 顶层函数 | `SETNAME` -> `TopLevel.put` -> `globalThis` | `globalThis` (`ScriptableObject`) 的槽; `TopLevel` 自己的槽表只放顶层 `let` / `const` | 是 (监视 `globalThis` 上的键) |
| 块作用域 `let` (在循环里被闭包捕获时) | `ENTER_SCOPE` / `SCOPE_REPLACE` (`copyScope` 每次迭代复制槽表) | `LocalScope` 的槽 | 是, 复制时监视跟着复制 |
| `const` | `SETCONSTVAR`, `putConstImpl` | 初始化之后不会再写 | 不需要 (dataBreakpointInfo 给不出 dataId) |
| Java 对象字段 `pt.x = 5` | `NativeJavaObject.put` -> `JavaMembers.put` -> `Field.set` / setter | Java 对象本身 | 否: Java 代码自己的写入看不到, 只钩 JS 的写入会给出不完整的结果 |
| 类型化数组元素, `ArrayBuffer` | `NativeTypedArrayView` 自己的存储 | 缓冲区 | 否 |
| Map / Set 条目, 访问器属性 (getter / setter), 内建属性 (`BuiltInSlot` / `LambdaSlot`, 例如数组的 `length`) | 各自的实现 | 不是普通数据槽 | 否 (访问器可以在 setter 里下普通断点) |

只用解释模式 (宿主 opt = -1) 让范围变小: 编译模式 (`optimizer/Codegen`) 把局部变量放进 Java 局部变量, 要在字节码生成里另加钩子; 宿主不用, 不需要做. InterpreterV2 (上游在发展的另一解释器) 宿主也不用; 将来换用时, 它的 `SetVar` / `SetVar1` / `VarIncDec` 指令类要加同样的判断.

### 2.2 语义核对 (JVM, 推荐写法 C2)

`SemanticsCheck` (附录 A) 在解释模式下逐项核对, 结果 (`results/semantics-C2.txt`):

| 用例 | 结果 |
|---|---|
| 属性 `=`, `+=`, `++`, `Object.assign`, 解构目标 (5 次写) | 5 次命中 |
| `Object.defineProperty(o, 'x', {value: 7})` | 未命中 (spike 没钩, 实现时补) |
| 子对象遮蔽原型上被监视的属性, 再写原型自己 | 只命中原型自己的 1 次 |
| 写一次, `delete`, 再写 | 只命中删除前的 1 次 (监视随旧槽失效) |
| 数组元素: 下标写, `fill`, `reverse`, `sort`, `a[5]++` | 5 次命中, 数组内容正确 |
| 全局 `var` (`g++` 10 次, `g = 100`, `globalThis.g = 101`) | 12 次命中 (监视在 `globalThis` 上) |
| 闭包变量 (`var c = 0`, 内层函数 `c++` 4 次, `c = 10`) | 6 次命中 |
| 寄存器局部变量 (`var s = 0`, `s++`, `s += 2`, `[s] = [7]`, `for (s of [1, 2])`) | 6 次命中 |
| 块作用域每次迭代复制 (`copyScope`) 后写副本与原件 | 2 次命中 |
| Java 字段 (`java.awt.Point.x`), `Int32Array` 元素 | 不可监视 |

## 3. 可开关钩子与开销 (问题 2)

### 3.1 三种写法

| 写法 | 槽 | 寄存器 | 结论 |
|---|---|---|---|
| B: 子类替换 | 设监视时把 `StandardSlot` 换成 `WatchSlot` (覆写 `setValue` 与 `copySlot`) | 帧字段 `ACallFrame.dataWatches`, 三条写变量指令写完后 `if (frame.varSource.dataWatches != null)` | 淘汰: `WatchSlot` 类加载后, 即使没设任何监视, 属性写入也慢 18% - 24% (三次独立测量, 第 3.3 节); 原因没有查清 (推测是 ART 对 `StandardSlot` 的类层次分析或内联判断变了) |
| C: 隐藏属性位 | `StandardSlot.attributes` 的 0x4000 位 `WATCHED` (对外的 `getAttributes` 去掉它), `setValue` 开头的 `READONLY` 判断改为同时判断 `READONLY` 与 `WATCHED` 两位, 命中分支内联在 `setValue` 里 | 同 B | 淘汰: 没用过时与原 jar 持平, 用过 (命中 20 万次) 之后属性写入慢约 24% |
| C2: 同 C, 慢路径移出 | `setValue` 只多一个合并的位测试, 命中与只读都转到单独的 `setValueSpecial` | 同 B | 推荐: 没用过, 用过之后, 开调试时都测不出差别 |

C2 的监视登记: 槽到监视项的弱键表 (`WeakHashMap`, 只在命中时查); 复制槽 (`copySlot`, `copyScope`, 槽表扩容) 时复制构造函数看到 `WATCHED` 就把新槽也登记到同一监视项. 帧字段只在设了寄存器监视的帧上非空 (`Entry[]`, 长度为寄存器数).

### 3.2 测量方法

- 负载 (`harness/js/databp-core.js`, 每次运行依次计时, 开始前一次 gc):
  - local: `loopLocal(200000)`, 与 P0.2 的 compute_loop 相同的循环 (`s += i % 7`, 每次迭代写两个寄存器变量).
  - prop: `loopProp(o, 200000)`, `o.x = i`.
  - elem: `loopElem(a, 200000)`, `a[i & 1023] = i` (1024 个元素的密集数组).
  - closure: `loopClosure(100000)`, 内层函数 `c++` 写外层的闭包变量.
  - fib: `fib(20)`, 21 891 次调用, 没有被监视的写入 (看帧对象多一个字段的影响).
- 状态: m0 不挂调试器; m1 挂一个最小调试器 (同 P0.2 的 SpikeProbe: 每帧一个 DebugFrame, 进出每线程帧栈, 每个行事件查一次断点表), 不设数据断点; m2 在 m1 上监视 "别的" 目标 (同一函数里另一个寄存器变量 `t`, 同一激活对象里另一个变量, 另一个对象的 `x`, 另一个数组的元素), 永不命中; m3 监视正在写的目标 (`s`, `c`, `o.x`, `a[5]`), 每次写都命中, 监听器只计数 (相当于条件为假或命中次数未到的断点).
- 设备上的主测量用 `app_process` (同进程装两份 Rhino, 各自一个 `PathClassLoader`, 交替运行; 驱动 `DalvikBench`): 对照组 A 与钩子组同进程, 同一时段, 消去进程与日间漂移 (P7.2 记录的日间漂移 12% - 15%). 每轮 A / 钩子组的先后与模式顺序轮换, 先热身后计, 取中位数. `app_process` 的 ART 不是可调试进程, 绝对耗时与 debug 宿主不同 (A 的 m0 local 89 - 99 ms, P0.2 debug 宿主 104 ms); 第 3.4 节另在 debug 宿主内按 P0.2 的方法测了一遍.
- 门槛沿用 P0.2 (单列超过 30% 的场景) 与 P7.2 (调试关闭时与基线比 0.20, 会话前后比 0.15).

### 3.3 结果 (G8441, app_process, 中位数之比)

钩子组 / 对照组 A, 同进程:

| 测量 | 写法 | 状态 | local | prop | elem | closure | fib |
|---|---|---|---|---|---|---|---|
| run4 (分段, 8 轮) | C2 | m0 (从未设监视) | 1.00 | 1.02 | 1.02 | 1.00 | 1.04 |
| run4 | C2 | m0 (设过监视并命中 20 万次之后) | 0.99 | 1.02 | 1.01 | 1.02 | 0.96 |
| run4 | C2 | m1 (从未设监视) | 1.03 | 1.01 | 1.02 | 0.98 | 1.00 |
| run4 | C2 | m1 (用过之后) | 0.99 | 1.02 | 1.03 | 0.98 | 0.92 |
| run3 (轮换, 12 轮, 只跑 m0 / m1) | C | m0 / m1 | 1.05 / 1.01 | 0.98 / 0.97 | 1.00 / 1.00 | 0.95 / 0.95 | 1.08 / 0.97 |
| run3 | B | m0 / m1 | 0.90 / 0.96 | **1.18 / 1.18** | 1.00 / 1.00 | 1.13 / 1.06 | 1.07 / 0.99 |
| run2 (轮换, 15 轮, 全模式) | C | m0 / m1 | 1.01 / 1.01 | **1.24 / 1.25** | 1.06 / 1.03 | 1.10 / 1.15 | 1.00 / 1.11 |
| run1 (轮换, 15 轮, 全模式) | B | m0 / m1 | 1.03 / 1.01 | **1.20 / 1.22** | 1.09 / 1.05 | 1.09 / 1.17 | 1.06 / 1.13 |

C2 自身各状态 (run4, ms 中位数, 与比值):

| 状态 | local | prop | elem | closure | fib |
|---|---|---|---|---|---|
| m0 | 91.1 | 200.2 | 174.9 | 440.1 | 60.4 |
| m1 | 110.8 | 205.7 | 188.3 | 579.7 | 93.5 |
| m2 | 111.9 | 208.1 | 182.9 | 638.2 | 101.2 |
| m3 (命中次数 200 001 / 200 000 / 196 / 100 001) | 135.0 | 301.0 | 290.4 | 690.8 | 98.2 |
| m1 / m0 | 1.22 | 1.03 | 1.08 | 1.32 | 1.55 |
| m2 / m1 | 1.01 | 1.01 | 0.97 | 1.10 | 1.08 |
| m3 / m1 | **1.22** | **1.46** | **1.54** | **1.19** | 1.05 |

- 噪声: A 的 m0 在四次测量里 local 89.2 / 90.9 / 99.3 / 91.4 ms, 同进程比值的波动约 5%; 5% 以内的差别不作结论.
- 未启用时 (m0, m1): C2 在 5% 以内, 测不出; 用过之后再测也一样. 远低于 P0.2 的 30% 与 P7.2 的 0.15 / 0.20.
- 设了但不命中 (m2): 与 m1 持平. closure 的 1.10 在该负载自身的波动内 (A 的 m1 / m3 也有 589 / 604 ms); fib 的 1.08 来自 spike 探针在每次 `onEnter` 按函数名匹配待装的寄存器监视 (测试脚手架, 产品实现在设断点时直接定位帧).
- 命中 (m3): 每次命中的代价 = (m3 - m1) / 命中次数: 寄存器局部变量 0.12 us, 对象属性 0.48 us (弱键表加锁查找), 闭包变量 1.1 us. 被监视的数组离开密集存储, 对它的每次写 (不论下标) 多约 0.51 us. 作为对照, 热循环里一个永不命中的条件断点每次求值约 1.5 - 1.95 us (P0.2 / P1.3). 产品实现把监视项放在槽旁边的轻量表里, 可以把属性的 0.48 us 再压低, 不影响未启用时的结论.
- 淘汰的两种写法 (加粗的格): B 与 C 的属性写入慢 18% - 25%, 是在 "未开调试" 这一档, 正是要避免的情形.

JVM (HotSpot, JDK 21, run1, A / B 同进程交替 15 轮): B / A 的 m0 在 0.99 - 1.17 之间, 噪声大 (closure 1.17, fib 1.03), 本机当时还有其他会话的构建, 只作参考; ART 的结论以上表为准.

### 3.4 debug 宿主内 (P0.2 的方法)

做法: 宿主隔离克隆 (宿主 287856198, 克隆内 VERSION_BUILD 6641, 不提交) 换入 C2 的 jar (带 spike 的探针类, sha256 前 16 位 1495050fcd45d8ea) 构建 debug 包 (arm64 md5 962ac766), 装到 G8441, 经 RunIntentActivity 运行同一负载 (`harness/run_databp_device.py`): 宿主在前台, 每种模式先热身一次, 之后 7 轮, 每轮四种模式轮换, 32 次运行在同一宿主进程 (可调试, 指令观察阈值 10000). 测前在原宿主 (G8441 上原装的 6641, md5 91844af8, 同一 Rhino jar 无钩子) 内跑了 m0 作参照, 测后装回原宿主.

| 状态 | local | prop | elem | closure | fib |
|---|---|---|---|---|---|
| 原宿主 m0 (8 轮, ms) | 102.8 | 236.6 | 192.0 | 449.3 | 59.6 |
| C2 宿主 m0 (ms) | 99.3 | 231.6 | 188.6 | 451.5 | 58.6 |
| C2 / 原宿主, m0 (跨安装, 相隔约 40 分钟) | 0.97 | 0.98 | 0.98 | 1.00 | 0.98 |
| C2 m1 / m0 | 1.19 | 1.04 | 1.06 | 1.54 | 2.03 |
| C2 m2 / m1 | 1.03 | 1.02 | 1.00 | 1.07 | 0.96 |
| C2 m3 / m1 | **1.16** | **1.74** | **1.60** | **1.23** | 0.99 |

- 与 app_process 一致: 未启用时测不出 (跨安装比 0.97 - 1.00; 32 次运行里 m0 大多排在命中过的 m3 之后, 也没有变慢), 设了不命中与开调试持平.
- 可调试进程里命中更贵: 每次命中 寄存器局部变量 0.10 us, 对象属性 0.89 us, 闭包变量 1.6 us; 被监视数组的每次写多 0.60 us. 属性写入密集的循环命中时最慢 1.74 倍, 仍低于热循环里条件断点的 4 - 5 倍 (P0.2 / P1.3).
- m1 / m0 的 fib 2.03 与 closure 1.54 是 spike 探针在可调试进程里的建帧开销 (ThreadLocal 帧栈), 与数据断点无关; 真实调试核心的同一档见 P1.3 / P7.2 (compute_calls 1.48).
- 没有在 XQ-AT72 上复测 (本批该机给 P8 面板卡片使用), 第二台设备的数字留给实现后的门禁 (第 7.3 节 P10.2g).

## 4. 被监视对象的标识与失效 (问题 3)

| 目标 | 标识 (dataId 背后) | 何时失效 | 说明 |
|---|---|---|---|
| 对象属性 | 对象的弱引用 + 键 (字符串, Symbol 或数组下标) | 属性被删除, 改成访问器 (`defineProperty` 带 get / set), 对象被回收 | 原型上的属性只在原型自己被写时命中; 子对象写同名属性是新建自己的属性, 不命中 |
| 数组元素 | 数组 + 下标 | 同上; `length` 缩短删掉该元素时 | 设监视即把这个数组转出密集存储 (其他数组不受影响), 清除监视后不转回 |
| 寄存器局部变量 | 帧 (`varSource`) + 寄存器下标 | 帧退出 (`onExit`) | generator / async 函数在 yield / await 之间保持同一帧, 监视不中断; 续体 (`Continuation`) 复制帧时不带监视 |
| 闭包变量 | 激活对象 + 名字 | 激活对象被回收 | 外层函数返回后, 闭包里的写入仍会命中 |
| 全局变量 | `globalThis` + 名字 (顶层 `let` / `const` 是 `TopLevel` + 名字) | 删除 / 回收 | |
| 块作用域 `let` | `LocalScope` + 名字 | 回收 | 循环里每次迭代复制作用域, 监视跟着到新的迭代 |

- dataId 是会话内不透明的字符串, 指向宿主核心里的监视项; `canPersist` 为 false (目标都是运行时对象, 会话结束即丢弃).
- 停下的时机: 钩子在写入的线程上只记一次命中并评估命中次数, 停下推迟到该线程的下一个行事件 (或帧退出). 这样不会停在内建函数 (例如 `Array.prototype.sort` 写了很多次) 或槽表的锁里 (`ThreadSafeEmbeddedSlotMap` 用不可重入的 `StampedLock`, `defineOwnProperty` 的写入发生在锁内); 停下的位置是写入语句之后的一句, 与硬件 watchpoint 停在写入指令之后一致, 停下说明里写出写入发生的行与新值.
- 线程: 任何线程的写入都会命中. 写入线程是本会话目标的线程时在该线程停下 (按 D8 其他线程随后停在各自的下一行); 不是 (纯 Java 线程, 别的脚本) 时不停, 只输出一条说明. 调试器自己的写入 (改变量值, 调试控制台求值) 不触发.
- 条件与命中次数: 都适用. 命中次数按写入次数计 (三种写法 `>= N`, `== N`, `% N` 沿用 P1.3); 条件在停下前于写入线程的栈顶帧求值, 可用新值 (宿主额外提供一个只读名字, 例如 `$newValue`, 实现时定).
- 访问类型: 只建议 write. read 要在读路径加判断: 属性读 (`StandardSlot.getValue` 目前只有一行) 与 `GETVAR` 比写更热, 且 VS Code 的 "值读取时中断" 用得少; readWrite 同理.
- 数量上限: 每个会话建议 32 个 (宿主核心的常量), 超出时 setDataBreakpoints 对多出的项回 `verified: false`.

## 5. DAP 与各层工作 (问题 4)

DAP 部分 (规范 1.71.x): 能力 `supportsDataBreakpoints`; 请求 `dataBreakpointInfo` (`variablesReference` + `name`, 或 `frameId` + 表达式) 返回 `dataId` (不能监视时为 null 与原因), `description`, `accessTypes`, `canPersist`; 请求 `setDataBreakpoints` 整表替换, 每项 `dataId`, `accessType`, `condition`, `hitCondition`; 停下事件的原因 `data breakpoint`, 带 `hitBreakpointIds`; 目标失效时发 `breakpoint` 事件 (changed, `verified: false`, 原因). 不做 `supportsDataBreakpointBytes` 与 `asAddress` (内存地址, 与 JS 无关).

| 层 | 要做的 | 规模 |
|---|---|---|
| 契约 `plugin-api/debug-adapter-api` | v1 已预留 (T71: `breakpoints.dataInfo` / `breakpoints.setData`, 特性 `data_breakpoints`, 停止原因 `data_breakpoint`, 字段 `dataId` / `accessType` / `accessTypes`, `DATA_ACCESS_TYPE_*`). 在 v1 内追加 (同 T127 的规则): 宿主宣告特性后两个方法生效, 协议文档 "Data Breakpoint Slot" 一节改写为正式说明 (请求与应答字段, 失效事件, 停止原因附带的 `dataId` 与写入行), 不升 `contractVersion`, 不改 AIDL; 常量已在 AAR 里, 插件不必重新放置 AAR (除非新增事件字段的常量) | 小 |
| Rhino fork | 钩子 (C2): `StandardSlot` 的 `WATCHED` 位与慢路径, `ScriptableObject.setSlotValue`, `NativeArray` 转出密集存储, `ACallFrame` 字段与三条写变量指令, `DebugScope` 的帧与下标访问; 公开 API (例如 `org.mozilla.javascript.debug.DataWatches`: 监视属性 / 元素 / 变量, 取消, 回调接口); JUnit 5 测试 (第 2.2 节的用例), 新标记 `// AutoJs6: data breakpoints` 与 HOOKS.md 登记 (`HooksRegistryTest` 要认新标记), changelog 10 语言, 构建 jar 换入宿主 | 约 30 行钩子 + 一个新文件 |
| 宿主调试核心 | 数据断点表 (会话内), 由变量句柄解析 dataId (`DebugHandle.Scope` 的局部 / 闭包 / 全局, `DebugHandle.Value` 的属性 / 元素; 解析方式与 `setVariable` 的 `ScopeLayout` 一致), 推迟到下一行事件停下, 条件与命中次数, 失效检测 (帧退出, 删除, 回收), 停止事件, 调试器自身写入的屏蔽; JVM 与设备测试 | 主要工作量 |
| 调试代理 (宿主) | 宣告 `data_breakpoints`, 两个方法的分派与参数检查, 失效事件 | 小 |
| 插件 | `DapCapabilities` 在宿主宣告特性时声明 `supportsDataBreakpoints`, `DapMapping` 的两个请求与停止原因, 失效事件转 `breakpoint`; JVM 测试 (假宿主) 与 P7.1 矩阵加一格 | 小 |
| VSCode 扩展 | 不改代码: VS Code 的变量视图在适配器声明能力且 dataBreakpointInfo 给出 dataId 时自带 "值更改时中断" (accessTypes 只有 write 时不出现读取 / 访问两项), 断点视图列出数据断点并可编辑条件与命中次数. README 与发行历史补一句 (10 语言) | 很小 |
| 宿主编辑器内调试 (P8) | 变量树长按菜单 "值改变时暂停", 断点标签列出数据断点 (启用 / 停用 / 删除 / 条件 / 命中次数), 停下时摘要行写明原因; strings 11 目录. 依赖 P8.2 / P8.4 落地 | 中 |
| JetBrains 插件 (P9) | 视 Q33 的客户端方案; LSP4IJ 的 DAP 客户端是否支持数据断点由 P9.1 评估回答, 1.1.0 不要求 | - |
| 文档 | 文档站 "调试脚本" 指南加一节 (能监视什么, 停在写入之后一句, 不能监视的种类与替代办法), 插件 README / 应用内说明, changelog (宿主, 插件, 文档站, 扩展) 10 语言 | 小 |

## 6. 上游与同步负担 (问题 5)

- 上游没有对应机制: upstream/master (82e0fa065, 2026-11-01) 的 `org.mozilla.javascript.debug` 只有 `Debugger` / `DebugFrame` / `DebuggableScript` / `DebuggableObject`, 没有写入回调; 历史提交里没有 watchpoint 或 data breakpoint (`git log upstream/master --grep`); `rhino-tools` 的 Swing 调试器 "Watch" 页是监视表达式 (停下时重新求值). 上游 2025 年的 "Avoid the need for activation frames when using the debugger" (0261fb41a) 让调试时局部变量留在寄存器, 这正是寄存器局部变量需要解释器钩子的原因. 网络检索也没有找到相关讨论.
- 钩子全部在 fork 里, 按 class / async 定制的规程管理: 带新标记的行约 30 行, 6 个上游文件; 新文件 1 个 (公开 API 与监视表), 测试类 1 个. 近一年上游对这些文件的改动次数: `Interpreter` 37, `ScriptableObject` 21, `NativeArray` 18, `ScopeObject` 8 (不改), `Slot` 5 (不改), `AInterpreter` 4, `ACallFrame` 3, `StandardSlot` 2. 冲突概率最高的是 `Interpreter` 的三条写变量指令与 `NativeArray`, 每处只有一两行, 按第三节第 7 条 "以上游版本为基础重新插入钩子" 处理. 现有 HOOKS 合计约 1177 行, 本项约增加 2.5%.
- 风险: 上游若重写槽表或改用 InterpreterV2, 钩子要跟着搬 (V2 的写变量是独立指令类, 改法相同); 若上游以后实现了类似机制, 按第七节 7.4 的退役判定处理.

## 7. 建议

### 7.1 推荐: 实现 (方案 A)

- 范围: 写入监视 (accessType write), 覆盖 JS 对象的自有数据属性, 数组元素, 全部 JS 变量 (寄存器局部变量, 闭包变量, 全局变量, 块作用域与顶层的 `let`); 停在写入语句之后一句; 条件与命中次数可用; 不支持 Java 字段, 类型化数组, Map / Set 条目, 访问器与内建属性, 常量, read / readWrite (dataBreakpointInfo 回 null 并说明原因).
- 理由: 未启用时测不出开销 (同进程 0.96 - 1.04, debug 宿主内 0.97 - 1.00), 命中时每次写 0.10 - 1.6 us, 最慢的属性写入循环 1.74 倍, 都比热循环里的条件断点 (4 - 5 倍) 便宜; 契约已预留, 不升版本; VS Code 不用改代码就有完整界面; fork 的钩子约 30 行. 维护者在本主题倾向做全 (D10 是非推荐项).
- 归属: 1.1.0 阶段 (D16), 随插件 1.1.0 与下一个宿主版本 (6.8.1 之后的版本) 发布; 不阻塞 1.0.0.

### 7.2 Q34 选项 (可直接出选择题)

| 选项 | 内容 | 关键数字 | 条目 | 改选返工 |
|---|---|---|---|---|
| A 实现, 1.1.0 (推荐) | 写入监视: 对象属性, 数组元素, 全部 JS 变量; 停在写入之后一句; 条件与命中次数 | 未启用时 0.96 - 1.04 (G8441 同进程; debug 宿主内 0.97 - 1.00), 测不出; 命中每次 0.10 - 1.6 us (属性写入循环最慢 1.74 倍); fork 钩子约 30 行; 约 4 - 5 个会话日 | P10.2a - P10.2g, 7 条 | - |
| B 部分实现, 1.1.0 | 只监视对象属性与数组元素 (变量节点不给 dataId), 不改解释器 | 未启用时同 A; fork 钩子约 20 行 (不碰 `Interpreter` / `ACallFrame`); 约 3 - 4 个会话日 | 6 条 (P10.2a 去掉寄存器部分) | 之后再加变量: 约 1 个会话日 |
| C 不实现 | P10.2 标 "不做", 文档写替代办法 (条件断点, 日志点, 在 setter 里 `debugger`) | 0 开销; 约 0.5 小时 | P10.2 标不做 | 之后改做: 同 A |
| D 实现, 推迟到 1.2.0 起 | 范围同 A, 与 P11 一起排期 | 同 A | 7 条移到 P11 之后 | 无 |

当前没有任何选项已先行 (spike 不入库), 改选只需改写 P10.2 的条目.

### 7.3 P10.2 的条目草稿 (按 A)

1. P10.2a (Rhino fork) 写入钩子: `StandardSlot` 的 `WATCHED` 位与慢路径, `ScriptableObject.setSlotValue`, `NativeArray` 转出密集存储, `ACallFrame` 字段与 `SETVAR` / `SETVAR1` / `VAR_INC_DEC`, `DebugScope` 访问; 公开 API; JUnit 5 用例 (第 2.2 节), HOOKS.md 新标记与 `HooksRegistryTest`, 五模块全量对照与微基准, changelog 10 语言, jar 换入宿主. 验收: 用例通过, 全量无新失败, G8441 上未启用时与原 jar 同进程比 <= 1.05.
2. P10.2b (宿主) 调试核心: 数据断点表, 由变量句柄解析 dataId, 推迟停下, 条件 / 命中次数, 失效检测, 多线程与调试器自身写入, 上限 32; JVM 测试与设备用例 (五种目标各一).
3. P10.2c (宿主) 契约与调试代理: 宣告 `data_breakpoints`, 两个方法, 失效事件, 协议文档改写, conformance 测试.
4. P10.2d (插件) DAP 映射: `supportsDataBreakpoints`, `dataBreakpointInfo`, `setDataBreakpoints`, 停止原因 `data breakpoint`, `breakpoint` 失效事件; 假宿主 JVM 测试, P7.1 矩阵加 VS Code 数据断点格.
5. P10.2e (宿主) 编辑器内调试面板: 变量树长按 "值改变时暂停", 断点标签列出数据断点, strings 11 目录 (依赖 P8.2 / P8.4).
6. P10.2f (文档) 文档站指南一节, 插件 README / 应用内说明, VSCode 扩展 README, changelog (宿主, 插件, 文档站, 扩展) 10 语言.
7. P10.2g (验证) P7.2 门禁加 "数据断点钩子未启用" 一项 (local / prop / elem 负载与原 jar 比, 容差 0.05) 与命中开销记录; 两台设备 (G8441, XQ-AT72) 复测.

## 附录 A: 复现方法

spike 文件在 `D:/idea-projects/.claude/boards/notes/3-probe/data-bp-spike/`: `c2-hooks.diff` (fork 4a33ad867 上的钩子: `ACallFrame`, `AInterpreter`, `NativeArray`, `Interpreter`, `StandardSlot`), `DataWatch-C2.java`, `WatchSlot-B.java` (淘汰写法), `harness/` (负载脚本, 探针, 驱动, 汇总与设备运行脚本), `results/` (原始 RUN 行).

```sh
# fork 的克隆在 4a33ad867 上打补丁后, 用 JDK 21 针对宿主的 Rhino jar 编译改动的类并覆盖进 jar 副本:
javac --release 17 -cp orig.jar -d classes DataWatch.java StandardSlot.java ACallFrame.java AInterpreter.java NativeArray.java Interpreter.java
cp orig.jar C2.jar && (cd classes && jar uf ../C2.jar org)
# 设备 (app_process, 同进程交替): 去掉 tools/ 与 JFREmitter 后 d8 --min-api 28 转 dex, 与 harness / 驱动一起推到 /data/local/tmp/probe-databp
CLASSPATH=/data/local/tmp/probe-databp/ddriver-dex.zip app_process /data/local/tmp/probe-databp DalvikBench harness-dex.zip databp-core.js 8 2 A=A-dex.zip C2=C2-dex.zip order=block modes=m0,m1,m3,m2,m0post,m1post
py -3 analyze.py <结果文件>
# 语义核对 (JVM): java -cp "C2.jar;sem" org.autojs.spike.databp.SemanticsCheck
```
