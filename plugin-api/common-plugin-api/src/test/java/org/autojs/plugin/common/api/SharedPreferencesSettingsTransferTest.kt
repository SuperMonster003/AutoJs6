package org.autojs.plugin.common.api

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract
import org.autojs.plugin.common.api.PluginSettingsTransferEngine.CallExtras
import org.autojs.plugin.common.api.SharedPreferencesSettingsTransfer.Key
import org.autojs.plugin.common.api.SharedPreferencesSettingsTransfer.Store

/** SharedPreferences in the typed form of the contract: seven tags, skipped counts, sensitive keys, one commit per store. */
class SharedPreferencesSettingsTransferTest {

    private val keys = listOf(
        Key.bool("enabled"),
        Key.int("count"),
        Key.long("since"),
        Key.float("ratio"),
        Key.string("name"),
        Key.stringSet("tags"),
        Key.json("layout"),
    )

    private fun full() = FakeSharedPreferences(
        mapOf(
            "enabled" to true,
            "count" to -7,
            "since" to 1_762_329_600_000L,
            "ratio" to 1.1f,
            "name" to "Zoë \"quoted\"",
            "tags" to setOf("b", "a"),
            "layout" to "{\"columns\":[1,2.5,\"x\"],\"dense\":true}",
            "unlisted" to "left out",
        ),
    )

    private fun entry(tag: String, value: Any?): JSONObject = JSONObject().put("t", tag).put("v", value ?: JSONObject.NULL)

    @Test
    fun allSevenTypesSurviveTheJsonText() {
        val source = full()
        val exported = SharedPreferencesSettingsTransfer(Store("main", source, keys)).exportSettings()
        assertEquals(7, exported.entries)
        assertFalse(exported.sensitive)
        val main = exported.settings.getJSONObject("main")
        assertEquals(keys.map { it.name }.toSet(), main.keyNames())
        assertEquals(keys.map { it.type.tag }, keys.map { main.getJSONObject(it.name).getString("t") })
        assertEquals(listOf("a", "b"), main.getJSONObject("tags").getJSONArray("v").items())
        assertTrue(main.getJSONObject("layout").get("v") is JSONObject)

        // Through text, as the payload travels: numbers come back as other Number types.
        val target = FakeSharedPreferences()
        val imported = SharedPreferencesSettingsTransfer(Store("main", target, keys)).importSettings(JSONObject(exported.settings.toString()))
        assertEquals(7, imported.written)
        assertEquals(0, imported.skipped)
        assertFalse(imported.restartNeeded)
        assertEquals(1, target.commits)
        listOf("enabled", "count", "since", "ratio", "name", "tags").forEach { assertEquals(it, source.values[it], target.values[it]) }
        assertEquals(canonical(JSONObject(source.values["layout"] as String)), canonical(JSONObject(target.values["layout"] as String)))
        assertFalse("unlisted" in target.values)
    }

    @Test
    fun jsonKeysTakeAnyJsonValue() {
        val transfer = { prefs: FakeSharedPreferences -> SharedPreferencesSettingsTransfer(Store("s", prefs, listOf(Key.json("a"), Key.json("b"), Key.json("c"), Key.json("d"), Key.json("e")))) }
        val source = FakeSharedPreferences(mapOf("a" to "[1, 2]  ", "b" to "\"text\"", "c" to "true", "d" to "12.5", "e" to "null"))
        val exported = transfer(source).exportSettings()
        // "null" holds no value and is left out.
        assertEquals(4, exported.entries)
        val target = FakeSharedPreferences()
        assertEquals(4, transfer(target).importSettings(JSONObject(exported.settings.toString())).written)
        assertEquals("[1,2]", target.values["a"])
        assertEquals("\"text\"", target.values["b"])
        assertEquals("true", target.values["c"])
        assertEquals("12.5", target.values["d"])
        assertNull(target.values["e"])
    }

