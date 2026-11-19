package org.autojs.autojs.ui.companion.apply

import org.autojs.autojs.core.companion.CompanionPackManifest

/**
 * What the overview page of a companion pack shows (docs/companion/ROADMAP.md P3.1): the name, the export time, the
 * device and the AutoJs6 that exported it, the count and size of each part, and the warnings of a newer format or of
 * another host package (pack-format-v1.md 3.4). Built from the manifest alone, so the page appears as soon as
 * `pack.json` is read, before the first pass checks the rest. Pure JVM; the page turns it into text.
 *
 * zh-CN: 伴生包概览页显示的内容 (ROADMAP P3.1): 名称, 导出时间, 导出所在的设备与 AutoJs6, 各部分的数量与体积, 以及更高格式与其他宿主
 * 包名的警告 (pack-format-v1.md 3.4). 只依据清单生成, 因此读到 `pack.json` 即可显示概览, 不必等第一遍校验其余条目. 纯 JVM, 文字由页面生成.
 */
data class CompanionPackOverview(
    /** The name given at export, empty when none. zh-CN: 导出时起的名称, 没有时为空. */
    val name: String,
    /** `createdAt` as written (`yyyy-MM-ddTHH:mm:ss` with an optional fraction and zone). zh-CN: 原样的 `createdAt`. */
    val createdAt: String,
    val formatVersion: Int,
    val device: Device,
    val host: Host,
    val plugins: Plugins,
    val settings: Settings?,
    val permissions: Permissions?,
    val files: Files?,
    val warnings: Set<CompanionPackManifest.Warning>,
) {

    data class Device(val model: String, val sdk: Int, val abis: List<String>)

    /** The AutoJs6 that exported the pack, and its package when the pack embeds it (T18). */
    data class Host(val packageName: String, val versionName: String, val versionCode: Long, val apkBytes: Long?)

    /** Plugins: [embedded] carry their package (D3), the others are listed only and are downloaded on apply. */
    data class Plugins(val embedded: Int, val manifestOnly: Int, val embeddedBytes: Long, val items: List<Plugin>) {
        val count: Int
            get() = embedded + manifestOnly
    }

    data class Plugin(val packageName: String, val title: String, val versionName: String, val versionCode: Long, val apkBytes: Long?)

    /**
     * The embedded settings archive: categories, plugin settings folders, whether it has sealed content and whether a
     * password unlocks it on another device (pack-format-v1.md 3.2).
     */
    data class Settings(val categories: Int, val pluginFolders: Int, val sealed: Boolean, val passwordSlot: Boolean, val bytes: Long)

    data class Permissions(val entries: Int, val accessibilityService: Boolean)

    data class Files(val count: Int, val bytes: Long)

    /** The bytes the entries of the parts take (the packages, the settings archive and the files), without `pack.json`. */
    val contentBytes: Long
        get() = plugins.embeddedBytes + (host.apkBytes ?: 0L) + (settings?.bytes ?: 0L) + (files?.bytes ?: 0L)

    /** Whether the pack holds nothing to apply (no plugin, settings, permissions, files or AutoJs6 package). */
    val isEmpty: Boolean
        get() = plugins.count == 0 && settings == null && (permissions == null || permissions.entries == 0 && !permissions.accessibilityService) &&
            (files == null || files.count == 0) && host.apkBytes == null

    companion object {

        /**
         * The overview of [manifest] read by the AutoJs6 package [hostPackageName] (the warning of another host
         * package compares with it).
         * zh-CN: 由包名为 [hostPackageName] 的 AutoJs6 读取 [manifest] 时的概览 (其他宿主包名的警告与它比较).
         */
        @JvmStatic
        fun of(manifest: CompanionPackManifest, hostPackageName: String): CompanionPackOverview {
            val embedded = manifest.plugins.filter { it.apk != null }
            return CompanionPackOverview(
                name = manifest.name.trim(),
                createdAt = manifest.createdAt,
                formatVersion = manifest.formatVersion,
                device = Device(manifest.device.model, manifest.device.sdk, manifest.device.abis),
                host = Host(manifest.host.packageName, manifest.host.versionName, manifest.host.versionCode, manifest.host.apk?.sizeBytes),
                plugins = Plugins(
                    embedded = embedded.size,
                    manifestOnly = manifest.plugins.size - embedded.size,
                    embeddedBytes = embedded.sumOf { it.apk!!.sizeBytes },
                    items = manifest.plugins.map { Plugin(it.packageName, it.title, it.versionName, it.versionCode, it.apk?.sizeBytes) },
                ),
                settings = manifest.settings?.let { Settings(it.categories, it.plugins, it.sealed, it.passwordSlot, it.archive.sizeBytes) },
                permissions = manifest.permissions?.let { Permissions(it.entries.size, it.accessibilityService) },
                files = manifest.files?.let { f -> Files(f.entries.size, f.entries.sumOf { it.sizeBytes }) },
                warnings = manifest.warnings(hostPackageName),
            )
        }

        /**
         * The Android release of API level [sdk] ("14" for 34), or null for a level this table does not know.
         * zh-CN: API 级别 [sdk] 对应的 Android 版本 (34 为 "14"), 表中没有的级别为 null.
         */
        @JvmStatic
        fun androidRelease(sdk: Int): String? = when (sdk) {
            21 -> "5.0"
            22 -> "5.1"
            23 -> "6.0"
            24 -> "7.0"
            25 -> "7.1"
            26 -> "8.0"
            27 -> "8.1"
            28 -> "9"
            29 -> "10"
            30 -> "11"
            31 -> "12"
            32 -> "12L"
            33 -> "13"
            34 -> "14"
            35 -> "15"
            36 -> "16"
            37 -> "17"
            else -> null
        }

        /** "Android 14 (API 34)", or "API 40" for a level [androidRelease] does not know. zh-CN: 设备系统版本的显示文字. */
        @JvmStatic
        fun androidText(sdk: Int): String = androidRelease(sdk)?.let { "Android $it (API $sdk)" } ?: "API $sdk"

        private val TIME = Regex("""(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})(?::(\d{2}))?.*""")

        /**
         * `createdAt` as `yyyy-MM-dd HH:mm`, the time of the exporting device (the zone is not converted: the overview
         * tells when the user exported, as their clock showed it); the text as it is when it does not parse.
         * zh-CN: 以 `yyyy-MM-dd HH:mm` 表示的 `createdAt`, 为导出设备上的时间 (不换算时区: 概览说明用户按其时钟何时导出); 无法解析时原样返回.
         */
        @JvmStatic
        fun displayTime(createdAt: String): String {
            val m = TIME.matchEntire(createdAt) ?: return createdAt
            val (y, mo, d, h, mi) = m.destructured
            return "$y-$mo-$d $h:$mi"
        }
    }
}
