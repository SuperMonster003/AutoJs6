package org.autojs.plugin.mediastudio.api

import org.autojs.plugin.common.api.PluginActions
import org.autojs.plugin.common.api.PluginCapabilityKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Snapshot of every literal of media studio contract version 2 (3-Slate Studio roadmap D20, D28, appendices B, C and
 * D Q36). The plugin, the host client and the script modules repeat these values, so a change here is a protocol change:
 * append new values, never edit or remove frozen ones. Version 2 replaced the unpublished version 1 (the cues of
 * `subtitlesParse` travel through a file descriptor).
 *
 * zh-CN: 媒体工作室契约版本 2 全部字面值的快照 (3-Slate Studio 路线图 D20, D28, 附录 B, C 与 D Q36). 插件, 宿主客户端与脚本模块都重复使用
 * 这些值, 因此此处的变化即协议变化: 只能追加, 不能修改或删除已冻结的值. 版本 2 取代了未发布的版本 1 (`subtitlesParse` 的 cue 经文件描述符传递).
 */
class MediaStudioContractTest {

    @Test
    fun discoveryAndIdentityAreFrozen() {
        assertEquals(PluginActions.INFO, MediaStudioPluginActions.INFO)
        assertEquals("org.autojs.plugin.MEDIA_STUDIO", MediaStudioPluginActions.MEDIA_STUDIO)
        assertEquals("media-studio", MediaStudioPluginActions.SERVICE_CATEGORY)
        assertEquals("org.autojs.permission.PLUGIN", MediaStudioPluginActions.PLUGIN_PERMISSION)

        assertEquals("three-slate-studio", MediaStudioPluginIds.OFFICIAL_PLUGIN_ID)
        assertEquals("io.github.supermonster003.autojs6.plugin.three.slate.studio", MediaStudioPluginIds.OFFICIAL_PACKAGE_NAME)
        assertEquals("media-studio", MediaStudioPluginIds.ENGINE)
        assertEquals("media-studio", MediaStudioPluginIds.CATEGORY)
        assertEquals(MediaStudioPluginActions.SERVICE_CATEGORY, MediaStudioPluginIds.CATEGORY)
        assertEquals("default", MediaStudioPluginIds.VARIANT_DEFAULT)
        // Placeholder of roadmap P1.1; P1.5 and P5.4 replace it with the host build carrying the host side.
        assertEquals(6641L, MediaStudioPluginIds.REQUIRED_HOST_VERSION_CODE)
        assertEquals("org.autojs.plugin.mediastudio.api.IMediaStudioPlugin", IMediaStudioPlugin.DESCRIPTOR)
        assertEquals("org.autojs.plugin.mediastudio.api.IMediaStudioCallback", IMediaStudioCallback.DESCRIPTOR)
    }

    @Test
    fun contractVersionSharedKeysAndValueSetsAreFrozen() {
        assertEquals(2, MediaStudioContract.CONTRACT_VERSION)
        assertEquals(2, MediaStudioContract.MIN_CONTRACT_VERSION)
        assertEquals(2, MediaStudioContract.MAX_CONTRACT_VERSION)
        assertTrue(MediaStudioContract.supportsContractVersion(2))
        // Version 1 (inline cues) was never published and is not spoken any more (appendix D Q36 (b)).
        assertFalse(MediaStudioContract.supportsContractVersion(1))
        assertFalse(MediaStudioContract.supportsContractVersion(0))
        assertFalse(MediaStudioContract.supportsContractVersion(3))

        assertEquals("contractVersion", MediaStudioContract.KEY_CONTRACT_VERSION)
        assertEquals("errorCode", MediaStudioContract.KEY_ERROR_CODE)
        assertEquals("errorMessage", MediaStudioContract.KEY_ERROR_MESSAGE)
        assertEquals(listOf("video", "audio"), MediaStudioContract.MODULES.toList())
        assertEquals(listOf("queued", "running", "completed", "failed", "cancelled"), MediaStudioContract.TASK_STATES.toList())
        assertEquals(listOf("completed", "failed", "cancelled"), MediaStudioContract.FINAL_TASK_STATES.toList())
        assertTrue(MediaStudioContract.TASK_STATES.containsAll(MediaStudioContract.FINAL_TASK_STATES))
        assertEquals(listOf("queued", "probing", "decoding", "encoding", "muxing", "writing"), MediaStudioContract.STAGES.toList())
        assertEquals(listOf("script", "studio"), MediaStudioContract.ORIGINS.toList())
        assertEquals(listOf("OUTPUT_LARGE", "DURATION_LONG"), MediaStudioContract.WARNINGS.toList())
        assertEquals(10_000L, MediaStudioContract.CALL_TIMEOUT_MS)
        assertEquals(30_000L, MediaStudioContract.PROBE_TIMEOUT_MS)
    }

