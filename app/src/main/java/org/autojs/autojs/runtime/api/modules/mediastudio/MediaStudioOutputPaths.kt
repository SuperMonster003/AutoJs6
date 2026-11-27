package org.autojs.autojs.runtime.api.modules.mediastudio

import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioOps
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * What an operation writes: it decides the default folder ([parent]) and the accepted output paths. Images, GIF and
 * frame folders go to `Pictures` (3-Slate Studio roadmap appendix D Q14 (a)). Copied from the plugin's `OutputKind`
 * (`core/OutputPaths.kt`).
 * zh-CN: 操作写出的内容: 决定默认文件夹 ([parent]) 与可接受的输出路径. 图片, GIF 与帧文件夹放 `Pictures` (3-Slate Studio 路线图附录 D Q14 (a)).
 * 照插件的 `OutputKind` (`core/OutputPaths.kt`) 复制.
 */
enum class MediaStudioOutputKind(val parent: String) {
    VIDEO(MediaStudioOutputPaths.VIDEO_PARENT),
    AUDIO(MediaStudioOutputPaths.AUDIO_PARENT),
    IMAGE(MediaStudioOutputPaths.PICTURES_PARENT),
    GIF(MediaStudioOutputPaths.PICTURES_PARENT),

    /** `frames` writes a folder of images. zh-CN: `frames` 写出一个图片文件夹. */
    DIRECTORY(MediaStudioOutputPaths.PICTURES_PARENT),
    ;

    companion object {
        fun of(op: String): MediaStudioOutputKind = when (op) {
            MediaStudioOps.EXTRACT_AUDIO, MediaStudioOps.AUDIO_TRIM, MediaStudioOps.AUDIO_CONCAT, MediaStudioOps.AUDIO_MIX,
            MediaStudioOps.AUDIO_VOLUME, MediaStudioOps.AUDIO_CONVERT, MediaStudioOps.AUDIO_SPEED -> AUDIO
            MediaStudioOps.FRAMES -> DIRECTORY
            MediaStudioOps.FRAME, MediaStudioOps.THUMBNAIL -> IMAGE
            MediaStudioOps.TO_GIF -> GIF
            else -> VIDEO
        }
    }
}

/**
 * Default output paths of 3-Slate Studio roadmap D14 that the host fills before it submits: videos go to
 * `Movies/3-Slate Studio/`, audio to `Music/3-Slate Studio/`, images, GIF and frame folders to `Pictures/3-Slate Studio/`
 * (appendix D Q14), named `<source>-<op>-<yyyyMMdd-HHmmss>.<ext>` (folders without the extension), a taken name gets
 * `-<n>`. Copied from the plugin's `core/OutputPaths.kt` (plugin repository AutoJs6-Plugin-Three-Slate-Studio,
 * 2026-11-06, P2.1 - P2.5), so both sides name a file alike; change both together. Host recordings use
 * [recordingDirectory].
 * zh-CN: 宿主提交前按 3-Slate Studio 路线图 D14 填写的默认输出路径: 视频放 `Movies/3-Slate Studio/`, 音频放 `Music/3-Slate Studio/`,
 * 图片, GIF 与帧文件夹放 `Pictures/3-Slate Studio/` (附录 D Q14), 名称为 `<源名>-<操作>-<yyyyMMdd-HHmmss>.<ext>` (文件夹不带扩展名),
 * 重名时加 `-<n>`. 照插件 `core/OutputPaths.kt` 复制 (插件仓库 AutoJs6-Plugin-Three-Slate-Studio, 2026-11-06, P2.1 - P2.5), 两侧命名一致;
 * 修改时两边一起改. 宿主录制用 [recordingDirectory].
 */
object MediaStudioOutputPaths {

    const val FOLDER_NAME = "3-Slate Studio"
    const val VIDEO_PARENT = "Movies"
    const val AUDIO_PARENT = "Music"
    const val PICTURES_PARENT = "Pictures"

    /** Folder of host recordings under [VIDEO_PARENT] / [AUDIO_PARENT] (roadmap D14). zh-CN: 宿主录制所用的目录名 (路线图 D14). */
    const val RECORDING_FOLDER_NAME = "AutoJs6"

