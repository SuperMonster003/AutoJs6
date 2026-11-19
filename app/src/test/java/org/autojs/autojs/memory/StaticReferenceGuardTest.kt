package org.autojs.autojs.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Source guard of docs/memory/ROADMAP.md T8 / P4.3. Every process-level reference [StaticReferenceScanner] finds in
 * `app/src/main/java` and `app/src/app/java` (Java static fields and Kotlin object / companion object / top-level properties typed with a script,
 * Rhino or UI object or an Android Context and not held weakly, process-level registries, files that register receivers,
 * bind services, add idle handlers, prepare loopers or create WebViews) needs a line with a reason in
 * `src/test/resources/memory/static-reference-whitelist.txt`. The generated columns of that file come from
 * `tools/memory/static_audit.py --guard`, which applies the same rules; [scannerAgreesWithStaticAudit] checks that the
 * script and the scanner give the same rows, so the two implementations cannot drift apart unnoticed.
 * docs/memory-phase2/ROADMAP.md T7 / P4.1 extends it to the plugin engine bridges (`engine/` and `core/plugin/` as script
 * packages, ServiceConnection and Binder interfaces as a category); their lines may carry the transitional reasons p1 / p2 / p3
 * until the phase that checks them is done, with the suspect's C number in the note.
 * zh-CN: docs/memory/ROADMAP.md T8 / P4.3 的源码守卫. [StaticReferenceScanner] 在 `app/src/main/java` 与 `app/src/app/java` 中找到的每个进程级引用 (类型为脚本, Rhino,
 * UI 对象或 Android Context 且非弱引用的 Java 静态字段与 Kotlin object / companion object / 顶层属性, 进程级注册表, 注册接收器, 绑定服务, 添加
 * IdleHandler, 准备 Looper 或创建 WebView 的文件) 都须在 `src/test/resources/memory/static-reference-whitelist.txt` 中有一行并写明理由. 该文件的
 * 生成列来自按同一规则运行的 `tools/memory/static_audit.py --guard`; [scannerAgreesWithStaticAudit] 核对脚本与扫描器给出相同的行, 两份实现无法悄悄分叉.
 * docs/memory-phase2/ROADMAP.md T7 / P4.1 把守卫扩到插件引擎桥接 (`engine/` 与 `core/plugin/` 算脚本包, ServiceConnection 与 Binder 接口单列类别);
 * 这些行在负责核对的阶段完成之前可用过渡理由 p1 / p2 / p3, 说明中写疑点的 C 编号.
 */
class StaticReferenceGuardTest {

    private class Entry(val number: Int, val kind: String, val path: String, val name: String, val detail: String, val reason: String, val note: String) {
        val key get() = "$kind | $path | $name"
        val generated get() = "$kind | $path | $name | $detail"
    }

    @Test
    fun everyProcessLevelFieldIsWhitelisted() {
        val missing = rows.filter { it.kind == "field" && it.key !in entryKeys }
        if (missing.isEmpty()) return
        fail(
            buildString {
                appendLine("${missing.size} process-level field(s) not in the whitelist (docs/memory/ROADMAP.md T8):")
                missing.forEach { row ->
                    val owner = row.owner.ifEmpty { File(row.path).nameWithoutExtension }
                    appendLine("  ${row.path}:${row.line}  $owner.${row.name.substringBefore('#')}  (${row.detail}; type ${row.type})")
                }
                append(HOW_TO_REGISTER)
                append(" Prefer holding it through a WeakReference, or removing its entries per runtime / owner id when the owner ends (ROADMAP T7).")
            },
        )
    }

    @Test
    fun everyRegistrationCallFileIsWhitelisted() {
        val missing = rows.filter { it.kind == "call" && it.key !in entryKeys }
        if (missing.isEmpty()) return
        fail(
            buildString {
                appendLine("${missing.size} file(s) with registration calls not in the whitelist (docs/memory/ROADMAP.md T8 (b)):")
                missing.forEach { row -> appendLine("  ${row.path}  calls ${row.name}  (${row.detail})") }
                append(HOW_TO_REGISTER)
                append(" The note names the release path (where the receiver is unregistered, the service unbound, the WebView destroyed).")
            },
        )
    }

    @Test
    fun whitelistHasNoStaleLines() {
        val keys = rows.mapTo(HashSet()) { it.key }
        val stale = entries.filter { it.kind != "manual" && it.key !in keys }
        if (stale.isEmpty()) return
        fail(
            buildString {
                appendLine("${stale.size} whitelist line(s) no longer match a reference in the sources (removed, renamed or made weak):")
                stale.forEach { appendLine("  line ${it.number}: ${it.key}") }
                append("Delete them from $WHITELIST_PATH, or run `$REGENERATE` in the repository root.")
            },
        )
    }

