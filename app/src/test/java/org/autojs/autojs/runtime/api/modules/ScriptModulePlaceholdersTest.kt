package org.autojs.autojs.runtime.api.modules

import org.autojs.autojs.runtime.api.gallery.GalleryService
import org.autojs.autojs.runtime.api.installer.InstallerService
import org.autojs.autojs.runtime.api.modules.differential.DifferentialRhino
import org.autojs.autojs.runtime.api.modules.differential.SurfaceDiff
import org.autojs.autojs.runtime.api.modules.generated.ScriptModules
import org.autojs.autojs.runtime.api.modules.generated.TestScriptModules
import org.autojs.autojs.runtime.api.modules.sample.FakeEmitter
import org.autojs.autojs.runtime.api.terminal.TerminalService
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
 * and the text of P6.10); and every entry of [ScriptModulePlaceholders.TABLE] has the names, members, kinds, lengths and
 * attributes of its module, checked against the module while it is still in the registry.
 *
 * zh-CN: 打包应用的占位模块 (docs/inrt-slim/ROADMAP.md D54, P6.24): 挂载顺序中注册表缺少而占位表登记了的路径挂载为占位对象 (顶层与子模块), 注册表里有的模块保留
 * 自己的对象; 三类成员 (状态查询答 `false`, `[]` 或 `"unavailable"`, 其余成员以模块原有的错误类型抛出或拒绝, 错误码 `PACKAGED_APP_UNAVAILABLE`, 文字为 P6.10 的);
 * 以及 [ScriptModulePlaceholders.TABLE] 的每一项与其模块的名称, 成员, 种类, 参数个数, 特性一致 (模块仍在注册表中时按模块核对).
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

    /** P6.10 text, without an Android context: the default English. */
    @Test
    fun theMessageIsTheTextOfP610() {
        assertEquals("camera.capture: only available in AutoJs6, not in packaged applications.", PackagedAppUnavailable.message("camera.capture") { null })
    }

    /**
     * Every entry of the table against its module, while the registry has it (both flavors until P6.25 / P6.26 move the
     * modules): the path is in the order, the names and attributes are the module's, and the placeholder object has the
     * members of the module object (names, kinds, lengths, attributes; nested objects too). A module the registry no longer
     * has must be mounted as its placeholder by the layer.
     */
    @Test
    fun tableMatchesTheModules() {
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
        // The services the modules read (allocated without their constructors, as AugmentDelegatingModulesTest does).
        listOf("installer" to InstallerService::class.java, "gallery" to GalleryService::class.java, "terminal" to TerminalService::class.java).forEach { (name, type) ->
            HostModuleTestSupport.setField(rhino.ktRuntime, name, DifferentialRhino.allocateWithoutConstructor(type))
        }
        // Mounted as the layer mounts them: the module of the registry, or its placeholder after it moved to the app flavor.
        val mounter = ScriptModuleMounter(ScriptModules, rhino.ktRuntime, rhino.ktScope, global, order = ScriptModuleLayer.ORDER, placeholders = table)
        val tops = table.map { it.path.substringBefore('.') }.toSet()
        ScriptModuleLayer.TOP_LEVEL_ORDER.filter { it in tops }.forEach { assertTrue(it, mounter.install(it)) }
        val present = table.filter { it.path in bindings }
        present.forEach { p ->
            val spec = bindings.getValue(p.path).spec
            if (p.names != spec.names) problems += "${p.path}: names ${p.names}, the module has ${spec.names}"
            if (p.attributes != spec.attributes) problems += "${p.path}: attributes ${p.attributes}, the module has ${spec.attributes}"
            val placeholder = ScriptModulePlaceholders.newObject(p, rhino.ktScope)
            problems += compare(p.path, rhino.evalKt(p.path), placeholder)
            p.members.filterIsInstance<ScriptModulePlaceholderMember.Nested>().forEach { nested ->
                problems += compare("${p.path}.${nested.name}", rhino.evalKt("${p.path}.${nested.name}"), placeholder.get(nested.name, placeholder))
            }
        }
        // After a module moves to the app flavor, the layer mounts its placeholder in its place.
        table.filter { it.path !in bindings }.forEach { p ->
            val obj = rhino.evalKt(p.path) as? ScriptableObject
            assertNotNull(p.path, obj)
            assertSame(p.path, mounter.moduleObject(p.path), obj)
            if (obj!!.ids.map { it.toString() }.toSet() != p.members.map { it.name }.toSet()) problems += "${p.path}: the placeholder object lacks members"
        }
        assertTrue(problems.joinToString(System.lineSeparator()), problems.isEmpty())
    }

    /** The members of [module] and [placeholder]; a member the JVM cannot read on the module (a getter) matches any kind. */
    private fun compare(path: String, module: Any?, placeholder: Any?): List<String> {
        val expected = SurfaceDiff.surface(module, global)
        val actual = SurfaceDiff.surface(placeholder, global)
        val report = SurfaceDiff.compare(expected, actual)
        val types = report.typeMismatches.filterValues { (a, _) -> a != "inaccessible" }
        val attributes = report.attributeMismatches.filter { (name, _) -> expected.getValue(name).type != "inaccessible" } +
            expected.filterValues { it.type == "inaccessible" }.mapNotNull { (name, m) ->
                val p = actual[name] ?: return@mapNotNull null
                val a = m.summary.substringAfterLast(' ')
                val b = p.summary.substringAfterLast(' ')
                if (a != b) name to (a to b) else null
            }
        if (report.onlyInFirst.isEmpty() && report.onlyInSecond.isEmpty() && types.isEmpty() && attributes.isEmpty()) return emptyList()
        return listOf("$path:\n" + SurfaceDiff.describe(report.copy(typeMismatches = types, attributeMismatches = attributes), "module", "placeholder"))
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
