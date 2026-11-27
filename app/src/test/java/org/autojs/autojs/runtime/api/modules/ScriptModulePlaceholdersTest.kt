package org.autojs.autojs.runtime.api.modules

import org.autojs.autojs.runtime.api.modules.differential.DifferentialRhino
import org.autojs.autojs.runtime.api.modules.generated.ScriptModules
import org.autojs.autojs.runtime.api.modules.generated.TestScriptModules
import org.autojs.autojs.runtime.api.modules.sample.FakeEmitter
import org.autojs.autojs.runtime.exception.PackagedAppUnavailable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.LazyDataSlot
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.ScriptableObject.DONTENUM
import org.mozilla.javascript.ScriptableObject.PERMANENT
import org.mozilla.javascript.ScriptableObject.READONLY

/**
 * The placeholder modules of packaged apps (docs/inrt-slim/ROADMAP.md D54, P6.24): a path of the mounting order that the
 * registry lacks and the placeholder table lists is mounted as its placeholder object (top-level and sub-modules), a module
 * the registry has keeps its own object; the three kinds of members (state queries answer `false`, `[]` or
 * `"unavailable"`, the other members throw or reject with the module's own error type, the code `PACKAGED_APP_UNAVAILABLE`
 * and the text of P6.10); and the entries of [ScriptModulePlaceholders.TABLE] whose modules the registry of this flavor lacks
 * are mounted as their placeholders (against the modules themselves: ScriptModulePlaceholdersTableTest, app flavor).
 *
 * zh-CN: 打包应用的占位模块 (docs/inrt-slim/ROADMAP.md D54, P6.24): 挂载顺序中注册表缺少而占位表登记了的路径挂载为占位对象 (顶层与子模块), 注册表里有的模块保留
 * 自己的对象; 三类成员 (状态查询答 `false`, `[]` 或 `"unavailable"`, 其余成员以模块原有的错误类型抛出或拒绝, 错误码 `PACKAGED_APP_UNAVAILABLE`, 文字为 P6.10 的);
 * 以及本风味注册表缺少其模块的 [ScriptModulePlaceholders.TABLE] 条目都挂载为占位对象 (与模块本身的核对见 ScriptModulePlaceholdersTableTest, app 风味).
 */
class ScriptModulePlaceholdersTest {

    private lateinit var rhino: DifferentialRhino

    @Before
    fun setUp() {
        rhino = DifferentialRhino()
    }

    @After
    fun tearDown() {
        rhino.close()
    }

    private val global get() = rhino.ktScope.globalThis

    private fun eval(expression: String): String = rhino.render(DifferentialRhino.Side.KT, expression).key

    private fun text(expression: String): String = Context.toString(rhino.evalKt(expression))

