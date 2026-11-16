package org.autojs.autojs.core.companion.unattended

import org.autojs.autojs.core.companion.CompanionPackManifest.FilePolicy
import org.autojs.autojs.core.companion.unattended.CompanionUnattendedContract.Code
import org.autojs.autojs.core.companion.unattended.CompanionUnattendedContract.Parsed
import org.autojs.autojs.core.companion.unattended.CompanionUnattendedContract.Section
import org.autojs.autojs.core.pref.SettingsJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/companion/ROADMAP.md P6.2 (R2, T13, T26): the gate admits the shell and root uids only; `apply` takes a file
 * name of the inbox and the four string extras of the contract, rejects anything else with `BAD_ARGUMENT` naming it;
 * `status` waits at most 30 s; every answer is one line of ASCII JSON with `contract`, `ok` and `code`.
 *
 * zh-CN: ROADMAP P6.2 (R2, T13, T26): 门控只放行 shell 与 root 的 uid; `apply` 只接受 inbox 中的文件名与契约的四个字符串 extra, 其他一律
 * `BAD_ARGUMENT` 并指明是哪一项; `status` 至多等待 30 s; 每个应答都是一行只含 ASCII 的 JSON, 带 `contract`, `ok` 与 `code`.
 */
class CompanionUnattendedContractTest {

    private fun request(arg: String?, vararg extras: Pair<String, Any?>) =
        (CompanionUnattendedContract.parseApply(arg, extras.toMap()) as? Parsed.Request)?.request

    private fun rejection(arg: String?, vararg extras: Pair<String, Any?>) =
        (CompanionUnattendedContract.parseApply(arg, extras.toMap()) as? Parsed.Rejected)?.rejection

    @Test
    fun onlyTheShellAndRootPassTheGate() {
        assertTrue(CompanionUnattendedContract.isAllowedCaller(2000))
        assertTrue(CompanionUnattendedContract.isAllowedCaller(0))
        // system, an app, the shell of another user, the app itself in-process, nobody
        listOf(1000, 1001, 10209, 1002000, 1010209, 99999, -1, 2001).forEach {
            assertFalse("uid $it", CompanionUnattendedContract.isAllowedCaller(it))
        }
    }

    @Test
    fun fileNamesStayInTheInbox() {
        listOf("pack.aj6pack", "p6-slim.aj6pack", "a", "A_1.b-2", "x".repeat(128)).forEach { assertTrue(it, CompanionUnattendedContract.isFileName(it)) }
        listOf(
            null, "", ".hidden", "-x", "a/b", "../x", "a..b", "..", "a\\b", "a:b", "a b", "x".repeat(129), "/sdcard/x", "ä.aj6pack",
        ).forEach { assertFalse(it.toString(), CompanionUnattendedContract.isFileName(it)) }
    }

    @Test
    fun writesReachOnlyFilesOfTheInbox() {
        assertEquals("p.aj6pack", CompanionUnattendedContract.inboxWriteName(listOf("inbox", "p.aj6pack"), "w"))
        assertEquals("p.aj6pack", CompanionUnattendedContract.inboxWriteName(listOf("inbox", "p.aj6pack"), "wt"))
        listOf("r", "rw", "rwt", "wa", "").forEach { assertNull(it, CompanionUnattendedContract.inboxWriteName(listOf("inbox", "p.aj6pack"), it)) }
        listOf(listOf("inbox"), listOf("inbox", "a", "b"), listOf("outbox", "p"), listOf("inbox", ".."), listOf("inbox", ".x"), emptyList()).forEach {
            assertNull(it.toString(), CompanionUnattendedContract.inboxWriteName(it, "w"))
        }
    }

    @Test
    fun partialFilesStayHidden() {
        val partial = CompanionUnattendedContract.partialName("p6-slim.aj6pack")
        assertEquals(".p6-slim.aj6pack.part", partial)
        // Neither apply nor a write nor the listing of info takes a file still being written.
        assertFalse(CompanionUnattendedContract.isFileName(partial))
        assertNull(CompanionUnattendedContract.inboxWriteName(listOf("inbox", partial), "w"))
        assertTrue(CompanionUnattendedContract.parseApply(partial, emptyMap()) is Parsed.Rejected)
    }

    @Test
    fun applyTakesDefaults() {
        val r = request("pack.aj6pack")!!
        assertEquals("pack.aj6pack", r.pack)
        assertEquals(Section.entries.toSet(), r.sections)
        assertNull(r.categories)
        assertNull(r.filePolicy)
        assertNull(r.passwordFile)
        assertNull(r.plugins)
    }

    @Test
    fun applyChoosesPluginSettings() {
        // Q38 B: a list of package names, or an empty string for none; absent keeps the default ticks.
        val pinyin = "io.github.supermonster003.autojs6.plugin.pinyin4j"
        val mcp = "io.github.supermonster003.autojs6.plugin.mcp.server"
        assertEquals(listOf(pinyin, mcp), request("pack.aj6pack", "plugins" to "$pinyin, $mcp,$pinyin")!!.plugins)
        assertEquals(emptyList<String>(), request("pack.aj6pack", "plugins" to "")!!.plugins)
        assertEquals(emptyList<String>(), request("pack.aj6pack", "sections" to "settings", "categories" to "appearance", "plugins" to "")!!.plugins)
        val json = SettingsJson.stringify(request("pack.aj6pack", "plugins" to mcp)!!.toJson())
        assertTrue(json, json.contains("\"plugins\":[\"$mcp\"]"))
        // The host lists what it adds to contract 1, so a client checks before it asks.
        assertTrue(CompanionUnattendedContract.FEATURES.contains("plugins"))
    }