    @Test
    fun capabilityKeysAreFrozen() {
        assertEquals(PluginCapabilityKeys.REQUIRES_HOST_VERSION, MediaStudioCapabilityKeys.REQUIRES_HOST_VERSION)
        assertEquals(
            listOf(
                "mediaStudioContractVersion", "mediaStudioOps", "mediaStudioVideoEncoders", "mediaStudioAudioEncoders",
                "mediaStudioVideoOutputFormats", "mediaStudioAudioOutputFormats", "mediaStudioFrameFormats",
                "mediaStudioSubtitleFormats", "mediaStudioTransitions", "mediaStudioMaxConcurrentEncodes",
                "mediaStudioMaxTasksPerToken", "mediaStudioStoragePermission", "mediaStudioLibraryState",
                "mediaStudioLibraryVersion", "mediaStudioWarnings",
            ),
            listOf(
                MediaStudioCapabilityKeys.CONTRACT_VERSION, MediaStudioCapabilityKeys.OPS,
                MediaStudioCapabilityKeys.VIDEO_ENCODERS, MediaStudioCapabilityKeys.AUDIO_ENCODERS,
                MediaStudioCapabilityKeys.VIDEO_OUTPUT_FORMATS, MediaStudioCapabilityKeys.AUDIO_OUTPUT_FORMATS,
                MediaStudioCapabilityKeys.FRAME_FORMATS, MediaStudioCapabilityKeys.SUBTITLE_FORMATS,
                MediaStudioCapabilityKeys.TRANSITIONS, MediaStudioCapabilityKeys.MAX_CONCURRENT_ENCODES,
                MediaStudioCapabilityKeys.MAX_TASKS_PER_TOKEN, MediaStudioCapabilityKeys.STORAGE_PERMISSION,
                MediaStudioCapabilityKeys.LIBRARY_STATE, MediaStudioCapabilityKeys.LIBRARY_VERSION,
                MediaStudioCapabilityKeys.WARNINGS,
            ),
        )
        assertEquals(listOf("notInstalled", "installing", "installed"), MediaStudioCapabilityKeys.LIBRARY_STATES.toList())
    }

    @Test
    fun limitsMatchTheRoadmap() {
        assertEquals(2, MediaStudioLimits.MAX_CONCURRENT_ENCODES)
        assertEquals(4, MediaStudioLimits.MAX_TASKS_PER_TOKEN)
        // Appendix D Q6: no hard ceiling, warnings above 2 GB and 60 minutes.
        assertEquals(2_147_483_648L, MediaStudioLimits.OUTPUT_SIZE_WARNING_BYTES)
        assertEquals(3_600_000L, MediaStudioLimits.DURATION_WARNING_MILLIS)
        // D32.
        assertEquals(600, MediaStudioLimits.MAX_GIF_FRAMES)
        assertEquals(10, MediaStudioLimits.DEFAULT_GIF_FPS)
        assertEquals(480, MediaStudioLimits.DEFAULT_GIF_WIDTH)
        // Appendix B.1 and D30.
        assertEquals(0.25, MediaStudioLimits.MIN_SPEED_FACTOR, 0.0)
        assertEquals(8.0, MediaStudioLimits.MAX_SPEED_FACTOR, 0.0)
        assertEquals(100L, MediaStudioLimits.MIN_TRANSITION_MILLIS)
        assertEquals(3_000L, MediaStudioLimits.MAX_TRANSITION_MILLIS)
        assertEquals(500L, MediaStudioLimits.DEFAULT_TRANSITION_MILLIS)
        assertEquals(256, MediaStudioLimits.MAX_INPUTS)
        assertEquals(128, MediaStudioLimits.MAX_HOST_TOKEN_CHARS)
        assertEquals(4_096, MediaStudioLimits.MAX_ERROR_MESSAGE_CHARS)
        assertEquals(262_144, MediaStudioLimits.MAX_EVENT_BYTES)
        // Contract version 2: the cues file of subtitlesParse.
        assertEquals(67_108_864L, MediaStudioLimits.MAX_CUES_FILE_BYTES)
        assertEquals(200L, MediaStudioLimits.MIN_PROGRESS_INTERVAL_MILLIS)
    }

