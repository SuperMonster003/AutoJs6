package org.autojs.autojs.runtime.api.modules

import org.autojs.autojs.runtime.api.gallery.GalleryService
import org.autojs.autojs.runtime.api.installer.InstallerService
import org.autojs.autojs.runtime.api.modules.differential.DifferentialRhino
import org.autojs.autojs.runtime.api.modules.differential.SurfaceDiff
import org.autojs.autojs.runtime.api.modules.generated.ScriptModules
import org.autojs.autojs.runtime.api.terminal.TerminalService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mozilla.javascript.ScriptableObject

/**
 * The placeholder table against the modules (docs/inrt-slim/ROADMAP.md D54, P6.24, P6.25): in the app flavor the registry has
 * the modules the table lists, so every entry is checked against its module (names, members, kinds, lengths, attributes;
 * nested objects too). The placeholder mechanics and the mounting in each flavor: ScriptModulePlaceholdersTest.
 *
 * zh-CN: 占位表与模块逐项核对 (docs/inrt-slim/ROADMAP.md D54, P6.24, P6.25): app 风味的注册表中有占位表列出的模块, 因此每一项都与其模块核对
 * (名称, 成员, 种类, 参数个数, 特性; 嵌套对象也核对). 占位机制与各风味中的挂载见 ScriptModulePlaceholdersTest.
 */
class ScriptModulePlaceholdersTableTest {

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

    /**
     * Every entry of the table against its module, while the registry has it: the path is in the order, the names and
     * attributes are the module's, and the placeholder object has the members of the module object (names, kinds, lengths,
     * attributes; nested objects too). A module the registry no longer has must be mounted as its placeholder by the layer.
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

}
