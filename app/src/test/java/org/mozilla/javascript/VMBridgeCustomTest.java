package org.mozilla.javascript;

import org.autojs.autojs.engine.RhinoJavaScriptEngine;
import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * JVM tests of the interface proxies of {@link VMBridge_custom} (feedback-680 P22, Q91). A JS function given where a Java
 * interface is expected becomes a proxy made by {@code VMBridge.instance}; from 6.8.0 to the fork fix the proxy was made in
 * Rhino's InterfaceAdapter, so an exception of such a callback on the UI thread ended the process, and the WrapFactory of the
 * creating script (docs/memory/ROADMAP.md P4.4) was never used. No thread is the UI thread in JVM tests (the mockable
 * android.jar throws from Looper); the UI thread case uses a bridge that says it is.
 * <p>
 * zh-CN: {@link VMBridge_custom} 接口代理的 JVM 测试 (feedback-680 P22, Q91). 在需要 Java 接口处传入的 JS 函数会变成由 {@code VMBridge.instance} 创建的代理;
 * 6.8.0 至 fork 修复之前代理在 Rhino 的 InterfaceAdapter 中创建, 因此这类回调在 UI 线程上的异常会结束进程, 创建脚本的 WrapFactory (memory P4.4) 也从未生效.
 * JVM 测试中没有线程是 UI 线程 (mockable android.jar 调用 Looper 会抛出异常); UI 线程的情形使用一个自称在 UI 线程上的 bridge.
 */
public class VMBridgeCustomTest {

    public static final class Holder {
        public Runnable runnable;
        public BooleanSupplier supplier;
        public WrapFactory seen;

        public void hold(Runnable runnable) {
            this.runnable = runnable;
        }

        public void holdSupplier(BooleanSupplier supplier) {
            this.supplier = supplier;
        }

        public void see() {
            seen = Context.getCurrentContext().getWrapFactory();
        }
    }

    private static final class UiThreadBridge extends VMBridge_custom {
        final List<RhinoJavaScriptEngine> exitedEngines = new ArrayList<>();
        final List<Throwable> exitCauses = new ArrayList<>();

        UiThreadBridge() throws InstantiationException {
            super();
        }

        @Override
        protected boolean isCallbackOnUiThread() {
            return true;
        }

        @Override
        protected void exitScript(RhinoJavaScriptEngine creatingEngine, Throwable e) {
            exitedEngines.add(creatingEngine);
            exitCauses.add(e);
            super.exitScript(creatingEngine, e);
        }
    }

    private static TopLevel scopeWith(Context cx, Holder holder) {
        cx.setInterpretedMode(true);
        TopLevel scope = cx.initStandardObjects();
        ScriptableObject.putProperty(scope, "holder", Context.javaToJS(holder, scope));
        return scope;
    }

    @Test
    public void proxiesOfJsFunctionsAreMadeByVmBridgeCustom() {
        Holder holder = new Holder();
        try (Context cx = Context.enter()) {
            cx.evaluateString(scopeWith(cx, holder), "holder.hold(function () {})", "proxy", 1, null);
        }
        assertTrue(VMBridge.instance instanceof VMBridge_custom);
        assertTrue(Proxy.isProxyClass(holder.runnable.getClass()));
        // The handler is a lambda of VMBridge_custom: a hidden class whose nest host is that class (not InterfaceAdapter or
        // VMBridge_jdk18, whose handlers are made when the proxy bypasses the override).
        // zh-CN: 处理器是 VMBridge_custom 中的 lambda: 一个以该类为嵌套宿主的隐藏类 (代理绕过重写时, 处理器来自 InterfaceAdapter 或 VMBridge_jdk18).
        assertSame(VMBridge_custom.class, Proxy.getInvocationHandler(holder.runnable).getClass().getNestHost());
    }

