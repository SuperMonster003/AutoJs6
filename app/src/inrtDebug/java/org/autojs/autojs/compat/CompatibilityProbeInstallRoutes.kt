package org.autojs.autojs.compat

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * The install routes of [ActivityLaunchCompatibilityProbeActivity] in packaged application debug builds: the package
 * install router is only in AutoJs6 (inrt-slim P6.25, D63), so "install-ui" and "installer-integration" report an error
 * here, while the background activity launch routes run unchanged. AutoJs6 declares its own
 * [CompatibilityProbeInstallRoutes] in `src/appDebug`.
 *
 * zh-CN: 打包应用 debug 构建中 [ActivityLaunchCompatibilityProbeActivity] 的安装路由: 安装路由器只在 AutoJs6 中 (inrt-slim P6.25, D63), 所以
 * "install-ui" 与 "installer-integration" 在这里报错, 后台启动活动的各路由照常运行. AutoJs6 在 `src/appDebug` 中声明自己的
 * [CompatibilityProbeInstallRoutes].
 *
 * Created by Claude (Opus 5.5) on Nov 27, 2026.
 */
internal object CompatibilityProbeInstallRoutes {

    const val AVAILABLE = false

    fun install(context: Context, packageFile: File): Boolean = throw unavailable()

    suspend fun installAndAwait(context: Context, packageUri: Uri, packageName: String, displayName: String): String? = throw unavailable()

    private fun unavailable() = UnsupportedOperationException("The install routes are only available in AutoJs6 (inrt-slim P6.25)")

}
