package org.autojs.plugin.speech.api;

import android.os.Bundle;

/**
 * Observer of the resident wake words (contract version 3, ISpeechPlugin.registerResidentObserver, 3-Macaw Speech roadmap
 * D194). The plugin calls it once per hit, whatever the hit's action, until the observer is unregistered or its process
 * dies.
 */
oneway interface ISpeechResidentObserver {
    /** SpeechResultKeys.KEYWORD, MATCHED_TEXT (when present), ACTION and TIME_MILLIS of one hit. */
    void onHit(in Bundle hit);
}
