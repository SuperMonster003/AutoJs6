package org.autojs.inrtslim;

/**
 * Class of the jar that the packaged app smoke loads with runtime.loadJar (tools/inrt-slim/smoke/smoke_check.py builds it).
 * zh-CN: 打包应用冒烟用 runtime.loadJar 加载的 jar 中的类 (由 tools/inrt-slim/smoke/smoke_check.py 构建).
 */
public class SmokeJar {
    public String echo(String value) {
        return "smoke-jar:" + value;
    }
}