    @Test
    fun onlyListedKeysWithAValueOfTheListedTypeAreExported() {
        val prefs = FakeSharedPreferences(
            mapOf(
                "enabled" to "yes", // another type
                "count" to 3L, // another type
                "ratio" to Float.NaN, // cannot be written
                "layout" to "{broken", // not JSON
                "name" to "kept",
            ),
        )
        val empty = FakeSharedPreferences(mapOf("other" to 1))
        val exported = SharedPreferencesSettingsTransfer(Store("main", prefs, keys), Store("empty", empty, listOf(Key.int("count")))).exportSettings()
        assertEquals(1, exported.entries)
        assertEquals(setOf("main"), exported.settings.keyNames())
        assertEquals(setOf("name"), exported.settings.getJSONObject("main").keyNames())
        assertEquals(0, prefs.commits + empty.commits)
    }

    @Test
    fun importCountsEveryEntryItDoesNotTake() {
        val prefs = FakeSharedPreferences(mapOf("name" to "before", "untouched" to 42))
        val settings = JSONObject()
            .put("main", JSONObject()
                .put("enabled", entry("bool", false)) // written
                .put("count", entry("int", 2_147_483_647L)) // written
                .put("since", entry("long", 3.0)) // written: integral
                .put("name", entry("string", "after")) // written
                .put("ratio", entry("int", 1)) // skipped: tag differs
                .put("tags", entry("stringSet", JSONArray().put("a").put(1))) // skipped: not all strings
                .put("layout", entry("json", null)) // skipped: null is no value
                .put("unknown", entry("string", "x")) // skipped: unknown key
                .put("plain", "not an entry")) // skipped: not an object
            .put("gone", JSONObject().put("a", entry("int", 1)).put("b", entry("int", 2)).put("c", 3)) // 3 skipped: unknown store
            .put("broken", "not a store") // 1 skipped
        val imported = SharedPreferencesSettingsTransfer(Store("main", prefs, keys)).importSettings(settings)
        assertEquals(4, imported.written)
        assertEquals(9, imported.skipped)
        assertEquals(false, prefs.values["enabled"])
        assertEquals(Int.MAX_VALUE, prefs.values["count"])
        assertEquals(3L, prefs.values["since"])
        assertEquals("after", prefs.values["name"])
        assertEquals(42, prefs.values["untouched"])
        assertEquals(1, prefs.commits)
    }

    @Test
    fun invalidValuesAreSkipped() {
        val prefs = FakeSharedPreferences()
        val transfer = SharedPreferencesSettingsTransfer(Store("main", prefs, keys))
        listOf(
            "enabled" to entry("bool", "true"),
            "count" to entry("int", 2_147_483_648L),
            "count" to entry("int", 1.5),
            "since" to entry("long", java.math.BigInteger("99999999999999999999")),
            "ratio" to entry("float", "0.5"),
            "name" to entry("string", 5),
            "tags" to entry("stringSet", "a"),
            "layout" to JSONObject().put("v", JSONObject()), // no tag
        ).forEach { (key, value) ->
            val imported = transfer.importSettings(JSONObject().put("main", JSONObject().put(key, value)))
            assertEquals("$key $value", 0, imported.written)
            assertEquals("$key $value", 1, imported.skipped)
        }
        assertTrue(prefs.values.isEmpty())
        // Nothing to write: no commit.
        assertEquals(0, prefs.commits)
    }

    @Test
    fun importWritesEachStoreWithOneCommit() {
        val first = FakeSharedPreferences()
        val second = FakeSharedPreferences()
        val idle = FakeSharedPreferences()
        val transfer = SharedPreferencesSettingsTransfer(
            Store("first", first, listOf(Key.int("a"), Key.int("b"))),
            Store("second", second, listOf(Key.string("c"))),
            Store("idle", idle, listOf(Key.string("d"))),
        )
        val settings = JSONObject()
            .put("first", JSONObject().put("a", entry("int", 1)).put("b", entry("int", 2)))
            .put("second", JSONObject().put("c", entry("string", "x")))
        val imported = transfer.importSettings(settings)
        assertEquals(3, imported.written)
        assertEquals(listOf(1, 1, 0), listOf(first.commits, second.commits, idle.commits))
        // Safe to repeat with the same document.
        assertEquals(3, transfer.importSettings(settings).written)
        assertEquals(mapOf("a" to 1, "b" to 2), first.values)
    }

