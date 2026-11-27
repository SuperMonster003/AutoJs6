package org.autojs.autojs.ui.explorer

import android.view.Menu
import com.afollestad.materialdialogs.MaterialDialog
import io.reactivex.Observable
import org.autojs.autojs.model.explorer.ExplorerItem
import org.autojs.autojs.model.explorer.ExplorerPage
import org.autojs.autojs.model.explorer.PrivilegedExplorerItem
import org.autojs.autojs.ui.common.ScriptOperations
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import java.io.File

/**
 * Runs "Copy to other pane" and "Move to other pane" from [view] (docs/multi-column/ROADMAP.md P6.1, D4, T13).
 *
 * The rules come from [ExplorerCrossPane]. Normal transfers go through [ScriptOperations] with the given directory, so
 * the confirmations, the progress with its abort button and the version history work as with "Copy to" and "Move
 * to"; a source or target with privileged access goes through the privileged operations of [view] (T53).
 *
 * zh-CN: 从 [view] 执行 "复制到另一栏" 与 "移动到另一栏" (docs/multi-column/ROADMAP.md P6.1, D4, T13).
 *
 * 规则来自 [ExplorerCrossPane]. 普通传输以给定目录经 [ScriptOperations] 执行, 因此确认, 带中止按钮的进度与版本历史都与 "复制到" 和
 * "移动到" 相同; 源条目或目标使用特权访问时经 [view] 的特权操作执行 (T53).
 */
internal class ExplorerCrossPaneTransfer(private val view: ExplorerView) {

    /** The targets the other panes offer now, empty with a single pane. zh-CN: 其他各栏当前提供的目标, 单栏时为空. */
    fun targets(): List<ExplorerCrossPane.Target> =
        view.columnHost?.otherPanes(view).orEmpty().map { it.crossPaneTarget() }

    /**
     * Keeps "Copy to other pane" and "Move to other pane" in the [menu] of [item] only with other panes, and only where
     * the item can be copied or moved (T13). A restricted target keeps them: a tap explains why (T50).
     * zh-CN: 只在有其他栏时, 且条目可以复制或移动时, 在 [item] 的 [menu] 中保留 "复制到另一栏" 与 "移动到另一栏" (T13). 目标受限时
     * 仍保留: 点按后说明原因 (T50).
     */
    fun prepareMenu(menu: Menu, item: ExplorerItem) {
        val panes = targets().isNotEmpty()
        if (!panes || !item.canCopy()) menu.removeItem(R.id.action_copy_to_other_pane)
        if (!panes || !item.canMove()) menu.removeItem(R.id.action_move_to_other_pane)
    }

    /**
     * Copies or moves [items] to another pane: straight to the other one with two panes, to the one the user picks with
     * more. [single] keeps the confirmations of one item ("Copy to" from the menu of a row: a numbered name is
     * confirmed first); [onCompleted] runs after a normal transfer completed.
     * zh-CN: 把 [items] 复制或移动到另一栏: 两栏时直接做到另一栏, 更多栏时做到用户选择的栏. [single] 沿用单个条目的确认
     * (行菜单的 "复制到": 先确认编号后的名称); 普通传输完成后运行 [onCompleted].
     */
    fun start(items: List<ExplorerItem>, move: Boolean, single: Boolean, onCompleted: () -> Unit = {}) {
        if (items.isEmpty()) return
        when (val plan = ExplorerCrossPane.plan(targets())) {
            ExplorerCrossPane.Plan.None -> Unit
            is ExplorerCrossPane.Plan.Unavailable -> explain(plan.restriction)
            is ExplorerCrossPane.Plan.Direct -> transfer(items, move, single, plan.target, onCompleted)
            is ExplorerCrossPane.Plan.Choose -> choose(plan.targets, move) { paneIndex ->
                // The pane may have changed while the list showed.
                // zh-CN: 列表显示期间该栏可能已经变化.
                val target = targets().firstOrNull { it.paneIndex == paneIndex } ?: return@choose
                target.restriction?.let { explain(it) } ?: transfer(items, move, single, target, onCompleted)
            }
        }
    }

