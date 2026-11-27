package org.autojs.autojs.script;

import static org.autojs.autojs.engine.RhinoJavaScriptEngine.JS_BEAUTIFY_PATH;
import static org.autojs.autojs.engine.RhinoJavaScriptEngine.JS_BEAUTIFY_FILE;

import android.content.Context;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.autojs.autojs.engine.module.AssetAndUrlModuleSourceProvider;
import org.autojs.autojs.pio.PFiles;
import org.mozilla.javascript.CompilerEnvirons;
import org.mozilla.javascript.EvaluatorException;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.ImporterTopLevel;
import org.mozilla.javascript.Parser;
import org.mozilla.javascript.RhinoException;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.commonjs.module.RequireBuilder;
import org.mozilla.javascript.commonjs.module.provider.ModuleSourceProvider;
import org.mozilla.javascript.commonjs.module.provider.SoftCachingModuleScriptProvider;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Created by Stardust on Apr 12, 2017.
 * Modified by SuperMonster003 as of Nov 27, 2026.
 */
public class JsBeautifier {

    public interface Callback {

        void onSuccess(String beautifiedCode);

        /**
         * Formatting failed and the code was not changed. Since 6.8.1 the exception is a {@link FormatException}.
         * zh-CN: 格式化失败, 代码没有改动. 自 6.8.1 起异常是 {@link FormatException}.
         */
        void onException(Exception e);
    }

    /**
     * Why formatting failed (feedback-680 P33.2 / P33.3). zh-CN: 格式化失败的原因.
     */
    public static class FormatException extends Exception {

        public enum Reason {
            /** The formatter could not run (for example, it failed to start). zh-CN: 格式化器无法运行. */
            ENGINE_ERROR,
            /** The input parses but the formatted code does not, so the result is refused. zh-CN: 原代码能解析而格式化结果不能, 结果被拒绝. */
            OUTPUT_INVALID,
            /** Not enough memory, usually because the file is very large. zh-CN: 内存不足, 通常是文件过大. */
            OUT_OF_MEMORY,
            /** The code is nested too deeply. zh-CN: 代码嵌套过深. */
            NESTED_TOO_DEEP,
        }

        private final Reason mReason;
        private final int mLine;
        private final String mDetail;

        public FormatException(@NonNull Reason reason, int line, @Nullable String detail, @Nullable Throwable cause) {
            super(reason + (line > 0 ? " at line " + line : "") + (detail != null ? ": " + detail : ""), cause);
            mReason = reason;
            mLine = line;
            mDetail = detail;
        }

        @NonNull
        public Reason getReason() {
            return mReason;
        }

        /**
         * 1-based line of the syntax error in the formatted code for {@link Reason#OUTPUT_INVALID}, otherwise 0.
         * zh-CN: {@link Reason#OUTPUT_INVALID} 时格式化结果中语法错误所在的行 (从 1 开始), 其他情况为 0.
         */
        public int getLine() {
            return mLine;
        }

        /**
         * A short English detail (the parser or engine message), or null. zh-CN: 简短的英文细节 (解析器或引擎的消息), 可能为 null.
         */
        @Nullable
        public String getDetail() {
            return mDetail;
        }
    }

    /**
     * Reads the source of beautify.js. zh-CN: 读取 beautify.js 的源码.
     */
    public interface SourceReader {
        String read() throws IOException;
    }

    /**
     * The formatter itself, free of Android views so that JVM unit tests can run it. Not thread-safe: calls are made
     * from one thread (the executor of {@link JsBeautifier}).
     * zh-CN: 格式化器本体, 不依赖 Android 视图, JVM 单元测试可直接运行. 非线程安全, 由同一线程调用.
     */
    public static class Engine {

        private static final int DETAIL_MAX_LENGTH = 200;

        private final SourceReader mSourceReader;
        private final ModuleSourceProvider mModuleSourceProvider;
        private Scriptable mScope;
        private Function mFunction;

        public Engine(@NonNull SourceReader sourceReader, @NonNull ModuleSourceProvider moduleSourceProvider) {
            mSourceReader = sourceReader;
            mModuleSourceProvider = moduleSourceProvider;
        }

        /**
         * Formats the code. Throws instead of returning code that no longer parses; the caller keeps the original text.
         * zh-CN: 格式化代码. 结果无法解析时抛出异常而不是返回它, 调用方保留原文.
         */
        @NonNull
        public String format(@NonNull String code) throws FormatException {
            org.mozilla.javascript.Context cx = enter();
            try {
                prepare(cx);
                Object result = mFunction.call(cx, mScope, mScope, new Object[]{code});
                String output = org.mozilla.javascript.Context.toString(result);
                verify(code, output);
                return output;
            } catch (FormatException e) {
                throw e;
            } catch (OutOfMemoryError e) {
                throw new FormatException(FormatException.Reason.OUT_OF_MEMORY, 0, null, e);
            } catch (StackOverflowError e) {
                throw new FormatException(FormatException.Reason.NESTED_TOO_DEEP, 0, null, e);
            } catch (Exception e) {
                throw new FormatException(FormatException.Reason.ENGINE_ERROR, 0, describe(e), e);
            } finally {
                org.mozilla.javascript.Context.exit();
            }
        }

