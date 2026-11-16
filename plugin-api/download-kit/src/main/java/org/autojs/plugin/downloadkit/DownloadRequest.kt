package org.autojs.plugin.downloadkit

/**
 * What to fetch (plugin-center T18, T19). [urls] are mirrors of the same file, tried in order: the next one is used once
 * the automatic retries of one are used up or it fails in a way a retry cannot fix. [expectedSha256] makes the file
 * keyed and verified by its hash, and lets a `.part` continue on another mirror; without it the file is keyed by the
 * first URL, reused only when its server confirms it (304), and a `.part` continues only on the URL it came from.
 * [extras] go into the metadata of the entry (see [DownloadMeta.extras]); non-null values replace stored ones.
 *
 * zh-CN: 要获取的内容 (plugin-center T18, T19). [urls] 是同一个文件的镜像, 依次尝试: 一个镜像的自动重试用尽, 或失败无法靠重试解决时换下一个.
 * 有 [expectedSha256] 时文件以哈希为键并按哈希校验, `.part` 可以换到另一个镜像继续; 没有时以第一个 URL 为键, 只在服务器确认 (304) 时复用, `.part`
 * 只在其来源 URL 上续传. [extras] 写入条目的元数据 (见 [DownloadMeta.extras]); 非 null 的值覆盖已保存的值.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
data class DownloadRequest(
    val urls: List<String>,
    val expectedSha256: String? = null,
    val expectedSizeBytes: Long? = null,
    val origin: DownloadMeta.Origin = DownloadMeta.Origin.USER,
    val extras: Map<String, Any?> = emptyMap(),
) {

    @JvmOverloads
    constructor(
        url: String,
        expectedSha256: String? = null,
        expectedSizeBytes: Long? = null,
        origin: DownloadMeta.Origin = DownloadMeta.Origin.USER,
        extras: Map<String, Any?> = emptyMap(),
    ) : this(listOf(url), expectedSha256, expectedSizeBytes, origin, extras)

    init {
        require(urls.isNotEmpty()) { "A download request needs at least one URL" }
        require(extras.keys.none { it in DownloadMeta.RESERVED_NAMES }) { "Reserved meta.json member in extras: ${extras.keys.filter { it in DownloadMeta.RESERVED_NAMES }}" }
    }

    /** The first URL, the one the key and the metadata name. zh-CN: 第一个 URL, 键与元数据使用它. */
    val url: String get() = urls.first()

    val key: String = DownloadKey.of(urls.first(), expectedSha256)

    val hasSha256: Boolean get() = DownloadKey.isSha256Key(key)

    val expectedSize: Long? get() = expectedSizeBytes?.takeIf { it > 0 }

}
