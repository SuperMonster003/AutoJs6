package org.autojs.inrtslim;

import android.content.Intent;
import android.os.Build;
import android.system.Os;
import android.system.OsConstants;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.mozilla.javascript.Context;
import org.mozilla.javascript.ContextFactory;
import org.mozilla.javascript.GeneratedClassLoader;
import org.mozilla.javascript.ScriptableObject;
import org.mozilla.javascript.VarScope;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import dalvik.system.DexClassLoader;

/**
 * inrt-slim P2.1 (docs/inrt-slim/ROADMAP.md): converts the classes generated at runtime (Rhino JavaAdapter / ES6 classes
 * extending Java classes, and the subclasses of RuntimeJavaSubclassGenerator that RuntimeJavaSession defines) with legacy
 * dx 1.7.0 or with D8, both through `ClassFileDexer` of the host APK on the class path, then loads and calls them.
 * legacy_dx_check.py runs it with app_process, one process per mode, so every run measures the first conversion of a
 * process. Output: one `LDX|` line per conversion and per case.
 *
 * zh-CN: inrt-slim P2.1: 用旧版 dx 1.7.0 或 D8 (都经类路径上宿主 APK 的 `ClassFileDexer`) 转换运行时生成的类 (Rhino 的
 * JavaAdapter / 继承 Java 类的 ES6 class, 以及 RuntimeJavaSession 定义的 RuntimeJavaSubclassGenerator 子类), 然后加载并调用.
 * legacy_dx_check.py 用 app_process 运行, 每种模式一个进程, 所以每次运行都测得进程内的首次转换. 每次转换与每个用例输出一行 `LDX|`.
 */
public final class LegacyDxHarness {

    private static final String P = "LDX|";

    static String mode;
    static File work;
    static Method legacyDx;
    static Method d8;
    static int sequence;
    static String currentCase = "-";
    static int caseConversions;
    static String lastFailure;

    private LegacyDxHarness() {
    }

    public static void main(String[] args) throws Throwable {
        mode = args[0];
        work = new File(args[1]);
        File cases = new File(args[2]);
        if (!"dx".equals(mode) && !"d8".equals(mode) && !"warmup".equals(mode)) throw new IllegalArgumentException(mode);
        long start = System.nanoTime();
        Class<?> dexer = Class.forName("org.autojs.autojs.rhino.ClassFileDexer");
        legacyDx = dexer.getMethod("convertWithLegacyDx", File.class, File.class);
        d8 = dexer.getMethod("convertToDexJar", File.class, File.class, File.class);
        System.out.println(P + "ENV|sdk=" + Build.VERSION.SDK_INT + "|release=" + Build.VERSION.RELEASE + "|model=" + Build.MODEL
                + "|abi=" + Build.SUPPORTED_ABIS[0] + "|page=" + Os.sysconf(OsConstants._SC_PAGESIZE) + "|vm=" + System.getProperty("java.vm.version")
                + "|mode=" + mode);
        if ("warmup".equals(mode)) {
            Class.forName("com.legacy.android.dx.command.dexer.Main");
            Class.forName("com.android.tools.r8.D8");
            Class.forName("org.autojs.autojs.engine.RuntimeJavaSubclassGenerator");
            System.out.println(P + "END|warmup|" + ms(System.nanoTime() - start));
            System.out.flush();
            System.exit(0);
        }
        Factory factory = new Factory();
        factory.initApplicationClassLoader(LegacyDxHarness.class.getClassLoader());
        Context cx = factory.enterContext();
        try {
            VarScope scope = cx.initStandardObjects();
            ScriptableObject.putProperty(scope, "harness", Context.javaToJS(new Api(), scope));
            cx.evaluateString(scope, new String(readAll(new FileInputStream(cases)), "UTF-8"), cases.getName(), 1, null);
        } finally {
            Context.exit();
        }
        bridgeCases();
        if ("dx".equals(mode)) control();
        System.out.println(P + "END|" + mode + "|" + ms(System.nanoTime() - start));
        System.out.flush();
        // D8 leaves executor threads behind; the process has nothing else to do.
        // zh-CN: D8 会留下线程池线程; 进程已无其他工作.
        System.exit(0);
    }

