package org.autojs.plugin.downloadkit

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.math.BigDecimal
import java.math.BigInteger

/**
 * The `meta.json` of one entry of a [DownloadStore] (plugin-center P1.1, T18). It indexes the entry and drives the
 * retention rules; it never stands for a verified file: a file with a known SHA-256 is hashed again on every reuse.
 * [etag] and [lastModified] are the validators of the bytes on disk (the finished file or the `.part` being downloaded)
 * and [sourceUrl] is the URL they came from (null in entries written before mirrors existed: then it is [url]).
 * [sizeBytes] is the expected size, or the size the server reported for a file without a known SHA-256.
 *
 * [extras] holds the fields of the caller (for Plugin Center the package name, version code, last install failure and
 * reinstall plan): plain JSON values (String, Long, Double, Boolean, List, Map), written at the top level of the JSON
 * next to the fields above, so their names must not be one of [RESERVED_NAMES]. Null values are left out.
 *
 * zh-CN: [DownloadStore] 中一个条目的 `meta.json` (plugin-center P1.1, T18). 它只用于索引条目与执行保留规则, 不作为 "已校验" 的凭据: 已知 SHA-256
 * 的文件每次复用都重新计算哈希. [etag] 与 [lastModified] 是磁盘上字节 (已完成的文件或正在下载的 `.part`) 的验证头, [sourceUrl] 是它们的来源 URL
 * (多镜像之前写下的条目没有此字段, 此时即 [url]). [sizeBytes] 是预期大小, 没有已知 SHA-256 的文件则为服务器报告的大小.
 * [extras] 存放调用方的字段 (插件中心为包名, 版本号, 上次安装失败与重装计划): 普通 JSON 值 (String, Long, Double, Boolean, List, Map), 与上面的字段
 * 平铺写在 JSON 顶层, 因此名称不能是 [RESERVED_NAMES] 之一. 值为 null 的项不写入.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
data class DownloadMeta(
    val key: String,
    val url: String? = null,
    val sizeBytes: Long? = null,
    /** The expected SHA-256, or the SHA-256 of a finished file. zh-CN: 预期的 SHA-256, 或已完成文件的 SHA-256. */
    val sha256: String? = null,
    val etag: String? = null,
    val lastModified: String? = null,
    /** The URL the bytes on disk and their validators came from. zh-CN: 磁盘上字节及其验证头的来源 URL. */
    val sourceUrl: String? = null,
    val completedAt: Long? = null,
    val lastUsedAt: Long = 0L,
    val origin: Origin = Origin.USER,
    val extras: Map<String, Any?> = emptyMap(),
) {

    /** Who asked for the file; prefetched ones are evicted first (plugin-center T13). zh-CN: 下载的发起方; 预下载的文件优先被驱逐 (plugin-center T13). */
    enum class Origin { USER, PREFETCH }

    /** A strong ETag, the only kind `If-Range` may carry. zh-CN: 强 ETag, `If-Range` 只能携带这种. */
    val strongEtag: String? get() = etag?.takeUnless { it.startsWith("W/") }

    /** The validator for `If-Range`: a strong ETag, otherwise Last-Modified (T3). zh-CN: `If-Range` 使用的验证头: 强 ETag, 否则 Last-Modified (T3). */
    val rangeValidator: String? get() = strongEtag ?: lastModified

    val hasValidator: Boolean get() = etag != null || lastModified != null

    /** Where the bytes on disk came from: [sourceUrl], otherwise [url]. zh-CN: 磁盘上字节的来源: [sourceUrl], 否则为 [url]. */
    val source: String? get() = sourceUrl ?: url

    fun string(name: String): String? = extras[name] as? String

    fun long(name: String): Long? = DownloadJson.toLong(extras[name])

    /** A copy whose [extras] have [name] set to [value], or removed when it is null. zh-CN: [extras] 中 [name] 设为 [value] (为 null 时移除) 的副本. */
    fun withExtra(name: String, value: Any?): DownloadMeta {
        require(name !in RESERVED_NAMES) { "Reserved meta.json member: $name" }
        val next = LinkedHashMap(extras)
        if (value == null) next.remove(name) else next[name] = value
        return copy(extras = next)
    }

    fun encode(): String {
        val json = JSONObject()
        json.put("version", FORMAT_VERSION)
        json.put("key", key)
        url?.let { json.put("url", it) }
        sizeBytes?.let { json.put("sizeBytes", it) }
        sha256?.let { json.put("sha256", it) }
        etag?.let { json.put("etag", it) }
        lastModified?.let { json.put("lastModified", it) }
        sourceUrl?.let { json.put("sourceUrl", it) }
        completedAt?.let { json.put("completedAt", it) }
        json.put("lastUsedAt", lastUsedAt)
        json.put("origin", origin.name)
        for ((name, value) in extras) {
            require(name !in RESERVED_NAMES) { "Reserved meta.json member: $name" }
            if (value != null) json.put(name, DownloadJson.toJson(value))
        }
        return json.toString(2)
    }

    companion object {

        const val FORMAT_VERSION = 1

        /** Names of the fields above, not usable in [extras]. zh-CN: 上面字段的名称, 不能用于 [extras]. */
        @JvmField
        val RESERVED_NAMES: Set<String> = setOf(
            "version", "key", "url", "sizeBytes", "sha256", "etag", "lastModified", "sourceUrl", "completedAt", "lastUsedAt", "origin",
        )

        /**
         * Reads [text] written by [encode]; throws [IllegalArgumentException] for anything else, which the store treats as
         * a damaged entry (a miss). Unknown members become [extras].
         * zh-CN: 读取 [encode] 写出的 [text]; 其他内容抛出 [IllegalArgumentException], 仓库将其视为损坏的条目 (未命中). 未知成员进入 [extras].
         */
        @JvmStatic
        fun decode(text: String): DownloadMeta {
            val json = try {
                JSONObject(text)
            } catch (e: JSONException) {
                throw IllegalArgumentException("meta.json is not a JSON object", e)
            }
            val map = DownloadJson.toMap(json)
            val version = DownloadJson.toLong(map["version"])
            require(version == FORMAT_VERSION.toLong()) { "Unsupported meta.json version: ${map["version"]}" }
            val key = string(map, "key")
            require(key != null && DownloadKey.isValid(key)) { "meta.json has no valid key" }
            return DownloadMeta(
                key = key,
                url = string(map, "url"),
                sizeBytes = long(map, "sizeBytes")?.takeIf { it > 0 },
                sha256 = DownloadKey.normalizeSha256(string(map, "sha256")),
                etag = string(map, "etag"),
                lastModified = string(map, "lastModified"),
                sourceUrl = string(map, "sourceUrl"),
                completedAt = long(map, "completedAt"),
                lastUsedAt = long(map, "lastUsedAt") ?: 0L,
                origin = string(map, "origin")?.let { name -> Origin.entries.firstOrNull { it.name == name } } ?: Origin.USER,
                extras = map.filterKeys { it !in RESERVED_NAMES }.filterValues { it != null },
            )
        }

        private fun string(map: Map<String, Any?>, name: String): String? = when (val value = map[name]) {
            null -> null
            is String -> value.takeIf { it.isNotEmpty() }
            else -> throw IllegalArgumentException("meta.json member $name is not a string")
        }

        private fun long(map: Map<String, Any?>, name: String): Long? = when (val value = map[name]) {
            null -> null
            else -> DownloadJson.toLong(value) ?: throw IllegalArgumentException("meta.json member $name is not an integer")
        }

    }

}

