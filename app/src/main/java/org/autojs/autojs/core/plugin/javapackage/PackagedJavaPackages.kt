package org.autojs.autojs.core.plugin.javapackage

import android.content.Context
import android.os.SystemClock
import android.util.Log
import org.autojs.autojs.core.plugin.javapackage.PluginJavaPackageCatalog.Entry
import org.autojs.autojs.core.plugin.javapackage.PluginJavaPackageState.Installed
import org.autojs.autojs.core.plugin.javapackage.PluginJavaPackageState.Reason
import org.autojs.autojs6.R
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * The plugins a packaged app takes along for the Java packages of [PluginJavaPackageCatalog] (Java Libraries roadmap
 * P2.1, D13 / D15 / D16): the plugins whose packages the scripts name ([JavaPackageUsageScanner]), and the whole Java
 * Libraries plugin when "Java Libraries" is selected. A plugin whose packages may be used now
 * ([PluginJavaPackageState.unavailableReason]) gives its dex files and Java resources ([isPayloadEntry]) to one zip,
 * written with its [Descriptor] to [ASSET_ROOT] of the app, where the packaged app loads the classes first (P2.2); the
 * other packages are reported with the reason and the build goes on.
 *
 * zh-CN: 打包应用为 [PluginJavaPackageCatalog] 中的 Java 包带上的插件 (Java Libraries ROADMAP P2.1, D13 / D15 / D16): 脚本引用了其包的插件
 * ([JavaPackageUsageScanner]), 以及勾选 "Java Libraries" 时的整个 Java Libraries 插件. 当前可以使用其包的插件
 * ([PluginJavaPackageState.unavailableReason]) 把 dex 文件与 Java 资源 ([isPayloadEntry]) 写成一个 zip, 连同 [Descriptor] 放进应用的
 * [ASSET_ROOT], 打包应用先从那里加载类 (P2.2); 其余的包连同原因报告出来, 构建照常进行.
 */
internal object PackagedJavaPackages {

    /** The asset directory of the payloads in the packaged app. zh-CN: 打包应用中载荷所在的 assets 目录. */
    const val ASSET_DIR = "java-packages"

    /** Where the build inputs archive puts the payloads; the template copies them as they are. */
    const val ASSET_ROOT = "assets/$ASSET_DIR"

    /** The Plugin Center engine of the plugin "Java Libraries" takes along whole. */
    const val JAVA_LIBRARIES_ENGINE = "java-libraries"

    const val DESCRIPTOR_FORMAT = 1

    private const val TAG = "PackagedJavaPackages"

    // A fixed entry time (2000-01-01 UTC), so a payload depends only on the plugin APK.
    // zh-CN: 固定的条目时间 (2000-01-01 UTC), 使载荷只取决于插件 APK.
    private const val ENTRY_TIME = 946_684_800_000L

    private val EXCLUDED_DIRECTORIES = listOf("res/", "assets/", "lib/", "META-INF/com/android/build/")

    private val EXCLUDED_FILES = setOf(
        "AndroidManifest.xml",
        "resources.arsc",
        "stamp-cert-sha256",
        "META-INF/MANIFEST.MF",
        "META-INF/version-control-info.textproto",
    )

    private val SIGNATURE_EXTENSIONS = setOf("SF", "RSA", "DSA", "EC")

    /**
     * What the packaged app reads beside a payload: the plugin [packageName] ([title]) at [versionName] / [versionCode]
     * exports [exports]; the payload has [size] bytes with the SHA-256 [sha256] (lowercase hex).
     * zh-CN: 打包应用在载荷旁读取的说明: 插件 [packageName] ([title]) 的 [versionName] / [versionCode] 版本导出 [exports]; 载荷共 [size] 字节,
     * SHA-256 为 [sha256] (小写十六进制).
     */
    class Descriptor(
        val packageName: String,
        val title: String,
        val exports: Set<String>,
        val versionName: String,
        val versionCode: Long,
        val sha256: String,
        val size: Long,
    ) {
        fun toJson(): String = JSONObject()
            .put("format", DESCRIPTOR_FORMAT)
            .put("packageName", packageName)
            .put("title", title)
            .put("exports", JSONArray(exports.toList()))
            .put("versionName", versionName)
            .put("versionCode", versionCode)
            .put("sha256", sha256)
            .put("size", size)
            .toString(2)

        companion object {

            /** The descriptor in [text], or null when it is not one of [DESCRIPTOR_FORMAT]. */
            fun parse(text: String): Descriptor? = runCatching {
                val json = JSONObject(text)
                if (json.optInt("format") != DESCRIPTOR_FORMAT) return null
                val exports = json.getJSONArray("exports").let { array -> (0 until array.length()).mapTo(LinkedHashSet()) { array.getString(it) } }
                Descriptor(
                    packageName = json.getString("packageName"),
                    title = json.optString("title"),
                    exports = exports,
                    versionName = json.optString("versionName"),
                    versionCode = json.getLong("versionCode"),
                    sha256 = json.getString("sha256").lowercase(),
                    size = json.getLong("size"),
                ).takeIf { it.packageName.isNotBlank() && SHA256_HEX.matches(it.sha256) && it.size > 0 }
            }.getOrNull()

            private val SHA256_HEX = Regex("[0-9a-f]{64}")
        }
    }