    @Test
    public void anExceptionOffTheUiThreadIsThrownToTheCaller() {
        Holder holder = new Holder();
        try (Context cx = Context.enter()) {
            cx.evaluateString(scopeWith(cx, holder), "holder.hold(function () { throw new Error('off the UI thread') })", "throw", 1, null);
        }
        RhinoException e = assertThrows(RhinoException.class, () -> holder.runnable.run());
        assertTrue(e.getMessage(), e.getMessage().contains("off the UI thread"));
    }

    @Test
    public void anExceptionOnTheUiThreadIsCaughtAndTheDefaultValueReturned() throws Exception {
        Holder holder = new Holder();
        UiThreadBridge bridge = new UiThreadBridge();
        // getInterfaceProxyHelper is protected in VMBridge_jdk18 (another package): call it as declared in VMBridge.
        // zh-CN: getInterfaceProxyHelper 在 VMBridge_jdk18 (另一个包) 中是 protected: 按 VMBridge 中的声明调用.
        VMBridge base = bridge;
        Runnable runnable;
        BooleanSupplier supplier;
        try (Context cx = Context.enter()) {
            TopLevel scope = scopeWith(cx, holder);
            cx.evaluateString(scope, "holder.hold(function () { throw new Error('runnable') });"
                    + "holder.holdSupplier(function () { throw new Error('supplier') })", "throw", 1, null);
            ContextFactory cf = cx.getFactory();
            ClassCache cache = ClassCache.get(scope);
            Function throwing = (Function) cx.evaluateString(scope, "(function () { throw new Error('on the UI thread') })", "f", 1, null);
            runnable = (Runnable) bridge.newInterfaceProxy(base.getInterfaceProxyHelper(cf, new Class<?>[]{Runnable.class}),
                    cf, (InterfaceAdapter) cache.getInterfaceAdapter(Runnable.class), throwing, scope);
            supplier = (BooleanSupplier) bridge.newInterfaceProxy(base.getInterfaceProxyHelper(cf, new Class<?>[]{BooleanSupplier.class}),
                    cf, (InterfaceAdapter) cache.getInterfaceAdapter(BooleanSupplier.class), throwing, scope);
        }
        // The exception is kept from the caller (the UI thread) and goes to the script that created the proxy; a plain Context has
        // no script engine to end (an AutoJsContext gives the engine bound when the proxy was made, ended with runtime.exit, as on
        // the device: tools/feedback-680/p22_ui_callback_check.py).
        // zh-CN: 异常不抛给调用者 (UI 线程), 而是交给创建代理的脚本; 普通 Context 没有要结束的脚本引擎 (AutoJsContext 给出创建代理时绑定的引擎, 用 runtime.exit 结束,
        // 见设备检查 tools/feedback-680/p22_ui_callback_check.py).
        runnable.run();
        assertFalse(supplier.getAsBoolean());
        assertEquals(2, bridge.exitCauses.size());
        for (int i = 0; i < 2; i++) {
            assertNull(bridge.exitedEngines.get(i));
            Throwable cause = bridge.exitCauses.get(i);
            assertTrue(String.valueOf(cause), cause instanceof RhinoException && cause.getMessage().contains("on the UI thread"));
        }
    }

    @Test
    public void theCallUsesTheWrapFactoryOfTheCreatingScriptAndGivesTheCurrentOneBack() {
        Holder holder = new Holder();
        WrapFactory creating = new WrapFactory();
        WrapFactory calling = new WrapFactory();
        try (Context cx = Context.enter()) {
            TopLevel scope = scopeWith(cx, holder);
            cx.setWrapFactory(creating);
            cx.evaluateString(scope, "holder.hold(function () { holder.see() })", "wrap", 1, null);
        }
        try (Context cx = Context.enter()) {
            cx.setWrapFactory(calling);
            holder.runnable.run();
            assertSame(creating, holder.seen);
            assertSame(calling, cx.getWrapFactory());
        }
        assertEquals(null, Context.getCurrentContext());
    }

}
