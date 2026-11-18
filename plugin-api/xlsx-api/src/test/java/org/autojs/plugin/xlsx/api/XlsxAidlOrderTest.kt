package org.autojs.plugin.xlsx.api

import android.os.IBinder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Freezes the transaction order of the contract (versions 1 and 2):
 * Binder transaction codes follow the declaration order, so a method may only ever be appended,
 * never inserted, removed, or renamed. Contract version 2 (3-Tally Sheet roadmap D243) appended six
 * methods to `IXlsxWorkbook` and one to `IXlsxWriter`; [contract1TransactionCodesAreUnchanged] reads
 * the codes of the generated stubs and compares every method of contract 1 with its frozen code.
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

    @Test
    fun contract1TransactionCodesAreUnchanged() {
        CONTRACT_1_TRANSACTIONS.forEach { (interfaceName, methods) ->
            methods.forEach { (method, code) ->
                assertEquals("transaction code of $interfaceName.$method", code, transactionCode(interfaceName, method))
            }
        }
    }

    @Test
    fun contract2MethodsFollowTheContract1Methods() {
        val stubs = FROZEN.keys.map { it.removeSuffix(".aidl") }
        stubs.forEach { interfaceName ->
            val declared = FROZEN.getValue("$interfaceName.aidl").methods.map { METHOD_NAME.find(it)!!.groupValues[1] }
            val codes = transactionCodes(interfaceName)
            assertEquals("transaction methods of $interfaceName", declared.toSet(), codes.keys)
            declared.forEachIndexed { index, method ->
                assertEquals("transaction code of $interfaceName.$method", IBinder.FIRST_CALL_TRANSACTION + index, codes[method])
            }
            val contract1 = CONTRACT_1_TRANSACTIONS.getValue(interfaceName).map { it.first }
            assertEquals("contract 1 prefix of $interfaceName", contract1, declared.take(contract1.size))
            assertEquals(
                "contract 2 additions of $interfaceName",
                CONTRACT_2_TRANSACTIONS[interfaceName].orEmpty(),
                declared.drop(contract1.size),
            )
        }
    }

    /** `TRANSACTION_<method>` constants of the generated `<interface>.Stub`. */
    private fun transactionCodes(interfaceName: String): Map<String, Int> {
        val stub = Class.forName("$AIDL_PACKAGE.$interfaceName\$Stub")
        return stub.declaredFields
            .filter { Modifier.isStatic(it.modifiers) && it.type == Int::class.javaPrimitiveType && it.name.startsWith(TRANSACTION_PREFIX) }
            .associate { field -> field.name.removePrefix(TRANSACTION_PREFIX) to field.apply { isAccessible = true }.getInt(null) }
    }

    private fun transactionCode(interfaceName: String, method: String): Int? = transactionCodes(interfaceName)[method]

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
        const val AIDL_PACKAGE = "org.autojs.plugin.xlsx.api"
        const val TRANSACTION_PREFIX = "TRANSACTION_"
        val METHOD_NAME = Regex("(\\w+)\\(")

        /**
         * Every method of contract version 1 with its frozen transaction code (`IBinder.FIRST_CALL_TRANSACTION` is 1).
         * zh-CN: 契约版本 1 的每个方法及其冻结的事务码.
         */
        val CONTRACT_1_TRANSACTIONS: Map<String, List<Pair<String, Int>>> = linkedMapOf(
            "IXlsxPlugin" to listOf(
                "getInfo" to 1, "getCapabilities" to 2, "open" to 3, "create" to 4, "createWriter" to 5, "run" to 6,
                "cancel" to 7, "openViewer" to 8,
            ),
            "IXlsxWorkbook" to listOf(
                "getInfo" to 1, "getSheetInfo" to 2, "readRows" to 3, "streamRows" to 4, "ackRows" to 5, "getCell" to 6,
                "find" to 7, "writeRows" to 8, "setCells" to 9, "setStyles" to 10, "setSheetProps" to 11, "addImage" to 12,
                "addRule" to 13, "getRules" to 14, "clearRules" to 15, "sheetOps" to 16, "rowColumnOps" to 17, "recalc" to 18,
                "planSplit" to 19, "split" to 20, "save" to 21, "close" to 22,
            ),
            "IXlsxWriter" to listOf("addSheet" to 1, "addRows" to 2, "close" to 3, "abort" to 4),
            "IXlsxViewerSession" to listOf("getState" to 1, "update" to 2, "select" to 3, "close" to 4),
            "IXlsxProgressCallback" to listOf("onProgress" to 1, "onComplete" to 2, "onError" to 3),
            "IXlsxRowCallback" to listOf("onRows" to 1, "onEnd" to 2, "onError" to 3),
            "IXlsxViewerCallback" to listOf("onSelect" to 1, "onClosed" to 2),
        )

        /** Methods contract version 2 appended, in order. zh-CN: 契约版本 2 依次追加的方法. */
        val CONTRACT_2_TRANSACTIONS: Map<String, List<String>> = linkedMapOf(
            "IXlsxWorkbook" to listOf("addChart", "getCharts", "removeChart", "updateChart", "planRenderImage", "renderImage"),
            "IXlsxWriter" to listOf("addChart"),
        )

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
                    // Contract version 2.
                    "Bundle addChart(in Bundle request)",
                    "Bundle getCharts(in Bundle request)",
                    "Bundle removeChart(in Bundle request)",
                    "Bundle updateChart(in Bundle request)",
                    "Bundle planRenderImage(in Bundle request)",
                    "long renderImage(in Bundle request, in ParcelFileDescriptor[] outputs, IXlsxProgressCallback callback)",
                ),
            ),
            "IXlsxWriter.aidl" to Declaration(
                oneway = false,
                methods = listOf(
                    "Bundle addSheet(in Bundle options)",
                    "Bundle addRows(in Bundle request, in ParcelFileDescriptor input)",
                    "long close(in Bundle request, IXlsxProgressCallback callback)",
                    "void abort()",
                    // Contract version 2.
                    "Bundle addChart(in Bundle request)",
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
