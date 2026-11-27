package org.autojs.autojs.runtime.api.modules.alarms

import org.autojs.autojs.core.plugin.alarm.AlarmPluginHost
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import java.io.File
import java.time.ZoneId

/**
 * [AlarmCalls] plus the parts that need the 3-Chime Alarm plugin client: the options normalizer, which resolves relative
 * paths against the script's working directory, and the ringtone import (docs/inrt-slim/ROADMAP.md P6.26).
 *
 * zh-CN: [AlarmCalls] 加上需要 3-Chime Alarm 插件客户端的部分: 按脚本工作目录解析相对路径的选项规范化, 以及铃声导入
 * (docs/inrt-slim/ROADMAP.md P6.26).
 */
internal class AlarmPluginCalls(scriptRuntime: ScriptRuntime) : AlarmCalls(scriptRuntime) {

    val options = AlarmScriptOptions(
        AlarmScriptOptions.Env(
            resolvePath = { path -> scriptRuntime.files.path(path) ?: path },
            fileSize = { path -> File(path).takeIf { it.isFile && it.canRead() }?.length() },
            deviceZone = { ZoneId.systemDefault() },
        )
    )

    /**
     * [normalized] with its local ringtone file imported (T15) and the uri as `sound.source`; [feature] is the feature the
     * options are for, checked before the import.
     *
     * zh-CN: 导入本地铃声文件 (T15) 并以其 uri 作为 `sound.source` 的 [normalized]; [feature] 为这些选项所服务的功能, 在导入之前检查.
     */
    suspend fun imported(normalized: AlarmScriptOptions.Normalized, feature: String? = null): AlarmScriptOptions.Normalized {
        val path = normalized.ringtoneFile ?: return normalized
        val ringtone = AlarmPluginHost.importRingtone(context, File(path), alsoRequire = feature)
        val uri = ringtone["uri"] as? String
            ?: throw AlarmErrorMapper.failure(AlarmErrorCodes.INTERNAL, "the alarm plugin answered importRingtone without a uri")
        return normalized.withSoundSource(uri)
    }
}
