package org.autojs.autojs.core.plugin.center.download

import org.autojs.autojs.core.pref.SettingsJson
import org.autojs.plugin.downloadkit.DownloadMeta

/**
 * The `meta.json` of one entry of the plugin package store (plugin-center P1.1). It indexes the entry and drives the
 * retention rules; it never stands for a verified package: a package with a known SHA-256 is hashed again on every
 * reuse (D12, T2). [etag] and [lastModified] are the validators of the bytes on disk, the finished package or the `.part`
 * being downloaded; [sizeBytes] is the expected size from the index, or the size the server reported for a URL package.
 *
 * zh-CN: 安装包仓库中一个条目的 `meta.json` (plugin-center P1.1). 它只用于索引条目与执行保留策略, 不作为 "已校验" 的凭据: 已知 SHA-256 的安装包
 * 每次复用都重新计算哈希 (D12, T2). [etag] 与 [lastModified] 是磁盘上字节 (已完成的安装包或正在下载的 `.part`) 的验证头; [sizeBytes] 是索引中的预期大小,
 * URL 安装包则为服务器报告的大小.
 *
 * Since plugin-center P10.1 it is a view of the [DownloadMeta] of the shared download kit: the generic fields map one to
 * one, the plugin fields ([packageName], [versionCode], [lastInstallFailure], [reinstall]) are its extras, and the JSON
 * layout of `meta.json` is the same as before.
 * zh-CN: plugin-center P10.1 起它是共用下载库 [DownloadMeta] 的视图: 通用字段一一对应, 插件字段 ([packageName], [versionCode], [lastInstallFailure],
 * [reinstall]) 是其 extras, `meta.json` 的 JSON 布局与此前相同.
 *
 * Created by Claude (Opus 5.5) on Nov 15, 2026.
 * Modified by Claude (Opus 5.5) as of Nov 16, 2026.
 */
