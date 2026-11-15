package org.autojs.autojs.core.virtualscreen

/**
 * Default-muted policy for virtual-screen audio.
 *
 * A [android.hardware.display.VirtualDisplay] does not isolate audio: apps opened on it play
 * through the same STREAM_MUSIC as the physical screen. The portable way to keep automated tasks
 * silent is therefore to zero the media volume while at least one virtual display is alive, and
 * restore the exact index we captured when the last display is released (or when the user turns
 * mute off). Muted by default, as requested by the floating window's toolbar.
 *
 * This class is pure JVM state with no Android types, so the restore-on-release behaviour can be
 * unit tested; the actual AudioManager calls live in [AudioMuteController]. `read`/`write` are
 * injected so a failed write never leaves the policy in an inconsistent state.
 *
 * zh-CN: 虚拟屏音频的默认静音策略. VirtualDisplay 不隔离音频, 在其上打开的应用与物理主屏共用 STREAM_MUSIC,
 * 因此只能在至少有一块虚拟屏存活时把媒体音量置 0, 并在最后一块屏释放 (或用户取消静音) 时还原事先记录的音量.
 * 默认静音. 本类为不依赖 Android 的纯状态机, 便于 JVM 单测; 具体音量读写在 AudioMuteController 中.
 */
class AudioMuteState(initialMuted: Boolean = DEFAULT_MUTED) {

    var muted: Boolean = initialMuted
        private set

    /** Media volume index before we muted; null once restored or before the first mute. */
    var restoreIndex: Int? = null
        private set

    /** Whether the device volume is currently being held at zero by us. */
    var applied: Boolean = false
        private set

    /** Returns true when the preference actually changed. */
    fun setMuted(value: Boolean): Boolean {
        if (muted == value) return false
        muted = value
        return true
    }

    /**
     * Reconciles the policy with [liveDisplays]. Returns false only when an audio write failed
     * (or the current volume could not be read, in which case we refuse to touch the device at all
     * because we would not know what to restore).
     */
    fun sync(liveDisplays: Int, read: () -> Int?, write: (Int) -> Boolean): Boolean {
        if (liveDisplays <= 0 || !muted) return restore(write)
        if (applied) return true
        val original = read() ?: return false
        if (original < 0) return false
        // Already silent: remember the index so "unmute" is still a no-op, but do not write.
        if (original > 0 && !write(0)) return false
        restoreIndex = original
        applied = true
        return true
    }

    /** Restores the captured volume and clears the capture; called on release and on unmute. */
    private fun restore(write: (Int) -> Boolean): Boolean {
        if (!applied) return true
        val target = restoreIndex ?: run {
            applied = false
            return true
        }
        if (!write(target)) return false
        applied = false
        restoreIndex = null
        return true
    }

    private companion object {
        const val DEFAULT_MUTED = true
    }

}
