plugins {
    id("org.autojs.build.versions")
    id("org.autojs.build.jvm-convention")
    id("com.android.library")
}

// Binder contract of the 3-Probe Debugger plugin (3-Probe roadmap P2.1, decisions T1 - T3). The release AAR is staged
// by the plugin repository as libs/debug-adapter-api.aar with a SHA-256 lock (decision T40).
//
// zh-CN: 3-Probe Debugger 插件的 Binder 契约 (3-Probe 路线图 P2.1, 决策 T1 - T3). 插件仓库把 release AAR 暂存为
// libs/debug-adapter-api.aar 并写入 SHA-256 锁文件 (决策 T40).

android {
    namespace = "org.autojs.plugin.debug.adapter.api"
    compileSdk = versions.sdkVersionCompile

    defaultConfig {
        minSdk = versions.sdkVersionMin
        // Exported Binder contracts remain consumable by plugins on the audited SDK 36 platform.
        aarMetadata { minCompileSdk = 36 }
        consumerProguardFiles("consumer-rules.pro")
    }

    lint {
        targetSdk = versions.sdkVersionTarget
        abortOnError = false
    }

    buildFeatures {
        aidl = true
        buildConfig = false
    }
}

dependencies {
    api(project(":plugin-api:common-plugin-api"))
    testImplementation("junit:junit:4.13.2")
}
