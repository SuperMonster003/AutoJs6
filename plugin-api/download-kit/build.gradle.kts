plugins {
    id("org.autojs.build.versions")
    id("org.autojs.build.jvm-convention")
    id("com.android.library")
}

// Shared download kit (plugin-center roadmap phase 2, D22 / D26 / T18 - T20, T31): the verified file store with resumed,
// retried and merged downloads from one or more mirrors, taken out of Plugin Center (`core/plugin/center/download/`).
// The host app and the official plugins Ace Editor, 3-Macaw Speech and 3-Stone AI consume the same code; the plugins
// stage the release AAR (`:plugin-api:download-kit:assembleRelease`) under `libs/` with a SHA-256 lock. Only for
// official plugins: not published to Maven Central, no compatibility promise (D26). No Android framework class in the
// sources, no resources; `org.json` comes from the platform. See docs/plugin-center/download-kit.md.
// zh-CN: 共用下载库 (plugin-center 路线图第二期, D22 / D26 / T18 - T20, T31): 从插件中心抽出的已校验文件仓库, 支持从一个或多个镜像续传,
// 重试与合并下载. 宿主与官方插件 Ace Editor, 3-Macaw Speech, 3-Stone AI 共用同一份代码; 插件把 release AAR 放进 `libs/` 并以 SHA-256 锁定.
// 只给官方插件用: 不发布到 Maven Central, 不背兼容承诺 (D26). 源码不用 Android 框架类, 没有资源; `org.json` 由平台提供.
android {
    namespace = "org.autojs.plugin.downloadkit"
    compileSdk = versions.sdkVersionCompile

    defaultConfig {
        minSdk = versions.sdkVersionMin
        // Consumable by plugins on the audited SDK 36 platform, like the other shared plugin-api modules.
        aarMetadata { minCompileSdk = 36 }
    }

    lint {
        targetSdk = versions.sdkVersionTarget
        abortOnError = false
    }

    buildFeatures {
        buildConfig = false
    }
}

dependencies {
    // Consumers of the raw AAR declare kotlinx-coroutines themselves (1.9.0 or newer; T31).
    // zh-CN: 直接使用 AAR 的插件需自行声明 kotlinx-coroutines (1.9.0 或更新; T31).
    api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
    testImplementation(libs.junit)
    // A real org.json for JVM tests (android.jar only has stubs). zh-CN: JVM 测试用的真实 org.json (android.jar 中只有桩).
    testImplementation(libs.org.json)
}
