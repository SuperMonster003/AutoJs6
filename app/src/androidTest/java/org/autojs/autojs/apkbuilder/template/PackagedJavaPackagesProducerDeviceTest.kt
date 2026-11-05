package org.autojs.autojs.apkbuilder.template

import android.os.Build
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.apkbuilder.ApkBuildLibrary
import org.autojs.autojs.project.ProjectConfig
import org.autojs.plugin.apkbuilder.template.ApkBuildResult
import org.autojs.plugin.apkbuilder.template.ApkBuilderTemplatePluginIds
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/**
 * Opt-in producer for Java Libraries roadmap P2.3 (`tools/augment/device_packaged_java_packages_check.py` drives it): builds
 * packaged apps whose scripts use the Java packages of the Java Libraries and Pinyin4j plugins with the real APK Builder
 * plugin, keeps them in the external files directory and logs, per app, the payloads under `assets/java-packages` (entries,
 * dex files, excluded entries, SHA-256 against the descriptor) and the notices of the success dialog. Which plugins the
 * build can carry depends on the plugins on the device; the driver installs or removes them between runs.
 *
 * Apps: a uses the three Java Libraries packages by name (the scan), b reaches them through computed names and checks
 * "Java Libraries" in the libraries, c is a with the plugin missing when it is built, d uses Pinyin4j by name.
 *
 * zh-CN: Java Libraries ROADMAP P2.3 的按需生产者 (由 `tools/augment/device_packaged_java_packages_check.py` 驱动): 用真实的 APK Builder
 * 插件打包应用, 脚本使用 Java Libraries 与 Pinyin4j 插件的 Java 包, 产物留在外部文件目录, 每个应用记录 `assets/java-packages` 下的载荷
 * (条目, dex 文件, 排除项, 与说明对照的 SHA-256) 与成功对话框的提示. 构建能带入哪些插件取决于设备上的插件, 由驱动脚本在两次运行之间安装或卸载.
 * 应用: a 按名字使用 Java Libraries 的三个包 (扫描), b 经拼接名字使用并在 "库" 中勾选 "Java Libraries", c 同 a 但构建时插件缺失,
 * d 按名字使用 Pinyin4j.
 */
