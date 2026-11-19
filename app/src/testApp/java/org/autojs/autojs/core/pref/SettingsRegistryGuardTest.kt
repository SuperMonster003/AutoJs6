package org.autojs.autojs.core.pref

import org.autojs.autojs.core.pref.archive.SettingsEffects
import org.autojs.autojs.core.pref.deploy.DeploymentItems
import org.autojs.autojs.core.pref.keys.JsonFileStores
import org.autojs.autojs.core.pref.store.SettingsStores
import org.autojs.autojs.core.pref.store.StoreId
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

/**
 * Guard tests T5 (a) - (f) of docs/settings/ROADMAP.md (P1.3, (d) since P14.1). The registry ([SettingsRegistry.describe]) and
 * the registered stores ([SettingsStores.registeredIds]) are what is migrated; `tools/settings/classification.json`
 * (P0.3) is the initial allow list of what is still "pending migration". A test fails only for names that are in
 * neither (a new `key_*` resource, a new `getSharedPreferences(` file name, a new deployment kind), for stale
 * allow-list entries and for declarations that disagree with the allow list; each test prints its pending count.
 *
 * - (a) every `key_*` string resource is registered (Setting / State / Cache / ValueConstant / Excluded) or pending; a
 *   candidate value may also name one stored key (P4.1), which its classification entry states as "storedAs".
 * - (b) every `getSharedPreferences(` file name in the sources is registered or pending (the store layer itself in
 *   `core/pref/store/` is exempt); names are resolved from literals, constants, string resources and
 *   `prefix + ...` concatenations, and the few calls that need more are listed in [MANUAL_STORE_NAMES]. A registered
 *   store ([SettingsRegistry.stores], P3) agrees with its classification.json entry: an excluded one is Excluded and
 *   holds no declared keys, any other one holds declared keys of the classified category and kind, and every key in a
 *   named store belongs to a registered one. Likewise every source that names a JSON file under `filesDir` /
 *   `noBackupFilesDir` (P5.1) is in classification.json (`jsonFileStores`, Cache or Excluded), and the JSON file names
 *   in it are the stores it claims there ([JsonFileStores], excluded and without keys) or listed as names of other files.
 * - (c) every key has exactly one category, every category except the data ones has at least one entry, and only
 *   `credentials` holds sensitive entries.
 * - (d) only the store layer (`core/pref/store/`) and `PreferenceFragmentCompat` subclasses read
 *   `PreferenceManager.getDefaultSharedPreferences`, and `core/pref` keeps no `@Deprecated` entries (T14, P14.1).
 * - (e) every deployment kind in use has a registered implementation (`DeploymentItems`, P7.6).
 * - (f) every `APPLY` key has an entry of the effect table `SettingsEffects` (T12, P7.4), and the table binds only
 *   `APPLY` keys, each once.
 *
 * zh-CN: ROADMAP T5 守卫 (a) - (f) (P1.3, (d) 自 P14.1 起: 默认 SharedPreferences 只经存储层或 PreferenceFragmentCompat 子类读取,
 * core/pref 中没有 @Deprecated 入口). 注册表与已登记存储为 "已迁移", `classification.json` (P0.3) 为 "待迁移" 的初始
 * 允许清单. 只有两边都没有的名称 (新的 `key_*` 资源, 新的 `getSharedPreferences(` 文件名, 新的部署项种类), 允许清单中失效的条目,
 * 以及声明与允许清单不一致时才失败; 每个测试输出待迁移计数. (f) 为 P7.4 加入的 T12 守卫: 每个 `APPLY` 键都有生效表 `SettingsEffects`
 * 的入口, 生效表只绑定 `APPLY` 键且每个键只绑定一次.
 */
class SettingsRegistryGuardTest {

