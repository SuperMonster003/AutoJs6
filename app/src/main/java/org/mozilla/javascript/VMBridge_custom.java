package org.mozilla.javascript;

import android.util.Log;
import org.autojs.autojs.engine.RhinoJavaScriptEngine;
import org.autojs.autojs.rhino.AutoJsContext;
import org.mozilla.javascript.jdk18.VMBridge_jdk18;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import static org.autojs.autojs.util.RhinoUtils.isUiThread;

@SuppressWarnings("unused")
public class VMBridge_custom extends VMBridge_jdk18 {

    // @Hint by SuperMonster003 on Oct 30, 2022.
    //  ! Current class was used in method `org.mozilla.javascript.VMBridge.makeInstance`.
    //  ! zh-CN: 当前类在 `org.mozilla.javascript.VMBridge.makeInstance` 方法中被使用.

    private static final String LOG_TAG = VMBridge_custom.class.getSimpleName();

    @SuppressWarnings("RedundantThrows")
    public VMBridge_custom() throws SecurityException, InstantiationException {
        /* Empty body. */
    }

    @Override
    protected Object newInterfaceProxy(Object proxyHelper, ContextFactory cf, InterfaceAdapter adapter, Object target, VarScope topScope) {
        Context context = Context.getCurrentContext();
        InterfaceAdapterWrapper adapterWrapper = new InterfaceAdapterWrapper(adapter, context);
        // The script that made the proxy, taken now as its WrapFactory is: on the main thread, which every running UI script
        // shares, the engine bound when the callback throws may be a newer UI script. Weak, so that a proxy kept after its
        // script ended does not keep that script.
        // zh-CN: 创建代理的脚本, 与其 WrapFactory 一样在此时取得: 在所有运行中的 UI 脚本共用的主线程上, 回调抛出异常时绑定的引擎可能是更新的 UI 脚本.
        // 使用弱引用, 脚本结束后仍被保留的代理不会因此持有该脚本.
        WeakReference<RhinoJavaScriptEngine> creatingEngine = new WeakReference<>(
                context instanceof AutoJsContext ? ((AutoJsContext) context).getRhinoJavaScriptEngine() : null);
        // --- The following code is copied from super class --
        Constructor<?> c = (Constructor<?>) proxyHelper;
        InvocationHandler handler = (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                String methodName = method.getName();
                if (methodName.equals("equals")) {
                    Object other = args[0];
                    return proxy == other;
                }

                if (methodName.equals("hashCode")) {
                    return target.hashCode();
                }

                if (methodName.equals("toString")) {
                    return "Proxy[" + target.toString() + "]";
                }
            }
            // Add thread check
            // Check if the current thread is ui thread
            if (isCallbackOnUiThread()) {
                // If so, catch any exception of invoking
                // Because an exception on ui thread will cause the whole app to crash
                try {
                    Object result = adapterWrapper.invoke(cf, target, topScope, proxy, method, args);
                    return castReturnValue(method, result);
                } catch (ContinuationPending pending) {
                    return defaultValue(method.getReturnType());
                } catch (Throwable e) {
                    e.printStackTrace();
                    exitScript(creatingEngine.get(), e);
                    // even if we caught the exception, we must return a value to for the method call.
                    return defaultValue(method.getReturnType());
                }
            } else {
                return castReturnValue(method, adapterWrapper.invoke(cf, target, topScope, proxy, method, args));
            }
        };

