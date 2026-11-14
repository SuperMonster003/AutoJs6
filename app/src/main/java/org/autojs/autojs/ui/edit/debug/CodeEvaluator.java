package org.autojs.autojs.ui.edit.debug;

public interface CodeEvaluator {

    /**
     * Evaluates {@code code} and gives the result, or the message of the error, to {@code callback} on the main thread (3-Probe Debugger P1.9).
     * zh-CN: 对 {@code code} 求值, 在主线程上把结果或错误消息交给 {@code callback} (3-Probe Debugger P1.9).
     */
    void eval(String code, EditorDebugger.ResultCallback callback);

}