    @Test
    fun a_everyKeyResourceIsRegisteredOrPending() {
        val rows = registryRows()
        val classified = classification.section("keys")
        val registeredByName = rows.filter { it.store == DEFAULT_STORE }.groupBy { it.name }
        val unknown = mutableListOf<String>()
        val mismatched = mutableListOf<String>()
        var pending = 0
        keyResources.forEach { (resName, value) ->
            val named = registeredByName[value]
            val entry = classified[resName]
            when {
                named != null -> entry?.let { mismatch(resName, named, it) }?.let(mismatched::add)
                entry != null -> pending++
                else -> unknown.add(resName)
            }
        }
        val stale = classified.keys - keyResources.keys
        val literals = classification.section("literalKeys")
        val strayRows = rows.filter { it.store == DEFAULT_STORE && it.name !in keyResources.values }.filter { row ->
            val entry = literals.entries.firstOrNull { matchesLiteral(it.key, row.name, row.family) }
            if (entry != null) mismatch(row.name, row, entry.value)?.let(mismatched::add)
            entry == null
        }
        println("T5 a: key_* resources ${keyResources.size}, registered ${keyResources.size - pending - unknown.size}, pending migration $pending ${kindCounts(classified, keyResources.keys.filter { registeredByName[keyResources[it]] == null })}")
        assertNone("key_* resources neither registered nor in classification.json (classify them, then declare them)", unknown)
        assertNone("classification.json keys without a key_* resource", stale.toList())
        assertNone("registered default-store names that are neither key_* values nor classification.json literal keys", strayRows.map { it.name })
        assertNone("declarations that disagree with classification.json (update one of them)", mismatched)
    }

    @Test
    fun b_everySharedPreferencesFileIsRegisteredOrPending() {
        val classified = classification.section("namedStores")
        // Reading SettingsRegistry.stores registers the declared stores (NamedStores).
        val declared = SettingsRegistry.stores
        val registeredIds = (declared + SettingsStores.registeredIds).filter { !it.isDefault && it.backend == StoreId.Backend.SHARED_PREFERENCES }.associateBy { it.name }
        val registered = registeredIds.keys
        val calls = storeCalls()
        val unresolved = calls.filter { it.names.isEmpty() }
        val unknown = calls.filter { it.names.isNotEmpty() }.flatMap { call ->
            call.names.filter { it !in registered && it !in classified }.map { "$it (${call.where})" }
        }
        val seen = calls.flatMap { it.names }.toSet()
        val stale = classified.keys - seen - registered
        val pending = classified.keys - registered
        val rows = registryRows()
        val mismatched = registeredIds.values.mapNotNull { id -> storeMismatch(id, classified[id.name], rows.filter { it.store == id.name }) }
        val undeclaredStores = rows.filter { it.store != DEFAULT_STORE && it.store !in declared.map(StoreId::name) }.map { "${it.store}:${it.name}" }
        println("T5 b: getSharedPreferences( calls ${calls.size} in ${calls.map { it.file }.toSet().size} files, store names ${seen.size}, registered ${registered.size} ${kindCounts(classified, registered)}, pending migration ${pending.size} ${kindCounts(classified, pending)}")
        assertNone("getSharedPreferences( calls whose file name cannot be resolved (register the store or add the call to MANUAL_STORE_NAMES)", unresolved.map { "${it.where}: ${it.arg}" })
        assertNone("SharedPreferences files neither registered in SettingsStores nor in classification.json", unknown)
        assertNone("classification.json named stores neither registered nor opened by a getSharedPreferences( call", stale.toList())
        assertNone("registered stores that disagree with classification.json (update one of them)", mismatched)
        assertNone("declared keys in a named store that NamedStores does not declare", undeclaredStores)
    }

