package org.autojs.plugin.common.api

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract

/**
 * Exports and imports listed keys of SharedPreferences in the typed form of the contract: `settings` maps each
 * [Store.name] to `{ "<key>": { "t": "<tag>", "v": <value> } }` with the tags of [Type], the form AutoJs6 uses for its
 * own category files. A [PluginSettingsTransferProvider] returns [exportSettings] from its `exportSettings` and
 * [importSettings] from its `importSettings`.
 *
 * - Export writes the listed keys that hold a value of the listed type; keys without a value, or with a value of
 *   another type, are left out. [Type.JSON] keys hold JSON text, written as the decoded JSON value.
 * - Import takes the entries of listed stores and keys whose tag is the listed one and whose value is valid, counts
 *   every other entry as skipped (an unknown store counts its entries, a store or entry that is not an object counts
 *   one), keeps the keys the document does not mention, and writes each store with one `commit()`; a failed commit is
 *   an [IOException] (answered with [Contract.ERROR_FAILED]).
 * - The export is sensitive when a key of a store's [Store.sensitiveKeys] is written.
 * - Import and undo ([PluginSettingsTransferProvider.Request.isUndo], since common-plugin-api 1.1.1) are taken alike;
 *   a provider that treats some keys differently on an undo filters the settings before it passes them on.
 */
class SharedPreferencesSettingsTransfer(stores: List<Store>) {

    constructor(vararg stores: Store) : this(stores.toList())

    /** Tags of the typed values. */
    enum class Type(val tag: String) {
        BOOL(Contract.TYPE_BOOL),
        INT(Contract.TYPE_INT),
        LONG(Contract.TYPE_LONG),
        FLOAT(Contract.TYPE_FLOAT),
        STRING(Contract.TYPE_STRING),
        STRING_SET(Contract.TYPE_STRING_SET),
        JSON(Contract.TYPE_JSON),
    }

    /** A key of a store and the type of its value. */
    class Key(val name: String, val type: Type) {

        init {
            require(name.isNotEmpty()) { "A key needs a name" }
        }

        companion object {
            @JvmStatic fun bool(name: String) = Key(name, Type.BOOL)
            @JvmStatic fun int(name: String) = Key(name, Type.INT)
            @JvmStatic fun long(name: String) = Key(name, Type.LONG)
            @JvmStatic fun float(name: String) = Key(name, Type.FLOAT)
            @JvmStatic fun string(name: String) = Key(name, Type.STRING)
            @JvmStatic fun stringSet(name: String) = Key(name, Type.STRING_SET)
            @JvmStatic fun json(name: String) = Key(name, Type.JSON)
        }
    }

    /**
     * The keys of [preferences] that take part, under [name] in the document; [sensitiveKeys] are the names of those
     * keys that hold secrets.
     */
    class Store @JvmOverloads constructor(
        val name: String,
        val preferences: SharedPreferences,
        val keys: List<Key>,
        val sensitiveKeys: Set<String> = emptySet(),
    ) {
        init {
            require(name.isNotEmpty()) { "A store needs a name" }
            val names = keys.map { it.name }
            require(names.toSet().size == names.size) { "Duplicate keys in store \"$name\": $names" }
            require(names.containsAll(sensitiveKeys)) { "Sensitive keys of store \"$name\" must be listed keys: ${sensitiveKeys - names.toSet()}" }
        }
    }

    private val stores: List<Store> = stores.toList().also { list ->
        val names = list.map { it.name }
        require(names.toSet().size == names.size) { "Duplicate store names: $names" }
    }

    /** The listed keys that hold a value, with the number of entries and whether a sensitive key is among them. */
    fun exportSettings(): PluginSettingsTransferProvider.Exported {
        val settings = JSONObject()
        var entries = 0
        var sensitive = false
        stores.forEach { store ->
            val all = store.preferences.all
            val values = JSONObject()
            store.keys.forEach { key ->
                val value = encode(key.type, all[key.name]) ?: return@forEach
                values.put(key.name, JSONObject().put(Contract.VALUE_KEY_TYPE, key.type.tag).put(Contract.VALUE_KEY_VALUE, value))
                entries++
                if (key.name in store.sensitiveKeys) sensitive = true
            }
            if (values.length() > 0) settings.put(store.name, values)
        }
        return PluginSettingsTransferProvider.Exported(settings, entries, sensitive)
    }