    /** The payload of one plugin for [prefixes] (the packages in use): its zip [bytes] and [descriptor]. */
    class Payload(val descriptor: Descriptor, val prefixes: List<String>, val bytes: ByteArray) {
        val zipName get() = zipName(descriptor.packageName)
        val descriptorName get() = descriptorName(descriptor.packageName)
    }

    /** The packages [prefixes] of the plugin [packageName] ([title]) not packaged, and why. */
    data class Missing(val packageName: String, val title: String, val prefixes: List<String>, val reason: Reason, val minVersionName: String)

    class Plan(val payloads: List<Payload>, val missing: List<Missing>) {

        /** The files under [ASSET_ROOT]: the zip and the descriptor of each payload. zh-CN: [ASSET_ROOT] 下的文件. */
        val files: Map<String, ByteArray>
            get() = LinkedHashMap<String, ByteArray>().also { files ->
                payloads.forEach { payload ->
                    files[payload.zipName] = payload.bytes
                    files[payload.descriptorName] = payload.descriptor.toJson().toByteArray(Charsets.UTF_8)
                }
            }

        companion object {
            val EMPTY = Plan(emptyList(), emptyList())
        }
    }

    fun zipName(packageName: String) = "$packageName.zip"

    fun descriptorName(packageName: String) = "$packageName.json"

    /**
     * The entries wanted per plugin package, both in catalog order: the entries [scanned] in the scripts, and every entry
     * of the Java Libraries plugin when [javaLibrariesSelected].
     * zh-CN: 每个插件包要带上的登记项, 均按登记表顺序: 脚本中扫描到的登记项 [scanned], 以及 [javaLibrariesSelected] 时 Java Libraries 插件的全部登记项.
     */
    fun wanted(scanned: Set<Entry>, javaLibrariesSelected: Boolean): Map<String, List<Entry>> =
        PluginJavaPackageCatalog.ENTRIES
            .filter { it in scanned || (javaLibrariesSelected && it.engine == JAVA_LIBRARIES_ENGINE) }
            .groupBy { it.packageName }

    /**
     * The plan for [wanted]: [stateOf] gives the state of a plugin now, [payloadOf] the payload zip of an installed one
     * (null when its APKs cannot be read, reported as [Reason.INCOMPATIBLE]).
     */
    fun plan(wanted: Map<String, List<Entry>>, stateOf: (String) -> PluginJavaPackageState, payloadOf: (Installed) -> ByteArray?): Plan {
        val payloads = ArrayList<Payload>()
        val missing = ArrayList<Missing>()
        wanted.forEach { (packageName, entries) ->
            val first = entries.first()
            val state = stateOf(packageName)
            val reasons = entries.associateWith { state.unavailableReason(it) }
            val usable = entries.filter { reasons[it] == null }
            val unreadable = if (usable.isNotEmpty() && state is Installed) {
                val bytes = payloadOf(state)
                if (bytes != null) {
                    val descriptor = Descriptor(
                        packageName = packageName,
                        title = first.title,
                        exports = state.exports,
                        versionName = state.versionName,
                        versionCode = state.versionCode,
                        sha256 = sha256(bytes),
                        size = bytes.size.toLong(),
                    )
                    payloads += Payload(descriptor, usable.map { it.prefix }, bytes)
                    emptyList()
                } else usable
            } else usable
            val unavailable = entries.mapNotNull { entry -> (reasons[entry] ?: Reason.INCOMPATIBLE.takeIf { entry in unreadable })?.let { entry to it } }
            unavailable.groupBy({ it.second }, { it.first }).forEach { (reason, group) ->
                missing += Missing(packageName, first.title, group.map { it.prefix }, reason, first.minVersionName)
            }
        }
        return Plan(payloads, missing)
    }