    /** Base name when the operation has no single source (concat, compose, audioMix). zh-CN: 操作没有单一来源时的基础名. */
    const val FALLBACK_SOURCE_NAME = "slate"

    const val MAX_COLLISION_SUFFIX = 9999

    private const val TIMESTAMP_PATTERN = "yyyyMMdd-HHmmss"

    /** Characters FAT and exFAT volumes reject, plus control characters. zh-CN: FAT 与 exFAT 卷拒绝的字符及控制字符. */
    private val UNSAFE = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

    fun defaultDirectory(storageRoot: String, audio: Boolean): String =
        defaultDirectory(storageRoot, if (audio) MediaStudioOutputKind.AUDIO else MediaStudioOutputKind.VIDEO)

    fun defaultDirectory(storageRoot: String, kind: MediaStudioOutputKind): String = storageRoot.trimEnd('/') + "/" + kind.parent + "/" + FOLDER_NAME

    fun recordingDirectory(storageRoot: String, audio: Boolean): String =
        storageRoot.trimEnd('/') + "/" + (if (audio) AUDIO_PARENT else VIDEO_PARENT) + "/" + RECORDING_FOLDER_NAME

    fun timestamp(timestampMillis: Long, zone: TimeZone): String =
        SimpleDateFormat(TIMESTAMP_PATTERN, Locale.ROOT).apply { timeZone = zone }.format(Date(timestampMillis))

    /** `<source>-<op>-<timestamp>`, also the name of a default frame folder. zh-CN: `<源名>-<操作>-<时间戳>`, 也是默认帧文件夹的名称. */
    fun defaultBaseName(sourcePath: String?, op: String, timestampMillis: Long, zone: TimeZone): String {
        val source = sourcePath
            ?.substringAfterLast('/')
            ?.let { name -> if (name.lastIndexOf('.') > 0) name.substringBeforeLast('.') else name }
            ?.let { sanitize(it) }
            ?.takeIf { it.isNotEmpty() }
            ?: FALLBACK_SOURCE_NAME
        return "$source-$op-${timestamp(timestampMillis, zone)}"
    }

    fun defaultFileName(sourcePath: String?, op: String, extension: String, timestampMillis: Long, zone: TimeZone): String {
        val ext = extension.trimStart('.').lowercase()
        require(ext.isNotEmpty() && sanitize(ext) == ext) { "invalid extension: $extension" }
        return defaultBaseName(sourcePath, op, timestampMillis, zone) + "." + ext
    }

    fun defaultOutput(
        storageRoot: String,
        sourcePath: String?,
        op: String,
        extension: String,
        kind: MediaStudioOutputKind,
        timestampMillis: Long,
        zone: TimeZone,
    ): String = defaultDirectory(storageRoot, kind) + "/" + defaultFileName(sourcePath, op, extension, timestampMillis, zone)

    fun uniquePath(path: String, taken: (String) -> Boolean): String = uniquePath(path, folder = false, taken)

    /**
     * [path] when [taken] says it is free, otherwise the first free `<base>-<n>.<ext>` with n from 1 (`<name>-<n>` for a
     * [folder], whatever dots its name has). Only default outputs get a suffix; an explicit output that exists is IO_ERROR.
     * zh-CN: [taken] 表明 [path] 空闲时返回它, 否则返回第一个空闲的 `<base>-<n>.<ext>` (n 从 1 起; [folder] 为 `<name>-<n>`, 无论名称含几个点).
     * 只有默认输出加后缀; 显式给出且已存在的输出为 IO_ERROR.
     */
    fun uniquePath(path: String, folder: Boolean, taken: (String) -> Boolean): String {
        if (!taken(path)) return path
        val directory = path.substringBeforeLast('/', "")
        val name = path.substringAfterLast('/')
        val dot = if (folder) -1 else name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val extension = if (dot > 0) name.substring(dot) else ""
        for (n in 1..MAX_COLLISION_SUFFIX) {
            val candidate = "$directory/$base-$n$extension"
            if (!taken(candidate)) return candidate
        }
        throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.IO_ERROR, "no free output name for $path")
    }

    fun sanitize(name: String): String = UNSAFE.replace(name, "_").trim().trimEnd('.')
}