    @Test
    fun applyTakesEveryExtra() {
        val r = request(
            "pack.aj6pack",
            "sections" to "settings, files",
            "categories" to "appearance,credentials,appearance",
            "filePolicy" to "overwrite",
            "passwordFile" to "pw.txt",
        )!!
        assertEquals(setOf(Section.SETTINGS, Section.FILES), r.sections)
        assertEquals(listOf("appearance", "credentials"), r.categories)
        assertEquals(FilePolicy.OVERWRITE, r.filePolicy)
        assertEquals("pw.txt", r.passwordFile)
        // The record of the request holds no secret: only whether a password file was given.
        val json = SettingsJson.stringify(r.toJson())
        assertTrue(json, json.contains("\"passwordFile\":true"))
        assertFalse(json, json.contains("pw.txt"))
    }

    @Test
    fun applyRejectsBadArguments() {
        mapOf(
            rejection(null) to "arg",
            rejection("") to "arg",
            rejection("../pack.aj6pack") to "arg",
            rejection("a:b") to "arg",
            rejection("pack.aj6pack", "section" to "files") to "section: unknown extra",
            rejection("pack.aj6pack", "sections" to 1) to "sections: not a string",
            rejection("pack.aj6pack", "sections" to "") to "sections: empty item",
            rejection("pack.aj6pack", "sections" to "settings,plugins") to "sections: unknown section plugins",
            rejection("pack.aj6pack", "categories" to "Appearance") to "categories: not a category id",
            rejection("pack.aj6pack", "categories" to "a,,b") to "categories: empty item",
            rejection("pack.aj6pack", "sections" to "files", "categories" to "appearance") to "categories: the settings",
            rejection("pack.aj6pack", "plugins" to "mcp server") to "plugins: not a package name",
            rejection("pack.aj6pack", "plugins" to "pinyin4j") to "plugins: not a package name",
            rejection("pack.aj6pack", "plugins" to "a.b,,c.d") to "plugins: empty item",
            rejection("pack.aj6pack", "plugins" to ",") to "plugins: empty item",
            rejection("pack.aj6pack", "plugins" to 1) to "plugins: not a string",
            rejection("pack.aj6pack", "sections" to "files", "plugins" to "") to "plugins: the settings",
            rejection("pack.aj6pack", "filePolicy" to "replace") to "filePolicy",
            rejection("pack.aj6pack", "passwordFile" to "pack.aj6pack") to "passwordFile",
            rejection("pack.aj6pack", "passwordFile" to "../pw") to "passwordFile",
        ).forEach { (rejection, detail) ->
            assertEquals(Code.BAD_ARGUMENT, rejection?.code)
            assertTrue("${rejection?.detail} should start with $detail", rejection!!.detail.startsWith(detail))
        }
    }

    @Test
    fun statusWaitsAtMostThirtySeconds() {
        assertEquals(0L, CompanionUnattendedContract.parseWait(null))
        assertEquals(1500L, CompanionUnattendedContract.parseWait(1500))
        assertEquals(1500L, CompanionUnattendedContract.parseWait(1500L))
        assertEquals(1500L, CompanionUnattendedContract.parseWait("1500"))
        assertEquals(30_000L, CompanionUnattendedContract.parseWait(600_000))
        assertNull(CompanionUnattendedContract.parseWait(-1))
        assertNull(CompanionUnattendedContract.parseWait("soon"))
        assertNull(CompanionUnattendedContract.parseWait(1.5))
    }

    @Test
    fun answersAreOneLineOfAsciiJson() {
        val text = CompanionUnattendedContract.json(
            CompanionUnattendedContract.answer(Code.OK, "path" to "files/中文 é\n.js", "list" to listOf(1, "a,b}")),
        )
        assertFalse(text, text.contains('\n'))
        assertTrue(text, text.all { it.code in 0x20..0x7E })
        assertTrue(text, text.startsWith("{\"contract\":1,\"ok\":true,\"code\":\"OK\","))
        val parsed = SettingsJson.parse(text) as Map<*, *>
        assertEquals("files/中文 é\n.js", parsed["path"])
        assertEquals(listOf(1, "a,b}"), parsed["list"])
    }

    @Test
    fun onlyOkAndStartedAreOk() {
        Code.entries.forEach { code ->
            val ok = CompanionUnattendedContract.answer(code)["ok"]
            assertEquals(code.name, code == Code.OK || code == Code.STARTED, ok)
        }
        val rejected = CompanionUnattendedContract.rejected(CompanionUnattendedContract.Rejection(Code.BUSY, "another task runs"), "taskId" to "t")
        assertEquals(listOf("contract", "ok", "code", "detail", "taskId"), rejected.keys.toList())
    }
}