    @Test
    fun requestResultAndProgressKeysAreFrozen() {
        assertEquals(
            listOf("op", "inputs", "output", "options", "timeline", "hostToken", "origin", "path", "registerMedia"),
            listOf(
                MediaStudioRequestKeys.OP, MediaStudioRequestKeys.INPUTS, MediaStudioRequestKeys.OUTPUT,
                MediaStudioRequestKeys.OPTIONS, MediaStudioRequestKeys.TIMELINE, MediaStudioRequestKeys.HOST_TOKEN,
                MediaStudioRequestKeys.ORIGIN, MediaStudioRequestKeys.PATH, MediaStudioRequestKeys.REGISTER_MEDIA,
            ),
        )
        // Appendix B.3: {path, durationMillis, width?, height?, sizeBytes, mime, codec?, warnings}.
        assertEquals(
            listOf("path", "paths", "durationMillis", "width", "height", "sizeBytes", "mime", "codec", "warnings", "cues"),
            listOf(
                MediaStudioResultKeys.PATH, MediaStudioResultKeys.PATHS, MediaStudioResultKeys.DURATION_MILLIS,
                MediaStudioResultKeys.WIDTH, MediaStudioResultKeys.HEIGHT, MediaStudioResultKeys.SIZE_BYTES,
                MediaStudioResultKeys.MIME, MediaStudioResultKeys.CODEC, MediaStudioResultKeys.WARNINGS,
                MediaStudioResultKeys.CUES,
            ),
        )
        assertEquals(
            listOf(
                "rotation", "frameRate", "bitRate", "videoCodec", "audioCodec", "sampleRate", "channels", "hasVideo",
                "hasAudio", "tracks", "language",
            ),
            listOf(
                MediaStudioResultKeys.ROTATION, MediaStudioResultKeys.FRAME_RATE, MediaStudioResultKeys.BIT_RATE,
                MediaStudioResultKeys.VIDEO_CODEC, MediaStudioResultKeys.AUDIO_CODEC, MediaStudioResultKeys.SAMPLE_RATE,
                MediaStudioResultKeys.CHANNELS, MediaStudioResultKeys.HAS_VIDEO, MediaStudioResultKeys.HAS_AUDIO,
                MediaStudioResultKeys.TRACKS, MediaStudioResultKeys.LANGUAGE,
            ),
        )
        // Contract version 2: subtitlesParse answers a descriptor of a JSON array of {start, end, text}.
        assertEquals(
            listOf("cuesFile", "start", "end", "text"),
            listOf(MediaStudioResultKeys.CUES_FILE, MediaStudioResultKeys.CUE_START, MediaStudioResultKeys.CUE_END, MediaStudioResultKeys.CUE_TEXT),
        )
        assertEquals(
            listOf("tasks", "taskId", "op", "state", "percent", "stage", "output", "origin", "submittedAt"),
            listOf(
                MediaStudioResultKeys.TASKS, MediaStudioResultKeys.TASK_ID, MediaStudioResultKeys.TASK_OP,
                MediaStudioResultKeys.TASK_STATE, MediaStudioResultKeys.TASK_PERCENT, MediaStudioResultKeys.TASK_STAGE,
                MediaStudioResultKeys.TASK_OUTPUT, MediaStudioResultKeys.TASK_ORIGIN, MediaStudioResultKeys.TASK_SUBMITTED_AT,
            ),
        )
        // Appendix B.1: progress is {percent, stage, etaMillis, taskId}.
        assertEquals(listOf("percent", "stage", "etaMillis", "taskId"), MediaStudioProgressKeys.ALL)
    }

    @Test
    fun errorCodesFollowAppendixC3() {
        assertEquals(
            listOf(
                "PLUGIN_UNAVAILABLE", "PLUGIN_DISABLED", "PLUGIN_INCOMPATIBLE", "INVALID_OPTIONS", "LIMIT_EXCEEDED",
                "TASK_LIMIT", "UNSUPPORTED_FORMAT", "CODEC_ERROR", "IO_ERROR", "STORAGE_PERMISSION_DENIED",
                "TASK_CANCELLED", "TASK_NOT_FOUND", "LIBRARY_MISSING", "PERMISSION_DENIED", "INTERNAL_ERROR",
            ),
            MediaStudioErrorCodes.ALL,
        )
        assertEquals(MediaStudioErrorCodes.ALL.size, MediaStudioErrorCodes.ALL.toSet().size)
        assertEquals(setOf("PLUGIN_UNAVAILABLE", "PLUGIN_DISABLED", "PLUGIN_INCOMPATIBLE"), MediaStudioErrorCodes.HOST_ONLY)
        // Warning codes are not error codes.
        MediaStudioContract.WARNINGS.forEach { assertFalse(MediaStudioErrorCodes.isKnown(it)) }
    }

