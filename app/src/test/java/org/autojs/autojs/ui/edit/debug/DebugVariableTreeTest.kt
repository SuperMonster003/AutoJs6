package org.autojs.autojs.ui.edit.debug

import org.autojs.autojs.core.debug.DebugEvaluation
import org.autojs.autojs.core.debug.DebugScopeInfo
import org.autojs.autojs.core.debug.DebugScopeKind
import org.autojs.autojs.core.debug.DebugVariable
import org.autojs.autojs.core.debug.VariablesFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The variable tree of the debug panel: lazy loading, pages of named children, ranges of big arrays and the expansions kept
 * across stops (3-Probe Debugger ROADMAP P8.2).
 * zh-CN: 调试面板的变量树: 延迟加载, 具名子项分页, 大数组的下标分组, 以及跨停顿保留的展开状态 (3-Probe Debugger ROADMAP P8.2).
 */
class DebugVariableTreeTest {

    private fun variable(name: String, reference: Int = 0, named: Int? = null, indexed: Int? = null) =
        DebugVariable(name, "v-$name", "object", reference, named, indexed, name, false, false)

    private fun variables(prefix: String, from: Int, count: Int) = (from until from + count).map { variable("$prefix$it") }

    private fun tree(vararg scopes: DebugScopeInfo) = DebugVariableTree().apply {
        scopes.forEach { roots += DebugVariableTree.scopeNode(it, it.name) }
    }

    @Test
    fun scopesLoadOnlyWhenExpanded() {
        val tree = tree(
            DebugScopeInfo("Local", DebugScopeKind.LOCALS, 11, 2, false),
            DebugScopeInfo("Global", DebugScopeKind.GLOBAL, 12, null, true),
        )
        assertEquals(listOf("scope:locals", "scope:global"), tree.rows().map { it.key })
        val locals = tree.roots[0]
        val load = tree.expand(locals)!!
        assertEquals(DebugTreeLoad(11, null, 0, DebugVariableTree.PAGE), load)
        // A second expand while loading asks nothing more. zh-CN: 加载期间再次展开不再请求.
        assertNull(tree.expand(locals))
        tree.loaded(locals, load, listOf(variable("a"), variable("o", reference = 21, named = 3)))
        assertEquals(listOf("scope:locals", "scope:locals/a", "scope:locals/o", "scope:global"), tree.rows().map { it.key })
        assertEquals(1, tree.rows()[1].depth)
        assertFalse(tree.rows()[1].expandable)
        assertTrue(tree.rows()[2].expandable)
        tree.collapse(locals)
        assertEquals(listOf("scope:locals", "scope:global"), tree.rows().map { it.key })
        // Children stay loaded: expanding again asks nothing. zh-CN: 子项保持已加载: 再次展开不再请求.
        assertNull(tree.expand(locals))
        assertEquals(4, tree.rows().size)
    }

    @Test
    fun namedChildrenComeInPagesWithLoadMore() {
        val tree = tree(DebugScopeInfo("Global", DebugScopeKind.GLOBAL, 5, 250, true))
        val global = tree.roots[0]
        val first = tree.expand(global)!!
        tree.loaded(global, first, variables("g", 0, 100))
        val more = tree.rows().last()
        assertEquals(DebugTreeNode.Kind.MORE, more.kind)
        assertEquals(100, more.start)
        assertEquals(1, more.depth)
        val second = tree.expand(more)
        // A load-more row is not expandable; the panel asks for its page directly. zh-CN: "加载更多" 行不可展开; 面板直接请求其页面.
        assertNull(second)
        val page = DebugTreeLoad(more.reference, more.filter, more.start, more.count)
        tree.loaded(more, page, variables("g", 100, 100))
        // The scope, 200 variables and one load-more row. zh-CN: 作用域, 200 个变量与一个 "加载更多" 行.
        assertEquals(202, tree.rows().size)
        val last = tree.rows().last()
        assertEquals(DebugTreeNode.Kind.MORE, last.kind)
        assertEquals(200, last.start)
        tree.loaded(last, DebugTreeLoad(last.reference, last.filter, last.start, last.count), variables("g", 200, 50))
        val rows = tree.rows()
        assertEquals(251, rows.size)
        assertTrue(rows.none { it.kind == DebugTreeNode.Kind.MORE })
        assertEquals("g249", rows.last().name)
    }