    /** Called from cases.js. zh-CN: 由 cases.js 调用. */
    public static final class Api {
        public void begin(String name) {
            currentCase = name;
            caseConversions = 0;
            lastFailure = null;
        }

        public void pass(String name, String detail) {
            report(name, null, detail);
        }

        public void fail(String name, String detail) {
            report(name, detail, null);
        }
    }

    static void report(String name, String failure, String detail) {
        if (failure == null && caseConversions == 0) failure = "no class went through the converter";
        if (failure != null && lastFailure != null) failure = failure + " / converter: " + lastFailure;
        System.out.println(P + "CASE|" + name + "|" + (failure == null ? "PASS" : "FAIL") + "|conversions=" + caseConversions + "|"
                + clean(failure == null ? detail : failure));
    }

    static final class Factory extends ContextFactory {
        @Override
        protected Context makeContext() {
            Context cx = super.makeContext();
            cx.setInterpretedMode(true);
            cx.setLanguageVersion(Context.VERSION_ES6);
            return cx;
        }

        @Override
        protected GeneratedClassLoader createClassLoader(ClassLoader parent) {
            return new ConvertingLoader(parent);
        }
    }

    /**
     * Stands in for AndroidClassLoader.defineClass, with the converter chosen by the mode instead of by the API level.
     * zh-CN: 代替 AndroidClassLoader.defineClass, 转换器由模式而不是 API 级别决定.
     */
    static final class ConvertingLoader extends ClassLoader implements GeneratedClassLoader {
        ConvertingLoader(ClassLoader parent) {
            super(parent);
        }

        @Override
        public Class<?> defineClass(String name, byte[] data) {
            int index = ++sequence;
            caseConversions++;
            if (firstBytes == null) {
                firstBytes = data.clone();
                firstName = name;
            }
            try {
                File input = new File(work, "in-" + index + ".jar");
                File output = new File(work, "out-" + index + ".jar");
                ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(input));
                try {
                    zip.putNextEntry(new ZipEntry(name.replace('.', '/') + ".class"));
                    zip.write(data);
                    zip.closeEntry();
                } finally {
                    zip.close();
                }
                long t0 = System.nanoTime();
                if ("dx".equals(mode)) legacyDx.invoke(null, input, output);
                else d8.invoke(null, input, output, work);
                long t1 = System.nanoTime();
                String dexVersion = dexVersion(output);
                long dexBytes = output.length();
                if (!output.setReadOnly()) throw new IOException("setReadOnly failed: " + output);
                Class<?> type = new DexClassLoader(output.getPath(), work.getPath(), null, getParent()).loadClass(name);
                long t2 = System.nanoTime();
                int minor = ((data[4] & 0xff) << 8) | (data[5] & 0xff);
                int major = ((data[6] & 0xff) << 8) | (data[7] & 0xff);
                System.out.println(P + "CONVERT|" + index + "|" + currentCase + "|" + name + "|class=" + major + "." + minor + "|bytes=" + data.length
                        + "|sha=" + sha(data) + "|dex=" + dexVersion + "|dexBytes=" + dexBytes + "|convertMs=" + ms(t1 - t0) + "|loadMs=" + ms(t2 - t1));
                return type;
            } catch (Throwable e) {
                Throwable cause = e instanceof InvocationTargetException ? e.getCause() : e;
                lastFailure = describe(cause);
                System.out.println(P + "CONVERT_FAIL|" + index + "|" + currentCase + "|" + name + "|" + clean(lastFailure));
                throw new RuntimeException("conversion failed for " + name + ": " + lastFailure, cause);
            }
        }

