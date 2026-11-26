package org.autojs.inrtslim;

/**
 * Library class of the runtime.loadJarWithClasspath item (docs/inrt-slim/ROADMAP.md P6.13): the smoke writes its jar at
 * runtime (shipped as inrt-slim-smoke-cp-base.bin) and passes it as the classpath of SmokeClasspathProgram. Classpath jars
 * are compile-time inputs of D8 only and are not put on the runtime class loader chain (AndroidClassLoader), so the program
 * uses its compile-time constant only, which javac inlines.
 * zh-CN: runtime.loadJarWithClasspath 冒烟项的库类 (docs/inrt-slim/ROADMAP.md P6.13): 冒烟在运行时写出它的 jar
 * (以 inrt-slim-smoke-cp-base.bin 随项目打包), 作为 SmokeClasspathProgram 的 classpath 传入. classpath jar 只是 D8 的编译期输入,
 * 不进运行时的类加载链 (AndroidClassLoader), 所以程序类只用它的编译期常量, 由 javac 内联.
 */
public class SmokeClasspathBase {
    public static final String PREFIX = "smoke-classpath";
}
