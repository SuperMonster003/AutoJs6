package org.autojs.plugin.debug.adapter.api;

import android.os.Bundle;

/**
 * Host -> plugin debug events (stopped, continued, threadStarted, threadExited, output,
 * breakpointChanged, sourceLoaded, targetStarted, targetExited, childTargetStarted), keyed by
 * DebugAdapterContract.KEY_DEBUG_EVENT_*. Events of one broker arrive in sequence order.
 */
oneway interface IDebugHostEventSink {

    void onEvent(in Bundle event);

}
