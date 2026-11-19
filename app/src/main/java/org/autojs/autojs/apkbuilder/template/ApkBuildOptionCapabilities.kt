package org.autojs.autojs.apkbuilder.template

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.autojs.plugin.apkbuilder.template.ApkBuilderTemplateCapabilityKeys
import org.autojs.plugin.apkbuilder.template.ApkBuilderTemplatePluginIds
import org.autojs.plugin.apkbuilder.template.ApkBuilderTemplateProtocol

/**
 * Which optional build page settings the installed APK Builder plugin understands (docs/inrt-slim/ROADMAP.md P1.5, P2.6,
 * P3.3; contract in the board notes `build-options-contract.md`). The page shows a setting, and writes its field, only
 * when the plugin advertises it; an older plugin would ignore the field and build the app as before.
 *
 * zh-CN: 已安装的 APK Builder 插件支持打包页的哪些可选设置 (docs/inrt-slim/ROADMAP.md P1.5, P2.6, P3.3; 契约见看板笔记
 * `build-options-contract.md`). 插件声明了该能力, 打包页才显示对应设置并写入字段; 旧插件会忽略字段, 按原样打包.
 */
data class ApkBuildOptionCapabilities(
    /** "Languages to keep" ([ApkBuilderTemplateCapabilityKeys.SUPPORTS_PROJECT_LOCALES]). zh-CN: "保留语言". */
    val projectLocales: Boolean,
    /** The two service declarations ([ApkBuilderTemplateCapabilityKeys.SUPPORTS_PROJECT_SERVICE_DECLARATIONS]). zh-CN: 两个服务声明. */
    val serviceDeclarations: Boolean,
    /** "Runtime DEX compilation" ([ApkBuilderTemplateCapabilityKeys.SUPPORTS_DEX_COMPILER_ADDON]). zh-CN: "运行时 DEX 编译". */
    val dexCompilerAddon: Boolean,
) {

    val any: Boolean
        get() = projectLocales || serviceDeclarations || dexCompilerAddon

    companion object {

        private const val TAG = "ApkBuildOptionCaps"

        @JvmField
        val NONE = ApkBuildOptionCapabilities(projectLocales = false, serviceDeclarations = false, dexCompilerAddon = false)

        /** Reads the three flags from a capability lookup; pure for the JVM tests. zh-CN: 从能力查询中读出三个标志; 纯函数, 供 JVM 测试. */
        @JvmStatic
        fun from(capability: (String) -> Any?) = ApkBuildOptionCapabilities(
            projectLocales = coerceBoolean(capability(ApkBuilderTemplateCapabilityKeys.SUPPORTS_PROJECT_LOCALES)),
            serviceDeclarations = coerceBoolean(capability(ApkBuilderTemplateCapabilityKeys.SUPPORTS_PROJECT_SERVICE_DECLARATIONS)),
            dexCompilerAddon = coerceBoolean(capability(ApkBuilderTemplateCapabilityKeys.SUPPORTS_DEX_COMPILER_ADDON)),
        )

        /**
         * The capabilities of the plugin the build would use ([ApkBuilderTemplatePluginHost.resolveRemoteBuilder]); [NONE]
         * when no usable plugin is installed. Binds the plugin, so call it off the main thread.
         * zh-CN: 打包将使用的插件的能力 ([ApkBuilderTemplatePluginHost.resolveRemoteBuilder]); 没有可用插件时为 [NONE].
         * 会绑定插件, 不要在主线程调用.
         */
        @JvmStatic
        fun resolveBlocking(context: Context): ApkBuildOptionCapabilities = runBlocking(Dispatchers.IO) {
            runCatching {
                val resolved = ApkBuilderTemplatePluginHost.resolveRemoteBuilder(
                    context.applicationContext,
                    ApkBuilderTemplateProtocol.REMOTE_BUILD_VERSION,
                    ApkBuilderTemplatePluginIds.PACKAGE_NAME,
                )
                val capabilities = resolved?.target?.pluginInfo?.capabilities
                if (capabilities == null) NONE else {
                    @Suppress("DEPRECATION")
                    from { key -> capabilities.get(key) }
                }
            }.onFailure {
                Log.w(TAG, "resolving the APK Builder plugin capabilities failed", it)
            }.getOrDefault(NONE)
        }

        /** Same reading as the plugin host's other boolean capabilities. zh-CN: 与插件宿主读取其他布尔能力的方式相同. */
        internal fun coerceBoolean(value: Any?): Boolean = when (value) {
            is Boolean -> value
            is String -> value.trim().lowercase() in setOf("true", "1", "yes", "on")
            is Number -> value.toInt() != 0
            else -> false
        }
    }
}
