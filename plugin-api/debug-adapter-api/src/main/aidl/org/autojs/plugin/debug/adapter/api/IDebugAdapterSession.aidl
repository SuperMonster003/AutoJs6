package org.autojs.plugin.debug.adapter.api;

import android.os.Bundle;

/**
 * One opened server (contract version 1). The host owns the session: it must call close() when
 * it no longer needs the listeners, and it drops the binding lease afterwards.
 */
interface IDebugAdapterSession {

    /** Snapshot keyed by DebugAdapterContract.KEY_STATUS_*; never null. */
    Bundle getStatus();

    /**
     * Applies a partial DebugAdapterContract.KEY_SERVER_CONFIG_* Bundle. Changing a port, the bind
     * scope or the token mode restarts the listeners and is reported through onStatus.
     */
    void updateConfig(in Bundle config);

    /**
     * One frame of a development connection tunnel (decision T18), host -> plugin, keyed by
     * DebugAdapterContract.KEY_TUNNEL_*. Frames of one tunnel arrive in order.
     */
    void sendTunnelFrame(in Bundle frame);

    /** Stops the listeners but keeps the session alive; reason uses DebugAdapterContract.KEY_ERROR_*. */
    void stop(in Bundle reason);

    /** Stops the listeners if needed and releases the broker and the callback. */
    void close();

}