    @Test
    fun b_everyFilesDirJsonFileIsRegistered() {
        val classified = classification.section("jsonFileStores")
        // Reading SettingsRegistry.fileStores registers the declared JSON file stores (JsonFileStores, P5.1).
        val declared = SettingsRegistry.fileStores
        val declaredNames = declared.map { it.name }.toSet()
        val found = jsonFileSources()
        val unknown = (found.keys - classified.keys).map { "$it (${found.getValue(it).joinToString()})" }
        val stale = classified.keys - found.keys
        val problems = mutableListOf<String>()
        val claims = mutableListOf<String>()
        classified.forEach { (file, entry) ->
            val kind = entry["kind"] as String
            if (kind != SettingKind.CACHE.label && kind != SettingKind.EXCLUDED.label) problems.add("$file: classified $kind, a JSON file store holds no settings or states")
            val stores = names(entry, "stores")
            val others = names(entry, "otherJsonNames")
            claims.addAll(stores)
            stores.filter { it !in declaredNames }.forEach { problems.add("$file: $it is not declared in JsonFileStores") }
            val literals = found[file] ?: return@forEach
            literals.filter { name -> name !in others && stores.none { namesJsonFile(name, it) } }.forEach { problems.add("$file: \"$it\" names none of its stores (add the store, or the name to otherJsonNames)") }
            stores.filter { store -> literals.none { namesJsonFile(it, store) } }.forEach { problems.add("$file: $it is not named in the file") }
            others.filter { it !in literals }.forEach { problems.add("$file: otherJsonNames \"$it\" is not in the file") }
        }
        val claimedTwice = claims.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        val unclaimed = declaredNames - claims.toSet()
        val rows = registryRows()
        declared.forEach { id ->
            if (id.backend != StoreId.Backend.JSON_FILE || !id.excluded) problems.add("$id: a JSON file store is an excluded JSON_FILE id")
            if (id !in SettingsStores.registeredIds) problems.add("$id: not registered in SettingsStores")
            rows.filter { it.store == id.name }.forEach { problems.add("$id: declares ${it.name}") }
        }
        println("T5 b (filesDir JSON): source files ${found.size} (manual ${MANUAL_JSON_FILE_SOURCES.size}), JSON file stores ${declared.size}, classified ${kindCounts(classified, classified.keys)}, sources without a store ${classified.count { names(it.value, "stores").isEmpty() }}")
        assertNone("source files naming JSON files under filesDir that classification.json does not list (classify them, then declare their stores in JsonFileStores)", unknown)
        assertNone("classification.json JSON file stores whose source no longer names a JSON file under filesDir", stale.toList())
        assertNone("JSON file stores claimed by more than one classification.json entry", claimedTwice.toList())
        assertNone("JsonFileStores declarations that no classification.json entry claims", unclaimed.toList())
        assertNone("JSON file store problems", problems)
    }

    @Test
    fun c_categoriesAreConsistent() {
        val rows = registryRows()
        // A candidate value may also name a stored key (P4.1); any other name is registered once.
        val duplicates = rows.groupBy { it.store to it.name }.filterValues { !isOnceOrCandidateAndKey(it) }.keys.map { "${it.first}:${it.second}" }
        assertNone("names registered more than once", duplicates)
        val categoryIds = SettingCategory.ALL.map { it.id }.toSet()
        val dataIds = SettingCategory.ALL.filter { it.isData }.map { it.id }.toSet()
        val problems = mutableListOf<String>()
        rows.forEach { row ->
            when (row.kind) {
                SettingKind.SETTING -> if (row.category == null || row.category == SettingCategory.OTHER.id || row.category in dataIds) problems.add("${row.name}: Setting in ${row.category}")
                SettingKind.STATE -> if (row.category != SettingCategory.OTHER.id) problems.add("${row.name}: State in ${row.category}")
                else -> if (row.category != null) problems.add("${row.name}: ${row.kind.label} with category ${row.category}")
            }
        }
        val declared = (SettingsRegistry.keys + SettingsRegistry.families.map { it.template }).filterIsInstance<SettingKey<*>>()
        declared.filter { it.sensitive != (it.category == SettingCategory.CREDENTIALS) }.forEach { problems.add("${it.store}:${it.name}: sensitive outside credentials") }
        val sensitive = declared.filter { it.sensitive }

        // The combined view: registered rows and the pending Setting / State entries of classification.json.
        val entries = mutableListOf<Pair<String, String>>()
        rows.filter { it.category != null }.forEach { entries.add(it.category!! to "${it.store}:${it.name}") }
        listOf("keys", "literalKeys", "namedStores").forEach { section ->
            classification.section(section).forEach { (name, entry) ->
                val kind = entry["kind"] as String
                val category = entry["category"] as String?
                if (kind == "Setting" || kind == "State") {
                    if (category == null || category !in categoryIds || category in dataIds) problems.add("$section/$name: $kind in $category")
                    if (kind == "State" && category != SettingCategory.OTHER.id) problems.add("$section/$name: State in $category")
                    if (kind == "Setting" && category == SettingCategory.OTHER.id) problems.add("$section/$name: Setting in other")
                    entries.add((category ?: "?") to "$section/$name")
                } else if (category != null) {
                    problems.add("$section/$name: $kind with category $category")
                }
                storedAs(entry)?.let { stored ->
                    if (kind != SettingKind.VALUE_CONSTANT.label || stored["kind"] != SettingKind.STATE.label || stored["category"] != SettingCategory.OTHER.id) {
                        problems.add("$section/$name: storedAs ${stored["kind"]} in ${stored["category"]} for a $kind (only a ValueConstant may also name a State)")
                    } else {
                        entries.add(SettingCategory.OTHER.id to "$section/$name (storedAs)")
                    }
                }
            }
        }
        val empty = SettingCategory.ALL.filter { !it.isData && entries.none { e -> e.first == it.id } }.map { it.id }
        val pendingKeyNames = classification.section("keys").filterValues { it["kind"] == "Setting" || it["kind"] == "State" }.keys.mapNotNull { keyResources[it] }
        val overlap = classification.section("literalKeys").filter { (name, entry) -> (entry["kind"] == "Setting" || entry["kind"] == "State") && entry["store"] == DEFAULT_STORE && name in pendingKeyNames }.keys
        println("T5 c: categories ${SettingCategory.ALL.size}, entries ${entries.size} (registered ${rows.count { it.category != null }}), sensitive declarations ${sensitive.size} in ${sensitive.map { it.store }.toSet().size} stores, all in credentials")
        assertNone("category problems", problems)
        assertNone("categories without any entry", empty)
        assertNone("names in two places", overlap.toList())
    }

