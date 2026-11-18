package org.autojs.autojs.ui.edit.toolbar;

import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import org.autojs.autojs.core.debug.BreakpointRequest;
import org.autojs.autojs.core.debug.DataBreakpointInfo;
import org.autojs.autojs.core.debug.DebugSourceNames;
import org.autojs.autojs.core.debug.DebugStartRequest;
import org.autojs.autojs.core.debug.EvaluateContext;
import org.autojs.autojs.execution.ScriptExecution;
import org.autojs.autojs.pio.PFiles;
import org.autojs.autojs.ui.edit.EditorView;
import org.autojs.autojs.ui.edit.debug.CodeEvaluateDialogBuilder;
import org.autojs.autojs.ui.edit.debug.CodeEvaluator;
import org.autojs.autojs.ui.edit.debug.EditorBreakpointSpec;
import org.autojs.autojs.ui.edit.debug.EditorBreakpointStore;
import org.autojs.autojs.ui.edit.debug.EditorDebugDialogColors;
import org.autojs.autojs.ui.edit.debug.EditorDebugPanelController;
import org.autojs.autojs.ui.edit.debug.EditorDebugger;
import org.autojs.autojs.ui.edit.debug.EditorLineMap;
import org.autojs.autojs.ui.edit.debug.EditorRunLines;
import org.autojs.autojs.ui.edit.editor.engine.EditorBreakpoint;
import org.autojs.autojs.ui.edit.editor.engine.EditorCursorChangeListener;
import org.autojs.autojs.ui.edit.editor.engine.ScriptEditorEngine;
import org.autojs.autojs.util.ViewUtils;
import org.autojs.autojs6.R;
import org.autojs.autojs6.databinding.FragmentDebugToolbarBinding;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The toolbar of debugging in the editor. Since 3-Probe Debugger ROADMAP P1.9 it drives {@link EditorDebugger}, a frontend of the
 * debug core, instead of the Dim of rhino/debug: the toolbar no longer calls into a stopped script on the main thread, so
 * the former constraint "converting this class to Kotlin causes FAILED ASSERTION at Dim.interrupted" (Dim taking a call of
 * the main thread for one of a second stopped thread) does not apply any more; EditorDebuggerDeviceTest keeps a regression
 * case for it (a Kotlin frontend that evaluates, steps and resumes from the main thread).
 * <p>
 * Since P8 the debug panel at the bottom of the editor ({@link EditorDebugPanelController}) shows the variables, watches,
 * threads with their frames and the breakpoints; this toolbar keeps the steps, resume and force stop, and shows in the
 * editor the source of the stop or of the selected frame (another file read-only).
 * <p>
 * zh-CN: 编辑器内调试的工具栏. 自 3-Probe Debugger ROADMAP P1.9 起它驱动调试核心的前端 {@link EditorDebugger}, 不再使用 rhino/debug 的 Dim:
 * 工具栏不再在主线程上调用已停下的脚本, 因此原先 "把本类转为 Kotlin 会在 Dim.interrupted 处触发断言失败" 的约束 (Dim 把主线程的调用当作另一个停下的线程)
 * 已不再适用; EditorDebuggerDeviceTest 为它保留了回归用例 (由 Kotlin 前端在主线程上求值, 单步并继续).
 * <p>
 * 自 P8 起, 编辑器底部的调试面板 ({@link EditorDebugPanelController}) 显示变量, 监视, 线程及其帧与断点; 本工具栏保留单步, 继续与强制停止,
 * 并在编辑器中显示停顿或所选帧所在的源 (其他文件只读显示).
 */
public class DebugToolbarFragment extends ToolbarFragment<FragmentDebugToolbarBinding> implements EditorDebugger.Listener, EditorDebugPanelController.Host, EditorCursorChangeListener, CodeEvaluator {

    private static final String LOG_TAG = "DebugToolbarFragment";
    // A little longer than a long toast. zh-CN: 略长于一条长时间 Toast.
    private static final long UI_THREAD_NOTICE_INTERVAL_MS = 4_000L;
    private long mLastUiThreadNotice;
    private EditorView mEditorView;
    private boolean mCursorChangeFromUser = true;
    private EditorDebugger mDebugger;
    private EditorDebugPanelController mPanel;
    private boolean mDetached;
    private String mInitialEditorSource;
    // The text of the document while the editor shows another source (P8.3); edits made while debugging stay (T285).
    // zh-CN: 编辑器显示另一个源时文档的文本 (P8.3); 调试期间所做的编辑得以保留 (T285).
    private String mDocumentText;
    // The 0-based line of the document where execution is shown, -1 when none (it follows the edits, T285).
    // zh-CN: 文档中显示执行位置的行 (从 0 开始), 没有时为 -1 (随编辑移动, T285).
    private int mExecutionLine = -1;
    private final Set<String> mToldReadOnlySources = new HashSet<>();

