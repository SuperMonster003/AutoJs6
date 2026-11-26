package org.autojs.autojs.apkbuilder.template

import org.autojs.plugin.apkbuilder.template.ApkBuildProgress
import org.autojs.plugin.apkbuilder.template.ApkBuildProgressExtraKeys

/**
 * A heartbeat of the APK Builder template, read from the extras of a progress (docs/feedback-680/ROADMAP.md P25.2,
 * T11): the template repeats its current step every 5 s while the step runs, with the time spent in the step and,
 * while it writes the unsigned or signed APK, the bytes written so far. The build dialog shows them under the step,
 * so that a long signing visibly moves on. Progress without heartbeat extras (templates 1.2.x, or regular progress)
 * yields null. zh-CN: 从进度的附加数据读出的模板心跳 (P25.2, T11): 步骤进行期间模板每 5 s 重复一次当前步骤, 带上
 * 本步骤已用时间, 以及写未签名或已签名 APK 时已写入的字节数. 打包对话框把它们显示在步骤下方, 让长时间的签名能看出在前进.
 * 没有心跳附加数据的进度 (1.2.x 模板, 或普通进度) 得到 null.
 */
data class RemoteBuildHeartbeatInfo(
    val elapsedSeconds: Long,
    val bytesWritten: Long?,
) {
    companion object {

        @JvmStatic
        fun of(heartbeat: Boolean, elapsedMillis: Long, bytesWritten: Long): RemoteBuildHeartbeatInfo? {
            if (!heartbeat || elapsedMillis < 0L) {
                return null
            }
            return RemoteBuildHeartbeatInfo(
                elapsedSeconds = elapsedMillis / 1_000L,
                bytesWritten = bytesWritten.takeIf { it >= 0L },
            )
        }

        @JvmStatic
        fun from(progress: ApkBuildProgress): RemoteBuildHeartbeatInfo? {
            val extras = progress.extras ?: return null
            return runCatching {
                of(
                    heartbeat = extras.getBoolean(ApkBuildProgressExtraKeys.HEARTBEAT, false),
                    elapsedMillis = extras.getLong(ApkBuildProgressExtraKeys.ELAPSED_MILLIS, -1L),
                    bytesWritten = extras.getLong(ApkBuildProgressExtraKeys.BYTES_WRITTEN, -1L),
                )
            }.getOrNull()
        }
    }
}