    @Test
    fun everyLineHasAReasonAndANote() {
        val problems = lineProblems(entries)
        assertTrue("Whitelist lines without a valid reason ($WHITELIST_PATH; reasons are explained in its header):\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    /**
     * ROADMAP Q45: a WeakHashMap holds its values strongly, so the reason weak needs a note that the values do not
     * reference the key (H29: a cached ActivityResultLauncher kept its Activity key alive). A transitional reason p1 / p2 / p3
     * names the suspect of docs/memory-phase2/ROADMAP.md 1.3 that its phase checks.
     * zh-CN: ROADMAP Q45: WeakHashMap 强引用其值, 因此理由 weak 须在说明中写明值不引用键 (H29: 缓存的 ActivityResultLauncher 使其键 Activity 无法回收).
     * 过渡理由 p1 / p2 / p3 须写出该阶段要核对的 docs/memory-phase2/ROADMAP.md 1.3 疑点编号.
     */
    @Test
    fun lineRulesOnSamples() {
        val samples = parseEntries(
            listOf(
                "# comment",
                "field | a/A.kt | views | kotlin object; weak-key map; View | weak | WeakHashMap<View, Int>",
                "field | a/A.kt | threads | java static; weak-key registry; - | weak | WeakHashMap<Thread, Int>; Values do not reference the key",
                "field | a/A.kt | launchers | kotlin object; weak-key map; Activity | owner | removed on the Activity's ON_DESTROY",
                "manual | a/B.kt | bus | kotlin object; WeakHashMap<Runnable, Unit>, weak-key | weak | keys are callbacks",
                "field | a/A.kt | todo | kotlin object; strong; View | TODO | describe what it holds and who releases it",
                "field | engine/E.kt | sessions | kotlin object; registry; - | p1 | removed on close; forced stop to check (C17)",
                "call | core/plugin/P.kt | bindService | released: no; script | p2 | the lease unbinds it",
            ),
        )
        assertEquals(
            listOf(
                "  line 2: field | a/A.kt | views: a weak-key map with the reason weak needs \"$WEAK_KEY_NOTE\" in the note",
                "  line 5: manual | a/B.kt | bus: a weak-key map with the reason weak needs \"$WEAK_KEY_NOTE\" in the note",
                "  line 6: field | a/A.kt | todo: reason \"TODO\" is not one of ${REASONS.getValue("field")}",
                "  line 8: call | core/plugin/P.kt | bindService: the transitional reason p2 needs the suspect's C number in the note",
            ),
            lineProblems(samples),
        )
    }

    /** ROADMAP R5: ASCII punctuation only. zh-CN: ROADMAP R5: 只用 ASCII 标点. */
    @Test
    fun whitelistIsAscii() {
        val lines = whitelistFile.readLines().withIndex().filter { (_, line) -> line.any { it.code !in 0x20..0x7e && it != '\t' } }
        assertTrue("Non-ASCII characters in $WHITELIST_PATH at lines ${lines.map { it.index + 1 }}", lines.isEmpty())
    }

    @Test
    fun manualLinesNameExistingDeclarations() {
        val manual = entries.filter { it.kind == "manual" }
        val problems = manual.mapNotNull { entry ->
            val file = sourceRoots.map { File(it, "org/autojs/autojs/${entry.path}") }.firstOrNull { it.isFile }
                ?: return@mapNotNull "  line ${entry.number}: ${entry.path} does not exist"
            val code = StaticReferenceScanner.stripCode(file.readText(), file.extension == "kt")
            val name = Regex.escape(entry.name)
            val declaration = if (file.extension == "kt") Regex("\\b(?:val|var)\\s+$name\\b") else Regex("\\b$name\\s*(?:=|;)")
            if (declaration.containsMatchIn(code)) null else "  line ${entry.number}: ${entry.path} no longer declares ${entry.name}"
        }
        assertTrue("Stale manual whitelist lines (update or delete them in $WHITELIST_PATH):\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    /**
     * The generated columns of the whitelist (written by `static_audit.py --guard`) equal the rows of the Kotlin scanner.
     * zh-CN: 白名单的生成列 (由 `static_audit.py --guard` 写出) 与 Kotlin 扫描器的行完全相同.
     */
    @Test
    fun scannerAgreesWithStaticAudit() {
        val python = entries.filter { it.kind != "manual" }.map { it.generated }.sorted()
        val kotlin = rows.map { it.generated }
        if (python == kotlin) return
        val onlyPython = python - kotlin.toSet()
        val onlyKotlin = kotlin - python.toSet()
        fail(
            buildString {
                appendLine("The generated columns of $WHITELIST_PATH differ from StaticReferenceScanner (${python.size} / ${kotlin.size} rows).")
                onlyPython.forEach { appendLine("  only in the file:    $it") }
                onlyKotlin.forEach { appendLine("  only in the scanner: $it") }
                append("Run `$REGENERATE` in the repository root. If the difference remains, static_audit.py and StaticReferenceScanner ")
                append("no longer apply the same rules: change both together.")
            },
        )
    }

    /** The rules on small samples (what is reported and what is not). zh-CN: 规则在小样例上的表现 (报出什么, 不报什么). */
    @Test
    fun scannerRulesOnSamples() {
        val java = """
            package org.autojs.autojs.runtime;
            import android.view.View;
            import android.app.Activity;
            import java.lang.ref.WeakReference;
            public class Sample {
                private static View sView; // static ScriptRuntime sInComment;
                private static WeakReference<Activity> sActivity;
                private static final java.util.List<String> NAMES = new java.util.ArrayList<>();
                private View mInstanceView;
                private static final String TEXT = "static View sInString;";
            }
        """.trimIndent()
        assertEquals(
            listOf("field | runtime/Sample.java | sView | java static; strong; View"),
            StaticReferenceScanner.scanText("runtime/Sample.java", java).map { it.generated },
        )
        val kotlin = """
            package org.autojs.autojs.runtime
            class Sample(private val runtime: ScriptRuntime) {
                val instanceListeners = mutableListOf<Listener>()
                companion object {
                    var lastRuntime: ScriptRuntime? = null
                    private val listeners = mutableListOf<Listener>()
                    private val names = mutableListOf<String>()
                    private val weakRuntime = WeakReference<ScriptRuntime>(null)
                    /* val commented: ScriptRuntime? = null */
                }
            }
            object Registry {
                private val windows: MutableMap<String, FloatyWindow> = HashMap()
            }
        """.trimIndent()
        val rows = StaticReferenceScanner.scanText("runtime/Sample.kt", kotlin)
        assertEquals(
            listOf(
                "field | runtime/Sample.kt | lastRuntime | kotlin object; strong; ScriptRuntime",
                "field | runtime/Sample.kt | listeners | kotlin object; registry; -",
                "field | runtime/Sample.kt | windows | kotlin object; registry; -",
            ),
            rows.map { it.generated },
        )
        assertEquals(listOf("Sample.Companion", "Sample.Companion", "Registry"), rows.map { it.owner })
        // ROADMAP Q45: an initializer on the next non-blank line gives the type and the weak keys, as on one line.
        val nextLine = """
            package org.autojs.autojs.runtime
            object Pending {
                private val launchers =
                    WeakHashMap<FragmentActivity, ActivityResultLauncher<Array<String>>>()
                val callbacks: MutableMap<FragmentActivity, () -> Unit> =
                    WeakHashMap()
                private val windows =

                    HashMap<String, FloatyWindow>()
                val count =
                    1 + 2
            }
        """.trimIndent()
        assertEquals(
            listOf(
                "field | runtime/Pending.kt | callbacks | kotlin object; weak-key map; Activity",
                "field | runtime/Pending.kt | launchers | kotlin object; weak-key map; Activity",
                "field | runtime/Pending.kt | windows | kotlin object; registry; -",
            ),
            StaticReferenceScanner.scanText("runtime/Pending.kt", nextLine).map { it.generated },
        )
        val calls = """
            package org.autojs.autojs.ui
            class Page(context: Context) : WebView(context) {
                fun start(context: Context) {
                    context.registerReceiver(receiver, filter)
                    context.bindService(intent, connection, 0)
                    val view = WebView(context)
                }
                fun stop(context: Context) = context.unbindService(connection)
            }
        """.trimIndent()
        assertEquals(
            listOf(
                "call | ui/Page.kt | WebView( | released: no; page",
                "call | ui/Page.kt | bindService | released: yes; page",
                "call | ui/Page.kt | registerReceiver | released: no; page",
            ),
            StaticReferenceScanner.scanText("ui/Page.kt", calls).map { it.generated },
        )
        // docs/memory-phase2/ROADMAP.md T7: object bodies on their header line (C17 was declared that way), the Binder category
        // (the AIDL interface names come from the .aidl files in a full scan) and the bridge directories as script packages.
        val bridge = """
            package org.autojs.autojs.engine
            class Host : Activity() {
                companion object { val sessions = ConcurrentHashMap<String, Session>(); private var connection: ServiceConnection? = null }
            }
            object Pool { private val providers = ConcurrentHashMap<String, INodeJsModuleSourceProvider>() }
            object Ids { val active = ConcurrentHashMap.newKeySet<String>() }
        """.trimIndent()
        assertEquals(
            listOf(
                "field | engine/Host.kt | connection | kotlin object; strong; Binder",
                "field | engine/Host.kt | providers | kotlin object; strong collection; Binder",
                "field | engine/Host.kt | sessions | kotlin object; registry; -",
            ),
            StaticReferenceScanner.scanText("engine/Host.kt", bridge, StaticReferenceScanner.BINDER_TYPES + "INodeJsModuleSourceProvider").map { it.generated },
        )
    }

    private companion object {

        const val WHITELIST_PATH = "app/src/test/resources/memory/static-reference-whitelist.txt"
        const val REGENERATE = "py -3.12 -I tools/memory/static_audit.py --guard"
        const val HOW_TO_REGISTER = "To register: run `$REGENERATE` in the repository root (it adds the line with the reason TODO to " +
            "$WHITELIST_PATH and keeps the other lines), then replace TODO with a reason from the file header and a note."

        /** Same text as `WEAK_KEY_NOTE` of static_audit.py. zh-CN: 与 static_audit.py 的 `WEAK_KEY_NOTE` 相同. */
        const val WEAK_KEY_NOTE = "values do not reference the key"

        /** docs/memory-phase2/ROADMAP.md P4.1: until P1 / P2 / P3 has checked the suspect named in the note. zh-CN: 直到 P1 / P2 / P3 核对完说明中的疑点. */
        val TRANSITIONAL_REASONS = setOf("p1", "p2", "p3")
        val SUSPECT = Regex("\\bC\\d+\\b")

        val FIELD_REASONS = setOf("process", "table", "weak", "owner", "page", "exempt") + TRANSITIONAL_REASONS
        val REASONS = mapOf(
            "field" to FIELD_REASONS,
            "manual" to FIELD_REASONS,
            "call" to setOf("process", "owner", "paired", "page", "exempt") + TRANSITIONAL_REASONS,
        )

        /** The unit tests run in the module directory; the fallback covers runs from the repository root. */
        val sourceRoot = sequenceOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val whitelistFile = File(sourceRoot, "../../test/resources/memory/static-reference-whitelist.txt").normalize()

        /** Shared code and the host UI cluster of the app flavor (docs/inrt-slim/ROADMAP.md P4.3). zh-CN: 共享代码与 app 风味源集里的宿主界面簇. */
        val sourceRoots = listOf(sourceRoot, File(sourceRoot, "../../app/java").normalize())

        val rows by lazy { StaticReferenceScanner.scan(sourceRoots) }

        val entries by lazy { parseEntries(whitelistFile.readLines()) }

        fun parseEntries(lines: List<String>) = lines.withIndex().filter { (_, line) -> line.isNotBlank() && !line.startsWith("#") }.map { (index, line) ->
            val parts = line.split(" | ", limit = 6)
            check(parts.size == 6 && parts[0] in REASONS) { "Malformed line ${index + 1} of $WHITELIST_PATH: $line" }
            Entry(index + 1, parts[0], parts[1], parts[2], parts[3], parts[4], parts[5])
        }

        fun lineProblems(entries: List<Entry>) = entries.mapNotNull { entry ->
            when {
                entry.reason !in REASONS.getValue(entry.kind) -> "reason \"${entry.reason}\" is not one of ${REASONS.getValue(entry.kind)}"
                entry.note.isBlank() || entry.note.startsWith("TODO") -> "the note is missing"
                entry.reason == "weak" && "weak-key" in entry.detail && !entry.note.contains(WEAK_KEY_NOTE, ignoreCase = true) ->
                    "a weak-key map with the reason weak needs \"$WEAK_KEY_NOTE\" in the note"
                entry.reason in TRANSITIONAL_REASONS && !SUSPECT.containsMatchIn(entry.note) ->
                    "the transitional reason ${entry.reason} needs the suspect's C number in the note"
                else -> null
            }?.let { "  line ${entry.number}: ${entry.key}: $it" }
        }

        val entryKeys by lazy { entries.mapTo(HashSet()) { it.key } }
    }

}