    @Test
    fun e_deploymentKindsHaveImplementationsOrArePending() {
        val declared = SettingsRegistry.deploymentKinds(registryRows())
        val classified = listOf("keys", "literalKeys").flatMap { classification.section(it).values }.mapNotNull { it["deployment"] as String? }
        val known = DeploymentKind.values().map { it.name }.toSet()
        assertNone("classification.json deployment kinds that DeploymentKind does not define", classified.filter { it !in known })
        val used = declared + classified.map(DeploymentKind::valueOf)
        val pending = used - DeploymentItems.KINDS
        println("T5 e: deployment kinds in use ${used.size}, implemented ${used.size - pending.size}, pending implementation ${pending.size} $pending")
        // Since P7.6 the implementations cover every kind in use.
        assertTrue("deployment kinds without an implementation: $pending", pending.isEmpty())
    }

    @Test
    fun f_applyKeysHaveEffectEntries() {
        val table = SettingsEffects.TABLE
        val bound = table.values.flatten()
        val applyRows = registryRows().filter { it.effect == SettingEffect.APPLY }
        assertNone(
            "APPLY keys without an entry of SettingsEffects (T12)",
            applyRows.filter { row -> row.family || bound.none { it.store.name == row.store && it.name == row.name } }.map { "${it.store}:${it.name}" },
        )
        assertNone("SettingsEffects entries bound to keys that are not APPLY", bound.filter { (it as? SettingKey<*>)?.effect != SettingEffect.APPLY }.map { it.name })
        assertNone("keys bound to two entries", bound.groupBy { it.store.name to it.name }.filterValues { it.size > 1 }.keys.map { "${it.first}:${it.second}" })
        assertNone("entries without keys", SettingsEffects.Entry.values().filter { table[it].isNullOrEmpty() }.map { it.name })
        println("T12: APPLY keys ${applyRows.size}, entries ${table.size}")
    }

    @Test
    fun d_defaultPreferencesOnlyThroughTheStoreLayer() {
        val callers = sources.filter { (_, text) -> text.lines().any { !isCommentLine(it) && "getDefaultSharedPreferences" in it } }.keys
        val allowed = callers.filter { it.startsWith("core/pref/store/") || PREFERENCE_FRAGMENT.containsMatchIn(sources.getValue(it)) }
        println("T5 d: getDefaultSharedPreferences callers ${callers.size}, in the store layer or PreferenceFragmentCompat subclasses ${allowed.size}")
        assertNone("sources reading the default SharedPreferences outside the store layer (use SettingsStores.default or a declared key)", (callers - allowed.toSet()).toList())
        // The deprecated entries of core/pref went away in P14.1 (T14); new ones point callers at code that is gone soon.
        assertNone(
            "@Deprecated entries in core/pref (T14 removed them; migrate the callers instead)",
            sources.filterKeys { it.startsWith("core/pref/") }.flatMap { (file, text) ->
                text.lines().withIndex().filter { (_, line) -> !isCommentLine(line) && "@Deprecated" in line }.map { "$file:${it.index + 1}" }
            },
        )
    }

