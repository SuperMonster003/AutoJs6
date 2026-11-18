package org.autojs.p72dbp;

import java.util.ArrayDeque;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.VarScope;
import org.mozilla.javascript.debug.DebugFrame;
import org.mozilla.javascript.debug.DebuggableScript;
import org.mozilla.javascript.debug.Debugger;

/**
 * The minimal work of an attached debugger (as the probe of 3-Probe P0.2 / P10.1): one frame per call kept on a
 * per-thread stack, one breakpoint table lookup per line; the watches of mode h are placed when a frame is entered.
 *
 * <p>zh-CN: 已附加调试器的最小工作量 (同 3-Probe P0.2 / P10.1 的探针): 每次调用一个帧并压入线程栈, 每行查一次断点表; 模式 h 的监视在进入帧时设置.
 */
final class Probe implements Debugger {
    interface OnEnter {
        void onEnter(String function, VarScope activation);
    }

    private static final ThreadLocal<ArrayDeque<Frame>> STACK = new ThreadLocal<ArrayDeque<Frame>>() {
        @Override
        protected ArrayDeque<Frame> initialValue() {
            return new ArrayDeque<>();
        }
    };
    private static final boolean[] BREAK_LINES = new boolean[4096];

    volatile OnEnter onEnter;

    @Override
    public DebugFrame getFrame(Context cx, DebuggableScript fnOrScript) {
        return new Frame(this, fnOrScript);
    }

    private static final class Frame implements DebugFrame {
        private final Probe probe;
        private final DebuggableScript script;
        int line;
        int stops;

        Frame(Probe probe, DebuggableScript script) {
            this.probe = probe;
            this.script = script;
        }

        @Override
        public void onEnter(Context cx, VarScope activation, Object thisObj, Object[] args) {
            STACK.get().push(this);
            OnEnter callback = probe.onEnter;
            if (callback != null) {
                callback.onEnter(script.getFunctionName(), activation);
            }
        }

        @Override
        public void onLineChange(Context cx, int lineNumber) {
            line = lineNumber;
            if (lineNumber >= 0 && lineNumber < BREAK_LINES.length && BREAK_LINES[lineNumber]) {
                stops++;
            }
        }

        @Override
        public void onExit(Context cx, boolean byThrow, Object resultOrException) {
            STACK.get().pop();
        }
    }
}
