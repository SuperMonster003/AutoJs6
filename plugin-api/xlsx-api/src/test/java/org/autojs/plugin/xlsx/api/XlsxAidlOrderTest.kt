package org.autojs.plugin.xlsx.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Freezes the transaction order of the contract (version 1):
 * Binder transaction codes follow the declaration order, so a method may only ever be appended,
 * never inserted, removed, or renamed.
 */
class XlsxAidlOrderTest {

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
            Paths.get("plugin-api", "xlsx-api", "src", "main", "aidl").resolve(AIDL_PACKAGE_PATH),
        ).map(Path::toAbsolutePath).map(Path::normalize)
        val directory = candidates.firstOrNull(Files::isDirectory)
        assertTrue("XLSX AIDL source directory was not found in $candidates", directory != null)
        return checkNotNull(directory)
    }

    private data class Declaration(val oneway: Boolean, val methods: List<String>)

    private companion object {
        val AIDL_PACKAGE_PATH: Path = Paths.get("org", "autojs", "plugin", "xlsx", "api")

        val FROZEN = linkedMapOf(
            "IXlsxPlugin.aidl" to Declaration(
                oneway = false,
                methods = listOf(
                    "PluginInfo getInfo()",
                    "Bundle getCapabilities()",
                    "IXlsxWorkbook open(in ParcelFileDescriptor source, in Bundle options)",
                    "IXlsxWorkbook create(in Bundle options)",
                    "IXlsxWriter createWriter(in ParcelFileDescriptor output, in Bundle options)",
                    "long run(in Bundle request, in ParcelFileDescriptor[] inputs, in ParcelFileDescriptor[] outputs, IXlsxProgressCallback callback)",
                    "void cancel(long opId)",
                    "IXlsxViewerSession openViewer(in ParcelFileDescriptor source, in Bundle options, IXlsxViewerCallback callback)",
                ),
            ),
            "IXlsxWorkbook.aidl" to Declaration(
                oneway = false,
                methods = listOf(
                    "Bundle getInfo()",
                    "Bundle getSheetInfo(in Bundle request)",
                    "Bundle readRows(in Bundle request, in ParcelFileDescriptor fallbackOutput)",
                    "long streamRows(in Bundle request, IXlsxRowCallback callback)",
                    "void ackRows(long opId, int chunkIndex)",
                    "Bundle getCell(in Bundle request)",
                    "Bundle find(in Bundle request)",
                    "Bundle writeRows(in Bundle request, in ParcelFileDescriptor input)",
                    "Bundle setCells(in Bundle request)",
                    "Bundle setStyles(in Bundle request)",
                    "Bundle setSheetProps(in Bundle request)",
                    "Bundle addImage(in Bundle request, in ParcelFileDescriptor image)",
                    "Bundle addRule(in Bundle request)",
                    "Bundle getRules(in Bundle request)",
                    "Bundle clearRules(in Bundle request)",
                    "Bundle sheetOps(in Bundle request)",
                    "Bundle rowColumnOps(in Bundle request)",
                    "Bundle recalc(in Bundle request)",
                    "Bundle planSplit(in Bundle request)",
                    "long split(in Bundle request, in ParcelFileDescriptor[] outputs, IXlsxProgressCallback callback)",
                    "long save(in Bundle request, in ParcelFileDescriptor output, IXlsxProgressCallback callback)",
                    "void close()",
                ),
            ),
            "IXlsxWriter.aidl" to Declaration(
                oneway = false,
                methods = listOf(
                    "Bundle addSheet(in Bundle options)",
                    "Bundle addRows(in Bundle request, in ParcelFileDescriptor input)",
                    "long close(in Bundle request, IXlsxProgressCallback callback)",
                    "void abort()",
                ),
            ),
            "IXlsxViewerSession.aidl" to Declaration(
                oneway = false,
                methods = listOf(
                    "Bundle getState()",
                    "Bundle update(in Bundle request, in ParcelFileDescriptor source)",
                    "void select(in Bundle request)",
                    "void close(in Bundle options)",
                ),
            ),
            "IXlsxProgressCallback.aidl" to Declaration(
                oneway = true,
                methods = listOf(
                    "void onProgress(long opId, in Bundle progress)",
                    "void onComplete(long opId, in Bundle result)",
                    "void onError(long opId, in Bundle error)",
                ),
            ),
            "IXlsxRowCallback.aidl" to Declaration(
                oneway = true,
                methods = listOf(
                    "void onRows(long opId, in Bundle chunk)",
                    "void onEnd(long opId, in Bundle summary)",
                    "void onError(long opId, in Bundle error)",
                ),
            ),
            "IXlsxViewerCallback.aidl" to Declaration(
                oneway = true,
                methods = listOf(
                    "void onSelect(String token, in Bundle event)",
                    "void onClosed(String token, String reason)",
                ),
            ),
        )
    }
}
