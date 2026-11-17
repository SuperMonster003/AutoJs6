package org.autojs.autojs.ui.edit.debug

import org.autojs.autojs.core.debug.DebugEvaluation
import org.autojs.autojs.core.debug.DebugScopeInfo
import org.autojs.autojs.core.debug.DebugScopeKind
import org.autojs.autojs.core.debug.DebugVariable
import org.autojs.autojs.core.debug.VariablesFilter

/**
 * A row of the variable tree of the debug panel (3-Probe Debugger ROADMAP P8.2): a scope, a variable, a watch expression, a
 * range of elements, a row that loads the next page, or a message. Children load when the row expands, through [reference]
 * (a handle of the debug core that ends when the thread goes on).
 * zh-CN: 调试面板变量树的一行 (3-Probe Debugger ROADMAP P8.2): 作用域, 变量, 监视表达式, 一段元素, 加载下一页的行, 或一条消息. 子项在展开时经 [reference]
 * (调试核心的句柄, 线程继续后作废) 加载.
 */
class DebugTreeNode(
    /** The path of the row, unique in its tree; expansion is remembered by it. zh-CN: 行的路径, 在树内唯一; 展开状态按它记住. */
    val key: String,
    val kind: Kind,
    val depth: Int,
    var name: String,
    var value: String? = null,
    var type: String? = null,
    /** The handle of the children, 0 for none. zh-CN: 子项的句柄, 没有时为 0. */
    var reference: Int = 0,
    var namedCount: Int? = null,
    var indexedCount: Int? = null,
    var evaluateName: String? = null,
    var readOnly: Boolean = true,
    /** The handle of the container of a variable (for a change of its value), else 0. zh-CN: 变量所在容器的句柄 (改值用), 否则为 0. */
    val parentReference: Int = 0,
    /** The first index of a range, or the first position of the page a [Kind.MORE] row loads. zh-CN: 一段的起始下标, 或 [Kind.MORE] 行要加载的页的起始位置. */
    val start: Int = 0,
    /** The count of a range. zh-CN: 一段的元素个数. */
    val count: Int = 0,
    /** The filter of the page a [Kind.MORE] row loads. zh-CN: [Kind.MORE] 行要加载的页所用的过滤方式. */
    val filter: VariablesFilter? = null,
    /** The scope kind of a [Kind.SCOPE] row. zh-CN: [Kind.SCOPE] 行的作用域类别. */
    val scopeKind: DebugScopeKind? = null,
    /** The value is an error text (a failed watch, a failed load). zh-CN: 值是错误文本 (监视失败, 加载失败). */
    var isError: Boolean = false,
) {
    enum class Kind { SCOPE, VARIABLE, WATCH, RANGE, MORE, MESSAGE }

    var expanded: Boolean = false
    var loading: Boolean = false
    var children: MutableList<DebugTreeNode>? = null

    /** The row can expand. zh-CN: 该行可展开. */
    val expandable: Boolean
        get() = when (kind) {
            Kind.RANGE -> true
            Kind.SCOPE, Kind.VARIABLE, Kind.WATCH -> reference > 0
            Kind.MORE, Kind.MESSAGE -> false
        }

    override fun toString() = "DebugTreeNode($key)"
}

/**
 * A load the tree asks for: [count] children of [reference] from [start] with [filter] (0 = one page of the core).
 * zh-CN: 树请求的一次加载: [reference] 从 [start] 起以 [filter] 取 [count] 个子项 (0 = 调试核心的一页).
 */
data class DebugTreeLoad(val reference: Int, val filter: VariablesFilter?, val start: Int, val count: Int)

/**
 * The variable tree of the debug panel: rows in tree order for a list, the plan of what to load when a row expands, and
 * the expansion remembered across stops by the path of the rows (3-Probe Debugger ROADMAP P8.2). Pure logic, no views.
 * Paging: elements beyond [PAGE] are split into ranges of [PAGE] (nested by [PAGE] times when there are more than [PAGE]
 * squared), and named children load [PAGE] at a time with a row for the next page.
 * zh-CN: 调试面板的变量树: 按树序给出列表的行, 行展开时要加载什么, 以及按行路径记住的跨停顿展开状态 (3-Probe Debugger ROADMAP P8.2). 纯逻辑, 不含视图.
 * 分页: 超过 [PAGE] 个的元素按 [PAGE] 个一段分组 (超过 [PAGE] 的平方时按 [PAGE] 倍嵌套), 具名子项每次加载 [PAGE] 个, 末尾一行加载下一页.
 */
class DebugVariableTree {

    val roots: MutableList<DebugTreeNode> = ArrayList()

