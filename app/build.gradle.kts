@file:Suppress("SpellCheckingInspection", "AvoidApplyPluginMethod")

import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.FilterConfiguration
import org.autojs.build.alignment.ElfLoadAlignment
import org.autojs.build.alignment.VerifyNativePageAlignment
import org.gradle.kotlin.dsl.support.uppercaseFirstChar
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

plugins {
    id("org.autojs.build.utils")
    id("org.autojs.build.versions")
    id("org.autojs.build.signs")
    id("org.autojs.build.jvm-convention")
    id("com.android.application")
    id("io.github.supermonster003.autojs6-native-alignment")
    id("com.google.devtools.ksp")
    id("idea")
}

val globalApplicationId = "org.autojs.autojs6"

// The FileProvider authority of each build goes into the manifest placeholder "authorities" and into this
// BuildConfig field from the same value, so AppFileProvider builds Uris for the provider the app declares.
val buildConfigFieldNameFileProviderAuthority = "FILE_PROVIDER_AUTHORITY"

apply(from = "compose-shared-classpath.gradle.kts")
if (providers.gradleProperty("composeUiSpike").orNull == "true") {
    android.buildTypes.named("debug") {
        val authorities = "org.autojs.autojs6.compose.spike.fileprovider"
        applicationIdSuffix = ".compose.spike"
        manifestPlaceholders["authorities"] = authorities
        // AppFileProvider.AUTHORITY reads this field; a build type field overrides the flavor's one.
        buildConfigField("String", buildConfigFieldNameFileProviderAuthority, "\"$authorities\"")
        manifestPlaceholders["appName"] = "Compose spike host"
    }
}

val flavorDimension = "channel"
val flavorNameApp = "app"
val flavorNameInrt = "inrt"
val buildTypeDebug = "debug"
val buildTypeRelease = "release"
val sdkLintVerification = providers.gradleProperty("autojs.sdk.lint.verify")
    .map { value ->
        value.trim().toBooleanStrictOrNull()
            ?: throw GradleException("autojs.sdk.lint.verify must be true or false; was '$value'")
    }
    .orElse(false)
    .get()
val isInrtAssembleTaskRequested = gradle.startParameter.taskNames.any { taskName ->
    taskName.substringAfterLast(':').startsWith("assemble${flavorNameInrt.uppercaseFirstChar()}", ignoreCase = true)
}
val nodeInspectorReleaseAndroidTest = providers.gradleProperty("nodeInspectorReleaseAndroidTest")
    .map(String::toBoolean).orElse(false)
val yoloR6ReleaseAndroidTestProperty = "yoloR6ReleaseAndroidTest"
val yoloR6ReleaseAndroidTest = providers.gradleProperty(yoloR6ReleaseAndroidTestProperty)
    .map { value ->
        when (val normalized = value.trim().lowercase()) {
            "true", "1", "yes", "on" -> true
            "false", "0", "no", "off" -> false
            else -> throw GradleException(
                "$yoloR6ReleaseAndroidTestProperty must be one of true/false, 1/0, yes/no, or on/off; was '$normalized'",
            )
        }
    }
    .orElse(false)
val buildConfigFieldNameIsInrt = "is${flavorNameInrt.uppercaseFirstChar()}"
val buildTypeNames = listOf(buildTypeDebug, buildTypeRelease)
val releaseFlavorNames = listOf(flavorNameApp, flavorNameInrt)
val supportedResourceLocales = setOf(
    "ar",
    "en",
    "es",
    "fr",
    "ja",
    "ko",
    "ru",
    "zh",
    "zh-rHK",
    "zh-rTW",
)
val apkFileExtension = utils.FILE_EXTENSION_APK
val apkBuilderBuiltInTemplateAsset = "template.apk"
val apkBuilderTemplateDistributionTaskName = "assembleApkBuilderTemplateDistribution"
val imageQuantNativeLibraryFileName = "libpngquant_bridge.so"
val openCvNativeLibraryFileName = "libopencv_java4.so"
val openCvJavaApiAar = rootDir.resolve("libs/org-opencv-java-4_8_0/opencv-java-4.8.0.aar")
val apkBuilderIncludeBuiltInTemplateProperty = "autojs.apkBuilder.includeBuiltInTemplate"
val apkBuilderTemplateDistributionRequested = providers.provider {
    gradle.startParameter.taskNames.any { taskName ->
        taskName.substringAfterLast(':').equals(apkBuilderTemplateDistributionTaskName, ignoreCase = true)
    }
}
val apkBuilderIncludeBuiltInTemplateByProperty = providers.gradleProperty(apkBuilderIncludeBuiltInTemplateProperty)
    .map { value ->
        value.trim().lowercase().let { it !in setOf("false", "0", "no", "off") }
    }
    .orElse(false)
val apkBuilderIncludeBuiltInTemplate = providers.provider {
    if (apkBuilderTemplateDistributionRequested.get()) {
        false
    } else {
        apkBuilderIncludeBuiltInTemplateByProperty.get()
    }
}
// LeakCanary is included in debug builds by default (docs/memory/ROADMAP.md D5 / T5); release builds never include it.
// zh-CN: debug 构建默认包含 LeakCanary (docs/memory/ROADMAP.md D5 / T5); release 构建从不包含.
val leakCanaryEnabled = providers.gradleProperty("autojs.leakcanary.enabled").orElse("true").get()
    .trim()
    .let { it.equals("true", ignoreCase = true) || it.equals("yes", ignoreCase = true) || it == "1" }
val jvmSourceExperimentalEnabled = providers.gradleProperty("autojs.jvmSource.experimental")
    .map { value -> value.trim().lowercase() in setOf("true", "1", "yes", "on") }
    .orElse(false)

fun verifyOpenCvPluginSeparation(
    apkDirectory: File,
    javaApiAar: File,
    nativeLibraryFileName: String,
) {
    if (!javaApiAar.isFile) {
        throw GradleException("OpenCV Java API AAR is missing: ${javaApiAar.path}")
    }
    ZipFile(javaApiAar).use { aar ->
        val nativeEntries = aar.entries().asSequence()
            .filterNot { it.isDirectory }
            .map { it.name }
            .filter { it.startsWith("jni/") || it.endsWith("/$nativeLibraryFileName") }
            .toList()
        if (nativeEntries.isNotEmpty()) {
            throw GradleException("OpenCV Java API AAR unexpectedly contains native payloads: $nativeEntries")
        }
    }

    val apkFiles = apkDirectory.walkTopDown()
        .filter { it.isFile && it.extension.equals("apk", ignoreCase = true) }
        .toList()
    if (apkFiles.isEmpty()) {
        throw GradleException("No host APKs were found below ${apkDirectory.path}")
    }
    val violations = linkedMapOf<String, List<String>>()
    apkFiles.forEach { apk ->
        ZipFile(apk).use { zip ->
            val entries = zip.entries().asSequence()
                .filterNot { it.isDirectory }
                .map { it.name }
                .filter { it.substringAfterLast('/') == nativeLibraryFileName }
                .toList()
            if (entries.isNotEmpty()) {
                violations[apk.name] = entries
            }
        }
    }
    if (violations.isNotEmpty()) {
        throw GradleException("AutoJs6 host APKs still package OpenCV JNI: $violations")
    }
    println("Verified ${apkFiles.size} AutoJs6 host APK(s) without $nativeLibraryFileName")
}

fun verifyImageQuantPluginSeparation(
    apkDirectory: File,
    nativeLibraryFileName: String,
) {
    val bundledLibPngPattern = Regex("libpng(?:16d?)?\\.so(?:\\..+)?")
    val apkFiles = apkDirectory.walkTopDown()
        .filter { it.isFile && it.extension.equals("apk", ignoreCase = true) }
        .toList()
    if (apkFiles.isEmpty()) {
        throw GradleException("No host APKs were found below ${apkDirectory.path}")
    }
    val violations = linkedMapOf<String, List<String>>()
    apkFiles.forEach { apk ->
        ZipFile(apk).use { zip ->
            val entries = zip.entries().asSequence()
                .filterNot { it.isDirectory }
                .map { it.name }
                .filter { entryName ->
                    val fileName = entryName.substringAfterLast('/')
                    fileName == nativeLibraryFileName || bundledLibPngPattern.matches(fileName)
                }
                .toList()
            if (entries.isNotEmpty()) {
                violations[apk.name] = entries
            }
        }
    }
    if (violations.isNotEmpty()) {
        throw GradleException("AutoJs6 host APKs still package Image Quantization JNI or private libpng payloads: $violations")
    }
    println("Verified ${apkFiles.size} AutoJs6 host APK(s) without Image Quantization native payloads")
}

fun verifyOfflineDocsPluginSeparation(apkDirectory: File) {
    val apkFiles = apkDirectory.walkTopDown()
        .filter { it.isFile && it.extension.equals("apk", ignoreCase = true) }
        .toList()
    if (apkFiles.isEmpty()) {
        throw GradleException("No host APKs were found below ${apkDirectory.path}")
    }
    val violations = linkedMapOf<String, List<String>>()
    apkFiles.forEach { apk ->
        ZipFile(apk).use { zip ->
            val entries = zip.entries().asSequence()
                .filterNot { it.isDirectory }
                .map { it.name }
                .filter { it == "assets/docs" || it.startsWith("assets/docs/") }
                .toList()
            if (entries.isNotEmpty()) {
                violations[apk.name] = entries
            }
        }
    }
    if (violations.isNotEmpty()) {
        throw GradleException("AutoJs6 host APKs still package Offline Docs assets: $violations")
    }
    println("Verified ${apkFiles.size} AutoJs6 host APK(s) without assets/docs")
}

val resourcePickFirstPatterns = listOf(
    "META-INF/DEPENDENCIES",
    "META-INF/LICENSE",
    "META-INF/LICENSE.*",
    "META-INF/LICENSE-notice.*",
    "META-INF/license.*",
    "META-INF/NOTICE",
    "META-INF/NOTICE.*",
    "META-INF/notice.*",
    "META-INF/ASL2.0",
    "META-INF/*.kotlin_module",
    "lib/x86/libc++_shared.so",
    "lib/x86_64/libc++_shared.so",
    "lib/armeabi-v7a/libc++_shared.so",
    "lib/arm64-v8a/libc++_shared.so",
    "lib/armeabi/libc++_shared.so",
)

val resourceExcludePatterns = listOf(
    "com/**/*",
    "frameworks/**/*",
    // prism4j-bundler ships its Prism_*.java language templates and GrammarLocator template as resources;
    // nothing reads them at runtime. Patterns are java.nio glob patterns: "languages/**/*" would only match
    // entries nested at least two levels deep, so the single-level form is used.
    // zh-CN: prism4j-bundler 把 Prism_*.java 语言模板与 GrammarLocator 模板打包为资源, 运行时无消费者.
    // 模式是 java.nio glob: "languages/**/*" 只匹配至少两层深的条目, 因此使用单层形式.
    "languages/*",
    "GrammarLocator.template.java",
    // kotlinx-coroutines debug probes.
    // zh-CN: kotlinx-coroutines 调试探针.
    "DebugProbesKt.bin",
    // Script module metadata generated by ksp-script-modules-processor for the d.ts / documentation tools; not read at runtime.
    // zh-CN: ksp-script-modules-processor 为 d.ts / 文档工具生成的脚本模块元数据, 运行时不读取.
    "autojs6/script-modules.json",
)

// Only the zh-Hans and en release histories ship inside the APK (size roadmap P6.5, D14); the other
// languages are fetched online and cached, with the en asset as the offline fallback (see
// ReleaseHistoryRepository.readLocalSampleCandidates). doc/CHANGELOG.md duplicates zh-Hans and is not read.
// The generator and the repository files are unchanged; the pruning happens at asset merge time.
// zh-CN: APK 只内置 zh-Hans 与 en 两份版本历史 (体积 roadmap P6.5, D14); 其余语言在线获取并缓存, 离线以 en 资产回退
// (见 ReleaseHistoryRepository.readLocalSampleCandidates). doc/CHANGELOG.md 与 zh-Hans 内容相同且无代码读取.
// 生成脚本与仓库文件不变, 剪除发生在资产合并期.
val bundledChangelogLanguageTags = listOf("zh-Hans", "en")
val prunedChangelogAssets = listOf("ar", "es", "fr", "ja", "ko", "ru", "zh-Hans", "zh-Hant-HK", "zh-Hant-TW", "en")
    .filterNot { it in bundledChangelogLanguageTags }
    .map { "doc/CHANGELOG-$it.md" } + "doc/CHANGELOG.md"

val appMergedAssetPruneIncludes = listOf(
    "declarations/**/*",
    "default_key_store.bks",
    "docs/**/*",
    "sample/declarations/**/*",
) + prunedChangelogAssets

val inrtMergedAssetPruneIncludes = listOf(
    "default_key_store.bks",
    "doc/**/*",
    "docs/**/*",
    "editor/**/*",
    "fonts/**/*",
    "indices/**/*",
    "js-beautify/**/*",
    "mlkit-google-ocr-models/**/*",
    "models/**/*",
    "project/**/*",
    "sample/**/*",
    "stored-locales/**/*",
    "autojs.keystore",
)

private fun String.asGradleTaskNamePart(): String =
    replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

private fun Any.reflectedNoArgMethod(name: String): Any? =
    javaClass.methods.firstOrNull { it.name == name && it.parameterTypes.isEmpty() }?.invoke(this)

private fun Any.reflectedOutputDir(): File? =
    when (val dir = reflectedNoArgMethod("getOutputDir")) {
        is File -> dir
        is Directory -> dir.asFile
        else -> null
    }

@Suppress("UNCHECKED_CAST")
private fun Any.reflectedOutputFileNameProperty(): Property<String>? =
    reflectedNoArgMethod("getOutputFileName") as? Property<String>

private data class RuntimeKitDigestEntry(
    val path: String,
    val sizeBytes: Long,
    val sha256: String,
    val minLoadAlign: Long? = null,
)

private fun normalizeRuntimeKitVersion(value: String): String =
    value.replace("\\s+".toRegex(), "-").lowercase()

private fun String.toJsonLiteral(): String = buildString {
    append('"')
    this@toJsonLiteral.forEach { ch ->
        when (ch) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\b' -> append("\\b")
            '\u000C' -> append("\\f")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> {
                if (ch.code < 0x20) {
                    append("\\u%04x".format(ch.code))
                } else {
                    append(ch)
                }
            }
        }
    }
    append('"')
}

