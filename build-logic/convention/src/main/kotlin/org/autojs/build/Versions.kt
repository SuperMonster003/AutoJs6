package org.autojs.build

import org.autojs.build.Utils.getOrNull
import org.gradle.api.Action
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.execution.TaskExecutionGraph
import org.gradle.kotlin.dsl.extra
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.*
import kotlin.text.RegexOption.IGNORE_CASE

class Versions @JvmOverloads constructor(
    private val project: Project,
    filePath: String = "${project.rootDir}/version.properties",
) {
    private val gradle = project.gradle

    private val bp = BuildProperties.loadFrom(filePath)

    private val javaVersionCurrentInt = JavaVersion.current().majorVersion.toInt()
    private val javaVersionMinSupported: Int = bp.requireInt("JAVA_VERSION_MIN_SUPPORTED")
    private val javaVersionMaxSupported: Int = bp.requireInt("JAVA_VERSION_MAX_SUPPORTED")

    private val javaVersionInt: Int = System.getProperty("gradle.java.version.select").toInt()
    private val javaVersionInfoSuffix: String = System.getProperty("gradle.java.version.suffix", "")

    private val isBuildNumberAutoIncrementEnabled = booleanGradleProperty(BUILD_NUMBER_AUTO_INCREMENT_ENABLED_PROPERTY, false)
    private val isBuildTimeUpdateEnabled = booleanGradleProperty(BUILD_TIME_UPDATE_ENABLED_PROPERTY, false)
    private var wasBuildNumberAutoIncremented = false
    private val minBuildTimeGap = Utils.hours2Millis(0.75)

    private val isBuildGapEnough
        get() = Date().time - bp["BUILD_TIME"].toLong() > minBuildTimeGap

    val sdkVersionMin = bp.requireInt("MIN_SDK_VERSION")
    val sdkVersionCompile = bp.requireInt("COMPILE_SDK_VERSION")
    val sdkTargetOverride = project.providers.gradleProperty(SDK_TARGET_OVERRIDE_PROPERTY).orNull?.let { raw ->
        val supportedRange = sdkVersionMin..maxOf(sdkVersionCompile, 37)
        raw.trim().toIntOrNull()?.takeIf { it in supportedRange }
            ?: throw org.gradle.api.GradleException(
                "$SDK_TARGET_OVERRIDE_PROPERTY must be an integer in $supportedRange; was '$raw'",
            )
    }
    val sdkVersionTarget = sdkTargetOverride ?: bp.requireInt("TARGET_SDK_VERSION")
    val sdkVersionTargetInrt = sdkTargetOverride ?: bp.requireInt("TARGET_SDK_VERSION_INRT")
    val appVersionName = bp.requireString("VERSION_NAME")
    private val appVersionBuild = bp.requireInt("VERSION_BUILD").also {
        // Released hosts read only VERSION_BUILD from the remote version.properties when checking for updates.
        // zh-CN: 已发布的宿主检查更新时只读取远端 version.properties 的 VERSION_BUILD.
        check(bp.getIntOrNull("VERSION_CODE_OFFSET") == null) {
            "VERSION_CODE_OFFSET is not supported: VERSION_BUILD must hold the whole versionCode for update checks"
        }
    }
    val appVersionCode = appVersionBuild
    val vscodeExtRequiredVersion = bp.requireString("VSCODE_EXT_REQUIRED_VERSION")

    val javaVersion: JavaVersion
        get() = JavaVersion.toVersion(javaVersionInt)

    val javaVersionString: String
        get() = javaVersion.toString()

    operator fun get(propertyName: String) = bp[propertyName]

    operator fun get(propertyInfo: List<String>) = bp[propertyInfo]

    fun showInfo() {
        val title = "Version information for ${project.rootProject.name} app library"

        val infoVerName = "Version name: $appVersionName"
        val infoVerCode = "Version code: ${if (wasBuildNumberAutoIncremented) "${appVersionCode + 1} [auto-incremented]" else appVersionCode}"
        val infoVerSdk = "SDK versions: min [$sdkVersionMin] / target [$sdkVersionTarget] / compile [$sdkVersionCompile]"
        val infoVerJdk = "JDK versions: min [$javaVersionMinSupported] / select [$javaVersionInt] / current [$javaVersionCurrentInt] / max [$javaVersionMaxSupported]"
        val infoVerJava = "Java version: $javaVersion${
            when {
                gradle.extra.getOrNull<Boolean>("isHideConsoleInfoHintSuffix") == true -> ""
                else -> javaVersionInfoSuffix
            }
        }"

        val maxLength = arrayOf(title, infoVerName, infoVerCode, infoVerSdk, infoVerJdk, infoVerJava).maxOf { it.length }

        arrayOf(
            "=".repeat(maxLength),
            title,
            "-".repeat(maxLength),
            infoVerName,
            infoVerCode,
            infoVerSdk,
            infoVerJdk,
            infoVerJava,
            "=".repeat(maxLength),
            "",
        ).forEach { println(it) }
        sdkTargetOverride?.let {
            project.logger.warn(
                "SDK target override: app / inrt -> $it (debug verification only; release and distribution tasks are rejected)",
            )
        }
    }

    fun handleIfNeeded(project: Project, flavorName: String, targetBuildType: List<String>) {
        project.gradle.taskGraph.whenReady(object : Action<TaskExecutionGraph> {
            override fun execute(taskGraph: TaskExecutionGraph) {
                for (buildType in targetBuildType) {
                    if (taskGraph.hasTask(Utils.getAssembleFullTaskName(project.name, flavorName, buildType))) {
                        return appendToTask(project, flavorName, buildType)
                    }
                }
                return showInfo()
            }
        })
    }

    private fun appendToTask(project: Project, flavorName: String, buildType: String) {
        project.tasks.getByName(Utils.getAssembleTaskName(flavorName, buildType)).doLast {
            updateProperties()
            println()
            showInfo()
        }
    }

    private fun updateProperties() {
        if (!isBuildNumberAutoIncrementEnabled && !isBuildTimeUpdateEnabled) {
            return
        }

        val propsPath = bp.path
        val props = Properties().apply {
            FileInputStream(propsPath).use { load(it) }
        }

        var hasChanged = false

        if (isBuildNumberAutoIncrementEnabled && isBuildGapEnough) {
            val isBuildAppRelease = gradle.startParameter.taskNames.any {
                it.contains(Regex("^(:?app:)?assemble(app|inrt)release", IGNORE_CASE))
            }
            if (!isBuildAppRelease) {
                props["VERSION_BUILD"] = "${appVersionBuild + 1}"
                wasBuildNumberAutoIncremented = true
                hasChanged = true
            }
        }
        if (isBuildTimeUpdateEnabled) {
            props["BUILD_TIME"] = "${Date().time}"
            hasChanged = true
        }

        if (!hasChanged) {
            return
        }

        FileOutputStream(propsPath).use { out ->
            props.store(out, null)
        }
    }

    private fun booleanGradleProperty(propertyName: String, defaultValue: Boolean): Boolean {
        val value = project.findProperty(propertyName)?.toString()
            ?: System.getProperty(propertyName)
            ?: return defaultValue

        return when (value.trim().lowercase(Locale.ROOT)) {
            "true", "1", "yes", "y", "on" -> true
            "false", "0", "no", "n", "off" -> false
            else -> defaultValue
        }
    }

    companion object {
        const val SDK_TARGET_OVERRIDE_PROPERTY = "autojs.sdk.target.override"
        private const val BUILD_NUMBER_AUTO_INCREMENT_ENABLED_PROPERTY = "autojs.gradle.build.number.auto.increment.enabled"
        private const val BUILD_TIME_UPDATE_ENABLED_PROPERTY = "autojs.gradle.build.time.update.enabled"
    }

}
