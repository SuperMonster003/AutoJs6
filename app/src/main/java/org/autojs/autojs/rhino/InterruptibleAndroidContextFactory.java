package org.autojs.autojs.rhino;

import android.util.Log;
import org.autojs.autojs.core.debug.DebugHooks;
import org.autojs.autojs.core.ui.preview.UiPreviewBusyWatch;
import org.autojs.autojs.runtime.exception.ScriptInterruptedException;
import org.mozilla.javascript.Context;

import java.io.File;
import java.util.concurrent.atomic.AtomicInteger;

import static org.autojs.autojs.util.RhinoUtils.isBackgroundThread;

public class InterruptibleAndroidContextFactory extends AndroidContextFactory {

    private final AtomicInteger mContextCount = new AtomicInteger();
    private static final String LOG_TAG = "ContextFactory";

    /**
     * Create a new factory. It will cache generated code in the given directory
     *
     * @param cacheDirectory the cache directory
     */
    public InterruptibleAndroidContextFactory(File cacheDirectory) {
        super(cacheDirectory);
    }

    @Override
    protected void observeInstructionCount(Context cx, int instructionCount) {
        if (Thread.currentThread().isInterrupted() && isBackgroundThread()) {
            throw new ScriptInterruptedException();
        }
        // The busy-wait watch of ui-mode preview runs on the main thread (preview contract v4); a no-op without runs.
        UiPreviewBusyWatch.observe(cx);
        // The deadline of code the debugger runs (conditions, log points, evaluations). zh-CN: 调试器运行的代码 (条件, 日志点, 求值) 的时限.
        DebugHooks.observeInstructions(cx);
    }

    @Override
    protected Context makeContext() {
        Context cx = new AutoJsContext(this);
        cx.setInstructionObserverThreshold(10000);
        return cx;
    }

    @Override
    protected void onContextCreated(Context cx) {
        super.onContextCreated(cx);
        int i = mContextCount.incrementAndGet();
        Log.d(LOG_TAG, "onContextCreated: count = " + i);
    }

    @Override
    protected void onContextReleased(Context cx) {
        super.onContextReleased(cx);
        int i = mContextCount.decrementAndGet();
        Log.d(LOG_TAG, "onContextReleased: count = " + i);
    }

}
