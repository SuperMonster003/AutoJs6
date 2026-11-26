package org.autojs.inrtslim;

/**
 * Program class of the runtime.loadJarWithClasspath item (docs/inrt-slim/ROADMAP.md P6.13), compiled against
 * SmokeClasspathBase; its jar (inrt-slim-smoke-cp-program.bin) holds this class only. It reads only the compile-time constant
 * of SmokeClasspathBase (inlined by javac): classpath jars do not join the runtime class loader chain, and a runtime
 * reference to them ends in NoClassDefFoundError, which a script cannot catch.
 * zh-CN: runtime.loadJarWithClasspath 冒烟项的程序类 (docs/inrt-slim/ROADMAP.md P6.13), 依赖 SmokeClasspathBase 编译;
 * 它的 jar (inrt-slim-smoke-cp-program.bin) 只含本类. 它只读 SmokeClasspathBase 的编译期常量 (由 javac 内联): classpath jar
 * 不进运行时的类加载链, 运行时引用它们会以脚本捕获不到的 NoClassDefFoundError 结束.
 */
public class SmokeClasspathProgram {
    public String echo(String value) {
        return SmokeClasspathBase.PREFIX + "-jar:" + value;
    }
}
