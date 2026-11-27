package org.autojs.autojs.compat

import android.content.Context
import android.net.Uri
import org.autojs.autojs.core.plugin.installer.PackageInstallRouter
import java.io.File

/**
 * The install routes of [ActivityLaunchCompatibilityProbeActivity] in AutoJs6 debug builds ("install-ui" and
 * "installer-integration"). The package install router moved to the app flavor with the installer module (inrt-slim
 * P6.25, D63), so the shared `debug` source set reaches it through this object; the inrt flavor declares its own
 * [CompatibilityProbeInstallRoutes] in `src/inrtDebug`, which reports the routes as unavailable.
 *
 * zh-CN: AutoJs6 debug 构建中 [ActivityLaunchCompatibilityProbeActivity] 的安装路由 ("install-ui" 与 "installer-integration"). 安装路由器随安装模块搬到了
 * app 风味 (inrt-slim P6.25, D63), 共用的 `debug` 源集经本对象调用它; inrt 风味在 `src/inrtDebug` 中声明自己的 [CompatibilityProbeInstallRoutes],
 * 报告这两个路由不可用.
 *
 * Created by Claude (Opus 5.5) on Nov 27, 2026.
 */
internal object CompatibilityProbeInstallRoutes {

    const val AVAILABLE = true

    fun install(context: Context, packageFile: File): Boolean = PackageInstallRouter.install(context, packageFile)

    /** Returns null when the package landed, the failure detail otherwise. zh-CN: 安装成功时返回 null, 否则返回失败详情. */
    suspend fun installAndAwait(context: Context, packageUri: Uri, packageName: String, displayName: String): String? =
        when (val outcome = PackageInstallRouter.installAndAwait(context, packageUri, packageName, displayName)) {
            is PackageInstallRouter.AwaitResult.Success -> null
            is PackageInstallRouter.AwaitResult.Failure -> outcome.detail
        }

}