    @Test
    fun errorMessagesRoundTrip() {
        assertEquals("TASK_LIMIT", MediaStudioErrorCodes.encode(MediaStudioErrorCodes.TASK_LIMIT))
        assertEquals("TASK_LIMIT", MediaStudioErrorCodes.encode(MediaStudioErrorCodes.TASK_LIMIT, "  "))
        val message = MediaStudioErrorCodes.encode(MediaStudioErrorCodes.INVALID_OPTIONS, " speed.factor: 9 > 8 ")
        assertEquals("INVALID_OPTIONS: speed.factor: 9 > 8", message)
        assertEquals("INVALID_OPTIONS" to "speed.factor: 9 > 8", MediaStudioErrorCodes.decode(message))
        assertEquals("IO_ERROR" to "", MediaStudioErrorCodes.decode("IO_ERROR"))
        assertNull(MediaStudioErrorCodes.decode("java.lang.IllegalStateException: boom"))
        assertNull(MediaStudioErrorCodes.decode(null))
        assertTrue(runCatching { MediaStudioErrorCodes.encode("NOT_A_CODE") }.isFailure)
    }

    @Test
    fun operationsFollowAppendixC2() {
        assertEquals(
            listOf(
                "probe", "trim", "concat", "speed", "transform", "overlay", "frames", "frame", "thumbnail", "toGif",
                "extractAudio", "removeAudio", "transcode", "compose", "burnSubtitles", "subtitlesParse", "subtitlesWrite",
                "audioProbe", "audioTrim", "audioConcat", "audioMix", "audioVolume", "audioConvert", "audioSpeed",
            ),
            MediaStudioOps.PROCESSING,
        )
        assertEquals(listOf("ffmpeg", "recordStart", "recordStop", "recordCancel", "recordStatus"), MediaStudioOps.LATER)
        assertEquals(MediaStudioOps.PROCESSING + MediaStudioOps.LATER, MediaStudioOps.ALL)
        assertEquals(MediaStudioOps.ALL.size, MediaStudioOps.ALL.toSet().size)
        assertTrue(MediaStudioOps.isKnown("toGif"))
        assertFalse(MediaStudioOps.isKnown("record"))
        assertFalse(MediaStudioOps.isKnown(null))
        assertTrue(MediaStudioOps.ALL.containsAll(MediaStudioOps.AUDIO))
        assertTrue(MediaStudioOps.AUDIO.all { it.startsWith("audio") })
    }

    @Test
    fun everyPluginMethodOfAppendixBMapsToExactlyOneOperation() {
        // Appendix B.1 / B.2, column "implemented by: plugin", in table order.
        val pluginMethods = listOf(
            "video.probe", "video.trim", "video.concat", "video.speed", "video.transform", "video.overlay",
            "video.frames", "video.frame", "video.thumbnail", "video.toGif", "video.extractAudio", "video.removeAudio",
            "video.transcode", "video.compose", "video.burnSubtitles", "video.subtitles.parse", "video.subtitles.write",
            "video.ffmpeg",
            "audio.probe", "audio.trim", "audio.concat", "audio.mix", "audio.volume", "audio.convert", "audio.speed",
        )
        assertEquals(pluginMethods, MediaStudioOps.SCRIPT_METHODS.keys.toList())
        // One to one: no operation is shared by two methods, every processing operation and ffmpeg has a method.
        val ops = MediaStudioOps.SCRIPT_METHODS.values.toList()
        assertEquals(ops.size, ops.toSet().size)
        assertEquals((MediaStudioOps.PROCESSING + MediaStudioOps.FFMPEG).toSet(), ops.toSet())
        MediaStudioOps.SCRIPT_METHODS.forEach { (method, op) ->
            val module = method.substringBefore('.')
            assertTrue("$method belongs to a script module", module in MediaStudioContract.MODULES)
            assertEquals("$method maps to an op of its module", module == MediaStudioContract.MODULE_AUDIO, op in MediaStudioOps.AUDIO)
            assertEquals(method, MediaStudioOps.scriptMethodOf(op))
        }
        // Host-implemented methods have no operation.
        listOf("video.record", "audio.record", "video.tasks", "video.cancelAll", "video.isAvailable", "video.version").forEach {
            assertFalse(it in MediaStudioOps.SCRIPT_METHODS)
        }
        listOf("recordStart", "recordStop", "recordCancel", "recordStatus").forEach { assertNull(MediaStudioOps.scriptMethodOf(it)) }
    }
}
