package org.autojs.plugin.debug.adapter.api;

import android.os.Bundle;
import org.autojs.plugin.common.api.PluginInfo;
import org.autojs.plugin.debug.adapter.api.IDebugAdapterCallback;
import org.autojs.plugin.debug.adapter.api.IDebugAdapterSession;
import org.autojs.plugin.debug.adapter.api.IDebugHostBroker;

/**
 * Control plane of the debug adapter plugin, contract version 1 (host -> plugin).
 *
 * Transaction order is frozen: new methods are appended at the end and gated by
 * DebugAdapterContract.CONTRACT_VERSION. The host binds the service with the
 * org.autojs.plugin.DEBUG_ADAPTER action and the debug-adapter category; the plugin runs the
 * DAP listener and the Node.js Inspector relay in its own process and never receives a host
 * Context.
 */
interface IDebugAdapterPlugin {

    /** Standard plugin identity; capabilities carry the DebugAdapterCapabilityKeys entries. */
    PluginInfo getInfo();

    /** Bundle keyed by DebugAdapterCapabilityKeys, readable without opening a server. */
    Bundle getCapabilities();

    /**
     * Starts the listeners with the DebugAdapterContract.KEY_SERVER_CONFIG_* keys in config. The
     * plugin keeps the broker for the lifetime of the returned session, subscribes its event sink
     * there, and reports DebugAdapterContract.STATE_* transitions through callback.onStatus.
     */
    IDebugAdapterSession openServer(in Bundle config, IDebugHostBroker broker, IDebugAdapterCallback callback);

}