private fun File.sha256String(bufferSize: Int = 256 * 1024): String {
    val digest = MessageDigest.getInstance("SHA-256")
    inputStream().use { input ->
        val buffer = ByteArray(bufferSize)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

private fun zipEntrySha256(zipFile: ZipFile, entry: ZipEntry): String {
    val digest = MessageDigest.getInstance("SHA-256")
    zipFile.getInputStream(entry).use { input ->
        val buffer = ByteArray(256 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

private fun collectSourceDigestEntries(rootDir: File, relativePaths: List<String>): List<RuntimeKitDigestEntry> {
    return relativePaths
        .flatMap { relativePath ->
            val source = rootDir.resolve(relativePath)
            when {
                source.isFile -> listOf(source)
                source.isDirectory -> source.walkTopDown().filter { it.isFile }.toList()
                else -> emptyList()
            }
        }
        .filterNot { it.name.endsWith(".apk", ignoreCase = true) }
        .map { file ->
            RuntimeKitDigestEntry(
                path = file.relativeTo(rootDir).invariantSeparatorsPath,
                sizeBytes = file.length(),
                sha256 = file.sha256String(),
            )
        }
        .sortedBy { it.path }
}

private fun collectZipDigestEntries(apkFile: File, accept: (String) -> Boolean): List<RuntimeKitDigestEntry> {
    return ZipFile(apkFile).use { zip ->
        zip.entries().asSequence()
            .filterNot { it.isDirectory }
            .filter { accept(it.name) }
            .map { entry ->
                RuntimeKitDigestEntry(
                    path = entry.name,
                    sizeBytes = entry.size,
                    sha256 = zipEntrySha256(zip, entry),
                    minLoadAlign = if (entry.name.startsWith("lib/") && entry.name.endsWith(".so")) {
                        zip.getInputStream(entry).use { ElfLoadAlignment.parse(it.readNBytes(ElfLoadAlignment.PREFIX_SIZE)).minLoadAlign }
                    } else null,
                )
            }
            .sortedBy { it.path }
            .toList()
    }
}

private fun combinedDigest(entries: List<RuntimeKitDigestEntry>): String {
    val digest = MessageDigest.getInstance("SHA-256")
    entries.forEach { entry ->
        digest.update(entry.path.toByteArray(Charsets.UTF_8))
        digest.update(0.toByte())
        digest.update(entry.sizeBytes.toString().toByteArray(Charsets.UTF_8))
        digest.update(0.toByte())
        digest.update(entry.sha256.toByteArray(Charsets.UTF_8))
        digest.update('\n'.code.toByte())
    }
    return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

private fun writeDigestManifestJson(
    output: File,
    kind: String,
    entries: List<RuntimeKitDigestEntry>,
) {
    output.writeText(
        buildString {
            appendLine("{")
            appendLine("  \"schemaVersion\": 1,")
            appendLine("  \"kind\": ${kind.toJsonLiteral()},")
            appendLine("  \"hash\": ${combinedDigest(entries).toJsonLiteral()},")
            appendLine("  \"entries\": [")
            entries.forEachIndexed { index, entry ->
                append("    {")
                append("\"path\": ${entry.path.toJsonLiteral()}, ")
                append("\"sizeBytes\": ${entry.sizeBytes}, ")
                append("\"sha256\": ${entry.sha256.toJsonLiteral()}")
                entry.minLoadAlign?.let { append(", \"minLoadAlign\": $it") }
                append("}")
                if (index != entries.lastIndex) append(",")
                appendLine()
            }
            appendLine("  ]")
            appendLine("}")
        },
        Charsets.UTF_8,
    )
}

private fun writePublicApiText(output: File, entries: List<RuntimeKitDigestEntry>) {
    output.writeText(
        buildString {
            appendLine("AutoJs6 Runtime Kit public API manifest")
            appendLine("schemaVersion=1")
            appendLine("hash=${combinedDigest(entries)}")
            appendLine()
            entries.forEach { entry ->
                appendLine("${entry.sha256}  ${entry.sizeBytes}  ${entry.path}")
            }
        },
        Charsets.UTF_8,
    )
}

/**
 * Class and member names of a DEX file, read from its header tables: the defined classes (type descriptors), and the
 * names of the methods and fields it defines or references, keyed by the type descriptor of their class.
 * zh-CN: 从 DEX 头部各表读出的类与成员名: 定义的类 (类型描述符), 以及定义或引用的方法与字段名 (按所属类的描述符分组).
 */
private class DexNames(val classes: Set<String>, val members: Map<String, Set<String>>, val superclasses: Map<String, String>)

private fun readDexNames(dex: ByteArray): DexNames {
    val buffer = ByteBuffer.wrap(dex).order(ByteOrder.LITTLE_ENDIAN)
    require(dex.size > 0x70 && String(dex, 0, 4, Charsets.US_ASCII) == "dex\n") { "Not a DEX file" }
    fun stringAt(index: Int): String {
        var offset = buffer.getInt(buffer.getInt(0x3C) + index * 4)
        while (dex[offset].toInt() and 0x80 != 0) offset++ // uleb128 utf16 size
        offset++
        var end = offset
        while (dex[end].toInt() != 0) end++
        return String(dex, offset, end - offset, Charsets.UTF_8)
    }
    val typeIdsOffset = buffer.getInt(0x44)
    fun typeAt(index: Int) = stringAt(buffer.getInt(typeIdsOffset + index * 4))
    // class_def_item: class_idx (u4), access_flags (u4), superclass_idx (u4, NO_INDEX = -1), ...
    val superclasses = LinkedHashMap<String, String>()
    val classes = (0 until buffer.getInt(0x60)).mapTo(LinkedHashSet()) { index ->
        val item = buffer.getInt(0x64) + index * 32
        typeAt(buffer.getInt(item)).also { name ->
            buffer.getInt(item + 8).takeIf { it != -1 }?.let { superclasses[name] = typeAt(it) }
        }
    }
    val members = HashMap<String, MutableSet<String>>()
    // field_id_item and method_id_item: class_idx (u2), type_idx / proto_idx (u2), name_idx (u4).
    listOf(0x50 to 0x54, 0x58 to 0x5C).forEach { (sizeAt, offsetAt) ->
        val tableOffset = buffer.getInt(offsetAt)
        repeat(buffer.getInt(sizeAt)) { index ->
            val item = tableOffset + index * 8
            val owner = typeAt(buffer.getShort(item).toInt() and 0xFFFF)
            members.getOrPut(owner, ::HashSet) += stringAt(buffer.getInt(item + 4))
        }
    }
    return DexNames(classes, members, superclasses)
}

private fun readApkDexNames(apk: File): List<DexNames> = ZipFile(apk).use { zip ->
    zip.entries().asSequence()
        .filter { !it.isDirectory && it.name.matches(Regex("classes\\d*\\.dex")) }
        .map { entry -> zip.getInputStream(entry).use { readDexNames(it.readBytes()) } }
        .toList()
}

/**
 * The classes and member names a desugared library keep rule file (D8 `--desugared-lib-pg-conf-output`) asks for:
 * `-keep class a.B { members }`, with `{ *; }` and a missing body meaning "the class only".
 * zh-CN: 脱糖库 keep 规则 (D8 `--desugared-lib-pg-conf-output`) 要求的类与成员名; `{ *; }` 与没有成员体只要求类.
 */
private fun readDesugaredLibraryKeepRules(rules: String): Map<String, Set<String>> {
    val result = LinkedHashMap<String, MutableSet<String>>()
    var current: MutableSet<String>? = null
    rules.lineSequence().map(String::trim).filter(String::isNotEmpty).forEach { line ->
        val header = Regex("^-keep(?:,\\S+)? class (\\S+)(.*)$").find(line)
        when {
            header != null -> {
                val descriptor = "L" + header.groupValues[1].replace('.', '/') + ";"
                val members = result.getOrPut(descriptor, ::LinkedHashSet)
                current = if (header.groupValues[2].trim() == "{") members else null
            }
            line == "}" -> current = null
            current != null -> Regex("([\\w$<>-]+)\\s*(?:\\(|;)").find(line)?.let { current!! += it.groupValues[1] }
        }
    }
    return result
}

idea {
    module {
        excludeDirs.addAll(
            listOf(
                file("$rootDir/app/src/main/assets-app/js-beautify/"),
            )
        )
    }
}

if (apkBuilderIncludeBuiltInTemplate.get()) {
    utils.registerTemplateApkCopy(project)
}

ksp {
    // Room schema snapshots (every Room database has exportSchema = true) for migration regression tests and RoomDowngrade.
    // zh-CN: Room schema 快照 (各 Room 库均已开启 exportSchema), 用于迁移回归测试与 RoomDowngrade.
    arg("room.schemaLocation", "$projectDir/schemas")
    // Source locations in the generated autojs6/script-modules.json are written relative to the repository root.
    // zh-CN: 生成的 autojs6/script-modules.json 中的源码位置相对于仓库根目录.
    arg("scriptModules.projectDir", rootDir.path)
}

// Packages the committed snapshots as assets "db-schemas/<database class>/<version>.json". RoomDowngrade rebuilds the
// tables of a file written by a newer build from the snapshot of the code version (docs/db-downgrade/ROADMAP.md T3).
// zh-CN: 把已提交的快照打包为 assets "db-schemas/<数据库类全名>/<版本>.json". RoomDowngrade 按代码版本的快照重建较新构建写过的库 (docs/db-downgrade/ROADMAP.md T3).
abstract class PackageRoomSchemasTask : DefaultTask() {

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val schemaDirectory: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun copySchemas() {
        val target = outputDirectory.get().asFile.resolve("db-schemas")
        target.deleteRecursively()
        schemaDirectory.get().asFile.copyRecursively(target)
    }
}

androidComponents {
    onVariants { variant ->
        val packageRoomSchemas = tasks.register<PackageRoomSchemasTask>("package${variant.name.asGradleTaskNamePart()}RoomSchemaAssets") {
            schemaDirectory.set(layout.projectDirectory.dir("schemas"))
            // KSP writes the snapshot of a new version into the same directory.
            // zh-CN: KSP 把新版本的快照写进同一目录.
            mustRunAfter(tasks.matching { it.name == "ksp${variant.name.asGradleTaskNamePart()}Kotlin" })
        }
        variant.sources.assets?.addGeneratedSourceDirectory(packageRoomSchemas, PackageRoomSchemasTask::outputDirectory)
    }
}

// Target SDK 37 adds ACCESS_LOCAL_NETWORK to the app flavor variants through the variant API, not as the manifest of
// the appDebug / appRelease source sets, which hold the host-only debug components of P4.3 (docs/inrt-slim/ROADMAP.md).
// The inrt flavor adds the same file in its source set when its own target SDK reaches 37.
// zh-CN: 目标 SDK 37 经变体 API 给 app 风味的变体加入 ACCESS_LOCAL_NETWORK, 不再占用 appDebug / appRelease 源集的清单
// zh-CN: (它们放 P4.3 的宿主专用调试组件, docs/inrt-slim/ROADMAP.md). inrt 风味的目标 SDK 到 37 时在其源集里加入同一个文件.
if (versions.sdkVersionTarget >= 37) {
    androidComponents {
        onVariants { variant ->
            if (variant.flavorName == flavorNameApp) {
                variant.sources.manifests.addStaticManifestFile(layout.projectDirectory.file("src/target37/AndroidManifest.xml").asFile.path)
            }
        }
    }
}

// The unit test compilation sees the main script module registry (generated.ScriptModules) on its classpath, so its
// own registry of test fixtures gets another name (docs/augment/ROADMAP.md P1.2).
// zh-CN: 单元测试编译能在 classpath 上看到主源码的脚本模块注册表 (generated.ScriptModules), 测试夹具的注册表因此使用另一个名称 (ROADMAP P1.2).
tasks.withType<com.google.devtools.ksp.gradle.KspAATask>().configureEach {
    if (name.contains("UnitTest")) {
        commandLineArgumentProviders.add(CommandLineArgumentProvider { listOf("scriptModules.registry=TestScriptModules") })
    }
}

// The local Rhino build is a fat jar that bundles JLine (org.jline.**, native terminal helpers including
// Windows DLLs) for Rhino's interactive shell. The host only uses ShellContextFactory and the debugger
// API and interpreter. Exclude the JVM-only optimizer (MethodHandle bytecode requires API 26)
// and JFR instrumentation as well, so the runtime remains compatible with minSdk 24.
// zh-CN: 本地 Rhino 构建是打包了 JLine (org.jline.**, 含 Windows DLL 的原生终端助手) 的 fat jar, JLine 只供
// Rhino 交互式 shell 使用. 宿主使用 ShellContextFactory, 调试器与解释器; 派生运行时 jar 去掉 JLine,
// JVM 专用优化编译器与 JFR 监测类, 保持 minSdk 24 兼容性. 完整原始 jar 供编译与桌面 JVM 使用.
val rhinoJar = file("$rootDir/libs/org-mozilla-rhino-2_0_0-SNAPSHOT.jar")
val rhinoRuntimeExcludes = listOf(
    "org/jline/**", "META-INF/maven/org.jline/**", "META-INF/native-image/**", "META-INF/services/org/jline/**",
    "org/mozilla/javascript/optimizer/**",
) + listOf(
    "JFREmitter", "ClassCompileEvent", "InterpreterCompileEvent", "ObjectsInitEvent",
    "ParseEvent", "SafeObjectsInitEvent", "ScriptExecEvent", "TestEvent",
).map { "org/mozilla/javascript/$it*.class" }
val slimRhinoJar = tasks.register<Jar>("slimRhinoJar") {
    description = "Derives the Android Rhino interpreter jar without JVM-only components."
    inputs.property("runtimeExcludes", rhinoRuntimeExcludes)
    from(zipTree(rhinoJar)) {
        exclude(rhinoRuntimeExcludes)
    }
    includeEmptyDirs = false
    archiveFileName.set(rhinoJar.name.removeSuffix(".jar") + "-slim.jar")
    destinationDirectory.set(layout.buildDirectory.dir("slim-libs"))
}

dependencies /* Unclassified */ {
    // Loaded libraries share the host's kotlin.jvm.internal.Reflection factory through parent delegation.
    // Bundle the matching reflection implementation and its metadata so it does not fall back to ClassReference.
    // zh-CN: 外部库沿用宿主的 Kotlin 反射工厂, 必须保留配套实现及元数据, 避免退化为 ClassReference.
    implementation(kotlin("reflect"))


    // Compose
    // implementation("androidx.compose.ui:ui-android:1.6.7")

    // AndroidX Core
    implementation(libs.core.ktx)

    // AndroidX Activity
    implementation(libs.activity.ktx)

    // Compose UI Q1(b): shared AndroidX versions are the same in app/inrt and debug/release.
    // The renderer remains external; no Compose runtime is added to the host.
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.viewmodel.savedstate)
    implementation(libs.savedstate.ktx)
    implementation(libs.emoji2)
    implementation(libs.window)
    // V1 contract is provided by the host parent loader. Rendering remains in the separate plugin APK.
    implementation(project(":plugin-api:compose-ui-api"))

    // LeakCanary (debug builds of both flavors, app and inrt). When it is excluded, the debug LeakCanarySetup still compiles
    // against it and turns into a no-op at run time.
    // zh-CN: LeakCanary (app 与 inrt 两种风味的 debug 构建). 排除时 debug 的 LeakCanarySetup 仍针对它编译, 运行时变为空操作.
    if (leakCanaryEnabled) {
        debugImplementation(libs.leakcanary)
    } else {
        debugCompileOnly(libs.leakcanary)
    }

    // Android supports
    implementation(libs.cardview)

    // Material Components
    implementation(libs.material)

    // SwipeRefreshLayout
    implementation(libs.swiperefreshlayout)

    // ExifInterface (photo metadata of the Batch Rename variables)
    implementation(libs.exifinterface)

    // ConstraintLayout
    implementation(libs.constraintlayout)

    // FlexboxLayout
    implementation(libs.flexbox)

    // Glide
    implementation(libs.glide)

    // Joda Time
    implementation(libs.joda.time)

    // OkHttp
    implementation(libs.okhttp)

    // Webkit
    implementation(libs.webkit)

    // Gson
    implementation(libs.gson)

    // Zip4j
    implementation(libs.zip4j)

    // Preference
    implementation(libs.preference.ktx)

    // RootShell
    // implementation("com.github.Stericson:RootShell:1.6")
    implementation(project(":libs:root-shell-1_6"))

    // Rx
    implementation(libs.rxjava)
    implementation(libs.rxandroid)

    // Version Compare
    implementation(libs.versioncompare)

    // Terminal Emulator
    implementation(project(":libs:jackpal-androidterm-libtermexec-1_0"))
    implementation(project(":libs:jackpal-androidterm-emulatorview-1_0_42"))
    implementation(project(":libs:jackpal-androidterm-1_0_70"))

    // Legacy dx: the first converter of generated classes on every API level (docs/inrt-slim/ROADMAP.md D12), the only one
    // of the packaged apps without R8 (D3), and on API 24 / 25 also the fallback of D8 (libs.r8) for jars; see
    // docs/dev/evidence/loadjar-d8-api24-20261101.md.
    // zh-CN: 旧版 dx: 所有 API 级别上生成类的首选转换器 (docs/inrt-slim/ROADMAP.md D12), 不带 R8 的打包应用里唯一的转换器 (D3),
    // API 24 / 25 上也是 jar 转换时 D8 (libs.r8) 的回退; 见 docs/dev/evidence/loadjar-d8-api24-20261101.md.
    implementation(files("$rootDir/libs/com-legacy-android-dx-1_7_0.jar"))

    // OpenCV Java API. The native runtime is supplied by the official OpenCV plugin.
    implementation(project(":libs:org-opencv-java-4_8_0"))

    // Android Job
    implementation(project(":libs:android-job-simplified-1_4_3"))

    // AndroidX Work Runtime
    implementation(libs.work.runtime)

    // Rhino
    // Compile against the full jar (IDE resolution, test compilation) but package and run the derived jar
    // without the JVM-only console, optimizer, and JFR components (see slimRhinoJar above).
    // zh-CN: 编译使用完整 jar (IDE 解析, 测试编译), 打包与运行使用去掉 JVM 专用组件的派生 jar (见上方 slimRhinoJar).
    compileOnly(files(rhinoJar))
    runtimeOnly(files(slimRhinoJar.map { it.archiveFile }))

    // Tasker Plugin: app flavor only, see the dependencies block after android.
    // zh-CN: Tasker 插件: 只用于 app 风味, 见 android 块之后的 dependencies 块.

    // Shizuku
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    // Toaster
    implementation(libs.toaster)
    implementation(libs.easywindow)

    // Room
    implementation(libs.room.runtime)
    implementation(libs.room.rxjava2)
    ksp(libs.room.compiler)

    // MQTT
    implementation(libs.paho.client.mqttv3)
    implementation(libs.paho.android.service)

    // Jsoup
    implementation(libs.jsoup)

    // Universal Charset Detector
    implementation(libs.juniversalchardet)

    // Material Date Time Picker: added per flavor in the "Flavored" dependencies below the android block (docs/inrt-slim/ROADMAP.md D45, P6.17).
    // zh-CN: Material Date Time Picker 按风味添加, 见 android 块之后的 "Flavored" 依赖 (docs/inrt-slim/ROADMAP.md D45, P6.17).

    // R8: added per flavor in the "Flavored" dependencies below the android block (docs/inrt-slim/ROADMAP.md P2.3).
    // zh-CN: R8 按风味添加, 见 android 块之后的 "Flavored" 依赖 (docs/inrt-slim/ROADMAP.md P2.3).

    // Restricted Unsafe atomics used by dynamically loaded JVM libraries on Android 9+.
    implementation(libs.hiddenapibypass)

    // APK Signature Verification: packaged with the host only, see the "Flavored" dependencies after the android block
    // (docs/inrt-slim/ROADMAP.md P6.11).
    // zh-CN: APK 签名校验: 只随宿主打包, 见 android 块之后的 "Flavored" 依赖 (docs/inrt-slim/ROADMAP.md P6.11).

    // Plugin API: host capability broker (shared)
    implementation(project(":plugin-api:host-capability-api"))

    // Plugin API: 3-Stove Agent: the shared code uses only its constants, which are inlined (the error codes and run states
    // it needs at run time are copied into AiAgentContractValues); the host packs it with the agent client (flavored block
    // below, inrt-slim P6.26, D55).
    // zh-CN: Plugin API: 3-Stove Agent: 共用代码只用到它的常量 (编译时内联; 运行时要用的错误码与运行状态拷贝在 AiAgentContractValues 中);
    // 宿主与 Agent 客户端一起打包它 (见下方的风味依赖块, inrt-slim P6.26, D55).
    compileOnly(project(":plugin-api:three-stove-agent-api"))

    // Plugin API: AI Common API
    implementation(project(":plugin-api:ai-common-api"))

    // Plugin API: AI Provider API
    implementation(project(":plugin-api:ai-provider-api"))

    // Plugin API: Common API
    implementation(project(":plugin-api:common-plugin-api"))

    // Plugin API: DEX Compiler API and the independent frozen R8 Compiler API are in the app flavor, see the "Flavored"
    // dependencies after the android block (docs/inrt-slim/ROADMAP.md P6.13).
    // zh-CN: 插件 API: DEX Compiler API 与独立冻结的 R8 Compiler API 在 app 风味中, 见 android 块之后的 "Flavored" 依赖
    // (docs/inrt-slim/ROADMAP.md P6.13).
    implementation(project(":plugin-api:protocol-wire-api"))

    // Plugin API: JVM Source API is in the app flavor, see the "Flavored" dependencies after the android block
    // (docs/inrt-slim/ROADMAP.md P6.27).
    // zh-CN: 插件 API: JVM Source API 在 app 风味中, 见 android 块之后的 "Flavored" 依赖 (docs/inrt-slim/ROADMAP.md P6.27).

    // Plugin API: Editor API
    implementation(project(":plugin-api:editor-api"))

    // Plugin API: Explorer Action API: the shared code uses only its constants (ExplorerActionPluginActions, ExplorerActionPluginIds),
    // which are inlined; the file manager of the host packs it (flavored block below, inrt-slim P6.14, D36).
    // zh-CN: Plugin API: Explorer Action API: 共用代码只用到它的常量 (ExplorerActionPluginActions, ExplorerActionPluginIds), 编译时内联;
    // 宿主的文件管理打包它 (见下方的风味依赖块, inrt-slim P6.14, D36).
    compileOnly(project(":plugin-api:explorer-action-api"))

    // Plugin API: Bun Runtime API
    implementation(project(":plugin-api:bun-runtime-api"))

    // Plugin API: QuickJS Runtime API: the shared code uses only its constants (plugin center), which are inlined; the Lua,
    // QuickJS and AutoJs4 Runtime clients are in the app flavor (flavored block below).
    // zh-CN: Plugin API: QuickJS Runtime API: 共用代码只用到它的常量 (插件中心), 编译时内联; Lua, QuickJS 与 AutoJs4 Runtime 的客户端
    // 在 app 风味中 (见下方的风味依赖块).
    compileOnly(project(":plugin-api:quickjs-runtime-api"))

    // Plugin API: Node.js API
    implementation(project(":plugin-api:nodejs-api"))

    // Plugin API: Python Runtime API: the client is in the app flavor (P6.12), but the shared launch policies still use its
    // enums and validation at run time (PythonProjectLaunchPolicy, PythonExecutionTimeoutPolicy; Q136).
    // zh-CN: Plugin API: Python Runtime API: 客户端在 app 风味中 (P6.12), 但共用的启动策略运行时仍用到其枚举与校验
    // (PythonProjectLaunchPolicy, PythonExecutionTimeoutPolicy; Q136).
    implementation(project(":plugin-api:python-runtime-api"))

    // Plugin API: APK Builder Template API. The main source set uses only its constants; the plugin client is in the app flavor,
    // see the "Flavored" dependencies after the android block (docs/inrt-slim/ROADMAP.md P6.11).
    // zh-CN: 插件 API: APK Builder Template API. main 源集只用到其中的常量; 插件客户端在 app 风味中, 见 android 块之后的 "Flavored" 依赖
    // (docs/inrt-slim/ROADMAP.md P6.11).
    compileOnly(project(":plugin-api:apk-builder-template"))

    // Plugin API: OpenCC API
    implementation(project(":plugin-api:opencc-api"))

    // Plugin API: Pinyin API
    implementation(project(":plugin-api:pinyin-api"))

    // Plugin API: Pinyin4j API
    implementation(project(":plugin-api:pinyin4j-api"))

    // Plugin API: MediaInfo API
    implementation(project(":plugin-api:mediainfo-api"))
    implementation(project(":plugin-api:imagequant-api"))
    // Offline Docs API: the shared code uses only its constants, which are inlined; the host packs it (flavored block below).
    // zh-CN: Offline Docs API: 共用代码只用到它的常量 (编译时内联); 宿主打包它 (见下方的风味依赖块).
    compileOnly(project(":plugin-api:offline-docs-api"))
    implementation(project(":plugin-api:opencv-api"))

    // Plugin API: ML Kit Barcode API
    implementation(project(":plugin-api:mlkit-barcode-api"))

    // Plugin API: Paddle OCR API
    implementation(project(":plugin-api:paddle-ocr-api"))

    // Plugin API: Paddle OCR Engine
    implementation(project(":plugin-api:paddle-ocr-engine"))

    // Plugin API: Paddle OCR ONNX Runtime Engine
    implementation(project(":plugin-api:paddle-ocr-onnx-engine"))

    // Plugin API: Rapid OCR Engine
    implementation(project(":plugin-api:rapid-ocr-engine"))

    // Plugin API: YOLO API: the shared code uses only its constants, which are inlined; the host packs it with the other
    // plugin modules only AutoJs6 has (flavored block below, inrt-slim P6.25, D63).
    // zh-CN: Plugin API: YOLO API: 共用代码只用到它的常量 (编译时内联); 宿主与其他只在 AutoJs6 中的插件模块一起打包它
    // (见下方的风味依赖块, inrt-slim P6.25, D63).
    compileOnly(project(":plugin-api:yolo-api"))

    // Plugin API: MCP Server API: the shared code uses only its constants, which are inlined; the host packs it with the
    // Screen Color Picker API (flavored block below, inrt-slim P6.22, D52).
    // zh-CN: Plugin API: MCP Server API: 共用代码只用到它的常量 (编译时内联); 宿主与 Screen Color Picker API 一起打包它
    // (见下方的风味依赖块, inrt-slim P6.22, D52).
    compileOnly(project(":plugin-api:mcp-server-api"))

    // Plugin API: Debug Adapter API (3-Probe Debugger; the broker and controller live in the app flavor source set, D14)
    implementation(project(":plugin-api:debug-adapter-api"))

    // Plugin API: Mail API
    implementation(project(":plugin-api:mail-api"))

    // Plugin API: EPUB API
    implementation(project(":plugin-api:epub-api"))

    // Plugin API: PDF (3-Paper PDF roadmap P1.2, docs/dev/pdf-plugin-protocol-v1.md)
    // zh-CN: PDF 插件契约 (3-Paper PDF 路线图 P1.2)
    implementation(project(":plugin-api:pdf-api"))

    // Plugin API: ui-mode layout preview for the 3-Block Compose designer (roadmap P10.2)
    // zh-CN: 供 3-Block Compose 设计器使用的 ui 模式布局预览契约 (路线图 P10.2)
    implementation(project(":plugin-api:ui-preview-api"))

    // Plugin API: speech (3-Macaw Speech roadmap D21, docs/dev/speech-plugin-protocol-v1.md)
    // zh-CN: 语音插件契约 (3-Macaw Speech 路线图 D21)
    implementation(project(":plugin-api:speech-api"))

    // Plugin API: alarms (3-Chime Alarm roadmap T24, T25, docs/dev/alarm-plugin-protocol-v1.md): `alarms.system` in the
    // shared code uses only its constants, which are inlined; the host packs it with the alarm client (flavored block below,
    // inrt-slim P6.26, D55).
    // zh-CN: 闹钟插件契约 (3-Chime Alarm 路线图 T24, T25): 共用代码中的 `alarms.system` 只用到它的常量 (编译时内联); 宿主与闹钟客户端一起
    // 打包它 (见下方的风味依赖块, inrt-slim P6.26, D55).
    compileOnly(project(":plugin-api:alarm-api"))

    // Plugin API: media studio for the video and audio modules (3-Slate Studio roadmap D20, D28): the recordings in the shared
    // code use only its constants, which are inlined; the host packs it with the processing client (flavored block below,
    // inrt-slim P6.26, D55).
    // zh-CN: 媒体工作室插件契约, 承载 video 与 audio 模块 (3-Slate Studio 路线图 D20, D28): 共用代码中的录制部分只用到它的常量 (编译时内联);
    // 宿主与加工客户端一起打包它 (见下方的风味依赖块, inrt-slim P6.26, D55).
    compileOnly(project(":plugin-api:media-studio-api"))

    // Plugin API: spreadsheets (3-Tally Sheet roadmap D29, docs/dev/plugin-xlsx-contract.md)
    // zh-CN: 表格插件契约 (3-Tally Sheet 路线图 D29)
    implementation(project(":plugin-api:xlsx-api"))
}

dependencies /* MIME */ {
    // @Hint by SuperMonster003 on Oct 5, 2023.
    //  ! Only for Android API 26 (8.0) [O] and above.
    //  ! zh-CN: 仅适用于安卓 API 级别 26 (8.0) [O] 及以上
    // Apache Tika Core
    // implementation("org.apache.tika:tika-core:2.9.2")

    // MIME Util
    // implementation("eu.medsea.mimeutil:mime-util:2.1.3")
    implementation(files("$rootDir/libs/mime-util-2_1_3.jar"))
    // SLF4J API, which mime-util logs through. It came transitively with JDeferred, which only the app flavor has since
    // inrt-slim P6.9; without it the mime module fails in packaged apps (NoClassDefFoundError: org/slf4j/LoggerFactory).
    // zh-CN: mime-util 记录日志所用的 SLF4J API. 此前经 JDeferred 传递引入, inrt-slim P6.9 起 JDeferred 只在 app 风味中;
    // 缺少它时打包应用里的 mime 模块失败 (NoClassDefFoundError: org/slf4j/LoggerFactory).
    implementation(libs.slf4j.api)
}

dependencies /* Test */ {
    testImplementation(libs.junit)
    // BKS keystores in JVM tests need a provider named "BC" (Android ships one, the desktop JDK does not).
    // zh-CN: JVM 测试中的 BKS 密钥库需要名为 "BC" 的 provider (Android 自带, 桌面 JDK 没有).
    testImplementation(libs.bcprov.jdk15on)
    // A real org.json for JVM tests (android.jar only has stubs that throw "Stub!"); the APK keeps the Android one (docs/settings/ROADMAP.md Q14).
    // zh-CN: JVM 测试用的真实 org.json (android.jar 中只有抛出 "Stub!" 的桩); APK 仍用 Android 自带的实现 (docs/settings/ROADMAP.md Q14).
    testImplementation(libs.org.json)
    // The constants of MCP Server API for the shared tests (the main source set compiles against it only, inrt-slim P6.22).
    // zh-CN: 共用测试用到的 MCP Server API 常量 (main 源集只在编译时引用它, inrt-slim P6.22).
    testImplementation(project(":plugin-api:mcp-server-api"))
    // The Explorer Action API for the shared tests of the plugin center and of the explorer code left in main (compileOnly there).
    // zh-CN: 插件中心与留在 main 的文件管理代码的共用测试用到的 Explorer Action API (main 源集只在编译时引用它).
    testImplementation(project(":plugin-api:explorer-action-api"))
    // The 3-Chime Alarm, 3-Slate Studio and 3-Stove Agent APIs for the shared tests of the parts left in main (compileOnly
    // there, inrt-slim P6.26).
    // zh-CN: 留在 main 的部分的共用测试用到的 3-Chime Alarm, 3-Slate Studio 与 3-Stove Agent API (main 源集只在编译时引用它们,
    // inrt-slim P6.26).
    testImplementation(project(":plugin-api:alarm-api"))
    testImplementation(project(":plugin-api:media-studio-api"))
    testImplementation(project(":plugin-api:three-stove-agent-api"))
    androidTestImplementation(libs.bcpkix.jdk15on)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.ext.junit)
    // Memory gate (docs/memory/ROADMAP.md T4): shortest strong reference path from a heap dump, same version as LeakCanary.
    // zh-CN: 内存门禁 (docs/memory/ROADMAP.md T4): 从堆转储中找最短强引用链, 与 LeakCanary 同版本.
    androidTestImplementation(libs.leakcanary.shark.android)

    // Rhino is compileOnly for the main source set; tests need it on their compile classpath too.
    // zh-CN: Rhino 在主源码集是 compileOnly, 测试的编译类路径也需要它.
    testCompileOnly(files(rhinoJar))
    androidTestCompileOnly(files(rhinoJar))
}

dependencies /* Annotations */ {
    implementation(libs.annotation)

    // EventBus
    implementation(libs.eventbus)
}

dependencies /* AppCompat */ {
    // @Hint by SuperMonster003 on Oct 5, 2023.
    //  ! To check the releases for Appcompat library,
    //  ! visit https://developer.android.com/jetpack/androidx/releases/appcompat.
    //  ! zh-CN:
    //  ! 查看 Appcompat 库的发行版本,
    //  ! 可访问 https://developer.android.com/jetpack/androidx/releases/appcompat.
    implementation(libs.appcompat)
}

dependencies /* Material Dialogs */ {
    // TODO by SuperMonster003 on Feb 5, 2022.
    //  ! Upgrade to 3.3.0 (more difficult than expected).
    //  ! zh-CN: 升级至 3.3.0 (实际难度超出预期较多).
    //  # val configuration: (ExternalModuleDependency).() -> Unit = {
    //  #     version {
    //  #         prefer("0.9.6.0")
    //  #         because("Not ready to update to version 3.3.0 yet")
    //  #     }
    //  # }
    //  # configuration.let { cfg ->
    //  #     implementation("com.afollestad.material-dialogs:core", cfg)
    //  #     implementation("com.afollestad.material-dialogs:commons", cfg)
    //  # }
    // Material Dialogs
    implementation(project(":modules:material-dialogs"))
}

dependencies /* Layout */ {
    // Async Layout Inflater
    implementation(libs.asynclayoutinflater)

    // Expandable Layout
    // implementation("com.github.aakira:expandable-layout:1.6.0")
    // implementation(project(":libs:expandable-layout-1_6_0"))
    implementation(project(":modules:expandable-layout"))

    implementation(project(":modules:expandable-recyclerview"))

    implementation(project(":modules:recyclerview-flexibledivider"))
}

dependencies /* View */ {
    // RoundedImageView
    implementation(libs.roundedimageview)

    // CircleImageView
    implementation(libs.circleimageview)
}

dependencies /* Desugar */ {
    // The update checker used to depend on github-api (org.kohsuke) together with Jackson Databind,
    // Commons IO and Commons Lang3; it now talks to the GitHub REST API through OkHttp + Gson
    // (network/github/GitHubReleaseClient), see docs/dev/apk-size-reduction-roadmap.md P2.
    // zh-CN: 更新检查曾依赖 github-api (org.kohsuke) 及 Jackson Databind, Commons IO, Commons Lang3;
    // 现在经 OkHttp + Gson 直接访问 GitHub REST API (network/github/GitHubReleaseClient), 见 docs/dev/apk-size-reduction-roadmap.md P2.

    // Desugar (java.time and other Java 8+ library APIs on API 24 / 25; the nio variant adds the java.nio.file of D8)
    // zh-CN: Desugar (API 24 / 25 上的 java.time 等 Java 8+ 类库 API; nio 变体补上 D8 所需的 java.nio.file)
    coreLibraryDesugaring(libs.desugar)
}

dependencies /* Auto.js Extensions */ {
    // Settings Compat
    // @Integrated by SuperMonster003 on Mar 30, 2023.
    //  # implementation("com.github.hyb1996:settingscompat:1.1.5")

    // Enhanced Floaty
    // @Integrated by SuperMonster003 on Mar 30, 2023.
    //  # implementation("com.github.hyb1996:EnhancedFloaty:0.31")

    // MultiLevelListView
    // @Integrated by SuperMonster003 on Mar 30, 2023.
    //  # implementation("com.github.hyb1996:android-multi-level-listview:1.1")

    // Auto.js APK Builder
    // @Integrated by SuperMonster003 on Mar 30, 2023.
    //  # implementation(project(":libs:Autojs-ApkBuilder-1_0_3"))

    // Extracted from com.github.hyb1996:MutableTheme:1.0.0
    implementation(libs.recyclerview)
    implementation(libs.circularreveal)
}

dependencies /* Build Logic */ {
    // Version Codes Generator
    ksp(libs.ksp.version.codes.processor)

    // Script module layer (docs/augment/ROADMAP.md P1.1): the annotations are only needed at compile time; the processor
    // generates the module bindings for main and for the unit test fixtures.
    // zh-CN: 脚本模块层 (ROADMAP P1.1): 注解只在编译期需要; 处理器为主源码与单元测试夹具生成模块绑定.
    compileOnly(libs.ksp.script.modules.annotations)
    testCompileOnly(libs.ksp.script.modules.annotations)
    ksp(libs.ksp.script.modules.processor)
    kspTest(libs.ksp.script.modules.processor)
}

dependencies /* Archived */ {
    // @Comment by SuperMonster003 on May 19, 2022.
    //  ! It is no longer necessary to declare a dependency on the stdlib library in any Kotlin Gradle project.
    //  ! The dependency is added by default.
    //  ! See https://kotlinlang.org/docs/gradle.html#dependency-on-the-standard-library.
    //  ! zh-CN:
    //  ! 已无需在 Kotlin Gradle 项目中显式声明标准库 (stdlib).
    //  ! 相关依赖已默认被添加.
    //  ! 参阅 https://kotlinlang.org/docs/gradle.html#dependency-on-the-standard-library.
    // Kotlin
    // implementation("org.jetbrains.kotlin:kotlin-stdlib-jdk7:1.6.21")

    // @Comment by SuperMonster003 on Jun 1, 2022.
    //  ! Not necessary for current project but worth keeping the trace.
    //  ! zh-CN: 于当前项目已不再需要, 但依然值得留存其踪迹 (以备不时之需).
    // Google Guava
    // implementation("com.google.guava:guava:31.1-jre")

    // @Comment by SuperMonster003 on Apr 9, 2024.
    //  ! It was ever imported and used for MediaType constants.
    //  ! zh-CN: 曾用于 MediaType 常量的导入及使用.
    // Javax WS RS API (Java API for RESTful Web Services)
    // implementation("javax.ws.rs:javax.ws.rs-api:2.1.1")

    // @Hint by SuperMonster003 on Jan 11, 2026.
    //  ! The AutoJs6 core project has deprecated the Local Broadcast Manager library,
    //  ! replaced by LiveData and SharedFlow.
    //  ! It is only retained for dependencies of certain libraries (such as MQTT).
    //  ! zh-CN:
    //  ! AutoJs6 核心项目已弃用 Local Broadcast Manager 库,
    //  ! 由 LiveData 及 SharedFlow 替代.
    //  ! 仅用于某些库 (如 MQTT) 的依赖而保留.
    // Local Broadcast Manager
    implementation(libs.localbroadcastmanager)
}

dependencies /* Reserved for auto append by IDE */ {

}

android {

    namespace = globalApplicationId
    compileSdk = versions.sdkVersionCompile
    ndkVersion = "28.2.13676358"

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    defaultConfig {
        applicationId = applicationId

        minSdk = versions.sdkVersionMin
        targetSdk = versions.sdkVersionTarget

        versionCode = versions.appVersionCode
        versionName = versions.appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        multiDexEnabled = true

        buildConfigField("String", "VERSION_DATE", "\"${utils.getDateString("MMM d, yyyy", "GMT+08:00")}\"")
        buildConfigField("String", "VSCODE_EXT_REQUIRED_VERSION", "\"${versions.vscodeExtRequiredVersion}\"")
        buildConfigField("String", "JETBRAINS_PLUGIN_REQUIRED_VERSION", "\"${versions["JETBRAINS_PLUGIN_REQUIRED_VERSION"]}\"")
        val composeSharedRecords = rootProject.file("locks/host-shared-deps.lock").readLines()
            .filter { it.isNotBlank() && !it.startsWith('#') }.sortedBy { it.substringBefore('=') }
        val composeSharedFingerprint = MessageDigest.getInstance("SHA-256")
            .digest(composeSharedRecords.joinToString("\n", postfix = "\n").toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        buildConfigField("String", "COMPOSE_UI_SHARED_FINGERPRINT", "\"$composeSharedFingerprint\"")
        buildConfigField("boolean", "APK_BUILDER_BUILT_IN_TEMPLATE_INCLUDED", apkBuilderIncludeBuiltInTemplate.get().toString())
        buildConfigField("boolean", "JVM_SOURCE_EXPERIMENTAL_ENABLED", jvmSourceExperimentalEnabled.get().toString())
        buildConfigField("boolean", buildConfigFieldNameIsInrt, "false")

        javaCompileOptions {
            annotationProcessorOptions {
                mapOf(
                    "resourcePackageName" to (this@defaultConfig.applicationId ?: globalApplicationId),
                    "androidManifestFile" to ("$projectDir/src/main/AndroidManifest.xml")
                ).let { arguments(it) }
            }
        }
    }

    // Instrument the signed Release host when requested; normal developer tests stay on Debug.
    if (yoloR6ReleaseAndroidTest.get() || nodeInspectorReleaseAndroidTest.get()) {
        testBuildType = buildTypeRelease
    }
    if (nodeInspectorReleaseAndroidTest.get()) {
        // Other device suites reference components that exist only in src/debug.
        // This explicit Release acceptance target compiles the Inspector suite and its harness.
        val inspectorTestDirectory = layout.buildDirectory.dir("generated/sources/nodeInspectorAndroidTest")
        val prepareInspectorTests = tasks.register<Sync>("prepareNodeInspectorReleaseAndroidTest") {
            from("src/androidTest/java") {
                include("**/NodeInspectorInstrumentationTest.kt", "**/NodePluginTestHarness.kt",
                    "**/NodeStartupMeasurementInstrumentationTest.kt")
            }
            into(inspectorTestDirectory)
        }
        sourceSets.getByName("androidTest") {
            java.setSrcDirs(listOf(inspectorTestDirectory))
            kotlin.setSrcDirs(listOf(inspectorTestDirectory))
            manifest.srcFile("src/androidTestInspector/AndroidManifest.xml")
        }
        tasks.matching { it.name.endsWith("ReleaseAndroidTestBuild") }.configureEach {
            dependsOn(prepareInspectorTests)
        }
        // The test APK shares a class loader with the host. A test-only, shrunken j$ copy
        // otherwise shadows DateTimeFormatter methods used by the host's Rhino engine.
        afterEvaluate {
            tasks.named<com.android.build.gradle.internal.tasks.L8DexDesugarLibTask>("l8DexDesugarLibAppReleaseAndroidTest").configure {
                keepRulesConfigurations.add("-keep class j$.** { *; }")
            }
        }
    }

    flavorDimensions.add(flavorDimension)

    productFlavors {

        create(flavorNameApp) {
            dimension = flavorDimension
            versionCode = versions.appVersionCode
            versionName = versions.appVersionName
            buildConfigField("String", "CHANNEL", "\"$flavorNameApp\"")
            buildConfigField("boolean", buildConfigFieldNameIsInrt, "false")
            val authorities = "org.autojs.autojs6.fileprovider"
            buildConfigField("String", buildConfigFieldNameFileProviderAuthority, "\"$authorities\"")
            manifestPlaceholders.putAll(
                mapOf(
                    "CHANNEL" to flavorNameApp,
                    "appName" to "@string/app_name",
                    "intentCategory" to "android.intent.category.LAUNCHER",
                    "intentCategoryInrt" to "android.intent.category.DEFAULT",
                    "authorities" to authorities,
                    "icon" to "@mipmap/ic_app_launcher_adaptive",
                )
            )
        }

        create(flavorNameInrt) {
            dimension = flavorDimension
            applicationIdSuffix = ".$flavorNameInrt"
            minSdk = versions.sdkVersionMin
            targetSdk = versions.sdkVersionTargetInrt
            compileSdk = versions.sdkVersionCompile
            versionCode = versions.appVersionCode
            versionName = versions.appVersionName

            buildConfigField("String", "CHANNEL", "\"$flavorNameInrt\"")
            buildConfigField("boolean", buildConfigFieldNameIsInrt, "true")
            val authorities = "org.autojs.autojs6.$flavorNameInrt.fileprovider"
            buildConfigField("String", buildConfigFieldNameFileProviderAuthority, "\"$authorities\"")

            manifestPlaceholders.putAll(
                mapOf(
                    "CHANNEL" to flavorNameInrt,
                    "appName" to "AutoJs6.$flavorNameInrt",
                    "intentCategory" to "android.intent.category.DEFAULT",
                    "intentCategoryInrt" to "android.intent.category.LAUNCHER",
                    "authorities" to authorities,
                    "icon" to "@mipmap/ic_launcher",
                )
            )

        }

    }

    sourceSets {

        // @Hint by LZX284 (https://github.com/LZX284) on Nov 15, 2023.
        //  ! The assets file is divided into three directories according to different flavors.
        //  ! But the files are not actually moved to avoid conflicts with the latest modifications.
        //  ! zh-CN (translated by SuperMonster003 on Jul 26, 2024):
        //  ! 资产文件根据不同的 Gradle flavor 被隔离为三个不同的目录.
        //  ! 不过真实文件并没有进行移动, 以避免与最新的项目修改发生冲突.
        //  !
        // @Hint by SuperMonster003 on Nov 16, 2023.
        //  ! The assets division idea was accepted, and it wouldn't hurt to try. :)
        //  ! zh-CN: 资产隔离的想法可以被接受, 毕竟试一下也无妨. [笑脸符号]

        // @Archived by JetBrains AI Assistant (GPT-5.3-Codex (xhigh)) on Mar 7, 2026.
        //  # getByName("main") {
        //  #     assets.srcDirs("src/main/assets")
        //  # }
        //  # getByName("release") {
        //  #     java.srcDirs("src/release/java")
        //  # }
        //  # getByName("debug") {
        //  #     java.srcDirs("src/debug/java")
        //  # }
        //  # getByName(flavorNameApp) {
        //  #     assets.srcDirs("src/main/assets-$flavorNameApp")
        //  # }
        //  # getByName(flavorNameInrt) {
        //  #     assets.srcDirs("src/main/assets-$flavorNameInrt")
        //  # }
        //  !
        getByName("main") {
            assets.directories.add("src/main/assets")
        }
        getByName("release") {
            java.directories.add("src/release/java")
        }
        getByName("debug") {
            java.directories.add("src/debug/java")
        }
        getByName(flavorNameApp) {
            assets.directories.add("src/main/assets-$flavorNameApp")
            // Host-only declarations (docs/inrt-slim/ROADMAP.md S1, P1.1): one app flavor manifest for every target SDK;
            // ACCESS_LOCAL_NETWORK comes from the variant API (androidComponents below), the same file the inrt flavor uses,
            // so src/appDebug and src/appRelease keep their default manifests (P4.3).
            // zh-CN: 宿主专用声明 (docs/inrt-slim/ROADMAP.md S1, P1.1): 不论目标 SDK 都只用一份 app 风味清单;
            // zh-CN: ACCESS_LOCAL_NETWORK 经变体 API 加入 (下方 androidComponents), 与 inrt 风味用同一个文件,
            // zh-CN: src/appDebug 与 src/appRelease 因此保留各自的默认清单 (P4.3).
            manifest.srcFile("src/app/AndroidManifest.xml")
        }
        if (nodeInspectorReleaseAndroidTest.get()) {
            // The Inspector acceptance target compiles only its own suite (see testBuildType above); the device tests of
            // the host UI cluster (docs/inrt-slim/ROADMAP.md P4.3) stay out like the rest of src/androidTest.
            // zh-CN: Inspector 验收目标只编译它自己的测试 (见上方 testBuildType); 宿主界面簇的设备测试 (P4.3) 与 src/androidTest 的其余部分一样不参与.
            getByName("androidTest" + flavorNameApp.replaceFirstChar(Char::titlecase)) {
                java.setSrcDirs(emptyList<Any>())
                kotlin.setSrcDirs(emptyList<Any>())
            }
        }
        getByName(flavorNameInrt) {
            assets.directories.add("src/main/assets-$flavorNameInrt")
            if (versions.sdkVersionTargetInrt >= 37) {
                manifest.srcFile("src/target37/AndroidManifest.xml")
            }
        }

    }

    buildFeatures {
        aidl = true
        viewBinding = true

        // @Hint by SuperMonster003 on Aug 14, 2023.
        //  ! Substitution of "android.defaults.buildfeatures.buildconfig=true"
        //  ! zh-CN: "android.defaults.buildfeatures.buildconfig=true" 的替代方案
        buildConfig = true
        resValues = true

        // @Archived by SuperMonster003 on Sep 23, 2024.
        //  ! Jetpack Compose
        //  # compose = true
        //  # composeOptions {
        //  #     kotlinCompilerExtensionVersion = "1.5.12"
        //  # }
    }

    androidResources {
        localeFilters.addAll(supportedResourceLocales)
    }

    splits {
        abi {
            isEnable = !isInrtAssembleTaskRequested
            reset()
            include("arm64-v8a", "x86_64", "armeabi-v7a", "x86")
            isUniversalApk = true
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }

    signingConfigs {
        if (signs.isValid) {
            create(buildTypeRelease) {
                storeFile = signs.properties["storeFile"]?.let { file(it as String) }
                keyPassword = signs.properties["keyPassword"] as String
                keyAlias = signs.properties["keyAlias"] as String
                storePassword = signs.properties["storePassword"] as String
            }
        }
    }

    buildTypes {
        val proguardFiles = arrayOf<Any>(
            // @Archived by JetBrains AI Assistant (GPT-5.3-Codex (xhigh)) on Mar 7, 2026.
            //  # getDefaultProguardFile("proguard-android.txt"),
            getDefaultProguardFile("proguard-android-optimize.txt"),
            "proguard-rules.pro",
        )
        val niceSigningConfig = if (signs.isValid) signingConfigs.getByName(buildTypeRelease) else null

        release {
            isMinifyEnabled = false
            proguardFiles(*proguardFiles)
            niceSigningConfig?.let { signingConfig = it }
        }

        debug {
            isMinifyEnabled = getByName(buildTypeRelease).isMinifyEnabled
            proguardFiles(*proguardFiles)
            niceSigningConfig?.let { signingConfig = it }
        }
    }

    packaging {
        resources.pickFirsts.addAll(resourcePickFirstPatterns)
        resources.excludes.addAll(resourceExcludePatterns)

        jniLibs {
            useLegacyPackaging = true
            // ONNX Runtime natives come from the Paddle OCR plugin when an application is packaged (D20).
            // zh-CN: ONNX Runtime 原生库在打包应用时从 Paddle OCR 插件复制 (D20).
            excludes += listOf("**/libonnxruntime.so", "**/libonnxruntime4j_jni.so")
        }
    }

    lint {
        lintConfig = file("lint.xml")
        abortOnError = sdkLintVerification
    }

}

dependencies /* Flavored (after the android block, which creates the flavor configurations) */ {

    // R8 (D8): packaged with the host only. The inrt template compiles against it (rhino/D8Compiler.kt) but leaves it out,
    // about 5.4 MiB with resources/new_api_database.ser; packaged apps get it back through the "Runtime DEX compilation"
    // add-on of the Runtime Kit (docs/inrt-slim/ROADMAP.md D3, P2.3, P2.4).
    // zh-CN: R8 (D8): 只随宿主打包. inrt 模板编译时引用 (rhino/D8Compiler.kt) 但不打包, 约 5.4 MiB (含 resources/new_api_database.ser);
    // 打包应用经 Runtime Kit 的 "运行时 DEX 编译" 附加件取回 (docs/inrt-slim/ROADMAP.md D3, P2.3, P2.4).
    "appImplementation"(libs.r8)
    "inrtCompileOnly"(libs.r8)

    // Tasker Plugin: only the app flavor declares the Tasker / Locale entries (external.tasker, docs/inrt-slim/ROADMAP.md P1.1),
    // so the packaged app template no longer carries these libraries.
    // zh-CN: Tasker 插件: 只有 app 风味声明 Tasker / Locale 入口 (external.tasker, docs/inrt-slim/ROADMAP.md P1.1), 打包应用模板不再带这些库.
    "appImplementation"(project(":libs:android-spackle-9_0_0"))
    "appImplementation"(project(":libs:android-assertion-9_0_0"))
    "appImplementation"(project(":libs:android-plugin-client-sdk-for-locale-9_0_0"))

    // Libraries only the host's own pages use, which packaged apps no longer include (docs/inrt-slim/ROADMAP.md D43, D44, P6.9).
    // A script in a packaged app that uses one of their classes gets the "only available in AutoJs6" notice
    // (PluginJavaPackageCatalog.HOST_ONLY); tools/size/inrt-excluded-packages.txt keeps the inrt bytecode free of them.
    // zh-CN: 只被宿主自身页面使用的库, 打包应用不再包含 (docs/inrt-slim/ROADMAP.md D43, D44, P6.9). 打包应用中的脚本用到其中的类时
    // 得到 "只在 AutoJs6 中可用" 的说明 (PluginJavaPackageCatalog.HOST_ONLY); tools/size/inrt-excluded-packages.txt 保证 inrt 字节码不引用它们.
    // Licenses Dialog (about page)
    "appImplementation"(libs.licensesdialog)
    // JDeferred (menu of the floating button)
    "appImplementation"(libs.jdeferred)
    // ZXing Android Embedded (QR code scanning for VSCode extension connection)
    "appImplementation"(libs.zxing.android.embedded)
    // Animated SVG (about page)
    "appImplementation"(libs.animated.svg.view)
    // Color picker (theme color settings)
    // @Legacy com.jrummyapps:colorpicker:2.1.7
    // @Integrated by SuperMonster003 on Mar 25, 2025.
    //  # implementation("com.jaredrummler:colorpicker:1.1.0")
    "appImplementation"(project(":modules:color-picker"))
    // Material Date Time Picker (date and time pickers of the timed task settings, D45, P6.17)
    // zh-CN: Material Date Time Picker (定时任务设置页的日期与时间选择器, D45, P6.17)
    "appImplementation"(project(":modules:material-date-time-picker"))

    // Plugin API stubs the shared code does not need at run time (D39, P6.9): the package archive parser (host app + 3-Setup
    // Installer plugin) is used only by the host's pages; Offline Docs API is compileOnly in the main source set (constants only).
    // zh-CN: 共用代码运行时不需要的插件 API 存根 (D39, P6.9): 安装包解析器 (宿主与 3-Setup Installer 插件共用) 只被宿主页面使用;
    // Offline Docs API 在 main 源集中为 compileOnly (只用到常量).
    "appImplementation"(project(":plugin-api:package-archive-parser"))
    "appImplementation"(project(":plugin-api:offline-docs-api"))
    // Explorer Action API (the file manager, inrt-slim P6.14, D36); compileOnly in the main source set (constants only).
    // zh-CN: Explorer Action API (文件管理, inrt-slim P6.14, D36); main 源集中为 compileOnly (只用到常量).
    "appImplementation"(project(":plugin-api:explorer-action-api"))

    // The plugin center, the plugin settings pages and the host update check (inrt-slim P6.15, P6.16, D35), with the host
    // pages that showed content with them before: Markwon with Prism4j (plugin details, release history, file info pages),
    // Material ProgressBar (the progress rings of the plugin center, the drawer and the host dialogs; Material Dialogs keeps
    // its own copy), Retrofit (GitHub releases), CommonMark (the update dialog; only the core parser and the
    // heading-anchor extension are used, the JitPack aggregate coordinate also pulled commonmark-test-util and therefore JUnit
    // into the APK) and the shared download kit (host app + Ace Editor, 3-Macaw Speech and 3-Stone AI; plugin-center D22,
    // docs/plugin-center/download-kit.md).
    // zh-CN: 插件中心, 插件设置页与宿主更新检查 (inrt-slim P6.15, P6.16, D35), 以及此前就用这些库展示内容的宿主页面: Markwon 与 Prism4j
    // (插件详情, 版本历史, 文件信息页), Material ProgressBar (插件中心, 侧边栏与宿主对话框的进度环; Material Dialogs 自带一份),
    // Retrofit (GitHub 发行版), CommonMark (更新对话框; 只使用核心解析器与 heading-anchor 扩展, JitPack 聚合坐标还会把
    // commonmark-test-util 及 JUnit 带入 APK), 以及共用下载库 (宿主与 Ace Editor, 3-Macaw Speech, 3-Stone AI 共用; plugin-center D22).
    "appImplementation"(files("$rootDir/libs/prism4j-2_0_0.jar"))
    "appImplementation"(files("$rootDir/libs/prism4j-bundler-2_0_0.jar"))
    "appImplementation"(project(":libs:markwon-core-4_6_2"))
    "appImplementation"(project(":libs:markwon-syntax-highlight-4_6_2"))
    "appImplementation"(libs.materialprogressbar)
    "appImplementation"(libs.retrofit)
    "appImplementation"(libs.retrofit.adapter.rxjava2)
    "appImplementation"(libs.commonmark)
    "appImplementation"(libs.commonmark.ext.heading.anchor)
    "appImplementation"(project(":plugin-api:download-kit"))

    // The MCP Server, Screen Color Picker and Offline Documentation plugin hosts (inrt-slim P6.22, D52): the API stubs of the
    // first two (MCP Server API is compileOnly in the main source set, constants only; Offline Docs API is above, P6.9).
    // zh-CN: MCP Server, Screen Color Picker 与离线文档插件宿主 (inrt-slim P6.22, D52): 前两者的 API 存根 (MCP Server API 在 main
    // 源集中为 compileOnly, 只用到常量; Offline Docs API 见上方, P6.9).
    "appImplementation"(project(":plugin-api:mcp-server-api"))
    "appImplementation"(project(":plugin-api:screen-color-picker-api"))

    // The APK Builder plugin client and the build page (D38, P6.11): the protocol stub of the APK Builder Template plugin
    // and the APK signature verification (apksig + keystore reading; the signer, CertCreator and SpongyCastle stay in
    // modules/apk-signer for the plugin). The ApkBuilder script facade in the main source set throws in packaged apps
    // (PackagedAppFeature.APK_BUILDER).
    // zh-CN: APK Builder 插件客户端与打包页面 (D38, P6.11): APK Builder Template 插件的协议存根, 以及 APK 签名校验 (apksig + 密钥库读取;
    // 签名器, CertCreator 与 SpongyCastle 留在 modules/apk-signer 供插件使用). main 源集中的 ApkBuilder 脚本门面在打包应用中抛出异常
    // (PackagedAppFeature.APK_BUILDER).
    "appImplementation"(project(":plugin-api:apk-builder-template"))
    "appImplementation"(project(":modules:apk-verifier"))

    // The compilation support (D39, P6.13): the clients of the TypeScript compiler, DEX compiler and R8 compiler plugins.
    // The registration point CompileSupport in the main source set keeps the packaged application's behavior: TypeScript is
    // compiled when the app is packaged, loadJarWithR8 / retrace throw (PackagedAppFeature.TYPESCRIPT_COMPILATION /
    // R8_COMPILER), and runtime.loadJar keeps the local D8 of the "Runtime DEX compilation" add-on.
    // zh-CN: 编译支持 (D39, P6.13): TypeScript 编译插件, DEX 编译插件与 R8 编译插件的客户端. main 源集中的注册点 CompileSupport
    // 保持打包应用的行为: TypeScript 在打包时编译, loadJarWithR8 / retrace 抛出异常 (PackagedAppFeature.TYPESCRIPT_COMPILATION /
    // R8_COMPILER), runtime.loadJar 仍用 "运行时 DEX 编译" 附加件的本地 D8.
    "appImplementation"(project(":plugin-api:typescript-api"))
    "appImplementation"(project(":plugin-api:dex-compiler-api"))
    "appImplementation"(project(":libs:r8-compiler-api-0_2_0"))

    // Plugin API stubs of the script engines only AutoJs6 has (D40, D53; P6.12, P6.23): their clients are in the app flavor, and
    // a packaged app that reaches one of these engines gets the "only available in AutoJs6" message (P6.10).
    // zh-CN: 只有 AutoJs6 才有的脚本引擎的插件 API 存根 (D40, D53; P6.12, P6.23): 客户端在 app 风味中, 打包应用走到这些引擎时
    // 得到 "只在 AutoJs6 中可用" 的消息 (P6.10).
    "appImplementation"(project(":plugin-api:lua-runtime-api"))
    "appImplementation"(project(":plugin-api:quickjs-runtime-api"))
    "appImplementation"(project(":plugin-api:autojs4-runtime-api"))

    // The JVM source engine (D58, P6.27): its client of the Java Runtime and Kotlin Runtime plugins is in the app flavor, and a
    // packaged app that runs a .java / .kt file gets the "only available in AutoJs6" message (PackagedAppFeature.JVM_SOURCE).
    // zh-CN: JVM 源码引擎 (D58, P6.27): 其 Java Runtime 与 Kotlin Runtime 插件的客户端在 app 风味中, 打包应用运行 .java / .kt 文件时
    // 得到 "只在 AutoJs6 中可用" 的消息 (PackagedAppFeature.JVM_SOURCE).
    "appImplementation"(project(":plugin-api:jvm-source-api"))

    // The camera, gallery, terminal, yolo, installer and plugins.tools modules with their plugin hosts and bridges (D63, P6.25):
    // the API stubs of 3-Prism Camera (D23), 3-Maple Image, 3-Shell Terminal, YOLO, 3-Setup Installer and the self-described
    // plugin tools (MCP Server roadmap P12). A packaged app mounts the placeholders of these modules (P6.10), and its Node /
    // Bun bridges keep the PACKAGED_APP defaults (D65); YOLO API is also compileOnly in the main source set, constants only.
    // zh-CN: camera, gallery, terminal, yolo, installer 与 plugins.tools 模块及其插件宿主与桥 (D63, P6.25): 3-Prism Camera (D23),
    // 3-Maple Image, 3-Shell Terminal, YOLO, 3-Setup Installer 与插件自描述工具 (MCP Server 路线图 P12) 的 API 存根. 打包应用挂载这些
    // 模块的占位对象 (P6.10), 其 Node / Bun 桥沿用 PACKAGED_APP 默认值 (D65); YOLO API 在 main 源集中另为 compileOnly, 只用到常量.
    "appImplementation"(project(":plugin-api:camera-api"))
    "appImplementation"(project(":plugin-api:gallery-api"))
    "appImplementation"(project(":plugin-api:terminal-api"))
    "appImplementation"(project(":plugin-api:yolo-api"))
    "appImplementation"(project(":plugin-api:installer-api"))
    "appImplementation"(project(":plugin-api:plugin-tool-api"))

    // The plugin parts of alarms, video / audio, files.batchRename and ai.agent with their plugin hosts (D55, P6.26): the API
    // stubs of 3-Chime Alarm, 3-Slate Studio, Batch Rename and 3-Stove Agent. A packaged app keeps alarms.system, the
    // recordings, the empty batch rename journal and the Agent of Node / Bun delegated to AutoJs6, and answers the plugin members
    // with PACKAGED_APP_UNAVAILABLE (ScriptPluginBackends / NodeBridgePluginModules defaults); the shared code compiles against
    // three of the stubs for their constants only.
    // zh-CN: alarms, video / audio, files.batchRename 与 ai.agent 的插件部分及其插件宿主 (D55, P6.26): 3-Chime Alarm, 3-Slate Studio,
    // Batch Rename 与 3-Stove Agent 的 API 存根. 打包应用保留 alarms.system, 录制, 空的批量重命名日志与委托给 AutoJs6 的 Node / Bun
    // Agent, 插件成员以 PACKAGED_APP_UNAVAILABLE 应答 (ScriptPluginBackends / NodeBridgePluginModules 的默认实现); 共用代码只为常量在编译时
    // 引用其中三个存根.
    "appImplementation"(project(":plugin-api:alarm-api"))
    "appImplementation"(project(":plugin-api:media-studio-api"))
    "appImplementation"(project(":plugin-api:batch-rename-api"))
    "appImplementation"(project(":plugin-api:three-stove-agent-api"))

}

tasks {

}

androidComponents {
    onVariants { variant ->
        val variantName = variant.name
        val mergeAssetsTaskName = "merge${variantName.asGradleTaskNamePart()}Assets"
        val isInrtVariant = variantName.startsWith(flavorNameInrt, ignoreCase = true)

        val variantApkDirectory = variant.artifacts.get(SingleArtifact.APK)
        // The shared plugin registers tasks in afterEvaluate; apply its defaults first.
        // IDE APKs can live under intermediates/apk; apkDirectory is @Internal and needs its producer wired explicitly.
        // zh-CN: 在共享插件延迟注册任务后再覆盖默认目录; IDE APK 目录需显式关联生成任务.
        afterEvaluate {
            tasks.named<VerifyNativePageAlignment>("verify${variantName.asGradleTaskNamePart()}NativePageAlignment") {
                apkDirectory.set(variantApkDirectory)
                dependsOn(variantApkDirectory)
            }
        }

        tasks.matching { it.name == mergeAssetsTaskName }.configureEach {
            val includeBuiltInTemplate = apkBuilderIncludeBuiltInTemplate.get()
            inputs.property(apkBuilderIncludeBuiltInTemplateProperty, includeBuiltInTemplate)

            doLast {
                val includes = if (isInrtVariant) {
                    inrtMergedAssetPruneIncludes
                } else {
                    appMergedAssetPruneIncludes + if (includeBuiltInTemplate) {
                        emptyList()
                    } else {
                        listOf(apkBuilderBuiltInTemplateAsset)
                    }
                }

                listOfNotNull(
                    reflectedOutputDir(),
                    layout.buildDirectory.dir("intermediates/assets/$variantName/$mergeAssetsTaskName").get().asFile,
                )
                    .map { it.absoluteFile.normalize() }
                    .distinctBy { it.path }
                    .filter { it.isDirectory }
                    .forEach { outputDir ->
                        if (includes.isNotEmpty()) {
                            delete(
                                fileTree(outputDir) {
                                    include(includes)
                                }
                            )
                        }
                        if (!isInrtVariant && !includeBuiltInTemplate) {
                            delete(outputDir.resolve(apkBuilderBuiltInTemplateAsset))
                        }
                    }
            }
        }

        variant.outputs.forEach { output ->
            val architecture = output.filters.find {
                it.filterType == FilterConfiguration.FilterType.ABI
            }?.identifier ?: "universal"

            output.reflectedOutputFileNameProperty()?.set(
                variant.applicationId.zip(output.versionName) { appId, versionName ->
                    val autojs = appId.substringAfterLast('.')
                    val version = versionName.replace("\\s".toRegex(), "-")
                    "$autojs-v$version-$architecture.$apkFileExtension".lowercase()
                }
            )
        }
    }
}

// Runtime Kit add-on "dex-compiler": R8 (D8) for packaged apps that select "Runtime DEX Compilation" (docs/inrt-slim/ROADMAP.md
// D3, S3, P2.4). The inrt template leaves R8 out (P2.3); this compiles the same libs.r8 jar on its own with D8 for the
// minSdk and the core library desugaring configuration of the app, and the template plugin appends the dex files after
// those of the template. The desugared code calls j$ classes (java.nio.file and others on API 24 / 25) that L8 would
// otherwise shrink away from the inrt release, so the keep rules D8 writes for them go into l8DexDesugarLibInrtRelease.
// Java resources follow the host packaging rules (com/** and LICENSE are excluded there): the API database
// resources/new_api_database.ser, META-INF/services and r8-version.properties.
// zh-CN: Runtime Kit 附加件 "dex-compiler": 供勾选 "运行时 DEX 编译" 的打包应用使用的 R8 (D8) (docs/inrt-slim/ROADMAP.md D3, S3, P2.4).
// inrt 模板不带 R8 (P2.3); 这里按应用的 minSdk 与核心库脱糖配置单独用 D8 编译同一个 libs.r8 jar, 由模板插件把 dex 接在模板的 dex 之后.
// 脱糖后的代码调用 j$ 类 (API 24 / 25 上的 java.nio.file 等), L8 会把 inrt release 用不到的部分收缩掉, 所以 D8 为它们写出的 keep 规则
// 加进 l8DexDesugarLibInrtRelease. Java 资源按宿主的打包规则取 (那里排除了 com/** 与 LICENSE): API 数据库
// resources/new_api_database.ser, META-INF/services 与 r8-version.properties.
val runtimeKitDexCompilerAddonId = "dex-compiler"
val runtimeKitDexCompilerAddonDir = layout.buildDirectory.dir("runtime-kit-addons/$runtimeKitDexCompilerAddonId")
val runtimeKitDexCompilerAddonLibrary: FileCollection = configurations
    .detachedConfiguration(dependencies.create(libs.r8.get()))
    .apply { isTransitive = false }
val runtimeKitDexCompilerAddonDesugarLibrary: FileCollection = configurations
    .detachedConfiguration(dependencies.create(libs.desugar.get()))
val runtimeKitDexCompilerAddonResource = Regex("resources/.+|META-INF/services/.+|[^/]+\\.properties")

val buildRuntimeKitDexCompilerAddon = tasks.register<JavaExec>("buildRuntimeKitDexCompilerAddon") {
    group = "build"
    description = "Compiles the R8 (D8) add-on of the Runtime Kit for packaged apps with runtime DEX compilation."

    val outputRoot = runtimeKitDexCompilerAddonDir
    val r8Jars = runtimeKitDexCompilerAddonLibrary
    val desugarJars = runtimeKitDexCompilerAddonDesugarLibrary
    val bootClasspath = androidComponents.sdkComponents.bootClasspath
    val minApi = versions.sdkVersionMin
    inputs.files(r8Jars).withPropertyName("r8").withNormalizer(ClasspathNormalizer::class.java)
    inputs.files(desugarJars).withPropertyName("desugarLibrary").withNormalizer(ClasspathNormalizer::class.java)
    inputs.files(bootClasspath).withPropertyName("bootClasspath").withNormalizer(ClasspathNormalizer::class.java)
    inputs.property("minApi", minApi)
    inputs.property("resourcePattern", runtimeKitDexCompilerAddonResource.pattern)
    outputs.dir(outputRoot)

    classpath = r8Jars
    mainClass.set("com.android.tools.r8.D8")
    maxHeapSize = "3g"
    argumentProviders.add(CommandLineArgumentProvider {
        val root = outputRoot.get().asFile
        buildList {
            add("--release")
            add("--min-api"); add(minApi.toString())
            bootClasspath.get().forEach { add("--lib"); add(it.asFile.path) }
            add("--desugared-lib"); add(root.resolve("work/desugar.json").path)
            add("--desugared-lib-pg-conf-output"); add(root.resolve("desugared-library-keep-rules.pro").path)
            add("--output"); add(root.resolve("work/d8-output.zip").path)
            add(r8Jars.singleFile.path)
        }
    })

    doFirst {
        val root = outputRoot.get().asFile
        root.deleteRecursively()
        root.resolve("work").mkdirs()
        val configEntry = "META-INF/desugar/d8/desugar.json"
        val config = desugarJars.files.firstNotNullOfOrNull { jar ->
            ZipFile(jar).use { zip -> zip.getEntry(configEntry)?.let { zip.getInputStream(it).readBytes() } }
        } ?: throw GradleException("No $configEntry in the core library desugaring artifacts: ${desugarJars.files}")
        root.resolve("work/desugar.json").writeBytes(config)
    }

    doLast {
        val root = outputRoot.get().asFile
        val addon = root.resolve("addon").apply { mkdirs() }
        val dexFiles = ZipFile(root.resolve("work/d8-output.zip")).use { zip ->
            zip.entries().asSequence()
                .filter { !it.isDirectory && it.name.matches(Regex("classes\\d*\\.dex")) }
                .sortedBy { it.name.removePrefix("classes").removeSuffix(".dex").ifEmpty { "1" }.toInt() }
                .map { entry ->
                    addon.resolve(entry.name).also { out -> zip.getInputStream(entry).use { out.writeBytes(it.readBytes()) } }
                }
                .toList()
        }
        require(dexFiles.isNotEmpty() && dexFiles.first().name == "classes.dex") {
            "D8 produced no classes.dex for the dex-compiler add-on"
        }
        val resources = ZipFile(r8Jars.singleFile).use { zip ->
            zip.entries().asSequence()
                .filter { !it.isDirectory && runtimeKitDexCompilerAddonResource.matches(it.name) }
                .map { entry ->
                    entry.name.also { name ->
                        val out = addon.resolve(name)
                        out.parentFile.mkdirs()
                        zip.getInputStream(entry).use { out.writeBytes(it.readBytes()) }
                    }
                }
                .sorted()
                .toList()
        }
        require("resources/new_api_database.ser" in resources) {
            "The R8 jar has no resources/new_api_database.ser: ${r8Jars.singleFile}"
        }
        root.resolve("work").deleteRecursively()
        logger.lifecycle("Runtime Kit add-on $runtimeKitDexCompilerAddonId: ${dexFiles.map { "${it.name} ${it.length()}" }}, resources $resources")
    }
}

// The add-on's D8 output calls desugared library members the inrt code alone does not use; keep them in the template.
// zh-CN: 附加件的 D8 产物会调用 inrt 代码本身用不到的脱糖库成员, 让模板保留它们.
// Configured after AGP's own creation action, like l8DexDesugarLibAppReleaseAndroidTest above.
// zh-CN: 与上面的 l8DexDesugarLibAppReleaseAndroidTest 一样, 在 AGP 自己的配置之后追加.
afterEvaluate {
    tasks.named<com.android.build.gradle.internal.tasks.L8DexDesugarLibTask>("l8DexDesugarLibInrtRelease").configure {
        dependsOn(buildRuntimeKitDexCompilerAddon)
        keepRulesConfigurations.addAll(
            runtimeKitDexCompilerAddonDir.map { listOf(it.file("desugared-library-keep-rules.pro").asFile.readText()) },
        )
    }
}

tasks.register("generateRuntimeKit") {
    group = "build"
    description = "Builds the AutoJs6 Runtime Kit consumed by the standalone APK Builder template plugin."
    dependsOn("assembleInrtRelease", "verifyInrtReleaseNativePageAlignment", buildRuntimeKitDexCompilerAddon)

    val runtimeKitVersionName = versions.appVersionName
    val runtimeKitVersionCode = versions.appVersionCode
    val runtimeKitCompatibilityMinHostVersionCode = providers
        .gradleProperty("autojs.runtimeKit.compatibility.minHostVersionCode")
        .map { value ->
            value.toIntOrNull()
                ?: throw IllegalArgumentException("Invalid Runtime Kit minimum host versionCode: $value")
        }
        .orElse(runtimeKitVersionCode)
    val runtimeKitCompatibilityMaxHostVersionCode = providers
        .gradleProperty("autojs.runtimeKit.compatibility.maxHostVersionCode")
        .map { value ->
            value.toIntOrNull()
                ?: throw IllegalArgumentException("Invalid Runtime Kit maximum host versionCode: $value")
        }
        .orElse(runtimeKitVersionCode)
    val runtimeKitAllowPatchVersionMismatch = providers
        .gradleProperty("autojs.runtimeKit.compatibility.allowPatchVersionMismatch")
        .map { value ->
            when (value.trim().lowercase()) {
                "true", "1", "yes", "on" -> true
                "false", "0", "no", "off" -> false
                else -> throw IllegalArgumentException(
                    "Invalid Runtime Kit allowPatchVersionMismatch value: $value"
                )
            }
        }
        .orElse(false)
    val normalizedRuntimeKitVersion = normalizeRuntimeKitVersion(runtimeKitVersionName)
    val runtimeKitGitSha = providers.gradleProperty("autojs.git.sha")
        .orElse(providers.environmentVariable("GITHUB_SHA"))
        .orElse("local")
    val runtimeKitSourceRepository = providers.environmentVariable("GITHUB_REPOSITORY")
        .orElse("local")
    val runtimeKitGithubRunId = providers.environmentVariable("GITHUB_RUN_ID")
        .orElse("")
    val runtimeKitVariants = linkedMapOf(
        "universal" to listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86"),
        "arm64-v8a" to listOf("arm64-v8a"),
        "armeabi-v7a" to listOf("armeabi-v7a"),
        "x86_64" to listOf("x86_64"),
        "x86" to listOf("x86"),
    )
    val runtimeKitTemplateApks = runtimeKitVariants.keys.associateWith { variant ->
        layout.buildDirectory.file(
            "outputs/apk/inrt/release/inrt-v$normalizedRuntimeKitVersion-$variant.apk"
        )
    }
    val runtimeApiSourceRoots = listOf(
        rootDir.resolve("app/src/main/assets/declarations"),
        rootDir.resolve("app/src/main/assets/modules"),
        rootDir.resolve("app/src/main/java/org/autojs/autojs/runtime/api"),
        rootDir.resolve("plugin-api/apk-builder-template/src/main"),
        rootDir.resolve("plugin-api/common-plugin-api/src/main"),
    )
    val runtimeKitOutputDir = layout.buildDirectory.dir("runtime-kit")
    outputs.dir(runtimeKitOutputDir)
    inputs.property("runtimeKitVersionName", runtimeKitVersionName)
    inputs.property("runtimeKitVersionCode", runtimeKitVersionCode)
    inputs.property("runtimeKitCompatibilityMinHostVersionCode", runtimeKitCompatibilityMinHostVersionCode)
    inputs.property("runtimeKitCompatibilityMaxHostVersionCode", runtimeKitCompatibilityMaxHostVersionCode)
    inputs.property("runtimeKitAllowPatchVersionMismatch", runtimeKitAllowPatchVersionMismatch)
    inputs.property("runtimeKitGitSha", runtimeKitGitSha)
    inputs.property("runtimeKitSourceRepository", runtimeKitSourceRepository)
    inputs.property("runtimeKitGithubRunId", runtimeKitGithubRunId)
    inputs.files(runtimeKitTemplateApks.values)
    inputs.files(runtimeApiSourceRoots)
    inputs.file(projectDir.resolve("src/main/assets/default_key_store.bks"))
    inputs.dir(runtimeKitDexCompilerAddonDir).withPropertyName("dexCompilerAddon")
    val dexCompilerAddonLibraryNotation = libs.r8.get().let { "${it.module}:${it.versionConstraint.requiredVersion}" }
    val dexCompilerAddonDesugarNotation = libs.desugar.get().let { "${it.module}:${it.versionConstraint.requiredVersion}" }
    val dexCompilerAddonMinApi = versions.sdkVersionMin

    doLast {
        val versionName = runtimeKitVersionName
        val versionCode = runtimeKitVersionCode
        val minHostVersionCode = runtimeKitCompatibilityMinHostVersionCode.get()
        val maxHostVersionCode = runtimeKitCompatibilityMaxHostVersionCode.get()
        val allowPatchVersionMismatch = runtimeKitAllowPatchVersionMismatch.get()
        require(minHostVersionCode > 0) {
            "Runtime Kit minimum host versionCode must be positive: $minHostVersionCode"
        }
        require(maxHostVersionCode >= minHostVersionCode) {
            "Runtime Kit host compatibility range is invalid: $minHostVersionCode..$maxHostVersionCode"
        }
        require(versionCode in minHostVersionCode..maxHostVersionCode) {
            "Runtime Kit built-for host $versionCode is outside its compatibility range " +
                    "$minHostVersionCode..$maxHostVersionCode"
        }
        require(minHostVersionCode == maxHostVersionCode || allowPatchVersionMismatch) {
            "A widened Runtime Kit host range requires allowPatchVersionMismatch=true: " +
                    "$minHostVersionCode..$maxHostVersionCode"
        }
        val normalizedVersion = normalizedRuntimeKitVersion
        val gitSha = runtimeKitGitSha.get()

        val defaultKeyStore = projectDir.resolve("src/main/assets/default_key_store.bks")
        require(defaultKeyStore.isFile) {
            "Missing default key store: $defaultKeyStore"
        }

        val outputRoot = runtimeKitOutputDir.get().asFile
        project.delete(outputRoot)
        outputRoot.mkdirs()

        val runtimeApiEntries = collectSourceDigestEntries(
            rootDir = rootDir,
            relativePaths = listOf(
                "app/src/main/assets/declarations",
                "app/src/main/assets/modules",
                "app/src/main/java/org/autojs/autojs/runtime/api",
                "plugin-api/apk-builder-template/src/main",
                "plugin-api/common-plugin-api/src/main",
            ),
        )
        val runtimeApiHash = combinedDigest(runtimeApiEntries)

        // The dex-compiler add-on, shared by every variant (P2.4); its files are checked against each template below.
        // zh-CN: dex-compiler 附加件, 各变体共用 (P2.4); 下面逐个模板核对.
        val addonRoot = runtimeKitDexCompilerAddonDir.get().asFile
        val addonFilesDir = addonRoot.resolve("addon")
        val addonDexFiles = addonFilesDir.listFiles { file -> file.name.matches(Regex("classes\\d*\\.dex")) }.orEmpty()
            .sortedBy { it.name.removePrefix("classes").removeSuffix(".dex").ifEmpty { "1" }.toInt() }
        require(addonDexFiles.isNotEmpty()) { "Missing dex files of the dex-compiler add-on: $addonFilesDir" }
        val addonResources = addonFilesDir.walkTopDown()
            .filter { it.isFile && it !in addonDexFiles }
            .map { it.relativeTo(addonFilesDir).invariantSeparatorsPath }
            .sorted()
            .toList()
        val addonDexNames = addonDexFiles.map { readDexNames(it.readBytes()) }
        val addonClasses = addonDexNames.flatMapTo(HashSet()) { it.classes }
        require("Lcom/android/tools/r8/D8;" in addonClasses) { "The dex-compiler add-on does not define com.android.tools.r8.D8" }
        val addonKeepRules = readDesugaredLibraryKeepRules(addonRoot.resolve("desugared-library-keep-rules.pro").readText())

        runtimeKitVariants.forEach { (variantSlug, supportedAbis) ->
            val templateApk = runtimeKitTemplateApks.getValue(variantSlug).get().asFile
            require(templateApk.isFile) {
                "Missing INRT $variantSlug APK: $templateApk"
            }

            val variantName = "inrt-$variantSlug"
            val supportedAbisJson = supportedAbis.joinToString(prefix = "[", postfix = "]") {
                it.toJsonLiteral()
            }
            val kitBaseName = "autojs6-runtime-kit-v$normalizedVersion+$versionCode-$variantSlug"
            val kitDir = outputRoot.resolve(kitBaseName)
            kitDir.mkdirs()

            val templateOut = kitDir.resolve("template.apk")
            templateApk.copyTo(templateOut, overwrite = true)
            val templateSha256 = templateOut.sha256String()
            kitDir.resolve("template.apk.sha256").writeText("$templateSha256\n", Charsets.UTF_8)

            val defaultKeyStoreOut = kitDir.resolve("default_key_store.bks")
            defaultKeyStore.copyTo(defaultKeyStoreOut, overwrite = true)
            val defaultKeyStoreSha256 = defaultKeyStoreOut.sha256String()
            kitDir.resolve("default_key_store.bks.sha256").writeText("$defaultKeyStoreSha256\n", Charsets.UTF_8)

            writePublicApiText(kitDir.resolve("public-api.txt"), runtimeApiEntries)

            val scriptEngineEntries = collectZipDigestEntries(templateOut) { name ->
                name.matches(Regex("classes\\d*\\.dex")) ||
                        name == "assets/init.js" ||
                        name.startsWith("assets/modules/") ||
                        name.startsWith("assets/declarations/")
            }
            val scriptEngineHash = combinedDigest(scriptEngineEntries)

            val resourceContractEntries = collectZipDigestEntries(templateOut) { name ->
                name == "AndroidManifest.xml" ||
                        name == "resources.arsc" ||
                        name == "assets/init.js" ||
                        name.startsWith("res/")
            }
            val resourcesContractHash = combinedDigest(resourceContractEntries)

            val assetEntries = collectZipDigestEntries(templateOut) { name ->
                name.startsWith("assets/")
            }
            writeDigestManifestJson(kitDir.resolve("assets-manifest.json"), "template-assets", assetEntries)

            val nativeLibEntries = collectZipDigestEntries(templateOut) { name ->
                name.startsWith("lib/") && name.endsWith(".so")
            }
            val nativeLibManifestHash = combinedDigest(nativeLibEntries)
            writeDigestManifestJson(kitDir.resolve("native-libs.json"), "template-native-libs", nativeLibEntries)

            // The template must not carry R8 already, nor any class or Java resource of the add-on, and its desugared
            // library must hold what the add-on calls (the keep rules given to L8); then the plugin can append the add-on.
            // zh-CN: 模板不能已带 R8, 也不能含附加件的任何类或 Java 资源, 其脱糖库要含附加件调用的部分 (交给 L8 的 keep 规则); 这样插件才能接上附加件.
            val templateDexNames = readApkDexNames(templateOut)
            val templateClasses = templateDexNames.flatMapTo(HashSet()) { it.classes }
            val duplicateClasses = templateClasses.intersect(addonClasses)
            require(duplicateClasses.isEmpty()) {
                "INRT $variantSlug template already defines ${duplicateClasses.size} classes of the dex-compiler add-on, " +
                        "e.g. ${duplicateClasses.sorted().take(5)}"
            }
            ZipFile(templateOut).use { zip ->
                val clashes = addonResources.filter { zip.getEntry(it) != null }
                require(clashes.isEmpty()) { "INRT $variantSlug template already has the add-on resources $clashes" }
            }
            val templateMembers = HashMap<String, MutableSet<String>>()
            val templateSuperclasses = HashMap<String, String>()
            templateDexNames.forEach { names ->
                names.members.forEach { (owner, members) -> templateMembers.getOrPut(owner, ::HashSet) += members }
                templateSuperclasses += names.superclasses
            }
            // A member may come from a superclass (NoSuchFileException.getFile is FileSystemException's).
            // zh-CN: 成员可能来自父类 (NoSuchFileException.getFile 属于 FileSystemException).
            fun hasMember(owner: String, member: String): Boolean =
                generateSequence(owner) { templateSuperclasses[it] }.take(32).any { member in templateMembers[it].orEmpty() }
            val missingDesugared = addonKeepRules.flatMap { (owner, members) ->
                when {
                    owner !in templateClasses -> listOf(owner)
                    else -> members.filterNot { hasMember(owner, it) }.map { "$owner->$it" }
                }
            }
            require(missingDesugared.isEmpty()) {
                "INRT $variantSlug template lacks desugared library parts the dex-compiler add-on calls " +
                        "(l8DexDesugarLibInrtRelease keep rules): ${missingDesugared.take(10)}"
            }
            val addonOutDir = kitDir.resolve("addons/$runtimeKitDexCompilerAddonId")
            addonFilesDir.copyRecursively(addonOutDir, overwrite = true)
            val addonDexEntries = addonDexFiles.map { file ->
                val copied = addonOutDir.resolve(file.name)
                RuntimeKitDigestEntry(file.name, copied.length(), copied.sha256String())
            }
            val addonResourceEntries = addonResources.map { path ->
                val copied = addonOutDir.resolve(path)
                RuntimeKitDigestEntry(path, copied.length(), copied.sha256String())
            }
            fun StringBuilder.appendAddonEntries(name: String, entries: List<RuntimeKitDigestEntry>, last: Boolean) {
                appendLine("      \"$name\": [")
                entries.forEachIndexed { index, entry ->
                    append("        {\"path\": ${entry.path.toJsonLiteral()}, \"sizeBytes\": ${entry.sizeBytes}, ")
                    append("\"sha256\": ${entry.sha256.toJsonLiteral()}}")
                    appendLine(if (index != entries.lastIndex) "," else "")
                }
                appendLine(if (last) "      ]" else "      ],")
            }
            val addonsJson = buildString {
                appendLine("  \"addons\": [")
                appendLine("    {")
                appendLine("      \"id\": ${runtimeKitDexCompilerAddonId.toJsonLiteral()},")
                appendLine("      \"directory\": ${"addons/$runtimeKitDexCompilerAddonId".toJsonLiteral()},")
                appendLine("      \"library\": ${dexCompilerAddonLibraryNotation.toJsonLiteral()},")
                appendLine("      \"desugaredLibrary\": ${dexCompilerAddonDesugarNotation.toJsonLiteral()},")
                appendLine("      \"minSdk\": $dexCompilerAddonMinApi,")
                appendLine("      \"classCount\": ${addonClasses.size},")
                appendAddonEntries("dexFiles", addonDexEntries, last = false)
                appendAddonEntries("resources", addonResourceEntries, last = true)
                appendLine("    }")
                appendLine("  ]")
            }

            val apkBuilderProtocolVersion = 2
            val remoteBuildProtocolVersion = 3
            val runtimeKitId = "autojs6-runtime-v$versionName+$versionCode-$gitSha-$variantSlug"

            kitDir.resolve("build-contract.json").writeText(
                buildString {
                    appendLine("{")
                    appendLine("  \"schemaVersion\": 1,")
                    appendLine("  \"apkBuilderProtocolVersion\": $apkBuilderProtocolVersion,")
                    appendLine("  \"remoteBuildProtocolVersion\": $remoteBuildProtocolVersion,")
                    appendLine("  \"runtimeApiLevel\": $versionCode,")
                    appendLine("  \"runtimeApiHash\": ${runtimeApiHash.toJsonLiteral()},")
                    appendLine("  \"scriptEngineHash\": ${scriptEngineHash.toJsonLiteral()},")
                    appendLine("  \"resourcesContractHash\": ${resourcesContractHash.toJsonLiteral()},")
                    appendLine("  \"nativeLibPageAlignment\": 16384,")
                    appendLine("  \"nativeLibManifestHash\": ${nativeLibManifestHash.toJsonLiteral()}")
                    appendLine("}")
                },
                Charsets.UTF_8,
            )

            kitDir.resolve("runtime-kit.json").writeText(
                buildString {
                    appendLine("{")
                    appendLine("  \"schemaVersion\": 1,")
                    appendLine("  \"runtimeKitId\": ${runtimeKitId.toJsonLiteral()},")
                    appendLine("  \"host\": {")
                    appendLine("    \"packageName\": ${globalApplicationId.toJsonLiteral()},")
                    appendLine("    \"versionName\": ${versionName.toJsonLiteral()},")
                    appendLine("    \"versionCode\": $versionCode,")
                    appendLine("    \"gitSha\": ${gitSha.toJsonLiteral()}")
                    appendLine("  },")
                    appendLine("  \"template\": {")
                    appendLine("    \"fileName\": \"template.apk\",")
                    appendLine("    \"packageName\": ${("$globalApplicationId.$flavorNameInrt").toJsonLiteral()},")
                    appendLine("    \"sha256\": ${templateSha256.toJsonLiteral()},")
                    appendLine("    \"sizeBytes\": ${templateOut.length()},")
                    appendLine("    \"variant\": ${variantName.toJsonLiteral()},")
                    appendLine("    \"supportedAbis\": $supportedAbisJson")
                    appendLine("  },")
                    appendLine("  \"defaultKeyStore\": {")
                    appendLine("    \"fileName\": \"default_key_store.bks\",")
                    appendLine("    \"sha256\": ${defaultKeyStoreSha256.toJsonLiteral()},")
                    appendLine("    \"sizeBytes\": ${defaultKeyStoreOut.length()}")
                    appendLine("  },")
                    appendLine("  \"contract\": {")
                    appendLine("    \"apkBuilderProtocolVersion\": $apkBuilderProtocolVersion,")
                    appendLine("    \"remoteBuildProtocolVersion\": $remoteBuildProtocolVersion,")
                    appendLine("    \"runtimeApiLevel\": $versionCode,")
                    appendLine("    \"runtimeApiHash\": ${runtimeApiHash.toJsonLiteral()},")
                    appendLine("    \"scriptEngineHash\": ${scriptEngineHash.toJsonLiteral()},")
                    appendLine("    \"resourcesContractHash\": ${resourcesContractHash.toJsonLiteral()},")
                    appendLine("    \"nativeLibPageAlignment\": 16384,")
                    appendLine("    \"nativeLibManifestHash\": ${nativeLibManifestHash.toJsonLiteral()}")
                    appendLine("  },")
                    appendLine("  \"compatibility\": {")
                    appendLine("    \"minHostVersionCode\": $minHostVersionCode,")
                    appendLine("    \"maxHostVersionCode\": $maxHostVersionCode,")
                    appendLine("    \"allowPatchVersionMismatch\": $allowPatchVersionMismatch")
                    appendLine("  },")
                    append(addonsJson)
                    appendLine("}")
                },
                Charsets.UTF_8,
            )

            kitDir.resolve("provenance.json").writeText(
                buildString {
                    appendLine("{")
                    appendLine("  \"schemaVersion\": 1,")
                    appendLine("  \"sourceRepository\": ${runtimeKitSourceRepository.get().toJsonLiteral()},")
                    appendLine("  \"gitSha\": ${gitSha.toJsonLiteral()},")
                    appendLine("  \"githubRunId\": ${runtimeKitGithubRunId.get().toJsonLiteral()},")
                    appendLine("  \"templateApkSource\": ${templateApk.relativeTo(projectDir).invariantSeparatorsPath.toJsonLiteral()}")
                    appendLine("}")
                },
                Charsets.UTF_8,
            )

            val zipFile = outputRoot.resolve("$kitBaseName.zip")
            if (zipFile.exists()) {
                zipFile.delete()
            }
            ZipOutputStream(zipFile.outputStream().buffered()).use { zip ->
                kitDir.walkTopDown()
                    .filter { it.isFile }
                    .sortedBy { it.relativeTo(kitDir).invariantSeparatorsPath }
                    .forEach { file ->
                        val entryName = file.relativeTo(kitDir).invariantSeparatorsPath
                        zip.putNextEntry(ZipEntry(entryName))
                        file.inputStream().use { input -> input.copyTo(zip) }
                        zip.closeEntry()
                    }
            }

            println("Runtime Kit directory: $kitDir")
            println("Runtime Kit archive: $zipFile")
        }
    }
}

tasks {
    withType(JavaCompile::class.java) {
        options.encoding = "UTF-8"

        // @Hint by SuperMonster003 on May 18, 2022.
        //  ! Comment or remove this option if you are tired of plenty of warnings. :)
        //  ! zh-CN: 注释或移除此选项可避免过多警告消息造成的困扰. [笑脸符号]
        // options.compilerArgs.addAll(listOf("-Xlint:deprecation", "-Xlint:unchecked"))
    }

    matching {
        it.name in setOf(
            "lintVitalAnalyzeAppRelease",
            "lintVitalAnalyzeInrtRelease",
        )
    }.configureEach {
        enabled = sdkLintVerification
    }

    matching {
        it.name in setOf(
            "lintVitalAnalyzeAppRelease",
            "lintVitalReportAppRelease",
            "lintVitalAppRelease",
        )
    }.configureEach {
        onlyIf { sdkLintVerification || !apkBuilderTemplateDistributionRequested.get() }
    }

    val openCvSeparationTasks = listOf(
        "AppDebug" to "app/debug",
        "AppRelease" to "app/release",
    ).map { (variantTitle, outputPath) ->
        register("verifyOpenCvPluginSeparation$variantTitle") {
            group = "verification"
            description = "Verifies that $variantTitle host APKs use the external OpenCV runtime"
            dependsOn("assemble$variantTitle")
            inputs.file(openCvJavaApiAar)

            doLast {
                verifyOpenCvPluginSeparation(
                    apkDirectory = layout.buildDirectory.dir("outputs/apk/$outputPath").get().asFile,
                    javaApiAar = openCvJavaApiAar,
                    nativeLibraryFileName = openCvNativeLibraryFileName,
                )
            }
        }
    }

    register("verifyOpenCvPluginSeparation") {
        group = "verification"
        description = "Verifies that debug and release host APKs do not package OpenCV JNI"
        dependsOn(openCvSeparationTasks)
    }

    val imageQuantSeparationTasks = listOf(
        "AppDebug" to "app/debug",
        "AppRelease" to "app/release",
    ).map { (variantTitle, outputPath) ->
        register("verifyImageQuantPluginSeparation$variantTitle") {
            group = "verification"
            description = "Verifies that $variantTitle host APKs use the external Image Quantization runtime"
            dependsOn("assemble$variantTitle")

            doLast {
                verifyImageQuantPluginSeparation(
                    apkDirectory = layout.buildDirectory.dir("outputs/apk/$outputPath").get().asFile,
                    nativeLibraryFileName = imageQuantNativeLibraryFileName,
                )
            }
        }
    }

    register("verifyImageQuantPluginSeparation") {
        group = "verification"
        description = "Verifies that debug and release host APKs do not package Image Quantization JNI or libpng"
        dependsOn(imageQuantSeparationTasks)
    }

    val offlineDocsSeparationTasks = listOf(
        "AppDebug" to "app/debug",
        "AppRelease" to "app/release",
    ).map { (variantTitle, outputPath) ->
        register("verifyOfflineDocsPluginSeparation$variantTitle") {
            group = "verification"
            description = "Verifies that $variantTitle host APKs use the external Offline Docs plugin"
            dependsOn("assemble$variantTitle")

            doLast {
                verifyOfflineDocsPluginSeparation(
                    apkDirectory = layout.buildDirectory.dir("outputs/apk/$outputPath").get().asFile,
                )
            }
        }
    }

    register("verifyOfflineDocsPluginSeparation") {
        group = "verification"
        description = "Verifies that debug and release host APKs do not package Offline Docs assets"
        dependsOn(offlineDocsSeparationTasks)
    }

    register<Copy>("appendDigestToReleasedFiles") {
        description = "Appends CRC32 digest to release APK filenames for integrity verification"
        releaseFlavorNames.forEach { flavorName ->
            val src = "$flavorName/$buildTypeRelease"
            val dst = "${src}s"

            if (!file(src).isDirectory) {
                return@forEach
            }

            from(src); into(dst); include("*.$apkFileExtension")

            rename { name ->
                utils.digestCRC32(file("${src}/$name")).let { digest ->
                    name.replace(Regex("^(.+?)(\\.$apkFileExtension)$"), "$1-$digest$2")
                }
            }

            doLast { println("Destination: ${file(dst)}") }
        }
    }
}

versions.handleIfNeeded(project, flavorNameApp, buildTypeNames)