    /** Paths of the rows expanded by the user, kept across stops. zh-CN: 用户展开过的行的路径, 跨停顿保留. */
    val expandedKeys: MutableSet<String> = LinkedHashSet()

    /** The rows in tree order, the children of expanded rows after them. zh-CN: 按树序排列的行, 展开行的子项紧随其后. */
    fun rows(): List<DebugTreeNode> = ArrayList<DebugTreeNode>().also { out -> roots.forEach { collect(it, out) } }

    private fun collect(node: DebugTreeNode, out: MutableList<DebugTreeNode>) {
        out += node
        if (node.expanded) node.children?.forEach { collect(it, out) }
    }

    /**
     * Expands [node] and returns the load it needs, or null when its children are known (ranges split without a load, or
     * children loaded before).
     * zh-CN: 展开 [node] 并返回它需要的加载; 子项已知时 (不经加载即可拆分的段, 或此前已加载的子项) 返回 null.
     */
    fun expand(node: DebugTreeNode): DebugTreeLoad? {
        if (!node.expandable) return null
        node.expanded = true
        expandedKeys += node.key
        if (node.children != null || node.loading) return null
        if (node.kind == DebugTreeNode.Kind.RANGE) {
            if (node.count > PAGE) {
                node.children = rangesOf(node, node.start, node.count)
                return null
            }
            node.loading = true
            return DebugTreeLoad(node.reference, VariablesFilter.INDEXED, node.start, node.count)
        }
        node.loading = true
        val indexed = node.indexedCount ?: 0
        return DebugTreeLoad(node.reference, if (indexed > PAGE) VariablesFilter.NAMED else null, 0, PAGE)
    }

    /** Collapses [node]; its children stay for the next expansion. zh-CN: 收起 [node]; 其子项保留到下次展开. */
    fun collapse(node: DebugTreeNode) {
        node.expanded = false
        expandedKeys -= node.key
        expandedKeys.removeAll { it.startsWith(node.key + "/") }
    }

    /**
     * Puts the [variables] of [load] under [node]: the children of an expansion (with the ranges of its elements after the
     * named ones), or the next page in place of the [DebugTreeNode.Kind.MORE] row [node].
     * zh-CN: 把 [load] 取得的 [variables] 放到 [node] 下: 一次展开的子项 (具名子项之后是元素的各段), 或替换 [DebugTreeNode.Kind.MORE] 行 [node] 的下一页.
     */
    fun loaded(node: DebugTreeNode, load: DebugTreeLoad, variables: List<DebugVariable>) {
        node.loading = false
        val full = load.count == PAGE && variables.size >= PAGE
        if (node.kind == DebugTreeNode.Kind.MORE) {
            val parent = parentOf(node) ?: return
            val siblings = parent.children ?: return
            val at = siblings.indexOf(node)
            if (at < 0) return
            val page = variables.map { variableNode(parent, it) }.toMutableList<DebugTreeNode>()
            if (full) page += moreNode(parent, load.filter, load.start + variables.size)
            siblings.removeAt(at)
            siblings.addAll(at, page)
            return
        }
        val children = ArrayList<DebugTreeNode>()
        variables.forEach { children += variableNode(node, it) }
        if (node.kind != DebugTreeNode.Kind.RANGE && full) children += moreNode(node, load.filter, load.start + variables.size)
        if (node.kind != DebugTreeNode.Kind.RANGE && load.filter == VariablesFilter.NAMED) {
            children += rangesOf(node, 0, node.indexedCount ?: 0)
        }
        node.children = children
    }

    /** A load of [node] failed with [message]: shown as a row under it. zh-CN: [node] 的加载以 [message] 失败: 作为其下的一行显示. */
    fun failed(node: DebugTreeNode, message: String) {
        node.loading = false
        val row = DebugTreeNode("${node.key}/!error", DebugTreeNode.Kind.MESSAGE, childDepth(node), message, isError = true)
        if (node.kind == DebugTreeNode.Kind.MORE) {
            val siblings = parentOf(node)?.children ?: return
            val at = siblings.indexOf(node)
            if (at >= 0) siblings[at] = row
            return
        }
        node.children = mutableListOf(row)
    }

    /** The row that holds [node] as a child, or null for a root. zh-CN: 以 [node] 为子项的行, 根行为 null. */
    fun parentOf(node: DebugTreeNode): DebugTreeNode? {
        fun find(parent: DebugTreeNode): DebugTreeNode? {
            val children = parent.children ?: return null
            if (children.any { it === node }) return parent
            return children.firstNotNullOfOrNull(::find)
        }
        return roots.firstNotNullOfOrNull(::find)
    }