@RunWith(AndroidJUnit4::class)
class PackagedJavaPackagesProducerDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun producesPackagedApps() {
        val arguments = InstrumentationRegistry.getArguments()
        assumeTrue("Opt-in; pass -e $ARG_APPS a,b,d", !arguments.getString(ARG_APPS).isNullOrBlank())
        val apps = arguments.getString(ARG_APPS)!!.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val externalFiles = requireNotNull(context.getExternalFilesDir(null))
        val root = File(context.cacheDir, "jp2-sources").apply { deleteRecursively() }
        try {
            apps.forEach { app ->
                val source = File(root, app).apply { check(mkdirs()) }
                val output = File(externalFiles, "jp2-$app.apk").apply { delete() }
                val config = ProjectConfig()
                    .setName("JP2 ${app.uppercase()}")
                    .setPackageName("$PACKAGE_PREFIX$app")
                    .setVersionName("1.0.0")
                    .setVersionCode(1)
                    .setMainScriptFileName("main.js")
                    .setProjectType("rhino")
                    .setSourcePath(source.absolutePath)
                    .setAbis(listOf(Build.SUPPORTED_ABIS.first()))
                    .setLibs(if (app == APP_SELECTED) listOf(ApkBuildLibrary.JAVA_LIBRARIES.label) else emptyList())
                    .setPermissions(emptyList())
                File(source, "project.json").writeText(config.toJson(false), Charsets.UTF_8)
                File(source, "main.js").writeText(script(app), Charsets.UTF_8)
                val outcome = RemoteApkBuildClient.buildBlocking(
                    context = context,
                    projectConfig = config,
                    outApk = output,
                    cancelSignal = AtomicBoolean(false),
                    preferredPluginPackageName = ApkBuilderTemplatePluginIds.PACKAGE_NAME,
                )
                assertEquals("$app: ${outcome.errors}", ApkBuildResult.STATUS_OK, outcome.status)
                val (files, payloads) = ZipFile(output).use { zip -> inspect(zip) }
                Log.i(TAG, "$MARK app=$app bytes=${output.length()} files=${JSONArray(files)} payloads=$payloads")
                Log.i(TAG, "$NOTICES_MARK app=$app notices=${JSONArray(outcome.notices)}")
            }
        } finally {
            root.deleteRecursively()
        }
    }

    /**
     * The files under `assets/java-packages/` of a built app, and per descriptor what its payload holds.
     * zh-CN: 构建产物 `assets/java-packages/` 下的文件, 以及每份说明对应载荷的内容.
     */
    private fun inspect(zip: ZipFile): Pair<List<String>, JSONArray> {
        val files = zip.entries().asSequence().map { it.name }.filter { it.startsWith(ASSETS) && !it.endsWith("/") }.map { it.removePrefix(ASSETS) }.sorted().toList()
        val payloads = JSONArray()
        files.filter { it.endsWith(".json") }.forEach { name ->
            val descriptor = JSONObject(zip.getInputStream(zip.getEntry(ASSETS + name)).use { it.readBytes() }.decodeToString())
            val packageName = descriptor.getString("packageName")
            val bytes = zip.getEntry("$ASSETS$packageName.zip")?.let { entry -> zip.getInputStream(entry).use { it.readBytes() } }
            val entries = mutableListOf<String>()
            bytes?.let { ZipInputStream(ByteArrayInputStream(it)).use { stream -> generateSequence { stream.nextEntry }.forEach { entry -> entries += entry.name } } }
            val sha256 = bytes?.let { MessageDigest.getInstance("SHA-256").digest(it).joinToString("") { b -> "%02x".format(b) } }
            payloads.put(JSONObject().apply {
                put("pkg", packageName)
                put("versionCode", descriptor.getLong("versionCode"))
                put("versionName", descriptor.getString("versionName"))
                put("exports", descriptor.getJSONArray("exports"))
                put("size", bytes?.size ?: -1)
                put("sizeOk", bytes != null && descriptor.getLong("size") == bytes.size.toLong())
                put("shaOk", sha256 != null && sha256 == descriptor.getString("sha256"))
                put("entries", entries.size)
                put("dex", entries.count { DEX.matches(it) })
                put("forbidden", JSONArray(entries.filter { isForbidden(it) }.take(5)))
                put("pinyindb", entries.count { it.startsWith("pinyindb/") })
                put("sorted", entries == entries.sorted())
            })
        }
        return files to payloads
    }

    private fun isForbidden(name: String) = name.startsWith("res/") || name.startsWith("assets/") || name.startsWith("lib/") ||
            name == "AndroidManifest.xml" || name == "resources.arsc" || name == "META-INF/MANIFEST.MF" ||
            SIGNATURE.matches(name)

    private fun script(app: String): String {
        if (app == APP_PINYIN4J) return PRELUDE + PINYIN4J_PROBES
        val names = if (app == APP_SELECTED) COMPUTED else STATIC
        return PRELUDE + names.entries.fold(JAVA_LIBRARIES_PROBES) { text, (key, value) -> text.replace(key, value) }
    }

    private companion object {
        const val TAG = "PackagedJavaPackagesProducer"
        const val MARK = "JP2_PRODUCER"
        const val NOTICES_MARK = "JP2_NOTICES"
        const val ARG_APPS = "autojs.jp2.apps"
        const val APP_SELECTED = "b"
        const val APP_PINYIN4J = "d"
        const val PACKAGE_PREFIX = "org.autojs.autojs6.jp2"
        const val ASSETS = "assets/java-packages/"
        val DEX = Regex("""classes\d*\.dex""")
        val SIGNATURE = Regex("""META-INF/[^/]+\.(SF|RSA|DSA|EC)|META-INF/SIG-[^/]*""")

        // The packages by name (the scan finds them) or through computed names (only the checkbox carries them).
        // zh-CN: 按名字引用包 (扫描能找到), 或经拼接名字引用 (只有勾选能带入).
        val STATIC = mapOf("LANG3" to "org.apache.commons.lang3", "COMMONS_IO" to "org.apache.commons.io", "JACKSON" to "com.fasterxml.jackson")
        val COMPUTED = mapOf(
            "LANG3" to "pkg('org', 'apache', 'commons', 'lang3')",
            "COMMONS_IO" to "pkg('org', 'apache', 'commons', 'io')",
            "JACKSON" to "pkg('com', 'fasterxml', 'jackson')",
        )

        val PRELUDE = """
            var results = {};
            function probe(name, fn) {
                try {
                    results[name] = 'ok ' + fn();
                } catch (e) {
                    results[name] = 'throws | ' + String(e && e.message || e);
                }
            }
            function pkg() {
                var p = Packages;
                for (var i = 0; i < arguments.length; i++) p = p[arguments[i]];
                return p;
            }
            // Where a class came from: the payload the app carries, or the installed plugin.
            function where(clazz, plugin) {
                var loader = String(clazz.getClassLoader());
                if (loader.indexOf('dalvik.system.DexClassLoader') === 0 && loader.indexOf('/no_backup/java-packages/' + plugin + '.zip') >= 0) return 'packaged';
                if (loader.indexOf('dalvik.system.PathClassLoader') === 0 && loader.indexOf('/base.apk') >= 0) return 'installed';
                return 'other ' + loader.slice(0, 160);
            }
            // The extracted payload: whether it exists and whether it can be written.
            function copy(plugin) {
                var file = new java.io.File(context.getNoBackupFilesDir(), 'java-packages/' + plugin + '.zip');
                return [file.exists(), file.canWrite()].join(' ');
            }
        """.trimIndent() + "\n"

        // The probes catch their errors; the guidance for a missing plugin is printed only after an uncaught error, so the
        // script ends with one call outside a probe and marks the end it reaches when the call works.
        // zh-CN: 探针捕获各自的错误; 缺少插件的指引只在未捕获的错误之后打印, 因此脚本最后在探针之外调用一次, 调用成功时输出结束标记.
        const val UNCAUGHT = "%s;\nconsole.log('JP2_END');"

        val JAVA_LIBRARIES_PROBES = """
            var PLUGIN = 'io.github.supermonster003.autojs6.plugin.java.libraries';
            probe('lang3', function () { return String(LANG3.StringUtils.abbreviate('abcdefgh', 6)); });
            probe('io', function () {
                var bytes = new java.lang.String('hello io').getBytes('UTF-8');
                return String(COMMONS_IO.IOUtils.toString(new java.io.ByteArrayInputStream(bytes), 'UTF-8'));
            });
            probe('jackson', function () {
                var mapper = new JACKSON.databind.ObjectMapper();
                var map = new java.util.LinkedHashMap();
                map.put('k', 'v');
                var text = String(mapper.writeValueAsString(map));
                return text + ' ' + mapper.readValue(text, java.util.Map).get('k');
            });
            probe('loader', function () { return where(new JACKSON.databind.ObjectMapper().getClass(), PLUGIN); });
            probe('copy', function () { return copy(PLUGIN); });
            console.log('JP2_RESULT ' + JSON.stringify(results));
            UNCAUGHT
        """.trimIndent().replace("UNCAUGHT", UNCAUGHT.format("LANG3.StringUtils.isBlank('')")) + "\n"

        // The pinyin data is a Java resource of the payload (pinyindb/), read through the class loader.
        // zh-CN: 拼音数据是载荷中的 Java 资源 (pinyindb/), 经类加载器读取.
        val PINYIN4J_PROBES = """
            var PLUGIN = 'io.github.supermonster003.autojs6.plugin.pinyin4j';
            probe('pinyin', function () { return String(net.sourceforge.pinyin4j.PinyinHelper.toHanyuPinyinStringArray(0x6c49)[0]); });
            probe('format', function () {
                var format = new net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat();
                format.setToneType(net.sourceforge.pinyin4j.format.HanyuPinyinToneType.WITHOUT_TONE);
                return String(net.sourceforge.pinyin4j.PinyinHelper.toHanyuPinyinStringArray(0x4e2d, format)[0]);
            });
            probe('loader', function () { return where(new net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat().getClass(), PLUGIN); });
            probe('copy', function () { return copy(PLUGIN); });
            console.log('JP2_RESULT ' + JSON.stringify(results));
            UNCAUGHT
        """.trimIndent().replace("UNCAUGHT", UNCAUGHT.format("net.sourceforge.pinyin4j.PinyinHelper.toHanyuPinyinStringArray(0x4e2d)")) + "\n"
    }

}
