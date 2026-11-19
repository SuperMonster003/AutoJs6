package org.autojs.plugin.apkbuilder.template

object ApkBuilderTemplateCapabilityKeys {
    const val BUILT_FOR_HOST_VERSION_NAME = "builtForHostVersionName"
    const val BUILT_FOR_HOST_VERSION_CODE = "builtForHostVersionCode"
    const val COMPATIBILITY_MIN_HOST_VERSION_CODE = "apkBuilderCompatibilityMinHostVersionCode"
    const val COMPATIBILITY_MAX_HOST_VERSION_CODE = "apkBuilderCompatibilityMaxHostVersionCode"
    const val ALLOW_PATCH_VERSION_MISMATCH = "apkBuilderAllowPatchVersionMismatch"
    const val PROTOCOL_VERSION = "apkBuilderTemplateProtocolVersion"
    const val TEMPLATE_KIND = "apkBuilderTemplateKind"
    const val TEMPLATE_SUPPORTED_ABIS = "apkBuilderTemplateSupportedAbis"
    const val TEMPLATE_PACKAGE_NAME = "apkBuilderTemplatePackageName"
    const val TEMPLATE_SHA256 = "apkBuilderTemplateSha256"
    const val RUNTIME_KIT_ID = "runtimeKitId"
    const val RUNTIME_API_LEVEL = "runtimeApiLevel"
    const val RUNTIME_API_HASH = "runtimeApiHash"
    const val SCRIPT_ENGINE_HASH = "scriptEngineHash"
    const val RESOURCES_CONTRACT_HASH = "resourcesContractHash"
    const val NATIVE_LIB_MANIFEST_HASH = "nativeLibManifestHash"
    const val SUPPORTS_TEMPLATE_APK = "supportsTemplateApk"
    const val SUPPORTS_REMOTE_BUILD = "supportsRemoteBuild"
    const val REMOTE_BUILD_PROTOCOL_VERSION = "apkBuilderRemoteBuildProtocolVersion"
    const val SUPPORTS_KEYSTORE_OPERATIONS = "supportsKeyStoreOperations"
    const val KEYSTORE_API_VERSION = "apkBuilderKeyStoreApiVersion"

    /**
     * The builder trims the languages not listed in `projectConfigJson.locales` (docs/inrt-slim/ROADMAP.md P3.2 / P3.3).
     * zh-CN: 构建器按 `projectConfigJson.locales` 裁掉未保留的语言 (docs/inrt-slim/ROADMAP.md P3.2 / P3.3).
     */
    const val SUPPORTS_PROJECT_LOCALES = "supportsProjectLocales"

    /**
     * The builder leaves out the accessibility service or the notification listener service when
     * `projectConfigJson.accessibilityService` / `notificationListenerService` is false (P1.5 / P1.6, D7).
     * zh-CN: `projectConfigJson.accessibilityService` / `notificationListenerService` 为 false 时, 构建器不声明对应的无障碍服务
     * 或通知监听服务 (P1.5 / P1.6, D7).
     */
    const val SUPPORTS_PROJECT_SERVICE_DECLARATIONS = "supportsProjectServiceDeclarations"

    /**
     * The Runtime Kit carries the DEX compiler add-on, merged when `projectConfigJson.libs` selects "Runtime DEX
     * Compilation" (P2.4 / P2.6, D3, S3).
     * zh-CN: Runtime Kit 带有 DEX 编译器附加件, `projectConfigJson.libs` 选中 "Runtime DEX Compilation" 时并入 (P2.4 / P2.6, D3, S3).
     */
    const val SUPPORTS_DEX_COMPILER_ADDON = "supportsDexCompilerAddon"
}