    @Test
    fun aFailedCommitIsAnIOException() {
        val prefs = FakeSharedPreferences().apply { commitSucceeds = false }
        val transfer = SharedPreferencesSettingsTransfer(Store("main", prefs, keys))
        assertThrows(IOException::class.java) { transfer.importSettings(JSONObject().put("main", JSONObject().put("name", entry("string", "x")))) }
        assertTrue(prefs.values.isEmpty())
    }

    @Test
    fun theExportIsSensitiveWhenASensitiveKeyIsWritten() {
        val keys = listOf(Key.string("token"), Key.string("name"))
        fun exportOf(values: Map<String, Any>, sensitive: Set<String>) =
            SharedPreferencesSettingsTransfer(Store("main", FakeSharedPreferences(values), keys, sensitive)).exportSettings()
        assertTrue(exportOf(mapOf("token" to "secret", "name" to "n"), setOf("token")).sensitive)
        assertFalse(exportOf(mapOf("name" to "n"), setOf("token")).sensitive)
        assertFalse(exportOf(mapOf("token" to "secret", "name" to "n"), emptySet()).sensitive)
        // A sensitive key with a value of another type is not written, so the export is not sensitive.
        assertFalse(exportOf(mapOf("token" to 5, "name" to "n"), setOf("token")).sensitive)
    }

    @Test
    fun storesAndKeysAreChecked() {
        val prefs = FakeSharedPreferences()
        assertThrows(IllegalArgumentException::class.java) { Key.int("") }
        assertThrows(IllegalArgumentException::class.java) { Store("", prefs, emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { Store("main", prefs, listOf(Key.int("a"), Key.string("a"))) }
        assertThrows(IllegalArgumentException::class.java) { Store("main", prefs, listOf(Key.int("a")), setOf("b")) }
        assertThrows(IllegalArgumentException::class.java) { SharedPreferencesSettingsTransfer(Store("main", prefs, emptyList()), Store("main", prefs, emptyList())) }
    }

    @Test
    fun aProviderMovesSettingsBetweenDevices() {
        fun engineOver(prefs: FakeSharedPreferences): PluginSettingsTransferEngine {
            val transfer = SharedPreferencesSettingsTransfer(Store("main", prefs, keys, setOf("name")))
            return PluginSettingsTransferEngine(
                identity = { PluginSettingsTransferEngine.Identity("org.autojs.plugin.sample", 20L, "2.0.0") },
                exporter = { transfer.exportSettings() },
                importer = { settings, _, _ -> transfer.importSettings(settings) },
            )
        }
        val source = full()
        val exported = engineOver(source).call(Contract.METHOD_EXPORT_SETTINGS, HOST, true, CallExtras(protocolVersion = 1, purpose = Contract.PURPOSE_BACKUP))!!
        assertEquals(7, exported.entries)
        assertEquals(true, exported.sensitive)

        val target = FakeSharedPreferences(mapOf("count" to 99, "local" to "kept"))
        val imported = engineOver(target).call(Contract.METHOD_IMPORT_SETTINGS, HOST, true, CallExtras(protocolVersion = 1, payload = exported.payload))!!
        assertNull(imported.error)
        assertEquals(7, imported.written)
        assertEquals(0, imported.skipped)
        assertEquals(false, imported.restartNeeded)
        assertEquals(-7, target.values["count"])
        assertEquals(source.values["tags"], target.values["tags"])
        assertEquals("kept", target.values["local"])
    }

    private companion object {
        const val HOST = "org.autojs.autojs6"
    }
}
