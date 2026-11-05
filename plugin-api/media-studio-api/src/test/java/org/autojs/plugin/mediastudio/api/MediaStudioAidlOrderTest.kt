package org.autojs.plugin.mediastudio.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Freezes the transaction order of contract version 1: Binder transaction codes follow the declaration order, so a
 * method may only ever be appended, never inserted, removed or renamed (3-Slate Studio roadmap D28, appendix C.1).
 *
 * zh-CN: 冻结契约版本 1 的事务顺序: Binder 事务号按声明顺序分配, 因此方法只能追加, 不能插入, 删除或改名 (3-Slate Studio 路线图 D28, 附录 C.1).
 */
class MediaStudioAidlOrderTest {

    @Test
    fun declaredMethodsKeepTheirFrozenOrderAndOnewayFlags() {
        val directory = locateAidlSourceDirectory()
        val actualFileNames = Files.list(directory).use { paths ->
            paths
                .filter { path -> Files.isRegularFile(path) && path.fileName.toString().endsWith(".aidl") }
                .map { path -> path.fileName.toString() }
                .sorted()
                .toList()
        }
        assertEquals(FROZEN.keys.sorted(), actualFileNames)

        FROZEN.forEach { (fileName, expected) ->
            val source = directory.resolve(fileName).toFile().readText(StandardCharsets.UTF_8)
            val declaration = parse(source)
            assertEquals("oneway flag of $fileName", expected.oneway, declaration.oneway)
            assertEquals("method order of $fileName", expected.methods, declaration.methods)
        }
    }

    private fun parse(source: String): Declaration {
        val withoutComments = source
            .replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("//.*"), "")
        val body = withoutComments.substringAfter("{").substringBeforeLast("}")
        val methods = body.split(';')
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }
        val oneway = Regex("\\boneway\\s+interface\\b").containsMatchIn(withoutComments)
        return Declaration(oneway, methods)
    }

    private fun locateAidlSourceDirectory(): Path {
        val candidates = listOf(
            Paths.get("src", "main", "aidl").resolve(AIDL_PACKAGE_PATH),
            Paths.get("plugin-api", "media-studio-api", "src", "main", "aidl").resolve(AIDL_PACKAGE_PATH),
        ).map(Path::toAbsolutePath).map(Path::normalize)
        val directory = candidates.firstOrNull(Files::isDirectory)
        assertTrue("media studio AIDL source directory was not found in $candidates", directory != null)
        return checkNotNull(directory)
    }

    private data class Declaration(val oneway: Boolean, val methods: List<String>)

    private companion object {
        val AIDL_PACKAGE_PATH: Path = Paths.get("org", "autojs", "plugin", "mediastudio", "api")

        val FROZEN = linkedMapOf(
            "IMediaStudioPlugin.aidl" to Declaration(
                oneway = false,
                methods = listOf(
                    "PluginInfo getInfo()",
                    "Bundle getCapabilities()",
                    "int submit(in Bundle request, IMediaStudioCallback callback)",
                    "boolean cancel(int taskId)",
                    "Bundle probe(in Bundle request)",
                    "Bundle listTasks(in Bundle query)",
                ),
            ),
            "IMediaStudioCallback.aidl" to Declaration(
                oneway = true,
                methods = listOf(
                    "void onProgress(int taskId, in Bundle progress)",
                    "void onComplete(int taskId, in Bundle result)",
                    "void onError(int taskId, in Bundle error)",
                ),
            ),
        )
    }
}
