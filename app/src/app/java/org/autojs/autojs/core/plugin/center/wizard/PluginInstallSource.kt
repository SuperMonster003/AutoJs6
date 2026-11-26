package org.autojs.autojs.core.plugin.center.wizard

import org.autojs.autojs.core.plugin.center.PluginPackageExpectation
import org.autojs.autojs.core.plugin.center.PluginPackageProblem
import java.io.File

/**
 * Where the batch installer gets the package of one plugin (companion P3.5, T7).
 *
 * zh-CN: 批量安装器从哪里取得一个插件的安装包 (companion P3.5, T7).
 */
sealed interface PluginInstallSource {

    /**
     * Downloaded from [url] through the plugin package store and checked against [sha256] (the plugin install wizard,
     * plugins of a companion pack that only list their version).
     *
     * zh-CN: 经插件安装包仓库从 [url] 下载并按 [sha256] 校验 (插件安装向导, 伴生包里仅清单的插件).
     */
    data class Download(val url: String, val sha256: String?) : PluginInstallSource

    /**
     * A package that [provide] writes into the cache, such as an entry streamed out of a companion pack. The installer
     * checks the returned file against [sha256] (when given) and requires the official certificate (T6, D4) before any
     * installer sees it, and deletes it once the plugin is done with (installed, failed, refused or cancelled). [provide]
     * throws to fail the plugin; the message of the exception is shown in the summary, so it should be readable.
     *
     * zh-CN: 由 [provide] 写入缓存的安装包, 例如从伴生包流出的条目. 交给任何安装器之前, 安装器按 [sha256] (给出时) 校验返回的文件并要求
     * 官方证书 (T6, D4); 该插件结束 (装上, 失败, 被拒绝或取消) 后删除该文件. [provide] 以抛出异常表示失败, 异常消息显示在汇总中, 应写成可读的说明.
     */
    class Local(val sha256: String?, val provide: suspend (LocalRequest) -> File) : PluginInstallSource

    /**
     * What a [Local] provider is asked for: write the package to [target] (in the cache, unique per plugin of a run) and
     * return the file written. [isCancelled] turns true when the user stops the run; [onProgress] may be called from any
     * thread with the bytes written of the total.
     *
     * zh-CN: 交给 [Local] 提供方的请求: 把安装包写到 [target] (位于缓存中, 同一次运行中每个插件各不相同) 并返回写好的文件.
     * 用户停止运行后 [isCancelled] 为真; [onProgress] 可在任意线程调用, 报告已写字节数与总数.
     */
    class LocalRequest(
        val packageName: String,
        val target: File,
        val isCancelled: () -> Boolean,
        val onProgress: (done: Long, total: Long) -> Unit,
    )
}

/**
 * One plugin for the batch installer (companion P3.5): what it is, where its package comes from and what the package
 * must be. [versionCode], [sizeBytes] and [declaredSignerSha256] come from the index or the companion pack; unknown
 * values are null or empty and skip their check.
 *
 * - [requireOfficialSigner]: the package must be signed by the official certificate (T6, D4); always set for [PluginInstallSource.Local].
 * - [updatesInstalled]: an installed package of a lower versionCode is updated; otherwise any installed package of the
 *   name counts as done, which is what the plugin install wizard does with plugins installed meanwhile.
 * - [isPossiblyIncompatible]: the ABI or the native page size may not fit, which the run asks about first.
 *
 * zh-CN: 批量安装器要装的一个插件 (companion P3.5): 它是什么, 安装包从哪里来, 安装包应当是什么. [versionCode], [sizeBytes],
 * [declaredSignerSha256] 来自索引或伴生包, 未知时为 null 或空, 跳过对应检查. [requireOfficialSigner]: 安装包必须由官方证书签名
 * (T6, D4), [PluginInstallSource.Local] 恒为真. [updatesInstalled]: 已安装的更低 versionCode 会被更新; 否则只要已安装同名包就视为完成
 * (插件安装向导对期间已装上的插件就是这样处理的). [isPossiblyIncompatible]: ABI 或原生库页大小可能不适用, 运行前先询问.
 */
