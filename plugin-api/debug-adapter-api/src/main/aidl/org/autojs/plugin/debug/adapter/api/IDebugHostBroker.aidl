package org.autojs.plugin.debug.adapter.api;

import android.os.Bundle;
import org.autojs.plugin.debug.adapter.api.IDebugHostCallback;
import org.autojs.plugin.debug.adapter.api.IDebugHostEventSink;

/**
 * Data plane (plugin -> host, contract version 1): the host implements it and hands one instance
 * to each opened server. Requests name one DebugAdapterContract.METHOD_* entry and carry JSON
 * arguments; the host maps them onto its debug core (roadmap P2.2).
 */
interface IDebugHostBroker {

    /**
     * Broker identity, host version, supported methods, engines and features, and the ceilings,
     * keyed by DebugAdapterContract.KEY_BROKER_*; never null.
     */
    Bundle getBrokerInfo();

    /**
     * request carries DebugAdapterContract.KEY_REQUEST_*; the host answers exactly once through
     * callback.onResponse, possibly on a host worker thread. The call itself returns at once.
     */
    void dispatch(in Bundle request, IDebugHostCallback callback);

    /**
     * Registers the sink that receives the debug events keyed by DebugAdapterContract.KEY_DEBUG_EVENT_*.
     * One sink per broker: a later call replaces the earlier sink; null unsubscribes.
     */
    void subscribe(IDebugHostEventSink sink);

    /** Detaches every target of the broker and releases it; reason uses DebugAdapterContract.KEY_ERROR_*. */
    void destroy(in Bundle reason);

}
