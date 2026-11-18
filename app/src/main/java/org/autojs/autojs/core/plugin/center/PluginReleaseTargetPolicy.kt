package org.autojs.autojs.core.plugin.center

/** Selects the action target shown for an installed plugin. */
object PluginReleaseTargetPolicy {

    data class Target(
        val release: PluginIndexRelease,
        val requiresDowngradeReinstall: Boolean,
    )

    /**
     * [isSupportedByHost] tells whether this AutoJs6 can use a release ([PluginHostRequirementPolicy.isSupported]): an update
     * that needs a higher AutoJs6 version is not offered, because the updated plugin could not be enabled.
     * zh-CN: [isSupportedByHost] 说明当前 AutoJs6 能否使用某个发行 ([PluginHostRequirementPolicy.isSupported]): 需要更高 AutoJs6 版本的更新不提供,
     * 因为更新后的插件无法启用.
     */
    fun resolve(
        releases: List<PluginIndexRelease>,
        installedVersionCode: Long?,
        allowUpdateCheck: Boolean,
        isIgnored: (Long) -> Boolean,
        isSupportedByHost: (PluginIndexRelease) -> Boolean = { true },
    ): Target? {
        if (!allowUpdateCheck || installedVersionCode == null) return null

        releases
            .asSequence()
            .filter { it.versionCode > installedVersionCode }
            .filter(isSupportedByHost)
            .sortedByDescending { it.versionCode }
            .firstOrNull { !isIgnored(it.versionCode) }
            ?.let { release ->
                return Target(
                    release = release,
                    requiresDowngradeReinstall = false,
                )
            }

        val matrixTarget = releases
            .asSequence()
            .filter { it.compatibilityMatrixMatched }
            .maxByOrNull { it.versionCode }
            ?: return null
        if (matrixTarget.versionCode >= installedVersionCode) return null

        return Target(
            release = matrixTarget,
            requiresDowngradeReinstall = true,
        )
    }
}
