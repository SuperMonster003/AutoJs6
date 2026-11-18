package org.autojs.plugin.pdf.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Freezes the transaction order of contract versions 1 and 2: Binder transaction codes follow the declaration order, so a
 * method may only ever be appended, never inserted, removed, or renamed. Version 2 (roadmap D58) appends
 * `getFormFields` to `IPdfDocument` and leaves the version-1 methods as they were.
 */
class PdfAidlOrderTest {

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
            val v1 = FROZEN_V1.getValue(fileName)
            assertEquals("version-1 methods of $fileName stay a prefix", v1, declaration.methods.take(v1.size))
        }
    }

    @Test
    fun version2OnlyAppendsGetFormFieldsToTheDocument() {
        FROZEN.forEach { (fileName, expected) ->
            val appended = expected.methods.drop(FROZEN_V1.getValue(fileName).size)
            val wanted = if (fileName == "IPdfDocument.aidl") listOf("Bundle getFormFields(in Bundle request)") else emptyList()
            assertEquals("methods version 2 appends to $fileName", wanted, appended)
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
            Paths.get("plugin-api", "pdf-api", "src", "main", "aidl").resolve(AIDL_PACKAGE_PATH),
        ).map(Path::toAbsolutePath).map(Path::normalize)
        val directory = candidates.firstOrNull(Files::isDirectory)
        assertTrue("PDF AIDL source directory was not found in $candidates", directory != null)
        return checkNotNull(directory)
    }

    private data class Declaration(val oneway: Boolean, val methods: List<String>)

    private companion object {
        val AIDL_PACKAGE_PATH: Path = Paths.get("org", "autojs", "plugin", "pdf", "api")

        val FROZEN = linkedMapOf(
            "IPdfPlugin.aidl" to Declaration(
                oneway = false,
                methods = listOf(
                    "PluginInfo getInfo()",
                    "Bundle getCapabilities()",
                    "IPdfDocument open(in ParcelFileDescriptor source, in Bundle options)",
                    "int run(in Bundle request, in ParcelFileDescriptor[] inputs, in ParcelFileDescriptor output, IPdfProgressCallback callback)",
                    "boolean cancel(int opId)",
                    "IPdfViewerSession openViewer(in ParcelFileDescriptor source, in Bundle options, IPdfViewerCallback callback)",
                ),
            ),
            "IPdfDocument.aidl" to Declaration(
                oneway = false,
                methods = listOf(
                    "Bundle getInfo()",
                    "Bundle getOutline()",
                    "Bundle getText(in Bundle request)",
                    "Bundle search(in Bundle request)",
                    "Bundle render(in Bundle request, in ParcelFileDescriptor fallbackOutput)",
                    "Bundle renderToFile(in Bundle request, in ParcelFileDescriptor output)",
                    "Bundle planImages(in Bundle request)",
                    "Bundle extractImage(in Bundle request, in ParcelFileDescriptor output)",
                    "Bundle planSplit(in Bundle request)",
                    "int split(in Bundle request, in ParcelFileDescriptor[] outputs, IPdfProgressCallback callback)",
                    "int save(in Bundle request, in ParcelFileDescriptor output, IPdfProgressCallback callback)",
                    "void close()",
                    // Contract version 2.
                    "Bundle getFormFields(in Bundle request)",
                ),
            ),
            "IPdfViewerSession.aidl" to Declaration(
                oneway = false,
                methods = listOf(
                    "Bundle getState()",
                    "void goTo(int page)",
                    "void close(boolean finish)",
                ),
            ),
            "IPdfProgressCallback.aidl" to Declaration(
                oneway = true,
                methods = listOf(
                    "void onProgress(int opId, in Bundle progress)",
                    "void onComplete(int opId, in Bundle result)",
                    "void onError(int opId, in Bundle error)",
                ),
            ),
            "IPdfViewerCallback.aidl" to Declaration(
                oneway = true,
                methods = listOf(
                    "void onPage(String token, in Bundle event)",
                    "void onClosed(String token, String reason)",
                ),
            ),
        )

        /** Method counts of contract version 1 (3-Paper PDF 1.0.0), the prefix every later version keeps. */
        val FROZEN_V1_COUNTS = mapOf(
            "IPdfPlugin.aidl" to 6,
            "IPdfDocument.aidl" to 12,
            "IPdfViewerSession.aidl" to 3,
            "IPdfProgressCallback.aidl" to 3,
            "IPdfViewerCallback.aidl" to 2,
        )

        val FROZEN_V1: Map<String, List<String>> = FROZEN.mapValues { (fileName, declaration) ->
            declaration.methods.take(FROZEN_V1_COUNTS.getValue(fileName))
        }
    }
}
