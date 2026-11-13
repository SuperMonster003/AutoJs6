package org.autojs.plugin.debug.adapter.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Keeps `docs/dev/debug-adapter-protocol-v1.md` and the contract objects in step: every table whose
 * first header cell names a contract object lists constants of that object, and together those
 * tables list every constant of every object exactly once, with the same value.
 *
 * Table rows look like `` | `KEY_STATUS_STATE` | `statusState` | String in STATES | ``: the first
 * cell is the constant name, the first backtick span of the second cell is its value.
 */
class DebugAdapterProtocolDocTest {

    @Test
    fun documentListsEveryConstantWithItsValue() {
        val documented = parseDocument(locateDocument().toFile().readText(StandardCharsets.UTF_8))

        ContractConstants.OBJECTS.forEach { type ->
            val name = type.simpleName
            val rows = documented[name]
            assertTrue("no table for $name in the protocol document", rows != null)
            val duplicates = rows!!.groupingBy { it.first }.eachCount().filterValues { it > 1 }.keys
            assertEquals("constants of $name documented twice", emptySet<String>(), duplicates)

            val expected = ContractConstants.of(type).mapValues { (_, value) -> value.toString() }
            val actual = rows.toMap()
            assertEquals("constants of $name missing from the document", emptySet<String>(), expected.keys - actual.keys)
            assertEquals("document lists unknown constants of $name", emptySet<String>(), actual.keys - expected.keys)
            expected.forEach { (constant, value) ->
                assertEquals("documented value of $name.$constant", value, actual[constant])
            }
        }
        assertEquals(
            "tables naming unknown objects",
            emptySet<String>(),
            documented.keys - ContractConstants.OBJECTS.map { it.simpleName }.toSet(),
        )
    }

    /** Object simple name to (constant, value) rows, in document order. */
    private fun parseDocument(markdown: String): Map<String, List<Pair<String, String>>> {
        val result = LinkedHashMap<String, MutableList<Pair<String, String>>>()
        var current: MutableList<Pair<String, String>>? = null
        var expectSeparator = false
        markdown.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (!line.startsWith("|")) {
                current = null
                expectSeparator = false
                return@forEach
            }
            val cells = line.trim('|').split('|').map(String::trim)
            when {
                current == null && !expectSeparator -> {
                    val header = cells.first().trim('`')
                    if (header.startsWith(OBJECT_PREFIX)) {
                        current = result.getOrPut(header) { mutableListOf() }
                        expectSeparator = true
                    } else {
                        // A table about something else: skip it until the next non-table line.
                        current = IGNORED
                    }
                }
                expectSeparator -> expectSeparator = false
                current !== IGNORED -> {
                    val constant = cells[0].trim('`')
                    val value = BACKTICK.find(cells.getOrElse(1) { "" })?.groupValues?.get(1)
                    assertTrue("row of $constant has no backtick value: $line", value != null)
                    current!!.add(constant to value!!)
                }
            }
        }
        return result
    }

    private fun locateDocument(): Path {
        val candidates = listOf(
            Paths.get("..", "..", "docs", "dev", DOCUMENT),
            Paths.get("docs", "dev", DOCUMENT),
        ).map(Path::toAbsolutePath).map(Path::normalize)
        val document = candidates.firstOrNull(Files::isRegularFile)
        assertTrue("protocol document was not found in $candidates", document != null)
        return checkNotNull(document)
    }

    private companion object {
        const val DOCUMENT = "debug-adapter-protocol-v1.md"
        const val OBJECT_PREFIX = "DebugAdapter"
        val BACKTICK = Regex("`([^`]*)`")
        val IGNORED: MutableList<Pair<String, String>> = mutableListOf()
    }
}
