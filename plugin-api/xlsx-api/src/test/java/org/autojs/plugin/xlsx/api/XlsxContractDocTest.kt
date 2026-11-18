package org.autojs.plugin.xlsx.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Keeps the "Contract Version 2" section of `docs/dev/plugin-xlsx-contract.md` and the contract objects in step (3-Tally
 * Sheet roadmap P6.1): every table of that section whose first header cell names a contract object lists constants of
 * that object, each with its value; together those tables list every constant version 2 added or changed (the public
 * constants that are not in [XlsxContractV1Snapshot]) exactly once. Rows look like `` | `KEY_DATA` | `data` | ... | ``.
 *
 * zh-CN: 使 `docs/dev/plugin-xlsx-contract.md` 的 "Contract Version 2" 一节与契约对象保持一致 (3-Tally Sheet 路线图 P6.1): 该节中首个表头单元格为契约对象
 * 名的每张表都列出该对象的常量及其值; 这些表合起来恰好列出一次版本 2 新增或修改的全部常量 (不在 [XlsxContractV1Snapshot] 中的公开常量).
 */
class XlsxContractDocTest {

    @Test
    fun contractVersion2SectionListsEveryNewConstantWithItsValue() {
        val section = sectionOf(locateDocument().toFile().readText(StandardCharsets.UTF_8), SECTION)
        val documented = parseTables(section)
        assertEquals("tables naming unknown objects", emptySet<String>(), documented.keys - OBJECTS.keys.map { it.simpleName }.toSet())

        OBJECTS.forEach { (type, frozen) ->
            val name = type.simpleName
            val rows = documented[name].orEmpty()
            val duplicates = rows.groupingBy { it.first }.eachCount().filterValues { it > 1 }.keys
            assertEquals("constants of $name documented twice", emptySet<String>(), duplicates)

            val actual = publicConstantsOf(type)
            val added = actual.filterKeys { it !in frozen }
            val listed = rows.toMap()
            assertEquals("constants of $name added in version 2 but missing from the document", emptySet<String>(), added.keys - listed.keys)
            assertEquals("document lists constants of $name that version 2 did not add", emptySet<String>(), listed.keys - added.keys)
            added.forEach { (constant, value) ->
                assertEquals("documented value of $name.$constant", value.toString(), listed[constant])
            }
        }
        // Version 2 adds 60 constants to XlsxContract (the two version markers included), 7 to XlsxOps, 1 to XlsxIds and
        // the 6 of the new XlsxWarningCodes.
        assertEquals(74, documented.values.sumOf { it.size })
    }

    private fun sectionOf(markdown: String, heading: String): String {
        val lines = markdown.lines()
        val start = lines.indexOfFirst { it.trim() == heading }
        assertTrue("heading '$heading' not found", start >= 0)
        val end = (start + 1 until lines.size).firstOrNull { lines[it].startsWith("## ") } ?: lines.size
        return lines.subList(start + 1, end).joinToString("\n")
    }

    /** Object simple name to (constant, value) rows, in document order. */
    private fun parseTables(markdown: String): Map<String, List<Pair<String, String>>> {
        val result = LinkedHashMap<String, MutableList<Pair<String, String>>>()
        var current: MutableList<Pair<String, String>>? = null
        var inTable = false
        var expectSeparator = false
        markdown.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (!line.startsWith("|")) {
                current = null
                inTable = false
                expectSeparator = false
                return@forEach
            }
            val cells = line.trim('|').split('|').map(String::trim)
            when {
                !inTable -> {
                    inTable = true
                    expectSeparator = true
                    val header = cells.first().trim('`')
                    current = if (header in OBJECTS.keys.map { it.simpleName }) result.getOrPut(header) { mutableListOf() } else null
                }
                expectSeparator -> expectSeparator = false
                current != null -> {
                    val constant = cells[0].trim('`')
                    val value = BACKTICK.find(cells.getOrElse(1) { "" })?.groupValues?.get(1)
                    assertTrue("row of $constant has no backtick value: $line", value != null)
                    current!!.add(constant to value!!)
                }
            }
        }
        return result
    }

    private fun publicConstantsOf(type: Class<*>): Map<String, Any> = type.declaredFields
        .filter { Modifier.isStatic(it.modifiers) && Modifier.isFinal(it.modifiers) && Modifier.isPublic(it.modifiers) }
        .filter { it.name != "INSTANCE" && (it.type == String::class.java || it.type.isPrimitive) }
        .associate { field -> field.name to field.get(null) }

    private fun locateDocument(): Path {
        val candidates = listOf(
            Paths.get("..", "..", "docs", "dev", DOCUMENT),
            Paths.get("docs", "dev", DOCUMENT),
        ).map(Path::toAbsolutePath).map(Path::normalize)
        val document = candidates.firstOrNull(Files::isRegularFile)
        assertTrue("$DOCUMENT was not found in $candidates", document != null)
        return checkNotNull(document)
    }

    private companion object {
        const val DOCUMENT = "plugin-xlsx-contract.md"
        const val SECTION = "## Contract Version 2"
        val BACKTICK = Regex("`([^`]*)`")

        /** Contract objects whose tables the section may carry, with their frozen contract 1 constants. */
        val OBJECTS: Map<Class<*>, Map<String, Any>> = linkedMapOf(
            XlsxContract::class.java to XlsxContractV1Snapshot.CONTRACT,
            XlsxOps::class.java to XlsxContractV1Snapshot.OPS,
            XlsxIds::class.java to XlsxContractV1Snapshot.IDS,
            XlsxWarningCodes::class.java to emptyMap(),
            XlsxCapabilityKeys::class.java to XlsxContractV1Snapshot.CAPABILITY_KEYS,
            XlsxErrorCodes::class.java to XlsxContractV1Snapshot.ERROR_CODES,
            XlsxActions::class.java to XlsxContractV1Snapshot.ACTIONS,
        )
    }
}