    /**
     * Explains why the actions are dimmed (T50): the reason of the other pane, or the list of all other panes with theirs.
     * zh-CN: 说明动作为何变暗 (T50): 另一栏的原因, 或列出其他各栏及各自的原因.
     */
    fun explainUnavailable(move: Boolean) {
        when (val plan = ExplorerCrossPane.plan(targets())) {
            is ExplorerCrossPane.Plan.Unavailable -> explain(plan.restriction)
            is ExplorerCrossPane.Plan.Choose -> choose(plan.targets, move) {}
            else -> Unit
        }
    }

    private fun transfer(items: List<ExplorerItem>, move: Boolean, single: Boolean, target: ExplorerCrossPane.Target, onCompleted: () -> Unit) {
        val sourceMode = items.firstNotNullOfOrNull { (it as? PrivilegedExplorerItem)?.accessMode } ?: view.privilegedAccessMode
        when (val route = ExplorerCrossPane.route(sourceMode, target.accessMode)) {
            is ExplorerCrossPane.Route.Privileged -> transferPrivileged(items, move, target.directory, route)
            ExplorerCrossPane.Route.Normal -> transferNormally(items, move, single, File(target.directory), onCompleted)
        }
    }

    private fun transferNormally(items: List<ExplorerItem>, move: Boolean, single: Boolean, directory: File, onCompleted: () -> Unit) {
        val operations = ScriptOperations(view.context, view, view.currentPage)
        val files = items.map { it.toScriptFile() }
        val transfer: Observable<*> = when {
            single && files.size == 1 -> if (move) operations.moveTo(files.single(), directory) else operations.copyTo(files.single(), directory)
            else -> if (move) operations.moveTo(files, directory) else operations.copyTo(files, directory)
        }
        transfer.subscribe({ onCompleted() }, { view.showTransferError(it, if (move) R.string.error_failed_to_move else R.string.error_failed_to_copy) })
    }

    // The privileged engine refuses these too, with an English detail; the same messages as the normal route are clearer.
    // zh-CN: 特权引擎同样会拒绝这些情况, 但只给出英文说明; 沿用普通路径的提示更清楚.
    private fun transferPrivileged(items: List<ExplorerItem>, move: Boolean, directory: String, route: ExplorerCrossPane.Route.Privileged) {
        val message = when {
            items.any { it is ExplorerPage && ExplorerCrossPane.isSameOrInside(directory, it.path) } -> R.string.text_explorer_transfer_into_itself
            items.any { File(it.path).parentFile?.path == File(directory).path } ->
                if (move) R.string.text_move_aborted_same_path else R.string.text_explorer_privileged_conflict
            else -> null
        }
        if (message != null) {
            MaterialDialog.Builder(view.context)
                .title(R.string.text_prompt)
                .content(message)
                .positiveText(R.string.dialog_button_dismiss)
                .showAdaptive()
            return
        }
        view.transferPrivilegedTo(items, move, directory, route)
    }

    private fun explain(restriction: ExplorerCrossPane.Restriction) {
        val context = view.context
        ViewUtils.showSnack(view, context.getString(R.string.text_explorer_cross_pane_unavailable, context.getString(restriction.reasonRes)), true)
    }

    private fun choose(targets: List<ExplorerCrossPane.Target>, move: Boolean, picked: (paneIndex: Int) -> Unit) {
        val context = view.context
        val labels = targets.map { target ->
            val pane = context.getString(R.string.text_explorer_pane_number, target.paneIndex + 1)
            val detail = target.restriction?.let { context.getString(it.reasonRes) } ?: target.directory
            "$pane\n$detail"
        }
        val disabled = targets.mapIndexedNotNull { index, target -> index.takeUnless { target.isAvailable } }.toTypedArray()
        MaterialDialog.Builder(context)
            .title(if (move) R.string.text_move_to_other_pane else R.string.text_copy_to_other_pane)
            .items(labels)
            .itemsDisabledIndices(*disabled)
            .itemsCallback { _, _, index, _ -> targets.getOrNull(index)?.let { picked(it.paneIndex) } }
            .negativeText(R.string.dialog_button_cancel)
            .showAdaptive()
    }
}
