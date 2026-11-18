package org.autojs.plugin.xlsx.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

/**
 * Contract version 2 keeps contract version 1 intact (3-Tally Sheet roadmap D234, D243): every constant of
 * [XlsxContractV1Snapshot] still exists with the same value and type, and every closed set of version 1 is the unchanged
 * prefix of its version 2 set. A published plugin 1.0.0 therefore keeps working against a host built on this module.
 *
 * zh-CN: 契约版本 2 保持契约版本 1 不变 (3-Tally Sheet 路线图 D234, D243): [XlsxContractV1Snapshot] 的每个常量仍以相同的值与类型存在, 版本 1 的每个闭集合
 * 都是其版本 2 集合的不变前缀. 因此已发布的插件 1.0.0 在基于本模块构建的宿主上照常工作.
 */
class XlsxContractV1FreezeTest {

    @Test
    fun everyConstantOfContract1KeepsItsNameAndValue() {
        val snapshots = linkedMapOf(
            XlsxContract::class.java to XlsxContractV1Snapshot.CONTRACT,
            XlsxOps::class.java to XlsxContractV1Snapshot.OPS,
            XlsxCapabilityKeys::class.java to XlsxContractV1Snapshot.CAPABILITY_KEYS,
            XlsxErrorCodes::class.java to XlsxContractV1Snapshot.ERROR_CODES,
            XlsxActions::class.java to XlsxContractV1Snapshot.ACTIONS,
            XlsxIds::class.java to XlsxContractV1Snapshot.IDS,
        )
        assertEquals(290, snapshots.values.sumOf { it.size })
        snapshots.forEach { (type, frozen) ->
            val actual = constantsOf(type)
            frozen.forEach { (name, value) ->
                assertTrue("${type.simpleName}.$name was removed", name in actual)
                val current = actual.getValue(name)
                assertEquals("type of ${type.simpleName}.$name", value::class, current::class)
                assertEquals("value of ${type.simpleName}.$name", value, current)
            }
        }
    }

    @Test
    fun closedSetsOfContract1AreUnchangedPrefixes() {
        assertPrefix(listOf("xlsx", "xlsm", "xls", "csv", "tsv"), XlsxContract.FORMATS)
        assertPrefix(
            listOf(
                "encryptionAgile", "encryptionRc4", "formulaEvaluation", "conditionalFormats", "validations", "images",
                "viewer", "streamWrite", "viewerReplace",
            ),
            XlsxContract.FEATURES,
        )
        assertPrefix(listOf("convert", "merge", "dedupe", "encrypt", "decrypt", "csvRecode", "sniff", "recalc"), XlsxOps.RUN)
        assertEquals(XlsxContractV1Snapshot.OPS.values.toList(), XlsxOps.CONTRACT_1)
        assertPrefix(XlsxOps.CONTRACT_1, XlsxOps.ALL)
        assertEquals(XlsxContractV1Snapshot.ERROR_CODES.values.toList(), XlsxErrorCodes.ALL)
        assertEquals(listOf("auto", "full", "stream"), XlsxContract.MODES.toList())
        assertEquals(listOf("closed", "replaced", "timeout", "finished"), XlsxContract.REASONS.toList())
        assertEquals(listOf("file", "rows"), XlsxContract.SOURCE_KINDS.toList())
        assertEquals(
            listOf("styles", "columnWidths", "rowHeights", "merges", "freeze", "autoFilter"),
            XlsxContract.WRITE_LAYOUT_KEYS.toList(),
        )
        assertEquals(1, XlsxContract.MIN_CONTRACT_VERSION)
        assertTrue(XlsxContract.supportsContractVersion(1))
    }

    private fun assertPrefix(expected: List<String>, actual: Collection<String>) {
        assertEquals(expected, actual.toList().take(expected.size))
    }

    private fun constantsOf(type: Class<*>): Map<String, Any> = type.declaredFields
        .filter { Modifier.isStatic(it.modifiers) && Modifier.isFinal(it.modifiers) && it.name != "INSTANCE" }
        .filter { it.type == String::class.java || it.type.isPrimitive }
        .associate { field -> field.name to field.apply { isAccessible = true }.get(null) }
}
