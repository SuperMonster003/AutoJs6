package org.autojs.autojs.core.plugin.agent

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ThreeStoveAgentScriptRootsTest {
    @get:Rule val temporary = TemporaryFolder()

    /** The receiver's early check follows the catalog's rule (issue #589). */
    @Test fun acceptsOnlyRootsTheCatalogWouldAccept() {
        val visible = temporary.newFolder("storage")
        val work = File(visible, "scripts/daily").apply { mkdirs() }
        val other = File(visible, "other").apply { mkdirs() }
        fun json(vararg roots: File) =
            """{"scriptRoots":[""" + roots.joinToString(",") { "\"${it.path.replace(File.separatorChar, '/')}\"" } + "]}"
        assertTrue(ThreeStoveAgentScriptRoots.accepted(json(), work, listOf(visible)))
        assertTrue(ThreeStoveAgentScriptRoots.accepted(json(other, work, File(work, "sub").apply { mkdirs() }), work, listOf(visible)))
        assertFalse(ThreeStoveAgentScriptRoots.accepted(json(work.parentFile), work, listOf(visible)))
        assertFalse(ThreeStoveAgentScriptRoots.accepted(json(other, File(visible, "missing")), work, listOf(visible)))
        assertFalse(ThreeStoveAgentScriptRoots.accepted(json(temporary.newFolder("outside")), work, listOf(visible)))
        assertFalse(ThreeStoveAgentScriptRoots.accepted("not json", work, listOf(visible)))
    }

    @Test fun normalizesOnlyRootsWithoutGrantFields() {
        assertEquals("""{"scriptRoots":["/sdcard/a","/sdcard/b"]}""", ThreeStoveAgentScriptRoots.configuration("""{"scriptRoots":["/sdcard/b/","/sdcard/a"]}"""))
        assertEquals("""{"scriptRoots":[]}""", ThreeStoveAgentScriptRoots.configuration("{}"))
    }
    @Test fun rejectsDuplicateKeysPathsTraversalAndAuthorityFields() {
        for (value in listOf("""{"scriptRoots":[],"scriptRoots":[]}""", """{"scriptRoots":["/sdcard/a","/sdcard/a/"]}""",
            """{"scriptRoots":["/sdcard/../data"]}""", """{"scriptRoots":[1]}""", """{"scriptRoots":["relative"]}""",
            """{"grantSummary":{}}""", """{"locale":"en"}""", """{} {}""", """{'scriptRoots':[]}""")) {
            assertThrows(value, Exception::class.java) { ThreeStoveAgentScriptRoots.configuration(value) }
        }
    }
    @Test fun enforcesControlAndRootCountBounds() {
        assertThrows(Exception::class.java) { ThreeStoveAgentScriptRoots.configuration("{\"scriptRoots\":[" + (1..33).joinToString { "\"/sdcard/$it\"" } + "]}") }
        assertThrows(Exception::class.java) { ThreeStoveAgentScriptRoots.configuration("{\"scriptRoots\":[\"/sdcard/" + "x".repeat(8192) + "\"]}") }
    }
}
