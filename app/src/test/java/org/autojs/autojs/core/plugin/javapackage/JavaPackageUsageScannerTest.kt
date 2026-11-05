package org.autojs.autojs.core.plugin.javapackage

import org.autojs.autojs.core.plugin.scriptmodule.ScriptModuleUsageScanner
import org.autojs.autojs.script.EncryptedScriptFileHeader
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Java Libraries roadmap P2.1 (D15, Q2 = a): the exported Java packages the APK builder finds in the scripts of a project.
 * zh-CN: Java Libraries ROADMAP P2.1 (D15, Q2 = a): 打包时在项目脚本中找到的导出 Java 包.
 */
class JavaPackageUsageScannerTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun prefixes(entries: Set<PluginJavaPackageCatalog.Entry>) = entries.map { it.prefix }

    @Test
    fun findsAPackageOnlyAtNameBoundaries() {
        val text = """
            const blank = org.apache.commons.lang3.StringUtils.isBlank('');
            const mapper = new Packages.com.fasterxml.jackson.databind.ObjectMapper();
            importPackage(org.apache.commons.io);
            org.apache.commons.lang3x.Foo;
            xnet.sourceforge.pinyin4j.PinyinHelper;
            net.sourceforge.pinyin4jx.PinyinHelper;
            ${'$'}net.sourceforge.pinyin4j;
            org.apache.commons.lang.StringUtils;
        """.trimIndent()
        assertEquals(listOf("org.apache.commons.lang3", "org.apache.commons.io", "com.fasterxml.jackson"), prefixes(JavaPackageUsageScanner.scan(text)))
        assertEquals(emptyList<String>(), prefixes(JavaPackageUsageScanner.scan("org.apache.commons.lang3_x; com.fasterxml.jacksonx.Foo; org.apache.commons.iox")))
    }

    @Test
    fun countsNamesInCommentsAndStrings() {
        val text = """
            // net.sourceforge.pinyin4j.PinyinHelper is used below
            const name = "org.apache.commons.io.IOUtils";
            /* com.fasterxml.jackson */
        """.trimIndent()
        assertEquals(listOf("net.sourceforge.pinyin4j", "org.apache.commons.io", "com.fasterxml.jackson"), prefixes(JavaPackageUsageScanner.scan(text)))
    }

    @Test
    fun scansTheScriptsOfAProjectLikeTheArchive() {
        val root = temporaryFolder.newFolder("project")
        File(root, "main.js").writeText("importClass(com.fasterxml.jackson.databind.ObjectMapper);")
        File(root, "lib/util.ts").apply { parentFile!!.mkdirs() }.writeText("// net.sourceforge.pinyin4j.PinyinHelper\nexport {};")
        File(root, "notes.txt").writeText("org.apache.commons.lang3.StringUtils")
        File(root, "excluded/skip.js").apply { parentFile!!.mkdirs() }.writeText("org.apache.commons.io.IOUtils.toString(null);")
        File(root, "big.js").writeBytes(ByteArray((ScriptModuleUsageScanner.MAX_FILE_BYTES + 1).toInt()) { ' '.code.toByte() }.also {
            "org.apache.commons.lang3.StringUtils;".toByteArray().copyInto(it)
        })
        File(root, "encrypted.js").outputStream().use { stream ->
            EncryptedScriptFileHeader.writeHeader(stream)
            stream.write("org.apache.commons.lang3.StringUtils;".toByteArray())
        }
        // Catalog order, whatever order the files are read in.
        // zh-CN: 按登记表顺序, 与文件读取顺序无关.
        assertEquals(
            listOf("net.sourceforge.pinyin4j", "com.fasterxml.jackson"),
            prefixes(JavaPackageUsageScanner.scan(root, listOf(File(root, "excluded").canonicalFile))),
        )
        assertEquals(listOf("org.apache.commons.io"), prefixes(JavaPackageUsageScanner.scan(File(root, "excluded/skip.js"))))
        assertEquals(emptyList<String>(), prefixes(JavaPackageUsageScanner.scan(File(root, "encrypted.js"))))
    }

}
