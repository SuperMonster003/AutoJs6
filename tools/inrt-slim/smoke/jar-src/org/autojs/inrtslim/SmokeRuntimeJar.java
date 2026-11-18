package org.autojs.inrtslim;

/**
 * Class of the jar that the packaged app smoke writes at runtime and loads with runtime.loadJar (shipped as
 * inrt-slim-smoke-runtime.bin, so packaging does not convert it to DEX).
 * zh-CN: 打包应用冒烟在运行时写出并用 runtime.loadJar 加载的 jar 中的类 (以 inrt-slim-smoke-runtime.bin 随项目打包, 打包时不会转换为 DEX).
 */
public class SmokeRuntimeJar {
    public String echo(String value) {
        return "smoke-runtime-jar:" + value;
    }
}
