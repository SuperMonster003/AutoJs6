package org.autojs.plugin.debug.adapter.api;

import android.os.Bundle;

/** Host -> plugin answer of one IDebugHostBroker.dispatch call, keyed by DebugAdapterContract.KEY_RESPONSE_*. */
oneway interface IDebugHostCallback {

    void onResponse(in Bundle response);

}
