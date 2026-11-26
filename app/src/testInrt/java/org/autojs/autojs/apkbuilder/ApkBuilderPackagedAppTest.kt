package org.autojs.autojs.apkbuilder

import android.content.Context
import android.content.ContextWrapper
import org.autojs.autojs.core.plugin.allocate
import org.autojs.autojs.project.ProjectConfig
import org.autojs.autojs.runtime.exception.PackagedAppFeature
import org.autojs.autojs.runtime.exception.PackagedAppUnavailableException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The ApkBuilder script facade in the packaged app template (docs/inrt-slim/ROADMAP.md P6.11, D38): the template does not
 * include the APK Builder plugin client, so every build step throws the "only available in AutoJs6" error of
 * [PackagedAppFeature.APK_BUILDER] before it touches the context, while creating and configuring a builder and finishing
 * it still work, so scripts can catch the error.
 *
 * zh-CN: 打包应用模板中的 ApkBuilder 脚本门面 (docs/inrt-slim/ROADMAP.md P6.11, D38): 模板不包含 APK Builder 插件客户端, 所以每个构建步骤在
 * 用到 context 之前抛出 [PackagedAppFeature.APK_BUILDER] 的 "只在 AutoJs6 中可用" 错误; 创建, 设置与结束构建器仍然可用, 脚本可以捕获该错误.
 */
@Suppress("DEPRECATION")
class ApkBuilderPackagedAppTest {

    private val context: Context = ContextWrapper(null)

    private fun builder() = ApkBuilder(null, File("build/tmp/apk-builder-packaged/out.apk"), "build/tmp/apk-builder-packaged")
        .setCancelSignal(AtomicBoolean(false))

    private fun assertUnavailable(step: (ApkBuilder) -> Unit) {
        val error = assertThrows(PackagedAppUnavailableException::class.java) { step(builder()) }
        assertEquals(PackagedAppFeature.APK_BUILDER, error.feature)
    }

    @Test
    fun everyBuildStepThrowsTheUnavailableError() {
        assertUnavailable { it.prepare(context) }
        // ProjectConfig() needs the application context; the step throws before it reads the config.
        assertUnavailable { it.withConfig(context, allocate(ProjectConfig::class.java)) }
        assertUnavailable { it.build(context) }
        assertUnavailable { it.sign(context) }
        assertUnavailable { it.commitProjectConfigIfNeeded(context) }
        assertUnavailable { it.cleanWorkspace(context) }
    }

    @Test
    fun creatingConfiguringAndFinishingABuilderDoNotThrow() {
        val builder = builder()
        assertSame(builder, builder.setProgressCallback(null))
        assertSame(builder, builder.finish())
    }

}
