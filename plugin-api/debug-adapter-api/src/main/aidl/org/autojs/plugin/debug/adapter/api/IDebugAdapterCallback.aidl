package org.autojs.plugin.debug.adapter.api;

import android.os.Bundle;

/**
 * Plugin -> host notifications for one session (contract version 1). All methods are oneway: the
 * plugin must not block on the host, and the host must treat every Bundle as a snapshot.
 */
oneway interface IDebugAdapterCallback {

    /** Full status snapshot keyed by DebugAdapterContract.KEY_STATUS_*; sent on every transition. */
    void onStatus(in Bundle status);

    /** Informational event keyed by DebugAdapterContract.KEY_EVENT_*; never required for correctness. */
    void onEvent(in Bundle event);

    /** One frame of a development connection tunnel, plugin -> host, keyed by DebugAdapterContract.KEY_TUNNEL_*. */
    void onTunnelFrame(in Bundle frame);

}
