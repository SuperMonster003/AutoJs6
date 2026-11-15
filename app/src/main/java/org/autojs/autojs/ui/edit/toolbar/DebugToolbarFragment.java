package org.autojs.autojs.ui.edit.toolbar;

import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;
import org.autojs.autojs.core.debug.DebugStartRequest;
import org.autojs.autojs.core.debug.EvaluateContext;
import org.autojs.autojs.execution.ScriptExecution;
import org.autojs.autojs.pio.PFiles;
import org.autojs.autojs.ui.edit.EditorView;
import org.autojs.autojs.ui.edit.debug.CodeEvaluator;
import org.autojs.autojs.ui.edit.debug.DebugBar;
import org.autojs.autojs.ui.edit.debug.EditorDebugger;
import org.autojs.autojs.ui.edit.debug.WatchingVariable;
import org.autojs.autojs.ui.edit.editor.engine.EditorBreakpoint;
import org.autojs.autojs.ui.edit.editor.engine.EditorBreakpointChangeListener;
import org.autojs.autojs.ui.edit.editor.engine.EditorCursorChangeListener;
import org.autojs.autojs.ui.edit.editor.engine.ScriptEditorEngine;
import org.autojs.autojs.util.ViewUtils;
import org.autojs.autojs6.R;
import org.autojs.autojs6.databinding.FragmentDebugToolbarBinding;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The toolbar of debugging in the editor. Since 3-Probe Debugger ROADMAP P1.9 it drives {@link EditorDebugger}, a frontend of the
 * debug core, instead of the Dim of rhino/debug: the toolbar no longer calls into a stopped script on the main thread, so
 * the former constraint "converting this class to Kotlin causes FAILED ASSERTION at Dim.interrupted" (Dim taking a call of
 * the main thread for one of a second stopped thread) does not apply any more; EditorDebuggerDeviceTest keeps a regression
 * case for it (a Kotlin frontend that evaluates, steps and resumes from the main thread).
 * <p>
 * zh-CN: 编辑器内调试的工具栏. 自 3-Probe Debugger ROADMAP P1.9 起它驱动调试核心的前端 {@link EditorDebugger}, 不再使用 rhino/debug 的 Dim:
 * 工具栏不再在主线程上调用已停下的脚本, 因此原先 "把本类转为 Kotlin 会在 Dim.interrupted 处触发断言失败" 的约束 (Dim 把主线程的调用当作另一个停下的线程)
 * 已不再适用; EditorDebuggerDeviceTest 为它保留了回归用例 (由 Kotlin 前端在主线程上求值, 单步并继续).
 */
public class DebugToolbarFragment extends ToolbarFragment<FragmentDebugToolbarBinding> implements EditorDebugger.Listener, EditorCursorChangeListener, CodeEvaluator {

    private static final String LOG_TAG = "DebugToolbarFragment";
    // A little longer than a long toast. zh-CN: 略长于一条长时间 Toast.
    private static final long UI_THREAD_NOTICE_INTERVAL_MS = 4_000L;
    private long mLastUiThreadNotice;
    private EditorView mEditorView;
    private boolean mCursorChangeFromUser = true;
    private EditorDebugger mDebugger;
    private boolean mDetached;
    private String mInitialEditorSource;
    private int mCursorEvaluation;

    private final RecyclerView.AdapterDataObserver mVariableChangeObserver = new RecyclerView.AdapterDataObserver() {
        @Override
        public void onItemRangeInserted(int positionStart, int itemCount) {
            updateWatchingVariables(positionStart, positionStart + itemCount);
        }
    };
    private final EditorBreakpointChangeListener mBreakpointChangeListener = new EditorBreakpointChangeListener() {
        @Override
        public void onBreakpointChange(int line, boolean enabled) {
            if (mDebugger != null) {
                mDebugger.setBreakpoint(line + 1, enabled);
            }
        }

        @Override
        public void onAllBreakpointRemoved(int count) {
            if (mDebugger != null) {
                mDebugger.clearBreakpoints();
            }
        }
    };

