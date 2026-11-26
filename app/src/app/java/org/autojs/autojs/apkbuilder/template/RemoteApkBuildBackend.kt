package org.autojs.autojs.apkbuilder.template

import android.content.Context
import org.autojs.autojs.apkbuilder.ApkBuilder
import org.autojs.autojs.project.ProjectConfig
import org.autojs.plugin.apkbuilder.template.ApkBuildResult
import org.autojs.plugin.apkbuilder.template.ApkBuilderTemplatePluginIds
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The APK Builder plugin client behind the [ApkBuilder] script facade. FlavorRegistrations of the app flavor registers it;
 * packaged apps do not include the client, so the facade throws there (docs/inrt-slim/ROADMAP.md P6.11, D38).
 * zh-CN: [ApkBuilder] 脚本门面背后的 APK Builder 插件客户端. 由 app 风味的 FlavorRegistrations 注册; 打包应用不包含该客户端,
 * 所以门面在那里抛出异常 (docs/inrt-slim/ROADMAP.md P6.11, D38).
 */
internal object RemoteApkBuildBackend : ApkBuilder.RemoteBuildBackend {

    override fun build(
        context: Context,
        projectConfig: ProjectConfig,
        outApkFile: File,
        cancelSignal: AtomicBoolean?,
        progressListener: ApkBuilder.RemoteBuildProgressListener,
    ): ApkBuilder.RemoteBuildOutcome {
        val outcome = RemoteApkBuildClient.buildBlocking(
            context = context,
            projectConfig = projectConfig,
            outApk = outApkFile,
            cancelSignal = cancelSignal,
            progressListener = { progress -> progressListener.onProgress(progress.title, progress.detail) },
            preferredPluginPackageName = ApkBuilderTemplatePluginIds.PACKAGE_NAME,
        )
        return ApkBuilder.RemoteBuildOutcome(
            status = outcome.status,
            isSuccess = outcome.isSuccess,
            isCancelled = outcome.status == ApkBuildResult.STATUS_CANCELLED,
            warnings = outcome.warnings,
            errors = outcome.errors,
            updatedProjectConfigJson = outcome.updatedProjectConfigJson,
        )
    }

    override fun mergeBuildInfoJson(projectConfig: ProjectConfig, updatedProjectConfigJson: String): String {
        return RemoteProjectConfigUpdater.mergeBuildInfoJson(projectConfig, updatedProjectConfigJson)
    }

}
