plugins {
    id("org.autojs.build.versions")
    id("org.autojs.build.jvm-convention")
    id("com.android.library")
}

android {
    namespace = "org.autojs.plugin.xlsx.api"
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

    // Maven Central (MCP roadmap D58, 3-Tally Sheet roadmap P1.1), see ../maven-central.gradle.kts.
    publishing {
        singleVariant("release") {
            withSourcesJar()
            withJavadocJar()
        }
    }
}

extra["mavenArtifactId"] = "autojs6-xlsx-api"
extra["mavenName"] = "AutoJs6 Xlsx API"
extra["mavenDescription"] = "Contract of AutoJs6 spreadsheet plugins that read, write, fill, render, chart and view xlsx, xlsm, xls, ods, csv and tsv files for the xlsx script module."
extra["mavenVersion"] = "1.1.0"
apply(from = "../maven-central.gradle.kts")

// Published like plugin-tool-api: Java 17 bytecode and the Kotlin 2.2 language, API and standard library, so that
// plugins built with JDK 17 or Kotlin 2.1 and newer compile against the library; the host modules keep their targets.
android {
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    coreLibrariesVersion = "2.2.0"
    compilerOptions {
        languageVersion.set(org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_2)
        apiVersion.set(org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_2)
    }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
}

dependencies {
    api(project(":plugin-api:common-plugin-api"))
    testImplementation("junit:junit:4.13.2")
}