    private fun check(cases: List<Pair<String, String>>) {
        val failures = cases.mapNotNull { (expression, expected) ->
            val actual = eval(expression)
            if (actual == expected) null else "$expression\n    expected $expected\n    actual   $actual"
        }
        assertTrue("Unexpected results:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    private fun message(member: String) = PackagedAppUnavailable.message(member)

    /** The test registry with the placeholders of [PROBES] and the order [ORDER]. */
    private fun mountProbes(): ScriptModuleMounter {
        val emitters = ScriptModuleMounter.EmitterFactory { _, scope -> ScriptModuleMounter.EmitterFactory.emitterObject(FakeEmitter(), scope) }
        val mounter = ScriptModuleMounter(TestScriptModules, rhino.ktRuntime, rhino.ktScope, global, emitters, order = ORDER, placeholders = PROBES)
        listOf("probe", "ghost", "locked", "kotlinGhost").forEach { assertTrue(it, mounter.install(it)) }
        // Not in the order, or neither in the registry nor in the table.
        assertFalse(mounter.install("unlisted"))
        assertFalse(mounter.install("noSuchModule"))
        return mounter
    }

    @Test
    fun placeholdersStandInForTheModulesTheRegistryLacks() {
        val mounter = mountProbes()
        assertTrue("the placeholder is built on first use", LazyDataSlot.isPending(global, "ghost"))
        check(
            listOf(
                "['ghost', '\$ghost', 'locked', 'kotlinGhost', '\$kotlinGhost'].every(k => k in globalThis)" to "true",
                "'unlisted' in globalThis" to "false",
                "ghost === \$ghost" to "true",
                // The registry keeps its own modules: the entries of probe and probe.child have no effect.
                "'placeholderOnly' in probe || 'placeholderOnly' in probe.child" to "false",
                // A missing sub-module is bound on its parent at its place in the order.
                "Object.keys(probe).filter(k => k === 'child' || k === 'missing' || k === 'sibling').join()" to "\"child,missing,sibling\"",
                "typeof probe.missing.call" to "\"function\"",
                "Object.getOwnPropertyDescriptor(globalThis, 'ghost').configurable" to "false",
            )
        )
        assertSame(global.get("ghost", global), mounter.moduleObject("ghost"))
        assertSame(rhino.evalKt("probe.missing"), mounter.moduleObject("probe.missing"))
    }

    @Test
    fun stateQueriesAnswerWithoutFailing() {
        mountProbes()
        check(
            listOf(
                "ghost.isAvailable()" to "false",
                "ghost.state()" to "\"unavailable\"",
                "ghost.list()" to "[]",
                "Array.isArray(ghost.list()) && ghost.list() !== ghost.list()" to "true",
                "ghost.status.available" to "false",
                "probe.missing.list()" to "[]",
                // Off the UI thread a discovery member answers the value or throws.
                "ghost.probe()" to "false",
            )
        )
        assertEquals(message("ghost.status"), text("ghost.status.reason"))
        rhino.evalKt(
            """
            var out = [];
            ghost.isAvailableAsync().then(function (v) { out.push('available ' + v); });
            ghost.probe(function (v, e) { out.push('probe ' + v + ' ' + e); });
            ghost.capabilities(function (v, e) { out.push('capabilities ' + v + ' ' + e.code + ' ' + (e instanceof ghost.GhostError)); });
            out.push('returned');
            """.trimIndent()
        )
        // A discovery callback is called after the call returns.
        assertEquals("returned | available false | probe false null | capabilities null PACKAGED_APP_UNAVAILABLE true", text("out.join(' | ')"))
    }

    @Test
    fun failingMembersThrowTheModuleErrorTypeWithTheCode() {
        mountProbes()
        val caught = """(function () { try { ghost.run(1); return 'no error'; } catch (e) {
            return [e instanceof ghost.GhostError, e instanceof Error, e.name, e.code, e.message, String(e), e.retryable,
                JSON.stringify(e.details), ghost.GhostError === ${'$'}ghost.GhostError, Object.keys(e).join()].join(' | ');
        } })()"""
        assertEquals(
            listOf(
                "true", "true", "GhostError", PackagedAppUnavailable.CODE, message("ghost.run"),
                "GhostError [${PackagedAppUnavailable.CODE}]: ${message("ghost.run")}", "false", "{\"reason\":null}", "true", "code,retryable,details",
            ).joinToString(" | "),
            text(caught),
        )
        assertEquals(
            "${PackagedAppUnavailable.CODE} | ${message("ghost.capabilities")}",
            text("(function () { try { ghost.capabilities(); } catch (e) { return e.code + ' | ' + e.message; } })()"),
        )
        assertEquals(
            "${PackagedAppUnavailable.CODE} | ${message("ghost.npm.run")}",
            text("(function () { try { ghost.npm.run(); } catch (e) { return e.code + ' | ' + e.message; } })()"),
        )
        // InstallerError makes code and its fields read-only and permanent.
        assertEquals(
            "${PackagedAppUnavailable.CODE},false,false,false",
            text("(function () { try { locked.run(); } catch (e) { e.code = 'X'; delete e.retryable; var d = Object.getOwnPropertyDescriptor(e, 'code'); return [e.code, e.retryable, d.writable, d.configurable].join(); } })()"),
        )
        // The error class behaves as the modules' own classes.
        check(
            listOf(
                "String(new ghost.GhostError('m', 'C'))" to "\"GhostError [C]: m\"",
                "ghost.GhostError('m') instanceof ghost.GhostError" to "true",
                "ghost.GhostError('m').code" to "\"INTERNAL\"",
                "Object.getPrototypeOf(ghost.GhostError.prototype) === Error.prototype" to "true",
            )
        )
        // A Kotlin-exception module throws the coded IllegalStateException, mapped as its own exceptions are.
        val kotlin = "(function () { try { %s; } catch (e) { var j = e.javaException; return [j.getClass().getSimpleName(), j instanceof java.lang.IllegalStateException, j.code, j.getMessage()].join(' | '); } })()"
        listOf("kotlinGhost.load()" to "kotlinGhost.load", "probe.missing.call(1)" to "probe.missing.call").forEach { (call, member) ->
            assertEquals(
                "PackagedAppModuleUnavailableException | true | ${PackagedAppUnavailable.CODE} | ${PackagedAppUnavailable.CODE}: ${message(member)}",
                text(kotlin.format(call)),
            )
        }
    }

    @Test
    fun asynchronousMembersReject() {
        mountProbes()
        rhino.evalKt(
            """
            var out = [];
            var p = ghost.runAsync();
            out.push(p instanceof Promise);
            p.then(function () { out.push('resolved'); }, function (e) { out.push([e instanceof ghost.GhostError, e.code, e.message].join()); });
            kotlinGhost.loadAsync().then(function () { out.push('resolved'); }, function (e) { out.push([e instanceof Error, e.code, e.message].join()); });
            """.trimIndent()
        )
        assertEquals(
            listOf(
                "true",
                "true,${PackagedAppUnavailable.CODE},${message("ghost.runAsync")}",
                "true,${PackagedAppUnavailable.CODE},${message("kotlinGhost.loadAsync")}",
            ).joinToString(" | "),
            text("out.join(' | ')"),
        )
    }

    /**
     * The sub-modules of `alarms` that a packaged app lacks (P6.26) throw the `AlarmError` of `alarms` itself, so
     * `e instanceof alarms.AlarmError` holds; `refreshAsync` rejects with it.
     */
    @Test
    fun alarmSubModulesThrowTheAlarmErrorOfAlarms() {
        val mounter = ScriptModuleMounter(ScriptModules, rhino.ktRuntime, rhino.ktScope, global, order = ScriptModuleLayer.ORDER, placeholders = ScriptModulePlaceholders.TABLE)
        assertTrue(mounter.install("alarms"))
        val placeholders = ScriptModulePlaceholders.TABLE.filter { it.path.startsWith("alarms.") }
        assertEquals(listOf("alarms.ringtones", "alarms.timers", "alarms.stopwatch", "alarms.holidays"), placeholders.map { it.path })
        rhino.evalKt("var out = [];")
        val expected = mutableListOf<String>()
        placeholders.forEach { p ->
            ScriptableObject.putProperty(global, "ph", ScriptModulePlaceholders.newObject(p, rhino.ktScope))
            p.members.forEach { member ->
                val name = member.name
                val report = "[e instanceof alarms.AlarmError, e.name, e.code, e.message, e.hint === null].join(' | ')"
                if (name.endsWith("Async")) {
                    rhino.evalKt("ph.$name().then(function () { out.push('resolved'); }, function (e) { out.push($report); });")
                } else {
                    rhino.evalKt("(function () { try { ph.$name(1); out.push('no error'); } catch (e) { out.push($report); } })();")
                }
                expected += "true | AlarmError | ${PackagedAppUnavailable.CODE} | ${message("${p.path}.$name")} | true"
            }
        }
        assertEquals(expected.joinToString("\n"), text("out.join('\\n')"))
    }

    /** `video.subtitles` of a packaged app (P6.26): every member throws or rejects with the `MediaStudioError` class of `video`. */
    @Test
    fun videoSubtitlesThrowsTheMediaStudioErrorOfVideo() {
        val mounter = ScriptModuleMounter(ScriptModules, rhino.ktRuntime, rhino.ktScope, global, order = ScriptModuleLayer.ORDER, placeholders = ScriptModulePlaceholders.TABLE)
        assertTrue(mounter.install("video"))
        val placeholder = ScriptModulePlaceholders.TABLE.single { it.path.startsWith("video.") }
        assertEquals("video.subtitles", placeholder.path)
        ScriptableObject.putProperty(global, "ph", ScriptModulePlaceholders.newObject(placeholder, rhino.ktScope))
        rhino.evalKt("var out = [];")
        val report = "[e instanceof video.MediaStudioError, e.name, e.code, e.message].join(' | ')"
        placeholder.members.forEach { member ->
            val name = member.name
            if (name.endsWith("Async")) {
                rhino.evalKt("ph.$name('a.srt').then(function () { out.push('resolved'); }, function (e) { out.push($report); });")
            } else {
                rhino.evalKt("(function () { try { ph.$name('a.srt'); out.push('no error'); } catch (e) { out.push($report); } })();")
            }
        }
        val expected = listOf("parse", "parseAsync", "write", "writeAsync").map { "true | MediaStudioError | ${PackagedAppUnavailable.CODE} | ${message("video.subtitles.$it")}" }
        assertEquals(expected.joinToString("\n"), text("out.join('\\n')"))
    }

    /** P6.10 text, without an Android context: the default English. */
    @Test
    fun theMessageIsTheTextOfP610() {
        assertEquals("camera.capture: only available in AutoJs6, not in packaged applications.", PackagedAppUnavailable.message("camera.capture") { null })
    }

    /**
     * The table in this flavor: no duplicate paths, every path in the mounting order under a top-level parent, and every
     * entry whose module the registry lacks (the modules moved to the app flavor, inrt-slim P6.25 / P6.26) mounted as its
     * placeholder with the members of the table. The entries against their modules: ScriptModulePlaceholdersTableTest (app
     * flavor, where the registry has them).
     * zh-CN: 本风味中的占位表: 路径不重复, 每条路径都在挂载顺序中且父模块为顶层模块, 注册表缺少的模块 (已搬到 app 风味的, inrt-slim P6.25 / P6.26)
     * 都挂载为占位对象且成员与占位表一致. 占位表与模块逐项核对见 ScriptModulePlaceholdersTableTest (app 风味, 注册表中有这些模块).
     */
    @Test
    fun theModulesTheRegistryLacksMountAsTheirPlaceholders() {
        val table = ScriptModulePlaceholders.TABLE
        assertEquals("duplicate paths", table.size, table.map { it.path }.toSet().size)
        val byClass = ScriptModules.bindings.associateBy { it.spec.className }
        fun path(binding: ScriptModuleBinding<*>): String = binding.spec.parent?.let { "${path(byClass.getValue(it))}.${binding.spec.name}" } ?: binding.spec.name
        val bindings = ScriptModules.bindings.associateBy(::path)
        val problems = mutableListOf<String>()
        table.forEach { p ->
            if (p.path !in ScriptModuleLayer.ORDER) problems += "${p.path}: not in ScriptModuleLayer.ORDER"
            p.parent?.let { parent -> if (parent !in ScriptModuleLayer.TOP_LEVEL_ORDER) problems += "${p.path}: the parent is not a top-level module" }
        }
        val missing = table.filter { it.path !in bindings }
        // Only the top-level modules with a missing path are mounted; a module of the registry may need the services of the host.
        // zh-CN: 只挂载含缺失路径的顶层模块; 注册表中的模块可能需要宿主的服务.
        val mounter = ScriptModuleMounter(ScriptModules, rhino.ktRuntime, rhino.ktScope, global, order = ScriptModuleLayer.ORDER, placeholders = table)
        val tops = missing.map { it.path.substringBefore('.') }.toSet()
        ScriptModuleLayer.TOP_LEVEL_ORDER.filter { it in tops }.forEach { assertTrue(it, mounter.install(it)) }
        missing.forEach { p ->
            val obj = rhino.evalKt(p.path) as? ScriptableObject
            assertNotNull(p.path, obj)
            assertSame(p.path, mounter.moduleObject(p.path), obj)
            if (obj!!.ids.map { it.toString() }.toSet() != p.members.map { it.name }.toSet()) problems += "${p.path}: the placeholder object lacks members"
        }
        assertTrue(problems.joinToString(System.lineSeparator()), problems.isEmpty())
    }

    private companion object {

        val ORDER = listOf("probe", "probe.child", "probe.missing", "probe.sibling", "eagerProbe", "ghost", "locked", "kotlinGhost")

        /** Placeholders of the test registry: missing modules, and entries for modules it has (no effect) or not in [ORDER]. */
        val PROBES = listOf(
            ScriptModulePlaceholder(
                "ghost",
                ScriptModulePlaceholderError.ScriptClass("GhostError", mapOf("retryable" to false, "details" to mapOf("reason" to null))),
                listOf(
                    ScriptModulePlaceholderMember.Fails("run", length = 1),
                    ScriptModulePlaceholderMember.Fails("runAsync"),
                    ScriptModulePlaceholderMember.Returns("isAvailable", ScriptModulePlaceholderValue.FALSE),
                    ScriptModulePlaceholderMember.Returns("isAvailableAsync", ScriptModulePlaceholderValue.FALSE),
                    ScriptModulePlaceholderMember.Returns("state", ScriptModulePlaceholderValue.UNAVAILABLE),
                    ScriptModulePlaceholderMember.Returns("list", ScriptModulePlaceholderValue.EMPTY_ARRAY),
                    ScriptModulePlaceholderMember.Getter("status", ScriptModulePlaceholderValue.UNAVAILABLE_STATUS),
                    ScriptModulePlaceholderMember.Discovery("probe", ScriptModulePlaceholderValue.FALSE),
                    ScriptModulePlaceholderMember.Discovery("capabilities", null),
                    ScriptModulePlaceholderMember.Nested("npm", listOf(ScriptModulePlaceholderMember.Fails("run", attributes = READONLY or DONTENUM or PERMANENT))),
                    ScriptModulePlaceholderMember.ErrorClass("GhostError"),
                ),
            ),
            ScriptModulePlaceholder(
                "locked",
                ScriptModulePlaceholderError.ScriptClass("LockedError", mapOf("retryable" to false), readOnly = true),
                listOf(ScriptModulePlaceholderMember.Fails("run"), ScriptModulePlaceholderMember.ErrorClass("LockedError")),
                dollarPrefix = false,
            ),
            ScriptModulePlaceholder(
                "kotlinGhost",
                ScriptModulePlaceholderError.KotlinException,
                listOf(ScriptModulePlaceholderMember.Fails("load"), ScriptModulePlaceholderMember.Fails("loadAsync")),
            ),
            ScriptModulePlaceholder(
                "probe.missing",
                ScriptModulePlaceholderError.KotlinException,
                listOf(
                    ScriptModulePlaceholderMember.Returns("list", ScriptModulePlaceholderValue.EMPTY_ARRAY),
                    ScriptModulePlaceholderMember.Fails("call", length = 1),
                ),
                dollarPrefix = false,
            ),
            ScriptModulePlaceholder("probe", ScriptModulePlaceholderError.KotlinException, listOf(ScriptModulePlaceholderMember.Fails("placeholderOnly"))),
            ScriptModulePlaceholder("probe.child", ScriptModulePlaceholderError.KotlinException, listOf(ScriptModulePlaceholderMember.Fails("placeholderOnly")), dollarPrefix = false),
            ScriptModulePlaceholder("unlisted", ScriptModulePlaceholderError.KotlinException, listOf(ScriptModulePlaceholderMember.Fails("x"))),
        )

    }

}