    @Test
    fun bigArraysShowNamedFirstThenRanges() {
        val tree = DebugVariableTree()
        val array = DebugVariableTree.watchNode("watch:0", "list", DebugEvaluation("Array[25000]", "array", 7, 1, 25000, false), null)
        tree.roots += array
        val load = tree.expand(array)!!
        assertEquals(DebugTreeLoad(7, VariablesFilter.NAMED, 0, DebugVariableTree.PAGE), load)
        tree.loaded(array, load, listOf(variable("length")))
        val rows = tree.rows()
        assertEquals("length", rows[1].name)
        // 25000 items: three ranges of 10000 (100 x 100), then nested ranges of 100. zh-CN: 25000 项: 三个 10000 的分组 (100 x 100), 其下再分 100.
        val ranges = rows.drop(2)
        assertEquals(listOf("[0..9999]", "[10000..19999]", "[20000..24999]"), ranges.map { it.name })
        assertTrue(ranges.all { it.kind == DebugTreeNode.Kind.RANGE && it.depth == 1 })
        val third = ranges[2]
        assertNull(tree.expand(third))
        val inner = tree.rows().filter { it.depth == 2 }
        assertEquals(50, inner.size)
        assertEquals("[20000..20099]", inner.first().name)
        assertEquals("[24900..24999]", inner.last().name)
        val leafLoad = tree.expand(inner.last())!!
        assertEquals(DebugTreeLoad(7, VariablesFilter.INDEXED, 24900, 100), leafLoad)
        tree.loaded(inner.last(), leafLoad, variables("", 24900, 100))
        val leaves = tree.rows().filter { it.depth == 3 }
        assertEquals(100, leaves.size)
        // A range never adds a load-more row: its count is exact. zh-CN: 下标分组从不追加 "加载更多": 其数量是确定的.
        assertTrue(tree.rows().none { it.kind == DebugTreeNode.Kind.MORE })
        assertEquals("watch:0/[20000..24999]/[24900..24999]/24999", leaves.last().key)
    }

    @Test
    fun smallArraysLoadNamedAndIndexedTogether() {
        val tree = DebugVariableTree()
        val array = DebugVariableTree.watchNode("watch:0", "a", DebugEvaluation("Array[3]", "array", 9, 1, 3, false), null)
        tree.roots += array
        val load = tree.expand(array)!!
        assertNull(load.filter)
        tree.loaded(array, load, listOf(variable("length"), variable("0"), variable("1"), variable("2")))
        assertEquals(listOf("watch:0", "watch:0/length", "watch:0/0", "watch:0/1", "watch:0/2"), tree.rows().map { it.key })
    }

    @Test
    fun pagingRangeSizes() {
        assertEquals(100, DebugVariablePaging.rangeSize(150))
        assertEquals(100, DebugVariablePaging.rangeSize(10000))
        assertEquals(10000, DebugVariablePaging.rangeSize(10001))
        assertEquals(1000000, DebugVariablePaging.rangeSize(2000000))
        assertEquals(listOf(0 to 100, 100 to 50), DebugVariablePaging.ranges(0, 150))
        assertEquals(listOf(300 to 100, 400 to 100), DebugVariablePaging.ranges(300, 200))
        assertTrue(DebugVariablePaging.ranges(0, 0).isEmpty())
        // The largest Java array still gives few ranges and no overflow. zh-CN: 最大的 Java 数组也只得到少量分组, 且不溢出.
        val huge = DebugVariablePaging.ranges(0, Int.MAX_VALUE)
        assertTrue(huge.size <= 100)
        assertEquals(Int.MAX_VALUE.toLong(), huge.sumOf { it.second.toLong() })
    }

    @Test
    fun expansionsComeBackAfterTheNextStop() {
        val scope = DebugScopeInfo("Local", DebugScopeKind.LOCALS, 11, 1, false)
        val tree = tree(scope)
        val locals = tree.roots[0]
        tree.loaded(locals, tree.expand(locals)!!, listOf(variable("o", reference = 21, named = 1)))
        val o = tree.rows()[1]
        tree.loaded(o, tree.expand(o)!!, listOf(variable("x")))
        assertEquals(setOf("scope:locals", "scope:locals/o"), tree.expandedKeys)

        // The next stop: new handles, the same keys. zh-CN: 下一次停顿: 新的句柄, 相同的键.
        tree.roots.clear()
        tree.roots += DebugVariableTree.scopeNode(scope.copy(variablesReference = 31), "Local")
        assertEquals(listOf("scope:locals"), tree.pendingExpansions().map { it.key })
        val again = tree.roots[0]
        val load = tree.expand(again)!!
        assertEquals(31, load.reference)
        tree.loaded(again, load, listOf(variable("o", reference = 41, named = 1)))
        assertEquals(listOf("scope:locals/o"), tree.pendingExpansions().map { it.key })
        assertEquals(41, tree.expand(tree.pendingExpansions().single())!!.reference)

        // Collapsing forgets the children's expansions too. zh-CN: 折叠时同时忘记子项的展开状态.
        tree.collapse(tree.roots[0])
        assertTrue(tree.expandedKeys.isEmpty())
    }

    @Test
    fun errorsShowAsAMessageRow() {
        val tree = tree(DebugScopeInfo("Local", DebugScopeKind.LOCALS, 11, 1, false))
        val locals = tree.roots[0]
        tree.expand(locals)
        tree.failed(locals, "handle expired")
        val row = tree.rows()[1]
        assertEquals(DebugTreeNode.Kind.MESSAGE, row.kind)
        assertTrue(row.isError)
        assertEquals("handle expired", row.name)
        assertFalse(locals.loading)
    }

    @Test
    fun watchNodeOfAnError() {
        val node = DebugVariableTree.watchNode("watch:1", "nope", null, "ReferenceError: nope is not defined")
        assertTrue(node.isError)
        assertEquals("ReferenceError: nope is not defined", node.value)
        assertFalse(node.expandable)
    }

}