data class PluginInstallTarget(
    val packageName: String,
    val title: String,
    val source: PluginInstallSource,
    val sizeBytes: Long? = null,
    val versionCode: Long? = null,
    val declaredSignerSha256: Set<String> = emptySet(),
    val requireOfficialSigner: Boolean = false,
    val updatesInstalled: Boolean = false,
    val isPossiblyIncompatible: Boolean = false,
) {

    val isLocal: Boolean
        get() = source is PluginInstallSource.Local

    /** What the package must be (feedback-680 T3, plugin-center T11, companion T6). zh-CN: 安装包应当满足的预期. */
    val expectation: PluginPackageExpectation
        get() = PluginPackageExpectation(
            packageName = packageName,
            versionCode = versionCode?.takeIf { it > 0 },
            sizeBytes = sizeBytes?.takeIf { it > 0 },
            sha256 = when (source) {
                is PluginInstallSource.Download -> source.sha256
                is PluginInstallSource.Local -> source.sha256
            },
            signerSha256 = declaredSignerSha256,
            requireOfficialSigner = requireOfficialSigner || isLocal,
        )

    /**
     * Whether the package installed as [installedVersionCode] (null when not installed) already satisfies this target,
     * so that nothing is installed.
     * zh-CN: 已安装的版本 [installedVersionCode] (未安装时为 null) 是否已满足本目标, 无需安装.
     */
    fun isSatisfiedBy(installedVersionCode: Long?): Boolean = when {
        installedVersionCode == null -> false
        !updatesInstalled -> true
        else -> installedVersionCode >= (versionCode ?: Long.MIN_VALUE)
    }
}

/**
 * The target of a wizard row: a download whose expectation is what the index says about it (feedback-680 T3,
 * plugin-center T11), without the official certificate requirement and without updates, as before (R8).
 * zh-CN: 向导一行对应的目标: 一个下载, 其预期为索引对它的描述 (feedback-680 T3, plugin-center T11); 与之前一样不要求官方证书, 不做更新 (R8).
 */
internal fun PluginInstallWizardItem.toInstallTarget(): PluginInstallTarget {
    val found = indexEntry?.releases?.firstNotNullOfOrNull { release -> release.packageAt(apkUrl)?.let { release to it } }
    return PluginInstallTarget(
        packageName = packageName,
        title = title,
        source = PluginInstallSource.Download(apkUrl.orEmpty(), apkSha256),
        sizeBytes = apkSizeBytes,
        versionCode = found?.first?.versionCode,
        declaredSignerSha256 = found?.second?.signerSha256.orEmpty().toSet(),
        isPossiblyIncompatible = isPossiblyIncompatible,
    )
}

/**
 * The result of one target of [PluginInstallWizardInstaller.install]. [detail] explains a failure; [problem] is set when
 * the package check refused the package (T6, R3); [launcherWarning] tells that the launcher icon setting was not applied
 * to an installed plugin.
 *
 * zh-CN: [PluginInstallWizardInstaller.install] 中一个目标的结果. [detail] 说明失败原因; 安装包检查拒绝该安装包时 [problem] 非空 (T6, R3);
 * [launcherWarning] 说明已装上的插件未能应用启动器图标设置.
 */
data class PluginInstallResult(
    val target: PluginInstallTarget,
    val state: State,
    val detail: String? = null,
    val problem: PluginPackageProblem? = null,
    val launcherWarning: String? = null,
) {
    enum class State {
        /** Installed in this run, or already installed (see [PluginInstallTarget.isSatisfiedBy]). zh-CN: 本次装上或已满足. */
        INSTALLED,

        /** Not installed: [detail] says why. zh-CN: 未装上, 原因见 [detail]. */
        FAILED,

        /** Stopped by the user, or the run did not start. zh-CN: 用户停止, 或运行未开始. */
        CANCELLED,
    }
}