    @Test
    fun describeTurnsDeclarationsIntoRows() {
        val domain = object : SettingsDomain {
            override val keys = listOf<PrefKey<*>>(
                SettingKey.Str(name = "key_\$_working_directory", category = SettingCategory.EXPLORER, default = SettingDefault.computed("R.string.default_key_working_directory") { "Scripts" }, deployment = DeploymentKind.CREATE_DIRECTORY),
                SettingKey.Bool(name = "key_\$_foreground_service", category = SettingCategory.GENERAL, default = SettingDefault.of(false), effect = SettingEffect.APPLY),
                StateKey.long(name = "key_\$_last_updates_checked", default = SettingDefault.of(-1L)),
                CacheKey.str(name = "key_\$_root_manager_apps_cache", default = SettingDefault.None),
            )
            override val names = listOf(RegisteredName(kind = SettingKind.VALUE_CONSTANT, literalName = "key_\$_night_mode_follow_system"))
        }
        val rows = SettingsRegistry.describe(listOf(domain))
        assertEquals(
            listOf(
                SettingDescriptor("key_\$_working_directory", "string", "default", "explorer", "R.string.default_key_working_directory", SettingEffect.NONE, SettingKind.SETTING, DeploymentKind.CREATE_DIRECTORY),
                SettingDescriptor("key_\$_foreground_service", "bool", "default", "general", "false", SettingEffect.APPLY, SettingKind.SETTING),
                SettingDescriptor("key_\$_last_updates_checked", "long", "default", "other", "-1", SettingEffect.NONE, SettingKind.STATE),
                SettingDescriptor("key_\$_root_manager_apps_cache", "string", "default", null, null, SettingEffect.NONE, SettingKind.CACHE),
                SettingDescriptor("key_\$_night_mode_follow_system", "string", "default", null, null, SettingEffect.NONE, SettingKind.VALUE_CONSTANT),
            ),
            rows,
        )
        val grouped = SettingsRegistry.byCategory(rows)
        assertEquals(SettingCategory.ALL, grouped.keys.toList())
        assertEquals(listOf("key_\$_last_updates_checked"), grouped.getValue(SettingCategory.OTHER).map { it.name })
        assertEquals(setOf(DeploymentKind.CREATE_DIRECTORY), SettingsRegistry.deploymentKinds(rows))
        assertEquals(rows.map { it.toSpec() }, rows.map { it.toSpec().toDescriptor().toSpec() })
    }

    // ------------------------------------------------------------------------------------------------- helpers

    private class StoreCall(val file: String, val line: Int, val arg: String, val names: List<String>) {
        val where get() = "$file:$line"
    }

    private fun registryRows(): List<SettingDescriptor> = SettingsRegistry.describe()

    /** One row, or a candidate value ([SettingKind.VALUE_CONSTANT]) and a stored key of the same name (P4.1). */
    private fun isOnceOrCandidateAndKey(rows: List<SettingDescriptor>): Boolean =
        rows.size == 1 || rows.size == 2 && rows.count { it.kind == SettingKind.VALUE_CONSTANT } == 1 && rows.none { it.kind == SettingKind.EXCLUDED }

    @Suppress("UNCHECKED_CAST")
    private fun storedAs(entry: Map<String, Any?>): Map<String, Any?>? = entry["storedAs"] as Map<String, Any?>?

