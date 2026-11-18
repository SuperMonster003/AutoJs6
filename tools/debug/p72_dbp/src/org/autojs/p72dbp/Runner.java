package org.autojs.p72dbp;

import java.util.Locale;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.ContextAction;
import org.mozilla.javascript.ContextFactory;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.TopLevel;

/**
 * Item dbp of the P7.2 gate: runs the workloads once in one mode with the Rhino jar of its class loader, the way AutoJs6
 * runs scripts (interpreter, ES6, debug info, instruction observer). Modes: m0 no debugger, m1 a minimal debugger without
 * data watches, h the same debugger with a watch on every written location (hooked jar only; the listeners only count).
 *
 * <p>zh-CN: 用所在类加载器里的 Rhino jar 以一种模式跑一次负载, 方式同 AutoJs6 (解释执行, ES6, 调试信息, 指令观察). 模式: m0 无调试器,
 * m1 最小调试器且无数据监视, h 同一调试器并监视每个被写的位置 (只用于带钩子的 jar, 监听器只计数).
 */
public final class Runner {
    static final int N = 200000;

    private static final ContextFactory FACTORY = new ContextFactory() {
        @Override
        protected void observeInstructionCount(Context cx, int instructionCount) {
        }

        @Override
        protected void onContextCreated(Context cx) {
            super.onContextCreated(cx);
            cx.setInterpretedMode(true);
            cx.setLanguageVersion(Context.VERSION_ES6);
            cx.setGeneratingDebug(true);
            cx.setInstructionObserverThreshold(10000);
        }
    };

    private static TopLevel scope;

    private Runner() {
    }

    public static String run(final String source, final String mode) {
        return FACTORY.call(new ContextAction<String>() {
            @Override
            public String run(Context cx) {
                return measure(cx, source, mode);
            }
        });
    }

    static String measure(Context cx, String source, String mode) {
        if (scope == null) {
            scope = cx.initStandardObjects();
            cx.evaluateString(scope, source, "p72-dbp-workload.js", 1, null);
        }
        Probe probe = mode.equals("m0") ? null : new Probe();
        cx.setDebugger(probe, null);
        Installer watches = null;
        try {
            Scriptable object = (Scriptable) call(cx, "makeObject");
            Scriptable array = (Scriptable) call(cx, "denseArray");
            if (mode.equals("h")) {
                // Loaded by name: only the hooked jar has DataWatches. zh-CN: 按名字加载: 只有带钩子的 jar 有 DataWatches.
                watches = (Installer) Class.forName("org.autojs.p72dbp.Watches", true, Runner.class.getClassLoader())
                        .getDeclaredConstructor().newInstance();
                watches.install(probe, object, array);
            }
            Runtime.getRuntime().gc();
            long t0 = System.nanoTime();
            Object r1 = call(cx, "loopLocal", N);
            long t1 = System.nanoTime();
            Object r2 = call(cx, "loopProp", object, N);
            long t2 = System.nanoTime();
            Object r3 = call(cx, "loopElem", array, N);
            long t3 = System.nanoTime();
            Object r4 = call(cx, "loopClosure", N / 2);
            long t4 = System.nanoTime();
            Object r5 = call(cx, "fib", 20);
            long t5 = System.nanoTime();
            return String.format(Locale.ROOT, "local=%.3f prop=%.3f elem=%.3f closure=%.3f fib=%.3f r=%s/%s/%s/%s/%s %s",
                    ms(t0, t1), ms(t1, t2), ms(t2, t3), ms(t3, t4), ms(t4, t5), Context.toString(r1), Context.toString(r2),
                    Context.toString(r3), Context.toString(r4), Context.toString(r5),
                    watches == null ? "watched=0" : watches.summary());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        } finally {
            if (watches != null) {
                watches.cancel();
            }
            cx.setDebugger(null, null);
        }
    }

    private static Object call(Context cx, String name, Object... args) {
        Function function = (Function) scope.get(name, scope);
        return function.call(cx, scope, scope, args);
    }

    private static double ms(long from, long to) {
        return (to - from) / 1e6;
    }
}