        // --- The following code is copied from super class --
        try {
            return /* proxy = */ c.newInstance(handler);
        } catch (InvocationTargetException e) {
            throw Context.throwAsScriptRuntimeEx(e);
        } catch (IllegalAccessException | InstantiationException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Whether a callback runs on the UI thread, where an uncaught exception would end the process instead of the script. The
     * mockable android.jar of JVM unit tests throws from Looper: no thread is the UI thread there. Since feedback-680 P22 the
     * proxies are made here again: the upstream merge of Rhino in 2026-07 made them in InterfaceAdapter, so from 6.8.0 this
     * class was not used and such an exception ended the process.
     * <p>
     * zh-CN: 回调是否运行在 UI 线程上 (UI 线程上未捕获的异常会结束进程而不只是脚本). JVM 单元测试的 mockable android.jar 调用 Looper 会抛出异常: 那里没有
     * 线程是 UI 线程. 自 feedback-680 P22 起代理重新由本类创建: 2026-07 的 Rhino 上游合并改为在 InterfaceAdapter 中创建代理, 因此 6.8.0 起本类未被使用,
     * 这类异常会结束进程.
     */
    protected boolean isCallbackOnUiThread() {
        try {
            return isUiThread();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Ends the script that created the proxy, after its callback threw on the UI thread; the exception goes to that script
     * (its console shows it) instead of the UI thread. When that script has ended already, no script is ended (the exception
     * is only logged).
     * <p>
     * zh-CN: 回调在 UI 线程上抛出异常后, 结束创建代理的脚本; 异常交给该脚本 (在其控制台显示), 而不抛给 UI 线程. 该脚本已经结束时不结束任何脚本 (异常只写入日志).
     */
    protected void exitScript(RhinoJavaScriptEngine creatingEngine, Throwable e) {
        // @Reference to aiselp (https://github.com/aiselp) by SuperMonster003 on Nov 7, 2023.
        //  ! https://github.com/kkevsekk1/AutoX/commit/9cfeb00280447ef2807bdc5e195095d5a83afb39#diff-18d5934044cd3d259e52c3b1053ecd57e653ae70d14a7c0f31700029e97da239
        if (creatingEngine == null || creatingEngine.isDestroyed()) {
            return;
        }
        // notify the script thread to exit
        var runtime = creatingEngine.getRuntime();
        Log.d(LOG_TAG, "runtime = " + runtime);
        runtime.exit(e);
    }

    // cast the return value to boolean if needed.
    // if a javascript function that implements a java interface returns nothing,
    // it will be regarded as "false", like javascript behavior, instead of reporting error "undefined cannot be cast to boolean"
    protected Object castReturnValue(Method method, Object returnValue) {
        if (method.getReturnType().equals(Boolean.TYPE) || method.getReturnType().equals(Boolean.class)) {
            return ScriptRuntime.toBoolean(returnValue);
        }
        return returnValue;
    }

    protected Object defaultValue(Class<?> type) {
        if (type.equals(Boolean.TYPE) || type.equals(Boolean.class)) {
            return false;
        }
        if (type.equals(Integer.TYPE) || type.equals(Integer.class)) {
            return 0;
        }
        if (type.equals(Long.TYPE) || type.equals(Long.class)) {
            return 0L;
        }
        if (type.equals(Float.TYPE) || type.equals(Float.class)) {
            return 0F;
        }
        if (type.equals(Double.TYPE) || type.equals(Double.class)) {
            return 0.0;
        }
        if (type.equals(Byte.TYPE) || type.equals(Byte.class)) {
            return (byte) 0;
        }
        if (type.equals(Character.TYPE) || type.equals(Character.class)) {
            return (char) 0;
        }
        if (type.isAssignableFrom(CharSequence.class)) {
            return "";
        }
        return null;
    }

    private static class InterfaceAdapterWrapper {

        private final InterfaceAdapter mInterfaceAdapter;

        // The WrapFactory of the script that created the proxy, taken when it was created. The proxy used to keep the creating
        // thread's Context and read its WrapFactory at every call: on a thread shared by several scripts (the main thread) that is
        // whatever engine was bound last, and the Context kept after the thread exited it (docs/memory/ROADMAP.md H4 / P4.4).
        // zh-CN: 创建代理的脚本的 WrapFactory, 在创建时取得. 以前代理持有创建线程的 Context 并在每次调用时读取其 WrapFactory: 在多个脚本共用的线程 (主线程) 上
        // 那是最后绑定的引擎, 且该线程退出 Context 后代理仍持有它 (docs/memory/ROADMAP.md H4 / P4.4).
        private final WrapFactory mCallerWrapFactory;

        private InterfaceAdapterWrapper(InterfaceAdapter interfaceAdapter, Context callerContext) {
            mInterfaceAdapter = interfaceAdapter;
            mCallerWrapFactory = callerContext != null ? callerContext.getWrapFactory() : null;
        }

        public Object invoke(ContextFactory cf, Object target, VarScope topScope, Object thisObject, Method method, Object[] args) {
            ContextAction<Object> action = cx -> invokeImpl(cx, target, topScope, thisObject, method, args);
            return call(cf, action);
        }

        private Object call(ContextFactory cf, ContextAction<Object> action) {
            Context cx = Context.enter(null, cf);
            // The Context may be entered already (the main thread of a running UI script): give its WrapFactory back afterwards.
            // zh-CN: 该 Context 可能已被进入 (运行中 UI 脚本的主线程): 调用结束后还原其 WrapFactory.
            WrapFactory previous = cx.getWrapFactory();
            if (mCallerWrapFactory != null) cx.setWrapFactory(mCallerWrapFactory);
            try {
                return action.run(cx);
            } finally {
                cx.setWrapFactory(previous);
                Context.exit();
            }
        }

        public Object invokeImpl(Context cx, Object target, VarScope topScope, Object thisObject, Method method, Object[] args) {
            cx.isContinuationsTopCall = true;
            return mInterfaceAdapter.invokeImpl(cx, target, topScope, thisObject, method, args);
        }

    }

}
