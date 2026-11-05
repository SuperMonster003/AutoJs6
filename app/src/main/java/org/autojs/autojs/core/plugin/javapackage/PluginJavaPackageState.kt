package org.autojs.autojs.core.plugin.javapackage

/**
 * What the host knows about one plugin of [PluginJavaPackageCatalog] at one moment, and whether an entry of it can be used.
 * Pure, so the states are tested on the JVM; [PluginJavaPackages] builds it from the PackageManager and the Plugin Center
 * stores.
 *
 * zh-CN: 宿主某一时刻对 [PluginJavaPackageCatalog] 中某个插件的了解, 以及其登记项能否使用. 纯逻辑, 各状态在 JVM 上测试;
 * [PluginJavaPackages] 由 PackageManager 与插件中心的存储构建它.
 */
internal sealed interface PluginJavaPackageState {

    /** Not installed, not visible or disabled by the system. zh-CN: 未安装, 不可见或被系统停用. */
    data object NotInstalled : PluginJavaPackageState

    /**
     * Installed: [exports] are the packages of its [PluginJavaPackageCatalog.META_DATA_EXPORTS], [codePaths] the APKs its
     * classes are loaded from.
     */
    data class Installed(
        val versionCode: Long,
        val lastUpdateTime: Long,
        val authorized: Boolean,
        val pluginEnabled: Boolean,
        val exports: Set<String>,
        val codePaths: List<String>,
        val versionName: String = "",
    ) : PluginJavaPackageState

    /**
     * Carried into this packaged app (Java Libraries roadmap P2.2, D14): [exports] are those of its
     * `assets/java-packages/<package>.json`, whose payload with this [sha256] was extracted and verified.
     * zh-CN: 已带入本打包应用 (Java Libraries ROADMAP P2.2, D14): [exports] 来自其 `assets/java-packages/<包名>.json`,
     * 该说明中 SHA-256 为 [sha256] 的载荷已解出并通过校验.
     */
    data class Packaged(
        val versionCode: Long,
        val versionName: String,
        val exports: Set<String>,
        val sha256: String,
    ) : PluginJavaPackageState

    enum class Reason(val code: String) {
        NOT_INSTALLED("not-installed"),
        UNAUTHORIZED("unauthorized"),
        PLUGIN_DISABLED("plugin-disabled"),

        /** Installed, but a version that does not export the package. zh-CN: 已安装, 但该版本没有导出这个包. */
        INCOMPATIBLE("incompatible"),
    }

    /** Why the classes of [entry] cannot be loaded now, or null when they can. zh-CN: [entry] 的类当前不能加载的原因, 可以加载时为 null. */
    fun unavailableReason(entry: PluginJavaPackageCatalog.Entry): Reason? = when (this) {
        NotInstalled -> Reason.NOT_INSTALLED
        is Installed -> when {
            entry.prefix !in exports || codePaths.isEmpty() -> Reason.INCOMPATIBLE
            !authorized -> Reason.UNAUTHORIZED
            !pluginEnabled -> Reason.PLUGIN_DISABLED
            else -> null
        }
        is Packaged -> if (entry.prefix in exports) null else Reason.INCOMPATIBLE
    }

}
