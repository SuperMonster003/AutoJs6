package org.autojs.inrtslim;

/**
 * Class of the AAR that the packaged app smoke loads with runtime.loadAar (tools/inrt-slim/smoke/smoke_check.py builds it
 * into the classes.jar of inrt-slim-smoke.aar).
 * zh-CN: 打包应用冒烟用 runtime.loadAar 加载的 AAR 中的类 (由 tools/inrt-slim/smoke/smoke_check.py 放进 inrt-slim-smoke.aar 的 classes.jar).
 */
public class SmokeAar {
    public String echo(String value) {
        return "smoke-aar:" + value;
    }
}