data class PluginPackageMeta(
    val key: String,
    val url: String? = null,
    val packageName: String? = null,
    val versionCode: Long? = null,
    val sizeBytes: Long? = null,
    /** The expected SHA-256 of an index package, or the SHA-256 of a finished URL package. zh-CN: 索引安装包的预期 SHA-256, 或已完成的 URL 安装包的 SHA-256. */
    val sha256: String? = null,
    val etag: String? = null,
    val lastModified: String? = null,
    val completedAt: Long? = null,
    val lastUsedAt: Long = 0L,
    val origin: Origin = Origin.USER,
    /** Why the last installation of this package did not finish, for the "downloaded" state (D1). zh-CN: 上次安装未完成的原因, 用于 "已下载" 状态 (D1). */
    val lastInstallFailure: String? = null,
    /** The planned reinstall that holds this package, kept across processes (Q33 B). zh-CN: 持有本安装包的重装计划, 跨进程保留 (Q33 B). */
    val reinstall: ReinstallPlan? = null,
) {

    /** Who asked for the package; prefetched ones are evicted first (T13). zh-CN: 下载的发起方; 预下载的包优先被驱逐 (T13). */
    enum class Origin { USER, PREFETCH }

    /**
     * A reinstall of this package below the installed version (plugin-center P3.5), written into the metadata so it
     * outlives the process (Q33 B): the store holds the package for it in every process, as [PluginPackageStore.markInUse]
     * does within one, and [PluginReinstallPlans] picks the plan up again after a process start. It carries what the
     * metadata does not, so the request can be rebuilt without the index: [title], [signerSha256] and
     * [confirmBeforeInstall]; [replacesVersionCode] is the version installed when the plan started, and
     * [uninstallAskedAt] the time the system was last asked to uninstall the plugin for it.
     *
     * zh-CN: 本安装包低于已安装版本的重新安装 (plugin-center P3.5), 写入元数据从而跨进程保留 (Q33 B): 每个进程中仓库都为它持有安装包, 与进程内的
     * [PluginPackageStore.markInUse] 相同, 进程启动后由 [PluginReinstallPlans] 重新接管. 它记录元数据没有的信息, 使请求无需索引即可重建: [title],
     * [signerSha256] 与 [confirmBeforeInstall]; [replacesVersionCode] 是计划开始时已安装的版本, [uninstallAskedAt] 是最近一次为它请求系统卸载插件的时间.
     */
    data class ReinstallPlan(
        val plannedAt: Long,
        val title: String,
        val signerSha256: List<String> = emptyList(),
        val confirmBeforeInstall: Boolean = true,
        val replacesVersionCode: Long? = null,
        val uninstallAskedAt: Long? = null,
    ) {
        internal fun toMap(): Map<String, Any?> = LinkedHashMap<String, Any?>().apply {
            put("plannedAt", plannedAt)
            put("title", title)
            if (signerSha256.isNotEmpty()) put("signerSha256", signerSha256)
            put("confirmBeforeInstall", confirmBeforeInstall)
            replacesVersionCode?.let { put("replacesVersionCode", it) }
            uninstallAskedAt?.let { put("uninstallAskedAt", it) }
        }

        internal companion object {
            fun fromMap(map: Map<*, *>): ReinstallPlan {
                val plannedAt = SettingsJson.toLong(map["plannedAt"]) ?: throw IllegalArgumentException("reinstall plan has no plannedAt")
                val title = map["title"] as? String ?: throw IllegalArgumentException("reinstall plan has no title")
                val signers = when (val value = map["signerSha256"]) {
                    null -> emptyList()
                    is List<*> -> value.map { (it as? String)?.let(PluginPackageKey::normalizeSha256) ?: throw IllegalArgumentException("reinstall plan has a bad signer") }
                    else -> if (SettingsJson.isNull(value)) emptyList() else throw IllegalArgumentException("reinstall plan signers are not a list")
                }
                return ReinstallPlan(
                    plannedAt = plannedAt,
                    title = title,
                    signerSha256 = signers,
                    confirmBeforeInstall = map["confirmBeforeInstall"] as? Boolean ?: true,
                    replacesVersionCode = SettingsJson.toLong(map["replacesVersionCode"]),
                    uninstallAskedAt = SettingsJson.toLong(map["uninstallAskedAt"]),
                )
            }
        }
    }

    /** A strong ETag, the only kind `If-Range` may carry. zh-CN: 强 ETag, `If-Range` 只能携带这种. */
    val strongEtag: String? get() = etag?.takeUnless { it.startsWith("W/") }

    /** The validator for `If-Range`: a strong ETag, otherwise Last-Modified (T3). zh-CN: `If-Range` 使用的验证头: 强 ETag, 否则 Last-Modified (T3). */
    val rangeValidator: String? get() = strongEtag ?: lastModified

    val hasValidator: Boolean get() = etag != null || lastModified != null

    fun encode(): String = toDownloadMeta().encode()

    /**
     * The [DownloadMeta] of this metadata; members of [base] that this class does not know (e.g. the source URL of the
     * bytes on disk) are kept.
     * zh-CN: 本元数据对应的 [DownloadMeta]; 保留 [base] 中本类不认识的成员 (例如磁盘上字节的来源 URL).
     */
    fun toDownloadMeta(base: DownloadMeta? = null): DownloadMeta {
        val extras = LinkedHashMap(base?.extras.orEmpty())
        fun put(name: String, value: Any?) {
            if (value == null) extras.remove(name) else extras[name] = value
        }
        put(PACKAGE_NAME, packageName)
        put(VERSION_CODE, versionCode)
        put(LAST_INSTALL_FAILURE, lastInstallFailure)
        put(REINSTALL, reinstall?.toMap())
        return (base ?: DownloadMeta(key = key)).copy(
            key = key,
            url = url,
            sizeBytes = sizeBytes,
            sha256 = sha256,
            etag = etag,
            lastModified = lastModified,
            completedAt = completedAt,
            lastUsedAt = lastUsedAt,
            origin = DownloadMeta.Origin.valueOf(origin.name),
            extras = extras,
        )
    }

    companion object {

        const val FORMAT_VERSION = DownloadMeta.FORMAT_VERSION

        /**
         * Reads [text] written by [encode]; throws [IllegalArgumentException] for anything else, which the store treats as
         * a damaged entry (a miss, P1.1).
         * zh-CN: 读取 [encode] 写出的 [text]; 其他内容抛出 [IllegalArgumentException], 仓库将其视为损坏的条目 (未命中, P1.1).
         */
        fun decode(text: String): PluginPackageMeta = from(DownloadMeta.decode(text))

        internal const val PACKAGE_NAME = "packageName"
        internal const val VERSION_CODE = "versionCode"
        internal const val LAST_INSTALL_FAILURE = "lastInstallFailure"
        internal const val REINSTALL = "reinstall"

        /**
         * Reads the plugin fields of [meta]; throws [IllegalArgumentException] when one of them is malformed (damaged metadata).
         * zh-CN: 读取 [meta] 的插件字段; 其中任一字段格式不对时抛出 [IllegalArgumentException] (损坏的元数据).
         */
        fun from(meta: DownloadMeta): PluginPackageMeta {
            val map = meta.extras
            return PluginPackageMeta(
                key = meta.key,
                url = meta.url,
                packageName = string(map, PACKAGE_NAME),
                versionCode = long(map, VERSION_CODE),
                sizeBytes = meta.sizeBytes,
                sha256 = meta.sha256,
                etag = meta.etag,
                lastModified = meta.lastModified,
                completedAt = meta.completedAt,
                lastUsedAt = meta.lastUsedAt,
                origin = Origin.valueOf(meta.origin.name),
                lastInstallFailure = string(map, LAST_INSTALL_FAILURE),
                reinstall = when (val value = map[REINSTALL]) {
                    null -> null
                    is Map<*, *> -> ReinstallPlan.fromMap(value)
                    else -> if (SettingsJson.isNull(value)) null else throw IllegalArgumentException("meta.json member reinstall is not an object")
                },
            )
        }

        private fun string(map: Map<String, Any?>, name: String): String? = when (val value = map[name]) {
            null -> null
            is String -> value.takeIf { it.isNotEmpty() }
            else -> if (SettingsJson.isNull(value)) null else throw IllegalArgumentException("meta.json member $name is not a string")
        }

        private fun long(map: Map<String, Any?>, name: String): Long? = when (val value = map[name]) {
            null -> null
            else -> if (SettingsJson.isNull(value)) null else SettingsJson.toLong(value) ?: throw IllegalArgumentException("meta.json member $name is not an integer")
        }

    }

}