    @Override
    protected FragmentDebugToolbarBinding createBinding(@NonNull @NotNull LayoutInflater inflater, @Nullable @org.jetbrains.annotations.Nullable ViewGroup container) {
        return FragmentDebugToolbarBinding.inflate(inflater, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        mEditorView = findEditorView(view);
        mDebugger = new EditorDebugger(this);
        mPanel = new EditorDebugPanelController(mEditorView.getContext(), mEditorView.debugPanel, mDebugger, mEditorView.getBreakpointStore(), this);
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

    /**
     * The panel of this debugging session, or null before it starts.
     * zh-CN: 本次调试的面板, 开始前为 null.
     */
    @Nullable
    public EditorDebugPanelController getPanel() {
        return mPanel;
    }

    // Runs the file held under the debugger with the breakpoints of the store (every file, P8.4); a script that does not take
    // the request (not on Rhino) runs as usual and the editor leaves debugging.
    // zh-CN: 在调试器持有下运行文件, 带上存储中的断点 (全部文件, P8.4); 不接受请求的脚本 (不在 Rhino 上) 照常运行, 编辑器退出调试.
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
        // The text in the editor runs, saved or not, like a run (P8.5, E4, T287); its lines are the lines the core keeps while
        // the document is edited (T285).
        // zh-CN: 与运行相同, 运行的是编辑器中的文本, 无论是否已保存 (P8.5, E4, T287); 文档在调试期间被编辑时, 调试核心保持这段文本的行号 (T285).
        mEditorView.runForDebugging(request, (execution, text) -> {
            if (mDetached || mEditorView == null) {
                // Debugging ended while the text was being written. zh-CN: 写入文本期间调试已结束.
                if (execution != null && mEditorView != null) {
                    mEditorView.forceStop();
                }
                return;
            }
            if (execution == null) {
                mEditorView.exitDebugging();
                return;
            }
            if (text != null) {
                mInitialEditorSource = text;
                EditorRunLines lines = EditorRunLines.of(text);
                mDebugger.setRunLines(lines);
                mEditorView.setDebugRunLines(lines);
                mEditorView.setDebugLinesMovedListener(map -> {
                    onLinesMoved(map);
                    return kotlin.Unit.INSTANCE;
                });
            }
            if (!mDebugger.start(request, breakpointRequests(request))) {
                mEditorView.exitDebugging();
                return;
            }
            mPanel.start();
        });
    }

    // The document was edited while debugging and its lines moved (T285). zh-CN: 调试期间文档被编辑且行发生移动 (T285).
    private void onLinesMoved(@NonNull EditorLineMap map) {
        if (mEditorView == null || mDetached || mEditorView.getDebugSource() != null) {
            return;
        }
        if (mExecutionLine >= 0) {
            mExecutionLine = map.map(mExecutionLine);
            mEditorView.editor.setDebuggingLine(mExecutionLine);
        }
        if (mPanel != null) {
            mPanel.onLinesMoved(map);
        }
    }

    // The document as it was when the editor turned to another source. zh-CN: 编辑器转去另一个源时文档的样子.
    private String documentText() {
        String text = mDocumentText;
        mDocumentText = null;
        return text != null ? text : mInitialEditorSource;
    }

    private Map<String, List<BreakpointRequest>> breakpointRequests(DebugStartRequest request) {
        EditorBreakpointStore store = mEditorView.getBreakpointStore();
        Map<String, List<BreakpointRequest>> requests = new LinkedHashMap<>();
        for (String source : store.sources(null)) {
            List<BreakpointRequest> list = new ArrayList<>();
            for (EditorBreakpointSpec spec : store.breakpoints(source)) {
                if (spec.getEnabled()) {
                    list.add(spec.toRequest());
                }
            }
            requests.put(source, list);
        }
        // A document that is not kept in the store (no file of its own) still sends the marks of its gutter.
        // zh-CN: 不在存储中的文档 (没有自己的文件) 仍发送其行号栏上的标记.
        String started = request.getSession() != null ? DebugSourceNames.INSTANCE.normalize(request.getSession().getTarget().getSourceName()) : null;
        if (started != null && !requests.containsKey(started)) {
            List<BreakpointRequest> list = new ArrayList<>();
            for (EditorBreakpoint breakpoint : mEditorView.getBreakpointModelStore().getBreakpoints()) {
                if (breakpoint.getEnabled()) {
                    list.add(new BreakpointRequest(breakpoint.getLine() + 1, null, null, null));
                }
            }
            requests.put(started, list);
        }
        return requests;
    }

    private void setupEditor() {
        ScriptEditorEngine editor = mEditorView.editor;
        editor.setRedoUndoEnabled(false);
        editor.addCursorChangeCallback(this);
    }

    private void setInterrupted(boolean interrupted) {
        setMenuItemStatus(R.id.step_into, interrupted);
        setMenuItemStatus(R.id.step_over, interrupted);
        setMenuItemStatus(R.id.step_out, interrupted);
        setMenuItemStatus(R.id.resume, interrupted);
        if (!interrupted && mEditorView != null) {
            mExecutionLine = -1;
            mEditorView.editor.setDebuggingLine(-1);
        }
    }

    public void detachDebugger() {
        if (mDebugger == null || mDetached) {
            return;
        }
        mDetached = true;
        Log.d(LOG_TAG, "detachDebugger");
        boolean sourceChanged = mEditorView != null && mEditorView.getDebugSource() != null;
        mDebugger.detach();
        if (mPanel != null) {
            mPanel.stop();
        }
        if (mEditorView == null) {
            return;
        }
        ScriptEditorEngine editor = mEditorView.editor;
        if (sourceChanged) {
            mEditorView.setDebugText(documentText());
            mEditorView.showDebugSource(null);
        }
        mEditorView.setDebugRunLines(null);
        mEditorView.setDebugLinesMovedListener(null);
        mDebugger.setRunLines(null);
        editor.setRedoUndoEnabled(true);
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
        // When the stop is in another script (a module, for example), the editor shows the code of that script, read-only.
        // zh-CN: 停在其他脚本 (例如模块脚本) 中时, 编辑器只读显示该脚本的代码.
        showLocation(stop.getSourceName(), stop.getLine(), stop.getSourceText(), stop.getLine());
        setInterrupted(true);
        String message = stop.getMessage();
        if (message != null) {
            ViewUtils.showToast(mEditorView.getContext(), message, true);
        }
        mPanel.onStopped(stop);
    }

    @Override
    public void onContinued() {
        if (mEditorView == null || mDetached) {
            return;
        }
        setInterrupted(false);
        mPanel.onContinued();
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

    @Override
    public void onThreadsChanged() {
        if (mPanel != null && !mDetached) {
            mPanel.onThreadsChanged();
        }
    }

    @Override
    public void onBreakpointsVerified(@NonNull String source) {
        if (mPanel != null && !mDetached) {
            mPanel.onBreakpointsVerified(source);
        }
    }

    @Override
    public void onTargetExited() {
        if (mPanel != null && !mDetached) {
            mPanel.onTargetExited();
        }
    }

    @Override
    public void onDataBreakpointChanged(@NonNull DataBreakpointInfo info) {
        if (mPanel != null && !mDetached) {
            mPanel.onDataBreakpointChanged(info);
        }
    }

    // The started source shows the text of the editor as it was when debugging started; another source shows its text
    // read-only, with its own breakpoints in the gutter.
    // zh-CN: 所启动的源显示调试开始时编辑器中的文本; 其他源只读显示其文本, 行号栏显示它自己的断点.
    @Override
    public void showLocation(@NonNull String source, int line, @Nullable String text, int executionLine) {
        if (mEditorView == null || mDetached) {
            return;
        }
        ScriptEditorEngine editor = mEditorView.editor;
        String started = mDebugger.getStartedSource();
        String shown = mEditorView.getDebugSource();
        if (source.equals(started) || started == null && text == null) {
            if (shown != null) {
                mEditorView.setDebugText(documentText());
                mEditorView.showDebugSource(null);
            }
            if (started != null) {
                mDebugger.showing(started);
            }
        } else if (!source.equals(shown)) {
            if (text == null) {
                return;
            }
            if (shown == null) {
                mDocumentText = editor.getText();
            }
            mEditorView.setDebugText(text);
            mEditorView.showDebugSource(source);
            mDebugger.showing(source);
            if (mToldReadOnlySources.add(source)) {
                ViewUtils.showToast(mEditorView.getContext(), mEditorView.getContext().getString(R.string.text_editor_debug_panel_showing_source, PFiles.getName(source)));
            }
        }
        mCursorChangeFromUser = false;
        mExecutionLine = source.equals(started) && executionLine > 0 ? executionLine - 1 : -1;
        editor.setDebuggingLine(executionLine > 0 ? executionLine - 1 : -1);
        editor.jumpTo(Math.max(line - 1, 0), 0);
    }

    @Override
    public void onSelectionStopped(boolean stopped) {
        if (mEditorView == null || mDetached) {
            return;
        }
        setInterrupted(stopped);
    }

    @Override
    public void openExecuteDialog() {
        if (mEditorView == null || mDetached) {
            return;
        }
        new CodeEvaluateDialogBuilder(mEditorView.getContext())
                .codeEvaluator(this)
                .title(R.string.text_execute_code)
                .positiveColor(EditorDebugDialogColors.button())
                .negativeColor(EditorDebugDialogColors.button())
                .show();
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
        if (mDebugger == null || !mDebugger.isAttached() || mPanel == null) {
            return;
        }
        // Only the value of the latest cursor is shown; a hover reads it without calling script code.
        // zh-CN: 只显示最近一次光标位置的值; 悬停方式读取, 不调用脚本代码.
        mPanel.showCursorValue(findVariableOnCursor(line, ch));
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
        }
        // The lease of the core ends with the toolbar at the latest. zh-CN: 调试核心的租约最迟随工具栏结束.
        if (mDebugger != null && !mDetached) {
            mDetached = true;
            mDebugger.detach();
            if (mPanel != null) {
                mPanel.stop();
            }
        }
    }
}