    /**
     * The rows of one `key_*` value against its classification [entry]. A candidate value that also names a stored key
     * (P4.1: `key_timed_task_backend_alarm` is a candidate of the timed task backend and the name of the exact alarm
     * prompt) has two rows: the ValueConstant row agrees with the entry and the other one with its "storedAs" part.
     * zh-CN: 一个 `key_*` 值的登记行与其分类条目的核对. 同时作为存储键名的候选值 (P4.1) 有两行: 设置值常量行对应条目本身,
     * 另一行对应条目的 "storedAs" 部分.
     */
    private fun mismatch(name: String, rows: List<SettingDescriptor>, entry: Map<String, Any?>): String? {
        val stored = storedAs(entry)
        if (rows.size == 1) {
            val row = rows.single()
            return if (stored != null) "$name: classified with storedAs ${stored["kind"]}, declared only as ${row.kind.label}" else mismatch(name, row, entry)
        }
        if (!isOnceOrCandidateAndKey(rows)) return "$name: registered ${rows.size} times (${rows.map { it.kind.label }})"
        stored ?: return "$name: also declared as ${rows.first { it.kind != SettingKind.VALUE_CONSTANT }.kind.label}, classification.json has no storedAs"
        return mismatch(name, rows.first { it.kind == SettingKind.VALUE_CONSTANT }, entry)
            ?: mismatch(name, rows.first { it.kind != SettingKind.VALUE_CONSTANT }, stored)
    }

    private fun mismatch(name: String, row: SettingDescriptor, entry: Map<String, Any?>): String? {
        val kind = entry["kind"] as String
        val category = entry["category"] as String?
        val deployment = entry["deployment"] as String?
        val effect = entry["effect"] as String? ?: SettingEffect.NONE.name
        return when {
            row.kind.label != kind -> "$name: declared ${row.kind.label}, classified $kind"
            row.category != category -> "$name: declared in ${row.category}, classified in $category"
            row.deployment?.name != deployment -> "$name: declared deployment ${row.deployment}, classified $deployment"
            row.kind == SettingKind.SETTING && row.effect.name != effect -> "$name: declared effect ${row.effect}, classified $effect"
            else -> null
        }
    }

    /** Why a registered store [id] disagrees with its classification [entry], given the declared [rows] in it; null when it agrees. */
    private fun storeMismatch(id: StoreId, entry: Map<String, Any?>?, rows: List<SettingDescriptor>): String? {
        val kind = entry?.get("kind") as String? ?: return "${id.name}: registered but not in classification.json"
        val category = entry["category"] as String?
        return when {
            id.excluded != (kind == SettingKind.EXCLUDED.label) -> "${id.name}: registered ${if (id.excluded) "excluded" else "as a store"}, classified $kind"
            id.excluded -> if (rows.isNotEmpty()) "${id.name}: excluded but declares ${rows.size} keys" else null
            rows.isEmpty() -> "${id.name}: registered without declared keys"
            rows.none { it.category == category } -> "${id.name}: classified in $category, declared in ${rows.map { it.category }.toSet()}"
            kind == SettingKind.STATE.label && rows.any { it.kind != SettingKind.STATE } -> "${id.name}: classified State, declares ${rows.map { it.kind.label }.toSet()}"
            kind == SettingKind.SETTING.label && rows.none { it.kind == SettingKind.SETTING } -> "${id.name}: classified Setting, declares no Setting"
            else -> null
        }
    }

    private fun kindCounts(section: Map<String, Map<String, Any?>>, names: Collection<String>): String =
        names.mapNotNull { section[it]?.get("kind") as String? }.groupingBy { it }.eachCount().toSortedMap().toString()

    private fun assertNone(message: String, items: List<String>) {
        if (items.isNotEmpty()) fail("$message (${items.size}):\n  " + items.sorted().joinToString("\n  "))
    }