    /** The rows remembered as expanded that are not expanded yet. zh-CN: 记为已展开但尚未展开的行. */
    fun pendingExpansions(): List<DebugTreeNode> =
        rows().filter { !it.expanded && it.expandable && it.key in expandedKeys }

    private fun childDepth(node: DebugTreeNode) = if (node.kind == DebugTreeNode.Kind.MORE) node.depth else node.depth + 1

    private fun variableNode(parent: DebugTreeNode, v: DebugVariable): DebugTreeNode {
        return DebugTreeNode(
            key = "${parent.key}/${v.name}",
            kind = DebugTreeNode.Kind.VARIABLE,
            depth = childDepth(parent),
            name = v.name,
            value = v.value,
            type = v.type,
            reference = v.variablesReference,
            namedCount = v.namedVariables,
            indexedCount = v.indexedVariables,
            evaluateName = v.evaluateName,
            readOnly = v.readOnly,
            parentReference = parent.reference,
        )
    }

    private fun moreNode(parent: DebugTreeNode, filter: VariablesFilter?, start: Int) = DebugTreeNode(
        key = "${parent.key}/!more@$start",
        kind = DebugTreeNode.Kind.MORE,
        depth = parent.depth + 1,
        name = "",
        reference = parent.reference,
        start = start,
        count = PAGE,
        filter = filter,
    )

    private fun rangesOf(parent: DebugTreeNode, start: Int, count: Int): MutableList<DebugTreeNode> =
        DebugVariablePaging.ranges(start, count).mapTo(ArrayList()) { (from, size) ->
            DebugTreeNode(
                key = "${parent.key}/[$from..${from + size - 1}]",
                kind = DebugTreeNode.Kind.RANGE,
                depth = parent.depth + 1,
                name = "[$from..${from + size - 1}]",
                reference = parent.reference,
                start = from,
                count = size,
            )
        }

    companion object {

        /** One page of the debug core. zh-CN: 调试核心的一页. */
        const val PAGE = 100

        /** The rows of the scopes of a frame: locals and closure expand at once, the global scope (expensive) does not. zh-CN: 帧的作用域行: 局部与闭包立即展开, 全局作用域 (代价高) 不展开. */
        @JvmStatic
        fun scopeNode(scope: DebugScopeInfo, label: String) = DebugTreeNode(
            key = "scope:${scope.kind.key}",
            kind = DebugTreeNode.Kind.SCOPE,
            depth = 0,
            name = label,
            reference = scope.variablesReference,
            namedCount = scope.namedVariables,
            scopeKind = scope.kind,
        )

        /** The row of a watch expression with its result, or its error. zh-CN: 监视表达式的行, 带结果或错误. */
        @JvmStatic
        fun watchNode(key: String, expression: String, result: DebugEvaluation?, error: String?) = DebugTreeNode(
            key = key,
            kind = DebugTreeNode.Kind.WATCH,
            depth = 0,
            name = expression,
            value = error ?: result?.result,
            type = result?.type,
            reference = result?.variablesReference ?: 0,
            namedCount = result?.namedVariables,
            indexedCount = result?.indexedVariables,
            evaluateName = expression,
            isError = error != null,
        )
    }

}

/**
 * How the elements of a value split into ranges (3-Probe Debugger ROADMAP P8.2): up to [DebugVariableTree.PAGE] elements load
 * as they are; more are split into ranges of the smallest power of [DebugVariableTree.PAGE] that keeps at most
 * [DebugVariableTree.PAGE] ranges.
 * zh-CN: 值的元素如何分段 (3-Probe Debugger ROADMAP P8.2): 不超过 [DebugVariableTree.PAGE] 个时直接加载; 更多时按 [DebugVariableTree.PAGE] 的最小幂分段,
 * 使段数不超过 [DebugVariableTree.PAGE].
 */
object DebugVariablePaging {

    /** The size of one range of [count] elements. zh-CN: [count] 个元素分段时每段的大小. */
    @JvmStatic
    fun rangeSize(count: Int): Int {
        var size = DebugVariableTree.PAGE
        while (count > size.toLong() * DebugVariableTree.PAGE && size <= Int.MAX_VALUE / DebugVariableTree.PAGE) size *= DebugVariableTree.PAGE
        return size
    }

    /** The ranges (start, size) of [count] elements from [start]. zh-CN: 从 [start] 起 [count] 个元素的各段 (起点, 大小). */
    @JvmStatic
    fun ranges(start: Int, count: Int): List<Pair<Int, Int>> {
        if (count <= 0) return emptyList()
        val size = rangeSize(count)
        val out = ArrayList<Pair<Int, Int>>()
        var from = 0
        while (from < count) {
            val n = minOf(size, count - from)
            out += (start + from) to n
            from += n
        }
        return out
    }

}
