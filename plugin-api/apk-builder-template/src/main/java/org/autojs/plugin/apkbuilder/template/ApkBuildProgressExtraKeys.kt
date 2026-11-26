package org.autojs.plugin.apkbuilder.template

/**
 * Keys of [ApkBuildProgress.extras] for heartbeats. While one build step runs for a long time (writing and signing a
 * large APK on a slow or throttled device), a plugin that reports heartbeats sends the last progress again every few
 * seconds with these keys added; step, title and detail stay the same, so a host that does not know the keys shows the
 * same progress again and still counts it as activity.
 */
object ApkBuildProgressExtraKeys {

    /** Boolean: this progress repeats the current step as a heartbeat; no new step has started. */
    const val HEARTBEAT = "heartbeat"

    /** Long: milliseconds since the current step ([ApkBuildProgress.step]) started in the plugin. */
    const val ELAPSED_MILLIS = "elapsedMillis"

    /** Long: the interval between two heartbeats that the plugin uses, in milliseconds. */
    const val HEARTBEAT_INTERVAL_MILLIS = "heartbeatIntervalMillis"

    /** Long: bytes written so far to the file the step produces; absent when the step writes no single file. */
    const val BYTES_WRITTEN = "bytesWritten"
}