    companion object {

        private const val DEFAULT_STORE = "default"

        /**
         * `getSharedPreferences(` calls whose argument the generic rules cannot resolve: (file, argument) -> names.
         * Same cases as `MANUAL_STORE_NAMES` in tools/settings/inventory.py.
         */
        private val MANUAL_STORE_NAMES = mapOf(
            ("runtime/api/modules/storages/Storages.kt" to "it") to listOf("autojs.localstorage.*"),
            ("ui/wizard/WizardProfileStore.kt" to "spName") to listOf("permission_wizard", "plugin_install_wizard"),
            ("engine/NodeBridgeProtocol.kt" to "storagePreferencesName(storeName)") to listOf("autojs.node.storage.*.*.*"),
        )

        /**
         * Source files whose JSON files lie in a directory that another source passes in, so that they name no
         * `filesDir` of their own: display path -> that source. Same cases as `MANUAL_JSON_FILE_SOURCES` in
         * tools/settings/inventory.py.
         */
        private val MANUAL_JSON_FILE_SOURCES = mapOf(
            "core/accessibility/codegen/store/ModelStore.kt" to "ui/settings/codegen/CodegenModelStoreFactory.kt",
        )

        /** A class declaration that extends `PreferenceFragmentCompat`, the other place guard (d) allows. */
        private val PREFERENCE_FRAGMENT = Regex("""(?::\s*|\bextends\s+)PreferenceFragmentCompat\b""")

        private val FILES_DIR = Regex("""\b(?:filesDir|getFilesDir\(\)|noBackupFilesDir|getNoBackupFilesDir\(\))""")
        private val JSON_LITERAL = Regex(""""([^"]*\.json)"""")

        private lateinit var root: File
        private lateinit var classification: Map<String, Any?>
        private lateinit var keyResources: Map<String, String>
        private lateinit var sources: Map<String, String>
        private lateinit var resources: AutoCloseable

        @BeforeClass
        @JvmStatic
        fun load() {
            // Declared keys resolve their names from res/values in JVM tests (P2).
            resources = SettingsTestResources.install()
            root = SettingsTestResources.root
            @Suppress("UNCHECKED_CAST")
            classification = SettingsJson.parse(File(root, "tools/settings/classification.json").readText()) as Map<String, Any?>
            val resources = LinkedHashMap<String, String>()
            File(root, "app/src/main/res/values").listFiles { f -> f.name.endsWith(".xml") }!!.sorted().forEach { file ->
                Regex("<string\\s+name=\"(key_[^\"]+)\"[^>]*>([^<]*)</string>").findAll(file.readText()).forEach { resources[it.groupValues[1]] = it.groupValues[2] }
            }
            keyResources = resources
            // Shared code lives in main and the host UI cluster in the app flavor (inrt-slim P4.3); keys stay package-relative.
            sources = listOf("main", "app").map { File(root, "app/src/$it/java/org/autojs/autojs") }.filter { it.isDirectory }
                .flatMap { base ->
                    base.walkTopDown().filter { it.isFile && (it.name.endsWith(".kt") || it.name.endsWith(".java")) }
                        .map { it.relativeTo(base).invariantSeparatorsPath to it.readText() }.toList()
                }.toMap()
        }

        @AfterClass
        @JvmStatic
        fun restore() {
            resources.close()
        }

        @Suppress("UNCHECKED_CAST")
        private fun Map<String, Any?>.section(name: String): Map<String, Map<String, Any?>> =
            (this[name] as Map<String, Any?>).filterKeys { !it.startsWith("_") }.mapValues { it.value as Map<String, Any?> }

        /**
         * A classification literal key matches a name exactly, as a prefix (ends with "_") or as a glob ("*"); the row
         * of a key family (named by its prefix, P3) matches the prefix entry itself or a glob that starts with it.
         */
        private fun matchesLiteral(pattern: String, name: String, family: Boolean = false): Boolean = when {
            family -> pattern == name || ("*" in pattern && pattern.substringBefore("*") == name)
            "*" in pattern -> Regex(pattern.split("*").joinToString(".*") { Regex.escape(it) }).matches(name)
            pattern.endsWith("_") -> name.startsWith(pattern)
            else -> name == pattern
        }

        private fun storeCalls(): List<StoreCall> = sources.filterKeys { !it.startsWith("core/pref/store/") }.flatMap { (file, text) ->
            Regex("""\bgetSharedPreferences\(""").findAll(text).mapNotNull { match ->
                val line = text.substring(0, match.range.first).count { it == '\n' } + 1
                val lineText = text.lineSequence().drop(line - 1).first().trim()
                if (lineText.startsWith("//") || lineText.startsWith("*") || lineText.startsWith("/*")) return@mapNotNull null
                val arg = firstArgument(text, match.range.last + 1)
                StoreCall(file, line, arg, MANUAL_STORE_NAMES[file to arg] ?: listOfNotNull(resolveName(arg, file, text)))
            }.toList()
        }

        private fun isCommentLine(line: String): Boolean = line.trim().let { it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") }

        /**
         * Display path -> the JSON file names (string literals ending in `.json`, with `*` for templates) of every
         * source that names `filesDir` / `noBackupFilesDir` and such a literal (the heuristic of inventory.py), and of
         * [MANUAL_JSON_FILE_SOURCES].
         */
        private fun jsonFileSources(): Map<String, List<String>> = sources.mapNotNull { (file, text) ->
            val lines = text.lines().filter { !isCommentLine(it) }
            val inFilesDir = lines.any { FILES_DIR.containsMatchIn(it) } ||
                MANUAL_JSON_FILE_SOURCES[file]?.let { owner -> sources[owner]?.lines()?.any { !isCommentLine(it) && FILES_DIR.containsMatchIn(it) } } == true
            val names = lines.flatMap { line -> JSON_LITERAL.findAll(line).map { wildcard(it.groupValues[1]) }.toList() }.distinct()
            if (inFilesDir && names.isNotEmpty()) file to names else null
        }.toMap()

        /** `${...}` and `$name` in a string literal become `*`, as in inventory.py. */
        private fun wildcard(literal: String): String {
            val out = StringBuilder()
            var i = 0
            while (i < literal.length) {
                val next = literal.getOrNull(i + 1)
                when {
                    literal[i] == '$' && next == '{' -> i = literal.indexOf('}', i).let { if (it < 0) literal.length else it + 1 }.also { out.append('*') }
                    literal[i] == '$' && next != null && (next.isLetter() || next == '_') -> {
                        i++
                        while (i < literal.length && (literal[i].isLetterOrDigit() || literal[i] == '_')) i++
                        out.append('*')
                    }
                    else -> out.append(literal[i++])
                }
            }
            return out.toString()
        }

        /**
         * A JSON file name of the sources names a declared store when it is the store's name, its end after a `/`, or a
         * suffix starting with `*` or `.` (`"$id.json"` is scanned as `*.json`, a temporary file suffix as `.json`).
         */
        private fun namesJsonFile(literal: String, store: String): Boolean =
            store == literal || store.endsWith("/$literal") || (literal.startsWith("*") || literal.startsWith(".")) && store.endsWith(literal)

        private fun names(entry: Map<String, Any?>, field: String): List<String> = (entry[field] as List<*>?).orEmpty().map { it as String }

        private fun firstArgument(text: String, start: Int): String {
            var depth = 0
            var i = start
            var quote: Char? = null
            while (i < text.length) {
                val c = text[i]
                when {
                    quote != null -> if (c == '\\') i++ else if (c == quote) quote = null
                    c == '"' || c == '\'' -> quote = c
                    c == '(' || c == '[' || c == '{' -> depth++
                    (c == ')' || c == ']' || c == '}') && depth > 0 -> depth--
                    (c == ',' || c == ')') && depth == 0 -> return text.substring(start, i).trim()
                }
                i++
            }
            return text.substring(start).trim()
        }

        /** Resolves a file name expression: "literal", CONSTANT / Owner.CONSTANT, R.string.x, prefix + rest. */
        private fun resolveName(expr: String, file: String, text: String): String? {
            Regex("^\"([^\"]*)\"$").find(expr)?.let { return it.groupValues[1] }
            Regex("""R\.string\.(\w+)""").find(expr)?.let { return keyResources[it.groupValues[1]] }
            val plus = expr.indexOf(" + ")
            if (plus > 0) return resolveName(expr.substring(0, plus).trim(), file, text)?.let { "$it*" }
            val m = Regex("""^(?:(\w+)\.)?([A-Za-z_]\w*)$""").find(expr) ?: return null
            val owner = m.groupValues[1]
            val name = m.groupValues[2]
            val decl = Regex("""\b${Regex.escape(name)}\b\s*(?::\s*String\s*)?=\s*"([^"]*)"""")
            decl.find(text)?.let { return it.groupValues[1] }
            if (owner.isNotEmpty()) {
                sources.entries.firstOrNull { it.key.substringAfterLast('/').substringBeforeLast('.') == owner }?.value?.let { ownerText ->
                    decl.find(ownerText)?.let { return it.groupValues[1] }
                }
            }
            return null
        }
    }
}