        @Override
        public void linkClass(Class<?> type) {
        }
    }

    // RuntimeJavaSession (the Java bridge of the Node / Bun engines) defines these through ClassFileDexer.convertGeneratedToDexJar.
    // zh-CN: RuntimeJavaSession (Node / Bun 引擎的 Java 桥接) 经 ClassFileDexer.convertGeneratedToDexJar 定义这些类.
    static void bridgeCases() throws Exception {
        Class<?> generator = Class.forName("org.autojs.autojs.engine.RuntimeJavaSubclassGenerator");
        final Object instance = generator.getField("INSTANCE").get(null);
        final Method methods = generator.getMethod("methods", Class.class, List.class, Set.class);
        final Method generate = generator.getMethod("generate", String.class, Class.class, List.class, List.class);
        final Class<?> handlerType = Class.forName("org.autojs.autojs.engine.RuntimeJavaCallbackHandler");

        bridgeCase("bridgeAbstractListRunnable", instance, methods, generate, handlerType, java.util.AbstractList.class,
                Collections.<Class<?>>singletonList(Runnable.class), new String[]{"get", "size", "run"}, "[b0, b1]|ran", new Check() {
                    @Override
                    public String run(Class<?> type, Object value, final List<String> calls) throws Exception {
                        Thread thread = new Thread((Runnable) value);
                        thread.start();
                        thread.join();
                        return value.toString() + "|" + (calls.contains("run") ? "ran" : "not run");
                    }
                });
        bridgeCase("bridgeWebViewClient", instance, methods, generate, handlerType, WebViewClient.class,
                Collections.<Class<?>>emptyList(), new String[]{"onPageFinished"}, "onPageFinished|super ok|true", new Check() {
                    @Override
                    public String run(Class<?> type, Object value, List<String> calls) throws Exception {
                        ((WebViewClient) value).onPageFinished(null, "https://example.com/");
                        type.getMethod("__autojs6_super_0", WebView.class, String.class).invoke(value, null, "https://example.com/");
                        return calls.get(0) + "|super ok|" + (value instanceof WebViewClient);
                    }
                });
        bridgeCase("bridgeBroadcastReceiver", instance, methods, generate, handlerType, android.content.BroadcastReceiver.class,
                Collections.<Class<?>>emptyList(), new String[]{"onReceive"}, "onReceive|false", new Check() {
                    @Override
                    public String run(Class<?> type, Object value, List<String> calls) throws Exception {
                        android.content.BroadcastReceiver receiver = (android.content.BroadcastReceiver) value;
                        receiver.onReceive(null, new Intent("org.autojs.inrtslim.TEST"));
                        return calls.get(0) + "|" + receiver.isOrderedBroadcast();
                    }
                });
        bridgeCase("bridgeLongBinaryOperator", instance, methods, generate, handlerType, Object.class,
                Collections.<Class<?>>singletonList(java.util.function.LongBinaryOperator.class), new String[]{"applyAsLong"}, "42|applyAsLong", new Check() {
                    @Override
                    public String run(Class<?> type, Object value, List<String> calls) throws Exception {
                        return ((java.util.function.LongBinaryOperator) value).applyAsLong(40L, 2L) + "|" + calls.get(0);
                    }
                });
    }

    /**
     * Negative control: the first generated class with its version raised to 52 must be refused, which shows that the
     * dx mode really ran legacy dx 1.7.0 (it refuses class file version 52 and later).
     * zh-CN: 反向对照: 首个生成类的版本改成 52 后必须被拒绝, 说明 dx 模式确实运行了旧版 dx 1.7.0 (它拒绝 52 及以上的 class 文件).
     */
    static void control() {
        String result;
        try {
            byte[] data = firstBytes.clone();
            data[6] = 0;
            data[7] = 52;
            File input = new File(work, "control.jar");
            ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(input));
            try {
                zip.putNextEntry(new ZipEntry(firstName.replace('.', '/') + ".class"));
                zip.write(data);
                zip.closeEntry();
            } finally {
                zip.close();
            }
            legacyDx.invoke(null, input, new File(work, "control-out.jar"));
            result = "FAIL|legacy dx accepted class file version 52";
        } catch (InvocationTargetException e) {
            result = (e.getCause() instanceof IOException ? "PASS|" : "FAIL|") + clean(describe(e.getCause()));
        } catch (Throwable e) {
            result = "FAIL|" + clean(describe(e));
        }
        System.out.println(P + "CONTROL|dxRefusesVersion52|" + result);
    }

    static byte[] firstBytes;
    static String firstName;

    interface Check {
        String run(Class<?> type, Object value, List<String> calls) throws Exception;
    }

    @SuppressWarnings("unchecked")
    static void bridgeCase(String name, Object instance, Method methods, Method generate, Class<?> handlerType, Class<?> base,
                           List<Class<?>> interfaces, String[] handlers, String expected, Check check) {
        new Api().begin(name);
        try {
            final List<Method> selected = (List<Method>) methods.invoke(instance, base, interfaces, new HashSet<String>(Arrays.asList(handlers)));
            String className = "org.autojs.runtime.generated.Adapter_inrt_slim_" + name;
            byte[] bytes = (byte[]) generate.invoke(instance, className, base, interfaces, selected);
            ConvertingLoader loader = new ConvertingLoader(LegacyDxHarness.class.getClassLoader());
            Class<?> type = loader.defineClass(className, bytes);
            final List<String> calls = Collections.synchronizedList(new ArrayList<String>());
            Object handler = Proxy.newProxyInstance(LegacyDxHarness.class.getClassLoader(), new Class<?>[]{handlerType}, new InvocationHandler() {
                @Override
                public Object invoke(Object proxy, Method method, Object[] args) {
                    if (!"invoke".equals(method.getName())) {
                        if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                        if ("equals".equals(method.getName())) return proxy == args[0];
                        return "handler";
                    }
                    String called = selected.get((Integer) args[1]).getName();
                    calls.add(called);
                    Object[] arguments = (Object[]) args[2];
                    if ("get".equals(called)) return "b" + arguments[0];
                    if ("size".equals(called)) return 2;
                    if ("applyAsLong".equals(called)) return (Long) arguments[0] + (Long) arguments[1];
                    return null;
                }
            });
            Object value = type.getConstructor(handlerType).newInstance(handler);
            String actual = check.run(type, value, calls);
            if (expected.equals(actual)) report(name, null, actual);
            else report(name, "expected " + expected + ", got " + actual, null);
        } catch (Throwable e) {
            report(name, describe(e instanceof InvocationTargetException ? e.getCause() : e), null);
        }
    }

    static String dexVersion(File jar) throws IOException {
        ZipFile zip = new ZipFile(jar);
        try {
            ZipEntry entry = zip.getEntry("classes.dex");
            if (entry == null) return "none";
            InputStream in = zip.getInputStream(entry);
            try {
                byte[] header = new byte[8];
                int read = 0;
                while (read < 8) {
                    int n = in.read(header, read, 8 - read);
                    if (n < 0) break;
                    read += n;
                }
                return new String(header, 4, 3, "US-ASCII");
            } finally {
                in.close();
            }
        } finally {
            zip.close();
        }
    }

    static String describe(Throwable e) {
        StringBuilder text = new StringBuilder();
        for (Throwable t = e; t != null && text.length() < 600; t = t.getCause() == t ? null : t.getCause()) {
            if (text.length() > 0) text.append(" <- ");
            text.append(t.getClass().getName()).append(": ").append(t.getMessage());
        }
        return text.toString();
    }

    static String clean(String text) {
        return text == null ? "" : text.replace('\n', ' ').replace('\r', ' ').replace('|', '/');
    }

    static String ms(long nanos) {
        return String.format(java.util.Locale.ROOT, "%.1f", nanos / 1e6);
    }

    static String sha(byte[] data) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
        StringBuilder hex = new StringBuilder();
        for (int i = 0; i < 6; i++) hex.append(String.format("%02x", digest[i]));
        return hex.toString();
    }

    static byte[] readAll(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }
}
