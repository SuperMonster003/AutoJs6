package org.autojs.autojs.inrt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Ownership gate of the manifest (docs/inrt-slim/ROADMAP.md P1.7): every component declared in `src/main/AndroidManifest.xml`
 * reaches the packaged app template, so it must be allowed by `tools/size/inrt-manifest-allowlist.txt` (a section whose name
 * does not start with `extra`). A host-only component belongs in the app flavor manifest `src/app/AndroidManifest.xml`; a
 * component packaged apps need gets a line in the allowlist with its section. The same allowlist drives
 * `tools/size/inrt_manifest_audit.py`, which checks the merged manifest and the APKs.
 * zh-CN: 清单归属门禁 (docs/inrt-slim/ROADMAP.md P1.7): `src/main/AndroidManifest.xml` 里声明的每个组件都会进入打包应用模板, 因此必须被
 * `tools/size/inrt-manifest-allowlist.txt` 允许 (段名不以 `extra` 开头的段). 宿主专用组件应声明在 app 风味清单 `src/app/AndroidManifest.xml`;
 * 打包应用也要用的组件在允许名单里按所属段加一行. 同一份名单也供 `tools/size/inrt_manifest_audit.py` 检查合并清单与 APK.
 */
class ManifestFlavorGuardTest {

    @Test
    fun everyComponentOfTheMainManifestIsAllowedInPackagedApps() {
        val missing = unregistered(components(locate("src/main/AndroidManifest.xml").readText()), allowed(locate("tools/size/inrt-manifest-allowlist.txt").readText()))
        if (missing.isEmpty()) return
        fail(message(missing))
    }

    @Test
    fun hostOnlyDeclarationsStayInTheAppFlavorManifest() {
        // Components of the app flavor manifest must not be declared in main again (a component declared twice keeps the
        // main declaration in packaged apps). zh-CN: app 风味清单里的组件不能在 main 中重复声明 (重复时打包应用仍带着 main 的声明).
        val main = components(locate("src/main/AndroidManifest.xml").readText()).map { it.second }.toSet()
        val app = components(locate("src/app/AndroidManifest.xml").readText()).map { it.second }
        assertEquals(emptyList<String>(), app.filter { it in main })
    }

    @Test
    fun anUnregisteredComponentFails() {
        val manifest = """
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <application>
                    <activity android:name="org.autojs.autojs.inrt.SettingsActivity" />
                    <activity android:name="org.autojs.autojs.ui.example.NewHostPageActivity" />
                    <activity android:name="org.autojs.autojs.ui.main.MainActivity" />
                </application>
            </manifest>
        """.trimIndent()
        val allowlist = """
            [keep: packaged app entries]
            activity org.autojs.autojs.inrt.SettingsActivity
            [extra: host-only declarations]
            activity org.autojs.autojs.ui.main.MainActivity ref=B-launch
        """.trimIndent()
        val missing = unregistered(components(manifest), allowed(allowlist))
        assertEquals(listOf("activity org.autojs.autojs.ui.example.NewHostPageActivity", "activity org.autojs.autojs.ui.main.MainActivity"), missing)
        assertTrue(message(missing).contains("src/app/AndroidManifest.xml"))
    }

    private fun message(missing: List<String>) = buildString {
        appendLine("${missing.size} component(s) of src/main/AndroidManifest.xml are not allowed in packaged apps (docs/inrt-slim/ROADMAP.md P1.7):")
        missing.forEach { appendLine("  $it") }
        appendLine("Host-only components belong in the app flavor manifest app/src/app/AndroidManifest.xml (the class may stay in main);")
        appendLine("a component packaged apps need gets a line in tools/size/inrt-manifest-allowlist.txt.")
        appendLine("zh-CN: 宿主专用组件应声明在 app 风味清单 app/src/app/AndroidManifest.xml (类可以暂留 main); 打包应用也要用的组件在 tools/size/inrt-manifest-allowlist.txt 登记.")
    }

    companion object {

        private const val ANDROID = "http://schemas.android.com/apk/res/android"
        private val KINDS = listOf("activity", "activity-alias", "service", "receiver", "provider")

        /** (kind, name) of the components declared under `application`. zh-CN: `application` 下声明的组件 (类型, 名称). */
        fun components(xml: String): List<Pair<String, String>> {
            val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            val root = factory.newDocumentBuilder().parse(xml.byteInputStream()).documentElement
            val application = root.getElementsByTagName("application").item(0) as? Element ?: return emptyList()
            val children = application.childNodes
            return (0 until children.length).mapNotNull { children.item(it) as? Element }
                .filter { it.tagName in KINDS }
                .map { it.tagName to it.getAttributeNS(ANDROID, "name") }
        }

        /** "kind name" entries of the sections that allow their components. zh-CN: 允许其组件的各段里的 "类型 名称". */
        fun allowed(allowlist: String): Set<String> {
            var allowing = true
            val entries = mutableSetOf<String>()
            allowlist.lineSequence().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.forEach { line ->
                if (line.startsWith("[")) {
                    allowing = !line.removePrefix("[").startsWith("extra")
                    return@forEach
                }
                val parts = line.split(Regex("\\s+"))
                if (allowing && parts.size >= 2 && parts[0] in KINDS) entries += "${parts[0]} ${parts[1]}"
            }
            return entries
        }

        fun unregistered(components: List<Pair<String, String>>, allowed: Set<String>): List<String> =
            components.map { (kind, name) -> "$kind $name" }.filter { it !in allowed }

        private fun locate(relative: String): File =
            listOf(File(relative), File("app", relative), File("..", relative)).firstOrNull(File::isFile)
                ?: error("$relative not found from ${File("").absolutePath}")
    }

}