    /**
     * Whether the plugin APK entry [name] goes to the payload: the dex files and the Java resources, not the Android
     * resources, assets, native libraries, the manifest or the signature and build metadata.
     * zh-CN: 插件 APK 条目 [name] 是否进入载荷: dex 文件与 Java 资源进入, Android 资源, assets, 原生库, 清单, 签名与构建元数据不进入.
     */
    fun isPayloadEntry(name: String): Boolean {
        if (name.isEmpty() || name.startsWith('/') || '\\' in name || name.endsWith('/')) return false
        if (name.split('/').any { it.isEmpty() || it == "." || it == ".." }) return false
        if (name in EXCLUDED_FILES || EXCLUDED_DIRECTORIES.any { name.startsWith(it) }) return false
        if (name.startsWith("META-INF/") && name.indexOf('/', "META-INF/".length) < 0) {
            val simple = name.substring("META-INF/".length)
            if (simple.startsWith("SIG-") || simple.substringAfterLast('.', "").uppercase() in SIGNATURE_EXTENSIONS) return false
        }
        return true
    }

    /**
     * The payload zip of the plugin APKs [apks] (the base APK first, a name taken from the first APK that has it): the
     * entries of [isPayloadEntry] in name order, with a fixed time.
     * zh-CN: 插件 APK [apks] (基础 APK 在前, 同名条目取先出现的) 的载荷 zip: [isPayloadEntry] 的条目按名字排序, 时间固定.
     */
    fun payloadZip(apks: List<File>, checkCancelled: () -> Unit = {}): ByteArray {
        val out = ByteArrayOutputStream()
        val written = HashSet<String>()
        ZipOutputStream(out).use { zip ->
            apks.forEach { apk ->
                ZipFile(apk).use { source ->
                    source.entries().asSequence()
                        .filter { !it.isDirectory && isPayloadEntry(it.name) }
                        .sortedBy { it.name }
                        .filter { written.add(it.name) }
                        .forEach { entry ->
                            checkCancelled()
                            zip.putNextEntry(ZipEntry(entry.name).apply { time = ENTRY_TIME })
                            source.getInputStream(entry).use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                }
            }
        }
        return out.toByteArray()
    }

    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /**
     * The plan on this device for the scripts of [source] (its [excludedDirs] skipped) and the selection of "Java
     * Libraries": the plugin states of the host and the APKs of the installed plugins.
     */
    fun plan(context: Context, source: File, excludedDirs: List<File>, javaLibrariesSelected: Boolean, checkCancelled: () -> Unit = {}): Plan {
        val started = SystemClock.elapsedRealtime()
        val wanted = wanted(JavaPackageUsageScanner.scan(source, excludedDirs, checkCancelled), javaLibrariesSelected)
        val scanned = SystemClock.elapsedRealtime()
        if (wanted.isEmpty()) {
            Log.i(TAG, "scan ${scanned - started} ms: no Java package in use")
            return Plan.EMPTY
        }
        return plan(wanted, { PluginJavaPackages.installedState(context, it) }) { state ->
            checkCancelled()
            try {
                payloadZip(state.codePaths.map(::File), checkCancelled)
            } catch (e: java.io.IOException) {
                Log.w(TAG, "Cannot read ${state.codePaths}", e)
                null
            }
        }.also { plan ->
            val payloads = plan.payloads.map { "${it.descriptor.packageName} v${it.descriptor.versionName} ${it.bytes.size} B" }
            Log.i(TAG, "scan ${scanned - started} ms, plan ${SystemClock.elapsedRealtime() - scanned} ms: payloads $payloads, missing ${plan.missing.map { "${it.packageName} ${it.prefixes} ${it.reason}" }}")
        }
    }

    /** One line per result for the build success dialog: each payload, then each group of missing packages. */
    fun notices(context: Context, plan: Plan): List<String> = buildList {
        plan.payloads.forEach { payload ->
            add(context.getString(R.string.text_apk_build_java_packages_packaged, payload.descriptor.title, payload.prefixes.joinToString(", ")))
        }
        plan.missing.forEach { missing ->
            val prefixes = missing.prefixes.joinToString(", ")
            add(
                when (missing.reason) {
                    Reason.NOT_INSTALLED -> context.getString(R.string.warning_apk_build_java_packages_not_installed, missing.title, prefixes, missing.minVersionName)
                    Reason.UNAUTHORIZED -> context.getString(R.string.warning_apk_build_java_packages_not_authorized, missing.title, prefixes)
                    Reason.PLUGIN_DISABLED -> context.getString(R.string.warning_apk_build_java_packages_plugin_disabled, missing.title, prefixes)
                    Reason.INCOMPATIBLE -> context.getString(R.string.warning_apk_build_java_packages_incompatible, missing.title, prefixes, missing.minVersionName)
                }
            )
        }
    }

}