/**
 * Conversions between org.json values and plain values (String, Long, Double, Boolean, List, Map); JSON null becomes null.
 * Only what both the Android and the reference org.json have is used.
 * zh-CN: org.json 值与普通值 (String, Long, Double, Boolean, List, Map) 之间的转换; JSON null 转为 null. 只使用 Android 与参考实现共有的接口.
 */
object DownloadJson {

    @JvmStatic
    fun toMap(json: JSONObject): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        val names = json.keys()
        while (names.hasNext()) {
            val name = names.next()
            out[name] = toPlain(json.opt(name))
        }
        return out
    }

    @JvmStatic
    fun toPlain(value: Any?): Any? = when (value) {
        null, JSONObject.NULL -> null
        is JSONObject -> toMap(value)
        is JSONArray -> List(value.length()) { toPlain(value.opt(it)) }
        is Int, is Short, is Byte -> (value as Number).toLong()
        is BigInteger -> if (value.bitLength() < 64) value.toLong() else value.toDouble()
        is BigDecimal -> runCatching { value.longValueExact() }.getOrElse { value.toDouble() }
        is Float -> value.toDouble()
        is Double -> if (value == Math.rint(value) && value >= -9.223372036854776E18 && value < 9.223372036854776E18) value.toLong() else value
        else -> value
    }

    @JvmStatic
    fun toJson(value: Any?): Any = when (value) {
        null -> JSONObject.NULL
        is Map<*, *> -> JSONObject().also { json ->
            for ((name, item) in value) {
                if (item != null) json.put(name as? String ?: throw IllegalArgumentException("JSON member names are strings"), toJson(item))
            }
        }
        is Iterable<*> -> JSONArray().also { array -> value.forEach { array.put(toJson(it)) } }
        is Array<*> -> JSONArray().also { array -> value.forEach { array.put(toJson(it)) } }
        is String, is Boolean, is Long, is Double -> value
        is Int, is Short, is Byte -> (value as Number).toLong()
        is Float -> value.toDouble()
        else -> throw IllegalArgumentException("Not a JSON value: ${value.javaClass.name}")
    }

    /** An integral JSON number as a [Long], null for anything else. zh-CN: 整数 JSON 数字转为 [Long], 其他为 null. */
    @JvmStatic
    fun toLong(value: Any?): Long? = when (val plain = toPlain(value)) {
        is Long -> plain
        else -> null
    }

}