    @Override
    protected FragmentDebugToolbarBinding createBinding(@NonNull @NotNull LayoutInflater inflater, @Nullable @org.jetbrains.annotations.Nullable ViewGroup container) {
        return FragmentDebugToolbarBinding.inflate(inflater, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        mEditorView = findEditorView(view);
        mDebugger = new EditorDebugger(this);
        setInterrupted(false);
        mInitialEditorSource = mEditorView.editor.getText();
        setupEditor();
        startDebugging();

        Log.d(LOG_TAG, "onViewCreated");

        // @Caution by SuperMonster003 on May 13, 2023.
        //  ! Do not place these listeners into onCreateView method.
        //  ! zh-CN: 切勿将这些监听器放在 onCreateView 方法中.

        binding.stepOver.setOnClickListener(v -> stepOver());
        binding.stepInto.setOnClickListener(v -> stepInto());
        binding.stepOut.setOnClickListener(v -> stepOut());
        binding.forceStop.setOnClickListener(v -> forceStop());
        binding.resume.setOnClickListener(v -> resume());
    }

    // Runs the file held under the debugger with the breakpoints of the editor; a script that does not take the request (not on
    // Rhino) runs as usual and the editor leaves debugging.
    // zh-CN: 在调试器持有下运行文件并带上编辑器的断点; 不接受请求的脚本 (不在 Rhino 上) 照常运行, 编辑器退出调试.
    private void startDebugging() {
        DebugStartRequest request;
        try {
            request = mDebugger.prepare(mEditorView.getRunPath());
        } catch (Exception e) {
            Log.w(LOG_TAG, "prepare: " + e.getClass().getSimpleName());
            String message = e.getMessage();
            ViewUtils.showToast(mEditorView.getContext(), message != null ? message : e.getClass().getSimpleName(), true);
            mEditorView.exitDebugging();
            return;
        }
        ScriptExecution execution = mEditorView.runForDebugging(request);
        if (execution == null || !mDebugger.start(request, enabledBreakpointLines())) {
            mEditorView.exitDebugging();
        }
    }

    private List<Integer> enabledBreakpointLines() {
        List<Integer> lines = new ArrayList<>();
        for (EditorBreakpoint breakpoint : mEditorView.getBreakpointModelStore().getBreakpoints()) {
            if (breakpoint.getEnabled()) {
                lines.add(breakpoint.getLine() + 1);
            }
        }
        return lines;
    }

    private void setupEditor() {
        ScriptEditorEngine editor = mEditorView.editor;
        editor.setRedoUndoEnabled(false);
        editor.addCursorChangeCallback(this);
        mEditorView.getBreakpointModelStore().setChangeListener(mBreakpointChangeListener);
        DebugBar debugBar = mEditorView.debugBar;
        debugBar.registerVariableChangeObserver(mVariableChangeObserver);
        debugBar.setCodeEvaluator(this);
    }

    private void setInterrupted(boolean interrupted) {
        setMenuItemStatus(R.id.step_into, interrupted);
        setMenuItemStatus(R.id.step_over, interrupted);
        setMenuItemStatus(R.id.step_out, interrupted);
        setMenuItemStatus(R.id.resume, interrupted);
        if (!interrupted && mEditorView != null) {
            mEditorView.editor.setDebuggingLine(-1);
        }
    }

    public void detachDebugger() {
        if (mDebugger == null || mDetached) {
            return;
        }
        mDetached = true;
        Log.d(LOG_TAG, "detachDebugger");
        boolean sourceChanged = mDebugger.isSourceChanged();
        mDebugger.detach();
        if (mEditorView == null) {
            return;
        }
        ScriptEditorEngine editor = mEditorView.editor;
        if (sourceChanged) {
            editor.setText(mInitialEditorSource);
        }
        editor.setRedoUndoEnabled(true);
        DebugBar debugBar = mEditorView.debugBar;
        debugBar.setTitle(null);
        debugBar.setCodeEvaluator(null);
    }

    void stepOver() {
        setInterrupted(false);
        mDebugger.stepOver();
    }

    void stepInto() {
        setInterrupted(false);
        mDebugger.stepInto();
    }

    void stepOut() {
        setInterrupted(false);
        mDebugger.stepOut();
    }

    void forceStop() {
        setInterrupted(true);
        mEditorView.forceStop();
    }

    void resume() {
        setInterrupted(false);
        mDebugger.resume();
    }

    @Override
    public void onStopped(@NonNull EditorDebugger.Stop stop) {
        if (mEditorView == null || mDetached) {
            return;
        }
        // When the stop is in another script (a module, for example), the editor shows the code of that script.
        // zh-CN: 停在其他脚本 (例如模块脚本) 中时, 编辑器显示该脚本的代码.
        String text = stop.getSourceText();
        if (text != null) {
            mEditorView.editor.setText(text);
        }
        int line = stop.getLine() - 1;
        mCursorChangeFromUser = false;
        mEditorView.editor.setDebuggingLine(line);
        mEditorView.editor.jumpTo(line, 0);
        mEditorView.debugBar.setTitle(PFiles.getName(stop.getSourceName()));
        setInterrupted(true);
        String message = stop.getMessage();
        if (message != null) {
            ViewUtils.showToast(mEditorView.getContext(), message, true);
        }
        updateWatchingVariables();
    }

    @Override
    public void onContinued() {
        if (mEditorView == null || mDetached) {
            return;
        }
        setInterrupted(false);
    }

    // A stop of the UI thread went on at once (3-Probe Debugger Q111 B): a long toast says where, at most one while the last
    // one shows, so a breakpoint hit at every frame does not queue toasts.
    // zh-CN: 界面线程的停下已立即继续 (3-Probe Debugger Q111 B): 用长时间的 Toast 说明位置, 上一条显示期间不再弹出, 以免每帧都命中的断点堆积 Toast.
    @Override
    public void onUiThreadContinued(@NonNull EditorDebugger.Stop stop) {
        if (mEditorView == null || mDetached) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (mLastUiThreadNotice != 0L && now - mLastUiThreadNotice < UI_THREAD_NOTICE_INTERVAL_MS) {
            return;
        }
        mLastUiThreadNotice = now;
        String text = mEditorView.getContext().getString(R.string.text_editor_debug_ui_thread_continued, PFiles.getName(stop.getSourceName()), stop.getLine());
        ViewUtils.showToast(mEditorView.getContext(), text, true);
    }

    private void updateWatchingVariables() {
        updateWatchingVariables(0, mEditorView.debugBar.getWatchingVariables().size());
    }

    private void updateWatchingVariables(int start, int end) {
        if (mDebugger == null || !mDebugger.isAttached()) {
            return;
        }
        List<WatchingVariable> variables = mEditorView.debugBar.getWatchingVariables();
        for (int i = start; i < end && i < variables.size(); i++) {
            WatchingVariable variable = variables.get(i);
            mDebugger.evaluate(variable.getName(), EvaluateContext.WATCH, value -> {
                if (mEditorView == null || mDetached) {
                    return;
                }
                variable.setValue(value);
                int index = mEditorView.debugBar.getWatchingVariables().indexOf(variable);
                if (index >= 0) {
                    mEditorView.debugBar.refresh(index, 1);
                }
            });
        }
    }

    @Override
    public void eval(String code, EditorDebugger.ResultCallback callback) {
        mDebugger.evaluate(code, EvaluateContext.REPL, callback);
    }

    @Override
    public void onCursorChange(@NotNull String line, int row, int ch) {
        if (ch == 0 && !mCursorChangeFromUser) {
            mCursorChangeFromUser = true;
            return;
        }
        mCursorChangeFromUser = true;
        if (mDebugger == null || !mDebugger.isAttached()) {
            return;
        }
        String variable = findVariableOnCursor(line, ch);
        // Only the value of the latest cursor is shown; a hover reads it without calling script code.
        // zh-CN: 只显示最近一次光标位置的值; 悬停方式读取, 不调用脚本代码.
        int evaluation = ++mCursorEvaluation;
        mDebugger.evaluate(variable, EvaluateContext.HOVER, value -> {
            if (evaluation != mCursorEvaluation || mEditorView == null || mDetached) {
                return;
            }
            mEditorView.debugBar.updateCurrentVariable(variable, value);
        });
    }

    private String findVariableOnCursor(String line, int ch) {
        int end;
        for (end = ch; end < line.length(); end++) {
            if (isNotIdentifierChar(line.charAt(end))) {
                break;
            }
        }
        int start;
        for (start = Math.min(ch - 1, line.length() - 1); start >= 0; start--) {
            if (isNotIdentifierChar(line.charAt(start))) {
                break;
            }
        }
        start++;
        if (start < end && start < line.length() && start >= 0) {
            return line.substring(start, end);
        }
        return null;
    }

    private boolean isNotIdentifierChar(char c) {
        return !Character.isDigit(c) && !Character.isLetter(c) && c != '.' && c != '_';
    }

    @Override
    public List<Integer> getMenuItemIds() {
        return Arrays.asList(R.id.step_over, R.id.step_into, R.id.step_out, R.id.resume, R.id.force_stop);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (mEditorView != null) {
            ScriptEditorEngine editor = mEditorView.editor;
            editor.removeCursorChangeCallback(this);
            mEditorView.getBreakpointModelStore().clearChangeListener();
            DebugBar debugBar = mEditorView.debugBar;
            debugBar.unregisterVariableChangeObserver(mVariableChangeObserver);
        }
        // The lease of the core ends with the toolbar at the latest. zh-CN: 调试核心的租约最迟随工具栏结束.
        if (mDebugger != null && !mDetached) {
            mDetached = true;
            mDebugger.detach();
        }
    }
}