        /**
         * Compiles beautify.js ahead of the first call. zh-CN: 提前编译 beautify.js.
         */
        public void prepare() throws FormatException {
            org.mozilla.javascript.Context cx = enter();
            try {
                prepare(cx);
            } catch (Exception | StackOverflowError | OutOfMemoryError e) {
                throw new FormatException(FormatException.Reason.ENGINE_ERROR, 0, describe(e), e);
            } finally {
                org.mozilla.javascript.Context.exit();
            }
        }

        private static org.mozilla.javascript.Context enter() {
            org.mozilla.javascript.Context cx = org.mozilla.javascript.Context.enter();
            cx.setLanguageVersion(org.mozilla.javascript.Context.VERSION_1_8);
            cx.setOptimizationLevel(-1);
            return cx;
        }

        private void prepare(org.mozilla.javascript.Context cx) throws IOException {
            if (mFunction != null) {
                return;
            }
            ImporterTopLevel topLevel = new ImporterTopLevel();
            topLevel.initStandardObjects(cx, false);
            Scriptable scope = topLevel.getGlobalThis();
            // Rhino 2.0 separates the top level from the global object, and evaluating code needs the global object's
            // parent scope (the top level), as in org.autojs.autojs.rhino.TopLevelScope. Without it every call failed
            // with "Scriptable scope has no parent VarScope" since 6.8.0 (feedback-680 P33.2).
            // zh-CN: Rhino 2.0 把顶层作用域与全局对象分开, 执行代码需要全局对象的父作用域 (顶层), 同 TopLevelScope.
            //  ! 缺少它时自 6.8.0 起每次格式化都报 "Scriptable scope has no parent VarScope".
            scope.setParentScope(topLevel);
            new RequireBuilder()
                    .setModuleScriptProvider(new SoftCachingModuleScriptProvider(mModuleSourceProvider))
                    .setSandboxed(false)
                    .createRequire(cx, topLevel)
                    .install(topLevel);
            Object function = cx.evaluateString(scope, mSourceReader.read(), "<js_beautify>", 1, null);
            if (!(function instanceof Function)) {
                throw new IllegalStateException("beautify.js did not evaluate to a function");
            }
            mScope = scope;
            mFunction = (Function) function;
        }

        /**
         * Refuses output that no longer parses although the input does (the formatter only changes whitespace, so
         * that means it split or merged tokens). Input that Rhino cannot parse is not checked, so syntax this check
         * does not know about is never refused.
         * zh-CN: 原代码能解析而格式化结果不能时拒绝结果 (格式化只改空白, 出现这种情况说明拆开或合并了记号).
         *  ! Rhino 无法解析的原代码不做检查, 因此不会误拒检查器不认识的语法.
         */
        static void verify(@NonNull String input, @NonNull String output) throws FormatException {
            if (input.equals(output) || parseError(input) != null) {
                return;
            }
            EvaluatorException error = parseError(output);
            if (error != null) {
                throw new FormatException(FormatException.Reason.OUTPUT_INVALID, Math.max(error.lineNumber(), 0), shorten(error.details()), error);
            }
        }

        @Nullable
        private static EvaluatorException parseError(@NonNull String source) {
            CompilerEnvirons environs = new CompilerEnvirons();
            environs.setLanguageVersion(org.mozilla.javascript.Context.VERSION_ES6);
            environs.setRecordingComments(false);
            environs.setRecordingLocalJsDocComments(false);
            try {
                new Parser(environs).parse(source, "<format>", 1);
                return null;
            } catch (EvaluatorException e) {
                return e;
            }
        }

        @NonNull
        private static String describe(@NonNull Throwable e) {
            String message = e instanceof RhinoException ? ((RhinoException) e).details() : e.getMessage();
            return shorten(e.getClass().getSimpleName() + (message != null ? ": " + message : ""));
        }

        @Nullable
        private static String shorten(@Nullable String text) {
            if (text == null) {
                return null;
            }
            String line = text.replaceAll("\\s+", " ").trim();
            return line.length() > DETAIL_MAX_LENGTH ? line.substring(0, DETAIL_MAX_LENGTH) + "..." : line;
        }
    }

    private final ExecutorService mExecutor = Executors.newSingleThreadExecutor();
    private final Engine mEngine;

    private View mView;

    public JsBeautifier(View view) {
        Context context = view.getContext();
        mView = view;
        mEngine = new Engine(() -> {
            try (InputStream is = context.getAssets().open(JS_BEAUTIFY_FILE)) {
                return PFiles.read(is);
            }
        }, new AssetAndUrlModuleSourceProvider(
                context,
                JS_BEAUTIFY_PATH,
                Collections.singletonList(new File(File.separator).toURI())
        ));
    }

    public void beautify(final String code, final Callback callback) {
        mExecutor.execute(() -> {
            String beautifiedCode;
            try {
                beautifiedCode = mEngine.format(code);
            } catch (FormatException e) {
                post(() -> callback.onException(e));
                return;
            }
            post(() -> callback.onSuccess(beautifiedCode));
        });
    }

    public void prepare() {
        mExecutor.execute(() -> {
            try {
                mEngine.prepare();
            } catch (FormatException e) {
                // Reported again by the next beautify call, which compiles once more.
                // zh-CN: 下次格式化会重新编译并报告.
                e.printStackTrace();
            }
        });
    }

    private void post(Runnable action) {
        View view = mView;
        if (view != null) {
            view.post(action);
        }
    }

    public void shutdown() {
        mExecutor.shutdownNow();
        mView = null;
    }

}
