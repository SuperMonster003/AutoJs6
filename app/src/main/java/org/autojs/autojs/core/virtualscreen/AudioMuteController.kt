package org.autojs.autojs.core.virtualscreen

import android.content.Context
import android.media.AudioManager
import android.util.Log

/**
 * Shell-side audio gate for virtual displays, owned by [ShellVirtualDisplay].
 *
 * The policy lives in [AudioMuteState] (pure JVM); this class only reads/writes STREAM_MUSIC.
 * `AudioManager.setStreamVolume` needs MODIFY_AUDIO_SETTINGS, which is not granted on every ROM
 * even to the shell uid, so a `cmd media_session volume` / `media volume` shell command is tried
 * as a fallback: those run inside system_server and are unaffected by the caller's permissions.
 * Whenever the volume cannot be read we leave the device untouched, because without the original
 * index we could not safely restore it.
 *
 * zh-CN: 虚拟屏音频闸门, 由 ShellVirtualDisplay 持有. 策略在纯 JVM 的 AudioMuteState, 本类只负责读写
 * STREAM_MUSIC. setStreamVolume 需要 MODIFY_AUDIO_SETTINGS, 部分 ROM 连 shell 身份也不授予, 因此回退到
 * cmd media_session volume / media volume 命令 (在 system_server 内执行, 不受调用方权限影响). 读不到当前
 * 音量时一律不改设备音量, 否则无法安全还原.
 */
class AudioMuteController(context: Context?) {

    private val state = AudioMuteState()
    private val volume = MediaVolume(context)

    @Synchronized
    fun isMuted(): Boolean = state.muted

    /** Changes the user preference and immediately reconciles the volume. */
    @Synchronized
    fun setMuted(value: Boolean, liveDisplays: Int): Boolean {
        state.setMuted(value)
        return sync(liveDisplays)
    }

    /** Called after a display is created/released, and on service destroy. */
    @Synchronized
    fun sync(liveDisplays: Int): Boolean {
        val ok = state.sync(liveDisplays, volume::read, volume::write)
        if (!ok) Log.w(TAG, "Unable to apply the virtual screen audio policy (displays=$liveDisplays)")
        return ok
    }

    private class MediaVolume(context: Context?) {

        private val manager: AudioManager? = runCatching {
            context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        }.getOrNull()

        fun read(): Int? = runCatching {
            manager?.getStreamVolume(AudioManager.STREAM_MUSIC)
        }.onFailure { Log.w(TAG, "getStreamVolume failed", it) }.getOrNull()

        fun write(index: Int): Boolean {
            val target = index.coerceAtLeast(0)
            val direct = manager?.let { m ->
                runCatching {
                    m.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                    true
                }.onFailure { Log.w(TAG, "setStreamVolume failed, falling back to shell command", it) }
                    .getOrDefault(false)
            } ?: false
            if (direct) return true

            // `index` is an Int, so the interpolated commands cannot be injected into.
            val stream = AudioManager.STREAM_MUSIC
            return COMMANDS.any { template ->
                val command = template.replace("{stream}", stream.toString()).replace("{index}", target.toString())
                val result = ShellCommandRunner.run(command)
                if (result.ok && !result.output.contains("Error", ignoreCase = true)) {
                    true
                } else {
                    Log.w(TAG, "$command failed (code=${result.code}): ${result.output}")
                    false
                }
            }
        }

        private companion object {
            val COMMANDS = listOf(
                "cmd media_session volume --stream {stream} --set {index}",
                "media volume --stream {stream} --set {index}",
            )
        }
    }

    private companion object {
        const val TAG = "VScreenAudio"
    }

}