    /** Writes the valid entries of [settings] and counts the others as skipped. */
    @Throws(IOException::class)
    fun importSettings(settings: JSONObject): PluginSettingsTransferProvider.Imported {
        val byName = stores.associateBy { it.name }
        val pending = LinkedHashMap<Store, MutableList<Pair<Key, Any>>>()
        var skipped = 0
        settings.keys().forEach { storeName ->
            val store = byName[storeName]
            val values = settings.opt(storeName) as? JSONObject
            if (store == null || values == null) {
                skipped += values?.length() ?: 1
                return@forEach
            }
            val keys = store.keys.associateBy { it.name }
            values.keys().forEach { name ->
                val key = keys[name]
                val entry = values.opt(name) as? JSONObject
                val decoded = if (key != null && entry != null && entry.opt(Contract.VALUE_KEY_TYPE) == key.type.tag) {
                    decode(key.type, entry.opt(Contract.VALUE_KEY_VALUE))
                } else null
                if (key == null || decoded == null) skipped++ else pending.getOrPut(store) { ArrayList() }.add(key to decoded)
            }
        }
        var written = 0
        pending.forEach { (store, entries) ->
            val editor = store.preferences.edit()
            entries.forEach { (key, value) -> put(editor, key, value) }
            if (!editor.commit()) throw IOException("Could not write the settings of store \"${store.name}\"")
            written += entries.size
        }
        return PluginSettingsTransferProvider.Imported(written, skipped)
    }

    private companion object {

        /** The JSON value of a stored [raw] of [type], or null when it has another type or cannot be written. */
        fun encode(type: Type, raw: Any?): Any? = when (type) {
            Type.BOOL -> raw as? Boolean
            Type.INT -> raw as? Int
            Type.LONG -> raw as? Long
            Type.FLOAT -> (raw as? Float)?.takeIf { it.isFinite() }
            Type.STRING -> raw as? String
            Type.STRING_SET -> (raw as? Set<*>)?.takeIf { set -> set.all { it is String } }?.let { set -> JSONArray(set.map { it as String }.sorted()) }
            Type.JSON -> (raw as? String)?.let(::parseJsonOrNull)
        }

        /** The stored value of a JSON [value] of [type], or null when it is not valid. */
        fun decode(type: Type, value: Any?): Any? = when (type) {
            Type.BOOL -> value as? Boolean
            Type.INT -> PluginSettingsTransferEngine.integralOrNull(value)?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
            Type.LONG -> PluginSettingsTransferEngine.integralOrNull(value)
            Type.FLOAT -> PluginSettingsTransferEngine.finiteFloatOrNull(value)
            Type.STRING -> value as? String
            Type.STRING_SET -> (value as? JSONArray)?.let(::stringsOrNull)
            Type.JSON -> jsonTextOrNull(value)
        }

        fun put(editor: SharedPreferences.Editor, key: Key, value: Any) {
            when (key.type) {
                Type.BOOL -> editor.putBoolean(key.name, value as Boolean)
                Type.INT -> editor.putInt(key.name, value as Int)
                Type.LONG -> editor.putLong(key.name, value as Long)
                Type.FLOAT -> editor.putFloat(key.name, value as Float)
                Type.STRING, Type.JSON -> editor.putString(key.name, value as String)
                Type.STRING_SET -> @Suppress("UNCHECKED_CAST") editor.putStringSet(key.name, value as Set<String>)
            }
        }

        fun parseJsonOrNull(text: String): Any? = try {
            val tokener = JSONTokener(text)
            tokener.nextValue().takeIf { it != JSONObject.NULL && tokener.nextClean() == 0.toChar() }
        } catch (_: JSONException) {
            null
        }

        fun jsonTextOrNull(value: Any?): String? = when (value) {
            is JSONObject, is JSONArray -> value.toString()
            is String -> JSONObject.quote(value)
            is Boolean -> value.toString()
            is Number -> try {
                JSONObject.numberToString(value)
            } catch (_: JSONException) {
                null
            }
            else -> null
        }

        fun stringsOrNull(array: JSONArray): Set<String>? {
            val result = LinkedHashSet<String>()
            for (i in 0 until array.length()) result.add(array.opt(i) as? String ?: return null)
            return result
        }
    }
}
