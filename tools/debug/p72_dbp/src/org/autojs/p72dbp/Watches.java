package org.autojs.p72dbp;

import java.util.ArrayList;
import java.util.List;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.DataWatches;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.VarScope;

/**
 * Mode h: a watch on every location the workloads write (register local s of loopLocal, property x, element 5 of the
 * array, closure variable c of loopClosure); each listener only counts. Loaded only with the hooked jar.
 *
 * <p>zh-CN: 模式 h: 监视负载写入的每个位置 (loopLocal 的寄存器局部变量 s, 属性 x, 数组元素 5, loopClosure 的闭包变量 c), 监听器只计数.
 * 只随带钩子的 jar 加载.
 */
final class Watches implements Installer, Probe.OnEnter {
    private static final class Counter implements DataWatches.Listener {
        long hits;

        @Override
        public void onWrite(Context cx, DataWatches.Watch watch, Object newValue) {
            hits++;
        }
    }

    private final Counter local = new Counter();
    private final Counter prop = new Counter();
    private final Counter elem = new Counter();
    private final Counter closure = new Counter();
    private final List<DataWatches.Watch> watches = new ArrayList<>();
    private Probe probe;

    @Override
    public void install(Probe probe, Scriptable object, Scriptable array) {
        this.probe = probe;
        add(DataWatches.watchProperty(object, "x", prop));
        add(DataWatches.watchProperty(array, Integer.valueOf(5), elem));
        probe.onEnter = this;
    }

    @Override
    public void onEnter(String function, VarScope activation) {
        if ("loopLocal".equals(function)) {
            add(DataWatches.watchVariable(activation, "s", local));
        } else if ("loopClosure".equals(function)) {
            add(DataWatches.watchVariable(activation, "c", closure));
        }
    }

    private void add(DataWatches.Watch watch) {
        if (watch != null) {
            watches.add(watch);
        }
    }

    @Override
    public String summary() {
        int registers = 0;
        for (DataWatches.Watch watch : watches) {
            if (watch.isRegister()) {
                registers++;
            }
        }
        return "watched=" + watches.size() + " registers=" + registers + " hits=" + local.hits + "/" + prop.hits + "/"
                + elem.hits + "/" + closure.hits;
    }

    @Override
    public void cancel() {
        if (probe != null) {
            probe.onEnter = null;
        }
        for (DataWatches.Watch watch : watches) {
            watch.cancel();
        }
        watches.clear();
    }
}
