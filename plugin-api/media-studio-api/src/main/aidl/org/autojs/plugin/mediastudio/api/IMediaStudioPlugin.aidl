package org.autojs.plugin.mediastudio.api;

import android.os.Bundle;
import org.autojs.plugin.common.api.PluginInfo;
import org.autojs.plugin.mediastudio.api.IMediaStudioCallback;

/**
 * Entry point of the media studio plugin (contract version 2, 3-Slate Studio roadmap D28, appendix C). Transaction codes
 * follow the declaration order, so methods may only ever be appended (MediaStudioAidlOrderTest).
 *
 * Requests and answers are Bundles keyed by MediaStudioRequestKeys and MediaStudioResultKeys; every request and answer
 * carries MediaStudioContract.KEY_CONTRACT_VERSION. A Bundle answer reports failure through
 * MediaStudioContract.KEY_ERROR_CODE and KEY_ERROR_MESSAGE; submit throws IllegalArgumentException or
 * IllegalStateException whose message starts with a MediaStudioErrorCodes code followed by ": "
 * (MediaStudioErrorCodes.encode). Paths are absolute paths of shared storage the plugin reads and writes with its own
 * storage permission (roadmap D9).
 */
interface IMediaStudioPlugin {
    /** Identity, version and advertised capabilities of the plugin; never null. */
    PluginInfo getInfo();

    /**
     * Live capability bundle keyed by MediaStudioCapabilityKeys: contract version, operations, encoders, output formats,
     * concurrency ceilings, storage permission state and, from plugin 1.1.0, the FFmpeg library state.
     */
    Bundle getCapabilities();

    /**
     * Queues one operation (MediaStudioRequestKeys.OP, INPUTS, OUTPUT, OPTIONS, HOST_TOKEN) and returns its task id (> 0).
     * The callback then receives zero or more onProgress and exactly one onComplete or onError. A rejected request
     * throws (INVALID_OPTIONS, TASK_LIMIT, UNSUPPORTED_FORMAT, STORAGE_PERMISSION_DENIED, LIBRARY_MISSING); when the
     * callback Binder dies the plugin cancels every task of its host token and deletes their unfinished outputs.
     */
    int submit(in Bundle request, IMediaStudioCallback callback);

    /** Cancels a queued or running task; false when the id is unknown or already finished. onError then reports TASK_CANCELLED. */
    boolean cancel(int taskId);

    /**
     * Synchronous metadata of one file (MediaStudioRequestKeys.PATH): duration, size, rotation, frame rate, bit rate,
     * codecs and tracks keyed by MediaStudioResultKeys; no task is created.
     */
    Bundle probe(in Bundle request);

    /** Tasks of one host token (MediaStudioRequestKeys.HOST_TOKEN); the answer carries MediaStudioResultKeys.TASKS in submit order. */
    Bundle listTasks(in Bundle query);
}
