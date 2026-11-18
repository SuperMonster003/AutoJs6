package org.autojs.p72dbp;

import org.mozilla.javascript.Scriptable;

/** The watches of mode h, behind an interface free of DataWatches. zh-CN: 模式 h 的监视, 接口本身不引用 DataWatches. */
interface Installer {
    void install(Probe probe, Scriptable object, Scriptable array);

    String summary();

    void cancel();
}
