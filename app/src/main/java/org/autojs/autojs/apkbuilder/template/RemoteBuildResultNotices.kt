package org.autojs.autojs.apkbuilder.template

import android.content.Context
import android.os.Bundle
import android.util.Log
import org.autojs.autojs6.R
import org.autojs.plugin.apkbuilder.template.ApkBuildResultExtraKeys

/**
 * Lines of the build success dialog for what a successful remote build tells about its content (docs/inrt-slim/ROADMAP.md
 * D27): project locales the template does not provide were ignored (D14), and "Runtime DEX compilation" was selected
 * but the Runtime Kit has no dex-compiler add-on (D21). The template plugin (1.3.0 and later) reports both as fields of
 * the result extras ([ApkBuildResultExtraKeys]); the host shows its own translation from those fields and never reads
 * the English warnings, which are only logged. A result without the fields (an older plugin) shows nothing.
 *
 * zh-CN: 远程打包成功时, 按插件结果 extras 里的两个结构化字段 (D14 被忽略的保留语言列表, D21 运行时 DEX 编译附加件缺失标志)
 * 在打包成功对话框里显示宿主的译文 (D27); 不再匹配英文 warnings 的开头, warnings 只写日志. 字段缺失 (较早的插件) 时不显示.
 */
object RemoteBuildResultNotices {

    private const val TAG = "RemoteBuildResultNotices"

    /** At most this many ignored locales are listed; the plugin output is untrusted. */
    internal const val MAX_IGNORED_LOCALES = 64

    /** A BCP 47 tag as the build page writes it (letters, digits and hyphens, at most 35 characters). */
    private val languageTag = Regex("[A-Za-z0-9]{1,8}(-[A-Za-z0-9]{1,8}){0,4}")

    sealed interface Notice {
        data class IgnoredLocales(val tags: List<String>) : Notice
        data object DexCompilerAddonMissing : Notice
    }

    /** The notices of the result extras, the add-on first as the plugin meets it; missing fields give nothing. */
    fun parse(extras: Bundle?): List<Notice> {
        extras ?: return emptyList()
        return runCatching {
            of(
                ignoredLocales = extras.getStringArrayList(ApkBuildResultExtraKeys.IGNORED_LOCALES),
                dexCompilerAddonMissing = extras.getBoolean(ApkBuildResultExtraKeys.DEX_COMPILER_ADDON_MISSING, false),
            )
        }.onFailure {
            Log.w(TAG, "Unreadable content fields in the remote build result extras.", it)
        }.getOrDefault(emptyList())
    }

    /** Values of the two fields; tags that are blank, repeated or not language tags are left out. */
    internal fun of(ignoredLocales: List<String?>?, dexCompilerAddonMissing: Boolean): List<Notice> = buildList {
        if (dexCompilerAddonMissing) add(Notice.DexCompilerAddonMissing)
        ignoredLocales.orEmpty()
            .mapNotNull { tag -> tag?.trim()?.takeIf { languageTag.matches(it) } }
            .distinct()
            .take(MAX_IGNORED_LOCALES)
            .takeIf { it.isNotEmpty() }
            ?.let { add(Notice.IgnoredLocales(it)) }
    }

    fun notices(context: Context, extras: Bundle?): List<String> = parse(extras).map { notice ->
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
