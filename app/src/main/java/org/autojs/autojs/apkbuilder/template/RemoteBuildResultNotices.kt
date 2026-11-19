package org.autojs.autojs.apkbuilder.template

import android.content.Context
import org.autojs.autojs6.R

/**
 * Lines of the build success dialog for the content warnings of a successful remote build (docs/inrt-slim/ROADMAP.md
 * Q47 A). The template plugin reports them in English: project locales the template does not provide were ignored
 * (D14), and "Runtime DEX compilation" was selected but the Runtime Kit has no dex-compiler add-on (D21). The host
 * recognizes these two and shows its own translation; the other warnings (the lightweight builder line, the host
 * compatibility already confirmed before the build) are only logged.
 *
 * zh-CN: 远程打包成功时, 把插件返回的内容类提示 (D14 模板没有的保留语言被忽略, D21 勾选了运行时 DEX 编译但 Runtime Kit 没有
 * 附加件) 识别出来, 换成宿主的译文放进打包成功对话框; 其余 warnings (轻量构建器说明, 打包前已确认过的兼容提示) 只写日志.
 */
object RemoteBuildResultNotices {

    /** Kept equal to RemoteApkLightweightBuilder of the APK Builder Template plugin. */
    internal const val IGNORED_LOCALES_PREFIX = "Project locales not provided by the template were ignored: "

    /** Kept equal to RemoteApkLightweightBuilder of the APK Builder Template plugin. */
    internal const val DEX_COMPILER_ADDON_MISSING_PREFIX = "Runtime DEX Compilation is selected, but this Runtime Kit has no dex-compiler add-on"

    sealed interface Notice {
        data class IgnoredLocales(val tags: List<String>) : Notice
        data object DexCompilerAddonMissing : Notice
    }

    /** The recognized warnings in order, each once; the others are left out. */
    fun parse(warnings: List<String>): List<Notice> = warnings.mapNotNull { warning ->
        when {
            warning.startsWith(IGNORED_LOCALES_PREFIX) -> warning.removePrefix(IGNORED_LOCALES_PREFIX)
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .takeIf { it.isNotEmpty() }
                ?.let { Notice.IgnoredLocales(it) }
            warning.startsWith(DEX_COMPILER_ADDON_MISSING_PREFIX) -> Notice.DexCompilerAddonMissing
            else -> null
        }
    }.distinct()

    fun notices(context: Context, warnings: List<String>): List<String> = parse(warnings).map { notice ->
        when (notice) {
            is Notice.IgnoredLocales -> context.getString(
                R.string.warning_apk_build_locales_not_in_template,
                context.getString(R.string.text_apk_locales),
                notice.tags.joinToString(", "),
            )
            Notice.DexCompilerAddonMissing -> context.getString(
                R.string.warning_apk_build_runtime_dex_addon_missing,
                context.getString(R.string.text_runtime_dex_compilation),
            )
        }
    }
}
